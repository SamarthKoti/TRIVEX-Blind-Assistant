"""One-time model preparation. Android code and on-phone inference are entirely Java."""
from pathlib import Path
import hashlib
import json
import os
import shutil

ROOT = Path(__file__).resolve().parents[1]
WORK = ROOT / "work" / "model-export"
WORK.mkdir(parents=True, exist_ok=True)
os.environ["YOLO_CONFIG_DIR"] = str(WORK / "config")
os.environ["MPLCONFIGDIR"] = str(WORK / "matplotlib")
os.chdir(WORK)

import numpy as np
import onnx
import onnxruntime as ort
import ultralytics
from ultralytics import YOLO

model = YOLO("yolo26n.pt")
expected = (ROOT / "app/src/main/assets/models/coco-labels.txt").read_text(encoding="utf-8").splitlines()
if [model.names[i] for i in range(len(model.names))] != expected:
    raise RuntimeError("The model class ordering does not match the app's COCO labels.")
exported = Path(model.export(format="onnx", imgsz=640, batch=1, dynamic=False,
                             half=False, simplify=False, opset=17, end2end=False, device="cpu"))
onnx.checker.check_model(str(exported))
session = ort.InferenceSession(str(exported), providers=["CPUExecutionProvider"])
tensor = session.get_inputs()[0]
if tensor.shape != [1, 3, 640, 640] or tensor.type != "tensor(float)":
    raise RuntimeError("Unexpected model input")
output = session.run(None, {tensor.name: np.zeros((1, 3, 640, 640), dtype=np.float32)})[0]
if output.ndim != 3 or output.shape[0] != 1 or output.shape[1] != 84 or not np.isfinite(output).all():
    raise RuntimeError("Unexpected model output")
destination = ROOT / "app/src/main/assets/models"
destination.mkdir(parents=True, exist_ok=True)
shutil.copyfile(exported, destination / "yolo26n.onnx")
digest = lambda p: hashlib.sha256(Path(p).read_bytes()).hexdigest()
manifest = {"model": "YOLO26n", "dataset": "COCO", "classes": len(expected),
            "ultralytics": ultralytics.__version__, "input": tensor.shape,
            "output": list(output.shape), "checkpoint_sha256": digest(WORK / "yolo26n.pt"),
            "onnx_sha256": digest(exported), "license": "AGPL-3.0",
            "validation": "shape, finite-output smoke test; not a real-world accuracy benchmark"}
(destination / "model-manifest.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
print(json.dumps(manifest, indent=2))

