#!/usr/bin/env python3
"""エルダ大森林の村の建物の作り直し(依頼者の指示 2026-11-18「次へ(エルダの村を 1 つずつ)。最初の町と同じ作り方: 全部の建物の内装・照明・NPC は建物の中。施設はそれと分かるように」)。
村ごとの大きな形(大木・吊り橋・湖・洞など)は今のまま Java。ここで書くのは地上の建物の型(回し済み)と飾りの型と一覧(TownPlan と同じ形)。
  src/main/resources/mmmo_stamps/<村>_<建物>.stamp、<村>_ground.stamp、<村>.json
座標: u = 東、v = 南(村の中心から)、y = 村の地面(site の y)からの高さ。
使い方: python3 tools/gen_elda_villages.py <村>...(今は canopia)
"""
import math
import os
import random
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_ranch as RN
import gen_town1 as T
import gen_villages as V
import mcrender as R
import town1_facilities as F
import town1_lib as L
from voxel_lib import AIR, OUT, Stamp, S, axis, slab, stairs

PREVIEW = T.PREVIEW


def place(bid, plan, cu, cv, door, kind='house', y=0):
    """中心 (cu, cv)、戸の向き door(0 北・1 東・2 南・3 西)。型の正面(北)を door の向きへ回す。"""
    h = (plan.W - 1) // 2
    a, b = h, h
    for _ in range(door):
        a, b = -b, a
    return V.Placed(bid, plan, cu - a, y, cv - b, door, kind)


# ---- カノピア(樹上の村: 大木の輪の地上の小屋。CanopiaLayout と同じ置き場所)

CANOPIA_G = 70


def cabin(name, half, floors, seed, rooms, wall_kind=0):
    """森の小屋(正方形、1 段目は苔の丸石、壁は皮を剥いだ唐檜・唐檜の板・唐檜の丸太、角は濃い樫の丸太、四方から上がる濃い樫の屋根、てっぺんに苔)。
    正面 = 北(戸は北の壁の真ん中)。2 階は奥の壁沿いの階段。部屋は階ごとに rooms の 1 つ。"""
    W = 2 * half + 1
    H = L.STORY * floors
    p = L.Plan(name, W, W)
    p.rnd = random.Random(name)
    rnd = random.Random(seed)
    wall = [L.stripped('spruce'), L.planks('spruce'), L.log('spruce')][wall_kind % 3]
    c = half
    for x in range(W):
        for z in range(W):
            edge = x in (0, W - 1) or z in (0, W - 1)
            corner = x in (0, W - 1) and z in (0, W - 1)
            p.set(x, 0, z, S('mossy_cobblestone') if edge else L.planks('spruce'))
            for y in range(1, H + 1):
                if edge:
                    if corner:
                        s = L.log('dark_oak')
                    elif y % L.STORY == 0:
                        s = L.stripped('dark_oak', 'x' if z in (0, W - 1) else 'z')
                    elif y == 1:
                        s = S('mossy_cobblestone')
                    elif y % L.STORY == 2 and (x % 2 == 0 if z in (0, W - 1) else z % 2 == 0) and not (z == 0 and x == c):
                        s = L.pane('', 'x' if z in (0, W - 1) else 'z')
                    else:
                        s = wall
                    p.set(x, y, z, s)
                    p.used.add((x, y, z))
                else:
                    p.set(x, y, z, AIR)
    p.set(c, 1, 0, L.door('dark_oak', 'north', 'lower'))
    p.set(c, 2, 0, L.door('dark_oak', 'north', 'upper'))
    p.doors.append((c, 0, 'north'))
    for y in (1, 2):
        p.keep.update({(c, y, 1), (c, y, 2), (c, y, c)})
    # 2 階の床と階段(奥の壁沿い、西から東へ上がる)
    for f in range(1, floors):
        y0 = f * L.STORY
        for x in range(1, W - 1):
            for z in range(1, W - 1):
                p.set(x, y0, z, L.planks('spruce'))
                p.used.add((x, y0, z))
        V.stair_up(p, 1, W - 2, y0 - L.STORY, y0, 'east', rail_z=W - 3, wood='spruce')
    # 屋根(寄棟の濃い樫、てっぺんに苔)
    top = F.hip(p, 0, 0, W - 1, W - 1, H + 1, 'dark')
    for (x, y, z), s in list(p.st.v.items()):
        if y == top - 1 and s and 'slab' in s and abs(x - c) <= 1 and abs(z - c) <= 1:
            p.st.set(x, y, z, S('moss_block'))
    # 戸の横の灯り(柵の上の灯籠)
    p.set(c + 2, 1, -2, L.fence('spruce_fence'))
    p.set(c + 2, 2, -2, L.lantern(False))
    # 部屋と家具
    sp = L.Spec(wood='spruce')
    for f, role in enumerate(rooms[:floors]):
        if role != 'none':
            L.furnish(p, sp, role, f, 1, 1, W - 2, W - 2)
    p.c, p.H = c, H
    return p


def canopia_shop():
    """よろず屋(ティモ)。半径 4 の平屋。売り台・棚・樽、戸の脇の看板(樽)。"""
    p = cabin('canopia_shop', 4, 1, 1, ['none'], 1)
    W = p.W
    zc = 4
    for x in range(1, W - 1):
        if x == W - 2:
            p.keep.update({(x, 1, zc), (x, 2, zc)})
            continue
        if (x, 1, zc) not in p.keep:
            p.put(x, 1, zc, L.counter('spruce', 'north', 'spruce_planks', 1 + x % 3), force=True)
    p.spot('timo', 2, 1, zc + 1, 180.0)
    for x in range(1, W - 1):
        if p.free(x, 1, W - 2):
            p.put(x, 1, W - 2, L.shelf('spruce', 'north') if x % 2 else S('barrel', facing='up', open=False))
    for z in (1, 2):
        for x in (1, W - 2):
            if p.free(x, 1, z):
                p.put(x, 1, z, S('barrel', facing='up', open=False))
    p.rooms.append(('shop', 1, 1, W - 2, W - 2, 1))
    V.sign(p, 2, 3, -1, S('barrel', facing='up', open=False), 'north')
    return p


