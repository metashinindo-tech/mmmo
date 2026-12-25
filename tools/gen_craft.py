#!/usr/bin/env python3
"""採集と生産(P4)のデータと見た目と文を 1 か所から書く。
出力:
  data/mmmo/rpg/materials/<素材>.json(生産盤での役目)、data/mmmo/rpg/recipes/<レシピ>.json、data/mmmo/rpg/gathering/<採集ポイント>.json(取れ高)、
  data/mmmo/loot_table/entities/<敵>.json の素材の行(肉・粘液。他の行はそのまま)、data/mmmo/tags/block/use_before_heavy.json の行、
  assets/mmmo/blockstates・models/block・models/item(素材・薬と料理・ブロックのアイテム)、textures/mob_effect/boon_*.png、
  assets/mmmo/lang/ja_jp.json の該当の行。
見た目はバニラの絵を指すだけ(写さない。見た目担当が入ったら差し替える)。数値は私(AI)の判断の初期値。
盤の決まりは craft/CraftPlan.java、能力値の種類は core/balance/CardStat.java と loot/AffixType.java と揃える。
"""
import json
import os

from PIL import Image

import sys  # noqa: E402
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-08)

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RES = os.path.join(ROOT, 'src/main/resources')
DATA = os.path.join(RES, 'data/mmmo')
ASSETS = os.path.join(RES, 'assets/mmmo')
LANG = os.path.join(ASSETS, 'lang/ja_jp.json')

