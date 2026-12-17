"""弓の立体の模型(NeoForge の OBJ)と、引き絞りの段の模型を作る。python3 tools/gen_bow.py(tools/gen_items.py からも呼ぶ)

調べた事(2026-11-14。形と名前は写さず、仕組みだけを借りる):
- 形: 角・木・腱を貼り合わせた複合弓(アジアの騎馬弓)。握りの台(握り革と矢の当たる所)→ しなる腕(リム)→ 先の硬い耳(シヤ。
  弦の掛かる所から前へ反る)。弦を張った時、腕は射手の側へ曲がり、耳は的の側へ反り返る。弦は耳の付け根の「弦受け」に乗る。
- 寸法の比(現代のリカーブの目安から): 弦の長さは弓より約 3 インチ短い。張った時の握りと弦の間(ブレースハイト)は弓の長さの約 12%。
  引き尺(ドローレングス)は弓の長さの約 42%(66 インチの弓で 28 インチ)。
- 引く時: 弦の長さは変わらないので、引くほど腕が曲がる。耳は硬いので曲がらず、腕の先と一緒に回る(てこ)。
  深く引くと弦は弦受けを離れ、耳の先から直に引かれる。放すと弦は張った位置を一瞬越えて戻る。
- 矢: 弦の真ん中の「ノック」に矢筈を掛ける。矢は握りの横を通る。
ここでは弦の長さを一定にして、引き尺ごとに腕の曲がり(円弧の曲率)を数値で解く。

座標: 弓の向き(u = 上の腕の方、f = 矢の飛ぶ方、s = 横)を、バニラの弓の絵と同じ向き(u = 右上、f = 右下、s = 手前)に置き、
手持ちの向きはバニラの弓の値(tools/gen_items.py の DISPLAYS['bow'])を使う。長さの単位はブロック。

出力:
  assets/mmmo/models/item/bow/<段>.obj・bow.mtl     OBJ の模型(段 = rest・nock・pull_1〜4・snap)
  assets/mmmo/textures/item/bow_obj.png            色の帯(縦 1 列 = 1 色。面ごとに列の真ん中を指す)
  assets/mmmo/models/item/bow.json・bow_<段>.json   持ち物の欄の絵は今の 16×16 の絵(bow_icon)、手に持つ時は OBJ
  tools/preview/bow_stages.png                     段ごとの横からの絵
段の切替は性質 mmmo:draw(combat/motion/DrawCurve。0 = 矢なし、0.05 = 放した直後、0.1 + 0.9 × 引きの割合)。
"""
import json
import math
import os

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
PREVIEW = os.path.join(ROOT, 'tools/preview')

# ------------------------------------------------------------------ 寸法(ブロック)
GRIP = 0.14        # 握りの台の半分の長さ
LIMB = 0.78        # しなる腕の長さ(弓の全長は背丈より大きく: 依頼者の指示 2026-11-14)
EAR = 0.32         # 耳の長さ
EAR_BEND = 62.0    # 耳が腕の先から的の側へ反る角度(度)
BRACE = 0.22       # 張った時の握りと弦の間
DRAW = 0.60        # 引き尺(握りからノックまで)
SNAP = 0.18        # 放した直後(弦が張った位置を越える)
ARROW_OVER = 0.16  # 引き切った時に矢じりが握りより前へ出る長さ
ARROW_SIDE = 0.075  # 矢が握りの横を通る分

# 段: 名前 → (握りからノックまでの長さ, 矢があるか)
STAGES = {
    'rest': (BRACE, False),
    'nock': (BRACE, True),
    'pull_1': (BRACE + 0.25 * (DRAW - BRACE), True),
    'pull_2': (BRACE + 0.50 * (DRAW - BRACE), True),
    'pull_3': (BRACE + 0.75 * (DRAW - BRACE), True),
    'pull_4': (DRAW, True),
    'snap': (SNAP, False),
}
# 性質 mmmo:draw の閾値(段の切替)。値 = 0.1 + 0.9 × 引きの割合。nock は 0.1、snap は 0.05
THRESHOLDS = [('snap', 0.05), ('nock', 0.1), ('pull_1', 0.1 + 0.9 * 0.15), ('pull_2', 0.1 + 0.9 * 0.40),
              ('pull_3', 0.1 + 0.9 * 0.65), ('pull_4', 0.1 + 0.9 * 0.88)]

