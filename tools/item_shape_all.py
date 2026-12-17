#!/usr/bin/env python3
"""武器・防具・装飾品を除く全アイテム(130 品)を、形の作り方 3 と 3+5 の両方で作った試し(依頼者の指示 2026-11-17)。
塗りは 4(厚塗りを縮める)のまま。MOD の絵は変えない。

  3   形の言語: 主役の図形を決め、大・中・小の配分、左右を揃えない、抜き、なびく物、その物らしさの誇張。品ごとに寸法を決め打ち。
  3+5 3 の寸法を土台に、数値を少しずつ揺らした下絵を 10 枚ずつ作り、5(アイコンの講評)の決まりを掛けて影絵の点数で 1 枚選ぶ。
      決まり: 細長い物は斜めに置く、枠いっぱいにしない(76〜90%)、細すぎる部分を作らない、ほかの物と影絵が重ならない。

  python3 tools/item_shape_all.py   → tools/preview/item_all3.png、item_all35.png
"""
import math
import os
import sys
import warnings
from types import SimpleNamespace as NS

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import item_art3 as A                    # noqa: E402
import item_shape_demo as M1             # noqa: E402
import item_shape_demo2 as M2            # noqa: E402
import item_shape_demo3 as M3            # noqa: E402
from item_shape_demo2 import place, finish, X, Y, R, S, N    # noqa: E402
from item_shape_demo3 import tube        # noqa: E402

warnings.filterwarnings('ignore', message='One of the clusters is empty')
GEAR = {'sword', 'dagger', 'spear', 'staff', 'shield', 'armor', 'helm', 'greaves', 'boots', 'ring', 'necklace', 'bracelet'}
ITEMS = {}


def item(names, ext=(-14.0, 14.0, 28.0), deg=90.0, long=False, fill=0.9, **kw):
    if isinstance(names, str):
        names = {names: {}}

    def deco(fn):
        for nm, extra in names.items():
            p = dict(kw)
            p.update(extra)
            fl = p.pop('fill', fill)
            ITEMS[nm] = NS(ext=ext, deg=deg, long=long, fill=fl, **p)
            M2.BUILD[nm] = lambda P, fn=fn: (P.ext[0], P.ext[1], P.ext[2], lambda f, sc: fn(P, f, sc))
        return fn
    return deco


# ---- 道具 ---------------------------------------------------------------------
def polym(f, pts):
    im = Image.new('L', (R, R), 0)
    ImageDraw.Draw(im).polygon([(x * S, y * S) for x, y in (f.w(u, v) for u, v in pts)], fill=255)
    return np.array(im) > 0


def mask_add(sc, m, mat, mode='dome', k=1.0, edge=True):
    if not m.any():
        return
    e = ndimage.distance_transform_edt(m) / S
    if mode == 'roof':
        h = e * k
    elif mode == 'dome':
        mx = max(e.max(), 1e-3)
        h = np.sqrt(np.clip(e * (2 * mx - e), 0, None)) * k
    else:
        h = np.minimum(e, 0.5) * k
    sc.add(m, h, mat, edge)


def shape(sc, f, pts, mat, mode='dome', k=1.0, edge=True):
    mask_add(sc, polym(f, pts), mat, mode, k, edge)


def ell(sc, f, u, v, a, b, mat, rot=0.0, mode='dome', k=1.0, edge=True):
    g = f.sub(u, v, rot)
    mask_add(sc, (g.U / a) ** 2 + (g.V / b) ** 2 < 1, mat, mode, k, edge)


def ellm(f, u, v, a, b, rot=0.0):
    g = f.sub(u, v, rot)
    return (g.U / a) ** 2 + (g.V / b) ** 2 < 1


def face(sc, f, pts, mat, tone, edge=True):
    m = polym(f, pts)
    if edge:
        ring = ndimage.binary_dilation(m, iterations=4) & ~m & (sc.big.mat >= 0)
        sc.big.tone[ring] = 0
    sc.big.put(m, mat, tone)
    sc.dot[m] = 0


def segm(f, pts, w):
    d = np.full((R, R), 99.0)
    for (u0, v0), (u1, v1) in zip(pts, pts[1:]):
        x0, y0 = f.w(u0, v0)
        x1, y1 = f.w(u1, v1)
        dx, dy = x1 - x0, y1 - y0
        ll = dx * dx + dy * dy or 1e-6
        t = np.clip(((X - x0) * dx + (Y - y0) * dy) / ll, 0, 1)
        d = np.minimum(d, np.hypot(X - (x0 + t * dx), Y - (y0 + t * dy)))
    return d < max(w * f.s, 0.45)


def emb(sc, f, pts, w=0.35, delta=-1):
    sc.bump(segm(f, pts, w), delta)


def stroke(sc, f, ctrl, radii, mat, edge=True):
    pts = M1.spline(ctrl, radii)
    tube(sc, f, pts, mat, edge)
    return pts


def arc(n, L, bend, u0=0.0, v0=0.0, ang0=90.0):
    """長さ L・曲がり bend 度の弧の制御点(u0, v0 から ang0 の向きへ。bend > 0 で右へ曲がる)。"""
    out = []
    for i in range(n):
        t = i / (n - 1)
        a = math.radians(ang0 - bend * t)
        if i == 0:
            u, v = u0, v0
        else:
            u += math.sin(a) * L / (n - 1)
            v += math.cos(a) * L / (n - 1)
        out.append((u, v))
    return out


def across(sc, f, pts, j, w=0.3, delta=-1, ext=1.1):
    """管の j 番目の点で、管を横切る筋。"""
    j = max(1, min(len(pts) - 2, j))
    (u0, v0, _), (u, v, r), (u1, v1, _) = pts[j - 1], pts[j], pts[j + 1]
    du, dv = u1 - u0, v1 - v0
    ll = math.hypot(du, dv) or 1
    nu, nv = -dv / ll, du / ll
    emb(sc, f, [(u + nu * r * ext, v + nv * r * ext), (u - nu * r * ext, v - nv * r * ext)], w, delta)


def spark(sc, f, u, v, r, mat='sun'):
    sc.cap(f, u - r, v, 0.3, u + r, v, 0.3, mat, edge=False)
    sc.cap(f, u, v - r, 0.3, u, v + r, 0.3, mat, edge=False)
    sc.bump(segm(f, [(u, v), (u, v)], 0.45), 2)


# ---- 牙・角・爪 ---------------------------------------------------------------
@item({'wolf_fang': dict(root='horn', crown='ivory', cord=True),
       'frost_fang': dict(root='bone', crown='petal_ice', spikes=True),
       'glass_fang': dict(root='horn', crown='glass', cracks=True),
       'king_fang': dict(root='horn', crown='ivory', band='gold', L=29.0, r=4.6),
       'wind_fang': dict(root='bone', crown='wind', ribbon='teal_weed'),
       'worm_fang': dict(root='iron_dark', crown='jet', ridges=6, bend=60.0)},
      deg=52.0, long=True, L=27.0, bend=78.0, r=4.0, split=0.3, cord=False, spikes=False, cracks=False, band='', ribbon='', ridges=0)
