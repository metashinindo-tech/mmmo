#!/usr/bin/env python3
"""パッシブスキル(通常 60・レア 20・隠れ 20)の JSON と文と、町の巻物屋・露天商の品を 1 か所から書く(依頼者の指示 2026-11-16)。

数値の物差し(docs/notes/p4-passive.md): 1 行 = 落とし物の付与 1 つの並の値(近接% 8%・スキル% 8%・移動 6%・体力 3%)。
通常 0.5〜1 行・レア 1〜1.5 行か通常に無い仕組み・隠れ 1.5〜2.5 行(条件が狭い)。与える傷の % はパッシブ全部で +30%、受ける傷は −20% まで
(playerclass ではなく passive/Passives の CUT_CAP)。数値は私の判断の初期値。

効き目の形(Passives が読む):
  stat   key = attack・spell・hp・mana・crit_chance・crit_damage・reduction・evasion・speed・mana_regen(職の能力値の伸びと同じ。attack などは倍率、crit_chance などは足し算)
  affix  key = 付与の名前(loot/AffixType の id)、値は付与と同じ単位
  hit    cond = 与える傷の条件、値 = 増える割合
  guard  cond = 受ける傷の条件、値 = 減る割合
  kill   key = mana・hp、値 = 倒した時に戻る割合(最大の)
  special key = undying(秒)・multicast(1 回の威力の割合。必ず 2 回)・magic_sword(杖の通常攻撃の割合)・shop_buy・shop_sell・gather・cooldown・gauge・parry_next
"""
import glob
import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')


def st(key, v):
    return dict(type='stat', key=key, value=v)


def af(key, v):
    return dict(type='affix', key=key, value=v)


def hit(cond, v):
    return dict(type='hit', key=cond, value=v)


def guard(cond, v):
    return dict(type='guard', key=cond, value=v)


def kill(key, v):
    return dict(type='kill', key=key, value=v)


def sp(key, v):
    return dict(type='special', key=key, value=v)


# 代償スキル(依頼者の決定 2026-11-16)の上乗せ。guard_free の負は「受ける傷が増える」。軽減は全部足して Passives.CUT_CAP まで
def hit_free(cond, v):
    return dict(type='hit_free', key=cond, value=v)


def guard_free(cond, v):
    return dict(type='guard_free', key=cond, value=v)


