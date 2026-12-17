"""カルム荒野の場所ごとの装備の落とし物の表(data/mmmo/rpg/drops/<場所>.json。担当 gameplay-calm)。

依頼者の決定 2026-11-14(全地域の担当に共通): 落とし物の装備は、地域の場所(狩場・ダンジョン)ごとに中身が決まっていて、変わるのは値だけ。
- 1 つの品 = アイテム・レア度・追加効果の種類・マイナスになる種類が決まっている。行の数はレア度の行の数(ノーマル 0・アンコモン 1・レア 2・エピック 4・レジェンド 6)。
- どの場所・どのレア度(ノーマル〜レジェンド)にも、武器 5 種(剣・槍・短剣・弓・杖)と防具 4 部位(兜・鎧・脚・靴)を全部置く。
  同じ場所・同じレア度の武器 5 種は追加効果の中身が同じ(防具 4 部位も同じ)。
- 装飾品(指輪・首飾り・腕輪)は洞窟 10 だけ(ノクトと同じ。依頼者の指示 2026-11-14「装飾品は限られた場所(洞窟)だけ」)。
- 追加効果の種類は、その場所の敵と主題(渇き・硬貨・盗み・砂・塩・火・幻)から選んだ。
- 確率とレア度の出やすさは基準表のまま(loot/GearGen.dropAt。レジェンドの重みは 0.05)。
- 場所 = 狩場 12(WorldLayout.CALM_ZONES と同じ中心。半径は狩場 + 15、追ってきた敵も入る)、ダンジョン 2(範囲を囲む円)、洞窟 10(範囲を囲む円。狩場より小さい)。
使い方: python3 tools/gen_drops_calm.py
"""
import sys
sys.path.insert(0, __import__("os").path.dirname(__file__))
from affix_merge import merge  # 2026-11-15: スキルのマナ・反撃をまとめる
import json
import math
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
OUT = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg/drops')

WEAPONS = ['sword', 'spear', 'dagger', 'bow', 'staff']
ARMORS = ['helm', 'armor', 'greaves', 'boots']
ACCESSORIES = ['ring', 'necklace', 'bracelet']
LINES = {'normal': 0, 'uncommon': 1, 'rare': 2, 'epic': 4, 'legend': 5}
ZONE_R = 55 + 15


def it(item, rarity, affixes=(), negative=()):
    e = dict(item='mmmo:' + item, rarity=rarity)
    if affixes: e['affixes'] = list(affixes)
    neg = [n for n in negative if n in affixes]
    if neg: e['negative'] = neg
    return e


def first(ids, n):
    """重なりを除いて先頭の n 個。"""
    out = list(dict.fromkeys(ids))
    assert len(out) >= n, ids
    return out[:n]


def place(unc, rare, armor_rare, epic, legend, negative=()):
    """狩場とダンジョン: どのレア度にも武器 5 種と防具 4 部位。武器は unc → rare → epic → legend の並び、防具は armor_rare から始めて epic・legend を足す。
    negative = マイナスになる種類(エピックとレジェンドの品で、その追加効果に入っている時だけ付く)。"""
    weapon = {'normal': [], 'uncommon': first(unc, 1), 'rare': first(rare, 2), 'epic': first(epic, 4), 'legend': first(legend, 5)}
    armor = {'normal': [], 'uncommon': first(armor_rare, 1), 'rare': first(armor_rare, 2), 'epic': first(armor_rare + epic, 4),
             'legend': first(legend, 5)}
    out = []
    for r in LINES:
        neg = negative if r in ('epic', 'legend') else ()  # マイナスはエピックとレジェンドだけ(ノクトと同じ)
        out += [it(w, r, weapon[r], neg) for w in WEAPONS] + [it(a, r, armor[r], neg) for a in ARMORS]
    return out


def cave(ids, negative=()):
    """洞窟: どのレア度にも武器 5 種・防具 4 部位・装飾品 3 部位。追加効果は主題の 6 つの先頭から、レア度の行の数だけ。"""
    out = []
    for r, n in LINES.items():
        out += [it(w, r, first(ids, n) if n else [], negative) for w in WEAPONS + ARMORS + ACCESSORIES]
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


def box_place(x0, z0, x1, z1, entries):
    """範囲を囲む円の表。"""
    cx, cz = (x0 + x1) // 2, (z0 + z1) // 2
    r = math.ceil(math.hypot(max(cx - x0, x1 - cx), max(cz - z0, z1 - cz))) + 1
    return (cx, cz, r, entries)


def cave_place(x, z, facing, m, ids, negative=()):
    return box_place(*cave_box(x, z, facing, m), cave(ids, negative))


