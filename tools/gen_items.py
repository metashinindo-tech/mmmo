"""アイテムの絵(16×16)と模型の json を作る。python3 tools/gen_items.py
出力: assets/mmmo/textures/item/<名前>.png、assets/mmmo/models/item/<名前>.json、tools/preview/items.png(8倍の一覧)
手に持つ絵の注意(KNOWHOW §10.3): 各ドットに厚みが付くので、輪郭の外に飾りのドットを置かない。
"""
import json
import os
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import pixel_icon
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-08)

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
PREVIEW = os.path.join(ROOT, 'tools/preview')

# 名前 → (絵, パレット, 模型の親)
ITEMS = {}

# 剣: 鋼の刃、金の鍔、革巻きの柄。左下が柄、右上が切っ先(item/handheld の向き)
ITEMS['sword'] = ([
    "..............ow",
    ".............owl",
    "............owlo",
    "...........owlso",
    "..........owlso.",
    ".........owlso..",
    "........owlso...",
    "..go...owlso....",
    "..gyo.owlso.....",
    "...gyowlso......",
    "....gygso.......",
    "....ogygo.......",
    "...obo.gyo......",
    "..obo...go......",
    ".obo............",
    ".go.............",
], {'o': (38, 34, 48), 'w': (236, 242, 250), 'l': (168, 184, 204), 's': (104, 118, 142),
    'g': (150, 104, 34), 'y': (238, 196, 74), 'b': (112, 70, 44)}, 'item/handheld')

# 弓(P2b): 木の弓と弦。左下と右上が弓の両端、弦は左上の側
ITEMS['bow'] = ([
    "................",
    ".........ooooo..",
    ".......oobbbbwo.",
    "......obbddoowo.",
    ".....obdoo..owo.",
    "....obdo....owo.",
    "...obdo....owo..",
    "...obo....owo...",
    "..obdo...owo....",
    "..obo...owo.....",
    "..obo..owo......",
    "..obdoowo.......",
    "..obbwwo........",
    "..owwoo.........",
    "...oo...........",
    "................",
], {'o': (38, 34, 48), 'b': (150, 100, 62), 'd': (98, 62, 40), 'w': (236, 242, 250)}, 'item/handheld')

# 盾(P2b。騎士が利き手でない手に持つ): 鋼の縁と青い面、金の鋲
ITEMS['shield'] = ([
    "................",
    "..oooooooooooo..",
    ".ollllllllllllo.",
    ".olBBBBBBBBBBlo.",
    ".olBBBByyBBBBlo.",
    ".olBBByyyyBBBlo.",
    ".olBBBByyBBBBlo.",
    ".olBBBByyBBBBlo.",
    ".olBBBByyBBBBlo.",
    "..olBBBBBBBBlo..",
    "..olBBBBBBBBlo..",
    "...olBBBBBBlo...",
    "....olBBBBlo....",
    ".....ollllo.....",
    "......oooo......",
    "................",
], {'o': (38, 34, 48), 'l': (168, 184, 204), 'B': (60, 90, 170), 'y': (238, 196, 74)}, 'item/generated')

# 短剣(P2b): 短い刃と革の柄。左下が柄頭、右上が切っ先
ITEMS['dagger'] = ([
    "................",
    "................",
    "............oo..",
    "...........owwo.",
    "..........owwlo.",
    ".........owwlo..",
    "........owwlo...",
    ".......owwlo....",
    "....oooollo.....",
    "....ogygoo......",
    ".....ogyo.......",
    "....obogo.......",
    "...obo.oo.......",
    "..obo...........",
    "..oo............",
    "................",
], {'o': (38, 34, 48), 'w': (236, 242, 250), 'l': (168, 184, 204), 'g': (150, 104, 34), 'y': (238, 196, 74), 'b': (112, 70, 44)}, 'item/handheld')

# 槍(P2b): 木の柄と鋼の穂先。左下が石突き、右上が穂先(Epic Fight の槍と同じ向き)
ITEMS['spear'] = ([
    ".............oo.",
    "............owwo",
    "...........owwlo",
    "..........owwlo.",
    ".........ogllo..",
    "........obgo....",
    ".......obdo.....",
    "......obdo......",
    ".....obdo.......",
    "....obdo........",
    "...obdo.........",
    "..obdo..........",
    ".obdo...........",
    "obdo............",
    "odo.............",
    ".o..............",
], {'o': (38, 34, 48), 'w': (236, 242, 250), 'l': (168, 184, 204), 'g': (150, 104, 34), 'b': (150, 100, 62), 'd': (98, 62, 40)}, 'item/generated')

# 杖: 木の柄、先に青い魔石と金の留め具。左下が石突き、右上が先
ITEMS['staff'] = ([
    "...........ogo..",
    "..........ogcco.",
    ".........ogchcyo",
    ".........gccccgo",
    ".........oycccyo",
    "........obogyo..",
    ".......obdo.o...",
    "......obdo......",
    ".....obdo.......",
    "....obdo........",
    "...obdo.........",
    "..obdo..........",
    ".obdo...........",
    "obdo............",
    "odo.............",
    ".o..............",
], {'o': (38, 34, 48), 'b': (150, 100, 62), 'd': (98, 62, 40), 'g': (150, 104, 34), 'y': (238, 196, 74),
    'c': (86, 150, 240), 'h': (210, 236, 255)}, 'item/handheld')

# 防具と装飾品(P2a。全クラス共通の基礎アイテム): 鋼と革と金。装飾品は金に青い石
GEAR_PAL = {'o': (38, 34, 48), 'w': (236, 242, 250), 'l': (168, 184, 204), 's': (104, 118, 142), 'b': (150, 100, 62), 'd': (98, 62, 40),
            'g': (150, 104, 34), 'y': (238, 196, 74), 'c': (86, 150, 240), 'h': (210, 236, 255)}
ITEMS['helm'] = ([
    "................",
    ".....oooooo.....",
    "...oowwwwlloo...",
    "..owwwwwlllsso..",
    "..owwwwllllsso..",
    ".owwwlllllssso..",
    ".owwllllllsssso.",
    ".oyyyyyyyyyyyyo.",
    ".owlloooooolsso.",
    ".owlo......olso.",
    ".owlo......osso.",
    ".ollo......osso.",
    "..oo........oo..",
    "................",
    "................",
    "................",
], GEAR_PAL, 'item/generated')
ITEMS['armor'] = ([
    "................",
    ".ooo..oooo..ooo.",
    "owwloollllooslso",
    "owwllwllllslssso",
    "owlllllllllsssso",
    ".oollllyylllsoo.",
    "..owlllyyllsso..",
    "..owllllllssso..",
    "..owllllllssso..",
    "..owlllllsssso..",
    "..oyyyyyyyyyyo..",
    "..owlllllsssso..",
    "..owllllssssso..",
    "...oooooooooo...",
    "................",
    "................",
], GEAR_PAL, 'item/generated')
ITEMS['greaves'] = ([
    "................",
    "..oooooooooooo..",
    "..oyyyyyyyyyyo..",
    "..owlllllsssso..",
    "..owllllllssso..",
    "..owlllooslsso..",
    "..owllo..olsso..",
    "..owllo..olsso..",
    "..owllo..olsso..",
    "..owllo..olsso..",
    "..owlso..olsso..",
    "..owlso..olsso..",
    "..olsso..ossso..",
    "..ooooo..ooooo..",
    "................",
    "................",
], GEAR_PAL, 'item/generated')
ITEMS['boots'] = ([
    "................",
    "................",
    "..oooo....oooo..",
    "..obbo....obbo..",
    "..obdo....obdo..",
    "..oyyo....oyyo..",
    "..obdo....obdo..",
    "..obdo....obdo..",
    "..obdoo...obdoo.",
    "..obbbdo..obbbdo",
    "..obbddo..obbddo",
    "..odddso..odddso",
    "..oooooo..oooooo",
    "................",
    "................",
    "................",
], GEAR_PAL, 'item/generated')
ITEMS['ring'] = ([
    "................",
    "................",
    "......oooo......",
    ".....ochhco.....",
    ".....occcco.....",
    "....ooyyyyoo....",
    "...oyyoooogyo...",
    "..oyyo....ogyo..",
    "..oyo......ogo..",
    "..oyo......ogo..",
    "..oyyo....ogyo..",
    "...oygoooogyo...",
    "....oogggyoo....",
    "......oooo......",
    "................",
    "................",
], GEAR_PAL, 'item/generated')
ITEMS['necklace'] = ([
    "................",
    "...oo......oo...",
    "..oyo......oyo..",
    "..ogo......ogo..",
    "..oyo......oyo..",
    "..ogo......ogo..",
    "...oyo....oyo...",
    "...ogo....ogo...",
    "....oyo..oyo....",
    ".....oyooyo.....",
    "......oyyo......",
    ".....ochhco.....",
    ".....occcco.....",
    "......occo......",
    ".......oo.......",
    "................",
], GEAR_PAL, 'item/generated')
ITEMS['bracelet'] = ([
    "................",
    "................",
    "................",
    "....oooooooo....",
    "..ooyyyyyyyyoo..",
    ".oyyggggggggyyo.",
    ".oygoooooooogyo.",
    ".oyo.och.co.oyo.",
    ".oyyoocccoooyyo.",
    ".ogyyyyyyyyyygo.",
    "..ooggggggggoo..",
    "....oooooooo....",
    "................",
    "................",
    "................",
    "................",
], GEAR_PAL, 'item/generated')

# ダンジョンの鍵と主の証(依頼者の指示 2026-11-15。tools/gen_dungeon_trade.py)。形は共通、宝石の色がダンジョンごと
DUNGEON_GEMS = {'gale_cave': (170, 240, 230), 'root_hollow': (130, 210, 110), 'overgrown_temple': (110, 200, 150), 'wish_shrine': (240, 200, 90),
                'bandit_fort': (220, 110, 70), 'goblin_fort': (200, 80, 60), 'dead_city': (180, 160, 230), 'puppet_manor': (220, 120, 170),
                'ice_fortress': (150, 210, 250), 'bergholm_mine': (240, 160, 70)}
for _d, _c in DUNGEON_GEMS.items():
    _C = tuple(min(255, v + 50) for v in _c)
    ITEMS['key_' + _d] = ([
        "................", "....oooo........", "...oyyyyo.......", "..oyoggoyo......", "..oyggGgyo......", "..oyoggoyo......",
        "...oyyyyo.......", "....oyyo........", ".....oyyo.......", "......oyyo......", ".......oyyooo...", "........oyyyyo..",
        ".........oyoyo..", "..........o.o...", "................", "................"], {'o': (38, 34, 48), 'y': (200, 170, 90), 'g': _c, 'G': _C}, 'item/generated')
    ITEMS['token_' + _d] = ([
        "................", ".....oooooo.....", "....oyyyyyyo....", "...oyyggggyyo...", "..oyyggGGggyyo..", "..oyggGWWGggyo..",
        "..oyggGWWGggyo..", "..oyyggGGggyyo..", "...oyyggggyyo...", "....oyyyyyyo....", ".....oooooo.....", "......orro......",
        ".....orrrro.....", ".....or..ro.....", "................", "................"], {'o': (38, 34, 48), 'y': (210, 180, 90), 'g': _c, 'G': _C, 'W': (255, 255, 240), 'r': (170, 50, 60)}, 'item/generated')

# 状態効果の絵(18×18 相当だが 16×16 で描く): 名前 → (絵, パレット)
EFFECTS = {}
# 衰弱: 割れた心臓
# 恵み: 光る若葉と小さな光の粒(地域の恵みの間。依頼者の指示 2026-11-15)
EFFECTS['blessing'] = ([
    "................", ".......y........", "......yYy.......", ".......y....y...", "..........yYy...", "...gg.......y...",
    "..gGGg..........", "..gGGGg...gg....", "...gGGGg.gGGg...", "....gGGGgGGGg...", ".....gGGGGGg....", "......ggGGg.....",
    "........bb......", "........bb......", ".......bb.......", "................"], {'g': (60, 130, 60), 'G': (130, 210, 100), 'b': (110, 80, 50), 'y': (240, 210, 90), 'Y': (255, 250, 210)})
# 寝不足: 三日月と「z」(宿屋で休まずにいると。依頼者の指示 2026-11-15)
EFFECTS['sleepy'] = ([
    "................", "..........zzzz..", "...........zz...", "..mmm.....zzzz..", ".mMMm...........", "mMMm.....zzz....",
    "mMm.......z.....", "mMm......zzz....", "mMm.............", "mMMm.......mm...", ".mMMm....mMMm...", "..mMMMmmMMMm....",
    "...mmMMMMMm.....", ".....mmmmm......", "................", "................"], {'m': (70, 80, 140), 'M': (190, 200, 240), 'z': (230, 230, 250)})
