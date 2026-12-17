"""装備の見本(依頼者の指示 2026-11-26「1 でとりあえず一通り 3 種類分例つくれ」)。
1 組の 8 つは、ダンジョンの交換屋の武器と防具の見た目に当てる(依頼者の指示 2026-11-26 12:38。world/DungeonTrade.LOOKS)。
帽子・外套(作りかけの試作)はカジノの見た目の書(景品)。

依頼者が見せた絵(赤い魔導士 2 つ・白い神官・紫の結晶の武器・結晶と木の根の大剣・翼の鍔の剣)から、作り込みの細かさと雰囲気だけを借りる。
形・配色・模様は写さない(他の人の作品のため。依頼者の選択「1」)。どの見本も 1 組で、武器 4 種(剣・槍・短剣・杖)と防具 4 部位(弓は色だけ)。
  sample_ember    緋炎の魔導: 緋の布と金の縁・緑の宝石。つば広の帽子(段で垂れるつば・後ろへ折れる先)・重ねた肩当て・前の開いた長衣。武器は炎の芯と金の炎の鍔。
  sample_saint    白金の祈り: 白い衣と金の幾何の縁・赤の袖口・緑の宝石。前の開いた頭巾と額の金の環・肩掛け・胸の金の日輪。武器は上へ反る金の羽の鍔と日輪。
  sample_amethyst 紫晶の騎士: 暗い鋼と藤色の縁・光る紫の結晶が鎧の継ぎ目から生える。武器は結晶の芯・結晶の刃の短剣・浮く結晶の杖。

tools/gen_gear3d.py から呼ばれる(単独では流さない)。見た目は並びの最後に足す(他の見た目の番号は変わらない)。
ゲームでの見方: /give @s mmmo:sword[mmmo:look="sample_ember"](剣・槍・短剣・杖・弓・兜・鎧・脚甲・靴 = sword spear dagger staff bow helm armor greaves boots)
確認の絵: tools/preview/sample_gear.png
"""
import json
import math
import os

from PIL import Image, ImageDraw

import gear3d as G

HERE = os.path.dirname(os.path.abspath(__file__))
PREVIEW = os.path.join(HERE, 'preview')

G.MATS.update({
    'mage_red': ((178, 50, 46), 'cloth'),
    'mage_wine': ((112, 30, 42), 'cloth'),
    'mage_gold': ((222, 168, 78), 'metal'),
    'saint_white': ((228, 228, 226), 'cloth'),
    'saint_red': ((156, 44, 46), 'cloth'),
    'saint_gold': ((214, 176, 96), 'metal'),
    'saint_ochre': ((168, 124, 70), 'leather'),
    'shard_steel': ((84, 78, 100), 'metal'),
    'shard_dark': ((50, 46, 62), 'metal'),
    'lilac': ((184, 166, 212), 'metal'),
    'plum_wood': ((92, 46, 66), 'wood'),
    'plum_leather': ((96, 50, 74), 'leather'),
})

SAMPLES = {
    'ember': dict(region='nocte', bow='recurve',
                  mats=dict(metal='mage_gold', metal2='mage_wine', trim='mage_gold', leather='leather', leather2='leather_dark',
                            cloth='mage_red', wood='wood_dark', gem='gem_green')),
    'saint': dict(region='riefe', bow='long',
                  mats=dict(metal='saint_gold', metal2='saint_ochre', trim='saint_gold', leather='leather_sand', leather2='saint_ochre',
                            cloth='saint_white', wood='wood_pale', gem='gem_green')),
    'amethyst': dict(region='glacie', bow='recurve',
                     mats=dict(metal='shard_steel', metal2='shard_dark', trim='lilac', leather='plum_leather', leather2='plum_leather',
                               cloth='cloth_purple', wood='plum_wood', gem='gem_purple')),
}
# 名前(look.mmmo.<見た目>.weapon / armor。「%1$sの%2$s」で「緋炎の兜」になる。ダンジョンの交換屋の防具の名前にもなる: 2026-11-26)
NAMES = {'sample_ember': ('緋炎', '緋炎'), 'sample_saint': ('白金', '白金'), 'sample_amethyst': ('紫晶', '紫晶')}
KINDS = ('sword', 'spear', 'dagger', 'staff')


def look_id(name):
    return 'sample_' + name


def looks(GG):
    """gen_gear3d.looks の最後に足す見た目。"""
    out = []
    for name, spec in SAMPLES.items():
        ident = look_id(name)
        GG.FIXED_WEAPONS[ident] = dict(GG.FIXED_WEAPONS['base'])
        L = GG.Look(ident, spec['region'], 'plain', 'sample', fams=dict(sword='long', spear='winged', dagger='double', bow=spec['bow'],
                                                                         helm='great', chest='plate', legs='plate', boots='sabaton'))
        for k, v in spec['mats'].items():
            setattr(L, k, v)
        L.blade = 'steel' if name != 'amethyst' else 'shard_steel'
        L.sample = name
        L.staff = 'mmmo:item/gear/%s_staff' % ident
        out.append(L)
    return out + piece_looks(GG)


def rgb(mat, step=7):
    return G.palette(G.MATS[mat][0])[step]


# ------------------------------------------------------------------ 模様
def border(color, sides=('north', 'south', 'east', 'west'), top=False, bottom=True, left=False, right=False, width=1):
    """面の縁に色の帯(金の縁取り)。"""
    def p(f, x, y, w, h):
        if f in sides:
            if (bottom and y >= h - width) or (top and y < width) or (left and x < width) or (right and x >= w - width):
                return color
        if f == 'up' and 'up' in sides and (x < width or x >= w - width or y < width or y >= h - width):
            return color
        return None
    return p


def meander(color):
    """白金の衣の縁: 下 2 行の鉤の連なり(幾何の縁)。"""
    def p(f, x, y, w, h):
        if f in G.SIDES and h >= 4:
            yy = h - 1 - y
            if yy == 0:
                return color
            if yy in (1, 2) and x % 4 in (0, 1) and not (yy == 1 and x % 4 == 1):
                return color
        return None
    return p


def quilt(f, x, y, w, h):
    """綿入れの下衣: 菱の縫い目。"""
    if f in G.SIDES and (x + y) % 4 == 0:
        return -1
    if f in G.SIDES and (x - y) % 4 == 0:
        return -1
    return None


def facets(f, x, y, w, h):
    """結晶の面: 斜めの明るい稜。"""
    if f in G.SIDES and (x - y) % 3 == 0:
        return 1
    return None


def spiral_sq(color):
    """白金の肩当て: 外の面に四角い渦。"""
    def p(f, x, y, w, h):
        if f not in ('east', 'west', 'north') or w < 5 or h < 3:
            return None
        if x in (1, w - 2) and 1 <= y <= h - 1:
            return color
        if y == 1 and 1 <= x <= w - 2:
            return color
        if y == h - 1 and 1 <= x <= w - 3:
            return color
        return None
    return p


# ------------------------------------------------------------------ 防具の部品
def a_crystal(a, bone, base, h, w, tilt=(0, 0), mat='gem_purple'):
    """鎧から生える結晶(根元 base から上へ h、太さ w。tilt = (前後, 左右) に傾ける)。先は細い箱を重ねて尖らせる。"""
    x, y, z = base
    rx, rz = tilt
    a.box(bone, (x - w / 2, y, z - w / 2), (w, h * 0.7, w), mat, rot=(rx, 45, rz), pivot=(x, y, z), glow=True, pattern=facets)
    a.box(bone, (x - w * 0.3, y + h * 0.6, z - w * 0.3), (w * 0.6, h * 0.4, w * 0.6), mat, rot=(rx, 45, rz), pivot=(x, y, z), glow=True)


def ember_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    red, wine, gold, gem = 'mage_red', 'mage_wine', 'mage_gold', 'gem_green'
    gc = rgb(gold)
    # 帽子: つば(内の板と、一段下がった外の輪 = 段で垂れる)・鉢・金の帯と菱の飾り・後ろへ折れて垂れる先
    a.box(h, (-6.5, 30.9, -6.5), (13, 0.8, 13), wine)          # つばは上の面が明るく出るので濃い緋で
    for (ox, oz, sx, sz) in ((-8.5, -8.5, 17, 2), (-8.5, 6.5, 17, 2), (-8.5, -6.5, 2, 13), (6.5, -6.5, 2, 13)):
        a.box(h, (ox, 30.3, oz), (sx, 0.7, sz), wine, pattern=border(gc))
    a.box(h, (-4.6, 31.6, -4.6), (9.2, 4.6, 9.2), red)
    a.box(h, (-4.8, 31.7, -4.8), (9.6, 1.5, 9.6), gold, pattern=border(rgb('mage_wine', 4), bottom=True))
    a.box(h, (-1.7, 32.0, -5.3), (3.4, 3.4, 0.6), gold, rot=(0, 0, 45), pivot=(0, 33.7, -5.0))
    a.box(h, (-0.9, 32.8, -5.6), (1.8, 1.8, 0.5), gem, rot=(0, 0, 45), pivot=(0, 33.7, -5.35), glow=True)
    a.box(h, (-3.6, 36.2, -3.4), (7.2, 3, 7.2), red)
    a.box(h, (-2.7, 39.2, -2.0), (5.4, 2.8, 5.4), red)
    a.box(h, (-1.8, 42.0, -0.6), (3.6, 2.4, 3.6), wine)
    a.box(h, (-1.2, 43.6, 1.2), (2.4, 3.0, 2.4), wine, rot=(-40, 0, 0), pivot=(0, 43.8, 2.4))
    a.box(h, (-0.7, 44.0, 4.4), (1.4, 2.4, 1.4), red, rot=(-80, 0, 0), pivot=(0, 44.4, 5.0))
    a.box(h, (-4.7, 25.0, 3.9), (9.4, 6.0, 1.0), wine)                               # 後ろの垂れ(髪を覆う)
    # 胴: 綿入れの黒い下衣・前の開いた緋の長衣(内の縁が金)・高い襟・革の帯と物入れ
    a.box(b, (-4.5, 12, -2.5), (9, 12, 5), 'cloth_black', pattern=quilt)
    a.box(b, (-4.7, 12, -2.75), (2.9, 12, 0.5), red, pattern=border(gc, right=True, bottom=False))
    a.box(b, (1.8, 12, -2.75), (2.9, 12, 0.5), red, pattern=border(gc, left=True, bottom=False))
    a.box(b, (-4.7, 12, -2.5), (0.5, 12, 5.0), red)
    a.box(b, (4.2, 12, -2.5), (0.5, 12, 5.0), red)
    a.box(b, (-4.7, 12, 2.25), (9.4, 12, 0.5), red, pattern=border(gc, bottom=False, left=True, right=True))
    a.box(b, (-4.9, 22.4, -2.95), (9.8, 1.8, 5.9), gold)
    a.box(b, (-4.9, 23.0, 2.0), (9.8, 3.2, 1.0), red, pattern=border(gc, bottom=False, top=True))
    a.box(b, (-4.9, 12.4, -2.95), (9.8, 1.6, 5.9), 'leather_dark')
    a.box(b, (-1.0, 12.2, -3.15), (2.0, 2.0, 0.4), gold)
    a.box(b, (2.6, 10.4, -3.3), (2.2, 2.6, 1.2), 'leather', pattern=border(gc, bottom=False, top=True))
    # 肩: 緋の板を 3 段(金の縁)・外側に金の枠の緑の宝石
    a.pair(R, (-9.3, 21.2, -3.1), (5.8, 3.0, 6.2), red, pattern=border(gc))
    a.pair(R, (-9.7, 19.6, -3.3), (5.4, 1.7, 6.6), gold)
    a.pair(R, (-9.9, 17.9, -3.2), (4.8, 1.8, 6.4), red, pattern=border(gc))
    a.pair(R, (-10.0, 20.5, -1.6), (0.6, 3.2, 3.2), gold)
    a.pair(R, (-10.3, 21.1, -1.0), (0.5, 2.0, 2.0), gem, glow=True)
    # 袖と革の籠手(金の帯)
    a.pair(R, (-8.5, 15.0, -2.5), (5.0, 7.0, 5.0), red)
    a.pair(R, (-8.6, 12.0, -2.6), (5.2, 3.2, 5.2), 'leather', pattern=border(gc, top=True, bottom=False))
    # 脚: 長衣の裾(前・後ろは金の縁・外は濃い緋)・黒い脚衣・腰の革の垂れ
    a.pair(RL, (-4.1, 4.0, -2.1), (4.1, 8.0, 4.2), 'cloth_black', pattern=quilt)
    a.pair(RL, (-4.4, 1.2, -2.75), (4.4, 10.8, 0.6), red, pattern=border(gc, left=True))
    a.pair(RL, (-4.4, 0.8, 2.15), (4.4, 11.2, 0.6), red, pattern=border(gc, left=True))
    a.pair(RL, (-4.6, 2.5, -2.4), (0.6, 9.5, 4.8), wine)
    a.pair(RL, (-4.9, 6.5, -1.9), (0.6, 5.0, 3.8), 'leather_dark', pattern=border(gc))
    # 靴: 茶の革・金の爪先・緋の折り返し
    a.pair(RB, (-4.3, 0, -2.6), (4.3, 4.4, 4.9), 'leather')
    a.pair(RB, (-4.1, 0, -3.0), (3.9, 1.2, 0.6), gold)
    a.pair(RB, (-4.4, 3.9, -2.7), (4.5, 1.0, 5.1), red)
    return a


def saint_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    white, gold, ochre, red, gem = 'saint_white', 'saint_gold', 'saint_ochre', 'saint_red', 'gem_green'
    gc, oc = rgb(gold), rgb(ochre, 4)
    # 頭巾: 前の開いた白い頭巾(横は肩まで)・額の金の環と宝石・後ろへ尖る頂
    a.box(h, (-4.9, 32.0, -4.9), (9.8, 0.9, 9.8), white)
    a.box(h, (-4.9, 23.0, 3.9), (9.8, 9.0, 1.0), white, pattern=meander(gc))
    a.box(h, (-4.9, 22.5, -4.7), (1.0, 9.5, 8.6), white, pattern=meander(gc))
    a.box(h, (3.9, 22.5, -4.7), (1.0, 9.5, 8.6), white, pattern=meander(gc))
    a.box(h, (-5.0, 30.6, -5.05), (10.0, 1.1, 0.6), gold)
    a.box(h, (-1.3, 30.3, -5.45), (2.6, 2.8, 0.5), gold, rot=(0, 0, 45), pivot=(0, 31.7, -5.2))
    a.box(h, (-0.7, 31.0, -5.75), (1.4, 1.4, 0.4), gem, rot=(0, 0, 45), pivot=(0, 31.7, -5.55), glow=True)
    a.box(h, (-3.2, 32.9, -2.4), (6.4, 1.0, 6.6), white, pattern=border(gc, sides=('north', 'east', 'west')))
    a.box(h, (-2.0, 33.9, 0.0), (4.0, 1.0, 4.2), white)
    a.box(h, (-1.0, 34.9, 1.6), (2.0, 0.8, 2.4), gold)
    # 胴: 白い衣(前の真ん中に金の筋)・肩掛け(縁が金)・胸の金の日輪と緑の宝石・帯
    a.box(b, (-4.6, 12, -2.6), (9.2, 12, 5.2), white, pattern=meander(gc))
    a.box(b, (-0.6, 12, -2.8), (1.2, 10, 0.3), gold)
    a.box(b, (-5.2, 19.6, -3.1), (10.4, 4.6, 6.2), white, pattern=meander(gc))
    a.box(b, (-0.25, 16.8, -3.35), (0.5, 3.0, 0.3), gold)
    a.box(b, (-1.7, 14.0, -3.45), (3.4, 3.4, 0.5), gold, rot=(0, 0, 45), pivot=(0, 15.7, -3.2))
    a.box(b, (-1.3, 14.4, -3.5), (2.6, 2.6, 0.5), gold)
    a.box(b, (-0.6, 15.1, -3.8), (1.2, 1.2, 0.4), gem, glow=True)
    a.box(b, (-4.8, 12.3, -2.8), (9.6, 1.3, 5.6), ochre, pattern=border(gc, top=True))
    a.box(b, (-4.6, 7.5, 2.65), (9.2, 15.5, 0.6), white, pattern=meander(gc))          # 背の垂れ
    # 肩当て(金の四角い渦)・広い袖・赤い袖口
    a.pair(R, (-9.2, 20.8, -3.0), (5.4, 3.2, 6.0), white, pattern=spiral_sq(gc))
    a.pair(R, (-9.3, 20.4, -3.1), (5.6, 0.6, 6.2), gold)
    a.pair(R, (-8.7, 14.4, -2.7), (5.4, 6.4, 5.4), white)
    a.pair(R, (-8.8, 12.2, -2.8), (5.6, 2.2, 5.6), red, pattern=border(gc, top=True, bottom=True))
    # 脚: 白い裾(金の縁)・前の金茶の垂れ(幾何の模様)
    a.pair(RL, (-4.3, 0.6, -2.5), (4.3, 11.4, 5.0), white, pattern=meander(gc))
    a.pair(RL, (-2.6, 1.6, -2.9), (2.6, 10.4, 0.5), ochre, pattern=meander(gc))
    a.pair(RL, (-4.5, 9.4, -2.7), (4.6, 1.0, 5.4), gold)
    # 靴: 砂色の革と金の帯
    a.pair(RB, (-4.3, 0, -2.6), (4.3, 3.6, 4.9), 'leather_sand')
    a.pair(RB, (-4.4, 2.6, -2.7), (4.5, 0.8, 5.1), gold)
    return a


def amethyst_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    steel, dark, lil, plum, cr = 'shard_steel', 'shard_dark', 'lilac', 'plum_leather', 'gem_purple'
    lc = rgb(lil)
    # 兜: 暗い鋼の鉢(覗き穴)・藤色の縁と稜・頂の後ろから結晶が割って生える
    a.box(h, (-4.8, 24.3, -4.8), (9.6, 8.3, 9.6), steel, pattern=GG.slit)
    a.box(h, (-4.95, 29.4, -4.95), (9.9, 0.8, 9.9), lil)
    a.box(h, (-0.5, 32.4, -4.0), (1.0, 1.0, 8.0), lil)
    a.box(h, (-4.95, 23.6, -4.95), (9.9, 1.2, 2.6), dark)
    a_crystal(a, h, (1.6, 32.4, 1.6), 5.0, 1.8, tilt=(-15, -12))
    a_crystal(a, h, (-1.8, 32.4, 2.2), 3.6, 1.4, tilt=(-25, 18))
    a_crystal(a, h, (2.8, 31.0, 3.4), 2.6, 1.0, tilt=(-30, -35))
    # 胴: 暗い胸当て(稜)・藤色の縁・胸の光る核・革の帯・肩から生える結晶
    a.box(b, (-4.7, 12, -2.75), (9.4, 12, 5.5), steel, pattern=G.ridge)
    a.box(b, (-4.9, 22.3, -2.95), (9.8, 1.8, 5.9), dark, pattern=border(lc))
    a.box(b, (-4.9, 12.2, -2.95), (9.8, 1.4, 5.9), plum)
    a.box(b, (-1.6, 16.6, -3.15), (3.2, 3.2, 0.5), lil)
    a.box(b, (-1.0, 17.2, -3.4), (2.0, 2.0, 0.5), cr, glow=True, pattern=facets)
    a.box(b, (-4.9, 13.8, -3.0), (9.8, 0.8, 0.3), lil)
    # 肩当て(重ねた板・藤色の縁)・結晶・籠手
    a.pair(R, (-9.4, 20.6, -3.2), (6.0, 3.6, 6.4), dark, pattern=border(lc))
    a.pair(R, (-9.7, 18.6, -3.0), (5.2, 2.2, 6.0), steel, pattern=G.lames)
    a_crystal(a, R, (-8.2, 24.0, 0.2), 4.2, 1.5, tilt=(8, 25))
    a_crystal(a, R, (-6.6, 24.0, -1.4), 2.6, 1.0, tilt=(-12, 10))
    a.pair(R, (-8.6, 12.0, -2.6), (5.2, 4.6, 5.2), steel, pattern=border(lc, top=True, bottom=True))
    a.pair(R, (-8.4, 16.6, -2.4), (4.8, 3.4, 4.8), plum)
    # 脚: 草摺(藤色の帯)・腿当て・膝の小さな結晶
    a.pair(RL, (-4.4, 7.5, -2.7), (4.4, 4.5, 5.4), dark, pattern=G.lames)
    a.pair(RL, (-4.5, 7.2, -2.8), (4.6, 0.6, 5.6), lil)
    a.pair(RL, (-4.2, 3.0, -2.5), (4.2, 4.6, 5.0), steel, pattern=G.ridge)
    a_crystal(a, RL, (-2.0, 4.5, -2.6), 1.8, 0.8, tilt=(-35, 0))
    # 靴: 暗い鉄靴・藤色の爪先・踝の結晶
    a.pair(RB, (-4.3, 0, -2.8), (4.3, 3.6, 5.1), dark)
    a.pair(RB, (-4.1, 0, -3.2), (3.9, 1.2, 0.6), lil)
    a_crystal(a, RB, (-4.4, 2.4, 0.0), 1.6, 0.7, tilt=(0, 40))
    return a


ARMOR = {'ember': ember_armor, 'saint': saint_armor, 'amethyst': amethyst_armor}


def armor(GG, L):
    if L.sample in PIECES:
        return piece_armor(GG, L)
    # 組の防具は角を落として作り直す(tools/gen_armor_hd.soften と gen_cosmetics_hd.SET_EXTRAS の飾り。依頼者の指示 2026-12-08「残りの防具やっちゃって」)
    import gen_armor_hd
    import gen_cosmetics_hd
    a = gen_armor_hd.soften(ARMOR[L.sample](GG, L), GG)
    gen_cosmetics_hd.set_extras(GG, __import__('sys').modules[__name__], a, L.sample)
    return a


# ------------------------------------------------------------------ 武器の部品(手の中: y が刃の向き・x が幅・z が厚み。柄頭が y = 0)
def chain(g, pts, thick, mat, depth=0.8, glow=False, pattern=None, z=0.0):
    import gen_raid_gear
    gen_raid_gear.chain(g, pts, thick, mat, depth=depth, glow=glow, pattern=pattern, z=z)


def gem(g, x, y, size, mat, z=0.0):
    import gen_raid_gear
    gen_raid_gear.gem(g, x, y, size, mat, z=z)


def shard(g, x, y, h, w, tilt=0.0, mat='gem_purple', z=0.0):
    """結晶 1 本(刃の面の中で tilt 度傾ける。先を細い箱で尖らせる)。"""
    g.box('item', (x - w / 2, y, z - w / 2), (w, h * 0.72, w), mat, rot=(0, 0, tilt), pivot=(x, y, z), glow=True, pattern=facets)
    g.box('item', (x - w * 0.28, y + h * 0.62, z - w * 0.28), (w * 0.56, h * 0.38, w * 0.56), mat, rot=(0, 0, tilt), pivot=(x, y, z), glow=True)


def flame_wings(g, y, mat, s=1.0):
    """炎の形の鍔(左右へ出て上へ巻き上がる)。"""
    for side in (-1, 1):
        chain(g, [(side * 0.8, y + 0.4), (side * 2.8 * s, y + 1.0), (side * 3.8 * s, y + 2.6), (side * 3.4 * s, y + 4.2)],
              [1.2, 0.9, 0.6], mat, depth=[1.2, 0.9, 0.6])
        chain(g, [(side * 2.0 * s, y + 1.0), (side * 2.2 * s, y + 2.8)], 0.6, mat, depth=0.6)


def feather_wings(g, y, mat, s=1.0):
    """上へ反る羽の鍔(羽を 4 枚ずつ、外ほど長く上へ)。"""
    for side in (-1, 1):
        g.box('item', (side * 0.8 - (0 if side > 0 else 2.6 * s), y, -0.6), (2.6 * s, 1.4, 1.2), mat)
        for k, (dx, ln, a) in enumerate(((1.6, 2.2, 70), (2.5, 3.0, 58), (3.3, 3.6, 46), (4.0, 3.8, 34))):
            x0 = side * (0.6 + dx * s)
            ang = a if side > 0 else 180 - a
            g.box('item', (x0, y + 0.4, -0.4 + 0.05 * k), (ln * s, 0.9, 0.8 - 0.1 * k), mat, rot=(0, 0, ang), pivot=(x0, y + 0.85, 0))