def canopia_inn():
    """宿(ヘーゼル)。半径 4 の 2 階。1 階 = 帳場と卓、2 階 = 客室。看板(樽)。"""
    p = cabin('canopia_inn', 4, 2, 2, ['none', 'bedroom'], 0)
    W = p.W
    zc = 4
    for x in range(1, 5):
        if (x, 1, zc) not in p.keep:
            p.put(x, 1, zc, L.counter('spruce', 'north', 'spruce_planks', 1 + x % 3), force=True)
    p.keep.update({(5, 1, zc), (5, 2, zc)})
    p.spot('hazel', 2, 1, zc + 1, 180.0)
    for x in (1, 3):
        if p.free(x, 1, zc + 2):
            p.put(x, 1, zc + 2, S('barrel', facing='north', open=False))
    for (tx, tz) in ((6, 2),):
        p.put(tx, 1, tz, L.table('spruce'))
        F.put_on(p, tx, 2, tz, L.cup('wood', 'north', 2))
        for (dx, dz, fc) in ((-1, 0, 'east'), (1, 0, 'west')):
            if p.free(tx + dx, 1, tz + dz):
                p.put(tx + dx, 1, tz + dz, L.chair('spruce', fc, 'green'))
    p.rooms.append(('tavern', 1, 1, W - 2, W - 2, 1))
    V.sign(p, 2, 3, -1, S('barrel', facing='up', open=False), 'north')
    return p


def canopia_house(bid, half, seed, npc=None):
    roles = [['living'], ['kitchen'], ['living'], ['kitchen'], ['living']][seed % 5]
    p = cabin('canopia_' + bid, half, 1, seed, roles, seed)
    if npc:
        x, z = V.find_spot(p, [(p.c - 1, 2), (p.c + 1, 2), (p.c - 1, 3), (p.c + 1, 3)], 1)
        p.spot(npc, x, 1, z, 180.0)
    return p


def canopia():
    out = []
    # 内の輪(半径 16、0・60・120・240・300 度)と輪の外(半径 35、120・240 度)。戸は中心へ(CanopiaLayout.buildings と同じ)
    def toward(cu, cv):
        if abs(cu) >= abs(cv):
            return 3 if cu > 0 else 1
        return 0 if cv > 0 else 2

    ids = ['shop', 'house_0', 'inn', None, 'house_1', 'house_2']
    for k in range(6):
        if ids[k] is None:
            continue
        a = math.radians(60 * k)
        cu, cv = int(round(math.sin(a) * 16)), int(round(-math.cos(a) * 16))
        bid = ids[k]
        if bid == 'shop':
            plan, kind = canopia_shop(), 'facility'
        elif bid == 'inn':
            plan, kind = canopia_inn(), 'facility'
        else:
            plan, kind = canopia_house(bid, 3, k, 'willow' if bid == 'house_0' else None), 'house'
        out.append(place(bid, plan, cu, cv, toward(cu, cv), kind))
    for k in (2, 4):
        a = math.radians(60 * k)
        cu, cv = int(round(math.sin(a) * 35)), int(round(-math.cos(a) * 35))
        bid = 'house_' + ('3' if k == 2 else '4')
        out.append(place(bid, canopia_house(bid, 3, k + 6), cu, cv, toward(cu, cv)))
    deco = Stamp('canopia_ground')
    # 広場の長椅子(転移地点の周りは空ける)
    for (u, v, f) in ((-4, 3, 'east'), (4, 3, 'west')):
        deco.set(u, 1, v, L.bench('spruce', f))
    return 'canopia', CANOPIA_G, out, deco


# ---- ノル(丘の穴の村: 丘・池・畑・大樹は NollLayout のまま。穴の家と草屋根の丸い家を型に)

NOLL_G = 80
NOLL_HILLS = [(-22, -12, 16, 12, 12), (22, -12, 16, 12, 12), (0, 26, 24, 10, 11), (0, -32, 15, 8, 9)]
NOLL_PORCH, NOLL_ROOM_H = 3, 3
# 部屋の半径(作り直し 2026-11-18 で、丘に覆われる所まで広げた: NollLayout.burrows と同じ。北の丘の 2 軒は前から壁が少し出ている)
NOLL_ROOM = {'inn': 5.5, 'shop': 5.0, 'house_0': 4.0, 'house_1': 4.0, 'house_3': 4.5}
NOLL_HOUSE_R = 3.5


def noll_hill(u, v):
    h = 0.0
    for (cu, cv, rx, rz, hh) in NOLL_HILLS:
        du, dv = (u - cu) / rx, (v - cv) / rz
        e = du * du + dv * dv
        if e < 1:
            h = max(h, hh * math.sqrt(1 - e))
    return h


def noll_top(u, v):
    return int(math.floor(noll_hill(u, v) + 0.5))


DIRS = {0: (0, -1), 1: (1, 0), 2: (0, 1), 3: (-1, 0)}
FACE = {0: 'north', 1: 'east', 2: 'south', 3: 'west'}


def noll_burrows():
    """NollLayout.burrows と同じ置き場所(丘の中心から外向きへ、高さが 6.5 未満になる手前が正面)。"""
    spec = [('inn', 2, 0, 0), ('house_0', 2, -13, 0), ('house_1', 2, 13, 0), ('shop', 0, -4, 1), ('house_2', 0, 6, 1),
            ('house_3', 1, -4, 3), ('house_4', 1, 6, 3), ('house_5', 3, -7, 2), ('house_6', 3, 7, 2)]
    out = []
    for (bid, hill, lat, door) in spec:
        cu, cv, rx, rz, hh = NOLL_HILLS[hill]
        dx, dz = DIRS[door]
        u = cu + lat if dx == 0 else cu
        v = cv + lat if dz == 0 else cv
        for _ in range(40):
            nu, nv = u + dx, v + dz
            du, dv = (nu - cu) / rx, (nv - cv) / rz
            e = du * du + dv * dv
            if (hh * math.sqrt(1 - e) if e < 1 else 0) < 6.5:
                break
            u, v = nu, nv
        out.append((bid, u, v, door, NOLL_ROOM.get(bid, NOLL_HOUSE_R)))
    return out


