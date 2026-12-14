from copy import deepcopy
from hashlib import sha256
from io import BytesIO
from threading import Lock
import unittest
from unittest.mock import patch

import cv2
import numpy as np
from face_api import FaceApiError, canonical_profile, create_app, decode_jpeg, same_person_and_motion
from sface_engine import SFaceEngine


class MemoryServices:
    """Controlled contracts only. No production accounts or private photos."""
    def __init__(self):
        self.sessions, self.users = {}, {}
        self.photo_hash = ""
        self.lock = Lock()
    def authenticate(self, token):
        if token not in ("qa-owner", "qa-other"):
            raise ValueError()
        return {"uid": token, "email": token + "@example.invalid"}
    def issue(self, uid, session, now):
        self.sessions[uid] = {**session, "uid": uid}
    def claim(self, uid, challenge, now):
        with self.lock:
            old = self.sessions.get(uid, {})
            if old.get("challengeId") != challenge: raise FaceApiError("verification_required", 403)
            if old.get("expiresAt", 0) <= now: raise FaceApiError("verification_expired", 409)
            if old.get("state") != "pending": raise FaceApiError("verification_already_used", 409)
            old["state"] = "processing"
            return deepcopy(old)
    def verified(self, uid, challenge, receipt, expires, now):
        old = self.sessions[uid]
        if old["challengeId"] != challenge: raise FaceApiError("verification_required", 403)
        old.update(state="verified", receiptId=receipt, proofExpiresAt=expires)
    def failed(self, uid, challenge):
        if self.sessions.get(uid, {}).get("challengeId") == challenge: self.sessions[uid]["state"] = "failed"
    def receipt(self, uid, receipt, now):
        old = self.sessions.get(uid, {})
        if old.get("receiptId") != receipt: raise FaceApiError("verification_required", 403)
        if old.get("proofExpiresAt", 0) <= now: raise FaceApiError("verification_expired", 409)
        return old
    def stored_photo(self, uid, path):
        return self.photo_hash, "https://example.invalid/owned-profile.jpg"
    def complete(self, uid, receipt, profile, now):
        if uid not in self.users: self.users[uid] = profile
        return self.users[uid]


class ControlledAssessment:
    def __init__(self):
        self.result = {"photoSimilarity": .8, "sampleSimilarities": [.8, .8], "poses": [0, .2, -.2]}
        self.calls = 0
    def assess(self, photo, samples):
        self.calls += 1
        return self.result