def sun(g, x, y, r, mat='saint_gold', gem_mat='gem_green', rays=8, z=0.0):
    """日輪: 丸い板(2 枚を 45 度ずらす)と光の筋と、真ん中の宝石。"""
    g.box('item', (x - r, y - r, z - 0.5), (2 * r, 2 * r, 1.0), mat)
    g.box('item', (x - r, y - r, z - 0.5), (2 * r, 2 * r, 1.0), mat, rot=(0, 0, 45), pivot=(x, y, z))
    for i in range(rays):
        a = 360.0 * i / rays + 22.5
        ln = r * (0.9 if i % 2 else 0.6)
        g.box('item', (x + r * 0.9, y - 0.25, z - 0.3), (ln, 0.5, 0.6), mat, rot=(0, 0, a), pivot=(x, y, z))
    g.box('item', (x - r * 0.45, y - r * 0.45, z - 0.7), (r * 0.9, r * 0.9, 1.4), gem_mat, glow=True)


def rings(g, y0, y1, every, mat, r=0.82):
    y = y0
    while y < y1:
        g.box('item', (-r, y, -r), (2 * r, 0.7, 2 * r), mat)
        y += every


# ------------------------------------------------------------------ 緋炎の魔導
def ember_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    g.box('item', (-1.0, 0.0, -1.0), (2.0, 1.2, 2.0), 'mage_gold')
    gem(g, 0, 2.0, 1.7, 'gem_green')
    g.box('item', (-0.9, 2.9, -0.9), (1.8, 0.6, 1.8), 'mage_gold')
    y = 3.5
    g.box('item', (-0.75, y, -0.75), (1.5, 5.5, 1.5), 'mage_red', pattern=G.wrap)
    g.box('item', (-0.85, y + 2.5, -0.85), (1.7, 0.5, 1.7), 'mage_gold')
    y += 5.5
    g.box('item', (-1.6, y, -1.1), (3.2, 1.8, 2.2), 'mage_gold')
    g.box('item', (-0.7, y + 0.4, -1.3), (1.4, 1.0, 0.3), 'gem_green', glow=True)
    flame_wings(g, y, 'mage_gold', 0.9)
    y += 1.8
    segs = ((3.4, 2.5), (3.8, 3), (3.6, 3, 0.15), (3.4, 3, -0.1), (3.0, 3, 0.1), (2.6, 2.5), (1.8, 2), (1.0, 1.5))
    GG.blade(g, L, y, segs, mat='steel', core='gem_fire', glow_core=True)
    return g


def ember_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    g.box('item', (-0.6, 0, -0.6), (1.2, 1.4, 1.2), 'mage_gold')
    shaft = 34
    g.box('item', (-0.55, 1.4, -0.55), (1.1, shaft, 1.1), 'wood_dark', pattern=G.bands)
    g.box('item', (-0.7, 1.4 + shaft * 0.42, -0.7), (1.4, 5, 1.4), 'mage_red', pattern=G.wrap)
    rings(g, 1.4 + shaft * 0.15, 1.4 + shaft * 0.4, 4, 'mage_gold', 0.68)
    y = 1.4 + shaft
    g.box('item', (-1.1, y, -1.1), (2.2, 2.2, 2.2), 'mage_gold')
    g.box('item', (-0.6, y + 0.6, -1.25), (1.2, 1.0, 0.3), 'gem_green', glow=True)
    # 赤い飾り紐(下へ垂れる)
    chain(g, [(1.1, y + 0.6), (2.0, y - 1.6), (1.6, y - 4.6)], [0.6, 0.5], 'mage_red', depth=0.5)
    chain(g, [(-1.1, y + 0.6), (-1.9, y - 2.0), (-1.5, y - 4.0)], [0.6, 0.5], 'mage_wine', depth=0.5)
    y += 2.2
    flame_wings(g, y - 0.6, 'mage_gold', 0.7)
    segs = ((1.6, 1.2), (3.0, 2), (3.4, 2, 0.25), (3.0, 2, -0.2), (2.4, 2, 0.15), (1.6, 1.6), (0.8, 1.2))
    GG.blade(g, L, y, segs, mat='steel', core='gem_fire', glow_core=True)
    return g


def ember_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    gem(g, 0, 0.9, 1.3, 'gem_green')
    g.box('item', (-0.8, 1.5, -0.8), (1.6, 0.6, 1.6), 'mage_gold')
    y = 2.1
    g.box('item', (-0.65, y, -0.65), (1.3, 4.0, 1.3), 'mage_red', pattern=G.wrap)
    y += 4.0
    g.box('item', (-1.3, y, -0.9), (2.6, 1.2, 1.8), 'mage_gold')
    for side in (-1, 1):
        chain(g, [(side * 1.1, y + 0.5), (side * 2.4, y + 1.6), (side * 2.4, y + 2.8)], [0.8, 0.5], 'mage_gold', depth=[0.8, 0.5])
    y += 1.2
    segs = ((2.6, 2), (2.6, 2, 0.2), (2.2, 2, 0.45), (1.6, 1.6, 0.7), (0.8, 1.2, 0.95))
    GG.blade(g, L, y, segs, mat='steel', core='gem_fire', glow_core=True)
    return g


def ember_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    g.box('item', (-0.9, 0, -0.9), (1.8, 1.4, 1.8), 'mage_gold')
    length = 30
    g.box('item', (-0.7, 1.4, -0.7), (1.4, length, 1.4), 'wood_dark', pattern=G.bands)
    g.box('item', (-0.82, 1.4 + length * 0.36, -0.82), (1.64, 5, 1.64), 'mage_red', pattern=G.wrap)
    for f in (0.1, 0.33, 0.55, 0.92):
        g.box('item', (-0.88, 1.4 + length * f, -0.88), (1.76, 0.8, 1.76), 'mage_gold')
    y = 1.4 + length
    # 杖頭: 金の爪の籠(左右と前後から上へ巻く)に、光る緑の宝石。上に浮く小さな金の菱
    g.box('item', (-1.3, y, -1.3), (2.6, 1.6, 2.6), 'mage_gold')
    for side in (-1, 1):
        chain(g, [(side * 1.0, y + 1.2), (side * 2.8, y + 3.2), (side * 2.9, y + 6.0), (side * 1.6, y + 7.6)], [1.0, 0.8, 0.6], 'mage_gold',
              depth=[1.0, 0.8, 0.6])
        g.box('item', (-0.45, y + 1.2, side * 1.0 - 0.45), (0.9, 5.4, 0.9), 'mage_gold', rot=(-14 * side, 0, 0), pivot=(0, y + 1.2, side * 1.0))
    gem(g, 0, y + 4.6, 3.0, 'gem_green')
    g.box('item', (-0.6, y + 9.0, -0.6), (1.2, 1.2, 1.2), 'mage_gold', rot=(0, 0, 45), pivot=(0, y + 9.6, 0))
    chain(g, [(0.9, y - 0.2), (2.0, y - 2.6), (1.6, y - 5.4)], [0.6, 0.5], 'mage_red', depth=0.5)
    return g


# ------------------------------------------------------------------ 白金の祈り
def saint_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    sun(g, 0, 1.6, 1.5, rays=8)
    y = 3.3
    g.box('item', (-0.75, y, -0.75), (1.5, 5.6, 1.5), 'saint_white', pattern=G.wrap)
    for f in (0.0, 2.6, 5.0):
        g.box('item', (-0.85, y + f, -0.85), (1.7, 0.5, 1.7), 'saint_gold')
    y += 5.6
    g.box('item', (-1.4, y, -1.2), (2.8, 2.0, 2.4), 'saint_gold')
    g.box('item', (-0.6, y + 0.5, -1.4), (1.2, 1.0, 0.3), 'gem_green', glow=True)
    feather_wings(g, y, 'saint_gold', 0.9)
    y += 2.0
    segs = ((3.6, 3), (3.6, 4), (3.4, 4), (3.2, 4), (2.8, 3), (2.0, 2), (1.0, 1.5))
    GG.blade(g, L, y, segs, mat='steel', core='saint_gold')
    return g


def saint_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    g.box('item', (-0.6, 0, -0.6), (1.2, 1.4, 1.2), 'saint_gold')
    shaft = 34
    g.box('item', (-0.55, 1.4, -0.55), (1.1, shaft, 1.1), 'wood_pale', pattern=G.bands)
    rings(g, 1.4 + shaft * 0.3, 1.4 + shaft * 0.62, 3.5, 'saint_gold', 0.66)
    y = 1.4 + shaft
    sun(g, 0, y + 1.6, 1.6, rays=8)
    y += 3.0
    segs = ((1.4, 1.4), (2.8, 2.5), (3.0, 2.5), (2.6, 2.5), (1.8, 2), (0.9, 1.5))
    GG.blade(g, L, y, segs, mat='steel', core='saint_gold')
    return g


def saint_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    sun(g, 0, 1.1, 1.0, rays=6)
    y = 2.2
    g.box('item', (-0.65, y, -0.65), (1.3, 3.8, 1.3), 'saint_white', pattern=G.wrap)
    y += 3.8
    g.box('item', (-1.0, y, -0.9), (2.0, 1.2, 1.8), 'saint_gold')
    feather_wings(g, y, 'saint_gold', 0.55)
    y += 1.2
    segs = ((2.6, 2.5), (2.4, 2.5), (1.8, 2), (0.9, 1.4))
    GG.blade(g, L, y, segs, mat='steel', core='saint_gold')
    return g


def saint_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    g.box('item', (-0.9, 0, -0.9), (1.8, 1.4, 1.8), 'saint_gold')
    length = 30
    g.box('item', (-0.7, 1.4, -0.7), (1.4, length, 1.4), 'wood_pale', pattern=G.bands)
    g.box('item', (-0.82, 1.4 + length * 0.4, -0.82), (1.64, 4.5, 1.64), 'saint_white', pattern=G.wrap)
    for f in (0.08, 0.38, 0.58, 0.94):
        g.box('item', (-0.86, 1.4 + length * f, -0.86), (1.72, 0.7, 1.72), 'saint_gold')
    y = 1.4 + length
    # 杖頭: 金の輪(16 の節)・輪の下の小さな羽・輪の中の日輪と宝石
    g.box('item', (-1.1, y, -1.1), (2.2, 1.6, 2.2), 'saint_gold')
    feather_wings(g, y, 'saint_gold', 0.6)
    cy, r = y + 5.4, 3.6
    n = 16
    for i in range(n):
        a = 2 * math.pi * i / n
        a2 = 2 * math.pi * (i + 1) / n
        chain(g, [(math.cos(a) * r, cy + math.sin(a) * r), (math.cos(a2) * r, cy + math.sin(a2) * r)], 0.8, 'saint_gold', depth=0.9)
    sun(g, 0, cy, 1.5, rays=8)
    for side in (-1, 1):
        chain(g, [(side * 0.0, cy + r), (side * 0.0, cy + r + 1.6)], 0.6, 'saint_gold', depth=0.6)
    gem(g, 0, cy + r + 2.6, 1.2, 'gem_green')
    return g


# ------------------------------------------------------------------ 紫晶の騎士
def amethyst_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    shard(g, 0, 0.0, 2.6, 1.4, 180)
    shard(g, 0.5, 0.4, 1.8, 0.9, 150)
    g.box('item', (-1.0, 0.0, -1.0), (2.0, 1.0, 2.0), 'lilac')
    y = 1.0
    g.box('item', (-0.75, y, -0.75), (1.5, 6.0, 1.5), 'plum_leather', pattern=G.wrap)
    rings(g, y + 0.4, y + 6.0, 2.6, 'lilac', 0.85)
    y += 6.0
    g.box('item', (-1.6, y, -1.2), (3.2, 1.8, 2.4), 'shard_dark')
    g.box('item', (-1.75, y + 0.6, -1.3), (3.5, 0.6, 2.6), 'lilac')
    for side in (-1, 1):
        shard(g, side * 1.6, y + 0.6, 3.0, 1.0, -side * 55)
        shard(g, side * 1.2, y + 1.2, 2.0, 0.7, -side * 25)
    y += 1.8
    segs = ((3.4, 3), (3.4, 4), (3.2, 4), (3.0, 4), (2.6, 3), (1.8, 2), (0.9, 1.5))
    tip = GG.blade(g, L, y, segs, mat='shard_steel', core='gem_purple', glow_core=True)
    shard(g, 1.6, y + 9.0, 2.6, 0.8, -60)
    shard(g, -1.6, y + 14.0, 2.0, 0.7, 60)
    return g


def amethyst_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shard(g, 0, 0.0, 2.4, 1.2, 180)
    g.box('item', (-0.7, 0, -0.7), (1.4, 1.2, 1.4), 'lilac')
    shaft = 33
    g.box('item', (-0.55, 1.2, -0.55), (1.1, shaft, 1.1), 'plum_wood', pattern=G.bands)
    rings(g, 1.2 + shaft * 0.2, 1.2 + shaft * 0.9, 5, 'lilac', 0.66)
    y = 1.2 + shaft
    g.box('item', (-1.2, y, -1.2), (2.4, 2.4, 2.4), 'shard_dark')
    g.box('item', (-0.6, y + 0.7, -1.35), (1.2, 1.0, 0.3), 'gem_purple', glow=True)
    y += 2.4
    # 薙刀の形の穂先(片側へ反る)と、背の結晶
    segs = ((2.0, 2), (3.0, 2.5, 0.3), (3.2, 2.5, 0.7), (2.8, 2.5, 1.1), (2.0, 2, 1.5), (1.0, 1.5, 1.8))
    GG.blade(g, L, y, segs, mat='shard_steel', core='gem_purple', glow_core=True)
    shard(g, -1.3, y + 1.0, 3.0, 1.0, 35)
    shard(g, -1.0, y + 3.5, 2.2, 0.7, 25)
    return g


def amethyst_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    g.box('item', (-0.9, 0, -0.9), (1.8, 1.2, 1.8), 'lilac')
    y = 1.2
    g.box('item', (-0.65, y, -0.65), (1.3, 4.0, 1.3), 'plum_leather', pattern=G.wrap)
    y += 4.0
    g.box('item', (-1.3, y, -0.9), (2.6, 1.2, 1.8), 'shard_dark')
    y += 1.2
    # 刃そのものが結晶(真ん中の太い 1 本と、脇の 2 本)
    g.box('item', (-1.1, y, -0.6), (2.2, 6.5, 1.2), 'gem_purple', glow=True, pattern=facets)
    g.box('item', (-0.75, y + 6.5, -0.45), (1.5, 2.0, 0.9), 'gem_purple', glow=True)
    g.box('item', (-0.35, y + 8.5, -0.3), (0.7, 1.3, 0.6), 'gem_purple', glow=True)
    shard(g, 1.0, y, 3.0, 0.8, -28)
    shard(g, -1.0, y, 2.4, 0.7, 28)
    return g


def amethyst_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    shard(g, 0, 0.0, 2.0, 1.2, 180)
    g.box('item', (-0.9, 0, -0.9), (1.8, 1.2, 1.8), 'lilac')
    length = 30
    g.box('item', (-0.7, 1.2, -0.7), (1.4, length, 1.4), 'plum_wood', pattern=G.bands)
    g.box('item', (-0.82, 1.2 + length * 0.38, -0.82), (1.64, 5, 1.64), 'plum_leather', pattern=G.wrap)
    rings(g, 1.2 + length * 0.1, 1.2 + length, 5.5, 'lilac', 0.86)
    y = 1.2 + length
    # 杖頭: 暗い鋼の台と 4 本の爪、その上に浮く大きな結晶と、脇に浮く小さな結晶 2 つ
    g.box('item', (-1.6, y, -1.6), (3.2, 2.0, 3.2), 'shard_dark', pattern=border(rgb('lilac'), top=True))
    for sx, sz in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        g.box('item', (sx * 1.3 - 0.35, y + 1.8, sz * 1.3 - 0.35), (0.7, 1.8, 0.7), 'lilac', rot=(-sz * 15, 0, sx * 15), pivot=(sx * 1.3, y + 1.8, sz * 1.3))
    cy = y + 6.5
    g.box('item', (-1.5, cy - 2.2, -1.5), (3.0, 4.4, 3.0), 'gem_purple', rot=(0, 45, 0), pivot=(0, cy, 0), glow=True, pattern=facets)
    g.box('item', (-1.0, cy + 2.2, -1.0), (2.0, 1.8, 2.0), 'gem_purple', rot=(0, 45, 0), pivot=(0, cy, 0), glow=True)
    g.box('item', (-0.6, cy - 3.4, -0.6), (1.2, 1.2, 1.2), 'gem_purple', rot=(0, 45, 0), pivot=(0, cy, 0), glow=True)
    gem(g, 3.2, cy + 1.6, 1.1, 'gem_purple')
    gem(g, -3.0, cy - 0.8, 0.9, 'gem_purple')
    return g


MAKERS = {
    'ember': dict(sword=ember_sword, spear=ember_spear, dagger=ember_dagger, staff=ember_staff),
    'saint': dict(sword=saint_sword, spear=saint_spear, dagger=saint_dagger, staff=saint_staff),
    'amethyst': dict(sword=amethyst_sword, spear=amethyst_spear, dagger=amethyst_dagger, staff=amethyst_staff),
}


def weapons(GG, L):
    if L.sample in PIECES:
        return {}
    return {k: MAKERS[L.sample][k](GG, L) for k in KINDS}


# ------------------------------------------------------------------ 確認の絵
def preview(GG, table):
    """見本ごとに 1 段: 防具を着た姿(前・斜め・後ろ)と武器 4 種。"""
    from geoshot import shot
    tmp = os.path.join(PREVIEW, '_gear_tmp')
    os.makedirs(tmp, exist_ok=True)
    cell = 300
    cols = 3 + len(KINDS)
    sheet = Image.new('RGB', (cell * cols, (cell + 20) * len(table)), (30, 30, 34))
    dr = ImageDraw.Draw(sheet)
    for r, L in enumerate(table):
        man = GG.Armor(L.id)
        man.cubes = list(armor(GG, L).cubes)
        for bone, o, s, m in (('armorHead', (-4, 24, -4), (8, 8, 8), 'mannequin_skin'), ('armorBody', (-4, 12, -2), (8, 12, 4), 'mannequin'),
                              ('armorRightArm', (-8, 12, -2), (4, 12, 4), 'mannequin'), ('armorLeftArm', (4, 12, -2), (4, 12, 4), 'mannequin'),
                              ('armorRightLeg', (-3.9, 0, -2), (4, 12, 4), 'mannequin'), ('armorLeftLeg', (-0.1, 0, -2), (4, 12, 4), 'mannequin')):
            man.box(bone, o, s, m)
        for c in man.cubes:     # 描き手(geoshot)は x を裏返すので、回した箱の y・z の向きを合わせる(ゲームの形はそのまま)
            if c.rot:
                c.rot = (c.rot[0], -c.rot[1], -c.rot[2])
        geo, im, gl = G.build(man)
        gp = os.path.join(tmp, 'a.geo.json')
        json.dump(geo, open(gp, 'w'))
        im.save(os.path.join(tmp, 'a.png'))
        gl.save(os.path.join(tmp, 'a_g.png'))
        for j, yaw in enumerate((180, 215, 0)):
            shot(gp, os.path.join(tmp, 'a.png'), os.path.join(tmp, 'v.png'), yaw=yaw, pitch=10, size=cell,
                 glow_path=os.path.join(tmp, 'a_g.png'), bg=(44, 46, 52))
            sheet.paste(Image.open(os.path.join(tmp, 'v.png')).convert('RGB'), (cell * j, (cell + 20) * r + 20))
        ws = weapons(GG, L)
        for i, k in enumerate(KINDS):
            if k not in ws:
                continue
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
            sheet.paste(Image.open(os.path.join(tmp, 'v.png')).convert('RGB'), (cell * (3 + i), (cell + 20) * r + 20))
        dr.text((4, (cell + 20) * r + 4), '%s  (armor %d boxes)' % (L.id, len(man.cubes) - 6), fill=(230, 230, 230))
    out = os.path.join(PREVIEW, 'sample_gear.png')
    sheet.save(out)
    return out


# ================================================================== カジノの見た目だけの装備の候補(依頼者の指示 2026-11-26「カジノの見た目用の装備を作るから、それに追加してさらに考えて」)
# 上の 3 組に、カジノの主題の 5 組を足す。決まり(docs/notes/p4-casino.md の ⑤): 色は少なく(地 + 金か白 + 差し色)・遠目で分かる大きな形・
# 左右を崩す小物を 1 つ・顔を隠さない・珍しさは形の凝り方で。
#   dealer   配り手: 緑の目庇・白いシャツに黒いベスト・赤い袖留め・蝶ネクタイ。左胸に札を 1 枚。武器は札の刃・ルーレットの円盤の杖。
#   monarch  金貨の王: 紫のビロードの冠帽と金の冠・白い毛皮の肩掛け(黒い斑)・胸に金貨の鎖・金貨を重ねた肩当て。武器は金貨の鍔・王笏。
#   masque   夜会: 紺の二角帽(左のこめかみに白い半仮面を提げる)・星を散らした長い上着・左肩だけの赤い裏の短い外套。武器は細剣・三日月の矛。
#   dice     骰子の騎士: 白い板金に黒い目(面ごとに 1〜6)・赤い縁。肩当てが骰子そのもの。武器の柄頭も骰子、杖の上に大きな骰子が浮く。
#   jester   紅黒の道化: 赤と黒の菱の衣・金の襞襟・角が 2 本垂れて先に金の鈴の帽子。脚は右が赤・左が黒。先の巻いた靴。武器は菱の刃・鈴の笏。

G.MATS.update({
    'dealer_green': ((44, 132, 84), 'cloth'),
    'shirt_white': ((232, 234, 238), 'cloth'),     # 白は少し青み寄りに(暗い面が黄緑に濁らないように)
    'vest_black': ((40, 38, 46), 'cloth'),
    'garter_red': ((178, 36, 46), 'cloth'),
    'casino_gold': ((228, 184, 84), 'metal'),
    'card_face': ((244, 240, 230), 'bone'),
    'royal_purple': ((98, 52, 134), 'cloth'),
    'ermine': ((238, 234, 224), 'fur'),
    'ruby': ((214, 44, 58), 'gem'),
    'night_navy': ((38, 48, 96), 'cloth'),
    'masque_silver': ((198, 202, 214), 'metal'),
    'lining_red': ((160, 32, 48), 'cloth'),
    'dice_white': ((234, 234, 240), 'metal'),
    'dice_red': ((180, 40, 50), 'metal'),
    'pip_black': ((30, 28, 34), 'metal'),
    'jest_red': ((182, 38, 50), 'cloth'),
    'jest_black': ((38, 34, 44), 'cloth'),
})

CASINO = {
    'dealer': dict(region='riefe', bow='recurve',
                   mats=dict(metal='casino_gold', metal2='vest_black', trim='casino_gold', leather='vest_black', leather2='leather_dark',
                             cloth='shirt_white', wood='wood_dark', gem='gem_green')),
    'monarch': dict(region='riefe', bow='long',
                    mats=dict(metal='casino_gold', metal2='royal_purple', trim='casino_gold', leather='royal_purple', leather2='leather_dark',
                              cloth='royal_purple', wood='wood_dark', gem='gem_fire')),
    'masque': dict(region='riefe', bow='recurve',
                   mats=dict(metal='masque_silver', metal2='night_navy', trim='masque_silver', leather='leather_dark', leather2='leather_dark',
                             cloth='night_navy', wood='wood_dark', gem='gem_blue')),
    'dice': dict(region='riefe', bow='long',
                 mats=dict(metal='dice_white', metal2='dice_red', trim='dice_red', leather='leather_dark', leather2='leather_dark',
                           cloth='dice_red', wood='wood_dark', gem='gem_fire')),
    'jester': dict(region='riefe', bow='recurve',
                   mats=dict(metal='casino_gold', metal2='jest_black', trim='casino_gold', leather='jest_black', leather2='jest_red',
                             cloth='jest_red', wood='wood_dark', gem='gem_fire')),
}
SAMPLES.update(CASINO)
NAMES.update({'sample_dealer': ('配り手', '配り手'), 'sample_monarch': ('金貨の王', '金貨の王'),
              'sample_masque': ('夜会', '夜会'), 'sample_dice': ('骰子', '骰子'), 'sample_jester': ('紅黒', '紅黒')})


