#!/usr/bin/env python3
"""アイテムの形の作り方の試し その 2(依頼者の指示 2026-11-17「それぞれインターネットの知識を別のアプローチから得て使う」)。
塗りは item_style_demo の 4(厚塗りを縮める)。形だけを、調べた知識ごとに 5 通りで作る。MOD の絵は変えない。

調べた事(考え方だけを借りる。絵・形は写さない):
  1 ドット絵の線の決まり — Lospec「Pixel Art Outlines」、Pixel Grimoire、OpenGameArt「Lines and Curves」
      線は 1 マス幅で、斜めにだけ繋ぐ(角の二重を作らない)。直線は同じ歩幅(1:1・1:2・2:1 など)。曲線は歩幅を順に増減(5,2,2,1,1)。
      → 32×32 のマスに整数の頂点と整った傾きだけで枠を置く。枠はゆがめず、中だけを厚塗りにする。
  2 マインクラフトの作法 — Blockbench「Minecraft Style Guide」
      16×16 に収める。中間色の形に、はっきり暗い縁。光は左上。部品は少なく。拡大して細部を足さない(mixel を作らない)。
      → 16×16 のマスに置き、縁は同じ素材の暗い色。細部は置かない。
  3 形の言語とシルエット — Creative Bloq「strong silhouettes」、Proko の講評
      基本図形から組む。大・中・小の配分。左右を揃えない。抜き(すき間・穴)で輪郭を締める。なびく物で動きを入れる。その物らしさを誇張する。
      → 剣は三角、薬瓶は丸、兜は四角を主役にし、大中小・非対称・抜き・なびきを入れる。
  4 実物の寸法 — 刀剣店の採寸、骨董の鍵の採寸、鉱物学の資料、メトロポリタン美術館のバルビュータ、理化学硝子の寸法
      片手剣: 刃 31.5・握り 4.25・柄頭 2・鍔 7(インチ)、刃幅 2 → 先 0.75、樋、鍔は刃の側へ反る。
      鍵: 全長 3 1/8、軸 1 7/8、軸径 1/8、歯 7/16×3/8、持ち手は飾り輪(インチ)。
      水晶: 六角柱、柱面に横の条線、先端は大小の面で片寄る。
      バルビュータ: 高さ 26・幅 19.1(cm)、T 字の開口(目 13.5×2.3、口 9×3.5)、開口の縁に当て金、頂に低い稜線、頬が前へ回る。
      フィレンツェ・フラスコ 1 L: 高さ 21.3・胴径 13.2(cm)、長い首、口に小さな返し。
      → 寸法どおりの比で組む。
  5 アイコンの講評 — Pixel Joint の RPG アイコンの講評、Game Developer「Icon design rules」
      記号でなく物として読めるように。細い物は細く(斧が棍棒に見える・鍵の持ち手が太い)。斜めに置く。枠いっぱいにしない。ハイライトは丸く。
      曲面は脇の影で見せる。影絵にして見分けがつくかで決める。
      → 寸法(4)と誇張(3)の間で下絵を 14 枚ずつ作り、影絵の点数(太さの幅・ほかの物との重なりの少なさ・細すぎる部分の少なさ・枠の占め方)で 1 枚選ぶ。

  python3 tools/item_shape_demo2.py   → tools/preview/item_shapes2.png
"""
import math
import warnings
import os
import sys
from types import SimpleNamespace as NS

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import item_art3 as A                    # noqa: E402
import item_style_demo as D              # noqa: E402
import item_shape_demo as M              # noqa: E402
from item_shape_demo import Big, tones, shine, pick16, X, Y, R, S, N    # noqa: E402

ITEMS = ['sword', 'flask', 'key', 'crystal', 'helm']
warnings.filterwarnings('ignore', message='One of the clusters is empty')


# ---- 大きい板に部品を置く ------------------------------------------------------
class F:
    """部品の座標(u = 物の軸、v = 軸の右)から絵の座標へ。deg は u の向き(90 = 上、45 = 右上)。"""

    def __init__(self, ox, oy, deg, s):
        th = math.radians(deg)
        self.a = (math.cos(th), -math.sin(th))
        self.p = (math.sin(th), math.cos(th))
        self.o, self.deg, self.s = (ox, oy), deg, s
        self.U = ((X - ox) * self.a[0] + (Y - oy) * self.a[1]) / s
        self.V = ((X - ox) * self.p[0] + (Y - oy) * self.p[1]) / s

    def w(self, u, v):
        return (self.o[0] + self.s * (u * self.a[0] + v * self.p[0]), self.o[1] + self.s * (u * self.a[1] + v * self.p[1]))

    def sub(self, u, v, deg=0.0):
        x, y = self.w(u, v)
        return F(x, y, self.deg + deg, self.s)


