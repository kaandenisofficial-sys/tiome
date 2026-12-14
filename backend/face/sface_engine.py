"""Isolated one-to-one comparison core. Not a production verification authority.

No account, API key, image upload, face database, profile write or HTTP server.
The caller must provide consented images and a separately validated liveness flow.
No default threshold is allowed to silently approve a Tiome account.
"""
from dataclasses import dataclass
from hashlib import sha256
import json
import math
from pathlib import Path
from threading import Lock

import cv2
import numpy as np


class FaceInputError(ValueError):
    pass


@dataclass(frozen=True)
class Comparison:
    cosine_similarity: float
    threshold_passed: bool | None
    liveness_verified: bool = False
    profile_verified: bool = False


def compare_embeddings(first, second, threshold=None):
    if threshold is not None and (
        isinstance(threshold, bool)
        or not isinstance(threshold, (int, float))
        or not math.isfinite(threshold)
        or not -1 < threshold < 1
    ):
        raise FaceInputError("invalid_threshold")
    vectors = []
    for feature in (first, second):
        vector = np.asarray(feature, dtype=np.float32).reshape(-1)
        if vector.size != 128 or not np.isfinite(vector).all():
            raise FaceInputError("invalid_feature")
        norm = float(np.linalg.norm(vector))
        if norm < 1e-8:
            raise FaceInputError("invalid_feature")
        vectors.append(vector / norm)
    similarity = float(np.clip(np.dot(*vectors), -1.0, 1.0))
    return Comparison(similarity, None if threshold is None else similarity >= threshold)


class SFaceEngine:
    def __init__(self, model_directory=None):
        root = Path(__file__).resolve().parent
        model_directory = Path(model_directory or root / "models")
        manifest = json.loads((root / "models.lock.json").read_text(encoding="utf-8"))
        model_buffers = {}
        for model in manifest["models"]:
            path = model_directory / model["name"]
            if not path.is_file() or path.stat().st_size != model["bytes"]:
                raise RuntimeError("model_missing_or_changed")
            content = path.read_bytes()
            if sha256(content).hexdigest() != model["sha256"]:
                raise RuntimeError("model_integrity_failed")
            model_buffers[model["name"]] = np.frombuffer(content, dtype=np.uint8)
        cv2.setNumThreads(2)
        # Use the verified bytes: Windows OpenCV file loaders can reject Unicode paths.
        empty_config = np.empty(0, dtype=np.uint8)
        self.detector = cv2.FaceDetectorYN.create(
            "onnx", model_buffers["face_detection_yunet_2023mar.onnx"],
            empty_config, (320, 320), 0.9, 0.3, 5000,
        )
        self.recognizer = cv2.FaceRecognizerSF.create(
            "onnx", model_buffers["face_recognition_sface_2021dec.onnx"], empty_config,
        )
        self._lock = Lock()

    def _detect_single(self, image):
        if (
            not isinstance(image, np.ndarray)
            or image.dtype != np.uint8
            or image.ndim != 3
            or image.shape[2] != 3
            or min(image.shape[:2]) < 80
            or image.shape[0] * image.shape[1] > 12_000_000
        ):
            raise FaceInputError("invalid_image")
        # Bound CPU/memory work; detection and landmarks refer to the same BGR image.
        ratio = min(1.0, 960 / max(image.shape[:2]))
        if ratio < 1.0:
            image = cv2.resize(image, None, fx=ratio, fy=ratio, interpolation=cv2.INTER_AREA)
        image = np.ascontiguousarray(image)
        self.detector.setInputSize((image.shape[1], image.shape[0]))
        _, faces = self.detector.detect(image)
        if faces is None or len(faces) == 0:
            raise FaceInputError("no_face")
        if len(faces) != 1:
            raise FaceInputError("multiple_faces")
        face = faces[0]
        if not np.isfinite(face).all() or min(face[2:4]) < 60:
            raise FaceInputError("face_too_small_or_invalid")
        return image, face

    def _feature_and_pose(self, image):
        image, face = self._detect_single(image)
        aligned = self.recognizer.alignCrop(image, face)
        if aligned is None or aligned.shape != (112, 112, 3):
            raise FaceInputError("face_alignment_failed")
        feature = self.recognizer.feature(aligned)
        # Validate the output even when the recognizer returns an unexpected tensor.
        compare_embeddings(feature, feature)
        eye_axis = face[6:8] - face[4:6]
        eye_distance = float(np.linalg.norm(eye_axis))
        if eye_distance < 12:
            raise FaceInputError("face_too_small_or_invalid")
        midpoint = (face[4:6] + face[6:8]) / 2
        pose = float(np.dot(face[8:10] - midpoint, eye_axis) / (eye_distance ** 2))
        return feature, pose

    def _feature(self, image):
        return self._feature_and_pose(image)[0]

    def assess(self, profile_photo_bgr, samples):
        """Extract once per photo. Pose evidence is NOT certified anti-spoofing/PAD."""
        if len(samples) != 3:
            raise FaceInputError("three_camera_samples_required")
        with self._lock:
            reference = self._feature(profile_photo_bgr)
            features_and_poses = [self._feature_and_pose(sample) for sample in samples]
        front = features_and_poses[0][0]
        return {
            "photoSimilarity": compare_embeddings(reference, front).cosine_similarity,
            "sampleSimilarities": [compare_embeddings(front, feature).cosine_similarity for feature, _ in features_and_poses[1:]],
            "poses": [pose for _, pose in features_and_poses],
        }

    def compare(self, profile_photo_bgr, selfie_bgr, *, calibrated_threshold=None):
        # OpenCV nets are reused but never mutated concurrently by two requests.
        with self._lock:
            first = self._feature(profile_photo_bgr)
            second = self._feature(selfie_bgr)
        return compare_embeddings(first, second, calibrated_threshold)
