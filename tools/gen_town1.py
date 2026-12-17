#!/usr/bin/env python3
"""最初の町の作り直し(依頼者の指示 2026-11-18「ファンタジーライフを参考に、区画整理と一つ一つの建物を人が作った物と遜色なく」)。

城壁の内側(半径 70 未満)を全部ここで組む。城壁・門・塔・城壁の外(畑と風車)は今のまま Java(world/TownLayout)。
書く物:
  src/main/resources/mmmo_stamps/town1_<建物>.stamp  建物ごとの型(町の中心が原点、向きは回し済み。Java は回さずに置く)
  src/main/resources/mmmo_stamps/town1_ground.stamp  地面(道・広場・庭)と外の飾り(街灯・木・井戸・屋台・花壇)
  src/main/resources/mmmo_stamps/town1.json          建物の一覧(名前・範囲・屋根の高さ・戸口・人の立つ所・部屋)
  tools/preview/town1_*.png                          確かめの絵(町全体・区割り・建物ごと)
座標: u = 東、v = 南(町の中心から)、y = 地面からの高さ(0 = 地面)。

区割り(キャッスルタウン: 中央広場の四辺に施設、西 = 町の台所、東 = 職人街、北 = 城の代わりにギルドの時計塔):
  大通り(門から広場、幅 7)・環の通り(角の丸い四角、幅 5)・路地(幅 2〜4)・城壁沿いの道(幅 3〜4)。
  広場の北 = ギルド(時計塔の下を北の大通りが抜ける)、東 = 宿と銀行、西 = 雑貨屋と武器屋、南 = 防具屋と鑑定士。
  北西 = 取引所と屋台の通り、北東 = 教会と墓地、南東 = 鍛冶屋、南西 = 不動産屋。環の外 = 住まいと売り家、南 = 貸し馬屋。
使い方: python3 tools/gen_town1.py [--fast](--fast = 町全体の絵を描かない)
"""
import json
import math
import os
import random
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mcrender as R
import town1_facilities as F
import town1_lib as L
from voxel_lib import AIR, OUT, Stamp, S, axis, slab, stairs

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
PREVIEW = os.path.join(ROOT, 'tools/preview')
WALL_IN = 70
LANE_R0, LANE_R1 = 62.5, 66.2       # 城壁沿いの道(四隅の丸い塔の内側を通る)
BUILD_R = 62                        # 建物はこの半径まで
MAIN = 3                            # 大通りの半幅
PLAZA_U, PLAZA_V = 22, 17
RING0, RING1, RING_STRAIGHT = 42, 46, 30
FOUNTAIN = (0, -3)
SPAWN = (0, 6)
TRAVEL = (6, 5)
SEED = 1811


def ring_d(u, v):
    """角の丸い四角の距離(直線は RING_STRAIGHT まで)。"""
    du, dv = max(abs(u) - RING_STRAIGHT, 0), max(abs(v) - RING_STRAIGHT, 0)
    if du and dv:
        return RING_STRAIGHT + math.hypot(du, dv)
    return max(abs(u), abs(v))


def r_of(u, v):
    return math.hypot(u, v)


# ---- 置く物の一覧

class Placed:
    def __init__(self, bid, plan, u0, v0, facing, kind='facility', sale=False):
        self.id, self.plan, self.facing, self.kind, self.sale = bid, plan, facing, kind, sale
        W, D = plan.W, plan.D
        rot = {'north': 0, 'east': 1, 'south': 2, 'west': 3}[facing]
        self.rot = rot
        if rot == 0:
            self.ox, self.oz = u0, v0
            self.box = (u0, v0, u0 + W - 1, v0 + D - 1)
        elif rot == 1:
            self.box = (u0, v0, u0 + D - 1, v0 + W - 1)
            self.ox, self.oz = self.box[2], v0
        elif rot == 2:
            self.box = (u0, v0, u0 + W - 1, v0 + D - 1)
            self.ox, self.oz = self.box[2], self.box[3]
        else:
            self.box = (u0, v0, u0 + D - 1, v0 + W - 1)
            self.ox, self.oz = u0, self.box[3]

    def world(self, x, z):
        rx, rz = x, z
        for _ in range(self.rot):
            rx, rz = -rz, rx
        return self.ox + rx, self.oz + rz

    def stamp(self):
        st = Stamp('town1_' + self.id)
        st.paste(self.plan.st, self.ox, 0, self.oz, self.rot)
        return st