def fang_(P, f, sc):
    ctrl = arc(5, P.L, P.bend, -P.L * 0.45, -P.L * 0.18, 90 + P.bend / 2)
    radii = [P.r * 0.78, P.r, P.r * 0.78, P.r * 0.42, 0.08]
    if P.ribbon:
        stroke(sc, f, [(ctrl[0][0] + 2, ctrl[0][1]), (ctrl[0][0] - 3, ctrl[0][1] - 5), (ctrl[0][0] - 1, ctrl[0][1] - 10)], [0.9, 0.8, 0.3], P.ribbon)
    pts = M1.spline(ctrl, radii)
    k = int(len(pts) * P.split)
    tube(sc, f, pts[:k + 1], P.root)
    tube(sc, f, pts[k:], P.crown)
    if P.cord:
        for j in (int(k * 0.35), int(k * 0.7)):
            across(sc, f, pts, j, 0.55, 1)
        u, v, _ = pts[int(k * 0.5)]
        stroke(sc, f, [(u, v - 1), (u - 4, v - 3), (u - 7.5, v - 1.5)], [0.6, 0.55, 0.3], 'leather', edge=False)
    if P.band:
        across(sc, f, pts, k, 1.2, 2)
        u, v, r = pts[k]
        sc.cap(f, u, v - r * 1.05, 1.0, u, v + r * 1.05, 1.0, P.band)
        sc.disc(f, u + 0.2, v, 1.2, 'ruby', edge=False)
    if P.spikes:
        for j, s_ in ((0.45, 3.4), (0.62, 2.4), (0.78, 1.6)):
            u, v, r = pts[int(len(pts) * j)]
            shape(sc, f, [(u - 1.0, v - r * 0.6), (u + 1.0, v - r * 0.6), (u + s_ * 0.5, v - r - s_)], 'ice', 'roof')
    if P.cracks:
        for j in (0.45, 0.66):
            u, v, r = pts[int(len(pts) * j)]
            emb(sc, f, [(u + r * 0.5, v - r * 0.3), (u - 0.2, v + 0.3), (u - r * 0.6, v - r * 0.1)], 0.25, -1)
    for i in range(P.ridges):
        across(sc, f, pts, int(len(pts) * (0.12 + 0.75 * i / max(P.ridges, 1))), 0.35, -1)


@item('quartz_tusk', deg=50.0, long=True)
def quartz_(P, f, sc):
    ctrl = arc(5, 26, 70, -12, -4, 125)
    pts = M1.spline(ctrl, [3.4, 4.0, 3.4, 2.2, 0.6])
    k = int(len(pts) * 0.5)
    tube(sc, f, pts[:k + 1], 'bone')
    across(sc, f, pts, int(k * 0.3), 0.4, -1)
    u, v, r = pts[k]
    u2, v2, _ = pts[-1]
    shape(sc, f, [(u - 1, v - r), (u + 1, v + r * 1.1), (u2 + 2.0, v2 + 1.0), (u2 + 3.2, v2 - 0.6)], 'quartz', 'roof')
    shape(sc, f, [(u + 1, v - r * 0.2), (u + 4, v - r - 2.5), (u + 2.0, v - r - 0.5)], 'quartz', 'roof')


@item('ibex_horn', deg=90.0)
def ibex_(P, f, sc):
    ctrl = [(-12, -4), (-4, -8), (6, -6), (11, 2), (6, 9), (-1, 8), (-2, 3)]
    pts = M1.spline(ctrl, [4.6, 4.4, 4.0, 3.4, 2.6, 1.5, 0.3])
    tube(sc, f, pts, 'bone')
    for i in range(9):
        across(sc, f, pts, int(len(pts) * (0.06 + 0.07 * i)), 0.4, -1)


@item('bee_stinger', deg=40.0, long=True)
def stinger_(P, f, sc):
    stroke(sc, f, [(-1, 0), (8, 0), (14, 0)], [1.3, 0.8, 0.05], 'iron_dark')
    ell(sc, f, -6, 0, 7.5, 5.0, 'topaz')
    m = ellm(f, -6, 0, 7.5, 5.0)
    g = f.sub(-6, 0)
    sc.big.put(m & (np.mod(g.U + 20, 4.2) < 1.8), 'black', 2)
    ell(sc, f, 5.0, 3.2, 2.6, 1.3, 'glass', rot=-35, edge=False)
    ell(sc, f, 4.0, -3.4, 3.2, 1.5, 'glass', rot=30)


@item('deer_antler', deg=90.0)
def antler_(P, f, sc):
    sc.cap(f, -12.5, -1.5, 3.0, -12.5, 2.5, 3.0, 'horn')
    main = stroke(sc, f, [(-11, 0), (-3, 1), (5, -1), (12, 3)], [2.6, 2.2, 1.6, 0.4], 'horn')
    for (u0, v0), tip, r in (((-4, 1), (2, 9), 1.5), ((3, -0.5), (9, -7), 1.2), ((8, 1), (14, 8), 0.9)):
        stroke(sc, f, [(u0, v0), ((u0 + tip[0]) / 2 + 1, (v0 + tip[1]) / 2), tip], [r, r * 0.7, 0.15], 'horn')
    sc.disc(f, -12.5, 0.5, 2.0, 'bone', edge=False)


@item('queen_claw', deg=90.0)
def claw_(P, f, sc):
    for v0, L, bend, r in ((-6, 15, 70, 2.2), (0.5, 20, 60, 2.8), (6.5, 12, 80, 1.8)):
        stroke(sc, f, arc(4, L, bend, -5, v0, 90 + (-25 if v0 < 0 else 10)), [r, r * 0.8, r * 0.4, 0.08], 'white')
    shape(sc, f, [(-4, -11), (-2, -4), (-3, 4), (-2, 10), (-6, 12), (-12, 6), (-12, -6), (-8, -11)], 'stone', 'dome', 0.8)
    for u, v in ((-8, -5), (-9, 3), (-6, 7)):
        sc.disc(f, u, v, 1.0, 'moss', edge=False)


# ---- 薬瓶・鍵・本・巻物・ランタン(試しの組み方を使う。色だけ替える) ----------------------
def recolor(name, base, mapping):
    b0 = M2.BUILD[base]

    def build(P):
        u0, u1, wd, draw = b0(P)

        def d2(f, sc):
            draw(f, sc)
            for a, b in mapping(P).items():
                if a in sc.big.names:
                    sc.big.names[sc.big.names.index(a)] = b
        return u0, u1, wd, d2
    M2.BUILD[name] = build


def borrow(name, base, src, **kw):
    p = dict(vars(src[base]))
    p.update(kw)
    p.setdefault('long', base in ('key', 'scroll'))
    p.setdefault('fill', 0.9)
    ITEMS[name] = NS(**p)


for _n, _l in (('ward_poison', 'liq_green'), ('ward_bleed', 'liq_red'), ('ward_stun', 'liq_yellow')):
    borrow(_n, 'flask', M2.SHAPE, liq=_l)
    recolor(_n, 'flask', lambda P: {'liq_green': P.liq})
# 秘薬(カジノの景品。2026-11-26 に第 4 版へ): 薬なので前の形のフラスコを借りる。知恵 = 青、幸運 = 緑
for _n, _l in (('wisdom_tonic', 'sapphire'), ('fortune_tonic', 'emerald'), ('fest_tonic', 'amber')):   # 祝祭 = 琥珀(2026-12-02)
    borrow(_n, 'flask', M2.SHAPE, liq=_l)
    recolor(_n, 'flask', lambda P: {'liq_green': P.liq})
for _d, _g in {'gale_cave': 'wind', 'root_hollow': 'emerald', 'overgrown_temple': 'liq_green', 'wish_shrine': 'topaz', 'goblin_fort': 'ruby',
               'bandit_fort': 'amber', 'bergholm_mine': 'silver', 'ice_fortress': 'ice', 'puppet_manor': 'amethyst', 'dead_city': 'jet'}.items():
    borrow('key_' + _d, 'key', M2.SHAPE, gem=_g)
    recolor('key_' + _d, 'key', lambda P: {'ruby': P.gem, 'gold': 'brass'})
