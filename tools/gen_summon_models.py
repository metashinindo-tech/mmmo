"""召喚型デザリアの「結晶」と「盾」の立体の模型(NeoForge の OBJ)と絵。python3 tools/gen_summon_models.py
(依頼者の指示 2026-11-14: 結晶は内容に沿った 3D の水晶、盾はオリジナルの 3D の聖遺物の盾。資料を調べて精巧に)

調べた事(形と名前は写さず、仕組みだけを借りる):
- 水晶(石英)の晶癖: 六角の柱の先が六つの面の錐で終わる。柱の面どうしは必ず 60 度で交わる(ステノの面角一定の法則)。
  先の面は正と負の二つの菱面体の組で、大きさが揃うと六角錐に見え、片方が勝つと大きい面 3・小さい面 3 が交互になる。
  柱の面には横の条線(しま)が入る。何にも付かずに育つと両端が尖る(両錐。浮かぶ結晶はこれ)。笏(しゃく)状の物もある。
  → 両端の尖った六角柱。先は大小交互の面。柱の面に横の条線。中に光る芯、周りに小さな欠片 3 つ(弾の元)。
- 聖遺物の器(12 世紀のマース・ケルンの金工): 金鍍金の銅の枠に、彫り込んだ溝へ色ガラスを焼き付けたシャンルヴェ七宝、
  細い金線の区切り(クロワゾネ)、四弁花を菱形で囲んだ文様の板を、色石の縁取りで並べる。十字の形の聖遺物入れが多い。
- 騎士の盾(ヒーター): 13 世紀に、上の丸いカイトの盾から上が平らで短い三角の形になった。表は横にゆるく反る(受け流し)。
  寸法の例は 73×46 cm ほど(縦:横 ≒ 1.6)。芯は木の合板、表は革、縁は鉄か革で補強。裏に腕を通す革帯(エナーム)。
  → ヒーターの形・横の反り・縦横比 1.6。表は金の縁と十字の帯(四弁花の菱形と色石)、四つの区画は青と緑の七宝に金の唐草、
    十字の交わりに水晶の窓の聖遺物入れ(光る)、縁に色石。裏は木と革帯。
ファンタジーの足し: 盾の後ろに光の輪(後光)、水晶の窓と色石が光る。結晶の芯が光り、願いの色に染まる。

座標: y = 上、z = 表(敵の側)。長さの単位はブロック。模型の真ん中が原点。
出力:
  assets/mmmo/models/summon/<名前>.obj・<名前>.mtl・<名前>.json   名前 = crystal・crystal_core・shield・shield_glow
  assets/mmmo/textures/item/summon_crystal.png・summon_shield.png
  tools/preview/summon_models.png
"""
import json
import math
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)
from shapely.geometry import Polygon, box as sbox

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
PREVIEW = os.path.join(ROOT, 'tools/preview')


