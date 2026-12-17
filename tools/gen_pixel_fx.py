"""ドット調の打撃の粒の絵(依頼者の指示 2026-11-24「添付した動画のようなドット調に」。作り直し: 「粗く作るのではなく陰影と色のグラデーション、形も単調でなく」)。
python3 tools/gen_pixel_fx.py

手本の動画で見た事:
- 弾けは、炎の花びら(根元が太く先がとがり、脇に小さな舌が分かれる)を当たった所から立体の色々な向きへ何枚も放ったもの。1 枚の中は
  根元の芯がクリーム色に明るく、外の縁と先ほど暗い赤へ 7〜8 段で下がる。段の境は少しだけ市松に混ぜる(補間なしのまま)。
- 細い棘(破片の筋)が放射状に飛ぶ。芯の線が明るく、縁が暗い。
- 魔法陣のような輪: クリーム色の太い輪と細い輪の二重。輪の外と内に暗い縁取り、輪の間に刻み(文字のような印と放射の目盛り)。輪は攻撃の向きを向いて回りながら広がる。
- 地面の跡(焼け跡・飛び散り)は縁がぎざぎざで、縁が暗く中が少し明るい。
- 飛ぶかけらは小さな立方体(面ごとに明るさが違う)。
出力: assets/mmmo/textures/particle/px_<形>_<色>_<番号>.png、assets/mmmo/particles/px_<形>.json(色の順 × 番号の順)、tools/preview/pixel_fx.png
色の順と番号の数は client/fx/PixelParticle(PALETTES・Shape)と同じにする。
"""
import json
import math
import os

import numpy as np
from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo')

# 属性ごとの 8 段(暗 → 明)。資料 5.1 の主色・アクセント・コアを、暗い側は色相を少し回して(火なら赤紫)、明るい側は白へ寄せて作った
RAMPS = {
    'phys':    [(26, 28, 36), (52, 56, 70), (84, 92, 110), (120, 130, 150), (160, 170, 188), (198, 206, 220), (226, 232, 240), (250, 252, 255)],
    'fire':    [(46, 8, 18), (96, 16, 22), (152, 28, 22), (204, 54, 24), (236, 98, 30), (248, 142, 46), (252, 192, 96), (255, 234, 176)],
    'ice':     [(14, 24, 58), (24, 52, 104), (36, 92, 160), (58, 140, 210), (98, 188, 240), (150, 220, 252), (202, 240, 255), (242, 252, 255)],
    'thunder': [(40, 22, 70), (86, 58, 142), (150, 120, 220), (212, 168, 58), (244, 206, 62), (255, 228, 104), (255, 244, 172), (255, 255, 232)],
    'wind':    [(10, 40, 34), (20, 72, 52), (36, 112, 72), (62, 156, 96), (104, 204, 130), (150, 232, 166), (200, 248, 210), (240, 255, 244)],
    'dark':    [(14, 6, 24), (36, 14, 60), (66, 26, 110), (100, 46, 170), (130, 76, 230), (164, 120, 250), (204, 176, 255), (236, 226, 255)],
    'holy':    [(60, 34, 12), (110, 70, 22), (160, 110, 36), (206, 152, 56), (236, 190, 90), (250, 216, 130), (255, 236, 184), (255, 250, 232)],
}
ORDER = list(RAMPS)
# 輪(魔法陣)の色: クリーム色の 4 段(属性の明るい側を少し混ぜる)と、暗い縁(属性の一番暗い色)
CREAM = [(150, 118, 78), (196, 168, 118), (226, 206, 160), (244, 234, 204)]
BAYER = np.array([[0, 2], [3, 1]]) / 4.0


def _h(x, y, s):
    v = (int(x) * 374761393 + int(y) * 668265263 + s * 144665) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((v ^ (v >> 16)) & 0xFFFF) / 65535.0


_hv = np.vectorize(_h)


def vnoise(x, y, scale, seed):
    """値のノイズ(滑らか)。x, y は配列。"""
    xs, ys = x / scale, y / scale
    x0, y0 = np.floor(xs).astype(int), np.floor(ys).astype(int)
    fx, fy = xs - x0, ys - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    v00, v10, v01, v11 = _hv(x0, y0, seed), _hv(x0 + 1, y0, seed), _hv(x0, y0 + 1, seed), _hv(x0 + 1, y0 + 1, seed)
    return (v00 * (1 - fx) + v10 * fx) * (1 - fy) + (v01 * (1 - fx) + v11 * fx) * fy