def noll_burrow(bid, fu, fv, door, rr, seed, role, npc=None):
    """穴の家(村の中心の座標で組む)。玄関先(掘り下げ・石の土留め・花・灯り)、丸い枠と丸い扉の正面、通路、丸い部屋(板の床・壁・天井)、煙突。"""
    p = L.Plan('noll_' + bid, 1, 1)
    p.rnd = random.Random('noll_' + bid)
    rnd = random.Random(seed)
    dx, dz = DIRS[door]
    wood_n = ['oak', 'spruce', 'birch'][seed % 3]
    wood = L.planks(wood_n)
    dw = ['oak', 'spruce', 'dark_oak', 'jungle'][(seed >> 2) % 4]
    back = math.ceil(rr) + 2
    c = (fu - dx * back, fv - dz * back)

    def a_(u, v):
        return (u - fu) * dx + (v - fv) * dz

    def l_(u, v):
        return (u - fu) * -dz + (v - fv) * dx

    def world(a, lat):
        return fu + dx * a - dz * lat, fv + dz * a + dx * lat

    # 玄関先
    for a in range(1, NOLL_PORCH + 1):
        for lat in range(-4, 5):
            u, v = world(a, lat)
            top = noll_top(u, v)
            if abs(lat) <= 3:
                for y in range(1, max(top, 0) + 2):
                    p.set(u, y, v, AIR)
                p.set(u, 0, v, S('dirt_path') if abs(lat) <= 1 else S('grass_block', snowy=False))
                if abs(lat) >= 2 and a <= NOLL_PORCH - 1:
                    p.set(u, 1, v, S(rnd.choice(['poppy', 'dandelion', 'cornflower', 'short_grass'])))
                if a == 1 and abs(lat) == 3:
                    p.set(u, 1, v, L.fence('oak_fence'))
                    p.set(u, 2, v, L.lantern(False))
            elif top >= 1:
                for y in range(1, top + 1):
                    p.set(u, y, v, S('mossy_cobblestone') if rnd.random() < 0.4 else S('mossy_stone_bricks'))
    # 正面(丸い枠・丸い扉・丸窓)
    for lat in range(-3, 4):
        u, v = world(0, lat)
        p.set(u, 0, v, S('stone_bricks'))
        for y in range(1, 5):
            ring = math.hypot(lat, y - 2.5)
            if lat == 0 and y <= 2:
                s = L.door(dw, FACE[door], 'lower' if y == 1 else 'upper')
            elif abs(lat) == 2 and y == 2:
                s = L.pane('', 'x' if dx == 0 else 'z')
            elif abs(ring - 2.3) < 0.6:
                s = L.stripped('oak', 'x' if dx != 0 else 'z')
            else:
                s = wood
            p.set(u, y, v, s)
            p.used.add((u, y, v))
    p.doors.append((fu, fv, FACE[door]))
    k = int(math.floor(rr))
    # 丸い部屋
    for u in range(c[0] - k - 2, c[0] + k + 3):
        for v in range(c[1] - k - 2, c[1] + k + 3):
            d = math.hypot(u - c[0], v - c[1])
            if d <= rr:
                p.set(u, 0, v, wood)
                for y in range(1, NOLL_ROOM_H + 1):
                    p.set(u, y, v, AIR)
                p.set(u, NOLL_ROOM_H + 1, v, wood)
            elif d <= rr + 1:
                for y in range(0, NOLL_ROOM_H + 2):
                    p.set(u, y, v, wood)
            if d > rr:
                for y in range(1, NOLL_ROOM_H + 1):
                    p.used.add((u, y, v))
    # 通路(正面の裏から部屋まで。幅 1、壁と天井は板。部屋の壁の輪より後に組む: 輪が通路を塞がないように)
    a = -1
    while math.hypot(*(world(a, 0)[0] - c[0], world(a, 0)[1] - c[1])) > rr:
        for lat in (-1, 0, 1):
            u, v = world(a, lat)
            if lat != 0 and math.hypot(u - c[0], v - c[1]) <= rr:
                continue
            p.set(u, 0, v, wood)
            for y in range(1, NOLL_ROOM_H + 1):
                p.set(u, y, v, AIR if lat == 0 and y <= 2 else wood)
                p.used.add((u, y, v))
            p.set(u, NOLL_ROOM_H + 1, v, wood)
        p.keep.update({(world(a, 0)[0], 1, world(a, 0)[1]), (world(a, 0)[0], 2, world(a, 0)[1])})
        p.used.discard((world(a, 0)[0], 1, world(a, 0)[1]))
        p.used.discard((world(a, 0)[0], 2, world(a, 0)[1]))
        a -= 1
    ent = world(a, 0)
    for y in (1, 2):
        p.keep.update({(ent[0], y, ent[1]), (c[0], y, c[1])})
        p.keep.add((ent[0] - dx, y, ent[1] - dz))
    # 煙突(部屋の奥の上、丘を突き抜ける)
    hu, hv = c[0] - dx * 2, c[1] - dz * 2
    top = noll_top(hu, hv)
    for y in range(NOLL_ROOM_H + 2, top + 3):
        p.set(hu, y, hv, S('cobblestone') if y <= top else S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True,
                                                            waterlogged=False))
    p.c, p.rr, p.dir = c, rr, (dx, dz)
    if role != 'none':
        kf = int(rr * 0.8)          # 円の中に収まる四角(壁沿いの家具が円の外で消えないように)
        L.furnish(p, L.Spec(wood=wood_n), role, 0, c[0] - kf, c[1] - kf, c[0] + kf, c[1] + kf)
    if npc:
        cand = [(c[0] + i, c[1] + j) for (i, j) in ((dx, dz), (-dz, dx), (dz, -dx), (-dx, -dz), (dx - dz, dz + dx), (dx + dz, dz - dx))]
        x, z = V.find_spot(p, cand, 1)
        p.spot(npc, x, 1, z, L.yaw_of(FACE[door]))
    return p


