"""主の証・記念品・笛など 40 個。証と一部は malcolmriley/unused-textures(CC BY 4.0)の絵(MAP)、元絵の無い物は手で打った(HAND)。書き出しは gen_human_items.py。

打つ時の決まり(人の絵を拡大して調べた): 縁を黒っぽく囲まない・面の中に細かい明暗・彩度を抑える・1 個ずつ別の形。
"""
import os

from PIL import Image

import human_item_kit as kit

A = 'artifact_'
MAP = {   # 主の証 = その主にちなむ物
    'token_bandit_fort': ('tool_jagged_dark_steel_ritual_dagger',),   # 盗賊の首領
    'token_beast_bones': (A + 'trilobitefossil', .1, .8, 1.9,),                   # 骨纏いの鬼火
    'token_bergholm_mine': ('annealed_copper_cog',),              # 廃坑(氷河喰らい)
    'token_colossus': (A + 'corroded_copper_ring',),                  # 緑青浴びの大髭鷲
    'token_dead_city': (A + 'coins',),                                # 硬貨の大蛇
    'token_elder_hollow': (A + 'soulmatrix',),                        # 樹冠の織り主
    'token_frozen_falls': (A + 'dripping_orb_2', 'ice'),          # 凍て鯉の登り竜
    'token_gale_cave': (A + 'ammolite', .47, .75, 1),                 # 風穴の番人(渦)
    'token_goblin_fort': (A + 'bonefigurine',),                       # ゴブリンの首領
    'token_ice_fortress': (A + 'runestone_frigid',),                  # 氷背の大猿の王
    'token_overgrown_temple': (A + 'emperyeanjewel', .3, 1, .95),     # 大角の甲虫の女王
    'token_puppet_manor': (A + 'heart_mechanism',),                   # 糸繰りの女王
    'token_root_hollow': (A + 'ghoul_heart',),                        # 蝕まれた森の精霊
    'token_sky_isles': (A + 'bound_crystal',),                        # 灰都の空守り
    'token_wish_shrine': (A + 'star',),                               # 金の獅子
    'arena_mark': ('metal_coin_bronze',),
}
GOLD = 'f6dc84 dcb03c b07e20 7c5414 4e340c'
SILVER = 'e8ecec bcc4c6 8e989c 626c72 40484e'
COPPER = 'e8b088 c07c54 945838 683a26 442418'
RED = 'c8584a a63c34 862c2a 641f22 421418'
LEATHER = 'b8855a 966640 754c2e 553420 382114'
FISH = {   # 魚拓の魚の影(5 地域で別の形)
    'trophy_fish_riefe': ('2c3a30', '5a7a54', '...kk...|.kkkkk.k|kkkkkkkk|.kkkkk.k|...k....'),
    'trophy_fish_elda': ('24361e', '4f7a35', '..k.k...|...k....|.kkkkk.k|kkkkkkkk|.kkkk..k'),
    'trophy_fish_calm': ('4a3020', '9a6038', '..k.k.k.|.kkkkk.k|kkkkkkk.|.kkkkk.k|..k.k.k.'),
    'trophy_fish_glacie': ('22344e', '4a7ca4', '....k...|..k.kk..|.kkkkk.k|kkkkkkk.|..kkk..k'),
    'trophy_fish_nocte': ('2a2038', '5c4a7c', '.kk.....|kkkk....|.kkkk.k.|...kkkkk|.....k.k'),
}
HAND = {
    'trophy_arena_ten': (RED, GOLD, '', """

..aabbbbbbbbc
..ab1122a2233c
..b11213b2323d
..b12122b3233d
..b21213b2324d
..babbabbbccdd
..b12132b3234d
..b21223c2343d
...b213b2344d
...c122c3344d
....b23b344d
....cb2c34d
.....cbc4d
......cdd
.......e"""),
    'trophy_ash_king': ('e6d3a0 c4a65e 957a42 665230 3e3222', 'ffb060 dc5a2c a03420 6a2018 3c1210', '', """


.......2
..2...112...3
..12..123..23
.112..1b2..233
.112.112323334
.1212122132343
.1121212323334
.212b21b32b344
.2121322323434
.3323332433445
..44344434455"""),
    'trophy_card_master': ('f7f3e6 e6dfcc c9bfa8 9c927c 6b6250', RED, 'k26242c', """

.......aaab
......abcbbc
..222222cbcbc
..2k1113bcbcc
..211113cbcbd
..211k13bcbcd
..21kkk3cbcbd
..2kkkk3bcccd
..211k13cbcdd
..211113dcddd
..2111k3
..233334"""),
    'trophy_dungeon_all': (GOLD, GOLD, '', """

...12222234
..2121213343
.2.11212334.3
.2.12122334.4
.3.11213234.4
..312123344
....122334
.....1234
......23
......24
......34
.....1234
....112334
....223345
.....4445"""),
    'backpack': (LEATHER, '7f93b0 5f7494 465a78 32425c 222d42', 'qd8b45c', """
.....cccc
....c....d
..aabbbbbbcc
..abbbbbbccd
..1112222233
.112222222334
.122222222334
.122222233344
.3344q44q4455
.1122q33q2234
.1222q33q2344
22122233323445
23122233323445
33222333334455
.4433444444555"""),
    'mount_whistle': ('e0c79c c0a070 947448 68502f 45331e', RED, 'k2a1c14', """
............12
...........122
..........1223
.........1k23
........1223
.......1k23
......1223
.....12234
....1k234
...12234
..b2344
.b.cb
.b..b
..b.c
..c..b"""),
    'wyvern_whistle': ('c4ccd0 98a6b0 6e7f8e 4a5a6a 2f3b48', GOLD, '', """
............ab
...........abc
..........112cd
..........1223
.........12133
.........21234
........112324
.......1213234
.....ab122334
...12bbc2344
.b1212bcd34
abb212332d4
bcb2323344
.cc333445
..dd445"""),
    'wyvern_speed_charm': ('eef8f6 bfe0de 88b8bc 568a94 34606c', GOLD, 'w5a3c22', """
...ww
..w..w
..w..w
...ww
...abc
....bc
....1w2
...12w23
...112w23
....12w123
....112w234
.....12w23
......12w34
.......2w3
........w4
.........4"""),
    'noct_skiff': ('c9a878 a07c55 75543a 4b3223 2a1b14', 'c9a878 a07c55 75543a 4b3223 2a1b14', 'pc9a878 q75543a g5d8a4c h3c6440', """


............pq
...........pq
12........pq..21
1122.....pq.2112
3111222222211234
.35555555555543
.31222122212234
..4333433343334
..32g22212222h4
...4gg3343334h
....32g2222234
.....444444444"""),
    'lord_moon_eye': ('eef2ea c6d0c6 98a89e 687a74 40504e', 'f8fcff c4dcf6 86aee0 5a80b8 3c5a88', 'k1c2428', """


......ab
.....ab
....ab.......3
.aa.4433....34
abb3333343.343
.b332223333334
.1k22222322323
.1112232222.23
..11111221...3
....1122
......2.2"""),
    'lord_moss_ancient': ('a88a5e 86693f 664d2c 47351f 2e2214', '9cc05a 6f9a3c 4c7430 335224 203618', 'k140e08 yd8b040', """
......a..a
.....ab.ab
......bab
.......4
...aab.4ab
..1ab2ab2bb..3
.1121213223.34
.1yk1212323334
11121322323345
.2212323343434
..33343444..45
...44.44....5"""),
    'lord_glass_spring': ('ecd9a4 d2b472 ac8a4c 7e6234 56421f', 'eefaf8 bfe2e2 86bcc4 5890a0 3a6676', 'k1c2428', """


.....a...a
....ab..ab
...abb.abb..a
..ab2322bbc.ab
.ab232323bcabc
.bk323233bbbc
.ab323323cbbc
..bb23232c.bbd
...bc.cc....cd
....c..d
.......d"""),
    'lord_star_ice': ('7088b8 4c6296 354874 243356 161f38', 'f4fcff bce4f4 7cbce0 4c88b8 305c88', 'k0c101c qfff0b0', """

.......a
....a.ab.a
...ab.bbab..a
...bb4bc4bb...4
..444444444..44
.4443q333433344
.3k3333q3333334
.33322q32323.43
..222232223...4
...2.322.3
....b..b"""),
    'lord_silt_ancient': ('bcaa84 94815f 6e5d44 4a3e2e 2b241c', 'bcaa84 94815f 6e5d44 4a3e2e 2b241c', 't5fd8c4 kfff0b0', """



......4334
....43111234..43
..4321111223.432
.4321t211t22432
43k211112223323
4221111t21223323
.43222211223.432
..44333t3334..43
...43.4334.43
...4...44...4"""),
}
ROD = """

.......qq
......q..q
......q..q
.......qq
....43334....3
..43211123..32
.4321111223322
43k11112223323
.4322222234.33
..443333444..43
.......q
.......q..q
.......q..q
........qq"""


