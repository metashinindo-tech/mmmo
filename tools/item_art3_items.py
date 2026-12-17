"""アイテムの絵 第 3 版の定義(32×32)。描き方は tools/item_art3.py と docs/notes/p4-art-manual.md。"""
import math

import numpy as np

from item_art3 import ART, PX, PY, art, ellipse_m, poly_m


def sphere_n(cx, cy, rx, ry=None):
    ry = rx if ry is None else ry
    u, v = (PX - cx) / rx, (PY - cy) / ry
    return np.stack([u, v, np.sqrt(np.clip(1 - u * u - v * v, 0, 1))], -1)


# ---- 武器 ---------------------------------------------------------------
@art('sword')
def _sword(c):
    c.tube([(10, 22), (5.5, 26.5)], 1.6, 'leather')
    c.line([(8, 23), (9, 24)], None, 1, over=True).line([(6, 25), (7, 26)], None, 1, over=True)
    c.sphere(4.0, 28.0, 2.3, 'gold')
    c.blade(11.5, 20.5, 29.6, 2.4, 2.7, 'steel', tip=0.2)
    c.tube([(6.5, 15.5), (11, 20), (15.5, 24.5)], 1.8, 'gold')
    c.sphere(6.2, 15.2, 2.0, 'gold')
    c.sphere(15.8, 24.8, 2.0, 'gold')
    c.spec(26, 4).spec(4, 27)


# ---- 牙 -----------------------------------------------------------------
def fang(c, mat, root, path=((8.5, 6), (10.5, 13), (16, 21), (26, 28.5)), radii=(5.2, 4.6, 3.0, 0.5)):
    c.tube(list(path), None, mat, radii=list(radii))
    (x0, y0) = path[0]
    c.tube([(x0 - 4.0, y0 + 0.5), (x0 - 1, y0 - 2.4), (x0 + 3.6, y0 - 2.6)], 2.3, root)
    c.spec(int(x0 - 1), int(y0 + 4), 1)


@art('wolf_fang')
def _wolf_fang(c):
    fang(c, 'ivory', 'horn')


# ---- 装飾品 -------------------------------------------------------------
@art('ring')
def _ring(c):
    c.ring(17, 19, 10.5, 8.0, 2.3, 'gold', rot=-18)
    c.sphere(9.5, 11.0, 4.8, 'gold')
    c.gem(9, 9.5, [(4.5, 9), (6, 5.5), (10, 4.5), (13.5, 7), (14, 11), (11, 14), (7, 13.5)], [(7.5, 8), (10, 7), (11.5, 9.5), (9.5, 11.5), (7.5, 10.5)], 'ruby')
    c.spec(8, 7).spec(20, 13)


# ---- 薬瓶 ---------------------------------------------------------------
def flask(c, liquid):
    c.cyl(9.6, 5.6, 2.5, 1.0, 8, 'glass', rot=-32, top=3)
    c.cyl(7.6, 2.4, 3.2, 1.3, 3.6, 'cork', rot=-32, top=5)
    c.sphere(17.5, 19.5, 10.0, 'glass')
    n = sphere_n(17.5, 19.5, 10.0)
    liq = ellipse_m(17.5, 19.5, 8.4, 8.4) & (PY > 17.0 - (PX - 17.5) * 0.12)
    c.add(liq, liquid, n, outline=False)
    c.disc(17.3, 17.4, 8.0, 1.7, liquid, 5, rot=-7)
    c.shade(liq & (PY > 24) & (PX > 17), -1)
    c.spec(11, 14, 2).spec(11, 15).spec(22, 25)


@art('ward_poison')
def _ward_poison(c):
    flask(c, 'liq_green')


@art('ward_bleed')
def _ward_bleed(c):
    flask(c, 'liq_red')


@art('ward_stun')
def _ward_stun(c):
    flask(c, 'liq_yellow')


# ---- 硬貨 ---------------------------------------------------------------
def coin(c, mat, mark):
    c.cyl(16, 14.5, 11.5, 9.0, 3.2, mat, top=4)
    c.ellipse(16, 14.5, 11.5, 9.0, mat, bevel=2.0, depth=0.8, outline=False)
    ringm = ellipse_m(16, 14.5, 8.6, 6.4) & ~ellipse_m(16, 14.5, 7.6, 5.5)
    c.shade(ringm, -1)
    for pts, tone in mark:
        c.line(pts, None, tone, over=True)
    c.spec(9, 10, 2)


@art('old_coin')
def _old_coin(c):
    coin(c, 'gold', [([(13, 12), (19, 12)], 2), ([(16, 10), (16, 18)], 2), ([(13, 16), (19, 16)], 2), ([(14, 11), (18, 11)], 5)])


# ---- 結晶 ---------------------------------------------------------------
@art('frost_crystal')
def _frost_crystal(c):
    c.prism(10.5, 27.5, -118, 15, 3.4, 'ice')
    c.prism(21.5, 27.5, -58, 16, 3.6, 'ice')
    c.prism(15.5, 29.5, -92, 27, 5.0, 'ice')
    c.line([(13, 8), (13, 24)], None, 5, over=True)
    c.spec(13, 6).spec(13, 7).spec(7, 18).spec(25, 17)


@art('salt_crystal')
def _salt(c):
    c.box(9, 24, 6, 6, 8, 'salt', tones=(5, 3, 2))
    c.box(25, 24, 5, 5, 7, 'salt', tones=(5, 3, 2))
    c.box(16.5, 29.5, 9, 9, 10, 'salt', tones=(5, 3, 1))
    c.spec(15, 12, 2).spec(8, 10).spec(25, 12)


# ---- 巻物・本 -----------------------------------------------------------
@art('travel_scroll')
def _scroll(c):
    c.blob([(10, 13), (21, 7), (29.5, 18), (26, 21), (28.5, 25), (16, 30), (7, 21)], 'paper', bevel=1.6, depth=0.6)
    c.line([(14, 17), (22, 14)], None, 2, over=True).line([(15, 20), (24, 17)], None, 2, over=True).line([(17, 24), (23, 22)], None, 2, over=True)
    c.cyl(5.5, 19.5, 4.4, 2.0, 20, 'parch', rot=-131, top=3)
    c.px(5, 19, 'parch', 1).px(6, 20, 'parch', 1).px(4, 20, 'parch', 2)
    c.tube([(9.6, 9.2), (15.4, 15.6)], 1.3, 'cloth_red')
    c.sphere(12.4, 12.6, 2.0, 'gold')


@art('charred_page')   # 焼けた頁(焼けた記録庫の捧げ物。2026-11-20)
def _charred_page(c):
    c.blob([(8, 9), (24, 6), (27, 24), (11, 27)], 'paper', bevel=1.4, depth=0.5)
    c.line([(12, 12), (22, 10)], None, 2, over=True).line([(12, 16), (23, 14)], None, 2, over=True).line([(13, 20), (21, 18)], None, 2, over=True)
    c.blob([(20, 5), (28, 9), (28, 16), (24, 12)], 'darkwood', bevel=0.8, depth=0.4)
    c.sphere(25, 8, 1.8, 'cloth_red')
    c.sphere(25, 8, 0.9, 'gold')


