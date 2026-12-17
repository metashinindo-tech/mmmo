"""見た目装備(帽子・外套)の作り直し(依頼者の指示 2026-12-08「次は防具の作り直しと見た目装備(外套や帽子)」→「外套と帽子」)。

防具の作り直し(tools/gen_armor_hd.py)と同じく、傾けた箱を重ねて丸み・反り・布のひだを出す。絵は 1 単位 = 2 画素。
回転は「部品の中での傾き → 輪のまわりの向き → 全体の傾き」のように何段でも重ねて書き、最後に 1 つの回転(Z・Y・X の順の角度)へまとめる(tb)。
色(素材)と名前は今のまま(tools/gen_cosmetics.py・gen_sample_gear.py の素材)。形だけ作り直す。
座標: 頭 x -4..4 / y 24..32 / z -4..4、胴 x -4..4 / y 12..24 / z -2..2(後ろ = +z)、右腕 x -8..-4、左腕 x 4..8(腕の骨は肩 y 22 で回る)。
外套は鎧の上に重ねて描く(client/GearArmorRenderer)ので、胴の前は z -3.4 より前、背は z 3.6 より後ろ、腕は鎧の籠手(半径 2.7)より外に置く。
"""
import math

import numpy as np

DENS = 2
H, B, RA, LA = 'armorHead', 'armorBody', 'armorRightArm', 'armorLeftArm'


def _R(e):
    rx, ry, rz = (math.radians(v) for v in e)
    Rx = np.array([[1, 0, 0], [0, math.cos(rx), -math.sin(rx)], [0, math.sin(rx), math.cos(rx)]])
    Ry = np.array([[math.cos(ry), 0, math.sin(ry)], [0, 1, 0], [-math.sin(ry), 0, math.cos(ry)]])
    Rz = np.array([[math.cos(rz), -math.sin(rz), 0], [math.sin(rz), math.cos(rz), 0], [0, 0, 1]])
    return Rz @ Ry @ Rx


def _euler(R):
    sb = -R[2, 0]
    sb = max(-1.0, min(1.0, sb))
    b = math.asin(sb)
    if abs(math.cos(b)) > 1e-6:
        a = math.atan2(R[2, 1], R[2, 2])
        c = math.atan2(R[1, 0], R[0, 0])
    else:
        a = math.atan2(-R[1, 2], R[1, 1])
        c = 0.0
    # geo の回転は X・Z が逆向き(GeckoLib・tools/geoshot.py): 右手の向きの角度 (a, b, c) → (-a, b, -c)
    return tuple(round(math.degrees(v), 3) + 0.0 for v in (-a, b, -c))


class Kit:
    def __init__(self, a, GG):
        self.a, self.GG = a, GG

    def box(self, bone, origin, size, mat, **kw):
        kw.setdefault('dens', DENS)
        self.a.box(bone, tuple(origin), tuple(size), mat, **kw)

    def pair(self, bone, origin, size, mat, **kw):
        kw.setdefault('dens', DENS)
        self.a.pair(bone, tuple(origin), tuple(size), mat, **kw)

    def tb(self, bone, origin, size, mat, steps=(), mirror=False, **kw):
        """箱を steps(順に (角度, 回す点))で回して置く。mirror: 右の骨に置いて左へ写す。"""
        R = np.eye(3)
        t = np.zeros(3)
        for e, p in steps:
            if not any(e):
                continue
            Ri = _R(e)
            p = np.array(p, float)
            R, t = Ri @ R, Ri @ (t - p) + p
        o = np.array(origin, float)
        c = o + np.array(size, float) / 2
        P = R @ c + t
        if np.allclose(R, np.eye(3)):
            o2, rot, piv = o, None, None
        else:
            o2 = P + R.T @ (R @ o + t - P)
            rot, piv = _euler(R), tuple(round(v, 4) for v in P)
        kw2 = dict(kw)
        if rot:
            kw2['rot'], kw2['pivot'] = rot, piv
        (self.pair if mirror else self.box)(bone, tuple(round(v, 4) for v in o2), size, mat, **kw2)

    # ---- 形の道具
    def disc(self, bone, c, r, h, mat, n=8, tilt=(0, 0, 0), stagger=0.03, **kw):
        """平たい丸(n 本の板を 180/n 度ずつ回して重ねる = 2n 角形)。c = 底の真ん中。"""
        w = 2 * r * math.tan(math.pi / (4 * n)) * 2.02
        for i in range(n):
            dy = (i % 2) * stagger
            self.tb(bone, (c[0] - r, c[1] + dy, c[2] - w / 2), (2 * r, h, w), mat,
                    steps=[((0, i * 180.0 / n, 0), c), (tilt, c)], **(kw if i == 0 else {k: v for k, v in kw.items() if k != 'pattern'}))

    def ring(self, bone, c, r, h, t, mat, n=12, lean=0.0, tilt=(0, 0, 0), skip=(), **kw):
        """輪(n 枚の板。lean = 外へ開く角度(板の下の縁で回す)。c = 底の真ん中)。"""
        s = 2 * (r + t / 2) * math.tan(math.pi / n) + 0.06
        for i in range(n):
            if i in skip:
                continue
            q = (c[0], c[1], c[2] + r)
            self.tb(bone, (c[0] - s / 2, c[1], c[2] + r - t / 2), (s, h, t), mat,
                    steps=[((lean, 0, 0), q), ((0, i * 360.0 / n, 0), c), (tilt, c)], **kw)

    def seg(self, bone, p0, p1, t, mat, d=None, roll=0.0, mirror=False, **kw):
        """p0 から p1 への棒(太さ t、奥行き d)。"""
        p0, p1 = np.array(p0, float), np.array(p1, float)
        v = p1 - p0
        ln = float(np.linalg.norm(v))
        d = t if d is None else d
        ry = -math.degrees(math.atan2(v[2], v[0]))
        rz = math.degrees(math.atan2(v[1], math.hypot(v[0], v[2])))
        o = (p0[0] - t * 0.15, p0[1] - t / 2, p0[2] - d / 2)
        self.tb(bone, o, (ln + t * 0.3, t, d), mat, steps=[((roll, 0, 0), tuple(p0)), ((0, 0, rz), tuple(p0)), ((0, ry, 0), tuple(p0))],
                mirror=mirror, **kw)

    def path(self, bone, pts, ts, mat, mats=None, **kw):
        for i, (p0, p1) in enumerate(zip(pts, pts[1:])):
            t = ts[i] if isinstance(ts, (list, tuple)) else ts
            self.seg(bone, p0, p1, t, (mats[i] if mats else mat), **kw)

    def drape(self, bone, x0, x1, ytop, lens, z, mat, n=5, flares=(6, 14), spread=5.0, fold=0.3, t=0.7, side=1,
              pattern=None, last_pattern=None):
        """垂れる布: 縦の帯 n 本を段(lens の長さ)ごとに開く。side = 1 背(+z へ開く)、-1 前。帯を交互に前後へずらしてひだにする。"""
        w = (x1 - x0) / n
        mid = (x0 + x1) / 2
        for i in range(n):
            cx = x0 + (i + 0.5) * w
            u = (cx - mid) / max(0.01, (x1 - x0) / 2)
            zz = z + side * (fold if i % 2 else 0.0)
            y = ytop
            for j, ln in enumerate(lens):
                fl = flares[min(j, len(flares) - 1)]
                last = j == len(lens) - 1
                pat = last_pattern if last else pattern
                kw = {'pattern': pat} if pat else {}
                self.tb(bone, (cx - w / 2 - 0.08, y - ln - 0.25, zz - t / 2), (w + 0.16, ln + 0.25, t), mat,
                        steps=[((-side * fl, 0, u * spread * (j + 1) * 0.6), (cx, y, zz))], **kw)
                a = math.radians(fl)
                zz += side * ln * math.sin(a)
                y -= ln * math.cos(a)

    def octo(self, bone, cx, cz, y0, h, rx, rz, ch, mat, **kw):
        self.box(bone, (cx - rx + ch, y0, cz - rz), (2 * (rx - ch), h, 2 * rz), mat, **kw)
        kw2 = {k: v for k, v in kw.items() if k != 'pattern'}
        self.box(bone, (cx - rx, y0 + 0.02, cz - rz + ch), (2 * rx, h - 0.04, 2 * (rz - ch)), mat, **kw2)
        s = ch * math.sqrt(2)
        for sx in (-1, 1):
            for sz in (-1, 1):
                c = (cx + sx * (rx - ch), y0, cz + sz * (rz - ch))
                self.tb(bone, (c[0] - s / 2, y0 + 0.01, c[2] - s / 2), (s, h - 0.02, s), mat, steps=[((0, 45, 0), c)], **kw2)


# ================================================================== 帽子
def hat_cavalier(k, S):
    c = (0, 31.0, 0)
    k.disc(H, c, 7.6, 0.8, 'felt_navy', n=8, pattern=S.stitch)                          # 丸いつば
    k.ring(H, (0, 30.6, 0), 7.4, 0.6, 0.6, 'felt_navy', n=16, lean=-28)                  # つばの縁を少し下げる
    k.tb(H, (4.2, 30.9, -6.2), (4.6, 0.8, 12.4), 'felt_navy', steps=[((0, 0, 64), (4.4, 31.3, 0))], pattern=S.stitch)   # 左を立てる
    k.octo(H, 0, 0, 31.6, 3.6, 4.5, 4.5, 1.5, 'felt_navy')                               # 山
    k.octo(H, 0, 0, 35.2, 1.0, 3.9, 3.9, 1.3, 'felt_navy')
    k.box(H, (-0.5, 36.0, -3.4), (1.0, 0.4, 6.8), 'felt_navy')                           # 山の頂の凹み
    k.octo(H, 0, 0, 31.8, 1.3, 4.75, 4.75, 1.6, 'velvet_crimson')                        # 帯
    k.tb(H, (4.6, 31.4, -1.3), (2.6, 0.6, 2.6), 'gold', steps=[((0, 0, 64), (4.4, 31.3, 0))])                          # 留め具
    pts = [(6.4, 34.6, -0.6), (6.9, 37.0, 0.6), (7.0, 38.8, 2.8), (6.8, 39.4, 5.4), (6.4, 38.6, 8.0), (6.0, 37.0, 9.8)]
    k.path(H, pts, [1.9, 2.1, 2.0, 1.7, 1.3], 'plume_white', d=0.7)                          # 羽根(白。2 枚を少しずらす)
    k.path(H, [(p[0] + 0.5, p[1] - 0.5, p[2] + 0.3) for p in pts[:-1]], [1.6, 1.8, 1.7, 1.4], 'plume_white', d=0.6)
    k.seg(H, pts[-1], (5.6, 35.4, 11.0), 1.0, 'velvet_crimson', d=0.5)                     # 羽根の先の差し色


