#!/usr/bin/env python3
"""リーフェの町と村の建物の型(stamp)を書く(P4 リーフェ。依頼者の参考画像 docs/ref/leafe/IMG_<番号>.jpg を写す)。
出力: src/main/resources/mmmo_stamps/<名前>.stamp、プレビュー tools/preview/stamp_<名前>_<向き>.png。
型は「正面が北(z = 0)」で組む。置き方と向きは Java の各 Layout(world/MilfenLayout など)。
使い方: python3 tools/gen_builds.py [名前 ...](名前なし = 全部)
"""
import math
import sys

import random

from voxel_lib import AIR, S, Stamp, axis, capsule, ellipsoid, render, slab, stairs, tri

# ---- 材(ミルフェンの城: 参考 0786・0787・0788。蜂蜜色の木と砂岩の壁、青緑の屋根、金の帯、紫の窓)
OAK = S('oak_planks')
S_OAK = axis('stripped_oak_log', 'y')
S_OAK_X = axis('stripped_oak_log', 'x')
S_OAK_Z = axis('stripped_oak_log', 'z')
SPRUCE = S('spruce_planks')
DARK = S('dark_oak_planks')
BIRCH = S('birch_planks')
SAND = S('smooth_sandstone')
CUT = S('cut_sandstone')
GOLD = S('raw_gold_block')
HONEY = S('honeycomb_block')
SHINE = S('gold_block')
TEAL = S('warped_planks')
TEAL2 = S('dark_prismarine')
TEAL3 = S('waxed_oxidized_cut_copper')
PURPLE = S('purple_stained_glass')
AMETHYST = S('amethyst_block')
STONE = S('stone_bricks')
LANTERN = S('lantern', hanging='false', waterlogged='false')
ROD = S('lightning_rod', facing='up', powered='false', waterlogged='false')
FENCE_D = S('dark_oak_fence')
OAK_FENCE = S('oak_fence')


def teal_at(x, y, z):
    """屋根の青緑のまだら(参考の市松の濃淡)。"""
    h = (x * 73856093 ^ y * 19349663 ^ z * 83492791) & 0xffff
    return TEAL2 if h % 5 == 0 else TEAL


def teal_stair(f, half='bottom'):
    return stairs('warped_stairs', f, half)


# ---- 部品

def ring(st, cx, cz, y, r, s):
    st.disc(cx, cz, y, r, s, hollow=True, ring=1.0)


