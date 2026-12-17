"""製作の地域のレシピ(依頼者の指示 2026-11-15「装備の名前と素材、仮置きでバニラの見た目、アクセ・料理・薬のレシピも増やす、手に入れる方法も」)。
地域 5 つ × (武器 5・防具 4・装飾品 3・料理 3・薬 3)= 90 のレシピと、できる物の名前・仮の見た目(バニラの絵)・Epic Fight の武器の型・Curios の札を 1 か所から書く。
アイテムの並びは craft/CraftedGear と揃える。手に入れ方は craft/RecipeBooks(店 = 武器・防具・料理・回復薬・マナ薬、敵と神秘の宝箱 = 装飾品・霊薬)。
見た目は仮置き: 後で手に入る地域の素材に合わせた絵へ替える(ここの ICON を書き換えるか、絵を作る道具へ移す)。数値は私の判断の初期値。
"""
import json
import os

ROOT = os.path.join(os.path.dirname(__file__), '..')
DATA = os.path.join(ROOT, 'src/main/resources/data')
RPG = os.path.join(DATA, 'mmmo/rpg')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
LANG = os.path.join(ASSETS, 'lang/ja_jp.json')

# 地域: 素材(金属・木・宝石・薬草・肉)と名前の頭、仮の見た目(バニラの武器の素材・杖・装飾品の絵・防具の素材)
REGIONS = {
    'riefe': dict(metal=('iron_ore', '鉄'), wood=('oak_timber', '樫'), gem=('quartz_gem', '石英'), herb='meadow_herb', meat='game_meat', place='草原',
                  tool='stone', staff='stick', ring='quartz', bracelet='iron_ingot', necklace='lead', armor='chainmail', power=0.35),
    'elda': dict(metal=('sylvan_ore', '森鉄'), wood=('elder_timber', '古樫'), gem=('moss_crystal', '紫晶'), herb='forest_herb', meat='venison', place='森',
                 tool='iron', staff='bone', ring='emerald', bracelet='copper_ingot', necklace='nautilus_shell', armor='iron', power=0.40),
    'calm': dict(metal=('sunsteel_ore', '陽鋼'), wood=('palm_timber', '椰子'), gem=('desert_glass', '玻璃'), herb='desert_herb', meat='dune_meat', place='荒野',
                 tool='golden', staff='blaze_rod', ring='gold_nugget', bracelet='gold_ingot', necklace='rabbit_foot', armor='golden', power=0.45),
    'glacie': dict(metal=('frost_ore', '氷鋼'), wood=('fir_timber', '樅'), gem=('frost_crystal', '氷晶'), herb='snow_herb', meat='mountain_meat', place='雪原',
                   tool='diamond', staff='breeze_rod', ring='prismarine_crystals', bracelet='diamond', necklace='heart_of_the_sea', armor='diamond', power=0.50),
    'nocte': dict(metal=('bog_iron_ore', '沼鉄'), wood=('cypress_timber', '糸杉'), gem=('mourning_jet', '黒玉'), herb='marsh_herb', meat='marsh_meat', place='沼地',
                  tool='netherite', staff='echo_shard', ring='amethyst_shard', bracelet='netherite_scrap', necklace='ender_eye', armor='netherite', power=0.55),
}

# 装備: (種類, 名前の後ろ, 素材の種類, 数, 経験, 系統)。数と経験は冒険者の装備(tools/gen_craft.py の RECIPES)に合わせ、経験は +4
GEAR = [
    ('sword', 'の剣', 'metal', 3, 18, 'smith'), ('dagger', 'の短剣', 'metal', 2, 16, 'smith'), ('spear', 'の槍', 'metal', 3, 18, 'smith'),
    ('bow', 'の弓', 'wood', 3, 18, 'smith'), ('staff', 'の杖', 'wood', 3, 18, 'smith'),
    ('helm', 'の兜', 'metal', 2, 14, 'smith'), ('armor', 'の鎧', 'metal', 4, 20, 'smith'), ('greaves', 'の脚甲', 'metal', 3, 16, 'smith'), ('boots', 'の靴', 'metal', 2, 14, 'smith'),
    ('ring', 'の指輪', 'gem', 2, 16, 'jewel'), ('bracelet', 'の腕輪', 'gem', 2, 16, 'jewel'), ('necklace', 'の首飾り', 'gem', 3, 18, 'jewel'),
]
GROUP_OF = {'metal': 'metal', 'wood': 'wood', 'gem': 'gem'}