# ---- 素材: 名前 → (アイテム, 名前, 役目と中身)
# 主: group・level(幅)。補助: affix(装備の行)・buff(薬と料理)。触媒: mult(隣の補助の倍率)・quality(品質を足す)
MATERIALS = {
    # 主の素材(段 = レベルの幅)
    'iron_ore': ('mmmo:iron_ore', '鉄鉱石', dict(role='main', group='metal', level_min=1, level_max=10)),
    'sylvan_ore': ('mmmo:sylvan_ore', '森鉄鉱石', dict(role='main', group='metal', level_min=10, level_max=20)),
    'oak_timber': ('mmmo:oak_timber', '樫の木材', dict(role='main', group='wood', level_min=1, level_max=10)),
    'elder_timber': ('mmmo:elder_timber', '古樫の木材', dict(role='main', group='wood', level_min=10, level_max=20)),
    'quartz_gem': ('mmmo:quartz_gem', '石英', dict(role='main', group='gem', level_min=1, level_max=10)),
    'moss_crystal': ('mmmo:moss_crystal', '森の紫晶', dict(role='main', group='gem', level_min=10, level_max=20)),
    'meadow_herb': ('mmmo:meadow_herb', '野の薬草', dict(role='main', group='herb', level_min=1, level_max=10)),
    'forest_herb': ('mmmo:forest_herb', '森の薬草', dict(role='main', group='herb', level_min=10, level_max=20)),
    'game_meat': ('mmmo:game_meat', '獣の肉', dict(role='main', group='meat', level_min=1, level_max=10)),
    'venison': ('mmmo:venison', '鹿肉', dict(role='main', group='meat', level_min=10, level_max=20)),
    'wild_mushroom': ('mmmo:wild_mushroom', '森茸', dict(role='main', group='mushroom', level_min=10, level_max=20)),
    # グラシエ山脈(P4。Lv30〜40)
    'frost_ore': ('mmmo:frost_ore', '氷鋼鉱石', dict(role='main', group='metal', level_min=30, level_max=40)),
    'fir_timber': ('mmmo:fir_timber', '樅の木材', dict(role='main', group='wood', level_min=30, level_max=40)),
    'frost_crystal': ('mmmo:frost_crystal', '氷晶石', dict(role='main', group='gem', level_min=30, level_max=40)),
    'snow_herb': ('mmmo:snow_herb', '雪割草', dict(role='main', group='herb', level_min=30, level_max=40)),
    'mountain_meat': ('mmmo:mountain_meat', '岩羊の肉', dict(role='main', group='meat', level_min=30, level_max=40)),
    # ノクト湿地(P4。Lv40〜50)
    'bog_iron_ore': ('mmmo:bog_iron_ore', '沼鉄鉱石', dict(role='main', group='metal', level_min=40, level_max=50)),
    'cypress_timber': ('mmmo:cypress_timber', '糸杉の木材', dict(role='main', group='wood', level_min=40, level_max=50)),
    'mourning_jet': ('mmmo:mourning_jet', '黒玉', dict(role='main', group='gem', level_min=40, level_max=50)),
    'marsh_herb': ('mmmo:marsh_herb', '沼の薬草', dict(role='main', group='herb', level_min=40, level_max=50)),
    'marsh_meat': ('mmmo:marsh_meat', '沼獣の肉', dict(role='main', group='meat', level_min=40, level_max=50)),
    # カルム荒野(P4。Lv20〜30)
    'sunsteel_ore': ('mmmo:sunsteel_ore', '陽鋼鉱石', dict(role='main', group='metal', level_min=20, level_max=30)),
    'palm_timber': ('mmmo:palm_timber', '椰子の木材', dict(role='main', group='wood', level_min=20, level_max=30)),
    'desert_glass': ('mmmo:desert_glass', '砂の玻璃', dict(role='main', group='gem', level_min=20, level_max=30)),
    'desert_herb': ('mmmo:desert_herb', '荒野の薬草', dict(role='main', group='herb', level_min=20, level_max=30)),
    'dune_meat': ('mmmo:dune_meat', '砂獣の肉', dict(role='main', group='meat', level_min=20, level_max=30)),
    # 釣りの魚(依頼者の指示 2026-12-13「魚は星の数でしか区別してないから製作は最初の地域で釣った魚でいい」→ 地域ごとの素材)。
    # 地域の魚 = その地域でよく釣れる魚のタグ(tools/gen_fishing.py が書く。珍しい魚と主は除く)。レベル幅は木・薬草と同じ
    'fish': ('#mmmo:fish_misc', '魚(バニラ)', dict(role='main', group='fish', level_min=1, level_max=10, icon='minecraft:cod')),
    'fish_riefe': ('#mmmo:fish_riefe', '平原の魚', dict(role='main', group='fish', level_min=1, level_max=10, icon='tide:bluegill')),
    'fish_elda': ('#mmmo:fish_elda', '森の魚', dict(role='main', group='fish', level_min=10, level_max=20, icon='tide:brook_trout')),
    'fish_calm': ('#mmmo:fish_calm', '荒野の魚', dict(role='main', group='fish', level_min=20, level_max=30, icon='tide:catfish')),
    'fish_glacie': ('#mmmo:fish_glacie', '雪原の魚', dict(role='main', group='fish', level_min=30, level_max=40, icon='tide:rainbow_trout')),
    'fish_nocte': ('#mmmo:fish_nocte', '沼地の魚', dict(role='main', group='fish', level_min=40, level_max=50, icon='tide:shadow_snapper')),
    # 地域の主(主の料理 = 地域の料理 meal_fish の素材。tools/gen_recipes.py)。名前は Tide の文
    'fish_lord_riefe': ('mmmo:lord_moon_eye', None, dict(role='main', group='fish', level_min=1, level_max=10)),
    'fish_lord_elda': ('mmmo:lord_moss_ancient', None, dict(role='main', group='fish', level_min=10, level_max=20)),
    'fish_lord_calm': ('mmmo:lord_glass_spring', None, dict(role='main', group='fish', level_min=20, level_max=30)),
    'fish_lord_glacie': ('mmmo:lord_star_ice', None, dict(role='main', group='fish', level_min=30, level_max=40)),
    'fish_lord_nocte': ('mmmo:lord_silt_ancient', None, dict(role='main', group='fish', level_min=40, level_max=50)),
    # 珍しい魚 = 補助(装備の追加効果の行・料理の効き目。2026-12-13)
    'rare_flounder': ('tide:flounder', None, dict(role='supplement', affix='agi', buff='evasion')),
    'rare_pike': ('tide:pike', None, dict(role='supplement', affix='str', buff='attack')),
    'rare_blossom_bass': ('tide:blossom_bass', None, dict(role='supplement', affix='hp_regen', buff='hp')),
    'rare_spore_stalker': ('tide:spore_stalker', None, dict(role='supplement', affix='poison', buff='spell')),
    'rare_sturgeon': ('tide:sturgeon', None, dict(role='supplement', affix='def', buff='reduction')),
    'rare_mirage_catfish': ('tide:mirage_catfish', None, dict(role='supplement', affix='agi', buff='evasion')),
    'rare_sand_tiger_shark': ('tide:sand_tiger_shark', None, dict(role='supplement', affix='crit_damage', buff='crit_damage')),
    'rare_frostbite_flounder': ('tide:frostbite_flounder', None, dict(role='supplement', affix='mana_regen', buff='mana_regen')),
    'rare_crystalline_carp': ('tide:crystalline_carp', None, dict(role='supplement', affix='def', buff='reduction')),
    'rare_slimy_salmon': ('tide:slimy_salmon', None, dict(role='supplement', affix='life_steal', buff='heal')),
    'rare_luminescent_jellyfish': ('tide:luminescent_jellyfish', None, dict(role='supplement', affix='spell_raw', buff='spell')),
    'rare_chasm_eel': ('tide:chasm_eel', None, dict(role='supplement', affix='attack_speed', buff='speed')),
    # 補助(追加効果の行)
    'wolf_fang': ('mmmo:wolf_fang', None, dict(role='supplement', affix='str', buff='attack')),
    'deer_antler': ('mmmo:deer_antler', None, dict(role='supplement', affix='def', buff='reduction')),
    'spider_silk': ('mmmo:spider_silk', None, dict(role='supplement', affix='dex', buff='crit_chance')),
    'spore_sac': ('mmmo:spore_sac', None, dict(role='supplement', affix='int', buff='spell')),
    'moss_pelt': ('mmmo:moss_pelt', None, dict(role='supplement', affix='agi', buff='speed')),
    'coffin_plank': ('mmmo:coffin_plank', None, dict(role='supplement', affix='def', buff='reduction')),
    'lantern_glass': ('mmmo:lantern_glass', None, dict(role='supplement', affix='agi', buff='speed')),
    'ferry_coin': ('mmmo:ferry_coin', None, dict(role='supplement', affix='dex', buff='crit_chance')),
    'toad_eye': ('mmmo:toad_eye', None, dict(role='supplement', affix='int', buff='spell')),
    'drowned_weed': ('mmmo:drowned_weed', None, dict(role='supplement', affix='max_mana', buff='mana')),
    'boat_splinter': ('mmmo:boat_splinter', None, dict(role='supplement', affix='str', buff='attack')),
    'peat_lump': ('mmmo:peat_lump', None, dict(role='supplement', affix='max_hp', buff='hp')),
    'puppet_string': ('mmmo:puppet_string', None, dict(role='supplement', affix='crit_damage', buff='crit_damage')),
    'heartwood': ('mmmo:heartwood', None, dict(role='supplement', affix='max_hp', buff='hp')),
    'sun_petal': ('mmmo:sun_petal', '陽の花びら', dict(role='supplement', affix='max_mana', buff='mana')),
    'bitter_root': ('mmmo:bitter_root', '苦根', dict(role='supplement', affix='crit_damage', buff='crit_damage')),
    # リーフェ P4 の新しい敵の素材
    'cursed_straw': ('mmmo:cursed_straw', '呪いの藁', dict(role='supplement', affix='dex', buff='evasion')),
    'bee_stinger': ('mmmo:bee_stinger', '花蜂の針', dict(role='supplement', affix='int', buff='mana_regen')),
    'warlord_badge': ('mmmo:warlord_badge', '戦頭の鉄章', dict(role='supplement', affix='max_hp', buff='heal')),
    # 触媒(向き pos の補助の効き目を mult − 1 だけ増減、quality は削る耐久・時間を戻す。Wynncraft 式。依頼者の指示 2026-11-15)
    'tree_sap': ('mmmo:tree_sap', '樹液', dict(role='catalyst', mult=1.4, pos='touching')),
    'slime_gel': ('mmmo:slime_gel', 'スライムの粘液', dict(role='catalyst', mult=0.6, quality=0.15, pos='touching')),
    'glow_moss': ('mmmo:glow_moss', '光苔', dict(role='catalyst', mult=0.6, quality=0.2, pos='not_touching')),
    'wisp_ember': ('mmmo:wisp_ember', None, dict(role='catalyst', mult=1.3, quality=0.05, pos='not_touching')),
    'wish_shard': ('mmmo:wish_shard', None, dict(role='catalyst', mult=1.8, pos='under')),
    'gale_core': ('mmmo:gale_core', None, dict(role='catalyst', mult=1.6, quality=0.1, pos='right')),
    'spirit_seed': ('mmmo:spirit_seed', None, dict(role='catalyst', mult=2.0, quality=0.1, pos='above')),
    # グラシエ山脈の敵の素材(P4)。名前はここで書く
    'frost_fang': ('mmmo:frost_fang', '霜の牙', dict(role='supplement', affix='dex', buff='crit_chance')),
    'ibex_horn': ('mmmo:ibex_horn', '氷角', dict(role='supplement', affix='def', buff='reduction')),
    'leopard_pelt': ('mmmo:leopard_pelt', '雪豹の毛皮', dict(role='supplement', affix='agi', buff='evasion')),
    'frost_petal': ('mmmo:frost_petal', '霜の花弁', dict(role='supplement', affix='max_mana', buff='mana_regen')),
    'ape_ice': ('mmmo:ape_ice', '大猿の背氷', dict(role='supplement', affix='max_hp', buff='hp')),
    'seal_key_shard': ('mmmo:seal_key_shard', '封印の鍵の欠片', dict(role='catalyst', mult=1.9, pos='left')),
    'buyer_coin': ('mmmo:buyer_coin', '買い手の硬貨', dict(role='catalyst', mult=1.5, quality=0.1, pos='touching')),
    'wyvern_scale': ('mmmo:wyvern_scale', '飛竜の氷鱗', dict(role='catalyst', mult=2.0, quality=0.15, pos='under')),
    'worm_fang': ('mmmo:worm_fang', '氷河喰らいの顎牙', dict(role='catalyst', mult=2.0, quality=0.15, pos='left')),
    'bison_crystal': ('mmmo:bison_crystal', '野牛の結晶角', dict(role='catalyst', mult=1.5, quality=0.1, pos='not_touching')),
    'chief_shard': ('mmmo:chief_shard', '首領の風晶', dict(role='catalyst', mult=1.7, quality=0.1, pos='right')),
    # カルム荒野の敵の素材(P4)。名前はここで書く
    'glass_fin': ('mmmo:glass_fin', '砂ガラスの鰭', dict(role='supplement', affix='crit_damage', buff='crit_damage')),
    'salt_crystal': ('mmmo:salt_crystal', '塩の結晶', dict(role='supplement', affix='def', buff='reduction')),
    'mirage_fur': ('mmmo:mirage_fur', '陽炎の毛', dict(role='supplement', affix='agi', buff='evasion')),
    'fire_plume': ('mmmo:fire_plume', '火の羽', dict(role='supplement', affix='str', buff='attack')),
    'old_coin': ('mmmo:old_coin', '古いヴェル硬貨', dict(role='catalyst', mult=1.5, quality=0.05, pos='above')),
    'vessel_shard': ('mmmo:vessel_shard', '器の欠片', dict(role='catalyst', mult=1.9, pos='under')),
    'coin_mold': ('mmmo:coin_mold', '硬貨の鋳型', dict(role='catalyst', mult=1.2, quality=0.25, pos='touching')),
    # ファンタジーの敵の素材(2026-12-10)。名前はここで書く。精鋭は触媒
    'rock_core': ('mmmo:rock_core', '岩精の一つ目石', dict(role='supplement', affix='def', buff='reduction')),
    'pixie_wing': ('mmmo:pixie_wing', '妖精の花翅', dict(role='supplement', affix='max_mana', buff='mana_regen')),
    'mandrake_root': ('mmmo:mandrake_root', '叫び根', dict(role='supplement', affix='int', buff='spell')),
    'mimic_tooth': ('mmmo:mimic_tooth', '擬きの金歯', dict(role='catalyst', mult=1.6, quality=0.1, pos='touching')),
    'dryad_bark': ('mmmo:dryad_bark', '乙女の樹皮', dict(role='supplement', affix='max_hp', buff='hp')),
    'centaur_fletching': ('mmmo:centaur_fletching', '半人馬の矢羽', dict(role='supplement', affix='dex', buff='crit_chance')),
    'unicorn_horn': ('mmmo:unicorn_horn', '黒い捻じれ角', dict(role='catalyst', mult=1.7, quality=0.1, pos='above')),
    'djinn_orb': ('mmmo:djinn_orb', '魔人の封じ玉', dict(role='supplement', affix='int', buff='spell')),
    'golem_glass': ('mmmo:golem_glass', '魔像の砂硝子', dict(role='supplement', affix='def', buff='reduction')),
    'lamia_scale': ('mmmo:lamia_scale', '蛇女の鱗', dict(role='supplement', affix='agi', buff='evasion')),
    'manticore_stinger': ('mmmo:manticore_stinger', 'マンティコアの毒針', dict(role='catalyst', mult=1.6, quality=0.1, pos='right')),
    'ifrit_ember': ('mmmo:ifrit_ember', '魔人の熾火', dict(role='supplement', affix='str', buff='attack')),
    'rime_core': ('mmmo:rime_core', '氷晶の核', dict(role='supplement', affix='max_mana', buff='mana_regen')),
    'harpy_quill': ('mmmo:harpy_quill', '吹雪の羽根', dict(role='supplement', affix='agi', buff='evasion')),
    'griffon_feather': ('mmmo:griffon_feather', 'グリフォンの風切羽', dict(role='catalyst', mult=1.8, quality=0.1, pos='left')),
    'gargoyle_obsidian': ('mmmo:gargoyle_obsidian', '石像鬼の黒曜片', dict(role='supplement', affix='def', buff='reduction')),
    'giant_beard': ('mmmo:giant_beard', '巨人の氷髭', dict(role='catalyst', mult=1.9, pos='under')),
    'chimera_mane': ('mmmo:chimera_mane', 'キマイラの三色鬣', dict(role='catalyst', mult=1.8, quality=0.1, pos='touching')),
    'troll_hide': ('mmmo:troll_hide', '沼トロルの皮', dict(role='supplement', affix='max_hp', buff='hp')),
    'banshee_veil': ('mmmo:banshee_veil', '泣き女の薄衣', dict(role='supplement', affix='max_mana', buff='mana_regen')),
    'lich_phylactery': ('mmmo:lich_phylactery', 'リッチの命の器', dict(role='catalyst', mult=1.8, quality=0.15, pos='not_touching')),
    'hydra_fang': ('mmmo:hydra_fang', '三つ首の毒牙', dict(role='catalyst', mult=1.7, pos='left')),
    # 素材を落とさなかった 13 体の素材(2026-12-14。依頼者の指示「無かったモンスターには新しいドロップアイテムつくってつけて」。名前・行・形は私の判断。雑魚は補助、精鋭は触媒)
    'goblin_tooth': ('mmmo:goblin_tooth', '小鬼の欠け牙', dict(role='supplement', affix='str', buff='attack')),
    'golden_feather': ('mmmo:golden_feather', '金の鶏の羽', dict(role='supplement', affix='agi', buff='speed')),
    'beetle_horn': ('mmmo:beetle_horn', '大角甲虫の角', dict(role='supplement', affix='def', buff='reduction')),
    'queen_silk': ('mmmo:queen_silk', '女王蜘蛛の絹', dict(role='catalyst', mult=1.6, quality=0.1, pos='touching')),
    'knight_plume': ('mmmo:knight_plume', '遍歴騎士の兜飾り', dict(role='catalyst', mult=1.7, pos='above')),
    'fist_core': ('mmmo:fist_core', '巨き拳の芯石', dict(role='catalyst', mult=1.8, quality=0.1, pos='left')),
    'violin_string': ('mmmo:violin_string', '弦弾きの弦', dict(role='catalyst', mult=1.7, quality=0.1, pos='right')),
    'horn_reed': ('mmmo:horn_reed', '角笛の吹き口', dict(role='catalyst', mult=1.6, quality=0.15, pos='not_touching')),
    'harp_chime': ('mmmo:harp_chime', '竪琴の響き玉', dict(role='catalyst', mult=1.8, pos='under')),
    'ember_page': ('mmmo:ember_page', '燃えさしの紙片', dict(role='supplement', affix='int', buff='spell')),
    'bone_quill': ('mmmo:bone_quill', '書記の骨筆', dict(role='supplement', affix='max_mana', buff='mana_regen')),
    'coin_bone': ('mmmo:coin_bone', '硬貨骨の欠片', dict(role='supplement', affix='dex', buff='crit_chance')),
    'ash_bone': ('mmmo:ash_bone', '灰骨の破片', dict(role='supplement', affix='max_hp', buff='hp')),
}