EFFECTS['death_fatigue'] = ([
    "................",
    "..ooo....ooo....",
    ".oppdo..oppdo...",
    "oppppdoopppppo..",
    "oppppp.oppppdo..",
    "opppp.oopppppo..",
    "oppppp.opppddo..",
    ".oppp.ooppddo...",
    ".opppp.opdddo...",
    "..oppdoopddo....",
    "...opd.oddo.....",
    "....od.ddo......",
    ".....ooddo......",
    "......odo.......",
    ".......o........",
    "................",
], {'o': (38, 34, 48), 'p': (150, 120, 170), 'd': (98, 78, 118)})

O = (38, 34, 48)


def icon(rows, **pal):
    pal['o'] = O
    return rows, pal


# 狼の牙: 白い牙と根元の血
ITEMS['wolf_fang'] = ([
    "................", "..........oo....", ".........owo....", "........owwo....", ".......owwlo....", "......owwlo.....",
    ".....owwlo......", "....owwlo.......", "...owwlo........", "...owlo.........", "..owlo..........", "..oldo..........",
    "..orro..........", "...oo...........", "................", "................"], {'o': (38, 34, 48), 'w': (245, 240, 225), 'l': (200, 190, 170), 'd': (150, 130, 110), 'r': (150, 40, 40)}, 'item/generated')
# 案内本: 緑の表紙と金の留め金
ITEMS['guide_book'] = ([
    "................", "..oooooooooooo..", "..oggggggggggpo.", "..ogGGGGGGGGgpo.", "..ogGyyyyyyGgpo.", "..ogGyGGGGyGgpo.",
    "..ogGyGGGGyGgpo.", "..ogGyyyyyyGgpo.", "..ogGGGGGGGGgpo.", "..ogGGGyyGGGgpo.", "..ogGGGyyGGGgpo.", "..ogGGGGGGGGgpo.",
    "..oggggggggggpo.", "..oppppppppppppo", "...oooooooooooo.", "................"], {'o': (38, 34, 48), 'g': (40, 90, 50), 'G': (60, 130, 70), 'y': (235, 195, 80), 'p': (235, 225, 200)}, 'item/generated')
# スキルブック: 青い表紙と金の星
ITEMS['skill_book'] = ([
    "................", "..oooooooooooo..", "..obbbbbbbbbbpo.", "..obBBBBBBBBbpo.", "..obBBByyBBBbpo.", "..obBByyyyBBbpo.",
    "..obByyyyyyBbpo.", "..obBByyyyBBbpo.", "..obBByBByBBbpo.", "..obBBBBBBBBbpo.", "..obBBBBBBBBbpo.", "..obBBBBBBBBbpo.",
    "..obbbbbbbbbbpo.", "..oppppppppppppo", "...oooooooooooo.", "................"], {'o': (38, 34, 48), 'b': (40, 60, 120), 'B': (60, 90, 170), 'y': (235, 195, 80), 'p': (235, 225, 200)}, 'item/generated')
# カード: 白い札にスートの印(スートで絵を切り替える。models/item/card.json の overrides と client/CardModels)
def _card(symbol, colors):
    rows = ["................", "...oooooooooo...", "...owwwwwwwwo...", "...owwwwwwwwo..."]
    rows += ["...ow" + line + "wo..." for line in symbol]
    rows += ["...owwwwwwwwo...", "...owwwwwwwwo...", "...oooooooooo...", "................"]
    palette = {'o': (38, 34, 48), 'w': (240, 236, 222)}
    palette.update(colors)
    return (rows, palette, 'item/generated')
_BLACK, _RED = {'k': (40, 40, 56)}, {'r': (200, 50, 60)}
ITEMS['card'] = _card(["wwkkww", "wwkkww", "wkkkkw", "kkkkkk", "kkkkkk", "kwkkwk", "wwkkww", "wkkkkw"], _BLACK)
ITEMS['card_club'] = _card(["wwkkww", "wkkkkw", "wwkkww", "kkwwkk", "kkkkkk", "kkwwkk", "wwkkww", "wkkkkw"], _BLACK)
ITEMS['card_heart'] = _card(["wrwwrw", "rrrrrr", "rrrrrr", "rrrrrr", "wrrrrw", "wrrrrw", "wwrrww", "wwwwww"], _RED)
ITEMS['card_diamond'] = _card(["wwrrww", "wrrrrw", "wrrrrw", "rrrrrr", "rrrrrr", "wrrrrw", "wrrrrw", "wwrrww"], _RED)
ITEMS['card_joker'] = _card(["wwyyww", "wwyyww", "yyyyyy", "wyyyyw", "wyyyyw", "yywwyy", "ywwwwy", "wwwwww"], {'y': (150, 80, 200)})
# スートで模型を切り替える(mmmo:suit = スートの番号 ÷ 10)
OVERRIDES = {'card': [({'mmmo:suit': 0.1}, 'mmmo:item/card_club'), ({'mmmo:suit': 0.2}, 'mmmo:item/card_heart'), ({'mmmo:suit': 0.3}, 'mmmo:item/card_diamond'), ({'mmmo:suit': 0.4}, 'mmmo:item/card_joker')]}
# カード(数字つき。依頼者の指示 2026-11-15: スートだけでなく数字も): 左上に数字(3×5 の字)、下にスートの印。カードの絵は card_<スート>_<数字>
_RANK_GLYPH = {
    14: [".#.", "#.#", "###", "#.#", "#.#"], 2: ["##.", "..#", ".#.", "#..", "###"], 3: ["##.", "..#", ".#.", "..#", "##."],
    4: ["#.#", "#.#", "###", "..#", "..#"], 5: ["###", "#..", "##.", "..#", "##."], 6: [".##", "#..", "###", "#.#", "###"],
    7: ["###", "..#", ".#.", ".#.", ".#."], 8: ["###", "#.#", "###", "#.#", "###"], 9: ["###", "#.#", "###", "..#", "##."],
    10: ["#.###", "#.#.#", "#.#.#", "#.#.#", "#.###"], 11: ["..#", "..#", "..#", "#.#", ".#."], 12: [".#.", "#.#", "#.#", "##.", ".##"],
    13: ["#.#", "##.", "#..", "##.", "#.#"]}
_PIP = {'spade': ["..#..", ".###.", "#####", "#####", "..#.."], 'club': [".###.", ".###.", "#####", "##.##", "..#.."],
        'heart': [".#.#.", "#####", "#####", ".###.", "..#.."], 'diamond': ["..#..", ".###.", "#####", ".###.", "..#.."]}


def _ranked(suit, rank):
    ink = 'r' if suit in ('heart', 'diamond') else 'k'
    grid = [list(r) for r in ["................", "...oooooooooo...", "...owwwwwwwwo..."] + ["...owwwwwwwwo..."] * 11 + ["...oooooooooo...", "................"]]
    for y, line in enumerate(_RANK_GLYPH[rank]):
        for x, ch in enumerate(line):
            if ch == '#':
                grid[3 + y][5 + x] = ink
    for y, line in enumerate(_PIP[suit]):
        for x, ch in enumerate(line):
            if ch == '#':
                grid[9 + y][7 + x] = ink
    pal = {'o': (38, 34, 48), 'w': (240, 236, 222)}
    pal.update(_RED if ink == 'r' else _BLACK)
    return ([''.join(r) for r in grid], pal, 'item/generated')


_SUITS = ['spade', 'club', 'heart', 'diamond']
for _si, _suit in enumerate(_SUITS):
    for _rank in range(2, 15):
        ITEMS['card_%s_%d' % (_suit, _rank)] = _ranked(_suit, _rank)
# スートと数字で模型を切り替える(mmmo:suit = スートの番号 ÷ 10、mmmo:rank = 数字 ÷ 100。ジョーカーは数字なし)。並びはスートの順、数字の順
OVERRIDES['card'] = [({'mmmo:suit': _si / 10, 'mmmo:rank': _rank / 100}, 'mmmo:item/card_%s_%d' % (_suit, _rank))
                     for _si, _suit in enumerate(_SUITS) for _rank in range(2, 15)] + [({'mmmo:suit': 0.4}, 'mmmo:item/card_joker')]
# ボスカードはボスの絵(依頼者の指示 2026-11-21。mmmo:boss = (BossCards.ART の番号 + 1) ÷ 100。絵と模型は tools/gen_boss_cards.py)
from gen_boss_cards import bosses as _boss_cards  # noqa: E402
OVERRIDES['card'] += [({'mmmo:suit': 0.4, 'mmmo:boss': (_i + 1) / 100}, 'mmmo:item/card_boss_%s' % _b) for _i, _b in enumerate(_boss_cards())]
# カードパック: 青い札の裏に金の菱
ITEMS['card_pack'] = ([
    "................", "...oooooooooo...", "...obbbbbbbbo...", "...obBbbbbBbo...", "...obbbyybbbo...", "...obbyyyybbo...",
    "...oyyyyyyyyo...", "...oyyyyyyyyo...", "...obbyyyybbo...", "...obbbyybbbo...", "...obBbbbbBbo...", "...obbbbbbbbo...",
    "...obbbbbbbbo...", "...obbbbbbbbo...", "...oooooooooo...", "................"], {'o': (38, 34, 48), 'b': (40, 60, 120), 'B': (90, 120, 200), 'y': (235, 195, 80)}, 'item/generated')
# 傭兵の札(攻城戦のユニット。2026-12-09): 羊皮紙の札に墨の行と赤い封蝋
ITEMS['unit_seal'] = ([
    "................", "....oooooooo....", "...opppppppPo...", "...oppkkkkppo...", "...opppppppPo...", "...oppkkkkkpo...",
    "...opppppppPo...", "...oppkkkpppo...", "...opppppppPo...", "...opprrrpppo...", "...oprRRRrppo...", "...oprRyRrppo...",
    "...oprRRRrppo...", "...opprrrpPpo...", "....oooooooo....", "................"],
    {'o': (60, 44, 28), 'p': (226, 206, 160), 'P': (198, 176, 128), 'k': (92, 72, 48), 'r': (150, 30, 30), 'R': (200, 50, 44), 'y': (240, 200, 90)}, 'item/generated')
# 強化石: 橙に光る割れ目の入った石
ITEMS['enhance_stone'] = ([
    "................", "......oooo......", "....oosssso.....", "...osssSSsso....", "..ossSSyssSso...", "..osSsyYysSso...",
    "..osssyYyssso...", "..osSsyYYysSso..", "..ossyYYyssSso..", "..osssyYysssso..", "...ossyysSsso...", "...osssyssso....",
    "....oossssoo....", "......oooo......", "................", "................"], {'o': (38, 34, 48), 's': (96, 100, 112), 'S': (128, 134, 146), 'y': (240, 150, 50), 'Y': (255, 225, 130)}, 'item/generated')
# 転移の巻物: 青い紐で縛った羊皮紙の巻物と、光る転移の印(Wynncraft の巻物屋。依頼者の指示 2026-11-13)
ITEMS['travel_scroll'] = ([
    "................", "................", "...oooooooooo...", "..owppppppppwo..", "..opPPPPPPPPpo..", "..opPcccPPPPpo..",
    "..opPcCcPPPPpo..", "..obbbbbbbbbbo..", "..obBBBBBBBBbo..", "..opPcccPPPPpo..", "..opPPPPPPPPpo..", "..owppppppppwo..",
    "...oooooooooo...", "................", "................", "................"], {'o': (60, 44, 34), 'w': (200, 176, 130), 'p': (222, 202, 160), 'P': (240, 226, 190), 'b': (40, 70, 150), 'B': (90, 130, 210), 'c': (80, 200, 230), 'C': (220, 255, 255)}, 'item/generated')
# 転職の巻物: 紫の紐で縛った羊皮紙の巻物と、金の紋(二つの矢印が回る = 職が入れ替わる。依頼者の決定 2026-11-24)
ITEMS['class_scroll'] = ([
    "................", "................", "...oooooooooo...", "..owppppppppwo..", "..opPPyyyPPPpo..", "..opPyPPPyPPpo..",
    "..opPPPPPyPPpo..", "..ommmmmmmmmmo..", "..omMMMMMMMMmo..", "..opPPyPPPPPpo..", "..opPPyPPPyPpo..", "..owpppyyyppwo..",
    "...oooooooooo...", "................", "................", "................"], {'o': (60, 44, 34), 'w': (200, 176, 130), 'p': (222, 202, 160), 'P': (240, 226, 190), 'm': (110, 50, 150), 'M': (170, 100, 220), 'y': (210, 160, 50)}, 'item/generated')
