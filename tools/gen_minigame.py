#!/usr/bin/env python3
"""生産のミニゲーム(鍛冶・料理・調合・細工)の画面の絵。python3 tools/gen_minigame.py

出力: assets/mmmo/textures/gui/minigame/*.png、確かめ: tools/preview/minigame_assets.png
様式: 1 画素 = GUI の 1 画素のドット絵。光は左上から。縁は暗い色で 1 画素。熱で色が変わる物(刃・地金・具)は灰色の陰影だけで描き、
画面で色を掛ける(client/ui/ForgeScreen・CookScreen の setColor)。光る物(炎・照り返し)は加算で重ねる glow を使う。
大きさは画面の配置(ForgeScreen・CookScreen の定数)と揃える。依頼者の指示 2026-12-12「ミニゲームの見た目のクオリティ上げて」。
"""
import math
import os

import numpy as np
from PIL import Image

import stable_png  # noqa: F401  画素が同じ PNG は書き直さない

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo/textures/gui/minigame')
PREVIEW = os.path.join(HERE, 'preview', 'minigame_assets.png')


# ---- 小物

def hash2(x, y, seed):
    """決まった乱数(0〜1)。x, y は numpy の配列でもよい。"""
    h = (np.asarray(x, np.int64) * 374761393 + np.asarray(y, np.int64) * 668265263 + seed * 144665) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0


def smooth_noise(w, h, cell, seed):
    """なめらかなむら(格子の値を双一次で補う)。"""
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float64)
    gx, gy = xs / cell, ys / cell
    x0, y0 = np.floor(gx).astype(np.int64), np.floor(gy).astype(np.int64)
    fx, fy = gx - x0, gy - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a, b = hash2(x0, y0, seed), hash2(x0 + 1, y0, seed)
    c, d = hash2(x0, y0 + 1, seed), hash2(x0 + 1, y0 + 1, seed)
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def canvas(w, h):
    return np.zeros((h, w, 4), np.float64)


def put(px, mask, col, a=255):
    """mask の所へ色(RGB の配列か、画素ごとの (h,w,3))。"""
    col = np.asarray(col, np.float64)
    if col.ndim == 3:
        px[mask, :3] = col[mask]
    else:
        px[mask, :3] = col
    px[mask, 3] = a


def shade(col, k):
    """色を k 倍(明るく・暗く)。"""
    return np.clip(np.asarray(col, np.float64) * k, 0, 255)


def outline(px, col=(18, 12, 10)):
    """不透明な所の外側 1 画素に縁。"""
    a = px[:, :, 3] > 0
    edge = np.zeros_like(a)
    edge[1:, :] |= a[:-1, :]
    edge[:-1, :] |= a[1:, :]
    edge[:, 1:] |= a[:, :-1]
    edge[:, :-1] |= a[:, 1:]
    edge &= ~a
    put(px, edge, col)


def inner_edge(px, col, top_light=None, bottom_dark=None):
    """不透明な所の内側の上の縁を明るく、下の縁を暗く(立体)。"""
    a = px[:, :, 3] > 0
    if top_light is not None:
        t = a.copy()
        t[1:, :] &= ~a[:-1, :]
        t[0, :] &= True
        px[t, :3] = np.clip(px[t, :3] * top_light, 0, 255)
    if bottom_dark is not None:
        b = a.copy()
        b[:-1, :] &= ~a[1:, :]
        px[b, :3] = px[b, :3] * bottom_dark


def save(px, name):
    img = Image.fromarray(np.clip(np.round(px), 0, 255).astype(np.uint8), 'RGBA')
    os.makedirs(OUT, exist_ok=True)
    img.save(os.path.join(OUT, name + '.png'))
    return img


def grid(w, h):
    ys, xs = np.mgrid[0:h, 0:w]
    return xs.astype(np.float64), ys.astype(np.float64)


# ---- 背景(300×104。ForgeScreen・CookScreen の作業場の帯)

SCENE_W, SCENE_H = 300, 104


