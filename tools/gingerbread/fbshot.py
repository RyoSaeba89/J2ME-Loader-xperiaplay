# Screenshot for Android 2.3 (no screencap): converts a pulled /dev/graphics/fb0 (Xperia Play:
# 480x854 visible, 32 bpp, stride 1920, double buffered) to PNG, picking the non-black buffer.
# Usage: python fbshot.py fb0.raw out.png
import sys
from PIL import Image

W, H, STRIDE, VIS_H = 480, 854, 1920, 854
raw = open(sys.argv[1], 'rb').read()
best = None
for off in (0, STRIDE * VIS_H):
    if off + STRIDE * H > len(raw):
        continue
    img = Image.frombuffer('RGBA', (W, H), raw[off:off + STRIDE * H], 'raw', 'RGBA', STRIDE, 1).convert('RGB')
    lit = sum(1 for p in img.resize((48, 85)).getdata() if sum(p) > 30)
    if best is None or lit > best[0]:
        best = (lit, img)
best[1].save(sys.argv[2])
