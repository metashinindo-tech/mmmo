#!/usr/bin/env python3
"""リーフェの村の建物の作り直し(依頼者の指示 2026-11-18「最初の町と同じ作り方: 全部の建物の内装・照明・NPC は建物の中。施設はそれと分かるように」)。
建物の外形は前の型(tools/gen_builds.py の参考画像の写し)のまま使い、中を作る:
  前の型には、2 つ目の階の壁を組む時の土台の石が 1 階の中を埋めていた物がある(漁師の家は 1 階が石で埋まり、戸も消えていた)。
  その石を抜いて壁と戸を戻し、階段・家具・灯り・人の立つ所を足す。施設は戸の脇の看板(腕木と鎖の先の印)と店先の品で分かるようにする。
地面・道・広場・海・桟橋は今のまま Java(world/LeafeVillages)。ここで書くのは建物の型(回し済み)と飾りの型と一覧(TownPlan と同じ形)。
  src/main/resources/mmmo_stamps/<村>_<建物>.stamp、<村>_ground.stamp、<村>.json
座標: u = 東、v = 南(村の中心から)、y = 村の地面(site の y)からの高さ。
使い方: python3 tools/gen_villages.py <村>...(今は shiosaki = V1 岬の漁村)
"""
import json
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

PREVIEW = T.PREVIEW
SEA = 62


def plan_of(st, W, D, name):
    p = L.Plan(name, W, D)
    p.st = st
    p.rnd = random.Random(name)
    return p


def clear(p, x0, y0, z0, x1, y1, z1):
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                p.set(x, y, z, AIR)


def furnish_at(p, role, y, x0, z0, x1, z1, wood='spruce'):
    """town1_lib.furnish を床の高さ y で使う(階の高さが 4 でない型のため)。"""
    sp = L.Spec(wood=wood)
    keep = L.STORY
    try:
        L.STORY = y - 1
        L.furnish(p, sp, role, 1, x0, z0, x1, z1)
    finally:
        L.STORY = keep


def stair_up(p, x0, z, y_low, y_high, facing='east', rail_z=None, wood='spruce'):
    """床 y_low から床 y_high へ上がる真っ直ぐの階段(x0 から facing の向き)。上の床に穴と手すり。"""
    dx = 1 if facing == 'east' else -1
    n = y_high - y_low
    for i in range(n):
        x = x0 + dx * i
        p.set(x, y_low + 1 + i, z, stairs(wood + '_stairs', facing))
        p.used.add((x, y_low + 1 + i, z))
        for yy in range(y_low + 2 + i, y_high + 3):
            if yy <= y_high and p.get(x, yy, z) not in (None, AIR):
                p.set(x, yy, z, AIR)
            p.keep.add((x, yy, z))
    # 上り口と降り口
    p.keep.add((x0 - dx, y_low + 1, z))
    p.keep.add((x0 - dx, y_low + 2, z))
    xe = x0 + dx * n
    p.keep.add((xe, y_high + 1, z))
    p.keep.add((xe, y_high + 2, z))
    if rail_z is not None:
        for i in range(n - 1):
            x = x0 + dx * i
            if p.get(x, y_high + 1, rail_z) in (None, AIR):
                p.set(x, y_high + 1, rail_z, L.fence(wood + '_fence', east=True, west=True))
                p.used.add((x, y_high + 1, rail_z))


def sign(p, x, y, z, symbol, out='north'):
    F.sign_bracket(p, x, y, z, symbol, out)


