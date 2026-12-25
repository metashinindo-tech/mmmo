#!/usr/bin/env python3
"""持ち物の画面の人の姿の後ろに置く、色紙を重ねた景色(地域ごと)と、タイトル画面の世界の地図を書く(依頼者の指示 2026-12-24)。
開発用の道具で jar に入れない。使い方: python3 tools/gen_paper_scenes.py [--title](要る物: numpy・pillow。確認は tools/preview/paper_scenes.png)

1. assets/mmmo/textures/gui/menu/back_<地域>.png: 64×104(GUI の 1 単位 = 1 画素。紙の札と同じ粗さ)。空の紙・日か月・3 枚の地形の紙。
   破れた口に白い繊維、下の紙へ影。寸法は ui/InventoryLayout.PRINT と同じ。
2. --title: textures/gui/menu/title_map.png(1280×720・128 色)。tools/preview/world_map.png(地形の確認の絵。GameTest が書く)から切り出す。
"""
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '../src/main/resources/assets/mmmo/textures/gui/menu')
W, H = 64, 104


def rgb(s):
    return np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], float)


def rough(r, n, amp, step):
    """段の付いたうねり(破れ口)。"""
    k = np.repeat(r.integers(-amp, amp + 1, n // step + 2), step)[:n]
    return k + r.integers(0, 2, n // 2 + 1).repeat(2)[:n]


def paste(img, mask, color, r):
    """色紙を 1 枚貼る: 影 → 白い縁 → 紙。"""
    s = np.zeros_like(mask)
    s[:-2] |= mask[2:]                      # 上へ落ちる影(地形の紙は下から重ねる)
    s[:, 1:] |= mask[:, :-1]
    img[s & ~mask] *= .72
    inner = mask.copy()
    inner[1:] &= mask[:-1]
    inner[:, 1:] &= mask[:, :-1]
    inner[:, :-1] &= mask[:, 1:]
    inner[:, 0] |= mask[:, 0]
    inner[:, -1] |= mask[:, -1]
    c = rgb(color)
    img[mask] = c * .45 + 255 * .55
    img[inner] = c * (1 + r.normal(0, .025, (H, W)))[inner][:, None]


X = np.arange(W)
Y = np.mgrid[0:H, 0:W][0]


def hills(r, base, amp, period, phase):
    return base - amp * np.sin(X / period + phase) + rough(r, W, 1, 5)


def mesas(r, base, tops):
    y = np.full(W, float(base))
    for x0, x1, top in tops:
        m = (X >= x0) & (X <= x1)
        y[m] = np.minimum(y[m], top)
        for d in range(1, 5):               # 斜めの裾
            for x in (x0 - d, x1 + d):
                if 0 <= x < W:
                    y[x] = min(y[x], top + d * 5)
    return y + rough(r, W, 0, 4)


def peaks(r, base, tops, slope=1.5):
    y = np.full(W, float(base))
    for cx, top in tops:
        y = np.minimum(y, top + np.abs(X - cx) * slope)
    return y + rough(r, W, 1, 3)


def trees(r, base, step, tall):
    """木立: 尖った梢の並び。"""
    y = np.full(W, float(base))
    for cx in range(int(r.integers(-3, 3)), W + 4, step):
        y = np.minimum(y, base - tall + r.integers(-3, 5) + np.abs(X - cx - r.integers(-1, 2)) * 2.4)
    return np.round(y / 2) * 2


def reeds(r, base):
    """葦: 太さ 2 の茎。"""
    y = np.full(W, float(base)) + rough(r, W, 1, 6)
    for cx in range(3, W - 2, 7):
        cx += int(r.integers(-2, 3))
        y[cx:cx + 2] = base - r.integers(7, 24)
    return y


# 地域: 空、日(色・x・y・半径)、奥から手前へ 3 枚(形・色)
def scenes(r):
    return {
        'riefe': ('a9cfd0', ('f6d77a', 45, 27, 10), [(hills(r, 58, 7, 11, .4), '86b39a'), (hills(r, 72, 6, 8, 2.2), '5f9468'), (hills(r, 88, 4, 13, .9), '3d6b4c')]),
        'elda': ('c9dcb8', ('fbf0d2', 19, 24, 9), [(trees(r, 66, 9, 20), '8fb69a'), (trees(r, 84, 13, 28), '4c7d63'), (hills(r, 92, 3, 9, 1), '2c5347')]),
        'calm': ('f0c987', ('d9583a', 20, 34, 11), [(mesas(r, 70, [(30, 47, 44), (6, 14, 55)]), 'd08a55'), (mesas(r, 82, [(50, 63, 60), (18, 26, 70)]), 'b0633d'), (hills(r, 92, 4, 9, 1.2), '7d3f2e')]),
        'glacie': ('b7cde0', ('fbf6e8', 46, 22, 8), [(peaks(r, 78, [(14, 40), (40, 50)]), 'dfe9ee'), (peaks(r, 90, [(56, 58), (26, 68)]), '9db8cf'), (hills(r, 92, 3, 10, .3), '5c7f9f')]),
        'noct': ('6a5f86', ('f0dca0', 45, 25, 9), [(hills(r, 64, 3, 9, 1), '574c74'), (reeds(r, 78), '42415f'), (reeds(r, 94), '2a2c44')]),
        'ashvel': ('8d8791', ('d2452f', 32, 40, 14), [(mesas(r, 78, [(24, 40, 52), (29, 35, 34), (8, 13, 62), (50, 56, 60)]), '6a6068'), (hills(r, 84, 4, 7, .5), '4a4149'), (hills(r, 94, 3, 12, 2), '2b252d')]),
    }


def scene(name, spec, r):
    sky, (sc, sx, sy, sr), layers = spec
    img = rgb(sky) * (1 + r.normal(0, .02, (H, W)))[:, :, None]
    yy, xx = np.mgrid[0:H, 0:W]
    wob = r.normal(0, .5, (H, W))
    paste(img, (yy - sy) ** 2 + (xx - sx) ** 2 < (sr + wob * .5) ** 2, sc, r)
    for line, color in layers:
        paste(img, Y >= np.round(line)[None, :], color, r)
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), 'RGB')


def title():
    m = Image.open(os.path.join(HERE, 'preview/world_map.png')).convert('RGB').crop((250, 250, 2250, 1375)).resize((1280, 720), Image.LANCZOS)
    a = np.asarray(m).astype(float)
    a = a * .74 + np.array([222, 196, 150]) * (a.mean(2, keepdims=True) / 255) * .40     # 紙の地図の色味
    Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).quantize(128, dither=Image.Dither.NONE).save(os.path.join(OUT, 'title_map.png'))


def main():
    r = np.random.default_rng(11)
    pv = Image.new('RGB', (6 * 200, 330), (42, 32, 48))
    for i, (name, spec) in enumerate(scenes(r).items()):
        im = scene(name, spec, r)
        im.save(os.path.join(OUT, f'back_{name}.png'))
        pv.paste(im.resize((W * 3, H * 3), Image.NEAREST), (i * 200 + 4, 8))
    os.makedirs(os.path.join(HERE, 'preview'), exist_ok=True)
    pv.save(os.path.join(HERE, 'preview/paper_scenes.png'))
    if '--title' in sys.argv:
        title()


if __name__ == '__main__':
    main()
