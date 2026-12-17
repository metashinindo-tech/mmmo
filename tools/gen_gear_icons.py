"""アイテム欄の絵だけを作り込んだ武器の立体(依頼者の指示 2026-11-21: 手に持った時の立体はそのまま、アイテム欄の絵を固有武器と同じように。
まず 1 地域ぶんの試作 = エルダ大森林。SAMPLE_REGIONS に地域を足すと、その地域の見た目にも出る)。

tools/gen_gear3d.py から呼ばれる(単独では流さない)。作るのは剣・槍・短剣(杖は Iron's Spells の杖、弓は gen_bow の形のまま)。
理屈は固有武器(tools/gen_raid_gear.py)と同じ: 絵を描かず、箱を組んだ立体をアイテム欄にそのまま映す。
- 刃・柄・柄頭は、その場所の今の形のまま(同じ武器だと分かる)。鍔だけを、場所の主題(motif)の大きな飾りに替える。刃にも主題の印を少し足す。
- 色は、その場所の素材(金属・縁・布・宝石)を使う。同じ主題でも場所ごとに色と刃の形が違う。
- アイテムのモデルは neoforge:separate_transforms(手に持つ・地面・額 = 今の立体、gui = この立体)。
主題ごとの飾り(GUARDS): 根 = 巻いた根と葉、茸 = 赤い傘の茸と胞子、花 = 花と葉、水 = 貝の扇と珊瑚、光 = 蛾の羽と灯り、蜘蛛の巣 = 蜘蛛の脚と巣、
結晶 = 結晶の房、兵 = 鋼の翼と盾、羽 = 鳥の翼と爪、鉱夫 = つるはしの頭と角灯と鉱石、精霊 = 三日月の火、毛皮 = 牙と毛の襟、無地 = 大きな葉。
確認の絵: tools/preview/gear_icons_<地域>.png
"""
import json
import math
import os

from PIL import Image, ImageDraw

import gear3d as G
from gen_raid_gear import chain, gem, lerp_list, membrane_shade, rings, spiral, barred

HERE = os.path.dirname(os.path.abspath(__file__))
PREVIEW = os.path.join(HERE, 'preview')

SAMPLE_REGIONS = ('elda',)
KINDS = ('sword', 'spear', 'dagger')

# 作り込みの絵(依頼者の決定 2026-11-21「飾りは足さず、今の形をそのまま細かく作り直す」。試作: カルム荒野)。
# 今の武器の箱を FINE 倍の細かさで作り直し(形は同じ。絵の画素が FINE 倍に細かくなる)、素材ごとの細部(面取り・縫い目・宝石の光)を足す。
FINE_REGIONS = ('calm',)
FINE = 2


def mir(side, a):
    return a if side > 0 else 180 - a


def slat(g, x, y, ang, ln, wd, mat, depth=0.3, pattern=None, glow=False, z=0.0):
    """(x, y) から角度 ang へ伸びる薄い板(葉・花びら・羽・貝の筋)。"""
    g.box('item', (x, y - wd / 2, z - depth / 2), (ln, wd, depth), mat, rot=(0, 0, ang), pivot=(x, y, z), pattern=pattern, glow=glow)


def spots(f, x, y, w, h):
    """茸の傘の白い点。"""
    if (x * 3 + y * 5) % 7 == 0:
        return (242, 238, 228)
    return None


def hub(g, L, y, s, mat=None):
    """鍔の真ん中の台。"""
    g.box('item', (-1.5 * s, y, -1.1 * s), (3.0 * s, 1.8 * s, 2.2 * s), mat or L.trim)
    return y + 1.8 * s


def feather_wing(g, root, side, s, m1, m2, m3):
    """翼(鳥の羽・鋼の羽): 腕から風切 5 枚、上に雨覆 3 枚。m1・m2 = 風切の色(交互)、m3 = 雨覆。"""
    rx, ry = root
    wx, wy = rx + side * 2.0 * s, ry + 1.6 * s
    for k, (a, ln) in enumerate(((28, 6.0), (8, 5.8), (-12, 5.2), (-32, 4.5), (-52, 3.6))):
        slat(g, wx, wy, mir(side, a), ln * s, 1.5 * s, m1 if k % 2 == 0 else m2, depth=0.24, pattern=barred)
    for a, ln in ((18, 3.2), (-6, 3.0), (-30, 2.6)):
        slat(g, wx, wy, mir(side, a), ln * s, 1.3 * s, m3, depth=0.4, pattern=barred)
    chain(g, [root, (wx, wy)], 0.9 * s, m2, depth=0.8 * s)


