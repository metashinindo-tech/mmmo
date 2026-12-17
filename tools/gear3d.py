"""武器と防具の立体の模型(依頼者の指示 2026-11-17: 武器と防具の 3D モデル。全部作る前に部位ごとに 1 つずつ見本)。

調べた事(要点。出典は docs/notes/p4-gear3d.md):
- 剣: 刃(切っ先・刃・樋 = 刃の真ん中の溝で軽く硬くする・リカッソ = 鍔の上の刃を付けない所)と柄(鍔 = クロスガード・握り・柄頭 = 釣り合いの錘)。
- 槍: 葉の形の穂先・翼(穂先の下の左右の突起。刺さり過ぎを止める。カロリング朝〜ヴァイキングの翼槍)・袋穂(柄に被せる筒)・石突。
- 短剣: 両刃の短い刃(根元が広く先へ細る・しのぎの稜と刃の面)、小さな鍔(先が刃の側へ反る)、握り、柄頭。
- 板金鎧: 兜(鉢・面頬の覗き穴・息抜きの穴・顎当て)・喉当て(ゴルゲット)・胸当て(中央の稜線)・草摺(フォールド)・肩当て(ポールドロン: 重ねた板)・肘当て(クーター)・腕当て(ヴァンブレイス)・腿当て(キュイス)・膝当て(ポレイン: 横の翼)・脛当て(グリーヴ)・鉄靴(サバトン: 重ねた板)。
- マイクラの立体のアイテム: 箱の組み合わせ(回転は 22.5 度刻み)、1 単位 = 1/16 ブロックに絵の 1 画素(バニラと同じ密度)。手に持つ時と持ち物欄の見え方は display で別に決める。
- マイクラの立体の防具: 頭・胴・腕・脚・靴の骨に箱を足す(GeckoLib の armorHead・armorBody・armorRightArm…)。体より 1 単位外に置く。
塗り(docs/notes/p4-art-manual.md と同じ決まり): 光は左上の手前。面ごとに段を平らに(上 = 5・前 = 4・左右 = 3/2・下 = 1)、
面の縁は光の側を 1 段明るく・影の側を 1 段暗く(板の厚み)、暗い段ほど彩度を上げて青紫へ・明るい段は黄へ色相をずらす。
ざらつく素材(木・革・布)は 3〜5 画素の斑、つやのある素材(鋼・金・宝石)は斑なしで光の点。
python3 tools/gear3d.py  → tools/preview/gear3d_<名前>.png(4 方向)と gear3d_sheet.png
"""
import colorsys
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
PREVIEW = os.path.join(HERE, 'preview')
OUT = os.path.join(PREVIEW, 'gear3d')

# ---- 素材(地の色・ざらつき・つや)
MATS = {
    'steel': ((150, 158, 172), 'metal'),
    'steel_dark': ((92, 98, 116), 'metal'),
    'iron_black': ((62, 62, 74), 'metal'),
    'gold': ((214, 168, 72), 'metal'),
    'bronze': ((176, 116, 62), 'metal'),
    'mail': ((128, 134, 148), 'mail'),
    'leather': ((120, 78, 46), 'leather'),
    'leather_dark': ((84, 54, 34), 'leather'),
    'leather_green': ((84, 92, 56), 'leather'),
    'wood': ((132, 92, 56), 'wood'),
    'wood_dark': ((86, 58, 38), 'wood'),
    'bone': ((222, 208, 176), 'bone'),
    'cloth_red': ((150, 40, 44), 'cloth'),
    'cloth_blue': ((52, 72, 128), 'cloth'),
    'fur': ((150, 126, 96), 'fur'),
    'crystal': ((156, 96, 230), 'gem'),
    'string': ((226, 216, 190), 'cloth'),
    'mannequin': ((120, 120, 128), 'flat'),
    'mannequin_skin': ((196, 160, 132), 'flat'),
}
# 9 段(0 = 一番暗い)。暗い段ほど彩度を上げて青紫へ、明るい段は黄へ寄せ、彩度を落とす(同じ色の中で陰影の色を変える)
L_MUL = [0.26, 0.38, 0.52, 0.68, 0.84, 1.0, 1.16, 1.34, 1.6]
S_MUL = [1.30, 1.34, 1.28, 1.16, 1.04, 0.94, 0.80, 0.62, 0.32]
H_SHIFT = [0.075, 0.06, 0.042, 0.024, 0.01, 0.0, -0.012, -0.026, -0.04]


def palette(rgb):
    h, l, s = colorsys.rgb_to_hls(*[c / 255 for c in rgb])
    sgn = 1 if h > 0.5 or h < 0.17 else -1
    out = []
    for k in range(9):
        hh = (h + H_SHIFT[k] * sgn) % 1.0
        ll = min(0.97, l * L_MUL[k])
        ss = min(1.0, s * S_MUL[k] + (0.06 if k < 3 else 0))
        out.append(tuple(int(round(c * 255)) for c in colorsys.hls_to_rgb(hh, ll, ss)))
    return out


def _hash(x, y, seed):
    h = (x * 374761393 + y * 668265263 + seed * 144665) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0


def vnoise(x, y, scale, seed):
    """なめらかな斑(格子の値を線でつなぐ)。0〜1。"""
    gx, gy = x / scale, y / scale
    ix, iy = int(math.floor(gx)), int(math.floor(gy))
    fx, fy = gx - ix, gy - iy
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a, b = _hash(ix, iy, seed), _hash(ix + 1, iy, seed)
    c, d = _hash(ix, iy + 1, seed), _hash(ix + 1, iy + 1, seed)
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


