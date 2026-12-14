"""Authenticated one-to-one photo verification. No image/embedding persistence or logs."""
from datetime import date
from hashlib import sha256
import json
import math
import re
import secrets
import time

import cv2
import numpy as np
from flask import Flask, jsonify, request
from sface_engine import FaceInputError

SESSION_MS = 5 * 60 * 1000
PROOF_MS = 10 * 60 * 1000
MAX_REQUEST_BYTES = 4 * 1024 * 1024
MAX_IMAGE_BYTES = 1024 * 1024
PHOTO_THRESHOLD = 0.50  # More conservative than OpenCV's LFW example (0.363); not a probability.
SAMPLE_THRESHOLD = 0.363


class FaceApiError(Exception):
    def __init__(self, code, status=400):
        self.code, self.status = code, status


def same_person_and_motion(assessment):
    score = assessment.get("photoSimilarity")
    sides = assessment.get("sampleSimilarities", [])
    poses = assessment.get("poses", [])
    values = [score, *sides, *poses]
    if len(sides) != 2 or len(poses) != 3 or any(
        not isinstance(v, (int, float)) or not math.isfinite(v) for v in values
    ):
        raise FaceApiError("verification_unavailable", 503)
    if score < PHOTO_THRESHOLD or min(sides) < SAMPLE_THRESHOLD:
        raise FaceApiError("face_mismatch", 422)
    changes = [pose - poses[0] for pose in poses[1:]]
    if abs(poses[0]) > 0.30 or min(map(abs, changes)) < 0.08 or changes[0] * changes[1] >= 0:
        raise FaceApiError("repeat_head_movements", 422)
    return score


def decode_jpeg(payload):
    if not payload or len(payload) > MAX_IMAGE_BYTES or not payload.startswith(b"\xff\xd8"):
        raise FaceApiError("invalid_photo", 422)
    # Read JPEG dimensions BEFORE native decoding, preventing compressed image bombs.
    position, dimensions = 2, None
    while position + 3 < len(payload):
        if payload[position] != 0xFF:
            break
        marker = payload[position + 1]
        position += 2
        if marker in (0xD9, 0xDA):
            break
        if marker == 0xFF:
            position -= 1
            continue
        if marker in (0xD8, 0x01) or 0xD0 <= marker <= 0xD7:
            continue
        length = int.from_bytes(payload[position:position + 2], "big")
        if length < 2 or position + length > len(payload):
            break
        if marker in (0xC0, 0xC1, 0xC2):
            if length < 8:
                break
            dimensions = (int.from_bytes(payload[position + 5:position + 7], "big"),
                          int.from_bytes(payload[position + 3:position + 5], "big"))
            break
        position += length
    if dimensions is None or min(dimensions) < 80 or max(dimensions) > 1600 or dimensions[0] * dimensions[1] > 2_000_000:
        raise FaceApiError("invalid_photo", 422)
    image = cv2.imdecode(np.frombuffer(payload, np.uint8), cv2.IMREAD_COLOR)
    if image is None or image.shape[:2] != (dimensions[1], dimensions[0]):
        raise FaceApiError("invalid_photo", 422)
    return image