def shade(heat, alpha, ramp, dither=0.07):
    """heat 0〜1 を段の色へ(段の境だけ 2×2 の市松で混ぜる)。alpha が偽の所は透明。"""
    n = heat.shape
    y, x = np.mgrid[0:n[0], 0:n[1]]
    h = np.clip(heat + (BAYER[y % 2, x % 2] - 0.375) * dither, 0, 0.9999)
    idx = (h * len(ramp)).astype(int)
    px = np.zeros((n[0], n[1], 4), np.uint8)
    px[..., :3] = np.array(ramp, np.uint8)[idx]
    px[..., 3] = np.where(alpha, 255, 0)
    return px


# ---- 炎の花びら(48×48。根元が下の真ん中、先が上)

def petal(variant, frame, n=48):
    y, x = np.mgrid[0:n, 0:n].astype(float)
    v = 1 - (y + 0.5) / n                     # 0 = 根元、1 = 先
    u = (x + 0.5) / n - 0.5
    rnd = [_h(variant, k, 77) for k in range(6)]
    curl = (rnd[0] - 0.5) * 0.3               # 先の曲がり
    reach = (0.62, 0.92, 1.0, 1.0)[frame]     # 伸び(出始めは短い)
    vv = v / reach
    cv = np.clip(vv, 0, 1)
    center = curl * np.sin(np.pi * cv * 0.9) ** 2
    width = (0.15 + 0.07 * rnd[1]) * np.sin(np.pi * cv ** 0.62) ** 0.9 * (1 - 0.35 * cv)
    # ふちのとげ: 鋸の歯のように上向きの小さな棘(のこぎり波。歯の先は上)
    saw = ((cv * (5 + 2 * rnd[3]) + rnd[4]) % 1) ** 2.2
    width = width * (1 + 0.42 * saw * np.clip(cv * 3, 0, 1) * np.clip((1 - cv) * 4, 0, 1))
    du = u - center
    body = np.clip(1 - np.abs(du) / np.maximum(width, 1e-4), 0, 1) * (vv < 1) * (vv > 0)
    # 脇の舌(1〜2 本): 途中から外へ分かれてとがる
    tongues = np.zeros_like(body)
    for k in range(2 + int(rnd[2] > 0.5)):
        side = 1 if (k + variant) % 2 == 0 else -1
        v0 = 0.3 + 0.22 * _h(variant, k, 91)
        L = 0.34 + 0.18 * _h(variant, k, 93)
        t = (vv - v0) / L
        ct = np.clip(t, 0, 1)
        cx = center + side * (0.05 + 0.24 * ct ** 1.3)
        w = 0.08 * np.sin(np.pi * ct ** 0.6) * (1 - ct * 0.4)
        tongues = np.maximum(tongues, np.clip(1 - np.abs(u - cx) / np.maximum(w, 1e-4), 0, 1) * (t > 0) * (t < 1) * 0.85)
    shape = np.maximum(body, tongues)
    wob = vnoise(x, y, 5.0, 300 + variant) - 0.5      # ふちの揺らぎ(形の外には粒を出さない)
    alpha = (shape > 0.02) & (shape + wob * 0.3 > 0.12)
    # 熱: 根元の真ん中が一番熱く、外の縁と先で冷える
    core = np.clip(1 - np.hypot(du * 2.6, (vv - 0.12) * 1.1), 0, 1)
    heat = 0.16 + 0.55 * shape ** 0.7 * (1 - 0.55 * cv) + 0.45 * core ** 1.4
    heat += (vnoise(x, y, 4.0, 500 + variant) - 0.5) * 0.12
    heat -= (0.0, 0.0, 0.16, 0.34)[frame]      # 燃え尽き: 後のコマほど冷え、先から穴が開いて崩れる
    erode = (0.0, 0.0, 0.32, 0.6)[frame]
    if erode:
        alpha &= vnoise(x, y, 3.0, 700 + variant + frame) > erode * (0.55 + 0.6 * cv)
    if frame == 0:
        heat += 0.12
    return heat, alpha


# ---- 細い棘(16×48。上が先)