def yaw_rot(yaw, rot):
    y = (yaw + 90 * rot) % 360
    return y - 360 if y > 180 else y


# ---- 家の作りの見本(住まい)

HOUSE_STYLES = [
    dict(W=9, D=9, floors=2, base='stone', upper='timber', roof='orange', jetty=True, timber='spruce', plaster='smooth_sandstone'),
    dict(W=10, D=9, floors=2, base='stone', upper='timber', roof='red', jetty=False, timber='dark_oak', plaster='white_terracotta', porch=True),
    dict(W=9, D=10, floors=2, base='brick', upper='timber', roof='rose', jetty=True, timber='spruce', plaster='white_terracotta', ridge='z'),
    dict(W=11, D=9, floors=2, base='stone', upper='timber', roof='blue', jetty=True, timber='dark_oak', plaster='smooth_sandstone'),
    dict(W=8, D=9, floors=2, base='plank', upper='timber', roof='orange', jetty=False, timber='oak', plaster='white_terracotta', ridge='z', porch=True),
    dict(W=10, D=10, floors=3, base='stone', upper='timber', roof='slate', jetty=True, timber='dark_oak', plaster='smooth_sandstone'),
    dict(W=9, D=8, floors=1, base='stone', upper='timber', roof='brown', jetty=False, timber='spruce', plaster='white_terracotta', porch=True),
    dict(W=10, D=9, floors=2, base='brick', upper='brick', roof='tan', jetty=False, timber='spruce', plaster='white_terracotta', porch=True),
]


def make_house(bid, style, seed):
    kw = dict(HOUSE_STYLES[style % len(HOUSE_STYLES)])
    kw['seed'] = seed
    kw.setdefault('chimney', 'right' if seed % 2 else 'left')
    p, sp = L.house('town1_' + bid, **kw)
    return p


def sale_house(bid, kind):
    """売り家(地区ごとに凝った家。印 = 戸の脇の緑の札)。"""
    if kind == 'manor':
        p, sp = L.house('town1_' + bid, W=10, D=10, floors=3, base='stone', upper='timber', roof='blue', jetty=True, timber='dark_oak',
                        plaster='smooth_sandstone', chimney='left', seed=21)
    elif kind == 'merchant':
        p, sp = L.house('town1_' + bid, W=9, D=11, floors=3, base='stone', upper='timber', roof='orange', jetty=True, timber='spruce',
                        plaster='white_terracotta', chimney='right', ridge='z', seed=22)
    elif kind == 'villa':
        p, sp = L.house('town1_' + bid, W=15, D=10, floors=2, base='stone', upper='plank', roof='teal', jetty=False, timber='birch',
                        plaster='calcite', stone='calcite', stone2='polished_diorite', chimney='right', seed=23, porch=True)
    elif kind == 'brick':
        p, sp = L.house('town1_' + bid, W=11, D=11, floors=2, base='brick', upper='brick', roof='red', jetty=False, timber='spruce',
                        chimney='left', ridge='z', seed=24, porch=True)
    else:   # rectory
        p, sp = L.house('town1_' + bid, W=10, D=9, floors=2, base='stone', upper='timber', roof='slate', jetty=False, timber='spruce',
                        plaster='smooth_sandstone', chimney='right', seed=25, porch=True)
    dx = p.doors[0][0]
    p.st.set(dx + 2, 1, -1, S('spruce_fence', east=False, west=False, north=False, south=False, waterlogged=False))
    p.st.set(dx + 2, 2, -1, S('lime_wool'))
    p.sale = True
    return p


# ---- 区割り

