#!/usr/bin/env python3
"""リーフェの交易都市ミルフェン(中心 (460, 250)・地面 70)の町の作り直し。
依頼者の指示 2026-11-18「ミルフェン進めて。最初の町と同じ作り方(区画整理・広い道・全部の建物の内装・照明・NPC は建物の中)、ファンタジーライフを参考」。
今のまま Java(world/MilfenLayout)に残す物: 城壁と金の冠の塔と像、水路と帆船、門と石の橋、北西の高台の城と坂、岩山、畑、東の入江と木の橋、砂浜の亭、街道(門への道)。
町の所(TOWN: 広場の周りの平らな所)は Java の高さを 0 にそろえ、道と建物をここで組む。
書く物: mmmo_stamps/milfen_<建物>.stamp(前の型 milfen_house などとは別の名前: m_)・milfen_ground.stamp・milfen.json、tools/preview/milfen2_*.png
区割り(交易の都: 広場を市の立つ広場にし、東と南へ大通り(幅 7)、半径 52 の環の通り(幅 5)。門への街道は今のまま):
  広場の東の大通り = 北にギルド(アルドリック)・南に銀行(オズリック)、南の大通り = 西に宿(リサ)・東に雑貨屋(コーヴィン)、
  東の大通りの環の外 = 鍛冶屋(ブリュンヒルド)、南の大通りの突き当たり = 交易組合の館(エドムント)と商家(イネス)、ギルドの裏 = 鑑定所(メイベル)。
  広場の縁に市の屋台。ほかは家並み(参考 0786・0787: 蜂蜜色の砂岩の壁と青緑の屋根、塔の家)。
使い方: python3 tools/gen_milfen.py [--fast]
"""
import json
import math
import os
import random
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_silvara as SV
import gen_town1 as T
import mcrender as R
import town1_facilities as F
import town1_lib as L
import town1_interiors as I
from voxel_lib import AIR, OUT, Stamp, S, axis, slab, stairs

NAME = 'milfen'
PRE = 'm'                       # 型の名前(milfen_m_<建物>)。前の型(milfen_house など)と重ならないように
PREVIEW = T.PREVIEW
TOWN_R = 90                     # 町の所の半径
AVE = 3
LANE = 2
PLAZA_R = 14
RING = 52                       # 環の通りの半径
SEED = 4100
START = (0, 9)
L.ROOFS.setdefault('warped', ('warped_stairs', 'warped_planks', 'warped_slab'))

# ---- MilfenLayout と同じ形(雑音を使わない所だけ)
P_U0, P_U1, P_V0, P_V1 = -80, 4, -80, -8
RAMP_U0, RAMP_U1, RAMP_V0, RAMP_V1 = -8, -56, -7, -2
PEAKS = [(-98, -20, 40, 26), (-94, 22, 30, 22), (-24, -100, 44, 24), (34, -90, 34, 24), (62, -62, 26, 22), (-60, -98, 30, 18), (-104, -60, 36, 18)]
CREEK_A, CREEK_R0, CREEK_HALF = -14, 80, 3
FIELD_A0, FIELD_A1, FIELD_R0 = 104, 142, 72
GATES = [(140 / math.hypot(140, 550), -550 / math.hypot(140, 550)), (-160 / math.hypot(160, 80), 80 / math.hypot(160, 80))]
ROAD_HALF = 2.5


def road_dist(u, v):
    best = 1e9
    for (gx, gz) in GATES:
        t = u * gx + v * gz
        if t < 0:
            continue
        best = min(best, abs(u * gz - v * gx))
    return best


def creek_dist(u, v):
    a = math.radians(CREEK_A)
    cu, cv = math.cos(a), math.sin(a)
    t = u * cu + v * cv
    side = u * cv - v * cu + math.sin(t / 9.0) * 2
    if t >= CREEK_R0:
        return abs(side)
    return math.hypot(side, CREEK_R0 - t)


