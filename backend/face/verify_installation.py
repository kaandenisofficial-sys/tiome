"""Local engine check only: no real users, no private photos, no network inference."""
from dataclasses import asdict
import json
from pathlib import Path
from time import perf_counter

import cv2
import numpy as np
from sface_engine import FaceInputError, SFaceEngine


started = perf_counter()
engine = SFaceEngine()
load_ms = (perf_counter() - started) * 1000
blank = np.zeros((240, 320, 3), dtype=np.uint8)
started = perf_counter()
try:
    engine.compare(blank, blank)
except FaceInputError as error:
    no_face_rejected = str(error) == "no_face"
else:
    no_face_rejected = False
assert no_face_rejected, "Blank frames must not verify any identity"
blank_check_ms = (perf_counter() - started) * 1000
# Exercise the real recognition network without using any person's face or photo.
feature = engine.recognizer.feature(np.zeros((112, 112, 3), dtype=np.uint8))
assert feature.shape == (1, 128) and np.isfinite(feature).all()
assert float(np.linalg.norm(feature)) > 0
result = {
    "passed": True,
    "opencv": cv2.__version__,
    "modelSha256Verified": True,
    "detectorLoaded": True,
    "recognizerLoaded": True,
    "recognizerOutputShape": list(feature.shape),
    "blankFramesRejected": no_face_rejected,
    "loadMilliseconds": round(load_ms, 2),
    "blankCheckMilliseconds": round(blank_check_ms, 2),
    "cloudDeploymentPerformed": False,
    "nativeAppChanged": False,
    "realFaceAccuracyTested": False,
    "physicalDeviceTested": False,
    "livenessValidated": False,
    "productionAccountVerificationEnabled": False,
    "apiCredentialsRequired": False,
}
Path("installation-check.json").write_text(json.dumps(result, indent=2), encoding="utf-8")
print(json.dumps(result))
