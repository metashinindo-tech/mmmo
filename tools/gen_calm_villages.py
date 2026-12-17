#!/usr/bin/env python3
"""カルム荒野の村 5 つ(world/CalmVillages)の建物の作り直し(依頼者の指示 2026-11-19「つぎへ」)。
最初の町と同じ作り方(全部の建物の全部の部屋に内装と照明・NPC は建物の中・意味のある施設にだけ看板)。村の形と見た目は依頼者の決定 2026-11-14 のまま。
  ハフラ: 丸屋根の商人の小屋(ラニア、店)と地上の家 2 軒(ムーサ)。竪穴と横穴の部屋は今のまま Java。
  ガルファ: 丘の麓の家 6 軒(ユースフ、ミナの店)。倉の輪(ghorfa)は Java(倉の中に樽と飼い葉と灯りを足す)。
  アザル: 黒い天幕 7 張り(中に織物・腰掛け・卓・樽・灯り。ナディムの天幕は売り台と看板、アジーズは天幕の中)。
  ハワ: 風の塔の家 8 軒(2 階、家ごとの風の塔は屋根の上。ファラ、サーミの店)。貯水槽・四方の風の塔・井戸穴は Java。
  セルカ: 調査隊の白い天幕 4 張り(7×5 に広げ、横の幕を張る。オルハンの調べ物の天幕、タマルの物資の天幕、寝床の天幕、食事の天幕)。発掘の遺跡は Java。
書く物: mmmo_stamps/<村>_<建物>.stamp・<村>_ground.stamp・<村>.json、tools/preview/<村>2_iso_se.png
使い方: python3 tools/gen_calm_villages.py [hufra|garfa|azal|hawa|selka ...] [--fast]
"""
import math
import os
import random
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_calm_towns as K
import gen_calmard as C
import gen_villages as V
import town1_facilities as F
import town1_lib as L
from voxel_lib import AIR, Stamp, S

FAST = '--fast' in sys.argv
FACE, DIRS = C.FACE, C.DIRS
wcells = C.wcells
BARREL = K.BARREL
ADOBE = [('smooth_sandstone', 'sandstone', 'cut_sandstone'), ('smooth_sandstone', 'sandstone', 'orange_terracotta'),
         ('sandstone', 'smooth_sandstone', 'cut_sandstone'), ('smooth_sandstone', 'cut_sandstone', 'sandstone')]
R = 42


def jround(x):
    """Java の Math.round。"""
    return math.floor(x + 0.5)


def house(name, box, door, floors, seed, ground_role, roles=('bedroom',)):
    C.WALLS, C.BANDS = ADOBE, ['polished_granite']
    return C.tower(name, box, door, floors, seed, list(roles), ground_role=ground_role)


def shop_house(name, box, door, floors, npc, seed, symbol=BARREL):
    """店の家: 1 階 = 売り台(扉と平行)・奥の棚・品、2 階 = 住まい。看板。"""
    p = house(name, box, door, floors, seed, 'none')
    f, W, D = K.frame(box, door)
    K.counter_line(p, f, 1, 0, W - 1, W - 1, FACE[door], 'jungle')
    u, v = f(1, 2)
    p.spot(npc, u, 1, v, L.yaw_of(FACE[door]))
    for a in range(W):
        u, v = f(a, D - 1)
        if p.free(u, 1, v):
            p.put(u, 1, v, L.shelf('jungle', FACE[door]) if a % 2 else BARREL)
    for b in range(2, D - 1):
        u, v = f(W - 1, b)
        if p.free(u, 1, v):
            p.put(u, 1, v, BARREL)
    u0, v0, u1, v1 = box
    p.rooms.append(('shop', u0 + 1, v0 + 1, u1 - 1, v1 - 1, 1))
    K.sign(p, box, door, 2, symbol, y=5)
    return p


def put_npc(p, box, npc, door):
    cells = sorted(wcells(box[0] + 1, box[1] + 1, box[2] - 1, box[3] - 1), key=lambda c: math.hypot(c[0] - (box[0] + box[2]) / 2, c[1] - (box[1] + box[3]) / 2))
    x, z = V.find_spot(p, cells, 1)
    p.spot(npc, x, 1, z, L.yaw_of(FACE[door]))


def ground(name, pl, rock, inside, mod=11):
    """道(東西と南北の 5 幅)の縁の灯り。"""
    g = Stamp(name + '_ground')
    cells = {(u, v) for u in range(-R, R + 1) for v in range(-R, R + 1) if (abs(u) <= 2 or abs(v) <= 2) and inside(u, v) and abs(u) + abs(v) > 6
             and not any(rock(u + a, 1, v + b) or rock(u + a, 2, v + b) for a in (-1, 0, 1) for b in (-1, 0, 1))}
    K.lamps(g, cells, K.busy_of(pl, 2), mod)
    return g