# 馬の笛: 角を削った白い笛と、蹄鉄の飾りを下げた革紐(リーフェの貸し馬屋。依頼者の決定 2026-11-15)
ITEMS['mount_whistle'] = ([
    "................", "................", "..........oo....", ".........owwo...", "........owWwo...", ".......owWwwo...",
    "......owWwwo....", ".....owWwhwo....", "....owwwwwo.....", "...obwwwwo......", "...obbwwo.......", "..ol.oo.........",
    "..ol............", ".olll...........", ".oiio...........", "..oo............"], {'o': (48, 36, 30), 'w': (226, 214, 186), 'W': (250, 246, 228), 'h': (60, 48, 40), 'b': (176, 150, 112), 'l': (130, 84, 48), 'i': (150, 156, 168)}, 'item/generated')
# 飛竜の角笛: 騎乗用のワイバーン(tools/dragon/gen_mount_wyvern.py)の鱗の色の角笛と、鰭の色の飾り紐(2026-11-21)
ITEMS['wyvern_whistle'] = ([
    "................", "............oo..", "...........oWo..", "..........owwo..", ".........owwo...", "........ogwo....",
    ".......oggo.....", "......oGgo......", ".....oGggo......", "....oGgggo......", "...oGgggo.......", "..oggggo........",
    "..osso..........", "..offo..........", ".offfo..........", "..ooo..........."], {'o': (30, 28, 30), 'W': (250, 246, 236), 'w': (214, 206, 190), 'g': (54, 64, 58), 'G': (84, 98, 90), 's': (140, 82, 70), 'f': (176, 110, 94)}, 'item/generated')
# 竜の滋養餌: 骨付きの大きな肉の塊に、高山の香草を縛り付けた物(隠れ里の竜乗りエイナルの店。ワイバーンのスタミナ。2026-11-22)
ITEMS['wyvern_stamina_feed'] = ([
    "................", "................", "......oooo......", "....oorRRroo....", "...orrRRRRrro...", "..orrrRRrrrrfo..",
    "..orggrrrrrrfo..", "..ogGgrrrrrffo..", "..orggrrrfffo...", "...orrrrffoo....", "....offffoww....", ".....oooo.owWo..",
    "..........owWo..", "...........oo...", "................", "................"], {'o': (40, 26, 26), 'r': (170, 60, 56), 'R': (214, 104, 92), 'f': (230, 214, 190), 'g': (70, 120, 64), 'G': (130, 186, 100), 'w': (222, 214, 196), 'W': (250, 248, 236)}, 'item/generated')
# 風切りの羽飾り: 革紐に下げた白と灰の大きな羽と、空色の珠(ワイバーンの速さ。2026-11-22)
ITEMS['wyvern_speed_charm'] = ([
    "................", "....ll..........", "....ol..........", ".....l..........", ".....obo........", ".....oBo........",
    "......owwo......", "......owWwo.....", ".......owWwo....", ".......owgWwo...", "........owgWwo..", "........owwgWo..",
    ".........owwgo..", "..........owwo..", "...........oo...", "................"], {'o': (36, 34, 40), 'l': (130, 84, 48), 'b': (70, 150, 220), 'B': (150, 210, 250), 'w': (214, 218, 226), 'W': (250, 252, 255), 'g': (130, 136, 150)}, 'item/generated')
# 風穴の番人の核: 水色に光る結晶と石の枠
ITEMS['gale_core'] = ([
    "................", "......oooo......", ".....osccso.....", "....osccWcso....", "...osccWWccso...", "..osccWWccccso..",
    "..osccWccccdso..", "..osccccccddso..", "..oscccccdddso..", "..osscccddddso..", "...osscddddso...", "....ossddsso....",
    ".....ossssso....", "......oooo......", "................", "................"], {'o': (38, 34, 48), 's': (110, 120, 130), 'c': (140, 235, 245), 'W': (240, 255, 255), 'd': (70, 160, 190)}, 'item/generated')

# 精霊の種: 淡く光る芽の出た種(蝕まれた森の精霊が残す)
ITEMS['spirit_seed'] = ([
    "................", "........gG......", ".......gGg......", "......gGg.gg....", "......gg.gGg....", ".......gggg.....",
    "......oogoo.....", ".....obbBbbo....", "....obbBWBbbo...", "....obBWWBbbo...", "....obbBBbbdo...", "....obbbbbddo...",
    ".....obbbddo....", "......oodoo.....", "........o.......", "................"], {'o': (38, 34, 48), 'b': (150, 190, 110), 'B': (200, 236, 140), 'W': (246, 255, 220), 'd': (96, 130, 78), 'g': (96, 170, 80), 'G': (170, 230, 120)}, 'item/generated')


# 闘技場の印: 交差した二振りの曲刀を打ち出した赤銅の札
ITEMS['arena_mark'] = ([
    "................", "....oooooooo....", "...occcccccco...", "..occsccccscco..", "..ocscsccscsco..", "..occscssccsco..",
    "..occcsWWscco...", "..occcsWWscco...", "..occscssccsco..", "..ocscsccscsco..", "..occsccccscco..", "...occcccccco...",
    "....oooooooo....", "................", "................", "................"], {'o': (38, 34, 48), 'c': (176, 96, 60), 's': (226, 214, 190), 'W': (255, 236, 150)}, 'item/generated')


# エルダ大森林の素材(P4。敵が落とし、依頼で渡す)
# 苔むした毛皮: 灰緑の毛皮に苔の房
ITEMS['moss_pelt'] = ([
    "................", "................", "...oooooooooo...", "..offfFfffFffo..", "..ofmmffFfmmfo..", "..ofmMmffmMmfo..",
    "..offmfffffmfo..", "...offfFfffffo..", "...offfffFffo...", "..offFffffffo...", "..offfffmmFffo..", "..offFfmMmfffo..",
    "...offffmfffo...", "....ooooooooo...", "................", "................"], {'o': (38, 34, 48), 'f': (98, 106, 84), 'F': (128, 136, 110), 'm': (84, 126, 48), 'M': (130, 170, 70)}, 'item/generated')
# 鹿の角: 白茶の枝角
ITEMS['deer_antler'] = ([
    "................", ".o.....o........", ".wo...owo.......", "..wo.owo........", "...wwwo...o.....", "....wo...owo....",
    "....wo..owo.....", "....wwwwwo......", ".....wo.........", ".....wo..o......", ".....wwwwwo.....", "......wo........",
    "......wo........", "......dd........", "................", "................"], {'o': (38, 34, 48), 'w': (222, 206, 166), 'd': (140, 110, 80)}, 'item/generated')
# 棘蜘蛛の糸: 白い糸の束と緑の棘
ITEMS['spider_silk'] = ([
    "................", "................", "......oooo......", "....oowwwwoo....", "...owwlwwlwwo...", "..owlwwwwwwlwo..",
    "..owwwlggwwwwo..", "..owwlwggwlwwo..", "..owwwwwwlwwwo..", "..owlwwwwwwlwo..", "...owwlwwlwwo...", "....oowwwwoo....",
    "......oooo......", "................", "................", "................"], {'o': (38, 34, 48), 'w': (240, 238, 228), 'l': (196, 194, 184), 'g': (120, 140, 60)}, 'item/generated')
# 胞子の袋: 赤い傘の欠片と光る胞子
ITEMS['spore_sac'] = ([
    "................", "................", ".....oooooo.....", "....orrrrrro....", "...orrwrrrwro...", "...orrrrrrrro...",
    "...oyyyyyyyyo...", "....oyYyyYyo....", "....oyyyyyyo....", ".....oyYYyo.....", ".....oyyyyo.....", "......oyyo......",
    ".......oo.......", "................", "................", "................"], {'o': (38, 34, 48), 'r': (166, 66, 50), 'w': (238, 230, 210), 'y': (206, 244, 120), 'Y': (240, 255, 200)}, 'item/generated')
# 迷い火の残り火: 青白い炎のかけら
ITEMS['wisp_ember'] = ([
    "................", ".......o........", "......obo.......", "......obo.......", ".....obcbo......", ".....obcbo......",
    "....obccWbo.....", "....obcWWcbo....", "...obccWWcbo....", "...obcWWWccbo...", "...obccWWccbo...", "....obccccbo....",
    ".....obbbbo.....", "......oooo......", "................", "................"], {'o': (38, 34, 48), 'b': (70, 150, 232), 'c': (126, 216, 255), 'W': (236, 252, 255)}, 'item/generated')
# 棺の板片: 割れた棺の蓋の板。黒ずんだ木に錆びた釘
ITEMS['coffin_plank'] = ([
    "................", "................", "..oooooooooo....", ".ohhhhhhhhhho...", ".ohdddddddddho..", "..ohdnddddddhoo.",
    "..ohdddddddddho.", "...ohdddddnddho.", "...ohdddddddddho", "....ohhhhhhhhho.", "....ooooooooooo.", "................",
    "................", "................", "................", "................"], {'o': (38, 34, 48), 'h': (122, 98, 66), 'd': (86, 66, 46), 'n': (176, 120, 70)}, 'item/generated')
# 灯りの硝子: 鷺の灯りの欠片。淡い金色の硝子
ITEMS['lantern_glass'] = ([
    "................", "................", ".......oo.......", "......oYYo......", ".....oYyyYo.....", "....oYyWWyYo....",
    "....oyWWWWyo....", "....oyWWWyYo....", ".....oyyyYo.....", "......oyyo......", ".......oo.......", "................",
    "................", "................", "................", "................"], {'o': (38, 34, 48), 'y': (240, 210, 120), 'Y': (200, 170, 80), 'W': (255, 246, 210)}, 'item/generated')
# 渡し賃の硬貨: 死者の口に含ませた硬貨。くすんだ金に王の横顔
ITEMS['ferry_coin'] = ([
    "................", "................", "......oooo......", "....ooyyyyoo....", "...oyyYYYYyyo...", "..oyyYddddYyyo..",
    "..oyYdyyyydYyo..", "..oyYdyddydYyo..", "..oyYdyyyydYyo..", "..oyyYddddYyyo..", "...oyyYYYYyyo...", "....ooyyyyoo....",
    "......oooo......", "................", "................", "................"], {'o': (38, 34, 48), 'y': (212, 168, 66), 'Y': (240, 212, 120), 'd': (150, 116, 44)}, 'item/generated')
# 蛙の目玉: 蓮の目玉蛙の背の目。黄緑の虹彩と縦に裂けた瞳
ITEMS['toad_eye'] = ([
    "................", "................", "......oooo......", "....ooWWWWoo....", "...oWWggggWWo...", "..oWgggyygggWo..",
    "..oWggyyyyggWo..", "..oWgyykkyygWo..", "..oWgyykkyygWo..", "..oWggyyyyggWo..", "...oWgggggggWo..", "....ooWWWWoo....",
    "......oooo......", "................", "................", "................"], {'o': (38, 34, 48), 'W': (236, 236, 214), 'g': (110, 160, 60), 'y': (214, 232, 100), 'k': (24, 28, 20)}, 'item/generated')
# 水草の束: 沈んだ人に絡んでいた水草。暗い緑の房
ITEMS['drowned_weed'] = ([
    "................", "...o.....o......", "..ogo...ogo..o..", "..ogo..ogGgo.o..", "..ogGo.ogGgo.o..", "..ogGgoogGgo.o..",
    "...ogGgogGgoogo.", "...ogGggGGgogGo.", "....ogGGgGgogGo.", "....ogGgGGgGgo..", ".....ogGgGgGo...", "......ogGGgo....",
    ".......obbbo....", "........oro.....", "................", "................"], {'o': (38, 34, 48), 'g': (74, 112, 56), 'G': (116, 156, 80), 'b': (150, 120, 70), 'r': (110, 84, 50)}, 'item/generated')
# 朽ちた舟の木片: 渡し舟の舳先の欠片。濡れた灰色の木と苔
ITEMS['boat_splinter'] = ([
    "................", "................", ".............oo.", "...........ooho.", "..........ohhho.", ".........ohhdho.",
    "........ohhdho..", ".......ohhdhoo..", "......ohdhhmo...", ".....ohhhdmmo...", "....ohdhhmoo....", "...ohhhmmoo.....",
    "..ohhdmoo.......", "...ooooo........", "................", "................"], {'o': (38, 34, 48), 'h': (140, 148, 144), 'd': (96, 104, 100), 'm': (86, 126, 70)}, 'item/generated')