# 材料の装備の行(Wynncraft 式。依頼者の決定 2026-11-16: 強くなる行 1〜2・弱くなる行 0〜1・耐久の減り。主の素材は Wynncraft の素材と同じく行なし)。
# 名前 → (行: 種類 → 重み(負 = 弱くなる行), レベル, ★)。重みは並の当たり 1 行に対する倍率。
# 補助: 1 行なら 1.0、2 行なら 0.8 と 0.5、弱くなる行 −0.5。触媒: 効き目が掛からない小さい 1 行(0.5)。
# レベルと★(依頼者の決定 2026-11-16「Wynncraft に揃えて」):
#   レベル = 落とす敵の一番低いレベル(敵が落とさず採集だけなら 1)。材料のレベルがレシピの上より高いと使えない。
#   行の値は材料のレベルで決まる(高い装備に入れても、材料のレベルの値のまま。Wynncraft の固定の数値と同じ)。
#   ★ = 一番手に入りやすい入手先: 採集(15% 以上)★0、雑魚が 50% 以上 ★1、雑魚が 50% 未満・精鋭・まれな採集 ★2、ボスだけ ★3。
#   ★ごとに行の重みに STAR_W、補助の削る耐久は STAR_WEAR × 行の強さ(強い行の和 − 弱い行の和の半分)。数値は私の判断の初期値
#   (Wynncraft の材料の耐久の減りは ★3 が ★0 の約 3 倍)。
# 2026-11-16 依頼者の決定: 材料 1 つの正味を Wynncraft の材料(並の 1 行の 0.3〜1.0)に揃えるため ×0.6(元 0.7・0.85・1.0・1.2)
STAR_W = {0: 0.42, 1: 0.51, 2: 0.6, 3: 0.72}
STAR_WEAR = {0: 0.04, 1: 0.06, 2: 0.08, 3: 0.12}
ING_IDS = {
    'ape_ice': ({'max_hp': 0.8, 'def': 0.5, 'walk_speed': -0.5}, 39, 2),
    'bee_stinger': ({'poison': 0.8, 'int': 0.5, 'max_hp': -0.5}, 3, 1),
    'bitter_root': ({'crit_damage': 0.8, 'hp_regen': 0.5, 'mana_regen': -0.5}, 1, 0),
    'boat_splinter': ({'str': 1.0}, 46, 1),
    'coffin_plank': ({'def': 0.8, 'life_steal': 0.5, 'hp_regen': -0.5}, 40, 1),
    'cursed_straw': ({'dex': 0.8, 'loot_bonus': 0.5, 'max_hp': -0.5}, 4, 1),   # 盗み → 落とし物の量(盗みは消した。依頼者 2026-12-09)
    'deer_antler': ({'def': 1.0}, 12, 1),
    'drowned_weed': ({'max_mana': 0.8, 'mana_regen': 0.5, 'walk_speed': -0.5}, 45, 1),
    'ferry_coin': ({'loot_bonus': 0.8, 'dex': 0.5}, 43, 1),
    'fire_plume': ({'melee_pct': 0.8, 'exploding': 0.5, 'def': -0.5}, 25, 1),
    'frost_fang': ({'dex': 0.8, 'melee_raw': 0.5}, 31, 1),
    'frost_petal': ({'mana_regen': 0.8, 'spell_cost_1': 0.5, 'hp_regen': -0.5}, 33, 1),
    'glass_fin': ({'crit_damage': 0.8, 'attack_speed': 0.5, 'max_hp': -0.5}, 21, 1),
    'heartwood': ({'max_hp': 0.8, 'hp_regen': 0.5}, 17, 2),
    'ibex_horn': ({'def': 0.8, 'thorns': 0.5, 'agi': -0.5}, 33, 1),
    'lantern_glass': ({'xp_bonus': 0.8, 'agi': 0.5}, 41, 1),
    'leopard_pelt': ({'agi': 0.8, 'walk_speed': 0.5, 'def': -0.5}, 35, 1),
    'mirage_fur': ({'agi': 0.8, 'spell_pct': 0.5}, 22, 1),
    'moss_pelt': ({'agi': 1.0}, 11, 1),
    'peat_lump': ({'max_hp': 0.8, 'thorns': 0.5, 'walk_speed': -0.5}, 43, 1),
    'puppet_string': ({'crit_damage': 0.8, 'mana_steal': 0.5, 'def': -0.5}, 48, 2),
    'salt_crystal': ({'def': 0.8, 'max_mana': 0.5}, 23, 0),
    'spider_silk': ({'dex': 0.8, 'poison': 0.5}, 15, 1),
    'spore_sac': ({'int': 0.8, 'poison': 0.5, 'max_hp': -0.5}, 13, 1),
    'sun_petal': ({'max_mana': 0.8, 'spell_pct': 0.5}, 1, 0),
    'toad_eye': ({'int': 0.8, 'spell_raw': 0.5, 'def': -0.5}, 44, 1),
    'warlord_badge': ({'str': 0.8, 'max_hp': 0.5, 'spell_pct': -0.5}, 9, 2),
    'wolf_fang': ({'str': 0.8, 'melee_raw': 0.5}, 3, 1),
    # 珍しい魚(2026-12-13。レベル = 釣れる地域のレベル、★2。行は魚の形から: 速い・大きい・毒の茸・凍える・光る など。私の判断の初期値)
    'rare_flounder': ({'agi': 0.8, 'walk_speed': 0.5}, 5, 2),
    'rare_pike': ({'str': 0.8, 'melee_raw': 0.5}, 5, 2),
    'rare_blossom_bass': ({'hp_regen': 0.8, 'max_hp': 0.5}, 15, 2),
    'rare_spore_stalker': ({'poison': 0.8, 'int': 0.5, 'max_hp': -0.5}, 15, 2),
    'rare_sturgeon': ({'def': 0.8, 'max_hp': 0.5, 'walk_speed': -0.5}, 15, 2),
    'rare_mirage_catfish': ({'agi': 0.8, 'spell_pct': 0.5}, 25, 2),
    'rare_sand_tiger_shark': ({'crit_damage': 0.8, 'melee_pct': 0.5, 'def': -0.5}, 25, 2),
    'rare_frostbite_flounder': ({'mana_regen': 0.8, 'max_mana': 0.5}, 35, 2),
    'rare_crystalline_carp': ({'def': 0.8, 'thorns': 0.5}, 35, 2),
    'rare_slimy_salmon': ({'life_steal': 0.8, 'hp_regen': 0.5, 'agi': -0.5}, 45, 2),
    'rare_luminescent_jellyfish': ({'spell_raw': 0.8, 'max_mana': 0.5}, 45, 2),
    'rare_chasm_eel': ({'attack_speed': 0.8, 'dex': 0.5, 'max_hp': -0.5}, 45, 2),
    'bison_crystal': ({'def': 0.5}, 9, 2),
    'buyer_coin': ({'loot_bonus': 0.5}, 36, 2),
    'chief_shard': ({'walk_speed': 0.5}, 7, 3),
    'coin_mold': ({'loot_bonus': 0.5}, 26, 2),   # 盗み → 落とし物の量(2026-12-09)
    'gale_core': ({'attack_speed': 0.5}, 9, 3),
    'glow_moss': ({'mana_regen': 0.5}, 1, 0),
    'old_coin': ({'xp_bonus': 0.5}, 23, 1),
    'seal_key_shard': ({'spell_cost_1': 0.5}, 38, 2),
    'slime_gel': ({'hp_regen': 0.5}, 1, 1),
    'spirit_seed': ({'spell_pct': 0.5}, 20, 3),
    'tree_sap': ({'max_hp': 0.5}, 1, 0),
    'vessel_shard': ({'max_mana': 0.5}, 24, 1),
    'wish_shard': ({'int': 0.5}, 18, 2),
    'wisp_ember': ({'exploding': 0.5}, 15, 1),
    'worm_fang': ({'melee_raw': 0.5}, 36, 3),
    'wyvern_scale': ({'crit_damage': 0.5}, 40, 3),
    # ファンタジーの敵(2026-12-10)。レベル = 落とす敵の一番低いレベル、★ = 雑魚 1・精鋭 2
    'rock_core': ({'def': 0.8, 'max_hp': 0.5, 'walk_speed': -0.5}, 3, 1),
    'pixie_wing': ({'mana_regen': 0.8, 'spell_pct': 0.5}, 1, 1),
    'mandrake_root': ({'int': 0.8, 'hp_regen': 0.5, 'walk_speed': -0.5}, 1, 1),
    'mimic_tooth': ({'loot_bonus': 0.5}, 9, 2),
    'dryad_bark': ({'max_hp': 0.8, 'hp_regen': 0.5, 'agi': -0.5}, 10, 1),
    'centaur_fletching': ({'dex': 0.8, 'attack_speed': 0.5}, 10, 1),
    'unicorn_horn': ({'spell_pct': 0.5}, 20, 2),
    'djinn_orb': ({'spell_pct': 0.8, 'max_mana': 0.5, 'max_hp': -0.5}, 20, 1),
    'golem_glass': ({'def': 0.8, 'thorns': 0.5, 'walk_speed': -0.5}, 22, 1),
    'lamia_scale': ({'agi': 0.8, 'crit_damage': 0.5, 'def': -0.5}, 20, 1),
    'manticore_stinger': ({'poison': 0.5}, 23, 2),
    'ifrit_ember': ({'melee_pct': 0.8, 'exploding': 0.5, 'mana_regen': -0.5}, 26, 1),
    'rime_core': ({'max_mana': 0.8, 'spell_raw': 0.5}, 31, 1),
    'harpy_quill': ({'agi': 0.8, 'walk_speed': 0.5, 'max_hp': -0.5}, 30, 1),
    'griffon_feather': ({'walk_speed': 0.5}, 31, 2),
    'gargoyle_obsidian': ({'def': 0.8, 'crit_damage': 0.5, 'agi': -0.5}, 34, 1),
    'giant_beard': ({'max_hp': 0.5}, 38, 2),
    'chimera_mane': ({'str': 0.5}, 17, 2),
    'troll_hide': ({'max_hp': 0.8, 'hp_regen': 0.5, 'walk_speed': -0.5}, 44, 1),
    'banshee_veil': ({'max_mana': 0.8, 'mana_steal': 0.5, 'def': -0.5}, 46, 1),
    'lich_phylactery': ({'mana_steal': 0.5}, 42, 2),
    'hydra_fang': ({'poison': 0.5}, 43, 2),
    # 素材を落とさなかった 13 体の素材(2026-12-14。依頼者の指示「無かったモンスターには新しいドロップアイテムつくってつけて」。名前・行・形は私の判断。雑魚は補助、精鋭は触媒)
    'goblin_tooth': ({'str': 0.8, 'loot_bonus': 0.5, 'def': -0.5}, 7, 1),
    'golden_feather': ({'loot_bonus': 0.8, 'agi': 0.5, 'max_hp': -0.5}, 1, 1),
    'beetle_horn': ({'def': 0.8, 'thorns': 0.5, 'agi': -0.5}, 14, 1),
    'queen_silk': ({'dex': 0.5}, 18, 2),
    'knight_plume': ({'def': 0.5}, 28, 2),
    'fist_core': ({'str': 0.5}, 30, 2),
    'violin_string': ({'attack_speed': 0.5}, 46, 2),
    'horn_reed': ({'max_mana': 0.5}, 46, 2),
    'harp_chime': ({'mana_regen': 0.5}, 46, 2),
    'ember_page': ({'int': 0.8, 'spell_pct': 0.5, 'max_hp': -0.5}, 52, 1),
    'bone_quill': ({'max_mana': 0.8, 'mana_regen': 0.5, 'def': -0.5}, 55, 1),
    'coin_bone': ({'dex': 0.8, 'loot_bonus': 0.5, 'max_hp': -0.5}, 54, 1),
    'ash_bone': ({'max_hp': 0.8, 'def': 0.5, 'walk_speed': -0.5}, 56, 1),
}

