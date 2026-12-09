"""
导出 Android 端侧可用的动态尺寸 ONNX 模型（不重新训练，仅格式转换）

- 源权重：tomato-disease-detector/best.pt（YOLOv8s, 10 类检测, 不改动权重）
- 目标  ：android/models/best_dynamic.onnx（opset 17, dynamic=True）
- 原因  ：Ultralytics predict 默认 rect -> auto letterbox（32 对齐最小矩形），
          输入尺寸随图片变化（如 448x640），静态 640x640 ONNX 无法复现，
          必须使用动态 H/W 轴才能得到与网页版完全一致的结果。

运行：python export_onnx.py [--fp16]
"""
from __future__ import annotations

import shutil
import sys
import time
from pathlib import Path

TOOLS = Path(__file__).resolve().parent
EXPORT_DIR = TOOLS / "_export"
SRC_PT = EXPORT_DIR / "best.pt"
ANDROID_MODELS = TOOLS.parent / "models"


def main():
    fp16 = "--fp16" in sys.argv
    from ultralytics import YOLO

    if not SRC_PT.is_file():
        print(f"缺少源权重 {SRC_PT}", file=sys.stderr)
        return 2

    ANDROID_MODELS.mkdir(parents=True, exist_ok=True)
    t0 = time.perf_counter()
    model = YOLO(str(SRC_PT))
    out = model.export(
        format="onnx",
        imgsz=640,
        dynamic=True,
        half=fp16,
        opset=17,
        simplify=False,
        nms=False,
        device="cpu",
    )
    produced = Path(out)
    target = ANDROID_MODELS / ("best_dynamic_fp16.onnx" if fp16 else "best_dynamic.onnx")
    shutil.move(str(produced), str(target))
    dt = (time.perf_counter() - t0) * 1000

    import onnx
    m = onnx.load(str(target), load_external_data=False)
    print(f"导出完成 ({dt:.0f} ms): {target.name}")
    print(f"  size   : {target.stat().st_size / 1024 / 1024:.1f} MB")
    print(f"  opset  : {[(o.domain, o.version) for o in m.opset_import]}")
    print("  inputs :", [(i.name, [d.dim_value or d.dim_param for d in i.type.tensor_type.shape.dim]) for i in m.graph.input])
    print("  outputs:", [(o.name, [d.dim_value or d.dim_param for d in o.type.tensor_type.shape.dim]) for o in m.graph.output])
    return 0


if __name__ == "__main__":
    sys.exit(main())
