#!/usr/bin/env python3
"""アイテムの形の作り方の試し その 3(依頼者の指示 2026-11-17「3 と 4 の例をもう少し、3 と 4 を組み合わせた例も」)。
item_shape_demo2 の 3(形の言語)と 4(実物の寸法)を、新しい 5 品(牙・指輪・本・巻物・ランタン)で作り、3+4 の組み合わせを 10 品で作る。
塗りは 4(厚塗りを縮める)のまま。MOD の絵は変えない。

調べた寸法と構造(4 で使う。考え方だけを借りる):
  牙     — 犬科の犬歯は反った円錐で断面は楕円(Soukup ほか 2023)。歯根は歯冠より長い。
  指輪   — 一粒石の指輪: 輪(シャンク)幅 1.6〜2.5 mm、石座(ヘッド)に爪 4〜6 本、肩(各宝飾店の用語集)。内径 17 mm・石 8 mm は一般的な値。
  本     — 中世の製本: 木の表紙板、背に盛り上がった綴じ帯(3 本前後)、真鍮の留め金、四隅と中央の鋲(Guild of Book Workers、Book Riot ほか)。
  巻物   — 巻いたパピルス: 高さ 15.9 cm・太さ 3.2 cm、芯棒(ウンビリクス)に巻き、紐で縛り封をする(フィッツウィリアム美術館 E.80.1926、ハーバード Medieval Scrolls)。
  ランタン — ディーツのハリケーンランタン: 高さ 12 1/4・幅 8 1/4 インチ、火屋 下径 3 3/8・上径 2 3/4・高さ 6 3/4 インチ、油壺・側管・半円の提げ手・金網。

3+4 の組み合わせ方: 部品と細部は実物のまま残し(樋・条線・当て金・綴じ帯など)、寸法の比は 3 と 4 の中間、3 の足し物(なびき・抜き・非対称)も入れる。

3+5 の組み合わせ方(依頼者の指示「3 と 5 がいい。3 と 5 の組み合わせ」): 3(形の言語)の寸法を土台に、5(講評の指摘)のやり方を掛ける。
  下絵を 16 枚ずつ作り(寸法は 3 寄りで少しずつ揺らす)、長い物は斜めに置き、枠いっぱいにせず、影絵の点数で 1 枚選ぶ。

  python3 tools/item_shape_demo3.py   → tools/preview/item_shapes3.png、item_shapes35.png
"""
import math
import os
import sys
from types import SimpleNamespace as NS

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import item_art3 as A                    # noqa: E402
import item_shape_demo2 as M2            # noqa: E402
from item_shape_demo2 import Scene, place, finish, X, Y, R, S, N    # noqa: E402

OLD = ['sword', 'flask', 'key', 'crystal', 'helm']
NEW = ['fang', 'ring', 'book', 'scroll', 'lantern']


def tube(sc, f, pts, mat, edge=True):
    d = np.full((R, R), 99.0)
    hh = np.zeros((R, R))
    for u, v, r in pts:
        x, y = f.w(u, v)
        rr = max(r * f.s, 0.3)
        q = (X - x) ** 2 + (Y - y) ** 2
        d = np.minimum(d, np.sqrt(q) - rr)
        hh = np.maximum(hh, np.sqrt(np.clip(rr * rr - q, 0, None)))
    sc.add(d < 0, hh, mat, edge)


def cyl(v, hw, s, k=0.85):
    return np.sqrt(np.clip(1 - (v / np.maximum(hw, 1e-3)) ** 2, 0, 1)) * hw * k * s


