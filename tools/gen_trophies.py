"""記念品と飾り台(trophy/Trophies・TrophyShelfBlock。依頼者の決定 2026-11-16)の絵・モデル・文を 1 か所から書く。python3 tools/gen_trophies.py

書く物:
  assets/mmmo/textures/item/trophy_<id>.png       記念品の絵(16×16)
  assets/mmmo/models/item/trophy_<id>.json
  assets/mmmo/blockstates/trophy_shelf.json        飾り台(向き 4)
  assets/mmmo/models/block/trophy_shelf.json       飾り台の形(バニラの絵: ダークオークの板・赤い羊毛・金)
  assets/mmmo/models/item/trophy_shelf.json
  data/mmmo/loot_table/blocks/trophy_shelf.json    壊すと自分が落ちる
  assets/mmmo/lang/ja_jp.json
確認は tools/preview/trophies.png(git に入れない)。飾り台はクララの家具屋(小物)で売る(tools/gen_housing.py)。
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ipix  # noqa: E402
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
DATA = os.path.join(ROOT, 'src/main/resources/data/mmmo')
LANG = os.path.join(ASSETS, 'lang/ja_jp.json')
PREVIEW = os.path.join(ROOT, 'tools/preview')

# id → (名前, 説明, 形, 主の色, 飾りの色)。並びは Trophies.ALL と同じ
TROPHIES = {
    'card_master': ('賭場の覇者の札', 'カードの卓の相手すべてに勝った証。', 'card', 'e8d8a8', 'c03030'),
    'arena_ten': ('闘技場の十連覇の盾', '闘技場で 10 連勝した証。', 'shield', 'c0c8d0', 'd0a040'),
    'dungeon_all': ('迷宮踏破の杯', 'すべてのダンジョンを制覇した証。', 'cup', 'e0b040', '8060c0'),
    'secret_all': ('秘密の探求者の鍵', '隠された依頼をすべて終えた証。', 'key', 'd0a040', '40a0a0'),
    'mount_max': ('風の騎手の蹄鉄', '騎獣を最大まで育てた証。', 'shoe', 'b8b8c0', '60c060'),
    # 釣り(2026-11-17): 地域の魚を主まで全部釣った証。地域の色の魚拓
    'fish_riefe': ('リーフェの魚拓', 'リーフェ平原の魚を、主まで全部釣った証。', 'fish', 'e8e0c8', '50a0d0'),
    'fish_elda': ('エルダの魚拓', 'エルダ大森林の魚を、主まで全部釣った証。', 'fish', 'e8e0c8', '50a050'),
    'fish_calm': ('カルムの魚拓', 'カルム荒野の魚を、主まで全部釣った証。', 'fish', 'e8e0c8', 'd09040'),
    'fish_glacie': ('グラシエの魚拓', 'グラシエ山脈の魚を、主まで全部釣った証。', 'fish', 'e8e0c8', '80c8e8'),
    'fish_nocte': ('ノクトの魚拓', 'ノクト湿地の魚を、主まで全部釣った証。', 'fish', 'e8e0c8', '8060a0'),
    # 灰都の最後のボス(2026-11-30): 灰に沈む王を倒した証。灰をかぶった王冠と、燃え残った願いの火の宝石
    'ash_king': ('灰の王冠', '灰に沈む王を鎮め、灰都に静けさを戻した証。', 'crown', 'c8a050', 'ff8a3c'),
}

SHAPES = {
    'card': ["aaaaaaa",
             "abbbbba",
             "ab.c.ba",
             "abcccba",
             "ab.c.ba",
             "abbcbba",
             "abbbbba",
             "aaaaaaa"],
    'shield': ["aaaaaaaaa",
               "abbbcbbba",
               "abbbcbbba",
               "accccccca",
               "abbbcbbba",
               ".abbcbba.",
               "..abcba..",
               "...aca...",
               "....a...."],
    'cup': ["aaaaaaaaa",
            "abbbcbbba",
            "caabbbaac",
            "c.abbba.c",
            ".caabaac.",
            "...aba...",
            "...aaa...",
            "..aaaaa..",
            ".accccca."],
    'key': ["..aaa......",
            ".abbba.....",
            "ab.c.ba....",
            "abc.cbaaaaa",
            "ab.c.bbbbba",
            ".abbba.a.a.",
            "..aaa..a.a."],
    'fish': ["aaaaaaaaaaa",
             "abbbbbbbbba",
             "ab..ccc...a",
             "abcccccc.ca",
             "abcbcccccca",
             "abcccccc.ca",
             "ab..ccc...a",
             "abbbbbbbbba",
             "aaaaaaaaaaa"],
    'crown': ["a...a...a",
              "aa.aaa.aa",
              "abaabaaba",
              "abbbbbbba",
              "abcbcbcba",
              "abbbbbbba",
              "aaaaaaaaa"],
    'shoe': ["..aaaaa..",
             ".abbbbba.",
             "abc...cba",
             "ab.....ba",
             "abc...cba",
             "ab.....ba",
             "abc...cba",
             "aa.....aa"],
}


def sprite(shape, main, accent):
    grid = '\n'.join(r for r in SHAPES[shape])
    mapping = {'a': (ipix.ramp(main), 'flat', -0.8), 'b': (ipix.ramp(main), 'flat', 0.8), 'c': (ipix.ramp(accent), 'flat', 0.5)}
    return ipix.sprite(grid, mapping, seed=len(shape), fill=13)


def dump(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')


def shelf():
    plank, wool, gold = 'minecraft:block/dark_oak_planks', 'minecraft:block/red_wool', 'minecraft:block/gold_block'
    faces = lambda t: {d: {'texture': t} for d in ('north', 'south', 'east', 'west', 'up', 'down')}  # noqa: E731
    model = {
        'parent': 'minecraft:block/block',
        'textures': {'plank': plank, 'wool': wool, 'gold': gold, 'particle': plank},
        'elements': [
            {'from': [0, 0, 3], 'to': [16, 2, 13], 'faces': faces('#plank')},          # 台座
            {'from': [1, 2, 4], 'to': [15, 8, 12], 'faces': faces('#plank')},          # 胴
            {'from': [0, 8, 3], 'to': [16, 9, 13], 'faces': faces('#plank')},          # 天板
            {'from': [0.5, 9, 3.5], 'to': [15.5, 10, 12.5], 'faces': faces('#wool')},  # 敷布
            {'from': [6, 4, 3.8], 'to': [10, 6, 4], 'faces': faces('#gold')},          # 正面の飾り
        ],
    }
    dump(os.path.join(ASSETS, 'models/block/trophy_shelf.json'), model)
    dump(os.path.join(ASSETS, 'models/item/trophy_shelf.json'), {'parent': 'mmmo:block/trophy_shelf'})
    rot = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
    dump(os.path.join(ASSETS, 'blockstates/trophy_shelf.json'),
         {'variants': {'facing=%s' % f: ({'model': 'mmmo:block/trophy_shelf', 'y': r} if r else {'model': 'mmmo:block/trophy_shelf'}) for f, r in rot.items()}})
    dump(os.path.join(DATA, 'loot_table/blocks/trophy_shelf.json'),
         {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'mmmo:trophy_shelf'}],
                                                'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})


def main():
    with open(LANG, encoding='utf-8') as f:
        lang = json.load(f)
    from PIL import Image
    os.makedirs(PREVIEW, exist_ok=True)
    sheet = Image.new('RGBA', (len(TROPHIES) * 72, 72), (40, 40, 48, 255))
    for k, (tid, (name, desc, shape, main_c, acc)) in enumerate(TROPHIES.items()):
        img = sprite(shape, main_c, acc)
        img.save(os.path.join(ASSETS, 'textures/item', 'trophy_%s.png' % tid))
        dump(os.path.join(ASSETS, 'models/item', 'trophy_%s.json' % tid), {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mmmo:item/trophy_' + tid}})
        lang['item.mmmo.trophy_' + tid] = name
        lang['item.mmmo.trophy_%s.desc' % tid] = desc
        big = img.resize((64, 64), Image.NEAREST)
        sheet.paste(big, (k * 72 + 4, 4), big)
    sheet.save(os.path.join(PREVIEW, 'trophies.png'))
    shelf()
    lang['block.mmmo.trophy_shelf'] = '記念品の飾り台'
    lang.update({
        'mmmo.trophy.earned': '記念品「%s」を手に入れた!家の飾り台に飾れる。',
        'mmmo.trophy.owner': '%s の記念品',
        'mmmo.trophy.hint': '家の飾り台に持って右クリックで飾る',
        'mmmo.trophy.shelf_full': '飾り台はいっぱい(手を空にして右クリックで取る)。',
    })
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('trophies', len(TROPHIES))


if __name__ == '__main__':
    main()
    # 書いたアイテムの絵を手順どおりに塗り直す(tools/item_paint.py。2026-11-17)
    import item_paint
    item_paint.main([])
