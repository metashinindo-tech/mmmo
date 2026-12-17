#!/usr/bin/env python3
"""最初の町の施設の内装(依頼者の指示 2026-12-08「ギルドと宿屋と店と他の施設もあらかじめ内装を調べてしっかりと合わせて作成して…既存の家にぶち込む」)。
建物の外は変えず、中だけを足す。town1_facilities の各施設の最後に呼ぶ。置くのは空いた所だけ(Plan.put)。

調べた事(docs/notes/p4-town1.md「施設の内装」):
- ギルドの大広間: 暖炉・長い卓と長椅子・奥の壁の垂れ幕・吊るした灯り。依頼の掲示板は入口から近い壁。
- 宿(酒場): 1 階の大部屋に卓と長椅子、長い帳場と止まり木の椅子、後ろに樽と棚、帳場の脇に台所(竈と煙の覆い)、大きな暖炉、上に客室。
- 店: 表に売り台、奥に仕込みの場(雑貨 = 樽と量り・武器 = 研ぎと修理・防具 = 布と鎖)、上が住まい。
- 銀行: 入口から窓口へ赤い敷物、待つ人の長椅子、窓口の奥に記帳の机、奥に金庫。
- 鍛冶屋: 炉と鞴・金床・焼き入れの水桶・砥石・燃料と鉄の置き場・作業台・道具掛け。
"""
from voxel_lib import AIR, S
from town1_lib import (POTTED, STORY, bench, books, candle, chair, counter, couch, crockery, cup, desk, dining_bench, drawer, hood, jam,
                       lantern, oven, plate, side_table, table, trophy)


def put_on(p, x, y, z, s):
    if p.get(x, y, z) in (None, AIR) and (x, y, z) not in p.keep:
        p.set(x, y, z, s)
        p.used.add((x, y, z))


def guild_board(facing, k):
    """ギルドの掲示板(mmmo:guild_board。k = 貼り紙の絵の違い)。"""
    return S('mmmo:guild_board', facing=facing, sheet=k % 4)


def run_shape(facing, i, i0, i1):
    """横に並べた Handcrafted の家具の形(left / middle / right)。i = 並びの位置(x か z)、i0..i1 = 並びの両端。
    北向き = 西が left(町の店の棚と同じ)。南向きは逆、東向き = 北が left、西向きは逆。"""
    if i0 == i1:
        return 'single'
    lo = facing in ('north', 'east')
    if i == i0:
        return 'left' if lo else 'right'
    if i == i1:
        return 'right' if lo else 'left'
    return 'middle'


def carpet(p, cells, color):
    """敷物(歩ける。空けておく所にも敷く)。"""
    for (x, y, z) in cells:
        if p.get(x, y, z) in (None, AIR) and (x, y, z) not in p.used:
            p.set(x, y, z, S(color + '_carpet'))


def hang(p, cells):
    """天井から吊るした灯り(床から 3 段目。下に人が立たない所)。"""
    for (x, z) in cells:
        if p.free(x, STORY - 1, z):
            p.put(x, STORY - 1, z, lantern(True))


def hearth(p, x, z0, wall):
    """壁の暖炉(z0..z0+2、真ん中に火。wall = 背の壁の側 east / west)。"""
    for z in (z0, z0 + 2):
        for y in (1, 2, 3):
            p.put(x, y, z, S('bricks'), force=True)
    p.put(x, 3, z0 + 1, S('bricks'), force=True)
    p.put(x, 1, z0 + 1, S('campfire', facing='west' if wall == 'east' else 'east', lit=True, signal_fire=False, waterlogged=False), force=True)
    p.keep.add((x, 2, z0 + 1))


def long_table(p, wood, x0, x1, z, y=1):
    """長い卓(x0..x1)と両側の長椅子。"""
    for x in range(x0, x1 + 1):
        p.put(x, y, z, table(wood))
        p.put(x, y, z - 1, dining_bench(wood, 'south', run_shape('south', x, x0, x1)))
        p.put(x, y, z + 1, dining_bench(wood, 'north', run_shape('north', x, x0, x1)))
        put_on(p, x, y + 1, z, p.rnd.choice([cup('wood', 'north', 2), plate('wood', 'north', 1), crockery('wood', 'north'), candle('', 2)]))


# ---- ギルド

