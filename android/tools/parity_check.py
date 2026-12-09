"""
Android 端侧推理一致性基线脚本（Python 侧参考实现）

用途：
1. 用 Ultralytics(best.pt) 跑出「网页版后端」的真实结果 —— REFERENCE_A（业务 Ground Truth）
2. 用 onnxruntime(best.onnx) + 与 Kotlin AIModelManager 逐行同构的解码 —— REFERENCE_B
3. 对比 A/B 的类别 / 置信度 / 框坐标，生成 parity_reference.json

REFERENCE_B 是 Kotlin 端移植蓝本，几何部分直接调用 ultralytics 官方算子，保证与网页版一致：
  - LetterBox(640, auto=False, stride=32, pad=114, INTER_LINEAR) + BGR->RGB + /255
  - ONNX 输出 (1,14,8400)：前 4 维 cxcywh（640 空间），后 10 维已内置 sigmoid
  - conf > 0.35 -> cxcywh 转 xyxy -> scale_boxes 回原图坐标
  - torchvision.ops.nms 类感知 NMS（IoU 0.45，类别偏移 7680，max_det 300）

运行：
  python parity_check.py
"""
from __future__ import annotations

import json
import sys
import time
from pathlib import Path

import cv2
import numpy as np
import torch
from torchvision.ops import nms
from ultralytics.data.augment import LetterBox

ROOT = Path(__file__).resolve().parents[4]
MODEL_PT = ROOT / "tomato-disease-detector" / "best.pt"
MODEL_ONNX = Path(__file__).resolve().parent.parent / "models" / "best_dynamic.onnx"
TEST_DIRS = [ROOT / "测试图片", ROOT / "tomato-disease-detector" / "测试图片"]

CONF_THRES = 0.35
IOU_THRES = 0.45
IMG_SIZE = 640
MAX_DET = 300
MAX_WH = 7680  # ultralytics 类感知 NMS 的类别偏移量

CLASS_NAMES = [
    "Bacterial Spot", "Early Blight", "Healthy", "Late Blight", "Leaf Mold",
    "Leaf Miner", "Mosaic Virus", "Septoria", "Spider Mites", "Yellow Leaf Curl Virus",
]
CLASS_NAMES_CN = [
    "细菌性斑点病", "早疫病", "健康", "晚疫病", "叶霉病",
    "斑潜蝇", "花叶病毒病", "斑枯病", "红蜘蛛", "黄叶卷曲病毒病",
]

# 网页版 Ultralytics predict 默认走 rect(最小矩形) + stride 32 对齐，等价于 auto=True
_LETTERBOX = LetterBox((IMG_SIZE, IMG_SIZE), auto=True, stride=32, scaleup=True, center=True)


# ---------------------------------------------------------------- 预处理
def preprocess_bgr(im_bgr: np.ndarray):
    """返回 (1,3,H,W) float32 NCHW RGB 张量；H/W 为 32 对齐的最小矩形（<=640）。"""
    lb = _LETTERBOX(image=im_bgr)                    # HWC BGR
    img = lb[:, :, ::-1].transpose(2, 0, 1)          # BGR->RGB, HWC->CHW
    img = np.ascontiguousarray(img, dtype=np.float32) / 255.0
    return img[None, ...]


def scale_to_origin(boxes: np.ndarray, orig_hw, lb_hw) -> np.ndarray:
    """等价于 ultralytics ops.scale_boxes(img1_shape=lb_hw, boxes, img0_shape=orig_hw)。"""
    oh, ow = orig_hw
    lh, lw = lb_hw
    gain = min(lh / oh, lw / ow)
    pad_x = round((lw - round(ow * gain)) / 2 - 0.1)
    pad_y = round((lh - round(oh * gain)) / 2 - 0.1)
    boxes[:, 0] -= pad_x
    boxes[:, 1] -= pad_y
    boxes[:, 2] -= pad_x
    boxes[:, 3] -= pad_y
    boxes /= gain
    boxes[:, 0::2] = np.clip(boxes[:, 0::2], 0, ow)
    boxes[:, 1::2] = np.clip(boxes[:, 1::2], 0, oh)
    return boxes


# ---------------------------------------------------------------- 后处理
def decode_output(preds: np.ndarray, orig_hw, lb_hw) -> list[dict]:
    """preds: (1, 14, N) -> 原图坐标下的检测结果（conf>0.35 + 类感知 NMS）。"""
    p = np.transpose(preds[0])               # (8400, 14)
    boxes_cxcywh = p[:, :4]
    cls_scores = p[:, 4:]                    # 已内置 sigmoid

    class_ids = np.argmax(cls_scores, axis=1)
    scores = np.max(cls_scores, axis=1)
    mask = scores > CONF_THRES
    boxes_cxcywh, scores, class_ids = boxes_cxcywh[mask], scores[mask], class_ids[mask]
    if boxes_cxcywh.shape[0] == 0:
        return []

    cx, cy, bw, bh = boxes_cxcywh[:, 0], boxes_cxcywh[:, 1], boxes_cxcywh[:, 2], boxes_cxcywh[:, 3]
    boxes = np.stack([cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2], axis=1)
    boxes = scale_to_origin(boxes, orig_hw, lb_hw)

    offset = torch.from_numpy(np.ascontiguousarray(boxes + class_ids.reshape(-1, 1) * MAX_WH, dtype=np.float32))
    keep = nms(offset, torch.from_numpy(np.ascontiguousarray(scores, dtype=np.float32)), IOU_THRES).numpy()
    keep = keep[:MAX_DET]

    return [
        {
            "class_id": int(class_ids[i]),
            "class_name_cn": CLASS_NAMES_CN[int(class_ids[i])],
            "class_name_en": CLASS_NAMES[int(class_ids[i])],
            "confidence": round(float(scores[i]), 4),
            "bbox": [round(float(v), 2) for v in boxes[i].tolist()],
        }
        for i in keep
    ]


