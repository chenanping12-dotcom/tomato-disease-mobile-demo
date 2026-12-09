from pathlib import Path
import cv2
from PIL import Image

ROOT = Path(__file__).resolve().parents[4]
d = ROOT / "测试图片"
print("dir exists:", d.is_dir())
for p in sorted(d.iterdir()):
    ok_cv = cv2.imread(str(p)) is not None
    try:
        ok_pil = Image.open(str(p)).size
    except Exception as e:
        ok_pil = f"ERR {e}"
    print(f"{p.name!r:28} size={p.stat().st_size:>8} cv2={ok_cv} pil={ok_pil} path={str(p)}")