# ------------------------------------------------------------------ 模様(カジノ)
def pips_face(f, x, y, w, h):
    """骰子の目: 面ごとに 1〜6(前 1・後ろ 6・右 3・左 4・上 5・下 2)。小さな面は省く。"""
    n = {'north': 1, 'south': 6, 'east': 3, 'west': 4, 'up': 5, 'down': 2}.get(f)
    if n is None or w < 4 or h < 4:
        return None
    gx = [round((w - 1) * k / 4) for k in (1, 2, 3)]
    gy = [round((h - 1) * k / 4) for k in (1, 2, 3)]
    spots = {1: [(1, 1)], 2: [(0, 0), (2, 2)], 3: [(0, 0), (1, 1), (2, 2)], 4: [(0, 0), (2, 0), (0, 2), (2, 2)],
             5: [(0, 0), (2, 0), (1, 1), (0, 2), (2, 2)], 6: [(0, 0), (2, 0), (0, 1), (2, 1), (0, 2), (2, 2)]}[n]
    for i, j in spots:
        if x == gx[i] and y == gy[j]:
            return rgb('pip_black', 1)
    return None


def harlequin(a_mat, b_mat):
    """菱の格子(2 色)。"""
    ca, cb = rgb(a_mat, 5), rgb(b_mat, 4)

    def p(f, x, y, w, h):
        if f not in G.SIDES:
            return None
        return ca if abs(x % 4 - 1.5) + abs(y % 4 - 1.5) < 2 else cb
    return p


def stars(color):
    def p(f, x, y, w, h):
        if f in G.SIDES and (x * 7 + y * 13) % 19 == 0:
            return color
        return None
    return p


def ermine(f, x, y, w, h):
    if (x * 5 + y * 3) % 11 == 0:
        return rgb('pip_black', 2)
    return None


def pinstripe(f, x, y, w, h):
    if f in G.SIDES and x % 3 == 1:
        return 1
    return None


def card_red(f, x, y, w, h):
    """札の表: 真ん中に赤い菱、縁は 1 画素明るく。"""
    if f in ('north', 'south'):
        cx, cy = (w - 1) / 2, (h - 1) / 2
        if abs(x - cx) + abs(y - cy) <= max(1, min(w, h) * 0.22):
            return rgb('garter_red', 6)
    return None


def coin_bands(f, x, y, w, h):
    """重ねた金貨: 横の面に 1 段ごとの縁。"""
    if f in G.SIDES and y % 2 == 1:
        return -2
    return None


# ------------------------------------------------------------------ 防具(カジノ)
def dealer_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    gold = 'casino_gold'
    # 頭: 緑の透ける目庇(前へ張り出す)と帯。右の耳に挟んだ札
    a.box(h, (-4.7, 29.6, -4.7), (9.4, 1.4, 9.4), 'vest_black')
    a.box(h, (-4.6, 29.4, -9.2), (9.2, 0.6, 4.6), 'dealer_green', rot=(-12, 0, 0), pivot=(0, 29.7, -4.6), glow=True)
    a.box(h, (-4.7, 29.2, -9.4), (9.4, 0.4, 0.4), 'vest_black', rot=(-12, 0, 0), pivot=(0, 29.7, -4.6))
    a.box(h, (-5.2, 26.0, -0.6), (0.4, 3.6, 2.6), 'card_face', rot=(0, 0, 12), pivot=(-5.0, 26.0, 0.7), pattern=card_red)
    # 胴: 白いシャツ・黒いベスト(前に金のボタン)・赤い蝶ネクタイ・左胸の札・金の鎖
    a.box(b, (-4.5, 12, -2.5), (9, 12, 5), 'shirt_white')
    a.box(b, (-4.7, 12.4, -2.75), (9.4, 9.2, 5.5), 'vest_black', pattern=pinstripe)
    a.box(b, (-1.2, 18.0, -2.9), (2.4, 4.0, 0.3), 'shirt_white')
    for yy in (13.6, 15.4, 17.2):
        a.box(b, (-0.4, yy, -3.0), (0.8, 0.8, 0.3), gold)
    a.box(b, (-1.6, 21.6, -3.0), (3.2, 1.4, 0.6), 'garter_red')
    a.box(b, (-0.5, 21.7, -3.2), (1.0, 1.2, 0.4), 'garter_red', step=-1)
    a.box(b, (1.6, 18.6, -3.15), (1.6, 2.4, 0.3), 'card_face', rot=(0, 0, -10), pivot=(2.4, 18.6, -3.0), pattern=card_red)
    a.box(b, (-3.8, 15.2, -3.0), (3.6, 0.5, 0.3), gold, rot=(0, 0, -16), pivot=(-0.2, 15.4, -3.0))
    # 腕: 白い袖・赤い袖留め・黒い手首
    a.pair(R, (-8.5, 12.0, -2.5), (5.0, 12.0, 5.0), 'shirt_white')
    a.pair(R, (-8.7, 17.6, -2.7), (5.4, 1.2, 5.4), 'garter_red')
    a.pair(R, (-8.6, 12.0, -2.6), (5.2, 1.6, 5.2), 'vest_black')
    # 脚と靴: 黒い細縞のズボン(外に赤い線)・黒い革靴に白い脚絆
    a.pair(RL, (-4.2, 3.0, -2.2), (4.2, 9.0, 4.4), 'vest_black', pattern=pinstripe)
    a.pair(RL, (-4.35, 3.0, -0.4), (0.3, 9.0, 0.8), 'garter_red')
    a.pair(RB, (-4.3, 0, -2.8), (4.3, 1.8, 5.1), 'vest_black')
    a.pair(RB, (-4.4, 1.8, -2.5), (4.5, 2.4, 4.8), 'shirt_white')
    return a


def monarch_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    gold, purple = 'casino_gold', 'royal_purple'
    # 冠: 紫のビロードの帽(頭頂がふくらむ)・毛皮の縁・金の輪と 8 つの山・前に赤い宝石・頂に金の十字の玉
    a.box(h, (-4.8, 31.4, -4.8), (9.6, 1.6, 9.6), 'ermine', pattern=ermine)
    a.box(h, (-4.3, 33.0, -4.3), (8.6, 3.2, 8.6), purple)
    a.box(h, (-3.2, 36.2, -3.2), (6.4, 1.0, 6.4), purple)
    a.box(h, (-4.6, 32.9, -4.6), (9.2, 1.4, 9.2), gold)
    for i in range(8):
        ang = i * 45
        a.box(h, (-0.6, 34.3, -5.0), (1.2, 2.4 if i % 2 == 0 else 1.6, 0.8), gold, rot=(0, ang, 0), pivot=(0, 34.3, 0))
    a.box(h, (-0.8, 33.1, -5.0), (1.6, 1.0, 0.5), 'ruby', glow=True)
    a.box(h, (-0.8, 37.2, -0.8), (1.6, 1.6, 1.6), gold)
    a.box(h, (-0.25, 38.8, -0.25), (0.5, 1.6, 0.5), gold)
    a.box(h, (-0.8, 39.4, -0.25), (1.6, 0.5, 0.5), gold)
    # 胴: 紫の衣・白い毛皮の肩掛け(黒い斑)・胸に金貨の鎖・帯
    a.box(b, (-4.6, 12, -2.6), (9.2, 12, 5.2), purple, pattern=border(rgb(gold), bottom=False, left=True, right=True))
    a.box(b, (-5.4, 20.0, -3.2), (10.8, 4.4, 6.4), 'ermine', pattern=ermine)
    a.box(b, (-4.6, 7.0, 2.7), (9.2, 13.5, 0.6), purple, pattern=border(rgb(gold)))
    for i, (xx, yy) in enumerate(((-3.0, 19.2), (-1.6, 18.2), (0.0, 17.8), (1.6, 18.2), (3.0, 19.2))):
        a.box(b, (xx - 0.7, yy - 0.7, -3.4), (1.4, 1.4, 0.4), gold, rot=(0, 0, 45), pivot=(xx, yy, -3.2))
    a.box(b, (-1.0, 16.2, -3.5), (2.0, 2.0, 0.5), 'ruby', rot=(0, 0, 45), pivot=(0, 17.2, -3.25), glow=True)
    a.box(b, (-4.8, 12.3, -2.8), (9.6, 1.2, 5.6), gold)
    # 肩: 金貨を重ねた肩当て(3 枚)・紫の袖・毛皮の袖口
    for k in range(3):
        a.pair(R, (-9.4 + k * 0.3, 21.0 + k * 1.1, -2.8 + k * 0.3), (5.6 - k * 0.6, 1.0, 5.6 - k * 0.6), gold, pattern=coin_bands)
    a.pair(R, (-8.5, 14.0, -2.5), (5.0, 7.0, 5.0), purple)
    a.pair(R, (-8.7, 12.0, -2.7), (5.4, 2.0, 5.4), 'ermine', pattern=ermine)
    # 脚と靴: 紫の裾(金の縁)と金の靴
    a.pair(RL, (-4.3, 0.8, -2.5), (4.3, 11.2, 5.0), purple, pattern=border(rgb(gold)))
    a.pair(RB, (-4.3, 0, -2.7), (4.3, 2.6, 5.0), gold)
    a.pair(RB, (-4.1, 2.6, -2.5), (4.1, 1.2, 4.6), purple)
    return a


def masque_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    navy, silver, red = 'night_navy', 'masque_silver', 'lining_red'
    sc = rgb(silver)
    # 頭: 紺の二角帽(左右に張り出す・銀の縁)・左のこめかみに白い半仮面・銀の羽根
    a.box(h, (-4.4, 31.6, -4.4), (8.8, 2.6, 8.8), navy)
    a.box(h, (-7.0, 32.0, -1.6), (14.0, 3.6, 3.2), navy, pattern=border(sc, bottom=False, top=True))
    a.box(h, (-6.0, 35.4, -1.2), (12.0, 1.0, 2.4), navy)
    a.box(h, (-1.0, 33.0, -1.9), (2.0, 2.0, 0.4), silver)
    a.box(h, (-0.5, 33.5, -2.1), (1.0, 1.0, 0.3), 'gem_blue', glow=True)
    a.box(h, (2.0, 34.6, -0.8), (0.8, 5.0, 1.6), 'masque_silver', rot=(0, 0, -25), pivot=(2.4, 34.6, 0))
    a.box(h, (4.7, 26.4, -4.0), (0.5, 2.4, 4.2), 'card_face', rot=(0, -20, 18), pivot=(4.9, 27.6, -1.9))
    a.box(h, (4.8, 27.1, -3.4), (0.6, 0.8, 1.0), 'vest_black', rot=(0, -20, 18), pivot=(4.9, 27.6, -1.9))
    a.box(h, (4.8, 27.1, -1.6), (0.6, 0.8, 1.0), 'vest_black', rot=(0, -20, 18), pivot=(4.9, 27.6, -1.9))
    # 胴: 星を散らした紺の上着・銀の高い襟と飾り緒・左肩だけの赤い裏の短い外套
    a.box(b, (-4.6, 12, -2.6), (9.2, 12, 5.2), navy, pattern=stars(sc))
    a.box(b, (-4.8, 22.2, -2.8), (9.6, 2.6, 5.6), silver)
    a.box(b, (-0.3, 12.2, -2.85), (0.6, 10.0, 0.3), silver)
    for yy in (19.6, 17.6):
        a.box(b, (-2.6, yy, -2.9), (5.2, 0.5, 0.3), silver)
    a.box(b, (-4.6, 4.0, 2.4), (9.2, 8.6, 0.6), navy, pattern=stars(sc))
    a.box(b, (0.2, 13.0, 2.6), (5.2, 10.4, 0.8), navy, rot=(5, 0, -4), pivot=(2.8, 23.0, 2.8), pattern=border(rgb(red)))
    a.box('armorLeftArm', (3.6, 19.0, -2.9), (5.4, 5.4, 5.8), navy, pattern=border(rgb(red)))
    a.box('armorLeftArm', (3.8, 18.6, -2.7), (5.0, 0.6, 5.4), red)
    # 腕: 紺の袖・銀の袖口
    a.pair(R, (-8.5, 12.0, -2.5), (5.0, 12.0, 5.0), navy)
    a.pair(R, (-8.7, 12.0, -2.7), (5.4, 2.0, 5.4), silver)
    # 脚と靴: 紺の脚衣と黒い長靴(銀の留め金)
    a.pair(RL, (-4.2, 4.0, -2.2), (4.2, 8.0, 4.4), navy)
    a.pair(RB, (-4.3, 0, -2.6), (4.3, 6.0, 4.9), 'vest_black')
    a.pair(RB, (-4.4, 5.6, -2.7), (4.5, 1.0, 5.1), 'vest_black', step=1)
    a.pair(RB, (-2.8, 2.2, -2.85), (1.4, 1.2, 0.3), silver)
    return a


def dice_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    white, red = 'dice_white', 'dice_red'
    rc = rgb(red)
    # 兜: 骰子の形の兜(角を落とす・面ごとの目)・前は赤い縁の覗き穴
    a.box(h, (-5.0, 24.0, -5.0), (10, 10, 10), white, pattern=pips_face)
    for sx in (-1, 1):
        for sz in (-1, 1):
            a.box(h, (sx * 5.0 - 0.5, 24.0, sz * 5.0 - 0.5), (1.0, 10.0, 1.0), white, step=-1)
    a.box(h, (-4.2, 27.4, -5.3), (8.4, 1.6, 0.5), 'pip_black')
    a.box(h, (-4.4, 27.0, -5.4), (8.8, 0.4, 0.5), red)
    a.box(h, (-4.4, 29.0, -5.4), (8.8, 0.4, 0.5), red)
    # 胴: 白い板金・赤い前垂れ(目の模様)・赤い縁
    a.box(b, (-4.7, 12, -2.7), (9.4, 12, 5.4), white, pattern=border(rc, top=True))
    a.box(b, (-2.4, 8.0, -3.0), (4.8, 13.0, 0.4), red)
    a.box(b, (-1.6, 14.0, -3.2), (3.2, 3.2, 0.3), white, pattern=pips_face)
    # 肩当て: 骰子そのもの(右は 3 の面、左は 4 の面が外を向く)
    a.pair(R, (-10.0, 19.6, -2.8), (5.6, 5.6, 5.6), white, pattern=pips_face)
    a.pair(R, (-8.6, 12.0, -2.6), (5.2, 4.0, 5.2), white, pattern=border(rc, top=True))
    a.pair(R, (-8.4, 16.0, -2.4), (4.8, 3.6, 4.8), red)
    # 脚と靴: 白い腿当て(赤い縁)と白い鉄靴(赤い爪先)
    a.pair(RL, (-4.4, 5.0, -2.6), (4.4, 7.0, 5.2), white, pattern=border(rc))
    a.pair(RB, (-4.3, 0, -2.8), (4.3, 4.0, 5.1), white)
    a.pair(RB, (-4.1, 0, -3.2), (3.9, 1.2, 0.6), red)
    return a


def jester_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    red, black, gold = 'jest_red', 'jest_black', 'casino_gold'
    # 帽子: 赤と黒の半分ずつの帽・左右へ出て垂れる 2 本の角・先に金の鈴
    a.box(h, (-4.6, 30.4, -4.6), (4.6, 3.2, 9.2), red)
    a.box(h, (0.0, 30.4, -4.6), (4.6, 3.2, 9.2), black)
    a.box(h, (-4.8, 30.0, -4.8), (9.6, 1.0, 9.6), gold)
    for side, mat in ((-1, red), (1, black)):
        pts = [(side * 2.0, 33.0), (side * 5.0, 36.0), (side * 8.0, 35.5), (side * 9.6, 32.0)]
        for (x0, y0), (x1, y1), t in zip(pts, pts[1:], (2.6, 2.0, 1.5)):
            dx, dy = x1 - x0, y1 - y0
            ln = math.hypot(dx, dy)
            ang = math.degrees(math.atan2(dy, dx))
            a.box(h, (x0, y0 - t / 2, -t / 2), (ln + t * 0.4, t, t), mat, rot=(0, 0, ang), pivot=(x0, y0, 0))
        a.box(h, (side * 9.6 - 0.8, 30.4, -0.8), (1.6, 1.6, 1.6), gold, glow=True)
    # 胴: 菱の衣・金の襞襟(2 段)・前の金の玉
    a.box(b, (-4.6, 12, -2.6), (9.2, 12, 5.2), red, pattern=harlequin('jest_red', 'jest_black'))
    a.box(b, (-5.6, 22.4, -3.6), (11.2, 1.4, 7.2), gold, pattern=G.bands)
    a.box(b, (-5.0, 21.4, -3.2), (10.0, 1.2, 6.4), 'shirt_white')
    for yy in (19.0, 16.6, 14.2):
        a.box(b, (-0.6, yy, -3.0), (1.2, 1.2, 0.6), gold)
    a.box(b, (-4.8, 12.2, -2.8), (9.6, 1.0, 5.6), black)
    # 腕: 右は赤・左は黒の袖、金の鈴の袖口
    a.box(R, (-8.5, 12.0, -2.5), (5.0, 12.0, 5.0), red, pattern=harlequin('jest_red', 'jest_black'))
    a.box('armorLeftArm', (3.5, 12.0, -2.5), (5.0, 12.0, 5.0), black, pattern=harlequin('jest_black', 'jest_red'))
    a.pair(R, (-8.8, 12.0, -2.8), (5.6, 1.4, 5.6), gold, pattern=G.bands)
    # 脚: 右が赤・左が黒
    a.box(RL, (-4.2, 1.0, -2.2), (4.2, 11.0, 4.4), red)
    a.box('armorLeftLeg', (0.0, 1.0, -2.2), (4.2, 11.0, 4.4), black)
    # 靴: 先が上へ巻く靴と金の鈴
    a.pair(RB, (-4.3, 0, -2.6), (4.3, 2.4, 4.9), black)
    a.pair(RB, (-3.4, 0.4, -4.6), (2.4, 1.4, 2.2), black)
    a.pair(RB, (-3.0, 1.6, -5.6), (1.6, 1.6, 1.4), black, rot=(30, 0, 0), pivot=(-2.2, 1.6, -4.6))
    a.pair(RB, (-2.7, 3.0, -5.9), (1.0, 1.0, 1.0), gold, glow=True)
    return a


ARMOR.update({'dealer': dealer_armor, 'monarch': monarch_armor, 'masque': masque_armor, 'dice': dice_armor, 'jester': jester_armor})


# ------------------------------------------------------------------ 武器の部品(カジノ)
def roulette(g, x, y, r, z=0.0, n=12):
    """ルーレットの円盤(赤と黒の扇・金の縁・真ん中の金の軸と白い玉)。円盤は刃の面(x-y)に立つ。"""
    for i in range(n):
        ang = 360.0 * i / n
        g.box('item', (x, y - r * 0.27, z - 0.35), (r, r * 0.54, 0.7), 'garter_red' if i % 2 == 0 else 'pip_black', rot=(0, 0, ang), pivot=(x, y, z))
    m = 16
    for i in range(m):
        a0, a1 = 2 * math.pi * i / m, 2 * math.pi * (i + 1) / m
        chain(g, [(x + math.cos(a0) * r, y + math.sin(a0) * r), (x + math.cos(a1) * r, y + math.sin(a1) * r)], 0.7, 'casino_gold', depth=1.0, z=z)
    g.box('item', (x - 0.6, y - 0.6, z - 0.7), (1.2, 1.2, 1.4), 'casino_gold')
    g.box('item', (x + r * 0.55 - 0.4, y - 0.4, z - 0.75), (0.8, 0.8, 0.8), 'card_face')


def die(g, x, y, s, z=0.0, rot=(20, 30, 0)):
    g.box('item', (x - s / 2, y - s / 2, z - s / 2), (s, s, s), 'dice_white', rot=rot, pivot=(x, y, z), pattern=pips_face)


def coin(g, x, y, r, z=0.0):
    g.box('item', (x - r, y - r, z - 0.4), (2 * r, 2 * r, 0.8), 'casino_gold', pattern=border(rgb('casino_gold', 4), top=True, left=True, right=True))
    g.box('item', (x - r, y - r, z - 0.4), (2 * r, 2 * r, 0.8), 'casino_gold', rot=(0, 0, 45), pivot=(x, y, z))


def bell(g, x, y, s=1.2, z=0.0):
    g.box('item', (x - s / 2, y - s / 2, z - s / 2), (s, s, s), 'casino_gold', glow=True)
    g.box('item', (x - s * 0.2, y + s / 2, z - s * 0.2), (s * 0.4, s * 0.4, s * 0.4), 'casino_gold')


def plain_hilt(g, y, grip_mat, trim, length=5.5, pommel=None):
    """柄頭・握り(trim の輪 2 つ)。握りの上の y を返す。"""
    if pommel:
        y = pommel(y)
    g.box('item', (-0.75, y, -0.75), (1.5, length, 1.5), grip_mat, pattern=G.wrap)
    g.box('item', (-0.85, y, -0.85), (1.7, 0.5, 1.7), trim)
    g.box('item', (-0.85, y + length - 0.5, -0.85), (1.7, 0.5, 1.7), trim)
    return y + length


# 配り手
def dealer_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    y = plain_hilt(g, 0, 'vest_black', 'casino_gold', 5.5, pommel=lambda y: (g.box('item', (-1, y, -1), (2, 1.6, 2), 'casino_gold'), y + 1.6)[1])
    g.box('item', (-2.4, y, -0.8), (4.8, 1.2, 1.6), 'casino_gold')
    for side in (-1, 1):
        g.box('item', (side * 2.4 - 0.7, y - 0.2, -0.5), (1.4, 1.4, 1.0), 'garter_red', rot=(0, 0, 45), pivot=(side * 2.4, y + 0.5, 0))
    y += 1.2
    # 刃は札を縦に並べたように: 白い刃に赤い菱が 3 つ(札の縁は金)
    segs = ((3.2, 4), (3.2, 4), (3.2, 4), (3.0, 3), (2.4, 2.5), (1.4, 2))
    GG.blade(g, L, y, segs, mat='card_face', core='casino_gold')
    for k in range(3):
        cy = y + 2.5 + k * 4.5
        g.box('item', (-0.8, cy - 0.8, -0.75), (1.6, 1.6, 1.5), 'garter_red', rot=(0, 0, 45), pivot=(0, cy, 0))
    return g


def dealer_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 34
    g.box('item', (-0.55, 0, -0.55), (1.1, shaft, 1.1), 'vest_black', pattern=G.bands)
    rings(g, 4, shaft - 2, 6, 'casino_gold', 0.66)
    y = shaft
    roulette(g, 0, y + 2.6, 2.6, n=10)
    y += 5.0
    # 穂先: スペードの形(太い葉と、根元の左右の返し)
    segs = ((1.4, 1.0), (3.6, 2.0), (4.0, 2.0), (3.2, 2.0), (2.0, 2.0), (0.9, 1.5))
    GG.blade(g, L, y, segs, mat='vest_black', core='garter_red')
    for side in (-1, 1):
        g.box('item', (side * 1.6 - 0.6, y + 0.2, -0.4), (1.2, 1.6, 0.8), 'vest_black', rot=(0, 0, side * 30), pivot=(side * 1.6, y + 1.0, 0))
    return g


def dealer_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    y = plain_hilt(g, 0, 'vest_black', 'casino_gold', 4.0)
    g.box('item', (-1.4, y, -0.7), (2.8, 0.9, 1.4), 'casino_gold')
    y += 0.9
    # 刃 = 1 枚の札(白い板に赤い菱、先だけ尖る)
    g.box('item', (-1.6, y, -0.35), (3.2, 5.6, 0.7), 'card_face', pattern=card_red)
    g.box('item', (-1.0, y + 5.6, -0.3), (2.0, 1.4, 0.6), 'card_face')
    g.box('item', (-0.45, y + 7.0, -0.25), (0.9, 1.0, 0.5), 'card_face')
    g.box('item', (-1.7, y, -0.4), (0.3, 5.6, 0.8), 'casino_gold')
    g.box('item', (1.4, y, -0.4), (0.3, 5.6, 0.8), 'casino_gold')
    return g


def dealer_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    g.box('item', (-0.8, 0, -0.8), (1.6, 1.2, 1.6), 'casino_gold')
    length = 30
    g.box('item', (-0.65, 1.2, -0.65), (1.3, length, 1.3), 'vest_black', pattern=G.bands)
    g.box('item', (-0.8, 1.2 + length * 0.4, -0.8), (1.6, 4.5, 1.6), 'garter_red', pattern=G.wrap)
    rings(g, 1.2 + length * 0.1, 1.2 + length, 7, 'casino_gold', 0.8)
    y = 1.2 + length
    g.box('item', (-1.0, y, -1.0), (2.0, 1.2, 2.0), 'casino_gold')
    roulette(g, 0, y + 4.4, 3.6, n=12)
    g.box('item', (-0.4, y + 8.2, -0.4), (0.8, 1.6, 0.8), 'casino_gold')
    g.box('item', (-0.7, y + 9.6, -0.7), (1.4, 1.4, 1.4), 'card_face', rot=(0, 0, 45), pivot=(0, y + 10.3, 0))
    return g


