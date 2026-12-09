"""
分类模型(best_n) 端侧一致性基线：Ultralytics .pt vs ONNX Runtime

预处理（与 ultralytics classify_transforms 一致）：
  最短边 Resize(224, BILINEAR) -> CenterCrop(224) -> ToTensor(/255) -> Normalize(0/1 恒等)
后处理：logits -> softmax -> top1

运行：python parity_cls.py
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

import cv2
import numpy as np
from PIL import Image

TOOLS = Path(__file__).resolve().parent
ROOT = TOOLS.parent.parent.parent.parent
MODEL_PT = ROOT / "best_n.pt"
MODEL_ONNX = TOOLS.parent / "models" / "best_n_cls.onnx"
TEST_DIRS = [ROOT / "测试图片", ROOT / "tomato-disease-detector" / "测试图片"]
SIZE = 224

NAMES = {
    0: "tomato bacterial leaf spot", 1: "tomato early blight", 2: "tomato late blight",
    3: "tomato leaf", 4: "tomato leaf mold", 5: "tomato mosaic virus",
    6: "tomato septoria leaf spot", 7: "tomato yellow leaf curl virus",
}


def preprocess(rgb: np.ndarray) -> np.ndarray:
    """最短边 224 等比缩放 -> 中心裁剪 224 -> /255 -> NCHW。"""
    h, w = rgb.shape[:2]
    # 与 torchvision T.Resize(224) 一致：最短边=224，长边 = int(224*long/short)（截断取整）
    if w <= h:
        nw, nh = SIZE, int(SIZE * h / w)
    else:
        nw, nh = int(SIZE * w / h), SIZE
    pil = Image.fromarray(rgb).resize((nw, nh), Image.BILINEAR)
    left = (nw - SIZE) // 2
    top = (nh - SIZE) // 2
    pil = pil.crop((left, top, left + SIZE, top + SIZE))
    arr = np.asarray(pil, dtype=np.float32) / 255.0
    return np.ascontiguousarray(arr.transpose(2, 0, 1))[None, ...]


def softmax(x: np.ndarray) -> np.ndarray:
    e = np.exp(x - x.max())
    return e / e.sum()


def run_ultralytics(images):
    from ultralytics import YOLO
    model = YOLO(str(MODEL_PT))
    out = {}
    for p in images:
        # ultralytics 内部会执行 cvtColor(BGR2RGB)，因此这里必须传 BGR
        bgr = cv2.imread(str(p))
        res = model.predict(source=bgr, device="cpu", verbose=False)[0]
        probs = res.probs
        out[p.name] = {
            "class_id": int(probs.top1),
            "class_name": NAMES[int(probs.top1)],
            "confidence": round(float(probs.top1conf), 4),
        }
    return out


def run_onnx(images):
    import onnxruntime as ort
    sess = ort.InferenceSession(str(MODEL_ONNX), providers=["CPUExecutionProvider"])
    name = sess.get_inputs()[0].name
    sess.run(None, {name: np.zeros((1, 3, SIZE, SIZE), dtype=np.float32)})
    out = {}
    for p in images:
        rgb = cv2.cvtColor(cv2.imread(str(p)), cv2.COLOR_BGR2RGB)
        # 该 ONNX 导出图已内置 softmax，输出即概率（无需再次 softmax）
        probs = sess.run(None, {name: preprocess(rgb)})[0][0]
        top = int(np.argmax(probs))
        out[p.name] = {"class_id": top, "class_name": NAMES[top], "confidence": round(float(probs[top]), 4)}
    return out


def main():
    images = []
    for d in TEST_DIRS:
        if d.is_dir():
            images += [p for p in sorted(d.iterdir())
                       if p.suffix.lower() in {".jpg", ".jpeg", ".png", ".webp"}]
    seen, uniq = set(), []
    for f in images:
        if f.name not in seen:
            seen.add(f.name)
            uniq.append(f)

    a, b = run_ultralytics(uniq), run_onnx(uniq)
    print(f"{'图片':<20}{'Ultralytics(best_n.pt)':<34}{'ONNX(best_n_cls)':<34}{'Δconf':>8}  判定")
    print("-" * 104)
    all_ok = True
    detail = {}
    for n in a:
        d = abs(a[n]["confidence"] - b[n]["confidence"])
        ok = a[n]["class_id"] == b[n]["class_id"] and d < 0.01
        all_ok = all_ok and ok
        detail[n] = {"ultralytics": a[n], "onnx": b[n], "delta": round(d, 5), "pass": bool(ok)}
        print(f"{n:<20}{a[n]['class_name'][:30]:<34}{b[n]['class_name'][:30]:<34}{d:>8.4f}  {'PASS' if ok else 'DIFF'}")
    print("-" * 104)
    print("结论：", "全部一致" if all_ok else "存在差异")
    (TOOLS / "parity_cls_reference.json").write_text(
        json.dumps({"all_pass": bool(all_ok), "detail": detail}, ensure_ascii=False, indent=2), encoding="utf-8")
    return 0 if all_ok else 1


if __name__ == "__main__":
    sys.exit(main())