def guild_hall(p):
    """西の翼(x 1..12、z 1..20。入口 x 6・7、帳場 z 13)の大広間。"""
    p.dressed = True
    hearth(p, 12, 6, 'east')
    long_table(p, 'spruce', 3, 5, 6)
    long_table(p, 'spruce', 8, 10, 6)
    long_table(p, 'spruce', 3, 5, 10)
    long_table(p, 'spruce', 8, 10, 10)
    hang(p, [(4, 6), (9, 6), (4, 10), (9, 10)])
    # 帳場の奥: ギルドの垂れ幕・記帳の机・鉢植え
    for x in (5, 9):
        p.put(x, 3, 20, S('blue_wall_banner', facing='north'))
    p.put(10, 1, 16, desk('dark_oak', 'north'))
    p.put(10, 1, 17, chair('dark_oak', 'north'))
    put_on(p, 10, 2, 16, books('north', 3, 11))
    for (x, z) in ((12, 1), (1, 1), (12, 12)):
        p.put(x, 1, z, S(p.rnd.choice(POTTED)))
    carpet(p, [(x, 1, z) for x in (6, 7) for z in range(1, 13)], 'blue')


def guild_lounge(p, arch1, W, D):
    """東の翼(x arch1+2..W-2、z 1..11)の談話室: 暖炉と長椅子・作戦の卓・本棚・獲物の飾り。"""
    xe = W - 2
    hearth(p, xe, 5, 'east')
    for z in range(5, 8):
        p.put(xe - 3, 1, z, couch('dark_oak', 'east', run_shape('east', z, 5, 7), 'blue'))
    for z in (4, 8):
        p.put(xe - 3, 1, z, side_table('dark_oak', 'east'))
        put_on(p, xe - 3, 2, z, candle('yellow', 3))
    carpet(p, [(x, 1, z) for x in (xe - 2, xe - 1) for z in range(4, 9)], 'brown')
    # 作戦の卓(2 × 2、周りに椅子 8)
    tx, tz = arch1 + 4, 6
    for dx in (0, 1):
        for dz in (0, 1):
            p.put(tx + dx, 1, tz + dz, table('dark_oak'))
    put_on(p, tx, 2, tz, books('north', 2, 4))
    put_on(p, tx + 1, 2, tz + 1, candle('white', 2))
    put_on(p, tx + 1, 2, tz, S('lantern', hanging=False, waterlogged=False))
    for d in (0, 1):
        p.put(tx - 1, 1, tz + d, chair('dark_oak', 'east', 'red'))
        p.put(tx + 2, 1, tz + d, chair('dark_oak', 'west', 'red'))
        p.put(tx + d, 1, tz - 1, chair('dark_oak', 'south', 'red'))
        p.put(tx + d, 1, tz + 2, chair('dark_oak', 'north', 'red'))
    p.put(arch1 + 2, 1, 9, S('cartography_table'))
    p.put(arch1 + 2, 1, 10, S('lectern', facing='east', has_book=False, powered=False))
    # 仕切りの壁の前の本棚と、西の壁の獲物の飾り
    for x in list(range(arch1 + 2, arch1 + 5)) + list(range(xe - 2, xe + 1)):
        for y in (1, 2):
            p.put(x, y, 11, S('bookshelf'))
    for (z, name) in ((6, 'wolf'), (8, 'bear')):
        p.put(arch1 + 2, 2, z, trophy(name, 'east'))
    hang(p, [(tx, tz), (xe - 2, 6)])
    # ギルド長の部屋: 敷物・垂れ幕・客の長椅子
    p.put(W - 6, 3, D - 2, S('blue_wall_banner', facing='north'))
    for z in (14, 15):
        p.put(arch1 + 2, 1, z, couch('dark_oak', 'east', run_shape('east', z, 14, 15), 'red'))
    carpet(p, [(x, 1, z) for x in range(W - 9, W - 3) for z in range(14, 18)], 'red')


# ---- 宿

def inn_bar(p, W, D, bx0, bz):
    """酒場: 帳場の前の止まり木の椅子・帳場の脇の台所・吊るした灯り。"""
    p.dressed = True
    for x in range(bx0 + 1, W - 1):
        p.put(x, 1, bz - 1, chair('spruce', 'south', 'red'))
    p.put(W - 2, 1, bz + 1, oven('west'))
    put_on(p, W - 2, 2, bz + 1, hood('west'))
    p.put(W - 2, 1, bz + 2, counter('spruce', 'west', 'smooth_stone', 2))
    put_on(p, W - 2, 2, bz + 2, crockery('wood', 'west'))
    for x in range(bx0 + 1, W - 1):
        put_on(p, x, 3, D - 2, S('lantern', hanging=False, waterlogged=False)) if x % 2 else None
    hang(p, [(3, 3), (7, 3), (11, 3), (3, 7)])
    for (x, z) in ((1, 1), (W - 2, 1)):
        p.put(x, 1, z, S(p.rnd.choice(POTTED)))


