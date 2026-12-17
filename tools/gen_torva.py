#!/usr/bin/env python3
"""エルダ大森林の川港の町トルヴァ(中心 (−1062, −1582)・地面 65・水面 62)の作り直し。
依頼者の指示 2026-11-18「次へ(エルダの町を 1 つずつ)。最初の町と同じ作り方(区画整理・広い道・全部の建物の内装・照明・NPC は建物の中)、ファンタジーライフを参考」。
今のまま Java(world/TorvaLayout)に残す物: 町の真ん中を流れる川(水・岸壁・遊歩道)、大通りの石橋、南の屋根付きの木の橋、西岸の筏の船着き場、
東岸の北の生け簀、北の川の門(円塔 2 と渡り廊下)、水車の輪(MILLS)、転移地点(広場の真ん中)。
ここで組む物: 道と広場の地面と飾り、全部の建物(施設・水車小屋・製材所・高床の家・家並み)。家の型は川べりの 4 つ(板張り・漆喰・倉庫・高床)。
書く物: mmmo_stamps/torva_<建物>.stamp・torva_ground.stamp・torva.json、tools/preview/torva2_*.png
区割り(両岸の川港: 西岸の広場から東西の大通り(幅 7)が石橋で川を渡る。両岸に川に沿う通り(幅 5、川の中心から 31)、南の屋根付きの橋への小道(幅 5)):
  広場の北西 = 店(ナディア)、広場の南西 = 冒険者ギルド(受付は居ない。前のまま)、西岸の南 = 鍛冶屋(フーゴ)、船着き場のそば = 渡し守ケイルの家、
  東岸の石橋のたもと = 宿(ヴェンデル)、東岸の北 = 製材所(木工オスウィン)と丸太置き場、両岸に水車小屋、岸に半分水に掛かる高床の家。ほかは通りに面した家並み。
使い方: python3 tools/gen_torva.py [--fast]
"""
import json
import math
import os
import random
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_ranch as RN
import gen_silvara as SV
import gen_town1 as T
import mcrender as R
import town1_facilities as F
import town1_lib as L
import town1_interiors as I
from voxel_lib import AIR, OUT, Stamp, S, axis, slab, stairs

NAME = 'torva'
PREVIEW = T.PREVIEW
SEED = 1100
L.ROOFS.setdefault('acacia', ('acacia_stairs', 'acacia_planks', 'acacia_slab'))
L.ROOFS.setdefault('mangrove', ('mangrove_stairs', 'mangrove_planks', 'mangrove_slab'))

# ---- TorvaLayout と同じ川の線(Java で測った自然の川の中心 u(v = −70..70)を、前後 8 の平均でならす)
OFF = 70
RAW = [-9, -9, -9, -8, -8, -8, -8, -8, -8, -7, -7, -7, -7, -7, -7, -7, -7, -6, -6, -6, -6, -6, -6, -6, -6, -6, -6, -6, -6, -6, -6, -6, -6, -6,
       -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -5, -4, -4, -4, -4, -4, -4, -4, -4, -3, -3, -3,
       -3, -3, -3, -2, -2, -2, -2, -2, -1, -1, -1, -1, 0, 0, 0, 0, 1, 1, 1, 2, 2, 2, 3, 3, 3, 4, 4, 4, 5, 5, 5, 6, 6, 6, 7, 7, 8, 8, 8, 9, 9, 10,
       10, 10, 11, 11, 11, 12, 12, 12, 13, 13, 13, 13, 14, 14, 14, 14, 14, 15, 15, 15, 15, 15, 15, 15, 16, 16, 16, 16, 16, 16, 16]


def _smooth():
    out = []
    for i in range(len(RAW)):
        lo, hi = max(0, i - 8), min(len(RAW) - 1, i + 8)
        s = 0.0
        for j in range(lo, hi + 1):
            s += RAW[j]
        out.append(s / (hi - lo + 1))
    return out


RIVER = _smooth()


def cu(v):
    return RIVER[max(0, min(len(RIVER) - 1, v + OFF))]


def dw(u, v):
    return abs(u - cu(v))


WET, QUAY, PROMENADE = 8.5, 9.5, 12.5     # TorvaLayout と同じ
STREET = 31                               # 川に沿う通りの中心(川の中心から)
LANE = 2                                  # 通り・小道の半幅(幅 5)
AVE = 3                                   # 大通りの半幅(幅 7)
COVERED_V = 30
GATE_V = -57
PU = round(cu(0) - STREET)                # 広場の中心の u(TorvaLayout.PLAZA_U)
PLAZA_R = 11
R_PAVE = 61.5                             # 地面を描く半径(Java の R = 62 の内)
R_BUILD = 60.0                            # 建物の半径
MILLS = [(-1, -35), (1, -21)]             # 水車(川の側, v の中心)。TorvaLayout.MILLS と同じ
START = (PU, 2)