def plateau_out(u, v):
    du = P_U0 - u if u < P_U0 else (u - P_U1 if u > P_U1 else 0)
    dv = P_V0 - v if v < P_V0 else (v - P_V1 if v > P_V1 else 0)
    return math.hypot(du, dv)


def town(u, v):
    """町の所(Java の MilfenLayout.town と同じ)。高さは 0。"""
    r = math.hypot(u, v)
    if r > TOWN_R:
        return False
    if plateau_out(u, v) < 9:
        return False
    if u < -4 and v < 6:
        return False
    for (pu, pv, ph, pr) in PEAKS:
        if math.hypot(u - pu, v - pv) < pr * 1.25 + 4:
            return False
    if r >= FIELD_R0 - 4:
        a = math.degrees(math.atan2(v, u))
        if FIELD_A0 - 4 <= a <= FIELD_A1 + 4:
            return False
    if creek_dist(u, v) <= CREEK_HALF + 5:
        return False
    return True


def kind_at(u, v):
    if not town(u, v):
        return None
    r = math.hypot(u, v)
    if r <= PLAZA_R:
        return 'plaza'
    if road_dist(u, v) <= ROAD_HALF:
        return 'road'
    if abs(v) <= AVE and u > 0:
        return 'main'
    if abs(u) <= AVE and 0 < v <= 58:          # 南の大通りは交易組合の館の前まで
        return 'main'
    if abs(r - RING) <= LANE:
        return 'lane'
    return 'grass'


class Placed(T.Placed):
    def __init__(self, bid, plan, u0, v0, facing, kind='house', style=None):
        super().__init__(bid, plan, u0, v0, facing, kind)
        self.style = style

    def stamp(self):
        st = Stamp(NAME + '_' + PRE + '_' + self.id)
        st.paste(self.plan.st, self.ox, 0, self.oz, self.rot)
        return st


# ---- 建物(参考 0786・0787: 蜂蜜色の砂岩の壁・白樺の柱・青緑の屋根・金の縁)

HONEY = dict(base='stone', upper='timber', timber='birch', plaster='smooth_sandstone', stone='cut_sandstone', stone2='sandstone',
             door_wood='birch', floor_wood='birch', wood='birch', jetty=False, porch=True)


def house(name, W, D, seed, floors=2, style='honey'):
    if style == 'tower':
        return SV.round_house(name, seed, r=4, floors=2, wall='sand', roof='warped')
    roof = ['warped', 'warped', 'teal', 'blue'][seed % 4]
    kw = dict(HONEY)
    if style == 'jetty':
        kw.update(jetty=True, porch=False)
    p, sp = L.house(name, W=W, D=D, floors=floors, seed=seed, roof=roof, chimney='left' if seed % 2 else 'right', **kw)
    return p


def stall_ring(g, rnd):
    """広場の縁の市の屋台(交易の都)。"""
    goods = ['melon', 'pumpkin', 'hay_block', 'barrel', 'beehive', 'dried_kelp_block', 'honeycomb_block', 'oak_log']
    colors = [('red', 'white'), ('yellow', 'white'), ('blue', 'white'), ('green', 'white'), ('orange', 'white'), ('purple', 'white')]
    k = 0
    for ang in (30, 60, 120, 150, 210, 240, 300, 330):
        a = math.radians(ang)
        cu, cv = round(11 * math.cos(a)), round(11 * math.sin(a))
        if abs(cu) <= AVE + 2 or abs(cv) <= AVE + 2 or road_dist(cu, cv) < ROAD_HALF + 3 or kind_at(cu, cv) != 'plaza':
            continue
        good = goods[k % len(goods)]
        p = F.stall('stall', S(good) if good not in ('barrel', 'beehive', 'oak_log') else (S('barrel', facing='up', open=False) if good == 'barrel' else (
            S('beehive', facing='north', honey_level=5) if good == 'beehive' else axis('oak_log', 'y'))), colors[k % len(colors)])
        # 屋台の正面(北)を広場の真ん中へ
        fx, fz = -math.cos(a), -math.sin(a)
        rot = (1 if fx > 0 else 3) if abs(fx) > abs(fz) else (2 if fz > 0 else 0)
        g.paste(p.st, cu, 0, cv, rot)
        k += 1


