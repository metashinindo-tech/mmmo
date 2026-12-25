#!/usr/bin/env python3
"""場所ごとの変種 10 種(狩場 6 か所以上に出る 5 種 × 2。依頼者の選択 2026-12-24「3 は A」)の形。形・絵・動き・技の時刻をここから書き出す(Java は mob/kinds、元の種類は mob/Variants)。

調べた事
- 風に削られた石(三稜石・ヤルダン): 風の来る側が鈍く、後ろへ細く伸びる。面と面の境が鋭い稜になり、面に溝が走る。
- 閃電岩: 砂に落ちた雷の通り道が、枝分かれした管のガラスになった物。外は砂粒でざらつき、中はガラス質。木の根の形。
- 蜂の巣: 紙の層が段になって重なる。割れ目から六角の部屋が見える。 / 麦: 茎の先の穂は節ごとに粒が互い違い、先に長い芒。
- 卓状台地: 硬い岩の蓋が残り、下の柔らかい層が階段状に削れる。 / 発掘の壺: 口が狭く胴が張る。割れて欠ける。
- 借りた考え(形・名前・絵は写さない): モンスターハンターの亜種・環境で変わった個体 = 色替えでなく、棲む場所の物を体に纏い、
  その部位が新しい攻撃になる。だから変える部位は 1 か所を大きく、遠目でどの場所の個体か分かるようにする。
使い方: python3 tools/mob_variants.py [名前...] → 素材と mob_moves を書き、tools/preview/mob_<名前>.png・motion_<名前>_<動き>.png を出す。
  --look [名前...] = 見た目の見本だけ(tools/preview/variant_<名前>.png)
"""
import math
import os
import sys

import gen_mobs as G
from gen_mobs import rad, _parts

FUR, PALE, DARK, NOSE, EYE, TOOTH = range(6)


def drop(part, mats):
    """その材の箱を外す。"""
    part.cubes = [c for c in part.cubes if c[0] not in mats]
    for c in part.children: drop(c, mats)


def own(part):
    """その骨の箱(名前の無い子)を全部外す。"""
    part.cubes = []
    part.children = [c for c in part.children if not c.name.startswith('p') or c.name.startswith(('paw', 'pastern', 'palp'))]


def base_wolf(fur, pale, dark, eye):
    m, mats, hy, decals = G.wolf(morph=True)
    mats.update({FUR: ('fur', fur), PALE: ('fur', pale), DARK: ('fur', dark), EYE: ('eye', eye)})
    return m, mats, hy, decals, _parts(m)


# ---------------------------------------------------------------- 平原狼
def wind_wolf():
    """岩刃狼(風削りの岩原)。鬣・肩・肘・尾が、風に削られた石の刃に置き換わる。刃は後ろへ流れ、溝に風が光る。"""
    m, mats, hy, decals, p = base_wolf((104, 92, 84), (158, 146, 132), (66, 58, 56), (190, 245, 232))
    ROCK, ROCK_L, WIND = 6, 7, 8
    mats.update({ROCK: ('stone', (188, 170, 140)), ROCK_L: ('stone', (224, 210, 180)), WIND: ('glow', (180, 244, 232))})

    def blade(parent, x, y, z, L, h, w, pitch, roll=0.0, yaw=0.0):
        """後ろへ流れる刃: 前が厚く、後ろへ段々に細く低い。"""
        b = m.part(parent, (x, y, z), (rad(pitch), rad(yaw), rad(roll)))
        n = 4
        for i in range(n):
            k = i / n
            hh = max(1.0, round(h * (1 - k * 0.75)))
            ww = max(1.0, round(w * (1 - k * 0.6)))
            m.box(b, ROCK if i % 2 == 0 else ROCK_L, -ww / 2, -hh, i * L / n, ww, hh, L / n + 0.2)
        m.box(b, WIND, -w / 2 - 0.15, -h * 0.55, 0.6, w + 0.3, 0.6, L * 0.45)
        return b
    ch, lo, ne, he = p['chest'], p['loin'], p['neck'], p['head']
    for sx in (-1, 1):
        blade(ch, sx * 2.6, -1.6, -7.5, 16, 7, 2, 32, sx * 24, sx * 10)      # 肩の大きな刃
        blade(ch, sx * 3.0, 1.4, -4.0, 9, 4, 1, 6, sx * 70, sx * 14)       # 脇の刃
        blade(p['forearm_f' + ('l' if sx > 0 else 'r')], sx * 0.6, 1.0, 0.6, 5, 2, 1, 35)
        blade(p['shin_h' + ('l' if sx > 0 else 'r')], sx * 0.4, 1.0, 0.6, 4, 2, 1, 20)
        blade(he, sx * 2.2, -1.8, -1.5, 6, 3, 1, 20, sx * 30)               # 耳の後ろへ流れる刃
    blade(ne, 0, -1.6, -4.5, 10, 6, 2, 46)
    blade(lo, 0, -2.0, 1.0, 9, 5, 2, 24)
    for t in ('tail1', 'tail2', 'tail3'): own(p[t])
    p['tail1'].children = [p['tail2']]; p['tail2'].children = [p['tail3']]
    m.box(p['tail1'], FUR, -1, -1, -0.3, 2, 2, 3.4)
    m.box(p['tail2'], ROCK, -1.5, -2, -0.4, 3, 4, 4)                        # 尾は舟を伏せた形の石
    m.box(p['tail2'], WIND, -1.65, -0.3, 0.4, 3.3, 0.6, 3)
    m.box(p['tail3'], ROCK_L, -1, -2, 0, 2, 4, 3)
    m.box(p['tail3'], ROCK, -0.5, -1.5, 3, 1, 3, 3)
    m.box(p['tail3'], ROCK_L, -0.5, -0.5, 6, 1, 1, 3)
    decals = [d for d in decals if d[1] is not p['tail3']]
    return m, mats, hy, decals


def wheat_wolf():
    """穂波狼(黄金の麦の野・捨て牧の野)。背と首が実った麦の畑で、尾は赤い布で縛った麦の束。伏せると畑に紛れる。"""
    import random
    rnd = random.Random(7)
    m, mats, hy, decals, p = base_wolf((190, 156, 92), (232, 212, 160), (136, 98, 50), (255, 150, 50))
    STEM, EAR, EAR_D, CLOTH, GLOW = 6, 7, 8, 9, 10
    mats.update({STEM: ('moss', (176, 162, 74)), EAR: ('bone', (236, 190, 84)), EAR_D: ('bone', (204, 150, 54)), CLOTH: ('cloth', (176, 50, 40)), GLOW: ('glow', (255, 214, 110))})

    def ear(parent, x, y, z, L, pitch, roll, big=False):
        s = m.part(parent, (x, y, z), (rad(pitch), 0, rad(roll)))
        m.box(s, STEM, -0.5, -L, -0.5, 1, L, 1)
        e = m.part(s, (0, -L, 0), (rad(-16), 0, 0))
        m.box(e, EAR, -1, -4, -1, 2, 4, 2)
        m.box(e, EAR_D, -1.4, -3.2, -0.5, 2.8, 1, 1)                          # 互い違いの粒
        m.box(e, EAR_D, -0.5, -2.0, -1.4, 1, 1, 2.8)
        m.box(e, GLOW if big else EAR_D, -0.5, -5.6, -0.5, 1, 1.6, 1)
        for a in (-1, 1): m.box(e, STEM, -0.15, -3.0, -0.15, 0.3, 3, 0.3, off=(a * 0.7, -4, 0), rot=(0, 0, rad(a * 14)))   # 芒
    for bone, z0, z1, y, xs, L in ((p['neck'], -4.0, 0.5, -1.8, (-1.4, 1.4), 3), (p['chest'], -7.0, 0.5, -2.8, (-2.4, 0, 2.4), 4), (p['loin'], 1.5, 8.0, -2.2, (-1.8, 1.8), 3)):
        z = z0
        while z <= z1:
            for x in xs:
                ear(bone, x + rnd.uniform(-0.4, 0.4), y, z + rnd.uniform(-0.6, 0.6), L + rnd.randint(-1, 1), -34 + rnd.uniform(-10, 10), x * 9 + rnd.uniform(-6, 6), rnd.random() < 0.35)
            z += 2.2
    for s, sx in (('l', 1), ('r', -1)):
        own(p['ear_' + s])
        ear(p['ear_' + s], 0, 0, 0, 1, -20, sx * 20)
        for leg in ('forearm_f' + s, 'hock_h' + s):
            m.box(p[leg], CLOTH, -1.3, 1.2, -1.3, 2.6, 1, 2.6)
            for k in range(4): m.box(p[leg], STEM, -0.4, -2.0, -0.4, 0.8, 2, 0.8, off=(math.cos(k * 1.57) * 1.1, 1.4, math.sin(k * 1.57) * 1.1), rot=(rad(-math.sin(k * 1.57) * 16), 0, rad(math.cos(k * 1.57) * 16)))
    for t in ('tail1', 'tail2', 'tail3'): own(p[t])
    p['tail1'].children = [p['tail2']]; p['tail2'].children = [p['tail3']]
    m.box(p['tail1'], STEM, -1, -1, -0.5, 2, 2, 4)
    m.box(p['tail2'], CLOTH, -1.6, -1.6, -0.4, 3.2, 3.2, 1.4)
    for k in range(9):
        a = k * 2 * math.pi / 8
        r = 0.0 if k == 8 else 1.0
        ear(p['tail2'], r * math.cos(a), r * math.sin(a), 0.6, 4, -90 + 16 * r * math.sin(a) * -1, 0, k % 3 == 0)
    decals = [d for d in decals if d[1] not in (p['tail3'], p['ear_l'], p['ear_r'])]
    return m, mats, hy, decals