# ------------------------------------------------------------------ 主題ごとの鍔(y = 鍔の下の高さ、s = 大きさ)
def guard_root(g, L, y, s):
    for sd in (-1, 1):
        c = (sd * 3.6 * s, y + 1.7 * s)
        a0, a1 = (200, -50) if sd > 0 else (-20, 230)
        pts = spiral(c[0], c[1], 2.4 * s, 0.8 * s, a0, a1, 9)
        chain(g, [(sd * 1.2 * s, y + 0.9 * s), pts[0]], 1.2 * s, 'bark', depth=1.1 * s, pattern=rings)
        chain(g, pts, lerp_list(1.2 * s, 0.5 * s, 9), 'bark', depth=lerp_list(1.1 * s, 0.5 * s, 9), pattern=rings)
        for px, py, a in ((2.0, 4.0, 70), (4.6, 4.4, 30), (6.0, 2.0, -20), (2.4, -0.2, -110)):
            slat(g, sd * px * s, y + py * s, mir(sd, a), 2.4 * s, 1.1 * s, 'leaf', pattern=membrane_shade)
    g.box('item', (-1.6 * s, y + 1.4 * s, -1.2 * s), (3.2 * s, 0.7 * s, 2.4 * s), 'moss')


def guard_fungus(g, L, y, s):
    for sd in (-1, 1):
        chain(g, [(sd * 1.2 * s, y + 0.9 * s), (sd * 3.0 * s, y + 1.2 * s), (sd * 3.7 * s, y + 3.0 * s)], 0.9 * s, 'porcelain', depth=0.9 * s)
        cx = sd * 3.7 * s
        g.box('item', (cx - 2.3 * s, y + 3.0 * s, -1.7 * s), (4.6 * s, 1.0 * s, 3.4 * s), 'cap_red', pattern=spots)
        g.box('item', (cx - 1.7 * s, y + 4.0 * s, -1.3 * s), (3.4 * s, 0.9 * s, 2.6 * s), 'cap_red', pattern=spots)
        g.box('item', (cx - 0.9 * s, y + 4.9 * s, -0.7 * s), (1.8 * s, 0.6 * s, 1.4 * s), 'cap_red')
        g.box('item', (sd * 1.9 * s - 0.25 * s, y + 1.8 * s, -0.25 * s), (0.5 * s, 1.3 * s, 0.5 * s), 'porcelain')      # 小さい茸
        g.box('item', (sd * 1.9 * s - 0.9 * s, y + 3.0 * s, -0.7 * s), (1.8 * s, 0.7 * s, 1.4 * s), 'cap_brown')
        for px, py in ((5.6, 6.2), (2.2, 5.6), (6.4, 3.4)):                                                           # 胞子
            g.box('item', (sd * px * s - 0.3 * s, y + py * s - 0.3 * s, -0.3 * s), (0.6 * s, 0.6 * s, 0.6 * s), L.gem, glow=True)


def guard_flower(g, L, y, s):
    for sd in (-1, 1):
        chain(g, [(sd * 1.2 * s, y + 0.9 * s), (sd * 3.6 * s, y + 1.8 * s)], 0.6 * s, 'leaf', depth=0.6 * s)
        c = (sd * 4.2 * s, y + 2.4 * s)
        for a in (90, 18, -54, -126, 162):
            slat(g, c[0], c[1], mir(sd, a), 2.5 * s, 1.6 * s, 'petal', depth=0.4, pattern=membrane_shade)
        gem(g, c[0], c[1], 1.3 * s, 'gem_gold')
        for a, ln in ((-150, 2.6), (-100, 2.2)):
            slat(g, sd * 2.2 * s, y + 1.2 * s, mir(sd, a), ln * s, 1.1 * s, 'leaf', pattern=membrane_shade)
        g.box('item', (sd * 2.4 * s - 0.5 * s, y + 3.6 * s, -0.5 * s), (1.0 * s, 1.0 * s, 1.0 * s), 'petal', rot=(0, 0, 45), pivot=(sd * 2.4 * s, y + 4.1 * s, 0))   # 蕾


