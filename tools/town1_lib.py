#!/usr/bin/env python3
"""最初の町(作り直し 2026-11-18。参考: ファンタジーライフの城下町キャッスルタウン)の建物を組む部品。

座標(型の中): x = 右(東)、y = 上、z = 奥(南)。型は「正面が北(z = 0 の側)」で組み、町に置く時に回す(voxel_lib.Stamp.paste)。
y = 0 は地面の高さ(1 階の床)。人は y = 1 に立つ。1 つの階の高さは STORY(床から次の床まで)。

方針(実在の町とキャッスルタウンから):
  - 壁は柱と梁の枠(木組み)か石。角には必ず柱、窓は枠と鎧戸、1 階の窓の下に植木鉢。屋根は 1 張り出し、妻壁は塞ぐ。
  - 中は部屋の役目ごとに家具(Handcrafted)。戸口と階段の前は空ける(Plan.reserve)。人の立つ所は床の上で頭の上 2 つ空き。
  - 箱・看板・旗・寝台(バニラ)のような、描くのにブロックエンティティの要る物は使わない(地形の生成では作られず見えない)。
"""
import math
import random

from voxel_lib import AIR, S, Stamp, axis, slab, stairs

STORY = 4

DIRS = ['north', 'east', 'south', 'west']
OPP = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}
STEP = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}


# ---- 状態

def log(wood, ax='y'):
    return axis(wood + ('_log' if wood not in ('crimson', 'warped') else '_stem') if not wood.endswith(('_log', '_wood', '_stem')) else wood, ax)


def stripped(wood, ax='y'):
    return axis('stripped_' + wood + '_log', ax)


def planks(wood):
    return S(wood + '_planks')


def pane(color, along):
    """板ガラス(along = 'x' なら東西につながる)。"""
    b = (color + '_stained_glass_pane') if color else 'glass_pane'
    e = along == 'x'
    return S(b, east=e, west=e, north=not e, south=not e, waterlogged=False)


def fence(block, **conn):
    return S(block, east=conn.get('east', False), west=conn.get('west', False), north=conn.get('north', False),
             south=conn.get('south', False), waterlogged=False)


def wall_block(block, **conn):
    """丸石の塀など(つながり: none / low / tall)。"""
    return S(block, east=conn.get('east', 'none'), west=conn.get('west', 'none'), north=conn.get('north', 'none'),
             south=conn.get('south', 'none'), up=conn.get('up', True), waterlogged=False)


def trapdoor(wood, facing, half='bottom', open_=False):
    return S(wood + '_trapdoor', facing=facing, half=half, open=open_, powered=False, waterlogged=False)


def door(wood, facing, half, hinge='left'):
    return S(wood + '_door', facing=facing, half=half, hinge=hinge, open=False, powered=False)


def lantern(hanging=False, soul=False):
    return S('soul_lantern' if soul else 'lantern', hanging=hanging, waterlogged=False)


def leaves(kind='oak'):
    return S(kind + '_leaves', distance=1, persistent=True, waterlogged=False)


def candle(color='', n=3):
    return S((color + '_candle') if color else 'candle', candles=n, lit=True, waterlogged=False)


def hc(name, **props):
    """Handcrafted の家具。"""
    return S('handcrafted:' + name, **props)


def chair(wood, facing, color='none'):
    return hc(wood + '_chair', color=color, facing=facing, waterlogged=False)


def table(wood, color='none'):
    return hc(wood + '_table', color=color, shape='single', waterlogged=False)


def side_table(wood, facing, color='none'):
    return hc(wood + '_side_table', color=color, facing=facing, waterlogged=False)


def nightstand(wood, facing, color='none'):
    return hc(wood + '_nightstand', color=color, facing=facing, waterlogged=False)


def desk(wood, facing, color='none'):
    return hc(wood + '_desk', color=color, facing=facing, waterlogged=False)


def counter(wood, facing, top='oak_planks', t=1):
    return hc(wood + '_counter', counter=top, facing=facing, type=t)


def cupboard(wood, facing, t=1):
    return hc(wood + '_cupboard', facing=facing, type=t)


def shelf(wood, facing, shape='single', t=1):
    return hc(wood + '_shelf', facing=facing, shape=shape, type=t)


def drawer(wood, facing, shape='single', t=1):
    return hc(wood + '_drawer', facing=facing, shape=shape, type=t)


def couch(wood, facing, shape='single', color='red'):
    return hc(wood + '_couch', color=color, facing=facing, shape=shape, waterlogged=False)


def bench(wood, facing, shape='single', color='none'):
    return hc(wood + '_bench', color=color, facing=facing, shape=shape, waterlogged=False)


def dining_bench(wood, facing, shape='single'):
    return hc(wood + '_dining_bench', facing=facing, shape=shape, waterlogged=False)


