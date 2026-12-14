from datetime import datetime, timezone, timedelta
from hashlib import sha256
from urllib.parse import quote
import secrets
import logging
import os

import firebase_admin
from firebase_admin import auth, db as realtime, firestore, storage
from google.cloud.firestore_v1.base_query import FieldFilter
from google.cloud.firestore_v1 import LastUpdateOption
from google.api_core.exceptions import FailedPrecondition, Conflict, AlreadyExists, NotFound
from face_api import FaceApiError, MAX_IMAGE_BYTES

PROJECT = os.getenv("GCLOUD_PROJECT") or os.getenv("TIOME_FIREBASE_PROJECT_ID") or os.getenv("FIREBASE_PROJECT_ID", "demo-tiome")
DATABASE = os.getenv("FIRESTORE_DATABASE_ID", "(default)")
BUCKET = os.getenv("TIOME_FIREBASE_STORAGE_BUCKET") or os.getenv("FIREBASE_STORAGE_BUCKET", f"{PROJECT}.firebasestorage.app")
REALTIME = os.getenv("TIOME_FIREBASE_DATABASE_URL") or os.getenv("FIREBASE_DATABASE_URL", f"https://{PROJECT}-default-rtdb.firebaseio.com")


class FirebaseFaceServices:
    def __init__(self):
        try:
            self.app = firebase_admin.get_app("tiome-sface-verification")
        except ValueError:
            try:
                default = firebase_admin.get_app()
            except ValueError:
                default = None
            self.app = firebase_admin.initialize_app(
                credential=default.credential if default else None,
                options={"projectId": default.project_id if default else PROJECT,
                         "storageBucket": BUCKET,
                         "databaseURL": default.options.get("databaseURL", REALTIME) if default else REALTIME,
                         "httpTimeout": 8}, name="tiome-sface-verification")
        self.db = firestore.client(app=self.app, database_id=DATABASE)

    def authenticate(self, token):
        return auth.verify_id_token(token, app=self.app)

    def ref(self, uid):
        return self.db.collection("face_sessions").document(sha256(uid.encode()).hexdigest())

    def mutate(self, uid, action):
        ref = self.ref(uid)
        # A short version-checked write avoids pessimistic read-lock contention.
        # Exactly one claimant can change a pending challenge to processing.
        for _ in range(4):
            snapshot = ref.get(timeout=5)
            previous = snapshot.to_dict() or {}
            result, patch = action(previous)
            if not patch:
                return result
            try:
                if snapshot.exists:
                    ref.update(patch, option=LastUpdateOption(snapshot.update_time), timeout=5, retry=None)
                else:
                    ref.create(patch, timeout=5, retry=None)
                return result
            except (FailedPrecondition, Conflict, AlreadyExists, NotFound):
                continue
        raise FaceApiError("try_later", 429)

    def issue(self, uid, session, now):
        def action(previous):
            window = previous.get("windowAt", now)
            attempts = previous.get("attempts", 0) if now - window < 3_600_000 else 0
            if attempts >= 20 or now - previous.get("issuedAt", 0) < 1500:
                raise FaceApiError("try_later", 429)
            return None, {**session, "uid": uid, "attempts": attempts + 1,
                          "windowAt": window if attempts else now,
                          "receiptId": "", "proofExpiresAt": 0,
                          "ttlAt": datetime.now(timezone.utc) + timedelta(hours=24)}
        self.mutate(uid, action)

    def claim(self, uid, challenge_id, now):
        def action(previous):
            if previous.get("uid") != uid or not secrets.compare_digest(str(previous.get("challengeId", "")), challenge_id):
                raise FaceApiError("verification_required", 403)
            if previous.get("expiresAt", 0) <= now:
                raise FaceApiError("verification_expired", 409)
            if previous.get("state") != "pending":
                raise FaceApiError("verification_already_used", 409)
            if now - previous.get("issuedAt", now) < 2200:
                raise FaceApiError("repeat_head_movements", 422)
            return previous, {"state": "processing"}
        return self.mutate(uid, action)

    def verified(self, uid, challenge_id, receipt_id, expires, now):
        def action(previous):
            if previous.get("challengeId") != challenge_id or previous.get("state") != "processing":
                raise FaceApiError("verification_already_used", 409)
            return None, {"state": "verified", "receiptId": receipt_id, "proofExpiresAt": expires, "verifiedAt": now}
        self.mutate(uid, action)

    def failed(self, uid, challenge_id):
        def action(previous):
            return None, ({"state": "failed"} if previous.get("challengeId") == challenge_id and previous.get("state") == "processing" else {})
        self.mutate(uid, action)

    def receipt(self, uid, receipt_id, now):
        session = self.ref(uid).get(timeout=5).to_dict() or {}
        if session.get("uid") != uid or not secrets.compare_digest(str(session.get("receiptId", "")), receipt_id):
            raise FaceApiError("verification_required", 403)
        if session.get("proofExpiresAt", 0) <= now or session.get("state") not in ("verified", "completed"):
            raise FaceApiError("verification_expired", 409)
        return session

    def stored_photo(self, uid, path):
        blob = storage.bucket(app=self.app).blob(path)
        blob.reload(timeout=5)
        if not blob.size or blob.size > MAX_IMAGE_BYTES or blob.content_type != "image/jpeg" or (blob.metadata or {}).get("ownerUid") != uid:
            raise FaceApiError("invalid_profile_photo", 422)
        content = blob.download_as_bytes(timeout=8, retry=None)
        tokens = str((blob.metadata or {}).get("firebaseStorageDownloadTokens", "")).split(",")
        if not tokens[0]:
            raise FaceApiError("invalid_profile_photo", 422)
        url = f"https://firebasestorage.googleapis.com/v0/b/{BUCKET}/o/{quote(path, safe='')}?alt=media&token={quote(tokens[0], safe='')}"
        return sha256(content).hexdigest(), url

    def complete(self, uid, receipt_id, profile, now):
        session_ref, user_ref = self.ref(uid), self.db.collection("users").document(uid)
        username_ref = self.db.collection("usernames").document(profile["username"])
        @firestore.transactional
        def save(transaction):
            session = session_ref.get(transaction=transaction, timeout=5).to_dict() or {}
            old = user_ref.get(transaction=transaction, timeout=5).to_dict() or {}
            reservation = username_ref.get(transaction=transaction, timeout=5).to_dict() or {}
            if old.get("faceVerificationReceiptId") == receipt_id and old.get("facePhotoSha256") == profile["facePhotoSha256"]:
                return old
            if session.get("uid") != uid or session.get("receiptId") != receipt_id or session.get("proofExpiresAt", 0) <= now or session.get("state") != "verified":
                raise FaceApiError("verification_required", 403)
            if old.get("onboardingCompleted") is True and old.get("name") and (old.get("images") or old.get("photos") or old.get("photoURL")):
                raise FaceApiError("profile_already_exists", 409)
            if reservation.get("uid") not in (None, uid):
                raise FaceApiError("username_taken", 409)
            matches = self.db.collection("users").where(filter=FieldFilter("usernameLower", "==", profile["username"])).limit(2)
            if any(document.id != uid for document in matches.get(transaction=transaction, timeout=5)):
                raise FaceApiError("username_taken", 409)
            # Preserve earlier push/presence metadata, never client-granted roles/premium.
            saved = {**old, **profile}
            transaction.set(user_ref, saved)
            transaction.set(username_ref, {"uid": uid})
            transaction.set(session_ref, {"state": "completed"}, merge=True)
            return saved
        saved = save(self.db.transaction(max_attempts=3))
        try:
            realtime.reference(f"store/users/{uid}", app=self.app).update(saved)
        except Exception:
            # Canonical registration is already committed. A backup outage must not
            # pretend registration failed; a same-receipt retry repairs the mirror.
            logging.warning("SFace canonical profile saved; realtime mirror pending")
        return saved