def noll_shop(fu, fv, door, rr):
    """よろず屋(ピップ)。丸い部屋に売り台(扉の側を向く)・壁沿いの棚と樽、玄関先の看板(樽)。"""
    p = noll_burrow('shop', fu, fv, door, rr, 3, 'none')
    c, (dx, dz) = p.c, p.dir
    # 売り台: 部屋の真ん中の 1 つ奥に、扉と直角の列
    for i in range(-2, 3):
        u, v = c[0] - dx * 1 - dz * i, c[1] - dz * 1 + dx * i
        if i == 2:
            p.keep.update({(u, 1, v), (u, 2, v)})
            continue
        p.put(u, 1, v, L.counter('oak', FACE[door], 'oak_planks', 1 + i % 3), force=True)
    su, sv = c[0] - dx * 2, c[1] - dz * 2
    p.spot('pip', su, 1, sv, L.yaw_of(FACE[door]))
    k = int(math.floor(rr))
    for u in range(c[0] - k, c[0] + k + 1):
        for v in range(c[1] - k, c[1] + k + 1):
            d = math.hypot(u - c[0], v - c[1])
            if rr - 1.2 < d <= rr and p.free(u, 1, v) and ((u - c[0]) * dx + (v - c[1]) * dz) <= 0:
                p.put(u, 1, v, L.shelf('oak', FACE[door]) if (u + v) % 2 else S('barrel', facing='up', open=False))
    p.rooms.append(('shop', c[0] - k, c[1] - k, c[0] + k, c[1] + k, 1))
    # 看板(玄関先の柱に腕木と樽)
    u, v = fu + dx * 1 + (-dz) * 2, fv + dz * 1 + dx * 2
    p.set(u, 3, v, S('oak_fence'))
    p.set(u, 2, v, S('barrel', facing='up', open=False))
    return p


def noll_inn(fu, fv, door, rr):
    """宿(宿の人は居ない: 前のまま)。広い丸い部屋の手前 = 卓と台、奥 = 寝台 2 つ。"""
    p = noll_burrow('inn', fu, fv, door, rr, 1, 'none')
    c, (dx, dz) = p.c, p.dir
    k = int(math.floor(rr))
    # 奥の寝台(扉と反対の壁沿い)
    for i in (-2, 2):
        u, v = c[0] - dx * (k - 1) - dz * i, c[1] - dz * (k - 1) + dx * i
        u2, v2 = u + dx, v + dz
        f = FACE[door]
        p.put(u, 1, v, S('red_bed', facing=f, part='foot', occupied=False), force=True)
        p.put(u - dx, 1, v - dz, S('red_bed', facing=f, part='head', occupied=False), force=True)
    # 手前の卓と腰掛け、台の上の杯、壁沿いの樽
    for i in (-2, 2):
        u, v = c[0] + dx * 1 - dz * i, c[1] + dz * 1 + dx * i
        p.put(u, 1, v, L.table('oak'), force=True)
        F.put_on(p, u, 2, v, L.cup('wood', 'north', 2))
        for (a, b) in ((dz, -dx), (-dz, dx)):
            if p.free(u + a, 1, v + b):
                p.put(u + a, 1, v + b, L.chair('oak', FACE[door], 'green'))
    for u in range(c[0] - k, c[0] + k + 1):
        for v in range(c[1] - k, c[1] + k + 1):
            d = math.hypot(u - c[0], v - c[1])
            if rr - 1.2 < d <= rr and p.free(u, 1, v) and abs((u - c[0]) * dx + (v - c[1]) * dz) <= 1:
                p.put(u, 1, v, S('barrel', facing='up', open=False))
    p.rooms.append(('inn', c[0] - k, c[1] - k, c[0] + k, c[1] + k, 1))
    u, v = fu + dx * 1 + (-dz) * 2, fv + dz * 1 + dx * 2
    p.set(u, 3, v, S('oak_fence'))
    p.set(u, 2, v, S('barrel', facing='up', open=False))
    return p


NOLL_COTTAGES = [('house_7', -31, 19, 1), ('house_8', 31, 19, 3)]


def noll_cottage(bid, cu, cv, door, seed):
    """草屋根の丸い家(石の腰と唐檜の壁、丸い部屋、草の丸屋根と煙突)。NollLayout.cottage と同じ形。"""
    p = L.Plan('noll_' + bid, 1, 1)
    p.rnd = random.Random('noll_' + bid)
    rnd = random.Random(seed)
    dx, dz = DIRS[door]
    ROOM, WALL, ROOF = 3, 4, 5
    dw = 'oak' if cu % 2 == 0 else 'spruce'
    for u in range(cu - ROOF - 1, cu + ROOF + 2):
        for v in range(cv - ROOF - 1, cv + ROOF + 2):
            du, dv = u - cu, v - cv
            d = math.hypot(du, dv)
            if d > ROOF + 0.5:
                continue
            roof_top = 4 + int(round(2.6 * math.sqrt(max(0.0, 1 - (d / (ROOF + 0.5)) ** 2))))
            for y in range(1, 9):
                p.set(u, y, v, AIR)
            for y in range(4, roof_top):
                p.set(u, y, v, S('dirt'))
            p.set(u, roof_top, v, S('grass_block', snowy=False))
            if d <= WALL:
                p.set(u, 0, v, L.planks('oak'))
                door_here = du == dx * WALL and dv == dz * WALL
                if d > ROOM:
                    for y in (1, 2, 3):
                        if door_here and y <= 2:
                            s = L.door(dw, FACE[door], 'lower' if y == 1 else 'upper')
                        elif y == 1:
                            s = S('mossy_cobblestone') if rnd.random() < 0.5 else S('mossy_stone_bricks')
                        elif y == 2 and (du == 0 or dv == 0):
                            s = L.pane('', 'x' if dv != 0 and du == 0 and abs(dv) == WALL else 'z')
                        else:
                            s = L.planks('spruce')
                        p.set(u, y, v, s)
                    for y in (1, 2, 3):
                        p.used.add((u, y, v))
                else:
                    p.set(u, 4, v, L.planks('spruce'))
            if d > ROOM:
                for y in (1, 2, 3):
                    p.used.add((u, y, v))
            if du == -dx * 2 and dv == -dz * 2:
                for y in range(4, roof_top + 3):
                    p.set(u, y, v, S('cobblestone') if y <= roof_top else S('cobblestone_wall', east='none', west='none', north='none',
                                                                           south='none', up=True, waterlogged=False))
    p.doors.append((cu + dx * WALL, cv + dz * WALL, FACE[door]))
    for y in (1, 2):
        p.keep.update({(cu + dx * (WALL - 1), y, cv + dz * (WALL - 1)), (cu, y, cv)})
    L.furnish(p, L.Spec(wood='spruce'), ['living', 'kitchen'][seed % 2], 0, cu - 2, cv - 2, cu + 2, cv + 2)
    return p