BAYER = ((0.0, 0.5), (0.75, 0.25))   # 段のあいだを 2×2 の網で混ぜる

# 面の段(光は左上の手前: 上が一番明るい)
FACE_STEP = {'up': 6.2, 'north': 5.2, 'west': 4.4, 'east': 3.8, 'south': 3.2, 'down': 2.0}


class Cube:
    def __init__(self, bone, origin, size, mat, rot=None, pivot=None, glow=False, pattern=None, step=0, dens=1, tag=None):
        self.bone, self.origin, self.size, self.mat = bone, origin, size, mat
        self.rot, self.pivot, self.glow, self.pattern, self.step = rot, pivot, glow, pattern, step
        self.dens, self.tag = dens, tag     # dens: 1 単位あたりの画素(gen_armor_hd)、tag: 'shoulder' = 外套の下で消す肩の飾り


class Gear:
    """1 つの模型: 骨(名前 → 位置・親)と箱。"""

    def __init__(self, name):
        self.name = name
        self.bones = {}
        self.cubes = []

    def bone(self, name, pivot=(0, 0, 0), parent=None):
        self.bones[name] = (pivot, parent)
        return name

    def box(self, bone, origin, size, mat, **kw):
        self.cubes.append(Cube(bone, origin, size, mat, **kw))


# ---- 絵(各面に 1 単位 = 1 画素の場所を取り、手順どおりに塗る)

FACES = ('north', 'south', 'east', 'west', 'up', 'down')
SIDES = ('north', 'south', 'east', 'west')


def face_dims(c, f):
    w, h, d = c.size
    return {'north': (w, h), 'south': (w, h), 'east': (d, h), 'west': (d, h), 'up': (w, d), 'down': (w, d)}[f]