# 料理: 地域 → [(種類, 名前, 素材(None なら地域の肉・薬草), 素材の種類, 数, 効き目, 栄養, 仮の絵)]
# meal_fish = 地域の主の料理(依頼者の指示 2026-12-13「主・珍しい魚を特別な素材に」→ 特別な料理。主でしか作れない。効き目は LORD_MEAL_POWER 倍)
MEALS = {
    'riefe': [('meal_meat', '獣肉の串焼き', 'meat', 'meat', 1, 'attack', 'protein', 'cooked_beef'),
              ('meal_herb', '野草のポタージュ', 'herb', 'herb', 2, 'hp', 'produce', 'beetroot_soup'),
              ('meal_treat', '野花の蜜菓子', 'herb', 'herb', 2, 'speed', 'treat', 'cookie'),
              ('meal_fish', '湖の主の塩釜焼き', 'fish_lord_riefe', 'fish', 1, 'attack', 'protein', 'cooked_salmon')],
    'elda': [('meal_meat', '鹿肉の香草焼き', 'meat', 'meat', 1, 'crit_damage', 'protein', 'cooked_mutton'),
             ('meal_herb', '森茸の煮込み', 'wild_mushroom', 'mushroom', 2, 'mana_regen', 'produce', 'mushroom_stew'),
             ('meal_treat', '木の実のタルト', 'herb', 'herb', 2, 'evasion', 'treat', 'pumpkin_pie'),
             ('meal_fish', '大森の主の香草包み', 'fish_lord_elda', 'fish', 1, 'hp', 'protein', 'cooked_cod')],
    'calm': [('meal_meat', '砂獣の炙り肉', 'meat', 'meat', 1, 'attack', 'protein', 'cooked_porkchop'),
             ('meal_herb', '香草の辛味スープ', 'herb', 'herb', 2, 'reduction', 'produce', 'rabbit_stew'),
             ('meal_treat', '砂漠の花の砂糖漬け', 'herb', 'herb', 2, 'crit_chance', 'treat', 'honey_bottle'),
             ('meal_fish', '荒野の主の香辛料焼き', 'fish_lord_calm', 'fish', 1, 'crit_chance', 'protein', 'cooked_salmon')],
    'glacie': [('meal_meat', '岩羊の煮込み', 'meat', 'meat', 1, 'hp', 'protein', 'cooked_rabbit'),
               ('meal_herb', '雪割草の粥', 'herb', 'herb', 2, 'mana', 'produce', 'suspicious_stew'),
               ('meal_treat', '氷苺の氷菓', 'herb', 'herb', 2, 'speed', 'treat', 'glow_berries'),
               ('meal_fish', '氷湖の主の氷締め', 'fish_lord_glacie', 'fish', 1, 'mana', 'protein', 'cooked_cod')],
    'nocte': [('meal_meat', '沼獣の燻製', 'meat', 'meat', 1, 'reduction', 'protein', 'cooked_cod'),
              ('meal_herb', '沼の薬草の粥', 'herb', 'herb', 2, 'spell', 'produce', 'baked_potato'),
              ('meal_treat', '黒糖の蒸し菓子', 'herb', 'herb', 2, 'evasion', 'treat', 'cake'),
              ('meal_fish', '沼の主の燻し煮', 'fish_lord_nocte', 'fish', 1, 'reduction', 'protein', 'cooked_salmon')],
}

# 霊薬(能力を上げる薬): 地域 → (名前, 効き目)
ELIXIRS = {
    'riefe': ('闘志の霊薬', 'attack'), 'elda': ('叡智の霊薬', 'spell'), 'calm': ('鷹の目の霊薬', 'crit_chance'),
    'glacie': ('氷壁の霊薬', 'reduction'), 'nocte': ('黒刃の霊薬', 'crit_damage'),
}

# 主の料理の効き目の倍率(craft/CraftPlan.brew が料理の power を効き目に掛ける。私の判断の初期値)
LORD_MEAL_POWER = 1.6

ARMOR_ICON = {'helm': 'helmet', 'armor': 'chestplate', 'greaves': 'leggings', 'boots': 'boots'}

TEXT = {
    'item.mmmo.recipe_book': 'レシピ書',
    'item.mmmo.recipe_book.named': 'レシピ書「%s」',
    'item.mmmo.recipe_book.desc': '使うと製作のレシピを覚える',
    'mmmo.recipe_book.ok': '%s のレシピを覚えた',
    'mmmo.recipe_book.known': '%s のレシピはもう覚えている',
    'mmmo.recipe_book.unknown': 'このレシピは無い',
    'mmmo.recipe_book.found': 'レシピ書を手に入れた: %s',
    'mmmo.craft.brew.elixir': '能力を上げる霊薬',
}