def guard_water(g, L, y, s):
    for sd in (-1, 1):
        hx, hy = sd * 1.3 * s, y + 0.6 * s
        for k, a in enumerate((70, 50, 30, 10, -10, -30, -50)):                 # 貝の扇
            ln = (4.8 - 0.9 * abs(k - 3) / 3) * s
            slat(g, hx, hy, mir(sd, a), ln, 1.6 * s, 'shell', depth=0.5 + 0.1 * (3 - abs(k - 3)), pattern=barred)
        chain(g, [(sd * 1.6 * s, y + 2.6 * s), (sd * 2.2 * s, y + 4.6 * s), (sd * 1.7 * s, y + 6.0 * s)], 0.55 * s, 'coral', depth=0.55 * s)   # 珊瑚
        chain(g, [(sd * 2.1 * s, y + 4.2 * s), (sd * 3.2 * s, y + 5.4 * s)], 0.45 * s, 'coral', depth=0.45 * s)
        g.box('item', (sd * 5.4 * s - 0.4 * s, y - 0.9 * s, -0.4 * s), (0.8 * s, 0.8 * s, 0.8 * s), L.gem, rot=(0, 0, 45), pivot=(sd * 5.4 * s, y - 0.5 * s, 0), glow=True)   # しずく
    gem(g, 0, y + 0.9 * s, 1.5 * s, 'gem_white')                                 # 真珠


def guard_glow(g, L, y, s):
    for sd in (-1, 1):
        rx, ry = sd * 1.2 * s, y + 0.9 * s
        for a, ln in ((52, 4.8), (32, 5.6), (12, 5.0)):                        # 蛾の前の羽
            slat(g, rx, ry, mir(sd, a), ln * s, 2.1 * s, 'cloth_white', depth=0.26, pattern=membrane_shade)
        for a, ln in ((-14, 3.6), (-36, 3.0)):                                 # 後ろの羽
            slat(g, rx, ry, mir(sd, a), ln * s, 1.8 * s, 'feather', depth=0.26, pattern=membrane_shade)
        ex, ey = rx + sd * math.cos(math.radians(32)) * 3.9 * s, ry + math.sin(math.radians(32)) * 3.9 * s
        g.box('item', (ex - 0.6 * s, ey - 0.6 * s, -0.3), (1.2 * s, 1.2 * s, 0.6), L.gem, glow=True)        # 羽の光る紋
        chain(g, [(sd * 0.5 * s, y + 1.8 * s), (sd * 1.3 * s, y + 3.6 * s), (sd * 2.4 * s, y + 4.4 * s)], 0.3 * s, 'iron_black', depth=0.3 * s)   # 触角
    gem(g, 0, y + 0.9 * s, 2.0 * s, L.gem)                                      # 灯り


def guard_web(g, L, y, s):
    for sd in (-1, 1):
        chain(g, [(sd * 1.2 * s, y + 1.0 * s), (sd * 3.2 * s, y + 3.6 * s), (sd * 5.4 * s, y + 2.0 * s), (sd * 6.2 * s, y - 0.6 * s)], [0.75 * s, 0.6 * s, 0.4 * s],
              'iron_black', depth=[0.7 * s, 0.55 * s, 0.4 * s])
        chain(g, [(sd * 1.2 * s, y + 0.6 * s), (sd * 3.0 * s, y + 1.7 * s), (sd * 4.4 * s, y - 0.2 * s), (sd * 4.8 * s, y - 2.2 * s)], [0.7 * s, 0.55 * s, 0.4 * s],
              'iron_black', depth=[0.7 * s, 0.55 * s, 0.4 * s])
        hx, hy = sd * 1.4 * s, y + 1.2 * s
        for a in (62, 40, 18):                                                   # 巣の糸(放射)
            slat(g, hx, hy, mir(sd, a), 4.4 * s, 0.26, 'web', depth=0.2)
        for r in (1.8, 3.2):                                                     # 巣の糸(横)
            pts = [(hx + sd * math.cos(math.radians(a)) * r * s, hy + math.sin(math.radians(a)) * r * s) for a in (64, 40, 16)]
            chain(g, pts, 0.24, 'web', depth=0.2)
    g.box('item', (-1.7 * s, y - 0.2 * s, -1.4 * s), (3.4 * s, 2.4 * s, 2.8 * s), 'iron_black')      # 蜘蛛の腹
    g.box('item', (-0.5 * s, y + 0.3 * s, -1.5 * s), (1.0 * s, 1.4 * s, 3.0 * s), L.gem, glow=True)  # 腹の印