# 朽ち舟の小舟: 舟の木片で継いだ細い小舟。舳先に灯籠(ミオクリの舟大工。依頼者の決定 2026-11-15)
ITEMS['noct_skiff'] = ([
    "................", "................", "..........oo....", ".........oyyo...", ".........oyYo...", "..........oo....",
    "..........o.....", "..........o.....", "o.........o....o", "ohoooooooooooooh", "ohhdhhdhhdhhdhho", ".ohhmhhhhmhhhho.",
    "..ohhhdhhhdhho..", "...oooooooooo...", "................", "................"], {'o': (38, 34, 48), 'h': (140, 148, 144), 'd': (96, 104, 100), 'm': (86, 126, 70), 'y': (230, 190, 90), 'Y': (255, 236, 170)}, 'item/generated')
# 泥炭の塊: 切り出した泥炭。濃い茶と繊維の筋
ITEMS['peat_lump'] = ([
    "................", "................", "................", "....oooooooo....", "...obbbbbbbbo...", "..obbdbbbbdbbo..",
    "..obbbbtbbbbbo..", "..obdbbbbbbdbo..", "..obbbbbdbbbbo..", "..obbtbbbbbtbo..", "...obbbbdbbbo...", "....oooooooo....",
    "................", "................", "................", "................"], {'o': (38, 34, 48), 'b': (86, 64, 42), 'd': (58, 42, 28), 't': (122, 96, 62)}, 'item/generated')
# 操り糸: 人形蜘蛛の糸。細く白い糸の束と十字の操り木
ITEMS['puppet_string'] = ([
    "................", "....o.....o.....", "....w.....w.....", "....w..oo..w....", "....w.oWWo.w....", "....w.oWWo.w....",
    "....w..oo..w....", ".....w..w..w....", "......w.w.w.....", ".......www......", "......oWWWo.....", ".....oWbbbWo....",
    "......oooo......", "................", "................", "................"], {'o': (38, 34, 48), 'w': (236, 232, 220), 'W': (200, 168, 110), 'b': (140, 106, 70)}, 'item/generated')
# ノクト湿地の主の素材(P4。採集)
# 沼鉄鉱石: 泥炭色の塊に、錆びた赤茶の沼鉄の粒
ITEMS['bog_iron_ore'] = ([
    "................", "................", ".....oooooo.....", "...oommrmmmoo...", "..ommrRrmmddmo..", "..omrmmmrRmmdo..",
    "..omRrmmmrmmdo..", "..ommmrRmmmrdo..", "..omrmmmmRrmdo..", "..ommRrmmmmmdo..", "...omdmmrmddo...", "....oddddddo....",
    ".....oooooo.....", "................", "................", "................"], {'o': (38, 34, 48), 'm': (86, 70, 56), 'd': (58, 46, 38), 'r': (150, 78, 40), 'R': (196, 112, 58)}, 'item/generated')
# 黒玉: 喪の飾りに磨く黒い宝石。艶の筋が鈍く光る
ITEMS['mourning_jet'] = ([
    "................", "................", "......oooo......", ".....obbbbo.....", "....obWbbbbo....", "...obWbbbbbbo...",
    "...obbbbbbbdo...", "...obbbbbbbdo...", "...obbbbbbddo...", "....obbbbddo....", ".....obbddo.....", "......oddo......",
    ".......oo.......", "................", "................", "................"], {'o': (20, 18, 26), 'b': (44, 40, 56), 'd': (28, 26, 36), 'W': (150, 146, 178)}, 'item/generated')
# 沼の薬草: 白い小花を下げた細い茎と、水を含んだ濃い緑の葉
ITEMS['marsh_herb'] = ([
    "................", ".......o........", "......owo.......", "......owo..o....", ".......o..owo...", "...o...g..owo...",
    "..owo..g...o....", "..owo..g..g.....", "...o...g.g......", "....g..gg..ll...", "..ll.g.g..lLl...", ".lLll.gg.lLl....",
    "..lLLlgglLl.....", "...lllgglll.....", ".....oggo.......", "......oo........"], {'o': (38, 34, 48), 'w': (236, 240, 230), 'g': (74, 110, 70), 'l': (56, 92, 60), 'L': (96, 140, 92)}, 'item/generated')
# 呪いの藁: 赤い紐で縛った藁の束
ITEMS['cursed_straw'] = ([
    "................", "...........o....", "..........oyo...", ".........oyyo...", "........oyyYo...", ".......oyyYyo...",
    "......orrrro....", ".....orrrro.....", "....oyyYyo......", "...oyyYyyo......", "..oyyyYyo.......", "..oyYyyo........",
    "...oyyo.........", "....oo..........", "................", "................"], {'o': (38, 34, 48), 'y': (212, 180, 92), 'Y': (240, 214, 130), 'r': (170, 50, 44)}, 'item/generated')
# 花蜂の針: 花の芯から伸びる黄色い棘
ITEMS['bee_stinger'] = ([
    "................", "..............o.", ".............oYo", "............oYyo", "...........oyyo.", "..........oyyo..",
    ".........oyyo...", "........oyyo....", "...ppp.oyyo.....", "..pPPpoyyo......", "..pPcPyyo.......", "..pPPpyo........",
    "...pppoo........", "................", "................", "................"], {'o': (38, 34, 48), 'y': (240, 200, 70), 'Y': (255, 240, 160), 'p': (238, 120, 164), 'P': (250, 184, 206), 'c': (255, 224, 90)}, 'item/generated')
# 戦頭の鉄章: 錆びた鉄の円盤に赤い光の印
ITEMS['warlord_badge'] = ([
    "................", "................", ".....oooooo.....", "....orrrrrro....", "...orRrrrrRro...", "...orrmmmmrro...",
    "...orrmGGmrro...", "...orrmGGmrro...", "...orrmmmmrro...", "...orRrrrrRro...", "....orrrrrro....", ".....oooooo.....",
    "................", "................", "................", "................"], {'o': (38, 34, 48), 'r': (120, 96, 80), 'R': (160, 130, 110), 'm': (84, 72, 66), 'G': (255, 70, 50)}, 'item/generated')
# 野牛の結晶角: 根元が角の、石英の結晶
ITEMS['bison_crystal'] = ([
    "................", "..........o.....", ".........owo....", ".........owwo...", "........owWwo...", "........owWWwo..",
    ".......owWWwo...", ".......owwWwo...", "......owwwwo....", "......obbbbo....", ".....obbbbo.....", "....obbbbo......",
    "....obbbo.......", ".....ooo........", "................", "................"], {'o': (38, 34, 48), 'w': (228, 222, 238), 'W': (244, 206, 255), 'b': (92, 70, 54)}, 'item/generated')
# リーフェの素材(P4。石英の大牙はクエストの品。祭壇の捧げ物は 2026-11-28 に廃止)
# 石英の大牙: 根元が茶色の、反った石英の牙
ITEMS['quartz_tusk'] = ([
    "................", "..........oo....", ".........owwo...", ".........owWo...", "........owWwo...", "........owWwo...",
    ".......owWwo....", ".......owwwo....", "......owwwo.....", ".....owwwo......", "....obbbo.......", "...obbbbo.......",
    "...obBbo........", "....ooo.........", "................", "................"], {'o': (38, 34, 48), 'w': (232, 226, 240), 'W': (248, 220, 255), 'b': (110, 80, 56), 'B': (150, 112, 80)}, 'item/generated')
# 首領の風晶: 鉄くずの留め金に挟まれた、淡い青に光る風穴の結晶の欠片
ITEMS['chief_shard'] = ([
    "................", ".........o......", "........oco.....", ".......occo.....", "......occWco....", "......ocWWco....",
    ".....occWWcco...", ".....ocWWccdo...", "....rrrccccdrr..", "....oRrrcddrRo..", "....orrcddcrro..", ".....orcddcro...",
    "......occdco....", ".......oddo.....", "........oo......", "................"], {'o': (38, 34, 48), 'c': (170, 222, 236), 'W': (240, 255, 255), 'd': (100, 170, 196), 'r': (120, 90, 70), 'R': (160, 120, 90)}, 'item/generated')
# 願いの欠片: 淡い金の光を宿した灰色の欠片
ITEMS['wish_shard'] = ([
    "................", "........o.......", ".......ogo......", "......oggso.....", ".....ogyYgso....", "....oggYYygso...",
    "....ogyYYYgso...", "...oggyYYygsso..", "...ogggyyggsso..", "....ossgggsso...", ".....osssssso...", "......osssso....",
    ".......ooo......", "................", "................", "................"], {'o': (38, 34, 48), 'g': (150, 148, 140), 's': (110, 108, 104), 'y': (240, 210, 120), 'Y': (255, 244, 200)}, 'item/generated')
# 若木の芯: 年輪の見える木の芯と琥珀の樹液
ITEMS['heartwood'] = ([
    "................", "................", ".....oooooo.....", "....obbbbbbo....", "...obllllllbo...", "...oblddddlbo...",
    "...obldaadlbo...", "...obldaadlbo...", "...oblddddlbo...", "...obllllllbo...", "....obbbbbbo....", "....oboooobo....",
    "....oo....oo....", "................", "................", "................"], {'o': (38, 34, 48), 'b': (106, 80, 54), 'l': (196, 160, 110), 'd': (150, 112, 70), 'a': (255, 178, 78)}, 'item/generated')

# グラシエ山脈の素材(P4。採集・敵の落とし物)
# 氷鋼鉱石: 灰青の岩に、凍った鋼の淡い青の筋
ITEMS['frost_ore'] = ([
    "................", "................", ".....oooooo.....", "...oossgsssoo...", "..osssgGgsddso..", "..osgsscgsssdo..",
    "..osGcssgcGsdo..", "..ossgsssgssdo..", "..oscGgssscgdo..", "..osssssgGssdo..", "...osdssssddo...", "....oddddddo....",
    ".....oooooo.....", "................", "................", "................"], {'o': (38, 34, 48), 's': (112, 120, 136), 'd': (78, 84, 100), 'g': (150, 206, 236), 'G': (226, 246, 255), 'c': (96, 156, 214)}, 'item/generated')
# 氷晶石: 淡い青の六角の結晶の柱
ITEMS['frost_crystal'] = ([
    "................", ".......oo.......", "......oWco......", ".....oWccco.....", ".....oWccbo.....", ".....oWcccbo....",
    "....oWWccbbo....", "....oWcccbbo....", "....oWccccbo....", "....oWcccbbo....", "....oWWccbbo....", ".....oWccbo.....",
    ".....oocbbo.....", "......oooo......", "................", "................"], {'o': (38, 34, 48), 'W': (236, 250, 255), 'c': (160, 222, 252), 'b': (98, 160, 222)}, 'item/generated')
# 霜の牙: 白い湾曲した牙、先は凍って青く光る
ITEMS['frost_fang'] = ([
    "................", "................", "....oo..........", "...owwo.........", "...owwwo........", "....owwwo.......",
    "....owwWwo......", ".....owwWwo.....", ".....owwwWo.....", "......owwcco....", "......owwccco...", ".......occcCo...",
    "........ocCCo...", ".........oCo....", "..........o.....", "................"], {'o': (38, 34, 48), 'w': (238, 234, 222), 'W': (255, 255, 250), 'c': (140, 210, 246), 'C': (226, 248, 255)}, 'item/generated')
# 氷角: 節のある茶の角、先の半分が氷の柱になる
ITEMS['ibex_horn'] = ([
    "................", "..........oo....", ".........occo...", "........occCo...", ".......occco....", "......ocCcco....",
    ".....obcco......", "....obbbo.......", "....obBbo.......", "...obbbbo.......", "...obBbbo.......", "...obbbbo.......",
    "....obBbo.......", "....odddo.......", ".....ooo........", "................"], {'o': (38, 34, 48), 'b': (150, 120, 88), 'B': (190, 160, 120), 'd': (96, 76, 58), 'c': (150, 214, 248), 'C': (230, 248, 255)}, 'item/generated')