def hat_witch(k, S):
    k.disc(H, (0, 31.0, 0), 8.0, 0.7, 'velvet_purple', n=8, pattern=S.stitch)
    k.ring(H, (0, 30.7, 0), 7.8, 0.6, 0.6, 'velvet_purple', n=16, lean=-35)               # 垂れるつばの縁
    y = 31.6
    for j, (r, h) in enumerate(((4.6, 2.4), (4.0, 2.4), (3.3, 2.2), (2.6, 2.0), (1.9, 1.8))):   # 段の山
        k.octo(H, 0, j * 0.25, y, h, r, r, r * 0.33, 'velvet_purple')
        y += h - 0.1
    pts = [(0, y - 0.4, 1.2), (0, y + 1.6, 1.9), (0, y + 2.8, 3.4), (0, y + 3.0, 5.2), (0, y + 2.2, 6.6)]
    k.path(H, pts, [2.6, 2.0, 1.5, 1.0], 'velvet_purple')                                # 後ろへ折れる先
    k.octo(H, 0, 0, 31.8, 1.4, 4.8, 4.8, 1.6, 'gold')                                    # 帯
    k.box(H, (-1.6, 31.6, -5.1), (3.2, 2.0, 0.6), 'gold', step=1)                        # 留め金
    k.box(H, (-0.6, 32.0, -5.25), (1.2, 1.2, 0.3), 'velvet_purple')
    k.tb(H, (-0.7, y + 1.5, 6.2), (1.4, 1.4, 1.4), 'gold', steps=[((0, 45, 45), (0, y + 2.2, 6.9))], glow=True)   # 先の星


def hat_top(k, S):
    k.disc(H, (0, 31.4, 0), 6.0, 0.8, 'silk_black', n=8)
    for s in (-1, 1):                                                                     # つばの左右を巻く
        k.seg(H, (s * 5.6, 31.9, -4.4), (s * 6.1, 32.6, 0), 1.0, 'silk_black', d=1.0)
        k.seg(H, (s * 6.1, 32.6, 0), (s * 5.6, 31.9, 4.4), 1.0, 'silk_black', d=1.0)
    k.octo(H, 0, 0, 32.0, 4.0, 4.3, 4.3, 1.4, 'silk_black')                              # 筒
    k.octo(H, 0, 0, 36.0, 3.2, 4.45, 4.45, 1.45, 'silk_black')                           # 上へ少し広がる
    k.octo(H, 0, 0, 39.2, 0.5, 4.3, 4.3, 1.4, 'silk_black', step=1)                      # 天
    k.octo(H, 0, 0, 32.1, 1.8, 4.5, 4.5, 1.5, 'satin_red')                               # 帯
    k.tb(H, (1.8, 32.6, -4.95), (2.6, 3.6, 0.3), 'card_white', steps=[((0, 0, -14), (3.1, 32.6, -4.8)), ((0, -14, 0), (0, 32.6, 0))],
         pattern=S.card_pip)                                                              # 挟んだ札
    k.box(H, (-4.85, 32.6, -0.8), (0.4, 1.0, 1.6), 'gold')


def hat_crown(k, S):
    tilt = (0, 0, -14)
    c = (1.4, 32.0, 0)
    k.ring(H, c, 2.9, 1.8, 0.6, 'gold', n=10, tilt=tilt)                                  # 輪
    k.ring(H, (c[0], c[1] + 0.5, c[2]), 3.05, 0.7, 0.3, 'gold', n=10, tilt=tilt, step=1)   # 輪の縁の帯
    for i in range(5):                                                                    # 5 つの山(先は菱)
        ph = i * 72.0 + 180
        k.tb(H, (c[0] - 0.6, c[1] + 1.6, c[2] + 2.6), (1.2, 1.8, 0.5), 'gold', steps=[((0, ph, 0), c), (tilt, c)])
        k.tb(H, (c[0] - 0.55, c[1] + 2.9, c[2] + 2.6), (1.1, 1.1, 0.5), 'gold', steps=[((0, 0, 45), (c[0], c[1] + 3.45, c[2] + 2.85)), ((0, ph, 0), c), (tilt, c)])
        k.tb(H, (c[0] - 0.4, c[1] + 0.55, c[2] + 3.05), (0.8, 0.8, 0.3), 'gem_red' if i == 0 else 'plume_white',
             steps=[((0, ph, 0), c), (tilt, c)], glow=(i == 0))
    k.disc(H, (c[0], c[1] + 0.4, c[2]), 2.6, 2.0, 'velvet_crimson', n=4, tilt=tilt)         # 中のビロード
    k.tb(H, (c[0] - 0.55, c[1] + 2.4, c[2] - 0.55), (1.1, 1.1, 1.1), 'gold', steps=[((0, 45, 0), (c[0], c[1] + 2.95, c[2])), (tilt, c)])   # 頂の珠


def hat_tricorne(k, S):
    k.octo(H, 0, 0, 31.2, 4.4, 3.9, 3.9, 1.3, 'cz_felt_black')
    k.octo(H, 0, 0, 35.6, 0.9, 3.3, 3.3, 1.1, 'cz_felt_black')
    k.octo(H, 0, 0, 31.6, 1.1, 4.05, 4.05, 1.35, 'satin_red')
    k.disc(H, (0, 30.9, 0), 5.4, 0.6, 'cz_felt_black', n=6)
    for i in range(3):                                                                    # 立てた 3 枚のつば(角が前と左右後ろ)
        ph = i * 120
        q = (0, 30.9, 4.5)
        k.tb(H, (-6.6, 30.9, 4.1), (13.2, 3.2, 0.8), 'cz_felt_black', steps=[((16, 0, 0), q), ((0, ph, 0), (0, 30.9, 0))])
        k.tb(H, (-6.4, 34.0, 4.0), (12.8, 0.4, 1.0), 'gold', steps=[((16, 0, 0), q), ((0, ph, 0), (0, 30.9, 0))])   # 上の縁の金
    for p0, p1, t in (((-5.0, 33.0, 2.4), (-5.8, 34.8, 5.0), 1.0), ((-5.8, 34.8, 5.0), (-6.0, 34.4, 7.4), 0.8)):
        k.seg(H, p0, p1, t, 'satin_red', d=0.5)


def hat_beret(k, S):
    tilt = (0, 0, 12)
    c = (0, 31.2, 0)
    k.disc(H, c, 5.6, 1.4, 'cz_beret', n=8, tilt=tilt, pattern=S.stitch)
    k.disc(H, (0, 32.6, 0.3), 4.8, 1.0, 'cz_beret', n=8, tilt=tilt)
    k.disc(H, (0, 33.6, 0.3), 3.4, 0.6, 'cz_beret', n=4, tilt=tilt)
    k.tb(H, (-0.4, 34.1, -0.1), (0.8, 0.9, 0.8), 'cz_beret', steps=[(tilt, c)])
    k.disc(H, (0, 30.9, 0), 4.6, 0.5, 'velvet_crimson', n=4, tilt=tilt)
    k.tb(H, (4.5, 31.8, -2.6), (1.0, 1.8, 1.8), 'gold', steps=[(tilt, c)])
    pts = [(5.2, 32.8, -1.8), (6.4, 35.4, -1.0), (7.2, 38.0, 0.4), (7.4, 40.0, 2.2)]
    k.path(H, pts, [1.0, 0.9, 0.7], 'cz_pheasant', d=0.45, pattern=k.GG.G.bands)       # 雉の羽根
    k.path(H, [(5.4, 32.6, -1.2), (7.0, 34.0, 0.2), (8.0, 35.0, 1.8)], [1.0, 0.8], 'plume_white', d=0.45)


def hat_fox_mask(k, S):
    k.ring(H, (0, 29.4, 0), 4.3, 0.4, 0.25, 'cz_mask_red', n=12)                          # 紐
    st = [((0, 0, -10), (-4.6, 28.6, 0))]
    k.tb(H, (-5.3, 25.4, -2.8), (0.9, 6.2, 5.6), 'cz_mask_white', steps=st)               # 面
    k.tb(H, (-5.3, 26.0, -3.4), (0.9, 5.0, 6.8), 'cz_mask_white', steps=st)
    k.tb(H, (-6.0, 26.0, -1.3), (1.0, 2.4, 2.6), 'cz_mask_white', steps=st)               # 鼻先(2 段)
    k.tb(H, (-6.8, 26.2, -0.9), (1.0, 1.6, 1.8), 'cz_mask_white', steps=st)
    k.tb(H, (-7.0, 26.8, -0.4), (0.3, 0.6, 0.8), 'pip_black', steps=st)
    for zc, ang in ((-1.8, 18), (1.8, -18)):
        k.tb(H, (-5.4, 30.6, zc - 0.9), (0.8, 2.6, 1.8), 'cz_mask_white', steps=[((ang, 0, 0), (-5.0, 30.6, zc))] + st)     # 耳
        k.tb(H, (-5.5, 31.0, zc - 0.5), (0.2, 1.6, 1.0), 'cz_mask_red', steps=[((ang, 0, 0), (-5.0, 30.6, zc))] + st)
        k.tb(H, (-5.45, 28.6, zc - 1.0), (0.2, 0.5, 2.0), 'cz_mask_red', steps=[((-ang * 0.8, 0, 0), (-5.3, 28.8, zc))] + st)  # 隈取り
        k.tb(H, (-5.45, 27.4, zc - 0.25), (0.2, 0.8, 0.5), 'pip_black', steps=st)                                             # 目
    k.tb(H, (-5.45, 30.0, -0.3), (0.2, 0.6, 0.6), 'cz_mask_red', steps=st)


def hat_horns(k, S):
    pts = [(-3.5, 30.2, -1.0), (-4.6, 31.8, -0.2), (-5.8, 32.8, 0.8), (-7.2, 33.0, 1.8), (-8.4, 32.2, 2.6), (-9.0, 30.8, 2.6),
           (-8.8, 29.2, 1.8), (-8.0, 28.2, 0.6), (-6.9, 28.0, -0.6), (-6.0, 28.6, -1.6), (-5.6, 29.6, -2.2)]
    ts = [2.0, 1.95, 1.85, 1.75, 1.6, 1.45, 1.3, 1.15, 0.95, 0.75]
    mats = ['cz_horn'] * 7 + ['cz_horn_tip'] * 3
    for k_, (p0, p1) in enumerate(zip(pts, pts[1:])):
        k.seg(H, p0, p1, ts[k_], mats[k_], pattern=k.GG.G.ridge if k_ < 7 else None)
        k.seg(H, (-p0[0], p0[1], p0[2]), (-p1[0], p1[1], p1[2]), ts[k_], mats[k_], pattern=k.GG.G.ridge if k_ < 7 else None)
    k.ring(H, (0, 29.0, 0), 4.35, 0.6, 0.3, 'gale_silver', n=12)
    k.tb(H, (-0.5, 28.8, -4.85), (1.0, 1.0, 0.4), 'gem_purple', steps=[((0, 0, 45), (0, 29.3, -4.65))], glow=True)


