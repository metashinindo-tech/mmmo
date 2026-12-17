"""グラシエ山脈の場所ごとの装備の落とし物の表(data/mmmo/rpg/drops/<場所>.json。担当 gameplay-glacier)。

依頼者の決定 2026-11-14(全地域に共通): 地域の場所(狩場・ダンジョン)ごとに中身が決まっていて、変わるのは値だけ。
- 1 つの品 = アイテム・レア度・追加効果の種類・マイナスになる種類が決まっている。行の数はレア度の行の数(ノーマル 0・アンコモン 1・レア 2・エピック 4・レジェンド 6)。
- 武器: どの場所・どのレア度にも武器 5 種(剣・槍・短剣・弓・杖)。同じ場所・同じレア度の武器 5 種は追加効果の中身が同じ。
- 防具: どの場所・どのレア度にも 4 部位(兜・鎧・脚・靴)(依頼者の指示 2026-11-14「防具の全ての場所で全部位が落ちる」)。
- 装飾品: 洞窟だけが落とす(依頼者の指示 2026-11-14。ノクトと同じ)。狩場とダンジョンには置かない。洞窟 10 はどのレア度にも武器 5 種・防具 4 部位・装飾品 3 部位。
- 追加効果の種類はその場所の敵と主題(氷と封印・硬貨の買い手)から選ぶ。エピックとレジェンドは 1 つをマイナス(短所)にした場所がある。
- レジェンドは全部の場所に置く。確率とレア度の出やすさは基準表のまま(loot/GearGen.dropAt)。
- 場所 = 狩場(WorldLayout.GLACIE_ZONES と同じ中心。半径は狩場 55 + 15、追ってきた敵も入る)と、ダンジョン 2(氷の砦・坑の町の奥の廃坑。部屋の全部を囲む円)。
読み込み(loot/DropTable)と落とす所(GearGen.dropAt)は gameplay-noct で作られ、main へ合流した後に効く。
使い方: python3 tools/gen_drops_glacie.py(書く前に表の決まりを検査する)
"""
import sys
sys.path.insert(0, __import__("os").path.dirname(__file__))
from affix_merge import merge  # 2026-11-15: スキルのマナ・反撃をまとめる
import json
import math
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
OUT = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg/drops')
BASELINE = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg/balance/baseline.json')

WEAPONS = ['sword', 'spear', 'dagger', 'bow', 'staff']
ARMORS = ['helm', 'armor', 'greaves', 'boots']
ACCESSORIES = ['ring', 'necklace', 'bracelet']
LINES = {'normal': 0, 'uncommon': 1, 'rare': 2, 'epic': 4, 'legend': 5}
ZONE_R = 55 + 15


def it(item, rarity, affixes=(), negative=()):
    e = dict(item='mmmo:' + item, rarity=rarity)
    if affixes: e['affixes'] = list(affixes)
    if negative: e['negative'] = list(negative)
    return e


def first(ids, n):
    """重なりを除いて先頭の n 個。"""
    out = list(dict.fromkeys(ids))
    assert len(out) >= n, ids
    return out[:n]


def place(unc, rare, rare_armor, epic, legend, neg=()):
    """1 つの場所の品。
    unc / rare / epic / legend = 武器の追加効果(同じレア度の武器 5 種は同じ中身)。
    rare_armor = 防具のレアの 2 つ(アンコモンはその先頭、エピックはそれに武器のエピックを足した先頭 4 つ、レジェンドは武器と同じ 6 つ)。
    neg = マイナスにする種類(その品の追加効果に入っている時だけ付ける)。装飾品は置かない(洞窟だけ)。"""
    gear = {'normal': ([], []), 'uncommon': (list(unc), list(rare_armor[:1])), 'rare': (list(rare), list(rare_armor)),
            'epic': (list(epic), first(list(rare_armor) + list(epic), 4)), 'legend': (list(legend), list(legend))}
    out = []
    for r in LINES:
        w_aff, a_aff = gear[r]
        out += [it(w, r, w_aff, [x for x in neg if x in w_aff]) for w in WEAPONS]
        out += [it(a, r, a_aff, [x for x in neg if x in a_aff]) for a in ARMORS]
    return out


