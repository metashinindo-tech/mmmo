"""正面(南から)と横(東から)の立面。python3 elev.py grid.bin out.png [px]"""
import struct, sys, re
import numpy as np
from PIL import Image
from render import COL, load
import os
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), os.environ.get('SHAPE_JAVA', '../../src/main/java/com/mmmo/world/ColossusShape.java'))).read()
names = re.findall(r'"([a-z_]+)"', re.search(r'M_NAMES = \{(.*?)\};', src, re.S).group(1))
g = load(sys.argv[1]) & 0xFF
px = int(sys.argv[3]) if len(sys.argv) > 3 else 4
ny, sz, sx = g.shape
def elev(axis, flip):
    # axis 1 = z(南から見る: k の大きい方が手前)、axis 2 = x(東から: i の大きい方が手前)
    a = g if axis == 1 else np.transpose(g, (0, 2, 1))   # (ny, depth, width)
    if axis == 2: a = a[:, :, ::-1]
    depth = a.shape[1]
    img = np.zeros((ny, a.shape[2], 3), np.uint8); img[:] = (150, 186, 220)
    solid = a > 0
    has = solid.any(axis=1)
    near = np.where(has, depth - 1 - np.argmax(solid[:, ::-1, :], axis=1), -999)   # (ny, width)
    for j in range(ny):
        for w in range(a.shape[2]):
            k = near[j, w]
            if k < 0: continue
            c = COL.get(names[a[j, k, w]], (255, 0, 255))
            # 左上からの光: 左と上の隣より手前なら明るく
            kl = near[j, w - 1] if w > 0 else k
            ku = near[j + 1, w] if j + 1 < ny else k
            sh = 1.0 + 0.10 * np.clip((k - (kl if kl >= 0 else k - 3)), -3, 3) + 0.10 * np.clip((k - (ku if ku >= 0 else k - 3)), -3, 3)
            f = (0.75 + 0.25 * (k / depth)) * sh
            img[ny - 1 - j, w] = [int(min(255, v * f)) for v in c]
    return Image.fromarray(img).resize((a.shape[2] * px, ny * px), Image.NEAREST)
a = elev(1, False); b = elev(2, False)
im = Image.new('RGB', (a.width + b.width + 10, a.height), (255, 255, 255)); im.paste(a, (0, 0)); im.paste(b, (a.width + 10, 0)); im.save(sys.argv[2])