# ---- 区割り

def layout():
    pl = []

    def add(bid, plan, u0, v0, facing, kind='house', style=None):
        pp = Placed(bid, plan, u0, v0, facing, kind, style)
        pl.append(pp)
        return pp

    kwf = dict(HONEY)
    add('guild', SV.guild(NAME + '_m_guild', 'aldric', roof='warped', kw=dict(kwf, timber='birch', plaster='smooth_sandstone')), 18, -19, 'south', 'facility')
    add('bank', SV.bank(NAME + '_m_bank', 'osric', kw=dict(kwf, upper='stone', stone='cut_sandstone', stone2='chiseled_sandstone')), 18, 6, 'north', 'facility')
    add('inn', SV.inn(NAME + '_m_inn', 'lysa', roof='warped', kw=dict(kwf, timber='birch'), card=False), -22, 18, 'east', 'facility')
    p_shop, sp = F.shop(NAME + '_m_shop', 'corvin', 12, 10, 'warped', ('cyan', 'white'), 'general', plaster='smooth_sandstone', base='stone',
                        timber='birch', jetty=False, seed=81, symbol=S('barrel', facing='up', open=False))
    add('shop', p_shop, 6, 18, 'west', 'facility')
    p_smith, sp = F.smith(name=NAME + '_m_smithy', npc='brunhild', timber='birch', plaster='smooth_sandstone', roof='warped', shed='warped_stairs',
                          post='stripped_birch', stone2='sandstone', seed=82)
    p_smith.W = sp.W + 8
    add('smithy', p_smith, 58, 6, 'north', 'facility')
    hall, sp = L.house(NAME + '_m_trade', W=17, D=12, floors=2, seed=83, roof='warped', chimney='left', rooms=[['none'], ['study', 'bedroom']],
                       **dict(kwf, upper='stone', stone='cut_sandstone'))
    # 交易組合の館: 1 階 = 帳場の台と商いの品(樽・羊毛の反物・蜂蜜)、組合長エドムントは台の奥
    zc = 6
    for x in range(1, 16):
        if x == 13:
            hall.keep.add((x, 1, zc))
            hall.keep.add((x, 2, zc))
            continue
        hall.put(x, 1, zc, L.counter('birch', 'north', 'birch_planks', 1 + x % 3), force=True)
    hall.spot('edmund', 6, 1, zc + 1, 180.0)
    hall.spot('harold', 10, 1, zc + 1, 180.0)   # 交易場の係(2026-11-20)
    hall.spot('hollis', 2, 1, zc + 1, 180.0)    # 魔物の図録の記録係(2026-11-21)
    for (x, z, s2) in ((1, 1, S('barrel', facing='up', open=False)), (1, 2, S('red_wool')), (15, 1, S('honey_block')), (15, 2, S('blue_wool')),
                       (1, 3, S('barrel', facing='up', open=False)), (15, 3, S('barrel', facing='up', open=False))):
        hall.put(x, 1, z, s2)
    for x in range(1, 16):
        if hall.free(x, 1, 10):
            hall.put(x, 1, 10, S('bookshelf') if x % 2 else S('barrel', facing='north', open=False))
    hall.rooms.append(('trade', 1, 1, 15, 10, 1))
    F.sign_bracket(hall, 3, 5, 0, S('gold_block'), 'north')
    add('trade', hall, -8, 60, 'north', 'facility')
    ines = house(NAME + '_m_ines', 11, 9, 84)
    x, z = SV.RN.find_spot(ines, [(6, 2), (4, 2), (7, 2), (3, 3), (6, 3)])
    ines.spot('ines', x, 1, z, 180.0)
    add('ines', ines, 12, 62, 'north', 'facility')
    add('appraiser', SV.appraiser(NAME + '_m_appraiser', 'mabel', roof='warped'), 22, -36, 'south', 'facility')
    boxes = [p.box for p in pl]
    n = [0]

    def free_box(b, margin=1):
        u0, v0, u1, v1 = b
        for (a0, b0, a1, b1) in boxes:
            if u0 - margin <= a1 and u1 + margin >= a0 and v0 - margin <= b1 and v1 + margin >= b0:
                return False
        for u in range(u0 - 1, u1 + 2):
            for v in range(v0 - 1, v1 + 2):
                k = kind_at(u, v)
                if k is None or (k != 'grass' and u0 <= u <= u1 and v0 <= v <= v1):
                    return False
                if road_dist(u, v) <= ROAD_HALF + 1:
                    return False
        return True

    def try_add(st, W, D, u0, v0, facing, seed):
        plan = house(NAME + '_m_h%d' % n[0], W, D, seed, style=st)
        pp = Placed('h%d' % n[0], plan, u0, v0, facing, 'house', st)
        if free_box(pp.box):
            pl.append(pp)
            boxes.append(pp.box)
            n[0] += 1
            return pp
        return None

    rnd = random.Random(SEED)
    # 大通りの両側の家並み(間口 7〜9、1 マスあけ)
    for (alongU, frm, to, f0, f1, facing) in ((True, 16, 88, -14, -5, 'south'), (True, 16, 88, 5, 14, 'north'),
                                              (False, 16, 88, -14, -5, 'east'), (False, 16, 88, 5, 14, 'west')):
        p = frm
        while p <= to - 6:
            W = rnd.randint(7, 9)
            D = rnd.randint(8, 9)
            st = 'jetty' if rnd.random() < 0.3 else 'honey'
            if alongU:
                u0, v0 = p, (f1 - D + 1 if facing == 'south' else f0)
            else:
                u0, v0 = (f1 - D + 1 if facing == 'east' else f0), p
            got = try_add(st, W, D, u0, v0, facing, 100 + n[0])
            p += (W + 1) if got else 2
    # 通り(大通り・環の通り・街道・広場)に面する所を、真ん中から近い順に埋める(正面は一番近い通り、通りから 2 マス下がる)
    streets = {k for k, kk in ((c, kind_at(*c)) for c in [(u, v) for u in range(-92, 93) for v in range(-92, 93)]) if kk in ('main', 'lane', 'road', 'plaza')}
    cands = []
    for u in range(-90, 91, 2):
        for v in range(-90, 91, 2):
            if kind_at(u, v) != 'grass':
                continue
            for dist in range(3, 17):
                hit = [(du, dv) for (du, dv) in ((0, -1), (0, 1), (1, 0), (-1, 0)) if (u + du * dist, v + dv * dist) in streets]
                if hit:
                    cands.append((math.hypot(u, v), u, v, hit[0], dist))
                    break
    cands.sort()
    for (_, u, v, (du, dv), dist) in cands:
        facing = {(0, -1): 'north', (0, 1): 'south', (1, 0): 'east', (-1, 0): 'west'}[(du, dv)]
        st = 'tower' if rnd.random() < 0.2 else ('jetty' if rnd.random() < 0.3 else 'honey')
        W, D = (9, 9) if st == 'tower' else (rnd.randint(7, 9), rnd.randint(8, 9))
        w2, d2 = (W, D) if facing in ('north', 'south') else (D, W)
        # 正面の辺を (u, v) + 通りの側に合わせる
        if facing == 'north':
            u0, v0 = u - w2 // 2, v + du * 0 - 0
        elif facing == 'south':
            u0, v0 = u - w2 // 2, v - d2 + 1
        elif facing == 'west':
            u0, v0 = u, v - d2 // 2
        else:
            u0, v0 = u - w2 + 1, v - d2 // 2
        try_add(st, W, D, u0, v0, facing, 300 + n[0])
    return pl