def guard_crystal(g, L, y, s):
    for sd in (-1, 1):
        rx, ry = sd * 1.2 * s, y + 0.9 * s
        for a, ln, wd in ((38, 5.4, 1.5), (8, 4.2, 1.3), (68, 3.6, 1.2), (-24, 3.0, 1.1)):
            slat(g, rx, ry, mir(sd, a), ln * s, wd * s, L.gem, depth=wd * s * 0.8, glow=True)
            tx, ty = rx + sd * math.cos(math.radians(a)) * ln * s, ry + math.sin(math.radians(a)) * ln * s
            slat(g, tx, ty, mir(sd, a), 0.9 * s, wd * s * 0.5, L.gem, depth=wd * s * 0.4, glow=True)        # 尖った先
    gem(g, 0, y + 0.9 * s, 1.8 * s, L.gem)


def guard_soldier(g, L, y, s):
    for sd in (-1, 1):
        feather_wing(g, (sd * 1.3 * s, y + 0.7 * s), sd, 0.9 * s, L.metal, L.metal2, L.trim)
    g.box('item', (-1.8 * s, y - 0.4 * s, -1.2 * s), (3.6 * s, 3.2 * s, 2.4 * s), L.cloth)             # 盾
    g.box('item', (-2.0 * s, y + 2.6 * s, -1.3 * s), (4.0 * s, 0.5 * s, 2.6 * s), L.trim)
    g.box('item', (-0.3 * s, y - 0.2 * s, -1.3 * s), (0.6 * s, 2.8 * s, 2.6 * s), L.trim)
    g.box('item', (-1.6 * s, y + 1.0 * s, -1.3 * s), (3.2 * s, 0.6 * s, 2.6 * s), L.trim)


def guard_feather(g, L, y, s):
    for sd in (-1, 1):
        feather_wing(g, (sd * 1.3 * s, y + 0.7 * s), sd, 0.95 * s, 'feather', L.cloth, 'cloth_white')
        chain(g, [(sd * 0.9 * s, y + 1.8 * s), (sd * 1.4 * s, y + 3.2 * s), (sd * 0.8 * s, y + 4.4 * s)], [0.7 * s, 0.45 * s], 'talon', depth=[0.6 * s, 0.45 * s])


def guard_miner(g, L, y, s):
    for sd in (-1, 1):                                                           # つるはしの頭
        chain(g, [(0, y + 1.1 * s), (sd * 3.0 * s, y + 1.8 * s), (sd * 5.4 * s, y + 0.8 * s), (sd * 6.6 * s, y - 1.2 * s)], [1.3 * s, 1.0 * s, 0.55 * s], L.metal2,
              depth=[1.2 * s, 0.9 * s, 0.5 * s])
    # 左に角灯、右に鉱石
    g.box('item', (-4.5 * s, y - 2.6 * s, -0.8 * s), (1.8 * s, 2.4 * s, 1.6 * s), 'bronze')
    g.box('item', (-4.2 * s, y - 2.2 * s, -0.9 * s), (1.2 * s, 1.5 * s, 1.8 * s), 'gem_gold', glow=True)
    g.box('item', (-3.8 * s, y - 0.2 * s, -0.15 * s), (0.3 * s, 1.2 * s, 0.3 * s), 'iron_black')
    for dx, dy, w in ((3.4, 2.6, 1.5), (4.6, 2.4, 1.1), (3.9, 3.8, 1.0)):
        g.box('item', (dx * s - w * s / 2, y + dy * s, -w * s / 2), (w * s, w * s, w * s), L.gem, rot=(0, 30, 20), pivot=(dx * s, y + dy * s + w * s / 2, 0), glow=True)
    g.box('item', (2.6 * s, y + 1.8 * s, -1.0 * s), (2.8 * s, 1.0 * s, 2.0 * s), 'stone')


