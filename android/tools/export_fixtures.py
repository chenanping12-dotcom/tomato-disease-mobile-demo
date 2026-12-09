"""
导出 Kotlin 单元测试夹具（fixtures）

产出目录：android/app/src/test/resources/fixtures/
  case_N.png            无损原始图（Kotlin 与 Python 解码一致）
  case_N_letterbox.png  Python LetterBox(auto,stride32) 结果（验证 Kotlin 预处理）
  case_N_raw.bin        ONNX 原始输出 float32（验证 Kotlin 后处理：解码+NMS+坐标还原）
  manifest.json         每张图的尺寸、anchors 数与期望检测结果

这样 JVM 单元测试可以真实执行 Kotlin 预处理/后处理代码并与 Python 侧逐值比对。

运行：python export_fixtures.py
"""
from __future__ import annotations

import json
import shutil
import struct
import sys
from pathlib import Path

import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from parity_check import (  # noqa: E402
    CLASS_NAMES, CLASS_NAMES_CN, CONF_THRES, IMG_SIZE, MODEL_ONNX, MODEL_PT,
    ROOT, TEST_DIRS, decode_output, preprocess_bgr,
)

OUT = Path(__file__).resolve().parent.parent / "app" / "src" / "test" / "resources" / "fixtures"


def main():
    import onnxruntime as ort
    if not MODEL_ONNX.is_file():
        print(f"缺少模型 {MODEL_ONNX}，请先运行 export_onnx.py", file=sys.stderr)
        return 2

    if OUT.exists():
        shutil.rmtree(OUT)
    OUT.mkdir(parents=True)

    sess = ort.InferenceSession(str(MODEL_ONNX), providers=["CPUExecutionProvider"])
    input_name = sess.get_inputs()[0].name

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

    manifest = {"conf_thres": CONF_THRES, "imgsz": IMG_SIZE, "cases": []}
    for idx, src in enumerate(uniq, start=1):
        im = cv2.imread(str(src))
        if im is None:
            print(f"跳过（无法解码）: {src.name}")
            continue
        tag = f"case{idx}"

        # 1) 原始图（无损 PNG，保证 Python/Kotlin 解码一致）
        cv2.imwrite(str(OUT / f"{tag}.png"), im)

        # 2) letterbox 结果
        tensor = preprocess_bgr(im)
        _, _, lb_h, lb_w = tensor.shape
        lb_img = (tensor[0].transpose(1, 2, 0)[:, :, ::-1] * 255.0).clip(0, 255).astype(np.uint8)
        cv2.imwrite(str(OUT / f"{tag}_letterbox.png"), lb_img)

        # 3) ONNX 原始输出
        raw = sess.run(None, {input_name: tensor})[0].astype(np.float32)
        (OUT / f"{tag}_raw.bin").write_bytes(raw.tobytes())

        # 4) 期望检测结果（Python 参考后处理）
        dets = decode_output(raw, im.shape[:2], (lb_h, lb_w))
        dets.sort(key=lambda d: -d["confidence"])

        manifest["cases"].append({
            "tag": tag,
            "source_name": src.name,
            "orig_w": int(im.shape[1]),
            "orig_h": int(im.shape[0]),
            "lb_w": int(lb_w),
            "lb_h": int(lb_h),
            "anchors": int(raw.shape[2]),
            "raw_len": int(raw.size),
            "expected": dets,
        })
        print(f"{tag}: {src.name} {im.shape[1]}x{im.shape[0]} -> {lb_w}x{lb_h}, "
              f"anchors={raw.shape[2]}, dets={len(dets)}")

    manifest["classes"] = [{"id": i, "en": CLASS_NAMES[i], "cn": CLASS_NAMES_CN[i]}
                           for i in range(len(CLASS_NAMES))]
    (OUT / "manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"\n夹具已导出至 {OUT}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
