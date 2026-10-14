# Gemini Camera development test

Set `GEMINI_API_KEY=your-key` in the root `local.properties`, which is already ignored by Git, then run `tools/build.ps1`. Do not commit or share that file. Missing keys disable Gemini; YOLO remains loaded, but Camera narration requires Gemini. Debug APKs embed this development credential and must not be distributed with a real key. Release builds omit it. Production client authentication needs a server-issued short-lived credential instead.

Only active, visible Camera detection sends upright JPEG frames to Google. No microphone audio is uploaded. Settings/SOS/Guide overlays, other modes, backgrounding, mute, and stopping Camera disable the session. YOLO inference and its model are unchanged.

The model currently configured in `GeminiCamera.java` is `models/gemini-3.1-flash-live-preview` (subject to Google API availability and deprecation). OkHttp uses TLS WebSockets and existing INTERNET permission. Frames are capped at one per second and 512 pixels on their longest side, with sampled duplicate suppression. Scene prompts are at least eight seconds apart, with one pending response and the current image attached directly to the prompt. Native-audio output transcription goes through existing TTS; returned PCM is not played. Stale, repeated, long, and busy-speech responses are discarded. Failures show Gemini connection status and retry after 15 seconds. Camera narration is Gemini-only; YOLO labels are not spoken. Descriptions are observations, never verified walking directions.

Build checks: core JUnit tests, Android lint, debug assembly. Device verification still requires a configured key and Android device: open Camera, confirm context speech alongside YOLO, leave Camera/open each overlay and check no further requests, deny network access and verify a Gemini connection failure is shown without YOLO speech, restore network and verify recovery, then rotate/background the app and confirm stale speech is discarded. No live Camera test is claimed without these prerequisites.

Protocol reference: https://ai.google.dev/api/live

A live synthetic-image test successfully returned the visible red circle and blue rectangle using the configured model and key. End-to-end phone testing remains required.