class Scene:
    def __init__(self):
        self.big = Big()
        self.dot = np.zeros((R, R))

    def add(self, m, h, mat, edge=True):
        if not m.any():
            return
        t, dot = tones(h)
        if edge:
            ring = ndimage.binary_dilation(m, iterations=4) & ~m & (self.big.mat >= 0)
            self.big.tone[ring] = 0
        self.big.put(m, mat, t)
        self.dot[m] = dot[m]

    def bump(self, m, delta):
        m = m & (self.big.mat >= 0) & (self.big.tone > 0)
        self.big.tone[m] = np.clip(self.big.tone[m] + delta, 1, 6)

    def cut(self, m):
        self.big.cut(m)

    def cap(self, f, u0, v0, r0, u1, v1, r1, mat, edge=True):
        x0, y0 = f.w(u0, v0)
        x1, y1 = f.w(u1, v1)
        r0, r1 = max(r0 * f.s, 0.55), max(r1 * f.s, 0.3)
        dx, dy = x1 - x0, y1 - y0
        ll = dx * dx + dy * dy
        t = np.clip(((X - x0) * dx + (Y - y0) * dy) / ll, 0, 1) if ll > 0 else np.zeros_like(X)
        rr = r0 + (r1 - r0) * t
        q = np.hypot(X - (x0 + t * dx), Y - (y0 + t * dy))
        self.add(q < rr, np.sqrt(np.clip(rr * rr - q * q, 0, None)), mat, edge)

    def disc(self, f, u, v, r, mat, dome=1.0, edge=True):
        x, y = f.w(u, v)
        r = max(r * f.s, 0.6)
        q = (X - x) ** 2 + (Y - y) ** 2
        self.add(q < r * r, np.sqrt(np.clip(r * r - q, 0, None)) * dome, mat, edge)

    def ring(self, f, u, v, r, t, mat, edge=True):
        x, y = f.w(u, v)
        r, t = r * f.s, max(t * f.s, 0.6)
        q = np.abs(np.hypot(X - x, Y - y) - r)
        self.add(q < t, np.sqrt(np.clip(t * t - q * q, 0, None)), mat, edge)


# ---- 部品の組み方(寸法の表から。4 と 3 と 5 で同じ組み方を使い、数字だけ変える) ------------
def sword(P):
    def draw(f, sc):
        U, V, s = f.U, f.V, f.s
        pu = -P.grip - P.pom
        if P.ribbon:
            sc.cap(f, pu, 0, 0.55, pu - 2.5, 3.6, 0.5, 'cloth_red')
            sc.cap(f, pu - 2.5, 3.6, 0.5, pu + 1.2, 6.8, 0.15, 'cloth_red')
        sc.cap(f, 0, 0, P.gripw, -P.grip, 0, P.gripw * 0.9, 'leather')
        body = P.blade - P.tip
        w = np.where(U < body, P.w0 + (P.w1 - P.w0) * np.clip(U / body, 0, 1), P.w1 * (P.blade - U) / P.tip)
        w = np.maximum(w, 0.42 / s * (U < P.blade - 0.4))
        m = (U >= 0) & (U <= P.blade) & (np.abs(V) < w)
        sc.add(m, (w - np.abs(V)) * 0.85 * s, 'steel')
        if P.fuller:
            sc.bump(m & (np.abs(V) < np.maximum(w * 0.24, 0.3 / s)) & (U > 0.6) & (U < P.blade * 0.55), -1)
        if P.notch:
            x, y = f.w(P.blade * 0.26, P.w0 * 1.02)
            sc.cut(np.hypot(X - x, Y - y) < P.w0 * 0.42 * s)
        for sg in (-1, 1):
            ln = P.gw / 2 * (1 + P.asym * sg)
            sc.cap(f, 0, 0, P.gt, P.curve, sg * ln, P.gt * 0.75, 'gold', edge=(sg == -1))
            sc.disc(f, P.curve, sg * ln, P.gt * 1.15, 'gold', edge=False)
        sc.disc(f, pu, 0, P.pom, 'gold')
    return -P.grip - 2 * P.pom, P.blade, max(P.gw, 2 * P.w0), draw


