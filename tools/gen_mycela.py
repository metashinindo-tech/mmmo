#!/usr/bin/env python3
"""エルダ大森林の茸の町マイセラ(中心 (−1290, −1440)・地面 72)の作り直し。
依頼者の指示 2026-11-18「次へ(エルダの町を 1 つずつ)。最初の町と同じ作り方(区画整理・広い道・全部の建物の内装・照明・NPC は建物の中)、ファンタジーライフを参考」。
今のまま Java(world/MycelaLayout)に残す物: 町を覆う大茸(傘・裏の灯り・光の穴)と柄(中は冒険者ギルドと茸番モロ・菌読みミコ、螺旋の階段で傘の上の見晴らし)、
北東と北西の苔の崖と洞の家、地面(広場・通り・菌糸と苔・小さな茸と花)、転移地点。放射の通りを幅 5 → 7 に広げた(輪の通りは幅 5)。
ここで組む物: 施設と家(茸の家: 丸い壁と茸の傘。低い丸型と背の高い塔型。依頼者の決定 2026-11-12)、通りの灯り・広場の屋台と長椅子・薬草の庭・鍛冶場の庭。
書く物: mmmo_stamps/mycela_<建物>.stamp・mycela_ground.stamp・mycela.json、tools/preview/mycela2_*.png
区割り(傘の下の環状の町): 柄の周りが広場。東西南北の放射の通りと輪の通り(半径 34)。
  内の輪(広場と輪の通りの間)の斜めの 4 つの角 = 宿(南東、ブラム)・店(北東、リラ)・薬師の塔(北西、ペル)・鍛冶場(南西、ゴルム)。ほかは茸の家。
使い方: python3 tools/gen_mycela.py [--fast]
"""
import json
import math
import os
import random
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_ranch as RN
import gen_town1 as T
import mcrender as R
import town1_facilities as F
import town1_lib as L
import town1_interiors as I
from voxel_lib import AIR, OUT, Stamp, S, axis, slab, stairs

NAME = 'mycela'
PREVIEW = T.PREVIEW
SEED = 1300

# ---- MycelaLayout と同じ形
R_TOWN = 62
STEM_R = 8
PLAZA_R = 16
RING = 34
HALF = 3            # 放射の通りの半幅(幅 7)
RING_HALF = 2       # 輪の通りの半幅(幅 5)
LODE_V = 13
CLIFF_R, ARC_MIN, ARC_MAX = 55.5, 16, 80
R_BUILD = 58        # 建物の傘の届く所(大茸の傘の縁 54 から少し出てよい)
R_WALL = 52         # 建物の壁の届く所
START = (0, 15)


def angle(u, v):
    return math.degrees(math.atan2(u, -v))


def plaza(u, v):
    r = math.hypot(u, v)
    return STEM_R < r <= PLAZA_R


def street(u, v):
    r = math.hypot(u, v)
    if r <= PLAZA_R:
        return False
    if (abs(u) <= HALF or abs(v) <= HALF) and r <= R_TOWN:
        return True
    return abs(r - RING) <= RING_HALF


def cliff(u, v):
    r, a = math.hypot(u, v), abs(angle(u, v))
    return r >= CLIFF_R - 1 and r <= R_TOWN + 0.5 and ARC_MIN - 1 <= a <= ARC_MAX + 1


def kind_at(u, v):
    r = math.hypot(u, v)
    if r > R_TOWN:
        return None
    if r <= STEM_R + 0.5:
        return 'stem'
    if plaza(u, v):
        return 'plaza'
    if street(u, v):
        return 'street'
    if cliff(u, v):
        return 'cliff'
    return 'grass'