borrow('house_key', 'key', M2.SHAPE, bow='ring', notch=1, bow_r=8.0)
recolor('house_key', 'key', lambda P: {'gold': 'iron'})
borrow('skill_book', 'book', M2.SHAPE)
borrow('guide_book', 'book', M2.SHAPE, cover='cloth_green', cmat='emerald', ribbon=False, clasps=[-6.0, 5.0], deg=74.0)
borrow('travel_scroll', 'scroll', M2.SHAPE)
borrow('lantern_glass', 'lantern', M2.SHAPE)
for _n in ('skill_book', 'guide_book', 'travel_scroll', 'lantern_glass'):
    M2.BUILD[_n] = M2.BUILD[{'skill_book': 'book', 'guide_book': 'book', 'travel_scroll': 'scroll', 'lantern_glass': 'lantern'}[_n]]


# ---- 硬貨・印・証 -------------------------------------------------------------
def coin_at(sc, f, u, v, r, mat, tilt=0.78, th=1.8, mark='', rot=0.0):
    g = f.sub(u, v, rot)
    ell(sc, g, -th, 0, r * tilt, r, mat, mode='flat', k=0.6)
    sc.bump(ellm(g, -th, 0, r * tilt, r) & ~ellm(g, 0, 0, r * tilt, r), -1)
    ell(sc, g, 0, 0, r * tilt, r, mat, mode='dome', k=0.35, edge=False)
    sc.bump(ellm(g, 0, 0, r * tilt, r) & ~ellm(g, 0, 0, r * tilt * 0.82, r * 0.82), 1)
    s = r * 0.42
    if mark == 'cross':
        emb(sc, g, [(s * tilt, 0), (-s * tilt, 0)], 0.55, -2)
        emb(sc, g, [(0, -s), (0, s)], 0.55, -2)
        emb(sc, g, [(s * tilt * 0.6, -s * 0.7), (s * tilt * 0.6, s * 0.7)], 0.55, -2)
    elif mark == 'two':
        emb(sc, g, [(s * tilt * 0.8, -s * 0.6), (s * tilt, 0), (s * tilt * 0.5, s * 0.6), (-s * tilt, -s * 0.6), (-s * tilt, s * 0.7)], 0.55, -2)
    elif mark == 'hole':
        sc.cut(ellm(g, 0, 0, r * tilt * 0.28, r * 0.28))
    elif mark == 'star':
        for a in range(0, 180, 45):
            c, s_ = math.cos(math.radians(a)), math.sin(math.radians(a))
            emb(sc, g, [(s * tilt * c, s * s_), (-s * tilt * c, -s * s_)], 0.35, 1)


@item({'old_coin': dict(mat='gold', mark='cross', other='copper'), 'buyer_coin': dict(mat='silver', mark='two', other='silver')},
      deg=90.0, r=11.0)
def coin_(P, f, sc):
    coin_at(sc, f, 4.5, 6.0, P.r * 0.55, P.other, mark='star', rot=-20)
    coin_at(sc, f, -1.0, -1.5, P.r, P.mat, mark=P.mark, rot=8)


@item('ferry_coin', deg=90.0)
def ferry_(P, f, sc):
    stroke(sc, f, [(0, 0), (-6, 6), (-12, 4), (-14, 9)], [0.6, 0.6, 0.55, 0.3], 'string')
    coin_at(sc, f, 1.5, -1.0, 11.0, 'stone', tilt=0.7, mark='hole', rot=-12)
    stroke(sc, f, [(3.5, -1.5), (0.5, 0.0)], [0.6, 0.6], 'string', edge=False)


@item('arena_mark', deg=90.0)
def arena_(P, f, sc):
    shape(sc, f, [(13, -7), (13, 1), (2, -1), (-2, -4)], 'cloth_red', 'flat')
    shape(sc, f, [(13, 1), (13, 8), (-3, 6), (1, 2)], 'cloth_blue', 'flat')
    coin_at(sc, f, -4, 0, 9.5, 'gold', tilt=0.9, mark='star', rot=6)


def shield_pts(w, h, u0=0.0):
    return [(u0 + h / 2, -w / 2), (u0 + h / 2 + 1.2, 0), (u0 + h / 2, w / 2), (u0 + h * 0.05, w / 2), (u0 - h / 2, 0), (u0 + h * 0.05, -w / 2)]


@item({'oath_crest': dict(mat='iron', trim='brass', core='ring', spikes=False),
       'warlord_badge': dict(mat='iron_dark', trim='rust', core='ruby', spikes=True),
       **{'token_' + d: dict(mat='copper', trim='copper', core=g, spikes=False, loop=True)
          for d, g in {'gale_cave': 'wind', 'root_hollow': 'emerald', 'overgrown_temple': 'liq_green', 'wish_shrine': 'topaz',
                       'goblin_fort': 'ruby', 'bandit_fort': 'amber', 'bergholm_mine': 'silver', 'ice_fortress': 'ice',
                       'puppet_manor': 'amethyst', 'dead_city': 'jet'}.items()}},
      deg=90.0, loop=False, w=20.0, h=24.0)
def badge_(P, f, sc):
    if P.loop:
        stroke(sc, f, [(10.5, 0), (14, 4), (12, 9), (8, 12)], [0.6, 0.6, 0.5, 0.25], 'string')
        sc.ring(f, 11.5, 0, 2.2, 0.75, P.trim)
    if P.spikes:
        for sg in (-1, 1):
            shape(sc, f, [(8, sg * 7), (14, sg * 13.5), (5, sg * 10.5)], 'steel', 'roof')
    shape(sc, f, shield_pts(P.w, P.h, -1.5), P.mat, 'dome', 0.7)
    inner = polym(f, shield_pts(P.w * 0.72, P.h * 0.72, -1.2))
    sc.bump(polym(f, shield_pts(P.w * 0.8, P.h * 0.8, -1.3)) & ~inner, -1)
    if P.core == 'ring':
        sc.ring(f, -0.5, 0, 3.6, 1.3, P.trim)
        emb(sc, f, [(-6, 0), (-10.5, 0)], 0.5, 1)
    else:
        sc.disc(f, -0.5, 0, 4.2, P.core)
        sc.bump(segm(f, [(1.2, -1.6), (1.2, -1.6)], 0.9), 2)
    if P.trim != P.mat:
        for u, v in ((8.5, -7), (8.5, 7), (-9, 0)):
            sc.disc(f, u, v, 1.1, P.trim, edge=False)


@item('buyer_seal', deg=90.0)
def bseal_(P, f, sc):
    ell(sc, f, -10.5, 0, 2.6, 11.0, 'brass', mode='flat')
    ell(sc, f, -8.6, 0, 2.0, 9.5, 'brass', mode='dome', k=0.4, edge=False)
    sc.cap(f, -8, 0, 2.6, 2, 0, 1.7, 'darkwood')
    sc.disc(f, 6.5, 0.6, 5.6, 'darkwood')
    sc.cap(f, 2.2, -3.4, 0.9, 2.2, 3.4, 0.9, 'brass', edge=False)


@item('coin_mold', deg=90.0)
def mold_(P, f, sc):
    top = [(6, -13), (11, 9), (1, 14), (-4, -8)]
    face(sc, f, [(-4, -8), (1, 14), (-4, 14), (-9, -8)], 'clay', 2)
    face(sc, f, top, 'clay', 4)
    for a, b in ((0.3, 0.3), (0.7, 0.3), (0.3, 0.72), (0.7, 0.72)):
        u = top[3][0] + (top[0][0] - top[3][0]) * a + (top[2][0] - top[3][0]) * b
        v = top[3][1] + (top[0][1] - top[3][1]) * a + (top[2][1] - top[3][1]) * b
        m = ellm(f, u, v, 2.0, 3.0, -20)
        sc.big.tone[m & (sc.big.mat >= 0)] = 1
        sc.bump(ellm(f, u - 0.6, v + 0.6, 1.4, 2.2, -20) & m, 1)
    sc.disc(f, -10.5, -11.5, 2.4, 'gold')