def dump(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)
        f.write('\n')


def model(name, texture, handheld=False, parent=None, layers=None):
    m = {'parent': parent or ('minecraft:item/handheld' if handheld else 'minecraft:item/generated')}
    if parent is None:
        m['textures'] = layers or {'layer0': texture}
    dump(os.path.join(ASSETS, 'models/item', name + '.json'), m)


def recipe(name, **kw):
    obj = {k: v for k, v in kw.items() if v is not None}
    obj['book'] = True
    dump(os.path.join(RPG, 'recipes', name + '.json'), obj)


def main():
    lang = json.load(open(LANG, encoding='utf-8'))
    lang.update(TEXT)
    curios = {'ring': [], 'bracelet': [], 'necklace': []}
    n = 0
    for r, d in REGIONS.items():
        # 装備
        for kind, suffix, mat, count, exp, line in GEAR:
            item = '%s_%s' % (r, kind)
            mid, prefix = d[mat]
            lang['item.mmmo.' + item] = prefix + suffix
            recipe(item, line=line, result='mmmo:' + item, kind='gear', group=GROUP_OF[mat], count=count, exp=exp, material='mmmo:' + mid)
            n += 1
            if kind in ('sword', 'dagger'):
                model(item, 'minecraft:item/%s_sword' % d['tool'], handheld=True)
            elif kind == 'spear':
                model(item, 'minecraft:item/%s_shovel' % d['tool'], handheld=True)
            elif kind == 'bow':
                model(item, None, parent='minecraft:item/bow')
            elif kind == 'staff':
                model(item, 'minecraft:item/' + d['staff'], handheld=True)
            elif kind in ARMOR_ICON:
                model(item, 'minecraft:item/%s_%s' % (d['armor'], ARMOR_ICON[kind]))
            else:
                model(item, 'minecraft:item/' + d[kind])
                curios[kind].append('mmmo:' + item)
            if kind in ('sword', 'dagger', 'spear', 'bow', 'staff'):
                base = json.load(open(os.path.join(DATA, 'mmmo/capabilities/weapons', kind + '.json'), encoding='utf-8'))
                dump(os.path.join(DATA, 'mmmo/capabilities/weapons', item + '.json'), base)
        # 料理
        for kind, name, mat, group, count, buff, nutrition, icon in MEALS[r]:
            item = '%s_%s' % (r, kind)
            mid = d[mat] if mat in ('meat', 'herb') else mat
            lang['item.mmmo.' + item] = name
            recipe(item, line='cooking', result='mmmo:' + item, kind='meal', group=group, count=count, exp=12 if kind != 'meal_fish' else 24, buff=buff, nutrition=nutrition,
                   material='mmmo:' + mid, power=LORD_MEAL_POWER if kind == 'meal_fish' else None)
            model(item, 'minecraft:item/' + icon)
            n += 1
        # 薬(回復・マナ・霊薬)
        place = d['place']
        for kind, name, extra in (('heal', place + 'の傷薬', dict(kind='heal', power=d['power'])), ('mana', place + 'の魔力水', dict(kind='mana', power=d['power'])),
                                  ('elixir', ELIXIRS[r][0], dict(kind='elixir', buff=ELIXIRS[r][1]))):
            item = '%s_%s' % (r, kind)
            lang['item.mmmo.' + item] = name
            recipe(item, line='alchemy', result='mmmo:' + item, group='herb', count=2, exp=12, material='mmmo:' + d['herb'], **extra)
            model(item, None, layers={'layer0': 'minecraft:item/potion_overlay', 'layer1': 'minecraft:item/potion'})
            n += 1
    model('recipe_book', 'minecraft:item/knowledge_book')
    # Curios の札(前からある物は残す)
    for slot, items in curios.items():
        p = os.path.join(DATA, 'curios/tags/item', slot + '.json')
        tag = json.load(open(p, encoding='utf-8'))
        for i in items:
            if i not in tag['values']:
                tag['values'].append(i)
        dump(p, tag)
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('recipes', n)


if __name__ == '__main__':
    main()
    import gen_gear3d   # 製作の地域の装備の立体の見た目(上の仮の絵のモデルを置き換える)
    gen_gear3d.apply_models()