# 材料を使える物(Wynncraft と同じく材料ごとに決まっている。Wynncraft は 1 つだけが 54%・2 つが 37%。依頼者の指示 2026-11-16)。
# weapon・armor・accessory・potion・food。中身は私の判断の初期値(牙・角・羽は武器や防具、硬貨・硝子・欠片は装飾品、草・茸は薬や料理)。
ING_CRAFTS = {
    'ape_ice': ['armor'], 'bee_stinger': ['weapon', 'potion'], 'bitter_root': ['potion', 'food'], 'boat_splinter': ['weapon'],
    'coffin_plank': ['armor'], 'cursed_straw': ['accessory'], 'deer_antler': ['armor'], 'drowned_weed': ['potion'],
    'ferry_coin': ['accessory'], 'fire_plume': ['weapon'], 'frost_fang': ['weapon'], 'frost_petal': ['potion', 'accessory'],
    'glass_fin': ['weapon'], 'heartwood': ['armor', 'food'], 'ibex_horn': ['armor'], 'lantern_glass': ['accessory'],
    'leopard_pelt': ['armor'], 'mirage_fur': ['armor', 'accessory'], 'moss_pelt': ['weapon', 'armor'], 'peat_lump': ['armor', 'food'],
    'puppet_string': ['weapon', 'accessory'], 'salt_crystal': ['accessory', 'food'], 'spider_silk': ['weapon', 'armor'],
    'spore_sac': ['potion'], 'sun_petal': ['potion', 'food'], 'toad_eye': ['weapon', 'potion'], 'warlord_badge': ['armor', 'accessory'],
    'wolf_fang': ['weapon', 'food'],
    'rare_flounder': ['armor', 'food'], 'rare_pike': ['weapon', 'food'], 'rare_blossom_bass': ['armor', 'food'], 'rare_spore_stalker': ['weapon', 'food'],
    'rare_sturgeon': ['armor', 'food'], 'rare_mirage_catfish': ['accessory', 'food'], 'rare_sand_tiger_shark': ['weapon', 'food'],
    'rare_frostbite_flounder': ['accessory', 'food'], 'rare_crystalline_carp': ['armor', 'food'], 'rare_slimy_salmon': ['weapon', 'food'],
    'rare_luminescent_jellyfish': ['accessory', 'food'], 'rare_chasm_eel': ['weapon', 'food'],
    'bison_crystal': ['armor', 'accessory'], 'buyer_coin': ['accessory'], 'chief_shard': ['weapon', 'armor'], 'coin_mold': ['accessory'],
    'gale_core': ['weapon'], 'glow_moss': ['potion', 'food'], 'old_coin': ['accessory'], 'seal_key_shard': ['weapon', 'accessory'],
    'slime_gel': ['potion', 'food'], 'spirit_seed': ['potion'], 'tree_sap': ['weapon', 'armor', 'food'], 'vessel_shard': ['armor'],
    'wish_shard': ['accessory', 'potion'], 'wisp_ember': ['weapon', 'potion'], 'worm_fang': ['weapon'], 'wyvern_scale': ['weapon', 'armor'],
    # ファンタジーの敵(2026-12-10)
    'rock_core': ['armor'],
    'pixie_wing': ['potion', 'accessory'],
    'mandrake_root': ['potion', 'food'],
    'mimic_tooth': ['accessory'],
    'dryad_bark': ['armor'],
    'centaur_fletching': ['weapon'],
    'unicorn_horn': ['weapon', 'accessory'],
    'djinn_orb': ['accessory'],
    'golem_glass': ['armor'],
    'lamia_scale': ['armor'],
    'manticore_stinger': ['weapon'],
    'ifrit_ember': ['weapon'],
    'rime_core': ['potion', 'accessory'],
    'harpy_quill': ['armor', 'accessory'],
    'griffon_feather': ['armor'],
    'gargoyle_obsidian': ['armor', 'weapon'],
    'giant_beard': ['armor'],
    'chimera_mane': ['weapon', 'armor'],
    'troll_hide': ['armor'],
    'banshee_veil': ['armor', 'accessory'],
    'lich_phylactery': ['accessory', 'potion'],
    'hydra_fang': ['weapon'],
    # 素材を落とさなかった 13 体の素材(2026-12-14。依頼者の指示「無かったモンスターには新しいドロップアイテムつくってつけて」。名前・行・形は私の判断。雑魚は補助、精鋭は触媒)
    'goblin_tooth': ['weapon'],
    'golden_feather': ['accessory'],
    'beetle_horn': ['armor'],
    'queen_silk': ['armor', 'accessory'],
    'knight_plume': ['armor'],
    'fist_core': ['weapon'],
    'violin_string': ['weapon'],
    'horn_reed': ['accessory', 'potion'],
    'harp_chime': ['accessory'],
    'ember_page': ['weapon', 'accessory'],
    'bone_quill': ['accessory', 'potion'],
    'coin_bone': ['weapon', 'accessory'],
    'ash_bone': ['armor'],
}
# 要求ステータス(Wynncraft の材料の itemOnlyIDs の要求。公式 API の Lv1〜80 の装備用の材料 669 個から当てはめた。2026-11-16):
#   付くのは「良い行が 2 つ以上で Lv21 以上」か「★3」(Wynncraft: Lv1〜20 はほぼ無く、Lv21 以上で 3〜8 割)。
#   量 = (3 + 0.12 × レベル) × ★の倍率(★0 1.0・★1 1.2・★2 1.4・★3 2.2)。Wynncraft の中央値(Lv30 の ★1 で 8、Lv50 の ★3 で 20 前後)。
#   どのステータスかは一番重い良い行から(ステータスそのもの、近接・固定の傷 → 筋力、クリティカル・毒・速さ → 技量、スキル・マナ → 知力、体力・反撃 → 防御、ほか → 敏捷)。
STAR_REQ = {0: 1.0, 1: 1.2, 2: 1.4, 3: 2.2}
REQ_STAT = {'str': 'str', 'dex': 'dex', 'int': 'int', 'def': 'def', 'agi': 'agi', 'melee_pct': 'str', 'melee_raw': 'str', 'life_steal': 'str',
            'crit_damage': 'dex', 'poison': 'dex', 'attack_speed': 'dex', 'stealing': 'dex', 'spell_pct': 'int', 'spell_raw': 'int',
            'spell_cost_1': 'int', 'max_mana': 'int', 'mana_regen': 'int', 'mana_steal': 'int', 'max_hp': 'def', 'hp_regen': 'def',
            'thorns': 'def', 'exploding': 'str', 'walk_speed': 'agi', 'xp_bonus': 'agi', 'loot_bonus': 'agi'}


def ing_req(ids, level, stars):
    good = [(v, k) for k, v in ids.items() if v > 0]
    if not good or not (len(good) >= 2 and level > 20 or stars == 3):
        return {}
    stat = REQ_STAT[max(good)[1]]
    return {stat: round((3 + 0.12 * level) * STAR_REQ[stars])}


# 素材のアイテムの絵(バニラの絵を指す)
MATERIAL_ICONS = {
    'iron_ore': 'minecraft:item/raw_iron', 'sylvan_ore': 'minecraft:item/raw_copper', 'quartz_gem': 'minecraft:item/quartz',
    'moss_crystal': 'minecraft:item/amethyst_shard', 'oak_timber': 'minecraft:block/stripped_oak_log', 'elder_timber': 'minecraft:block/stripped_dark_oak_log',
    'meadow_herb': 'minecraft:block/lily_of_the_valley', 'forest_herb': 'minecraft:block/torchflower', 'wild_mushroom': 'minecraft:block/red_mushroom',
    'cypress_timber': 'minecraft:block/stripped_mangrove_log', 'marsh_meat': 'minecraft:item/rabbit',
    'game_meat': 'minecraft:item/beef', 'venison': 'minecraft:item/mutton', 'sun_petal': 'minecraft:block/sunflower_front',
    'bitter_root': 'minecraft:block/hanging_roots', 'tree_sap': 'minecraft:item/honey_bottle', 'slime_gel': 'minecraft:item/slime_ball',
    'glow_moss': 'minecraft:block/glow_lichen',
    'fir_timber': 'minecraft:block/stripped_spruce_log', 'snow_herb': 'minecraft:block/blue_orchid', 'mountain_meat': 'minecraft:item/porkchop',
    'sunsteel_ore': 'minecraft:item/raw_gold', 'palm_timber': 'minecraft:block/stripped_jungle_log', 'desert_glass': 'minecraft:item/prismarine_crystals',
    'desert_herb': 'minecraft:block/acacia_sapling', 'dune_meat': 'minecraft:item/rabbit',
    # ファンタジーの敵の素材(2026-12-10): 絵は tools/item_shape_zero の形を色替え(item_art4 が書く)
    'rock_core': 'mmmo:item/rock_core',
    'pixie_wing': 'mmmo:item/pixie_wing',
    'mandrake_root': 'mmmo:item/mandrake_root',
    'mimic_tooth': 'mmmo:item/mimic_tooth',
    'dryad_bark': 'mmmo:item/dryad_bark',
    'centaur_fletching': 'mmmo:item/centaur_fletching',
    'unicorn_horn': 'mmmo:item/unicorn_horn',
    'djinn_orb': 'mmmo:item/djinn_orb',
    'golem_glass': 'mmmo:item/golem_glass',
    'lamia_scale': 'mmmo:item/lamia_scale',
    'manticore_stinger': 'mmmo:item/manticore_stinger',
    'ifrit_ember': 'mmmo:item/ifrit_ember',
    'rime_core': 'mmmo:item/rime_core',
    'harpy_quill': 'mmmo:item/harpy_quill',
    'griffon_feather': 'mmmo:item/griffon_feather',
    'gargoyle_obsidian': 'mmmo:item/gargoyle_obsidian',
    'giant_beard': 'mmmo:item/giant_beard',
    'chimera_mane': 'mmmo:item/chimera_mane',
    'troll_hide': 'mmmo:item/troll_hide',
    'banshee_veil': 'mmmo:item/banshee_veil',
    'lich_phylactery': 'mmmo:item/lich_phylactery',
    'hydra_fang': 'mmmo:item/hydra_fang',
    # 素材を落とさなかった 13 体の素材(2026-12-14。依頼者の指示「無かったモンスターには新しいドロップアイテムつくってつけて」。名前・行・形は私の判断。雑魚は補助、精鋭は触媒)
    'goblin_tooth': 'mmmo:item/goblin_tooth',
    'golden_feather': 'mmmo:item/golden_feather',
    'beetle_horn': 'mmmo:item/beetle_horn',
    'queen_silk': 'mmmo:item/queen_silk',
    'knight_plume': 'mmmo:item/knight_plume',
    'fist_core': 'mmmo:item/fist_core',
    'violin_string': 'mmmo:item/violin_string',
    'horn_reed': 'mmmo:item/horn_reed',
    'harp_chime': 'mmmo:item/harp_chime',
    'ember_page': 'mmmo:item/ember_page',
    'bone_quill': 'mmmo:item/bone_quill',
    'coin_bone': 'mmmo:item/coin_bone',
    'ash_bone': 'mmmo:item/ash_bone',
}