# 色(列の番号)
COLORS = [
    (104, 40, 34),    # 0 腕の背(的の側): 漆の赤
    (206, 160, 92),   # 1 腕の腹(射手の側): 角の飴色
    (58, 36, 26),     # 2 腕の横
    (70, 42, 26),     # 3 握り革
    (126, 84, 50),    # 4 握りの巻き
    (214, 168, 64),   # 5 金具
    (232, 222, 196),  # 6 耳(骨)
    (236, 228, 208),  # 7 弦
    (60, 58, 58),     # 8 弦の巻き(ノックの周り)
    (178, 136, 88),   # 9 矢の柄
    (176, 186, 198),  # 10 矢じり
    (170, 52, 44),    # 11 矢羽(赤)
    (232, 232, 222),  # 12 矢羽(白)
    (40, 36, 36),     # 13 矢筈
    (150, 112, 44),   # 14 背の金の象嵌
    (90, 54, 34),     # 15 予備
]

# 弓の向き → 模型の座標(バニラの弓の絵と同じ向き)
U = np.array([1, 1, 0]) / math.sqrt(2)
F = np.array([-1, 1, 0]) / math.sqrt(2)
S = np.array([0, 0, 1.0])
# 握りの位置: 手持ちの向き(バニラの弓の値)のまま、握りが手(Tool_R)に来るように模型の中でずらす(画面で合わせた値)
GRIP_SHIFT = (-0.15, 0.30, 0.0)  # (u, f, s)
CENTER = np.array([0.5, 0.5, 0.5])


def to_model(p):
    """弓の平面の点 (u, f, s) → 模型の座標。"""
    return CENTER + (p[0] + GRIP_SHIFT[0]) * U + (p[1] + GRIP_SHIFT[1]) * F + (p[2] + GRIP_SHIFT[2]) * S


# ------------------------------------------------------------------ 弓の形(u-f の平面。f の正 = 的の側)
def limb_curve(kappa, n=12):
    """上の腕の中心線: 握りの端 (u = GRIP) から上へ、射手の側(f の負)へ曲率 kappa の円弧。点と接線の列。"""
    pts, tans = [], []
    for i in range(n + 1):
        s = LIMB * i / n
        a = kappa * s
        if abs(kappa) < 1e-9:
            p = np.array([GRIP + s, 0.0])
        else:
            p = np.array([GRIP + math.sin(a) / kappa, -(1 - math.cos(a)) / kappa])
        pts.append(p)
        tans.append(np.array([math.cos(a), -math.sin(a)]))
    return pts, tans


def ear_line(kappa, n=4):
    """耳: 腕の先から、接線を的の側へ EAR_BEND 度回した向きにまっすぐ。点の列と向き。"""
    pts, tans = limb_curve(kappa)
    end, t = pts[-1], tans[-1]
    b = math.radians(EAR_BEND)
    d = np.array([t[0] * math.cos(b) - t[1] * math.sin(b), t[0] * math.sin(b) + t[1] * math.cos(b)])
    return [end + d * EAR * i / n for i in range(n + 1)], d


def string_path(kappa, nock):
    """弦(上の半分): ノック (0, -nock) から、弦受け(耳の付け根)か耳の先へ。弦受けに乗る時は弦受け → 先も弦。"""
    ear, _ = ear_line(kappa)
    base, tip = ear[0], ear[-1]
    n = np.array([0.0, -nock])
    # ノックから先への直線より弦受けが射手の側にあれば(直線が弓の体を通る)、弦は弦受けに乗る
    d = tip - n
    side = d[0] * (base[1] - n[1]) - d[1] * (base[0] - n[0])
    return [n, base, tip] if side < 0 else [n, tip]


def string_len(kappa, nock):
    p = string_path(kappa, nock)
    return sum(np.linalg.norm(p[i + 1] - p[i]) for i in range(len(p) - 1))


def solve_brace():
    """張った時: 弦受けの f が -BRACE になる曲率(張った時の弦は弦受けに乗る)。弦の長さはここで決まる。"""
    lo, hi = 0.0, 8.0
    for _ in range(80):
        k = (lo + hi) / 2
        ear, _ = ear_line(k)
        if -ear[0][1] < BRACE:
            lo = k
        else:
            hi = k
    k = (lo + hi) / 2
    return k, string_len(k, BRACE)


def solve(nock, length):
    """引き尺 nock の時の曲率: 弦の長さが length になる所(曲率が大きいほど先が近づき、弦が余る)。"""
    lo, hi = -2.0, 12.0
    for _ in range(100):
        k = (lo + hi) / 2
        if string_len(k, nock) > length:
            lo = k
        else:
            hi = k
    return (lo + hi) / 2


