#!/usr/bin/env python3
"""カルム荒野の町ザハラ・ミルハ・ワディアの作り直し(依頼者の指示 2026-11-18「次へ一度に」)。
最初の町と同じ作り方(区画整理・広い道・全部の建物の全部の部屋に内装と照明・NPC は建物の中・意味のある施設にだけ看板)。
町の形(依頼者の決定 2026-11-14)と見た目はそのまま。組み方の部品はカルマード(tools/gen_calmard.py)の塔の家・箱の施設・店を使う。
  ザハラ: 隊商宿(中庭・四隅の塔・北東の赤い丸屋根)は 2 階建ての輪の宿に(1 階 = 帳場と食堂と客室、2 階 = 客室)。ギルドは段の家(2 段目は書斎)。
          屋敷は中庭と池の前庭 + 2 階の家(両方の階に部屋)。南北の大通りを 5 → 7 幅に。
  ミルハ: 丘の上のギルドの館(2 階・塔・緑青の丸屋根)、丘の 1 段目の輪の家、下の町の丸みのある泥と塩の家(1〜2 階)、宿・店・鍛冶屋。
          南北の大通りを 5 → 7 幅、丘の周りの道の輪を 3 → 5 幅に(宿は東へ 3 ずらす)。
  ワディア: 段々の日干し煉瓦の家は部屋ごとに全部の階に家具と灯り、部屋の中の梯子で屋上へ、高い隣の屋上へも梯子(どの部屋へも上から入れる)。
          店・宿・鍛冶屋は前の列の 2 部屋分の幅に。岩陰のギルドの館・丸い塔・四角い塔・石の部屋も中を作る。東西の大通りを 5 → 7 幅に。
今のまま Java に残す物: 町の壁と門・地面と通りの石・池・椰子・丘と擁壁・塩田・崖と岩陰の天井・キヴァ・通りの外の物・転移地点。
書く物: mmmo_stamps/<町>_<建物>.stamp・<町>_ground.stamp・<町>.json、tools/preview/<町>2_*.png
使い方: python3 tools/gen_calm_towns.py [zahra|milha|wadia ...] [--fast]
"""
import json
import math
import os
import random
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_calmard as C
import gen_town1 as T
import gen_villages as V
import mcrender as R
import town1_facilities as F
import town1_lib as L
import town1_interiors as I
from voxel_lib import AIR, OUT, Stamp, S

PREVIEW = T.PREVIEW
FLOOR = 4
DIRS, FACE = C.DIRS, C.FACE
wcells = C.wcells
BARREL = S('barrel', facing='up', open=False)


def frame(box, door):
    """箱の中の座標: a = 正面の壁に沿って、b = 正面の壁の内側から奥へ。f(a, b) -> (u, v)、内側の幅 W・奥行き D。"""
    u0, v0, u1, v1 = box
    if door == 0:
        return (lambda a, b: (u0 + 1 + a, v0 + 1 + b)), u1 - u0 - 1, v1 - v0 - 1
    if door == 2:
        return (lambda a, b: (u0 + 1 + a, v1 - 1 - b)), u1 - u0 - 1, v1 - v0 - 1
    if door == 1:
        return (lambda a, b: (u1 - 1 - b, v0 + 1 + a)), v1 - v0 - 1, u1 - u0 - 1
    return (lambda a, b: (u0 + 1 + b, v0 + 1 + a)), v1 - v0 - 1, u1 - u0 - 1


def door_cell(box, door):
    u0, v0, u1, v1 = box
    mu, mv = (u0 + u1) // 2, (v0 + v1) // 2
    return {0: (mu, v0), 1: (u1, mv), 2: (mu, v1), 3: (u0, mv)}[door]


def place(pl, bid, plan, kind='facility', style=None, y=0, box=None):
    pp = V.Placed(bid, plan, 0, y, 0, 0, kind)
    pp.style = style
    pp.box = tuple(box or plan.box_)
    pl.append(pp)
    return pp


def sign(p, box, door, a_off, symbol, y=5):
    """施設の看板(扉の脇の正面の壁から腕木)。a_off = 扉からの横のずれ。"""
    d = door_cell(box, door)
    w = (d[0] + a_off, d[1]) if door % 2 == 0 else (d[0], d[1] + a_off)
    F.sign_bracket(p, w[0], y, w[1], symbol, FACE[door])


def round_corners(p, box, top):
    """角の柱を抜く(丸みのある家)。型から消すので地面は Java のまま。"""
    u0, v0, u1, v1 = box
    for (u, v) in ((u0, v0), (u0, v1), (u1, v0), (u1, v1)):
        for y in range(0, top + 1):
            p.st.v.pop((u, y, v), None)


