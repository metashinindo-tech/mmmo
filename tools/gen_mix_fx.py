"""組み合わせのエフェクトの絵(依頼者の決定 2026-11-25: 見本帳 第2版の 5 案「育てる炎・せり上がる岩・粒の振り付け・走る稲妻・刃の軌跡」を組み合わせる。
地面の円と陣は出さない。Photon2 は入れない。まず戦士の槍)。
python3 tools/gen_mix_fx.py

参考にした物と、借りた考え方(形・名前・絵は写さない):
- 依頼者の動画 2 本: 背の高い炎の板(暗い赤 → 赤橙 → 橙 → 黄の色面、縁は不揃い)、光るひびの入った岩の立体、飛ぶ立方体。
- PSX 版 DOOM の炎(Fabien Sanglard の解説)と昔のマイクラの炎: 熱を 1 つ上の点へ渡し、乱数で冷まして横へずらす計算で炎を作る。
- Chris Nordgren(Mojang。Minecraft Dungeons): まわりの世界と同じドット密度、絵を貼らないエフェクト、円や球を避ける。
- バニラの粒(8×8 の小さな絵)、金田伊功(不揃いな角)、Michel Gagné(少ないコマの手描き)。
描き方:
- 色は 6 段(暗い縁 → 深い色 → 中間 → 主色 → 明るい色 → コア)。ぼかしと半透明なし。数式の対称な形を使わない。
- 炎: 熱の計算の結果を 6 段に分ける。熱をまわりとならしてから分け、1 ドットだけ浮いた点は消す。
- 岩: 16×16(まわりのブロックと同じ細かさ)。ひびは端から歩かせて描く。状態 3 つ(冷めた・熱い・噴き出した瞬間)。
- 粒: 8×8 を 1 ドットずつ手で置いた(下の HAND)。
- 案3 の弧(32×16、4 コマ)と小さな閃光(48×48、3 コマ): 槍の通常攻撃とクリティカルの当たり(依頼者の決定 2026-11-25)。
- 刃の軌跡: 64×16 の帯。毛筋 1 本ずつ長さが違い、コマが進むと毛筋が抜ける。
出力: 粒 = assets/mmmo/textures/particle/mix_*.png と particles/mix_*.json(色の順 × 番号の順。PixelParticle.Shape と同じ数)、
      帯と岩 = assets/mmmo/textures/fx/mix/blade_<色>_<コマ>.png・rock_<色>_<状態>.png(状態 0 = 岩、1・2 = 光るひびだけ)・white.png(稲妻の箱用)、確認 = tools/preview/mix_fx.png
"""
import json
import os

import numpy as np
from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

from gen_pixel_fx import ORDER, RAMPS

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo')
DENS = 32                                  # 炎の 1 ブロックあたりのドット数


def ramp6(name):
    r = RAMPS[name]
    return [r[0], r[2], r[3], r[4], r[6], r[7]]


def mix(a, b, t):
    return tuple(int(round(x + (y - x) * t)) for x, y in zip(a, b))


def paint(idx, cols):
    """idx: -1 = 透明、0〜 = cols の番号。"""
    px = np.zeros(idx.shape + (4,), np.uint8)
    for k, c in enumerate(cols):
        m = idx == k
        px[m, :3] = c
        px[m, 3] = 255
    return px


# ---- 炎(熱の計算)

def bake_fire(W, H, frames, on_frames, seed, narrow=False):
    rs = np.random.RandomState(seed)
    heat = np.zeros((H, W), np.int32)
    sub = max(2, round(H / 5))
    p = 36 / (0.78 * H)
    ph = rs.rand() * 9
    xs = np.arange(W)
    ex = (xs + 0.5) / W * 2 - 1
    env = np.maximum(0, 1 - np.abs(ex) ** (1.2 if narrow else 2.2))
    out = []
    for f in range(frames):
        for s in range(sub):
            tt = f + s / sub
            n = 0.5 + 0.5 * np.sin(xs / W * (5 if narrow else 11) + ph + tt * 1.3) * np.cos(xs / W * 4.3 - tt * 0.9 + ph * 2)
            heat[H - 1] = np.minimum(36, np.round(36 * env * (0.45 + 0.75 * n) * (1 if f < on_frames else 0)))
            for y in range(1, H):
                d = rs.randint(-1, 2, W)
                dx = xs + d
                ok = (dx >= 0) & (dx < W)
                dec = int(p) + (rs.rand(W) < p - int(p))
                v = np.maximum(0, heat[y] - dec)
                heat[y - 1, dx[ok]] = v[ok]
        out.append(heat.copy())
    return out