# ---- 結晶・欠片・石 -----------------------------------------------------------
def prism(sc, f, base_u, v, lean, h, hw, mat, tip=0.32, apex=0.0):
    g = f.sub(base_u, v, -lean)
    t = h * (1 - tip)
    shape(sc, g, [(-1.5, -hw), (t, -hw), (h, apex), (t, hw), (-1.5, hw)], mat, 'roof', 1.0)
    emb(sc, g, [(-1, hw * 0.25), (t, hw * 0.25), (h, apex)], 0.22, -1)


def rock(sc, f, u, v, a, b, mat='stone', seed=0):
    rnd = np.random.RandomState(seed)
    pts = []
    for i in range(9):
        t = 2 * math.pi * i / 9
        k = rnd.uniform(0.82, 1.08)
        pts.append((u + a * k * math.sin(t), v + b * k * math.cos(t)))
    shape(sc, f, pts, mat, 'dome', 0.8)


@item({'frost_crystal': dict(mat='ice', base='stone', set_=0), 'king_ice': dict(mat='ice', base='', set_=1),
       'chief_shard': dict(mat='teal', base='', set_=2), 'bison_crystal': dict(mat='amethyst', base='bone', set_=3)}, deg=90.0)
def cluster_(P, f, sc):
    sets = [[(-5, -30, 12, 2.4), (6, 38, 8, 1.8), (0.5, 6, 20, 3.8)],
            [(-6, -24, 15, 3.0), (6.5, 26, 13, 2.6), (-1, -4, 22, 4.2), (10, 50, 6, 1.6), (-10, -52, 7, 1.7)],
            [(-3, -16, 14, 2.6), (4, 22, 21, 3.6)],
            [(-4, -26, 14, 2.4), (4, 18, 19, 3.2), (9, 48, 9, 1.8)]][P.set_]
    if P.base == 'bone':
        stroke(sc, f, [(-11, -12), (-9, 0), (-11.5, 12)], [2.2, 2.6, 2.0], 'bone')
        sc.disc(f, -11, -12.5, 2.6, 'bone', edge=False)
        sc.disc(f, -12, 12.5, 2.4, 'bone', edge=False)
    for v, lean, h, hw in sets:
        prism(sc, f, -9.5, v, lean, h, hw, P.mat)
    if P.base == 'stone':
        rock(sc, f, -11, 0, 3.2, 12.5, 'stone', 3)


@item('salt_crystal', deg=90.0)
def salt_(P, f, sc):
    for u, v, s in ((-3, -7, 7.0), (-5, 5, 9.0), (4, 1, 6.0)):
        d = s * 0.45
        face(sc, f, [(u - s, v), (u - s, v + s), (u, v + s), (u, v)], 'salt', 3)
        face(sc, f, [(u, v), (u, v + s), (u + d, v + s + d), (u + d, v + d)], 'salt', 5, edge=False)
        face(sc, f, [(u - s, v + s), (u - s + d, v + s + d), (u + d, v + s + d), (u, v + s)], 'salt', 2, edge=False)
    sc.bump(segm(f, [(5.6, 3.2), (5.6, 3.2)], 0.6), 2)


@item({'ape_ice': dict(mat='ice', seed=5), 'wish_shard': dict(mat='topaz', seed=8)}, deg=90.0)
def chunk_(P, f, sc):
    rnd = np.random.RandomState(P.seed)
    pts = [(12.5 * math.sin(t) * rnd.uniform(0.75, 1.05), 11 * math.cos(t) * rnd.uniform(0.75, 1.05)) for t in np.linspace(0, 2 * math.pi, 8)[:-1]]
    shape(sc, f, pts, P.mat, 'roof', 0.9)
    shape(sc, f, [(10, 8), (15, 12), (9, 13)], P.mat, 'roof')
    if P.mat == 'topaz':
        spark(sc, f, 4, -3, 2.4)
        spark(sc, f, 12, -10, 1.6)


@item('seal_key_shard', deg=90.0)
def sealk_(P, f, sc):
    m = np.zeros((R, R), bool)
    g = f.sub(1, 0)
    q = np.hypot(g.U, g.V)
    a = np.degrees(np.arctan2(g.U, g.V))
    m = (np.abs(q - 8) < 2.6) & ((a > -40) | (a < -150))
    mask_add(sc, m, 'gold', 'dome', 1.0)
    for u, v in ((-6.5, 7.0), (-9, 3.5)):
        shape(sc, f, [(u, v), (u - 4, v), (u - 4, v + 2.2), (u, v + 2.2)], 'gold', 'flat')
    sc.disc(f, 9, 0, 2.2, 'ruby')
    emb(sc, f, [(-5, -6.5), (-7.5, -4.5), (-6, -2.5)], 0.3, -2)


@item('vessel_shard', deg=90.0)
def vessel_(P, f, sc):
    pts = [(11, -12), (12, -2), (9, 5), (12, 11), (2, 13), (-6, 10), (-12, 2), (-9, -6), (-4, -9), (1, -13)]
    shape(sc, f, pts, 'clay', 'dome', 0.6)
    band = polym(f, pts) & segm(f, [(4, -14), (3, 0), (5, 14)], 1.6)
    sc.big.put(band, 'teal', 3)
    emb(sc, f, [(-1, -12), (-2, 0), (0, 13)], 0.35, 1)
    emb(sc, f, [(9, -3), (6, 1), (8, 5)], 0.3, -2)


@item('mourning_jet', deg=90.0)
def jet_(P, f, sc):
    pts = [(13, 1.5)] + [(-3 + 9 * math.cos(t), 9 * math.sin(t)) for t in np.linspace(0.35 * math.pi, 1.65 * math.pi, 18)]
    shape(sc, f, [(u, v) for u, v in pts], 'jet', 'dome', 1.0)
    sc.bump(segm(f, [(3, -4), (-2, -6)], 0.7), 2)
    sc.ring(f, 14.5, 1.5, 1.6, 0.5, 'silver')


@item('enhance_stone', deg=90.0)
def enh_(P, f, sc):
    shape(sc, f, [(12, 0), (6, 11), (-7, 11), (-13, 0), (-7, -11), (6, -11)], 'sapphire', 'roof', 0.8)
    face(sc, f, [(7, 0), (0, -6), (-1.5, -2.5), (-9, -2.5), (-9, 2.5), (-1.5, 2.5), (0, 6)], 'sun', 6, edge=False)
    sc.bump(polym(f, [(7, 0), (0, -6), (-1.5, -2.5), (-9, -2.5), (-9, 2.5), (-1.5, 2.5), (0, 6)]) & (Y > 0), 0)


@item('wyvern_scale', deg=90.0)
def scale_(P, f, sc):
    shape(sc, f, [(11, -11), (13, 0), (10, 11), (-2, 9), (-14, 2), (-2, -9)], 'bluesteel', 'dome', 0.7)
    emb(sc, f, [(12, 0), (-12, 1)], 0.5, 1)
    for k in (0.3, 0.6):
        emb(sc, f, [(11 - 11 * k, -10 + 3 * k), (-13 * k + 11, 0), (10 - 11 * k, 10 - 3 * k)], 0.3, -1)


@item('glass_fin', deg=90.0)
def fin_(P, f, sc):
    pts = [(-11, 0)] + [(-11 + 23 * math.cos(math.radians(a)), 14 * math.sin(math.radians(a)) * 0.95) for a in np.linspace(-62, 70, 12)]
    shape(sc, f, pts, 'sand_glass', 'dome', 0.4)
    for a in np.linspace(-50, 58, 6):
        emb(sc, f, [(-10, 0), (-11 + 21 * math.cos(math.radians(a)), 13 * math.sin(math.radians(a)))], 0.3, -1)
    sc.cap(f, -12, -2, 2.0, -11, 2, 2.0, 'bone')


