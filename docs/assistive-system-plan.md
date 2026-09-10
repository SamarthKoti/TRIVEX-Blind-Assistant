# Everyday assistance: architecture and costs

Research checked 9 September 2026. Target: realme 13 Pro 5G, 8 GB physical RAM. The user requires a usable offline core without subscriptions or mandatory API keys. This document describes candidates and remaining work, not completed navigation capability.

## Product modes

1. Observe: continuous lightweight YOLO detections, tracking, short directional observations. Existing functionality. Image positions are not safe walking directions.
2. Read: a requested still image, bundled Latin-script ML Kit recognition and installed offline English speech. Implemented in this iteration; Android device testing pending. No document or frame persistence. Returning to Observe requires explicitly starting detection.
3. Find: initially select a supported class and scan for its image position. Later compare user-enrolled personal item images using visual embeddings stored locally. This is not an ability to find an invisible item anywhere; last-seen information must include age and uncertainty.
4. Describe: evaluate SmolVLM2-500M and Gemma 3n E2B with image input, in separate on-demand sessions. Do not promise phone performance before measurement. A text-only LLM cannot see a camera image. Quantization and native runtime integration are additional development work. Preserve Java UI and orchestration; native inference libraries may use C++ internally.
5. Walking awareness: evaluate ARCore Depth, image/depth alignment, camera pose, ground segmentation and hazard-specific training. Reject stale/low-confidence depth. Never infer meters from box size or assume an unobserved region is clear.

No running, road-crossing or autonomous safe-route claim is supported. Those require much more demanding sensing and validation. Work with visually impaired testers and an orientation-and-mobility specialist in supervised settings. Prioritize missed hazards, false alerts, latency, usability and battery/heat; benchmark mAP alone is insufficient.

## Model and data choices

- Keep YOLO26n for the first continuous on-device stream. Compare larger/alternative detectors on recorded held-out target-phone scenes before replacing it.
- Google's device list explicitly lists realme 13 Pro 5G as supporting Depth API. Verify runtime availability and performance on the actual handset; camera ownership must be redesigned to align ARCore image and depth rather than independently starting CameraX and ARCore cameras.
- ML Kit's bundled Latin OCR is available without per-scan charges. It does not add Kannada-script recognition. Offline English speech remains required in this build.
- SmolVLM2-500M is an Apache-2.0 image/video/text candidate; Gemma 3n is an open-weight multimodal candidate under Gemma terms. Their model names/parameter counts are not guarantees of RAM use, speed or correctness. Benchmark one still image at a time on the 8 GB handset, without degrading a time-critical detection stream.
- Vosk is a candidate for local command recognition. Choose command language and matching speech model; test accuracy with intended users.
- Open Images offers detection annotations across 600 classes; Objects365 covers 365 categories. These are training/evaluation datasets, not installable databases that automatically improve the bundled COCO80 weights. Fine-tuning needs annotation review, matching labels/export, training compute and held-out evaluation. Targeted local examples of kerbs, steps, entrances and obstacles are necessary; separate train/test by scene and recording session to avoid leakage. Review dataset licenses before training/distribution.
- A local SQLite/Room database can store user preferences and consented personal-item references. It supplies memory, not visual perception.

## Trustworthy cloud options to evaluate, optional only

| Provider | Free offering verified | Role and limitations |
| --- | --- | --- |
| Google AI Studio / Gemini API | Selected models have a free tier; account/project limits shown in AI Studio | Candidate for requested photo descriptions and visual questions. Free-tier content may be used for product improvement under Google's terms; avoid private documents/person footage during free-tier experiments. Requires an account-owned key. |
| Cloudflare Workers AI | 10,000 Neurons/day free allocation; supported vision model catalog | Candidate alternate image-description backend. Neurons measure compute, not 10,000 requests. Some models need paid billing; free-plan operations stop at limits. |
| Groq | Free plan with model-dependent token/request limits | Candidate for supported speech/text tasks. Check the current vision catalog separately; free text models must not be described as camera-aware. Limits apply at organization level. |