# 雪豹の毛皮: 淡い灰白の毛皮に、氷の欠片の斑
ITEMS['leopard_pelt'] = ([
    "................", "................", "...oooooooooo...", "..offfFfffFffo..", "..ofcffFffcffo..", "..offfffffffFo..",
    "..oFffcfffffco..", "...offffFfffo...", "...offfffcffo...", "..ofcfFfffffo...", "..offffffcffFo..", "..offFfffffffo..",
    "...offfcfFffo...", "....ooooooooo...", "................", "................"], {'o': (38, 34, 48), 'f': (210, 208, 204), 'F': (240, 240, 236), 'c': (120, 186, 236)}, 'item/generated')
# 霜の花弁: 光る芯の周りに氷の花弁 6 枚
ITEMS['frost_petal'] = ([
    "................", ".......oo.......", "......ocWo......", ".oo...ocWo...oo.", ".oco..occo..oco.", "..occooccoocco..",
    "...occcYYccco...", "....ocYWWYco....", "....ocYWWYco....", "...occcYYccco...", "..occooccoocco..", ".oco..occo..oco.",
    ".oo...ocWo...oo.", "......ocWo......", ".......oo.......", "................"], {'o': (38, 34, 48), 'c': (160, 222, 252), 'W': (236, 250, 255), 'Y': (190, 240, 255)}, 'item/generated')
# 大猿の背氷: 段に割れた氷河の塊、継ぎ目が光る
ITEMS['ape_ice'] = ([
    "................", "................", "....oooooooo....", "...occccccWco...", "..occcWcccccbo..", "..ogggggggggbo..",
    "..occcccWcccbo..", "..occccccccbbo..", "..ogggggggggbo..", "..occWcccccbbo..", "..occccccccbbo..", "...obbbbbbbbo...",
    "....oooooooo....", "................", "................", "................"], {'o': (38, 34, 48), 'c': (168, 222, 250), 'W': (236, 250, 255), 'b': (96, 152, 210), 'g': (150, 236, 255)}, 'item/generated')
# 封印の鍵の欠片: 折れた鍵の頭(輪)と刻印の光
ITEMS['seal_key_shard'] = ([
    "................", "................", ".....oooooo.....", "....ommmmmmo....", "...omMoooommo...", "...omo....omo...",
    "...omo.gg.omo...", "...omo.gg.omo...", "...omMoooommo...", "....ommmmmmo....", ".....ommmmo.....", "......omMo......",
    "......ommo.o....", ".......omoo.....", "........o.......", "................"], {'o': (38, 34, 48), 'm': (150, 156, 170), 'M': (200, 206, 220), 'g': (150, 232, 255)}, 'item/generated')
# 買い手の硬貨: くすんだ金の硬貨に、光る目の紋
ITEMS['buyer_coin'] = ([
    "................", "................", "......oooo......", "....oogggGoo....", "...ogggGGGggo...", "...oggddddggo...",
    "..oggdwwwwdggo..", "..ogdwwyywwdgo..", "..ogdwwyywwdgo..", "..oggdwwwwdggo..", "...oggddddggo...", "...odgggggggo...",
    "....ooddddoo....", "......oooo......", "................", "................"], {'o': (38, 34, 48), 'g': (186, 150, 62), 'G': (230, 200, 110), 'd': (120, 92, 40), 'w': (60, 46, 30), 'y': (255, 210, 100)}, 'item/generated')
# 飛竜の氷鱗: 大きな菱形の鱗、氷の青に濃い縁
ITEMS['wyvern_scale'] = ([
    "................", ".......oo.......", "......obbo......", ".....obccbo.....", "....obcWccbo....", "...obcWWcccbo...",
    "..obccWccccbbo..", "..obccccccccbo..", "..obbcccccccbo..", "...obccccccbo...", "....obcccbbo....", ".....obcbbo.....",
    "......obbo......", ".......oo.......", "................", "................"], {'o': (38, 34, 48), 'b': (70, 118, 180), 'c': (150, 210, 246), 'W': (236, 250, 255)}, 'item/generated')
# 氷河喰らいの顎牙: 反った太い牙、根元は灰の骨、先は氷
ITEMS['worm_fang'] = ([
    "................", "...........oo...", "..........oCo...", ".........oCco...", "........oCcco...", ".......occco....",
    "......oCcco.....", ".....occcbo.....", "....owccbo......", "...owwwbo.......", "..owwWwwo.......", "..owwwwwo.......",
    "...owwwo........", "....ooo.........", "................", "................"], {'o': (38, 34, 48), 'w': (176, 170, 158), 'W': (220, 214, 200), 'c': (150, 214, 248), 'C': (236, 250, 255), 'b': (96, 152, 210)}, 'item/generated')

# 毒除けの澱薬: 緑(ニガヨモの調薬所。依頼者の決定 2026-11-15)
ITEMS['ward_poison'] = ([
    "................", "......oooo......", "......obbo......", ".......oo.......", "......owwo......", ".....owLLwo.....",
    "....owLLLLwo....", "...owLLLLLLwo...", "...owLLDDLLwo...", "...owLDDDDLwo...", "...owLLDDLLwo...", "....owLLLLwo....",
    ".....oowwoo.....", "......oooo......", "................", "................"], {'o': (38, 34, 48), 'b': (120, 90, 60), 'w': (200, 210, 214), 'L': (110, 168, 70), 'D': (60, 110, 40)}, 'item/generated')
# 血止めの澱薬: 赤(ニガヨモの調薬所。依頼者の決定 2026-11-15)
ITEMS['ward_bleed'] = ([
    "................", "......oooo......", "......obbo......", ".......oo.......", "......owwo......", ".....owLLwo.....",
    "....owLLLLwo....", "...owLLLLLLwo...", "...owLLDDLLwo...", "...owLDDDDLwo...", "...owLLDDLLwo...", "....owLLLLwo....",
    ".....oowwoo.....", "......oooo......", "................", "................"], {'o': (38, 34, 48), 'b': (120, 90, 60), 'w': (200, 210, 214), 'L': (200, 70, 80), 'D': (130, 30, 44)}, 'item/generated')
# 気付けの澱薬: 淡い金(ニガヨモの調薬所。依頼者の決定 2026-11-15)
ITEMS['ward_stun'] = ([
    "................", "......oooo......", "......obbo......", ".......oo.......", "......owwo......", ".....owLLwo.....",
    "....owLLLLwo....", "...owLLLLLLwo...", "...owLLDDLLwo...", "...owLDDDDLwo...", "...owLLDDLLwo...", "....owLLLLwo....",
    ".....oowwoo.....", "......oooo......", "................", "................"], {'o': (38, 34, 48), 'b': (120, 90, 60), 'w': (200, 210, 214), 'L': (230, 214, 150), 'D': (170, 150, 90)}, 'item/generated')
# ---- カルム荒野の素材(P4)
# 砂ガラスの鰭: 砂色の鰭に、雷で溶けた透けるガラスの刃
ITEMS['glass_fin'] = ([
    "................", "................", "..........oo....", ".........ocCo...", "........occCo...", ".......occCCo...",
    "......occCcCo...", ".....occCcco....", "....ossccco.....", "...ossssco......", "..osssssso......", "..ossdssso......",
    "...ooddsso......", ".....oooo.......", "................", "................"], {'o': (38, 34, 48), 's': (200, 164, 104), 'd': (150, 118, 72), 'c': (150, 210, 220), 'C': (220, 246, 250)}, 'item/generated')
# 塩の結晶: 白い立方の塩の塊
ITEMS['salt_crystal'] = ([
    "................", "................", ".....oooooo.....", "....owwwwwwo....", "...owWwwwwwso...", "...owwwwwwsso...",
    "...owwwWwwsso...", "..oooowwwwsso...", "..owwwoowsso....", "..owWwwsosoo....", "..owwwwsso......", "..owwwssso......",
    "...ooooooo......", "................", "................", "................"], {'o': (38, 34, 48), 'w': (240, 236, 232), 'W': (255, 255, 255), 's': (196, 190, 192)}, 'item/generated')
# 陽炎の毛: 麦わら色の毛の房、先が淡い金に揺らぐ
ITEMS['mirage_fur'] = ([
    "................", "..........o.....", ".........oyo....", "........oyYo....", ".......ofyo.....", "......offyo.....",
    ".....offfo......", "....offFfo......", "...offfFfo......", "..offFfffo......", "..ofFfffo.......", "..offffo........",
    "...oooo.........", "................", "................", "................"], {'o': (38, 34, 48), 'f': (218, 186, 130), 'F': (246, 236, 212), 'y': (255, 220, 140), 'Y': (255, 246, 200)}, 'item/generated')
# 火の羽: 濃い茶の羽、先が金の火
ITEMS['fire_plume'] = ([
    "................", "...........oo...", "..........oYyo..", ".........oyYro..", "........obyro...", ".......obbro....",
    "......obbbo.....", ".....obbbo......", "....obbBo.......", "...obBbo........", "...obbo.........", "..obo...........",
    "..oo............", ".o..............", "................", "................"], {'o': (38, 34, 48), 'b': (80, 62, 50), 'B': (120, 92, 64), 'r': (255, 140, 50), 'y': (255, 190, 80), 'Y': (255, 236, 150)}, 'item/generated')
# 古いヴェル硬貨: 金の硬貨に器の紋
ITEMS['old_coin'] = ([
    "................", "................", "......oooo......", "....oogggGoo....", "...ogggGGGggo...", "...oggdggdggo...",
    "..oggdggggdggo..", "..ogggdddgggdo..", "..oggggdggggdo..", "..ogggdddgggdo..", "...oggggggggo...", "...oddgggggdo...",
    "....ooddddoo....", "......oooo......", "................", "................"], {'o': (38, 34, 48), 'g': (226, 184, 72), 'G': (255, 236, 150), 'd': (168, 128, 44)}, 'item/generated')
# 器の欠片: 素焼きの破片に金の縁、内側に願いの光
ITEMS['vessel_shard'] = ([
    "................", "................", ".......ooo......", "......ogggo.....", ".....otttgo.....", "....ottyttgo....",
    "...ottyYytto....", "...otttyttto....", "..otttttttto....", "..ottttttto.....", "...ottttto......", "....ooooo.......",
    "................", "................", "................", "................"], {'o': (38, 34, 48), 't': (176, 104, 60), 'g': (226, 184, 72), 'y': (255, 210, 110), 'Y': (255, 244, 200)}, 'item/generated')
# 硬貨の鋳型: 灰の石の板に、硬貨の紋の凹み
ITEMS['coin_mold'] = ([
    "................", "................", "..oooooooooooo..", "..osssssssssso..", "..osooososooos..", "..osogdosogdos..",
    "..osodgosodgos..", "..osooososooos..", "..osssssssssso..", "..osooososooos..", "..osogdosogdos..", "..osooososooos..",
    "..osssssssssso..", "..oooooooooooo..", "................", "................"], {'o': (38, 34, 48), 's': (150, 146, 140), 'g': (226, 184, 72), 'd': (168, 128, 44)}, 'item/generated')

# 状態異常の絵
EFFECTS['poison'] = icon([
    "................", "......oooo......", ".....oggggo.....", "....oggggggo....", "....ogLgggLgo...", "...oggggggggo...",
    "...oggggggggo...", "...ogdggggdgo...", "....ogddddgo....", ".....oggggo.....", "......oggo......", ".....og..go.....",
    "....og....go....", "....oo....oo....", "................", "................"], g=(110, 190, 70), L=(220, 250, 180), d=(50, 100, 40))
EFFECTS['burn'] = icon([
    "........o.......", ".......oro......", "......orro......", "......orryo.....", ".....orryyo.....", "....orryyyro....",
    "....oryyWyro....", "...orryWWyrro...", "...oryyWWyyro...", "...oryyWWyyro...", "...orryyyyrro...", "....orryyrro....",
    ".....orrrro.....", "......oooo......", "................", "................"], r=(220, 80, 40), y=(250, 180, 60), W=(255, 240, 200))
EFFECTS['freeze'] = icon([
    ".......oo.......", "....o..oo..o....", "....oo.oo.oo....", ".....oocco......", "..oo..occo..oo..", "...oooccccooo...",
    "oooccccWWccccooo", "oooccccWWccccooo", "...oooccccooo...", "..oo..occo..oo..", ".....occoo......", "....oo.oo.oo....",
    "....o..oo..o....", ".......oo.......", "................", "................"], c=(150, 210, 245), W=(240, 250, 255))