@item({'frost_ore': dict(rock='stone', vein='ice', crystals=True), 'bog_iron_ore': dict(rock='peat', vein='rust', crystals=False)}, deg=90.0)
def ore_(P, f, sc):
    rock(sc, f, -1, 0, 12, 13, P.rock, 11)
    for pts in ([(8, -9), (2, -3), (3, 4), (-4, 10)], [(-2, -12), (-5, -4), (-10, -1)]):
        sc.big.put(segm(f, pts, 1.1) & (sc.big.mat >= 0), P.vein, 4)
    if P.crystals:
        prism(sc, f, 3, 3, 20, 8, 2.0, 'ice')
        prism(sc, f, 2, -6, -35, 6, 1.6, 'ice')
    else:
        for u, v, r in ((6, -3, 2.2), (-3, 6, 1.6), (-8, -6, 1.4)):
            sc.disc(f, u, v, r, 'iron', edge=True)


@item('peat_lump', deg=90.0)
def peat_(P, f, sc):
    rock(sc, f, -1, 0, 11, 13, 'peat', 21)
    for u, v, r in ((8, -4, 2.6), (6, 4, 1.8), (-2, -9, 1.6), (9, 9, 1.2)):
        sc.disc(f, u, v, r, 'moss', edge=False)
    emb(sc, f, [(-6, -6), (-2, 0), (-5, 6)], 0.35, -1)
    stroke(sc, f, [(9, 2), (13, 5), (14, 10)], [0.5, 0.4, 0.15], 'leaf')


# ---- 珠・核・炎・目 ------------------------------------------------------------
@item({'heat_orb': dict(mat='fire', accent='sun'), 'gale_core': dict(mat='wind', accent='white')}, deg=90.0)
def orb_(P, f, sc):
    if P.mat == 'wind':
        for u, a, L in ((7, 1, 11), (-3, -1, 13), (-9, 1, 8)):
            stroke(sc, f, [(u, -14 * a), (u + 1.5, -2 * a), (u - 0.5, 12 * a)][:2 + (L > 9)], [0.5, 0.6, 0.2][:2 + (L > 9)], 'white')
    sc.disc(f, 0, 0, 11, P.mat)
    th = np.linspace(0, 2.6 * math.pi, 30)
    emb(sc, f, [(-0.5 + 0.7 * t * math.sin(t), 0.7 * t * math.cos(t)) for t in th], 0.5, 1)
    if P.mat == 'fire':
        sc.disc(f, 4, -3, 4.0, 'sun', edge=False)
        stroke(sc, f, [(-8, 9), (-12, 4), (-11.5, -2)], [0.8, 0.5, 0.1], 'sun', edge=False)


@item('sun_core', deg=90.0)
def sun_(P, f, sc):
    for i in range(10):
        a = 2 * math.pi * i / 10 + 0.2
        L = 14 if i % 2 == 0 else 10.5
        shape(sc, f, [(L * math.cos(a), L * math.sin(a)), (7 * math.cos(a + 0.24), 7 * math.sin(a + 0.24)), (7 * math.cos(a - 0.24), 7 * math.sin(a - 0.24))],
              'fire', 'roof')
    sc.disc(f, 0, 0, 8.4, 'sun')
    sc.disc(f, 2.5, -2.5, 2.4, 'lantern', edge=False)


@item('wisp_ember', deg=90.0)
def wisp_(P, f, sc):
    pts = [(-10 + 6 * math.cos(t), 7.5 * math.sin(t)) for t in np.linspace(0.5 * math.pi, 1.5 * math.pi, 10)][::-1]
    shape(sc, f, [(-4, 7.5), (2, 7), (8, 3), (14, 6), (9, -1), (4, -3), (6, -7), (0, -7.5), (-4, -7.5)] + pts[1:-1], 'fire', 'dome', 0.9)
    shape(sc, f, [(-3, 4), (3, 3), (6, 0), (2, -3), (-3, -4), (-6, 0)], 'sun', 'dome', 0.6, edge=False)
    sc.disc(f, -4, 0, 2.2, 'lantern', edge=False)
    for u, v in ((13, -6), (10, 9), (-2, 11)):
        sc.disc(f, u, v, 0.9, 'sun', edge=False)


@item('toad_eye', deg=90.0)
def eye_(P, f, sc):
    sc.disc(f, -2, 0, 12.0, 'toad')
    ell(sc, f, -1, 0, 8.5, 10.5, 'eye', edge=True)
    face(sc, f, [(7, -0.8), (7, 0.8), (-9, 1.3), (-9, -1.3)], 'black', 1, edge=False)
    sc.bump(segm(f, [(4, -5), (2, -6)], 0.9), 2)
    emb(sc, f, [(9, -9), (11, 0), (9, 9)], 0.6, 1)


@item('spore_sac', deg=90.0)
def spore_(P, f, sc):
    shape(sc, f, [(3, -11), (-4, -12), (-11, -8), (-13, 0), (-11, 8), (-4, 12), (3, 10), (6, 4), (6, -4)], 'spore', 'dome')
    sc.cap(f, 6, 0, 2.6, 10, 1, 2.0, 'spore')
    ell(sc, f, 11.5, 1.5, 2.6, 5.0, 'cork', rot=10)
    for u, v, r in ((-3, -6, 1.8), (-7, 4, 1.3), (1, 3, 1.0), (-9, -3, 0.8)):
        sc.bump(segm(f, [(u, v), (u, v)], r), -2)
    for u, v in ((14.5, -3), (15, 5), (12, 9)):
        sc.disc(f, u, v, 0.8, 'spore', edge=False)


@item('spider_silk', deg=90.0)
def silk_(P, f, sc):
    stroke(sc, f, [(-6, 8), (-10, 12), (-13, 9), (-12, 4)], [0.45, 0.45, 0.4, 0.3], 'web')
    sc.disc(f, 2, -1, 11.0, 'web')
    for a in (-60, -20, 25, 70):
        g = f.sub(2, -1, a)
        emb(sc, g, [(-10.5, 0), (-4, 1.6), (4, 1.6), (10.5, 0)], 0.3, -1)
    sc.disc(f, -12.5, 4, 1.2, 'iron', edge=True)


@item('puppet_string', deg=90.0)
def puppet_(P, f, sc):
    for v, L in ((-8, 16), (0.5, 21), (8, 13)):
        emb(sc, f, [(9, v), (9 - L, v + 0.6)], 0.01, 0)
        sc.cap(f, 9, v, 0.35, 9 - L, v + 0.6, 0.35, 'string', edge=False)
    sc.cap(f, 10, -12, 1.4, 9, 12, 1.4, 'wood')
    sc.cap(f, 14.5, 0, 1.3, 5, 0, 1.3, 'wood')
    ell(sc, f, -12, 1.1, 2.0, 1.6, 'wood')
    sc.cap(f, -5.5, 8.6, 0.9, -8.5, 8.6, 0.9, 'cloth_red')


@item('mount_whistle', deg=50.0, long=True)
def whistle_(P, f, sc):
    stroke(sc, f, [(-8, -3), (-12, -9), (-6, -12), (-2, -6)], [0.5, 0.5, 0.5, 0.4], 'cloth_red')
    pts = stroke(sc, f, [(-12, 0), (-4, 1), (5, 0), (12, -3)], [1.6, 2.0, 2.6, 3.6], 'horn')
    ell(sc, f, 12.3, -3.2, 3.6, 1.6, 'black', rot=-20, mode='flat', edge=False)
    sc.cap(f, -13, 0, 1.4, -11, 0.3, 1.4, 'black')
    for j in (0.35, 0.55):
        across(sc, f, pts, int(len(pts) * j), 0.5, 2)
    sc.disc(f, -1, 1.2, 0.9, 'black', edge=False)