def post_sign(p, u, v, symbol, side):
    """立て札の看板(柱・腕木・鎖の先の印)。"""
    du, dv = side
    for y in range(1, 5):
        p.set(u, y, v, L.fence('dark_oak_fence'))
    p.set(u + du, 4, v + dv, L.fence('dark_oak_fence'))
    p.set(u + du, 3, v + dv, S('chain', axis='y', waterlogged=False))
    p.set(u + du, 2, v + dv, symbol)


# ---- ハフラ

def hufra():
    pl = []
    box = (-3, -34, 3, -28)
    p = shop_house('hufra_shop', box, 2, 1, 'rania', 41)
    # 白い丸屋根(屋上の胸壁の内)
    cu, cv = 0, -31
    for (u, v) in wcells(cu - 3, cv - 3, cu + 3, cv + 3):
        d = math.hypot(u - cu, v - cv)
        for y in range(0, 4):
            r = math.sqrt(max(0.0, 3.5 * 3.5 - y * y))
            if d <= r and (d > r - 1.3 or y == 3) and not (u in (box[0], box[2]) or v in (box[1], box[3])):
                p.set(u, p.h + 1 + y, v, L.lantern(False) if y == 3 and d < 0.6 else S('calcite'))
    p.set(p.lad[0], p.h + 1, p.lad[1], AIR)
    K.place(pl, 'shop', p)
    h0 = house('hufra_h0', (-34, -3, -28, 3), 1, 1, 42, 'living')
    put_npc(h0, (-34, -3, -28, 3), 'moussa', 1)
    K.place(pl, 'house_0', h0, 'house')
    K.place(pl, 'house_1', house('hufra_h1', (28, -3, 34, 3), 3, 1, 43, 'kitchen'), 'house')
    PITS, PIT_R = [(-18, -12), (16, -14), (-16, 16), (18, 14)], 5

    def rock(u, y, v):
        return any(math.hypot(u - a, v - b) < PIT_R + 1.3 for (a, b) in PITS) and y == 1
    return K.export('hufra', pl, ground('hufra', pl, rock, lambda u, v: math.hypot(u, v) < R - 1), lambda u, v: math.hypot(u, v) < R - 1, lambda u, v: 0, (0, 1), rock, fast=FAST)


# ---- ガルファ

def garfa():
    pl = []
    specs = [('garfa_h0', (-34, -14, -28, -8), 1, 1), ('garfa_h1', (28, -14, 34, -8), 3, 1), ('garfa_h2', (-24, 20, -18, 26), 1, 2),
             ('garfa_h3', (18, 20, 24, 26), 3, 2), ('garfa_h4', (-6, 31, 0, 36), 0, 1), ('garfa_h5', (6, 31, 12, 36), 0, 1)]
    for k, (nm, box, door, fl) in enumerate(specs):
        if nm == 'garfa_h5':
            p = shop_house(nm, box, door, fl, 'mina', 50 + k)
        else:
            p = house(nm, box, door, fl, 50 + k, ['living', 'kitchen', 'workshop'][k % 3], ['bedroom'])
            if nm == 'garfa_h4':
                put_npc(p, box, 'yusuf', door)
        K.place(pl, 'house_%d' % k, p, 'facility' if nm == 'garfa_h5' else 'house')

    def top(u, v):
        d = math.hypot(u, v + 6)
        if abs(u) <= 2 and v > -6:
            return 0 if d >= 20 else int(min(4, math.floor(20 - d) + 1)) if d >= 16 else 4
        return 4 if d < 20 else 0

    def rock(u, y, v):
        return max(abs(u), abs(v + 6)) <= 11
    return K.export('garfa', pl, ground('garfa', pl, rock, lambda u, v: math.hypot(u, v) < R - 1), lambda u, v: math.hypot(u, v) < R - 1, top, (0, 27), rock, fast=FAST)


# ---- アザル

def azal_tents():
    t = []
    for i in range(7):
        a = i * math.pi * 2 / 7 + 0.35
        u, v = jround(math.cos(a) * 21), jround(math.sin(a) * 21)
        if abs(u) <= 4 or abs(v) <= 4:
            continue
        door = (3 if u > 0 else 1) if abs(u) > abs(v) else (0 if v > 0 else 2)
        t.append((u, v, door))
    return t