def flask(P):
    top = P.br + P.neck

    def draw(f, sc):
        U, V, s = f.U, f.V, f.s
        if P.handle:
            sc.ring(f, P.br * 0.15, P.br * 1.0, P.br * 0.42, 0.5, 'glass')
        cx, cy = f.w(0, 0)
        sc.disc(f, 0, 0, P.br, 'glass')
        ri = (P.br - 0.9 * P.wall) * s
        q = (X - cx) ** 2 + (Y - cy) ** 2
        ly = cy + (1 - 2 * P.level) * ri
        liq = (q < ri * ri) & (Y > ly)
        sc.add(liq, np.sqrt(np.clip(ri * ri - q, 0, None)), 'liq_green', edge=False)
        sc.bump(liq & (Y < ly + 0.75), 1)                  # 液面
        for bu, bv, br in P.bubbles:                       # 泡(大・中・小)
            x, y = f.w(bu, bv)
            sc.bump(liq & (np.hypot(X - x, Y - y) < br * s), 2)
        hw = P.neckw
        g = f.sub(P.br * 0.82, P.off, P.bend)
        m = (g.U >= 0) & (g.U <= top - P.br * 0.82) & (np.abs(g.V) < hw)
        sc.add(m, np.sqrt(np.clip(hw * hw - g.V ** 2, 0, None)) * s, 'glass')
        nl = top - P.br * 0.82
        sc.cap(g, nl, -P.lip, 0.6 / s if P.lip * s < 1 else 0.55, nl, P.lip, 0.55, 'glass')
        cw = P.corkw
        m = (g.U > nl + 0.2) & (g.U < nl + P.cork) & (np.abs(g.V) < cw * (0.85 + 0.25 * (g.U - nl) / P.cork))
        sc.add(m, np.sqrt(np.clip(cw * cw * 1.3 - g.V ** 2, 0, None)) * s, 'cork')
        if P.tag:
            sc.cap(g, nl * 0.75, hw, 0.3, nl * 0.2, hw + 2.6, 0.3, 'string')
            t = g.sub(nl * 0.2, hw + 2.6, -25)
            m = (t.U > -3.4) & (t.U < 0.4) & (np.abs(t.V) < 1.5)
            sc.add(m, np.minimum(1.5 - np.abs(t.V), 0.5) * s, 'paper')
        x, y = cx - 0.42 * P.br * s, cy - 0.40 * P.br * s    # 丸いハイライト(講評: 線でなく丸く)
        sc.bump(np.hypot(X - x, Y - y) < 0.17 * P.br * s, 2)
    return -P.br, top + P.cork, 2 * P.br * (1.25 if P.handle else 1.0), draw


def key(P):
    bc = P.sl / 2 + P.bow_r - P.bow_t

    def draw(f, sc):
        U, V, s = f.U, f.V, f.s
        b0 = -P.sl / 2 + 0.6
        vv = V * P.side
        m = (U > b0) & (U < b0 + P.bit_w) & (vv > 0) & (vv < P.bit_h)
        for k in range(P.notch):                              # 歯の切り欠き(抜き)
            c = b0 + P.bit_w * (k + 1) / (P.notch + 1)
            m &= ~((np.abs(U - c) < P.bit_w * 0.13) & (vv > P.bit_h * 0.5))
        sc.add(m, np.minimum(np.minimum(vv, P.bit_h - vv), 0.6) * s + 0.2, 'gold')
        sc.cap(f, -P.sl / 2 - 0.8, 0, P.shw * 0.8, P.sl / 2, 0, P.shw, 'gold')
        sc.cap(f, P.sl / 2 - P.coll, -P.shw * 2.0, P.shw * 0.7, P.sl / 2 - P.coll, P.shw * 2.0, P.shw * 0.7, 'gold')
        if P.bow == 'ring':
            sc.ring(f, bc, 0, P.bow_r - P.bow_t, P.bow_t, 'gold')
        else:                                                 # 三つ葉(大きい輪 1 + 小さい輪 2、左右で大きさを変える)
            sc.ring(f, bc + P.bow_r * 0.55, 0, P.bow_r * 0.55, P.bow_t, 'gold')
            sc.ring(f, bc - P.bow_r * 0.1, -P.bow_r * 0.62, P.bow_r * 0.42, P.bow_t, 'gold')
            sc.ring(f, bc - P.bow_r * 0.1, P.bow_r * 0.56, P.bow_r * 0.34, P.bow_t, 'gold')
            sc.disc(f, bc + P.bow_r * 0.05, 0, P.bow_t * 1.5, 'ruby')
    ext = P.bow_r * (1.1 if P.bow == 'ring' else 1.25)
    return -P.sl / 2 - 1, bc + ext, max(2 * ext, 2 * P.bit_h), draw


