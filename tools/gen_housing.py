"""家の家具と建材(依頼者の決定 2026-11-16: 家の中だけ自由に置く・壊す)の店・タグ・文を 1 か所から書く。python3 tools/gen_housing.py

書く物:
  data/mmmo/rpg/shops/house_<種類>.json   不動産屋クララの家具屋(木の家具 4 種・小物・建材)
  data/mmmo/tags/item/house_decor.json     家具屋で売る物(economy/ShopDef.Entry.DECOR。値段は Baseline.decorPrice)
  data/mmmo/tags/item/house_bulk.json      建材(16 個ずつ売る)
  assets/mmmo/lang/ja_jp.json              店の名前と家の文
クララの会話(家具屋への入口)とわが家の会話は tools/gen_story.py。
"""
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
DATA = os.path.join(ROOT, 'src/main/resources/data/mmmo')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')

# 木の家具(Handcrafted)。値段の段(1〜5)
WOOD_FURNITURE = [('chair', 2), ('table', 2), ('side_table', 2), ('bench', 2), ('dining_bench', 2), ('couch', 4), ('desk', 3),
                  ('drawer', 3), ('nightstand', 2), ('cupboard', 3), ('shelf', 2), ('counter', 3), ('fancy_bed', 5),
                  ('pillar_trim', 1), ('corner_trim', 1)]
WOODS = [('oak', 'オーク'), ('spruce', 'トウヒ'), ('dark_oak', 'ダークオーク'), ('cherry', 'サクラ')]

# 小物(Handcrafted とバニラ)
GOODS = [('handcrafted:white_cushion', 1), ('handcrafted:red_cushion', 1), ('handcrafted:blue_cushion', 1), ('handcrafted:green_cushion', 1),
         ('handcrafted:white_sheet', 1), ('handcrafted:red_sheet', 1), ('handcrafted:blue_sheet', 1),
         ('handcrafted:wood_crockery_combo', 1), ('handcrafted:white_crockery_combo', 1), ('handcrafted:terracotta_crockery_combo', 1),
         ('handcrafted:wood_cup', 1), ('handcrafted:white_plate', 1), ('handcrafted:berry_jam_jar', 1), ('handcrafted:stackable_book', 1),
         ('handcrafted:terracotta_medium_pot', 2), ('handcrafted:white_glazed_wide_pot', 2), ('handcrafted:blue_glazed_thin_pot', 2),
         ('handcrafted:golden_medium_pot', 3), ('handcrafted:fancy_painting', 4), ('handcrafted:oven', 4), ('handcrafted:kitchen_hood', 3),
         ('mmmo:trophy_shelf', 3), ('mmmo:mailbox', 2), ('mmmo:loadout_stand', 4), ('mmmo:herb_planter', 3),
         ('mmmo:home_smith_station', 5), ('mmmo:home_alchemy_station', 5), ('mmmo:home_cooking_station', 5), ('mmmo:home_jewel_station', 5),
         ('minecraft:lantern', 1), ('minecraft:soul_lantern', 1), ('minecraft:candle', 1), ('minecraft:white_candle', 1),
         ('minecraft:flower_pot', 1), ('minecraft:poppy', 1), ('minecraft:dandelion', 1), ('minecraft:blue_orchid', 1), ('minecraft:allium', 1),
         ('minecraft:fern', 1), ('minecraft:painting', 2), ('minecraft:bookshelf', 2), ('minecraft:white_banner', 2), ('minecraft:red_banner', 2)]

# 建材(16 個ずつ。床・壁紙・敷物)
BUILD = [('minecraft:oak_planks', 1), ('minecraft:spruce_planks', 1), ('minecraft:birch_planks', 1), ('minecraft:dark_oak_planks', 1),
         ('minecraft:cherry_planks', 1), ('minecraft:mangrove_planks', 1), ('minecraft:oak_slab', 1), ('minecraft:spruce_slab', 1),
         ('minecraft:oak_stairs', 1), ('minecraft:spruce_stairs', 1),
         ('minecraft:stone_bricks', 1), ('minecraft:bricks', 2), ('minecraft:polished_andesite', 1), ('minecraft:smooth_stone', 1),
         ('minecraft:quartz_block', 2), ('minecraft:polished_deepslate', 2), ('minecraft:mud_bricks', 1),
         ('minecraft:white_wool', 1), ('minecraft:red_wool', 1), ('minecraft:blue_wool', 1), ('minecraft:green_wool', 1),
         ('minecraft:white_carpet', 1), ('minecraft:red_carpet', 1), ('minecraft:blue_carpet', 1), ('minecraft:green_carpet', 1),
         ('minecraft:brown_carpet', 1), ('minecraft:black_carpet', 1),
         ('minecraft:white_terracotta', 1), ('minecraft:light_gray_terracotta', 1), ('minecraft:glass', 1), ('minecraft:glass_pane', 1)]

SHOPS = {'house_wood_' + w: ('クララの家具屋(%s)' % name, [('handcrafted:%s_%s' % (w, t), g) for t, g in WOOD_FURNITURE]) for w, name in WOODS}
SHOPS['house_goods'] = ('クララの家具屋(小物)', GOODS)
SHOPS['house_build'] = ('クララの家具屋(建材)', BUILD)

TEXT = {
    'mmmo.estate.invited': '%s を招いた。扉を開けられる。',
    'mmmo.estate.invited_you': '%s が %s に招いてくれた。扉を開けられる。',
    'mmmo.estate.guests_full': '招けるのは %s 人まで。',
    'mmmo.estate.nobody_near': 'そばに招ける人がいない。',
    'mmmo.estate.no_guests': '招いた人はいない。',
    'mmmo.estate.guest': '招いた人: %s',
    'mmmo.estate.uninvited': '招いた人を全部外した。',
}


def dump(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')


# 大都市の売り家の名前(economy/CityHouses。各都市 3 軒、広い順)
CITY_NAMES = {'milfen': '交易都市ミルフェン', 'silvara': '樹海の都シルヴァラ', 'calmard': '砂の都カルマード', 'glacion': '山麓の都グラシオン',
              'frosvale': '寒冷の都フロスヴェイル', 'noctia': '霧の都ノクティア'}
for _c, _n in CITY_NAMES.items():
    for _k, _s in enumerate(('大', '中', '小')):
        TEXT['mmmo.estate.house.%s_%d' % (_c, _k + 1)] = '%sの家(%s)' % (_n, _s)


def main():
    with open(LANG, encoding='utf-8') as f:
        lang = json.load(f)
    decor, bulk = [], []
    for sid, (name, items) in SHOPS.items():
        dump(os.path.join(DATA, 'rpg/shops', sid + '.json'),
             {'items': [{'item': i, 'level': g} for i, g in items], 'sell': False, 'repair': False, 'enhance': False})
        lang['shop.mmmo.' + sid] = name
        for i, _ in items:
            decor.append(i)
            if sid == 'house_build':
                bulk.append(i)
    dump(os.path.join(DATA, 'tags/item/house_decor.json'), {'replace': False, 'values': decor})
    dump(os.path.join(DATA, 'tags/item/house_bulk.json'), {'replace': False, 'values': bulk})
    lang.update(TEXT)
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('shops', len(SHOPS), 'decor', len(decor))


if __name__ == '__main__':
    main()