def bed(wood, facing, part, color='red'):
    """Handcrafted の寝台(描くのは型。ブロックエンティティ無しで見える)。facing = 頭の向き。"""
    return hc(wood + '_fancy_bed', color=color, facing=facing, occupied=False, part=part, shape='single')


def cup(kind, facing, n=1):
    return hc(kind + '_cup', facing=facing, pieces=n, waterlogged=False)


def plate(kind, facing, n=1):
    return hc(kind + '_plate', facing=facing, pieces=n, waterlogged=False)


def crockery(kind, facing):
    return hc(kind + '_crockery_combo', facing=facing, waterlogged=False)


def books(facing, n=2, seed=1):
    return hc('stackable_book', books=n, facing=facing, seed=seed)


def pot(kind):
    return hc(kind)


def oven(facing):
    return hc('oven', facing=facing, lit=False)


def hood(facing):
    return hc('kitchen_hood', facing=facing)


def jam(facing, n=1):
    return hc('berry_jam_jar', facing=facing, jars=n)


def trophy(name, facing):
    return hc(name + '_trophy', facing=facing, waterlogged=False)


FLOWERS = ['poppy', 'dandelion', 'blue_orchid', 'allium', 'azure_bluet', 'red_tulip', 'orange_tulip', 'white_tulip', 'pink_tulip',
           'oxeye_daisy', 'cornflower', 'lily_of_the_valley']
POTTED = ['potted_' + f for f in ('red_tulip', 'orange_tulip', 'pink_tulip', 'white_tulip', 'poppy', 'dandelion', 'blue_orchid', 'allium',
                                   'azure_bluet', 'cornflower', 'oxeye_daisy', 'fern', 'azalea_bush', 'flowering_azalea_bush')]


# ---- 1 軒の型の組み立て

class Plan:
    """型 + 階ごとの床の占有(家具を置いた所・空けておく所)。"""

    def __init__(self, name, W, D):
        self.st = Stamp(name)
        self.W, self.D = W, D
        self.used = set()       # (x, y, z): 家具・壁・階段
        self.keep = set()       # (x, y, z): 空ける(戸口の前・通り道・階段の上り口)
        self.spots = {}         # 名前 → (x, y, z, yaw): 人の立つ所
        self.doors = []         # (x, z, facing): 外への戸(型の中の座標、戸のブロックの所)
        self.rooms = []         # (名前, x0, z0, x1, z1, y): 家具の数の検査用
        self.rnd = random.Random(name)

    def set(self, x, y, z, s):
        self.st.set(x, y, z, s)

    def get(self, x, y, z):
        return self.st.get(x, y, z)

    def box(self, x0, y0, z0, x1, y1, z1, s, **kw):
        self.st.box(x0, y0, z0, x1, y1, z1, s, **kw)

    def free(self, x, y, z):
        return (x, y, z) not in self.used and (x, y, z) not in self.keep and self.st.get(x, y, z) in (None, AIR)

    def put(self, x, y, z, s, force=False):
        """家具を置く(空いていて、空ける所でなければ)。置いたら True。"""
        if not force and not self.free(x, y, z):
            return False
        self.st.set(x, y, z, s)
        self.used.add((x, y, z))
        return True

    def reserve(self, x, y, z, h=2):
        for dy in range(h):
            self.keep.add((x, y + dy, z))

    def spot(self, name, x, y, z, yaw):
        """人の立つ所(床の上、頭の上 2 つ空ける)。yaw = 顔の向き(度。0 = 南)。"""
        self.spots[name] = (x, y, z, yaw)
        self.reserve(x, y, z, 2)


def yaw_of(facing):
    """顔の向き → 度(マイクラの yaw: 南 0・西 90・北 180・東 -90)。"""
    return {'south': 0.0, 'west': 90.0, 'north': 180.0, 'east': -90.0}[facing]


class Spec:
    """家の作り。値は既定(木組みと漆喰、橙の屋根)。"""

    def __init__(self, **kw):
        self.W = 9
        self.D = 9
        self.floors = 2
        self.base = 'stone'          # 1 階の壁: stone / timber / brick / plank
        self.upper = 'timber'        # 2 階から: timber / stone / brick / plank
        self.timber = 'spruce'       # 柱と梁の木
        self.plaster = 'white_terracotta'
        self.stone = 'stone_bricks'
        self.stone2 = 'cobblestone'  # 土台と角の石
        self.roof = 'orange'         # 屋根の色(ROOFS)
        self.ridge = 'x'             # 棟の向き: x = 正面に屋根の斜面、z = 正面に妻
        self.jetty = False           # 2 階が正面へ 1 張り出す
        self.door_x = None           # 正面の戸の x(None = 真ん中)
        self.door_wood = 'spruce'
        self.chimney = 'right'       # left / right / None
        self.dormer = False
        self.glass = ''              # 窓の色('' = 透明)
        self.shop = None             # 店先の日よけの色(None = 店でない)
        self.floor_wood = 'spruce'
        self.wood = 'oak'            # 家具の木
        self.rooms = None            # 階ごとの部屋の役目(None = 住まい)
        self.porch = False           # 戸の上の小さな庇
        self.seed = 0
        for k, v in kw.items():
            if not hasattr(self, k):
                raise KeyError(k)
            setattr(self, k, v)


