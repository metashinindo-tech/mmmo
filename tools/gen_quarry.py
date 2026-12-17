#!/usr/bin/env python3
"""リーフェ T2 石切りの段町グラニア(site `quarry` (420, −800) 半径 60)の建物の作り直し。
依頼者の指示 2026-11-18「最初の町と同じ作り方(区画整理・広い道・全部の建物の内装・照明・NPC は建物の中)、ファンタジーライフを参考」。
段々の地面・石垣・城壁と赤い屋根の塔・東の門・石切り場の穴と起重機は今のまま Java(world/QuarryLayout。大通りを幅 7、広場を半径 10 に広げた)。
ここで組むのは建物(参考 0770 の石の柱の木の家、0792 の石の館と鐘楼、0796 の段の上の館)と、道と段の上の飾り(灯り・長椅子・花壇・石の置き場)。
書く物: mmmo_stamps/grania_<建物>.stamp・grania_ground.stamp(飾りだけ。地面は Java)・grania.json、tools/preview/grania_*.png
座標: u = 東、v = 南(町の中心から)、y = 段 0 の地面からの高さ。段 1 = +5、段 2 = +10。
区割り:
  段 1(真ん中): 東の門から東西の大通り(幅 7)が広場(半径 10)へ。大通りの北と南に家並み。広場の北東 = 商人ペトラの店、南西 = 鍛冶屋ギデオン。
  段 2(北): 石段を上がった所に見晴らしの段(長椅子と灯り)、石の館と鐘楼(見張りのレン)、家 2。東は石切り場の穴と起重機。
  段 0(南): 石段を下りた所に石工の親方マグヌスの館と石工の置き場(石切り台と切り出した石の山)、家 2。
使い方: python3 tools/gen_quarry.py [--fast]
"""
import json
import math
import os
import random
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_builds as B
import gen_ranch as RN
import gen_town1 as T
import mcrender as R
import town1_facilities as F
import town1_lib as L
import town1_interiors as I
from voxel_lib import AIR, OUT, Stamp, S, axis, slab, stairs

NAME = 'grania'
PREVIEW = T.PREVIEW
# QuarryLayout と同じ値
STEP, EDGE2, EDGE0, WALL_IN, WALL_OUT, MAIN_V, AVE, ST, PLAZA_R = 5, -16, 24, 54, 57, 4, 3, 2, 10
PIT = (20, -52, 52, -22)
PIT_STEP, PIT_BENCH, PIT_DEPTH = 3, 4, 12
SEED = 4500
START = (3, MAIN_V + 3)


def level(v):
    return 2 if v <= EDGE2 else (1 if v < EDGE0 else 0)


def stair_h(u, v):
    if abs(u) > ST:
        return -1
    if EDGE2 - 4 <= v <= EDGE2:
        return STEP + (EDGE2 - v)
    if EDGE0 <= v <= EDGE0 + 4:
        return EDGE0 + 4 - v
    return -1


def pit(u, v):
    return PIT[0] < u < PIT[2] and PIT[1] < v < PIT[3] and math.hypot(u, v) < WALL_IN - 3


