"""魔装士の魔装の刃(依頼者の指示 2026-12-09「段ごとに育つ・立体のモデル・結晶」→ 同日「ダサい」: 棘がごちゃごちゃ・色が地味・形が平凡 → 選んだ案 A「宝石の一枚刃」)。

宝石の一枚刃: 菱形の断面(中央の稜と、縁の細い面取り)の平たい結晶の剣身、稜に沿って光る溝、鍔は横へ伸びる 2 本の結晶と真ん中の宝石。
段で剣身が長く広くなり、刃を囲む宝石の輪が増える(3・5・7)。鍔は上へ反る翼の形。色は段ごとに深い紫 → 明るい紫 → 光る紫(縁は白に近い水色)。
杖の立体モデル(models/item/gear/base/bb_staff.obj。Y が上、1 = 1 ブロック、中心 x = z = 0.5)と同じ座標で、杖の頭(y ≈ 1.2)から上へ伸ばす。
書く物: models/item/magi/blade_<段>.obj・magi.mtl、textures/item/magi_blade_<段>.png、models/item/magi_blade_<段>.json。
magic_blade.json の段の切り替え(custom_model_data)は tools/gen_jobs.py の blade() が書く。
  python tools/gen_magi_blade.py            # 書く
  python tools/gen_magi_blade.py --preview  # tools/preview/magi_blades.png
"""
import json
import math
import os
import sys

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
OBJ_DIR = os.path.join(ASSETS, 'models/item/magi')

# 段ごとの色(client/MagicBladeLook.ARM_COLORS と同じ)
STAGE_COLORS = {1: 0x9A5CFF, 2: 0xC28CFF, 3: 0xF0DCFF}
# 絵の升(4×4 の色。行 = 面の種類)
CELLS = ['light', 'mid', 'dark', 'edge', 'core', 'shard', 'shard_dark', 'tip', 'gold', 'gold_light', 'gold_dark', 'wrap', 'wrap_dark']
TEX = 16
CELL = 4

# 杖の持ち方(models/item/gear/base_staff.json と同じ)と、裂け目の出現(client/fx/ArmsRiftRender は FIXED で品を描き、Z に -45 度で起こす)
HAND = {'thirdperson_righthand': {'translation': [0, 3, 1.25]}, 'thirdperson_lefthand': {'translation': [0, 3, 1.25]},
        'firstperson_righthand': {'translation': [1.5, 0, -2.75]}, 'firstperson_lefthand': {'translation': [1.5, 0, -2.75]},
        'ground': {'translation': [0, 9.5, 0], 'scale': [0.5, 0.5, 0.5]},
        'gui': {'rotation': [-13, 128, 65], 'translation': [0, -1, 0], 'scale': [0.5, 0.5, 0.5]}}
FIXED_SCALE = 0.9


def rgb(c):
    return ((c >> 16) & 255, (c >> 8) & 255, c & 255)


def mix(a, b, t):
    return tuple(int(round(x + (y - x) * t)) for x, y in zip(a, b))


# 段ごとの色(鮮やかに: 灰色へ寄せない。2026-12-09)
PALETTES = {
    1: dict(light=0xF0C860, mid=0xC89A38, dark=0x7A5418, edge=0xFFE8A0, core=0xFFF4C8, shard=0xE0B040, shard_dark=0x8A6418, tip=0xFFE08A,
            gold=0xD8A840, gold_light=0xF8D878, gold_dark=0x6A4810, wrap=0x9A7028, wrap_dark=0x5A3C10),
    2: dict(light=0xFFD870, mid=0xDCAC40, dark=0x8A6020, edge=0xFFF0B8, core=0xFFF8DC, shard=0xF0C850, shard_dark=0x9A7020, tip=0xFFEAA0,
            gold=0xE8B848, gold_light=0xFFE490, gold_dark=0x74500F, wrap=0xA87A2C, wrap_dark=0x604012),
    3: dict(light=0xFFE490, mid=0xF0C050, dark=0x9A7028, edge=0xFFF6D0, core=0xFFFCEC, shard=0xFFD860, shard_dark=0xA87C28, tip=0xFFF0C0,
            gold=0xF8C850, gold_light=0xFFEEA8, gold_dark=0x7A5612, wrap=0xB88430, wrap_dark=0x684614),
}   # 2026-12-09 依頼者の指示「色は金」: 剣身・鍔・柄ともに金。段ごとに明るく


def palette(stage):
    return {k: rgb(v) for k, v in PALETTES[stage].items()}


