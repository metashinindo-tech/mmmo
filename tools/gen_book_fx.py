#!/usr/bin/env python3
"""攻撃エフェクト見本帳(依頼者の決定 2026-12-23)のうち、形を計算で描く絵: 花(色移り)・柱(火と闇)・筒(芯抜き)・光線・玉・毒の泡。
出力: assets/mmmo/textures/fx/book/。1 ブロック 24 ドット、1 コマ 1 tick。色は 7 通り(client/fx/PixelParticle の順)。確認は tools/preview/book_fx.png。
コマの並びは client/fx/book/BookArts と同じ数(BLOOM・PILLAR・TUBE・BEAM)。実行: python3 tools/gen_book_fx.py
"""
import os
import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
OUT = os.path.join(ROOT, 'src/main/resources/assets/mmmo/textures/fx/book')
NAMES = ['phys', 'fire', 'ice', 'thunder', 'wind', 'dark', 'holy']
# 色ごとの 3 色(明・中・暗)と、動きの形(0 火・1 氷・2 雷・3 風・4 闇)。client/fx/book/BookArts の EL と同じ
COL = {'phys': ('#ffffff', '#a0aabc', '#4a5468', 4), 'fire': ('#fff1c0', '#f08a24', '#b3301a', 0), 'ice': ('#f0fbff', '#8fd2f2', '#3a78b8', 1),
       'thunder': ('#ffffe6', '#f2cf45', '#a5761c', 2), 'wind': ('#eefff2', '#86d99a', '#2f7f52', 3), 'dark': ('#e9dcff', '#8a58e0', '#35186e', 4),
       'holy': ('#fffbe6', '#f0cf6a', '#b8862e', 2)}
BLOOM_N, BLOOM_V, PILLAR_N, PILLAR_V, TUBE_N, BEAM_N = 17, 3, 17, 3, 12, 14
SPK = [0.1, 0.95, 1.75, 2.5, 3.35, 4.2, 4.85, 5.7]
SPL = [1, 0.62, 0.9, 0.7, 1, 0.55, 0.85, 0.68]


def rgb(s):
    return np.array([int(s[i:i + 2], 16) for i in (1, 3, 5)], float)


def h(a, b=0.0):
    n = np.sin(np.asarray(a, float) * 127.1 + np.asarray(b, float) * 311.7) * 43758.5453
    return n - np.floor(n)


def cl(x, a=0.0, b=1.0):
    return np.clip(x, a, b)


def ez(x):
    return 1 - (1 - cl(x)) ** 3


def sm(x):
    x = cl(x)
    return x * x * (3 - 2 * x)


def vn(x, y):
    x, y = np.broadcast_arrays(np.asarray(x, float), np.asarray(y, float))
    i, j = np.floor(x), np.floor(y)
    a, b = sm(x - i), sm(y - j)
    t = h(i, j) * (1 - a) + h(i + 1, j) * a
    u = h(i, j + 1) * (1 - a) + h(i + 1, j + 1) * a
    return t * (1 - b) + u * b


def ramp(name):
    a, b, c = (rgb(x) for x in COL[name][:3])
    dk = c * 0.55
    g = lambda p, q, k: p + (q - p) * k
    return [a, g(a, b, .45), b, g(b, c, .4), g(b, c, .75)], [g(b, c, .65), c, g(c, dk, .5), dk]


def paint(idx, table):
    """idx: -1 = 透明、0〜 = table の番号。"""
    t = np.array([[0, 0, 0, 0]] + [[*c, 255] for c in table])
    return t[idx + 1].round().astype(np.uint8)