# 湯治(ヴァルメ): 湯気の上がる木の湯桶
EFFECTS['hot_spring'] = icon([
    "....s...s...s...", "...s...s...s....", "....s...s...s...", "...s...s...s....", "................", "..oooooooooooo..",
    "..owwwwwwwwwwo..", "..obbbbbbbbbbo..", "..owBBbbbbbbwo..", "..obbbbbbbbbbo..", "...owwwwwwwwo...", "...obbbbbbbbo...",
    "....owwwwwwo....", ".....oooooo.....", "................", "................"], s=(240, 240, 245), w=(150, 100, 60), b=(120, 190, 220), B=(220, 245, 255))
EFFECTS['shock'] = icon([
    "..........ooo...", ".........oyyo...", "........oyyo....", ".......oyyo.....", "......oyyo......", ".....oyyyyyyo...",
    "....oyyyyyyo....", "......oyyo......", ".....oyyo.......", "....oyyo........", "...oyyo.........", "..oyyo..........",
    "..oyo...........", "..oo............", "................", "................"], y=(250, 225, 80))
EFFECTS['bleed'] = icon([
    ".......oo.......", "......orro......", "......orro......", ".....orrrro.....", ".....orrrro.....", "....orrrrrro....",
    "....orLrrrro....", "...orrLrrrrro...", "...orrrrrrrro...", "...orrrrrrrro...", "...orrrrrrddo...", "....orrrrddo....",
    ".....orddddo....", "......oooo......", "................", "................"], r=(190, 30, 40), L=(240, 120, 120), d=(110, 15, 25))
EFFECTS['stun'] = icon([
    "................", "...o.......o....", "..oyo.....oyo...", "...o..ooo..o....", "....oowwwoo.....", "...owwwwwwwo....",
    "..owwwwwwwwwo...", "..owwoowooowo...", "..owwwwwwwwwo...", "...owwoooowo....", "....owwwwwo.....", ".....ooooo......",
    "......o..o......", "..o..oyo.oyo....", ".oyo..o...o.....", "..o............."], y=(250, 220, 90), w=(230, 214, 170))
# 澱の守り(ニガヨモの澱薬。その状態異常が付かない): 薬瓶の形に、効く状態の色の輪
EFFECTS['ward_poison'] = icon([
    "................", "....oooooooo....", "...oCCCCCCCCo...", "..oCC..oo..CCo..", "..oC..owwo..Co..", "..oC.owLLwo.Co..",
    "..oC.owLLwo.Co..", "..oC.owLDwo.Co..", "..oC..owwo..Co..", "..oCC..oo..CCo..", "...oCCCCCCCCo...", "....oooooooo....",
    "................", "................", "................", "................"], C=(110, 168, 70), w=(200, 210, 214), L=(110, 168, 70), D=(60, 110, 40))
EFFECTS['ward_bleed'] = icon([
    "................", "....oooooooo....", "...oCCCCCCCCo...", "..oCC..oo..CCo..", "..oC..owwo..Co..", "..oC.owLLwo.Co..",
    "..oC.owLLwo.Co..", "..oC.owLDwo.Co..", "..oC..owwo..Co..", "..oCC..oo..CCo..", "...oCCCCCCCCo...", "....oooooooo....",
    "................", "................", "................", "................"], C=(200, 70, 80), w=(200, 210, 214), L=(200, 70, 80), D=(130, 30, 44))
EFFECTS['ward_stun'] = icon([
    "................", "....oooooooo....", "...oCCCCCCCCo...", "..oCC..oo..CCo..", "..oC..owwo..Co..", "..oC.owLLwo.Co..",
    "..oC.owLLwo.Co..", "..oC.owLDwo.Co..", "..oC..owwo..Co..", "..oCC..oo..CCo..", "...oCCCCCCCCo...", "....oooooooo....",
    "................", "................", "................", "................"], C=(230, 214, 150), w=(200, 210, 214), L=(230, 214, 150), D=(170, 150, 90))
# 守り(騎士の挑発。受ける傷が減る): 盾
EFFECTS['bulwark'] = icon([
    "................", "..oooooooooooo..", ".olllllllllllo..", ".olyyyyyyyyylo..", ".olyyyyWyyyylo..", ".olyyyWWWyyylo..",
    ".olyyyyWyyyylo..", ".olyyyyWyyyylo..", "..olyyyyyyylo...", "..olyyyyyyylo...", "...olyyyyylo....", "....olyyylo.....",
    ".....ollllo.....", "......oooo......", "................", "................"], l=(168, 184, 204), y=(201, 185, 138), W=(250, 244, 220))
# 高揚(強化状態の奥義): 絵は守りと同じ(見た目は後)
EFFECTS['fervor'] = EFFECTS['bulwark']
# 瞑想(杖の強攻撃。マナの回復が上がる): 青い炎のしずく
EFFECTS['meditation'] = icon([
    ".......oo.......", "......obbo......", "......obbo......", ".....obBbbo.....", ".....obBbbo.....", "....obBBbbbo....",
    "....obBWbbbo....", "...obBWWBbbbo...", "...obBWWBbbbo...", "...obbBBBbbdo...", "...obbbbbbddo...", "....obbbbddo....",
    ".....odddddo....", "......oooo......", "................", "................"], b=(70, 120, 230), B=(130, 180, 250), W=(225, 240, 255), d=(40, 70, 160))

# 精霊の加護(シルヴァラの巨木に祈る): 光る若葉と小さな光
EFFECTS['spirit_blessing'] = icon([
    "..........y.....", ".........yWy....", "..........y.ooo.", "...........oLLo.", "..........oLLgo.", ".........oLLggo.",
    "........oLLgggo.", ".......oLLgggo..", "......oLLgggo...", ".....oLgggggo...", "....oLgggggo....", "....oggggoo.....",
    "...obooooo......", "..ob............", ".ob.............", "................"], g=(90, 180, 70), L=(170, 235, 120), b=(110, 80, 50), y=(250, 230, 120), W=(255, 255, 230))

# 無重(デザリアの権能。2026-11-20): 浮かぶ羽と上向きの矢
EFFECTS['weightless'] = icon([
    "................", ".......oo.......", "......owwo......", ".....owWWwo.....", "....owWooWwo....", ".......ow.......",
    ".......ow.......", "..oo...ow...oo..", ".owwo..ow..owwo.", "owWWwo.ow.owWWwo", ".owwo..ow..owwo.", "..oo...ow...oo..",
    ".......ow.......", "......owwo......", ".......oo.......", "................"], w=(150, 200, 240), W=(230, 245, 255))

# 構えの印(頭の上): 攻め = 赤い剣、守り = 青い盾、溜め = 黄の渦
STANCES = {}
STANCES['attack'] = icon([
    "................", ".............oo.", "............owo.", "...........owro.", "..........owro..", ".........owro...",
    "..oo....owro....", "..ogo..owro.....", "...ogoowro......", "....ogwro.......", "....oggo........", "...ogoogo.......",
    "..ogo..ogo......", ".ogo....oo......", ".oo.............", "................"], w=(255, 236, 230), r=(220, 60, 50), g=(140, 40, 34))
STANCES['guard'] = icon([
    "................", "...oooooooooo...", "..obbbbbbbbbbo..", "..obLLbbbbbbbo..", "..obLbbbbbbbbo..", "..obbbbWWbbbbo..",
    "..obbbWWWWbbbo..", "..obbbbWWbbbbo..", "..obbbbbbbbbbo..", "...obbbbbbbbo...", "...obbbbbbbbo...", "....obbbbbbo....",
    ".....obbbbo.....", "......oooo......", "................", "................"], b=(60, 110, 210), L=(150, 190, 250), W=(230, 240, 255))
STANCES['charge'] = icon([
    "................", ".....oooooo.....", "...ooyyyyyyoo...", "..oyyoooooyyyo..", ".oyyo.....ooyo..", ".oyo..oooo.oyo..",
    "oyyo.oyyyyo.oyo.", "oyo.oyoooyyo.oyo", "oyo.oyo.ooyo.oyo", "oyo.oyyoooyo.oyo", "oyyo.oyyyyo.oyo.", ".oyo..oooo.oyyo.",
    ".oyyo.....oyyo..", "..oyyyoooyyyo...", "...ooyyyyyoo....", ".....ooooo......"], y=(250, 200, 60))

# 敵の卵(バニラの卵の模型。色は ModItems)
SPAWN_EGGS = ['meadow_slime', 'plains_wolf', 'horned_boar', 'goblin', 'gale_warden',
              'moss_wolf', 'horned_deer', 'thorn_spider', 'spore_fungus', 'wisp', 'hollow_man', 'sapling_sentinel', 'queen_spider', 'blighted_spirit',
              'moss_wolf_king', 'walking_ancient', 'hollow_knight', 'horn_beetle', 'beetle_queen', 'coin_serpent',
              'coffin_turtle', 'lantern_heron', 'coin_loach', 'eye_toad', 'weed_embracer', 'rotten_boatman', 'peat_walker', 'puppet_spider', 'puppet_queen',
              'endless_procession', 'bell_hermit', 'grudge_whale',
              'moss_wolf_king', 'walking_ancient', 'hollow_knight', 'horn_beetle', 'beetle_queen',
              'frost_wyvern', 'frost_wolf', 'ice_ibex', 'snow_leopard', 'frost_sprite', 'frozen_keeper', 'key_hunter', 'ice_ape', 'hunter_captain', 'glacier_worm', 'snow_leopard_queen', 'ice_ape_king', 'coin_agent',
              'sand_swimmer', 'salt_scorpion', 'coin_jackal', 'bandit', 'dust_wraith', 'urn_guard', 'bandit_chief', 'great_salt_scorpion', 'coin_scarab', 'mirage_fox', 'fire_vulture', 'vessel_colossus', 'bandit_lord',
              'sand_serpent', 'gold_lion', 'mirage_queen',
              'scarecrow', 'flower_bee', 'goblin_warlord', 'crystal_bison', 'goblin_chief', 'plains_wolf_lord', 'horned_boar_lord', 'meadow_slime_lord', 'golden_chicken',
              'wind_wolf', 'wheat_wolf', 'scrap_boar', 'hive_boar', 'lake_wolf', 'mine_wolf', 'jar_bandit', 'hourglass_bandit', 'mesa_jackal', 'bolt_jackal']


# スキルの印(HUD の枠と画面。16×16 の丸い札に図柄)。剣士 = 赤銅、魔導士 = 藍、奥義 = 金
SKILLS = {
    'sword_lunge': ('thrust', (150, 70, 50)), 'sword_whirl': ('whirl', (150, 70, 50)), 'sword_rising': ('rise', (150, 70, 50)),
    'sword_wave': ('wave', (150, 70, 50)), 'sword_ultimate': ('star_blade', (176, 132, 40)),
    'firebolt': ('flame', (60, 70, 150)), 'icicle': ('icicle', (60, 70, 150)), 'lightning': ('bolt', (60, 70, 150)),
    'heal': ('cross', (60, 70, 150)), 'starburst': ('star', (176, 132, 40)),
    'revive': ('cross', (40, 120, 96)),
    'ult_state': ('star', (176, 132, 40)), 'ult_field': ('whirl', (176, 132, 40)), 'ult_summon': ('cross', (176, 132, 40)),
    # デザリアの決まり破り(Q の枠。2026-11-19。色は願い)
    'break_reverse': ('bolt', (176, 70, 46)), 'break_inherit': ('cross', (176, 70, 46)), 'break_certain': ('star_blade', (176, 70, 46)),
    'break_rewind': ('whirl', (150, 120, 60)), 'break_delay': ('wave', (150, 120, 60)), 'break_stop': ('icicle', (150, 120, 60)),
    'break_revert': ('cross', (60, 90, 150)), 'break_shield': ('star', (60, 90, 150)), 'break_equal': ('wave', (60, 90, 150)),
    'break_behind': ('thrust', (50, 130, 100)), 'break_weightless': ('rise', (50, 130, 100)), 'break_blink': ('bolt', (50, 130, 100)),
    'break_share': ('cross', (150, 70, 110)), 'break_borrow': ('whirl', (150, 70, 110)), 'break_oath': ('star', (150, 70, 110)),
    'break_ransom': ('star', (150, 130, 40)), 'break_invest': ('rise', (150, 130, 40)),
    'break_turn': ('whirl', (90, 60, 130)), 'break_forbid': ('cross', (90, 60, 130)), 'break_thrall': ('thrust', (90, 60, 130)),
    'triple_shot': ('wave', (60, 100, 120)), 'arrow_rain': ('star', (60, 100, 120)), 'archer_ultimate': ('star_blade', (176, 132, 40)),
    'shield_bash': ('thrust', (120, 110, 70)), 'knight_taunt': ('star', (120, 110, 70)),
    'shadow_step': ('thrust', (90, 70, 140)), 'venom_edge': ('wave', (60, 120, 60)), 'assassin_ultimate': ('star_blade', (176, 132, 40)),
    'spear_pierce': ('thrust', (70, 110, 60)), 'spear_sweep': ('whirl', (70, 110, 60)), 'spear_ultimate': ('star_blade', (176, 132, 40)),
}
# デザリアのスキル(作り直し 2026-11-16。tools/gen_desaria.py の VERBS と揃える)
for _sid, _glyph in {'cut': 'star_blade', 'mark': 'thrust', 'instant': 'thrust', 'endure': 'whirl', 'rise': 'cross', 'quake': 'whirl',
                     'cover': 'star', 'reflect': 'star', 'steadfast': 'star', 'slip': 'wave', 'afterimage': 'wave', 'ride': 'whirl',
                     'link': 'bolt', 'share': 'cross', 'recall': 'cross', 'analyze': 'icicle', 'copy': 'wave', 'starmap': 'star',
                     'goldshot': 'wave', 'plunder': 'thrust', 'invest': 'star', 'command': 'bolt', 'chain': 'bolt', 'curse': 'flame'}.items():
    SKILLS['desaria_' + _sid] = (_glyph, (170, 70, 120))