def hexes(s):
    return [kit.h(c) for c in s.split()]


def draw(ramp, second, extra, rows):
    r1, r2 = hexes(ramp), hexes(second)
    ex = {t[0]: kit.h(t[1:]) for t in extra.split()}
    im = Image.new('RGBA', (16, 16))
    for y, row in enumerate(rows[1:].split('\n')):
        for x, c in enumerate(row):
            if c == '.':
                continue
            col = ex[c] if c in ex else r1[int(c) - 1] if c.isdigit() else r2['abcde'.index(c)]
            im.putpixel((x, y), col + (255,))
    return im


def paper(name):
    """魚拓: 無地の巻物の元絵に、魚の影を写す。"""
    ink, light, rows = FISH[name]
    im = Image.open(os.path.join(kit.U, 'book_scroll_rune_blank.png')).convert('RGBA')
    for y, row in enumerate(rows.split('|')):
        for x, c in enumerate(row):
            if c == 'k':
                im.putpixel((x + 4, y + 5), kit.h(light if (x + y) % 3 == 0 else ink) + (255,))
    im.putpixel((11, 12), (168, 52, 44, 255))   # 朱印
    im.putpixel((11, 11), (196, 72, 56, 255))
    return im


def horseshoe():
    """蹄鉄: 銅の輪の下を開いて、鉄の色へ。"""
    g = kit.px(kit.src(A + 'plain_copper_ring'))
    g = {p: c for p, c in g.items() if not (p[1] >= 10 and 6 <= p[0] <= 9)}
    g = kit.tone(g, '3c4248 666e74 929a9e c0c6c8 eceeee')
    return kit.im(g)


def art():
    out = {n: draw(*v) for n, v in HAND.items()}
    # 魚の形の竿飾り(環と釣り針つき。2026-12-24 に竿の絵から描き直し)
    for n, ramp, wire in (('50', 'f4c496 d98d5c b0603c 7a3b28 3f1d16', '8a6a4a'), ('200', 'e9edee b9c1c9 8a93a0 59606e 30333f', '6b7280'),
                          ('500', 'fbe89a e2b84c c08a2c 87571e 4a2c12', '8a5a24')):
        out['trophy_fish_count_' + n] = draw(ramp, ramp, 'q%s k%s' % (wire, ramp.split()[-1]), ROD)
    for n in FISH:
        out[n] = paper(n)
    out['trophy_mount_max'] = horseshoe()
    return out
