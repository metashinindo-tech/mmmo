#!/usr/bin/env python3
"""エルダ大森林の桜の社の町ハナミヤ(中心 (−1660, −1290)・1 段目の地面 78)の作り直し。
依頼者の指示 2026-11-18「次(エルダの町を 1 つずつ)。最初の町と同じ作り方(区画整理・広い道・全部の建物の内装・照明・NPC は建物の中)、ファンタジーライフを参考」。
今のまま Java(world/HanamiyaLayout)に残す物: 石垣の段 4 つと石段、参道(幅 7 に広げた)・段の通り・広場(半径 9 に広げた)の地面、鳥居 2、石灯籠、
三重の塔、境内の拝殿(目利きカエデ)と本殿、御神木の桜 6、転移地点。
ここで組む物: 施設と家(白壁・黒瓦: 依頼者の決定 2026-11-12。町家・平屋・蔵)、段の上の飾り(灯り・長椅子・桜・畑・井戸・屋台)。
書く物: mmmo_stamps/hanamiya_<建物>.stamp・hanamiya_ground.stamp(飾りだけ。地面は Java)・hanamiya.json、tools/preview/hanamiya2_*.png
座標: u = 東、v = 南(町の中心から)、y = 段 0 の地面からの高さ(段ごとに +5)。
区割り(段々の門前町):
  段 0(南の入口): 大鳥居から参道。参道の両脇と通り(v = 44)に町家。通りの北の東 = 鍛冶屋(テツ)。
  段 1: 広場(転移地点)。通り(v = 14)の南 = 宿(ちよ)とギルド(受付は居ない。前のまま)、北 = 店(ミズホ)。参道と通りに町家。
  段 2: 通り(v = −13)に平屋と蔵、三重の塔。参道の上の石段の脇 = 社務所(宮守ツバキ)。
  段 3: 境内(Java)。
使い方: python3 tools/gen_hanamiya.py [--fast]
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

NAME = 'hanamiya'
PREVIEW = T.PREVIEW
SEED = 1200
L.ROOFS.setdefault('black', ('polished_blackstone_brick_stairs', 'polished_blackstone_bricks', 'polished_blackstone_brick_slab'))
L.ROOFS.setdefault('deepbrick', ('deepslate_brick_stairs', 'deepslate_bricks', 'deepslate_brick_slab'))

# ---- HanamiyaLayout と同じ形
R_TOWN = 62
STEP = 5
EDGE = [0, 28, 0, -26]
STREETS = [44, 14, -13]
APPROACH = 3                 # 参道の半幅(幅 7)
PLAZA_V, PLAZA_R = 14, 9
PAGODA = (-40, -22, -34, -16, 2)   # 三重の塔(u0, v0, u1, v1, 軒)
START = (0, PLAZA_V + 3)


def edge(k, u):
    far = max(0.0, min(1.0, (abs(u) - 6) / 8.0))
    return EDGE[k] + 2.5 * math.sin(u / 13.0 + k * 1.7) * far


def level(u, v):
    for k in (3, 2, 1):
        if v < edge(k, u):
            return k
    return 0


def top(u, v):
    if u * u + v * v > R_TOWN * R_TOWN:
        return 0
    k = level(u, v)
    if abs(u) <= APPROACH and k > 0:
        s = EDGE[k] - v
        if 1 <= s < STEP:
            return STEP * (k - 1) + s
    return STEP * k


def stair_step(u, v):
    if abs(u) > APPROACH:
        return False
    k = level(u, v)
    if k == 0:
        return False
    s = EDGE[k] - v
    return 1 <= s < STEP


def wall(u, v):
    t = top(u, v)
    return top(u + 1, v) < t - 1 or top(u - 1, v) < t - 1 or top(u, v + 1) < t - 1 or top(u, v - 1) < t - 1


def approach(u, v):
    return abs(u) <= APPROACH


def street(u, v):
    k = level(u, v)
    return k < 3 and abs(v - STREETS[k]) <= 2 and abs(u) <= 56


def plaza(u, v):
    return u * u + (v - PLAZA_V) ** 2 <= PLAZA_R * PLAZA_R


def kind_at(u, v):
    if u * u + v * v > R_TOWN * R_TOWN:
        return None
    if stair_step(u, v):
        return 'stair'
    if approach(u, v):
        return 'approach'
    if wall(u, v):
        return 'wall'
    if plaza(u, v):
        return 'plaza'
    if street(u, v):
        return 'street'
    if level(u, v) == 3:
        return 'shrine'
    return 'grass'


class Placed(T.Placed):
    def __init__(self, bid, plan, u0, v0, facing, kind='house', style=None):
        super().__init__(bid, plan, u0, v0, facing, kind)
        self.style = style
        lv = {level(u, v) for u in (self.box[0], self.box[2]) for v in (self.box[1], self.box[3])}
        if len(lv) != 1:
            raise ValueError(f'{bid}: 段をまたぐ {self.box}')
        self.level = lv.pop()
        self.y = self.level * STEP

    def stamp(self):
        st = Stamp(NAME + '_' + self.id)
        st.paste(self.plan.st, self.ox, self.y, self.oz, self.rot)
        return st


# ---- 白壁・黒瓦の作り

JP = dict(base='timber', upper='timber', timber='dark_oak', plaster='calcite', stone='stone_bricks', stone2='cobblestone', door_wood='dark_oak',
          floor_wood='spruce', wood='dark_oak', jetty=False, porch=False)


def jp(p, lattice='spruce', hisashi=None):
    """洋風の窓の飾りを外し、窓を格子(開いた跳ね上げ戸)に、正面の 1 階の上に庇(hisashi = 屋根の階段のブロック)。"""
    W, D = p.W, p.D
    for (x, y, z), s in list(p.st.v.items()):
        if s is None:
            continue
        b = s.split('[')[0].split(':')[-1]
        outside = x < 0 or x >= W or z < 0 or z >= D
        if outside and y >= 2 and (b.endswith('_trapdoor') or 'azalea' in b):
            del p.st.v[(x, y, z)]
            continue
        if b.endswith('glass_pane'):
            out = 'west' if x <= 0 else 'east' if x >= W - 1 else 'north' if z <= 0 else 'south'
            p.st.set(x, y, z, S(lattice + '_trapdoor', facing=out, half='bottom', open=True, powered=False, waterlogged=False))
    if hisashi:
        for x in range(-1, W + 1):
            if p.get(x, L.STORY, -1) in (None, AIR):
                p.st.set(x, L.STORY, -1, stairs(hisashi, 'south'))


def namako(p, seed):
    """蔵の海鼠壁(腰の 2 段は黒と白の市松)。"""
    for (x, y, z), s in list(p.st.v.items()):
        if y in (1, 2) and s is not None and s.split('[')[0].endswith(':calcite') and (x in (0, p.W - 1) or z in (0, p.D - 1)):
            p.st.set(x, y, z, S('polished_blackstone_bricks') if (x + z + y) % 2 == 0 else S('calcite'))


ROOF_JP = ['slate', 'slate', 'slate', 'deepbrick', 'deepbrick', 'black', 'black', 'dark']


def house(name, W, D, seed, style):
    rnd = random.Random(seed)
    roof = ROOF_JP[seed % len(ROOF_JP)]
    kw = dict(JP)
    kw['timber'] = rnd.choice(['dark_oak', 'dark_oak', 'spruce'])
    kw['plaster'] = rnd.choice(['calcite', 'calcite', 'white_terracotta'])
    kw['door_wood'] = rnd.choice(['dark_oak', 'spruce', 'cherry'])
    if style == 'machiya':
        p, sp = L.house(name, W=W, D=D, floors=2, seed=seed, roof=roof, chimney=None, rooms=[['living'], ['bedroom']] if D <= 6 else None, **kw)
        jp(p, 'spruce', L.ROOFS[roof][0])
    elif style == 'heiya':
        p, sp = L.house(name, W=W, D=D, floors=1, seed=seed, roof=roof, chimney=None, **dict(kw, base='stone', stone='stone_bricks'))
        jp(p, 'dark_oak')
    else:   # kura
        p, sp = L.house(name, W=W, D=D, floors=2, seed=seed, roof='black' if seed % 2 else 'slate', chimney=None,
                        rooms=[['storage'], ['bedroom']] if D <= 6 else [['storage', 'storage'], ['bedroom', 'study']], **dict(kw, plaster='calcite'))
        jp(p, 'dark_oak')
        namako(p, seed)
    return p


def guild():
    """冒険者ギルド(受付の人は居ない。前のまま)。2 階の白壁、1 階 = 受付の台・依頼の掲示(本棚と書見台)・長椅子、正面に紺と金の垂れ幕。"""
    W, D = 13, 8
    p, sp = L.house(NAME + '_guild', W=W, D=D, floors=2, seed=61, roof='slate', chimney=None, rooms=[['none'], ['study', 'bedroom']], **JP)
    zc = 4
    for x in range(1, W - 1):
        if x == W - 3:
            p.keep.update({(x, 1, zc), (x, 2, zc)})
            continue
        p.put(x, 1, zc, L.counter('dark_oak', 'north', 'spruce_planks', 1 + x % 3), force=True)
    for x in range(1, W - 1):
        if p.free(x, 1, D - 2):
            p.put(x, 1, D - 2, S('bookshelf') if x % 3 else S('lectern', facing='north', has_book=False, powered=False))
    for (x, z, f) in ((1, 2, 'east'), (W - 2, 2, 'west')):
        p.put(x, 1, z, L.bench('spruce', f))
    for x in (3, W - 4):
        p.put(x, 1, 2, L.table('spruce'))
    p.rooms.append(('guild', 1, 1, W - 2, zc, 1))
    jp(p, 'spruce', 'deepslate_tile_stairs')
    for x in (2, 5, W - 6, W - 3):
        for y in (6, 7):
            p.st.set(x, y, -1, S('blue_wool') if y > 6 else S('yellow_wool'))
    return p


def inn():
    """宿(女将ちよ)。2 階の白壁。1 階 = 帳場と囲炉裏の間(台・卓・座布団)、2 階 = 客室。"""
    W, D = 17, 8
    p, sp = L.house(NAME + '_inn', W=W, D=D, floors=2, seed=62, roof='deepbrick', chimney=None, rooms=[['none'], ['bedroom', 'bedroom']], **JP)
    zc = 4
    for x in range(1, 7):
        p.put(x, 1, zc, L.counter('dark_oak', 'north', 'spruce_planks', 1 + x % 3), force=True)
    p.keep.update({(7, 1, zc), (7, 2, zc)})
    p.spot('chiyo', 3, 1, zc + 1, 180.0)
    for x in range(1, 7):
        if p.free(x, 1, zc + 2):
            p.put(x, 1, zc + 2, S('barrel', facing='north', open=False) if x % 2 else L.shelf('dark_oak', 'north'))
    for (cx, cz) in ((10, 3), (13, 5)):
        if p.free(cx, 1, cz):
            p.put(cx, 1, cz, L.table('spruce'))
            F.put_on(p, cx, 2, cz, L.cup('wood', 'north', 2))
            for (dx, dz) in ((-1, 0), (1, 0)):
                if p.free(cx + dx, 1, cz + dz):
                    p.put(cx + dx, 1, cz + dz, S('red_carpet'))
    p.rooms.append(('tavern', 1, 1, W - 2, D - 2, 1))
    jp(p, 'spruce', 'deepslate_brick_stairs')
    F.sign_bracket(p, W - 3, 5, -1, S('barrel', facing='up', open=False), 'north')
    return p


def shop():
    p, sp = F.shop(NAME + '_shop', 'mizuho', 11, 9, 'slate', ('blue', 'white'), 'general', plaster='calcite', base='timber', timber='dark_oak',
                   jetty=False, seed=81, symbol=S('barrel', facing='up', open=False))
    jp(p, 'spruce')
    return p


def smithy():
    p, sp = F.smith(name=NAME + '_smithy', npc='tetsu', timber='dark_oak', plaster='calcite', roof='black', shed='deepslate_tile_stairs',
                    post='dark_oak', stone2='mossy_cobblestone', seed=82)
    p.W = sp.W + 8
    jp(p, 'dark_oak')
    return p


def office():
    """社務所(宮守ツバキ)。平屋の白壁。授与所の台(お守り = 蝋燭と鐘)、奥に棚、本。"""
    W, D = 9, 7
    p, sp = L.house(NAME + '_office', W=W, D=D, floors=1, seed=71, roof='slate', chimney=None, rooms=[['none']], **dict(JP, base='stone'))
    zc = 3
    for x in range(1, W - 1):
        if x == W - 2:
            p.keep.update({(x, 1, zc), (x, 2, zc)})
            continue
        p.put(x, 1, zc, L.counter('dark_oak', 'north', 'spruce_planks', 1 + x % 3), force=True)
    for x in (2, 4):
        F.put_on(p, x, 2, zc, S('candle', candles=3, lit=True, waterlogged=False))
    F.put_on(p, 3, 2, zc, S('bell', attachment='floor', facing='north', powered=False))
    x, z = RN.find_spot(p, [(3, zc + 1), (4, zc + 1), (2, zc + 1), (5, zc + 1)])
    p.spot('tsubaki', x, 1, z, 180.0)
    for x in range(1, W - 1):
        if p.free(x, 1, D - 2):
            p.put(x, 1, D - 2, S('bookshelf') if x % 2 else L.shelf('dark_oak', 'north'))
    p.rooms.append(('office', 1, 1, W - 2, D - 2, 1))
    jp(p, 'dark_oak', 'deepslate_tile_stairs')
    return p


# ---- 区割り

def box_cells(b):
    for u in range(b[0], b[2] + 1):
        for v in range(b[1], b[3] + 1):
            yield u, v


def layout():
    pl = []
    reserved = [(PAGODA[0] - PAGODA[4] - 1, PAGODA[1] - PAGODA[4] - 1, PAGODA[2] + PAGODA[4] + 1, PAGODA[3] + PAGODA[4] + 1)]

    def ok_box(b, lv=None):
        """足元が同じ段の草地、石垣から 2 離す、町の中(半径 55)、ほかの建物から 1 空ける。"""
        u0, v0, u1, v1 = b
        lvl = level(u0, v0) if lv is None else lv
        for (u, v) in box_cells(b):
            if kind_at(u, v) != 'grass' or level(u, v) != lvl or u * u + v * v > 55 * 55:
                return False
        for u in range(u0 - 2, u1 + 3):
            for v in range(v0 - 2, v1 + 3):
                if wall(u, v):
                    return False
        for (a0, b0, a1, b1) in [p.box for p in pl] + reserved:
            if u0 - 1 <= a1 and u1 + 1 >= a0 and v0 - 1 <= b1 and v1 + 1 >= b0:
                return False
        return True

    def add(bid, plan, u0, v0, facing, kind='facility', style=None):
        pp = Placed(bid, plan, u0, v0, facing, kind, style)
        if not ok_box(pp.box):
            raise SystemExit(f'{bid} が置けない: {pp.box}')
        pl.append(pp)
        return pp

    # 施設
    add('shop', shop(), 12, 3, 'south')                  # 段 1 の通りの北(東)
    add('inn', inn(), -25, 17, 'north')                  # 段 1 の通りの南(西)
    add('guild', guild(), 10, 17, 'north')               # 段 1 の通りの南(東)
    add('smithy', smithy(), 7, 31, 'south')              # 段 0 の通りの北(東)
    add('office', office(), 5, -24, 'west')              # 段 2 の参道の東、石段の下
    n = [0]
    rnd = random.Random(SEED)

    def box_of(W, D, u0, v0, facing):
        return (u0, v0, u0 + W - 1, v0 + D - 1) if facing in ('north', 'south') else (u0, v0, u0 + D - 1, v0 + W - 1)

    def try_add(st, W, D, u0, v0, facing):
        b = box_of(W, D, u0, v0, facing)
        if not ok_box(b):
            return None
        plan = house(NAME + '_h%d' % n[0], W, D, 300 + n[0], st)
        pp = Placed('h%d' % n[0], plan, u0, v0, facing, 'house', st)
        pl.append(pp)
        n[0] += 1
        return pp

    def style_for(lv):
        q = rnd.random()
        if lv == 0:
            return 'machiya' if q < 0.7 else 'kura' if q < 0.9 else 'heiya'
        if lv == 1:
            return 'machiya' if q < 0.6 else 'heiya' if q < 0.8 else 'kura'
        return 'machiya' if q < 0.3 else 'heiya' if q < 0.7 else 'kura'

    def size_for(st):
        if st == 'machiya':
            return rnd.randint(6, 8), rnd.randint(8, 9)
        return rnd.randint(7, 9), rnd.randint(7, 8)

    def run(a0, a1, place, lv):
        """通りに沿って a0 → a1 へ、家を 1 マスの隙間で連ねる。奥行きは入る所まで縮める。"""
        a = a0
        while a <= a1:
            st = style_for(lv)
            W, D = size_for(st)
            got = None
            for dd in range(D, 5, -1):
                u0, v0, facing = place(a, W, dd)
                got = try_add(st, W, dd, u0, v0, facing)
                if got:
                    break
            a += (W + 1) if got else 1

    for k in range(3):
        S_ = STREETS[k]
        # 参道の両脇(参道を向く)。通りより参道寄りの所
        run(-60, 60, lambda a, W, D, S_=S_: (-APPROACH - D, a, 'east'), k)
        run(-60, 60, lambda a, W, D, S_=S_: (APPROACH + 1, a, 'west'), k)
        # 通りの北(南向き)と南(北向き)
        run(-56, 56, lambda a, W, D, S_=S_: (a, S_ - 2 - D, 'south'), k)
        run(-56, 56, lambda a, W, D, S_=S_: (a, S_ + 3, 'north'), k)
    return pl


# ---- 飾り

def lamp(g, u, y, v):
    """石灯籠。"""
    g.set(u, y, v, S('stone_brick_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    g.set(u, y + 1, v, L.lantern(False))
    g.set(u, y + 2, v, S('stone_brick_slab', type='bottom', waterlogged=False))


def cherry(g, u, y, v, trunk, rad, rnd):
    for i in range(1, trunk + 1):
        g.set(u, y + i - 1, v, axis('cherry_log', 'y'))
    cy = trunk + 1
    for du in range(-rad, rad + 1):
        for dv in range(-rad, rad + 1):
            for i in range(trunk - rad // 2, trunk + rad + 1):
                ry = (i - cy) / (rad * 0.9 if i < cy else rad * 0.7)
                d = (du * du + dv * dv) / float(rad * rad) + ry * ry
                if d <= 1 and (du, dv) != (0, 0) or (du, dv) == (0, 0) and i > trunk:
                    if d <= 1 and rnd.random() < 0.92:
                        g.set(u + du, y + i - 1, v + dv, S('cherry_leaves', distance=1, persistent=True, waterlogged=False))
            if rad - 1 <= math.hypot(du, dv) <= rad and rnd.random() < 0.4:
                g.set(u + du, y + trunk - rad // 2 - 2, v + dv, S('cherry_leaves', distance=1, persistent=True, waterlogged=False))


def build_ground(placed):
    g = Stamp(NAME + '_ground')
    rnd = random.Random(SEED)
    kinds = {}
    world = {}
    busy = set()
    for p in placed:
        for (x, y, z) in p.plan.st.v:
            if y >= 0:
                busy.add(p.world(x, z))
        u0, v0, u1, v1 = p.box
        for u in range(u0 - 1, u1 + 2):
            for v in range(v0 - 1, v1 + 2):
                busy.add((u, v))
    for u in range(-R_TOWN, R_TOWN + 1):
        for v in range(-R_TOWN, R_TOWN + 1):
            k = kind_at(u, v)
            if k is None:
                continue
            kinds[(u, v)] = k
            t = top(u, v)
            # 歩ける所の検査と絵のための地面(Java と同じ形。型には入れない)
            world[(u, t, v)] = {'stair': 'minecraft:stone_brick_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]',
                                'approach': 'minecraft:stone_bricks', 'wall': 'minecraft:mossy_stone_bricks', 'plaza': 'minecraft:chiseled_stone_bricks',
                                'street': 'minecraft:dirt_path', 'shrine': 'minecraft:gravel'}.get(k, 'minecraft:grass_block[snowy=false]')
            for i in range(max(0, t - 5), t):
                world[(u, i, v)] = 'minecraft:stone'
            if k == 'wall':
                world[(u, t + 1, v)] = 'minecraft:stone_brick_wall[east=none,west=none,north=none,south=none,up=true,waterlogged=false]'
    pagoda = (PAGODA[0] - PAGODA[4], PAGODA[1] - PAGODA[4], PAGODA[2] + PAGODA[4], PAGODA[3] + PAGODA[4])
    for (u, v) in box_cells(pagoda):
        busy.add((u, v))

    def free(u, v, r=0):
        return all(kinds.get((u + du, v + dv)) == 'grass' and (u + du, v + dv) not in busy and not wall(u + du, v + dv)
                   and level(u + du, v + dv) == level(u, v) for du in range(-r, r + 1) for dv in range(-r, r + 1))

    def mark(u, v, r=0):
        for du in range(-r, r + 1):
            for dv in range(-r, r + 1):
                busy.add((u + du, v + dv))

    # 広場: 真ん中は転移地点と生産台で空ける(半径 5)。縁に屋台 2・長椅子・灯籠・桜の植え枡
    y1 = STEP + 1
    for (du, good, col) in ((-7, S('barrel', facing='up', open=False), ('red', 'white')), (5, S('pumpkin'), ('blue', 'white'))):
        st = F.stall('stall', good, col)
        g.paste(st.st, du, STEP, PLAZA_V - 8, 0)
    for (u, v, f) in ((-7, PLAZA_V + 6, 'north'), (7, PLAZA_V + 6, 'north'), (-8, PLAZA_V + 3, 'east'), (8, PLAZA_V + 3, 'west')):
        g.set(u, y1, v, L.bench('dark_oak', f))
    for (u, v) in ((-6, PLAZA_V - 6), (6, PLAZA_V - 6), (-6, PLAZA_V + 6), (6, PLAZA_V + 6)):
        if (u, v) not in busy:
            lamp(g, u, y1, v)
            busy.add((u, v))
    # 通りの灯籠(10 おき、通りの両脇)と参道の灯籠(段ごとに両脇)
    for k in range(3):
        S_ = STREETS[k]
        for u in range(-50, 51, 10):
            for v in (S_ - 3, S_ + 3):
                if free(u, v):
                    lamp(g, u, STEP * k + 1, v)
                    mark(u, v)
    for v in range(-24, 60, 7):
        for u in (-APPROACH - 1, APPROACH + 1):
            if free(u, v):
                lamp(g, u, top(u, v) + 1, v)
                mark(u, v)
    # 井戸(段 0 と段 2)
    for (u, v) in ((-30, 50), (30, -6)):
        if free(u, v, 2):
            w = Stamp('w')
            T.well(w, 0, 0)
            g.paste(w, u, top(u, v), v, 0)
            mark(u, v, 2)
    # 家の裏の畑と桜
    for p in placed:
        if p.kind != 'house':
            continue
        u0, v0, u1, v1 = p.box
        back = {'north': (0, 1), 'south': (0, -1), 'east': (-1, 0), 'west': (1, 0)}[p.facing]
        cu = (u0 + u1) // 2 + back[0] * ((u1 - u0) // 2 + 4)
        cv = (v0 + v1) // 2 + back[1] * ((v1 - v0) // 2 + 4)
        if free(cu, cv, 2) and level(cu, cv) == p.level:
            if rnd.random() < 0.5:
                gg = Stamp('gg')
                T.garden(gg, 0, 0, rnd)
                g.paste(gg, cu, top(cu, cv), cv, 0)
            else:
                cherry(g, cu, top(cu, cv) + 1, cv, rnd.randint(4, 5), 3, rnd)
            mark(cu, cv, 2)
    # 空き地の桜(段 0〜2)と草花
    cells = sorted(kinds)
    rnd.shuffle(cells)
    for (u, v) in cells:
        if kinds[(u, v)] != 'grass' or level(u, v) == 3:
            continue
        if free(u, v, 3) and rnd.random() < 0.06:
            cherry(g, u, top(u, v) + 1, v, rnd.randint(4, 5), rnd.choice([3, 4]), rnd)
            mark(u, v, 3)
    for (u, v), k in kinds.items():
        if k == 'grass' and (u, v) not in busy and level(u, v) < 3 and g.get(u, top(u, v) + 1, v) is None:
            q = rnd.random()
            if q < 0.12:
                g.set(u, top(u, v) + 1, v, S('pink_petals', facing='north', flower_amount=rnd.randint(1, 4)))
            elif q < 0.2:
                g.set(u, top(u, v) + 1, v, S('short_grass'))
            elif q < 0.23:
                g.set(u, top(u, v) + 1, v, S(rnd.choice(['azure_bluet', 'lily_of_the_valley', 'white_tulip'])))
    world.update(g.v)
    return g, kinds, world


def walkable_check(world, placed):
    def solid(s):
        if s is None or s == AIR:
            return False
        b = s.split('[')[0].split(':')[-1]
        if any(k in b for k in ('carpet', 'flower', 'tulip', 'poppy', 'daisy', 'orchid', 'allium', 'bluet', 'cornflower', 'lily_of', 'dandelion',
                                'short_grass', 'fern', 'pressure_plate', 'rail', 'torch', 'vine', 'petals', 'wheat', 'carrots', 'potatoes', 'beetroots')):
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
                if n in seen or abs(n[0]) > R_TOWN or abs(n[2]) > R_TOWN or n[1] < 0 or n[1] > 40:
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
    if not any((u, 1, 60) in seen for u in range(-2, 3)):
        bad.append('南の入口へ下りられない')
    if not any((u, 3 * STEP + 1, -33) in seen for u in range(-2, 3)):
        bad.append('境内へ上がれない')
    return bad, seen


def plan_image(placed, kinds, out):
    from PIL import Image, ImageDraw
    s = 5
    n = 2 * R_TOWN + 1
    im = Image.new('RGB', (n * s, n * s), (80, 110, 70))
    d = ImageDraw.Draw(im)
    for (u, v), k in kinds.items():
        lv = level(u, v)
        base = [(100, 150, 80), (115, 165, 90), (130, 180, 100), (170, 170, 150)][lv]
        c = {'stair': (150, 150, 150), 'approach': (200, 195, 180), 'wall': (90, 90, 90), 'plaza': (220, 210, 170), 'street': (180, 155, 110)}.get(k, base)
        d.rectangle([(u + R_TOWN) * s, (v + R_TOWN) * s, (u + R_TOWN + 1) * s - 1, (v + R_TOWN + 1) * s - 1], fill=c)
    for p in placed:
        u0, v0, u1, v1 = p.box
        c = (210, 120, 60) if p.kind == 'facility' else (190, 160, 120)
        d.rectangle([(u0 + R_TOWN) * s, (v0 + R_TOWN) * s, (u1 + R_TOWN + 1) * s - 1, (v1 + R_TOWN + 1) * s - 1], fill=c, outline=(40, 30, 20))
        d.text(((u0 + R_TOWN) * s + 2, (v0 + R_TOWN) * s + 2), p.id, fill=(0, 0, 0))
    u0, v0, u1, v1 = PAGODA[:4]
    d.rectangle([(u0 + R_TOWN) * s, (v0 + R_TOWN) * s, (u1 + R_TOWN + 1) * s - 1, (v1 + R_TOWN + 1) * s - 1], fill=(170, 40, 40))
    im.save(out)


def main():
    fast = '--fast' in sys.argv
    placed = layout()
    for p in placed:
        I.dress_rooms(p.plan)   # 施設の内装(依頼者の指示 2026-12-08「他の地域にも作ろう」)
        L.light_rooms(p.plan)
    deco, kinds, world = build_ground(placed)
    stamps = []
    for p in placed:
        st = p.stamp()
        world.update(st.v)
        stamps.append(st)
    bad, seen = walkable_check(world, placed)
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
        e = {'id': p.id, 'stamp': NAME + '_' + p.id, 'kind': p.kind, 'box': list(p.box), 'top': topy, 'base': p.y,
             'facing': T.rotate_dir('north', p.rot), 'doors': doors, 'spots': spots, 'rooms': rooms, 'sale': False,
             'wall_top': getattr(p.plan, 'wall_top', 0) + p.y}
        if p.style:
            e['style'] = p.style
        meta['buildings'].append(e)
    with open(os.path.join(OUT, NAME + '.json'), 'w', encoding='utf-8') as f:
        json.dump(meta, f, ensure_ascii=False, indent=1)
    plan_image(placed, kinds, os.path.join(PREVIEW, NAME + '2_plan.png'))
    if not fast:
        R.render(world, os.path.join(PREVIEW, NAME + '2_iso_se.png'), yaw=0, scale=4)
        R.render({k: v for k, v in world.items() if abs(k[0]) <= 24 and -2 <= k[2] <= 30}, os.path.join(PREVIEW, NAME + '2_square.png'), yaw=0, scale=8)
    houses = [p for p in placed if p.kind == 'house']
    print(len(placed), 'buildings', len(houses), 'houses', len(bad), 'problems', {s: sum(1 for p in houses if p.style == s) for s in ('machiya', 'heiya', 'kura')})


if __name__ == '__main__':
    main()
