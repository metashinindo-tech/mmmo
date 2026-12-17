"""デザリア武具型の顕現の「異次元の裂け目」の絵(依頼者の指示 2026-11-19: 剣を異次元の裂け目から呼び出す演出)。python3 tools/gen_rift_fx.py

- rift_void.png(64×128): 裂け目の中(縦に細長い紡錘、ぎざぎざの縁)。黒に近い紫の奥に、遠くの星のような点と渦の筋。普通の透け(縁は抜く)。
- rift_edge.png(64×128): 裂け目の縁の光(白。色 = 願いの色は client/fx/ArmsRiftRender が掛ける。足し合わせの光)。
- rift_crack.png(128×128): 裂け目から空間へ走るひび(白。足し合わせ)。
- rift_shard.png(16×16): 裂け目へ吸い込まれる欠片(白。足し合わせ)。
同じ乱数で、縁の形は void と edge で揃える。出力: assets/mmmo/textures/fx/rift_*.png、確認は tools/preview/rift_fx.png
"""
import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo/textures/fx')
PREVIEW = os.path.join(HERE, 'preview')
SS = 4
W, H = 64, 128


def outline(rnd):
    """紡錘のぎざぎざの縁(上から下へ、左右の x の幅)。"""
    pts = []
    for i in range(H * SS + 1):
        t = i / (H * SS)
        base = math.sin(math.pi * t) ** 0.8 * (W * SS * 0.36)
        pts.append(base)
    # ぎざぎざ: 段の長さを変えた折れ線を足す
    jag = np.zeros(len(pts))
    y = 0
    while y < len(pts):
        n = rnd.randint(6, 18) * SS // 2
        amp = rnd.uniform(-0.28, 0.28)
        for k in range(n):
            if y + k < len(pts):
                jag[y + k] = amp * (1 - abs(k - n / 2) / (n / 2))
        y += n
    left = [p * (1 + jag[i]) for i, p in enumerate(pts)]
    right = [p * (1 - jag[len(pts) - 1 - i] * 0.8) for i, p in enumerate(pts)]
    return left, right


def lens_mask(left, right, shrink=0.0):
    im = Image.new('L', (W * SS, H * SS), 0)
    d = ImageDraw.Draw(im)
    cx = W * SS / 2
    poly = [(cx - l * (1 - shrink), i) for i, l in enumerate(left)] + [(cx + r * (1 - shrink), i) for i, r in reversed(list(enumerate(right)))]
    d.polygon(poly, fill=255)
    return im


def void_tex(left, right, rnd):
    mask = lens_mask(left, right)
    a = np.asarray(mask.resize((W, H), Image.LANCZOS)).astype(float) / 255
    yy, xx = np.mgrid[0:H, 0:W]
    # 奥の色: 真ん中ほど暗い紫、縁へ深い青紫。渦の筋
    cx, cy = W / 2, H / 2
    r = np.hypot((xx - cx) / (W * 0.4), (yy - cy) / (H * 0.5))
    ang = np.arctan2(yy - cy, (xx - cx) * 2.0)
    swirl = 0.5 + 0.5 * np.sin(ang * 3 + r * 9)
    base = np.stack([12 + 30 * r + 10 * swirl, 4 + 6 * r, 22 + 50 * r + 14 * swirl], -1)
    img = np.clip(base, 0, 255)
    # 遠くの星(小さな点)
    for _ in range(26):
        x, y = rnd.randint(0, W - 1), rnd.randint(0, H - 1)
        if a[y, x] > 0.8:
            v = rnd.uniform(140, 255)
            img[y, x] = [v * 0.85, v * 0.8, v]
    out = np.dstack([img, np.clip(a * 245, 0, 255)]).astype(np.uint8)
    return Image.fromarray(out, 'RGBA')


def edge_tex(left, right):
    outer = lens_mask(left, right)
    inner = lens_mask(left, right, shrink=0.22)
    ring = np.asarray(outer).astype(float) - np.asarray(inner).astype(float) * 0.85
    ring = np.clip(ring, 0, 255)
    im = Image.fromarray(ring.astype(np.uint8), 'L').resize((W, H), Image.LANCZOS)
    glow = im.filter(ImageFilter.GaussianBlur(3))
    v = np.clip(np.asarray(im).astype(float) + np.asarray(glow).astype(float) * 1.6, 0, 255)
    # 中は暗いまま(縁の光が内へ滲みすぎない)
    deep = np.asarray(lens_mask(left, right, shrink=0.32).resize((W, H), Image.LANCZOS)).astype(float) / 255
    v *= 1 - deep * 0.9
    return Image.fromarray(np.dstack([v, v, v, np.full_like(v, 255)]).astype(np.uint8), 'RGBA')


