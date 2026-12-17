#!/usr/bin/env python3
"""アイテムの形の作り方の試し(依頼者の指示 2026-11-17)。塗りは item_style_demo の 4(厚塗りを縮める)のまま、形だけを 5 通りで作る。

  1 マス目の下書き: 16×16 のマスに手で形を置き、膨らませて丸める(細部を置けないので、形が太く単純になる)
  2 粘土: 丸い塊と棒をくっつけて溶かし合わせる(角が無く、つなぎ目が盛り上がる)
  3 削り出し: 直線の切り口だけ。面ごとに明るさを 1 つ(角ばった宝石のような形)
  4 一筆: 太さの変わる筆の線を数本(反り・払い・巻きで形に動きが出る)
  5 誇張: 今の形を、見せ場の側を大きく・反対側を細く・全体を弓なりに曲げる

  python3 tools/item_shape_demo.py   → tools/preview/item_shapes.png(MOD の絵は変えない)
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage
from scipy.cluster.vq import kmeans2

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import item_art3 as A              # noqa: E402
import item_art3_items             # noqa: E402,F401
import item_style_demo as D        # noqa: E402

N, S = 32, 8
R = N * S
YY, XX = np.mgrid[0:R, 0:R]
X = (XX + 0.5) / S                 # 32×32 の座標(小数)
Y = (YY + 0.5) / S
L2 = np.array([A.LIGHT[0], A.LIGHT[1]]) / math.hypot(A.LIGHT[0], A.LIGHT[1])


class Big:
    """8 倍の大きさで、素材と明るさの段を持つ板。"""

    def __init__(self):
        self.names = []
        self.mat = np.full((R, R), -1, int)
        self.tone = np.zeros((R, R), int)

    def idx(self, mat):
        if mat not in self.names:
            self.names.append(mat)
        return self.names.index(mat)

    def put(self, mask, mat, tone):
        self.mat[mask] = self.idx(mat)
        self.tone[mask] = (tone[mask] if isinstance(tone, np.ndarray) else tone)
        if mat == 'black':         # 穴・覗き窓は暗いまま
            self.tone[mask] = np.minimum(self.tone[mask], 2)

    def cut(self, mask):
        self.mat[mask] = -1

    def rgba(self, seam=True, ring=True):
        out = np.zeros((R, R, 4), float)
        filled = self.mat >= 0
        if seam:                   # 素材の境目に細い影の線
            edge = np.zeros((R, R), bool)
            for dy, dx in ((0, 1), (1, 0)):
                a, b = self.mat[:R - dy, :R - dx], self.mat[dy:, dx:]
                e = (a != b) & (a >= 0) & (b >= 0)
                edge[dy:, dx:] |= e
            edge = ndimage.binary_dilation(edge, iterations=2) & filled
            self.tone[edge] = 0
        for i, n in enumerate(self.names):
            rp = np.array(A.ramp(n), float)
            m = self.mat == i
            out[m, :3] = rp[self.tone[m]]
            out[m, 3] = 255
        if not ring:
            return out
        dist, (iy, ix) = ndimage.distance_transform_edt(~filled, return_indices=True)
        ring = (~filled) & (dist <= 0.85 * S)
        near = self.mat[iy, ix]
        for i, n in enumerate(self.names):
            m = ring & (near == i)
            out[m, :3] = A.ramp(n)[0]
            out[m, 3] = 255
        return out


def tones(h, mats=None, big=None):
    """高さの板から明るさの段(1〜5、つやのある素材は強い光で 6)。"""
    gy, gx = np.gradient(h, 1.0 / S)
    n = np.dstack([-gx, -gy, np.ones_like(h)])
    n /= np.linalg.norm(n, axis=2, keepdims=True)
    dot = n @ A.LIGHT
    t = np.where(dot < 0.65, 1 + 3 * np.clip(dot, 0, None) / 0.65, 4 + (dot - 0.65) / 0.35 * 1.7)
    t = np.clip(np.rint(t), 1, 5).astype(int)
    return t, dot


def shine(big, dot, level=0.975):
    for i, n in enumerate(big.names):
        if A.MAT[n][2] != 'matte':
            big.tone[(big.mat == i) & (dot > level) & (big.tone > 0)] = 6


# ---- 1 マス目の下書き ---------------------------------------------------------
LEGEND = {'s': 'steel', 'g': 'gold', 'l': 'leather', 'c': 'cork', 'G': 'glass', 'L': 'liq_green', 'i': 'ice', 't': 'stone', 'r': 'cloth_red',
          'b': 'brass', 'k': 'black'}
GRID = {
    'sword': """