These are official providers, not a guarantee that every model is suitable, accurate or perpetually free. Do not sign up for billing or embed credentials in an APK. If a cloud experiment is introduced later, use user-approved requests, a backend with enforced per-user quotas, and explicit failure handling. Backend hosting and connectivity are additional costs. The current app has no cloud integration and removes INTERNET permission from the merged manifest.

## Illustrative paid API estimates

Reference models deliberately chosen for their published economical image-input rates, not asserted to be the newest or best models. Gemini 2.5 Flash-Lite: USD 0.10 per million input tokens, USD 0.40 per million output tokens. Gemini 2.5 Flash: USD 0.30 input, USD 2.50 output. Standard requests; no batch discount.

Assume EACH requested scene description consumes 1,500 total input tokens (image plus prompt) and 150 total billed output tokens, including any thinking. Actual image resolution, thinking, history, retries and output length can change this substantially. Thirty days/month. INR below uses an illustrative budgeting conversion of INR 90/USD, not a live exchange-rate quote.

| Usage per user | Calls/month | Flash-Lite USD / INR | Flash USD / INR |
| --- | ---: | ---: | ---: |
| 100 descriptions/day | 3,000 | 0.63 / 57 | 2.48 / 223 |
| 1,000 descriptions/day | 30,000 | 6.30 / 567 | 24.75 / 2,228 |
| One request/sec for one hour/day | 108,000 | 22.68 / 2,041 | 89.10 / 8,019 |

Formula: calls * ((input tokens * input USD/million + output tokens * output USD/million) / 1,000,000).

The last row is a cost illustration, NOT a recommended navigation design or a promised supported request rate. This is independent image requests, not the Live API. Excludes taxes, mobile data, backend hosting, tools/search/maps, audio input/output, training, storage and retries. Multiply by users: 100 users making 100 calls/day would total about USD 63 or USD 247.50/month respectively before extras. Optional API billing is usage-based; a consumer chatbot subscription is not assumed to include developer API credits. No paid account or API key was created.

## Next implementation and evaluation gates

1. Validate this iteration's text reader on printed signs, labels, long text, blank images and lifecycle interruptions in airplane mode.
2. Add supported-item finding with clear limits; measure detection recall and the time users need to locate an item.
3. Build an ARCore depth diagnostic on the phone before announcing distances. Record validity/coverage and errors at measured distances across lighting and surfaces. Integrate only after frame alignment and stale-data tests pass.
4. Benchmark compact vision-language candidates on consented representative still images. Compare false statements, omitted information, answer latency, memory peaks and thermal behavior. Do not use generated prose as the navigation controller.
5. Train and validate a narrowly scoped walking-awareness prototype with supervised real users. No claim of perfect environmental understanding or independent running safety.

## Primary sources

- Google device list: https://developers.google.com/ar/devices
- ARCore Depth: https://developers.google.com/ar/develop/depth
- ML Kit cost/offline overview: https://developers.google.com/ml-kit/guides
- Bundled OCR and Java APIs: https://developers.google.com/ml-kit/vision/text-recognition/v2/android
- SmolVLM2 model card: https://huggingface.co/HuggingFaceTB/SmolVLM2-500M-Video-Instruct
- Gemma 3n: https://ai.google.dev/gemma/docs/gemma-3n
- Native multimodal runtime: https://github.com/ggml-org/llama.cpp/blob/master/docs/multimodal.md
- Vosk Android: https://alphacephei.com/vosk/android
- Open Images: https://storage.googleapis.com/openimages/web/index.html
- Objects365: https://docs.ultralytics.com/datasets/detect/objects365/
- Gemini prices: https://ai.google.dev/gemini-api/docs/pricing
- Gemini quotas: https://ai.google.dev/gemini-api/docs/rate-limits
- Cloudflare allocation: https://developers.cloudflare.com/workers-ai/platform/pricing/
- Groq limits: https://console.groq.com/docs/rate-limits
