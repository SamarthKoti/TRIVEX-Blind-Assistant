# Third-party components

The application uses Java and XML with on-device inference. Optional Gemini Camera uses the Google Gemini API with provider-specific quotas and possible charges; core YOLO detection remains offline. There is no built-in account system or app telemetry.

| Component | License / source |
| --- | --- |
| AndroidX / CameraX / AppCompat | Apache-2.0, https://android.googlesource.com/platform/frameworks/support/ |
| Material Components Android | Apache-2.0, https://github.com/material-components/material-components-android |
| ONNX Runtime | MIT, https://github.com/microsoft/onnxruntime |
| Tesseract4Android 4.9.0 / Tesseract | Apache-2.0, https://github.com/adaptech-cz/Tesseract4Android / https://github.com/tesseract-ocr/tesseract |
| tessdata_fast (eng, hin, kan, mar, tel) | Apache-2.0, https://github.com/tesseract-ocr/tessdata_fast ; source URLs and downloaded hashes in assets/reading-model-manifest.json |
| Vosk Android 0.3.75 / small English US 0.15 model | Apache-2.0, https://github.com/alphacep/vosk-api / https://alphacephei.com/vosk/models |
| JNA 5.18.1 | LGPL-2.1-or-later or Apache-2.0, https://github.com/java-native-access/jna |
| Ultralytics YOLO26 | AGPL-3.0, https://github.com/ultralytics/ultralytics |
| JUnit (tests only) | EPL-1.0, https://github.com/junit-team/junit4 |
| Gradle wrapper | Apache-2.0, https://github.com/gradle/gradle |

AndroidX may include its own transitive runtime dependencies; all app-authored source is Java.

The project follows the Ultralytics open-source licensing path. Keep the corresponding source and required notices available when distributing builds. Model provenance is recorded in the asset manifest. The full AGPL text is included under licenses/.

COCO's 80 classes do not cover every daily-life hazard. The initial app does not claim detection of stairs, doors, curbs, potholes or transparent barriers.
