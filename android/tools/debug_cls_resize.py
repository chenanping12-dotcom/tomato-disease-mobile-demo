"""调试：确认 torchvision T.Resize(224) 的取整规则，用于 Kotlin 精确复刻。"""
import cv2
from pathlib import Path
from PIL import Image
import torchvision.transforms as T

ROOT = Path(__file__).resolve().parents[4]
NAMES = ["3.jpeg", "健康番茄.jpg", "4早疫病.jpeg", "2.jpeg", "5枯萎病.jpeg", "1.webp", "demo.jpg"]
resize = T.Resize(224, interpolation=T.InterpolationMode.BILINEAR)
for n in NAMES:
    p = ROOT / "测试图片" / n
    if not p.is_file():
        continue
    rgb = cv2.cvtColor(cv2.imread(str(p)), cv2.COLOR_BGR2RGB)
    h, w = rgb.shape[:2]
    out = resize(Image.fromarray(rgb))
    ow, oh = out.size
    short, long = (w, h) if w <= h else (h, w)
    print(f"{n:<16} orig=({w},{h}) tv=({ow},{oh}) "
          f"int={int(224 * long / short)} round={round(224 * long / short)} ceil={-(-224 * long // short)}")