def cave(ids, negative=()):
    """洞窟: 武器 5 種・防具 4 部位・装飾品 3 部位を、どのレア度にも。追加効果はその洞窟の主題の 6 つの先頭から、レア度の行の数だけ。"""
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
    return (cx, cz, r, cave(ids, negative))


# 場所: (中心 x, z, 半径, 品)。狩場の並びはレベル順(西 Lv30 → 北西 Lv40)
PLACES = {
    # 坑の町の東の斜面(霜牙狼・岩羊 = 群れと寒さに耐える): 力と粘り、足は重い
    'glacie_bergholm_slopes': (500, -3350, ZONE_R, place(['max_hp'], ['str', 'melee_pct'], ['max_hp', 'def'],
                                                         ['str', 'melee_pct', 'max_hp', 'walk_speed'],
                                                         ['str', 'melee_pct', 'max_hp', 'def', 'hp_regen', 'walk_speed'], ['walk_speed'])),
    # 西の尾根(霜牙狼・霜の精 = 冷気の魔力): 知と魔法とマナ、体は脆い
    'glacie_west_ridge': (300, -3100, ZONE_R, place(['mana_regen'], ['int', 'spell_pct'], ['max_mana', 'mana_regen'],
                                                    ['int', 'spell_pct', 'mana_regen', 'max_hp'],
                                                    ['int', 'spell_pct', 'mana_regen', 'max_mana', 'spell_cost_1', 'max_hp'], ['max_hp'])),
    # 氷湖の南の丘(霜の精・岩羊・霜牙狼 = 湖の静けさ): 回復と守り、身軽さを失う
    'glacie_lake_hills': (700, -2850, ZONE_R, place(['hp_regen'], ['hp_regen', 'def'], ['hp_regen', 'max_hp'],
                                                    ['hp_regen', 'def', 'max_hp', 'mana_regen'],
                                                    ['hp_regen', 'def', 'max_hp', 'mana_regen', 'xp_bonus', 'agi'], ['agi'])),
    # グラシオンの東の雪原(霜牙狼・雪豹・岩羊 = 速さと奇襲): 身軽さとクリティカル、守りは薄い
    'glacie_glacion_east': (1000, -3250, ZONE_R, place(['agi'], ['agi', 'crit_damage'], ['agi', 'walk_speed'],
                                                       ['agi', 'crit_damage', 'walk_speed', 'def'],
                                                       ['agi', 'crit_damage', 'walk_speed', 'dex', 'attack_speed', 'def'], ['def'])),
    # 峠道の雪原(鍵狩りの傭兵・霜牙狼 = 傭兵の稼ぎ): 器用さと拾い物と盗み、体は脆い
    'glacie_pass_fields': (1250, -3050, ZONE_R, place(['loot_bonus'], ['dex', 'xp_bonus'], ['dex', 'def'],
                                                      ['dex', 'xp_bonus', 'loot_bonus', 'melee_raw'],
                                                      ['dex', 'xp_bonus', 'loot_bonus', 'melee_raw', 'crit_damage', 'max_hp'], ['max_hp'])),
    # ヴァルメの北の荒れ地(霜の精・雪豹・傭兵 = 湯の荒れ地の霧): 魔法とマナの吸い取り、足は重い
    'glacie_valme_moor': (1400, -2900, ZONE_R, place(['mana_steal'], ['int', 'mana_steal'], ['max_mana', 'hp_regen'],
                                                     ['int', 'mana_steal', 'spell_raw', 'walk_speed'],
                                                     ['int', 'mana_steal', 'spell_raw', 'spell_cost_2', 'max_mana', 'walk_speed'], ['walk_speed'])),
    # 南の尾根(岩羊・雪豹・氷背の大猿 = 力と崩し): 一撃と爆発、身軽さを失う
    'glacie_south_ridge': (1500, -2650, ZONE_R, place(['melee_raw'], ['str', 'melee_raw'], ['def', 'max_hp'],
                                                      ['str', 'melee_raw', 'exploding', 'agi'],
                                                      ['str', 'melee_raw', 'exploding', 'melee_pct', 'max_hp', 'agi'], ['agi'])),
    # タルンの南の平地(傭兵・隊長 = 鎖の鉤と裂傷): 吸い取りと毒、守りは薄い
    'glacie_tarun_flats': (1550, -3100, ZONE_R, place(['life_steal'], ['dex', 'life_steal'], ['def', 'thorns'],
                                                      ['dex', 'life_steal', 'melee_pct', 'poison'],
                                                      ['dex', 'life_steal', 'melee_pct', 'poison', 'loot_bonus', 'def'], ['def'])),
    # フロスヴェイルの西の台地(雪豹・霜の精・大猿 = 鋭さ): クリティカルと速さ、体は脆い
    'glacie_frost_plateau': (1150, -3400, ZONE_R, place(['crit_damage'], ['crit_damage', 'agi'], ['agi', 'reflection'],
                                                        ['crit_damage', 'agi', 'dex', 'attack_speed'],
                                                        ['crit_damage', 'agi', 'dex', 'attack_speed', 'walk_speed', 'max_hp'], ['max_hp'])),
    # 北の台地(凍った鍵守り・霜の精・傭兵 = 封印の守り): 守りと返し、足は重い
    'glacie_north_plateau': (1400, -3650, ZONE_R, place(['def'], ['def', 'reflection'], ['def', 'reflection'],
                                                        ['def', 'reflection', 'max_hp', 'walk_speed'],
                                                        ['def', 'reflection', 'max_hp', 'thorns', 'hp_regen', 'walk_speed'], ['walk_speed'])),
    # イスホルの南の雪原(大猿・雪豹・霜牙狼 = 獣の群れ): 力と経験、知を失う
    'glacie_isholt_fields': (1300, -3800, ZONE_R, place(['xp_bonus'], ['str', 'xp_bonus'], ['max_hp', 'hp_regen'],
                                                        ['str', 'xp_bonus', 'max_hp', 'melee_pct'],
                                                        ['str', 'xp_bonus', 'max_hp', 'melee_pct', 'life_steal', 'int'], ['int'])),
    # 北西の鞍部(鍵守り・傭兵・隊長 = 封印と買い手の硬貨): 魔法と守りと拾い物、身軽さを失う
    'glacie_north_cols': (350, -3850, ZONE_R, place(['spell_pct'], ['int', 'spell_pct'], ['def', 'max_mana'],
                                                    ['int', 'spell_pct', 'def', 'loot_bonus'],
                                                    ['int', 'spell_pct', 'def', 'loot_bonus', 'spell_cost_3', 'agi'], ['agi'])),
    # 氷の砦(氷晶の飛竜・封印の番人): 守りと体力と回復、魔法を失う
    'ice_fortress': (695, -3750, 70, place(['max_hp'], ['def', 'max_hp'], ['def', 'hp_regen'],
                                           ['def', 'max_hp', 'hp_regen', 'str'],
                                           ['def', 'max_hp', 'hp_regen', 'reflection', 'str', 'spell_pct'], ['spell_pct'])),
    # 坑の町の奥の廃坑(買い手の傭兵・掘り起こされた古い獣・坑夫の道具): 力と爆発と拾い物、足は重い
    'bergholm_mine': (405, -3225, 80, place(['str'], ['str', 'exploding'], ['def', 'max_hp'],
                                       ['str', 'exploding', 'melee_raw', 'loot_bonus'],
                                       ['str', 'exploding', 'melee_raw', 'loot_bonus', 'def', 'walk_speed'], ['walk_speed'])),
    # 洞窟 10(EldaCaves.GLACIE と同じ置き場所・向き・左右。装飾品はここだけ)。主題の追加効果 6 つ
    'icicle_grotto': cave_place(210, -3320, 180, -1, ['agi', 'walk_speed', 'crit_damage', 'dex', 'max_hp', 'def'], ['def']),
    'frozen_lake': cave_place(600, -3170, 0, -1, ['max_mana', 'mana_regen', 'int', 'hp_regen', 'spell_pct', 'xp_bonus']),
    'hunter_hideout': cave_place(1020, -3050, 0, -1, ['loot_bonus', 'xp_bonus', 'dex', 'melee_raw', 'crit_damage', 'max_hp'], ['max_hp']),
    'hot_spring_cave': cave_place(1230, -2600, 90, -1, ['hp_regen', 'max_hp', 'mana_regen', 'def', 'life_steal', 'xp_bonus']),
    'frost_geode': cave_place(1440, -2510, 270, -1, ['int', 'spell_raw', 'spell_pct', 'max_mana', 'spell_cost_4', 'def'], ['def']),
    'leopard_den': cave_place(1740, -3380, 270, -1, ['agi', 'crit_damage', 'attack_speed', 'dex', 'walk_speed', 'max_hp'], ['max_hp']),
    'ice_tomb': cave_place(1650, -3590, 270, -1, ['def', 'reflection', 'max_hp', 'hp_regen', 'thorns', 'walk_speed'], ['walk_speed']),
    'frozen_mine': cave_place(1140, -3980, 0, -1, ['str', 'melee_raw', 'exploding', 'loot_bonus', 'def', 'agi'], ['agi']),
    'seal_shrine': cave_place(870, -3740, 180, -1, ['int', 'spell_pct', 'mana_regen', 'def', 'reflection', 'spell_cost_1']),
    'crevasse': cave_place(360, -3950, 0, -1, ['str', 'melee_pct', 'crit_damage', 'life_steal', 'max_hp', 'int'], ['int']),
}
CAVES = ('icicle_grotto', 'frozen_lake', 'hunter_hideout', 'hot_spring_cave', 'frost_geode', 'leopard_den', 'ice_tomb', 'frozen_mine', 'seal_shrine', 'crevasse')

