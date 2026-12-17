#!/usr/bin/env python3
"""アイテムの形をゼロから作った試し(依頼者の指示 2026-11-17「さっき生成した画像を参考にせず、完全にゼロベースから 3 と 3+5 のやり方で」)。
今の絵(item_art3)は見ない。形は品の名前(ja_jp.json)の意味と、3(形の言語)の決まりだけから決める。武器・防具・装飾品は除く。

  3   形の言語: 品ごとに主役の図形を名前の意味から決める(丸 = やわらか・円満、四角 = 重い・確か、三角 = 鋭い・危ない)。
      大・中・小の配分、左右を揃えない、抜き(穴・割れ目・すき間)、なびく物、その物らしさの誇張。
  3+5 3 の寸法を土台に、数値を少しずつ揺らした下絵を 10 枚ずつ作り、5(アイコンの講評)の決まりで影絵の点数を付けて 1 枚選ぶ。

名前から決めた主役の例:
  澱薬 = 底に澱の沈んだ細い薬瓶 / 葬列の鈴 = 柄に段々に付いた神楽鈴と黒い垂れ布 / 呪いの藁 = 釘を打たれた藁人形 /
  家の鍵 = 持ち手が家の形 / 馬の笛 = 馬の頭の形の笛 / 泥炭の塊 = 切り出した煉瓦の形 / 塩の結晶 = 骸晶(階段状にくぼむ立方体) /
  ジェム = 属性ごとに形を変える(火 = 三角、水 = しずく、地 = 六角、風 = 丸、雷 = 菱形)。段が上がると、原石 → 磨き → 刻面 → 大粒 → 台座 → 光。
  鍵と証 = ダンジョンごとに持ち手と紋を変える。記念品 = 名前どおり 盾・札・杯・鍵・蹄鉄。

  python3 tools/item_shape_zero.py   → tools/preview/item_zero3.png、item_zero35.png
"""
import math
import os
import sys
from types import SimpleNamespace as NS

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import item_art3 as A                    # noqa: E402
import item_shape_demo as M1             # noqa: E402
import item_shape_demo2 as M2            # noqa: E402
from item_shape_demo2 import place, finish, R, N    # noqa: E402
from item_shape_all import (polym, mask_add, shape, ell, ellm, face, segm, emb, stroke, arc, across, spark,   # noqa: E402
                            leaf_at, jitter, GEAR)
from item_shape_demo3 import tube        # noqa: E402

Z = {}


def item(names, deg=90.0, long=False, fill=0.9, **kw):
    if isinstance(names, str):
        names = {names: {}}

    def deco(fn):
        for nm, extra in names.items():
            p = dict(kw)
            p.update(extra)
            fl = p.pop('fill', fill)
            Z[nm] = NS(ext=(-14.0, 14.0, 28.0), deg=p.pop('deg', deg), long=long, fill=fl, **p)
            M2.BUILD['z:' + nm] = lambda P, fn=fn: (P.ext[0], P.ext[1], P.ext[2], lambda f, sc: fn(P, f, sc))
        return fn
    return deco


def reg(n, r, rot=0.0, u0=0.0, v0=0.0, rv=None):
    return [(u0 + r * math.cos(rot + 2 * math.pi * i / n), v0 + (rv or r) * math.sin(rot + 2 * math.pi * i / n)) for i in range(n)]


def supere(a, b, p=4.0, u0=0.0, v0=0.0, n=28):
    out = []
    for i in range(n):
        t = 2 * math.pi * i / n
        c, s = math.cos(t), math.sin(t)
        out.append((u0 + a * np.sign(c) * abs(c) ** (2 / p), v0 + b * np.sign(s) * abs(s) ** (2 / p)))
    return out


def scale(pts, k, u0=0.0, v0=0.0):
    return [(u0 + (u - u0) * k, v0 + (v - v0) * k) for u, v in pts]


def iso_box(sc, f, u, v, w, h, d, mat, tones=(4, 3, 2), edge=True):
    """(u, v) = 前の面の左下。w = 幅、h = 高さ、d = 奥行き(右上へ)。"""
    dx, dy = d * 0.55, d * 0.5
    face(sc, f, [(u, v), (u + h, v), (u + h, v + w), (u, v + w)], mat, tones[1], edge)
    face(sc, f, [(u + h, v), (u + h + dy, v + dx), (u + h + dy, v + w + dx), (u + h, v + w)], mat, tones[0], False)
    face(sc, f, [(u, v + w), (u + h, v + w), (u + h + dy, v + w + dx), (u + dy, v + w + dx)], mat, tones[2], False)


def fang_body(sc, f, L, bend, r, root, crown, split=0.3, u0=None, v0=None):
    ctrl = arc(5, L, bend, -L * 0.45 if u0 is None else u0, -L * 0.15 if v0 is None else v0, 90 + bend / 2)
    pts = M1.spline(ctrl, [r * 0.8, r, r * 0.8, r * 0.42, 0.08])
    k = int(len(pts) * split)
    if k:
        tube(sc, f, pts[:k + 1], root)
    tube(sc, f, pts[k:], crown, edge=k > 0)
    return pts, k


def at(pts, t):
    return pts[max(0, min(len(pts) - 1, int(len(pts) * t)))]


# ---- 牙・角・爪 ---------------------------------------------------------------
@item('wolf_fang', deg=55.0, long=True)
def wolf_(P, f, sc):
    pts, k = fang_body(sc, f, 26.0, 50.0, 4.4, 'horn', 'ivory', 0.34)
    u, v, r = at(pts, 0.12)
    sc.cut(ellm(f, u, v, 1.0, 1.0))                                     # 紐を通す穴(抜き)
    stroke(sc, f, [(u, v), (u - 3, v - 4), (u - 1, v - 9), (u - 5, v - 12)], [0.55, 0.5, 0.45, 0.2], 'leather', edge=False)
    across(sc, f, pts, k, 0.4, -1)


@item('frost_fang', deg=55.0, long=True)
def frostf_(P, f, sc):
    pts, k = fang_body(sc, f, 25.0, 60.0, 4.2, 'bone', 'white', 0.28)
    for t, L in ((0.42, 5.0), (0.55, 3.6), (0.68, 2.4), (0.8, 1.6)):     # 下側から垂れるつらら
        u, v, r = at(pts, t)
        shape(sc, f, [(u + 0.9, v + r * 0.5), (u - 0.9, v + r * 0.5), (u - 0.5, v + r + L)], 'ice', 'roof')
    for t in (0.4, 0.6, 0.75):
        u, v, r = at(pts, t)
        sc.bump(segm(f, [(u + r * 0.3, v - r * 0.7), (u + r * 0.3, v - r * 0.7)], 0.5), 2)


@item('glass_fang', deg=55.0, long=True)
def glassf_(P, f, sc):
    pts, k = fang_body(sc, f, 26.0, 44.0, 4.6, 'sand_glass', 'sand_glass', 0.0)
    rnd = np.random.RandomState(3)
    for _ in range(9):
        u, v, r = at(pts, rnd.uniform(0.1, 0.7))
        sc.bump(segm(f, [(u + rnd.uniform(-r, r) * 0.5, v + rnd.uniform(-r, r) * 0.5)] * 2, 0.35), -2)
    for t in (0.25, 0.5):
        u, v, r = at(pts, t)
        sc.ring(f, u, v - r * 0.2, r * 0.25, 0.2, 'glass', edge=False)


@item('king_fang', deg=55.0, long=True)
def kingf_(P, f, sc):
    pts, k = fang_body(sc, f, 28.0, 58.0, 5.4, 'horn', 'ivory', 0.3)
    u, v, r = pts[k]
    g = f.sub(u, v, -25)
    shape(sc, g, [(-1.2, -r - 0.6), (1.2, -r - 0.6), (3.6, -r * 0.6), (1.8, -r * 0.2), (3.8, 0.2), (1.8, r * 0.5), (3.6, r + 0.4),
                  (1.2, r + 0.8), (-1.2, r + 0.8)], 'gold', 'dome', 0.8)
    sc.disc(g, 0.2, 0.1, 1.1, 'ruby', edge=False)


@item('wind_fang', deg=55.0, long=True)
def windf_(P, f, sc):
    pts, k = fang_body(sc, f, 26.0, 46.0, 4.8, 'bone', 'wind', 0.25)
    for t, rr in ((0.38, 1.3), (0.55, 1.0), (0.7, 0.7)):                 # 風の抜ける穴
        u, v, r = at(pts, t)
        sc.cut(ellm(f, u, v, rr * 1.4, rr))
    u, v, r = at(pts, 0.5)
    stroke(sc, f, [(u - 6, v + 7), (u, v + 8), (u + 5, v + 5)], [0.3, 0.35, 0.1], 'white', edge=False)


@item('worm_fang', deg=90.0)
def worm_(P, f, sc):
    pts = stroke(sc, f, [(-6, -13), (2, -8), (6, 0), (4, 8), (-3, 13)], [2.6, 3.2, 3.4, 3.0, 2.2], 'bone')
    for t, L in ((0.2, 4.0), (0.37, 5.5), (0.54, 6.5), (0.7, 5.0), (0.86, 3.6)):     # 顎に並ぶ歯
        u, v, r = at(pts, t)
        j = int(len(pts) * t)
        (u0, v0, _), (u1, v1, _) = pts[max(0, j - 1)], pts[min(len(pts) - 1, j + 1)]
        du, dv = u1 - u0, v1 - v0
        ll = math.hypot(du, dv) or 1
        nu, nv = -dv / ll, du / ll
        if nu > 0:
            nu, nv = -nu, -nv
        bu, bv = u + nu * r * 0.6, v + nv * r * 0.6
        shape(sc, f, [(bu + du / ll * 1.2, bv + dv / ll * 1.2), (bu - du / ll * 1.2, bv - dv / ll * 1.2), (bu + nu * L, bv + nv * L)], 'ice', 'roof')
    for t in (0.3, 0.6):
        across(sc, f, pts, int(len(pts) * t), 0.35, -1)


@item('quartz_tusk', deg=48.0, long=True)
def quartz_(P, f, sc):
    sc.cap(f, -13, 0, 4.2, -9, 0, 4.4, 'bone')
    shape(sc, f, [(-9, -4.6), (4, -3.8), (14, 0), (4, 3.2), (-9, 4.2)], 'quartz', 'roof', 0.9)
    emb(sc, f, [(-9, -1.2), (6, -0.6), (14, 0)], 0.25, -1)
    emb(sc, f, [(-9, 1.8), (5, 1.4)], 0.25, 1)
    for u in (-11.5, -10):
        emb(sc, f, [(u, -4.2), (u, 4.2)], 0.3, -1)


@item('ibex_horn', deg=90.0)
def ibex_(P, f, sc):
    pts = stroke(sc, f, [(-13, -3), (-4, -9), (7, -7), (12, 2), (7, 9), (0, 7), (0.5, 2), (4, 1.5)], [4.6, 4.4, 4.0, 3.4, 2.6, 1.8, 1.0, 0.25], 'ice')
    for i in range(10):
        across(sc, f, pts, int(len(pts) * (0.05 + 0.065 * i)), 0.32, -1)


@item('queen_claw', deg=90.0)
def queenc_(P, f, sc):
    pts = stroke(sc, f, [(-12, -6), (-4, -8), (6, -4), (11, 4), (6, 11)], [5.0, 4.6, 3.4, 1.8, 0.1], 'petal_ice')
    for v, h in ((-10.5, 4.0), (-7.5, 5.5), (-4.5, 4.0)):                # 根元の冠の突起
        shape(sc, f, [(-12.5, v - 1.4), (-12.5, v + 1.4), (-12.5 - h, v)], 'silver', 'roof')
    sc.cap(f, -12, -11.5, 1.2, -12, -2.5, 1.2, 'silver')
    for t in (0.5, 0.7):
        u, v, r = at(pts, t)
        sc.bump(segm(f, [(u + r * 0.4, v - r * 0.5)] * 2, 0.6), 2)


@item('bison_crystal', deg=90.0)
def bison_(P, f, sc):
    pts = stroke(sc, f, [(-12, 8), (-8, -2), (-1, -8)], [4.6, 4.2, 3.4], 'horn')
    for t in (0.25, 0.5, 0.75):
        across(sc, f, pts, int(len(pts) * t), 0.4, -1)
    shape(sc, f, [(-3, -11), (1, -4.5), (13, 3), (11, -3), (6, -12)], 'amethyst', 'roof', 0.9)
    shape(sc, f, [(2, -7), (7, -5), (5, 4), (1, 0)], 'amethyst', 'roof', 0.9)


@item('deer_antler', deg=90.0)
def antler_(P, f, sc):
    sc.disc(f, -12, 6, 3.0, 'bone')
    main = stroke(sc, f, [(-12, 6), (-5, 3), (2, -2), (8, -5), (13, -6)], [2.4, 2.2, 1.9, 1.5, 0.3], 'horn')
    for (u0, v0), (u1, v1), r in (((-6, 3.5), (-1, 12), 1.5), ((0, -1), (7, 6), 1.3), ((5, -4), (12, 2), 1.0), ((-2, 0.5), (1, -12), 1.2)):
        stroke(sc, f, [(u0, v0), ((u0 + u1) / 2 + 1.5, (v0 + v1) / 2), (u1, v1)], [r, r * 0.7, 0.15], 'horn')


# ---- 薬・鈴・鍵・本・巻物 -----------------------------------------------------
@item({'ward_poison': dict(liq='liq_green'), 'ward_bleed': dict(liq='liq_red'), 'ward_stun': dict(liq='liq_yellow')}, deg=78.0, long=True,
      w=4.2, h=19.0)
def ward_(P, f, sc):
    w, h = P.w, P.h
    sc.cap(f, -h / 2, 0, w, h / 2 - 3, 0, w, 'glass')
    lq = segm(f, [(-h / 2, 0), (h * 0.18, 0)], w - 0.9) & (sc.big.mat >= 0)
    sc.big.put(lq, P.liq, 3)
    sed = segm(f, [(-h / 2, 0), (-h / 2 + 3.5, 0)], w - 0.9) & (sc.big.mat >= 0)
    sc.big.put(sed, P.liq, 1)                                            # 底の澱
    for u, v in ((-h / 2 + 4.5, -1.6), (-h / 2 + 6, 1.4), (-h / 2 + 8.5, -0.5)):
        sc.bump(segm(f, [(u, v)] * 2, 0.45), -1)
    sc.cap(f, h / 2 - 3, 0, w * 0.65, h / 2 + 0.5, 0, w * 0.6, 'glass')
    sc.cap(f, h / 2, 0, w * 0.7, h / 2 + 3, 0, w * 0.75, 'cloth_red')     # 蝋の封
    stroke(sc, f, [(h / 2 + 2, w * 0.6), (h / 2 + 0.5, w + 2), (h / 2 - 3, w + 2.5)], [0.6, 0.5, 0.2], 'cloth_red', edge=False)
    face(sc, f, [(2, -w + 0.4), (2, w - 0.4), (-3, w - 0.4), (-3, -w + 0.4)], 'paper', 4, edge=False)
    emb(sc, f, [(0.5, -2), (0.5, 2)], 0.25, -2)
    sc.bump(segm(f, [(h * 0.3, -w * 0.5), (-h * 0.3, -w * 0.5)], 0.5), 2)