def top(u, v):
    s = stair_h(u, v)
    if s >= 0:
        return s
    h = level(v) * STEP
    if pit(u, v):
        d = min(u - PIT[0], PIT[2] - u, v - PIT[1], PIT[3] - v)
        h -= min(PIT_DEPTH, (d // PIT_BENCH + 1) * PIT_STEP)
    return h


def street(u, v):
    if math.hypot(u, v - MAIN_V) <= PLAZA_R:
        return True
    if abs(v - MAIN_V) <= AVE and -WALL_IN <= u <= WALL_OUT + 3:
        return True
    return abs(u) <= ST and EDGE2 - 12 <= v <= EDGE0 + 10


class Placed(T.Placed):
    def __init__(self, bid, plan, u0, v0, facing, kind='house'):
        super().__init__(bid, plan, u0, v0, facing, kind)
        self.y = level(v0 if facing != 'north' else v0) * STEP
        lv = {level(v0), level(self.box[3])}
        if len(lv) != 1:
            raise SystemExit(f'{bid}: 段をまたぐ {self.box}')
        self.y = lv.pop() * STEP

    def stamp(self):
        st = Stamp(NAME + '_' + self.id)
        st.paste(self.plan.st, self.ox, self.y, self.oz, self.rot)
        return st


# ---- 建物

def near_door(p, sp):
    """戸の内の床のマス(戸に近い順。戸の正面の 2 マスは通り道なので除く)。"""
    dx = p.doors[0][0]
    cells = [(x, z) for x in range(1, sp.W - 1) for z in range(1, sp.D - 1) if not (x == dx and z <= 2)]
    return sorted(cells, key=lambda c: (abs(c[0] - dx) + c[1], c[1]))


STONE_POST = 'stone_bricks'
QUARRY = dict(base='stone', upper='timber', timber='spruce', plaster='white_terracotta', stone='stone_bricks', stone2='cobblestone', roof='brown',
              jetty=False, porch=False, door_wood='spruce', floor_wood='spruce', wood='spruce')


def flat_roof(p, sp, awning=True):
    """参考 0770: 平らな屋根と太い木の縁、四隅の明るい石の太い柱、橙の日除け。切妻を外して、天井の板・縁の丸太・柱の頭を足す。"""
    W, D, top = sp.W, sp.D, p.wall_top
    roof_b = set(L.ROOFS[sp.roof])
    for (x, y, z), s in list(p.st.v.items()):
        if y < top:
            continue
        b = s.split('[')[0].split(':')[-1]
        chim = 'brick' in b and z == D
        if chim and y <= top + 3:
            continue
        if y > top or (y == top and (z < 0 or z > D - 1 or x < 0 or x > W - 1)):
            if chim or b in roof_b or b == sp.plaster or 'pane' in b or 'trapdoor' in b or 'lantern' in b or 'glass' in b or b.endswith('_log') \
                    or b.endswith('_planks') or b.endswith('_stairs') or b.endswith('_slab') or 'wall' in b or 'leaves' in b or 'flower' in b:
                del p.st.v[(x, y, z)]
    for x in range(W):
        for z in range(D):
            p.set(x, top, z, L.planks(sp.timber))
            p.used.add((x, top, z))
    for x in range(-1, W + 1):
        for z in (-1, D):
            p.set(x, top + 1, z, L.log('stripped_spruce', 'x'))
            p.set(x, top, z, stairs('spruce_stairs', 'north' if z == -1 else 'south', 'top'))
    for z in range(0, D):
        for x in (-1, W):
            p.set(x, top + 1, z, L.log('stripped_spruce', 'z'))
            p.set(x, top, z, stairs('spruce_stairs', 'west' if x == -1 else 'east', 'top'))
    # 四隅の太い柱(2×2、上に頭)
    for (cx, cz, dx, dz) in ((0, 0, -1, -1), (W - 1, 0, 1, -1), (0, D - 1, -1, 1), (W - 1, D - 1, 1, 1)):
        for (x, z) in ((cx, cz), (cx + dx, cz), (cx, cz + dz), (cx + dx, cz + dz)):
            for y in range(0, top + 2):
                p.set(x, y, z, S(STONE_POST) if y % 4 else S('polished_andesite'))
            p.set(x, top + 2, z, slab('polished_andesite_slab', 'bottom'))
    # 煙突の頭
    for (x, y, z), s in list(p.st.v.items()):
        if z == D and y == top + 3 and 'brick' in s:
            p.set(x, top + 4, z, L.wall_block('brick_wall'))
    if awning:
        dx = p.doors[0][0] if p.doors else W // 2
        for x in range(1, W - 1):
            if abs(x - dx) <= 1:
                p.st.set(x, 3, -1, stairs('spruce_stairs', 'north'))
            elif x % 3 != 0:
                p.st.set(x, 3, -1, S('orange_terracotta'))


def house(bid, seed, W=10, D=9, floors=2, chimney='right'):
    p, sp = L.house(NAME + '_' + bid, W=W, D=D, floors=floors, chimney=chimney, seed=seed, **QUARRY)
    flat_roof(p, sp)
    return p


def shop():
    """商人ペトラの店(1 階 = 売り場、2 階 = 住まい)。石の柱の木の家の作り。"""
    p, sp = F.shop(NAME + '_shop', 'petra', 11, 10, 'brown', ('orange', 'white'), 'general', plaster='white_terracotta', base='stone', timber='spruce',
                   jetty=False, seed=12)
    flat_roof(p, sp, awning=False)
    # 店の印: 戸の脇の看板(樽)と、店先の品(樽と麻袋の代わりの羊毛)
    F.sign_bracket(p, sp.W - 3, 5, 0, S('barrel', facing='up', open=False), 'north')
    for (x2, s2) in ((1, S('barrel', facing='up', open=False)), (2, S('white_wool')), (sp.W - 2, S('barrel', facing='up', open=False))):
        p.st.set(x2, 1, -1, s2)
    return p


def smithy():
    p, sp = F.smith(name=NAME + '_smithy', npc='gideon', timber='spruce', plaster='white_terracotta', roof='slate', shed='deepslate_tile_stairs',
                    post='spruce', stone2='cobblestone', seed=13)
    p.W = sp.W + 8
    return p


def hall():
    """石の館と鐘楼(参考 0792: 石の壁・黒い瓦・正面の張り出し・鐘楼の塔)。見張りのレンは 1 階の戸の内。"""
    p, sp = L.house(NAME + '_hall', W=17, D=11, floors=2, base='stone', upper='stone', timber='dark_oak', plaster='white_terracotta', stone='stone_bricks',
                    stone2='cobblestone', roof='slate', jetty=False, porch=True, chimney='left', seed=14, wood='dark_oak',
                    rooms=[['study', 'living'], ['bedroom', 'storage']])
    W, D, top = sp.W, sp.D, p.wall_top
    # 鐘楼(正面の右の角から立ち上がる 5×5 の塔、上は開いた鐘の間と黒い寄棟)
    tx0, tz0 = W - 5, 0
    tt = top + 9
    for y in range(top + 1, tt):
        for x in range(tx0, tx0 + 5):
            for z in range(tz0, tz0 + 5):
                edge = x in (tx0, tx0 + 4) or z in (tz0, tz0 + 4)
                corner = x in (tx0, tx0 + 4) and z in (tz0, tz0 + 4)
                if not edge:
                    p.set(x, y, z, AIR)
                    continue
                if y >= tt - 3 and not corner:
                    p.set(x, y, z, AIR if y < tt - 1 else S('stone_bricks'))
                else:
                    p.set(x, y, z, S('stone_bricks') if (x + y + z) % 5 else S('mossy_stone_bricks'))
    p.set(tx0 + 2, tt - 1, tz0 + 2, S('chain', axis='y', waterlogged=False))
    p.set(tx0 + 2, tt - 2, tz0 + 2, L.lantern(True))
    F.hip(p, tx0, tz0, tx0 + 4, tz0 + 4, tt, 'slate')
    p.set(tx0 + 2, tt + 3, tz0 + 2, S('lightning_rod', facing='up', powered=False, waterlogged=False))
    # 正面の時計の代わりの丸窓
    p.set(tx0 + 2, top + 4, tz0, S('glass_pane', north=False, south=False, east=True, west=True, waterlogged=False))
    x, z = RN.find_spot(p, near_door(p, sp))
    p.spot('wren', x, 1, z, 180.0)
    return p


def mansion():
    """石工の親方マグヌスの館(参考 0796: 石の土台・漆喰と木・黒い瓦、3 階)。親方は 1 階の居間、戸の近く。"""
    p, sp = L.house(NAME + '_mansion', W=15, D=11, floors=3, base='stone', upper='timber', timber='dark_oak', plaster='white_terracotta',
                    stone='stone_bricks', stone2='cobblestone', roof='slate', jetty=True, porch=True, chimney='right', seed=15, wood='dark_oak',
                    rooms=[['workshop', 'living'], ['bedroom', 'study'], ['bedroom', 'storage']])
    x, z = RN.find_spot(p, near_door(p, sp))
    p.spot('magnus', x, 1, z, 180.0)
    return p


# ---- 区割り

def layout():
    pl = []

    def add(bid, plan, u0, v0, facing, kind='house'):
        pl.append(Placed(bid, plan, u0, v0, facing, kind))
    # 段 1: 大通りの北(正面は南、前の縁 v = −3)
    add('n1', house('n1', 1, W=10, D=9), -44, -12, 'south')
    add('n2', house('n2', 2, W=11, D=9, chimney='left'), -31, -12, 'south')
    add('n3', house('n3', 3, W=10, D=9), -18, -12, 'south')
    add('shop', shop(), 8, -13, 'south', 'facility')
    add('n4', house('n4', 4, W=10, D=9, chimney='left'), 22, -12, 'south')
    add('n5', house('n5', 5, W=10, D=9), 35, -12, 'south')
    # 段 1: 大通りの南(正面は北、前の縁 v = 11)
    add('s1', house('s1', 6, W=10, D=9, chimney='left'), -44, 11, 'north')
    add('smithy', smithy(), -30, 11, 'north', 'facility')
    add('s2', house('s2', 7, W=10, D=9), 8, 11, 'north')
    add('s3', house('s3', 8, W=10, D=9, chimney='left'), 21, 11, 'north')
    add('s4', house('s4', 9, W=9, D=9, floors=1), 34, 11, 'north')
    # 段 2: 見晴らしの段の北
    add('hall', hall(), -21, -36, 'south', 'facility')
    add('u1', house('u1', 10, W=10, D=9), 4, -36, 'south')
    add('u2', house('u2', 11, W=10, D=9, chimney='left'), -38, -32, 'east')
    # 段 0: 石段を下りた所
    add('mansion', mansion(), -24, 32, 'north', 'facility')
    add('d1', house('d1', 12, W=10, D=9), 8, 32, 'north')
    add('d2', house('d2', 13, W=10, D=9, chimney='left'), 22, 31, 'north')
    return pl


def lamp(g, u, y, v):
    g.set(u, y + 1, v, S('stone_brick_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    g.set(u, y + 2, v, L.log('spruce', 'y'))
    g.set(u, y + 3, v, L.log('spruce', 'y'))
    g.set(u, y + 4, v, L.lantern(False))


def build_ground(placed):
    """地面(Java の形を写した物。書き出すのは飾りだけ)と、確かめ用の世界。"""
    deco = Stamp(NAME + '_ground')
    world = {}
    rnd = random.Random(SEED)
    kinds = {}
    busy = set()
    for p in placed:
        for (x, y, z) in p.plan.st.v:
            busy.add(p.world(x, z))
    for u in range(-60, 61):
        for v in range(-60, 61):
            r = math.hypot(u, v)
            if r > 60:
                continue
            h = STEP if r >= WALL_OUT else top(u, v)
            k = 'street' if street(u, v) and r < WALL_IN else ('stair' if stair_h(u, v) >= 0 else ('pit' if pit(u, v) else 'grass'))
            if r >= WALL_IN and r < WALL_OUT:
                k = 'gate' if (u > 0 and abs(v - MAIN_V) <= AVE + 1) else 'wall'
            kinds[(u, v)] = k
            if k == 'wall':
                for y in range(h + 1, level(v) * STEP + 9):
                    world[(u, y, v)] = 'minecraft:stone_bricks'
            world[(u, h, v)] = 'minecraft:stone_bricks' if k in ('street', 'stair', 'gate') else ('minecraft:gravel' if k == 'pit' else 'minecraft:grass_block')
            for y in range(h - 3, h):
                world[(u, y, v)] = 'minecraft:dirt'
            if k == 'stair':
                up = -1 if top(u, v - 1) > h else (1 if top(u, v + 1) > h else 0)
                if up:
                    world[(u, h + 1, v)] = 'minecraft:stone_brick_stairs[facing=%s,half=bottom,shape=straight,waterlogged=false]' % ('north' if up < 0 else 'south')
    # 段の縁の低い壁(Java と同じ: 通りでない上の縁)
    for (u, v), k in kinds.items():
        if k in ('grass',) and not pit(u, v):
            h = top(u, v)
            if any(top(u + du, v + dv) < h - 1 for du, dv in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                world[(u, h + 1, v)] = 'minecraft:stone_brick_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]'
    # 大通りと通りの灯り(縁、9 おき)
    for t in range(-48, 50, 9):
        for vv in (MAIN_V - AVE - 1, MAIN_V + AVE + 1):
            if kinds.get((t, vv)) == 'grass' and (t, vv) not in busy and math.hypot(t, vv - MAIN_V) > PLAZA_R:
                lamp(deco, t, top(t, vv), vv)
                busy.add((t, vv))
    for t in (-30, -24, 14, 20, 34, 38):
        for uu in (-ST - 1, ST + 1):
            if kinds.get((uu, t)) == 'grass' and (uu, t) not in busy:
                lamp(deco, uu, top(uu, t), t)
                busy.add((uu, t))
    # 広場(段 1): 真ん中は空け(転移地点)、石の柱の噴水の代わりに石工の記念の柱と花壇 4、長椅子、灯り
    y1 = STEP
    for (cu, cv) in ((-6, MAIN_V - 6), (6, MAIN_V - 6), (-6, MAIN_V + 6), (6, MAIN_V + 6)):
        for du in (-1, 0, 1):
            for dv in (-1, 0, 1):
                edge = (du, dv) != (0, 0)
                deco.set(cu + du, y1 + 1, cv + dv, S('stone_brick_slab', type='bottom', waterlogged=False) if edge else S('grass_block', snowy=False))
        deco.set(cu, y1 + 2, cv, S(rnd.choice(L.FLOWERS)))
    for (cu, cv) in ((-6, MAIN_V - 6), (6, MAIN_V + 6)):
        deco.set(cu, y1 + 1, cv, S('stone_bricks'))
        for y in range(y1 + 2, y1 + 6):
            deco.set(cu, y, cv, S('stone_bricks') if y < y1 + 5 else S('chiseled_stone_bricks'))
        deco.set(cu, y1 + 6, cv, L.lantern(False))
    for (u, v, f) in ((-3, MAIN_V - 8, 'south'), (3, MAIN_V + 8, 'north'), (-8, MAIN_V + 5, 'east'), (8, MAIN_V - 5, 'west')):
        deco.set(u, y1 + 1, v, L.bench('spruce', f))
    for (u, v) in ((-10, MAIN_V - 5), (10, MAIN_V - 5), (-10, MAIN_V + 5), (10, MAIN_V + 5)):
        if (u, v) not in busy:
            lamp(deco, u, y1, v)
    # 見晴らしの段(段 2 の南の縁、石段の上): 長椅子と灯りと花の箱
    y2 = 2 * STEP
    for u in range(-18, 19, 6):
        if abs(u) <= ST + 1 or (u, -19) in busy:
            continue
        deco.set(u, y2 + 1, -19, L.bench('spruce', 'south'))
        if (u + 3, -19) not in busy and abs(u + 3) > ST + 1:
            lamp(deco, u + 3, y2, -19)
    # 石工の置き場(段 0 の東: 切り出した石の山と石切り台、屋根付きの作業台)
    y0 = 0
    for (cu, cv) in ((12, 46), (24, 45), (36, 40)):
        if any((cu + du, cv + dv) in busy for du in range(-3, 4) for dv in range(-2, 3)):
            continue
        for du in range(-2, 3):
            for dv in range(-1, 2):
                hgt = 2 - max(abs(du) // 2, abs(dv))
                for i in range(1, hgt + 1):
                    deco.set(cu + du, y0 + i, cv + dv, S('smooth_stone') if (du + dv + i) % 2 == 0 else S('stone_bricks'))
        deco.set(cu + 3, y0 + 1, cv, S('stonecutter', facing='west'))
        deco.set(cu - 3, y0 + 1, cv, S('stonecutter', facing='east'))
    # 段 0 の通りの先の灯り
    for (u, v) in ((-4, 40), (4, 40)):
        if (u, v) not in busy:
            lamp(deco, u, 0, v)
    world_v = dict(world)
    for k2, s in deco.v.items():
        world_v[k2] = s
    return deco, world_v, kinds


def walkable_check(world, placed):
    def solid(s):
        if s is None or s == AIR:
            return False
        b = s.split('[')[0].split(':')[-1]
        if any(k in b for k in ('carpet', 'flower', 'tulip', 'poppy', 'daisy', 'orchid', 'allium', 'bluet', 'cornflower', 'lily_of', 'dandelion',
                                'short_grass', 'fern', 'pressure_plate', 'rail', 'torch', 'vine')):
            return False
        return not (b.endswith('_door') or b.endswith('fence_gate'))

    def stand(u, y, v):
        return solid(world.get((u, y - 1, v))) and not solid(world.get((u, y, v))) and not solid(world.get((u, y + 1, v)))

    start = (START[0], STEP + 1, START[1])
    seen = {start}
    stack = [start]
    while stack:
        u, y, v = stack.pop()
        for du, dv in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                n = (u + du, y + dy, v + dv)
                if n in seen or abs(n[0]) > 62 or abs(n[2]) > 62 or n[1] < -14 or n[1] > 30:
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
            if not stand(u, y + p.y, v):
                bad.append(f'{p.id}:{name} の立つ所が空いていない ({u},{y + p.y},{v})')
            elif not any((u + du, y + p.y, v + dv) in seen for du in (-1, 0, 1) for dv in (-1, 0, 1)):
                bad.append(f'{p.id}:{name} へ行けない ({u},{y + p.y},{v})')
        for (x, z, fc) in p.plan.doors:
            u, v = p.world(x, z)
            if not any((u + du, p.y + 1, v + dv) in seen for du in (-1, 0, 1) for dv in (-1, 0, 1)):
                bad.append(f'{p.id} の戸口へ行けない ({u},{v})')
    if not any((u, STEP + 1, v) in seen for u in range(57, 61) for v in range(MAIN_V - 2, MAIN_V + 3)):
        bad.append('東の門の外へ出られない')
    return bad, seen


def main():
    fast = '--fast' in sys.argv
    placed = layout()
    for i, a in enumerate(placed):
        for b in placed[i + 1:]:
            (a0, b0, a1, b1), (c0, d0, c1, d1) = a.box, b.box
            if a0 - 1 <= c1 and a1 + 1 >= c0 and b0 - 1 <= d1 and b1 + 1 >= d0:
                raise SystemExit(f'重なり: {a.id} {a.box} と {b.id} {b.box}')
        for (u, v) in ((a.box[0], a.box[1]), (a.box[2], a.box[1]), (a.box[0], a.box[3]), (a.box[2], a.box[3])):
            if math.hypot(u, v) > WALL_IN - 3:
                raise SystemExit(f'城壁にかかる: {a.id} {a.box}')
            if pit(u, v) or stair_h(u, v) >= 0 or street(u, v):
                raise SystemExit(f'道か穴にかかる: {a.id} {a.box}')
    for p in placed:
        I.dress_rooms(p.plan)   # 施設の内装(依頼者の指示 2026-12-08「他の地域にも作ろう」)
        L.light_rooms(p.plan)
    deco, world_v, kinds = build_ground(placed)
    stamps = []
    for p in placed:
        st = p.stamp()
        world_v.update(st.v)
        stamps.append(st)
    bad, seen = walkable_check(world_v, placed)
    for b in bad:
        print('!!', b)
    meta = {'version': 1, 'ground': NAME + '_ground', 'buildings': []}
    for f in os.listdir(OUT):
        if f.startswith(NAME + '_') and f.endswith('.stamp'):
            os.remove(os.path.join(OUT, f))
    deco.export((0, 0, 0))
    for p, st in zip(placed, stamps):
        st.export((0, 0, 0))
        topy = max((y for (x, y, z) in p.plan.st.v), default=0) + p.y
        spots = {}
        for name, (x, y, z, yaw) in p.plan.spots.items():
            u, v = p.world(x, z)
            spots[name] = [u, y + p.y, v, T.yaw_rot(yaw, p.rot)]
        doors = []
        for (x, z, fc) in p.plan.doors:
            u, v = p.world(x, z)
            du, dv = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[T.rotate_dir(fc, p.rot)]
            doors.append([u, v, u + du, v + dv])
        rooms = []
        for (role, x0, z0, x1, z1, y) in p.plan.rooms:
            a, b = p.world(x0, z0), p.world(x1, z1)
            rooms.append([role, min(a[0], b[0]), min(a[1], b[1]), max(a[0], b[0]), max(a[1], b[1]), y + p.y])
        meta['buildings'].append({'id': p.id, 'stamp': NAME + '_' + p.id, 'kind': p.kind, 'box': list(p.box), 'top': topy, 'base': p.y,
                                  'facing': T.rotate_dir('north', p.rot), 'doors': doors, 'spots': spots, 'rooms': rooms, 'sale': False,
                                  'wall_top': getattr(p.plan, 'wall_top', 0) + p.y})
    with open(os.path.join(OUT, NAME + '.json'), 'w', encoding='utf-8') as f:
        json.dump(meta, f, ensure_ascii=False, indent=1)
    plan_image(placed, kinds, os.path.join(PREVIEW, NAME + '_plan.png'))
    if not fast:
        tower = B.quarry_tower()
        tv = dict(world_v)
        mid = (WALL_IN + WALL_OUT) / 2.0 - 0.5
        for a in (45, 90, 135, 180, 225, 270, 315):
            u, v = round(mid * math.cos(math.radians(a))), round(mid * math.sin(math.radians(a)))
            t = Stamp('t')
            t.paste(tower, u, level(v) * STEP, v, 0)
            tv.update(t.v)
        R.render(tv, os.path.join(PREVIEW, NAME + '_iso_se.png'), yaw=0, scale=5)
        R.render({k: v for k, v in tv.items() if abs(k[0]) <= 24 and -22 <= k[2] <= 26}, os.path.join(PREVIEW, NAME + '_square.png'), yaw=0, scale=9)
    print(len(placed), 'buildings', len(bad), 'problems')


def plan_image(placed, kinds, out):
    from PIL import Image, ImageDraw
    s = 6
    im = Image.new('RGB', (133 * s, 133 * s), (60, 110, 55))
    d = ImageDraw.Draw(im)
    o = 66
    for (u, v), k in kinds.items():
        lv = level(v)
        base = {0: (95, 140, 80), 1: (110, 160, 90), 2: (130, 180, 100)}[lv]
        c = {'street': (185, 180, 170), 'stair': (150, 150, 150), 'pit': (120, 120, 120), 'wall': (90, 90, 90), 'gate': (160, 140, 110)}.get(k, base)
        d.rectangle([(u + o) * s, (v + o) * s, (u + o + 1) * s - 1, (v + o + 1) * s - 1], fill=c)
    for p in placed:
        u0, v0, u1, v1 = p.box
        c = (210, 120, 60) if p.kind == 'facility' else (190, 160, 120)
        d.rectangle([(u0 + o) * s, (v0 + o) * s, (u1 + o + 1) * s - 1, (v1 + o + 1) * s - 1], fill=c, outline=(40, 30, 20))
        d.text(((u0 + o) * s + 3, (v0 + o) * s + 3), p.id, fill=(0, 0, 0))
    im.save(out)


if __name__ == '__main__':
    main()