# 氷の砦の部屋(world/FortressLayout.PLAN と同じ。x0, z0, x1, z1)。表の円はこれを全部囲む
FORTRESS_ROOMS = [(705 - 13, -3707 - 9, 705 + 13, -3707 + 9), (705 - 11, -3744 - 11, 705 + 11, -3744 + 11), (675 - 13, -3744 - 7, 675 + 13, -3744 + 7),
                  (675 - 13, -3772 - 13, 675 + 13, -3772 + 13), (711 - 17, -3774 - 17, 711 + 17, -3774 + 17), (711 - 4, -3800 - 4, 711 + 4, -3800 + 4)]


# 廃坑の部屋と竪坑(world/OldMineLayout.PLAN と同じ。x0, z0, x1, z1)
MINE_ROOMS = [(340 - 7, -3256 - 7, 340 + 7, -3256 + 7), (340 - 7, -3232 - 5, 340 + 7, -3232 + 5), (386 - 12, -3232 - 10, 386 + 12, -3232 + 10),
              (440 - 15, -3232 - 13, 440 + 15, -3232 + 13), (415 - 20, -3180 - 20, 415 + 20, -3180 + 20), (452 - 4, -3180 - 4, 452 + 4, -3180 + 4)]


def check():
    """表の決まり(GameTest NoctDropGameTests と同じ中身。DropTable が合流するまでの代わり)。"""
    base = json.load(open(BASELINE, encoding='utf-8'))

    def find(o):
        if isinstance(o, dict):
            if 'affix' in o and isinstance(o['affix'], dict) and 'ids' in o['affix']: return o['affix']
            for v in o.values():
                r = find(v)
                if r: return r
    aff = find(base)
    assert {k: aff['lines'][k] for k in LINES} == LINES, aff['lines']   # ミシックは表に出ない
    group = {**{w: 'weapon' for w in WEAPONS}, **{a: 'armor' for a in ARMORS}, **{c: 'accessory' for c in ACCESSORIES}}
    names = list(PLACES)
    for i, n in enumerate(names):
        x, z, r, entries = PLACES[n]
        for m in names[i + 1:]:
            ox, oz, orr, _ = PLACES[m]
            assert math.hypot(ox - x, oz - z) > r + orr, (n, m, '表が重なる')
        seen = set()
        for e in entries:
            item, rar = e['item'].split(':')[1], e['rarity']
            a, ng = e.get('affixes', []), e.get('negative', [])
            assert len(a) == LINES[rar], (n, item, rar, a)
            assert len(set(a)) == len(a), (n, item, rar, '同じ種類が 2 つ')
            for t in a: assert aff['ids'][t].get(group[item], 0) > 0, (n, item, t, '出ない種類')
            for t in ng: assert t in a and aff['ids'][t].get('negative'), (n, item, t, 'マイナスになれない種類')
            seen.add((item, rar))
        for rar in LINES:
            for w in WEAPONS + ARMORS + (ACCESSORIES if n in CAVES else []): assert (w, rar) in seen, (n, w, rar, '品が無い')
            same = {json.dumps([e.get('affixes', []), e.get('negative', [])]) for e in entries if e['rarity'] == rar and e['item'].split(':')[1] in WEAPONS}
            assert len(same) == 1, (n, rar, '武器 5 種の中身が違う')
    x, z, r, _ = PLACES['ice_fortress']
    for x0, z0, x1, z1 in FORTRESS_ROOMS:
        for px, pz in ((x0, z0), (x0, z1), (x1, z0), (x1, z1)): assert math.hypot(px - x, pz - z) <= r, ('氷の砦の部屋が表の外', px, pz)
    x, z, r, _ = PLACES['bergholm_mine']
    for i, (x0, z0, x1, z1) in enumerate(MINE_ROOMS):
        pts = [(x0, z0), (x0, z1), (x1, z0), (x1, z1)]
        if i in (0, 4): pts = [((x0 + x1) / 2 + (x1 - x0) / 2 * math.cos(a / 8 * math.pi), (z0 + z1) / 2 + (z1 - z0) / 2 * math.sin(a / 8 * math.pi)) for a in range(16)]
        for px, pz in pts: assert math.hypot(px - x, pz - z) <= r, ('廃坑の部屋が表の外', px, pz)
    for n, v in PLACES.items():
        if n in CAVES: continue
        for e in v[3]: assert e['item'].split(':')[1] not in ACCESSORIES, ('装飾品は洞窟だけ', e['item'])
    for n in CAVES: assert PLACES[n][2] < 70, (n, '洞窟の表の半径が狩場より大きい')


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
    for v in PLACES.values():
        merge(v[3])
    if any(not os.path.exists(os.path.join(OUT, n + '.json')) for n in PLACES):
        check()   # 新しく作る表がある時だけ(今ある表は keep_entries でそのまま。基準表の行の数が変わった後は、この生成元の行の数を直してから)
    os.makedirs(OUT, exist_ok=True)
    kept = {name: keep_entries(name, merge(v[3])) for name, v in PLACES.items()}   # 開く前に読む
    for name, (x, z, r, entries) in PLACES.items():
        with open(os.path.join(OUT, name + '.json'), 'w', encoding='utf-8') as f:
            json.dump(dict(x=x, z=z, radius=r, entries=kept[name]), f, indent=2)
            f.write('\n')
    print('drops', len(PLACES))


if __name__ == '__main__':
    main()