def crystal(P):
    def draw(f, sc):
        s = f.s
        for v, lean, hgt, hw, tip, apex, ridge in P.prisms:
            g = f.sub(0, v, -lean)
            U, V = g.U, g.V
            k = np.clip((U - (hgt - tip)) / tip, 0, 1)
            lo, hi = -hw + (apex + hw) * k, hw + (apex - hw) * k
            m = (U >= -2) & (U <= hgt) & (V > lo) & (V < hi)
            rv = ridge + (apex - ridge) * k
            h = np.where(V < rv, (V - lo) * 1.1, (hi - V) * 0.9) * s - k * tip * 0.55 * s
            sc.add(m, h, P.mat)
            if P.stria:                                       # 柱面の横の条線
                sc.bump(m & (k == 0) & (np.mod(U, P.stria) < 0.3 / s * 1.4) & (V < rv), -1)
        sc.cap(f, -0.6, -P.span, P.rock * 0.8, -0.6, P.span, P.rock * 0.8, 'stone')
        sc.cap(f, -0.2, -P.span * 0.3, P.rock, -0.4, P.span * 0.45, P.rock * 1.1, 'stone', edge=False)
    top = max(h * math.cos(math.radians(l)) for _v, l, h, *_ in P.prisms)
    wide = max(abs(v) + h * abs(math.sin(math.radians(l))) + hw for v, l, h, hw, *_ in P.prisms)
    return -P.rock * 1.6, top, 2 * max(wide, P.span + P.rock), draw


def helm(P):
    H = P.h

    def draw(f, sc):
        U, V, s = f.U, f.V, f.s
        if P.plume:
            sc.cap(f, H - 1, 0, 1.6, H + 3.2, -P.w * 0.18, 2.4, 'cloth_red')
            sc.cap(f, H + 3.2, -P.w * 0.18, 2.4, H + 1.5, -P.w * 0.62, 2.0, 'cloth_red', edge=False)
            sc.cap(f, H + 1.5, -P.w * 0.62, 2.0, H - 5.5, -P.w * 0.86, 0.3, 'cloth_red', edge=False)
        dome = H * P.dome
        prof = np.where(U > H - dome, np.sqrt(np.clip(1 - ((U - (H - dome)) / dome) ** 2, 0, 1)) ** P.sq, 1.0)
        prof = prof + P.flare * np.clip(1 - U / (H * 0.16), 0, 1)
        hw = P.w / 2 * prof
        m = (U >= 0) & (U <= H) & (np.abs(V) < hw)
        h = np.sqrt(np.clip(1 - (V / np.maximum(hw, 1e-3)) ** 2, 0, 1)) * hw * 0.8 * s
        h = h * np.clip((H - U) / (dome * 0.9), 0.05, 1) ** 0.5
        sc.add(m, h, 'steel')
        eu = H * P.eye_u
        mouth = P.mouth_w / 2 + P.widen * np.clip(1 - U / eu, 0, 1)
        op = ((np.abs(U - eu) < P.eye_h / 2) & (np.abs(V) < P.eye_w / 2)) | ((U < eu) & (U > -1) & (np.abs(V) < mouth))
        rim = ndimage.binary_dilation(op, iterations=max(2, int(P.rim * s * S))) & m & ~op
        sc.add(rim, h + 0.25, P.rim_mat, edge=False)
        self_h = -ndimage.gaussian_filter((op & m).astype(float), 3) * 2
        sc.add(op & m, self_h, 'black', edge=False)
        if P.ridge:
            sc.bump(m & (np.abs(V) < 0.45 / s * 1.2) & (U > eu + P.eye_h) & ~rim, 1)
        if P.horn:
            sc.cap(f, H * 0.62, P.w * 0.44, 1.5, H * 1.0, P.w * 0.72, 0.25, 'ivory')
    return 0, H + (4 if P.plume else 0), P.w * (1 + 2 * P.flare) * (1.25 if P.plume else 1.0), draw