class Placed(T.Placed):
    def __init__(self, bid, plan, cu, cv, facing, kind='house', style=None, rad=0):
        n = plan.W
        super().__init__(bid, plan, cu - n // 2, cv - n // 2, facing, kind)
        self.style = style
        self.cu, self.cv, self.rad, self.cr = cu, cv, rad, plan.cr

    def stamp(self):
        st = Stamp(NAME + '_' + self.id)
        st.paste(self.plan.st, self.ox, 0, self.oz, self.rot)
        return st


# ---- 茸の家

PLINTH = ['mossy_cobblestone', 'cobblestone', 'mud_bricks', 'tuff', 'mossy_cobblestone']


def MB(name, faces=True):
    """茸のブロック(面を全部書く。書かないと絵に出ない)。"""
    return S(name, up=faces, down=faces, north=faces, south=faces, east=faces, west=faces)


class Spec:
    def __init__(self, wood):
        self.wood = wood


def mush(name, rad, floors, red, glow, wall, seed, rooms, cap_extra=None):
    """丸い茸の家。正面 = 北(戸は北の壁の真ん中)。壁の 1 段目は継ぎはぎの石、窓は東西南北、塔型は梯子で 2 階へ。
    傘は壁から 2(塔型 3)張り出す。中は rooms(階ごとの部屋の役目 1 つ)で家具を置く。"""
    rnd = random.Random(seed)
    cr = rad + (cap_extra if cap_extra is not None else (3 if floors >= 2 else 2))
    cap_h = 5 if floors >= 2 else 4
    N = 2 * cr + 1
    c = cr
    p = L.Plan(name, N, N)
    p.rnd = random.Random(name)
    p.cr = cr
    H = L.STORY * floors
    p.H = H

    def d(x, z):
        return math.hypot(x - c, z - c)

    def inside(x, z):
        return d(x, z) <= rad + 0.5

    ring = set()
    for x in range(N):
        for z in range(N):
            if inside(x, z) and not all(inside(x + a, z + b) for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                ring.add((x, z))
    door = (c, min(z for (x, z) in ring if x == c))
    for x in range(N):
        for z in range(N):
            if not inside(x, z):
                continue
            if (x, z) in ring:
                p.set(x, 0, z, S(rnd.choice(PLINTH)))
                for y in range(1, H + 1):
                    axis_cell = x == c or z == c
                    if (x, z) == door and y <= 2:
                        continue
                    if y == 1:
                        s = S(rnd.choice(PLINTH))
                    elif axis_cell and (x, z) != door and y % L.STORY == 2:
                        s = L.pane('', 'x' if z in (c - rad, c + rad) or abs(z - c) > abs(x - c) else 'z')
                    else:
                        s = wall
                    p.set(x, y, z, s)
                    p.used.add((x, y, z))
            else:
                p.set(x, 0, z, L.planks('spruce'))
                for y in range(1, H + 1):
                    p.set(x, y, z, AIR)
    # 戸
    dw = rnd.choice(['spruce', 'birch', 'dark_oak'])
    p.set(door[0], 1, door[1], L.door(dw, 'north', 'lower'))
    p.set(door[0], 2, door[1], L.door(dw, 'north', 'upper'))
    p.doors.append((door[0], door[1], 'north'))
    for y in (1, 2):
        p.keep.add((door[0], y, door[1] + 1))
        p.keep.add((door[0], y, door[1] + 2))
    # 2 階の床と梯子(奥の壁沿い)
    lad = (c, max(z for (x, z) in ring if x == c) - 1)
    for f in range(1, floors):
        y = f * L.STORY
        for x in range(N):
            for z in range(N):
                if inside(x, z) and (x, z) not in ring and (x, z) != lad:
                    p.set(x, y, z, L.planks('spruce'))
                    p.used.add((x, y, z))
    if floors > 1:
        for y in range(1, H - L.STORY + 3):
            p.set(lad[0], y, lad[1], S('ladder', facing='north', waterlogged=False))
            p.used.add((lad[0], y, lad[1]))
        for f in range(floors):
            p.keep.add((lad[0], f * L.STORY + 1, lad[1] - 1))
            p.keep.add((lad[0], f * L.STORY + 2, lad[1] - 1))
    # 外のマス(円の外)は家具を置かない
    for x in range(N):
        for z in range(N):
            if not inside(x, z):
                for y in range(1, H + 1):
                    p.used.add((x, y, z))
    # 傘(上は赤に白い斑点か茶、縁は 1 段垂れる、裏はひだ。光る斑点)
    capb = 'red_mushroom_block' if red else 'brown_mushroom_block'
    gills = MB(capb, False)
    # 斑点: 傘の上に丸い塊(赤は白、茶は少なめ。光る家はシュルームライト)
    spots = set()
    for i in range(rnd.randint(5, 8) if red else rnd.randint(2, 4)):
        a, rr = rnd.random() * math.tau, rnd.uniform(0.15, 0.85) * cr
        sx, sz = c + math.cos(a) * rr, c + math.sin(a) * rr
        for x in range(N):
            for z in range(N):
                if math.hypot(x - sx, z - sz) <= rnd.choice([0.8, 1.2, 1.5]):
                    spots.add((x, z))
    for x in range(N):
        for z in range(N):
            dd = d(x, z)
            if dd > cr:
                continue
            top = H + int(round(cap_h * math.sqrt(max(0.0, 1 - (dd / cr) ** 2))))
            under = H + 1 if dd <= rad + 0.5 else (H if dd > cr - 1 else H + 1)
            spot = (x, z) in spots
            for y in range(under, max(under, top) + 1):
                outer = y >= top - 1
                if outer and spot:
                    s = S('shroomlight') if glow else MB('mushroom_stem')
                else:
                    s = MB(capb)
                p.set(x, y, z, s)
            if dd > rad + 0.5:
                p.set(x, under, z, gills)
    # 部屋と家具
    sp = Spec(rnd.choice(['spruce', 'birch', 'dark_oak']))
    k = rad - 1
    for f, role in enumerate(rooms[:floors]):
        if role != 'none':
            L.furnish(p, sp, role, f, c - k, c - k, c + k, c + k)
    p.c, p.rad, p.door = c, rad, door
    return p


def lamp_by_door(p, glow):
    """戸の横の灯り(柵の上に灯籠かシュルームライト)。"""
    x, z = p.door[0] + 2, p.door[1] - 1
    p.set(x, 1, z, L.fence('spruce_fence'))
    p.set(x, 2, z, S('shroomlight') if glow else L.lantern(False))


def inn():
    """宿(ブラム)。丸い 2 階、半径 6。1 階 = 帳場と卓、2 階 = 客室。"""
    p = mush(NAME + '_inn', 6, 2, False, True, MB('mushroom_stem'), 61, ['none', 'bedroom'])
    c = p.c
    zc = c - 2
    for x in range(c - 4, c + 2):
        p.put(x, 1, zc, L.counter('spruce', 'north', 'spruce_planks', 1 + x % 3), force=True)
    p.keep.update({(c + 2, 1, zc), (c + 2, 2, zc)})
    p.spot('bram', c - 2, 1, zc + 1, 180.0)
    for x in range(c - 4, c + 2):
        if p.free(x, 1, zc + 2):
            p.put(x, 1, zc + 2, S('barrel', facing='north', open=False) if x % 2 else L.shelf('spruce', 'north'))
    for (tx, tz) in ((c + 3, c - 1), (c + 3, c + 3), (c - 2, c + 3)):
        if p.free(tx, 1, tz):
            p.put(tx, 1, tz, L.table('spruce'))
            F.put_on(p, tx, 2, tz, L.cup('wood', 'north', 2))
            for (dx, dz, fc) in ((-1, 0, 'east'), (1, 0, 'west'), (0, 1, 'north')):
                if p.free(tx + dx, 1, tz + dz):
                    p.put(tx + dx, 1, tz + dz, L.chair('spruce', fc, 'red'))
    p.rooms.append(('tavern', c - 5, c - 5, c + 5, c + 5, 1))
    F.sign_bracket(p, c - 3, 4, c - 6, S('barrel', facing='up', open=False), 'north')
    lamp_by_door(p, True)
    return p


def shop():
    """店(リラ)。丸い平屋、半径 6。売り台と棚、樽。"""
    p = mush(NAME + '_shop', 6, 1, True, False, S('birch_planks'), 62, ['none'])
    c = p.c
    zc = c - 1
    for x in range(c - 3, c + 3):
        p.put(x, 1, zc, L.counter('birch', 'north', 'birch_planks', 1 + x % 3), force=True)
    p.keep.update({(c + 3, 1, zc), (c + 3, 2, zc)})
    p.spot('lila', c - 1, 1, zc + 1, 180.0)
    for x in range(c - 4, c + 5):
        for z in (c + 3, c + 4):
            if p.free(x, 1, z):
                p.put(x, 1, z, L.shelf('birch', 'north') if (x + z) % 2 else S('barrel', facing='up', open=False))
    for x in (c - 4, c + 4):
        for z in (c - 1, c + 1):
            if p.free(x, 1, z):
                p.put(x, 1, z, S('barrel', facing='up', open=False))
    p.rooms.append(('shop', c - 5, c - 5, c + 5, c + 5, 1))
    F.sign_bracket(p, c - 3, 4, c - 6, S('barrel', facing='up', open=False), 'north')
    lamp_by_door(p, False)
    return p


def apothecary():
    """薬師の塔(ペル)。丸い 3 階、半径 5。1 階 = 調合(大釜・醸造台・棚)、2 階 = 書斎、3 階 = 寝室。光る斑点の傘。"""
    p = mush(NAME + '_apothecary', 5, 3, True, True, S('calcite'), 63, ['none', 'study', 'bedroom'], cap_extra=3)
    c = p.c
    p.put(c, 1, c, S('water_cauldron', level=3))
    for (x, z, s) in ((c - 3, c - 1, S('brewing_stand', has_bottle_0=True, has_bottle_1=False, has_bottle_2=True)),
                      (c - 3, c + 1, S('brewing_stand', has_bottle_0=False, has_bottle_1=True, has_bottle_2=False)),
                      (c + 3, c - 1, L.shelf('spruce', 'west')), (c + 3, c + 1, L.shelf('spruce', 'west')),
                      (c - 2, c + 3, S('barrel', facing='up', open=False)), (c + 2, c + 3, L.counter('spruce', 'north', 'spruce_planks', 1))):
        p.put(x, 1, z, s)
    F.put_on(p, c + 2, 2, c + 3, S('potted_red_mushroom'))
    x, z = RN.find_spot(p, [(c - 1, c + 1), (c + 1, c + 1), (c - 1, c - 1), (c + 1, c - 1)])
    p.spot('pell', x, 1, z, 180.0)
    p.rooms.append(('apothecary', c - 4, c - 4, c + 4, c + 4, 1))
    lamp_by_door(p, True)
    return p


def smithy():
    """鍛冶場(ゴルム)。丸い平屋、半径 6、丸石の壁、石の煙突。炉(溶鉱炉)・金床・砥石・水の大釜・道具の棚。"""
    p = mush(NAME + '_smithy', 6, 1, False, False, S('cobblestone'), 64, ['none'])
    c = p.c
    for (x, z, s) in ((c - 2, c + 4, S('blast_furnace', facing='north', lit=True)), (c - 1, c + 4, S('blast_furnace', facing='north', lit=True)),
                      (c, c + 1, S('anvil', facing='east')), (c + 3, c + 2, S('grindstone', face='floor', facing='north')),
                      (c + 2, c + 4, S('water_cauldron', level=3)), (c - 4, c, S('smithing_table')), (c + 4, c, S('barrel', facing='up', open=False)),
                      (c + 4, c - 1, L.shelf('spruce', 'west'))):
        p.put(x, 1, z, s, force=True)
    # 煙突(奥の壁から傘の上へ)
    for y in range(1, p.H + 9):
        p.set(c - 2, y, c + 5, S('cobblestone') if y <= p.H + 5 else S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True,
                                                                         waterlogged=False))
    x, z = RN.find_spot(p, [(c - 1, c + 2), (c + 1, c + 2), (c, c + 3), (c - 1, c)])
    p.spot('gorm', x, 1, z, 180.0)
    p.rooms.append(('smithy', c - 5, c - 5, c + 5, c + 5, 1))
    F.sign_bracket(p, c - 3, 4, c - 6, S('anvil', facing='north'), 'north')
    lamp_by_door(p, False)
    return p


# ---- 区割り

def layout():
    pl = []
    disks = []       # (cu, cv, 壁の半径, 傘の半径, 戸の前 (u, v))

    def toward(cu, cv):
        """中心へ向く面。"""
        if abs(cu) >= abs(cv):
            return 'west' if cu > 0 else 'east'
        return 'north' if cv > 0 else 'south'

    def doorstep(cu, cv, rad, facing):
        du, dv = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[facing]
        return cu + du * (rad + 2), cv + dv * (rad + 2)

    def fits(cu, cv, rad, cr, facing, house=False):
        for u in range(cu - cr - 1, cu + cr + 2):
            for v in range(cv - cr - 1, cv + cr + 2):
                dd = math.hypot(u - cu, v - cv)
                if dd > cr + 0.5:
                    continue
                if math.hypot(u, v) > R_BUILD or cliff(u, v) or dd <= rad + 0.5 and math.hypot(u, v) > R_WALL:
                    return False
                if dd <= rad + 1.5 and kind_at(u, v) != 'grass':
                    return False
                if math.hypot(u, v) <= STEM_R + 1.5:
                    return False
        su, sv = doorstep(cu, cv, rad, facing)
        if kind_at(su, sv) not in ('grass', 'street', 'plaza'):
            return False
        for i, (pu, pv, prad, pcr, ps) in enumerate(disks):
            dd = math.hypot(cu - pu, cv - pv)
            # 傘は少し重なってよい(房になって生える: 前のまま)。壁は 3 以上離す(施設のそばは 4)
            both = house and pl[i].kind == 'house'
            if dd < max(rad + prad + (3 if both else 4), cr + pcr - 2):
                return False
            if math.hypot(ps[0] - cu, ps[1] - cv) <= cr + 0.5 or math.hypot(su - pu, sv - pv) <= pcr + 0.5:
                return False
        return True

    def add(bid, plan, cu, cv, facing, kind, style=None, force=False):
        rad, cr = plan.rad, plan.cr
        if not force and not fits(cu, cv, rad, cr, facing):
            return None
        pp = Placed(bid, plan, cu, cv, facing, kind, style, rad)
        pl.append(pp)
        disks.append((cu, cv, rad, cr, doorstep(cu, cv, rad, facing)))
        return pp

    # 施設(内の輪の斜めの角)
    for (bid, mk, cu, cv) in (('inn', inn, 17, 17), ('shop', shop, 17, -17), ('apothecary', apothecary, -17, -17), ('smithy', smithy, -17, 17)):
        plan = mk()
        if not add(bid, plan, cu, cv, toward(cu, cv), 'facility'):
            raise SystemExit(f'{bid} が置けない ({cu},{cv})')
    # 家: 内の輪と外の輪を、角度を少しずつ回して詰める
    n = 0
    rnd = random.Random(SEED)
    for (rr, jit) in ((25, 2), (43, 1), (50, 1), (47, 2)):
        for i in range(0, 360, 2):
            a = math.radians(i)
            q = rnd.random()
            tall = q < 0.35
            rad = rnd.choice([3, 4]) if tall else rnd.choice([4, 5])
            cr = rad + (3 if tall else 2)
            rj = rr + rnd.randint(-jit, jit)
            cu, cv = int(round(math.sin(a) * rj)), int(round(-math.cos(a) * rj))
            facing = toward(cu, cv)
            if not fits(cu, cv, rad, cr, facing, True):
                continue
            red, glow = rnd.random() < 0.5, rnd.random() < 0.2
            wall = rnd.choice([MB('mushroom_stem'), MB('mushroom_stem'), MB('mushroom_stem'), S('birch_planks'), S('calcite')])
            rooms = ['kitchen', 'bedroom'] if tall else [rnd.choice(['living', 'kitchen'])]
            plan = mush(NAME + '_h%d' % n, rad, 2 if tall else 1, red, glow, wall, 300 + n, rooms)
            if rnd.random() < 0.5:
                lamp_by_door(plan, glow)
            add('h%d' % n, plan, cu, cv, facing, 'house', 'tall' if tall else 'round', force=True)
            n += 1
    return pl


# ---- 飾り

def lamp(g, u, v, glow=False):
    """茸の柄の灯り(柄 2 段にシュルームライトか、柵に灯籠)。"""
    if glow:
        g.set(u, 1, v, MB('mushroom_stem'))
        g.set(u, 2, v, MB('mushroom_stem'))
        g.set(u, 3, v, S('shroomlight'))
    else:
        g.set(u, 1, v, S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
        g.set(u, 2, v, L.fence('spruce_fence'))
        g.set(u, 3, v, L.lantern(False))


def build_ground(placed):
    g = Stamp(NAME + '_ground')
    rnd = random.Random(SEED)
    kinds = {}
    busy = set()
    for p in placed:
        for u in range(p.cu - p.cr - 1, p.cu + p.cr + 2):
            for v in range(p.cv - p.cr - 1, p.cv + p.cr + 2):
                if math.hypot(u - p.cu, v - p.cv) <= p.cr + 1:
                    busy.add((u, v))
        for (x, z, fc) in p.plan.doors:
            u, v = p.world(x, z)
            du, dv = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[T.rotate_dir(fc, p.rot)]
            for i in range(1, 4):
                busy.add((u + du * i, v + dv * i))
    for u in range(-R_TOWN, R_TOWN + 1):
        for v in range(-R_TOWN, R_TOWN + 1):
            k = kind_at(u, v)
            if k is not None:
                kinds[(u, v)] = k

    def free(u, v):
        return kinds.get((u, v)) == 'grass' and (u, v) not in busy

    # 広場: 斜めの 4 つに屋台、長椅子(転移地点の周りの半径 5 は空ける)
    for k, (a, col, good) in enumerate(((45, ('red', 'white'), MB('red_mushroom_block')), (135, ('blue', 'white'), S('barrel', facing='up', open=False)),
                                         (225, ('yellow', 'white'), S('pumpkin')), (315, ('green', 'white'), MB('brown_mushroom_block')))):
        r = math.radians(a)
        u, v = int(round(math.sin(r) * 12)), int(round(-math.cos(r) * 12))
        st = F.stall('stall', good, col)
        g.paste(st.st, u - 1, 0, v - 1, 0)
    for (u, v, f) in ((-6, 13, 'east'), (6, 13, 'west'), (-13, -6, 'east'), (13, -6, 'west')):
        if math.hypot(u, v - LODE_V) > 5:
            g.set(u, 1, v, L.bench('spruce', f))
    # 通りの灯り(放射の通りの両脇 8 おき、輪の通りの外側 20 度おき)
    for t in range(20, 60, 8):
        for (u, v) in ((HALF + 1, t), (-HALF - 1, t), (HALF + 1, -t), (-HALF - 1, -t), (t, HALF + 1), (t, -HALF - 1), (-t, HALF + 1), (-t, -HALF - 1)):
            if free(u, v) and math.hypot(u, v) <= 56:
                lamp(g, u, v, (t // 8) % 2 == 0)
                busy.add((u, v))
    for i in range(10, 360, 20):
        a = math.radians(i)
        u, v = int(round(math.sin(a) * (RING + RING_HALF + 1))), int(round(-math.cos(a) * (RING + RING_HALF + 1)))
        if free(u, v):
            lamp(g, u, v, i % 40 == 10)
            busy.add((u, v))
    # 薬師の塔の薬草の庭(塔の周りの半円、柵で囲む)と鍛冶場の庭(薪と金床)
    for p in placed:
        if p.id == 'apothecary':
            for u in range(p.cu - p.cr - 4, p.cu + p.cr + 5):
                for v in range(p.cv - p.cr - 4, p.cv + p.cr + 5):
                    dd = math.hypot(u - p.cu, v - p.cv)
                    if p.cr + 1.5 < dd <= p.cr + 4.5 and kinds.get((u, v)) == 'grass' and (u, v) not in busy or \
                            p.cr + 0.5 < dd <= p.cr + 1.5 and kinds.get((u, v)) == 'grass' and (u, v) not in busy:
                        side = (u - p.cu) * (p.cu) + (v - p.cv) * (p.cv)
                        if side <= 0:
                            continue
                        g.set(u, 1, v, L.fence('spruce_fence') if dd > p.cr + 3.5 else S(rnd.choice(['allium', 'lily_of_the_valley', 'azure_bluet', 'fern',
                                                                                                  'blue_orchid', 'red_mushroom', 'brown_mushroom'])))
                        if dd <= p.cr + 3.5:
                            g.set(u, 0, v, S('podzol') if (u + v) % 3 else S('rooted_dirt'))
                        busy.add((u, v))
        if p.id == 'smithy':
            for (du, dv, s) in ((-p.cr - 2, 0, axis('oak_log', 'x')), (-p.cr - 2, 1, axis('oak_log', 'x')), (-p.cr - 2, -1, S('chipped_anvil', facing='north')),
                                (0, p.cr + 2, S('barrel', facing='up', open=False))):
                u, v = p.cu + du, p.cv + dv
                if free(u, v):
                    g.set(u, 1, v, s)
                    busy.add((u, v))
    # 家の横の物(薪・樽・植木鉢の柵)
    for p in placed:
        if p.kind != 'house':
            continue
        for (du, dv) in ((p.cr + 1, 2), (-p.cr - 1, -2)):
            u, v = p.cu + du, p.cv + dv
            if free(u, v) and rnd.random() < 0.6:
                g.set(u, 1, v, rnd.choice([S('barrel', facing='up', open=False), axis('spruce_log', 'x'), S('composter', level=3)]))
                busy.add((u, v))
    return g, kinds


def walkable_check(world, placed):
    def solid(s):
        if s is None or s == AIR:
            return False
        b = s.split('[')[0].split(':')[-1]
        if any(k in b for k in ('carpet', 'flower', 'tulip', 'poppy', 'daisy', 'orchid', 'allium', 'bluet', 'cornflower', 'lily_of', 'dandelion',
                                'short_grass', 'fern', 'pressure_plate', 'rail', 'torch', 'vine', 'petals', 'mushroom[', 'ladder')) or b in ('red_mushroom', 'brown_mushroom'):
            return False
        return not (b.endswith('_door') or b.endswith('fence_gate'))

    def stand(u, y, v):
        below = world.get((u, y - 1, v))
        if below is None and y == 1 and kind_at(u, v) not in (None,):
            below = 'minecraft:grass_block'
        return solid(below) and not solid(world.get((u, y, v))) and not solid(world.get((u, y + 1, v)))

    start = (START[0], 1, START[1])
    seen = {start}
    stack = [start]
    while stack:
        u, y, v = stack.pop()
        for du, dv in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                n = (u + du, y + dy, v + dv)
                if n in seen or n[1] < 0 or n[1] > 20 or math.hypot(n[0], n[2]) > R_TOWN:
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
            u, v = p.world(x, z)
            if not stand(u, y, v):
                bad.append(f'{p.id}:{name} の立つ所が空いていない ({u},{y},{v})')
            elif not any((u + du, y, v + dv) in seen for du in (-1, 0, 1) for dv in (-1, 0, 1)):
                bad.append(f'{p.id}:{name} へ行けない ({u},{y},{v})')
        for (x, z, fc) in p.plan.doors:
            u, v = p.world(x, z)
            if not any((u + du, 1, v + dv) in seen for du in (-1, 0, 1) for dv in (-1, 0, 1)):
                bad.append(f'{p.id} の戸口へ行けない ({u},{v})')
    return bad


def preview_world(world, kinds):
    """絵と検査のための Java の物(柄の壁・崖・地面)。型には入れない。"""
    for (u, v), k in kinds.items():
        if (u, 0, v) not in world:
            world[(u, 0, v)] = {'plaza': 'minecraft:mud_bricks', 'street': 'minecraft:dirt_path', 'stem': 'minecraft:spruce_planks'}.get(k, 'minecraft:mycelium')
        r = math.hypot(u, v)
        if k == 'stem' and r > 6.5 and not (v > 0 and abs(u) <= 1):
            for y in range(1, 12):
                world[(u, y, v)] = 'minecraft:mushroom_stem'
        if k == 'cliff' and r >= CLIFF_R and ARC_MIN <= abs(angle(u, v)) <= ARC_MAX:
            for y in range(1, 12):
                world[(u, y, v)] = 'minecraft:mossy_cobblestone'


def plan_image(placed, kinds, out):
    from PIL import Image, ImageDraw
    s = 5
    n = 2 * R_TOWN + 1
    im = Image.new('RGB', (n * s, n * s), (60, 70, 60))
    d = ImageDraw.Draw(im)
    for (u, v), k in kinds.items():
        c = {'stem': (230, 230, 220), 'plaza': (200, 170, 140), 'street': (175, 150, 105), 'cliff': (100, 110, 90)}.get(k, (120, 100, 140))
        d.rectangle([(u + R_TOWN) * s, (v + R_TOWN) * s, (u + R_TOWN + 1) * s - 1, (v + R_TOWN + 1) * s - 1], fill=c)
    for p in placed:
        c = (210, 120, 60) if p.kind == 'facility' else (190, 60, 60) if 'red' in str(p.plan.st.v.get((p.plan.c, p.plan.H + 2, p.plan.c), '')) else (160, 120, 80)
        r1 = p.cr
        d.ellipse([(p.cu - r1 + R_TOWN) * s, (p.cv - r1 + R_TOWN) * s, (p.cu + r1 + R_TOWN + 1) * s, (p.cv + r1 + R_TOWN + 1) * s], fill=c, outline=(30, 20, 20))
        d.text(((p.cu + R_TOWN) * s - 6, (p.cv + R_TOWN) * s - 4), p.id, fill=(0, 0, 0))
    im.save(out)


def main():
    fast = '--fast' in sys.argv
    placed = layout()
    for p in placed:
        I.dress_rooms(p.plan)   # 施設の内装(依頼者の指示 2026-12-08「他の地域にも作ろう」)
        L.light_rooms(p.plan)
    ground, kinds = build_ground(placed)
    world = dict(ground.v)
    stamps = []
    for p in placed:
        st = p.stamp()
        world.update(st.v)
        stamps.append(st)
    preview_world(world, kinds)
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
        top = max((y for (x, y, z) in p.plan.st.v), default=0)
        spots = {}
        for name, (x, y, z, yaw) in p.plan.spots.items():
            u, v = p.world(x, z)
            spots[name] = [u, y, v, T.yaw_rot(yaw, p.rot)]
        doors = []
        for (x, z, fc) in p.plan.doors:
            u, v = p.world(x, z)
            du, dv = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[T.rotate_dir(fc, p.rot)]
            doors.append([u, v, u + du, v + dv])
        rooms = []
        for (role, x0, z0, x1, z1, y) in p.plan.rooms:
            a, b = p.world(x0, z0), p.world(x1, z1)
            rooms.append([role, min(a[0], b[0]), min(a[1], b[1]), max(a[0], b[0]), max(a[1], b[1]), y])
        e = {'id': p.id, 'stamp': NAME + '_' + p.id, 'kind': p.kind, 'box': list(p.box), 'top': top, 'facing': T.rotate_dir('north', p.rot),
             'doors': doors, 'spots': spots, 'rooms': rooms, 'sale': False, 'wall_top': p.plan.H, 'center': [p.cu, p.cv], 'rad': p.rad}
        if p.style:
            e['style'] = p.style
        meta['buildings'].append(e)
    with open(os.path.join(OUT, NAME + '.json'), 'w', encoding='utf-8') as f:
        json.dump(meta, f, ensure_ascii=False, indent=1)
    plan_image(placed, kinds, os.path.join(PREVIEW, NAME + '2_plan.png'))
    if not fast:
        R.render(world, os.path.join(PREVIEW, NAME + '2_iso_se.png'), yaw=0, scale=4)
        R.render({k: v for k, v in world.items() if abs(k[0] - 17) <= 12 and abs(k[2] - 17) <= 12}, os.path.join(PREVIEW, NAME + '2_inn.png'), yaw=0, scale=8)
    houses = [p for p in placed if p.kind == 'house']
    print(len(placed), 'buildings', len(houses), 'houses', len(bad), 'problems', {s: sum(1 for p in houses if p.style == s) for s in ('round', 'tall')})


if __name__ == '__main__':
    main()
