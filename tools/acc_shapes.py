#!/usr/bin/env python3
"""装飾品(指輪・首飾り・腕輪)の 16×16 の絵を、部品の組み立てと手で決めた点で描く(2026-12-18)。
ISB の絵を塗り直した元絵(tools/item_src/acc)は ISB の素材の利用の禁止に触れるので置き換えた(依頼者と試行して形を決めた。docs/notes/p4-acc-art.md)。

部位は 'metal'(輪・鎖)・'clasp'(爪・台・金具)・'gem'(石・光る刻み)・'dark'(黒い輪)。
draw(形, 部位 → 7 段の色) で描く。7 段は item_art3.ramp と同じ並び(0 輪郭〜6 光)。

  python3 tools/acc_shapes.py   → tools/preview/acc_shapes.png(10 形を既定の色で)
"""
import math
import os
import sys

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import item_art3 as A        # noqa: E402

N = 16
SHAPES = {
    'necklace': ['n_chain', 'n_amulet', 'n_drop'],
    'ring': ['r_gem', 'r_side', 'r_rune'],
    'bracelet': ['b_heavy', 'b_charms', 'b_heavy_gem', 'b_heavy_diag'],
}
# 形ごとの既定の色(基本の絵と確認用)と、使う部位
DEFAULT = {
    'n_chain': {'metal': 'iron', 'gem': 'amethyst', 'clasp': 'iron'},
    'n_amulet': {'metal': 'gold', 'clasp': 'gold', 'gem': 'ruby'},
    'n_drop': {'metal': 'silver', 'clasp': 'gold', 'gem': 'sapphire'},
    'r_gem': {'metal': 'silver', 'clasp': 'gold', 'gem': 'emerald'},
    'r_side': {'metal': 'silver', 'clasp': 'gold', 'gem': 'emerald'},
    'r_rune': {'dark': 'jet', 'gem': 'wind'},
    'b_heavy': {'metal': 'iron'},
    'b_charms': {'metal': 'silver', 'gem': 'ruby'},
    'b_heavy_gem': {'metal': 'iron', 'clasp': 'iron', 'gem': 'sapphire'},
    'b_heavy_diag': {'metal': 'silver', 'gem': 'ruby'},
}

# ---- 指輪(v9: 依頼者と 1 点ずつ詰めた形。銀の輪・左上に金の爪と台のエメラルド)
RING = [
    "................",
    "................",
    "................",
    "......00000.....",
    "....005565400...",
    "...04544444330..",
    "...04331000120..",
    "..054420...0230.",
    "..05530.....430.",
    "..0650.......40.",
    "..0430.......40.",
    "..0541.......30.",
    "...0432.....40..",
    "...03334...530..",
    "....001234300...",
    "......00000.....",
]
RING_GEM = [
    "................",
    "................",
    "................",
    ".FaaaaE.........",
    ".agfgca.........",
    ".afdcba.........",
    ".aecbba.........",
    ".adcfca.........",
    ".DaaaaC.........",
    "..BCCB..........",
]
# 脇石(輪の上と左に小さな石)
SIDE = [(8, 3, 'a'), (9, 3, 'a'), (7, 4, 'a'), (8, 4, 'g'), (9, 4, 'd'), (10, 4, 'a'), (7, 5, 'a'), (8, 5, 'd'), (9, 5, 'b'), (10, 5, 'a'), (8, 6, 'a'), (9, 6, 'a'),
        (3, 10, 'a'), (4, 10, 'a'), (2, 11, 'a'), (3, 11, 'g'), (4, 11, 'd'), (5, 11, 'a'), (2, 12, 'a'), (3, 12, 'd'), (4, 12, 'b'), (5, 12, 'a'), (3, 13, 'a'), (4, 13, 'a')]
