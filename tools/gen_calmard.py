#!/usr/bin/env python3
"""カルム荒野の砂の都カルマード(中心 (−1300, −3300)・地面 71)の作り直し。
依頼者の指示 2026-11-18「次へ(カルムへ)。最初の町と同じ作り方(区画整理・広い道・全部の建物の内装・照明・NPC は建物の中)、ファンタジーライフを参考」。
都の形は依頼者の決定 2026-11-14(案 B「塔の家の都」(参考 シバーム)、配置 案 2「覆われた大市場の通り」)のまま。
今のまま Java(world/CalmardLayout)に残す物: 城壁・門・四隅の塔、通りと広場の石畳(通りの割り方はここと同じ: street)、市場の通りの日よけと旗、
鋳造所(広場の北)、祈りの塔(南東)、椰子(西の外の林・広場の四隅・宿の中庭)、通りの外の物(屋台・荷・花壇)、転移地点。
ここで組む物: 全部の建物(塔の家・ギルド・鍛冶屋・武器/防具/雑貨/薬の店・鑑定士の円い塔・銀行・宿の中庭・売り家)と屋上の橋、通りの灯り。
  塔の家は全部の階に部屋と家具と灯り(梯子で上り下り、屋上へも)。前は 1 階だけだった。
通りを広げた: 北の住宅地の東西の通り 3 → 5、南北の小路 2 → 3(北の門への道は 5)、環の通り・西と東の通り 3 → 5、南西の小路 2 → 3。
書く物: mmmo_stamps/calmard_<建物>.stamp・calmard_ground.stamp・calmard.json、tools/preview/calmard2_*.png
使い方: python3 tools/gen_calmard.py [--fast]
"""
import json
import math
import os
import random
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_town1 as T
import gen_villages as V
import mcrender as R
import town1_facilities as F
import town1_lib as L
import town1_interiors as I
from voxel_lib import AIR, OUT, Stamp, S, axis, slab, stairs

NAME = 'calmard'
PREVIEW = T.PREVIEW
SEED = 1900
G = 71

# ---- CalmardLayout と同じ形
IN, OUT_, CH_IN, CH_OUT = 64, 66, 116, 118
CORNER, CORNER_HALF = 59, 3
SQUARE = 12
SOUK_HALF = 3.5
MINT = (-15, -39, 15, -17)
PRAYER = (41, 38, 57, 54)
PALMS_IN = [(-10, -10), (10, -10), (-10, 10), (10, 10), (8, 46), (20, 54)]
FLOOR = 4
START = (0, 2)


def inside(u, v):
    return max(abs(u), abs(v)) < IN and abs(u) + abs(v) < CH_IN and not (abs(abs(u) - CORNER) <= CORNER_HALF and abs(abs(v) - CORNER) <= CORNER_HALF)


def seg(px, pz, ax, az, bx, bz):
    dx, dz = bx - ax, bz - az
    ln = math.hypot(dx, dz)
    t = max(0.0, min(1.0, ((px - ax) * dx + (pz - az) * dz) / (ln * ln)))
    return math.hypot(px - ax - t * dx, pz - az - t * dz), t * ln


def souk(u, v):
    a, b = seg(u, v, 0, 0, -26, 78), seg(u, v, 0, 0, 78, -13)
    return a if a[0] <= b[0] else b


NS_LANES = (-45, -27, 27, 45)


def street(u, v):
    """通り(CalmardLayout.street と同じ。作り直し 2026-11-18 で広げた)。"""
    if abs(u) <= SQUARE and abs(v) <= SQUARE:
        return True
    if souk(u, v)[0] <= SOUK_HALF:
        return True
    if -IN <= v <= -12:
        if -59 <= v <= -55 or -43 <= v <= -39 or -16 <= v <= -12:
            return True
        if -27 <= v <= -23 and abs(u) >= 16:
            return True
        if v <= -39 and abs(u) <= 2:
            return True
        for lane in NS_LANES:
            if abs(u - lane) <= 1:
                return True
    if 31 <= v <= 35:
        return True
    if -39 <= u <= -35 and v >= -12:
        return True
    if 29 <= u <= 33 and v >= -6:
        return True
    if 42 <= v <= 44 and u <= -35:
        return True
    return False


def kind_at(u, v):
    if not inside(u, v):
        return None
    if street(u, v):
        return 'street'
    for (a0, b0, a1, b1) in (MINT, PRAYER):
        if a0 - 2 <= u <= a1 + 2 and b0 - 2 <= v <= b1 + 2:
            return 'reserved'
    for (pu, pv) in PALMS_IN:
        if abs(u - pu) <= 3 and abs(v - pv) <= 3:
            return 'reserved'
    if max(abs(u), abs(v)) >= IN - 2 or abs(u) + abs(v) >= CH_IN - 4:
        return 'edge'
    return 'free'


# ---- 材

DIRS = {0: (0, -1), 1: (1, 0), 2: (0, 1), 3: (-1, 0)}
FACE = {0: 'north', 1: 'east', 2: 'south', 3: 'west'}
WALLS = [('smooth_sandstone', 'sandstone', 'cut_sandstone'), ('sandstone', 'smooth_sandstone', 'end_stone_bricks'),
         ('smooth_sandstone', 'calcite', 'sandstone'), ('cut_sandstone', 'smooth_sandstone', 'terracotta'),
         ('smooth_sandstone', 'end_stone_bricks', 'cut_sandstone'), ('packed_mud', 'mud_bricks', 'smooth_sandstone')]
BANDS = ['polished_granite', 'terracotta', 'brown_terracotta', 'cut_red_sandstone']
DOORS = ['spruce', 'jungle', 'acacia']


class Mat:
    def __init__(self, seed):
        r = random.Random(seed)
        self.w = WALLS[seed % len(WALLS)]
        self.band = S(BANDS[(seed >> 2) % len(BANDS)])
        self.corner = S(r.choice(['cut_sandstone', 'smooth_sandstone', 'sandstone']))
        self.trim = S(r.choice(['cut_sandstone', 'smooth_sandstone', 'calcite']))
        self.door = DOORS[(seed >> 4) % len(DOORS)]
        self.rnd = random.Random(seed * 7 + 1)

    def patch(self):
        k = self.rnd.random()
        return S(self.w[0] if k < 0.6 else self.w[1] if k < 0.9 else self.w[2])


def tile(u, v):
    return S('blue_glazed_terracotta' if (u + v) % 2 == 0 else 'light_blue_glazed_terracotta', facing='north')


def wcells(u0, v0, u1, v1):
    for u in range(u0, u1 + 1):
        for v in range(v0, v1 + 1):
            yield u, v


# ---- 塔の家(村の中心の座標で組む。正面の向き door)