def bloom(name, s, sd):
    el = COL[name][3]
    up, low = ramp(name)
    s = s + 0.35
    fast = 1.8 if el == 2 else 1
    r = 25 * ez((s + .3) / 1.5)
    e1, e2, m = cl((s - 2) * fast / 7), cl((s - 7 / fast) * fast / 10), s * 1.1
    y, x = np.mgrid[-40:40, -40:40].astype(float)
    idx = np.full(x.shape, -1)
    if e2 >= 1:
        return paint(idx, up + low)
    u, v = x.copy(), y.copy()
    if el == 0:
        v = v + m * .75 * (.6 + vn(x * .25, sd) * 1.3)
        u = u * (1 + s * .03) + np.sin(y * .2 + s * .7) * s * .12
    if el == 1:
        v = v - m * .35
    if el == 3:
        u = u + m * 1.2
        v = v + np.sin(x * .16 + s * .8) * 4
    if el == 4:
        u, v = u * (1 + s * .11), v * (1 + s * .11)
    d = np.hypot(u, v)
    a = np.arctan2(v, u) + sd * 1.7
    lit = np.zeros_like(d)
    if el == 4:
        a = a + d * .045 * (1 + s * .25)
    if el == 3:
        a = a + d * .05
    if el in (1, 2):
        best, side, w = np.zeros_like(d), np.zeros_like(d), .34 if el == 1 else .17
        aa = np.mod(a, 6.283)
        for i, c in enumerate(SPK):
            c2 = c + (h(i, np.floor(s / 1.5)) - .5) * .5 if el == 2 else c
            z = np.mod(aa - c2 + 9.425, 6.283) - 3.1415
            L = SPL[(i + sd) % 8] * (1 - np.abs(z) / w)
            side = np.where(L > best, z, side)
            best = np.maximum(best, L)
        R = r * np.maximum(.34 if el == 1 else .2, best * 1.12)
        if el == 1:
            lit = np.where(side > 0, .24, -.2)
    else:
        R = r * (.52 + .3 * vn(np.cos(a) * 1.7 + 5 + sd * 3, np.sin(a) * 1.7 + 5) * 1.5 + .13 * np.sin(a * 7 + sd) + .14 * (vn(np.cos(a) * 6 + 9, np.sin(a) * 6 + sd * 5) - .5))
    n = .62 * vn(u * .11 + 7 + sd * 5, v * .11 + 7) + .38 * vn(u * .27 + 3, v * .27 + 3 + sd)
    z = d / max(1, r) if np.isscalar(R) else d / np.maximum(1, R)
    q, t1, t2 = n * .7 + z * .3, 1.0 - e1 * 1.05, 1.02 - e2 * 1.08
    lowi = 5 + cl(np.floor((n * 1.5 - .25 + z * .35 - lit) * 4), 0, 3)
    hot = max(0, 1 - s / 4.5)
    upi = cl(np.floor((z * 1.15 + (n - .5) * 1.1 + .12 - hot * .42 - lit) * 5), 0, 4)
    edge = np.where((q < t1 + .035) & (e1 < 1), 0, np.where((q < t1 + .07) & (e1 < 1), 1, lowi))
    c = np.where(q > t1, edge, upi)
    idx = np.where((d <= 40) & (d <= R) & ~((q > t1) & (q > t2)), c, -1).astype(int)
    return paint(idx, up + low)


def pillar(name, s, sd):
    el = COL[name][3]
    up, low = ramp(name)
    s = s + .35
    W, H = 56, 92
    top, e, sg = ez((s + .3) / 1.6), cl((s - 5) / 11), -1 if el == 0 else 1
    yy, x = np.mgrid[0:H, 0:W].astype(float)
    v = yy / H
    ww = (17 * (1 - v ** 1.8 * .75) if el == 0 else 10 + 11 * v ** 1.5) * np.sqrt(cl((top * (.86 + .14 * h(sd, 4)) - v) * 5)) * (.7 + .6 * vn(v * 5 + sg * s * .55, sd * 3 + 4)) * (1 - e * .35)
    cx = W / 2 + (vn(v * 3.5 + sg * s * .4, sd + 8) - .5) * 11 * v
    z = np.abs(x + .5 - cx) / np.maximum(.01, ww)
    n = .6 * vn(x * .17 + sd * 4 + (yy * .05 if el == 4 else 0), yy * .09 + sg * s * .95 + 40) + .4 * vn(x * .34, yy * .2 + sg * s * 1.5 + 60)
    t = cl(z * .55 + (n - .5) * .75 + s * .035 + v * .18 - (.35 if s < 2 else .05))
    ok = (v <= top) & (z <= 1) & (n * .75 + z * .35 + v * .12 <= 1.12 - e * 1.05)
    return paint(np.where(ok, np.floor(t * 8 + .5), -1).astype(int)[::-1], up + low)


def tube(name, s):
    a, b, c = (rgb(x) for x in COL[name][:3])
    s = s + .35
    W, H = 120, 22
    head, tl, w = 14 + 106 * ez(s / 1.2), cl((s - 4) / 7) ** 1.3 * 124, 11 if s < 5 else 11 - (s - 5) * .9
    y, x = np.mgrid[0:H, 0:W].astype(float)
    q = cl(np.minimum((x - tl) / 14, (head - x) / 12))
    r = np.maximum(.5, w / 2 * q)
    e, n = np.abs(y + .5 - H / 2) / r, h(np.floor(x / 2), y)
    ok = (x >= np.floor(tl)) & (x < head) & (e <= 1) & ~(n < cl((s - 3) / 8 - (x - tl) / 90) * .9)
    dark = c * .22
    idx = np.where(e > .68, 0 if s < 2.2 else 1, np.where(e > .42, 2, np.where(n > .93, 1, 3)))
    if s < 3.2:
        tipx = x - (head - 16)
        tip = (tipx >= 0) & (tipx < 16) & (np.abs(y + .5 - H / 2) <= (16 - tipx) * .55)
        idx, ok = np.where(tip, np.where(tipx > 8, 4, 0), idx), ok | tip
    return paint(np.where(ok, idx, -1).astype(int), [a, b, c * .75, dark, np.array([255., 255, 255])])


