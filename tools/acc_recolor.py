#!/usr/bin/env python3
"""装飾品の絵: 依頼者が AI で作った 16×16 の絵(tools/item_src/acc/)の配色を、MOD の色の段(item_art3.ramp)に置き換える(依頼者の指示 2026-11-17)。
各絵を部位(金属・石・紐など)に分け、部位の中の明るさの順を保ったまま、決めた素材の 7 段(0 縁〜6 光)へ写す。

  python3 tools/acc_recolor.py   → tools/preview/acc_recolor.png(上 = 元、下 = 配色を変えた後)。MOD の絵はまだ変えない。
"""
import colorsys
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import item_art3 as A        # noqa: E402

SRC = os.path.join(A.ROOT, 'tools/item_src/acc')


def part_neck_gem(h, s, v):
    if s > 0.2 and (h > 0.65 or h < 0.02):
        return 'gem'
    return 'clasp' if s < 0.12 else 'cord'


def part_cross(h, s, v):
    return 'cord' if (h > 0.8 or h < 0.02) and s > 0.15 else 'cross'


def part_green_gem(h, s, v):
    return 'gem' if 0.25 < h < 0.5 and s > 0.08 else 'metal'


def part_red_gem(h, s, v):
    return 'gem' if s > 0.5 and (h > 0.9 or h < 0.05) else 'metal'


def part_teal_gem(h, s, v):
    return 'gem' if s > 0.5 else 'metal'


def one(h, s, v):
    return 'metal'


# 番号: (元の絵, 部位の分け方, 部位 → 素材, 仮の名前)
PLAN = [
    ('src01.png', part_neck_gem, {'cord': 'black', 'clasp': 'gold', 'gem': 'ruby'}, '紅玉の首飾り'),
    ('src02.png', one, {'metal': 'gold'}, '金の珠鎖'),
    ('src03.png', part_cross, {'cord': 'cloth_red', 'cross': 'silver'}, '銀の十字'),
    ('src04.png', part_green_gem, {'metal': 'silver', 'gem': 'sapphire'}, '蒼玉の銀の指輪'),
    ('src05.png', one, {'metal': 'bluesteel'}, '蒼鉄の鎖輪'),
    ('src06.png', one, {'metal': 'copper'}, '赤銅の指輪'),
    ('src07.gif', part_red_gem, {'metal': 'gold', 'gem': 'amethyst'}, '紫晶の金の指輪'),
    ('src08.png', one, {'metal': 'brass'}, '真鍮の重ね腕輪'),
    ('src09.png', one, {'metal': 'ivory'}, '象牙の腕輪'),
    ('src10.png', part_teal_gem, {'metal': 'silver', 'gem': 'ruby'}, '紅玉の双輪'),
]


def lum(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def recolor(file, classify, mats):
    im = np.array(Image.open(os.path.join(SRC, file)).convert('RGBA'))
    op = im[..., 3] > 0
    parts = {}
    lab = np.full(im.shape[:2], '', object)
    for y, x in zip(*np.nonzero(op)):
        c = tuple(int(t) for t in im[y, x, :3])
        h, s, v = colorsys.rgb_to_hsv(*(t / 255 for t in c))
        p = classify(h, s, v)
        if s < 0.08 and v > 0.95:                       # 白い光は隣の部位に合わせる
            p = None
        lab[y, x] = p
    for y, x in zip(*np.nonzero(op)):
        if lab[y, x] is None:
            nb = [lab[yy, xx] for yy, xx in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1))
                  if 0 <= yy < 16 and 0 <= xx < 16 and lab[yy, xx] not in ('', None)]
            lab[y, x] = max(set(nb), key=nb.count) if nb else next(iter(mats))
        parts.setdefault(lab[y, x], set()).add(tuple(int(t) for t in im[y, x, :3]))
    out = np.zeros_like(im)
    for p, cols in parts.items():
        ls = sorted(lum(c) for c in cols)
        lo, hi = ls[0], ls[-1]
        rp = A.ramp(mats[p])
        for y, x in zip(*np.nonzero(lab == p)):
            L = lum(im[y, x, :3])
            t = 0 if hi == lo else int(round((L - lo) / (hi - lo) * 6))
            out[y, x, :3] = rp[t]
            out[y, x, 3] = 255
    return im, out


def main():
    os.makedirs(A.PREVIEW, exist_ok=True)
    K, W = 8, 16 * 8 + 12
    sheet = Image.new('RGBA', (len(PLAN) * W + 12, 2 * W + 24), (150, 148, 150, 255))
    d = ImageDraw.Draw(sheet)
    for i, (file, cls, mats, _name) in enumerate(PLAN):
        a, b = recolor(file, cls, mats)
        for j, im in enumerate((a, b)):
            sheet.alpha_composite(Image.fromarray(im, 'RGBA').resize((16 * K, 16 * K), Image.NEAREST), (12 + i * W, 6 + j * W))
        d.text((12 + i * W, 2 * W + 6), str(i + 1), fill=(10, 10, 14, 255))
    sheet.save(os.path.join(A.PREVIEW, 'acc_recolor.png'))
    print('acc_recolor.png')


if __name__ == '__main__':
    main()
