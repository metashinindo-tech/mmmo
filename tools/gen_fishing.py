"""釣り(依頼者の決定 2026-11-17: Tide 2 と Stardew Fishing を任意の MOD として入れ、データだけで繋ぐ)。

書く物:
  data/mmmo/fishing/fish/<地域>/<魚>.json     Tide 2 の魚の出方(この世界 mmmo:world の地域の生物群系だけ。親 = Tide の魚)
  data/mmmo/fishing/loot/crate_<地域>.json    Tide 2 の釣りの落とし物(釣りの木箱)
  data/mmmo/loot_table/gameplay/fishing/crate_<地域>.json   木箱(mmmo:fishing_crate、地域は custom_data の region)
  data/mmmo/rpg/fishing/<地域>.json           地域の魚・珍しい魚・主・木箱の素材・レベル(fishing/Fishing が読む)
  data/mmmo/rpg/shops/fisher_tackle_<地域>.json  地域の漁師の釣具の店(Hands-On Fishing と Tide の部品・本作の浮き。2026-12-13)
  data/handson_fishing/tags/item/floats.json  本作の浮きを Hands-On の竿の浮きの枠に付けられるようにする札
  assets/mmmo/textures/item/fishing_crate.png・本作の浮きの絵と模型、言語

魚の形(大きさ・速さ・強さ・動き・図鑑の文)は Tide の jar から写す(--tide-jar。既定 /tmp/fishjars/tide-neoforge-1.21.1-2.1.jar)。
jar が無い時は魚の出方を書かずに飛ばす(書いた物は git に入っている)。
数は私の判断の初期値。
"""
import json
import os
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RES = os.path.join(ROOT, 'src/main/resources')
DATA = os.path.join(RES, 'data/mmmo')
RPG = os.path.join(DATA, 'rpg')
ASSETS = os.path.join(RES, 'assets/mmmo')
LANG = os.path.join(ASSETS, 'lang/ja_jp.json')
TIDE_JAR = '/tmp/fishjars/tide-neoforge-1.21.1-2.1.jar'

# 地域 → (生物群系, 木箱のレベル, 段)。段 = 珍しい魚に要る運(釣りの Lv10 ごとに運 +1)
REGIONS = {
    'riefe': ('riefe_plains', 5, 0),
    'elda': ('elda_forest', 15, 1),
    'calm': ('calm_wastes', 25, 2),
    'glacie': ('glacie_mountains', 35, 3),
    'nocte': ('nocte_marsh', 45, 4),
}

# 地域の魚(Tide の魚。名前は Tide の文)。common = よく釣れる、rare = 運が段以上で釣れる
FISH = {
    'riefe': dict(common=['bluegill', 'yellow_perch', 'carp', 'largemouth_bass', 'white_crappie', 'mackerel'], rare=['flounder', 'pike']),
    'elda': dict(common=['brook_trout', 'smallmouth_bass', 'black_crappie', 'guppy', 'walleye'], rare=['blossom_bass', 'spore_stalker', 'sturgeon']),
    'calm': dict(common=['catfish', 'gilded_minnow', 'iron_tetra', 'dripstone_darter', 'deep_grouper'], rare=['mirage_catfish', 'sand_tiger_shark']),
    'glacie': dict(common=['rainbow_trout', 'crystal_shrimp', 'lapis_lanternfish', 'ocean_perch', 'glowfish', 'cave_eel'], rare=['frostbite_flounder', 'crystalline_carp']),
    'nocte': dict(common=['cave_crawler', 'shadow_snapper', 'abyss_angler', 'anglerfish', 'bedrock_tetra'], rare=['slimy_salmon', 'luminescent_jellyfish', 'chasm_eel']),
}

NIGHT = {'type': 'tide:time_of_day', 'ranges': [{'min': 13000, 'max': 23000}]}
MORNING = {'type': 'tide:time_of_day', 'ranges': [{'min': 23000, 'max': 24000}, {'min': 0, 'max': 5000}]}   # 朝 5 時〜11 時
RAIN = {'type': 'tide:weather', 'types': ['rain', 'storm']}
RAIN_OR_NIGHT = {'type': 'tide:either', 'a': RAIN, 'b': NIGHT}