def fang(P):
    lt = P.crown + P.root
    rc = lt / max(math.radians(P.bend), 1e-3)

    def pt(t):
        a = (t - lt / 2) / rc
        return rc * math.sin(a), rc * (1 - math.cos(a)), a

    def rad(t):
        if t < P.root:
            return P.rend + (P.r - P.rend) * (t / P.root) ** 0.7
        return max(P.r * (1 - ((t - P.root) / P.crown) ** P.pw), 0.05)

    def draw(f, sc):
        if P.cord:                                           # なびく紐(後ろ)
            u, v, a = pt(P.root * 0.5)
            sc.cap(f, u, v, 0.6, u - 5.5, v - P.r - 5.0, 0.5, 'leather')
            sc.cap(f, u, v, 0.6, u + 1.0, v - P.r - 7.5, 0.4, 'leather', edge=False)
        tube(sc, f, [(pt(t)[0], pt(t)[1], rad(t)) for t in np.linspace(0, P.root, 26)], 'horn')
        tube(sc, f, [(pt(t)[0], pt(t)[1], rad(t)) for t in np.linspace(P.root * 0.97, lt, 64)], 'ivory')
        if P.cord:
            for k in (0.36, 0.52, 0.68):
                u, v, a = pt(P.root * k)
                r = rad(P.root * k) * 1.02
                sc.cap(f, u + math.sin(a) * r, v - math.cos(a) * r, 0.75, u - math.sin(a) * r, v + math.cos(a) * r, 0.75, 'leather', edge=False)
        if P.chip:                                           # 欠け(抜き)
            u, v, a = pt(P.root + P.crown * 0.22)
            r = rad(P.root + P.crown * 0.22)
            x, y = f.w(u - math.sin(a) * r * 1.15, v + math.cos(a) * r * 1.15)
            sc.cut(np.hypot(X - x, Y - y) < r * 0.5 * f.s)
    sag = rc * (1 - math.cos(math.radians(P.bend) / 2))
    return pt(0)[0] - P.rend, pt(lt)[0], sag + 2 * P.r, draw


def gem(sc, f, u, v, a, b, tilt, table, mat):
    g = f.sub(u, v, tilt)
    e = np.abs(g.U) / a + np.abs(g.V) / b
    m = (e < 1) & (g.U < a * table)
    sc.add(m, np.minimum(1 - e, 1 - min(table, 0.99) * 0.75) * min(a, b) * 1.5 * f.s, mat)
    return g


def ring(P):
    ru = P.r * P.squash

    def draw(f, sc):
        U, V, s = f.U, f.V, f.s
        q = np.sqrt((U / ru) ** 2 + (V / P.r) ** 2)
        dd = np.abs(q - 1) * min(ru, P.r)
        t = np.maximum(P.t * (1 + P.taper * np.clip(U / ru, -1, 1)), 0.5 / s)
        sc.add(dd < t, np.sqrt(np.clip(t * t - dd * dd, 0, None)) * s, 'gold')
        sc.bump((dd < t) & (q < 1) & (U > 0), -1)             # 輪の内側(奥)は暗く
        for ang, size in P.sides:                            # 脇石(中・小)
            a = math.radians(ang)
            gem(sc, f, ru * math.cos(a) * 1.05, P.r * math.sin(a) * 1.05, size * 0.8, size, -ang, 1.0, P.side_mat)
        hu = ru + P.t * 0.4
        m = (U > hu - 0.4) & (U < hu + P.head) & (np.abs(V - P.goff * 0.5) < P.gem * (0.42 + 0.4 * (U - hu) / P.head))
        sc.add(m, np.minimum((U - hu + 0.4), 0.8) * s * 0.6 + 0.3, 'gold')
        gu = hu + P.head + P.gem * P.ga * (0.55 if P.table >= 1 else 0.2)
        g = gem(sc, f, gu, P.goff, P.gem * P.ga, P.gem, P.gtilt, P.table, P.gem_mat)
        for sg in (-1, 1):                                    # 爪
            sc.cap(g, -P.gem * P.ga * 0.55, sg * P.gem * 0.55, 0.4, P.gem * P.ga * 0.05, sg * P.gem * 0.9, 0.3, 'gold', edge=False)
        if P.sparkle:
            x, y = g.w(P.gem * P.ga * 0.25, -P.gem * 0.3)
            sc.bump(np.hypot(X - x, Y - y) < P.gem * 0.16 * s, 2)
    return -ru - P.t, ru + P.t + P.head + P.gem * P.ga * 1.6, 2 * max(P.r + P.t, P.gem), draw