BUILD = {'sword': sword, 'flask': flask, 'key': key, 'crystal': crystal, 'helm': helm}

# 4 実物の寸法(剣 = インチ、鍵 = 1/16 インチ、薬瓶・兜 = cm、水晶 = 比)
REAL = {
    'sword': NS(blade=31.5, tip=2.2, w0=1.0, w1=0.42, grip=4.25, gripw=0.55, pom=1.0, gw=7.0, gt=0.32, curve=0.55, asym=0.0,
                fuller=True, ribbon=False, notch=False, deg=45),
    'flask': NS(br=6.6, wall=0.5, neck=8.1, neckw=1.7, lip=2.1, cork=2.0, corkw=1.5, level=0.55, off=0.0, bend=0.0, bubbles=[],
                handle=False, tag=False, deg=90),
    'key': NS(sl=30.0, shw=1.0, bow_r=8.0, bow_t=1.6, bow='ring', bit_w=7.0, bit_h=6.0, notch=1, coll=3.0, side=1, deg=45),      # 1/16 インチ
    'crystal': NS(prisms=[(-3.2, -22, 9.5, 1.1, 1.7, -0.35, 0.3), (3.4, 26, 8.0, 1.0, 1.5, 0.3, 0.25), (0, 0, 14.0, 1.75, 2.6, 0.5, 0.45)],
                  mat='ice', stria=1.25, span=4.6, rock=1.1, deg=90),
    'helm': NS(h=26.0, w=19.1, dome=0.42, sq=0.62, flare=0.045, eye_u=0.56, eye_w=13.5, eye_h=2.3, mouth_w=3.5, widen=1.0, rim=0.7,
               rim_mat='iron_dark', ridge=True, plume=False, horn=False, deg=90),
}
# 3 形の言語(主役の図形・大中小・非対称・抜き・なびき・誇張)
SHAPE = {
    'sword': NS(blade=20.0, tip=7.5, w0=2.6, w1=3.9, grip=4.6, gripw=0.85, pom=1.5, gw=8.5, gt=0.95, curve=1.5, asym=0.38,
                fuller=True, ribbon=True, notch=True, deg=48),
    'flask': NS(br=8.2, wall=0.7, neck=3.4, neckw=1.7, lip=2.7, cork=3.0, corkw=2.3, level=0.62, off=1.6, bend=-14.0,
                bubbles=[(1.5, -2.6, 1.7), (3.6, 1.4, 1.0), (-0.6, 3.6, 0.55)], handle=False, tag=True, deg=80),
    'key': NS(sl=18.5, shw=1.4, bow_r=10.0, bow_t=1.4, bow='trefoil', bit_w=8.0, bit_h=9.0, notch=2, coll=2.6, side=1, deg=42),
    'crystal': NS(prisms=[(-4.6, -30, 11.5, 2.2, 4.4, -0.8, 0.5), (6.4, 40, 6.5, 1.3, 2.6, 0.5, 0.3), (1.0, 7, 19.0, 3.7, 7.5, 1.3, 0.9)],
                  mat='ice', stria=0, span=5.4, rock=1.3, deg=90),
    'helm': NS(h=24.0, w=25.0, dome=0.30, sq=0.42, flare=0.07, eye_u=0.50, eye_w=18.0, eye_h=3.6, mouth_w=3.4, widen=2.4, rim=0.75,
               rim_mat='brass', ridge=True, plume=True, horn=False, deg=90),
}


def place(name, P, fill=0.94):
    u0, u1, wd, draw = BUILD[name](P)
    th = math.radians(P.deg)
    ln = u1 - u0
    bw = ln * abs(math.cos(th)) + wd * abs(math.sin(th))
    bh = ln * abs(math.sin(th)) + wd * abs(math.cos(th))
    s = 27.0 * fill / max(bw, bh)
    for _ in range(3):
        a = (math.cos(th), -math.sin(th))
        mid = (u0 + u1) / 2
        f = F(16 - s * mid * a[0], 16 - s * mid * a[1], P.deg, s)
        sc = Scene()
        draw(f, sc)
        ys, xs = np.nonzero(sc.big.mat >= 0)
        size = (max(xs.max() - xs.min(), ys.max() - ys.min()) + 1) / S
        if abs(size - 28.0 * fill) < 0.6:          # 縁の分を残して、枠に対する大きさを揃える
            break
        s *= 28.0 * fill / size
    dx = int(round(R / 2 - (xs.min() + xs.max() + 1) / 2))
    dy = int(round(R / 2 - (ys.min() + ys.max() + 1) / 2))
    for arr in ('mat', 'tone'):
        setattr(sc.big, arr, ndimage.shift(getattr(sc.big, arr), (dy, dx), order=0, cval=-1 if arr == 'mat' else 0))
    sc.dot = ndimage.shift(sc.dot, (dy, dx), order=0)
    return sc