# ---- 通常 60(町の巻物屋。地域ごとに別の物。後の地域ほど少し強い)
# (名前, 地域, レベル, 効き目)。地域: riefe・elda・calm・glacie・noct
NORMAL = [
    # リーフェ(Lv1〜10)12
    ('剛腕', 'riefe', 3, [hit('normal', 0.04)]),
    ('集中', 'riefe', 3, [hit('skill', 0.04)]),
    ('頑健', 'riefe', 4, [st('hp', 0.03)]),
    ('健脚', 'riefe', 4, [st('speed', 0.03)]),
    ('魔力の泉', 'riefe', 5, [st('mana', 0.05)]),
    ('ガードの心得', 'riefe', 5, [guard('guarding', 0.08)]),
    ('自然治癒', 'riefe', 6, [af('hp_regen', 0.005)]),
    ('採集の心得', 'riefe', 6, [sp('gather', 0.15)]),
    ('見切り', 'riefe', 7, [st('crit_chance', 0.02)]),
    ('急所打ち', 'riefe', 8, [hit('full_target', 0.08)]),
    ('逃げ足', 'riefe', 8, [sp('dodge_speed', 0.15)]),   # 依頼者 2026-12-07「移動速度上げて」: ドッジの後 2 秒 +15%
    ('値切り', 'riefe', 9, [sp('shop_buy', 0.03)]),
    # エルダ(Lv10〜20)12
    ('痛打', 'elda', 11, [st('crit_damage', 0.15)]),   # 依頼者 2026-12-07「3 倍」
    ('追撃', 'elda', 12, [hit('status', 0.15)]),   # 依頼者 2026-12-07
    ('鉄壁', 'elda', 12, [guard('always', 0.03)]),
    ('身かわし', 'elda', 13, [st('evasion', 0.05)]),   # 依頼者 2026-12-07
    ('瞑想', 'elda', 13, [st('mana_regen', 0.10)]),
    ('剣術', 'elda', 14, [hit('weapon_sword', 0.06)]),
    ('短剣術', 'elda', 14, [hit('weapon_dagger', 0.06)]),
    ('槍術', 'elda', 15, [hit('weapon_spear', 0.06)]),
    ('弓術', 'elda', 15, [hit('weapon_bow', 0.06)]),
    ('杖術', 'elda', 16, [hit('weapon_staff', 0.06)]),
    ('目利き', 'elda', 17, [af('loot_bonus', 0.05)]),
    ('狩人の目', 'elda', 18, [hit('far', 0.10)]),   # 依頼者 2026-12-07
    # カルム(Lv20〜30)12
    ('とどめ', 'calm', 21, [hit('low_target', 0.10)]),
    ('立て直し', 'calm', 21, [guard('after_dodge', 0.15)]),
    ('節約', 'calm', 22, [af('spell_cost_1', 0.05)]),
    ('学び上手', 'calm', 23, [af('xp_bonus', 0.04)]),
    ('早詠み', 'calm', 24, [sp('cooldown', 0.10)]),   # 依頼者 2026-12-07
    ('奥義の心得', 'calm', 24, [sp('gauge', 0.08)]),
    ('背後取り', 'calm', 25, [hit('behind', 0.07)]),
    ('間合い', 'calm', 26, [hit('near', 0.06)]),
    ('砂の守り', 'calm', 26, [af('earth_defense', 0.08)]),
    ('陽炎の足', 'calm', 27, [st('speed', 0.04)]),
    ('吸い取り', 'calm', 28, [af('life_steal', 0.003)]),
    ('商いの目', 'calm', 29, [sp('shop_sell', 0.05)]),
    # グラシエ(Lv30〜40)12
    ('剛腕・改', 'glacie', 31, [hit('normal', 0.06)]),
    ('集中・改', 'glacie', 31, [hit('skill', 0.06)]),
    ('頑健・改', 'glacie', 32, [st('hp', 0.045)]),
    ('属性の知識', 'glacie', 33, [af('elemental_damage', 0.05)]),
    ('属性耐性', 'glacie', 33, [af('elemental_defense', 0.06)]),
    ('氷上の足', 'glacie', 34, [hit('airborne', 0.07)]),
    ('寒気耐性', 'glacie', 34, [af('water_defense', 0.10)]),
    ('一番槍', 'glacie', 35, [hit('full_target', 0.10)]),
    ('魔力の泉・改', 'glacie', 36, [st('mana', 0.07)]),
    ('受け流し', 'glacie', 37, [sp('parry_next', 0.15)]),
    ('仲間の背', 'glacie', 38, [guard('party', 0.05)]),
    ('狩りの勘', 'glacie', 39, [kill('hp', 0.02)]),
    # ノクト(Lv40〜50)12
    ('見切り・改', 'noct', 41, [st('crit_chance', 0.03)]),
    ('痛打・改', 'noct', 41, [st('crit_damage', 0.20)]),   # 依頼者 2026-12-07
    ('追撃・改', 'noct', 42, [hit('status', 0.10)]),
    ('鉄壁・改', 'noct', 43, [guard('always', 0.04)]),
    ('身かわし・改', 'noct', 43, [st('evasion', 0.03)]),
    ('瞑想・改', 'noct', 44, [st('mana_regen', 0.14)]),
    ('闇夜の眼', 'noct', 45, [hit('night', 0.07)]),
    ('沼の守り', 'noct', 45, [af('fire_defense', 0.10), af('water_defense', 0.05)]),
    ('とどめ・改', 'noct', 46, [hit('low_target', 0.13)]),
    ('神詠', 'noct', 47, [sp('cooldown', 0.30)]),   # 依頼者 2026-12-07: 早詠み・改 → 神詠・30%
    ('健脚・改', 'noct', 48, [st('speed', 0.045)]),
    ('魂の吸収', 'noct', 49, [kill('mana', 0.02)]),
    # きっかけで発動(依頼者の決定 2026-11-16)。地域の末尾に足す(前の街の割り当ては変えない)
    ('疾走の勢い', 'calm', 26, [sp('streak_speed', 0.20)]),
    ('魔力の反動', 'noct', 44, [sp('empty_regen', 5)]),
    ('癒し手の心得', 'glacie', 34, [sp('heal_gauge', 0.07)]),   # 依頼者 2026-12-07
    ('救いの手', 'riefe', 7, [sp('revive_guard', 4)]),   # 依頼者 2026-12-07
    # 地味にありがたい物(依頼者の指示 2026-11-17。特別な効き目は passive/Comforts)
    ('受け身', 'riefe', 2, [sp('fall', 0.5)]),
    ('一息', 'riefe', 3, [sp('rest', 0.01)]),
    ('拾い上手', 'riefe', 5, [sp('pickup', 3)]),
    ('泳ぎ上手', 'elda', 12, [sp('swim', 0.3), sp('breath', 1)]),
    ('手当て', 'elda', 13, [sp('rest_hp', 0.02)]),
    ('料理上手', 'elda', 15, [sp('meal_time', 0.25)]),
    ('深呼吸', 'calm', 22, [sp('rest_mana', 0.02)]),
    ('しぶとさ', 'calm', 24, [sp('status_resist', 0.25)]),
    ('身軽', 'calm', 26, [sp('dodge_mana', 0.10)]),
    ('夜目', 'glacie', 32, [sp('night_eye', 1)]),
    ('木陰の休息', 'glacie', 34, [sp('rest_still', 0.025)]),
    ('物持ち', 'glacie', 36, [sp('wear', 0.50)]),   # 依頼者 2026-12-07
    ('採集の手際', 'noct', 42, [sp('gather_star', 0.05)]),
    ('盾の手入れ', 'noct', 44, [sp('guard_mana', 0.10)]),
    # ジョブと相性のいい物(依頼者の指示 2026-11-17。誰でも付けられる。数値は案の時のまま)
    ('盾の心得', 'riefe', 6, [sp('guard_mana_back', 0.05)]),
    ('剛体', 'riefe', 8, [guard('attacking', 0.15)]),
    ('鷹の目', 'elda', 13, [sp('far_crit', 0.10)]),
    ('速射', 'elda', 15, [sp('quick_draw', 0.20)]),
    ('慈愛', 'elda', 16, [sp('heal_bonus', 0.30)]),   # 依頼者 2026-12-07
    ('影走り', 'elda', 18, [sp('dodge_speed', 0.30)]),
    ('魔力の器', 'calm', 22, [st('mana', 0.15)]),
    ('癒し手の余裕', 'calm', 23, [sp('heal_mana', 0.05)]),   # 依頼者 2026-12-07
    ('獲物の弱み', 'calm', 25, [sp('prey_crit', 0.15), hit_free('always', -0.075)]),
    ('呪印', 'calm', 27, [sp('status_damage', 0.20), st('crit_damage', -0.10)]),
    ('挑発の極意', 'glacie', 31, [guard('taunting', 0.20)]),
    ('天撃', 'glacie', 33, [hit('falling', 0.20), st('crit_damage', -0.10)]),
    ('急所狙い', 'glacie', 35, [st('crit_damage', 0.25)]),
    ('連撃の極意', 'glacie', 37, [sp('dual_cap', 2)]),
    ('呪いの糧', 'glacie', 38, [sp('status_kill_hp', 0.05)]),
    ('守護者', 'noct', 41, [sp('guardian', 0.05)]),
    ('重装の誇り', 'noct', 43, [hit('defense', 0.20)]),   # 依頼者 2026-12-07
    ('聖なる刃', 'noct', 45, [hit('undead', 0.25), st('crit_damage', -0.125)]),
    ('魔力還流', 'noct', 46, [sp('skill_refund', 0.10)]),
    ('秘術の極み', 'noct', 47, [af('elemental_damage', 0.10)]),
    ('首狩の刃', 'noct', 48, [sp('elite_crit_damage', 0.20)]),
    # 依頼者の指示 2026-11-19: 背後攻撃の傷 +50%(覚え方は通常 = 巻物屋。依頼者の選択)。数値は依頼者の指定(物差しの +30% より上)。
    # 置き場所はグラシエの Lv35(裂け目刺しの本と同じ地域。私の判断の初期値)
    ('背撃の極意', 'glacie', 35, [hit('behind', 0.50), st('crit_damage', -0.25)]),
    ('掘り出し上手', 'calm', 28, [sp('gather_rare', 1.0)]),   # 依頼者 2026-12-07「レアな採集の入手率 2 倍」: 必ずは出ない物の確率 +100%(通常・街で売る。地域とレベルは私の判断)
    # 依頼者 2026-12-07(案から選んだ物。地域・レベル・売る店は私の判断): 二度取り・素材の勘・背水(背水は −10%: 死線より弱く。依頼者の選択)
    ('二度取り', 'riefe', 7, [sp('gather_double', 0.20)]),
    ('素材の勘', 'riefe', 8, [sp('gather_sense', 32)]),
    ('背水', 'riefe', 9, [guard('low_self30', 0.10)]),
]