# ------------------------------------------------------------------ 立体(OBJ)
class Mesh:
    def __init__(self):
        self.v, self.vn, self.f = [], [], []

    def quad(self, a, b, c, d, color, center=None):
        """4 点の面。center があれば外向きになるように向きを揃える。"""
        pts = [np.asarray(x, float) for x in (a, b, c, d)]
        nrm = np.cross(pts[1] - pts[0], pts[2] - pts[0])
        if np.linalg.norm(nrm) < 1e-12:
            nrm = np.cross(pts[2] - pts[0], pts[3] - pts[0])
        if center is not None and np.dot(nrm, np.mean(pts, axis=0) - center) < 0:
            pts = pts[::-1]
            nrm = -nrm
        ln = np.linalg.norm(nrm)
        nrm = nrm / ln if ln > 1e-12 else np.array([0, 1.0, 0])
        base = len(self.v)
        self.v.extend(pts)
        self.vn.append(nrm)
        self.f.append(([base + i for i in range(4)], color, len(self.vn) - 1))

    def box_ring(self, rings, colors, caps=True):
        """断面の四角(4 点)の列をつないだ筒。colors: 面ごと(背・横・腹・横)か、輪ごとの関数。"""
        for i in range(len(rings) - 1):
            r0, r1 = rings[i], rings[i + 1]
            c = np.mean(r0 + r1, axis=0)
            cs = colors(i) if callable(colors) else colors
            for k in range(4):
                self.quad(r0[k], r0[(k + 1) % 4], r1[(k + 1) % 4], r1[k], cs[k], c)
        if caps:
            for r, other in ((rings[0], rings[1]), (rings[-1], rings[-2])):
                cs = colors(0) if callable(colors) else colors
                c = np.mean(r + other, axis=0)
                self.quad(r[0], r[1], r[2], r[3], cs[2], c)

    def write(self, path, mtl='bow.mtl'):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        text = '# tools/gen_bow.py が書く。手で直さない\nmtllib %s\no bow\nusemtl bow\n' % mtl
        text += ''.join('v %.5f %.5f %.5f\n' % tuple(p) for p in self.v)
        text += ''.join('vt %.5f 0.5\n' % ((i + 0.5) / 16) for i in range(16))
        text += ''.join('vn %.4f %.4f %.4f\n' % tuple(n) for n in self.vn)
        text += ''.join('f ' + ' '.join('%d/%d/%d' % (i + 1, col + 1, ni + 1) for i in idx) + '\n' for idx, col, ni in self.f)
        with open(path, 'w') as out:
            out.write(__import__('slim_obj').dedupe(text))   # 重なった点と UV を 1 つに(tools/slim_obj。2026-12-08: 生成元のずれ)


def section(p, t, w, h, flip=1):
    """弓の平面の点 p・接線 t の所の断面の四角(模型の座標)。並び: 背(的の側)の右・背の左・腹の左・腹の右。"""
    nrm = np.array([-t[1], t[0]]) * flip  # 平面の中の法線
    if nrm[1] < 0:
        nrm = -nrm  # 背 = f の正の側
    out = []
    for sn, ss in ((1, 1), (1, -1), (-1, -1), (-1, 1)):
        q = p + nrm * (h / 2) * sn
        out.append(to_model(np.array([q[0], q[1], ss * w / 2])))
    return out


def mirror(p):
    return np.array([-p[0], p[1]])