def finish(sc, key_):
    shine(sc.big, sc.dot)
    return D.paint_big(sc.big.rgba(seam=False), key_, pick16)


# ---- 5 講評の指摘から: 下絵をたくさん作り、影絵で選ぶ ------------------------------
def lerp_params(a, b, t, rnd):
    out = {}
    for k, va in vars(a).items():
        vb = getattr(b, k)
        tt = float(np.clip(t + rnd.uniform(-0.18, 0.18), 0, 1))
        if isinstance(va, bool) or isinstance(va, str) or k in ('notch', 'side'):
            out[k] = vb if rnd.rand() < t else va
        elif isinstance(va, (int, float)):
            out[k] = va + (vb - va) * tt
        elif k == 'prisms':
            out[k] = [tuple(x + (y - x) * tt for x, y in zip(pa, pb)) for pa, pb in zip(va, vb)]
        else:
            out[k] = vb if rnd.rand() < t else va
    return NS(**out)


def score(mask, others):
    edt = ndimage.distance_transform_edt(mask) / S
    inner = edt[mask]
    spread = np.percentile(inner, 92) / max(np.percentile(inner, 35), 0.2)      # 太い所と細い所の幅(大・中・小)
    thin = float((inner < 0.45).mean())                                          # 細すぎて消える部分
    ys, xs = np.nonzero(mask)
    occ = max(xs.max() - xs.min(), ys.max() - ys.min()) / R                      # 枠の占め方(いっぱいにしない)
    over = max((mask & o).sum() / max((mask | o).sum(), 1) for o in others) if others else 0.0
    return min(spread, 6) * 0.35 + (1 - over) * 2.0 - thin * 2.5 - abs(occ - 0.80) * 3.0


def thumbnails(n=14):
    rnd = np.random.RandomState(20261117)
    ref = {k: place(k, REAL[k]).big.mat >= 0 for k in ITEMS}
    picks = {}
    for name in ITEMS:
        a, b = REAL[name], SHAPE[name]
        best = None
        for _ in range(n):
            P = lerp_params(a, b, rnd.uniform(0.25, 0.85), rnd)
            if name in ('sword', 'key'):                      # 講評: 縦でなく斜めに置く
                P.deg = 45 + rnd.uniform(-9, 9)
            else:
                P.deg = 90 + rnd.uniform(-16, 16)
            if name == 'flask':
                P.bubbles = b.bubbles
            sc = place(name, P, fill=rnd.uniform(0.74, 0.90))
            sc_ = score(sc.big.mat >= 0, [m for k, m in ref.items() if k != name])
            if best is None or sc_ > best[0]:
                best = (sc_, sc)
        picks[name] = best[1]
    return picks


# ---- 1・2 マスに直に置く(枠はゆがめない。中だけ厚塗り) ---------------------------
class Grid:
    def __init__(self, n):
        self.n = n
        self.names = []
        self.im = Image.new('L', (n, n), 0)
        self.d = ImageDraw.Draw(self.im)

    def i(self, mat):
        if mat not in self.names:
            self.names.append(mat)
        return self.names.index(mat) + 1

    def poly(self, pts, mat):
        self.d.polygon(pts, fill=self.i(mat) if mat else 0)

    def rect(self, x0, y0, x1, y1, mat):
        self.d.rectangle((x0, y0, x1, y1), fill=self.i(mat) if mat else 0)

    def circ(self, cx, cy, r, mat, half=None):
        """中点円(歩幅が順に増減する円)。half='low' は下半分だけ。"""
        v = self.i(mat) if mat else 0
        for y in range(self.n):
            for x in range(self.n):
                if (x - cx) ** 2 + (y - cy) ** 2 <= r * r + r * 0.6 and (half is None or y >= cy + half):
                    self.im.putpixel((x, y), v)

    def text(self, rows, legend):
        for y, row in enumerate(rows.strip('\n').split('\n')):
            for x, c in enumerate(row.ljust(self.n, '.')[:self.n]):
                if c != '.':
                    self.im.putpixel((x, y), self.i(legend[c]))

    def array(self):
        return np.array(self.im).astype(int) - 1


