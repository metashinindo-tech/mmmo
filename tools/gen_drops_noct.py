"""ノクト湿地の場所ごとの装備の落とし物の表(data/mmmo/rpg/drops/<場所>.json。担当 gameplay-noct)。

依頼者の決定 2026-11-14: 地域の場所ごとに、落とす武器種と付与内容は決まっていて、変わるのは値だけ。
- 場所 = 狩場(WorldLayout.NOCT_ZONES と同じ中心。半径は狩場 + 15、追ってきた敵も入る)と死者の都。
- 1 つの品 = アイテム・レア度・追加効果の種類(並び)が決まっている。行の数はレア度の行の数(アンコモン 1・レア 2・エピック 4・レジェンド 6)。
- どの場所・どのレア度にも武器 5 種(剣・槍・短剣・弓・杖)と防具 4 部位(兜・鎧・脚・靴)を置く(依頼者の指示 2026-11-14)。
- 装飾品(指輪・首飾り・腕輪)は洞窟 10 だけ(依頼者の指示 2026-11-14)。洞窟の表は地下だけ(underground。地面より下で倒した時だけ使う)。
- 表の円の外で倒した時は、同じ地域の一番近い地上の表(loot/DropTable.at。狩場から引き離しても、ノクトの決まりのまま)。同じ場所・同じレア度の武器 5 種は追加効果の中身が同じ。
  追加効果の種類は、その場所の敵の「願いの裏返し」から選んだ。
- 確率とレア度の出やすさは基準表のまま(loot/GearGen.dropAt)。どのレア度にも防具か装飾品を置く(クラスの武器が無くても落ちる)。
使い方: python3 tools/gen_drops_noct.py
"""
import sys
sys.path.insert(0, __import__("os").path.dirname(__file__))
from affix_merge import merge  # 2026-11-15: スキルのマナ・反撃をまとめる
import json
import math
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
OUT = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg/drops')


def it(item, rarity, affixes=(), negative=()):
    e = dict(item='mmmo:' + item, rarity=rarity)
    if affixes: e['affixes'] = list(affixes)
    if negative: e['negative'] = list(negative)
    return e


def four(ids):
    """重なりを除いて先頭の 4 つ(エピックの行の数)。"""
    return list(dict.fromkeys(ids))[:4]


WEAPONS = ['sword', 'spear', 'dagger', 'bow', 'staff']


def six(ids):
    """重なりを除いて先頭の 6 つ(レジェンドの行の数)。"""
    out = list(dict.fromkeys(ids))
    assert len(out) >= 6, ids
    return out[:6]


ARMORS = ['helm', 'armor', 'greaves', 'boots']


def place(unc_w, rare_w, rare_armor_aff, epic_w, epic_neg=(), legend=(), extra=()):
    """どのレア度にも武器 5 種と防具 4 部位(依頼者の指示 2026-11-14「全部の武器が落ちる」「防具も全部」)。装飾品は置かない(洞窟だけ)。
    各レア度の追加効果の並び(同じレア度の武器 5 種は同じ中身、防具 4 部位も同じ中身)。"""
    neg = lambda ids: [n for n in epic_neg if n in ids]
    armor = {'normal': [], 'uncommon': rare_armor_aff[:1], 'rare': rare_armor_aff, 'epic': four(rare_armor_aff + epic_w), 'legend': six(legend) if legend else []}
    out = [it(w, 'normal') for w in WEAPONS] + [it(a, 'normal') for a in ARMORS]
    out += [it(w, 'uncommon', unc_w) for w in WEAPONS] + [it(a, 'uncommon', armor['uncommon']) for a in ARMORS]
    out += [it(w, 'rare', rare_w) for w in WEAPONS] + [it(a, 'rare', armor['rare']) for a in ARMORS]
    out += [it(w, 'epic', epic_w, epic_neg) for w in WEAPONS] + [it(a, 'epic', armor['epic'], neg(armor['epic'])) for a in ARMORS]
    if legend:
        out += [it(w, 'legend', six(legend), neg(legend)) for w in WEAPONS] + [it(a, 'legend', armor['legend'], neg(armor['legend'])) for a in ARMORS]
    return out + list(extra)


ACCESSORIES = ['ring', 'necklace', 'bracelet']
LINES = {'normal': 0, 'uncommon': 1, 'rare': 2, 'epic': 4, 'legend': 5}


def cave(ids, negative=()):
    """洞窟: 武器 5 種・防具 4 部位・装飾品 3 部位を、どのレア度にも(依頼者の指示 2026-11-14「装飾品は限られた場所(洞窟)だけ」)。
    追加効果はその洞窟の主題の 6 つの先頭から、レア度の行の数だけ。"""
    out = []
    for r, n in LINES.items():
        aff = list(ids)[:n]
        out += [it(w, r, aff, [x for x in negative if x in aff]) for w in WEAPONS + ARMORS + ACCESSORIES]
    return out