# 主の魚(地域に 1 匹。時刻・天気の条件。カイの依頼の話が手がかり)
# 条件を緩めた(依頼者の指示 2026-12-13「出る条件ちょっと厳しい魚いるから直して」): 前は 雨・夜明けの 2 時間・満月の前後の夜・雨の夜、運が段 + 1 以上
# 主は自作の魚(依頼者の決定 2026-12-13「五体自作」。fishing/LordFish、形は tools/gen_mobs.py の lord_*)。前は Tide の魚(OLD_LORDS)
LORDS = {
    'riefe': ('lord_moon_eye', [NIGHT], '夜'),
    'elda': ('lord_moss_ancient', [RAIN_OR_NIGHT], '雨か夜'),
    'calm': ('lord_glass_spring', [MORNING], '朝(5 時〜11 時)'),
    'glacie': ('lord_star_ice', [NIGHT], '夜'),
    'nocte': ('lord_silt_ancient', [RAIN_OR_NIGHT], '雨か夜'),
}
OLD_LORDS = {'riefe': 'mooneye', 'elda': 'arapaima', 'calm': 'devils_hole_pupfish', 'glacie': 'uranias_pisces', 'nocte': 'coelacanth'}
# 主の魚の名前・説明・図鑑の文・重さ(ポンド。Hands-On Fishing の FishTraits)・体長(倍率 1 のブロック = fishing/LordFish.Kind の幅 + 0.1)。
# 重さ → 力: 6〜25 = 3、25〜100 = 4、100〜 = 5。体長 6 ブロック以上は怪物級の力 6。Hands-On は重さで 0.6〜1.8 倍に描く(一番軽い重さが一番重い重さの半分以下なら 0.6 倍から)。
# 一番軽い重さが Hands-On の釣り人のレベルの壁(レベル 1〜2 は 15 未満、3〜4 は 40 未満だけが寄る)を越えないようにした: リーフェ 14・エルダ 30。
# ノクトは一番軽い時も 6 ブロック以上(重さの下限 = 上限の 0.75 で 1.0 倍から)。数値は私の判断の初期値。
LORD_FISH = {
    'lord_moon_eye': ('月眼の大魚', '額に満月の水晶、背に三日月の刃。月光で水辺の物を引き寄せる。',
                      '月ばかり見上げていた魚の額に、満月が水晶になって生えたという。月見の池の祠に祀られる主。', 14.0, 24.0, 1.67),
    'lord_moss_ancient': ('苔鎧の古魚', '樹皮の鱗に苔が重なり、背に若木が根を張る。水底から根の棘を突き上げる。',
                          '沈んだ大木と一緒に淵の底で眠り続けた古い魚。鱗の鎧は樹皮に置き換わり、背の若木は年ごとに伸びる。', 30.0, 96.0, 2.22),
    'lord_glass_spring': ('涸れ泉の主', 'ガラスの体の中を砂が流れる。割れたガラスの鰭を飛ばし、熱の泡を吹く。',
                          '泉が涸れていく間に、熱い砂に焼かれて砂漠のガラスになった小さな魚の成れの果て。体の砂は泉の残りの時だという。', 150.0, 400.0, 2.78),
    'lord_star_ice': ('星氷の主', '背と肩から氷の結晶が生え、鱗に星座が光る。氷柱を降らせ、水面を凍らせる。',
                      '湖に落ちた星を呑んだ魚。星の冷たさが体を食い破って結晶になった。釣った者に幸運を運ぶという。', 200.0, 520.0, 3.28),
    'lord_silt_ancient': ('澱の古魚', '化石の骨の板と泥の鎧。体の穴に鬼火が棲む。大渦で引き寄せ、暗がりでは鬼火だけが見える。',
                          '沼の澱の底で化石になりかけたまま生きている古い魚。白い斑だった所が朽ちて穴になり、沼の鬼火が棲みついた。', 900.0, 1200.0, 6.0),
}
# 主の技(目録と図鑑の文。fishing/LordFish.Kind の技と同じ。後 = 掛けて 40 秒から)
LORD_SKILLS = {
    'lord_moon_eye': '跳ねて体当たり(水しぶきで目くらまし)・月光の渦(水辺へ引く)・後: 小魚の群れ',
    'lord_moss_ancient': '水底から根の棘・跳ねて体当たり・後: 毒の小魚',
    'lord_glass_spring': 'ガラスの鰭を飛ばす・熱の泡(蒸気と火)・後: 蜃気楼(偽の魚影 2 つ。本物も影になる)',
    'lord_star_ice': '氷柱を降らせる・水面を凍らせて足止め・後: 暗くなり結晶だけ光る',
    'lord_silt_ancient': '大渦で引き寄せ・大きな体当たり・沼の小魚の群れ・後: 暗くなり鬼火だけ見える',
}
# 珍しい魚に要る運(釣りの Lv10 ごとに運 +1、本作の浮きでも上がる)。前は段と同じ(0・1・2・3・4)。依頼者の指示 2026-12-13 で下げた
RARE_LUCK = {'riefe': 0, 'elda': 0, 'calm': 1, 'glacie': 1, 'nocte': 2}

# 木箱の素材(地域の採集の素材)
MATERIALS = {
    'riefe': ['meadow_herb', 'sun_petal', 'oak_timber', 'tree_sap', 'iron_ore', 'quartz_gem'],
    'elda': ['forest_herb', 'bitter_root', 'glow_moss', 'elder_timber', 'heartwood', 'sylvan_ore', 'moss_crystal', 'wild_mushroom'],
    'calm': ['desert_herb', 'palm_timber', 'sunsteel_ore', 'desert_glass', 'old_coin', 'salt_crystal', 'glass_fin'],
    'glacie': ['snow_herb', 'fir_timber', 'frost_ore', 'frost_crystal', 'moss_crystal'],
    'nocte': ['marsh_herb', 'cypress_timber', 'bog_iron_ore', 'mourning_jet'],
}

WEIGHT = {'common': 30.0, 'rare': 8.0, 'lord': 3.0}
CRATE_WEIGHT = 5.0