# ---- 薬と料理: アイテム → (名前, 絵)。薬は瓶の中身を色で塗る(client/CraftColors)
BREWS = {
    'heal_tonic': ('回復薬', None), 'mana_tonic': ('マナ薬', None), 'cure_tonic': ('治療薬', None),
    'grilled_meat': ('焼き肉', 'minecraft:item/cooked_beef'), 'grilled_fish': ('焼き魚', 'minecraft:item/cooked_cod'),
    'mushroom_soup': ('茸のスープ', 'minecraft:item/mushroom_stew'), 'herb_porridge': ('薬草粥', 'minecraft:item/rabbit_stew'),
    # グラシエの村の限定のレシピの料理(RECIPE_UNLOCK の依頼を終えると作れる。2026-11-15)
    'serak_tea': ('僧院のバター茶', 'minecraft:item/milk_bucket'), 'findel_stew': ('野営の鍋', 'minecraft:item/rabbit_stew'),
    'isholt_smoked': ('氷室の燻し肉', 'minecraft:item/cooked_porkchop'), 'tarun_cheese': ('天幕の香草チーズ', 'minecraft:item/bread'),
    'kaldra_jerky': ('狼煙番の辛い干し肉', 'minecraft:item/cooked_mutton'),
    # 嗜好品(依頼者の決定 2026-11-14)
    'herb_tea': ('香草茶', 'minecraft:item/beetroot_soup'), 'mushroom_cookie': ('茸の焼き菓子', 'minecraft:item/cookie'),
    # ザハラの店の限定の薬と食事(作れない。中身は economy/TownServices.specialBrew)
    'caravan_stew': ('隊商の香辛料煮込み', 'minecraft:item/beetroot_soup'), 'sandward_tea': ('砂除けの茶', 'minecraft:item/honey_bottle'),
    'spring_elixir': ('湧き水の霊薬', 'minecraft:item/dragon_breath'),
    # カルムの村の限定のレシピの料理(RECIPE_UNLOCK の依頼を終えると作れる)
    'hufra_roast': ('竪穴の蒸し焼き', 'minecraft:item/cooked_mutton'), 'garfa_cake': ('穀倉の麦菓子', 'minecraft:item/cookie'),
    'azal_jerky': ('遊牧の干し肉', 'minecraft:item/dried_kelp'), 'hawa_tea': ('風の塔の香草茶', 'minecraft:item/ominous_bottle'),
    'selka_tonic': ('発掘隊の薬草酒', 'minecraft:item/experience_bottle'),
    # エルダの村の限定のレシピの料理(RECIPE_UNLOCK の依頼を終えると作れる)
    'canopia_glaze': ('梢の樹蜜焼き', 'minecraft:item/cooked_porkchop'), 'noll_stew': ('穴蔵の根菜煮', 'minecraft:item/rabbit_stew'),
    'ashibe_smoked': ('池の燻し魚', 'minecraft:item/cooked_salmon'), 'sumika_skewer': ('炭火の串焼き', 'minecraft:item/cooked_chicken'),
}

# ---- レシピ: 名前 → (系統, できる物, 種類, 主の種類, 主の数, 料理の効き目, 経験)
RECIPES = {
    'smith_sword': ('smith', 'mmmo:sword', 'gear', 'metal', 3, None, 14),
    'smith_spear': ('smith', 'mmmo:spear', 'gear', 'metal', 3, None, 14),
    'smith_dagger': ('smith', 'mmmo:dagger', 'gear', 'metal', 2, None, 12),
    'smith_staff': ('smith', 'mmmo:staff', 'gear', 'wood', 3, None, 14),
    'smith_bow': ('smith', 'mmmo:bow', 'gear', 'wood', 3, None, 14),
    'smith_helm': ('smith', 'mmmo:helm', 'gear', 'metal', 2, None, 10),
    'smith_armor': ('smith', 'mmmo:armor', 'gear', 'metal', 4, None, 16),
    'smith_greaves': ('smith', 'mmmo:greaves', 'gear', 'metal', 3, None, 12),
    'smith_boots': ('smith', 'mmmo:boots', 'gear', 'metal', 2, None, 10),
    # 盾(依頼者の決定 2026-11-17: 騎士だけ・最大HPだけ・製作だけ。バニラの盾に装備の記録を付ける。Gear.shieldHp)
    'smith_shield': ('smith', 'minecraft:shield', 'gear', 'metal', 3, None, 12),
    'jewel_ring': ('jewel', 'mmmo:ring', 'gear', 'gem', 2, None, 12),
    'jewel_necklace': ('jewel', 'mmmo:necklace', 'gear', 'gem', 3, None, 14),
    'jewel_bracelet': ('jewel', 'mmmo:bracelet', 'gear', 'gem', 2, None, 12),
    'alchemy_heal': ('alchemy', 'mmmo:heal_tonic', 'heal', 'herb', 2, None, 8),
    'alchemy_mana': ('alchemy', 'mmmo:mana_tonic', 'mana', 'herb', 2, None, 8),
    'alchemy_cure': ('alchemy', 'mmmo:cure_tonic', 'cure', 'herb', 1, None, 6),
    'cooking_meat': ('cooking', 'mmmo:grilled_meat', 'meal', 'meat', 1, 'attack', 8),
    'cooking_fish': ('cooking', 'mmmo:grilled_fish', 'meal', 'fish', 1, 'crit_chance', 8),
    'cooking_soup': ('cooking', 'mmmo:mushroom_soup', 'meal', 'mushroom', 2, 'mana_regen', 8),
    'cooking_porridge': ('cooking', 'mmmo:herb_porridge', 'meal', 'herb', 2, 'hp', 8),
    # グラシエの村の限定のレシピ(依頼者の決定 2026-11-15: カルム・エルダと同じ型)
    'cooking_serak_tea': ('cooking', 'mmmo:serak_tea', 'meal', 'herb', 2, 'mana', 12),
    'cooking_findel_stew': ('cooking', 'mmmo:findel_stew', 'meal', 'meat', 2, 'hp', 12),
    'cooking_isholt_smoked': ('cooking', 'mmmo:isholt_smoked', 'meal', 'meat', 2, 'reduction', 12),
    'cooking_tarun_cheese': ('cooking', 'mmmo:tarun_cheese', 'meal', 'herb', 2, 'crit_damage', 12),
    'cooking_kaldra_jerky': ('cooking', 'mmmo:kaldra_jerky', 'meal', 'meat', 1, 'crit_chance', 12),
    # カルムの村の限定のレシピ(依頼者の決定 2026-11-14)。ほかの料理に無い効き目
    'cooking_hufra_roast': ('cooking', 'mmmo:hufra_roast', 'meal', 'meat', 2, 'reduction', 12),
    'cooking_garfa_cake': ('cooking', 'mmmo:garfa_cake', 'meal', 'herb', 2, 'mana', 12),
    'cooking_azal_jerky': ('cooking', 'mmmo:azal_jerky', 'meal', 'meat', 1, 'speed', 12),
    'cooking_hawa_tea': ('cooking', 'mmmo:hawa_tea', 'meal', 'herb', 2, 'evasion', 12),
    'cooking_selka_tonic': ('cooking', 'mmmo:selka_tonic', 'meal', 'herb', 2, 'spell', 12),
    # エルダの村の限定のレシピ(依頼者の決定 2026-11-14: カルムと同じ型)。アシベのドッジはカルムのハワと同じ(料理の効き目は 12 種で、残りが 3 つ)
    'cooking_canopia_glaze': ('cooking', 'mmmo:canopia_glaze', 'meal', 'meat', 2, 'crit_damage', 10),
    'cooking_noll_stew': ('cooking', 'mmmo:noll_stew', 'meal', 'herb', 2, 'heal', 10),
    'cooking_ashibe_smoked': ('cooking', 'mmmo:ashibe_smoked', 'meal', 'fish', 2, 'evasion', 10),
    'cooking_sumika_skewer': ('cooking', 'mmmo:sumika_skewer', 'meal', 'meat', 1, 'cooldown', 10),
    'cooking_tea': ('cooking', 'mmmo:herb_tea', 'meal', 'herb', 1, 'speed', 6),
    'cooking_cookie': ('cooking', 'mmmo:mushroom_cookie', 'meal', 'mushroom', 1, 'evasion', 6),
}
# 限定のレシピ: レシピ → 終えると作れるようになる依頼(tools/gen_story_glacier.py の依頼の名前)
RECIPE_UNLOCK = {'cooking_serak_tea': 'recipe_serak', 'cooking_findel_stew': 'recipe_findel', 'cooking_isholt_smoked': 'recipe_isholt',
                 'cooking_tarun_cheese': 'recipe_tarun', 'cooking_kaldra_jerky': 'recipe_kaldra'}