@item('funeral_bell', deg=82.0, long=True)
def suzu_(P, f, sc):
    stroke(sc, f, [(-4, 1.2), (-8, 6), (-14, 5), (-13, 10)], [0.9, 0.9, 0.8, 0.3], 'black')
    stroke(sc, f, [(-4, -1.2), (-9, -3), (-12, -1), (-15, -3)], [0.9, 0.9, 0.7, 0.3], 'black')
    sc.cap(f, -14, 0, 1.2, 2, 0, 1.2, 'darkwood')
    for u, n, r in ((2.5, 3, 2.4), (6.5, 2, 2.2), (10.2, 1, 2.0)):
        for i in range(n):
            v = (i - (n - 1) / 2) * r * 2.1
            sc.disc(f, u, v, r, 'gold')
            emb(sc, f, [(u - r * 0.4, v - r * 0.5), (u - r * 0.4, v + r * 0.5)], 0.25, -2)
    sc.cap(f, -4, -1.6, 1.0, -4, 1.6, 1.0, 'cloth_red')


KEY_BOW = {'gale_cave': ('swirl', 'silver', 'wind'), 'root_hollow': ('root', 'wood', 'emerald'), 'overgrown_temple': ('block', 'stone', 'liq_green'),
           'wish_shrine': ('star', 'gold', 'topaz'), 'bandit_fort': ('cross', 'iron', 'ruby'), 'goblin_fort': ('crude', 'rust', 'amber'),
           'dead_city': ('skull', 'bone', 'jet'), 'puppet_manor': ('wing', 'brass', 'amethyst'), 'ice_fortress': ('flake', 'ice', 'sapphire'),
           'bergholm_mine': ('pick', 'copper', 'silver')}


def key_body(sc, f, metal, bit='plain', L=17.0):
    if bit == 'plain':
        shape(sc, f, [(-L / 2, 0.4), (-L / 2, 5), (-L / 2 + 2.2, 5), (-L / 2 + 2.2, 3.4), (-L / 2 + 3.6, 3.4), (-L / 2 + 3.6, 5), (-L / 2 + 5.6, 5),
                      (-L / 2 + 5.6, 0.4)], metal, 'flat', 1.2)
    sc.cap(f, -L / 2 - 0.5, 0, 1.2, L / 2, 0, 1.3, metal)
    sc.cap(f, L / 2 - 1.5, -2.2, 0.9, L / 2 - 1.5, 2.2, 0.9, metal)


def bow(sc, f, kind, metal, gem, u, k=1.0):
    if kind == 'swirl':
        sc.ring(f, u + 4.5 * k, 0, 4.0 * k, 1.1, metal)
        stroke(sc, f, [(u + 4.5 * k, 0), (u + 6 * k, 1.5 * k), (u + 7 * k, -1 * k), (u + 5 * k, -3 * k)], [0.8, 0.8, 0.7, 0.4], metal, edge=False)
        sc.disc(f, u + 4.5 * k, 0, 1.2, gem, edge=False)
    elif kind == 'root':
        for a in (-50, -10, 30, 70):
            g = f.sub(u, 0, a - 20)
            stroke(sc, g, [(0, 0), (3 * k, 1.5), (6.5 * k, -0.5), (8 * k, 1.5)], [1.2, 1.0, 0.7, 0.2], metal)
        sc.disc(f, u + 1.5, 0, 1.8, gem)
    elif kind == 'block':
        shape(sc, f, [(u, -5 * k), (u + 8 * k, -5.5 * k), (u + 9 * k, 4.5 * k), (u + 0.5, 5 * k)], metal, 'roof', 0.5)
        sc.cut(polym(f, [(u + 3 * k, -1.5 * k), (u + 6 * k, -1.5 * k), (u + 6 * k, 1.5 * k), (u + 3 * k, 1.5 * k)]))
        for uu, vv in ((u + 7.5 * k, -4 * k), (u + 1.5, 3.5 * k)):
            sc.disc(f, uu, vv, 1.4, 'moss', edge=False)
    elif kind == 'star':
        pts = []
        for i in range(10):
            r = 6.0 * k if i % 2 == 0 else 2.6 * k
            a = math.pi / 2 + 2 * math.pi * i / 10
            pts.append((u + 5.5 * k + r * math.sin(a), r * math.cos(a)))
        shape(sc, f, pts, metal, 'roof', 0.7)
        sc.disc(f, u + 5.5 * k, 0, 1.6, gem, edge=False)
    elif kind == 'cross':
        sc.cap(f, u, -5 * k, 1.2, u, 5 * k, 1.2, metal)
        sc.cap(f, u, 0, 1.6, u + 6 * k, 0, 1.8, 'leather')
        sc.disc(f, u + 7.5 * k, 0, 2.0, gem)
    elif kind == 'crude':
        shape(sc, f, [(u, -2), (u + 3 * k, -6 * k), (u + 8 * k, -4 * k), (u + 9 * k, 2 * k), (u + 5 * k, 6 * k), (u + 1, 3)], metal, 'dome', 0.6)
        sc.cut(ellm(f, u + 5 * k, 0, 2.0 * k, 1.6 * k))
        for uu, vv in ((u + 7 * k, -3.5 * k), (u + 2, 4)):
            sc.disc(f, uu, vv, 0.7, 'iron_dark', edge=False)
    elif kind == 'skull':
        ell(sc, f, u + 5 * k, 0, 5.0 * k, 4.6 * k, metal)
        for vv in (-1.8 * k, 1.8 * k):
            sc.big.put(ellm(f, u + 5.5 * k, vv, 1.4 * k, 1.2 * k) & (sc.big.mat >= 0), gem, 1)
        emb(sc, f, [(u + 1.5 * k, -1.5 * k), (u + 1.5 * k, 1.5 * k)], 0.3, -2)
    elif kind == 'wing':
        for sg in (-1, 1):
            shape(sc, f, [(u, 0), (u + 2 * k, sg * 2 * k), (u + 7 * k, sg * 6.5 * k), (u + 4 * k, sg * 7.5 * k), (u + 0.5, sg * 4 * k)], metal, 'dome', 0.6)
            sc.cut(ellm(f, u + 3.5 * k, sg * 4.2 * k, 1.2 * k, 1.0 * k))
        sc.disc(f, u + 1, 0, 1.8, gem)
    elif kind == 'flake':
        for i in range(6):
            a = 2 * math.pi * i / 6
            sc.cap(f, u + 5 * k, 0, 0.9, u + 5 * k + 5.2 * k * math.cos(a), 5.2 * k * math.sin(a), 0.6, metal)
        sc.disc(f, u + 5 * k, 0, 1.8, gem)
    elif kind == 'pick':
        stroke(sc, f, [(u + 6 * k, -7 * k), (u + 8 * k, 0), (u + 6 * k, 7 * k)], [0.5, 1.6, 0.5], metal)
        sc.cap(f, u, 0, 1.2, u + 7.5 * k, 0, 1.2, 'wood')
        sc.disc(f, u + 4 * k, 0, 1.2, gem, edge=False)


@item({'key_' + d: dict(kind=b[0], metal=b[1], gem=b[2]) for d, b in KEY_BOW.items()}, deg=45.0, long=True)
def dkey_(P, f, sc):
    key_body(sc, f, P.metal if P.metal not in ('wood', 'stone') else 'brass')
    bow(sc, f, P.kind, P.metal, P.gem, 8.0)


@item('house_key', deg=45.0, long=True)
def hkey_(P, f, sc):
    key_body(sc, f, 'iron')
    shape(sc, f, [(7.5, -5), (12, -5), (16, 0), (12, 5), (7.5, 5)], 'iron', 'dome', 0.6)     # 家の形の持ち手
    sc.cut(polym(f, [(8.5, -1.2), (11.5, -1.2), (11.5, 1.2), (8.5, 1.2)]))                 # 戸口
    shape(sc, f, [(12.2, 2.0), (15.0, 2.0), (15.0, 3.6), (13.6, 4.6), (12.2, 4.6)], 'cloth_red', 'flat')


@item('seal_key_shard', deg=45.0, long=True)
def sealk_(P, f, sc):
    sc.cap(f, -10, 0, 1.6, 3, 0, 1.6, 'brass')
    shape(sc, f, [(-10.5, 0.5), (-10.5, 6), (-7.5, 6), (-7.5, 4), (-5.5, 4), (-5.5, 6), (-3, 6), (-3, 0.5)], 'brass', 'flat', 1.2)
    shape(sc, f, [(3, -2.2), (5, -1.0), (4, 0.2), (6, 1.4), (3, 2.2)], 'brass', 'flat')
    for u, v in ((-8.5, 2.5), (-5, 2.5), (-1, 0)):
        sc.big.put(segm(f, [(u, v), (u + 1.5, v)], 0.35) & (sc.big.mat >= 0), 'sun', 6)
    for u, v, r in ((7, 3, 1.2), (9.5, -1.5, 0.9), (12, 2, 0.7)):
        spark(sc, f, u, v, r, 'sun')


@item('skill_book', deg=90.0)
def sbook_(P, f, sc):
    for i, a in enumerate((-30, -10, 10, 30)):                              # 開いた所から出る光
        g = f.sub(2, 0, a)
        shape(sc, g, [(4, -0.8), (13, -2.0), (13, 2.0), (4, 0.8)], 'sun', 'flat', 0.5, edge=False)
    shape(sc, f, [(2, 0), (-1, -13), (-10, -12), (-7, 0)], 'cloth_blue', 'flat')
    shape(sc, f, [(2, 0), (-1, 13), (-10, 12), (-7, 0)], 'cloth_blue', 'flat')
    shape(sc, f, [(3, 0), (1, -11.5), (-7.5, -10.5), (-5.5, 0)], 'paper', 'dome', 0.4, edge=False)
    shape(sc, f, [(3, 0), (1, 11.5), (-7.5, 10.5), (-5.5, 0)], 'paper', 'dome', 0.4, edge=False)
    for k in (0.3, 0.55, 0.8):
        emb(sc, f, [(2.6 - 2.2 * k, -10 * k), (-5.6 + 0.4 * k, -9 * k)], 0.2, -1)
    sc.ring(f, -1.5, 6, 2.6, 0.45, 'sapphire', edge=False)
    emb(sc, f, [(0.6, 6), (-3.5, 4.5), (-3.5, 7.5), (0.6, 6)], 0.25, 2)


@item('guide_book', deg=80.0)
def gbook_(P, f, sc):
    face(sc, f, [(13, 3), (13, 13), (4, 14), (4, 4)], 'paper', 5)                           # はみ出した地図
    emb(sc, f, [(11, 6), (9, 9), (10, 11), (7, 12)], 0.25, -2)
    sc.disc(f, 7, 12, 0.8, 'cloth_red', edge=False)
    iso_box(sc, f, -12, -11, 18, 22, 5, 'leather')
    face(sc, f, [(-11.4, 7.2), (9.4, 7.2), (12, 9.6), (-9, 9.6)], 'paper', 4, False)
    for v, mat in ((-7, 'cloth_red'), (-3, 'cloth_green'), (2, 'cloth_blue')):             # 付箋
        face(sc, f, [(10, v), (13, v), (13, v + 2.2), (10, v + 2.2)], mat, 4, False)
    sc.ring(f, -1.5, -2, 4.4, 0.8, 'brass', edge=False)                                    # 方位磁針の紋
    shape(sc, f, [(2.5, -2), (-1.5, -3), (-5.5, -2), (-1.5, -1)], 'cloth_red', 'flat', edge=False)


@item('travel_scroll', deg=40.0, long=True)
def tscroll_(P, f, sc):
    face(sc, f, [(-10, 2), (10, 2), (10, 13), (-10, 13)], 'paper', 4)
    sc.ring(f, 0, 7.5, 4.2, 0.45, 'wind', edge=False)                                      # 転移の陣
    for i in range(3):
        a = math.pi / 2 + 2 * math.pi * i / 3
        b = a + 2 * math.pi / 3
        emb(sc, f, [(4.2 * math.sin(a), 7.5 + 4.2 * math.cos(a)), (4.2 * math.sin(b), 7.5 + 4.2 * math.cos(b))], 0.25, 2)
    sc.cap(f, -10, 13, 1.6, 10, 13, 1.6, 'paper')
    sc.cap(f, -12.5, 0, 0.9, 12.5, 0, 0.9, 'darkwood')
    sc.cap(f, -10, 0, 3.2, 10, 0, 3.2, 'paper')
    sc.disc(f, -13, 0, 1.6, 'gold')
    sc.disc(f, 13, 0, 1.6, 'gold')
    for u, v in ((6, 15), (-4, 15.5), (11, 9)):
        spark(sc, f, u, v, 1.1, 'wind')


@item('charred_page', deg=20.0, long=True)
def charredpage_(P, f, sc):
    """焼けた頁(焼けた記録庫の捧げ物。2026-11-20): 古い羊皮紙の頁、右上の角が焼け焦げて燃えさしが赤く残る。"""
    face(sc, f, [(-9, 0), (9, 0), (9, 11), (4, 15), (-9, 15)], 'paper', 4)
    emb(sc, f, [(-6, 11), (3, 11)], 0.35, 2)
    emb(sc, f, [(-6, 8), (5, 8)], 0.35, 2)
    emb(sc, f, [(-6, 5), (4, 5)], 0.35, 2)
    sc.cap(f, 4, 15, 1.2, 9, 11, 1.2, 'darkwood')
    sc.disc(f, 7, 13, 1.6, 'cloth_red')
    sc.disc(f, 7, 13, 0.8, 'gold')


@item('tax_writ', deg=40.0, long=True)
def taxwrit_(P, f, sc):
    """徴税の証文(天秤の徴税人の捧げ物。2026-11-19): 巻いた証文に天秤の紋、赤い蝋の封に金の印。"""
    face(sc, f, [(-10, 2), (10, 2), (10, 13), (-10, 13)], 'paper', 4)
    emb(sc, f, [(-5, 9.5), (5, 9.5)], 0.35, 2)                                              # 天秤の竿
    emb(sc, f, [(0, 9.5), (0, 4.5)], 0.35, 2)                                               # 柱
    sc.ring(f, -5, 7.0, 1.6, 0.35, 'gold', edge=False)                                     # 皿
    sc.ring(f, 5, 7.0, 1.6, 0.35, 'gold', edge=False)
    sc.cap(f, -10, 13, 1.6, 10, 13, 1.6, 'paper')
    sc.cap(f, -12.5, 0, 0.9, 12.5, 0, 0.9, 'darkwood')
    sc.cap(f, -10, 0, 3.2, 10, 0, 3.2, 'paper')
    sc.disc(f, 6, 14.5, 2.6, 'cloth_red')                                                  # 蝋の封
    sc.disc(f, 6, 14.5, 1.2, 'gold')


# ---- 硬貨・印・証・記念品 -----------------------------------------------------
def coin(sc, f, pts_face, mat, th=1.8):
    side = [(u - th, v) for u, v in pts_face]
    shape(sc, f, side, mat, 'flat', 0.6)
    sc.bump(polym(f, side) & ~polym(f, pts_face), -1)
    shape(sc, f, pts_face, mat, 'dome', 0.35, edge=False)