@art('tax_writ')   # 徴税の証文(天秤の徴税人の捧げ物。2026-11-19)
def _tax_writ(c):
    c.blob([(10, 13), (21, 7), (29.5, 18), (26, 21), (28.5, 25), (16, 30), (7, 21)], 'paper', bevel=1.6, depth=0.6)
    c.line([(14, 17), (24, 14)], None, 2, over=True).line([(15, 21), (25, 18)], None, 2, over=True)
    c.cyl(5.5, 19.5, 4.4, 2.0, 20, 'parch', rot=-131, top=3)
    c.sphere(22, 25, 2.6, 'cloth_red')
    c.sphere(22, 25, 1.2, 'gold')


@art('skill_book')
def _skill_book(c):
    def emblem(c):
        c.gem(16.5, 15.5, [(16.5, 9.5), (21, 15), (17, 21.5), (12, 16)], [(16.5, 13), (18.5, 15.3), (16.8, 18), (14.5, 15.8)], 'gold')
    book(c, 'cloth_blue', emblem)


# ---- 核 -----------------------------------------------------------------
@art('heat_orb')
def _heat_orb(c):
    c.sphere(16, 16, 12.5, 'fire')
    c.sphere(13.2, 12.8, 6.4, 'sun', outline=False)
    c.tube([(20, 24), (24, 20), (24.5, 14)], 1.0, 'sun', outline=False)
    c.spec(11, 10, 2).spec(11, 11)


# ---- 毛皮 ---------------------------------------------------------------
def pelt(c, mat, spots=()):
    pts = [(6, 6), (9, 4), (12, 6.5), (16, 3.5), (20, 6.5), (23, 4), (27, 6), (25.5, 11), (27.5, 15), (25, 20), (29, 27),
           (23, 25), (20, 28.5), (16, 25.5), (12, 28.5), (9, 25), (3, 27), (7, 20), (4.5, 15), (6.5, 11)]
    c.blob(pts, mat, bevel=2.6, depth=0.55)
    for x, y in spots:
        c.px(x, y, mat, 1).px(x + 1, y, mat, 1).px(x, y + 1, mat, 1).px(x + 1, y + 1, mat, 2)


@art('leopard_pelt')
def _leopard(c):
    pelt(c, 'fur_tan', [(10, 9), (17, 8), (22, 11), (13, 14), (19, 16), (9, 19), (15, 20), (22, 21), (12, 24)])


# ---- 鍵 -----------------------------------------------------------------
def key(c, metal, gem):
    c.tube([(12, 12), (26.5, 26.5)], 1.7, metal)
    c.tube([(22, 22), (19.2, 24.8)], 1.3, metal).tube([(25.6, 25.6), (22.8, 28.4)], 1.3, metal)
    c.sphere(13.2, 13.2, 2.6, metal)
    c.ring(8.5, 8.5, 5.4, 5.4, 2.1, metal)
    c.sphere(8.5, 8.5, 2.9, gem)
    c.spec(7, 7).spec(5, 4)


DUNGEON_GEM = {'gale_cave': 'wind', 'root_hollow': 'emerald', 'overgrown_temple': 'liq_green', 'wish_shrine': 'topaz', 'goblin_fort': 'ruby',
               'bandit_fort': 'amber', 'bergholm_mine': 'silver', 'ice_fortress': 'ice', 'puppet_manor': 'amethyst', 'dead_city': 'jet'}


def token(c, gem):
    # 証: 紐の環の付いた盾の形の銅の札に、ダンジョンの色の石
    c.ring(16, 4.5, 2.6, 2.6, 1.3, 'copper')
    c.blob([(5.5, 7), (26.5, 7), (26.5, 18), (16, 30), (5.5, 18)], 'copper', bevel=2.4, depth=0.8)
    c.blob([(9, 10.5), (23, 10.5), (23, 17.5), (16, 25.5), (9, 17.5)], 'copper', bevel=1.2, depth=-0.6, outline=False, rough=0)
    c.sphere(16, 16.5, 4.4, gem)
    c.spec(14, 14).spec(8, 9)


for _d, _g in DUNGEON_GEM.items():
    ART['key_' + _d] = (lambda c, g=_g: key(c, 'brass', g))
    ART['token_' + _d] = (lambda c, g=_g: token(c, g))


@art('house_key')
def _house_key(c):
    c.tube([(12, 12), (26.5, 26.5)], 1.7, 'iron')
    c.tube([(22, 22), (19.2, 24.8)], 1.3, 'iron').tube([(25.6, 25.6), (22.8, 28.4)], 1.3, 'iron')
    c.sphere(13.2, 13.2, 2.6, 'iron')
    c.ring(8.5, 8.5, 5.6, 5.6, 2.2, 'iron')
    c.spec(5, 4)


# ---- ジェム -------------------------------------------------------------
def brilliant(c, cx, top, w, h, mat):
    gy = top + h * 0.34
    c.plane([(cx - 0.3 * w, top), (cx + 0.3 * w, top), (cx + 0.5 * w, gy), (cx, top + h), (cx - 0.5 * w, gy)], mat, 3, outline=True)
    c.plane([(cx - 0.5 * w, gy), (cx - 0.3 * w, top), (cx - 0.16 * w, gy)], mat, 4)
    c.plane([(cx - 0.3 * w, top), (cx + 0.3 * w, top), (cx + 0.16 * w, gy), (cx - 0.16 * w, gy)], mat, 5)
    c.plane([(cx + 0.3 * w, top), (cx + 0.5 * w, gy), (cx + 0.16 * w, gy)], mat, 3)
    tip = (cx, top + h)
    cuts = [cx - 0.5 * w, cx - 0.16 * w, cx + 0.16 * w, cx + 0.5 * w]
    for (a, b), t in zip(zip(cuts, cuts[1:]), (4, 5, 2)):
        c.plane([(a, gy), (b, gy), tip], mat, t)
    c.shade(poly_m([(cx - 0.05 * w, gy), (cx + 0.16 * w, gy), tip]), -2)
    c.line([(cx - 0.5 * w + 1, gy), (cx + 0.5 * w - 1, gy)], None, 2, over=True)
    c.spec(int(cx - 0.2 * w), int(top + 1), 2)


GEM_ELEMENT = {'fire': 'ruby', 'water': 'sapphire', 'earth': 'amber', 'air': 'wind', 'thunder': 'topaz'}