..............ss
.............sss
............sss.
...........sss..
..........sss...
.........sss....
........sss.....
.......sss......
..g...sss.......
..gg.sss........
...ggss.........
...lggg.........
..ll..gg........
.ll....g........
gg..............
gg..............""",
    'flask': """
......cccc......
......cccc......
.....GGGGGG.....
......GGGG......
......GGGG......
......GGGG......
.....GGGGGG.....
....GGGGGGGG....
...GGLLLLLLGG...
..GGLLLLLLLLGG..
..GLLLLLLLLLLG..
..GLLLLLLLLLLG..
..GLLLLLLLLLLG..
..GGLLLLLLLLGG..
...GGGGGGGGGG...
....GGGGGGGG....""",
    'key': """
..ggggg.........
.gg...gg........
gg.....gg.......
g.......g.......
g.......g.......
gg.....gg.......
.gg...ggg.......
..ggggggg.......
......gggg......
........ggg.....
.........ggg....
........g.ggg...
.......gg..ggg..
..........g.ggg.
.........gg..gg.
................""",
    'crystal': """
.......ii.......
......iiii......
......iiii......
......iiii......
..i...iiii......
.iii..iiii...i..
.iii..iiii..iii.
.iii.iiiii..iii.
..iiiiiiiii.iii.
..iiiiiiiiiiii..
...iiiiiiiiiii..
...iiiiiiiiii...
..ttiiiiiiiitt..
.ttttiiiiitttt..
.tttttttttttt...
................""",
    'helm': """