def noll():
    out = []
    for i, (bid, fu, fv, door, rr) in enumerate(noll_burrows()):
        if bid == 'shop':
            plan, kind = noll_shop(fu, fv, door, rr), 'facility'
        elif bid == 'inn':
            plan, kind = noll_inn(fu, fv, door, rr), 'facility'
        else:
            role = ['living', 'kitchen', 'bedroom', 'living', 'kitchen', 'living', 'bedroom'][i % 7]
            plan, kind = noll_burrow(bid, fu, fv, door, rr, 10 + i, role, 'hob' if bid == 'house_2' else None), 'house'
        out.append(V.Placed(bid, plan, 0, 0, 0, 0, kind))
    for i, (bid, cu, cv, door) in enumerate(NOLL_COTTAGES):
        out.append(V.Placed(bid, noll_cottage(bid, cu, cv, door, 30 + i), 0, 0, 0, 0, 'house'))
    # 丘が部屋を覆っているか(天井の上に土が 1 つ以上)
    for p in out:
        if not hasattr(p.plan, 'c'):
            continue
        c, rr = p.plan.c, p.plan.rr
        low = min(noll_top(u, v) for u in range(c[0] - int(rr) - 1, c[0] + int(rr) + 2) for v in range(c[1] - int(rr) - 1, c[1] + int(rr) + 2)
                  if math.hypot(u - c[0], v - c[1]) <= rr + 1)
        if low < NOLL_ROOM_H + 2 and rr > NOLL_HOUSE_R:     # 半径 3.5 の家は前のまま(北の丘の 2 軒は前から壁が少し出ている)
            print('!!', p.id, 'の部屋が丘から出る(低い所の高さ', low, ')')
    deco = Stamp('noll_ground')
    for (u, v, f) in ((-3, 11, 'north'), (3, 11, 'north')):
        deco.set(u, 1, v, L.bench('oak', f))
    return 'noll', NOLL_G, out, deco


# ---- 共通: 村の中心の座標で組む四角い家(戸の向き door: 0 北・1 東・2 南・3 西。棟は u に沿う切妻)

def rect_house(name, u0, v0, u1, v1, door, h, wall, post, door_wood, roof_body, roof_stairs, stilt=False, log_walls=None, window='pane'):
    """壁の高さ h。stilt = 高床(縁の柱を川底 y −4 まで)。log_walls = 横に寝かせた丸太の壁(その木の名)。"""
    p = L.Plan(name, 1, 1)
    p.rnd = random.Random(name)
    mu, mv = (u0 + u1) // 2, (v0 + v1) // 2
    dpos = {0: (mu, v0), 1: (u1, mv), 2: (mu, v1), 3: (u0, mv)}[door]
    for u in range(u0, u1 + 1):
        for v in range(v0, v1 + 1):
            edge = u in (u0, u1) or v in (v0, v1)
            corner = u in (u0, u1) and v in (v0, v1)
            along_u = v in (v0, v1)
            along = u - u0 if along_u else v - v0
            p.set(u, 0, v, L.planks('spruce'))
            if stilt and edge and (corner or along % 3 == 0):
                for y in range(-4, 0):
                    p.set(u, y, v, L.log(post))
            for y in range(1, h + 1):
                if not edge:
                    p.set(u, y, v, AIR)
                    continue
                if (u, v) == dpos and y <= 2:
                    s_ = L.door(door_wood, FACE[door], 'lower' if y == 1 else 'upper')
                elif corner:
                    s_ = L.log(post)
                elif y == 2 and along % 3 == 1:
                    s_ = L.pane('', 'x' if along_u else 'z')
                elif log_walls:
                    s_ = L.log(log_walls, 'x' if along_u else 'z')
                else:
                    s_ = wall
                p.set(u, y, v, s_)
                p.used.add((u, y, v))
    # 切妻(棟は u に沿う。軒は階段、中は屋根の材。妻の壁は屋根まで)
    e0, e1 = v0 - 1, v1 + 1
    for u in range(u0 - 1, u1 + 2):
        for v in range(e0, e1 + 1):
            kk = min(v - e0, e1 - v)
            y = h + kk + (1 if log_walls else 0)
            if kk == 0:
                p.set(u, y, v, stairs(roof_stairs, 'south' if v - e0 < e1 - v else 'north'))
            elif v - e0 == e1 - v and log_walls:
                p.set(u, y, v, roof_body)
            else:
                p.set(u, y, v, roof_body)
            if u0 <= u <= u1 and v0 <= v <= v1:
                for yy in range(h + 1, y):
                    p.set(u, yy, v, (L.log(log_walls, 'z') if log_walls else wall) if u in (u0, u1) else AIR)
    du, dv = DIRS[door]
    p.doors.append((dpos[0], dpos[1], FACE[door]))
    for y in (1, 2):
        p.keep.update({(dpos[0] - du, y, dpos[1] - dv), (dpos[0] - 2 * du, y, dpos[1] - 2 * dv)})
    p.box_ = (u0, v0, u1, v1)
    p.h = h
    return p


def inside_cells(p):
    u0, v0, u1, v1 = p.box_
    return u0 + 1, v0 + 1, u1 - 1, v1 - 1


def counter_row(p, cells, wood, facing):
    """売り台の列(最後の 1 つは通り抜けに空ける)。"""
    for i, (u, v) in enumerate(cells):
        if i == len(cells) - 1:
            p.keep.update({(u, 1, v), (u, 2, v)})
            continue
        if (u, 1, v) not in p.keep:
            p.put(u, 1, v, L.counter(wood, facing, wood + '_planks', 1 + i % 3), force=True)


def sign_out(p, door, symbol):
    """戸の横の看板(腕木と鎖の先の印)。"""
    u0, v0, u1, v1 = p.box_
    mu, mv = (u0 + u1) // 2, (v0 + v1) // 2
    du, dv = DIRS[door]
    if door in (0, 2):
        u, v = mu + 2, (v0 if door == 0 else v1) + dv
    else:
        u, v = (u1 if door == 1 else u0) + du, mv + 2
    p.set(u, 4, v, S('spruce_fence'))
    p.set(u, 3, v, S('chain', axis='y', waterlogged=False))
    p.set(u, 2, v, symbol)