@item('old_coin', deg=90.0)
def oldc_(P, f, sc):
    rnd = np.random.RandomState(2)
    pts = [(11 * math.cos(t) * rnd.uniform(0.92, 1.03) * 0.85, 12 * math.sin(t) * rnd.uniform(0.92, 1.03)) for t in np.linspace(0, 2 * math.pi, 15)[:-1]]
    coin(sc, f, pts, 'silver')
    sc.cut(polym(f, [(9, 6), (12, 9), (7, 12)]))                                           # 欠け
    emb(sc, f, [(-3, -5), (2, -5), (0, -2.5), (3, 0), (0, 2.5), (2, 5), (-3, 5), (-3, -5)], 0.4, -2)   # 冠
    sc.bump(segm(f, [(-6, 4)] * 2, 1.1), -2)                                               # 打ち刻印


@item('buyer_coin', deg=90.0)
def buyc_(P, f, sc):
    coin(sc, f, reg(8, 11.5, math.pi / 8, rv=12.5), 'gold')
    emb(sc, f, [(5, 0), (-5, 0)], 0.4, -2)
    emb(sc, f, [(3, -6), (3, 6)], 0.4, -2)
    for vv in (-6, 6):
        emb(sc, f, [(3, vv), (-1, vv - 2.4), (-1, vv + 2.4), (3, vv)], 0.35, -2)


@item('ferry_coin', deg=90.0)
def ferry_(P, f, sc):
    coin(sc, f, reg(18, 11.5, 0, rv=12.0), 'copper')
    sc.cut(polym(f, [(-7, -12), (-11, -7), (-13, -12)]))
    emb(sc, f, [(-2, -6), (-4, -3), (-4, 3), (-2, 6)], 0.45, -2)                          # 舟
    emb(sc, f, [(-3, 0), (5, 0)], 0.35, -2)
    emb(sc, f, [(4.5, 0), (0, 4)], 0.35, -2)


@item('arena_mark', deg=90.0)
def arena_(P, f, sc):
    for i in range(14):                                                                     # 月桂の輪(上が開く)
        a = math.radians(-150 + i * 22)
        u, v = 9.5 * math.cos(a) - 1, 9.5 * math.sin(a)
        leaf_at(sc, f, u, v, math.degrees(a) + 75, 4.0, 1.4, 'brass', vein=False)
    for sg in (-1, 1):                                                                      # 交差した刃
        g = f.sub(-1, 0, sg * 40)
        sc.cap(g, -12, 0, 0.8, 9, 0, 1.0, 'steel')
        sc.cap(g, -7, -2.2, 0.7, -7, 2.2, 0.7, 'brass')


@item('buyer_seal', deg=90.0)
def bseal_(P, f, sc):
    face(sc, f, [(-6, 1), (-6, 14), (-13, 13), (-13, 0)], 'paper', 5)                       # 押した紙
    face(sc, f, [(-7.5, 5), (-7.5, 10), (-11.5, 10), (-11.5, 5)], 'cloth_red', 3, False)
    emb(sc, f, [(-9.5, 6), (-9.5, 9)], 0.3, 2)
    ell(sc, f, -9, -6, 1.6, 5.4, 'brass', mode='flat')
    sc.cap(f, -8, -6, 3.4, -2, -6, 2.0, 'brass')
    sc.cap(f, -2, -6, 1.4, 5, -6, 1.6, 'darkwood')
    ell(sc, f, 8, -6, 5.0, 4.2, 'darkwood')
    sc.disc(f, 10, -4.5, 1.2, 'gold', edge=False)


@item('oath_crest', deg=90.0)
def oath_(P, f, sc):
    sc.disc(f, 0, 0, 11.5, 'iron')
    sc.bump(ellm(f, 0, 0, 11.5, 11.5) & ~ellm(f, 0, 0, 9.5, 9.5), 1)
    sc.cap(f, -13, 0, 1.3, 9, 0, 1.0, 'steel')                                              # 輪を貫く剣
    sc.cap(f, 4, -4, 0.9, 4, 4, 0.9, 'steel')
    sc.cap(f, 4, 0, 1.0, 8, 0, 1.0, 'leather')
    stroke(sc, f, [(-3, -12), (-1, -4), (-3, 4), (-1, 12)], [1.4, 1.5, 1.5, 1.2], 'cloth_red')
    rnd = np.random.RandomState(9)
    for _ in range(9):
        u, v = rnd.uniform(-10, 10), rnd.uniform(-10, 10)
        if u * u + v * v < 100:
            sc.big.put(segm(f, [(u, v)] * 2, rnd.uniform(0.7, 1.6)) & (sc.big.mat >= 0), 'rust', 3)


@item('warlord_badge', deg=90.0)
def warlord_(P, f, sc):
    for sg in (-1, 1):
        stroke(sc, f, [(3, sg * 7), (8, sg * 12), (14, sg * 10)], [2.0, 1.4, 0.15], 'bone')
    shape(sc, f, [(8, -9), (9, 0), (8, 9), (-2, 10), (-12, 3), (-13, -2), (-3, -10)], 'iron_dark', 'roof', 0.6)
    for u, v in ((6, -6.5), (6, 6.5), (-8, 2.5), (-1, -7)):
        sc.disc(f, u, v, 1.0, 'steel', edge=False)
    emb(sc, f, [(4, -4), (-6, 4)], 0.5, -2)
    emb(sc, f, [(4, 4), (-6, -4)], 0.5, -2)
    sc.ring(f, 11, 0, 1.8, 0.6, 'iron')


TOKEN = {'gale_cave': ('silver', 'wind', 'swirl'), 'root_hollow': ('wood', 'emerald', 'root'), 'overgrown_temple': ('stone', 'moss', 'pillar'),
         'wish_shrine': ('gold', 'topaz', 'star'), 'bandit_fort': ('iron', 'ruby', 'blades'), 'goblin_fort': ('rust', 'amber', 'fangs'),
         'dead_city': ('bone', 'jet', 'skull'), 'puppet_manor': ('brass', 'amethyst', 'doll'), 'ice_fortress': ('ice', 'sapphire', 'flake'),
         'bergholm_mine': ('copper', 'iron_dark', 'pick')}


@item({'token_' + d: dict(mat=t[0], field=t[1], sym=t[2]) for d, t in TOKEN.items()}, deg=90.0)
def token_(P, f, sc):
    stroke(sc, f, [(-6, -3), (-11, -6), (-14, -4)], [1.6, 1.4, 1.0], 'cloth_red')
    stroke(sc, f, [(-6, 3), (-12, 4), (-14, 8)], [1.6, 1.4, 1.0], 'cloth_red')
    sc.disc(f, 1, 0, 11.0, P.mat)
    sc.disc(f, 1, 0, 7.6, P.field, edge=True)
    s = P.sym
    if s == 'swirl':
        emb(sc, f, [(1 + 0.6 * t * math.sin(t), 0.6 * t * math.cos(t)) for t in np.linspace(0, 9, 24)], 0.45, 2)
    elif s == 'root':
        for vv in (-3, 0, 3):
            emb(sc, f, [(6, vv * 0.4), (1, vv), (-4, vv * 1.6)], 0.45, 2)
    elif s == 'pillar':
        sc.big.put(polym(f, [(6, -3), (6, 3), (-5, 3), (-5, -3)]) & (sc.big.mat >= 0), 'stone', 5)
        emb(sc, f, [(4, -1), (-4, -1)], 0.3, -1)
        emb(sc, f, [(4, 1), (-4, 1)], 0.3, -1)
    elif s == 'star':
        for i in range(5):
            a, b = 2 * math.pi * i / 5, 2 * math.pi * (i + 2) / 5
            emb(sc, f, [(1 + 5.5 * math.cos(a), 5.5 * math.sin(a)), (1 + 5.5 * math.cos(b), 5.5 * math.sin(b))], 0.4, 2)
    elif s == 'blades':
        emb(sc, f, [(6, -4), (-4, 4)], 0.6, 2)
        emb(sc, f, [(6, 4), (-4, -4)], 0.6, 2)
    elif s == 'fangs':
        for vv in (-2.5, 2.5):
            sc.big.put(polym(f, [(6, vv - 1.5), (6, vv + 1.5), (-3, vv)]) & (sc.big.mat >= 0), 'ivory', 5)
    elif s == 'skull':
        sc.big.put(ellm(f, 2, 0, 4.5, 4.0) & (sc.big.mat >= 0), 'bone', 4)
        for vv in (-1.6, 1.6):
            sc.big.put(ellm(f, 2.5, vv, 1.2, 1.0) & (sc.big.mat >= 0), 'jet', 1)
    elif s == 'doll':
        sc.big.put(ellm(f, 2, 0, 4.5, 4.5) & (sc.big.mat >= 0), 'white', 4)
        for vv in (-1.6, 1.6):
            sc.big.put(ellm(f, 2.6, vv, 0.8, 0.8) & (sc.big.mat >= 0), 'black', 1)
        emb(sc, f, [(2, -4.5), (-1, -2), (-1, 2), (2, 4.5)], 0.3, -1)
    elif s == 'flake':
        for i in range(3):
            a = math.pi * i / 3
            emb(sc, f, [(1 + 5.5 * math.cos(a), 5.5 * math.sin(a)), (1 - 5.5 * math.cos(a), -5.5 * math.sin(a))], 0.45, 2)
    elif s == 'pick':
        emb(sc, f, [(5, -5), (6.5, 0), (5, 5)], 0.6, 2)
        emb(sc, f, [(6, 0), (-5, 0)], 0.45, 2)
    sc.bump(ellm(f, 1, 0, 11, 11) & ~ellm(f, 1, 0, 9.5, 9.5), 1)


@item('trophy_arena_ten', deg=90.0)
def tarena_(P, f, sc):
    shape(sc, f, [(10, -10), (11.5, 0), (10, 10), (0, 10), (-13, 0), (0, -10)], 'gold', 'dome', 0.8)
    sc.bump(polym(f, [(8.5, -8), (9.8, 0), (8.5, 8), (0, 8), (-10.5, 0), (0, -8)]), -1)
    shape(sc, f, [(7, -6), (7, 6), (0, 6), (-6, 0), (0, -6)], 'cloth_red', 'dome', 0.4, edge=False)
    for i in range(10):                                                                        # 十の刻み
        emb(sc, f, [(10.6, -8 + i * 1.8), (9.2, -8 + i * 1.8)], 0.22, -2)
    emb(sc, f, [(5, -3.5), (-3, 3.5)], 0.5, 2)
    emb(sc, f, [(5, 3.5), (-3, -3.5)], 0.5, 2)


@item('trophy_card_master', deg=90.0)
def tcard_(P, f, sc):
    g = f.sub(1, 4, -18)
    face(sc, g, [(10, -6.5), (10, 6.5), (-10, 6.5), (-10, -6.5)], 'cloth_red', 3)
    g = f.sub(-1, -2, 10)
    face(sc, g, [(11, -7.5), (11, 7.5), (-11, 7.5), (-11, -7.5)], 'white', 5)
    sc.bump(polym(g, [(10, -6.5), (10, 6.5), (-10, 6.5), (-10, -6.5)]) & ~polym(g, [(9.2, -5.7), (9.2, 5.7), (-9.2, 5.7), (-9.2, -5.7)]), -1)
    shape(sc, g, [(-2, -4.5), (4, -4.5), (2, -2), (5, 0), (2, 2), (4, 4.5), (-2, 4.5)], 'gold', 'dome', 0.6, edge=False)  # 冠
    sc.disc(g, 1, 0, 1.0, 'sapphire', edge=False)


@item('trophy_dungeon_all', deg=90.0)
def tcup_(P, f, sc):
    shape(sc, f, [(-11, -7), (-11, 7), (-13, 8), (-13, -8)], 'gold', 'flat')
    sc.cap(f, -11, 0, 1.8, -1, 0, 1.2, 'gold')
    sc.disc(f, -5, 0, 2.0, 'emerald')
    shape(sc, f, [(12, -9), (12, 9), (4, 6), (0, 0), (4, -6)], 'gold', 'dome', 0.9)
    ell(sc, f, 12, 0, 1.8, 9, 'gold', mode='flat', edge=False)
    sc.bump(ellm(f, 12.1, 0, 1.2, 8), -2)
    for vv in (-4, 0, 4):
        sc.disc(f, 7, vv, 1.0, ['ruby', 'sapphire', 'topaz'][int(vv / 4) + 1], edge=False)


@item('trophy_secret_all', deg=45.0, long=True)
def tskey_(P, f, sc):
    key_body(sc, f, 'gold', L=16)
    for a in range(0, 360, 45):
        g = f.sub(13, 0, a)
        shape(sc, g, [(0, -1.2), (5.2, 0), (0, 1.2)], 'gold', 'roof')
    sc.disc(f, 13, 0, 3.0, 'gold')
    sc.disc(f, 13, 0, 1.8, 'amethyst', edge=False)
    sc.cut(ellm(f, 13, 0, 0.6, 0.6))


@item('trophy_ash_king', deg=90.0)
def tcrown_(P, f, sc):
    # 灰の王冠(灰に沈む王の記念品。2026-12-01): 灰に半ば埋もれた、くすんだ金の王冠。ぎざぎざの尖りの右端は折れ、額に王の青い炎の宝石
    shape(sc, f, [(-10.5, -14), (-10.5, 14), (-14, 12.5), (-14, -13)], 'white', 'dome', 0.4)            # 灰の山
    pts = [(-2, -12)]
    for v, top in ((-10.5, 6), (-5.2, 9), (0, 11.5), (5.2, 9), (10.5, 1.5)):                            # 尖り(右端は折れている)
        pts += [(top, v), (0.5 if v < 10 else -1, v + 2.6)]
    pts += [(-2, 12)]
    shape(sc, f, pts, 'gold', 'dome', 0.7)
    for v, top in ((-10.5, 6), (-5.2, 9), (0, 11.5), (5.2, 9)):
        sc.disc(f, top + 0.4, v, 1.1, 'ruby' if v == 0 else 'gold', edge=False)
    shape(sc, f, [(-1, -12.5), (-1, 12.5), (-10, 13), (-10, -13)], 'gold', 'dome', 0.9)                 # 額の帯
    emb(sc, f, [(-2.4, -12), (-2.4, 12)], 0.4, -2)
    emb(sc, f, [(-8.6, -12.3), (-8.6, 12.3)], 0.4, -2)
    sc.disc(f, -5.5, 0, 2.8, 'sapphire')                                                                # 王の青い炎の宝石
    sc.disc(f, -5.5, -7.5, 1.3, 'teal', edge=False)
    sc.disc(f, -5.5, 7.5, 1.3, 'teal', edge=False)
    shape(sc, f, [(-8.5, -13), (-7.5, -6), (-10.5, -1), (-11, -13)], 'white', 'dome', 0.3, edge=False)    # 帯にかかる灰