def canonical_profile(raw, claims, photo_url, now):
    if not isinstance(raw, dict):
        raise FaceApiError("invalid_profile")
    username = str(raw.get("username", "")).strip().lower().removeprefix("@")
    name = re.sub(r"\s+", " ", str(raw.get("name", ""))).strip()[:32]
    if not re.fullmatch(r"[a-z][a-z0-9._]{1,9}", username) or len(name) < 2:
        raise FaceApiError("invalid_profile")
    try:
        birth = date.fromisoformat(str(raw.get("birthDate", "")))
        today = date.today()
        age = today.year - birth.year - ((today.month, today.day) < (birth.month, birth.day))
    except ValueError:
        raise FaceApiError("invalid_birth_date") from None
    if not 18 <= age <= 120 or raw.get("communityGuidelinesAccepted") is not True:
        raise FaceApiError("invalid_profile")
    gender, wanted = raw.get("gender"), raw.get("interestedIn")
    if gender not in ("Kadın", "Erkek", "female", "male", "woman", "man") or wanted not in ("Kadın", "Erkek", "Her İkisi", "both", "female", "male"):
        raise FaceApiError("invalid_profile")
    location = raw.get("location")
    if not isinstance(location, dict):
        raise FaceApiError("invalid_location")
    try:
        lat, lng = float(location["lat"]), float(location["lng"])
    except (KeyError, TypeError, ValueError):
        raise FaceApiError("invalid_location") from None
    if not math.isfinite(lat) or not math.isfinite(lng) or not -90 <= lat <= 90 or not -180 <= lng <= 180:
        raise FaceApiError("invalid_location")
    profile = {key: str(raw.get(key, ""))[:length] for key, length in
               (("bio", 1200), ("occupation", 100), ("education", 100), ("relationshipGoal", 100))}
    if not profile["bio"].strip():
        raise FaceApiError("invalid_profile")
    interests = raw.get("interests", [])
    if not isinstance(interests, list) or not 1 <= len(interests) <= 5 or any(not isinstance(v, str) or len(v) > 100 for v in interests):
        raise FaceApiError("invalid_profile")
    groups = raw.get("interestCategories", {})
    if not isinstance(groups, dict) or len(groups) > 5:
        raise FaceApiError("invalid_profile")
    categories = {}
    for key, values in groups.items():
        if not isinstance(key, str) or len(key) > 100 or not isinstance(values, list) or len(values) > 5 or any(v not in interests for v in values):
            raise FaceApiError("invalid_profile")
        categories[key] = values
    distance = raw.get("maxDistance", 50)
    if isinstance(distance, bool) or not isinstance(distance, (int, float)) or not math.isfinite(distance):
        raise FaceApiError("invalid_profile")
    profile.update(id=claims["uid"], uid=claims["uid"], email=str(claims.get("email", "")).lower(),
                   name=name, displayName=name, username=username, usernameLower=username,
                   age=age, birthDate=birth.isoformat(), gender=gender, interestedIn=wanted,
                   location={"lat": lat, "lng": lng, "measuredAt": now}, lat=lat, lng=lng,
                   locationUpdatedAt=now, maxDistance=max(1, min(int(distance), 100)),
                   images=[photo_url], photos=[photo_url], photoURL=photo_url,
                   interests=interests, interestCategories=categories, onboardingCompleted=True, isFaceVerified=True,
                   mainPhotoLocked=True, communityGuidelinesAccepted=True,
                   isPremium=False, isAdmin=False, isDiscoveryHidden=False,
                   globalDiscoveryEnabled=False, createdAt=now, updatedAt=now,
                   serverUpdatedAt=now, lastActive=now)
    return profile