def cave_box(x, z, facing, m):
    """EldaCaves.template と同じ形の範囲(x0, z0, x1, z1)。"""
    a = math.radians(facing)
    fx, fz, sx, sz = math.sin(a), -math.cos(a), math.cos(a), math.sin(a)
    nodes = [(0, 0, 2.2), (12, 0, 2.4), (24, 4 * m, 2.6), (36, -2 * m, 2.6), (61, 0, 11), (62, -25 * m, 6.5), (86, 6 * m, 7)]
    x0, z0, x1, z1 = x, z, x, z
    for f, sd, r in nodes:
        px, pz = x + fx * f + sx * sd, z + fz * f + sz * sd
        mg = max(r, 2.2) + 5
        x0, z0, x1, z1 = min(x0, px - mg), min(z0, pz - mg), max(x1, px + mg), max(z1, pz + mg)
    return math.floor(x0), math.floor(z0), math.ceil(x1), math.ceil(z1)


def cave_place(x, z, facing, m, ids, negative=()):
    """洞窟の範囲を囲む円の表。"""
    x0, z0, x1, z1 = cave_box(x, z, facing, m)
    cx, cz = (x0 + x1) // 2, (z0 + z1) // 2
    r = math.ceil(math.hypot(max(cx - x0, x1 - cx), max(cz - z0, z1 - cz))) + 1
    return (cx, cz, r, cave(ids, negative), True)   # 地下だけの表


