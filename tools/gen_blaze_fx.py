"""炎の演出(燃え盛る火の玉・爆発・メテオ・炎の道)のなめらかな絵。python3 tools/gen_blaze_fx.py

依頼者の指示 2026-11-23(スキルのエフェクト理論 v2): 軌跡・衝撃波・炎の塊は「なめらか」、火の粉など小さな粒は既存のドットの粒(gen_mob_fx)。
どれも白で描き、色は client/fx/Blaze が層ごとに掛ける(芯 = 淡黄白、殻 = 橙、縁 = 暗赤。理論の「白い芯 + 色の殻 + 暗い縁」の 3 層)。
煙と焦げ跡だけは陰影つきの灰色(明るさは周りの光で落とす)。コマは縦に並べる(Blaze.FRAMES)。
出力: assets/mmmo/textures/fx/blaze/*.png、tools/preview/blaze_fx.png(層を重ねた火の玉と爆発の見本を、昼の草原・夜の洞窟・雪原・ネザーの 4 つの背景で)
"""
import os

import numpy as np
from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo/textures/fx/blaze')
PREVIEW = os.path.join(HERE, 'preview', 'blaze_fx.png')

FRAMES = 8          # 炎の塊・炎の舌のコマ数(Blaze.FRAMES と同じ)
SMOKE_VARIANTS = 4  # 煙の形の数(Blaze.SMOKE_VARIANTS と同じ)


def grid(n, m=None):
    m = m or n
    y, x = np.mgrid[0:m, 0:n]
    dx, dy = (x - (n - 1) / 2) / ((n - 1) / 2), (y - (m - 1) / 2) / ((m - 1) / 2)
    return dx, dy, np.hypot(dx, dy), np.arctan2(dy, dx)


def tile_noise(n, cells, seed, m=None):
    """上下左右につながる、なめらかな雑音(0〜1)。コマを上へずらして炎を立ちのぼらせても継ぎ目が出ない。"""
    m = m or n
    rs = np.random.RandomState(seed)
    small = (rs.rand(cells, cells) * 255).astype(np.uint8)
    big = np.tile(small, (3, 3))
    im = Image.fromarray(big, 'L').resize((n * 3, m * 3), Image.BICUBIC)
    a = np.asarray(im, np.float64)[m:2 * m, n:2 * n] / 255
    return a


def fbm(n, seed, m=None, octaves=((4, 0.55), (8, 0.3), (16, 0.15))):
    m = m or n
    out = np.zeros((m, n))
    for i, (cells, w) in enumerate(octaves):
        out += tile_noise(n, cells, seed + i * 17, m) * w
    lo, hi = out.min(), out.max()
    return (out - lo) / max(1e-6, hi - lo)


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def white(a):
    a = np.clip(a, 0, 1)
    px = np.zeros(a.shape + (4,), np.uint8)
    px[..., :3] = 255
    px[..., 3] = (a * 255).astype(np.uint8)
    return px


def shaded(shade, alpha):
    px = np.zeros(alpha.shape + (4,), np.uint8)
    s = (np.clip(shade, 0, 1) * 255).astype(np.uint8)
    px[..., 0] = s
    px[..., 1] = s
    px[..., 2] = s
    px[..., 3] = (np.clip(alpha, 0, 1) * 255).astype(np.uint8)
    return px


def border(px):
    """コマの縁 1 画素を透明に(なめらかに描く時に隣のコマがにじまない)。"""
    px[0, :, 3] = 0
    px[-1, :, 3] = 0
    px[:, 0, 3] = 0
    px[:, -1, 3] = 0
    return px


def flame_ball(n=128):
    """燃え盛る炎の塊: 丸い芯から、上へ舐め上がる炎の縁。雑音を上へずらしてコマにする(立ちのぼる)。"""
    dx, dy, r, _ = grid(n)
    dx, dy, r = dx / 0.74, dy / 0.74, r / 0.74      # 舐め上がる炎がコマの縁で切れないように小さめに
    noise = fbm(n, 11, octaves=((4, 0.45), (8, 0.3), (16, 0.17), (32, 0.08)))
    noise2 = fbm(n, 23, octaves=((6, 0.5), (12, 0.3), (24, 0.2)))
    frames = []
    for k in range(FRAMES):
        sh = int(round(k * n / FRAMES))
        nz = np.roll(noise, -sh, axis=0)            # 上へ流れる
        nz2 = np.roll(noise2, -2 * sh, axis=0)
        up = np.clip(-dy, 0, 1)                      # 上の側ほど炎が伸びる
        rr = r * (1.0 - 0.22 * up) + (nz - 0.5) * 0.42 + (nz2 - 0.5) * 0.3 * (0.3 + up)
        d = np.clip((1.0 - rr) * 1.6, 0, 1)
        # 中ほどに明暗の筋(渦巻く炎の模様)を残す。縁は雑音で舐め上がる
        swirl = 0.78 + 0.22 * smooth(0.25, 0.75, nz2)
        a = smooth(0.02, 0.7, d) ** 0.85 * swirl * smooth(1.32, 1.18, np.maximum(np.abs(dx), np.abs(dy)))
        frames.append(border(white(a)))
    return np.concatenate(frames, axis=0)