def tent_frame(cu, cv, door):
    """天幕の座標: a = 棟に沿って(−3〜3)、b = 口からの奥(口の列 0〜奥の幕 4)。"""
    du, dv = DIRS[door]
    if door % 2 == 0:
        return lambda a, b: (cu + a, cv + du * 0 + (2 - b) * dv)
    return lambda a, b: (cu + (2 - b) * du, cv + a)


def black_tent(name, cu, cv, door, kind, npc, seed):
    """黒い天幕(7×5): 棟(高さ 5)から両脇へ下がる布、奥と両端は布で閉じ、口は開く。柱は柵。床は色の織物。
    中: 奥に樽と飼い葉と棚、真ん中に低い卓と腰掛け、灯り。商人の天幕は売り台と品、口の脇に看板。"""
    p = L.Plan(name, 1, 1)
    f = tent_frame(cu, cv, door)
    rnd = random.Random(seed)
    for a in range(-3, 4):
        for b in range(0, 5):
            u, v = f(a, b)
            across = abs(b - 2)
            roof = 5 - across
            cloth = S('brown_wool') if (a + b) % 3 == 0 else S('black_wool')
            p.set(u, roof, v, cloth)
            for y in range(1, roof):
                p.set(u, y, v, AIR)
            if b == 4 or (abs(a) == 3 and b > 0):
                for y in range(1, roof):
                    p.set(u, y, v, cloth)
                    p.used.add((u, y, v))
            if abs(a) == 3 and b == 0:
                for y in range(1, roof):
                    p.set(u, y, v, L.fence('spruce_fence'))
                    p.used.add((u, y, v))
            if abs(a) <= 2 and 1 <= b <= 3:
                p.set(u, 0, v, S(['red_wool', 'orange_wool', 'yellow_wool'][a % 3]))
    sp_ = L.Spec(wood='jungle')
    out = FACE[door]
    p.keep.update({(f(0, b)[0], y, f(0, b)[1]) for b in (0, 1) for y in (1, 2)})
    if kind == 'shop':
        for a in range(-2, 3):
            u, v = f(a, 2)
            if a == 2:
                p.keep.update({(u, 1, v), (u, 2, v)})
                continue
            p.put(u, 1, v, L.counter('jungle', out, 'jungle_planks', 1 + a % 3), force=True)
        u, v = f(-1, 3)
        p.spot(npc, u, 1, v, L.yaw_of(out))
        for a in (0, 1, 2):
            u, v = f(a, 3)
            p.put(u, 1, v, BARREL if a != 1 else L.shelf('jungle', out))
        su, sv = f(4, 0)
        post_sign(p, su, sv, BARREL, DIRS[(door + 1) % 4] if door % 2 == 0 else DIRS[(door + 1) % 4])
    else:
        for (a, s_) in ((-2, BARREL), (-1, S('hay_block', axis='y')), (1, L.shelf('jungle', out)), (2, BARREL)):
            u, v = f(a, 3)
            p.put(u, 1, v, s_)
        u, v = f(1, 2)
        p.put(u, 1, v, L.table('jungle'), force=True)
        F.put_on(p, u, 2, v, L.cup('wood', 'north', 2))
        for (a, b, fc) in ((2, 2, FACE[(door + 3) % 4] if door % 2 == 0 else FACE[(door + 1) % 4]),):
            uu, vv = f(a, b)
            p.put(uu, 1, vv, L.chair('jungle', fc, rnd.choice(['red', 'yellow'])))
        if npc:
            u, v = f(-1, 2)
            p.spot(npc, u, 1, v, L.yaw_of(out))
    u, v = f(0, 2)
    p.set(u, 4, v, L.lantern(True))
    cells = [f(a, b) for a in range(-2, 3) for b in range(1, 4)]
    us, vs = [c[0] for c in cells], [c[1] for c in cells]
    p.rooms.append(('tent', min(us), min(vs), max(us), max(vs), 1))
    ou, ov = f(0, 0)
    p.doors.append((ou, ov, out))
    allc = [f(a, b) for a in range(-3, 4) for b in range(0, 5)]
    p.box_ = (min(c[0] for c in allc), min(c[1] for c in allc), max(c[0] for c in allc), max(c[1] for c in allc))
    return p


def azal():
    pl = []
    for k, (u, v, door) in enumerate(azal_tents()):
        kind, npc = ('shop', 'nadim') if (u, v) == (20, 7) else ('home', 'aziz' if (u, v) == (7, 20) else None)
        p = black_tent('azal_t%d' % k, u, v, door, kind, npc, 70 + k)
        K.place(pl, 't%d' % k, p, 'facility' if kind == 'shop' else 'house', 'tent')

    def rock(u, y, v):
        for (pu, pv) in ((-16, -25), (19, 24)):
            if abs(u - pu) <= 5 and abs(v - pv) <= 4 and (abs(u - pu) == 5 or abs(v - pv) == 4) and not (u == pu and v - pv == 4):
                return y == 1
        return False
    return K.export('azal', pl, ground('azal', pl, rock, lambda u, v: math.hypot(u, v) < 31), lambda u, v: math.hypot(u, v) < 31, lambda u, v: 0, (0, 7), rock, fast=FAST)