@item('trophy_mount_max', deg=90.0)
def tshoe_(P, f, sc):
    for sg in (-1, 1):                                                                         # 翼
        for i, L in enumerate((10, 8, 6)):
            g = f.sub(2 + i * 2.5, sg * 7, sg * (-70 + i * 20))
            leaf_at(sc, g, 0, 0, 0, L, 1.8, 'white', vein=False)
    g = f.sub(0, 0)
    q = np.hypot(g.U + 1, g.V)
    a = np.degrees(np.arctan2(g.U + 1, g.V))
    m = (np.abs(q - 8) < 2.6) & ~((a > 55) & (a < 125))
    mask_add(sc, m, 'copper', 'dome', 1.0)
    for ang in (-160, -120, -60, -20, 200, 160):
        r = math.radians(ang)
        sc.bump(segm(f, [(-1 + 8 * math.sin(r), 8 * math.cos(r))] * 2, 0.6), -2)


GEM_EL = {'fire': 'ruby', 'water': 'sapphire', 'earth': 'amber', 'air': 'wind', 'thunder': 'topaz'}


def gem_poly(el, k=1.0):
    if el == 'fire':
        return [(11 * k, 0), (-7 * k, -10 * k), (-9 * k, 0), (-7 * k, 10 * k)]
    if el == 'water':
        return [(12 * k, 0)] + [(-3 * k + 8.5 * k * math.cos(t), 8.5 * k * math.sin(t)) for t in np.linspace(0.3 * math.pi, 1.7 * math.pi, 14)]
    if el == 'earth':
        return reg(6, 10.5 * k, math.pi / 6)
    if el == 'air':
        return reg(16, 10.5 * k, 0, rv=9.0 * k)
    return [(12 * k, 3 * k), (1 * k, 7 * k), (-12 * k, -3 * k), (-1 * k, -7 * k)]


@item({'gem_%s_%d' % (e, t): dict(el=e, mat=m, tier=t, fill=[0, 0.58, 0.66, 0.74, 0.84, 0.92, 0.95][t]) for e, m in GEM_EL.items() for t in range(1, 7)},
      deg=90.0)