def tower(name, box, door, floors, seed, roles, mouths=(), oriel=False, sale=False, ground_role=None):
    """四角い塔: 壁は継ぎはぎの砂岩、階ごとに帯、窓は茶の硝子(上に白い縁)、上の 2 段は青い模様の帯と帯。胸壁(橋の口 mouths は開ける)。
    中: 階ごとの床(板)、奥の角の梯子で全部の階と屋上へ、階ごとに部屋 1 つ(roles)と灯り。"""
    u0, v0, u1, v1 = box
    h = floors * FLOOR
    m = Mat(seed)
    p = L.Plan(name, 1, 1)
    p.rnd = random.Random(name)
    du, dv = DIRS[door]
    mu, mv = (u0 + u1) // 2, (v0 + v1) // 2
    dpos = {0: (mu, v0), 1: (u1, mv), 2: (mu, v1), 3: (u0, mv)}[door]
    # 梯子(扉の反対の面の、角の 1 つ内側)。南の壁に付く = 北向き、など
    lad = {0: (u0 + 1, v1 - 1), 1: (u0 + 1, v0 + 1), 2: (u1 - 1, v0 + 1), 3: (u1 - 1, v1 - 1)}[door]
    lface = {0: 'north', 1: 'east', 2: 'south', 3: 'west'}[door]
    for (u, v) in wcells(u0, v0, u1, v1):
        edge = u in (u0, u1) or v in (v0, v1)
        corner = u in (u0, u1) and v in (v0, v1)
        along_u = v in (v0, v1)
        along = u - u0 if along_u else v - v0
        front = (door == 0 and v == v0) or (door == 2 and v == v1) or (door == 1 and u == u1) or (door == 3 and u == u0)
        p.set(u, 0, v, m.corner if edge else L.planks('acacia'))
        if edge:
            for y in range(1, h + 1):
                s_ = m.corner if corner else m.patch()
                if y == h - 1:
                    s_ = tile(u, v)
                elif y == h or y % FLOOR == 0:
                    s_ = m.band
                elif not corner and along % 3 == 1 and y % FLOOR == 2 and not (front and y <= FLOOR and (u, v) == dpos):
                    s_ = S('brown_stained_glass')
                elif not corner and along % 3 == 1 and y % FLOOR == 3 and y > FLOOR:
                    s_ = m.trim
                if (u, v) == dpos and y <= 2:
                    s_ = L.door(m.door, FACE[door], 'lower' if y == 1 else 'upper')
                elif (u, v) == dpos and y == 3:
                    s_ = S('chiseled_sandstone')
                p.set(u, y, v, s_)
                p.used.add((u, y, v))
            # 胸壁
            if (u, v) not in mouths:
                p.set(u, h + 1, v, m.trim)
                if corner or along % 2 == 0:
                    p.set(u, h + 2, v, m.corner)
        else:
            for y in range(1, h):
                p.set(u, y, v, AIR if y % FLOOR else L.planks('spruce'))
                if y % FLOOR == 0:
                    p.used.add((u, y, v))
            p.set(u, h, v, S('moss_block') if sale else S('smooth_sandstone'))
            p.used.add((u, h, v))
    # 梯子(全部の階を通り、屋上の床に口)
    for y in range(1, h + 1):
        p.set(lad[0], y, lad[1], S('ladder', facing=lface, waterlogged=False))
        p.used.add((lad[0], y, lad[1]))
    p.set(lad[0], h + 1, lad[1], AIR)
    for f in range(floors):
        y = f * FLOOR + 1
        p.keep.update({(lad[0] + du, y, lad[1] + dv), (lad[0] + du, y + 1, lad[1] + dv)})
    p.doors.append((dpos[0], dpos[1], FACE[door]))
    for y in (1, 2):
        p.keep.update({(dpos[0] - du, y, dpos[1] - dv), (dpos[0] - 2 * du, y, dpos[1] - 2 * dv)})
    # 扉の上の小さな庇
    p.set(dpos[0] + du, 3, dpos[1] + dv, S('spruce_slab', type='bottom', waterlogged=False))
    # 部屋と家具(階ごと)
    for f in range(floors):
        role = roles[f % len(roles)] if f > 0 or ground_role is None else ground_role
        if role != 'none':
            L.furnish(p, L.Spec(wood=['spruce', 'jungle', 'acacia'][seed % 3]), role, f, u0 + 1, v0 + 1, u1 - 1, v1 - 1)
    # 張り出し窓(マシュラビーヤ: 2 階の正面から 1 張り出す、格子と板)
    if oriel:
        for i in range(1, (u1 - u0 if door % 2 == 0 else v1 - v0)):
            a = (u0 + i, v0 - 1) if door == 0 else (u0 + i, v1 + 1) if door == 2 else (u1 + 1, v0 + i) if door == 1 else (u0 - 1, v0 + i)
            end = i in (1, (u1 - u0 if door % 2 == 0 else v1 - v0) - 1)
            base = FLOOR
            p.set(a[0], base, a[1], L.planks('spruce'))
            p.set(a[0], base - 1, a[1], stairs('spruce_stairs', FACE[(door + 2) % 4], 'top') if end else AIR)
            for y in (base + 1, base + 2):
                p.set(a[0], y, a[1], L.planks('spruce') if end else L.fence('spruce_fence'))
            p.set(a[0], base + 3, a[1], L.planks('spruce'))
            p.set(a[0], base + 4, a[1], S('spruce_slab', type='bottom', waterlogged=False))
    p.h, p.box_, p.lad, p.m = h, box, lad, m
    return p


def rooftop(p, kind, bridged):
    """屋上の飾り(橋の無い塔): 1 = 見晴らしの小塔、2 = 蔦の棚、3 = 緑青の丸屋根。梯子の口の周りは空ける。"""
    if bridged or kind == 0:
        return
    u0, v0, u1, v1 = p.box_
    h, lad, m = p.h, p.lad, p.m
    cu, cv = (u0 + u1) // 2, (v0 + v1) // 2
    if kind == 3 and u1 - u0 >= 6 and v1 - v0 >= 6:
        for (u, v) in wcells(u0 + 1, v0 + 1, u1 - 1, v1 - 1):
            if abs(u - lad[0]) <= 1 and abs(v - lad[1]) <= 1:
                continue
            d = math.hypot(u - cu, v - cv)
            for y in range(4):
                r = math.sqrt(max(0.0, 2.6 * 2.6 - y * y))
                if d <= r and (d > r - 1.2 or y == 3):
                    p.set(u, h + 1 + y, v, m.band if y == 0 else S('waxed_oxidized_cut_copper'))
        p.set(cu, h + 5, cv, L.lantern(False))
    elif kind == 2:
        for (u, v) in wcells(cu - 1, cv - 1, cu + 1, cv + 1):
            if abs(u - lad[0]) <= 1 and abs(v - lad[1]) <= 1:
                continue
            if abs(u - cu) == 1 and abs(v - cv) == 1:
                for y in range(h + 1, h + 4):
                    p.set(u, y, v, L.fence('spruce_fence'))
            p.set(u, h + 4, v, S('oak_leaves', persistent=True, distance=1, waterlogged=False))
    elif kind == 1:
        bu = u1 - 2 if lad[0] <= cu else u0 + 2
        bv = v1 - 2 if lad[1] <= cv else v0 + 2
        for (u, v) in wcells(bu - 1, bv - 1, bu + 1, bv + 1):
            rim, mid = (abs(u - bu) == 1 or abs(v - bv) == 1), (u == bu or v == bv)
            for y in range(h + 1, h + 5):
                if rim and not (mid and y in (h + 2, h + 3)):
                    p.set(u, y, v, m.band if y == h + 4 else m.patch())
            p.set(u, h + 5, v, m.trim)
            if rim and not mid:
                p.set(u, h + 6, v, m.corner)
        p.set(bu, h + 4, bv, L.lantern(True))