def gem_tier(c, mat, tier):
    if tier == 1:      # 原石: 角ばった小さな塊
        c.gem(16, 17, [(9, 13), (15, 9), (22, 11), (25, 18), (19, 25), (11, 24), (7, 18)], [(13, 14), (18, 13), (20, 18), (15, 20)], mat)
        c.spec(14, 15)
    elif tier == 2:    # 磨いた楕円の石
        c.sphere(16, 16, 8.5, mat, ry=10)
        c.spec(12, 10, 2).spec(12, 11)
    elif tier == 3:
        brilliant(c, 16, 9, 18, 16, mat)
    elif tier == 4:
        brilliant(c, 16, 6, 24, 21, mat)
    else:              # 金の爪の台に留めた石(6 はきらめき付き)
        c.tube([(6, 13), (9, 22), (16, 27.5), (23, 22), (26, 13)], 1.5, 'gold')
        c.sphere(16, 28.2, 2.2, 'gold')
        brilliant(c, 16, 5, 23, 20, mat)
        c.sphere(5.6, 12.2, 1.9, 'gold').sphere(26.4, 12.2, 1.9, 'gold')
        if tier == 6:
            for x, y in ((3, 4), (28, 3), (29, 24)):
                for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
                    c.glow(x + dx, y + dy, mat, 6 if (dx, dy) == (0, 0) else 5)
            c.spec(15, 9).spec(16, 9).spec(15, 8).spec(15, 10)


for _e, _m in GEM_ELEMENT.items():
    for _t in range(1, 7):
        ART['gem_%s_%d' % (_e, _t)] = (lambda c, m=_m, t=_t: gem_tier(c, m, t))


# ---- 杯 -----------------------------------------------------------------
def cup(c, mat, gem):
    c.tube([(9, 8), (4.5, 8.5), (4.5, 13), (10, 15.5)], 1.3, mat)
    c.tube([(23, 8), (27.5, 8.5), (27.5, 13), (22, 15.5)], 1.3, mat)
    c.cyl(16, 25, 7.0, 2.2, 3.2, 'darkwood', top=4)
    c.tube([(16, 18), (16, 24)], 2.0, mat)
    c.blob([(7.5, 6), (24.5, 6), (23, 14), (19.5, 19.5), (12.5, 19.5), (9, 14)], mat, bevel=4.5, depth=0.9)
    c.disc(16, 6.3, 8.4, 2.3, mat, 1, outline=True)
    c.line([(8, 5), (12, 4), (20, 4), (24, 5)], None, 5, over=True)
    c.sphere(16, 12.5, 2.6, gem)
    c.spec(11, 9).spec(11, 10)


for _n, (_m, _g) in {'arena_ten': ('gold', 'ruby'), 'card_master': ('silver', 'sapphire'), 'dungeon_all': ('gold', 'emerald'),
                     'mount_max': ('copper', 'topaz'), 'secret_all': ('gold', 'amethyst')}.items():
    ART['trophy_' + _n] = (lambda c, m=_m, g=_g: cup(c, m, g))


# ---- 武器(続き) ---------------------------------------------------------
@art('dagger')
def _dagger(c):
    c.tube([(10, 22), (6.5, 25.5)], 1.6, 'darkwood')
    c.sphere(5.0, 27.0, 2.2, 'brass')
    c.blade(11, 21, 26.5, 5.5, 3.2, 'steel', tip=0.38)
    c.tube([(7.5, 17.5), (11, 21), (14.5, 24.5)], 1.7, 'brass')
    c.spec(23, 7).spec(5, 26)


@art('spear')
def _spear(c):
    c.tube([(3, 29), (19.5, 12.5)], 1.5, 'wood')
    c.blade(17.5, 14.5, 30, 2, 2.2, 'steel', tip=0.62, w1=4.0)
    c.tube([(15, 14), (18, 17)], 1.7, 'cloth_red')
    c.spec(26, 5)


@art('staff')
def _staff(c):
    c.tube([(3, 29), (12, 20), (19, 12.5)], 1.6, 'darkwood')
    c.tube([(19, 12.5), (17.5, 7), (21, 3), (26.5, 4), (28.5, 9.5), (26, 14)], 1.4, 'darkwood')
    c.sphere(22.8, 9.2, 4.8, 'sapphire')
    c.tube([(16, 14), (18.5, 16.5)], 1.6, 'gold')
    c.spec(21, 7, 2).spec(21, 8)


@art('shield')
def _shield(c):
    c.blob([(4.5, 4), (27.5, 4), (27.5, 16), (16, 30), (4.5, 16)], 'silver', bevel=2.2, depth=0.9)
    c.blob([(8, 7.5), (24, 7.5), (24, 15.5), (16, 25.5), (8, 15.5)], 'cloth_blue', bevel=2.2, depth=0.5)
    c.plane([(14.8, 9), (17.2, 9), (17.2, 23), (14.8, 23)], 'gold', 4, outline=True)
    c.plane([(10.5, 12.5), (21.5, 12.5), (21.5, 14.9), (10.5, 14.9)], 'gold', 4, outline=True)
    c.sphere(16, 13.7, 2.6, 'gold')
    c.spec(6, 6).spec(25, 6).spec(15, 12)


# ---- 防具 ---------------------------------------------------------------
@art('armor')
def _armor(c):
    c.blob([(9, 7), (13, 5), (16, 8), (19, 5), (23, 7), (25.5, 14), (23.5, 28), (8.5, 28), (6.5, 14)], 'steel', bevel=5, depth=0.9)
    c.sphere(6.2, 9.8, 4.8, 'steel', ry=4.2)
    c.sphere(25.8, 9.8, 4.8, 'steel', ry=4.2)
    c.line([(16, 9), (16, 22)], None, 2, over=True).line([(15, 9), (15, 22)], None, 5, over=True)
    c.plane([(8.6, 23), (23.4, 23), (23.6, 26.4), (8.4, 26.4)], 'leather', 3, outline=True)
    c.plane([(14.5, 23.3), (17.5, 23.3), (17.5, 26.2), (14.5, 26.2)], 'gold', 4, outline=True)
    c.spec(10, 10).spec(4, 8)


@art('helm')
def _helm(c):
    c.tube([(12, 4), (16, 2.2), (21, 3.5), (25.5, 8)], 2.0, 'cloth_red')
    c.blob([(5.5, 15), (7, 9), (12, 5), (20, 5), (25, 9), (26.5, 15), (26.5, 27), (19.5, 27), (19.5, 21), (12.5, 21), (12.5, 27), (5.5, 27)],
           'steel', bevel=5, depth=0.9)
    c.plane([(8, 15.5), (24, 15.5), (24, 18), (8, 18)], 'black', 1, outline=True)
    c.plane([(15, 11), (17, 11), (17, 22), (15, 22)], 'steel', 5, outline=True)
    c.line([(7, 14), (25, 14)], None, 5, over=True)
    c.spec(10, 8).spec(11, 8)


@art('greaves')
def _greaves(c):
    c.tube([(10.5, 8), (10, 28)], 4.4, 'steel', r1=3.2)
    c.tube([(21.5, 8), (22, 28)], 4.4, 'steel', r1=3.2)
    c.sphere(10.4, 17.5, 3.8, 'steel')
    c.sphere(21.6, 17.5, 3.8, 'steel')
    c.blob([(5.5, 3), (26.5, 3), (26.5, 8.5), (5.5, 8.5)], 'leather', bevel=1.6, depth=0.7)
    c.plane([(14.5, 4), (17.5, 4), (17.5, 7.5), (14.5, 7.5)], 'gold', 4, outline=True)
    c.spec(9, 16).spec(20, 16)