# 金貨の王
def monarch_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    g.box('item', (-0.9, 0, -0.9), (1.8, 1.8, 1.8), 'ruby', rot=(0, 45, 0), pivot=(0, 0.9, 0), glow=True)
    y = 1.8
    g.box('item', (-0.75, y, -0.75), (1.5, 5.5, 1.5), 'royal_purple', pattern=G.wrap)
    rings(g, y, y + 5.5, 2.6, 'casino_gold', 0.85)
    y += 5.5
    coin(g, 0, y + 1.0, 2.6)
    g.box('item', (-3.6, y + 0.4, -0.6), (7.2, 1.2, 1.2), 'casino_gold')
    y += 2.4
    segs = ((3.4, 3), (3.4, 4), (3.2, 4), (3.0, 4), (2.6, 3), (1.8, 2), (1.0, 1.5))
    GG.blade(g, L, y, segs, mat='steel', core='casino_gold')
    return g


def monarch_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 34
    g.box('item', (-0.55, 0, -0.55), (1.1, shaft, 1.1), 'royal_purple', pattern=G.bands)
    rings(g, 2, shaft, 5, 'casino_gold', 0.68)
    y = shaft
    for k in range(4):
        g.box('item', (-1.4 + k * 0.15, y + k * 0.7, -1.4 + k * 0.15), (2.8 - k * 0.3, 0.7, 2.8 - k * 0.3), 'casino_gold', pattern=coin_bands)
    y += 2.8
    segs = ((1.6, 1.2), (3.0, 2.5), (3.2, 2.5), (2.8, 2.5), (1.8, 2), (0.8, 1.5))
    GG.blade(g, L, y, segs, mat='casino_gold', core='ruby', glow_core=True)
    return g


def monarch_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    coin(g, 0, 1.0, 1.0)
    y = 2.0
    g.box('item', (-0.65, y, -0.65), (1.3, 4.0, 1.3), 'royal_purple', pattern=G.wrap)
    y += 4.0
    g.box('item', (-1.6, y, -0.8), (3.2, 1.2, 1.6), 'casino_gold')
    g.box('item', (-0.5, y + 0.2, -0.95), (1.0, 0.8, 0.3), 'ruby', glow=True)
    y += 1.2
    GG.blade(g, L, y, ((2.6, 2.5), (2.4, 2.5), (1.8, 2), (0.9, 1.4)), mat='steel', core='casino_gold')
    return g


def monarch_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    g.box('item', (-0.9, 0, -0.9), (1.8, 1.4, 1.8), 'casino_gold')
    length = 28
    g.box('item', (-0.75, 1.4, -0.75), (1.5, length, 1.5), 'casino_gold', pattern=G.bands)
    g.box('item', (-0.85, 1.4 + length * 0.4, -0.85), (1.7, 4.5, 1.7), 'royal_purple', pattern=G.wrap)
    y = 1.4 + length
    # 王笏の頭: 金の台・赤い宝玉・宝玉を抱く金の冠・頂の十字。台から金貨が 2 枚提がる
    g.box('item', (-1.6, y, -1.6), (3.2, 1.2, 3.2), 'casino_gold')
    gem(g, 0, y + 3.4, 3.4, 'ruby')
    for i in range(6):
        g.box('item', (-0.4, y + 1.0, -2.0), (0.8, 3.6 if i % 2 == 0 else 2.6, 0.8), 'casino_gold', rot=(0, i * 60, 0), pivot=(0, y + 1.0, 0))
    g.box('item', (-0.3, y + 5.4, -0.3), (0.6, 2.6, 0.6), 'casino_gold')
    g.box('item', (-1.0, y + 6.6, -0.3), (2.0, 0.6, 0.6), 'casino_gold')
    for side in (-1, 1):
        chain(g, [(side * 1.4, y), (side * 2.0, y - 2.2)], 0.4, 'casino_gold', depth=0.4)
        coin(g, side * 2.0, y - 3.0, 0.9)
    return g


# 夜会
def masque_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    g.box('item', (-0.9, 0, -0.9), (1.8, 1.8, 1.8), 'masque_silver', rot=(0, 45, 0), pivot=(0, 0.9, 0))
    y = 1.8
    g.box('item', (-0.7, y, -0.7), (1.4, 5.2, 1.4), 'night_navy', pattern=G.wrap)
    y += 5.2
    # 細剣の籠の鍔: 銀の環が 2 本、手を囲う
    g.box('item', (-2.6, y, -0.5), (5.2, 0.9, 1.0), 'masque_silver')
    chain(g, [(-2.4, y + 0.4), (-2.9, y - 2.2), (-1.0, y - 5.0)], 0.6, 'masque_silver', depth=0.6)
    chain(g, [(2.4, y + 0.4), (3.0, y - 2.6), (0.9, y - 5.2)], 0.6, 'masque_silver', depth=0.6)
    g.box('item', (-0.9, y + 0.9, -0.9), (1.8, 0.8, 1.8), 'masque_silver')
    y += 1.7
    GG.blade(g, L, y, ((1.6, 5), (1.4, 6), (1.2, 6), (1.0, 4), (0.6, 2)), mat='steel')
    return g


def masque_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 34
    g.box('item', (-0.55, 0, -0.55), (1.1, shaft, 1.1), 'night_navy', pattern=G.bands)
    rings(g, 3, shaft, 6, 'masque_silver', 0.66)
    y = shaft
    g.box('item', (-1.0, y, -1.0), (2.0, 1.6, 2.0), 'masque_silver')
    y += 1.6
    # 三日月の矛: 真ん中の細い穂と、左右へ開く三日月
    GG.blade(g, L, y, ((1.4, 2), (1.6, 3), (1.4, 3), (0.8, 2)), mat='steel')
    n = 8
    r = 3.6
    pts = [(math.sin(math.pi * (i / n - 0.5)) * r * 1.1, y + 2.6 - math.cos(math.pi * (i / n - 0.5)) * r * 0.9) for i in range(n + 1)]
    chain(g, pts, [1.2, 1.0, 0.9, 0.8, 0.8, 0.9, 1.0, 1.2], 'masque_silver', depth=0.8)
    g.box('item', (-0.5, y + 5.0, -0.5), (1.0, 1.0, 1.0), 'gem_blue', rot=(0, 0, 45), pivot=(0, y + 5.5, 0), glow=True)
    return g


def masque_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    g.box('item', (-0.8, 0, -0.8), (1.6, 1.4, 1.6), 'masque_silver')
    y = 1.4
    g.box('item', (-0.6, y, -0.6), (1.2, 4.2, 1.2), 'night_navy', pattern=G.wrap)
    y += 4.2
    g.box('item', (-2.0, y, -0.5), (4.0, 0.8, 1.0), 'masque_silver')
    for side in (-1, 1):
        g.box('item', (side * 2.0 - 0.5, y - 0.6, -0.5), (1.0, 1.0, 1.0), 'masque_silver', rot=(0, 0, 45), pivot=(side * 2.0, y - 0.1, 0))
    y += 0.8
    GG.blade(g, L, y, ((1.2, 3), (1.0, 3), (0.6, 2)), mat='steel')
    return g


def masque_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    g.box('item', (-0.8, 0, -0.8), (1.6, 1.2, 1.6), 'masque_silver')
    length = 30
    g.box('item', (-0.65, 1.2, -0.65), (1.3, length, 1.3), 'night_navy', pattern=G.bands)
    rings(g, 1.2 + length * 0.12, 1.2 + length, 6, 'masque_silver', 0.78)
    y = 1.2 + length
    # 杖頭: 銀の三日月(開いた側が上)と、その上に浮く金の星
    g.box('item', (-1.0, y, -1.0), (2.0, 1.2, 2.0), 'masque_silver')
    n, r = 10, 3.4
    pts = [(math.cos(math.pi * (0.15 + 0.7 * i / n) + math.pi) * r * -1, y + 3.6 + math.sin(math.pi * (0.15 + 0.7 * i / n) + math.pi) * r) for i in range(n + 1)]
    chain(g, pts, [0.6, 0.8, 1.0, 1.2, 1.3, 1.3, 1.2, 1.0, 0.8, 0.6], 'masque_silver', depth=0.9)
    cy = y + 6.2
    for ang in (0, 45):
        g.box('item', (-1.0, cy - 1.0, -0.4), (2.0, 2.0, 0.8), 'casino_gold', rot=(0, 0, ang), pivot=(0, cy, 0), glow=True)
    for i in range(4):
        g.box('item', (-0.3, cy + 0.6, -0.3), (0.6, 1.6, 0.6), 'casino_gold', rot=(0, 0, i * 90), pivot=(0, cy, 0), glow=True)
    return g


# 骰子の騎士
def dice_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    die(g, 0, 1.3, 2.6, rot=(0, 0, 0))
    y = plain_hilt(g, 2.6, 'dice_red', 'dice_white', 5.5)
    g.box('item', (-3.0, y, -1.2), (6.0, 1.8, 2.4), 'dice_white', pattern=border(rgb('dice_red'), top=True, left=True, right=True))
    for side in (-1, 1):
        die(g, side * 3.6, y + 0.9, 1.8, rot=(0, 0, 0))
    y += 1.8
    GG.blade(g, L, y, ((3.4, 3), (3.4, 4), (3.2, 4), (3.0, 4), (2.6, 3), (1.8, 2), (1.0, 1.5)), mat='steel', core='dice_red')
    return g


def dice_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 34
    g.box('item', (-0.55, 0, -0.55), (1.1, shaft, 1.1), 'dice_red', pattern=G.bands)
    rings(g, 3, shaft, 6, 'dice_white', 0.68)
    y = shaft
    die(g, 0, y + 1.4, 2.8, rot=(0, 0, 0))
    y += 2.8
    GG.blade(g, L, y, ((1.6, 1.2), (3.0, 2.5), (3.2, 2.5), (2.8, 2.5), (1.8, 2), (0.8, 1.5)), mat='steel', core='dice_red')
    return g


def dice_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    die(g, 0, 1.0, 2.0, rot=(0, 0, 0))
    y = plain_hilt(g, 2.0, 'dice_red', 'dice_white', 4.0)
    g.box('item', (-1.6, y, -0.9), (3.2, 1.2, 1.8), 'dice_white', pattern=border(rgb('dice_red'), top=True))
    y += 1.2
    GG.blade(g, L, y, ((2.6, 2.5), (2.4, 2.5), (1.8, 2), (0.9, 1.4)), mat='steel', core='dice_red')
    return g


def dice_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    g.box('item', (-0.9, 0, -0.9), (1.8, 1.4, 1.8), 'dice_white')
    length = 30
    g.box('item', (-0.7, 1.4, -0.7), (1.4, length, 1.4), 'dice_red', pattern=G.bands)
    rings(g, 1.4 + length * 0.1, 1.4 + length, 6, 'dice_white', 0.84)
    y = 1.4 + length
    # 杖頭: 白い受け皿と 3 本の爪。その上に大きな骰子が角を下にして浮く、脇に小さな骰子 2 つ
    g.box('item', (-1.8, y, -1.8), (3.6, 1.2, 3.6), 'dice_white', pattern=border(rgb('dice_red'), top=True))
    for i in range(3):
        g.box('item', (-0.35, y + 1.0, -1.6), (0.7, 2.2, 0.7), 'dice_red', rot=(-20, i * 120, 0), pivot=(0, y + 1.0, 0))
    die(g, 0, y + 6.0, 4.2, rot=(35, 45, 0))
    die(g, 3.4, y + 8.6, 1.6, rot=(20, 10, 30))
    die(g, -3.2, y + 4.4, 1.4, rot=(10, 40, 15))
    return g


# 紅黒の道化
def jester_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    bell(g, 0, 0.8, 1.6)
    y = plain_hilt(g, 1.8, 'jest_black', 'casino_gold', 5.5)
    g.box('item', (-3.0, y, -0.8), (6.0, 1.2, 1.6), 'casino_gold')
    for side in (-1, 1):
        chain(g, [(side * 2.8, y + 0.6), (side * 3.6, y - 1.0)], 0.4, 'casino_gold', depth=0.4)
        bell(g, side * 3.6, y - 1.8, 1.0)
    y += 1.2
    # 菱の刃(赤と黒を交互に積む)
    w = 3.4
    for k in range(6):
        cy = y + 1.8 + k * 3.0
        g.box('item', (-1.5, cy - 1.5, -0.45), (3.0, 3.0, 0.9), 'jest_red' if k % 2 == 0 else 'jest_black', rot=(0, 0, 45), pivot=(0, cy, 0))
    g.box('item', (-0.3, y, -0.3), (0.6, 19.0, 0.6), 'casino_gold')
    return g


def jester_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 34
    g.box('item', (-0.55, 0, -0.55), (1.1, shaft, 1.1), 'jest_black', pattern=harlequin('jest_red', 'jest_black'))
    y = shaft
    g.box('item', (-1.0, y, -1.0), (2.0, 1.4, 2.0), 'casino_gold')
    for side in (-1, 1):
        chain(g, [(side * 1.0, y + 0.6), (side * 2.4, y - 1.0)], 0.4, 'casino_gold', depth=0.4)
        bell(g, side * 2.4, y - 1.8, 1.0)
    y += 1.4
    for k, mat in enumerate(('jest_red', 'jest_black', 'jest_red')):
        s = 3.2 - k * 0.7
        cy = y + 1.6 + k * 2.6
        g.box('item', (-s / 2, cy - s / 2, -0.45), (s, s, 0.9), mat, rot=(0, 0, 45), pivot=(0, cy, 0))
    g.box('item', (-0.3, y + 7.6, -0.3), (0.6, 1.6, 0.6), 'casino_gold')
    return g


def jester_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    bell(g, 0, 0.7, 1.4)
    y = plain_hilt(g, 1.6, 'jest_red', 'casino_gold', 4.0)
    g.box('item', (-1.4, y, -0.7), (2.8, 0.9, 1.4), 'casino_gold')
    y += 0.9
    g.box('item', (-1.6, y, -0.35), (3.2, 5.4, 0.7), 'card_face', pattern=harlequin('jest_red', 'jest_black'))
    g.box('item', (-1.0, y + 5.4, -0.3), (2.0, 1.4, 0.6), 'jest_black')
    g.box('item', (-0.45, y + 6.8, -0.25), (0.9, 1.0, 0.5), 'jest_red')
    return g


def jester_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    bell(g, 0, 0.8, 1.6)
    length = 28
    g.box('item', (-0.7, 1.6, -0.7), (1.4, length, 1.4), 'jest_black', pattern=harlequin('jest_red', 'jest_black'))
    y = 1.6 + length
    # 鈴の笏: 金の襞と、赤黒の 3 本の房(先に鈴)、真ん中に赤い菱
    g.box('item', (-1.6, y, -1.6), (3.2, 1.2, 3.2), 'casino_gold', pattern=G.bands)
    for side, mat in ((-1, 'jest_red'), (0, 'jest_black'), (1, 'jest_red')):
        if side == 0:
            chain(g, [(0, y + 1.0), (0, y + 5.6)], [1.6], mat, depth=1.4)
            bell(g, 0, y + 6.4, 1.3)
        else:
            chain(g, [(side * 0.6, y + 1.0), (side * 2.6, y + 3.6), (side * 3.4, y + 2.0)], [1.4, 1.1], mat, depth=1.2)
            bell(g, side * 3.4, y + 1.2, 1.2)
    g.box('item', (-0.8, y + 2.4, -0.85), (1.6, 1.6, 0.4), 'casino_gold', rot=(0, 0, 45), pivot=(0, y + 3.2, -0.65))
    return g


MAKERS.update({
    'dealer': dict(sword=dealer_sword, spear=dealer_spear, dagger=dealer_dagger, staff=dealer_staff),
    'monarch': dict(sword=monarch_sword, spear=monarch_spear, dagger=monarch_dagger, staff=monarch_staff),
    'masque': dict(sword=masque_sword, spear=masque_spear, dagger=masque_dagger, staff=masque_staff),
    'dice': dict(sword=dice_sword, spear=dice_spear, dagger=dice_dagger, staff=dice_staff),
    'jester': dict(sword=jester_sword, spear=jester_spear, dagger=jester_dagger, staff=jester_staff),
})


# ================================================================== カジノの帽子と外套(1 部位だけの見た目。依頼者の指示 2026-11-26「他に作りかけのやつなかった」)
# 2026-11-21 の試作(tools/gen_cosmetics.py: 帽子 4・外套 3)を、見た目の書で着せられる見た目にする。帽子 = 兜だけ、外套 = 鎧だけ(slots)。
# ほかの品のモデルは基本のまま(tools/gen_gear3d.py の build_look が slots を見る)。形はそのまま(gen_cosmetics の関数を呼ぶ)。
_before = dict(G.MATS)
import gen_cosmetics  # noqa: E402  (素材の色を G.MATS に足す)
G.MATS.update({k: v for k, v in _before.items()})   # 試作が上書きした既存の素材(gem_red など)は元に戻す(ほかの見た目の色を変えない)

PIECES = {
    'hat_cavalier': ('helm', gen_cosmetics.hat_cavalier, '羽根飾りのつば広帽'),
    'hat_witch': ('helm', gen_cosmetics.hat_witch, '魔女帽'),
    'hat_top': ('helm', gen_cosmetics.hat_top, 'シルクハット'),
    'hat_crown': ('helm', gen_cosmetics.hat_crown, '小さな王冠'),
    'cloak_hooded': ('armor', gen_cosmetics.cloak_hooded, 'フード付きの外套'),
    'cloak_half': ('armor', gen_cosmetics.cloak_half, '片肩のマント'),
    'cloak_casino': ('armor', gen_cosmetics.cloak_casino, 'カジノのケープ'),
}


# ------------------------------------------------------------------ 帽子と外套を足す(依頼者の指示 2026-11-26 13:55「カジノの見た目装備もっと作って」。帽子 5・外套 4。形と名前は私の判断)
G.MATS.update({
    'cz_felt_black': ((44, 40, 46), 'cloth'),
    'cz_beret': ((60, 70, 128), 'cloth'),
    'cz_pheasant': ((168, 112, 64), 'bone'),
    'cz_mask_white': ((238, 236, 230), 'bone'),
    'cz_mask_red': ((206, 44, 52), 'cloth'),
    'cz_horn': ((70, 58, 66), 'bone'),
    'cz_horn_tip': ((196, 186, 170), 'bone'),
    'cz_halo': ((255, 222, 120), 'gem'),
    'cz_raven': ((40, 40, 56), 'fur'),
    'cz_raven_sheen': ((70, 62, 120), 'cloth'),
    'cz_royal': ((158, 30, 44), 'cloth'),
    'cz_knit_red': ((186, 54, 50), 'cloth'),
    'cz_knit_cream': ((232, 220, 196), 'cloth'),
    'cz_night': ((34, 40, 92), 'cloth'),
    'cz_star': ((255, 232, 150), 'gem'),
})


def hat_tricorne(a):
    """三角帽: 黒いフェルトの低い山に、縁を立てた 3 枚のつば(前が尖る)。つばの上縁は金、横に赤い羽根。"""
    h = 'armorHead'
    a.box(h, (-3.8, 31.4, -3.8), (7.6, 4.8, 7.6), 'cz_felt_black')
    a.box(h, (-3.2, 36.2, -3.2), (6.4, 0.9, 6.4), 'cz_felt_black')
    a.box(h, (-4.2, 31.0, -4.2), (8.4, 1.4, 8.4), 'cz_felt_black')
    a.box(h, (-3.9, 32.0, -3.9), (7.8, 1.0, 7.8), 'satin_red')
    gold = (226, 186, 96)
    for phi in (0, 120, 240):
        r = math.radians(phi)
        cx, cz = -5.0 * math.sin(r), 5.0 * math.cos(r)
        a.box(h, (cx - 8.8, 31.0, cz - 0.4), (17.6, 4.0, 0.8), 'cz_felt_black', rot=(-18, phi, 0), pivot=(cx, 31.0, cz),
              pattern=border(gold, top=True, bottom=False))
    a.box(h, (-6.8, 33.6, 0.0), (0.8, 1.0, 6.0), 'satin_red', rot=(-30, 0, 0), pivot=(-6.4, 33.6, 0.0))
    a.box(h, (-6.9, 34.0, 4.6), (0.8, 0.8, 3.0), 'satin_red', rot=(-55, 0, 0), pivot=(-6.5, 34.0, 4.6))


def hat_beret(a):
    """羽根のベレー帽: 藍のビロードを右へ傾けてかぶる。頂に小さなつまみ、左に金の留め具と長い雉の羽根。"""
    h = 'armorHead'
    piv = (0, 32, 0)
    def b(o, sz, m, **kw):
        kw.setdefault('rot', (0, 0, 12))
        kw.setdefault('pivot', piv)
        a.box(h, o, sz, m, **kw)
    b((-5.6, 31.2, -5.0), (10.8, 1.6, 10.0), 'cz_beret', pattern=stitch)
    b((-4.8, 32.8, -4.4), (9.6, 1.4, 8.8), 'cz_beret')
    b((-0.5, 34.2, -0.5), (1.0, 0.8, 1.0), 'cz_beret')
    b((-4.5, 31.0, -4.5), (9.0, 0.9, 9.0), 'velvet_crimson')
    b((4.4, 32.0, -2.4), (1.0, 1.6, 1.6), 'gold')
    b((4.8, 32.8, -2.0), (0.5, 7.0, 0.9), 'cz_pheasant', rot=(0, 0, -30), pivot=(5.0, 32.8, -1.6), pattern=G.bands)
    b((5.0, 32.6, -1.2), (0.5, 5.0, 0.8), 'plume_white', rot=(0, 0, -50), pivot=(5.2, 32.6, -0.8))


def hat_fox_mask(a):
    """狐の面: 白い面を頭の右へ斜めに掛ける。赤い隈取り・額の赤い点・小さな耳。赤い紐で頭に回す。"""
    h = 'armorHead'
    piv = (-4.6, 28.6, 0.0)
    def b(o, sz, m, **kw):
        kw.setdefault('rot', (0, 0, -10))
        kw.setdefault('pivot', piv)
        a.box(h, o, sz, m, **kw)
    a.box(h, (-4.3, 28.4, -4.3), (8.6, 0.6, 8.6), 'cz_mask_red')
    b((-5.2, 25.2, -3.4), (0.9, 6.8, 6.8), 'cz_mask_white')
    b((-6.6, 26.0, -1.2), (1.5, 2.6, 2.4), 'cz_mask_white')
    b((-6.5, 26.6, -0.5), (0.2, 0.6, 1.0), 'pip_black')
    for z0, ang in ((-2.6, 20), (1.2, -20)):
        b((-5.5, 30.8, z0), (0.8, 2.2, 1.4), 'cz_mask_white', rot=(ang, 0, -10), pivot=(-5.1, 30.8, z0 + 0.7))
        b((-5.6, 31.2, z0 + 0.3), (0.2, 1.4, 0.8), 'cz_mask_red', rot=(ang, 0, -10), pivot=(-5.1, 30.8, z0 + 0.7))
    for z0, ang in ((-2.4, 15), (0.8, -15)):
        b((-5.4, 28.6, z0), (0.2, 0.6, 1.6), 'cz_mask_red', rot=(ang, 0, -10), pivot=(-5.3, 28.9, z0 + 0.8))
    b((-5.4, 30.2, -0.3), (0.2, 0.6, 0.6), 'cz_mask_red')


def hat_horns(a):
    """巻き角: こめかみから後ろへ巻いて前へ戻る羊の角(先は淡い色)。額に細い銀の輪。"""
    h = 'armorHead'
    pts = [(-3.6, 30.4, -1.0), (-5.0, 32.4, 0.4), (-6.8, 32.8, 2.0), (-8.2, 31.2, 2.8), (-8.0, 28.8, 1.6), (-6.6, 27.8, -0.2), (-5.8, 28.4, -1.4)]
    ts = [1.9, 1.7, 1.5, 1.3, 1.0, 0.8]
    for s in (1, -1):
        for k, (p0, p1) in enumerate(zip(pts, pts[1:])):
            q0, q1 = (s * p0[0], p0[1], p0[2]), (s * p1[0], p1[1], p1[2])
            a_seg(a, h, q0, q1, ts[k], 'cz_horn_tip' if k >= 4 else 'cz_horn', pattern=G.ridge if k < 4 else None)
    a.box(h, (-4.3, 29.0, -4.3), (8.6, 0.6, 8.6), 'gale_silver')
    a.box(h, (-0.5, 29.0, -4.6), (1.0, 1.0, 0.4), 'gem_purple', glow=True)


