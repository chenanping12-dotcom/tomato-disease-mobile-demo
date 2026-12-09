"""调试：抓取 Ultralytics 实际送入模型的张量，与本地 letterbox 实现逐像素比对。"""
from pathlib import Path
import numpy as np
import cv2
from ultralytics import YOLO
from ultralytics.engine.predictor import BasePredictor

ROOT = Path(__file__).resolve().parents[4]
IMGS = [ROOT / "测试图片" / "4早疫病.jpeg", ROOT / "测试图片" / "3.jpeg", ROOT / "测试图片" / "1.webp"]

captured = {}
orig_preprocess = BasePredictor.preprocess


def hooked(self, im):
    out = orig_preprocess(self, im)
    captured["tensor"] = out.detach().cpu().numpy().copy()
    return out


BasePredictor.preprocess = hooked

from ultralytics.data.augment import LetterBox  # noqa: E402

model = YOLO(str(ROOT / "tomato-disease-detector" / "best.pt"))
lb = LetterBox((640, 640), auto=False, stride=32, scaleup=True, center=True)


def mine(im_bgr):
    x = lb(image=im_bgr)
    x = x[:, :, ::-1].transpose(2, 0, 1)
    x = np.ascontiguousarray(x, dtype=np.float32) / 255.0
    return x[None, ...]


for p in IMGS:
    im = cv2.imread(str(p))
    captured.clear()
    model.predict(source=im, conf=0.35, iou=0.45, device="cpu", verbose=False)
    a = captured["tensor"].astype(np.float32)
    b = mine(im)
    diff = np.abs(a - b)
    print(f"{p.name}: ultra shape={a.shape} mine={b.shape} maxdiff={diff.max():.6f} meandiff={diff.mean():.8f}")
    if diff.max() > 1e-6:
        idx = np.unravel_index(np.argmax(diff), diff.shape)
        print(f"   max at {idx}: ultra={a[idx]:.6f} mine={b[idx]:.6f}")
        # 逐通道最大差
        for c in range(3):
            print(f"   channel {c}: maxdiff={diff[0, c].max():.6f}")