class Mesh:
    """三角と四角の面(点ごとに UV)。"""

    def __init__(self, name, tex):
        self.name, self.tex = name, tex
        self.v, self.vt, self.vn, self.f = [], [], [], []

    def face(self, pts, uvs, normal=None, center=None):
        pts = [np.asarray(p, float) for p in pts]
        n = np.cross(pts[1] - pts[0], pts[2] - pts[0])
        if np.linalg.norm(n) < 1e-12 and len(pts) > 3:
            n = np.cross(pts[2] - pts[0], pts[3] - pts[0])
        if normal is not None:
            if np.dot(n, normal) < 0:
                pts, uvs = pts[::-1], uvs[::-1]
                n = -n
        elif center is not None and np.dot(n, np.mean(pts, axis=0) - center) < 0:
            pts, uvs = pts[::-1], uvs[::-1]
            n = -n
        ln = np.linalg.norm(n)
        n = n / ln if ln > 1e-12 else np.array([0, 1.0, 0])
        vi, ti = len(self.v), len(self.vt)
        self.v.extend(pts)
        self.vt.extend(uvs)
        self.vn.append(n)
        # OBJ の読み手は四角までなので、多角形は扇に分ける
        idx = list(range(len(pts)))
        if len(idx) <= 4:
            self.f.append(([vi + i for i in idx], [ti + i for i in idx], len(self.vn) - 1))
        else:
            for k in range(1, len(idx) - 1):
                self.f.append(([vi, vi + k, vi + k + 1], [ti, ti + k, ti + k + 1], len(self.vn) - 1))

    def write(self):
        folder = os.path.join(ASSETS, 'models/summon')
        os.makedirs(folder, exist_ok=True)
        with open(os.path.join(folder, self.name + '.mtl'), 'w') as m:
            m.write('# tools/gen_summon_models.py が書く\nnewmtl %s\nKd 1.0 1.0 1.0\nmap_Kd #tex\n' % self.name)
        with open(os.path.join(folder, self.name + '.obj'), 'w') as out:
            out.write('# tools/gen_summon_models.py が書く。手で直さない\nmtllib %s.mtl\no %s\nusemtl %s\n' % (self.name, self.name, self.name))
            for p in self.v:
                out.write('v %.5f %.5f %.5f\n' % tuple(p))
            for u, v in self.vt:
                out.write('vt %.5f %.5f\n' % (u, v))
            for n in self.vn:
                out.write('vn %.4f %.4f %.4f\n' % tuple(n))
            for vs, ts, ni in self.f:
                out.write('f ' + ' '.join('%d/%d/%d' % (a + 1, b + 1, ni + 1) for a, b in zip(vs, ts)) + '\n')
        __import__('slim_obj').slim_file(os.path.join(folder, self.name + '.obj'))   # 重なった点と UV を 1 つに(入っている物と同じ形。2026-12-09: 生成元のずれ)
        with open(os.path.join(folder, self.name + '.json'), 'w') as j:
            json.dump({'loader': 'neoforge:obj', 'model': 'mmmo:models/summon/%s.obj' % self.name, 'flip_v': True,
                       'automatic_culling': False, 'shade_quads': True,
                       'textures': {'tex': 'mmmo:item/' + self.tex, 'particle': 'mmmo:item/' + self.tex}}, j, indent=2)


# ---------------------------------------------------------------- 結晶

CRYS_TEX = 64