# 地域の漁師の釣具(依頼者の決定 2026-12-13: 釣りの依頼を受けられる人の店・先の地域ほど強い)。地域 → (店のレベル, 品)。
# 品は ID か (ID, 竿の材)。値段は fishing/Tackle(部位 × 武器の値段)。数値の一覧は docs/notes/p4-fishing.md
TACKLE = {
    'riefe': (5, [('handson_fishing:rod', 'wooden'), 'handson_fishing:wooden_reel', 'handson_fishing:silk_line', 'handson_fishing:bone_hook',
                  'handson_fishing:iron_hook', 'handson_fishing:cork_float', 'handson_fishing:quill_float', 'tide:bait', 'mmmo:straw_float']),
    'elda': (15, [('handson_fishing:rod', 'iron'), ('handson_fishing:rod', 'gold'), 'handson_fishing:copper_reel', 'handson_fishing:braided_line',
                  'tide:copper_line', 'handson_fishing:gold_hook', 'handson_fishing:toadstool_float', 'handson_fishing:copper_spoon', 'tide:lucky_bait',
                  'mmmo:moss_float']),
    'calm': (25, ['handson_fishing:iron_reel', 'tide:iron_line', 'handson_fishing:glow_line', 'tide:iron_bobber', 'handson_fishing:glow_float',
                  'handson_fishing:iron_spoon', 'tide:magnetic_bait', 'mmmo:gold_dust_float']),
    'glacie': (35, [('handson_fishing:rod', 'diamond'), 'handson_fishing:golden_reel', 'tide:diamond_line', 'tide:amethyst_bobber', 'tide:pearl_bobber',
                    'handson_fishing:golden_spoon', 'tide:incandescent_bait', 'mmmo:ice_float']),
    'nocte': (45, ['handson_fishing:prismarine_reel', 'tide:golden_line', 'tide:netherite_bobber', 'tide:heart_bobber', 'tide:abyss_bait', 'mmmo:wisp_float']),
}
# 主の餌と主の池(依頼者の決定 2026-12-13: 主の池で主の餌を付けると、条件の時に主が必ず掛かる。効き目は fishing/LordBait、池は world/FishPonds)
LORD_BAITS = {
    'riefe': ('月の練り餌', (236, 232, 200), (180, 190, 255)),
    'elda': ('雨苔の餌', (96, 150, 80), (150, 210, 255)),
    'calm': ('暁の砂虫', (214, 150, 90), (255, 200, 120)),
    'glacie': ('星屑の餌', (170, 200, 240), (255, 255, 210)),
    'nocte': ('鬼火の餌', (70, 60, 90), (120, 236, 214)),
}
PONDS = {'moonview_pond': '月見の池', 'sunken_wood_pool': '沈み木の淵', 'dry_valley_spring': '涸れ谷の泉', 'starfall_lake': '星落ちの湖', 'silt_marsh': '澱の大沼'}
TACKLE_SHOP_NAME = {'riefe': 'カイの釣具', 'elda': 'ソラの釣具', 'calm': 'タムーズの釣具', 'glacie': 'オッドヴァルの釣具', 'nocte': 'ミオの釣具'}
# 本作の浮き(fishing/Tackle.CHARMS と同じ顔ぶれ): 名前・絵の色(胴の上・胴の下・飾り)
CHARMS = {
    'straw_float': ('麦わらの浮き', (226, 196, 108), (250, 240, 214), (176, 140, 60)),
    'moss_float': ('苔玉の浮き', (88, 140, 64), (232, 236, 214), (52, 96, 40)),
    'gold_dust_float': ('砂金の浮き', (230, 186, 82), (246, 232, 196), (255, 244, 170)),
    'ice_float': ('氷晶の浮き', (150, 214, 236), (236, 248, 252), (210, 244, 255)),
    'wisp_float': ('鬼火の浮き', (54, 50, 74), (190, 200, 210), (120, 236, 214)),
    'coin_float': ('金貨の浮き', (214, 168, 52), (250, 236, 190), (255, 222, 96)),
}

TEXT = {
    'item.mmmo.fishing_crate': '釣りの木箱',
    'item.mmmo.fishing_crate.desc': '使うと開く。中身は釣った地域の素材やお金、まれに珍しい品。',
    'item.mmmo.fishing_crate.region': '%s の水から上がった',
    'mmmo.fishing.level_up': '釣りのレベルが %s になった(運 +%s)',
    'mmmo.fishing.new_fish': '新しい魚: %s(%s %s / %s)',
    'mmmo.fishing.lord': '%s の主、%s を釣り上げた!',
    'mmmo.fishing.record': '%s の自己記録: %s cm',
    'mmmo.fishing.crate_rare': '木箱の底に、珍しい品が眠っていた!',
    'mmmo.fishing.crate_vel': '木箱から %s ヴェルが出てきた',
    'mmmo.fishing.log.title': '釣りの記録',
    'mmmo.fishing.log.level': '釣りのレベル %s(次まで %s)・運 +%s',
    'mmmo.fishing.log.count': '釣った魚 %s / %s',
    'mmmo.fishing.log.lord': '主: %s',
    'mmmo.fishing.log.lord_unknown': '主: ???(%s)',
    'mmmo.fishing.log.fish': '・%s %s',
    'mmmo.fishing.log.fish_unknown': '・???',
    'mmmo.fishing.log.best': '(最大 %s cm)',
    'mmmo.fishing.log.rare': '[珍]',
    'mmmo.fishing.log.rods': '釣具: 地域の漁師の店(カイ・ソラ・タムーズ・オッドヴァル・ミオ)。竿は Hands-On Fishing の竿',
    'mmmo.fishing.log.no_mod': '釣りの MOD(Tide)が入っていない。',
    'mmmo.tackle.luck': '運 +%s',
    'mmmo.tackle.exp': '釣りの経験 +%s%%',
    'mmmo.tackle.crate': '釣るたびに木箱 +%s%%',
    'mmmo.tackle.vel': '木箱のヴェル +%s%%',
    'mmmo.tackle.boss': '主の技で受ける傷 −%s%%',
    'mmmo.tackle.charm.where': 'Hands-On の竿の浮きの枠に付ける(竿の数値は付かない)',
    'mmmo.fishing.hint.lord': '%s の主は、%s に現れるという。',
}
for _r, (_fish, _c, _when) in LORDS.items():
    TEXT['mmmo.fishing.when.' + _r] = _when


