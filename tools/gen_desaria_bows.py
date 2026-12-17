"""デザリア武具型の弓の立体(依頼者の指示 2026-11-22: デザリア用の弓の 3D モデルを 3 つくらい。5 人までは他の人と被らない = 5 つ)。

形の土台は tools/gen_bow.py の弓(腕の曲がり・耳・弦・矢・引き絞りの段)。弓ごとに腕と耳の寸法を変え、腕や耳に付く飾り(結晶・羽・刃・輪・骨)を
腕の曲がりに沿って足す(引き絞ると飾りも腕と一緒に動く)。主題はデザリア = 異次元の裂け目から呼ぶ武器(docs/notes/p4-desaria.md)。
  0 rift     裂空弓: 紫の裂け目の結晶が腕の背から生え、耳の先が結晶の刃に伸びる
  1 wing     翼弓: 腕の背から白と金の羽の刃が握りの方へ流れる
  2 crescent 双月弓: 耳の先に三日月の大きな刃(銀と青)
  3 halo     星環弓: 握りを金の輪が囲み、腕に星の宝石が並ぶ
  4 spine    竜骨弓: 骨の腕に背骨の節と棘、耳は反った角(骨と暗い赤)
並び(番号)は Java の DesariaLooks.BOWS と同じ。性質 mmmo:desaria = 番号 + 1 ÷ 100(models/item/bow.json の overrides は gen_gear3d.apply_models が書く)。
出力: assets/mmmo/models/item/bow/desaria_<名前>/<段>.obj・bow.mtl、models/item/desaria_bow_<名前>_<段>.json、textures/item/desaria_bow_<名前>.png、
      tools/preview/desaria_bows.png(上 = 張った時、下 = 引き切り)
使い方: python3 tools/gen_desaria_bows.py
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import gen_bow as B  # noqa: E402

ASSETS = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'mmmo')
PREVIEW = os.path.join(HERE, 'preview')

NAMES = ['rift', 'wing', 'crescent', 'halo', 'spine']

# 色の帯(gen_bow.COLORS と同じ並び: 0 背・1 腹・2 横・3 握り革・4 握りの巻き・5 金具・6 耳・7 弦・8 弦の巻き・9 矢の柄・10 矢じり・11 矢羽・12 矢羽 2・13 矢筈・14 飾り 1・15 飾り 2)
PALETTES = {
    'rift': [(46, 30, 70), (92, 70, 140), (28, 22, 40), (34, 28, 46), (72, 52, 110), (196, 160, 255), (120, 80, 200), (226, 214, 255), (40, 30, 60),
             (70, 60, 90), (210, 190, 255), (150, 90, 230), (230, 220, 255), (30, 24, 40), (178, 120, 255), (236, 210, 255)],
    'wing': [(236, 232, 222), (200, 190, 170), (150, 140, 128), (110, 84, 56), (214, 176, 96), (232, 196, 96), (244, 240, 230), (240, 236, 220), (90, 80, 70),
             (180, 150, 110), (220, 220, 226), (240, 236, 226), (214, 176, 96), (60, 54, 48), (248, 246, 240), (226, 190, 100)],
    'crescent': [(60, 74, 110), (170, 182, 204), (40, 46, 64), (36, 40, 56), (90, 110, 150), (200, 210, 230), (214, 222, 236), (232, 236, 244), (50, 56, 70),
                 (120, 130, 150), (210, 220, 236), (110, 150, 220), (230, 236, 246), (36, 40, 52), (220, 228, 242), (130, 176, 240)],
    'halo': [(150, 110, 40), (230, 200, 120), (110, 80, 30), (90, 60, 30), (200, 160, 70), (240, 206, 96), (246, 230, 170), (250, 244, 220), (110, 90, 50),
             (190, 160, 110), (230, 220, 190), (110, 170, 230), (250, 244, 220), (80, 60, 30), (248, 214, 100), (140, 200, 250)],
    'spine': [(214, 204, 180), (176, 160, 134), (120, 104, 84), (70, 30, 30), (120, 40, 36), (150, 50, 40), (226, 216, 192), (220, 210, 190), (60, 30, 28),
              (150, 120, 90), (200, 190, 170), (150, 40, 36), (220, 210, 190), (40, 24, 22), (234, 226, 204), (160, 44, 40)],
}
# 腕と耳の寸法(gen_bow の値を弓ごとに)
SHAPE = {
    'rift': dict(LIMB=0.82, EAR=0.30, EAR_BEND=55.0),
    'wing': dict(LIMB=0.92, EAR=0.12, EAR_BEND=20.0),
    'crescent': dict(LIMB=0.80, EAR=0.24, EAR_BEND=48.0),
    'halo': dict(LIMB=0.86, EAR=0.20, EAR_BEND=34.0),
    'spine': dict(LIMB=0.84, EAR=0.36, EAR_BEND=70.0),
}


def rot2(v, deg):
    a = math.radians(deg)
    return np.array([v[0] * math.cos(a) - v[1] * math.sin(a), v[0] * math.sin(a) + v[1] * math.cos(a)])


def back_normal(t):
    n = np.array([-t[1], t[0]])
    return n if n[1] >= 0 else -n   # 背 = 的の側(f の正)


def spike(m, p, d, L, w, col, s=0.0, taper=0.12, col_tip=None):
    """弓の平面の点 p から向き d(長さ 1)へ伸びる、先の細る四角の棘(横の位置 s)。"""
    d = d / np.linalg.norm(d)

    def sec(q, ww):
        out = B.section(q, d, ww, ww)
        return [x + B.S * s for x in out]
    mid = p + d * L * 0.55
    m.box_ring([sec(p, w), sec(mid, w * 0.7), sec(p + d * L, w * taper)], lambda i: [col if i == 0 or col_tip is None else col_tip] * 4)


def blade(m, pts, w0, w1, h, col):
    """点の列に沿った平たい刃(太さ h、幅は w0 → w1)。"""
    rings = []
    for i, p in enumerate(pts):
        t = (pts[min(i + 1, len(pts) - 1)] - pts[max(i - 1, 0)])
        t = t / np.linalg.norm(t)
        a = i / (len(pts) - 1)
        rings.append(B.section(p, t, h, w0 + (w1 - w0) * a))
    m.box_ring(rings, [col] * 4)


def limb_frames(k, side):
    pts, tans = B.limb_curve(k)
    if side < 0:
        pts = [B.mirror(p) for p in pts]
        tans = [np.array([-t[0], t[1]]) for t in tans]
    ear, d = B.ear_line(k)
    if side < 0:
        ear = [B.mirror(p) for p in ear]
        d = np.array([-d[0], d[1]])
    return pts, tans, ear, d


def ornaments(name, m, k):
    for side in (1, -1):
        pts, tans, ear, d = limb_frames(k, side)
        n = len(pts) - 1
        if name == 'rift':
            # 腕の背から結晶(長さを揃えず、裂け目のように)、耳の先が結晶の刃に伸びる
            for i, L in ((3, 0.10), (5, 0.17), (6, 0.08), (8, 0.14), (10, 0.09)):
                nb = back_normal(tans[i])
                spike(m, pts[i] + nb * 0.03, rot2(nb, side * (12 if i % 2 else -18)), L, 0.05, 14, col_tip=15)
            spike(m, ear[-1], d, 0.22, 0.05, 14, col_tip=15)
            spike(m, ear[2], rot2(d, side * 50), 0.10, 0.04, 14, col_tip=15)
        elif name == 'wing':
            # 羽の刃: 腕の背から握りの方へ流れる 4 枚(先ほど長い)
            for j, i in enumerate((4, 6, 8, 10)):
                nb = back_normal(tans[i])
                toward_grip = -tans[i]
                dirv = nb * 0.55 + toward_grip * 0.8
                L = 0.16 + 0.05 * j
                feather = [pts[i] + nb * 0.03 + dirv / np.linalg.norm(dirv) * L * a for a in (0, 0.35, 0.7, 1.0)]
                blade(m, feather, 0.07, 0.015, 0.012, 14 if j % 2 == 0 else 15)
        elif name == 'crescent':
            # 耳の先に三日月の刃: 耳の先を通る円(中心は背の側)の上を 200 度、真ん中が太く両端が尖る
            tip = ear[-1]
            nb = back_normal(d)
            R = 0.30
            cen = tip + nb * R + d * 0.04
            rings = []
            for a in np.linspace(0, 1, 15):
                ang = -side * (-20 + 220 * a)
                q = cen + rot2(-nb, ang) * R
                tq = rot2(-nb, ang + (-side) * 90)
                rings.append(B.section(q, tq / np.linalg.norm(tq), 0.016, 0.012 + 0.09 * math.sin(math.pi * a)))
            m.box_ring(rings, [14] * 4)
            # 腕の背の細い刃の筋
            edge = [pts[i] + back_normal(tans[i]) * 0.05 for i in range(3, n)]
            blade(m, edge, 0.02, 0.008, 0.01, 15)
        elif name == 'halo':
            # 腕の星の宝石(背の上の小さな菱形)
            for i in (4, 8):
                nb = back_normal(tans[i])
                q = pts[i] + nb * 0.04
                for dd in (nb, -nb, tans[i], -tans[i]):
                    spike(m, q, dd, 0.05, 0.035, 15, taper=0.1)
            spike(m, ear[-1], d, 0.08, 0.04, 14)
        elif name == 'spine':
            # 背骨の節(腕の背の上の小さな箱)と、腹の棘、反った角の耳
            for i in range(2, n, 2):
                nb = back_normal(tans[i])
                spike(m, pts[i] + nb * 0.03, nb, 0.035, 0.07, 14, taper=0.8)
                if i % 4 == 0:
                    spike(m, pts[i] - nb * 0.03, rot2(-nb, side * -30), 0.09, 0.035, 15)
            horn = [ear[-1] + rot2(d, side * 30 * a) * 0.16 * a for a in np.linspace(0, 1, 6)]
            blade(m, horn, 0.04, 0.008, 0.04, 6)
    if name == 'halo':
        # 握りを囲む金の輪(弓の平面の中の円)
        c = np.array([0.0, 0.06])
        ring = [c + np.array([math.cos(a), math.sin(a)]) * 0.27 for a in np.linspace(0, 2 * math.pi, 25)]
        for i in range(len(ring) - 1):
            p0, p1 = ring[i], ring[i + 1]
            t = (p1 - p0) / np.linalg.norm(p1 - p0)
            m.box_ring([B.section(p0, t, 0.03, 0.03), B.section(p1, t, 0.03, 0.03)], [14] * 4)


def build(name, nock, arrow):
    m, k, length = B.build(nock, arrow)
    ornaments(name, m, k)
    return m, k


def write_texture(name):
    img = Image.new('RGBA', (16, 16))
    for i, c in enumerate(PALETTES[name]):
        for y in range(16):
            img.putpixel((i, y), c + (255,))
    img.save(os.path.join(ASSETS, 'textures/item/desaria_bow_%s.png' % name))


def model_json(name, stage, display):
    return {'loader': 'neoforge:obj', 'model': 'mmmo:models/item/bow/desaria_%s/%s.obj' % (name, stage), 'flip_v': False,
            'automatic_culling': False, 'shade_quads': True, 'gui_light': 'front',
            'textures': {'bow': 'mmmo:item/desaria_bow_' + name, 'particle': 'mmmo:item/desaria_bow_' + name}, 'display': display}


def render(m, pal, size=260, yaw=0.0):
    """模型の面を正射影で描く(手前から光)。"""
    img = Image.new('RGB', (size, size), (36, 38, 46))
    dr = ImageDraw.Draw(img)
    V = np.array(m.v)
    c = V.mean(axis=0)
    a = math.radians(yaw)
    R = np.array([[math.cos(a), 0, math.sin(a)], [0, 1, 0], [-math.sin(a), 0, math.cos(a)]])
    P = (V - c) @ R.T
    sc = size * 0.32
    faces = []
    for idx, col, ni in m.f:
        q = P[idx]
        nrm = R @ np.array(m.vn[ni])
        if nrm[2] < 0:
            nrm = -nrm
        light = 0.45 + 0.55 * max(0.0, float(np.dot(nrm, np.array([0.3, 0.5, 0.8]) / np.linalg.norm([0.3, 0.5, 0.8]))))
        faces.append((q[:, 2].mean(), [(size / 2 + x * sc, size / 2 - y * sc) for x, y, _ in q], tuple(int(v * light) for v in pal[col])))
    for _, poly, colr in sorted(faces, key=lambda f: f[0]):
        dr.polygon(poly, fill=colr)
    return img


def main(display=None):
    if display is None:
        import gen_items
        display = gen_items.DISPLAYS['bow']
    display = dict(display)
    display.update({'gui': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [0.5, 0.5, 0.5]},
                    'ground': {'translation': [0, 2, 0], 'scale': [0.3, 0.3, 0.3]},
                    'fixed': {'rotation': [0, 0, 0], 'scale': [0.6, 0.6, 0.6]}})
    keep = {k: getattr(B, k) for k in ('LIMB', 'EAR', 'EAR_BEND')}
    sheet = Image.new('RGB', (260 * len(NAMES), 520 + 20), (36, 38, 46))
    dr = ImageDraw.Draw(sheet)
    try:
        for i, name in enumerate(NAMES):
            for kk, v in SHAPE[name].items():
                setattr(B, kk, v)
            folder = os.path.join(ASSETS, 'models/item/bow', 'desaria_' + name)
            os.makedirs(folder, exist_ok=True)
            with open(os.path.join(folder, 'bow.mtl'), 'w') as f:
                f.write('# tools/gen_desaria_bows.py が書く\nnewmtl bow\nKd 1.0 1.0 1.0\nmap_Kd #bow\n')
            for stage, (nock, arrow) in B.STAGES.items():
                m, k = build(name, nock, arrow)
                m.write(os.path.join(folder, stage + '.obj'))
                with open(os.path.join(ASSETS, 'models/item', 'desaria_bow_%s_%s.json' % (name, stage)), 'w') as f:
                    json.dump(model_json(name, stage, display), f, indent=2)
                    f.write('\n')
                if stage in ('rest', 'pull_4'):
                    sheet.paste(render(m, PALETTES[name]), (260 * i, 20 + (0 if stage == 'rest' else 260)))
            write_texture(name)
            dr.text((260 * i + 6, 4), '%d %s' % (i, name), fill=(230, 230, 230))
            print('desaria bow', name)
    finally:
        for kk, v in keep.items():
            setattr(B, kk, v)
    os.makedirs(PREVIEW, exist_ok=True)
    sheet.save(os.path.join(PREVIEW, 'desaria_bows.png'))


if __name__ == '__main__':
    main()