def guard_spirit(g, L, y, s):
    for sd in (-1, 1):
        c = (sd * 2.6 * s, y + 2.2 * s)
        a0, a1 = (-110, 120) if sd > 0 else (290, 60)
        pts = spiral(c[0], c[1], 3.0 * s, 3.4 * s, a0, a1, 8)                    # 三日月の火
        chain(g, pts, [0.4 * s, 0.7 * s, 1.0 * s, 1.2 * s, 1.2 * s, 1.0 * s, 0.7 * s, 0.4 * s], L.gem, depth=0.5 * s, glow=True)
        for px, py, w in ((3.0, 2.4, 1.0), (4.4, 5.2, 0.7)):
            g.box('item', (sd * px * s - w * s / 2, y + py * s - w * s / 2, -w * s / 2), (w * s, w * s, w * s), 'gem_white', rot=(0, 0, 45), pivot=(sd * px * s, y + py * s, 0), glow=True)
    gem(g, 0, y + 0.9 * s, 1.6 * s, L.gem)


def guard_fur(g, L, y, s):
    for sd in (-1, 1):
        chain(g, [(sd * 1.4 * s, y + 0.6 * s), (sd * 3.8 * s, y + 1.6 * s), (sd * 4.8 * s, y + 4.6 * s)], [1.4 * s, 0.7 * s], 'bone', depth=[1.2 * s, 0.7 * s])   # 大きな牙
        chain(g, [(sd * 1.2 * s, y + 1.6 * s), (sd * 2.4 * s, y + 2.8 * s), (sd * 2.8 * s, y + 4.8 * s)], [0.9 * s, 0.5 * s], 'bone', depth=[0.8 * s, 0.5 * s])
    g.box('item', (-2.0 * s, y - 0.6 * s, -1.5 * s), (4.0 * s, 2.0 * s, 3.0 * s), 'fur_grey')           # 毛の襟
    for dx in (-1.8, -0.6, 0.6, 1.8):
        slat(g, dx * s, y - 0.4 * s, -90 + dx * 8, 1.8 * s, 0.9 * s, 'fur_grey', depth=2.6 * s)


def guard_plain(g, L, y, s):
    for sd in (-1, 1):
        slat(g, sd * 1.2 * s, y + 0.9 * s, mir(sd, 28), 5.0 * s, 2.2 * s, 'leaf', depth=0.4, pattern=membrane_shade)
        slat(g, sd * 1.2 * s, y + 0.9 * s, mir(sd, -14), 3.8 * s, 1.7 * s, 'moss', depth=0.4, pattern=membrane_shade)
        chain(g, [(sd * 1.2 * s, y + 0.9 * s), (sd * 5.4 * s, y + 3.2 * s)], 0.3 * s, 'bark', depth=0.6)      # 葉の主脈
    g.box('item', (-0.9 * s, y + 0.2 * s, -1.3 * s), (1.8 * s, 1.6 * s, 2.6 * s), L.wood)                # どんぐり
    g.box('item', (-1.1 * s, y + 1.2 * s, -1.4 * s), (2.2 * s, 0.7 * s, 2.8 * s), 'bark')


GUARDS = {'root': guard_root, 'fungus': guard_fungus, 'flower': guard_flower, 'water': guard_water, 'glow': guard_glow, 'web': guard_web,
          'crystal': guard_crystal, 'soldier': guard_soldier, 'feather': guard_feather, 'miner': guard_miner, 'spirit': guard_spirit, 'fur': guard_fur,
          'plain': guard_plain}


def blade_mark(g, L, y0, tip, s):
    """刃に足す主題の印。"""
    m = L.motif
    n = max(2, int((tip - y0) / 4))
    if m in ('root', 'plain', 'flower'):                                         # 巻きつく蔓と葉
        for k in range(n):
            sd = 1 if k % 2 == 0 else -1
            yy = y0 + 1.5 + k * 3.2
            if yy > tip - 4:
                break
            chain(g, [(-sd * 1.2 * s, yy), (sd * 1.2 * s, yy + 1.6)], 0.4 * s, 'bark', depth=0.9)
            slat(g, sd * 1.2 * s, yy + 1.6, mir(sd, 30), 1.8 * s, 0.9 * s, 'leaf' if m != 'flower' else 'petal', depth=0.3)
    elif m in ('crystal', 'spirit', 'glow', 'fungus'):                           # 光の粒
        for k in range(n + 1):
            yy = y0 + 2 + k * 2.6
            if yy > tip - 3:
                break
            dx = (0.7 if k % 2 == 0 else -0.7) * s
            g.box('item', (dx - 0.3 * s, yy, -0.42), (0.6 * s, 0.6 * s, 0.84), L.gem, glow=True)
    elif m == 'water':                                                           # 波
        pts = [((0.8 if k % 2 == 0 else -0.8) * s, y0 + 1.5 + k * 1.8) for k in range(min(6, int((tip - y0 - 4) / 1.8)))]
        if len(pts) > 1:
            chain(g, pts, 0.35 * s, L.gem, depth=0.76, glow=True)
    elif m == 'fur':                                                             # 爪の跡
        for k in range(3):
            chain(g, [(-1.0 * s, y0 + 3 + k * 1.3), (1.0 * s, y0 + 4.6 + k * 1.3)], 0.32 * s, 'iron_black', depth=0.74)
    elif m == 'web':                                                             # 刃に掛かった糸
        for k in range(3):
            chain(g, [(-1.3 * s, y0 + 2 + k * 2.4), (1.3 * s, y0 + 3.0 + k * 2.4)], 0.24, 'web', depth=0.9)
    elif m in ('soldier', 'miner', 'feather'):                                   # 鋲
        for k in range(3):
            g.box('item', (-0.3 * s, y0 + 1.5 + k * 2.2, -0.45), (0.6 * s, 0.6 * s, 0.9), L.trim)