def lamp(g, u, v):
    g.set(u, 1, v, S('sandstone_wall', east='none', west='none', north='none', south='none', up=True, waterlogged=False))
    g.set(u, 2, v, L.fence('birch_fence'))
    g.set(u, 3, v, L.fence('birch_fence'))
    g.set(u, 4, v, L.lantern(False))


def build_ground(placed):
    g = Stamp(NAME + '_m_ground')
    rnd = random.Random(SEED)
    kinds = {}
    busy = T.blocked(placed)
    for u in range(-TOWN_R - 1, TOWN_R + 2):
        for v in range(-TOWN_R - 1, TOWN_R + 2):
            k = kind_at(u, v)
            if k is None:
                continue
            kinds[(u, v)] = k
            q = rnd.random()
            if k == 'plaza':
                d = math.hypot(u, v)
                g.set(u, 0, v, S('cut_sandstone') if abs(d - 10) < 0.6 else S(['smooth_sandstone', 'sandstone', 'cut_sandstone', 'smooth_sandstone'][(u * 3 + v * 7) % 4]))
            elif k == 'main':
                curb = (abs(v) == AVE and abs(u) > AVE) or (abs(u) == AVE and abs(v) > AVE)
                g.set(u, 0, v, S('cut_sandstone') if curb else S(['smooth_sandstone', 'sandstone', 'stone_bricks', 'smooth_sandstone'][int(q * 4)]))
            elif k == 'lane':
                g.set(u, 0, v, S(['dirt_path', 'dirt_path', 'sandstone', 'gravel'][int(q * 4)]))
    # 広場の市の屋台、長椅子、灯り
    stall_ring(g, rnd)
    for (u, v) in ((-14, -6), (-6, -14), (6, -14), (14, -6), (-14, 6), (6, 14), (-6, 14), (14, 6)):
        if kinds.get((u, v)) in ('grass', 'plaza') and (u, v) not in busy:
            lamp(g, u, v)
            busy.add((u, v))
    # 通りの灯り
    for t in range(20, 90, 10):
        for (u, v) in ((t, AVE + 1), (t, -AVE - 1), (AVE + 1, t), (-AVE - 1, t)):
            if kinds.get((u, v)) == 'grass' and (u, v) not in busy:
                lamp(g, u, v)
                busy.add((u, v))
    for ang in range(0, 360, 15):
        a = math.radians(ang)
        u, v = round((RING + LANE + 1) * math.cos(a)), round((RING + LANE + 1) * math.sin(a))
        if kinds.get((u, v)) == 'grass' and (u, v) not in busy:
            lamp(g, u, v)
            busy.add((u, v))
    # 裏庭と庭木
    for p in placed:
        if p.kind != 'house':
            continue
        u0, v0, u1, v1 = p.box
        back = {'north': (0, 1), 'south': (0, -1), 'east': (-1, 0), 'west': (1, 0)}[p.facing]
        cu = (u0 + u1) // 2 + back[0] * ((u1 - u0) // 2 + 4)
        cv = (v0 + v1) // 2 + back[1] * ((v1 - v0) // 2 + 4)
        if all(kinds.get((cu + du, cv + dv)) == 'grass' and (cu + du, cv + dv) not in busy for du in range(-2, 3) for dv in range(-2, 3)):
            if rnd.random() < 0.5:
                T.garden(g, cu, cv, rnd)
            else:
                T.tree(g, cu, cv, rnd.choice(['oak', 'birch']), rnd)
            for du in range(-2, 3):
                for dv in range(-2, 3):
                    busy.add((cu + du, cv + dv))
    for (u, v), k in list(kinds.items()):
        if k == 'grass' and (u, v) not in busy and g.get(u, 1, v) is None:
            q = rnd.random()
            if q < 0.004 and all(kinds.get((u + du, v + dv)) == 'grass' and (u + du, v + dv) not in busy for du in range(-2, 3) for dv in range(-2, 3)):
                T.tree(g, u, v, 'oak', rnd)
                for du in range(-2, 3):
                    for dv in range(-2, 3):
                        busy.add((u + du, v + dv))
            elif q < 0.08:
                g.set(u, 1, v, S('short_grass'))
            elif q < 0.11:
                g.set(u, 1, v, S(rnd.choice(['dandelion', 'poppy', 'oxeye_daisy', 'cornflower', 'azure_bluet'])))
    return g, kinds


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
                if n in seen or (n[0], n[2]) not in kinds and n[1] == 1 or n[1] < 0 or n[1] > 20:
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
    s = 4
    n = 2 * 112 + 1
    im = Image.new('RGB', (n * s, n * s), (60, 90, 140))
    d = ImageDraw.Draw(im)
    d.ellipse([0, 0, n * s, n * s], fill=(100, 110, 90))
    col = {'plaza': (220, 210, 170), 'main': (200, 190, 150), 'road': (170, 140, 100), 'lane': (175, 150, 105), 'grass': (110, 160, 80)}
    for (u, v), k in kinds.items():
        d.rectangle([(u + 112) * s, (v + 112) * s, (u + 113) * s - 1, (v + 113) * s - 1], fill=col.get(k, (0, 0, 0)))
    for p in placed:
        u0, v0, u1, v1 = p.box
        c = (210, 120, 60) if p.kind == 'facility' else (190, 160, 120)
        d.rectangle([(u0 + 112) * s, (v0 + 112) * s, (u1 + 113) * s - 1, (v1 + 113) * s - 1], fill=c, outline=(40, 30, 20))
        d.text(((u0 + 112) * s + 2, (v0 + 112) * s + 2), p.id, fill=(0, 0, 0))
    im.save(out)