def dump(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')


def tide_profiles(jar):
    """Tide の魚の出方(魚の名前 → JSON)。"""
    out = {}
    with zipfile.ZipFile(jar) as z:
        for n in z.namelist():
            if n.startswith('data/tide/fishing/fish/') and n.endswith('.json'):
                d = json.loads(z.read(n))
                out[d['fish'].split(':')[1]] = d
    return out


def place(region, extra):
    biome, _, _ = REGIONS[region]
    return [{'type': 'tide:dimension', 'dimensions': ['mmmo:world']},
            {'type': 'tide:fluid', 'fluid': 'water'},
            {'type': 'tide:found_in', 'biomes': ['mmmo:' + biome]}] + extra


def fish_entry(src, region, kind, extra):
    """Tide の魚を写し、出る所だけをこの世界の地域へ変える(親 = Tide の魚。図鑑の行は Tide の元の項目)。"""
    d = {k: v for k, v in src.items() if k not in ('conditions', 'modifiers', 'bucket', 'selection_weight', 'show_in_journal', 'parent')}
    d['parent'] = src['fish']
    d['show_in_journal'] = False
    d['conditions'] = place(region, extra)
    d['selection_weight'] = WEIGHT[kind]
    return d


def write_fish(profiles):
    base = os.path.join(DATA, 'fishing/fish')
    for region, (_, _, tier) in REGIONS.items():
        for kind in ('common', 'rare'):
            for f in FISH[region][kind]:
                luck = RARE_LUCK[region]
                extra = [{'type': 'tide:luck', 'min': luck}] if kind == 'rare' and luck > 0 else []
                dump(os.path.join(base, region, f + '.json'), fish_entry(profiles[f], region, kind, extra))
        # 主は Tide の出方に入れない(主の池で主の餌を付けた時だけ: fishing/LordBait。2026-12-13)。前の主(Tide の魚)の出方も消す
        old = os.path.join(base, region, OLD_LORDS[region] + '.json')
        if os.path.exists(old):
            os.remove(old)


def write_crates():
    for region, (_, level, _) in REGIONS.items():
        dump(os.path.join(DATA, 'fishing/loot/crate_%s.json' % region),
             {'conditions': place(region, []), 'loot_table': 'mmmo:gameplay/fishing/crate_' + region, 'quality': 1.0, 'weight': CRATE_WEIGHT})
        dump(os.path.join(DATA, 'loot_table/gameplay/fishing/crate_%s.json' % region),
             {'type': 'minecraft:fishing', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'mmmo:fishing_crate', 'functions': [
                 {'function': 'minecraft:set_custom_data', 'tag': '{region:"%s"}' % region}]}]}]})


def write_regions():
    for region, (biome, level, tier) in REGIONS.items():
        dump(os.path.join(RPG, 'fishing', region + '.json'), dict(
            biome='mmmo:' + biome, level=level, tier=tier,
            fish=['tide:' + f for f in FISH[region]['common'] + FISH[region]['rare']],
            rare=['tide:' + f for f in FISH[region]['rare']],
            lord='mmmo:' + LORDS[region][0],
            materials=['mmmo:' + m for m in MATERIALS[region]]))


def write_shop(lang):
    old = os.path.join(RPG, 'shops/fisher_rods.json')   # 前のカイの釣り竿(Tide の竿)は釣具の店へ(2026-12-13)
    if os.path.exists(old):
        os.remove(old)
    lang.pop('shop.mmmo.fisher_rods', None)
    for r, (lv, goods) in TACKLE.items():
        items = []
        for g in goods + ['mmmo:lord_bait_' + r]:
            item, target = g if isinstance(g, tuple) else (g, '')
            items.append(dict({'item': item, 'level': lv}, **({'target': target} if target else {})))
        dump(os.path.join(RPG, 'shops/fisher_tackle_%s.json' % r), {'items': items})
        lang['shop.mmmo.fisher_tackle_' + r] = TACKLE_SHOP_NAME[r]
    dump(os.path.join(RES, 'data/handson_fishing/tags/item/floats.json'),
         {'replace': False, 'values': [{'id': 'mmmo:' + c, 'required': False} for c in CHARMS]})