def kind_at(u, v):
    """None = 町の外、river = 川・岸壁・遊歩道(Java が描く)、plaza・main・street・lane・yard・grass。"""
    if math.hypot(u, v) > R_PAVE:
        return None
    d = dw(u, v)
    if d < PROMENADE:
        return 'river'
    if v < -51 and d < 16:                 # 川の門の塔の周り
        return 'river'
    if math.hypot(u - PU, v) <= PLAZA_R:
        return 'plaza'
    if abs(v) <= AVE:
        return 'main'
    if abs(d - STREET) <= LANE and abs(v) <= 58:
        return 'street'
    if abs(v - COVERED_V) <= LANE and d < STREET:
        return 'lane'
    if u >= 31 and -47 <= v <= -27:        # 東岸の丸太置き場
        return 'yard'
    return 'grass'


def floor_at(u, v):
    """地面の高さ(y = 0)に歩ける床があるか(Java の遊歩道・石橋・屋根付きの橋を含む)。"""
    k = kind_at(u, v)
    if k is None:
        return False
    if k != 'river':
        return True
    d = dw(u, v)
    return d >= QUAY or abs(v) <= 2 or abs(v - COVERED_V) <= 1


class Placed(T.Placed):
    def __init__(self, bid, plan, u0, v0, facing, kind='house', style=None):
        super().__init__(bid, plan, u0, v0, facing, kind)
        self.style = style

    def stamp(self):
        st = Stamp(NAME + '_' + self.id)
        st.paste(self.plan.st, self.ox, 0, self.oz, self.rot)
        return st


# ---- 家の作り(川港: 継ぎはぎの石の腰、板張りか漆喰、橙の板・橙の銅板・赤茶・煉瓦の屋根。暗い瓦は少し)

TORVA = dict(base='stone', upper='timber', timber='spruce', plaster='calcite', stone='stone_bricks', stone2='cobblestone', door_wood='spruce',
             floor_wood='spruce', wood='spruce', jetty=False, porch=True)
ROOF_KEYS = ['acacia', 'copper', 'mangrove', 'red', 'acacia', 'copper', 'mangrove', 'slate']
PATCH = ['stone_bricks', 'cobblestone', 'mossy_cobblestone', 'andesite', 'tuff', 'mossy_stone_bricks', 'cobblestone']


def patch_stone(p, seed):
    """壁の 1 段目の石を継ぎはぎに(石・丸石・苔石・安山岩・凝灰岩)。"""
    rnd = random.Random(seed)
    for (x, y, z), s in list(p.st.v.items()):
        if y > L.STORY or s is None:
            continue
        b = s.split('[')[0].split(':')[-1]
        if b in ('stone_bricks', 'cobblestone'):
            p.st.set(x, y, z, S(rnd.choice(PATCH)))


def house(name, W, D, seed, style, floors=2):
    rnd = random.Random(seed)
    kw = dict(TORVA)
    kw['timber'] = rnd.choice(['spruce', 'spruce', 'oak', 'dark_oak'])
    kw['door_wood'] = rnd.choice(['spruce', 'oak', 'dark_oak', 'birch'])
    roof = ROOF_KEYS[seed % len(ROOF_KEYS)]
    if style == 'clap':
        kw.update(upper='plank')
    elif style == 'plaster':
        kw.update(upper='timber', plaster=rnd.choice(['calcite', 'white_terracotta', 'calcite']), jetty=rnd.random() < 0.4, porch=False)
    elif style == 'warehouse':
        kw.update(upper='brick', stone='stone_bricks', porch=False)
        roof = ['red', 'mangrove', 'slate', 'red'][seed % 4]
        floors = 3
    p, sp = L.house(name, W=W, D=D, floors=floors, seed=seed, roof=roof, chimney='left' if seed % 2 else 'right',
                    rooms=[['storage', 'workshop'], ['storage', 'bedroom'], ['bedroom', 'study']] if style == 'warehouse' else None, **kw)
    patch_stone(p, seed)
    return p