# ---- 料理の栄養の群(指示書「食事」: 穀物 grain・肉と魚 protein・野菜と果物 produce・嗜好品 treat。craft/Meals)
NUTRITION = {
    'cooking_meat': 'protein', 'cooking_fish': 'protein', 'cooking_soup': 'produce', 'cooking_porridge': 'grain',
    'cooking_tea': 'treat', 'cooking_cookie': 'treat',
    # カルムとエルダの村の限定のレシピ(gameplay-calm)
    'cooking_hufra_roast': 'protein', 'cooking_garfa_cake': 'grain', 'cooking_azal_jerky': 'protein', 'cooking_hawa_tea': 'treat', 'cooking_selka_tonic': 'treat',
    'cooking_canopia_glaze': 'protein', 'cooking_noll_stew': 'produce', 'cooking_ashibe_smoked': 'protein', 'cooking_sumika_skewer': 'protein',
}
# 限定のレシピ: レシピ → 終えると作れるようになる依頼(tools/gen_story.py の依頼の名前)
RECIPE_UNLOCK.update({'cooking_hufra_roast': 'recipe_hufra', 'cooking_garfa_cake': 'recipe_garfa', 'cooking_azal_jerky': 'recipe_azal',
                 'cooking_hawa_tea': 'recipe_hawa', 'cooking_selka_tonic': 'recipe_selka',
                 'cooking_canopia_glaze': 'recipe_canopia', 'cooking_noll_stew': 'recipe_noll', 'cooking_ashibe_smoked': 'recipe_ashibe',
                 'cooking_sumika_skewer': 'recipe_sumika'})  # 上のグラシエの分を消さない

# ---- 採集ポイント: ブロック → (名前, 植物の形か, 絵(ある・採り尽くした), 取れ高, 戻る時間 tick)
# 絵: ('cube', 全面) / ('column', 横, 上下) / ('cross', 絵)
NODES = {
    'iron_vein': ('鉄の鉱脈', False, (('cube', 'minecraft:block/iron_ore'), ('cube', 'minecraft:block/cobblestone')),
                  [('mmmo:iron_ore', 1, 2, 1.0), ('mmmo:quartz_gem', 1, 1, 0.6)], 1200),   # 石英 0.3 → 0.6(依頼者の指示 2026-11-27)
    'sylvan_vein': ('森鉄の鉱脈', False, (('cube', 'minecraft:block/deepslate_copper_ore'), ('cube', 'minecraft:block/cobbled_deepslate')),
                    [('mmmo:sylvan_ore', 1, 2, 1.0), ('mmmo:moss_crystal', 1, 1, 0.15)], 1200),
    'crystal_cluster': ('紫晶の群れ', True, (('cross', 'minecraft:block/amethyst_cluster'), ('cross', 'minecraft:block/small_amethyst_bud')),
                        [('mmmo:moss_crystal', 1, 2, 1.0)], 1800),
    'oak_stump': ('樫の切り株', False, (('column', 'minecraft:block/oak_log', 'minecraft:block/oak_log_top'),
                                       ('column', 'minecraft:block/stripped_oak_log', 'minecraft:block/stripped_oak_log_top')),
                  [('mmmo:oak_timber', 1, 2, 1.0), ('mmmo:tree_sap', 1, 1, 0.25)], 1200),
    'elder_stump': ('古樫の切り株', False, (('column', 'minecraft:block/dark_oak_log', 'minecraft:block/dark_oak_log_top'),
                                           ('column', 'minecraft:block/stripped_dark_oak_log', 'minecraft:block/stripped_dark_oak_log_top')),
                    [('mmmo:elder_timber', 1, 2, 1.0), ('mmmo:tree_sap', 1, 1, 0.3), ('mmmo:heartwood', 1, 1, 0.05)], 1200),
    'meadow_herbs': ('野の薬草の茂み', True, (('cross', 'minecraft:block/sweet_berry_bush_stage3'), ('cross', 'minecraft:block/sweet_berry_bush_stage1')),
                     [('mmmo:meadow_herb', 1, 2, 1.0), ('mmmo:sun_petal', 1, 1, 0.35)], 1200),
    'forest_herbs': ('森の薬草の茂み', True, (('cross', 'minecraft:block/torchflower'), ('cross', 'minecraft:block/dead_bush')),
                     [('mmmo:forest_herb', 1, 2, 1.0), ('mmmo:sun_petal', 1, 1, 0.2), ('mmmo:bitter_root', 1, 1, 0.3), ('mmmo:glow_moss', 1, 1, 0.15)], 1200),
    'mushroom_patch': ('茸の群れ', True, (('cross', 'minecraft:block/red_mushroom'), ('cross', 'minecraft:block/dead_bush')),
                       [('mmmo:wild_mushroom', 1, 2, 1.0), ('mmmo:glow_moss', 1, 1, 0.25)], 1200),
    # グラシエ山脈(P4)
    'frost_vein': ('氷鋼の鉱脈', False, (('cube', 'minecraft:block/deepslate_iron_ore'), ('cube', 'minecraft:block/cobbled_deepslate')),
                   [('mmmo:frost_ore', 1, 2, 1.0), ('mmmo:frost_crystal', 1, 1, 0.15)], 1200),
    'ice_crystal': ('氷晶の塊', False, (('cube', 'minecraft:block/blue_ice'), ('cube', 'minecraft:block/packed_ice')),
                    [('mmmo:frost_crystal', 1, 2, 1.0)], 1800),
    'fir_stump': ('樅の切り株', False, (('column', 'minecraft:block/spruce_log', 'minecraft:block/spruce_log_top'),
                                       ('column', 'minecraft:block/stripped_spruce_log', 'minecraft:block/stripped_spruce_log_top')),
                  [('mmmo:fir_timber', 1, 2, 1.0), ('mmmo:tree_sap', 1, 1, 0.25)], 1200),
    'snow_herbs': ('雪割草の茂み', True, (('cross', 'minecraft:block/blue_orchid'), ('cross', 'minecraft:block/dead_bush')),
                   [('mmmo:snow_herb', 1, 2, 1.0), ('mmmo:bitter_root', 1, 1, 0.2)], 1200),
    # ノクト湿地(P4)
    'bog_iron_vein': ('沼鉄の鉱脈', False, (('cube', 'minecraft:block/raw_iron_block'), ('cube', 'minecraft:block/packed_mud')),
                      [('mmmo:bog_iron_ore', 1, 2, 1.0), ('mmmo:mourning_jet', 1, 1, 0.15)], 1200),
    'jet_cluster': ('黒玉の塊', False, (('cube', 'minecraft:block/obsidian'), ('cube', 'minecraft:block/mud')),
                    [('mmmo:mourning_jet', 1, 2, 1.0)], 1800),
    'cypress_stump': ('糸杉の切り株', False, (('column', 'minecraft:block/mangrove_log', 'minecraft:block/mangrove_log_top'),
                                             ('column', 'minecraft:block/stripped_mangrove_log', 'minecraft:block/stripped_mangrove_log_top')),
                      [('mmmo:cypress_timber', 1, 2, 1.0), ('mmmo:tree_sap', 1, 1, 0.25)], 1200),
    'marsh_herbs': ('沼の薬草の茂み', True, (('cross', 'minecraft:block/lily_of_the_valley'), ('cross', 'minecraft:block/dead_bush')),
                    [('mmmo:marsh_herb', 1, 2, 1.0), ('mmmo:bitter_root', 1, 1, 0.2)], 1200),
    # カルム荒野(P4。依頼者の指示 2026-11-14: 採集ポイント)
    'sunsteel_vein': ('陽鋼の鉱脈', False, (('cube', 'minecraft:block/gold_ore'), ('cube', 'minecraft:block/sandstone_top')),
                      [('mmmo:sunsteel_ore', 1, 2, 1.0), ('mmmo:desert_glass', 1, 1, 0.15), ('mmmo:old_coin', 1, 1, 0.05)], 1200),
    'palm_stump': ('椰子の切り株', False, (('column', 'minecraft:block/jungle_log', 'minecraft:block/jungle_log_top'),
                                         ('column', 'minecraft:block/stripped_jungle_log', 'minecraft:block/stripped_jungle_log_top')),
                   [('mmmo:palm_timber', 1, 2, 1.0), ('mmmo:tree_sap', 1, 1, 0.3)], 1200),
    'glass_cluster': ('玻璃の塊', False, (('cube', 'minecraft:block/light_blue_stained_glass'), ('cube', 'minecraft:block/sand')),
                      [('mmmo:desert_glass', 1, 2, 1.0), ('mmmo:glass_fin', 1, 1, 0.1)], 1800),
    'desert_herbs': ('荒野の薬草の茂み', True, (('cross', 'minecraft:block/acacia_sapling'), ('cross', 'minecraft:block/dead_bush')),
                     [('mmmo:desert_herb', 1, 2, 1.0), ('mmmo:sun_petal', 1, 1, 0.2), ('mmmo:bitter_root', 1, 1, 0.25)], 1200),
    'salt_crust': ('塩の塊', False, (('cube', 'minecraft:block/calcite'), ('cube', 'minecraft:block/sand')),
                   [('mmmo:salt_crystal', 1, 2, 1.0), ('mmmo:desert_glass', 1, 1, 0.2)], 1200),
}

# ---- 生産台: ブロック → (名前, 系統, 親の模型)
STATIONS = {
    'smith_station': ('鍛冶台', 'smith', 'minecraft:block/smithing_table'),
    'alchemy_station': ('錬金台', 'alchemy', 'minecraft:block/brewing_stand'),
    'cooking_station': ('調理台', 'cooking', 'minecraft:block/smoker'),
    'jewel_station': ('細工台', 'jewel', 'minecraft:block/cartography_table'),
}