def hat_halo(k, S):
    tilt = (0, 0, 8)
    k.ring(H, (0, 35.0, 0), 4.0, 0.6, 0.7, 'cz_halo', n=20, tilt=tilt, glow=True)


def hat_laurel(k, S):
    n = 18
    for i in range(n):
        ang = 360.0 * (i + 0.5) / n
        if abs(math.sin(math.radians(ang) / 2)) < 0.1:
            continue
        for j, tl in enumerate((30, -30)):
            k.tb(H, (-1.0, 29.0 + j * 0.6, 4.6), (2.0, 0.6, 0.7), 'laurel',
                 steps=[((0, 0, tl), (0, 29.3 + j * 0.6, 4.95)), ((0, 15, 0), (0, 29.3, 4.95)), ((0, ang, 0), (0, 29, 0))])
    k.ring(H, (0, 29.0, 0), 4.75, 0.5, 0.4, 'laurel', n=14)
    for s in (-1, 1):                                                                     # 後ろで結んだ紐の端
        k.seg(H, (s * 0.6, 29.0, 4.9), (s * 1.6, 26.2, 5.2), 0.6, 'champ_gold', d=0.3)


# ================================================================== 外套
def _shoulders(k, mat, y0=18.6, h=5.6, out=0.0, pattern=None, under=None):
    """両肩を覆う布(腕の骨。外へ少し開く 2 段)。"""
    k.tb(RA, (-9.4 - out, y0 + 2.4, -3.2), (5.8 + out, h - 2.4, 6.4), mat, steps=[((0, 0, 8), (-5.2, 24, 0))], mirror=True)
    k.tb(RA, (-9.6 - out, y0, -3.3), (2.4, 3.0, 6.6), mat, steps=[((0, 0, 14), (-8.0, 21.6, 0))], mirror=True, pattern=pattern)
    if under:
        k.tb(RA, (-9.5 - out, y0 - 0.3, -3.2), (2.3, 0.4, 6.4), under, steps=[((0, 0, 14), (-8.0, 21.6, 0))], mirror=True)


def cloak_hooded(k, S):
    v = 'velvet_green'
    k.octo(B, 0, 0, 20.4, 3.8, 5.6, 3.5, 1.4, v, pattern=S.gold_edge)                    # 肩の覆い
    k.drape(B, -5.4, 5.4, 22.6, (9.0, 11.0), 3.7, v, n=6, flares=(5, 10), spread=4, last_pattern=S.gold_edge)
    for s in (-1, 1):                                                                     # 前の合わせ
        k.tb(B, (s * 4.6 - 1.0, 11.0, -3.9), (2.0, 10.0, 0.7), v, steps=[((6, 0, -s * 4), (s * 4.6, 21, -3.6))], pattern=S.gold_edge)
    k.octo(B, 0, 2.6, 21.2, 3.4, 3.8, 2.4, 1.2, v, step=-1)                              # 下ろしたフード
    k.ring(B, (0, 24.2, 2.4), 3.6, 1.0, 0.8, v, n=10, lean=20, skip=(5,))                 # フードの縁(後ろで開く)
    k.tb(B, (-1.2, 20.8, -4.1), (2.4, 2.4, 0.6), 'gold', steps=[((0, 0, 45), (0, 22.0, -3.8))])
    k.box(B, (-0.5, 21.5, -4.35), (1.0, 1.0, 0.4), 'gem_red')
    _shoulders(k, v, pattern=S.gold_edge)


def cloak_half(k, S):
    v = 'velvet_crimson'
    k.drape(B, 0.4, 6.6, 22.4, (7.0, 7.0), 3.8, v, n=4, flares=(4, 9), spread=6, last_pattern=S.gold_edge)
    k.tb(LA, (8.2, 9.6, -3.0), (1.0, 12.4, 6.0), v, steps=[((0, 0, 6), (8.2, 22, 0))], pattern=S.gold_edge)     # 左腕の外へ垂れる
    k.tb(B, (2.6, 13.4, -4.0), (4.6, 8.0, 0.8), v, steps=[((5, 0, 6), (4.6, 21.4, -3.6))], pattern=S.gold_edge)   # 前へ掛かる端
    for i in range(7):                                                                    # 毛皮の襟(左肩の上をめぐる)
        ph = -60 + i * 30
        k.tb(B, (2.0, 21.2, -1.6), (3.4, 3.0, 3.2), 'fur_white', steps=[((0, 0, -10), (3.0, 22.6, 0)), ((0, ph, 0), (1.6, 22, 0))])
    for p0, p1 in (((-5.2, 21.4, -3.6), (-2.0, 21.0, -3.8)), ((-2.0, 21.0, -3.8), (1.6, 21.6, -3.7))):
        k.seg(B, p0, p1, 0.6, 'gold', d=0.4)                                              # 鎖
    k.tb(B, (-6.0, 20.6, -4.1), (1.8, 1.8, 0.6), 'gold', steps=[((0, 0, 45), (-5.1, 21.5, -3.8))], step=1)
    k.box(B, (-5.5, 21.1, -4.35), (0.8, 0.8, 0.4), 'gem_red')
    k.tb(LA, (3.4, 18.6, -3.3), (6.0, 5.8, 6.6), v, steps=[((0, 0, -8), (5.2, 24, 0))], pattern=S.gold_edge)


def cloak_casino(k, S):
    sb, sr = 'silk_black', 'satin_red'
    k.octo(B, 0, 0, 16.6, 6.6, 6.2, 3.7, 1.6, sb)                                         # ケープ
    k.octo(B, 0, 0, 16.1, 0.6, 6.0, 3.5, 1.5, sr)                                         # 裾の裏地
    for s in (-1, 1):                                                                     # 燕尾
        k.tb(B, (s * 2.3 - 2.0, 7.0, 3.4), (4.0, 9.6, 0.8), sb, steps=[((-8, 0, s * 4), (s * 2.3, 16.6, 3.8))], pattern=S.gold_edge)
        k.tb(B, (s * 2.3 - 1.5, 5.6, 3.4), (3.0, 1.6, 0.8), sb, steps=[((-8, 0, s * 4), (s * 2.3, 16.6, 3.8)), ((0, 0, s * 30), (s * 2.3, 7.4, 3.8))],
             pattern=S.gold_edge)
    k.ring(B, (0, 23.0, 0.6), 3.6, 4.6, 0.8, sb, n=12, lean=18, skip=(5, 6, 7))            # 高い襟(前は開く)
    k.ring(B, (0, 23.2, 0.6), 3.0, 4.0, 0.3, sr, n=12, lean=18, skip=(4, 5, 6, 7, 8))      # 襟の裏地
    _shoulders(k, sb, y0=17.0, h=6.6, under=sr)
    k.seg(B, (-3.2, 21.6, -4.0), (3.2, 21.6, -4.0), 0.6, 'gold', d=0.4)
    k.tb(B, (-1.0, 20.0, -4.3), (2.0, 2.0, 0.5), 'gem_red', steps=[((0, 0, 45), (0, 21.0, -4.05))])


def cloak_raven(k, S):
    r, sh = 'cz_raven', 'cz_raven_sheen'
    k.octo(B, 0, 0, 20.0, 4.4, 5.9, 3.6, 1.5, r)
    for row, (y0, ln, z, n) in enumerate(((22.4, 6.4, 3.8, 8), (18.4, 6.2, 4.3, 7), (14.4, 5.8, 4.8, 6), (10.6, 5.0, 5.2, 5))):
        for i in range(n):                                                                # 背の羽根(段に重ねる)
            x = -5.4 + (10.8 / n) * (i + 0.5)
            m = sh if (i + row) % 3 == 0 else r
            k.tb(B, (x - 0.85, y0 - ln, z - 0.3), (1.7, ln, 0.6), m, steps=[((-10, 0, (i - (n - 1) / 2) * 4), (x, y0, z))])
            k.tb(B, (x - 0.4, y0 - ln - 0.8, z - 0.25), (0.8, 1.4, 0.5), m,
                 steps=[((0, 0, 45), (x, y0 - ln, z)), ((-10, 0, (i - (n - 1) / 2) * 4), (x, y0, z))])
    for i in range(8):                                                                    # 立つ羽根の襟
        x = -4.2 + i * 1.2
        k.tb(B, (x - 0.6, 23.4, 2.6), (1.2, 4.6 - abs(i - 3.5) * 0.5, 0.6), sh if i % 2 else r,
             steps=[((-18, 0, (i - 3.5) * -9), (x, 23.4, 2.9))])
    for j in range(4):                                                                    # 肩の羽根(腕)
        k.tb(RA, (-9.2 + j * 1.3, 15.6, -3.0), (1.5, 5.0, 6.0), r if j % 2 else sh, steps=[((0, 0, 12 + j * 3), (-8.4 + j * 1.3, 20.6, 0))], mirror=True)
    k.tb(RA, (-9.4, 19.6, -3.2), (5.8, 4.4, 6.4), r, steps=[((0, 0, 8), (-5.2, 24, 0))], mirror=True)
    for s in (-1, 1):
        k.tb(B, (s * 4.6 - 0.8, 14.0, -4.0), (1.6, 6.6, 0.6), r, steps=[((6, 0, -s * 4), (s * 4.6, 20.6, -3.7))])
    k.tb(B, (-1.0, 21.0, -4.3), (2.0, 2.0, 0.6), 'gem_purple', steps=[((0, 0, 45), (0, 22.0, -4.0))], glow=True)


def cloak_royal(k, S):
    v = 'cz_royal'
    k.drape(B, -6.0, 6.0, 22.4, (10.0, 12.0), 3.8, v, n=7, flares=(4, 8), spread=5, last_pattern=S.gold_edge)
    for s in (-1, 1):                                                                     # 横の縁
        k.tb(B, (s * 6.0 - 0.6, 0.6, 1.4), (1.2, 21.2, 1.6), v, steps=[((-4, 0, -s * 3), (s * 6.0, 21.8, 2.2))])
    k.octo(B, 0, 0, 20.6, 3.6, 5.8, 3.8, 1.6, 'fur_white', pattern=S.ermine)               # 白貂の襟
    k.octo(B, 0, 0.6, 23.8, 1.0, 5.0, 3.2, 1.4, 'fur_white')
    for s in (-1, 1):
        k.tb(B, (s * 4.4 - 1.1, 11.6, -4.2), (2.2, 9.2, 0.9), 'fur_white', steps=[((6, 0, -s * 3), (s * 4.4, 20.8, -3.8))], pattern=S.ermine)
    _shoulders(k, v, y0=19.0, h=5.0, pattern=S.gold_edge)
    k.seg(B, (-3.6, 21.6, -4.0), (0, 20.8, -4.2), 0.6, 'gold', d=0.4)
    k.seg(B, (0, 20.8, -4.2), (3.6, 21.6, -4.0), 0.6, 'gold', d=0.4)
    for s in (-1, 1):
        k.tb(B, (s * 3.8 - 0.6, 20.8, -4.4), (1.2, 1.6, 0.6), 'gold')