# 屋根の材(階段, 本体, 半ブロック)
ROOFS = {
    'orange': ('smooth_red_sandstone_stairs', 'smooth_red_sandstone', 'smooth_red_sandstone_slab'),
    'red': ('brick_stairs', 'bricks', 'brick_slab'),
    'rose': ('granite_stairs', 'granite', 'granite_slab'),
    'blue': ('waxed_oxidized_cut_copper_stairs', 'waxed_oxidized_cut_copper', 'waxed_oxidized_cut_copper_slab'),
    'slate': ('deepslate_tile_stairs', 'deepslate_tiles', 'deepslate_tile_slab'),
    'brown': ('spruce_stairs', 'spruce_planks', 'spruce_slab'),
    'dark': ('dark_oak_stairs', 'dark_oak_planks', 'dark_oak_slab'),
    'tan': ('mud_brick_stairs', 'mud_bricks', 'mud_brick_slab'),
    'teal': ('dark_prismarine_stairs', 'dark_prismarine', 'dark_prismarine_slab'),
    'copper': ('waxed_cut_copper_stairs', 'waxed_cut_copper', 'waxed_cut_copper_slab'),
}


def slab_of(block):
    """ブロック → その半ブロックの名前。"""
    b = block.split(':')[-1]
    for a, c in (('bricks', 'brick'), ('tiles', 'tile'), ('planks', '')):
        if b.endswith(a):
            return b[: -len(a)] + (c + '_slab' if c else 'slab').lstrip('_') if c else b[: -len(a) - 1] + '_slab'
    return b + '_slab'


def posts_for(n, step=4):
    """壁の長さ n の柱の位置(両端と、だいたい step ごと。柱の間は 2〜3)。"""
    k = max(1, round((n - 1) / step))
    return sorted({round(i * (n - 1) / k) for i in range(k + 1)})