def beam(name, s):
    a, b, c, el = *(rgb(x) for x in COL[name][:3]), COL[name][3]
    W, H = 148, 34
    th, s2 = cl((s - 7) / 5), s + .35
    w0 = (14 if s < 1.2 else 10.5) * (1 - th * .82) * (.94 + .06 * np.sin(s2 * 2.6))
    y, x = np.mgrid[0:H, 0:W].astype(float)
    n1 = vn(x * .09 - s2 * 1.7, 3)
    wv = {0: (vn(x * .16 - s2 * 1.5, 9) - .35) * 5, 2: (h(np.floor(x / 4), s) - .4) * 4, 4: (n1 - .5) * 4}.get(el, (n1 - .5) * 1.6)
    r = np.maximum(.6, w0 / 2 + wv * (1 - th))
    z, n = np.abs(y + .5 - H / 2) / r, vn(x * .11 - s2 * 2.1, y * .32 + 7)
    ok = z <= 1
    if th > .35:
        ok &= vn(x * .13, s2 * .5 + 20) >= (th - .35) * 1.5
    if s < 1:
        idx = np.where(z < .72, 0, 2)
    elif el == 4 and name == 'dark':
        idx = np.where(z > .82, 2, np.where(z > .62, 1, np.where(n > .66, 4, 5)))
    else:
        idx = np.where(z > .84, 3, np.where(z > .55 + (n - .5) * .5, 2, np.where(n > .72, 2, np.where(z < .35, 0, 1))))
    return paint(np.where(ok, idx, -1).astype(int), [np.array([255., 255, 255]), a, b, c, rgb('#6a3cc0'), rgb('#1a0a34')])


def orb(name):
    a, b = rgb(COL[name][0]), rgb(COL[name][1])
    y, x = np.mgrid[-14:14, -14:14].astype(float)
    d = np.hypot(x + .5, y + .5)
    return paint(np.where(d < 7.2, 0, np.where(d < 9.8, 1, np.where(d < 12, 2, -1))).astype(int), [np.array([255., 255, 255]), a, b])


def bubble(r):
    y, x = np.mgrid[-11:11, -11:11].astype(float)
    d = np.hypot(x + .5, y + .5)
    n = -(x + .5) / r * .5 - (y + .5) / r * .6
    idx = np.where((n > .5) & (n < .74) & (d < r * .86), 0, np.where(d > r - 1, np.where(n > .1, 1, 5), np.where(n > .25, 2, np.where(n > -.3, 3, np.where(n > -.62, 4, 6)))))
    return paint(np.where(d <= r, idx, -1).astype(int), [rgb(c) for c in ('#f6ffe0', '#e8ffb8', '#a8ea5e', '#74c43a', '#54a02c', '#4c9a2a', '#8fdc4a')])


def save(a, name):
    Image.fromarray(a, 'RGBA').save(os.path.join(OUT, name + '.png'))
    return a


def main():
    os.makedirs(OUT, exist_ok=True)
    rows = []
    for n in NAMES:
        bl = save(np.vstack([np.hstack([bloom(n, s, v) for s in range(BLOOM_N)]) for v in range(BLOOM_V)]), 'bloom_' + n)
        rows.append(bl[:80])
        if COL[n][3] in (0, 4):
            rows.append(save(np.vstack([np.hstack([pillar(n, s, v) for s in range(PILLAR_N)]) for v in range(PILLAR_V)]), 'pillar_' + n)[:92])
        rows.append(np.hstack([x for x in save(np.vstack([tube(n, s) for s in range(TUBE_N)]), 'tube_' + n).reshape(TUBE_N, 22, 120, 4)]))
        rows.append(np.hstack([x for x in save(np.vstack([beam(n, s) for s in range(BEAM_N)]), 'beam_' + n).reshape(BEAM_N, 34, 148, 4)][:9]))
        save(orb(n), 'orb_' + n)
    for i, r in enumerate((6, 8, 10.5)):
        save(bubble(r), f'bubble_{i}')
    w = max(r.shape[1] for r in rows)
    sheet = Image.new('RGBA', (w, sum(r.shape[0] + 4 for r in rows)), (70, 90, 70, 255))
    y = 0
    for r in rows:
        im = Image.fromarray(r, 'RGBA')
        sheet.alpha_composite(im, (0, y))
        y += r.shape[0] + 4
    os.makedirs(os.path.join(ROOT, 'tools/preview'), exist_ok=True)
    sheet.save(os.path.join(ROOT, 'tools/preview/book_fx.png'))


if __name__ == '__main__':
    main()
