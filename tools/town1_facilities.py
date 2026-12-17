#!/usr/bin/env python3
"""最初の町の施設(作り直し 2026-11-18)。型は正面が北(z = 0)。人の立つ所は Plan.spots。

キャッスルタウンの区割り: 広場の四辺にギルド・宿・銀行・雑貨・武器屋、西は「町の台所」(取引所と屋台)、東は職人街(鍛冶屋・鑑定士)、
北東に教会と墓地、南は住まいと貸し馬屋。
"""
import math

from voxel_lib import AIR, S, axis, slab, stairs
from town1_lib import (POTTED, ROOFS, STORY, Plan, Spec, bed, books, build_house, candle, chair, counter, crockery, cup, cupboard,
                       desk, dining, door, drawer, fence, furnish, furnish_house, hc, hood, jam, lantern, leaves, log, nightstand,
                       oven, pane, planks, plate, posts_for, shelf, side_table, stripped, table, trapdoor, wall_block, couch, bench,
                       dining_bench, trophy, roof_height)
from town1_interiors import (appraiser_room, bank_hall, estate_room, guild_board, guild_hall, guild_lounge, inn_bar,
                             run_shape, shop_room, smithy)


# ---- 共通の部品

def walls(p, x0, z0, x1, z1, y0, y1, mat):
    """外周の壁(mat(x, y, z, corner) → 状態)。"""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if x in (x0, x1) or z in (z0, z1):
                    p.set(x, y, z, mat(x, y, z, x in (x0, x1) and z in (z0, z1)))
                    p.used.add((x, y, z))


def gable(p, x0, z0, x1, z1, top, roof_key, ridge='x', fill=None, over=1):
    """切妻屋根(x0..x1・z0..z1 の壁の上、軒の張り出し over)。fill = 妻壁の材。"""
    st_b, body_b, slab_b = ROOFS[roof_key]
    if ridge == 'x':
        za, zb = z0 - over, z1 + over
        i = 0
        while za + i <= zb - i:
            y = top + i
            a, b = za + i, zb - i
            for x in range(x0 - over, x1 + over + 1):
                if a < b:
                    p.set(x, y, a, stairs(st_b, 'south'))
                    p.set(x, y, b, stairs(st_b, 'north'))
                    if i >= 1 and x0 <= x <= x1:
                        if p.get(x, y - 1, a) in (None, AIR):
                            p.set(x, y - 1, a, stairs(st_b, 'north', 'top'))
                        if p.get(x, y - 1, b) in (None, AIR):
                            p.set(x, y - 1, b, stairs(st_b, 'south', 'top'))
                else:
                    p.set(x, y, a, slab(slab_b))
            for z in range(a + 1, b):
                if z0 <= z <= z1:
                    for x in (x0, x1):
                        if fill:
                            p.set(x, y, z, fill)
                    for x in range(x0 + 1, x1):
                        if p.get(x, y, z) is None:
                            p.set(x, y, z, AIR)
            i += 1
        return top + i
    za, zb = x0 - over, x1 + over
    i = 0
    while za + i <= zb - i:
        y = top + i
        a, b = za + i, zb - i
        for z in range(z0 - over, z1 + over + 1):
            if a < b:
                p.set(a, y, z, stairs(st_b, 'east'))
                p.set(b, y, z, stairs(st_b, 'west'))
            else:
                p.set(a, y, z, slab(slab_b))
        for x in range(a + 1, b):
            if x0 <= x <= x1:
                for z in (z0, z1):
                    if fill:
                        p.set(x, y, z, fill)
                for z in range(z0 + 1, z1):
                    if p.get(x, y, z) is None:
                        p.set(x, y, z, AIR)
        i += 1
    return top + i


def hip(p, x0, z0, x1, z1, top, roof_key, over=1):
    """寄棟屋根(四方へ下がる)。"""
    st_b, body_b, slab_b = ROOFS[roof_key]
    a0, b0, a1, b1 = x0 - over, z0 - over, x1 + over, z1 + over
    i = 0
    while a0 + i <= a1 - i and b0 + i <= b1 - i:
        y = top + i
        xa, xb, za, zb = a0 + i, a1 - i, b0 + i, b1 - i
        if xa == xb or za == zb:
            for x in range(xa, xb + 1):
                for z in range(za, zb + 1):
                    p.set(x, y, z, slab(slab_b))
            break
        for x in range(xa, xb + 1):
            p.set(x, y, za, stairs(st_b, 'south'))
            p.set(x, y, zb, stairs(st_b, 'north'))
        for z in range(za, zb + 1):
            p.set(xa, y, z, stairs(st_b, 'east'))
            p.set(xb, y, z, stairs(st_b, 'west'))
        p.set(xa, y, za, S(st_b, facing='south', half='bottom', shape='outer_right', waterlogged=False))
        p.set(xb, y, za, S(st_b, facing='south', half='bottom', shape='outer_left', waterlogged=False))
        p.set(xa, y, zb, S(st_b, facing='north', half='bottom', shape='outer_left', waterlogged=False))
        p.set(xb, y, zb, S(st_b, facing='north', half='bottom', shape='outer_right', waterlogged=False))
        for x in range(xa + 1, xb):
            for z in range(za + 1, zb):
                if p.get(x, y, z) is None:
                    p.set(x, y, z, AIR if (x0 < x < x1 and z0 < z < z1) else S(body_b))
        i += 1
    return top + i


def cone(p, cx, cz, r, y0, roof_key, tip='lightning_rod'):
    """丸い塔の円錐の屋根(縁は階段、中は本体)。cx, cz = 中心(ブロックの中心が x + 0.5)。"""
    st_b, body_b, slab_b = ROOFS[roof_key]
    y = y0
    rr = r + 1.0
    while rr > 0.6:
        cells = set()
        for dx in range(-int(rr) - 1, int(rr) + 2):
            for dz in range(-int(rr) - 1, int(rr) + 2):
                if math.hypot(dx, dz) <= rr:
                    cells.add((cx + dx, cz + dz))
        for (x, z) in cells:
            edge = [(dx, dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)) if (x + dx, z + dz) not in cells]
            if edge:
                dx, dz = edge[0]
                fc = {(1, 0): 'west', (-1, 0): 'east', (0, 1): 'north', (0, -1): 'south'}[(dx, dz)]
                p.set(x, y, z, stairs(st_b, fc))
            else:
                p.set(x, y, z, S(body_b))
        y += 1
        rr -= 0.75
    p.set(cx, y, cz, S(body_b))
    p.set(cx, y + 1, cz, S('lightning_rod', facing='up', powered=False, waterlogged=False) if tip == 'lightning_rod' else S(tip))
    return y + 1


def sign_bracket(p, x, y, z, symbol, out='north'):
    """看板の腕木(壁から外へ柵、鎖の先に印のブロック)。看板のブロックエンティティは使わない。"""
    dx, dz = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[out]
    conn = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}
    p.st.set(x + dx, y, z + dz, fence('dark_oak_fence', **{conn[out]: True, out: True}))
    p.st.set(x + 2 * dx, y, z + 2 * dz, fence('dark_oak_fence', **{conn[out]: True}))
    p.st.set(x + 2 * dx, y - 1, z + 2 * dz, S('chain', axis='y', waterlogged=False))
    p.st.set(x + 2 * dx, y - 2, z + 2 * dz, symbol)


def awning(p, x0, x1, y, colors=('red', 'white'), z=-1):
    """店先の縞の日よけ(壁の外へ 2 段に下がる)。"""
    for x in range(x0, x1 + 1):
        c = colors[(x - x0) % len(colors)]
        p.st.set(x, y, z, S(c + '_wool'))
        p.st.set(x, y - 1, z - 1, S(c + '_wool'))
        p.st.set(x, y - 2, z - 1, S(c + '_carpet')) if False else None