@art('boots')
def _boots(c):
    def boot(dx, dy):
        c.blob([(5 + dx, 4 + dy), (13 + dx, 4 + dy), (13 + dx, 17 + dy), (20 + dx, 19.5 + dy), (22.5 + dx, 24 + dy), (22.5 + dx, 27 + dy), (5 + dx, 27 + dy)],
               'leather', bevel=3.2, depth=0.9)
        c.plane([(4.4 + dx, 26 + dy), (23 + dx, 26 + dy), (23 + dx, 28.6 + dy), (4.4 + dx, 28.6 + dy)], 'darkwood', 2, outline=True)
        c.plane([(4.4 + dx, 3.4 + dy), (13.6 + dx, 3.4 + dy), (13.6 + dx, 6.8 + dy), (4.4 + dx, 6.8 + dy)], 'leather', 5, outline=True)
    boot(7, -1)
    boot(0, 1)
    c.spec(7, 10)


# ---- 装飾品(続き) -------------------------------------------------------
@art('necklace')
def _necklace(c):
    path = [(6, 3), (6.5, 11), (11, 18.5), (16, 21), (21, 18.5), (25.5, 11), (26, 3)]
    c.tube(path, 1.2, 'gold')
    for k in range(4, 21, 4):
        c.px(6, k, 'gold', 1).px(26, k, 'gold', 1)
    c.px(9, 16, 'gold', 1).px(23, 16, 'gold', 1).px(12, 19, 'gold', 1).px(20, 19, 'gold', 1)
    c.sphere(16, 21.6, 2.0, 'gold')
    c.gem(16, 26.5, [(16, 22.5), (20.5, 25.5), (19.5, 29), (16, 31), (12.5, 29), (11.5, 25.5)], [(16, 24.5), (18, 26.5), (16, 29), (14, 26.5)], 'sapphire')
    c.spec(15, 25)


@art('bracelet')
def _bracelet(c):
    c.ring(16, 16, 12.2, 8.6, 3.0, 'brass', rot=-8)
    c.sphere(15.2, 24.4, 3.0, 'emerald')
    c.sphere(7.6, 21.0, 1.8, 'emerald')
    c.sphere(23.6, 22.4, 1.8, 'emerald')
    c.spec(14, 23).spec(6, 12, 2)


# ---- 牙・角・爪(続き) ---------------------------------------------------
@art('frost_fang')
def _frost_fang(c):
    fang(c, 'petal_ice', 'ice')


@art('glass_fang')
def _glass_fang(c):
    fang(c, 'sand_glass', 'clay', path=((8.5, 6), (9.5, 14), (14, 23), (26, 28.5)))


@art('king_fang')
def _king_fang(c):
    fang(c, 'ivory', 'gold', radii=(6.2, 5.6, 3.8, 0.6))


@art('wind_fang')
def _wind_fang(c):
    fang(c, 'wind', 'teal', path=((8.5, 6), (12, 12), (18, 19), (27, 26)), radii=(4.6, 4.0, 2.6, 0.5))


@art('worm_fang')
def _worm_fang(c):
    c.tube([(23, 6), (21, 14), (15, 22), (4, 27.5)], None, 'bluesteel', radii=[5.6, 5.0, 3.4, 0.5])
    c.tube([(19, 4), (23.5, 3), (27.5, 6.5)], 2.5, 'iron_dark')
    c.line([(20, 10), (24, 12)], None, 2, over=True).line([(17, 15), (21, 18)], None, 2, over=True)
    c.spec(20, 8)


@art('quartz_tusk')
def _quartz_tusk(c):
    c.tube([(6, 27), (8.5, 18), (15.5, 11), (28, 3.5)], None, 'quartz', radii=[4.8, 4.4, 3.2, 0.5])
    c.tube([(2.5, 25.5), (5.5, 29), (9.5, 29.5)], 2.3, 'stone')
    c.spec(9, 15).spec(10, 14)


@art('queen_claw')
def _queen_claw(c):
    c.tube([(7.5, 20), (6, 11), (10.5, 3.5)], None, 'petal_ice', radii=[2.8, 2.2, 0.5])
    c.tube([(13, 20), (15.5, 11), (23, 4.5)], None, 'petal_ice', radii=[3.0, 2.4, 0.5])
    c.tube([(18, 22.5), (24, 17), (30, 15.5)], None, 'petal_ice', radii=[2.8, 2.2, 0.5])
    c.ellipse(11.5, 23.5, 9.0, 6.0, 'fur_gray', bevel=4, depth=0.8, rot=10)
    c.spec(6, 9).spec(15, 9).spec(23, 16)


@art('deer_antler')
def _antler(c):
    c.tube([(8.5, 19), (15, 15.5), (22.5, 7.5)], None, 'horn', radii=[2.0, 1.8, 0.6])
    c.tube([(15, 15.5), (22, 17), (27, 13.5)], None, 'horn', radii=[1.6, 1.4, 0.5])
    c.tube([(6.5, 29), (8, 20), (11, 12), (9.5, 2.5)], None, 'horn', radii=[2.6, 2.4, 1.9, 0.6])
    c.tube([(11, 12), (16.5, 6.5)], 1.5, 'horn', r1=0.5)
    c.sphere(6.2, 28.2, 3.2, 'bone')


@art('ibex_horn')
def _ibex_horn(c):
    c.tube([(5.5, 28), (6, 17), (11.5, 8.5), (20, 5), (26.5, 8.5), (28.5, 16)], None, 'petal_ice', radii=[4.6, 4.4, 4.0, 3.2, 2.2, 0.5])
    for a, b in [((1.5, 23), (10, 24.5)), ((2, 17), (9.5, 19.5)), ((4.5, 11), (11, 15)), ((10, 5.5), (13.5, 11.5)), ((17, 2.5), (18, 8.5)), ((23.5, 4.5), (22, 9.5))]:
        c.line([a, b], None, 2, over=True)
    c.spec(5, 14).spec(12, 6)


@art('bison_crystal')
def _bison_crystal(c):
    c.prism(14, 24, -28, 15, 3.0, 'amethyst')
    c.prism(9, 23, -72, 21, 3.8, 'amethyst')
    c.tube([(3.5, 26.5), (9, 25), (15, 27)], 3.2, 'bone')
    c.spec(11, 8).spec(21, 16)


@art('bee_stinger')
def _stinger(c):
    c.tube([(11, 20), (20, 11.5), (29.5, 2.5)], None, 'jet', radii=[3.0, 1.8, 0.4])
    n = sphere_n(8.5, 22.5, 7.0)
    c.sphere(8.5, 22.5, 7.0, 'mane')
    for k in (0, 1):
        band = ellipse_m(8.5, 22.5, 7.0, 7.0) & (np.abs((PX - 8.5) + (PY - 22.5) + 3.5 - k * 6.5) < 1.4)
        c.add(band, 'black', n, outline=False)
    c.spec(5, 19).spec(22, 9)