# ---- 店

SHOP_TOP = {
    'general': lambda r: r.choice([jam('north', 2), cup('white', 'north', 2), crockery('wood', 'north'), S(r.choice(POTTED)), candle('', 2)]),
    'weapon': lambda r: r.choice([S('lightning_rod', facing='east', powered=False, waterlogged=False), S('lightning_rod', facing='up', powered=False, waterlogged=False)]),
    'armor': lambda r: r.choice([S('iron_trapdoor', facing='north', half='bottom', open=False, powered=False, waterlogged=False),
                                 S('chain', axis='x', waterlogged=False), S('heavy_weighted_pressure_plate', power=0)]),
}
SHOP_BACK = {
    'general': [S('barrel', facing='up', open=False), S('composter', level=6), S('barrel', facing='up', open=False)],
    'weapon': [S('grindstone', face='floor', facing='east'), S('anvil', facing='north'), S('barrel', facing='up', open=False)],
    'armor': [S('loom', facing='east'), S('anvil', facing='north'), S('barrel', facing='up', open=False)],
}


def shop_room(p, W, D, zc, kind):
    """店の 1 階: 売り台の上の品・奥の仕込みの場・吊るした灯り。"""
    p.dressed = True
    for x in range(1, W - 1):
        if x % 2 == 0:
            put_on(p, x, 2, zc, SHOP_TOP[kind](p.rnd))
    for i, s in enumerate(SHOP_BACK[kind]):
        p.put(1, 1, zc + 1 + i, s)
    hang(p, [(2, 2), (W - 3, 2)])


# ---- 銀行

def bank_hall(p, W, D, zc):
    """銀行の 1 階: 窓口へ赤い敷物・待つ人の長椅子・窓口の奥の記帳の机・吊るした灯り。"""
    p.dressed = True
    mid = W // 2
    for x0, x1 in ((2, 4), (W - 5, W - 3)):
        for x in range(x0, x1 + 1):
            p.put(x, 1, 3, bench('dark_oak', 'south', run_shape('south', x, x0, x1), 'red'))
    for (x, z) in ((1, 1), (W - 2, 1), (1, zc - 1), (W - 2, zc - 1)):
        p.put(x, 1, z, S(p.rnd.choice(POTTED)))
    for x in (2, W - 3):
        p.put(x, 1, zc + 2, desk('dark_oak', 'north'))
        p.put(x, 1, zc + 3, chair('dark_oak', 'north'))
        put_on(p, x, 2, zc + 2, books('north', 2, x))
    hang(p, [(3, 2), (W - 4, 2)])
    carpet(p, [(x, 1, z) for x in (mid - 1, mid, mid + 1) for z in range(1, zc)], 'red')


# ---- 鍛冶屋

def smithy(p, x0, x1, D, fx, fz):
    """鍛冶屋の作業場: 鞴(炉の脇のピストン)・燃料の石炭・鉄の置き場・作業台・道具掛け。"""
    p.dressed = True
    p.put(fx + 2, 1, fz, S('piston', facing='west', extended=False))
    for (x, z) in ((x1 - 1, fz), (x1 - 1, fz - 1)):
        p.put(x, 1, z, S('coal_block'))
    put_on(p, x1 - 1, 2, fz, S('coal_block'))
    p.put(x1 - 1, 1, fz - 2, S('raw_iron_block'))
    p.put(x1 - 1, 1, fz - 3, S('crafting_table'))
    for z in (fz - 1, fz):
        p.put(x0 + 1, 1, z, S('barrel', facing='up', open=False))
        put_on(p, x0 + 1, 2, z, S('lightning_rod', facing='up', powered=False, waterlogged=False))


# ---- 鑑定士・不動産屋

def appraiser_room(p, cx, cz):
    p.dressed = True
    carpet(p, [(x, 1, z) for x in range(cx - 2, cx + 3) for z in range(cz - 2, cz + 3)], 'purple')
    for (x, z) in ((cx - 1, cz - 1), (cx + 1, cz - 1)):
        p.put(x, 1, z, table('dark_oak'))
        put_on(p, x, 2, z, candle('purple', 3))


