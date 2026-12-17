"""武器と防具の立体の見た目を、落とし物の場所ごと・製作の地域ごとに作る(依頼者の指示 2026-11-17)。

決まり(依頼者):
- 見た目はレア度で変えない。落とし物の場所(rpg/drops の 1 ファイル)ごとに 1 組、製作の地域ごとに 1 組、店などの印の無い装備は「基本」の 1 組。
- 落とし物の装備の名前はカタカナの造語。場所ごとに武器で 1 つ(どの武器も同じ名)、防具で 1 つ(例「クシャナーンの剣」)。
- 杖は立体を作らず、Iron's Spells の杖を場所の主題で割り振る。
- アクセサリーは対象外。
形と塗りの決まりは tools/gear3d.py(箱を組む・素材ごとの質感・9 段の陰影)。ここでは場所の主題(地域・場所の名前)から
形の系統・素材・飾り(結晶・骨・根・茸・氷・炎・糸・貝・甲殻・金貨・毛皮…)を選んで組む。乱数は場所の名前で固定。

出力(手で直さない):
  assets/mmmo/textures/item/gear/<見た目>.png          絵(武器・防具の全部の箱。防具の体の絵にもこれを使う)
  assets/mmmo/textures/item/gear/<見た目>_glowmask.png 光る所(GeckoLib の防具)
  assets/mmmo/textures/item/gear/<見た目>_bow.png      弓の色の帯(tools/gen_bow.py の模型の色の列)
  assets/mmmo/models/item/gear/<見た目>/<種類>.obj       剣・槍・短剣と、防具 4 部位の持ち物の欄の立体
  assets/mmmo/models/item/gear/<見た目>_<種類>.json      アイテムのモデル(弓は段ごと)
  assets/mmmo/models/item/bow/<形>/<段>.obj             弓の形の系統(gen_bow の寸法を変えて)
  assets/mmmo/geo/gear/<見た目>.geo.json                防具の体の形(GeckoLib。骨は Fantasy Armor と同じ名前と位置)
  assets/mmmo/gear_looks.json                          見た目の並び(番号 = 性質 mmmo:look)・杖・弓の形
  models/item の sword・spear・dagger・bow・staff・helm・armor・greaves・boots と製作の地域の品の overrides
  ja_jp.json の名前
  tools/preview/gear_looks_<地域>.png                   確認の絵
python3 tools/gen_gear3d.py [見た目…]   (gen_items.py と gen_recipes.py の後に流す。両方の最後からも apply_models を呼ぶ)
"""
import colorsys
import glob
import json
import math
import os
import random
import sys

import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import gear3d as G  # noqa: E402