def crack_tex(rnd):
    S = 128
    im = Image.new('L', (S * SS, S * SS), 0)
    d = ImageDraw.Draw(im)
    c = S * SS / 2
    for k in range(9):
        a = k * math.tau / 9 + rnd.uniform(-0.25, 0.25)
        x, y, w = c, c, 3 * SS
        length = rnd.uniform(0.55, 0.95) * c
        steps = 7
        for s in range(steps):
            a += rnd.uniform(-0.45, 0.45)
            nx, ny = x + math.cos(a) * length / steps, y + math.sin(a) * length / steps
            d.line([(x, y), (nx, ny)], fill=255, width=max(1, int(w)))
            if rnd.random() < 0.3:
                b = a + rnd.choice([-1, 1]) * rnd.uniform(0.5, 1.0)
                d.line([(nx, ny), (nx + math.cos(b) * length / 6, ny + math.sin(b) * length / 6)], fill=180, width=max(1, int(w * 0.6)))
            x, y, w = nx, ny, w * 0.8
    # 真ん中は抜く(裂け目に重なる所)
    im = im.resize((S, S), Image.LANCZOS)
    glow = im.filter(ImageFilter.GaussianBlur(2))
    v = np.clip(np.asarray(im).astype(float) + np.asarray(glow).astype(float) * 1.2, 0, 255)
    yy, xx = np.mgrid[0:S, 0:S]
    rr = np.hypot(xx - S / 2, yy - S / 2) / (S / 2)
    v *= np.clip((1 - rr) * 1.6, 0, 1)
    return Image.fromarray(np.dstack([v, v, v, np.full_like(v, 255)]).astype(np.uint8), 'RGBA')


def shard_tex():
    S = 16
    im = Image.new('L', (S * SS, S * SS), 0)
    d = ImageDraw.Draw(im)
    c = S * SS / 2
    d.polygon([(c, c - 7 * SS), (c + 3 * SS, c), (c, c + 7 * SS), (c - 3 * SS, c)], fill=255)
    im = im.resize((S, S), Image.LANCZOS)
    glow = im.filter(ImageFilter.GaussianBlur(1.2))
    v = np.clip(np.asarray(im).astype(float) + np.asarray(glow).astype(float), 0, 255)
    return Image.fromarray(np.dstack([v, v, v, np.full_like(v, 255)]).astype(np.uint8), 'RGBA')


def main():
    rnd = random.Random(2611)
    left, right = outline(rnd)
    os.makedirs(OUT, exist_ok=True)
    tex = {'rift_void': void_tex(left, right, rnd), 'rift_edge': edge_tex(left, right), 'rift_crack': crack_tex(rnd), 'rift_shard': shard_tex()}
    for k, im in tex.items():
        im.save(os.path.join(OUT, k + '.png'))
    # 確認の絵: 暗い背景に、ひび + 裂け目の中 + 紫に染めた縁
    pv = Image.new('RGB', (420, 300), (40, 44, 52))
    crack = tex['rift_crack'].resize((256, 256), Image.NEAREST)
    tint = np.array([170, 120, 255]) / 255
    def add(base, im, at, tint_):
        b = np.asarray(base).astype(float)
        a = np.asarray(im.convert('RGB')).astype(float) * tint_
        x, y = at
        b[y:y + a.shape[0], x:x + a.shape[1]] = np.clip(b[y:y + a.shape[0], x:x + a.shape[1]] + a, 0, 255)
        return Image.fromarray(b.astype(np.uint8))
    pv = add(pv, crack, (20, 22), tint * 0.6)
    vd = tex['rift_void'].resize((128, 256), Image.NEAREST)
    pv.paste(vd, (84, 22), vd)
    pv = add(pv, tex['rift_edge'].resize((128, 256), Image.NEAREST), (84, 22), tint)
    for i, k in enumerate(['rift_void', 'rift_edge']):
        im = tex[k].resize((64, 128), Image.NEAREST)
        pv.paste(im, (300 + i * 60, 20), im if k == 'rift_void' else None)
    os.makedirs(PREVIEW, exist_ok=True)
    pv.save(os.path.join(PREVIEW, 'rift_fx.png'))
    print('rift fx', ', '.join(tex))


if __name__ == '__main__':
    main()