def estate_room(p, W):
    p.dressed = True
    p.put(W // 2, 1, 4, chair('spruce', 'south', 'green'))
    for (x, z) in ((1, 1), (W - 2, 1)):
        p.put(x, 1, z, S(p.rnd.choice(POTTED)))


# ---- 他の町の施設(依頼者の指示 2026-12-08「他の地域にも作ろう」): 部屋の役目から、空いた所へ同じ考えで足す

DRESS = {'guild': 'guild', 'inn': 'inn', 'tavern': 'inn', 'teahouse': 'inn', 'dining': 'inn', 'bank': 'bank', 'vault': None, 'shop': 'shop',
         'trade': 'shop', 'apothecary': 'shop', 'smith': 'smith', 'smithy': 'smith', 'appraiser': 'appraiser', 'office': 'office'}
FACILITIES = ('guild', 'inn', 'bank', 'shop', 'smith', 'appraiser', 'identify', 'office', 'trade', 'teahouse')   # 施設の型の名前(家の中の「店」「作業場」の部屋は飛ばす)
STEP = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}
OPP = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}
SEE_THROUGH = ('glass', 'pane', 'door', 'fence', 'bars', 'air', 'banner', 'lantern', 'chain', 'torch', 'sign', 'carpet', 'slab', 'stairs', 'ladder')


def _name(s):
    return '' if s in (None, AIR) else s.split('[')[0].split(':')[-1]


def _wall(p, x, y, z):
    """掲示板の背にできる壁(透けない塊)。"""
    n = _name(p.get(x, y, z))
    return n != '' and not any(k in n for k in SEE_THROUGH)


def _open(p, x, y, z):
    return p.free(x, y, z) or 'carpet' in _name(p.get(x, y, z))


def _corridor(p):
    """戸から奥へ真っすぐの通り道(幅 3)。家具を置かない。"""
    out = set()
    for (dx, dz, facing) in p.doors:
        sx, sz = STEP.get(OPP.get(facing, 'south'), (0, 1))
        for i in range(1, max(p.W, p.D)):
            cx, cz = dx + sx * i, dz + sz * i
            for w in (-1, 0, 1):
                out.add((cx + w * abs(sz), cz + w * abs(sx)))
    return out


def dress_rooms(p):
    """施設の型(名前が FACILITIES)の部屋の役目(p.rooms)ごとに内装を足す。最初の町のように手で作った建物(p.dressed)は飛ばす。置くのは空いた所だけ。"""
    if getattr(p, 'dressed', False) or not any('_' + k in p.st.name for k in FACILITIES):
        return
    path = _corridor(p)
    for (role, x0, z0, x1, z1, y) in list(p.rooms):
        kind = DRESS.get(role)
        if kind is None or x1 - x0 < 2 or z1 - z0 < 2:
            continue
        room = (x0, z0, x1, z1, y)
        if kind == 'guild':
            wall_boards(p, room)
            table_sets(p, room, path, 2)
        elif kind == 'inn':
            stools(p, room, path)
            table_sets(p, room, path, 1)
        elif kind == 'shop':
            counter_tops(p, room, 'general')
        elif kind == 'bank':
            counter_tops(p, room, 'bank')
        elif kind == 'smith':
            smith_stock(p, room, path)
        elif kind == 'appraiser':
            counter_tops(p, room, 'appraiser')
        corners(p, room, path)
    p.dressed = True


def _wall_runs(p, room):
    """壁沿いの列(4 辺)。各列 = [(x, z, 表の向き)]。"""
    x0, z0, x1, z1, y = room
    sides = [([(x, z0) for x in range(x0, x1 + 1)], 'south', (0, -1)), ([(x, z1) for x in range(x0, x1 + 1)], 'north', (0, 1)),
             ([(x0, z) for z in range(z0, z1 + 1)], 'east', (-1, 0)), ([(x1, z) for z in range(z0, z1 + 1)], 'west', (1, 0))]
    out = []
    for cells, facing, (bx, bz) in sides:
        run = []
        for (x, z) in cells:
            fx, fz = x - bx, z - bz
            ok = (all(p.free(x, y + d, z) for d in (1, 2)) and all(_wall(p, x + bx, y + d, z + bz) for d in (1, 2))
                  and all(_open(p, fx, y + d, fz) for d in (0, 1, 2)) and (x, y, z) not in p.keep)
            if ok:
                run.append((x, z, facing))
            else:
                if run:
                    out.append(run)
                run = []
        if run:
            out.append(run)
    return out


