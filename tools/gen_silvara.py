#!/usr/bin/env python3
"""エルダ大森林の都シルヴァラ(都の中心 (−1450, −1000)・半径 92・地面 73)の作り直し。
依頼者の指示 2026-11-18「次は森林。最初の町と同じ作り方(区画整理・広い道・全部の建物の内装・照明・NPC は建物の中)、ファンタジーライフを参考」。
今のまま Java(world/SilvaraLayout)に残す物: 北の精霊の巨木(根元の祠・幹の螺旋の階段・展望台・樹冠・枝の小屋)、外周の躑躅の生け垣と東・西・南の門、
参道の木の門 2 つ、転移地点(広場の真ん中)、宿の札遊びの卓(CardTables の silvara: (−14, −18) から東向き)。
ここで組む物: 道と広場の地面と飾り、全部の建物(施設・市場・家)。家の外観の型は 6 つ(木組み・塔・張り出し 2 階・丸太小屋・切り株・石。依頼者の決定 2026-11-12)。
書く物: mmmo_stamps/silvara_<建物>.stamp・silvara_ground.stamp・silvara.json、tools/preview/silvara2_*.png
区割り(森の都: 広場を真ん中に十字の大通り。北は巨木への参道、南は市場通り、東西は街道の通る大通り。外は 2 本目の環の通り):
  広場の北西 = 宿(エルサ・札遊びの卓)、北東 = 冒険者ギルド(ユニス)、南東 = 雑貨屋(ファロ)、南西 = 銀行(イリス)、銀行の西 = 鍛冶場(ブラン)。
  市場通り = 屋根付きの市場 2 棟(武器ガレン・防具ベルタ / 薬ネリ・巻物オスカ)と鑑定所(ヴィクトル)。ほかは家並み(通りに面して間口 7〜10)。
使い方: python3 tools/gen_silvara.py [--fast]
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

NAME = 'silvara'
PREVIEW = T.PREVIEW
RAD = 92
HEDGE = 85                  # 生け垣(85〜87.5)
BUILD_R = 81                # 建物はこの半径まで
AVE = 3                     # 大通りの半幅(幅 7)
LANE = 2                    # 環の通りの半幅(幅 5)
PLAZA_R = 12
TREE = (0, -55)
TREE_R = 44                 # 巨木の根の届く一番遠い所(区画図の円)
RING_V = (-38, 44)          # 東西の環の通り(南は市場の屋根の先)
RING_U = (-46, 46)          # 南北の環の通り
CARD = (-16, -21, -11, -17)  # 札遊びの卓と敷物(u0, v0, u1, v1)
SEED = 900
START = (0, 4)
STYLES = ['timber', 'tower', 'jetty', 'cabin', 'stump', 'stone']


ROOTS = [(-36, -9), (-27, -30), (0, -39), (27, -30), (36, -9), (-24, 14), (24, 14)]   # SilvaraLayout.ROOTS(大きくした大樹 2026-11-18)


def in_tree(u, v):
    """大樹の幹(根元の広がり)・螺旋の階段・根の届く所(建物と道を置かない)。"""
    du, dv = u - TREE[0], v - TREE[1]
    if math.hypot(du, dv) < 27:      # 幹・階段と、樹上の家(幹から 20、床の半径 5.5)の下
        return True
    for (ru, rv) in ROOTS:
        L2 = ru * ru + rv * rv
        t = max(0.0, min(1.0, (du * ru + dv * rv) / L2))
        if math.hypot(du - t * ru, dv - t * rv) < 4.5 * (1 - t) + 1.0 + 2.5:
            return True
    return False


def kind_at(u, v):
    r = math.hypot(u, v)
    if r > RAD:
        return None
    if r <= PLAZA_R:
        return 'plaza'
    if abs(v) <= AVE and abs(u) <= HEDGE + 2:
        return 'main'
    if abs(u) <= AVE and -47 <= v < 0:
        return 'approach'
    if abs(u) <= AVE and 0 < v <= HEDGE + 2:
        return 'main'
    if any(abs(v - rv) <= LANE for rv in RING_V) and 6 <= abs(u) <= 76 and not in_tree(u, v):
        return 'lane'
    if any(abs(u - ru) <= LANE for ru in RING_U) and abs(v) <= 72 and not in_tree(u, v):
        return 'lane'
    return 'grass'


class Placed(T.Placed):
    def __init__(self, bid, plan, u0, v0, facing, kind='house', style=None):
        super().__init__(bid, plan, u0, v0, facing, kind)
        self.style = style

    def stamp(self):
        st = Stamp(NAME + '_' + self.id)
        st.paste(self.plan.st, self.ox, 0, self.oz, self.rot)
        return st


# ---- 家の型(6 つ)

FOREST = dict(base='stone', upper='timber', timber='dark_oak', plaster='white_terracotta', stone='mossy_stone_bricks', stone2='cobblestone',
              door_wood='dark_oak', floor_wood='spruce', wood='spruce', jetty=False, porch=True)


def timber_house(name, W, D, seed, floors=2, roof='teal'):
    p, sp = L.house(name, W=W, D=D, floors=floors, seed=seed, roof=roof, chimney='right' if seed % 2 else 'left', **FOREST)
    return p


def jetty_house(name, W, D, seed):
    kw = dict(FOREST, jetty=True, porch=False, plaster='smooth_sandstone', timber='spruce')
    p, sp = L.house(name, W=W, D=D, floors=2, seed=seed, roof='orange' if seed % 2 else 'brown', chimney='left', **kw)
    return p


def stone_house(name, W, D, seed):
    kw = dict(FOREST, upper='stone', stone='stone_bricks', stone2='mossy_cobblestone')
    p, sp = L.house(name, W=W, D=D, floors=2, seed=seed, roof='slate', chimney='right', **kw)
    return p


def cabin(name, W, D, seed):
    """丸太小屋(1 階、壁は丸太、苔むした低い屋根)。"""
    kw = dict(FOREST, base='timber', upper='timber', plaster='stripped_spruce_wood', timber='spruce', porch=True)
    p, sp = L.house(name, W=W, D=D, floors=1, seed=seed, roof='brown', chimney='right', **kw)
    return p


def round_house(name, seed, r=4, floors=2, wall='stone', roof='teal'):
    """丸い家(塔 = 石の円筒と円錐の屋根、切り株 = 黒い樫の丸太の円筒と苔の頭と茸の傘)。正面(戸)は z = 0。中は梯子で上がる。"""
    W = 2 * r + 1
    p = L.Plan(name, W, W)
    p.rnd = random.Random(name + str(seed))
    c = r
    top = floors * L.STORY
    for x in range(W):
        for z in range(W):
            d = math.hypot(x - c, z - c)
            if d > r + 0.5:
                continue
            p.set(x, 0, z, S('cobblestone') if d > r - 0.5 else L.planks('spruce'))
            for y in range(1, top + 1):
                if d > r - 0.5:
                    if wall == 'stump':
                        s = S('dark_oak_wood', axis='y') if (x + z + y) % 7 else S('moss_block')
                    elif wall == 'sand':
                        s = S('smooth_sandstone') if y % L.STORY else S('cut_sandstone')
                    else:
                        s = S('stone_bricks') if (x * 3 + y * 5 + z) % 6 else S('mossy_stone_bricks')
                    p.set(x, y, z, s)
                    p.used.add((x, y, z))
                elif y % L.STORY == 0:
                    p.set(x, y, z, L.planks('spruce'))
                else:
                    p.set(x, y, z, AIR)
    # 窓(四方、階ごと)と戸
    for f in range(floors):
        y = f * L.STORY + 2
        for (x, z, ax) in ((0, c, 'z'), (W - 1, c, 'z'), (c, W - 1, 'x')) + (((c + 2, 0, 'x'),) if f == 0 else ((c, 0, 'x'),)):
            if p.get(x, y, z) not in (None, AIR):
                p.set(x, y, z, L.pane('', ax))
    p.set(c, 1, 0, L.door('dark_oak', 'south', 'lower'))
    p.set(c, 2, 0, L.door('dark_oak', 'south', 'upper'))
    p.doors.append((c, 0, 'north'))
    p.reserve(c, 1, 1)
    p.reserve(c, 1, 2)
    p.st.set(c, 0, -1, slab('cobblestone_slab', 'double'))
    # 梯子(奥の壁沿い、床に穴)
    for y in range(1, top):
        p.set(c, y, W - 2, S('ladder', facing='north', waterlogged=False))
        p.used.add((c, y, W - 2))
        p.keep.add((c, y, W - 3))
    p.wall_top = top
    if wall == 'stump':
        # 苔の頭と、茸の傘(赤と茶のまだら)
        for x in range(-1, W + 1):
            for z in range(-1, W + 1):
                d = math.hypot(x - c, z - c)
                if d <= r + 1.5:
                    p.set(x, top + 1, z, S('moss_block') if d <= r + 0.5 else S('moss_carpet'))
        for i in range(3):
            rr = r + 0.5 - i * 1.5
            for x in range(-2, W + 2):
                for z in range(-2, W + 2):
                    if math.hypot(x - c, z - c) <= rr:
                        p.set(x, top + 2 + i, z, S('red_mushroom_block', up=True, down=False, north=True, south=True, east=True, west=True)
                              if (x + z + i) % 5 else S('mushroom_stem', up=True, down=True, north=True, south=True, east=True, west=True))
    else:
        F.cone(p, c, c, r, top + 1, roof)
    # 家具(内の四角)
    lo, hi = c - (r - 2), c + (r - 2)
    for f in range(floors):
        y = f * L.STORY + 1
        role = ['living', 'bedroom', 'study'][min(f, 2)] if floors > 1 else 'bedroom'
        keep = L.STORY
        try:
            L.STORY = y - 1
            L.furnish(p, L.Spec(wood='spruce'), role, 1, lo, lo, hi, hi)
        finally:
            L.STORY = keep
    return p


def house_of(style, name, W, D, seed, floors=2):
    if style == 'timber':
        return timber_house(name, W, D, seed, floors=floors, roof=['teal', 'dark', 'brown'][seed % 3])
    if style == 'jetty':
        return jetty_house(name, W, D, seed)
    if style == 'stone':
        return stone_house(name, W, D, seed)
    if style == 'cabin':
        return cabin(name, W, D, seed)
    if style == 'tower':
        return round_house(name, seed, r=4, floors=2, wall='stone', roof='teal')
    return round_house(name, seed, r=4, floors=1, wall='stump')


def district(u, v):
    """地区の型(主と混ぜる型)。巨木の裾 = 切り株、外れ = 塔と石、北の通り = 木組み、市場の脇 = 張り出し、南の路地 = 丸太小屋。"""
    if v < -30:
        return ['stump', 'tower']
    if abs(u) >= 60:
        return ['tower', 'stone']
    if v < 0:
        return ['timber', 'stone']
    if v < 34:
        return ['jetty', 'timber']
    if v < 56:
        return ['cabin', 'stump']
    return ['stone', 'jetty']


# ---- 施設

def find(p, cells, y=1):
    return RN.find_spot(p, cells)


def guild(name=NAME + '_guild', npc='yunis', roof='teal', kw=None):
    """冒険者ギルド(受付ユニス)。2 階建ての木組みの館、1 階 = 受付の台・依頼の掲示(本棚と書見台)・待合の長椅子、2 階 = 書庫と寝室。正面に青と金の垂れ幕。"""
    W, D = 16, 13
    p, sp = L.house(name, W=W, D=D, floors=2, seed=61, roof=roof, chimney='left', rooms=[['none'], ['study', 'bedroom']],
                    **(kw or dict(FOREST, timber='dark_oak', plaster='smooth_sandstone')))
    zc = 6
    for x in range(1, W - 1):
        if x == W - 3:
            p.keep.add((x, 1, zc))
            p.keep.add((x, 2, zc))
            continue
        p.put(x, 1, zc, L.counter('dark_oak', 'north', 'spruce_planks', 1 + x % 3), force=True)
    p.spot(npc, W // 2 - 2, 1, zc + 1, 180.0)
    for x in range(1, W - 1):
        if p.free(x, 1, D - 2):
            p.put(x, 1, D - 2, S('bookshelf') if x % 3 else S('lectern', facing='north', has_book=False, powered=False))
    for (x, z, f) in ((1, 2, 'east'), (1, 3, 'east'), (W - 2, 2, 'west'), (W - 2, 3, 'west')):
        p.put(x, 1, z, L.bench('spruce', f))
    for x in (3, W - 4):
        p.put(x, 1, 3, L.table('spruce'))
        F.put_on(p, x, 2, 3, L.cup('wood', 'north', 2))
    p.rooms.append(('guild', 1, 1, W - 2, zc, 1))
    for x in (2, 5, W - 6, W - 3):
        for y in (5, 6, 7):
            p.st.set(x, y, -1, S('blue_wool') if y > 5 else S('yellow_wool'))
    return p


def inn(name=NAME + '_inn', npc='elsa', roof='brown', kw=None, card=True):
    """宿(女将エルサ)。3 階建て。1 階 = 酒場(台・卓・札遊びの卓の場所は空ける)、2・3 階 = 客室。"""
    W, D = 15, 15
    p, sp = L.house(name, W=W, D=D, floors=3, seed=62, roof=roof, chimney='left', rooms=[['none'], ['bedroom', 'bedroom'], ['bedroom', 'study']],
                    **(kw or dict(FOREST, timber='spruce', plaster='white_terracotta', stone='stone_bricks')))
    # 札遊びの卓(Java が置く)と敷物の場所: 型の中の (x, z) は置く時に回すので、ここでは宿の箱 (−22..−8, −22..−8)・南向きから逆算する
    for u in range(CARD[0], CARD[2] + 1) if card else ():
        for v in range(CARD[1], CARD[3] + 1):
            x, z = -8 - u, -8 - v
            p.keep.add((x, 1, z))
            p.keep.add((x, 2, z))
    zc = 4
    for x in range(1, 7):
        p.put(x, 1, zc, L.counter('spruce', 'north', 'spruce_planks', 1 + x % 3), force=True)
    p.keep.add((7, 1, zc))
    p.spot(npc, 3, 1, zc + 1, 180.0)
    for x in range(1, 7):
        if p.free(x, 1, zc + 2):
            p.put(x, 1, zc + 2, S('barrel', facing='north', open=False) if x % 2 else L.shelf('spruce', 'north'))
    for (cx, cz) in ((10, 3), (12, 6)):
        if p.free(cx, 1, cz):
            p.put(cx, 1, cz, L.table('spruce'))
            F.put_on(p, cx, 2, cz, L.cup('wood', 'north', 2))
            for (dx, dz, f) in ((-1, 0, 'east'), (1, 0, 'west'), (0, 1, 'north')):
                p.put(cx + dx, 1, cz + dz, L.chair('spruce', f, 'red'))
    p.rooms.append(('tavern', 1, 1, W - 2, 6, 1))
    F.sign_bracket(p, W - 3, 5, 0, S('barrel', facing='up', open=False), 'north')
    return p


def bank(name=NAME + '_bank', npc='iris', kw=None):
    """銀行(イリス)。石の 2 階建て、1 階 = 窓口の台と金の塊の棚、2 階 = 書斎と寝室。"""
    W, D = 13, 11
    p, sp = L.house(name, W=W, D=D, floors=2, seed=63, roof='slate', chimney='right', rooms=[['none'], ['study', 'bedroom']],
                    **(kw or dict(FOREST, upper='stone', stone='stone_bricks', stone2='polished_andesite', porch=True)))
    zc = 5
    for x in range(1, W - 1):
        if x == W - 3:
            p.keep.add((x, 1, zc))
            p.keep.add((x, 2, zc))
            continue
        p.put(x, 1, zc, L.counter('dark_oak', 'north', 'smooth_stone', 1 + x % 3), force=True)
    p.spot(npc, W // 2, 1, zc + 1, 180.0)
    for x in range(1, W - 1):
        if p.free(x, 1, D - 2):
            p.put(x, 1, D - 2, S('gold_block') if x % 3 == 0 else S('iron_block') if x % 3 == 1 else L.shelf('dark_oak', 'north'))
    for (x, z, f) in ((2, 2, 'east'), (W - 3, 2, 'west')):
        p.put(x, 1, z, L.bench('spruce', f))
    p.rooms.append(('bank', 1, 1, W - 2, D - 2, 1))
    F.sign_bracket(p, 2, 5, 0, S('gold_block'), 'north')
    return p


def shop():
    p, sp = F.shop(NAME + '_shop', 'faro', 12, 10, 'teal', ('green', 'white'), 'general', plaster='smooth_sandstone', base='stone', timber='dark_oak',
                   jetty=False, seed=64, symbol=S('barrel', facing='up', open=False))
    return p


def smithy():
    p, sp = F.smith(name=NAME + '_smithy', npc='bran', timber='dark_oak', plaster='white_terracotta', roof='slate', shed='deepslate_tile_stairs',
                    post='dark_oak', stone2='mossy_cobblestone', seed=65)
    p.W = sp.W + 8
    return p


def market_hall(name, stalls, roof='teal'):
    """屋根付きの市場(柱と梁と青緑の切妻、中に売り台 2 つずつの売り場)。stalls = [(人, 品の印, 品)]。正面(北)と背面を開ける。"""
    W, D = 13, 17
    p = L.Plan(name, W, D)
    p.rnd = random.Random(name)
    for x in range(W):
        for z in range(D):
            p.set(x, 0, z, S('stone_bricks') if (x + z) % 3 else S('mossy_stone_bricks'))
    for x in (0, 6, W - 1):
        for z in (0, 8, D - 1):
            for y in range(1, 6):
                p.set(x, y, z, L.log('dark_oak'))
                p.used.add((x, y, z))
    for x in range(W):
        for z in (0, D - 1):
            p.set(x, 6, z, L.log('dark_oak', 'x'))
    for z in range(D):
        for x in (0, W - 1):
            p.set(x, 6, z, L.log('dark_oak', 'z'))
    F.gable(p, 0, 0, W - 1, D - 1, 7, roof, 'z', fill=S('smooth_sandstone'))
    # 売り場(東西の壁際に 2 つずつ。台は通路へ向き、人は台の奥)
    places = [(1, 2, 'east'), (W - 4, 2, 'west'), (1, 10, 'east'), (W - 4, 10, 'west')]
    for (npc, symbol, goods), (x0, z0, face) in zip(stalls, places):
        cx = x0 + (2 if face == 'east' else 0)       # 台の列(通路の側)
        for z in range(z0, z0 + 4):
            p.put(cx, 1, z, L.counter('spruce', face, 'spruce_planks', 1 + z % 3), force=True)
        for i, z in enumerate((z0, z0 + 3)):
            F.put_on(p, cx, 2, z, goods[i % len(goods)])
        bx = x0 if face == 'east' else x0 + 2       # 奥の壁際の棚
        for z in range(z0, z0 + 4):
            if p.free(bx, 1, z) and z != z0 + 1:
                p.put(bx, 1, z, S('barrel', facing='up', open=False) if z % 2 else symbol)
        sx = x0 + 1
        p.spot(npc, sx, 1, z0 + 1, -90.0 if face == 'west' else 90.0)
        # 売り場の上の色の布
        for z in range(z0, z0 + 4):
            p.set(cx, 4, z, S(['red', 'white', 'yellow', 'white'][z % 4] + '_wool'))
    for z in range(1, D - 1, 4):
        p.set(6, 5, z, L.lantern(True))
    p.rooms.append(('market', 1, 1, W - 2, D - 2, 1))
    return p


def appraiser(name=NAME + '_appraiser', npc='viktor', roof='teal'):
    """鑑定所(ヴィクトル)。石の円い塔(2 階)の 1 階に鑑定の台と紫水晶。"""
    p = round_house(name, 71, r=5, floors=2, wall='stone', roof=roof)
    c = 5
    for x in range(c - 2, c + 3):
        p.put(x, 1, c + 1, L.counter('dark_oak', 'north', 'andesite', 1 + x % 3), force=True)
    p.spot(npc, c, 1, c + 2, 180.0)
    for (x, z) in ((c - 3, c + 2), (c + 3, c + 2)):
        p.put(x, 1, z, S('amethyst_block'), force=True)
        F.put_on(p, x, 2, z, S('amethyst_cluster', facing='up', waterlogged=False))
    p.rooms.append(('appraiser', c - 3, c - 3, c + 3, c + 3, 1))
    F.sign_bracket(p, c + 2, 5, 0, S('amethyst_block'), 'north')
    return p


# ---- 区割り

def layout():
    pl = []

    def add(bid, plan, u0, v0, facing, kind='house', style=None):
        pl.append(Placed(bid, plan, u0, v0, facing, kind, style))

    add('inn', inn(), -22, -22, 'south', 'facility')
    add('guild', guild(), 8, -20, 'south', 'facility')
    add('shop', shop(), 8, 8, 'north', 'facility')
    add('bank', bank(), -21, 8, 'north', 'facility')
    add('smithy', smithy(), -42, 8, 'north', 'facility')
    add('market_w', market_hall(NAME + '_market_w', [('galen', S('anvil', facing='north'), [S('lightning_rod', facing='up', powered=False, waterlogged=False)]),
                                                     ('berta', S('iron_block'), [S('iron_trapdoor', facing='north', half='bottom', open=False, powered=False,
                                                                                         waterlogged=False)])]), -17, 22, 'north', 'facility')
    add('market_e', market_hall(NAME + '_market_e', [('neri', S('brewing_stand', has_bottle_0=True, has_bottle_1=True, has_bottle_2=False),
                                                      [L.jam('north', 3)]),
                                                     ('oska', S('bookshelf'), [L.books('north', 2, 7)]),
                                                     ('fenna', S('gold_block'), [L.books('north', 1, 3)])]), 5, 22, 'north', 'facility')   # 交易場の係(2026-11-20)
    add('appraiser', appraiser(), 6, 50, 'west', 'facility')
    boxes = [p.box for p in pl]
    n = [0]

    def free_box(b, margin=1):
        u0, v0, u1, v1 = b
        for (a0, b0, a1, b1) in boxes:
            if u0 - margin <= a1 and u1 + margin >= a0 and v0 - margin <= b1 and v1 + margin >= b0:
                return False
        for u in range(u0, u1 + 1):
            for v in range(v0, v1 + 1):
                if kind_at(u, v) != 'grass' or math.hypot(u, v) > BUILD_R or in_tree(u, v):
                    return False
        return True

    def row(alongU, frm, to, f0, f1, facing, salt, dense=False):
        """通りに面した家並み(間口 7〜10、2 マスあける)。f0..f1 = 奥行き(正面の軸と直角)。
        dense = 中心の通りの家並み(依頼者の決定 2026-11-13: 間口の狭い 2〜3 階の家を連ね、正面をほぼ途切れなく。家の間は 1 マス)。"""
        rnd = random.Random(salt)
        p = frm
        gap = 1 if dense else 2
        while p <= to - 6:
            style_pair = district(p if alongU else (f0 + f1) // 2, (f0 + f1) // 2 if alongU else p)
            st = style_pair[1] if rnd.random() < 0.3 else style_pair[0]
            if dense and st in ('tower', 'stump', 'cabin'):
                st = ['timber', 'jetty', 'stone'][rnd.randint(0, 2)]
            if st in ('tower', 'stump'):
                w = 9
                d = 9
            else:
                w = rnd.randint(6, 8) if dense else rnd.randint(7, 10)
                d = min(f1 - f0 + 1, rnd.randint(8, 10))
            if alongU:
                b = (p, f1 - d + 1, p + w - 1, f1) if facing == 'south' else (p, f0, p + w - 1, f0 + d - 1)
            else:
                b = (f1 - d + 1, p, f1, p + w - 1) if facing == 'east' else (f0, p, f0 + d - 1, p + w - 1)
            if free_box(b):
                seed = salt * 100 + n[0]
                W_, D_ = (w, d) if alongU else (w, d)
                plan = house_of(st, NAME + '_h%d' % n[0], W_, D_, seed, 3 if dense and rnd.random() < 0.35 else 2)
                u0, v0 = b[0], b[1]
                pp = Placed('h%d' % n[0], plan, u0, v0, facing, 'house', st)
                if free_box(pp.box):
                    pl.append(pp)
                    boxes.append(pp.box)
                    n[0] += 1
                    p += w + gap
                    continue
            p += 1 if dense else 3

    # 大通りの北と南(正面は通り)
    row(True, -80, -26, -16, -6, 'south', 1, True)
    row(True, 26, 80, -16, -6, 'south', 2, True)
    row(True, -80, -44, 6, 16, 'north', 3, True)
    row(True, 26, 80, 6, 16, 'north', 4, True)
    # 環の通り(v = ±36)の両側
    for k, rv in enumerate(RING_V):
        row(True, -76, -8, rv - LANE - 10, rv - LANE - 2, 'south', 10 + k)
        row(True, 8, 76, rv - LANE - 10, rv - LANE - 2, 'south', 12 + k)
        row(True, -76, -8, rv + LANE + 2, rv + LANE + 10, 'north', 14 + k)
        row(True, 8, 76, rv + LANE + 2, rv + LANE + 10, 'north', 16 + k)
    # 市場通り(南)の両側の家並み
    row(False, 50, 80, -16, -6, 'east', 20, True)
    row(False, 50, 80, 6, 16, 'west', 21, True)
    # 南北の環の通り(u = ±46)の両側
    for k, ru in enumerate(RING_U):
        row(False, -70, 70, ru - LANE - 10, ru - LANE - 2, 'east', 30 + k)
        row(False, -70, 70, ru + LANE + 2, ru + LANE + 10, 'west', 32 + k)
    return pl


# ---- 地面

def lamp(g, u, v):
    g.set(u, 1, v, S('mossy_cobblestone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    g.set(u, 2, v, L.fence('dark_oak_fence'))
    g.set(u, 3, v, L.fence('dark_oak_fence'))
    g.set(u, 4, v, L.lantern(False))


def build_ground(placed):
    g = Stamp(NAME + '_ground')
    rnd = random.Random(SEED)
    kinds = {}
    busy = T.blocked(placed)
    for u in range(-RAD, RAD + 1):
        for v in range(-RAD, RAD + 1):
            k = kind_at(u, v)
            if k is None or (math.hypot(u, v) >= HEDGE and k == 'grass'):
                continue
            if in_tree(u, v) and k == 'grass':
                continue
            kinds[(u, v)] = k
            q = rnd.random()
            if k == 'plaza':
                d = math.hypot(u, v)
                ring = abs(d - 6) < 0.6 or abs(d - 10.5) < 0.6
                g.set(u, 0, v, S('mossy_stone_bricks') if ring else S(['stone_bricks', 'cobblestone', 'mossy_cobblestone', 'stone_bricks'][(u * 7 + v * 3) % 4]))
            elif k in ('main', 'approach'):
                curb = (abs(v) == AVE and k == 'main' and abs(u) > AVE) or (abs(u) == AVE and abs(v) > AVE)
                g.set(u, 0, v, S('mossy_cobblestone') if curb else S(['stone_bricks', 'cobblestone', 'gravel', 'mossy_stone_bricks', 'cobblestone'][int(q * 5)]))
            elif k == 'lane':
                g.set(u, 0, v, S(['dirt_path', 'dirt_path', 'coarse_dirt', 'gravel', 'moss_block'][int(q * 5)]))
            else:
                g.set(u, 0, v, S('grass_block', snowy=False) if q > 0.08 else S(['moss_block', 'podzol', 'rooted_dirt', 'coarse_dirt'][int(q * 50) % 4]))
    # 広場: 真ん中は空け(転移地点)、半径 8 の花壇の輪(四方の口は空ける)、長椅子、灯り
    for u in range(-9, 10):
        for v in range(-9, 10):
            d = math.hypot(u, v)
            if 7.6 < d < 8.6 and abs(u) > AVE + 1 and abs(v) > AVE + 1:
                g.set(u, 1, v, S('flowering_azalea_leaves', distance=1, persistent=True, waterlogged=False) if (u + v) % 3 else S('azalea_leaves', distance=1, persistent=True, waterlogged=False))
                busy.add((u, v))
    for (u, v, f) in ((-6, -6, 'south'), (6, -6, 'south'), (-6, 6, 'north'), (6, 6, 'north')):
        g.set(u, 1, v, L.bench('dark_oak', f))
    for (u, v) in ((-11, -5), (11, -5), (-11, 5), (11, 5), (-5, -11), (5, -11), (-5, 11), (5, 11)):
        lamp(g, u, v)
        busy.add((u, v))
    # 通りの灯り(縁、10 おき)
    for t in range(18, 84, 10):
        for s in (-1, 1):
            for (u, v) in ((t * s, AVE + 1), (t * s, -AVE - 1), (AVE + 1, t), (-AVE - 1, t)):
                if kinds.get((u, v)) == 'grass' and (u, v) not in busy and math.hypot(u, v) < HEDGE - 2:
                    lamp(g, u, v)
                    busy.add((u, v))
    for (u, v), k in list(kinds.items()):
        if k == 'lane' and (u % 12 == 0 or v % 12 == 0):
            for (du, dv) in ((LANE + 1, 0), (-LANE - 1, 0), (0, LANE + 1), (0, -LANE - 1)):
                uu, vv = u + du, v + dv
                if kinds.get((uu, vv)) == 'grass' and (uu, vv) not in busy and (u % 24 == 0 or v % 24 == 0):
                    lamp(g, uu, vv)
                    busy.add((uu, vv))
    # 裏庭(家の裏): 畑か、薪の山と干し草と堆肥箱(依頼者の指示 2026-11-13「通りと裏庭の物」)
    for p in placed:
        if p.kind != 'house':
            continue
        u0, v0, u1, v1 = p.box
        back = {'north': (0, 1), 'south': (0, -1), 'east': (-1, 0), 'west': (1, 0)}[p.facing]
        cu = (u0 + u1) // 2 + back[0] * ((u1 - u0) // 2 + 4)
        cv = (v0 + v1) // 2 + back[1] * ((v1 - v0) // 2 + 4)
        if not all(kinds.get((cu + du, cv + dv)) == 'grass' and (cu + du, cv + dv) not in busy for du in range(-2, 3) for dv in range(-2, 3)):
            continue
        if rnd.random() < 0.5:
            T.garden(g, cu, cv, rnd)
        else:
            for du in (-1, 0, 1):
                for y in (1, 2):
                    g.set(cu + du, y, cv, L.log('spruce', 'x'))
            g.set(cu - 2, 1, cv + 1, S('hay_block', axis='y'))
            g.set(cu + 2, 1, cv + 1, S('composter', level=rnd.randint(0, 7)))
            g.set(cu, 1, cv + 2, S('barrel', facing='up', open=False))
        for du in range(-2, 3):
            for dv in range(-2, 3):
                busy.add((cu + du, cv + dv))
    # 庭木と草花(空いた草地)
    for (u, v), k in list(kinds.items()):
        if k != 'grass' or (u, v) in busy:
            continue
        q = rnd.random()
        if q < 0.006 and all(kinds.get((u + du, v + dv)) == 'grass' and (u + du, v + dv) not in busy for du in range(-2, 3) for dv in range(-2, 3)):
            T.tree(g, u, v, rnd.choice(['oak', 'dark_oak', 'birch']), rnd)
            for du in range(-2, 3):
                for dv in range(-2, 3):
                    busy.add((u + du, v + dv))
        elif q < 0.10:
            g.set(u, 1, v, S('short_grass'))
        elif q < 0.14:
            g.set(u, 1, v, S(rnd.choice(['allium', 'lily_of_the_valley', 'oxeye_daisy', 'cornflower', 'fern', 'brown_mushroom'])))
    return g, kinds


def walkable_check(world, placed, kinds):
    def solid(s):
        if s is None or s == AIR:
            return False
        b = s.split('[')[0].split(':')[-1]
        if any(k in b for k in ('carpet', 'flower', 'tulip', 'poppy', 'daisy', 'orchid', 'allium', 'bluet', 'cornflower', 'lily_of', 'dandelion',
                                'short_grass', 'fern', 'mushroom', 'pressure_plate', 'rail', 'torch', 'vine', 'ladder')) and 'block' not in b:
            return False
        return not (b.endswith('_door') or b.endswith('fence_gate'))

    def stand(u, y, v):
        below = world.get((u, y - 1, v))
        if below is None and y == 1 and (u, v) in kinds:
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
                if n in seen or abs(n[0]) > 86 or abs(n[2]) > 86 or n[1] < 0 or n[1] > 20:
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
    n = 2 * RAD + 1
    im = Image.new('RGB', (n * s, n * s), (50, 90, 50))
    d = ImageDraw.Draw(im)
    col = {'plaza': (200, 200, 190), 'main': (170, 165, 155), 'approach': (185, 175, 160), 'lane': (175, 150, 105), 'grass': (90, 145, 75)}
    for (u, v), k in kinds.items():
        d.rectangle([(u + RAD) * s, (v + RAD) * s, (u + RAD + 1) * s - 1, (v + RAD + 1) * s - 1], fill=col.get(k, (0, 0, 0)))
    d.ellipse([(TREE[0] - TREE_R + RAD) * s, (TREE[1] - TREE_R + RAD) * s, (TREE[0] + TREE_R + RAD) * s, (TREE[1] + TREE_R + RAD) * s], outline=(30, 60, 20), width=3)
    for p in placed:
        u0, v0, u1, v1 = p.box
        c = (210, 120, 60) if p.kind == 'facility' else (190, 160, 120)
        d.rectangle([(u0 + RAD) * s, (v0 + RAD) * s, (u1 + RAD + 1) * s - 1, (v1 + RAD + 1) * s - 1], fill=c, outline=(40, 30, 20))
        d.text(((u0 + RAD) * s + 2, (v0 + RAD) * s + 2), p.id, fill=(0, 0, 0))
    im.save(out)


def main():
    fast = '--fast' in sys.argv
    placed = layout()
    for i, a in enumerate(placed):
        for b in placed[i + 1:]:
            (a0, b0, a1, b1), (c0, d0, c1, d1) = a.box, b.box
            if a0 <= c1 and a1 >= c0 and b0 <= d1 and b1 >= d0:
                raise SystemExit(f'重なり: {a.id} {a.box} と {b.id} {b.box}')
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
    plan_image(placed, kinds, os.path.join(PREVIEW, 'silvara2_plan.png'))
    if not fast:
        R.render(world, os.path.join(PREVIEW, 'silvara2_iso_se.png'), yaw=0, scale=4)
        R.render({k: v for k, v in world.items() if abs(k[0]) <= 26 and -26 <= k[2] <= 30}, os.path.join(PREVIEW, 'silvara2_square.png'), yaw=0, scale=9)
    houses = [p for p in placed if p.kind == 'house']
    print(len(placed), 'buildings', len(houses), 'houses', sorted({p.style for p in houses}), len(bad), 'problems')


if __name__ == '__main__':
    main()