# ---------------------------------------------------------------- 参考推理
def run_ultralytics(images):
    from ultralytics import YOLO
    model = YOLO(str(MODEL_PT))
    out = {}
    for path in images:
        im = cv2.imread(str(path))
        res = model.predict(source=im, conf=CONF_THRES, iou=IOU_THRES, device="cpu", verbose=False)[0]
        dets = []
        for b in (res.boxes or []):
            cid = int(b.cls[0].item())
            dets.append({
                "class_id": cid,
                "class_name_cn": CLASS_NAMES_CN[cid],
                "class_name_en": CLASS_NAMES[cid],
                "confidence": round(float(b.conf[0].item()), 4),
                "bbox": [round(float(v), 2) for v in b.xyxy[0].tolist()],
            })
        dets.sort(key=lambda d: -d["confidence"])
        out[path.name] = dets
    return out


def run_onnx(images, onnx_path):
    import onnxruntime as ort
    sess = ort.InferenceSession(str(onnx_path), providers=["CPUExecutionProvider"])
    input_name = sess.get_inputs()[0].name
    sess.run(None, {input_name: np.zeros((1, 3, IMG_SIZE, IMG_SIZE), dtype=np.float32)})
    out = {}
    for path in images:
        im = cv2.imread(str(path))
        tensor = preprocess_bgr(im)
        preds = sess.run(None, {input_name: tensor})[0]
        dets = decode_output(preds, im.shape[:2], tensor.shape[2:])
        dets.sort(key=lambda d: -d["confidence"])
        out[path.name] = dets
    return out


def collect_images():
    files = []
    for d in TEST_DIRS:
        if d.is_dir():
            files += [p for p in sorted(d.iterdir())
                      if p.suffix.lower() in {".jpg", ".jpeg", ".png", ".webp"}]
    seen, uniq = set(), []
    for f in files:
        if f.name not in seen:
            seen.add(f.name)
            uniq.append(f)
    return uniq


def fmt(dets):
    if not dets:
        return "无检出"
    d = dets[0]
    return f"{d['class_name_cn']} {d['confidence']:.3f} n={len(dets)}"


def main():
    images = collect_images()
    if not images:
        print("未找到测试图片", file=sys.stderr)
        return 2
    print(f"测试图片 {len(images)} 张\n")

    t0 = time.perf_counter(); ref_a = run_ultralytics(images); t_a = (time.perf_counter() - t0) * 1000
    t0 = time.perf_counter(); ref_b = run_onnx(images, MODEL_ONNX);  t_b = (time.perf_counter() - t0) * 1000

    print(f"{'图片':<20}{'Ultralytics(best.pt)':<26}{'ONNX(best.onnx)':<26}{'Δconf':>8}{'Δbox':>8}  判定")
    print("-" * 100)
    all_ok = True
    detail = {}
    for name in ref_a:
        a, b = ref_a[name], ref_b[name]
        same_count = len(a) == len(b)
        same_cls = [d["class_id"] for d in a] == [d["class_id"] for d in b]
        dconf = max((abs(x["confidence"] - y["confidence"]) for x, y in zip(a, b)), default=0.0)
        dbox = max((max(abs(p - q) for p, q in zip(x["bbox"], y["bbox"])) for x, y in zip(a, b)), default=0.0)
        ok = same_count and same_cls and dconf < 0.01 and dbox < 2.0
        all_ok = all_ok and ok
        detail[name] = {
            "ultralytics": a, "onnx": b,
            "same_count": same_count, "same_class": same_cls,
            "max_conf_diff": round(float(dconf), 5), "max_box_diff_px": round(float(dbox), 3),
            "pass": bool(ok),
        }
        print(f"{name:<20}{fmt(a):<26}{fmt(b):<26}{dconf:>8.4f}{dbox:>8.2f}  {'PASS' if ok else 'DIFF'}")

    print("-" * 100)
    print(f"Ultralytics 总耗时 {t_a:.0f} ms | ONNX Runtime 总耗时 {t_b:.0f} ms")
    print(f"结论：{'全部一致' if all_ok else '存在差异'}")

    out_path = Path(__file__).parent / "parity_reference.json"
    out_path.write_text(json.dumps({
        "conf_thres": CONF_THRES, "iou_thres": IOU_THRES, "imgsz": IMG_SIZE,
        "all_pass": bool(all_ok), "detail": detail,
    }, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"基线已写入 {out_path}")
    return 0 if all_ok else 1


if __name__ == "__main__":
    sys.exit(main())