def crystal_texture():
    """白〜灰の濃淡(色は描く時に願いの色を掛ける)。左半分 = 柱の面(横の条線・縁の光)、右半分 = 先の面(先へ明るく)。"""
    n = CRYS_TEX
    a = np.zeros((n, n), float)
    y = np.arange(n)[:, None] / (n - 1)
    x = np.arange(n // 2)[None, :] / (n // 2 - 1)
    prism = 0.55 + 0.25 * np.cos((x - 0.5) * math.pi) + 0.1 * (y < 0.5)
    stri = (np.sin(y * math.pi * 26) > 0.85) * 0.18  # 横の条線
    edge = np.exp(-((x - 0.0) / 0.06) ** 2) * 0.35 + np.exp(-((x - 1.0) / 0.06) ** 2) * 0.35
    a[:, :n // 2] = np.clip(prism + stri + edge, 0, 1)
    tip = 0.6 + 0.4 * (1 - y)
    a[:, n // 2:] = np.clip(tip + 0.0 * x, 0, 1)
    px = np.zeros((n, n, 4), np.uint8)
    px[..., :3] = (a * 255).astype(np.uint8)[..., None]
    px[..., 3] = 255
    Image.fromarray(px, 'RGBA').save(os.path.join(ASSETS, 'textures/item/summon_crystal.png'))


def bipyramid(m, center, axis_len, r, top, bottom, tilt=(0.0, 0.0), twist=0.0, alt=0.25):
    """両錐の六角柱。alt = 先の面の大小交互の強さ(0 = 揃う)。"""
    cx, cy, cz = center
    ring_top, ring_bot = [], []
    for i in range(6):
        a = twist + i * math.pi / 3
        x, z = math.cos(a) * r, math.sin(a) * r
        ring_top.append(np.array([cx + x + tilt[0] * axis_len / 2, cy + axis_len / 2, cz + z + tilt[1] * axis_len / 2]))
        ring_bot.append(np.array([cx + x - tilt[0] * axis_len / 2, cy - axis_len / 2, cz + z - tilt[1] * axis_len / 2]))
    c = np.array(center)
    # 柱の面(60 度で交わる六つ)
    for i in range(6):
        j = (i + 1) % 6
        m.face([ring_bot[i], ring_bot[j], ring_top[j], ring_top[i]], [(0, 0), (0.5, 0), (0.5, 1), (0, 1)], center=c)
    # 先: 大小交互の面(頂点を少しずらし、片側の三つの面を広く見せる)
    for ring, h, sgn in ((ring_top, top, 1), (ring_bot, bottom, -1)):
        apex = np.mean(ring, axis=0) + np.array([tilt[0] * h, sgn * h, tilt[1] * h])
        for i in range(6):
            j = (i + 1) % 6
            mid = (ring[i] + ring[j]) / 2
            # 大きい面は外へ膨らみ、小さい面は削られる
            k = alt if i % 2 == 0 else -alt
            bulge = mid + (mid - np.mean(ring, axis=0)) * 0.0 + np.array([0, sgn * h * k * 0.35, 0])
            m.face([ring[i], ring[j], bulge], [(0.5, 1), (1, 1), (0.75, 0.5)], center=c)
            m.face([ring[i], bulge, apex] if True else None, [(0.5, 1), (0.75, 0.5), (0.75, 0)], center=c)
            m.face([bulge, ring[j], apex], [(0.75, 0.5), (1, 1), (0.75, 0)], center=c)


def crystal():
    m = Mesh('crystal', 'summon_crystal')
    # 主の結晶(両錐。少し傾けて自然に)
    bipyramid(m, (0, 0, 0), 0.46, 0.15, 0.30, 0.22, tilt=(0.06, 0.03), twist=0.2)
    # 周りの小さな欠片 3 つ(弾の元。模型ごと回すので位置は固定)
    for i in range(3):
        a = i * 2 * math.pi / 3 + 0.4
        bipyramid(m, (math.cos(a) * 0.36, -0.05 + 0.08 * i, math.sin(a) * 0.36), 0.10, 0.045, 0.09, 0.07, tilt=(math.cos(a) * 0.3, math.sin(a) * 0.3), twist=a)
    m.write()
    core = Mesh('crystal_core', 'summon_crystal')
    # 芯: 縦長の八面体(足し合わせで光らせる)
    pts = [np.array(p) for p in ((0, 0.2, 0), (0, -0.16, 0), (0.07, 0, 0), (-0.07, 0, 0), (0, 0, 0.07), (0, 0, -0.07))]
    ring = [pts[2], pts[4], pts[3], pts[5]]
    for apex in (pts[0], pts[1]):
        for i in range(4):
            core.face([ring[i], ring[(i + 1) % 4], apex], [(0.75, 0.9), (0.8, 0.9), (0.78, 0.1)], center=np.zeros(3))
    core.write()
    return m, core


# ---------------------------------------------------------------- 盾

SH_W, SH_H = 0.64, 1.02          # 横・縦(縦:横 ≒ 1.6)
SH_THICK = 0.045                 # 板の厚み
SH_BOW = 0.07                    # 横の反り(端が後ろへ下がる量)
SH_TOP = 0.30                    # 上の平らな縁から、まっすぐな脇の終わりまで(縦に対する割合)
CROSS_Y = 0.60                   # 十字の交わりの高さ(下からの割合)
TEX_W, TEX_H = 512, 256          # 絵: 左 256 = 表、右 256 = 裏・金・色石・革


def outline(n=36):
    """ヒーターの外形(表から見て。上 = +y、左回り)。上は平ら、脇はまっすぐ下りてから、反対の脇を中心にした弧で下の先へ
    (横 = 横幅の 2 倍の半径の円を、縦に伸ばした楕円の弧。60 度で真ん中に届く)。"""
    w, h = SH_W / 2, SH_H / 2
    y_side = h - SH_H * SH_TOP
    b = (y_side + h) / math.sin(math.radians(60))
    right = [(-w + 2 * w * math.cos(math.radians(60 * i / n)), y_side - b * math.sin(math.radians(60 * i / n))) for i in range(n + 1)]
    right[-1] = (0.0, -h)
    left = [(-x, y) for x, y in reversed(right[:-1])]
    pts = [(w, h)] + [(-w, h)] + list(reversed(left))[::-1][::-1] if False else None
    # 左回り: 右上 → 左上 → 左の脇を下へ → 先 → 右の脇を上へ
    left_down = [(-x, y) for x, y in right]           # 左の脇: (-w, y_side) から先へ
    right_up = list(reversed(right))[1:]              # 先の次から (w, y_side) へ
    return [(w, h), (-w, h)] + left_down + right_up


def bow_z(x):
    """横の反り(表 = +z。端が後ろへ)。"""
    return -SH_BOW * (2 * x / SH_W) ** 2


def front_uv(x, y):
    return ((x + SH_W / 2) / SH_W * 0.5, (y + SH_H / 2) / SH_H)


def inset(poly, d):
    """多角形を内へ d ずらした物の、元の点ごとの対応点(元の点から一番近い、内側の外形の上の点)。外形は凸なので交わらない。"""
    inner = Polygon(poly).buffer(-d, join_style=2, mitre_limit=3.0).exterior
    out = []
    for x, y in poly:
        q = inner.interpolate(inner.project(__import__('shapely').geometry.Point(x, y)))
        out.append((q.x, q.y))
    return out


def area_sign(poly):
    return sum(poly[i][0] * poly[(i + 1) % len(poly)][1] - poly[(i + 1) % len(poly)][0] * poly[i][1] for i in range(len(poly)))


def uv_px(u, v):
    """絵の画素(左上 0) → OBJ の UV(flip_v で上下を返す前提で v は下から)。"""
    return (u / TEX_W, 1 - v / TEX_H)


GOLD_UV = uv_px(256 + 40, 20)
GOLD_DARK_UV = uv_px(256 + 40, 44)
WOOD_UV = (0.75, 0.5)
LEATHER_UV = uv_px(256 + 200, 20)
GEM_UV = {'red': uv_px(256 + 120, 20), 'green': uv_px(256 + 140, 20), 'blue': uv_px(256 + 160, 20), 'white': uv_px(256 + 180, 20)}


def plate(m, poly):
    """板: 表(反った面・表の絵)、裏(木)、縁の側面(暗い金)。表と裏は格子を外形で切った凸の多角形(外形が凸なので隙間なし)。"""
    if area_sign(poly) < 0:
        poly = list(reversed(poly))
    shape = Polygon(poly)
    xs = np.linspace(-SH_W / 2, SH_W / 2, 25)
    ys = np.linspace(-SH_H / 2, SH_H / 2, 41)
    for i in range(len(xs) - 1):
        for j in range(len(ys) - 1):
            cut = sbox(xs[i], ys[j], xs[i + 1], ys[j + 1]).intersection(shape)
            if cut.is_empty or cut.area < 1e-7 or cut.geom_type != 'Polygon':
                continue
            pts = list(cut.exterior.coords)[:-1]
            f = [np.array([x, y, bow_z(x) + SH_THICK / 2]) for x, y in pts]
            b = [np.array([x, y, bow_z(x) - SH_THICK / 2]) for x, y in pts]
            m.face(f, [front_uv(x, y) for x, y in pts], normal=np.array([0, 0, 1.0]))
            m.face(b, [WOOD_UV] * len(pts), normal=np.array([0, 0, -1.0]))
    for i in range(len(poly)):
        o0, o1 = poly[i], poly[(i + 1) % len(poly)]
        q = [np.array([o0[0], o0[1], bow_z(o0[0]) - SH_THICK / 2]), np.array([o1[0], o1[1], bow_z(o1[0]) - SH_THICK / 2]),
             np.array([o1[0], o1[1], bow_z(o1[0]) + SH_THICK / 2]), np.array([o0[0], o0[1], bow_z(o0[0]) + SH_THICK / 2])]
        out = np.array([o0[0] + o1[0], o0[1] + o1[1], 0]) / 2
        m.face(q, [GOLD_DARK_UV] * 4, center=np.array([0, -0.05, 0]) if np.linalg.norm(out) > 1e-6 else None)
    return poly, None


def raised_strip(m, pts_a, pts_b, height, top_uv=None, side_uv=GOLD_DARK_UV):
    """表の上に盛り上がった帯(pts_a = 外側の線、pts_b = 内側の線。両端は閉じない輪)。"""
    n = len(pts_a)
    for i in range(n):
        j = (i + 1) % n
        a0, a1, b0, b1 = pts_a[i], pts_a[j], pts_b[i], pts_b[j]
        z = lambda p, h: bow_z(p[0]) + SH_THICK / 2 + h
        top = [np.array([p[0], p[1], z(p, height)]) for p in (a0, a1, b1, b0)]
        uvs = [front_uv(*p) for p in (a0, a1, b1, b0)] if top_uv is None else [top_uv] * 4
        m.face(top, uvs, normal=np.array([0, 0, 1.0]))
        for p0, p1 in ((a0, a1), (b1, b0)):
            side = [np.array([p0[0], p0[1], z(p0, 0)]), np.array([p1[0], p1[1], z(p1, 0)]),
                    np.array([p1[0], p1[1], z(p1, height)]), np.array([p0[0], p0[1], z(p0, height)])]
            m.face(side, [side_uv] * 4, center=np.array([0, 0, -1.0]) if False else None)


def box(m, x0, x1, y0, y1, z0, z1, uv, follow=True):
    """箱(follow = 表の反りに沿わせる: z は反りからの高さ)。"""
    def P(x, y, z):
        return np.array([x, y, (bow_z(x) + SH_THICK / 2 + z) if follow else z])
    c = P((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2)
    corners = {(i, j, k): P((x0, x1)[i], (y0, y1)[j], (z0, z1)[k]) for i in (0, 1) for j in (0, 1) for k in (0, 1)}
    for axis in range(3):
        for side in (0, 1):
            q = [k for k in corners if k[axis] == side]
            q.sort(key=lambda k: math.atan2(*(np.array([[k[(axis + 1) % 3]], [k[(axis + 2) % 3]]]).flatten() - 0.5)))
            pts = [corners[k] for k in q]
            uvs = uv if isinstance(uv, list) else [uv] * 4
            m.face(pts, uvs, center=c)


def dome(m, cx, cy, r, h, uv, segs=8, rings=3, base_z=0.0):
    """表の上の低い丸い石(カボション)。"""
    z0 = bow_z(cx) + SH_THICK / 2 + base_z
    c = np.array([cx, cy, z0])
    prev = [np.array([cx + math.cos(a) * r, cy + math.sin(a) * r, z0]) for a in np.linspace(0, 2 * math.pi, segs, endpoint=False)]
    for k in range(1, rings + 1):
        t = k / rings
        rr = r * math.cos(t * math.pi / 2)
        zz = z0 + h * math.sin(t * math.pi / 2)
        cur = [np.array([cx + math.cos(a) * rr, cy + math.sin(a) * rr, zz]) for a in np.linspace(0, 2 * math.pi, segs, endpoint=False)]
        for i in range(segs):
            j = (i + 1) % segs
            if k == rings:
                m.face([prev[i], prev[j], np.array([cx, cy, z0 + h])], [uv] * 3, center=c - np.array([0, 0, 0.001]))
            else:
                m.face([prev[i], prev[j], cur[j], cur[i]], [uv] * 4, center=c - np.array([0, 0, 0.001]))
        prev = cur


def shield_texture():
    """表(左 256): 青と緑の七宝の区画に金の唐草、十字の帯は四弁花の菱形と金線、縁は金。右 256: 裏の木・金・色石・革の色。"""
    im = Image.new('RGBA', (TEX_W, TEX_H), (0, 0, 0, 255))
    d = ImageDraw.Draw(im)
    S = 256

    def P(x, y):
        """模型の (x, y) → 表の絵の画素。"""
        return ((x + SH_W / 2) / SH_W * S, (1 - (y + SH_H / 2) / SH_H) * S)

    # 区画: 上の二つ = 深い青、下の二つ = 緑(シャンルヴェの色)
    cy = -SH_H / 2 + SH_H * CROSS_Y
    blue, green = (28, 58, 140), (26, 108, 84)
    d.rectangle((0, 0, S, P(0, cy)[1]), fill=blue)
    d.rectangle((0, P(0, cy)[1], S, S), fill=green)
    # 七宝の色むら
    rs = np.random.RandomState(3)
    for _ in range(900):
        x, y = rs.randint(0, S), rs.randint(0, S)
        base = blue if y < P(0, cy)[1] else green
        k = rs.uniform(-18, 18)
        d.point((x, y), fill=tuple(int(max(0, min(255, c + k))) for c in base))
    gold, gold_dark, gold_hi = (214, 168, 64), (150, 104, 30), (250, 222, 140)
    # 金の唐草(区画ごとに渦巻きの蔓)
    for qx, qy in ((-0.17, cy + 0.2), (0.17, cy + 0.2), (-0.13, cy - 0.32), (0.13, cy - 0.32)):
        px, py = P(qx, qy)
        for k in range(3):
            r0 = 9 + k * 9
            d.arc((px - r0, py - r0, px + r0, py + r0), 30 + k * 40, 300 + k * 30, fill=gold, width=2)
        for a in range(0, 360, 60):
            lx, ly = px + math.cos(math.radians(a)) * 26, py + math.sin(math.radians(a)) * 26
            d.ellipse((lx - 3, ly - 2, lx + 3, ly + 2), fill=gold)
    # 十字の帯(縦・横)
    bw = 0.075
    for rect in ((-bw / 2, -SH_H / 2, bw / 2, SH_H / 2), (-SH_W / 2, cy - bw / 2, SH_W / 2, cy + bw / 2)):
        x0, y0 = P(rect[0], rect[3])
        x1, y1 = P(rect[2], rect[1])
        d.rectangle((x0, y0, x1, y1), fill=gold)
        d.rectangle((x0 + 2, y0 + 2, x1 - 2, y1 - 2), outline=gold_dark, width=1)
    # 帯の上の四弁花の菱形(白と赤の七宝を金線で区切る)
    def lozenge(x, y, s):
        px, py = P(x, y)
        d.polygon([(px, py - s), (px + s, py), (px, py + s), (px - s, py)], fill=(236, 232, 214), outline=gold_dark)
        for a in range(4):
            ax, ay = px + math.cos(a * math.pi / 2) * s * 0.4, py + math.sin(a * math.pi / 2) * s * 0.4
            d.ellipse((ax - s * 0.28, ay - s * 0.28, ax + s * 0.28, ay + s * 0.28), fill=(178, 40, 44))
        d.ellipse((px - s * 0.18, py - s * 0.18, px + s * 0.18, py + s * 0.18), fill=gold_hi)
    for t in (-0.38, -0.24, -0.1, 0.32, 0.44):
        lozenge(0, t, 7)
    for t in (-0.22, -0.12, 0.12, 0.22):
        lozenge(t, cy, 7)
    # 縁(金)と金線の二重線
    poly = outline()
    pp = [P(x, y) for x, y in poly]
    d.line(pp + [pp[0]], fill=gold, width=12)
    ip = [P(x, y) for x, y in inset(poly, 0.05)]
    d.line(ip + [ip[0]], fill=gold_dark, width=2)
    im_front = im.crop((0, 0, S, S)).filter(ImageFilter.SMOOTH)
    im.paste(im_front, (0, 0))
    # 右: 金・暗い金・色石・革・木
    d.rectangle((256, 0, 256 + 80, 32), fill=gold)
    d.rectangle((256, 32, 256 + 80, 56), fill=gold_dark)
    d.rectangle((256 + 112, 8, 256 + 128, 32), fill=(200, 30, 40))
    d.rectangle((256 + 132, 8, 256 + 148, 32), fill=(30, 170, 80))
    d.rectangle((256 + 152, 8, 256 + 168, 32), fill=(40, 80, 210))
    d.rectangle((256 + 172, 8, 256 + 188, 32), fill=(250, 246, 230))
    d.rectangle((256 + 192, 8, 256 + 210, 32), fill=(92, 56, 32))
    # 木(裏)
    for y in range(64, 256):
        for x in range(256, 512):
            g = 0.5 + 0.12 * math.sin(x * 0.11 + math.sin(y * 0.05) * 2) + 0.05 * math.sin(y * 0.7)
            im.putpixel((x, y), (int(118 * g * 1.5), int(80 * g * 1.5), int(46 * g * 1.5), 255))
    im.save(os.path.join(ASSETS, 'textures/item/summon_shield.png'))


def shield():
    m = Mesh('shield', 'summon_shield')
    glow = Mesh('shield_glow', 'summon_shield')
    poly = outline()
    poly, _ = plate(m, poly)
    # 金の縁(盛り上がった帯)
    outer, inner = inset(poly, 0.004), inset(poly, 0.04)
    raised_strip(m, outer, inner, 0.014, top_uv=GOLD_UV)
    # 十字の帯(盛り上がり。上面は表の絵 = 四弁花の菱形)
    cy = -SH_H / 2 + SH_H * CROSS_Y
    bw = 0.075
    box(m, -bw / 2, bw / 2, -SH_H / 2 + 0.07, SH_H / 2 - 0.04, 0, 0.012, None) if False else None
    inside = Polygon(poly).buffer(-0.036)
    for band in (sbox(-bw / 2, -SH_H, bw / 2, SH_H), sbox(-SH_W, cy - bw / 2, SH_W, cy + bw / 2)):
        cut = band.intersection(inside)
        x0, y0, x1, y1 = cut.bounds
        nx = max(1, int((x1 - x0) / 0.04))
        for i in range(nx):
            piece = sbox(x0 + (x1 - x0) * i / nx, y0, x0 + (x1 - x0) * (i + 1) / nx, y1).intersection(cut)
            if piece.is_empty or piece.geom_type != 'Polygon':
                continue
            pts = list(piece.exterior.coords)[:-1]
            top = [np.array([x, y, bow_z(x) + SH_THICK / 2 + 0.012]) for x, y in pts]
            m.face(top, [front_uv(x, y) for x, y in pts], normal=np.array([0, 0, 1.0]))
        ring = list(cut.exterior.coords)[:-1]
        cc = np.array([*cut.centroid.coords[0], -1.0])
        for k in range(len(ring)):
            (xa, ya), (xb, yb) = ring[k], ring[(k + 1) % len(ring)]
            side = [np.array([xa, ya, bow_z(xa) + SH_THICK / 2]), np.array([xb, yb, bow_z(xb) + SH_THICK / 2]),
                    np.array([xb, yb, bow_z(xb) + SH_THICK / 2 + 0.012]), np.array([xa, ya, bow_z(xa) + SH_THICK / 2 + 0.012])]
            m.face(side, [GOLD_DARK_UV] * 4, center=np.array([cc[0], cc[1], bow_z(cc[0])]))
    # 十字の交わり: 聖遺物入れ(金の台座 + 水晶の窓。窓は光る)
    segs = 16
    for k, (r, h, uv) in enumerate(((0.095, 0.022, GOLD_UV), (0.075, 0.03, GOLD_DARK_UV))):
        ring_o = [(math.cos(a) * r, cy + math.sin(a) * r) for a in np.linspace(0, 2 * math.pi, segs, endpoint=False)]
        ring_i = [(math.cos(a) * (r - 0.018), cy + math.sin(a) * (r - 0.018)) for a in np.linspace(0, 2 * math.pi, segs, endpoint=False)]
        raised_strip(m, ring_o, ring_i, h, top_uv=uv)
    dome(glow, 0, cy, 0.058, 0.04, GEM_UV['white'], segs=12, rings=3, base_z=0.012)
    # 台座の周りの小さな粒金(グラニュレーション)
    for a in np.linspace(0, 2 * math.pi, 12, endpoint=False):
        dome(m, math.cos(a) * 0.11, cy + math.sin(a) * 0.11, 0.009, 0.008, GOLD_UV, segs=6, rings=2)
    # 縁の色石(赤・緑・青を交互に)
    line = Polygon(poly).buffer(-0.022, join_style=2, mitre_limit=3.0).exterior
    colors = ['red', 'green', 'blue']
    want = 14
    for k in range(want):
        q = line.interpolate((k + 0.5) / want, normalized=True)
        dome(glow, q.x, q.y, 0.016, 0.012, GEM_UV[colors[k % 3]], segs=8, rings=2, base_z=0.014)
    # 十字の帯の端の色石
    for x, y in ((0, SH_H / 2 - 0.075), (0, -SH_H / 2 + 0.2), (-SH_W / 2 + 0.075, cy), (SH_W / 2 - 0.075, cy)):
        dome(glow, x, y, 0.02, 0.014, GEM_UV['red'], segs=8, rings=2, base_z=0.012)
    # 裏の革帯(エナーム)2 本
    for y in (cy - 0.12, cy - 0.32):
        for x0, x1 in ((-0.16, -0.02), (0.02, 0.16)):
            pass
        z0 = -SH_THICK / 2 - 0.012
        q = [np.array([x, yy, bow_z(x) + z0]) for x, yy in ((-0.16, y - 0.02), (0.16, y - 0.02), (0.16, y + 0.02), (-0.16, y + 0.02))]
        m.face(q, [LEATHER_UV] * 4, normal=np.array([0, 0, -1.0]))
    # 後光(盾の後ろの光の輪。glow に入れる)
    ring_r0, ring_r1, hy = 0.44, 0.47, SH_H / 2 - 0.12
    for a0, a1 in zip(np.linspace(0, 2 * math.pi, 48, endpoint=False), np.linspace(0, 2 * math.pi, 48, endpoint=False) + 2 * math.pi / 48):
        q = [np.array([math.cos(a0) * ring_r0, hy + math.sin(a0) * ring_r0, -0.08]), np.array([math.cos(a1) * ring_r0, hy + math.sin(a1) * ring_r0, -0.08]),
             np.array([math.cos(a1) * ring_r1, hy + math.sin(a1) * ring_r1, -0.08]), np.array([math.cos(a0) * ring_r1, hy + math.sin(a0) * ring_r1, -0.08])]
        glow.face(q, [GEM_UV['white']] * 4, normal=np.array([0, 0, 1.0]))
        glow.face(q, [GEM_UV['white']] * 4, normal=np.array([0, 0, -1.0]))
    m.write()
    glow.write()
    return m, glow


# ---------------------------------------------------------------- 確認の絵

def render(meshes, tex_paths, size=360, yaw=-30, pitch=15, scale=300, tint=None):
    """簡単な塗り(奥から順。面の真ん中の UV の色 × 光の向き)。"""
    img = Image.new('RGB', (size, size), (24, 24, 30))
    d = ImageDraw.Draw(img)
    ry, rx = math.radians(yaw), math.radians(pitch)
    R = np.array([[math.cos(ry), 0, math.sin(ry)], [0, 1, 0], [-math.sin(ry), 0, math.cos(ry)]])
    R = np.array([[1, 0, 0], [0, math.cos(rx), -math.sin(rx)], [0, math.sin(rx), math.cos(rx)]]) @ R
    light = np.array([0.4, 0.7, 0.6])
    light /= np.linalg.norm(light)
    faces = []
    for (mesh, glow), tex in zip(meshes, tex_paths):
        t = Image.open(tex).convert('RGB')
        for vs, ts, ni in mesh.f:
            p = np.array([R @ mesh.v[i] for i in vs])
            n = R @ mesh.vn[ni]
            uv = np.mean([mesh.vt[i] for i in ts], axis=0)
            col = np.array(t.getpixel((min(t.width - 1, int(uv[0] * t.width)), min(t.height - 1, int((1 - uv[1]) * t.height)))), float)
            if tint is not None and mesh.name.startswith('crystal'):
                col = col * np.array(tint) / 255
            shade = 1.0 if glow else 0.35 + 0.65 * max(0, float(np.dot(n, light)))
            if n[2] < 0 and not glow:
                shade *= 0.6
            faces.append((p[:, 2].mean(), [(size / 2 + q[0] * scale, size / 2 - q[1] * scale) for q in p], tuple(int(min(255, c * shade)) for c in col)))
    for _, pts, c in sorted(faces, key=lambda f: f[0]):
        d.polygon(pts, fill=c)
    return img


def main():
    os.makedirs(os.path.join(ASSETS, 'textures/item'), exist_ok=True)
    crystal_texture()
    shield_texture()
    c, core = crystal()
    s, g = shield()
    ct, st = os.path.join(ASSETS, 'textures/item/summon_crystal.png'), os.path.join(ASSETS, 'textures/item/summon_shield.png')
    sheet = Image.new('RGB', (360 * 4, 360), (24, 24, 30))
    sheet.paste(render([(s, False), (g, True)], [st, st], yaw=-25, pitch=10, scale=250), (0, 0))
    sheet.paste(render([(s, False), (g, True)], [st, st], yaw=160, pitch=10, scale=250), (360, 0))
    sheet.paste(render([(c, False), (core, True)], [ct, ct], yaw=-30, pitch=15, scale=330, tint=(150, 110, 230)), (720, 0))
    sheet.paste(render([(c, False), (core, True)], [ct, ct], yaw=40, pitch=-10, scale=330, tint=(230, 90, 60)), (1080, 0))
    os.makedirs(PREVIEW, exist_ok=True)
    sheet.save(os.path.join(PREVIEW, 'summon_models.png'))
    print('summon models: crystal %d faces, shield %d faces' % (len(c.f) + len(core.f), len(s.f) + len(g.f)))


if __name__ == '__main__':
    main()