def tower(st, cx, cz, y0, top, r, cap='cone', cap_h=None, windows=True):
    """丸い塔: 胴(蜂蜜色の板と剥いだ樫の柱)、6 段ごとに金の帯、上に張り出しの回廊と青緑の円錐か玉ねぎの屋根、先に金の針。"""
    for y in range(y0, top + 1):
        st.disc(cx, cz, y, r, OAK if (y - y0) % 6 else GOLD, hollow=True, ring=1.2)
        st.disc(cx, cz, y, r - 1.2, AIR)
    # 柱(8 方向)と窓
    for k in range(8):
        a = k * math.pi / 4
        px, pz = cx + (r - 0.5) * math.cos(a), cz + (r - 0.5) * math.sin(a)
        for y in range(y0, top + 1):
            if (y - y0) % 6:
                st.set(math.floor(px), y, math.floor(pz), S_OAK)
        if windows and k % 2 == 1:
            wx, wz = cx + (r - 0.3) * math.cos(a), cz + (r - 0.3) * math.sin(a)
            for base in range(y0 + 2, top - 3, 6):
                st.set(math.floor(wx), base, math.floor(wz), DARK)
                st.set(math.floor(wx), base + 1, math.floor(wz), PURPLE if (base // 6) % 2 else DARK)
                st.set(math.floor(wx), base + 2, math.floor(wz), DARK)
    # 帯の張り出し(金の段)
    for y in range(y0 + 6, top, 6):
        ring(st, cx, cz, y, r + 1, GOLD)
    # 高い塔は途中にも回廊の段(参考 0788: 細い塔に輪の回廊が何段も重なる)
    if top - y0 >= 40:
        for y in range(y0 + 24, top - 8, 12):
            st.disc(cx, cz, y, r + 1.4, SAND, hollow=True, ring=1.4)
            ring(st, cx, cz, y + 1, r + 1.4, OAK_FENCE)
            ring(st, cx, cz, y - 1, r + 1.2, stairs('smooth_sandstone_stairs', 'north', 'top'))
    # 上の回廊: 張り出しの床・柵・柱
    gy = top + 1
    st.disc(cx, cz, gy, r + 1.6, SAND)
    ring(st, cx, cz, gy + 1, r + 1.6, OAK_FENCE)
    for k in range(6):
        a = k * math.pi / 3 + 0.3
        for y in range(gy + 1, gy + 4):
            st.set(math.floor(cx + (r + 1.0) * math.cos(a)), y, math.floor(cz + (r + 1.0) * math.sin(a)), S_OAK)
    st.disc(cx, cz, gy + 4, r + 1.8, GOLD)
    roof(st, cx, cz, gy + 5, r + 1.8, cap, cap_h)


def roof(st, cx, cz, y0, r, cap='cone', cap_h=None):
    h = cap_h or int(r * (3.2 if cap == 'cone' else 2.6) + 3)
    if cap == 'tier':
        # 2 段の屋根(参考 0788 の大塔): 下に玉ねぎ、上に細い胴と円錐
        lo = int(h * 0.55)
        roof_body(st, cx, cz, y0, r, lo, 'onion')
        y1 = y0 + lo
        rr = max(1.2, r * 0.55)
        for y in range(y1, y1 + 4):
            st.disc(cx, cz, y, rr, OAK if y < y1 + 3 else GOLD)
        for k in range(4):
            a = k * math.pi / 2
            st.set(math.floor(cx + rr * math.cos(a)), y1 + 1, math.floor(cz + rr * math.sin(a)), PURPLE)
        st.disc(cx, cz, y1 + 3, rr + 1, GOLD)
        roof(st, cx, cz, y1 + 4, rr + 0.6, 'cone', int(rr * 3.4 + 3))
        return
    roof_body(st, cx, cz, y0, r, h, cap)
    ty = y0 + h
    st.set(math.floor(cx), ty, math.floor(cz), SHINE)
    st.set(math.floor(cx), ty + 1, math.floor(cz), OAK_FENCE)
    st.set(math.floor(cx), ty + 2, math.floor(cz), GOLD)
    st.set(math.floor(cx), ty + 3, math.floor(cz), ROD)


def roof_body(st, cx, cz, y0, r, h, cap):
    if cap == 'onion':
        # 膨らんでからすぼまる
        for i in range(h):
            t = i / max(1, h - 1)
            rr = r * (1.0 + 0.35 * math.sin(min(1.0, t * 2.2) * math.pi)) * (1 - t) ** 0.8
            st.disc(cx, cz, y0 + i, max(rr, 0.45), GOLD if i % 4 == 3 else teal_at(int(cx), y0 + i, int(cz)))
    else:
        for i in range(h):
            t = i / max(1, h - 1)
            rr = r * (1 - t) ** 1.15
            st.disc(cx, cz, y0 + i, max(rr, 0.45), GOLD if (i % 4 == 3 and rr > 1.2) else teal_at(int(cx), y0 + i, int(cz)))


def walls(st, x0, z0, x1, z1, y0, y1, floor=7, arcade_top=False):
    """四角い壁: 蜂蜜色の板、角と 4 ごとに剥いだ樫の柱、階ごとに金の帯、窓はアーチの暗い窪みと紫の硝子。"""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                edge = x in (x0, x1) or z in (z0, z1)
                if not edge:
                    st.set(x, y, z, AIR)
                    continue
                lvl = (y - y0) % floor
                along = x - x0 if z in (z0, z1) else z - z0
                pillar = along % 4 == 0 or (x in (x0, x1) and z in (z0, z1))
                if lvl == 0:
                    s = GOLD if y > y0 else STONE
                elif pillar:
                    s = S_OAK
                elif 2 <= lvl <= 4 and along % 4 == 2:
                    s = PURPLE if lvl == 3 and (along // 4) % 2 == 0 else DARK
                elif lvl == floor - 1:
                    s = CUT
                else:
                    s = OAK if (x + y + z) % 7 else SPRUCE
                st.set(x, y, z, s)
    # 床
    for y in range(y0, y1, floor):
        st.box(x0 + 1, y, z0 + 1, x1 - 1, y, z1 - 1, SPRUCE)
    # 帯の張り出し(金の板の段)
    for y in range(y0 + floor, y1, floor):
        for x in range(x0 - 1, x1 + 2):
            for z in (z0 - 1, z1 + 1):
                st.setif(x, y, z, slab('smooth_sandstone_slab', 'top'))
        for z in range(z0, z1 + 1):
            for x in (x0 - 1, x1 + 1):
                st.setif(x, y, z, slab('smooth_sandstone_slab', 'top'))


def swept_roof(st, x0, z0, x1, z1, y0, lift=3):
    """反りの寄棟屋根(参考の大屋根: 軒先が金の縁で、角が上へ跳ね上がる)。"""
    w, d = x1 - x0, z1 - z0
    half = min(w, d) // 2 + 2
    # 反り(参考 0788): 軒の近くは寝て(2 列で 1 段)、上ほど立つ(1 段で 1 列、最後は 2 段で 1 列)
    insets = []
    k = 0
    while k <= half:
        insets.append(k)
        rest = half - k
        k += 2 if len(insets) <= 2 else (1 if rest > 3 or len(insets) % 2 else 0)
        if len(insets) > 60:
            break
    n = len(insets)
    for i in range(n):
        y = y0 + i
        j = insets[i]
        a0, b0, a1, b1 = x0 - 2 + j, z0 - 2 + j, x1 + 2 - j, z1 + 2 - j
        if a0 > a1 or b0 > b1:
            break
        for x in range(a0, a1 + 1):
            for z in range(b0, b1 + 1):
                edge = x in (a0, a1) or z in (b0, b1)
                if not edge and i < n - 1:
                    # 寝た段は 1 つ外の輪も埋める(隙間を作らない)
                    if i + 1 < n and insets[i + 1] - insets[i] == 2 and (x in (a0 + 1, a1 - 1) or z in (b0 + 1, b1 - 1)):
                        st.set(x, y, z, teal_at(x, y, z))
                    continue
                if i == 0:
                    s = GOLD   # 金の軒の縁
                elif edge:
                    if z == b0 and a0 < x < a1:
                        s = teal_stair('south')
                    elif z == b1 and a0 < x < a1:
                        s = teal_stair('north')
                    elif x == a0:
                        s = teal_stair('east')
                    elif x == a1:
                        s = teal_stair('west')
                    else:
                        s = teal_at(x, y, z)
                else:
                    s = teal_at(x, y, z)
                st.set(x, y, z, s)
    # 跳ね上がる角(軒の角から外へ・上へ)
    for (cx, cz, sx, sz) in ((x0 - 2, z0 - 2, -1, -1), (x1 + 2, z0 - 2, 1, -1), (x0 - 2, z1 + 2, -1, 1), (x1 + 2, z1 + 2, 1, 1)):
        for k in range(1, lift + 1):
            st.set(cx + sx * k, y0 + k - 1, cz + sz * k, GOLD)
            st.set(cx + sx * (k - 1), y0 + k - 1, cz + sz * (k - 1), teal_at(cx, y0 + k, cz))
        st.set(cx + sx * lift, y0 + lift, cz + sz * lift, SHINE)


def gable(st, x0, x1, z0, z1, y0, y1, steep=2, lattice=True):
    """尖った妻(正面 = z0 の側)。壁は y0〜y1、屋根は 1 列につき steep 段上がる。縁は金、面は格子の窓。"""
    cx = (x0 + x1) / 2
    walls(st, x0, z0, x1, z1, y0, y1)
    half = (x1 - x0) / 2
    top = y1 + int(math.ceil(half * steep)) + 1
    for x in range(x0 - 1, x1 + 2):
        dx = abs(x - cx)
        ry = y1 + int(round((half + 1 - dx) * steep))
        for z in range(z0 - 1, z1 + 2):
            for y in range(y1 + 1, ry + 1):
                face = z in (z0 - 1, z0, z1, z1 + 1)
                if y >= ry - 1:
                    st.set(x, y, z, GOLD if z in (z0 - 1, z1 + 1) else teal_at(x, y, z))
                elif face and z in (z0, z1):
                    # 妻の面: 格子(暗い木の菱形)と紫の硝子
                    if lattice and dx < half - 1 and y < ry - 2:
                        u, v = int(x - cx + 50), y - y1
                        st.set(x, y, z, GOLD if (u + v) % 4 == 0 or (u - v) % 4 == 0 else (PURPLE if (u + 2 * v) % 11 == 0 else DARK))
                    else:
                        st.set(x, y, z, OAK)
                elif not face:
                    if y == ry - 2:
                        st.set(x, y, z, teal_at(x, y, z))
                    else:
                        st.set(x, y, z, AIR)
        # 縁の金の階段(屋根の線に沿って)
        st.set(x, ry + 1, z0 - 1, GOLD if dx < 1 else stairs('smooth_sandstone_stairs', 'east' if x < cx else 'west'))
    st.set(int(cx), top + 1, z0 - 1, SHINE)
    st.set(int(cx), top + 2, z0 - 1, ROD)
    return top


def domed(st, cx, cz, y0, r, drum_h=8, ribs=8, lantern=True):
    """柱の並ぶ胴の上に、金の筋の青緑の円屋根と小さな窓、てっぺんに灯りの塔。"""
    for y in range(y0, y0 + drum_h):
        st.disc(cx, cz, y, r, OAK if (y - y0) % 4 else GOLD, hollow=True, ring=1.2)
        st.disc(cx, cz, y, r - 1.2, AIR)
    for k in range(16):
        a = k * math.pi / 8
        x, z = math.floor(cx + (r - 0.5) * math.cos(a)), math.floor(cz + (r - 0.5) * math.sin(a))
        for y in range(y0, y0 + drum_h):
            st.set(x, y, z, S_OAK if k % 2 == 0 else (PURPLE if 2 <= (y - y0) % 4 <= 2 and y > y0 + 1 else st.get(x, y, z) or OAK))
    ring(st, cx, cz, y0 + drum_h, r + 1, GOLD)
    st.dome(cx, cz, y0 + drum_h + 1, r, TEAL, ribs=ribs, rib_s=GOLD, squash=0.85)
    # 円屋根の小窓(紫)
    for k in range(4):
        a = k * math.pi / 2 + math.pi / 4
        rr = r * 0.8
        x, z = math.floor(cx + rr * math.cos(a)), math.floor(cz + rr * math.sin(a))
        y = y0 + drum_h + 1 + int(r * 0.85 * 0.55)
        st.set(x, y, z, PURPLE)
        st.set(x, y + 1, z, GOLD)
    if lantern:
        ty = y0 + drum_h + 1 + int(round(r * 0.85))
        st.cyl(cx, cz, ty, ty + 2, 1.6, OAK)
        st.disc(cx, cz, ty + 3, 2.2, GOLD)
        roof(st, cx, cz, ty + 4, 1.8, 'cone', 4)


# ---- ミルフェンの城(参考 0788 の正面、0786・0787 の上から)

def milfen_castle():
    st = Stamp('milfen_castle')
    # 土台(城の床の下 4 段の石。丘の岩へつなぐ)
    st.box(-2, -4, -2, 72, -1, 58, STONE)
    # 本館(大屋根の下)
    walls(st, 6, 18, 48, 50, 0, 41)
    # 最上階の回廊(柱と開口)
    for x in range(6, 49):
        for z in (18, 50):
            if x % 3:
                st.box(x, 36, z, x, 40, z, AIR)
    swept_roof(st, 6, 18, 48, 50, 42, lift=5)
    # 左の翼(低い大屋根)
    walls(st, -4, 22, 6, 46, 0, 27)
    swept_roof(st, -4, 22, 5, 46, 28, lift=3)
    # 右の翼
    walls(st, 48, 26, 62, 50, 0, 34)
    swept_roof(st, 48, 26, 62, 50, 35, lift=3)
    # 正面の尖った妻 2 つ(手前が低く、奥が高い)
    gable(st, 20, 40, 6, 18, 0, 24, steep=2)
    gable(st, 23, 37, 14, 22, 20, 44, steep=2)
    # 右の大きな円屋根
    domed(st, 52.5, 14.5, 0, 9, drum_h=22, ribs=10)
    # 左の手前の小さな円屋根の亭
    domed(st, 10.5, 9.5, 0, 6, drum_h=8, ribs=8)
    # 塔(位置・半径・てっぺんの高さ・屋根の形)
    for (x, z, r, top, cap) in ((30.5, 28.5, 4.5, 72, 'tier'), (17.5, 22.5, 3.5, 56, 'cone'), (42.5, 22.5, 3.5, 60, 'tier'),
                                (64.5, 20.5, 3.0, 44, 'cone'), (66.5, 34.5, 2.8, 38, 'onion'), (60.5, 4.5, 2.5, 22, 'cone'),
                                (10.5, 50.5, 3.0, 46, 'cone'), (48.5, 52.5, 3.0, 50, 'onion'), (2.5, 18.5, 2.5, 32, 'cone'),
                                (24.5, 52.5, 2.5, 54, 'cone'), (38.5, 40.5, 2.5, 58, 'cone')):
        tower(st, x, z, 0, top, r, cap)
    # 塔どうしの渡り(右の塔と大塔の間の弓なりの橋)
    for i in range(0, 21):
        t = i / 20
        x = int(round(42.5 + (64.5 - 42.5) * t))
        z = int(round(22.5 + (20.5 - 22.5) * t))
        y = 42 + int(round(3 * math.sin(t * math.pi)))
        st.set(x, y, z, SAND)
        st.set(x, y + 1, z, OAK_FENCE)
    # 正面の扉(妻の下。大きなアーチ)
    st.box(28, 1, 6, 32, 6, 6, AIR)
    st.box(27, 7, 6, 33, 7, 6, GOLD)
    st.box(29, 1, 4, 31, 1, 5, slab('smooth_sandstone_slab'))
    # 灯り
    for (x, z) in ((26, 5), (34, 5)):
        st.set(x, 1, z, OAK_FENCE)
        st.set(x, 2, z, LANTERN)
    # 正面の右の白い像(参考 0788: 円屋根の右の白い像)
    st.paste(scaled(statue_griffon('castle_griffon'), 'castle_griffon', 1.3), 41, 0, 3)
    casino_interior(st)
    return st


# ---- 城の中のカジノ(依頼者の決定 2026-11-21: 城を使う。いかにもなカジノ = 赤い絨毯・金の柱・シャンデリア。docs/notes/p4-casino.md)
# 玄関の間(正面の妻の下)= 両替所。本館の 1 階 = 遊戯場(左にスロット台、奥に景品交換所。右は机の遊びの場所)。翼はまだ閉じている。
# 床は y=0(歩くのは y=1。正面の扉と同じ高さ)。NPC の立つ所は world/MilfenLayout の CASINO_*(ここの値と揃える)。

CASINO_LOBBY = (21, 7, 39, 17)        # 玄関の間の内側(x0, z0, x1, z1)
CASINO_HALL = (7, 19, 47, 49)         # 本館の内側
CASINO_LOBBY_CEIL, CASINO_HALL_CEIL = 9, 11
CASINO_WING_L, CASINO_WING_R = (-3, 23, 5, 45), (49, 27, 61, 49)   # 左右の翼の内側
# 1 階の右のスロットの島(2026-11-22)、2 階(床の高さ・天井までの高さ・大階段・遊びの机 (x0, z0, 横の数))。world/MilfenLayout と揃える
CASINO_SLOT_ROWS2, CASINO_SLOT_XS2 = ((31, 'north', -1), (32, 'south', 1)), (37, 39, 41, 43)
CASINO_UPPER_Y, CASINO_UPPER_CEIL = 14, 7   # 2 階の床 = 城の元の 2 階の板の高さ(14)、天井 = その上の板(21)
CASINO_STAIR_X0, CASINO_STAIR_X1, CASINO_STAIR_Z0 = 45, 47, 30
CASINO_UPPER_TABLES = ((9, 28, 6), (15, 28, 6), (9, 37, 5), (15, 37, 5), (21, 37, 5), (21, 28, 5))
CASINO_MIMIC_TABLES = ((30, 36, 4), (30, 42, 4))   # 宝箱とミミックの机(2026-11-27。奥 3。world/MilfenLayout.CASINO_TABLES と揃える)
CASINO_SLOT_ROWS = ((31, 'north', -1), (32, 'south', 1), (39, 'north', -1), (40, 'south', 1))   # スロット台の列(z、向き、レバーの側 = 客から見て台の右隣。背中合わせ)
CASINO_SLOT_XS = (10, 12, 14, 16, 18, 20)
CASINO_CASHIER = (37, 12)             # 両替の係(玄関の間の右。机は x=35)
CASINO_PRIZE = (27, 47)               # 景品の係(本館の奥。机は z=46)
RED, FROG, SHROOM, BLACK = S('red_wool'), axis('ochre_froglight', 'y'), S('shroomlight'), S('polished_blackstone')
CHAIN = S('chain', axis='y', waterlogged='false')
HANG = S('lantern', hanging='true', waterlogged='false')


def casino_floor(st, x0, z0, x1, z1, y=0):
    """赤い絨毯の床(高さ y。1 階は 0)。縁は黒い石、5 ごとの菱の所は光る金の点(床の灯り)。"""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if st.get(x, y, z) not in (AIR, SPRUCE) and not (y > 0 and st.get(x, y, z) in (SHINE, SHROOM, DARK)):
                continue
            if y > 0 and st.get(x, y + 1, z) != AIR:   # 2 階: 塔の中など、上が空いていない所は床にしない
                continue
            edge = x in (x0, x1) or z in (z0, z1)
            dot = (x + z) % 5 == 0 and (x - z) % 5 == 0
            st.set(x, y, z, BLACK if edge else (FROG if dot else RED))


def casino_ceiling(st, x0, z0, x1, z1, y):
    """暗い木の格天井(6 ごとに金の桟、升の真ん中と四隅の内側に灯り)。塔の胴は避ける。元の 2 階の床(y=7 の板)は抜いて、天井を高くする。"""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if st.get(x, 7, z) == SPRUCE:
                st.set(x, 7, z, AIR)
            if st.get(x, y, z) != AIR and not (y > 7 and st.get(x, y, z) == SPRUCE):   # 2 階の天井は元の板を格天井に替える
                continue
            u, v = (x - x0) % 6, (z - z0) % 6
            # 依頼者の指示 2026-12-17(シェーダーの Ray でカジノの遊びが暗い →「一回明るくして見て」): 升の灯りを真ん中 1 つから 5 つ(真ん中と四隅の内側)へ
            lit = (u == 3 and v == 3) or (u in (2, 4) and v in (2, 4))
            st.set(x, y, z, SHINE if u == 0 or v == 0 else (SHROOM if lit else DARK))


def chandelier(st, x, z, ceil):
    """金のシャンデリア(天井から鎖 2 段、金の十字、腕の下に吊り灯り 4 つ)。物のある所には作らない。"""
    cells = [(x, y, z) for y in (ceil - 1, ceil - 2, ceil - 3)] + [(x + dx, ceil - 3 - k, z + dz) for (dx, dz) in ((1, 0), (-1, 0), (0, 1), (0, -1)) for k in (0, 1)]
    if any(st.get(*c) != AIR for c in cells):
        return
    st.set(x, ceil - 1, z, CHAIN)
    st.set(x, ceil - 2, z, CHAIN)
    st.set(x, ceil - 3, z, SHROOM)
    for (dx, dz) in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        st.set(x + dx, ceil - 3, z + dz, SHINE)
        st.set(x + dx, ceil - 4, z + dz, HANG)


def casino_slots(st, rows, xs):
    """スロット台の島(rows = (z, 向き, レバーの側)、xs = 台の x)。"""
    for (z, facing, lever) in rows:
        for x in range(xs[0] - 1, xs[-1] + 2):
            st.set(x, 0, z, BLACK)
            if x in xs:
                st.set(x, 1, z, S('mmmo:slot_machine', facing=facing))
            elif x - lever in xs:
                st.set(x, 1, z, S('mmmo:slot_lever', facing=facing, pulled='false'))
            else:
                st.set(x, 1, z, SHINE if x in (xs[0] - 1, xs[-1] + 1) else DARK)
                if x in (xs[0] - 1, xs[-1] + 1):
                    st.set(x, 2, z, LANTERN)


def casino_upper(st):
    """本館の 2 階(床 y = CASINO_UPPER_Y、歩く高さはその上)。1 階の格天井の上に赤い絨毯の床、2 階の格天井、シャンデリア。
    右の奥の壁ぎわ(x 45〜47)に、1 階から 2 階への大階段(z 26 から奥へ 1 段ずつ上る)。階段の上の吹き抜けには手すり。
    遊びの机 6 つ(ルーレット・ブラックジャック・ポーカーを 2 つずつ。客は型の東を向き、配り手は机の向こう)と、奥の長椅子と鉢。"""
    hx0, hz0, hx1, hz1 = CASINO_HALL
    fy = CASINO_UPPER_Y
    casino_floor(st, hx0, hz0, hx1, hz1, y=fy)
    casino_ceiling(st, hx0, hz0, hx1, hz1, fy + CASINO_UPPER_CEIL)
    # 大階段: 段 k(1〜fy)の上の面が高さ k(1 階の床の上の面が 0)。z = CASINO_STAIR_Z0 + k - 1。下は埋める
    sx0, sx1, sz0 = CASINO_STAIR_X0, CASINO_STAIR_X1, CASINO_STAIR_Z0
    for k in range(1, fy + 1):
        z = sz0 + k - 1
        for x in range(sx0, sx1 + 1):
            for y in range(0, k + 1):
                st.set(x, y, z, RED if y == k else DARK)
            for y in range(k + 1, k + 4):   # 頭の上を空ける(1 階の天井と 2 階の床を抜く)
                st.set(x, y, z, AIR)
    # 階段の脇の手すり(1 階側の西の縁は金の柱、2 階の吹き抜けの縁は手すり)
    for k in range(1, fy + 1):
        z = sz0 + k - 1
        st.set(sx0 - 1, k + 1, z, S('dark_oak_fence', waterlogged='false'))
    for z in range(sz0, sz0 + fy - 1):
        if st.get(sx0 - 1, fy + 1, z) == AIR:
            st.set(sx0 - 1, fy + 1, z, S('dark_oak_fence', waterlogged='false'))
    # 遊びの机(world/MilfenLayout.CASINO_TABLES の 2 階の物と揃える)
    for (x0, z0, cols) in CASINO_UPPER_TABLES:
        for x in (x0, x0 + 1):
            for z in range(z0, z0 + cols):
                st.set(x, fy, z, BLACK)
                st.set(x, fy + 1, z, S('mmmo:casino_table'))
    for (x0, z0, cols) in CASINO_MIMIC_TABLES:
        for x in (x0, x0 + 1, x0 + 2):
            for z in range(z0, z0 + cols):
                st.set(x, fy, z, BLACK)
                st.set(x, fy + 1, z, S('mmmo:casino_table'))
    # 長椅子と鉢(奥の壁ぎわ)
    for x in range(14, 40):
        if st.get(x, fy + 1, hz1) == AIR and x % 6 != 2:
            st.set(x, fy + 1, hz1, stairs('dark_oak_stairs', 'north'))
        elif st.get(x, fy + 1, hz1) == AIR:
            st.set(x, fy + 1, hz1, S('potted_red_tulip'))
    # シャンデリア(2 階)
    for x in (11, 19, 30, 40):
        for z in (36, 44):
            chandelier(st, x, z, fy + CASINO_UPPER_CEIL)


def casino_interior(st):
    lx0, lz0, lx1, lz1 = CASINO_LOBBY
    hx0, hz0, hx1, hz1 = CASINO_HALL
    casino_floor(st, lx0, lz0, lx1, lz1)
    casino_floor(st, hx0, hz0, hx1, hz1)
    casino_ceiling(st, lx0, lz0, lx1, lz1, CASINO_LOBBY_CEIL)
    casino_ceiling(st, hx0, hz0, hx1, hz1, CASINO_HALL_CEIL)
    # 玄関の間から本館への口(金の枠)
    st.box(28, 1, 18, 32, 6, 18, AIR)
    st.box(27, 1, 18, 27, 6, 18, SHINE)
    st.box(33, 1, 18, 33, 6, 18, SHINE)
    # 扉から口までの通り道(黒い縁を絨毯に替える)
    for z in (lz0, lz1, hz0):
        st.box(28, 0, z, 32, 0, z, RED)
    # 両替所(玄関の間の右。机の向こうに係、奥に金の山)
    cx, cz = CASINO_CASHIER
    st.box(35, 1, cz - 4, 35, 1, cz + 4, DARK)
    st.box(36, 1, cz - 4, lx1, 1, cz - 4, DARK)
    st.box(36, 1, cz + 4, lx1, 1, cz + 4, DARK)
    for z in (cz - 4, cz + 4):
        st.box(35, 2, z, 35, CASINO_LOBBY_CEIL - 1, z, SHINE)
        st.set(35, 2, z + (1 if z < cz else -1), LANTERN)
    for (x, y, z) in ((lx1, 1, cz - 3), (lx1, 2, cz - 3), (lx1, 1, cz - 2), (lx1, 1, cz + 3), (lx1, 1, cz + 2), (lx1, 2, cz + 3), (lx1, 3, cz + 3), (lx1 - 1, 1, cz + 3)):
        st.set(x, y, z, SHINE if (x + y + z) % 3 else GOLD)
    # 玄関の間の左(待合の長椅子と鉢)
    for z in range(10, 15):
        st.set(lx0, 1, z, stairs('dark_oak_stairs', 'east'))
    st.set(lx0, 1, 9, S('potted_red_tulip'))
    st.set(lx0, 1, 15, S('potted_red_tulip'))
    chandelier(st, 30, 12, CASINO_LOBBY_CEIL)
    # スロット台(本館の左。背中合わせの 2 島。台の右隣にレバー(依頼者の決定 2026-11-21: レバーは台と別)、島の端に灯り)
    casino_slots(st, CASINO_SLOT_ROWS, CASINO_SLOT_XS)
    # 景品交換所(本館の奥。机、係、後ろの壁に景品の棚)
    px, pz = CASINO_PRIZE
    st.box(16, 1, pz - 1, 38, 1, pz - 1, DARK)
    for x in (15, 39):
        st.box(x, 1, pz - 1, x, 1, hz1, DARK)
        st.box(x, 2, pz - 1, x, CASINO_HALL_CEIL - 1, pz - 1, SHINE)
    for x in range(16, 39):
        for y in (1, 2, 3):
            st.set(x, y, hz1, SHINE if x % 4 == 0 else (S('bookshelf') if y != 2 else (S('chiseled_quartz_block') if x % 4 == 2 else S('bookshelf'))))
    for x in (19, 27, 35):
        st.set(x, 2, pz - 1, LANTERN)
    # 1 階の右にもスロットの島(依頼者の指示 2026-11-22: 広く使う。台 8)
    casino_slots(st, CASINO_SLOT_ROWS2, CASINO_SLOT_XS2)
    # 2 階(依頼者の指示 2026-11-22: 城の 2 階も使って広く): 遊びの机の階。右の奥の壁ぎわの大階段で上がる
    casino_upper(st)
    # 左右の翼(③ 2026-11-21): 床と天井(元の 2 階の床の高さ)をカジノに揃え、本館との間に口(金の枠)を開ける
    for (x0, z0, x1, z1) in (CASINO_WING_L, CASINO_WING_R):
        casino_floor(st, x0, z0, x1, z1)
        casino_ceiling(st, x0, z0, x1, z1, 7)
    for (x, za, zb) in ((6, 34, 36), (48, 46, 47)):
        st.box(x, 1, za, x, 4, zb, AIR)
        st.box(x, 0, za, x, 0, zb, RED)
        st.box(x, 5, za - 1, x, 5, zb + 1, SHINE)
        for z in (za - 1, zb + 1):
            st.box(x, 1, z, x, 4, z, SHINE)
        for xx in (x - 1, x + 1):   # 口の前後の黒い縁を絨毯に
            st.box(xx, 0, za, xx, 0, zb, RED)
    # 魔物レースの机(左の翼。横 8 × 奥 3。客は東から西を向く)と、魔物の闘技の机(右の翼。横 5 × 奥 3。客は西から東を向く)。world/MilfenLayout.CASINO_TABLES と揃える
    for (xa, xb, za, zb) in ((0, 2, 31, 38), (53, 55, 36, 40)):
        for x in range(xa, xb + 1):
            for z in range(za, zb + 1):
                st.set(x, 0, z, BLACK)
                st.set(x, 1, z, S('mmmo:casino_table'))
    # パチンコ台(④ 2026-11-21。右の翼の東の壁ぎわに 6 台。横 2 × 縦 2、正面は西。world/MilfenLayout.CASINO_PACHINKO と揃える)
    for z0 in (29, 32, 35, 38, 41, 44):
        for part in range(4):
            st.set(61, 0, z0 + part % 2, BLACK)
            st.set(61, 1 + part // 2, z0 + part % 2, S('mmmo:pachinko_machine', facing='west', part=str(part)))
    # 翼の灯り(机の四隅の柱の上)
    for (x, z) in ((3, 29), (3, 40), (-2, 29), (-2, 40), (51, 34), (51, 42), (57, 34), (57, 42)):
        st.set(x, 1, z, SHINE)
        st.set(x, 2, z, LANTERN)
    # シャンデリア(本館)
    for x in (11, 21, 30, 42):
        for z in (27, 35, 44):
            if (x, z) != (30, 27):   # 大塔の胴の中
                chandelier(st, x, z, CASINO_HALL_CEIL)
    # 真ん中の大塔の根元(金の腰巻き)
    ring(st, 30.5, 28.5, 1, 5.5, SHINE)


# ---- 家の共通の部品

def gable_roof(st, x0, x1, z0, z1, y0, stair_block, body, trim=None, ridge_x=True, over=1, step=1):
    """切妻屋根。ridge_x = 棟が x の向き(妻は東西)。over = 軒の出。step = 1 段で内へ入る列の数の逆(1 = 45 度)。"""
    if ridge_x:
        lo, hi = z0 - over, z1 + over
        n = (hi - lo) // 2 + 1
        for i in range(n):
            y = y0 + i
            for x in range(x0 - over, x1 + over + 1):
                for z, f in ((lo + i, 'south'), (hi - i, 'north')):
                    if z > hi - i or z < lo + i:
                        continue
                    st.set(x, y, z, (trim if trim and x in (x0 - over, x1 + over) else stairs(stair_block, f)) if lo + i != hi - i else body)
                for z in range(lo + i + 1, hi - i):
                    if x in (x0, x1):   # 妻の壁を屋根の下まで
                        st.setif(x, y, z, None)
            # 妻の三角の壁
            for z in range(lo + i + 1, hi - i):
                for x in (x0, x1):
                    st.set(x, y, z, body if body else OAK)
        return y0 + n
    else:
        lo, hi = x0 - over, x1 + over
        n = (hi - lo) // 2 + 1
        for i in range(n):
            y = y0 + i
            for z in range(z0 - over, z1 + over + 1):
                for x, f in ((lo + i, 'east'), (hi - i, 'west')):
                    if x > hi - i or x < lo + i:
                        continue
                    st.set(x, y, z, (trim if trim and z in (z0 - over, z1 + over) else stairs(stair_block, f)) if lo + i != hi - i else body)
            for x in range(lo + i + 1, hi - i):
                for z in (z0, z1):
                    st.set(x, y, z, body if body else OAK)
        return y0 + n


def frame_walls(st, x0, z0, x1, z1, y0, y1, fill, frame, floor_h=5, base=None, window=S('glass_pane'), door_x=None):
    """木組みの壁(角と 3 ごとに柱、階ごとに梁)、窓、正面(z0)の扉。中は空ける。"""
    for y in range(y0, y1 + 1):
        lvl = (y - y0) % floor_h
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if not (x in (x0, x1) or z in (z0, z1)):
                    st.set(x, y, z, AIR if lvl else SPRUCE)
                    continue
                along = x - x0 if z in (z0, z1) else z - z0
                corner = x in (x0, x1) and z in (z0, z1)
                if base and y == y0:
                    s = base
                elif corner or along % 3 == 0:
                    s = frame
                elif lvl == 0:
                    s = frame if not base else base
                elif lvl in (2, 3) and along % 3 == 2 and not corner:
                    s = window
                else:
                    s = fill
                st.set(x, y, z, s)
    if door_x is not None:
        st.set(door_x, y0 + 1, z0, S('spruce_door', facing='north', half='lower', hinge='left', open='false', powered='false'))
        st.set(door_x, y0 + 2, z0, S('spruce_door', facing='north', half='upper', hinge='left', open='false', powered='false'))
        st.set(door_x, y0, z0 - 1, slab('smooth_stone_slab'))
    # 土台
    st.box(x0, y0 - 4, z0, x1, y0 - 1, z1, STONE)


# ---- ミルフェンの家(参考 0786・0787 の島の家: 蜂蜜色の壁と青緑の急な屋根、小さな塔)

def milfen_house(turret=False):
    st = Stamp('milfen_house_turret' if turret else 'milfen_house')
    frame_walls(st, 0, 0, 8, 10, 0, 9, SAND, S_OAK, base=CUT, window=PURPLE if turret else S('glass_pane'), door_x=4)
    for x in range(-1, 10):   # 2 階の床の張り出しの帯
        st.setif(x, 5, -1, slab('smooth_sandstone_slab', 'top'))
    top = gable_roof(st, 0, 8, 0, 10, 10, 'warped_stairs', TEAL, trim=GOLD, ridge_x=False)
    st.set(4, top, 0, SHINE)
    st.set(4, top + 1, 0, ROD)
    st.set(4, 3, -1, S('wall_torch', facing='north'))
    if turret:
        tower(st, 9.5, 0.5, 0, 14, 2.4, 'cone', windows=True)
    return st


# ---- 大通りの館(参考 0793: 石の台、木と白の正面、暗い腰折れ屋根と屋根窓、真ん中の白い妻)

def milfen_mansion(name='milfen_mansion', W=18, D=12):
    st = Stamp(name)
    st.box(0, -4, 0, W, -1, D, STONE)
    # 1 階: 石の台のアーチの窪み
    for x in range(0, W + 1):
        for z in range(0, D + 1):
            edge = x in (0, W) or z in (0, D)
            for y in range(0, 4):
                if not edge:
                    st.set(x, y, z, AIR if y else SPRUCE)
                    continue
                pier = (x % 3 == 0) if z in (0, D) else (z % 3 == 0)
                st.set(x, y, z, STONE if pier or y == 0 else (S('stone_brick_stairs', facing='south' if z == 0 else 'north', half='top', shape='straight', waterlogged='false') if y == 3 else S('cobblestone')))
    # 2・3 階: 木の柱と白い壁、窓は 2 つずつ
    for y in range(4, 13):
        for x in range(0, W + 1):
            for z in range(0, D + 1):
                edge = x in (0, W) or z in (0, D)
                if not edge:
                    st.set(x, y, z, SPRUCE if y in (4, 8) else AIR)
                    continue
                along = x if z in (0, D) else z
                if y in (4, 8, 12):
                    s = DARK if y != 8 else S('stone_bricks')
                elif along % 3 == 0:
                    s = S_OAK if y < 8 else S('stone_bricks')
                elif y % 4 in (1, 2) and along % 3 in (1, 2):
                    s = S('light_gray_stained_glass_pane') if y < 8 else S('glass_pane')
                else:
                    s = S('white_terracotta') if y < 8 else S('calcite')
                st.set(x, y, z, s)
    # 腰折れ屋根(暗い石の瓦)と屋根窓
    for i in range(6):
        y = 13 + i
        inset = i if i < 3 else 3 + (i - 3) * 2
        for x in range(-1 + inset, W + 2 - inset):
            for z in range(-1 + inset, D + 2 - inset):
                edge = x in (-1 + inset, W + 1 - inset) or z in (-1 + inset, D + 1 - inset)
                band = i >= 3 and (x in (inset, W - inset) or z in (inset, D - inset))   # 2 列で 1 段の所の隙間を埋める
                if edge or band or i == 5:
                    st.set(x, y, z, S('deepslate_tiles') if (x + z + y) % 4 else S('polished_blackstone'))
    for x in range(3, W - 2, 4):
        st.box(x, 14, -1, x + 1, 15, -1, DARK)
        st.set(x, 14, -1, S('glass_pane'))
        st.set(x, 16, -1, S('deepslate_tile_slab', type='bottom', waterlogged='false'))
    # 真ん中の白い妻(段々)
    m = W // 2
    for i, w in enumerate((4, 4, 3, 3, 2, 1)):
        st.box(m - w, 13 + i, -1, m + w, 13 + i, -1, S('calcite') if i % 2 == 0 else S('smooth_quartz'))
    st.set(m, 15, -1, S('glass_pane'))
    # 屋根の先の小さな尖り
    for x in range(0, W + 1, 6):
        st.set(x, 19, 0, S('cobbled_deepslate_wall'))
        st.set(x, 20, 0, S('lightning_rod', facing='up', powered='false', waterlogged='false'))
    # 扉と階段
    st.box(m - 1, 0, -2, m + 1, 0, -1, S('stone_brick_slab', type='bottom', waterlogged='false'))
    st.set(m, 1, 0, S('spruce_door', facing='north', half='lower', hinge='left', open='false', powered='false'))
    st.set(m, 2, 0, S('spruce_door', facing='north', half='upper', hinge='left', open='false', powered='false'))
    for x in (m - 2, m + 2):
        st.set(x, 3, -1, LANTERN)
    return st


# ---- 赤い大屋根の館(参考 0757: 石の壁と暗い木の柱、大きな丸窓、急な赤い屋根、角の飾りと灯り)

def milfen_hall(name='milfen_hall', W=14, D=18):
    st = Stamp(name)
    frame_walls(st, 0, 0, W, D, 0, 6, S('stone_bricks'), axis('dark_oak_log', 'y'), floor_h=7, base=S('cobblestone'), window=S('spruce_trapdoor', facing='north', half='bottom', open='true', powered='false', waterlogged='false'), door_x=W // 2)
    # 丸窓(光る)
    for cx in (3.5, W - 3.5):
        for dx in range(-2, 3):
            for dy in range(-2, 3):
                if dx * dx + dy * dy <= 5:
                    st.set(int(cx) + dx, 3 + dy, 0, S('pearlescent_froglight', axis='y') if dx * dx + dy * dy <= 2 else S('spruce_planks'))
    top = gable_roof(st, 0, W, 0, D, 7, 'mangrove_stairs', S('mangrove_planks'), trim=S('spruce_planks'), ridge_x=False, over=2)
    # 角の飾り(三日月)と灯り
    for x in (-2, W + 2):
        st.box(x, 7, -2, x, 9, -2, SPRUCE)
        st.set(x, 10, -2, S('soul_lantern', hanging='false', waterlogged='false'))
    st.box(W // 2, top, -2, W // 2, top + 2, -2, SPRUCE)
    st.set(W // 2 - 1, top + 2, -2, SPRUCE)
    st.set(W // 2 + 1, top + 2, -2, SPRUCE)
    st.set(W // 2, top + 3, -2, S('soul_lantern', hanging='false', waterlogged='false'))
    # 屋根窓(格子)
    st.box(W // 2 - 1, 12, -1, W // 2 + 1, 14, 1, SPRUCE)
    st.box(W // 2, 12, -1, W // 2, 13, -1, S('pearlescent_froglight', axis='y'))
    return st


# ---- 城壁の塔の上の白い像(参考 0786・0787: 白い体に金の差し色。鷲・天使・鹿・グリフォン)

WHITE = S('smooth_quartz')
WHITE2 = S('calcite')
WHITE3 = S('white_concrete')


def white_at(x, y, z):
    """白のまだら(参考の像の白い毛並みの濃淡)。"""
    h = (x * 92837111 ^ y * 689287499 ^ z * 283923481) & 0xffff
    return WHITE2 if h % 6 == 0 else (WHITE3 if h % 6 == 1 else WHITE)


def gold_at(x, y, z):
    h = (x * 92837111 ^ y * 689287499 ^ z * 283923481) & 0xffff
    return SHINE if h % 4 == 0 else GOLD


def pedestal(st, hx, hz):
    """像の台(金の縁の白い台)。"""
    st.box(-hx, 0, -hz, hx, 0, hz, GOLD)
    st.box(-hx + 1, 1, -hz + 1, hx - 1, 1, hz - 1, WHITE2)


def scaled(body, name, k=1.6, lift=3):
    """像の体を k 倍に(近いブロックを写す)して、台の上へ載せる。台は塔の上(7×7)に収める。"""
    st = Stamp(name)
    x0, y0, z0, x1, y1, z1 = body.bounds()
    for X in range(math.floor(x0 * k) - 1, math.ceil((x1 + 1) * k) + 1):
        for Y in range(math.floor(y0 * k) - 1, math.ceil((y1 + 1) * k) + 1):
            for Z in range(math.floor(z0 * k) - 1, math.ceil((z1 + 1) * k) + 1):
                v = body.get(math.floor((X + 0.5) / k), math.floor((Y + 0.5) / k), math.floor((Z + 0.5) / k))
                if v is not None:
                    st.set(X, Y - math.floor(y0 * k) + lift, Z, v)
    pedestal(st, 3, 3)
    st.box(-2, 2, -2, 2, lift - 1, 2, WHITE2, only_empty=True)   # 足元の岩
    return st


def wing(st, root, tip, down, back, feather, s_main, s_tip):
    """翼: 付け根 root から先 tip への前の縁と、下(down)・後ろ(back)へ垂れる羽の面。羽先は s_tip。"""
    rx, ry, rz = root
    tx, ty, tz = tip
    n = 8
    for i in range(n + 1):
        t = i / n
        p = (rx + (tx - rx) * t, ry + (ty - ry) * t, rz + (tz - rz) * t)
        L = feather * (0.45 + 0.55 * math.sin(t * math.pi * 0.9 + 0.2))
        q = (p[0], p[1] - down * L, p[2] + back * L)
        capsule(st, p, q, 0.55, s_main)
        st.set(math.floor(q[0]), math.floor(q[1]), math.floor(q[2]), s_tip(0, 0, 0) if callable(s_tip) else s_tip)
    capsule(st, root, tip, 0.8, s_main, 0.6)
    st.set(math.floor(tx), math.floor(ty), math.floor(tz), s_tip(1, 1, 1) if callable(s_tip) else s_tip)


def statue_eagle():
    """白い鷲(翼を上へ広げて止まる)。正面 = 北。"""
    st = Stamp('statue_eagle')
    capsule(st, (-0.6, 2, 0.5), (-0.6, 4, 0.5), 0.5, GOLD)
    capsule(st, (1.4, 2, 0.5), (1.4, 4, 0.5), 0.5, GOLD)
    ellipsoid(st, 0.5, 7, 0.5, 2.4, 3.6, 2.6, white_at)
    ellipsoid(st, 0.5, 11, -0.6, 1.6, 1.6, 1.7, white_at)
    capsule(st, (0.5, 10.6, -2.0), (0.5, 9.8, -3.2), 0.6, GOLD)
    st.set(0, 11, -2, S('black_concrete'))
    st.set(1, 11, -2, S('black_concrete'))
    capsule(st, (0.5, 4.5, 2.5), (0.5, 2.5, 5), 1.0, white_at, 1.4)
    for sx in (-1, 1):
        wing(st, (0.5 + sx * 2, 9, 1.0), (0.5 + sx * 8, 15, 2.0), 1.0, 0.25, 6, white_at, gold_at)
    return st


def statue_angel():
    """白い天使(衣の裾が広がり、腕を上げ、金の髪、背に翼)。"""
    st = Stamp('statue_angel')
    for i in range(8):
        st.disc(0.5, 0.5, 2 + i, 2.8 - i * 0.2, white_at(0, i, 0) if i % 3 else WHITE2)
    ellipsoid(st, 0.5, 11, 0.5, 1.8, 2.2, 1.4, white_at)
    ellipsoid(st, 0.5, 14.2, 0.3, 1.3, 1.4, 1.3, WHITE2)
    ellipsoid(st, 0.5, 14.8, 1.0, 1.4, 1.3, 1.3, gold_at)
    capsule(st, (0.5, 14, 1.6), (0.5, 10.5, 2.0), 1.0, gold_at, 0.7)
    for sx in (-1, 1):
        capsule(st, (0.5 + sx * 1.8, 12.4, 0.3), (0.5 + sx * 3.4, 16.5, -0.6), 0.6, WHITE)
        wing(st, (0.5 + sx * 1.0, 12, 2.0), (0.5 + sx * 5.5, 18, 3.5), 1.6, 0.15, 7, white_at, gold_at)
    return st


def statue_deer():
    """白い鹿(四つ足で立ち、金の大きな角)。"""
    st = Stamp('statue_deer')
    for sx in (-1, 1):
        for z in (-2.5, 2.5):
            capsule(st, (0.5 + sx * 1.0, 2, z + 0.5), (0.5 + sx * 1.0, 6, z + 0.5), 0.6, white_at)
    ellipsoid(st, 0.5, 7, 0.5, 1.9, 1.9, 3.8, white_at)
    capsule(st, (0.5, 8, -2.4), (0.5, 11, -3.4), 1.1, white_at, 0.9)
    ellipsoid(st, 0.5, 11.5, -4.4, 1.0, 1.0, 1.7, white_at)
    st.set(0, 11, -6, S('black_concrete'))
    capsule(st, (0.5, 7.5, 4.2), (0.5, 8.6, 5.0), 0.6, WHITE2)
    for sx in (-1, 1):
        base = (0.5 + sx * 0.6, 12.4, -3.8)
        mid = (0.5 + sx * 2.4, 15.5, -3.2)
        top = (0.5 + sx * 3.4, 19, -2.2)
        capsule(st, base, mid, 0.75, gold_at)
        capsule(st, mid, top, 0.7, gold_at)
        capsule(st, mid, (0.5 + sx * 1.8, 18, -4.6), 0.7, gold_at)
        capsule(st, (0.5 + sx * 2.9, 17.2, -2.8), (0.5 + sx * 4.8, 18.4, -3.4), 0.7, gold_at)
        capsule(st, (0.5 + sx * 1.6, 14.2, -3.5), (0.5 + sx * 3.4, 14.8, -5.0), 0.7, gold_at)
    return st


def statue_griffon(name='statue_griffon'):
    """白いグリフォン(獅子の後ろ足で立ち、鷲の頭、金の翼、前足を上げる)。"""
    st = Stamp(name)
    ellipsoid(st, 0.5, 4.5, 1.5, 2.2, 2.6, 2.6, white_at)
    for sx in (-1, 1):
        capsule(st, (0.5 + sx * 1.6, 3, 1.5), (0.5 + sx * 1.6, 2, -0.8), 0.7, white_at)
    ellipsoid(st, 0.5, 8.5, 0.0, 2.0, 2.8, 2.0, white_at)
    ellipsoid(st, 0.5, 12.2, -1.0, 1.5, 1.6, 1.6, white_at)
    capsule(st, (0.5, 11.8, -2.4), (0.5, 10.8, -3.6), 0.6, GOLD)
    st.set(0, 12, -2, S('black_concrete'))
    st.set(1, 12, -2, S('black_concrete'))
    for sx in (-1, 1):
        capsule(st, (0.5 + sx * 1.2, 9.5, -1.0), (0.5 + sx * 1.6, 9.0, -3.8), 0.6, white_at)
        st.set(math.floor(0.5 + sx * 1.6), 8, -4, GOLD)
        wing(st, (0.5 + sx * 1.6, 10, 1.4), (0.5 + sx * 7, 16, 3.0), 1.2, 0.3, 6, gold_at, SHINE)
    capsule(st, (0.5, 3.5, 4.0), (0.5, 2.2, 6.4), 0.6, WHITE)
    capsule(st, (0.5, 2.2, 6.4), (0.5, 4.0, 7.4), 0.6, WHITE)
    ellipsoid(st, 0.5, 4.6, 7.6, 0.9, 0.9, 0.9, GOLD)
    return st


# ---- 帆船(参考 0786: 水路に浮かぶ暗い木の船体と赤い帆)。y 0 = 水面のブロック

def ship():
    st = Stamp('milfen_ship')
    HULL = S('dark_oak_planks')
    HULL2 = S('spruce_planks')
    L = 10
    for z in range(-L, L + 1):
        t = z / L
        w = 3.4 * math.sqrt(max(0.0, 1 - t * t)) if t < 0 else 3.4 * math.sqrt(max(0.0, 1 - (t * 0.8) ** 2))
        for y in range(-3, 2):
            ww = w * (0.45 + 0.55 * (y + 3) / 4)
            for x in range(-4, 5):
                if abs(x) <= ww:
                    st.set(x, y, z, HULL if y < 1 else (GOLD if abs(abs(x) - ww) < 1 and y == 1 and z % 3 == 0 else HULL2))
        # 舷の柵
        edge = int(math.floor(w * 1.0))
        if w >= 1:
            for x in (-edge, edge):
                st.set(x, 2, z, S('dark_oak_fence'))
    # 艫の高い楼(後ろ)
    for z in range(6, 10):
        for x in range(-2, 3):
            for y in range(2, 5):
                st.set(x, y, z, HULL if (y < 4 or abs(x) == 2 or z == 9) else AIR)
        for x in (-2, 2):
            st.set(x, 5, z, S('dark_oak_fence'))
    st.box(-2, 5, 9, 2, 5, 9, S('dark_oak_fence'))
    st.set(0, 6, 9, LANTERN)
    # 帆柱と赤い帆、舳先の斜めの柱
    for (mz, top, sails) in ((-3, 17, ((5, 10, 3), (11, 15, 2))), (3, 15, ((5, 9, 3), (10, 13, 2)))):
        for y in range(2, top + 1):
            st.set(0, y, mz, axis('spruce_log', 'y'))
        for (sy0, sy1, hw) in sails:
            for y in range(sy0, sy1 + 1):
                bulge = 1 if sy0 < y < sy1 else 0
                for x in range(-hw - 1, hw + 2):
                    st.set(x, y, mz + 1 + (bulge if abs(x) < hw else 0), S('red_wool'))
            for x in range(-hw - 2, hw + 3):
                st.set(x, sy1 + 1, mz, axis('spruce_log', 'x'))
        st.set(0, top + 1, mz, S('red_banner', rotation='4'))
    for i in range(5):
        st.set(0, 2 + i, -L - 1 - i, S('dark_oak_fence'))
    return st


# ---- 砂浜の亭(参考 0786: 砂浜の上の、金の柱が輪に並ぶ円い亭)。y 0 = 床

def gazebo():
    st = Stamp('milfen_gazebo')
    R = 6.0
    st.cyl(0.5, 0.5, -5, -1, R + 0.5, STONE)
    st.disc(0.5, 0.5, 0, R + 0.5, CUT)
    st.disc(0.5, 0.5, 0, R - 1.5, SAND)
    for k in range(12):
        a = k * math.pi / 6
        x, z = math.floor(0.5 + R * math.cos(a)), math.floor(0.5 + R * math.sin(a))
        for y in range(1, 6):
            st.set(x, y, z, S_OAK if y < 5 else GOLD)
        if k % 3 == 1:   # 入口(4 方向のうち、間の柱を抜く)
            pass
    st.disc(0.5, 0.5, 6, R + 0.5, GOLD, hollow=True, ring=1.3)
    st.disc(0.5, 0.5, 7, R + 0.5, S('oak_fence'), hollow=True, ring=0.9)
    for k in range(12):
        a = k * math.pi / 6
        st.set(math.floor(0.5 + R * math.cos(a)), 7, math.floor(0.5 + R * math.sin(a)), GOLD)
        st.set(math.floor(0.5 + R * math.cos(a)), 8, math.floor(0.5 + R * math.sin(a)), LANTERN)
    # 真ん中の小さな噴水
    st.disc(0.5, 0.5, 1, 1.6, S('smooth_sandstone_slab', type='bottom', waterlogged='false'))
    st.set(0, 1, 0, S('water'))
    st.set(0, 0, 0, SAND)
    return st


# ---- 木(参考 0786・0787: 明るい丸い広葉樹と、暗い細い針葉樹)。y 0 = 地面

def leaves(kind):
    return S(kind + '_leaves', distance='1', persistent='true', waterlogged='false')


def tree_round(name, seed, h, r, kind='oak', log='oak_log'):
    st = Stamp(name)
    rnd = random.Random(seed)
    for y in range(-2, h + 1):
        st.set(0, y, 0, axis(log, 'y'))
    # 枝と葉の塊(参考の木は塊がいくつも重なる)
    blobs = [(0, h + 1, 0, r)]
    for _ in range(4):
        a = rnd.random() * math.tau
        d = r * 0.6
        blobs.append((d * math.cos(a), h - 1 + rnd.random() * 2, d * math.sin(a), r * 0.75))
    for (bx, by, bz, br) in blobs:
        capsule(st, (0.5, h - 1, 0.5), (bx + 0.5, by - 1, bz + 0.5), 0.5, axis(log, 'y'), only_empty=True)
        L = leaves(kind)
        ellipsoid(st, bx + 0.5, by + 0.5, bz + 0.5, br, br * 0.8, br, lambda x, y, z: L if rnd.random() > 0.08 else None, only_empty=True)
    for k in list(st.v):
        if st.v[k] is None:
            del st.v[k]
    return st


def tree_spruce(name, seed, h):
    st = Stamp(name)
    rnd = random.Random(seed)
    for y in range(-2, h + 1):
        st.set(0, y, 0, axis('spruce_log', 'y'))
    L = leaves('spruce')
    for i in range(3, h + 2):
        t = (i - 3) / (h - 1)
        r = 3.2 * (1 - t) + 0.6
        if i % 2 == 0:
            r *= 0.75
        st.disc(0.5, 0.5, i, r, L)
    st.set(0, h + 2, 0, L)
    st.set(0, 0, 0, axis('spruce_log', 'y'))
    return st


# ---- 施設(参考 0793 の館と 0757 の赤い大屋根の館を写し、役目ごとの飾りを足す)

def facility_guild():
    """冒険者ギルド: 0793 の館を大きく(石の台・木と白の正面・暗い腰折れ屋根)、正面に青い旗と大きな階段。"""
    st = milfen_mansion('milfen_guild', W=26, D=16)
    for x in (4, 8, 18, 22):
        st.set(x, 11, -1, S('blue_wall_banner', facing='north'))
    st.box(10, 0, -4, 16, 0, -2, S('stone_brick_slab', type='bottom', waterlogged='false'))
    st.box(9, 1, -2, 9, 2, -2, S('stone_brick_wall', up='true', east='none', north='none', south='none', west='none', waterlogged='false'))
    st.box(17, 1, -2, 17, 2, -2, S('stone_brick_wall', up='true', east='none', north='none', south='none', west='none', waterlogged='false'))
    st.set(9, 3, -2, LANTERN)
    st.set(17, 3, -2, LANTERN)
    return st


def facility_bank():
    """銀行: 0793 の石の台と白い壁、正面の柱廊と金の縁(お金を預ける所)。"""
    st = milfen_mansion('milfen_bank', W=16, D=14)
    for x in (1, 5, 11, 15):
        for y in range(0, 8):
            st.set(x, y, -2, S('quartz_pillar', axis='y'))
        st.set(x, 8, -2, GOLD)
    st.box(0, 8, -3, 16, 8, -1, S('smooth_quartz'))
    st.box(0, 9, -3, 16, 9, -3, S('gold_block'))
    st.box(2, 0, -4, 14, 0, -3, S('smooth_quartz_slab', type='bottom', waterlogged='false'))
    return st


def facility_inn():
    """宿屋: 0757 の赤い大屋根の館を大きく、正面に吊るし看板と樽。"""
    st = milfen_hall('milfen_inn', W=16, D=20)
    st.box(3, 4, -2, 3, 6, -2, SPRUCE)
    st.set(3, 6, -3, SPRUCE)
    st.set(3, 5, -3, S('oak_hanging_sign', rotation='8', attached='false', waterlogged='false'))
    for x in (1, 15):
        st.set(x, 1, -2, S('barrel', facing='up', open='false'))
    st.set(2, 1, -2, S('barrel', facing='north', open='false'))
    return st


def facility_shop():
    """店: 0757 の館を小さく、正面に色の日除けと木箱・樽。"""
    st = milfen_hall('milfen_shop', W=12, D=12)
    for x in range(-1, 14):
        st.set(x, 6, -2, S('red_wool') if x % 2 else S('white_wool'))
        st.set(x, 5, -3, slab('oak_slab', 'top') if x % 2 else S('white_carpet'))
    for x in (0, 12):
        for y in range(1, 6):
            st.set(x, y, -3, OAK_FENCE)
    for x in (2, 3, 9):
        st.set(x, 1, -2, S('barrel', facing='up', open='false'))
    st.set(10, 1, -2, S('composter', level='8'))
    return st


def facility_smithy():
    """鍛冶屋: 石の壁と暗い木の柱(0757 の作り)、黒い瓦の屋根、煙の出る石の煙突、軒下に金床と炉。"""
    st = Stamp('milfen_smithy')
    W, D = 14, 12
    frame_walls(st, 0, 0, W, D, 0, 6, S('stone_bricks'), axis('dark_oak_log', 'y'), floor_h=7, base=S('cobblestone'), window=S('iron_bars', east='true', west='true', north='false', south='false', waterlogged='false'), door_x=7)
    gable_roof(st, 0, W, 0, D, 7, 'deepslate_tile_stairs', S('deepslate_tiles'), trim=S('dark_oak_planks'), ridge_x=False, over=2)
    # 煙突(右の奥)
    for y in range(0, 17):
        st.box(10, y, 8, 12, y, 10, S('stone_bricks') if y < 15 else S('mud_bricks'))
    st.set(11, 17, 9, S('campfire', facing='north', lit='true', signal_fire='true', waterlogged='false'))
    # 軒下の作業場(正面の左)
    st.box(-1, 0, -4, 5, 0, -1, S('cobblestone'))
    for (x, z) in ((-1, -4), (5, -4)):
        for y in range(1, 6):
            st.set(x, y, z, axis('dark_oak_log', 'y'))
    st.box(-1, 6, -4, 5, 6, -1, S('dark_oak_slab', type='bottom', waterlogged='false'))
    st.set(1, 1, -2, S('anvil', facing='east'))
    st.set(3, 1, -2, S('blast_furnace', facing='north', lit='true'))
    st.set(4, 1, -2, S('grindstone', face='floor', facing='north'))
    st.set(0, 1, -3, S('lava_cauldron'))
    st.set(2, 5, -3, S('lantern', hanging='true', waterlogged='false'))
    return st

# ---- T1 牧場の町(参考 0795 の白壁と若草色の屋根の家、0794 の門の塔と門の家、0790 の水車小屋と沈んだ水路)

PLASTER = S('calcite')
TIMBER = S('spruce_planks')
POST = axis('stripped_spruce_log', 'y')
MINT = S('waxed_oxidized_cut_copper')
MINT2 = S('waxed_weathered_cut_copper')
COB = S('cobblestone')


def mint_at(x, y, z):
    """若草色の屋根のまだら(参考 0795: 銅の緑に、所々灰色の石と濃い緑)。"""
    h = (x * 73856093 ^ y * 19349663 ^ z * 83492791) & 0xffff
    return S('andesite') if h % 13 == 0 else (MINT2 if h % 4 == 0 else MINT)


def mint_mottle(st, x0, x1, z0, z1, y0, y1):
    """屋根の銅の階段の一部を、色違い(風化の度合い)へ替える。"""
    for (x, y, z), v in list(st.v.items()):
        if x0 <= x <= x1 and z0 <= z <= z1 and y0 <= y <= y1 and 'waxed_oxidized_cut_copper_stairs' in v:
            h = (x * 73856093 ^ y * 19349663 ^ z * 83492791) & 0xffff
            if h % 4 == 0:
                st.set(x, y, z, v.replace('waxed_oxidized', 'waxed_weathered'))


def flower_box(st, x0, x1, y, z, face='north'):
    """窓の下の花の箱(暗い木の半ブロックの上に、つつじの葉と花)。"""
    for x in range(x0, x1 + 1):
        st.set(x, y, z, S('spruce_trapdoor', facing=face, half='top', open='false', powered='false', waterlogged='false'))
        st.set(x, y + 1, z, S('flowering_azalea_leaves', distance='1', persistent='true', waterlogged='false') if x % 2 else S('azalea_leaves', distance='1', persistent='true', waterlogged='false'))


def ranch_cottage(name='ranch_cottage', W=15, D=11, seed=0):
    """参考 0795: 石の土台、白壁と木の柱、2 階建て、若草色の銅の切妻(棟は東西)、正面に妻 2 つ、玄関の庇、花の箱、石の煙突、前庭の柵。"""
    st = Stamp(name)
    frame_walls(st, 0, 0, W, D, 0, 9, PLASTER, POST, floor_h=5, base=COB, window=S('glass_pane'), door_x=W // 2 + 2)
    for x in range(0, W + 1):   # 2 階の床の帯(木)
        st.set(x, 5, 0, TIMBER)
        st.set(x, 5, D, TIMBER)
    top = gable_roof(st, 0, W, 0, D, 10, 'waxed_oxidized_cut_copper_stairs', PLASTER, trim=TIMBER, ridge_x=True, over=1)
    for x in range(-1, W + 2):
        st.set(x, top, D // 2, MINT)
    mint_mottle(st, -2, W + 2, -2, D + 2, 10, top + 1)
    # 正面の妻 2 つ(屋根から前へ出る)
    for gx in (2, W - 6):
        frame_walls(st, gx, -1, gx + 4, 3, 6, 11, PLASTER, POST, floor_h=6, window=S('glass_pane'))
        st.box(gx + 1, 7, -1, gx + 3, 9, -1, PLASTER)
        st.set(gx + 2, 8, -1, S('glass_pane'))
        gable_roof(st, gx, gx + 4, -1, 3, 12, 'waxed_oxidized_cut_copper_stairs', PLASTER, trim=TIMBER, ridge_x=False, over=1)
        st.set(gx + 2, 15, -2, LANTERN)
        flower_box(st, gx + 1, gx + 3, 6, -2)
    # 玄関の庇と柱
    dx = W // 2 + 2
    for x in (dx - 2, dx + 2):
        for y in range(1, 4):
            st.set(x, y, -2, OAK_FENCE if y < 3 else TIMBER)
    for x in range(dx - 3, dx + 4):
        st.set(x, 4, -2, stairs('waxed_oxidized_cut_copper_stairs', 'south'))
        st.set(x, 4, -1, MINT)
    st.box(dx - 1, 0, -3, dx + 1, 0, -2, slab('cobblestone_slab'))
    st.set(dx, 3, -1, S('lantern', hanging='true', waterlogged='false'))
    flower_box(st, 1, 4, 1, -1)
    # 石の煙突(右の奥)と煙
    for y in range(-1, top + 3):
        st.set(W - 2, y, D - 2, S('stone_bricks') if y % 3 else S('cobblestone'))
    st.set(W - 2, top + 3, D - 2, S('campfire', facing='north', lit='true', signal_fire='false', waterlogged='false'))
    # 前庭の柵(皮を剥いだ丸太の柱と灯り)。真ん中は門
    for x in range(-2, W + 3):
        if abs(x - dx) <= 1:
            continue
        post = x in (-2, W + 2) or (x - dx) % 4 == 0
        st.set(x, 1, -5, axis('stripped_oak_log', 'y') if post else OAK_FENCE)
        if post:
            st.set(x, 2, -5, S('oak_slab', type='bottom', waterlogged='false'))
    for z in range(-5, 0):
        for x in (-2, W + 2):
            st.setif(x, 1, z, OAK_FENCE)
    # 横の干し草と木
    st.box(W + 1, 1, D - 3, W + 2, 1, D - 1, S('hay_block', axis='y'))
    st.set(W + 2, 2, D - 2, S('hay_block', axis='x'))
    return st


def ranch_gate():
    """参考 0794: 左に石の塔(花の飾り窓、上に若草色の玉ねぎ屋根)、真ん中に石のアーチ(上に小さな屋根の並ぶ渡り)、右に木組みの家(段々の急な屋根)。
    道は z の向きにアーチの下を通る(x = −2〜2)。正面 = 北 = 町の外。"""
    st = Stamp('ranch_gate')
    STONE_W = S('stone_bricks')
    # 塔(x −11〜−4、z −3〜3)
    for y in range(-3, 20):
        for x in range(-11, -3):
            for z in range(-3, 4):
                edge = x in (-11, -4) or z in (-3, 3)
                if not edge:
                    st.set(x, y, z, AIR if y > 0 and y % 6 else S('spruce_planks'))
                    continue
                q = (x * 7 + y * 13 + z * 3) % 9
                st.set(x, y, z, S('cobblestone') if q == 0 else (S('mossy_stone_bricks') if q == 1 else (S('andesite') if q == 2 else STONE_W)))
    for y in (5, 11, 16):
        for x in (-8, -7):
            st.set(x, y, -3, S('glass_pane'))
            st.set(x, y + 1, -3, S('glass_pane'))
        flower_box(st, -9, -6, y - 1, -4)
    st.set(-7, 1, -3, S('spruce_door', facing='north', half='lower', hinge='left', open='false', powered='false'))
    st.set(-7, 2, -3, S('spruce_door', facing='north', half='upper', hinge='left', open='false', powered='false'))
    # 塔の上の張り出しと玉ねぎ屋根
    st.box(-12, 20, -4, -3, 20, 4, TIMBER)
    for x in range(-12, -2):
        for z in (-4, 4):
            st.set(x, 21, z, OAK_FENCE)
    for i in range(14):
        t = i / 13
        rr = 5.2 * (1.0 + 0.3 * math.sin(min(1.0, t * 2.2) * math.pi)) * (1 - t) ** 0.9
        st.disc(-7, 0.5, 22 + i, max(rr, 0.45), mint_at(-7, 22 + i, 0) if i % 3 else S('waxed_oxidized_copper'))
    for y in range(36, 40):
        st.set(-8, y, 0, S('cobblestone_wall', up='true', east='none', north='none', south='none', west='none', waterlogged='false') if y < 39 else S('lightning_rod', facing='up', powered='false', waterlogged='false'))
    # アーチ(x −3〜3、z −2〜2): 開口は高さ 5、上は渡り
    for x in range(-3, 4):
        for z in range(-2, 3):
            for y in range(-3, 9):
                hole = abs(x) <= 2 and 0 < y <= 4 + (1 if abs(x) <= 1 else 0)
                st.set(x, y, z, AIR if hole else STONE_W)
            st.set(x, 0, z, S('dirt_path'))
    for x in range(-3, 4):
        for z in (-2, 2):
            st.set(x, 9, z, OAK_FENCE)
        st.set(x, 10, 0, MINT)
        st.set(x, 10, -1, stairs('waxed_oxidized_cut_copper_stairs', 'south'))
        st.set(x, 10, 1, stairs('waxed_oxidized_cut_copper_stairs', 'north'))
    for x in (-3, 3):
        st.set(x, 11, -2, S('lantern', hanging='false', waterlogged='false'))
    # 右の木組みの家(x 4〜15、z −3〜9)と段々の急な屋根
    frame_walls(st, 4, -3, 15, 9, 0, 9, PLASTER, POST, floor_h=5, base=COB, window=S('glass_pane'), door_x=12)
    for i in range(8):
        y = 10 + i * 2
        a, b = 4 - 1 + i, 15 + 1 - i
        if a > b:
            break
        for x in range(a, b + 1):
            for z in range(-4, 11):
                edge = x in (a, b)
                if edge:
                    st.set(x, y, z, stairs('waxed_oxidized_cut_copper_stairs', 'east' if x == a else 'west'))
                    st.set(x, y + 1, z, mint_at(x, y + 1, z) if a + 1 <= b - 1 else MINT)
                elif i == 7 or x in (a + 1, b - 1):
                    st.set(x, y + 1, z, mint_at(x, y + 1, z))
        for x in range(a + 1, b):
            for z in (-3, 9):
                for yy in (y, y + 1):
                    st.set(x, yy, z, PLASTER if (x + yy) % 5 else POST)
    flower_box(st, 6, 9, 5, -4)
    # 家の前の段と庇
    st.box(10, 0, -6, 14, 0, -4, slab('cobblestone_slab'))
    for x in range(9, 16):
        st.set(x, 4, -5, stairs('waxed_oxidized_cut_copper_stairs', 'south'))
        st.set(x, 4, -4, MINT)
    for x in (9, 15):
        for y in range(1, 4):
            st.set(x, y, -5, OAK_FENCE)
    return st


def water_wheel(name='ranch_wheel', R=4):
    """水車(参考 0790): 輪は x と y の面(軸は z)。中心は y = 0。"""
    st = Stamp(name)
    for x in range(-R - 1, R + 2):
        for y in range(-R - 1, R + 2):
            d = math.hypot(x, y)
            if R - 0.6 <= d <= R + 0.5:
                for z in (-1, 1):
                    st.set(x, y, z, S('spruce_planks'))
            ang = math.atan2(y, x)
            k = ang / (math.pi / 4)
            if d <= R and abs(k - round(k)) * d * math.pi / 4 < 0.5:
                st.set(x, y, 0, axis('stripped_spruce_log', 'x' if abs(math.cos(ang)) > 0.7 else 'y'))
            if abs(d - R - 0.6) < 0.6 and abs(math.atan2(y, x) / (math.pi / 6) - round(math.atan2(y, x) / (math.pi / 6))) < 0.12:
                st.set(x, y, 0, S('spruce_slab', type='top', waterlogged='false'))
    for z in range(-2, 3):
        st.set(0, 0, z, axis('oak_log', 'z'))
    return st


def ranch_mill():
    """参考 0790 の水車小屋: 石の柱と木の壁、橙の屋根(屋根窓)、横の木の作業台と滑車の腕(鎖と滑車)。正面 = 北。水車は東(x の +)の水路に別に置く。"""
    st = Stamp('ranch_mill')
    W, D = 12, 10
    frame_walls(st, 0, 0, W, D, 0, 6, S('oak_planks'), S('stone_bricks'), floor_h=7, base=S('stone_bricks'), window=S('oak_trapdoor', facing='north', half='bottom', open='true', powered='false', waterlogged='false'), door_x=6)
    gable_roof(st, 0, W, 0, D, 7, 'acacia_stairs', S('acacia_planks'), trim=S('oak_planks'), ridge_x=False, over=2)
    for x in (3, 9):   # 屋根窓
        st.box(x - 1, 9, -1, x + 1, 11, 1, S('oak_planks'))
        st.set(x, 10, -1, S('glass_pane'))
        st.box(x - 2, 12, -1, x + 2, 12, 2, S('acacia_slab', type='bottom', waterlogged='false'))
    # 左の作業台(柱・梁・滑車の腕)
    st.box(-6, 0, -2, -1, 0, 6, S('stone_bricks'))
    for (x, z) in ((-6, -2), (-6, 6)):
        for y in range(1, 7):
            st.set(x, y, z, S('stone_bricks') if y < 3 else axis('oak_log', 'y'))
    for z in range(-2, 7):
        st.set(-6, 7, z, axis('oak_log', 'z'))
    for x in range(-6, 1):
        st.set(x, 7, 2, axis('oak_log', 'x'))
    st.set(-4, 6, 2, S('chain', axis='y', waterlogged='false'))
    st.set(-4, 5, 2, S('chain', axis='y', waterlogged='false'))
    st.set(-4, 4, 2, S('oak_fence'))
    st.set(-3, 1, 4, S('barrel', facing='up', open='false'))
    st.set(-4, 1, 4, S('barrel', facing='up', open='false'))
    st.set(-3, 2, 4, S('barrel', facing='north', open='false'))
    st.set(-2, 1, -1, S('smithing_table'))
    return st


def ranch_barn():
    """牧場の大きな納屋(参考 0790 の木と石の作り、橙の屋根)。正面の大扉は開いて、中に干し草。"""
    st = Stamp('ranch_barn')
    W, D = 16, 20
    frame_walls(st, 0, 0, W, D, 0, 8, S('spruce_planks'), axis('oak_log', 'y'), floor_h=9, base=S('cobblestone'), window=S('oak_trapdoor', facing='north', half='bottom', open='true', powered='false', waterlogged='false'))
    gable_roof(st, 0, W, 0, D, 9, 'acacia_stairs', S('acacia_planks'), trim=S('spruce_planks'), ridge_x=False, over=1)
    st.box(5, 1, 0, 11, 6, 0, AIR)   # 大扉の口
    for x in (4, 12):
        for y in range(1, 7):
            st.set(x, y, 0, axis('oak_log', 'y'))
    st.box(4, 7, 0, 12, 7, 0, axis('oak_log', 'x'))
    st.box(2, 1, 12, 14, 2, 18, S('hay_block', axis='y'))
    st.box(2, 3, 15, 14, 3, 18, S('hay_block', axis='x'))
    st.set(8, 10, -1, S('hay_block', axis='y'))
    st.set(8, 11, -1, LANTERN)
    return st

# ---- T2 石切り場の町(参考 0792 の石の館と塔、0770 の石の柱の木の家、0796 の段の上の館、0762 の段々の城壁の町と赤い屋根の塔)

def stone_at(x, y, z):
    """石の壁のまだら(参考 0792: 石煉瓦・丸石・安山岩・苔)。"""
    h = (x * 73856093 ^ y * 19349663 ^ z * 83492791) & 0xffff
    return [S('stone_bricks'), S('stone_bricks'), S('cobblestone'), S('andesite'), S('stone_bricks'), S('cracked_stone_bricks'), S('mossy_stone_bricks')][h % 7]


def slate_stair(f, half='bottom'):
    return stairs('deepslate_tile_stairs', f, half)


def stone_walls(st, x0, z0, x1, z1, y0, y1, floor_h=5, window=S('glass_pane')):
    for y in range(y0, y1 + 1):
        lvl = (y - y0) % floor_h
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if not (x in (x0, x1) or z in (z0, z1)):
                    st.set(x, y, z, AIR if lvl else S('spruce_planks'))
                    continue
                along = x - x0 if z in (z0, z1) else z - z0
                corner = x in (x0, x1) and z in (z0, z1)
                if not corner and lvl in (2, 3) and along % 4 == 2:
                    st.set(x, y, z, window)
                elif not corner and lvl == 4 and along % 4 in (1, 2, 3):
                    st.set(x, y, z, axis('spruce_log', 'x' if z in (z0, z1) else 'z') if along % 4 != 2 else S('spruce_planks'))
                else:
                    st.set(x, y, z, stone_at(x, y, z))
    st.box(x0, y0 - 4, z0, x1, y0 - 1, z1, S('cobblestone'))


def stepped_gable(st, xa, z0, z1, y0, face):
    """段々の妻(クロウステップ)。xa = 妻の壁の x、z0〜z1 = 幅、y0 = 軒の高さ。段ごとに石の半ブロックの笠と小さな尖り。"""
    w = z1 - z0
    half = w / 2
    cz = (z0 + z1) / 2
    for z in range(z0, z1 + 1):
        dz = abs(z - cz)
        top = y0 + int((half - dz) // 2) * 2 + 2
        for y in range(y0, top + 1):
            st.set(xa, y, z, stone_at(xa, y, z))
        st.set(xa, top + 1, z, slab('stone_brick_slab'))
    k = 0
    while k <= half:
        for zz in (int(cz - k), int(math.ceil(cz + k))):
            dz = abs(zz - cz)
            top = y0 + int((half - dz) // 2) * 2 + 2
            if int(half - dz) % 2 == 0:
                st.set(xa, top + 1, zz, S('cobblestone_wall', up='true', east='none', north='none', south='none', west='none', waterlogged='false'))
                st.set(xa, top + 2, zz, ROD)
        k += 2
    # 妻の窓(暗い木の格子)
    st.set(xa, y0 + 2, int(cz), S('spruce_trapdoor', facing=face, half='bottom', open='true', powered='false', waterlogged='false'))


def slate_roof(st, x0, x1, z0, z1, y0):
    """黒い瓦の切妻(棟は x の向き)。"""
    return gable_roof(st, x0, x1, z0, z1, y0, 'deepslate_tile_stairs', S('deepslate_tiles'), trim=None, ridge_x=True, over=1)


def quarry_hall():
    """参考 0792: 石の館(段々の妻・黒い瓦・屋根窓)、正面の真ん中に張り出しの棟、左奥に鐘楼の塔(木の柱の開いた階・黒い四角錐の屋根・赤い旗)、前庭の石の段と花壇。"""
    st = Stamp('quarry_hall')
    W, D = 26, 16
    stone_walls(st, 0, 0, W, D, 0, 9)
    top = slate_roof(st, -1, W + 1, 0, D, 10)
    stepped_gable(st, -1, 0, D, 10, 'west')
    stepped_gable(st, W + 1, 0, D, 10, 'east')
    for x in range(3, W - 2, 5):   # 屋根窓
        st.box(x, 11, -1, x + 2, 13, 0, stone_at(x, 12, 0))
        st.set(x + 1, 12, -1, S('glass_pane'))
        st.box(x - 1, 14, -2, x + 3, 14, 1, slab('deepslate_tile_slab'))
    # 正面の張り出し(x 9〜17、z −7〜0)と妻
    stone_walls(st, 9, -7, 17, 0, 0, 9)
    gable_roof(st, 9, 17, -7, 0, 10, 'deepslate_tile_stairs', S('deepslate_tiles'), ridge_x=False, over=1)
    for z in range(-7, 1):
        for x in range(10, 17):
            if st.get(x, 10, z) is None and z == -7:
                pass
    st.box(12, 1, -7, 14, 3, -7, AIR)
    st.set(13, 1, -7, S('spruce_door', facing='north', half='lower', hinge='left', open='false', powered='false'))
    st.set(13, 2, -7, S('spruce_door', facing='north', half='upper', hinge='left', open='false', powered='false'))
    st.box(11, 4, -8, 15, 4, -8, S('spruce_slab', type='bottom', waterlogged='false'))
    flower_box(st, 10, 11, 5, -8)
    flower_box(st, 15, 16, 5, -8)
    # 鐘楼の塔(左奥 x 0〜7、z 9〜16): 石の胴 → 木の柱の開いた階 → 黒い四角錐 → 旗
    for y in range(0, 22):
        for x in range(0, 8):
            for z in range(9, 17):
                if x in (0, 7) or z in (9, 16):
                    st.set(x, y, z, stone_at(x, y, z))
                else:
                    st.set(x, y, z, AIR if y % 7 else S('spruce_planks'))
    for x, z in ((3, 9), (4, 9)):
        for y in (12, 13, 14, 15):
            st.set(x, y, z, S('spruce_planks') if y in (12, 15) else S('glass_pane'))
    st.box(-1, 22, 8, 8, 22, 17, S('spruce_planks'))
    for (x, z) in ((-1, 8), (8, 8), (-1, 17), (8, 17), (3, 8), (4, 8), (3, 17), (4, 17)):
        for y in range(23, 27):
            st.set(x, y, z, axis('stripped_spruce_log', 'y'))
    for x in range(-1, 9):
        for z in (8, 17):
            st.setif(x, 23, z, OAK_FENCE)
    for z in range(8, 18):
        for x in (-1, 8):
            st.setif(x, 23, z, OAK_FENCE)
    st.set(3, 24, 12, S('bell', attachment='ceiling', facing='north', powered='false'))
    st.set(3, 25, 12, S('spruce_fence'))
    for i in range(9):
        a, b = -2 + i, 9 - i
        if a > b:
            break
        for x in range(a, b + 1):
            for z in range(7 + i, 18 - i + 1):
                if x in (a, b) or z in (7 + i, 18 - i) or i == 8:
                    st.set(x, 27 + i, z, S('deepslate_tiles') if (x + z + i) % 3 else S('polished_blackstone'))
    st.set(3, 36, 12, S('cobblestone_wall', up='true', east='none', north='none', south='none', west='none', waterlogged='false'))
    st.set(3, 37, 12, S('spruce_fence'))
    st.set(3, 38, 12, S('spruce_fence'))
    st.set(3, 39, 12, S('red_banner', rotation='0'))
    # 煙突(赤い煉瓦)
    for y in range(8, top + 3):
        st.set(W - 6, y, D - 3, S('bricks'))
    # 前庭(石の低い壁・花壇・段)
    for x in range(-3, W + 4):
        if abs(x - 13) <= 2:
            continue
        st.set(x, 0, -12, S('stone_bricks'))
        st.set(x, 1, -12, S('stone_brick_wall', up='true', east='low', north='none', south='none', west='low', waterlogged='false') if x % 4 else S('stone_bricks'))
        if x % 4 == 0:
            st.set(x, 2, -12, LANTERN)
    for x in list(range(1, 8)) + list(range(19, 26)):
        for z in range(-10, -8):
            st.set(x, 0, z, S('grass_block'))
            st.set(x, 1, z, S('rose_bush', half='lower') if (x + z) % 3 == 0 else S('azalea'))
    return st


def quarry_house(name='quarry_house', W=12, D=12):
    """参考 0770: 四隅に明るい石の太い柱、白い漆喰と木の梁の 2 階、平らな屋根と太い木の縁、正面の木の門の扉と橙の日除け、横の木の差し掛け、石の煙突。"""
    st = Stamp(name)
    PILL = S('stone_bricks')
    PILL2 = S('polished_andesite')
    st.box(-1, -4, -1, W + 1, -1, D + 1, S('cobblestone'))
    for y in range(0, 11):
        for x in range(0, W + 1):
            for z in range(0, D + 1):
                edge = x in (0, W) or z in (0, D)
                if not edge:
                    st.set(x, y, z, AIR if y not in (0, 5) else S('spruce_planks'))
                    continue
                along = x if z in (0, D) else z
                if y in (0, 5):
                    st.set(x, y, z, axis('stripped_spruce_log', 'x' if z in (0, D) else 'z') if y == 5 else S('stone_bricks'))
                elif along % 6 == 0:
                    st.set(x, y, z, axis('spruce_log', 'y'))
                elif y in (2, 3, 7, 8) and along % 6 in (2, 3, 4):
                    st.set(x, y, z, S('spruce_trapdoor', facing='north', half='bottom', open='true', powered='false', waterlogged='false') if y in (3, 8) else S('glass_pane'))
                else:
                    st.set(x, y, z, S('smooth_sandstone') if y < 5 else S('birch_planks'))
    # 四隅の太い柱(2×2、地面から屋根の縁まで。真ん中と上に木の帯)
    for (cx, cz) in ((-1, -1), (W, -1), (-1, D), (W, D)):
        for y in range(-1, 11):
            for dx in (0, 1):
                for dz in (0, 1):
                    st.set(cx + dx, y, cz + dz, axis('stripped_spruce_log', 'y') if y in (5, 10) else (PILL if (y + dx + dz) % 3 else PILL2))
    # 屋根(平ら): 太い木の縁と暗い木の床、角に箱
    for x in range(-2, W + 3):
        for z in range(-2, D + 3):
            edge = x in (-2, W + 2) or z in (-2, D + 2)
            st.set(x, 11, z, axis('spruce_log', 'x' if z in (-2, D + 2) else 'z') if edge else S('dark_oak_planks'))
            if not edge and (x + z) % 5 == 0:
                st.set(x, 11, z, S('packed_mud'))
    for (cx, cz) in ((-2, -2), (W + 1, -2), (-2, D + 1), (W + 1, D + 1)):
        st.box(cx, 12, cz, cx + 1, 12, cz + 1, S('dark_oak_planks'))
    for y in range(9, 15):
        st.box(W // 2 - 1, y, D - 3, W // 2, y, D - 2, S('stone_bricks') if y < 14 else S('polished_andesite'))
    # 正面の扉(木の門構え)と日除け
    m = W // 2
    st.box(m - 2, 0, -1, m + 2, 4, -1, S('spruce_planks'))
    st.box(m - 1, 1, -1, m + 1, 3, -1, AIR)
    st.set(m, 1, 0, S('spruce_door', facing='north', half='lower', hinge='left', open='false', powered='false'))
    st.set(m, 2, 0, S('spruce_door', facing='north', half='upper', hinge='left', open='false', powered='false'))
    st.box(m - 2, 0, -3, m + 2, 0, -2, S('stone_brick_slab', type='bottom', waterlogged='false'))
    for x0 in (1, W - 3):
        for x in range(x0, x0 + 3):
            st.set(x, 4, -1, stairs('acacia_stairs', 'south'))
    for x in (m - 2, m + 2):
        st.set(x, 3, -2, S('lantern', hanging='false', waterlogged='false'))
    # 横の差し掛け(東): 木の柱と板の屋根
    for z in range(0, D + 1):
        for i, x in enumerate(range(W + 1, W + 6)):
            st.set(x, 6 - i, z, stairs('spruce_stairs', 'west'))
    for z in (0, D):
        for y in range(0, 3):
            st.set(W + 5, y, z, axis('spruce_log', 'y'))
    st.set(W + 2, 0, 3, S('barrel', facing='up', open='false'))
    st.set(W + 3, 0, 3, S('barrel', facing='up', open='false'))
    return st


def quarry_mansion():
    """参考 0796: 石の高い土台(柱の並ぶ窪み)の上に、白い漆喰と赤い煉瓦と木の 2 階、黒い瓦の長い屋根と屋根窓、真ん中に白い塔と尖り、正面の木の大階段。"""
    st = Stamp('quarry_mansion')
    W, D = 30, 12
    # 土台(y 0〜4、石と柱の窪み)
    for y in range(0, 5):
        for x in range(0, W + 1):
            for z in range(0, D + 1):
                edge = x in (0, W) or z in (0, D)
                if not edge:
                    st.set(x, y, z, S('cobblestone') if y < 4 else S('spruce_planks'))
                    continue
                along = x if z in (0, D) else z
                st.set(x, y, z, S('stone_bricks') if along % 5 == 0 or y in (0, 4) else (S('cobbled_deepslate') if y < 3 else S('andesite')))
    st.box(-1, -4, -1, W + 1, -1, D + 1, S('cobblestone'))
    # 2 階(y 5〜11)
    for y in range(5, 12):
        for x in range(1, W):
            for z in range(1, D):
                edge = x in (1, W - 1) or z in (1, D - 1)
                if not edge:
                    st.set(x, y, z, AIR if y != 5 else S('spruce_planks'))
                    continue
                along = x if z in (1, D - 1) else z
                if along % 5 == 1:
                    st.set(x, y, z, axis('spruce_log', 'y'))
                elif y in (7, 8) and along % 5 == 3:
                    st.set(x, y, z, S('glass_pane'))
                elif y == 11:
                    st.set(x, y, z, axis('stripped_spruce_log', 'x' if z in (1, D - 1) else 'z'))
                else:
                    st.set(x, y, z, S('bricks') if (along // 5) % 3 == 1 else S('white_terracotta'))
    # 前の回廊(木の柱と柵)
    for x in range(0, W + 1):
        st.set(x, 5, -1, S('spruce_slab', type='top', waterlogged='false'))
        st.set(x, 6, -1, OAK_FENCE if x % 5 else axis('spruce_log', 'y'))
        if x % 5 == 0:
            for y in range(6, 11):
                st.set(x, y, -1, axis('spruce_log', 'y'))
    slate_roof(st, 0, W, -2, D, 12)
    for x in (6, 24):
        st.box(x - 1, 13, -2, x + 1, 15, -1, S('spruce_planks'))
        st.set(x, 14, -2, S('glass_pane'))
        st.box(x - 1, 16, -3, x + 1, 16, -1, slab('deepslate_tile_slab'))
    # 真ん中の白い塔
    m = W // 2
    for y in range(5, 24):
        for x in range(m - 3, m + 4):
            for z in range(-3, 4):
                if x in (m - 3, m + 3) or z in (-3, 3):
                    st.set(x, y, z, S('calcite') if 8 <= y <= 18 and abs(x - m) < 3 else (S('cobbled_deepslate') if y >= 19 else S('stone_bricks')))
    st.box(m - 1, 6, -3, m + 1, 9, -3, S('glass'))
    st.box(m - 1, 10, -3, m + 1, 10, -3, S('spruce_planks'))
    st.set(m, 15, -3, S('red_terracotta'))
    for d in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        st.set(m + d[0], 15 + d[1], -3, S('spruce_planks'))
    for i in range(5):
        st.box(m - 3 + i, 24 + i, -3 + i, m + 3 - i, 24 + i, 3 - i, S('deepslate_tiles'))
    for y in range(29, 33):
        st.set(m, y, 0, S('cobblestone_wall', up='true', east='none', north='none', south='none', west='none', waterlogged='false'))
    st.set(m, 33, 0, ROD)
    for x in (m - 9, m + 9):   # 両脇の小さな煙突
        st.box(x, 15, 4, x + 1, 19, 5, S('stone_bricks'))
        st.box(x, 20, 4, x + 1, 20, 5, slab('deepslate_tile_slab'))
    # 正面の木の大階段(土台の上の回廊へ)
    for i in range(6):
        st.box(m - 1, i, -2 - (5 - i), m + 1, i, -2 - (5 - i), stairs('spruce_stairs', 'south'))
        for x in (m - 2, m + 2):
            st.set(x, i + 1, -2 - (5 - i), S('spruce_fence'))
    st.box(m - 1, 5, -2, m + 1, 5, -2, S('spruce_planks'))
    st.set(m, 6, 1, S('spruce_door', facing='north', half='lower', hinge='left', open='false', powered='false'))
    st.set(m, 7, 1, S('spruce_door', facing='north', half='upper', hinge='left', open='false', powered='false'))
    return st


def quarry_tower(name='quarry_tower'):
    """参考 0762: 城壁の塔(石の胴・上に張り出しの狭間・赤い急な屋根と尖り・橙の旗)。中心 = (0, 0)、y 0 = 地面。"""
    st = Stamp(name)
    for y in range(-3, 14):
        for x in range(-3, 4):
            for z in range(-3, 4):
                if abs(x) == 3 or abs(z) == 3:
                    st.set(x, y, z, stone_at(x, y, z))
                else:
                    st.set(x, y, z, AIR if y > 0 and y % 6 else S('spruce_planks'))
    for y in (4, 9):
        for (x, z) in ((0, -3), (0, 3), (-3, 0), (3, 0)):
            st.set(x, y, z, S('glass_pane'))
            st.set(x, y + 1, z, S('glass_pane'))
    st.box(-4, 14, -4, 4, 14, 4, S('stone_bricks'))
    for x in range(-4, 5):
        for z in range(-4, 5):
            if abs(x) == 4 or abs(z) == 4:
                st.set(x, 15, z, S('stone_bricks') if (x + z) % 2 == 0 else AIR)
    st.box(-2, 15, -2, 2, 17, 2, S('stone_bricks'))
    for i in range(10):
        r = 3.6 * (1 - i / 10) ** 1.1
        st.disc(0.5, 0.5, 18 + i, max(r, 0.45), S('red_nether_bricks') if i % 3 else S('nether_bricks'))
    st.set(0, 28, 0, S('cobblestone_wall', up='true', east='none', north='none', south='none', west='none', waterlogged='false'))
    st.set(0, 29, 0, S('spruce_fence'))
    st.set(0, 30, 0, S('orange_banner', rotation='0'))
    return st

# ---- リーフェの村(V1 漁村 = 0737、V2 灯台の村 = 0797、V3 渡し場の村 = 0789・0791・0761、V4 葦の村 = 0737 の小屋、V5 花畑と養蜂の村 = 0759・0769・0768)

def rock_at(x, y, z):
    """岩の小山(参考 0737: 丸石・苔の丸石・石・苔)。"""
    h = (x * 73856093 ^ y * 19349663 ^ z * 83492791) & 0xffff
    return [S('cobblestone'), S('mossy_cobblestone'), S('stone'), S('moss_block'), S('andesite'), S('mossy_cobblestone')][h % 6]


def patina_at(x, y, z):
    """石の屋根に緑青の斑(参考 0737: 石煉瓦の屋根の縁と所々が銅の緑)。"""
    h = (x * 73856093 ^ y * 19349663 ^ z * 83492791) & 0xffff
    return S('waxed_oxidized_copper') if h % 5 == 0 else (S('stone_bricks') if h % 3 else S('cracked_stone_bricks'))


def steep_roof(st, x0, x1, z0, z1, y0, body_at, edge_s, ridge_x=True, over=1, rise=2):
    """急な切妻(1 列につき rise 段上がる)。面は body_at(x, y, z)、軒の縁は edge_s。妻の壁は漆喰。"""
    if ridge_x:
        lo, hi = z0 - over, z1 + over
        half = (hi - lo) / 2
        for x in range(x0 - over, x1 + over + 1):
            for z in range(lo, hi + 1):
                d = min(z - lo, hi - z)
                ytop = y0 + int(d * rise)
                for y in range(ytop - rise + 1 if d > 0 else ytop, ytop + 1):
                    st.set(x, y, z, edge_s if d == 0 else body_at(x, y, z))
                if x in (x0, x1):
                    for y in range(y0, ytop - rise + 1):
                        st.set(x, y, z, PLASTER if (x + y + z) % 6 else POST)
        return y0 + int(half * rise)
    lo, hi = x0 - over, x1 + over
    half = (hi - lo) / 2
    for z in range(z0 - over, z1 + over + 1):
        for x in range(lo, hi + 1):
            d = min(x - lo, hi - x)
            ytop = y0 + int(d * rise)
            for y in range(ytop - rise + 1 if d > 0 else ytop, ytop + 1):
                st.set(x, y, z, edge_s if d == 0 else body_at(x, y, z))
            if z in (z0, z1):
                for y in range(y0, ytop - rise + 1):
                    st.set(x, y, z, PLASTER if (x + y + z) % 6 else POST)
    return y0 + int(half * rise)


def fisher_house():
    """参考 0737: 岩の小山の上の家。石の柱の脚、木の床と 2 階建て(下は砂岩と木、上は白い漆喰と木)、
    急な石の屋根に緑青、尖りの塔 3、右に銅の屋根の付いた張り出しの甲板と滑車の腕と鎖、左に下りる長い木の階段。正面 = 北。y −1 = 水面(桟橋)、床は y 4。"""
    st = Stamp('fisher_house')
    # 岩の小山(水の底から床の下まで)
    for y in range(-6, 3):
        r = 9.5 - max(0, y) * 1.2
        st.disc(6.5, 6.5, y, r, rock_at)
    # 石の脚(床の四隅と真ん中)
    for (x, z) in ((-3, -3), (16, -3), (-3, 16), (16, 16), (6, -3)):
        for y in range(-6, 4):
            st.set(x, y, z, S('stone_bricks') if y % 3 else S('polished_andesite'))
    # 床の台(y 4)
    st.box(-3, 4, -3, 16, 4, 16, S('spruce_planks'))
    for x in range(-3, 17):
        for z in (-3, 16):
            if not (z == -3 and 3 <= x <= 7):   # 正面の扉の前は開ける
                st.set(x, 5, z, S('spruce_fence'))
    # 1 階(y 5〜9: 砂岩と木の柱、扉は正面)
    frame_walls(st, 0, 0, 13, 13, 5, 9, S('smooth_sandstone'), POST, floor_h=5, base=S('spruce_planks'), window=S('glass_pane'), door_x=5)
    # 2 階(y 10〜14: 白い漆喰と木、少し張り出す)
    frame_walls(st, -1, -1, 14, 14, 10, 14, PLASTER, POST, floor_h=5, base=S('spruce_planks'), window=S('cyan_stained_glass_pane'))
    for x in range(-2, 16):
        st.set(x, 10, -2, stairs('spruce_stairs', 'north', 'top'))
    # 急な石の屋根(棟は x の向き)と緑青
    top = steep_roof(st, -1, 14, -1, 14, 15, patina_at, S('waxed_oxidized_cut_copper'), ridge_x=True, over=2, rise=2)
    for x in range(-3, 17):
        st.set(x, top + 1, 6, S('stone_bricks'))
        st.set(x, top + 1, 7, S('stone_bricks'))
    # 尖りの塔(左の妻の上と、右の奥 2 本)
    for (x, z, h) in ((-1, 6, 7), (12, 3, 5), (12, 10, 5)):
        base = top - 4 if x < 0 else top - 2
        for y in range(base, base + h):
            st.set(x, y, z, S('stone_bricks') if y < base + h - 2 else S('cobblestone_wall', up='true', east='none', north='none', south='none', west='none', waterlogged='false'))
        st.set(x, base + h, z, ROD)
    # 屋根窓(正面)
    st.box(9, 17, -3, 12, 20, -1, S('spruce_planks'))
    st.box(10, 18, -3, 11, 19, -3, S('glass_pane'))
    st.box(8, 21, -4, 13, 21, -1, S('waxed_oxidized_cut_copper_slab', type='bottom', waterlogged='false'))
    # 右の張り出しの甲板(x 17〜27、z −2〜10)と銅の屋根、滑車の腕と鎖
    st.box(17, 4, -2, 27, 4, 10, S('spruce_planks'))
    for x in range(17, 28):
        for z in (-2, 10):
            st.set(x, 5, z, S('spruce_fence'))
    for (x, z) in ((17, -2), (22, -2), (27, -2), (17, 10), (22, 10), (27, 10)):
        for y in range(-6, 4):
            st.set(x, y, z, S('stone_bricks') if y < 0 else axis('spruce_log', 'y'))
        for y in range(5, 10):
            st.set(x, y, z, axis('stripped_spruce_log', 'y'))
    for x in range(16, 29):
        for z in range(-3, 12):
            st.set(x, 10, z, S('waxed_oxidized_cut_copper_slab', type='bottom', waterlogged='false') if z in (-3, 11) else S('waxed_oxidized_cut_copper'))
    for x in range(28, 33):
        st.set(x, 10, 4, axis('spruce_log', 'x'))
    for y in range(-1, 10):
        st.set(32, y, 4, S('chain', axis='y', waterlogged='false'))
    st.set(32, -2, 4, S('spruce_trapdoor', facing='north', half='bottom', open='false', powered='false', waterlogged='false'))
    # 左に下りる木の階段(正面の左の角から水面の桟橋へ。y −1 = 水面)
    for i in range(5):
        st.box(-4 - i, 4 - i, 0, -4 - i, 4 - i, 2, stairs('spruce_stairs', 'east'))
        st.set(-4 - i, 5 - i, -1, S('spruce_fence'))
    st.box(-12, -1, -2, -9, -1, 4, S('spruce_planks'))
    for (x, z) in ((-12, -2), (-12, 4), (-9, -2), (-9, 4)):
        for y in range(-6, -1):
            st.set(x, y, z, axis('spruce_log', 'y'))
    st.set(-12, 0, 4, LANTERN)
    return st


def reed_hut(name='reed_hut', W=7, D=7):
    """参考 0737 の小屋の形: 木の杭の上の木の小屋、急な石と緑青の屋根、前の小さな桟橋。y 0 = 床。"""
    st = Stamp(name)
    for (x, z) in ((0, 0), (W, 0), (0, D), (W, D), (W // 2, -3)):
        for y in range(-6, 0):
            st.set(x, y, z, axis('spruce_log', 'y'))
    st.box(-1, 0, -3, W + 1, 0, D + 1, S('spruce_planks'))
    frame_walls(st, 0, 0, W, D, 1, 5, S('spruce_planks') if 'reed' in name else PLASTER, POST, floor_h=5, base=S('spruce_planks'), window=S('glass_pane'), door_x=W // 2)
    st.box(0, -4, 0, W, -1, D, AIR)
    for (x, z) in ((0, 0), (W, 0), (0, D), (W, D)):
        for y in range(-6, 0):
            st.set(x, y, z, axis('spruce_log', 'y'))
    steep_roof(st, 0, W, 0, D, 6, patina_at if 'reed' not in name else (lambda x, y, z: S('hay_block', axis='y') if (x + y + z) % 4 else S('stripped_spruce_wood', axis='y')),
               S('waxed_oxidized_cut_copper') if 'reed' not in name else S('spruce_slab', type='bottom', waterlogged='false'), ridge_x=False, over=1, rise=2)
    for x in range(-1, W + 2):
        st.set(x, 1, -3, S('spruce_fence') if x in (-1, W + 1) else None)
    st.set(-1, 2, -3, LANTERN)
    st.set(W + 1, 1, D + 1, S('barrel', facing='up', open='false'))
    return st


def lighthouse():
    """参考 0797: 左に岩の柱の上の丸い塔(白い漆喰と木の灯室、若草色の尖り屋根と十字の飾り)= 灯台、右に岩の台の上の背の高い木組みの家(若草色の急な屋根)、
    間に屋根付きの渡り廊下。下は道がくぐる。正面 = 北。灯台の灯は海の灯籠。"""
    st = Stamp('lighthouse')
    # 左の岩の柱(中心 (0, 0)、半径 4.5、高さ 16)
    for y in range(-3, 17):
        r = 4.8 - (0.6 if y > 12 else 0)
        st.disc(0.5, 0.5, y, r, stone_at)
    for y in range(1, 15, 5):
        st.set(-4, y, 0, S('glass_pane'))
    # 灯室(白い漆喰と木の柱、窓の輪)と回廊
    st.disc(0.5, 0.5, 17, 6.2, S('spruce_planks'))
    st.disc(0.5, 0.5, 18, 6.2, S('spruce_fence'), hollow=True, ring=0.9)
    for y in range(18, 25):
        for k in range(12):
            a = k * math.pi / 6
            x, z = math.floor(0.5 + 4.6 * math.cos(a)), math.floor(0.5 + 4.6 * math.sin(a))
            st.set(x, y, z, POST if k % 2 == 0 else (S('glass') if 19 <= y <= 22 else PLASTER))
        st.disc(0.5, 0.5, y, 3.6, AIR)
    for y in range(18, 23):
        st.set(0, y, 0, S('sea_lantern') if y >= 20 else S('stripped_spruce_log', axis='y'))
    st.disc(0.5, 0.5, 25, 6.0, S('spruce_planks'))
    for i in range(16):
        r = 5.6 * (1 - i / 16) ** 1.2
        st.disc(0.5, 0.5, 26 + i, max(r, 0.45), mint_at(0, 26 + i, 0))
    st.set(0, 42, 0, S('spruce_fence'))
    st.set(0, 43, 0, S('spruce_fence'))
    st.set(-1, 43, 0, S('spruce_fence'))
    st.set(1, 43, 0, S('spruce_fence'))
    st.set(0, 44, 0, S('spruce_fence'))
    # 右の岩の台(x 14〜26、z −6〜6)と石の外階段
    for y in range(-3, 13):
        for x in range(14, 27):
            for z in range(-6, 7):
                edge = x in (14, 26) or z in (-6, 6)
                if edge or y < 12:
                    st.set(x, y, z, stone_at(x, y, z) if edge else (S('cobblestone') if y < 12 else S('spruce_planks')))
    for i in range(12):
        st.set(27 + (i // 6), i, 6 - (i % 6) * 2, None)
        st.box(27, i, 6 - i, 28, i, 6 - i, stairs('stone_brick_stairs', 'north'))
    # 木組みの家(台の上、x 15〜25、z −5〜5、2 階 + 屋根)
    frame_walls(st, 15, -5, 25, 5, 13, 22, PLASTER, axis('dark_oak_log', 'y'), floor_h=5, base=S('dark_oak_planks'), window=S('glass_pane'), door_x=20)
    for x in range(14, 27):
        st.set(x, 18, -6, stairs('dark_oak_stairs', 'north', 'top'))
        st.set(x, 18, 6, stairs('dark_oak_stairs', 'south', 'top'))
    flower_box(st, 16, 19, 18, -7)
    flower_box(st, 21, 24, 18, -7)
    top = steep_roof(st, 15, 25, -5, 5, 23, mint_at, S('dark_oak_planks'), ridge_x=False, over=1, rise=2)
    for x in (17, 23):
        st.set(x, top - 2, -5, LANTERN)
    # 渡り廊下(x 6〜13、z −2〜2、床 y 14、屋根 y 19)
    for x in range(5, 15):
        for z in range(-2, 3):
            st.set(x, 14, z, S('spruce_planks'))
            if z in (-2, 2):
                for y in range(15, 19):
                    st.set(x, y, z, POST if x % 3 == 0 else (S('glass_pane') if y in (16, 17) else PLASTER))
            st.set(x, 19, z, stairs('waxed_oxidized_cut_copper_stairs', 'south' if z < 0 else 'north') if z != 0 else MINT)
        st.set(x, 13, 0, axis('dark_oak_log', 'x'))
    for x in (6, 9, 12):
        st.set(x, 12, 0, S('chain', axis='y', waterlogged='false'))
        st.set(x, 11, 0, LANTERN)
    return st


def orange_house(name='orange_house', W=11, D=9, tall=False):
    """参考 0791・0789: 石の 1 階と木組みの 2 階、橙の屋根(急な切妻、高い家は尖る)、石の煙突。"""
    st = Stamp(name)
    frame_walls(st, 0, 0, W, D, 0, 4, S('stone_bricks'), axis('spruce_log', 'y'), floor_h=5, base=S('cobblestone'), window=S('glass_pane'), door_x=W // 2)
    frame_walls(st, 0, 0, W, D, 5, 8 if not tall else 12, S('white_terracotta'), axis('spruce_log', 'y'), floor_h=4, window=S('glass_pane'))
    st.box(0, 0, 0, W, -4, D, S('cobblestone'))
    ytop = 9 if not tall else 13
    steep_roof(st, 0, W, 0, D, ytop, lambda x, y, z: S('acacia_planks') if (x * 7 + y * 3 + z) % 9 else S('orange_terracotta'), S('stripped_acacia_log', axis='x'), ridge_x=True, over=1, rise=2 if not tall else 3)
    for y in range(0, ytop + D + 4):
        st.set(W - 2, y, D - 1, S('stone_bricks') if y % 4 else S('cobblestone'))
    st.set(W - 2, ytop + D + 4, D - 1, S('campfire', facing='north', lit='true', signal_fire='false', waterlogged='false'))
    st.set(W // 2 - 2, 3, -1, S('lantern', hanging='false', waterlogged='false'))
    return st


def red_mill():
    """参考 0761: 石の 1 階と白壁と木の 2 階、赤い急な屋根と屋根窓、高い石の煙突、川側(東 = x の +)に水車の軸受け。"""
    st = Stamp('red_mill')
    W, D = 13, 10
    frame_walls(st, 0, 0, W, D, 0, 4, S('stone_bricks'), axis('spruce_log', 'y'), floor_h=5, base=S('cobblestone'), window=S('glass_pane'), door_x=4)
    frame_walls(st, -1, -1, W + 1, D + 1, 5, 9, S('white_terracotta'), axis('spruce_log', 'y'), floor_h=5, window=S('glass_pane'))
    st.box(0, -4, 0, W, -1, D, S('cobblestone'))
    top = steep_roof(st, -1, W + 1, -1, D + 1, 10, lambda x, y, z: S('red_terracotta') if (x + 2 * y + z) % 7 else S('red_nether_bricks'), S('mangrove_planks'), ridge_x=True, over=1, rise=2)
    for x in (3, 9):
        st.box(x - 1, 12, -3, x + 1, 14, -1, S('white_terracotta'))
        st.set(x, 13, -3, S('glass_pane'))
        st.box(x - 1, 15, -3, x + 1, 15, 0, S('mangrove_slab', type='bottom', waterlogged='false'))
    for y in range(0, top + 5):
        st.set(1, y, D - 1, S('stone_bricks') if y % 5 else S('andesite'))
    st.set(1, top + 5, D - 1, S('cobblestone_wall', up='true', east='none', north='none', south='none', west='none', waterlogged='false'))
    for z in range(3, 7):   # 軸受け
        st.set(W + 1, 3, z, S('stone_bricks'))
    flower_box(st, 1, 3, 5, -2)
    flower_box(st, 7, 9, 5, -2)
    return st


def wagon():
    """参考 0789: 白い幌の荷馬車(木の台・車輪・幌)。"""
    st = Stamp('wagon')
    st.box(0, 1, 0, 3, 1, 6, S('spruce_planks'))
    for (x, z) in ((-1, 1), (4, 1), (-1, 5), (4, 5)):
        st.set(x, 1, z, S('spruce_trapdoor', facing='east' if x > 0 else 'west', half='bottom', open='true', powered='false', waterlogged='false'))
    for z in range(0, 7):
        for (x, y) in ((0, 2), (3, 2), (0, 3), (3, 3), (1, 4), (2, 4)):
            st.set(x, y, z, S('white_wool'))
    st.box(1, 2, 6, 2, 3, 6, S('white_wool'))
    for i in range(3):
        st.set(1, 1, -1 - i, S('spruce_fence'))
    st.set(1, 2, 2, S('barrel', facing='up', open='false'))
    return st


def granite_at(x, y, z):
    """参考 0769・0768 の屋根: 赤茶の花柄の瓦(花崗岩とテラコッタ)。"""
    h = (x * 73856093 ^ y * 19349663 ^ z * 83492791) & 0xffff
    return S('polished_granite') if h % 3 else S('terracotta')


def bee_house(name='bee_house', W=13, D=9, stone=False):
    """参考 0769(白壁と木)・0768(丸石の 1 階): 木の柱と梁、2 階の床の張り出し、花の箱、赤茶の花柄の屋根、石の煙突、横の木の差し掛け。"""
    st = Stamp(name)
    frame_walls(st, 0, 0, W, D, 0, 4, S('cobblestone') if stone else S('spruce_planks'), axis('spruce_log', 'y'), floor_h=5, base=S('cobblestone'), window=S('glass_pane'), door_x=W // 2)
    frame_walls(st, 0, 0, W, D, 5, 8, S('calcite'), axis('spruce_log', 'y'), floor_h=4, window=S('glass_pane'))
    for x in range(-1, W + 2):
        st.set(x, 5, -1, S('spruce_slab', type='top', waterlogged='false'))
    flower_box(st, 1, 4, 6, -2)
    flower_box(st, W - 4, W - 1, 6, -2)
    steep_roof(st, 0, W, 0, D, 9, lambda x, y, z: granite_at(x, y, z), S('granite_slab', type='bottom', waterlogged='false'), ridge_x=True, over=2, rise=1)
    for y in range(0, 17):
        st.set(2, y, D - 1, S('cobblestone') if y % 3 else S('stone'))
    # 横の差し掛け(東)
    for z in range(0, D + 1):
        for i, x in enumerate(range(W + 1, W + 5)):
            st.set(x, 6 - i, z, stairs('spruce_stairs', 'west'))
    st.set(W + 2, 1, 2, S('beehive', facing='north', honey_level='5'))
    st.set(W + 2, 1, 4, S('beehive', facing='north', honey_level='5'))
    st.set(W + 3, 1, 3, S('barrel', facing='up', open='false'))
    return st


def greenhouse_house():
    """参考 0759: 石の土台(下に小川を通すアーチ)、砂岩と木の 2 階建て、赤い屋根がいくつも重なり、真ん中に蔦の絡む石の柱、上に木の骨とガラスの温室の丸屋根、横に木の露台。"""
    st = Stamp('greenhouse_house')
    W, D = 18, 14
    # 石の土台(y 0〜3)と左のアーチ
    for y in range(0, 4):
        for x in range(0, W + 1):
            for z in range(0, D + 1):
                st.set(x, y, z, stone_at(x, y, z) if (x in (0, W) or z in (0, D) or y in (0, 3)) else AIR)
    st.box(1, 0, -1, 3, 2, D + 1, AIR)
    st.box(1, 0, 0, 3, 0, D, S('water'))
    st.box(1, 3, -1, 3, 3, -1, S('iron_bars', east='true', west='true', north='false', south='false', waterlogged='false'))
    # 2 階建て(y 4〜13)
    frame_walls(st, 1, 1, W - 1, D - 1, 4, 13, S('smooth_sandstone'), axis('spruce_log', 'y'), floor_h=5, base=S('spruce_planks'), window=S('glass_pane'), door_x=W // 2 + 2)
    # 重なる赤い屋根(左の大きな切妻・右の低い切妻・前の小さな庇)
    red = lambda x, y, z: S('red_terracotta') if (x + y * 2 + z) % 6 else S('red_nether_bricks')
    steep_roof(st, 1, 9, 1, D - 1, 14, red, S('mangrove_planks'), ridge_x=False, over=2, rise=1)
    steep_roof(st, 10, W - 1, 1, D - 1, 12, red, S('mangrove_planks'), ridge_x=False, over=1, rise=1)
    for x in range(W // 2 - 2, W // 2 + 6):
        st.set(x, 8, -1, stairs('mangrove_stairs', 'south'))
        st.set(x, 8, 0, S('mangrove_planks'))
    # 真ん中の石の柱と蔦
    for y in range(4, 26):
        for x in range(8, 11):
            for z in range(5, 8):
                st.set(x, y, z, S('stone_bricks') if (x + y + z) % 4 else S('moss_block'))
    # 温室(柱の上、木の骨とガラス、丸屋根)
    st.disc(9.5, 6.5, 26, 6.0, S('spruce_planks'))
    for y in range(27, 32):
        for k in range(16):
            a = k * math.pi / 8
            x, z = math.floor(9.5 + 5.5 * math.cos(a)), math.floor(6.5 + 5.5 * math.sin(a))
            st.set(x, y, z, axis('stripped_spruce_log', 'y') if k % 2 == 0 else S('glass'))
        st.disc(9.5, 6.5, y, 4.6, AIR)
    st.dome(9.5, 6.5, 32, 5.5, S('glass'), ribs=8, rib_s=S('spruce_planks'), squash=0.8)
    for (x, z) in ((7, 4), (12, 9), (8, 9)):
        st.set(x, 27, z, S('azalea'))
    # 右の露台(柵)と灯り
    st.box(W, 9, 0, W + 4, 9, D, S('spruce_planks'))
    for z in range(0, D + 1):
        st.set(W + 4, 10, z, S('spruce_fence'))
    for (x, z) in ((W + 4, 0), (W + 4, D)):
        for y in range(4, 9):
            st.set(x, y, z, axis('spruce_log', 'y'))
    st.set(W + 4, 11, 0, LANTERN)
    # 正面の石段と花
    for i in range(4):
        st.box(W // 2, i, -1 - (3 - i), W // 2 + 3, i, -1 - (3 - i), stairs('stone_brick_stairs', 'north'))
    st.set(W, 1, -2, S('beehive', facing='north', honey_level='5'))
    return st


BUILDS = {
    'milfen_castle': milfen_castle,
    'milfen_house': lambda: milfen_house(False),
    'milfen_house_turret': lambda: milfen_house(True),
    'milfen_mansion': milfen_mansion,
    'milfen_hall': milfen_hall,
    'statue_eagle': lambda: scaled(statue_eagle(), 'statue_eagle'),
    'statue_angel': lambda: scaled(statue_angel(), 'statue_angel'),
    'statue_deer': lambda: scaled(statue_deer(), 'statue_deer'),
    'statue_griffon': lambda: scaled(statue_griffon(), 'statue_griffon'),
    'milfen_ship': ship,
    'milfen_gazebo': gazebo,
    'tree_round_a': lambda: tree_round('tree_round_a', 11, 7, 4.6),
    'tree_round_b': lambda: tree_round('tree_round_b', 23, 5, 3.4, 'jungle', 'jungle_log'),
    'tree_spruce': lambda: tree_spruce('tree_spruce', 7, 15),
    'milfen_guild': facility_guild,
    'milfen_bank': facility_bank,
    'milfen_inn': facility_inn,
    'milfen_shop': facility_shop,
    'milfen_smithy': facility_smithy,
    'ranch_cottage': ranch_cottage,
    'ranch_cottage_small': lambda: ranch_cottage('ranch_cottage_small', W=11, D=9),
    'ranch_gate': ranch_gate,
    'ranch_wheel': water_wheel,
    'ranch_mill': ranch_mill,
    'ranch_barn': ranch_barn,
    'quarry_hall': quarry_hall,
    'quarry_house': quarry_house,
    'quarry_house_wide': lambda: quarry_house('quarry_house_wide', W=16, D=12),
    'quarry_mansion': quarry_mansion,
    'quarry_tower': quarry_tower,
    'fisher_house': fisher_house,
    'fisher_hut': lambda: reed_hut('fisher_hut'),
    'reed_hut': reed_hut,
    'lighthouse': lighthouse,
    'orange_house': orange_house,
    'orange_house_tall': lambda: orange_house('orange_house_tall', W=9, D=9, tall=True),
    'red_mill': red_mill,
    'wagon': wagon,
    'bee_house': bee_house,
    'bee_house_stone': lambda: bee_house('bee_house_stone', W=11, D=9, stone=True),
    'greenhouse_house': greenhouse_house,
}


def main(names):
    for name in names or BUILDS:
        st = BUILDS[name]()
        p = st.export()
        render(st, f'stamp_{name}_front.png', yaw=2, scale=4)
        render(st, f'stamp_{name}_se.png', yaw=0, scale=4)
        print(name, len(st.v), p)


if __name__ == '__main__':
    main(sys.argv[1:])