# ---- 敵の落とし物に足す素材: 敵 → [(アイテム, 確率)]
DROPS = {
    'plains_wolf': [('mmmo:game_meat', 0.5)],
    'horned_boar': [('mmmo:game_meat', 0.7), ('mmmo:quartz_tusk', 0.02)],
    'meadow_slime': [('mmmo:slime_gel', 0.5)],
    'horned_deer': [('mmmo:venison', 0.5)],
    # グラシエ山脈(P4)。呼ばれた子は落とさない(MmmoMob.shouldDropLoot)
    'frost_wolf': [('mmmo:frost_fang', 0.6)],
    'ice_ibex': [('mmmo:ibex_horn', 0.6), ('mmmo:mountain_meat', 0.6)],
    'snow_leopard': [('mmmo:leopard_pelt', 0.6), ('mmmo:mountain_meat', 0.3)],
    'frost_sprite': [('mmmo:frost_petal', 0.6)],
    'frozen_keeper': [('mmmo:seal_key_shard', 0.5)],
    'key_hunter': [('mmmo:buyer_coin', 0.4)],
    'hunter_captain': [('mmmo:buyer_coin', 1.0), ('mmmo:seal_key_shard', 0.3)],
    'ice_ape': [('mmmo:ape_ice', 0.8), ('mmmo:mountain_meat', 0.5)],
    'frost_wyvern': [('mmmo:wyvern_scale', 1.0)],
    'glacier_worm': [('mmmo:worm_fang', 1.0)],
    # ノクト湿地(P4)
    'eye_toad': [('mmmo:marsh_meat', 0.5)],
    'coffin_turtle': [('mmmo:marsh_meat', 0.5)],
    # ノクトの祭壇の捧げ物(2%)と、祭壇の主の落とし物(地域の敵の素材と願いの欠片)
    'lantern_heron': [],
    'rotten_boatman': [],
    'endless_procession': [('mmmo:lantern_glass', 1.0), ('mmmo:peat_lump', 0.5), ('mmmo:wish_shard', 0.5)],
    'bell_hermit': [('mmmo:coffin_plank', 1.0), ('mmmo:drowned_weed', 0.5), ('mmmo:wish_shard', 0.5)],
    'grudge_whale': [('mmmo:boat_splinter', 1.0), ('mmmo:ferry_coin', 0.5), ('mmmo:wish_shard', 0.5)],
    'scarecrow': [('mmmo:cursed_straw', 0.5)],
    'flower_bee': [('mmmo:bee_stinger', 0.5)],
    'goblin_warlord': [('mmmo:warlord_badge', 0.6)],
    'crystal_bison': [('mmmo:bison_crystal', 0.6), ('mmmo:game_meat', 0.8)],
    'goblin_chief': [('mmmo:chief_shard', 1.0)],
    # カルム荒野(P4)。呼ばれた子・幻は落とさない(MmmoMob.shouldDropLoot)
    'sand_swimmer': [('mmmo:glass_fin', 0.6), ('mmmo:dune_meat', 0.5)],
    'salt_scorpion': [('mmmo:salt_crystal', 0.6)],
    'great_salt_scorpion': [('mmmo:salt_crystal', 1.0)],
    'coin_jackal': [('mmmo:old_coin', 0.6), ('mmmo:dune_meat', 0.5)],
    'coin_scarab': [('mmmo:old_coin', 0.8)],
    'bandit': [('mmmo:old_coin', 0.4)],
    'bandit_chief': [('mmmo:coin_mold', 1.0), ('mmmo:old_coin', 1.0)],
    'dust_wraith': [('mmmo:vessel_shard', 0.4)],
    'urn_guard': [('mmmo:vessel_shard', 0.6)],
    'mirage_fox': [('mmmo:mirage_fur', 0.6)],
    'fire_vulture': [('mmmo:fire_plume', 0.6)],
    'bandit_lord': [('mmmo:coin_mold', 1.0), ('mmmo:old_coin', 1.0), ('mmmo:vessel_shard', 0.5)],
    'vessel_colossus': [('mmmo:vessel_shard', 1.0), ('mmmo:old_coin', 1.0), ('mmmo:coin_mold', 0.5)],
    # ファンタジーの敵(2026-12-10)。雑魚 60%・精鋭 100%
    'rolling_stone': [('mmmo:rock_core', 0.6)],
    'flower_pixie': [('mmmo:pixie_wing', 0.6)],
    'mandragora': [('mmmo:mandrake_root', 0.6)],
    'chest_mimic': [('mmmo:mimic_tooth', 1.0)],
    'dryad': [('mmmo:dryad_bark', 0.6)],
    'centaur_archer': [('mmmo:centaur_fletching', 0.6)],
    'black_unicorn': [('mmmo:unicorn_horn', 1.0)],
    'lamp_djinn': [('mmmo:djinn_orb', 0.6)],
    'glass_golem': [('mmmo:golem_glass', 0.6)],
    'lamia': [('mmmo:lamia_scale', 0.6)],
    'manticore': [('mmmo:manticore_stinger', 1.0)],
    'ash_ifrit': [('mmmo:ifrit_ember', 0.6)],
    'rime_elemental': [('mmmo:rime_core', 0.6)],
    'blizzard_harpy': [('mmmo:harpy_quill', 0.6)],
    # 素材を落とさなかった 13 体(2026-12-14。依頼者の指示「無かったモンスターには新しいドロップアイテムつくってつけて」。雑魚 60%・精鋭 100%。取り巻きが呼ばれた時は MmmoMob.SUMMONED_DROP を掛ける)
    'goblin': [('mmmo:goblin_tooth', 0.6)],
    'golden_chicken': [('mmmo:golden_feather', 1.0)],
    'horn_beetle': [('mmmo:beetle_horn', 0.6)],
    'queen_spider': [('mmmo:queen_silk', 1.0)],
    'wander_knight': [('mmmo:knight_plume', 1.0)],
    'fist_twin': [('mmmo:fist_core', 1.0)],
    'orchestra_violin': [('mmmo:violin_string', 1.0)],
    'orchestra_horn': [('mmmo:horn_reed', 1.0)],
    'orchestra_harp': [('mmmo:harp_chime', 1.0)],
    'ash_page': [('mmmo:ember_page', 0.6)],
    'page_scribe': [('mmmo:bone_quill', 0.6)],
    'coin_bone_hound': [('mmmo:coin_bone', 0.6)],
    'ash_bone_guard': [('mmmo:ash_bone', 0.6)],
    'griffon': [('mmmo:griffon_feather', 1.0)],
    'obsidian_gargoyle': [('mmmo:gargoyle_obsidian', 0.6)],
    'frost_giant': [('mmmo:giant_beard', 1.0)],
    'chimera': [('mmmo:chimera_mane', 1.0)],
    'mire_troll': [('mmmo:troll_hide', 0.6)],
    'banshee': [('mmmo:banshee_veil', 0.6)],
    'mire_lich': [('mmmo:lich_phylactery', 1.0)],
    'mire_hydra': [('mmmo:hydra_fang', 1.0)],
}

# 場所ごとの変種(2026-12-24。mob/Variants)は元の種類と同じ物を落とす
for _v, _b in {'wind_wolf': 'plains_wolf', 'wheat_wolf': 'plains_wolf', 'scrap_boar': 'horned_boar', 'hive_boar': 'horned_boar', 'lake_wolf': 'frost_wolf', 'mine_wolf': 'frost_wolf', 'jar_bandit': 'bandit', 'hourglass_bandit': 'bandit', 'mesa_jackal': 'coin_jackal', 'bolt_jackal': 'coin_jackal'}.items(): DROPS[_v] = DROPS[_b]

LINES = {'smith': '鍛冶', 'alchemy': '錬金', 'cooking': '料理', 'jewel': '装飾'}
GROUPS = {'metal': '金属', 'wood': '木材', 'gem': '宝石', 'herb': '薬草', 'meat': '肉', 'fish': '魚', 'mushroom': '茸'}
ROLES = {'main': '主の素材', 'supplement': '補助の素材', 'catalyst': '触媒'}
AFFIXES = {'str': '筋力', 'int': '知力', 'dex': '技量', 'def': '防御', 'agi': '敏捷', 'max_hp': '最大HP', 'max_mana': '最大マナ', 'crit_damage': 'クリティカル倍率'}
BUFFS = {'attack': '攻撃力', 'spell': '魔力', 'crit_chance': 'クリティカル率', 'crit_damage': 'クリティカル倍率', 'hp': '最大HP',
         'reduction': '受ける傷の軽減', 'heal': '回復量', 'mana': '最大マナ', 'mana_regen': 'マナの回復', 'cooldown': 'クールタイム',
         'evasion': '回避率', 'speed': '移動速度'}
# 効き目の印の色(CardStat のスート: スペード 赤・クラブ 緑・ハート 桃・ダイヤ 青)
BOON_COLORS = {'attack': (224, 96, 64), 'spell': (224, 96, 64), 'crit_chance': (224, 96, 64), 'crit_damage': (224, 96, 64),
               'hp': (96, 176, 80), 'reduction': (96, 176, 80), 'mana': (224, 112, 160), 'mana_regen': (224, 112, 160),
               'evasion': (80, 160, 224), 'speed': (80, 160, 224)}