# ---- レア 20(露天商。一点もの。値段は通常の 5 倍)
RARE = [
    ('吸魂', 'calm', 22, [kill('mana', 0.03)]),
    ('不屈の心', 'elda', 15, [sp('undying', 180)]),
    ('連鎖', 'glacie', 33, [hit('chain', 0.02)]),
    ('反撃の構え', 'calm', 25, [sp('parry_next', 0.30), st('crit_damage', -0.15)]),
    ('疾風', 'elda', 14, [hit('after_dodge', 0.08), st('speed', 0.04)]),
    ('吸血の牙', 'noct', 44, [af('life_steal', 0.006)]),
    ('魔法剣', 'noct', 42, [sp('magic_sword', 0.20), st('hp', -0.20), st('crit_damage', -0.10)]),   # 杖の通常攻撃 +20%・最大HP −20%(依頼者の決定 2026-11-25。前は 魔力 × 10%)
    ('守護の誓い', 'glacie', 35, [guard('party', 0.06), hit('party', 0.04)]),
    ('商才', 'riefe', 8, [sp('shop_buy', 0.05), sp('shop_sell', 0.10)]),
    ('多重詠唱', 'noct', 46, [sp('multicast', 0.60), st('crit_damage', -0.30)]),
    ('戦鬼', 'calm', 28, [hit('low_self', 0.12)]),
    ('鉄の肌', 'glacie', 37, [st('reduction', 0.04)]),
    ('天眼', 'glacie', 36, [st('crit_chance', 0.04), st('crit_damage', 0.05)]),
    ('猛攻', 'noct', 48, [hit('always', 0.06)]),
    ('大地の恩恵', 'calm', 24, [st('hp', 0.06), guard('boss', 0.04)]),
    ('風読み', 'elda', 17, [hit('far', 0.10)]),
    ('毒手', 'elda', 18, [af('poison', 0.30)]),
    ('奥義の極み', 'calm', 29, [sp('gauge', 0.15)]),
    ('魔力循環', 'glacie', 39, [af('mana_steal', 0.01), st('mana_regen', 0.10)]),
    ('幸運', 'riefe', 6, [af('loot_bonus', 0.10), af('xp_bonus', 0.05)]),
    # 代償スキル(依頼者の決定 2026-11-16)
    ('魔力の盾', 'glacie', 38, [sp('mana_shield', 0.30), st('mana_regen', -0.30)]),
    ('捨て身', 'calm', 27, [hit_free('always', 0.10), guard_free('always', -0.15)]),
    ('硝子の大砲', 'noct', 47, [st('hp', -0.40), hit_free('skill', 0.25), st('crit_damage', -0.125)]),
    ('鈍重の盾', 'elda', 16, [st('speed', -0.15), guard_free('always', 0.15)]),
    ('聖職者の誓い', 'glacie', 36, [hit_free('always', -0.30), sp('cleric', 0.50)]),
    # きっかけで発動(依頼者の決定 2026-11-16)
    ('死神の手', 'elda', 19, [sp('crit_kill_reset', 15)]),
    # 防振りから(依頼者の決定 2026-11-17)。剣舞 = ドッジで攻撃を避けた 5 秒の間、続けるほど与える傷が増え(1 回 +5%・8 回まで)、受けると半分。器用貧乏 = スキルのマナ −35%・スキルの傷 −20%
    ('剣舞', 'calm', 27, [sp('sword_dance', 0.05)]),
    ('器用貧乏', 'riefe', 9, [sp('skill_mana', 0.35), hit_free('skill', -0.20)]),
]