# ------------------------------------------------------------------ 武器
def wanted(L):
    return L.region in SAMPLE_REGIONS and L.kind in ('drop', 'craft') and L.motif in GUARDS


def icon_sword(GG, L):
    g = G.Gear(L.id + '_sword_icon')
    g.bone('item')
    w = L.w
    p = w['sword']
    y = GG.pommel2(g, L, 0, w['spommel'])
    y = GG.grip2(g, L, y, 5 + (2 if p in ('cleaver', 'flamberge', 'katana') else 1), w['sgrip'])
    yg = y
    y = hub(g, L, y, 1.0)
    mat = {'gemblade': L.gem, 'boneblade': 'porcelain'}.get(p, L.blade)
    core = {'fuller': L.metal2, 'glow': L.gem, 'twotone': L.trim}.get(w['score'])
    if p in ('gemblade', 'boneblade'):
        core = None
    tip = GG.blade(g, L, y, GG.sword_segs(p, w['slen'], w['swid']), mat=mat, core=core, glow_core=(w['score'] == 'glow'))
    GG.blade_extras(g, L, p, y, tip, w['swid'], mat)
    blade_mark(g, L, y, tip, 1.0)
    GUARDS[L.motif](g, L, yg, 1.0)
    return g


def icon_dagger(GG, L):
    g = G.Gear(L.id + '_dagger_icon')
    g.bone('item')
    w = L.w
    y = GG.pommel2(g, L, 0, w['dpommel']) - 0.5
    y = GG.grip2(g, L, y, 4, w['dgrip'], r=0.65)
    yg = y
    y = hub(g, L, y, 0.7)
    tip = GG.blade(g, L, y, GG.dagger_segs(w['dagger'], w['dlen']))
    blade_mark(g, L, y, tip, 0.7)
    GUARDS[L.motif](g, L, yg, 0.55)
    return g


def icon_spear(GG, L):
    g = GG.make_spear(L)                                                         # 柄と穂先は今の形
    g.name = L.id + '_spear_icon'
    w = L.w
    ys = 2.5 + w['shaft'] + (6 if w['spear'] in ('pike', 'naginata') else 0)
    GUARDS[L.motif](g, L, ys + 0.6, 0.62)
    return g


def fine_wanted(L):
    return L.region in FINE_REGIONS and L.kind in ('drop', 'craft')


def fine_pattern(orig, mat):
    """今の模様の上に、細かい画素でだけ描ける細部を足す(素材の種類ごと)。"""
    kind = G.MATS[mat][1]

    def pat(f, x, y, w, h):
        d = orig(f, x, y, w, h) if orig else None
        if d is not None:
            return d
        big = w >= 5 and h >= 5
        if w >= 4 and h >= 4 and (x == 0 or y == 0 or x == w - 1 or y == h - 1) and kind not in ('gem',):
            return -2 if (x == w - 1 or y == h - 1) else -1   # 箱の縁の暗い輪郭(小さく映しても形が締まる)
        if kind == 'metal' and f in G.FACES and big:
            if x == 1 or y == 1:
                return 1                       # 面取りの明るい内の縁
            if x == w - 2 or y == h - 2:
                return -1
        if kind == 'leather' and f in G.SIDES and w >= 3:
            if y % 4 == 0 and x % 2 == 0:
                return -2                      # 巻きの縫い目
        if kind == 'wood' and f in G.SIDES and h >= 6 and y % 7 == 6:
            return -1                          # 継ぎ目
        if kind == 'cloth' and f in G.SIDES and (x + 2 * y) % 5 == 0:
            return -1                          # 織りの斜め目
        if kind == 'gem' and w >= 3 and h >= 3 and x == w // 3 and y == h // 3:
            return 2                           # 宝石の芯の光
        return None
    return pat