def shade_value(kind, f, x, y, fw, fh, X, Y, seed):
    """面の中の明るさの増減(段の小数)。素材ごとの質感をここで出す。"""
    v = 0.0
    t = y / max(1, fh - 1)
    u = x / max(1, fw - 1)
    big = fw >= 3 and fh >= 3
    if f in SIDES and big:
        v += 0.9 - 1.8 * t                     # 上は光を受け、下は影へ(なめらかに)
        v += 0.35 - 0.7 * u                    # 左が明るい
    if f == 'up' and big:
        v += 0.5 - 1.0 * t
    if big and f in SIDES and y == fh - 1:
        v -= 0.8                               # 下の縁に溜まる影
    if kind == 'metal':
        v += (vnoise(X, Y, 3.0, seed) - 0.5) * (0.8 if big else 0.3)   # 槌目の凹凸(細い部品はほぼ無し)
        if f in SIDES and fw >= 4:
            sx = max(1, fw // 4)
            if x == sx:
                v += 2.2                       # 照り返しの筋
            elif abs(x - sx) == 1:
                v += 0.9
            if fw >= 6 and x == fw - 2:
                v += 0.8                       # 向こう側の弱い照り返し
        if big and (y == 0 or x == 0):
            v += 1.4                           # 角の摩耗(光る縁)
        if big and (y == fh - 1 or x == fw - 1):
            v -= 1.2
        if big and _hash(X, Y, seed + 99) > 0.95:
            v -= 1.0                           # 擦り傷
    elif kind == 'mail':
        # 鎖の輪: 2×2 の格子で輪の上が明るく、輪の間の穴が暗い
        ring = ((X + (Y // 2) % 2) % 2, Y % 2)
        v += {(0, 0): 1.6, (1, 0): 0.2, (0, 1): -0.4, (1, 1): -2.2}[ring]
    elif kind == 'leather':
        v += (vnoise(X, Y, 3.0, seed) - 0.5) * 1.8          # 革のむら
        if _hash(X // 2, Y, seed + 7) > 0.9:
            v -= 1.0                           # しわ
        if big and (y == 0 or x == 0):
            v += 0.8                           # 縁の擦れ
        if big and (y == fh - 1 or x == fw - 1):
            v -= 0.8
    elif kind == 'wood':
        g = vnoise(X * 0.35, Y * 2.2, 1.0, seed)               # 木目(縦に長い筋)
        v += (g - 0.5) * 2.4
        if _hash(X, Y // 3, seed + 3) > 0.88:
            v -= 1.0
    elif kind == 'cloth':
        v += (vnoise(X, Y, 2.0, seed) - 0.5) * 1.0
        if (X + Y) % 2 == 0:
            v += 0.3                           # 織り目
        if big and f in SIDES and x % 3 == 1:
            v -= 0.7                           # ひだ
    elif kind == 'bone':
        v += (vnoise(X, Y, 2.0, seed) - 0.5) * 1.2
        if _hash(X, Y, seed + 5) > 0.92:
            v -= 1.5
    elif kind == 'fur':
        v += (_hash(X, Y // 2, seed) - 0.5) * 3.0            # 毛の筋
    elif kind == 'gem':
        v += 1.6 - 3.2 * ((x + y) / max(1, fw + fh - 2))      # 斜めに光が抜ける
    return v


def paint_face(img, glow, x0, y0, fw, fh, c, f, seed):
    base, kind = MATS[c.mat]
    pal = palette(base)
    for y in range(fh):
        for x in range(fw):
            X, Y = x0 + x, y0 + y
            if kind == 'flat':
                s = 4 + (1 if f == 'up' else 0) - (1 if f in ('east', 'south') else 0)
                img.putpixel((X, Y), pal[s] + (255,))
                continue
            sf = FACE_STEP[f] + c.step + shade_value(kind, f, x, y, fw, fh, X, Y, seed)
            if c.pattern:
                d = c.pattern(f, x, y, fw, fh)
                if isinstance(d, tuple):
                    img.putpixel((X, Y), d + (255,))
                    continue
                if d is not None:
                    sf += d * 1.3
            s = int(math.floor(sf + BAYER[Y % 2][X % 2]))
            s = max(0, min(8, s))
            img.putpixel((X, Y), pal[s] + (255,))
            if c.glow:
                glow.putpixel((X, Y), pal[min(8, s + 1)] + (255,))
    # つやのある素材の光の点
    if kind in ('metal', 'gem') and f in ('north', 'up', 'west') and fw >= 3 and fh >= 3:
        img.putpixel((x0 + 1, y0 + 1), (250, 248, 238, 255))


def build(gear):
    # 面の大きさを揃えて並べる(棚に詰める)
    rects = []
    for i, c in enumerate(gear.cubes):
        for f in FACES:
            fw, fh = face_dims(c, f)
            rects.append((i, f, max(1, int(math.ceil(fw - 1e-6))), max(1, int(math.ceil(fh - 1e-6)))))
    W = 128
    x = y = row = 0
    place = {}
    for i, f, fw, fh in sorted(rects, key=lambda r: -r[3]):
        if x + fw > W:
            x, y, row = 0, y + row, 0
        place[(i, f)] = (x, y, fw, fh)
        x += fw
        row = max(row, fh)
    H = 1
    while H < y + row:
        H *= 2
    img = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    glow = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    for (i, f), (px, py, fw, fh) in place.items():
        paint_face(img, glow, px, py, fw, fh, gear.cubes[i], f, i * 7 + FACES.index(f))
    # geo
    bones = []
    for name, (pivot, parent) in gear.bones.items():
        b = {'name': name, 'pivot': list(pivot)}
        if parent:
            b['parent'] = parent
        cubes = []
        for i, c in enumerate(gear.cubes):
            if c.bone != name:
                continue
            uv = {}
            for f in FACES:
                px, py, fw, fh = place[(i, f)]
                u = {'uv': [px, py], 'uv_size': [fw, fh]}
                if f == 'down':
                    u = {'uv': [px, py + fh], 'uv_size': [fw, -fh]}
                uv[f] = u
            cube = {'origin': list(c.origin), 'size': list(c.size), 'uv': uv}
            if c.rot:
                cube['rotation'] = list(c.rot)
                cube['pivot'] = list(c.pivot or c.origin)
            cubes.append(cube)
        if cubes:
            b['cubes'] = cubes
        bones.append(b)
    geo = {'format_version': '1.12.0', 'minecraft:geometry': [{
        'description': {'identifier': 'geometry.' + gear.name, 'texture_width': W, 'texture_height': H}, 'bones': bones}]}
    return geo, img, glow


# ---- 模様(面ごとの段の差か色)

def fuller(f, x, y, w, h):
    """刃の樋: 前と後ろの面の真ん中の縦の筋(2 段暗い)。根元から 8 割まで。"""
    if f in ('north', 'south') and w >= 3 and x == w // 2 and y >= h * 0.15:
        return -2
    return None


def wrap(f, x, y, w, h):
    """握りの革巻き: 斜めの筋。"""
    if f in ('north', 'south', 'east', 'west') and (x + y) % 3 == 0:
        return -1
    return None


def bands(f, x, y, w, h):
    """木の柄の節: 3 画素ごとの暗い横の線。"""
    if f in ('north', 'south', 'east', 'west') and y % 4 == 3:
        return -1
    return None


def ridge(f, x, y, w, h):
    """穂先・胸当ての中央の稜線(明るい)。"""
    if f in ('north', 'south') and w >= 3 and x == w // 2:
        return 1
    return None


def visor(f, x, y, w, h):
    """兜の面頬: 覗き穴(暗い横の溝)と息抜きの穴(右側の点)。"""
    if f != 'north':
        return None
    if y == 1 and 1 <= x <= w - 2:
        return (24, 22, 30)
    if y >= 3 and x >= w - 3 and x < w - 1 and (x + y) % 2 == 0:
        return (34, 32, 40)
    return None


def trim(f, x, y, w, h):
    """金の縁の帯がある鉢(下から 2 行目に金の点の鋲)。"""
    if f in ('north', 'south', 'east', 'west') and y == h - 2 and x % 3 == 1:
        return (232, 196, 110)
    return None


def lames(f, x, y, w, h):
    """重ねた板: 2 画素ごとに暗い継ぎ目。"""
    if f in ('north', 'south', 'east', 'west') and y % 2 == 1:
        return -2
    return None


def rivets(f, x, y, w, h):
    if f in ('north', 'east', 'west') and y == 1 and (x == 1 or x == w - 2):
        return (230, 220, 190)
    return None


# ---- 見本(部位ごとに 1 つ)

def blade(g, b, y0, segs, fuller_core=False, mat='steel'):
    """刃: 真ん中の芯(厚い)と、左右の刃の面(薄い板を 22.5 度傾けて、前後とも外へ向かって薄くなる)。
    segs = [(刃の幅, 長さ)…] を根元から先へ。断面はひし形に近い(面が光を受けて明暗が分かれる)。"""
    y = y0
    for seg in segs:
        w, h = seg[0], seg[1]
        dx = seg[2] if len(seg) > 2 else 0       # 反り(先へ行くほど横へずらす)
        g.box(b, (dx - 0.5, y, -0.5), (1, h, 1), mat, pattern=fuller if fuller_core else ridge, step=1 if not fuller_core else -1)   # 芯(しのぎ。剣は樋の溝で暗い)
        e = (w - 1) / 2
        if e > 0.05:
            for side in (-1, 1):
                x_in = dx + 0.5 * side
                ox = x_in if side > 0 else x_in - e
                for face, z0 in ((-1, -0.3), (1, 0.0)):
                    ang = 22.5 * side * face
                    # 光は左から: 左の面は明るく、右の面は暗く(真ん中のしのぎで明暗が割れる)
                    g.box(b, (ox, y, z0), (e, h, 0.3), mat, rot=(0, ang, 0), pivot=(x_in, y, 0), pattern=edge,
                          step=1 if side < 0 else -2)
        y += h
    return y


def edge(f, x, y, w, h):
    """刃の面: 外の端の 1 画素は研いだ刃(明るい)。"""
    if f in ('north', 'south') and w >= 2 and (x == 0 or x == w - 1):
        return 2
    return None


def sword():
    g = Gear('sword')
    b = g.bone('item', (0, 0, 0))
    g.box(b, (-1.25, 0, -1.25), (2.5, 2.5, 2.5), 'gold')                      # 柄頭
    g.box(b, (-0.75, 2.5, -0.75), (1.5, 6, 1.5), 'leather', pattern=wrap)        # 握り
    g.box(b, (-4.5, 8.5, -1), (9, 1.5, 2), 'gold', pattern=rivets)               # 鍔
    g.box(b, (-1.25, 8, -1.25), (2.5, 2.5, 2.5), 'gold')                         # 鍔の真ん中の塊
    g.box(b, (-1, 10.5, -0.5), (2, 2, 1), 'steel')                               # リカッソ
    blade(g, b, 12.5, ((3, 14), (2.5, 2), (2, 1.5), (1, 1.5)), fuller_core=True)   # 刃と切っ先
    return g


def spear():
    g = Gear('spear')
    b = g.bone('item', (0, 0, 0))
    g.box(b, (-1, 0, -1), (2, 2, 2), 'steel_dark')                               # 石突
    g.box(b, (-0.75, 2, -0.75), (1.5, 34, 1.5), 'wood', pattern=bands)           # 柄
    g.box(b, (-0.75, 16, -0.75), (1.5, 4, 1.5), 'leather', pattern=wrap, step=0)  # 握りの革
    g.box(b, (-1, 36, -1), (2, 4, 2), 'steel_dark', pattern=rivets)              # 袋穂
    g.box(b, (-2.5, 39, -0.5), (5, 1, 1), 'steel')                               # 翼
    for k, (w, y0, h) in enumerate(((2, 40, 1), (3, 41, 2), (4, 43, 3), (3, 46, 2), (2, 48, 2), (1, 50, 2))):
        g.box(b, (-w / 2, y0, -0.5), (w, h, 1), 'steel', pattern=ridge)          # 葉の形の穂先
    return g


def dagger():
    g = Gear('dagger')
    b = g.bone('item', (0, 0, 0))
    g.box(b, (-1, 0, -1), (2, 1.5, 2), 'steel_dark')                             # 柄頭
    g.box(b, (-0.75, 0.5, -0.75), (1.5, 0.5, 1.5), 'steel_dark')
    g.box(b, (-0.65, 1.5, -0.65), (1.3, 3.5, 1.3), 'leather_dark', pattern=wrap)  # 握り
    g.box(b, (-2, 5, -0.75), (4, 1, 1.5), 'steel_dark', pattern=rivets)          # 鍔
    for side in (-1, 1):
        g.box(b, (side * 2.5 - 0.5, 5.5, -0.5), (1, 1, 1), 'steel_dark')         # 鍔の先(刃の側へ反る)
    blade(g, b, 6, ((2.5, 5), (2, 2), (1.5, 1.5), (1, 1)))                       # 刃(根元は広く、先へ細る)
    return g


def staff():
    g = Gear('staff')
    b = g.bone('item', (0, 0, 0))
    g.box(b, (-1, 0, -1), (2, 2, 2), 'gold')                                     # 石突
    g.box(b, (-0.75, 2, -0.75), (1.5, 26, 1.5), 'wood_dark', pattern=bands)      # 柄
    g.box(b, (-1, 13, -1), (2, 3, 2), 'gold')                                    # 握りの上の環
    g.box(b, (-1.25, 28, -1.25), (2.5, 2, 2.5), 'gold', pattern=rivets)          # 頭の台
    for k, (dx, dz, ry) in enumerate(((-1, 0, 0), (1, 0, 0), (0, -1, 0), (0, 1, 0))):
        # 4 本の爪(外へ 22.5 度開く)
        rot = (0, 0, 22.5 * dx) if dx else (-22.5 * dz, 0, 0)
        g.box(b, (dx * 1.25 - 0.4, 30, dz * 1.25 - 0.4), (0.8, 5, 0.8), 'gold', rot=rot, pivot=(dx * 1.25, 30, dz * 1.25))
    g.box(b, (-1.25, 31, -1.25), (2.5, 4, 2.5), 'crystal', rot=(0, 45, 0), pivot=(0, 33, 0), glow=True)   # 結晶
    g.box(b, (-0.75, 35, -0.75), (1.5, 1.5, 1.5), 'crystal', rot=(0, 45, 0), pivot=(0, 35.75, 0), glow=True)
    return g


def bow():
    g = Gear('bow')
    b = g.bone('item', (0, 0, 0))
    g.box(b, (-1, -2.5, -1), (2, 5, 2), 'leather', pattern=wrap)                # 握り
    # 弓の腕: 階段状に後ろ(+x)へ反る板(回転を使わず画素の段で曲げる)
    steps = ((0, 2.5, 3), (0.5, 5.5, 3), (1, 8.5, 3), (1.75, 11.5, 2), (2.5, 13.5, 2), (3.25, 15.5, 1.5))
    for sgn in (1, -1):
        for k, (x, y0, h) in enumerate(steps):
            oy = y0 if sgn > 0 else -y0 - h
            g.box(b, (x - 0.75, oy, -0.6), (1.5, h, 1.2), 'wood' if k % 2 == 0 else 'wood_dark')
        tip = 17 if sgn > 0 else -18
        g.box(b, (3.25 - 0.5, tip, -0.5), (1.25, 1, 1), 'gold')                # 弭
    g.box(b, (3.9, -17, -0.1), (0.2, 34, 0.2), 'string')                       # 弦
    return g


# ---- 2 つ目の見本(依頼者の指示 2026-11-17: 別の例も)

def studs(f, x, y, w, h):
    """ブリガンダイン: 布の下の板を留める鋲の格子(金の点)。"""
    if f in ('north', 'south', 'east', 'west') and x % 2 == 1 and y % 3 == 1:
        return (226, 188, 104)
    return None


def sword2():
    """ファルシオン: 先へ行くほど幅が広がる片手の幅広の刃。輪の柄頭・赤い布巻き・下へ曲がる青銅の鍔。"""
    g = Gear('sword2')
    b = g.bone('item', (0, 0, 0))
    g.box(b, (-1.5, 0, -0.5), (3, 0.75, 1), 'bronze')                          # 輪の柄頭(下)
    g.box(b, (-1.5, 0, -0.5), (0.75, 3, 1), 'bronze')
    g.box(b, (0.75, 0, -0.5), (0.75, 3, 1), 'bronze')
    g.box(b, (-0.75, 2.5, -0.75), (1.5, 6, 1.5), 'cloth_red', pattern=wrap)      # 握り(布巻き)
    g.box(b, (-1, 8.5, -1), (2, 1.5, 2), 'bronze')                               # 鍔の真ん中
    for side in (-1, 1):
        g.box(b, (side * 2 - 1, 8.75, -0.6), (2, 1, 1.2), 'bronze')              # 鍔の腕
        g.box(b, (side * 3.25 - 0.4, 7.5, -0.5), (0.8, 2, 1), 'bronze')          # 下へ曲がる先
    blade(g, b, 10, ((3, 4), (3.5, 4), (4, 4), (4.5, 2, 0.25), (4, 1.5, 0.5), (3, 1.5, 0.75), (1.5, 1, 1)), mat='steel_dark')
    return g


def spear2():
    """パルチザン: 長い三角の穂先と、根元の左右に上へ反る翼。房飾りと青銅の帯。"""
    g = Gear('spear2')
    b = g.bone('item', (0, 0, 0))
    g.box(b, (-0.9, 0, -0.9), (1.8, 3, 1.8), 'bronze')                           # 石突
    g.box(b, (-0.75, 3, -0.75), (1.5, 33, 1.5), 'wood_dark', pattern=bands)      # 柄
    for y in (12, 22):
        g.box(b, (-0.9, y, -0.9), (1.8, 1, 1.8), 'bronze')                       # 帯
    g.box(b, (-1, 36, -1), (2, 3, 2), 'bronze', pattern=rivets)                  # 袋穂
    g.box(b, (-1.25, 34, -1.25), (2.5, 2, 2.5), 'cloth_red')                     # 房飾り
    g.box(b, (-1, 31.5, -1), (2, 2.5, 2), 'cloth_red')
    g.box(b, (-3.5, 39, -0.5), (7, 1, 1), 'steel_dark')                          # 翼の根元
    for side in (-1, 1):
        g.box(b, (side * 3.5 - 0.5, 39.5, -0.5), (1, 2.5, 1), 'steel_dark')      # 上へ反る翼
        g.box(b, (side * 4 - 0.4, 41.5, -0.4), (0.8, 1, 0.8), 'steel')
    blade(g, b, 40, ((3, 3), (2.5, 4), (2, 4), (1.5, 2), (1, 1.5)))
    return g


def dagger2():
    """狩りの短刀: 先が上へ反る片刃。骨の握り・青銅の小さな鍔と柄頭。"""
    g = Gear('dagger2')
    b = g.bone('item', (0, 0, 0))
    g.box(b, (-0.9, 0, -0.9), (1.8, 1, 1.8), 'bronze')                           # 柄頭
    g.box(b, (-0.7, 1, -0.7), (1.4, 4, 1.4), 'bone')                             # 骨の握り
    g.box(b, (-0.8, 2.5, -0.8), (1.6, 0.5, 1.6), 'leather_dark')                 # 握りの革の帯
    g.box(b, (-1.5, 5, -0.8), (3, 0.75, 1.6), 'bronze')                          # 鍔
    blade(g, b, 5.75, ((2, 3), (2.5, 2, 0.25), (2.5, 1.5, 0.5), (2, 1.5, 0.85), (1, 1, 1.25)))
    return g


def bow2():
    """反曲弓: 腕の先が外へ反り返る。先は骨、握りは緑の革、腕に青い布の巻き。"""
    g = Gear('bow2')
    b = g.bone('item', (0, 0, 0))
    g.box(b, (-1, -2.5, -1), (2, 5, 2), 'leather_green', pattern=wrap)
    steps = ((0, 2.5, 3, 'wood_dark'), (0.6, 5.5, 3, 'wood_dark'), (1.3, 8.5, 2.5, 'wood_dark'), (1.9, 11, 2, 'wood_dark'),
             (2.2, 13, 1.5, 'bone'), (1.7, 14.5, 1.25, 'bone'), (1.0, 15.75, 1, 'bone'))
    for sgn in (1, -1):
        for x, y0, h, m in steps:
            oy = y0 if sgn > 0 else -y0 - h
            g.box(b, (x - 0.7, oy, -0.6), (1.4, h, 1.2), m)
        g.box(b, (0.55, 4 if sgn > 0 else -5, -0.75), (1.4, 1, 1.5), 'cloth_blue')   # 腕の布の巻き
    g.box(b, (2.6, -14.5, -0.1), (0.2, 29, 0.2), 'string')                       # 弦
    return g


def helmet2(g):
    """ケトルハット: 広いつばの鉢と、首まで覆う鎖の頭巾(顔は開く)。"""
    h = 'armorHead'
    g.box(h, (-4.6, 22, -4.6), (1, 7, 9.2), 'mail')                              # 鎖の頭巾(横)
    g.box(h, (3.6, 22, -4.6), (1, 7, 9.2), 'mail')
    g.box(h, (-4.6, 22, 3.6), (9.2, 7, 1), 'mail')                               # 後ろ
    g.box(h, (-4.6, 22, -4.6), (9.2, 2.5, 1), 'mail')                            # 顎の下
    g.box(h, (-4.6, 29, -4.6), (9.2, 0.5, 9.2), 'mail')
    g.box(h, (-4.5, 29.5, -4.5), (9, 4, 9), 'steel')                             # 鉢
    g.box(h, (-3.5, 33.5, -3.5), (7, 1, 7), 'steel')
    g.box(h, (-0.5, 34.5, -3), (1, 0.5, 6), 'steel_dark')                        # 稜
    g.box(h, (-7, 29, -7), (14, 1, 14), 'steel_dark', pattern=rivets)            # つば
    g.box(h, (-4.75, 30, -4.75), (9.5, 1, 9.5), 'leather_dark')                  # 鉢の革の帯


def chest2(g):
    """ブリガンダイン: 青い布の下に板を鋲で留めた胴・鎖の袖と裾・毛皮の襟・小さな肩当て。"""
    b = 'armorBody'
    g.box(b, (-4.8, 9, -2.7), (9.6, 4, 5.4), 'mail')                             # 鎖の裾
    g.box(b, (-4.6, 12.5, -2.6), (9.2, 11, 5.2), 'cloth_blue', pattern=studs)    # 胴
    g.box(b, (-4.8, 12.5, -2.8), (9.6, 1.5, 5.6), 'leather_dark')                # 帯
    g.box(b, (-0.75, 12.25, -3), (1.5, 2, 0.4), 'bronze')                        # 留め金
    g.box(b, (-5, 22.5, -3.2), (10, 2, 6.4), 'fur')                              # 毛皮の襟
    for bone, x0 in (('armorRightArm', -8.4), ('armorLeftArm', 3.6)):
        g.box(bone, (x0, 15, -2.4), (4.8, 8, 4.8), 'mail')                       # 鎖の袖
        g.box(bone, (x0 - 0.3, 21, -2.7), (5.4, 2.5, 5.4), 'steel_dark', pattern=rivets)   # 小さな肩当て
        g.box(bone, (x0 - 0.1, 12, -2.5), (5, 3, 5), 'leather', pattern=studs)    # 革の腕当て


def legs2(g):
    """鎖の脚と、鋲の革の腿当て・鋼の膝当て。"""
    g.box('armorBody', (-4.8, 11, -2.7), (9.6, 1.5, 5.4), 'leather_dark')
    for bone, x0 in (('armorRightLeg', -4.3), ('armorLeftLeg', -0.5)):
        g.box(bone, (x0, 3, -2.4), (4.8, 9, 4.8), 'mail')                        # 鎖
        g.box(bone, (x0 - 0.1, 6.5, -2.9), (5, 5, 1), 'leather', pattern=studs)   # 腿当て
        g.box(bone, (x0 - 0.1, 8, -2.6), (5, 1, 5.2), 'leather_dark')            # 革紐
        g.box(bone, (x0 + 0.4, 4, -3.4), (4, 2.5, 1.2), 'steel', pattern=rivets)  # 膝当て


def boots2(g):
    """革の長靴: 毛皮の折り返し・つま先の鋼。"""
    for bone, x0 in (('armorRightBoot', -4.4), ('armorLeftBoot', -0.6)):
        g.box(bone, (x0, 0.5, -2.6), (5.2, 5.5, 5.2), 'leather')                # 長靴
        g.box(bone, (x0 - 0.3, 5.5, -2.9), (5.8, 1.5, 5.8), 'fur')               # 毛皮の折り返し
        g.box(bone, (x0 + 0.2, 0.5, -3.8), (4.8, 2, 1.3), 'leather')             # つま先
        g.box(bone, (x0 + 0.6, 0.5, -4.2), (4, 1.5, 0.5), 'steel')               # つま先の鋼
        g.box(bone, (x0 - 0.1, 0, -4.2), (5.4, 0.5, 6.7), 'leather_dark')        # 靴底
        g.box(bone, (x0 - 0.1, 3, -2.7), (5.4, 0.75, 5.4), 'leather_dark')       # 足首の革紐


# ---- 防具(マイクラの人の形に着せる。骨は GeckoLib の防具の名前)

def mannequin(g):
    g.bone('armorHead', (0, 24, 0))
    g.bone('armorBody', (0, 24, 0))
    g.bone('armorRightArm', (-5, 22, 0))
    g.bone('armorLeftArm', (5, 22, 0))
    g.bone('armorRightLeg', (-1.9, 12, 0))
    g.bone('armorLeftLeg', (1.9, 12, 0))
    g.bone('armorRightBoot', (-1.9, 12, 0), 'armorRightLeg')
    g.bone('armorLeftBoot', (1.9, 12, 0), 'armorLeftLeg')
    g.box('armorHead', (-4, 24, -4), (8, 8, 8), 'mannequin_skin')
    g.box('armorBody', (-4, 12, -2), (8, 12, 4), 'mannequin')
    g.box('armorRightArm', (-8, 12, -2), (4, 12, 4), 'mannequin')
    g.box('armorLeftArm', (4, 12, -2), (4, 12, 4), 'mannequin')
    g.box('armorRightLeg', (-3.9, 0, -2), (4, 12, 4), 'mannequin')
    g.box('armorLeftLeg', (-0.1, 0, -2), (4, 12, 4), 'mannequin')


def helmet(g):
    h = 'armorHead'
    g.box(h, (-5, 25, -5), (10, 8, 10), 'steel', pattern=trim)                   # 鉢
    g.box(h, (-4, 33, -4), (8, 1, 8), 'steel')                                   # 鉢の頂
    g.box(h, (-0.5, 33.5, -4.5), (1, 1.5, 9), 'steel_dark')                      # 稜(とさか)
    g.box(h, (-4.5, 26.5, -6), (9, 5, 1), 'steel', pattern=visor)                # 面頬
    g.box(h, (-2, 27, -7), (4, 3, 1), 'steel')                                   # 面頬の嘴
    g.box(h, (-5.5, 23, -5.5), (11, 2, 11), 'steel_dark', pattern=rivets)        # 顎当て・喉当て
    g.box(h, (-1, 34, 1), (2, 3, 2), 'cloth_red')                                # 羽飾りの付け根
    g.box(h, (-1, 35, 3), (2, 2, 3), 'cloth_red')                                # 羽飾り
    g.box(h, (-5.25, 31, -5.25), (10.5, 1, 10.5), 'gold')                        # 額の金の帯
    g.box(h, (-5.5, 27, -1), (1, 2, 2), 'gold')                                  # 面頬の留め(横)
    g.box(h, (4.5, 27, -1), (1, 2, 2), 'gold')


def chest(g):
    b = 'armorBody'
    g.box(b, (-5, 13, -3), (10, 11, 6), 'steel')                                 # 胴(前後の板)
    g.box(b, (-4, 15, -4), (8, 8, 1), 'steel', pattern=ridge)                    # 胸当ての膨らみ
    g.box(b, (-4.5, 23, -3.5), (9, 2, 7), 'steel_dark', pattern=rivets)          # 喉当て
    g.box(b, (-5.5, 11, -3.5), (11, 3, 7), 'steel_dark', pattern=lames)          # 草摺
    g.box(b, (-5.25, 13.5, -3.25), (10.5, 1, 6.5), 'leather_dark')               # 帯
    g.box(b, (-1, 13.25, -3.6), (2, 1.5, 0.5), 'gold')                           # 帯の留め金
    g.box(b, (-2, 6, -3.9), (4, 7.5, 0.5), 'cloth_red')                          # 前垂れ(赤い布)
    g.box(b, (-2, 6, 3.4), (4, 7.5, 0.5), 'cloth_red')                           # 後ろの垂れ
    g.box(b, (-4.75, 22.5, -3.75), (9.5, 0.5, 7.5), 'gold')                      # 喉当ての縁の金
    for bone, x0, sgn in (('armorRightArm', -9.5, -1), ('armorLeftArm', 3.5, 1)):
        g.box(bone, (x0, 20, -3), (6, 5, 6), 'steel', pattern=trim)              # 肩当て(丸い鉢)
        g.box(bone, (x0 + (0 if sgn < 0 else 0), 18, -2.8), (6, 2, 5.6), 'steel_dark', pattern=lames)   # 肩当ての重ね板
        g.box(bone, (x0 - 0.1, 24.6, -3.1), (6.2, 0.5, 6.2), 'gold')             # 肩当ての縁の金
        g.box(bone, (x0 + 0.25, 17, -2.75), (5.5, 1, 5.5), 'leather_dark')       # 上腕の革紐
        g.box(bone, (x0 + 0.5, 15, -2.5), (5, 2, 5), 'steel')                    # 肘当て
        g.box(bone, (x0 + (0 if sgn < 0 else 4.5), 15.5, -1), (1, 1, 2), 'gold')  # 肘当ての丸い板(外側)
        g.box(bone, (x0 + 0.5, 12, -2.5), (5, 3, 5), 'steel_dark', pattern=rivets)   # 腕当て


def legs(g):
    g.box('armorBody', (-5, 11, -3), (10, 2, 6), 'leather_dark')                 # 腰の帯
    for bone, x0 in (('armorRightLeg', -4.4), ('armorLeftLeg', -0.6)):
        g.box(bone, (x0, 7, -3.2), (5, 5, 1), 'steel_dark', pattern=lames)       # 草摺の垂れ(腿の前)
        g.box(bone, (x0, 5, -2.5), (5, 7, 5), 'steel')                           # 腿当て
        g.box(bone, (x0 - 0.2, 8.5, -2.7), (5.4, 1, 5.4), 'leather_dark')        # 腿の革紐
        g.box(bone, (x0 + 2, 8.6, -2.9), (1, 0.8, 0.4), 'gold')                  # 革紐の留め金
        g.box(bone, (x0 - 0.2, 3.5, -3.3), (5.4, 2.5, 1.5), 'steel', pattern=rivets)   # 膝当て
        g.box(bone, (x0 + (-0.6 if x0 < -1 else 4.8), 3.5, -2.5), (0.8, 2.5, 2.5), 'steel_dark')   # 膝当ての横の翼


def boots(g):
    for bone, x0 in (('armorRightBoot', -4.4), ('armorLeftBoot', -0.6)):
        g.box(bone, (x0, 1.5, -2.5), (5, 4.5, 5), 'steel', pattern=rivets)      # 脛当て
        g.box(bone, (x0, 0, -3.8), (5, 2, 6.3), 'steel_dark', pattern=lames)    # 鉄靴(重ねた板)
        g.box(bone, (x0 + 0.5, 0, -4.8), (4, 1.5, 1), 'steel')                   # つま先
        g.box(bone, (x0 - 0.1, 5.5, -2.6), (5.2, 0.5, 5.2), 'gold')              # 脛当ての縁の金
        g.box(bone, (x0 - 0.2, 2, -2.7), (5.4, 1, 5.4), 'leather_dark')          # 足首の革紐


def armor_piece(name, fn):
    g = Gear(name)
    mannequin(g)
    fn(g)
    return g


EXAMPLES = [
    ('sword', sword), ('spear', spear), ('dagger', dagger), ('bow', bow),
    ('helmet', lambda: armor_piece('helmet', helmet)), ('chestplate', lambda: armor_piece('chestplate', chest)),
    ('leggings', lambda: armor_piece('leggings', legs)), ('boots', lambda: armor_piece('boots', boots)),
    ('sword2', sword2), ('spear2', spear2), ('dagger2', dagger2), ('bow2', bow2),
    ('helmet2', lambda: armor_piece('helmet2', helmet2)), ('chestplate2', lambda: armor_piece('chestplate2', chest2)),
    ('leggings2', lambda: armor_piece('leggings2', legs2)), ('boots2', lambda: armor_piece('boots2', boots2)),
]
TITLES = {'sword': '剣(ロングソード)', 'spear': '槍(翼槍)', 'dagger': '短剣(両刃)', 'bow': '弓(反り弓)',
          'helmet': '兜(面頬つき)', 'chestplate': '胴(胸当て・肩当て・肘当て)', 'leggings': '脚(腿当て・膝当て)', 'boots': '靴(脛当て・鉄靴)'}


def main():
    from geoshot import shot
    os.makedirs(OUT, exist_ok=True)
    only = sys.argv[1:]
    cells = []
    for name, fn in EXAMPLES:
        if only and name not in only:
            continue
        g = fn()
        geo, img, glow = build(g)
        gp, tp, glp = (os.path.join(OUT, name + ext) for ext in ('.geo.json', '.png', '_glow.png'))
        json.dump(geo, open(gp, 'w'), indent=1)
        img.save(tp)
        has_glow = glow.getbbox() is not None
        if has_glow:
            glow.save(glp)
        views = []
        for yaw, pitch in ((180, 10), (225, 20), (270, 10), (0, 10)):
            p = os.path.join(OUT, '_v.png')
            shot(gp, tp, p, yaw=yaw, pitch=pitch, size=360, glow_path=glp if has_glow else None, bg=(58, 60, 66))
            views.append(Image.open(p).convert('RGB'))
            os.remove(p)
        row = Image.new('RGB', (360 * 4, 360), (58, 60, 66))
        for i, v in enumerate(views):
            row.paste(v, (360 * i, 0))
        row.save(os.path.join(PREVIEW, 'gear3d_%s.png' % name))
        cells.append((name, row))
        print(name, 'cubes', len(g.cubes), 'tex', img.size)
    if not only:
        d = dict(cells)
        firsts = [n for n, _ in cells if not n.endswith('2')]
        sheet = Image.new('RGB', (1440, 360 * len(firsts)), (40, 40, 44))
        for i, n in enumerate(firsts):
            sheet.paste(d[n].crop((0, 0, 720, 360)), (0, 360 * i))
            if n + '2' in d:
                sheet.paste(d[n + '2'].crop((0, 0, 720, 360)), (720, 360 * i))
        ImageDraw.Draw(sheet).line((720, 0, 720, sheet.height), fill=(90, 90, 96), width=2)
        sheet.save(os.path.join(PREVIEW, 'gear3d_sheet.png'))


if __name__ == '__main__':
    main()