# ---- 隠れ 20(条件は非公開。覚えたら知らせる。奇行と同じ枠)。(名前, 数える物, 数, 効き目)
# 数える物: kill_<条件>(倒した時)・dodge・parry・guard_hit・skill_lowmana・skill_lowhp・craft_star3・hurt_low
HIDDEN = [
    ('完全ドッジ', 'dodge', 500, [hit('after_dodge', 0.20), st('crit_damage', -0.10)]),
    ('鉄の意志', 'guard_hit', 1000, [guard('guarding', 0.15)]),
    ('一撃必殺', 'kill_oneshot', 50, [hit('full_target', 0.25), st('crit_damage', -0.125)]),
    ('天駆け', 'kill_airborne', 200, [hit('airborne', 0.15)]),
    ('無傷の勝利', 'kill_boss_full', 3, [hit('full_self', 0.10)]),
    ('死線', 'hurt_low', 100, [guard('low_self', 0.20)]),
    ('職人魂', 'craft_star3', 20, [st('hp', 0.04), hit('crafted', 0.08)]),
    ('宵闇の眼', 'kill_underground', 500, [hit('underground', 0.15)]),
    ('魔力暴走', 'skill_lowmana', 200, [hit('low_mana', 0.15)]),
    ('群れ狩り', 'kill_surrounded', 100, [guard('surrounded', 0.02)]),
    ('狙撃', 'kill_far', 300, [hit('far', 0.15)]),
    ('影の歩み', 'kill_behind', 300, [hit('behind', 0.15)]),
    ('剣聖', 'kill_weapon_sword', 2000, [hit('weapon_sword', 0.12)]),
    ('短剣の鬼', 'kill_weapon_dagger', 2000, [hit('weapon_dagger', 0.12)]),
    ('槍の極み', 'kill_weapon_spear', 2000, [hit('weapon_spear', 0.12)]),
    ('弓の極み', 'kill_weapon_bow', 2000, [hit('weapon_bow', 0.12)]),
    ('杖の極み', 'kill_weapon_staff', 2000, [hit('weapon_staff', 0.12)]),
    ('受けの達人', 'parry', 300, [sp('parry_next', 0.40), st('crit_damage', -0.20)]),
    ('毒の主', 'kill_status', 500, [hit('status', 0.18)]),
    ('首狩り', 'kill_elite', 200, [hit('elite', 0.15), hit('boss', 0.05)]),
    # 代償スキル(依頼者の決定 2026-11-16)
    ('血の詠唱', 'skill_lowhp', 200, [sp('blood', 0.005), st('mana_regen', -0.80)]),
    ('戦狂', 'kill_lowself', 300,   # 名前 狂戦士 → 戦狂(依頼者 2026-12-08)
     [sp('no_guard', 1), hit_free('missing_hp', 0.30), st('crit_damage', -0.15)]),
    ('一点集中', 'kill_skill', 1000, [sp('focus', 2), hit_free('skill', 0.35), sp('cooldown', 0.20), st('crit_damage', -0.175)]),
    # 依頼者の指示 2026-11-17「HPが一割の時三割までの回復速度が大幅に上がる」(隠れ。条件は死線と同じ数え方で 3 倍。passive/Comforts)
    ('不死鳥', 'hurt_low', 300, [sp('phoenix', 0.05)]),
]

REGION_ORDER = ['riefe', 'elda', 'calm', 'glacie', 'noct']