def book(P):
    H, W, T = P.h, P.w, P.t

    def draw(f, sc):
        U, V, s = f.U, f.V, f.s
        du, dv = -T * 0.75, T * 0.45
        if P.ribbon:                                         # しおり紐(なびく)
            sc.cap(f, -H / 2 + du + 1, W * 0.12, 0.8, -H / 2 + du - 3.6, W * 0.2, 0.75, 'cloth_red')
            sc.cap(f, -H / 2 + du - 3.6, W * 0.2, 0.75, -H / 2 + du - 5.4, W * 0.02, 0.2, 'cloth_red', edge=False)
        back = (U > -H / 2 + du - 0.5) & (U < H / 2 + du) & (V > -W / 2 + dv) & (V < W / 2 + dv + 0.5)
        sc.add(back, np.full((R, R), 0.3), P.cover)           # 裏表紙の縁
        pg = (U > -H / 2 + du + 0.4) & (U < H / 2 + du - 0.8) & (V > -W / 2 + dv) & (V < W / 2 + dv - 0.5)
        sc.add(pg, 0.25 * s * (np.clip(V - W / 2, 0, None) + np.clip(-H / 2 - U, 0, None)) * 0.1 + 0.3, 'paper', edge=False)
        sc.bump(pg & (U < -H / 2) & (np.mod(U * 1.1, 1.0) < 0.38), -1)       # 小口の紙の筋
        sc.bump(pg & (U >= -H / 2) & (V > W / 2) & (np.mod(V * 1.1, 1.0) < 0.38), -1)
        cv = (np.abs(U) < H / 2) & (np.abs(V) < W / 2)
        sc.add(cv, np.minimum(np.minimum(H / 2 - np.abs(U), W / 2 - np.abs(V)), 0.8) * s * 0.9 + 0.5, P.cover)
        v0 = -W / 2
        sp = (np.abs(U) < H / 2) & (V >= v0) & (V < v0 + P.spine)
        sc.bump(sp, -1)                                       # 背
        for k in range(int(round(P.bands))):                 # 綴じ帯
            uc = -H / 2 + H * (k + 1) / (round(P.bands) + 1)
            sc.bump(sp & (np.abs(U - uc) < max(0.55, 0.45 / s)), 2)
        ins = P.inset
        outer = (np.abs(U) < H / 2 - ins) & (V > v0 + P.spine + ins) & (V < W / 2 - ins)
        inner = (np.abs(U) < H / 2 - ins - max(0.5, 0.4 / s)) & (V > v0 + P.spine + ins + max(0.5, 0.4 / s)) & (V < W / 2 - ins - max(0.5, 0.4 / s))
        sc.bump(outer & ~inner, -1)                           # 型押しの枠
        cc = P.spine / 2
        for bu in (-1, 1):
            for bv in (-1, 1):
                sc.disc(f, bu * (H / 2 - P.boss * 1.3), cc + bv * (W / 2 - cc - P.boss * 1.3), P.boss, 'brass', edge=False)
        if P.cmat == 'brass':
            sc.disc(f, 0, cc, P.cboss, 'brass', edge=False)
        else:
            gem(sc, f, 0, cc, P.cboss * 1.15, P.cboss * 0.85, 0, 1.0, P.cmat)
        for uc in P.clasps:                                   # 留め金
            m = (np.abs(U - uc) < P.claspw) & (V > W / 2 - P.clasp) & (V < W / 2 + dv * 0.7)
            sc.add(m, np.minimum(P.claspw - np.abs(U - uc), 0.5) * s + 0.3, 'brass')
    return -H / 2 - T * 0.75 - (5 if P.ribbon else 0), H / 2, W + T * 0.5, draw


def scroll(P):
    L, r = P.l, P.r

    def draw(f, sc):
        U, V, s = f.U, f.V, f.s
        if P.sheet > 0:                                      # ほどけた紙(なびく)
            end = P.sheet + 0.7 * np.sin(U * 1.1)
            m = (np.abs(U) < L / 2 - 0.7) & (V > 0) & (V < end)
            sc.add(m, 0.5 * np.sin(V * 0.75) * s * 0.7 + 0.4, 'paper')
            sc.bump(m & (np.mod(V, 1.9) < 0.5) & (np.abs(U) < L / 2 - 2.2) & (V > r + 1.0) & (V < P.sheet - 1.4), -1)
            sc.cap(f, -L / 2 + 0.9, P.sheet, 1.0, L / 2 - 0.9, P.sheet, 1.0, 'paper')
        sc.cap(f, -L / 2 - P.rod, 0, P.rodr, L / 2 + P.rod, 0, P.rodr, P.rodmat)
        for sg in (-1, 1):
            sc.disc(f, sg * (L / 2 + P.rod), 0, P.knob, P.rodmat)
        m = (np.abs(U) < L / 2) & (np.abs(V) < r)
        sc.add(m, np.sqrt(np.clip(r * r - V * V, 0, None)) * s, 'paper')
        sc.bump(m & (np.abs(V - r * 0.45) < max(0.25, 0.3 / s)), -1)      # 巻き終わりの端
        sc.bump(m & (L / 2 - np.abs(U) < max(0.5, 0.45 / s)), -1)        # 両端の巻き目
        if P.tails:
            sc.cap(f, P.tieu, r * 0.6, 0.7, P.tieu - 2.2, r + 4.2, 0.6, 'cloth_red')
            sc.cap(f, P.tieu, r * 0.6, 0.7, P.tieu + 2.4, r + 3.2, 0.5, 'cloth_red', edge=False)
        if P.tie > 0:
            rr = r + 0.3
            m = (np.abs(U - P.tieu) < max(P.tie, 0.5 / s)) & (np.abs(V) < rr)
            sc.add(m, np.sqrt(np.clip(rr * rr - V * V, 0, None)) * s, P.tiemat)
        if P.seal > 0:
            sc.disc(f, P.tieu, r * 0.15, P.seal, P.sealmat, dome=0.5)
    return -L / 2 - P.rod - P.knob, L / 2 + P.rod + P.knob, max(2 * r, 2 * P.knob, r + P.sheet + 1.2), draw