def stilt_house(name, seed, W=7, D=7):
    """高床の家(川側の半分が水に掛かる。床は地面の高さ、下は杭で川底まで。川の側に 2 マスの縁側と手すり、裏の戸)。正面 = 陸。"""
    kw = dict(TORVA, upper='plank', base='plank', porch=False)
    roof = ['acacia', 'copper', 'mangrove'][seed % 3]
    p, sp = L.house(name, W=W, D=D, floors=2, seed=seed, roof=roof, chimney='left' if seed % 2 else 'right', **kw)
    bed = -7                                   # 川底(BED − G)
    for x in range(W):
        for z in (D, D + 1):
            p.set(x, 0, z, L.planks('spruce'))
    for x in range(W):
        p.set(x, 1, D + 1, L.fence('spruce_fence', east=x < W - 1, west=x > 0))
    for z in (D,):
        for x in (0, W - 1):
            p.set(x, 1, z, L.fence('spruce_fence', south=True))
    # 裏の戸(縁側へ。階段は x = 1 か W − 2 の壁沿いなので、真ん中は空いている)
    bx = W // 2
    for y in (1, 2):
        if (bx, y, D - 2) in p.used:
            p.st.set(bx, y, D - 2, AIR)
            p.used.discard((bx, y, D - 2))
        p.keep.add((bx, y, D - 2))
    p.set(bx, 1, D - 1, L.door('spruce', 'south', 'lower'))
    p.set(bx, 2, D - 1, L.door('spruce', 'south', 'upper'))
    # 縁側の物と灯り
    p.set(0, 1, D, S('barrel', facing='up', open=False))
    p.set(W - 1, 2, D + 1, L.lantern(False))
    # 杭(縁側の外の縁・家の四隅・真ん中)。床の下は空ける
    for x in (0, W // 2, W - 1):
        for z in (0, D - 1, D + 1):
            for y in range(bed + 1, 0):
                p.set(x, y, z, L.log('spruce'))
    p.W, p.D = W, D + 2
    patch_stone(p, seed)
    return p


def mill(name, seed):
    """水車小屋(水車の輪は Java)。1 階 = 粉ひき(石臼・麦の袋・干し草)、2 階 = 粉屋の住まい。正面 = 陸、裏 = 川(輪の軸)。"""
    W, D = 11, 9
    p, sp = L.house(name, W=W, D=D, floors=2, seed=seed, roof='acacia', chimney='left', rooms=[['workshop', 'storage'], ['bedroom', 'living']],
                    **dict(TORVA, upper='plank', timber='spruce'))
    for (x, z, s) in ((2, D - 2, S('grindstone', face='floor', facing='north')), (3, D - 2, S('white_wool')), (1, D - 3, S('hay_block', axis='y')),
                      (1, D - 2, S('hay_block', axis='y'))):
        if p.free(x, 1, z):
            p.put(x, 1, z, s)
    # 店先の麦の袋と干し草
    for (x, s) in ((1, S('hay_block', axis='y')), (2, S('white_wool')), (W - 2, S('barrel', facing='up', open=False))):
        p.st.set(x, 1, -1, s)
    patch_stone(p, seed)
    return p


def sawmill(name):
    """製材所(木工オスウィン)。大屋根の作業場(のこぎり台・丸太の山・板の山・作業台)と、奥の帳場の小部屋。正面 = 通り、裏 = 川。"""
    W, D = 19, 14
    p = L.Plan(name, W, D)
    p.rnd = random.Random(name)
    for x in range(W):
        for z in range(D):
            p.set(x, 0, z, L.planks('spruce') if 0 < x < W - 1 and 0 < z < D - 1 else S('cobblestone'))
    # 柱(4 おき)と梁
    posts = [0, 6, 12, 18]
    for x in posts:
        for z in (0, 7, D - 1):
            for y in range(1, 6):
                p.set(x, y, z, L.stripped('spruce'))
                p.used.add((x, y, z))
    for x in range(W):
        for z in (0, 7, D - 1):
            p.set(x, 6, z, L.stripped('spruce', 'x'))
    for z in range(D):
        for x in posts:
            p.set(x, 6, z, L.stripped('spruce', 'z'))
    top = F.gable(p, 0, 0, W - 1, D - 1, 7, 'acacia', ridge='x')
    for x in range(1, W - 1):
        for z in range(1, D - 1):
            if p.get(x, 6, z) is None:
                p.set(x, 6, z, AIR)
    # 帳場の小部屋(奥の東の角: x 12..18, z 8..13)。板の壁、正面の戸、窓
    x0, x1, z0, z1 = 12, 18, 8, D - 1
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if x in (x0, x1) or z in (z0, z1):
                for y in range(1, 6):
                    if (x, z) in ((x0, z0), (x1, z0), (x0, z1), (x1, z1)) or x in posts and z in (z0, z1):
                        continue
                    p.set(x, y, z, L.planks('spruce') if y != 3 or (x + z) % 3 else L.pane('', 'x' if z in (z0, z1) else 'z'))
                    p.used.add((x, y, z))
    dx = 15
    p.set(dx, 1, z0, L.door('spruce', 'north', 'lower'))
    p.set(dx, 2, z0, L.door('spruce', 'north', 'upper'))
    p.keep.update({(dx, 1, z0 - 1), (dx, 2, z0 - 1), (dx, 1, z0 + 1), (dx, 2, z0 + 1)})
    # 帳場: 台(東の端を開ける)。壁に道具の棚、鍛冶台・矢細工台(オスウィンは外した 2026-11-27)
    for x in range(x0 + 1, x1 - 1):
        p.put(x, 1, z0 + 2, L.counter('spruce', 'north', 'spruce_planks', 1 + x % 3), force=True)
    p.keep.update({(x1 - 1, 1, z0 + 2), (x1 - 1, 2, z0 + 2)})
    for (x, s) in ((x0 + 1, S('smithing_table')), (x0 + 2, S('fletching_table')), (x1 - 2, L.shelf('spruce', 'north')), (x1 - 1, S('barrel', facing='up', open=False))):
        p.put(x, 1, z1 - 1, s)
    p.rooms.append(('study', x0 + 1, z0 + 1, x1 - 1, z1 - 1, 1))
    # 作業場: のこぎり台(石切り台 3 つと丸太)、丸太の山、板の山、作業台、樽
    for z in (3, 4, 5):
        p.put(9, 1, z, S('stonecutter', facing='east'))
    for x in (7, 8, 10, 11):
        p.put(x, 1, 4, axis('stripped_spruce_log', 'x'))
    for x in range(1, 6):
        for z in (9, 10, 11, 12):
            for y in (1, 2) if x < 5 else (1,):
                p.put(x, y, z, axis('spruce_log' if (x + z) % 3 else 'oak_log', 'x'))
    for (x, z) in ((1, 2), (2, 2), (1, 3)):
        p.put(x, 1, z, L.planks('spruce'))
        p.put(x, 2, z, S('spruce_slab', type='bottom', waterlogged=False))
    for (x, z, s) in ((14, 2, S('crafting_table')), (15, 2, S('barrel', facing='up', open=False)), (16, 2, S('composter', level=7)),
                      (17, 2, S('barrel', facing='up', open=False)), (14, 5, L.table('spruce')), (16, 5, S('grindstone', face='floor', facing='north'))):
        p.put(x, 1, z, s)
    p.rooms.append(('workshop', 1, 1, W - 2, 6, 1))
    # 吊り灯り
    for (x, z) in ((3, 3), (9, 2), (15, 4), (3, 10), (9, 10)):
        p.set(x, 5, z, S('chain', axis='y', waterlogged=False))
        p.set(x, 4, z, L.lantern(True))
    p.set(15, 4, 10, L.lantern(True))
    p.set(15, 5, 10, S('chain', axis='y', waterlogged=False))
    # 看板(丸太)
    F.sign_bracket(p, 2, 5, 0, axis('oak_log', 'y'), 'north')
    p.doors.append((9, 0, 'north'))
    p.wall_top = 6
    return p


def inn():
    """宿(ヴェンデル)。3 階建ての板張り。1 階 = 酒場(台・卓・樽)、2・3 階 = 客室。"""
    W, D = 15, 13
    p, sp = L.house(NAME + '_inn', W=W, D=D, floors=3, seed=62, roof='mangrove', chimney='left', rooms=[['none'], ['bedroom', 'bedroom'], ['bedroom', 'study']],
                    **dict(TORVA, upper='plank'))
    zc = 4
    for x in range(1, 7):
        p.put(x, 1, zc, L.counter('spruce', 'north', 'spruce_planks', 1 + x % 3), force=True)
    p.keep.add((7, 1, zc))
    p.spot('wendel', 3, 1, zc + 1, 180.0)
    for x in range(1, 7):
        if p.free(x, 1, zc + 2):
            p.put(x, 1, zc + 2, S('barrel', facing='north', open=False) if x % 2 else L.shelf('spruce', 'north'))
    for (cx, cz) in ((10, 3), (10, 7)):
        if p.free(cx, 1, cz):
            p.put(cx, 1, cz, L.table('spruce'))
            F.put_on(p, cx, 2, cz, L.cup('wood', 'north', 2))
            for (dx, dz, f) in ((-1, 0, 'east'), (1, 0, 'west'), (0, 1, 'north')):
                p.put(cx + dx, 1, cz + dz, L.chair('spruce', f, 'red'))
    p.rooms.append(('tavern', 1, 1, W - 2, 6, 1))
    F.sign_bracket(p, W - 3, 5, 0, S('barrel', facing='up', open=False), 'north')
    patch_stone(p, 62)
    return p


def ferry_house():
    """渡し守ケイルの家(船着き場のそば)。1 階の居間に立つ。戸口の脇に櫂(柵)と浮き(樽)。"""
    p, sp = L.house(NAME + '_kael', W=8, D=9, floors=2, seed=71, roof='copper', chimney='right', rooms=[['living', 'kitchen'], ['bedroom', 'storage']],
                    **dict(TORVA, upper='plank'))
    dx = p.doors[0][0]
    x, z = RN.find_spot(p, [(dx - 2, 2), (dx + 2, 2), (dx - 2, 3), (dx + 2, 3), (dx, 3)])
    p.spot('kael', x, 1, z, 180.0)
    p.st.set(1, 1, -1, S('barrel', facing='up', open=False))
    patch_stone(p, 71)
    return p


# ---- 区割り

def layout():
    pl = []

    def add(bid, plan, u0, v0, facing, kind='house', style=None):
        pp = Placed(bid, plan, u0, v0, facing, kind, style)
        pl.append(pp)
        return pp

    p_shop, sp = F.shop(NAME + '_shop', 'nadia', 12, 10, 'acacia', ('orange', 'white'), 'general', plaster='calcite', base='stone', timber='spruce',
                        jetty=False, seed=81, symbol=S('barrel', facing='up', open=False))
    patch_stone(p_shop, 81)
    add('shop', p_shop, -56, -16, 'south', 'facility')
    guild = SV.guild(NAME + '_guild', 'torva_guild', roof='copper', kw=dict(TORVA, timber='dark_oak', plaster='calcite'))
    del guild.spots['torva_guild']        # トルヴァのギルドに受付の人は居ない(前のまま)
    patch_stone(guild, 61)
    add('guild', guild, -52, 10, 'east', 'facility')
    p_smith, sp = F.smith(name=NAME + '_smithy', npc='hugo', timber='spruce', plaster='calcite', roof='red', shed='mangrove_stairs',
                          post='stripped_spruce', stone2='mossy_cobblestone', seed=82)
    p_smith.W = sp.W + 8
    patch_stone(p_smith, 82)
    add('smithy', p_smith, -38, 28, 'east', 'facility')
    add('inn', inn(), 16, 8, 'east', 'facility')
    add('kael', ferry_house(), -16, 40, 'west', 'facility')
    add('sawmill', sawmill(NAME + '_sawmill'), 8, -51, 'east', 'facility')
    # 水車小屋(川の側の壁が川の中心から 10.5 の所。輪は Java)
    for i, (side, vc) in enumerate(MILLS):
        if side < 0:
            u1 = math.floor(cu(vc) - 10.5)
            add('mill_%d' % i, mill(NAME + '_mill_%d' % i, 90 + i), u1 - 8, vc - 5, 'west', 'mill')
        else:
            u0 = math.ceil(cu(vc) + 10.5)
            add('mill_%d' % i, mill(NAME + '_mill_%d' % i, 90 + i), u0, vc - 5, 'east', 'mill')
    # 高床の家(川の中心から 4.5〜13)
    for i, (side, vc) in enumerate(((1, 39), (1, 48), (-1, -24), (1, -8))):
        sp_ = stilt_house(NAME + '_stilt_%d' % i, 120 + i)
        if side > 0:
            add('stilt_%d' % i, sp_, round(cu(vc) + 4.5), vc - 3, 'east', 'house', 'stilt')
        else:
            u1 = round(cu(vc) - 4.5)
            add('stilt_%d' % i, sp_, u1 - 8, vc - 3, 'west', 'house', 'stilt')
    boxes = [p.box for p in pl]
    n = [0]

    def free_box(b, margin=1):
        u0, v0, u1, v1 = b
        for (a0, b0, a1, b1) in boxes:
            if u0 - margin <= a1 and u1 + margin >= a0 and v0 - margin <= b1 and v1 + margin >= b0:
                return False
        for u in range(u0, u1 + 1):
            for v in range(v0, v1 + 1):
                if kind_at(u, v) != 'grass' or math.hypot(u, v) > R_BUILD:
                    return False
        return True

    rnd = random.Random(SEED)

    def box_of(W, D, u0, v0, facing):
        return (u0, v0, u0 + W - 1, v0 + D - 1) if facing in ('north', 'south') else (u0, v0, u0 + D - 1, v0 + W - 1)

    def try_add(st, W, D, u0, v0, facing, seed):
        if not free_box(box_of(W, D, u0, v0, facing)):
            return None
        plan = house(NAME + '_h%d' % n[0], W, D, seed, st, floors=3 if (st != 'warehouse' and seed % 3 == 0) else 2)
        pp = Placed('h%d' % n[0], plan, u0, v0, facing, 'house', st)
        pl.append(pp)
        boxes.append(pp.box)
        n[0] += 1
        return pp

    def style_at(u, v):
        trade = (u > cu(v) and dw(u, v) > STREET) or (u < cu(v) and v > 30)
        q = rnd.random()
        return 'warehouse' if trade and q < 0.35 else ('clap' if q < 0.6 else 'plaster')

    def size_of(st):
        return (9, rnd.randint(8, 9)) if st == 'warehouse' else (rnd.randint(6, 8), rnd.randint(8, 10))

    def run(a0, a1, place):
        """通りに沿って a0 → a1 へ、間口 6〜8 の家を 1 マスの隙間で連ねる。place(a, W, D) → (u0, v0, facing)。奥行きは入る所まで縮める。"""
        a = a0
        while a <= a1:
            got = None
            st = None
            for tries in range(2):
                st = style_at(*place(a, 7, 9)[3])
                W, D = size_of(st)
                for dd in range(D, 6, -1):
                    u0, v0, facing, _ = place(a, W, dd)
                    got = try_add(st, W, dd, u0, v0, facing, 300 + n[0])
                    if got:
                        break
                if got:
                    break
            a += (W + 1) if got else 1

    def west_in(v, W, D):        # 西岸の川側(通りの東、西向き)
        u0 = math.floor(max(cu(x) for x in range(v, v + W)) - 29) + 1
        return u0, v, 'west', (u0, v)

    def west_out(v, W, D):       # 西岸の外(通りの西、東向き)
        u1 = math.ceil(min(cu(x) for x in range(v, v + W)) - 33) - 1
        return u1 - D + 1, v, 'east', (u1, v)

    def east_in(v, W, D):        # 東岸の川側(通りの西、東向き)
        u1 = math.ceil(min(cu(x) for x in range(v, v + W)) + 29) - 1
        return u1 - D + 1, v, 'east', (u1, v)

    def east_out(v, W, D):       # 東岸の外(通りの東、西向き)
        u0 = math.floor(max(cu(x) for x in range(v, v + W)) + 33) + 1
        return u0, v, 'west', (u0, v)

    def ave_n(u, W, D):          # 大通りの北(南向き)
        return u, -AVE - D, 'south', (u, -AVE - 1)

    def ave_s(u, W, D):          # 大通りの南(北向き)
        return u, AVE + 1, 'north', (u, AVE + 1)

    def lane_n(u, W, D):         # 屋根付きの橋への小道の北(南向き)
        return u, COVERED_V - LANE - D, 'south', (u, COVERED_V - LANE - 1)

    def lane_s(u, W, D):         # 小道の南(北向き)
        return u, COVERED_V + LANE + 1, 'north', (u, COVERED_V + LANE + 1)

    for (a0, a1, f) in ((-62, 62, ave_n), (-62, 62, ave_s), (-60, 60, west_in), (-60, 60, west_out), (-60, 60, east_in), (-60, 60, east_out),
                        (-40, 50, lane_n), (-40, 50, lane_s)):
        run(a0, a1, f)
    # 残り: 通り(大通り・川沿いの通り・小道・広場)から 1〜2 マスの所を、広場から近い順に埋める
    streets = set()
    for u in range(-64, 65):
        for v in range(-64, 65):
            if kind_at(u, v) in ('main', 'street', 'lane', 'plaza'):
                streets.add((u, v))
    cands = []
    for u in range(-62, 63):
        for v in range(-62, 63):
            if kind_at(u, v) != 'grass':
                continue
            for dist in (1, 2):
                hit = [(du, dv) for (du, dv) in ((0, -1), (0, 1), (1, 0), (-1, 0)) if (u + du * dist, v + dv * dist) in streets]
                if hit:
                    cands.append((math.hypot(u - PU, v) + dist * 0.5, u, v, hit[0]))
                    break
    cands.sort()
    for (_, u, v, (du, dv)) in cands:
        facing = {(0, -1): 'north', (0, 1): 'south', (1, 0): 'east', (-1, 0): 'west'}[(du, dv)]
        st = style_at(u, v)
        W, D = size_of(st)
        w2, d2 = (W, D) if facing in ('north', 'south') else (D, W)
        if facing == 'north':
            u0, v0 = u - w2 // 2, v
        elif facing == 'south':
            u0, v0 = u - w2 // 2, v - d2 + 1
        elif facing == 'west':
            u0, v0 = u, v - d2 // 2
        else:
            u0, v0 = u - w2 + 1, v - d2 // 2
        # 正面の辺を通りに沿わせたまま、横へ少しずらしても試す(隙間 1 で連ねる)
        for shift in (0, -1, 1, -2, 2, -3, 3):
            if facing in ('north', 'south'):
                got = try_add(st, W, D, u0 + shift, v0, facing, 300 + n[0])
            else:
                got = try_add(st, W, D, u0, v0 + shift, facing, 300 + n[0])
            if got:
                break
    return pl


# ---- 地面

def lamp(g, u, v):
    g.set(u, 1, v, S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    g.set(u, 2, v, L.fence('spruce_fence'))
    g.set(u, 3, v, L.fence('spruce_fence'))
    g.set(u, 4, v, L.lantern(False))


def build_ground(placed):
    g = Stamp(NAME + '_ground')
    rnd = random.Random(SEED)
    kinds = {}
    busy = T.blocked(placed)
    for (u0, v0, u1, v1) in (p.box for p in placed):
        for u in range(u0, u1 + 1):
            for v in range(v0, v1 + 1):
                busy.add((u, v))
    for u in range(-63, 64):
        for v in range(-63, 64):
            k = kind_at(u, v)
            if k is None:
                continue
            kinds[(u, v)] = k
            q = rnd.random()
            if k == 'plaza':
                r = math.hypot(u - PU, v)
                g.set(u, 0, v, S('chiseled_stone_bricks') if r >= PLAZA_R - 1 or r <= 1.5 else S('mossy_stone_bricks') if q < 0.2 else S('stone_bricks'))
            elif k == 'main':
                curb = abs(v) == AVE
                g.set(u, 0, v, S('stone_bricks') if curb else S(['cobblestone', 'stone_bricks', 'cobblestone', 'andesite', 'mossy_cobblestone'][int(q * 5)]))
            elif k == 'street':
                g.set(u, 0, v, S(['dirt_path', 'dirt_path', 'cobblestone', 'gravel', 'dirt_path'][int(q * 5)]))
            elif k == 'lane':
                g.set(u, 0, v, S(['dirt_path', 'dirt_path', 'spruce_planks' if abs(v - COVERED_V) <= 1 else 'dirt_path', 'gravel'][int(q * 4)]))
            elif k == 'yard':
                g.set(u, 0, v, S(['coarse_dirt', 'dirt_path', 'gravel', 'coarse_dirt'][int(q * 4)]))
    # 広場: 井戸(北)、屋台 2(南)、長椅子、灯り(真ん中は転移地点で空ける)
    T.well(g, PU, -6)
    for (du, good, col) in ((-4, S('barrel', facing='up', open=False), ('orange', 'white')), (4, axis('oak_log', 'y'), ('red', 'white'))):
        p = F.stall('stall', good, col)
        g.paste(p.st, PU + du - 1, 0, 5, 0)
    for (u, v) in ((PU - 8, -5), (PU + 8, -5), (PU - 8, 5), (PU + 8, 5)):
        if (u, v) not in busy:
            lamp(g, u, v)
            busy.add((u, v))
    for (u, v, f) in ((PU - 5, -8, 'south'), (PU + 5, -8, 'south')):
        g.set(u, 1, v, L.bench('spruce', f))
    # 通りの灯り(大通り 10 おき、川沿いの通り 9 おき、小道)
    for t in range(-60, 61, 10):
        for vv in (AVE + 1, -AVE - 1):
            if kinds.get((t, vv)) == 'grass' and (t, vv) not in busy:
                lamp(g, t, vv)
                busy.add((t, vv))
    for v in range(-54, 57, 9):
        for s in (-1, 1):
            for off in (STREET + LANE + 1, STREET - LANE - 1):
                u = round(cu(v) + s * off)
                if kinds.get((u, v)) == 'grass' and (u, v) not in busy:
                    lamp(g, u, v)
                    busy.add((u, v))
                    break
    for u in range(-30, 31, 8):
        uu = round(cu(COVERED_V)) + u
        if kinds.get((uu, COVERED_V + LANE + 1)) == 'grass' and (uu, COVERED_V + LANE + 1) not in busy:
            lamp(g, uu, COVERED_V + LANE + 1)
            busy.add((uu, COVERED_V + LANE + 1))
    # 丸太置き場(東岸の北): 丸太の山、斧の台(石切り台)、荷車
    for (u, v, along, nn, h, k) in ((33, -45, 'x', 4, 3, 'spruce_log'), (33, -38, 'x', 4, 2, 'oak_log'), (40, -45, 'x', 3, 3, 'dark_oak_log'),
                                    (40, -38, 'x', 4, 2, 'spruce_log'), (33, -31, 'x', 3, 2, 'birch_log')):
        if all((u + (i if along == 'z' else kk), v + (kk if along == 'z' else i)) not in busy for i in range(nn) for kk in range(4)):
            for i in range(nn):
                for kk in range(4):
                    for y in range(1, h + 1):
                        if y == h and kk in (0, 3):
                            continue
                        g.set(u + i, y, v + kk, axis(k, 'x'))
                    busy.add((u + i, v + kk))
    for (u, v, s) in ((45, -34, S('stonecutter', facing='west')), (45, -33, S('barrel', facing='up', open=False)), (39, -31, S('chipped_anvil', facing='north')),
                      (45, -40, S('hay_block', axis='y'))):
        if kinds.get((u, v)) == 'yard' and (u, v) not in busy:
            g.set(u, 1, v, s)
            busy.add((u, v))
    for (u, v) in ((37, -28), (31, -46)):
        if kinds.get((u, v)) == 'yard' and (u, v) not in busy:
            lamp(g, u, v)
            busy.add((u, v))
    # 裏庭(畑・木・薪・干し物)
    for p in placed:
        if p.kind != 'house' or p.style == 'stilt':
            continue
        u0, v0, u1, v1 = p.box
        back = {'north': (0, 1), 'south': (0, -1), 'east': (-1, 0), 'west': (1, 0)}[p.facing]
        cu_ = (u0 + u1) // 2 + back[0] * ((u1 - u0) // 2 + 4)
        cv_ = (v0 + v1) // 2 + back[1] * ((v1 - v0) // 2 + 4)
        if all(kinds.get((cu_ + du, cv_ + dv)) == 'grass' and (cu_ + du, cv_ + dv) not in busy for du in range(-2, 3) for dv in range(-2, 3)):
            q = rnd.random()
            if q < 0.4:
                T.garden(g, cu_, cv_, rnd)
            elif q < 0.7:
                T.tree(g, cu_, cv_, rnd.choice(['oak', 'birch', 'spruce']), rnd)
            else:
                # 薪の山と干し物
                for i in range(-2, 3):
                    g.set(cu_ + i, 1, cv_, axis('oak_log', 'z'))
                    g.set(cu_ + i, 2, cv_, axis('oak_log', 'z')) if abs(i) < 2 else None
                g.set(cu_ - 2, 1, cv_ + 2, L.fence('spruce_fence'))
                g.set(cu_ + 2, 1, cv_ + 2, L.fence('spruce_fence'))
                for i in range(-1, 2):
                    g.set(cu_ + i, 2, cv_ + 2, S(rnd.choice(['white_wool', 'light_blue_wool', 'yellow_wool'])))
            for du in range(-2, 3):
                for dv in range(-2, 3):
                    busy.add((cu_ + du, cv_ + dv))
    for (u, v), k in list(kinds.items()):
        if k == 'grass' and (u, v) not in busy and g.get(u, 1, v) is None:
            q = rnd.random()
            if q < 0.005 and all(kinds.get((u + du, v + dv)) == 'grass' and (u + du, v + dv) not in busy for du in range(-2, 3) for dv in range(-2, 3)):
                T.tree(g, u, v, rnd.choice(['oak', 'spruce']), rnd)
                for du in range(-2, 3):
                    for dv in range(-2, 3):
                        busy.add((u + du, v + dv))
            elif q < 0.10:
                g.set(u, 1, v, S('short_grass'))
            elif q < 0.12:
                g.set(u, 1, v, S('fern'))
            elif q < 0.15:
                g.set(u, 1, v, S(rnd.choice(['dandelion', 'poppy', 'cornflower', 'azure_bluet', 'oxeye_daisy'])))
    return g, kinds


# ---- 検査

def walkable_check(world, placed, kinds):
    def solid(s):
        if s is None or s == AIR:
            return False
        b = s.split('[')[0].split(':')[-1]
        if any(k in b for k in ('carpet', 'flower', 'tulip', 'poppy', 'daisy', 'orchid', 'allium', 'bluet', 'cornflower', 'lily_of', 'dandelion',
                                'short_grass', 'fern', 'pressure_plate', 'rail', 'torch', 'vine', 'ladder', 'wheat', 'carrots', 'potatoes', 'beetroots')):
            return False
        return not (b.endswith('_door') or b.endswith('fence_gate'))

    def stand(u, y, v):
        below = world.get((u, y - 1, v))
        if below is None and y == 1 and floor_at(u, v):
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
                if n in seen or n[1] < 0 or n[1] > 20 or math.hypot(n[0], n[2]) > R_PAVE:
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
    return bad, seen


def plan_image(placed, kinds, out):
    from PIL import Image, ImageDraw
    s = 5
    n = 2 * 64 + 1
    im = Image.new('RGB', (n * s, n * s), (90, 130, 70))
    d = ImageDraw.Draw(im)
    col = {'plaza': (220, 210, 170), 'main': (190, 180, 160), 'street': (175, 150, 105), 'lane': (175, 150, 105), 'yard': (140, 110, 80), 'grass': (110, 160, 80)}
    for u in range(-64, 65):
        for v in range(-64, 65):
            k = kinds.get((u, v))
            if k is None:
                continue
            c = col.get(k)
            if k == 'river':
                dd = dw(u, v)
                c = (60, 100, 180) if dd < WET else (150, 150, 150) if dd < QUAY else (165, 160, 150)
            d.rectangle([(u + 64) * s, (v + 64) * s, (u + 65) * s - 1, (v + 65) * s - 1], fill=c)
    for p in placed:
        u0, v0, u1, v1 = p.box
        c = (210, 120, 60) if p.kind == 'facility' else (200, 170, 90) if p.kind == 'mill' else (190, 160, 120)
        d.rectangle([(u0 + 64) * s, (v0 + 64) * s, (u1 + 65) * s - 1, (v1 + 65) * s - 1], fill=c, outline=(40, 30, 20))
        d.text(((u0 + 64) * s + 2, (v0 + 64) * s + 2), p.id, fill=(0, 0, 0))
    im.save(out)


def river_preview(world):
    """絵のための川(Java が描く物の近似: 水・岸壁・遊歩道・石橋)。型には入れない。"""
    for u in range(-63, 64):
        for v in range(-63, 64):
            if math.hypot(u, v) > R_PAVE:
                continue
            d = dw(u, v)
            if d >= PROMENADE or (u, 0, v) in world:
                continue
            if d < WET and abs(v) > 2 and not abs(v - COVERED_V) <= 2:
                world[(u, -3, v)] = 'minecraft:water'
            elif d < WET:
                world[(u, 0, v)] = 'minecraft:stone_bricks' if abs(v) <= 2 else 'minecraft:spruce_planks'
            elif d < QUAY:
                world[(u, 0, v)] = 'minecraft:stone_bricks'
            else:
                world[(u, 0, v)] = 'minecraft:cobblestone'


def main():
    fast = '--fast' in sys.argv
    placed = layout()
    for i, a in enumerate(placed):
        for b in placed[i + 1:]:
            (a0, b0, a1, b1), (c0, d0, c1, d1) = a.box, b.box
            if a0 <= c1 and a1 >= c0 and b0 <= d1 and b1 >= d0:
                raise SystemExit(f'重なり: {a.id} {a.box} と {b.id} {b.box}')
        if a.kind in ('facility',) or a.style not in ('stilt',) and a.kind != 'mill':
            for u in range(a.box[0], a.box[2] + 1):
                for v in range(a.box[1], a.box[3] + 1):
                    k = kind_at(u, v)
                    if k != 'grass' or math.hypot(u, v) > R_BUILD:
                        raise SystemExit(f'建物が置けない所: {a.id} {a.box} ({u},{v}) = {k}')
        else:
            for u in range(a.box[0], a.box[2] + 1):
                for v in range(a.box[1], a.box[3] + 1):
                    k = kind_at(u, v)
                    if k not in ('grass', 'river') or (k == 'river' and (abs(v) <= AVE + 1 or abs(v - COVERED_V) <= 4 or v < -51)):
                        raise SystemExit(f'岸の建物が置けない所: {a.id} {a.box} ({u},{v}) = {k}')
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
        e = {'id': p.id, 'stamp': NAME + '_' + p.id, 'kind': p.kind, 'box': list(p.box), 'top': top, 'facing': T.rotate_dir('north', p.rot),
             'doors': doors, 'spots': spots, 'rooms': rooms, 'sale': False, 'wall_top': getattr(p.plan, 'wall_top', top)}
        if p.style:
            e['style'] = p.style
        meta['buildings'].append(e)
    with open(os.path.join(OUT, NAME + '.json'), 'w', encoding='utf-8') as f:
        json.dump(meta, f, ensure_ascii=False, indent=1)
    plan_image(placed, kinds, os.path.join(PREVIEW, 'torva2_plan.png'))
    if not fast:
        river_preview(world)
        R.render(world, os.path.join(PREVIEW, 'torva2_iso_se.png'), yaw=0, scale=4)
        R.render({k: v for k, v in world.items() if abs(k[0] - PU) <= 26 and abs(k[2]) <= 26}, os.path.join(PREVIEW, 'torva2_square.png'), yaw=0, scale=8)
    houses = [p for p in placed if p.kind == 'house']
    print(len(placed), 'buildings', len(houses), 'houses', len(bad), 'problems')


if __name__ == '__main__':
    main()