def finer(g, k=FINE):
    """形はそのまま、箱を k 倍の細かさで作り直す(アイテム欄の絵の立体は長さで合わせるので、見える大きさは同じ)。"""
    out = G.Gear(g.name + '_fine')
    out.bones = dict(g.bones)
    for c in g.cubes:
        o = tuple(v * k for v in c.origin)
        sz = tuple(v * k for v in c.size)
        pv = tuple(v * k for v in c.pivot) if c.pivot else None
        out.cubes.append(G.Cube(c.bone, o, sz, c.mat, rot=c.rot, pivot=pv, glow=c.glow, pattern=fine_pattern(c.pattern, c.mat), step=c.step))
    return out


def icons(GG, L):
    """見た目 L の、アイテム欄の絵だけの武器(作らない見た目は空)。"""
    if fine_wanted(L):
        return {'sword': finer(GG.make_sword(L)), 'spear': finer(GG.make_spear(L)), 'dagger': finer(GG.make_dagger(L))}
    if not wanted(L):
        return {}
    return {'sword': icon_sword(GG, L), 'spear': icon_spear(GG, L), 'dagger': icon_dagger(GG, L)}


def model_json(GG, L, kind):
    """手に持つ時などは今の立体、アイテム欄(gui)だけ絵の立体。"""
    hand = GG.obj_model(L.id, kind, GG.DISPLAY[kind])
    icon = GG.obj_model(L.id, kind + '_icon', {'gui': GG.DISPLAY[kind]['gui']})
    return {'loader': 'neoforge:separate_transforms', 'gui_light': 'front', 'base': hand, 'perspectives': {'gui': icon}}


def _shot(g, tmp, cell):
    from geoshot import shot
    for c in g.cubes:           # 確認の絵の描き手は x を裏返して描くので、回した箱の向きを合わせる(ゲームの立体はそのまま)
        if c.rot:
            c.rot = (c.rot[0], -c.rot[1], -c.rot[2])
    geo, im, gl = G.build(g)
    gp = os.path.join(tmp, 'w.geo.json')
    json.dump(geo, open(gp, 'w'))
    im.save(os.path.join(tmp, 'w.png'))
    gl.save(os.path.join(tmp, 'w_g.png'))
    shot(gp, os.path.join(tmp, 'w.png'), os.path.join(tmp, 'v.png'), yaw=195, pitch=10, size=cell, glow_path=os.path.join(tmp, 'w_g.png'), bg=(44, 46, 52))
    return Image.open(os.path.join(tmp, 'v.png')).convert('RGB')


def preview(GG, table, name):
    """確認の絵: 見た目ごとに 1 段(今の剣 → 絵の剣・槍・短剣)。"""
    table = [L for L in table if wanted(L) or fine_wanted(L)]
    if not table:
        return None
    tmp = os.path.join(PREVIEW, '_gear_tmp')
    os.makedirs(tmp, exist_ok=True)
    cell, per_row = 200, 2
    rows = (len(table) + per_row - 1) // per_row
    sheet = Image.new('RGB', (cell * 4 * per_row, (cell + 16) * rows), (30, 30, 34))
    dr = ImageDraw.Draw(sheet)
    for i, L in enumerate(table):
        ox, oy = (i % per_row) * cell * 4, (i // per_row) * (cell + 16)
        ic = icons(GG, L)
        for k, g in enumerate((GG.make_sword(L), ic['sword'], ic['spear'], ic['dagger'])):
            sheet.paste(_shot(g, tmp, cell), (ox + cell * k, oy + 16))
        dr.text((ox + 4, oy + 2), '%s (%s)  now sword -> icon sword / spear / dagger' % (L.id, L.motif), fill=(230, 230, 230))
    out = os.path.join(PREVIEW, 'gear_icons_%s.png' % name)
    sheet.save(out)
    return out