def shard(variant, frame, n=48, w=16):
    y, x = np.mgrid[0:n, 0:w].astype(float)
    v = 1 - (y + 0.5) / n
    u = (x + 0.5) / w - 0.5
    half = (0.30 + 0.1 * _h(variant, 1, 5)) * (1 - v) ** (0.9 + 0.4 * _h(variant, 2, 5)) * np.clip(v * 6, 0, 1)
    lean = (_h(variant, 3, 5) - 0.5) * 0.2 * v
    d = np.abs(u - lean) / np.maximum(half, 1e-4)
    alpha = d < 1
    heat = 0.25 + 0.7 * np.clip(1 - d, 0, 1) ** 0.8 * (1 - 0.5 * v) - (0.0, 0.25)[frame]
    if frame:
        alpha &= vnoise(x, y, 3.0, 40 + variant) > 0.35 * v
    return heat, alpha


# ---- 魔法陣の輪(64×64)

def ring(variant, frame, n=64):
    y, x = np.mgrid[0:n, 0:n].astype(float)
    c = (n - 1) / 2
    dx, dy = (x - c) / c, (y - c) / c
    r, th = np.hypot(dx, dy), np.arctan2(dy, dx)
    outer = (r > 0.84) & (r < 0.96)
    inner = (r > 0.58) & (r < 0.64)
    # 輪の間の刻み: 放射の目盛りと、四角い文字の印
    a24 = (th + np.pi) / (2 * np.pi) * 24
    seg, pos = a24.astype(int), a24 % 1
    ticks = (r > 0.66) & (r < 0.82) & (np.abs(pos - 0.5) < 0.07) & (seg % 3 == 0)
    glyph = np.zeros_like(outer)
    gr = (r - 0.67) / 0.14
    for s in range(24):
        if s % 3 == 0:
            continue
        for b in range(6):
            if _h(s, b, 13 + variant) <= 0.45:
                continue
            gx, gy = b % 2, b // 2
            glyph |= (seg == s) & (gr > gy / 3 + 0.04) & (gr < (gy + 1) / 3 - 0.04) & (pos > 0.16 + gx * 0.34) & (pos < 0.16 + (gx + 1) * 0.34 - 0.08)
    band = outer | inner | ticks | glyph
    cut = (0.0, 0.25, 0.5)[frame]   # 後のコマほど切れる
    if cut:
        band &= _hv(((th + np.pi) / (2 * np.pi) * 12).astype(int), frame, 17 + variant) > cut
    grow = np.zeros_like(band)
    for oy, ox in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        grow |= np.roll(np.roll(band, oy, 0), ox, 1)
    edge = grow & ~band
    # 明るさ: 左上から光が当たる向きと、帯の中ほど
    light = np.clip(0.5 - 0.25 * (dx + dy) / np.maximum(r, 1e-3), 0, 1)
    mid = np.where(outer, 1 - np.abs(r - 0.9) / 0.06, 0.6)
    heat = np.clip(0.22 + 0.45 * light + 0.32 * mid - (0.0, 0.1, 0.22)[frame], 0, 0.999)
    return heat, band, edge


# ---- 地面の跡(32×32)

def splat(variant, frame, n=32):
    y, x = np.mgrid[0:n, 0:n].astype(float)
    c = (n - 1) / 2
    dx, dy = (x - c) / c, (y - c) / c
    r, th = np.hypot(dx, dy), np.arctan2(dy, dx)
    lobes = 0.55 + 0.16 * np.sin(th * (3 + variant) + variant) + 0.2 * (vnoise(np.cos(th) * 8 + 8, np.sin(th) * 8 + 8, 2.0, 60 + variant) - 0.5)
    blob = r < lobes
    drops = np.zeros_like(blob)
    for k in range(6):
        a = _h(variant, k, 61) * 2 * math.pi
        d = 0.72 + 0.2 * _h(variant, k, 62)
        rr = 0.06 + 0.06 * _h(variant, k, 63)
        drops |= np.hypot(dx - math.cos(a) * d, dy - math.sin(a) * d) < rr
    alpha = blob | drops
    heat = 0.12 + 0.5 * np.clip(1 - r / np.maximum(lobes, 1e-3), 0, 1) ** 0.6 + (vnoise(x, y, 3.0, 90 + variant) - 0.5) * 0.2 - frame * 0.12
    if frame:
        alpha &= vnoise(x, y, 2.5, 95 + variant) > 0.3
    return np.clip(heat, 0, 0.62), alpha


# ---- かけらの面(8×8)。立方体の面に貼る。縁が暗く、左上が明るい

