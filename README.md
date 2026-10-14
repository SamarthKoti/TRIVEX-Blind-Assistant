# TRIVEX — Java Android app

A Java + XML Android project for continuous, offline object awareness on the mobile.

## Technology

- Java 17: application code, camera integration, tracking, model decoding and tests.
- XML layouts with Material Components: accessible native Android interface.
- CameraX: rear-camera preview and latest-frame analysis.
- YOLO26n + ONNX Runtime Android: on-device inference with a bundled model.
- Android TextToSpeech: installed offline voices for English, Hindi, Kannada, Marathi and Telugu.
- Tesseract4Android + bundled tessdata_fast models: English, Hindi, Kannada, Marathi and Telugu OCR.
- Vosk: bundled offline English voice command recognition; no cloud recognition.
- Gradle Groovy build files: no Kotlin or Compose application source.

YOLO is a model family, not a dataset. The included model is pretrained on **COCO's 80 object classes**. The app uses that class ordering from `app/src/main/assets/models/coco-labels.txt`. It does not recognize every possible object. Stairs, doors and other unsupported hazards need a separately validated training dataset/model.

## Implemented first milestone

- Continuous camera analysis with a bounded frame rate and no queued camera backlog.
- Left / ahead / right object descriptions.
- Consecutive-frame confirmation, same-class tracking, central-object priority and repeat suppression.
- Start/pause, automatic-alert mute, on-demand descriptions and fresh repeat.
- Large controls, TalkBack-readable text, scalable XML layout and optional performance details.
- Stale-result rejection, camera-stall detection and pause when the app goes into the background.
- Offline core: YOLO object detection, Tesseract text recognition, and Vosk voice commands run on the device. Optional Gemini Camera sends selected camera images to Google when actively enabled and configured; no microphone audio is sent by that mode.

## Build

Current Android app version: **0.6.1** (`app/build.gradle`).. The home follows your sketch with a blue glass camera area, Settings and SOS, lower-right Auto on/off, and See beyond sight. Only the launcher shows the logo.

1. Open Settings and enable voice activation once, granting microphone permission. Commands are English phrases; the language setting changes object speech and OCR, not the command recognizer or every UI/status string.
2. Double tap the camera section, use Open camera, or say **open camera**. With TalkBack, focus Open camera and use its normal double-tap action.
3. Say **open reading mode**. It scans still photos automatically, speaks changed text and resumes scanning after speech. There is no separate home reading button. Stop reading uses the reader Stop button; voice listening pauses during each spoken section to prevent self-activation, with listening gaps between sections. Each reading is capped at 12,000 characters; capture a smaller section for the remainder.
4. Settings selects one of five languages and rates 0.75x, 1x, 1.25x, 1.5x or 2x. Say **change the language to Hindi**, **fix to 1.5x**, **mute automatic alerts**, or **enable automatic alerts**. Install a matching offline Android TTS voice first.
5. In SOS, save a trusted contact with 8–15 digits and optional + country code. The English phrase **set emergency number nine eight ...** also saves it. Say **sos call** to call, or **sos location** to obtain a fresh fix, speak coordinates and measured accuracy, and send one SMS. Set your default SMS SIM. Runtime permissions and mobile service are required; carrier charges may apply. **cancel sos** or Cancel pending location cancels the location request; it cannot recall an SMS already sent or a call already started.

The manifest includes INTERNET for the optional Gemini Camera. It requires a developer-supplied Gemini API key in ignored `local.properties` for debug builds; quotas or provider charges may apply. Never distribute a debug APK built with a real key. Native Android contact-name recognition may use the phone provider and is not guaranteed offline. GPS works subject to reception; an offline street address is not promised. Location is measured, not exact. SMS delivery is not guaranteed.

Preview: run `tools/preview.ps1`, then open http://127.0.0.1:8080/. This is an interactive design preview; Android camera, recognition and SOS run in the APK. Browser selections do not sync to the phone.

See `outputs/trivex-0.6-status.md` for validation and remaining device checks. The broader roadmap and optional paid/free service research remain in `docs/assistive-system-plan.md`.

Open **this folder** in Android Studio, select a JDK 17 Gradle runtime and allow the normal dependency sync. Android SDK platform 36 and build-tools 35.0.0 are required. A project-local SDK has been prepared under `work/android-sdk` and referenced by `local.properties`.