# ---- 結晶・欠片(続き) ---------------------------------------------------
@art('ape_ice')
def _ape_ice(c):
    c.blob([(5, 8), (12, 3), (17, 6.5), (26, 4), (28.5, 13), (24, 17), (27.5, 26), (16, 29.5), (10, 24.5), (3, 25.5), (6.5, 16)], 'ice', bevel=2.4, depth=0.8)
    c.line([(12, 4), (14, 12), (24, 17)], None, 2, over=True).line([(14, 12), (10, 24)], None, 2, over=True).line([(7, 9), (13, 11)], None, 5, over=True)
    c.spec(9, 7, 2).spec(18, 20)


@art('king_ice')
def _king_ice(c):
    c.prism(9, 28, -114, 15, 3.4, 'bluesteel')
    c.prism(23, 28, -62, 14, 3.4, 'bluesteel')
    c.prism(15.5, 29.5, -90, 27.5, 5.4, 'ice')
    c.line([(13, 7), (13, 25)], None, 5, over=True)
    c.spec(13, 5).spec(13, 6).spec(16, 2)


@art('chief_shard')
def _chief_shard(c):
    c.prism(21, 28, -50, 12, 3.0, 'wind')
    c.prism(11, 29.5, -72, 28.5, 5.6, 'wind')
    c.spec(12, 10).spec(13, 9).spec(13, 8)


@art('wish_shard')
def _wish_shard(c):
    c.gem(16, 16, [(12, 2.5), (23, 6.5), (29.5, 18), (18.5, 29.5), (6, 24.5), (2.5, 12)], [(13, 10), (20, 11.5), (21.5, 19), (14.5, 21.5), (10, 16)], 'topaz')
    for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (2, 0), (-2, 0), (0, 2), (0, -2)):
        c.spec(16 + dx, 15 + dy)


@art('seal_key_shard')
def _seal_shard(c):
    c.tube([(17, 17), (22, 22)], 2.1, 'brass')
    c.ring(12, 12, 7.2, 7.2, 2.7, 'brass', a0=35, a1=335)
    c.plane([(21, 20), (25.5, 21), (23, 23.5), (25, 26), (20.5, 25), (19, 23)], 'brass', 2, outline=True)
    c.px(8, 6, 'teal', 5).px(9, 6, 'teal', 6).px(5, 11, 'teal', 5).px(6, 17, 'teal', 5).px(15, 5, 'teal', 5)
    c.spec(6, 8)


@art('vessel_shard')
def _vessel_shard(c):
    c.blob([(4, 10), (20, 4.5), (28.5, 12), (24, 19), (27.5, 27), (13, 25.5), (7, 18)], 'clay', bevel=2.2, depth=0.6)
    c.tube([(4.5, 10), (12, 6.2), (20, 4.6)], 1.3, 'clay', outline=False, rough=0)
    c.tube([(9.5, 15.5), (17, 12.5), (25, 13.5)], 1.0, 'teal', outline=False)
    c.tube([(11, 20), (18, 17.5), (24, 19.5)], 0.8, 'teal', outline=False)
    c.line([(5, 9), (19, 4)], None, 5, over=True)


@art('mourning_jet')
def _jet(c):
    c.tube([(16, 3), (16, 10), (16, 19.5)], None, 'jet', radii=[0.9, 5.4, 9.8])
    c.spec(11, 14, 2).spec(11, 15).spec(12, 13).spec(20, 25)


@art('enhance_stone')
def _enhance(c):
    c.gem(16, 16.5, [(10, 3.5), (22, 3.5), (28.5, 12), (26, 22.5), (17, 29.5), (8, 25.5), (3.5, 14)], [(12, 10), (20, 9), (23, 15.5), (18, 21.5), (11, 19)], 'sapphire')
    c.line([(16, 12), (16, 19)], None, 6, over=True).line([(14, 14), (16, 12), (18, 14)], None, 6, over=True)
    c.spec(9, 7)


# ---- 硬貨・印(続き) -----------------------------------------------------
@art('buyer_coin')
def _buyer_coin(c):
    coin(c, 'silver', [([(14, 11), (18, 11), (18, 14), (14, 14), (14, 18), (18, 18)], 2)])


@art('ferry_coin')
def _ferry_coin(c):
    coin(c, 'ferry', [])
    c.plane([(13.5, 12), (18.5, 12), (18.5, 17), (13.5, 17)], 'black', 1, outline=True)


@art('buyer_seal')
def _buyer_seal(c):
    c.cyl(16, 21, 10, 3.2, 5.5, 'brass', top=4)
    c.tube([(16, 12), (16, 20)], 3.0, 'darkwood')
    c.sphere(16, 8, 5.6, 'darkwood')
    c.line([(8, 25), (24, 25)], None, 2, over=True)
    c.spec(13, 5).spec(9, 20)


@art('coin_mold')
def _coin_mold(c):
    c.box(16, 29.5, 13, 13, 4, 'clay', tones=(4, 3, 2))
    for cx in (10.5, 21.5):
        c.disc(cx, 19, 3.6, 2.0, 'clay', 1)
        c.line([(cx - 2, 20.5), (cx + 2, 20.5)], None, 5, over=True)
    c.disc(16, 15.2, 3.2, 1.8, 'clay', 1).disc(16, 22.8, 3.2, 1.8, 'clay', 1)


@art('arena_mark')
def _arena_mark(c):
    c.plane([(8.5, 2), (15, 2), (17.5, 14), (11.5, 15)], 'cloth_red', 4, outline=True)
    c.plane([(17, 2), (23.5, 2), (20.5, 15), (14.5, 14)], 'cloth_red', 2, outline=True)
    c.ellipse(16, 20.5, 9.2, 9.2, 'gold', bevel=2.6, depth=0.9)
    c.line([(12, 16.5), (20, 24.5)], None, 2, over=True).line([(20, 16.5), (12, 24.5)], None, 2, over=True)
    c.line([(11, 16.5), (19, 24.5)], None, 6, over=True).line([(19, 16.5), (11, 24.5)], None, 6, over=True)
    c.spec(10, 14)


@art('oath_crest')
def _oath_crest(c):
    c.blob([(5.5, 4), (26.5, 4), (26.5, 15.5), (16, 30), (5.5, 15.5)], 'iron', bevel=2.4, depth=0.9)
    c.ring(16, 13.5, 4.8, 4.8, 1.6, 'brass')
    c.line([(16, 19), (16, 25)], None, 2, over=True)
    for x, y in [(7, 14), (8, 15), (8, 14), (23, 6), (24, 7), (22, 20), (21, 21), (11, 22), (10, 21)]:
        c.px(x, y, 'rust', 3)
    c.spec(8, 6)


