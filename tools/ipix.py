"""16×16 アイテム絵の道具(参考画像の作風: 色相をずらした暗い縁取り、左上からの光で塊ごとに丸く塗る、ハイライトの点)。

絵は文字の格子で描く。文字ごとに (色の階調, 質感[, 明るさのずらし]) を割り当てる。'.' は透明、'#' は隣の塊の深い影の色の線。
"""
import colorsys
import math

import numpy as np
from PIL import Image


def _toward(h, amt):
    target = 0.72 if amt < 0 else 0.14
    d = (target - h + 0.5) % 1 - 0.5
    return h + math.copysign(min(abs(amt), abs(d)), d)


def ramp(hexbase, sat=1.0):
    """地の色(3番)から 0 縁取り〜5 最明 の6段。影は青紫へ、光は黄へ。"""
    r, g, b = [int(hexbase[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    h, s, v = colorsys.rgb_to_hsv(r, g, b)
    steps = [(0.26, 0.18, -0.09), (0.5, 0.12, -0.055), (0.74, 0.06, -0.025), (1.0, 0.0, 0.0), (1.2, -0.12, 0.03), (1.42, -0.32, 0.06)]
    out = []
    for k, ds, dh in steps:
        hh = _toward(h, dh) % 1
        ss = min(1, max(0, (s + ds * (1 if s > 0.1 else 0.3)) * sat))
        vv = v * k
        if vv > 1:
            ss = max(0, ss - (vv - 1) * 1.4)
            vv = 1
        out.append([int(round(c * 255)) for c in colorsys.hsv_to_rgb(hh, ss, vv)])
    return np.array(out, np.uint8)


def parse(grid):
    rows = [r for r in grid.strip('\n').split('\n')]
    rows = [r.rstrip() for r in rows]
    w = max(len(r) for r in rows)
    g = np.array([list(r.ljust(w, '.')) for r in rows])
    return g


def center(g, n=16):
    ys, xs = np.nonzero(g != '.')
    y0, y1, x0, x1 = ys.min(), ys.max(), xs.min(), xs.max()
    h, w = y1 - y0 + 1, x1 - x0 + 1
    out = np.full((n, n), '.', dtype='<U1')
    oy = (n - h) // 2
    ox = (n - w) // 2
    sub = g[y0:y1 + 1, x0:x1 + 1]
    hh, ww = min(h, n), min(w, n)
    out[oy:oy + hh, ox:ox + ww] = sub[:hh, :ww]
    return out


def _fit(g, fill):
    """小さな絵は文字の格子ごと拡大して、升目いっぱい(fill 画素)の太い形にする(参考の作風: 塊が大きく太い)。"""
    ys, xs = np.nonzero(g != '.')
    g = g[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    h, w = g.shape
    big = max(h, w)
    if not fill or big >= fill:
        return _thicken(g)
    f = fill / big
    nh, nw = max(1, round(h * f)), max(1, round(w * f))
    yi = np.minimum(((np.arange(nh) + 0.5) / f).astype(int), h - 1)
    xi = np.minimum(((np.arange(nw) + 0.5) / f).astype(int), w - 1)
    return _thicken(g[yi][:, xi])


def _thicken(g):
    """細い絵(牙・羽・針など)は一回り太らせる: 右と下の空きに隣の文字を広げる(参考の作風: 細い物も 2〜3 画素の太さ)。"""
    filled = g != '.'
    if filled.sum() / max(g.shape) >= 3.6:
        return g
    out = np.full((g.shape[0] + 1, g.shape[1] + 1), '.', dtype='<U1')
    out[:-1, :-1] = g
    src = out.copy()
    for y in range(out.shape[0]):
        for x in range(out.shape[1]):
            if src[y, x] != '.':
                continue
            for dy, dx in ((0, -1), (-1, 0)):
                yy, xx = y + dy, x + dx
                if 0 <= yy and 0 <= xx and src[yy, xx] not in ('.', '#'):
                    out[y, x] = src[yy, xx]
                    break
    return out


# 光: 左上・手前から(参考と同じ)
_L = np.array([-0.55, -0.65, 0.52])
_L = _L / np.linalg.norm(_L)
# 縁取りは真っ黒にせず、暖かい焦げ茶へ寄せる
_WARM = np.array([54, 34, 38])
# 陰影の強さ(1 で元の強さ。光の当たり方・塊の明暗・縁の暗さをまとめて弱める)
SHADE = 1.0


def sprite(grid, mapping, n=16, seed=0, autocenter=True, fill=13):
    """参考の作風で塗る: 塊ごとに膨らみ(距離から作る高さ)を左上の光で丸く陰影付け、全体にも左上から右下への明暗、
    右下の内側に一段暗い縁、光沢のある物は一番明るい所に光の点、外周は暖色寄りの暗い縁取り。"""
    from scipy import ndimage
    g = parse(grid)
    if autocenter:
        g = center(_fit(g, fill), n)
    rng = np.random.default_rng(seed)
    H, W = g.shape
    img = np.zeros((H, W, 4), np.uint8)
    filled = g != '.'
    fys, fxs = np.nonzero(filled)
    gcy, gcx = (fys.min() + fys.max()) / 2, (fxs.min() + fxs.max()) / 2
    ghh, ghw = max(1.0, (fys.max() - fys.min()) / 2 + 0.5), max(1.0, (fxs.max() - fxs.min()) / 2 + 0.5)

    def at(y, x):
        return g[y, x] if 0 <= y < H and 0 <= x < W else '.'

    tone = np.zeros((H, W))
    for ch in set(g[filled].tolist()):
        if ch == '#' and ch not in mapping:
            continue
        spec = mapping[ch]
        pal, kind = spec[0], spec[1]
        off = spec[2] if len(spec) > 2 else 0
        part = g == ch
        # 膨らみ: 塊の縁からの距離を高さにして、その傾きから面の向きを出す
        d = ndimage.distance_transform_edt(np.pad(part, 1))[1:-1, 1:-1]
        r = max(1.0, d.max())
        hgt = np.sqrt(np.clip(d / r, 0, 1)) * min(2.5, r)
        gy, gx = np.gradient(hgt)
        nx, ny, nz = -gx, -gy, np.ones_like(hgt) * 1.1
        nrm = np.sqrt(nx * nx + ny * ny + nz * nz)
        lit = (nx * _L[0] + ny * _L[1] + nz * _L[2]) / nrm
        ys, xs = np.nonzero(part)
        cy, cx = (ys.min() + ys.max()) / 2, (xs.min() + xs.max()) / 2
        hh, hw = max(1.0, (ys.max() - ys.min()) / 2 + 0.5), max(1.0, (xs.max() - xs.min()) / 2 + 0.5)
        best = []
        for y, x in zip(ys, xs):
            broad = -((x - cx) / hw + (y - cy) / hh) / 2          # 塊の中の左上→右下
            whole = -((x - gcx) / ghw + (y - gcy) / ghh) / 2      # 絵全体の左上→右下
            t = 3.0 + SHADE * ((lit[y, x] - 0.62) * 3.2 + broad * 0.9 + whole * 0.5)
            if kind == 'flat':
                t = 3.0 + (t - 3.0) * 0.45
            elif kind == 'glow':
                t = 4.5 - max(abs(x - cx) / hw, abs(y - cy) / hh) * 1.8
            elif kind == 'glass':
                t += 0.3
            # 右下の内側の縁(外か別の塊に接する)は一段暗く
            if at(y + 1, x) == '.' or at(y, x + 1) == '.':
                t -= 0.8 * SHADE
            elif at(y + 1, x) not in (ch, '#') or at(y, x + 1) not in (ch, '#'):
                t -= 0.4 * SHADE
            if at(y - 1, x) not in (ch, '.', '#'):
                t -= 0.3 * SHADE   # 上に別の塊が重なる影
            if kind in ('rough', 'cloth') and rng.random() < (0.22 if kind == 'rough' else 0.12):
                t -= 0.8
            if kind == 'speck' and rng.random() < 0.2:
                t += rng.choice([-1, 1])
            t += off
            tone[y, x] = t
            if at(y - 1, x) == ch and at(y + 1, x) == ch and at(y, x - 1) == ch and at(y, x + 1) == ch:
                best.append((t + broad * 0.2, y, x))
        tone[part] = np.clip(np.round(tone[part]), 1, 4 if kind not in ('glow',) else 5)
        # 光の点: 光沢のある物は一番明るい所に 1〜2 点、それ以外も大きな塊なら 1 点
        if best:
            best.sort(reverse=True)
            k = 2 if kind in ('glass', 'gem', 'shiny') else (1 if len(ys) > 14 else 0)
            for _, y, x in best[:k]:
                tone[y, x] = 5
        for y, x in zip(ys, xs):
            img[y, x, :3] = pal[int(tone[y, x])]
            img[y, x, 3] = 255
    # 内側の線 '#'
    for y, x in zip(*np.nonzero(g == '#')):
        if '#' in mapping:
            img[y, x, :3] = mapping['#'][0][0]
        else:
            cnt = {}
            for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1), (-1, -1), (1, 1), (-1, 1), (1, -1)):
                c = at(y + dy, x + dx)
                if c not in ('.', '#'):
                    cnt[c] = cnt.get(c, 0) + 1
            c = max(cnt, key=cnt.get) if cnt else None
            img[y, x, :3] = mapping[c][0][1] if c else (30, 20, 20)
        img[y, x, 3] = 255
    # 外周の縁取り(暖色寄りの暗い色)
    for y in range(H):
        for x in range(W):
            if filled[y, x]:
                continue
            for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                c = at(y + dy, x + dx)
                if c != '.':
                    base = img[y + dy, x + dx, :3] if c == '#' else mapping[c][0][0]
                    img[y, x, :3] = (np.array(base, float) * 0.6 + _WARM * 0.4).astype(np.uint8)
                    img[y, x, 3] = 255
                    break
    return Image.fromarray(img, 'RGBA')