@item('funeral_bell', deg=90.0)
def bell_(P, f, sc):
    sc.ring(f, 12.5, 0, 2.5, 0.85, 'iron_dark')
    prof = [(9.5, -4), (7, -5.5), (0, -6.5), (-6, -9.5), (-9, -12.5), (-10.5, -12.5)]
    shape(sc, f, prof + [(u, -v) for u, v in prof[::-1]], 'brass', 'dome', 0.9)
    sc.bump(polym(f, [(-7, -11), (-7, 11), (-10.5, 12.5), (-10.5, -12.5)]), 1)
    emb(sc, f, [(-6, -9.6), (-6, 9.6)], 0.4, -1)
    sc.disc(f, -12.5, 2.5, 2.4, 'iron_dark')
    stroke(sc, f, [(-12, 13.5), (-9, 15), (-6, 16)], [0.3, 0.3, 0.15], 'white', edge=False)


@item('bell_clapper', deg=50.0, long=True)
def clapper_(P, f, sc):
    sc.ring(f, 11.5, 0, 2.6, 0.9, 'iron')
    sc.cap(f, 9, 0, 1.2, -6, 0, 1.6, 'iron_dark')
    ell(sc, f, -9.5, 0, 4.6, 4.2, 'iron')
    sc.cap(f, -2, -2.0, 0.6, -2, 2.0, 0.6, 'brass', edge=False)


@item('grudge_harpoon', deg=45.0, long=True)
def harpoon_(P, f, sc):
    sc.ring(f, -10, 1.5, 3.4, 0.7, 'string')
    stroke(sc, f, [(-12.5, 0), (-15, -4), (-13, -8)], [0.6, 0.5, 0.25], 'string', edge=False)
    sc.cap(f, -14, 0, 1.0, 6, 0, 1.0, 'darkwood')
    shape(sc, f, [(16, 0), (7, -2.8), (5, -1.0), (5, 1.0), (7, 2.8)], 'steel', 'roof')
    for sg in (-1, 1):
        shape(sc, f, [(7.5, sg * 1.5), (3, sg * 4.5), (6, sg * 1.2)], 'steel', 'roof')
    for j in (-3, -1):
        emb(sc, f, [(j, -1.1), (j, 1.1)], 0.35, 1)
    sc.cap(f, 2, -2.0, 0.5, 4.5, 2.0, 0.5, 'cloth_red', edge=False)


@item('noct_skiff', deg=90.0)
def skiff_(P, f, sc):
    stroke(sc, f, [(-6, -14), (0, -2), (7, 11)], [0.7, 0.7, 0.7], 'wood')
    ell(sc, f, 9, 13, 2.8, 1.4, 'wood', rot=55)
    hull = [(-2, -14), (3, -8), (4, 0), (2, 9), (-3, 14), (-8, 9), (-10, 0), (-8, -8)]
    shape(sc, f, hull, 'ferry', 'dome', 0.6)
    inner = polym(f, [(-2, -11), (1.5, -6), (2.0, 0), (0.5, 7), (-3, 11), (-6.5, 7), (-7.5, 0), (-6, -6)])
    sc.big.tone[inner & (sc.big.mat >= 0)] = 1
    face(sc, f, [(1.8, -3.5), (1.8, -1.5), (-7.5, -1.5), (-7.5, -3.5)], 'wood', 4, edge=False)
    stroke(sc, f, [(0, 2), (4, 4), (8, 1)], [0.3, 0.3, 0.2], 'string', edge=False)


@item({'coffin_plank': dict(mat='darkwood', nails=True, broken=False), 'boat_splinter': dict(mat='ferry', nails=False, broken=True)},
      deg=90.0)
def plank_(P, f, sc):
    end = [(10, 5), (13, 9), (9, 11), (12, 13)] if P.broken else [(10, 13)]
    top = [(-8, -13), (-3, -13)] + [(u + 2, v) for u, v in end[::-1]] + [(5, 13)]
    face(sc, f, [(-8, -13), (5, 13), (2, 13), (-11, -13)], P.mat, 2)
    face(sc, f, [(-8, -13), (-3, -13), (12, 13) if not P.broken else (14, 13), (5, 13)], P.mat, 4)
    for k in (0.3, 0.6, 0.8):
        emb(sc, f, [(-7 + 4 * k, -12), (6 + 5 * k, 12)], 0.25, -1)
    if P.broken:
        sc.cut(polym(f, [(14, 13), (8, 8), (10, 5), (6, 3), (16, 2)]))
        stroke(sc, f, [(-6, -9), (-9, -12), (-12, -11)], [0.6, 0.5, 0.2], 'teal_weed', edge=False)
    if P.nails:
        for u, v in ((-4.5, -9), (6, 9), (1, 0)):
            sc.disc(f, u, v, 1.0, 'iron', edge=True)


@item('heartwood', deg=90.0)
def heart_(P, f, sc):
    face(sc, f, [(3, -11), (3, 11), (-10, 11), (-12, 0), (-10, -11)], 'bark', 3)
    for v in (-7, -2, 4, 8):
        emb(sc, f, [(2, v), (-10, v + 0.6)], 0.3, -1)
    ell(sc, f, 3, 0, 5.5, 11.0, 'wood', mode='flat', edge=False)
    for k in (0.68, 0.38):
        sc.bump(ellm(f, 3, 0, 5.5 * k, 11 * k) & ~ellm(f, 3, 0, 5.5 * k - 0.6, 11 * k - 0.6), -1)
    sc.disc(f, 3.5, -1, 1.4, 'emerald', edge=False)
    stroke(sc, f, [(6, 7), (11, 9), (14, 13)], [0.6, 0.5, 0.2], 'leaf')
    ell(sc, f, 12, 11, 3.2, 1.6, 'leaf', rot=-35)


# ---- 種・袋・草・羽・毛皮 -----------------------------------------------------
@item({'ancient_seed': dict(mat='bark', sprout=True), 'spirit_seed': dict(mat='teal', sprout=True)}, deg=82.0)
def seed_(P, f, sc):
    pts = [(9, 0)] + [(-3 + 9 * math.cos(t), 9 * math.sin(t)) for t in np.linspace(0.32 * math.pi, 1.68 * math.pi, 18)]
    shape(sc, f, pts, P.mat, 'dome')
    for k in (-0.4, 0.4):
        emb(sc, f, [(7, 0), (-3, k * 14), (-11, k * 4)], 0.3, -1)
    stroke(sc, f, [(8, 0), (11, -2), (13, 1)], [0.6, 0.5, 0.3], 'leaf')
    ell(sc, f, 12.5, 4.5, 3.6, 1.8, 'leaf', rot=-40)
    if P.mat == 'teal':
        sc.bump(segm(f, [(2, -4), (-1, -6)], 0.8), 2)
        for u, v in ((-11, 8), (-6, 12), (6, -11)):
            sc.disc(f, u, v, 0.8, 'wind', edge=False)


@item({'seed_' + k: dict(leaf=v) for k, v in {'desert_herbs': 'straw', 'forest_herbs': 'leaf', 'marsh_herbs': 'teal_weed',
                                              'meadow_herbs': 'liq_green', 'snow_herbs': 'petal_ice'}.items()}, deg=90.0)