class FaceApiTests(unittest.TestCase):
    def setUp(self):
        self.now = 100_000
        self.services, self.engine = MemoryServices(), ControlledAssessment()
        self.client = create_app(self.services, lambda: self.engine, lambda: self.now).test_client()
        self.headers = {"Authorization": "Bearer qa-owner"}
        self.blobs = [cv2.imencode(".jpg", np.full((240, 320, 3), value, dtype=np.uint8))[1].tobytes() for value in (30, 70, 110, 150)]
        self.hash = sha256(self.blobs[0]).hexdigest()
        self.services.photo_hash = self.hash
    def challenge(self):
        return self.client.post("/api/face/challenge", headers=self.headers, json={"photoSha256": self.hash, "consent": True}).get_json()
    def verify(self, challenge=None, blobs=None, headers=None):
        challenge = challenge or self.challenge()
        blobs = blobs or self.blobs
        data = {"challengeId": challenge["challengeId"]}
        for name, blob in zip(["profile", *challenge["order"]], blobs): data[name] = (BytesIO(blob), name + ".jpg")
        self.now += 3000
        return self.client.post("/api/face/verify", data=data, headers=headers or self.headers)
    def profile(self):
        return {"name": "QA Owner", "username": "qa_owner", "birthDate": "1995-01-01", "bio": "Synthetic QA fixture",
                "gender": "Erkek", "interestedIn": "Kadın", "location": {"lat": 41.01, "lng": 29.01},
                "interests": ["Yüzme"], "communityGuidelinesAccepted": True,
                "isAdmin": True, "isPremium": True, "email": "forged@example.invalid", "images": ["https://forged.invalid/photo"]}
    def complete(self, proof, **changes):
        body = {"receiptId": proof["receiptId"], "storagePath": "users/qa-owner/profile/main_123.jpg", "profile": self.profile(), **changes}
        return self.client.post("/api/face/complete", headers=self.headers, json=body)
    def test_authentication_is_required_before_processing(self):
        for path in ("challenge", "verify", "complete"):
            self.assertEqual(401, self.client.post("/api/face/" + path).status_code)
        self.assertEqual(0, self.engine.calls)
    def test_consent_and_valid_photo_hash_required(self):
        for body in ({"photoSha256": self.hash}, {"consent": True, "photoSha256": "abc"}):
            self.assertEqual(400, self.client.post("/api/face/challenge", headers=self.headers, json=body).status_code)
    def test_real_jpeg_dimensions_decoded(self):
        self.assertEqual((240, 320, 3), decode_jpeg(self.blobs[0]).shape)
    def test_invalid_or_huge_encoded_image_rejected_before_decode(self):
        for value in (b"not-a-photo", b"\xff\xd8\xff\xc0\x00\x08\x08\x20\x00\x20\x00\x03"):
            with patch("cv2.imdecode") as decode:
                with self.assertRaises(FaceApiError): decode_jpeg(value)
                decode.assert_not_called()
    def test_controlled_success_returns_bound_receipt_not_saved_profile(self):
        result = self.verify()
        self.assertEqual(200, result.status_code)
        proof = result.get_json()
        self.assertEqual(self.hash, proof["photoSha256"])
        self.assertTrue(proof["samePerson"])
        self.assertFalse(proof["certifiedAntiSpoofing"])
        self.assertEqual({}, self.services.users)
    def test_mismatched_face_never_issues_receipt(self):
        self.engine.result["photoSimilarity"] = .49
        response = self.verify()
        self.assertEqual(422, response.status_code)
        self.assertEqual("face_mismatch", response.get_json()["error"])
        self.assertNotIn("receiptId", response.get_json())
        self.assertEqual({}, self.services.users)
    def test_same_direction_does_not_pass_motion(self):
        self.engine.result["poses"] = [0, .2, .3]
        self.assertEqual(422, self.verify().status_code)
    def test_nonfinite_assessment_fails_closed(self):
        self.engine.result["photoSimilarity"] = float("nan")
        self.assertEqual(503, self.verify().status_code)
    def test_identical_photos_do_not_pass_challenge(self):
        result = self.verify(blobs=[self.blobs[0]] * 4)
        self.assertEqual("repeat_head_movements", result.get_json()["error"])
        self.assertEqual(0, self.engine.calls)
    def test_replaced_profile_photo_is_rejected(self):
        result = self.verify(blobs=[self.blobs[1], *self.blobs[1:]])
        self.assertEqual("photo_changed", result.get_json()["error"])
    def test_reused_challenge_rejected(self):
        challenge = self.challenge()
        self.assertEqual(200, self.verify(challenge).status_code)
        self.assertEqual(409, self.verify(challenge).status_code)
    def test_other_user_cannot_use_challenge(self):
        self.assertEqual(403, self.verify(self.challenge(), headers={"Authorization": "Bearer qa-other"}).status_code)
    def test_expired_challenge_rejected(self):
        challenge = self.challenge(); self.now += 300_001
        self.assertEqual(409, self.verify(challenge).status_code)
    def test_verified_profile_is_saved_only_after_storage_hash_check(self):
        proof = self.verify().get_json()
        response = self.complete(proof)
        self.assertEqual(200, response.status_code)
        profile = response.get_json()["profile"]
        self.assertFalse(profile["isAdmin"])
        self.assertFalse(profile["isPremium"])
        self.assertEqual("qa-owner@example.invalid", profile["email"])
        self.assertTrue(profile["isFaceVerified"])
        self.assertEqual(self.hash, profile["facePhotoSha256"])
        self.assertEqual(["https://example.invalid/owned-profile.jpg"], profile["images"])
    def test_receipt_cannot_authorize_somebody_elses_file(self):
        proof = self.verify().get_json()
        self.assertEqual(403, self.complete(proof, storagePath="users/qa-other/profile/main_123.jpg").status_code)
    def test_uploaded_photo_must_match_verified_bytes(self):
        proof = self.verify().get_json(); self.services.photo_hash = "0" * 64
        self.assertEqual(409, self.complete(proof).status_code)
    def test_fake_receipt_cannot_create_user(self):
        response = self.complete({"receiptId": "a" * 48})
        self.assertEqual(403, response.status_code)
        self.assertEqual({}, self.services.users)
    def test_expired_receipt_cannot_create_user(self):
        proof = self.verify().get_json(); self.now += 600_001
        self.assertEqual(409, self.complete(proof).status_code)
    def test_invalid_gps_never_completes_profile(self):
        for location in ({"lat": 91, "lng": 0}, {"lat": 0, "lng": float("nan")}, None):
            profile = self.profile(); profile["location"] = location
            with self.assertRaises(FaceApiError): canonical_profile(profile, {"uid": "qa-owner"}, "owned", self.now)
    def test_underage_or_unaccepted_profile_rejected(self):
        for changes in ({"birthDate": "2020-01-01"}, {"communityGuidelinesAccepted": False}, {"interests": []}):
            profile = {**self.profile(), **changes}
            with self.assertRaises(FaceApiError): canonical_profile(profile, {"uid": "qa-owner"}, "owned", self.now)
    def test_oversized_request_rejected(self):
        response = self.client.post("/api/face/challenge", headers=self.headers, content_type="application/json", data=b" " * (4 * 1024 * 1024 + 1))
        self.assertEqual(413, response.status_code)
    def test_real_model_rejects_blank_frames(self):
        engine = SFaceEngine()
        client = create_app(self.services, lambda: engine, lambda: self.now).test_client()
        challenge = self.challenge(); self.now += 3000
        data = {"challengeId": challenge["challengeId"]}
        for name, blob in zip(["profile", *challenge["order"]], self.blobs): data[name] = (BytesIO(blob), name + ".jpg")
        response = client.post("/api/face/verify", headers=self.headers, data=data)
        self.assertEqual(422, response.status_code)
        self.assertEqual("no_face", response.get_json()["error"])


if __name__ == "__main__":
    unittest.main()