def lantern(P):
    g0 = P.fh + P.bh
    g1 = g0 + P.gh
    top = g1 + P.ch
    bc = g1 + P.ch * 0.5

    def draw(f, sc):
        U, V, s = f.U, f.V, f.s
        q = np.hypot(U - bc, V)
        bt = max(0.55, 0.75 / s)
        sc.add((np.abs(q - P.bail) < bt) & (U > bc - 0.4), np.sqrt(np.clip(bt * bt - (q - P.bail) ** 2, 0, None)) * s, 'iron_dark')   # 提げ手
        if P.hookring:
            sc.ring(f, bc + P.bail + 1.1, 0, 1.1, 0.4, 'brass')
        if P.tubes:                                          # 側管
            for sg in (-1, 1):
                pts = [(g1 + P.ch * 0.5, sg * P.cw * 0.35), (g1 - 0.6, sg * P.tx), (P.fh + 1.2, sg * P.tx), (P.fh * 0.7, sg * P.fw * 0.42)]
                for (a0, b0), (a1, b1) in zip(pts, pts[1:]):
                    sc.cap(f, a0, b0, 0.5, a1, b1, 0.5, 'iron', edge=False)
        fw = P.fw / 2 * (1 - 0.3 * np.clip(U / P.fh, 0, 1) ** 3)
        sc.add((U >= 0) & (U < P.fh) & (np.abs(V) < fw), cyl(V, fw, s, 0.7), 'iron')                # 油壺
        sc.add((U >= P.fh - 0.1) & (U < g0 + 0.2) & (np.abs(V) < P.bw / 2), cyl(V, P.bw / 2, s), 'brass')
        k = np.clip((U - g0) / P.gh, 0, 1)
        gw = (P.gb + (P.gt - P.gb) * k) / 2 + P.bulge * np.sin(np.pi * k) ** 0.8
        glob = (U >= g0) & (U <= g1) & (np.abs(V) < gw)
        sc.add(glob, cyl(V, gw, s), 'lantern')                # 火屋
        fu = g0 + P.gh * 0.22
        fk = np.clip((U - fu) / (P.flame * 2.0), 0, 1)
        fl = (U > fu) & (U < fu + P.flame * 2.0) & (np.abs(V) < P.flame * 0.6 * np.sin(np.pi * fk ** 0.6) ** 0.9)
        sc.add(fl, np.full((R, R), 0.5) + 0.2 * (1 - fk) * s, 'fire', edge=False)
        sc.bump(fl & (np.abs(V) < P.flame * 0.25) & (fk < 0.55), 2)
        if P.cage:                                           # 金網
            w = max(0.22, 0.3 / s)
            sc.bump(glob & ((np.abs(U - (g0 + P.gh * 0.36)) < w) | (np.abs(U - (g0 + P.gh * 0.7)) < w)) & ~fl, -2)
        k2 = np.clip((U - g1) / P.ch, 0, 1)
        cw = P.cw / 2 * (1 - k2 ** P.cpw * (1 - P.ctop))
        sc.add((U >= g1 - 0.25) & (U <= top) & (np.abs(V) < cw), cyl(V, np.maximum(cw, 0.3), s), 'iron')
        if P.finial > 0:
            sc.cap(f, top - 0.3, 0, 0.75, top + P.finial, 0, 0.15, 'brass')
    return 0, bc + P.bail + (2.4 if P.hookring else 0.4), max(P.fw, 2 * P.bail + 1, 2 * P.tx + 1 if P.tubes else 0), draw