def build_house(sp, name):
    """木組みの家。戻り値 Plan(正面が北)。"""
    W, D, F = sp.W, sp.D, sp.floors
    p = Plan(name, W, D)
    rnd = random.Random(name + str(sp.seed))
    p.rnd = rnd
    top = F * STORY
    jet = 1 if (sp.jetty and F >= 2) else 0
    door_x = sp.door_x if sp.door_x is not None else W // 2
    px = posts_for(W)
    pz = posts_for(D)
    p.px, p.pz = px, pz
    # 土台と床
    p.box(0, 0, 0, W - 1, 0, D - 1, S(sp.stone2))
    p.box(1, 0, 1, W - 2, 0, D - 2, planks(sp.floor_wood))
    for f in range(1, F):
        p.box(0, f * STORY, -jet, W - 1, f * STORY, D - 1, planks(sp.floor_wood))
    for f in range(F):
        kind = sp.base if f == 0 else sp.upper
        y0, y1 = f * STORY + 1, (f + 1) * STORY
        zf = -jet if f >= 1 else 0
        zs = [zf] + [z for z in range(zf + 1, D - 1)] + [D - 1]
        for y in range(y0, y1 + 1):
            beam = y == y1
            for x in range(W):
                for z in (zf, D - 1):
                    p.set(x, y, z, facade(sp, kind, x in px, beam, 'x', x in (0, W - 1)))
                    p.used.add((x, y, z))
            for z in range(zf + 1, D - 1):
                for x in (0, W - 1):
                    zz = z - zf if f >= 1 else z
                    p.set(x, y, z, facade(sp, kind, (z if f == 0 else z) in pz or z == zf, beam, 'z', False))
                    p.used.add((x, y, z))
        if f >= 1 and jet:
            y = f * STORY
            for x in px:
                p.set(x, y - 1, -1, stairs(sp.timber + '_stairs', 'south', 'top'))   # 持ち送り
            for x in range(W):
                p.set(x, y, -1, log(sp.timber, 'x'))
        for y in range(y0, y1):
            p.box(1, y, zf + 1, W - 2, y, D - 2, AIR)
    p.wall_top = top
    windows(p, sp, jet, door_x, px, pz)
    entrance(p, sp, jet, door_x)
    roof(p, sp, top, jet)
    if sp.chimney:
        chimney(p, sp, top)
    for f in range(F - 1):
        stair_run(p, sp, f)
    for f in range(F):
        y = (f + 1) * STORY - 1
        for (x, z) in ((W // 4 + 1, D // 2), (W - 1 - W // 4 - 1, D // 2)):
            if p.free(x, y, z) and p.free(x, y - 1, z):
                p.set(x, y, z, lantern(True))
                p.used.add((x, y, z))
    return p


def facade(sp, kind, post, beam, along, corner):
    """外壁の 1 マス。"""
    if kind == 'timber':
        if post:
            return log(sp.timber)
        if beam:
            return log(sp.timber, along)
        return S(sp.plaster)
    if kind == 'stone':
        if corner:
            return S(sp.stone2)
        if beam:
            return log(sp.timber, along) if sp.upper == 'timber' else S(sp.stone)
        return S(sp.stone)
    if kind == 'brick':
        if corner or (post and beam):
            return S(sp.stone)
        if beam:
            return log(sp.timber, along)
        return S('bricks')
    if kind == 'plank':
        if post or corner:
            return stripped(sp.timber)
        if beam:
            return stripped(sp.timber, along)
        return planks(sp.timber)
    return S(sp.plaster)


def bays(cols):
    """柱の位置 → 柱の間の真ん中(窓の位置)。"""
    out = []
    for a, b in zip(cols, cols[1:]):
        if b - a >= 2:
            out.append((a + b) // 2)
    return out


def windows(p, sp, jet, door_x, px, pz):
    """窓は柱の間に 1 つ(縦 2)。1 階の窓の前に植木鉢、2 階からは鎧戸と花箱。店は 1 階の正面を大きな飾り窓。"""
    W, D, F = sp.W, sp.D, sp.floors
    wood = sp.timber
    for f in range(F):
        zf = -jet if f >= 1 else 0
        y = f * STORY + 2
        for (z, out) in ((zf, 'north'), (D - 1, 'south')):
            dz = -1 if out == 'north' else 1
            for x in bays(px):
                if f == 0 and out == 'north' and abs(x - door_x) <= 1:
                    continue
                if sp.chimney and out == 'south' and x == (1 if sp.chimney == 'left' else W - 2):
                    continue
                big = sp.shop and f == 0 and out == 'north'
                if big:
                    for xx in range(x - 1, x + 2):
                        if 0 < xx < W - 1 and xx not in px and abs(xx - door_x) > 1:
                            for yy in (1, 2, 3):
                                p.set(xx, yy, z, pane(sp.glass, 'x'))
                            p.st.set(xx, 0, z + dz, slab(slab_of(sp.stone)))
                    continue
                for yy in (y, y + 1):
                    p.set(x, yy, z, pane(sp.glass, 'x'))
                if f == 0:
                    p.st.set(x, 1, z + dz, S(p.rnd.choice(POTTED)))
                else:
                    # 鎧戸(窓の両脇の外)と花箱(窓の下の外)
                    for sx in (x - 1, x + 1):
                        if sx not in px:
                            for yy in (y, y + 1):
                                p.st.set(sx, yy, z + dz, trapdoor(wood, out, 'bottom', True))
                    p.st.set(x, y - 1, z + dz, S('flowering_azalea_leaves', distance=1, persistent=True, waterlogged=False) if p.rnd.random() < 0.5 else leaves('azalea'))
                    p.st.set(x, y - 1, z + 2 * dz, trapdoor(wood, out, 'bottom', True))
                    for sx in (x - 1, x + 1):
                        p.st.set(sx, y - 1, z + dz, trapdoor(wood, 'east' if sx < x else 'west', 'bottom', True))
        for (x, out) in ((0, 'west'), (W - 1, 'east')):
            dx = -1 if out == 'west' else 1
            for z in bays([zf] + [q for q in pz if q > zf] if f >= 1 else pz):
                if z <= zf or z >= D - 1:
                    continue
                for yy in (y, y + 1):
                    p.set(x, yy, z, pane(sp.glass, 'z'))
                if f == 0:
                    p.st.set(x + dx, 1, z, S(p.rnd.choice(POTTED)))
                else:
                    for sz in (z - 1, z + 1):
                        if sz not in pz:
                            for yy in (y, y + 1):
                                p.st.set(x + dx, yy, sz, trapdoor(wood, out, 'bottom', True))
    # 店の日よけ(飾り窓の上。色の縞)
    if sp.shop:
        cols = [sp.shop, 'white']
        for x in range(0, W):
            if F == 1 or not jet:
                p.st.set(x, 4, -1, S(cols[x % 2] + '_wool'))


def entrance(p, sp, jet, door_x):
    """戸口: 戸・踏み石・両脇の灯り・小さな庇。"""
    F = sp.floors
    p.set(door_x, 1, 0, door(sp.door_wood, 'south', 'lower'))
    p.set(door_x, 2, 0, door(sp.door_wood, 'south', 'upper'))
    p.set(door_x, 3, 0, log(sp.timber, 'x'))
    p.doors.append((door_x, 0, 'north'))
    p.reserve(door_x, 1, 1)
    p.reserve(door_x, 1, 2)
    p.st.set(door_x, 0, -1, slab('stone_brick_slab', 'double'))
    if not jet:
        st_b = ROOFS[sp.roof][0]
        for dx in (-1, 0, 1):
            p.st.set(door_x + dx, 4, -1, stairs(st_b, 'south'))
        p.st.set(door_x - 1, 3, -1, lantern(True))
    else:
        p.st.set(door_x - 1, 3, -1, lantern(True))


def chimney(p, sp, top):
    """煙突(背面の外に立つレンガの柱)と、中の暖炉。"""
    W, D = sp.W, sp.D
    cx = 1 if sp.chimney == 'left' else W - 2
    rh = roof_height(sp)
    for y in range(0, top + rh + 1):
        p.set(cx, y, D, S('bricks'))
    p.set(cx, top + rh + 1, D, wall_block('brick_wall'))
    # 暖炉(背面の壁に開ける)
    p.set(cx, 1, D - 1, S('campfire', facing='north', lit=True, signal_fire=False, waterlogged=False))
    p.set(cx, 2, D - 1, S('bricks'))
    p.set(cx, 3, D - 1, S('bricks'))
    for dx in (-1, 1):
        if 0 < cx + dx < W - 1 and p.free(cx + dx, 1, D - 2):
            p.put(cx + dx, 1, D - 2, S('bricks'), force=True)
            p.put(cx + dx, 2, D - 2, slab('brick_slab', 'bottom'), force=True)
    p.keep.add((cx, 1, D - 2))
    p.keep.add((cx, 2, D - 2))


def roof_height(sp):
    span = (sp.D + (1 if sp.jetty and sp.floors >= 2 else 0) if sp.ridge == 'x' else sp.W) + 2
    return (span + 1) // 2


def roof(p, sp, top, jet):
    """切妻屋根(軒は 1 張り出す)。妻壁は塞ぎ、小窓を開ける。棟は半ブロック。"""
    W, D = sp.W, sp.D
    st_b, body_b, slab_b = ROOFS[sp.roof]
    gable = S(sp.plaster) if sp.upper in ('timber', 'plaster') else (S('bricks') if sp.upper == 'brick' else S(sp.stone))
    if sp.ridge == 'x':
        z0, z1 = -1 - jet, D
        n = z1 - z0 + 1
        for i in range((n + 1) // 2):
            y = top + i
            za, zb = z0 + i, z1 - i
            for x in range(-1, W + 1):
                if za < zb:
                    p.set(x, y, za, stairs(st_b, 'south'))
                    p.set(x, y, zb, stairs(st_b, 'north'))
                    if i >= 1 and 0 <= x < W:
                        p.set(x, y - 1, za, stairs(st_b, 'north', 'top')) if p.get(x, y - 1, za) in (None, AIR) else None
                        p.set(x, y - 1, zb, stairs(st_b, 'south', 'top')) if p.get(x, y - 1, zb) in (None, AIR) else None
                elif za == zb:
                    p.set(x, y, za, slab(slab_b))
            for z in range(za + 1, zb):
                for x in (0, W - 1):
                    p.set(x, y, z, gable)
                for x in range(1, W - 1):
                    if p.get(x, y, z) is None:
                        p.set(x, y, z, AIR)
        mid = (z0 + z1) // 2
        for x in (0, W - 1):
            for yy in (top + 1, top + 2):
                if p.get(x, yy, mid) == gable and p.get(x, yy + 1, mid) == gable:
                    p.set(x, yy, mid, pane(sp.glass, 'z'))
                    break
    else:
        z0, z1 = -1 - jet, D
        n = W + 2
        for i in range((n + 1) // 2):
            y = top + i
            xa, xb = -1 + i, W - i
            for z in range(z0, z1 + 1):
                if xa < xb:
                    p.set(xa, y, z, stairs(st_b, 'east'))
                    p.set(xb, y, z, stairs(st_b, 'west'))
                elif xa == xb:
                    p.set(xa, y, z, slab(slab_b))
            for x in range(xa + 1, xb):
                for z in (-jet, D - 1):
                    p.set(x, y, z, gable)
                for z in range(-jet + 1, D - 1):
                    if p.get(x, y, z) is None:
                        p.set(x, y, z, AIR)
        mid = (W - 1) // 2
        for z in (-jet, D - 1):
            for yy in (top + 1, top + 2):
                if p.get(mid, yy, z) == gable and p.get(mid, yy + 1, z) == gable:
                    p.set(mid, yy, z, pane(sp.glass, 'x'))
                    break


def stair_run(p, sp, f):
    """f 階から f + 1 階への階段(壁沿いに奥へ上る)。上の階の床に穴、穴の縁に柵。"""
    W, D = sp.W, sp.D
    x = W - 2 if sp.chimney != 'right' else 1
    y0 = f * STORY
    zs = D - 1 - STORY            # 最初の段の z
    for i in range(STORY - 1):
        z = zs + i
        y = y0 + 1 + i
        p.set(x, y, z, stairs(sp.floor_wood + '_stairs', 'south'))
        for yy in range(y0 + 1, y):
            p.set(x, yy, z, planks(sp.floor_wood))
        for yy in range(y0 + 1, y + 1):
            p.used.add((x, yy, z))
        for dy in (1, 2, 3):
            if y + dy == y0 + STORY:
                p.set(x, y + dy, z, AIR)
            p.keep.add((x, y + dy, z))
    # 最後の段を上がった所(上の階の床)
    zl = zs + STORY - 1
    p.keep.update({(x, y0 + STORY + 1, zl), (x, y0 + STORY + 2, zl)})
    p.reserve(x, y0 + 1, zs - 1, 2)
    side = x - 1 if x == W - 2 else x + 1
    for i in range(STORY - 1):
        z = zs + i
        if p.free(side, y0 + STORY + 1, z):
            p.put(side, y0 + STORY + 1, z, fence(sp.floor_wood + '_fence', north=True, south=True))
    p.keep.add((side, y0 + STORY + 1, zl))
    p.keep.add((side, y0 + STORY + 2, zl))


# ---- 部屋の家具

def furnish(p, sp, role, f, x0, z0, x1, z1):
    """部屋 (x0..x1, z0..z1) の f 階に役目の家具を置く(壁沿い → 真ん中)。"""
    y = f * STORY + 1
    w = sp.wood
    rnd = p.rnd
    p.rooms.append((role, x0, z0, x1, z1, y))
    cells_n = [(x, z0) for x in range(x0, x1 + 1)]
    cells_s = [(x, z1) for x in range(x0, x1 + 1)]
    cells_w = [(x0, z) for z in range(z0, z1 + 1)]
    cells_e = [(x1, z) for z in range(z0, z1 + 1)]

    def along(cells, facing, items):
        """壁沿いに順に置く(置けない所は飛ばす)。"""
        k = 0
        for (x, z) in cells:
            if k >= len(items):
                break
            it = items[k]
            if it is None:
                k += 1
                continue
            if p.free(x, y, z) and p.free(x, y + 1, z):
                if p.put(x, y, z, it(facing) if callable(it) else it):
                    k += 1

    def rug(color):
        for x in range(x0 + 1, x1):
            for z in range(z0 + 1, z1):
                if p.free(x, y, z):
                    p.put(x, y, z, S(color + '_carpet'))

    if role == 'kitchen':
        along(cells_s, 'north', [lambda f_: oven(f_), lambda f_: counter(w, f_, 'smooth_stone'), lambda f_: counter(w, f_, 'smooth_stone'),
                                 S('barrel', facing='up', open=False), lambda f_: cupboard(w, f_)])
        for (x, z) in cells_s:
            if p.get(x, y, z) and 'oven' in p.get(x, y, z):
                if p.free(x, y + 1, z):
                    p.put(x, y + 1, z, hood('north'))
            if p.get(x, y, z) and 'counter' in p.get(x, y, z) and p.free(x, y + 1, z):
                p.put(x, y + 1, z, rnd.choice([crockery('wood', 'north'), jam('north', 2), cup('white', 'north', 2), plate('white', 'north', 2)]))
        along(cells_w, 'east', [S('barrel', facing='up', open=False), S('composter', level=0), lambda f_: shelf(w, f_)])
        dining(p, w, y, (x0 + x1) // 2, (z0 + z1) // 2)
    elif role == 'living':
        along(cells_w, 'east', [lambda f_: couch(w, f_, 'single', rnd.choice(['red', 'blue', 'green', 'yellow'])), lambda f_: side_table(w, f_)])
        along(cells_e, 'west', [S('bookshelf'), S('bookshelf'), lambda f_: shelf(w, f_)])
        for (x, z) in cells_e:
            if p.get(x, y, z) and 'side_table' in p.get(x, y, z) and p.free(x, y + 1, z):
                p.put(x, y + 1, z, S(rnd.choice(POTTED)))
        dining(p, w, y, (x0 + x1) // 2, (z0 + z1) // 2)
        rug(rnd.choice(['red', 'brown', 'green']))
    elif role == 'bedroom':
        bed_color = rnd.choice(['red', 'blue', 'green', 'yellow', 'light_blue', 'orange'])
        placed = 0
        want = 2 if x1 - x0 >= 5 else 1
        # 寝台: 奥の壁に頭(3 つおき)→ 奥の壁の空いた所 → 手前の壁に頭(階段の踊り場で奥が塞がる部屋)
        tries = [(x, z1, z1 - 1, 'south', 'north') for x in range(x0, x1 + 1) if (x - x0) % 3 == 0]
        tries += [(x, z1, z1 - 1, 'south', 'north') for x in range(x0, x1 + 1) if (x - x0) % 3 != 0]
        tries += [(x, z0, z0 + 1, 'north', 'south') for x in range(x0, x1 + 1)]
        for (x, zh, zf, fh, fn) in tries:
            if placed >= want:
                break
            if p.free(x, y, zh) and p.free(x, y, zf) and p.free(x, y + 1, zh) and p.free(x, y + 1, zf) and p.free(x, y, zf + (zf - zh)):
                p.put(x, y, zh, bed(w, fh, 'head', bed_color))
                p.put(x, y, zf, bed(w, fh, 'foot', bed_color))
                if x + 1 <= x1 and p.free(x + 1, y, zh):
                    p.put(x + 1, y, zh, nightstand(w, fn))
                    if p.free(x + 1, y + 1, zh):
                        p.put(x + 1, y + 1, zh, candle(rnd.choice(['', 'white', 'yellow']), 1))
                placed += 1
        along(cells_n, 'south', [lambda f_: cupboard(w, f_, 1), lambda f_: drawer(w, f_), None, lambda f_: desk(w, f_)])
        for (x, z) in cells_n:
            if p.get(x, y, z) and 'desk' in p.get(x, y, z):
                if p.free(x, y, z + 1):
                    p.put(x, y, z + 1, chair(w, 'north'))
                if p.free(x, y + 1, z):
                    p.put(x, y + 1, z, books('south', 2, rnd.randint(1, 50)))
        rug(rnd.choice(['white', 'light_gray', 'pink', 'light_blue']))
    elif role == 'study':
        along(cells_e, 'west', [S('bookshelf'), S('bookshelf'), S('bookshelf'), S('bookshelf')])
        along(cells_w, 'east', [S('bookshelf'), S('bookshelf'), lambda f_: desk(w, f_)])
        for (x, z) in cells_w:
            if p.get(x, y, z) and 'desk' in p.get(x, y, z) and p.free(x + 1, y, z):
                p.put(x + 1, y, z, chair(w, 'west'))
        cx, cz = (x0 + x1) // 2, (z0 + z1) // 2
        p.put(cx, y, cz, S('lectern', facing='south', has_book=False, powered=False))
        rug('red')
    elif role == 'storage':
        for (x, z) in cells_n + cells_s + cells_w + cells_e:
            if p.free(x, y, z) and rnd.random() < 0.7:
                p.put(x, y, z, rnd.choice([S('barrel', facing='up', open=False), S('hay_block', axis='y'), S('barrel', facing='up', open=False)]))
                if p.free(x, y + 1, z) and rnd.random() < 0.4:
                    p.put(x, y + 1, z, S('barrel', facing='up', open=False))
    elif role == 'workshop':
        along(cells_s, 'north', [S('crafting_table'), S('smithing_table'), S('fletching_table'), S('loom', facing='north'), S('cartography_table')])
        along(cells_w, 'east', [S('barrel', facing='up', open=False), S('grindstone', face='floor', facing='east'), S('barrel', facing='up', open=False)])
        cx, cz = (x0 + x1) // 2, (z0 + z1) // 2
        p.put(cx, y, cz, table(w))
        p.put(cx, y + 1, cz, books('north', 1, 3))
    elif role == 'shop':
        # 売り場: 奥に棚、手前に売り台(人は売り台の奥)
        along(cells_s, 'north', [lambda f_: shelf(w, f_), lambda f_: shelf(w, f_), lambda f_: cupboard(w, f_, 1), lambda f_: shelf(w, f_),
                                 lambda f_: shelf(w, f_)])
        along(cells_e, 'west', [S('barrel', facing='up', open=False), S('barrel', facing='up', open=False), S('barrel', facing='up', open=False)])
        along(cells_w, 'east', [lambda f_: shelf(w, f_), lambda f_: shelf(w, f_)])


def dining(p, w, y, cx, cz):
    """食卓(1 マスの卓に椅子 2〜4)。"""
    if not p.free(cx, y, cz):
        return
    p.put(cx, y, cz, table(w))
    if p.free(cx, y + 1, cz):
        p.put(cx, y + 1, cz, p.rnd.choice([crockery('wood', 'north'), plate('white', 'north', 1), cup('wood', 'north', 2), S(p.rnd.choice(POTTED))]))
    for (dx, dz, fc) in ((0, -1, 'south'), (0, 1, 'north'), (-1, 0, 'east'), (1, 0, 'west')):
        if p.free(cx + dx, y, cz + dz) and p.free(cx + dx, y + 1, cz + dz):
            p.put(cx + dx, y, cz + dz, chair(w, fc, p.rnd.choice(['none', 'red', 'green'])))


def furnish_house(p, sp):
    """住まいの部屋割り: 1 階 = 台所と居間、2 階から = 寝室と書斎。"""
    W, D, F = sp.W, sp.D, sp.floors
    rooms = sp.rooms or ([['kitchen', 'living']] + [['bedroom', 'bedroom' if f % 2 == 0 else 'study'] for f in range(1, F)])
    for f in range(F):
        roles = rooms[f] if f < len(rooms) else ['bedroom']
        jet = 1 if (sp.jetty and f >= 1) else 0
        z0 = 1 - jet if f >= 1 else 1
        if len(roles) == 1 or W < 8:
            furnish(p, sp, roles[0], f, 1, z0, W - 2, D - 2)
        else:
            mid = W // 2
            # 間仕切り(柱と板。戸口を 1 つ空ける)
            y0 = f * STORY + 1
            for y in range(y0, y0 + STORY - 1):
                for z in range(z0, D - 1):
                    if p.get(mid, y, z) in (None, AIR) and (mid, y, z) not in p.keep:
                        p.set(mid, y, z, planks(sp.timber))
                        p.used.add((mid, y, z))
            dz = z0 + 1 if f > 0 else z0 + 1
            for y in (y0, y0 + 1):
                p.set(mid, y, dz, AIR)
                p.used.discard((mid, y, dz))
                p.keep.add((mid, y, dz))
            p.keep.add((mid - 1, y0, dz))
            p.keep.add((mid + 1, y0, dz))
            furnish(p, sp, roles[0], f, 1, z0, mid - 1, D - 2)
            furnish(p, sp, roles[1], f, mid + 1, z0, W - 2, D - 2)


def house(name, **kw):
    sp = Spec(**kw)
    p = build_house(sp, name)
    furnish_house(p, sp)
    return p, sp


def _holds_lantern(s):
    """下に吊るした灯りを支えられるか(下の面の真ん中が平ら)。"""
    if s is None or s == AIR:
        return False
    n = s.split('[')[0].split(':')[-1]
    if n.endswith('_slab'):
        return 'type=bottom' not in s
    if n.endswith('_stairs'):
        return 'half=bottom' in s
    if any(k in n for k in ('trapdoor', 'carpet', 'pane', 'door', 'lantern', 'candle', 'leaves', 'button', 'rail', 'bars')) or n.startswith('potted') or 'handcrafted' in s:
        return False
    return True


def light_rooms(p, step=5):
    """部屋ごとに天井から灯りを吊るす(依頼者の報告 2026-11-18「照明もない」)。広さに合わせて step おきに。
    灯りは床から 3 段目(頭の上)。天井が高い所は鎖で下ろす。"""
    for (role, x0, z0, x1, z1, y) in p.rooms:
        def spread(a0, a1):
            n = max(1, (a1 - a0 + 1 + step - 1) // step)
            w = (a1 - a0 + 1) / n
            return [a0 + int(w * (i + 0.5)) for i in range(n)]
        for x in spread(x0, x1):
            for z in spread(z0, z1):
                done = False
                for dx, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (-1, -1), (1, -1), (-1, 1)):
                    cx, cz = x + dx, z + dz
                    if not (x0 <= cx <= x1 and z0 <= cz <= z1):
                        continue
                    ceil = None
                    for yy in range(y + 3, y + 9):
                        if p.get(cx, yy, cz) not in (None, AIR):
                            ceil = yy
                            break
                    if ceil is None or not _holds_lantern(p.get(cx, ceil, cz)):
                        continue
                    if not all(p.free(cx, yy, cz) for yy in range(y + 2, ceil)):
                        continue
                    for yy in range(y + 3, ceil):
                        p.set(cx, yy, cz, S('chain', axis='y', waterlogged=False))
                    p.set(cx, y + 2, cz, lantern(True))
                    done = True
                    break
                if done:
                    continue
        # 天井に吊るせない部屋(屋根裏の斜めの天井)は、卓や棚の上に置く
        lit = any((p.get(x, yy, z) or '').split('[')[0].endswith(('lantern', 'candle')) and 'lit=false' not in (p.get(x, yy, z) or '')
                  for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) for yy in range(y, y + 6))
        if lit:
            continue
        for x in range(x0, x1 + 1):
            if lit:
                break
            for z in range(z0, z1 + 1):
                base = (p.get(x, y, z) or '').split('[')[0]
                if base.endswith(('_table', '_counter', '_desk', '_drawer', '_nightstand', '_side_table', 'barrel', 'bookshelf')) and p.get(x, y + 1, z) in (None, AIR):
                    p.set(x, y + 1, z, lantern(False))
                    lit = True
                    break