def write_texture(stage):
    pal = palette(stage)
    im = Image.new('RGBA', (TEX, TEX), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for i, name in enumerate(CELLS):
        x, y = (i % 4) * CELL, (i // 4) * CELL
        d.rectangle([x, y, x + CELL - 1, y + CELL - 1], fill=pal[name] + (255,))
    path = os.path.join(ASSETS, 'textures/item/magi_blade_%d.png' % stage)
    im.save(path)
    return path


def uv(name):
    i = CELLS.index(name)
    u = ((i % 4) * CELL + CELL / 2) / TEX
    v = ((i // 4) * CELL + CELL / 2) / TEX
    return u, 1 - v   # flip_v = false: OBJ の v は下から


# ------------------------------------------------------------------ 形

def vsub(a, b):
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def vadd(a, b):
    return (a[0] + b[0], a[1] + b[1], a[2] + b[2])


def vmul(a, s):
    return (a[0] * s, a[1] * s, a[2] * s)


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def norm(a):
    n = math.sqrt(a[0] ** 2 + a[1] ** 2 + a[2] ** 2) or 1.0
    return (a[0] / n, a[1] / n, a[2] / n)


class Mesh:
    def __init__(self):
        self.faces = []   # (点の列, 色の名前)

    def face(self, pts, name):
        self.faces.append((pts, name))


def frame(axis):
    """軸 axis に直交する 2 本(幅の向き w、厚みの向き t)。幅はなるべく X に沿わせる。"""
    a = norm(axis)
    ref = (0, 0, 1) if abs(a[2]) < 0.9 else (1, 0, 0)
    t = norm(cross(a, cross(ref, a)))   # 厚み = Z 寄り
    w = norm(cross(t, a))
    return a, w, t


def crystal(m, base, axis, length, width, thick, tip, taper=0.85, bottom=0.06, face_names=('light', 'mid', 'dark'), ridge=None):
    """細長い六角の結晶: base から axis へ length の胴、先は tip の長さで尖る。ridge = 表と裏の中心に走る光る筋の色(無ければ None)。"""
    a, w, t = frame(axis)
    hw, ht = width / 2, thick / 2
    ring = [(hw, 0), (hw * 0.5, ht), (-hw * 0.5, ht), (-hw, 0), (-hw * 0.5, -ht), (hw * 0.5, -ht)]

    def at(y, s, k):
        return vadd(vadd(base, vmul(a, y)), vadd(vmul(w, s[0] * k), vmul(t, s[1] * k)))

    bot = [at(0, s, 1.0) for s in ring]
    top = [at(length, s, taper) for s in ring]
    apex = vadd(base, vmul(a, length + tip))
    root = vadd(base, vmul(a, -bottom))
    # 面の種類: 表裏(厚みの向き)の面は明るい・暗い、縁の面は中間
    kinds = [face_names[0], face_names[1], face_names[1], face_names[2], face_names[2], face_names[0]]
    kinds = ['light', 'mid', 'mid', 'dark', 'dark', 'light'] if face_names == ('light', 'mid', 'dark') else kinds
    for i in range(6):
        j = (i + 1) % 6
        m.face([bot[i], bot[j], top[j], top[i]], kinds[i])
        m.face([top[i], top[j], apex], 'tip' if kinds[i] == 'light' else kinds[i])
        m.face([bot[j], bot[i], root], 'dark')
    if ridge:
        # 表と裏の中心に、少し浮いた細い光る筋(紋)
        for side in (1, -1):
            for (y0, y1) in ridge:
                k0 = 1 - (1 - taper) * y0 / length
                k1 = 1 - (1 - taper) * y1 / length
                off = ht * 1.02 * side
                rw = hw * 0.16
                p = [vadd(vadd(base, vmul(a, y0)), vadd(vmul(w, -rw * k0), vmul(t, off * k0))),
                     vadd(vadd(base, vmul(a, y0)), vadd(vmul(w, rw * k0), vmul(t, off * k0))),
                     vadd(vadd(base, vmul(a, y1)), vadd(vmul(w, rw * k1), vmul(t, off * k1))),
                     vadd(vadd(base, vmul(a, y1)), vadd(vmul(w, -rw * k1), vmul(t, off * k1)))]
                if side > 0:
                    p = p[::-1]
                m.face(p, 'core')


def lean(deg_side, deg_front=0.0, side=1):
    """上向きから横(X)へ deg_side 度、前(Z)へ deg_front 度傾けた向き。side = 左右。"""
    s, f = math.radians(deg_side), math.radians(deg_front)
    return norm((math.sin(s) * side, math.cos(s) * math.cos(f), math.sin(f)))


C = (0.5, 0.0, 0.5)


def P(y, x=0.0, z=0.0):
    return (0.5 + x, y, 0.5 + z)


def shard(m, at, axis, length, width):
    crystal(m, at, axis, length * 0.7, width, width * 0.7, length * 0.3, taper=0.8, bottom=0.03, face_names=('shard', 'shard', 'shard_dark'))


GLOW_LIFT = 1.25   # 光の面を刃の面から浮かせる割合(厚みの半分に対して)
GLOW_WIDE = 2.2    # 樋の光の幅(樋に対する倍率)
ETCH = 0.28       # 根元の刻印の長さ(剣身に対する割合)


def oriented(m, pts, name, inside):
    """面の向きを inside から外向きにそろえて足す。"""
    n = cross(vsub(pts[1], pts[0]), vsub(pts[2], pts[0]))
    c = vmul(sum_pts(pts), 1.0 / len(pts))
    if sum(a * b for a, b in zip(n, vsub(c, inside))) < 0:
        pts = pts[::-1]
    m.face(pts, name)


def sum_pts(pts):
    return (sum(p[0] for p in pts), sum(p[1] for p in pts), sum(p[2] for p in pts))


def sword(m, y0, length, width, thick, tip, glow=None):
    """剣身(2026-12-09 依頼者の見本: 両手剣の直刃): 菱形の断面、先へ僅かに細る真っ直ぐな胴、短く尖る先。
    根元に刻印(暗い金の紋: 芯の線・菱形・横線、表と裏)。"""
    bevel = 0.3

    def ring(y, k):
        hw, ht = width / 2 * k, thick / 2 * k
        b = hw * (1 - bevel)
        pts = [(hw, 0), (b, ht * 0.4), (0, ht), (-b, ht * 0.4), (-hw, 0), (-b, -ht * 0.4), (0, -ht), (b, -ht * 0.4)]
        return [P(y, x, z) for x, z in pts]
    kinds = ['edge', 'light', 'mid', 'edge', 'edge', 'dark', 'mid', 'edge']   # 面 i = 点 i → i+1
    rings = [ring(y0, 1.0), ring(y0 + length * ETCH, 0.97), ring(y0 + length, 0.78)]
    for r0, r1 in zip(rings, rings[1:]):
        for i in range(8):
            j = (i + 1) % 8
            m.face([r0[j], r0[i], r1[i], r1[j]], kinds[i])
    apex = P(y0 + length + tip)
    top = rings[-1]
    for i in range(8):
        j = (i + 1) % 8
        m.face([top[j], top[i], apex], 'tip' if kinds[i] == 'light' else kinds[i])
    root = P(y0 - 0.03)
    for i in range(8):
        j = (i + 1) % 8
        m.face([rings[0][i], rings[0][j], root], 'dark')

    def plate(side, pts, name):
        z = thick / 2 * 1.1 * side
        q = [P(y, x, z) for x, y in pts]
        m.face(q[::-1] if side < 0 else q, name)
        if glow is not None:   # 魔装の脈打つ光(2026-12-09 依頼者の選択「刃の筋が脈打って光る」): 刻印の上に少し浮かせた光の面
            g = [P(y, x, thick / 2 * GLOW_LIFT * side) for x, y in pts]
            glow.face(g[::-1] if side < 0 else g, 'core')
    ya, yb = y0 + 0.05, y0 + length * ETCH
    for side in (1, -1):
        lw = width * 0.05
        plate(side, [(-lw, ya), (lw, ya), (lw, yb), (-lw, yb)], 'gold_dark')   # 刻印の芯
        step = (yb - ya) / 3
        for g in range(3):
            cy = ya + step * (g + 0.5)
            dw, dh = width * 0.3, step * 0.32
            plate(side, [(0, cy - dh), (dw, cy), (0, cy + dh), (-dw, cy)], 'gold_dark')   # 菱形
            by, bw, bh = ya + step * g, width * 0.22, step * 0.05
            plate(side, [(-bw, by - bh), (bw, by - bh), (bw, by + bh), (-bw, by + bh)], 'gold_dark')   # 横線
    # 樋(ひ): 刻印の先から先の手前まで、稜に沿う光る細い筋
    for side in (1, -1):
        y1, y2 = yb + 0.03, y0 + length * 0.96
        w1, w2 = width * 0.05, width * 0.03
        z = thick / 2 * 1.02 * side
        q = [P(y1, -w1, z), P(y1, w1, z), P(y2, w2, z * 0.8), P(y2, -w2, z * 0.8)]
        m.face(q[::-1] if side < 0 else q, 'core')
        if glow is not None:   # 樋の光: 樋より幅広く、少し浮かせる
            zg = thick / 2 * GLOW_LIFT * side
            g = [P(y1, -w1 * GLOW_WIDE, zg), P(y1, w1 * GLOW_WIDE, zg), P(y2 + tip * 0.5, w2 * GLOW_WIDE * 0.5, zg * 0.8), P(y2 + tip * 0.5, -w2 * GLOW_WIDE * 0.5, zg * 0.8)]
            glow.face(g[::-1] if side < 0 else g, 'core')


def chain(m, path, half_w, half_t, names, caps=True):
    """XY 面の折れ線 path に沿う四角い棒(断面: 面内の幅 half_w、Z の厚み half_t。数か列)。"""
    n = len(path)
    hw = half_w if isinstance(half_w, list) else [half_w] * n
    ht = half_t if isinstance(half_t, list) else [half_t] * n
    secs = []
    for i, c in enumerate(path):
        a, b = path[max(0, i - 1)], path[min(n - 1, i + 1)]
        t = norm(vsub(b, a))
        nn = (-t[1], t[0], 0.0)
        secs.append([vadd(vadd(c, vmul(nn, hw[i] * sx)), (0, 0, ht[i] * sz)) for sx, sz in ((1, 1), (-1, 1), (-1, -1), (1, -1))])
    for i in range(n - 1):
        mid = vmul(vadd(path[i], path[i + 1]), 0.5)
        name = names[i] if isinstance(names, list) else names
        for k in range(4):
            l = (k + 1) % 4
            oriented(m, [secs[i][k], secs[i][l], secs[i + 1][l], secs[i + 1][k]], name, mid)
    if caps:
        for i, nb in ((0, 1), (n - 1, n - 2)):
            inside = path[nb]
            name = names[0] if isinstance(names, list) else names
            oriented(m, [secs[i][0], secs[i][1], secs[i][2], secs[i][3]], name, inside)


def gem(m, c, r, h, names=('light', 'mid', 'dark')):
    """縦長の八面体の宝石(中心 c、半径 r、上下の高さ h)。"""
    top, bot = (c[0], c[1] + h, c[2]), (c[0], c[1] - h, c[2])
    ring = [(c[0] + math.cos(a) * r, c[1], c[2] + math.sin(a) * r) for a in [i * math.pi / 3 + math.pi / 6 for i in range(6)]]
    for i in range(6):
        j = (i + 1) % 6
        m.face([ring[j], ring[i], top], names[i % 2])
        m.face([ring[i], ring[j], bot], names[2])


def guard(m, stage):
    """鍔(2026-12-09 依頼者の見本): 真ん中の台から左右へ伸び、先が剣身の方へ反る腕。腕の先は節を刻んで平たく広がる。"""
    span = {1: 0.3, 2: 0.36, 3: 0.42}[stage]
    rise = span * 0.55
    y = 1.27
    for side in (1, -1):
        path, hw, names = [], [], []
        N = 10
        for i in range(N + 1):
            u = i / N
            path.append(P(y + rise * u ** 2.2, side * (0.05 + span * u))[:2] + (0.5,))
            hw.append(0.026 + 0.016 * u)
        path = [(p[0], p[1], 0.5) for p in path]
        names = ['gold' if i < 6 else ('gold_light' if i % 2 == 0 else 'gold_dark') for i in range(N)]
        chain(m, path, hw, [0.03 + 0.008 * (i / N) for i in range(N + 1)], names)
    # 真ん中の台(剣身の根元を包む。剣身の側へ短い三角の舌)
    box = [P(y - 0.045, -0.07, -0.045), P(y - 0.045, 0.07, -0.045), P(y + 0.05, 0.07, -0.045), P(y + 0.05, -0.07, -0.045)]
    chain(m, [P(y - 0.045), P(y + 0.05)], 0.075, 0.048, 'gold_light')
    for side in (1, -1):
        z = 0.05 * side
        q = [P(y + 0.05, -0.06, z), P(y + 0.05, 0.06, z), P(y + 0.14, 0.0, z * 0.6)]
        m.face(q[::-1] if side < 0 else q, 'gold')


# 段ごとの剣身(長さ・幅・厚み・先の長さ。2026-12-09 依頼者の見本: 細い直刃、先の高さは前のまま)
SWORDS = {1: (1.22, 0.15, 0.045, 0.16), 2: (1.57, 0.17, 0.05, 0.18), 3: (1.95, 0.19, 0.055, 0.2)}


def band(m, y0, y1, r, names, sides=8, turn=0.0):
    """杖を包む八角の筒(y0 → y1、半径 r)。names = 面の色(交互)。"""
    ring = lambda y: [P(y, math.cos(turn + i * 2 * math.pi / sides) * r, math.sin(turn + i * 2 * math.pi / sides) * r) for i in range(sides)]
    a, b = ring(y0), ring(y1)
    for i in range(sides):
        j = (i + 1) % sides
        m.face([a[j], a[i], b[i], b[j]], names[i % len(names)])
    for i in range(1, sides - 1):
        m.face([b[0], b[i], b[i + 1]], names[0])
        m.face([a[0], a[i + 1], a[i]], names[0])


def grip(m):
    """柄(2026-12-09 依頼者の見本): 鍔の下から螺旋の筋の握り、首の環、輪の柄頭(上が尖る涙形の輪)。"""
    y, k = GRIP_LO, 0
    while y < GRIP_HI - 1e-6:
        y1 = min(GRIP_HI, y + GRIP_STEP)
        band(m, y, y1, GRIP_R, ('wrap', 'wrap_dark'), turn=k * math.pi / 6)
        band(m, y + GRIP_STEP * 0.35, y + GRIP_STEP * 0.65, GRIP_R + 0.014, ('gold', 'gold_light', 'gold_dark', 'gold'), turn=k * math.pi / 6)   # 螺旋の筋
        y += GRIP_STEP
        k += 1
    band(m, GRIP_HI, GRIP_HI + 0.04, GRIP_R + 0.012, ('gold_dark', 'gold'))
    band(m, 0.2, GRIP_LO, GRIP_R * 0.75, ('gold', 'gold_light'))          # 首
    band(m, 0.17, 0.22, GRIP_R + 0.01, ('gold_light', 'gold'))            # 首の環
    band(m, 0.26, 0.29, GRIP_R + 0.004, ('gold_light', 'gold'))
    # 輪の柄頭: 上が尖る涙形の輪(XY 面)
    cy, r = 0.04, 0.075
    path = []
    for i in range(17):
        a = -math.pi / 2 + i * 2 * math.pi / 16
        x, yy = math.cos(a) * r, math.sin(a) * r
        if yy > 0:
            x *= 1 - yy / r * 0.75
            yy *= 1.5
        path.append(P(cy + yy, x))
    path = [(p[0], p[1], 0.5) for p in path]
    chain(m, path, 0.02, 0.03, 'gold_light', caps=False)


GRIP_R, GRIP_STEP = 0.06, 0.06
GRIP_LO, GRIP_HI = 0.3, 1.2


def blade(stage, glow=None):
    m = Mesh()
    L, W, T, tip = SWORDS[stage]
    sword(m, 1.32, L, W, T, tip, glow)
    guard(m, stage)
    grip(m)
    return m


def extent(m):
    ys = [p[1] for f, _ in m.faces for p in f]
    return min(ys), max(ys)


def write_obj(stage, m, stem='blade'):
    os.makedirs(OBJ_DIR, exist_ok=True)
    lines = ['# tools/gen_magi_blade.py が書く。手で直さない', 'mtllib magi.mtl', 'usemtl blade', 'o blade']
    vs, vts, vns, fs = [], [], [], []
    vi, ti, ni = {}, {}, {}

    def idx(table, lst, key):
        if key not in table:
            lst.append(key)
            table[key] = len(lst)
        return table[key]

    for pts, name in m.faces:
        n = norm(cross(vsub(pts[1], pts[0]), vsub(pts[2], pts[0])))
        nk = tuple(round(c, 4) for c in n)
        tk = tuple(round(c, 5) for c in uv(name))
        refs = []
        for p in pts:
            pk = tuple(round(c, 5) for c in p)
            refs.append('%d/%d/%d' % (idx(vi, vs, pk), idx(ti, vts, tk), idx(ni, vns, nk)))
        fs.append('f ' + ' '.join(refs))
    lines += ['v %.5f %.5f %.5f' % v for v in vs]
    lines += ['vt %.5f %.5f' % t for t in vts]
    lines += ['vn %.4f %.4f %.4f' % n for n in vns]
    lines += fs
    with open(os.path.join(OBJ_DIR, '%s_%d.obj' % (stem, stage)), 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(lines) + '\n')
    with open(os.path.join(OBJ_DIR, 'magi.mtl'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('# tools/gen_magi_blade.py が書く\nnewmtl blade\nKd 1.0 1.0 1.0\nmap_Kd #blade\n')


def write_model(stage, m, name='blade', lohi=None):
    lo, hi = lohi or extent(m)
    a = FIXED_SCALE * ((lo + hi) / 2 - 0.5) * 16   # 刃の真ん中を品の中心へ(Z に +45 度回した向きで戻す)
    r = math.sqrt(0.5)
    display = dict(HAND)
    display['fixed'] = {'rotation': [0, 0, 45], 'translation': [round(a * r, 2), round(-a * r, 2), 0], 'scale': [FIXED_SCALE] * 3}
    model = {'loader': 'neoforge:obj', 'model': 'mmmo:models/item/magi/%s_%d.obj' % (name, stage), 'flip_v': False, 'automatic_culling': False,
             'shade_quads': True, 'gui_light': 'front', 'textures': {'blade': 'mmmo:item/magi_blade_%d' % stage, 'particle': 'mmmo:item/magi_blade_%d' % stage},
             'display': display}
    with open(os.path.join(ASSETS, 'models/item/magi_%s_%d.json' % (name, stage)), 'w', encoding='utf-8', newline='\n') as f:
        json.dump(model, f, ensure_ascii=False, indent=1)
        f.write('\n')


# ------------------------------------------------------------------ 見本の絵

def preview(out):
    W, H = 900, 640
    img = Image.new('RGB', (W, H), (20, 22, 30))
    d = ImageDraw.Draw(img)
    light = norm((0.5, 0.7, 0.8))
    for col, stage in enumerate((1, 2, 3)):
        m = blade(stage)
        pal = palette(stage)
        for row, yaw in enumerate((20, 75)):
            cx, base_y = 150 + col * 300, 300 + row * 320 - 30
            s = 120
            cy_, sy = math.cos(math.radians(yaw)), math.sin(math.radians(yaw))

            def proj(p):
                x, y, z = p[0] - 0.5, p[1] - 1.0, p[2] - 0.5
                xr, zr = x * cy_ + z * sy, -x * sy + z * cy_
                return (cx + xr * s, base_y - y * s * 0.95 + zr * s * 0.15), zr
            # 杖(目安)
            d.line([proj(P(-0.6))[0], proj(P(1.25))[0]], fill=(110, 80, 55), width=6)
            d.ellipse([proj(P(1.25))[0][0] - 9, proj(P(1.25))[0][1] - 9, proj(P(1.25))[0][0] + 9, proj(P(1.25))[0][1] + 9], fill=(120, 95, 70))
            polys = []
            for pts, name in m.faces:
                n = norm(cross(vsub(pts[1], pts[0]), vsub(pts[2], pts[0])))
                nr = (n[0] * cy_ + n[2] * sy, n[1], -n[0] * sy + n[2] * cy_)
                if nr[2] > 0.05:
                    continue   # 裏向き(奥へ向く面)
                pr = [proj(p) for p in pts]
                depth = sum(z for _, z in pr) / len(pr)
                k = 0.55 + 0.45 * max(0.0, nr[0] * light[0] + nr[1] * light[1] - nr[2] * light[2])
                c = pal[name] if name == 'core' else tuple(int(v * k) for v in pal[name])
                polys.append((depth, [q for q, _ in pr], c))
            for _, q, c in sorted(polys, key=lambda t: -t[0]):
                d.polygon(q, fill=c)
            if row == 0:
                lo, hi = extent(m)
                d.text((cx - 60, 18), '%d 段  長さ %.2f' % (stage, hi - 1.15), fill=(230, 230, 235))
    img.save(out)
    print(out)


def main():
    for stage in (1, 2, 3):
        m = blade(stage)
        write_texture(stage)
        write_obj(stage, m)
        write_model(stage, m)
        g = Mesh()
        blade(stage, g)
        write_obj(stage, g, 'glow')
        write_model(stage, g, 'glow', extent(m))   # 刃と同じ置き方(刃の範囲で中心を出す)
        print('blade', stage, len(m.faces), 'faces', '%.2f..%.2f' % extent(m))


if __name__ == '__main__':
    if '--preview' in sys.argv:
        preview(os.path.join(ROOT, 'tools/preview/magi_blades.png'))
    else:
        main()