# ---------------------------------------------------------------- 角猪
def base_boar(hide, bristle, eye):
    m, mats, hy, decals = G.boar()
    drop(m.root, (7, 8, 9, 10))
    for k in (7, 8, 9, 10): mats.pop(k)
    mats.update({0: ('hide', hide), 1: ('fur', bristle), 3: ('eye', eye)})
    return m, mats, hy, decals, _parts(m)


def _horn_bone(m, head):
    return m.part(head, (0, -3.0, -3.4), (0.35, 0, 0))


def scrap_boar():
    """鉄くず猪(鉄くずの尾根・ゴブリンの野営地)。捨てられた剣・槍・鍋・盾の鉄が肉に食い込んで背を覆う。食い込んだ所は炉の色に焼ける。"""
    m, mats, hy, decals, p = base_boar((92, 72, 62), (48, 40, 38), (255, 120, 40))
    IRON, RUST, BLADE, WOOD, HOT, LEATHER = 7, 8, 9, 10, 11, 12
    mats.update({IRON: ('iron', (150, 150, 156)), RUST: ('iron', (150, 86, 54)), BLADE: ('blade', (190, 194, 204)), WOOD: ('wood', (112, 78, 48)),
                 HOT: ('glow', (255, 128, 40)), LEATHER: ('leather', (96, 58, 40))})
    ch, lo, he, jaw = p['chest'], p['loin'], p['head'], p['jaw']

    def sword(parent, x, y, z, L, pitch, roll, spear=False):
        b = m.part(parent, (x, y, z), (rad(pitch), 0, rad(roll)))
        m.box(b, HOT, -1.2, -0.8, -1.2, 2.4, 1, 2.4)
        if spear:
            m.box(b, WOOD, -0.5, -L, -0.5, 1, L, 1)
            m.box(b, LEATHER, -0.8, -L * 0.6, -0.8, 1.6, 1, 1.6)
        else:
            m.box(b, BLADE, -1, -L * 0.62, -0.5, 2, L * 0.62, 1)
            m.box(b, RUST, -2.5, -L * 0.62 - 1, -0.5, 5, 1, 1)
            m.box(b, LEATHER, -0.5, -L * 0.62 - 4, -0.5, 1, 3, 1)
            m.box(b, RUST, -1, -L * 0.62 - 5, -1, 2, 1, 2)
    sword(ch, -2.2, -5.0, -6.5, 12, -28, -20)
    sword(ch, 2.4, -5.0, -5.0, 14, -40, 16)
    sword(ch, 0.2, -5.6, -3.0, 15, -50, 4, True)
    sword(ch, 3.6, -3.0, -2.0, 11, -34, 48, True)
    sword(lo, -1.8, -3.0, 2.0, 11, -46, -26)
    sword(lo, 1.6, -3.0, 5.0, 10, -52, 18)
    # 横腹の板金(鋲つき)と、左の肩の割れた丸盾
    for sx in (-1, 1):
        for i, (z, y, w, h) in enumerate(((-8.5, -3, 5, 5), (-3.5, -2, 4, 6))):
            m.box(ch, IRON if i == (sx > 0) else RUST, -0.5, y, z, 1, h, w, off=(sx * 5.3, 0, 0), rot=(0, 0, sx * rad(-4)))
            for (dy, dz) in ((0.6, 0.6), (h - 1.6, 0.6), (0.6, w - 1.6), (h - 1.6, w - 1.6)):
                m.box(ch, HOT if (dy, dz) == (0.6, 0.6) else BLADE, -0.8, y + dy, z + dz, 1.6, 1, 1, off=(sx * 5.3, 0, 0), rot=(0, 0, sx * rad(-4)))
        m.box(lo, RUST, -0.5, -2, 1.5, 1, 4, 5, off=(sx * 4.2, 0, 0))
        m.box(lo, HOT, -0.6, 2, 1.8, 1.2, 0.6, 4.4, off=(sx * 4.2, 0, 0))
    sh = m.part(ch, (5.9, -4.2, -5.5), (rad(12), 0, rad(-26)))
    m.box(sh, WOOD, -0.5, -4, -4, 1, 8, 8)
    m.box(sh, IRON, -0.7, -4.6, -3, 1.4, 1, 6); m.box(sh, IRON, -0.7, 3.6, -3, 1.4, 1, 6)
    m.box(sh, IRON, -1.4, -1.5, -1.5, 2.8, 3, 3)
    # 額は折れた大剣、牙は鎌の刃、頭に鍋の兜
    m.box(he, IRON, -3.5, -4, -3.5, 7, 2, 5)
    m.box(he, RUST, -4, -2.4, -4, 8, 1, 6)
    h = _horn_bone(m, he)
    m.box(h, HOT, -1.8, -1.6, -1.2, 3.6, 1, 2.4)
    m.box(h, BLADE, -1.5, -8, -0.5, 3, 7, 1)
    m.box(h, BLADE, -1.5, -10, -0.5, 2, 2, 1)
    m.box(h, BLADE, -1.5, -11, -0.5, 1, 1, 1)
    for sx in (-1, 1):
        t = m.part(jaw, (sx * 2.4, 0.6, -2.9), (0.7, 0, -sx * 0.45))
        m.box(t, RUST, -1, -2, -1, 2, 3, 2)
        m.box(t, BLADE, -0.5, -5, -1, 1, 4, 2)
        t2 = m.part(t, (0, -5, 0), (rad(-34), 0, 0))
        m.box(t2, BLADE, -0.5, -3, -1, 1, 3, 1.6)
    return m, mats, hy, decals