# ---- 施設

def hall(name, box, door, h, seed, floor_block='smooth_sandstone', pillars=True, bars=False, gold_band=False, arch=True):
    """四角い施設の箱(壁は塔と同じ、扉は 3 幅の拱門、中の柱、平らな屋根と胸壁)。"""
    u0, v0, u1, v1 = box
    m = Mat(seed)
    p = L.Plan(name, 1, 1)
    p.rnd = random.Random(name)
    du, dv = DIRS[door]
    mu, mv = (u0 + u1) // 2, (v0 + v1) // 2
    dpos = {0: (mu, v0), 1: (u1, mv), 2: (mu, v1), 3: (u0, mv)}[door]
    for (u, v) in wcells(u0, v0, u1, v1):
        edge = u in (u0, u1) or v in (v0, v1)
        corner = u in (u0, u1) and v in (v0, v1)
        along = u - u0 if v in (v0, v1) else v - v0
        front = (door == 0 and v == v0) or (door == 2 and v == v1) or (door == 1 and u == u1) or (door == 3 and u == u0)
        archc = front and (abs(u - dpos[0]) <= 1 if door % 2 == 0 else abs(v - dpos[1]) <= 1)
        p.set(u, 0, v, m.corner if edge else S(floor_block))
        if edge:
            for y in range(1, h + 1):
                s_ = m.corner if corner else m.patch()
                if y == h - 1:
                    s_ = tile(u, v)
                elif y == h or y % FLOOR == 0:
                    s_ = m.band
                elif not corner and along % 4 == 2 and y % FLOOR == 2:
                    s_ = S('iron_bars', east=True, west=True, north=True, south=True, waterlogged=False) if bars else S('brown_stained_glass')
                if gold_band and y == 6 and not corner:
                    s_ = S('gold_block')
                if arch and archc and y <= 4:
                    s_ = AIR
                elif arch and archc and y == 5:
                    s_ = S('chiseled_red_sandstone')
                p.set(u, y, v, s_)
                p.used.add((u, y, v))
            p.set(u, h + 1, v, m.trim)
            if corner or along % 2 == 0:
                p.set(u, h + 2, v, m.trim)
        else:
            for y in range(1, h):
                p.set(u, y, v, AIR)
            p.set(u, h, v, S('packed_mud'))
            if pillars and (u - u0) % 5 == 0 and (v - v0) % 5 == 0 and abs(u - mu) > 1 and abs(v - mv) > 1:
                for y in range(1, h):
                    p.set(u, y, v, S('cut_red_sandstone'))
                    p.used.add((u, y, v))
    p.doors.append((dpos[0], dpos[1], FACE[door]))
    for y in (1, 2):
        for k in (1, 2):
            p.keep.add((dpos[0] - du * k, y, dpos[1] - dv * k))
    # 扉の前の日よけと灯り
    for i in (-1, 0, 1):
        a = (dpos[0] + i, dpos[1] + dv) if door % 2 == 0 else (dpos[0] + du, dpos[1] + i)
        p.set(a[0], 5, a[1], S(['orange_wool', 'red_wool', 'white_wool', 'yellow_wool'][seed % 4]))
    p.h, p.box_, p.m, p.dpos = h, box, m, dpos
    return p


def hang(p, u, y, v):
    p.set(u, y, v, L.lantern(True))


