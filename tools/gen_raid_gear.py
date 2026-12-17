"""レイドの固有武器の立体の見た目と名前(依頼者の指示 2026-11-20: レイドの報酬は固有武器。専用の見た目・武器の種類ごとに固有名)。

tools/gen_gear3d.py から呼ばれる(単独では流さない)。見た目の名前は raid_<ボス>(並びの最後に足すので、他の見た目の番号は変わらない)。
剣・槍・短剣・杖は箱を組んだ専用の形(杖も Iron's Spells の杖を使わず、ここで作る)。弓は gen_bow の形に、この見た目の色を載せる。
形はボスの体から取る(写しではなく部位の考え方だけ):
  火口の竜      黒い鱗の鋼・熔岩の芯(光る)・赤い翼膜の鍔・牙と爪。
  星降りの大角羊 夜色の鋼・星の水晶(光る)・巻いた角の鍔・羊毛。杖は羊飼いの杖(牧杖)。
  仮面の大梟    梟の翼(縞のある風切羽と淡い雨覆)の鍔・黒い鉤爪・琥珀の玉(光る)。顔・仮面・目は付けない(依頼者の指示 2026-11-21)。
  願いの大器の巨像 階段井戸の段々の鍔・砂色の鋼に金の縁と光る芯・硬貨の柄頭。杖は段々の台に載る淡い大甕(光る口)。作り直し(2026-11-21)。
  氷晶の飛竜    白い鱗・氷晶の板の翼・氷の結晶(光る)・封印の鍵の形。短剣は氷柱。
  恨みの鯨      鯨の骨・暗い皮の尾びれ・錆びた銛と縄・澱の色に光る傷。槍は銛そのもの。
名前(私の案): NAMES。ja_jp.json へは gen_gear3d.write_names が書く(gear.mmmo.raid_name.<ボス>.<種類>)。
確認の絵: tools/preview/raid_gear.png(python3 tools/gen_gear3d.py raid_crater_dragon raid_star_ram --preview-only でも出る)
"""
import json
import math
import os

from PIL import Image, ImageDraw

import gear3d as G

HERE = os.path.dirname(os.path.abspath(__file__))
PREVIEW = os.path.join(HERE, 'preview')

G.MATS.update({
    'obsidian': ((62, 54, 72), 'metal'),
    'basalt': ((44, 42, 50), 'metal'),
    'ember_gold': ((200, 122, 54), 'metal'),
    'membrane_red': ((150, 42, 38), 'cloth'),
    'char_wood': ((62, 50, 46), 'wood'),
    'dragon_horn': ((208, 198, 180), 'bone'),
    'night_steel': ((72, 88, 156), 'metal'),
    'night_dark': ((44, 52, 96), 'metal'),
    'horn_gold': ((224, 192, 122), 'bone'),
    'gem_star': ((200, 232, 255), 'gem'),
    'wool': ((238, 234, 224), 'fur'),
    'mask_wood': ((184, 146, 98), 'wood'),
    'owl_feather': ((128, 100, 72), 'cloth'),
    'owl_dark': ((72, 58, 50), 'cloth'),
    'paint_green': ((96, 152, 86), 'cloth'),
    'paint_red': ((178, 60, 50), 'cloth'),
    'sandstone': ((218, 194, 142), 'bone'),
    'sandstone_dark': ((172, 146, 100), 'bone'),
    'clay': ((180, 106, 72), 'bone'),
    'wyvern_white': ((228, 234, 242), 'metal'),
    'whale_bone': ((228, 218, 198), 'bone'),
    'whale_hide': ((58, 68, 84), 'leather'),
    'owl_cream': ((208, 186, 148), 'cloth'),
    'talon': ((66, 58, 56), 'bone'),
    'jar_pale': ((228, 208, 164), 'bone'),
})

# ボス → 地域(色の土台と弓の背)・素材・弓の形
RAID = {
    'crater_dragon': dict(region='nocte', bow='recurve',
                          mats=dict(metal='obsidian', metal2='basalt', trim='ember_gold', leather='leather_black', leather2='leather_red',
                                    cloth='membrane_red', wood='char_wood', gem='gem_fire')),
    'star_ram': dict(region='riefe', bow='long',
                     mats=dict(metal='night_steel', metal2='night_dark', trim='horn_gold', leather='leather_white', leather2='leather_dark',
                               cloth='cloth_blue', wood='wood_pale', gem='gem_star')),
    'mask_owl': dict(region='elda', bow='long',
                     mats=dict(metal='steel_dark', metal2='iron_black', trim='bronze', leather='leather_dark', leather2='leather_green',
                               cloth='owl_feather', wood='bark', gem='gem_gold')),
    'vessel_colossus': dict(region='calm', bow='composite',
                            mats=dict(metal='sun_steel', metal2='bronze', trim='gold', leather='leather_sand', leather2='leather_red',
                                      cloth='cloth_crimson', wood='wood_pale', gem='gem_gold')),
    'frost_wyvern': dict(region='glacie', bow='recurve',
                         mats=dict(metal='ice_steel', metal2='steel', trim='silver', leather='leather_white', leather2='leather_dark',
                                   cloth='cloth_sky', wood='wood_pale', gem='gem_cyan')),
    'grudge_whale': dict(region='nocte', bow='recurve',
                         mats=dict(metal='swamp_iron', metal2='rust', trim='whale_bone', leather='whale_hide', leather2='leather_black',
                                   cloth='cloth_purple', wood='plank', gem='gem_purple')),
}

# 固有名(ボス → 武器の種類 → 名前。私の案)
NAMES = {
    'crater_dragon': dict(sword='熔牙剣カルデラ', spear='噴煙槍ヴォルケ', dagger='残り火の竜爪', bow='翼膜弓イグニア', staff='火口の竜杖マグナ'),
    'star_ram': dict(sword='星角剣ステラ', spear='流星槍メテオラ', dagger='星屑の小角', bow='星弦弓アステル', staff='星降りの牧杖'),
    'mask_owl': dict(sword='夜羽剣ウルラ', spear='見張りの槍アルゴ', dagger='梟の爪', bow='無音弓ストリクス', staff='夜警の杖ノクチュア'),
    'vessel_colossus': dict(sword='願器剣ヴォータ', spear='祈願の槍オラティオ', dagger='金継ぎの短剣', bow='砂像弓コロス', staff='大甕の杖アンフォラ'),
    'frost_wyvern': dict(sword='氷晶剣グラキエス', spear='封鍵槍クラヴィス', dagger='氷柱の牙', bow='霜翼弓ニクス', staff='零度の杖ゼロ'),
    'grudge_whale': dict(sword='鯨骨剣レヴィア', spear='恨みの大銛', dagger='鯨歯の短剣', bow='鯨髭弓バリーン', staff='鯨歌の杖カント'),
}

KINDS = ('sword', 'spear', 'dagger', 'staff')


def look_id(boss):
    return 'raid_' + boss


def looks(GG):
    """gen_gear3d.looks の最後に足す見た目。"""
    GG.GLOW_MATS.add('gem_star')
    out = []
    for boss, spec in RAID.items():
        ident = look_id(boss)
        GG.FIXED_WEAPONS[ident] = dict(GG.FIXED_WEAPONS['base'])
        L = GG.Look(ident, spec['region'], 'plain', 'raid', fams=dict(sword='long', spear='winged', dagger='double', bow=spec['bow'],
                                                                      helm='great', chest='plate', legs='plate', boots='sabaton'))
        for k, v in spec['mats'].items():
            setattr(L, k, v)
        L.blade = L.metal
        L.boss = boss
        L.staff = 'mmmo:item/gear/%s_staff' % ident
        out.append(L)
    return out


# ------------------------------------------------------------------ 部品
def chain(g, pts, thick, mat, depth=0.8, glow=False, pattern=None, z=0.0):
    """刃の面(x–y)の中の折れ線を、回した箱で繋ぐ。thick・depth は数か、節ごとの列。"""
    for i in range(len(pts) - 1):
        (x0, y0), (x1, y1) = pts[i], pts[i + 1]
        ln = math.hypot(x1 - x0, y1 - y0)
        a = math.degrees(math.atan2(y1 - y0, x1 - x0))
        t = thick[i] if isinstance(thick, (list, tuple)) else thick
        d = depth[i] if isinstance(depth, (list, tuple)) else depth
        g.box('item', (x0 - t * 0.25, y0 - t / 2, z - d / 2), (ln + t * 0.5, t, d), mat, rot=(0, 0, a), pivot=(x0, y0, z),
              glow=glow, pattern=pattern)