def create_app(services, engine_provider, clock=lambda: int(time.time() * 1000)):
    app = Flask(__name__)
    app.config["MAX_CONTENT_LENGTH"] = MAX_REQUEST_BYTES

    @app.before_request
    def authenticate():
        if request.path == "/health" and request.method == "GET":
            return None
        header = request.headers.get("Authorization", "")
        if not header.startswith("Bearer ") or len(header) > 8192:
            raise FaceApiError("sign_in", 401)
        try:
            claims = services.authenticate(header[7:])
            if not claims or not claims.get("uid"):
                raise ValueError()
        except Exception:
            raise FaceApiError("sign_in", 401) from None
        request.face_claims = claims

    @app.after_request
    def headers(response):
        response.headers["Cache-Control"] = "private, no-store"
        response.headers["X-Content-Type-Options"] = "nosniff"
        return response

    @app.errorhandler(FaceApiError)
    def known_error(error):
        return jsonify(error=error.code), error.status

    @app.errorhandler(FaceInputError)
    def image_error(error):
        return jsonify(error=str(error)), 422

    @app.errorhandler(413)
    def too_large(_error):
        return jsonify(error="photo_too_large"), 413

    @app.errorhandler(Exception)
    def unavailable(_error):
        # Never print exceptions containing payloads, image URLs, tokens or identity vectors.
        return jsonify(error="verification_unavailable"), 503

    @app.get("/health")
    def health():
        if request.args.get("ready") == "1":
            engine_provider()
        return jsonify(ok=True, service="tiome-sface", model="sface-2021dec", certifiedAntiSpoofing=False)

    @app.post("/api/face/challenge")
    def challenge():
        raw = request.get_json(silent=True) or {}
        photo_hash = str(raw.get("photoSha256", ""))
        if not re.fullmatch(r"[a-f0-9]{64}", photo_hash) or raw.get("consent") is not True:
            raise FaceApiError("consent_and_photo_required")
        now, uid = clock(), request.face_claims["uid"]
        challenge_id = secrets.token_hex(24)
        order = ["front", *(["right", "left"] if secrets.randbits(1) else ["left", "right"])]
        services.issue(uid, {"challengeId": challenge_id, "photoSha256": photo_hash,
                            "issuedAt": now, "expiresAt": now + SESSION_MS, "state": "pending", "order": order}, now)
        return jsonify(challengeId=challenge_id, order=order, expiresAt=now + SESSION_MS)

    @app.post("/api/face/verify")
    def verify():
        uid, now = request.face_claims["uid"], clock()
        challenge_id = request.form.get("challengeId", "")
        session = services.claim(uid, challenge_id, now)
        try:
            blobs = []
            for name in ("profile", *session["order"]):
                upload = request.files.get(name)
                if upload is None:
                    raise FaceApiError("three_camera_samples_required", 422)
                blobs.append(upload.read(MAX_IMAGE_BYTES + 1))
            hashes = [sha256(blob).hexdigest() for blob in blobs]
            if hashes[0] != session["photoSha256"]:
                raise FaceApiError("photo_changed", 409)
            if len(set(hashes)) != 4:
                raise FaceApiError("repeat_head_movements", 422)
            images = [decode_jpeg(blob) for blob in blobs]
            assessment = engine_provider().assess(images[0], images[1:])
            same_person_and_motion(assessment)
            proof_id = secrets.token_hex(24)
            services.verified(uid, challenge_id, proof_id, now + PROOF_MS, now)
            return jsonify(receiptId=proof_id, photoSha256=hashes[0], expiresAt=now + PROOF_MS,
                           samePerson=True, certifiedAntiSpoofing=False)
        except Exception:
            services.failed(uid, challenge_id)
            raise

    @app.post("/api/face/complete")
    def complete():
        uid, now = request.face_claims["uid"], clock()
        raw = request.get_json(silent=True) or {}
        receipt = str(raw.get("receiptId", ""))
        if not re.fullmatch(r"[a-f0-9]{48}", receipt):
            raise FaceApiError("verification_required", 403)
        session = services.receipt(uid, receipt, now)
        path = str(raw.get("storagePath", "")).removeprefix("firebase-storage:")
        if not re.fullmatch(r"users/" + re.escape(uid) + r"/profile/main_[0-9]+\.jpg", path):
            raise FaceApiError("invalid_profile_photo", 403)
        photo_hash, photo_url = services.stored_photo(uid, path)
        if photo_hash != session["photoSha256"]:
            raise FaceApiError("photo_changed", 409)
        profile = canonical_profile(raw.get("profile"), request.face_claims, photo_url, now)
        profile.update(faceVerificationMethod="sface_server", faceVerifiedAt=now,
                       facePhotoSha256=photo_hash, faceVerificationReceiptId=receipt)
        saved = services.complete(uid, receipt, profile, now)
        return jsonify(profile=saved)

    return app