def hat_halo(a):
    """光輪: 頭の上に浮かぶ光る金の輪。"""
    ring_around(a, 'armorHead', 0.0, 0.0, 35.0, 4.2, 'cz_halo', n=14, t=0.7)


def cloak_raven(a):
    """鴉の羽根の肩掛け: 黒い羽根を肩と背に段に重ね、首の後ろに立つ羽根の襟。紫の艶の差し色と、胸の紫の宝石の留め具。"""
    b = 'armorBody'
    a.box(b, (-5.8, 20.0, -3.2), (11.6, 4.4, 6.4), 'cz_raven')
    for bone, x0 in (('armorRightArm', -9.0), ('armorLeftArm', 3.8)):
        a.box(bone, (x0, 19.4, -3.0), (5.2, 4.8, 6.0), 'cz_raven')
        for k in range(3):
            a.box(bone, (x0 + 0.2 + k * 1.6, 16.6, -2.8), (1.4, 3.4, 5.6), 'cz_raven', rot=(0, 0, 0), pivot=(x0 + 0.9 + k * 1.6, 19.6, 0))
    for row, (y0, ln, z) in enumerate(((19.6, 6.0, 3.3), (15.6, 5.6, 3.7), (11.8, 5.0, 4.1))):
        n = 7 - row
        for i in range(n):
            x = -5.0 + (10.0 / n) * (i + 0.5)
            mat = 'cz_raven_sheen' if (i + row) % 3 == 0 else 'cz_raven'
            a.box(b, (x - 0.8, y0 - ln, z - 0.3), (1.6, ln, 0.6), mat, rot=(8, 0, (i - n / 2) * 3), pivot=(x, y0, z))
    for i in range(6):
        x = -3.75 + i * 1.5
        a.box(b, (x - 0.6, 23.4, 2.4), (1.2, 4.4 - abs(i - 2.5) * 0.6, 0.6), 'cz_raven_sheen' if i % 2 else 'cz_raven', rot=(-15, 0, (i - 2.5) * -9), pivot=(x, 23.4, 2.7))
    for x0 in (-5.4, 3.8):
        a.box(b, (x0, 14.4, -3.4), (1.6, 6.0, 0.6), 'cz_raven')
    a.box(b, (-1.0, 21.0, -3.8), (2.0, 2.0, 0.6), 'gem_purple', rot=(0, 0, 45), pivot=(0, 22.0, -3.5), glow=True)


def cloak_royal(a):
    """白貂のマント: 深紅のビロードの長いマントを肩から踵まで。黒い斑の白い毛皮の襟と前の縁、金の鎖の留め具。"""
    b = 'armorBody'
    a.box(b, (-5.6, 11.0, 2.4), (11.2, 11.0, 1.0), 'cz_royal', rot=(4, 0, 0), pivot=(0, 22.0, 2.9), pattern=gold_edge)
    a.box(b, (-6.4, 0.2, 2.4), (12.8, 11.6, 1.0), 'cz_royal', rot=(8, 0, 0), pivot=(0, 22.0, 2.9), pattern=gold_edge)
    a.box(b, (-6.2, 0.2, 1.6), (1.0, 21.0, 1.4), 'cz_royal', rot=(0, 0, -3), pivot=(-5.8, 21.0, 2.0))
    a.box(b, (5.2, 0.2, 1.6), (1.0, 21.0, 1.4), 'cz_royal', rot=(0, 0, 3), pivot=(5.8, 21.0, 2.0))
    a.box(b, (-5.4, 20.8, -3.4), (10.8, 3.4, 7.0), 'fur_white', pattern=ermine)
    for x0 in (-5.6, 3.6):
        a.box(b, (x0, 12.0, -3.2), (2.0, 8.8, 0.8), 'fur_white', pattern=ermine)
    for bone, x0 in (('armorRightArm', -8.9), ('armorLeftArm', 3.7)):
        a.box(bone, (x0, 19.8, -3.0), (5.2, 4.6, 6.0), 'cz_royal', pattern=gold_edge)
    a.box(b, (-3.4, 21.2, -3.7), (6.8, 0.6, 0.4), 'gold')
    for x in (-3.8, 3.0):
        a.box(b, (x, 20.6, -3.9), (0.8, 1.6, 0.6), 'gold')


def knit(f, x, y, w, h):
    """編み目の縞: 3 段ごとに生成りの縞。"""
    if y % 6 in (3, 4):
        return rgb('cz_knit_cream', 6)
    if x % 2 == 0:
        return -1
    return None


def cloak_scarf(a):
    """長い襟巻き: 赤と生成りの縞の毛糸。首に巻き、1 本は胸へ垂らし、もう 1 本は後ろへ長くなびく。端に房。"""
    b = 'armorBody'
    a.box(b, (-4.8, 21.6, -3.2), (9.6, 3.0, 6.4), 'cz_knit_red', pattern=knit)
    a.box(b, (-4.4, 23.8, -2.8), (8.8, 1.6, 5.6), 'cz_knit_red')
    a.box(b, (1.0, 13.0, -3.6), (2.6, 9.0, 0.8), 'cz_knit_red', rot=(0, 0, 6), pivot=(2.3, 22.0, -3.2), pattern=knit)
    for i in range(3):
        a.box(b, (1.2 + i * 0.8, 11.6, -3.5), (0.5, 1.6, 0.5), 'cz_knit_cream', rot=(0, 0, 6), pivot=(2.3, 22.0, -3.2))
    pts = [(-1.5, 22.6, 3.2), (-2.0, 21.0, 5.8), (-2.6, 18.8, 8.6), (-3.0, 17.0, 11.4)]
    for p0, p1 in zip(pts, pts[1:]):
        a_seg(a, b, p0, p1, 2.4, 'cz_knit_red', pattern=knit)
    for i in range(3):
        a_seg(a, b, (-3.0 - 0.6 + i * 0.6, 17.0, 11.4), (-3.2 - 0.6 + i * 0.6, 16.0, 13.0), 0.5, 'cz_knit_cream')


def cloak_star(a):
    """星空のケープ: 藍の短いケープに星の点。高い襟と、胸の三日月の留め具。背に光る星を 5 つ。"""
    b = 'armorBody'
    sky = stars(rgb('cz_star', 6))
    a.box(b, (-6.2, 15.0, -3.2), (12.4, 8.2, 6.4), 'cz_night', pattern=sky)
    a.box(b, (-6.0, 8.0, 2.6), (12.0, 8.0, 0.8), 'cz_night', rot=(10, 0, 0), pivot=(0, 16.0, 3.0), pattern=sky)
    a.box(b, (-4.6, 23.0, 1.8), (9.2, 4.4, 0.9), 'cz_night')
    a.box(b, (-4.4, 23.2, 1.5), (8.8, 3.8, 0.4), 'gem_purple')
    for bone, x0 in (('armorRightArm', -8.9), ('armorLeftArm', 3.7)):
        a.box(bone, (x0, 16.4, -3.0), (5.2, 7.4, 6.0), 'cz_night', pattern=sky)
    for (x, y) in ((-3.0, 20.0), (2.4, 18.4), (-1.0, 13.0), (3.6, 11.2), (-4.2, 10.4)):
        a.box(b, (x - 0.45, y - 0.45, 3.4), (0.9, 0.9, 0.5), 'cz_star', rot=(0, 0, 45), pivot=(x, y, 3.65), glow=True)
    a.box(b, (-1.2, 20.8, -3.9), (1.0, 2.4, 0.5), 'cz_star', glow=True)
    a.box(b, (-0.4, 20.4, -3.9), (1.2, 0.8, 0.5), 'cz_star', glow=True)
    a.box(b, (-0.4, 22.8, -3.9), (1.2, 0.8, 0.5), 'cz_star', glow=True)


PIECES.update({
    'hat_tricorne': ('helm', hat_tricorne, '三角帽'),
    'hat_beret': ('helm', hat_beret, '羽根のベレー帽'),
    'hat_fox_mask': ('helm', hat_fox_mask, '狐の面'),
    'hat_horns': ('helm', hat_horns, '巻き角'),
    'hat_halo': ('helm', hat_halo, '光輪'),
    'cloak_raven': ('armor', cloak_raven, '鴉の羽根の肩掛け'),
    'cloak_royal': ('armor', cloak_royal, '白貂のマント'),
    'cloak_scarf': ('armor', cloak_scarf, '長い襟巻き'),
    'cloak_star': ('armor', cloak_star, '星空のケープ'),
})
stitch, gold_edge = gen_cosmetics.stitch, gen_cosmetics.gold_edge
for _k, (_slot, _fn, _name) in PIECES.items():
    NAMES['sample_' + _k] = (_name, _name)


def piece_armor(GG, L):
    a = GG.Armor(L.id)
    # 作り直した形(傾けた箱。tools/gen_cosmetics_hd.py。依頼者の指示 2026-12-08「外套と帽子」)
    import types
    import gen_cosmetics_hd
    S = types.SimpleNamespace(**{k: v for k, v in globals().items() if not k.startswith('__')}, card_pip=gen_cosmetics.card_pip)
    if not gen_cosmetics_hd.build(GG, S, a, L.sample):
        PIECES[L.sample][1](a)
    return a


def piece_looks(GG):
    out = []
    for name, (slot, _fn, _n) in PIECES.items():
        ident = look_id(name)
        GG.FIXED_WEAPONS[ident] = dict(GG.FIXED_WEAPONS['base'])
        L = GG.Look(ident, 'riefe', 'plain', 'sample', fams=dict(sword='long', spear='winged', dagger='double', bow='composite',
                                                                helm='great', chest='plate', legs='plate', boots='sabaton'))
        L.sample = name
        L.slots = (slot,)
        L.staff = GG.looks_base_staff if hasattr(GG, 'looks_base_staff') else 'irons_spellbooks:item/graybeard_staff'
        out.append(L)
    return out



# ================================================================== 風穴と根の洞の 2 組(依頼者の指示 2026-11-26 13:17「作って」。8 組で 10 か所が埋まらなかった残り)
#   gale  疾風(風穴): 白い衣に青緑の巻き布・後ろへ流れる長い襟巻き・左肩だけの羽根の肩当て・踝の小さな羽根。
#         風が形になったもの(光る青緑の輪)が前腕と脛に巻き付く。武器は反りの刃と渦の鍔・羽根の房・渦の輪の杖。
#   root  樹根(根の洞): 樹皮の板金に根が巻き付き、継ぎ目から琥珀の樹液の玉が光る。兜は根が角のように伸びて葉が付く。
#         肩から根と葉が生える。武器は琥珀の刃が根の柄から伸びる剣・根の巻いた槍・棘の短剣・3 本の根が琥珀の種を抱く杖。
G.MATS.update({
    'gale_teal': ((54, 148, 160), 'cloth'),
    'gale_white': ((228, 236, 238), 'cloth'),
    'gale_leather': ((128, 96, 70), 'leather'),
    'gale_silver': ((198, 212, 216), 'metal'),
    'gale_feather': ((236, 238, 232), 'bone'),
    'root_bark': ((104, 72, 46), 'wood'),
    'root_dark': ((70, 48, 32), 'wood'),
    'root_moss': ((86, 132, 58), 'fur'),
    'root_leaf': ((92, 156, 64), 'cloth'),
    'root_amber': ((238, 164, 52), 'gem'),
})
SAMPLES.update({
    'gale': dict(region='riefe', bow='recurve',
                 mats=dict(metal='gale_silver', metal2='gale_teal', trim='gale_silver', leather='gale_leather', leather2='gale_leather',
                           cloth='gale_white', wood='wood_pale', gem='gem_cyan')),
    'root': dict(region='elda', bow='long',
                 mats=dict(metal='root_bark', metal2='root_dark', trim='root_moss', leather='root_dark', leather2='root_dark',
                           cloth='root_moss', wood='root_bark', gem='root_amber')),
})
NAMES.update({'sample_gale': ('疾風', '疾風'), 'sample_root': ('樹根', '樹根')})


def a_seg(a, bone, p0, p1, t, mat, glow=False, pattern=None):
    """防具の骨の中で、点 p0 から p1 へ太さ t の棒(根・布の帯)。p は (x, y, z)。"""
    x0, y0, z0 = p0
    x1, y1, z1 = p1
    dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
    ln = math.sqrt(dx * dx + dy * dy + dz * dz)
    ry = math.degrees(math.atan2(dz, dx))
    rz = math.degrees(math.atan2(dy, math.hypot(dx, dz)))
    a.box(bone, (x0, y0 - t / 2, z0 - t / 2), (ln + t * 0.3, t, t), mat, rot=(0, ry, rz), pivot=(x0, y0, z0), glow=glow, pattern=pattern)


def a_path(a, bone, pts, t, mat, glow=False):
    for p0, p1 in zip(pts, pts[1:]):
        a_seg(a, bone, p0, p1, t, mat, glow=glow)


def a_leaf(a, bone, x, y, z, ang, s=1.0):
    a.box(bone, (x, y - 0.4 * s, z - 0.3), (1.8 * s, 0.8 * s, 0.6), 'root_leaf', rot=(0, 0, ang), pivot=(x, y, z))


def ring_around(a, bone, cx, cz, y, r, mat, n=8, t=0.5, glow=True, tilt=0.0):
    """骨のまわりを巻く輪(風の輪)。tilt = 輪の傾き(y の上下の幅)。"""
    pts = [(cx + r * math.cos(2 * math.pi * i / n), y + tilt * math.sin(2 * math.pi * i / n), cz + r * math.sin(2 * math.pi * i / n)) for i in range(n + 1)]
    a_path(a, bone, pts, t, mat, glow=glow)


def gale_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    teal, white, lea, sil = 'gale_teal', 'gale_white', 'gale_leather', 'gale_silver'
    sc = rgb(sil)
    # 頭: 青緑の頭巾(顔は出す。先は後ろへ吹き流される)・銀の額当てと青緑の宝石・左に羽根の房
    a.box(h, (-4.8, 31.0, -4.6), (9.6, 1.4, 9.4), teal)
    a.box(h, (-4.8, 25.0, 3.8), (9.6, 7.0, 1.0), teal)
    a.box(h, (-4.8, 25.0, -4.2), (1.0, 7.0, 8.0), teal)
    a.box(h, (3.8, 25.0, -4.2), (1.0, 7.0, 8.0), teal)
    a.box(h, (-4.9, 29.6, -4.9), (9.8, 0.9, 0.6), sil)
    a.box(h, (-0.7, 29.4, -5.2), (1.4, 1.4, 0.5), 'gem_cyan', rot=(0, 0, 45), pivot=(0, 30.1, -4.95), glow=True)
    a_path(a, h, [(0, 31.8, 2.5), (0.6, 32.6, 5.5), (1.6, 31.6, 8.4), (2.6, 30.0, 10.4)], 1.6, teal)
    for k, (yy, ang) in enumerate(((30.0, 70), (30.6, 55), (31.2, 40))):
        a.box(h, (4.6, yy, -1.0 + k * 0.7), (0.5, 3.4 - k * 0.5, 1.0), 'gale_feather', rot=(0, 0, -ang + 90), pivot=(4.8, yy, -0.5 + k * 0.7))
    # 胴: 白い衣・青緑の斜めの帯(右肩から左腰)・革の帯・後ろへ流れる長い襟巻き(右へ流れる)・左肩だけの羽根の肩当て
    a.box(b, (-4.6, 12, -2.6), (9.2, 12, 5.2), white, pattern=border(rgb(teal, 5)))
    a_seg(a, b, (-4.4, 23.0, -2.9), (4.2, 13.0, -2.9), 1.6, teal)
    a_seg(a, b, (-4.4, 23.0, 2.9), (4.2, 13.0, 2.9), 1.6, teal)
    a.box(b, (-4.8, 12.3, -2.8), (9.6, 1.4, 5.6), lea)
    a.box(b, (-5.0, 22.2, -3.0), (10.0, 2.2, 6.0), teal)
    a_path(a, b, [(-1.5, 23.0, 3.0), (-3.0, 21.0, 5.5), (-5.0, 17.5, 7.5), (-7.5, 14.5, 9.0)], 1.8, teal)
    a_path(a, b, [(1.0, 22.6, 3.0), (-0.6, 19.8, 6.0), (-2.6, 16.6, 8.6)], 1.4, 'gale_white')
    a.box('armorLeftArm', (3.4, 20.6, -3.0), (5.6, 3.0, 6.0), lea, pattern=border(sc))
    for k in range(4):
        a.box('armorLeftArm', (8.6, 19.4 + k * 0.9, -2.4 + k * 1.3), (0.6, 4.0, 1.2), 'gale_feather', rot=(0, 0, 35 - k * 6), pivot=(8.9, 19.4 + k * 0.9, -1.8 + k * 1.3))
    # 腕: 白い袖・革の籠手・前腕に光る風の輪
    a.pair(R, (-8.5, 15.0, -2.5), (5.0, 9.0, 5.0), white)
    a.pair(R, (-8.6, 12.0, -2.6), (5.2, 3.4, 5.2), lea, pattern=border(sc, top=True))
    ring_around(a, R, -6.0, 0.0, 15.0, 3.4, 'gem_cyan', tilt=1.0)
    ring_around(a, 'armorLeftArm', 6.0, 0.0, 15.8, 3.4, 'gem_cyan', tilt=-1.0)
    # 脚: 青緑の脚衣・白い巻き布・短い裾・脛の風の輪
    a.pair(RL, (-4.2, 3.0, -2.2), (4.2, 9.0, 4.4), teal)
    for yy in (4.0, 6.0, 8.0):
        a.pair(RL, (-4.3, yy, -2.3), (4.4, 0.8, 4.6), white)
    a.pair(RL, (-4.4, 8.6, -2.7), (4.5, 3.4, 0.6), 'gale_white', pattern=border(rgb(teal, 5)))
    ring_around(a, RL, -2.0, 0.0, 5.0, 3.2, 'gem_cyan', tilt=0.8)
    ring_around(a, 'armorLeftLeg', 2.0, 0.0, 5.6, 3.2, 'gem_cyan', tilt=-0.8)
    # 靴: 革の靴・踝の小さな羽根(外へ後ろへ)
    a.pair(RB, (-4.3, 0, -2.6), (4.3, 3.8, 4.9), lea)
    a.pair(RB, (-4.4, 3.2, -2.7), (4.5, 0.8, 5.1), sil)
    for k in range(3):
        a.pair(RB, (-4.9, 2.4 + k * 0.5, 0.6 + k * 0.6), (0.4, 0.8, 2.6 - k * 0.5), 'gale_feather', rot=(20 + k * 12, 0, 0), pivot=(-4.7, 2.6 + k * 0.5, 0.6 + k * 0.6))
    return a


def root_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    bark, dark, moss, amber = 'root_bark', 'root_dark', 'root_moss', 'root_amber'
    # 兜: 樹皮の鉢(前は開く)・苔の縁・額の琥珀・根が角のように上へ枝分かれして伸び、先に葉
    a.box(h, (-4.8, 30.0, -4.8), (9.6, 2.8, 9.6), bark, pattern=G.ridge)
    a.box(h, (-4.8, 24.5, 3.8), (9.6, 5.6, 1.0), bark, pattern=G.ridge)
    a.box(h, (-4.8, 24.5, -4.6), (1.0, 5.6, 8.4), bark)
    a.box(h, (3.8, 24.5, -4.6), (1.0, 5.6, 8.4), bark)
    a.box(h, (-4.95, 29.6, -4.95), (9.9, 0.9, 9.9), moss)
    a.box(h, (-0.8, 30.0, -5.2), (1.6, 1.6, 0.6), amber, rot=(0, 0, 45), pivot=(0, 30.8, -4.9), glow=True)
    for s in (-1, 1):
        a_path(a, h, [(s * 2.5, 32.6, 0.0), (s * 4.0, 35.0, 0.6), (s * 4.6, 37.4, 1.6), (s * 6.2, 39.2, 2.0)], 1.2, dark)
        a_path(a, h, [(s * 4.2, 35.6, 0.8), (s * 6.2, 36.4, 0.0), (s * 7.2, 38.0, -0.6)], 0.8, dark)
        a_leaf(a, h, s * 6.2, 39.2, 2.0, 60 if s > 0 else 120)
        a_leaf(a, h, s * 7.2, 38.0, -0.6, 30 if s > 0 else 150, 0.8)
        a.box(h, (s * 4.6 - 0.4, 37.0, 1.2), (0.8, 0.8, 0.8), amber, glow=True)
    # 胴: 樹皮の胸当て・根が胴を斜めに巻く・継ぎ目の琥珀・苔の帯
    a.box(b, (-4.7, 12, -2.7), (9.4, 12, 5.4), bark, pattern=G.ridge)
    a_path(a, b, [(-4.9, 22.0, -3.0), (-1.0, 18.6, -3.1), (2.6, 15.4, -3.0), (4.9, 13.0, -2.6)], 1.2, dark)
    a_path(a, b, [(4.9, 21.0, -3.0), (2.2, 19.4, -3.1), (0.6, 16.6, -3.1)], 0.9, dark)
    a_path(a, b, [(-4.9, 14.0, 3.0), (0.0, 17.0, 3.1), (4.9, 21.6, 3.0)], 1.2, dark)
    for (x, y) in ((-1.0, 18.6), (2.6, 15.4), (0.6, 16.6)):
        a.box(b, (x - 0.6, y - 0.6, -3.7), (1.2, 1.2, 0.6), amber, glow=True)
    a.box(b, (-4.9, 12.2, -2.9), (9.8, 1.4, 5.8), moss)
    a.box(b, (-4.9, 22.4, -2.9), (9.8, 1.6, 5.8), moss)
    # 肩: 節くれた根の肩当て・肩から生える根と葉・前腕に巻く根
    a.pair(R, (-9.4, 20.4, -3.1), (5.8, 3.6, 6.2), dark, pattern=G.ridge)
    a.pair(R, (-9.6, 23.6, -2.8), (5.4, 0.9, 5.6), moss)
    a_path(a, R, [(-7.0, 24.4, 0.0), (-8.4, 26.6, 0.8), (-10.2, 28.0, 1.8)], 1.0, dark)
    a_path(a, 'armorLeftArm', [(7.0, 24.4, 0.0), (8.4, 26.6, 0.8), (10.2, 28.0, 1.8)], 1.0, dark)
    a_leaf(a, R, -10.2, 28.0, 1.8, 150)
    a_leaf(a, 'armorLeftArm', 10.2, 28.0, 1.8, 30)
    a.pair(R, (-8.5, 12.0, -2.5), (5.0, 8.4, 5.0), bark)
    a_path(a, R, [(-8.6, 13.0, -2.7), (-3.4, 14.6, -2.7), (-3.4, 16.2, 2.7), (-8.6, 17.8, 2.7), (-8.6, 19.4, -2.7)], 0.8, dark)
    a_path(a, 'armorLeftArm', [(8.6, 13.0, -2.7), (3.4, 14.6, -2.7), (3.4, 16.2, 2.7), (8.6, 17.8, 2.7), (8.6, 19.4, -2.7)], 0.8, dark)
    # 脚: 樹皮の草摺と腿当て・根が巻く・膝の琥珀
    a.pair(RL, (-4.4, 7.4, -2.7), (4.4, 4.6, 5.4), bark, pattern=G.ridge)
    a.pair(RL, (-4.2, 2.6, -2.5), (4.2, 4.8, 5.0), dark)
    a_path(a, RL, [(-4.4, 3.0, -2.7), (0.1, 4.6, -2.7), (0.1, 6.2, 2.7), (-4.4, 7.4, 2.7)], 0.8, dark)
    a_path(a, 'armorLeftLeg', [(4.4, 3.0, -2.7), (-0.1, 4.6, -2.7), (-0.1, 6.2, 2.7), (4.4, 7.4, 2.7)], 0.8, dark)
    a.pair(RL, (-2.7, 6.6, -3.0), (1.2, 1.2, 0.6), amber, glow=True)
    # 靴: 根で編んだ靴と、地へ伸びる細い根
    a.pair(RB, (-4.3, 0, -2.7), (4.3, 3.8, 5.0), dark, pattern=G.ridge)
    a.pair(RB, (-4.4, 3.2, -2.8), (4.5, 0.8, 5.2), moss)
    a_path(a, RB, [(-4.3, 2.0, -1.0), (-5.4, 0.6, -2.0), (-6.0, 0.2, -3.4)], 0.6, dark)
    return a


ARMOR.update({'gale': gale_armor, 'root': root_armor})


