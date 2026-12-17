#!/usr/bin/env python3
"""リーフェ T1 牧場の町ハルヴェン(site `ranch` (−450, −60) 半径 60・地面 71)の作り直し。
依頼者の指示 2026-11-18「最初の町と同じ作り方(区画整理・広い道・全部の建物の内装・照明・NPC は建物の中)、ファンタジーライフを参考」。
形と材は前の町(参考画像 docs/ref/leafe: 0794 の門、0795 の白壁と若草色の銅の屋根の家、0790 の沈んだ水路と水車小屋)を引き継ぐ。
書く物:
  src/main/resources/mmmo_stamps/halven_<建物>.stamp  建物ごとの型(町の中心が原点、向きは回し済み)
  src/main/resources/mmmo_stamps/halven_ground.stamp  地面(道・広場・水路・放牧場・麦畑・果樹園・柵)と門と水車と外の飾り
  src/main/resources/mmmo_stamps/halven.json          建物の一覧(town1.json と同じ形。Java は world/TownPlan)
  tools/preview/halven_*.png                          確かめの絵
座標: u = 東、v = 南(町の中心から)、y = 地面からの高さ。
区割り(牧場の町: 西の門から東西の大通り(幅 7)が円い広場(半径 11)へ。南北の通り(幅 5)。東を南北に水路):
  北西 = 麦畑と家、北東 = 家と(水路の東に)果樹園、東 = 水車小屋(粉屋グリア)と蹄鉄屋(タム)と家、
  南西 = 牧場主ブルーノの母屋と納屋(牧童ネル)と放牧場、南東 = 家と放牧場、水路の東の南 = 放牧場。
使い方: python3 tools/gen_ranch.py [--fast]
"""
import json
import math
import os
import random
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_builds as B
import gen_town1 as T
import mcrender as R
import town1_facilities as F
import town1_lib as L
import town1_interiors as I
from voxel_lib import AIR, OUT, Stamp, S, axis, slab, stairs

NAME = 'halven'
PREVIEW = T.PREVIEW
RAD = 60                 # 描く範囲
FENCE_R = 58             # 町の縁の柵
AVE = 3                  # 大通りの半幅
ST = 2                   # 南北の通りの半幅
PLAZA_R = 11
STREAM_U, STREAM_HALF = 24, 2
START = (3, 3)           # 歩けるかの検査の出発(広場)
SEED = 4300

# 若草色の銅の屋根(参考 0795)と、水車小屋・納屋の橙の屋根(参考 0790)
L.ROOFS.setdefault('acacia', ('acacia_stairs', 'acacia_planks', 'acacia_slab'))
RANCH = dict(base='stone', upper='timber', timber='spruce', plaster='calcite', stone='stone_bricks', stone2='cobblestone', roof='blue',
             jetty=False, porch=True, door_wood='spruce', floor_wood='spruce', wood='oak')


def stream_u(v):
    return STREAM_U + int(math.floor(2.5 * math.sin(v / 11.0) + 0.5))


def in_stream(u, v):
    return abs(u - stream_u(v)) <= STREAM_HALF and math.hypot(u, v) < RAD - 3


def on_bank(u, v):
    return abs(u - stream_u(v)) == STREAM_HALF + 1 and math.hypot(u, v) < RAD - 3


class Placed(T.Placed):
    def stamp(self):
        st = Stamp(NAME + '_' + self.id)
        st.paste(self.plan.st, self.ox, 0, self.oz, self.rot)
        return st


# ---- 建物

