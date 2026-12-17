"""色の巡りの当たり(依頼者の決定 2026-11-26: 見本帳 第3版の案1「色の巡り」の通常攻撃とクリティカルを、戦士で実装する)。
python3 tools/gen_cycle_fx.py

見本帳(tools/preview/vfx3/index.html の shapeStar・shapeRing・cycPaint)と同じ計算で、形は止めたまま色の表を巡らせたコマを焼く。
- 土台: Mark Ferrari の色の巡り(点は止めたまま、隣の点ほど少しずれた順で色を変え、帯が流れて見える)。
- 補い: Slynyrd の色相シフト(段ごとに色相もずれる 6 段の色)。
- 1 ブロック 24 ドット(見本帳の既定)。1 コマ = 1 tick。
- 通常: 放射の形(6 本)1.6 ブロック、10 コマ。クリティカル: 放射(9 本)2.6 ブロック 14 コマと、欠けのある輪 3.2 ブロック 14 コマ。
- 色は属性の 6 段(gen_mix_fx.ramp6。見本帳の仮の色ではなく、ゲームの他のエフェクトと同じ表)。
出力: assets/mmmo/textures/particle/cyc_<形>_<色>_<コマ>.png と particles/cyc_<形>.json(色の順 × コマの順。PixelParticle.Shape の CYC_ と同じ数)、
      確認 = tools/preview/cycle_fx.png
"""
import json
import math
import os

import numpy as np
from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

from gen_mix_fx import paint, ramp6
from gen_pixel_fx import ORDER

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo')
DENS = 24
M = 0xFFFFFFFF
CYC = [1, 2, 3, 4, 5, 4, 3, 2, 1, 0]


def rng(seed):
    """見本帳の rng と同じ数の並び。"""
    s = [seed & M]

    def nxt():
        s[0] = (s[0] + 0x6D2B79F5) & M
        a = s[0]
        t = ((a ^ (a >> 15)) * (1 | a)) & M
        t = ((t + ((t ^ (t >> 7)) * (61 | t))) & M) ^ t
        return ((t ^ (t >> 14)) & M) / 4294967296
    return nxt


def shape_star(W, H, spokes, seed, core):
    r = rng(seed)
    A, L = [], []
    for i in range(spokes):
        A.append(i / spokes * math.pi * 2 + (r() - 0.5) * 0.5)
        L.append(0.45 + r() * 0.55)
    idx = np.zeros((H, W))
    mask = np.zeros((H, W), bool)
    for y in range(H):
        for x in range(W):
            dx, dy = (x + 0.5) / W * 2 - 1, (y + 0.5) / H * 2 - 1
            rr, an = math.sqrt(dx * dx + dy * dy), math.atan2(dy, dx)
            on = rr < core
            for i in range(spokes):
                if on:
                    break
                da = abs(math.atan2(math.sin(an - A[i]), math.cos(an - A[i])))
                if rr < L[i] and da * rr < 0.2 * (1 - rr / L[i]) + 0.025:
                    on = True
            if on:
                mask[y, x] = True
                idx[y, x] = rr
    return idx, mask


def shape_ring(W, H, seed):
    r = rng(seed)
    gaps = []
    for _ in range(5):
        g0 = r() * math.pi * 2
        gaps.append((g0, 0.15 + r() * 0.25))
    idx = np.zeros((H, W))
    mask = np.zeros((H, W), bool)
    for y in range(H):
        for x in range(W):
            dx, dy = (x + 0.5) / W * 2 - 1, (y + 0.5) / H * 2 - 1
            rr, an = math.sqrt(dx * dx + dy * dy), math.atan2(dy, dx) + math.pi
            cut = any(abs(math.atan2(math.sin(an - g[0]), math.cos(an - g[0]))) < g[1] for g in gaps)
            th = 0.1 + 0.05 * math.sin(an * 3)
            if not cut and 0.86 - th < rr < 0.86:
                mask[y, x] = True
                idx[y, x] = an / (math.pi * 2)
    return idx, mask


def cyc_frame(idx, mask, a, o):
    """1 コマ(-1 = 透明、0〜5 = 6 段の番号)。"""
    head = a * o['speed']
    fade = max(0.0, (a - (o['life'] - o['fadeT'])) / o['fadeT'])
    out = np.full(idx.shape, -1)
    n = len(CYC)
    for (y, x), on in np.ndenumerate(mask):
        if not on:
            continue
        ph = idx[y, x]
        rel = head - ph
        if rel < 0 or (o['len'] and rel > o['len']):
            continue
        k = math.floor(ph * o['bands'] - a * o['cs']) % n
        lv = 5 if rel < o['front'] else CYC[k]
        lv -= math.floor(fade * 4)
        if fade > 0.85:
            lv -= 2
        if lv >= 1:
            out[y, x] = lv
    return out


# 形 → (大きさ ブロック, 形の関数, 巡りの値, 焼くコマの age)。値は見本帳の scriptA と同じ
SHAPES = {
    'cyc_hit': (1.6, lambda W, H: shape_star(W, H, 6, 17, 0.12), dict(speed=0.3, len=0, front=0.14, bands=5, cs=0.6, life=11, fadeT=6), range(1, 11)),
    'cyc_crit': (2.6, lambda W, H: shape_star(W, H, 9, 31, 0.12), dict(speed=0.3, len=0, front=0.14, bands=7, cs=0.9, life=15, fadeT=6), range(1, 15)),
    'cyc_ring': (3.2, lambda W, H: shape_ring(W, H, 44), dict(speed=0.16, len=0.7, front=0.05, bands=9, cs=1, life=14, fadeT=6), range(0, 14)),
}


def main():
    tex = os.path.join(RES, 'textures/particle')
    pdir = os.path.join(RES, 'particles')
    for f in os.listdir(tex):
        if f.startswith('cyc_'):
            os.remove(os.path.join(tex, f))
    shown = []
    for shape, (size, make, o, ages) in SHAPES.items():
        n = round(size * DENS)
        idx, mask = make(n, n)
        frames = [cyc_frame(idx, mask, a, o) for a in ages]
        names = []
        for pname in ORDER:
            cols = ramp6(pname)
            for k, fr in enumerate(frames):
                im = Image.fromarray(paint(fr, cols), 'RGBA')
                name = '%s_%s_%d' % (shape, pname, k)
                im.save(os.path.join(tex, name + '.png'))
                names.append('mmmo:' + name)
                if pname in ('phys', 'fire', 'holy'):
                    shown.append(im.resize((n * 2, n * 2), Image.NEAREST))
        json.dump({'textures': names}, open(os.path.join(pdir, shape + '.json'), 'w'), indent=2)
        print(shape, n, 'px', len(frames), 'frames x', len(ORDER), 'colors')
    W, pad = 1800, 6
    rows, x, y, h = [], pad, pad, 0
    for im in shown:
        if x + im.size[0] > W - pad:
            y += h + pad
            x, h = pad, 0
        rows.append((im, x, y))
        x += im.size[0] + pad
        h = max(h, im.size[1])
    Hh = y + h + pad
    sheet = Image.new('RGBA', (W, Hh * 2), (146, 190, 242, 255))
    sheet.paste((14, 18, 40, 255), (0, Hh, W, Hh * 2))
    for im, x, y in rows:
        sheet.alpha_composite(im, (x, y))
        sheet.alpha_composite(im, (x, y + Hh))
    os.makedirs(os.path.join(HERE, 'preview'), exist_ok=True)
    sheet.convert('RGB').save(os.path.join(HERE, 'preview', 'cycle_fx.png'))


if __name__ == '__main__':
    main()