def pid(tier, k):
    return '%s_%02d' % (tier, k + 1)


def pct(v):
    return ('%.1f' % (v * 100)).rstrip('0').rstrip('.') + '%'


STAT_NAME = {'attack': '攻撃力', 'spell': '魔力', 'hp': '最大HP', 'mana': '最大マナ', 'crit_chance': 'クリティカル率', 'crit_damage': 'クリティカル倍率',
             'reduction': '軽減', 'evasion': '回避率', 'speed': '移動速度', 'mana_regen': 'マナ回復'}
AFFIX_NAME = {'hp_regen': '体力回復', 'loot_bonus': '落とし物', 'xp_bonus': '経験値', 'spell_cost_1': 'スキルのマナ', 'life_steal': '体力吸収',
              'mana_steal': 'マナ吸収', 'poison': '毒', 'elemental_damage': '属性の傷', 'elemental_defense': '属性耐性',
              'earth_defense': '土属性耐性', 'water_defense': '水属性耐性', 'fire_defense': '火属性耐性'}   # 2026-12-08: 用語の統一に揃えた
HIT_COND = {'always': 'いつも', 'normal': '通常攻撃', 'skill': 'スキル', 'status': '状態異常の敵へ', 'low_target': '体力 3 割以下の敵へ',
            'full_target': '体力満タンの敵へ', 'far': '15 マス以上の敵へ', 'near': '4 マス以内の敵へ', 'behind': '背後から', 'airborne': '空中から',
            'low_self': '自分の体力 3 割以下の時', 'full_self': '自分の体力満タンの時', 'night': '夜', 'underground': '地下(高さ 0 以下)で',
            'after_dodge': 'ドッジの後 2 秒', 'party': '組んだ仲間が 8 マス以内の時', 'low_mana': 'マナ 2 割以下の時', 'boss': 'ボスへ', 'elite': '精鋭へ',
            'chain': '同じ敵へ続けて当てるたび(5 回まで・2 秒で消える)', 'crafted': '作った武器で',
            'falling': '落ちながら(落ちた高さに応じて。8 マスで最大)',             'undead': '亡者(屍・霊)へ',
            'weapon_sword': '剣で', 'weapon_dagger': '短剣で', 'weapon_spear': '槍で', 'weapon_bow': '弓で', 'weapon_staff': '杖で'}
GUARD_COND = {'always': 'いつも', 'low_self30': '体力 3 割以下の時', 'guarding': 'ガード中', 'after_dodge': 'ドッジの後 1 秒', 'low_self': '体力 2 割以下の時', 'party': '組んだ仲間が 8 マス以内の時',
              'surrounded': '近くの敵 1 体ごと(5 体まで)', 'boss': 'ボスから', 'attacking': '攻撃している間(当ててから 1 秒)', 'taunting': '挑発している間'}
SPECIAL = {'undying': '倒れる傷を 1 度だけ体力 1 で耐える(%s 秒に 1 回)', 'multicast': 'スキルが威力 %s で 2 回出る(奥義は別。マナとクールタイムは 1 回分)',
           'magic_sword': '杖での通常攻撃 +%s', 'shop_buy': '店の買値 −%s', 'shop_sell': '売値 +%s', 'gather': '採集の量 +%s',
           'cooldown': 'スキルのクールタイム −%s', 'gauge': '奥義のゲージの溜まり +%s', 'parry_next': 'パリィの後の 1 撃 +%s'}


def text(e):
    t, k, v = e['type'], e['key'], e['value']
    if t == 'stat' and k == 'reduction':   # 受ける傷の表現を揃える(依頼者 2026-12-08)
        return '受ける傷 %s%s' % ('−' if v >= 0 else '+', pct(abs(v)))
    if t == 'stat':
        return '%s %s%s' % (STAT_NAME[k], '+' if v >= 0 else '−', pct(abs(v)))
    if t == 'hit_free':
        return ('体力が減るほど 与える傷が増える(最大 +%s)' % pct(v)) if k == 'missing_hp' else '%s 与える傷 %s%s' % (HIT_COND[k], '+' if v >= 0 else '−', pct(abs(v)))
    if t == 'guard_free':
        return '%s 受ける傷 %s%s' % (GUARD_COND[k], '−' if v >= 0 else '+', pct(abs(v)))
    if t == 'special' and k == 'blood':
        return 'マナが足りない分を体力で払う(1 マナ = 最大HPの %s)' % pct(v)
    if t == 'special' and k == 'mana_shield':
        return '受ける傷の %s をマナで受ける' % pct(v)
    if t == 'special' and k == 'no_guard':
        return 'ガードできない'
    if t == 'special' and k in SPECIAL_INT:
        return SPECIAL_INT[k] % int(v)
    if t == 'special' and k in COMFORT:
        return COMFORT[k](v)
    if t == 'special' and k == 'focus':
        return 'スキルの枠を %d つしか使えない' % int(v)
    if t == 'affix':
        return '%s +%s' % (AFFIX_NAME[k], pct(v) if k != 'poison' else pct(v))
    if t == 'hit' and k == 'defense':
        return '防御の能力値の %s を 筋力として 攻撃力に足す' % pct(v)
    if t == 'hit':
        return '%s 与える傷 +%s' % (HIT_COND[k], pct(v))
    if t == 'guard':
        return '%s 受ける傷 −%s' % (GUARD_COND[k], pct(v))
    if t == 'kill':
        return '倒すたび%s %s 回復' % ('マナ' if k == 'mana' else '体力', pct(v))
    if t == 'special':
        return SPECIAL[k] % (str(int(v)) if k == 'undying' else pct(v))
    raise ValueError(e)