@art('warlord_badge')
def _warlord_badge(c):
    c.blob([(2.5, 3.5), (9, 9.5), (23, 9.5), (29.5, 3.5), (27.5, 16), (22, 28.5), (10, 28.5), (4.5, 16)], 'iron_dark', bevel=2.6, depth=0.9)
    c.sphere(16, 18, 3.8, 'ruby')
    c.line([(9, 13), (23, 13)], None, 1, over=True)
    c.spec(15, 16).spec(5, 7).spec(12, 25)


# ---- 毛皮・羽・草(続き) -------------------------------------------------
@art('moss_pelt')
def _moss_pelt(c):
    pelt(c, 'fur_moss')
    for x, y in [(10, 9), (18, 8), (22, 13), (13, 15), (9, 20), (17, 21), (22, 22)]:
        c.px(x, y, 'moss', 5).px(x + 1, y - 1, 'moss', 5).px(x + 1, y, 'moss', 4)


@art('mirage_fur')
def _mirage(c):
    c.tube([(7, 26), (8, 15), (11.5, 4.5)], None, 'mirage', radii=[3.0, 2.8, 0.6])
    c.tube([(8, 26), (17, 19.5), (28, 13)], None, 'mirage', radii=[3.0, 2.8, 0.6])
    c.tube([(7.5, 26), (13, 16.5), (21, 6.5)], None, 'mirage', radii=[3.4, 3.2, 0.6])
    c.tube([(3.5, 24.5), (7, 28), (11, 29.5)], 2.3, 'leather')


@art('golden_mane')
def _mane(c):
    for k, (x, sway) in enumerate(((7, -2), (12.5, 1.5), (18.5, -1.5), (24.5, 2))):
        c.tube([(x, 6), (x + sway, 14), (x - sway, 21), (x + sway * 0.5, 29)], None, 'mane', radii=[3.0, 3.2, 2.8, 0.8])
    c.tube([(3.5, 8.5), (16, 6.5), (28.5, 8.5)], 2.0, 'cloth_red')
    c.sphere(16, 6.6, 2.4, 'gold')


@art('fire_plume')
def _plume(c):
    c.blob([(3.5, 29), (8, 19), (15, 10), (24, 4), (29.5, 2.5), (28.5, 9), (22, 17.5), (13, 25.5)], 'feather', bevel=2.6, depth=0.6)
    c.blob([(23.5, 4.5), (29.5, 2.5), (28.5, 9), (24.5, 8.5)], 'sun', bevel=2.0, depth=0.6, outline=False)
    for k in range(8, 24, 4):
        c.line([(k, 30 - k), (k - 3, 28 - k)], None, 2, over=True).line([(k, 30 - k), (k + 2.5, 33 - k)], None, 2, over=True)
    c.line([(4, 28), (27, 5)], None, 5, over=True)
    c.glow(30, 12, 'sun', 5).glow(21, 2, 'fire', 5)


@art('frost_petal')
def _petal(c):
    c.blob([(6, 28.5), (4.5, 17), (10.5, 7), (20, 3), (27.5, 6), (27.5, 15.5), (21, 24.5), (12, 28.5)], 'petal_ice', bevel=3.2, depth=0.8)
    c.line([(7, 27), (15, 16), (24, 7)], None, 2, over=True)
    c.spec(10, 12, 2).spec(19, 6).spec(22, 17).spec(13, 22)


@art('drowned_weed')
def _drowned_weed(c):
    c.tube([(11, 29), (7, 20), (10.5, 12), (6.5, 3)], None, 'teal_weed', radii=[2.2, 2.4, 2.0, 0.7])
    c.tube([(21, 29), (25, 20), (21, 12), (26, 4)], None, 'teal_weed', radii=[2.2, 2.4, 2.0, 0.7])
    c.tube([(16, 29), (17.5, 19), (14.5, 10), (17, 1.5)], None, 'teal_weed', radii=[2.4, 2.6, 2.2, 0.7])
    c.tube([(9, 25.5), (16, 27), (23, 25.5)], 1.7, 'moss')


@art('cursed_straw')
def _straw(c):
    for x0, x1 in ((7, 4), (11.5, 10), (16, 16), (20.5, 22), (25, 28)):
        c.tube([(x0 + (x0 - 16) * 0.1, 29), (x0, 16), (x1, 2.5)], None, 'straw', radii=[1.7, 2.0, 1.2])
    c.tube([(5.5, 17.5), (16, 16), (26.5, 17.5)], 2.1, 'cloth_purple')
    c.line([(15, 12), (19, 20)], 'iron_dark', 1).px(14, 11, 'iron', 5).px(15, 11, 'iron', 4)


@art('marsh_herb')
def _herb(c):
    c.tube([(15, 29), (14.5, 20)], 1.1, 'leaf').tube([(17, 29), (17.5, 20)], 1.1, 'leaf')
    c.blob([(14, 21), (5, 16), (2.5, 6), (10, 10), (15, 17)], 'leaf', bevel=2.6, depth=0.7)
    c.blob([(18, 21), (27, 16), (29.5, 6), (22, 10), (17, 17)], 'leaf', bevel=2.6, depth=0.7)
    c.blob([(16, 20), (11.5, 11), (16, 1.5), (20.5, 11)], 'leaf', bevel=2.8, depth=0.7)
    c.line([(16, 4), (16, 18)], None, 2, over=True).line([(5, 8), (13, 18)], None, 2, over=True).line([(27, 8), (19, 18)], None, 2, over=True)
    c.tube([(12.5, 23), (19.5, 23)], 1.6, 'cloth_red')


@art('heartwood')
def _heartwood(c):
    c.cyl(16, 12.5, 11.5, 7.2, 10.5, 'bark', top=4, top_mat='wood')
    c.shade(ellipse_m(16, 12.5, 8.4, 5.0) & ~ellipse_m(16, 12.5, 7.2, 4.2), -1)
    c.shade(ellipse_m(16, 12.5, 5.0, 2.9) & ~ellipse_m(16, 12.5, 3.8, 2.1), -1)
    c.disc(16, 12.5, 2.2, 1.3, 'emerald', 5)
    c.blob([(25, 14), (29.5, 8), (30, 14.5), (27, 17)], 'leaf', bevel=1.6, depth=0.6)
    c.spec(15, 12)


def seed(c, mat, sprout):
    c.tube([(22, 4), (17.5, 11.5), (13.5, 20)], None, mat, radii=[1.0, 6.4, 9.4])
    c.line([(21, 6), (16, 14), (11, 27)], None, 2, over=True)
    c.tube([(22, 4.5), (25, 2.5), (29, 4)], 1.3, sprout)
    c.spec(10, 15).spec(11, 14)


@art('ancient_seed')
def _ancient_seed(c):
    seed(c, 'bark', 'leaf')


@art('spirit_seed')
def _spirit_seed(c):
    seed(c, 'teal', 'emerald')
    c.glow(4, 6, 'teal', 5).glow(27, 22, 'teal', 5)