def bag_(P, f, sc):
    shape(sc, f, [(3, -6), (-2, -11), (-10, -12), (-13, -6), (-13, 6), (-10, 12), (-2, 11), (3, 6)], 'clay', 'dome')
    sc.cap(f, 3.5, -3, 1.4, 4.0, 3, 1.4, 'string')
    shape(sc, f, [(4.5, -3.0), (10, -6.5), (11, -1), (9, 3), (11, 7), (4.5, 3.0)], 'clay', 'dome', 0.7)
    stroke(sc, f, [(4, 3), (1, 7), (-2, 8)], [0.4, 0.4, 0.2], 'string', edge=False)
    ell(sc, f, -5, 0, 4.4, 2.6, P.leaf, rot=60)
    emb(sc, f, [(-8, -2), (-2, 2)], 0.25, -1)
    for u, v in ((9.5, -9), (12, -4)):
        ell(sc, f, u, v, 1.0, 0.7, P.leaf, rot=20)


def leaf_at(sc, f, u, v, ang, L, w, mat, vein=True, curl=0.0):
    g = f.sub(u, v, ang)
    pts = []
    for t in np.linspace(0, 1, 9):
        pts.append((L * t, w * math.sin(math.pi * t ** 0.8) + curl * t * t))
    pts += [(L * t, -w * math.sin(math.pi * t ** 0.8) + curl * t * t) for t in np.linspace(1, 0, 9)[1:-1]]
    shape(sc, g, pts, mat, 'dome', 0.7)
    if vein:
        emb(sc, g, [(0.5, 0), (L * 0.5, curl * 0.25), (L * 0.92, curl * 0.85)], 0.25, -1)


@item('marsh_herb', deg=90.0)
def herb_(P, f, sc):
    for ang, L, w in ((52, 15, 3.3), (-48, 14, 3.0), (18, 19, 3.6), (-14, 17, 3.4), (80, 10, 2.4)):
        leaf_at(sc, f, -6, 0.5, ang, L, w, 'leaf')
    sc.cap(f, -6, 0, 1.2, -13, 1.5, 1.0, 'cloth_green')
    sc.cap(f, -8.5, -2.4, 1.0, -8.5, 2.6, 1.0, 'cloth_red')
    stroke(sc, f, [(-8.5, 2.4), (-11, 5), (-13.5, 4)], [0.5, 0.45, 0.2], 'cloth_red', edge=False)


@item('drowned_weed', deg=90.0)
def weed_(P, f, sc):
    for v0, ph, L in ((-5, 0.0, 22), (0, 1.5, 25), (5, 3.0, 20), (8, 0.8, 14)):
        ctrl = [(-10 + L * t, v0 + 2.6 * math.sin(ph + t * 5.5) + 3 * t * (1 if v0 > 0 else -1)) for t in np.linspace(0, 1, 6)]
        stroke(sc, f, ctrl, [1.6, 1.8, 1.6, 1.3, 0.9, 0.2], 'teal_weed')
    sc.ring(f, -9, 0, 5.0, 1.2, 'leaf')


@item('cursed_straw', deg=90.0)
def straw_(P, f, sc):
    for v, d in ((-6, -0.30), (-3, -0.12), (0, 0.0), (3, 0.15), (6, 0.32)):
        sc.cap(f, -13, v * 0.6, 0.9, 13, v + d * 20, 0.8, 'straw')
    sc.cap(f, 1.5, -6, 2.0, 1.5, 6.5, 2.0, 'cloth_purple')
    stroke(sc, f, [(1.5, 6), (-3, 10), (-8, 9.5)], [0.6, 0.5, 0.25], 'cloth_purple', edge=False)
    sc.disc(f, -8.5, 9.6, 1.4, 'bone', edge=True)


@item('golden_mane', deg=90.0)
def mane_(P, f, sc):
    for i, v in enumerate(np.linspace(-9, 9, 6)):
        L = 22 - abs(v) * 0.5 + (2 if i % 2 else 0)
        ctrl = [(10, v), (2, v + 1.8 * math.sin(i)), (-6, v - 1.5), (10 - L, v + 2.2 * math.cos(i))]
        stroke(sc, f, ctrl, [1.9, 1.7, 1.2, 0.2], 'mane')
    sc.cap(f, 11, -12, 2.2, 11, 12, 2.2, 'cloth_red')
    for v in (-8, 0, 8):
        sc.disc(f, 11, v, 1.1, 'gold', edge=False)


@item('mirage_fur', deg=90.0)
def mirage_(P, f, sc):
    for ang, L, w in ((40, 15, 2.8), (-35, 14, 2.6), (12, 19, 3.2), (-10, 18, 3.0), (64, 10, 2.0)):
        leaf_at(sc, f, -6, 0, ang, L, w, 'mirage', vein=False, curl=2.0)
        g = f.sub(-6, 0, ang)
        for t in (0.35, 0.55, 0.75):
            emb(sc, g, [(L * t, -w * 0.5), (L * (t + 0.08), 0), (L * t, w * 0.5)], 0.22, -1)
    sc.cap(f, -9.5, -4, 3.0, -9.5, 4, 3.0, 'leather')
    for u in (-8.5, -10.5):
        emb(sc, f, [(u, -6), (u, 6)], 0.3, -1)


@item('frost_petal', deg=70.0)
def petal_(P, f, sc):
    leaf_at(sc, f, -13, 2, 0, 27, 9.5, 'petal_ice', vein=True, curl=-4.0)
    g = f.sub(-13, 2)
    for t in (0.35, 0.55, 0.72):
        emb(sc, g, [(27 * t * 0.9, -0.5), (27 * t + 3, 6)], 0.22, -1)
        emb(sc, g, [(27 * t * 0.9, -0.5), (27 * t + 2, -6)], 0.22, -1)
    for u, v in ((12, 9), (9, -9), (-7, 9)):
        spark(sc, f, u, v, 1.2, 'petal_ice')


@item('fire_plume', deg=50.0, long=True)
def plume_(P, f, sc):
    sc.cap(f, -15, -0.5, 0.5, -6, 0, 0.8, 'bone')
    pts = [(-8, 0)]
    for t in np.linspace(0, 1, 10)[1:]:
        pts.append((-8 + 23 * t, 4.6 * math.sin(math.pi * t ** 0.75) + 2.5 * t * t))
    pts += [(-8 + 23 * t, -3.6 * math.sin(math.pi * t ** 0.75) + 2.5 * t * t) for t in np.linspace(1, 0, 10)[1:-1]]
    shape(sc, f, pts, 'feather', 'dome', 0.6)
    for t in np.linspace(0.12, 0.9, 7):
        u = -8 + 23 * t
        emb(sc, f, [(u, 2.5 * t * t), (u - 2.5, 4.0 * math.sin(math.pi * t ** 0.75) + 2.5 * t * t)], 0.22, -1)
    emb(sc, f, [(-8, 0), (14, 2.4)], 0.3, 1)
    for u, v in ((-6, -5), (-2, 5.8)):
        ell(sc, f, u, v, 2.6, 0.9, 'sun', rot=25 if v > 0 else -25, edge=True)


@item({'leopard_pelt': dict(mat='fur_tan', spots='leather'), 'moss_pelt': dict(mat='fur_moss', spots='moss')}, deg=90.0)
def pelt_(P, f, sc):
    pts = [(12, -3), (14, -8), (10, -9), (7, -13), (2, -11), (-5, -12), (-9, -14), (-12, -9), (-11, -3), (-13, 3), (-11, 9), (-13, 13),
           (-8, 12), (-3, 11), (3, 13), (6, 10), (11, 12), (12, 6), (13, 1)]
    shape(sc, f, pts, P.mat, 'dome', 0.5)
    rnd = np.random.RandomState(4)
    for _ in range(9 if P.spots == 'leather' else 6):
        u, v = rnd.uniform(-9, 9), rnd.uniform(-8, 8)
        if P.spots == 'leather':
            sc.ring(f, u, v, 1.4, 0.55, 'leather', edge=False)
        else:
            sc.disc(f, u, v, rnd.uniform(1.4, 2.8), 'moss', edge=False)
    for k in range(5):
        emb(sc, f, [(10 - 5 * k, -6), (8 - 5 * k, -3)], 0.22, -1)
    stroke(sc, f, [(11, 12), (14, 9), (15, 13)], [0.6, 0.5, 0.2], 'string')