# 疾風の武器
def gale_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    g.box('item', (-1.0, 0, -1.0), (2.0, 1.2, 2.0), 'gale_silver')
    chain(g, [(0.6, 0.4), (1.6, -1.6), (1.2, -3.6)], [0.6, 0.5], 'gale_feather', depth=0.6)
    chain(g, [(-0.6, 0.4), (-1.4, -1.8), (-0.8, -3.8)], [0.6, 0.5], 'gale_teal', depth=0.6)
    y = plain_hilt(g, 1.2, 'gale_teal', 'gale_silver', 5.5)
    import gen_raid_gear
    for side in (-1, 1):   # 渦の鍔
        chain(g, [(p[0] * side, p[1]) for p in gen_raid_gear.spiral(0, y + 0.6, 0.6, 2.6, -90, 200, 6)], 0.7, 'gale_silver', depth=0.8)
    g.box('item', (-0.6, y + 0.1, -0.85), (1.2, 1.0, 0.3), 'gem_cyan', glow=True)
    y += 1.4
    segs = ((3.0, 3), (3.2, 3, 0.2), (3.0, 3, 0.5), (2.8, 3, 0.9), (2.4, 3, 1.3), (1.8, 2, 1.7), (1.0, 1.5, 2.0))
    GG.blade(g, L, y, segs, mat='gale_silver', core='gem_cyan', glow_core=True)
    return g


def gale_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 35
    g.box('item', (-0.5, 0, -0.5), (1.0, shaft, 1.0), 'wood_pale', pattern=G.bands)
    rings(g, 4, shaft - 2, 7, 'gale_silver', 0.62)
    import gen_raid_gear
    y = shaft
    chain(g, gen_raid_gear.spiral(0, y - 1.0, 1.4, 1.4, 0, 720, 12), 0.5, 'gem_cyan', depth=0.5, glow=True)   # 柄に巻く風
    g.box('item', (-0.9, y, -0.9), (1.8, 1.4, 1.8), 'gale_silver')
    for side in (-1, 1):
        chain(g, [(side * 0.9, y + 0.6), (side * 2.2, y - 0.8), (side * 2.6, y - 3.2)], [0.6, 0.5], 'gale_feather', depth=0.6)
    y += 1.4
    GG.blade(g, L, y, ((1.2, 1.2), (2.4, 2.5, 0.2), (2.6, 2.5, 0.4), (2.2, 2.5, 0.6), (1.4, 2, 0.7), (0.7, 1.5, 0.8)), mat='gale_silver', core='gem_cyan', glow_core=True)
    return g


def gale_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    import gen_raid_gear
    chain(g, gen_raid_gear.spiral(0, 0.6, 1.0, 1.0, 0, 360, 8), 0.5, 'gale_silver', depth=0.6)
    y = plain_hilt(g, 1.8, 'gale_teal', 'gale_silver', 4.0)
    g.box('item', (-1.2, y, -0.7), (2.4, 0.9, 1.4), 'gale_silver')
    y += 0.9
    GG.blade(g, L, y, ((2.2, 2), (2.2, 2, 0.3), (1.8, 2, 0.7), (1.0, 1.6, 1.1)), mat='gale_silver', core='gem_cyan', glow_core=True)
    return g


def gale_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    g.box('item', (-0.8, 0, -0.8), (1.6, 1.2, 1.6), 'gale_silver')
    length = 30
    g.box('item', (-0.65, 1.2, -0.65), (1.3, length, 1.3), 'wood_pale', pattern=G.bands)
    g.box('item', (-0.8, 1.2 + length * 0.4, -0.8), (1.6, 4.5, 1.6), 'gale_teal', pattern=G.wrap)
    rings(g, 1.2 + length * 0.12, 1.2 + length, 7, 'gale_silver', 0.78)
    import gen_raid_gear
    y = 1.2 + length
    g.box('item', (-1.0, y, -1.0), (2.0, 1.2, 2.0), 'gale_silver')
    cy = y + 4.6
    chain(g, gen_raid_gear.spiral(0, cy, 3.6, 1.2, -90, 450, 18), [1.0] * 6 + [0.8] * 6 + [0.6] * 6, 'gale_silver', depth=0.8)   # 渦
    gem(g, 0, cy, 2.0, 'gem_cyan')
    for side in (-1, 1):
        chain(g, [(side * 1.0, y + 0.4), (side * 2.6, y - 1.4), (side * 3.0, y - 4.0)], [0.6, 0.5], 'gale_feather', depth=0.6)
    return g


# 樹根の武器
def root_coil(g, y0, y1, r, mat='root_dark', t=0.6, turns=2.0):
    n = int(turns * 8)
    pts = [(r * math.cos(2 * math.pi * turns * i / n), y0 + (y1 - y0) * i / n) for i in range(n + 1)]
    chain(g, pts, t, mat, depth=t)


def root_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    import gen_raid_gear
    chain(g, gen_raid_gear.spiral(0, 1.4, 0.4, 1.6, 90, 450, 8), 0.7, 'root_dark', depth=0.8)    # 渦の柄頭
    y = 2.6
    g.box('item', (-0.7, y, -0.7), (1.4, 5.6, 1.4), 'root_bark', pattern=G.wrap)
    root_coil(g, y, y + 5.6, 0.75)
    y += 5.6
    # 鍔: 根が左右へ広がり、刃を下から抱く。葉 2 枚と琥珀
    g.box('item', (-1.6, y, -1.0), (3.2, 1.6, 2.0), 'root_dark')
    for side in (-1, 1):
        chain(g, [(side * 1.2, y + 0.6), (side * 2.8, y + 1.0), (side * 2.2, y + 3.4), (side * 1.2, y + 4.8)], [0.9, 0.7, 0.5], 'root_dark', depth=[0.9, 0.7, 0.5])
        g.box('item', (side * 3.0 - 0.9, y + 0.6, -0.3), (1.8, 0.8, 0.6), 'root_leaf', rot=(0, 0, side * 30), pivot=(side * 3.0, y + 1.0, 0))
    g.box('item', (-0.6, y + 0.4, -1.2), (1.2, 1.0, 0.3), 'root_amber', glow=True)
    y += 1.6
    # 刃: 琥珀の結晶の刃(芯が光る)。根元の欠けと先の割れ
    GG.blade(g, L, y, ((3.6, 3), (3.8, 3), (3.6, 3, 0.2), (3.4, 3, -0.1), (3.0, 3), (2.6, 2.5, 0.2), (1.8, 2), (0.9, 1.5)), mat='root_amber', core='gem_fire', glow_core=True)
    return g


def root_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 34
    g.box('item', (-0.6, 0, -0.6), (1.2, shaft, 1.2), 'root_bark', pattern=G.bands)
    root_coil(g, 2, shaft, 0.8, turns=5.0)
    y = shaft
    g.box('item', (-1.1, y, -1.1), (2.2, 1.6, 2.2), 'root_dark')
    for side in (-1, 1):
        g.box('item', (side * 1.8 - 0.9, y + 0.6, -0.3), (1.8, 0.8, 0.6), 'root_leaf', rot=(0, 0, side * 40), pivot=(side * 1.8, y + 1.0, 0))
    y += 1.6
    GG.blade(g, L, y, ((1.6, 1.2), (2.8, 2.5), (3.0, 2.5), (2.6, 2.5), (1.6, 2), (0.8, 1.5)), mat='root_amber', core='gem_fire', glow_core=True)
    return g


def root_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    g.box('item', (-0.9, 0, -0.9), (1.8, 1.4, 1.8), 'root_dark')
    y = 1.4
    g.box('item', (-0.65, y, -0.65), (1.3, 4.0, 1.3), 'root_bark', pattern=G.wrap)
    root_coil(g, y, y + 4.0, 0.7, turns=1.5)
    y += 4.0
    g.box('item', (-1.3, y, -0.8), (2.6, 1.0, 1.6), 'root_dark')
    y += 1.0
    # 棘の刃: 木の棘の先が琥珀
    g.box('item', (-0.9, y, -0.5), (1.8, 4.0, 1.0), 'root_dark', pattern=G.ridge)
    g.box('item', (-0.6, y + 4.0, -0.4), (1.2, 2.2, 0.8), 'root_amber', glow=True)
    g.box('item', (-0.3, y + 6.2, -0.25), (0.6, 1.4, 0.5), 'root_amber', glow=True)
    for side in (-1, 1):
        g.box('item', (side * 0.9 - 0.3, y + 1.4, -0.3), (0.6, 1.6, 0.6), 'root_dark', rot=(0, 0, -side * 40), pivot=(side * 0.9, y + 1.4, 0))
    return g


def root_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    length = 28
    chain(g, [(0, 0), (0.4, 8), (-0.3, 16), (0.3, 24), (0, length)], [1.6, 1.5, 1.4, 1.4], 'root_bark', depth=[1.6, 1.5, 1.4, 1.4])
    root_coil(g, 3, length - 2, 0.9, turns=4.0)
    y = length
    # 杖頭: 3 本の根が分かれて上で琥珀の種を抱く。根の先に葉
    for side, lean in ((-1, 1.0), (1, 1.0), (0, 0.0)):
        if side == 0:
            chain(g, [(0, y), (0.6, y + 3.0), (0, y + 8.2)], [1.0, 0.8], 'root_dark', depth=[1.0, 0.8], z=-0.9)
        else:
            chain(g, [(0, y), (side * 2.8, y + 2.6), (side * 3.0, y + 6.2), (side * 1.2, y + 8.6)], [1.0, 0.9, 0.7], 'root_dark', depth=[1.0, 0.9, 0.7])
            g.box('item', (side * 3.2 - 0.9, y + 6.4, -0.3), (1.8, 0.8, 0.6), 'root_leaf', rot=(0, 0, side * 50), pivot=(side * 3.2, y + 6.8, 0))
    gem(g, 0, y + 4.8, 3.2, 'root_amber')
    g.box('item', (-0.3, y + 8.6, -0.3), (0.6, 1.4, 0.6), 'root_leaf')
    return g


MAKERS.update({
    'gale': dict(sword=gale_sword, spear=gale_spear, dagger=gale_dagger, staff=gale_staff),
    'root': dict(sword=root_sword, spear=root_spear, dagger=root_dagger, staff=root_staff),
})


# ================================================================== 闘技場の印の交換の見た目(依頼者の指示 2026-11-27「剣闘士の見た目装備」。arena/ArenaTrade)
#   gladiator 剣闘士: ローマの剣闘士(ムルミッロ)の考え方。つば広の青銅の兜・格子の面・高い赤い羽根の前立て。
#             右腕だけの段の腕当て(マニカ)・左肩の高い肩当て(ガレルス)・革の十字の帯と胸の円盤・鋲の太い帯。
#             左脚だけの青銅の脛当て(オクレア)・右脚は布の巻き・革紐のサンダル。武器はグラディウス・三叉の槍・腰のくびれた短剣・
#             赤い旗を下げた青銅の鷲の杖(軍の旗竿の考え方)。
#   champion  闘技場の覇者: 勝者の金と紫。金の月桂冠と額の紅玉、金の胸甲(胸と腹の筋の段)・紫の房の垂れ(プテルゲス)・背の紫の長いマント・
#             金の留め具、白い衣の紫の筋、両脚の金の脛当て。武器は金と月桂樹の鍔の剣・紫の飾り布の金の三叉・金の短剣・
#             月桂冠を抱く金の鷲の杖。
#   帽子・外套: 月桂冠(兜だけ)・獅子の毛皮(鎧の上から羽織る。鬣が肩を覆い、頭は背の上)。
#   実物の考え方だけを借りる(形は写さない)。形・色・名前は私の判断。
G.MATS.update({
    'glad_bronze': ((190, 132, 66), 'metal'),
    'glad_bronze_dark': ((120, 80, 44), 'metal'),
    'glad_red': ((168, 42, 38), 'cloth'),
    'glad_plume': ((204, 46, 40), 'fur'),
    'glad_leather': ((122, 82, 50), 'leather'),
    'glad_linen': ((226, 214, 188), 'cloth'),
    'champ_gold': ((236, 192, 82), 'metal'),
    'champ_purple': ((98, 40, 124), 'cloth'),
    'champ_white': ((236, 232, 222), 'cloth'),
    'laurel': ((98, 150, 70), 'cloth'),
    'laurel_gold': ((214, 176, 70), 'metal'),
    'lion_fur': ((198, 152, 86), 'fur'),
    'lion_mane': ((136, 88, 46), 'fur'),
    'lion_nose': ((70, 48, 40), 'leather'),
})
SAMPLES.update({
    'gladiator': dict(region='calm', bow='recurve',
                      mats=dict(metal='glad_bronze', metal2='glad_bronze_dark', trim='glad_bronze', leather='glad_leather', leather2='glad_leather',
                                cloth='glad_red', wood='wood_pale', gem='gem_red')),
    'champion': dict(region='calm', bow='long',
                     mats=dict(metal='champ_gold', metal2='champ_purple', trim='champ_gold', leather='champ_purple', leather2='champ_purple',
                               cloth='champ_white', wood='wood_dark', gem='ruby')),
})
NAMES.update({'sample_gladiator': ('剣闘士', '剣闘士'), 'sample_champion': ('覇者', '覇者')})


def laurel_ring(a, bone, y, r, mat, n=14, leaf=1.4):
    """頭のまわりの月桂の輪(葉は斜めに 2 枚ずつ)。前の真ん中は空ける。"""
    for i in range(n):
        ang = 2 * math.pi * (i + 0.5) / n
        if abs(math.sin(ang / 2)) < 0.12:    # 前(-z)の真ん中は空ける
            continue
        x, z = r * math.sin(ang), -r * math.cos(ang)
        deg = -math.degrees(ang)
        for k, tilt in ((0, 35), (1, -35)):
            a.box(bone, (x - leaf / 2, y + k * 0.7, z - 0.25), (leaf, 0.7, 0.5), mat, rot=(0, deg, tilt), pivot=(x, y + k * 0.7, z))


def gladiator_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    br, brd, red, lea, lin = 'glad_bronze', 'glad_bronze_dark', 'glad_red', 'glad_leather', 'glad_linen'
    # 兜: 青銅の鉢・つば広・首の後ろの覆い・格子の面・前から後ろへ高い赤い羽根の前立て(後ろへ垂れる)
    a.box(h, (-4.8, 29.4, -4.8), (9.6, 3.2, 9.6), br, pattern=border(rgb(brd)))
    a.box(h, (-6.0, 28.6, -6.0), (12.0, 0.8, 12.0), br)
    a.box(h, (-4.8, 24.0, 3.8), (9.6, 5.4, 1.0), br)
    a.box(h, (-4.8, 24.0, -4.6), (1.0, 5.4, 8.4), br)
    a.box(h, (3.8, 24.0, -4.6), (1.0, 5.4, 8.4), br)
    a.box(h, (-4.6, 24.2, -5.0), (9.2, 0.8, 0.6), brd)
    for x in (-3.3, -1.65, 0.0, 1.65, 3.3):
        a.box(h, (x - 0.3, 24.8, -5.1), (0.6, 3.8, 0.5), brd)
    for y in (25.9, 27.2):
        a.box(h, (-4.0, y, -5.1), (8.0, 0.5, 0.5), brd)
    a.box(h, (-0.8, 32.4, -4.4), (1.6, 1.4, 9.0), brd)
    for k in range(7):
        z = -4.4 + k * 1.35
        hh = 3.0 + 2.2 * math.sin(math.pi * (k + 0.5) / 7)
        a.box(h, (-1.4, 33.6, z), (2.8, hh, 1.45), 'glad_plume')
    a_path(a, h, [(0, 35.4, 4.6), (0, 33.6, 7.0), (0, 31.0, 8.4), (0, 28.6, 8.8)], 1.8, 'glad_plume')
    # 胴: 赤い短衣・革の十字の帯と胸の青銅の円盤・鋲の太い帯・前に下がる白い腰布(赤い縁)
    a.box(b, (-4.6, 12, -2.6), (9.2, 12, 5.2), red)
    for zz in (-2.9, 2.9):
        a_seg(a, b, (-4.4, 23.4, zz), (4.4, 13.8, zz), 1.0, lea)
        a_seg(a, b, (4.4, 23.4, zz), (-4.4, 13.8, zz), 1.0, lea)
    a.box(b, (-1.2, 17.4, -3.5), (2.4, 2.4, 0.6), br, rot=(0, 0, 45), pivot=(0, 18.6, -3.2))
    a.box(b, (-4.9, 11.4, -2.9), (9.8, 2.8, 5.8), lea)
    for x in (-4.0, -2.0, 0.0, 2.0, 4.0):
        a.box(b, (x - 0.4, 12.4, -3.15), (0.8, 0.8, 0.3), br)
    a.box(b, (-2.4, 7.4, -3.0), (4.8, 4.2, 0.5), lin, pattern=border(rgb(red)))
    # 左肩: 高い青銅の肩当て(首の横に立つ縁)。右腕: 段の腕当て(革と青銅が交互)
    a.box('armorLeftArm', (3.6, 20.2, -3.0), (5.8, 3.6, 6.0), br, pattern=border(rgb(brd)))
    a.box('armorLeftArm', (3.4, 23.4, -3.0), (1.0, 4.6, 6.0), br, pattern=border(rgb(brd)))
    a.box('armorLeftArm', (4.0, 12.2, -2.5), (5.0, 8.0, 5.0), lin)
    for k in range(6):
        a.box(R, (-8.8, 11.6 + k * 1.75, -2.8), (5.6, 1.5, 5.6), lea if k % 2 else br)
    a.box(R, (-9.2, 21.6, -3.1), (6.2, 2.6, 6.2), br, pattern=border(rgb(brd)))
    # 脚: 右は布の巻き、左は青銅の脛当て(膝の円)
    a.box(RL, (-4.2, 3.0, -2.2), (4.2, 9.0, 4.4), lin)
    for yy in (4.0, 6.0, 8.0):
        a.box(RL, (-4.3, yy, -2.3), (4.4, 0.7, 4.6), lea)
    a.box('armorLeftLeg', (0.0, 3.0, -2.2), (4.2, 9.0, 4.4), lin)
    a.box('armorLeftLeg', (-0.1, 2.6, -2.9), (4.4, 7.4, 1.2), br, pattern=border(rgb(brd)))
    a.box('armorLeftLeg', (1.0, 8.6, -3.3), (2.2, 2.2, 0.6), brd)
    # 靴: 革紐のサンダル
    a.pair(RB, (-4.3, 0, -2.6), (4.3, 0.9, 4.9), lea)
    for y in (1.4, 2.6, 3.6):
        a.pair(RB, (-4.35, y, -2.65), (4.4, 0.5, 5.0), lea)
    return a


def champion_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    gold, pur, wht = 'champ_gold', 'champ_purple', 'champ_white'
    gc = rgb(gold)
    # 頭: 金の月桂冠と額の紅玉(兜の鉢は無い)
    a.box(h, (-4.7, 29.0, -4.7), (9.4, 0.8, 9.4), gold)
    laurel_ring(a, h, 29.2, 5.1, 'laurel_gold')
    a.box(h, (-0.8, 29.0, -5.3), (1.6, 1.6, 0.6), 'ruby', rot=(0, 0, 45), pivot=(0, 29.8, -5.0), glow=True)
    # 胴: 白い衣の紫の筋・金の胸甲(胸と腹の段)・紫の房の垂れ・背の紫の長いマントと金の留め具
    a.box(b, (-4.6, 12, -2.6), (9.2, 12, 5.2), wht)
    a.box(b, (-4.8, 14.0, -2.9), (9.6, 10.0, 5.8), gold, pattern=border(rgb(gold, 5)))
    for x in (-2.3, 2.3):
        a.box(b, (x - 2.0, 19.6, -3.3), (4.0, 2.8, 0.5), gold)
    for y in (14.8, 16.4, 18.0):
        for x in (-1.2, 1.2):
            a.box(b, (x - 1.0, y, -3.2), (2.0, 1.2, 0.4), gold)
    for k in range(8):
        x = -4.2 + k * 1.2
        a.box(b, (x, 9.4, -3.0), (1.0, 4.6, 0.5), pur)
        a.box(b, (x, 9.0, -3.05), (1.0, 0.6, 0.55), gold)
        a.box(b, (x, 9.4, 2.5), (1.0, 4.6, 0.5), pur)
    a.box(b, (-4.9, 13.4, -2.9), (9.8, 1.0, 5.8), pur)
    a.box(b, (-4.6, 2.6, 3.2), (9.2, 21.4, 0.8), pur, rot=(8, 0, 0), pivot=(0, 24.0, 3.2))   # 背の紫の長いマント(少し後ろへ流れる)
    a.box(b, (-4.8, 22.4, 2.8), (9.6, 1.6, 1.2), gold)
    for s in (-1, 1):
        a.box(b, (s * 3.6 - 0.9, 22.6, -3.4), (1.8, 1.8, 0.6), gold, rot=(0, 0, 45), pivot=(s * 3.6, 23.5, -3.1))
    # 肩と腕: 金の丸い肩当てと紫の房・白い袖・金の腕輪
    a.pair(R, (-9.0, 20.4, -3.1), (5.6, 3.6, 6.2), gold, pattern=border(rgb(pur)))
    for k in range(4):
        a.pair(R, (-9.0 + k * 1.3, 18.2, -3.2), (1.0, 2.4, 0.5), pur)
    a.pair(R, (-8.5, 15.0, -2.5), (5.0, 5.0, 5.0), wht)
    a.pair(R, (-8.6, 12.0, -2.6), (5.2, 2.6, 5.2), gold, pattern=border(rgb(gold, 5), top=True))
    # 脚: 白い脚衣・金の脛当て(膝の獅子の顔の代わりに紅玉)
    a.pair(RL, (-4.2, 3.0, -2.2), (4.2, 9.0, 4.4), wht)
    a.pair(RL, (-4.3, 2.6, -2.9), (4.4, 7.0, 1.2), gold, pattern=border(rgb(gold, 5)))
    a.pair(RL, (-2.7, 8.2, -3.3), (1.2, 1.2, 0.5), 'ruby', glow=True)
    # 靴: 金の縁のサンダル
    a.pair(RB, (-4.3, 0, -2.6), (4.3, 1.0, 4.9), 'glad_leather')
    for y in (1.6, 3.0):
        a.pair(RB, (-4.35, y, -2.65), (4.4, 0.6, 5.0), gold)
    return a


ARMOR.update({'gladiator': gladiator_armor, 'champion': champion_armor})


def gladius(g, L, mat, trim, grip, pommel_mat, ruby=None):
    """グラディウス: 丸い柄頭・溝の握り・幅の広い短い刃と三角の切っ先。"""
    g.box('item', (-1.4, 0, -1.2), (2.8, 1.8, 2.4), pommel_mat)
    y = plain_hilt(g, 1.8, grip, trim, 4.6)
    g.box('item', (-2.0, y, -1.0), (4.0, 1.2, 2.0), trim)
    if ruby:
        g.box('item', (-0.5, y + 0.1, -1.25), (1.0, 1.0, 0.3), ruby, glow=True)
    return y + 1.2


def gladiator_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    y = gladius(g, L, 'steel', 'glad_bronze', 'glad_leather', 'glad_bronze')
    GG.blade(g, L, y, ((3.0, 3), (3.0, 3), (2.8, 3), (3.0, 3), (2.4, 1.5), (1.4, 1.5), (0.6, 1.2)), mat='steel')
    return g


def trident(g, y, mat, tip, ribbon=None):
    """三叉の頭: 横の受けと 3 本の歯(真ん中が長い)、歯の根元の返し。"""
    g.box('item', (-3.0, y, -0.7), (6.0, 1.2, 1.4), mat)
    for x, ln in ((-2.6, 6.0), (0.0, 8.0), (2.6, 6.0)):
        g.box('item', (x - 0.45, y + 1.2, -0.45), (0.9, ln, 0.9), mat)
        g.box('item', (x - 0.6, y + 1.2 + ln, -0.4), (1.2, 1.6, 0.8), tip, rot=(0, 0, 45), pivot=(x, y + 1.2 + ln + 0.4, 0))
        g.box('item', (x - 1.0, y + ln - 0.6, -0.3), (0.8, 0.8, 0.6), tip, rot=(0, 0, 45), pivot=(x - 0.6, y + ln - 0.2, 0))
    if ribbon:
        chain(g, [(0.9, y - 0.2), (2.4, y - 2.6), (1.8, y - 5.4), (3.0, y - 8.0)], [0.9, 0.8, 0.6], ribbon, depth=0.3)