ROOT = os.path.join(HERE, '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
DROPS = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg/drops')
LANG = os.path.join(ASSETS, 'lang/ja_jp.json')
PREVIEW = os.path.join(HERE, 'preview')

# ------------------------------------------------------------------ 素材(gear3d の素材に足す)
G.MATS.update({
    'silver': ((198, 204, 214), 'metal'),
    'ice_steel': ((178, 206, 228), 'metal'),
    'sun_steel': ((206, 178, 126), 'metal'),
    'forest_iron': ((112, 132, 108), 'metal'),
    'swamp_iron': ((80, 88, 92), 'metal'),
    'copper': ((186, 112, 74), 'metal'),
    'chitin': ((122, 52, 40), 'metal'),
    'chitin_dark': ((70, 34, 34), 'metal'),
    'shell': ((226, 196, 186), 'bone'),
    'coral': ((214, 104, 96), 'bone'),
    'porcelain': ((228, 220, 206), 'bone'),
    'leather_red': ((122, 52, 40), 'leather'),
    'leather_black': ((54, 46, 46), 'leather'),
    'leather_sand': ((168, 132, 90), 'leather'),
    'leather_white': ((196, 186, 168), 'leather'),
    'wood_pale': ((182, 146, 100), 'wood'),
    'bark': ((92, 70, 52), 'wood'),
    'cloth_green': ((62, 104, 62), 'cloth'),
    'cloth_purple': ((92, 54, 120), 'cloth'),
    'cloth_sand': ((198, 172, 124), 'cloth'),
    'cloth_white': ((222, 216, 202), 'cloth'),
    'cloth_black': ((48, 44, 56), 'cloth'),
    'cloth_teal': ((46, 112, 114), 'cloth'),
    'cloth_orange': ((192, 112, 52), 'cloth'),
    'cloth_crimson': ((120, 30, 42), 'cloth'),
    'cloth_sky': ((112, 150, 190), 'cloth'),
    'moss': ((92, 124, 58), 'fur'),
    'leaf': ((84, 140, 62), 'cloth'),
    'cap_red': ((176, 58, 48), 'cloth'),
    'cap_brown': ((150, 104, 66), 'cloth'),
    'web': ((228, 228, 236), 'cloth'),
    'fur_white': ((222, 222, 216), 'fur'),
    'fur_grey': ((132, 132, 136), 'fur'),
    'fur_spot': ((214, 190, 140), 'fur'),
    'ice': ((176, 214, 240), 'gem'),
    'gem_purple': ((170, 100, 236), 'gem'),
    'gem_blue': ((90, 150, 240), 'gem'),
    'gem_cyan': ((110, 226, 230), 'gem'),
    'gem_green': ((110, 220, 110), 'gem'),
    'gem_fire': ((250, 140, 50), 'gem'),
    'gem_red': ((220, 50, 60), 'gem'),
    'gem_white': ((238, 226, 236), 'gem'),
    'gem_gold': ((250, 210, 90), 'gem'),
    'gem_teal': ((70, 210, 170), 'gem'),
    'gem_spirit': ((170, 220, 255), 'gem'),
    'petal': ((236, 150, 186), 'cloth'),
    'string_dark': ((70, 62, 60), 'cloth'),
    'rust': ((132, 78, 52), 'metal'),
    'bandage': ((214, 202, 176), 'cloth'),
    'rope': ((168, 134, 88), 'cloth'),
    'feather': ((232, 228, 220), 'cloth'),
    'plank': ((96, 70, 52), 'wood'),
    'stone': ((128, 126, 122), 'bone'),
})
GLOW_MATS = {m for m, (_, k) in G.MATS.items() if m.startswith('gem_')}

# ------------------------------------------------------------------ 場所 → 地域・主題・名前
NAMES = {
    # エルダ大森林(柔らかい音)
    'amethyst_geode': ('アメルティス', 'ルシェリア'), 'drip_cavern': ('ティルフォン', 'エスカローネ'),
    'elda_blossom_bank': ('フローレンティ', 'ミルフィーナ'), 'elda_cap_wilds': ('カピュルナ', 'トルファリエ'),
    'elda_divide_foot': ('ディヴァイネ', 'ガレンシア'), 'elda_east_heights': ('エストラーダ', 'ハイレンティス'),
    'elda_fen_lights': ('フェンリーネ', 'ルミエッタ'), 'elda_hollow_wood': ('クーヴェルン', 'オルネシア'),
    'elda_mossy_trail': ('ミュスカーレ', 'トレイユ'), 'elda_rootdeep': ('ラディクス', 'ネフェルート'),
    'elda_spore_hollow': ('スポラーニャ', 'ファンゲリオ'), 'elda_webwood': ('ネティラ', 'シルヴェブ'),
    'elda_west_glade': ('グレイディア', 'ウェスタリエ'), 'elda_wild_caps': ('ワイルカ', 'キャプラン'),
    'falls_cave': ('カスケイド', 'フォルティーナ'), 'glow_grotto': ('グロウィン', 'ルクシェル'),
    'moss_lake': ('マーシュラ', 'ラクネリア'), 'old_mine': ('ガンドール', 'ミネアス'),
    'overgrown_temple': ('オーヴェルティア', 'テンプリシア'), 'root_hollow': ('ルーティカ', 'ホロウェン'),
    'root_shaft': ('シャフティル', 'ラディエン'), 'spirit_grotto': ('スピリエル', 'ゴースティア'),
    'web_hollow': ('ウェヴァリス', 'ヘロウナ'), 'wolf_den': ('ヴォルグラン', 'ルーヴェン'),
    # カルム荒野(砂の国の音)
    'bandit_fort': ('ザルガード', 'バンディーラ'), 'bandit_hideout': ('ハイダリス', 'カシーフ'),
    'bone_cave': ('クシャナーン', 'オスマリード'), 'calm_border_dunes': ('ドゥーナザル', 'ハドゥラ'),
    'calm_caravan_track': ('カラヴァーン', 'サフィーラ'), 'calm_dig_outskirts': ('ディガール', 'ハフリーン'),
    'calm_east_sands': ('シャルクィス', 'ラマディーン'), 'calm_grain_road': ('ハッバール', 'ザルーア'),
    'calm_hufra_pans': ('フフラーン', 'ミルハード'), 'calm_nomad_dunes': ('バダウィン', 'ナマーディ'),
    'calm_red_mesa': ('アフマーラ', 'メサルード'), 'calm_salt_flats': ('ミルハーシュ', 'サブハーナ'),
    'calm_sunken_court': ('ガリクーラ', 'サフンディ'), 'calm_wadi_bed': ('ワーディス', 'マジュラーン'),
    'calm_windward': ('リーハーン', 'ハッワーラ'), 'ember_cave': ('ジャムラード', 'ナーリーン'),
    'glass_cave': ('ズジャージュ', 'シャッファール'), 'gold_mine': ('ザハバーン', 'ディナーラ'),
    'magma_rift': ('ハミーマ', 'ラハブード'), 'qanat': ('カナーティス', 'ムサリーフ'),
    'salt_grotto': ('ミルヒーナ', 'マーリハ'), 'sand_tomb': ('ラムルード', 'カブラーン'),
    'scorpion_nest': ('アクラビード', 'ズバーナ'), 'wish_shrine': ('アマリーヤ', 'ムナーディ'),
    # グラシエ山脈(北の国の音)
    'bergholm_mine': ('ベルグホルン', 'グルーヴァ'), 'crevasse': ('スプリッカ', 'ヨークル'),
    'frozen_lake': ('ヴァトニル', 'イースヴァ'), 'frozen_mine': ('フロスグリム', 'ナーマ'),
    'glacie_bergholm_slopes': ('ブレッカン', 'フィェルダ'), 'glacie_frost_plateau': ('リーメヴァル', 'ヘイダール'),
    'glacie_glacion_east': ('グラシオン', 'オーストラ'), 'glacie_isholt_fields': ('イスホルト', 'ヴェルダン'),
    'glacie_lake_hills': ('シャーヴィク', 'ハウガル'), 'glacie_north_cols': ('ノルドスカル', 'コルヴァ'),
    'glacie_north_plateau': ('ヴィッダール', 'ノルヘイム'), 'glacie_pass_fields': ('スカルドル', 'パッサヴァ'),
    'glacie_south_ridge': ('スーデルン', 'リッジャ'), 'glacie_tarun_flats': ('タルーン', 'フラートル'),
    'glacie_valme_moor': ('ヴァルメ', 'ミュルカ'), 'glacie_west_ridge': ('ヴェストリン', 'エッグヤ'),
    'hunter_hideout': ('イェーガル', 'スキーヴァ'), 'ice_fortress': ('イースボルグ', 'ヴァルトール'),
    'ice_tomb': ('グラヴィス', 'イースヘルム'), 'icicle_grotto': ('ドロープスタ', 'ケルトゥ'),
    'leopard_den': ('スノーレ', 'パルダーナ'), 'seal_shrine': ('セルヴィク', 'シーグラン'),
    # ノクト湿地(暗い古語の音)
    'catacomb': ('ネクロヴァ', 'オッソリア'), 'coffin_vault': ('サルコフ', 'ヴォルトナ'),
    'coin_pool': ('ドゥカート', 'オボリス'), 'dead_city': ('モルトゥス', 'ネクラーナ'),
    'firefly_cave': ('ルキオラ', 'ノクティルカ'), 'flooded_mine': ('ディルヴァ', 'ミネロス'),
    'frost_geode': ('ゲリダス', 'クリオラ'), 'hot_spring_cave': ('テルマーレ', 'カルドーラ'),
    'mud_roots': ('リモーザ', 'ラドゥク'), 'noct_boat_graves': ('ナウフラガ', 'カロニス'),
    'noct_coffin_marsh': ('ムルヴァーナ', 'ロクスヴァ'), 'noct_grave_flats': ('セプルカ', 'トゥムラ'),
    'noct_peat_moor': ('トルフェン', 'ボグナール'), 'noct_puppet_wood': ('フィラドール', 'マルタニエ'),
    'noct_reed_flats': ('カラミス', 'リードヴァ'), 'noct_toad_pond': ('ブフォーナ', 'ラーナス'),
    'noct_weed_shallows': ('アルガード', 'ヴァダーレ'), 'ossuary_cave': ('オッセウス', 'クラニオン'),
    'peat_pit': ('トゥルバス', 'フォッサ'), 'puppet_manor': ('ポペッタ', 'マリオンヌ'),
    'sludge_pool': ('ヴィスコーラ', 'リモーナ'), 'sunken_chapel': ('アビサリア', 'カペルナ'),
}

# 主題(場所の名前の語 → 飾り)。先に当たった物
MOTIF_WORDS = [
    (('amethyst', 'geode', 'glass', 'crystal'), 'crystal'),
    (('salt',), 'salt'),
    (('ember', 'magma', 'hot_spring'), 'fire'),
    (('bone', 'ossuary', 'catacomb', 'coffin', 'grave', 'tomb', 'dead_city'), 'bone'),
    (('web',), 'web'),
    (('root', 'overgrown', 'mossy', 'moss', 'peat', 'hollow_wood'), 'root'),
    (('cap', 'spore'), 'fungus'),
    (('glow', 'firefly', 'fen_lights'), 'glow'),
    (('ice', 'frozen', 'icicle', 'crevasse', 'frost', 'glacion'), 'ice'),
    (('scorpion',), 'chitin'),
    (('sand', 'dune', 'wadi', 'mesa', 'qanat', 'caravan', 'nomad', 'hufra', 'grain', 'dig', 'windward', 'border'), 'sand'),
    (('sunken', 'boat', 'weed', 'toad', 'reed', 'sludge', 'flooded', 'drip', 'falls', 'lake', 'seal', 'mud'), 'water'),
    (('spirit', 'wish'), 'spirit'),
    (('puppet',), 'puppet'),
    (('coin', 'gold'), 'gold'),
    (('wolf', 'leopard', 'hunter'), 'fur'),
    (('bandit',), 'rogue'),
    (('mine',), 'miner'),
    (('temple', 'chapel', 'court', 'fortress', 'shrine'), 'holy'),
    (('blossom', 'glade'), 'flower'),
]

# 場所ごとの主題の上書き(同じ主題に偏る地域を散らす)
PLACE_MOTIF = {
    'coffin_vault': 'coffin', 'noct_coffin_marsh': 'coffin', 'sand_tomb': 'tomb', 'noct_grave_flats': 'tomb', 'dead_city': 'ruin',
    'noct_boat_graves': 'boat', 'calm_caravan_track': 'caravan', 'calm_grain_road': 'caravan', 'calm_windward': 'feather',
    'calm_nomad_dunes': 'feather', 'calm_border_dunes': 'soldier', 'bandit_fort': 'rogue', 'calm_red_mesa': 'ruin',
    'calm_hufra_pans': 'salt', 'calm_east_sands': 'sand', 'calm_dig_outskirts': 'miner', 'calm_wadi_bed': 'water',
    'glacie_north_cols': 'feather', 'glacie_west_ridge': 'feather', 'glacie_south_ridge': 'soldier', 'glacie_pass_fields': 'soldier',
    'glacie_isholt_fields': 'fur', 'glacie_tarun_flats': 'caravan', 'glacie_valme_moor': 'spirit', 'glacie_lake_hills': 'water',
    'glacie_bergholm_slopes': 'miner', 'glacie_north_plateau': 'holy', 'elda_divide_foot': 'soldier', 'elda_east_heights': 'feather',
    'noct_reed_flats': 'water', 'noct_peat_moor': 'root', 'old_mine': 'miner', 'flooded_mine': 'water', 'frozen_mine': 'ice',
    'bergholm_mine': 'miner',
}

# 地域の中で場所ごとに変える色(布・金属・縁・革)。乱数は場所の名前で固定
REGION_VARIANTS = {
    'riefe': dict(cloth=['cloth_red', 'cloth_blue'], metal=['steel'], trim=['gold'], leather=['leather']),
    'elda': dict(cloth=['cloth_green', 'cloth_teal', 'cloth_sand', 'cloth_orange', 'cloth_white', 'cloth_crimson'],
                 metal=['forest_iron', 'bronze', 'steel', 'copper'], trim=['bronze', 'gold', 'silver'],
                 leather=['leather_green', 'leather', 'leather_dark', 'leather_sand']),
    'calm': dict(cloth=['cloth_sand', 'cloth_crimson', 'cloth_teal', 'cloth_orange', 'cloth_white', 'cloth_sky', 'cloth_purple', 'cloth_black'],
                 metal=['sun_steel', 'bronze', 'copper', 'steel', 'steel_dark'], trim=['gold', 'bronze', 'silver', 'copper'],
                 leather=['leather_sand', 'leather_red', 'leather', 'leather_dark']),
    'glacie': dict(cloth=['cloth_sky', 'cloth_white', 'cloth_blue', 'cloth_crimson', 'cloth_black', 'cloth_teal'],
                   metal=['ice_steel', 'steel', 'steel_dark', 'silver'], trim=['silver', 'gold', 'bronze'],
                   leather=['leather_dark', 'leather_white', 'leather', 'leather_black']),
    'nocte': dict(cloth=['cloth_purple', 'cloth_black', 'cloth_crimson', 'cloth_teal', 'cloth_green'],
                  metal=['swamp_iron', 'iron_black', 'steel_dark', 'copper'], trim=['copper', 'gold', 'silver', 'bronze'],
                  leather=['leather_black', 'leather_dark', 'leather_red', 'leather']),
}

# Iron's Spells の杖(依頼者の指示 2026-11-17: 杖は Iron's Spells の杖を場所に合わせて割り振る)
STAFF_BY_MOTIF = {
    'ice': 'ice_staff', 'bone': 'blood_staff', 'fire': 'pyrium_staff', 'crystal': 'staff_of_the_nines', 'salt': 'staff_of_the_nines',
    'spirit': 'staff_of_the_nines', 'glow': 'hither_thither_wand', 'puppet': 'hither_thither_wand', 'web': 'hither_thither_wand',
    'gold': 'artificer_cane', 'miner': 'artificer_cane', 'rogue': 'artificer_cane', 'chitin': 'blood_staff', 'sand': 'lightning_rod',
    'water': 'hither_thither_wand', 'holy': 'staff_of_the_nines', 'root': 'graybeard_staff', 'fungus': 'graybeard_staff',
    'flower': 'graybeard_staff', 'fur': 'graybeard_staff', 'plain': 'graybeard_staff',
    'coffin': 'blood_staff', 'tomb': 'blood_staff', 'ruin': 'artificer_cane', 'boat': 'hither_thither_wand', 'caravan': 'artificer_cane',
    'feather': 'lightning_rod', 'soldier': 'artificer_cane',
}

# 地域の作り(素材・形の系統)
REGION = {
    'riefe': dict(metal='steel', metal2='steel_dark', trim='gold', leather='leather', leather2='leather_dark', cloth='cloth_red',
                  wood='wood', gem='gem_blue',
                  sword=['long', 'broad', 'falchion'], spear=['winged', 'leaf', 'partisan'], dagger=['double', 'hunting'],
                  bow=['long', 'composite'],
                  helm=['great', 'kettle', 'sallet', 'barbute'], chest=['plate', 'brigandine'], legs=['plate', 'mail'], boots=['sabaton', 'leather']),
    'elda': dict(metal='forest_iron', metal2='bronze', trim='bronze', leather='leather_green', leather2='leather_dark', cloth='cloth_green',
                 wood='wood_pale', gem='gem_green',
                 sword=['leaf', 'long', 'estoc'], spear=['leaf', 'glaive', 'winged'], dagger=['leafd', 'double', 'hunting'],
                 bow=['long', 'recurve'],
                 helm=['circlet', 'hood', 'sallet'], chest=['leather', 'scale', 'robe'], legs=['leather', 'cloth'], boots=['leather', 'wrap']),
    'calm': dict(metal='sun_steel', metal2='bronze', trim='gold', leather='leather_sand', leather2='leather_red', cloth='cloth_sand',
                 wood='wood_pale', gem='gem_teal',
                 sword=['scimitar', 'falchion', 'broad'], spear=['partisan', 'leaf', 'glaive'], dagger=['hunting', 'kris', 'double'],
                 bow=['composite', 'recurve'],
                 helm=['turban', 'spike', 'kettle'], chest=['lamellar', 'robe', 'scale'], legs=['cloth', 'mail'], boots=['wrap', 'leather']),
    'glacie': dict(metal='ice_steel', metal2='steel_dark', trim='silver', leather='leather_dark', leather2='leather_white', cloth='cloth_sky',
                   wood='bark', gem='gem_cyan',
                   sword=['cleaver', 'broad', 'long'], spear=['harpoon', 'winged', 'pike'], dagger=['broadd', 'double', 'hunting'],
                   bow=['long', 'composite'],
                   helm=['horned', 'fur_hood', 'great'], chest=['fur_coat', 'plate', 'scale'], legs=['fur', 'plate'], boots=['fur', 'sabaton']),
    'nocte': dict(metal='swamp_iron', metal2='iron_black', trim='copper', leather='leather_black', leather2='leather_dark', cloth='cloth_purple',
                  wood='bark', gem='gem_purple',
                  sword=['flamberge', 'estoc', 'falchion'], spear=['trident', 'glaive', 'pike'], dagger=['kris', 'stiletto', 'double'],
                  bow=['recurve', 'long'],
                  helm=['mask', 'hood', 'barbute'], chest=['robe', 'brigandine', 'leather'], legs=['cloth', 'leather'], boots=['leather', 'greave']),
}

# 主題ごとの素材の差し替え(地域の作りの上に)
MOTIF_MATS = {
    'crystal': dict(gem='gem_purple'), 'salt': dict(gem='gem_white', cloth='cloth_white'), 'fire': dict(gem='gem_fire', cloth='cloth_orange', metal2='iron_black'),
    'bone': dict(trim='porcelain', gem='gem_red', cloth='cloth_black'), 'web': dict(cloth='cloth_white', gem='gem_purple'),
    'root': dict(trim='bark', gem='gem_green', cloth='cloth_green'), 'fungus': dict(gem='gem_teal', cloth='cap_brown'),
    'glow': dict(gem='gem_gold'), 'ice': dict(metal='ice_steel', gem='gem_cyan', cloth='cloth_sky'),
    'chitin': dict(metal='chitin', metal2='chitin_dark', gem='gem_red', cloth='cloth_crimson'), 'sand': dict(),
    'water': dict(trim='shell', gem='gem_teal', cloth='cloth_teal'), 'spirit': dict(trim='silver', gem='gem_spirit', cloth='cloth_white'),
    'puppet': dict(trim='porcelain', gem='gem_red', cloth='cloth_crimson'), 'gold': dict(trim='gold', gem='gem_gold'),
    'fur': dict(gem='gem_red'), 'rogue': dict(cloth='cloth_black', leather='leather_black'), 'miner': dict(metal='copper', gem='gem_fire'),
    'holy': dict(trim='gold', gem='gem_white', cloth='cloth_white'), 'flower': dict(gem='gem_red', cloth='petal'), 'plain': dict(),
    'coffin': dict(trim='iron_black', wood='plank', gem='gem_red'), 'tomb': dict(gem='gem_gold'), 'ruin': dict(metal='rust', metal2='steel_dark'),
    'boat': dict(wood='plank', trim='rope', gem='gem_teal'), 'caravan': dict(gem='gem_red'), 'feather': dict(gem='gem_blue'),
    'soldier': dict(),
}


def region_of(x, z):
    """Continent.regionAt と同じ線(ゆらしは無し。場所の中心は境から離れている)。湖の中は外の地域。"""
    if z < -2600 or (abs(x) <= 750 and z < -1675):
        return 'calm' if x < 0 else 'glacie'
    if x < -750:
        return 'elda'
    if x > 750:
        return 'nocte'
    return 'riefe'


def motif_of(place):
    if place in PLACE_MOTIF:
        return PLACE_MOTIF[place]
    for words, m in MOTIF_WORDS:
        if any(w in place for w in words):
            return m
    return 'plain'


class Look:
    def __init__(self, ident, region, motif, kind='drop', fams=None):
        self.id, self.region, self.motif, self.kind = ident, region, motif, kind
        r = REGION[region]
        self.rng = random.Random(ident)
        m = dict(r)
        if kind == 'drop':
            for key, opts in REGION_VARIANTS[region].items():
                m[key] = self.rng.choice(opts)
        m.update(MOTIF_MATS.get(motif, {}))
        for k in ('metal', 'metal2', 'trim', 'leather', 'leather2', 'cloth', 'wood', 'gem'):
            setattr(self, k, m[k])
        # 刃は銅・青銅にしない(木に見える)。鎧の金属はそのまま
        self.blade = {'copper': 'steel', 'bronze': 'steel'}.get(self.metal, self.metal)
        pick = lambda key: (fams or {}).get(key) or self.rng.choice(r[key])  # noqa: E731
        self.sword, self.spear, self.dagger, self.bow = pick('sword'), pick('spear'), pick('dagger'), pick('bow')
        self.helm, self.chest, self.legs, self.boots = pick('helm'), pick('chest'), pick('legs'), pick('boots')
        # 主題が形を寄せる(骨の場所の兜は髑髏、毛皮の場所は毛皮のフード…)
        if motif == 'bone':
            self.helm = 'skull'
        if motif == 'puppet':
            self.helm = 'mask'
        if motif == 'water' and region == 'nocte':
            self.spear = 'trident'
        if motif == 'fur' and region != 'calm':
            self.helm, self.chest = 'fur_hood', 'fur_coat'
        if motif == 'chitin':
            self.chest, self.helm = 'scale', 'spike'
        if motif == 'ice' and region != 'glacie':
            self.sword = 'cleaver'
        if motif == 'tomb':
            self.helm = 'wrapped'
        if motif == 'coffin':
            self.helm = self.rng.choice(['barbute', 'mask'])
        if motif == 'feather' and self.helm in ('great', 'barbute', 'mask'):
            self.helm = 'sallet'
        self.staff = STAFF_BY_MOTIF.get(motif, 'graybeard_staff')

    def choose_weapons(self, used):
        self.w = dict(FIXED_WEAPONS[self.id]) if self.id in FIXED_WEAPONS else weapon_params(self, used)
        self.sword, self.spear, self.dagger = self.w['sword'], self.w['spear'], self.w['dagger']

    def rgb(self, mat):
        return G.palette(G.MATS[mat][0])[7]


# ------------------------------------------------------------------ 模様(色は見た目の差し色)
def dots(color, every=3, row=1):
    def p(f, x, y, w, h):
        if f in G.SIDES and y == row and x % every == 1:
            return color
        return None
    return p


def edge_rivets(color):
    def p(f, x, y, w, h):
        if f in ('north', 'east', 'west', 'south') and h >= 3 and w >= 3 and (y in (1, h - 2)) and (x in (1, w - 2)):
            return color
        return None
    return p


def grid_studs(color):
    def p(f, x, y, w, h):
        if f in G.SIDES and x % 2 == 1 and y % 3 == 1:
            return color
        return None
    return p


def scales(f, x, y, w, h):
    """鱗の板: 列ごとに半分ずれた丸い板の下の縁が暗い。"""
    if f in G.SIDES:
        xx = (x + (y // 2) % 2) % 2
        return -2 if (y % 2 == 1 and xx == 0) else (1 if y % 2 == 0 and xx == 1 else None)
    return None


def lamellar(f, x, y, w, h):
    if f in G.SIDES:
        return -2 if (y % 3 == 2 or (x + (y // 3)) % 2 == 0 and y % 3 == 0) else None
    return None


def runes(color):
    def p(f, x, y, w, h):
        if f in ('north', 'south') and w >= 3 and x == w // 2 and y % 3 != 2 and 1 <= y < h - 1:
            return color
        return None
    return p


def eyes(f, x, y, w, h):
    """仮面・髑髏の目の穴。"""
    if f == 'north' and w >= 6 and h >= 4:
        if y in (h // 2 - 1, h // 2) and x in (w // 2 - 2, w // 2 - 3, w // 2 + 1, w // 2 + 2):
            return (20, 16, 22)
    return None


def slit(f, x, y, w, h):
    if f == 'north' and y == max(1, h // 3) and 1 <= x <= w - 2:
        return (22, 20, 28)
    if f == 'north' and x == w // 2 and y > h // 3 and y < h - 1:
        return (22, 20, 28)
    return None


def tslot(f, x, y, w, h):
    """バルビュータの T の字の顔の開き。"""
    if f != 'north':
        return None
    if y in (1, 2) and 1 <= x <= w - 2:
        return (26, 22, 28)
    if 2 < y < h - 1 and abs(x - (w - 1) / 2) <= 1:
        return (26, 22, 28)
    return None


# ------------------------------------------------------------------ 武器(手の中の座標: y が刃の向き、x が幅、z が厚み。柄頭が y = 0)
def blade(g, L, y0, segs, mat=None, core=None, glow_core=False):
    """刃(gear3d.blade と同じ作り: 芯と左右の刃の面)。core の素材を芯に使うと、溝や光る芯になる。"""
    mat = mat or L.blade
    y = y0
    for seg in segs:
        w, h = seg[0], seg[1]
        dx = seg[2] if len(seg) > 2 else 0
        cm = core or mat
        g.box('item', (dx - 0.5, y, -0.5), (1, h, 1), cm, pattern=None if core else G.ridge, step=0 if core else 1, glow=glow_core or cm in GLOW_MATS)
        e = (w - 1) / 2
        if e > 0.05:
            for side in (-1, 1):
                x_in = dx + 0.5 * side
                ox = x_in if side > 0 else x_in - e
                for face, z0 in ((-1, -0.3), (1, 0.0)):
                    g.box('item', (ox, y, z0), (e, h, 0.3), mat, rot=(0, 22.5 * side * face, 0), pivot=(x_in, y, 0),
                          pattern=G.edge, step=1 if side < 0 else -2, glow=mat in GLOW_MATS)
        y += h
    return y


def grip(g, L, y0, length, r=0.75, mat=None):
    g.box('item', (-r, y0, -r), (2 * r, length, 2 * r), mat or L.leather, pattern=G.wrap)
    return y0 + length


def pommel(g, L, y, style):
    t = L.trim
    if style == 'block':
        g.box('item', (-1.25, y, -1.25), (2.5, 2.5, 2.5), t, pattern=edge_rivets(L.rgb(L.gem)))
        return y + 2.5
    if style == 'disc':
        g.box('item', (-1.75, y, -0.75), (3.5, 2.5, 1.5), t)
        g.box('item', (-0.75, y + 0.5, -0.9), (1.5, 1.5, 0.2), L.gem, glow=True)
        return y + 2.5
    if style == 'ring':
        g.box('item', (-1.5, y, -0.5), (3, 0.75, 1), t)
        g.box('item', (-1.5, y, -0.5), (0.75, 3, 1), t)
        g.box('item', (0.75, y, -0.5), (0.75, 3, 1), t)
        return y + 2.5
    if style == 'gem':
        g.box('item', (-1, y + 0.5, -1), (2, 1, 2), t)
        g.box('item', (-1, y - 0.6, -1), (2, 2, 2), L.gem, rot=(0, 45, 0), pivot=(0, y, 0), glow=True)
        return y + 1.5
    if style == 'spike':
        g.box('item', (-1, y + 0.75, -1), (2, 1.5, 2), t)
        g.box('item', (-0.5, y - 0.75, -0.5), (1, 1.5, 1), L.metal2)
        return y + 2.25
    if style == 'skull':
        g.box('item', (-1.5, y, -1.5), (3, 2.75, 3), 'porcelain', pattern=eyes_small)
        return y + 2.75
    g.box('item', (-1, y, -1), (2, 2, 2), t)
    return y + 2


def eyes_small(f, x, y, w, h):
    if f == 'north' and y == 1 and x in (0, w - 1):
        return (30, 20, 22)
    return None


def guard(g, L, y, style, width=9):
    """鍔。y は鍔の下の高さ。上の高さを返す。"""
    t = L.trim
    hw = width / 2
    if style == 'cross':
        g.box('item', (-hw, y, -1), (width, 1.5, 2), t, pattern=dots(L.rgb(L.gem)))
        g.box('item', (-1.25, y - 0.5, -1.25), (2.5, 2.5, 2.5), t)
        return y + 2
    if style == 'down':      # 先が刃の側へ曲がる
        g.box('item', (-hw + 1, y, -0.75), (width - 2, 1.25, 1.5), t)
        for s in (-1, 1):
            g.box('item', (s * (hw - 0.5) - 0.5, y, -0.6), (1, 2.5, 1.2), t)
        g.box('item', (-1, y - 0.5, -1), (2, 2, 2), t)
        return y + 1.5
    if style == 'crescent':  # 三日月(先が柄の側へ)
        g.box('item', (-hw + 1, y + 0.75, -0.75), (width - 2, 1.25, 1.5), t)
        for s in (-1, 1):
            g.box('item', (s * (hw - 0.5) - 0.5, y - 0.75, -0.6), (1, 2.25, 1.2), t)
        g.box('item', (-1, y, -1.1), (2, 2.5, 2.2), t)
        g.box('item', (-0.5, y + 0.75, -1.3), (1, 1, 0.3), L.gem, glow=True)
        return y + 2
    if style == 'disc':
        g.box('item', (-1.75, y, -1.75), (3.5, 1, 3.5), t, pattern=edge_rivets(L.rgb(L.gem)))
        return y + 1
    if style == 'wing':      # 翼のように斜め上へ開く
        g.box('item', (-1.25, y - 0.25, -1), (2.5, 2, 2), t)
        g.box('item', (-1, y + 0.25, -1.25), (2, 1, 0.3), L.gem, glow=True)
        for s in (-1, 1):
            for k in range(3):
                g.box('item', (s * (1.5 + k * 1.25) - (1.25 if s < 0 else 0), y + 0.25 + k * 0.6, -0.6), (1.25, 1.2 - k * 0.2, 1.2), t)
        return y + 1.75
    if style == 'bar':       # 短い棒
        g.box('item', (-2, y, -0.75), (4, 1, 1.5), t)
        return y + 1
    return y


def motif_on_weapon(g, L, y_guard, y_tip, kind):
    """主題の飾り(遠目で分かる大きさで、刃の根元と柄に)。"""
    m, rng = L.motif, L.rng
    if m in ('crystal', 'salt'):
        gem = L.gem
        for dx, h, ang in ((-1.6, 3.5, -22.5), (1.4, 2.5, 22.5), (-0.6, 2.0, 0)):
            g.box('item', (dx - 0.5, y_guard + 0.5, -0.7), (1, h, 1.4), gem, rot=(0, 0, ang), pivot=(dx, y_guard + 0.5, 0), glow=True)
    elif m == 'ice':
        for s in (-1, 1):
            g.box('item', (s * 3.2 - 0.5, y_guard - 1, -0.5), (1, 3, 1), 'ice', rot=(0, 0, -22.5 * s), pivot=(s * 3.2, y_guard - 1, 0))
        g.box('item', (-0.75, y_guard + 1, -0.8), (1.5, 2.5, 1.6), 'ice')
    elif m == 'fire':
        g.box('item', (-0.3, y_guard + 1, -0.62), (0.6, (y_tip - y_guard) * 0.7, 0.2), 'gem_fire', glow=True)
        g.box('item', (-0.3, y_guard + 1, 0.42), (0.6, (y_tip - y_guard) * 0.7, 0.2), 'gem_fire', glow=True)
    elif m == 'bone':
        for k in range(3):
            g.box('item', (-2.2 + k * 0.1, y_guard + 1 + k * 1.6, -0.4), (0.8, 1, 0.8), 'porcelain')
    elif m == 'root':
        for k in range(5):
            s = -1 if k % 2 else 1
            g.box('item', (s * 0.9 - 0.4, y_guard - 5 + k * 1.6, -0.9), (0.8, 1.8, 0.4), 'bark', rot=(0, 0, 22.5 * s), pivot=(s * 0.9, y_guard - 5 + k * 1.6, 0))
        g.box('item', (0.8, y_guard + 1.5, -0.3), (1.5, 0.6, 0.6), 'leaf')
        g.box('item', (-2.2, y_guard + 3, -0.3), (1.5, 0.6, 0.6), 'leaf')
    elif m == 'fungus':
        for s, y in ((-1, y_guard), (1, y_guard - 0.5)):
            x = s * 3.5
            g.box('item', (x - 0.3, y, -0.3), (0.6, 1.2, 0.6), 'porcelain')
            g.box('item', (x - 1.1, y + 1.2, -1.1), (2.2, 0.8, 2.2), 'cap_red')
            g.box('item', (x - 0.7, y + 2, -0.7), (1.4, 0.4, 1.4), 'cap_red')
    elif m == 'glow':
        g.box('item', (-0.6, y_guard + 0.5, -0.6), (1.2, 1.2, 1.2), L.gem, rot=(0, 45, 0), pivot=(0, y_guard + 1, 0), glow=True)
    elif m == 'web':
        for k in range(3):
            g.box('item', (-2.5, y_guard + 0.5 + k * 1.3, -0.1), (5, 0.2, 0.2), 'web')
        g.box('item', (-1.75, y_guard + 0.5, -0.1), (0.2, 3.5, 0.2), 'web')
        g.box('item', (1.55, y_guard + 0.5, -0.1), (0.2, 3.5, 0.2), 'web')
    elif m == 'chitin':
        for k in range(3):
            g.box('item', (-1.1 + k * 0.1, y_guard - 1 - k * 1.4, -1.1), (2.2, 1.2, 2.2), 'chitin_dark' if k % 2 else 'chitin')
    elif m == 'water':
        g.box('item', (-1.5, y_guard - 0.2, -1.1), (3, 2, 2.2), 'shell', pattern=lamellar)
        g.box('item', (1.5, y_guard + 1, -0.3), (0.6, 1.6, 0.6), 'coral')
        g.box('item', (1.8, y_guard + 2.2, -0.3), (1.2, 0.6, 0.6), 'coral')
    elif m == 'spirit':
        g.box('item', (-0.35, y_guard + 1, -0.62), (0.7, (y_tip - y_guard) * 0.6, 0.2), L.gem, glow=True)
        g.box('item', (-0.35, y_guard + 1, 0.42), (0.7, (y_tip - y_guard) * 0.6, 0.2), L.gem, glow=True)
    elif m == 'puppet':
        for s in (-1, 1):
            g.box('item', (s * 2.2 - 0.6, y_guard - 0.2, -0.6), (1.2, 1.2, 1.2), 'wood_pale')
            g.box('item', (s * 2.2 - 0.1, y_guard - 4, -0.1), (0.2, 3.8, 0.2), 'string_dark')
    elif m == 'gold':
        for k in range(2):
            g.box('item', (-1.5 + k * 1.6, y_guard - 2.5 - k * 1.5, -1.1), (1.4, 1.4, 0.3), 'gold')
    elif m == 'fur':
        g.box('item', (-1.2, y_guard - 2.5, -1.2), (2.4, 2, 2.4), 'fur_grey')
        g.box('item', (-2.6, y_guard + 0.6, -0.4), (0.8, 1.6, 0.8), 'porcelain')
        g.box('item', (1.8, y_guard + 0.6, -0.4), (0.8, 1.6, 0.8), 'porcelain')
    elif m == 'rogue':
        g.box('item', (-1, y_guard - 4, -1), (2, 1, 2), 'cloth_black')
        g.box('item', (0.6, y_guard - 7, -0.3), (0.8, 3.5, 0.3), 'cloth_black')
    elif m == 'miner':
        g.box('item', (-1, y_guard - 3.5, -1), (2, 0.6, 2), 'iron_black')
        g.box('item', (-1, y_guard - 1.5, -1), (2, 0.6, 2), 'iron_black')
    elif m == 'holy':
        g.box('item', (-0.75, y_guard + 2, -0.65), (1.5, 1.5, 0.25), L.gem, glow=True)
    elif m == 'flower':
        for dx, dy in ((-1.6, 0.4), (1.6, 0.4), (0, 1.6), (0, -0.8)):
            g.box('item', (dx - 0.5, y_guard + dy, -0.9), (1, 1, 0.3), 'petal')
        g.box('item', (-0.4, y_guard + 0.4, -1.0), (0.8, 0.8, 0.3), 'gem_gold', glow=True)
    elif m == 'feather':
        for k, dx in enumerate((-0.9, 0.1, 1.0)):
            g.box('item', (dx - 0.5, y_guard - 7 + k * 0.5, -0.15), (1, 4, 0.3), 'feather', rot=(0, 0, (k - 1) * 22.5), pivot=(dx, y_guard - 3, 0))
            g.box('item', (dx - 0.5, y_guard - 7.6 + k * 0.5, -0.15), (1, 0.8, 0.3), L.cloth)
        g.box('item', (-0.2, y_guard - 3.5, -0.2), (0.4, 1.5, 0.4), 'rope')
    elif m == 'caravan':
        g.box('item', (-1.1, y_guard - 1.5, -1.1), (2.2, 0.8, 2.2), L.cloth)
        for dx in (-0.8, 0.6):
            g.box('item', (dx - 0.3, y_guard - 5, -0.3), (0.6, 3.5, 0.6), L.cloth)
            g.box('item', (dx - 0.5, y_guard - 5.6, -0.5), (1, 0.8, 1), 'gold')
    elif m == 'coffin':
        for k in range(3):
            g.box('item', (-0.95, y_guard - 1.5 - k * 1.8, -0.95), (1.9, 0.5, 1.9), 'iron_black')
        g.box('item', (-0.4, y_guard + 0.6, -0.75), (0.8, 0.8, 0.3), 'iron_black')
    elif m == 'tomb':
        for k in range(4):
            g.box('item', (-1.65, y_guard + 0.6 + k * 1.2, -0.6), (3.3, 0.7, 1.2), 'bandage', rot=(0, 0, 22.5 if k % 2 else -22.5), pivot=(0, y_guard + 1 + k * 1.2, 0))
        g.box('item', (0.4, y_guard - 4, -0.15), (0.8, 3.5, 0.3), 'bandage')
    elif m == 'ruin':
        g.box('item', (-1.3, y_guard + 2, -0.55), (1.0, 1.4, 1.1), 'rust')
        g.box('item', (0.5, y_guard + 5, -0.55), (0.8, 1.0, 1.1), 'rust')
        g.box('item', (0.2, y_guard - 5, -0.15), (1.2, 3.5, 0.3), L.cloth)
    elif m == 'boat':
        for k in range(4):
            g.box('item', (-0.95, y_guard - 1 - k * 1.1, -0.95), (1.9, 0.6, 1.9), 'rope')
        g.box('item', (-1.8, y_guard + 0.4, -0.3), (3.6, 0.6, 0.6), 'iron_black')
    elif m == 'soldier':
        g.box('item', (-0.2, y_guard - 1.5, -0.2), (0.4, 1.4, 0.4), 'rope')
        g.box('item', (-0.75, y_guard - 4.6, -0.2), (1.5, 3.2, 0.4), L.cloth)
        g.box('item', (-0.75, y_guard - 3.4, -0.25), (1.5, 0.6, 0.5), L.trim)
    elif m == 'sand':
        g.box('item', (-1.1, y_guard - 2, -1.1), (2.2, 0.8, 2.2), L.cloth)
        g.box('item', (0.9, y_guard - 5, -0.25), (0.6, 3, 0.5), L.cloth)
        g.box('item', (0.8, y_guard - 5.8, -0.35), (0.8, 0.8, 0.7), L.trim)


# ---- 武器の形の部品(依頼者の指示 2026-11-17「武器の見た目を使い回しすぎ」: 刃・鍔・柄頭・握り・芯を場所ごとに組み合わせ、同じ組を作らない)
SWORD_PROFILES = ['long', 'broad', 'falchion', 'scimitar', 'leaf', 'estoc', 'cleaver', 'flamberge', 'tapered', 'sawback', 'xiphos',
                  'kopis', 'forked', 'khopesh', 'serrated', 'gemblade', 'boneblade', 'katana']
SPEAR_HEADS = ['winged', 'leaf', 'partisan', 'glaive', 'trident', 'harpoon', 'pike', 'bident', 'ranseur', 'halberd', 'boar', 'naginata',
               'flame', 'hook', 'crescent']
DAGGER_PROFILES = ['double', 'hunting', 'kris', 'stiletto', 'leafd', 'broadd', 'tanto', 'karambit', 'cinquedea', 'parrying', 'needle', 'cleaverd']
GUARDS = ['cross', 'down', 'crescent', 'disc', 'wing', 'bar', 'swept', 'ring', 'claw', 'none', 'spiked', 'shell']
POMMELS = ['block', 'disc', 'ring', 'gem', 'spike', 'orb', 'pyramid', 'tassel', 'fang']
GRIPS = ['leather', 'cloth', 'wood', 'bone', 'wire']
CORES = ['plain', 'fuller', 'glow', 'inlay', 'twotone']
BUTTS = ['spike', 'ball', 'cap', 'ring']
# 地域の好み(重み 4。ほかは 1 で、どの地域にも全部が出うる)
PREFER = {
    'riefe': dict(sword=['long', 'broad', 'tapered', 'falchion'], spear=['winged', 'leaf', 'partisan', 'halberd'], dagger=['double', 'parrying'],
                  guard=['cross', 'down', 'ring'], pommel=['block', 'disc', 'orb']),
    'elda': dict(sword=['leaf', 'estoc', 'xiphos', 'tapered'], spear=['leaf', 'glaive', 'naginata', 'winged'], dagger=['leafd', 'needle', 'hunting'],
                 guard=['wing', 'claw', 'crescent', 'none'], pommel=['gem', 'orb', 'tassel']),
    'calm': dict(sword=['scimitar', 'khopesh', 'kopis', 'falchion'], spear=['partisan', 'crescent', 'glaive', 'ranseur'], dagger=['kris', 'karambit', 'cinquedea'],
                 guard=['crescent', 'swept', 'shell', 'bar'], pommel=['gem', 'tassel', 'pyramid']),
    'glacie': dict(sword=['cleaver', 'broad', 'sawback', 'long'], spear=['harpoon', 'boar', 'winged', 'pike'], dagger=['broadd', 'cleaverd', 'hunting'],
                   guard=['bar', 'spiked', 'cross', 'down'], pommel=['ring', 'fang', 'block']),
    'nocte': dict(sword=['flamberge', 'estoc', 'serrated', 'forked'], spear=['trident', 'hook', 'flame', 'bident'], dagger=['kris', 'stiletto', 'tanto'],
                  guard=['spiked', 'swept', 'claw', 'none'], pommel=['spike', 'fang', 'pyramid']),
}
MOTIF_PREFER = {'crystal': dict(sword=['gemblade']), 'salt': dict(sword=['gemblade']), 'bone': dict(sword=['boneblade'], pommel=['fang']),
                'tomb': dict(sword=['khopesh']), 'water': dict(spear=['trident', 'harpoon']), 'fire': dict(core=['glow']), 'spirit': dict(core=['glow', 'inlay']),
                'holy': dict(guard=['wing'], core=['inlay']), 'fur': dict(pommel=['fang']), 'rogue': dict(dagger=['stiletto', 'karambit'])}


def wpick(rng, options, prefer, motif_prefer):
    weights = [12 if o in motif_prefer else 4 if o in prefer else 1 for o in options]
    return rng.choices(options, weights)[0]


def weapon_params(L, used):
    """場所の武器の部品を選ぶ(前の場所と同じ組は選び直す)。"""
    rng = random.Random(L.id + '/weapon')
    pref, mp = PREFER[L.region], MOTIF_PREFER.get(L.motif, {})
    for _ in range(60):
        w = dict(
            sword=wpick(rng, SWORD_PROFILES, pref['sword'], mp.get('sword', [])),
            sguard=wpick(rng, GUARDS, pref['guard'], mp.get('guard', [])),
            spommel=wpick(rng, POMMELS, pref['pommel'], mp.get('pommel', [])),
            sgrip=rng.choice(GRIPS), score=wpick(rng, CORES, [], mp.get('core', [])),
            slen=rng.uniform(0.85, 1.2), swid=rng.uniform(0.85, 1.25), sgw=rng.choice([6, 7, 8, 9, 10, 11]),
            spear=wpick(rng, SPEAR_HEADS, pref['spear'], mp.get('spear', [])), butt=rng.choice(BUTTS),
            tassel=rng.random() < 0.5, shaft=rng.choice([30, 33, 36, 39]), bands=rng.choice([1, 2, 3]),
            dagger=wpick(rng, DAGGER_PROFILES, pref['dagger'], mp.get('dagger', [])),
            dguard=wpick(rng, GUARDS, pref['guard'], mp.get('guard', [])),
            dpommel=wpick(rng, POMMELS, pref['pommel'], mp.get('pommel', [])),
            dgrip=rng.choice(GRIPS), dlen=rng.uniform(0.85, 1.2))
        keys = [('s', w['sword'], w['sguard'], w['spommel']), ('p', w['spear'], w['butt']), ('d', w['dagger'], w['dguard'], w['dpommel'])]
        if all(k not in used for k in keys):
            used.update(keys)
            return w
    used.update(keys)
    return w


def grip2(g, L, y0, length, style, r=0.75):
    if style == 'cloth':
        g.box('item', (-r, y0, -r), (2 * r, length, 2 * r), L.cloth, pattern=G.wrap)
    elif style == 'wood':
        g.box('item', (-r, y0, -r), (2 * r, length, 2 * r), L.wood, pattern=G.bands)
    elif style == 'bone':
        k = 0
        y = y0
        while y < y0 + length - 0.1:
            h = min(1.4, y0 + length - y)
            g.box('item', (-r - (0.1 if k % 2 else 0), y, -r - (0.1 if k % 2 else 0)), (2 * r + (0.2 if k % 2 else 0), h, 2 * r + (0.2 if k % 2 else 0)), 'porcelain')
            y += h
            k += 1
    elif style == 'wire':
        g.box('item', (-r, y0, -r), (2 * r, length, 2 * r), L.metal2, pattern=G.lames)
    else:
        g.box('item', (-r, y0, -r), (2 * r, length, 2 * r), L.leather, pattern=G.wrap)
    g.box('item', (-r - 0.15, y0 + length - 0.5, -r - 0.15), (2 * r + 0.3, 0.5, 2 * r + 0.3), L.trim)   # 口金
    return y0 + length


def pommel2(g, L, y, style):
    t = L.trim
    if style == 'orb':
        g.box('item', (-1, y, -1), (2, 0.5, 2), t)
        g.box('item', (-1.4, y + 0.5, -1.4), (2.8, 1.6, 2.8), t, pattern=edge_rivets(L.rgb(L.gem)))
        g.box('item', (-1, y + 2.1, -1), (2, 0.5, 2), t)
        return y + 2.6
    if style == 'pyramid':
        for k, w in enumerate((3, 2, 1)):
            g.box('item', (-w / 2, y + (2 - k) * 0.8, -w / 2), (w, 0.8, w), t)
        return y + 2.4
    if style == 'tassel':
        g.box('item', (-1, y + 1, -1), (2, 1.5, 2), t)
        g.box('item', (-0.3, y - 2.5, -0.3), (0.6, 3.5, 0.6), L.cloth)
        g.box('item', (-0.6, y - 3.3, -0.6), (1.2, 1.2, 1.2), L.cloth)
        return y + 2.5
    if style == 'fang':
        g.box('item', (-1, y + 1.5, -1), (2, 1, 2), t)
        g.box('item', (-0.6, y, -0.5), (1.2, 1.5, 1), 'porcelain')
        g.box('item', (-0.3, y - 1, -0.3), (0.6, 1, 0.6), 'porcelain')
        return y + 2.5
    return pommel(g, L, y, style)


def guard2(g, L, y, style, width):
    t = L.trim
    hw = width / 2
    if style == 'swept':
        g.box('item', (-hw, y, -0.75), (width, 1.25, 1.5), t)
        g.box('item', (-hw - 0.2, y + 1.25, -0.6), (1, 2.2, 1.2), t)          # 片方は刃の側へ
        g.box('item', (hw - 0.8, y - 2.2, -0.6), (1, 2.2, 1.2), t)            # もう片方は柄の側へ
        g.box('item', (-1, y - 0.4, -1), (2, 2, 2), t)
        return y + 1.5
    if style == 'ring':
        g.box('item', (-hw, y, -1), (width, 1.5, 2), t)
        g.box('item', (-0.6, y - 2.6, -2.8), (1.2, 2.6, 0.6), t)              # 横の輪
        g.box('item', (-0.6, y - 2.6, -2.8), (1.2, 0.6, 2), t)
        g.box('item', (-1.25, y - 0.5, -1.25), (2.5, 2.5, 2.5), t)
        return y + 2
    if style == 'claw':
        g.box('item', (-1.5, y, -1.5), (3, 1.2, 3), t)
        for dx in (-1.6, 0, 1.6):
            g.box('item', (dx - 0.4, y + 1.2, -0.9), (0.8, 2.4 if dx else 1.6, 0.6), t, rot=(0, 0, -22.5 * (dx / 1.6) if dx else 0), pivot=(dx, y + 1.2, 0))
        return y + 1.2
    if style == 'none':
        g.box('item', (-1, y, -1), (2, 0.8, 2), t)
        return y + 0.8
    if style == 'spiked':
        g.box('item', (-hw, y, -0.9), (width, 1.4, 1.8), t)
        for s in (-1, 1):
            g.box('item', (s * hw - (0.6 if s > 0 else 0.6), y + 0.4, -0.5), (1.2, 2.2, 1), L.metal2, rot=(0, 0, -45 * s), pivot=(s * hw, y + 0.7, 0))
        g.box('item', (-0.5, y - 1.5, -0.5), (1, 1.5, 1), L.metal2)
        return y + 1.4
    if style == 'shell':
        g.box('item', (-hw * 0.6, y, -1.8), (width * 0.6, 1.2, 3.6), t, pattern=lamellar)
        g.box('item', (-0.75, y + 0.2, -2.0), (1.5, 0.8, 0.3), L.gem, glow=True)
        return y + 1.2
    return guard(g, L, y, style, width)


def sword_segs(p, ls, ws):
    if p == 'long':
        return ((2 * ws, 2), (3 * ws, 13 * ls), (2.5 * ws, 2), (2 * ws, 1.5), (1, 1.5))
    if p == 'broad':
        return ((4 * ws, 12 * ls), (3.5 * ws, 2), (2.5, 1.5), (1, 1))
    if p == 'falchion':
        return ((3 * ws, 4 * ls), (3.5 * ws, 4 * ls), (4 * ws, 4 * ls), (4.5 * ws, 2, 0.25), (4 * ws, 1.5, 0.5), (3, 1.5, 0.75), (1.5, 1, 1))
    if p == 'scimitar':
        return tuple((3 * ws, 2 * ls, 0.035 * k * k) for k in range(8)) + ((2.5, 1.5, 2.2), (1.5, 1, 2.6))
    if p == 'leaf':
        return ((2, 2), (3 * ws, 3 * ls), (4 * ws, 4 * ls), (4.5 * ws, 3 * ls), (3.5 * ws, 2.5), (2.5, 2), (1.5, 1.5), (1, 1))
    if p == 'estoc':
        return ((1.5, 18 * ls), (1.2, 2), (1, 2))
    if p == 'cleaver':
        return ((5 * ws, 10 * ls), (5.5 * ws, 3), (5 * ws, 1.5), (3, 1))
    if p == 'flamberge':
        return tuple((3 * ws, 2 * ls, (0.4 if k % 2 else -0.4)) for k in range(8)) + ((2, 1.5), (1, 1.5))
    if p == 'tapered':
        n = 8
        return tuple((max(1, 3.6 * ws * (1 - k / n) + 1 * k / n), 2.2 * ls) for k in range(n)) + ((1, 1),)
    if p == 'xiphos':
        return ((3 * ws, 3 * ls), (2.4 * ws, 4 * ls), (3.4 * ws, 4 * ls), (4 * ws, 3 * ls), (3 * ws, 2), (1.5, 1.5), (1, 1))
    if p == 'kopis':
        return ((2.5 * ws, 4 * ls), (3 * ws, 4 * ls, -0.3), (3.6 * ws, 3 * ls, -0.8), (4.2 * ws, 2, -1.3), (3, 1.5, -1.6), (1.5, 1, -1.8))
    if p == 'khopesh':
        return ((2.5 * ws, 6 * ls), (3 * ws, 2, 0.5), (3 * ws, 2, 1.5), (3 * ws, 2, 2.8), (2.5, 1.5, 3.8), (1.5, 1, 4.4))
    if p == 'katana':
        return tuple((2.2 * ws, 2 * ls, 0.014 * k * k) for k in range(10)) + ((1.6, 1.2, 1.5), (1, 1, 1.6))
    if p in ('sawback', 'serrated'):
        return ((3 * ws, 14 * ls), (2.5 * ws, 2), (1.5, 1.5), (1, 1))
    if p == 'forked':
        return ((3 * ws, 15 * ls),)
    if p == 'gemblade':
        return ((2 * ws, 2), (3 * ws, 6 * ls), (3.5 * ws, 4 * ls), (2.5 * ws, 3), (1.5, 2), (1, 1))
    if p == 'boneblade':
        return ((3 * ws, 4 * ls), (2.5 * ws, 3 * ls, 0.3), (3.2 * ws, 3 * ls, -0.2), (2.4 * ws, 3 * ls, 0.3), (1.8, 2), (1, 1.5))
    return ((3, 14), (1, 2))


def blade_extras(g, L, p, y0, tip, ws, mat):
    if p == 'sawback':
        y = y0 + 2
        while y < tip - 3:
            g.box('item', (1.5 * ws, y, -0.3), (0.8, 0.8, 0.6), mat, rot=(0, 0, 45), pivot=(1.5 * ws, y, 0))
            y += 1.6
    elif p == 'serrated':
        y = y0 + 1
        k = 0
        while y < tip - 3:
            s = 1 if k % 2 else -1
            g.box('item', (s * 1.5 * ws - 0.35, y, -0.15), (0.7, 0.7, 0.3), mat)
            y += 1.2
            k += 1
    elif p == 'forked':
        for s in (-1, 1):
            g.box('item', (s * 0.9 - 0.5, tip, -0.4), (1, 4, 0.8), mat, pattern=G.ridge)
            g.box('item', (s * 0.9 - 0.3, tip + 4, -0.3), (0.6, 1.2, 0.6), mat)
    elif p == 'gemblade':
        g.box('item', (-0.3, y0, -0.62), (0.6, tip - y0 - 1, 0.2), L.gem, glow=True)


def make_sword(L):
    g = G.Gear(L.id + '_sword')
    g.bone('item')
    w = L.w
    p = w['sword']
    y = pommel2(g, L, 0, w['spommel'])
    y = grip2(g, L, y, 5 + (2 if p in ('cleaver', 'flamberge', 'katana') else 1), w['sgrip'])
    yg = y
    y = guard2(g, L, y, w['sguard'], w['sgw'])
    mat = {'gemblade': L.gem, 'boneblade': 'porcelain'}.get(p, L.blade)
    core = {'fuller': L.metal2, 'glow': L.gem, 'twotone': L.trim}.get(w['score'])
    if p in ('gemblade', 'boneblade'):
        core = None
    tip = blade(g, L, y, sword_segs(p, w['slen'], w['swid']), mat=mat, core=core, glow_core=(w['score'] == 'glow'))
    if w['score'] == 'inlay':
        g.box('item', (-0.3, y + 1, -0.62), (0.6, (tip - y) * 0.55, 0.2), L.trim, pattern=runes(L.rgb(L.gem)))
    blade_extras(g, L, p, y, tip, w['swid'], mat)
    motif_on_weapon(g, L, yg, tip, 'sword')
    return g


def spear_head(g, L, y, fam):
    M = L.blade
    if fam == 'winged':
        g.box('item', (-2.75, y, -0.5), (5.5, 1, 1), M)
        blade(g, L, y + 1, ((2, 1), (3, 2), (4, 3), (3, 2), (2, 2), (1, 2)))
    elif fam == 'leaf':
        blade(g, L, y, ((1.5, 1), (3, 2), (4, 3), (4.5, 2), (3.5, 2), (2.5, 2), (1, 2)))
    elif fam == 'partisan':
        g.box('item', (-3.5, y, -0.5), (7, 1, 1), M)
        for s in (-1, 1):
            g.box('item', (s * 3.5 - 0.5, y + 0.5, -0.5), (1, 2.5, 1), M)
        blade(g, L, y + 1, ((3, 3), (2.5, 4), (2, 4), (1.5, 2), (1, 1.5)))
    elif fam == 'glaive':
        blade(g, L, y, tuple((3.5, 2, 0.1 * k * k) for k in range(6)) + ((2.5, 1.5, 4), (1, 1.5, 4.8)))
        g.box('item', (-2.2, y, -0.4), (1.2, 2, 0.8), M)
    elif fam == 'trident':
        g.box('item', (-3.5, y, -0.6), (7, 1.2, 1.2), M)
        for x in (-3, 0, 3):
            h = 6 if x == 0 else 4.5
            g.box('item', (x - 0.5, y + 1.2, -0.5), (1, h, 1), M, pattern=G.ridge)
            g.box('item', (x - 0.9 if x <= 0 else x - 0.1, y + 1.2 + h - 1.6, -0.4), (1, 1, 0.8), M)
            g.box('item', (x - 0.3, y + 1.2 + h, -0.3), (0.6, 1, 0.6), M)
    elif fam == 'bident':
        g.box('item', (-2.5, y, -0.6), (5, 1.2, 1.2), M)
        for x in (-2, 2):
            g.box('item', (x - 0.5, y + 1.2, -0.5), (1, 6, 1), M, pattern=G.ridge)
            g.box('item', (x - 0.3, y + 7.2, -0.3), (0.6, 1.2, 0.6), M)
    elif fam == 'harpoon':
        blade(g, L, y, ((1.5, 3), (2.5, 2), (2, 1.5), (1, 1.5)))
        for k in range(2):
            g.box('item', (-2.2, y - 1 + k * 2, -0.4), (1.2, 1.5, 0.8), M, rot=(0, 0, -22.5), pivot=(-1, y - 1 + k * 2, 0))
            g.box('item', (1, y - 1 + k * 2, -0.4), (1.2, 1.5, 0.8), M, rot=(0, 0, 22.5), pivot=(1, y - 1 + k * 2, 0))
        g.box('item', (-0.2, y - 6, -1.1), (0.4, 6, 0.4), 'rope')
    elif fam == 'pike':
        blade(g, L, y, ((1.5, 5), (1.2, 2), (1, 2)))
    elif fam == 'ranseur':
        blade(g, L, y, ((2, 4), (1.5, 3), (1, 2)))
        for s in (-1, 1):
            g.box('item', (s * 1.2 - 0.4, y, -0.4), (0.8, 4, 0.8), M, rot=(0, 0, -22.5 * s), pivot=(s * 1.2, y, 0))
    elif fam == 'halberd':
        blade(g, L, y, ((1.5, 4), (1.2, 2), (1, 1.5)))
        g.box('item', (0.75, y - 3, -0.4), (4, 4.5, 0.8), M, pattern=G.edge)                          # 斧の刃
        g.box('item', (4.5, y - 3.5, -0.4), (0.8, 5.5, 0.8), M)
        g.box('item', (-2.5, y - 1, -0.4), (1.8, 1, 0.8), M)                                            # 背の鉤
    elif fam == 'boar':
        blade(g, L, y + 1.5, ((3, 2), (4, 3), (3, 2), (1.5, 2), (1, 1)))
        g.box('item', (-3, y, -0.5), (6, 1, 1), L.metal2)                                               # 横木
    elif fam == 'naginata':
        blade(g, L, y, tuple((2.4, 2, 0.05 * k * k) for k in range(7)) + ((1.6, 1.5, 2.2), (1, 1, 2.6)))
        g.box('item', (-1.3, y - 0.8, -1.3), (2.6, 0.8, 2.6), L.trim)
    elif fam == 'flame':
        blade(g, L, y, tuple((2.6, 1.5, (0.5 if k % 2 else -0.5)) for k in range(6)) + ((1.5, 1.5), (1, 1)))
    elif fam == 'hook':
        blade(g, L, y, ((1.5, 5), (1.2, 2), (1, 1.5)))
        g.box('item', (0.75, y + 1, -0.4), (2, 0.9, 0.8), M)
        g.box('item', (2.2, y + 1, -0.4), (0.9, 2.5, 0.8), M)
    elif fam == 'crescent':
        g.box('item', (-3.5, y + 0.5, -0.4), (7, 1, 0.8), M)
        for s in (-1, 1):
            g.box('item', (s * 3.3 - 0.5, y + 1.3, -0.4), (1, 2.5, 0.8), M, rot=(0, 0, -22.5 * s), pivot=(s * 3.3, y + 1.3, 0))
        blade(g, L, y + 1.5, ((1.5, 3), (1, 1.5)))
    return y + 8


def make_spear(L):
    g = G.Gear(L.id + '_spear')
    g.bone('item')
    w = L.w
    butt = w['butt']
    if butt == 'spike':
        g.box('item', (-0.5, 0, -0.5), (1, 1.2, 1), L.metal2)
        g.box('item', (-0.9, 1.2, -0.9), (1.8, 1.3, 1.8), L.metal2)
    elif butt == 'ball':
        g.box('item', (-1.2, 0, -1.2), (2.4, 2.5, 2.4), L.trim)
    elif butt == 'ring':
        g.box('item', (-0.9, 0, -0.9), (1.8, 2.5, 1.8), L.metal2)
        g.box('item', (-1.2, 1.6, -1.2), (2.4, 0.6, 2.4), L.trim)
    else:
        g.box('item', (-0.9, 0, -0.9), (1.8, 2.5, 1.8), L.metal2)
    length = w['shaft'] + (6 if w['spear'] in ('pike', 'naginata') else 0)
    g.box('item', (-0.75, 2.5, -0.75), (1.5, length, 1.5), L.wood, pattern=G.bands)
    g.box('item', (-0.85, 2.5 + length * 0.35, -0.85), (1.7, 5, 1.7), L.leather, pattern=G.wrap)
    for k in range(w['bands']):
        g.box('item', (-0.9, 2.5 + length * (0.2 + 0.25 * k), -0.9), (1.8, 0.8, 1.8), L.trim)
    y = 2.5 + length
    g.box('item', (-1, y, -1), (2, 3, 2), L.metal2, pattern=dots(L.rgb(L.trim), 2, 1))
    if w['tassel']:
        g.box('item', (-1.25, y - 2, -1.25), (2.5, 2, 2.5), L.cloth)
        g.box('item', (-1, y - 4.5, -1), (2, 2.5, 2), L.cloth)
    y += 3
    spear_head(g, L, y, w['spear'])
    motif_on_weapon(g, L, y - 2, y + 8, 'spear')
    return g


def dagger_segs(p, ls):
    if p == 'double':
        return ((2.5, 4 * ls), (2, 2), (1.5, 1.5), (1, 1))
    if p == 'hunting':
        return ((2, 3 * ls), (2.5, 2, 0.25), (2.5, 1.5, 0.5), (2, 1.5, 0.85), (1, 1, 1.25))
    if p == 'kris':
        return tuple((2.2, 1.5 * ls, (0.45 if k % 2 else -0.45)) for k in range(5)) + ((1.5, 1), (1, 1))
    if p == 'stiletto':
        return ((1.2, 7 * ls), (1, 1.5))
    if p == 'leafd':
        return ((1.5, 1.5), (2.5, 2 * ls), (3, 2 * ls), (2.2, 1.5), (1.2, 1.5))
    if p == 'broadd':
        return ((3.5, 5 * ls), (3, 1.5), (1.5, 1))
    if p == 'tanto':
        return ((2.2, 6 * ls), (2.2, 1, 0.3), (1.2, 1.2, 0.6))
    if p == 'karambit':
        return ((2, 2), (2.2, 1.5, -0.4), (2.2, 1.5, -1.0), (2, 1.2, -1.8), (1.4, 1, -2.6), (1, 0.8, -3.2))
    if p == 'cinquedea':
        return ((5, 2), (4.2, 2 * ls), (3.4, 2 * ls), (2.4, 1.5), (1.2, 1.5))
    if p == 'parrying':
        return ((2, 5 * ls), (1.6, 1.5), (1, 1))
    if p == 'needle':
        return ((1, 8 * ls), (0.8, 1.5))
    if p == 'cleaverd':
        return ((3.5, 4 * ls), (4, 1.5), (3.6, 1), (2, 0.8))
    return ((2, 5), (1, 1))


def make_dagger(L):
    g = G.Gear(L.id + '_dagger')
    g.bone('item')
    w = L.w
    p = w['dagger']
    y = pommel2(g, L, 0, w['dpommel']) - 0.5
    y = grip2(g, L, y, 4, w['dgrip'], r=0.65)
    yg = y
    y = guard2(g, L, y, w['dguard'], 5)
    tip = blade(g, L, y, dagger_segs(p, w['dlen']))
    if p == 'parrying':
        for s in (-1, 1):
            g.box('item', (s * 1.6 - 0.4, y, -0.4), (0.8, 4, 0.8), L.blade, rot=(0, 0, -22.5 * s), pivot=(s * 1.6, y, 0))
    motif_on_weapon(g, L, yg, tip, 'dagger')
    return g


# 基本・製作の武器の部品(決まった組)
FIXED_WEAPONS = {
    'base': dict(sword='long', sguard='cross', spommel='block', sgrip='leather', score='fuller', slen=1, swid=1, sgw=9,
                 spear='winged', butt='cap', tassel=False, shaft=34, bands=2, dagger='double', dguard='down', dpommel='block', dgrip='leather', dlen=1),
    'craft_riefe': dict(sword='tapered', sguard='cross', spommel='disc', sgrip='leather', score='plain', slen=1, swid=1, sgw=9,
                        spear='winged', butt='spike', tassel=True, shaft=33, bands=2, dagger='double', dguard='bar', dpommel='disc', dgrip='wood', dlen=1),
    'craft_elda': dict(sword='leaf', sguard='wing', spommel='gem', sgrip='wood', score='inlay', slen=1, swid=1, sgw=8,
                       spear='leaf', butt='cap', tassel=False, shaft=36, bands=1, dagger='leafd', dguard='wing', dpommel='gem', dgrip='leather', dlen=1),
    'craft_calm': dict(sword='scimitar', sguard='crescent', spommel='gem', sgrip='cloth', score='twotone', slen=1, swid=1, sgw=9,
                       spear='partisan', butt='ball', tassel=True, shaft=33, bands=3, dagger='kris', dguard='crescent', dpommel='tassel', dgrip='cloth', dlen=1),
    'craft_glacie': dict(sword='cleaver', sguard='bar', spommel='ring', sgrip='leather', score='plain', slen=1, swid=1, sgw=7,
                         spear='harpoon', butt='spike', tassel=False, shaft=36, bands=2, dagger='broadd', dguard='bar', dpommel='ring', dgrip='bone', dlen=1),
    'craft_nocte': dict(sword='flamberge', sguard='spiked', spommel='spike', sgrip='wire', score='fuller', slen=1, swid=1, sgw=10,
                        spear='trident', butt='ring', tassel=False, shaft=36, bands=2, dagger='stiletto', dguard='cross', dpommel='spike', dgrip='leather', dlen=1),
}


# ------------------------------------------------------------------ 防具(骨は Fantasy Armor と同じ。右 = x 負、前 = z 負)
ARMOR_BONES = [('bipedHead', (0, 24, 0), None), ('armorHead', (0, 24, 0), 'bipedHead'),
               ('bipedBody', (0, 24, 0), None), ('armorBody', (0, 24, 0), 'bipedBody'),
               ('bipedRightArm', (-4, 22, 0), None), ('armorRightArm', (-4, 22, 0), 'bipedRightArm'),
               ('bipedLeftArm', (4, 22, 0), None), ('armorLeftArm', (4, 22, 0), 'bipedLeftArm'),
               ('bipedRightLeg', (-2, 12, 0), None), ('armorRightLeg', (-2, 12, 0), 'bipedRightLeg'),
               ('armorRightBoot', (-2, 12, 0), 'bipedRightLeg'),
               ('bipedLeftLeg', (2, 12, 0), None), ('armorLeftLeg', (2, 12, 0), 'bipedLeftLeg'),
               ('armorLeftBoot', (2, 12, 0), 'bipedLeftLeg')]
SLOT_BONES = {'helm': ('armorHead',), 'armor': ('armorBody', 'armorRightArm', 'armorLeftArm'),
              'greaves': ('armorRightLeg', 'armorLeftLeg'), 'boots': ('armorRightBoot', 'armorLeftBoot')}


class Armor(G.Gear):
    """防具の組(4 部位)。左右の部位は右を書いて左へ写す。"""

    def __init__(self, name):
        super().__init__(name)
        for n, p, par in ARMOR_BONES:
            self.bone(n, p, par)

    def pair(self, right_bone, origin, size, mat, **kw):
        """右の部位の箱と、x を写した左の箱。"""
        self.box(right_bone, origin, size, mat, **kw)
        left = right_bone.replace('Right', 'Left')
        ox, oy, oz = origin
        kw2 = dict(kw)
        if kw2.get('rot'):
            rx, ry, rz = kw2['rot']
            kw2['rot'] = (rx, -ry, -rz)
            px, py, pz = kw2.get('pivot') or origin
            kw2['pivot'] = (-px, py, pz)
        self.box(left, (-ox - size[0], oy, oz), size, mat, **kw2)


def helm(a, L):
    h, fam, M, M2, T = 'armorHead', L.helm, L.metal, L.metal2, L.trim
    gem = L.rgb(L.gem)
    if fam == 'great':
        a.box(h, (-5, 24, -5), (10, 8.5, 10), M, pattern=slit)
        a.box(h, (-4.5, 32.5, -4.5), (9, 1, 9), M)                       # 角を落とした頂
        a.box(h, (-3.5, 33.5, -3.5), (7, 0.75, 7), M2)
        a.box(h, (-5.25, 29.5, -5.25), (10.5, 0.75, 10.5), T)               # 額の帯
        a.box(h, (-0.5, 24.5, -5.6), (1, 6, 0.6), M2)                       # 鼻筋の補強
        a.box(h, (-1, 34, 1), (2, 2.5, 2), L.cloth)                         # 頂の飾り
    elif fam == 'kettle':
        a.box(h, (-4.6, 22, -4.6), (1, 7, 9.2), 'mail')
        a.box(h, (3.6, 22, -4.6), (1, 7, 9.2), 'mail')
        a.box(h, (-4.6, 22, 3.6), (9.2, 7, 1), 'mail')
        a.box(h, (-4.6, 22, -4.6), (9.2, 2.5, 1), 'mail')
        a.box(h, (-4.5, 29.5, -4.5), (9, 3.5, 9), M)
        a.box(h, (-3.5, 33, -3.5), (7, 1, 7), M)
        a.box(h, (-2.5, 34, -2.5), (5, 0.5, 5), M2)
        a.box(h, (-7, 29, -7), (14, 1, 14), M2, pattern=dots(L.rgb(T), 3, 0))
        a.box(h, (-4.75, 30, -4.75), (9.5, 1, 9.5), L.leather2)
    elif fam == 'sallet':
        a.box(h, (-4.75, 25, -4.75), (9.5, 8, 9.5), M, pattern=slit)
        a.box(h, (-3.75, 33, -3.75), (7.5, 1, 7.5), M)
        a.box(h, (-4.25, 23, 3.25), (8.5, 2, 3), M)                         # 後ろへ伸びる尾
        a.box(h, (-3.75, 22, 5.25), (7.5, 1.5, 1.5), M2)
        a.box(h, (-4.9, 23, -4.9), (9.8, 3, 1), M2)                         # 顎当て
        a.box(h, (-0.5, 33.5, -4), (1, 1, 8), T)                            # 稜
    elif fam == 'barbute':
        a.box(h, (-4.75, 23.5, -4.75), (9.5, 9, 9.5), M, pattern=tslot)
        a.box(h, (-3.75, 32.5, -3.75), (7.5, 1, 7.5), M)
        a.box(h, (-0.5, 33.5, -3), (1, 1.5, 6), M2)
        a.box(h, (-4.95, 23.5, -1), (0.4, 2, 2), T)
        a.box(h, (4.55, 23.5, -1), (0.4, 2, 2), T)
    elif fam == 'circlet':
        a.box(h, (-4.5, 28.5, -4.5), (9, 1.5, 9), T, pattern=dots(gem, 3, 0))
        a.box(h, (-1, 29, -4.9), (2, 2, 0.6), L.gem, glow=True)
        for s in (-1, 1):                                                    # 枝のように伸びる飾り
            a.box(h, (s * 4.2 - 0.4, 30, -2), (0.8, 3, 0.8), L.wood, rot=(0, 0, -22.5 * s), pivot=(s * 4.2, 30, 0))
            a.box(h, (s * 5.2 - 0.4, 32, -1.5), (0.8, 2, 0.8), L.wood, rot=(0, 0, -45 * s), pivot=(s * 5.2, 32, 0))
            a.box(h, (s * 4.8 - 0.6, 31, -2.6), (1.2, 0.6, 1.2), 'leaf')
        a.box(h, (-4.6, 22, 2), (9.2, 9, 2.6), L.cloth)                      # 後ろへ垂れる布
    elif fam == 'hood':
        a.box(h, (-4.75, 23, -4.75), (9.5, 9.5, 9.5), L.cloth)
        a.box(h, (-3.75, 32.5, -2.5), (7.5, 1.5, 7), L.cloth)
        a.box(h, (-2, 33.5, 1), (4, 1.5, 4), L.cloth)                       # 後ろへ尖る
        a.box(h, (-4.25, 25, -5.0), (8.5, 6.5, 0.3), 'cloth_black')         # 顔の影
        a.box(h, (-4.25, 31.4, -5.2), (8.5, 0.5, 0.5), L.cloth)
        a.box(h, (-4.3, 29.5, -4.3), (8.6, 1, 8.6), M, pattern=dots(L.rgb(T), 3, 0))   # 中の鉄の鉢の縁
    elif fam == 'turban':
        a.box(h, (-4.8, 27, -4.8), (9.6, 5.5, 9.6), L.cloth)
        for k in range(3):
            a.box(h, (-5 + k * 0.2, 27.5 + k * 1.6, -5 + k * 0.2), (10 - k * 0.4, 1, 10 - k * 0.4), 'cloth_white' if k % 2 else L.cloth)
        a.box(h, (-1, 31, -5.4), (2, 2, 0.6), L.gem, glow=True)                       # 額の宝石
        a.box(h, (-0.5, 33, -5.2), (1, 2.5, 0.5), 'cloth_white')                       # 羽飾り
        a.box(h, (-4.6, 23, -4.9), (9.2, 3.5, 0.5), L.cloth)                           # 口元の覆い
        a.box(h, (-4.6, 22, 3.8), (9.2, 6, 1), L.cloth)
    elif fam == 'spike':
        a.box(h, (-4.75, 25, -4.75), (9.5, 7, 9.5), M, pattern=lamellar)
        a.box(h, (-3.5, 32, -3.5), (7, 1.5, 7), M)
        a.box(h, (-2, 33.5, -2), (4, 1.5, 4), M2)
        a.box(h, (-0.75, 35, -0.75), (1.5, 3, 1.5), T)                       # 頂の尖り
        a.box(h, (-4.9, 22.5, -4.9), (1.5, 5, 9.8), 'mail')
        a.box(h, (3.4, 22.5, -4.9), (1.5, 5, 9.8), 'mail')
        a.box(h, (-4.9, 22.5, 3.4), (9.8, 5, 1.5), 'mail')
        a.box(h, (-0.5, 25.5, -5.6), (1, 5, 0.8), M2)                        # 鼻当て
    elif fam == 'horned':
        a.box(h, (-4.9, 24.5, -4.9), (9.8, 8, 9.8), M, pattern=slit)
        a.box(h, (-3.9, 32.5, -3.9), (7.8, 1, 7.8), M)
        a.box(h, (-5.1, 24.5, -5.1), (10.2, 1.2, 10.2), 'fur_white')
        for s in (-1, 1):                                                     # 角(外へ、上へ)
            a.box(h, ((5 if s > 0 else -7), 30, -1), (2, 1.6, 1.6), 'bone')
            a.box(h, ((6.5 if s > 0 else -8.3), 31, -0.9), (1.8, 2.2, 1.4), 'bone')
            a.box(h, ((7.2 if s > 0 else -8.6), 33, -0.8), (1.4, 2, 1.2), 'bone')
            a.box(h, ((7.5 if s > 0 else -8.5), 35, -0.7), (1, 1.4, 1), 'bone')
    elif fam == 'fur_hood':
        a.box(h, (-5, 23, -5), (10, 10, 10), 'fur_white' if L.region == 'glacie' else 'fur_grey')
        a.box(h, (-4.2, 24.5, -5.2), (8.4, 6.5, 0.4), 'cloth_black')
        a.box(h, (-5.4, 23, -5.4), (10.8, 2, 10.8), 'fur_white')
        for s in (-1, 1):                                                     # 獣の耳
            a.box(h, (s * 3 - 1, 33, -1), (2, 2, 1.5), 'fur_grey')
        a.box(h, (-4, 31, -6), (8, 2, 1.5), 'fur_grey')                       # 獣の鼻先
        a.box(h, (-3.5, 30.4, -6.3), (1, 0.8, 0.4), 'porcelain')
        a.box(h, (2.5, 30.4, -6.3), (1, 0.8, 0.4), 'porcelain')
    elif fam == 'mask':
        a.box(h, (-4.75, 23, -4.75), (9.5, 9.5, 9.5), L.cloth)
        a.box(h, (-4, 23.5, -5.3), (8, 7.5, 0.6), 'porcelain', pattern=eyes)
        a.box(h, (-0.5, 26, -5.6), (1, 2, 0.4), 'porcelain')
        a.box(h, (-4.25, 31, -5.2), (8.5, 1, 0.5), T)
        a.box(h, (-3, 32.5, -2), (6, 1.5, 6), L.cloth)
        if L.motif == 'puppet':
            for x in (-3, 3):
                a.box(h, (x - 0.1, 33, -0.1), (0.2, 6, 0.2), 'string_dark')
    elif fam == 'wrapped':
        a.box(h, (-4.6, 23.5, -4.6), (9.2, 9, 9.2), 'bandage')
        for k in range(4):
            a.box(h, (-4.8, 24.5 + k * 2, -4.8), (9.6, 0.8, 9.6), 'bandage', rot=(0, 0, 6 if k % 2 else -6), pivot=(0, 25 + k * 2, 0))
        a.box(h, (-3.5, 28, -4.9), (7, 1, 0.4), 'cloth_black')                             # 目の隙間
        a.box(h, (-1, 32.5, -4.9), (2, 2, 0.5), L.gem, glow=True)
        a.box(h, (2.5, 24, -0.5), (2.5, 1, 1), 'bandage')
    elif fam == 'skull':
        a.box(h, (-4.75, 24, -4.75), (9.5, 8.5, 9.5), 'porcelain', pattern=eyes)
        a.box(h, (-3.75, 32.5, -3.75), (7.5, 1, 7.5), 'porcelain')
        a.box(h, (-4, 22.5, -5.2), (8, 2, 1), 'porcelain', pattern=lambda f, x, y, w, hh: (30, 26, 30) if f == 'north' and x % 2 == 1 else None)  # 歯
        a.box(h, (-4.9, 22, -1), (9.8, 8, 6), L.cloth)                       # 頭巾
        for s in (-1, 1):
            a.box(h, ((4.5 if s > 0 else -6.5), 30, -2), (2, 1.5, 1.5), 'porcelain')
            a.box(h, ((5.8 if s > 0 else -7.3), 30.5, -2.6), (1.5, 1.5, 1.2), 'porcelain')
    motif_on_armor(a, L, 'helm')


def chest(a, L):
    b, fam, M, M2, T = 'armorBody', L.chest, L.metal, L.metal2, L.trim
    gem, tr = L.rgb(L.gem), L.rgb(T)
    R = 'armorRightArm'
    if fam == 'plate':
        a.box(b, (-4.75, 12.5, -3), (9.5, 11.5, 6), M)
        a.box(b, (-4, 15, -3.6), (8, 8, 0.6), M, pattern=G.ridge)
        a.box(b, (-4.5, 23.5, -3.4), (9, 1.5, 6.8), M2, pattern=dots(tr, 3, 0))
        a.box(b, (-5, 10, -3.2), (10, 3, 6.4), M2, pattern=G.lames)
        a.box(b, (-5, 13, -3.25), (10, 1, 6.5), L.leather2)
        a.box(b, (-1, 12.75, -3.5), (2, 1.5, 0.4), T)
        a.box(b, (-2, 6, -3.7), (4, 7, 0.4), L.cloth)                         # 前垂れ
        a.pair(R, (-9.5, 19.5, -3), (6, 5, 6), M, pattern=edge_rivets(tr))      # 肩当て
        a.pair(R, (-9.5, 17.5, -2.8), (6, 2, 5.6), M2, pattern=G.lames)
        a.pair(R, (-9.6, 24.2, -3.1), (6.2, 0.5, 6.2), T)
        a.pair(R, (-8.6, 14.5, -2.6), (5.2, 2, 5.2), M)                         # 肘当て
        a.pair(R, (-9.1, 15, -0.75), (0.6, 1.2, 1.5), T)
        a.pair(R, (-8.5, 12, -2.5), (5, 2.5, 5), M2, pattern=edge_rivets(tr))   # 腕当て
    elif fam == 'brigandine':
        a.box(b, (-4.8, 9, -2.7), (9.6, 4, 5.4), 'mail')
        a.box(b, (-4.6, 12.5, -2.6), (9.2, 11, 5.2), L.cloth, pattern=grid_studs(tr))
        a.box(b, (-4.8, 12.5, -2.8), (9.6, 1.5, 5.6), L.leather2)
        a.box(b, (-0.75, 12.25, -3), (1.5, 2, 0.4), T)
        a.box(b, (-5, 22.5, -3.2), (10, 2, 6.4), 'fur' if L.region != 'calm' else L.cloth)
        a.pair(R, (-8.4, 15, -2.4), (4.8, 8, 4.8), 'mail')
        a.pair(R, (-8.7, 21, -2.7), (5.4, 2.5, 5.4), M2, pattern=edge_rivets(tr))
        a.pair(R, (-8.5, 12, -2.5), (5, 3, 5), L.leather, pattern=grid_studs(tr))
    elif fam == 'lamellar':
        a.box(b, (-4.7, 11, -2.9), (9.4, 13, 5.8), M, pattern=lamellar)
        a.box(b, (-5, 8, -3), (10, 3.5, 6), M2, pattern=lamellar)
        a.box(b, (-4.9, 13, -3.1), (9.8, 1.5, 6.2), L.cloth)
        a.box(b, (-0.75, 12.75, -3.4), (1.5, 2, 0.4), T)
        a.box(b, (-4, 22, -3.2), (8, 2.2, 6.4), L.cloth)
        a.box(b, (-1.2, 18.5, -3.5), (2.4, 2.4, 0.5), T, pattern=lambda f, x, y, w, h: gem if (x, y) == (1, 1) else None)   # 胸の円盤
        a.pair(R, (-9, 18, -2.8), (5.6, 6, 5.6), M, pattern=lamellar)
        a.pair(R, (-8.5, 12, -2.5), (5, 3.5, 5), L.leather, pattern=dots(tr, 2, 1))
    elif fam == 'scale':
        a.box(b, (-4.7, 11, -2.9), (9.4, 13, 5.8), M, pattern=scales)
        a.box(b, (-5, 9, -3), (10, 2.5, 6), L.leather2)
        a.box(b, (-4.9, 13, -3.1), (9.8, 1.2, 6.2), L.leather2)
        a.box(b, (-4.4, 22.4, -3.3), (8.8, 2, 6.6), T)
        a.pair(R, (-9, 18.5, -2.9), (5.8, 5.5, 5.8), M, pattern=scales)
        a.pair(R, (-8.5, 12, -2.5), (5, 3.5, 5), L.leather, pattern=G.wrap)
    elif fam == 'leather':
        a.box(b, (-4.6, 11.5, -2.6), (9.2, 12.5, 5.2), L.leather)
        a.box(b, (-4.8, 12.5, -2.8), (9.6, 1.5, 5.6), L.leather2)
        a.box(b, (-0.75, 12.25, -3.0), (1.5, 2, 0.4), T)
        a.box(b, (-4.6, 21, -2.9), (2, 3, 0.4), L.leather2)
        a.box(b, (-4.2, 15, -2.9), (1, 7, 0.4), L.leather2, rot=(0, 0, 45), pivot=(0, 18, -2.9))    # 斜めの革紐
        a.box(b, (-5, 22.5, -3.1), (10, 2, 6.2), L.cloth)
        a.box(b, (2.6, 8, -2.9), (2, 5, 0.6), L.cloth)                                              # 腰の垂れ
        a.pair(R, (-8.7, 20, -2.7), (5.4, 4, 5.4), L.leather, pattern=dots(tr, 2, 1))
        a.pair(R, (-8.5, 12, -2.5), (5, 3.5, 5), L.leather2, pattern=G.wrap)
    elif fam == 'robe':
        a.box(b, (-4.6, 7, -2.6), (9.2, 17, 5.2), L.cloth)
        a.box(b, (-1, 7, -2.8), (2, 17, 0.4), T if L.trim not in ('bark',) else L.leather2)          # 前の縁取り
        a.box(b, (-4.8, 12.5, -2.8), (9.6, 1.5, 5.6), L.leather2)
        a.box(b, (-0.8, 12.25, -3.0), (1.6, 2, 0.4), L.gem, glow=True)
        a.box(b, (-5, 22, -3.1), (10, 2.5, 6.2), M, pattern=dots(tr, 3, 0))                          # 喉当て
        a.pair(R, (-9, 19.5, -2.9), (5.8, 4.5, 5.8), M, pattern=edge_rivets(tr))
        a.pair(R, (-8.5, 10, -2.6), (5, 6, 5.2), L.cloth)                                             # 袖
        a.box(b, (-4.4, 5.5, 2.6), (8.8, 18, 1), L.cloth)                                             # 背の外套
    elif fam == 'fur_coat':
        a.box(b, (-4.7, 9, -2.8), (9.4, 15, 5.6), L.leather)
        a.box(b, (-5.2, 21.5, -3.3), (10.4, 3, 6.6), 'fur_white')
        a.box(b, (-4.9, 9, -3.0), (2.4, 12.5, 0.4), 'fur_white')
        a.box(b, (2.5, 9, -3.0), (2.4, 12.5, 0.4), 'fur_white')
        a.box(b, (-4.9, 13, -3.1), (9.8, 1.5, 6.2), L.leather2)
        a.box(b, (-1, 12.75, -3.4), (2, 2, 0.4), T)
        a.pair(R, (-9.2, 19, -3), (6, 5, 6), 'fur_white' if L.region == 'glacie' else 'fur_grey')
        a.pair(R, (-8.5, 12, -2.5), (5, 7, 5), L.leather, pattern=dots(tr, 3, 5))
        a.pair(R, (-8.6, 12, -2.6), (5.2, 1.5, 5.2), 'fur_white')
    motif_on_armor(a, L, 'armor')


def legs(a, L):
    fam, M, M2, T = L.legs, L.metal, L.metal2, L.trim
    tr = L.rgb(T)
    R = 'armorRightLeg'
    a.pair(R, (-4.3, 10.5, -2.7), (4.7, 1.5, 5.4), L.leather2)                       # 腰の帯(脚の骨に付ける: 脚甲だけ着ても見える)
    if fam == 'plate':
        a.pair(R, (-4.4, 6.5, -2.6), (4.8, 4, 5.2), M)                                # 腿当て
        a.pair(R, (-4.5, 7, -3.4), (4.8, 4.5, 1), M, pattern=G.lames)                 # 腿の前の重ね板
        a.pair(R, (-4.6, 3, -3.4), (5.2, 3, 1.8), M, pattern=edge_rivets(tr))         # 膝当て
        a.pair(R, (-4.9, 3.4, -2.6), (0.9, 2.3, 2.6), M2)                             # 膝当ての翼(外側)
        a.pair(R, (-4.3, 3.5, -2.6), (4.6, 3.5, 5.2), M2, pattern=G.lames)
    elif fam == 'mail':
        a.pair(R, (-4.3, 3, -2.5), (4.6, 8, 5), 'mail')
        a.pair(R, (-4.4, 6.5, -2.9), (4.8, 4.5, 1), L.leather, pattern=grid_studs(tr))
        a.pair(R, (-4.0, 3.5, -3.4), (4, 2.5, 1.2), M, pattern=edge_rivets(tr))
    elif fam == 'leather':
        a.pair(R, (-4.3, 3.5, -2.5), (4.6, 7.5, 5), L.leather)
        a.pair(R, (-4.4, 7.5, -2.7), (4.8, 1, 5.4), L.leather2)
        a.pair(R, (-4.0, 3.5, -3.1), (4, 3, 0.8), L.leather2, pattern=dots(tr, 2, 1))
        a.pair(R, (-4.6, 6, -1.5), (0.4, 4, 3), L.cloth)                              # 外側の垂れ布
    elif fam == 'cloth':
        a.pair(R, (-4.4, 3, -2.7), (4.8, 8.5, 5.4), L.cloth)                          # 緩いズボン
        a.pair(R, (-4.2, 3, -2.6), (4.4, 2, 5.2), L.leather2, pattern=G.wrap)         # 脛の巻き
        a.pair(R, (-4.5, 8, -3.1), (4.8, 3, 0.5), T if T not in ('bark',) else L.leather2, pattern=dots(L.rgb(L.gem), 2, 1))
    elif fam == 'fur':
        a.pair(R, (-4.3, 3, -2.5), (4.6, 8, 5), L.leather)
        a.pair(R, (-4.6, 7, -2.8), (5.2, 4, 5.6), 'fur_white' if L.region == 'glacie' else 'fur_grey')
        a.pair(R, (-4.1, 3.5, -3.2), (3.8, 2.5, 1), M, pattern=edge_rivets(tr))
    motif_on_armor(a, L, 'greaves')


def boots(a, L):
    fam, M, M2, T = L.boots, L.metal, L.metal2, L.trim
    tr = L.rgb(T)
    R = 'armorRightBoot'
    if fam == 'sabaton':
        a.pair(R, (-4.4, 1.5, -2.6), (4.8, 4.5, 5.2), M, pattern=edge_rivets(tr))     # 脛当て
        a.pair(R, (-4.5, 0, -3.8), (5, 2, 6.2), M2, pattern=G.lames)                    # 重ねた板
        a.pair(R, (-4.0, 0, -4.8), (4, 1.5, 1), M)                                      # つま先
        a.pair(R, (-4.5, 5.6, -2.7), (5, 0.5, 5.4), T)
    elif fam == 'leather':
        a.pair(R, (-4.4, 0.5, -2.6), (4.8, 5.5, 5.2), L.leather)
        a.pair(R, (-4.6, 5, -2.8), (5.2, 1.5, 5.6), L.leather2)                       # 折り返し
        a.pair(R, (-4.0, 0.5, -3.8), (4, 2, 1.3), L.leather)
        a.pair(R, (-4.5, 0, -4), (5, 0.5, 6.5), L.leather2)                           # 靴底
        a.pair(R, (-4.5, 2.6, -2.7), (5, 0.75, 5.4), L.leather2)
        a.pair(R, (-2.4, 2.5, -2.9), (0.8, 1, 0.3), T)                               # 留め金
    elif fam == 'fur':
        a.pair(R, (-4.4, 0.5, -2.6), (4.8, 5.5, 5.2), L.leather)
        a.pair(R, (-4.7, 4.5, -2.9), (5.4, 2, 5.8), 'fur_white' if L.region == 'glacie' else 'fur_grey')
        a.pair(R, (-4.0, 0.5, -3.8), (4, 2, 1.3), L.leather)
        a.pair(R, (-4.5, 0, -4), (5, 0.5, 6.5), L.leather2)
        a.pair(R, (-3.6, 0.5, -4.1), (3.2, 1.2, 0.4), M)
    elif fam == 'wrap':
        a.pair(R, (-4.3, 0, -3.6), (4.6, 0.8, 6), L.leather2)                         # 底
        for k in range(4):
            a.pair(R, (-4.4, 0.8 + k * 1.3, -2.6), (4.8, 0.8, 5.2), L.cloth if k % 2 else 'cloth_white')   # 巻き布
        a.pair(R, (-4.0, 0.5, -3.7), (4, 1, 1.1), L.leather)
        a.pair(R, (-4.5, 5.5, -2.7), (5, 0.6, 5.4), T)
    elif fam == 'greave':
        a.pair(R, (-4.4, 0.5, -2.6), (4.8, 6.5, 5.2), L.leather)
        a.pair(R, (-4.5, 1.5, -3.2), (4.8, 6, 1), M, pattern=G.ridge)                 # 前の脛当て(高い)
        a.pair(R, (-4.0, 0.5, -3.8), (4, 2, 1.3), M2)
        a.pair(R, (-4.5, 0, -4), (5, 0.5, 6.5), L.leather2)
    motif_on_armor(a, L, 'boots')


def motif_on_armor(a, L, slot):
    """主題の飾り(遠目で分かる大きさ)。部位ごとに置く所を決める。"""
    m = L.motif
    gem = L.gem
    if slot == 'armor':
        R = 'armorRightArm'
        if m in ('crystal', 'salt'):
            a.pair(R, (-9, 24, -1.5), (1.5, 3, 1.5), gem, rot=(0, 0, 22.5), pivot=(-8, 24, 0), glow=True)
            a.pair(R, (-7.2, 24, 0.5), (1.2, 2.2, 1.2), gem, rot=(0, 0, -22.5), pivot=(-6.5, 24, 0), glow=True)
            a.box('armorBody', (-0.75, 19, -3.9), (1.5, 2.5, 0.6), gem, glow=True)
        elif m == 'ice':
            for k, (x, h) in enumerate(((-9, 3), (-7.4, 2), (-5.8, 1.5))):
                a.pair(R, (x, 24, -0.75), (1.2, h, 1.5), 'ice')
        elif m == 'fire':
            a.box('armorBody', (-3, 16, -3.75), (0.6, 6, 0.3), 'gem_fire', glow=True)
            a.box('armorBody', (2.2, 15, -3.75), (0.6, 5, 0.3), 'gem_fire', glow=True)
            a.box('armorBody', (-1.5, 18, -3.75), (3, 0.6, 0.3), 'gem_fire', glow=True)
            a.pair(R, (-9.6, 21, -1), (0.4, 3, 0.4), 'gem_fire', glow=True)
        elif m == 'bone':
            for k in range(4):
                a.box('armorBody', (-4.2, 14 + k * 2.2, -3.8), (8.4, 0.9, 0.8), 'porcelain')   # 肋骨
            a.box('armorBody', (-0.6, 13.5, -3.9), (1.2, 9.5, 0.9), 'porcelain')
            a.pair(R, (-9.8, 22.5, -2), (3.2, 3, 4), 'porcelain', pattern=eyes_small)          # 髑髏の肩当て
        elif m == 'root':
            for k in range(4):
                a.box('armorBody', (-4.9 + k * 2.6, 10 + (k % 2) * 3, -3.5), (1, 9 - (k % 2) * 3, 0.8), 'bark')
            a.pair(R, (-9.3, 23.5, -2), (2.5, 1, 4), 'moss')
            a.pair(R, (-8, 24.5, -1), (1.2, 1.5, 1.2), 'leaf')
        elif m == 'fungus':
            a.pair(R, (-9.5, 24, -2.5), (4, 1, 4), 'cap_red')
            a.pair(R, (-8.8, 25, -1.8), (2.6, 0.8, 2.6), 'cap_red')
            a.pair(R, (-7.8, 23.4, -0.8), (0.8, 1, 0.8), 'porcelain')
            a.box('armorBody', (2.2, 19.5, -3.7), (2, 0.8, 1.5), 'cap_brown')
        elif m == 'glow':
            for (x, y) in ((-3, 20), (2.5, 17), (-1, 15)):
                a.box('armorBody', (x, y, -3.6), (0.8, 0.8, 0.4), gem, glow=True)
            a.pair(R, (-9.3, 22.5, -0.5), (0.8, 0.8, 1), gem, glow=True)
        elif m == 'web':
            for k in range(3):
                a.box('armorBody', (-4.8, 14 + k * 3, -3.7), (9.6, 0.2, 0.2), 'web')
            a.box('armorBody', (-0.1, 12, -3.7), (0.2, 11, 0.2), 'web')
            a.box('armorBody', (-3, 12, -3.7), (0.2, 11, 0.2), 'web', rot=(0, 0, 22.5), pivot=(-3, 17, -3.7))
            a.box('armorBody', (2.8, 12, -3.7), (0.2, 11, 0.2), 'web', rot=(0, 0, -22.5), pivot=(2.8, 17, -3.7))
        elif m == 'chitin':
            for k in range(4):
                a.box('armorBody', (-3.5 + k * 0.2, 13 + k * 2.6, 2.8), (7 - k * 0.4, 2.2, 1.2), 'chitin_dark' if k % 2 else 'chitin')   # 背の節
            a.box('armorBody', (-0.75, 23, 3.4), (1.5, 2, 3), 'chitin')                       # 尾の付け根
            a.box('armorBody', (-0.6, 24.5, 5.8), (1.2, 2.5, 1.2), 'chitin_dark')
            a.box('armorBody', (-0.4, 26.5, 5.2), (0.8, 1.5, 0.8), 'gem_red', glow=True)      # 毒針
        elif m == 'water':
            a.pair(R, (-9.5, 22, -2.5), (4, 3, 5), 'shell', pattern=lamellar)
            a.box('armorBody', (-1, 17, -3.8), (2, 2, 0.6), 'coral')
            a.box('armorBody', (-2, 18.5, -3.8), (1, 2, 0.6), 'coral')
        elif m == 'spirit':
            a.box('armorBody', (-0.5, 14, -3.8), (1, 8, 0.4), gem, glow=True)
            a.box('armorBody', (-2.5, 18, -3.8), (5, 1, 0.4), gem, glow=True)
            a.pair(R, (-9.5, 24, -0.5), (1, 1, 1), gem, glow=True)
        elif m == 'puppet':
            a.pair(R, (-8.8, 23.5, -1), (2, 2, 2), 'wood_pale')                             # 肩の関節の玉
            a.pair(R, (-7.9, 25.5, -0.1), (0.2, 6, 0.2), 'string_dark')
            a.box('armorBody', (-0.1, 24, -0.1), (0.2, 6, 0.2), 'string_dark')
        elif m == 'gold':
            for k in range(5):
                a.box('armorBody', (-4 + k * 1.8, 13.5, -3.6), (1.4, 1.4, 0.3), 'gold')
            a.pair(R, (-9.4, 21.5, -2), (0.4, 1.4, 1.4), 'gold')
        elif m == 'fur':
            a.box('armorBody', (-5.4, 21, -3.6), (10.8, 3.5, 7.2), 'fur_grey' if L.region != 'glacie' else 'fur_white')
            for x in (-2.5, -0.5, 1.5):
                a.box('armorBody', (x, 19.2, -3.9), (0.8, 1.8, 0.6), 'porcelain')           # 牙の首飾り
        elif m == 'holy':
            a.box('armorBody', (-0.5, 15, -3.8), (1, 6, 0.4), L.trim)
            a.box('armorBody', (-2, 18.5, -3.8), (4, 1, 0.4), L.trim)
            a.box('armorBody', (-0.5, 18.5, -4), (1, 1, 0.3), gem, glow=True)
        elif m == 'flower':
            for (x, y) in ((-3, 21), (-2, 22), (2.4, 21.5)):
                a.box('armorBody', (x, y, -3.6), (1.2, 1.2, 0.4), 'petal')
            a.pair(R, (-8.6, 24.5, -0.5), (1.4, 1, 1.4), 'petal')
        elif m == 'feather':
            for k in range(5):
                a.pair(R, (-9.6 + k * 0.25, 18 + k * 1.3, -3.1), (1.2, 3, 6.2), 'feather' if k % 2 else L.cloth)   # 羽の肩掛け
            a.box('armorBody', (-5, 22.5, -3.3), (10, 2, 6.6), 'feather')
        elif m == 'caravan':
            a.box('armorBody', (-4.9, 13, -3.2), (9.8, 2.5, 6.4), L.cloth)                    # 腰の飾り帯
            for x in (-4, -2, 0, 2, 4):
                a.box('armorBody', (x - 0.3, 9.5, -3.3), (0.6, 3.5, 0.6), 'cloth_white' if x % 4 == 0 else L.cloth)   # 房
                a.box('armorBody', (x - 0.5, 9, -3.4), (1, 0.6, 0.8), 'gold')
            for k in range(5):
                a.box('armorBody', (-4 + k * 1.9, 21 - abs(k - 2) * 0.8, -3.4), (1.1, 1.1, 0.3), 'gold')   # 金貨の首飾り
        elif m == 'coffin':
            a.box('armorBody', (-3.5, 12.5, -3.8), (7, 11, 1), 'plank')                        # 棺の蓋のような胸板
            for y in (14, 18.5, 22):
                a.box('armorBody', (-3.8, y, -4.0), (7.6, 0.7, 0.4), 'iron_black')
            a.box('armorBody', (-0.5, 15, -4.1), (1, 6, 0.3), 'gem_red', glow=True)
            a.pair(R, (-9.4, 21.5, -2.8), (5.8, 3, 5.6), 'plank')
            a.pair(R, (-9.6, 22.3, -3), (6.2, 0.6, 6), 'iron_black')
        elif m == 'tomb':
            for k in range(5):
                a.box('armorBody', (-4.9, 12 + k * 2.4, -3.2), (9.8, 0.9, 6.4), 'bandage', rot=(0, 0, 8 if k % 2 else -8), pivot=(0, 12.5 + k * 2.4, 0))
            for k in range(3):
                a.pair(R, (-8.7, 13 + k * 3, -2.7), (5.4, 0.9, 5.4), 'bandage')
            a.box('armorBody', (-1, 20, -3.6), (2, 2, 0.4), 'gem_gold', glow=True)
        elif m == 'ruin':
            a.box('armorBody', (-3.5, 15.5, -3.7), (2.5, 2, 0.4), 'rust')
            a.box('armorBody', (1, 19, -3.7), (2.4, 1.5, 0.4), 'rust')
            a.box('armorBody', (-4.4, 3, 2.9), (3, 20, 0.6), L.cloth)                          # 裂けた外套
            a.box('armorBody', (-0.8, 6, 2.9), (2.5, 17, 0.6), L.cloth)
            a.box('armorBody', (2.4, 9, 2.9), (2, 14, 0.6), L.cloth)
        elif m == 'boat':
            a.box('armorBody', (-4.8, 16, -3.6), (9.6, 0.8, 0.8), 'rope', rot=(0, 0, 35), pivot=(0, 18, -3.6))   # 胸を斜めに渡る縄
            a.box('armorBody', (-1.25, 14.5, -3.9), (2.5, 3, 0.5), 'iron_black')                    # 錨の飾り
            a.box('armorBody', (-0.3, 17.5, -3.9), (0.6, 2, 0.5), 'iron_black')
            a.pair(R, (-9.2, 21, -2.9), (5.6, 3.5, 5.8), 'plank')
        elif m == 'soldier':
            a.box('armorBody', (-3, 6, -3.9), (6, 17, 0.5), L.cloth)                              # 紋章の陣羽織
            a.box('armorBody', (-1.5, 16, -4.2), (3, 3, 0.4), L.trim)
            a.box('armorBody', (-0.5, 16.5, -4.4), (1, 2, 0.3), L.gem, glow=True)
            a.box('armorBody', (-3, 6, 3.4), (6, 17, 0.5), L.cloth)
        elif m == 'sand':
            a.box('armorBody', (-5.2, 21.5, -3.4), (10.4, 2.5, 6.8), L.cloth)                 # 首の布
            a.box('armorBody', (-4.4, 5, 3), (8.8, 18, 0.8), L.cloth)                         # 背の外套
        elif m == 'rogue':
            a.box('armorBody', (-4.6, 4, 2.9), (9.2, 19, 0.8), 'cloth_black')
            a.box('armorBody', (-3.6, 14, -3.6), (1.2, 2.5, 0.6), 'leather_black')            # 胸の小刀の鞘
        elif m == 'miner':
            a.pair(R, (-9.4, 16, -1), (0.6, 2, 2), 'iron_black')
            a.box('armorBody', (2, 12.5, -3.6), (2, 2.5, 1), 'gem_fire', glow=True)           # 腰の灯
    elif slot == 'helm':
        h = 'armorHead'
        if m in ('crystal', 'salt'):
            a.box(h, (-1, 33, -1), (2, 4, 2), gem, rot=(0, 45, 0), pivot=(0, 33, 0), glow=True)
            a.box(h, (-3.2, 32.5, 0), (1.4, 2.5, 1.4), gem, rot=(0, 0, 22.5), pivot=(-2.5, 32.5, 0), glow=True)
            a.box(h, (1.8, 32.5, -1), (1.4, 2.5, 1.4), gem, rot=(0, 0, -22.5), pivot=(2.5, 32.5, 0), glow=True)
        elif m == 'ice':
            for x, hh in ((-3, 3), (-0.75, 4.5), (1.5, 3)):
                a.box(h, (x, 33, -1), (1.5, hh, 1.5), 'ice')
        elif m == 'fire':
            a.box(h, (-1, 33, -1.5), (2, 2.5, 3), 'gem_fire', glow=True)
        elif m == 'root':
            for s in (-1, 1):
                a.box(h, (s * 3.5 - 0.5, 33, -1), (1, 3, 1), 'bark', rot=(0, 0, -22.5 * s), pivot=(s * 3.5, 33, 0))
                a.box(h, (s * 4.8 - 0.6, 35.5, -1.1), (1.2, 1, 1.2), 'leaf')
        elif m == 'fungus':
            a.box(h, (-2.5, 33, -2.5), (5, 1.2, 5), 'cap_red')
            a.box(h, (-1.5, 34.2, -1.5), (3, 0.8, 3), 'cap_red')
        elif m == 'glow':
            a.box(h, (-0.5, 34, -0.5), (1, 1, 1), gem, glow=True)
            a.box(h, (-0.1, 33, -0.1), (0.2, 1, 0.2), 'string')
        elif m == 'web':
            a.box(h, (-5.2, 26, -5.2), (10.4, 0.2, 0.2), 'web')
            a.box(h, (-5.2, 29, -5.2), (0.2, 3, 0.2), 'web')
        elif m == 'water':
            a.box(h, (-1.5, 33, -1), (3, 2, 2), 'shell', pattern=lamellar)
        elif m == 'spirit':
            a.box(h, (-0.6, 33.5, -0.6), (1.2, 1.2, 1.2), gem, rot=(0, 45, 0), pivot=(0, 34, 0), glow=True)
        elif m == 'gold':
            a.box(h, (-1, 32.5, -5.3), (2, 2, 0.4), 'gold')
        elif m == 'holy':
            for s in (-1, 1):
                for k in range(3):
                    a.box(h, ((4.6 if s > 0 else -6) + s * k * 0.3, 28 + k * 1.3, -0.5 + k * 0.6), (1.4, 1.2, 2.5 - k * 0.5), 'cloth_white')   # 翼
        elif m == 'flower':
            for x in (-2.5, 0, 2.5):
                a.box(h, (x - 0.6, 33, -3), (1.2, 1.2, 1.2), 'petal')
        elif m == 'miner':
            a.box(h, (-1, 30, -5.6), (2, 2, 1), 'gem_fire', glow=True)                         # 額の灯
        elif m == 'feather':
            for k in range(4):
                a.box(h, (-0.6, 33 + k * 0.3, -2 + k * 1.6), (1.2, 3.5 - k * 0.4, 1.4), 'feather' if k % 2 == 0 else L.cloth)   # 羽の前立て
        elif m == 'soldier':
            a.box(h, (-0.75, 33, -2), (1.5, 2.5, 5), L.cloth)                                 # 房の前立て
        elif m == 'caravan':
            a.box(h, (-1, 32.5, -5.4), (2, 2, 0.4), 'gold')
    elif slot == 'greaves':
        R = 'armorRightLeg'
        if m in ('crystal', 'salt'):
            a.pair(R, (-4.9, 6, -1), (1, 2.5, 1.5), gem, glow=True)
        elif m == 'root':
            a.pair(R, (-4.6, 2.5, -2.9), (0.8, 8, 0.6), 'bark', rot=(0, 0, 22.5), pivot=(-4.2, 6, -2.9))
        elif m == 'bone':
            a.pair(R, (-4, 3.4, -3.6), (3.5, 2.2, 0.8), 'porcelain')
        elif m == 'chitin':
            a.pair(R, (-4.4, 3, -3.4), (4.6, 4, 1), 'chitin', pattern=G.lames)
        elif m == 'fire':
            a.pair(R, (-4.6, 4, -3.0), (0.4, 4, 0.3), 'gem_fire', glow=True)
        elif m in ('spirit', 'glow'):
            a.pair(R, (-2.5, 6, -3.0), (0.8, 0.8, 0.3), gem, glow=True)
    elif slot == 'boots':
        R = 'armorRightBoot'
        if m == 'ice':
            a.pair(R, (-4.4, 5.2, -1), (1, 2, 1), 'ice')
        elif m == 'fur':
            a.pair(R, (-4.7, 4.5, -2.9), (5.4, 1.5, 5.8), 'fur_grey')
        elif m == 'fire':
            a.pair(R, (-3.5, 1, -3.9), (2, 0.4, 0.3), 'gem_fire', glow=True)
        elif m == 'chitin':
            a.pair(R, (-4.2, 0, -4.9), (4.4, 1.5, 1.2), 'chitin_dark')


def make_armor(L):
    a = Armor(L.id)
    helm(a, L)
    chest(a, L)
    legs(a, L)
    boots(a, L)
    return a


# ------------------------------------------------------------------ 書き出し
def pack(cubes, W=256):
    """面を絵に詰める。(i, 面) → (x, y, 幅, 高さ)。"""
    rects = []
    for i, c in enumerate(cubes):
        k = getattr(c, 'dens', 1)
        for f in G.FACES:
            fw, fh = G.face_dims(c, f)
            rects.append((i, f, max(1, int(math.ceil(fw * k - 1e-6))), max(1, int(math.ceil(fh * k - 1e-6)))))
    x = y = row = 0
    place = {}
    for i, f, fw, fh in sorted(rects, key=lambda r: (-r[3], -r[2])):
        if x + fw > W:
            x, y, row = 0, y + row, 0
        place[(i, f)] = (x, y, fw, fh)
        x += fw
        row = max(row, fh)
    H = 16
    while H < y + row:
        H *= 2
    return place, W, H


def paint(cubes, place, W, H):
    img = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    glow = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    for (i, f), (px, py, fw, fh) in place.items():
        G.paint_face(img, glow, px, py, fw, fh, cubes[i], f, i * 7 + G.FACES.index(f))
    return img, glow


def rot_matrix(rot):
    rx, ry, rz = (math.radians(a) for a in rot)
    Rx = np.array([[1, 0, 0], [0, math.cos(rx), -math.sin(rx)], [0, math.sin(rx), math.cos(rx)]])
    Ry = np.array([[math.cos(ry), 0, math.sin(ry)], [0, 1, 0], [-math.sin(ry), 0, math.cos(ry)]])
    Rz = np.array([[math.cos(rz), -math.sin(rz), 0], [math.sin(rz), math.cos(rz), 0], [0, 0, 1]])
    return Rz @ Ry @ Rx


# 面の 4 隅(単位立方体): 左上・右上・右下・左下(その面を外から見て)
CORNERS = {
    'north': [(1, 1, 0), (0, 1, 0), (0, 0, 0), (1, 0, 0)],
    'south': [(0, 1, 1), (1, 1, 1), (1, 0, 1), (0, 0, 1)],
    'west': [(0, 1, 0), (0, 1, 1), (0, 0, 1), (0, 0, 0)],
    'east': [(1, 1, 1), (1, 1, 0), (1, 0, 0), (1, 0, 1)],
    'up': [(0, 1, 0), (1, 1, 0), (1, 1, 1), (0, 1, 1)],
    'down': [(0, 0, 1), (1, 0, 1), (1, 0, 0), (0, 0, 0)],
}


def cube_quads(c):
    """箱の面ごとの 4 隅(模型の座標、1/16 単位)。"""
    ox, oy, oz = c.origin
    w, h, d = c.size
    # GeckoLib(と tools/geoshot.py)は geo の座標で X・Z の回転を逆向きに回す。持ち物の欄の OBJ も同じ形にする(2026-12-08)
    R = rot_matrix((-c.rot[0], c.rot[1], -c.rot[2])) if c.rot else None
    pv = np.array(c.pivot or c.origin, float)
    out = {}
    for f, cs in CORNERS.items():
        pts = []
        for a, b, cc in cs:
            p = np.array([ox + a * w, oy + b * h, oz + cc * d], float)
            if R is not None:
                p = pv + R @ (p - pv)
            pts.append(p)
        out[f] = pts
    return out


def write_obj(path, cubes, indices, place, W, H, transform, mtl):
    """OBJ(NeoForge)。transform: 1/16 単位の点 → 模型の座標(ブロック単位)。面は外から見て反時計回り。"""
    os.makedirs(os.path.dirname(path), exist_ok=True)
    vs, vts, fs = [], [], []
    for i in indices:
        c = cubes[i]
        allp = []
        q = cube_quads(c)
        for f in G.FACES:
            allp.extend(q[f])
        center = np.mean([transform(p) for p in allp], axis=0)
        for f in G.FACES:
            fw, fh = G.face_dims(c, f)
            if fw < 1e-6 or fh < 1e-6:
                continue
            px, py, tw, th = place[(i, f)]
            P = [transform(p) for p in q[f]]
            uv = [(px, py), (px + tw, py), (px + tw, py + th), (px, py + th)]
            order = [0, 3, 2, 1]
            n = np.cross(P[3] - P[0], P[2] - P[0])
            if np.dot(n, np.mean(P, axis=0) - center) < 0:
                order = [0, 1, 2, 3]
            base_v, base_t = len(vs), len(vts)
            for k in order:
                vs.append(P[k])
                vts.append(((uv[k][0]) / W, (uv[k][1]) / H))
            fs.append([(base_v + k + 1, base_t + k + 1) for k in range(4)])
    text = '# tools/gen_gear3d.py が書く。手で直さない\nmtllib %s\no gear\nusemtl gear\n' % mtl
    text += ''.join('v %.4f %.4f %.4f\n' % tuple(p) for p in vs)
    text += ''.join('vt %.5f %.5f\n' % (u, v) for u, v in vts)
    text += ''.join('f ' + ' '.join('%d/%d' % fv for fv in f) + '\n' for f in fs)
    with open(path, 'w') as out:
        out.write(__import__('slim_obj').dedupe(text))   # 重なった点と UV を 1 つに(2026-11-27)


# 武器の置き方: 柄頭を左下、切っ先を右上へ(Epic Fight の絵と同じ対角線。手持ちの値も Epic Fight の値を使う)
WEAPON_SPAN = {'sword': ((0.6, 0.6), (15.4, 15.4)), 'spear': ((0.3, 0.3), (15.7, 15.7)), 'dagger': ((2.0, 2.5), (14.0, 14.5))}


def weapon_transform(cubes, kind):
    ys = [p[1] for c in cubes for q in cube_quads(c).values() for p in q]
    y0, y1 = min(ys), max(ys)
    (sx, sy), (ex, ey) = WEAPON_SPAN[kind]
    length = math.hypot(ex - sx, ey - sy)
    s = length / (y1 - y0)
    ax = np.array([ex - sx, ey - sy, 0.0]) / length          # 刃の向き
    wx = np.array([ax[1], -ax[0], 0.0])                     # 幅の向き(平面の中で直交)

    def t(p):
        q = np.array([sx, sy, 8.0]) + ax * (p[1] - y0) * s + wx * p[0] * s + np.array([0, 0, 1.0]) * p[2] * s
        return q / 16.0
    return t


def staff_transform(cubes):
    """杖(レイドの固有武器): Iron's Spells の杖と同じ置き方(柄は縦、y -15〜30、真ん中 x = z = 8)。"""
    ys = [p[1] for c in cubes for q in cube_quads(c).values() for p in q]
    y0, y1 = min(ys), max(ys)
    s = 45.0 / (y1 - y0)

    def t(p):
        return np.array([8.0 + p[0] * s, -15.0 + (p[1] - y0) * s, 8.0 + p[2] * s]) / 16.0
    return t


def armor_transform(cubes):
    pts = np.array([p for c in cubes for q in cube_quads(c).values() for p in q])
    lo, hi = pts.min(0), pts.max(0)
    span = max(hi - lo)
    s = 14.0 / span
    mid = (lo + hi) / 2

    def t(p):
        return (np.array([8.0, 8.0, 8.0]) + (np.asarray(p) - mid) * s) / 16.0
    return t


# 手持ち・持ち物の欄の見え方(Epic Fight の剣・槍・短剣の値。厚みの縮みは無くした)
DISPLAY = {
    'sword': {'thirdperson_righthand': {'rotation': [0, -90, 45], 'translation': [0, 8.0, 2.0], 'scale': [1.5, 1.5, 1.5]},
              'thirdperson_lefthand': {'rotation': [0, 90, -45], 'translation': [0, 8.0, 2.0], 'scale': [1.5, 1.5, 1.5]},
              'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [1.5, 1.5, 1.5]},
              'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [1.13, 3.2, 1.13], 'scale': [1.5, 1.5, 1.5]},
              'ground': {'translation': [0, 1.0, 0], 'scale': [0.65, 0.65, 0.65]},
              'gui': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [1, 1, 1]},
              'fixed': {'rotation': [0, 0, 90], 'scale': [1.2, 1.2, 1.2]}},
    'spear': {'thirdperson_righthand': {'rotation': [0, -90, 35], 'translation': [0, 2, 1.5], 'scale': [2.5, 2.5, 2.5]},
              'thirdperson_lefthand': {'rotation': [0, 90, -35], 'translation': [0, 2, 0.3], 'scale': [1.5, 1.5, 1.5]},
              'firstperson_righthand': {'rotation': [50, 90, 0], 'translation': [2, 2.5, 0], 'scale': [1, 1, 1]},
              'firstperson_lefthand': {'rotation': [45, -90, 0], 'translation': [2, 2.5, 0], 'scale': [1, 1, 1]},
              'ground': {'translation': [0, 1.0, 0], 'scale': [0.65, 0.65, 0.65]},
              'gui': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [1, 1, 1]},
              'fixed': {'rotation': [0, 0, 90], 'scale': [1.1, 1.1, 1.1]}},
    'dagger': {'thirdperson_righthand': {'rotation': [0, -90, 45], 'translation': [0, 2, 0.3], 'scale': [1, 1, 1]},
               'thirdperson_lefthand': {'rotation': [0, 90, -45], 'translation': [0, 2, 0.3], 'scale': [1, 1, 1]},
               'firstperson_righthand': {'rotation': [50, 90, 0], 'translation': [2, 2.5, 0], 'scale': [1, 1, 1]},
               'firstperson_lefthand': {'rotation': [45, -90, 0], 'translation': [2, 2.5, 0], 'scale': [1, 1, 1]},
               'ground': {'translation': [0, 1.0, 0], 'scale': [0.65, 0.65, 0.65]},
               'gui': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [1, 1, 1]},
               'fixed': {'rotation': [0, 0, 90], 'scale': [1, 1, 1]}},
    # 杖(レイドの固有武器): Iron's Spells・Modular Staves の杖と同じ値
    'staff': {'thirdperson_righthand': {'translation': [0, 3, 1.25]}, 'thirdperson_lefthand': {'translation': [0, 3, 1.25]},
              'firstperson_righthand': {'translation': [1.5, 0, -2.75]}, 'firstperson_lefthand': {'translation': [1.5, 0, -2.75]},
              'ground': {'translation': [0, 9.5, 0], 'scale': [0.5, 0.5, 0.5]},
              'gui': {'rotation': [-13, 128, 65], 'translation': [0, -1, 0], 'scale': [0.58, 0.58, 0.58]},
              'fixed': {'translation': [0, 1.75, -0.75], 'scale': [0.5, 0.5, 0.5]}},
    'armor': {'gui': {'rotation': [20, 155, 0], 'translation': [0, 0, 0], 'scale': [0.8, 0.8, 0.8]},   # 2026-11-24: 0.95 → 0.8(依頼者「アイテム欄の防具のサイズ少し下げて」)
              'ground': {'translation': [0, 2, 0], 'scale': [0.4, 0.4, 0.4]},
              'fixed': {'rotation': [0, 180, 0], 'scale': [0.8, 0.8, 0.8]},
              'thirdperson_righthand': {'rotation': [75, 225, 0], 'translation': [0, 2.5, 0], 'scale': [0.4, 0.4, 0.4]},
              'thirdperson_lefthand': {'rotation': [75, 225, 0], 'translation': [0, 2.5, 0], 'scale': [0.4, 0.4, 0.4]},
              'firstperson_righthand': {'rotation': [0, 225, 0], 'scale': [0.4, 0.4, 0.4]},
              'firstperson_lefthand': {'rotation': [0, 225, 0], 'scale': [0.4, 0.4, 0.4]},
              'head': {'rotation': [0, 180, 0], 'scale': [0.8, 0.8, 0.8]}},
}


# 装備の OBJ の読み込み手(描く時に初めて焼く。src/main/java/com/mmmo/client/model/LazyObj。書き方は neoforge:obj と同じ)
LOADER = 'mmmo:lazy_obj'


def obj_model(look, kind, display):
    return {'loader': LOADER, 'model': 'mmmo:models/item/gear/%s/%s.obj' % (look, kind), 'flip_v': False,
            'automatic_culling': False, 'shade_quads': True, 'gui_light': 'front',
            'textures': {'gear': 'mmmo:item/gear/' + look, 'particle': 'mmmo:item/gear/' + look}, 'display': display}


def write_geo(path, armor, place, W, H):
    bones = []
    for name, (pivot, parent) in armor.bones.items():
        b = {'name': name, 'pivot': list(pivot)}
        if parent:
            b['parent'] = parent
        cubes = []
        for i, c in enumerate(armor.cubes):
            if c.bone != name:
                continue
            uv = {}
            for f in G.FACES:
                px, py, fw, fh = place[(i, f)]
                uv[f] = {'uv': [px, py + fh], 'uv_size': [fw, -fh]} if f == 'down' else {'uv': [px, py], 'uv_size': [fw, fh]}
            cube = {'origin': [round(v, 3) for v in c.origin], 'size': [round(v, 3) for v in c.size], 'uv': uv}
            if c.rot:
                cube['rotation'] = list(c.rot)
                cube['pivot'] = list(c.pivot or c.origin)
            cubes.append(cube)
        if cubes:
            b['cubes'] = cubes
        bones.append(b)
    geo = {'format_version': '1.12.0', 'minecraft:geometry': [{
        'description': {'identifier': 'geometry.mmmo_gear_' + armor.name, 'texture_width': W, 'texture_height': H}, 'bones': bones}]}
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(geo, f, separators=(',', ':'))


# ------------------------------------------------------------------ 弓(tools/gen_bow.py の模型。形の系統ごとに寸法を変えて段を書く)
BOW_FAMILIES = {
    'composite': dict(LIMB=0.78, EAR=0.32, EAR_BEND=62.0),
    'long': dict(LIMB=1.0, EAR=0.07, EAR_BEND=10.0),
    'recurve': dict(LIMB=0.86, EAR=0.24, EAR_BEND=38.0),
}


def bow_colors(L):
    """gen_bow.COLORS と同じ並びの 16 色(見た目の素材から)。"""
    c = lambda m, k=6: G.palette(G.MATS[m][0])[k]  # noqa: E731
    wood = L.wood
    back = L.cloth if L.region in ('calm', 'nocte') else wood
    return [c(back, 5), c(wood, 6), c(wood, 3), c(L.leather2, 4), c(L.leather, 5), c(L.trim, 6),
            c('bone' if L.motif != 'ice' else 'ice', 6), (236, 228, 208), (60, 58, 58), (178, 136, 88), c(L.metal, 6),
            c(L.cloth, 5), (232, 232, 222), (40, 36, 36), c(L.gem, 6), c(L.metal2, 4)]


def write_bow_families():
    import gen_bow
    keep = {k: getattr(gen_bow, k) for k in ('LIMB', 'EAR', 'EAR_BEND')}
    for fam, params in BOW_FAMILIES.items():
        for k, v in params.items():
            setattr(gen_bow, k, v)
        folder = os.path.join(ASSETS, 'models/item/bow', fam)
        os.makedirs(folder, exist_ok=True)
        with open(os.path.join(folder, 'bow.mtl'), 'w') as f:
            f.write('# tools/gen_gear3d.py が書く\nnewmtl bow\nKd 1.0 1.0 1.0\nmap_Kd #bow\n')
        for name, (nock, arrow) in gen_bow.STAGES.items():
            m, k, length = gen_bow.build(nock, arrow)
            m.write(os.path.join(folder, name + '.obj'))
    for k, v in keep.items():
        setattr(gen_bow, k, v)


def bow_models(look, fam, display):
    import gen_bow
    out = {}
    # 持ち物の欄・地面・額縁: 立体のまま縮める(弓の模型は 1 ブロックの箱からはみ出す)
    display = dict(display)
    display.update({'gui': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [0.5, 0.5, 0.5]},
                    'ground': {'translation': [0, 2, 0], 'scale': [0.3, 0.3, 0.3]},
                    'fixed': {'rotation': [0, 0, 0], 'scale': [0.6, 0.6, 0.6]}})
    for stage in gen_bow.STAGES:
        out[stage] = {'loader': LOADER, 'model': 'mmmo:models/item/bow/%s/%s.obj' % (fam, stage), 'flip_v': False,
                      'automatic_culling': False, 'shade_quads': True, 'gui_light': 'front',
                      'textures': {'bow': 'mmmo:item/gear/%s_bow' % look, 'particle': 'mmmo:item/gear/%s_bow' % look}, 'display': display}
    return out


# ------------------------------------------------------------------ 杖(依頼者の指示 2026-11-17: Iron's Spells の杖と Modular Staves の杖を割り振る)
# Modular Staves は依頼者の MOD(reference/modularstaves-src.zip)。杖の形(バニラの箱のモデル)と絵を mmmo の中へ写して使う(import_modular_staves)
MS_SCHOOLS = ['blood', 'eldritch', 'ender', 'evocation', 'fire', 'holy', 'ice', 'lightning', 'nature']
MS_CUSTOM = ['crescent', 'crystal', 'dragon', 'skull', 'treant']
MS_MATS = ['amethyst', 'bone', 'gilded', 'iron', 'oak']


def ms(name):
    return 'mmmo:item/mstaff/modular_staff_' + name


def isb(name):
    return 'irons_spellbooks:item/' + name


def staff_candidates(L):
    m = L.motif
    sch = lambda k: [ms('%s_%d' % (k, i)) for i in (1, 2, 3, 4)]  # noqa: E731
    cus = lambda shape, mats=MS_MATS: [ms('custom_%s_%s' % (shape, x)) for x in mats]  # noqa: E731
    table = {
        'fire': sch('fire') + cus('dragon', ['iron', 'gilded']) + [isb('pyrium_staff')],
        'ice': sch('ice') + cus('crystal', ['iron']) + [isb('ice_staff')],
        'bone': sch('blood') + cus('skull') + [isb('blood_staff')], 'tomb': cus('skull') + sch('blood'), 'coffin': sch('blood') + cus('skull'),
        'holy': sch('holy') + cus('crescent', ['gilded']), 'spirit': sch('eldritch') + sch('ender') + [isb('staff_of_the_nines')],
        'crystal': cus('crystal') + sch('eldritch') + [isb('staff_of_the_nines')], 'salt': cus('crystal', ['iron', 'bone', 'gilded']) + sch('holy'),
        'root': sch('nature') + cus('treant') + [isb('graybeard_staff')], 'fungus': cus('treant') + sch('nature'), 'flower': sch('nature') + cus('treant', ['oak', 'gilded']),
        'glow': sch('evocation') + sch('ender') + [isb('hither_thither_wand')], 'web': sch('ender') + sch('evocation'), 'puppet': sch('evocation') + [isb('hither_thither_wand')],
        'water': sch('ice') + sch('evocation') + [isb('hither_thither_wand')], 'sand': sch('lightning') + cus('crescent') + [isb('lightning_rod')],
        'feather': sch('lightning') + [isb('lightning_rod')], 'soldier': cus('crescent', ['iron', 'gilded']) + sch('lightning') + [isb('artificer_cane')],
        'miner': cus('dragon', ['iron']) + cus('crescent', ['iron']) + [isb('artificer_cane')] + sch('fire'),
        'gold': cus('crescent', ['gilded']) + cus('dragon', ['gilded']) + cus('crystal', ['gilded']) + [isb('artificer_cane')],
        'rogue': cus('skull', ['iron']) + sch('ender') + [isb('artificer_cane')], 'caravan': cus('crescent') + sch('lightning'),
        'ruin': cus('dragon', ['bone']) + sch('blood') + [isb('artificer_cane')], 'boat': sch('ice') + sch('evocation'),
        'chitin': sch('blood') + cus('dragon', ['bone']), 'fur': cus('dragon', ['bone', 'oak']) + sch('nature'),
    }
    region = {'riefe': sch('holy'), 'elda': sch('nature'), 'calm': sch('lightning'), 'glacie': sch('ice'), 'nocte': sch('blood') + sch('eldritch')}
    return table.get(m, []) + region[L.region]


def assign_staffs(looks):
    everything = [ms('%s_%d' % (k, i)) for k in MS_SCHOOLS for i in (1, 2, 3, 4)] + \
                 [ms('custom_%s_%s' % (a, b)) for a in MS_CUSTOM for b in MS_MATS] + \
                 [isb(n) for n in ('graybeard_staff', 'artificer_cane', 'ice_staff', 'blood_staff', 'staff_of_the_nines', 'hither_thither_wand', 'lightning_rod', 'pyrium_staff')]
    used = set()
    for L in looks:
        if L.kind != 'drop':
            if L.kind == 'base':
                L.staff = isb('graybeard_staff')
            used.add(L.staff)
            import gen_bb_weapons
            if L.id in gen_bb_weapons.LOOKS:   # Blockbench の杖(graybeard は今まで通り他へ回さない)
                L.staff = gen_bb_weapons.STAFF_MODEL % L.id
            continue
        rng = random.Random(L.id + '/staff')
        cands = staff_candidates(L)
        rng.shuffle(cands)
        free = [c for c in cands if c not in used]
        if not free:
            free = [c for c in everything if c not in used] or cands
        L.staff = free[0]
        used.add(L.staff)


def import_modular_staves(src):
    """Modular Staves の杖のモデルと絵を assets/mmmo へ写す(絵の名前の空間を mmmo へ)。src = modularstaves の assets/modularstaves。"""
    import shutil
    mdir, tdir = os.path.join(ASSETS, 'models/item/mstaff'), os.path.join(ASSETS, 'textures/item/mstaff')
    os.makedirs(mdir, exist_ok=True)
    os.makedirs(tdir, exist_ok=True)
    texs = set()
    for f in sorted(glob.glob(os.path.join(src, 'models/item/modular_staff_*.json'))):
        m = json.load(open(f, encoding='utf-8'))
        for k, v in list(m.get('textures', {}).items()):
            name = v.split(':')[1].split('/')[-1]
            m['textures'][k] = 'mmmo:item/mstaff/' + name
            texs.add(name)
        dump(os.path.join(mdir, os.path.basename(f)), m)
    for t in texs:
        for ext in ('.png', '.png.mcmeta'):
            p = os.path.join(src, 'textures/item', t + ext)
            if os.path.exists(p):
                shutil.copy(p, os.path.join(tdir, t + ext))
    print('modular staves', len(texs), 'textures')


# ------------------------------------------------------------------ 見た目の一覧
def looks():
    out = [Look('base', 'riefe', 'plain', 'base', fams=dict(sword='long', spear='winged', dagger='double', bow='composite',
                                                              helm='great', chest='plate', legs='plate', boots='sabaton'))]
    craft = {'riefe': dict(sword='long', spear='winged', dagger='double', bow='long', helm='kettle', chest='brigandine', legs='mail', boots='leather'),
             'elda': dict(sword='leaf', spear='leaf', dagger='leafd', bow='long', helm='circlet', chest='scale', legs='leather', boots='leather'),
             'calm': dict(sword='scimitar', spear='partisan', dagger='kris', bow='composite', helm='turban', chest='lamellar', legs='cloth', boots='wrap'),
             'glacie': dict(sword='cleaver', spear='harpoon', dagger='broadd', bow='long', helm='horned', chest='fur_coat', legs='fur', boots='fur'),
             'nocte': dict(sword='flamberge', spear='trident', dagger='stiletto', bow='recurve', helm='barbute', chest='robe', legs='cloth', boots='greave')}
    craft_staff = {'riefe': 'mmmo:item/mstaff/modular_staff_custom_crescent_iron', 'elda': 'mmmo:item/mstaff/modular_staff_custom_treant_oak',
                   'calm': 'mmmo:item/mstaff/modular_staff_lightning_2', 'glacie': 'mmmo:item/mstaff/modular_staff_ice_2',
                   'nocte': 'mmmo:item/mstaff/modular_staff_custom_skull_bone'}
    for r, f in craft.items():
        L = Look('craft_' + r, r, 'plain', 'craft', fams=f)
        L.staff = craft_staff[r]
        out.append(L)
    for path in sorted(glob.glob(os.path.join(DROPS, '*.json'))):
        place = os.path.basename(path)[:-5]
        d = json.load(open(path))
        out.append(Look(place, region_of(d['x'], d['z']), motif_of(place)))
    # レイドの固有武器(tools/gen_raid_gear.py。並びの最後 = 他の見た目の番号は変わらない)
    import gen_raid_gear
    out += gen_raid_gear.looks(sys.modules[__name__])
    # 装備の見本(tools/gen_sample_gear.py。2026-11-26。並びの最後 = 他の見た目の番号は変わらない)
    import gen_sample_gear
    out += gen_sample_gear.looks(sys.modules[__name__])
    used = set()
    for L in out:
        L.choose_weapons(used)
    assign_staffs(out)
    return out


KINDS = ('sword', 'spear', 'dagger')
SHOULDER_Y = 17     # 肩の飾りとみなす高さ(腕は 12〜24。client/GearArmorRenderer の外套の下の鎧)
ARMOR_ITEMS = ('helm', 'armor', 'greaves', 'boots')


def build_look(L, write=True):
    if L.kind == 'raid':        # レイドの固有武器: 専用の形(杖も立体で作る)
        import gen_raid_gear
        weapons = gen_raid_gear.weapons(sys.modules[__name__], L)
    elif L.kind == 'sample':    # 装備の見本: 武器(杖も)と防具を専用の形で
        import gen_sample_gear
        weapons = gen_sample_gear.weapons(sys.modules[__name__], L)
    else:
        weapons = {'sword': make_sword(L), 'spear': make_spear(L), 'dagger': make_dagger(L)}
    kinds = tuple(weapons)
    slots = getattr(L, 'slots', None)     # 1 部位だけの見た目(カジノの帽子・外套。tools/gen_sample_gear.py)。ほかの品のモデルは基本のまま
    if L.kind == 'sample':
        import gen_sample_gear
        armor = gen_sample_gear.armor(sys.modules[__name__], L)
    else:   # 防具の形は型ごとに共通(tools/gen_armor_shared.py。絵だけ見た目ごと。2026-12-08)
        import gen_armor_shared
        armor = gen_armor_shared.armor_for(sys.modules[__name__], L)
    shared = L.kind != 'sample'
    cubes, owner = [], []
    for k in kinds:
        for c in weapons[k].cubes:
            cubes.append(c)
            owner.append(k)
    # アイテム欄の絵だけの立体(tools/gen_gear_icons.py。作る見た目だけ。防具の箱より前に置く)
    import gen_gear_icons
    icons = gen_gear_icons.icons(sys.modules[__name__], L) if L.kind not in ('raid', 'sample') else {}
    for k, ig in icons.items():
        for c in ig.cubes:
            cubes.append(c)
            owner.append(k + '_icon')
    for c in ([] if shared else armor.cubes):
        cubes.append(c)
        owner.append('armor')
    place, W, H = pack(cubes)
    img, glow = paint(cubes, place, W, H)
    if not write:
        return weapons, armor, img, glow
    tex = os.path.join(ASSETS, 'textures/item/gear')
    os.makedirs(tex, exist_ok=True)
    img.save(os.path.join(tex, L.id + '.png'))
    # GeckoLib は光る絵が空だと落ちる(1 画素も無いと例外)。どの面にも使っていない隅に 1 画素置く
    used_px = set()
    for (px, py, fw, fh) in place.values():
        used_px.update((x, y) for x in range(px, px + fw) for y in range(py, py + fh))
    corner = next((x, y) for y in range(H - 1, -1, -1) for x in range(W - 1, -1, -1) if (x, y) not in used_px)
    glow.putpixel(corner, (255, 255, 255, 255))
    glow.save(os.path.join(tex, L.id + '_glowmask.png'))
    bw = Image.new('RGBA', (16, 16))
    for i, col in enumerate(bow_colors(L)):
        for y in range(16):
            bw.putpixel((i, y), tuple(col) + (255,))
    bw.save(os.path.join(tex, L.id + '_bow.png'))
    folder = os.path.join(ASSETS, 'models/item/gear', L.id)
    os.makedirs(folder, exist_ok=True)
    with open(os.path.join(folder, 'gear.mtl'), 'w') as f:
        f.write('# tools/gen_gear3d.py が書く\nnewmtl gear\nKd 1.0 1.0 1.0\nmap_Kd #gear\n')
    for k in kinds:
        idx = [i for i, o in enumerate(owner) if o == k]
        tf = staff_transform([cubes[i] for i in idx]) if k == 'staff' else weapon_transform([cubes[i] for i in idx], k)
        write_obj(os.path.join(folder, k + '.obj'), cubes, idx, place, W, H, tf, 'gear.mtl')
    for k in icons:
        idx = [i for i, o in enumerate(owner) if o == k + '_icon']
        write_obj(os.path.join(folder, k + '_icon.obj'), cubes, idx, place, W, H, weapon_transform([cubes[i] for i in idx], k), 'gear.mtl')
    if shared:
        gen_armor_shared.write_look(sys.modules[__name__], L)
    # 防具の持ち物の欄の立体(部位の骨の箱だけ)
    off = len(cubes) - len(armor.cubes)
    for item in ([] if shared else ARMOR_ITEMS):
        if slots and item not in slots:
            continue
        idx = [off + j for j, c in enumerate(armor.cubes) if c.bone in SLOT_BONES[item]]
        write_obj(os.path.join(folder, item + '.obj'), cubes, idx, place, W, H, armor_transform([cubes[i] for i in idx]), 'gear.mtl')
    # 防具の体の形(同じ絵)
    if not shared:
        write_sample_armor_geo(L, armor, place, W, H, off, slots)
    # アイテムのモデル
    mdir = os.path.join(ASSETS, 'models/item/gear')
    for k in kinds:
        dump(os.path.join(mdir, '%s_%s.json' % (L.id, k)),
             gen_gear_icons.model_json(sys.modules[__name__], L, k) if k in icons else obj_model(L.id, k, DISPLAY[k]))
    for item in ([] if shared else ARMOR_ITEMS):
        if slots and item not in slots:
            dump(os.path.join(mdir, '%s_%s.json' % (L.id, item)), {'parent': 'mmmo:item/gear/base_%s' % item})
            continue
        dump(os.path.join(mdir, '%s_%s.json' % (L.id, item)), obj_model(L.id, item, DISPLAY['armor']))
    return finish_look(L, kinds, slots, weapons, armor, img, glow)


def write_sample_armor_geo(L, armor, place, W, H, off, slots):
    sub = Armor(L.id)
    sub.cubes = armor.cubes
    sub_place = {(j, f): place[(off + j, f)] for j in range(len(armor.cubes)) for f in G.FACES}
    write_geo(os.path.join(ASSETS, 'geo/gear', L.id + '.geo.json'), sub, sub_place, W, H)
    # 外套(見た目の書。鎧の上に羽織る)を着ている時の下の鎧: 腕の骨の肩の飾り(一番下が SHOULDER_Y より上の箱)を除いた形(client/GearArmorRenderer。2026-11-26)
    if not slots:
        keep = [j for j, c in enumerate(armor.cubes) if not (c.bone in ('armorRightArm', 'armorLeftArm')
                                                             and (c.tag == 'shoulder' if c.dens > 1 else c.origin[1] >= SHOULDER_Y))]
        under = Armor(L.id)
        under.cubes = [armor.cubes[j] for j in keep]
        under_place = {(k, f): place[(off + j, f)] for k, j in enumerate(keep) for f in G.FACES}
        write_geo(os.path.join(ASSETS, 'geo/gear', L.id + '_under.geo.json'), under, under_place, W, H)


def finish_look(L, kinds, slots, weapons, armor, img, glow):
    mdir = os.path.join(ASSETS, 'models/item/gear')
    import gen_items
    if slots:
        for k in KINDS:
            if k not in kinds:
                dump(os.path.join(mdir, '%s_%s.json' % (L.id, k)), {'parent': 'mmmo:item/gear/base_%s' % k})
        for stage in ('rest', 'nock', 'pull_1', 'pull_2', 'pull_3', 'pull_4', 'snap'):
            dump(os.path.join(mdir, '%s_bow_%s.json' % (L.id, stage)), {'parent': 'mmmo:item/gear/base_bow_%s' % stage})
        return weapons, armor, img, glow
    for stage, m in bow_models(L.id, L.bow, gen_items.DISPLAYS['bow']).items():
        dump(os.path.join(mdir, '%s_bow_%s.json' % (L.id, stage)), m)
    # Blockbench の武器へ差し替える見た目(草原 = 基本。tools/gen_bb_weapons.py、依頼者の指示 2026-12-07)
    import gen_bb_weapons
    gen_bb_weapons.apply(sys.modules[__name__], L)
    return weapons, armor, img, glow


def dump(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)
        f.write('\n')


# ------------------------------------------------------------------ アイテムのモデルの切替(性質 mmmo:look = (番号 + 0.5) ÷ 1000)
def threshold(i):
    return round(i / 1000, 4)


def apply_models():
    """gear_looks.json から models/item の overrides を書き直す(gen_items・gen_recipes の後にも呼ばれる)。"""
    path = os.path.join(ASSETS, 'gear_looks.json')
    if not os.path.exists(path):
        return
    table = json.load(open(path, encoding='utf-8'))['looks']
    import gen_bow
    import gen_items
    mdir = os.path.join(ASSETS, 'models/item')

    def keep_desaria(name):
        p = os.path.join(mdir, name + '.json')
        old = json.load(open(p, encoding='utf-8')) if os.path.exists(p) else {}
        return [o for o in old.get('overrides', []) if 'mmmo:desaria' in o.get('predicate', {})]

    for kind in KINDS + ARMOR_ITEMS:
        base = json.load(open(os.path.join(mdir, 'gear', 'base_%s.json' % kind), encoding='utf-8'))
        ov = [{'predicate': {'mmmo:look': threshold(i)}, 'model': 'mmmo:item/gear/%s_%s' % (e['id'], kind)}
              for i, e in enumerate(table) if i > 0]
        base['overrides'] = ov + keep_desaria(kind)
        dump(os.path.join(mdir, kind + '.json'), base)
    # 杖: Iron's Spells の杖(見た目の印ごと)
    p = os.path.join(mdir, 'staff.json')
    st = json.load(open(p, encoding='utf-8'))
    st['overrides'] = [{'predicate': {'mmmo:look': threshold(i)}, 'model': e['staff']}
                       for i, e in enumerate(table)] + keep_desaria('staff')   # 0 番(印なし)も Iron's Spells の杖
    dump(p, st)
    # 弓: 見た目ごとに引き絞りの段
    ov = []
    import gen_bb_weapons
    plain = 'mmmo:item/gear/base_bow_' if 'base' in gen_bb_weapons.LOOKS else 'mmmo:item/bow_'   # 印の無い弓(草原の落とし物)
    for stage, v in [('rest', 0)] + list(gen_bow.THRESHOLDS):
        if stage != 'rest':
            ov.append({'predicate': {'mmmo:draw': round(v, 4)}, 'model': plain + stage})
    for i, e in enumerate(table):
        if i == 0:
            continue
        ov.append({'predicate': {'mmmo:look': threshold(i)}, 'model': 'mmmo:item/gear/%s_bow_rest' % e['id']})
        for stage, v in gen_bow.THRESHOLDS:
            ov.append({'predicate': {'mmmo:look': threshold(i), 'mmmo:draw': round(v, 4)}, 'model': 'mmmo:item/gear/%s_bow_%s' % (e['id'], stage)})
    # デザリア武具型の弓(tools/gen_desaria_bows.py。性質 mmmo:desaria = 番号 + 1 ÷ 100)。最後に置く(合う物のうち最後が使われる)
    import gen_desaria_bows
    for i, name in enumerate(gen_desaria_bows.NAMES):
        v = round((i + 1) / 100, 4)
        ov.append({'predicate': {'mmmo:desaria': v}, 'model': 'mmmo:item/desaria_bow_%s_rest' % name})
        for stage, t in gen_bow.THRESHOLDS:
            ov.append({'predicate': {'mmmo:desaria': v, 'mmmo:draw': round(t, 4)}, 'model': 'mmmo:item/desaria_bow_%s_%s' % (name, stage)})
    p = os.path.join(mdir, 'bow.json')
    bw = json.load(open(p, encoding='utf-8'))
    if 'base' in gen_bb_weapons.LOOKS:
        bw = json.load(open(os.path.join(mdir, 'gear', 'base_bow_rest.json'), encoding='utf-8'))
    bw['overrides'] = ov
    dump(p, bw)
    # 製作の地域の品: 決まった見た目
    for r in REGION:
        ident = 'craft_' + r
        for kind in KINDS + ARMOR_ITEMS:
            dump(os.path.join(mdir, '%s_%s.json' % (r, kind)), {'parent': 'mmmo:item/gear/%s_%s' % (ident, kind)})
        e = next(x for x in table if x['id'] == ident)
        dump(os.path.join(mdir, '%s_staff.json' % r), {'parent': e['staff']})
        bov = [{'predicate': {'mmmo:draw': round(v, 4)}, 'model': 'mmmo:item/gear/%s_bow_%s' % (ident, stage)} for stage, v in gen_bow.THRESHOLDS]
        rest = json.load(open(os.path.join(mdir, 'gear', '%s_bow_rest.json' % ident), encoding='utf-8'))
        rest['overrides'] = bov
        dump(os.path.join(mdir, '%s_bow.json' % r), rest)
    # 装飾品(依頼者の絵から。tools/gen_acc_looks.py)
    import gen_acc_looks
    gen_acc_looks.apply_models()


def write_names(table):
    lang = json.load(open(LANG, encoding='utf-8'))
    for e in table:
        if e['id'] in NAMES:
            w, a = NAMES[e['id']]
            lang['look.mmmo.%s.weapon' % e['id']] = w
            lang['look.mmmo.%s.armor' % e['id']] = a
    import gen_sample_gear     # 装備の見本の名前
    for ident, (w, a) in gen_sample_gear.NAMES.items():
        lang['look.mmmo.%s.weapon' % ident] = w
        lang['look.mmmo.%s.armor' % ident] = a
    lang['gear.mmmo.look_name'] = '%1$sの%2$s'
    import gen_raid_gear       # レイドの固有武器の名前(ボス × 武器の種類)
    for boss, names in gen_raid_gear.NAMES.items():
        for k, v in names.items():
            lang['gear.mmmo.raid_name.%s.%s' % (boss, k)] = v
    for k, v in (('sword', '剣'), ('spear', '槍'), ('dagger', '短剣'), ('bow', '弓'), ('staff', '杖'),
                 ('helm', '兜'), ('armor', '鎧'), ('greaves', '脚甲'), ('boots', '靴')):
        lang['gear.mmmo.kind.' + k] = v
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')


# ------------------------------------------------------------------ 確認の絵
def preview(results, name):
    from geoshot import shot
    tmp = os.path.join(PREVIEW, '_gear_tmp')
    os.makedirs(tmp, exist_ok=True)
    cell = 200
    rows = []
    for L, (weapons, armor, img, glow) in results:
        cubes_all = []
        row = Image.new('RGB', (cell * 5, cell + 18), (44, 46, 52))
        for i, k in enumerate(KINDS):
            g = weapons[k]
            geo, im, gl = G.build(g)
            gp = os.path.join(tmp, 'w.geo.json')
            json.dump(geo, open(gp, 'w'))
            im.save(os.path.join(tmp, 'w.png'))
            gl.save(os.path.join(tmp, 'w_g.png'))
            shot(gp, os.path.join(tmp, 'w.png'), os.path.join(tmp, 'v.png'), yaw=200, pitch=15, size=cell,
                 glow_path=os.path.join(tmp, 'w_g.png'), bg=(44, 46, 52))
            row.paste(Image.open(os.path.join(tmp, 'v.png')).convert('RGB'), (cell * i, 18))
        man = Armor(L.id)
        man.cubes = list(armor.cubes)
        for bone, o, s, m in (('armorHead', (-4, 24, -4), (8, 8, 8), 'mannequin_skin'), ('armorBody', (-4, 12, -2), (8, 12, 4), 'mannequin'),
                              ('armorRightArm', (-8, 12, -2), (4, 12, 4), 'mannequin'), ('armorLeftArm', (4, 12, -2), (4, 12, 4), 'mannequin'),
                              ('armorRightLeg', (-3.9, 0, -2), (4, 12, 4), 'mannequin'), ('armorLeftLeg', (-0.1, 0, -2), (4, 12, 4), 'mannequin')):
            man.box(bone, o, s, m)
        geo, im, gl = G.build(man)
        gp = os.path.join(tmp, 'a.geo.json')
        json.dump(geo, open(gp, 'w'))
        im.save(os.path.join(tmp, 'a.png'))
        gl.save(os.path.join(tmp, 'a_g.png'))
        for j, yaw in enumerate((180, 215)):
            shot(gp, os.path.join(tmp, 'a.png'), os.path.join(tmp, 'v.png'), yaw=yaw, pitch=12, size=cell,
                 glow_path=os.path.join(tmp, 'a_g.png'), bg=(44, 46, 52))
            row.paste(Image.open(os.path.join(tmp, 'v.png')).convert('RGB'), (cell * (3 + j), 18))
        dr = ImageDraw.Draw(row)
        nm = NAMES.get(L.id, ('', ''))
        dr.text((4, 2), '%s  [%s/%s]  %s %s %s | %s %s %s %s  staff:%s' % (L.id, L.region, L.motif, L.sword, L.spear, L.dagger,
                                                                       L.helm, L.chest, L.legs, L.boots, L.staff), fill=(230, 230, 230))
        rows.append(row)
    sheet = Image.new('RGB', (cell * 5, (cell + 18) * len(rows)), (30, 30, 34))
    for i, r in enumerate(rows):
        sheet.paste(r, (0, (cell + 18) * i))
    sheet.save(os.path.join(PREVIEW, 'gear_looks_%s.png' % name))
    return os.path.join(PREVIEW, 'gear_looks_%s.png' % name)


def main(args):
    if '--import-staves' in args:   # python3 tools/gen_gear3d.py --import-staves <modularstaves の assets/modularstaves>
        import_modular_staves(args[args.index('--import-staves') + 1])
        return
    only = [a for a in args if not a.startswith('-')]
    table = looks()
    write = '--preview-only' not in args
    if write:
        write_bow_families()
    results = []
    for L in table:
        if only and L.id not in only:
            continue
        results.append((L, build_look(L, write)))
        print(L.id, L.region, L.motif)
    if write and not only:
        import gen_armor_shared
        gen_armor_shared.write_shapes(sys.modules[__name__], table)
        meta = [dict({'id': L.id, 'region': L.region, 'motif': L.motif, 'staff': L.staff, 'bow': L.bow},
                     **({'slots': list(L.slots)} if getattr(L, 'slots', None) else {}),
                     **({'armor': gen_armor_shared.shape_names(L)} if L.kind != 'sample' else {})) for L in table]
        dump(os.path.join(ASSETS, 'gear_looks.json'), {'looks': meta})
        write_names(meta)
        apply_models()
    by = {}
    for L, r in results:
        key = L.kind if L.kind != 'drop' else L.region
        by.setdefault(key, []).append((L, r))
    for k, v in by.items():
        if k == 'sample':     # 見本(カジノの見た目の装備)は専用の確認の絵(gen_sample_gear.preview)だけ。1 部位だけの見た目には武器が無い
            continue
        print(preview(v, k))
    import gen_gear_icons
    for region in gen_gear_icons.SAMPLE_REGIONS + gen_gear_icons.FINE_REGIONS:
        out = gen_gear_icons.preview(sys.modules[__name__], [L for L, _ in results if L.region == region], region)
        if out:
            print(out)
    if 'raid' in by:
        import gen_raid_gear
        print(gen_raid_gear.preview(sys.modules[__name__], [L for L, _ in by['raid']]))
    if 'sample' in by:
        import gen_sample_gear
        print(gen_sample_gear.preview(sys.modules[__name__], [L for L, _ in by['sample']]))


if __name__ == '__main__':
    main(sys.argv[1:])
