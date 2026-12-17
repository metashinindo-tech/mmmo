#!/usr/bin/env python3
"""騎獣の馬(mount_horse)の形・動き・毛色を一から作る(依頼者の指示 2026-12-15「馬作り直していいよ」。SWEM の素材は使わない)。

python3 tools/gen_mount_horse.py           形・動き・毛色 111 種を書く
python3 tools/gen_mount_horse.py --preview 形と主な毛色の確認の絵だけ(tools/preview/mount_horse_new.png)

体つき(実物の馬): 胴は深く、背は短く平ら、き甲(肩の頂)が少し高い。首は太く長く斜め上へ、頭は長い楔形で鼻面が細る。
脚は細く長い: 前脚の前腕と管(中手)はほぼ縦、後ろ脚は飛節で後ろへ折れる。蹄は丸く大きめ。たてがみは首の上に沿って垂れ、
尾は根元が高く長く垂れる。鞍の高さ(背の頂)は乗り手の位置(MountEntity の passengerAttachments 2.05 ブロック)に合わせて 33px。
毛色: 実物の馬の毛色の名前に合わせ、地の色・たてがみと尾・脚先(長靴下)・顔の白(流星)・ぶち・斑点・粕(白い差し毛)・
連銭(灰の輪の斑)・縞などを、画素の位置(体の部位)から塗る。
骨の約束は gait_lib.Quad(狼・鹿と同じ)。動きの名前は MountEntity が呼ぶ名前(StandIdle・Walk ほか)。
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np

import vanilla_geo
from anim_lib import Pose, S, kp, sample, sm
from gait_lib import Quad, Skel
from model_dsl import Model

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
PREVIEW = os.path.join(ROOT, 'tools/preview')


def rad(d):
    return math.radians(d)


COAT, LEG, FACE, MANE, TAIL, HOOF, NOSE, EYE = range(8)


def horse():
    m = Model()
    body = m.part(m.root, (0, -3.0, 0), name='body')          # 胴の中心は地面から 27px
    chest = m.part(body, (0, 0, 0), name='chest')
    loin = m.part(body, (0, 0, 0), name='loin')
    m.box(chest, COAT, -5.5, -6, -15, 11, 13, 16)              # 胸郭(き甲は 33px)
    m.box(chest, COAT, -4.5, -7, -13, 9, 1, 8)                 # き甲の盛り上がり
    m.box(chest, COAT, -4.5, 3, -17, 9, 6, 3)                  # 胸前
    m.box(loin, COAT, -5.5, -5.5, 1, 11, 12, 14)               # 腰と尻
    m.box(loin, COAT, -5, -6.5, 4, 10, 1, 9)                   # 尻の丸み
    for s, sx in (('l', 1), ('r', -1)):
        sc = m.part(chest, (sx * 3.5, -3.0, -11.0), (rad(-20), 0, 0), name='scapula_f' + s)
        m.box(sc, COAT, -2.25, -1, -2.5, 4.5, 8, 5)
        arm = m.part(sc, (0, 7.0, 0), (rad(40), 0, 0), name='arm_f' + s)
        m.box(arm, COAT, -2, -0.5, -2, 4, 7, 4)
        fa = m.part(arm, (0, 6.5, 0), (rad(-22), 0, 0), name='forearm_f' + s)
        m.box(fa, LEG, -1.75, -0.3, -1.75, 3.5, 9.8, 3.5)
        pa = m.part(fa, (0, 9.6, 0), (rad(2), 0, 0), name='pastern_f' + s)
        m.box(pa, LEG, -1.5, -0.2, -1.5, 3, 6, 3)
        paw = m.part(pa, (0, 5.8, 0), (0, 0, 0), name='paw_f' + s)
        m.box(paw, HOOF, -1.8, -0.2, -2.0, 3.6, 2.2, 3.6)
        th = m.part(loin, (sx * 3.4, -1.0, 10.0), (rad(-14), 0, 0), name='thigh_h' + s)
        m.box(th, COAT, -2.5, -1.5, -3.25, 5, 10, 6.5)
        sh = m.part(th, (0, 9.0, 0), (rad(48), 0, 0), name='shin_h' + s)
        m.box(sh, COAT, -1.9, -0.3, -2, 3.8, 9.6, 4)
        hk = m.part(sh, (0, 9.2, 0), (rad(-38), 0, 0), name='hock_h' + s)
        m.box(hk, LEG, -1.5, -0.3, -1.5, 3, 10, 3)
        paw = m.part(hk, (0, 9.6, 0), (rad(4), 0, 0), name='paw_h' + s)
        m.box(paw, HOOF, -1.8, -0.2, -2.0, 3.6, 2.2, 3.6)
    neck = m.part(chest, (0, -3.5, -14.5), (rad(-56), 0, 0), name='neck')
    m.box(neck, COAT, -2.5, -3, -13, 5, 7, 14)
    m.box(neck, COAT, -2, 3.5, -11, 4, 1.5, 10)                # 喉
    mane = m.part(neck, (0, -3.0, 0), name='mane')
    m.box(mane, MANE, -0.75, -1.5, -13.5, 1.5, 2, 14)
    m.box(mane, MANE, 0.6, -1.5, -13, 1.2, 5, 12)              # 左へ垂れる毛
    head = m.part(neck, (0, 0.5, -12.5), (rad(92), 0, 0), name='head')
    m.box(head, COAT, -2.5, -3, -6, 5, 5.5, 7)                 # 頭(額と頬)
    m.box(head, FACE, -1.75, -2.6, -12, 3.5, 4.2, 6.5)         # 鼻面
    m.box(head, NOSE, -1.9, -1.2, -12.6, 3.8, 3, 1)            # 鼻先
    jaw = m.part(head, (0, 2.0, -6), name='jaw')
    m.box(jaw, FACE, -1.5, 0, -5.5, 3, 1.2, 6)
    m.box(head, MANE, -1.25, -3.6, -6.5, 2.5, 1, 3)            # 前髪
    for sx in (-1, 1):
        ear = m.part(head, (sx * 1.6, -3.0, -0.5), (rad(-10), 0, -sx * rad(12)), name='ear_' + ('l' if sx > 0 else 'r'))
        m.box(ear, COAT, -0.75, -3.2, -0.6, 1.5, 3.4, 1.2)
    tail = m.part(loin, (0, -4.5, 15.0), (rad(-30), 0, 0), name='tail1')
    m.box(tail, TAIL, -1, -1, 0, 2, 2, 4)
    tail2 = m.part(tail, (0, 0, 3.6), (rad(-60), 0, 0), name='tail2')
    m.box(tail2, TAIL, -1.5, -0.5, 0, 3, 3, 8)
    tail3 = m.part(tail2, (0, 0, 7.6), (rad(-8), 0, 0), name='tail3')
    m.box(tail3, TAIL, -1.75, -0.5, 0, 3.5, 3, 8)
    return m, {'body': body, 'neck': neck, 'head': head}


# ------------------------------------------------------------------ 毛色
# 1 つの毛色 = 地の色・たてがみと尾・脚先・顔・模様。模様は画素の位置(モデルの空間。y 下向き・地面 y=24・前が z 負)で決める。
BLACK, WHITE, FLAX = (30, 28, 30), (236, 234, 228), (222, 200, 150)
C = dict


def coats():
    """本作の名前 → 毛色(MountRules.COATS と SPECIAL_COATS の全部)。"""
    t = {}
    def add(name, base, mane=None, legs=None, face=None, socks=0.0, pat=None, **kw):
        t[name] = C(base=base, mane=mane or base, legs=legs, face=face, socks=socks, pat=pat or (), **kw)
    # 基本の 9 色
    add('white', (232, 230, 224), (240, 238, 232), nose=(150, 120, 120))
    add('gray', (168, 168, 166), (110, 110, 112), legs=(120, 120, 122), pat=(('dapple', (196, 196, 194)),))
    add('black', (36, 34, 36), (22, 22, 24))
    add('chestnut', (150, 78, 38), (160, 88, 44), face='star')
    add('bay', (126, 70, 36), BLACK, legs=BLACK)
    add('roan', (150, 108, 88), (70, 46, 36), legs=(80, 52, 40), pat=(('roan', WHITE, 0.4),))
    add('buckskin', (204, 164, 96), BLACK, legs=BLACK)
    add('paint', (128, 72, 40), (120, 70, 40), face='blaze', socks=6, pat=(('tobiano', WHITE),))
    add('palomino', (214, 168, 88), (242, 232, 204), face='stripe')
    # 珍しい毛色(合成で出る)
    add('gray_tobiano', (128, 128, 130), (90, 90, 92), pat=(('tobiano', WHITE),), socks=5)
    add('chestnut_socks', (150, 78, 38), (160, 88, 44), socks=6, face='stripe')
    add('dark_bay', (72, 42, 26), BLACK, legs=BLACK)
    add('mist', (196, 196, 206), (150, 150, 162), pat=(('roan', (236, 236, 244), 0.5),))
    add('blanket_spots', (126, 70, 36), BLACK, legs=BLACK, pat=(('blanket', WHITE, (60, 36, 24)),))
    add('golden', (222, 172, 64), (236, 206, 128), pat=(('sheen', (255, 226, 140)),))
    add('leopard', (232, 228, 218), (90, 80, 76), pat=(('spots', (54, 44, 40), 0.42),))
    add('galaxy', (28, 28, 64), (70, 40, 110), legs=(20, 20, 46), pat=(('nebula', (110, 60, 150)), ('stars', (250, 250, 255), 0.05)))
    add('opal', (230, 228, 236), (210, 220, 240), pat=(('rainbow', None),))
    add('abyss', (20, 24, 40), (10, 40, 60), pat=(('marble', (20, 70, 90)),))
    add('slate', (72, 76, 82), (40, 42, 46))
    add('angel', (248, 248, 248), (252, 252, 252), nose=(170, 140, 140))
    add('chestnut_overo', (150, 78, 38), (160, 88, 44), face='bald', pat=(('overo', WHITE),))
    add('antique', (176, 140, 82), (90, 66, 40), legs=(96, 70, 44), pat=(('sooty', (120, 90, 54)),))
    add('tricolor', WHITE, (60, 40, 30), face='blaze', pat=(('tobiano3', (150, 78, 38), (36, 34, 36)),))
    add('snow', (238, 242, 248), (226, 234, 246), pat=(('grad', (206, 220, 240), 'low'),))
    add('star_dapple', (140, 140, 146), (90, 90, 96), pat=(('dapple', (230, 230, 236)), ('stars', (252, 252, 255), 0.02)))
    add('avalanche', WHITE, (200, 204, 212), pat=(('grad', (120, 124, 134), 'low'),))
    add('bandit', (150, 78, 38), (160, 88, 44), socks=12, face='bald')
    add('speckled_brown', (110, 70, 44), (70, 44, 30), pat=(('flecks', WHITE, 0.08),))
    add('blue_roan', (60, 62, 74), BLACK, legs=BLACK, pat=(('roan', (200, 206, 220), 0.45),))
    add('piebald', BLACK, BLACK, face='blaze', pat=(('tobiano', WHITE),))
    add('dark_cocoa', (82, 50, 34), (50, 32, 22))
    add('dark_zorse', (84, 60, 44), BLACK, legs=BLACK, pat=(('stripes', (34, 26, 22), 0.5),))
    add('carnelian', (150, 42, 32), (110, 24, 20), pat=(('sheen', (220, 90, 70)),))
    add('sand', (210, 186, 140), (186, 160, 116))
    add('dun_paint', (204, 164, 96), BLACK, pat=(('tobiano', WHITE), ('dorsal', (90, 60, 34))))
    add('cream', (236, 222, 186), (244, 234, 210), nose=(170, 130, 120))
    add('calico', WHITE, (150, 78, 38), pat=(('overo3', (150, 78, 38), (40, 36, 36)),))
    add('dahlia', (204, 140, 104), (226, 190, 160), pat=(('tobiano', (246, 236, 230)),))
    add('ash', (132, 124, 116), (50, 46, 44), legs=(60, 56, 52), face='mask_dark', pat=(('dorsal', (60, 56, 52)),))
    add('chocolate', (100, 56, 34), FLAX)
    add('domino', BLACK, WHITE, pat=(('overo', WHITE),))
    add('dust', (210, 186, 140), (160, 130, 96), pat=(('spots', (150, 120, 84), 0.35),))
    add('hunter', (150, 150, 150), (80, 80, 82), pat=(('spots', (92, 92, 96), 0.35),))
    add('red_mane', (150, 78, 38), WHITE)
    add('striped_chestnut', (150, 78, 38), (90, 44, 26), pat=(('stripes', (80, 38, 22), 0.45),))
    add('striped_tan', (184, 112, 66), (110, 60, 34), pat=(('stripes', (100, 54, 30), 0.45),))
    add('charcoal', (54, 52, 52), (30, 30, 30))
    add('brown_paint', (110, 66, 40), (100, 60, 36), socks=5, pat=(('tobiano', WHITE),))
    add('soot_bay', (126, 70, 36), BLACK, legs=BLACK, pat=(('sooty', (60, 34, 22)),))
    add('pale_moon', (232, 206, 150), (248, 242, 226))
    add('iron', (110, 112, 118), (60, 62, 66), pat=(('dapple', (136, 138, 144)),))
    add('bay_gray', (126, 70, 36), (60, 50, 48), legs=BLACK, pat=(('roan', (190, 190, 190), 0.55),))
    add('honey', (210, 150, 62), (176, 116, 44))
    add('sun_dun', (176, 104, 44), BLACK, legs=BLACK, pat=(('sheen', (230, 160, 80)),))
    add('ivory', (236, 228, 206), (244, 238, 222))
    add('storm', WHITE, (150, 154, 164), pat=(('marble', (150, 154, 166)),))
    add('gold_mane', WHITE, (236, 196, 90))
    add('flame_paint', (176, 70, 34), (190, 80, 30), face='blaze', pat=(('flame', WHITE),))
    add('night_paint', (30, 30, 38), (20, 20, 26), pat=(('tobiano', (220, 222, 232)),))
    add('smoke', (120, 118, 122), (60, 58, 62), pat=(('grad', (70, 68, 72), 'front'),))
    add('copper', (178, 96, 50), (150, 70, 36), pat=(('sheen', (240, 150, 90)),))
    add('cream_dun', (226, 200, 150), (150, 112, 70), legs=(160, 120, 80), pat=(('dorsal', (150, 112, 70)),))
    add('stardust_black', (30, 30, 34), (20, 20, 24), pat=(('stars', (236, 236, 255), 0.04),))
    add('rust_paint', (160, 82, 44), (150, 76, 40), pat=(('overo', WHITE),))
    add('deep_bay', (60, 34, 22), BLACK, legs=BLACK)
    add('moon_shadow', (206, 208, 214), (60, 62, 70), legs=(70, 72, 80), face='mask_dark')
    add('red_chestnut', (160, 62, 32), (150, 56, 30))
    add('maple', (160, 72, 44), (110, 46, 30), legs=(110, 50, 32), pat=(('roan', (230, 210, 200), 0.4),))
    add('blush_paint', (220, 170, 150), (210, 160, 140), pat=(('tobiano', (250, 244, 240)),))
    add('masque', (70, 50, 40), (40, 30, 26), face='mask_white')
    add('striped_legs', (126, 70, 36), BLACK, pat=(('legstripes', (40, 30, 24)),))
    add('cinnamon', (170, 100, 60), (150, 84, 50))
    add('walnut', (110, 72, 44), (80, 50, 30))
    add('gold_palomino', (226, 176, 70), (250, 244, 226), face='star')
    add('ink', (40, 40, 44), (20, 20, 22), pat=(('grad', (150, 150, 156), 'low'),))
    add('pearl', (232, 228, 222), (240, 238, 234), pat=(('rainbow', 0.25),))
    add('black_legs', WHITE, BLACK, legs=BLACK)
    add('haze_paint', (176, 176, 184), (140, 140, 150), pat=(('tobiano', (246, 246, 248)),))
    add('bright_chestnut', (190, 100, 50), (200, 112, 60))
    add('chestnut_flecks', (150, 78, 38), (160, 88, 44), pat=(('flecks', WHITE, 0.07),))
    add('ghost_dapple', (206, 208, 214), (176, 178, 186), pat=(('dapple', (240, 242, 246)),))
    add('red_bay', (152, 70, 30), BLACK, legs=BLACK)
    add('starry_night', (24, 30, 64), (14, 18, 40), pat=(('stars', (255, 250, 220), 0.06),))
    add('yellow_bay', (190, 130, 60), BLACK, legs=BLACK)
    add('blossom_paint', (214, 168, 140), (240, 200, 200), pat=(('tobiano', (252, 236, 240)),))
    add('ripple', (150, 152, 156), (100, 100, 104), pat=(('ripple', (200, 202, 206)),))
    add('whirl', (140, 142, 148), (90, 90, 96), pat=(('marble', (200, 204, 210)),))
    add('snow_flecks', (150, 78, 38), (160, 88, 44), pat=(('hipflecks', WHITE),))
    add('auburn', (140, 60, 36), (120, 50, 30))
    add('ink_flow', (176, 176, 180), (40, 40, 44), pat=(('marble', (40, 40, 46)),))
    add('lilac', (170, 152, 182), (130, 110, 150))
    add('brindle', (126, 82, 50), (60, 40, 30), pat=(('brindle', (60, 38, 26)),))
    add('thunder_roan', (70, 66, 70), (30, 30, 32), legs=(40, 38, 40), pat=(('roan', (190, 196, 210), 0.5),))
    add('spotted_chestnut', (150, 78, 38), (110, 54, 26), pat=(('spots', (90, 44, 22), 0.4),))
    add('zebra_paint', WHITE, BLACK, pat=(('stripes', (40, 36, 36), 0.55), ('tobiano', WHITE)))
    add('blaze_chestnut', (150, 78, 38), (160, 88, 44), face='blaze', socks=4)
    add('sorrel', (176, 92, 46), (196, 116, 60), face='stripe')
    add('nightmare', (24, 20, 22), (110, 20, 20), legs=(16, 14, 16))
    add('dusk_gray', (92, 92, 104), (50, 50, 60), pat=(('grad', (130, 130, 144), 'low'),))
    add('fawn', (190, 140, 96), (120, 80, 54), legs=(110, 72, 48))
    add('doe', (176, 120, 76), (110, 70, 44), pat=(('fawnspots', (236, 222, 200)),))
    add('umber', (54, 36, 26), (30, 22, 18))
    add('tan_paint', (210, 180, 130), (190, 160, 110), pat=(('overo', WHITE),))
    add('frost', (176, 196, 214), (220, 232, 244), pat=(('flecks', (244, 250, 255), 0.12),))
    add('flaxen', (150, 78, 38), FLAX)
    add('rose_bay', (156, 84, 70), BLACK, legs=BLACK, pat=(('sheen', (210, 130, 120)),))
    add('bronze', (140, 100, 60), (90, 60, 36), pat=(('sheen', (210, 170, 110)),))
    add('midnight_bay', (44, 30, 26), BLACK, legs=BLACK)
    add('ember_bay', (126, 60, 30), BLACK, legs=BLACK, pat=(('ember', (240, 120, 40)),))
    add('earth', (120, 96, 70), (80, 64, 46))
    return t


def _vn(p, s):
    """3 次の値ノイズ(0..1)。p: 浮動小数の位置。"""
    i = np.floor(p).astype(int); f = p - i
    u = f * f * (3 - 2 * f)
    acc = 0.0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (u[0] if dx else 1 - u[0]) * (u[1] if dy else 1 - u[1]) * (u[2] if dz else 1 - u[2])
                acc += w * vanilla_geo._hash(int(i[0] + dx), int(i[1] + dy), int(i[2] + dz), s)
    return acc


def _cell(p, s, size):
    """格子の中の点までの距離(格子の大きさ size)。斑点・連銭に使う。"""
    q = p / size
    i = np.floor(q).astype(int)
    best = 9.0
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            for dz in (-1, 0, 1):
                c = i + np.array([dx, dy, dz])
                j = np.array([vanilla_geo._hash(int(c[0]), int(c[1]), int(c[2]), s + k) for k in range(3)])
                best = min(best, float(np.linalg.norm(q - (c + j))))
    return best


def _mix(a, b, t):
    return tuple(x + (y - x) * t for x, y in zip(a, b))


def coat_color(cfg, region, ip):
    """画素の地の色(0..255)。region: body / leg / face / mane / tail。ip: 画素の位置(整数のモデルの空間)。"""
    x, y, z = float(ip[0]), float(ip[1]), float(ip[2])
    h = 24.0 - y                      # 地面からの高さ
    if region in ('mane', 'tail'):
        return cfg['mane']
    col = cfg['base']
    if region == 'leg' and cfg['legs']:
        col = cfg['legs']
    for pat in cfg['pat']:
        kind = pat[0]
        if kind == 'tobiano' and region in ('body', 'leg'):
            n = _vn(np.array([x, y, z]) * 0.11 + 3.1, 41)
            if n + (0.25 if h < 22 else 0.0) - (0.2 if z < -18 else 0.0) > 0.62: col = pat[1]
        elif kind == 'tobiano3' and region in ('body', 'leg'):
            n = _vn(np.array([x, y, z]) * 0.12 + 1.7, 43)
            col = pat[1] if n < 0.38 else pat[2] if n > 0.66 else cfg['base']
        elif kind == 'overo' and region == 'body':
            n = _vn(np.array([x, y, z]) * 0.16 + 5.3, 47)
            if n + (0.35 if 20 < h < 27 else 0.0) > 0.78: col = pat[1]
        elif kind == 'overo3' and region in ('body', 'leg'):
            n = _vn(np.array([x, y, z]) * 0.14 + 2.2, 53)
            col = pat[1] if n < 0.33 else pat[2] if n > 0.7 else cfg['base']
        elif kind == 'flame' and region == 'body':
            n = _vn(np.array([x * 0.3, y * 0.08, z * 0.25]) + 4.0, 59)
            if n + 0.02 * (h - 20) < 0.55: col = pat[1]
        elif kind == 'spots' and region in ('body', 'leg'):
            if _cell(np.array([x, y, z]), 61, 3.6) < pat[2]: col = pat[1]
        elif kind == 'fawnspots' and region == 'body' and h > 28:
            if _cell(np.array([x, y, z]), 67, 3.5) < 0.3: col = pat[1]
        elif kind == 'blanket' and region == 'body':
            if z > 2 and h > 26 - 0.12 * (z - 2):
                col = pat[2] if _cell(np.array([x, y, z]), 71, 3.5) < 0.35 else pat[1]
        elif kind == 'dapple' and region == 'body':
            d = _cell(np.array([x, y, z]), 73, 3.2)
            if d < 0.38: col = _mix(col, pat[1], 0.85)
        elif kind == 'roan' and region == 'body' and h < 31 and z > -16:
            if vanilla_geo._hash(int(x), int(y), int(z), 79) < pat[2]: col = pat[1]
        elif kind == 'flecks' and region in ('body', 'leg'):
            if vanilla_geo._hash(int(x), int(y), int(z), 83) < pat[2]: col = pat[1]
        elif kind == 'hipflecks' and region == 'body' and z > 2:
            if vanilla_geo._hash(int(x), int(y), int(z), 89) < 0.03 + 0.012 * z: col = pat[1]
        elif kind == 'stars' and region in ('body', 'leg', 'face'):
            if vanilla_geo._hash(int(x), int(y), int(z), 97) < pat[2]: col = pat[1]
        elif kind == 'nebula' and region in ('body', 'leg'):
            n = _vn(np.array([x, y, z]) * 0.13 + 7.7, 101)
            col = _mix(col, pat[1], max(0.0, n - 0.45) * 1.8)
        elif kind == 'rainbow' and region in ('body', 'leg', 'face'):
            hue = (_vn(np.array([x, y, z]) * 0.07, 103) * 2.0) % 1.0
            r, g, b = [0.5 + 0.5 * math.cos(2 * math.pi * (hue + o)) for o in (0.0, 0.33, 0.67)]
            k = pat[1] if pat[1] is not None else 0.35
            col = _mix(col, (r * 255, g * 255, b * 255), k)
        elif kind == 'marble' and region in ('body', 'leg'):
            n = _vn(np.array([x, y, z]) * 0.09 + 9.1, 107)
            band = abs(math.sin(6.0 * n + 0.15 * x))
            if band < 0.3: col = _mix(col, pat[1], 0.8)
        elif kind == 'stripes' and region in ('body', 'leg'):
            w = math.sin(0.55 * (y + 6 * _vn(np.array([x, y, z]) * 0.1, 109)) + 0.3 * z)
            if w > 1 - pat[2] and not (region == 'body' and h > 31): col = pat[1]
        elif kind == 'legstripes' and region == 'leg':
            if math.sin(1.2 * y) > 0.2: col = pat[1]
        elif kind == 'brindle' and region == 'body':
            w = math.sin(0.9 * y + 2.5 * _vn(np.array([x, y, z]) * 0.15, 113) + 0.2 * z)
            if w > 0.6: col = pat[1]
        elif kind == 'ripple' and region == 'body':
            if math.sin(0.8 * (z + 3 * _vn(np.array([x, y, z]) * 0.12, 127))) > 0.75: col = _mix(col, pat[1], 0.8)
        elif kind == 'sooty' and region == 'body':
            col = _mix(col, pat[1], max(0.0, min(1.0, (h - 27) / 6)))
        elif kind == 'grad' and region in ('body', 'leg', 'face'):
            k = max(0.0, min(1.0, (28 - h) / 14)) if pat[2] == 'low' else max(0.0, min(1.0, (-z - 4) / 26))
            col = _mix(col, pat[1], k)
        elif kind == 'dorsal' and region == 'body':
            if abs(x) < 1.0 and h > 31: col = pat[1]
        elif kind == 'sheen' and region == 'body':
            col = _mix(col, pat[1], max(0.0, _vn(np.array([x, y, z]) * 0.2, 131) - 0.55) * 1.4)
        elif kind == 'ember' and region == 'body':
            col = _mix(col, pat[1], max(0.0, _vn(np.array([x, y, z]) * 0.25, 137) - 0.62) * 1.6)
    # 脚先の白(長靴下): 地面から socks の高さまで
    if region == 'leg' and cfg['socks'] and h < cfg['socks']:
        col = WHITE
    if region == 'face':
        f = cfg['face']
        if f in ('stripe', 'blaze', 'bald') and (abs(x) < {'stripe': 0.8, 'blaze': 1.4, 'bald': 3}[f]):
            col = WHITE
        elif f == 'mask_white':
            col = WHITE
        elif f == 'mask_dark':
            col = _mix(col, BLACK, 0.7)
        elif not f and cfg['legs'] == BLACK and cfg['base'] != WHITE:
            col = _mix(col, cfg['base'], 1.0)
    return col


_REGION = {'coat': 'body', 'coat_leg': 'leg', 'coat_face': 'face', 'coat_mane': 'mane', 'coat_tail': 'tail'}
_orig_shade = vanilla_geo._shade
_COAT = {}


def _shade(kind, base, ip, s):
    if kind in _REGION:
        cfg = _COAT['cfg']
        col = coat_color(cfg, _REGION[kind], ip)
        if _REGION[kind] == 'face' and cfg['face'] in ('star',) and kind == 'coat_face':
            pass
        return _orig_shade('fur', col, ip, s)
    return _orig_shade(kind, base, ip, s)


vanilla_geo._shade = _shade


def mats_for(cfg):
    nose = cfg.get('nose', (40, 36, 36))
    return {COAT: ('coat', (0, 0, 0)), LEG: ('coat_leg', (0, 0, 0)), FACE: ('coat_face', (0, 0, 0)), MANE: ('coat_mane', (0, 0, 0)),
            TAIL: ('coat_tail', (0, 0, 0)), HOOF: ('bone', (60, 52, 46) if not cfg['socks'] else (150, 140, 120)), NOSE: ('skin', nose),
            EYE: ('flat', (20, 16, 14))}


def decals(parts, cfg):
    head = parts['head']
    out = [(EYE, head, sx * 2.5 - (0.5 if sx > 0 else 0), -1.6, -4.2, 0.5, 1.2, 1.4) for sx in (-1, 1)]   # 目
    if cfg['face'] == 'star':
        out.append((None, head, -0.8, -3.1, -5.6, 1.6, 0.5, 1.6))
    return [d for d in out if d[0] is not None]


def write_model(names, tmp):
    m, parts = horse()
    tex_dir = os.path.join(ASSETS, 'textures/entity/mount')
    os.makedirs(tex_dir, exist_ok=True)
    table = coats()
    for i, n in enumerate(names):
        cfg = table[n]
        _COAT['cfg'] = cfg
        dc = decals(parts, cfg)
        if cfg['face'] == 'star':
            dc.append((COAT + 100, parts['head'], -0.8, -3.1, -5.6, 1.6, 0.5, 1.6))
        mats = mats_for(cfg)
        mats[COAT + 100] = ('flat', WHITE)
        geo = os.path.join(ASSETS, 'geo/entity/mount_horse.geo.json') if i == 0 else os.path.join(tmp, 'g.json')
        vanilla_geo.export(m, 'mount_horse', mats, geo, os.path.join(tex_dir, 'coat_%s.png' % n), os.path.join(tmp, 'glow.png'),
                           decals=dc, seed=7, hurt_y=14.0, bounds=(4, 4))
    return m


if __name__ == '__main__' and '--fk' in sys.argv:
    m, _ = horse()
    sk = Skel(m)
    P, A = sk.fk()
    for k in ('paw_fl', 'paw_hl', 'body', 'head', 'tail3'):
        print(k, [round(float(v), 2) for v in P[k]])


def preview(names, out, pose=None):
    import geoshot
    from PIL import Image
    tmp = os.path.join(PREVIEW, '_horse_tmp')
    os.makedirs(tmp, exist_ok=True)
    m, parts = horse()
    shots = []
    for n in names:
        cfg = coats()[n]
        _COAT['cfg'] = cfg
        mats = mats_for(cfg)
        mats[COAT + 100] = ('flat', WHITE)
        dc = decals(parts, cfg)
        if cfg['face'] == 'star':
            dc.append((COAT + 100, parts['head'], -0.8, -3.1, -5.6, 1.6, 0.5, 1.6))
        g, t = os.path.join(tmp, 'g.json'), os.path.join(tmp, n + '.png')
        vanilla_geo.export(m, 'mount_horse', mats, g, t, os.path.join(tmp, 'gl.png'), decals=dc, seed=7, hurt_y=14.0, bounds=(4, 4))
        o = os.path.join(tmp, 'shot_' + n + '.png')
        geoshot.shot(g, t, o, 215, 14, 300, pose=pose)
        shots.append(o)
        if n == names[0]:
            o2 = os.path.join(tmp, 'side_' + n + '.png'); geoshot.shot(g, t, o2, 270, 4, 300, pose=pose); shots.insert(0, o2)
    ims = [Image.open(p) for p in shots]
    W = sum(i.width for i in ims)
    sheet = Image.new('RGB', (W, ims[0].height))
    x = 0
    for i in ims:
        sheet.paste(i, (x, 0)); x += i.width
    sheet.save(out)
    return out


if __name__ == '__main__' and '--preview' in sys.argv:
    print(preview(['bay', 'paint', 'leopard', 'galaxy', 'gray', 'palomino'], os.path.join(PREVIEW, 'mount_horse_new.png')))


# ------------------------------------------------------------------ 動き(MountEntity が呼ぶ名前)
# 速さの境目(MountEntity): 常歩 0.4〜2.4、速歩 2.4〜4、駈歩 4〜5.6、襲歩 5.6〜 ブロック/秒。周期と歩幅は中ほどの速さに合わせる。
def anims():
    m, _ = horse()
    q = Quad(Skel(m), scap_follow=0.3, fore_follow=0.5, hind_follow=0.5)

    def head(pose, low=0.0, ears=0.0, look=0.0, jaw=0.0):
        tilt = pose.get('body', {}).get('rotation', (0, 0, 0))[0]
        pose.r('neck', x=low * 0.6 - 0.8 * tilt, y=look * 0.5).r('head', x=low * 0.4, y=look * 0.5).r('jaw', x=jaw)
        pose.r('ear_l', x=ears).r('ear_r', x=ears)
        return pose

    def tail(pose, lift=0.0, swish=0.0):
        return pose.r('tail1', x=lift * 0.6, y=swish * 0.5).r('tail2', x=lift * 0.4, y=swish).r('tail3', y=swish * 0.6)

    def idle(t):
        br = S(t, 3.6)
        pose = q.trunk(Pose(), dy_f=0.15 * br, dy_h=0.06 * br)
        q.place(pose)
        look = kp(t % 7.2, [(0, 0.0), (1.2, 0.0), (1.6, 18.0), (2.8, 18.0), (3.2, 0.0), (5.4, 0.0), (5.8, -14.0), (6.6, -14.0), (7.0, 0.0), (7.2, 0.0)])
        head(pose, low=6 + 2 * br, look=look)
        flick = kp(t % 2.4, [(0, 0.0), (1.8, 0.0), (1.9, 16.0), (2.05, 0.0), (2.4, 0.0)])
        pose.r('ear_r', z=flick).r('ear_l', z=-flick * 0.5)
        sw = kp(t % 3.6, [(0, 0.0), (2.6, 0.0), (2.8, 1.0), (3.1, -1.0), (3.3, 0.0), (3.6, 0.0)])
        return tail(pose, swish=18 * sw)

    WL, WS, WD = 1.0, 25.0, 0.62          # 常歩 1.56 ブロック/秒(4 拍: 左後 → 左前 → 右後 → 右前)
    walk = q.gait(WL, WS, WD, {'hl': 0.0, 'fl': 0.25, 'hr': 0.5, 'fr': 0.75},
                  lambda p: dict(dy_h=0.35 * math.cos(4 * math.pi * (p - WD / 2)), dy_f=0.35 * math.cos(4 * math.pi * (p - 0.25 - WD / 2)), dy=-0.4),
                  lift=(3.2, 2.6), flexf=70, flexh=50, curl=30,
                  extra=lambda pose, p: tail(head(pose, low=8 + 5 * math.cos(4 * math.pi * (p - 0.6))), swish=5 * math.sin(2 * math.pi * p)))
    TL, TS, TD = 0.6, 31.0, 0.45          # 速歩 3.2 ブロック/秒(対角の脚が同時)
    trot = q.gait(TL, TS, TD, {'hl': 0.0, 'fr': 0.0, 'hr': 0.5, 'fl': 0.5},
                  lambda p: dict(dy_f=-0.7 * math.cos(4 * math.pi * (p - TD / 2)), dy_h=-0.7 * math.cos(4 * math.pi * (p - TD / 2)), dy=-1.0),
                  lift=(4.2, 3.4), flexf=85, flexh=60, curl=35,
                  extra=lambda pose, p: tail(head(pose, low=2, ears=-6), lift=18, swish=4 * math.sin(4 * math.pi * p)))
    CL, CS, CD = 0.55, 42.0, 0.36         # 駈歩 4.8 ブロック/秒(3 拍: 右後 → 左後と右前 → 左前)
    canter = q.gait(CL, CS, CD, {'hr': 0.0, 'hl': 0.28, 'fr': 0.3, 'fl': 0.56},
                    lambda p: dict(dy_f=-1.0 * math.cos(2 * math.pi * (p - 0.43 - CD / 2)), dy_h=-1.0 * math.cos(2 * math.pi * (p - 0.14 - CD / 2)), dy=-1.2),
                    lift=(4.6, 3.8), flexf=95, flexh=65, curl=40,
                    extra=lambda pose, p: tail(head(pose, low=6 + 10 * math.cos(2 * math.pi * (p - 0.2)), ears=-10), lift=28))
    GL, GS, GD = 0.45, 54.0, 0.24         # 襲歩 7.5 ブロック/秒(交叉: 右後 → 左後 → 右前 → 左前)
    gallop = q.gait(GL, GS, GD, {'hr': 0.0, 'hl': 0.12, 'fr': 0.5, 'fl': 0.62},
                    lambda p: dict(dy_f=-1.3 * math.cos(2 * math.pi * (p - 0.56 - GD / 2)), dy_h=-1.3 * math.cos(2 * math.pi * (p - 0.06 - GD / 2)),
                                   flex=5 * math.cos(2 * math.pi * (p - 0.5)), dy=-1.6),
                    lift=(5.0, 4.4), shift=(1.0, 2.0), flexf=105, flexh=70, curl=45,
                    extra=lambda pose, p: tail(head(pose, low=18 + 10 * math.cos(2 * math.pi * (p - 0.3)), ears=-22), lift=40))

    def back(t):
        return walk((WL * 1.2 - t * 1.0) % WL)
    swim_g = q.gait(1.0, 20.0, 0.5, {'hl': 0.0, 'fr': 0.0, 'hr': 0.5, 'fl': 0.5}, lambda p: dict(dy=-2.0, pitch=-8),
                    lift=(5.0, 4.0), flexf=90, flexh=60, curl=40)

    def swim(t):
        pose = swim_g(t)
        return tail(head(pose, low=-14, ears=-8), lift=10, swish=6 * S(t, 1.0))

    def jump(level):
        def fn(t):
            k = 0.4 + 0.15 * level
            pose = q.trunk(Pose(), dy_f=3.0 * k, dy_h=-1.0 * k, dy=1.0)
            P0 = q.contact0
            contacts = {'fl': (P0['fl'][0] - 2 * k, P0['fl'][1] + 9 * k), 'fr': (P0['fr'][0] - 1.5 * k, P0['fr'][1] + 8.5 * k),
                        'hl': (P0['hl'][0] - 5 * k, P0['hl'][1] + 2 * k), 'hr': (P0['hr'][0] - 4.5 * k, P0['hr'][1] + 2 * k)}
            q.place(pose, contacts, {'fl': 0.4, 'fr': 0.4, 'hl': 0.8, 'hr': 0.8}, flexf=120, flexh=30, curl=50)
            return tail(head(pose, low=-6 * k + 2 * S(t, 0.5), ears=-20), lift=30 * k)
        return fn
    out = {'StandIdle': sample(7.2, idle), 'Walk': sample(WL, walk), 'WalkingBackwards': sample(WL, back), 'Trot': sample(TL, trot),
           'Canter': sample(CL, canter), 'Gallop': sample(GL, gallop), 'Swim': sample(1.0, swim)}
    for lv in range(1, 6):
        out['JumpLvl%d' % lv] = sample(0.5, jump(lv))
    return out, {'walk': walk, 'trot': trot, 'canter': canter, 'gallop': gallop}


def write_anims(a):
    import slim_anim
    data = slim_anim.slim({'format_version': '1.8.0', 'animations': a})[0]
    path = os.path.join(ASSETS, 'animations/entity/mount_horse.animation.json')
    json.dump(data, open(path, 'w'), separators=(',', ':'))
    return path


def main():
    tmp = os.path.join(PREVIEW, '_horse_tmp')
    os.makedirs(tmp, exist_ok=True)
    write_model(list(coats()), tmp)
    a, gaits = anims()
    print(write_anims(a), len(a))
    for k, f in gaits.items():
        print(k, '届かない長さの最大', round(getattr(f, 'miss', 0.0), 2))


if __name__ == '__main__' and len(sys.argv) == 1:
    main()