def gladiator_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 33
    g.box('item', (-0.55, 0, -0.55), (1.1, shaft, 1.1), 'wood_pale', pattern=G.bands)
    rings(g, 3, shaft - 2, 8, 'glad_bronze', 0.68)
    g.box('item', (-0.8, shaft - 0.6, -0.8), (1.6, 1.2, 1.6), 'glad_bronze_dark')
    trident(g, shaft + 0.6, 'glad_bronze', 'steel')
    return g


def pugio(g, L, trim, grip):
    """腰のくびれた短剣(柄の真ん中が膨らむ)。"""
    g.box('item', (-1.1, 0, -0.9), (2.2, 1.2, 1.8), trim)
    g.box('item', (-0.7, 1.2, -0.7), (1.4, 1.6, 1.4), grip)
    g.box('item', (-0.95, 2.8, -0.8), (1.9, 0.9, 1.6), trim)
    g.box('item', (-0.7, 3.7, -0.7), (1.4, 1.6, 1.4), grip)
    g.box('item', (-1.6, 5.3, -0.8), (3.2, 0.9, 1.6), trim)
    return 6.2


def gladiator_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    y = pugio(g, L, 'glad_bronze', 'glad_leather')
    GG.blade(g, L, y, ((2.6, 1.6), (2.0, 1.4), (2.4, 1.6), (1.6, 1.2), (0.7, 1.0)), mat='steel')
    return g


def eagle(g, y, mat, wing_mat, gem_mat=None):
    """杖頭の鷲: 胴と頭、上へ開く翼(段の羽根)。"""
    g.box('item', (-1.0, y, -1.0), (2.0, 3.0, 2.0), mat)
    g.box('item', (-0.7, y + 3.0, -1.2), (1.4, 1.6, 1.6), mat)
    g.box('item', (-0.3, y + 3.4, -1.9), (0.6, 0.6, 0.8), mat)
    for side in (-1, 1):
        chain(g, [(side * 0.8, y + 2.2), (side * 2.6, y + 3.6), (side * 4.2, y + 5.8), (side * 4.8, y + 8.0)], [1.2, 1.0, 0.8], wing_mat, depth=0.6)
        for k in range(3):
            g.box('item', (side * (2.2 + k * 0.9) - 0.35, y + 1.4 + k * 1.2, -0.3), (0.7, 2.6, 0.6), wing_mat, rot=(0, 0, side * (25 + k * 8)), pivot=(side * (2.2 + k * 0.9), y + 1.4 + k * 1.2, 0))
    if gem_mat:
        gem(g, 0, y + 1.4, 1.4, gem_mat)


def gladiator_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    length = 30
    g.box('item', (-0.65, 0, -0.65), (1.3, length, 1.3), 'wood_pale', pattern=G.bands)
    rings(g, 2, length, 9, 'glad_bronze', 0.8)
    y = length
    g.box('item', (-3.2, y - 1.2, -0.45), (6.4, 0.9, 0.9), 'glad_bronze_dark')      # 旗の横木
    g.box('item', (-3.0, y - 7.6, -0.2), (6.0, 6.4, 0.4), 'glad_red', pattern=border(rgb('glad_bronze'), top=True))   # 赤い旗
    for x in (-2.4, 0.0, 2.4):
        g.box('item', (x - 0.3, y - 8.4, -0.25), (0.6, 0.8, 0.5), 'glad_bronze')
    eagle(g, y, 'glad_bronze', 'glad_bronze')
    return g


def champion_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    g.box('item', (-1.4, 0, -1.2), (2.8, 1.8, 2.4), 'champ_gold')
    gem(g, 0, 0.9, 1.0, 'ruby')
    y = plain_hilt(g, 1.8, 'champ_purple', 'champ_gold', 4.8)
    g.box('item', (-2.2, y, -1.0), (4.4, 1.2, 2.0), 'champ_gold')
    for side in (-1, 1):   # 月桂の鍔: 葉が上へ反る
        for k in range(3):
            g.box('item', (side * (1.8 + k * 0.9) - 0.6, y + 0.6 + k * 0.7, -0.3), (1.2, 0.6, 0.6), 'laurel_gold', rot=(0, 0, side * (30 + k * 15)), pivot=(side * (1.8 + k * 0.9), y + 0.9 + k * 0.7, 0))
    g.box('item', (-0.5, y + 0.1, -1.25), (1.0, 1.0, 0.3), 'ruby', glow=True)
    y += 1.2
    GG.blade(g, L, y, ((3.2, 3), (3.2, 3), (3.0, 3), (3.2, 3), (2.6, 1.5), (1.6, 1.5), (0.7, 1.2)), mat='steel', core='champ_gold')
    return g


def champion_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 33
    g.box('item', (-0.55, 0, -0.55), (1.1, shaft, 1.1), 'wood_dark', pattern=G.bands)
    rings(g, 3, shaft - 2, 6, 'champ_gold', 0.68)
    g.box('item', (-0.9, shaft - 0.6, -0.9), (1.8, 1.2, 1.8), 'champ_gold')
    trident(g, shaft + 0.6, 'champ_gold', 'champ_gold', ribbon='champ_purple')
    return g


def champion_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    y = pugio(g, L, 'champ_gold', 'champ_purple')
    g.box('item', (-0.45, y - 0.8, -0.95), (0.9, 0.9, 0.3), 'ruby', glow=True)
    GG.blade(g, L, y, ((2.6, 1.6), (2.0, 1.4), (2.4, 1.6), (1.6, 1.2), (0.7, 1.0)), mat='steel', core='champ_gold')
    return g


def champion_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    length = 30
    g.box('item', (-0.65, 0, -0.65), (1.3, length, 1.3), 'wood_dark', pattern=G.bands)
    rings(g, 2, length, 6, 'champ_gold', 0.8)
    y = length
    import gen_raid_gear
    chain(g, [(p[0], p[1]) for p in gen_raid_gear.spiral(0, y - 2.0, 3.2, 3.2, -80, 260, 14)], 0.9, 'laurel_gold', depth=0.7)   # 鷲が抱く月桂冠
    eagle(g, y, 'champ_gold', 'champ_gold', gem_mat='ruby')
    chain(g, [(0.9, y - 0.4), (2.0, y - 3.2), (1.2, y - 6.0), (2.2, y - 8.6)], [0.9, 0.8, 0.6], 'champ_purple', depth=0.3)
    return g


MAKERS.update({
    'gladiator': dict(sword=gladiator_sword, spear=gladiator_spear, dagger=gladiator_dagger, staff=gladiator_staff),
    'champion': dict(sword=champion_sword, spear=champion_spear, dagger=champion_dagger, staff=champion_staff),
})


def hat_laurel(a):
    h = 'armorHead'
    a.box(h, (-4.7, 29.0, -4.7), (9.4, 0.6, 9.4), 'laurel')
    laurel_ring(a, h, 29.1, 5.1, 'laurel')
    for s in (-1, 1):   # 後ろで結んだ紐の端
        a.box(h, (s * 0.8 - 0.3, 26.6, 4.9), (0.6, 2.6, 0.3), 'champ_gold', rot=(0, 0, s * 12), pivot=(s * 0.8, 29.0, 5.0))


def cloak_lion(a):
    b = 'armorBody'
    # 背に垂れる毛皮・肩を覆う鬣・背の上の獅子の頭・胸の前で結んだ前脚
    a.box(b, (-5.0, 6.0, 2.8), (10.0, 18.0, 1.2), 'lion_fur', pattern=G.ridge)
    a.box(b, (-5.6, 20.4, -3.6), (11.2, 4.4, 7.6), 'lion_mane', pattern=G.ridge)
    for s in (-1, 1):
        a.box(b, (s * 4.4 - 1.4, 19.0, -3.2), (2.8, 3.0, 6.6), 'lion_mane', pattern=G.ridge)
        a_seg(a, b, (s * 4.0, 21.0, -3.3), (s * 0.6, 17.0, -3.4), 1.6, 'lion_fur')
    a.box(b, (-1.0, 16.4, -3.8), (2.0, 1.6, 0.8), 'lion_nose')
    a.box(b, (-3.2, 22.6, 3.6), (6.4, 4.4, 2.8), 'lion_fur')                       # 頭(背の上)
    a.box(b, (-4.4, 21.6, 3.4), (8.8, 6.4, 1.2), 'lion_mane', pattern=G.ridge)
    a.box(b, (-1.2, 23.2, 6.2), (2.4, 1.6, 0.8), 'lion_nose')
    for s in (-1, 1):
        a.box(b, (s * 2.2 - 0.6, 26.8, 4.0), (1.2, 1.2, 1.0), 'lion_mane')


PIECES.update({
    'hat_laurel': ('helm', hat_laurel, '月桂冠'),
    'cloak_lion': ('armor', cloak_lion, '獅子の毛皮'),
})
for _k in ('hat_laurel', 'cloak_lion'):
    NAMES['sample_' + _k] = (PIECES[_k][2], PIECES[_k][2])

# 見た目装備を足す(翼・背嚢・矢筒・尻尾・ズボン・靴・帽子。依頼者の指示 2026-12-08。形は tools/gen_cosmetics_hd.py。並びの最後 = 他の見た目の番号は変わらない)
import gen_cosmetics_hd  # noqa: E402
gen_cosmetics_hd.register(G)
for _k, (_slot, _fn, _name) in gen_cosmetics_hd.NEW.items():
    PIECES[_k] = (_slot, None, _name)
    NAMES['sample_' + _k] = (_name, _name)


# ================================================================== 上へ登るダンジョン 5 つの交換の見た目(2026-11-29。world/DungeonTrade.LOOKS)
#   verdigris 緑青(倒れかけた巨像): 緑青の銅の板金に砂色の衣と赤い襷。兜は城壁の冠(胸壁の歯)。武器は幅広の青銅の大刃・葉の穂先・鎌の短剣・冠の環の杖。
#   koi       氷瀑(凍った大滝): 白と紅の錦の鱗の衣に氷の板。兜に氷の角とたてがみ、肩に鰭。武器は氷の刃に紅の巻き・鰭の穂先・氷柱の短剣・髭の垂れる杖。
#   bones     骸骨(巨獣の骸): 骨の板(胸は肋骨)・苔・青い魂の火。兜は角のある獣の頭骨。武器は顎の刃・牙の穂先・骨の短剣・頭骨と魂の火の杖。
#   elder     千年樹(千年樹の洞): 樹皮と苔に、ツツジの花と金の糸。額に琥珀の 8 つの目。武器は若葉の刃・葉の穂先・黒い牙の短剣・花の咲く杖。
#   warden    空守り(浮き島の連なり): 黒石と金に紫の核。肩は鎖で吊った屋根瓦、兜に尖塔の角。武器は黒石の刃と紫の芯・尖塔の槍・黒石の短剣・瓦の環に浮く核の杖。
G.MATS.update({
    'verd_copper': ((78, 156, 128), 'metal'),
    'verd_dark': ((52, 110, 92), 'metal'),
    'verd_sand': ((206, 178, 126), 'cloth'),
    'verd_red': ((166, 52, 40), 'cloth'),
    'verd_bronze': ((176, 122, 66), 'metal'),
    'koi_white': ((236, 232, 222), 'cloth'),
    'koi_red': ((210, 70, 46), 'cloth'),
    'koi_ice': ((168, 214, 246), 'gem'),
    'koi_silver': ((200, 214, 226), 'metal'),
    'koi_gold': ((222, 184, 90), 'metal'),
    'bone_white': ((226, 218, 196), 'bone'),
    'bone_stain': ((150, 120, 92), 'bone'),
    'bone_moss': ((84, 106, 56), 'fur'),
    'bone_mud': ((110, 84, 64), 'leather'),
    'soul_cyan': ((120, 226, 240), 'gem'),
    'elder_bark': ((88, 64, 42), 'wood'),
    'elder_moss': ((86, 124, 56), 'fur'),
    'elder_leaf': ((104, 170, 70), 'gem'),
    'elder_bloom': ((214, 128, 196), 'cloth'),
    'elder_silk': ((232, 206, 112), 'cloth'),
    'elder_amber': ((246, 182, 70), 'gem'),
    'ward_stone': ((60, 54, 64), 'metal'),
    'ward_grey': ((128, 124, 120), 'metal'),
    'ward_gold': ((212, 172, 80), 'metal'),
    'ward_core': ((180, 90, 255), 'gem'),
    'ward_cloth': ((70, 64, 78), 'cloth'),
})
SAMPLES.update({
    'verdigris': dict(region='calm', bow='recurve',
                      mats=dict(metal='verd_copper', metal2='verd_dark', trim='verd_bronze', leather='leather_sand', leather2='verd_red',
                                cloth='verd_sand', wood='wood_pale', gem='gem_fire')),
    'koi': dict(region='glacie', bow='long',
                mats=dict(metal='koi_silver', metal2='koi_ice', trim='koi_gold', leather='leather_dark', leather2='koi_red',
                          cloth='koi_white', wood='wood_pale', gem='koi_ice')),
    'bones': dict(region='nocte', bow='recurve',
                  mats=dict(metal='bone_white', metal2='bone_stain', trim='bone_stain', leather='bone_mud', leather2='bone_mud',
                            cloth='bone_moss', wood='bone_stain', gem='soul_cyan')),
    'elder': dict(region='elda', bow='long',
                  mats=dict(metal='elder_bark', metal2='elder_moss', trim='elder_silk', leather='elder_bark', leather2='elder_bark',
                            cloth='elder_moss', wood='elder_bark', gem='elder_amber')),
    'warden': dict(region='nocte', bow='recurve',
                   mats=dict(metal='ward_stone', metal2='ward_grey', trim='ward_gold', leather='ward_cloth', leather2='ward_cloth',
                             cloth='ward_cloth', wood='ward_stone', gem='ward_core')),
})
NAMES.update({'sample_verdigris': ('緑青', '緑青'), 'sample_koi': ('氷瀑', '氷瀑'), 'sample_bones': ('骸骨', '骸骨'),
              'sample_elder': ('千年樹', '千年樹'), 'sample_warden': ('空守り', '空守り')})


def a_beads(a, bone, pts, t, mat, glow=False):
    """点を結ぶ線に沿って小さな箱を詰めて並べる(上下に強く曲がる角・髭。回転の向きに頼らない)。"""
    for (x0, y0, z0), (x1, y1, z1) in zip(pts, pts[1:]):
        n = max(1, int(math.dist((x0, y0, z0), (x1, y1, z1)) / (t * 0.6)))
        for i in range(n + 1):
            f = i / n
            x, y, z = x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, z0 + (z1 - z0) * f
            a.box(bone, (x - t / 2, y - t / 2, z - t / 2), (t, t, t), mat, glow=glow)


def verdigris_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    cu, dk, sand, red, brz = 'verd_copper', 'verd_dark', 'verd_sand', 'verd_red', 'verd_bronze'
    # 兜: 緑青の鉢と頬当て、城壁の冠(8 つの塔の歯)、額の赤い石
    a.box(h, (-4.8, 29.6, -4.8), (9.6, 2.6, 9.6), cu, pattern=G.rivets)
    a.box(h, (-4.8, 24.6, 3.8), (9.6, 5.0, 1.0), cu)
    for s in (-1, 1):
        a.box(h, (s * 4.3 - 0.5, 24.6, -4.6), (1.0, 5.0, 8.4), cu)
        a.box(h, (s * 3.4 - 0.6, 24.6, -4.9), (1.2, 3.0, 1.2), dk)                       # 頬当て
    a.box(h, (-5.0, 32.0, -5.0), (10.0, 1.0, 10.0), brz)
    for i in range(8):
        ang = i * math.pi / 4
        x, z = 4.4 * math.cos(ang), 4.4 * math.sin(ang)
        a.box(h, (x - 0.8, 33.0, z - 0.8), (1.6, 2.0, 1.6), cu if i % 2 else dk)
    a.box(h, (-0.7, 30.4, -5.2), (1.4, 1.4, 0.5), 'gem_fire', glow=True)
    # 胴: 緑青の胸当て(段の板)・砂色の衣・赤い襷(右肩から左腰)
    a.box(b, (-4.7, 12, -2.8), (9.4, 12, 5.6), sand, pattern=border(rgb(red, 5)))
    a.box(b, (-4.8, 16.0, -3.0), (9.6, 8.0, 1.0), cu, pattern=G.lames)
    a.box(b, (-4.8, 16.0, 2.2), (9.6, 8.0, 1.0), cu, pattern=G.lames)
    a_seg(a, b, (-4.6, 23.6, -3.2), (4.4, 12.6, -3.2), 1.8, red)
    a_seg(a, b, (-4.6, 23.6, 3.2), (4.4, 12.6, 3.2), 1.8, red)
    a.box(b, (-4.9, 12.2, -3.0), (9.8, 1.6, 6.0), brz)
    # 肩: 3 枚重ねの肩当て(緑青と青銅の縁)
    for k in range(3):
        a.pair(R, (-9.6 + k * 0.4, 22.4 - k * 1.4, -3.2), (6.0 - k * 0.6, 1.6, 6.4), cu if k % 2 == 0 else dk, pattern=border(rgb(brz)))
    a.pair(R, (-8.5, 12.0, -2.5), (5.0, 8.4, 5.0), sand)
    a.pair(R, (-8.7, 12.0, -2.7), (5.4, 3.6, 5.4), cu, pattern=border(rgb(brz), top=True))
    # 脚: 石の襞のような草摺(緑青の板を並べる)・脛当て
    for k in range(3):
        a.pair(RL, (-4.5 + k * 1.5, 7.2, -2.9), (1.4, 4.8, 5.8), cu if k % 2 == 0 else dk)
    a.pair(RL, (-4.3, 2.6, -2.8), (4.4, 4.6, 0.8), cu, pattern=G.ridge)
    # 靴: 革のサンダルに緑青の脛の縁
    a.pair(RB, (-4.3, 0, -2.6), (4.3, 3.6, 4.9), 'leather_sand')
    a.pair(RB, (-4.4, 3.0, -2.8), (4.5, 0.9, 5.2), brz)
    return a


def koi_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    wh, red, ice, sil, gold = 'koi_white', 'koi_red', 'koi_ice', 'koi_silver', 'koi_gold'
    # 兜: 白い鉢に紅の丹頂・氷の角(後ろへ反る)・後ろに氷のたてがみ・左右に金の髭
    a.box(h, (-4.8, 29.6, -4.8), (9.6, 2.6, 9.6), wh, pattern=GG.scales)
    a.box(h, (-2.6, 31.6, -3.6), (5.2, 0.8, 4.0), red)
    a.box(h, (-4.8, 24.6, 3.8), (9.6, 5.0, 1.0), wh)
    for s in (-1, 1):
        a.box(h, (s * 4.3 - 0.5, 24.6, -4.6), (1.0, 5.0, 8.4), wh)
        a_beads(a, h, [(s * 2.6, 32.2, -1.0), (s * 3.6, 35.0, 1.0), (s * 4.0, 37.0, 3.6)], 1.0, ice, glow=True)
        a_beads(a, h, [(s * 3.2, 27.0, -4.8), (s * 4.6, 25.4, -5.4), (s * 5.4, 23.2, -5.0)], 0.5, gold)
    for k in range(4):
        a.box(h, (-2.4 + k * 1.4, 28.0 + k % 2, 4.6), (0.9, 4.0 - (k % 2), 1.6), ice, rot=(-30, 0, 0), pivot=(0, 30, 4.8), glow=True)
    # 胴: 錦の鱗(白に紅の斑)・氷の胸の板・金の帯
    a.box(b, (-4.6, 12, -2.6), (9.2, 12, 5.2), wh, pattern=border(rgb(red, 5)))
    for (x, y) in ((-3.5, 19.0), (1.0, 15.0), (2.0, 21.0)):
        a.box(b, (x, y, -2.9), (2.6, 2.4, 0.4), red)
    a.box(b, (-3.0, 17.0, -3.2), (6.0, 6.0, 0.6), ice)
    a.box(b, (-4.8, 12.3, -2.8), (9.6, 1.4, 5.6), gold)
    # 肩: 鰭の肩当て(紅の膜に氷の縁、後ろへ流れる)
    a.pair(R, (-9.2, 20.6, -3.0), (5.4, 3.0, 6.0), wh)
    a.pair(R, (-10.2, 21.0, -1.0), (1.0, 4.0, 6.0), red, rot=(-25, 0, 0), pivot=(-9.7, 21.0, 0))
    a.pair(R, (-10.3, 24.6, 2.6), (1.0, 1.0, 3.4), ice, rot=(-25, 0, 0), pivot=(-9.7, 21.0, 0), glow=True)
    a.pair(R, (-8.5, 12.0, -2.5), (5.0, 8.4, 5.0), wh)
    a.pair(R, (-8.7, 12.0, -2.7), (5.4, 3.0, 5.4), sil, pattern=border(rgb(gold), top=True))
    # 脚: 白い脚衣に紅の巻き・氷の膝
    a.pair(RL, (-4.2, 3.0, -2.2), (4.2, 9.0, 4.4), wh)
    for yy in (4.6, 8.2):
        a.pair(RL, (-4.3, yy, -2.3), (4.4, 0.9, 4.6), red)
    a.pair(RL, (-3.3, 6.0, -2.8), (2.4, 2.0, 0.6), ice, glow=True)
    # 靴: 銀の靴に踝の小さな鰭
    a.pair(RB, (-4.3, 0, -2.6), (4.3, 3.8, 4.9), sil)
    a.pair(RB, (-4.8, 2.0, 0.6), (0.5, 2.0, 3.0), red, rot=(-20, 0, 0), pivot=(-4.6, 2.0, 0.6))
    return a


def bones_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    bw, st, moss, mud, soul = 'bone_white', 'bone_stain', 'bone_moss', 'bone_mud', 'soul_cyan'
    # 兜: 獣の頭骨(上顎が額を覆う・眼窩に魂の火・後ろへ反る 2 本の角)
    a.box(h, (-4.8, 29.0, -5.6), (9.6, 3.2, 10.4), bw)
    a.box(h, (-3.6, 27.6, -7.6), (7.2, 2.4, 2.6), bw)                                     # 鼻面
    for s in (-1, 1):
        a.box(h, (s * 2.6 - 0.9, 29.4, -5.9), (1.8, 1.4, 0.6), soul, glow=True)          # 眼窩の火
        a.box(h, (s * 4.3 - 0.5, 24.6, -4.6), (1.0, 4.6, 8.4), bw)
        a_beads(a, h, [(s * 3.6, 31.6, -1.0), (s * 5.6, 33.6, 1.0), (s * 6.4, 36.0, 3.6), (s * 5.6, 37.6, 5.4)], 1.0, st)
        for k in range(4):
            a.box(h, (s * (1.0 + k * 0.7) - 0.15, 26.6, -7.6), (0.3, 1.0, 0.3), bw)      # 牙
    a.box(h, (-4.8, 24.6, 3.8), (9.6, 4.6, 1.0), moss)
    # 胴: 肋骨の胸当て(左右から前へ回る骨)・背骨・苔の衣・泥の帯
    a.box(b, (-4.6, 12, -2.6), (9.2, 12, 5.2), moss)
    a.box(b, (-0.8, 12.6, -3.1), (1.6, 11.0, 0.6), bw)                                    # 胸骨
    for k in range(5):
        y = 22.0 - k * 2.0
        for s in (-1, 1):
            a_seg(a, b, (s * 0.8, y, -3.1), (s * 4.8, y - 0.8, -2.4), 0.8, bw if k % 2 == 0 else st)
    a.box(b, (-0.8, 12.6, 2.6), (1.6, 11.0, 0.8), st)                                     # 背骨
    a.box(b, (-4.8, 12.3, -2.8), (9.6, 1.6, 5.6), mud)
    a.box(b, (-0.7, 17.0, -3.4), (1.4, 1.4, 0.4), soul, glow=True)
    # 肩: 肩甲骨の肩当てと、垂れる苔
    a.pair(R, (-9.4, 20.6, -3.2), (5.6, 3.0, 6.4), bw)
    a.pair(R, (-9.6, 19.0, -3.0), (1.0, 2.0, 6.0), moss)
    a.pair(R, (-8.5, 12.0, -2.5), (5.0, 8.4, 5.0), mud)
    for yy in (13.0, 15.0, 17.0):
        a.pair(R, (-8.7, yy, -2.7), (5.4, 0.8, 5.4), bw)                                  # 骨の籠手(輪)
    # 脚: 大腿骨の板・膝の骨・苔の腰布
    a.pair(RL, (-4.4, 7.6, -2.8), (4.4, 4.4, 5.6), moss)
    a.pair(RL, (-3.6, 2.4, -2.9), (2.4, 5.4, 0.8), bw)
    a.pair(RL, (-3.8, 6.6, -3.2), (2.8, 1.6, 1.0), st)
    # 靴: 泥の靴に骨の爪先
    a.pair(RB, (-4.3, 0, -2.6), (4.3, 3.6, 4.9), mud)
    for k in range(3):
        a.pair(RB, (-4.0 + k * 1.3, 0.2, -3.6), (0.8, 1.0, 1.2), bw)
    return a