def main():
    fast = '--fast' in sys.argv
    placed = layout()
    for i, a in enumerate(placed):
        for b in placed[i + 1:]:
            (a0, b0, a1, b1), (c0, d0, c1, d1) = a.box, b.box
            if a0 <= c1 and a1 >= c0 and b0 <= d1 and b1 >= d0:
                raise SystemExit(f'重なり: {a.id} {a.box} と {b.id} {b.box}')
        for u in range(a.box[0], a.box[2] + 1):
            for v in range(a.box[1], a.box[3] + 1):
                if kind_at(u, v) is None:
                    raise SystemExit(f'町の所の外: {a.id} {a.box} ({u},{v})')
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
    meta = {'version': 1, 'ground': NAME + '_m_ground', 'buildings': []}
    for f in os.listdir(OUT):
        if f.startswith(NAME + '_' + PRE + '_') and f.endswith('.stamp'):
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
        e = {'id': p.id, 'stamp': NAME + '_' + PRE + '_' + p.id, 'kind': p.kind, 'box': list(p.box), 'top': top, 'facing': T.rotate_dir('north', p.rot),
             'doors': doors, 'spots': spots, 'rooms': rooms, 'sale': False, 'wall_top': getattr(p.plan, 'wall_top', top)}
        meta['buildings'].append(e)
    with open(os.path.join(OUT, NAME + '.json'), 'w', encoding='utf-8') as f:
        json.dump(meta, f, ensure_ascii=False, indent=1)
    plan_image(placed, kinds, os.path.join(PREVIEW, 'milfen2_plan.png'))
    if not fast:
        R.render(world, os.path.join(PREVIEW, 'milfen2_iso_se.png'), yaw=0, scale=4)
        R.render({k: v for k, v in world.items() if abs(k[0]) <= 30 and abs(k[2]) <= 30}, os.path.join(PREVIEW, 'milfen2_square.png'), yaw=0, scale=8)
    houses = [p for p in placed if p.kind == 'house']
    print(len(placed), 'buildings', len(houses), 'houses', len(bad), 'problems')


if __name__ == '__main__':
    main()
