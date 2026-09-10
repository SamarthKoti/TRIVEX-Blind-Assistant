# Bundled model

The build expects `yolo26n.onnx`, generated from the official Ultralytics YOLO26n checkpoint by `tools/export_model.py`.

The export is fixed at 640 x 640, float32 RGB NCHW, batch 1. The script records the checkpoint and ONNX hashes in `model-manifest.json` and validates its tensors with ONNX Runtime.

Model weights are intentionally not fabricated or replaced with a demonstration model. Until the real export is present, the build stops with an actionable message. First setup downloads tools and weights; the installed app does not download anything and has no Internet permission.