def cube(variant, frame, n=8):
    y, x = np.mgrid[0:n, 0:n].astype(float)
    edge = (x == 0) | (y == 0) | (x == n - 1) | (y == n - 1)
    heat = 0.55 + 0.25 * (1 - (x + y) / (2 * n)) + (_hv(x.astype(int), y.astype(int), 7 + variant) - 0.5) * 0.12
    return np.clip(np.where(edge, 0.3, heat), 0, 0.92), np.ones((n, n), bool)


# ---- 斬撃(48×48。右上へ抜ける三日月。先ほど明るく、内側の縁が一番明るい)

def slash(variant, frame, n=48):
    y, x = np.mgrid[0:n, 0:n].astype(float)
    c = (n - 1) / 2
    dx, dy = (x - c) / c, (y - c) / c
    ro = np.hypot(dx + 0.05, dy - 0.1)
    ri = np.hypot(dx + 0.3 - 0.06 * frame, dy - 0.32 + 0.06 * frame)
    rin = (0.82, 0.74, 0.76)[frame]
    m = (ro < 0.94) & (ri > rin)
    t = (np.arctan2(dy - 0.1, dx + 0.05) + np.pi) / (2 * np.pi)
    edge_in = np.clip(1 - (ri - rin) / 0.22, 0, 1)
    heat = 0.2 + 0.45 * np.clip((t - 0.2) / 0.6, 0, 1) + 0.35 * edge_in - (0.0, 0.05, 0.25)[frame]
    if frame == 2:
        m &= vnoise(x, y, 3.0, 120 + variant) > 0.4 * (1 - t)
    return heat, m


# 形: (作る関数, 種類, コマ)。番号 = 種類 × コマの数 + コマ
SHAPES = {
    'petal': (petal, 3, 4),
    'shard': (shard, 2, 2),
    'ring': (ring, 2, 3),
    'splat': (splat, 3, 2),
    'cube': (cube, 1, 1),
    'slash': (slash, 1, 3),
}


def draw(shape, fn, variant, frame, ramp):
    if shape == 'ring':
        heat, band, edge = fn(variant, frame)
        cream = [tuple(int(a * 0.6 + b * 0.4) for a, b in zip(cc, ramp[min(7, 4 + i)])) for i, cc in enumerate(CREAM)]
        px = shade(heat, band, cream)
        px[edge, :3] = ramp[0]
        px[edge, 3] = 255
        return px
    heat, alpha = fn(variant, frame)
    return shade(heat, alpha, ramp)


def main():
    tex = os.path.join(RES, 'textures/particle')
    pdir = os.path.join(RES, 'particles')
    for d in (tex, pdir):
        for f in os.listdir(d):
            if f.startswith('px_'):
                os.remove(os.path.join(d, f))
    placed, base, W = [], 0, 1900
    for shape, (fn, variants, frames) in SHAPES.items():
        names = []
        x = y = h = 0
        for pname in ORDER:
            for v in range(variants):
                for k in range(frames):
                    px = draw(shape, fn, v, k, RAMPS[pname])
                    name = 'px_%s_%s_%d' % (shape, pname, v * frames + k)
                    Image.fromarray(px, 'RGBA').save(os.path.join(tex, name + '.png'))
                    names.append('mmmo:' + name)
                    if pname in ('fire', 'ice', 'thunder'):
                        im = Image.fromarray(px, 'RGBA')
                        im = im.resize((im.size[0] * 3, im.size[1] * 3), Image.NEAREST)
                        if x + im.size[0] > W:
                            y += h + 4
                            x = h = 0
                        placed.append((im, x, base + y))
                        x += im.size[0] + 4
                        h = max(h, im.size[1])
        base += y + h + 12
        with open(os.path.join(pdir, 'px_%s.json' % shape), 'w') as f:
            json.dump({'textures': names}, f, indent=2)
            f.write('\n')
    sheet = Image.new('RGBA', (W, base), (92, 140, 196, 255))
    for im, x, y in placed:
        sheet.alpha_composite(im, (x, y))
    os.makedirs(os.path.join(HERE, 'preview'), exist_ok=True)
    sheet.convert('RGB').save(os.path.join(HERE, 'preview', 'pixel_fx.png'))
    print('pixel fx:', ', '.join('%s %dx%d' % (s, v, f) for s, (_, v, f) in SHAPES.items()), 'x', len(ORDER), 'colors')


if __name__ == '__main__':
    main()
