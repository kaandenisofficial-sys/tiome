from threading import Lock
from firebase_functions import https_fn, options
from face_api import create_app
from face_firebase import FirebaseFaceServices
from sface_engine import SFaceEngine

_engine, _application = None, None
_initialize_lock = Lock()


def engine():
    global _engine
    with _initialize_lock:
        if _engine is None:
            _engine = SFaceEngine()
    return _engine


@https_fn.on_request(region="europe-west1", memory=options.MemoryOption.GB_1,
                     cpu=1, min_instances=0, max_instances=2, concurrency=2,
                     timeout_sec=60)
def tiomeFaceApi(req: https_fn.Request) -> https_fn.Response:
    global _application
    with _initialize_lock:
        if _application is None:
            _application = create_app(FirebaseFaceServices(), engine)
    # Dispatch the original request, including multipart data; no payload logging.
    with _application.request_context(req.environ):
        return _application.full_dispatch_request()
