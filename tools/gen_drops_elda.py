"""エルダ大森林の場所ごとの装備の落とし物の表(data/mmmo/rpg/drops/<場所>.json。担当 gameplay-calm。エルダの担当は居ないのでここで書く)。

決まりはカルムと同じ(tools/gen_drops_calm.py の頭。依頼者の決定 2026-11-14): どの場所・どのレア度にも武器 5 種と防具 4 部位、
同じ場所・同じレア度の武器 5 種(防具 4 部位も)は追加効果が同じ、装飾品は洞窟だけ、確率とレア度の出やすさは基準表のまま。
- 追加効果の種類は、その場所の敵(rpg/spawns/elda_*.json、ダンジョンの rpg/dungeons/*.json)と主題から選んだ。
- 場所 = 狩場 12(WorldLayout.ELDA_ZONES と同じ中心。半径は狩場 + 15)、ダンジョン 2(森に呑まれた神殿・泉の底の根の洞。範囲を囲む円)、
  洞窟 10(EldaCaves.ALL。範囲を囲む円)。
使い方: python3 tools/gen_drops_elda.py
"""
import sys
sys.path.insert(0, __import__("os").path.dirname(__file__))
from affix_merge import merge  # 2026-11-15: スキルのマナ・反撃をまとめる
import json
import math
import os

from gen_drops_calm import OUT, box_place, cave, place

TUBE_R = 2.2  # EldaCaves.TUBE_R

ZONES = {  # WorldLayout.ELDA_ZONES の中心と半径
    'elda_mossy_trail': (-1225, -900, 60), 'elda_blossom_bank': (-870, -1300, 60), 'elda_spore_hollow': (-1300, -1220, 55),
    'elda_west_glade': (-1650, -1080, 55), 'elda_rootdeep': (-2100, -1280, 55), 'elda_cap_wilds': (-2000, -1430, 60),
    'elda_fen_lights': (-1430, -1740, 55), 'elda_webwood': (-1650, -1930, 55), 'elda_east_heights': (-950, -2050, 60),
    'elda_wild_caps': (-1750, -2350, 60), 'elda_hollow_wood': (-1200, -2360, 55), 'elda_divide_foot': (-1560, -2440, 55),
}


def zone(name, entries):
    x, z, r = ZONES[name]
    return (x, z, r + 15, entries)


def at(x, z, facing, f, s):
    """EldaCaves.at と同じ: 向きの前へ f、横へ s。"""
    a = math.radians(facing)
    return x + math.sin(a) * f + math.cos(a) * s, z - math.cos(a) * f + math.sin(a) * s


def nodes_box(pts):
    """EldaCaves.make と同じ範囲(節ごとに max(r, 2.2) + 5)。pts = [(x, z, r)]。"""
    x0 = min(px - (max(r, TUBE_R) + 5) for px, pz, r in pts)
    z0 = min(pz - (max(r, TUBE_R) + 5) for px, pz, r in pts)
    x1 = max(px + (max(r, TUBE_R) + 5) for px, pz, r in pts)
    z1 = max(pz + (max(r, TUBE_R) + 5) for px, pz, r in pts)
    return math.floor(x0), math.floor(z0), math.ceil(x1), math.ceil(z1)


def template(x, z, facing, m):
    rel = [(0, 0, TUBE_R), (12, 0, 2.4), (24, 4 * m, 2.6), (36, -2 * m, 2.6), (61, 0, 11), (62, -25 * m, 6.5), (86, 6 * m, 7)]
    return nodes_box([(x, z, TUBE_R)] + [(*at(x, z, facing, f, s), r) for f, s, r in rel])


def shaft(x, z, facing, m):
    rel = [(0, 0, TUBE_R), (12, 0, 8), (38, 0, 10), (40, -22 * m, 6.5), (62, 5 * m, 7)]
    return nodes_box([(x, z, TUBE_R)] + [(*at(x, z, facing, f, s), r) for f, s, r in rel])


def falls():
    cx, cz, f = -1760, -2575, 11  # EldaLandmarks.GREAT_FALLS・FACE
    pts = [(cx + 8, cz + f + 9, TUBE_R), (cx + 8, cz + f - 1, 2.4), (cx - 2, cz + f - 3, 2.4), (cx - 6, cz - 6, 2.6),
           (cx - 4, cz - 32, 11), (cx + 20, cz - 36, 6.5), (cx - 12, cz - 57, 7)]
    return nodes_box([(cx + 8, cz + f + 9, TUBE_R)] + pts)


def cave_at(box, ids, negative=()):
    return box_place(*box, cave(ids, negative))