SPECIAL_INT = {'empty_regen': 'マナが空になると 5 秒間 マナ回復 %d00%% (30 秒に 1 回)', 'revive_guard': '倒れた仲間を起こすと 2 人とも %d 秒 無敵',
               'crit_kill_reset': 'クリティカルで倒すと スキルのクールタイムが全部終わる(%d 秒に 1 回)'}
SPECIAL.update({'streak_speed': '3 体続けて倒すと 20 秒間 移動速度 +%s', 'heal_gauge': '仲間を回復すると 奥義のゲージ +%s',
                'cleric': '回復とバフのスキル +%s(回復の量・バフの長さ)・届く距離 200%%',
                'sword_dance': 'ドッジで攻撃を避けると 5 秒間 与える傷 +%s。5 秒以内にまた避けると続き、重なる(8 回まで)。傷を受けると半分',
                'skill_mana': 'スキルのマナ −%s'})

# 地味にありがたい物(2026-11-17。passive/Comforts)
COMFORT = {
    'fall': lambda v: '落ちた時の傷 −%s' % pct(v),
    'rest': lambda v: '戦っていない間(5 秒)、体力とマナが毎秒 %s 回復' % pct(v),
    'rest_hp': lambda v: '戦っていない間(5 秒)、体力が毎秒 %s 回復' % pct(v),
    'rest_mana': lambda v: '戦っていない間(5 秒)、マナが毎秒 %s 回復' % pct(v),
    'rest_still': lambda v: '戦っておらず止まっている間、体力とマナが毎秒 %s 回復' % pct(v),
    'pickup': lambda v: '落とし物を %d マス先から引き寄せる' % int(v),
    'swim': lambda v: '水の中の速さ +%s' % pct(v),
    'breath': lambda v: '息が続く時間 200%',
    'night_eye': lambda v: '暗い所で目が利く(暗いと暗視)',
    'meal_time': lambda v: '料理の効き目の長さ +%s' % pct(v),
    'status_resist': lambda v: '毒・燃焼・凍結・感電・出血・スタンの長さ −%s' % pct(v),
    'wear': lambda v: '装備の耐久の減り −%s' % pct(v),
    'gather_star': lambda v: '採集で★1 の素材が %s で★2 になる' % pct(v),
    'gather_double': lambda v: '採集で %s の確率で 1 つ多く取れる' % pct(v),
    'gather_sense': lambda v: '%d マス以内の採集ポイントがミニマップに出る' % v,
    'gather_rare': lambda v: '採集で珍しい物(必ずは出ない物)の出る確率 +%s' % pct(v),
    'dodge_mana': lambda v: 'ドッジのマナ −%s' % pct(v),
    'guard_mana': lambda v: 'ガードのマナ −%s' % pct(v),
    'guard_mana_back': lambda v: 'ガードで受けると マナが %s 戻る' % pct(v),
    'far_crit': lambda v: '15 マス以上の敵へ クリティカル率 +%s' % pct(v),
    'quick_draw': lambda v: '弓の溜めが満ちるまでの時間 −%s' % pct(v),
    'heal_bonus': lambda v: '回復のスキルの量 +%s' % pct(v),
    'dodge_speed': lambda v: 'ドッジの後 2 秒 移動速度 +%s' % pct(v),
    'heal_mana': lambda v: '仲間を回復すると マナが %s 戻る' % pct(v),
    'prey_crit': lambda v: '印か状態異常の付いた敵へ クリティカル率 +%s' % pct(v),
    'status_damage': lambda v: '状態異常(毒・燃焼・出血)の傷 +%s' % pct(v),
    'dual_cap': lambda v: '双剣士の攻撃速度の重ねの上限 +%d' % int(v),
    'status_kill_hp': lambda v: '状態異常の敵を倒すと 体力 %s 回復' % pct(v),
    'guardian': lambda v: '8 マス以内の仲間の受ける傷 −%s' % pct(v),
    'skill_refund': lambda v: 'スキルに払ったマナの %s が戻る' % pct(v),
    'elite_crit_damage': lambda v: '精鋭とボスへ クリティカル倍率 +%s' % pct(v),
    'phoenix': lambda v: '体力が 1 割を切ると、3 割に戻るまで 体力が毎秒 %s 回復' % pct(v),
}

NEED_TEXT = {}


def dump(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)
        f.write('\n')