@art('spore_sac')
def _spore(c):
    c.tube([(16, 10), (16, 4.5)], 3.6, 'spore', r1=2.6)
    c.sphere(16, 19.5, 10.5, 'spore', ry=9.8)
    c.tube([(12, 9.5), (20, 9.5)], 1.3, 'leather')
    for x, y in [(10, 17), (14, 22), (20, 16), (22, 23), (16, 26)]:
        c.px(x, y, 'spore', 1).px(x + 1, y, 'spore', 2)
    c.glow(12, 1, 'spore', 4).glow(20, 2, 'spore', 5).glow(16, 0, 'spore', 4)


@art('toad_eye')
def _toad_eye(c):
    c.sphere(16, 16, 12.5, 'eye')
    c.shade(ellipse_m(16, 16, 12.5, 12.5) & ~ellipse_m(16, 16, 9.5, 9.5), -1)
    c.plane([(14.5, 6.5), (17.5, 6.5), (19, 16), (17.5, 25.5), (14.5, 25.5), (13, 16)], 'black', 1, outline=False)
    c.ring(16, 16, 12.0, 12.0, 2.2, 'toad', a0=165, a1=300)
    c.spec(10, 10, 2).spec(10, 11)


@art('peat_lump')
def _peat(c):
    c.blob([(4.5, 13), (10, 6), (19, 4.5), (27.5, 11), (28.5, 21), (21, 28.5), (9, 27.5), (3.5, 21)], 'peat', bevel=6, depth=0.8)
    for x, y in [(9, 11), (17, 8), (22, 15), (12, 19), (19, 23)]:
        c.px(x, y, 'moss', 4).px(x + 1, y, 'moss', 3).px(x, y + 1, 'moss', 2)


def ore(c, rock, vein):
    c.gem(16, 16, [(4, 14), (9, 6), (18, 3.5), (26, 8), (29, 18), (23, 27), (11, 28.5), (4.5, 22)], [(11, 11), (19, 9), (23, 16), (18, 22), (11, 20)], rock)
    for bx, by, rot, ln in ((10, 13, -100, 6), (20, 12, -60, 6), (16, 21, -90, 7), (23, 21, -40, 5)):
        c.prism(bx, by, rot, ln, 1.8, vein)
    c.spec(10, 9).spec(16, 16)


@art('bog_iron_ore')
def _bog_ore(c):
    ore(c, 'peat', 'rust')


@art('frost_ore')
def _frost_ore(c):
    ore(c, 'stone', 'ice')


# ---- 板・舟 -------------------------------------------------------------
def plank(c, mat, nails):
    c.box(11.5, 30, 9, 19, 5.5, mat, tones=(4, 3, 2))
    c.hole(poly_m([(22, 3), (25.5, 9), (23.5, 11), (27, 14), (25.5, 18), (29, 21.5), (32, 24), (32, 3)]))
    c.line([(6, 19), (22, 11)], None, 3, over=True).line([(9, 21.5), (24, 14)], None, 3, over=True).line([(13, 23), (25, 17)], None, 5, over=True)
    if nails:
        c.px(8, 21, 'iron', 5).px(8, 22, 'iron', 1).px(19, 15, 'iron', 5).px(19, 16, 'iron', 1)


@art('coffin_plank')
def _coffin(c):
    plank(c, 'darkwood', True)


@art('boat_splinter')
def _boat(c):
    plank(c, 'ferry', False)


@art('noct_skiff')
def _skiff(c):
    # 小舟: 両端の尖った舟を斜め上から(舟べり・中の暗がり・腰掛けの板)、横に渡した櫂
    c.blob([(1, 17), (7, 14.5), (25, 11.5), (31, 9.5), (28, 18.5), (21, 24.5), (9, 26.5), (3.5, 23)], 'ferry', bevel=3.0, depth=0.9)
    c.plane([(6, 17.5), (25, 13.5), (26.5, 14), (23, 18.5), (10, 21.5)], 'darkwood', 1, outline=False)
    c.line([(2, 17), (8, 15), (25, 12), (30, 10)], None, 5, over=True)
    c.plane([(12, 16.3), (15, 15.7), (16, 19.8), (13, 20.6)], 'ferry', 4, outline=False)
    c.plane([(19, 14.8), (21.5, 14.3), (22.5, 18.2), (20, 18.8)], 'ferry', 4, outline=False)
    c.tube([(4, 9), (27, 22)], 1.1, 'wood')
    c.blob([(24.5, 19), (29.5, 21), (30.5, 25.5), (26, 25.5), (23.5, 22)], 'wood', bevel=1.4, depth=0.6)


# ---- 鐘・灯り・核(続き) -------------------------------------------------
@art('funeral_bell')
def _funeral_bell(c):
    c.ring(16, 5.5, 2.7, 2.7, 1.3, 'brass')
    c.sphere(16, 27.6, 2.4, 'iron_dark')
    c.blob([(10, 8.5), (22, 8.5), (24.5, 18), (28.5, 25), (3.5, 25)], 'brass', bevel=5.5, depth=1.0)
    c.tube([(4.5, 24.5), (27.5, 24.5)], 1.7, 'brass')
    c.line([(9, 17), (23, 17)], None, 2, over=True)
    c.spec(12, 12).spec(12, 13)


@art('bell_clapper')
def _clapper(c):
    c.ring(6.5, 5, 2.8, 2.8, 1.3, 'iron')
    c.tube([(8.5, 7.5), (19, 19)], 1.9, 'iron')
    c.sphere(22, 22.5, 6.6, 'iron')
    c.spec(19, 19, 2).spec(19, 20)


@art('lantern_glass')
def _lantern(c):
    c.ring(16, 4.2, 2.6, 2.4, 1.2, 'iron_dark')
    c.blob([(7.5, 12), (24.5, 12), (24.5, 26), (7.5, 26)], 'lantern', bevel=3.4, depth=0.8)
    c.tube([(16, 15), (16, 19), (16, 22.5)], None, 'fire', radii=[0.8, 2.4, 3.0], outline=False)
    c.px(16, 21, 'sun', 6).px(15, 21, 'sun', 5).px(16, 20, 'sun', 5)
    c.line([(12, 12), (12, 26)], 'iron_dark', 0).line([(20, 12), (20, 26)], 'iron_dark', 0)
    c.blob([(9, 7.5), (23, 7.5), (26.5, 12.5), (5.5, 12.5)], 'iron_dark', bevel=1.6, depth=0.8)
    c.blob([(5.5, 25.5), (26.5, 25.5), (26.5, 29.5), (5.5, 29.5)], 'iron_dark', bevel=1.4, depth=0.8)
    c.spec(9, 15).spec(9, 16)


@art('gale_core')
def _gale_core(c):
    c.sphere(16, 16, 12.5, 'wind')
    c.tube([(7, 18), (12, 23), (20, 23), (24, 17), (20, 11), (14, 12), (13, 16)], 1.1, 'white', outline=False)
    c.spec(10, 9, 2).spec(10, 10)
    c.glow(1, 9, 'wind', 5).glow(30, 22, 'wind', 5)