# ---- ハワ

def wind_tower(p, wu, wv, base, top):
    """家ごとの風の塔(3×3、屋根 base から top まで。上の 4 段に縦の切り込み、上に平らな笠)。"""
    rnd = random.Random(wu * 31 + wv)
    for (u, v) in wcells(wu - 1, wv - 1, wu + 1, wv + 1):
        du, dv = u - wu, v - wv
        mid = du == 0 and dv == 0
        for y in range(base + 1, top + 1):
            s_ = S(rnd.choice(['smooth_sandstone', 'sandstone', 'cut_sandstone']))
            if mid:
                s_ = AIR if y > top - 5 else s_
            elif top - 5 < y < top and (du == 0 or dv == 0):
                s_ = L.fence('jungle_fence')
            if y == top - 6 and not mid:
                s_ = C.tile(u, v)
            p.set(u, y, v, s_)
        p.set(u, top + 1, v, S('cut_sandstone'))
        if not mid and (du + dv) % 2 == 0:
            p.set(u, top + 2, v, S('smooth_sandstone'))


def hawa():
    pl = []
    specs = [('hawa_h0', (-30, -14, -24, -8), 1), ('hawa_h1', (24, -14, 30, -8), 3), ('hawa_h2', (-30, 2, -24, 8), 1), ('hawa_h3', (24, 2, 30, 8), 3),
             ('hawa_h4', (-20, 20, -14, 26), 1), ('hawa_h5', (14, 20, 20, 26), 3), ('hawa_h6', (-16, -30, -10, -24), 2), ('hawa_h7', (10, -30, 16, -24), 2)]
    for k, (nm, box, door) in enumerate(specs):
        if nm == 'hawa_h5':
            p = shop_house(nm, box, door, 2, 'sami', 80 + k)
        else:
            p = house(nm, box, door, 2, 80 + k, ['living', 'kitchen', 'workshop', 'living'][k % 4], ['bedroom', 'study'] if k % 2 else ['bedroom'])
            if nm == 'hawa_h4':
                put_npc(p, box, 'farah', door)
        u0, v0, u1, v1 = box
        back = {0: [(u0 + 1, v1 - 1), (u1 - 1, v1 - 1)], 2: [(u0 + 1, v0 + 1), (u1 - 1, v0 + 1)], 1: [(u0 + 1, v0 + 1), (u0 + 1, v1 - 1)],
                3: [(u1 - 1, v0 + 1), (u1 - 1, v1 - 1)]}[door]
        wu, wv = [c for c in back if c != p.lad][0]
        wind_tower(p, wu, wv, p.h, p.h + 7)
        K.place(pl, 'house_%d' % k, p, 'facility' if nm == 'hawa_h5' else 'house')

    def rock(u, y, v):
        if math.hypot(u, v + 8) <= 7.5:
            return True
        return any(abs(u - a) <= 1 and abs(v - b) <= 1 for (a, b) in ((-9, -16), (9, -16), (-9, 0), (9, 0))) and y <= 16
    return K.export('hawa', pl, ground('hawa', pl, rock, lambda u, v: math.hypot(u, v) < R - 1), lambda u, v: math.hypot(u, v) < R - 1, lambda u, v: 0, (0, 15), rock, fast=FAST)


# ---- セルカ