def spiral(cx, cy, r0, r1, a0, a1, n):
    """渦の点の列(角度は度。a0 から a1 へ、半径は r0 から r1 へ)。"""
    pts = []
    for i in range(n + 1):
        t = i / n
        a = math.radians(a0 + (a1 - a0) * t)
        r = r0 + (r1 - r0) * t
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts


def lerp_list(a, b, n):
    return [a + (b - a) * i / max(1, n - 1) for i in range(n)]


def rings(f, x, y, w, h):
    """角の節(横の輪)。"""
    if f in ('north', 'south', 'up', 'down') and x % 2 == 1:
        return -2
    return None


def scales_dark(f, x, y, w, h):
    """鱗(互い違いの暗い点)。"""
    if (x + (y // 2)) % 2 == 0 and y % 2 == 0:
        return -2
    return None


def ember_eyes(f, x, y, w, h):
    if f in ('north', 'south') and y == h - 1 and x in (0, w - 1):
        return (255, 170, 60)
    return None


def cracks(f, x, y, w, h):
    """熔岩のひび(斜めに走る橙の筋)。"""
    if f in ('north', 'south', 'east', 'west') and (x * 3 + y) % 7 == 0:
        return (250, 140, 50)
    return None


def star_dots(f, x, y, w, h):
    """星屑(まばらな白い点)。"""
    if f in ('north', 'south', 'east', 'west') and (x * 5 + y * 3) % 11 == 0:
        return (226, 240, 255)
    return None


def membrane_shade(f, x, y, w, h):
    """翼膜の塗り: 外の縁へ向かって暗くなる(薄い皮が張って影になる)。"""
    if f in ('north', 'south') and w >= 3:
        if x >= w - 1:
            return -2
        if x >= w * 0.55:
            return -1
    return None


def wing(g, root, side, s, bone_mat, memb_mat):
    """竜の翼(鍔): 蝙蝠の翼の作り。腕が付け根から斜め上の手首へ伸び、手首から 3 本の指が外と下へ開く。
    膜は 1 枚(手首から 5 度きざみの薄い板を重ねて隙間なく張る): 指先と指先の間は内へたるみ、最後の指から体(付け根の下)へ戻る。
    side = +1 右、-1 左。角度は右の翼で、外向きの水平から(上が正)。"""
    rx, ry = root
    wx, wy = rx + side * 3.0 * s, ry + 2.6 * s

    def at(a, ln):
        return (wx + side * math.cos(math.radians(a)) * ln, wy + math.sin(math.radians(a)) * ln)

    fingers = [(16, 6.4), (-16, 6.0), (-48, 5.0)]
    bx, by = rx + side * 0.2 * s, ry - 1.8 * s                    # 膜が体へ戻る所
    edges = fingers + [(math.degrees(math.atan2(by - wy, (bx - wx) * side)), math.hypot(bx - wx, by - wy) / s)]
    # 膜(骨より先に置く。骨は厚いので膜の両面から出る)
    for i in range(len(edges) - 1):
        (a0, l0), (a1, l1) = edges[i], edges[i + 1]
        n = max(4, int(round(abs(a1 - a0) / 5.0)))
        sag = 0.26 if i < len(edges) - 2 else 0.1
        for k in range(n):
            t = (k + 0.5) / n
            a = a0 + (a1 - a0) * t
            ln = (l0 + (l1 - l0) * t) * (1 - sag * math.sin(math.pi * t)) * s
            h = 2 * ln * math.tan(math.radians(abs(a1 - a0) / n / 2)) + 0.2
            g.box('item', (wx, wy - h / 2, -0.1), (ln, h, 0.2), memb_mat, rot=(0, 0, a if side > 0 else 180 - a), pivot=(wx, wy, 0),
                  pattern=membrane_shade)
    # 骨: 腕、指(少し反る・先へ細くなる)、手首の親指の爪
    chain(g, [root, (wx, wy)], 0.8 * s, bone_mat, depth=0.9 * s)
    for a, ln in fingers:
        chain(g, [(wx, wy), at(a + 5, ln * 0.55 * s), at(a, ln * s)], [0.5 * s, 0.34 * s], bone_mat, depth=[0.6 * s, 0.45 * s])
    chain(g, [(wx, wy), (wx + side * 0.5 * s, wy + 1.5 * s)], 0.42 * s, 'dragon_horn', depth=0.42 * s)


def horn(g, base, side, s, mat='horn_gold', turns=1.15):
    """巻いた角(鍔): 付け根から外へ出て、下へ巻き込む。side = +1 右、-1 左。"""
    bx, by = base
    c = (bx + side * 2.4 * s, by - 0.2 * s)
    a0, a1 = (165, 165 - 360 * turns) if side > 0 else (15, 15 + 360 * turns)
    n = 12
    pts = spiral(c[0], c[1], 2.5 * s, 0.7 * s, a0, a1, n)
    chain(g, [base, pts[0]], 1.6 * s, mat, depth=1.5 * s, pattern=rings)
    chain(g, pts, lerp_list(1.6 * s, 0.6 * s, n), mat, depth=lerp_list(1.5 * s, 0.6 * s, n), pattern=rings)


def star(g, x, y, size, z=0.0, depth=1.5):
    """四つの光の星(十字と斜めの小さな十字)。"""
    t = size * 0.16
    g.box('item', (x - size / 2, y - t / 2, z - depth / 2), (size, t, depth), 'gem_star', glow=True)
    g.box('item', (x - t / 2, y - size / 2, z - depth / 2), (t, size, depth), 'gem_star', glow=True)
    s2 = size * 0.5
    for a in (45, -45):
        g.box('item', (x - s2 / 2, y - t / 2, z - depth / 2), (s2, t, depth), 'gem_star', rot=(0, 0, a), pivot=(x, y, z), glow=True)


def gem(g, x, y, size, mat, z=0.0):
    """浮いた宝石(45 度に回した箱を 2 つ重ねる)。"""
    g.box('item', (x - size / 2, y - size / 2, z - size / 2), (size, size, size), mat, rot=(0, 45, 0), pivot=(x, y, z), glow=True)
    g.box('item', (x - size * 0.4, y - size * 0.4, z - size * 0.4), (size * 0.8, size * 0.8, size * 0.8), mat, rot=(0, 0, 45), pivot=(x, y, z), glow=True)


def lava_veins(g, y0, y1, r):
    """柄を這う熔岩の筋(光る細い箱を互い違いに)。"""
    y, k = y0, 0
    while y < y1 - 1.5:
        h = 2.2 if k % 2 == 0 else 1.4
        x = (-r - 0.06) if k % 2 == 0 else (r - 0.24)
        z = (-r - 0.06) if k % 3 == 0 else (r - 0.24)
        g.box('item', (x, y, z), (0.3, h, 0.3), 'gem_fire', glow=True)
        y += h + 1.3
        k += 1


# ------------------------------------------------------------------ 火口の竜
def dragon_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    # 柄頭: 爪が掴む火の玉
    gem(g, 0, 1.3, 2.0, 'gem_fire')
    for sx, sz in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        g.box('item', (sx * 1.15 - 0.3, 0.4, sz * 1.15 - 0.3), (0.6, 2.0, 0.6), 'dragon_horn')
    g.box('item', (-1.1, 2.5, -1.1), (2.2, 0.8, 2.2), L.trim)
    y = 3.3
    g.box('item', (-0.75, y, -0.75), (1.5, 6, 1.5), L.leather, pattern=G.wrap)
    g.box('item', (-0.9, y + 2.6, -0.9), (1.8, 0.6, 1.8), L.trim)
    y += 6
    # 鍔: 竜の頭(鱗・光る目・角)と、左右に広げた翼
    g.box('item', (-1.7, y, -1.3), (3.4, 2.2, 2.6), L.metal, pattern=scales_dark)
    g.box('item', (-1.3, y + 1.2, -1.45), (2.6, 0.5, 2.9), L.metal2, pattern=ember_eyes)
    for s in (-1, 1):
        wing(g, (s * 1.6, y + 1.0), s, 0.62, L.metal2, L.cloth)      # 剣の翼は小さめ(依頼者の指示 2026-11-21)
        chain(g, [(s * 1.0, y + 2.0), (s * 2.1, y + 4.6)], 0.7, 'dragon_horn', depth=0.7)          # 角
    y += 2.2
    # 刃: 波打つ黒い鋼に熔岩の芯
    segs = ((3.4, 3), (4.4, 3, 0.35), (3.8, 3, -0.3), (4.4, 3, 0.3), (3.6, 3, -0.2), (2.8, 2.5, 0.1), (2.0, 2), (1.0, 1.5))
    tip = GG.blade(g, L, y, segs, mat=L.metal, core='gem_fire', glow_core=True)
    # 熔岩のひび(芯から刃へ斜めに)
    for k, (yy, s) in enumerate(((y + 2.5, 1), (y + 6, -1), (y + 9.5, 1), (y + 13, -1), (y + 16, 1))):
        chain(g, [(s * 0.4, yy), (s * 1.5, yy + 1.1)], 0.3, 'gem_fire', depth=0.72, glow=True)
    # 付け根の牙
    for s in (-1, 1):
        chain(g, [(s * 1.5, y - 0.2), (s * 2.4, y + 2.0), (s * 2.2, y + 3.4)], [0.8, 0.5], 'dragon_horn', depth=[0.8, 0.5])
    return g


def dragon_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    g.box('item', (-0.5, 0, -0.5), (1, 1.4, 1), 'dragon_horn')
    g.box('item', (-0.95, 1.4, -0.95), (1.9, 1.1, 1.9), L.trim)
    length = 34
    g.box('item', (-0.75, 2.5, -0.75), (1.5, length, 1.5), L.wood, pattern=G.bands)
    g.box('item', (-0.85, 2.5 + length * 0.34, -0.85), (1.7, 5, 1.7), L.leather2, pattern=G.wrap)
    for f in (0.18, 0.62, 0.86):
        g.box('item', (-0.9, 2.5 + length * f, -0.9), (1.8, 0.8, 1.8), L.trim)
    lava_veins(g, 2.5 + length * 0.52, 2.5 + length * 0.84, 0.75)
    y = 2.5 + length
    # 口金: 鱗の筒と、小さな翼
    g.box('item', (-1.05, y, -1.05), (2.1, 3, 2.1), L.metal, pattern=scales_dark)
    for s in (-1, 1):
        wing(g, (s * 1.0, y + 0.8), s, 0.62, L.metal2, L.cloth)
    y += 3
    # 穂先: 幅広の黒い穂に熔岩の芯、付け根に 2 本の牙
    segs = ((2.2, 1), (3.6, 2), (4.6, 3), (3.8, 3), (2.8, 3), (1.8, 2), (1.0, 1.5))
    GG.blade(g, L, y, segs, mat=L.metal, core='gem_fire', glow_core=True)
    for s in (-1, 1):
        chain(g, [(s * 1.2, y), (s * 3.0, y + 1.6), (s * 3.3, y + 4.2)], [0.8, 0.55], 'dragon_horn', depth=[0.8, 0.55])
    for yy, s in ((y + 3, 1), (y + 6.5, -1), (y + 9.5, 1)):
        chain(g, [(s * 0.4, yy), (s * 1.4, yy + 1.0)], 0.3, 'gem_fire', depth=0.72, glow=True)
    return g


def dragon_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    gem(g, 0, 0.9, 1.4, 'gem_fire')
    g.box('item', (-0.85, 1.6, -0.85), (1.7, 0.6, 1.7), L.trim)
    y = 2.2
    g.box('item', (-0.65, y, -0.65), (1.3, 4, 1.3), L.leather, pattern=G.wrap)
    y += 4
    g.box('item', (-1.2, y, -1.0), (2.4, 1.4, 2.0), L.metal, pattern=scales_dark)
    for s in (-1, 1):
        wing(g, (s * 1.1, y + 0.6), s, 0.5, L.metal2, L.cloth)
    y += 1.4
    # 刃: 竜の爪(白い角の反った刃)。付け根は黒い鋼、芯に残り火
    segs = ((2.6, 1.8), (2.6, 1.6, 0.3), (2.5, 1.6, 0.8), (2.2, 1.5, 1.5), (1.8, 1.3, 2.3), (1.3, 1.1, 3.0), (0.8, 0.9, 3.6))
    GG.blade(g, L, y, segs[:2], mat=L.metal, core='gem_fire', glow_core=True)
    GG.blade(g, L, y + 3.4, segs[2:], mat='dragon_horn')
    chain(g, [(0.9, y + 3.6), (2.0, y + 5.4)], 0.3, 'gem_fire', depth=0.72, glow=True)
    return g


def dragon_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    g.box('item', (-0.9, 0, -0.9), (1.8, 1.6, 1.8), L.trim)
    length = 30
    g.box('item', (-0.7, 1.6, -0.7), (1.4, length, 1.4), L.wood, pattern=G.bands)
    g.box('item', (-0.82, 1.6 + length * 0.3, -0.82), (1.64, 5, 1.64), L.leather2, pattern=G.wrap)
    for f in (0.12, 0.52, 0.9):
        g.box('item', (-0.86, 1.6 + length * f, -0.86), (1.72, 0.8, 1.72), L.trim)
    lava_veins(g, 1.6 + length * 0.56, 1.6 + length * 0.88, 0.7)
    y = 1.6 + length
    # 杖頭: 火口(黒い岩の縁が内へ反る)に浮く火の玉、下に翼
    g.box('item', (-1.3, y, -1.3), (2.6, 2.2, 2.6), L.metal, pattern=cracks)
    for s in (-1, 1):
        wing(g, (s * 1.2, y + 0.6), s, 0.72, L.metal2, L.cloth)
        chain(g, [(s * 1.1, y + 2.0), (s * 3.2, y + 4.2), (s * 3.6, y + 7.2), (s * 2.4, y + 9.6)], [1.3, 1.1, 0.8], L.metal, depth=[1.3, 1.1, 0.8],
              pattern=cracks)
        g.box('item', (s * 2.4 - 0.35, y + 9.4, -0.35), (0.7, 1.3, 0.7), 'dragon_horn')
    for s in (-1, 1):       # 前と後ろの短い縁
        g.box('item', (-0.6, y + 2.0, s * 1.5 - 0.5), (1.2, 4.2, 1.0), L.metal, rot=(-24 * s, 0, 0), pivot=(0, y + 2.0, s * 1.5), pattern=cracks)
    gem(g, 0, y + 6.2, 2.8, 'gem_fire')
    g.box('item', (-0.5, y + 2.2, -0.5), (1.0, 1.6, 1.0), 'gem_fire', glow=True)       # 火口の底の光
    return g


# ------------------------------------------------------------------ 星降りの大角羊
def ram_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    gem(g, 0, 1.2, 1.9, 'gem_star')
    g.box('item', (-1.0, 2.3, -1.0), (2.0, 0.8, 2.0), L.trim)
    y = 3.1
    g.box('item', (-0.78, y, -0.78), (1.56, 6, 1.56), 'wool')
    for f in (1.2, 3.0, 4.8):
        g.box('item', (-0.86, y + f, -0.86), (1.72, 0.5, 1.72), L.cloth)
    y += 6
    # 鍔: 夜色の額当てと、左右に巻いた角
    g.box('item', (-1.5, y, -1.2), (3.0, 2.0, 2.4), L.metal, pattern=star_dots)
    for s in (-1, 1):
        horn(g, (s * 1.3, y + 1.3), s, 1.0)
    y += 2.0
    # 刃: まっすぐな夜色の鋼に、星の水晶の芯
    segs = ((2.6, 2), (3.2, 13), (2.6, 2), (1.8, 1.8), (1.0, 1.6))
    GG.blade(g, L, y, segs, mat=L.metal, core='gem_star', glow_core=True)
    star(g, 0, y + 2.8, 3.4)
    for yy, x in ((y + 8.0, 0.9), (y + 11.5, -0.9), (y + 14.5, 0.8)):
        g.box('item', (x - 0.25, yy - 0.25, -0.4), (0.5, 0.5, 0.8), 'gem_star', glow=True)       # 刃に散る星屑
    return g


def ram_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    g.box('item', (-1.1, 0, -1.1), (2.2, 2.2, 2.2), L.trim, pattern=rings)
    length = 34
    g.box('item', (-0.75, 2.2, -0.75), (1.5, length, 1.5), L.wood, pattern=G.bands)
    g.box('item', (-0.85, 2.2 + length * 0.34, -0.85), (1.7, 5, 1.7), L.cloth, pattern=G.wrap)
    for f in (0.18, 0.62):
        g.box('item', (-0.9, 2.2 + length * f, -0.9), (1.8, 0.8, 1.8), L.trim)
    y = 2.2 + length
    # 羊毛の房と、口金の小さな巻き角
    g.box('item', (-1.35, y - 3.0, -1.35), (2.7, 2.4, 2.7), 'wool')
    g.box('item', (-1.1, y - 4.6, -1.1), (2.2, 1.8, 2.2), 'wool')
    g.box('item', (-1.0, y, -1.0), (2.0, 2.6, 2.0), L.metal, pattern=star_dots)
    for s in (-1, 1):
        horn(g, (s * 0.9, y + 1.6), s, 0.6)
    y += 2.6
    # 穂先: 星の水晶の欠片。左右に流れ星の尾(下へ流れる夜色の刃)
    segs = ((1.6, 1), (2.8, 2), (3.6, 4), (3.0, 3), (2.2, 3), (1.4, 2), (0.8, 1.5))
    GG.blade(g, L, y, segs, mat='gem_star')
    for s in (-1, 1):
        chain(g, [(s * 1.6, y + 4.6), (s * 3.2, y + 2.4), (s * 3.9, y - 0.6)], [0.9, 0.55], L.metal, depth=[0.5, 0.35])
        chain(g, [(s * 1.3, y + 2.2), (s * 2.5, y + 0.4)], 0.5, L.metal2, depth=0.35)
    return g


def ram_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    # 柄頭: 小さく巻いた角
    chain(g, spiral(0.9, 0.9, 1.0, 0.45, 180, -150, 6), lerp_list(0.9, 0.5, 6), 'horn_gold', depth=lerp_list(0.9, 0.5, 6), pattern=rings)
    g.box('item', (-0.8, 1.5, -0.8), (1.6, 0.6, 1.6), L.trim)
    y = 2.1
    g.box('item', (-0.66, y, -0.66), (1.32, 4, 1.32), 'wool')
    for f in (1.0, 2.6):
        g.box('item', (-0.74, y + f, -0.74), (1.48, 0.45, 1.48), L.cloth)
    y += 4
    # 鍔: 星(水晶の十字)
    g.box('item', (-1.0, y, -0.9), (2.0, 1.2, 1.8), L.metal, pattern=star_dots)
    star(g, 0, y + 0.6, 4.4, depth=1.0)
    y += 1.2
    # 刃: 反った角。先は星の水晶
    segs = ((2.4, 1.8), (2.4, 1.6, 0.25), (2.2, 1.6, 0.7), (2.0, 1.5, 1.3), (1.6, 1.3, 2.0), (1.2, 1.2, 2.7), (0.8, 1.0, 3.3))
    GG.blade(g, L, y, segs[:5], mat='horn_gold')
    GG.blade(g, L, y + 7.8, segs[5:], mat='gem_star')
    for yy, dx in ((y + 1.6, 0.1), (y + 3.3, 0.5), (y + 4.9, 1.05), (y + 6.4, 1.7)):       # 角の節
        g.box('item', (dx - 1.25, yy, -0.36), (2.5, 0.3, 0.72), L.trim)
    return g


def ram_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    g.box('item', (-0.9, 0, -0.9), (1.8, 1.6, 1.8), L.trim, pattern=rings)
    length = 30
    g.box('item', (-0.7, 1.6, -0.7), (1.4, length, 1.4), L.wood, pattern=G.bands)
    g.box('item', (-0.82, 1.6 + length * 0.3, -0.82), (1.64, 5, 1.64), L.cloth, pattern=G.wrap)
    for f in (0.12, 0.52):
        g.box('item', (-0.86, 1.6 + length * f, -0.86), (1.72, 0.8, 1.72), L.trim)
    y = 1.6 + length
    # 羊毛の房
    g.box('item', (-1.3, y - 2.6, -1.3), (2.6, 2.4, 2.6), 'wool')
    g.box('item', (-1.05, y - 4.2, -1.05), (2.1, 1.8, 2.1), 'wool')
    g.box('item', (-0.95, y - 0.3, -0.95), (1.9, 1.0, 1.9), L.trim)
    # 牧杖の鉤: 角が上で巻いて内へ戻る。鉤の中に星の水晶が下がる
    c = (3.3, y + 5.4)
    pts = spiral(c[0], c[1], 3.4, 1.5, 180, -130, 14)
    chain(g, [(0, y + 0.4), pts[0]], 1.5, 'horn_gold', depth=1.4, pattern=rings)
    chain(g, pts, lerp_list(1.5, 0.7, 14), 'horn_gold', depth=lerp_list(1.4, 0.7, 14), pattern=rings)
    g.box('item', (c[0] - 0.12, c[1] + 1.0, -0.12), (0.24, 1.6, 0.24), L.trim)           # 水晶を吊る鎖
    gem(g, c[0], c[1] - 0.1, 2.0, 'gem_star')
    star(g, c[0], c[1] - 0.1, 3.6, depth=0.5)
    for dx, dy in ((-1.6, 10.4), (6.4, 9.2), (7.2, 3.0)):                                   # 周りの星屑
        g.box('item', (dx - 0.3, y + dy - 0.3, -0.3), (0.6, 0.6, 0.6), 'gem_star', rot=(0, 0, 45), pivot=(dx, y + dy, 0), glow=True)
    return g


# ------------------------------------------------------------------ 仮面の大梟(顔は付けない)
def barred(f, x, y, w, h):
    """梟の羽の縞(羽の長さに沿って暗い帯)。先は少し暗い。"""
    if f in ('north', 'south'):
        if x % 3 == 2:
            return -2
        if x >= w - 1:
            return -1
    return None


def owl_wing(g, root, side, s):
    """梟の翼(鍔): 付け根から斜め上の翼角へ腕、翼角から風切羽 6 枚が外と下へ扇に重なる(縞の羽。外ほど長い)。
    付け根の側は淡い雨覆の短い羽が 2 段かぶさる。side = +1 右、-1 左。"""
    rx, ry = root
    wx, wy = rx + side * 2.2 * s, ry + 1.8 * s

    def feather(a, ln, width, mat, depth, pat=barred):
        ang = a if side > 0 else 180 - a
        g.box('item', (wx, wy - width / 2, -depth / 2), (ln, width, depth), mat, rot=(0, 0, ang), pivot=(wx, wy, 0), pattern=pat)
        g.box('item', (wx + ln - 0.1, wy - width * 0.3, -depth / 2), (0.7 * s, width * 0.6, depth), mat, rot=(0, 0, ang), pivot=(wx, wy, 0))      # 丸い先

    for k, (a, ln) in enumerate(((26, 6.6), (8, 6.3), (-10, 5.8), (-28, 5.2), (-46, 4.5), (-64, 3.7))):       # 風切羽
        feather(a, ln * s, 1.5 * s, 'owl_feather' if k % 2 == 0 else 'owl_dark', 0.24)
    for a, ln in ((18, 3.6), (-4, 3.4), (-26, 3.1), (-48, 2.7)):                                             # 雨覆(上にかぶさる)
        feather(a, ln * s, 1.3 * s, 'owl_cream', 0.4)
    for a, ln in ((8, 1.9), (-22, 1.7)):
        feather(a, ln * s, 1.2 * s, 'owl_feather', 0.56, pat=None)
    chain(g, [root, (wx, wy)], 0.9 * s, 'owl_feather', depth=0.8 * s)


def talons(g, x, y, s, n=3):
    """鉤爪: 下から上へ内向きに曲がる黒い爪(n 本。刃の根元や玉を掴む)。"""
    for sd in ((-1, 1) if n == 2 else (-1, 0, 1)):
        if sd == 0:
            g.box('item', (x - 0.3 * s, y, -1.0 * s), (0.6 * s, 2.2 * s, 0.6 * s), 'talon', rot=(18, 0, 0), pivot=(x, y, -0.7 * s))
            continue
        chain(g, [(x + sd * 1.3 * s, y), (x + sd * 1.7 * s, y + 1.5 * s), (x + sd * 0.9 * s, y + 3.0 * s)], [0.75 * s, 0.5 * s], 'talon', depth=[0.7 * s, 0.5 * s])


def owl_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    gem(g, 0, 1.0, 1.6, 'gem_gold')
    g.box('item', (-0.95, 1.9, -0.95), (1.9, 0.7, 1.9), L.trim)
    y = 2.6
    g.box('item', (-0.75, y, -0.75), (1.5, 6, 1.5), L.leather, pattern=G.wrap)
    g.box('item', (-0.88, y + 2.7, -0.88), (1.76, 0.6, 1.76), L.trim)
    y += 6
    # 鍔: 青銅の台と、左右に広げた梟の翼
    g.box('item', (-1.5, y, -1.1), (3.0, 1.6, 2.2), L.trim)
    for s in (-1, 1):
        owl_wing(g, (s * 1.3, y + 0.6), s, 0.9)
    y += 1.6
    # 刃: 細身の暗い鋼に琥珀色の芯。根元を鉤爪が掴む
    segs = ((2.2, 2), (2.8, 13), (2.4, 2.5), (1.6, 2), (0.9, 1.5))
    GG.blade(g, L, y, segs, mat=L.metal, core='gem_gold', glow_core=True)
    talons(g, 0, y - 0.2, 0.9, n=2)
    return g


def owl_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    g.box('item', (-0.5, 0, -0.5), (1.0, 1.3, 1.0), 'talon')
    g.box('item', (-0.95, 1.3, -0.95), (1.9, 1.0, 1.9), L.trim)
    length = 34
    g.box('item', (-0.75, 2.3, -0.75), (1.5, length, 1.5), L.wood, pattern=G.bands)
    g.box('item', (-0.85, 2.3 + length * 0.34, -0.85), (1.7, 5, 1.7), L.leather2, pattern=G.wrap)
    for f in (0.18, 0.62):
        g.box('item', (-0.9, 2.3 + length * f, -0.9), (1.8, 0.8, 1.8), L.trim)
    y = 2.3 + length
    # 口金の下に下がる羽 3 枚と、口金の小さな翼
    for k, (dx, ln, mat) in enumerate(((-1.2, 5.0, 'owl_feather'), (1.2, 4.2, 'owl_cream'), (-0.2, 3.4, 'owl_dark'))):
        g.box('item', (dx - 0.6, y - 1.0 - ln, 0.8 if k < 2 else -1.1), (1.2, ln, 0.3), mat, pattern=lambda f, x, yy, w, h: -2 if f in ('north', 'south') and yy % 3 == 2 else None)
    g.box('item', (-1.05, y, -1.05), (2.1, 2.4, 2.1), L.trim)
    for s in (-1, 1):
        owl_wing(g, (s * 0.9, y + 0.6), s, 0.5)
    y += 2.4
    segs = ((1.6, 1), (3.0, 2), (4.0, 3), (3.4, 3), (2.4, 3), (1.4, 2), (0.8, 1.5))
    GG.blade(g, L, y, segs, mat=L.metal, core='gem_gold', glow_core=True)
    return g


def owl_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    gem(g, 0, 0.8, 1.2, 'gem_gold')
    g.box('item', (-0.8, 1.5, -0.8), (1.6, 0.6, 1.6), L.trim)
    y = 2.1
    g.box('item', (-0.65, y, -0.65), (1.3, 4, 1.3), L.leather, pattern=G.wrap)
    y += 4
    g.box('item', (-1.1, y, -0.9), (2.2, 1.2, 1.8), L.trim)
    for s in (-1, 1):
        owl_wing(g, (s * 0.9, y + 0.5), s, 0.42)
    y += 1.2
    # 刃: 梟の鉤爪(黒く、根元が太く、先へ鋭く反る)。内の縁は琥珀色に研いである
    segs = ((2.4, 2.0), (2.3, 1.7, 0.25), (2.1, 1.6, 0.75), (1.8, 1.5, 1.45), (1.4, 1.3, 2.3), (1.0, 1.1, 3.1), (0.6, 0.9, 3.8))
    GG.blade(g, L, y, segs, mat='talon')
    chain(g, [(-0.9, y + 0.8), (-0.5, y + 3.4), (0.4, y + 5.6)], 0.3, 'gem_gold', depth=0.72, glow=True)
    return g


def owl_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    g.box('item', (-0.9, 0, -0.9), (1.8, 1.6, 1.8), L.trim)
    length = 29
    g.box('item', (-0.7, 1.6, -0.7), (1.4, length, 1.4), L.wood, pattern=G.bands)
    g.box('item', (-0.82, 1.6 + length * 0.3, -0.82), (1.64, 5, 1.64), L.leather2, pattern=G.wrap)
    for f in (0.12, 0.52, 0.9):
        g.box('item', (-0.86, 1.6 + length * f, -0.86), (1.72, 0.8, 1.72), L.trim)
    y = 1.6 + length
    # 杖頭: 止まり木の台を鉤爪が掴み、琥珀の玉を抱く。左右に翼が立つ
    g.box('item', (-1.3, y, -1.3), (2.6, 1.2, 2.6), L.trim)
    for s in (-1, 1):
        owl_wing(g, (s * 1.1, y + 0.8), s, 0.85)
    talons(g, 0, y + 1.2, 1.0, n=3)
    g.box('item', (-0.3, y + 1.2, 0.7), (0.6, 2.2, 0.6), 'talon', rot=(-18, 0, 0), pivot=(0, y + 1.2, 0.7))
    gem(g, 0, y + 3.4, 2.4, 'gem_gold')
    return g


# ------------------------------------------------------------------ 願いの大器の巨像(作り直し 2026-11-21)
def lozenge(f, x, y, w, h):
    """菱の格子(願いの大祭殿の階段井戸の壁の模様)。"""
    if f in ('north', 'south') and ((x + y) % 4 == 0 or (x - y) % 4 == 0):
        return -1
    return None


def coin(g, x, y, s=1.0, z=0.0):
    """硬貨(四角を 2 枚ずらして重ねた八角。真ん中に穴)。"""
    for a in (0, 45):
        g.box('item', (x - 0.5 * s, y - 0.5 * s, z - 0.18), (1.0 * s, 1.0 * s, 0.36), 'gold', rot=(0, 0, a), pivot=(x, y, z))
    g.box('item', (x - 0.16 * s, y - 0.16 * s, z - 0.22), (0.32 * s, 0.32 * s, 0.44), 'bronze')


def stairs(g, x, y, side, s, n=3, mat='sandstone'):
    """階段井戸の段(鍔): 真ん中から外へ、1 段ずつ低く短くなる。段の上に金の笠石。"""
    for k in range(n):
        w, h = 1.5 * s, (2.6 - 0.75 * k) * s
        ox = x + side * (k * 1.5 * s) + (0 if side > 0 else -w)
        g.box('item', (ox, y, -(1.1 - 0.2 * k) * s), (w, h, (2.2 - 0.4 * k) * s), mat, pattern=lozenge)
        g.box('item', (ox - 0.08, y + h, -(1.2 - 0.2 * k) * s), (w + 0.16, 0.35 * s, (2.4 - 0.4 * k) * s), 'gold')


def jar(g, x, y, s, mat='jar_pale'):
    """願いを集めた大甕: 底・胴・肩・首・縁、左右の取っ手、金の帯 2 本と紅の帯。口に願いの火(光る)。高さ 5.6s。"""
    g.box('item', (x - 0.8 * s, y, -0.8 * s), (1.6 * s, 0.6 * s, 1.6 * s), mat)
    g.box('item', (x - 1.3 * s, y + 0.6 * s, -1.3 * s), (2.6 * s, 0.8 * s, 2.6 * s), mat)
    g.box('item', (x - 1.7 * s, y + 1.4 * s, -1.7 * s), (3.4 * s, 1.6 * s, 3.4 * s), mat, pattern=lozenge)
    g.box('item', (x - 1.76 * s, y + 1.5 * s, -1.76 * s), (3.52 * s, 0.3 * s, 3.52 * s), 'gold')
    g.box('item', (x - 1.76 * s, y + 2.1 * s, -1.76 * s), (3.52 * s, 0.5 * s, 3.52 * s), 'cloth_crimson')
    g.box('item', (x - 1.76 * s, y + 2.7 * s, -1.76 * s), (3.52 * s, 0.3 * s, 3.52 * s), 'gold')
    g.box('item', (x - 1.35 * s, y + 3.0 * s, -1.35 * s), (2.7 * s, 0.8 * s, 2.7 * s), mat)
    g.box('item', (x - 0.8 * s, y + 3.8 * s, -0.8 * s), (1.6 * s, 0.9 * s, 1.6 * s), mat)
    g.box('item', (x - 1.15 * s, y + 4.7 * s, -1.15 * s), (2.3 * s, 0.45 * s, 2.3 * s), 'gold')
    g.box('item', (x - 0.65 * s, y + 4.8 * s, -0.65 * s), (1.3 * s, 0.9 * s, 1.3 * s), 'gem_gold', glow=True)
    for sd in (-1, 1):
        chain(g, [(x + sd * 0.9 * s, y + 4.3 * s), (x + sd * 2.1 * s, y + 4.0 * s), (x + sd * 1.9 * s, y + 3.0 * s)], 0.4 * s, 'gold', depth=0.4 * s)


def colossus_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    coin(g, 0, 1.2, 2.2)
    g.box('item', (-0.9, 2.4, -0.9), (1.8, 0.6, 1.8), L.trim)
    y = 3.0
    g.box('item', (-0.75, y, -0.75), (1.5, 6, 1.5), L.cloth, pattern=G.wrap)
    for f in (1.6, 3.8):
        g.box('item', (-0.86, y + f, -0.86), (1.72, 0.5, 1.72), L.trim)
    y += 6
    # 鍔: 真ん中の菱の飾り(光る)と、左右へ下る階段井戸の段
    g.box('item', (-1.2, y, -1.2), (2.4, 2.8, 2.4), 'sandstone', pattern=lozenge)
    g.box('item', (-0.6, y + 0.8, -1.3), (1.2, 1.2, 2.6), 'gem_gold', rot=(0, 0, 45), pivot=(0, y + 1.4, 0), glow=True)
    for s in (-1, 1):
        stairs(g, s * 1.2, y, s, 1.0)
    y += 2.8
    # 刃: 砂色の鋼のまっすぐな刃。金の縁取りの帯、光る芯、先は金
    segs = ((3.2, 3), (3.0, 10), (2.6, 2.5))
    tip = GG.blade(g, L, y, segs, mat=L.metal, core='gem_gold', glow_core=True)
    GG.blade(g, L, tip, ((2.0, 2), (1.2, 1.6), (0.7, 1.2)), mat='gold')
    for yy in (y + 0.2, y + 3.4):
        g.box('item', (-1.75, yy, -0.42), (3.5, 0.45, 0.84), 'gold')
    return g


def colossus_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    g.box('item', (-0.6, 0, -0.6), (1.2, 0.8, 1.2), 'gold')
    g.box('item', (-1.0, 0.8, -1.0), (2.0, 1.6, 2.0), 'sandstone', pattern=lozenge)
    length = 34
    g.box('item', (-0.75, 2.4, -0.75), (1.5, length, 1.5), L.wood, pattern=G.bands)
    g.box('item', (-0.85, 2.4 + length * 0.34, -0.85), (1.7, 5, 1.7), L.cloth, pattern=G.wrap)
    for f in (0.18, 0.62, 0.86):
        g.box('item', (-0.9, 2.4 + length * f, -0.9), (1.8, 0.8, 1.8), L.trim)
    y = 2.4 + length
    # 紐に通した硬貨 3 枚(口金の下に下がる)
    g.box('item', (1.0, y - 5.2, -0.08), (0.16, 5.0, 0.16), 'leather_red')
    for dy in (-1.4, -3.0, -4.6):
        coin(g, 1.08, y + dy, 1.3)
    # 口金: 段々(上へ広がる)
    for k in range(3):
        w = 2.0 + 0.7 * k
        g.box('item', (-w / 2, y + k * 0.9, -w / 2), (w, 0.9, w), 'sandstone' if k < 2 else 'gold', pattern=lozenge if k < 2 else None)
    y += 2.7
    # 穂先: 砂色の鋼の広い葉。金の縁の帯、光る芯、先は金
    tip = GG.blade(g, L, y, ((2.2, 1), (3.6, 2), (4.4, 3), (3.6, 3), (2.6, 2.5)), mat=L.metal, core='gem_gold', glow_core=True)
    GG.blade(g, L, tip, ((1.8, 1.6), (1.1, 1.4), (0.7, 1.0)), mat='gold')
    g.box('item', (-2.25, y + 3.0, -0.42), (4.5, 0.4, 0.84), 'gold')
    return g


def colossus_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    coin(g, 0, 0.9, 1.7)
    g.box('item', (-0.8, 1.8, -0.8), (1.6, 0.5, 1.6), L.trim)
    y = 2.3
    g.box('item', (-0.65, y, -0.65), (1.3, 4, 1.3), L.cloth, pattern=G.wrap)
    y += 4
    g.box('item', (-0.9, y, -0.9), (1.8, 1.6, 1.8), 'sandstone', pattern=lozenge)
    for s in (-1, 1):
        stairs(g, s * 0.9, y, s, 0.55, n=2)
    y += 1.6
    # 刃: 反った砂色の鋼の短剣。割れを金で継いだ筋(光る)。先は金
    segs = ((2.6, 2.0), (2.5, 1.8, 0.2), (2.3, 1.6, 0.6), (2.0, 1.5, 1.2), (1.5, 1.3, 1.9))
    GG.blade(g, L, y, segs, mat=L.metal)
    GG.blade(g, L, y + 8.2, ((1.0, 1.1, 2.6), (0.6, 0.9, 3.1)), mat='gold')
    chain(g, [(-0.9, y + 0.5), (0.3, y + 2.4), (-0.1, y + 4.4), (1.2, y + 6.2), (1.5, y + 8.0)], 0.3, 'gem_gold', depth=0.72, glow=True)
    return g


def colossus_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    g.box('item', (-0.6, 0, -0.6), (1.2, 0.8, 1.2), 'gold')
    g.box('item', (-0.95, 0.8, -0.95), (1.9, 1.4, 1.9), 'sandstone', pattern=lozenge)
    length = 27
    g.box('item', (-0.7, 2.2, -0.7), (1.4, length, 1.4), L.wood, pattern=G.bands)
    g.box('item', (-0.82, 2.2 + length * 0.3, -0.82), (1.64, 5, 1.64), L.cloth, pattern=G.wrap)
    for f in (0.12, 0.52, 0.9):
        g.box('item', (-0.86, 2.2 + length * f, -0.86), (1.72, 0.8, 1.72), L.trim)
    y = 2.2 + length
    # 杖頭: 上へ広がる段々の台(階段井戸を逆さにした形)に、淡い大甕が載る。台の角から硬貨が下がる
    for k in range(3):
        w = 2.2 + 1.0 * k
        g.box('item', (-w / 2, y + k * 1.0, -w / 2), (w, 1.0, w), 'sandstone' if k < 2 else 'sandstone_dark', pattern=lozenge)
    g.box('item', (-2.2, y + 3.0, -2.2), (4.4, 0.35, 4.4), 'gold')
    for s in (-1, 1):
        g.box('item', (s * 2.0 - 0.08, y + 0.6, -0.08), (0.16, 2.4, 0.16), 'leather_red')
        coin(g, s * 2.0, y + 0.3, 1.2)
    jar(g, 0, y + 3.35, 1.15)
    return g


# ------------------------------------------------------------------ 氷晶の飛竜
def frost(f, x, y, w, h):
    """霜(白い点)。"""
    if (x * 7 + y * 5) % 9 == 0:
        return 2
    return None


def ice_wing(g, root, side, s):
    """氷晶の板の翼(鍔): 白い腕から、氷の板が 4 枚、外と下へ扇に開く(板は薄い結晶。縁が光る)。"""
    rx, ry = root
    wx, wy = rx + side * 2.6 * s, ry + 2.2 * s
    for k, (a, ln) in enumerate(((22, 6.0), (-6, 5.6), (-34, 4.8), (-62, 3.8))):
        ang = a if side > 0 else 180 - a
        g.box('item', (wx, wy - 0.9 * s, -0.14), (ln * s, 1.8 * s, 0.28), 'ice', rot=(0, 0, ang), pivot=(wx, wy, 0), pattern=frost)
        g.box('item', (wx + ln * s * 0.55, wy - 0.2 * s, -0.2), (ln * s * 0.5, 0.4 * s, 0.4), 'gem_cyan', rot=(0, 0, ang), pivot=(wx, wy, 0), glow=True)
    chain(g, [root, (wx, wy)], 0.8 * s, 'wyvern_white', depth=0.9 * s)
    chain(g, [(wx, wy), (wx + side * 0.4 * s, wy + 1.4 * s)], 0.4 * s, 'gem_cyan', depth=0.4 * s, glow=True)


def crystals(g, x, y, s):
    """氷の結晶の冠(3 本の柱。真ん中が高い)。"""
    for dx, h, a in ((0, 4.0, 0), (-1.1, 2.6, 16), (1.1, 2.6, -16)):
        g.box('item', (x + dx * s - 0.45 * s, y, -0.45 * s), (0.9 * s, h * s, 0.9 * s), 'gem_cyan', rot=(0, 0, a), pivot=(x + dx * s, y, 0), glow=True)


def wyvern_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    # 柄頭: 封印の鍵の輪
    g.box('item', (-1.3, 0, -0.4), (2.6, 0.7, 0.8), 'ice')
    g.box('item', (-1.3, 1.9, -0.4), (2.6, 0.7, 0.8), 'ice')
    for s in (-1, 1):
        g.box('item', (s * 1.3 - 0.35, 0, -0.4), (0.7, 2.6, 0.8), 'ice')
    g.box('item', (-0.9, 2.6, -0.9), (1.8, 0.6, 1.8), L.trim)
    y = 3.2
    g.box('item', (-0.75, y, -0.75), (1.5, 6, 1.5), L.leather, pattern=G.wrap)
    y += 6
    g.box('item', (-1.6, y, -1.2), (3.2, 2.0, 2.4), 'wyvern_white', pattern=scales_dark)
    for s in (-1, 1):
        ice_wing(g, (s * 1.5, y + 0.9), s, 1.0)
    crystals(g, 0, y + 2.0, 0.7)
    y += 2.0
    # 刃: 透ける氷の刃。芯が光る
    segs = ((2.8, 2), (3.4, 12), (2.8, 2.5), (1.8, 2), (1.0, 1.6))
    GG.blade(g, L, y, segs, mat='ice', core='gem_cyan', glow_core=True)
    return g


def wyvern_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    g.box('item', (-0.5, 0, -0.5), (1.0, 1.4, 1.0), 'gem_cyan', glow=True)
    g.box('item', (-0.95, 1.4, -0.95), (1.9, 1.0, 1.9), L.trim)
    length = 34
    g.box('item', (-0.75, 2.4, -0.75), (1.5, length, 1.5), L.wood, pattern=G.bands)
    g.box('item', (-0.85, 2.4 + length * 0.34, -0.85), (1.7, 5, 1.7), L.leather, pattern=G.wrap)
    for f in (0.18, 0.62, 0.86):
        g.box('item', (-0.9, 2.4 + length * f, -0.9), (1.8, 0.8, 1.8), L.trim)
    y = 2.4 + length
    g.box('item', (-1.05, y, -1.05), (2.1, 2.6, 2.1), 'wyvern_white', pattern=scales_dark)
    for s in (-1, 1):
        ice_wing(g, (s * 1.0, y + 0.6), s, 0.6)
    y += 2.6
    # 穂先: 封印の鍵の形の氷塊(飛竜の尾の先)。軸と、片側の歯 2 本、先は尖る
    segs = ((1.8, 6), (1.6, 3), (1.2, 2), (0.8, 1.5))
    GG.blade(g, L, y, segs, mat='ice', core='gem_cyan', glow_core=True)
    for yy, w in ((y + 1.2, 2.6), (y + 3.8, 2.0)):
        g.box('item', (0.6, yy, -0.45), (w, 1.4, 0.9), 'ice', pattern=frost)
        g.box('item', (0.6 + w - 0.5, yy - 0.8, -0.45), (0.5, 0.8, 0.9), 'ice')
    g.box('item', (-2.4, y + 2.0, -0.4), (1.8, 1.0, 0.8), 'ice', pattern=frost)
    return g


def wyvern_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    g.box('item', (-0.5, 0, -0.5), (1.0, 1.2, 1.0), 'gem_cyan', glow=True)
    g.box('item', (-0.8, 1.2, -0.8), (1.6, 0.6, 1.6), L.trim)
    y = 1.8
    g.box('item', (-0.65, y, -0.65), (1.3, 4, 1.3), L.leather, pattern=G.wrap)
    y += 4
    g.box('item', (-1.1, y, -0.9), (2.2, 1.3, 1.8), 'wyvern_white', pattern=scales_dark)
    for s in (-1, 1):
        ice_wing(g, (s * 1.0, y + 0.5), s, 0.42)
    y += 1.3
    # 刃: 氷柱(根元が太く、まっすぐ尖る)。脇に小さな氷柱
    segs = ((2.4, 2.4), (1.9, 2.2), (1.4, 2.0), (1.0, 1.6), (0.6, 1.4))
    GG.blade(g, L, y, segs, mat='ice', core='gem_cyan', glow_core=True)
    for s, h in ((-1, 2.6), (1, 1.8)):
        g.box('item', (s * 1.3 - 0.3, y, -0.3), (0.6, h, 0.6), 'ice', rot=(0, 0, -10 * s), pivot=(s * 1.3, y, 0), pattern=frost)
    return g


def wyvern_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    g.box('item', (-0.9, 0, -0.9), (1.8, 1.6, 1.8), L.trim)
    length = 29
    g.box('item', (-0.7, 1.6, -0.7), (1.4, length, 1.4), L.wood, pattern=G.bands)
    g.box('item', (-0.82, 1.6 + length * 0.3, -0.82), (1.64, 5, 1.64), L.leather, pattern=G.wrap)
    for f in (0.12, 0.52, 0.9):
        g.box('item', (-0.86, 1.6 + length * f, -0.86), (1.72, 0.8, 1.72), L.trim)
    y = 1.6 + length
    # 杖頭: 白い鱗の台から氷の結晶の冠、左右に氷晶の翼、真ん中に浮く大きな結晶
    g.box('item', (-1.3, y, -1.3), (2.6, 1.8, 2.6), 'wyvern_white', pattern=scales_dark)
    for s in (-1, 1):
        ice_wing(g, (s * 1.2, y + 0.6), s, 0.75)
        g.box('item', (s * 1.6 - 0.45, y + 1.8, -0.45), (0.9, 4.2, 0.9), 'ice', rot=(0, 0, -18 * s), pivot=(s * 1.6, y + 1.8, 0), pattern=frost)
    for s in (-1, 1):
        g.box('item', (-0.45, y + 1.8, s * 1.5 - 0.45), (0.9, 3.4, 0.9), 'ice', rot=(-18 * s, 0, 0), pivot=(0, y + 1.8, s * 1.5), pattern=frost)
    gem(g, 0, y + 5.4, 2.6, 'gem_cyan')
    return g


# ------------------------------------------------------------------ 恨みの鯨
def pores(f, x, y, w, h):
    """骨の肌(小さな穴)。"""
    if (x * 5 + y * 7) % 13 == 0:
        return -2
    return None


def fluke(g, x, y, s, up=1):
    """鯨の尾びれ(鍔): 真ん中から左右へ、先が後ろへ反る 2 枚。up = +1 で先が刃の側。"""
    g.box('item', (x - 1.1 * s, y - 0.6 * s, -0.7 * s), (2.2 * s, 1.6 * s, 1.4 * s), 'whale_hide')
    for sd in (-1, 1):
        chain(g, [(x + sd * 0.8 * s, y + 0.2 * s), (x + sd * 3.0 * s, y + 0.9 * s * up), (x + sd * 4.6 * s, y - 0.5 * s * up)], [1.5 * s, 0.9 * s], 'whale_hide',
              depth=[0.8 * s, 0.45 * s])
        chain(g, [(x + sd * 1.2 * s, y - 0.5 * s * up), (x + sd * 3.4 * s, y - 0.7 * s * up)], 0.7 * s, 'whale_hide', depth=0.5 * s)


def wounds(g, pts_list):
    """傷口(澱の色に光る筋)。"""
    for pts in pts_list:
        chain(g, pts, 0.32, 'gem_purple', depth=0.74, glow=True)


def rope_coil(g, y, r, turns=4):
    for k in range(turns):
        g.box('item', (-r - 0.15, y + k * 0.7, -r - 0.15), (2 * r + 0.3, 0.5, 2 * r + 0.3), 'rope')


def harpoon_head(g, y, s, mat='rust'):
    """銛の穂: 尖った芯と、後ろへ返る 2 本の鉤。"""
    g.box('item', (-0.6 * s, y, -0.5 * s), (1.2 * s, 6.0 * s, 1.0 * s), mat)
    g.box('item', (-0.4 * s, y + 6.0 * s, -0.35 * s), (0.8 * s, 1.6 * s, 0.7 * s), mat)
    g.box('item', (-0.2 * s, y + 7.6 * s, -0.2 * s), (0.4 * s, 1.0 * s, 0.4 * s), 'steel')
    for sd in (-1, 1):
        chain(g, [(sd * 0.3 * s, y + 6.4 * s), (sd * 2.0 * s, y + 4.2 * s), (sd * 2.3 * s, y + 2.4 * s)], [0.9 * s, 0.6 * s], mat, depth=[0.7 * s, 0.5 * s])


def whale_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    # 柄頭: 背骨の一節
    g.box('item', (-1.3, 0, -1.0), (2.6, 1.6, 2.0), 'whale_bone', pattern=pores)
    g.box('item', (-0.5, 1.6, -0.5), (1.0, 0.7, 1.0), 'gem_purple', glow=True)
    y = 2.3
    g.box('item', (-0.75, y, -0.75), (1.5, 6, 1.5), 'whale_hide')
    rope_coil(g, y + 1.4, 0.75, 5)
    y += 6
    fluke(g, 0, y + 0.8, 1.0)
    y += 2.0
    # 刃: 鯨のあばら骨(ゆるく反る)。傷口が澱の色に光る
    segs = ((3.0, 3), (3.2, 3, 0.15), (3.2, 3, 0.4), (3.0, 3, 0.75), (2.6, 3, 1.2), (2.0, 2.5, 1.7), (1.2, 2, 2.2))
    GG.blade(g, L, y, segs, mat='whale_bone')
    wounds(g, [[(-0.6, y + 2.0), (0.6, y + 4.4)], [(0.2, y + 7.0), (1.3, y + 9.4)], [(0.4, y + 12.0), (1.6, y + 14.0)]])
    # 刺さったままの銛(小さい。斜めに)
    g.box('item', (-0.3, y + 5.2, -1.6), (0.5, 0.5, 3.2), 'rust', rot=(28, 0, 0), pivot=(0, y + 5.4, 0))
    return g


def whale_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    # 石突き: 縄を通す輪
    g.box('item', (-1.2, 0, -0.45), (2.4, 0.7, 0.9), 'rust')
    g.box('item', (-1.2, 1.7, -0.45), (2.4, 0.7, 0.9), 'rust')
    for s in (-1, 1):
        g.box('item', (s * 1.2 - 0.35, 0, -0.45), (0.7, 2.4, 0.9), 'rust')
    length = 33
    g.box('item', (-0.75, 2.4, -0.75), (1.5, length, 1.5), L.wood, pattern=G.bands)
    rope_coil(g, 2.4 + length * 0.3, 0.75, 7)
    for f in (0.14, 0.6):
        g.box('item', (-0.9, 2.4 + length * f, -0.9), (1.8, 0.8, 1.8), 'whale_bone')
    y = 2.4 + length
    # 骨の継ぎ手と、澱の光
    g.box('item', (-1.1, y, -1.1), (2.2, 2.6, 2.2), 'whale_bone', pattern=pores)
    g.box('item', (-0.4, y + 0.8, -1.16), (0.8, 1.0, 2.32), 'gem_purple', glow=True)
    harpoon_head(g, y + 2.6, 1.15)
    return g


def whale_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    g.box('item', (-0.9, 0, -0.8), (1.8, 1.2, 1.6), 'whale_bone', pattern=pores)
    y = 1.2
    g.box('item', (-0.65, y, -0.65), (1.3, 4, 1.3), 'whale_hide')
    rope_coil(g, y + 0.8, 0.65, 4)
    y += 4
    fluke(g, 0, y + 0.5, 0.48)
    y += 1.2
    # 刃: 鯨の歯(太い円錐が少し反る。象牙の色)
    segs = ((2.6, 2.0), (2.4, 1.8, 0.1), (2.0, 1.6, 0.35), (1.6, 1.4, 0.7), (1.1, 1.2, 1.1), (0.7, 1.0, 1.5))
    GG.blade(g, L, y, segs, mat='whale_bone')
    wounds(g, [[(-0.4, y + 1.0), (0.5, y + 3.0)]])
    return g


def whale_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    # 櫂の柄(下は櫂の水かき)
    g.box('item', (-1.3, 0, -0.3), (2.6, 6.0, 0.6), L.wood, pattern=G.bands)
    g.box('item', (-1.0, 6.0, -0.45), (2.0, 1.4, 0.9), L.wood)
    length = 24
    g.box('item', (-0.7, 7.4, -0.7), (1.4, length, 1.4), L.wood, pattern=G.bands)
    rope_coil(g, 7.4 + length * 0.36, 0.7, 6)
    g.box('item', (-0.86, 7.4 + length * 0.8, -0.86), (1.72, 0.8, 1.72), 'whale_bone')
    y = 7.4 + length
    # 杖頭: 背骨の一節(左右の突起)と、上に尾びれ。真ん中に澱の光
    g.box('item', (-1.5, y, -1.2), (3.0, 2.4, 2.4), 'whale_bone', pattern=pores)
    for s in (-1, 1):
        chain(g, [(s * 1.3, y + 1.2), (s * 3.6, y + 2.0)], 0.9, 'whale_bone', depth=0.8, pattern=pores)
    gem(g, 0, y + 4.2, 2.2, 'gem_purple')
    g.box('item', (-0.45, y + 5.4, -0.45), (0.9, 1.6, 0.9), 'whale_bone')
    fluke(g, 0, y + 7.6, 0.85)
    wounds(g, [[(-1.0, y + 0.5), (0.4, y + 1.9)]])
    return g


MAKERS = {
    'crater_dragon': dict(sword=dragon_sword, spear=dragon_spear, dagger=dragon_dagger, staff=dragon_staff),
    'star_ram': dict(sword=ram_sword, spear=ram_spear, dagger=ram_dagger, staff=ram_staff),
    'mask_owl': dict(sword=owl_sword, spear=owl_spear, dagger=owl_dagger, staff=owl_staff),
    'vessel_colossus': dict(sword=colossus_sword, spear=colossus_spear, dagger=colossus_dagger, staff=colossus_staff),
    'frost_wyvern': dict(sword=wyvern_sword, spear=wyvern_spear, dagger=wyvern_dagger, staff=wyvern_staff),
    'grudge_whale': dict(sword=whale_sword, spear=whale_spear, dagger=whale_dagger, staff=whale_staff),
}


def weapons(GG, L):
    """見た目 L の武器(剣・槍・短剣・杖)。"""
    return {k: MAKERS[L.boss][k](GG, L) for k in KINDS}


def preview(GG, table):
    """確認の絵(ボスごとに 1 段: 剣・槍・短剣・杖)。"""
    from geoshot import shot
    tmp = os.path.join(PREVIEW, '_gear_tmp')
    os.makedirs(tmp, exist_ok=True)
    cell = 320
    sheet = Image.new('RGB', (cell * len(KINDS), (cell + 20) * len(table)), (30, 30, 34))
    dr = ImageDraw.Draw(sheet)
    for r, L in enumerate(table):
        ws = weapons(GG, L)
        for i, k in enumerate(KINDS):
            # 確認の絵の描き手(geoshot)は x を裏返して描くので、回した箱の y・z の向きを合わせる(ゲームの立体 = OBJ はそのまま)
            for c in ws[k].cubes:
                if c.rot:
                    c.rot = (c.rot[0], -c.rot[1], -c.rot[2])
            geo, im, gl = G.build(ws[k])
            gp = os.path.join(tmp, 'w.geo.json')
            json.dump(geo, open(gp, 'w'))
            im.save(os.path.join(tmp, 'w.png'))
            gl.save(os.path.join(tmp, 'w_g.png'))
            shot(gp, os.path.join(tmp, 'w.png'), os.path.join(tmp, 'v.png'), yaw=195, pitch=10, size=cell,
                 glow_path=os.path.join(tmp, 'w_g.png'), bg=(44, 46, 52))
            sheet.paste(Image.open(os.path.join(tmp, 'v.png')).convert('RGB'), (cell * i, (cell + 20) * r + 20))
            dr.text((cell * i + 4, (cell + 20) * r + 4), '%s %s (%d boxes)' % (L.id, k, len(ws[k].cubes)), fill=(230, 230, 230))
    out = os.path.join(PREVIEW, 'raid_gear.png')
    sheet.save(out)
    return out