UI = {
    'mmmo.craft.make': '作る',
    'mmmo.craft.recipes': 'レシピ',
    'mmmo.craft.prof': '%s 熟練 Lv%s(%s)',
    'mmmo.craft.no_material': '置ける素材が無い',
    'mmmo.craft.made': '%s を作った',
    'mmmo.craft.problem.ok': '作れる(値はばらつく)',
    'mmmo.craft.problem.no_main': 'メインの素材を置く',
    'mmmo.craft.problem.wrong_main': 'このレシピの素材ではない',
    'mmmo.craft.problem.level': '材料のレベルがレシピより高い',
    'mmmo.craft.problem.no_second': 'サブの素材を置く',
    'mmmo.craft.problem.wrong_craft': 'この物には使えない材料がある',
    'mmmo.craft.problem.skill': '熟練が足りない(素材のレベルまで熟練を上げると使える)',   # 2026-11-22
    'mmmo.craft.tip.req': '作った装備の要求: %s',
    'mmmo.craft.craft.weapon': '武器',
    'mmmo.craft.craft.armor': '防具',
    'mmmo.craft.craft.accessory': '装飾品',
    'mmmo.craft.craft.potion': '薬',
    'mmmo.craft.craft.food': '料理',
    'mmmo.gear.req': '要求: %s',
    'mmmo.gear.req_unmet': '要求を満たしていない(効かない)',
    'mmmo.craft.bracket': '%s〜%s',
    'mmmo.craft.problem.wrong_second': 'サブの素材が合わない(種類かレベル)',
    'mmmo.craft.slot.second': 'サブの素材',
    'mmmo.craft.tip.slot.second': 'サブ: %s を 1 つ。★はメインと合わせ、使う数に応じて平均する',
    'mmmo.craft.speed.slow': '遅い',
    'mmmo.craft.speed.normal': '普通',
    'mmmo.craft.speed.fast': '速い',
    'mmmo.craft.speed.random': '速さ?',
    'mmmo.craft.tip.ing_level': '使えるレシピ: Lv %s 以上',
    'mmmo.craft.problem.wrong_slot': 'その素材は置けない(メイン 1・サブ 1・材料 7 まで)',
    'mmmo.craft.problem.lacking': '素材が足りない',
    'mmmo.craft.problem.no_station': '生産台から離れた',
    'mmmo.craft.tip.main': '種類: %s  Lv%s〜%s',
    'mmmo.craft.tip.buff': '薬・料理: %s',
    'mmmo.craft.tip.eff': '効き目 %s(%s)',
    'mmmo.craft.tip.cost': '耐久・効く時間 −%s%%',
    'mmmo.craft.tip.restore': '耐久・効く時間 +%s%%',
    'mmmo.craft.tip.tier': '素材のランク %s(強さと経験が上がる)',
    'mmmo.craft.tip.level': '作る物のレベル(素材の幅の中で選ぶ)',
    'rarity.mmmo.crafted': '製作品',
    'mmmo.craft.tier': '素材のランク %s',
    'mmmo.craft.wear_rate': '耐久の減り %s%%(材料で削った分)',
    'mmmo.craft.cost.gear': '耐久 −%s%%(材料の分)',
    'mmmo.craft.cost.brew': '効く時間 −%s%%(材料の分)',
    'mmmo.craft.slot.main': 'メインの素材',
    'mmmo.craft.slot.ingredient': '材料',
    'mmmo.craft.slot.ingredients': '材料(6 枠)',
    'mmmo.craft.slot.materials': '素材と材料',   # 2026-11-23
    'mmmo.craft.slot.free': '空きマス(メイン 1・サブ 1・材料 7 まで。置く場所は自由)',   # 2026-11-23
    'mmmo.craft.tip.slot.supplement': '補助: 追加効果の行か効き目を足す',
    'mmmo.craft.tip.slot.catalyst': '触媒: 向きの先の補助の効き目を変える',
    'mmmo.craft.pos.left': '左の材料',
    'mmmo.craft.pos.right': '右の材料',
    'mmmo.craft.pos.above': '上の材料',
    'mmmo.craft.pos.under': '下の材料',
    'mmmo.craft.pos.touching': '触れている材料',
    'mmmo.craft.pos.not_touching': '触れていない材料',
    'mmmo.craft.tip.owned': '持っている数 %s',
    'mmmo.craft.tip.recipe': '素材: %s ×%s',
    'mmmo.craft.tip.slot.main': 'メイン: 作る物のランク(レベルの幅)を決める。★が高いほど強い',
    'mmmo.craft.brew.level': 'Lv%s 品質 %s',
    'mmmo.craft.brew.heal': '体力を %s%% 回復',
    'mmmo.craft.brew.mana': 'マナを %s%% 回復',
    'mmmo.craft.brew.cure': '状態異常を消す',
    'mmmo.craft.brew.duration': '効き目 %s分%s秒',
    'mmmo.gather.depleted': '採り尽くされている(しばらくすると戻る)',
    'mmmo.gather.got': '%s を手に入れた',
    'mmmo.gather.item': '%s ×%s',
}


def dump(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write('\n')


def node_model(name, shape):
    kind = shape[0]
    if kind == 'cube':
        return {'parent': 'minecraft:block/cube_all', 'textures': {'all': shape[1]}}
    if kind == 'column':
        return {'parent': 'minecraft:block/cube_column', 'textures': {'side': shape[1], 'end': shape[2]}}
    return {'parent': 'minecraft:block/cross', 'textures': {'cross': shape[1]}, 'render_type': 'minecraft:cutout'}


def boon_icon(color):
    """上向きの矢印(効き目の印)。"""
    rows = ["................", ".......oo.......", "......occo......", ".....occcco.....", "....occccccо....", "...occcWcccco...",
            "..ooooocWcooooo.", "......occo......", "......occo......", "......occo......", "......occo......", "......occo......",
            "......occo......", "......oooo......", "................", "................"]
    rows = [r.replace('о', 'o') for r in rows]
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    pal = {'o': (38, 34, 48), 'c': color, 'W': tuple(min(255, v + 90) for v in color)}
    for y, row in enumerate(rows):
        for x, ch in enumerate(row[:16]):
            if ch in pal:
                im.putpixel((x, y), pal[ch] + (255,))
    return im


def main():
    with open(LANG, encoding='utf-8') as f:
        lang = json.load(f)
    # 素材
    for mid, (item, name, spec) in MATERIALS.items():
        obj = {'item': item}
        obj.update(spec)
        if spec['role'] != 'main':
            ids, level, stars = ING_IDS[mid]   # 補助と触媒は全部、行とレベルと★を持つ
            w = STAR_W[stars]
            obj['affixes'] = {k: round(v * w, 3) for k, v in ids.items()}
            obj['level'] = level
            obj['stars'] = stars
            obj['crafts'] = ING_CRAFTS[mid]
            req = ing_req(ids, level, stars)
            if req:
                obj['req'] = req
            if spec['role'] == 'supplement':
                strength = sum(v for v in ids.values() if v > 0) - 0.5 * sum(-v for v in ids.values() if v < 0)
                obj['wear'] = round(STAR_WEAR[stars] * strength, 4)
        dump(os.path.join(DATA, 'rpg/materials', mid + '.json'), obj)
        if item.startswith('#'):
            lang['craft.mmmo.material.' + mid] = name
        elif name:
            lang['item.' + item.replace(':', '.')] = name
    for mid, tex in MATERIAL_ICONS.items():
        dump(os.path.join(ASSETS, 'models/item', mid + '.json'), {'parent': 'minecraft:item/generated', 'textures': {'layer0': tex}})
    # 薬と料理
    for bid, (name, tex) in BREWS.items():
        lang['item.mmmo.' + bid] = name
        model = {'parent': 'minecraft:item/generated', 'textures': {'layer0': tex}} if tex else \
            {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'minecraft:item/potion_overlay', 'layer1': 'minecraft:item/potion'}}
        dump(os.path.join(ASSETS, 'models/item', bid + '.json'), model)
    # レシピ
    for rid, (line, result, kind, group, count, buff, exp) in RECIPES.items():
        obj = {'line': line, 'result': result, 'kind': kind, 'group': group, 'count': count, 'exp': exp}
        if buff:
            obj['buff'] = buff
        if rid in RECIPE_UNLOCK:
            obj['unlock'] = RECIPE_UNLOCK[rid]
        if rid in NUTRITION:
            obj['nutrition'] = NUTRITION[rid]
        dump(os.path.join(DATA, 'rpg/recipes', rid + '.json'), obj)
    # 採集ポイント
    for nid, (name, plant, (live, gone), drops, respawn) in NODES.items():
        dump(os.path.join(DATA, 'rpg/gathering', nid + '.json'),
             {'drops': [{'item': i, 'min': a, 'max': b, 'chance': c} for i, a, b, c in drops], 'respawn': respawn})
        dump(os.path.join(ASSETS, 'models/block', nid + '.json'), node_model(nid, live))
        dump(os.path.join(ASSETS, 'models/block', nid + '_depleted.json'), node_model(nid, gone))
        dump(os.path.join(ASSETS, 'blockstates', nid + '.json'),
             {'variants': {'depleted=false': {'model': 'mmmo:block/' + nid}, 'depleted=true': {'model': 'mmmo:block/' + nid + '_depleted'}}})
        item = {'parent': 'minecraft:item/generated', 'textures': {'layer0': live[1]}} if plant else {'parent': 'mmmo:block/' + nid}
        dump(os.path.join(ASSETS, 'models/item', nid + '.json'), item)
        lang['block.mmmo.' + nid] = name
        lang['item.mmmo.' + nid] = name
    # 生産台
    for sid, (name, line, parent) in STATIONS.items():
        model = {'parent': parent}
        if sid == 'alchemy_station':
            model['render_type'] = 'minecraft:cutout'
        dump(os.path.join(ASSETS, 'models/block', sid + '.json'), model)
        dump(os.path.join(ASSETS, 'blockstates', sid + '.json'), {'variants': {'': {'model': 'mmmo:block/' + sid}}})
        item = {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'minecraft:item/brewing_stand'}} if sid == 'alchemy_station' else {'parent': 'mmmo:block/' + sid}
        dump(os.path.join(ASSETS, 'models/item', sid + '.json'), item)
        lang['block.mmmo.' + sid] = name
        lang['item.mmmo.' + sid] = name
        lang['craft.mmmo.station.' + line] = name
    # 「使う」をスキル発動より優先するブロック
    tag_path = os.path.join(DATA, 'tags/block/use_before_heavy.json')
    with open(tag_path, encoding='utf-8') as f:
        tag = json.load(f)
    for b in list(NODES) + list(STATIONS):
        if 'mmmo:' + b not in tag['values']:
            tag['values'].append('mmmo:' + b)
    dump(tag_path, tag)
    # 敵の落とし物(同じアイテムの行は置き換え)
    for mob, adds in DROPS.items():
        path = os.path.join(DATA, 'loot_table/entities', mob + '.json')
        table = {'type': 'minecraft:entity', 'pools': []}
        if os.path.exists(path):
            with open(path, encoding='utf-8') as f:
                table = json.load(f)
        names = {item for item, _ in adds}
        table['pools'] = [p for p in table['pools'] if not any(e.get('name') in names for e in p.get('entries', []))]
        for item, chance in adds:
            table['pools'].append({'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': item}],
                                   'conditions': [{'condition': 'minecraft:killed_by_player'}, {'condition': 'minecraft:random_chance', 'chance': chance}]})
        dump(path, table)
    # 効き目の印
    os.makedirs(os.path.join(ASSETS, 'textures/mob_effect'), exist_ok=True)
    for stat, color in BOON_COLORS.items():
        boon_icon(color).save(os.path.join(ASSETS, 'textures/mob_effect', 'boon_' + stat + '.png'))
        lang['effect.mmmo.boon_' + stat] = '加護: ' + BUFFS[stat]
    # 文
    for k, v in LINES.items():
        lang['craft.mmmo.line.' + k] = v
    for k, v in GROUPS.items():
        lang['craft.mmmo.group.' + k] = v
    for k, v in ROLES.items():
        lang['craft.mmmo.role.' + k] = v
    for k, v in AFFIXES.items():
        lang['craft.mmmo.affix.' + k] = v
    for k, v in BUFFS.items():
        lang['craft.mmmo.buff.' + k] = v
    lang.update(UI)
    with open(LANG, 'w', encoding='utf-8') as f:
        f.write(json.dumps(lang, ensure_ascii=False, indent=2) + '\n')
    print('materials', len(MATERIALS), 'recipes', len(RECIPES), 'nodes', len(NODES), 'stations', len(STATIONS))


if __name__ == '__main__':
    main()