def counter_row(p, wood, x0, x1, z, y, facing, top='oak_planks', gap=None):
    """売り台の列(gap の x は開けて店の奥へ入れる)。"""
    for x in range(x0, x1 + 1):
        if gap is not None and x == gap:
            p.keep.add((x, y, z))
            p.keep.add((x, y + 1, z))
            continue
        p.put(x, y, z, counter(wood, facing, top, 1 + (x % 3)), force=True)


def put_on(p, x, y, z, s):
    """台の上に物(空いていれば)。"""
    if p.get(x, y, z) in (None, AIR) and (x, y, z) not in p.keep:
        p.set(x, y, z, s)
        p.used.add((x, y, z))


# ---- 店(雑貨・武器・防具)

def shop(name, npc, W, D, roof_key, colors, kind, plaster='white_terracotta', base='stone', timber='spruce', glass='', symbol=None,
         jetty=True, seed=0):
    sp = Spec(W=W, D=D, floors=2, base=base, upper='timber', timber=timber, plaster=plaster, roof=roof_key, jetty=jetty, shop=colors[0],
              chimney='left', glass=glass, seed=seed, wood='spruce' if timber != 'oak' else 'oak', rooms=[['shop'], ['bedroom', 'living']])
    p = build_house(sp, name)
    # 1 階 = 売り場: 売り台(真ん中より奥、右の端を開ける)、店主はその奥
    zc = max(3, D // 2 - 1)
    w = sp.wood
    counter_row(p, w, 1, W - 2, zc, 1, 'north', 'spruce_planks' if kind != 'general' else 'birch_planks', gap=W - 3)
    p.spot(npc, W // 2, 1, zc + 1, 180.0)
    # 奥の壁の棚
    for x in range(2, W - 2):
        if p.free(x, 1, D - 2):
            p.put(x, 1, D - 2, shelf(w, 'north', 'middle' if 2 < x < W - 3 else ('left' if x == 2 else 'right'), 1 + x % 4))
            if p.free(x, 2, D - 2):
                p.put(x, 2, D - 2, shelf(w, 'north', 'middle' if 2 < x < W - 3 else ('left' if x == 2 else 'right'), 1 + (x + 1) % 4))
    # 売り場の品(手前)
    goods = {
        'general': [S('barrel', facing='up', open=False), S('brewing_stand', has_bottle_0=True, has_bottle_1=True, has_bottle_2=False),
                    S('cake', bites=0), S('decorated_pot') if False else S('flower_pot'), S('composter', level=4), S('beehive', facing='north', honey_level=5)],
        'weapon': [S('anvil', facing='east'), S('grindstone', face='floor', facing='north'), S('smithing_table'),
                   S('iron_bars', east=True, west=True, north=False, south=False, waterlogged=False)],
        'armor': [S('chain', axis='y', waterlogged=False), S('iron_block'), S('chain', axis='y', waterlogged=False), S('anvil', facing='north')],
    }[kind]
    k = 0
    for x in range(1, W - 1):
        for z in (1, 2):
            if z == 1 and x in range(W // 2 - 1, W // 2 + 2):
                continue
            if (x + z) % 2 == 0 and p.free(x, 1, z) and p.free(x, 1, z + 1) is not None:
                if x in (1, W - 2) or z == zc - 1:
                    p.put(x, 1, z, goods[k % len(goods)])
                    k += 1
    # 品を載せた台(真ん中)
    for x in (2, W - 3):
        if p.free(x, 1, zc - 1):
            p.put(x, 1, zc - 1, table(w))
            put_on(p, x, 2, zc - 1, {'general': jam('north', 3), 'weapon': S('lightning_rod', facing='up', powered=False, waterlogged=False),
                                     'armor': S('iron_trapdoor', facing='north', half='bottom', open=False, powered=False, waterlogged=False)}[kind])
    # 武器屋: 壁の武器掛け(鉄格子に避雷針の剣)
    if kind == 'weapon':
        for z in range(2, D - 2):
            for x in (1, W - 2):
                if p.free(x, 2, z) and z % 2 == 0:
                    p.put(x, 2, z, S('lightning_rod', facing='up', powered=False, waterlogged=False))
                    p.put(x, 3, z, S('lightning_rod', facing='up', powered=False, waterlogged=False))
    if kind == 'armor':
        for z in range(2, D - 2):
            for x in (1, W - 2):
                if p.free(x, 1, z) and z % 2 == 1:
                    p.put(x, 1, z, S('iron_block'))
                    p.put(x, 2, z, S('chainmail') if False else S('iron_bars', east=False, west=False, north=True, south=True, waterlogged=False))
    p.set(W // 2, 3, D // 2, lantern(True)) if p.free(W // 2, 3, D // 2) else None
    shop_room(p, W, D, zc, kind)
    # 2 階 = 店主の住まい
    furnish_upper(p, sp)
    awning(p, 1, W - 2, 4, colors)
    if symbol:
        sign_bracket(p, W - 2 if W - 2 != W // 2 else 1, 5 if not jetty else 6, -1 if jetty else 0, symbol, 'north')
    return p, sp


def furnish_upper(p, sp):
    """2 階から上を住まいに(寝室と居間)。"""
    W, D, F = sp.W, sp.D, sp.floors
    for f in range(1, F):
        jet = 1 if sp.jetty else 0
        z0 = 1 - jet
        mid = W // 2
        y0 = f * STORY + 1
        for y in range(y0, y0 + STORY - 1):
            for z in range(z0, D - 1):
                if p.get(mid, y, z) in (None, AIR) and (mid, y, z) not in p.keep:
                    p.set(mid, y, z, planks(sp.timber))
                    p.used.add((mid, y, z))
        for y in (y0, y0 + 1):
            p.set(mid, y, z0 + 1, AIR)
            p.used.discard((mid, y, z0 + 1))
            p.keep.add((mid, y, z0 + 1))
        p.keep.add((mid - 1, y0, z0 + 1))
        p.keep.add((mid + 1, y0, z0 + 1))
        furnish(p, sp, 'bedroom', f, 1, z0, mid - 1, D - 2)
        furnish(p, sp, 'living' if f == 1 else 'study', f, mid + 1, z0, W - 2, D - 2)


# ---- 宿「金の麦亭」

def inn():
    W, D = 15, 15
    sp = Spec(W=W, D=D, floors=3, base='stone', upper='timber', timber='dark_oak', plaster='white_terracotta', roof='red', jetty=True,
              chimney='left', wood='spruce', floor_wood='spruce', seed=3, rooms=[['tavern'], ['bedroom'], ['bedroom']])
    p = build_house(sp, 'town1_inn')
    w = 'spruce'
    # 1 階 = 酒場: 奥の右に L 字の帳場(女将)、後ろに樽、手前に卓、左奥に暖炉、真ん中の左に札遊びの卓の場所
    bx0, bz = W - 7, D - 5
    for x in range(bx0, W - 1):
        if x == bx0:
            p.keep.add((x, 1, bz))
            p.keep.add((x, 2, bz))
            continue
        p.put(x, 1, bz, counter(w, 'north', 'dark_oak_planks', 1 + x % 3), force=True)
        put_on(p, x, 2, bz, [cup('wood', 'north', 2), plate('wood', 'north', 1), S('air'), jam('north', 1)][x % 4]) if x % 2 == 0 else None
    p.spot('hanna', W - 4, 1, bz + 1, 180.0)
    for x in range(bx0 + 1, W - 1):
        if p.free(x, 1, D - 2):
            p.put(x, 1, D - 2, S('barrel', facing='north', open=False))
            if p.free(x, 2, D - 2):
                p.put(x, 2, D - 2, S('barrel', facing='north', open=False))
    # 卓と長椅子
    for (cx, cz) in ((3, 3), (7, 3), (11, 3), (3, 7), (11, 7)):
        if p.free(cx, 1, cz):
            dining(p, w, 1, cx, cz)
    # 札遊びの卓の場所(Java の CardTables が卓と敷物を置く: 列 3 × 行 2、周りに 1〜2 空ける)
    card = (5, 9)
    for x in range(card[0] - 1, card[0] + 4):
        for z in range(card[1] - 2, card[1] + 4):
            if 0 < x < W - 1 and 0 < z < D - 1:
                p.keep.add((x, 1, z))
                p.keep.add((x, 2, z))
                if p.get(x, 1, z) not in (None, AIR) and 'counter' not in (p.get(x, 1, z) or ''):
                    p.set(x, 1, z, AIR)
    p.card = card
    p.spot('ord', 12, 1, 6, 90.0)
    inn_bar(p, W, D, bx0, bz)
    p.rooms.append(('tavern', 1, 1, W - 2, D - 2, 1))
    # 2・3 階 = 客室(真ん中に廊下、両側に部屋)
    for f in (1, 2):
        y0 = f * STORY + 1
        zc = (D - 1) // 2
        for x in range(1, W - 1):
            for y in range(y0, y0 + STORY - 1):
                for z in (zc - 1, zc + 1):
                    if p.get(x, y, z) in (None, AIR) and (x, y, z) not in p.keep and x not in (1, W - 2):
                        p.set(x, y, z, planks('spruce') if (x % 4) else stripped('dark_oak'))
                        p.used.add((x, y, z))
        for x in range(1, W - 1):
            p.keep.add((x, y0, zc))
            p.keep.add((x, y0 + 1, zc))
        for x0 in range(2, W - 3, 4):
            for (zd, zr0, zr1, fc) in ((zc - 1, 0 if f > 0 else 1, zc - 2, 'north'), (zc + 1, zc + 2, D - 2, 'south')):
                dx = x0 + 1
                p.set(dx, y0, zd, door('spruce', 'north' if zd < zc else 'south', 'lower'))
                p.set(dx, y0 + 1, zd, door('spruce', 'north' if zd < zc else 'south', 'upper'))
                p.keep.add((dx, y0, zd - 1 if zd < zc else zd + 1))
                p.keep.add((dx, y0 + 1, zd - 1 if zd < zc else zd + 1))
                furnish(p, sp, 'bedroom', f, x0, zr0 if zr0 > -1 else 0, min(x0 + 2, W - 2), zr1)
        # 部屋の仕切り(縦)
        for x in range(5, W - 2, 4):
            for y in range(y0, y0 + STORY - 1):
                for z in list(range(0, zc - 1)) + list(range(zc + 2, D - 1)):
                    if p.get(x, y, z) in (None, AIR) and (x, y, z) not in p.keep:
                        p.set(x, y, z, planks('spruce'))
                        p.used.add((x, y, z))
    sign_bracket(p, 3, 6, -1, S('hay_block', axis='y'), 'north')
    sign_bracket(p, W - 4, 6, -1, S('barrel', facing='up', open=False), 'north')
    return p, sp


# ---- 銀行

def bank():
    W, D = 15, 14
    sp = Spec(W=W, D=D, floors=2, base='stone', upper='stone', stone='polished_andesite', stone2='stone_bricks', timber='dark_oak',
              roof='slate', chimney=None, wood='dark_oak', floor_wood='dark_oak', seed=5)
    p = build_house(sp, 'town1_bank')
    # 正面の柱廊(4 本の柱と破風)
    for x in (1, 5, 9, 13):
        for y in range(1, 7):
            p.st.set(x, y, -3, S('quartz_pillar', axis='y'))
        p.st.set(x, 0, -3, S('chiseled_quartz_block'))
        p.st.set(x, 7, -3, S('chiseled_quartz_block'))
    for x in range(0, W):
        for z in (-3, -2, -1):
            p.st.set(x, 8, z, S('smooth_quartz'))
            p.st.set(x, 0, z, S('polished_diorite') if (x + z) % 2 else S('smooth_quartz'))
    # 破風(三角)
    for i in range(0, 8):
        y = 9 + i
        a, b = i, W - 1 - i
        if a > b:
            break
        for x in range(a, b + 1):
            p.st.set(x, y, -3, S('smooth_quartz_stairs', facing='east', half='bottom', shape='straight', waterlogged=False) if x == a else
                     S('smooth_quartz_stairs', facing='west', half='bottom', shape='straight', waterlogged=False) if x == b else S('smooth_quartz'))
    p.st.set(W // 2, 11, -4, S('gold_block'))
    # 中: 窓口(鉄格子のある帳場)、奥に金庫への階段
    zc = 6
    for x in range(1, W - 1):
        if x == W - 3:
            p.keep.add((x, 1, zc))
            p.keep.add((x, 2, zc))
            continue
        p.put(x, 1, zc, counter('dark_oak', 'north', 'quartz_block', 2), force=True)
        if x % 3 == 0:
            p.put(x, 2, zc, S('iron_bars', east=True, west=True, north=False, south=False, waterlogged=False), force=True)
    p.spot('selma', W // 2, 1, zc + 1, 180.0)
    bank_hall(p, W, D, zc)
    # 金庫(地下)
    vy = -5
    p.box(3, vy, 8, W - 4, -1, D - 2, S('stone_bricks'))
    p.box(4, vy + 1, 9, W - 5, -2, D - 3, AIR)
    for x in range(4, W - 4):
        p.set(x, vy + 1, D - 3, S('gold_block'))
        p.set(x, vy + 2, D - 3, S('gold_block') if x % 2 else S('raw_gold_block'))
    p.set(W // 2, vy + 1, 9, S('iron_block'))
    # 金庫へ下りる階段
    for i in range(4):
        p.set(4 + i, -1 - i, 9 + 0, AIR)
    p.vault_y = vy
    p.rooms.append(('vault', 4, 9, W - 5, D - 3, vy + 1))
    for x in range(1, W - 1):
        if p.free(x, 1, D - 2):
            p.put(x, 1, D - 2, cupboard('dark_oak', 'north', 1 + x % 2))
    furnish_upper(p, sp)
    return p, sp


# ---- ギルド(広場の北。時計塔の下を北の大通りが抜ける)

def guild():
    W, D = 33, 22
    p = Plan('town1_guild', W, D)
    arch0, arch1 = 14, 18          # 抜け道(幅 5)
    stone, stone2 = 'stone_bricks', 'polished_andesite'
    plaster = 'smooth_sandstone'
    wood = 'dark_oak'
    top = 2 * STORY
    p.box(0, 0, 0, W - 1, 0, D - 1, S(stone2))
    for (x0, x1) in ((0, arch0 - 1), (arch1 + 1, W - 1)):
        p.box(x0 + 1, 0, 1, x1 - 1, 0, D - 2, planks('spruce'))
        p.box(x0, STORY, 0, x1, STORY, D - 1, planks('spruce'))

        def mat(x, y, z, corner, x0=x0, x1=x1):
            if y <= STORY:
                if corner or (x in (x0, x1) and z in (0, D - 1)):
                    return S('chiseled_stone_bricks') if y == STORY else S(stone2)
                if y == STORY:
                    return log(wood, 'x' if z in (0, D - 1) else 'z')
                return S(stone)
            if corner or (z in (0, D - 1) and (x - x0) % 4 == 0) or (x in (x0, x1) and z % 4 == 0):
                return log(wood)
            if y == top:
                return log(wood, 'x' if z in (0, D - 1) else 'z')
            return S(plaster)
        walls(p, x0, 0, x1, D - 1, 1, top, mat)
        for y in range(1, top):
            if y != STORY:
                p.box(x0 + 1, y, 1, x1 - 1, y, D - 2, AIR)
        # 窓(1 階は背の高い窓、2 階は柱の間)
        for x in range(x0 + 2, x1 - 1, 4):
            for z, al in ((0, 'x'), (D - 1, 'x')):
                for y in (1, 2, 3):
                    p.set(x, y, z, pane('', al))
                    p.set(x + 1, y, z, pane('', al)) if x + 1 < x1 - 1 and False else None
                p.set(x, 0, z + (-1 if z == 0 else 1), S('stone_brick_slab', type='bottom', waterlogged=False)) if False else None
                for y in (6, 7):
                    p.set(x, y, z, pane('', al))
        for z in range(3, D - 2, 4):
            for x, al in ((x0, 'z'), (x1, 'z')):
                if x0 <= arch0 - 1 and x == x1 or x1 >= arch1 + 1 and x == x0:
                    continue
                for y in (2, 3, 6, 7):
                    p.set(x, y, z, pane('', 'z'))
        # 屋根(棟は東西)
        gable(p, x0, 0, x1, D - 1, top, 'blue', 'x', fill=S(plaster))
    # 抜け道の上の塔(1 階の高さ 6 の抜け道、上に 4 層の塔)
    tx0, tx1 = arch0 - 1, arch1 + 1
    tz0, tz1 = 5, 11
    for y in range(0, 7):
        for x in range(arch0, arch1 + 1):
            for z in range(0, D):
                p.set(x, y, z, S('stone_bricks') if y == 0 and (x + z) % 2 else (S('polished_andesite') if y == 0 else AIR))
    # 抜け道の両脇の壁は厚く、上は丸天井
    for z in range(0, D):
        for x in (arch0, arch1):
            p.set(x, 6, z, S(stone_brick_stair('east' if x == arch0 else 'west', 'top')))
        for x in range(arch0 + 1, arch1):
            p.set(x, 7, z, S(stone))
        for x in (arch0 - 1, arch1 + 1):
            for y in range(1, 8):
                if z in (0, D - 1) or z % 5 == 0:
                    p.set(x, y, z, S(stone2) if y < 7 else S('chiseled_stone_bricks'))
    for z in (0, D - 1):
        for x in range(arch0, arch1 + 1):
            p.set(x, 7, z, S('chiseled_stone_bricks'))
            p.set(x, 8, z, S(stone))
    # 塔(抜け道の上、z 5〜11)
    ttop = 22
    for y in range(8, ttop):
        for x in range(tx0, tx1 + 1):
            for z in range(tz0, tz1 + 1):
                edge = x in (tx0, tx1) or z in (tz0, tz1)
                corner = x in (tx0, tx1) and z in (tz0, tz1)
                if edge:
                    p.set(x, y, z, S('stone_bricks') if corner or y in (8, ttop - 1) else S(plaster))
                else:
                    p.set(x, y, z, AIR if y > 8 else S(stone))
    # 時計の文字盤(南と北の面。3×3 の黒、金の針)
    for z, dz in ((tz0, -1), (tz1, 1)):
        cx = (tx0 + tx1) // 2
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                p.set(cx + dx, 16 + dy, z, S('black_concrete'))
        p.set(cx, 16, z, S('gold_block'))
        p.set(cx, 17, z, S('gold_block'))
        p.set(cx + 1, 16, z, S('gold_block'))
        for dx in (-2, 2):
            p.set(cx + dx, 16, z, S('chiseled_stone_bricks'))
        p.set(cx, 18, z, S('chiseled_stone_bricks'))
        p.set(cx, 14, z, S('chiseled_stone_bricks'))
    # 鐘楼の窓(塔の上の階)と屋根
    for y in (19, 20):
        for z in range(tz0 + 2, tz1 - 1):
            p.set(tx0, y, z, S('iron_bars', east=False, west=False, north=True, south=True, waterlogged=False))
            p.set(tx1, y, z, S('iron_bars', east=False, west=False, north=True, south=True, waterlogged=False))
    hip(p, tx0, tz0, tx1, tz1, ttop, 'teal')
    p.set((tx0 + tx1) // 2, ttop + 5, (tz0 + tz1) // 2, S('lightning_rod', facing='up', powered=False, waterlogged=False))
    for (x, z) in ((tx0, tz0), (tx1, tz0), (tx0, tz1), (tx1, tz1)):
        p.set(x, ttop, z, S('stone_brick_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    # 戸(正面 = 北の面の両翼、抜け道の両脇の面)
    # 両開きの戸(幅 2。依頼者の報告 2026-11-18「ギルドは入りづらい」)と、両脇の灯りの柱
    for x in (6, W - 8):
        for dx, hinge in ((0, 'left'), (1, 'right')):
            p.set(x + dx, 1, 0, door('dark_oak', 'south', 'lower', hinge))
            p.set(x + dx, 2, 0, door('dark_oak', 'south', 'upper', hinge))
            p.set(x + dx, 3, 0, S('chiseled_stone_bricks'))
            p.doors.append((x + dx, 0, 'north'))
            for z in (1, 2, 3):
                p.reserve(x + dx, 1, z)
            p.st.set(x + dx, 0, -1, slab('stone_brick_slab', 'double'))
        for px in (x - 1, x + 2):
            p.st.set(px, 1, -1, S('stone_brick_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
            p.st.set(px, 2, -1, lantern(False))
    for x, fc in ((arch0 - 1, 'east'), (arch1 + 1, 'west')):
        p.set(x, 1, 3, door('dark_oak', OPP_(fc), 'lower'))
        p.set(x, 2, 3, door('dark_oak', OPP_(fc), 'upper'))
        p.reserve(x + (-1 if fc == 'east' else 1), 1, 3)
    # 正面の飾り: 旗の代わりに青と金の羊毛の垂れ幕(2 階の窓の間)
    for x in (2, 10, 22, 30):
        for y in (5, 6, 7):
            p.st.set(x, y, -1, S('blue_wool') if y > 5 else S('yellow_wool'))
    p.st.set(16, 9, -1, S('gold_block')) if False else None
    # 西の翼 = 受付と掲示板と冒険者の卓、東の翼 = 談話室とギルド長の部屋
    # 受付の帳場(西の翼の奥)
    for x in range(2, 12):
        if x == 3:
            p.keep.add((x, 1, 13))
            p.keep.add((x, 2, 13))
            continue
        p.put(x, 1, 13, counter('dark_oak', 'north', 'dark_oak_planks', 1 + x % 3), force=True)
        if x % 3 == 0:
            put_on(p, x, 2, 13, books('north', 2, x))
    p.spot('rina', 7, 1, 14, 180.0)
    for x in range(2, 12):
        if p.free(x, 1, D - 2):
            p.put(x, 1, D - 2, shelf('dark_oak', 'north', 'middle', 1 + x % 5))
    # 掲示板(依頼者の指示 2026-12-08「ギルドボードも作成して」: 西の壁に mmmo:guild_board を 2 段 × 8。押すと依頼の掲示板が開く。前の 1 列は空ける)
    for z in range(3, 11):
        for y in (2, 3):
            p.put(1, y, z, guild_board('east', z * 2 + y), force=True)
        p.put(1, 1, z, drawer('dark_oak', 'east', run_shape('east', z, 3, 10)), force=True)
        p.reserve(2, 1, z)
    # 大広間(調べ: 中世のギルドの大広間 = 暖炉・長い卓と長椅子・壁の垂れ幕・吊るした灯り)
    guild_hall(p)
    # 東の翼: 談話室(手前)とガロウの部屋(奥、仕切りと戸)
    for x in range(arch1 + 2, W - 1):
        for y in (1, 2, 3):
            if x != arch1 + 6:
                p.set(x, y, 12, planks('dark_oak'))
                p.used.add((x, y, 12))
    p.set(arch1 + 6, 1, 12, door('dark_oak', 'north', 'lower'))
    p.set(arch1 + 6, 2, 12, door('dark_oak', 'north', 'upper'))
    p.keep.add((arch1 + 6, 1, 11))
    p.keep.add((arch1 + 6, 1, 13))
    p.spot('garou', W - 6, 1, 16, 180.0)
    p.put(W - 6, 1, 18, desk('dark_oak', 'north'), force=True)
    put_on(p, W - 6, 2, 18, books('north', 3, 7))
    for x in (W - 9, W - 3):
        p.put(x, 1, D - 2, S('bookshelf'))
        p.put(x, 2, D - 2, S('bookshelf'))
    p.put(W - 2, 1, 14, trophy('wolf', 'west'))
    p.put(W - 2, 1, 16, trophy('bear', 'west'))
    guild_lounge(p, arch1, W, D)
    p.rooms += [('guild_hall', 1, 1, arch0 - 2, D - 2, 1), ('guild_east', arch1 + 2, 1, W - 2, D - 2, 1)]
    # 2 階(どちらの翼も): 書庫と寝床。階段は翼の端
    for (x0, x1, sx) in ((0, arch0 - 1, 1), (arch1 + 1, W - 1, W - 2)):
        for i in range(STORY - 1):
            z = 15 + i
            p.set(sx, 1 + i, z, stairs('spruce_stairs', 'south'))
            for yy in range(1, 1 + i):
                p.set(sx, yy, z, planks('spruce'))
            p.used.update((sx, yy, z) for yy in range(1, 2 + i))
            p.set(sx, STORY, z, AIR)
        p.reserve(sx, 1, 14)
        p.keep.add((sx, STORY + 1, 18))
        p.keep.add((sx, STORY + 2, 18))
        sp = Spec(W=W, D=D, wood='dark_oak')
        furnish(p, sp, 'study' if x0 == 0 else 'bedroom', 1, x0 + 1, 1, x1 - 1, D - 2)
    return p, None


def OPP_(f):
    return {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}[f]


def stone_brick_stair(facing, half='bottom'):
    return f'minecraft:stone_brick_stairs[facing={facing},half={half},shape=straight,waterlogged=false]'


# ---- 鑑定士の塔(丸い石の塔、紫の円錐屋根、紫水晶)

def appraiser():
    r = 5.5
    W = D = 13
    p = Plan('town1_appraiser', W, D)
    cx, cz = 6, 6
    floors = 3
    top = floors * STORY

    def inside(x, z, rr):
        return math.hypot(x - cx, z - cz) <= rr

    for x in range(W):
        for z in range(D):
            d = math.hypot(x - cx, z - cz)
            if d > r + 0.3:
                continue
            p.set(x, 0, z, S('polished_blackstone_bricks') if d > r - 1 else (S('purpur_block') if (x + z) % 2 else planks('dark_oak')))
            for y in range(1, top + 1):
                if d > r - 1:
                    s = S('stone_bricks') if y % STORY else S('polished_blackstone_bricks')
                    if (y + int(math.atan2(z - cz, x - cx) * 3)) % 7 == 0:
                        s = S('mossy_stone_bricks')
                    p.set(x, y, z, s)
                    p.used.add((x, y, z))
                elif y % STORY == 0:
                    p.set(x, y, z, planks('dark_oak'))
                else:
                    p.set(x, y, z, AIR)
    # 窓(各階 4 方)
    for f in range(floors):
        y = f * STORY + 2
        for (x, z, al) in ((cx, 1, 'x'), (cx, D - 2, 'x'), (1, cz, 'z'), (W - 2, cz, 'z')):
            for dz in range(-1, 2) if False else (0,):
                for yy in (y, y + 1):
                    if not (f == 0 and z == 1):
                        p.set(x, yy, z if p.get(x, yy, z) is not None else z, pane('purple', al))
    # 戸(北)
    door_z = min(z for z in range(D) if p.get(cx, 1, z) is not None)
    p.set(cx, 1, door_z, door('dark_oak', 'south', 'lower'))
    p.set(cx, 2, door_z, door('dark_oak', 'south', 'upper'))
    p.doors.append((cx, door_z, 'north'))
    p.reserve(cx, 1, door_z + 1)
    p.reserve(cx, 1, door_z + 2)
    p.st.set(cx, 0, door_z - 1, slab('polished_blackstone_brick_slab', 'double'))
    # 屋根(軒の帯と円錐)
    for x in range(W):
        for z in range(D):
            d = math.hypot(x - cx, z - cz)
            if r - 0.7 < d <= r + 1.3:
                p.set(x, top + 1, z, S('polished_blackstone_brick_slab', type='bottom', waterlogged=False) if d > r + 0.3 else S('polished_blackstone_bricks'))
    ROOFS['purple'] = ('purpur_stairs', 'purpur_block', 'purpur_slab')
    cone(p, cx, cz, int(r) + 1, top + 2, 'purple')
    # 中: 紫水晶の棚、書見台、本棚、鑑定の机(エルドウィン)
    y = 1
    p.spot('eldwin', cx, 1, cz + 1, 180.0)
    p.put(cx, 1, cz - 1, S('enchanting_table'), force=True)
    for (x, z) in ((cx - 2, cz + 3), (cx + 2, cz + 3)):
        p.put(x, 1, z, S('bookshelf'))
        p.put(x, 2, z, S('amethyst_block'))
        put_on(p, x, 3, z, S('amethyst_cluster', facing='up', waterlogged=False))
    for (x, z) in ((cx - 3, cz), (cx + 3, cz), (cx - 2, cz - 2), (cx + 2, cz - 2)):
        if p.free(x, 1, z):
            p.put(x, 1, z, S('amethyst_block'))
            put_on(p, x, 2, z, S('amethyst_cluster', facing='up', waterlogged=False))
    # 螺旋の階段(壁沿い)
    ring = []
    for a in range(-30, 211, 30):          # 北(戸の側、角度 240〜300)は通さない
        x = cx + round((r - 1.5) * math.cos(math.radians(a)))
        z = cz + round((r - 1.5) * math.sin(math.radians(a)))
        if (x, z) not in ring:
            ring.append((x, z))
    for f in range(floors - 1):
        y0 = f * STORY
        start = 0 if f % 2 == 0 else len(ring) - STORY
        cells = [ring[start + i] for i in range(STORY)]
        for i, (x, z) in enumerate(cells[:STORY - 1]):
            nx, nz = cells[i + 1]
            fc = 'east' if nx > x else 'west' if nx < x else ('south' if nz > z else 'north')
            p.set(x, y0 + 1 + i, z, stairs('dark_oak_stairs', fc))
            for yy in range(y0 + 1, y0 + 1 + i):
                p.set(x, yy, z, planks('dark_oak'))
            p.used.update((x, yy, z) for yy in range(y0 + 1, y0 + 2 + i))
            p.set(x, y0 + STORY, z, AIR)
            p.keep.update({(x, y0 + 2 + i, z), (x, y0 + 3 + i, z)})
        lx, lz = cells[STORY - 1]
        p.keep.update({(lx, y0 + STORY + 1, lz), (lx, y0 + STORY + 2, lz)})
        p.reserve(cells[0][0], y0 + 1, cells[0][1]) if False else None
    sp = Spec(W=W, D=D, wood='dark_oak')
    furnish(p, sp, 'study', 1, 3, 3, W - 4, D - 4)
    furnish(p, sp, 'bedroom', 2, 3, 3, W - 4, D - 4)
    for f in range(floors):
        yy = (f + 1) * STORY - 1
        if p.free(cx, yy, cz):
            p.set(cx, yy, cz, S('soul_lantern', hanging=True, waterlogged=False))
    appraiser_room(p, cx, cz)
    p.rooms.append(('appraiser', 1, 1, W - 2, D - 2, 1))
    sign_bracket(p, cx + 2, 4, door_z + 1, S('amethyst_block'), 'north')
    return p, None


# ---- 不動産屋

def estate():
    sp = Spec(W=11, D=10, floors=2, base='plank', upper='timber', timber='spruce', plaster='smooth_sandstone', roof='teal', jetty=False,
              chimney='right', wood='spruce', seed=7, porch=True)
    p = build_house(sp, 'town1_estate')
    W, D = sp.W, sp.D
    p.put(W // 2, 1, 5, desk('spruce', 'north'), force=True)
    put_on(p, W // 2, 2, 5, books('north', 2, 9))
    p.spot('clara', W // 2, 1, 6, 180.0)
    p.put(2, 1, 3, S('cartography_table'))
    # 家の模型(卓の上に小さな家)
    p.put(7, 1, 3, table('spruce'))
    put_on(p, 7, 2, 3, S('brick_stairs', facing='north', half='bottom', shape='straight', waterlogged=False))
    p.put(8, 1, 3, table('spruce'))
    put_on(p, 8, 2, 3, S('spruce_stairs', facing='north', half='bottom', shape='straight', waterlogged=False))
    for z in range(2, D - 2):
        if p.free(1, 2, z):
            p.put(1, 2, z, trapdoor('birch', 'east', 'bottom', True))   # 区画の地図
    estate_room(p, W)
    furnish(p, sp, 'living', 0, 1, 7, W - 2, D - 2)
    furnish_upper(p, sp)
    sign_bracket(p, 2, 5, 0, S('oak_stairs', facing='north', half='bottom', shape='straight', waterlogged=False), 'north')
    return p, sp


# ---- 鍛冶屋(石の母屋 + 開いた作業場と大煙突)

def smith(name='town1_smith', npc='dolg', timber='dark_oak', plaster='white_terracotta', roof='slate', shed='deepslate_tile_stairs', post='dark_oak',
          stone2='cobblestone', seed=11):
    sp = Spec(W=11, D=11, floors=2, base='stone', upper='timber', timber=timber, plaster=plaster, roof=roof, chimney=None,
              wood='spruce', seed=seed, stone2=stone2)
    p = build_house(sp, name)
    W, D = sp.W, sp.D
    # 作業場(東に 8、屋根は片流れ)
    x0, x1 = W, W + 7
    for x in range(x0, x1 + 1):
        for z in range(0, D):
            p.set(x, 0, z, S('cobblestone') if (x + z) % 3 else S('gravel'))
    for (x, z) in ((x1, 0), (x1, D - 1), (x1, 5), (W + 3, 0), (W + 3, D - 1)):
        for y in range(1, 5):
            p.set(x, y, z, log(post))
    for x in range(x0 - 1, x1 + 2):
        y = 5 - (x - x0) // 3
        for z in range(-1, D + 1):
            p.set(x, y, z, stairs(shed, 'west'))
    # 炉と大煙突(奥)
    fx, fz = x0 + 3, D - 2
    for x in range(fx - 1, fx + 2):
        for z in range(fz - 1, fz + 2):
            for y in range(1, 4):
                p.set(x, y, z, S('bricks'))
    p.set(fx, 1, fz - 1, S('blast_furnace', facing='north', lit=True))
    p.set(fx, 2, fz - 1, S('lava_cauldron'))
    p.set(fx, 2, fz - 1, S('bricks'))
    p.set(fx - 1, 1, fz - 1, S('lava_cauldron'))
    p.set(fx + 1, 1, fz - 1, S('blast_furnace', facing='north', lit=True))
    for y in range(4, 13):
        p.set(fx, y, fz, S('bricks'))
        p.set(fx + 1, y, fz, S('bricks')) if y < 6 else None
        p.set(fx - 1, y, fz, S('bricks')) if y < 6 else None
    p.set(fx, 13, fz, S('campfire', facing='north', lit=True, signal_fire=False, waterlogged=False)) if False else None
    for (x, z, s) in ((fx, fz - 3, S('anvil', facing='east')), (fx + 2, fz - 3, S('anvil', facing='north')), (x0 + 1, 2, S('grindstone', face='floor', facing='east')),
                      (x0 + 1, 4, S('water_cauldron', level=3)), (x1 - 1, 2, S('smithing_table')), (x1 - 1, 3, S('barrel', facing='up', open=False)),
                      (x1 - 1, 4, S('barrel', facing='up', open=False)), (x0 + 1, 6, S('stonecutter', facing='east'))):
        p.set(x, 1, z, s)
        p.used.add((x, 1, z))
    for z in (1, 7):
        p.set(x1, 3, z, S('chain', axis='y', waterlogged=False))
    p.spot(npc, fx + 1, 1, fz - 4, 180.0)
    smithy(p, x0, x1, D, fx, fz)
    # 母屋の中(1 階 = 売り場と道具の棚、2 階 = 住まい)
    counter_row(p, 'spruce', 2, W - 3, 5, 1, 'north', 'smooth_stone', gap=W - 3)
    for x in range(1, W - 1):
        if p.free(x, 1, D - 2):
            p.put(x, 1, D - 2, shelf('spruce', 'north', 'middle', 1 + x % 5))
    for z in range(2, 5):
        p.put(1, 2, z, S('lightning_rod', facing='up', powered=False, waterlogged=False))
    # 母屋から作業場への戸(東の壁)
    p.set(W - 1, 1, 3, door('spruce', 'west', 'lower'))
    p.set(W - 1, 2, 3, door('spruce', 'west', 'upper'))
    p.keep.add((W - 2, 1, 3))
    p.keep.add((W, 1, 3))
    p.rooms.append(('smith', x0, 0, x1, D - 1, 1))
    furnish_upper(p, sp)
    sign_bracket(p, 1, 5, 0, S('anvil', facing='north'), 'north')
    return p, sp


# ---- 取引所(市場の大屋根)

def market():
    W, D = 21, 15
    p = Plan('town1_market', W, D)
    for x in range(W):
        for z in range(D):
            p.set(x, 0, z, S('stone_bricks') if (x + z) % 4 else S('polished_andesite'))
    for x in range(0, W, 4):
        for z in (0, D - 1, 7):
            for y in range(1, 6):
                p.set(x, y, z, log('spruce'))
            p.set(x, 0, z, S('cobblestone'))
    for x in range(W):
        for z in (0, D - 1):
            p.set(x, 6, z, log('spruce', 'x'))
    for z in range(D):
        for x in (0, W - 1):
            p.set(x, 6, z, log('spruce', 'z'))
    gable(p, 0, 0, W - 1, D - 1, 7, 'orange', 'x', fill=S('smooth_sandstone'))
    # 売り場の台(4 か所)と品
    stalls = [((2, 2), 'melon'), ((7, 2), 'pumpkin'), ((13, 2), 'hay_block'), ((2, 10), 'barrel'), ((13, 10), 'beehive'), ((7, 10), 'dried_kelp_block')]
    for ((sx, sz), good) in stalls:
        for dx in range(0, 4):
            p.put(sx + dx, 1, sz + 1, counter('spruce', 'north', 'spruce_planks', 1 + dx % 3), force=True)
            st = S(good) if good not in ('hay_block', 'barrel', 'beehive') else (S('hay_block', axis='y') if good == 'hay_block' else
                                                                                  S('barrel', facing='up', open=False) if good == 'barrel' else S('beehive', facing='north', honey_level=5))
            p.put(sx + dx, 1, sz + 2, st, force=True)
            if dx % 2 == 0:
                put_on(p, sx + dx, 2, sz + 2, st)
        for dx in range(0, 4):
            c = ['red', 'white', 'yellow', 'white'][dx]
            p.set(sx + dx, 4, sz + 1, S(c + '_wool')) if False else None
    for z in range(D):
        for x in (W // 2,):
            pass
    p.spot('bertram', 10, 1, 7, 180.0)
    p.put(9, 1, 6, counter('spruce', 'north', 'oak_planks', 1), force=True)
    p.put(11, 1, 6, counter('spruce', 'north', 'oak_planks', 2), force=True)
    p.put(10, 1, 8, desk('spruce', 'north'), force=True)
    put_on(p, 10, 2, 8, books('north', 3, 4))
    for (x, z) in ((5, 7), (15, 7)):
        p.set(x, 5, z, lantern(True))
    p.rooms.append(('market', 1, 1, W - 2, D - 2, 1))
    p.open = True
    return p, None


def stall(name, good, colors=('red', 'white')):
    """屋台(3 × 3。売り台・品・縞の日よけ)。正面が北。"""
    p = Plan(name, 4, 3)
    for x in (0, 3):
        for z in (0, 2):
            for y in range(1, 4):
                p.set(x, y, z, fence('spruce_fence'))
    for x in range(0, 4):
        p.set(x, 1, 0, counter('spruce', 'north', 'spruce_planks', 1 + x % 3)) if 0 < x < 3 else None
        for z in range(-1, 3):
            p.set(x, 4, z, S(colors[(x + z) % 2] + '_wool') if z < 2 else slab('spruce_slab', 'bottom'))
    for x in (1, 2):
        p.set(x, 2, 0, good)
        p.set(x, 1, 2, S('barrel', facing='up', open=False))
    return p


# ---- 教会

def church():
    W, D = 13, 21
    p = Plan('town1_church', W, D)
    stone, stone2 = 'stone_bricks', 'chiseled_stone_bricks'
    top = 9
    p.box(0, 0, 0, W - 1, 0, D - 1, S('polished_andesite'))
    p.box(1, 0, 6, W - 2, 0, D - 2, planks('dark_oak'))
    walls(p, 0, 5, W - 1, D - 1, 1, top, lambda x, y, z, c: S(stone2) if c else (S('cracked_stone_bricks') if (x * 7 + y * 3 + z) % 11 == 0 else S(stone)))
    for y in range(1, top):
        p.box(1, y, 6, W - 2, y, D - 2, AIR)
    # 控え壁と縦長の色ガラスの窓(両側)
    for z in range(8, D - 1, 4):
        for (x, dx) in ((0, -1), (W - 1, 1)):
            for y in range(1, 6):
                p.set(x + dx, y, z - 2, S(stone) if y < 5 else S('stone_brick_stairs', facing='east' if dx < 0 else 'west', half='bottom', shape='straight', waterlogged=False))
            for y in range(2, 8):
                p.set(x, y, z, pane('light_blue' if y < 6 else 'yellow', 'z'))
            p.set(x, 8, z, S('stone_brick_stairs', facing='south', half='top', shape='straight', waterlogged=False)) if False else None
    gable(p, 0, 5, W - 1, D - 1, top + 1, 'slate', 'x', fill=S(stone))
    # 鐘楼(正面、5 × 5)
    tx0, tx1, tz0, tz1 = 4, 8, 0, 4
    ttop = 20
    for y in range(1, ttop + 1):
        for x in range(tx0, tx1 + 1):
            for z in range(tz0, tz1 + 1):
                edge = x in (tx0, tx1) or z in (tz0, tz1)
                if edge:
                    p.set(x, y, z, S(stone2) if (x in (tx0, tx1) and z in (tz0, tz1)) else S(stone))
                else:
                    p.set(x, y, z, AIR if y not in (STORY * 2, STORY * 3 + 1) else planks('dark_oak'))
    for x in range(tx0, tx1 + 1):
        for z in range(tz0, tz1 + 1):
            p.set(x, 0, z, S('polished_andesite'))
    # 入口(鐘楼の下、尖ったアーチ)
    for y in (1, 2, 3):
        for x in (5, 6, 7):
            p.set(x, y, tz0, AIR)
            p.set(x, y, tz1, AIR)
            p.set(x, y, tz1 + 1, AIR)       # 鐘楼の下から身廊へ
            p.used.discard((x, y, tz1 + 1))
    for x in (5, 7):
        p.set(x, 4, tz0, S('stone_brick_stairs', facing='west' if x == 7 else 'east', half='top', shape='straight', waterlogged=False))
    p.set(6, 1, tz0, door('dark_oak', 'south', 'lower'))
    p.set(6, 2, tz0, door('dark_oak', 'south', 'upper'))
    p.doors.append((6, tz0, 'north'))
    for z in range(tz0 + 1, 7):
        p.reserve(6, 1, z)
    # 丸窓(正面の高い所)と鐘楼の口
    for (dx, dy) in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
        p.set(6 + dx, 11 + dy, tz0, pane('yellow' if (dx, dy) == (0, 0) else 'red', 'x'))
    for y in (16, 17):
        for x in (5, 6, 7):
            p.set(x, y, tz0, AIR)
            p.set(x, y, tz1, AIR)
        for z in (1, 2, 3):
            p.set(tx0, y, z, AIR)
            p.set(tx1, y, z, AIR)
    p.set(6, 17, 2, S('gold_block'))      # 鐘の代わり(鐘はブロックエンティティで描くので使わない)
    p.set(6, 18, 2, S('chain', axis='y', waterlogged=False))
    # 尖塔と十字
    y = ttop + 1
    for i in range(6):
        a0, a1 = tx0 - 1 + i if i else tx0 - 1, tx1 + 1 - i if i else tx1 + 1
        if a0 > a1:
            break
        for x in range(a0, a1 + 1):
            for z in range(a0 - tx0 + tz0, a1 - tx0 + tz0 + 1):
                if x in (a0, a1) or z in (a0 - tx0 + tz0, a1 - tx0 + tz0):
                    fc = 'east' if x == a0 else 'west' if x == a1 else ('south' if z == a0 - tx0 + tz0 else 'north')
                    p.set(x, y + i, z, stairs('deepslate_tile_stairs', fc))
                else:
                    p.set(x, y + i, z, S('deepslate_tiles'))
    p.set(6, y + 6, 2, S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    p.set(6, y + 7, 2, S('cobblestone_wall', east='low', west='low', north='none', south='none', up=True, waterlogged=False))
    p.set(5, y + 7, 2, S('cobblestone_wall', east='low', west='none', north='none', south='none', up=False, waterlogged=False))
    p.set(7, y + 7, 2, S('cobblestone_wall', east='none', west='low', north='none', south='none', up=False, waterlogged=False))
    p.set(6, y + 8, 2, S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    # 中: 長椅子(祭壇の方を向く)、祭壇、燭台
    for z in range(8, D - 5, 2):
        for x in list(range(1, 5)) + list(range(8, 12)):
            p.put(x, 1, z, S('dark_oak_stairs', facing='north', half='bottom', shape='straight', waterlogged=False), force=True)
    az = D - 3
    for x in range(4, 9):
        p.set(x, 1, az, S('quartz_block') if x in (4, 8) else S('smooth_quartz_slab', type='top', waterlogged=False) if False else S('quartz_block'))
        p.used.add((x, 1, az))
    p.set(6, 2, az, candle('white', 4))
    p.set(4, 2, az, candle('yellow', 2))
    p.set(8, 2, az, candle('yellow', 2))
    for x in range(1, W - 1):
        p.set(x, 1, D - 2, S('red_carpet')) if False else None
    for z in range(7, D - 3):
        p.set(6, 1, z, S('red_carpet'))
        p.keep.add((6, 1, z))
    p.spot('elsie', 6, 1, az - 1, 180.0)
    for z in (9, 15):
        p.set(6, top - 1, z, lantern(True))
    p.rooms.append(('church', 1, 6, W - 2, D - 2, 1))
    return p, None


# ---- 貸し馬屋(馬房 4 つ・飼い葉と水桶・敷き藁・干し草の屋根裏)

def stable():
    W, D = 15, 10
    sp = Spec(W=W, D=D, floors=1, base='plank', upper='plank', timber='spruce', roof='brown', chimney=None, ridge='x', seed=13)
    p = build_house(sp, 'town1_stable')
    # 大きな入口(正面の真ん中を 3 空ける)
    for x in (W // 2 - 1, W // 2, W // 2 + 1):
        for y in (1, 2, 3):
            p.set(x, y, 0, AIR)
            p.used.discard((x, y, 0))
    for x in range(1, W - 1):
        for z in range(1, D - 1):
            p.set(x, 0, z, S('packed_mud') if (x + z) % 3 else S('coarse_dirt'))
    # 馬房(奥に 4 つ、各 3 × 4)
    stalls_x = [1, 4, 8, 11]
    for i, sx in enumerate(stalls_x):
        for z in range(D - 5, D - 1):
            for x in range(sx, sx + 3):
                p.set(x, 0, z, planks('spruce'))
                # 馬房の中は空気(前は SWEM のおが屑。消した後、何も置かないと隣の馬房の仕切りの柵が中へ入った: 2026-12-09 生成元のずれ。入っている型は空気)
                p.put(x, 1, z, AIR, force=True) if z < D - 2 else None
        for z in range(D - 5, D - 1):
            for x in (sx - 1, sx + 3):
                if 0 < x < W - 1 and p.get(x, 1, z) in (None, AIR) and not any(s <= x < s + 3 for s in stalls_x):   # 隣の馬房の中には立てない
                    p.set(x, 1, z, fence('spruce_fence', north=True, south=True))
                    p.used.add((x, 1, z))
        p.set(sx + 1, 1, D - 6 + 1, S('spruce_fence_gate', facing='north', in_wall=False, open=False, powered=False))
        p.used.add((sx + 1, 1, D - 6 + 1))
        p.set(sx, 1, D - 6 + 1, fence('spruce_fence', east=True, west=True))
        p.set(sx + 2, 1, D - 6 + 1, fence('spruce_fence', east=True, west=True))
        # 厩舎の家具(SWEM のブロック)は消した(依頼者の指示 2026-12-08)。置いていた所は空気のまま(入っている型と同じ)
        for x in (sx, sx + 1, sx + 2):
            p.set(x, 1, D - 2, AIR)
        p.used.update({(sx, 1, D - 2), (sx + 2, 1, D - 2), (sx + 1, 1, D - 2)})
    for z in range(1, 3):
        p.put(1, 1, z, AIR, force=True)
        p.put(W - 2, 1, z, AIR, force=True)
    for z in range(1, 3):
        for x in (2, W - 3):
            p.put(x, 1, z, S('hay_block', axis='y'))
            p.put(x, 2, z, S('hay_block', axis='y'))
    p.spot('tobin', W // 2, 1, 2, 180.0)
    p.rooms.append(('stable', 1, 1, W - 2, D - 2, 1))
    sign_bracket(p, 2, 4, 0, S('hay_block', axis='y'), 'north')
    return p, sp


# ---- 墓地

def cemetery(W=13, D=11):
    p = Plan('town1_cemetery', W, D)
    rnd = p.rnd
    for x in range(W):
        for z in range(D):
            edge = x in (0, W - 1) or z in (0, D - 1)
            p.set(x, 0, z, S('grass_block', snowy=False) if not edge else S('cobblestone'))
            if edge:
                gate = z == 0 and x in (W // 2,)
                if not gate:
                    conn = {}
                    if x in (0, W - 1):
                        conn.update(north='low' if z > 0 else 'none', south='low' if z < D - 1 else 'none')
                    if z in (0, D - 1):
                        conn.update(east='low' if x < W - 1 else 'none', west='low' if x > 0 else 'none')
                    p.set(x, 1, z, wall_block('mossy_cobblestone_wall', **conn, up=(x in (0, W - 1) and z in (0, D - 1)) or x % 4 == 0))
                else:
                    p.set(x, 1, z, S('spruce_fence_gate', facing='north', in_wall=True, open=False, powered=False))
                    p.doors.append((x, z, 'north'))
    for x in range(2, W - 2, 2):
        for z in range(2, D - 2, 3):
            if x == W // 2:
                continue
            p.set(x, 0, z + 1, S('coarse_dirt'))
            kind = rnd.random()
            if kind < 0.4:
                p.set(x, 1, z, S('stone_brick_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
                p.set(x, 2, z, S('stone_brick_wall', east='low', west='low', north='none', south='none', up=True, waterlogged=False)) if rnd.random() < 0.5 else None
            elif kind < 0.8:
                p.set(x, 1, z, S('andesite_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
            else:
                p.set(x, 1, z, S('mossy_stone_brick_slab', type='bottom', waterlogged=False))
            if rnd.random() < 0.3:
                p.set(x, 1, z + 1, S(rnd.choice(['poppy', 'white_tulip', 'lily_of_the_valley', 'oxeye_daisy'])))
    for z in range(1, D - 1):
        p.set(W // 2, 0, z, S('gravel'))
    p.set(W // 2, 1, D - 2, S('stone_bricks'))
    p.set(W // 2, 2, D - 2, S('cobblestone_wall', east='low', west='low', north='none', south='none', up=True, waterlogged=False))
    p.set(W // 2, 3, D - 2, S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    p.set(W // 2 - 1, 2, D - 2, S('cobblestone_wall', east='low', west='none', north='none', south='none', up=False, waterlogged=False))
    p.set(W // 2 + 1, 2, D - 2, S('cobblestone_wall', east='none', west='low', north='none', south='none', up=False, waterlogged=False))
    for (x, z) in ((1, D - 2), (W - 2, D - 2), (1, 1)):
        for y in range(1, 5):
            p.set(x, y, z, log('spruce'))
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                for y in (4, 5, 6):
                    if (dx, dz) != (0, 0) or y > 4:
                        if 0 <= x + dx < W and 0 <= z + dz < D:
                            p.set(x + dx, y, z + dz, leaves('spruce'))
        p.set(x, 7, z, leaves('spruce'))
    p.set(W - 2, 1, 1, lantern(False))
    p.open = True
    return p