# ---- アシベ(池の高床の村: 池・十字の板の通り・東屋・桟橋・筏・小舟は AshibeLayout のまま。家と店と宿を型に)

ASHIBE_G = 66
ASHIBE_SPOTS = [(14, -11), (14, 11), (-6, -11), (-6, 11), (24, -12), (24, 12), (-16, -9), (-16, 9), (33, -8), (33, 8)]
ASHIBE_WOOD = ['spruce', 'oak', 'birch', 'mangrove']
ASHIBE_POST = ['stripped_spruce', 'oak', 'spruce', 'mangrove']


def ashibe_building(bid, u0, v0, u1, v1, door, stilt, k, h):
    wood = ASHIBE_WOOD[k % 4]
    thatch = k % 3 != 0
    return rect_house('ashibe_' + bid, u0, v0, u1, v1, door, h, L.planks(wood), ASHIBE_POST[(k // 4 + k) % 4], wood,
                      S('hay_block', axis='y') if thatch else L.planks('dark_oak'), 'spruce_stairs' if thatch else 'dark_oak_stairs', stilt=stilt)


def ashibe():
    out = []
    # 岸の店(よしの売り台と棚、看板 = 樽)と宿(ふきの帳場と卓、寝台、看板 = 樽)
    p = ashibe_building('shop', -36, -18, -29, -12, 2, False, 1, 5)
    a0, b0, a1, b1 = inside_cells(p)
    counter_row(p, [(u, b0 + 2) for u in range(a0, a1 + 1)], 'spruce', 'south')
    p.spot('yoshi', a0 + 2, 1, b0 + 1, 0.0)
    for u in range(a0, a1 + 1):
        if p.free(u, 1, b0):
            p.put(u, 1, b0, L.shelf('spruce', 'south') if u % 2 else S('barrel', facing='up', open=False))
    for v in (b1 - 1, b1):
        for u in (a0, a1):
            if p.free(u, 1, v):
                p.put(u, 1, v, S('barrel', facing='up', open=False))
    p.rooms.append(('shop', a0, b0, a1, b1, 1))
    sign_out(p, 2, S('barrel', facing='up', open=False))
    out.append(V.Placed('shop', p, 0, 0, 0, 0, 'facility'))
    p = ashibe_building('inn', -37, 11, -28, 18, 0, False, 2, 5)
    a0, b0, a1, b1 = inside_cells(p)
    counter_row(p, [(u, b0 + 2) for u in range(a0, a0 + 5)], 'spruce', 'north')
    p.spot('fuki', a0 + 1, 1, b0 + 3, 180.0)
    for (u, v) in ((a0, b1), (a0 + 1, b1)):
        p.put(u, 1, v, S('barrel', facing='up', open=False))
    for u in (a1 - 3, a1):
        p.put(u, 1, b1, S('red_bed', facing='north', part='foot', occupied=False), force=True)
        p.put(u, 1, b1 - 1, S('red_bed', facing='north', part='head', occupied=False), force=True)
        p.used.update({(u, 1, b1), (u, 1, b1 - 1)})
    p.put(a1 - 1, 1, b0 + 1, L.table('spruce'), force=True)
    F.put_on(p, a1 - 1, 2, b0 + 1, L.cup('wood', 'north', 2))
    for (u, f) in ((a1 - 2, 'east'), (a1, 'west')):
        p.put(u, 1, b0 + 1, L.chair('spruce', f, 'green'))
    p.rooms.append(('inn', a0, b0, a1, b1, 1))
    sign_out(p, 0, S('barrel', facing='up', open=False))
    out.append(V.Placed('inn', p, 0, 0, 0, 0, 'facility'))
    # 池の上の高床の家(北の列は戸が南、南の列は戸が北)
    for n, (su, sv) in enumerate(ASHIBE_SPOTS):
        north = sv < 0
        v0, v1 = (sv - 3, sv + 2) if north else (sv - 2, sv + 3)
        p = ashibe_building('house_%d' % n, su - 3, v0, su + 3, v1, 2 if north else 0, True, n + 3, 4)
        a0, b0, a1, b1 = inside_cells(p)
        L.furnish(p, L.Spec(wood=ASHIBE_WOOD[(n + 3) % 4]), ['living', 'kitchen', 'bedroom'][n % 3], 0, a0, b0, a1, b1)
        if n == 6:
            cells = sorted(((u, v) for u in range(a0, a1 + 1) for v in range(b0, b1 + 1)), key=lambda c: math.hypot(c[0] - su, c[1] - sv))
            x, z = V.find_spot(p, cells, 1)
            p.spot('nami', x, 1, z, 180.0 if not north else 0.0)
        out.append(V.Placed('house_%d' % n, p, 0, 0, 0, 0, 'house'))
    deco = Stamp('ashibe_ground')
    for (u, v, f) in ((-31, -5, 'south'), (-31, 5, 'north')):
        deco.set(u, 1, v, L.bench('spruce', f))
    return 'ashibe', ASHIBE_G, out, deco


# ---- スミカ(炭焼きの野営地: 空き地・窯・薪の山・森は SumikaLayout のまま。円錐の小屋と店・宿を型に)

SUMIKA_G = 70
SUMIKA_KILNS = [(0, -22), (-22, 2), (22, 2)]
SUMIKA_HUTS = [(-13, -23), (13, -23), (-27, -10), (27, -10), (-27, 15), (27, 15), (-24, -20), (24, -20)]
HUT_R, HUT_H = 3.5, 5


def sumika_door(hu, hv):
    near = min(SUMIKA_KILNS, key=lambda k: math.hypot(k[0] - hu, k[1] - hv))
    du, dv = near[0] - hu, near[1] - hv
    return (1 if du > 0 else 3) if abs(du) >= abs(dv) else (2 if dv > 0 else 0)


def sumika_hut(i, hu, hv, door, npc=None):
    """芝をかぶせた円錐の小屋(SumikaLayout.hut と同じ形: 8 方向の筋は濃い樫の丸太、口は近い窯の方)。中 = 寝台・樽・干し草・炭の袋・蝋燭、吊り灯。"""
    p = L.Plan('sumika_hut_%d' % i, 1, 1)
    p.rnd = random.Random('sumika_hut_%d' % i)
    rnd = random.Random(500 + i)
    dx, dz = DIRS[door]
    for u in range(hu - 5, hu + 6):
        for v in range(hv - 5, hv + 6):
            du, dv = u - hu, v - hv
            d = math.hypot(du, dv)
            if d > HUT_R + 0.6:
                continue
            doorway = (dz != 0 and du == 0 and dv * dz > 0) or (dx != 0 and dv == 0 and du * dx > 0)
            rib = abs(math.remainder(math.atan2(dv, du), math.pi / 4)) < 0.17
            if d <= HUT_R - 0.5:
                p.set(u, 0, v, S('packed_mud'))
            for y in range(1, HUT_H + 1):
                rr = HUT_R - (y - 1) * 0.72
                if rr < 0.4:
                    if du == 0 and dv == 0:
                        p.set(u, y, v, L.fence('dark_oak_fence'))
                    continue
                if abs(d - rr) < 0.75:
                    if doorway and y <= 2:
                        p.set(u, y, v, AIR)
                    elif rib:
                        p.set(u, y, v, L.log('dark_oak'))
                    else:
                        q = rnd.random()
                        p.set(u, y, v, S('moss_block') if q < 0.4 else S('hay_block', axis='y') if q < 0.65 else S('coarse_dirt') if q < 0.85 else S('podzol'))
                    p.used.add((u, y, v))
                elif d < rr - 0.75:
                    p.set(u, y, v, AIR)
                else:
                    p.used.add((u, y, v))
            if d < 0.5:
                p.set(u, HUT_H + 1, v, L.fence('dark_oak_fence'))
                p.set(u, HUT_H + 2, v, L.fence('dark_oak_fence'))
    p.doors.append((hu + dx * 3, hv + dz * 3, FACE[door]))
    for y in (1, 2):
        p.keep.update({(hu + dx * 2, y, hv + dz * 2), (hu + dx, y, hv + dz)})
    # 中(口の反対の奥に寝台、横に樽と干し草、炭の袋。真ん中の上に吊り灯)
    bu, bv = -dx, -dz
    lu, lv = -dz, dx
    p.put(hu + bu * 2, 1, hv + bv * 2, S('brown_bed', facing=FACE[door], part='head', occupied=False), force=True)
    p.put(hu + bu, 1, hv + bv, S('brown_bed', facing=FACE[door], part='foot', occupied=False), force=True)
    p.put(hu + lu * 2, 1, hv + lv * 2, S('barrel', facing='up', open=False), force=True)
    F.put_on(p, hu + lu * 2, 2, hv + lv * 2, S('candle', candles=2, lit=True, waterlogged=False))
    p.put(hu - lu * 2, 1, hv - lv * 2, S('hay_block', axis='y'), force=True)
    p.put(hu - lu * 2 + bu, 1, hv - lv * 2 + bv, S('black_wool'), force=True)
    p.put(hu + lu * 2 + bu, 1, hv + lv * 2 + bv, L.chair('spruce', FACE[door], 'brown'), force=True)
    p.put(hu - lu * 2 - bu, 1, hv - lv * 2 - bv, S('composter', level=4), force=True)
    p.set(hu, 3, hv, L.lantern(True))
    p.rooms.append(('hut', hu - 2, hv - 2, hu + 2, hv + 2, 1))
    if npc:
        x, z = V.find_spot(p, [(hu + lu, hv + lv), (hu - lu, hv - lv), (hu, hv)], 1)
        p.spot(npc, x, 1, z, L.yaw_of(FACE[door]))
    return p


def sumika_cabin(bid, u0, v0, u1, v1, door, dark):
    """丸太小屋(SumikaLayout.building と同じ形: 横に寝かせた丸太の壁、角は濃い樫か皮を剥いだ唐檜、切妻)。"""
    p = rect_house('sumika_' + bid, u0, v0, u1, v1, door, 4, L.planks('spruce'), 'dark_oak' if dark else 'stripped_spruce',
                   'dark_oak' if dark else 'spruce', L.planks('dark_oak' if dark else 'spruce'), 'dark_oak_stairs' if dark else 'spruce_stairs',
                   log_walls='spruce' if dark else 'oak')
    return p


def sumika():
    out = []
    # 店(すず。扉は東 = 入口の道): 売り台・棚・樽、看板 = 樽
    p = sumika_cabin('shop', -17, 20, -10, 26, 1, False)
    a0, b0, a1, b1 = inside_cells(p)
    counter_row(p, [(a1 - 1, v) for v in range(b0, b1 + 1)], 'spruce', 'east')
    p.spot('suzu', a1 - 2, 1, (b0 + b1) // 2, -90.0)
    for v in range(b0, b1 + 1):
        if p.free(a0, 1, v):
            p.put(a0, 1, v, L.shelf('spruce', 'east') if v % 2 else S('barrel', facing='up', open=False))
    p.rooms.append(('shop', a0, b0, a1, b1, 1))
    sign_out(p, 1, S('barrel', facing='up', open=False))
    out.append(V.Placed('shop', p, 0, 0, 0, 0, 'facility'))
    # 宿(ほたる。扉は西): 帳場・卓・寝台 2、石の煙突、看板 = 樽
    p = sumika_cabin('inn', 10, 19, 18, 26, 3, True)
    a0, b0, a1, b1 = inside_cells(p)
    counter_row(p, [(a0 + 2, v) for v in range(b0, b0 + 4)], 'dark_oak', 'west')
    p.spot('hotaru', a0 + 3, 1, b0 + 1, 90.0)
    for v in (b1 - 3, b1):
        p.put(a1, 1, v, S('red_bed', facing='west', part='head', occupied=False), force=True)
        p.put(a1 - 1, 1, v, S('red_bed', facing='west', part='foot', occupied=False), force=True)
    p.put(a0 + 1, 1, b1, L.table('dark_oak'), force=True)
    F.put_on(p, a0 + 1, 2, b1, L.cup('wood', 'north', 2))
    p.put(a0, 1, b1, S('barrel', facing='up', open=False), force=True)
    p.rooms.append(('inn', a0, b0, a1, b1, 1))
    for y in range(1, 10):
        p.set(18 - 1, y, 19 + 1, S('cobblestone'))
        p.used.add((17, y, 20))
    sign_out(p, 3, S('barrel', facing='up', open=False))
    out.append(V.Placed('inn', p, 0, 0, 0, 0, 'facility'))
    for i, (hu, hv) in enumerate(SUMIKA_HUTS):
        out.append(V.Placed('hut_%d' % i, sumika_hut(i, hu, hv, sumika_door(hu, hv), 'kuro' if i == 0 else None), 0, 0, 0, 0, 'house'))
    deco = Stamp('sumika_ground')
    # 店の横の薪割りの台(切り株と斧の代わりの砥石)
    deco.set(-19, 1, 23, L.log('oak'))
    deco.set(-19, 1, 24, S('grindstone', face='floor', facing='north'))
    return 'sumika', SUMIKA_G, out, deco


# ---- シズク(廃村: 泉・川床・祈り場・墓所・崩れた家・倒れた木は ShizukuLayout のまま。調べの野営の天幕を型に)

SHIZUKU_G = 72
SHIZUKU_TENTS = [(-14, 30), (6, 30)]     # 天幕(西の端 u0、北の端 v0。幅 7・奥行き 6。口は北): ShizukuLayout.TENTS と同じ


def shizuku_tent(i, u0, v0, npc, role):
    """調べの野営の天幕(白と茶の布の三角、奥は閉じる、口は北)。中 = 寝床・机と本・木箱・樽、吊り灯。"""
    W, D = 7, 6
    p = L.Plan('shizuku_tent_%d' % i, 1, 1)
    p.rnd = random.Random('shizuku_tent_%d' % i)
    c = u0 + 3
    for u in range(u0, u0 + W):
        for v in range(v0, v0 + D):
            du, dv = u - c, v - v0
            top = 4 - abs(du)
            cloth = S('white_wool') if dv % 2 == 0 else S('brown_wool')
            p.set(u, 0, v, S('spruce_planks') if abs(du) <= 2 else S('coarse_dirt'))
            p.set(u, top, v, cloth)
            for y in range(1, top):
                p.set(u, y, v, cloth if dv == D - 1 else AIR)
                if dv == D - 1 or abs(du) >= 2 and y >= 1 or abs(du) == 2 and y >= 2:
                    p.used.add((u, y, v))
            if abs(du) == 3:
                p.used.add((u, 1, v))
        # 口の柱
    for u in (u0, u0 + W - 1):
        p.set(u, 1, v0 - 1, L.fence('spruce_fence'))
    p.set(c, 4, v0 - 1, S('spruce_slab', type='bottom', waterlogged=False))
    p.set(c, 3, v0 + 2, L.lantern(True))
    p.doors.append((c, v0, 'north'))
    for y in (1, 2):
        p.keep.update({(c, y, v0), (c, y, v0 + 1)})
    if role == 'shop':
        for (u, v, s_) in ((c - 2, v0 + 1, S('barrel', facing='up', open=False)), (c - 2, v0 + 2, S('barrel', facing='up', open=False)),
                           (c - 2, v0 + 3, L.shelf('spruce', 'east')), (c + 2, v0 + 1, L.counter('spruce', 'west', 'spruce_planks', 1)),
                           (c + 2, v0 + 2, L.counter('spruce', 'west', 'spruce_planks', 2)), (c + 2, v0 + 4, S('barrel', facing='up', open=False))):
            p.put(u, 1, v, s_, force=True)
        p.spot(npc, c + 1, 1, v0 + 3, 180.0)
        p.rooms.append(('shop', c - 2, v0, c + 2, v0 + 4, 1))
    else:
        for (u, v, s_) in ((c - 2, v0 + 1, S('barrel', facing='up', open=False)), (c - 2, v0 + 2, L.table('spruce')),
                           (c + 2, v0 + 1, S('lectern', facing='west', has_book=False, powered=False)), (c + 2, v0 + 4, S('barrel', facing='up', open=False)),
                           (c - 2, v0 + 4, S('cartography_table'))):
            p.put(u, 1, v, s_, force=True)
        F.put_on(p, c - 2, 2, v0 + 2, S('candle', candles=2, lit=True, waterlogged=False))
        p.put(c - 1, 1, v0 + 4, S('brown_bed', facing='north', part='head', occupied=False), force=True)
        p.spot(npc, c + 1, 1, v0 + 2, 180.0)
        p.rooms.append(('study', c - 2, v0, c + 2, v0 + 4, 1))
    return p


def shizuku():
    out = [V.Placed('tent_0', shizuku_tent(0, *SHIZUKU_TENTS[0], 'tove', 'shop'), 0, 0, 0, 0, 'facility'),
           V.Placed('tent_1', shizuku_tent(1, *SHIZUKU_TENTS[1], 'alden', 'study'), 0, 0, 0, 0, 'house')]
    deco = Stamp('shizuku_ground')
    # 野営の荷(樽と木箱)
    deco.set(-9, 1, 38, S('barrel', facing='up', open=False))
    deco.set(-8, 1, 38, S('barrel', facing='up', open=False))
    return 'shizuku', SHIZUKU_G, out, deco


VILLAGES = {'canopia': canopia, 'noll': noll, 'ashibe': ashibe, 'sumika': sumika, 'shizuku': shizuku}


def main():
    names = [a for a in sys.argv[1:] if not a.startswith('--')] or list(VILLAGES)
    for n in names:
        name, g, placed, deco = VILLAGES[n]()
        world, bad = V.write(name, g, placed, deco)
        for b in bad:
            print('!!', b)
        if '--fast' not in sys.argv:
            imgs = []
            for p in placed:
                v = dict(p.plan.st.v)
                imgs.append(R.render(v, None, yaw=0, scale=7))
                cut = min(r[5] for r in p.plan.rooms) + 2
                imgs.append(R.render(v, None, yaw=0, scale=7, cut_y=cut))
            R.sheet(imgs, os.path.join(PREVIEW, name + '_buildings.png'), cols=4)
        print(name, len(placed), 'buildings', len(bad), 'problems')


if __name__ == '__main__':
    main()