def crisp(g, key_):
    Mg = g.array()
    n = g.n
    k = R // n
    up = np.kron(Mg, np.ones((k, k), int))
    filled = up >= 0
    big = Big()
    h = ndimage.gaussian_filter(filled.astype(float), 1.5 * S * (32 / n) ** 0.5) * 3.3
    for i, nm in enumerate(g.names):
        h += ndimage.gaussian_filter((up == i).astype(float), 0.6 * S) * (-0.7 if nm in ('black',) or nm.startswith('liq') else 0.9)
    t, dot = tones(h)
    for i, nm in enumerate(g.names):
        big.put(up == i, nm, t)
    shine(big, dot)
    small = np.asarray(D.paint_big(big.rgba(seam=False, ring=False), key_, pick16, warp=0.0)).astype(float)
    if n == 16:                                             # 16×16 へ(2×2 の平均)
        a = small.reshape(16, 2, 16, 2, 4)
        al = a[..., 3:4]
        rgb = (a[..., :3] * al).sum((1, 3)) / np.maximum(al.sum((1, 3)), 1)
        small = np.dstack([rgb, np.where(al.sum((1, 3))[..., 0] > 255, 255, 0)])
    ok = small[..., 3] > 0
    _d, (iy, ix) = ndimage.distance_transform_edt(~ok, return_indices=True)
    small = small[iy, ix]                                   # 枠の中で塗り残した所は隣の色
    out = np.zeros((n, n, 4), np.uint8)
    inside = Mg >= 0
    pad = np.pad(Mg, 1, constant_values=-1)
    for y in range(n):
        for x in range(n):
            m = Mg[y, x]
            if m < 0:
                continue
            nb = [pad[y, x + 1], pad[y + 2, x + 1], pad[y + 1, x], pad[y + 1, x + 2]]      # 上下左右だけを見る(斜めにだけ繋がる 1 マスの縁)
            rp = A.ramp(g.names[m])
            c = small[y, x, :3]
            if min(nb) < 0:
                c = np.array(rp[0]) * 0.8 + c * 0.2
            elif any(v != m and v > m for v in nb):
                c = np.array(rp[1]) * 0.6 + c * 0.4
            out[y, x] = tuple(int(v) for v in c) + (255,)
    out[~inside] = 0
    if n == 16:
        out = np.kron(out, np.ones((2, 2, 1), np.uint8))
    return out


LEG = {'s': 'steel', 'g': 'gold', 'l': 'leather', 'c': 'cork', 'G': 'glass', 'L': 'liq_green', 'i': 'ice', 't': 'stone', 'r': 'cloth_red',
       'b': 'brass', 'k': 'black'}
MC16 = {
    'sword': """
.............sss
............ssss
...........ssss.
..........ssss..
.........ssss...
........ssss....
.......ssss.....
..gg..ssss......
..ggg.sss.......
...gggss........
....ggg.........
...llggg........
..lll.ggg.......
.gll...gg.......
ggg.............
gg..............""",
    'flask': """
......cccc......
......cccc......
.....GGGGGG.....
......GGGG......
......GGGG......
......GGGG......
.....GGGGGG.....
...GGGGGGGGGG...
..GGGLLLLLLGGG..
..GGLLLLLLLLGG..
..GLLLLLLLLLLG..
..GLLLLLLLLLLG..
..GGLLLLLLLLGG..
..GGGLLLLLLGGG..
...GGGGGGGGGG...
.....GGGGGG.....""",
    'key': """
..ggggg.........
.ggggggg........
ggg...ggg.......
gg.....gg.......
gg.....gg.......
gg.....gg.......
ggg...ggg.......
.gggggggg.......
..gggggggg......
.......gggg.....
........gggg....
.........gggg...
.......gg.gggg..
.......ggg.gggg.
.........gg.ggg.
.........gg..g..""",
    'crystal': """
.......ii.......
......iiii......
......iiii......
.....iiiiii.....
.....iiiiii.....
..i..iiiiii..i..
.iii.iiiiii.iii.
.iii.iiiiii.iii.
.iiiiiiiiiiiiii.
.iiiiiiiiiiiiii.
..iiiiiiiiiiii..
..iiiiiiiiiiii..
.ttiiiiiiiiiitt.
tttttiiiiiittttt
tttttttttttttttt
.tttttttttttttt.""",
    'helm': """
.....ssssss.....
....ssssssss....
...ssssssssss...
..ssssssssssss..
..ssssssssssss..
..ssssssssssss..
..sbbbbbbbbbbs..
..sbkkkkkkkkbs..
..sbbbbkkbbbbs..
..ssssbkkbssss..
..ssssbkkbssss..
..ssssbkkbssss..
..ssssbkkbssss..
..ssssbkkbssss..
..sssbbkkbbsss..
................""",
}