# 新しいアクティブスキル(2026-11-16。tools/gen_new_skills.py)。共通は青、専用は茶の札
from gen_new_skills import ICONS as _NEW_ICONS
SKILLS.update(_NEW_ICONS)
# レアのアクティブスキル(2026-11-17。tools/gen_rare_skills.py)。紫の札
from gen_rare_skills import ICONS as _RARE_ICONS
SKILLS.update(_RARE_ICONS)
# Iron's Spells の呪文の魔法スキル(2026-11-22。tools/gen_new_skills.py の SPELLS)
SKILLS.update({'chain_lightning': ('bolt', (60, 70, 150)), 'ray_of_frost': ('icicle', (60, 70, 150)), 'magic_missile': ('star', (60, 70, 150)),
               'firecracker': ('flame', (60, 70, 150)), 'ball_lightning': ('bolt', (90, 60, 150))})
# 依頼者の指示 2026-11-24: ISB の呪文の魔法スキルを足す(雷雨は魔法使いの初期)
SKILLS.update({'thunderstorm': ('bolt', (50, 60, 120)), 'shockwave': ('whirl', (90, 60, 150)), 'blizzard': ('icicle', (50, 90, 150)),
               'ice_spikes': ('icicle', (60, 70, 150)), 'sunbeam': ('star', (150, 120, 40)), 'frostwave': ('whirl', (50, 90, 150)),
               'gust': ('wave', (60, 120, 110)), 'gravity_fissure': ('whirl', (100, 50, 140))})
# 召喚士・死霊術師(2026-11-22。tools/gen_jobs.py)
SKILLS.update({'summon_beast': ('thrust', (120, 90, 180)), 'summon_crystal': ('star', (120, 90, 180)), 'summon_blade': ('wave', (120, 90, 180)),
               'summon_shield': ('cross', (120, 90, 180)), 'summon_charge': ('star_blade', (176, 132, 40)),
               'necro_raise': ('rise', (60, 130, 110)), 'necro_burst': ('bolt', (60, 130, 110)), 'necro_march': ('whirl', (176, 132, 40)),
               'necro_eternal': ('rise', (60, 130, 110)),   # 2026-11-28: 永続化
               'summon_fists': ('fist', (150, 70, 140)),
               'spirit_call': ('flame', (150, 80, 60)), 'spirit_shift': ('whirl', (60, 110, 150)), 'spirit_storm': ('star', (176, 132, 40))})
# 傀儡子(2026-11-17。tools/gen_jobs.py)
SKILLS.update({'puppet_call': ('cross', (60, 120, 160)), 'puppet_mode': ('whirl', (120, 80, 170)), 'puppet_burst': ('star', (190, 90, 40))})
# 双剣士(2026-11-17。tools/gen_jobs.py)
SKILLS.update({'dual_cross': ('star_blade', (90, 110, 160)), 'dual_flurry': ('whirl', (90, 110, 160)), 'dual_ultimate': ('star_blade', (160, 60, 60)),
               'dual_parry': ('thrust', (90, 110, 160)), 'dual_rise': ('rise', (90, 110, 160))})
# 隠し依頼のレアスキル(2026-11-15。tools/gen_secrets.py)。紫の札
SKILLS.update({'ace_card': ('star', (150, 60, 150)), 'gale_charge': ('thrust', (150, 60, 150)), 'golden_storm': ('whirl', (150, 60, 150)), 'hunter_instinct': ('bolt', (150, 60, 150))})
# 上級職のスキルと奥義(2026-11-14。tools/gen_jobs.py の SKILLS と揃える)
SKILLS.update({
    'paladin_smite': ('thrust', (190, 160, 70)), 'paladin_mend': ('cross', (190, 160, 70)), 'paladin_judge': ('whirl', (190, 160, 70)),
    'bastion_wall': ('star', (110, 120, 140)), 'bastion_quake': ('whirl', (110, 120, 140)), 'bastion_cover': ('wave', (110, 120, 140)), 'bastion_ultimate': ('star_blade', (176, 132, 40)),
    'dragoon_leap': ('rise', (70, 100, 160)), 'dragoon_gale': ('whirl', (70, 100, 160)), 'dragoon_wing': ('rise', (70, 100, 160)), 'dragoon_ultimate': ('star_blade', (176, 132, 40)),
    'lancer_charge': ('thrust', (140, 100, 60)), 'lancer_brace': ('star', (140, 100, 60)), 'lancer_stake': ('rise', (140, 100, 60)),
    'shade_flurry': ('whirl', (90, 70, 140)), 'shade_mark': ('thrust', (90, 70, 140)), 'shadow_veil': ('wave', (90, 70, 140)), 'shadow_ultimate': ('star_blade', (176, 132, 40)),
    'venom_cloud': ('wave', (60, 120, 60)), 'venom_needles': ('bolt', (60, 120, 60)), 'venom_ultimate': ('star_blade', (176, 132, 40)),
    'sniper_shot': ('thrust', (150, 140, 100)), 'sniper_volley': ('wave', (150, 140, 100)), 'sniper_ultimate': ('star_blade', (176, 132, 40)),
    'sniper_quick': ('wave', (150, 140, 100)),   # 2026-11-28: 早撃ち
    'hunter_trap': ('icicle', (100, 130, 70)), 'hunter_volley': ('wave', (100, 130, 70)),
    # 2026-11-25: 狩人の爆ぜ罠・罠の嵐、狂戦士・投刃士・吟遊詩人・魔装士
    'hunter_blast': ('flame', (100, 130, 70)), 'hunter_ultimate': ('star_blade', (176, 132, 40)),
    'berserk_roar': ('star', (150, 50, 40)), 'berserk_frenzy': ('thrust', (150, 50, 40)), 'berserk_rage': ('star_blade', (176, 132, 40)),
    'blade_swap': ('thrust', (100, 110, 130)), 'blade_burst': ('whirl', (100, 110, 130)), 'blade_walk': ('thrust', (100, 110, 130)), 'knife_rain': ('star_blade', (176, 132, 40)),   # 2026-11-27: 投刃士の作り直し
    'bard_valor': ('star', (170, 130, 60)), 'bard_calm': ('cross', (80, 150, 110)), 'bard_finale': ('star_blade', (176, 132, 40)),
    'dragon_song': ('star', (170, 130, 60)),   # 2026-11-28: 龍の歌(歌の一撃と置き換え)
    # 2026-11-27: 3 つ目のスキル
    'bone_roar': ('star', (200, 190, 160)), 'paladin_consecrate': ('cross', (200, 170, 80)), 'hunter_hound': ('wave', (100, 130, 70)),
    'venom_fog': ('flame', (90, 150, 60)), 'time_prayer': ('whirl', (130, 110, 190)), 'spirit_shield': ('cross', (90, 150, 190)), 'puppet_repair': ('cross', (60, 120, 160)),
    'magi_arm': ('whirl', (130, 80, 200)), 'magi_release': ('wave', (130, 80, 200)), 'magi_guard': ('cross', (130, 80, 200)),
    'blade_element': ('whirl', (110, 70, 160)), 'spell_pact': ('star', (110, 70, 160)), 'blade_wave': ('wave', (110, 70, 160)), 'blade_release': ('star_blade', (176, 132, 40)),
    'sage_ward': ('cross', (90, 140, 160)), 'sage_ultimate': ('star_blade', (176, 132, 40)),
    'arcane_burst': ('star', (120, 90, 170)), 'mana_release': ('star_blade', (120, 90, 170)), 'archmage_ultimate': ('star_blade', (176, 132, 40)),
})
GLYPH_COLOR = {'flame': (255, 170, 70), 'icicle': (190, 235, 255), 'bolt': (255, 230, 90), 'cross': (140, 240, 140)}


def skill_icon(glyph, base):
    from PIL import ImageDraw
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle((0, 0, 15, 15), radius=3, fill=O + (255,))
    for y in range(1, 15):
        k = 1.25 - y / 20
        d.line((1, y, 14, y), fill=tuple(min(255, int(c * k)) for c in base) + (255,))
    d.rounded_rectangle((0, 0, 15, 15), radius=3, outline=O + (255,))
    c = GLYPH_COLOR.get(glyph, (250, 240, 220)) + (255,)
    if glyph == 'thrust':
        d.line((3, 12, 12, 3), fill=c, width=2); d.line((12, 3, 8, 3), fill=c); d.line((12, 3, 12, 7), fill=c)
    elif glyph == 'whirl':
        d.arc((3, 3, 12, 12), 40, 340, fill=c, width=2); d.polygon([(12, 4), (13, 8), (9, 6)], fill=c)
    elif glyph == 'rise':
        d.line((8, 13, 8, 4), fill=c, width=2); d.line((4, 7, 8, 3), fill=c, width=2); d.line((8, 3, 12, 7), fill=c, width=2)
    elif glyph == 'wave':
        d.arc((2, 2, 12, 13), 300, 60, fill=c, width=2); d.arc((5, 4, 13, 12), 300, 60, fill=c, width=1)
    elif glyph == 'star_blade':
        d.polygon([(8, 1), (10, 6), (14, 8), (10, 10), (8, 14), (6, 10), (2, 8), (6, 6)], fill=c); d.line((8, 4, 8, 12), fill=(150, 100, 30, 255))
    elif glyph == 'flame':
        d.polygon([(8, 2), (12, 8), (11, 12), (8, 14), (5, 12), (4, 8), (7, 9)], fill=c); d.polygon([(8, 8), (10, 11), (8, 13), (6, 11)], fill=(255, 240, 180, 255))
    elif glyph == 'icicle':
        d.polygon([(8, 2), (11, 8), (8, 14), (5, 8)], fill=c); d.line((8, 3, 8, 12), fill=(255, 255, 255, 255))
    elif glyph == 'bolt':
        d.polygon([(10, 2), (5, 9), (8, 9), (6, 14), (11, 7), (8, 7)], fill=c)
    elif glyph == 'cross':
        d.rectangle((6, 3, 9, 12), fill=c); d.rectangle((3, 6, 12, 9), fill=c)
    elif glyph == 'fist':
        # 巨き拳(2026-11-26): 握った拳と前腕。指の節を暗い線で
        d.rectangle((4, 3, 12, 10), fill=c); d.rectangle((6, 10, 10, 14), fill=c)
        for x in (6, 8, 10):
            d.line((x, 3, x, 6), fill=O + (255,))
        d.line((4, 7, 12, 7), fill=O + (255,)); d.rectangle((2, 5, 4, 9), fill=c)
    elif glyph == 'star':
        d.polygon([(8, 1), (9, 6), (14, 4), (10, 8), (14, 12), (9, 10), (8, 15), (7, 10), (2, 12), (6, 8), (2, 4), (7, 6)], fill=c)
    return im