def layout():
    out = []
    a = out.append
    # 広場の四辺
    a(Placed('guild', F.guild()[0], -16, -39, 'south'))
    a(Placed('inn', F.inn()[0], 24, -18, 'west'))
    a(Placed('bank', F.bank()[0], 27, 4, 'west'))
    a(Placed('general', F.shop('town1_general', 'mira', 14, 12, 'orange', ('green', 'white'), 'general', plaster='smooth_sandstone',
                               symbol=S('barrel', facing='up', open=False), seed=1)[0], -35, -17, 'east'))
    a(Placed('weapon', F.shop('town1_weapon', 'harlan', 12, 11, 'slate', ('red', 'black'), 'weapon', timber='dark_oak',
                              symbol=S('anvil', facing='north'), seed=2)[0], -34, 5, 'east'))
    a(Placed('armor', F.shop('town1_armor', 'greta', 12, 11, 'blue', ('blue', 'white'), 'armor', base='brick', timber='spruce',
                             plaster='white_terracotta', symbol=S('iron_block'), seed=3)[0], -17, 21, 'north'))
    a(Placed('appraiser', F.appraiser()[0], 6, 21, 'north'))
    a(Placed('smith', F.smith()[0], 21, 21, 'north'))
    a(Placed('estate', F.estate()[0], -32, 21, 'north'))
    a(Placed('market', F.market()[0], -37, -37, 'south'))
    a(Placed('church', F.church()[0], 19, -41, 'south'))
    a(Placed('cemetery', F.cemetery(9, 13), 33, -37, 'west'))
    a(Placed('stable', F.stable()[0], 6, 47, 'north'))
    # 売り家
    a(Placed('house_manor', sale_house('house_manor', 'manor'), -21, -56, 'south', 'house', True))
    a(Placed('house_merchant', sale_house('house_merchant', 'merchant'), -57, 4, 'east', 'house', True))
    a(Placed('house_villa', sale_house('house_villa', 'villa'), 47, 8, 'west', 'house', True))
    a(Placed('house_brick', sale_house('house_brick', 'brick'), -14, 47, 'north', 'house', True))
    a(Placed('house_rectory', sale_house('house_rectory', 'rectory'), 17, -55, 'south', 'house', True))
    return out


def house_lots(placed):
    """住まいの区画: 環の通りの外側(城壁沿いの道まで)と、内側の空き。前は環の通りへ向ける。"""
    lots = []
    taken = [p.box for p in placed]

    def free(box, pad=1):
        u0, v0, u1, v1 = box
        for (a0, b0, a1, b1) in taken:
            if u0 - pad <= a1 and u1 + pad >= a0 and v0 - pad <= b1 and v1 + pad >= b0:
                return False
        for u in (u0, u1):
            for v in (v0, v1):
                if r_of(u, v) > BUILD_R:
                    return False
        for u in range(u0, u1 + 1):
            for v in range(v0, v1 + 1):
                if abs(u) <= MAIN + 1 or abs(v) <= MAIN + 1:
                    return False
                d = ring_d(u, v)
                if RING0 - 1 <= d <= RING1 + 1:
                    return False
                if abs(u) <= PLAZA_U + 1 and abs(v) <= PLAZA_V + 1:
                    return False
        return True

    k = 0

    def add(box, fc, style, W, D):
        nonlocal k
        if not free(box, 1):
            return False
        bid = f'row_{k:02d}'
        kw = dict(HOUSE_STYLES[style % len(HOUSE_STYLES)])
        kw.update(W=W, D=D, seed=SEED + k)
        if D < 9 and kw.get('floors', 2) > 2:
            kw['floors'] = 2
        kw.setdefault('chimney', 'right' if k % 2 else 'left')
        p, sp = L.house('town1_' + bid, **kw)
        pl = Placed(bid, p, box[0], box[1], fc, 'house')
        if pl.box != box:
            return False
        lots.append(pl)
        taken.append(box)
        k += 1
        return True

    # 環の外: 4 辺に沿って(前 = 環の通りの側)。奥行きは城壁沿いの道まで、間口 7〜10
    front = RING1 + 2
    for side in ('north', 'east', 'south', 'west'):
        for sign in (1, -1):
            s = MAIN + 3
            while s < 40:
                done = False
                for W in (10, 9, 8, 7):
                    far = s + W - 1
                    depth = int(math.sqrt(max(0, BUILD_R ** 2 - far ** 2))) - front + 1
                    D = min(10, depth)
                    if D < 7:
                        continue
                    c0 = s if sign > 0 else -s - W + 1
                    if side == 'north':
                        box, fc = (c0, -front - D + 1, c0 + W - 1, -front), 'south'
                    elif side == 'south':
                        box, fc = (c0, front, c0 + W - 1, front + D - 1), 'north'
                    elif side == 'east':
                        box, fc = (front, c0, front + D - 1, c0 + W - 1), 'west'
                    else:
                        box, fc = (-front - D + 1, c0, -front, c0 + W - 1), 'east'
                    if add(box, fc, k * 3 + (side in ('east', 'west')), W, D):
                        s += W + 2
                        done = True
                        break
                if not done:
                    s += 2
    # 環の内の空き(店と施設の裏)。前は環の通りか、近い通りの側
    for (box, fc) in (((-38, 33, -30, 40), 'south'), ((-27, 33, -19, 40), 'south'), ((-16, 34, -8, 40), 'south'),
                      ((8, 35, 16, 41), 'south'), ((19, 34, 27, 41), 'south'),
                      ((-41, 6, -36, 14), 'east'), ((-41, -15, -36, -7), 'east'),
                      ((40, 6, 41, 12), 'west')):
        u0, v0, u1, v1 = box
        W = (u1 - u0 + 1) if fc in ('north', 'south') else (v1 - v0 + 1)
        D = (v1 - v0 + 1) if fc in ('north', 'south') else (u1 - u0 + 1)
        if W >= 7 and D >= 6:
            add(box, fc, k * 5 + 1, W, D)
    return lots