def hive_boar():
    """巣負い猪(蜂鳴きの斜面)。肩の盛り上がりが丸ごと蜂の巣(紙の層と、割れ目から見える蜜の部屋)。背の後ろは花畑で、蜂が周りを飛ぶ。"""
    m, mats, hy, decals, p = base_boar((124, 88, 58), (92, 62, 36), (255, 196, 60))
    PAPER, PAPER_D, CELL, HONEY, LEAF, PETAL, PETAL2, CORE, WING = 7, 8, 9, 10, 11, 12, 13, 14, 15
    mats.update({PAPER: ('hide', (206, 172, 116)), PAPER_D: ('hide', (166, 126, 74)), CELL: ('hide', (112, 72, 30)), HONEY: ('glow', (255, 186, 40)),
                 LEAF: ('moss', (92, 142, 56)), PETAL: ('cloth', (238, 232, 240)), PETAL2: ('cloth', (226, 120, 160)), CORE: ('glow', (255, 222, 110)), WING: ('bone', (226, 236, 244))})
    ch, lo, he, jaw = p['chest'], p['loin'], p['head'], p['jaw']
    # 巣: 上ほど小さい層を重ね、少しずつずらす
    hive = m.part(ch, (0, -4.0, -4.6), (rad(-6), 0, 0), name='hive')
    for i, (w, d) in enumerate(((10, 10), (12, 11), (11, 11), (9, 9), (6, 7), (3, 4))):
        m.box(hive, PAPER if i % 2 == 0 else PAPER_D, -w / 2 + (0.5 if i % 2 else 0), -2 * (i + 1), -d / 2, w, 2, d)
    # 割れ目: 左右の面に六角の部屋(蜜が光る)
    for sx in (-1, 1):
        for (y, z, g) in ((-3, -2.5, 1), (-3, 0, 1), (-3, 2.5, 0), (-5, -1.2, 1), (-5, 1.2, 1), (-7, -2.2, 0), (-7, 0, 1), (-1, -1.2, 1)):
            x = 6.1 if y > -6 else 5.0
            m.box(hive, CELL, sx * x - 0.5, y - 1.1, z - 1.1, 1, 2.2, 2.2)
            m.box(hive, HONEY if g else CELL, sx * x - 0.65, y - 0.6, z - 0.6, 1.3, 1.2, 1.2)
        for (z, L) in ((-3.5, 4), (0.8, 6), (3.0, 3)):                       # 蜜の垂れ
            m.box(hive, HONEY, sx * 5.8 - 0.5, -1.4, z, 1, L, 1)
    m.box(hive, CELL, -1.5, -5, -6, 3, 3, 1); m.box(hive, HONEY, -0.9, -4.4, -6.2, 1.8, 1.8, 1)   # 巣の口
    # 腰の花畑
    m.box(lo, LEAF, -3.5, -4.2, 0.5, 7, 1, 8.5)
    for i, (x, z, h) in enumerate(((-2.6, 1.6, 3), (0.2, 2.4, 4), (2.6, 3.2, 3), (-1.4, 4.6, 4), (1.4, 5.8, 3), (-2.8, 7.4, 2), (2.6, 7.8, 2), (0.0, 8.0, 3))):
        f = m.part(lo, (x, -4.0, z), (rad(-8 + i * 2), 0, rad(x * 5)))
        m.box(f, LEAF, -0.25, -h, -0.25, 0.5, h, 0.5)
        pt = PETAL if i % 2 else PETAL2
        m.box(f, pt, -1.5, -h - 0.5, -0.5, 3, 1, 1); m.box(f, pt, -0.5, -h - 0.5, -1.5, 1, 1, 3)
        m.box(f, CORE, -0.5, -h - 1, -0.5, 1, 1, 1)
    # 牙と角は蜜の色に固まる
    h = _horn_bone(m, he)
    m.box(h, PAPER_D, -1.5, -2, -1.5, 3, 2, 3); m.box(h, HONEY, -1, -5, -1, 2, 3, 2); m.box(h, HONEY, -0.5, -7, -0.5, 1, 2, 1)
    for sx in (-1, 1):
        t = m.part(jaw, (sx * 2.4, 0.6, -2.9), (0.6, 0, -sx * 0.35))
        m.box(t, 4, -1, -4, -1, 2, 4, 2); m.box(t, HONEY, -0.5, -6, -0.5, 1, 2, 1)
    # 周りを飛ぶ蜂
    for i, (x, y, z) in enumerate(((9, -14, -8), (-10, -10, -2), (7, -17, 1), (-7, -16, -9), (10, -7, 5))):
        b = m.part(ch, (x, y, z), (0, rad(60 * i), 0), name='bee%d' % i)
        m.box(b, CORE, -1, -1, -1.5, 2, 2, 1); m.box(b, CELL, -1, -1, -0.5, 2, 2, 1); m.box(b, CORE, -1, -1, 0.5, 2, 2, 1)
        m.box(b, WING, -2.5, -1.6, -0.5, 2, 0.3, 1.4); m.box(b, WING, 0.5, -1.6, -0.5, 2, 0.3, 1.4)
    return m, mats, hy, decals


# ---------------------------------------------------------------- 霜牙狼
def lake_wolf():
    """湖氷狼(氷湖の南の丘)。胴が毛でなく湖の氷の骨組みで、がらんどうの胸の中を青く光る魚が泳ぐ。湖に落ちて凍った狼が、魚を抱いたまま立った。"""
    m, mats, hy, decals, p = base_wolf((196, 208, 222), (232, 238, 246), (110, 128, 156), (120, 220, 255))
    ICE, ICE_D, GLOW, FISH, FISH_D = 6, 7, 8, 9, 10
    mats.update({ICE: ('crystal', (184, 228, 248)), ICE_D: ('crystal', (104, 164, 214)), GLOW: ('glow', (150, 236, 255)), FISH: ('glow', (70, 170, 255)), FISH_D: ('glow', (190, 240, 255))})
    ch, lo, ne = p['chest'], p['loin'], p['neck']
    keep = [c for c in ch.children if not (c.name.startswith('p') and c.cubes)]
    ch.children = keep
    lo.children = [c for c in lo.children if not (c.name.startswith('p') and c.cubes)]
    # 背骨・胸骨・肋(隙間から中が見える)
    m.box(ch, ICE_D, -2.5, -4, -8.5, 5, 1.6, 10); m.box(ch, ICE, -1.5, 4, -8, 3, 1, 8)
    for i in range(4):
        z = -8.2 + i * 2.9
        for sx in (-1, 1):
            m.box(ch, ICE if i % 2 else ICE_D, sx * 3.5 - 0.5, -3, z, 1, 6, 1)
            m.box(ch, ICE, sx * 2.6 - 0.9, -3.6, z, 1.8, 1, 1); m.box(ch, ICE, sx * 2.4 - 1.0, 3, z, 2, 1, 1)
    m.box(ch, ICE, -3, -2, -9, 6, 5, 1)                                       # 胸の前は厚い氷
    m.box(ch, GLOW, -2, -1, -9.2, 1, 3, 0.6); m.box(ch, GLOW, 0.5, 0, -9.2, 0.6, 2, 0.6)
    # 魚
    f = m.part(ch, (0, 0.8, -3.6), (0, rad(10), 0), name='fish')
    m.box(f, FISH, -1.5, -2, -3.4, 3, 4, 5); m.box(f, FISH_D, -1, -1.2, -4.6, 2, 2.6, 1.4); m.box(f, FISH, -1, -1, 1.6, 2, 2, 1.4); m.box(f, FISH_D, -1.7, -0.6, -1.6, 3.4, 0.8, 2)
    ft = m.part(f, (0, 0, 2.8), (0, rad(-22), 0), name='fish_tail')
    m.box(ft, FISH_D, -0.4, -2, 0, 0.8, 4, 1.4); m.box(ft, FISH_D, -0.4, -2.4, 1.4, 0.8, 1.6, 1); m.box(ft, FISH_D, -0.4, 0.8, 1.4, 0.8, 1.6, 1)
    # 腰は濁った氷の塊、背に割れた湖の氷の板が立つ
    m.box(lo, ICE_D, -2.5, -2.4, 1, 5, 5, 5); m.box(lo, FUR, -2.5, -2.2, 5, 5, 6, 4); m.box(lo, ICE, -3, -2.8, 2, 6, 2, 3)
    for bone, x, y, z, w, h, pit, rol in ((ch, -1.4, -3.4, -6, 5, 7, 24, -20), (ch, 1.6, -3.4, -3.6, 6, 8, 34, 16), (ch, -1.0, -3.4, -0.8, 5, 6, 42, -14), (lo, 1.0, -2.2, 3.4, 4, 5, 40, 18), (ne, 0, -1.8, -2.4, 4, 5, 26, 0)):
        s = m.part(bone, (x, y, z), (rad(-pit), 0, rad(rol)))
        m.box(s, ICE, -w / 2, -h + 1, -0.5, w, h - 1, 1); m.box(s, ICE_D, -w / 2 + 1, -h - 1, -0.5, w - 2, 2, 1); m.box(s, GLOW, -w / 2, -0.4, -0.6, w, 0.6, 1.2)
    for s in ('l', 'r'):
        m.box(p['paw_f' + s], ICE, -1.5, -1, -2.6, 3, 1.6, 3.6)
        own(p['scapula_f' + s]); m.box(p['scapula_f' + s], ICE_D, -0.5, -0.8, -0.8, 1, 5, 1.6)   # 肩甲骨も細い氷(中の魚が見える)
        own(p['arm_f' + s]); m.box(p['arm_f' + s], ICE, -1, -0.5, -1, 2, 5, 2)
    own(p['tail3']); m.box(p['tail3'], ICE_D, -1, -1, 0, 2, 2, 3); m.box(p['tail3'], ICE, -0.5, -0.5, 3, 1, 1, 4)
    decals = [d for d in decals if d[1] not in (ch, lo, p['tail3'])]
    return m, mats, hy, decals