def towns():
    """巻物屋のある町 → (地域, 巻物屋の値段のレベル)。地域はレベルから(1〜10 リーフェ … 40〜 ノクト)。"""
    out = {}
    for f in sorted(glob.glob(os.path.join(RPG, 'shops', '*_scroll.json'))):
        name = os.path.basename(f)[:-len('_scroll.json')]
        lv = max(i.get('level', 1) for i in json.load(open(f, encoding='utf-8'))['items'] if i.get('item') != 'mmmo:passive_book')   # 自分で足した書は数えない
        region = 'riefe' if lv <= 10 else 'elda' if lv < 20 else 'calm' if lv < 30 else 'glacie' if lv < 40 else 'noct'
        out[name] = (region, lv)
    return out


def town_spots():
    """巻物屋の主の居場所(露天商の場所の候補)。地域 → [(x, z)]。"""
    tw = towns()
    spots = {}
    for f in glob.glob(os.path.join(RPG, 'dialogues', '*.json')):
        t = open(f, encoding='utf-8').read()
        for name, (region, _) in tw.items():
            if '"shop:%s_scroll"' % name in t or '__%s"' % name in t:   # 巻物屋の品は町の雑貨へ移した(gen_town_general)
                npc = os.path.join(RPG, 'npcs', os.path.basename(f))
                if os.path.exists(npc):
                    n = json.load(open(npc, encoding='utf-8'))
                    spots.setdefault(region, []).append((n['x'] + 6, n['z'] + 6))
    return {k: sorted(v) for k, v in spots.items()}


# レアはサブクエでも貰える(依頼者の指示 2026-11-16)。同じ地域のサブクエのうち、レベルが一番近い物を 1 つずつ(隠し依頼・レシピの依頼は除く)。
REGION_LEVEL = {'riefe': (1, 9), 'elda': (10, 19), 'calm': (20, 29), 'glacie': (30, 39), 'noct': (40, 49)}


def rare_quests():
    subs = []
    for f in sorted(glob.glob(os.path.join(RPG, 'quests', '*.json'))):
        d = json.load(open(f, encoding='utf-8'))
        q = os.path.basename(f)[:-5]
        if d.get('chapter', 0) == -1 and not q.startswith(('secret_', 'recipe_', 'fish_')):   # 釣りの依頼は任意の MOD(2026-11-17)
            subs.append((d['level'], q))
    used, out = set(), {}
    # 今のファイルの依頼が使えるなら残す(後から足した依頼で割り当てが動かないように。2026-12-08)
    sub_level = {q: l for l, q in subs}
    for k, (name, region, level, eff) in enumerate(RARE):
        f = os.path.join(RPG, 'passives', pid('rare', k) + '.json')
        q = json.load(open(f, encoding='utf-8')).get('quest') if os.path.exists(f) else None
        lo, hi = REGION_LEVEL[region]
        if q in sub_level and lo <= sub_level[q] <= hi and q not in used:
            used.add(q)
            out[k] = q
    for k, (name, region, level, eff) in enumerate(RARE):
        if k in out:
            continue
        lo, hi = REGION_LEVEL[region]
        cand = [(abs(l - level), q) for l, q in subs if lo <= l <= hi and q not in used]
        q = min(cand)[1]
        used.add(q)
        out[k] = q
    return out