def bands(heat):
    h = heat.astype(float)
    pad = np.pad(h, 1, mode='edge')
    sm = (h * 4 + pad[1:-1, :-2] + pad[1:-1, 2:] + pad[:-2, 1:-1] + pad[2:, 1:-1]) / 8
    b = np.select([sm < 3, sm < 8, sm < 14, sm < 21, sm < 28, sm < 33], [-1, 0, 1, 2, 3, 4], 5)
    # 1 ドットだけ浮いた点を、まわりの色に合わせる
    q = np.pad(b, 1, mode='edge')
    l, r, u, d = q[1:-1, :-2], q[1:-1, 2:], q[:-2, 1:-1], q[2:, 1:-1]
    alone = (b != l) & (b != r) & (b != u) & (b != d)
    return np.where(alone, np.where((l == r) | (l == u), l, np.where(u == d, u, r)), b)


FIRE = {  # 形: (幅, 高さ(ブロック), コマ, 火元を焚くコマ, 種類)
    'fire_tall': (2, 4, 16, 9, 2),
    'fire_small': (1, 1.5, 13, 7, 2),
    'fire_burst': (1, 1.5, 9, 3, 2),
}

# ---- 粒(8×8。1 ドットずつ手で置いた。数字は色の段)

HAND = {
    'mix_glint': ["......../...4..../...5..../.45554../...5..../...4..../......../........",
                  "...3..../...4..../..353.../3455543./..353.../...4..../...3..../........",
                  "......../.2...2../..3.3.../...4..../..3.3.../.2...2../......../........",
                  "......../......../...2..../..2.2.../...2..../......../......../........"],
    'mix_spark': ["......../..45..../.4554.../.35543../..3443../...32.../......../........",
                  "......../......../..44..../..3543../...332../......../......../........",
                  "......../......../......../...33.../...22.../......../......../........"],
    'mix_puff': ["..2332../.234432./23444432/23444332/.2343322/.223322./..2222../........",
                 "......../..2332../.234432./.234332./..23322./...222../......../........",
                 "......../......../..232.../..2332../...222../......../......../........",
                 "......../......../......../...22.../...2..../......../......../........"],
}


# ---- 案3 の弧と閃光(依頼者の決定 2026-11-25: 槍の通常攻撃とクリティカルは案3。見本帳の arcTex・flashTex と同じ描き方)

def arc_tex(frame):
    """薙ぎの弧(32×16)。2 つの円のずれで三日月にする。コマが進むと欠けて暗くなる。"""
    gaps = [[], [], [5, 6, 17, 18, 19, 27], [3, 4, 5, 9, 10, 15, 16, 17, 18, 22, 23, 27, 28, 29]][frame]
    idx = np.full((16, 32), -1)
    for y in range(16):
        for x in range(32):
            dx, dy = x - 15.5, y - 21.5
            r1 = (dx * dx + dy * dy) ** 0.5
            dy2 = y - (20.2 if frame == 0 else 18.4)
            r2 = (dx * dx * 0.92 + dy2 * dy2) ** 0.5
            if r1 > 19.5 or r2 < 15.2 or x in gaps:
                continue
            lv = (5 if frame < 2 else 3) if r1 > 18.4 else (4 if frame < 2 else 3) if r1 > 17 else 1 if r2 < 16.2 else (3 if frame < 3 else 2)
            idx[y, x] = max(1, lv - (1 if frame == 3 else 0))
    return idx


def flash_tex(frame):
    """小さな閃光(48×48)。長さの違う 8 本の先細りの光。"""
    spokes, n = [22, 12, 18, 9, 21, 14, 11, 17], 48
    idx = np.full((n, n), -1)
    for y in range(n):
        for x in range(n):
            dx, dy, best = x - 23.5, y - 23.5, 0
            for i in range(8):
                a = i * np.pi / 4 + 0.12
                L = spokes[i] * (1 if frame else 0.72)
                al = dx * np.cos(a) + dy * np.sin(a)
                pe = abs(-dx * np.sin(a) + dy * np.cos(a))
                if al < (L * 0.45 if frame == 2 else 0) or al > L:
                    continue
                wd = 3.4 * (1 - al / L) + 0.5
                if pe < wd:
                    best = max(best, 2 if frame == 2 else 5 if pe < wd * 0.4 and al < L * 0.7 else 4 if al < L * 0.55 else 3)
            if frame < 2 and abs(dx) + abs(dy) < (7 if frame else 5.5):
                best = 5
            if best:
                idx[y, x] = best
    return idx