def front_gables(p, sp):
    """正面の妻(参考 0795: 屋根から前へ出る白壁の小さな妻 2 つ、窓と吊るし灯り)。"""
    W, top = sp.W, p.wall_top
    xs = [W // 2 - 2] if W < 12 else [1, W - 6]
    for gx in xs:
        F.gable(p, gx, -1, gx + 4, 2, top + 1, 'blue', ridge='z', fill=S(sp.plaster))
        p.set(gx + 2, top + 2, -1, S('glass_pane', north=False, south=False, east=True, west=True, waterlogged=False))
        p.set(gx + 1, top + 1, -1, L.log(sp.timber, 'y'))
        p.set(gx + 3, top + 1, -1, L.log(sp.timber, 'y'))


def find_spot(p, cells, y=1):
    """人の立つ所(床の上で、本人と頭の上が空き、周りの 1 マスへ出られる)。"""
    for (x, z) in cells:
        if p.free(x, y, z) and p.free(x, y + 1, z) and p.get(x, y - 1, z) not in (None, AIR):
            if any(p.free(x + dx, y, z + dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                return x, z
    raise SystemExit(f'{p.st.name}: 人の立つ所が無い')


def cottage(bid, seed, W=11, D=9, floors=2, chimney='right'):
    p, sp = L.house(NAME + '_' + bid, W=W, D=D, floors=floors, chimney=chimney, seed=seed, **RANCH)
    front_gables(p, sp)
    return p


def farmhouse():
    """牧場主ブルーノの母屋(広い 2 階建て、正面の妻 2 つ、玄関の庇)。ブルーノは 1 階の居間、戸の近く。"""
    p, sp = L.house(NAME + '_farm', W=15, D=11, floors=2, chimney='left', seed=41, rooms=[['kitchen', 'living'], ['bedroom', 'study']], **RANCH)
    front_gables(p, sp)
    dx = p.doors[0][0]
    x, z = find_spot(p, [(dx + 2, 2), (dx + 2, 3), (dx - 2, 2), (dx + 3, 2), (dx - 3, 3)])
    p.spot('bruno', x, 1, z, 180.0)
    return p


def mill():
    """粉屋グリアの水車小屋(参考 0790: 石の柱と板の壁・橙の屋根)。1 階 = 粉と干し草と旅の品の売り場、2 階 = 住まい。
    水路の側(型の x = W 側)へ水車の軸。水車は地面の型に置く。"""
    p, sp = F.shop(NAME + '_mill', 'greer', 12, 10, 'acacia', ('yellow', 'white'), 'general', plaster='oak_planks', base='stone', timber='spruce',
                   jetty=False, seed=5, symbol=S('hay_block', axis='y'))
    W, D = sp.W, sp.D
    # 石臼(奥の角: 石の半ブロックの臼と軸)
    for (x, z) in ((W - 2, D - 3),):
        if p.free(x, 1, z):
            p.put(x, 1, z, S('grindstone', face='floor', facing='north'))
    # 水車の軸(壁を抜けて水路へ)と、軸受けの柱
    zc = D // 2
    for x in range(W, W + 5):
        p.set(x, 2, zc, axis('stripped_oak_log', 'x'))
    p.set(W + 1, 1, zc, S('stone_brick_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    # 袋(白い羊毛)と麦の束を店先に
    for (x, z, s) in ((1, -1, S('hay_block', axis='y')), (2, -1, S('white_wool')), (W - 2, -1, S('hay_block', axis='x')), (W - 3, -1, S('white_wool'))):
        p.st.set(x, 1, z, s)
    return p


def smithy():
    """蹄鉄屋タム(最初の町の鍛冶屋と同じ作り。白壁と若草色の屋根、片流れの作業場)。"""
    p, sp = F.smith(name=NAME + '_smithy', npc='tam', timber='spruce', plaster='calcite', roof='blue', shed='spruce_stairs', post='stripped_oak',
                    stone2='cobblestone', seed=31)
    p.W = sp.W + 8
    # 作業場に蹄鉄(鉄格子の掛け)と馬の繋ぎ柱
    for z in (2, 4, 6):
        if p.free(sp.W + 7, 2, z):
            p.put(sp.W + 7, 2, z, S('iron_bars', east=False, west=False, north=True, south=True, waterlogged=False))
    return p


def barn():
    """納屋(牧童ネル。参考 0790 の木と石、橙の屋根)。正面の大扉は開き、中は通路の両側に馬房、奥は干し草の屋根裏。"""
    W, D = 15, 19
    p = L.Plan(NAME + '_barn', W, D)
    p.rnd = random.Random('barn')
    # 床(縁は丸石、通路は板、馬房はおが屑の土)
    for x in range(W):
        for z in range(D):
            edge = x in (0, W - 1) or z in (0, D - 1)
            p.set(x, 0, z, S('cobblestone') if edge else (L.planks('spruce') if 5 <= x <= 9 else S('coarse_dirt')))

    def mat(x, y, z, corner):
        if y == 1:
            return S('cobblestone')
        if corner or (x in (0, W - 1) and z % 4 == 0) or (z in (0, D - 1) and x % 4 == 2):
            return L.log('stripped_oak', 'y')
        if y == 7:
            return L.log('stripped_oak', 'z' if x in (0, W - 1) else 'x')
        if y in (4, 5) and x in (0, W - 1) and z % 4 == 2:
            return L.trapdoor('spruce', 'west' if x == 0 else 'east', 'bottom', True)
        return L.planks('spruce')
    F.walls(p, 0, 0, W - 1, D - 1, 1, 7, mat)
    for y in range(1, 8):
        for x in range(1, W - 1):
            for z in range(1, D - 1):
                p.set(x, y, z, AIR)
    # 大扉の口(x 5〜9、高さ 5)と枠、奥の小戸
    for x in range(5, 10):
        for y in range(1, 6):
            p.set(x, y, 0, AIR)
            p.used.discard((x, y, 0))
    for y in range(1, 7):
        p.set(4, y, 0, L.log('oak', 'y'))
        p.set(10, y, 0, L.log('oak', 'y'))
    for x in range(4, 11):
        p.set(x, 6, 0, L.log('oak', 'x'))
    p.st.set(7, 7, -1, S('hay_block', axis='y'))
    p.st.set(7, 6, -1, L.lantern(True))
    p.doors.append((7, 0, 'north'))
    for z in range(1, D - 1):
        for x in range(5, 10):
            p.keep.add((x, 1, z))
            p.keep.add((x, 2, z))
    # 屋根(棟は奥へ。妻は板)
    F.gable(p, 0, 0, W - 1, D - 1, 8, 'acacia', ridge='z', fill=L.planks('spruce'))
    # 屋根裏(奥 6 列、高さ 5)と梯子、干し草の山
    for x in range(1, W - 1):
        for z in range(D - 7, D - 1):
            p.set(x, 5, z, L.planks('spruce'))
            p.used.add((x, 5, z))
    for x in range(1, W - 1):
        if x != 7:
            p.set(x, 6, D - 7, L.fence('spruce_fence', east=True, west=True))
    for y in range(1, 6):
        p.set(7, y, D - 8, S('ladder', facing='north', waterlogged=False))
        if y < 5:
            p.set(7, y, D - 7, L.planks('spruce'))
        p.used.add((7, y, D - 8))
    for (x, z) in [(x, z) for x in range(2, W - 2) for z in range(D - 5, D - 1)]:
        if (x * 3 + z) % 5 < 3:
            p.set(x, 6, z, S('hay_block', axis='y' if (x + z) % 2 else 'x'))
            if (x + z) % 3 == 0:
                p.set(x, 7, z, S('hay_block', axis='y'))
    # 馬房(通路の両側、3 マスずつ。戸は柵の門)
    for side, (xa, xb, xf, face) in (('w', (1, 3, 4, 'east')), ('e', (11, 13, 10, 'west'))):
        for z0 in (2, 6):
            z1 = z0 + 2
            for z in range(z0, z1 + 1):
                if z == z0 + 1:
                    p.set(xf, 1, z, S('spruce_fence_gate', facing=face, open=False, powered=False, in_wall=False))
                else:
                    p.set(xf, 1, z, L.fence('spruce_fence', north=True, south=True))
                p.used.add((xf, 1, z))
            for x in range(xa, xb + 1):
                p.set(x, 1, z1 + 1, L.fence('spruce_fence', east=True, west=True))
                p.used.add((x, 1, z1 + 1))
            wall_x = xa if side == 'w' else xb
            back = 'east' if side == 'w' else 'west'
            # 厩舎の家具(SWEM のブロック)は消した(依頼者の指示 2026-12-08)
            for x in range(xa, xb + 1):
                for z in range(z0, z1 + 1):
                    p.used.add((x, 1, z))
    # 手前の道具(鞍掛けの代わりに樽と干し草、桶)
    for (x, z, s) in ((1, D - 8, S('barrel', facing='up', open=False)), (2, D - 8, S('hay_block', axis='y')), (13, D - 8, S('water_cauldron', level=3)),
                      (12, D - 8, S('barrel', facing='up', open=False)), (1, D - 2, S('composter', level=7)), (W - 2, D - 2, S('barrel', facing='up', open=False))):
        p.put(x, 1, z, s)
    # 梁の灯り(通路の上)
    for z in range(2, D - 1, 4):
        if z < D - 8:
            p.set(7, 6, z, S('chain', axis='y', waterlogged=False))
            p.set(7, 5, z, L.lantern(True))
    p.rooms.append(('barn', 1, 1, W - 2, D - 2, 1))
    p.spot('nell', 6, 1, 2, 180.0)
    p.wall_top = 7
    return p


# ---- 区割り

def layout():
    pl = []

    def add(bid, plan, u0, v0, facing, kind='house'):
        pl.append(Placed(bid, plan, u0, v0, facing, kind))
    # 北西
    add('nw1', cottage('nw1', 1, W=11, D=9), -40, -16, 'south')
    add('nw2', cottage('nw2', 2, W=11, D=9, chimney='left'), -26, -16, 'south')
    add('nw3', cottage('nw3', 3, W=10, D=9), -14, -32, 'east')
    add('nw4', cottage('nw4', 4, W=10, D=9, chimney='left', floors=1), -14, -46, 'east')
    # 北東(通りと水路の間)
    add('ne1', cottage('ne1', 5, W=10, D=9), 6, -22, 'west')
    add('ne2', cottage('ne2', 6, W=10, D=9, chimney='left'), 6, -40, 'west')
    # 東(水路の東)
    add('mill', mill(), 30, -16, 'south', 'facility')
    add('e1', cottage('e1', 7, W=10, D=9, floors=1), 44, -15, 'south')
    add('smithy', smithy(), 30, 6, 'north', 'facility')
    # 南西
    add('sw1', cottage('sw1', 8, W=10, D=9), -41, 6, 'north')
    add('farm', farmhouse(), -29, 6, 'north', 'facility')
    add('barn', barn(), -26, 22, 'east', 'facility')
    add('sw2', cottage('sw2', 9, W=10, D=9, chimney='left'), -14, 40, 'east')
    # 南東
    add('se1', cottage('se1', 10, W=10, D=9), 6, 6, 'north')
    return pl


PASTURES = [(-54, 20, -30, 52, 'east'), (6, 19, 17, 52, 'west'), (30, 21, 54, 52, 'north')]   # (u0, v0, u1, v1, 入口の辺)
FIELD = (-52, -52, -20, -21)
ORCHARD = (30, -52, 54, -21)


def kind_at(u, v):
    r = math.hypot(u, v)
    if r > RAD:
        return None
    if r <= PLAZA_R:
        return 'plaza'
    if in_stream(u, v):
        return 'stream'
    if abs(v) <= AVE and -48 <= u <= 55:
        return 'main'
    if abs(u) <= ST and abs(v) <= 52:
        return 'street'
    return 'grass'


def in_box(b, u, v):
    return b[0] <= u <= b[2] and b[1] <= v <= b[3] and math.hypot(u, v) <= FENCE_R - 3


def lamp(g, u, v):
    g.set(u, 1, v, S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    g.set(u, 2, v, L.log('stripped_oak', 'y'))
    g.set(u, 3, v, L.log('stripped_oak', 'y'))
    g.set(u, 4, v, L.lantern(False))


def build_ground(placed):
    g = Stamp(NAME + '_ground')
    rnd = random.Random(SEED)
    kinds = {}
    busy = T.blocked(placed)
    for u in range(-RAD, RAD + 1):
        for v in range(-RAD, RAD + 1):
            k = kind_at(u, v)
            if k is None:
                continue
            kinds[(u, v)] = k
            q = rnd.random()
            if k == 'plaza':
                g.set(u, 0, v, S(['cobblestone', 'stone_bricks', 'mossy_cobblestone', 'cobblestone'][(u * 3 + v * 7) % 4] if (u + v) % 2 else 'stone_bricks'))
            elif k in ('main', 'street'):
                curb = abs(v) == AVE if k == 'main' else abs(u) == ST
                g.set(u, 0, v, S('cobblestone') if curb else S(['dirt_path', 'dirt_path', 'coarse_dirt', 'gravel', 'dirt_path'][int(q * 5)]))
            elif k == 'stream':
                g.set(u, -3, v, S('gravel') if q < 0.5 else S('sand'))
                g.set(u, -2, v, S('water'))
                g.set(u, -1, v, S('water'))
                g.set(u, 0, v, AIR)
            else:
                g.set(u, 0, v, S('grass_block', snowy=False))
    # 水路の岸(土の壁に根と丸石、上に丸太の柱と柵)と橋(大通りの幅、北の小橋)
    for v in range(-RAD, RAD + 1):
        su = stream_u(v)
        for u in (su - STREAM_HALF - 1, su + STREAM_HALF + 1):
            if not on_bank(u, v) or kinds.get((u, v)) not in ('grass', 'main', 'street'):
                continue
            for y in (-3, -2, -1):
                g.set(u, y, v, S('rooted_dirt') if rnd.random() < 0.25 else (S('cobblestone') if rnd.random() < 0.2 else S('dirt')))
            if kinds[(u, v)] == 'grass' and abs(v) > AVE + 1:
                g.set(u, 1, v, L.log('stripped_oak', 'y') if v % 6 == 0 else L.fence('oak_fence', north=True, south=True))
                if v % 12 == 0:
                    g.set(u, 2, v, L.lantern(False))
        for (bv0, bv1) in ((-AVE, AVE), (-31, -29)):
            if bv0 <= v <= bv1 or (v in (bv0 - 1, bv1 + 1) and bv1 - bv0 > 3):
                for u in range(su - STREAM_HALF - 1, su + STREAM_HALF + 2):
                    rail = v in (bv0 - 1, bv1 + 1) or (bv1 - bv0 <= 3 and v in (bv0, bv1))
                    g.set(u, 0, v, L.planks('spruce'))
                    g.set(u, -1, v, slab('spruce_slab', 'top'))
                    kinds[(u, v)] = 'bridge' if not rail else kinds.get((u, v), 'grass')
                    if rail:
                        g.set(u, 1, v, L.fence('spruce_fence', east=True, west=True))
                    elif in_stream(u, v):
                        kinds[(u, v)] = 'bridge'
    # 北の小道(通りから橋を渡って果樹園へ)
    for u in range(ST + 1, 31):
        for v in (-31, -30, -29):
            if kinds.get((u, v)) == 'grass' and (u, v) not in busy:
                g.set(u, 0, v, S('dirt_path'))
                kinds[(u, v)] = 'lane'
    # 広場: 噴き井戸(北東)・木の植え枡(北西)・花壇と案山子(南西)・荷馬車(南東)、口の両脇に灯り、長椅子
    T.well(g, 7, -7)
    T.tree(g, -7, -7, 'oak', rnd, planter=True)
    for du in range(-2, 3):
        for dv in range(-2, 3):
            if abs(du) + abs(dv) <= 3:
                edge = abs(du) + abs(dv) == 3 or abs(du) == 2 or abs(dv) == 2
                g.set(-7 + du, 1, 7 + dv, S('stone_brick_slab', type='bottom', waterlogged=False) if edge else AIR)
                if not edge:
                    g.set(-7 + du, 0, 7 + dv, S('grass_block', snowy=False))
                    g.set(-7 + du, 1, 7 + dv, S(rnd.choice(L.FLOWERS)))
    for y, s in ((1, L.fence('oak_fence')), (2, S('hay_block', axis='y')), (3, S('carved_pumpkin', facing='south'))):
        g.set(-7, y, 7, s)
    g.set(-8, 2, 7, L.fence('oak_fence', east=True))
    g.set(-6, 2, 7, L.fence('oak_fence', west=True))
    g.paste(B.wagon(), 7, 1, 7, 1)
    for (u, v) in ((-12, 5), (-12, -5), (12, 5), (12, -5), (5, -12), (-5, -12), (5, 12), (-5, 12)):
        if kinds.get((u, v)) in ('grass', 'plaza'):
            lamp(g, u, v)
    for (u, v, f) in ((-3, -9, 'south'), (3, 9, 'north'), (-9, 3, 'east'), (9, -3, 'west')):
        g.set(u, 1, v, L.bench('oak', f))
    # 大通りと通りの灯り(縁、10 おき)
    for t in range(16, 56, 10):
        for s in (-1, 1):
            for (u, v) in ((t * s, AVE + 1), (t * s, -AVE - 1), (ST + 1, t * s), (-ST - 1, t * s)):
                if kinds.get((u, v)) == 'grass' and (u, v) not in busy and not on_bank(u, v):
                    lamp(g, u, v)
                    busy.add((u, v))
    # 麦畑(畝と水の溝、縁の柵、真ん中に案山子)
    for u in range(FIELD[0], FIELD[2] + 1):
        for v in range(FIELD[1], FIELD[3] + 1):
            if not in_box(FIELD, u, v) or (u, v) in busy:
                continue
            edge = u in (FIELD[0], FIELD[2]) or v in (FIELD[1], FIELD[3]) or not in_box(FIELD, u - 1, v) or not in_box(FIELD, u + 1, v) \
                or not in_box(FIELD, u, v - 1) or not in_box(FIELD, u, v + 1)
            kinds[(u, v)] = 'field'
            if edge:
                gate = v == FIELD[3] and abs(u - (FIELD[0] + FIELD[2]) // 2) <= 1
                if not gate:
                    g.set(u, 1, v, L.log('stripped_oak', 'y') if (u + v) % 4 == 0 else L.fence('oak_fence', east=True, west=True, north=True, south=True))
            elif (v - FIELD[1]) % 5 == 0:
                g.set(u, 0, v, S('water'))
            else:
                g.set(u, 0, v, S('farmland', moisture=7))
                g.set(u, 1, v, S('wheat', age=7) if (u * 7 + v) % 9 else S('carrots', age=7))
    cu, cv = (FIELD[0] + FIELD[2]) // 2, (FIELD[1] + FIELD[3]) // 2 + 2
    for y, s in ((1, L.fence('oak_fence')), (2, S('hay_block', axis='y')), (3, S('carved_pumpkin', facing='south'))):
        g.set(cu, y, cv, s)
    # 果樹園(水路の東の北: 実のなる木の列と巣箱)
    for u in range(ORCHARD[0] + 2, ORCHARD[2], 6):
        for v in range(ORCHARD[1] + 3, ORCHARD[3] - 1, 6):
            if in_box(ORCHARD, u, v) and in_box(ORCHARD, u + 2, v + 2) and in_box(ORCHARD, u - 2, v - 2) and (u, v) not in busy:
                T.tree(g, u, v, 'oak', rnd)
                for (du, dv) in ((1, 0), (-1, 0), (0, 1)):
                    if rnd.random() < 0.5:
                        g.set(u + du, 3, v + dv, S('oak_leaves', distance=1, persistent=True, waterlogged=False))
                if rnd.random() < 0.35:
                    g.set(u + 2, 1, v, S('beehive', facing='east', honey_level=3))
    # 放牧場(柵と丸太の柱、通り側の入口、干し草・水桶・樽)
    for (u0, v0, u1, v1, gate_side) in PASTURES:
        b = (u0, v0, u1, v1)
        for u in range(u0, u1 + 1):
            for v in range(v0, v1 + 1):
                if not in_box(b, u, v) or (u, v) in busy or kinds.get((u, v)) not in ('grass',):
                    continue
                edge = not all(in_box(b, u + du, v + dv) for du in (-1, 0, 1) for dv in (-1, 0, 1)) or on_bank(u + 1, v) or on_bank(u - 1, v)
                kinds[(u, v)] = 'pasture'
                if edge:
                    mid_v, mid_u = (v0 + min(v1, 48)) // 2, (u0 + u1) // 2
                    gate = (gate_side == 'east' and u == u1 and abs(v - mid_v) <= 1) or (gate_side == 'west' and u == u0 and abs(v - mid_v) <= 1) \
                        or (gate_side == 'north' and v == v0 and abs(u - mid_u) <= 1)
                    if gate:
                        kinds[(u, v)] = 'lane'
                        continue
                    g.set(u, 1, v, L.log('stripped_oak', 'y') if (u + v) % 4 == 0 else L.fence('oak_fence', east=True, west=True, north=True, south=True))
                elif rnd.random() < 0.18:
                    g.set(u, 1, v, S('short_grass'))
        hu, hv = u0 + 3, v0 + 3
        for du in (-1, 0, 1):
            for dv in (-1, 0, 1):
                g.set(hu + du, 1, hv + dv, S('hay_block', axis='y'))
        g.set(hu, 2, hv, S('hay_block', axis='x'))
        tu, tv = (u0 + u1) // 2, (v0 + min(v1, 46)) // 2
    # 入口から通りへの小道
    for (u0, v0, u1, v1, gate_side) in PASTURES:
        mid_v = (v0 + min(v1, 48)) // 2
        if gate_side == 'east':
            for u in range(u1 + 1, -ST):
                for v in (mid_v - 1, mid_v, mid_v + 1):
                    if kinds.get((u, v)) == 'grass' and (u, v) not in busy:
                        g.set(u, 0, v, S('dirt_path'))
                        kinds[(u, v)] = 'lane'
        elif gate_side == 'west':
            for u in range(ST + 1, u0):
                for v in (mid_v - 1, mid_v, mid_v + 1):
                    if kinds.get((u, v)) == 'grass':
                        g.set(u, 0, v, S('dirt_path'))
                        kinds[(u, v)] = 'lane'
    # 町の縁の柵(門の所は開ける)
    for u in range(-RAD, RAD + 1):
        for v in range(-RAD, RAD + 1):
            r = math.hypot(u, v)
            if FENCE_R - 0.5 < r <= FENCE_R + 0.5 and not (u < -38 and abs(v) <= 17) and kinds.get((u, v)) in ('grass', 'pasture', 'field', 'main', 'street'):
                if kinds.get((u, v)) == 'main' and u > 0:
                    continue
                g.set(u, 1, v, L.log('stripped_oak', 'y') if (u * 3 + v * 5) % 7 == 0 else L.fence('oak_fence', east=True, west=True, north=True, south=True))
    # 庭木と草花(空いた草地)
    trees = [(-48, -12), (-34, -3 - 18), (16, -50), (-50, 16), (52, 2), (-6, 54), (40, -2 - 2), (18, -8), (-20, 30), (-28, 44)]
    for (u, v) in trees:
        if all(kinds.get((u + du, v + dv)) == 'grass' and (u + du, v + dv) not in busy for du in range(-2, 3) for dv in range(-2, 3)):
            T.tree(g, u, v, rnd.choice(['oak', 'birch']), rnd)
            for du in range(-2, 3):
                for dv in range(-2, 3):
                    busy.add((u + du, v + dv))
    for (u, v), k in list(kinds.items()):
        if k == 'grass' and (u, v) not in busy and g.get(u, 1, v) is None:
            q = rnd.random()
            if q < 0.10:
                g.set(u, 1, v, S('short_grass'))
            elif q < 0.13:
                g.set(u, 1, v, S(rnd.choice(['dandelion', 'poppy', 'oxeye_daisy', 'cornflower'])))
    # 門(参考 0794)と水車(参考 0790): 前の町の型のまま
    g.paste(B.ranch_gate(), -53, 0, 0, 3)
    for (x, y, z), s in list(g.v.items()):
        if -60 <= x <= -40 and abs(z) <= 2 and y == 0 and kinds.get((x, z)) is None:
            kinds[(x, z)] = 'main'
    for u in range(-66, -48):
        for v in range(-2, 3):
            kinds.setdefault((u, v), 'gate')
    m = next(p for p in placed if p.id == 'mill')
    wv = (m.box[1] + m.box[3]) // 2
    g.paste(B.water_wheel(), stream_u(wv), 1, wv, 1)
    return g, kinds


def walkable_check(world, placed, kinds):
    """広場から全部の戸口・人の立つ所・門の外へ歩けるか。"""
    def solid(s):
        if s is None or s == AIR:
            return False
        b = s.split('[')[0].split(':')[-1]
        if any(k in b for k in ('carpet', 'flower', 'tulip', 'poppy', 'daisy', 'orchid', 'allium', 'bluet', 'cornflower', 'lily_of', 'dandelion',
                                'short_grass', 'fern', 'pressure_plate', 'rail', 'torch', 'vine', 'shavings', 'wheat', 'carrots')):
            return False
        if b.endswith('_door') or b.endswith('fence_gate'):
            return False
        return True

    def stand(u, y, v):
        below = world.v.get((u, y - 1, v))
        if below is None and (u, v) in kinds and y == 1 and kinds[(u, v)] not in ('stream',):
            below = 'minecraft:grass_block'
        return solid(below) and not solid(world.v.get((u, y, v))) and not solid(world.v.get((u, y + 1, v)))

    start = (START[0], 1, START[1])
    seen = {start}
    stack = [start]
    while stack:
        u, y, v = stack.pop()
        for du, dv in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                n = (u + du, y + dy, v + dv)
                if n in seen or abs(n[0]) > 66 or abs(n[2]) > 62 or n[1] < -4 or n[1] > 16:
                    continue
                if dy == 1 and solid(world.v.get((u, y + 2, v))):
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
    if not any((u, 1, v) in seen for u in range(-66, -60) for v in range(-2, 3)):
        bad.append('門の外へ出られない')
    return bad, seen


def plan_image(placed, kinds, out):
    from PIL import Image, ImageDraw
    s = 6
    n = 2 * RAD + 1 + 12
    im = Image.new('RGB', (n * s, n * s), (60, 110, 55))
    d = ImageDraw.Draw(im)
    col = {'plaza': (200, 200, 190), 'main': (175, 150, 105), 'street': (175, 150, 105), 'lane': (190, 165, 120), 'grass': (95, 150, 80),
           'stream': (60, 110, 200), 'bridge': (140, 100, 60), 'field': (210, 190, 90), 'pasture': (130, 175, 90), 'gate': (150, 150, 150)}
    o = RAD + 6
    for (u, v), k in kinds.items():
        d.rectangle([(u + o) * s, (v + o) * s, (u + o + 1) * s - 1, (v + o + 1) * s - 1], fill=col.get(k, (0, 0, 0)))
    for p in placed:
        u0, v0, u1, v1 = p.box
        c = (210, 120, 60) if p.kind == 'facility' else (190, 160, 120)
        d.rectangle([(u0 + o) * s, (v0 + o) * s, (u1 + o + 1) * s - 1, (v1 + o + 1) * s - 1], fill=c, outline=(40, 30, 20))
        d.text(((u0 + o) * s + 3, (v0 + o) * s + 3), p.id, fill=(0, 0, 0))
    im.save(out)


def main():
    fast = '--fast' in sys.argv
    placed = layout()
    for i, a in enumerate(placed):
        for b in placed[i + 1:]:
            (a0, b0, a1, b1), (c0, d0, c1, d1) = a.box, b.box
            if a0 <= c1 and a1 >= c0 and b0 <= d1 and b1 >= d0:
                raise SystemExit(f'重なり: {a.id} {a.box} と {b.id} {b.box}')
        for (u, v) in ((a.box[0], a.box[1]), (a.box[2], a.box[1]), (a.box[0], a.box[3]), (a.box[2], a.box[3])):
            if math.hypot(u, v) > FENCE_R - 2:
                raise SystemExit(f'柵にかかる: {a.id} {a.box}')
    for p in placed:
        I.dress_rooms(p.plan)   # 施設の内装(依頼者の指示 2026-12-08「他の地域にも作ろう」)
        L.light_rooms(p.plan)
    ground, kinds = build_ground(placed)
    world = Stamp(NAME + '_world')
    world.v.update(ground.v)
    stamps = []
    for p in placed:
        st = p.stamp()
        world.v.update(st.v)
        stamps.append(st)
    bad, seen = walkable_check(world, placed, kinds)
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
        meta['buildings'].append({'id': p.id, 'stamp': NAME + '_' + p.id, 'kind': p.kind, 'box': list(p.box), 'top': top,
                                  'facing': T.rotate_dir('north', p.rot), 'doors': doors, 'spots': spots, 'rooms': rooms, 'sale': False,
                                  'wall_top': getattr(p.plan, 'wall_top', top)})
    with open(os.path.join(OUT, NAME + '.json'), 'w', encoding='utf-8') as f:
        json.dump(meta, f, ensure_ascii=False, indent=1)
    plan_image(placed, kinds, os.path.join(PREVIEW, NAME + '_plan.png'))
    if not fast:
        R.render(world.v, os.path.join(PREVIEW, NAME + '_iso_se.png'), yaw=0, scale=5)
        R.render(world.v, os.path.join(PREVIEW, NAME + '_iso_nw.png'), yaw=2, scale=5)
        R.render({k: v for k, v in world.v.items() if abs(k[0]) <= 22 and abs(k[2]) <= 22}, os.path.join(PREVIEW, NAME + '_square.png'), yaw=0, scale=10)
    print(len(placed), 'buildings', len(bad), 'problems')
    return placed, world


if __name__ == '__main__':
    main()