def mine_wolf():
    """坑灯狼(坑の町の東の斜面)。肩と前脚が鉱石の塊で、割れ目に鉱脈が光る。尾は坑道の鎖で、先に火の入った坑灯がぶら下がる(灯で獲物を誘う)。"""
    m, mats, hy, decals, p = base_wolf((92, 96, 108), (150, 154, 164), (58, 60, 70), (255, 190, 80))
    ROCK, ROCK_D, ORE, IRON, FLAME, WOOD = 6, 7, 8, 9, 10, 11
    mats.update({ROCK: ('stone', (96, 98, 108)), ROCK_D: ('stone', (66, 68, 78)), ORE: ('glow', (255, 170, 60)), IRON: ('iron', (128, 122, 120)), FLAME: ('glow', (255, 226, 130)), WOOD: ('wood', (120, 88, 56))})
    ch, lo, he, jaw = p['chest'], p['loin'], p['head'], p['jaw']
    for sx, s in ((1, 'l'), (-1, 'r')):
        # 肩の岩塊(角ばった石を重ねる)と前脚の岩の籠手
        for (x, y, z, w, h, d, r, mt) in ((3.6, -3.2, -5.6, 4, 5, 6, 14, ROCK), (4.6, -4.8, -4.6, 3, 4, 4, 30, ROCK_D), (3.0, -5.4, -7.2, 3, 3, 3, 8, ROCK_D), (4.4, -0.6, -6.6, 3, 3, 4, -10, ROCK)):
            m.box(ch, mt, -w / 2, -h / 2, -d / 2, w, h, d, off=(sx * x, y, z), rot=(rad(8), 0, sx * rad(r)))
        for (x, y, z, w, h, d) in ((5.6, -3.4, -7.0, 0.8, 1, 3), (5.9, -2.2, -5.0, 0.8, 2, 1), (5.4, -5.6, -4.0, 1, 1, 2), (4.0, -7.0, -5.0, 1, 0.8, 2)):
            m.box(ch, ORE, -w / 2, -h / 2, -d / 2, w, h, d, off=(sx * x, y, z), rot=(rad(20), 0, sx * rad(14)))
        fa, pw = p['forearm_f' + s], p['paw_f' + s]
        m.box(fa, ROCK, -2, 0.4, -2, 4, 4.4, 4); m.box(fa, ORE, sx * 1.7 - 0.5, 1.2, -1.2, 1, 2.4, 1); m.box(fa, ROCK_D, -1.6, 3.6, -2.4, 3.2, 2, 2)
        m.box(pw, ROCK_D, -2, -1.4, -2.8, 4, 2, 4)
        for x in (-1.4, 0, 1.4): m.box(pw, IRON, x - 0.4, -0.6, -4.6, 0.8, 1.2, 2.2)      # つるはしの爪
        # 下あごの牙はつるはしの先
        t = m.part(jaw, (sx * 1.6, 0.4, -2.6), (rad(36), 0, sx * rad(-18)))
        m.box(t, IRON, -0.5, -3, -0.5, 1, 3, 1)
    for i, (z, h) in enumerate(((-3.2, 3), (-1.0, 4))):
        m.box(ch, ROCK_D, -1.5, -h, -1, 3, h, 2.2, off=(0, -2.6, z), rot=(rad(-24), 0, rad(-8 + 16 * i))); m.box(ch, ORE, -0.5, -h - 1, -0.5, 1, 1.4, 1, off=(0, -2.6, z), rot=(rad(-24), 0, rad(-8 + 16 * i)))
    # 腰に坑木の支え(折れた枠)と鉄の輪
    m.box(lo, IRON, -3, -2.9, 2.6, 6, 6, 1.2)
    for sx in (-1, 1): m.box(lo, WOOD, -0.8, -6, -0.8, 1.6, 7, 1.6, off=(sx * 2.4, -1.2, 3.4), rot=(rad(-30), 0, sx * rad(24)))
    # 尾: 鎖と坑灯
    for t in ('tail1', 'tail2', 'tail3'): own(p[t])
    p['tail1'].children = [p['tail2']]; p['tail2'].children = [p['tail3']]
    p['tail1'].rot = (rad(10), 0, 0) if hasattr(p['tail1'], 'rot') else None
    for t, n in (('tail1', 2), ('tail2', 2)):
        for i in range(n):
            m.box(p[t], IRON, -1 if i % 2 else -0.4, -0.4 if i % 2 else -1, i * 1.8, 2 if i % 2 else 0.8, 0.8 if i % 2 else 2, 2.2)
    L = p['tail3']
    m.box(L, IRON, -0.4, -1, 0, 0.8, 2, 1.6)
    m.box(L, IRON, -2, -2, 1.6, 4, 4, 1); m.box(L, FLAME, -1.4, -1.4, 2.6, 2.8, 2.8, 3); m.box(L, IRON, -2, -2, 5.6, 4, 4, 1)
    for a in (-1, 1):
        for b in (-1, 1): m.box(L, IRON, a * 1.6 - 0.3, b * 1.6 - 0.3, 2.4, 0.6, 0.6, 3.4)
    decals = [d for d in decals if d[1] is not p['tail3']]
    return m, mats, hy, decals


# ---------------------------------------------------------------- 盗賊
def base_bandit(wrap, sash, coat):
    m, mats, hy, decals = G.bandit_base()
    mats.update({7: ('cloth', wrap), 8: ('cloth', sash), 2: ('cloth', coat)})
    return m, mats, hy, decals, _parts(m)