def write_lord_baits(lang):
    """主の餌: 落とし物の差し替え(neoforge の global loot modifier)、餌の札、絵と模型、名前。池の名前。"""
    dump(os.path.join(RES, 'data/neoforge/loot_modifiers/global_loot_modifiers.json'), {'replace': False, 'entries': ['mmmo:lord_bait']})
    dump(os.path.join(DATA, 'loot_modifiers/lord_bait.json'),
         {'type': 'mmmo:lord_bait', 'conditions': [{'condition': 'neoforge:loot_table_id', 'loot_table_id': 'minecraft:gameplay/fishing'}]})
    dump(os.path.join(RES, 'data/handson_fishing/tags/item/baits.json'),
         {'replace': False, 'values': [{'id': 'mmmo:lord_bait_' + r, 'required': False} for r in LORD_BAITS]})
    from PIL import Image
    for r, (label, body, glow) in LORD_BAITS.items():
        colors = {'o': (38, 36, 40), 'c': body, 'g': glow, 'L': (206, 206, 212), 'B': (150, 150, 158), 'h': (190, 190, 198),
                  'd': (112, 112, 120), 'D': (96, 96, 104), 'l': glow}
        img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
        for y, row in enumerate(BAIT_CAN):
            for x, ch in enumerate(row):
                if ch in colors: img.putpixel((x, y), tuple(colors[ch]) + (255,))
        name = 'lord_bait_' + r
        img.save(os.path.join(ASSETS, 'textures/item', name + '.png'))
        dump(os.path.join(ASSETS, 'models/item', name + '.json'), {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mmmo:item/' + name}})
        lang['item.mmmo.' + name] = label
    for pid, name in PONDS.items():
        lang['site.mmmo.' + pid] = name
    lang['mmmo.lord_bait.where'] = '%s で付けると、%s に主が必ず掛かる'
    lang['mmmo.lord_bait.use'] = 'Hands-On の竿の餌の枠に付ける。主を掛けると 1 つ減る'


def write_lord_fish(lang):
    """主の魚(自作): Hands-On の重さ、Tide の図鑑の行(出方の重みは 0 = Tide からは出ない)、魚の札、絵と模型(gen_mobs.py の模型を横から写す)、名前。"""
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    from PIL import Image
    from geoshot import shot
    tag = os.path.join(RES, 'data/minecraft/tags/item/fishes.json')
    for region, (fid, _, when) in LORDS.items():
        name, desc, journal, lo, hi, length = LORD_FISH[fid]
        dump(os.path.join(DATA, 'handson_fishing/fish', fid + '.json'), {'min_weight': lo, 'max_weight': hi})
        lo_cm = round(length * hands_on_scale(lo, lo, hi) * 100)
        dump(os.path.join(DATA, 'fishing/fish', region, fid + '.json'), {
            'fish': 'mmmo:' + fid, 'show_in_journal': True, 'selection_weight': 0.0, 'strength': 1.0, 'speed': 1.4, 'behavior': 'darts',
            'conditions': place(region, []),
            'journal_profile': {'description': 'journal.description.mmmo.' + fid, 'location': 'journal.info.location.mmmo.' + fid, 'rarity': 'legendary'},
            'size': {'typical_low_cm': lo_cm, 'typical_high_cm': round(length * 1.8 * 100), 'record_high_cm': round(length * 2.2 * 100)}})
        # 絵: 模型を横から写し、背景を抜いて 32×32 に
        geo = os.path.join(ASSETS, 'geo/entity', fid + '.geo.json')
        tex = os.path.join(ASSETS, 'textures/entity', fid + '.png')
        glow = os.path.join(ASSETS, 'textures/entity', fid + '_glowmask.png')
        tmp = os.path.join(ROOT, 'tools/preview', '_icon_' + fid + '.png')
        os.makedirs(os.path.dirname(tmp), exist_ok=True)
        shot(geo, tex, tmp, 270, 12, 256, glow_path=glow if os.path.exists(glow) else None, bg=(255, 0, 255))
        im = Image.open(tmp).convert('RGBA')
        px = im.load()
        for y in range(im.height):
            for x in range(im.width):
                r, g, b, a = px[x, y]
                if r > 200 and b > 200 and g < 60: px[x, y] = (0, 0, 0, 0)
        box = im.getbbox()
        im = im.crop(box)
        side = max(im.width, im.height)
        sq = Image.new('RGBA', (side, side), (0, 0, 0, 0))
        sq.paste(im, ((side - im.width) // 2, (side - im.height) // 2))
        sq.resize((32, 32), Image.LANCZOS).save(os.path.join(ASSETS, 'textures/item', fid + '.png'))
        os.remove(tmp)
        dump(os.path.join(ASSETS, 'models/item', fid + '.json'), {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mmmo:item/' + fid}})
        lang['item.mmmo.' + fid] = name
        lang['item.mmmo.' + fid + '.desc'] = desc
        lang['entity.mmmo.' + fid] = name
        lang['journal.description.mmmo.' + fid] = journal + ' 技: ' + LORD_SKILLS[fid] + '。'
        pond = next(n for pid, n in PONDS.items() if pid == POND_OF[region])
        lang['journal.info.location.mmmo.' + fid] = '%s(主の餌・%s)' % (pond, when)
    old = json.load(open(tag, encoding='utf-8')) if os.path.exists(tag) else {'replace': False, 'values': []}
    vals = [v for v in old['values'] if not (isinstance(v, str) and v.startswith('mmmo:lord_'))]
    dump(tag, {'replace': False, 'values': vals + ['mmmo:' + LORDS[r][0] for r in LORDS]})
    lang['mmmo.lord_fish.where'] = '%s の主'
    lang['mmmo.lord_fish.rage'] = '%s が怒り狂った!'


def hands_on_scale(w, lo, hi):
    """Hands-On の描く倍率(Catches.scale と同じ式)。"""
    m = min(lo, hi * 0.5)
    share = (w - m) / (hi - m)
    return max(0.6, 0.6 + 0.4 * share * 2 if share < 0.5 else 1.0 + 0.8 * (share - 0.5) * 2)


POND_OF = {'riefe': 'moonview_pond', 'elda': 'sunken_wood_pool', 'calm': 'dry_valley_spring', 'glacie': 'starfall_lake', 'nocte': 'silt_marsh'}


def write_charm_icons(lang):
    """本作の浮きの見た目: Hands-On Fishing の浮き(コルク・羽根・アヒルなど)に合わせて、16×16 の絵を貼った小さな立体の模型にする
    (依頼者の指示 2026-12-14「浮きとエサの見た目を他のものに合わせて」)。形は浮きごと(麦わら = 細長い筒、苔玉 = 苔の房、砂金 = 金の照り、
    氷晶 = 45 度回した結晶、鬼火 = 暗い胴と光る炎、金貨 = 立てた金貨)。手に持つ・地面・額の向きも Hands-On の浮きと同じ考え(小さく、少し傾けて見せる)。
    竿に付けて投げた時の水の上の形は Hands-On が決める(本作の浮きは Hands-On の基本の浮きの形で描かれる。Hands-On のクラスは読まないので変えられない)。
    絵の並び(16×16): 0〜3 段 = 胴の上の色、4〜7 段 = 胴の下の色、8〜11 段 = 帯と飾り、12〜15 段 = 軸。左 8 列 = 横の面、右 8 列 = 上下の面。"""
    from PIL import Image
    line = (40, 32, 28)

    def shade(c, k):
        return tuple(max(0, min(255, int(v * k))) for v in c)

    def texture(name, top, bottom, deco):
        im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
        px = im.load()
        for y in range(16):
            for x in range(16):
                band = y // 4
                col = top if band == 0 else bottom if band == 1 else deco if band == 2 else line
                side = x < 8
                k = 1.0
                if side:
                    k = 1.12 if x in (1, 2) else 0.82 if x in (6, 7) else 1.0       # 横の面の照りと陰
                    if band < 2 and y % 4 == 3: k *= 0.9
                else:
                    k = 1.08 if (x + y) % 5 == 0 else 1.0
                px[x, y] = shade(col, k) + (255,)
        if name == 'straw_float':                                                     # 麦わらの筋
            for y in range(0, 4):
                for x in (1, 4, 7): px[x, y] = shade(deco, 0.85) + (255,)
        elif name == 'gold_dust_float':                                               # 砂金の粒
            for (x, y) in ((1, 1), (4, 2), (6, 0), (10, 1), (13, 2)): px[x, y] = (255, 250, 200, 255)
        elif name == 'ice_float':                                                     # 結晶の筋
            for y in range(8): px[(y * 3) % 8, y] = (250, 255, 255, 255)
        elif name == 'coin_float':                                                    # 金貨の刻み
            for x in range(1, 7): px[x, 1] = shade(top, 0.75) + (255,)
            for y in range(4): px[4, y] = shade(top, 0.75) + (255,)
        im.save(os.path.join(ASSETS, 'textures/item', name + '.png'))

    UV = {'top': ([0, 0, 8, 4], [8, 0, 16, 4]), 'bottom': ([0, 4, 8, 8], [8, 4, 16, 8]),
          'deco': ([0, 8, 8, 12], [8, 8, 16, 12]), 'peg': ([0, 12, 8, 16], [8, 12, 16, 16])}

    def box(frm, to, part, rot=None, glow=False):
        side, end = UV[part]
        faces = {f: {'uv': side, 'texture': '#t'} for f in ('north', 'east', 'south', 'west')}
        faces.update({f: {'uv': end, 'texture': '#t'} for f in ('up', 'down')})
        e = {'from': frm, 'to': to, 'faces': faces}
        if rot: e['rotation'] = {'angle': rot, 'axis': 'y', 'origin': [8, 0, 8]}
        if glow: e['neoforge_data'] = {'block_light': 15, 'sky_light': 15}
        return e

    def standard(top_extra=()):
        return [box([7.5, 0, 7.5], [8.5, 1.5, 8.5], 'peg'),
                box([6, 1.5, 6], [10, 2.5, 10], 'bottom'),
                box([5.5, 2.5, 5.5], [10.5, 4.5, 10.5], 'bottom'),
                box([5.25, 4.5, 5.25], [10.75, 5, 10.75], 'deco'),
                box([5.5, 5, 5.5], [10.5, 7, 10.5], 'top'),
                box([6, 7, 6], [10, 7.5, 10], 'top'),
                box([7.5, 7.5, 7.5], [8.5, 10, 8.5], 'peg')] + list(top_extra)

    SHAPES = {
        'straw_float': [box([7.5, 0, 7.5], [8.5, 1, 8.5], 'peg'), box([6.75, 1, 6.75], [9.25, 5, 9.25], 'bottom'),
                        box([6.5, 5, 6.5], [9.5, 5.5, 9.5], 'deco'), box([6.75, 5.5, 6.75], [9.25, 10, 9.25], 'top'),
                        box([7.25, 10, 7.25], [8.75, 11.5, 8.75], 'deco'), box([7.5, 11.5, 7.5], [8.5, 13, 8.5], 'peg')],
        'moss_float': standard([box([6.5, 7.5, 6.5], [8, 8.5, 8], 'deco'), box([8.5, 7.5, 8], [9.75, 8.25, 9.5], 'deco'),
                                box([5, 5.5, 7], [5.5, 6.5, 9], 'deco')]),
        'gold_dust_float': standard(),
        'ice_float': [box([7.5, 0, 7.5], [8.5, 1.5, 8.5], 'peg'), box([6, 1.5, 6], [10, 4.5, 10], 'bottom', 45),
                      box([5.75, 4.5, 5.75], [10.25, 5, 10.25], 'deco', 45), box([6, 5, 6], [10, 7.5, 10], 'top', 45),
                      box([6.75, 7.5, 6.75], [9.25, 9, 9.25], 'top', 45), box([7.5, 9, 7.5], [8.5, 11, 8.5], 'deco', 45)],
        'wisp_float': standard([box([7, 10, 7], [9, 11.5, 9], 'deco', glow=True), box([7.5, 11.5, 7.5], [8.5, 13, 8.5], 'deco', glow=True)]),
        'coin_float': [box([7.5, 0, 7.5], [8.5, 1.5, 8.5], 'peg'), box([4.5, 1.5, 7.25], [11.5, 8.5, 8.75], 'top'),
                       box([5.5, 2.5, 7], [10.5, 7.5, 9], 'deco'), box([7.5, 8.5, 7.5], [8.5, 10.5, 8.5], 'peg')],
    }
    display = {
        'thirdperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 3, 1], 'scale': [0.55, 0.55, 0.55]},
        'thirdperson_lefthand': {'rotation': [0, 45, 0], 'translation': [0, 3, 1], 'scale': [0.55, 0.55, 0.55]},
        'firstperson_righthand': {'rotation': [0, -30, 0], 'translation': [1, 4, 0], 'scale': [0.65, 0.65, 0.65]},
        'firstperson_lefthand': {'rotation': [0, -30, 0], 'translation': [1, 4, 0], 'scale': [0.65, 0.65, 0.65]},
        'ground': {'translation': [0, 3, 0], 'scale': [0.75, 0.75, 0.75]},
        'gui': {'rotation': [15, -30, 0], 'translation': [0, 2, 0], 'scale': [1.2, 1.2, 1.2]},
        'fixed': {'translation': [0, 3, 0], 'scale': [1.2, 1.2, 1.2]},
    }
    for name, (label, top, bottom, deco) in CHARMS.items():
        texture(name, top, bottom, deco)
        dump(os.path.join(ASSETS, 'models/item', name + '.json'),
             {'gui_light': 'front', 'textures': {'particle': 'mmmo:item/' + name, 't': 'mmmo:item/' + name},
              'elements': SHAPES[name], 'display': display})
        lang['item.mmmo.' + name] = label


# 主の餌の絵(16×16): Tide の餌に合わせた小さな缶。中身の色と光る粒、地域の色の帯(依頼者の指示 2026-12-14)
BAIT_CAN = [
    "................",
    "................",
    "................",
    "................",
    "....oooooooo....",
    "...occgcccgco...",
    "...ocgccgcccc...",
    "...oLLLLLLLLo...",
    "...ohBBBBBBdo...",
    "...ohlllllldo...",
    "...ohBBBBBBdo...",
    "...ohBBBBBBdo...",
    "...ohBBBBBBdo...",
    "...oDDDDDDDDo...",
    "....oooooooo....",
    "................"]


# 釣りの木箱の絵(16×16): 濡れた板の箱、鉄の帯、海藻
CRATE = [
    "................",
    "................",
    "..oooooooooooo..",
    "..obbbbbbbbbbo..",
    "..oBBBBBBBBBBo..",
    "..oiiiiiiiiiio..",
    "..obbbbbbbbbbo..",
    "..oBBBgBBBBBBo..",
    "..obbbgbbbbbbo..",
    "..oiiiiiiiiiio..",
    "..obbbbbbgbbbo..",
    "..oBBBBBBgBBBo..",
    "..obbbbbbbbbbo..",
    "..oooooooooooo..",
    "................",
    "................"]
CRATE_COLORS = {'o': (46, 34, 26), 'b': (120, 86, 52), 'B': (148, 110, 70), 'i': (110, 118, 128), 'g': (60, 130, 80)}


def write_icon():
    from PIL import Image
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(CRATE):
        for x, ch in enumerate(row):
            if ch in CRATE_COLORS:
                img.putpixel((x, y), CRATE_COLORS[ch] + (255,))
    path = os.path.join(ASSETS, 'textures/item/fishing_crate.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    dump(os.path.join(ASSETS, 'models/item/fishing_crate.json'), {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mmmo:item/fishing_crate'}})


# ---- 魚を釣る見返り(依頼者の指示 2026-12-13「図鑑埋め以外に魚を釣るメリットがない」→ 地域ごとの素材・主と珍しい魚の素材・漁師の納品の依頼)

# バニラの魚(どの地域の釣りにも出ない。素材「魚(バニラ)」= 平原と同じレベル)
VANILLA_FISH = ['minecraft:cod', 'minecraft:salmon', 'minecraft:tropical_fish', 'minecraft:pufferfish']

# 地域の漁師: 地域 → (NPC, 名前, x, y, z, 向き, 初めの言葉)。ノクトは網元ミオ(今いる NPC)、リーフェは漁師カイ(今いる NPC)。
# 立つ所は町の建物の中(屋根の下に立てて、転移地点から歩いて行ける所を調べて決めた。GameTest fishersStandIndoors)
FISHERS = {
    'elda': ('sora', '釣り人ソラ', -1576, 67, -1691, 90.0, '池の主は雨の日に浮いてくるんだ。森の魚を持ってきてくれたら、礼ははずむよ。'),
    'calm': ('tamuz', 'オアシスの漁師タムーズ', -1367, 71, -3646, 90.0, '砂の真ん中でも、湧き水の池には魚がいる。荒野の魚を持ってきてくれたら、礼をするよ。'),
    'glacie': ('oddvar', '氷上釣りのオッドヴァル', 561, 74, -3082, 180.0, '氷に穴を開けて待つのが、この湖の釣りだ。雪原の魚を頼めるか。'),
}
# 掲示板を開く今の NPC(地域 → NPC)
OLD_FISHERS = {'riefe': 'kai', 'nocte': 'mio'}
BOARD_NAME = {'riefe': 'カイの魚の依頼', 'elda': 'ソラの魚の依頼', 'calm': 'タムーズの魚の依頼', 'glacie': 'オッドヴァルの魚の依頼', 'nocte': 'ミオの魚の依頼'}
FISHER_TEXT = {'tackle': '釣具を見る', 'board': '魚の納品の依頼を見る', 'log': '釣りの記録を見る', 'bye': 'またね'}


def fisher_board(region):
    """漁師の納品の依頼(ギルドの掲示板と同じ仕組み。guild/Guild の掲示板 fisher_<地域>)。よく釣れる魚 3〜6 匹、珍しい魚 1〜2 匹。"""
    lv = REGIONS[region][1]
    low = lv // 10 * 10
    reqs = []
    for i, f in enumerate(FISH[region]['common']):
        reqs.append(dict(type='deliver', target='tide:' + f, count_min=3, count_max=6, level=low + 1 + i % 6, rank=0))
    for i, f in enumerate(FISH[region]['rare']):
        reqs.append(dict(type='deliver', target='tide:' + f, count_min=1, count_max=2, level=low + 7 + i, rank=0))
    # 主の納品(依頼者の選択 2026-12-14「漁師の掲示板に主の納品」): 1 匹。報酬はボス 1 体分のヴェル(guild/Guild.Request.vel・fishing/LordFishItem.rewardVel)
    reqs.append(dict(type='deliver', target='mmmo:' + LORDS[region][0], count_min=1, count_max=1, level=low + 10, rank=0))
    return {'requests': reqs, 'exchange': [], 'home': ''}


def write_fishers(lang):
    """地域の魚のタグ・漁師の掲示板・新しい漁師の NPC と会話・今の漁師(カイ・ミオ)の会話に掲示板を足す。"""
    for r in REGIONS:
        dump(os.path.join(DATA, 'tags/item', 'fish_' + r + '.json'),
             {'replace': False, 'values': [{'id': 'tide:' + f, 'required': False} for f in FISH[r]['common']]})
        dump(os.path.join(RPG, 'guild', 'fisher_' + r + '.json'), fisher_board(r))
        lang['board.mmmo.fisher_' + r] = BOARD_NAME[r]
    dump(os.path.join(DATA, 'tags/item', 'fish_misc.json'), {'replace': False, 'values': VANILLA_FISH})
    for r, (npc, name, x, y, z, yaw, line) in FISHERS.items():
        dump(os.path.join(RPG, 'npcs', npc + '.json'), {'skin': npc, 'x': x, 'y': y, 'z': z, 'yaw': yaw, 'role': 'quest'})
        base = 'dialogue.mmmo.' + npc + '.idle'
        dump(os.path.join(RPG, 'dialogues', npc + '.json'), {'entries': [{'when': [], 'node': 'idle'}], 'nodes': {'idle': {'text': base, 'choices': [
            {'text': base + '.tackle', 'do': ['shop:fisher_tackle_' + r]},
            {'text': base + '.board', 'do': ['board:fisher_' + r]}, {'text': base + '.log', 'do': ['fishlog']}, {'text': base + '.bye'}]}}})
        lang['npc.mmmo.' + npc] = name
        lang[base] = line
        for k, v in FISHER_TEXT.items():
            lang[base + '.' + k] = v
    # 今の漁師: カイは竿の店の選択肢の後ろ(依頼の話の途中でも。tools/gen_story.py の _KAI_FISH)、ミオは初めの言葉に選択肢を足す
    for r, npc in OLD_FISHERS.items():
        path = os.path.join(RPG, 'dialogues', npc + '.json')
        d = json.load(open(path, encoding='utf-8'))
        key = 'dialogue.mmmo.' + npc + '.fish_board'
        choice = {'text': key, 'do': ['board:fisher_' + r]}
        lang[key] = FISHER_TEXT['board']
        tkey = 'dialogue.mmmo.' + npc + '.fish_tackle'
        tackle = {'text': tkey, 'do': ['shop:fisher_tackle_' + r]}   # 釣具の店(2026-12-13。カイは釣り竿の選択肢を差し替える)
        for nid, node in d['nodes'].items():
            cs = node.get('choices')
            if npc == 'kai':
                if not cs:
                    continue
                for c in cs:
                    if c.get('do') == ['shop:fisher_rods']:
                        c['do'] = tackle['do']
                        lang[c['text']] = FISHER_TEXT['tackle']
                at = next((i for i, c in enumerate(cs) if c.get('do') == tackle['do']), -1)
                if at >= 0 and not any(c.get('do') == choice['do'] for c in cs):
                    cs.insert(at + 1, choice)
            elif nid == 'idle':
                if not cs:
                    node['choices'] = cs = [{'text': 'dialogue.mmmo.mio.idle.bye'}]
                    lang['dialogue.mmmo.mio.idle.bye'] = FISHER_TEXT['bye']
                if not any(c.get('do') == choice['do'] for c in cs):
                    cs.insert(0, choice)
                if not any(c.get('do') == tackle['do'] for c in cs):
                    cs.insert(0, tackle)
                    lang[tkey] = FISHER_TEXT['tackle']
        dump(path, d)


def main():
    jar = sys.argv[1] if len(sys.argv) > 1 else TIDE_JAR
    if os.path.exists(jar):
        profiles = tide_profiles(jar)
        write_fish(profiles)
        tide_lang = {}
        with zipfile.ZipFile(jar) as z:
            tide_lang = json.loads(z.read('assets/tide/lang/ja_jp.json'))
    else:
        print('Tide の jar が無い: 魚の出方は書かない(%s)' % jar)
        tide_lang = None
    write_crates()
    write_regions()
    write_icon()
    import item_art4   # 木箱は第 4 版で描き直す(16×16 に戻さない。2026-11-26)
    item_art4.redraw(['fishing_crate'])
    with open(LANG, encoding='utf-8') as f:
        lang = json.load(f)
    lang.update(TEXT)
    for k in ('mmmo.fishing.rod_level', 'mmmo.fishing.rod_locked', 'mmmo.fishing.treasure_vel'):   # 前の竿のレベルとミニゲームの宝箱(2026-12-13)
        lang.pop(k, None)
    write_shop(lang)
    write_charm_icons(lang)
    write_lord_baits(lang)
    write_lord_fish(lang)
    write_fishers(lang)
    dump(LANG, lang)
    n = sum(len(v['common']) + len(v['rare']) + 1 for v in FISH.values())
    print('fishing: %d 地域・魚 %d' % (len(REGIONS), n))
    if tide_lang:
        for r in REGIONS:
            print(' ', r, '・'.join(tide_lang.get('item.tide.' + f, f) for f in FISH[r]['common'] + FISH[r]['rare']), '/ 主', LORD_FISH[LORDS[r][0]][0])


if __name__ == '__main__':
    main()