def cloak_scarf(k, S):
    red = 'cz_knit_red'
    k.ring(B, (0, 21.4, 0.2), 4.4, 3.0, 1.4, red, n=12, pattern=S.knit)                   # 首の巻き(2 重)
    k.ring(B, (0, 23.6, 0.2), 3.8, 1.8, 1.2, red, n=12, lean=-8, pattern=S.knit)
    pts = [(1.8, 22.0, -4.0), (2.2, 18.0, -4.3), (2.4, 14.0, -4.2), (2.6, 11.4, -4.0)]       # 胸へ垂らす端
    k.path(B, pts, 2.6, red, d=0.8, pattern=S.knit)
    for i in range(4):
        k.seg(B, (1.6 + i * 0.6, 11.4, -4.0), (1.5 + i * 0.7, 9.8, -4.1), 0.5, 'cz_knit_cream')
    pts = [(-1.6, 22.6, 3.6), (-2.2, 21.2, 6.4), (-2.8, 19.4, 9.2), (-3.2, 17.4, 11.8), (-3.4, 15.6, 14.2)]   # 後ろへなびく端
    for i, (p0, p1) in enumerate(zip(pts, pts[1:])):
        k.seg(B, p0, p1, 2.6, red, d=0.8, roll=(-15 + i * 12), pattern=S.knit)
    for i in range(4):
        x = pts[-1][0] - 0.9 + i * 0.6
        k.seg(B, (x, pts[-1][1], pts[-1][2]), (x - 0.2, pts[-1][1] - 1.0, pts[-1][2] + 1.6), 0.5, 'cz_knit_cream')


def cloak_star(k, S):
    sky = S.stars(S.rgb('cz_star', 6))
    nv = 'cz_night'
    k.octo(B, 0, 0, 15.6, 7.6, 6.2, 3.7, 1.6, nv, pattern=sky)                           # 短いケープ
    k.drape(B, -6.0, 6.0, 16.2, (8.0,), 3.9, nv, n=5, flares=(10,), spread=6, pattern=sky)
    k.ring(B, (0, 23.0, 0.6), 3.5, 4.2, 0.8, nv, n=12, lean=16, skip=(5, 6, 7))
    k.ring(B, (0, 23.2, 0.6), 2.9, 3.6, 0.3, 'gem_purple', n=12, lean=16, skip=(4, 5, 6, 7, 8))
    _shoulders(k, nv, y0=16.6, h=7.2, pattern=sky)
    for (x, y, z) in ((-3.0, 20.0, 4.3), (2.4, 18.4, 4.3), (-1.0, 12.4, 5.0), (3.4, 10.6, 5.2), (-4.0, 10.0, 5.2)):
        k.tb(B, (x - 0.5, y - 0.5, z), (1.0, 1.0, 0.5), 'cz_star', steps=[((0, 0, 45), (x, y, z + 0.25))], glow=True)
    for i, ang in enumerate(range(-120, 121, 40)):                                         # 胸の三日月
        a = math.radians(ang)
        x, y = -0.2 + 1.2 * math.sin(a), 21.6 + 1.2 * math.cos(a)
        k.tb(B, (x - 0.35, y - 0.35, -4.3), (0.7, 0.7, 0.5), 'cz_star', steps=[((0, 0, ang), (x, y, -4.05))], glow=True)


def cloak_lion(k, S):
    fur, mane, nose = 'lion_fur', 'lion_mane', 'lion_nose'
    k.drape(B, -5.0, 5.0, 22.8, (9.0, 8.0), 3.8, fur, n=5, flares=(3, 7), spread=4, pattern=k.GG.G.ridge)   # 背に垂れる毛皮
    for s in (-1, 1):                                                                     # 後ろ脚(裾の両脇)
        k.seg(B, (s * 4.4, 8.0, 5.0), (s * 5.4, 4.0, 5.6), 2.0, fur, d=1.0)
    for i in range(12):                                                                   # 鬣(肩をめぐる房)
        ph = i * 30.0
        k.tb(B, (-1.3, 19.6, 3.2), (2.6, 5.2, 2.4), mane, steps=[((-25, 0, 0), (0, 24.2, 3.6)), ((0, ph, 0), (0, 22, 0))], pattern=k.GG.G.ridge)
    k.octo(B, 0, 0, 20.4, 4.0, 5.6, 3.7, 1.6, mane)
    k.octo(B, 0, 4.6, 22.4, 4.0, 3.2, 1.6, 1.0, fur)                                      # 頭(背の上)
    k.ring(B, (0, 21.6, 4.6), 2.8, 6.4, 1.4, mane, n=8, lean=12, skip=(4,))               # 頭の鬣
    k.box(B, (-1.2, 23.2, 6.0), (2.4, 1.8, 0.9), nose)
    for s in (-1, 1):
        k.tb(B, (s * 2.2 - 0.6, 26.2, 4.0), (1.2, 1.4, 1.0), mane, steps=[((0, 0, s * -20), (s * 2.2, 26.4, 4.5))])
        k.path(B, [(s * 4.2, 21.6, -3.6), (s * 2.4, 19.0, -4.0), (s * 0.4, 17.4, -4.2)], [1.8, 1.5], fur, d=1.2)   # 胸で結んだ前脚
        k.tb(B, (s * 0.4 - 0.9, 16.4, -4.6), (1.8, 1.4, 1.0), fur)
    k.tb(B, (-1.0, 16.6, -4.9), (2.0, 1.4, 0.6), nose)
    _shoulders(k, mane, y0=18.4, h=5.8, pattern=k.GG.G.ridge)


PIECES = {
    'hat_cavalier': hat_cavalier, 'hat_witch': hat_witch, 'hat_top': hat_top, 'hat_crown': hat_crown, 'hat_tricorne': hat_tricorne,
    'hat_beret': hat_beret, 'hat_fox_mask': hat_fox_mask, 'hat_horns': hat_horns, 'hat_halo': hat_halo, 'hat_laurel': hat_laurel,
    'cloak_hooded': cloak_hooded, 'cloak_half': cloak_half, 'cloak_casino': cloak_casino, 'cloak_raven': cloak_raven,
    'cloak_royal': cloak_royal, 'cloak_scarf': cloak_scarf, 'cloak_star': cloak_star, 'cloak_lion': cloak_lion,
}


def build(GG, S, a, name):
    """S = gen_sample_gear(模様と素材)。作り直した形があれば組んで True。"""
    fn = PIECES.get(name)
    if not fn:
        return False
    fn(Kit(a, GG), S)
    return True


# ================================================================== 見た目装備を足す(依頼者の指示 2026-12-08: 翼 3・背嚢・矢筒・尻尾 2・ズボン 4・靴 3・帽子 5)
# 翼・背のもの・尻尾は外套と同じく胴の鎧の上に重ねる(外套とは同時に着られない)。ズボンは脚、靴は靴、帽子は兜の見た目を差し替える。
RL, LL, RB, LB = 'armorRightLeg', 'armorLeftLeg', 'armorRightBoot', 'armorLeftBoot'
MATS = {
    'cx_brass': ((196, 150, 72), 'metal'),
    'cx_steel': ((150, 160, 172), 'metal'),
    'cx_core': ((120, 220, 255), 'gem'),
    'cx_drake': ((122, 36, 40), 'leather'),
    'cx_drake_dark': ((70, 26, 34), 'leather'),
    'cx_membrane': ((164, 66, 58), 'cloth'),
    'cx_horn': ((214, 200, 170), 'bone'),
    'cx_feather': ((240, 238, 230), 'cloth'),
    'cx_pack': ((120, 84, 50), 'leather'),
    'cx_roll': ((70, 98, 74), 'cloth'),
    'cx_pot': ((60, 60, 68), 'metal'),
    'cx_quiver': ((110, 46, 38), 'leather'),
    'cx_shaft': ((182, 146, 100), 'wood'),
    'cx_fox': ((214, 112, 46), 'fur'),
    'cx_fox_white': ((240, 236, 226), 'fur'),
    'cx_navy': ((40, 54, 98), 'cloth'),
    'cx_white': ((232, 234, 238), 'cloth'),
    'cx_rope': ((196, 170, 118), 'wood'),
    'cx_hakama': ((50, 52, 76), 'cloth'),
    'cx_loin': ((150, 40, 44), 'cloth'),
    'cx_belt': ((84, 54, 34), 'leather'),
    'cx_slipper': ((92, 54, 120), 'cloth'),
    'cx_geta': ((182, 146, 100), 'wood'),
    'cx_tabi': ((236, 236, 240), 'cloth'),
    'cx_thong': ((180, 40, 50), 'cloth'),
    'cx_paw': ((150, 126, 96), 'fur'),
    'cx_claw': ((60, 54, 52), 'bone'),
    'cx_cat': ((50, 48, 56), 'fur'),
    'cx_pink': ((236, 150, 170), 'cloth'),
    'cx_pirate': ((176, 36, 44), 'cloth'),
    'cx_mage': ((70, 50, 120), 'cloth'),
    'cx_straw': ((206, 178, 112), 'wood'),
}