# ---- 杯・ジェム ---------------------------------------------------------------
@item({'trophy_' + k: dict(mat=m, gem=g) for k, (m, g) in {'arena_ten': ('gold', 'ruby'), 'card_master': ('silver', 'sapphire'),
      'dungeon_all': ('gold', 'emerald'), 'mount_max': ('copper', 'topaz'), 'secret_all': ('gold', 'amethyst')}.items()}, deg=90.0)
def cup_(P, f, sc):
    for sg in (-1, 1):
        stroke(sc, f, [(9, sg * 8), (10, sg * 13), (4, sg * 13.5), (1, sg * 7.5)], [1.1, 1.2, 1.1, 1.0], P.mat)
    face(sc, f, [(-9.5, -7.5), (-9.5, 7.5), (-13, 9), (-13, -9)], 'darkwood', 3)
    face(sc, f, [(-8.5, -6), (-8.5, 6), (-9.5, 7.5), (-9.5, -7.5)], 'darkwood', 5, edge=False)
    sc.cap(f, -8.5, 0, 2.2, -2, 0, 1.4, P.mat)
    sc.cap(f, -5, -2.2, 0.7, -5, 2.2, 0.7, P.mat)
    shape(sc, f, [(11, -10.5), (11, 10.5), (6, 9.5), (0, 6), (-2, 0), (0, -6), (6, -9.5)], P.mat, 'dome', 0.9)
    ell(sc, f, 11, 0, 1.9, 10.5, P.mat, mode='flat', edge=False)
    sc.bump(ellm(f, 11.2, 0, 1.3, 9.4), -2)
    sc.disc(f, 4.5, 0, 2.6, P.gem)
    sc.bump(segm(f, [(5.5, -1), (5.5, -1)], 0.6), 2)


def brilliant_at(sc, f, u, w, h, mat):
    pts = [(u + h / 2, -w * 0.3), (u + h / 2, w * 0.3), (u + h * 0.18, w / 2), (u - h / 2, 0), (u + h * 0.18, -w / 2)]
    shape(sc, f, pts, mat, 'roof', 0.7)
    for a in (-0.3, 0.3):
        emb(sc, f, [(u + h / 2, w * a), (u + h * 0.18, w * a * 0.4), (u - h / 2, 0)], 0.22, -1)
    emb(sc, f, [(u + h * 0.18, -w / 2), (u + h * 0.18, w / 2)], 0.22, -1)
    sc.bump(polym(f, [(u + h / 2, -w * 0.3), (u + h / 2, w * 0.3), (u + h * 0.18, w * 0.12), (u + h * 0.18, -w * 0.12)]), 1)


GEM_EL = {'fire': 'ruby', 'water': 'sapphire', 'earth': 'amber', 'air': 'wind', 'thunder': 'topaz'}


@item({'gem_%s_%d' % (e, t): dict(mat=m, tier=t, fill=[0, 0.6, 0.68, 0.76, 0.86, 0.93, 0.95][t]) for e, m in GEM_EL.items() for t in range(1, 7)},
      deg=90.0)
def gem_(P, f, sc):
    t = P.tier
    if t == 1:
        shape(sc, f, [(10, -3), (8, 8), (-1, 12), (-10, 6), (-11, -4), (-3, -11), (6, -9)], P.mat, 'roof', 0.8)
        emb(sc, f, [(10, -3), (1, 1), (-10, 6)], 0.25, -1)
        sc.disc(f, -9, 11, 2.6, 'stone')
    elif t == 2:
        ell(sc, f, 0, 0, 13, 10, P.mat, rot=20)
        sc.bump(ellm(f, 5, -4, 3, 2, 20), 2)
    elif t in (3, 4):
        brilliant_at(sc, f, 0, 26 if t == 4 else 24, 20, P.mat)
    else:
        stroke(sc, f, [(3, -12), (-5, -9), (-11, 0), (-5, 9), (3, 12)], [1.4, 1.5, 1.6, 1.5, 1.4], 'gold')
        sc.disc(f, -12.5, 0, 2.0, 'gold')
        brilliant_at(sc, f, 2.5, 24, 19, P.mat)
        for sg in (-1, 1):
            sc.disc(f, 3.5, sg * 12.2, 1.8, 'gold', edge=False)
        if t == 6:
            for u, v, r in ((14, -12, 2.4), (11, 13, 1.6), (-8, 13, 2.0)):
                spark(sc, f, u, v, r, P.mat)


# ---- 並べる -------------------------------------------------------------------
NAMES = sorted(n for n in A.ART if n not in GEAR)


def three(name):
    P = ITEMS[name]
    return finish(place(name, P, fill=P.fill), 'a3' + name)


def jitter(P, rnd, amt=0.15):
    out = {}
    for k, v in vars(P).items():
        if k in ('deg', 'fill', 'tier', 'set_', 'seed') or isinstance(v, (bool, str, int, tuple)):
            out[k] = v
        elif isinstance(v, float):
            out[k] = v * (1 + rnd.uniform(-amt, amt))
        elif isinstance(v, list) and v and isinstance(v[0], tuple):
            out[k] = [tuple(x * (1 + rnd.uniform(-amt, amt)) if isinstance(x, float) else x for x in t) for t in v]
        else:
            out[k] = v
    return NS(**out)


_REFS = {}
REFS = ['wolf_fang', 'old_coin', 'frost_crystal', 'heat_orb', 'skill_book', 'travel_scroll', 'key_gale_cave', 'leopard_pelt']


def three_five(name, n=10):
    rnd = np.random.RandomState(sum(map(ord, name)) * 7 + len(name))
    if not _REFS:
        _REFS.update({r: place(r, ITEMS[r], ITEMS[r].fill).big.mat >= 0 for r in REFS})
    refs = [m for r, m in _REFS.items() if r != name]
    P0 = ITEMS[name]
    best = None
    for _ in range(n):
        P = jitter(P0, rnd)
        P.deg = (45 if P0.long else P0.deg) + rnd.uniform(-9, 9)
        fill = P0.fill * rnd.uniform(0.84, 0.97)
        sc = place(name, P, fill=fill)
        val = M2.score(sc.big.mat >= 0, refs)
        if best is None or val > best[0]:
            best = (val, sc)
    return finish(best[1], 'a35' + name)


def sheet(fn, file, names):
    K, C = 3, 10
    W, H = N * K + 6, N * K + 14
    im = Image.new('RGBA', (C * W, ((len(names) + C - 1) // C) * H), (150, 148, 150, 255))
    d = ImageDraw.Draw(im)
    for i, n in enumerate(names):
        x, y = (i % C) * W, (i // C) * H
        im.alpha_composite(Image.fromarray(np.asarray(fn(n), np.uint8), 'RGBA').resize((N * K, N * K), Image.NEAREST), (x + 3, y))
        d.text((x + 2, y + N * K), n[:17], fill=(10, 10, 14, 255))
    im.save(os.path.join(A.PREVIEW, file))
    print(file, len(names))


def main(args):
    os.makedirs(A.PREVIEW, exist_ok=True)
    missing = [n for n in NAMES if n not in ITEMS]
    assert not missing, missing
    names = [n for n in NAMES if not args or any(a in n for a in args)]
    sheet(three, 'item_all3.png', names)
    sheet(three_five, 'item_all35.png', names)


if __name__ == '__main__':
    main(sys.argv[1:])