def find_spot(p, cells, y):
    for (x, z) in cells:
        if p.free(x, y, z) and p.free(x, y + 1, z) and p.get(x, y - 1, z) not in (None, AIR):
            if any(p.free(x + dx, y, z + dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                return x, z
    raise SystemExit(f'{p.st.name}: 人の立つ所が無い')


class Placed:
    """前の型の置き方(Java の Stamps.Placed と同じ: 型の原点を (u, y, v) に置き、時計回りに rot 回す)。"""

    def __init__(self, bid, plan, u, y, v, rot, kind='house'):
        self.id, self.plan, self.u, self.y, self.v, self.rot, self.kind = bid, plan, u, y, v, rot, kind

    def world(self, x, z):
        a, b = x, z
        for _ in range(self.rot):
            a, b = -b, a
        return self.u + a, self.v + b

    def stamp(self, prefix):
        st = Stamp(prefix + '_' + self.id)
        st.paste(self.plan.st, self.u, self.y, self.v, self.rot)
        return st


# ---- V1 岬の漁村シオサキ(参考 0737)

def shiosaki_house():
    """網元のうみの家(岩の小山の上の漁師の家)。1 階 = 網元の店(売り台・魚の樽・干した昆布)、2 階 = 住まい。右の甲板に網と樽。"""
    st = B.fisher_house()
    p = plan_of(st, 14, 14, 'shiosaki_house')
    # 2 階の壁の土台の石が 1 階を埋めていたので抜き、1 階の壁と戸を戻す(外の 1 周の石も抜く)
    clear(p, -1, 6, -1, 14, 9, 14)
    B.frame_walls(st, 0, 0, 13, 13, 5, 9, S('smooth_sandstone'), B.POST, floor_h=5, base=S('spruce_planks'), window=S('glass_pane'), door_x=5)
    p.doors.append((5, 0, 'north'))
    for z in (1, 2):
        p.reserve(5, 6, z)
    # 階段(奥の壁沿い、西から東へ。1 階の床 5 → 2 階の床 10)
    stair_up(p, 2, 12, 5, 10, 'east', rail_z=11)
    # 1 階 = 店: 売り台(戸から 4 奥、真ん中を開ける)、網元は台の奥
    zc = 5
    for x in range(1, 13):
        if x == 9:
            p.keep.add((x, 6, zc))
            p.keep.add((x, 7, zc))
            continue
        p.put(x, 6, zc, L.counter('spruce', 'north', 'spruce_planks', 1 + x % 3), force=True)
    p.spot('umi', 5, 6, zc + 1, 180.0)
    for (x, z, s) in ((1, 1, S('barrel', facing='up', open=False)), (1, 2, S('barrel', facing='up', open=False)), (12, 1, S('dried_kelp_block')),
                      (12, 2, S('dried_kelp_block')), (2, 1, S('water_cauldron', level=3)), (11, 1, S('barrel', facing='up', open=False))):
        p.put(x, 6, z, s)
    for x in (3, 4, 7):
        F.put_on(p, x, 7, zc, L.plate('white', 'north', 2) if x != 4 else L.cup('wood', 'north', 2))
    furnish_at(p, 'storage', 6, 1, zc + 2, 12, 10)
    p.rooms.append(('shop', 1, 1, 12, zc, 6))
    # 2 階 = 住まい(寝室と居間)
    furnish_at(p, 'bedroom', 11, 0, 0, 6, 10)
    furnish_at(p, 'living', 11, 8, 0, 13, 10)
    # 店の印: 戸の脇の看板(樽)、甲板に網の干し台(柵に白い絨毯)と樽と干した昆布
    sign(p, 2, 9, -3, S('barrel', facing='up', open=False), 'north')
    for x in range(18, 27, 2):
        p.st.set(x, 5, 3, L.fence('spruce_fence'))
        p.st.set(x, 6, 3, S('white_carpet'))
    for (x, z, s) in ((18, 8, S('barrel', facing='up', open=False)), (19, 8, S('barrel', facing='up', open=False)), (18, 7, S('dried_kelp_block')),
                      (26, 8, S('barrel', facing='up', open=False)), (25, 0, S('dried_kelp_block')), (26, 0, S('hay_block', axis='y'))):
        p.st.set(x, 5, z, s)
    return p


def shiosaki_hut(name, npc=None, seed=0, shell='fisher_hut', shop=False):
    """杭の上の漁師の小屋(1 部屋: 寝台・食卓・樽・干した昆布)。shop = 食卓の代わりに売り台(主は台の奥)と戸の脇の看板。"""
    st = B.reed_hut(shell)
    p = plan_of(st, 7, 7, 'shiosaki_' + name)
    p.rnd = random.Random(name + str(seed))
    p.doors.append((3, 0, 'north'))
    p.reserve(3, 2, 1)
    p.reserve(3, 2, 2)
    # 寝台(奥の左)、樽と昆布(右)、食卓(真ん中の右)
    p.put(1, 2, 6, L.bed('spruce', 'south', 'head', 'cyan'))
    p.put(1, 2, 5, L.bed('spruce', 'south', 'foot', 'cyan'))
    p.put(2, 2, 6, L.nightstand('spruce', 'north'))
    for (x, z, s) in ((6, 6, S('barrel', facing='up', open=False)), (6, 5, S('dried_kelp_block')), (6, 1, S('barrel', facing='up', open=False)),
                      (1, 1, S('water_cauldron', level=3))):
        p.put(x, 2, z, s)
    if shop:
        for x in (4, 5, 6):
            p.put(x, 2, 3, L.counter('spruce', 'north', 'spruce_planks', 1 + x % 3), force=True)
        F.put_on(p, 5, 3, 3, S('hay_block', axis='y'))
        p.spot(npc, 5, 2, 4, 180.0)
        sign(p, 5, 6, 0, S('barrel', facing='up', open=False), 'north')
    else:
        p.put(5, 2, 3, L.table('spruce'))
        p.put(5, 2, 4, L.chair('spruce', 'north'))
        p.put(4, 2, 3, L.chair('spruce', 'east'))
        F.put_on(p, 5, 3, 3, L.plate('white', 'north', 1))
    p.rooms.append(('hut', 1, 1, 6, 6, 2))
    if npc and npc not in p.spots:
        x, z = find_spot(p, [(2, 3), (2, 2), (4, 5), (2, 4)], 2)
        p.spot(npc, x, 2, z, 180.0)
    return p


def shiosaki():
    g = 66                          # site の y(WorldLayout.settlement("fishing"))
    out = []
    out.append(Placed('house', shiosaki_house(), 6, SEA + 1 - g, 4, 0, 'facility'))
    out.append(Placed('hut_w', shiosaki_hut('hut_w', 'kai', 1), -34, SEA + 2 - g, 14, 0, 'facility'))
    out.append(Placed('hut_s', shiosaki_hut('hut_s', None, 2), -14, SEA + 2 - g, 20, 0))
    out.append(Placed('hut_nw', shiosaki_hut('hut_nw', None, 3), -16, 0, -20, 2))   # 村の縁(半径 40)の内へ(前は半分が外で欠けていた)
    out.append(Placed('hut_n', shiosaki_hut('hut_n', None, 4), 12, 0, -30, 2))
    deco = Stamp('shiosaki_ground')
    # 広場の灯りと長椅子、干し場の先の網の干し台、道の灯り(北の道と干し場の道)
    for (u, v, f) in ((-3, -13, 'north'), (3, -19, 'south')):
        deco.set(u, 1, v, L.bench('spruce', f))
    for (u, v) in ((3, -2), (-3, -26), (3, -32), (-10, -15), (10, -17)):
        deco.set(u, 1, v, S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
        deco.set(u, 2, v, L.log('stripped_oak', 'y'))
        deco.set(u, 3, v, L.lantern(False))
    return 'shiosaki', g, out, deco


# ---- 共通: 若草色の屋根の小さな家(参考 0795。前の型 ranch_cottage_small の中を作る)

def cottage_small(name, seed=0, npc=None):
    """ranch_cottage_small(x 0〜11・z 0〜9、床 y 0 と y 5、戸は x 7)。1 階 = 台所と居間、2 階 = 寝室と書斎、奥の壁沿いの階段。"""
    W, D = 11, 9
    st = B.ranch_cottage('ranch_cottage_small', W=W, D=D)
    # 正面の妻の壁を組んだ時の土台の石(y 2〜5)が、1 階の前と戸の上半分を埋めていたので抜き、本体の壁と戸を組み直す
    for gx in (2, W - 6):
        for x in range(gx, gx + 5):
            for z in range(-1, 4):
                for y in range(1, 6):
                    if st.get(x, y, z) == B.STONE:
                        st.set(x, y, z, AIR)
    B.frame_walls(st, 0, 0, W, D, 0, 9, B.PLASTER, B.POST, floor_h=5, base=B.COB, window=S('glass_pane'), door_x=W // 2 + 2)
    p = plan_of(st, 12, 10, name)
    p.rnd = random.Random(name + str(seed))
    p.doors.append((7, 0, 'north'))
    for z in (1, 2):
        p.reserve(7, 1, z)
    p.used.update({(9, y, 7) for y in range(0, 12)})        # 煙突の柱
    stair_up(p, 1, 8, 0, 5, 'east', rail_z=7)
    furnish_at(p, 'kitchen', 1, 1, 1, 5, 7, 'oak')
    furnish_at(p, 'living', 1, 8, 1, 10, 8, 'oak')
    furnish_at(p, 'bedroom', 6, 1, 1, 5, 6, 'oak')
    furnish_at(p, 'study', 6, 7, 1, 10, 8, 'oak')
    if npc:
        x, z = find_spot(p, [(8, 2), (6, 2), (8, 3), (6, 3), (5, 2)], 1)
        p.spot(npc, x, 1, z, 180.0)
    return p


# ---- V2 灯台の村ルクセ(参考 0797)

def luxe_lighthouse():
    """灯台と岩の台の上の家(灯台守リオル)。家の 1 階 = リオルの店(売り台・灯台の油の樽・縄の代わりの鎖)、2 階 = 寝室と書斎。"""
    st = B.lighthouse()
    p = plan_of(st, 27, 7, 'luxe_lighthouse')
    p.doors.append((20, -5, 'north'))
    for z in (-4, -3):
        p.reserve(20, 14, z)
    stair_up(p, 16, 4, 13, 18, 'east', rail_z=3)
    zc = -1
    for x in range(16, 25):
        if x == 23:
            p.keep.add((x, 14, zc))
            p.keep.add((x, 15, zc))
            continue
        p.put(x, 14, zc, L.counter('dark_oak', 'north', 'spruce_planks', 1 + x % 3), force=True)
    p.spot('lior', 20, 14, zc + 1, 180.0)
    for (x, z, s2) in ((16, -4, S('barrel', facing='up', open=False)), (16, -3, S('barrel', facing='up', open=False)), (24, -4, S('sea_lantern')),
                       (24, -3, S('barrel', facing='up', open=False)), (16, -2, S('chain', axis='y', waterlogged=False))):
        p.put(x, 14, z, s2)
    for x in (17, 19, 21):
        F.put_on(p, x, 15, zc, L.lantern(False) if x == 19 else L.cup('white', 'north', 2))
    furnish_at(p, 'storage', 14, 16, zc + 2, 24, 3, 'dark_oak')
    p.rooms.append(('shop', 16, -4, 24, zc, 14))
    furnish_at(p, 'bedroom', 19, 16, -4, 19, 2, 'dark_oak')
    furnish_at(p, 'study', 19, 21, -4, 24, 2, 'dark_oak')
    # 店の印(戸の脇の看板 = 樽)
    sign(p, 17, 17, -5, S('barrel', facing='up', open=False), 'north')
    return p


def luxe():
    g = 74
    out = []
    out.append(Placed('lighthouse', luxe_lighthouse(), -9, 0, -14, 0, 'facility'))
    out.append(Placed('cottage_w', cottage_small('luxe_cottage_w', 1), -20, 0, -12, 1))
    out.append(Placed('cottage_e', cottage_small('luxe_cottage_e', 2), 18, 0, 24, 3))
    hut = shiosaki_hut('luxe_hut', 'maris', 3)
    hut.st.name = 'luxe_hut'
    # 羊飼いの小屋: 寝台の脇に羊毛と干し草
    for (x, z, s2) in ((6, 6, S('white_wool')), (6, 1, S('hay_block', axis='y'))):
        hut.st.set(x, 2, z, s2)
    out.append(Placed('hut', hut, -14, 0, 26, 0, 'facility'))
    deco = Stamp('luxe_ground')
    for (u, v) in ((3, 10), (-3, 22), (-6, 16), (3, 2), (3, -6), (-12, 16)):
        deco.set(u, 1, v, S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
        deco.set(u, 2, v, L.log('stripped_oak', 'y'))
        deco.set(u, 3, v, L.lantern(False))
    for (u, v, f) in ((4, 14, 'west'), (4, 18, 'west')):
        deco.set(u, 1, v, L.bench('spruce', f))
    return 'luxe', g, out, deco


# ---- V3 渡し場の村ワタリベ(参考 0789・0791・0761)

def fix_ground_floor(st, W, D, keep=()):
    """2 つ目の階の壁の土台の石(石煉瓦)で埋まった 1 階(y 1〜4)を抜く。壁は後で組み直す。keep = 残すマス。"""
    for x in range(-1, W + 2):
        for z in range(-1, D + 2):
            for y in range(1, 5):
                if (x, y, z) in keep:
                    continue
                if st.get(x, y, z) == B.STONE:
                    st.set(x, y, z, AIR)


def orange_house(name, seed, tall=False, roles=None, npc=None, shop=False):
    """橙の屋根の家(石の 1 階と木組みの 2 階。x 0〜11・z 0〜9、戸は x 5)。tall = 3 階。"""
    W, D = 11, 9
    st = B.orange_house('orange_house_tall' if tall else 'orange_house', W=W, D=D, tall=tall)
    chim = {(W - 2, y, D - 1): st.get(W - 2, y, D - 1) for y in range(0, 5)}
    fix_ground_floor(st, W, D)
    B.frame_walls(st, 0, 0, W, D, 0, 4, S('stone_bricks'), axis('spruce_log', 'y'), floor_h=5, base=S('cobblestone'), window=S('glass_pane'), door_x=W // 2)
    for k, v in chim.items():
        st.set(*k, v)
    p = plan_of(st, 12, 10, name)
    p.rnd = random.Random(name + str(seed))
    p.doors.append((W // 2, 0, 'north'))
    for z in (1, 2):
        p.reserve(W // 2, 1, z)
    p.used.update({(W - 2, y, D - 1) for y in range(0, 30)})
    stair_up(p, 1, D - 1, 0, 5, 'east', rail_z=D - 2)
    if tall:
        stair_up(p, 6, D - 2, 5, 9, 'east', rail_z=D - 3)
    roles = roles or [['kitchen', 'living'], ['bedroom', 'study'], ['bedroom', 'storage']]
    floors = [1, 6, 10] if tall else [1, 6]
    for i, y in enumerate(floors):
        a, b2 = roles[i]
        if a == 'teahouse':
            # 茶屋: 売り台(戸から 3 奥、右の端を開ける)と茶店の卓 2(湯のみ)、主は台の奥
            zc = 4
            for x in range(1, W):
                if x == W - 2:
                    p.keep.add((x, 1, zc))
                    p.keep.add((x, 2, zc))
                    continue
                p.put(x, 1, zc, L.counter('spruce', 'north', 'spruce_planks', 1 + x % 3), force=True)
            for x in (2, 4, 7):
                F.put_on(p, x, 2, zc, L.cup('white', 'north', 2) if x != 4 else L.jam('north', 2))
            for cx in (2, 8):
                p.put(cx, 1, 2, L.table('spruce'))
                F.put_on(p, cx, 2, 2, L.cup('white', 'north', 2))
                p.put(cx - 1, 1, 2, L.chair('spruce', 'east', 'red'))
                p.put(cx + 1, 1, 2, L.chair('spruce', 'west', 'red'))
            p.spot(npc, W // 2 - 1, 1, zc + 1, 180.0)
            furnish_at(p, 'storage', 1, 1, zc + 2, W - 1, D - 2)
            p.rooms.append(('teahouse', 1, 1, W - 1, zc, 1))
            continue
        if a == 'mill':
            continue
        furnish_at(p, a, y, 1, 1, W // 2 - 1, D - 2, 'spruce')
        furnish_at(p, b2, y, W // 2 + 1, 1, W - 1, D - 2, 'spruce')
    if npc and npc not in p.spots:
        x, z = find_spot(p, [(W // 2 + 1, 2), (W // 2 - 1, 2), (W // 2 + 2, 2), (W // 2 - 2, 3)], 1)
        p.spot(npc, x, 1, z, 180.0)
    if shop:
        sign(p, W // 2 + 2, 6, 0, S('barrel', facing='up', open=False), 'north')
        for (x, s2) in ((1, S('barrel', facing='up', open=False)), (W - 1, S('flower_pot'))):
            p.st.set(x, 1, -1, s2)
    return p


def red_mill():
    """赤い屋根の水車小屋(x 0〜13・z 0〜10、戸は x 4、川は東)。1 階 = 粉ひき(石臼・麦の袋・樽)、2 階 = 寝室と物置。"""
    W, D = 13, 10
    st = B.red_mill()
    keep = {(W + 1, 3, z) for z in range(3, 7)}
    chim = {(1, y, D - 1): st.get(1, y, D - 1) for y in range(0, 5)}
    fix_ground_floor(st, W, D, keep)
    B.frame_walls(st, 0, 0, W, D, 0, 4, S('stone_bricks'), axis('spruce_log', 'y'), floor_h=5, base=S('cobblestone'), window=S('glass_pane'), door_x=4)
    for k, v in chim.items():
        st.set(*k, v)
    p = plan_of(st, 14, 11, 'wataribe_mill')
    p.doors.append((4, 0, 'north'))
    for z in (1, 2):
        p.reserve(4, 1, z)
    p.used.update({(1, y, D - 1) for y in range(0, 30)})
    stair_up(p, 2, D - 1 - 1, 0, 5, 'east', rail_z=D - 3)
    # 石臼(水車の軸の内、東の壁際)と麦の袋と樽
    for (x, z, s2) in ((W - 1, 4, S('grindstone', face='floor', facing='east')), (W - 1, 5, S('grindstone', face='floor', facing='east')),
                       (W - 2, 4, axis('stripped_oak_log', 'x')), (W - 1, 1, S('white_wool')), (W - 2, 1, S('white_wool')), (W - 1, 2, S('hay_block', axis='y')),
                       (1, 1, S('barrel', facing='up', open=False)), (2, 1, S('barrel', facing='up', open=False)), (1, 2, S('composter', level=7)),
                       (W - 1, 8, S('white_wool')), (W - 1, 7, S('hay_block', axis='x'))):
        p.put(x, 1, z, s2)
    p.put(6, 1, 4, L.table('spruce'))
    F.put_on(p, 6, 2, 4, L.jam('north', 1))
    p.rooms.append(('mill', 1, 1, W - 1, D - 1, 1))
    furnish_at(p, 'bedroom', 6, 0, 0, 6, D - 2, 'spruce')
    furnish_at(p, 'storage', 6, 8, 0, W, D - 2, 'spruce')
    return p


def wataribe():
    g = 65
    w = 12                          # Math.round(Ferry.cu(0))。cu(−20) = 2
    out = []
    out.append(Placed('teahouse', orange_house('wataribe_teahouse', 1, roles=[['teahouse', ''], ['bedroom', 'living']], npc='kiku', shop=True),
                      w - 36, 0, -22, 1, 'facility'))
    out.append(Placed('ferryman', orange_house('wataribe_ferryman', 2, tall=True, npc='sendo'), w - 30, 0, 18, 0, 'facility'))
    out.append(Placed('mill', red_mill(), 2 - 21, 0, -28, 0, 'facility'))
    out.append(Placed('house_e', orange_house('wataribe_house_e', 3), w + 8, 0, -12, 3))   # 村の縁(半径 40)の内へ(前は半分が外で欠けていた)
    deco = Stamp('wataribe_ground')
    for (u, v) in ((-10, 0), (-10, 8), (-2, -4), (-2, 12), (-16, -12), (-16, 14)):
        deco.set(u, 1, v, S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
        deco.set(u, 2, v, L.log('stripped_oak', 'y'))
        deco.set(u, 3, v, L.lantern(False))
    return 'wataribe', g, out, deco


# ---- V4 湖の入り江の葦の村アシハラ(参考 0737 の小屋)

def ashihara():
    g = 69
    huts = [(6, -20, 3, 'kaya', True), (18, -6, 3, 'gen', False), (8, 8, 3, None, False), (20, 20, 3, None, False)]   # Reeds.HUTS
    out = []
    for i, (u, v, rot, npc, shop) in enumerate(huts):
        h = shiosaki_hut('ashihara_hut%d' % i, npc, 10 + i, shell='reed_hut', shop=shop)
        if not shop:
            for (x, z, s2) in ((6, 6, S('hay_block', axis='y')), (6, 5, S('barrel', facing='up', open=False))):
                h.st.set(x, 2, z, s2)
        out.append(Placed('hut%d' % i, h, u, 0, v, rot, 'facility' if npc else 'house'))
    deco = Stamp('ashihara_ground')
    for (u, v) in ((-14, -6), (-14, 6), (-4, -12), (-4, 12)):
        deco.set(u, 1, v, S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
        deco.set(u, 2, v, L.log('stripped_oak', 'y'))
        deco.set(u, 3, v, L.lantern(False))
    return 'ashihara', g, out, deco


# ---- V5 花畑と養蜂の村ミエル(参考 0759・0769・0768)

def bee_house(name, seed, stone=False, npc=None):
    """花柄の瓦の家(x 0〜13・z 0〜9、戸は x 6)。1 階 = 台所と居間、2 階 = 寝室と書斎。前の型は 2 階の土台の石で 1 階が埋まっていた。"""
    W, D = 13, 9
    st = B.bee_house('bee_house_stone' if stone else 'bee_house', W=W, D=D, stone=stone)
    chim = {(2, y, D - 1): st.get(2, y, D - 1) for y in range(0, 5)}
    fix_ground_floor(st, W, D)
    B.frame_walls(st, 0, 0, W, D, 0, 4, S('cobblestone') if stone else S('spruce_planks'), axis('spruce_log', 'y'), floor_h=5, base=S('cobblestone'),
                  window=S('glass_pane'), door_x=W // 2)
    for k, v in chim.items():
        st.set(*k, v)
    p = plan_of(st, 14, 10, name)
    p.rnd = random.Random(name + str(seed))
    p.doors.append((W // 2, 0, 'north'))
    for z in (1, 2):
        p.reserve(W // 2, 1, z)
    p.used.update({(2, y, D - 1) for y in range(0, 30)})
    stair_up(p, W - 6, D - 1, 0, 5, 'east', rail_z=D - 2)
    furnish_at(p, 'kitchen', 1, 1, 1, W // 2 - 1, D - 2, 'spruce')
    furnish_at(p, 'living', 1, W // 2 + 1, 1, W - 1, D - 2, 'spruce')
    furnish_at(p, 'bedroom', 6, 1, 1, W // 2 - 1, D - 2, 'spruce')
    furnish_at(p, 'study', 6, W // 2 + 1, 1, W - 1, D - 3, 'spruce')
    if npc:
        x, z = find_spot(p, [(W // 2 + 1, 2), (W // 2 - 1, 2), (W // 2 + 2, 2), (W // 2 - 2, 2), (W // 2 + 1, 3)], 1)
        p.spot(npc, x, 1, z, 180.0)
    return p


def honey_shop():
    """蜜屋メリの温室の家(石の土台の上、床 y 4 と y 9、戸は x 11・z 1、真ん中の石の柱 x 8〜10・z 5〜7)。1 階 = 蜂蜜の店、2 階 = 寝室と居間。"""
    st = B.greenhouse_house()
    W, D = 18, 14
    p = plan_of(st, 19, 15, 'miel_shop')
    p.doors.append((11, 1, 'north'))
    for z in (2, 3):
        p.reserve(11, 5, z)
    p.used.update({(x, y, z) for x in range(8, 11) for z in range(5, 8) for y in range(4, 26)})
    stair_up(p, 2, D - 2, 4, 9, 'east', rail_z=D - 3)
    zc = 4
    for x in list(range(2, 8)) + list(range(12, W - 1)):
        if x == 14:
            p.keep.add((x, 5, zc))
            p.keep.add((x, 6, zc))
            continue
        p.put(x, 5, zc, L.counter('spruce', 'north', 'birch_planks', 1 + x % 3), force=True)
    for x in (3, 5, 13, 16):
        F.put_on(p, x, 6, zc, L.jam('north', 3) if x % 2 else S('honey_block'))
    p.spot('melli', 13, 5, zc + 1, 180.0)
    for (x, z, s2) in ((2, 2, S('beehive', facing='east', honey_level=5)), (2, 3, S('honeycomb_block')), (W - 2, 2, S('honey_block')),
                       (W - 2, 3, S('beehive', facing='west', honey_level=5))):
        p.put(x, 5, z, s2)
    furnish_at(p, 'storage', 5, 2, zc + 4, 7, D - 3, 'spruce')
    p.rooms.append(('shop', 2, 2, W - 2, zc, 5))
    furnish_at(p, 'bedroom', 10, 2, 2, 7, D - 4, 'spruce')
    furnish_at(p, 'living', 10, 11, 2, W - 2, D - 2, 'spruce')
    sign(p, 16, 8, 1, S('honeycomb_block'), 'north')
    return p


def miel():
    g = 85
    out = []
    out.append(Placed('shop', honey_shop(), 10, 0, -16, 2, 'facility'))
    out.append(Placed('house_w', bee_house('miel_house_w', 1, npc='bern'), -18, 0, -4, 1, 'facility'))
    out.append(Placed('house_e', bee_house('miel_house_e', 2, stone=True), 22, 0, 12, 3))
    out.append(Placed('house_s', bee_house('miel_house_s', 3), -6, 0, 22, 0))
    deco = Stamp('miel_ground')
    for (u, v) in ((4, 4), (-4, 12), (4, 12), (-4, -4)):
        deco.set(u, 1, v, S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
        deco.set(u, 2, v, L.log('stripped_oak', 'y'))
        deco.set(u, 3, v, L.lantern(False))
    return 'miel', g, out, deco


VILLAGES = {'shiosaki': shiosaki, 'luxe': luxe, 'wataribe': wataribe, 'ashihara': ashihara, 'miel': miel}


def write(name, g, placed, deco):
    for p in placed:
        I.dress_rooms(p.plan)   # 施設の内装(依頼者の指示 2026-12-08「他の地域にも作ろう」)
        L.light_rooms(p.plan)
    for f in os.listdir(OUT):
        if f.startswith(name + '_') and f.endswith('.stamp'):
            os.remove(os.path.join(OUT, f))
    deco.export((0, 0, 0))
    meta = {'version': 1, 'ground': name + '_ground', 'buildings': []}
    world = dict(deco.v)
    bad = []
    for p in placed:
        st = p.stamp(name)
        st.export((0, 0, 0))
        world.update(st.v)
        xs = [k[0] for k in st.v]
        zs = [k[2] for k in st.v]
        ys = [k[1] for k in st.v]
        spots = {}
        for n, (x, y, z, yaw) in p.plan.spots.items():
            u, v = p.world(x, z)
            spots[n] = [u, y + p.y, v, T.yaw_rot(yaw, p.rot)]
            if not (p.plan.free(x, y, z) or (x, y, z) in p.plan.keep) or p.plan.get(x, y - 1, z) in (None, AIR):
                bad.append(f'{p.id}:{n} の立つ所')
        doors = []
        for (x, z, fc) in p.plan.doors:
            u, v = p.world(x, z)
            du, dv = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[T.rotate_dir(fc, p.rot)]
            doors.append([u, v, u + du, v + dv])
        rooms = []
        for (role, x0, z0, x1, z1, y) in p.plan.rooms:
            a, b = p.world(x0, z0), p.world(x1, z1)
            rooms.append([role, min(a[0], b[0]), min(a[1], b[1]), max(a[0], b[0]), max(a[1], b[1]), y + p.y])
        meta['buildings'].append({'id': p.id, 'stamp': name + '_' + p.id, 'kind': p.kind, 'box': [min(xs), min(zs), max(xs), max(zs)],
                                  'top': max(ys), 'base': p.y, 'facing': T.rotate_dir('north', p.rot), 'doors': doors, 'spots': spots, 'rooms': rooms,
                                  'sale': False})
    with open(os.path.join(OUT, name + '.json'), 'w', encoding='utf-8') as f:
        json.dump(meta, f, ensure_ascii=False, indent=1)
    return world, bad


def main():
    names = [a for a in sys.argv[1:] if not a.startswith('--')] or list(VILLAGES)
    for n in names:
        name, g, placed, deco = VILLAGES[n]()
        world, bad = write(name, g, placed, deco)
        for b in bad:
            print('!!', b)
        if '--fast' not in sys.argv:
            imgs = []
            for p in placed:
                v = {}
                for (x, y, z), s in p.plan.st.v.items():
                    v[(x, y, z)] = s
                imgs.append(R.render(v, None, yaw=0, scale=7))
                cut = min(r[5] for r in p.plan.rooms) + 2
                imgs.append(R.render(v, None, yaw=0, scale=7, cut_y=cut))
            R.sheet(imgs, os.path.join(PREVIEW, name + '_buildings.png'), cols=4)
        print(name, len(placed), 'buildings', len(bad), 'problems')


if __name__ == '__main__':
    main()