def smithy(name, box, door, npc, seed, h=7):
    """鍛冶屋: 箱(炉 2・燻製炉・金床 2・砥石・水の大釜・鍛冶台・棚・樽)、奥の壁に煙突。看板 = 金床。"""
    p = C.hall(name, box, door, h, seed, floor_block='polished_granite', pillars=False)
    f, W, D = frame(box, door)
    out = FACE[door]
    bk = D - 1
    items = [(0, bk, S('blast_furnace', facing=out, lit=True)), (1, bk, S('blast_furnace', facing=out, lit=True)), (2, bk, S('smoker', facing=out, lit=True)),
             (W - 1, bk, S('water_cauldron', level=3)), (W - 2, bk, S('grindstone', face='floor', facing=out)), (0, bk - 2, S('smithing_table')),
             (0, bk - 3, L.shelf('spruce', FACE[(door + 1) % 4])), (W - 1, 0, BARREL), (0, 0, BARREL), (W - 1, bk - 2, BARREL),
             (2, bk - 2, S('anvil', facing=FACE[(door + 1) % 4])), (W - 3, bk - 2, S('anvil', facing=FACE[(door + 1) % 4]))]
    for (a, b, s_) in items:
        u, v = f(a, b)
        p.put(u, 1, v, s_, force=True)
    # 煙突(奥の壁の炉の上)
    u, v = f(1, D)
    for y in range(h + 1, h + 5):
        p.set(u, y, v, S('cobblestone') if y < h + 4 else S('cobblestone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    u, v = f(W // 2, bk - 1)
    p.spot(npc, u, 1, v, L.yaw_of(out))
    u0, v0, u1, v1 = box
    p.rooms.append(('smithy', u0 + 1, v0 + 1, u1 - 1, v1 - 1, 1))
    sign(p, box, door, 3, S('anvil', facing='north'))
    return p


def counter_line(p, f, b, a0, a1, gap, facing, wood='jungle'):
    for a in range(a0, a1 + 1):
        u, v = f(a, b)
        if a == gap:
            p.keep.update({(u, 1, v), (u, 2, v)})
            continue
        p.put(u, 1, v, L.counter(wood, facing, wood + '_planks', 1 + a % 3), force=True)


# ---- 検査と書き出し

def furniture(s):
    """TownGameTests.furniture と同じ判定(家具の数の検査)。"""
    if not s or s == AIR:
        return False
    b = s.split('[')[0]
    if b.startswith('handcrafted:'):
        return True
    n = b.split(':')[-1]
    return any(k in n for k in ('barrel', 'bookshelf', 'table', 'furnace', 'smoker', 'anvil', 'lectern', 'cauldron', 'campfire', 'loom', 'grindstone',
                                'amethyst', 'gold_block', 'hay_block', 'composter', 'stairs', 'counter', 'brewing', 'candle', 'quartz', 'cake', 'beehive',
                                'melon', 'pumpkin', 'kelp', 'shavings', 'feeder', 'trough', 'locker', 'iron_block', 'bars', 'rod', 'cartography', 'smithing',
                                'fletching', 'stonecutter', 'enchanting', 'card_table'))


def solid(s):
    if s is None or s == AIR:
        return False
    b = s.split('[')[0].split(':')[-1]
    if any(k in b for k in ('carpet', 'flower', 'poppy', 'dandelion', 'short_grass', 'pressure_plate', 'torch', 'ladder', 'rail', 'lily_pad', 'sugar_cane')):
        return False
    return not (b.endswith('_door') or b.endswith('fence_gate'))


def walk_check(world, placed, start, inside, top, rock=lambda u, y, v: False):
    """start から歩いて、人の立つ所と戸口へ着けるか。top(u, v) = 地面の高さ、rock = Java の岩や壁。"""
    def at(u, y, v):
        s = world.get((u, y, v))
        if s is not None:
            return s
        if y <= top(u, v) or rock(u, y, v):
            return 'minecraft:stone'
        return None

    def stand(u, y, v):
        return solid(at(u, y - 1, v)) and not solid(at(u, y, v)) and not solid(at(u, y + 1, v))

    s0 = (start[0], top(start[0], start[1]) + 1, start[1])
    seen = {s0}
    stack = [s0]
    while stack:
        u, y, v = stack.pop()
        for du, dv in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                n = (u + du, y + dy, v + dv)
                if n in seen or not inside(n[0], n[2]):
                    continue
                if dy == 1 and solid(at(u, y + 2, v)):
                    continue
                if stand(*n):
                    seen.add(n)
                    stack.append(n)
                    break
    near = {(u, v) for (u, y, v) in seen}
    bad = []
    for p in placed:
        for name, (x, y, z, yaw) in p.plan.spots.items():
            yy = y + p.y
            if not stand(x, yy, z):
                bad.append(f'{p.id}:{name} の立つ所が空いていない ({x},{yy},{z})')
            elif (x, yy, z) not in seen:
                bad.append(f'{p.id}:{name} へ行けない ({x},{yy},{z})')
        for (x, z, fc) in p.plan.doors:
            du, dv = DIRS[{'north': 0, 'east': 1, 'south': 2, 'west': 3}[fc]]
            if (x + du, z + dv) not in near:
                bad.append(f'{p.id} の戸口へ行けない ({x},{z})')
        for (role, x0, z0, x1, z1, y) in p.plan.rooms:
            n = sum(1 for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) for yy in (y, y + 1) if furniture(p.plan.get(x, yy, z)))
            if n < 3:
                bad.append(f'{p.id} の {role}(y {y})に家具が少ない: {n}')
    return bad


def export(name, placed, ground, inside, top, start, rock=lambda u, y, v: False, fast=False, extra=None):
    for p in placed:
        if p.kind != 'bridge':
            I.dress_rooms(p.plan)   # 施設の内装(依頼者の指示 2026-12-08「他の地域にも作ろう」)
            L.light_rooms(p.plan)
    world = dict(ground.v)
    stamps = []
    for p in placed:
        st = p.stamp(name)
        world.update(st.v)
        stamps.append(st)
    bad = walk_check(world, placed, start, inside, top, rock)
    for b in bad:
        print('!!', b)
    for f in os.listdir(OUT):
        if f.startswith(name + '_') and f.endswith('.stamp'):
            os.remove(os.path.join(OUT, f))
    meta = {'version': 1, 'ground': name + '_ground', 'buildings': []}
    ground.export((0, 0, 0))
    for p, st in zip(placed, stamps):
        st.export((0, 0, 0))
        ys = [k[1] for k in st.v]
        spots = {nm: [x, y + p.y, z, yaw] for nm, (x, y, z, yaw) in p.plan.spots.items()}
        doors = []
        for (x, z, fc) in p.plan.doors:
            du, dv = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[fc]
            doors.append([x, z, x + du, z + dv])
        rooms = [[r, x0, z0, x1, z1, y + p.y] for (r, x0, z0, x1, z1, y) in p.plan.rooms]
        e = {'id': p.id, 'stamp': name + '_' + p.id, 'kind': p.kind, 'box': list(p.box), 'top': max(ys), 'base': p.y, 'facing': 'north',
             'doors': doors, 'spots': spots, 'rooms': rooms, 'sale': False, 'wall_top': getattr(p.plan, 'h', 0) + p.y}
        if getattr(p, 'style', None):
            e['style'] = p.style
        meta['buildings'].append(e)
    with open(os.path.join(OUT, name + '.json'), 'w', encoding='utf-8') as f:
        json.dump(meta, f, ensure_ascii=False, indent=1)
    if extra:
        extra(world)
    if not fast:
        R.render(world, os.path.join(PREVIEW, name + '2_iso_se.png'), yaw=0, scale=3)
    print(name, len(placed), 'stamps', sum(len(p.plan.rooms) for p in placed), 'rooms', len(bad), 'problems')
    return bad


def lamps(g, cells, busy, mod=23, y0=0):
    """通りの縁の灯り(石の柱・柵・灯り)。cells = 通りの (u, v)、y0 = その所の地面の高さの関数か数。"""
    n = 0
    for (u, v) in sorted(cells):
        if (u, v) in busy or all((u + a, v + b) in cells for (a, b) in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            continue
        if (u * 3 + v * 7) % mod != 0 or any((u + a, v + b) in busy for a in (-1, 0, 1) for b in (-1, 0, 1)):
            continue
        y = y0(u, v) if callable(y0) else y0
        g.set(u, y + 1, v, S('sandstone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
        g.set(u, y + 2, v, L.fence('jungle_fence'))
        g.set(u, y + 3, v, L.lantern(False))
        busy.add((u, v))
        n += 1
    return n


def busy_of(placed, m=1):
    busy = set()
    for p in placed:
        u0, v0, u1, v1 = p.box
        busy.update(wcells(u0 - m, v0 - m, u1 + m, v1 + m))
    return busy


# =====================================================================
# ザハラ(中心 (−1380, −3620)・地面 70)

class Z:
    NAME = 'zahra'
    WALL_IN = 53
    POOL = (0, -8)
    POOL_R = 9.5
    LODE = (0, 18)
    PLAZA_HALF = 7
    MAIN_HALF, STREET_HALF, EW_V = 3, 2, 18
    WALLS = [('smooth_sandstone', 'calcite', 'end_stone_bricks'), ('smooth_sandstone', 'end_stone_bricks', 'cut_sandstone'),
             ('calcite', 'smooth_sandstone', 'cut_sandstone'), ('smooth_sandstone', 'calcite', 'cut_sandstone')]
    BANDS = ['polished_granite']

    @staticmethod
    def inside(u, v):
        return math.hypot(u, v) < Z.WALL_IN

    @staticmethod
    def pool_ring(u, v):
        d = math.hypot(u - Z.POOL[0], v - Z.POOL[1])
        return 2 if d <= Z.POOL_R else 0 if d <= Z.POOL_R + 1.2 else 1 if d <= 16 else -1

    @staticmethod
    def street(u, v):
        if abs(u) <= Z.MAIN_HALF and abs(v) <= 62:
            return Z.pool_ring(u, v) in (-1, 1)
        if abs(v - Z.EW_V) <= Z.STREET_HALF:
            return True
        if abs(u - Z.LODE[0]) <= Z.PLAZA_HALF and abs(v - Z.LODE[1]) <= Z.PLAZA_HALF:
            return True
        d = math.hypot(u - Z.POOL[0], v - Z.POOL[1])
        return 13 < d <= 16


def zahra_caravan():
    """隊商宿(ジャミーラ・ラヒム)。外の壁 8(2 階)、四隅の塔は屋根の上へ 5、北東の塔は赤い丸屋根・ほかは青緑の旗。南の門(3 幅)。
    回廊(柱と拱)の内に中庭(井戸・飼い葉・柵の囲い)。1 階: 南の翼の西 = 帳場、東 = 食堂、西・東・北の翼 = 客室。2 階: 全部の翼が客室。"""
    u0, v0, u1, v1, h, CI = 12, -36, 36, -12, 8, 6
    m = C.Mat(91)
    p = L.Plan('zahra_inn', 1, 1)
    iu0, iu1, iv0, iv1 = u0 + CI, u1 - CI, v0 + CI, v1 - CI
    cu = (u0 + u1) // 2
    for (u, v) in wcells(u0, v0, u1, v1):
        yard = iu0 < u < iu1 and iv0 < v < iv1
        ring = (u in (iu0, iu1) and iv0 <= v <= iv1) or (v in (iv0, iv1) and iu0 <= u <= iu1)
        outer = u in (u0, u1) or v in (v0, v1)
        gate = cu - 1 <= u <= cu + 1 and v >= iv1
        corner = u in (u0, u1) and v in (v0, v1)
        p.set(u, 0, v, S('sand') if yard else S('smooth_sandstone') if gate else L.planks('jungle'))
        if gate:
            for y in range(1, 4):
                p.set(u, y, v, AIR)
            if outer or v == iv1:
                p.set(u, 4, v, S('chiseled_sandstone'))
                for y in range(5, h + 1):
                    p.set(u, y, v, tile(u, v) if y == h - 1 else m.band if y == h else m.patch())
                p.set(u, h + 1, v, m.trim)
            else:
                p.set(u, 4, v, L.planks('jungle'))
                p.set(u, h, v, S('packed_mud'))
            continue
        if outer:
            along = u - u0 if v in (v0, v1) else v - v0
            for y in range(1, h + 1):
                s_ = tile(u, v) if y == h - 1 else m.band if y in (h, FLOOR) else m.corner if corner else m.patch()
                if not corner and along % 3 == 1 and y in (2, 6):
                    s_ = S('brown_stained_glass')
                p.set(u, y, v, s_)
                p.used.add((u, y, v))
            p.set(u, h + 1, v, m.trim)
            if corner or along % 2 == 0:
                p.set(u, h + 2, v, m.trim)
            continue
        if ring:
            pillar = (u + v) % 3 == 0 or (u in (iu0, iu1) and v in (iv0, iv1))
            for y in range(1, h + 1):
                s_ = (m.corner if pillar else AIR) if y <= 3 else S('chiseled_sandstone') if y == 4 else tile(u, v) if y == h - 1 else m.band if y == h \
                    else (L.fence('spruce_fence') if y == 6 and not pillar else m.patch())
                p.set(u, y, v, s_)
                p.used.add((u, y, v))
            p.set(u, h + 1, v, m.trim)
            continue
        if yard:
            continue
        for y in range(1, h):
            p.set(u, y, v, L.planks('jungle') if y == FLOOR else AIR)
        p.set(u, h, v, S('packed_mud'))
    # 四隅の塔(屋根の上へ 5、5×5 の輪)
    top = h + 5
    for (tu0, tv0) in ((u0, v0), (u1 - 4, v0), (u0, v1 - 4), (u1 - 4, v1 - 4)):
        ne = (tu0, tv0) == (u1 - 4, v0)
        for (u, v) in wcells(tu0, tv0, tu0 + 4, tv0 + 4):
            rim = u in (tu0, tu0 + 4) or v in (tv0, tv0 + 4)
            cnr = u in (tu0, tu0 + 4) and v in (tv0, tv0 + 4)
            if rim:
                for y in range(h + 1, top + 1):
                    p.set(u, y, v, tile(u, v) if y == top - 1 else m.band if y == top else m.corner if cnr else
                          S('brown_stained_glass') if (u == tu0 + 2 or v == tv0 + 2) and y == h + 2 else m.patch())
                if not ne:
                    p.set(u, top + 1, v, m.trim)
                    if (u + v) % 2 == 0:
                        p.set(u, top + 2, v, m.corner)
            else:
                p.set(u, top, v, S('smooth_sandstone'))
            cu_, cv_ = tu0 + 2, tv0 + 2
            d = math.hypot(u - cu_, v - cv_)
            if ne:
                for y in range(4):
                    r = math.sqrt(max(0.0, 2.7 * 2.7 - y * y))
                    if d <= r and (d > r - 1.3 or y == 3):
                        p.set(u, top + 1 + y, v, S('polished_granite') if y == 0 else S('red_terracotta'))
            elif (u, v) == (cu_, cv_):
                for y in range(top + 1, top + 6):
                    p.set(u, y, v, L.fence('spruce_fence'))
                p.set(u, top + 6, v, L.lantern(False))
            elif (u, v) == (cu_ + 1, cv_):
                p.set(u, top + 4, v, S('cyan_wool'))
                p.set(u, top + 3, v, S('cyan_wool'))
            elif (u, v) == (cu_ + 2, cv_) and not rim:
                p.set(u, top + 4, v, S('cyan_wool'))
    p.doors.append((cu, v1, 'south'))
    for y in (1, 2):
        for k in range(1, CI + 1):
            p.keep.add((cu, y, v1 - k))
    # 中庭: 井戸(真ん中)・飼い葉・柵の囲い・大釜
    wu, wv = cu, (iv0 + iv1) // 2
    for (u, v) in wcells(wu - 1, wv - 1, wu + 1, wv + 1):
        if (u, v) == (wu, wv):
            p.set(u, 0, v, S('water'))
            p.set(u, -1, v, S('water'))
        else:
            p.set(u, 0, v, S('cut_sandstone'))
            p.set(u, 1, v, S('cut_sandstone_slab', type='bottom', waterlogged=False))
    for (u, v) in ((iu1 - 1, iv0 + 2), (iu1 - 1, iv0 + 3)):
        p.set(u, 1, v, S('hay_block', axis='y'))
    for v in range(iv0 + 2, iv0 + 7):
        p.set(iu0 + 2, 1, v, L.fence('jungle_fence', north=v > iv0 + 2, south=v < iv0 + 6))
    p.set(iu0 + 1, 1, iv1 - 1, S('water_cauldron', level=3))
    # 2 階への階段(北の翼、北の壁沿い、西 → 東)
    V.stair_up(p, u1 - 7, v0 + 1, 0, FLOOR, 'east', wood='jungle')
    # 帳場(南の翼の西): 売り台は東西に 1 列、ジャミーラはその南
    bv = v1 - 3
    for u in range(u0 + 2, cu - 2):
        p.put(u, 1, bv, L.counter('jungle', 'north', 'jungle_planks', 1 + u % 3), force=True)
    p.keep.update({(cu - 2, 1, bv), (cu - 2, 2, bv)})
    p.spot('jamila', 14, 1, v1 - 2, 180.0)
    for u in range(u0 + 1, cu - 2):
        if p.free(u, 1, v1 - 1) and u not in (14,):
            p.put(u, 1, v1 - 1, BARREL if u % 2 else L.shelf('jungle', 'north'))
    p.rooms.append(('tavern', u0 + 1, iv1 + 1, cu - 2, v1 - 1, 1))
    # 食堂(南の翼の東)とラヒム
    for (tu, tv) in ((cu + 4, iv1 + 2), (cu + 8, iv1 + 2), (cu + 4, v1 - 2), (cu + 8, v1 - 2)):
        p.put(tu, 1, tv, L.table('jungle'), force=True)
        F.put_on(p, tu, 2, tv, L.cup('wood', 'north', 2))
        for a in (-1, 1):
            p.put(tu + a, 1, tv, L.chair('jungle', 'east' if a < 0 else 'west', 'red'))
    p.spot('rahim', cu + 6, 1, iv1 + 3, 0.0)
    p.put(u1 - 1, 1, iv1 + 1, BARREL)
    p.put(u1 - 1, 1, v1 - 1, BARREL)
    p.rooms.append(('dining', cu + 2, iv1 + 1, u1 - 1, v1 - 1, 1))
    # 客室
    sp = L.Spec(wood='jungle')
    wings1 = [(u0 + 1, iv0 + 1, iu0 - 1, iv1 - 1), (iu1 + 1, iv0 + 1, u1 - 1, iv1 - 1), (u0 + 1, v0 + 1, u1 - 1, iv0 - 1)]
    for (a0, b0, a1, b1) in wings1:
        L.furnish(p, sp, 'bedroom', 0, a0, b0, a1, b1)
    for (a0, b0, a1, b1) in wings1 + [(u0 + 1, iv1 + 1, u1 - 1, v1 - 1)]:
        L.furnish(p, sp, 'bedroom', 1, a0, b0, a1, b1)
    # 門の外の日よけ(赤と白)と灯り、看板(飼い葉)
    for a in range(-3, 4):
        for k in (1, 2):
            p.set(cu + a, 4, v1 + k, S('red_wool' if (cu + a) % 2 == 0 else 'white_wool'))
    for a in (-3, 3):
        for y in (1, 2, 3):
            p.set(cu + a, y, v1 + 2, L.fence('spruce_fence'))
    sign(p, (u0, v0, u1, v1), 2, 5, S('hay_block', axis='y'), y=6)
    p.box_ = (u0, v0, u1, v1 + 2)
    p.h = h
    return p


def tile(u, v):
    return C.tile(u, v)


def zahra_guild():
    """ギルド(段の家): 1 段目の箱(高さ 6)の上の奥の半分に 2 段目(高さ 6、書斎)、その上に緑青の丸屋根。前の半分の屋上は露台(蔦の棚)。
    階段で 2 段目へ。看板 = 紺と金の垂れ幕。ギルドに人は居ない(前と同じ)。"""
    box = (-34, -30, -18, -14)
    h, h2 = 6, 6
    p = C.hall('zahra_guild', box, 1, h, 92, floor_block='smooth_sandstone', pillars=False)
    u0, v0, u1, v1 = box
    cu, cv = (u0 + u1) // 2, (v0 + v1) // 2
    m = p.m
    top = h + h2
    # 2 段目(西の半分: u0〜cu)
    for (u, v) in wcells(u0, v0, cu, v1):
        rim = u in (u0, cu) or v in (v0, v1)
        if rim:
            along = v - v0 if u in (u0, cu) else u - u0
            for y in range(h + 1, top + 1):
                s_ = tile(u, v) if y == top - 1 else m.band if y == top else m.patch()
                if y == h + 2 and along % 3 == 1 and not (u in (u0, cu) and v in (v0, v1)):
                    s_ = S('brown_stained_glass')
                p.set(u, y, v, s_)
                p.used.add((u, y, v))
            p.set(u, top + 1, v, m.trim)
        else:
            for y in range(h + 1, top):
                p.set(u, y, v, AIR)
            p.set(u, top, v, S('smooth_sandstone'))
    # 2 段目から露台への戸口(東の壁の真ん中)
    for y in (h + 1, h + 2):
        p.set(cu, y, cv, AIR)
        p.keep.update({(cu - 1, y, cv), (cu + 1, y, cv)})
    # 緑青の丸屋根
    du0 = (u0 + cu) // 2
    for (u, v) in wcells(du0 - 3, cv - 3, du0 + 3, cv + 3):
        d = math.hypot(u - du0, v - cv)
        for y in range(4):
            r = math.sqrt(max(0.0, 3.2 * 3.2 - y * y))
            if d <= r and (d > r - 1.3 or y == 3):
                p.set(u, top + 1 + y, v, tile(u, v) if y == 0 else S('waxed_oxidized_cut_copper'))
    # 露台の蔦の棚(前の半分の屋上)
    pu = u1 - 4
    for (u, v) in wcells(pu - 2, cv - 2, pu + 2, cv + 2):
        if abs(u - pu) == 2 and abs(v - cv) == 2:
            for y in range(h + 1, h + 4):
                p.set(u, y, v, L.fence('spruce_fence'))
        p.set(u, h + 4, v, L.leaves('flowering_azalea') if (u + v) % 4 == 0 else L.leaves('oak'))
    p.set(pu, h + 3, cv, L.lantern(True))
    # 2 段目への階段(北の壁沿い、東 → 西。上の床は 2 段目の中)
    V.stair_up(p, cu + 4, v0 + 1, 0, h, 'west', wood='spruce')
    # 1 階: 依頼の掲示(奥 = 西の壁の本棚と書見台)、受付の台、卓と椅子
    for v in range(v0 + 3, v1 - 1):
        p.put(u0 + 1, 1, v, S('bookshelf') if v % 3 else S('lectern', facing='east', has_book=False, powered=False), force=True)
    for v in range(v0 + 4, v1 - 3):
        if v == cv:
            p.keep.update({(u0 + 5, 1, v), (u0 + 5, 2, v)})
            continue
        p.put(u0 + 5, 1, v, L.counter('spruce', 'east', 'spruce_planks', 1 + v % 3), force=True)
    for (tu, tv) in ((u1 - 4, v1 - 3), (cu, v1 - 2)):
        p.put(tu, 1, tv, L.table('spruce'), force=True)
        F.put_on(p, tu, 2, tv, L.cup('wood', 'north', 2))
        for (a, f_) in ((-1, 'east'), (1, 'west')):
            p.put(tu + a, 1, tv, L.chair('spruce', f_, 'blue'))
    p.rooms.append(('guild', u0 + 1, v0 + 1, u1 - 1, v1 - 1, 1))
    V.furnish_at(p, 'study', h + 1, u0 + 1, v0 + 1, cu - 1, v1 - 1, wood='spruce')
    d = p.dpos
    for dvv in (-3, 3):
        for y in (4, 5):
            p.set(d[0], y, d[1] + dvv, S('blue_wool') if y == 5 else S('yellow_wool'))
    return p


def zahra_villa(name, lot, door, seed, roof):
    """白い屋敷: 扉の側の 3 列が低い壁の中庭(門・小さな池・鉢)、奥が 2 階の家(両方の階に部屋)。屋上の飾り。"""
    u0, v0, u1, v1 = lot
    dep = 3
    hb = {0: (u0, v0 + dep, u1, v1), 2: (u0, v0, u1, v1 - dep), 1: (u0, v0, u1 - dep, v1), 3: (u0 + dep, v0, u1, v1)}[door]
    p = C.tower(name, hb, door, 2, seed, ['bedroom', 'study'] if seed % 2 else ['bedroom'], ground_role=['living', 'kitchen'][seed % 2])
    C.rooftop(p, [3, 2, 1, 0][roof % 4], False)
    m = p.m
    cu, cv = (u0 + u1) // 2, (v0 + v1) // 2
    court = [c for c in wcells(u0, v0, u1, v1) if not (hb[0] <= c[0] <= hb[2] and hb[1] <= c[1] <= hb[3])]
    for (u, v) in court:
        rim = u in (u0, u1) or v in (v0, v1)
        p.set(u, 0, v, S('cut_sandstone') if rim else S('smooth_sandstone'))
        if rim:
            front = {0: v == v0, 2: v == v1, 1: u == u1, 3: u == u0}[door]
            gatec = front and (abs(u - cu) <= 1 if door % 2 == 0 else abs(v - cv) <= 1)
            if gatec:
                continue
            along = u - u0 if v in (v0, v1) else v - v0
            p.set(u, 1, v, m.patch())
            p.set(u, 2, v, S('cut_sandstone'))
            if along % 2 == 0:
                p.set(u, 3, v, L.lantern(False) if along % 6 == 0 else S('smooth_sandstone'))
            continue
        a = u - cu if door % 2 == 0 else v - cv
        across = {0: v - v0, 2: v1 - v, 1: u1 - u, 3: u - u0}[door]
        if across == 2 and 2 <= a <= 4:
            p.set(u, 0, v, S('water'))
        elif across == 2 and a == -3:
            p.set(u, 1, v, S('potted_cactus') if seed % 2 else L.leaves('flowering_azalea'))
        elif across == 1 and a == -3:
            p.set(u, 1, v, S('smooth_sandstone_slab', type='bottom', waterlogged=False))
    d = door_cell(lot, door)
    p.doors.append((d[0], d[1], FACE[door]))
    p.box_ = lot
    return p


def zahra():
    C.WALLS, C.BANDS = Z.WALLS, Z.BANDS
    pl = []
    place(pl, 'inn', zahra_caravan())
    place(pl, 'guild', zahra_guild())
    sp = C.shop('zahra_shop', (-24, 24, -12, 34), 1, 'general', ['dalia'], 93)
    place(pl, 'shop', sp)
    place(pl, 'smith', smithy('zahra_smith', (12, 24, 24, 34), 3, 'basim', 94))
    boxes = [tuple(p.box) for p in pl]

    def lot_fits(u0, v0, u1, v1):
        for (u, v) in wcells(u0 - 1, v0 - 1, u1 + 1, v1 + 1):
            if math.hypot(u, v) > Z.WALL_IN - 3 or Z.street(u, v) or Z.pool_ring(u, v) >= 0:
                return False
        for (a0, b0, a1, b1) in boxes:
            if u1 + 1 >= a0 - 1 and u0 - 1 <= a1 + 1 and v1 + 1 >= b0 - 1 and v0 - 1 <= b1 + 1:
                return False
        return True

    def dist_street(u, v):
        d = min(abs(u) - Z.MAIN_HALF, abs(v - Z.EW_V) - Z.STREET_HALF)
        ring = abs(math.hypot(u - Z.POOL[0], v - Z.POOL[1]) - 14)
        return max(0, min(d, ring))

    def facing(u0, v0, u1, v1):
        cu, cv = (u0 + u1) // 2, (v0 + v1) // 2
        probe = [(cu, v0 - 2, 0), (u1 + 2, cv, 1), (cu, v1 + 2, 2), (u0 - 2, cv, 3)]
        return min(probe, key=lambda p: (dist_street(p[0], p[1]), p[2] != 2))[2]

    n = 0
    for v0 in range(-50, 46):
        for u0 in range(-50, 46):
            for (w, d) in ((12, 10), (10, 12), (10, 9)):
                u1, v1 = u0 + w - 1, v0 + d - 1
                if not lot_fits(u0, v0, u1, v1):
                    continue
                door = facing(u0, v0, u1, v1)
                # 中庭は扉の側。奥行きの向きの長さが 9 以上(家の奥行き 6 以上)
                dd = (v1 - v0 + 1) if door % 2 == 0 else (u1 - u0 + 1)
                if dd < 9:
                    continue
                p = zahra_villa('zahra_house_%d' % n, (u0, v0, u1, v1), door, 300 + n, n)
                place(pl, 'house_%d' % n, p, 'house', 'villa')
                boxes.append((u0, v0, u1, v1))
                n += 1
                break
    g = Stamp('zahra_ground')
    busy = busy_of(pl)
    cells = {(u, v) for u in range(-53, 54) for v in range(-53, 54) if Z.inside(u, v) and Z.street(u, v)}
    cells = {c for c in cells if not (abs(c[0] - Z.LODE[0]) <= Z.PLAZA_HALF + 1 and abs(c[1] - Z.LODE[1]) <= Z.PLAZA_HALF + 1)}
    lamps(g, cells, busy, 19)
    inside = lambda u, v: Z.inside(u, v) or (abs(u) <= Z.MAIN_HALF or abs(v - Z.EW_V) <= Z.STREET_HALF) and math.hypot(u, v) < 62

    def top(u, v):
        return -1 if Z.pool_ring(u, v) == 2 else 0
    return export('zahra', pl, g, inside, top, (Z.LODE[0], Z.LODE[1] + 2), fast=FAST)


# =====================================================================
# ミルハ(中心 (−1660, −3760)・地面 68)

class M:
    R = 62
    MOUND = (0, -10)
    STEP = 3
    L1, L2 = 27, 14
    RING_IN, RING_OUT = 28, 33
    LODE = (0, 36)
    PLAZA_HALF, EW_V, STREET_HALF, MAIN_HALF = 6, 36, 2, 3
    PAN = (-52, -34, -22, 22)
    HEAPS = [(-30, -26), (-28, 26), (-56, 0), (-30, 0)]
    WALLS = [('packed_mud', 'mud_bricks', 'calcite'), ('packed_mud', 'calcite', 'diorite'), ('mud_bricks', 'packed_mud', 'brown_terracotta'),
             ('smooth_sandstone', 'calcite', 'packed_mud'), ('packed_mud', 'mud_bricks', 'diorite')]
    BANDS = ['mud_bricks', 'brown_terracotta', 'packed_mud']

    @staticmethod
    def dm(u, v):
        return math.hypot(u - M.MOUND[0], v - M.MOUND[1])

    @staticmethod
    def ramp(u, v):
        return abs(u - M.MOUND[0]) <= 2

    @staticmethod
    def level(u, v):
        d = M.dm(u, v)
        if M.ramp(u, v):
            if d >= M.L1:
                return 0
            if d >= M.L1 - M.STEP:
                return int(min(M.STEP, math.floor(M.L1 - d) + 1))
            if d >= M.L2:
                return M.STEP
            if d >= M.L2 - M.STEP:
                return M.STEP + int(min(M.STEP, math.floor(M.L2 - d) + 1))
            return 2 * M.STEP
        return 2 * M.STEP if d < M.L2 else M.STEP if d < M.L1 else 0

    @staticmethod
    def pans(u, v, m):
        return M.PAN[0] - m <= u <= M.PAN[1] + m and M.PAN[2] - m <= v <= M.PAN[3] + m

    @staticmethod
    def street(u, v):
        d = M.dm(u, v)
        if M.RING_IN <= d <= M.RING_OUT:
            return True
        if abs(u) <= M.MAIN_HALF and (d > M.RING_OUT or M.ramp(u, v)):
            return True
        if abs(v - M.EW_V) <= M.STREET_HALF:
            return True
        return abs(u - M.LODE[0]) <= M.PLAZA_HALF and abs(v - M.LODE[1]) <= M.PLAZA_HALF


def milha_house(name, box, door, floors, seed, ground_role, roles):
    p = C.tower(name, box, door, floors, seed, roles, ground_role=ground_role)
    C.rooftop(p, [0, 2, 1, 0, 3][seed % 5], False)
    # 屋上の縁から椰子の梁の端(扉の面の外へ 1)
    u0, v0, u1, v1 = box
    du, dv = DIRS[door]
    for i in range(2, (u1 - u0 if door % 2 == 0 else v1 - v0) - 1, 3):
        a = (u0 + i, v0) if door == 0 else (u0 + i, v1) if door == 2 else (u1, v0 + i) if door == 1 else (u0, v0 + i)
        if (a[0] + du, a[1] + dv) == (door_cell(box, door)[0] + du, door_cell(box, door)[1] + dv):
            continue
        p.set(a[0] + du, p.h - 1, a[1] + dv, S('jungle_log', axis='z' if door % 2 == 0 else 'x'))
    round_corners(p, box, p.h + 8)
    return p


def milha_keep():
    """ギルドの館(上の段、ナスラ・サフィヤ)。2 階の館(1 階 = 依頼の掲示と受付と清めの場、2 階 = 書斎)、北西の外に細い塔(高さ 22)、屋上に緑青の丸屋根。"""
    box = (-6, -18, 8, -5)
    p = C.tower('milha_guild', box, 2, 2, 95, ['study'], ground_role='none')
    C.rooftop(p, 3, False)
    u0, v0, u1, v1 = box
    m = p.m
    f, W, D = frame(box, 2)
    # 依頼の掲示(奥 = 北の壁)
    for a in range(1, W - 1):
        u, v = f(a, D - 1)
        if p.free(u, 1, v):
            p.put(u, 1, v, S('bookshelf') if a % 3 else S('lectern', facing='south', has_book=False, powered=False))
    # 受付の台(西の半分)とナスラ
    counter_line(p, f, 3, 0, 4, 2, 'south')
    u, v = f(1, 4)
    p.spot('nasra', u, 1, v, 0.0)
    # 清めの場(東の半分): 大釜・醸造台・樽、サフィヤ
    for (a, b, s_) in ((W - 1, 2, S('water_cauldron', level=3)), (W - 1, 3, S('brewing_stand', has_bottle_0=True, has_bottle_1=False, has_bottle_2=True)),
                       (W - 1, 4, BARREL), (W - 2, 1, L.table('jungle'))):
        u, v = f(a, b)
        p.put(u, 1, v, s_, force=True)
    u, v = f(W - 3, 3)
    p.spot('safiya', u, 1, v, 0.0)
    p.rooms.append(('guild', u0 + 1, v0 + 1, u1 - 1, v1 - 1, 1))
    # 北西の塔(足元の外、3×3、上の 6 段は 1 マス)
    for (u, v) in wcells(-10, -14, -8, -12):
        for y in range(1, 23):
            if y > 16 and (u, v) != (-9, -13):
                continue
            p.set(u, y, v, tile(u, v) if y == 15 else m.patch())
    p.set(-9, 23, -13, L.lantern(False))
    # 看板(紺と金の垂れ幕)
    d = door_cell(box, 2)
    for a in (-3, 3):
        for y in (4, 5):
            p.set(d[0] + a, y, d[1] + 1, S('blue_wool') if y == 5 else S('yellow_wool'))
    p.box_ = (-10, -18, 8, -5)
    return p


def milha_inn():
    """宿(ナビール)。2 階の家: 1 階 = 帳場と食堂、2 階 = 客室。看板 = 飼い葉。"""
    box = (34, -8, 47, 8)
    p = C.tower('milha_inn', box, 3, 2, 96, ['bedroom'], ground_role='none')
    f, W, D = frame(box, 3)
    # 帳場(奥 = 東の側): 売り台は南北に、ナビールはその奥
    counter_line(p, f, D - 4, 0, 6, 5, 'west')
    u, v = f(2, D - 2)
    p.spot('nabil', u, 1, v, 90.0)
    for a in range(0, 6):
        u, v = f(a, D - 1)
        if p.free(u, 1, v) and (u, v) != f(2, D - 2):
            p.put(u, 1, v, BARREL if a % 2 else L.shelf('jungle', 'west'))
    # 食堂(手前の北と南)
    for (a, b) in ((2, 2), (W - 3, 2), (W - 3, 5)):
        u, v = f(a, b)
        p.put(u, 1, v, L.table('jungle'), force=True)
        F.put_on(p, u, 2, v, L.cup('wood', 'north', 2))
        for (du, dv, fc) in ((0, -1, 'south'), (0, 1, 'north')):
            p.put(u + du, 1, v + dv, L.chair('jungle', fc, 'red'))
    u0, v0, u1, v1 = box
    p.rooms.append(('inn', u0 + 1, v0 + 1, u1 - 1, v1 - 1, 1))
    sign(p, box, 3, 3, S('hay_block', axis='y'))
    round_corners(p, box, p.h + 3)
    return p


def milha():
    C.WALLS, C.BANDS = M.WALLS, M.BANDS
    pl = []
    place(pl, 'guild', milha_keep(), y=2 * M.STEP)
    place(pl, 'inn', milha_inn())
    sp = C.shop('milha_shop', (-20, 25, -10, 31), 1, 'general', ['kamal'], 97)
    round_corners(sp, (-20, 25, -10, 31), sp.h + 3)
    place(pl, 'shop', sp)
    sm = smithy('milha_smith', (10, 25, 22, 31), 3, 'idris', 98, h=6)
    round_corners(sm, (10, 25, 22, 31), 10)
    place(pl, 'smith', sm)
    boxes = [tuple(p.box) for p in pl]
    rnd = random.Random(2300)

    def overlaps(u0, v0, u1, v1, m=1):
        return any(u1 >= a0 - m and u0 <= a1 + m and v1 >= b0 - m and v0 <= b1 + m for (a0, b0, a1, b1) in boxes)

    # 1 段目の輪の家(丘の真ん中から外へ扉)
    n = 0
    for k in range(20):
        a = k * math.pi * 2 / 20 + 0.1
        cu, cv = M.MOUND[0] + round(math.cos(a) * 19.5), M.MOUND[1] + round(math.sin(a) * 19.5)
        for w in (6, 5):
            u0, v0 = cu - w // 2, cv - w // 2
            u1, v1 = u0 + w - 1, v0 + w - 1
            if any(not (15.0 <= M.dm(u, v) <= M.L1 - 3.2) for u in (u0, u1) for v in (v0, v1)):
                continue
            if u0 <= M.MOUND[0] + 3 and u1 >= M.MOUND[0] - 3 or overlaps(u0, v0, u1, v1):
                continue
            door = (1 if cu > M.MOUND[0] else 3) if abs(cu - M.MOUND[0]) > abs(cv - M.MOUND[1]) else (2 if cv > M.MOUND[1] else 0)
            p = milha_house('milha_hm%d' % n, (u0, v0, u1, v1), door, 1, 400 + n, 'storage' if w == 5 else ['living', 'kitchen', 'workshop', 'storage'][n % 4], ['bedroom'])
            place(pl, 'house_m%d' % n, p, 'house', 'mound', y=M.STEP)
            boxes.append((u0, v0, u1, v1))
            n += 1
            break

    def low_fits(u0, v0, u1, v1):
        if overlaps(u0, v0, u1, v1, 2):
            return False
        for (u, v) in wcells(u0 - 1, v0 - 1, u1 + 1, v1 + 1):
            if math.hypot(u, v) > M.R - 7 or M.dm(u, v) < M.RING_OUT + 1 or M.street(u, v) or abs(u) <= M.MAIN_HALF or M.pans(u, v, 2):
                return False
            if any(math.hypot(u - hu, v - hv) < 4.5 for (hu, hv) in M.HEAPS):
                return False
        return True

    def facing(u0, v0, u1, v1):
        cu, cv = (u0 + u1) // 2, (v0 + v1) // 2
        probe = [(cu, v0 - 2, 0), (u1 + 2, cv, 1), (cu, v1 + 2, 2), (u0 - 2, cv, 3)]

        def d(pu, pv):
            return max(0, min(abs(pu) - M.MAIN_HALF, abs(pv - M.EW_V) - M.STREET_HALF, abs(M.dm(pu, pv) - (M.RING_IN + M.RING_OUT) / 2)))
        return min(probe, key=lambda p: (d(p[0], p[1]), p[2] != 2))[2]

    m_ = 0
    for v0 in range(-54, 51):
        for u0 in range(-54, 51):
            for (w, d) in ((9, 8), (8, 9), (7, 7), (6, 7)):
                u1, v1 = u0 + w - 1, v0 + d - 1
                if not low_fits(u0, v0, u1, v1):
                    continue
                fl = 1 + rnd.randint(0, 1)
                door = facing(u0, v0, u1, v1)
                p = milha_house('milha_h%d' % m_, (u0, v0, u1, v1), door, fl, 500 + m_, ['living', 'kitchen', 'shop', 'living'][m_ % 4],
                                ['bedroom', 'study'] if m_ % 2 else ['bedroom'])
                place(pl, 'house_%d' % m_, p, 'house', 'low')
                boxes.append((u0, v0, u1, v1))
                m_ += 1
                break
    g = Stamp('milha_ground')
    busy = busy_of(pl)
    cells = {(u, v) for u in range(-62, 63) for v in range(-62, 63) if math.hypot(u, v) < M.R - 8 and M.street(u, v) and M.level(u, v) == 0}
    cells = {c for c in cells if not (abs(c[0] - M.LODE[0]) <= M.PLAZA_HALF + 1 and abs(c[1] - M.LODE[1]) <= M.PLAZA_HALF + 1)}
    lamps(g, cells, busy, 19)

    def top(u, v):
        if M.pans(u, v, 0) and (u - M.PAN[0]) % 5 and (v - M.PAN[2]) % 5 and u != M.PAN[1] and v != M.PAN[3]:
            return M.level(u, v) - 1
        return M.level(u, v)

    def rock(u, y, v):
        # 丘の段の縁の低い壁
        lv = M.level(u, v)
        if lv == 0 or M.ramp(u, v):
            return False
        d = M.dm(u, v)
        rim = d >= M.L1 - 1 if lv == M.STEP else d >= M.L2 - 1
        return rim and y == lv + 1
    return export('milha', pl, g, lambda u, v: math.hypot(u, v) < M.R - 2, top, (M.LODE[0], M.LODE[1] + 2), rock, fast=FAST)


# =====================================================================
# ワディア(中心 (−1980, −3120)・地面 72)

class W_:
    R = 62
    CLIFF_V, CLIFF_TOP, ALC_W, ALC_D, ALC_H, ALC_H_BACK = -24, 32, 24, 14, 13, 5
    LODE = (0, 26)
    EW_V, STREET_HALF, MAIN_HALF, PLAZA_HALF = 26, 2, 3, 14
    PITCH, BU0, BU1, BV0, BV1 = 6, -58, -16, -14, 22
    KIVAS = [(-8, -21), (8, -21)]
    ADOBE = [('smooth_sandstone', 'sandstone', 'cut_sandstone'), ('smooth_sandstone', 'sandstone', 'orange_terracotta'),
             ('sandstone', 'smooth_sandstone', 'cut_sandstone')]
    MASON = [('cut_sandstone', 'sandstone', 'smooth_red_sandstone'), ('sandstone', 'cut_sandstone', 'red_sandstone'),
             ('smooth_red_sandstone', 'cut_sandstone', 'terracotta')]

    @staticmethod
    def alcove(u, v):
        if v > W_.CLIFF_V:
            return False
        return (u / W_.ALC_W) ** 2 + ((v - W_.CLIFF_V) / W_.ALC_D) ** 2 < 1

    @staticmethod
    def ceiling(u, v):
        f = min(1, (W_.CLIFF_V - v) / W_.ALC_D)
        return int(math.floor(W_.ALC_H - (W_.ALC_H - W_.ALC_H_BACK) * f + 0.5))

    @staticmethod
    def street(u, v):
        if abs(v - W_.EW_V) <= W_.MAIN_HALF:
            return True
        return abs(u) <= W_.PLAZA_HALF and W_.CLIFF_V < v <= W_.EW_V + W_.STREET_HALF + 6


def pueblo_cells():
    """段々の家の部屋の格子(西の群れと鏡写しの東)。前の列の 2 部屋分を店・鍛冶屋(西)と宿(東)に。"""
    cols, rows = (W_.BU1 - W_.BU0) // W_.PITCH, (W_.BV1 - W_.BV0) // W_.PITCH
    rnd = random.Random(2500)
    cells = []
    merged = {(-1, 5): 'shop', (-1, 6): 'shop', (-1, 3): 'smith', (-1, 4): 'smith', (1, 5): 'inn', (1, 6): 'inn'}
    done = set()
    for side in (-1, 1):
        for i in range(cols):
            for j in range(rows):
                a0, a1 = W_.BU0 + i * W_.PITCH, W_.BU0 + (i + 1) * W_.PITCH
                u0, u1 = (a0, a1) if side < 0 else (-a1, -a0)
                v0, v1 = W_.BV0 + j * W_.PITCH, W_.BV0 + (j + 1) * W_.PITCH
                if any(math.hypot(u, v) > W_.R - 5 for u in (u0, u1) for v in (v0, v1)):
                    continue
                front, plaza = j == rows - 1, i == cols - 1
                fid = merged.get((side, i)) if front else None
                if fid:
                    if fid in done:
                        continue
                    done.add(fid)
                    a0 = W_.BU0 + (i) * W_.PITCH
                    a1 = W_.BU0 + (i + 2) * W_.PITCH
                    u0, u1 = (a0, a1) if side < 0 else (-a1, -a0)
                    cells.append(dict(id=fid, box=(u0, v0, u1, v1), lv=2, door=2, fac=True, side=side))
                    continue
                base = 1 + (rows - 1 - j) * 3 // (rows - 1)
                jit = rnd.randint(-1, 1)
                if front:
                    jit = max(0, jit)
                lv = max(1, min(4, base + jit))
                door = 2 if front else (1 if side < 0 else 3) if plaza else -1
                cells.append(dict(id='pueblo_%s%d_%d' % ('w' if side < 0 else 'e', i, j), box=(u0, v0, u1, v1), lv=lv, door=door, fac=False, side=side))
    return cells


def pueblo(c, cells_by_cell, hmap, idmap, seed):
    """段々の家の部屋(縦に 1〜4 段): 壁は日干し煉瓦、上の縁は切り石、4 段ごとに床、北西の角の梯子で全部の段と屋上へ。
    窓は外に出た面だけ。南が低い時は梁の端。高い隣の屋上へは、自分の屋上から隣の壁に梯子。段ごとに部屋と家具と灯り。"""
    u0, v0, u1, v1 = c['box']
    h = c['lv'] * FLOOR
    door = c['door']
    rnd = random.Random(seed)
    p = L.Plan('wadia_' + c['id'], 1, 1)
    p.rnd = random.Random(c['id'])
    mats = W_.ADOBE[seed % len(W_.ADOBE)]

    def patch():
        k = rnd.random()
        return S(mats[0] if k < 0.55 else mats[1] if k < 0.85 else mats[2])
    dpos = door_cell(c['box'], door) if door >= 0 else None
    for (u, v) in wcells(u0, v0, u1, v1):
        edge = u in (u0, u1) or v in (v0, v1)
        corner = u in (u0, u1) and v in (v0, v1)
        if edge:
            # 外の向き(角は両方)
            outs = [(0, -1)] * (v == v0) + [(0, 1)] * (v == v1) + [(-1, 0)] * (u == u0) + [(1, 0)] * (u == u1)
            nb = max(hmap.get((u + a, v + b), 0) for (a, b) in outs)
            along = u - u0 if v in (v0, v1) else v - v0
            p.set(u, 0, v, S('cut_sandstone'))
            for y in range(1, h + 1):
                if y <= nb and not corner:
                    s_ = patch()
                else:
                    s_ = S('cut_sandstone') if y == h else patch()
                    if not corner and along % 3 == 1 and y % FLOOR == 2 and y > nb:
                        s_ = S('brown_stained_glass')
                if dpos and (u, v) == dpos and y <= 2:
                    s_ = L.door('spruce', FACE[door], 'lower' if y == 1 else 'upper')
                elif dpos and (u, v) == dpos and y == 3:
                    s_ = S('cut_sandstone')
                p.set(u, y, v, s_)
                p.used.add((u, y, v))
        else:
            p.set(u, 0, v, L.planks('spruce'))
            for y in range(1, h):
                p.set(u, y, v, L.planks('spruce') if y % FLOOR == 0 else AIR)
                if y % FLOOR == 0:
                    p.used.add((u, y, v))
            p.set(u, h, v, S('packed_mud'))
    if c['fac']:
        for (u, v) in wcells(u0, v0, u1, v1):
            if v == v1 and u not in (u0, u1) and (u - u0) % 2 == 0:
                p.set(u, h - 1, v, S('blue_glazed_terracotta' if (u // 2) % 2 else 'light_blue_glazed_terracotta', facing='north'))
    # 梯子(北西の角の内、北の壁に付く)。屋上に口
    lad = (u0 + 1, v0 + 1)
    for y in range(1, h + 1):
        p.set(lad[0], y, lad[1], S('ladder', facing='south', waterlogged=False))
        p.used.add((lad[0], y, lad[1]))
    for f in range(c['lv']):
        y = f * FLOOR + 1
        p.keep.update({(lad[0] + 1, y, lad[1]), (lad[0], y, lad[1] + 1), (lad[0] + 1, y + 1, lad[1]), (lad[0], y + 1, lad[1] + 1)})
    if dpos:
        du, dv = DIRS[door]
        p.doors.append((dpos[0], dpos[1], FACE[door]))
        for y in (1, 2):
            p.keep.update({(dpos[0] - du, y, dpos[1] - dv), (dpos[0] - 2 * du, y, dpos[1] - 2 * dv)})
        p.set(dpos[0] + du, 3, dpos[1] + dv, S('spruce_slab', type='bottom', waterlogged=False))
    # 高い隣の屋上への梯子(自分の屋上から、隣の壁の真ん中に)
    me = idmap.get(((u0 + u1) // 2, (v0 + v1) // 2))
    for (a, b, fc) in ((0, -1, 'south'), (0, 1, 'north'), (-1, 0, 'east'), (1, 0, 'west')):
        if b:
            line = [(u, v0 if b < 0 else v1) for u in range(u0 + 1, u1)]
        else:
            line = [(u0 if a < 0 else u1, v) for v in range(v0 + 1, v1)]
        groups = {}
        for (u, v) in line:
            nid = idmap.get((u + a, v + b))
            if nid is not None and nid != me and hmap[(u + a, v + b)] > h:
                groups.setdefault(nid, []).append((u, v))
        for nid, segs in groups.items():
            if len(segs) < 3:
                continue
            wu, wv = segs[len(segs) // 2]
            lu, lv_ = wu - a, wv - b
            if (lu, lv_) == lad:
                wu, wv = segs[len(segs) // 2 + 1]
                lu, lv_ = wu - a, wv - b
            nh = cells_by_cell[nid]['lv'] * FLOOR
            for y in range(h + 1, nh + 1):
                p.set(lu, y, lv_, S('ladder', facing=fc, waterlogged=False))
    # 梁の端(南の面、南が低い時)
    if hmap.get(((u0 + u1) // 2, v1 + 1), 0) < h - 1:
        for u in (u0 + 1, u1 - 1):
            p.set(u, h - 1, v1 + 1, S('stripped_spruce_log', axis='z'))
    # 煙突
    if seed % 3 == 0 and c['lv'] >= 1:
        p.set(u1 - 1, h + 1, v1 - 1, S('mud_bricks'))
        p.set(u1 - 1, h + 2, v1 - 1, S('mud_brick_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    p.h, p.box_ = h, c['box']
    return p


def wadia_room(name, box, door, floors, seed, roles, ground_role):
    """岩陰の石積みの部屋・四角い塔(塔の家の作りで、壁は石積み)。"""
    C.WALLS = W_.MASON
    C.BANDS = ['cut_sandstone', 'smooth_red_sandstone']
    p = C.tower(name, box, door, floors, seed, roles, ground_role=ground_role)
    return p


def wadia_round(name, cu, cv, r, floors, seed, roles):
    """岩陰の丸い塔: 石積み、南に戸口、4 段ごとに床、北の壁の梯子、段ごとに部屋。"""
    h = floors * FLOOR
    rnd = random.Random(seed)
    p = L.Plan(name, 1, 1)
    p.rnd = random.Random(name)
    mats = W_.MASON[seed % 3]
    for (u, v) in wcells(cu - r - 1, cv - r - 1, cu + r + 1, cv + r + 1):
        d = math.hypot(u - cu, v - cv)
        if d > r + 0.5:
            continue
        if d > r - 0.6:
            p.set(u, 0, v, S('cut_sandstone'))
            for y in range(1, h + 1):
                s_ = S(mats[0] if rnd.random() < 0.6 else mats[1])
                if (u == cu or v == cv) and y % FLOOR == 2 and not (u == cu and v > cv):
                    s_ = S('brown_stained_glass')
                if u == cu and v > cv and y <= 2:
                    s_ = L.door('spruce', 'south', 'lower' if y == 1 else 'upper')
                p.set(u, y, v, s_)
                p.used.add((u, y, v))
            p.set(u, h + 1, v, S('cut_sandstone'))
        else:
            p.set(u, 0, v, L.planks('spruce'))
            for y in range(1, h):
                p.set(u, y, v, L.planks('spruce') if y % FLOOR == 0 else AIR)
            p.set(u, h, v, S('sandstone'))
    dv = max(v for (u, v) in wcells(cu, cv, cu, cv + r + 1) if math.hypot(0, v - cv) <= r + 0.5)
    p.doors.append((cu, dv, 'south'))
    for y in (1, 2):
        p.keep.update({(cu, y, dv - 1), (cu, y, dv - 2)})
    lad = (cu, cv - r + 1)
    for y in range(1, h + 1):
        p.set(lad[0], y, lad[1], S('ladder', facing='south', waterlogged=False))
    for f in range(floors):
        p.keep.update({(lad[0], f * FLOOR + 1, lad[1] + 1), (lad[0], f * FLOOR + 2, lad[1] + 1)})
        L.furnish(p, L.Spec(wood='spruce'), roles[f % len(roles)], f, cu - r + 1, cv - 1, cu + r - 1, cv + 1)
    p.h, p.box_ = h, (cu - r, cv - r, cu + r, cv + r)
    return p


def wadia_guild():
    """ギルドの館(岩陰の中、ファリド・ザイド)。箱(高さ 6)、奥の壁に掲示(本棚と書見台)、受付の台、刻印の学者の机と書見台、卓と椅子。看板 = 垂れ幕。"""
    C.WALLS = W_.MASON
    C.BANDS = ['cut_sandstone']
    box = (-6, -35, 6, -27)
    p = C.hall('wadia_guild', box, 2, 6, 99, floor_block='smooth_sandstone', pillars=False)
    f, W, D = frame(box, 2)
    for a in range(W):
        u, v = f(a, D - 1)
        p.put(u, 1, v, S('bookshelf') if a % 3 else S('lectern', facing='south', has_book=False, powered=False), force=True)
    counter_line(p, f, 3, 0, 4, 3, 'south', 'spruce')
    u, v = f(1, 4)
    p.spot('zayd', u, 1, v, 0.0)
    for (a, b, s_) in ((W - 1, 4, L.desk('spruce', 'west')), (W - 1, 3, S('lectern', facing='west', has_book=True, powered=False)),
                       (W - 1, 5, S('bookshelf')), (W - 2, 1, L.table('spruce'))):
        u, v = f(a, b)
        p.put(u, 1, v, s_, force=True)
    u, v = f(W - 3, 4)
    p.spot('farid', u, 1, v, 0.0)
    u0, v0, u1, v1 = box
    p.rooms.append(('guild', u0 + 1, v0 + 1, u1 - 1, v1 - 1, 1))
    d = p.dpos
    for a in (-3, 3):
        for y in (4, 5):
            p.set(d[0] + a, y, d[1] + 1, S('blue_wool') if y == 5 else S('yellow_wool'))
    return p


def wadia():
    pl = []
    place(pl, 'guild', wadia_guild())
    place(pl, 'tower_round', wadia_round('wadia_tower_round', -12, -30, 3, 2, 31, ['study', 'bedroom']), 'house')
    place(pl, 'tower_square', wadia_room('wadia_tower_square', (9, -32, 14, -27), 2, 2, 32, ['bedroom'], 'living'), 'house')
    place(pl, 'room_w', wadia_room('wadia_room_w', (-21, -30, -17, -26), 2, 1, 33, ['storage'], 'storage'), 'house')
    place(pl, 'room_e', wadia_room('wadia_room_e', (16, -30, 20, -26), 2, 1, 34, ['bedroom'], 'kitchen'), 'house')
    cells = pueblo_cells()
    hmap, idmap, by = {}, {}, {}
    for c in cells:
        u0, v0, u1, v1 = c['box']
        by[c['id']] = c
        for (u, v) in wcells(u0 + 1, v0 + 1, u1 - 1, v1 - 1):
            hmap[(u, v)] = c['lv'] * FLOOR
            idmap[(u, v)] = c['id']
    ROLES = ['bedroom', 'kitchen', 'living', 'storage', 'bedroom', 'study', 'workshop']
    for k, c in enumerate(cells):
        p = pueblo(c, by, hmap, idmap, 600 + k)
        u0, v0, u1, v1 = c['box']
        if c['fac']:
            fac_furnish(p, c)
        else:
            for fl in range(c['lv']):
                L.furnish(p, L.Spec(wood='spruce'), ROLES[(k + fl * 3) % len(ROLES)], fl, u0 + 1, v0 + 1, u1 - 1, v1 - 1)
        place(pl, c['id'] if c['fac'] else c['id'], p, 'facility' if c['fac'] else 'house', 'pueblo')
    g = Stamp('wadia_ground')
    busy = busy_of(pl)
    cells_ = {(u, v) for u in range(-58, 59) for v in range(-30, 60) if math.hypot(u, v) < W_.R - 6 and abs(v - W_.EW_V) <= W_.MAIN_HALF}
    lamps(g, cells_, busy, 13)

    def top(u, v):
        return 0

    def rock(u, y, v):
        if v <= W_.CLIFF_V:
            if W_.alcove(u, v):
                return y >= W_.ceiling(u, v)
            return True
        return any(math.hypot(u - a, v - b) <= 0.5 for (a, b) in W_.KIVAS) and y in (1, 2)
    return export('wadia', pl, g, lambda u, v: math.hypot(u, v) < W_.R - 2, top, (W_.LODE[0], W_.LODE[1] + 2), rock, fast=FAST)


def fac_furnish(p, c):
    """前の列の 2 部屋分の施設: 1 階 = 店(ハラ)・鍛冶屋(ファリス)・宿の帳場と食堂(フダ)、2 階 = 住まい / 客室。看板。"""
    u0, v0, u1, v1 = c['box']
    box = c['box']
    f, W, D = frame(box, 2)
    sp = L.Spec(wood='spruce')
    if c['id'] == 'shop':
        counter_line(p, f, 2, 0, W - 1, W - 1, 'south', 'jungle')
        u, v = f(2, 3)
        p.spot('hala', u, 1, v, 0.0)
        for a in range(W):
            u, v = f(a, D - 1)
            if p.free(u, 1, v):
                p.put(u, 1, v, L.shelf('jungle', 'south') if a % 2 else BARREL)
        for a in (0, W - 1):
            u, v = f(a, 0)
            p.put(u, 1, v, S('decorated_pot', facing='south', waterlogged=False, cracked=False))
        p.rooms.append(('shop', u0 + 1, v0 + 1, u1 - 1, v1 - 1, 1))
        L.furnish(p, sp, 'bedroom', 1, u0 + 1, v0 + 1, u1 - 1, v1 - 1)
        sign(p, box, 2, 3, BARREL)
    elif c['id'] == 'smith':
        out = 'south'
        for (a, b, s_) in ((W - 1, D - 1, S('blast_furnace', facing=out, lit=True)), (W - 2, D - 1, S('blast_furnace', facing=out, lit=True)),
                           (W - 3, D - 1, S('smoker', facing=out, lit=True)), (2, D - 1, S('water_cauldron', level=3)),
                           (3, D - 1, S('grindstone', face='floor', facing=out)), (W - 1, 1, S('smithing_table')), (W - 1, 0, BARREL),
                           (W - 4, 1, S('anvil', facing='east')), (2, 1, S('anvil', facing='east'))):
            u, v = f(a, b)
            p.put(u, 1, v, s_, force=True)
        u, v = f(W - 2, D - 1)
        for y in range(p.h + 1, p.h + 4):
            p.set(u, y, v0, S('cobblestone'))
        u, v = f(W // 2 + 1, 2)
        p.spot('faris', u, 1, v, 0.0)
        p.rooms.append(('smithy', u0 + 1, v0 + 1, u1 - 1, v1 - 1, 1))
        L.furnish(p, sp, 'storage', 1, u0 + 1, v0 + 1, u1 - 1, v1 - 1)
        sign(p, box, 2, 3, S('anvil', facing='north'))
    else:
        counter_line(p, f, 2, W - 5, W - 1, W - 5, 'south', 'jungle')
        u, v = f(W - 3, 3)
        p.spot('huda', u, 1, v, 0.0)
        for a in range(W - 4, W):
            u, v = f(a, D - 1)
            if p.free(u, 1, v) and (u, v) != f(W - 3, 3):
                p.put(u, 1, v, BARREL if a % 2 else L.shelf('jungle', 'south'))
        for (a, b) in ((2, 1), (2, 3)):
            u, v = f(a, b)
            p.put(u, 1, v, L.table('spruce'), force=True)
            F.put_on(p, u, 2, v, L.cup('wood', 'north', 2))
            for (du, fc) in ((-1, 'east'), (1, 'west')):
                p.put(u + du, 1, v, L.chair('spruce', fc, 'red'))
        p.rooms.append(('inn', u0 + 1, v0 + 1, u1 - 1, v1 - 1, 1))
        L.furnish(p, sp, 'bedroom', 1, u0 + 1, v0 + 1, u1 - 1, v1 - 1)
        sign(p, box, 2, 3, S('hay_block', axis='y'))


FAST = '--fast' in sys.argv


def main():
    towns = [a for a in sys.argv[1:] if not a.startswith('--')] or ['zahra', 'milha', 'wadia']
    bad = 0
    for t in towns:
        bad += len({'zahra': zahra, 'milha': milha, 'wadia': wadia}[t]())
    if bad:
        sys.exit(1)


if __name__ == '__main__':
    main()
