# Tiome

Tiome is a native Android app for discovering people, matching and chatting. This source release is based on Tiome 1.9.6 (157).

## Android

1. Install Android Studio with Android SDK 36, a JDK 17 toolchain and Gradle's Android dependencies. Open the repository as an Android project.
2. Register `tiome.denismedia.com` in your Firebase project. Enable Google sign-in, add your Android signing certificate fingerprints, and save your project's `google-services.json` in `app/`. The example file shows the expected shape for local compile checks.
3. Set the following Gradle properties in your local Gradle user configuration or pass them as `-P` arguments. The same names can be used as environment variables.

| Property | Purpose |
| --- | --- |
| `TIOME_API_URL` | Main `tiomeApi` function URL |
| `TIOME_GEO_API_URL` | Location, discovery and video matching API |
| `TIOME_FEED_API_URL` | Feed API |
| `TIOME_FACE_API_URL` | Face verification API |
| `TIOME_TRANSLATION_API_URL` | Chat translation API |
| `FIRESTORE_DATABASE_ID` | Your Firestore database ID, with `(default)` as the default |

Run `./gradlew :app:testReleaseUnitTest :app:assembleDebug`. On Windows, use `gradlew.bat`. Google sign-in and features backed by Firebase use the configuration you provide.

## Backend

`backend/api` contains the main Firebase Functions API, feed and translation. `backend/geo` contains the location and video matching API. `backend/face` contains the face verification service. Use your own Firebase project for development and configure its Authentication, Firestore, Realtime Database and Storage.

- In `backend/api` and `backend/geo`, install dependencies with `npm ci` and run `npm run build` using Node.js 22. Run `npm test` in `backend/geo` for the query and matching tests.
- Derive each local `.env` from its `.env.example`. Set its database and bucket URLs to those from your Firebase project. Set feature-specific credentials in your environment or Firebase Secret Manager, including `TURN_SHARED_SECRET` for call relay and `GROQ_API_KEY` for message translation if you enable them.
- In `backend/face`, use Python 3.12 and install `requirements.txt`. Retrieve the OpenCV Zoo models pinned in `models.lock.json`, validate their sizes and SHA-256 digests, then place them in `models/`. On Windows, `install.ps1 -Python <path-to-python>` handles this setup.
- Review the Firebase rules against your deployment and test access with the emulators. Run Firebase CLI commands from `backend`, selecting your project explicitly with `--project`.

## License

Tiome source code is available under the [MIT License](LICENSE). Fonts, icons and model dependencies retain their respective licenses in [Third-party notices](THIRD_PARTY_NOTICES.md).