def stripes(a, b, every=2):
    """横の縞(2 色)。"""
    def p(f, x, y, w, h):
        if f in ('up', 'down'):
            return None
        return a if (y // every) % 2 == 0 else b
    return p


def polka(color):
    def p(f, x, y, w, h):
        return color if (x % 4 == 1 and y % 4 == 1) or (x % 4 == 3 and y % 4 == 3) else None
    return p


def rivets(color):
    def p(f, x, y, w, h):
        return color if (x in (1, w - 2) and y in (1, h - 2)) and w >= 4 and h >= 4 else None
    return p


def wing_angel(k, S):
    for s in (-1, 1):
        root = (s * 1.6, 21.0, 4.0)
        arm = [(0.0, 0.0), (3.6, 2.8), (7.6, 4.0), (11.6, 2.6), (14.4, 0.6)]
        P = [(root[0] + s * x, root[1] + y, root[2]) for x, y in arm]
        for i, (p0, p1) in enumerate(zip(P, P[1:])):
            k.tb(B, *_seg_args(p0, p1, 1.6 - i * 0.2, 'cx_feather', d=1.0), steps=_seg_steps(p0, p1) + [((0, -s * 28, 0), root)])
        rows = ((0.0, 3.0, 'cx_feather', 1.2), (-1.4, 6.0, 'cx_feather', 1.1), (-2.8, 9.0, 'feather', 1.0))
        for r, (dy, ln, m, w) in enumerate(rows):
            n = 7 + r * 2
            for i in range(n):
                t = (i + 0.5) / n
                x = 1.0 + t * 13.0
                y = 2.6 * math.sin(math.pi * min(1.0, t * 1.15)) + dy + 1.0
                L = ln * (0.55 + 0.6 * t) if r == 2 else ln * (0.8 + 0.3 * t)
                c = (root[0] + s * x, root[1] + y, root[2] + 0.25 * r)
                k.tb(B, (c[0] - w / 2, c[1] - L, c[2] - 0.25), (w, L, 0.5), m,
                     steps=[((0, 0, s * (8 + 26 * t)), c), ((0, -s * 28, 0), root)])
        k.tb(B, (s * 1.2 - 0.9, 19.4, 3.4), (1.8, 3.2, 1.6), 'gold', steps=[((0, 0, -s * 30), (s * 1.2, 21.0, 4.2))])


def _seg_args(p0, p1, t, mat, d=None):
    p0, p1 = np.array(p0, float), np.array(p1, float)
    ln = float(np.linalg.norm(p1 - p0))
    d = t if d is None else d
    return (p0[0] - t * 0.15, p0[1] - t / 2, p0[2] - d / 2), (ln + t * 0.3, t, d), mat


def _seg_steps(p0, p1):
    v = np.array(p1, float) - np.array(p0, float)
    ry = -math.degrees(math.atan2(v[2], v[0]))
    rz = math.degrees(math.atan2(v[1], math.hypot(v[0], v[2])))
    return [((0, 0, rz), tuple(p0)), ((0, ry, 0), tuple(p0))]


def _sweep_seg(k, s, p0, p1, t, mat, root, yaw, d=None, **kw):
    o, size, m = _seg_args(p0, p1, t, mat, d)
    k.tb(B, o, size, m, steps=_seg_steps(p0, p1) + [((0, -s * yaw, 0), root)], **kw)


def wing_dragon(k, S):
    for s in (-1, 1):
        root = (s * 1.8, 20.6, 4.0)
        yaw = 32
        R = lambda x, y: (root[0] + s * x, root[1] + y, root[2])   # noqa: E731
        elbow, wrist = R(5.0, 4.6), R(9.0, 7.6)
        _sweep_seg(k, s, R(0, 0), elbow, 1.8, 'cx_drake_dark', root, yaw)
        _sweep_seg(k, s, elbow, wrist, 1.5, 'cx_drake_dark', root, yaw)
        _sweep_seg(k, s, wrist, R(9.8, 9.6), 1.0, 'cx_horn', root, yaw)                 # 翼の鉤爪
        tips = [R(15.0, 4.2), R(14.0, -1.6), R(11.0, -5.6), R(6.8, -6.4)]
        for j, tp in enumerate(tips):                                                  # 指の骨
            _sweep_seg(k, s, wrist, tp, 0.9 - j * 0.1, 'cx_drake_dark', root, yaw)
        # 皮膜: 指と指の間を、手首から外へ向かう細い板で埋める
        for j in range(len(tips)):
            a = np.array(tips[j])
            b = np.array(tips[j + 1]) if j + 1 < len(tips) else np.array(R(1.6, -3.0))
            for t in (0.2, 0.4, 0.6, 0.8):
                q = a * (1 - t) + b * t
                q = np.array(wrist) + (q - np.array(wrist)) * 0.97
                _sweep_seg(k, s, wrist, tuple(q), 1.6, 'cx_membrane', root, yaw, d=0.3)
        for t in (0.3, 0.6):                                                           # 肘と体の間の皮膜
            q = np.array(R(1.0, -2.0)) * (1 - t) + np.array(tips[-1]) * t
            _sweep_seg(k, s, elbow, tuple(q), 1.6, 'cx_membrane', root, yaw, d=0.3)
        _sweep_seg(k, s, R(0.2, -1.0), elbow, 1.8, 'cx_membrane', root, yaw, d=0.3)
    k.octo(B, 0, 3.2, 18.4, 4.6, 3.0, 1.0, 0.6, 'cx_drake')                             # 背の付け根の鱗


def wing_mech(k, S):
    rv = rivets(S.rgb('cx_brass', 6))
    k.octo(B, 0, 3.4, 17.0, 6.6, 3.2, 1.2, 0.7, 'cx_steel', pattern=rv)                 # 背の動力箱
    k.disc(B, (0, 19.2, 4.2), 1.6, 0.6, 'cx_core', n=4, tilt=(90, 0, 0), glow=True)       # 光る核(背中で前を向く丸)
    for s in (-1, 1):
        root = (s * 2.6, 21.6, 4.2)
        yaw = 26
        R = lambda x, y: (root[0] + s * x, root[1] + y, root[2])   # noqa: E731
        for i in range(10):                                                            # 付け根の歯車(歯 10)
            k.tb(B, (root[0] - 0.4, root[1] + 1.6, root[2] - 0.4), (0.8, 0.8, 0.8), 'cx_brass',
                 steps=[((0, 0, i * 36.0), root), ((0, -s * yaw, 0), root)])
        k.disc(B, (root[0], root[1], root[2] - 0.5), 1.7, 1.0, 'cx_brass', n=4, tilt=(90, 0, 0))
        _sweep_seg(k, s, R(0, 0), R(6.0, 3.6), 1.3, 'cx_brass', root, yaw)              # 骨組み
        _sweep_seg(k, s, R(6.0, 3.6), R(12.6, 3.0), 1.1, 'cx_brass', root, yaw)
        for i in range(6):                                                             # 鋼の羽板(長さが外へ伸びる)
            t = i / 5
            x = 2.2 + t * 10.0
            y = 3.6 * math.sin(math.pi * min(1, (t + 0.2) / 1.1)) + 0.4
            L = 5.0 + t * 5.0
            c = R(x, y)
            k.tb(B, (c[0] - 0.8, c[1] - L, c[2] + 0.2), (1.6, L, 0.4), 'cx_steel',
                 steps=[((0, 0, s * (10 + 20 * t)), c), ((0, -s * yaw, 0), root)], pattern=rv)
            k.tb(B, (c[0] - 0.3, c[1] - 0.3, c[2] - 0.3), (0.6, 0.6, 1.0), 'cx_brass', steps=[((0, -s * yaw, 0), root)])
    for s in (-1, 1):                                                                  # 肩の帯
        k.tb(B, (s * 2.4 - 0.6, 12.6, -3.9), (1.2, 11.0, 0.5), 'cx_belt', steps=[((0, 0, -s * 6), (s * 2.4, 23.6, -3.6))])


def back_pack(k, S):
    k.octo(B, 0, 4.6, 12.6, 9.6, 3.8, 2.2, 0.9, 'cx_pack')                               # 袋
    k.octo(B, 0, 4.4, 20.4, 2.6, 4.0, 2.4, 1.0, 'cx_pack', step=-1)                      # かぶせ
    k.box(B, (-3.2, 16.8, 6.75), (6.4, 3.0, 0.5), 'cx_pack', step=1)                      # 前ポケット(背の外側)
    for x in (-2.0, 2.0):
        k.box(B, (x - 0.4, 15.6, 6.85), (0.8, 7.4, 0.4), 'cx_belt')
        k.box(B, (x - 0.5, 16.2, 7.15), (1.0, 0.8, 0.2), 'gold')
    for r in (0, 45):                                                                  # 上に巻いた毛布(八角の筒)
        k.tb(B, (-5.4, 22.2, 3.2), (10.8, 2.6, 2.6), 'cx_roll', steps=[((r, 0, 0), (0, 23.5, 4.5))])
    for x in (-3.0, 3.0):
        k.ring(B, (x, 23.5, 4.5), 1.4, 0.5, 0.3, 'cx_belt', n=8, tilt=(0, 0, 90))
    k.octo(B, 5.0, 4.6, 12.6, 2.4, 1.3, 1.3, 0.4, 'cx_pot')                              # 横に吊った鍋
    k.seg(B, (5.0, 15.0, 4.6), (4.2, 16.2, 4.6), 0.3, 'cx_pot')
    for s in (-1, 1):                                                                  # 肩紐(前)
        k.tb(B, (s * 2.4 - 0.7, 12.6, -3.9), (1.4, 11.2, 0.5), 'cx_belt', steps=[((0, 0, -s * 5), (s * 2.4, 23.8, -3.6))])
        k.box(B, (s * 2.6 - 0.5, 18.0, -4.25), (1.0, 1.0, 0.3), 'gold')


def back_quiver(k, S):
    a, b = (-3.0, 11.0, 4.6), (3.4, 23.4, 4.6)
    for r in (0, 45):                                                                  # 筒(八角)
        o, size, m = _seg_args(a, b, 3.0, 'cx_quiver')
        k.tb(B, o, size, m, steps=[((r, 0, 0), a)] + _seg_steps(a, b))
    for t in (0.12, 0.88):                                                             # 金の帯
        p = tuple(np.array(a) * (1 - t) + np.array(b) * t)
        p2 = tuple(np.array(p) + (np.array(b) - np.array(a)) * 0.05)
        k.seg(B, p, p2, 3.3, 'gold', d=3.3)
    v = (np.array(b) - np.array(a)) / np.linalg.norm(np.array(b) - np.array(a))
    for i, (dx, dz) in enumerate(((-0.7, -0.6), (0.6, -0.5), (0.0, 0.6), (-0.6, 0.5), (0.7, 0.4))):   # 矢(羽根が上)
        base = np.array(b) + np.array([dx, 0, dz]) - v * 1.0
        top = base + v * (3.2 + (i % 2) * 0.8)
        k.seg(B, tuple(base), tuple(top), 0.35, 'cx_shaft')
        k.seg(B, tuple(top - v * 1.6), tuple(top), 0.9, 'cx_feather' if i % 2 else 'cx_loin', d=0.15)
        k.seg(B, tuple(top - v * 1.6), tuple(top), 0.9, 'cx_feather' if i % 2 else 'cx_loin', d=0.15, roll=90)
    k.seg(B, (-4.4, 23.0, -3.9), (4.2, 11.6, -3.9), 0.9, 'cx_belt', d=0.4)               # 胸を斜めに渡る紐
    k.seg(B, (-4.6, 23.2, -3.0), (-4.4, 23.0, 3.4), 0.9, 'cx_belt', d=0.4)
    k.seg(B, (4.6, 11.4, -3.0), (3.4, 11.4, 3.8), 0.9, 'cx_belt', d=0.4)


def _tail(k, pts, ts, mat, tip_mat=None, tip_from=None, **kw):
    for i, (p0, p1) in enumerate(zip(pts, pts[1:])):
        m = tip_mat if (tip_mat and i >= tip_from) else mat
        for r in (0, 45):
            o, size, mm = _seg_args(p0, p1, ts[i], m)
            k.tb(B, o, size, mm, steps=[((r, 0, 0), tuple(p0))] + _seg_steps(p0, p1), **kw)


def tail_fox(k, S):
    for s in (-1, 0, 1):                                                               # 3 本(扇に開く)
        sx = s * 3.0
        pts = [(s * 0.6, 12.6, 2.4), (s * 1.4, 11.0, 5.0), (sx * 1.2, 11.6, 8.2), (sx * 1.8, 14.4, 10.4), (sx * 2.1, 18.0, 11.0),
               (sx * 2.2, 21.0, 10.2)]
        if s == 0:
            pts = [(0, 12.6, 2.4), (0, 10.8, 5.0), (0, 11.4, 8.4), (0, 14.6, 11.0), (0, 18.6, 11.8), (0, 22.0, 11.0)]
        _tail(k, pts, [1.6, 2.4, 3.0, 3.0, 2.4], 'cx_fox', 'cx_fox_white', 4)
    k.octo(B, 0, 1.0, 11.6, 1.6, 4.4, 2.6, 1.0, 'cx_fox')                                # 付け根の帯


def tail_dragon(k, S):
    pts = [(0, 13.0, 2.4), (0, 10.4, 5.0), (0, 7.0, 7.6), (0, 3.6, 10.0), (0.6, 1.2, 12.8), (1.6, 0.4, 15.6), (2.8, 0.6, 18.2)]
    ts = [3.4, 3.0, 2.6, 2.2, 1.8, 1.3]
    _tail(k, pts, ts, 'cx_drake', pattern=k.GG.scales)
    for i, (p0, p1) in enumerate(zip(pts, pts[1:])):                                     # 背の棘
        m = (np.array(p0) + np.array(p1)) / 2
        h = 1.6 - i * 0.18
        k.tb(B, (m[0] - 0.4, m[1] + ts[i] / 2 - 0.4, m[2] - 0.5), (0.8, h, 1.0), 'cx_horn',
             steps=[((-35, 0, 0), (m[0], m[1] + ts[i] / 2, m[2]))])
    k.tb(B, (2.2, -0.2, 18.0), (1.4, 1.4, 2.4), 'cx_horn', steps=[((0, 0, 45), (2.9, 0.5, 19.2))])   # 先の刃
    k.octo(B, 0, 1.6, 11.8, 2.4, 4.4, 2.4, 1.0, 'cx_drake_dark')


# ---- ズボン(armorRightLeg を書いて左へ写す。脚の中心 x = -2)
def _waistband(k, mat, y=10.4, h=1.8, **kw):
    k.tb(RL, (-4.45, y, -2.75), (4.7, h, 5.5), mat, mirror=True, **kw)


def pants_sailor(k, S):
    st = stripes(S.rgb('cx_white', 6), S.rgb('cx_navy', 5), 2)
    k.tb(RL, (-4.4, 3.4, -2.6), (4.6, 8.6, 5.2), 'cx_navy', mirror=True, pattern=st)
    k.ring(RL, (-2, 0.0, 0), 2.6, 3.6, 0.5, 'cx_navy', n=8, lean=-14, mirror=True, pattern=st)   # 裾が広がる
    _waistband(k, 'cx_white', 10.8, 1.2)
    k.tb(RL, (-4.55, 10.5, -2.9), (4.8, 0.7, 5.8), 'cx_rope', mirror=True)                # 縄の帯
    k.seg(RL, (-0.6, 10.8, -2.95), (-1.0, 8.4, -3.0), 0.6, 'cx_rope', mirror=True)        # 結び目の垂れ
    k.tb(RL, (-1.3, 7.6, -3.1), (0.8, 0.8, 0.4), 'cx_rope', mirror=True)


def pants_hakama(k, S):
    pl = stripes(S.rgb('cx_hakama', 5), S.rgb('cx_hakama', 4), 1)
    k.tb(RL, (-4.4, 6.4, -2.6), (4.6, 5.8, 5.2), 'cx_hakama', mirror=True)
    k.ring(RL, (-2, 0.0, 0), 2.7, 7.4, 0.5, 'cx_hakama', n=10, lean=-12, mirror=True)        # 広い裾(ひだ)
    for i in range(5):                                                                 # 前のひだ
        x = -3.8 + i * 0.85
        k.tb(RL, (x, 0.2, -3.6), (0.5, 9.6, 0.4), 'cx_hakama', steps=[((10, 0, 0), (x, 9.8, -3.0))], mirror=True, step=-1 if i % 2 else 0)
    _waistband(k, 'cx_hakama', 10.2, 2.0)
    k.tb(RL, (-4.55, 10.6, -2.85), (4.8, 0.8, 5.7), 'cx_white', mirror=True)              # 白い紐
    k.tb(RL, (-1.6, 9.4, -3.05), (1.0, 1.6, 0.4), 'cx_white', steps=[((0, 0, 20), (-1.1, 10.8, -3.0))], mirror=True)


def pants_jester(k, S):
    for bone, x0, a, b in ((RL, -4.4, 'jest_red', 'jest_black'), (LL, -0.2, 'jest_black', 'jest_red')):
        k.box(bone, (x0, 2.4, -2.6), (4.6, 9.6, 5.2), a, pattern=S.harlequin(a, b))
        for i in range(4):                                                             # 裾の尖り
            for zz in (-2.75, 2.35):
                k.tb(bone, (x0 + 0.3 + i * 1.1, 1.6, zz), (1.1, 1.1, 0.4), b, steps=[((0, 0, 45), (x0 + 0.85 + i * 1.1, 2.15, zz))])
        k.tb(bone, (x0 + 1.9, 1.0, -3.2), (0.9, 0.9, 0.9), 'gold', steps=[((0, 45, 0), (x0 + 2.35, 1.45, -2.75))])   # 鈴
        k.box(bone, (x0 - 0.15, 10.6, -2.75), (4.9, 1.4, 5.5), b)


def pants_loin(k, S):
    _waistband(k, 'cx_belt', 10.0, 2.0)
    k.tb(RL, (-4.0, 1.6, -3.1), (4.0, 8.8, 0.5), 'cx_loin', steps=[((6, 0, 0), (-2, 10.4, -3.0))], mirror=True,
         pattern=S.gold_edge)                                                           # 前の布(左右の脚で分かれる)
    k.tb(RL, (-4.0, 2.6, 2.6), (4.0, 7.8, 0.5), 'cx_loin', steps=[((-6, 0, 0), (-2, 10.4, 2.8))], mirror=True, pattern=S.gold_edge)
    k.tb(RL, (-4.5, 5.2, -2.0), (0.4, 5.0, 4.0), 'cx_loin', steps=[((0, 0, -5), (-4.3, 10.2, 0))], mirror=True)
    k.box(RL, (-1.0, 9.8, -3.55), (2.0, 2.0, 0.5), 'gold')                              # 留め金(右の脚)
    k.tb(RL, (-0.75, 10.05, -3.8), (1.5, 1.5, 0.3), 'gem_red', steps=[((0, 0, 45), (0, 10.8, -3.65))])


# ---- 靴(armorRightBoot を書いて左へ写す。足は x -4..0 / y 0..4)
def shoes_curl(k, S):
    k.tb(RB, (-4.3, 0.0, -2.6), (4.6, 3.2, 5.2), 'cx_slipper', mirror=True)
    k.tb(RB, (-4.45, 2.8, -2.75), (4.9, 0.8, 5.5), 'gold', mirror=True)
    pts = [(-2.0, 1.0, -2.4), (-2.0, 0.9, -4.6), (-2.0, 1.4, -6.4), (-2.0, 2.8, -7.4), (-2.0, 4.2, -6.8)]
    for i, (p0, p1) in enumerate(zip(pts, pts[1:])):
        o, size, m = _seg_args(p0, p1, [2.4, 1.9, 1.4, 1.0][i], 'cx_slipper')
        k.tb(RB, o, size, m, steps=_seg_steps(p0, p1), mirror=True)
    k.tb(RB, (-2.5, 4.0, -7.2), (1.0, 1.0, 1.0), 'gold', steps=[((0, 45, 0), (-2.0, 4.5, -6.7))], mirror=True)   # 先の玉
    k.tb(RB, (-3.4, 1.2, -2.85), (2.8, 1.2, 0.3), 'gold', mirror=True)


def shoes_geta(k, S):
    k.tb(RB, (-4.2, 1.2, -2.4), (4.4, 3.6, 4.8), 'cx_tabi', mirror=True)                 # 足袋
    k.tb(RB, (-4.4, 0.0, -3.4), (4.8, 1.0, 6.8), 'cx_geta', mirror=True)                 # 台
    for z in (-2.9, 1.9):
        k.tb(RB, (-4.4, -0.6, z), (4.8, 0.7, 1.0), 'cx_geta', mirror=True)              # 歯(少し沈む)
    k.seg(RB, (-2.0, 1.0, -2.6), (-3.9, 2.0, -0.4), 0.5, 'cx_thong', mirror=True)       # 鼻緒
    k.seg(RB, (-2.0, 1.0, -2.6), (-0.1, 2.0, -0.4), 0.5, 'cx_thong', mirror=True)


def shoes_beast(k, S):
    k.tb(RB, (-4.4, 0.4, -2.6), (4.8, 4.6, 5.2), 'cx_paw', mirror=True)
    k.ring(RB, (-2, 4.0, 0), 2.7, 2.0, 0.8, 'cx_paw', n=8, lean=10, mirror=True)          # 毛の房
    for i, x in enumerate((-3.4, -2.0, -0.6)):                                         # 指と爪
        k.tb(RB, (x - 0.7, 0.0, -4.0), (1.4, 1.6, 1.8), 'cx_paw', mirror=True)
        k.tb(RB, (x - 0.3, 0.2, -4.9), (0.6, 0.8, 1.2), 'cx_claw', steps=[((-30, 0, 0), (x, 0.6, -4.0))], mirror=True)
    k.tb(RB, (-2.4, 0.3, 2.4), (0.8, 0.8, 1.0), 'cx_claw', steps=[((30, 0, 0), (-2.0, 0.7, 2.4))], mirror=True)   # 踵の爪


# ---- 帽子
def _ear(k, x, z, h, w, outer, inner, lean):
    c = (x, 32.0, z)
    k.tb(H, (x - w / 2, 32.0 - w / 2, z - 0.5), (w, w, 1.0), outer, steps=[((0, 0, 45), (x, 32.0, z)), ((0, 0, lean), c)])
    k.tb(H, (x - w * 0.3, 32.0 - w * 0.3, z - 0.75), (w * 0.6, w * 0.6, 0.4), inner, steps=[((0, 0, 45), (x, 32.0, z)), ((0, 0, lean), c)])


def hat_fox_ears(k, S):
    for s in (-1, 1):
        _ear(k, s * 2.4, -0.6, 3.6, 3.8, 'cx_fox', 'cx_fox_white', -s * 6)
        k.tb(H, (s * 2.4 - 0.4, 34.2, -0.8), (0.8, 0.9, 0.8), 'cx_claw', steps=[((0, 0, -s * 6), (s * 2.4, 32, -0.6))])   # 先の黒
    k.ring(H, (0, 31.4, 0), 4.2, 0.6, 0.3, 'cx_fox', n=12)                               # 留めの帯(髪に隠れる細さ)


def hat_cat_ears(k, S):
    for s in (-1, 1):
        _ear(k, s * 2.6, -0.4, 3.0, 3.2, 'cx_cat', 'cx_pink', -s * 8)
    k.ring(H, (0, 31.4, 0), 4.2, 0.6, 0.3, 'cx_cat', n=12)


def hat_pirate(k, S):
    dots = polka(S.rgb('cx_white', 6))
    k.octo(H, 0, 0.2, 28.4, 3.8, 4.4, 4.5, 1.5, 'cx_pirate', pattern=dots)               # 頭を包む布
    k.octo(H, 0, 0.2, 32.2, 0.6, 3.7, 3.8, 1.3, 'cx_pirate', pattern=dots)
    k.octo(H, 0, 0.2, 28.2, 0.9, 4.6, 4.7, 1.6, 'cx_pirate')                              # 額の折り返し
    k.tb(H, (-4.6, 28.0, 3.8), (2.4, 2.0, 1.6), 'cx_pirate', steps=[((0, 0, 20), (-3.4, 29.0, 4.6))])   # 後ろ左の結び目
    for i, (p1, t) in enumerate((((-4.6, 25.4, 6.0), 1.2), ((-2.6, 24.8, 6.4), 1.1))):    # 結び目の垂れ
        k.seg(H, (-3.4, 28.6, 4.8), p1, t, 'cx_pirate', d=0.4, pattern=dots)
    k.ring(H, (-4.8, 24.6, -0.4), 0.7, 0.3, 0.25, 'gold', n=8, tilt=(0, 0, 90))           # 耳飾りの輪


def hat_mage(k, S):
    gd = S.rgb('gold', 7)
    k.octo(H, 0, 0.3, 23.2, 9.0, 4.9, 5.0, 1.6, 'cx_mage')
    k.octo(H, 0, 0.6, 32.2, 1.2, 4.4, 4.4, 1.4, 'cx_mage')
    pts = [(0, 32.8, 1.2), (0, 34.6, 3.0), (0, 35.0, 5.6), (0, 33.8, 8.0), (0, 31.6, 9.0)]   # 後ろへ垂れる長い先
    _path_h = [3.2, 2.4, 1.8, 1.2]
    for i, (p0, p1) in enumerate(zip(pts, pts[1:])):
        for r in (0, 45):
            o, size, m = _seg_args(p0, p1, _path_h[i], 'cx_mage')
            k.tb(H, o, size, m, steps=[((r, 0, 0), p0)] + _seg_steps(p0, p1))
    k.tb(H, (-0.6, 30.8, 8.4), (1.2, 1.2, 1.2), 'gold', steps=[((0, 45, 45), (0, 31.4, 9.0))])   # 先の房
    k.box(H, (-4.3, 24.4, -5.1), (8.6, 7.4, 0.3), 'cloth_black')                          # 顔の影
    k.ring(H, (0, 23.4, 0.3), 4.85, 0.6, 0.4, 'gold', n=12, skip=(6,))                     # 縁の金糸
    for s in (-1, 1):
        k.tb(H, (s * 4.7 - 0.4, 23.6, -5.2), (0.8, 8.0, 0.6), 'gold', steps=[((0, s * 15, 0), (s * 4.7, 27.6, -4.9))])
    k.box(H, (-4.6, 31.2, -5.25), (9.2, 0.7, 0.5), 'gold', pattern=lambda f, x, y, w, h: gd if x % 3 == 1 else None)
    k.tb(H, (-0.8, 30.6, -5.6), (1.6, 1.6, 0.6), 'gem_purple', steps=[((0, 0, 45), (0, 31.4, -5.3))], glow=True)


def hat_kasa(k, S):
    y = 31.2
    for j, (r, h) in enumerate(((9.0, 0.5), (8.0, 0.55), (6.8, 0.6), (5.5, 0.6), (4.2, 0.65), (3.0, 0.6), (1.8, 0.6))):   # 浅い円錐
        k.disc(H, (0, y, 0), r, h, 'cx_straw', n=8, pattern=stripes(S.rgb('cx_straw', 6), S.rgb('cx_straw', 5), 1) if j % 2 else None)
        y += h - 0.05
    k.tb(H, (-0.6, y - 0.1, -0.6), (1.2, 0.8, 1.2), 'cx_belt', steps=[((0, 45, 0), (0, y, 0))])                  # 頂のつまみ
    k.ring(H, (0, 30.6, 0), 4.3, 0.7, 0.4, 'cx_straw', n=12)                              # 内輪
    for s in (-1, 1):                                                                  # 顎の紐
        k.seg(H, (s * 4.2, 30.8, 0.4), (s * 3.0, 24.6, -1.6), 0.4, 'cx_thong')
    k.seg(H, (-3.0, 24.6, -1.6), (3.0, 24.6, -1.6), 0.4, 'cx_thong')


NEW = {
    'wing_mech': ('armor', wing_mech, '機械の翼'), 'wing_dragon': ('armor', wing_dragon, '竜の翼'), 'wing_angel': ('armor', wing_angel, '天使の翼'),
    'back_pack': ('armor', back_pack, '旅の背嚢'), 'back_quiver': ('armor', back_quiver, '矢筒'),
    'tail_fox': ('armor', tail_fox, '狐の尾'), 'tail_dragon': ('armor', tail_dragon, '竜の尾'),
    'pants_sailor': ('greaves', pants_sailor, '船乗りのズボン'), 'pants_hakama': ('greaves', pants_hakama, '袴'),
    'pants_jester': ('greaves', pants_jester, '道化のズボン'), 'pants_loin': ('greaves', pants_loin, '腰布'),
    'shoes_curl': ('boots', shoes_curl, '先の反った靴'), 'shoes_geta': ('boots', shoes_geta, '下駄'), 'shoes_beast': ('boots', shoes_beast, '獣の足'),
    'hat_fox_ears': ('helm', hat_fox_ears, '狐の耳'), 'hat_cat_ears': ('helm', hat_cat_ears, '猫の耳'), 'hat_pirate': ('helm', hat_pirate, '海賊の頭巾'),
    'hat_mage': ('helm', hat_mage, '魔術師の頭巾'), 'hat_kasa': ('helm', hat_kasa, '東方の笠'),
}
PIECES.update({k: v[1] for k, v in NEW.items()})


def register(G):
    """素材を足す(gen_sample_gear が読み込む時)。"""
    G.MATS.update(MATS)


# ================================================================== 見本の組の防具に足す飾り(依頼者の指示 2026-12-08「残りの防具やっちゃって」)
SET_EXTRAS = {}


def set_extras(GG, S, a, name):
    fn = SET_EXTRAS.get(name)
    if fn:
        fn(Kit(a, GG), S)


def skirt(k, ytop, L, mats, hw=5.0, hd=3.2, w=1.3, lean=10.0, t=0.45, pattern=None, back=True):
    """腰の周りの垂れ(短冊。前後と左右の 4 辺に並べ、裾を外へ開く)。mats は交互に使う素材。"""
    i = 0
    for side in ('front', 'back', 'left', 'right'):
        if side == 'back' and not back:
            continue
        span = 2 * hw if side in ('front', 'back') else 2 * hd
        n = max(2, int(round(span / w)))
        ww = span / n
        for j in range(n):
            u = -span / 2 + (j + 0.5) * ww
            m = mats[i % len(mats)]
            i += 1
            kw = {'pattern': pattern} if pattern else {}
            if side in ('front', 'back'):
                sz = -1 if side == 'front' else 1
                z = sz * hd
                k.tb(B, (u - ww / 2 - 0.05, ytop - L, z - t / 2), (ww + 0.1, L, t), m, steps=[((-sz * lean, 0, 0), (u, ytop, z))], **kw)
            else:
                sx = 1 if side == 'left' else -1
                x = sx * hw
                k.tb(B, (x - t / 2, ytop - L, u - ww / 2 - 0.05), (t, L, ww + 0.1), m, steps=[((0, 0, sx * lean), (x, ytop, u))], **kw)


def collar(k, mat, r=4.5, h=2.6, lean=22, y=23.4, z=0.4, skip=(5, 6, 7), n=12, t=0.6, **kw):
    k.ring(B, (0, y, z), r, h, t, mat, n=n, lean=lean, skip=skip, **kw)


def bell_sleeve(k, mat, y=12.0, h=3.0, r=2.9, lean=-16, **kw):
    k.ring(RA, (-6, y, 0), r, h, 0.5, mat, n=8, lean=lean, mirror=True, **kw)


def lames(k, mats, y0=21.6, n=3, w=6.0, d=6.6, step=1.7, ang0=14, dang=9, pattern=None):
    """肩の重ね板(外へ傾けて段にする。外套の下では消す)。"""
    for j in range(n):
        y = y0 - j * step
        kw = {'pattern': pattern} if (pattern and j == 0) else {}
        k.tb(RA, (-4.4 - w, y, -d / 2), (w, 1.4, d - j * 0.2), mats[j % len(mats)], steps=[((0, 0, ang0 + j * dang), (-5.0, y + 0.7, 0))],
             mirror=True, tag='shoulder', **kw)


def x_ember(k, S):
    gc = S.rgb('mage_gold')
    k.ring(H, (0, 30.4, 0), 8.6, 0.6, 0.6, 'mage_wine', n=16, lean=-32)                   # つばの垂れ
    collar(k, 'mage_red', pattern=S.border(gc, top=True, bottom=False))
    bell_sleeve(k, 'mage_red', pattern=S.gold_edge)
    k.drape(B, -4.6, 4.6, 12.6, (7.0,), 3.3, 'mage_red', n=4, flares=(8,), spread=6, last_pattern=S.gold_edge)   # 長衣の背の裾


def x_saint(k, S):
    gc = S.rgb('saint_gold')
    k.drape(B, -5.2, 5.2, 23.6, (8.0, 8.0), 3.6, 'saint_white', n=6, flares=(4, 8), spread=4, last_pattern=S.gold_edge)
    collar(k, 'saint_gold', h=1.4, lean=30, r=4.4)
    bell_sleeve(k, 'saint_white', pattern=S.gold_edge)
    k.ring(B, (0, 21.0, 4.6), 3.0, 0.5, 0.4, 'saint_gold', n=12, tilt=(90, 0, 0), glow=False)   # 背の日輪


def x_amethyst(k, S):
    lames(k, ('shard_dark', 'shard_steel', 'shard_dark'), y0=19.4, pattern=S.border(S.rgb('lilac')))
    skirt(k, 12.2, 3.4, ('shard_steel', 'shard_dark'), w=1.9, lean=14, pattern=k.GG.G.lames)
    for x, y, h, ang in ((-2.0, 19.0, 3.6, -20), (1.4, 18.0, 4.4, 15), (3.2, 16.0, 2.6, 35)):   # 背から割って生える結晶
        k.tb(B, (x - 0.7, y, 2.8), (1.4, h, 1.4), 'gem_purple', steps=[((0, 45, 0), (x, y, 3.5)), ((-25, 0, ang), (x, y, 3.5))], glow=True)


def x_dealer(k, S):
    for s in (-1, 1):                                                                  # 燕尾
        k.tb(B, (s * 2.3 - 2.0, 6.4, 2.6), (4.0, 7.2, 0.6), 'vest_black', steps=[((-8, 0, s * 5), (s * 2.3, 13.6, 2.9))])
    k.seg(B, (-3.4, 14.4, -3.3), (-1.0, 13.2, -3.3), 0.4, 'casino_gold', d=0.3)           # 懐中時計の鎖
    k.tb(B, (-4.2, 13.6, -3.5), (1.2, 1.2, 0.4), 'casino_gold', steps=[((0, 0, 45), (-3.6, 14.2, -3.3))])
    bell_sleeve(k, 'shirt_white', y=12.6, h=1.0, r=2.8, lean=0)


def x_monarch(k, S):
    k.drape(B, -5.6, 5.6, 23.4, (10.0, 12.0), 3.8, 'royal_purple', n=7, flares=(4, 8), spread=5, last_pattern=S.gold_edge)
    for s in (-1, 1):
        k.tb(B, (s * 5.6 - 0.6, 0.6, 1.6), (1.2, 21.6, 1.6), 'ermine', steps=[((-4, 0, -s * 3), (s * 5.6, 22.2, 2.4))], pattern=S.ermine)
    collar(k, 'ermine', h=2.2, lean=28, pattern=S.ermine)


def x_masque(k, S):
    sc = S.rgb('masque_silver')
    k.drape(B, -4.8, 4.8, 13.0, (8.0,), 3.2, 'night_navy', n=4, flares=(7,), spread=5, last_pattern=S.border(sc))   # 上着の裾
    for i in range(5):                                                                 # 肩章の房
        k.tb(RA, (-9.0 + i * 0.9, 21.0, -2.6), (0.5, 1.8, 5.2), 'masque_silver', steps=[((0, 0, 10), (-5, 23, 0))], mirror=True, tag='shoulder')
    collar(k, 'masque_silver', h=2.4, lean=12, r=4.3)


def x_dice(k, S):
    skirt(k, 12.4, 3.2, ('dice_white', 'dice_red'), w=2.4, lean=12)
    for x, ang in ((-3.4, 20), (0.0, -15), (3.2, 30)):                                   # 帯から下がる小さな骰子
        k.tb(B, (x - 0.8, 10.2, -4.4), (1.6, 1.6, 1.6), 'dice_white', steps=[((ang, ang, 0), (x, 11.0, -3.6))], pattern=S.pips_face)
        k.seg(B, (x, 12.4, -3.4), (x, 11.6, -3.6), 0.25, 'casino_gold')


def x_jester(k, S):
    for i in range(14):                                                                # 尖った襞襟
        m = 'jest_red' if i % 2 else 'jest_black'
        ph = i * 360.0 / 14
        k.tb(B, (-0.9, 22.6, 4.2), (1.8, 1.8, 0.4), m, steps=[((0, 0, 45), (0, 23.5, 4.4)), ((55, 0, 0), (0, 23.0, 4.4)), ((0, ph, 0), (0, 23, 0))])
    skirt(k, 12.6, 2.6, ('jest_red', 'jest_black'), w=1.7, lean=22)                        # 裾の尖り
    for x in (-4.0, -1.4, 1.4, 4.0):
        k.tb(B, (x - 0.4, 9.4, -4.1), (0.8, 0.8, 0.8), 'casino_gold', steps=[((0, 45, 0), (x, 9.8, -3.7))])


def x_gale(k, S):
    sc = S.rgb('gale_silver')
    k.drape(B, -4.6, 4.6, 23.4, (6.0, 6.0), 3.4, 'gale_teal', n=5, flares=(14, 26), spread=8, last_pattern=S.border(sc))   # 風に流れる短い外套
    bell_sleeve(k, 'gale_white', y=15.0, h=2.0, r=2.8, lean=-20)


def x_root(k, S):
    for p in ([(-3.6, 22.6, 3.0), (-2.0, 18.0, 3.6), (0.4, 14.6, 3.4), (2.6, 10.6, 3.6)],
              [(3.8, 22.0, 3.0), (2.4, 17.4, 3.8), (0.8, 13.0, 3.6)],
              [(-4.4, 12.6, -3.0), (-1.0, 11.6, -3.4), (2.4, 12.4, -3.2), (4.6, 11.4, -2.6)]):     # 背と腰を這う根
        k.path(B, p, [1.2, 1.0, 0.8], 'root_bark')
    for s in (-1, 1):
        k.path(RL, [(-4.2, 11.0, -1.0), (-3.0, 8.0, -2.8), (-1.2, 5.0, -2.8), (-0.6, 2.0, -1.4)], [0.9, 0.8, 0.7], 'root_dark', mirror=True)
    for x, y in ((-2.0, 18.4), (0.6, 14.8), (2.8, 22.2)):
        k.tb(B, (x - 0.9, y, 3.8), (1.8, 0.5, 1.4), 'root_moss', steps=[((20, 30, 15), (x, y, 4.4))])


def x_gladiator(k, S):
    skirt(k, 12.4, 4.6, ('glad_leather', 'glad_red'), w=1.25, lean=8, pattern=S.border(S.rgb('glad_bronze'), top=False, bottom=True))   # 革の短冊の垂れ
    k.drape(B, 0.4, 5.6, 23.4, (8.0,), 3.4, 'glad_red', n=3, flares=(6,), spread=6)       # 左肩の短い外套


def x_champion(k, S):
    skirt(k, 12.2, 4.0, ('champ_gold', 'champ_purple'), w=1.3, lean=10, back=False)
    collar(k, 'champ_gold', h=1.2, lean=35, r=4.3)
    bell_sleeve(k, 'champ_white', y=14.4, h=1.6, r=2.8, lean=-12)


def x_verdigris(k, S):
    lames(k, ('verd_copper', 'verd_bronze', 'verd_copper'), y0=18.6, n=2, w=5.6)
    k.drape(B, -5.0, 5.0, 23.2, (9.0, 7.0), 3.6, 'verd_sand', n=5, flares=(4, 8), spread=4)


def x_koi(k, S):
    for s in (-1, 1):                                                                  # 腰から流れる尾びれ(紅の膜と氷の筋)
        for j in range(3):
            k.tb(B, (s * 1.0 - 0.9, 3.0 + j * 0.4, 3.0 + j * 0.3), (1.8, 9.0 - j * 1.5, 0.4), 'koi_red' if j != 1 else 'koi_white',
                 steps=[((-16 - j * 6, 0, s * (16 + j * 14)), (s * 1.0, 12.2, 3.2))])
        k.tb(RA, (-8.6, 12.4, 2.0), (0.4, 4.0, 3.2), 'koi_red', steps=[((-25, 0, 0), (-8.4, 16, 2.4))], mirror=True)   # 前腕の胸びれ
    k.ring(B, (0, 23.4, 3.0), 1.0, 3.6, 0.4, 'koi_ice', n=6, lean=-20)                    # 背の氷の背びれ


def x_bones(k, S):
    for j in range(5):                                                                 # 背骨と肋の端
        y = 22.4 - j * 2.2
        k.tb(B, (-0.7, y - 1.6, 2.8), (1.4, 1.6, 1.0), 'bone_white', steps=[((-20, 0, 0), (0, y, 3.3))])
    for s in (-1, 1):
        k.drape(B, s * 1.0 - (2.6 if s > 0 else 0) + (0 if s > 0 else -2.6), s * 1.0 + (2.6 if s > 0 else 0), 22.4, (6.0, 5.0), 3.9, 'bone_moss',
                n=2, flares=(5, 10), spread=6)
        k.tb(RB, (-3.6, 0.0, -4.4), (0.8, 0.8, 2.0), 'bone_white', steps=[((-20, 0, 0), (-3.2, 0.4, -3.2))], mirror=True)   # 爪
        k.tb(RB, (-1.4, 0.0, -4.4), (0.8, 0.8, 2.0), 'bone_white', steps=[((-20, 0, 0), (-1.0, 0.4, -3.2))], mirror=True)


def x_elder(k, S):
    k.drape(B, -5.2, 5.2, 23.4, (8.0, 8.0), 3.6, 'elder_moss', n=6, flares=(5, 10), spread=5)   # 苔の外套
    for s in (-1, 1):
        for j, (x, y, z) in enumerate(((-7.4, 24.4, -1.4), (-6.2, 24.8, 1.0), (-8.4, 24.0, 0.6))):   # 肩の花
            k.tb(RA, (x - 0.7, y - 0.7, z - 0.7), (1.4, 1.4, 1.4), 'elder_bloom', steps=[((0, 45, 45), (x, y, z))], mirror=True, tag='shoulder')
    k.path(B, [(2.0, 22.8, 3.4), (3.6, 26.0, 4.6), (4.6, 28.4, 4.0)], [0.8, 0.6], 'elder_bark')
    k.path(B, [(-2.4, 22.4, 3.4), (-4.0, 25.4, 4.8), (-4.4, 27.6, 5.6)], [0.8, 0.6], 'elder_bark')


def x_warden(k, S):
    gc = S.rgb('ward_gold')
    k.drape(B, -5.0, 5.0, 23.4, (9.0, 9.0), 3.6, 'ward_cloth', n=5, flares=(4, 7), spread=3, last_pattern=S.border(gc))
    skirt(k, 12.4, 3.6, ('ward_stone', 'ward_grey'), w=2.0, lean=10, back=False)
    collar(k, 'ward_stone', h=2.8, lean=10, r=4.4, pattern=S.border(gc, top=True, bottom=False))


SET_EXTRAS.update({
    'ember': x_ember, 'saint': x_saint, 'amethyst': x_amethyst, 'dealer': x_dealer, 'monarch': x_monarch, 'masque': x_masque,
    'dice': x_dice, 'jester': x_jester, 'gale': x_gale, 'root': x_root, 'gladiator': x_gladiator, 'champion': x_champion,
    'verdigris': x_verdigris, 'koi': x_koi, 'bones': x_bones, 'elder': x_elder, 'warden': x_warden,
})