def pixel32(name):
    g = Grid(32)
    if name == 'sword':            # 傾きは 1:1 と 1:4 だけ
        g.poly([(8, 21), (10, 23), (6, 27), (4, 25)], 'leather')
        g.poly([(29, 2), (25, 3), (9, 19), (12, 22), (28, 6)], 'steel')
        g.poly([(6, 18), (8, 16), (15, 23), (13, 25)], 'gold')
        g.circ(4, 27, 2, 'gold')
    elif name == 'flask':
        g.circ(16, 20, 9, 'glass')
        g.circ(16, 20, 7, 'liq_green', half=-2)
        g.rect(13, 5, 18, 12, 'glass')
        g.rect(12, 4, 19, 5, 'glass')
        g.rect(14, 1, 17, 3, 'cork')
    elif name == 'key':            # 軸・歯・つばは 1:1 だけ、輪は中点円
        g.poly([(19, 21), (21, 23), (18, 26), (16, 24)], 'gold')
        g.poly([(23, 25), (25, 27), (22, 30), (20, 28)], 'gold')
        g.poly([(11, 13), (13, 11), (28, 26), (26, 28)], 'gold')
        g.poly([(11, 15), (15, 11), (16, 12), (12, 16)], 'gold')
        g.circ(8, 8, 6, 'gold')
        g.circ(8, 8, 3, None)
    elif name == 'crystal':        # 傾きは 1:2・1:3・1:4 だけ
        g.poly([(2, 27), (5, 15), (6, 11), (9, 17), (11, 25), (11, 27)], 'ice')
        g.poly([(30, 27), (28, 19), (27, 15), (24, 21), (22, 27)], 'ice')
        g.poly([(15, 1), (20, 11), (20, 27), (12, 27), (12, 7)], 'ice')
        g.poly([(1, 27), (30, 27), (28, 30), (3, 30)], 'stone')
    elif name == 'helm':
        g.circ(15.5, 12, 10, 'steel')
        g.rect(5, 12, 26, 26, 'steel')
        g.poly([(5, 26), (26, 26), (28, 29), (3, 29)], 'steel')
        g.rect(8, 12, 23, 16, 'brass')
        g.poly([(13, 16), (18, 16), (19, 29), (12, 29)], 'brass')
        g.rect(9, 13, 22, 15, 'black')
        g.poly([(14, 15), (17, 15), (18, 29), (13, 29)], 'black')
        g.rect(15, 2, 16, 11, 'steel')
    return g


def mc16(name):
    g = Grid(16)
    g.text(MC16[name], LEG)
    return g


def main():
    os.makedirs(A.PREVIEW, exist_ok=True)
    picks = thumbnails()
    rows = [
        ('1', lambda n: crisp(pixel32(n), 'px' + n)),
        ('2', lambda n: crisp(mc16(n), 'mc' + n)),
        ('3', lambda n: finish(place(n, SHAPE[n]), 'sh' + n)),
        ('4', lambda n: finish(place(n, REAL[n]), 're' + n)),
        ('5', lambda n: finish(picks[n], 'th' + n)),
    ]
    K, P = 5, 10
    W = N * K + P
    sheet = Image.new('RGBA', (len(ITEMS) * W + P + 14, len(rows) * W + P), (150, 148, 150, 255))
    d = ImageDraw.Draw(sheet)
    for j, (lab, fn) in enumerate(rows):
        d.text((4, P + j * W + N * K // 2 - 5), lab, fill=(20, 20, 24, 255))
        for i, n in enumerate(ITEMS):
            im = Image.fromarray(np.asarray(fn(n), np.uint8), 'RGBA').resize((N * K, N * K), Image.NEAREST)
            sheet.alpha_composite(im, (14 + P + i * W, P + j * W))
    sheet.save(os.path.join(A.PREVIEW, 'item_shapes2.png'))
    print('item_shapes2.png')


if __name__ == '__main__':
    main()