def guild():
    """冒険者ギルド(ライラ・タリク)。大きな箱(高さ 8)と北西の角の塔。受付の台・依頼の掲示(本棚と書見台)・卓と腰掛け。看板 = 紺と金の垂れ幕。"""
    p = hall('calmard_guild', (-62, -8, -42, 14), 1, 8, 61)
    u0, v0, u1, v1 = p.box_
    # 北西の角の塔(7×7、上へ 12)
    for (u, v) in wcells(u0, v0, u0 + 6, v0 + 6):
        e = u in (u0, u0 + 6) or v in (v0, v0 + 6)
        for y in range(9, 21):
            if e:
                p.set(u, y, v, tile(u, v) if y == 19 else p.m.band if y in (20,) or y % FLOOR == 0 else p.m.patch())
            elif y == 20:
                p.set(u, y, v, S('packed_mud'))
        if e:
            p.set(u, 21, v, p.m.trim)
    # 受付の台(扉から入って奥の手前、扉と直角)。ライラは台の奥
    cu = u1 - 6
    for v in range(v0 + 6, v1 - 5):
        if v == (v0 + v1) // 2 + 3:
            p.keep.update({(cu, 1, v), (cu, 2, v)})
            continue
        p.put(cu, 1, v, L.counter('jungle', 'east', 'spruce_planks', 1 + v % 3), force=True)
    p.spot('laila', cu - 1, 1, (v0 + v1) // 2, -90.0)
    # 依頼の掲示(西の壁に本棚と書見台)
    for v in range(v0 + 8, v1 - 1):
        p.put(u0 + 1, 1, v, S('bookshelf') if v % 3 else S('lectern', facing='east', has_book=False, powered=False), force=True)
    # 卓と腰掛け(手前)、タリクは卓の脇
    for (tu, tv) in ((u1 - 3, v0 + 3), (u1 - 3, v1 - 3)):
        p.put(tu, 1, tv, L.table('jungle'), force=True)
        F.put_on(p, tu, 2, tv, L.cup('wood', 'north', 2))
        for (a, b, f) in ((-1, 0, 'east'), (1, 0, 'west')):
            p.put(tu + a, 1, tv + b, L.chair('jungle', f, 'blue'))
    p.spot('tariq', u1 - 4, 1, v0 + 5, -90.0)
    p.rooms.append(('guild', u0 + 1, v0 + 1, u1 - 1, v1 - 1, 1))
    for (u, v) in ((u1 - 4, v0 + 4), (u1 - 4, v1 - 4), (u0 + 4, v0 + 10), (u0 + 4, v1 - 4)):
        hang(p, u, 7, v)
    # 垂れ幕(正面の扉の両脇)
    d = p.dpos
    for dvv in (-3, 3):
        for y in (5, 6):
            p.set(d[0], y, d[1] + dvv, S('blue_wool') if y == 6 else S('yellow_wool'))
    return p


def smithy():
    """鍛冶屋(ラシード)。箱(高さ 7)、炉(溶鉱炉 2)・金床・砥石・水の大釜・道具の棚、石の煙突。看板 = 金床。"""
    p = hall('calmard_smith', (-62, 18, -46, 29), 1, 7, 62, floor_block='polished_granite', pillars=False)
    u0, v0, u1, v1 = p.box_
    for (u, v, s_) in ((u0 + 2, v0 + 1, S('blast_furnace', facing='south', lit=True)), (u0 + 3, v0 + 1, S('blast_furnace', facing='south', lit=True)),
                       (u0 + 4, v0 + 1, S('smoker', facing='south', lit=True)), (u0 + 6, v0 + 4, S('anvil', facing='east')),
                       (u0 + 6, v1 - 3, S('anvil', facing='east')), (u0 + 9, v1 - 1, S('grindstone', face='floor', facing='north')),
                       (u0 + 2, v1 - 1, S('water_cauldron', level=3)), (u0 + 1, v0 + 6, S('smithing_table')), (u0 + 1, v0 + 7, L.shelf('spruce', 'east')),
                       (u0 + 1, v0 + 8, S('barrel', facing='up', open=False)), (u0 + 11, v0 + 1, S('barrel', facing='up', open=False))):
        p.put(u, 1, v, s_, force=True)
    for y in range(1, 12):
        p.set(u0 + 3, y if y > 1 else 2, v0, S('cobblestone') if y < 10 else S('cobblestone_wall', east='none', west='none', north='none',
                                                                                south='none', up=True, waterlogged=False))
    p.spot('rashid', u0 + 7, 1, (v0 + v1) // 2, -90.0)
    p.rooms.append(('smithy', u0 + 1, v0 + 1, u1 - 1, v1 - 1, 1))
    for (u, v) in ((u0 + 4, v0 + 4), (u1 - 4, (v0 + v1) // 2)):
        hang(p, u, 6, v)
    d = p.dpos
    p.set(d[0] + 1, 4, d[1] - 3, S('spruce_fence'))
    p.set(d[0] + 1, 3, d[1] - 3, S('chain', axis='y', waterlogged=False))
    p.set(d[0] + 1, 2, d[1] - 3, S('anvil', facing='north'))
    return p


SHOP_GOODS = {
    'weapon': [S('anvil', facing='east'), S('grindstone', face='floor', facing='north'), S('smithing_table')],
    'armor': [S('iron_block'), S('anvil', facing='north'), S('chain', axis='y', waterlogged=False)],
    'general': [S('barrel', facing='up', open=False), S('composter', level=4), S('beehive', facing='north', honey_level=5)],
    'potion': [S('brewing_stand', has_bottle_0=True, has_bottle_1=True, has_bottle_2=False), S('water_cauldron', level=3),
               S('barrel', facing='up', open=False)],
}
SHOP_SIGN = {'weapon': S('iron_bars', east=True, west=True, north=False, south=False, waterlogged=False), 'armor': S('iron_block'),
             'general': S('barrel', facing='up', open=False), 'potion': S('brewing_stand', has_bottle_0=True, has_bottle_1=False, has_bottle_2=True)}


def shop(bid, box, door, kind, npcs, seed):
    """店: 2 階の塔(1 階 = 売り場: 開いた店先と色の日よけ、売り台と棚と品。2 階 = 店主の住まい)。看板(店の印)。"""
    p = tower('calmard_' + bid, box, door, 2, seed, ['bedroom'], ground_role='none')
    u0, v0, u1, v1 = box
    du, dv = DIRS[door]
    # 店先(正面の 1 階を開ける。端と扉の両脇は柱)
    W = (u1 - u0) if door % 2 == 0 else (v1 - v0)
    for i in range(1, W):
        a = (u0 + i, v0) if door == 0 else (u0 + i, v1) if door == 2 else (u1, v0 + i) if door == 1 else (u0, v0 + i)
        if i in (1, W - 1):
            continue
        for y in (1, 2, 3):
            if y == 1 and i % 2 == 0:
                p.set(a[0], y, a[1], L.planks('jungle'))
            elif p.get(a[0], y, a[1]) and 'door' not in p.get(a[0], y, a[1]):
                p.set(a[0], y, a[1], AIR)
        # 日よけ(2 張り出す)
        for k in (1, 2):
            p.set(a[0] + du * k, 4, a[1] + dv * k, S(['orange_wool', 'white_wool', 'red_wool', 'yellow_wool'][(seed + i) % 4]))
    # 売り台(奥 1/2、扉と平行)と店主
    if door % 2 == 0:
        zc = (v0 + v1) // 2 + (1 if door == 0 else -1)
        cells = [(u, zc) for u in range(u0 + 1, u1)]
    else:
        uc = (u0 + u1) // 2 + (-1 if door == 1 else 1)
        cells = [(uc, v) for v in range(v0 + 1, v1)]
    for i, (u, v) in enumerate(cells):
        if i == len(cells) - 1 or (u, 1, v) in p.keep or (u, 1, v) in p.used:
            p.keep.update({(u, 1, v), (u, 2, v)})
            continue
        p.put(u, 1, v, L.counter('jungle', FACE[door], 'jungle_planks', 1 + i % 3), force=True)
    behind = [(u - du, v - dv) for (u, v) in cells]
    for k, n in enumerate(npcs):
        u, v = behind[1 + 2 * k]
        p.spot(n, u, 1, v, L.yaw_of(FACE[door]))
    # 奥の壁の棚、手前の品
    back = [(u - 2 * du, v - 2 * dv) for (u, v) in cells]
    for (u, v) in back:
        if p.free(u, 1, v):
            p.put(u, 1, v, L.shelf('jungle', FACE[door]))
    front = [(u + du, v + dv) for (u, v) in cells]
    goods = SHOP_GOODS[kind]
    for i, (u, v) in enumerate(front):
        if i in (0, len(front) - 1) and p.free(u, 1, v):
            p.put(u, 1, v, goods[i % len(goods)])
    p.rooms.append(('shop', u0 + 1, v0 + 1, u1 - 1, v1 - 1, 1))
    # 看板(扉の脇の外、腕木と鎖の先の印)
    a = (u1 - 1, v0 - 1) if door == 0 else (u1 - 1, v1 + 1) if door == 2 else (u1 + 1, v1 - 1) if door == 1 else (u0 - 1, v1 - 1)
    p.set(a[0], 6, a[1], S('spruce_fence'))
    p.set(a[0], 5, a[1], S('chain', axis='y', waterlogged=False))
    p.set(a[0], 4, a[1], SHOP_SIGN[kind])
    return p


def identify():
    """鑑定士の円い塔(ハキム)。3 階(床 5・10)、白い帯と紫水晶、緑青の丸屋根。1 階 = 鑑定の台と書見台と本棚。扉は西。"""
    u0, v0, u1, v1 = 7, 15, 17, 25
    cu, cv, r, h = 12, 20, 5, 16
    p = L.Plan('calmard_identify', 1, 1)
    p.rnd = random.Random('calmard_identify')
    m = Mat(73)

    def inc(u, v):
        return math.hypot(u - cu, v - cv) <= r + 0.5

    for (u, v) in wcells(u0, v0, u1, v1):
        if not inc(u, v):
            continue
        edge = not (inc(u + 1, v) and inc(u - 1, v) and inc(u, v + 1) and inc(u, v - 1))
        p.set(u, 0, v, S('terracotta') if edge else S('polished_granite'))
        if edge:
            door_here = v == cv and u < cu and not inc(u - 1, v)
            for y in range(1, h + 1):
                s_ = S('polished_granite') if y % 5 == 0 else m.patch()
                if (u == cu or v == cv) and y % 5 == 2 and not door_here:
                    s_ = S('amethyst_block')
                if door_here and y <= 2:
                    s_ = L.door('jungle', 'west', 'lower' if y == 1 else 'upper')
                p.set(u, y, v, s_)
                p.used.add((u, y, v))
        else:
            for y in range(1, h):
                p.set(u, y, v, L.planks('jungle') if y in (5, 10) else AIR)
                if y in (5, 10):
                    p.used.add((u, y, v))
    for y in range(1, h):
        p.set(cu + r - 1, y, cv, S('ladder', facing='west', waterlogged=False))
        p.used.add((cu + r - 1, y, cv))
    for y0 in (1, 6, 11):
        p.keep.update({(cu + r - 2, y0, cv), (cu + r - 2, y0 + 1, cv)})
    for y in range(r + 1):
        rr = math.sqrt(max(0.0, (r + 0.5) ** 2 - y * y))
        for (u, v) in wcells(u0, v0, u1, v1):
            d = math.hypot(u - cu, v - cv)
            if rr - 1.3 < d <= rr:
                p.set(u, h + y, v, tile(u, v) if y == 0 else S('waxed_oxidized_cut_copper'))
    p.set(cu, h + r + 1, cv, S('amethyst_block'))
    p.set(cu, h + r + 2, cv, L.lantern(False))
    p.doors.append((u0 + 1 if not inc(u0, cv) else u0, cv, 'west'))
    du0 = min(u for (u, v) in wcells(u0, v0, u1, v1) if v == cv and inc(u, v))
    p.doors[-1] = (du0, cv, 'west')
    p.keep.update({(du0 + 1, 1, cv), (du0 + 1, 2, cv), (du0 + 2, 1, cv), (du0 + 2, 2, cv)})
    # 1 階: 鑑定の台(扉の正面)、ハキムは台の奥
    for v in (cv - 1, cv, cv + 1):
        p.put(cu, 1, v, L.counter('jungle', 'west', 'jungle_planks', 2), force=True)
    F.put_on(p, cu, 2, cv, S('amethyst_cluster', facing='up', waterlogged=False))
    p.spot('hakim', cu + 1, 1, cv, 90.0)
    for (u, v, s_) in ((cu - 1, cv - 3, S('lectern', facing='south', has_book=False, powered=False)), (cu + 1, cv - 3, S('bookshelf')),
                       (cu + 1, cv + 3, S('bookshelf')), (cu - 1, cv + 3, S('enchanting_table')), (cu + 2, cv - 2, S('barrel', facing='up', open=False))):
        p.put(u, 1, v, s_, force=True)
    p.rooms.append(('appraiser', cu - 3, cv - 3, cu + 3, cv + 3, 1))
    for y0 in (6, 11):
        f = (y0 - 1) // 5
        keep = L.STORY
        try:
            L.STORY = 5
            L.furnish(p, L.Spec(wood='jungle'), ['study', 'bedroom'][f - 1], f, cu - 3, cv - 3, cu + 3, cv + 3)
        finally:
            L.STORY = keep
    for y in (4, 9, 14):
        hang(p, cu, y, cv)
    # 看板(扉の脇: 腕木と紫水晶)
    p.set(du0 - 1, 4, cv + 2, S('spruce_fence'))
    p.set(du0 - 1, 3, cv + 2, S('chain', axis='y', waterlogged=False))
    p.set(du0 - 1, 2, cv + 2, S('amethyst_block'))
    p.box_ = (u0, v0, u1, v1)
    return p


def bank():
    """銀行(アミナ・ハリド)。箱(高さ 10)、鉄格子の窓と金の帯。受付の台・金庫(鉄の扉と生の金)・帳場の机。"""
    p = hall('calmard_bank', (38, 4, 56, 22), 3, 10, 64, floor_block='polished_granite', bars=True, gold_band=True)
    u0, v0, u1, v1 = p.box_
    cu = u0 + 8
    for v in range(v0 + 3, v1 - 2):
        if v == v0 + 3:
            p.keep.update({(cu, 1, v), (cu, 2, v)})
            continue
        p.put(cu, 1, v, L.counter('spruce', 'west', 'polished_granite' if False else 'spruce_planks', 1 + v % 3), force=True)
    p.spot('amina', cu + 1, 1, v0 + 9, 90.0)
    p.spot('khalid', cu + 1, 1, v0 + 13, 90.0)
    # 金庫(奥の東)
    for (u, v) in wcells(u1 - 5, v0 + 6, u1 - 1, v1 - 6):
        e = u == u1 - 5 or v in (v0 + 6, v1 - 6)
        for y in range(1, 5):
            if e:
                p.set(u, y, v, S('iron_block') if not (u == u1 - 5 and v == (v0 + v1) // 2 and y <= 2) else
                      S('iron_door', facing='west', half='lower' if y == 1 else 'upper', hinge='left', open=False, powered=False))
                p.used.add((u, y, v))
        if not e:
            p.put(u, 1, v, S('raw_gold_block') if (u + v) % 2 else S('gold_block'), force=True)
    for (u, v, s_) in ((u0 + 2, v0 + 2, L.table('spruce')), (u0 + 2, v1 - 2, L.table('spruce')), (u0 + 3, v0 + 2, L.chair('spruce', 'west', 'yellow')),
                       (u0 + 1, v0 + 6, S('bookshelf')), (u0 + 1, v1 - 6, S('bookshelf')), (cu + 2, v0 + 2, S('barrel', facing='up', open=False))):
        p.put(u, 1, v, s_, force=True)
    F.put_on(p, u0 + 2, 2, v0 + 2, S('candle', candles=3, lit=True, waterlogged=False))
    p.rooms.append(('bank', u0 + 1, v0 + 1, u1 - 1, v1 - 1, 1))
    for (u, v) in ((u0 + 4, v0 + 4), (u0 + 4, v1 - 4), (u1 - 7, v0 + 3), (u1 - 7, v1 - 3)):
        hang(p, u, 9, v)
    return p


def inn():
    """宿と駱駝舎の中庭(ザイナブ)。四角い 2 階の輪、真ん中に空の中庭(飼い葉と柵の囲い、椰子は Java)。北の門(3 幅)。
    1 階の北の翼 = 帳場と食堂、東西南の翼 = 客室、2 階 = 客室。"""
    u0, v0, u1, v1, h, CI = 0, 38, 28, 62, 8, 6
    m = Mat(74)
    p = L.Plan('calmard_inn', 1, 1)
    p.rnd = random.Random('calmard_inn')
    iu0, iu1, iv0, iv1 = u0 + CI, u1 - CI, v0 + CI, v1 - CI
    cu = (u0 + u1) // 2
    for (u, v) in wcells(u0, v0, u1, v1):
        yard = iu0 < u < iu1 and iv0 < v < iv1
        ring = (u in (iu0, iu1) and iv0 <= v <= iv1) or (v in (iv0, iv1) and iu0 <= u <= iu1)
        outer = u in (u0, u1) or v in (v0, v1)
        gate = cu - 1 <= u <= cu + 1 and v <= iv0
        corner = u in (u0, u1) and v in (v0, v1)
        p.set(u, 0, v, S('sand') if yard else S('smooth_sandstone') if gate else L.planks('jungle'))
        if gate:
            for y in range(1, 5):
                p.set(u, y, v, AIR)
            if outer or v == iv0:
                for y in range(5, h + 1):
                    p.set(u, y, v, m.patch())
                p.set(u, 5, v, S('chiseled_sandstone'))
            p.set(u, h, v, S('packed_mud'))
            continue
        if outer:
            along = u - u0 if v in (v0, v1) else v - v0
            for y in range(1, h + 1):
                s_ = tile(u, v) if y == h - 1 else m.band if y in (h, FLOOR) else m.corner if corner else m.patch()
                if not corner and along % 4 == 2 and y in (2, 6):
                    s_ = S('brown_stained_glass')
                p.set(u, y, v, s_)
                p.used.add((u, y, v))
            p.set(u, h + 1, v, m.trim)
            if corner or along % 2 == 0:
                p.set(u, h + 2, v, m.trim)
            continue
        if ring:
            pillar = (u + v) % 3 == 0 or (u in (iu0, iu1) and v in (iv0, iv1))
            for y in range(1, h + 1):
                s_ = (m.band if pillar else AIR) if y <= 3 else S('chiseled_sandstone') if y == 4 else tile(u, v) if y == h - 1 else m.band if y == h \
                    else (L.fence('spruce_fence') if y == 6 and not pillar else m.patch())
                p.set(u, y, v, s_)
                p.used.add((u, y, v))
            p.set(u, h + 1, v, m.trim)
            continue
        if yard:
            if (u, v) in ((iu1 - 1, iv0 + 2), (iu1 - 1, iv1 - 2)):
                p.set(u, 1, v, S('hay_block', axis='y'))
            elif u == iu1 - 3 and iv0 + 1 < v < iv1 - 1:
                p.set(u, 1, v, L.fence('jungle_fence', north=True, south=True))
            continue
        for y in range(1, h):
            p.set(u, y, v, L.planks('jungle') if y == FLOOR else AIR)
        p.set(u, h, v, S('packed_mud'))
    # 翼の中の仕切り(1 階と 2 階: 翼ごとの部屋)。北の翼 1 階 = 帳場と食堂
    p.doors.append((cu, v0, 'north'))
    for y in (1, 2):
        for k in range(1, CI + 1):
            p.keep.add((cu, y, v0 + k))
    # 帳場(北の翼、門の西)
    for u in range(u0 + 2, cu - 2):
        p.put(u, 1, v0 + 3, L.counter('jungle', 'north', 'jungle_planks', 1 + u % 3), force=True)
    p.keep.update({(cu - 2, 1, v0 + 3), (cu - 2, 2, v0 + 3)})
    p.spot('zaynab', u0 + 5, 1, v0 + 4, 180.0)
    for u in range(u0 + 1, cu - 2):
        if p.free(u, 1, v0 + 5):
            p.put(u, 1, v0 + 5, S('barrel', facing='north', open=False) if u % 2 else L.shelf('jungle', 'north'))
    p.rooms.append(('tavern', u0 + 1, v0 + 1, cu - 2, iv0 - 1, 1))
    # 食堂(北の翼、門の東)
    for (tu, tv) in ((cu + 4, v0 + 2), (cu + 9, v0 + 2), (cu + 4, v0 + 4), (cu + 9, v0 + 4)):
        p.put(tu, 1, tv, L.table('jungle'), force=True)
        F.put_on(p, tu, 2, tv, L.cup('wood', 'north', 2))
        for a in (-1, 1):
            p.put(tu + a, 1, tv, L.chair('jungle', 'east' if a < 0 else 'west', 'red'))
    p.rooms.append(('dining', cu + 2, v0 + 1, u1 - 1, iv0 - 1, 1))
    # 客室(東・西・南の翼の 1 階と、全部の翼の 2 階)
    sp = L.Spec(wood='jungle')
    wings = [('west', u0 + 1, iv0 + 1, iu0 - 1, iv1 - 1), ('east', iu1 + 1, iv0 + 1, u1 - 1, iv1 - 1), ('south', u0 + 1, iv1 + 1, u1 - 1, v1 - 1)]
    for (_, a0, b0, a1, b1) in wings:
        L.furnish(p, sp, 'bedroom', 0, a0, b0, a1, b1)
    for (_, a0, b0, a1, b1) in wings + [('n_w', u0 + 1, v0 + 1, cu - 2, iv0 - 1), ('n_e', cu + 2, v0 + 1, u1 - 1, iv0 - 1)]:
        L.furnish(p, sp, 'bedroom', 1, a0, b0, a1, b1)
    # 2 階への階段(北の翼の東の端、内から外へ)
    V.stair_up(p, u1 - 6, iv0 - 1, 0, FLOOR, 'east', wood='jungle')
    # 翼の 1 階の入口(回廊から): 各翼の真ん中の回廊の柱の間は開いている(ring の柱の無い所)
    p.box_ = (u0, v0, u1, v1)
    # 門の外の日よけと灯り
    for a in (-2, -1, 0, 1, 2):
        p.set(cu + a, 6, v0 - 1, S('red_wool'))
    for a in (-3, 3):
        p.set(cu + a, 1, v0 - 1, L.lantern(False))
    return p


# ---- 区割り

def layout():
    pl = []
    boxes = []

    def add(bid, plan, kind='facility', style=None):
        pp = V.Placed(bid, plan, 0, 0, 0, 0, kind)
        pp.style = style
        pp.box = plan.box_
        pl.append(pp)
        boxes.append(plan.box_)
        return pp

    add('guild', guild())
    add('smith', smithy())
    add('shop_weapon', shop('shop_weapon', (-32, -6, -25, 1), 1, 'weapon', ['jamil'], 81))
    add('shop_armor', shop('shop_armor', (-32, 4, -25, 11), 1, 'armor', ['nour'], 82))
    add('shop_general', shop('shop_general', (-32, 15, -24, 24), 1, 'general', ['fatima', 'omar'], 83))
    add('shop_potion', shop('shop_potion', (19, 2, 27, 10), 0, 'potion', ['salma', 'karim'], 84))   # 交易場の係カリーム(2026-11-20)
    add('identify', identify())
    add('bank', bank())
    add('inn', inn())

    def ok(b):
        u0, v0, u1, v1 = b
        for (u, v) in wcells(u0, v0, u1, v1):
            if kind_at(u, v) != 'free':
                return False
        for (a0, b0, a1, b1) in boxes:
            if u0 - 1 <= a1 and u1 + 1 >= a0 and v0 - 1 <= b1 and v1 + 1 >= b0:
                return False
        return True

    rnd = random.Random(SEED)
    specs = []          # (box, door)

    def run(a0, a1, place, dmax=9):
        a = a0
        while a <= a1:
            W = rnd.randint(6, 8)
            got = False
            for D in range(min(dmax, rnd.randint(7, 9)), 4, -1):
                b, door = place(a, W, D)
                if ok(b):
                    specs.append((b, door))
                    boxes.append(b)
                    got = True
                    break
            a += (W + 1) if got else 1

    # 北の住宅地: 東西の通りの北側(南向き)と南側(北向き)
    for (s0, s1) in ((-59, -55), (-43, -39), (-27, -23), (-16, -12)):
        # 区画の奥行きは 11 なので、両側に塔を並べられるよう奥行き 5(前の塔と同じくらい)
        run(-62, 62, lambda a, W, D, s0=s0: ((a, s0 - D, a + W - 1, s0 - 1), 2), 5)
        run(-62, 62, lambda a, W, D, s1=s1: ((a, s1 + 1, a + W - 1, s1 + D), 0), 5)
    # 南: 環の通りの両側、西の通りの西、東の通りの東、南西の小路
    run(-62, 62, lambda a, W, D: ((a, 31 - D, a + W - 1, 30), 2))
    run(-62, 62, lambda a, W, D: ((a, 36, a + W - 1, 35 + D), 0))
    run(-11, 62, lambda a, W, D: ((-40 - D + 1, a, -40, a + W - 1), 1))
    run(-5, 62, lambda a, W, D: ((34, a, 33 + D, a + W - 1), 3))
    run(-62, -36, lambda a, W, D: ((a, 45, a + W - 1, 44 + D), 0))
    # 残り: 通りから 1〜2 の所(市場の通りの両脇など)
    streets = {(u, v) for u in range(-64, 65) for v in range(-64, 65) if inside(u, v) and street(u, v)}
    cands = []
    for u in range(-63, 64):
        for v in range(-63, 64):
            if kind_at(u, v) != 'free':
                continue
            for dist in (1, 2):
                hit = [(a, b) for (a, b) in ((0, -1), (0, 1), (1, 0), (-1, 0)) if (u + a * dist, v + b * dist) in streets]
                if hit:
                    cands.append((math.hypot(u, v), u, v, hit[0]))
                    break
    cands.sort()
    for (_, u, v, (a, b)) in cands:
        door = {(0, -1): 0, (0, 1): 2, (1, 0): 1, (-1, 0): 3}[(a, b)]
        W, D = rnd.randint(6, 8), rnd.randint(5, 8)
        w2, d2 = (W, D) if door % 2 == 0 else (D, W)
        if door == 0:
            u0_, v0_ = u - w2 // 2, v
        elif door == 2:
            u0_, v0_ = u - w2 // 2, v - d2 + 1
        elif door == 3:
            u0_, v0_ = u, v - d2 // 2
        else:
            u0_, v0_ = u - w2 + 1, v - d2 // 2
        for sh in (0, -1, 1, -2, 2):
            b = (u0_ + sh, v0_, u0_ + sh + w2 - 1, v0_ + d2 - 1) if door % 2 == 0 else (u0_, v0_ + sh, u0_ + w2 - 1, v0_ + sh + d2 - 1)
            if ok(b):
                specs.append((b, door))
                boxes.append(b)
                break
    # 階の数と屋上の橋(北の住宅地の東西の通りを挟む塔の組、5 組に 3 つ。橋の両端の塔は同じ高さ)
    floors = [4 + rnd.randint(0, 3) for _ in specs]
    bridges = []
    for i, (bn, dn) in enumerate(specs):
        if dn != 2 or bn[1] > -12:
            continue
        for j, (bs, ds) in enumerate(specs):
            if ds != 0 or bs[1] != bn[3] + 6 or bs[1] > -10:
                continue
            lo, hi = max(bn[0], bs[0]) + 1, min(bn[2], bs[2]) - 1
            if hi - lo < 1 or rnd.random() > 0.6:
                continue
            uc = (lo + hi) // 2
            f = max(floors[i], floors[j])
            floors[i] = floors[j] = f
            bridges.append((uc, bn[3] + 1, bs[1] - 1, f * FLOOR, i, j))
            break
    mouths = {}
    for (uc, va, vb, y, i, j) in bridges:
        mouths.setdefault(i, set()).add((uc, va - 1))
        mouths.setdefault(j, set()).add((uc, vb + 1))
    # 売り家(環の通りの南の西の塔、屋上の庭と緑の札): 前と同じ所の近く
    sale_i = min(range(len(specs)), key=lambda k: math.hypot((specs[k][0][0] + specs[k][0][2]) / 2 + 28, (specs[k][0][1] + specs[k][0][3]) / 2 - 44))
    # ヤスミン(細工好き)の家: 前に立っていた所 (−9, 30) に一番近い塔
    yas_i = min(range(len(specs)), key=lambda k: math.hypot((specs[k][0][0] + specs[k][0][2]) / 2 + 9, (specs[k][0][1] + specs[k][0][3]) / 2 - 30))
    ROLES = [['bedroom', 'study', 'living', 'bedroom', 'storage', 'bedroom', 'study'], ['bedroom', 'living', 'study', 'bedroom', 'kitchen', 'bedroom'],
             ['study', 'bedroom', 'living', 'storage', 'bedroom']]
    bridged = {i for (_, _, _, _, i, j) in bridges} | {j for (_, _, _, _, i, j) in bridges}
    for k, ((b, door), f) in enumerate(zip(specs, floors)):
        seed = 300 + k
        ground_role = ['living', 'kitchen', 'shop', 'living', 'kitchen'][k % 5]
        p = tower('calmard_t%d' % k, b, door, f, seed, ROLES[k % 3], mouths.get(k, ()), oriel=(f >= 6 and k % 2 == 0), sale=(k == sale_i),
                  ground_role=ground_role)
        rooftop(p, (seed * 7) % 4, k in bridged or k == sale_i)
        if k == sale_i:
            u0, v0, u1, v1 = b
            for (u, v) in wcells(u0 + 1, v0 + 1, u1 - 1, v1 - 1):
                if (u, v) != p.lad and (u + v) % 3 == 0:
                    p.set(u, p.h + 1, v, S(random.Random(u * 31 + v).choice(['poppy', 'dandelion'])))
            st = {0: (u1 - 1, v0 - 1), 2: (u0 + 1, v1 + 1), 1: (u1 + 1, v0 + 1), 3: (u0 - 1, v1 - 1)}[door]
            p.set(st[0], 1, st[1], L.fence('jungle_fence'))
            p.set(st[0], 2, st[1], L.fence('jungle_fence'))
            p.set(st[0], 3, st[1], L.lantern(False))
        if k == yas_i:
            cells = sorted(wcells(b[0] + 1, b[1] + 1, b[2] - 1, b[3] - 1), key=lambda c: math.hypot(c[0] - (b[0] + b[2]) / 2, c[1] - (b[1] + b[3]) / 2))
            x, z = V.find_spot(p, cells, 1)
            p.spot('yasmin', x, 1, z, L.yaw_of(FACE[door]))
        pp = V.Placed('t%d' % k, p, 0, 0, 0, 0, 'house')
        pp.style = 'sale' if k == sale_i else 'tower'
        pp.box = b
        pl.append(pp)
    # 屋上の橋
    for n, (uc, va, vb, y, i, j) in enumerate(bridges):
        bp = L.Plan('calmard_bridge_%d' % n, 1, 1)
        for v in range(va, vb + 1):
            bp.set(uc, y, v, L.planks('jungle'))
            for s in (-1, 1):
                bp.set(uc + s, y + 1, v, L.fence('jungle_fence', north=True, south=True))
        bp.set(uc, y - 1, (va + vb) // 2, L.lantern(True))
        bp.box_ = (uc - 1, va, uc + 1, vb)
        pp = V.Placed('bridge_%d' % n, bp, 0, 0, 0, 0, 'bridge')
        pp.style = None
        pp.box = bp.box_
        pl.append(pp)
    return pl, bridges


# ---- 飾り(通りの灯り: 通りの縁の上。通りの外の物は Java)

def lamp(g, u, v):
    g.set(u, 1, v, S('sandstone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    g.set(u, 2, v, L.fence('jungle_fence'))
    g.set(u, 3, v, L.lantern(False))


def build_ground(placed):
    g = Stamp(NAME + '_ground')
    busy = set()
    for p in placed:
        u0, v0, u1, v1 = p.box
        for (u, v) in wcells(u0 - 1, v0 - 1, u1 + 1, v1 + 1):
            busy.add((u, v))
    n = 0
    for v in range(-62, 63):
        for u in range(-62, 63):
            if not (inside(u, v) and street(u, v)) or (u, v) in busy or abs(u) <= SQUARE + 2 and abs(v) <= SQUARE + 2:
                continue
            if souk(u, v)[0] <= SOUK_HALF + 0.5:
                continue
            # 通りの縁(となりが通りでない)で、10 おき
            if all(street(u + a, v + b) for (a, b) in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                continue
            if (u * 3 + v * 7) % 23 != 0:
                continue
            if any((u + a, v + b) in busy for a in (-1, 0, 1) for b in (-1, 0, 1)):
                continue
            lamp(g, u, v)
            busy.add((u, v))
            n += 1
    return g


def walkable_check(world, placed):
    def solid(s):
        if s is None or s == AIR:
            return False
        b = s.split('[')[0].split(':')[-1]
        if any(k in b for k in ('carpet', 'flower', 'poppy', 'dandelion', 'short_grass', 'pressure_plate', 'torch', 'ladder', 'rail')):
            return False
        return not (b.endswith('_door') or b.endswith('fence_gate'))

    def stand(u, y, v):
        below = world.get((u, y - 1, v))
        if below is None and y == 1 and inside(u, v):
            below = 'minecraft:sand'
        return solid(below) and not solid(world.get((u, y, v))) and not solid(world.get((u, y + 1, v)))

    start = (START[0], 1, START[1])
    seen = {start}
    stack = [start]
    while stack:
        u, y, v = stack.pop()
        for du, dv in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                n = (u + du, y + dy, v + dv)
                if n in seen or not inside(n[0], n[2]) or n[1] < 1 or n[1] > 3:
                    continue
                if dy == 1 and solid(world.get((u, y + 2, v))):
                    continue
                if stand(*n):
                    seen.add(n)
                    stack.append(n)
                    break
    bad = []
    for p in placed:
        for name, (x, y, z, yaw) in p.plan.spots.items():
            if not stand(x, y, z):
                bad.append(f'{p.id}:{name} の立つ所が空いていない ({x},{y},{z})')
            elif y == 1 and not any((x + a, 1, z + b) in seen for a in (-1, 0, 1) for b in (-1, 0, 1)):
                bad.append(f'{p.id}:{name} へ行けない ({x},{z})')
        for (x, z, fc) in p.plan.doors:
            if not any((x + a, 1, z + b) in seen for a in (-1, 0, 1) for b in (-1, 0, 1)):
                bad.append(f'{p.id} の戸口へ行けない ({x},{z})')
    return bad


def java_preview(world):
    """絵と検査のための Java の物(城壁・鋳造所・祈りの塔・通りの石畳)。型には入れない。"""
    for u in range(-70, 71):
        for v in range(-70, 71):
            if (u, 0, v) not in world:
                world[(u, 0, v)] = 'minecraft:smooth_sandstone' if inside(u, v) and street(u, v) else 'minecraft:sand'
            if not inside(u, v) and max(abs(u), abs(v)) <= OUT_ and abs(u) + abs(v) <= CH_OUT:
                for y in range(1, 10):
                    world[(u, y, v)] = 'minecraft:smooth_sandstone'
            for (a0, b0, a1, b1), h in ((MINT, 12), (PRAYER, 8)):
                if a0 <= u <= a1 and b0 <= v <= b1 and (u in (a0, a1) or v in (b0, b1)):
                    for y in range(1, h + 1):
                        world[(u, y, v)] = 'minecraft:cut_red_sandstone'


def plan_image(placed, out):
    from PIL import Image, ImageDraw
    s = 5
    n = 141
    im = Image.new('RGB', (n * s, n * s), (210, 190, 140))
    d = ImageDraw.Draw(im)
    for u in range(-70, 71):
        for v in range(-70, 71):
            c = None
            if not inside(u, v):
                c = (170, 150, 110) if max(abs(u), abs(v)) <= OUT_ else None
            elif street(u, v):
                c = (235, 225, 190)
            elif kind_at(u, v) == 'reserved':
                c = (190, 100, 80)
            if c:
                d.rectangle([(u + 70) * s, (v + 70) * s, (u + 71) * s - 1, (v + 71) * s - 1], fill=c)
    for p in placed:
        u0, v0, u1, v1 = p.box
        c = (210, 120, 60) if p.kind == 'facility' else (120, 90, 60) if p.kind == 'bridge' else (180, 150, 110)
        d.rectangle([(u0 + 70) * s, (v0 + 70) * s, (u1 + 71) * s - 1, (v1 + 71) * s - 1], fill=c, outline=(40, 30, 20))
        if p.kind == 'facility':
            d.text(((u0 + 70) * s + 2, (v0 + 70) * s + 2), p.id, fill=(0, 0, 0))
    im.save(out)


def main():
    fast = '--fast' in sys.argv
    placed, bridges = layout()
    for p in placed:
        if p.kind != 'bridge':
            I.dress_rooms(p.plan)   # 施設の内装(依頼者の指示 2026-12-08「他の地域にも作ろう」)
            L.light_rooms(p.plan)
    ground = build_ground(placed)
    world = dict(ground.v)
    stamps = []
    for p in placed:
        st = p.stamp(NAME)
        world.update(st.v)
        stamps.append(st)
    java_preview(world)
    bad = walkable_check(world, placed)
    for b in bad:
        print('!!', b)
    meta = {'version': 1, 'ground': NAME + '_ground', 'buildings': []}
    for f in os.listdir(OUT):
        if f.startswith(NAME + '_') and f.endswith('.stamp'):
            os.remove(os.path.join(OUT, f))
    ground.export((0, 0, 0))
    for p, st in zip(placed, stamps):
        st.export((0, 0, 0))
        ys = [k[1] for k in st.v]
        spots = {nm: [x, y, z, yaw] for nm, (x, y, z, yaw) in p.plan.spots.items()}
        doors = []
        for (x, z, fc) in p.plan.doors:
            du, dv = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[fc]
            doors.append([x, z, x + du, z + dv])
        rooms = [[r, x0, z0, x1, z1, y] for (r, x0, z0, x1, z1, y) in p.plan.rooms]
        e = {'id': p.id, 'stamp': NAME + '_' + p.id, 'kind': p.kind, 'box': list(p.box), 'top': max(ys), 'base': 0, 'facing': 'north',
             'doors': doors, 'spots': spots, 'rooms': rooms, 'sale': False, 'wall_top': getattr(p.plan, 'h', 0)}
        if getattr(p, 'style', None):
            e['style'] = p.style
        meta['buildings'].append(e)
    with open(os.path.join(OUT, NAME + '.json'), 'w', encoding='utf-8') as f:
        json.dump(meta, f, ensure_ascii=False, indent=1)
    plan_image(placed, os.path.join(PREVIEW, NAME + '2_plan.png'))
    if not fast:
        R.render(world, os.path.join(PREVIEW, NAME + '2_iso_se.png'), yaw=0, scale=3)
    towers = [p for p in placed if p.kind == 'house']
    print(len(placed), 'stamps', len(towers), 'towers', len(bridges), 'bridges', len(bad), 'problems')


if __name__ == '__main__':
    main()
