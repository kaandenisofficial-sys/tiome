"""Real transaction/mirror tests with synthetic metadata; impossible to run against production."""
import os
import time
import unittest
from unittest.mock import patch, Mock
from concurrent.futures import ThreadPoolExecutor
from uuid import uuid4
import firebase_admin
from firebase_admin import credentials
from google.auth.credentials import AnonymousCredentials
from face_api import FaceApiError
from face_firebase import FirebaseFaceServices


class FirebaseTransactionTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        required = {"FIRESTORE_EMULATOR_HOST": "127.0.0.1:18180", "FIREBASE_DATABASE_EMULATOR_HOST": "127.0.0.1:19100"}
        if any(os.environ.get(k) != v for k, v in required.items()):
            raise unittest.SkipTest("Explicit local emulators required; no production fallback")
        class LocalCredential(credentials.Base):
            def get_credential(self): return AnonymousCredentials()
        firebase_admin.initialize_app(LocalCredential(), options={"projectId": "demo-tiome-sface", "databaseURL": "https://demo-tiome-sface-default-rtdb.firebaseio.com"})
        cls.services = FirebaseFaceServices()
        assert cls.services.db.project == "demo-tiome-sface"

    def setUp(self):
        self.uid = "qa-" + uuid4().hex
        self.now = int(time.time() * 1000)
        self.challenge = uuid4().hex
        self.session = {"challengeId": self.challenge, "photoSha256": "a" * 64, "issuedAt": self.now - 3000,
                        "expiresAt": self.now + 60_000, "state": "pending", "order": ["front", "right", "left"]}
        self.services.issue(self.uid, self.session, self.now)

    def test_only_one_concurrent_claim_succeeds(self):
        def claim(_):
            try:
                self.services.claim(self.uid, self.challenge, self.now)
                return True
            except FaceApiError:
                return False
        with ThreadPoolExecutor(max_workers=4) as executor:
            self.assertEqual(1, sum(executor.map(claim, range(8))))

    def test_issued_proof_bound_to_uid_and_expiry(self):
        self.services.claim(self.uid, self.challenge, self.now)
        self.services.verified(self.uid, self.challenge, "b" * 48, self.now + 10_000, self.now)
        self.assertEqual(self.uid, self.services.receipt(self.uid, "b" * 48, self.now)["uid"])
        for uid, receipt, now in [("other-" + self.uid, "b" * 48, self.now), (self.uid, "c" * 48, self.now), (self.uid, "b" * 48, self.now + 10_001)]:
            with self.assertRaises(FaceApiError): self.services.receipt(uid, receipt, now)

    def test_server_completion_preserves_stub_and_mirrors_real_metadata(self):
        from firebase_admin import db
        self.services.db.collection("users").document(self.uid).set({"pushTokens": ["qa-token"], "onboardingCompleted": False})
        self.services.claim(self.uid, self.challenge, self.now)
        receipt = "b" * 48
        self.services.verified(self.uid, self.challenge, receipt, self.now + 10_000, self.now)
        profile = {"id": self.uid, "uid": self.uid, "username": "q" + uuid4().hex[:8], "usernameLower": "q" + uuid4().hex[:8],
                   "name": "Synthetic QA", "images": ["https://example.invalid/qa.jpg"], "onboardingCompleted": True,
                   "isFaceVerified": True, "facePhotoSha256": "a" * 64, "faceVerificationReceiptId": receipt}
        profile["usernameLower"] = profile["username"]
        saved = self.services.complete(self.uid, receipt, profile, self.now)
        self.assertEqual(["qa-token"], saved["pushTokens"])
        self.assertEqual(saved, self.services.complete(self.uid, receipt, profile, self.now))
        self.assertEqual(saved, db.reference(f"store/users/{self.uid}").get())
        profile["faceVerificationReceiptId"] = "c" * 48
        with self.assertRaises(FaceApiError): self.services.complete(self.uid, "c" * 48, profile, self.now)

    def test_username_reservation_prevents_concurrent_duplicates(self):
        self.services.claim(self.uid, self.challenge, self.now)
        self.services.verified(self.uid, self.challenge, "b" * 48, self.now + 10_000, self.now)
        name = "q" + uuid4().hex[:8]
        self.services.db.collection("usernames").document(name).set({"uid": "another-uid"})
        with self.assertRaises(FaceApiError):
            self.services.complete(self.uid, "b" * 48, {"username": name, "facePhotoSha256": "a" * 64}, self.now)

    def test_fast_repeat_is_rate_limited(self):
        self.services.issue(self.uid, {**self.session, "issuedAt": self.now}, self.now)
        with self.assertRaises(FaceApiError): self.services.issue(self.uid, self.session, self.now + 1)

    def test_mirror_outage_cannot_undo_acknowledged_registration(self):
        self.assertEqual(8, self.services.app.options.get("httpTimeout"))
        self.services.claim(self.uid, self.challenge, self.now)
        receipt = "b" * 48
        self.services.verified(self.uid, self.challenge, receipt, self.now + 10_000, self.now)
        profile = {"id": self.uid, "username": "q" + uuid4().hex[:8], "name": "Synthetic QA",
                   "images": ["qa-photo"], "onboardingCompleted": True, "isFaceVerified": True,
                   "facePhotoSha256": "a" * 64, "faceVerificationReceiptId": receipt}
        mirror = Mock(); mirror.update.side_effect = TimeoutError("QA mirror outage")
        with patch("face_firebase.realtime.reference", return_value=mirror):
            saved = self.services.complete(self.uid, receipt, profile, self.now)
        self.assertTrue(saved["onboardingCompleted"])
        self.assertEqual(saved, self.services.db.collection("users").document(self.uid).get().to_dict())
        self.assertEqual(saved, self.services.complete(self.uid, receipt, profile, self.now))


if __name__ == "__main__": unittest.main()