# ---- 地面

def ground_kind(u, v):
    """地面の種類(建物の下は後で建物が上書き)。"""
    r = r_of(u, v)
    if r >= WALL_IN - 0.5:
        return None
    if abs(u) <= PLAZA_U and abs(v) <= PLAZA_V:
        return 'plaza'
    if abs(u) <= MAIN or abs(v) <= MAIN:
        return 'main'
    d = ring_d(u, v)
    if RING0 <= d <= RING1:
        return 'ring'
    if LANE_R0 <= r <= LANE_R1:
        return 'lane'
    return 'yard'


def pave(kind, u, v, rnd):
    if kind == 'plaza':
        d = math.hypot(u - FOUNTAIN[0], v - FOUNTAIN[1])
        if d < 8.5 and int(d) % 3 == 0:
            return 'polished_andesite'
        if abs(u) == PLAZA_U or abs(v) == PLAZA_V:
            return 'polished_andesite'
        if (u + v) % 7 == 0 or (u - v) % 7 == 0:
            return 'stone_bricks'
        return rnd.choice(['stone_bricks', 'stone_bricks', 'andesite', 'cracked_stone_bricks', 'stone_bricks'])
    if kind == 'main':
        edge = (abs(u) == MAIN and abs(v) > PLAZA_V) or (abs(v) == MAIN and abs(u) > PLAZA_U)
        if edge:
            return 'polished_andesite'
        return rnd.choice(['stone_bricks', 'stone_bricks', 'cobblestone', 'andesite', 'cracked_stone_bricks'])
    if kind == 'ring':
        return rnd.choice(['cobblestone', 'cobblestone', 'andesite', 'stone', 'mossy_cobblestone', 'gravel'])
    if kind == 'lane':
        return rnd.choice(['dirt_path', 'dirt_path', 'coarse_dirt', 'gravel'])
    if kind == 'alley':
        return rnd.choice(['dirt_path', 'dirt_path', 'gravel', 'coarse_dirt'])
    return 'grass_block'


def build_ground(placed):
    g = Stamp('town1_ground')
    rnd = random.Random(SEED)
    kinds = {}
    for u in range(-WALL_IN, WALL_IN + 1):
        for v in range(-WALL_IN, WALL_IN + 1):
            k = ground_kind(u, v)
            if k:
                kinds[(u, v)] = k
    # 路地: 建物の戸口から一番近い通りへ(幅 2)
    occ = set()
    for p in placed:
        u0, v0, u1, v1 = p.box
        for u in range(u0 - 1, u1 + 2):
            for v in range(v0 - 1, v1 + 2):
                occ.add((u, v))
    for p in placed:
        for (x, z, fc) in p.plan.doors:
            du, dv = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[rotate_dir(fc, p.rot)]
            u, v = p.world(x, z)
            u, v = u + du, v + dv
            for step in range(30):
                k = kinds.get((u, v))
                if k in ('plaza', 'main', 'ring', 'lane'):
                    break
                if k == 'yard':
                    kinds[(u, v)] = 'alley'
                    side = (u + dv, v + du)
                    if kinds.get(side) == 'yard':
                        kinds[side] = 'alley'
                u, v = u + du, v + dv
    for (u, v), k in kinds.items():
        m = pave(k, u, v, rnd)
        if m:
            g.set(u, 0, v, S(m) if m != 'grass_block' else S('grass_block', snowy=False))
    decorate(g, kinds, placed, rnd)
    return g, kinds