# 武器軌跡(Epic Fight の見た目の設定 assets/mmmo/item_skins/<アイテム>.json の trail)。帯を出す時刻は動きの側(tools/gen_player_motions.py)。
# 根元と先端は Tool_R の骨からの位置(-Z が刃の向き)。16×16 の手持ちの剣なので、Epic Fight のバニラの剣と同じ長さ。
# 色は属性なしの淡い白(属性の色分けは属性のある武器が入る時に足す)。
TRAILS = {
    'sword': {'color': [230, 238, 255], 'begin_pos': [0.0, 0.0, -0.2], 'end_pos': [0.0, 0.2, -1.8], 'lifetime': 4, 'interpolations': 5,
              'texture_path': 'epicfight:textures/particle/swing_trail.png', 'particle_type': 'epicfight:swing_trail'},
    # 短剣: 根元と先端は Epic Fight の短剣(iron_dagger)の値
    'dagger': {'color': [230, 238, 255], 'begin_pos': [0.0, 0.0, -0.2], 'end_pos': [0.0, 0.1, -1.0], 'lifetime': 4, 'interpolations': 4,
               'texture_path': 'epicfight:textures/particle/swing_trail.png', 'particle_type': 'epicfight:swing_trail'},
    # 槍: 根元と先端は Epic Fight の槍(iron_spear)の値。帯は穂先の側だけ
    'spear': {'color': [230, 238, 255], 'begin_pos': [0.0, 0.2, -0.9], 'end_pos': [0.0, 0.25, -2.0], 'lifetime': 6, 'interpolations': 4,
              'texture_path': 'epicfight:textures/particle/swing_trail.png', 'particle_type': 'epicfight:swing_trail'},
}

# 手に持った時の大きさ(微調整)。剣は当たり判定が Epic Fight の長剣の形(長さ 1.7)なので、見た目も Epic Fight の長剣(epicfight:item/longsword)の
# 手持ちの向きと大きさ(1.5 倍)に揃える。軌跡(上の TRAILS)の根元と先端も Epic Fight の長剣の値。ここに無い物は item/handheld のまま。
DISPLAYS = {
    'sword': {
        'thirdperson_righthand': {'rotation': [0, -90, 45], 'translation': [0, 8.0, 2.0], 'scale': [1.5, 1.5, 1]},
        'thirdperson_lefthand': {'rotation': [0, 90, -45], 'translation': [0, 8.0, 2.0], 'scale': [1.5, 1.5, 1]},
        'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [1.5, 1.5, 1]},
        'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [1.13, 3.2, 1.13], 'scale': [1.5, 1.5, 1]},
    },
    # 槍: Epic Fight の槍(epicfight:item/spear)の手持ちの向きと大きさ(2.5 倍)
    'spear': {
        'thirdperson_righthand': {'rotation': [0, -90, 35], 'translation': [0.0, 2, 1.5], 'scale': [2.5, 2.5, 1.0]},
        'thirdperson_lefthand': {'rotation': [0, 90, -35], 'translation': [0.0, 2, 0.3], 'scale': [1.5, 1.5, 1.0]},
        'firstperson_righthand': {'rotation': [50, 90, 0], 'translation': [2, 2.5, 0], 'scale': [1.0, 1.0, 0.7]},
        'firstperson_lefthand': {'rotation': [45, -90, 0], 'translation': [2, 2.5, 0], 'scale': [1.0, 1.0, 0.7]},
        'fixed': {'rotation': [0, 0, 90], 'translation': [0, 0, 0], 'scale': [1.1, 1.1, 1.0]},
    },
    # 短剣: Epic Fight の短剣(epicfight:item/dagger)の手持ちの向きと大きさ(1 倍)
    'dagger': {
        'thirdperson_righthand': {'rotation': [0, -90, 45], 'translation': [0.0, 2, 0.3], 'scale': [1, 1, 1.0]},
        'thirdperson_lefthand': {'rotation': [0, 90, -45], 'translation': [0.0, 2, 0.3], 'scale': [1, 1, 1.0]},
        'firstperson_righthand': {'rotation': [50, 90, 0], 'translation': [2, 2.5, 0], 'scale': [1.0, 1.0, 0.7]},
        'firstperson_lefthand': {'rotation': [45, -90, 0], 'translation': [2, 2.5, 0], 'scale': [1.0, 1.0, 0.7]},
        'fixed': {'rotation': [0, 0, 90], 'translation': [0, 0, 0]},
    },
    # 杖: 動きが Epic Fight の長剣なので、長剣(epicfight:item/longsword)の手持ちの向きと大きさ(1.5 倍)に揃える
    'staff': {
        'thirdperson_righthand': {'rotation': [0, -90, 45], 'translation': [0, 8.0, 2.0], 'scale': [1.5, 1.5, 1]},
        'thirdperson_lefthand': {'rotation': [0, 90, -45], 'translation': [0, 8.0, 2.0], 'scale': [1.5, 1.5, 1]},
        'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [1.5, 1.5, 1]},
        'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [1.13, 3.2, 1.13], 'scale': [1.5, 1.5, 1]},
    },
    # 弓: Epic Fight は弓をバニラの弓の見た目のまま使うので、バニラの弓(minecraft:item/bow)の手持ちの向きと大きさ
    'bow': {
        'thirdperson_righthand': {'rotation': [-80, 260, -40], 'translation': [-1, -2, 2.5], 'scale': [1, 1, 1]},
        'thirdperson_lefthand': {'rotation': [-80, -280, 40], 'translation': [-1, -2, 2.5], 'scale': [1, 1, 1]},
        'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68, 0.68, 0.68]},
        'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68, 0.68, 0.68]},
    },
}


# 見た目の借り物(依頼者の決定 2026-11-13): レア度(mmmo:rarity = 番号 ÷ 10)で、剣・槍・短剣は Epic Fight の武器、杖は Iron's Spells の杖、
# 防具はバニラの防具のモデルを指す(絵は写さない。client/GearModels)。0 の行が常に当たるので、上の自作の絵は使われない。
def _by_rarity(models):
    return [({'mmmo:rarity': i / 10}, m) for i, m in enumerate(models)]


_EF_TIERS = ('iron', 'golden', 'diamond', 'netherite')
OVERRIDES['sword'] = _by_rarity(['epicfight:item/%s_longsword' % t for t in _EF_TIERS])
OVERRIDES['spear'] = _by_rarity(['epicfight:item/%s_spear' % t for t in _EF_TIERS])
OVERRIDES['dagger'] = _by_rarity(['epicfight:item/%s_dagger' % t for t in _EF_TIERS])
OVERRIDES['staff'] = _by_rarity(['irons_spellbooks:item/' + m for m in ('graybeard_staff', 'artificer_cane', 'ice_staff', 'blood_staff', 'staff_of_the_nines')])
# デザリアの武具型の武器: Simply Swords の固有武器(依頼者の決定 2026-11-14)。DesariaLooks.ARMS_POOLS と同じ並び。性質 mmmo:desaria = 番号 + 1 ÷ 100
DESARIA_ARMS = {
    'sword': ['emberblade', 'harbinger', 'stormbringer', 'sunfire', 'shadowsting', 'waxweaver', 'twisted_blade', 'watcher_claymore'],
    'spear': ['gloampiercer', 'wickpiercer', 'stormscale', 'ionbound_stormscale', 'soulpyre'],
    'dagger': ['emberlash', 'wraithfang', 'wraithmaw', 'soulstealer', 'bloodwake'],
}
for _kind, _pool in DESARIA_ARMS.items():
    OVERRIDES[_kind] = OVERRIDES[_kind] + [({'mmmo:desaria': (_i + 1) / 100}, 'simplyswords:item/' + _n) for _i, _n in enumerate(_pool)]
# 杖は Iron's Spells の杖を願いの系統で(依頼者の決定 2026-11-14)。DesariaLooks.STAFF_BY_WISH と同じ並び(Wish の並び)
DESARIA_STAFFS = ['pyrium_staff', 'blood_staff', 'ice_staff', 'hither_thither_wand', 'graybeard_staff', 'artificer_cane', 'staff_of_the_nines', 'lightning_rod']
OVERRIDES['staff'] = OVERRIDES['staff'] + [({'mmmo:desaria': (_i + 1) / 100}, 'irons_spellbooks:item/' + _n) for _i, _n in enumerate(DESARIA_STAFFS)]
_ARMOR_LOOKS = ('leather', 'chainmail', 'iron', 'diamond', 'netherite')  # GearArmorItem.LOOKS と同じ並び
for _item, _piece in (('helm', 'helmet'), ('armor', 'chestplate'), ('greaves', 'leggings'), ('boots', 'boots')):
    OVERRIDES[_item] = _by_rarity(['minecraft:item/%s_%s' % (m, _piece) for m in _ARMOR_LOOKS])


def main():
    os.makedirs(PREVIEW, exist_ok=True)
    for sub in ('textures/item', 'models/item'):
        os.makedirs(os.path.join(ASSETS, sub), exist_ok=True)
    sheet = Image.new('RGBA', (16 * 8 * len(ITEMS), 16 * 8), (40, 42, 54, 255))
    for i, (name, (rows, palette, parent)) in enumerate(ITEMS.items()):
        assert len(rows) == 16 and all(len(r) == 16 for r in rows), name + ': 16×16 にする'
        path = os.path.join(ASSETS, 'textures/item', name + '.png')
        pixel_icon.save(path, rows, palette)
        # 弓は手に持つ時は立体(tools/gen_bow.py)。この絵は持ち物の欄などの bow_icon
        with open(os.path.join(ASSETS, 'models/item', name + ('_icon' if name == 'bow' else '') + '.json'), 'w', encoding='utf-8') as f:
            model = {'parent': parent, 'textures': {'layer0': 'mmmo:item/' + name}}
            if name in DISPLAYS:
                model['display'] = DISPLAYS[name]
            if name in OVERRIDES:
                model['overrides'] = [{'predicate': pred, 'model': target} for pred, target in OVERRIDES[name]]
            json.dump(model, f, indent=2)
            f.write('\n')
        big = Image.open(path).resize((128, 128), Image.NEAREST)
        sheet.paste(big, (i * 128, 0), big)
        print(name)
    os.makedirs(os.path.join(ASSETS, 'textures/mob_effect'), exist_ok=True)
    for name, (rows, palette) in EFFECTS.items():
        assert len(rows) == 16 and all(len(r) == 16 for r in rows), name + ': 16×16 にする'
        pixel_icon.save(os.path.join(ASSETS, 'textures/mob_effect', name + '.png'), rows, palette)
        print('effect', name)
    os.makedirs(os.path.join(ASSETS, 'textures/gui/stance'), exist_ok=True)
    for name, (rows, palette) in STANCES.items():
        assert len(rows) == 16 and all(len(r) == 16 for r in rows), name + ': 16×16 にする'
        pixel_icon.save(os.path.join(ASSETS, 'textures/gui/stance', name + '.png'), rows, palette)
        print('stance', name)
    os.makedirs(os.path.join(ASSETS, 'textures/gui/skill'), exist_ok=True)
    sk = Image.new('RGBA', (16 * 8 * len(SKILLS), 16 * 8), (40, 42, 54, 255))
    for i, (name, (glyph, base)) in enumerate(SKILLS.items()):
        im = skill_icon(glyph, base)
        im.save(os.path.join(ASSETS, 'textures/gui/skill', name + '.png'))
        big = im.resize((128, 128), Image.NEAREST)
        sk.paste(big, (i * 128, 0), big)
        print('skill', name)
    sk.save(os.path.join(PREVIEW, 'skills.png'))
    # 2026-11-26: スキルの印は中身ごとの絵(tools/gen_skill_icons.py)。上の札の印のうち、そちらに有る物は描き直す
    import gen_skill_icons
    gen_skill_icons.main()
    for name in SPAWN_EGGS:
        with open(os.path.join(ASSETS, 'models/item', name + '_spawn_egg.json'), 'w', encoding='utf-8') as f:
            json.dump({'parent': 'minecraft:item/template_spawn_egg'}, f, indent=2)
            f.write('\n')
    os.makedirs(os.path.join(ASSETS, 'item_skins'), exist_ok=True)
    for name, trail in TRAILS.items():
        assert name in ITEMS, name + ': 軌跡を付ける武器が ITEMS に無い'
        with open(os.path.join(ASSETS, 'item_skins', name + '.json'), 'w', encoding='utf-8') as f:
            json.dump({'trail': trail}, f, indent=2)
            f.write('\n')
        print('trail', name)
    sheet.save(os.path.join(PREVIEW, 'items.png'))
    print(os.path.join(PREVIEW, 'items.png'))
    import gen_bow
    gen_bow.main(DISPLAYS['bow'])
    import gen_gear3d   # 武器と防具の立体の見た目の切替を書き直す(上の overrides を置き換える)
    gen_gear3d.apply_models()


if __name__ == '__main__':
    main()
    # 書いたアイテムの絵を手順どおりに塗り直す(tools/item_paint.py。2026-11-17)
    import item_paint
    item_paint.main([])