def build(nock, arrow):
    k0, length = solve_brace()
    k = solve(nock, length)
    m = Mesh()
    # 握りの台: 背は厚く(的の側へ張り出す)、巻き革の縞。矢の棚(横の切り欠き)は金具の色
    ring = []
    for i in range(9):
        u = -GRIP + 2 * GRIP * i / 8
        bulge = 0.012 * math.cos(math.pi * u / (2 * GRIP))
        ring.append([to_model(np.array([u, f, s])) for f, s in ((0.075 + bulge, 0.054), (0.075 + bulge, -0.054), (-0.052, -0.054), (-0.052, 0.054))])
    m.box_ring(ring, lambda i: [3 if i % 2 else 4] * 4)
    # 矢の棚: 握りの上の端の横の小さな台(矢が乗る)
    for su in (GRIP - 0.02,):
        m.box_ring([[to_model(np.array([su + du, f, s])) for f, s in ((0.03, 0.07), (0.03, 0.043), (-0.03, 0.043), (-0.03, 0.07))] for du in (-0.012, 0.012)], [5] * 4)
    # 腕と耳(上下)
    for side in (1, -1):
        def P(p):
            return p if side > 0 else mirror(p)

        pts, tans = limb_curve(k)
        rings = []
        for i, (p, t) in enumerate(zip(pts, tans)):
            a = i / (len(pts) - 1)
            w = 0.100 - 0.035 * a
            h = 0.075 - 0.027 * a
            pp, tt = P(p), (t if side > 0 else np.array([-t[0], t[1]]))
            rings.append(section(pp, tt, w, h))
        # 背は漆、腹は角、横は暗い。根元と先は金の輪
        m.box_ring(rings, lambda i: [5] * 4 if i == 0 or i == len(rings) - 2 else [0, 2, 1, 2], caps=False)
        # 背の金の象嵌(細い帯を少し浮かせて)
        inl = []
        for i in range(2, len(pts) - 2):
            p, t = P(pts[i]), (tans[i] if side > 0 else np.array([-tans[i][0], tans[i][1]]))
            a = i / (len(pts) - 1)
            nrm = np.array([-t[1], t[0]])
            if nrm[1] < 0:
                nrm = -nrm
            q = p + nrm * ((0.075 - 0.027 * a) / 2 + 0.002)
            inl.append(section(q, t, 0.014, 0.004))
        m.box_ring(inl, [14] * 4)
        # 耳: 骨の色で太め、先に弦を掛ける溝(暗い)
        ear, d = ear_line(k)
        er = []
        for i, p in enumerate(ear):
            a = i / (len(ear) - 1)
            dd = d if side > 0 else np.array([-d[0], d[1]])
            er.append(section(P(p), dd, 0.060 - 0.015 * a, 0.050 - 0.009 * a))
        m.box_ring(er, lambda i: [13] * 4 if i == len(er) - 2 else [6] * 4)
        # 弦受け(耳の付け根の腹の側の小さな出っ張り)
        b0 = P(ear[0])
        dd = d if side > 0 else np.array([-d[0], d[1]])
        nrm = np.array([-dd[1], dd[0]])
        if nrm[1] > 0:
            nrm = -nrm
        m.box_ring([section(b0 + nrm * 0.022 + dd * x, dd, 0.03, 0.012) for x in (-0.012, 0.012)], [6] * 4)
        # 弦
        sp = [P(p) for p in string_path(k, nock)]
        rings = []
        for i in range(len(sp) - 1):
            a, b = sp[i], sp[i + 1]
            t = (b - a) / np.linalg.norm(b - a)
            rings.append([section(a, t, 0.012, 0.012), section(b, t, 0.012, 0.012)])
        for i, (r0, r1) in enumerate(rings):
            m.box_ring([r0, r1], [7] * 4)
        # ノックの周りの巻き(弦の真ん中から少し)
        a, b = sp[0], sp[1]
        t = (b - a) / np.linalg.norm(b - a)
        m.box_ring([section(a, t, 0.018, 0.018), section(a + t * 0.07, t, 0.018, 0.018)], [8] * 4)
    if arrow:
        build_arrow(m, nock)
    return m, k, length


def build_arrow(m, nock):
    """矢: ノックから的の側へ。握りの横(s = ARROW_SIDE)を通る。柄・矢じり・矢羽 3 枚・矢筈。"""
    tail, head = -nock, -nock + DRAW + ARROW_OVER
    a = ARROW_SIDE
    t = np.array([0.0, 1.0])  # 弓の平面の f の向き

    def ring(f, r):
        return [to_model(np.array([u, f, a + s])) for u, s in ((r, r), (r, -r), (-r, -r), (-r, r))]
    m.box_ring([ring(tail, 0.013), ring(tail + 0.03, 0.013)], [13] * 4)
    m.box_ring([ring(tail + 0.03, 0.009), ring(head - 0.07, 0.009)], [9] * 4)
    m.box_ring([ring(head - 0.07, 0.022), ring(head - 0.02, 0.016), ring(head, 0.002)], [10] * 4)
    # 矢羽: 3 枚(上・横・下)。根元が高く先が低い台形の薄い板
    for ang, col in ((0, 11), (120, 12), (240, 12)):
        rad = math.radians(ang)
        du, ds = math.cos(rad), math.sin(rad)
        f0, f1 = tail + 0.05, tail + 0.17
        pts = [(f0, 0.010), (f0 + 0.02, 0.040), (f1, 0.022), (f1, 0.010)]
        quad = [to_model(np.array([du * h, f, a + ds * h])) for f, h in pts]
        c = to_model(np.array([0, (f0 + f1) / 2, a]))
        off = np.cross(quad[1] - quad[0], quad[2] - quad[0])
        off = off / np.linalg.norm(off) * 0.0015
        m.quad(quad[0] + off, quad[1] + off, quad[2] + off, quad[3] + off, col)
        m.quad(quad[3] - off, quad[2] - off, quad[1] - off, quad[0] - off, col)