def stone_wall(w, h, seed, base, mortar, rows=11, brick=22):
    """不揃いな石積み。段ごとにずらし、石ごとに明暗。"""
    xs, ys = grid(w, h)
    px = canvas(w, h)
    row = (ys // rows).astype(np.int64)
    off = (row % 2) * (brick // 2) + (hash2(row, 0, seed) * 6).astype(np.int64)
    col_i = ((xs + off) // brick).astype(np.int64)
    lx = (xs + off) % brick
    ly = ys % rows
    tone = 0.78 + 0.32 * hash2(col_i, row, seed + 1)
    grain = 0.92 + 0.16 * smooth_noise(w, h, 3, seed + 2)
    fine = 0.94 + 0.12 * hash2(xs, ys, seed + 3)
    rgb = np.asarray(base)[None, None, :] * (tone * grain * fine)[:, :, None]
    # 石の上の縁は明るく、下と右は暗く(光は左上)
    rgb = np.where((ly == 1)[:, :, None], rgb * 1.18, rgb)
    rgb = np.where((ly == rows - 2)[:, :, None] | (lx == brick - 2)[:, :, None], rgb * 0.8, rgb)
    put(px, np.ones((h, w), bool), rgb)
    joint = (ly == 0) | (lx == 0)
    put(px, joint, shade(mortar, 1.0))
    return px


def forge_scene():
    w, h = SCENE_W, SCENE_H
    px = stone_wall(w, h, 11, (70, 58, 54), (30, 24, 22))
    xs, ys = grid(w, h)
    # 炉の側(左)が温かく、右へ行くほど暗い
    warm = np.clip(1 - xs / w, 0, 1) ** 1.6
    px[:, :, 0] = np.clip(px[:, :, 0] * (0.55 + 0.75 * warm) + 26 * warm, 0, 255)
    px[:, :, 1] = np.clip(px[:, :, 1] * (0.55 + 0.45 * warm) + 8 * warm, 0, 255)
    px[:, :, 2] = px[:, :, 2] * (0.55 + 0.25 * warm)
    # 床(土と煤)
    floor = ys >= h - 14
    fn = 0.8 + 0.3 * hash2(xs, ys, 5) * smooth_noise(w, h, 4, 6)
    put(px, floor, np.stack([44 * fn, 34 * fn, 28 * fn], -1))
    put(px, ys == h - 14, (22, 16, 14))
    # 煤のむら(上が暗い)
    px[:, :, :3] *= (0.7 + 0.3 * np.clip(ys / 40, 0, 1))[:, :, None]
    return save(px, 'forge_scene')


def wood_scene():
    w, h = SCENE_W, SCENE_H
    xs, ys = grid(w, h)
    px = canvas(w, h)
    board = (xs // 15).astype(np.int64)
    tone = 0.82 + 0.28 * hash2(board, 0, 21)
    grain = 0.85 + 0.25 * smooth_noise(w, h, 2, 22) * (0.8 + 0.4 * np.sin((ys + board * 7) * 0.45 + xs * 0.05) ** 2)
    rgb = np.stack([118 * tone * grain, 82 * tone * grain, 50 * tone * grain], -1)
    put(px, np.ones((h, w), bool), rgb)
    put(px, (xs % 15 == 0), (48, 32, 20))
    put(px, (xs % 15 == 1), (150, 110, 70))
    # 釘
    for bx in range(0, w, 15):
        for yy in (8, h - 24):
            put(px, (xs == bx + 7) & (ys == yy), (40, 36, 34))
    # 作業台(下)
    bench = ys >= h - 16
    bn = 0.85 + 0.2 * smooth_noise(w, h, 3, 23)
    put(px, bench, np.stack([150 * bn, 108 * bn, 66 * bn], -1))
    put(px, ys == h - 16, (190, 146, 96))
    put(px, ys == h - 15, (96, 64, 38))
    # おが屑
    dust = bench & (hash2(xs, ys, 24) > 0.93)
    put(px, dust, (214, 180, 128))
    # 窓の光(左上から斜め)
    light = np.clip(1 - np.abs((xs - ys * 0.8) - 60) / 50, 0, 1) * (ys < h - 16)
    px[:, :, :3] = np.clip(px[:, :, :3] * (1 + 0.25 * light[:, :, None]), 0, 255)
    return save(px, 'wood_scene')


def kitchen_scene():
    w, h = SCENE_W, SCENE_H
    xs, ys = grid(w, h)
    px = canvas(w, h)
    # 白い陶の壁(10×10 の目地)。ところどころ青い模様の札
    tx, ty = (xs // 10).astype(np.int64), (ys // 10).astype(np.int64)
    t = 0.9 + 0.1 * hash2(tx, ty, 31)
    sheen = 1 + 0.08 * ((xs % 10) < 3) * ((ys % 10) < 3)
    rgb = np.stack([226 * t * sheen, 220 * t * sheen, 204 * t * sheen], -1)
    put(px, np.ones((h, w), bool), np.clip(rgb, 0, 255))
    deco = (hash2(tx * 7 + 3, ty * 13 + 5, 32) > 0.94) & (ys < h - 26)
    cx, cy = xs % 10, ys % 10
    motif = deco & ((np.abs(cx - 4.5) + np.abs(cy - 4.5)) <= 3) & ((np.abs(cx - 4.5) + np.abs(cy - 4.5)) >= 2)
    put(px, motif, (70, 110, 160))
    put(px, (xs % 10 == 0) | (ys % 10 == 0), (168, 160, 146))
    # 竈の石の台(下 26)
    top = h - 26
    counter = ys >= top
    cn = 0.82 + 0.25 * smooth_noise(w, h, 3, 33) * (0.9 + 0.2 * hash2(xs, ys, 34))
    put(px, counter, np.stack([96 * cn, 90 * cn, 86 * cn], -1))
    put(px, ys == top, (150, 144, 136))
    put(px, ys == top + 1, (120, 114, 108))
    put(px, (ys == h - 1), (40, 36, 34))
    for bx in range(0, w, 24):
        put(px, counter & (xs == bx + (ys // 12) % 2 * 12), (60, 56, 54))
    return save(px, 'kitchen_scene')


# ---- 鍛冶

def furnace():
    """炉(56×72)。口(アーチ)は抜いて、後ろに火を描く。上は煙突のかさ。口は x 12〜44・y 28〜52(ForgeScreen と揃える)。"""
    w, h = 56, 72
    xs, ys = grid(w, h)
    px = canvas(w, h)
    # かさ(上 20。下へ広がる台形)と煙突
    cxm = 28
    hood = (ys < 18) & (np.abs(xs - cxm) <= 10 + ys * 0.9)
    chim = (ys < 7) & (np.abs(xs - cxm) <= 6)
    body = (ys >= 18) & (xs >= 2) & (xs <= 53)
    stone = stone_wall(w, h, 41, (104, 92, 86), (44, 36, 32), rows=7, brick=11)
    put(px, hood | chim | body, stone[:, :, :3])
    # かさは鉄(暗い)
    put(px, hood & (ys >= 8), np.stack([58 + 0 * xs, 52 + 0 * xs, 52 + 0 * xs], -1) * (0.9 + 0.2 * hash2(xs, ys, 42))[:, :, None])
    put(px, hood & (ys == 17), (34, 30, 30))
    put(px, hood & (np.abs(np.abs(xs - cxm) - (10 + ys * 0.9)) < 1), (90, 84, 84))
    # 口のアーチ(抜く)と、迫石(明るい縁)
    my, mh, mw = 28, 24, 32
    arch_r = mw / 2
    inside = (np.abs(xs - cxm) <= arch_r) & (ys >= my) & (ys <= my + mh) & ((ys >= my + arch_r) | (np.hypot(xs - cxm, ys - (my + arch_r)) <= arch_r))
    ring = (np.abs(xs - cxm) <= arch_r + 4) & (ys >= my - 4) & (ys <= my + mh) & ((ys >= my + arch_r) | (np.hypot(xs - cxm, ys - (my + arch_r)) <= arch_r + 4)) & ~inside
    ang = np.arctan2(ys - (my + arch_r), xs - cxm)
    voss = (np.floor((ang + math.pi) / (math.pi / 9)) % 2).astype(bool)
    put(px, ring, np.where(voss[:, :, None], [[[150, 112, 84]]], [[[128, 94, 70]]]) * (0.9 + 0.15 * hash2(xs, ys, 43))[:, :, None])
    px[inside] = 0
    # 炉床の台(下 10)
    base = (ys >= h - 8) & body
    put(px, base, np.stack([82 + 0 * xs, 72 + 0 * xs, 66 + 0 * xs], -1) * (0.85 + 0.2 * hash2(xs, ys, 44))[:, :, None])
    put(px, base & (ys == h - 8), (130, 118, 108))
    outline(px)
    return save(px, 'furnace')


def bellows():
    """ふいごの板(46×6。上と下で同じ絵)と口金(10×6)。蛇腹は画面で描く。"""
    w, h = 46, 6
    xs, ys = grid(w, h)
    px = canvas(w, h)
    wood = 0.85 + 0.25 * np.sin(xs * 0.9 + ys * 2.1) ** 2 * hash2(xs // 3, ys, 51)
    put(px, np.ones((h, w), bool), np.stack([132 * wood, 88 * wood, 50 * wood], -1))
    put(px, ys == 0, (176, 126, 80))
    put(px, ys == h - 1, (70, 44, 24))
    for nx in (3, 12, 23, 34, 42):
        put(px, (xs == nx) & (ys == 2), (220, 190, 90))
        put(px, (xs == nx) & (ys == 3), (150, 120, 50))
    # 取っ手
    save(px, 'bellows_board')
    w2, h2 = 12, 6
    xs, ys = grid(w2, h2)
    p2 = canvas(w2, h2)
    put(p2, ys >= 1 + xs * 0.15, (170, 136, 70))
    put(p2, (ys >= 1 + xs * 0.15) & (ys >= 4), (120, 92, 44))
    put(p2, (ys >= 1 + xs * 0.15) & (ys <= 1 + xs * 0.15 + 1), (230, 200, 120))
    outline(p2)
    return save(p2, 'bellows_nozzle')


def anvil():
    """金床(210×22)。上の面(x 26〜206)は平ら、左に角、細い腰と広い足。地金の柱はこの面に立つ(ForgeScreen と揃える)。"""
    w, h = 210, 22
    xs, ys = grid(w, h)
    px = canvas(w, h)
    face = (ys >= 0) & (ys <= 5) & (xs >= 26) & (xs <= 206)
    horn = (ys >= 0) & (ys <= 5) & (xs < 26) & (np.abs(ys - 2 - (26 - xs) * 0.04) <= 0.5 + xs * 0.12)
    waist = (ys > 5) & (ys <= 15) & (np.abs(xs - 116) <= 40 + np.abs(ys - 10) * 4)
    foot = (ys > 15) & (np.abs(xs - 116) <= 70) & (ys <= 21)
    m = face | horn | waist | foot
    n = 0.9 + 0.14 * hash2(xs, ys, 61) * smooth_noise(w, h, 3, 62)
    # 光は左上: 上の面が一番明るく、縦の面は左ほど明るい
    lit = 0.75 + 0.3 * (1 - xs / w)
    base = np.stack([84 * n * lit, 88 * n * lit, 98 * n * lit], -1)
    put(px, m, base)
    put(px, face & (ys <= 1), (190, 196, 206))
    put(px, face & (ys == 2), (138, 144, 156))
    put(px, horn & (ys <= 2), (160, 166, 178))
    put(px, (face | horn) & (ys == 5), (40, 42, 50))
    put(px, foot & (ys == 16), (120, 124, 136))
    put(px, foot & (ys >= 20), (36, 38, 44))
    outline(px)
    return save(px, 'anvil')


def hammer():
    """鎚(14×30。柄の端が下・頭が上。画面で柄の端を軸に回す)。"""
    w, h = 14, 30
    xs, ys = grid(w, h)
    px = canvas(w, h)
    handle = (np.abs(xs - 7) <= 1) & (ys >= 8)
    hn = 0.85 + 0.2 * hash2(xs, ys // 2, 71)
    put(px, handle, np.stack([150 * hn, 104 * hn, 60 * hn], -1))
    put(px, handle & (xs == 6), (186, 136, 84))
    put(px, handle & (ys >= 24), (80, 50, 30))   # 握りの革
    head = (ys >= 0) & (ys <= 7) & (xs >= 0) & (xs <= 13)
    put(px, head, (110, 114, 124))
    put(px, head & (ys <= 1), (196, 200, 210))
    put(px, head & (ys >= 6), (60, 62, 70))
    put(px, head & (xs <= 1), (150, 154, 164))
    outline(px)
    return save(px, 'hammer')


def metal_bar():
    """地金の柱の陰影(16×64 の灰色。画面で縦に伸ばし、熱の色を掛ける)。"""
    w, h = 16, 64
    xs, ys = grid(w, h)
    px = canvas(w, h)
    k = 0.72 + 0.35 * np.cos((xs - 4) / w * math.pi * 0.9) ** 2   # 丸みの陰影(左寄りに光)
    k = k * (0.95 + 0.08 * hash2(xs, ys // 3, 81))
    put(px, np.ones((h, w), bool), np.stack([255 * k] * 3, -1) * 0.92)
    put(px, xs == 0, (150, 150, 150))
    put(px, xs == w - 1, (110, 110, 110))
    return save(px, 'metal_bar')


def blade():
    """焼き入れの刃(180×14。灰色の陰影。画面で熱の色を掛ける)と茎。"""
    w, h = 184, 16
    xs, ys = grid(w, h)
    px = canvas(w, h)
    tang = (xs < 22) & (np.abs(ys - 8) <= 2)
    guard = (xs >= 22) & (xs <= 25) & (np.abs(ys - 8) <= 7)
    tip = 160
    body = (xs > 25) & (xs <= tip) & (ys >= 3) & (ys <= 12)
    point = (xs > tip) & (ys >= 3 + (xs - tip) * 0.38) & (ys <= 12 - (xs - tip) * 0.0) & (ys >= 3) & (ys <= 12 - np.maximum(0, xs - tip - 12) * 0.9)
    m = body | point
    k = np.where(ys <= 5, 1.0, np.where(ys <= 9, 0.86, 0.7))   # 鎬(しのぎ)と刃
    k = k * (0.95 + 0.06 * hash2(xs // 2, ys, 91))
    put(px, m, np.stack([235 * k] * 3, -1))
    put(px, m & (ys == 12), (255, 255, 255))   # 刃先の光
    put(px, tang, (74, 52, 34))
    put(px, tang & (ys == 6), (110, 80, 52))
    put(px, guard, (150, 124, 70))
    put(px, guard & (xs == 22), (210, 180, 110))
    outline(px)
    return save(px, 'blade')


def tub():
    """焼き入れの桶(110×34。上の面は抜いて、水か油の色を画面で描く)。"""
    w, h = 110, 34
    xs, ys = grid(w, h)
    px = canvas(w, h)
    body = (ys >= 6) & (np.abs(xs - 55) <= 52 - (ys - 6) * 0.14)
    stave = (xs // 9).astype(np.int64)
    sn = 0.82 + 0.3 * hash2(stave, 0, 101) * (0.9 + 0.15 * hash2(xs, ys, 102))
    put(px, body, np.stack([128 * sn, 86 * sn, 50 * sn], -1))
    put(px, body & (xs % 9 == 0), (64, 40, 24))
    for hy in (11, 26):
        put(px, body & (np.abs(ys - hy) <= 1), (70, 74, 84))
        put(px, body & (ys == hy - 1), (130, 136, 150))
    rim = (np.abs(ys - 6) <= 6) & (((xs - 55) / 53) ** 2 + ((ys - 6) / 6) ** 2 <= 1)
    inner = ((xs - 55) / 49) ** 2 + ((ys - 6) / 4.5) ** 2 <= 1
    put(px, rim, (150, 104, 62))
    px[inner] = 0
    outline(px)
    return save(px, 'tub')


# ---- 木(弓・杖)

def wood_grain():
    """木の柱の木目(16×64。縦に繰り返す)。"""
    w, h = 16, 64
    xs, ys = grid(w, h)
    px = canvas(w, h)
    g = np.sin(xs * 1.3 + np.sin(ys * 0.21) * 1.6) * 0.5 + 0.5
    k = 0.8 + 0.22 * g + 0.06 * hash2(xs, ys, 111)
    put(px, np.ones((h, w), bool), np.stack([196 * k, 146 * k, 92 * k], -1))
    put(px, xs == 0, (232, 190, 130))
    put(px, xs == w - 1, (110, 72, 40))
    return save(px, 'wood_grain')


def knot():
    w = 12
    xs, ys = grid(w, w)
    px = canvas(w, w)
    r = np.hypot(xs - 5.5, (ys - 5.5) * 1.4)
    put(px, r <= 5, (118, 76, 40))
    put(px, (r <= 5) & (np.sin(r * 2.2) > 0.3), (90, 56, 28))
    put(px, r <= 1.6, (60, 36, 18))
    return save(px, 'knot')


def knife():
    """削り刀(22×8)。"""
    w, h = 22, 8
    xs, ys = grid(w, h)
    px = canvas(w, h)
    put(px, (xs < 8) & (np.abs(ys - 4) <= 1.5), (110, 70, 40))
    put(px, (xs >= 8) & (ys >= 2) & (ys <= 5 - np.maximum(0, xs - 16) * 0.5), (190, 194, 204))
    put(px, (xs >= 8) & (ys == 5) & (xs < 17), (240, 244, 250))
    outline(px)
    return save(px, 'knife')


# ---- 料理

def pan():
    """フライパン(上から。210×78)。縁の輪・底・木の柄。底は熱で照り返しを画面で重ねる。"""
    w, h = 210, 78
    xs, ys = grid(w, h)
    px = canvas(w, h)
    cx, cy, rx, ry = 88, 39, 86, 37   # 中心は ForgeScreen ではなく CookScreen の panCx に合わせる
    e = ((xs - cx) / rx) ** 2 + ((ys - cy) / ry) ** 2
    rim = (e <= 1) & (e > 0.8)
    inside = e <= 0.8
    n = 0.9 + 0.12 * smooth_noise(w, h, 4, 121) + 0.05 * hash2(xs, ys, 122)
    put(px, inside, np.stack([46 * n, 44 * n, 48 * n], -1))
    # 底の焼けた跡の輪(使い込み)
    ring = np.abs(np.sqrt(e) - 0.55) < 0.03
    put(px, inside & ring, (38, 34, 36))
    # 縁: 上(奥)は内側が見えて暗い、下(手前)は外が光る
    ang = np.arctan2(ys - cy, xs - cx)
    lit = 0.6 + 0.5 * np.clip(-np.sin(ang + 0.6), 0, 1)
    put(px, rim, np.stack([96 * lit, 96 * lit, 104 * lit], -1))
    put(px, (e <= 1) & (e > 0.94) & (ys > cy), (150, 152, 162))
    # 柄
    handle = (xs > cx + rx - 4) & (np.abs(ys - cy) <= 4)
    grip = (xs > cx + rx + 12) & (np.abs(ys - cy) <= 5)
    put(px, handle, (70, 70, 78))
    put(px, handle & (ys == cy - 4), (130, 130, 140))
    gk = 0.85 + 0.2 * hash2(xs // 2, ys, 123)
    put(px, grip, np.stack([128 * gk, 84 * gk, 46 * gk], -1))
    put(px, grip & (ys == cy - 5), (170, 120, 74))
    put(px, grip & (xs == w - 3) & (ys == cy), (30, 20, 14))
    outline(px)
    return save(px, 'pan')


def piece():
    """焼く具(28×18。灰色の陰影と脂の筋。画面で焼き色を掛ける)。"""
    w, h = 28, 18
    xs, ys = grid(w, h)
    px = canvas(w, h)
    e = np.abs((xs - 13.5) / 13.5) ** 2.6 + np.abs((ys - 8.5) / 8.5) ** 2.6
    m = e <= 1
    k = 0.82 + 0.22 * (1 - ys / h) + 0.06 * hash2(xs, ys, 131)
    put(px, m, np.stack([240 * k] * 3, -1))
    fat = m & (np.abs(ys - 6 - np.sin(xs * 0.35) * 2.2) < 0.8)
    put(px, fat, (255, 255, 255))
    put(px, m & (e > 0.72) & (ys > 9), (170, 170, 170))   # 下側の縁の陰
    put(px, m & (e > 0.72) & (ys <= 4), (255, 255, 255))
    return save(px, 'piece')


def board():
    """上げた具を置く板(120×20)。"""
    w, h = 120, 20
    xs, ys = grid(w, h)
    px = canvas(w, h)
    m = (xs >= 1) & (xs <= w - 2) & (ys >= 2) & (ys <= h - 2)
    g = 0.85 + 0.22 * np.sin(ys * 1.1 + np.sin(xs * 0.08) * 2) ** 2 + 0.05 * hash2(xs, ys, 141)
    put(px, m, np.stack([196 * g, 150 * g, 96 * g], -1))
    put(px, m & (ys == 2), (230, 190, 130))
    put(px, m & (ys == h - 2), (120, 80, 46))
    put(px, (np.hypot(xs - (w - 8), ys - 10) <= 2), (60, 40, 24))
    outline(px)
    return save(px, 'board')


def pot():
    """鍋(斜め上から。160×84)。口(中心 80,16・横 69・縦 12)は抜いて、汁は画面で描く(汁 → 鍋の順)。"""
    w, h = 160, 84
    xs, ys = grid(w, h)
    px = canvas(w, h)
    cx = 80
    top = 16
    rx = 72
    t = (ys - top) / (h - top - 4)
    half = np.where(t < 0.55, rx, rx * np.sqrt(np.clip(1 - ((t - 0.55) / 0.45) ** 2, 0, 1)))
    body = (ys >= top) & (np.abs(xs - cx) <= half) & (t <= 1)
    lit = 0.55 + 0.55 * np.clip(1 - (xs - (cx - rx)) / (2 * rx), 0, 1) ** 0.7
    n = 0.9 + 0.12 * smooth_noise(w, h, 3, 151)
    put(px, body, np.stack([62 * lit * n, 60 * lit * n, 66 * lit * n], -1))
    put(px, body & (np.abs(xs - (cx - rx + 10)) <= 1), (150, 150, 162))   # 光の筋
    # 口の縁(楕円の輪)と、中(抜く)
    rim = ((xs - cx) / (rx + 3)) ** 2 + ((ys - top) / 15) ** 2 <= 1
    inner = ((xs - cx) / (rx - 3)) ** 2 + ((ys - top) / 12) ** 2 <= 1
    put(px, rim, (110, 110, 120))
    put(px, rim & (ys > top), (140, 140, 152))
    px[inner] = 0
    # 取っ手
    for sx in (-1, 1):
        hd = (np.abs(xs - (cx + sx * (rx + 7))) <= 5) & (np.abs(ys - (top + 8)) <= 2)
        put(px, hd, (70, 70, 80))
        put(px, hd & (ys == top + 6), (130, 130, 140))
    outline(px)
    return save(px, 'pot')


def burner():
    """竈の五徳(170×10)。"""
    w, h = 170, 10
    xs, ys = grid(w, h)
    px = canvas(w, h)
    put(px, (ys >= 6), (36, 34, 34))
    put(px, (ys == 6), (80, 76, 74))
    for bx in range(6, w, 22):
        put(px, (np.abs(xs - bx) <= 1) & (ys <= 6), (50, 48, 48))
    put(px, (ys >= 0) & (ys <= 1), (70, 66, 64))
    return save(px, 'burner')


def flame():
    """炎(3 こま。10×16。灰色に近い白から黄。画面で色を掛ける)。"""
    w, h = 10, 16
    frames = []
    for f in range(3):
        xs, ys = grid(w, h)
        px = canvas(w, h)
        sway = math.sin(f * 2.1) * 1.2
        t = ys / h
        half = 4.5 * np.sin(np.clip(t, 0, 1) * math.pi * 0.95) ** 0.8 * np.clip(t * 1.6, 0, 1)
        m = np.abs(xs - 4.5 - sway * (1 - t)) <= half
        core = np.abs(xs - 4.5 - sway * (1 - t)) <= half * 0.45
        put(px, m, (255, 150, 40), 220)
        put(px, m & (t > 0.35), (255, 200, 80), 235)
        put(px, core & (t > 0.45), (255, 250, 210), 255)
        frames.append(px)
    sheet = np.concatenate(frames, axis=1)
    return save(sheet, 'flame')


def plate():
    """味付けの皿(上から。84×84)。"""
    w = 84
    xs, ys = grid(w, w)
    px = canvas(w, w)
    r = np.hypot(xs - 41.5, ys - 41.5)
    put(px, r <= 41, (236, 232, 222))
    put(px, (r <= 41) & (r > 36), (246, 244, 238))
    put(px, (r <= 36) & (r > 33), (210, 204, 192))
    put(px, r <= 33, (232, 228, 218))
    ang = np.arctan2(ys - 41.5, xs - 41.5)
    put(px, (r <= 40) & (r > 38) & (np.cos(ang * 12) > 0.6), (90, 130, 176))   # 縁の模様
    put(px, (r <= 35) & (r > 33) & (ang > 2.0), (255, 255, 255))
    outline(px, (60, 54, 48))
    return save(px, 'plate')


def scum():
    w, h = 18, 12
    xs, ys = grid(w, h)
    px = canvas(w, h)
    blobs = [(5, 6, 4.5), (10, 5, 5), (13, 7, 3.8), (8, 8, 3.5)]
    m = np.zeros((h, w), bool)
    for bx, by, br in blobs:
        m |= np.hypot(xs - bx, (ys - by) * 1.3) <= br
    k = 0.85 + 0.2 * hash2(xs, ys, 161)
    put(px, m, np.stack([150 * k, 128 * k, 92 * k], -1), 230)
    for bx, by, br in blobs:
        put(px, np.hypot(xs - bx + 1, (ys - by + 1) * 1.3) <= 1.1, (226, 214, 180), 240)
    return save(px, 'scum')


# ---- 調合

def hsv(h, s, v):
    """h 0〜360、s・v 0〜1 → RGB(配列可)。"""
    h = np.asarray(h, np.float64) % 360 / 60
    i = np.floor(h).astype(np.int64) % 6
    f = h - np.floor(h)
    p, q, t = v * (1 - s), v * (1 - s * f), v * (1 - s * (1 - f))
    r = np.choose(i, [v, q, p, p, t, v])
    g = np.choose(i, [t, v, v, q, p, p])
    b = np.choose(i, [p, p, t, v, v, q])
    return np.stack([r, g, b], -1) * 255


def alch_hue(deg):
    """調合の図の向き(度。-90 = 上)→ 色相。赤(上)・黄(右下 30)・青(左下 150)。AlchScreen.mixColor と同じ。"""
    # 赤 -90 → 0、霊薬 -30 → 45(金)、黄 30 → 55、治療 90 → 120(緑)、青 150 → 220、-150 → 290(紫)
    pts = [(-90, 0), (-30, 42), (30, 56), (90, 120), (150, 220), (210, 290), (270, 360)]
    d = (np.asarray(deg, np.float64) + 90) % 360 - 90
    out = np.zeros_like(d)
    for (a0, h0), (a1, h1) in zip(pts, pts[1:]):
        m = (d >= a0) & (d <= a1)
        out = np.where(m, h0 + (h1 - h0) * (d - a0) / (a1 - a0), out)
    return out


def alch_map():
    """調合の図(98×98。羊皮紙の円に、向きの色が縁ほど濃く。真ん中は無色)。"""
    w = 98
    xs, ys = grid(w, w)
    px = canvas(w, w)
    dx, dy = xs - 48.5, ys - 48.5
    r = np.hypot(dx, dy) / 48
    deg = np.degrees(np.arctan2(dy, dx))
    paper = np.stack([232 + 0 * xs, 214 + 0 * xs, 170 + 0 * xs], -1) * (0.92 + 0.1 * smooth_noise(w, w, 5, 181))[:, :, None]
    col = hsv(alch_hue(deg), 0.75, 0.9)
    k = np.clip(r, 0, 1) ** 1.1 * 0.85
    rgb = paper * (1 - k[:, :, None]) + col * k[:, :, None]
    m = r <= 1
    put(px, m, rgb)
    # 同心の輪と放射の線(薄い墨)
    ink = (110, 80, 50)
    for rr in (0.33, 0.66):
        put(px, m & (np.abs(r - rr) < 0.012), ink, 120)
    for a in range(-90, 270, 60):
        ang = np.radians(a)
        dist = np.abs(dx * np.sin(ang) - dy * np.cos(ang))
        put(px, m & (dist < 0.5) & ((dx * np.cos(ang) + dy * np.sin(ang)) > 6), ink, 90)
    put(px, (r <= 1) & (r > 0.965), (90, 62, 36))
    put(px, (np.hypot(dx, dy) <= 2), (90, 62, 36))
    return save(px, 'alch_map')


def flask():
    """丸底のフラスコ(44×60)。ガラスだけ(中は抜く)。薬は画面で後ろに描く。"""
    w, h = 44, 60
    xs, ys = grid(w, h)
    px = canvas(w, h)
    bulb = np.hypot(xs - 21.5, ys - 40) <= 19
    neck = (np.abs(xs - 21.5) <= 5) & (ys >= 6) & (ys <= 26)
    lip = (np.abs(xs - 21.5) <= 7) & (ys >= 4) & (ys <= 7)
    inside = (np.hypot(xs - 21.5, ys - 40) <= 17) | ((np.abs(xs - 21.5) <= 3.2) & (ys >= 8) & (ys <= 26))
    shell = (bulb | neck | lip) & ~inside
    put(px, shell, (200, 220, 230), 200)
    put(px, inside, (220, 236, 244), 40)
    put(px, lip, (170, 190, 200), 230)
    # 光(左上の弧)
    hl = (np.abs(np.hypot(xs - 21.5, ys - 40) - 13) < 1.2) & (xs < 16) & (ys < 40)
    put(px, hl, (255, 255, 255), 210)
    put(px, (xs == 19) & (ys >= 10) & (ys <= 24), (255, 255, 255), 180)
    outline(px, (40, 54, 64))
    return save(px, 'flask')


def drop_bottle():
    """滴の小瓶(18×26。灰色の陰影。画面で赤・青・黄を掛ける)。"""
    w, h = 18, 26
    xs, ys = grid(w, h)
    px = canvas(w, h)
    body = (np.abs(xs - 8.5) <= 7) & (ys >= 10) & (ys <= 24) & ~((ys > 21) & (np.abs(xs - 8.5) > 6))
    shoulder = (np.abs(xs - 8.5) <= 7 - (10 - ys) * 1.2) & (ys >= 6) & (ys < 10)
    neck = (np.abs(xs - 8.5) <= 2) & (ys >= 3) & (ys < 7)
    k = 0.7 + 0.35 * np.clip(1 - (xs - 2) / 14, 0, 1)
    put(px, body | shoulder | neck, np.stack([235 * k] * 3, -1))
    put(px, (body | shoulder) & (xs == 4) & (ys >= 9) & (ys <= 20), (255, 255, 255))
    cork = (np.abs(xs - 8.5) <= 2.5) & (ys >= 0) & (ys < 4)
    put(px, cork, (170, 120, 70))
    put(px, cork & (ys == 0), (210, 160, 100))
    put(px, (body) & (ys >= 13) & (ys <= 17) & (np.abs(xs - 8.5) <= 5), (250, 244, 226))   # 札
    outline(px, (30, 24, 20))
    return save(px, 'drop_bottle')


def water_jug():
    w, h = 22, 26
    xs, ys = grid(w, h)
    px = canvas(w, h)
    body = np.hypot((xs - 10) / 9, (ys - 16) / 9) <= 1
    neck = (np.abs(xs - 10) <= 4) & (ys >= 3) & (ys <= 9)
    k = 0.75 + 0.35 * np.clip(1 - (xs - 2) / 16, 0, 1)
    put(px, body | neck, np.stack([150 * k, 98 * k, 64 * k], -1))
    put(px, neck & (ys <= 4), (176, 120, 80))
    handle = (np.abs(np.hypot(xs - 18, ys - 13) - 4) < 1.1) & (xs > 18)
    put(px, handle, (130, 84, 54))
    put(px, body & (np.abs(ys - 15) <= 1), (80, 120, 170))   # 青い帯
    outline(px, (36, 22, 14))
    return save(px, 'water_jug')


def ladle_rod():
    """かき混ぜ棒(8×34)。"""
    w, h = 8, 34
    xs, ys = grid(w, h)
    px = canvas(w, h)
    put(px, (np.abs(xs - 3.5) <= 1) & (ys <= 26), (180, 136, 86))
    put(px, (xs == 3) & (ys <= 26), (214, 170, 116))
    put(px, (np.abs(xs - 3.5) <= 3) & (ys > 26), (150, 108, 64))
    outline(px, (40, 26, 14))
    return save(px, 'ladle_rod')


def alch_scene():
    """調合室(300×104): 石壁に棚と色とりどりの瓶、下は作業台。"""
    w, h = SCENE_W, SCENE_H
    px = stone_wall(w, h, 191, (64, 60, 70), (28, 26, 32), rows=10, brick=20)
    xs, ys = grid(w, h)
    # 棚(2 段)と瓶
    for sy in (30, 58):
        put(px, (ys >= sy) & (ys <= sy + 3), (110, 74, 44))
        put(px, ys == sy, (150, 106, 66))
        put(px, ys == sy + 3, (60, 40, 24))
        bx = 6
        k = 0
        while bx < w - 10:
            hue = (hash2(bx, sy, 192) * 360)
            bw = 5 + int(hash2(bx, sy, 193) * 4)
            bh = 8 + int(hash2(bx, sy, 194) * 9)
            col = hsv(hue, 0.6, 0.8)
            m = (xs >= bx) & (xs < bx + bw) & (ys >= sy - bh) & (ys < sy) & ~((ys < sy - bh + 3) & (np.abs(xs - (bx + bw / 2 - 0.5)) > 1))
            put(px, m, col)
            put(px, m & (xs == bx + 1) & (ys < sy - 2), np.clip(col * 1.4 + 40, 0, 255))
            put(px, (np.abs(xs - (bx + bw / 2 - 0.5)) <= 1) & (ys == sy - bh), (150, 110, 70))
            bx += bw + 3 + int(hash2(bx, sy, 195) * 6)
            k += 1
    # 作業台
    table = ys >= h - 14
    tn = 0.85 + 0.2 * smooth_noise(w, h, 3, 196)
    put(px, table, np.stack([120 * tn, 82 * tn, 50 * tn], -1))
    put(px, ys == h - 14, (170, 124, 80))
    put(px, ys == h - 13, (70, 46, 26))
    # 蝋燭の光(右上)のむら
    light = np.clip(1 - np.hypot(xs - 260, ys - 20) / 140, 0, 1)
    px[:, :, 0] = np.clip(px[:, :, 0] * (0.7 + 0.5 * light), 0, 255)
    px[:, :, 1] = np.clip(px[:, :, 1] * (0.7 + 0.4 * light), 0, 255)
    px[:, :, 2] = px[:, :, 2] * (0.75 + 0.25 * light)
    return save(px, 'alch_scene')


# ---- 細工

def jewel_scene():
    """細工台(300×104): 濃い板張りの壁に道具掛け(やすり・やっとこ・ルーペ)、上に吊りランプの光、下は緑のフェルトの台。"""
    w, h = SCENE_W, SCENE_H
    xs, ys = grid(w, h)
    px = canvas(w, h)
    panel = (xs // 50).astype(np.int64)
    pn = 0.85 + 0.2 * smooth_noise(w, h, 3, 201) * (0.9 + 0.2 * hash2(panel, 0, 202))
    put(px, np.ones((h, w), bool), np.stack([84 * pn, 56 * pn, 40 * pn], -1))
    put(px, (xs % 50 == 0), (40, 26, 18))
    put(px, (xs % 50 == 1), (120, 84, 60))
    put(px, (ys % 34 == 0) & (ys < h - 18), (52, 34, 24))
    # 道具掛けの板と道具の影(左上・右上)
    sil = (30, 22, 18)
    for bx in (16, 238):
        put(px, (xs >= bx) & (xs < bx + 46) & (ys >= 8) & (ys <= 10), (130, 92, 60))
        for k in range(4):
            tx = bx + 5 + k * 11
            put(px, (np.abs(xs - tx) <= 0) & (ys >= 11) & (ys <= 30 - k * 2), sil)
            put(px, (np.abs(xs - tx) <= 1) & (ys >= 11) & (ys <= 15), sil)
    # 下: 緑のフェルトの台
    felt = ys >= h - 18
    fn = 0.85 + 0.2 * hash2(xs, ys, 203)
    put(px, felt, np.stack([40 * fn, 86 * fn, 60 * fn], -1))
    put(px, ys == h - 18, (150, 110, 70))
    put(px, ys == h - 17, (70, 48, 30))
    # 吊りランプの光(上の真ん中)
    light = np.clip(1 - np.hypot((xs - 150) / 1.4, ys - 4) / 120, 0, 1)
    px[:, :, 0] = np.clip(px[:, :, 0] * (0.55 + 0.75 * light) + 20 * light, 0, 255)
    px[:, :, 1] = np.clip(px[:, :, 1] * (0.55 + 0.65 * light) + 10 * light, 0, 255)
    px[:, :, 2] = px[:, :, 2] * (0.6 + 0.4 * light)
    return save(px, 'jewel_scene')


def grind_wheel():
    """研磨盤(横から。64×12 を 3 こま。回る筋)。"""
    w, h = 64, 12
    frames = []
    for f in range(3):
        xs, ys = grid(w, h)
        px = canvas(w, h)
        m = (ys >= 2) & (ys <= 9) & (xs >= 1) & (xs <= w - 2)
        k = 0.75 + 0.3 * (1 - np.abs(ys - 5) / 5)
        put(px, m, np.stack([150 * k, 150 * k, 160 * k], -1))
        streak = m & (((xs + f * 7 + ys * 3) % 13) < 2)
        put(px, streak, (210, 212, 222))
        put(px, m & (ys == 9), (80, 80, 90))
        axle = (np.abs(xs - 31.5) <= 3) & (ys <= 2)
        put(px, axle, (90, 70, 50))
        outline(px, (24, 22, 26))
        frames.append(px)
    return save(np.concatenate(frames, axis=1), 'grind_wheel')


def cloth():
    """磨きの布(22×12)。"""
    w, h = 22, 12
    xs, ys = grid(w, h)
    px = canvas(w, h)
    m = (np.abs(xs - 10.5) <= 10 - np.abs(ys - 6) * 0.5) & (np.abs(ys - 6) <= 5)
    k = 0.85 + 0.2 * np.sin(xs * 0.9 + ys * 0.5) ** 2
    put(px, m, np.stack([200 * k, 180 * k, 140 * k], -1))
    put(px, m & (ys <= 2), (230, 214, 176))
    outline(px, (60, 48, 30))
    return save(px, 'cloth')


# ---- 光と煙

def glow():
    """柔らかい丸い光(32×32。白。加算で色を掛けて重ねる)。"""
    w = 32
    xs, ys = grid(w, w)
    r = np.hypot(xs - 15.5, ys - 15.5) / 15.5
    a = np.clip(1 - r, 0, 1) ** 2.2
    px = canvas(w, w)
    px[:, :, :3] = 255
    px[:, :, 3] = 255 * a
    return save(px, 'glow')


def puff():
    """煙・湯気のひと固まり(12×12)。"""
    w = 12
    xs, ys = grid(w, w)
    r = np.hypot(xs - 5.5, ys - 5.5) / 5.5
    a = np.clip(1 - r, 0, 1) ** 1.3 * (0.75 + 0.25 * hash2(xs, ys, 171))
    px = canvas(w, w)
    px[:, :, :3] = 255
    px[:, :, 3] = 255 * a
    return save(px, 'puff')


def main():
    imgs = [forge_scene(), wood_scene(), kitchen_scene(), furnace(), bellows(), anvil(), hammer(), metal_bar(), blade(), tub(),
            wood_grain(), knot(), knife(), pan(), piece(), board(), pot(), burner(), flame(), plate(), scum(), glow(), puff(),
            alch_map(), flask(), drop_bottle(), water_jug(), ladle_rod(), alch_scene(), jewel_scene(), grind_wheel(), cloth()]
    names = sorted(f for f in os.listdir(OUT) if f.endswith('.png'))
    tiles = [Image.open(os.path.join(OUT, n)).convert('RGBA') for n in names]
    W = 640
    x = y = row = 0
    placed = []
    for t in tiles:
        if x + t.width > W:
            x, y, row = 0, y + row + 6, 0
        placed.append((t, x, y))
        x += t.width + 6
        row = max(row, t.height)
    sheet = Image.new('RGBA', (W, y + row), (60, 50, 70, 255))
    for t, px_, py_ in placed:
        sheet.alpha_composite(t, (px_, py_))
    sheet = sheet.resize((sheet.width * 2, sheet.height * 2), Image.NEAREST)
    os.makedirs(os.path.dirname(PREVIEW), exist_ok=True)
    sheet.save(PREVIEW)
    print('書いた:', len(names), '確かめ:', os.path.relpath(PREVIEW))


if __name__ == '__main__':
    main()