def jar_bandit():
    """壺腕の盗賊(発掘地の外れ・涸れ川の底)。左腕が掘り出した大壺に呑まれて置き換わる。割れ目は金に光り、口から砂を吹く。顔の半分は素焼きの仮面。"""
    m, mats, hy, decals, p = base_bandit((150, 74, 48), (52, 92, 100), (178, 140, 98))
    CLAY, CLAY_D, PAINT, GOLD, SAND = 12, 13, 14, 15, 16
    mats.update({CLAY: ('hide', (190, 108, 66)), CLAY_D: ('hide', (142, 74, 46)), PAINT: ('flat', (52, 40, 42)), GOLD: ('glow', (255, 206, 90)), SAND: ('stone', (222, 190, 130))})
    fa, arm, he, to = p['forearm_l'], p['arm_l'], p['head'], p['torso']
    own(fa); own(arm); arm.children = [fa]
    m.box(arm, CLAY_D, -2, -1.2, -2, 4, 6, 4); m.box(arm, GOLD, -2.15, 1.2, -2.15, 4.3, 0.6, 4.3); m.box(arm, CLAY, -2.5, 3.6, -2.5, 5, 2, 5)
    # 大壺(口が下 = 手の先)。首 → 張った胴 → すぼまる → 口の縁
    for i, (w, h, mt) in enumerate(((6, 1, CLAY_D), (8, 2, CLAY), (10, 5, CLAY), (8, 2, CLAY), (6, 2, CLAY_D), (8, 1, CLAY))):
        y = -0.5 + sum(x[1] for x in ((6, 1), (8, 2), (10, 5), (8, 2), (6, 2), (8, 1))[:i])
        m.box(fa, mt, -w / 2, y, -w / 2, w, h, w)
        if i == 2:
            m.box(fa, PAINT, -w / 2 - 0.15, y + 0.6, -w / 2 - 0.15, w + 0.3, 0.8, w + 0.3); m.box(fa, PAINT, -w / 2 - 0.15, y + 3.6, -w / 2 - 0.15, w + 0.3, 0.8, w + 0.3)
            for k in range(3):                                                  # 稲妻の割れ目
                for f, (dx, dz) in enumerate(((1, 0), (0, -1))):
                    m.box(fa, GOLD, (w / 2 - 0.3 if dx else -2 + k * 1.4), y + 1.2 + k * 0.9, (-2 + k * 1.4 if dx else -w / 2 - 0.4), 0.7 if dx else 1.6, 1.0, 1.6 if dx else 0.7)
    m.box(fa, GOLD, -2, 12.2, -2, 4, 0.6, 4)
    for sx, z in ((1, 0), (-1, 0)): m.box(fa, CLAY_D, sx * 5.6 - 0.6, 2, -1, 1.2, 4, 2)   # 取っ手
    # 肩の破片
    for (x, y, z, r) in ((5.5, -13.6, 0, 20), (3.6, -14.2, 2.2, -14), (4.4, -14.0, -2.4, 34)):
        m.box(to, CLAY, -1.5, -2.6, -0.5, 3, 3, 1, off=(x, y + 2, z), rot=(rad(14), rad(r * 2), rad(r)))
    # 顔の左半分は素焼きの仮面(割れて片目が光る)
    m.box(he, CLAY, 0, -7.2, -4.4, 3.9, 7.4, 1); m.box(he, CLAY_D, 0, -5.4, -4.7, 3.9, 0.8, 0.6); m.box(he, GOLD, 1.1, -4.4, -4.6, 1.6, 1, 0.5); m.box(he, PAINT, 1.6, -3.0, -4.6, 0.6, 2.4, 0.4)
    m.box(p['cloth_b'], SAND, -2.5, 3, 0.4, 5, 4, 1.6)
    return m, mats, hy, decals


def hourglass_bandit():
    """砂時計の盗賊(遊牧の砂丘・隊商の轍)。腹が無く、胸と腰の間が大きな砂時計。砂が落ちきる前にひっくり返して時を戻す。"""
    m, mats, hy, decals, p = base_bandit((58, 60, 96), (190, 150, 60), (150, 124, 168))
    FRAME, FRAME_D, GLASS, SAND, FALL = 12, 13, 14, 15, 16
    mats.update({FRAME: ('gold', (214, 170, 72)), FRAME_D: ('bronze', (140, 96, 48)), GLASS: ('crystal', (196, 224, 226)), SAND: ('glow', (255, 200, 96)), FALL: ('glow', (255, 236, 170))})
    to, he = p['torso'], p['head']
    to.cubes = []
    to.children = [c for c in to.children if c.name in ('cloth_b', 'head', 'arm_l', 'arm_r')]
    m.box(to, 2, -4.3, -12.2, -2.5, 8.6, 3.2, 5)                               # 胸(肩だけ残る)
    m.box(to, 8, -4.6, -12.6, -2.7, 9.2, 1, 5.4)
    def _hg(mt, x, y, z, w, h, d): m.box(glass, mt, x, y + 4.6, z, w, h, d)
    glass = m.part(to, (0, -4.6, 0), name='hourglass')                         # 返す時に回る骨
    # 砂時計: 上の板・上の玉・くびれ・下の玉・下の板・4 本の柱
    _hg(FRAME, -5, -9.2, -4, 10, 1.2, 8); _hg(FRAME, -5, -0.4, -4, 10, 1.2, 8)
    for (y, w) in ((-8, 6), (-7, 5), (-6, 3.4)):
        _hg(GLASS, -w / 2, y, -w / 2, w, 1, w)
    for (y, w) in ((-3.4, 3.4), (-2.4, 5), (-1.4, 6)):
        _hg(SAND, -w / 2, y, -w / 2, w, 1, w)
    _hg(FALL, -0.6, -5.2, -0.6, 1.2, 2, 1.2)
    _hg(SAND, -2, -8.05, -3.15, 4, 0.8, 6.3); _hg(SAND, -1.5, -7.0, -2.65, 3, 0.8, 5.3)
    for a in (-1, 1):
        for b in (-1, 1):
            _hg(FRAME_D, a * 4.2 - 0.5, -8.2, b * 3.2 - 0.5, 1, 8, 1); _hg(FRAME, a * 4.2 - 0.8, -4.9, b * 3.2 - 0.8, 1.6, 1.2, 1.6)
    # 頭の布に金の輪、目が光る。砂が背の布からこぼれる
    m.box(he, FRAME, -4.1, -5.2, -4.1, 8.2, 0.9, 8.2); m.box(he, SAND, -0.7, -6.2, -4.4, 1.4, 1.4, 0.8)
    m.box(he, SAND, -2.4, -4.0, -4.0, 1.4, 0.7, 0.5); m.box(he, SAND, 1.0, -4.0, -4.0, 1.4, 0.7, 0.5)
    for (x, y, h) in ((-2.6, 8.6, 3), (0.2, 9.4, 4), (2.2, 8.8, 2)): m.box(p['cloth_b'], SAND, x, y, 0, 0.8, h, 0.6)
    for s in ('l', 'r'): m.box(p['forearm_' + s], FRAME, -1.6, 1.6, -1.6, 3.2, 1, 3.2)
    decals = [d for d in decals if d[1].name != 'shard' and d[1] is not to]
    return m, mats, hy, decals


# ---------------------------------------------------------------- 硬貨豺
def jackal_ears(m, p, mat):
    for s, sx in (('l', 1), ('r', -1)): m.box(p['ear_' + s], mat, 0 if sx > 0 else -2, -3.5, -0.8, 2, 4, 1.6)