PLACES = {
    # ---- 狩場 12
    # 苔の小道(苔狼・角鹿 Lv10〜): 群れで駆ける。足と身軽さ。守りは薄い
    'elda_mossy_trail': zone('elda_mossy_trail', place(['walk_speed'], ['walk_speed', 'agi'], ['agi', 'max_hp'],
                                                       ['agi', 'walk_speed', 'crit_damage', 'dex'], ['agi', 'walk_speed', 'crit_damage', 'dex', 'life_steal', 'def'], ['def'])),
    # 桜の土手(角鹿・苔狼): 桜の高台。体力と戻り。足は遅くなる
    'elda_blossom_bank': zone('elda_blossom_bank', place(['hp_regen'], ['hp_regen', 'max_hp'], ['max_hp', 'hp_regen'],
                                                         ['max_hp', 'hp_regen', 'def', 'xp_bonus'], ['max_hp', 'hp_regen', 'def', 'xp_bonus', 'mana_regen', 'walk_speed'], ['walk_speed'])),
    # 胞子の窪地(茸人・迷い火): 胞子の魔法。体は脆い
    'elda_spore_hollow': zone('elda_spore_hollow', place(['spell_pct'], ['spell_pct', 'mana_regen'], ['int', 'mana_regen'],
                                                         ['int', 'spell_pct', 'mana_regen', 'poison'], ['int', 'spell_pct', 'mana_regen', 'poison', 'spell_cost_1', 'max_hp'], ['max_hp'])),
    # 西の空き地(角鹿・苔狼): 角の突き上げ。力。マナは減る
    'elda_west_glade': zone('elda_west_glade', place(['melee_raw'], ['str', 'melee_raw'], ['str', 'def'],
                                                     ['str', 'melee_raw', 'melee_pct', 'walk_speed'], ['str', 'melee_raw', 'melee_pct', 'walk_speed', 'crit_damage', 'max_mana'], ['max_mana'])),
    # 根の深み(棘蜘蛛・苔狼・若木の番兵): 根と棘。守り。足は遅くなる
    'elda_rootdeep': zone('elda_rootdeep', place(['thorns'], ['thorns', 'def'], ['def', 'thorns'],
                                                 ['def', 'thorns', 'max_hp', 'str'], ['def', 'thorns', 'max_hp', 'str', 'reflection', 'walk_speed'], ['walk_speed'])),
    # 茸の荒れ地(茸人・迷い火): マナの重さを減らす。体力の戻りは遅い
    'elda_cap_wilds': zone('elda_cap_wilds', place(['max_mana'], ['max_mana', 'spell_cost_2'], ['max_mana', 'int'],
                                                   ['int', 'max_mana', 'spell_cost_2', 'spell_cost_3'], ['int', 'max_mana', 'spell_cost_2', 'spell_cost_3', 'mana_steal', 'hp_regen'], ['hp_regen'])),
    # 沼の灯(迷い火・茸人): 池の多い森の火。魔法の一撃。守りは薄い
    'elda_fen_lights': zone('elda_fen_lights', place(['spell_raw'], ['spell_raw', 'int'], ['int', 'mana_regen'],
                                                     ['int', 'spell_raw', 'spell_pct', 'exploding'], ['int', 'spell_raw', 'spell_pct', 'exploding', 'mana_regen', 'def'], ['def'])),
    # 網の森(棘蜘蛛・女王蜘蛛): 毒と器用。体は脆い
    'elda_webwood': zone('elda_webwood', place(['poison'], ['poison', 'dex'], ['dex', 'agi'],
                                               ['poison', 'dex', 'agi', 'attack_speed'], ['poison', 'dex', 'agi', 'attack_speed', 'crit_damage', 'max_hp'], ['max_hp'])),
    # 東の高台(角鹿・苔狼・若木の番兵): 高台の守り。知は落ちる
    'elda_east_heights': zone('elda_east_heights', place(['def'], ['def', 'max_hp'], ['def', 'max_hp'],
                                                         ['def', 'max_hp', 'str', 'hp_regen'], ['def', 'max_hp', 'str', 'hp_regen', 'melee_pct', 'int'], ['int'])),
    # 茸の奥地(茸人・迷い火・虚ろ人): マナを吸う。足は遅くなる
    'elda_wild_caps': zone('elda_wild_caps', place(['mana_steal'], ['mana_steal', 'spell_pct'], ['max_mana', 'mana_regen'],
                                                   ['int', 'mana_steal', 'spell_pct', 'max_mana'], ['int', 'mana_steal', 'spell_pct', 'max_mana', 'poison', 'walk_speed'], ['walk_speed'])),
    # 虚ろの森(虚ろ人・棘蜘蛛・女王蜘蛛): 命を吸う。体力の戻りは遅い
    'elda_hollow_wood': zone('elda_hollow_wood', place(['life_steal'], ['life_steal', 'poison'], ['max_hp', 'agi'],
                                                       ['life_steal', 'poison', 'str', 'dex'], ['life_steal', 'poison', 'str', 'dex', 'crit_damage', 'hp_regen'], ['hp_regen'])),
    # 分水嶺の麓(虚ろ人・迷い火・若木の番兵 Lv〜20): 森の終わり。経験と拾い物。守りは薄い
    'elda_divide_foot': zone('elda_divide_foot', place(['xp_bonus'], ['xp_bonus', 'loot_bonus'], ['max_hp', 'def'],
                                                       ['xp_bonus', 'loot_bonus', 'str', 'int'], ['xp_bonus', 'loot_bonus', 'str', 'int', 'life_steal', 'def'], ['def'])),
    # ---- ダンジョン 2(範囲 = TempleLayout・RootHollowLayout の X0〜X1・Z0〜Z1)
    # 森に呑まれた神殿(影絵・甲虫の女王): 甲殻と神殿の石。守りと跳ね返し。足は遅くなる(影の間を足して北へ 24 広げた: 2026-11-19)
    'overgrown_temple': box_place(-1994, -1774, -1810, -1587, place(['def'], ['def', 'reflection'], ['def', 'max_hp'],
                                                                     ['def', 'reflection', 'max_hp', 'str'], ['def', 'reflection', 'max_hp', 'str', 'thorns', 'walk_speed'], ['walk_speed'])),
    # 泉の底の根の洞(蝕まれた精霊): 願いの溜まる泉。マナと戻り。体は脆い
    'root_hollow': box_place(-1372, -2566, -1272, -2428, place(['mana_regen'], ['mana_regen', 'hp_regen'], ['hp_regen', 'max_mana'],
                                                                ['int', 'mana_regen', 'hp_regen', 'spell_pct'], ['int', 'mana_regen', 'hp_regen', 'spell_pct', 'max_mana', 'max_hp'], ['max_hp'])),
    # ---- 洞窟 10(EldaCaves.ALL。装飾品はここだけ)
    'glow_grotto': cave_at(template(-1410, -1330, 0, 1), ['spell_pct', 'mana_regen', 'int', 'poison', 'max_mana', 'def'], ['def']),
    'moss_lake': cave_at(template(-1820, -1780, 0, -1), ['hp_regen', 'mana_regen', 'max_hp', 'int', 'walk_speed', 'str'], ['str']),
    'amethyst_geode': cave_at(template(-960, -2380, 0, 1), ['crit_damage', 'spell_raw', 'int', 'reflection', 'dex', 'max_hp'], ['max_hp']),
    'root_shaft': cave_at(shaft(-1880, -1980, 0, 1), ['thorns', 'def', 'max_hp', 'str', 'hp_regen', 'agi'], ['agi']),
    'wolf_den': cave_at(template(-2180, -1080, 0, -1), ['agi', 'life_steal', 'crit_damage', 'walk_speed', 'str', 'max_mana'], ['max_mana']),
    'web_hollow': cave_at(template(-1400, -2230, 0, 1), ['poison', 'dex', 'attack_speed', 'max_hp', 'loot_bonus', 'def'], ['max_hp', 'def']),   # 2026-11-15: エピックにマイナスが無く強すぎた
    'old_mine': cave_at(template(-1310, -1930, 270, -1), ['loot_bonus', 'str', 'def', 'melee_raw', 'xp_bonus', 'walk_speed'], ['walk_speed']),
    'falls_cave': cave_at(falls(), ['mana_regen', 'walk_speed', 'agi', 'spell_pct', 'hp_regen', 'def'], ['def']),
    'drip_cavern': cave_at(template(-1100, -1100, 270, 1), ['max_hp', 'hp_regen', 'def', 'reflection', 'xp_bonus', 'attack_speed'], ['attack_speed']),
    'spirit_grotto': cave_at(template(-1880, -1300, 180, -1), ['mana_steal', 'int', 'spell_pct', 'xp_bonus', 'max_mana', 'max_hp'], ['max_hp']),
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
    kept = {name: keep_entries(name, merge(v[3])) for name, v in PLACES.items()}   # 開く前に読む
    for name, (x, z, r, entries) in PLACES.items():
        with open(os.path.join(OUT, name + '.json'), 'w', encoding='utf-8') as f:
            json.dump(dict(x=x, z=z, radius=r, entries=kept[name]), f, indent=2)
            f.write('\n')
    print('drops', len(PLACES))


if __name__ == '__main__':
    main()