M2.BUILD.update({'fang': fang, 'ring': ring, 'book': book, 'scroll': scroll, 'lantern': lantern})

# 4 実物の寸法(牙・指輪 = mm、本・巻物 = cm、ランタン = インチ)
M2.REAL.update({
    'fang': NS(crown=26.0, root=38.0, r=6.3, rend=3.6, bend=40.0, pw=1.5, cord=False, chip=False, deg=52),
    'ring': NS(r=9.4, squash=0.86, t=0.95, taper=-0.2, head=2.6, gem=4.0, ga=0.62, table=0.45, goff=0.0, gtilt=0.0, sides=[], side_mat='sapphire',
               gem_mat='ruby', sparkle=False, deg=62),
    'book': NS(h=29.0, w=21.0, t=6.0, spine=2.6, bands=3, boss=1.2, cboss=1.5, cmat='brass', inset=2.6, clasps=[-7.0, 7.0], clasp=5.5, claspw=0.9,
               cover='leather', ribbon=False, deg=78),
    'scroll': NS(l=15.9, r=1.6, rod=1.2, rodr=0.5, knob=0.8, rodmat='wood', tie=0.5, tieu=0.0, tiemat='string', seal=1.1, sealmat='clay', sheet=0.0,
                 tails=False, deg=40),
    'lantern': NS(fh=2.3, bh=0.9, gh=6.75, ch=2.3, fw=5.6, bw=2.6, gb=3.375, gt=2.75, bulge=0.9, cw=3.4, cpw=1.5, ctop=0.45, tx=3.9, bail=4.0,
                  flame=1.2, cage=True, tubes=True, finial=0.0, hookring=False, deg=90),
})
# 3 形の言語(牙 = 三角と弧、指輪 = 丸、本 = 四角、巻物 = 丸と流れ、ランタン = 丸と三角屋根)
M2.SHAPE.update({
    'fang': NS(crown=46.0, root=14.0, r=9.4, rend=6.8, bend=82.0, pw=1.25, cord=True, chip=True, deg=58),
    'ring': NS(r=8.0, squash=0.74, t=1.9, taper=0.35, head=1.6, gem=6.4, ga=0.95, table=1.0, goff=0.9, gtilt=12.0, sides=[(40, 2.0), (-64, 1.25)],
               side_mat='sapphire', gem_mat='ruby', sparkle=True, deg=64),
    'book': NS(h=25.0, w=23.0, t=10.0, spine=4.0, bands=2, boss=1.5, cboss=3.6, cmat='sapphire', inset=2.8, clasps=[-2.5], clasp=8.0, claspw=1.4,
               cover='cloth_blue', ribbon=True, deg=68),
    'scroll': NS(l=13.0, r=3.0, rod=1.0, rodr=0.9, knob=1.9, rodmat='gold', tie=0.9, tieu=-1.5, tiemat='cloth_red', seal=2.0, sealmat='liq_red',
                 sheet=8.0, tails=True, deg=35),
    'lantern': NS(fh=1.8, bh=0.7, gh=8.0, ch=3.0, fw=5.2, bw=2.4, gb=5.5, gt=3.6, bulge=2.2, cw=5.0, cpw=0.8, ctop=0.04, tx=3.9, bail=4.6,
                  flame=2.4, cage=False, tubes=False, finial=1.6, hookring=True, deg=82),
})
KEEP_REAL = {'crystal': ('stria',), 'helm': ('rim_mat',), 'scroll': ('rodmat',), 'book': ('cover',)}     # 3+4 で実物の側を残す細部


def combo(name, t=0.5):
    a, b = M2.REAL[name], M2.SHAPE[name]
    out = {}
    for k, va in vars(a).items():
        vb = getattr(b, k)
        if k in KEEP_REAL.get(name, ()):
            out[k] = va
        elif isinstance(va, bool):
            out[k] = va or vb
        elif isinstance(va, str):
            out[k] = vb
        elif isinstance(va, int):
            out[k] = int(round(va + (vb - va) * t))
        elif isinstance(va, float):
            out[k] = va + (vb - va) * t
        elif isinstance(va, list) and va and len(va) == len(vb) and isinstance(va[0], tuple):
            out[k] = [tuple(x + (y - x) * t for x, y in zip(pa, pb)) for pa, pb in zip(va, vb)]
        else:
            out[k] = vb if vb else va
    return NS(**out)