# 光る符文(黒い輪の上の刻み。x = 石の 5 段、y = 6 段)
RUNE = [
    "................",
    "................",
    "................",
    "................",
    "......y...y.....",
    "......xyxyx.....",
    "................",
    "................",
    "..y.............",
    "..xy............",
    "..y.............",
    "..x.............",
    "...........y....",
    "......yxy..x....",
    "................",
]
# ---- 首飾り・腕輪の飾り(o d m l w = 石の 0 2 3 5 6 段、K k M H = 金具の 0 2 4 6 段)
DIA = ["..o...", ".olo..", "olwmo.", "olmmdo", ".omdo.", "..oo.."]
AMUL = [".KKKK.", "KHMMkK", "KMolkK", "KMddkK", "KkkkkK", ".KKKK."]
DROP = ["..KK..", ".KMkK.", "..oo..", ".olwo.", "olmmdo", "omddo.", ".odo..", "..o..."]
DIAG = [".oo...", "olwo..", "olmdo.", ".omddo", "..oddo", "...oo."]
CHARM = [".o.", "olo", "odo", ".o."]


def _pal_v9(rp):
    p = {str(i): rp['metal'][i] for i in range(7)}
    p.update({c: rp['clasp'][i] for i, c in enumerate('ABCDEFH')})
    p.update({c: rp['gem'][i] for i, c in enumerate('abcdefg')})
    return p


def _pal_small(rp):
    g, k = rp['gem'], rp.get('clasp', rp['metal'])
    return {'o': g[0], 'd': g[2], 'm': g[3], 'l': g[5], 'w': g[6], 'K': k[0], 'k': k[2], 'M': k[4], 'H': k[6]}


def _stamp(px, x0, y0, rows, pal):
    for j, r in enumerate(rows):
        for i, ch in enumerate(r):
            if ch in pal:
                px[(x0 + i, y0 + j)] = pal[ch]