def tongue(w=48, h=96):
    """炎の舌(縦長のしずく形。上が細い)。尾・炎の道・火の柱に。"""
    dx, dy, _, _ = grid(w, h)
    noise = fbm(w, 31, h, octaves=((4, 0.6), (8, 0.4)))
    frames = []
    for k in range(FRAMES):
        nz = np.roll(noise, -int(round(k * h / FRAMES)), axis=0)
        t = (dy + 1) / 2                             # 0 = 上、1 = 下
        width = 0.15 + 0.85 * np.sin(np.clip(t, 0, 1) * np.pi * 0.62) ** 1.3
        sway = (nz - 0.5) * 0.5 * (1 - t)
        edge = 1 - np.abs(dx - sway) / np.maximum(0.05, width)
        d = np.clip(edge * 1.4 + (nz - 0.5) * 0.6, 0, 1) * smooth(0.0, 0.25, t) * smooth(1.0, 0.82, t)
        frames.append(border(white(smooth(0.03, 0.8, d))))
    return np.concatenate(frames, axis=0)


def glow(n=64):
    """やわらかい光の暈(芯の閃光・熱のにじみ)。"""
    _, _, r, _ = grid(n)
    return border(white(np.exp(-r * r * 4.5) * smooth(1.0, 0.85, r)))


def smoke(n=64):
    """もくもくした煙(上が明るい)。形違いを縦に並べる。"""
    dx, dy, r, _ = grid(n)
    out = []
    for v in range(SMOKE_VARIANTS):
        rs = np.random.RandomState(70 + v)
        dens = np.zeros((n, n))
        for _ in range(6):
            cx, cy = rs.uniform(-0.35, 0.35), rs.uniform(-0.3, 0.3)
            s = rs.uniform(0.28, 0.45)
            dens += np.exp(-((dx - cx) ** 2 + (dy - cy) ** 2) / (2 * s * s))
        nz = fbm(n, 90 + v * 7)
        dens = dens / dens.max() * (0.65 + 0.55 * nz)
        a = smooth(0.25, 0.8, dens) * smooth(1.0, 0.8, r)
        shade = 0.55 + 0.35 * (-dy * 0.5 + 0.5) + 0.15 * (nz - 0.5)
        out.append(border(shaded(shade, a * 0.95)))
    return np.concatenate(out, axis=0)


def ring(n=128):
    """衝撃波の輪: 外の縁が鋭く明るく、内へ流れて消える。放射の筋で勢いを出す。"""
    _, _, r, th = grid(n)
    streak = 0.75 + 0.25 * fbm(n, 55, octaves=((24, 0.7), (48, 0.3)))
    lead = 0.93
    inner = np.exp(-np.clip(lead - r, 0, None) / 0.14) * (r <= lead)
    outer = smooth(lead + 0.04, lead, r) * (r > lead)
    a = (inner + outer) * streak
    return border(white(a))


def scorch(n=128):
    """焦げ跡(地面に寝かせる暗い跡。縁は不揃い、放射のひび)。"""
    dx, dy, r, th = grid(n)
    nz = fbm(n, 61)
    edge = r + (nz - 0.5) * 0.35
    a = smooth(0.95, 0.45, edge) * 0.9
    cracks = (np.abs(np.sin(th * 7 + nz * 4)) < 0.08) * smooth(1.0, 0.6, r) * 0.6
    a = np.clip(a + cracks * smooth(1.1, 0.9, edge), 0, 1)
    shade = 0.10 + 0.12 * nz + 0.10 * smooth(0.2, 0.0, r)   # 真ん中は少し赤熱の名残(色は Blaze が掛ける)
    return border(shaded(shade, a))


def card(w=16, h=24):
    """切り札の一閃の光る札(ドットの絵。補間なしで描く)。金の縁・象牙の地・真ん中に金の星と赤い菱。2026-11-24"""
    gold, gold_d, ivory, red = (255, 214, 96), (196, 140, 40), (250, 240, 214), (200, 40, 50)
    px = np.zeros((h, w, 4), np.uint8)
    for y in range(h):
        for x in range(w):
            edge = x in (0, w - 1) or y in (0, h - 1)
            corner = (x in (0, w - 1)) and (y in (0, h - 1))
            if corner:
                continue
            inner = x in (1, w - 2) or y in (1, h - 2)
            c = gold_d if edge else gold if inner else ivory
            px[y, x] = c + (255,)
    cx, cy = (w - 1) / 2, (h - 1) / 2
    for y in range(h):
        for x in range(w):
            d = abs(x - cx) + abs(y - cy)
            if d <= 2.6:
                px[y, x] = red + (255,)
            elif d <= 4.2 and (abs(x - cx) < 0.6 or abs(y - cy) < 0.6):
                px[y, x] = gold + (255,)
    # 隅の小さな印
    for (x, y) in ((3, 3), (w - 4, h - 4)):
        px[y, x] = red + (255,)
    return px