......rrrr......
.....rrrrrrr....
....sssssrrrr...
...sssssssssr...
..ssssssssssss..
..ssssssssssss..
..ssssssssssss..
..bbbbbbbbbbbb..
..sskkkbbkkkss..
..sskkkbbkkkss..
..ssssbbbbssss..
..sss.sbbs.sss..
..sss..bb..sss..
..sss..bb..sss..
...ss......ss...
................""",
}


def grid(name):
    rows = [r.ljust(16, '.') for r in GRID[name].strip('\n').split('\n')]
    cell = 28.0 / 16
    gx = np.clip(((X - 2) / cell).astype(int), 0, 15)
    gy = np.clip(((Y - 2) / cell).astype(int), 0, 15)
    inside = (X >= 2) & (X < 30) & (Y >= 2) & (Y < 30)
    chars = sorted({c for r in rows for c in r if c != '.'})
    g = np.array([[c for c in r] for r in rows])
    soft = []
    for c in chars:
        m = ((g == c)[gy, gx] & inside).astype(float)
        soft.append(ndimage.gaussian_filter(m, 6.5))
    soft = np.array(soft)
    union = soft.sum(0)
    filled = union > 0.46
    big = Big()
    h = ndimage.gaussian_filter(filled.astype(float), 13) * 3.4
    for k, c in enumerate(chars):
        m = filled & (soft.argmax(0) == k)
        h += ndimage.gaussian_filter(m.astype(float), 5) * (0.9 if c not in 'kL' else -0.6)
    t, dot = tones(h)
    for k, c in enumerate(chars):
        big.put(filled & (soft.argmax(0) == k), LEGEND[c], t)
    out = big.rgba()
    return out, big, dot


# ---- 2 粘土 -------------------------------------------------------------------
def capsule(x0, y0, r0, x1, y1, r1):
    dx, dy = x1 - x0, y1 - y0
    ll = dx * dx + dy * dy
    t = np.clip(((X - x0) * dx + (Y - y0) * dy) / ll, 0, 1) if ll > 0 else np.zeros_like(X)
    return np.hypot(X - (x0 + t * dx), Y - (y0 + t * dy)) - (r0 + (r1 - r0) * t)


def circle_parts(cx, cy, rad, r, mat, n=10):
    pts = [(cx + rad * math.cos(2 * math.pi * i / n), cy + rad * math.sin(2 * math.pi * i / n)) for i in range(n + 1)]
    return [(a[0], a[1], r, b[0], b[1], r, mat) for a, b in zip(pts, pts[1:])]


CLAY = {
    'sword': [(12, 20, 3.4, 26.5, 5.5, 1.5, 'steel'), (8.5, 17.5, 2.0, 14.5, 23.5, 2.0, 'gold'), (10.5, 21.5, 1.7, 6.5, 25.5, 1.6, 'leather'),
              (5.2, 26.8, 2.5, 5.2, 26.8, 2.5, 'gold')],
    'flask': [(16, 20.5, 8.6, 16, 20.5, 8.6, 'liq_green'), (16, 12.5, 3.0, 16, 8.5, 2.6, 'glass'), (13.0, 8.6, 1.5, 19.0, 8.6, 1.5, 'glass'),
              (16, 5.2, 2.8, 16, 4.2, 2.6, 'cork')],
    'key': circle_parts(10, 10, 5.0, 2.0, 'gold') + [(13.5, 13.5, 1.9, 25.5, 25.5, 1.7, 'gold'), (21.5, 21.5, 1.5, 18.8, 24.2, 1.5, 'gold'),
                                                    (25.5, 25.5, 1.5, 22.8, 28.2, 1.5, 'gold'), (10, 10, 1.6, 10, 10, 1.6, 'ruby', True)],
    'crystal': [(8, 27, 3.0, 24, 27, 3.0, 'stone'), (11, 25, 3.4, 6, 12.5, 0.9, 'ice'), (21, 25, 3.4, 26.5, 14.5, 0.9, 'ice'),
                (16, 25, 4.8, 16, 4.5, 1.3, 'ice')],
    'helm': [(16, 14, 9.0, 16, 14, 9.0, 'steel'), (10, 18, 3.6, 10, 25.5, 3.0, 'steel'), (22, 18, 3.6, 22, 25.5, 3.0, 'steel'),
             (8, 15.5, 1.5, 24, 15.5, 1.5, 'brass'), (16, 15, 1.7, 16, 23.5, 1.4, 'brass'),
             (11.3, 19.2, 1.3, 13.6, 19.2, 1.3, 'black', True), (18.4, 19.2, 1.3, 20.7, 19.2, 1.3, 'black', True),
             (16, 5.2, 2.2, 22.5, 3.2, 1.3, 'cloth_red')],
}


def clay(name, k=1.5):
    parts = CLAY[name]
    ds = np.array([capsule(*p[:6]) for p in parts])
    d = -np.log(np.exp(-k * ds).sum(0)) / k
    filled = d < 0
    if name == 'key':
        filled &= np.hypot(X - 10, Y - 10) > 2.4
        filled |= ds[-1] < 0
    h = np.sqrt(np.clip(-d, 0, None)) * 2.3
    pick = (ds - np.arange(len(parts))[:, None, None] * 0.05).argmin(0)
    for i, p in enumerate(parts):
        if len(p) > 6:
            pick[ds[i] < 0] = i
            h[ds[i] < 0] -= 0.8 if p[6] == 'black' else -0.6
    t, dot = tones(h)
    big = Big()
    for i, p in enumerate(parts):
        big.put(filled & (pick == i), p[6], t)
    return big.rgba(), big, dot


# ---- 3 削り出し ---------------------------------------------------------------
def poly_mask(pts):
    im = Image.new('L', (R, R), 0)
    ImageDraw.Draw(im).polygon([(x * S, y * S) for x, y in pts], fill=255)
    return np.array(im) > 0


def facing(c, a, b):
    """扇の中心 c から見た辺 a-b の向きで明るさを決める。"""
    mx, my = (a[0] + b[0]) / 2 - c[0], (a[1] + b[1]) / 2 - c[1]
    ll = math.hypot(mx, my) or 1
    return int(np.clip(round(3.1 + 2.3 * (mx * L2[0] + my * L2[1]) / ll), 1, 5))


def fan(big, c, verts, mat, lift=0):
    for a, b in zip(verts, verts[1:] + verts[:1]):
        big.put(poly_mask([c, a, b]), mat, int(np.clip(facing(c, a, b) + lift, 1, 6)))


def ngon(cx, cy, r, n, rot=0.0, ry=None):
    return [(cx + r * math.cos(rot + 2 * math.pi * i / n), cy + (ry or r) * math.sin(rot + 2 * math.pi * i / n)) for i in range(n)]


def carve(name):
    b = Big()
    P = lambda pts, mat, tone: b.put(poly_mask(pts), mat, tone)      # noqa: E731
    if name == 'sword':
        P([(8.9, 18.9), (20.9, 6.9), (28, 4), (23, 9), (11, 21)], 'steel', 5)
        P([(11, 21), (23, 9), (28, 4), (25.1, 11.1), (13.1, 23.1)], 'steel', 3)
        P([(20.9, 6.9), (24.5, 3.2), (28, 4), (23, 9)], 'steel', 6)
        P([(8.0, 22.1), (9.9, 24.0), (6.3, 27.5), (4.5, 25.7)], 'leather', 3)
        P([(6.8, 16.2), (15.8, 25.2), (14.5, 26.5), (5.5, 17.5)], 'gold', 5)
        P([(5.5, 17.5), (14.5, 26.5), (12.8, 27.8), (4.2, 19.2)], 'gold', 2)
        P([(4.2, 25.2), (6.8, 27.8), (4.2, 28.4), (3.6, 27.8)], 'gold', 5)
        P([(6.8, 27.8), (4.2, 30.4), (1.6, 27.8), (4.2, 25.2), (3.6, 27.8), (4.2, 28.4)], 'gold', 2)
    elif name == 'flask':
        fan(b, (13.5, 18.5), ngon(16, 20.5, 9.2, 8, math.radians(22.5)), 'liq_green', lift=1)
        P([(10.2, 15.5), (13.2, 14.2), (12.2, 19.5), (10.0, 20.2)], 'liq_green', 6)
        P([(13, 12.6), (16, 12.6), (16, 7), (13.4, 7)], 'glass', 5)
        P([(16, 12.6), (19, 12.6), (18.6, 7), (16, 7)], 'glass', 3)
        P([(11.8, 7), (20.2, 7), (19.6, 5.2), (12.4, 5.2)], 'glass', 4)
        P([(13.4, 5.2), (16, 5.2), (16, 1.8), (14, 1.8)], 'cork', 4)
        P([(16, 5.2), (18.6, 5.2), (18, 1.8), (16, 1.8)], 'cork', 2)
    elif name == 'key':
        fan(b, (10, 10), ngon(10, 10, 6.6, 6, math.radians(15)), 'gold')
        b.cut(poly_mask(ngon(10, 10, 2.8, 4, math.radians(0))))
        P([(13.2, 11.6), (27.2, 25.6), (26.4, 26.4), (12.4, 12.4)], 'gold', 5)
        P([(12.4, 12.4), (26.4, 26.4), (25.6, 27.2), (11.6, 13.2)], 'gold', 2)
        P([(20.6, 21.4), (22.6, 23.4), (20.2, 25.8), (18.2, 23.8)], 'gold', 3)
        P([(24.2, 25.0), (26.2, 27.0), (23.8, 29.4), (21.8, 27.4)], 'gold', 2)
    elif name == 'crystal':
        P([(4, 27), (10, 25.5), (16, 27), (14, 30), (5, 30)], 'stone', 3)
        P([(16, 27), (23, 25.5), (28, 27), (27, 30), (14, 30)], 'stone', 2)
        P([(6, 27), (3.4, 16), (4.6, 10.5), (7, 17), (9, 27)], 'ice', 4)
        P([(9, 27), (7, 17), (4.6, 10.5), (9.6, 17), (12, 27)], 'ice', 2)
        P([(20, 27), (23, 18), (27.6, 12.5), (25, 19), (23, 27)], 'ice', 4)
        P([(23, 27), (25, 19), (27.6, 12.5), (28.2, 19.5), (26, 27)], 'ice', 2)
        P([(11.6, 27.5), (11.2, 10), (14.8, 10), (15, 27.5)], 'ice', 5)
        P([(15, 27.5), (14.8, 10), (20.6, 10), (20.2, 27.5)], 'ice', 3)
        P([(11.2, 10), (16, 2.6), (14.8, 10)], 'ice', 6)
        P([(14.8, 10), (16, 2.6), (20.6, 10)], 'ice', 4)
    elif name == 'helm':
        P([(14, 6.5), (12.5, 1.6), (20, 2.2), (27, 5.5), (19, 7)], 'cloth_red', 4)
        P([(19, 7), (27, 5.5), (28.4, 10.5), (22, 7.5)], 'cloth_red', 2)
        P([(9.5, 6), (22.5, 6), (25, 10.5), (7, 10.5)], 'steel', 5)
        P([(7, 10.5), (16, 10.5), (16, 28), (8.2, 26.5)], 'steel', 4)
        P([(16, 10.5), (25, 10.5), (23.8, 26.5), (16, 28)], 'steel', 2)
        P([(7.3, 13.4), (16, 14.8), (16, 18.2), (7.6, 16.8)], 'black', 2)
        P([(16, 14.8), (24.7, 13.4), (24.4, 16.8), (16, 18.2)], 'black', 1)
        P([(14.8, 10.5), (16, 10.5), (16, 28), (14.8, 27.6)], 'brass', 5)
        P([(16, 10.5), (17.2, 10.5), (17.2, 27.6), (16, 28)], 'brass', 3)
        for i in range(3):
            P(ngon(19.6 + (i % 2) * 1.8, 20 + i * 2.1, 0.55, 4), 'black', 1)
    return b.rgba(), b, None


# ---- 4 一筆 -------------------------------------------------------------------
def spline(pts, radii, step=0.35):
    if len(pts) == 1:
        return [(pts[0][0], pts[0][1], radii[0])]
    p = [pts[0]] + list(pts) + [pts[-1]]
    r = [radii[0]] + list(radii) + [radii[-1]]
    out = []
    for i in range(1, len(p) - 2):
        n = max(2, int(math.hypot(p[i + 1][0] - p[i][0], p[i + 1][1] - p[i][1]) / step))
        for j in range(n + 1):
            t = j / n
            c = []
            for a in (0, 1):
                p0, p1, p2, p3 = p[i - 1][a], p[i][a], p[i + 1][a], p[i + 2][a]
                c.append(0.5 * (2 * p1 + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (-p0 + 3 * p1 - 3 * p2 + p3) * t ** 3))
            out.append((c[0], c[1], r[i] + (r[i + 1] - r[i]) * (t * t * (3 - 2 * t))))
    return out


STROKE = {
    'sword': [([(5.5, 26.5), (3.2, 29.2), (6.5, 30.4)], [0.9, 0.7, 0.2], 'cloth_red'),
              ([(10.5, 21.5), (7, 25)], [1.5, 1.3], 'leather'),
              ([(8.5, 23), (15, 15.5), (21, 9.5), (25.5, 6), (29, 2.2)], [2.2, 3.0, 2.7, 2.0, 0.2], 'steel'),
              ([(5.2, 15.5), (8.5, 19), (11.5, 22), (14.5, 26.5)], [0.5, 1.9, 1.9, 0.5], 'gold'),
              ([(5.2, 27)], [2.1], 'gold')],
    'flask': [([(22.5, 15), (27, 16.5), (27, 21.5), (23, 24)], [1.0, 1.0, 1.0, 1.0], 'glass'),
              ([(14.5, 21)], [8.6], 'liq_green'),
              ([(14.5, 13.5), (15.2, 9.5), (18.2, 6.2)], [3.0, 2.2, 2.5], 'glass'),
              ([(20.0, 4.4)], [2.3], 'cork')],
    'key': [([(21.2, 20.4), (18.4, 23.4)], [1.3, 1.1], 'gold'), ([(24.6, 24.2), (22.0, 27.4), (23.4, 29.2)], [1.3, 1.1, 0.5], 'gold'),
            ([(27, 28), (20, 20), (14.2, 13.8), (13.6, 7.4), (8.4, 4.6), (4.6, 9.6), (8.6, 14.6), (12.2, 11.2), (9.4, 9.2)],
             [0.9, 1.5, 1.8, 2.0, 2.0, 2.0, 1.7, 1.1, 0.4], 'gold')],
    'crystal': [([(5, 27.5), (16, 29.6), (27, 27.5)], [1.4, 2.6, 1.4], 'stone'),
                ([(12.5, 27), (8.4, 20), (4.6, 10)], [3.0, 2.6, 0.2], 'ice'), ([(19.5, 27), (24, 21), (28.6, 13)], [3.0, 2.4, 0.2], 'ice'),
                ([(15.5, 27.5), (15.5, 16), (17.4, 2.6)], [4.4, 4.2, 0.2], 'ice')],
    'helm': [([(15, 6), (20, 2.4), (26.5, 4.6), (29.4, 12.5)], [1.4, 2.6, 2.5, 0.2], 'cloth_red'),
             ([(15, 15)], [9.0], 'steel'),
             ([(8, 17), (7.4, 22.5), (10.6, 28.4)], [3.0, 2.7, 0.6], 'steel'), ([(22, 17), (22.6, 22.5), (19.4, 28.4)], [3.0, 2.7, 0.6], 'steel'),
             ([(10, 19.4), (13.4, 20.2)], [1.4, 0.9], 'black'), ([(20, 19.4), (16.8, 20.2)], [1.4, 0.9], 'black'),
             ([(5.6, 16.4), (15, 13.4), (24.4, 16.4)], [0.8, 1.7, 0.8], 'brass'),
             ([(15, 13.4), (15, 24.5)], [1.5, 0.5], 'brass')],
}


def stroke(name):
    big = Big()
    dots = np.zeros((R, R))
    for pts, radii, mat in STROKE[name]:
        d = np.full((R, R), 99.0)
        hh = np.zeros((R, R))
        for cx, cy, r in spline(pts, radii):
            q = (X - cx) ** 2 + (Y - cy) ** 2
            d = np.minimum(d, np.sqrt(q) - r)
            hh = np.maximum(hh, np.sqrt(np.clip(r * r - q, 0, None)))
        m = d < 0
        if mat == 'black':
            hh = -hh
        t, dot = tones(hh)
        ringm = (d < 0.5) & ~m & (big.mat >= 0)       # 上に重ねた線の縁に影
        big.tone[ringm] = 0
        big.put(m, mat, t)
        dots[m] = dot[m]
    return big.rgba(seam=False), big, dots


# ---- 5 誇張 -------------------------------------------------------------------
BASE = {'sword': ('sword', (1, -1)), 'flask': ('ward_poison', (0, 1)), 'key': ('key_gale_cave', (-1, -1)), 'crystal': ('frost_crystal', (0, -1)),
        'helm': ('helm', (0, -1))}


def caricature(name, q=0.23, bend=2.4):
    src_name, head = BASE[name]
    src = np.array(A.draw(src_name).resize((R, R), Image.NEAREST)).astype(float)
    ys, xs = np.nonzero(src[..., 3] > 0)
    cx, cy = xs.mean(), ys.mean()
    w, v = np.linalg.eigh(np.cov(np.vstack([xs - cx, ys - cy])))
    a = v[:, 1]
    if a[0] * head[0] + a[1] * head[1] < 0:
        a = -a
    p = np.array([-a[1], a[0]])
    L = np.abs((xs - cx) * a[0] + (ys - cy) * a[1]).max()
    U = (XX - cx) * a[0] + (YY - cy) * a[1]
    V = (XX - cx) * p[0] + (YY - cy) * p[1]
    t = U / L
    inner = np.abs(t) <= 1
    ts = np.where(inner, t + q * (1 - t * t), t)
    sc = np.clip(1 / (1 - 2 * q * np.clip(t, -1, 1)), 0.55, 1.75)
    vs = (V - bend * S * (np.clip(t, -1, 1) ** 2 - 0.4)) / sc
    sx = np.rint(cx + ts * L * a[0] + vs * p[0]).astype(int)
    sy = np.rint(cy + ts * L * a[1] + vs * p[1]).astype(int)
    ok = (sx >= 0) & (sx < R) & (sy >= 0) & (sy < R)
    out = np.zeros_like(src)
    out[ok] = src[sy[ok], sx[ok]]
    ys, xs = np.nonzero(out[..., 3] > 0)             # 真ん中へ寄せる
    dx, dy = int(R / 2 - (xs.min() + xs.max()) / 2), int(R / 2 - (ys.min() + ys.max()) / 2)
    return ndimage.shift(out, (dy, dx, 0), order=0), None, None


METHODS = [('1', grid), ('2', clay), ('3', carve), ('4', stroke), ('5', caricature)]
ITEMS = ['sword', 'flask', 'key', 'crystal', 'helm']


def pick16(rgb, opaque, k=16):
    """減色。遠い色から順に種を取るので、小さい面の色(覗き窓の黒・飾りの赤)が大きい面の色に呑まれない。"""
    px = rgb[opaque].astype(float)
    u = np.unique(px, axis=0)
    seeds = [px.mean(0)]
    for _ in range(k - 1):
        d = np.min([((u - c) ** 2).sum(1) for c in seeds], axis=0)
        seeds.append(u[d.argmax()])
    c, lab = kmeans2(px, np.array(seeds), minit='matrix', iter=12)
    out = rgb.copy()
    out[opaque] = np.rint(c[lab]).astype(np.uint8)
    return out


def make(fn, name):
    out, big, dot = fn(name)
    if big is not None and dot is not None:
        shine(big, dot)
        out = big.rgba(seam=fn is not stroke)
    return D.paint_big(out, fn.__name__ + name, None if fn is caricature else pick16)


def main():
    os.makedirs(A.PREVIEW, exist_ok=True)
    K, P = 5, 10
    W = N * K + P
    rows = [('0', lambda n: D.painted(BASE[n][0]))] + [(lab, (lambda f: (lambda n: make(f, n)))(fn)) for lab, fn in METHODS]
    sheet = Image.new('RGBA', (len(ITEMS) * W + P + 14, len(rows) * W + P), (150, 148, 150, 255))
    d = ImageDraw.Draw(sheet)
    for j, (lab, fn) in enumerate(rows):
        d.text((4, P + j * W + N * K // 2 - 5), lab, fill=(20, 20, 24, 255))
        for i, n in enumerate(ITEMS):
            im = Image.fromarray(np.asarray(fn(n), np.uint8), 'RGBA').resize((N * K, N * K), Image.NEAREST)
            sheet.alpha_composite(im, (14 + P + i * W, P + j * W))
    sheet.save(os.path.join(A.PREVIEW, 'item_shapes.png'))
    print('item_shapes.png')


if __name__ == '__main__':
    main()