def _outline(px, body, c0):
    for y in range(N):
        for x in range(N):
            if (x, y) in body:
                continue
            if any((x + dx, y + dy) in body for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                px[(x, y)] = c0


def _lit(th):
    return math.cos(th - math.atan2(-1, -1))     # 1 = 左上(光の方)


def _tones(R, lit):
    return (R[5], R[4], R[2]) if lit > 0.3 else (R[4], R[3], R[2]) if lit > -0.3 else (R[3], R[2], R[1])


def chain_loop(R, cx=8.5, cy=7.0, rx=5.6, ry=5.6, n=12, skip=()):
    """鎖: 正面の輪(3×3 の十字、真ん中は輪郭の色の穴)と横向きの輪(接線の向きの 2 点)を交互に。外に輪郭。"""
    px, body = {}, set()
    for k in range(n):
        if k in skip:
            continue
        th = 2 * math.pi * k / n - math.pi / 2
        xi, yi = int(math.floor(cx + rx * math.cos(th))), int(math.floor(cy + ry * math.sin(th)))
        hi, mid, lo = _tones(R, _lit(th))
        if k % 2 == 0:
            for (dx, dy, c) in [(0, -1, hi), (-1, 0, hi), (1, 0, mid), (0, 1, lo), (0, 0, R[0])]:
                px[(xi + dx, yi + dy)] = c
                body.add((xi + dx, yi + dy))
        else:
            tx, ty = -math.sin(th), math.cos(th)
            p1 = (xi, yi)
            p2 = (int(round(xi + tx)), int(round(yi + ty)))
            px[p1] = mid
            px[p2] = lo if p2 != p1 else mid
            body |= {p1, p2}
    _outline(px, body, R[0])
    return px


def heavy_chain(R, cx=8.5, cy=8.0, r=5.4, n=10):
    """太い鎖: 正面の輪は 4×4(真ん中 2×2 が穴)、横向きは 2×3。"""
    px, body = {}, set()
    for k in range(n):
        th = 2 * math.pi * k / n - math.pi / 2
        x, y = int(math.floor(cx + r * math.cos(th))), int(math.floor(cy + r * math.sin(th)))
        hi, mid, lo = _tones(R, _lit(th))
        if k % 2 == 0:
            ring = {(-1, -2): hi, (0, -2): hi, (-2, -1): hi, (1, -1): mid, (-2, 0): mid, (1, 0): lo, (-1, 1): lo, (0, 1): lo}
            for (dx, dy), c in ring.items():
                px[(x + dx, y + dy)] = c
                body.add((x + dx, y + dy))
            for (dx, dy) in ((-1, -1), (0, -1), (-1, 0), (0, 0)):
                px[(x + dx, y + dy)] = R[0]
                body.add((x + dx, y + dy))
        else:
            tx, ty = -math.sin(th), math.cos(th)
            for s in (-1, 0, 1):
                p = (int(round(x + tx * s)), int(round(y + ty * s)))
                px[p] = mid if s else hi
                body.add(p)
                q = (p[0] + (1 if abs(ty) > abs(tx) else 0), p[1] + (1 if abs(tx) >= abs(ty) else 0))
                px[q] = lo
                body.add(q)
    _outline(px, body, R[0])
    return px


def _grid(px, rows, pal):
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch in pal:
                px[(x, y)] = pal[ch]


def draw(shape, rp):
    """rp: 部位 → 7 段の色。足りない部位は 'metal' で代える。"""
    rp = dict(rp)
    for k in ('clasp', 'gem', 'dark'):
        rp.setdefault(k, rp.get('metal', rp.get('dark')))
    rp.setdefault('metal', rp['dark'])
    px = {}
    if shape in ('r_gem', 'r_side'):
        pal = _pal_v9(rp)
        _grid(px, RING, pal)
        _grid(px, RING_GEM, pal)
        if shape == 'r_side':
            for (x, y, c) in SIDE:
                px[(x, y)] = pal[c]
    elif shape == 'r_rune':
        pal = {str(i): rp['dark'][i] for i in range(7)}
        pal.update({'x': rp['gem'][5], 'y': rp['gem'][6]})
        _grid(px, RING, pal)
        _grid(px, RUNE, pal)
    elif shape == 'n_chain':
        px = chain_loop(rp['metal'], n=14, rx=5.8, ry=5.2)
        _stamp(px, 1, 9, DIA, _pal_small(rp))
    elif shape == 'n_amulet':
        px = chain_loop(rp['metal'], n=14, rx=5.8, ry=5.6, skip=(8, 9))
        _stamp(px, 0, 9, AMUL, _pal_small(rp))
    elif shape == 'n_drop':
        px = chain_loop(rp['metal'], n=12, skip=(7,))
        _stamp(px, 0, 8, DROP, _pal_small(rp))
    elif shape == 'b_heavy':
        px = heavy_chain(rp['metal'])
    elif shape == 'b_charms':
        px = chain_loop(rp['metal'], cx=8.5, cy=7.5, rx=5.4, ry=5.4, n=12)
        for (x, y) in ((1, 10), (12, 10), (7, 13)):
            _stamp(px, x, y, CHARM, _pal_small(rp))
    elif shape == 'b_heavy_gem':
        px = heavy_chain(rp['metal'])
        _stamp(px, 0, 0, [".FaaaaE", ".agfgca", ".afdcba", ".aecbba", ".adcfca", ".DaaaaC", "..BCCB."], _pal_v9(rp))
    elif shape == 'b_heavy_diag':
        px = heavy_chain(rp['metal'])
        _stamp(px, 0, 0, DIAG, _pal_small(rp))
    else:
        raise KeyError(shape)
    im = Image.new('RGBA', (N, N), (0, 0, 0, 0))
    for (x, y), c in px.items():
        if 0 <= x < N and 0 <= y < N:
            im.putpixel((x, y), tuple(int(t) for t in c[:3]) + (255,))
    return im


def default_ramps(shape):
    return {k: A.ramp(m) for k, m in DEFAULT[shape].items()}


def main():
    os.makedirs(A.PREVIEW, exist_ok=True)
    names = [s for k in ('necklace', 'ring', 'bracelet') for s in SHAPES[k]]
    Z = 10
    sheet = Image.new('RGBA', (len(names) * (16 * Z + 10) + 10, 16 * Z + 40), (139, 139, 139, 255))
    d = ImageDraw.Draw(sheet)
    for i, s in enumerate(names):
        im = draw(s, default_ramps(s))
        x = 10 + i * (16 * Z + 10)
        sheet.alpha_composite(im.resize((16 * Z, 16 * Z), Image.NEAREST), (x, 10))
        d.text((x, 16 * Z + 18), s, fill=(10, 10, 14, 255))
    sheet.save(os.path.join(A.PREVIEW, 'acc_shapes.png'))
    print('acc_shapes.png')


if __name__ == '__main__':
    main()