def save(px, name):
    os.makedirs(RES, exist_ok=True)
    Image.fromarray(px, 'RGBA').save(os.path.join(RES, name + '.png'))


# ---- 見本(4 つの背景に重ねる)

BACKS = [('昼の草原', (126, 178, 92)), ('夜の洞窟', (20, 20, 26)), ('雪原', (232, 238, 242)), ('ネザー', (106, 30, 26))]
FIRE = {'core': (255, 243, 196), 'shell': (255, 106, 31), 'rim': (138, 26, 10), 'smoke': (58, 46, 40)}


def tint(px, rgb, alpha=1.0):
    a = px[..., 3:4] / 255 * alpha
    col = px[..., :3] / 255 * np.array(rgb) / 255
    return col, a


def over(dst, col, a):
    return dst * (1 - a) + col * a


def add(dst, col, a):
    return np.clip(dst + col * a, 0, 1)


def place(canvas, layer_px, rgb, alpha, mode, cx, cy, size):
    im = Image.fromarray(layer_px, 'RGBA').resize((size, size), Image.BILINEAR)
    px = np.asarray(im)
    col, a = tint(px, rgb, alpha)
    x0, y0 = cx - size // 2, cy - size // 2
    h, w = canvas.shape[:2]
    ax0, ay0, ax1, ay1 = max(0, x0), max(0, y0), min(w, x0 + size), min(h, y0 + size)
    col = col[ay0 - y0:ay1 - y0, ax0 - x0:ax1 - x0]
    a = a[ay0 - y0:ay1 - y0, ax0 - x0:ax1 - x0]
    sub = canvas[ay0:ay1, ax0:ax1]
    canvas[ay0:ay1, ax0:ax1] = over(sub, col, a) if mode == 'alpha' else add(sub, col, a)


def preview(flame, tong, glw, smk, rng, sco):
    cell = 200
    out = np.zeros((cell * 2, cell * len(BACKS), 3))
    f0 = flame[:128]
    f3 = flame[128 * 3:128 * 4]
    for i, (_, bg) in enumerate(BACKS):
        for row in range(2):
            c = np.ones((cell, cell, 3)) * np.array(bg) / 255
            cx, cy = cell // 2, cell // 2
            if row == 0:
                # 火の玉(Blaze.orb と同じ重ね方): 熱の暈(加算)→ 暗い縁(重ね)→ 橙の体(重ね)→ 黄の体(重ね)→ 芯(加算)
                place(c, glw, FIRE['shell'], 0.3, 'add', cx, cy, 150)
                place(c, f3, FIRE['rim'], 0.9, 'alpha', cx, cy, 112)
                place(c, f0, FIRE['shell'], 1.0, 'alpha', cx, cy, 98)
                place(c, f3, (255, 170, 60), 0.9, 'alpha', cx, cy + 4, 78)
                place(c, glw, FIRE['core'], 0.8, 'add', cx, cy + 6, 50)
            else:
                # 爆発の 2 tick 目: 焦げ跡・衝撃の輪・煙・炎の塊・芯
                place(c, sco, (90, 60, 40), 0.8, 'alpha', cx, cy + 40, 150)
                place(c, rng, FIRE['shell'], 0.9, 'add', cx, cy + 40, 190)
                place(c, smk[:64], FIRE['smoke'], 0.75, 'alpha', cx - 30, cy - 30, 100)
                place(c, smk[64:128], FIRE['smoke'], 0.75, 'alpha', cx + 32, cy - 24, 96)
                place(c, f0, FIRE['rim'], 0.9, 'alpha', cx, cy, 150)
                place(c, f3, FIRE['shell'], 1.0, 'alpha', cx, cy, 130)
                place(c, tong[:96], FIRE['shell'], 0.9, 'alpha', cx, cy - 50, 80)
                place(c, glw, FIRE['core'], 0.6, 'add', cx, cy, 70)
            out[row * cell:(row + 1) * cell, i * cell:(i + 1) * cell] = c
    os.makedirs(os.path.dirname(PREVIEW), exist_ok=True)
    Image.fromarray((out * 255).astype(np.uint8), 'RGB').save(PREVIEW)


def main():
    flame = flame_ball()
    tong = tongue()
    glw = glow()
    smk = smoke()
    rng = ring()
    sco = scorch()
    save(flame, 'flame')
    save(tong, 'tongue')
    save(glw, 'glow')
    save(smk, 'smoke')
    save(rng, 'ring')
    save(sco, 'scorch')
    save(card(), 'card')
    preview(flame, tong, glw, smk, rng, sco)
    print('blaze textures: 7;', os.path.relpath(PREVIEW, os.path.join(HERE, '..')))


if __name__ == '__main__':
    main()