def mesa_jackal():
    """台地豺(赤い卓状台地)。背が赤い地層の台地になって段々に積み上がる。硬い蓋の岩が張り出し、層の間に埋まった硬貨の列が光る。"""
    m, mats, hy, decals, p = base_wolf((176, 104, 70), (222, 178, 136), (112, 60, 44), (255, 210, 90))
    R1, R2, R3, CAP, COIN, GOLD = 6, 7, 8, 9, 10, 11
    mats.update({R1: ('stone', (178, 82, 54)), R2: ('stone', (214, 136, 88)), R3: ('stone', (140, 62, 48)), CAP: ('stone', (112, 74, 64)), COIN: ('glow', (255, 222, 120)), GOLD: ('gold', (226, 184, 72))})
    jackal_ears(m, p, FUR)
    ch, lo, ne = p['chest'], p['loin'], p['neck']

    def mesa(parent, x, y, z, layers, pitch=0.0, roll=0.0):
        b = m.part(parent, (x, y, z), (rad(pitch), 0, rad(roll)))
        yy = 0.0
        for (w, d, h, mt, coin) in layers:
            yy -= h
            m.box(b, mt, -w / 2, yy, -d / 2, w, h, d)
            if coin:
                for i in range(int(d // 2)):
                    for sx in (-1, 1): m.box(b, COIN if i % 2 == 0 else GOLD, sx * w / 2 - 0.4, yy + h / 2 - 0.5, -d / 2 + 0.6 + i * 2, 0.8, 1, 1.2)
    mesa(ch, 0, -2.4, -4.4, ((9, 10, 2, R3, False), (8, 9, 2, R1, True), (6, 7, 2, R2, False), (5, 6, 2, R1, True), (4, 4, 2, R2, False), (7, 7, 1, CAP, False)))
    mesa(lo, -0.6, -1.8, 3.2, ((7, 6, 2, R1, False), (5, 5, 2, R2, True), (3, 3, 2, R3, False), (5, 5, 1, CAP, False)), -6, -6)
    mesa(lo, 1.0, -1.8, 7.4, ((5, 4, 1, R3, False), (3, 3, 2, R1, False), (2, 2, 1, R2, False), (3, 3, 1, CAP, False)), -14, 8)
    mesa(ne, 0, -1.4, -2.4, ((5, 5, 1, R1, False), (3, 4, 2, R2, True), (4, 4, 1, CAP, False)), 14)
    for s, sx in (('l', 1), ('r', -1)):
        m.box(p['forearm_f' + s], R1, -1.6, 1.0, -1.6, 3.2, 2, 3.2); m.box(p['forearm_f' + s], R2, -1.8, 3.0, -1.8, 3.6, 2, 3.6)
        m.box(p['paw_f' + s], CAP, -2, -1.2, -2.8, 4, 1.8, 4)
        m.box(p['shin_h' + s], R1, -1.5, 2.0, -1.5, 3, 2, 3)
    m.box(p['tail3'], R1, -1.6, -1.6, 0, 3.2, 3.2, 2); m.box(p['tail3'], R2, -1.4, -1.4, 2, 2.8, 2.8, 1.4); m.box(p['tail3'], CAP, -2, -2, 3.4, 4, 4, 1)
    return m, mats, hy, decals


def bolt_jackal():
    """雷管豺(東の砂原)。落雷で溶けた砂のガラス(閃電岩)の枝が背と額から木の根のように生え、中を稲光が走る。毛には焼けた枝模様。"""
    import random
    rnd = random.Random(11)
    m, mats, hy, decals, p = base_wolf((214, 186, 134), (240, 226, 190), (92, 74, 62), (150, 220, 255))
    CRUST, GLASS, BOLT, BOLT2, BURN = 6, 7, 8, 9, 10
    mats.update({CRUST: ('stone', (188, 168, 132)), GLASS: ('crystal', (150, 156, 150)), BOLT: ('glow', (190, 236, 255)), BOLT2: ('glow', (120, 190, 255)), BURN: ('flat', (70, 54, 48))})
    jackal_ears(m, p, FUR)
    ch, lo, ne, he = p['chest'], p['loin'], p['neck'], p['head']

    def branch(parent, x, y, z, L, w, pitch, roll, depth):
        """枝: 太い管 → 折れて次の管。外は砂の殻、先はガラス、割れ目に稲光。"""
        b = m.part(parent, (x, y, z), (rad(pitch), 0, rad(roll)))
        m.box(b, CRUST if depth > 1 else GLASS, -w / 2, -L, -w / 2, w, L, w)
        m.box(b, BOLT if depth % 2 else BOLT2, -w / 2 - 0.12, -L * 0.8, -w * 0.18, w + 0.24, L * 0.6, w * 0.36)
        if depth <= 0:
            m.box(b, BOLT, -w * 0.22, -L - 1.4, -w * 0.22, w * 0.44, 1.4, w * 0.44)
            return
        branch(b, 0, -L + 0.2, 0, L * 0.8, max(0.7, w * 0.75), rnd.uniform(-34, -8), rnd.uniform(-34, 34), depth - 1)
        branch(b, 0, -L * 0.65, 0, L * 0.65, max(0.6, w * 0.6), rnd.uniform(0, 40), rnd.choice((-1, 1)) * rnd.uniform(38, 62), depth - 1)
    branch(ch, -1.4, -2.4, -6.0, 5, 2, -18, -26, 3)
    branch(ch, 1.6, -2.4, -4.4, 5.6, 2, -26, 24, 3)
    branch(ch, 0, -2.6, -1.4, 4.4, 1.8, -40, -6, 2)
    branch(lo, -0.8, -2.0, 3.6, 3.8, 1.6, -42, -20, 2)
    branch(lo, 0.9, -2.0, 6.6, 3.2, 1.4, -48, 18, 1)
    for sx in (-1, 1): branch(he, sx * 1.4, -2.2, -2.6, 3.4, 1.2, -16, sx * 34, 2)                # 額の枝角
    for t in ('tail2', 'tail3'): own(p[t])
    p['tail2'].children = [p['tail3']]
    m.box(p['tail2'], CRUST, -1.2, -1.2, 0, 2.4, 2.4, 4); m.box(p['tail2'], BOLT, -1.35, -0.3, 0.6, 2.7, 0.6, 2.8)
    branch(p['tail3'], 0, 0, 0, 3.6, 1.6, -86, 0, 2)
    # 焼けた枝模様(横腹と腿)
    for sx in (-1, 1):
        x = 3.0 if sx > 0 else -3.2
        for (y, z, h, d) in ((-2, -7, 0.6, 3), (-1.4, -4.4, 2, 0.6), (0.4, -4.4, 0.6, 3), (0.4, -1.6, 1.6, 0.6), (-2, -5.8, 1.6, 0.6)): decals.append((BURN, ch, x, y, z, 0.3, h, d))
    decals = [d for d in decals if d[1] not in (p['tail3'], p['tail2'])]
    return m, mats, hy, decals


# ---------------------------------------------------------------- 動き
from gen_mobs import P, S, keyed, mix, pose_at, phase, sample, sm, length

MOVES = {
    # 元の種類と同じ技は同じ時刻。新しい技の時刻は Java の mob/kinds の timing と同じにする
    'wind_wolf': {'bite': (8, 3, 6), 'lunge': (14, 6, 14), 'pass': (16, 10, 16)},
    'wheat_wolf': {'bite': (8, 3, 6), 'lunge': (14, 6, 14), 'howl': (10, 20, 4), 'hide': (12, 30, 16)},
    'scrap_boar': {'gore': (10, 4, 8), 'charge': (20, 24, 30), 'bristle': (6, 40, 4), 'scatter': (16, 6, 20)},
    'hive_boar': {'gore': (10, 4, 8), 'charge': (20, 24, 30), 'bristle': (6, 40, 4), 'swarm': (20, 6, 16)},
    'lake_wolf': {'bite': (8, 3, 6), 'lunge': (14, 6, 14), 'howl': (14, 20, 8), 'slide': (16, 12, 18)},
    'mine_wolf': {'bite': (8, 3, 6), 'lunge': (14, 6, 14), 'lamp': (20, 4, 20)},
    'jar_bandit': {'slash': (10, 4, 10), 'jar': (14, 4, 14), 'blast': (18, 14, 16)},
    'hourglass_bandit': {'slash': (10, 4, 10), 'sand': (12, 2, 12), 'rewind': (24, 6, 12)},
    'mesa_jackal': {'bite': (8, 3, 6), 'lunge': (14, 6, 14), 'pillars': (18, 16, 18)},
    'bolt_jackal': {'bite': (8, 3, 6), 'lunge': (14, 6, 14), 'discharge': (18, 4, 16), 'link': (14, 4, 8)},
}
G.MOVES.update(MOVES)


def at(anim, t):
    """標本化した動きの、時刻 t の姿(前後のキーの間を直線で補う)。"""
    p = G.Pose()
    for b, chs in anim['bones'].items():
        for ch, keys in chs.items():
            ks = sorted(keys, key=float)
            t0 = max((k for k in ks if float(k) <= t + 1e-9), key=float, default=ks[0])
            t1 = min((k for k in ks if float(k) >= t - 1e-9), key=float, default=ks[-1])
            a, b_ = float(t0), float(t1)
            f = 0.0 if b_ <= a else (t - a) / (b_ - a)
            v = [x + (y - x) * f for x, y in zip(keys[t0], keys[t1])]
            if ch == 'rotation': p.r(b, *v)
            elif ch == 'position': p.p(b, *v)
            else: p.s(b, tuple(v))
    return p


def blend(a, b, w):
    """姿 a から b へ(0〜1)。"""
    out = G.Pose()
    for bone in set(a) | set(b):
        ea, eb = a.get(bone, {}), b.get(bone, {})
        for ch in set(ea) | set(eb):
            d = (1, 1, 1) if ch == 'scale' else (0, 0, 0)
            v = [x + (y - x) * w for x, y in zip(ea.get(ch, d), eb.get(ch, d))]
            if ch == 'rotation': out.r(bone, *v)
            elif ch == 'position': out.p(bone, *v)
            else: out.s(bone, tuple(v))
    return out


def staged(mob, mv, rest, wind, act, rec=None):
    """溜め: rest → wind、発動: act(t)(t = 発動からの秒)へ素早く移る、硬直: 発動の終わりから rest へ。wind は姿、act は関数。"""
    w, a, r_ = (x / 20.0 for x in G.MOVES[mob][mv])

    def fn(t):
        ph, k = phase(t, mob, mv)
        if ph == 'wind': return blend(rest, wind, sm(k))
        if ph == 'act': return blend(wind, act(t - w), min(1.0, (t - w) / 0.1))
        return blend(act(a), rest, sm(k)) if rec is None else rec(k, act(a))
    return sample(length(mob, mv), fn, loop=False)


def every(anims, fn, skip=()):
    """動きの全部に、流れ続ける小さな動き fn(t) を足す(飛ぶ蜂・泳ぐ魚・揺れる坑灯)。繰り返す動きでは、長さの中で整数回になるように周期を合わせる。"""
    for name, an in anims.items():
        if name in skip: continue
        L = an['animation_length']
        n = max(2, int(round(L / 0.05)))
        for bone, chs in fn(0.0, L).items():
            for ch in chs:
                old = an['bones'].get(bone, {}).get(ch)
                keys = {}
                for i in range(n + 1):
                    t = L * i / n
                    v = fn(t, L)[bone][ch]
                    if old:
                        o = at({'bones': {bone: {ch: old}}}, t)[bone][ch]
                        v = [x + y for x, y in zip(v, o)]
                    keys['%.4g' % t] = [round(float(x), 3) for x in v]
                an['bones'].setdefault(bone, {})[ch] = keys
    return anims


def beat(L, want):
    """長さ L の中で整数回になる、want に近い周期。"""
    return L / max(1, round(L / want))


def wolf_moves(mob, build):
    a, gaits, checks, pts = G.wolf_anims(mob, build)
    return a, gaits, checks, pts, pose_at(a['idle'], 0.0)


def lying(a, twist=0.0):
    """伏せた姿(ダウンの動きの、脚を畳み切った所)から、頭だけ上げる。"""
    L = a['down']['animation_length']
    p = at(a['down'], L * 0.45)
    return mix(p, P(neck=(-30, 0, 0), head=(6, 0, 0)), 1.0)


def wind_wolf_anims():
    mob = 'wind_wolf'
    a, gaits, checks, pts, rest = wolf_moves(mob, wind_wolf)
    crouch = at(a['lunge'], 0.65)
    g = a['sprint']
    # 走りながら体を傾け、肩の刃を外へ向ける。止まる時は横滑り
    a['pass'] = staged(mob, 'pass', rest, crouch, lambda t: mix(at(g, t % g['animation_length']), P(chest=(0, 0, 12), loin=(0, 0, 6), neck=(-6, 0, 0)), 1.0))
    return a, gaits, checks, pts


def wheat_wolf_anims():
    mob = 'wheat_wolf'
    a, gaits, checks, pts, rest = wolf_moves(mob, wheat_wolf)
    low, up, land = lying(a), at(a['lunge'], 0.85), at(a['lunge'], 1.05)
    w, _, _ = (x / 20.0 for x in MOVES[mob]['hide'])
    # 伏せて(消えている間もこの姿)、最後に跳び出す
    a['hide'] = staged(mob, 'hide', rest, low, lambda t: low if t < 1.25 else blend(low, up, min(1.0, (t - 1.25) / 0.1)),
                       lambda k, last: blend(up, land, sm(min(1, k * 4))) if k < 0.3 else blend(land, rest, sm((k - 0.3) / 0.7)))
    return a, gaits, checks, pts


def lake_wolf_anims():
    mob = 'lake_wolf'
    a, gaits, checks, pts, rest = wolf_moves(mob, lake_wolf)
    crouch, low = at(a['lunge'], 0.65), lying(a)
    a['slide'] = staged(mob, 'slide', rest, crouch, lambda t: mix(low, P(body=(0, 10 * S(t, 0.6), 4 * S(t, 0.6)), neck=(8, 0, 0)), 1.0))
    # 胸の中の魚: 向きを変えながら漂い、尾びれを振る
    return every(a, lambda t, L: P(fish_p=(0, 0.5 * S(t, beat(L, 2.4)), 0.8 * S(t, beat(L, 3.0))), fish=(0, 16 * S(t, beat(L, 3.0)), 0), fish_tail=(0, 26 * S(t, beat(L, 0.5)), 0))), gaits, checks, pts


def mine_wolf_anims():
    mob = 'mine_wolf'
    a, gaits, checks, pts, rest = wolf_moves(mob, mine_wolf)
    # 尾を頭の上まで振り上げ、後ろの地面へ叩きつける
    a['lamp'] = keyed(mob, 'lamp', rest, P(tail1=(70, 0, 0), tail2=(35, 0, 0), tail3=(20, 0, 0), chest=(4, 0, 0), neck=(14, 0, 0), jaw=(12, 0, 0)),
                      P(tail1=(-52, 0, 0), tail2=(-16, 0, 0), tail3=(0, 0, 0), chest=(-6, 0, 0), neck=(-18, 0, 0), jaw=(30, 0, 0)), hit=0.5,
                      shake=lambda t: P(tail3=(0, 0, 8 * S(t, 0.18))))
    return every(a, lambda t, L: P(tail3=(0, 0, 9 * S(t, beat(L, 1.2)))), skip=('lamp',)), gaits, checks, pts


def scrap_boar_anims():
    mob = 'scrap_boar'
    a, gaits, checks, pts = G.boar_anims(mob, scrap_boar)
    rest = pose_at(a['idle'], 0.0)
    a['scatter'] = keyed(mob, 'scatter', rest, P(chest=(0, -10, -10), loin=(0, 14, 8), neck=(10, -16, 0), body_p=(0, -0.4, 0)),
                         P(chest=(0, 10, 12), loin=(0, -14, -10), neck=(-8, 20, 0), jaw=(16, 0, 0)), hit=0.3,
                         shake=lambda t: P(chest=(0, 0, (7 if 0.8 <= t < 1.1 else 2.0 if t < 0.8 else 0) * S(t, 0.1))))
    return a, gaits, checks, pts


def hive_boar_anims():
    mob = 'hive_boar'
    a, gaits, checks, pts = G.boar_anims(mob, hive_boar)
    rest = pose_at(a['idle'], 0.0)
    a['swarm'] = keyed(mob, 'swarm', rest, P(chest=(3, 0, 0), neck=(14, 0, 0), hive_s=(1.06, 0.94, 1.06)), P(chest=(-4, 0, 0), neck=(-18, 0, 0), jaw=(18, 0, 0), hive_s=(0.94, 1.14, 0.94)), hit=0.3,
                       shake=lambda t: P(hive=(0, 0, (6 if t < 1.0 else 0) * S(t, 0.14))))

    def bees(t, L):
        p = G.Pose()
        for i in range(5):
            T, ph = beat(L, 2.6 + 0.3 * i), i * 0.37
            p.p('bee%d' % i, x=2.6 * S(t, T, ph=ph), y=1.6 * S(t, beat(L, 1.3), ph=ph), z=2.6 * S(t, T, ph=ph + 0.25))
            p.r('bee%d' % i, y=26 * S(t, T, ph=ph + 0.1))
        return p
    return every(a, bees), gaits, checks, pts


def jar_bandit_anims():
    mob = 'jar_bandit'
    a, gaits, checks, pts, rest = G.bandit_anims_base(mob, jar_bandit)
    a['slash'] = keyed(mob, 'slash', rest, P(torso=(-6, -25, 0), arm_r=(-150, 0, -10), forearm_r=(-20, 0, 0)),
                       P(torso=(16, 30, 0), arm_r=(-15, 0, 25), forearm_r=(-10, 0, 0), sword=(40, 0, 0), body_p=(0, -0.3, -1.0)), hit=0.3)
    a['jar'] = keyed(mob, 'jar', rest, P(torso=(-8, 42, 0), arm_l=(30, 0, -34), forearm_l=(-10, 0, 0), arm_r=(10, 0, 10)),
                     P(torso=(18, -46, 0), arm_l=(-86, 0, 18), forearm_l=(0, 0, 0), body_p=(0, -0.6, -1.6)), hit=0.4)
    a['blast'] = keyed(mob, 'blast', rest, P(torso=(-10, 12, 0), arm_l=(-70, 0, 6), forearm_l=(4, 0, 0), arm_r=(-20, 0, -14), head=(6, 0, 0)),
                       P(torso=(8, 4, 0), arm_l=(-84, 0, 8), forearm_l=(8, 0, 0), arm_r=(-20, 0, -14), head=(4, 0, 0), body_p=(0, -0.4, 0.6)), hit=0.15,
                       shake=lambda t: P(forearm_l=((3 if 0.9 <= t < 1.6 else 0) * S(t, 0.1), 0, 0)))
    return a, gaits, checks, pts


def hourglass_bandit_anims():
    mob = 'hourglass_bandit'
    a, gaits, checks, pts, rest = G.bandit_anims_base(mob, hourglass_bandit)
    a['slash'] = keyed(mob, 'slash', rest, P(torso=(-6, -25, 0), arm_r=(-150, 0, -10), forearm_r=(-20, 0, 0)),
                       P(torso=(16, 30, 0), arm_r=(-15, 0, 25), forearm_r=(-10, 0, 0), sword=(40, 0, 0), body_p=(0, -0.3, -1.0)), hit=0.3)
    a['sand'] = keyed(mob, 'sand', rest, P(torso=(25, 10, 0), arm_l=(-10, 0, -10), forearm_l=(-20, 0, 0), body_p=(0, -1.2, 0)),
                      P(torso=(-5, -20, 0), arm_l=(-110, 0, 20), forearm_l=(-5, 0, 0)), hit=0.2)
    # 両手を高く上げて溜め、砂時計がくるりと返る(半回転を 2 回 = 元の向きで終わる)
    turn = G.kp
    a['rewind'] = keyed(mob, 'rewind', rest, P(arm_l=(-150, 0, -24), arm_r=(-140, 0, 24), forearm_l=(-12, 0, 0), torso=(-6, 0, 0), head=(-12, 0, 0), body_p=(0, 0.3, 0)),
                        P(arm_l=(-60, 0, -70), arm_r=(-60, 0, 70), torso=(6, 0, 0), head=(6, 0, 0)), hit=0.4,
                        shake=lambda t: P(hourglass=(0, 0, turn(t, [(0, 0.0), (0.7, 0.0), (1.2, 180.0), (1.5, 360.0), (2.1, 360.0)]))))
    return a, gaits, checks, pts


def mesa_jackal_anims():
    mob = 'mesa_jackal'
    a, gaits, checks, pts, rest = wolf_moves(mob, mesa_jackal)
    # 前半身を高く起こし、両の前足を叩き下ろす
    a['pillars'] = keyed(mob, 'pillars', rest, P(body=(-20, 0, 0), body_p=(0, 2.4, 1.2), arm_fl=(-34, 0, 0), arm_fr=(-34, 0, 0), forearm_fl=(24, 0, 0), forearm_fr=(24, 0, 0), thigh_hl=(16, 0, 0), thigh_hr=(16, 0, 0), neck=(10, 0, 0)),
                         P(body=(5, 0, 0), body_p=(0, -0.8, -0.6), neck=(16, 0, 0), jaw=(20, 0, 0), arm_fl=(-8, 0, 0), arm_fr=(-8, 0, 0)), hit=0.15)
    return a, gaits, checks, pts


def bolt_jackal_anims():
    mob = 'bolt_jackal'
    a, gaits, checks, pts, rest = wolf_moves(mob, bolt_jackal)
    crouch = P(chest=(3, 0, 0), neck=(26, 0, 0), ear_l=(-30, 0, 0), ear_r=(-30, 0, 0), body_p=(0, -0.4, 0))
    a['discharge'] = keyed(mob, 'discharge', rest, crouch, P(neck=(-26, 0, 0), jaw=(34, 0, 0), chest=(-4, 0, 0), tail1=(40, 0, 0)), hit=0.3,
                           shake=lambda t: P(chest=(0, 0, 2.5 * S(t, 0.1)), loin=(0, 0, -2.5 * S(t, 0.1))))
    a['link'] = keyed(mob, 'link', rest, P(neck=(10, 0, 0)), P(neck=(-34, 0, 0), head=(-20, 0, 0), jaw=(26, 0, 0), tail1=(36, 0, 0)), hit=0.4,
                      shake=lambda t: P(tail3=(0, 0, 10 * S(t, 0.12))))
    return a, gaits, checks, pts


def _big(f, scale):
    return lambda: scale(f(), G.CALM_GROW)


VARIANTS = {'wind_wolf': wind_wolf, 'wheat_wolf': wheat_wolf, 'scrap_boar': scrap_boar, 'hive_boar': hive_boar, 'lake_wolf': lake_wolf, 'mine_wolf': mine_wolf,
            'jar_bandit': jar_bandit, 'hourglass_bandit': hourglass_bandit, 'mesa_jackal': mesa_jackal, 'bolt_jackal': bolt_jackal}


ANIMS = {'wind_wolf': (wind_wolf_anims, 'pass'), 'wheat_wolf': (wheat_wolf_anims, 'hide'), 'scrap_boar': (scrap_boar_anims, 'scatter'), 'hive_boar': (hive_boar_anims, 'swarm'),
         'lake_wolf': (lake_wolf_anims, 'slide'), 'mine_wolf': (mine_wolf_anims, 'lamp'), 'jar_bandit': (jar_bandit_anims, 'jar'), 'hourglass_bandit': (hourglass_bandit_anims, 'rewind'),
         'mesa_jackal': (mesa_jackal_anims, 'pillars'), 'bolt_jackal': (bolt_jackal_anims, 'discharge')}
for _n, (_a, _show) in ANIMS.items():
    G.MOBS[_n] = (VARIANTS[_n], _a, _show)
    G.BOUNDS[_n] = (3, 3)
for _n in ('mesa_jackal', 'bolt_jackal'):   # カルムの雑魚は 2 倍(gen_mobs の CALM_BIG と同じ)
    G.MOBS[_n] = (_big(VARIANTS[_n], G.scale_model), _big(ANIMS[_n][0], G.scale_anims), ANIMS[_n][1])
    G.BOUNDS[_n] = (6, 6)
    G.BOSS_SCALE[_n] = G.CALM_GROW
    G.CALM_BIG = tuple(G.CALM_BIG) + (_n,)


def preview(names):
    import tempfile
    from PIL import Image
    from geoshot import shot
    import vanilla_geo
    for n in names:
        build = VARIANTS[n] if n in VARIANTS else G.MOBS[n][0]
        m, mats, hy, decals = build()
        with tempfile.TemporaryDirectory() as d:
            geo, tex, glow = (os.path.join(d, n + s) for s in ('.geo.json', '.png', '_glowmask.png'))
            info = vanilla_geo.export(m, n, mats, geo, tex, glow, decals=decals, seed=sum(map(ord, n)), hurt_y=hy, bounds=(2, 2))
            sheet = Image.new('RGB', (1280, 640))
            for i, (yaw, pitch) in enumerate(((225, 14), (270, 8))):
                q = os.path.join(d, 's.png')
                shot(geo, tex, q, yaw, pitch, 640, glow_path=glow, bg=(74, 78, 84))
                sheet.paste(Image.open(q).convert('RGB'), (640 * i, 0))
            sheet.save(os.path.join(G.PREVIEW, 'variant_%s.png' % n))
        print(n, info['bones'], info['size'], info['faces'])


if __name__ == '__main__':
    args = sys.argv[1:]
    if args[:1] == ['--look']: preview(args[1:] or list(VARIANTS))
    else:
        for _k in [k for k in G.MOVES if k not in VARIANTS]: del G.MOVES[_k]   # G.main は MOVES の全部を mob_moves へ書くので、変種だけ残す
        G.main(args or list(VARIANTS))