PLACES = {
    # ---- 狩場 12(中心は WorldLayout.CALM_ZONES)
    # 境の砂丘(砂泳ぎ・硬貨豺・蜃気楼の狐 Lv20〜22): 砂を泳ぐ速さと身軽さ。守りは薄い
    'calm_border_dunes': (-1450, -2875, ZONE_R, place(['walk_speed'], ['walk_speed', 'agi'], ['agi', 'max_hp'],
                                                    ['agi', 'walk_speed', 'dex', 'crit_damage'], ['agi', 'walk_speed', 'dex', 'crit_damage', 'attack_speed', 'def'], ['def'])),
    # 東の砂原(硬貨豺・砂泳ぎ・狐): 硬貨を拾う。拾い物と経験。体は脆い
    'calm_east_sands': (-700, -2875, ZONE_R, place(['loot_bonus'], ['loot_bonus', 'xp_bonus'], ['max_hp', 'loot_bonus'],
                                                ['loot_bonus', 'xp_bonus', 'dex', 'walk_speed'], ['loot_bonus', 'xp_bonus', 'dex', 'walk_speed', 'agi', 'max_hp'], ['max_hp'])),
    # 赤い台地(硬貨豺・盗賊・火の羽の禿鷲): 火と一撃。体力の戻りは遅い
    'calm_red_mesa': (-2050, -2950, ZONE_R, place(['melee_raw'], ['exploding', 'str'], ['def', 'str'],
                                               ['str', 'melee_pct', 'exploding', 'crit_damage'], ['str', 'melee_pct', 'exploding', 'crit_damage', 'melee_raw', 'hp_regen'], ['hp_regen'])),
    # 隊商の道(盗賊・硬貨豺・硬貨転がし): 盗み。守りは薄い
    'calm_caravan_track': (-1600, -3100, ZONE_R, place(['xp_bonus'], ['xp_bonus', 'dex'], ['dex', 'walk_speed'],
                                                    ['xp_bonus', 'dex', 'agi', 'loot_bonus'], ['xp_bonus', 'dex', 'agi', 'loot_bonus', 'crit_damage', 'def'], ['def'])),
    # 竪穴の塩の窪地(砂泳ぎ・塩晶蠍・硬貨転がし): 塩の殻。守りと棘、足は遅くなる
    'calm_hufra_pans': (-850, -3325, ZONE_R, place(['def'], ['def', 'thorns'], ['def', 'thorns'],
                                                ['def', 'thorns', 'max_hp', 'walk_speed'], ['def', 'thorns', 'max_hp', 'reflection', 'hp_regen', 'walk_speed'], ['walk_speed'])),
    # 涸れ川(盗賊・砂泳ぎ・禿鷲): 渇き。吸い取り。体力の戻りは遅い
    'calm_wadi_bed': (-2125, -3100, ZONE_R, place(['life_steal'], ['life_steal', 'mana_steal'], ['hp_regen', 'max_hp'],
                                               ['life_steal', 'mana_steal', 'str', 'hp_regen'], ['life_steal', 'mana_steal', 'str', 'hp_regen', 'melee_pct', 'poison'], ['hp_regen'])),
    # 穀倉の道(盗賊・硬貨豺・盗賊頭・硬貨転がし): 近接の力。知は落ちる
    'calm_grain_road': (-1525, -3325, ZONE_R, place(['melee_pct'], ['melee_pct', 'str'], ['str', 'max_hp'],
                                                 ['str', 'melee_pct', 'crit_damage', 'attack_speed'], ['str', 'melee_pct', 'crit_damage', 'attack_speed', 'hp_regen', 'max_hp'], ['max_hp'])),   # 2026-11-15: 強すぎたので固定の傷を外し、マイナスを体力へ
    # 風上の原(渇きの霊・砂泳ぎ・禿鷲): 風の塔。魔法とマナ。体は脆い
    'calm_windward': (-775, -3625, ZONE_R, place(['spell_pct'], ['spell_pct', 'mana_regen'], ['int', 'mana_regen'],
                                              ['int', 'spell_pct', 'mana_regen', 'walk_speed'], ['int', 'spell_pct', 'mana_regen', 'walk_speed', 'spell_cost_2', 'max_hp'], ['max_hp'])),
    # 遊牧の砂丘(硬貨豺・盗賊・盗賊頭・狐): 狩り。器用とクリティカル。マナは減る
    'calm_nomad_dunes': (-2125, -3550, ZONE_R, place(['crit_damage'], ['dex', 'crit_damage'], ['agi', 'walk_speed'],
                                                  ['dex', 'crit_damage', 'agi', 'xp_bonus'], ['dex', 'crit_damage', 'agi', 'xp_bonus', 'walk_speed', 'max_mana'], ['max_mana'])),
    # 塩の平原(塩晶蠍・塩晶の大蠍・禿鷲): 蠍の毒と塩の殻。身軽さは落ちる
    'calm_salt_flats': (-1825, -3700, ZONE_R, place(['poison'], ['poison', 'thorns'], ['thorns', 'def'],
                                                 ['poison', 'thorns', 'def', 'reflection'], ['poison', 'thorns', 'def', 'reflection', 'max_hp', 'agi'], ['agi'])),
    # 発掘地の外れ(盗賊・渇きの霊・盗賊頭・硬貨転がし): 遺物を読む。知と経験。守りは薄い
    'calm_dig_outskirts': (-1450, -3775, ZONE_R, place(['xp_bonus'], ['xp_bonus', 'int'], ['int', 'max_mana'],
                                                    ['int', 'xp_bonus', 'spell_raw', 'loot_bonus'], ['int', 'xp_bonus', 'spell_raw', 'loot_bonus', 'mana_steal', 'def'], ['def'])),
    # 沈んだ庭(壺の番兵・渇きの霊・大蠍 Lv28〜30): 王の庭の死者。粘りと魔法。足は遅くなる
    'calm_sunken_court': (-925, -3850, ZONE_R, place(['hp_regen'], ['hp_regen', 'spell_raw'], ['max_hp', 'hp_regen'],
                                                  ['hp_regen', 'max_hp', 'spell_raw', 'reflection'], ['hp_regen', 'max_hp', 'spell_raw', 'reflection', 'int', 'walk_speed'], ['walk_speed'])),
    # ---- ダンジョン 2(範囲 = WishShrineLayout・BanditFortLayout の X0〜X1・Z0〜Z1)
    # 願いの大祭殿(願いの大器の巨像): 願いを受ける器。マナと魔法と拾い物。体は脆い
    'wish_shrine': box_place(-1535, -4152, -1465, -3936, place(['max_mana'], ['spell_pct', 'max_mana'], ['max_hp', 'max_mana'],
                                                               ['int', 'spell_pct', 'max_mana', 'loot_bonus'], ['int', 'spell_pct', 'max_mana', 'loot_bonus', 'spell_cost_3', 'max_hp'], ['max_hp'])),
    # 盗賊の砦(盗賊の首領): 盗みと剣。守りは薄い
    'bandit_fort': box_place(-1896, -3352, -1800, -3188, place(['loot_bonus'], ['melee_pct', 'loot_bonus'], ['dex', 'def'],
                                                             ['str', 'dex', 'melee_pct', 'loot_bonus'], ['str', 'dex', 'melee_pct', 'loot_bonus', 'crit_damage', 'def'], ['def'])),
    # ---- 洞窟 10(EldaCaves.CALM と同じ置き場所・向き・左右。装飾品はここだけ)。主題の追加効果 6 つ
    'salt_grotto': cave_place(-2000, -3820, 270, 1, ['def', 'thorns', 'max_hp', 'reflection', 'mana_regen', 'walk_speed'], ['walk_speed']),
    'glass_cave': cave_place(-600, -3500, 90, -1, ['crit_damage', 'dex', 'exploding', 'str', 'agi', 'max_hp'], ['max_hp']),
    'gold_mine': cave_place(-950, -2870, 0, 1, ['loot_bonus', 'xp_bonus', 'str', 'def', 'xp_bonus', 'walk_speed'], ['walk_speed']),
    'bandit_hideout': cave_place(-2150, -3330, 270, -1, ['loot_bonus', 'dex', 'agi', 'crit_damage', 'loot_bonus', 'def'], ['def']),
    'qanat': cave_place(-1480, -3480, 0, 1, ['mana_regen', 'hp_regen', 'int', 'max_mana', 'spell_pct', 'str'], ['str']),
    'scorpion_nest': cave_place(-1800, -2900, 270, 1, ['poison', 'thorns', 'dex', 'agi', 'life_steal', 'max_mana'], ['max_mana']),
    'sand_tomb': cave_place(-1780, -3930, 90, -1, ['xp_bonus', 'int', 'spell_raw', 'max_mana', 'reflection', 'max_hp'], ['max_hp']),
    'bone_cave': cave_place(-1200, -3870, 90, 1, ['max_hp', 'def', 'str', 'hp_regen', 'melee_raw', 'agi'], ['agi']),
    'magma_rift': cave_place(-550, -3700, 90, -1, ['exploding', 'melee_pct', 'str', 'crit_damage', 'spell_pct', 'hp_regen'], ['hp_regen']),
    'ember_cave': cave_place(-1250, -2960, 0, -1, ['spell_pct', 'int', 'mana_steal', 'loot_bonus', 'spell_cost_2', 'def'], ['def']),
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