# ------------------------------------------------------------------ 書き出し
def write_texture():
    img = Image.new('RGBA', (16, 16))
    for i, c in enumerate(COLORS):
        for y in range(16):
            img.putpixel((i, y), c + (255,))
    os.makedirs(os.path.join(ASSETS, 'textures/item'), exist_ok=True)
    img.save(os.path.join(ASSETS, 'textures/item/bow_obj.png'))


def model_json(stage, display, overrides=None):
    base = {'loader': 'neoforge:obj', 'model': 'mmmo:models/item/bow/%s.obj' % stage, 'flip_v': False,
            'automatic_culling': False, 'shade_quads': True,
            'textures': {'bow': 'mmmo:item/bow_obj', 'particle': 'mmmo:item/bow'}, 'display': display}
    out = {'loader': 'neoforge:separate_transforms', 'gui_light': 'front', 'base': base,
           'perspectives': {'gui': {'parent': 'mmmo:item/bow_icon'}, 'ground': {'parent': 'mmmo:item/bow_icon'},
                            'fixed': {'parent': 'mmmo:item/bow_icon'}},
           'textures': {'particle': 'mmmo:item/bow'}, 'display': display}
    if overrides:
        out['overrides'] = overrides
    return out


def preview(shapes):
    """段ごとの横から(u が上、f が右 = 的)の絵。"""
    cell = 220
    img = Image.new('RGB', (cell * len(shapes), cell + 24), (36, 38, 46))
    dr = ImageDraw.Draw(img)
    sc = 140
    for i, (name, nock, k) in enumerate(shapes):
        ox, oy = cell * i + cell * 0.62, cell / 2 + 12

        def Q(p):
            return (ox + p[1] * sc, oy - p[0] * sc)
        for side in (1, -1):
            pts, _ = limb_curve(k)
            ear, _ = ear_line(k)
            f = (lambda p: p) if side > 0 else mirror
            dr.line([Q(f(np.array([0, 0]))), Q(f(np.array([GRIP, 0])))], fill=(126, 84, 50), width=6)
            dr.line([Q(f(p)) for p in pts], fill=(150, 60, 50), width=4)
            dr.line([Q(f(p)) for p in ear], fill=(232, 222, 196), width=4)
            dr.line([Q(f(p)) for p in string_path(k, nock)], fill=(236, 228, 208), width=1)
        if STAGES[name][1]:
            dr.line([Q(np.array([0, -nock])), Q(np.array([0, -nock + DRAW + ARROW_OVER]))], fill=(178, 136, 88), width=2)
        dr.text((cell * i + 6, 4), '%s  draw %.2f  k %.2f' % (name, nock, k), fill=(220, 220, 220))
    os.makedirs(PREVIEW, exist_ok=True)
    img.save(os.path.join(PREVIEW, 'bow_stages.png'))


def main(display):
    write_texture()
    folder = os.path.join(ASSETS, 'models/item/bow')
    os.makedirs(folder, exist_ok=True)
    with open(os.path.join(folder, 'bow.mtl'), 'w') as f:
        f.write('# tools/gen_bow.py が書く\nnewmtl bow\nKd 1.0 1.0 1.0\nmap_Kd #bow\n')
    shapes = []
    for name, (nock, arrow) in STAGES.items():
        m, k, length = build(nock, arrow)
        m.write(os.path.join(folder, name + '.obj'))
        shapes.append((name, nock, k))
        print('bow', name, 'draw %.3f' % nock, 'curvature %.3f' % k, 'string %.4f' % string_len(k, nock), 'faces', len(m.f))
    for name, _ in THRESHOLDS:
        with open(os.path.join(ASSETS, 'models/item', 'bow_' + name + '.json'), 'w') as f:
            json.dump(model_json(name, display), f, indent=2)
            f.write('\n')
    ov = [{'predicate': {'mmmo:draw': round(v, 4)}, 'model': 'mmmo:item/bow_' + name} for name, v in THRESHOLDS]
    with open(os.path.join(ASSETS, 'models/item/bow.json'), 'w') as f:
        json.dump(model_json('rest', display, ov), f, indent=2)
        f.write('\n')
    preview(shapes)
    print(os.path.join(PREVIEW, 'bow_stages.png'))


if __name__ == '__main__':
    import gen_items
    main(gen_items.DISPLAYS['bow'])
    import gen_gear3d   # gen_items と同じ続き: 武器と防具の立体の見た目の切替(bow.json の overrides)を書き直す(単体で走らせると bow.json が元の形へ戻っていた: 2026-12-09)
    gen_gear3d.apply_models()