def elder_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    bark, moss, bloom, silk, amber = 'elder_bark', 'elder_moss', 'elder_bloom', 'elder_silk', 'elder_amber'
    # 兜: 樹皮の冠(枝が上へ伸び、先にツツジの花)・金の糸の垂れ・額に琥珀の 8 つの目(2 列)
    a.box(h, (-4.8, 30.0, -4.8), (9.6, 2.4, 9.6), bark, pattern=G.ridge)
    a.box(h, (-4.8, 24.6, 3.8), (9.6, 5.4, 1.0), moss)
    for s in (-1, 1):
        a.box(h, (s * 4.3 - 0.5, 24.6, -4.6), (1.0, 5.4, 8.4), bark)
        a_beads(a, h, [(s * 3.0, 32.4, -1.5), (s * 4.0, 35.4, -1.0), (s * 5.4, 37.0, 0.0)], 0.9, bark)
        a.box(h, (s * 5.4 - 0.9, 36.6, -0.9), (1.8, 1.4, 1.8), bloom)
        a_beads(a, h, [(s * 4.6, 30.0, -4.0), (s * 5.0, 27.0, -4.4), (s * 4.8, 24.6, -4.0)], 0.3, silk)
    for (x, y) in ((-2.2, 31.0), (-0.75, 31.2), (0.75, 31.2), (2.2, 31.0), (-1.5, 30.0), (-0.5, 30.2), (0.5, 30.2), (1.5, 30.0)):
        a.box(h, (x - 0.3, y, -5.1), (0.6, 0.6, 0.4), amber, glow=True)
    # 胴: 樹皮の胸当てに苔、金の糸が網のように斜めに掛かる、腰に花の房
    a.box(b, (-4.7, 12, -2.7), (9.4, 12, 5.4), bark, pattern=G.ridge)
    a.box(b, (-4.8, 21.6, -2.9), (9.6, 2.4, 5.8), moss)
    for k in range(3):
        a_seg(a, b, (-4.8, 21.0 - k * 3.0, -3.1), (4.8, 17.0 - k * 3.0, -3.1), 0.3, silk)
        a_seg(a, b, (4.8, 21.0 - k * 3.0, -3.1), (-4.8, 17.0 - k * 3.0, -3.1), 0.3, silk)
    a.box(b, (-4.9, 12.2, -2.9), (9.8, 1.4, 5.8), moss)
    for x in (-3.0, 2.0):
        a.box(b, (x, 12.0, -3.4), (1.4, 1.4, 0.8), bloom)
    # 肩: 苔むした木のこぶの肩当てに若葉、前腕に金の糸
    a.pair(R, (-9.4, 20.4, -3.2), (5.8, 3.4, 6.4), bark, pattern=G.ridge)
    a.pair(R, (-9.6, 23.6, -3.0), (5.4, 1.0, 6.0), moss)
    a_leaf(a, R, -10.0, 24.4, 0.6, 150)
    a_leaf(a, 'armorLeftArm', 10.0, 24.4, 0.6, 30)
    a.pair(R, (-8.5, 12.0, -2.5), (5.0, 8.4, 5.0), moss)
    a_path(a, R, [(-8.6, 13.0, -2.7), (-3.4, 14.4, -2.7), (-3.4, 15.8, 2.7), (-8.6, 17.2, 2.7)], 0.3, silk)
    a_path(a, 'armorLeftArm', [(8.6, 13.0, -2.7), (3.4, 14.4, -2.7), (3.4, 15.8, 2.7), (8.6, 17.2, 2.7)], 0.3, silk)
    # 脚と靴: 樹皮の脛当て・苔・琥珀の膝
    a.pair(RL, (-4.4, 7.4, -2.7), (4.4, 4.6, 5.4), moss)
    a.pair(RL, (-4.2, 2.6, -2.8), (4.2, 4.8, 0.9), bark, pattern=G.ridge)
    a.pair(RL, (-2.7, 6.8, -3.1), (1.2, 1.2, 0.6), amber, glow=True)
    a.pair(RB, (-4.3, 0, -2.7), (4.3, 3.8, 5.0), bark, pattern=G.ridge)
    a.pair(RB, (-4.4, 3.2, -2.8), (4.5, 0.8, 5.2), moss)
    return a


def warden_armor(GG, L):
    a = GG.Armor(L.id)
    h, b, R, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'
    st, grey, gold, core, cl = 'ward_stone', 'ward_grey', 'ward_gold', 'ward_core', 'ward_cloth'
    # 兜: 黒石の鉢に金の縁・尖塔の角 2 本(金の環)・額の紫の核
    a.box(h, (-4.8, 29.6, -4.8), (9.6, 2.6, 9.6), st, pattern=border(rgb(gold)))
    a.box(h, (-4.8, 24.6, 3.8), (9.6, 5.0, 1.0), st)
    for s in (-1, 1):
        a.box(h, (s * 4.3 - 0.5, 24.6, -4.6), (1.0, 5.0, 8.4), st)
        a.box(h, (s * 3.0 - 0.7, 32.2, -0.7), (1.4, 3.0, 1.4), st, rot=(-20, 0, s * -10), pivot=(s * 3.0, 32.2, 0))
        a.box(h, (s * 3.0 - 0.9, 35.0, -0.4), (1.8, 0.6, 1.8), gold, rot=(-20, 0, s * -10), pivot=(s * 3.0, 32.2, 0))
        a.box(h, (s * 3.0 - 0.4, 35.6, 0.0), (0.8, 2.2, 0.8), st, rot=(-20, 0, s * -10), pivot=(s * 3.0, 32.2, 0))
    a.box(h, (-0.8, 30.2, -5.2), (1.6, 1.6, 0.5), core, glow=True)
    # 胴: 黒石の胸当て・金の縁・胸の真ん中の紫の核と金の枠・灰の衣
    a.box(b, (-4.6, 12, -2.6), (9.2, 12, 5.2), cl)
    a.box(b, (-4.8, 15.6, -3.0), (9.6, 8.4, 1.0), st, pattern=border(rgb(gold)))
    a.box(b, (-1.6, 17.6, -3.4), (3.2, 3.6, 0.6), gold)
    a.box(b, (-1.0, 18.2, -3.7), (2.0, 2.4, 0.4), core, glow=True)
    a.box(b, (-4.8, 12.3, -2.8), (9.6, 1.4, 5.6), gold)
    # 肩: 鎖で吊った屋根瓦の板 3 枚(間を空けて垂れる)
    a.pair(R, (-9.0, 22.2, -3.0), (5.0, 1.6, 6.0), st)
    for k in range(3):
        a.pair(R, (-10.0, 18.6 - k * 0.2, -2.6 + k * 2.0), (0.8, 3.0, 1.6), grey)
        a.pair(R, (-9.8, 21.6, -2.0 + k * 2.0), (0.3, 1.0, 0.3), 'iron_black')
    a.pair(R, (-8.5, 12.0, -2.5), (5.0, 8.4, 5.0), cl)
    a.pair(R, (-8.7, 12.0, -2.7), (5.4, 3.4, 5.4), st, pattern=border(rgb(gold), top=True))
    # 脚: 黒石の腿当てと金の膝・灰の脚衣
    a.pair(RL, (-4.2, 3.0, -2.2), (4.2, 9.0, 4.4), cl)
    a.pair(RL, (-4.4, 7.4, -2.8), (4.6, 4.4, 1.0), st, pattern=border(rgb(gold)))
    a.pair(RL, (-3.4, 5.4, -3.0), (2.6, 1.6, 0.8), gold)
    # 靴: 像の足のような黒石の靴と爪
    a.pair(RB, (-4.3, 0, -2.8), (4.3, 3.8, 5.1), st)
    for k in range(3):
        a.pair(RB, (-4.0 + k * 1.3, 0.2, -3.8), (0.8, 1.0, 1.2), 'iron_black')
    return a


ARMOR.update({'verdigris': verdigris_armor, 'koi': koi_armor, 'bones': bones_armor, 'elder': elder_armor, 'warden': warden_armor})


# 緑青の武器
def verdigris_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    y = plain_hilt(g, 0.0, 'verd_red', 'verd_bronze', 5.5)
    g.box('item', (-3.0, y, -1.0), (6.0, 1.6, 2.0), 'verd_copper', pattern=G.rivets)       # 幅広の鍔
    for side in (-1, 1):
        g.box('item', (side * 3.0 - 0.6, y - 0.6, -0.8), (1.2, 2.8, 1.6), 'verd_dark')
    g.box('item', (-0.6, y + 0.3, -1.2), (1.2, 1.0, 0.3), 'gem_fire', glow=True)
    y += 1.6
    GG.blade(g, L, y, ((4.4, 3), (4.6, 3), (4.4, 3), (4.0, 3), (3.4, 3), (2.4, 2.5), (1.2, 1.5)), mat='verd_bronze', core='verd_copper')
    return g


def verdigris_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 34
    g.box('item', (-0.55, 0, -0.55), (1.1, shaft, 1.1), 'wood_pale', pattern=G.bands)
    rings(g, 4, shaft - 2, 8, 'verd_copper', 0.66)
    y = shaft
    g.box('item', (-1.0, y, -1.0), (2.0, 1.6, 2.0), 'verd_copper')
    g.box('item', (-0.3, y - 4.0, -0.3), (0.6, 4.0, 0.6), 'verd_red')                      # 赤い房
    y += 1.6
    GG.blade(g, L, y, ((1.6, 1.2), (3.2, 2.5), (3.6, 2.5), (3.2, 2.5), (2.2, 2), (1.0, 1.5)), mat='verd_bronze', core='verd_copper')
    return g


def verdigris_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    y = plain_hilt(g, 0.0, 'verd_red', 'verd_bronze', 4.0)
    g.box('item', (-1.4, y, -0.8), (2.8, 1.0, 1.6), 'verd_copper')
    y += 1.0
    chain(g, [(0, y), (0.8, y + 3.0), (2.2, y + 5.2), (3.6, y + 5.6)], [1.4, 1.2, 0.8], 'verd_bronze', depth=0.6)   # 鎌の刃
    chain(g, [(0.4, y + 1.0), (1.2, y + 3.4), (2.4, y + 4.8)], 0.4, 'verd_copper', depth=0.7)
    return g


def verdigris_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    length = 30
    g.box('item', (-0.65, 0, -0.65), (1.3, length, 1.3), 'wood_pale', pattern=G.bands)
    rings(g, 3, length, 7, 'verd_copper', 0.78)
    y = length
    g.box('item', (-1.0, y, -1.0), (2.0, 1.2, 2.0), 'verd_bronze')
    cy = y + 4.0
    for i in range(8):                                                                    # 城壁の冠の環
        ang = i * math.pi / 4
        g.box('item', (math.cos(ang) * 3.0 - 0.6, cy + math.sin(ang) * 3.0 - 0.6, -0.5), (1.2, 1.2, 1.0), 'verd_copper' if i % 2 else 'verd_dark')
    gem(g, 0, cy, 2.2, 'gem_fire')
    return g


# 氷瀑の武器
def koi_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    y = plain_hilt(g, 0.0, 'koi_red', 'koi_gold', 5.5)
    g.box('item', (-2.4, y, -1.0), (4.8, 1.4, 2.0), 'koi_silver')
    for side in (-1, 1):                                                                   # 鰭の鍔
        chain(g, [(side * 2.2, y + 0.4), (side * 3.6, y - 0.8), (side * 3.4, y - 2.6)], [0.8, 0.5], 'koi_red', depth=0.4)
    y += 1.4
    GG.blade(g, L, y, ((3.0, 3), (3.2, 3, 0.2), (3.0, 3, 0.4), (2.6, 3, 0.6), (2.0, 3, 0.8), (1.2, 2, 1.0)), mat='koi_ice', core='koi_silver')
    return g


def koi_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 35
    g.box('item', (-0.5, 0, -0.5), (1.0, shaft, 1.0), 'koi_white', pattern=G.wrap)
    for yy in range(4, shaft - 2, 6):
        g.box('item', (-0.6, yy, -0.6), (1.2, 1.4, 1.2), 'koi_red')
    y = shaft
    g.box('item', (-1.0, y, -1.0), (2.0, 1.4, 2.0), 'koi_gold')
    for side in (-1, 1):
        chain(g, [(side * 1.0, y + 0.8), (side * 2.6, y + 0.2), (side * 3.0, y - 1.6)], [0.7, 0.4], 'koi_red', depth=0.4)
    y += 1.4
    GG.blade(g, L, y, ((1.4, 1.2), (2.6, 2.5), (2.8, 2.5), (2.4, 2.5), (1.4, 2), (0.6, 1.5)), mat='koi_ice', core='koi_silver')
    return g


def koi_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    y = plain_hilt(g, 0.0, 'koi_red', 'koi_gold', 4.0)
    g.box('item', (-1.2, y, -0.7), (2.4, 0.9, 1.4), 'koi_silver')
    y += 0.9
    for k, (w, hh) in enumerate(((1.6, 2.4), (1.2, 2.2), (0.8, 2.0), (0.4, 1.4))):        # 氷柱の刃
        g.box('item', (-w / 2, y, -w / 2), (w, hh, w), 'koi_ice', glow=k == 3)
        y += hh
    return g


def koi_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    length = 30
    g.box('item', (-0.65, 0, -0.65), (1.3, length, 1.3), 'koi_white', pattern=G.bands)
    rings(g, 3, length, 6, 'koi_red', 0.78)
    y = length
    g.box('item', (-1.0, y, -1.0), (2.0, 1.2, 2.0), 'koi_gold')
    cy = y + 4.2
    for side in (-1, 1):                                                                   # 氷の角と、垂れる金の髭
        chain(g, [(side * 0.8, y + 1.0), (side * 2.6, cy), (side * 2.2, cy + 3.6)], [0.9, 0.6], 'koi_ice', depth=0.8, glow=True)
        chain(g, [(side * 1.0, y + 0.6), (side * 2.8, y - 2.0), (side * 3.2, y - 5.6)], 0.3, 'koi_gold', depth=0.3)
    gem(g, 0, cy, 2.0, 'koi_ice')
    return g


# 骸骨の武器
def bones_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    y = plain_hilt(g, 0.0, 'bone_mud', 'bone_stain', 5.5)
    g.box('item', (-2.6, y, -1.0), (5.2, 1.6, 2.0), 'bone_white')                          # 鍔: 獣の顎の付け根
    g.box('item', (-0.6, y + 0.3, -1.2), (1.2, 1.0, 0.3), 'soul_cyan', glow=True)
    y += 1.6
    GG.blade(g, L, y, ((3.0, 3), (3.2, 3), (3.0, 3), (2.6, 3), (2.0, 3), (1.0, 2)), mat='bone_white', core='bone_stain')
    for k in range(6):                                                                    # 顎の歯(刃の片側)
        g.box('item', (1.4, y + 1.0 + k * 2.6, -0.3), (1.0, 1.0, 0.6), 'bone_white', rot=(0, 0, -30), pivot=(1.4, y + 1.0 + k * 2.6, 0))
    return g


def bones_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 34
    g.box('item', (-0.55, 0, -0.55), (1.1, shaft, 1.1), 'bone_stain', pattern=G.bands)
    for yy in range(3, shaft - 2, 5):                                                     # 椎骨の節
        g.box('item', (-0.85, yy, -0.85), (1.7, 1.2, 1.7), 'bone_white')
    y = shaft
    g.box('item', (-1.0, y, -1.0), (2.0, 1.4, 2.0), 'bone_moss')
    y += 1.4
    chain(g, [(0, y), (0.4, y + 3.0), (0.2, y + 6.0), (-0.6, y + 8.4)], [1.6, 1.2, 0.7], 'bone_white', depth=[1.4, 1.0, 0.6])   # 牙の穂先
    return g


def bones_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    y = plain_hilt(g, 0.0, 'bone_mud', 'bone_white', 4.0)
    g.box('item', (-1.2, y, -0.7), (2.4, 0.9, 1.4), 'bone_stain')
    y += 0.9
    chain(g, [(0, y), (0.2, y + 3.0), (-0.2, y + 5.6)], [1.4, 0.9], 'bone_white', depth=0.7)
    return g


def bones_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    length = 29
    chain(g, [(0, 0), (0.3, 10), (-0.3, 20), (0, length)], [1.3, 1.2, 1.2], 'bone_stain', depth=1.3)
    for yy in range(4, length, 6):
        g.box('item', (-0.9, yy, -0.9), (1.8, 1.2, 1.8), 'bone_white')
    y = length
    g.box('item', (-1.8, y, -1.6), (3.6, 3.0, 3.2), 'bone_white')                          # 頭骨
    g.box('item', (-1.2, y + 0.4, -2.6), (2.4, 1.6, 1.2), 'bone_white')
    for side in (-1, 1):
        g.box('item', (side * 0.9 - 0.4, y + 1.6, -1.7), (0.8, 0.8, 0.3), 'soul_cyan', glow=True)
        chain(g, [(side * 1.6, y + 2.6), (side * 3.0, y + 4.2), (side * 2.8, y + 6.4)], [0.7, 0.4], 'bone_stain', depth=0.6)
    gem(g, 0, y + 5.4, 1.6, 'soul_cyan')                                                  # 角の間の魂の火
    return g


# 千年樹の武器
def elder_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    y = plain_hilt(g, 0.0, 'elder_silk', 'elder_bark', 5.5)
    g.box('item', (-1.8, y, -1.0), (3.6, 1.6, 2.0), 'elder_bark', pattern=G.ridge)
    for side in (-1, 1):
        g.box('item', (side * 2.4 - 0.9, y + 0.6, -0.3), (1.8, 0.8, 0.6), 'root_leaf', rot=(0, 0, side * 35), pivot=(side * 2.4, y + 1.0, 0))
        g.box('item', (side * 1.6 - 0.5, y + 1.4, -0.5), (1.0, 1.0, 1.0), 'elder_bloom')
    y += 1.6
    GG.blade(g, L, y, ((2.6, 3), (3.2, 3), (3.4, 3), (3.2, 3), (2.6, 3), (1.8, 2.5), (0.8, 2)), mat='elder_leaf', core='elder_amber', glow_core=True)
    return g


def elder_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 34
    g.box('item', (-0.6, 0, -0.6), (1.2, shaft, 1.2), 'elder_bark', pattern=G.bands)
    root_coil(g, 2, shaft, 0.75, mat='elder_silk', t=0.3, turns=5.0)
    y = shaft
    g.box('item', (-1.0, y, -1.0), (2.0, 1.4, 2.0), 'elder_moss')
    y += 1.4
    GG.blade(g, L, y, ((1.4, 1.2), (2.6, 2.5), (3.0, 2.5), (2.6, 2.5), (1.6, 2), (0.6, 1.5)), mat='elder_leaf', core='elder_amber', glow_core=True)
    return g


def elder_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    y = plain_hilt(g, 0.0, 'elder_silk', 'elder_bark', 4.0)
    g.box('item', (-1.2, y, -0.7), (2.4, 0.9, 1.4), 'elder_bark')
    y += 0.9
    chain(g, [(0, y), (0.6, y + 2.8), (0.2, y + 5.2), (-0.8, y + 6.4)], [1.4, 1.0, 0.5], 'steel_dark', depth=0.7)   # 黒鋼の牙
    g.box('item', (-0.3, y + 1.0, -0.6), (0.6, 0.6, 0.3), 'elder_amber', glow=True)
    return g


def elder_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    length = 28
    chain(g, [(0, 0), (0.4, 9), (-0.3, 18), (0.2, length)], [1.5, 1.4, 1.3], 'elder_bark', depth=1.4)
    root_coil(g, 3, length - 2, 0.8, mat='elder_silk', t=0.3, turns=4.0)
    y = length
    for side in (-1, 0, 1):                                                                # 若木の枝と花
        top = (side * 2.6, y + 6.0 - abs(side) * 1.2)
        chain(g, [(0, y), (side * 1.4, y + 3.0), top], [0.9, 0.6], 'elder_bark', depth=0.8)
        g.box('item', (top[0] - 1.2, top[1] - 0.6, -1.0), (2.4, 1.6, 2.0), 'elder_bloom')
        g.box('item', (top[0] - 0.9, top[1] - 1.6, -0.3), (1.8, 0.8, 0.6), 'root_leaf', rot=(0, 0, side * 30), pivot=(top[0], top[1] - 1.2, 0))
    gem(g, 0, y + 2.6, 1.6, 'elder_amber')
    return g


# 空守りの武器
def warden_sword(GG, L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    y = plain_hilt(g, 0.0, 'ward_cloth', 'ward_gold', 5.5)
    g.box('item', (-2.8, y, -1.0), (5.6, 1.6, 2.0), 'ward_stone', pattern=border(rgb('ward_gold')))
    for side in (-1, 1):                                                                  # 瓦の板を吊る鍔
        g.box('item', (side * 2.4 - 0.15, y - 1.2, -0.15), (0.3, 1.2, 0.3), 'iron_black')
        g.box('item', (side * 2.4 - 0.7, y - 3.4, -0.4), (1.4, 2.2, 0.8), 'ward_grey')
    g.box('item', (-0.6, y + 0.3, -1.2), (1.2, 1.0, 0.3), 'ward_core', glow=True)
    y += 1.6
    GG.blade(g, L, y, ((3.0, 3), (3.4, 3), (3.4, 3), (3.0, 3), (2.4, 3), (1.4, 2.5), (0.6, 1.5)), mat='ward_stone', core='ward_core', glow_core=True)
    return g


def warden_spear(GG, L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    shaft = 35
    g.box('item', (-0.55, 0, -0.55), (1.1, shaft, 1.1), 'ward_stone', pattern=G.bands)
    rings(g, 4, shaft - 2, 7, 'ward_gold', 0.66)
    y = shaft
    g.box('item', (-1.1, y, -1.1), (2.2, 1.6, 2.2), 'ward_gold')
    y += 1.6
    for k, w in enumerate((2.4, 2.0, 1.6, 1.2, 0.8, 0.4)):                                # 尖塔の穂先(段)
        g.box('item', (-w / 2, y, -w / 2), (w, 1.6, w), 'ward_stone' if k % 2 == 0 else 'ward_gold')
        y += 1.6
    g.box('item', (-0.3, y - 6.0, -0.9), (0.6, 1.2, 0.3), 'ward_core', glow=True)
    return g


def warden_dagger(GG, L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    y = plain_hilt(g, 0.0, 'ward_cloth', 'ward_gold', 4.0)
    g.box('item', (-1.3, y, -0.8), (2.6, 1.0, 1.6), 'ward_gold')
    y += 1.0
    GG.blade(g, L, y, ((2.2, 2), (2.2, 2), (1.6, 2), (0.8, 1.6)), mat='ward_stone', core='ward_core', glow_core=True)
    return g


def warden_staff(GG, L):
    g = G.Gear(L.id + '_staff')
    g.bone('item')
    length = 30
    g.box('item', (-0.65, 0, -0.65), (1.3, length, 1.3), 'ward_stone', pattern=G.bands)
    rings(g, 3, length, 7, 'ward_gold', 0.78)
    y = length
    g.box('item', (-1.0, y, -1.0), (2.0, 1.2, 2.0), 'ward_gold')
    cy = y + 4.6
    for i in range(6):                                                                    # 浮く瓦の板の環
        ang = i * math.pi / 3
        g.box('item', (math.cos(ang) * 3.2 - 0.7, cy + math.sin(ang) * 3.2 - 1.0, -0.4), (1.4, 2.0, 0.8), 'ward_grey')
    gem(g, 0, cy, 2.0, 'ward_core')
    return g


MAKERS.update({
    'verdigris': dict(sword=verdigris_sword, spear=verdigris_spear, dagger=verdigris_dagger, staff=verdigris_staff),
    'koi': dict(sword=koi_sword, spear=koi_spear, dagger=koi_dagger, staff=koi_staff),
    'bones': dict(sword=bones_sword, spear=bones_spear, dagger=bones_dagger, staff=bones_staff),
    'elder': dict(sword=elder_sword, spear=elder_spear, dagger=elder_dagger, staff=elder_staff),
    'warden': dict(sword=warden_sword, spear=warden_spear, dagger=warden_dagger, staff=warden_staff),
})