def gem_(P, f, sc):
    t, el = P.tier, P.el
    if t == 1:                                                                                 # 原石: 母岩に半分埋まる
        rnd = np.random.RandomState(len(el))
        pts = [(u * rnd.uniform(0.8, 1.05), v * rnd.uniform(0.8, 1.05)) for u, v in gem_poly(el, 0.8)]
        shape(sc, f, [(u + 2, v) for u, v in pts], P.mat, 'roof', 0.7)
        shape(sc, f, [(-3, -12), (-1, 0), (-3, 12), (-11, 10), (-12, -9)], 'stone', 'dome', 0.7)
        return
    if t >= 5:                                                                                 # 台座
        shape(sc, f, [(u - 0.5, v) for u, v in gem_poly(el, 1.28)], 'gold', 'flat', 1.2)
        for u, v in gem_poly(el, 1.12)[::max(1, len(gem_poly(el)) // 4)]:
            sc.disc(f, u - 0.5, v, 1.4, 'gold', edge=False)
    if t == 6:
        for i in range(8):
            a = 2 * math.pi * i / 8 + 0.4
            L = 15 if i % 2 == 0 else 12.5
            g = f.sub(L * math.cos(a), L * math.sin(a))
            spark(sc, g, 0, 0, 1.8 if i % 2 == 0 else 1.1, P.mat)
    pts = gem_poly(el, 1.0 if t >= 4 else 0.92)
    if t == 2:
        shape(sc, f, pts, P.mat, 'dome', 1.0, edge=t < 5)
        sc.bump(segm(f, [(5, -3)] * 2, 1.2), 2)
        return
    shape(sc, f, pts, P.mat, 'roof', 0.75, edge=t < 5)
    inner = scale(pts, 0.5, 1.0, 0)
    sc.bump(polym(f, inner), 1)
    if t >= 4:
        for (u, v), (iu, iv) in zip(pts[::max(1, len(pts) // 6)], inner[::max(1, len(pts) // 6)]):
            emb(sc, f, [(u, v), (iu, iv)], 0.2, -1)


# ---- 結晶・石・鉱石 -----------------------------------------------------------
@item('frost_crystal', deg=90.0)
def flake_(P, f, sc):
    for i in range(6):
        a = 2 * math.pi * i / 6 + 0.26
        L = 13 if i % 2 == 0 else 10                                                           # 長短を交互に(左右を揃えない)
        c, s = math.cos(a), math.sin(a)
        sc.cap(f, 0, 0, 1.6, L * c, L * s, 0.5, 'ice')
        for k in (0.45, 0.7):
            for sg in (-1, 1):
                b = a + sg * 0.75
                sc.cap(f, L * k * c, L * k * s, 0.7, L * k * c + 3.2 * (1 - k * 0.6) * math.cos(b), L * k * s + 3.2 * (1 - k * 0.6) * math.sin(b),
                       0.3, 'ice', edge=False)
    shape(sc, f, reg(6, 3.6, 0.26), 'petal_ice', 'roof')


@item('salt_crystal', deg=90.0)
def salt_(P, f, sc):
    top = [(4, -12), (9, 0), (4, 12), (-1, 0)]
    face(sc, f, [(-1, 0), (4, -12), (-8, -12), (-13, 0)], 'salt', 3)
    face(sc, f, [(-1, 0), (4, 12), (-8, 12), (-13, 0)], 'salt', 2, False)
    face(sc, f, top, 'salt', 5, False)
    for k, tone in ((0.75, 4), (0.5, 3), (0.27, 2)):                                           # 階段状のくぼみ(骸晶)
        face(sc, f, scale(top, k, 4, 0), 'salt', tone, False)
    for k in (0.75, 0.5):
        sc.big.tone[segm(f, scale(top, k, 4, 0) + [scale(top, k, 4, 0)[0]], 0.25) & (sc.big.mat >= 0)] = 1


@item('chief_shard', deg=60.0, long=True)
def chief_(P, f, sc):
    stroke(sc, f, [(-13, 4), (-7, -6), (0, 6), (7, -6), (13, 3)], [0.5, 0.6, 0.6, 0.5, 0.2], 'white')
    shape(sc, f, [(14, 0), (2, -4.5), (-14, 0), (2, 4.5)], 'wind', 'roof', 0.8)
    stroke(sc, f, [(-12, -5), (-5, 6), (3, -6), (10, 5)], [0.4, 0.5, 0.5, 0.15], 'white', edge=False)


@item('king_ice', deg=90.0)
def kingice_(P, f, sc):
    pts = [(12, -6), (13, 4), (6, 12), (-2, 11), (-12, 8), (-13, -11), (-3, -12), (4, -10)]
    shape(sc, f, pts, 'ice', 'roof', 0.9)
    sc.big.tone[polym(f, [(-12, 8), (-13, -11), (-10, -11), (-9.5, 8)]) & (sc.big.mat >= 0)] = 2    # 割れた面
    for v in (-8, -3, 2, 6):
        stroke(sc, f, [(-12.5, v), (-15, v - 1)], [0.9, 0.3], 'fur_gray', edge=False)
    emb(sc, f, [(10, -3), (3, 2), (5, 8)], 0.25, -1)


@item('ape_ice', deg=90.0)
def apeice_(P, f, sc):
    for u, v, h, w in ((-2, -8, 10, 3.0), (-1, -2, 16, 4.0), (-2, 5, 12, 3.4), (-3, 10, 7, 2.6)):
        shape(sc, f, [(u, v - w), (u + h * 0.8, v - w * 0.6), (u + h, v + w * 0.3), (u, v + w)], 'ice', 'roof')
    ell(sc, f, -7, 0, 6.5, 13.5, 'fur_gray', mode='dome', k=0.6)
    for v in np.linspace(-11, 11, 9):
        emb(sc, f, [(-2, v), (-6, v + 0.8)], 0.25, -1)


@item('wish_shard', deg=90.0)
def wish_(P, f, sc):
    pts = []
    for i in range(10):
        r = 12.5 if i % 2 == 0 else 5.2
        a = math.pi / 2 + 2 * math.pi * i / 10
        pts.append((r * math.sin(a), r * math.cos(a)))
    pts = pts[:7] + [(-4, 2.5), (-1.5, 5.8)]                                                    # 欠けた先(抜き)
    shape(sc, f, pts, 'topaz', 'roof', 0.8)
    for u, v, r in ((-9, 8, 1.6), (-12, 4, 1.0), (-6, 12, 0.8)):
        spark(sc, f, u, v, r, 'sun')


@item('enhance_stone', deg=90.0)
def enh_(P, f, sc):
    iso_box(sc, f, -12, -9, 15, 15, 7, 'stone')
    for d in (0, 4.5):                                                                         # 上向きの山形
        sc.big.put(segm(f, [(-8 + d, -5.5), (-3.5 + d, -1.5), (-8 + d, 2.5)], 0.6) & (sc.big.mat >= 0), 'sun', 6)
    sc.big.put(segm(f, [(4, 4), (6, 7), (8, 6)], 0.4) & (sc.big.mat >= 0), 'sun', 5)


@item('frost_ore', deg=90.0)
def fore_(P, f, sc):
    iso_box(sc, f, -11, -11, 16, 14, 8, 'stone')
    for u in (-8, -3.5, 1):
        sc.big.put(polym(f, [(u, -11), (u + 1.4, -11), (u + 1.4, 5), (u + 5.4, 9.4), (u + 4.0, 9.4), (u, 5)]) & (sc.big.mat >= 0), 'bluesteel', 4)
    sc.bump(segm(f, [(-7, -6)] * 2, 0.9), 2)


@item('bog_iron_ore', deg=90.0)
def bog_(P, f, sc):
    rnd = np.random.RandomState(7)
    pts = [(11 * math.cos(t) * rnd.uniform(0.8, 1.08), 12.5 * math.sin(t) * rnd.uniform(0.8, 1.08)) for t in np.linspace(0, 2 * math.pi, 13)[:-1]]
    shape(sc, f, pts, 'rust', 'dome', 0.9)
    for _ in range(12):                                                                        # 穴だらけ
        u, v = rnd.uniform(-8, 8), rnd.uniform(-9, 9)
        sc.big.tone[ellm(f, u, v, rnd.uniform(0.7, 1.5), rnd.uniform(0.7, 1.5)) & (sc.big.mat >= 0)] = 1
    ell(sc, f, -11, 3, 2.0, 7, 'teal_weed', mode='flat', edge=False)


@item('peat_lump', deg=90.0)
def peat_(P, f, sc):
    iso_box(sc, f, -11, -12, 22, 12, 6, 'peat')
    for u in (-8, -4.5, -1):
        emb(sc, f, [(u, -12), (u + 0.6, 10)], 0.25, -1)
    for v in (-6, 2, 8):
        stroke(sc, f, [(4, v), (8, v - 1.5), (10.5, v + 0.5)], [0.5, 0.4, 0.1], 'straw', edge=False)


@item('mourning_jet', deg=90.0)
def jet_(P, f, sc):
    stroke(sc, f, [(-8, -4), (-12, -8), (-14, -4)], [1.2, 1.0, 0.6], 'black')
    stroke(sc, f, [(-8, 4), (-13, 6), (-14, 10)], [1.2, 1.0, 0.6], 'black')
    ell(sc, f, 1, 0, 12.0, 9.0, 'silver', mode='flat', k=1.2)
    ell(sc, f, 1, 0, 10.4, 7.6, 'jet', edge=True)
    for a in range(0, 360, 72):                                                                # 彫った花
        r = math.radians(a)
        sc.bump(ellm(f, 1 + 3 * math.cos(r), 3 * math.sin(r), 2.0, 1.4, a), 1)
    sc.bump(segm(f, [(6, -3), (4, -5)], 0.7), 2)


@item('vessel_shard', deg=90.0)
def vessel_(P, f, sc):
    pts = [(12, -13), (13, 0), (12, 12), (4, 11), (0, 13), (-6, 6), (-12, 4), (-9, -3), (-12, -9), (-2, -12)]
    shape(sc, f, pts, 'clay', 'dome', 0.5)
    sc.big.tone[segm(f, [(12.6, -13), (13.4, 0), (12.6, 12)], 1.0) & (sc.big.mat >= 0)] = 5          # 口縁
    wave = segm(f, [(6 + 1.5 * math.sin(v * 0.6), v) for v in np.linspace(-13, 13, 30)], 0.9) & (sc.big.mat >= 0)
    sc.big.put(wave, 'sapphire', 3)
    emb(sc, f, [(0, -10), (0.5, 9)], 0.35, -1)


@item('gale_core', deg=90.0)
def gale_(P, f, sc):
    sc.disc(f, 0, 0, 11.5, 'stone')
    hole = polym(f, [(10, -4), (6, 7), (-2, 9), (-6, 2), (-1, -6), (4, -9)])                     # 割れて覗く核
    sc.big.put(hole & (sc.big.mat >= 0), 'wind', 4)
    emb(sc, f, [(2 + 0.5 * t * math.sin(t), 0.5 * t * math.cos(t)) for t in np.linspace(0, 10, 24)], 0.4, 2)
    for u, v in ((13, -8), (11, 11), (-12, 9)):
        stroke(sc, f, [(u, v), (u + 2, v + 3)], [0.4, 0.1], 'white', edge=False)
    emb(sc, f, [(-6, -11), (-3, -7), (-7, -4)], 0.3, -2)


@item('heat_orb', deg=90.0)
def heat_(P, f, sc):
    for v, ph in ((-5, 0.0), (0, 1.5), (5, 3.0)):                                                # 立ちのぼる陽炎
        stroke(sc, f, [(2 + 2.2 * i, v + 1.6 * math.sin(ph + i * 1.6)) for i in range(6)], [0.7, 0.7, 0.6, 0.5, 0.35, 0.1], 'sun', edge=False)
    sc.disc(f, -4, 0, 9.5, 'amber')
    sc.disc(f, -2, -2.5, 4.0, 'sun', edge=False)
    sc.bump(segm(f, [(0, -5)] * 2, 1.2), 2)


@item('sun_core', deg=90.0)
def sun_(P, f, sc):
    pts = []
    for i in range(16):
        r = 13 if i % 4 == 0 else (9 if i % 2 == 0 else 6.5)
        a = 2 * math.pi * i / 16
        pts.append((r * math.cos(a), r * math.sin(a)))
    shape(sc, f, pts, 'sun', 'roof', 0.7)
    sc.disc(f, 0, 0, 4.2, 'lantern', edge=False)


@item('wisp_ember', deg=90.0)
def wisp_(P, f, sc):
    stroke(sc, f, [(-3, 0), (3, -3), (8, 1), (12, -2), (14, 2)], [3.6, 3.0, 2.0, 1.0, 0.1], 'wind')       # 迷う青い火
    rnd = np.random.RandomState(4)
    pts = [(-8 + 5 * math.cos(t) * rnd.uniform(0.8, 1.1), 7.5 * math.sin(t) * rnd.uniform(0.8, 1.1)) for t in np.linspace(0, 2 * math.pi, 11)[:-1]]
    shape(sc, f, pts, 'black', 'dome', 0.7)
    for p in ([(-5, -5), (-8, -1), (-6, 3)], [(-10, 2), (-9, 5)]):
        sc.big.put(segm(f, p, 0.5) & (sc.big.mat >= 0), 'fire', 5)


@item('lantern_glass', deg=90.0)
def lglass_(P, f, sc):
    prof = [(12, -4.5), (8, -5.0), (3, -7.5), (-4, -8.0), (-9, -6.0), (-12, -5.5)]
    shape(sc, f, prof + [(u, -v) for u, v in prof[::-1]], 'glass', 'dome', 0.8)
    for u, w in ((12, 5.2), (-12, 6.2)):
        sc.cap(f, u, -w, 1.0, u, w, 1.0, 'brass')
    shape(sc, f, [(3, 0), (-2, -2.2), (-5, 0), (-2, 2.2)], 'fire', 'dome', 0.7, edge=False)
    sc.big.put(segm(f, [(6, -5.5), (-6, -6.2)], 0.6) & (sc.big.mat >= 0), 'glass', 6)
    emb(sc, f, [(-3, 4), (1, 6.5), (4, 5)], 0.25, -2)                                          # ひび


# ---- 植物・種・毛・羽・皮 -----------------------------------------------------
@item('ancient_seed', deg=90.0)
def aseed_(P, f, sc):
    shape(sc, f, supere(11, 11, 3.0, -1, 0), 'bark', 'dome', 0.8)
    for k in (0.75, 0.5):
        emb(sc, f, supere(11 * k, 11 * k, 3.0, -1, 0) + [supere(11 * k, 11 * k, 3.0, -1, 0)[0]], 0.25, -1)
    sc.big.tone[polym(f, [(11, -1.5), (5, 1.5), (2, -0.5), (-3, 2)]) & (sc.big.mat >= 0)] = 1      # 割れ目
    stroke(sc, f, [(4, 0), (9, 2), (13, -1), (12, -4)], [0.8, 0.7, 0.5, 0.2], 'leaf')
    ell(sc, f, 12, 4, 2.6, 1.3, 'leaf', rot=-30)


@item('spirit_seed', deg=90.0)
def sseed_(P, f, sc):
    for sg in (-1, 1):
        g = f.sub(1, sg * 2, sg * -70)
        leaf_at(sc, g, 0, 0, 0, 12, 3.2, 'petal_ice', vein=True, curl=sg * 2.0)
    sc.disc(f, -2, 0, 4.6, 'teal')
    sc.bump(segm(f, [(-0.5, -1.5)] * 2, 0.9), 2)
    for u, v, r in ((-9, -6, 1.2), (-11, 4, 0.8), (-7, 9, 1.0)):
        spark(sc, f, u, v, r, 'wind')


SEED = {'meadow_herbs': ('liq_green', 'flower'), 'forest_herbs': ('leaf', 'broad'), 'snow_herbs': ('petal_ice', 'drop'),
        'marsh_herbs': ('teal_weed', 'reed'), 'desert_herbs': ('straw', 'cactus')}


@item({'seed_' + k: dict(col=v[0], pic=v[1]) for k, v in SEED.items()}, deg=74.0)
def packet_(P, f, sc):
    for u, v in ((-12, 9), (-13, 12), (-11.5, 13.5)):                                         # こぼれた種
        ell(sc, f, u, v, 1.1, 0.8, 'spore', rot=30)
    face(sc, f, [(11, -9), (11, 9), (-11, 9), (-11, -9)], 'paper', 4)
    face(sc, f, [(11, -9), (11, 9), (7, 9), (8, 0), (7, -9)], 'paper', 5, False)                # 折り返し
    sc.big.put(polym(f, [(5, -6.5), (5, 6.5), (-8, 6.5), (-8, -6.5)]) & (sc.big.mat >= 0), P.col, 2)
    pic = P.pic
    if pic == 'flower':
        sc.cap(f, -7, 0, 0.5, 0, 0, 0.5, 'leaf', edge=False)
        for a in range(0, 360, 72):
            r = math.radians(a)
            sc.disc(f, 1.5 + 2 * math.cos(r), 2 * math.sin(r), 1.3, 'pink', edge=False)
    elif pic == 'broad':
        leaf_at(sc, f, -7, 0, 0, 11, 4.0, 'leaf')
    elif pic == 'drop':
        sc.cap(f, -7, 0, 0.5, 2, 1, 0.5, 'leaf', edge=False)
        ell(sc, f, 0, 2.6, 2.4, 1.6, 'white', edge=False)
    elif pic == 'reed':
        for vv in (-3, 0, 3):
            sc.cap(f, -7, vv, 0.6, 3, vv * 1.4, 0.2, 'leaf', edge=False)
        ell(sc, f, 1, 0, 2.6, 1.0, 'leather', edge=False)
    elif pic == 'cactus':
        sc.cap(f, -7, 0, 2.0, 2, 0, 2.0, 'cloth_green', edge=False)
        sc.cap(f, -3, 2, 1.0, 0, 4, 1.0, 'cloth_green', edge=False)


@item('marsh_herb', deg=90.0)
def herb_(P, f, sc):
    for ang, L, w in ((28, 18, 2.4), (-22, 16, 2.2), (6, 22, 2.6), (55, 11, 1.8)):
        leaf_at(sc, f, -3, 0, ang, L, w, 'leaf', curl=1.5)
    ell(sc, f, -5, 0, 4.0, 4.2, 'bone')
    for v in (-3, -1, 1.5, 3):
        stroke(sc, f, [(-8, v), (-11, v * 1.6), (-14, v * 1.2 + 1)], [0.4, 0.35, 0.1], 'leather', edge=False)
    ell(sc, f, -11, -1, 2.6, 5.0, 'peat', mode='dome', k=0.5)


@item('drowned_weed', deg=90.0)
def weed_(P, f, sc):
    for v0, ph, L in ((-4, 0.0, 20), (0, 1.6, 23), (4, 3.2, 19), (7, 0.9, 13)):              # 垂れ下がる束
        ctrl = [(9 - L * t, v0 * (1 + t * 0.6) + 2.0 * math.sin(ph + t * 5.0)) for t in np.linspace(0, 1, 6)]
        stroke(sc, f, ctrl, [1.4, 1.6, 1.5, 1.2, 0.8, 0.2], 'teal_weed')
    sc.cap(f, 9, -6, 1.6, 9, 8, 1.6, 'string')
    stroke(sc, f, [(10, 1), (13, -1), (14, 2)], [0.5, 0.45, 0.2], 'string', edge=False)
    for u, v, r in ((-13, -6, 1.0), (-14, 5, 0.8), (-11, 11, 0.7)):                         # 滴
        ell(sc, f, u, v, r * 1.5, r, 'ice')


@item('cursed_straw', deg=90.0)
def straw_(P, f, sc):
    sc.cap(f, -13, -3, 1.3, -2, -1.5, 1.6, 'straw')                                          # 脚
    sc.cap(f, -13, 3, 1.3, -2, 1.5, 1.6, 'straw')
    sc.cap(f, -3, 0, 3.6, 7, 0, 3.0, 'straw')                                                # 胴
    sc.cap(f, 4, -11, 1.4, 4, 11, 1.4, 'straw')                                              # 腕
    ell(sc, f, 10.5, 0, 3.4, 3.0, 'straw')                                                   # 頭
    for u in (6.5, -1.5):
        sc.cap(f, u, -3.6, 0.8, u, 3.6, 0.8, 'cloth_purple', edge=False)
    for v in (-2, 0, 2):
        emb(sc, f, [(-2, v), (6, v * 0.8)], 0.18, -1)
    sc.cap(f, -2, -10, 0.6, 5, 4, 0.6, 'iron')                                               # 打たれた釘
    sc.disc(f, -2.5, -11, 1.4, 'iron')


@item('golden_mane', deg=90.0)
def mane_(P, f, sc):
    for i, v in enumerate((-4.5, -2, 0.5, 3)):
        ctrl = [(12, v * 0.3), (5, v + 5), (-3, v - 2), (-10, v + 4), (-14, v + 1 + i)]
        stroke(sc, f, ctrl, [1.6, 1.8, 1.7, 1.2, 0.15], 'mane')
    sc.cap(f, 10.5, -2.5, 1.6, 10.5, 2.5, 1.6, 'gold')


@item('mirage_fur', deg=90.0)
def mirage_(P, f, sc):
    for i, v in enumerate((-4, -1.5, 1, 3.5)):
        stroke(sc, f, [(-12, v * 0.5), (-5, v), (1, v + 1.2 * math.sin(i))], [2.0, 1.7, 1.2], 'mirage')
        for j in range(3):                                                                   # 先が揺らいで消える
            u = 3.5 + j * 3.2
            stroke(sc, f, [(u, v + 1.2 * math.sin(i + j)), (u + 1.8, v + 1.2 * math.sin(i + j + 1))], [0.9 - j * 0.25, 0.1], 'sun', edge=False)
    sc.cap(f, -10, -3, 1.4, -10, 3, 1.4, 'leather')


@item('frost_petal', deg=70.0)
def petal_(P, f, sc):
    g = f.sub(-13, 0)
    pts = [(27 * t, 9 * math.sin(math.pi * t ** 0.7) - 4 * t * t) for t in np.linspace(0, 1, 12)]
    pts += [(27 * t, -6 * math.sin(math.pi * t ** 0.7) - 4 * t * t) for t in np.linspace(1, 0, 12)[1:-1]]
    shape(sc, g, pts, 'pink', 'dome', 0.5)
    rim = polym(g, pts) & ~polym(g, [(27 * t * 0.97 + 0.5, (9 * math.sin(math.pi * t ** 0.7) - 4 * t * t) * 0.78) for t in np.linspace(0, 1, 12)]
                                    + [(27 * t * 0.97 + 0.5, (-6 * math.sin(math.pi * t ** 0.7) - 4 * t * t) * 0.78) for t in np.linspace(1, 0, 12)[1:-1]])
    sc.big.put(rim & (sc.big.mat >= 0), 'white', 5)                                              # 縁に霜
    emb(sc, g, [(1, 0), (14, 0.5), (24, -2.5)], 0.25, -1)


@item('fire_plume', deg=50.0, long=True)
def plume_(P, f, sc):
    sc.cap(f, -15, 0, 0.5, -7, 0, 0.8, 'bone')
    pts = [(-8 + 15 * t, 3.8 * math.sin(math.pi * t ** 0.8)) for t in np.linspace(0, 1, 9)]
    pts += [(-8 + 15 * t, -3.0 * math.sin(math.pi * t ** 0.8)) for t in np.linspace(1, 0, 9)[1:-1]]
    shape(sc, f, pts, 'feather', 'dome', 0.6)
    for t in np.linspace(0.15, 0.85, 6):
        emb(sc, f, [(-8 + 15 * t, 0), (-10 + 15 * t, 3.4 * math.sin(math.pi * t ** 0.8))], 0.22, -1)
    flame = [(5, -3), (9, -4.5), (11, -2), (15, -3.5), (13, 0), (16, 2.5), (11, 2), (9, 4.5), (6, 3)]   # 先が炎になる
    shape(sc, f, flame, 'fire', 'dome', 0.7)
    shape(sc, f, scale(flame, 0.55, 8, 0), 'sun', 'dome', 0.5, edge=False)


@item({'leopard_pelt': dict(mat='white', spots='rosette'), 'moss_pelt': dict(mat='fur_gray', spots='moss')}, deg=90.0)
def pelt_(P, f, sc):
    if P.spots == 'rosette':                                                                    # 巻いた毛皮と尾
        stroke(sc, f, [(-6, 9), (-11, 11), (-13, 6), (-10, 2)], [2.0, 1.9, 1.6, 1.0], P.mat)
        sc.cap(f, -2, -11, 6.5, -2, 9, 6.5, P.mat)
        ell(sc, f, -2, -11, 6.5, 2.6, P.mat, mode='flat', edge=False)
        for k in (0.65, 0.3):
            sc.bump(ellm(f, -2, -11, 6.5 * k, 2.6 * k) & ~ellm(f, -2, -11, 6.5 * k - 0.6, 2.6 * k - 0.4), -1)
        rnd = np.random.RandomState(5)
        for _ in range(8):
            u, v = rnd.uniform(-7, 3.5), rnd.uniform(-7, 8)
            sc.ring(f, u, v, 0.9, 0.4, 'fur_gray', edge=False)
        sc.big.put(segm(f, [(4.6, 1.5), (-8.6, 1.5)], 0.7) & (sc.big.mat >= 0), 'leather', 3)
    else:                                                                                       # 畳んだ毛皮に苔と茸
        for i, (u, w) in enumerate(((-7, 13), (-1, 12), (5, 10.5))):
            shape(sc, f, [(u + 3, -w), (u + 3.6, w), (u - 3, w + 0.5), (u - 3.4, -w + 0.5)], P.mat, 'dome', 0.5)
            emb(sc, f, [(u - 3, -w + 1), (u - 3, w - 1)], 0.4, -1)
        for u, v, r in ((7, -5, 2.6), (3, 4, 2.0), (-3, -8, 1.6), (8, 7, 1.4)):
            sc.disc(f, u, v, r, 'moss', edge=False)
        sc.cap(f, 7.5, 1, 0.6, 10, 1.5, 0.6, 'bone')
        ell(sc, f, 11, 1.5, 1.6, 3.0, 'cloth_red')


@item('spore_sac', deg=90.0)
def spore_(P, f, sc):
    for u, v, r in ((8, -3, 2.6), (11, 2, 2.0), (13.5, -1, 1.4), (10, 7, 1.0), (14, 5, 0.8)):     # 噴き出す胞子
        sc.disc(f, u, v, r, 'spore', edge=False)
    shape(sc, f, supere(9, 11, 2.4, -3, 0), 'clay', 'dome')
    sc.big.tone[ellm(f, 5.5, -1, 1.4, 2.4) & (sc.big.mat >= 0)] = 1
    for u, v in ((-2, -6), (-6, 4), (1, 5), (-8, -3)):
        sc.bump(segm(f, [(u, v)] * 2, 0.8), 1)
    sc.cap(f, -12, -4, 1.0, -13, 0, 0.8, 'clay')


@item('spider_silk', deg=90.0)
def silk_(P, f, sc):
    for c in (-5.5, 5.5):                                                                       # 八の字の束
        for k in (0.0, 0.6, 1.2):
            sc.ring(f, 0, c, 6.0 - k, 0.45, 'web', edge=False)
    sc.cap(f, -1, -1, 2.0, -1, 1, 2.0, 'cloth_red')
    for c in (-5.5, 5.5):
        for a in range(0, 360, 60):
            r = math.radians(a)
            g = f.sub(6.2 * math.cos(r), c + 6.2 * math.sin(r), a)
            shape(sc, g, [(0, -0.7), (2.2, 0), (0, 0.7)], 'iron_dark', 'roof', edge=False)
    stroke(sc, f, [(-5, 9), (-10, 11), (-13, 7)], [0.4, 0.4, 0.2], 'web', edge=False)


@item('toad_eye', deg=90.0)
def eye_(P, f, sc):
    stroke(sc, f, [(-6, -4), (-10, -8), (-14, -6), (-13, -1)], [2.0, 1.6, 1.2, 0.8], 'pink')
    sc.disc(f, 2, 2, 10.5, 'eye')
    ell(sc, f, 3, 3, 2.2, 6.5, 'black', mode='flat', edge=False)
    sc.bump(segm(f, [(7, -1)] * 2, 1.0), 2)
    for p in ([(-6, 8), (-3, 6), (-2, 9)], [(-7, -2), (-4, 0)], [(8, 10), (5, 9)]):
        sc.big.put(segm(f, p, 0.25) & (sc.big.mat >= 0), 'liq_red', 3)


@item('puppet_string', deg=90.0)
def puppet_(P, f, sc):
    rnd = np.random.RandomState(11)
    for i in range(6):                                                                          # もつれた糸
        g = f.sub(3 + rnd.uniform(-2, 2), rnd.uniform(-3, 3), rnd.uniform(0, 180))
        mask_add(sc, (np.abs(np.hypot(g.U / 1.6, g.V) - 7) < 0.3), 'string', 'flat', 0.4, edge=False)
    stroke(sc, f, [(-3, 0), (-8, 2), (-10, 1)], [0.35, 0.35, 0.3], 'string', edge=False)
    ell(sc, f, -11.5, 1, 2.4, 2.0, 'wood')                                                       # 人形の手
    for v in (-1.2, 0.2, 1.6):
        sc.cap(f, -13, v + 1, 0.55, -15, v + 1.6, 0.45, 'wood', edge=False)
    sc.ring(f, 9, 2, 2.4, 0.7, 'brass')


@item('mount_whistle', deg=90.0)
def whistle_(P, f, sc):
    head = [(10, -3), (12, 2), (9, 5), (3, 6), (-2, 13), (-6, 12), (-4, 4), (-9, 0), (-9, -6), (-2, -7), (5, -7)]   # 馬の頭
    shape(sc, f, head, 'wood', 'dome', 0.7)
    for v in (-5, -2, 1):
        emb(sc, f, [(10, v), (6, v - 1)], 0.35, -1)
    sc.disc(f, 3, 2, 0.9, 'black', edge=False)
    sc.cap(f, -8, -3, 1.6, -13, -4, 1.4, 'black')
    sc.big.tone[ellm(f, 1, -3, 1.3, 1.6) & (sc.big.mat >= 0)] = 1
    stroke(sc, f, [(8, -3), (12, -8), (6, -12), (1, -9)], [0.5, 0.5, 0.45, 0.4], 'cloth_red', edge=False)


@item('heartwood', deg=90.0)
def heart_(P, f, sc):
    face(sc, f, [(9, -6), (9, 6), (-12, 6), (-12, -6)], 'wood', 3)
    for v in (-3.5, -1, 2, 4.5):
        emb(sc, f, [(8, v), (-11, v + 0.4)], 0.25, -1)
    ell(sc, f, 9, 0, 2.4, 6, 'wood', mode='flat', edge=False)
    for k in (0.7, 0.42):
        sc.bump(ellm(f, 9, 0, 2.4 * k, 6 * k) & ~ellm(f, 9, 0, 2.4 * k - 0.4, 6 * k - 0.6), -1)
    sc.big.put(ellm(f, 9, 0, 0.9, 2.0) & (sc.big.mat >= 0), 'emerald', 6)                        # 光る芯
    stroke(sc, f, [(-2, 6), (2, 10), (6, 12)], [0.5, 0.4, 0.2], 'leaf')
    ell(sc, f, 5, 13, 2.4, 1.3, 'leaf', rot=-30)
    ell(sc, f, 1, 11.5, 1.8, 1.0, 'leaf', rot=30)


@item('glass_fin', deg=90.0)
def fin_(P, f, sc):
    pts = [(-10, -12), (-4, -8), (8, -2), (14, 8), (6, 9), (-2, 10), (-10, 12)]
    shape(sc, f, pts, 'sand_glass', 'dome', 0.5)
    for k in (-8, -3, 2, 7):
        emb(sc, f, [(-10, k), (8 - abs(k) * 0.3, k * 0.6 + 5)], 0.3, -1)
    sc.cap(f, -11.5, -12, 1.2, -11.5, 12, 1.2, 'bone')


@item('wyvern_scale', deg=90.0)
def scale_(P, f, sc):
    pts = [(12, 0)] + [(-1 + 11 * math.cos(t), 11 * math.sin(t)) for t in np.linspace(0.4 * math.pi, 1.6 * math.pi, 14)]
    shape(sc, f, pts, 'bluesteel', 'dome', 0.6)
    sc.big.put(segm(f, [(11.5, 0), (-10, 0)], 0.8) & (sc.big.mat >= 0), 'ice', 5)                # 竜骨
    rim = polym(f, pts) & ~polym(f, scale(pts, 0.86, -1, 0))
    sc.big.put(rim & (sc.big.mat >= 0) & (np.arange(R)[None, :] % 3 != 0), 'white', 5)


@item('noct_skiff', deg=90.0)
def skiff_(P, f, sc):
    for v in (-10, -3, 4):
        emb(sc, f, [(-10, v), (-10, v + 4)], 0.2, 0)
        sc.cap(f, -10.5, v, 0.3, -10.5, v + 4, 0.3, 'white', edge=False)
    shape(sc, f, [(2, -13), (-6, -8), (-7, 6), (4, 13), (1, 4), (1, -6)], 'darkwood', 'dome', 0.6)  # 横から見た舟
    sc.cut(polym(f, [(1.5, -3), (1.5, 1), (-1.5, 0)]))                                             # 舷の破れ
    sc.cap(f, 2, 12, 0.5, 9, 12, 0.5, 'iron')
    sc.disc(f, 8, 12, 1.8, 'lantern')
    emb(sc, f, [(-2, -9), (-2, 9)], 0.25, -1)


@item('boat_splinter', deg=40.0, long=True)
def splinter_(P, f, sc):
    pts = [(-13, -2), (-4, -3.5), (6, -3), (10, -1.5), (14, -3), (12, 0), (15, 1.5), (10, 2), (6, 3.2), (-4, 3.4), (-13, 2)]
    shape(sc, f, pts, 'ferry', 'flat', 1.0)
    for v in (-1.5, 1):
        emb(sc, f, [(-12, v), (8, v * 0.8)], 0.22, -1)
    sc.cut(ellm(f, -4, 0.5, 1.6, 1.2))
    sc.cut(ellm(f, 3, -1, 0.9, 0.8))
    stroke(sc, f, [(-8, 0), (-7, 5), (-4, 7)], [0.5, 0.45, 0.35], 'rust')
    for v in (-3.2, 3.2):
        sc.disc(f, -10, v, 0.8, 'moss', edge=False)


@item('coffin_plank', deg=90.0)
def coffin_(P, f, sc):
    face(sc, f, [(13, -4), (13, 4), (4, 9), (-13, 5), (-13, -5), (4, -9)], 'darkwood', 3)        # 棺の蓋の形
    face(sc, f, [(13, 4), (14.5, 5), (5.5, 10.5), (4, 9)], 'darkwood', 5, False)
    emb(sc, f, [(8, 0), (-6, 0)], 0.5, 1)
    emb(sc, f, [(4, -4), (4, 4)], 0.5, 1)
    sc.cut(polym(f, [(-13, -5), (-8, -3), (-11, 0), (-7, 2), (-13, 5)]))
    stroke(sc, f, [(-3, 6.5), (-3, 9), (-1, 11)], [0.5, 0.45, 0.35], 'iron')


@item('coin_mold', deg=90.0)
def mold_(P, f, sc):
    g = f.sub(-2, -6, 8)
    face(sc, g, [(8, -6), (8, 6), (-8, 6), (-8, -6)], 'clay', 3)
    sc.big.tone[ellm(g, 0, 0, 4.0, 4.0) & (sc.big.mat >= 0)] = 1
    emb(sc, g, [(3, 0), (-3, 0)], 0.3, 1)
    g = f.sub(1, 6.5, -12)
    face(sc, g, [(8, -6), (8, 6), (-8, 6), (-8, -6)], 'clay', 4)
    sc.big.tone[ellm(g, 0, 0, 4.0, 4.0) & (sc.big.mat >= 0)] = 2
    sc.cap(f, -10, -4, 0.8, -12, 1, 0.8, 'clay')                                                 # 湯口
    ell(sc, f, 10, 4, 3.2, 3.6, 'gold', rot=15)                                                   # 抜けた硬貨
    sc.bump(segm(f, [(11.5, 3)] * 2, 0.7), 2)


@item('grudge_harpoon', deg=45.0, long=True)
def harpoon_(P, f, sc):
    for v, ph in ((-3, 0.0), (3, 2.0)):                                                          # まとわりつく恨み
        stroke(sc, f, [(-12 + 4 * i, v + 2 * math.sin(ph + i)) for i in range(6)], [0.5, 0.6, 0.6, 0.5, 0.4, 0.1], 'amethyst', edge=False)
    sc.cap(f, -10, 0, 1.4, -2, 0, 1.4, 'darkwood')
    shape(sc, f, [(-11.5, -1.6), (-13.5, 0.4), (-11, 1.6)], 'darkwood', 'flat')
    shape(sc, f, [(14, 0), (4, -3.5), (-2, -1.4), (-2, 1.4), (4, 3.5)], 'rust', 'roof')
    for sg in (-1, 1):
        shape(sc, f, [(4, sg * 3.2), (-2, sg * 6.5), (1, sg * 2)], 'rust', 'roof')
    for u in (-6, -4):
        sc.cap(f, u, -1.8, 0.5, u, 1.8, 0.5, 'string', edge=False)


@item('bee_stinger', deg=40.0, long=True)
def stinger_(P, f, sc):
    shape(sc, f, [(13, 0), (-4, -2.4), (-4, 2.4)], 'iron_dark', 'roof')
    for u in (2, 6, 9.5):
        for sg in (-1, 1):
            w = 2.4 * (13 - u) / 17
            shape(sc, f, [(u, sg * w), (u - 2.2, sg * (w + 1.6)), (u - 1.2, sg * w * 0.6)], 'iron_dark', 'roof', edge=False)
    ell(sc, f, -8, 0, 5.5, 4.5, 'topaz')
    sc.big.put(ellm(f, -8, 0, 5.5, 4.5) & (np.abs(f.sub(-8, 0).U + 1) < 1.2), 'black', 2)
    ell(sc, f, 14.5, 1.2, 1.4, 1.1, 'liq_green')                                                 # 先の毒の滴
    for u, v in ((-11, 6), (-13, 3)):
        leaf_at(sc, f, u, v, 120, 4.0, 1.4, 'pink', vein=False)


@item('bell_clapper', deg=90.0)
def clapper_(P, f, sc):
    sc.ring(f, 12, 0, 2.0, 0.7, 'iron')
    sc.ring(f, 8.5, 0, 2.0, 0.7, 'iron')
    sc.cap(f, 6.5, 0, 1.3, -3, 0, 1.6, 'iron_dark')
    pts = [(-1, 0)] + [(-7 + 6 * math.cos(t), 6 * math.sin(t)) for t in np.linspace(0.3 * math.pi, 1.7 * math.pi, 14)]
    shape(sc, f, pts, 'iron_dark', 'dome')
    for u, v, r in ((-8, -3, 1.3), (-10, 2, 1.0), (-5, 3.5, 0.8)):                              # 貝のこびりつき
        sc.disc(f, u, v, r, 'bone', edge=False)
    stroke(sc, f, [(2, -1.5), (-1, -6), (-6, -9), (-11, -8)], [0.6, 0.6, 0.5, 0.15], 'teal_weed')


# ---- 並べる -------------------------------------------------------------------
NAMES = sorted(n for n in A.ART if n not in GEAR)


# ---- 後から足した品(依頼者の指示 2026-11-26「新しく追加したアイテムを同じやり方で作り直して」。形は名前の意味から。私の判断) ----
@item('fishing_crate', deg=90.0)
def fcrate_(P, f, sc):
    """釣りの木箱: 濡れた木箱。蓋が少し開いて魚の尾がはみ出し、横から海藻が垂れる。四角 = 重い・確か、尾と海藻 = なびく物。"""
    g = f.sub(8.5, 3.5, 25)                                                                    # はみ出した魚の尾(蓋の隙間から)
    shape(sc, g, [(-2, -1.6), (4, -1.0), (7, -4.0), (6, 0), (7, 4.0), (4, 1.0), (-2, 1.6)], 'silver', 'dome', 0.6)
    iso_box(sc, f, -12, -11, 18, 15, 7, 'wood')
    shape(sc, f, [(3, -12), (6.6, -9.5), (6.6, 10.5), (3, 8)], 'darkwood', 'flat', 0.5)      # 少し浮いた蓋
    for u in (-7.0, -2.0):                                                                     # 板の継ぎ目
        emb(sc, f, [(u, -11), (u, 7)], 0.3, -2)
    for v0 in (-11.0, 5.4):                                                                    # 角の鉄の帯と鋲
        face(sc, f, [(-12, v0), (3, v0), (3, v0 + 1.6), (-12, v0 + 1.6)], 'iron_dark', 3, False)
        for u in (-10, -4.5, 1):
            sc.disc(f, u, v0 + 0.8, 0.45, 'iron', edge=False)
    stroke(sc, f, [(3.5, -9.5), (0, -12.5), (-5, -12), (-9, -13.5)], [0.9, 0.8, 0.7, 0.35], 'teal_weed', edge=False)   # 垂れる海藻
    for u, v in ((-14, -6), (-14.5, 2)):                                                        # 滴
        sc.disc(f, u, v, 0.7, 'glass', edge=False)


FISH = {   # 魚拓の魚: 地域ごとの魚の形(墨)と、軸の端の玉の色
    'riefe': dict(kind='carp', knob='topaz'), 'elda': dict(kind='catfish', knob='emerald'), 'calm': dict(kind='spiny', knob='amber'),
    'glacie': dict(kind='salmon', knob='ice'), 'nocte': dict(kind='eel', knob='amethyst')}


def ink_fish(sc, f, kind, k=1.3):
    """墨の魚(左向き。v が頭から尾へ、u が背)。k = 大きさ。"""
    def p(pts):
        return [(u * k, v * k) for u, v in pts]
    if kind == 'eel':                                                                           # 鰻: 長くうねる
        stroke(sc, f, p([(0, -8), (2, -4), (-1.5, 0), (1.5, 4), (-0.5, 8)]), [1.3 * k, 1.4 * k, 1.3 * k, 1.0 * k, 0.4 * k], 'black', edge=False)
        sc.disc(f, 0.4 * k, -7.6 * k, 0.45, 'paper', edge=False)
        return
    body = {'carp': (3.6, 7.0), 'catfish': (2.8, 7.5), 'spiny': (3.0, 6.5), 'salmon': (2.6, 7.5)}[kind]
    ell(sc, f, 0, -0.5 * k, body[0] * k, body[1] * k, 'black', mode='flat', edge=False)
    shape(sc, f, p([(0, 5.5), (3.6, 9.5), (0.5, 8.0), (-3.6, 9.5)]), 'black', 'flat', edge=False)    # 尾びれ
    sc.disc(f, 0.8 * k, -5.6 * k, 0.55, 'paper', edge=False)                                       # 目(紙の色で抜く)
    if kind == 'carp':
        shape(sc, f, p([(3.2, -2), (5.2, 0), (3.2, 3)]), 'black', 'flat', edge=False)               # 背びれ
        stroke(sc, f, p([(-1.2, -7.2), (-2.6, -9.0), (-2.0, -10.0)]), [0.3, 0.25, 0.15], 'black', edge=False)   # 鯉のひげ
    elif kind == 'catfish':
        for d in (-1, 1):                                                                      # 鯰の長いひげ
            stroke(sc, f, p([(d * 0.8, -7.6), (d * 3.4, -9.6), (d * 4.4, -7.6)]), [0.3, 0.25, 0.15], 'black', edge=False)
    elif kind == 'spiny':
        for i in range(4):                                                                     # 背の棘
            shape(sc, f, p([(2.6, -4 + i * 2.4), (6.2, -3 + i * 2.4), (2.6, -2 + i * 2.4)]), 'black', 'flat', edge=False)
    elif kind == 'salmon':
        shape(sc, f, p([(-1.5, -7.8), (-3.4, -8.8), (-2.4, -6.4)]), 'black', 'flat', edge=False)   # 曲がった顎
        shape(sc, f, p([(2.4, -1), (4.2, 0.5), (2.4, 2)]), 'black', 'flat', edge=False)
    shape(sc, f, p([(-2.4, -2), (-4.6, -0.5), (-2.4, 1)]), 'black', 'flat', edge=False)             # 腹びれ


@item({'trophy_fish_' + _r: dict(**_v) for _r, _v in FISH.items()}, deg=90.0)
def tfish_(P, f, sc):
    """○○の魚拓: 掛け軸の紙に墨で写した魚と朱の印。地域ごとに魚の形(鯉・鯰・棘の魚・鮭・鰻)と軸の端の玉の色。"""
    face(sc, f, [(-10, -12), (9, -12), (9, 12), (-10, 12)], 'paper', 5)
    sc.bump(polym(f, [(-10, -12), (9, -12), (9, 12), (-10, 12)]) & ~polym(f, [(-9, -11), (8, -11), (8, 11), (-9, 11)]), -1)
    ink_fish(sc, f.sub(-0.5, -0.5, 0), P.kind)
    face(sc, f, [(-8.5, 7.5), (-5.5, 7.5), (-5.5, 10.5), (-8.5, 10.5)], 'cloth_red', 4, False)  # 朱の印
    emb(sc, f, [(-6, 8.3), (-6, 9.7)], 0.25, 2)
    sc.cap(f, 10, -14, 1.1, 10, 14, 1.1, 'darkwood')                                           # 軸と紐
    for v in (-14, 14):
        sc.disc(f, 10, v, 1.5, P.knob)
    stroke(sc, f, [(10.5, -7), (14, 0), (10.5, 7)], [0.35, 0.35, 0.35], 'string', edge=False)


@item({'trophy_fish_count_50': dict(metal='copper', fish='silver', gem='', big=False),
       'trophy_fish_count_200': dict(metal='silver', fish='silver', gem='sapphire', big=False),
       'trophy_fish_count_500': dict(metal='gold', fish='gold', gem='ruby', big=True)}, deg=90.0)
def trod_(P, f, sc):
    """銅・銀・金の釣り竿飾り: 斜めの竿にリール、糸の先に魚が吊られている。段が上がると金属が替わり、リールに宝石、金は魚が大きく光る。"""
    sc.cap(f, -13, -12, 1.7, -6, -6, 1.5, 'cork')                                              # 握り
    sc.cap(f, -6, -6, 1.1, 13, 10, 0.45, P.metal)                                              # 竿
    for t in (0.3, 0.55, 0.8):                                                                 # 糸を通す輪
        u, v = -6 + 19 * t, -6 + 16 * t
        sc.ring(f, u + 0.9, v - 0.8, 0.7, 0.25, P.metal, edge=False)
    sc.disc(f, -7, -10, 2.8, P.metal)                                                          # リール
    sc.ring(f, -7, -10, 1.6, 0.35, 'iron_dark', edge=False)
    if P.gem:
        sc.disc(f, -7, -10, 1.0, P.gem, edge=False)
    stroke(sc, f, [(13, 10), (8, 11), (2, 11)], [0.2, 0.2, 0.2], 'string', edge=False)         # 糸
    k = 1.35 if P.big else 1.0
    g = f.sub(-2.5, 11, -90)                                                                   # 吊られた魚(頭が下)
    ell(sc, g, 0, 0, 2.4 * k, 4.6 * k, P.fish, mode='dome', k=0.6)
    shape(sc, g, [(0, 3.6 * k), (2.8 * k, 6.6 * k), (-2.8 * k, 6.6 * k)], P.fish, 'flat', 0.5)
    sc.disc(g, 0.8 * k, -2.6 * k, 0.5, 'black', edge=False)
    if P.big:
        for u, v in ((4, 4), (-8, 6), (2, -3)):
            spark(sc, f, u, v, 1.2, 'sun')


@item('look_book', deg=85.0)
def lbook_(P, f, sc):
    """見た目の書: 紫のビロードの表紙の本。表紙に金の縁の手鏡の紋が光り、帽子の飾り紐と栞が垂れる(見た目を写す鏡)。"""
    iso_box(sc, f, -12, -10, 18, 22, 5, 'cloth_purple')
    face(sc, f, [(-11.4, 8.4), (9.4, 8.4), (12, 10.6), (-9, 10.6)], 'paper', 4, False)       # 頁の小口
    for u, v in ((-12, -10), (8.5, -10), (-12, 6.5), (8.5, 6.5)):                              # 角の金具
        face(sc, f, [(u, v), (u + 1.5, v), (u + 1.5, v + 1.5), (u, v + 1.5)], 'gold', 4, False)
    ell(sc, f, 1.5, -1, 5.6, 4.4, 'gold', mode='flat', edge=False)                            # 手鏡
    ell(sc, f, 1.5, -1, 4.6, 3.5, 'glass', mode='dome', k=0.5, edge=False)
    sc.cap(f, -4.2, -1, 0.9, -8.5, -1, 0.9, 'gold')                                            # 柄
    shape(sc, f, [(4.5, -3), (3, -2.2), (1.2, -3.6)], 'white', 'flat', edge=False)            # 鏡の光
    spark(sc, f, 6.5, 3.5, 1.4, 'sun')
    stroke(sc, f, [(-12, 4), (-15, 5), (-14.5, 2)], [0.6, 0.6, 0.4], 'cloth_red', edge=False)  # 栞


# ---- 第 4 版を通らずに 16×16 のまま残っていた品(依頼者の指示 2026-12-09「巻物とか修練の装身具とかのテクスチャが適応されてないやつも適応して」。形は名前の意味から。私の判断) ----
@item('class_scroll', deg=40.0, long=True)
def cscroll_(P, f, sc):
    """転職の巻物: 紫の帯で縛った羊皮紙の巻物。開いた紙に、回る二つの矢印の金の紋(職が入れ替わる)。帯から紫の房が垂れる。転移の巻物と同じ作りで、帯・紋・玉の色を替える。"""
    face(sc, f, [(-10, 2), (10, 2), (10, 13), (-10, 13)], 'paper', 4)
    sc.ring(f, 0, 7.5, 4.0, 0.8, 'gold', edge=False)                                       # 金の輪と、輪の上を回る二つの矢じり
    for a0 in (70.0, 250.0):
        g = f.sub(4.0 * math.cos(math.radians(a0)), 7.5 + 4.0 * math.sin(math.radians(a0)), a0 + 90)
        shape(sc, g, [(2.6, 0), (-1.2, -2.3), (-1.2, 2.3)], 'cloth_purple', 'flat', edge=False)
    sc.cap(f, -10, 13, 1.6, 10, 13, 1.6, 'paper')
    sc.cap(f, -12.5, 0, 0.9, 12.5, 0, 0.9, 'darkwood')
    sc.cap(f, -10, 0, 3.2, 10, 0, 3.2, 'paper')
    sc.cap(f, 0, -3.3, 1.7, 0, 3.3, 1.7, 'cloth_purple', edge=False)                       # 紫の帯
    stroke(sc, f, [(0.5, -3.2), (-1.0, -5.5), (0.5, -7.8)], [0.9, 0.8, 0.5], 'cloth_purple')   # 房
    sc.disc(f, 0, 0, 1.2, 'gold', edge=False)                                              # 帯の留め金
    sc.disc(f, -13, 0, 1.6, 'amethyst')
    sc.disc(f, 13, 0, 1.6, 'amethyst')
    spark(sc, f, 7, 15.2, 1.1, 'amethyst')


@item('card_pack', deg=82.0)
def cpack_(P, f, sc):
    """カードパック: 封をした紺の袋。口から札が 2 枚のぞき、表に金の帯と菱の紋。上下の縁は圧着の筋。四角 = 確かな中身、のぞく札 = 開けたくなる。"""
    g = f.sub(7, 3.5, -12)                                                                 # のぞく札(奥)
    face(sc, g, [(0, -4), (8.5, -4), (8.5, 4), (0, 4)], 'paper', 5)
    shape(sc, g, [(6.6, 0), (5, -1.5), (3.4, 0), (5, 1.5)], 'cloth_red', 'flat', edge=False)
    g = f.sub(7, -3, 9)                                                                    # のぞく札(手前)
    face(sc, g, [(0, -4), (6.5, -4), (6.5, 4), (0, 4)], 'paper', 4)
    sc.disc(g, 4, 0, 1.2, 'jet', edge=False)
    face(sc, f, [(-12.5, -8.5), (8, -8.5), (8, 8.5), (-12.5, 8.5)], 'cloth_blue', 3)        # 袋
    face(sc, f, [(5.6, -8.5), (8, -8.5), (8, 8.5), (5.6, 8.5)], 'cloth_blue', 5, False)     # 上の圧着
    face(sc, f, [(-12.5, -8.5), (-10.4, -8.5), (-10.4, 8.5), (-12.5, 8.5)], 'cloth_blue', 2, False)
    for v in (-6.5, -4, -1.5, 1, 3.5, 6):
        emb(sc, f, [(5.9, v), (7.7, v)], 0.22, -2)
        emb(sc, f, [(-12.2, v), (-10.7, v)], 0.22, -1)
    face(sc, f, [(-4.4, -8.5), (-0.4, -8.5), (-0.4, 8.5), (-4.4, 8.5)], 'gold', 3, False)   # 金の帯
    shape(sc, f, [(3.4, 0), (-2.4, -5.2), (-8.2, 0), (-2.4, 5.2)], 'gold', 'dome', 0.8)     # 菱の紋
    shape(sc, f, [(0.8, 0), (-2.4, -2.6), (-5.6, 0), (-2.4, 2.6)], 'sapphire', 'dome', 0.6, edge=False)
    spark(sc, f, 3.2, -6.2, 1.2, 'sun')


@item('unit_seal', deg=78.0)
def useal_(P, f, sc):
    """傭兵の札(攻城戦のユニット。2026-12-09): 雇いの証文の札。羊皮紙に墨の行、下に赤い封蝋と金の紋、上の穴に赤い紐。四角 = 確かな約束、封蝋 = 契り。"""
    stroke(sc, f, [(9.6, 0.3), (12.4, 1.8)], [0.7, 0.6], 'cloth_red')                        # 穴に通した紐
    face(sc, f, [(-11.5, -8), (11.5, -8), (11.5, 8), (-11.5, 8)], 'paper', 4)                # 札
    face(sc, f, [(-11.5, 6.2), (11.5, 6.2), (11.5, 8), (-11.5, 8)], 'paper', 2, False)       # 右の縁の影
    sc.disc(f, 9.3, 0, 1.1, 'jet', edge=False)                                              # 紐の穴
    for u, w in ((6.0, 5.0), (3.4, 5.6), (0.8, 3.6)):                                       # 墨の行
        face(sc, f, [(u - 0.3, -w), (u + 0.3, -w), (u + 0.3, w), (u - 0.3, w)], 'darkwood', 3, False)
    stroke(sc, f, [(-8.0, 1.6), (-12.6, 3.4)], [1.4, 0.9], 'cloth_red')                      # 封蝋の下の垂れ
    stroke(sc, f, [(-8.0, -1.6), (-12.8, -3.0)], [1.4, 0.9], 'cloth_red')
    sc.disc(f, -5.4, 0, 4.4, 'cloth_red')                                                    # 封蝋
    shape(sc, f, [(-3.0, 0), (-5.4, -2.3), (-7.8, 0), (-5.4, 2.3)], 'gold', 'dome', 0.6, edge=False)   # 金の紋


@item('wyvern_whistle', deg=50.0, long=True)
def wwhistle_(P, f, sc):
    """飛竜の角笛: 反った黒い角の笛。吹き口は骨、広がった口に金の輪、根元の金の輪から竜の翼の形の飾りと赤い紐が下がる。三角 = 鋭い・危ない(竜)。"""
    ctrl = arc(5, 27.0, 58.0, -12.5, -6.0, 90 + 30)
    pts = M1.spline(ctrl, [1.1, 1.8, 2.8, 3.9, 4.9])
    k = max(2, int(len(pts) * 0.2))
    tube(sc, f, pts[:k + 1], 'bone')
    tube(sc, f, pts[k:], 'horn', edge=True)
    for t in (0.2, 0.93):                                                                  # 金の輪
        j = max(1, min(len(pts) - 2, int(len(pts) * t)))
        tube(sc, f, [(u, v, r * 1.12) for u, v, r in pts[j - 1:j + 2]], 'gold', edge=False)
    for t in (0.45, 0.62, 0.78):
        across(sc, f, pts, int(len(pts) * t), 0.3, -1)
    u, v, r = pts[-1]
    sc.disc(f, u, v, r * 0.62, 'jet', edge=False)                                          # 口の穴
    u, v, r = at(pts, 0.2)
    stroke(sc, f, [(u, v - r), (u - 2.5, v - 5), (u + 1.5, v - 8.5)], [0.5, 0.5, 0.4], 'cloth_red', edge=False)
    g = f.sub(u + 1.5, v - 8.5, 200)                                                       # 翼の形の飾り
    shape(sc, g, [(0, 0), (6.5, -1.2), (5.2, 0.6), (6.8, 2.2), (4.6, 2.6), (5.2, 4.6), (2.6, 3.6), (0.6, 2.2)], 'gold', 'dome', 0.6)


@item('wyvern_speed_charm', deg=50.0, long=True)
def wcharm_(P, f, sc):
    """風切りの羽飾り: 風の色の長い風切り羽。軸の根元を金の輪で束ね、短い添え羽と、玉の付いた紐が下がる。なびく物 = 速さ。"""
    sc.cap(f, -15, 0, 0.5, -7, 0, 0.8, 'bone')
    leaf_at(sc, f, -9, -0.5, -24, 11, 2.2, 'white', vein=True, curl=-1.5)                  # 添え羽
    pts = [(-8 + 22 * t, 4.2 * math.sin(math.pi * t ** 0.75)) for t in np.linspace(0, 1, 10)]
    pts += [(-8 + 22 * t, -2.6 * math.sin(math.pi * t ** 0.75)) for t in np.linspace(1, 0, 10)[1:-1]]
    shape(sc, f, pts, 'wind', 'dome', 0.6)
    emb(sc, f, [(-8, 0), (13, 0.4)], 0.3, 2)                                               # 羽の軸
    for t in np.linspace(0.14, 0.86, 7):
        emb(sc, f, [(-8 + 22 * t, 0.2), (-10.5 + 22 * t, 3.8 * math.sin(math.pi * t ** 0.75))], 0.22, -1)
        emb(sc, f, [(-8 + 22 * t, -0.2), (-10 + 22 * t, -2.3 * math.sin(math.pi * t ** 0.75))], 0.22, -1)
    sc.cap(f, -9.6, -1.4, 0.9, -9.6, 1.4, 0.9, 'gold', edge=False)                         # 束ねる金の輪
    stroke(sc, f, [(-10, -1), (-13.5, -4), (-11.5, -8)], [0.45, 0.45, 0.4], 'cloth_red', edge=False)
    sc.disc(f, -11.5, -8.6, 1.5, 'topaz')
    spark(sc, f, 9, 6.2, 1.1, 'wind')


@item('wyvern_stamina_feed', deg=60.0)
def wfeed_(P, f, sc):
    """竜の滋養餌: 骨付きの大きな肉の塊。香草を巻いて紐で縛ってある。丸 = 満ちる・滋養、突き出た骨 = 竜の餌の大きさ。"""
    sc.cap(f, -15, 0, 1.3, -6, 0, 1.5, 'bone')                                             # 骨
    sc.disc(f, -15.4, -1.5, 1.7, 'bone')
    sc.disc(f, -15.4, 1.5, 1.7, 'bone')
    ell(sc, f, 3, 0, 10.5, 8.2, 'liq_red', mode='dome', k=0.9)                             # 肉
    ell(sc, f, 11, 0, 2.6, 5.6, 'pink', mode='flat', edge=False)                           # 切り口
    sc.ring(f, 11, 0, 1.5, 0.5, 'ivory', edge=False)                                       # 切り口の骨
    for u in (-2.5, 4):                                                                    # 縛る紐
        emb(sc, f, [(u, -7.6), (u + 0.6, 0), (u, 7.6)], 0.4, 2)
    leaf_at(sc, f, 0, 6.5, 62, 8.5, 2.0, 'leaf', vein=True, curl=0.8)                      # 香草
    leaf_at(sc, f, -1, 6, 100, 6.5, 1.6, 'leaf', vein=True, curl=-0.6)
    sc.big.tone[ellm(f, 5, -4, 3.2, 1.6, 20) & (sc.big.mat >= 0)] = 6                      # てり

# ---- レイドボスの魂石(依頼者 2026-12-07: スキルボードのパッシブとゲームチェンジャーを取る石。skillboard/LordStones)----
# 形は 6 体で同じ(しずく形の結晶に、中で燃える魂の火)。色はボスごと(盤の宝石の色 SkillBoardScreen.LORD_COLOR と揃える)。
SOUL_STONES = {'star_ram': 'topaz', 'mask_owl': 'amethyst', 'vessel_colossus': 'amber', 'frost_wyvern': 'ice', 'grudge_whale': 'teal', 'crater_dragon': 'ruby'}


def _soul_stone(mat):
    def draw(P, f, sc):
        shape(sc, f, [(13, 0), (6, 6.5), (-6, 9.5), (-12.5, 4), (-12.5, -4), (-6, -9.5), (6, -6.5)], mat, 'roof', 0.8)     # しずく形の結晶(上が尖る)
        shape(sc, f, [(5.5, 0), (0, 3.2), (-6, 3.6), (-8.5, 0), (-6, -3.6), (0, -3.2)], 'sun', 'dome', 0.5)                # 中の魂の火
        spark(sc, f, 9.5, -3.5, 1.2, 'white')
    return draw


for _lord, _mat in SOUL_STONES.items():
    item('soul_stone_' + _lord, deg=90.0)(_soul_stone(_mat))


# ---- ポーチ(依頼者の決定 2026-12-07: 3 段階 9/18/27 枠。形は名前の意味から。私の判断) ----
@item('pouch_small', deg=90.0)
def pouch_s_(P, f, sc):
    """小さなポーチ: 口を紐で絞った丸い革の小袋。丸 = やわらか・小さい。絞った口のひだと、垂れる紐の先の木の玉。"""
    ell(sc, f, -3, 0, 9.5, 9.0, 'leather', mode='dome', k=0.8)                               # 膨らんだ袋
    shape(sc, f, [(5, -4.5), (10.5, -6.5), (11.5, -2), (10.5, 2.5), (11, 6), (5, 4.5)], 'leather', 'dome', 0.5)   # 絞った口のひだ
    for v in (-3.5, -1, 1.5, 3.8):                                                             # ひだの筋
        emb(sc, f, [(5.5, v), (10.2, v * 1.25)], 0.3, -2)
    sc.cap(f, 5, -5.5, 0.8, 5, 5.5, 0.8, 'string')                                             # 絞り紐
    stroke(sc, f, [(5, 5.5), (2, 8.5), (-2, 9.5)], [0.4, 0.35, 0.3], 'string', edge=False)     # 垂れる紐
    sc.disc(f, -2.5, 9.8, 1.3, 'wood')                                                         # 紐の先の玉
    for u, v in ((-6, -4), (-9, 2), (-2, 4)):                                                  # 縫い目
        emb(sc, f, [(u, v), (u + 1.2, v + 0.6)], 0.25, -1)


@item('pouch', deg=90.0)
def pouch_m_(P, f, sc):
    """ポーチ: 腰に提げる四角い革の鞄。四角 = 確か。被せ蓋と真鍮の留め金、縁の縫い目、横に輪の付いた革紐。"""
    iso_box(sc, f, -11, -10, 18, 15, 5, 'leather')                                             # 本体
    shape(sc, f, [(4, -10.5), (6.8, -7.7), (6.8, 10.7), (4, 8.5), (-2, 8.5), (-4, 0), (-2, -10.5)], 'darkwood', 'dome', 0.4)   # 被せ蓋(下が丸い)
    face(sc, f, [(-3.6, -1.6), (-0.6, -1.6), (-0.6, 1.6), (-3.6, 1.6)], 'brass', 4)          # 留め金
    sc.disc(f, -2.1, 0, 0.6, 'iron_dark', edge=False)
    for v in (-8.5, -5, 4.5, 7):                                                               # 蓋の縫い目
        emb(sc, f, [(3.2, v), (3.2, v + 1.5)], 0.22, 2)
    for u in (-9.5, -7, -4.5):
        emb(sc, f, [(u, 7.4), (u + 1.2, 7.4)], 0.22, 2)
    sc.ring(f, 6.5, -12.5, 1.6, 0.45, 'brass')                                                 # 提げ輪
    stroke(sc, f, [(6.5, -11), (9, -6), (10.5, 0), (9.5, 6), (7.5, 10.5)], [0.7, 0.7, 0.7, 0.7, 0.6], 'leather', edge=True)   # 肩紐


@item('backpack', deg=90.0)
def backpack_(P, f, sc):
    """バックパック: 旅の背負い袋。四角い大きな胴に被せ蓋と 2 本の帯、上に巻いた寝袋、横の小袋。大 = 一番大きく、上の寝袋で旅の道具と分かる。"""
    iso_box(sc, f, -13, -9, 18, 19, 5, 'leather')                                              # 胴
    shape(sc, f, [(6, -9.5), (8.8, -6.7), (8.8, 11.7), (6, 9), (-3, 9), (-5, 0), (-3, -9.5)], 'darkwood', 'dome', 0.4)   # 被せ蓋
    for v in (-5, 4):                                                                          # 2 本の帯と金具
        face(sc, f, [(-12, v), (8.6, v), (8.6, v + 1.8), (-12, v + 1.8)], 'bark', 3, False)
        face(sc, f, [(-6, v - 0.4), (-3.6, v - 0.4), (-3.6, v + 2.2), (-6, v + 2.2)], 'brass', 4)
    ell(sc, f, 11, 1.5, 3.0, 10.5, 'cloth_blue', mode='dome', k=0.7)                          # 巻いた寝袋
    for v in (-5, 6):
        face(sc, f, [(8.4, v), (13.6, v), (13.6, v + 1.2), (8.4, v + 1.2)], 'bark', 3, False)
    sc.ring(f, 11, 12.2, 2.0, 0.5, 'cloth_blue', edge=False)                                  # 寝袋の巻きの端
    iso_box(sc, f, -10, -13.5, 4.5, 8, 2.5, 'leather', edge=True)                              # 横の小袋
    emb(sc, f, [(-3, -13), (-3, -9.5)], 0.25, -2)


# ---- ファンタジーの敵の素材(2026-12-10。私の判断): 今の形を借りて色を替える。下絵の揺らしは名前で変わるので影絵も少しずつ違う ----
def alias(new, base, mapping):
    Z[new] = NS(**vars(Z[base]))
    b0 = M2.BUILD['z:' + base]

    def build(P):
        u0, u1, wd, draw = b0(P)

        def d2(f, sc):
            draw(f, sc)
            for a, b in mapping.items():
                if a in sc.big.names:
                    sc.big.names[sc.big.names.index(a)] = b
        return u0, u1, wd, d2
    M2.BUILD['z:' + new] = build


FANTASY = {
    'rock_core': ('frost_ore', {'bluesteel': 'eye'}),
    'pixie_wing': ('frost_petal', {'pink': 'topaz'}),
    'mandrake_root': ('marsh_herb', {'bone': 'clay'}),
    'mimic_tooth': ('wolf_fang', {'horn': 'gold', 'leather': 'cloth_red'}),
    'dryad_bark': ('coffin_plank', {'darkwood': 'bark', 'iron': 'leaf'}),
    'centaur_fletching': ('fire_plume', {'feather': 'fur_gray', 'fire': 'black', 'sun': 'white'}),
    'unicorn_horn': ('quartz_tusk', {'quartz': 'jet', 'bone': 'amethyst'}),
    'djinn_orb': ('heat_orb', {'sun': 'wind', 'amber': 'sapphire'}),
    'golem_glass': ('salt_crystal', {'salt': 'sand_glass'}),
    'lamia_scale': ('wyvern_scale', {'bluesteel': 'teal', 'ice': 'emerald'}),
    'manticore_stinger': ('bee_stinger', {'topaz': 'fur_tan'}),
    'ifrit_ember': ('wisp_ember', {'wind': 'fire', 'black': 'peat', 'fire': 'sun'}),
    'rime_core': ('gale_core', {'wind': 'ice', 'stone': 'white'}),
    'harpy_quill': ('fire_plume', {'feather': 'white', 'fire': 'petal_ice', 'sun': 'ice'}),
    'griffon_feather': ('fire_plume', {'feather': 'mane', 'fire': 'leather', 'sun': 'fur_tan'}),
    'gargoyle_obsidian': ('vessel_shard', {'clay': 'jet', 'sapphire': 'amethyst'}),
    'giant_beard': ('king_ice', {'ice': 'petal_ice', 'fur_gray': 'white'}),
    'chimera_mane': ('golden_mane', {'mane': 'fire', 'gold': 'ruby'}),
    'troll_hide': ('moss_pelt', {'fur_gray': 'toad', 'moss': 'peat'}),
    'banshee_veil': ('spider_silk', {'web': 'string', 'cloth_red': 'cloth_purple'}),
    'lich_phylactery': ('soul_stone_grudge_whale', {'teal': 'liq_green', 'sun': 'emerald'}),
    'hydra_fang': ('wolf_fang', {'horn': 'toad', 'ivory': 'liq_green', 'leather': 'peat'}),
}
for _n, (_b, _m) in FANTASY.items():
    alias(_n, _b, _m)
# 素材を落とさなかった 13 体の素材(2026-12-14。形は近い品の色替え。私の判断)
DROPS13 = {
    'goblin_tooth': ('wolf_fang', {'horn': 'rust', 'leather': 'cloth_green'}),
    'golden_feather': ('fire_plume', {'feather': 'gold', 'fire': 'sun', 'sun': 'topaz'}),
    'beetle_horn': ('quartz_tusk', {'quartz': 'jet', 'bone': 'moss'}),
    'queen_silk': ('spider_silk', {'web': 'white', 'cloth_red': 'gold'}),
    'knight_plume': ('fire_plume', {'feather': 'cloth_blue', 'fire': 'silver', 'sun': 'gold'}),
    'fist_core': ('frost_ore', {'bluesteel': 'amber'}),
    'violin_string': ('puppet_string', {'string': 'web', 'brass': 'gold', 'wood': 'darkwood'}),
    'horn_reed': ('quartz_tusk', {'quartz': 'brass', 'bone': 'horn'}),
    'harp_chime': ('heat_orb', {'amber': 'lantern', 'sun': 'pink'}),
    'ember_page': ('travel_scroll', {'paper': 'parch', 'darkwood': 'peat', 'gold': 'black', 'wind': 'fire'}),
    'bone_quill': ('fire_plume', {'feather': 'bone', 'fire': 'black', 'sun': 'parch', 'bone': 'ivory'}),
    'coin_bone': ('old_coin', {'silver': 'ivory'}),
    'ash_bone': ('wolf_fang', {'horn': 'stone', 'ivory': 'bone', 'leather': 'black'}),
}
for _n, (_b, _m) in DROPS13.items():
    alias(_n, _b, _m)


def three(name):
    P = Z[name]
    return finish(place('z:' + name, P, fill=P.fill), 'z3' + name)


REFS = ['wolf_fang', 'old_coin', 'frost_crystal', 'heat_orb', 'skill_book', 'travel_scroll', 'key_gale_cave', 'leopard_pelt']
_REFS = {}


PREV35 = ('ward_', 'key_', 'house_key', 'wisdom_tonic', 'fortune_tonic', 'fest_tonic')   # 秘薬も薬(2026-11-26)      # 依頼者の指示: 3+5 では薬と鍵だけゼロベースの前の形(item_shape_all)を使う


def three_five(name, n=10):
    if name.startswith(PREV35):
        import item_shape_all
        return item_shape_all.three_five(name)
    if not _REFS:
        _REFS.update({r: place('z:' + r, Z[r], Z[r].fill).big.mat >= 0 for r in REFS})
    refs = [m for r, m in _REFS.items() if r != name]
    rnd = np.random.RandomState(sum(map(ord, name)) * 7 + len(name))
    P0 = Z[name]
    best = None
    for _ in range(n):
        P = jitter(P0, rnd)
        P.deg = (45 if P0.long else P0.deg) + rnd.uniform(-9, 9)
        sc = place('z:' + name, P, fill=P0.fill * rnd.uniform(0.84, 0.97))
        val = M2.score(sc.big.mat >= 0, refs)
        if best is None or val > best[0]:
            best = (val, sc)
    return finish(best[1], 'z35' + name)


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
    missing = [n for n in NAMES if n not in Z]
    assert not missing, missing
    names = [n for n in NAMES if not args or any(a in n for a in args)]
    sheet(three, 'item_zero3.png', names)
    if '--only3' not in sys.argv:
        sheet(three_five, 'item_zero35.png', names)


if __name__ == '__main__':
    main([a for a in sys.argv[1:] if not a.startswith('--')])