def rotate_dir(fc, rot):
    order = ['north', 'east', 'south', 'west']
    return order[(order.index(fc) + rot) % 4]


def blocked(placed):
    """建物の範囲(外の飾りの 1 マスを含む)。"""
    out = set()
    for p in placed:
        for (x, y, z) in p.plan.st.v:
            if y >= 0:
                out.add(p.world(x, z))
    return out


def decorate(g, kinds, placed, rnd):
    """飾り: 噴水・街灯・腰掛け・木・花壇・井戸・屋台。"""
    busy = blocked(placed)
    fu, fv = FOUNTAIN
    # 噴水(2 段の水盤、真ん中の柱から水)
    for u in range(fu - 6, fu + 7):
        for v in range(fv - 6, fv + 7):
            d = math.hypot(u - fu, v - fv)
            if d <= 5.5:
                if d > 4.6:
                    g.set(u, 1, v, S('stone_bricks'))
                    g.set(u, 2, v, slab('smooth_stone_slab'))
                else:
                    g.set(u, 0, v, S('stone_bricks'))
                    g.set(u, 1, v, S('water', level=0))
    for u in range(fu - 1, fu + 2):
        for v in range(fv - 1, fv + 2):
            g.set(u, 1, v, S('chiseled_stone_bricks'))
            g.set(u, 2, v, S('stone_bricks') if (u, v) != (fu, fv) else S('chiseled_stone_bricks'))
            if (u, v) != (fu, fv):
                g.set(u, 3, v, S('water', level=0))
    g.set(fu, 3, fv, S('stone_bricks'))
    g.set(fu, 4, fv, S('stone_bricks'))
    g.set(fu, 5, fv, S('water', level=0))
    for (du, dv) in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
        g.set(fu + du, 3, fv + dv, S('water', level=0))
    # 広場の四隅の木と花壇・腰掛け
    for (cu, cv) in ((-17, -12), (17, -12), (-17, 12), (17, 12)):
        tree(g, cu, cv, 'oak' if cu < 0 else 'birch', rnd, planter=True)
        for (du, dv, fc) in ((0, -3, 'north'), (0, 3, 'south'), (-3, 0, 'west'), (3, 0, 'east')):
            g.set(cu + du, 1, cv + dv, L.bench('spruce', L.OPP[fc], 'single', 'none'))
    # 広場の花壇(噴水の東西)
    for cu in (-10, 10):
        for u in range(cu - 2, cu + 3):
            for v in range(fv - 1, fv + 2):
                edge = abs(u - cu) == 2 or abs(v - fv) == 1
                g.set(u, 1, v, S('stone_brick_slab', type='bottom', waterlogged=False) if edge else S('grass_block', snowy=False))
                if not edge:
                    g.set(u, 2, v, S(rnd.choice(L.FLOWERS)))
    # 街灯: 大通りの縁と環の通りの縁(10 ごと)、広場の縁
    def lamp(u, v):
        if (u, v) in busy or g.get(u, 1, v) is not None:
            return
        g.set(u, 1, v, S('stone_brick_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
        g.set(u, 2, v, S('spruce_fence', east=False, west=False, north=False, south=False, waterlogged=False))
        g.set(u, 3, v, S('spruce_fence', east=False, west=False, north=False, south=False, waterlogged=False))
        g.set(u, 4, v, L.lantern(False))
    for t in range(PLAZA_V + 4, 68, 9):
        for s in (-1, 1):
            for side in (-MAIN - 1, MAIN + 1):
                lamp(side, s * t)
    for t in range(PLAZA_U + 4, 68, 9):
        for s in (-1, 1):
            for side in (-MAIN - 1, MAIN + 1):
                lamp(s * t, side)
    for u in range(-PLAZA_U, PLAZA_U + 1, 11):
        for v in (-PLAZA_V, PLAZA_V):
            if abs(u) > MAIN:
                lamp(u, v)
    for a in range(0, 360, 8):
        rr = (RING1 + 1) / max(abs(math.cos(math.radians(a))), abs(math.sin(math.radians(a))), 0.72)
        u, v = round(rr * math.cos(math.radians(a))), round(rr * math.sin(math.radians(a)))
        if kinds.get((u, v)) in ('yard', 'grass'):
            lamp(u, v)
    # 城壁の内の小道の内側の縁(依頼者の報告 2026-11-18「照明もない」)
    for a in range(4, 364, 8):
        for rr in (LANE_R0 - 1, LANE_R0 - 2):
            u, v = round(rr * math.cos(math.radians(a))), round(rr * math.sin(math.radians(a)))
            if kinds.get((u, v)) in ('yard', 'grass'):
                lamp(u, v)
                break
    # 庭: 家の裏に畑・井戸・木(空いている草地に)
    for p in placed:
        if p.kind != 'house':
            continue
        u0, v0, u1, v1 = p.box
        back = {'north': (0, 1), 'south': (0, -1), 'east': (-1, 0), 'west': (1, 0)}[p.facing]
        cu, cv = (u0 + u1) // 2 + back[0] * ((u1 - u0) // 2 + 4), (v0 + v1) // 2 + back[1] * ((v1 - v0) // 2 + 4)
        if all(kinds.get((cu + du, cv + dv)) == 'yard' and (cu + du, cv + dv) not in busy for du in range(-2, 3) for dv in range(-2, 3)):
            if rnd.random() < 0.55:
                garden(g, cu, cv, rnd)
            else:
                tree(g, cu, cv, rnd.choice(['oak', 'birch', 'oak']), rnd)
            for du in range(-2, 3):
                for dv in range(-2, 3):
                    busy.add((cu + du, cv + dv))
    # 井戸(住まいの地区に 3 つ)
    for (cu, cv) in ((-50, -30), (50, 30), (-30, 52)):
        if all(kinds.get((cu + du, cv + dv)) in ('yard', 'lane') and (cu + du, cv + dv) not in busy for du in range(-2, 3) for dv in range(-2, 3)):
            well(g, cu, cv)
            for du in range(-2, 3):
                for dv in range(-2, 3):
                    busy.add((cu + du, cv + dv))
    # 屋台の通り(取引所の前、北の通り)
    stalls = [('melon', ('red', 'white')), ('pumpkin', ('orange', 'white')), ('hay_block', ('yellow', 'white')), ('dried_kelp_block', ('blue', 'white'))]
    for i, (good, cols) in enumerate(stalls):
        u = -38 + i * 5
        v = -21
        st = F.stall(f'stall_{i}', S(good) if good != 'hay_block' else S('hay_block', axis='y'), cols)
        if all((u + x, v + z) not in busy for x in range(4) for z in range(-1, 3)):
            g.paste(st.st, u, 0, v, 0)
            for x in range(4):
                for z in range(-1, 3):
                    busy.add((u + x, v + z))
    # 空いている草地に木と茂みを散らす(通りから 2 離す)
    for (u, v), k in kinds.items():
        if k != 'yard' or (u, v) in busy:
            continue
        if rnd.random() < 0.012 and all(kinds.get((u + du, v + dv)) == 'yard' and (u + du, v + dv) not in busy for du in range(-2, 3) for dv in range(-2, 3)):
            tree(g, u, v, rnd.choice(['oak', 'birch', 'oak', 'spruce']), rnd)
            for du in range(-2, 3):
                for dv in range(-2, 3):
                    busy.add((u + du, v + dv))
        elif rnd.random() < 0.06 and g.get(u, 1, v) is None:
            g.set(u, 1, v, S(rnd.choice(['short_grass', 'short_grass', 'fern'] + L.FLOWERS)))


def tree(g, u, v, kind, rnd, planter=False):
    h = rnd.randint(4, 5)
    if planter:
        for du in (-1, 0, 1):
            for dv in (-1, 0, 1):
                if (du, dv) != (0, 0):
                    g.set(u + du, 1, v + dv, S('stone_brick_slab', type='bottom', waterlogged=False))
        g.set(u, 0, v, S('grass_block', snowy=False))
    for y in range(1, h + 1):
        g.set(u, y, v, axis(kind + '_log', 'y'))
    for du in range(-2, 3):
        for dv in range(-2, 3):
            for y in (h - 1, h):
                if abs(du) + abs(dv) <= 3 and not (abs(du) == 2 and abs(dv) == 2) and (du, dv) != (0, 0):
                    g.set(u + du, y, v + dv, L.leaves(kind))
            if abs(du) <= 1 and abs(dv) <= 1:
                g.set(u + du, h + 1, v + dv, L.leaves(kind))
    g.set(u, h + 2, v, L.leaves(kind))


def garden(g, u, v, rnd):
    crops = rnd.choice([('carrots', 7), ('potatoes', 7), ('beetroots', 3), ('wheat', 7)])
    for du in range(-2, 3):
        for dv in range(-2, 3):
            edge = abs(du) == 2 or abs(dv) == 2
            if edge:
                conn = dict(east=du < 2 and abs(dv) == 2, west=du > -2 and abs(dv) == 2, north=dv > -2 and abs(du) == 2, south=dv < 2 and abs(du) == 2)
                if (du, dv) == (0, 2) or (du, dv) == (0, -2):
                    g.set(u + du, 1, v + dv, S('spruce_fence_gate', facing='north', in_wall=False, open=False, powered=False))
                else:
                    g.set(u + du, 1, v + dv, L.fence('spruce_fence', **conn))
            elif du == 0 and dv == 0:
                g.set(u, 0, v, S('water'))
            else:
                g.set(u + du, 0, v + dv, S('farmland', moisture=7))
                g.set(u + du, 1, v + dv, S(crops[0], age=crops[1]))


def well(g, u, v):
    for du in range(-1, 2):
        for dv in range(-1, 2):
            if (du, dv) == (0, 0):
                g.set(u, 0, v, S('water'))
                g.set(u, -1, v, S('water'))
                g.set(u, 1, v, AIR)
            else:
                g.set(u + du, 1, v + dv, S('cobblestone'))
    for (du, dv) in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
        g.set(u + du, 2, v + dv, L.fence('spruce_fence'))
        g.set(u + du, 3, v + dv, L.fence('spruce_fence'))
    for du in range(-1, 2):
        for dv in range(-1, 2):
            g.set(u + du, 4, v + dv, stairs('spruce_stairs', 'south' if dv > 0 else 'north') if dv != 0 else slab('spruce_slab', 'bottom'))
    g.set(u, 3, v, S('chain', axis='y', waterlogged=False))


# ---- 検査と書き出し

def walkable_check(world, placed, kinds):
    """広場から全部の建物の戸口と人の立つ所へ歩いて行けるか(段差 1 まで)。行けない所の一覧を返す。"""
    def solid(s):
        if s is None or s == AIR:
            return False
        b = s.split('[')[0].split(':')[-1]
        if any(k in b for k in ('carpet', 'flower', 'tulip', 'poppy', 'daisy', 'orchid', 'allium', 'bluet', 'cornflower', 'lily_of', 'dandelion',
                                'short_grass', 'fern', 'pressure_plate', 'rail', 'torch', 'vine', 'shavings')):
            return False
        if b.endswith('_door'):
            return False
        return True

    def stand(u, y, v):
        below = world.v.get((u, y - 1, v))
        return solid(below) and not solid(world.v.get((u, y, v))) and not solid(world.v.get((u, y + 1, v)))

    start = (SPAWN[0], 1, SPAWN[1])
    seen = {start}
    stack = [start]
    while stack:
        u, y, v = stack.pop()
        for du, dv in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                n = (u + du, y + dy, v + dv)
                if n in seen or abs(n[0]) > 72 or abs(n[2]) > 72 or n[1] < -6 or n[1] > 20:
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
    return bad, seen


def main():
    fast = '--fast' in sys.argv
    placed = layout()
    placed += house_lots(placed)
    # 重なりの検査
    for i, a in enumerate(placed):
        for b in placed[i + 1:]:
            (a0, b0, a1, b1), (c0, d0, c1, d1) = a.box, b.box
            if a0 <= c1 and a1 >= c0 and b0 <= d1 and b1 >= d0:
                raise SystemExit(f'重なり: {a.id} {a.box} と {b.id} {b.box}')
    for p in placed:
        L.light_rooms(p.plan)
    ground, kinds = build_ground(placed)
    world = Stamp('town1_world')
    world.v.update(ground.v)
    stamps = []
    for p in placed:
        st = p.stamp()
        world.v.update(st.v)
        stamps.append(st)
    bad, seen = walkable_check(world, placed, kinds)
    for b in bad:
        print('!!', b)
    # 書き出し
    meta = {'version': 1, 'ground': 'town1_ground', 'buildings': []}
    os.makedirs(OUT, exist_ok=True)
    for f in os.listdir(OUT):
        if f.startswith('town1_') and f.endswith('.stamp'):
            os.remove(os.path.join(OUT, f))
    ground.export((0, 0, 0))
    for p, st in zip(placed, stamps):
        st.export((0, 0, 0))
        top = max((y for (x, y, z) in p.plan.st.v), default=0)
        spots = {}
        for name, (x, y, z, yaw) in p.plan.spots.items():
            u, v = p.world(x, z)
            spots[name] = [u, y, v, yaw_rot(yaw, p.rot)]
        doors = []
        for (x, z, fc) in p.plan.doors:
            u, v = p.world(x, z)
            du, dv = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[rotate_dir(fc, p.rot)]
            doors.append([u, v, u + du, v + dv])
        rooms = []
        for (role, x0, z0, x1, z1, y) in p.plan.rooms:
            a, b = p.world(x0, z0), p.world(x1, z1)
            rooms.append([role, min(a[0], b[0]), min(a[1], b[1]), max(a[0], b[0]), max(a[1], b[1]), y])
        e = {'id': p.id, 'stamp': 'town1_' + p.id, 'kind': p.kind, 'box': list(p.box), 'top': top, 'facing': rotate_dir('north', p.rot),
             'doors': doors, 'spots': spots, 'rooms': rooms, 'sale': p.sale}
        if hasattr(p.plan, 'card'):
            u, v = p.world(*p.plan.card)
            e['card'] = [u, v]
            e['card_facing'] = rotate_dir('south', p.rot)
        e['wall_top'] = getattr(p.plan, 'wall_top', top)
        if hasattr(p.plan, 'vault_y'):
            e['vault_y'] = p.plan.vault_y
        meta['buildings'].append(e)
    with open(os.path.join(OUT, 'town1.json'), 'w', encoding='utf-8') as f:
        json.dump(meta, f, ensure_ascii=False, indent=1)
    plan_image(placed, kinds, os.path.join(PREVIEW, 'town1_plan.png'))
    if not fast:
        R.render(world.v, os.path.join(PREVIEW, 'town1_iso_se.png'), yaw=0, scale=5)
        R.render({k: v for k, v in world.v.items() if abs(k[0]) <= 28 and abs(k[2]) <= 24}, os.path.join(PREVIEW, 'town1_square.png'), yaw=0, scale=10)
    print(len(placed), 'buildings', sum(1 for p in placed if p.kind == 'house'), 'houses', len(bad), 'problems')
    return placed, world


def plan_image(placed, kinds, out):
    from PIL import Image, ImageDraw
    s = 6
    im = Image.new('RGB', (141 * s, 141 * s), (80, 140, 70))
    d = ImageDraw.Draw(im)
    col = {'plaza': (200, 200, 190), 'main': (170, 170, 165), 'ring': (150, 145, 140), 'lane': (160, 130, 90), 'alley': (175, 150, 105), 'yard': (95, 150, 80)}
    for (u, v), k in kinds.items():
        d.rectangle([(u + 70) * s, (v + 70) * s, (u + 71) * s - 1, (v + 71) * s - 1], fill=col.get(k, (0, 0, 0)))
    for p in placed:
        u0, v0, u1, v1 = p.box
        c = (210, 120, 60) if p.kind == 'facility' else ((120, 200, 120) if p.sale else (190, 160, 120))
        d.rectangle([(u0 + 70) * s, (v0 + 70) * s, (u1 + 71) * s - 1, (v1 + 71) * s - 1], fill=c, outline=(40, 30, 20))
        d.text(((u0 + 70) * s + 3, (v0 + 70) * s + 3), p.id.replace('house_', 'h_'), fill=(0, 0, 0))
    d.ellipse([0, 0, 141 * s - 1, 141 * s - 1], outline=(60, 60, 60), width=3)
    im.save(out)


if __name__ == '__main__':
    main()