DIAGONAL = ('sword', 'key', 'fang', 'scroll', 'ring')        # 講評: 細長い物と輪は斜めに置く


def thumbs(names, lo, hi, n, seed):
    """lo〜hi(0 = 実物の寸法、1 = 形の言語)の間で下絵を n 枚ずつ作り、影絵の点数で 1 枚選ぶ。"""
    rnd = np.random.RandomState(seed)
    ref = {k: place(k, M2.SHAPE[k]).big.mat >= 0 for k in OLD + NEW}
    picks = {}
    for name in names:
        a, b = M2.REAL[name], M2.SHAPE[name]
        best = None
        for _ in range(n):
            P = M2.lerp_params(a, b, rnd.uniform(lo, hi), rnd)
            P.deg = (45 if name in DIAGONAL else 90) + rnd.uniform(-9, 9) * (1 if name in DIAGONAL else 1.7)
            if name == 'flask':
                P.bubbles = b.bubbles
            sc = place(name, P, fill=rnd.uniform(0.76, 0.90))
            val = M2.score(sc.big.mat >= 0, [m for k, m in ref.items() if k != name])
            if best is None or val > best[0]:
                best = (val, sc)
        picks[name] = best[1]
    return picks


def sheet_of(rows, file):
    K, P = 5, 10
    W = N * K + P
    sheet = Image.new('RGBA', (5 * W + P + 24, len(rows) * W + P), (150, 148, 150, 255))
    d = ImageDraw.Draw(sheet)
    for j, (lab, names, fn) in enumerate(rows):
        d.text((4, P + j * W + N * K // 2 - 5), lab, fill=(20, 20, 24, 255))
        for i, n in enumerate(names):
            im = Image.fromarray(np.asarray(fn(n), np.uint8), 'RGBA').resize((N * K, N * K), Image.NEAREST)
            sheet.alpha_composite(im, (24 + P + i * W, P + j * W))
    sheet.save(os.path.join(A.PREVIEW, file))
    print(file)


def main35():
    five = thumbs(NEW, 0.25, 0.85, 14, 20261117)
    mix = thumbs(OLD + NEW, 0.72, 1.0, 16, 35)
    sheet_of([
        ('5', NEW, lambda n: finish(five[n], 'th' + n)),
        ('3+5', NEW, lambda n: finish(mix[n], 'm35' + n)),
        ('3+5', OLD, lambda n: finish(mix[n], 'm35' + n)),
    ], 'item_shapes35.png')


def main_compare():
    """3 と 3+5 を同じ品で上下に並べる(依頼者が迷っているので見比べ用)。"""
    mix = thumbs(OLD + NEW, 0.72, 1.0, 16, 35)
    three = lambda n: finish(place(n, M2.SHAPE[n]), 'sh' + n)      # noqa: E731
    both = lambda n: finish(mix[n], 'm35' + n)                     # noqa: E731
    sheet_of([('3', OLD, three), ('3+5', OLD, both), ('3', NEW, three), ('3+5', NEW, both)], 'item_shapes3_vs_35.png')


def main():
    os.makedirs(A.PREVIEW, exist_ok=True)
    main_compare()
    main35()
    rows = [
        ('3', NEW, lambda n: finish(place(n, M2.SHAPE[n]), 'sh' + n)),
        ('4', NEW, lambda n: finish(place(n, M2.REAL[n]), 're' + n)),
        ('3+4', NEW, lambda n: finish(place(n, combo(n)), 'co' + n)),
        ('3+4', OLD, lambda n: finish(place(n, combo(n)), 'co' + n)),
    ]
    K, P = 5, 10
    W = N * K + P
    sheet = Image.new('RGBA', (5 * W + P + 24, len(rows) * W + P), (150, 148, 150, 255))
    d = ImageDraw.Draw(sheet)
    for j, (lab, names, fn) in enumerate(rows):
        d.text((4, P + j * W + N * K // 2 - 5), lab, fill=(20, 20, 24, 255))
        for i, n in enumerate(names):
            im = Image.fromarray(np.asarray(fn(n), np.uint8), 'RGBA').resize((N * K, N * K), Image.NEAREST)
            sheet.alpha_composite(im, (24 + P + i * W, P + j * W))
    sheet.save(os.path.join(A.PREVIEW, 'item_shapes3.png'))
    print('item_shapes3.png')


if __name__ == '__main__':
    main()