# 場所: (中心 x, z, 半径, 品)。願いの裏返し: 閉じ込める・さまよう・覗く/貪る・死ねない・離さない・恨む・操る
PLACES = {
    # 棺の沼(棺の亀 = 閉じ込める): 重く固い。守りと棘、足は遅くなる
    'noct_coffin_marsh': (1550, -1500, 70, place(['max_hp'], ['def', 'thorns'], ['max_hp', 'thorns'],
                                                 ['def', 'max_hp', 'thorns', 'walk_speed'], ['walk_speed'], legend=['def', 'max_hp', 'thorns', 'reflection', 'hp_regen', 'walk_speed'])),
    # 葦原(灯り鷺 = さまよう): 速さと身軽さ、守りは薄い
    'noct_reed_flats': (1300, -1650, 70, place(['agi'], ['walk_speed', 'dex'], ['walk_speed', 'agi'],
                                               ['agi', 'walk_speed', 'dex', 'def'], ['def'], legend=['agi', 'walk_speed', 'dex', 'crit_damage', 'loot_bonus', 'def'])),
    # 蛙の池(目玉蛙 = 覗く、泥鰌 = 貪る): 知と魔法、経験と拾い物
    'noct_toad_pond': (1150, -1250, 70, place(['spell_pct'], ['dex', 'xp_bonus'], ['int', 'mana_regen'],
                                              ['int', 'spell_pct', 'mana_regen', 'loot_bonus'], legend=['int', 'spell_pct', 'mana_regen', 'loot_bonus', 'xp_bonus', 'max_mana'])),
    # 泥炭の荒野(泥炭の屍人 = 死ねない): 体力と回復と吸収
    'noct_peat_moor': (1600, -1050, 70, place(['life_steal'], ['max_hp', 'hp_regen'], ['def', 'hp_regen'],
                                              ['hp_regen', 'life_steal', 'max_hp', 'str'], legend=['hp_regen', 'life_steal', 'max_hp', 'str', 'def', 'melee_pct'])),
    # 水草の浅瀬(水草の抱き手 = 離さない): 吸い取り・盗み
    'noct_weed_shallows': (1900, -2000, 70, place(['life_steal'], ['mana_steal', 'max_mana'], ['life_steal', 'thorns'],
                                                  ['life_steal', 'loot_bonus', 'dex', 'agi'], legend=['life_steal', 'loot_bonus', 'dex', 'agi', 'mana_steal', 'thorns'])),
    # 舟の墓場(朽ちた舟の亡霊 = 恨む): 一撃と返し
    'noct_boat_graves': (1100, -2400, 70, place(['melee_raw'], ['crit_damage', 'exploding'], ['reflection', 'str'],
                                                ['str', 'melee_pct', 'crit_damage', 'exploding'], legend=['str', 'melee_pct', 'crit_damage', 'exploding', 'reflection', 'melee_raw'])),
    # 人形の枯れ林(人形蜘蛛 = 操る): 魔法とマナ、体は脆い
    'noct_puppet_wood': (1600, -2400, 65, place(['spell_raw'], ['int', 'mana_steal'], ['max_mana', 'spell_cost_2'],
                                                ['int', 'spell_raw', 'spell_cost_3', 'max_hp'], ['max_hp'], legend=['int', 'spell_raw', 'spell_cost_3', 'mana_steal', 'max_mana', 'max_hp'])),
    # 墓所の原(亡霊・屍人・人形蜘蛛): 近接の力と粘り、経験
    'noct_grave_flats': (1000, -1750, 70, place(['melee_pct'], ['dex', 'crit_damage'], ['hp_regen', 'walk_speed'],
                                                ['str', 'melee_pct', 'hp_regen', 'xp_bonus'], legend=['str', 'melee_pct', 'hp_regen', 'xp_bonus', 'crit_damage', 'dex'])),
    # 死者の都(硬貨の大蛇「離さぬもの」= 離さない・貪る。渡し賃の硬貨): 拾い物と盗み、吸収。レジェンドあり
    'dead_city': (1720, -2150, 100, place(['life_steal'], ['spell_pct', 'mana_steal'], ['max_hp', 'loot_bonus'],
                                          ['str', 'melee_pct', 'life_steal', 'loot_bonus'], legend=['str', 'melee_pct', 'life_steal', 'loot_bonus', 'xp_bonus', 'max_hp'],
                                          )),
    # 人形師の館(糸繰りの女王 = 操る。人形劇場): 魔法・マナ・消費減・器用。レジェンドあり
    'puppet_manor': (1760, -2490, 95, place(['spell_raw'], ['int', 'mana_steal'], ['max_mana', 'spell_cost_2'],
                                            ['int', 'spell_raw', 'mana_steal', 'dex'], legend=['int', 'spell_raw', 'mana_steal', 'max_mana', 'spell_cost_2', 'dex'])),
    # 洞窟 10(EldaCaves.NOCT と同じ置き場所・向き・左右。装飾品はここだけ)。主題の追加効果 6 つ
    'catacomb': cave_place(1990, -1870, 0, -1, ['def', 'max_hp', 'hp_regen', 'reflection', 'thorns', 'str']),
    'sunken_chapel': cave_place(1210, -2440, 90, -1, ['int', 'mana_regen', 'spell_pct', 'max_mana', 'hp_regen', 'xp_bonus']),
    'coffin_vault': cave_place(880, -1810, 270, 1, ['def', 'thorns', 'max_hp', 'reflection', 'life_steal', 'walk_speed'], ['walk_speed']),
    'ossuary_cave': cave_place(1600, -2290, 90, -1, ['str', 'crit_damage', 'melee_pct', 'xp_bonus', 'life_steal', 'max_hp']),
    'coin_pool': cave_place(1330, -1810, 0, -1, ['loot_bonus', 'walk_speed', 'xp_bonus', 'dex', 'agi', 'walk_speed']),
    'sludge_pool': cave_place(1300, -1390, 0, 1, ['poison', 'spell_raw', 'int', 'mana_steal', 'dex', 'max_hp'], ['max_hp']),
    'peat_pit': cave_place(1240, -970, 0, 1, ['hp_regen', 'max_hp', 'def', 'str', 'melee_raw', 'life_steal']),
    'flooded_mine': cave_place(1900, -1360, 90, 1, ['walk_speed', 'agi', 'dex', 'crit_damage', 'loot_bonus', 'def'], ['def']),
    'mud_roots': cave_place(2050, -940, 90, -1, ['life_steal', 'thorns', 'hp_regen', 'max_hp', 'agi', 'mana_steal']),
    'firefly_cave': cave_place(880, -2260, 270, 1, ['mana_regen', 'int', 'spell_cost_1', 'xp_bonus', 'walk_speed', 'max_mana']),
}


def keep_entries(name, entries):
    """今の表が有る場所は、品の並びを書き直さない(2026-12-09: 生成元のずれ)。
    追加効果の行の数とマイナスの決まりを後から JSON の側で直したので、今のファイルが正。作り直す時はその場所のファイルを消してから走らせる。"""
    path = os.path.join(OUT, name + '.json')
    if os.path.exists(path):
        with open(path, encoding='utf-8') as f:
            old = json.load(f)
        if old.get('entries'):
            return old['entries']
    return entries


def main():
    os.makedirs(OUT, exist_ok=True)
    for name, (x, z, r, entries, *under) in PLACES.items():
        d = dict(x=x, z=z, radius=r)
        if under and under[0]: d['underground'] = True
        d['entries'] = keep_entries(name, merge(entries))
        with open(os.path.join(OUT, name + '.json'), 'w', encoding='utf-8') as f:
            json.dump(d, f, indent=2)
            f.write('\n')
    print('drops', len(PLACES))


if __name__ == '__main__':
    main()