def wall_boards(p, room, most=8):
    """ギルドの掲示板: 一番長い壁沿いの列に 2 段(最大 most 枚の幅)。前は空ける。"""
    y = room[4]
    runs = sorted(_wall_runs(p, room), key=len, reverse=True)
    if not runs or len(runs[0]) < 2:
        return 0
    run = runs[0]
    if len(run) > most:
        k = (len(run) - most) // 2
        run = run[k:k + most]
    for i, (x, z, facing) in enumerate(run):
        for d in (1, 2):
            p.put(x, y + d, z, guild_board(facing, x * 3 + z + d))
        bx, bz = STEP[facing]
        p.reserve(x + bx, y, z + bz, 3)
    return len(run)


def table_sets(p, room, path, most):
    """空いた広い所(5 × 5)に卓と椅子 4。通り道と戸の前は避ける。"""
    x0, z0, x1, z1, y = room
    placed = []
    for cz in range(z0 + 2, z1 - 1):
        for cx in range(x0 + 2, x1 - 1):
            if len(placed) >= most:
                return
            if any(abs(cx - a) < 5 and abs(cz - b) < 5 for (a, b) in placed):
                continue
            cells = [(cx + dx, cz + dz) for dx in range(-2, 3) for dz in range(-2, 3)]
            if any(c in path for c in cells) or not all(p.free(a, y + d, b) for (a, b) in cells for d in (0, 1)):
                continue
            p.put(cx, y, cz, table('spruce'))
            put_on(p, cx, y + 1, cz, p.rnd.choice([cup('wood', 'north', 2), plate('wood', 'north', 1), candle('', 2)]))
            for (dx, dz, f) in ((-1, 0, 'east'), (1, 0, 'west'), (0, -1, 'south'), (0, 1, 'north')):
                p.put(cx + dx, y, cz + dz, chair('spruce', f, 'red'))
            placed.append((cx, cz))


def _counters(p, room):
    x0, z0, x1, z1, y = room
    return [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) if 'counter' in _name(p.get(x, y, z))]


def stools(p, room, path):
    """帳場の客の側に止まり木の椅子(1 つおき。帳場に寄れる隙間を残す)。"""
    x0, z0, x1, z1, y = room
    for i, (x, z) in enumerate(sorted(_counters(p, room))):
        if i % 2:
            continue
        for facing, (dx, dz) in STEP.items():
            cx, cz = x + dx, z + dz
            if not (x0 <= cx <= x1 and z0 <= cz <= z1) or (cx, cz) in path:
                continue
            if all(p.free(cx, y + d, cz) for d in (0, 1)) and all(p.free(cx + dx, y + d, cz + dz) for d in (0, 1)):
                p.put(cx, y, cz, chair('spruce', OPP[facing], 'red'))
                break


TOPS = {
    'general': lambda r: r.choice([jam('north', 2), cup('white', 'north', 2), crockery('wood', 'north'), S(r.choice(POTTED)), candle('', 2)]),
    'bank': lambda r: r.choice([books('north', 2, r.randint(0, 9)), S('gold_block'), candle('white', 1)]),
    'appraiser': lambda r: r.choice([candle('purple', 3), S('amethyst_cluster', facing='up', waterlogged=False), books('north', 2, r.randint(0, 9))]),
}


def counter_tops(p, room, kind):
    """売り台・窓口の上の品(1 つおき)。"""
    y = room[4]
    for i, (x, z) in enumerate(sorted(_counters(p, room))):
        if i % 2 == 0:
            put_on(p, x, y + 1, z, TOPS[kind](p.rnd))


def smith_stock(p, room, path):
    """鍛冶場の壁沿いに燃料の石炭・鉄の塊・作業台・剣を挿した樽(空いた壁際へ)。"""
    y = room[4]
    stock = [S('coal_block'), S('raw_iron_block'), S('crafting_table'), S('barrel', facing='up', open=False)]
    for run in _wall_runs(p, room):
        for (x, z, facing) in run:
            if not stock or (x, z) in path:
                continue
            if p.put(x, y, z, stock[0]):
                if _name(stock[0]) == 'barrel':
                    put_on(p, x, y + 1, z, S('lightning_rod', facing='up', powered=False, waterlogged=False))
                stock.pop(0)


def corners(p, room, path):
    """部屋の隅に鉢植え(空いていて、通り道でない所)。"""
    x0, z0, x1, z1, y = room
    for (x, z) in ((x0, z0), (x1, z0), (x0, z1), (x1, z1)):
        if (x, z) not in path and all(p.free(x, y + d, z) for d in (0, 1)):
            p.put(x, y, z, S(p.rnd.choice(POTTED)))