@art('sun_core')
def _sun_core(c):
    for k in range(8):
        a = math.radians(k * 45 + 22.5)
        c.plane([(16 + 9 * math.cos(a - 0.22), 16 + 9 * math.sin(a - 0.22)), (16 + 15 * math.cos(a), 16 + 15 * math.sin(a)),
                 (16 + 9 * math.cos(a + 0.22), 16 + 9 * math.sin(a + 0.22))], 'fire', 4, outline=True)
    c.sphere(16, 16, 10, 'sun')
    c.sphere(13.6, 13.4, 4.6, 'lantern', outline=False)
    c.spec(12, 11, 2).spec(12, 12)


@art('wisp_ember')
def _wisp(c):
    c.blob([(16, 1.5), (20, 8), (25.5, 13), (26.5, 21), (21.5, 28.5), (11.5, 29), (6, 23), (6.5, 15), (11, 11), (12, 5.5)], 'fire', bevel=4.5, depth=0.9)
    c.blob([(16, 11), (20.5, 17), (20.5, 23.5), (16.5, 27), (11.5, 24), (11, 18)], 'sun', bevel=3, depth=0.8, outline=False)
    c.px(16, 21, 'sun', 6).px(15, 21, 'sun', 6).px(16, 22, 'sun', 6).px(15, 22, 'sun', 6)
    c.glow(25, 5, 'fire', 5).glow(5, 9, 'fire', 4).glow(27, 9, 'sun', 5)


@art('glass_fin')
def _glass_fin(c):
    c.blob([(3.5, 28.5), (5.5, 10), (14, 3), (27.5, 5.5), (29.5, 12), (18.5, 20.5)], 'sand_glass', bevel=2.4, depth=0.6)
    for tx, ty in ((7, 9), (14, 5), (22, 6), (27, 11)):
        c.line([(5, 27), (tx, ty)], None, 2, over=True)
    c.spec(8, 12).spec(15, 7, 2)


@art('wyvern_scale')
def _wyvern_scale(c):
    c.blob([(7, 4.5), (25, 4.5), (28.5, 14), (16, 30), (3.5, 14)], 'bluesteel', bevel=4.5, depth=1.0)
    c.shade(poly_m([(16, 5), (25, 5), (28, 14), (16, 29)]), -1)
    c.line([(16, 6), (16, 27)], None, 5, over=True)
    c.line([(8, 12), (15, 15)], None, 2, over=True).line([(10, 18), (15, 20.5)], None, 2, over=True)
    c.spec(10, 8, 2)


@art('grudge_harpoon')
def _harpoon(c):
    c.tube([(3, 29), (13, 19)], 1.6, 'darkwood')
    c.blade(11.5, 20.5, 29.5, 2.5, 2.2, 'iron', tip=0.35, w1=2.8)
    c.plane([(18, 8), (13.5, 6), (20.5, 11)], 'iron', 4, outline=True)
    c.plane([(24, 14), (26, 18.5), (21, 11.5)], 'iron', 2, outline=True)
    c.tube([(7, 23), (9.5, 25.5)], 1.9, 'string')
    c.tube([(4, 21), (2.5, 24), (5, 26.5)], 0.9, 'string')
    c.px(22, 9, 'rust', 3).px(17, 15, 'rust', 3).px(18, 14, 'rust', 2)


@art('puppet_string')
def _puppet_string(c):
    for x, y1 in ((5, 28), (16, 30), (27, 27)):
        c.line([(x, 8), (x, y1)], 'string', 4)
        c.px(x, y1, 'string', 5)
    c.tube([(14.5, 2.5), (17.5, 13.5)], 1.7, 'wood')
    c.tube([(3.5, 8.5), (28.5, 6.5)], 1.8, 'wood')
    c.spec(8, 7)


@art('mount_whistle')
def _whistle(c):
    c.tube([(4.5, 24.5), (3, 16), (8, 9.5), (14.5, 11.5)], 0.9, 'cloth_red')
    c.tube([(4.5, 25), (12, 20.5), (20, 13.5), (26.5, 7.5)], None, 'horn', radii=[1.7, 2.7, 3.8, 4.8])
    c.disc(27.2, 6.8, 4.6, 3.0, 'black', 1, rot=-42, outline=True)
    c.tube([(10.5, 18), (13.5, 22.5)], 1.2, 'brass')
    c.spec(15, 14).spec(16, 13)


def book(c, cover, emblem):
    c.plane([(22.5, 3.5), (26, 5.5), (29, 26.5), (25.5, 25)], 'paper', 4, outline=True)
    c.plane([(10, 28), (25.5, 25), (29, 26.5), (13.5, 30)], 'paper', 2)
    for y in (9, 14, 19):
        c.line([(24.5, y), (27, y + 1.5)], None, 2, over=True)
    c.blob([(6.5, 5.5), (22.5, 3), (25.8, 25), (9.8, 28.2)], cover, bevel=1.5, depth=0.7)
    c.plane([(6.5, 5.5), (9.3, 5.1), (12.6, 27.7), (9.8, 28.2)], cover, 2)
    c.plane([(19.5, 3.6), (22.5, 3.1), (22.9, 6)], 'gold', 4).plane([(22.6, 22), (25.6, 25), (22.8, 25.6)], 'gold', 3)
    emblem(c)
    c.spec(12, 7)


@art('guide_book')
def _guide_book(c):
    def emblem(c):
        c.ring(17, 15.5, 4.6, 4.9, 1.3, 'gold')
        c.line([(17, 12), (17, 19)], 'gold', 5).px(17, 11, 'cloth_red', 4).px(17, 12, 'cloth_red', 3)
    book(c, 'cloth_green', emblem)


# ---- 種の袋 -------------------------------------------------------------
SEED_COLOR = {'desert_herbs': 'straw', 'forest_herbs': 'leaf', 'marsh_herbs': 'teal_weed', 'meadow_herbs': 'liq_green', 'snow_herbs': 'petal_ice'}


def seed_bag(c, leaf):
    c.tube([(16, 11), (15, 4.5)], 3.8, 'paper', r1=3.0)
    c.sphere(16, 20, 10.8, 'paper', ry=9.6)
    c.tube([(11.5, 10.5), (20.5, 10)], 1.4, 'leather')
    c.blob([(16, 26.5), (11, 20), (16, 13.5), (21, 20)], leaf, bevel=2.2, depth=0.7)
    c.line([(16, 15), (16, 25)], None, 2, over=True)
    c.spec(9, 15)


for _d, _g in SEED_COLOR.items():
    ART['seed_' + _d] = (lambda c, g=_g: seed_bag(c, g))


@art('spider_silk')
def _silk(c):
    c.tube([(23, 24), (27, 27.5), (30.5, 26)], 0.9, 'web')
    c.sphere(15, 15.5, 11.5, 'web')
    for pts in [[(5, 12), (13, 7), (23, 8)], [(4, 18), (13, 12), (26, 13)], [(6, 23), (15, 18), (26, 19)], [(9, 6), (12, 16), (19, 26)], [(17, 4.5), (20, 14), (24, 22)]]:
        c.tube(pts, 0.6, 'web', outline=False, rough=0, flat=-2.0)
    c.spec(9, 9)