From PowerShell:

```powershell
.\tools\build.ps1
```

The script runs core tests, Android lint and the debug APK build, then copies a successful APK to `outputs/Trivex-debug.apk`. It stops on failure and does not present an unverified package as complete.

Current environment notes and verification results are in `outputs/java-migration-status.md`.

## Voice calling and Gemini camera

- With Contacts and Phone permission, ask TRIVEX to call a saved contact by name. TRIVEX identifies the number ending, asks for confirmation, and places a call only after an explicit confirmation. You can cancel; unconfirmed requests expire after an 8-second listening window once speech finishes and the microphone is ready. Confirm with a consenting test contact before relying on it. Multi-number and ambiguous names require additional selection.
- Voice Fix 5, native-name capture, OCR, navigation caution, SOS and object awareness have distinct controls. User-permitted native Android speech recognition may use the system provider rather than being completely offline.
- Gemini Camera is a separate optional online development mode. The core YOLO detector remains on-device; scene descriptions from the service must not be treated as proof of a safe walking route. See `docs/gemini-camera.md`.

## Reproducing a debug build

1. Install JDK 17 and Android SDK platform 36/build tools. Create a local ignored `local.properties` that points to your SDK; do not commit it. An optional debug Gemini key may be configured there.
2. Prepare or restore excluded local assets before building: `app/src/main/assets/models/yolo26n.onnx` (via `tools/export_model.py`), voice model (via `tools/prepare_voice_model.py`), and text models (via `tools/prepare_reading_models.py`) where absent. The large semantic ONNX model uses Git LFS, so install Git LFS before cloning/pulling.
3. Debug signing uses a local `work/debug.keystore`; preserve your existing key when updating an installed APK. Fresh clones must provide a valid local keystore compatible with the Gradle configuration before assembling.
4. Run `./gradlew.bat :core:test :app:lintDebug :app:assembleDebug --no-daemon --console=plain` in Windows PowerShell or `tools/build.ps1`. Review any lint warnings. A successful build does not replace phone testing.

This repository intentionally does not contain the gitignored YOLO ONNX weights or local secrets. A new clone cannot assemble the identical APK without reconstituting those local assets and build prerequisites.

## Model

The real YOLO26n ONNX weights are present in `app/src/main/assets/models/yolo26n.onnx`. Its export manifest records hashes and tensor shapes. It is float32 RGB NCHW, batch 1, 640 × 640, raw output `[1,84,8400]`.

To reproduce the export, use Python only as a **development tool**:

```powershell
python -m venv work/model-venv
.\work\model-venv\Scripts\python.exe -m pip install torch==2.9.1 torchvision==0.24.1 --index-url https://download.pytorch.org/whl/cpu
.\work\model-venv\Scripts\python.exe -m pip install -r tools/model-requirements.txt
.\work\model-venv\Scripts\python.exe tools/export_model.py
```

Python does not run in the Android app. The phone needs neither Python nor Internet access after installation. Building/recreating the model initially downloads free dependencies.

## Team starting points

1. `app/src/main/res/layout/activity_main.xml` — edit the interface.
2. `app/src/main/java/org/blindassist/app/MainActivity.java` — screen actions and lifecycle.
3. `app/src/main/java/org/blindassist/app/vision/YoloDetector.java` — image preprocessing and inference.
4. `core/src/main/java/org/blindassist/core/YoloDecoder.java` — bounding boxes and class filtering.
5. `core/src/main/java/org/blindassist/core/AwarenessEngine.java` — tracking and announcement decisions.
6. `core/src/test/java/` — Java unit tests.

The previous Kotlin implementation is archived at `work/kotlin-baseline.zip`; it is excluded from the active build.

## Scope and licensing

This milestone is an awareness prototype. It does not estimate safe walking paths, distances or road-crossing decisions. Model/device accuracy and sustained battery/heat performance remain to be measured in supervised tests Before everyday reliance.

The project follows the AGPL-3.0 open-source path for Ultralytics. There is no per-detection fee or subscription in this design. Distribute the corresponding source and license notices with builds. See `LICENSE.md`, `licenses/AGPL-3.0.txt` and `THIRD_PARTY_NOTICES.md`.