ART = {'mix_arc': [arc_tex(f) for f in range(4)], 'mix_flash': [flash_tex(f) for f in range(3)]}


def hand(rows):
    g = rows.split('/')
    return np.array([[-1 if c == '.' else int(c) for c in row] for row in g])


# ---- 刃の軌跡(64×16。上の行が先を行く明るい縁)

def blade(frame):
    rs = np.random.RandomState(77)
    W, H = 64, 16
    idx = np.full((H, W), -1)
    for y in range(H):
        L = W * (0.5 + 0.5 * rs.rand()) * (1 - 0.35 * y / H) * (1, 0.8, 0.55)[frame]
        gone = rs.rand() < (0, 0.22, 0.5)[frame]
        if gone:
            continue
        k = y / (H - 1)
        base = 5 if k < 0.12 else 4 if k < 0.3 else 3 if k < 0.55 else 2 if k < 0.8 else 1
        for x in range(int(L)):
            idx[y, x] = max(0, base - int(x / L * 2.4) - (1 if frame == 2 else 0))
    return idx


# ---- 岩(16×16。まわりのブロックと同じ細かさ)

def rock(name, state):
    rs = np.random.RandomState(11)
    n = 16
    r = ramp6(name)
    grey = [(58, 50, 54), (78, 68, 72), (98, 86, 90), (120, 106, 110)]
    tones = [mix(r[1], g, 0.82) for g in grey]
    lo = rs.rand(5, 5)
    px = np.zeros((n, n, 4), np.uint8)
    px[..., 3] = 255
    crack = np.zeros((n, n), np.int8)
    for y in range(n):
        for x in range(n):
            v = lo[y * 4 // n, x * 4 // n] * 0.6 + rs.rand() * 0.55
            px[y, x, :3] = tones[0 if v < 0.3 else 1 if v < 0.62 else 2 if v < 0.92 else 3]
    for _ in range(2):                          # ひび: 端から歩かせる(枝分かれあり)
        cx, cy = rs.randint(n), 0
        for _k in range(int(n * (1.1 + rs.rand() * 0.5))):
            if cy >= n:
                break
            crack[cy, cx % n] = 2
            if rs.rand() < 0.12:
                bx, by = cx, cy
                for _m in range(n // 3):
                    bx += 1 if rs.rand() < 0.5 else -1
                    by += 1 if rs.rand() < 0.5 else 0
                    if by >= n:
                        break
                    crack[by, bx % n] = max(crack[by, bx % n], 1)
            s = rs.rand()
            if s < 0.3:
                cx += 1
            elif s < 0.6:
                cx -= 1
            else:
                cy += 1
    cols = {0: (r[1], r[1]), 1: (r[3], r[4]), 2: (r[4], r[5])}[state]
    px[crack == 1, :3] = cols[0]
    px[crack == 2, :3] = cols[1]
    if state:                                   # 熱い状態は、ひびだけの絵(岩の上に明るさを落とさず重ねる)
        px[crack == 0, 3] = 0
    return px


# ---- 氷の結晶(16×16。横に 4 面、上 0.3 が尖った先。0 = 地、1 = 縁の光、2 = 突き出した時の光)

def crystal(state):
    rs = np.random.RandomState(23)
    n = 16
    tones = [(70, 138, 206), (104, 176, 232), (146, 208, 246), (190, 232, 253)]
    px = np.zeros((n, n, 4), np.uint8)
    for f in range(4):
        slope = rs.randint(3, 9)
        for y in range(n):
            for x in range(4):
                edge = x == 0 or (y == 5 and x < 3)
                band = (x * 2 + y + slope) % 9 < 2                      # 斜めに走る照り
                k = 3 if band else (2 if y < 5 else 1) if f % 2 == 0 else (1 if y < 5 else 0)
                if y > 12:
                    k = max(0, k - 1)
                if state == 0:
                    px[y, f * 4 + x] = (tones[3] if edge else tones[k]) + (255,)
                elif edge or band and state == 2:
                    px[y, f * 4 + x] = ((236, 250, 255) if state == 2 else (170, 222, 255)) + (255,)
    return px


def main():
    tex = os.path.join(RES, 'textures/particle')
    pdir = os.path.join(RES, 'particles')
    fx = os.path.join(RES, 'textures/fx/mix')
    os.makedirs(fx, exist_ok=True)
    for d in (tex, pdir, fx):
        for f in os.listdir(d):
            if f.startswith('mix_smoke'):
                continue   # 墨の煙は tools/gen_ink_smoke.py の物(ここで消すと、Ink Studio が無い環境では作り直せない。2026-12-09: 生成元のずれ)
            if f.startswith(('mix_', 'fire_', 'blade_', 'rock_', 'crystal_')) and (d != pdir or f.startswith(('mix_', 'fire_'))):
                if d == fx or f.startswith(('mix_', 'fire_')):
                    os.remove(os.path.join(d, f))
    shown = []
    # 粒
    for shape, rows in HAND.items():
        names = []
        for pname in ORDER:
            for k, row in enumerate(rows):
                im = Image.fromarray(paint(hand(row), ramp6(pname)), 'RGBA')
                name = '%s_%s_%d' % (shape, pname, k)
                im.save(os.path.join(tex, name + '.png'))
                names.append('mmmo:' + name)
                if pname == 'fire':
                    shown.append(im.resize((32, 32), Image.NEAREST))
        json.dump({'textures': names}, open(os.path.join(pdir, shape + '.json'), 'w'), indent=2)
    # 案3 の弧と閃光
    for shape, idxs in ART.items():
        names = []
        for pname in ORDER:
            for k, idx in enumerate(idxs):
                im = Image.fromarray(paint(idx, ramp6(pname)), 'RGBA')
                name = '%s_%s_%d' % (shape, pname, k)
                im.save(os.path.join(tex, name + '.png'))
                names.append('mmmo:' + name)
                if pname in ('phys', 'fire'):
                    shown.append(im.resize((im.size[0] * 2, im.size[1] * 2), Image.NEAREST))
        json.dump({'textures': names}, open(os.path.join(pdir, shape + '.json'), 'w'), indent=2)
    # 炎
    for shape, (bw, bh, frames, on, variants) in FIRE.items():
        W, H = int(bw * DENS), int(bh * DENS)
        heats = [bake_fire(W, H, frames, on, 7 + v * 13 + len(shape) * 100) for v in range(variants)]
        idxs = [[bands(h) for h in hs] for hs in heats]
        names = []
        for pname in ORDER:
            cols = ramp6(pname)
            for v in range(variants):
                for k in range(frames):
                    im = Image.fromarray(paint(idxs[v][k], cols), 'RGBA')
                    name = '%s_%s_%d' % (shape, pname, v * frames + k)
                    im.save(os.path.join(tex, name + '.png'))
                    names.append('mmmo:' + name)
                    if pname in ('fire', 'dark') and v == 0 and k % 3 == 0:
                        shown.append(im)
        json.dump({'textures': names}, open(os.path.join(pdir, shape + '.json'), 'w'), indent=2)
    # 帯と岩
    for pname in ORDER:
        for f in range(3):
            im = Image.fromarray(paint(blade(f), ramp6(pname)), 'RGBA')
            im.save(os.path.join(fx, 'blade_%s_%d.png' % (pname, f)))
            if pname in ('fire', 'holy'):
                shown.append(im.resize((128, 32), Image.NEAREST))
        for s in range(3):
            im = Image.fromarray(rock(pname, s), 'RGBA')
            im.save(os.path.join(fx, 'rock_%s_%d.png' % (pname, s)))
            if pname in ('fire', 'phys', 'ice'):
                shown.append(im.resize((48, 48), Image.NEAREST))
    for s in range(3):
        im = Image.fromarray(crystal(s), 'RGBA')
        im.save(os.path.join(fx, 'crystal_%d.png' % s))
        shown.append(im.resize((48, 48), Image.NEAREST))
    Image.new('RGBA', (4, 4), (255, 255, 255, 255)).save(os.path.join(fx, 'white.png'))
    W, pad = 1500, 6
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
    sheet.convert('RGB').save(os.path.join(HERE, 'preview', 'mix_fx.png'))
    print('mix fx: particles', list(HAND) + list(ART) + list(FIRE), 'x', len(ORDER), 'colors; blade 3, rock 3')


if __name__ == '__main__':
    main()