def main():
    lang = json.load(open(LANG, encoding='utf-8'))
    quests = rare_quests()   # 今のファイルを読むので、消す前に
    old_keys = [k for k in lang if k.startswith('passive.mmmo.')]
    for f in glob.glob(os.path.join(RPG, 'passives', '*.json')):
        os.remove(f)
    ids = {'normal': [], 'rare': [], 'hidden': []}
    for tier, rows in (('normal', NORMAL), ('rare', RARE)):
        for k, (name, region, level, eff) in enumerate(rows):
            i = pid(tier, k)
            ids[tier].append((i, region, level))
            obj = dict(tier=tier, level=level, effects=eff)
            if tier == 'rare':
                obj['quest'] = quests[k]
            dump(os.path.join(RPG, 'passives', i + '.json'), obj)
            lang['passive.mmmo.' + i] = name
            lang['passive.mmmo.%s.desc' % i] = '・'.join(text(e) for e in eff)
    for k, (name, counter, need, eff) in enumerate(HIDDEN):
        i = pid('hidden', k)
        ids['hidden'].append((i, '', 1))
        dump(os.path.join(RPG, 'passives', i + '.json'), dict(tier='hidden', level=1, effects=eff, counter=counter, need=need))
        lang['passive.mmmo.' + i] = name
        lang['passive.mmmo.%s.desc' % i] = '・'.join(text(e) for e in eff)
    # 言語: 元の場所で書き直した。もう無いパッシブの文だけ消す(2026-12-08)
    made = {'passive.mmmo.' + i for tier in ids.values() for i, *_ in tier} | {'passive.mmmo.%s.desc' % i for tier in ids.values() for i, *_ in tier}
    for k in old_keys:
        if k not in made:
            del lang[k]
    # 町の巻物屋: 地域の町へ、その地域の通常スキルを順に配る(町ごとに別の物)
    tw = towns()
    by_region = {r: [n for n, (rr, _) in sorted(tw.items(), key=lambda x: (x[1][1], x[0])) if rr == r] for r in REGION_ORDER}
    sold = {}
    for r in REGION_ORDER:
        skills = [x for x in ids['normal'] if x[1] == r]
        names = by_region[r]
        for k, (i, _, level) in enumerate(skills):
            sold.setdefault(names[k % len(names)], []).append((i, level))
    for name in tw:
        f = os.path.join(RPG, 'shops', name + '_scroll.json')
        d = json.load(open(f, encoding='utf-8'))
        # 前に配った書が有る町はそのまま(後から足した通常は町の雑貨の方で配る: gen_town_general。2026-12-08: 生成元のずれ)
        normal = {i: level for i, _, level in ids['normal']}
        prev = [e for e in d['items'] if e.get('item') == 'mmmo:passive_book' and e.get('skill') in normal]
        d['items'] = [e for e in d['items'] if e.get('item') != 'mmmo:passive_book']
        if prev:
            d['items'] += [dict(item='mmmo:passive_book', level=normal[e['skill']], skill=e['skill']) for e in prev]
        for i, level in ([] if prev else sold.get(name, [])):
            d['items'].append(dict(item='mmmo:passive_book', level=level, skill=i))
        dump(f, d)
    # 露天商: レアを地域の露天商へ(リーフェ・エルダは今の物に足す。カルム・グラシエ・ノクトは新しく巻物屋の町を巡る)
    spots = town_spots()
    for r in REGION_ORDER:
        f = os.path.join(RPG, 'peddlers', r + '.json')
        d = json.load(open(f, encoding='utf-8')) if os.path.exists(f) else dict(spots=[dict(x=x, z=z) for x, z in spots.get(r, [])], count=4, items=[])
        old = d['items']
        at = next((k for k, e in enumerate(old) if e['goods'].get('item') == 'mmmo:passive_book'), len(old))   # 書の並びは元の場所へ(2026-12-08)
        before = [e for e in old[:at] if e['goods'].get('item') != 'mmmo:passive_book']
        after = [e for e in old[at:] if e['goods'].get('item') != 'mmmo:passive_book']
        books = [dict(goods=dict(item='mmmo:passive_book', level=level, skill=i), weight=1) for i, rr, level in ids['rare'] if rr == r]   # 値段はレアの倍率(Passives.RARE_PRICE)
        d['items'] = before + books + after
        dump(f, d)
    # 画面と本の文
    lang.update({
        'item.mmmo.passive_book': 'パッシブの書',
        'item.mmmo.passive_book.named': 'パッシブの書: %s',
        'item.mmmo.passive_book.desc': '使うとパッシブを覚える(付けるのはメニューのスキルの頁の「パッシブ」)',
        'mmmo.passive.learned': 'パッシブ「%s」を覚えた',
        'mmmo.passive.already': 'もう覚えている',
        'mmmo.passive.hidden_learned': '秘伝「%s」を覚えた',
        'mmmo.passive.title': 'パッシブ',
        'mmmo.passive.tier.normal': '通常',
        'mmmo.passive.tier.rare': 'レア',
        'mmmo.passive.tier.hidden': '秘伝',   # 隠れスキルと奇行の枠(依頼者の決定 2026-11-16)
        'mmmo.passive.back': '戻る',
        'mmmo.passive.slots': '%s の枠 %s / %s',
        'mmmo.passive.empty': '空き',
        'mmmo.passive.unknown': '???',
        'mmmo.passive.full': '枠がいっぱい',
        'mmmo.passive.open': 'パッシブ',
        'commands.mmmo.passive.result': '%s: %s',
        'commands.mmmo.passive.cleared': 'パッシブを全部消した',
        'commands.mmmo.passive.list': '覚えた %s 種・付けた: %s',
        'commands.mmmo.passive.info': '%s [%s] %s',
        'commands.mmmo.passive.how_quest': '貰えるサブクエ: %s',
        'commands.mmmo.passive.how_count': '覚える数: %s %s / %s',
        'commands.mmmo.passive.counted': '%s: %s',
        'commands.mmmo.passive.state': '体力 %s・マナ %s・奥義 %s・クールタイム秒 %s・速さ %s・マナ回復 %s・勢い %s・反動 %s・無敵 %s',
        'commands.mmmo.passive.on': 'あり',
        'commands.mmmo.passive.off': 'なし',
        'commands.mmmo.hp': '体力 %s / %s',
        'commands.mmmo.mana': 'マナ %s / %s',
        'commands.mmmo.cooldown': 'スキルのクールタイムを消した',
        'commands.mmmo.gauge': '奥義のゲージ %s',
        'mmmo.passive.quest_reward': '依頼の報酬: パッシブの書「%s」を手に入れた',
        'mmmo.passive.hint': '覚えた物を押すと付ける・付けた物を押すと外す',
    })
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('passives', sum(len(v) for v in ids.values()), 'towns', len(sold), 'spots', {k: len(v) for k, v in spots.items()})


if __name__ == '__main__':
    main()
    # 巻物屋の品(転移の巻物とパッシブの書)を町の雑貨へ(依頼者の指示 2026-11-17)
    import gen_town_general
    gen_town_general.main()