def canvas_tent(name, cu, cv, door, kind, npc, seed):
    """調査隊の白い帆布の天幕(7×5): 四隅と口の柱、切妻の布の屋根(棟 5)、横と奥に幕(口の 3 幅は開く)、床は板。"""
    p = L.Plan(name, 1, 1)
    f = tent_frame(cu, cv, door)
    out = FACE[door]
    for a in range(-3, 4):
        for b in range(0, 5):
            u, v = f(a, b)
            roof = 5 - abs(b - 2)
            p.set(u, 0, v, L.planks('spruce'))
            p.set(u, roof, v, S('white_wool'))
            for y in range(1, roof):
                p.set(u, y, v, AIR)
            post = abs(a) == 3 and b in (0, 4) or b == 0 and abs(a) == 2
            if post:
                for y in range(1, roof):
                    p.set(u, y, v, L.fence('spruce_fence'))
                    p.used.add((u, y, v))
            elif b == 4 or abs(a) == 3:
                for y in range(1, roof):
                    p.set(u, y, v, S('white_wool') if y > 1 or b == 4 else S('light_gray_wool'))
                    p.used.add((u, y, v))
    p.keep.update({(f(0, b)[0], y, f(0, b)[1]) for b in (0, 1) for y in (1, 2)})
    sp = L.Spec(wood='spruce')
    side = FACE[(door + 1) % 4]
    if kind == 'study':
        items = [(-2, 3, L.desk('spruce', out)), (-2, 2, L.chair('spruce', FACE[(door + 2) % 4], 'blue')), (-1, 3, S('bookshelf')),
                 (1, 3, S('cartography_table')), (2, 3, S('lectern', facing=out, has_book=True, powered=False)), (2, 1, BARREL)]
        spot = (1, 2)
    elif kind == 'shop':
        items = [(a, 2, L.counter('spruce', out, 'spruce_planks', 1 + a % 3)) for a in (-2, -1, 0, 1)] + [(-2, 3, BARREL), (0, 3, BARREL),
                                                                                                       (1, 3, L.shelf('spruce', out)), (2, 3, BARREL)]
        spot = (-1, 3)
    elif kind == 'bunk':
        items = [(-2, 3, L.bed('spruce', FACE[(door + 2) % 4], 'head', 'white')), (-2, 2, L.bed('spruce', FACE[(door + 2) % 4], 'foot', 'white')),
                 (2, 3, L.bed('spruce', FACE[(door + 2) % 4], 'head', 'white')), (2, 2, L.bed('spruce', FACE[(door + 2) % 4], 'foot', 'white')),
                 (-1, 3, L.nightstand('spruce', out)), (1, 3, BARREL), (0, 3, BARREL)]
        spot = None
    else:
        items = [(0, 2, L.table('spruce')), (-1, 2, L.chair('spruce', side, 'none')), (1, 2, L.chair('spruce', FACE[(door + 3) % 4], 'none')),
                 (-2, 3, S('smoker', facing=out, lit=False)), (-1, 3, BARREL), (2, 3, BARREL), (1, 3, L.shelf('spruce', out))]
        spot = None
    for (a, b, s_) in items:
        u, v = f(a, b)
        p.put(u, 1, v, s_, force=True)
    if kind == 'shop':
        u, v = f(2, 2)
        p.keep.update({(u, 1, v), (u, 2, v)})
    if npc and spot:
        u, v = f(*spot)
        p.spot(npc, u, 1, v, L.yaw_of(out))
    u, v = f(0, 2)
    p.set(u, 4, v, L.lantern(True))
    if kind == 'shop':
        su, sv = f(4, 0)
        post_sign(p, su, sv, BARREL, DIRS[(door + 1) % 4])
    cells = [f(a, b) for a in range(-2, 3) for b in range(1, 4)]
    p.rooms.append(('tent', min(c[0] for c in cells), min(c[1] for c in cells), max(c[0] for c in cells), max(c[1] for c in cells), 1))
    ou, ov = f(0, 0)
    p.doors.append((ou, ov, out))
    allc = [f(a, b) for a in range(-4, 5) for b in range(0, 5)]
    p.box_ = (min(c[0] for c in allc), min(c[1] for c in allc), max(c[0] for c in allc), max(c[1] for c in allc))
    return p


def selka():
    pl = []
    for k, (u, v, door, kind, npc) in enumerate([(-16, 20, 0, 'study', 'orhan'), (16, 20, 0, 'shop', 'tamar'), (-22, 6, 1, 'bunk', None),
                                                  (22, 6, 3, 'mess', None)]):
        K.place(pl, 't%d' % k, canvas_tent('selka_t%d' % k, u, v, door, kind, npc, 90 + k), 'facility' if kind == 'shop' else 'house', 'tent')

    def rock(u, y, v):
        return abs(u) <= 11 and -36 <= v <= -13
    return K.export('selka', pl, ground('selka', pl, rock, lambda u, v: math.hypot(u, v) < R - 1), lambda u, v: math.hypot(u, v) < R - 1, lambda u, v: 0, (0, 19), rock, fast=FAST)


def main():
    names = [a for a in sys.argv[1:] if not a.startswith('--')] or ['hufra', 'garfa', 'azal', 'hawa', 'selka']
    bad = 0
    for n in names:
        bad += len({'hufra': hufra, 'garfa': garfa, 'azal': azal, 'hawa': hawa, 'selka': selka}[n]())
    if bad:
        sys.exit(1)


if __name__ == '__main__':
    main()
