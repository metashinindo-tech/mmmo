"""上級職 10 職の中身(依頼者の決定 2026-11-14: 10 職のまま、固有スキル 2 つ・奥義の差し替え・能力値の伸び方・職の特性 1 つ、
転職はレベル 30 + 職ごとの試練の依頼)を 1 か所から書く。python3 tools/gen_jobs.py

書く物:
  data/mmmo/rpg/jobs/<職>.json        基本職・就けるレベル・試練・スキル 2 つ・奥義・能力値(割合)・特性
  data/mmmo/rpg/skills/<スキル>.json  職のスキルと奥義(動きは職ごとの専用: tools/gen_job_motions.py)
  data/mmmo/rpg/quests/trial_<職>.json  転職の試練(報告はギルドの受付リナ。今はエルダの強い敵と素材。地域が揃ったら差し替える)
  dialogues/rina.json                 「上級職について」の頁(試練を受ける・報告して就く・別の職に変える)を足す(何度書いても同じ)
  assets/mmmo/lang/ja_jp.json         職の説明・特性・スキル・依頼・会話の文
特性の中身は playerclass/JobTraits、能力値は Progression.applyStats(JobDef.stats)。数値は私の判断の初期値。
"""
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')
S = 'biped/skill/'

# 職 → (基本職, 説明, 能力値, 特性(名, 説明), スキル 2 つ, 奥義, 試練(説明, 目標))
# 能力値の名前: attack・spell・hp・mana・crit_chance・crit_damage・reduction・evasion・speed・mana_regen(割合。マイナスあり)
JOBS = {
    'paladin': ('knight', '光で仲間を守り癒やす騎士。魔力と体力が伸び、攻撃は少し落ちる。',
                {'hp': 0.10, 'spell': 0.15, 'attack': -0.05},
                ('戦う癒し手', '与えた傷の 10% で、近く(8 ブロック)の一番弱っている仲間(自分を含む)を回復する。'),
                ['paladin_smite', 'paladin_mend', 'paladin_judge'], 'paladin_consecrate',   # 依頼者の指示 2026-12-12: 聖別を奥義に、空いた枠に裁きの陣の弱い版
                ('聖騎士の試練: カルム荒野の天秤の徴税人 2 体を鎮め、器の欠片 3 つを持ち帰る。', [('kill', 'mmmo:tax_collector', 2), ('deliver', 'mmmo:vessel_shard', 3)])),
    'bastion': ('knight', '城壁のように前に立つ騎士。体力と守りが大きく伸び、攻撃と足は落ちる。',
                {'hp': 0.25, 'reduction': 0.10, 'attack': -0.10, 'speed': -0.05},
                ('身代わり', '近く(8 ブロック)の仲間が受ける傷の 30% を肩代わりする。'),
                ['bastion_wall', 'bastion_quake', 'bastion_cover'], 'bastion_ultimate',
                ('城塞騎士の試練: カルム荒野の金の獅子 3 体を受け止めて倒し、器の欠片 5 つを持ち帰る。', [('kill', 'mmmo:gold_lion', 3), ('deliver', 'mmmo:vessel_shard', 5)])),
    'dragoon': ('warrior', '跳んで上から貫く槍の使い手。攻撃とクリティカルの傷が伸び、体力は少し落ちる。',
                {'attack': 0.04, 'crit_damage': 0.20, 'hp': -0.05},
                ('竜の滞空', '空中で当てると落ちるのが止まる。空中の攻撃 +40%。空中で当てた傷の半分が、当てた敵の周り(半径 2.5)へ広がる。'),
                ['dragoon_leap', 'dragoon_gale', 'dragoon_wing'], 'dragoon_ultimate',   # 依頼者の指示 2026-12-17: 3 つ目を投げ槍から竜翼(二段ジャンプ)へ
                ('竜槍士の試練: カルム荒野の塩晶の大蠍 1 体と塩晶蠍 8 体を討ち、塩の結晶 5 つを持ち帰る。', [('kill', 'mmmo:great_salt_scorpion', 1), ('kill', 'mmmo:salt_scorpion', 8), ('deliver', 'mmmo:salt_crystal', 5)])),
    'heavy_lancer': ('warrior', '重い鎧で押し通る槍兵。体力と守りが伸び、足は落ちる。',
                     {'hp': 0.15, 'reduction': 0.08, 'attack': 0.00, 'speed': -0.20},   # 2026-11-23: 移動速度 8 割
                     ('止まらぬ者', '押し返し・怯みを受けない。傷を受けるたび攻撃 +4%(15 回まで重なる。5 秒受けなければ戻る)。'),
                     ['lancer_charge', 'lancer_brace', 'lancer_stake'], 'lancer_ultimate',
                     ('重槍兵の試練: カルム荒野の器の番人 10 体を正面から砕き、器の欠片 4 つを持ち帰る。', [('kill', 'mmmo:urn_guard', 10), ('deliver', 'mmmo:vessel_shard', 4)])),
    'shadow_blade': ('assassin', '影から急所を断つ刃。クリティカルが大きく伸び、体力は落ちる。',
                     {'crit_chance': 0.10, 'crit_damage': 0.25, 'hp': -0.20, 'attack': -0.08},   # 2026-11-27: 体力 −20%。2026-12-08: クリティカル率 20 → 10%(依頼者)
                       # 2026-11-23: 暗殺者の 10% と合わせて 30%
                     ('必殺の影', '精鋭とボスへのクリティカル率 +20%。'),
                     ['shade_flurry', 'shade_mark', 'shadow_veil'], 'shadow_ultimate',
                     ('影刃の試練: グラシエ山脈の霜の精 10 体を音もなく消し、霜の花弁 5 つを持ち帰る。', [('kill', 'mmmo:frost_sprite', 10), ('deliver', 'mmmo:frost_petal', 5)])),
    # 依頼者の指示 2026-11-20: 騎士の上級職へ(剣 2 本)。スキルは二刀流だけの 4 つ(騎士の盾打ち・挑発は使わない)
    'dual_blade': ('knight', '左右の剣で途切れず斬り続ける二刀の剣士。攻撃と速さが伸び、体力は落ちる。',
                   {'attack': 0.04, 'crit_chance': 0.04, 'speed': 0.04, 'hp': -0.30, 'mana': -0.20},   # 2026-11-23: 体力 7 割・マナ 8 割
                   ('刃の嵐', '左手にも剣を持つと二刀流になる(通常攻撃が 4 連撃: 右・左・交差・回転)。当てるたび攻撃速度 +3%・与える傷 +2%(10 回まで重なる。2 秒当てないと戻る)。'),
                   ['dual_cross', 'dual_flurry', 'dual_parry'], 'dual_ultimate',   # 2026-11-23: 2 つに。2026-11-27: 払い返しを 3 つ目に戻す
                   ('双剣士の試練: グラシエ山脈の霜牙狼 15 体を二刀で斬り、霜の牙 5 つを持ち帰る。', [('kill', 'mmmo:frost_wolf', 15), ('deliver', 'mmmo:frost_fang', 5)])),
    'venomancer': ('assassin', '毒を操り、じわじわ削る術者。回避率と攻撃が少し伸び、クリティカル率は落ちる。',
                   {'attack': 0.00, 'evasion': 0.15, 'crit_chance': -0.05},   # 2026-11-27: ドッジ 15%
                   ('蝕み', '毒が 5 つまで重なる(重なるほど毒の傷が増える)。状態異常の敵への傷 +20%。'),
                   ['venom_cloud', 'venom_needles', 'venom_fog'], 'venom_ultimate',
                   ('毒術師の試練: カルム荒野の塩晶蠍 10 体から毒を学び、塩の結晶 5 つを持ち帰る。', [('kill', 'mmmo:salt_scorpion', 10), ('deliver', 'mmmo:salt_crystal', 5)])),
    'sniper': ('archer', '遠くの一点を射抜く弓手。攻撃とクリティカルの傷が伸び、体力と足は落ちる。',
               {'attack': 0.00, 'crit_damage': 0.30, 'hp': -0.10, 'speed': -0.05},
               ('間合い', '5 ブロック離れるごとに傷 +10%(最大 +50%)。止まっている間はクリティカル率 +10%。'),
               ['sniper_shot', 'sniper_volley', 'sniper_quick'], 'sniper_ultimate',
               ('狙撃手の試練: 遠くからグラシエ山脈の雪豹 5 体を射抜き、雪豹の毛皮 3 つを持ち帰る。', [('kill', 'mmmo:snow_leopard', 5), ('deliver', 'mmmo:leopard_pelt', 3)])),
    # 依頼者の決定 2026-11-25: 罠中心に作り直す(獲物の印 → 罠の名手、散らし射ちは弓専用の本へ: gen_new_skills.py)
    'hunter': ('archer', '罠を仕掛けて獲物を追い詰める狩人。足と回避率が伸び、攻撃とクリティカル率は落ちる。',
               {'speed': 0.10, 'evasion': 0.15, 'attack': -0.10, 'crit_chance': -0.05},   # 2026-11-27: 回避率 15%。2026-12-08: 攻撃 −10%・クリティカル率 −5%(依頼者)
               ('罠の名手', '罠を同時に 4 個まで置ける(ほかの人は 1 個)。罠にかかった敵への自分の傷 +20%(6 秒)。'),
               ['hunter_trap', 'hunter_blast', 'hunter_hound'], 'hunter_ultimate',
               ('狩人の試練: グラシエ山脈の霜牙狼 8 体と氷角の岩羊 6 頭を狩り、氷角 4 つを持ち帰る。', [('kill', 'mmmo:frost_wolf', 8), ('kill', 'mmmo:ice_ibex', 6), ('deliver', 'mmmo:ibex_horn', 4)])),
    'sage': ('mage', '仲間を支える賢者。魔力・マナ・マナの回復が伸び、攻撃は落ちる。',
             {'spell': 0.10, 'mana': 0.20, 'mana_regen': 0.20, 'attack': -0.10},
             ('導き', '回復と守りの効き +50%。回復した仲間の次の攻撃 +20%。'),
             ['sage_light', 'sage_ward', 'time_prayer'], 'sage_ultimate',
             ('賢者の試練: カルム荒野の蜃気楼の女王狐 2 体を祓い、火の羽 2 つを持ち帰る。', [('kill', 'mmmo:mirage_queen', 2), ('deliver', 'mmmo:fire_plume', 2)])),
    'archmage': ('mage', '大きな魔法で薙ぎ払う大魔導。魔力が大きく伸び、体力は落ちる。',
                 {'spell': 0.20, 'mana': 0.10, 'hp': -0.10, 'attack': 0.05},
                 ('満ちる魔力', 'マナが満タンの時に使ったスキルは 150%。最大マナ 100 ごとに魔力 +5%。'),
                 ['lightning', 'arcane_burst', 'mana_release'], 'archmage_ultimate',
                 ('大魔導の試練: カルム荒野の渇きの霊 8 体を魔法で退け、器の欠片 3 つを持ち帰る。', [('kill', 'mmmo:dust_wraith', 8), ('deliver', 'mmmo:vessel_shard', 3)])),
    # 依頼者の決定 2026-11-25: 狂戦士(戦士)・投刃士(暗殺者)・吟遊詩人(弓手)・魔装士(魔導師。杖から魔法の刃)。中身は skill/JobSkills。数値と試練は私の判断
    'berserker': ('warrior', '傷つくほど猛る槍の狂戦士。攻撃と体力が伸び、守りと回復は落ちる。',
                  {'attack': 0.06, 'hp': 0.10, 'reduction': -0.10},
                  ('逆境の血', '体力が減るほど与える傷が上がる(失った体力 10% ごとに +10%、最大 +50%)。受ける回復 −30%。'),
                  ['berserk_roar', 'berserk_frenzy', 'bone_roar'], 'berserk_rage',
                  ('狂戦士の試練: カルム荒野の金の獅子 3 体と器の番人 8 体を打ち倒す。', [('kill', 'mmmo:gold_lion', 3), ('kill', 'mmmo:urn_guard', 8)])),
    # 作り直し(依頼者の指示 2026-11-27): 通常攻撃で刃を投げ、スキル 1 = 入れ替え・スキル 2 = 全回収・奥義 = 円にばら撒いて跳び回る(skill/ThrownBlades)
    'blade_thrower': ('assassin', '短剣を投げ、刃のある所と居場所を入れ替える中距離の刃使い。攻撃と足が少し伸び、体力は少し落ちる。',
                      {'attack': 0.02, 'speed': 0.05, 'hp': -0.05},
                      ('投げ刃', '通常攻撃で短剣を投げる(攻撃力の 100%)。刃は 2 本まで出しておけ、敵に刺さると 10 秒残り、地面や壁に当たるとそこに 20 秒残る。3 本目を投げると古い刃が消える。'),
                      ['blade_swap', 'blade_burst', 'blade_walk'], 'knife_rain',
                      ('投刃士の試練: グラシエ山脈の霜牙狼 10 体と氷角の岩羊 6 頭を仕留める。', [('kill', 'mmmo:frost_wolf', 10), ('kill', 'mmmo:ice_ibex', 6)])),
    'bard': ('archer', '弓を竪琴のように弾き、歌で仲間を支える吟遊詩人。マナとマナの回復が伸び、攻撃は落ちる。',
             {'mana': 0.15, 'mana_regen': 0.15, 'attack': -0.10},
             ('調べ', '矢が音符の弾になる。歌のスキル(誰でも覚えられる歌も)の長さと効き目 +20%。吟遊詩人の歌(勇の歌・安らぎの歌・終の調べ)が続いている間、自分の与える傷 −20%。'),   # 長さと効き目: 依頼者の指示 2026-11-25
             ['bard_valor', 'bard_calm', 'dragon_song'], 'bard_finale',
             ('吟遊詩人の試練: カルム荒野の蜃気楼の女王狐 2 体を鎮め、陽炎の毛 2 つを持ち帰る。', [('kill', 'mmmo:mirage_queen', 2), ('deliver', 'mmmo:mirage_fur', 2)])),
    'spellblade': ('mage', 'マナを込めて杖を魔装に変え、斬り込む魔装士。攻撃と体力が伸び、マナは落ちる。',
                   {'attack': 0.10, 'hp': 0.10, 'mana': -0.10},
                   ('魔刃', '杖から魔法の刃を伸ばし、剣の 3 連撃で斬る。魔力が斬撃と衝撃波の傷にも乗る。斬撃が当たると、燃焼(2 秒)。'),
                   ['magi_arm', 'magi_release', 'magi_guard'], 'blade_release',
                   ('魔装士の試練: カルム荒野の天秤の徴税人 2 体を斬り伏せ、古いヴェル硬貨 2 つを持ち帰る。', [('kill', 'mmmo:tax_collector', 2), ('deliver', 'mmmo:old_coin', 2)])),
    # 召喚士の上級職(依頼者の決定 2026-11-22: 人形使い = 傀儡子と、死霊術師)。数値と試練は私の判断
    'necromancer': ('summoner', '倒れた敵を少しの間だけ起こして戦わせる死霊の術者。マナと魔力が伸び、体力は落ちる。',
                    {'mana': 0.15, 'spell': 0.05, 'hp': -0.15},   # 2026-12-08: 召喚士の 0.85 倍(依頼者)
                    ('死の収穫', '近く(16 ブロック)で敵が倒れるたび、最大マナの 2% が戻る。'),
                    ['necro_raise', 'necro_burst', 'necro_eternal'], 'necro_march',
                    ('死霊術師の試練: カルム荒野の渇きの霊 8 体と器の番人 6 体を鎮める。', [('kill', 'mmmo:dust_wraith', 8), ('kill', 'mmmo:urn_guard', 6)])),
    # 召喚士の第 3 の上級職(依頼者の指示 2026-11-22「精霊使いも第 3 で追加して」)。数値と試練は私の判断
    'elementalist': ('summoner', '火・水・風・地の精霊を切り替えて呼び、敵の弱点を突く精霊の術者。魔力とマナが伸び、守りと体力は落ちる。',
                     {'spell': 0.10, 'mana': 0.10, 'reduction': -0.05, 'hp': -0.15},   # 2026-12-08: 体力 召喚士の 0.85 倍(依頼者)
                     ('精霊の加護', '精霊と四大の嵐が敵の弱点の属性を突くと、傷 130%。'),
                     ['spirit_call', 'spirit_shift', 'spirit_shield'], 'spirit_storm',
                     ('精霊使いの試練: グラシエ山脈の霜の精 8 体とカルム荒野の渇きの霊 8 体を鎮める。', [('kill', 'mmmo:frost_sprite', 8), ('kill', 'mmmo:dust_wraith', 8)])),
}

# 新しいスキル(動きは今ある物)。名前 → (表示名, 説明, 定義)
SKILLS = {
    # 召喚士(依頼者の決定 2026-11-22: 6 つ目の基本職・武器なし・呼ぶ物は前のデザリアの召喚)。skill/summon/Summons。数値は私の判断
    'summon_beast': ('使い魔の獣', '願いの結晶をまとった獣を 1 体呼ぶ(40 秒。もう一度使うと時間が延びる)。駆けて噛みつき、間合いが空けば跳びかかる(攻撃力の 80%・1 秒ごと)。',
                     dict(motion=S + 'desaria_cast', effect='familiar', spell='beast', mana=30, cooldown=200, scale=1.0, radius=0, angle=360, knockback=0, color=0xB48CFF)),
    'summon_crystal': ('結晶の従者', '頭上に結晶を 2 つ呼ぶ(40 秒)。離れた敵へ光の弾を撃つ(射程 12。攻撃力の 50%・2 秒ごと)。',
                       dict(motion=S + 'desaria_cast', effect='familiar', spell='crystal', mana=30, cooldown=200, scale=1.0, radius=0, angle=360, knockback=0, color=0xB48CFF)),
    'summon_blade': ('浮かぶ刃', '周りを回る刃を 2 本呼ぶ(40 秒)。敵へ突っ込んで斬る(攻撃力の 50%・1.5 秒ごと)。',
                     dict(motion=S + 'desaria_cast', effect='familiar', spell='blade', mana=35, cooldown=240, scale=1.0, radius=0, angle=360, knockback=0, color=0xB48CFF)),
    'summon_shield': ('守りの盾', '浮かぶ盾を 1 つ呼ぶ(40 秒)。近く(4 ブロック)に居る間、受ける傷を盾が肩代わりする(盾が倒れたら残りは自分へ)。寄った敵を打つ。',
                      dict(motion=S + 'desaria_cast', effect='familiar', spell='shield', mana=35, cooldown=300, scale=1.0, radius=0, angle=360, knockback=0, color=0xB48CFF)),
    # 巨き拳(依頼者の指示 2026-11-26。召喚士の専用。skill/summon/GiantFists)。呼ぶ時のマナは 0(攻撃のたびに払う)・倍率は私の判断
    'summon_fists': ('巨き拳', '両隣に巨きな拳を 2 つ呼ぶ(20 秒)。出ている間は左クリックが拳の攻撃に変わる: 右・左の突き(攻撃力の 90%)→ アッパー(130%。浮かせる)→ 両方で周りを薙ぎ払う(140%)→ 振り上げて叩きつける(周り 3.5 ブロック・220%)。長押しで左右の連打(1 発 45%)。走りながらは挟み打ち(160%)、遠い敵へは飛びかかり(160%)。かがみながらは前の敵を掴んで地面へ叩きつける(240%。ボスと大きな敵は掴めない)。攻撃のたびにマナ(突き 4・連打 2・アッパー 6・薙ぎ払い 6・挟み打ち 7・飛びかかり 8・叩きつけ 10・掴み投げ 10)。',
                     dict(motion=S + 'desaria_cast', effect='familiar', spell='fists', mana=0, cooldown=600, scale=1.0, radius=0, angle=360, knockback=0, color=0xFF6FCC)),
    'summon_charge': ('一斉突撃', '呼んだ物が全部、号令の敵(無ければ見ている先の敵)へ飛び込む。1 体につき周り 3 ブロックの敵へ攻撃力の 200%。呼んだ物が居ない時は使えない。',
                      dict(motion=S + 'puppet_burst', effect='familiar', spell='charge', ultimate=True, mana=0, cooldown=0, scale=2.0, radius=3.0, angle=360, knockback=0.6, color=0xB48CFF)),
    # 精霊使い(2026-11-22)。skill/summon/Summons の SPIRIT・shift・storm
    'spirit_call': ('精霊召喚', '今の属性の精霊を 2 つ呼ぶ(40 秒)。離れた敵(10 ブロック)へ属性の力を飛ばす(攻撃力の 60%・1.5 秒ごと)。火 = 燃焼、水 = 凍え、風 = 押し返し、地 = 時々気絶。',
                    dict(motion=S + 'desaria_cast', effect='familiar', spell='spirit', mana=35, cooldown=1200, scale=1.0, radius=0, angle=360, knockback=0, color=0xF05A30)),
    'spirit_shift': ('精霊の巡り', '精霊の属性を 火 → 水 → 風 → 地 の順に切り替える。出ている精霊もすぐ変わる。',
                     dict(motion=S + 'desaria_cast', effect='familiar', spell='shift', mana=0, cooldown=20, scale=1.0, radius=0, angle=360, knockback=0, color=0x40B8F0)),
    'spirit_storm': ('四大の嵐', '号令の敵(無ければ見ている先の敵)の周り 4 ブロックに、火・水・風・地の力を 1 回ずつ落とす(各 攻撃力の 250%。属性耐性と弱点が効く)。',
                     dict(motion=S + 'puppet_burst', effect='familiar', spell='storm', ultimate=True, mana=0, cooldown=0, scale=2.5, radius=4.0, angle=360, knockback=0.6, color=0xD8E8E0)),
    # 死霊術師(2026-11-22)。skill/summon/Necromancy
    'necro_raise': ('亡骸起こし', '近く(12 ブロック)で 30 秒以内に倒れた敵を起こし、1 分の間 味方として戦わせる(同時に 4 体まで。ボスは起こせない)。起こした者に向けて使うと、起こした者を全部しまう。しまった者は次に使った時に先に出る(起こす分と合わせて 4 体まで)。起こした者は攻撃力の 60% で打つ。',
                    dict(motion=S + 'desaria_cast', effect='necro', spell='raise', mana=35, cooldown=240, scale=1.0, radius=12.0, angle=360, knockback=0, color=0x8CE0C8)),
    'necro_burst': ('死霊の爆ぜ', '起こした者が全部その場で爆ぜる。1 体につき周り 5 ブロックの敵へ攻撃力の 250%。起こした者が居ない時は使えない。',
                    dict(motion=S + 'desaria_cast', effect='necro', spell='burst', mana=20, cooldown=300, scale=2.5, radius=5.0, angle=360, knockback=0.6, color=0x8CE0C8)),
    # 永続化(依頼者の指示 2026-11-28。クールタイム・マナは私の判断)
    'necro_eternal': ('永続化', '今起こしている者が時間で崩れなくなる(体力が尽きるまで残る)。代わりにしまえなくなり、与える傷 +20%。起こした者が居ない時は使えない。',
                      dict(motion=S + 'desaria_cast', effect='necro', spell='eternal', mana=25, cooldown=600, scale=1.0, radius=0, angle=360, knockback=0, color=0x8CE0C8)),
    'necro_march': ('死者の行軍', '近く(20 ブロック)の亡骸を数の上限なしで(8 体まで)起こす。ボスの亡骸も起こせる。この者たちの傷は 150% で、しまえない。亡骸が無い時は使えない。',
                    dict(motion=S + 'puppet_burst', effect='necro', spell='march', ultimate=True, mana=0, cooldown=0, scale=1.0, radius=20.0, angle=360, knockback=0, color=0x8CE0C8)),
    'paladin_smite': ('聖撃', '光をまとって踏み込み、前を打つ。前方の敵に攻撃力の 200% とスタン 1 秒。',
                      dict(motion=S + 'sword_lunge', effect='area', mana=20, cooldown=200, scale=2.0, radius=3.0, angle=70, forward=1.5, lunge=0.6, launch=0, knockback=0.8,
                           color=0xF2D88A, status={'effect': 'mmmo:stun', 'ticks': 20})),
    # 依頼者の決定 2026-11-17: 打って癒やす(賢者の全体回復と分ける)。scale = 前方の敵への倍率、heal = 与えた傷のうち仲間を癒やす割合
    'paladin_mend': ('癒しの祈り', '光の一撃で前を打つ(前方の敵に攻撃力の 220%)。与えた傷の半分で、近く(8 ブロック)の一番弱っている仲間を回復する。',
                     dict(motion=S + 'sword_lunge', effect='trick', spell='paladin_mend', mana=25, cooldown=300, scale=2.2, radius=3.0, angle=90, knockback=0.4, color=0xF5E6A8)),
    'bastion_wall': ('城壁の構え', '近く(10 ブロック)の敵を引き付け、8 秒の間 受ける傷 −40%。',
                     dict(motion=S + 'knight_taunt', effect='taunt', mana=25, cooldown=480, scale=0.4, radius=10, angle=360, knockback=0, color=0xB8C4D8, duration=160)),
    'bastion_quake': ('地揺らし', '盾で地を叩く。半径 4 の敵に攻撃力の 150% と 1 秒のスタン、大きく押し返す。',
                      dict(motion=S + 'shield_bash', effect='area', mana=20, cooldown=240, scale=1.5, radius=4.0, angle=360, forward=0, lunge=0, launch=0, knockback=1.5,
                           color=0xB8C4D8, status={'effect': 'mmmo:stun', 'ticks': 20})),
    # 依頼者の指示 2026-11-28: 3 つ目(skill/JobSkills。受ける傷の軽減は無し。数値は私の判断)
    'bastion_cover': ('駆けつけ', '見ている味方(16 ブロック以内)の隣へ跳ぶ。5 秒の間、その味方が受ける傷を全部肩代わりする。跳べる味方が居ないと使えない。',
                      dict(motion=S + 'bastion_cover', effect='job', spell='bastion_cover', mana=20, cooldown=400, scale=0, radius=0, angle=360, knockback=0, color=0xB8C5D8, duration=100)),
    'bastion_ultimate': ('不落の城塞', '自分と近く(8 ブロック)の仲間に、守り(受ける傷が減る)を 3 つ重ねる。',
                         dict(motion=S + 'sword_ultimate', effect='buff', ultimate=True, scale=1.0, radius=8, angle=360, knockback=0, color=0xB8C4D8,
                              status={'effect': 'mmmo:bulwark', 'ticks': 300}, count=3)),
    # 依頼者の指示 2026-11-20: ちゃんと空を飛んで攻撃する(高く前へ跳び、頂点から急降下)
    'dragoon_leap': ('竜跳び', '空高く前へ跳び、頂点から槍ごと急降下する。着いた所の周り(半径 3)の敵に攻撃力の 304%。',
                     dict(motion=S + 'dragoon_leap', effect='trick', spell='dragoon_leap', mana=20, cooldown=200, scale=3.04, radius=3.0, angle=360, knockback=0.8, color=0x6A9AE8)),
    'dragoon_gale': ('昇竜', '槍を振り上げ、周り(半径 3.5)の敵を打ち上げる。攻撃力の 252%。',
                     dict(motion=S + 'spear_sweep', effect='area', mana=15, cooldown=160, scale=2.52, radius=3.5, angle=360, forward=0, lunge=0, launch=0.8, knockback=0.3, color=0x6A9AE8)),
    # 依頼者の指示 2026-11-27: Epic Fight のデモリッションリープで前の敵へ跳び込み、メテオスラムで叩きつける(JobSkills)
    # 依頼者の指示 2026-12-17: 3 つ目は 20 秒の二段ジャンプ(Epic Fight の Phantom Ascent)、待ち時間 40 秒。二段ジャンプの後の通常攻撃は叩きつけ(skill/DragoonWing)。
    # 投げ槍は消した(依頼者の決定「置き換えて消す」)。名前とマナは私の判断(依頼者の答えが無かった。マナは投げ槍と同じ 15)
    'dragoon_wing': ('竜翼', '20 秒の間、空中でもう 1 回跳べる。空中で跳んだ後の通常攻撃は急降下の叩きつけになり、着いた所の周り(半径 2.5)の敵に通常攻撃の傷。',
                     dict(motion=S + 'dragoon_wing', effect='job', spell='dragoon_wing', mana=15, cooldown=800, scale=0, radius=0, angle=360, knockback=0, color=0x6A9AE8, duration=400)),
    'dragoon_ultimate': ('天墜の竜槍', '前の敵(16 ブロック以内。居なければ前へ)へ大きく跳び込み、着いた所の周り(半径 3)に攻撃力の 400%。続けて槍を叩きつけ、半径 6 の敵に攻撃力の 800% と打ち上げ。',
                         dict(motion=S + 'dragoon_ultimate', effect='job', spell='dragoon_ultimate', ultimate=True, scale=6.0, radius=6.0, angle=360, launch=0.6, knockback=1.2, color=0x6A9AE8)),
    # 依頼者の指示 2026-11-20: 移動の線上の敵に全員当たる
    'lancer_charge': ('重突進', '前へ 6 ブロック突進して貫く。通った線と槍の先の敵に全員、攻撃力の 478% と大きな押し返し。',
                      dict(motion=S + 'spear_pierce', effect='trick', spell='dash_line', mana=20, cooldown=200, scale=4.78, radius=6.0, angle=360, forward=2.0, knockback=2.0, color=0xC89A5A)),
    # 依頼者の決定 2026-11-17: 守りを纏ったまま 5 ブロック突進する(城壁の構え・護りの祈りと分ける)
    # 依頼者の指示 2026-11-28: 3 つ目(杭打ち。skill/JobSkills。数値は私の判断)
    'lancer_stake': ('杭打ち', '槍を地面に突き立て、周り(半径 6)の敵を引き寄せて 5 秒その場に留める(ボスは引き寄せず、留めない)。5 秒の間、周りの敵 1 体ごとに受ける傷 −10%(−40% まで)。',
                     dict(motion=S + 'lancer_stake', effect='job', spell='lancer_stake', mana=20, cooldown=400, scale=0, radius=6.0, angle=360, knockback=0, color=0xC89A5A, duration=100)),
    'lancer_brace': ('鉄の構え', '8 秒の守り(受ける傷が減る)を纏い、前へ 5 ブロック突進する。通った線の敵に攻撃力の 200% と押し返し。',
                     dict(motion=S + 'lancer_brace', effect='trick', spell='lancer_brace', mana=20, cooldown=320, scale=2.0, radius=5.0, angle=360, knockback=1.2, color=0xC89A5A,
                          status={'effect': 'mmmo:bulwark', 'ticks': 160}, count=1)),
    # 依頼者の決定 2026-11-17: 15 秒の間、突進と貫き(重突進・鉄の構え・貫き突き)の待ちが無い
    'lancer_ultimate': ('不撓の突撃', '奥義。15 秒の間、重突進・鉄の構え・貫き突きのクールタイムが無くなる。',
                        dict(motion=S + 'staff_ultimate', effect='trick', spell='lancer_ultimate', ultimate=True, scale=1.0, radius=0, angle=360, knockback=0, color=0xE8A040, duration=300)),
    # 双剣士(2026-11-17。動きは手作り: tools/gen_dual_motions.py)
    # 2026-11-20: 小技 4 つ(2〜5 連撃)と大技 1 つ(依頼者の文書「マイクラ戦闘モーション設計理論」E)。連撃は動きの振りの頂点ごとに当て、傷の合計を等分
    'dual_cross': ('交差斬り', '左の腰で 2 本を溜め、踏み込んで右・左の 2 連撃で X を描く。前方の敵に合わせて攻撃力の 240%。',
                   dict(motion=S + 'dual_cross', effect='area', mana=15, cooldown=160, scale=2.4, radius=3.0, angle=120, forward=1.5, lunge=1.2, launch=0, knockback=0.5, color=0xB8D8FF)),
    'dual_parry': ('払い返し', '左の剣で打ち払い、右の袈裟と返しの横薙ぎへつなぐ 3 連撃。前方の敵に合わせて攻撃力の 350%。',
                   dict(motion=S + 'dual_parry', effect='area', mana=15, cooldown=180, scale=3.5, radius=3.0, angle=110, forward=1.0, lunge=0.6, launch=0, knockback=0.3, color=0xB8D8FF)),
    'dual_rise': ('旋昇', '低く沈み、左右を交差させながら斬り上げる 4 連撃。最後は跳んで敵を打ち上げる。前方の敵に合わせて攻撃力の 350%。',
                  dict(motion=S + 'dual_rise', effect='area', mana=20, cooldown=200, scale=3.5, radius=3.0, angle=110, forward=1.0, lunge=0.4, launch=0.25, knockback=0.1, color=0xB8D8FF)),
    'dual_flurry': ('乱舞', '左右交互に高さと向きを変えて 4 撃、一拍おいて右の大きな横一文字で締める 5 連撃。前方の敵に合わせて攻撃力の 400%。',
                    dict(motion=S + 'dual_flurry', effect='dual', spell='flurry', mana=20, cooldown=240, scale=4.0, radius=3.0, angle=110, forward=0, lunge=0.2, launch=0, knockback=0.1, color=0xB8D8FF)),
    'dual_ultimate': ('千刃', '2 本を交差させて構え、左右を織り込む 16 連撃のあと、跳び込んで 2 本を X に閉じて締める。前方の敵に合わせて攻撃力の 1440% + 締め 720%。',
                      dict(motion=S + 'dual_ultimate', effect='dual', spell='thousand', ultimate=True, mana=0, cooldown=0, scale=7.2, radius=3.5, angle=120, forward=0, lunge=0.3, launch=0, knockback=0.6, color=0xD8E8FF)),
    'shade_flurry': ('影の乱れ斬り', '小さく速い突きを 3 つ、最後に踏み込んで深く刺す 4 連撃。前方の敵に合わせて攻撃力の 450%。',
                     dict(motion=S + 'dagger_stabs', effect='area', mana=15, cooldown=140, scale=4.5, radius=2.5, angle=70, forward=1.0, lunge=0.3, launch=0, knockback=0.2, color=0x8A6AC8)),
    # 依頼者の指示 2026-11-20: 移動の線上の敵に全員当たる
    # 依頼者の指示 2026-11-28: 3 つ目(10 秒間 敵に認識されなくなる。攻撃しても解けない。skill/JobSkills。名前・数値は私の判断)
    'shadow_veil': ('影の帳', '10 秒の間、敵に認識されなくなる(狙われない。攻撃しても解けない)。',
                    dict(motion=S + 'shadow_veil', effect='job', spell='shadow_veil', mana=30, cooldown=1200, scale=0, radius=0, angle=360, knockback=0, color=0x5A4A7A, duration=200)),
    'shade_mark': ('影縫い', '影から前へ 5 ブロック跳び込んで裂く。通った線の敵に全員、攻撃力の 225% と 5 秒の出血。',
                   dict(motion=S + 'shadow_step', effect='trick', spell='dash_line', mana=15, cooldown=180, scale=2.25, radius=5.0, angle=360, forward=1.0, knockback=0.2, color=0x8A6AC8,
                        status={'effect': 'mmmo:bleed', 'ticks': 100})),
    'shadow_ultimate': ('千の影', '影が周りの全てを断つ。半径 4 の敵に攻撃力の 1200%。',
                        dict(motion=S + 'assassin_ultimate', effect='area', ultimate=True, scale=6.0, radius=4.0, angle=360, forward=0, launch=0, knockback=0.6, color=0x8A6AC8)),
    # 依頼者の決定 2026-11-17: 毒の霧 → 毒塗り(通常攻撃が当たると 25% で毒が 1 段重なる)。scale = 確率
    # 塗りの長さ 8 → 12 秒(依頼者の指示 2026-11-22「毒塗りの持続時間強化」。私の判断で 1.5 倍)
    'venom_cloud': ('毒塗り', '12 秒の間、通常攻撃が当たると 25% の確率で毒が 1 つ重なる(5 秒の毒)。',
                    dict(motion=S + 'venom_edge', effect='trick', spell='venom_coat', mana=20, cooldown=300, scale=0.25, radius=0, angle=360, knockback=0, color=0x7AC84A, duration=240,
                         status={'effect': 'mmmo:poison', 'ticks': 100})),
    # 依頼者の決定 2026-11-17: 毒針 → 毒爆(前の毒の敵の毒をはじけさせる)。傷 = 攻撃力 × scale × 残りの毒の秒数 × 段の数
    'venom_needles': ('毒爆', '前(半径 6)の毒の敵の毒をはじけさせ、毒を消す。1 体ごとに 攻撃力の 30% × 残りの毒の秒数 × 毒の重なりの数。',
                      dict(motion=S + 'shadow_step', effect='trick', spell='venom_burst', mana=20, cooldown=200, scale=0.3, radius=6, angle=120, knockback=0.2, color=0x7AC84A)),
    # 依頼者の決定 2026-11-17: 死の沼 → 疫病。2026-11-26: 毒の無い敵にも毒を付けて 5 段・長さを元(status の ticks)に
    'venom_ultimate': ('疫病', '奥義。周り(半径 8)の敵すべてに毒を付け、毒の重なりを 5、長さを 5 秒にする。',
                       dict(motion=S + 'assassin_ultimate', effect='trick', spell='venom_plague', ultimate=True, scale=1.0, radius=8.0, angle=360, knockback=0, color=0x7AC84A,
                            status={'effect': 'mmmo:poison', 'ticks': 100})),
    # 依頼者の決定 2026-11-20: 中身を文書の溜め撃ち(1 本・威力と吹き飛ばしの上乗せ)と速射(3 本・放つ動きのたびに 1 本)に。名前はそのまま
    'sniper_shot': ('狙撃', '深く沈んで長く溜め、貫く一矢を放つ。攻撃力の 344% と大きな吹き飛ばし。',
                    dict(motion=S + 'bow_power', effect='projectile', mana=20, cooldown=200, scale=3.44, radius=3, angle=120, knockback=1.6, color=0xE8E0B0, pierce=True)),
    'sniper_volley': ('連射', '予備の矢を引き手に持ち、短い引きで続けざまに 3 本放つ。それぞれ攻撃力の 100%。',
                      dict(motion=S + 'bow_rapid', effect='projectile', mana=15, cooldown=160, scale=1.0, radius=3, angle=120, knockback=0.3, color=0xE8E0B0, count=3, spread=0)),
    # 依頼者の指示 2026-11-28: 3 つ目。10 秒の間 弓の溜めの時間が無くなる(skill/JobSkills・combat/weapon/BowCharge.heldFor)
    'sniper_quick': ('早撃ち', '10 秒の間、弓の溜めの時間が無くなる(引いてすぐ放っても引き切った矢になる)。',
                     dict(motion=S + 'sniper_quick', effect='job', spell='sniper_quick', mana=25, cooldown=600, scale=0, radius=0, angle=360, knockback=0, color=0xE8E0B0, duration=200)),
    'sniper_ultimate': ('星穿ち', '全てを貫く一矢。攻撃力の 1200%。',
                        dict(motion=S + 'archer_ultimate', effect='projectile', ultimate=True, scale=6.0, radius=3, angle=120, knockback=1.0, color=0xE8E0B0, pierce=True)),
    # 依頼者の決定 2026-11-25: 狩人を罠中心に(skill/JobSkills)。縛り罠 = 前の罠を強くした物(止める 3 → 4 秒・傷 63 → 100%・残る 15 → 30 秒)
    'hunter_trap': ('縛り罠', '足元の前に罠を置く(30 秒残る)。踏んだ敵(半径 1.5)を 4 秒その場に止め、攻撃力の 100%。20 秒ごとに 1 つ溜まり、最大 3 つ。溜まっていれば続けて置ける(置けるのは 4 つまで)。',
                    dict(motion=S + 'hunter_trap', effect='job', spell='bind_trap', mana=20, cooldown=400, scale=1.0, radius=1.5, angle=360, forward=2.0, knockback=0, color=0x9AC86A, duration=600,
                         status={'effect': 'mmmo:stun', 'ticks': 80})),
    'hunter_blast': ('爆ぜ罠', '足元の前に罠を置く(30 秒残る)。踏まれると爆ぜ、半径 3 の敵に攻撃力の 180%。止まっている敵(縛り罠など)には 270%。10 秒ごとに 1 つ溜まり、最大 3 つ。溜まっていれば続けて置ける(置けるのは 4 つまで)。',
                     dict(motion=S + 'hunter_blast', effect='job', spell='blast_trap', mana=20, cooldown=200, scale=1.8, radius=3.0, angle=360, forward=2.0, knockback=0.6, color=0xE89A4A, duration=600)),
    'hunter_ultimate': ('罠の嵐', '奥義。周りに罠を 6 個ばら撒き、すぐ起動させる。1 個ごとに半径 3 の敵へ攻撃力の 200% と 2 秒の足止め。',
                        dict(motion=S + 'hunter_ultimate', effect='job', spell='trap_storm', ultimate=True, scale=1.0, radius=3.0, angle=360, knockback=0.4, color=0xE89A4A,
                             status={'effect': 'mmmo:stun', 'ticks': 40})),
    # 狂戦士(2026-11-25)
    'berserk_roar': ('血の咆哮', '最大HPの 15% を払って吼える。15 秒の間、与える傷 +25%(HP が半分以下ならさらに +25%)。',
                     dict(motion=S + 'berserk_roar', effect='job', spell='berserk_roar', mana=0, cooldown=400, scale=1.0, radius=0, angle=360, knockback=0, color=0xC8322A, duration=300, hp_cost=0.15)),   # 2026-12-08: 10 → 15 秒(依頼者)
    'berserk_frenzy': ('捨て身の連撃', '守りを捨てて前へ 4 連撃。合わせて攻撃力の 520%。使ってから 10 秒、受ける傷 +20%。',
                       dict(motion=S + 'berserk_frenzy', effect='job', spell='berserk_frenzy', mana=20, cooldown=200, scale=5.2, radius=3.5, angle=90, lunge=0.4, knockback=0.3, color=0xC8322A)),
    'berserk_rage': ('狂乱', '奥義。周り(半径 4)に攻撃力の 600%。6 秒の間、体力が 1 より減らない(倒れない)。',
                     dict(motion=S + 'berserk_rage', effect='job', spell='berserk_rage', ultimate=True, scale=3.0, radius=4.0, angle=360, knockback=1.0, color=0xE8402A, duration=120)),
    # 投刃士(作り直し 2026-11-27。数値は私の判断)
    'blade_swap': ('入れ替え', '出している刃と入れ替わる(クールタイムなし)。刃が 1 本: 自分と、刃の所(刃の刺さった敵・落ちた刃)が入れ替わる。2 本: 2 本の刃の所が入れ替わる(2 本とも落ちた刃なら、見ている方の刃と自分が入れ替わる)。刃が無いと使えない。',
                   dict(motion=S + 'blade_swap', effect='job', spell='blade_swap', mana=10, cooldown=0, scale=0, radius=0, angle=360, knockback=0, color=0xC8D0E0)),
    # 依頼者の指示 2026-11-28: 全回収と置き換え(skill/ThrownBlades.burst。数値は私の判断)
    # 依頼者の指示 2026-11-28: 3 つ目(見ている向きに一番近い刃。刺さった刃も落ちた刃も。skill/ThrownBlades.walk。数値は私の判断)
    'blade_walk': ('刃渡り', '見ている向きに一番近い刃へ跳ぶ。刃が敵に刺さっていれば、その敵を斬る(攻撃力の 250%)。どちらも刃を抜いて手元へ戻す。刃が無いと使えない。',
                   dict(motion=S + 'blade_walk', effect='job', spell='blade_walk', mana=10, cooldown=120, scale=2.5, radius=0, angle=360, knockback=0.3, color=0xC8D0E0)),
    'blade_burst': ('爆ぜ刃', '出している刃を全部その場で爆発させる。1 本ごとに周り(半径 3)の敵に攻撃力の 200%、刃の刺さっていた敵にはさらに 150%。刃は消える。刃が無いと使えない。',
                    dict(motion=S + 'blade_burst', effect='job', spell='blade_burst', mana=15, cooldown=160, scale=2.0, radius=3.0, angle=360, knockback=0.4, color=0xC8D0E0)),
    'knife_rain': ('霧切', '奥義。周り(半径 5)に刃を 8 本ばら撒き、敵に近い刃から刃へ跳んで 8 回斬る(1 回ごとに半径 2.5 へ攻撃力の 90%)。最後に真ん中へ戻って全部の刃を引き寄せ、円の中に攻撃力の 480%。',   # 名前: 依頼者の指示 2026-11-25
                   dict(motion=S + 'knife_rain', effect='job', spell='knife_rain', ultimate=True, scale=6.0, radius=5.0, angle=360, knockback=0.4, color=0xD8E0F0)),
    # 吟遊詩人(2026-11-25)。共通の歌(加速・魔力・戦士・安息: gen_support_skills.py)とは別の物で、重ねて掛かる
    'bard_valor': ('勇の歌', '12 秒、自分と近く(10 ブロック)の仲間の攻撃力と魔力 +15%。',
                   dict(motion=S + 'bard_valor', effect='job', spell='bard_valor', mana=25, cooldown=400, scale=0.15, radius=10, angle=360, knockback=0, color=0xF0C860, duration=240)),
    'bard_calm': ('安らぎの歌', '15 秒の間、自分と近く(10 ブロック)の仲間の体力を、1 秒ごとに最大HPの 3% 戻す。',
                  dict(motion=S + 'bard_calm', effect='job', spell='bard_calm', mana=25, cooldown=500, scale=0.03, radius=10, angle=360, knockback=0, color=0x9AE0B0, duration=300)),
    'bard_finale': ('終の調べ', '奥義。15 秒、自分と近く(12 ブロック)の仲間の攻撃力と魔力 +30%・受ける傷 −20%。周りの敵を 8 秒 鈍らせ、与える傷を減らす。',
                    dict(motion=S + 'bard_finale', effect='job', spell='bard_finale', ultimate=True, scale=0.3, radius=12, angle=360, knockback=0, color=0xFFE08A, duration=300)),
    # 歌の一撃(依頼者の指示 2026-11-27): 3 つ目の固有スキル
    # 依頼者の指示 2026-11-27: 3 つ目の固有スキル(マナ・待ち・数値は指定の無い所は私の判断)
    'bone_roar': ('骨の咆哮', '最大HPの 15% を払って吼える。10 秒の間、移動速度と攻撃速度 +25%。',
                  dict(motion=S + 'bone_roar', effect='job', spell='bone_roar', mana=0, cooldown=400, scale=0.25, radius=0, angle=360, knockback=0, color=0xE8E0C8, duration=200, hp_cost=0.15)),
    # 依頼者の指示 2026-12-12: 聖別を聖騎士の奥義に(起こして近くの仲間も回復。戦闘不能の仲間が居なくても使える)。ゲージは 70% の速さ(skill/JobSkills.PALADIN_GAUGE)
    'paladin_consecrate': ('聖別', '奥義。戦闘不能の仲間を全員、その場で一瞬で起こし(最大HPの 30%)、近く(8 ブロック)の仲間(自分を含む)の体力を最大HPの 30% 回復する。戦闘不能の仲間が居なくても使える。聖騎士の間、奥義のゲージは 70% の速さで溜まる。',
                           dict(motion=S + 'paladin_consecrate', effect='job', spell='consecrate', ultimate=True, mana=0, cooldown=0, scale=0.3, radius=8.0, angle=360, knockback=0, color=0xFFE6A0)),
    # 依頼者の指示 2026-12-12: 裁きの陣(ult_field)の弱い版。4 秒・0.5 秒ごとに 80%・半径 3、マナ 30・待ち 20 秒
    'paladin_judge': ('裁きの輪', '前方に 4 秒の間の陣を置き、中(半径 3 ブロック)の敵へ 0.5 秒ごとに攻撃力の 80% の傷を与える。',
                      dict(motion='biped/skill/staff_ultimate', effect='field', mana=30, cooldown=400, scale=0.8, radius=3.0, angle=360, forward=3.0, knockback=0, color=0xFFD24A, duration=80)),
    'hunter_hound': ('猟犬', '1 分の間、罠にかかった近く(16 ブロック)の敵へ、1 秒ごとに追い撃ちの矢が自動で飛ぶ(攻撃力の 60%。矢は使わない)。',
                     dict(motion=S + 'hunter_hound', effect='job', spell='hunter_hound', mana=25, cooldown=1800, scale=0.6, radius=16, angle=360, knockback=0, color=0xA0C070, duration=1200)),
    'venom_fog': ('毒霧', '前に毒の霧を置く(8 秒残る。半径 3.5)。中の敵に 1 秒ごとに毒が 1 つ重なる。',
                  dict(motion=S + 'venom_fog', effect='job', spell='venom_fog', mana=20, cooldown=300, scale=0, radius=3.5, angle=360, forward=3.0, knockback=0, color=0x7ACC50, duration=160,
                       status=dict(effect='mmmo:poison', ticks=100))),
    'time_prayer': ('時の祈り', '見ている仲間 1 人(12 ブロック以内。居なければ自分)のスキルのクールタイムを全部戻す(時の祈りは除く)。',
                    dict(motion=S + 'time_prayer', effect='job', spell='time_prayer', mana=30, cooldown=1200, scale=1.0, radius=12, angle=360, knockback=0, color=0xC8B8FF)),
    'spirit_shield': ('精霊の盾', '出ている精霊を 1 つ砕き、自分の体力を全部戻す。精霊が居ない時は使えない。',
                      dict(motion=S + 'spirit_shield', effect='familiar', spell='spirit_shield', mana=0, cooldown=600, scale=1.0, radius=0, angle=360, knockback=0, color=0x90D8FF)),
    # 龍の歌(依頼者の指示 2026-11-28。歌の一撃と置き換え。クールタイム・マナ・起きた時の体力は私の判断。歌の特性「調べ」の長さと効き目の上乗せは掛けない)
    'dragon_song': ('龍の歌', '戦闘不能の仲間 1 人(一番近い人)をその場で起こす(最大HPの 30%)。起きた仲間は 5 秒の間 無敵で、与える傷 +30%。その後 10 秒の間、受ける傷 +50% で、近く(10 ブロック)の敵を引きつける(倒れたらそこで解ける)。戦闘不能の仲間が居ない時は使えない。',
                    dict(motion=S + 'dragon_song', effect='job', spell='dragon_song', mana=30, cooldown=1800, scale=0.3, radius=0, angle=360, knockback=0, color=0xE8603C)),
    # 魔装士(2026-11-25)
    'blade_element': ('属性纏い', '刃の属性を 火 → 氷 → 雷 の順に切り替える(火 = 燃焼、氷 = 凍え、雷 = 痺れ)。',
                      dict(motion=S + 'blade_element', effect='job', spell='blade_element', mana=0, cooldown=20, scale=1.0, radius=0, angle=360, knockback=0, color=0xB070F0)),
    # 魔刃・魔剣解放(依頼者の指示 2026-11-25: 魔刃は属性の衝撃波、魔剣解放は攻撃速度 +30% と衝撃波の状態。周りの 400% は残す)
    # 依頼者の指示 2026-11-28: 3 つ目(HP とマナを共有する。切り替え式。互いに肩代わり。skill/JobSkills・SkillRunner。名前は私の判断)
    'spell_pact': ('血魔の契り', '使うたびに入・切が切り替わる。入れている間、受ける傷を先にマナで払い、マナの足りないスキルは体力で払う(それぞれの最大に対する割合で替える。体力は 1 より下がらない)。',
                   dict(motion=S + 'spell_pact', effect='job', spell='spell_pact', mana=0, cooldown=20, scale=0, radius=0, angle=360, knockback=0, color=0xB0305A)),
    'blade_wave': ('魔刃', '纏っている属性の衝撃波を前へ飛ばす。通った線の敵を全て貫き、攻撃力の 250% と属性の状態異常(2 秒)。',
                   dict(motion=S + 'blade_wave', effect='job', spell='blade_wave', mana=20, cooldown=160, scale=2.5, radius=3, angle=120, knockback=0.3, color=0xB070F0)),
    'blade_release': ('魔剣解放', '奥義。周り(半径 5)を属性の刃で打つ(攻撃力の 800%)。5 秒の間、攻撃速度 +30%、通常攻撃のたびに属性の衝撃波(攻撃力の 100%)が飛ぶ。',
                      dict(motion=S + 'blade_release', effect='job', spell='blade_release', ultimate=True, scale=4.0, radius=5.0, angle=360, knockback=1.0, color=0xB070F0, duration=100)),   # 5 秒: 依頼者の指示 2026-11-25
    # 魔装士(依頼者の指示 2026-12-08: 魔装士を魔装士に。魔装化 20 秒・クールタイム 25 秒・3 段の込め、魔装開放、3 つ目は魔装の盾。数値は私の判断)
    'magi_arm': ('魔装化', 'マナを込めて杖を魔装に変える(20 秒)。1 回目は最大マナの 3 割、魔装の間にもう一度使うと 6 割まで、3 回目で残りのマナを全部込める。込めるたびに与える傷 +20%(3 回で +60%)。込め直しにクールタイムは無い。',
                   dict(motion='biped/skill/magi_arm', effect='job', spell='magi_arm', mana=0, cooldown=500, scale=0.2, radius=0, angle=360, knockback=0, color=0x9A5CFF, duration=400)),
    # 依頼者の指示 2026-12-10「魔装解放はビームにして」「ビームの長さ４、８、１２で」: 前への光線(長さ forward × 込めた回数・壁で止まる。半分の幅 radius、込めた回数ごとに太く)
    'magi_release': ('魔装開放', '魔装の間だけ使える。込めた魔力を前へ光線にして放ち(長さは込めた回数で 4・8・12、壁で止まる。込めた回数ごとに太くなる)、貫いた敵すべてに攻撃力の 200% × 込めた回数の傷を与えて、魔装を解く。',
                   dict(motion='biped/skill/magi_release', effect='job', spell='magi_release', mana=0, cooldown=20, scale=2.0, radius=1.0, angle=120, forward=4.0, knockback=0.6, color=0x9A5CFF)),
    'magi_guard': ('魔装の盾', '魔装の間だけ使える。込めた回数を 1 つ削って、5 秒の間、受ける傷を先にマナで払う(最大に対する割合で替える)。0 になると魔装が解ける。',
                   dict(motion='biped/skill/magi_guard', effect='job', spell='magi_guard', mana=0, cooldown=300, scale=0, radius=0, angle=360, knockback=0, color=0x6A3CC0, duration=100)),
    # 依頼者の決定 2026-11-17: 一番弱っている仲間を治す(前の「癒しの光」= 自分だけの呪文 heal は使わない)
    'sage_light': ('癒しの光', '近く(12 ブロック)で一番弱っている仲間(自分を含む)の体力を、最大HPの 30% 戻す。',
                   dict(motion=S + 'staff_raise', effect='trick', spell='sage_light', mana=25, cooldown=200, scale=0.3, radius=12, angle=360, knockback=0, color=0xA8E0F0)),
    'sage_ward': ('護りの祈り', '自分と近く(8 ブロック)の仲間に、10 秒の守り(受ける傷が減る)。',
                  dict(motion=S + 'staff_raise', effect='buff', mana=25, cooldown=500, scale=1.0, radius=8, angle=360, knockback=0, color=0xA8E0F0,
                       status={'effect': 'mmmo:bulwark', 'ticks': 200}, count=1)),
    'sage_ultimate': ('大いなる癒し', '自分と近く(12 ブロック)の仲間の体力を、最大HPの 60% 戻す。',
                      dict(motion=S + 'staff_ultimate', effect='heal', ultimate=True, scale=0.6, radius=12, angle=360, knockback=0, color=0xA8E0F0)),
    'arcane_burst': ('秘術の炸裂', '前に魔力を炸裂させる。半径 4.5 の敵に攻撃力の 387%。',
                     dict(motion=S + 'staff_cast', effect='area', mana=25, cooldown=200, scale=3.87, radius=4.5, angle=360, forward=3.0, lunge=0, launch=0, knockback=0.8, color=0xB08AF0)),
    # 依頼者の指示 2026-11-28: 3 つ目(溜め時間長く → 7 秒。skill/JobSkills。数値は私の判断)
    'mana_release': ('魔力の全放出', '7 秒溜めてから、残りのマナを全部使って前(半径 6)を打つ。攻撃力の 800% × 払ったマナの割合(最大マナに対して)。使った時にマナが満タンなら、さらに 150%。',
                     dict(motion=S + 'mana_release', effect='job', spell='mana_release', mana=20, cooldown=600, scale=8.0, radius=6.0, angle=360, forward=6.0, knockback=1.0, color=0xB08AF0)),
    'archmage_ultimate': ('星降り', '星の雨を降らせる。6 秒の間、前(半径 6)の敵へ 0.5 秒ごとに攻撃力の 100%。',
                          dict(motion=S + 'staff_ultimate', effect='field', ultimate=True, scale=0.5, radius=6.0, angle=360, forward=4.0, knockback=0.2, color=0xB08AF0, duration=120)),
}

# レアジョブ(依頼者の指示 2026-11-17)。どの基本職からでも就ける(base = any)。条件は、決まった依頼を終えていること(試練の依頼は作らない)。
# 名前: (表示名, 説明, 能力値, (特性の名前, 説明), [スキル 2 つ], 奥義("" = 基本職のまま), 条件の依頼)
# 依頼者の決定 2026-11-22: 傀儡子は召喚士の上級職(人形使い)へ移す。レアジョブをやめ、ほかの上級職と同じレベル 30 + 試練(今の依頼「願いの欠片」)。基本職は RARE_BASE
RARE_BASE = {'puppeteer': 'summoner'}
RARE_JOBS = {
    'puppeteer': ('傀儡子', 'マナで動く傀儡を操る召喚士の上級職(人形使い)。最大マナとマナの回復が伸び、体力は落ちる。エルダ大森林の依頼「願いの欠片」を終えると、ギルドの受付で就ける。',
                  {'mana': 0.25, 'mana_regen': 0.15, 'hp': -0.15}, ('傀儡繰り', '傀儡の体力は、呼ぶ時に使ったマナの量で決まる。攻撃力は主の攻撃力を写す。傀儡が倒した敵は主の手柄になる。'),
                  ['puppet_call', 'puppet_mode', 'puppet_repair'], 'puppet_burst', 'wish_shards'),
}
RARE_SKILLS = {
    'puppet_call': ('傀儡召喚', '今あるマナを全部使い、盾の傀儡と術の傀儡を 1 体ずつ呼ぶ(最大マナの 2 割から)。傀儡の体力はレベルと、使ったマナの割合で決まる。1 分で消える。残っている間に使うと、狙っている敵へ攻撃先を変える(マナとクールタイムは使わない)。術の傀儡は魔導士の呪文(火炎弾・雷雨・連鎖雷など 15 種)を順に唱える。',
                    dict(motion=S + 'desaria_cast', effect='puppet', spell='call', mana=0, cooldown=1200, scale=1.0, radius=0, angle=360, knockback=0, color=0x6ED6FF)),
    # 奥義(依頼者の指示 2026-12-12。前は自爆): 傀儡化。20 秒、通常攻撃が傀儡の技(近い敵 = 斬撃、遠く = 呪文。攻撃力の 150%)・倒れない。ゲージは 2 倍の速さ(skill/puppet/Puppets.GAUGE_SCALE)
    'puppet_burst': ('傀儡化', '奥義。20 秒の間、自分を傀儡にする。通常攻撃が傀儡の技になる: 前(3 ブロック)の敵へは盾の傀儡の斬撃、それより遠くへは術の傀儡の呪文(魔導士の呪文 15 種を順に)。どちらも 1 回で攻撃力の 150%。この間は体力が 1 より下がらない(倒れない)。傀儡が居なくても使える。傀儡子の間、奥義のゲージは 200% の速さで溜まる。',
                     dict(motion=S + 'puppet_burst', effect='puppet', spell='self', ultimate=True, mana=0, cooldown=0, scale=1.5, radius=3.0, angle=360, knockback=0, color=0xFFB060, duration=400)),
    # 依頼者の指示 2026-11-27: 3 つ目
    'puppet_repair': ('即席修理', '出ている傀儡の体力を最大HPの 30% 戻し、攻撃力 +10%(傀儡が消えるまで。重ならない)。傀儡が居ない時は使えない。',
                      dict(motion=S + 'puppet_repair', effect='puppet', spell='repair', mana=15, cooldown=800, scale=0.3, radius=0, angle=360, knockback=0, color=0x6ED6FF)),
    'puppet_mode': ('傀儡指令', '傀儡のモードを切り替える。攻撃モード(初期): 盾が斬り、術が弾を撃つ。補助モード: 盾は挑発が主で斬る間隔が空く。術は回復と補助(高揚)が主で、することが無ければ撃つ。',
                    dict(motion=S + 'desaria_cast', effect='puppet', spell='mode', mana=0, cooldown=20, scale=1.0, radius=0, angle=360, knockback=0, color=0xBE78FF)),
}

# 基本クラスの固有パッシブ(依頼者の決定 2026-11-17。playerclass/ClassTraits)。上級職になっても残る
CLASS_TRAITS = {
    'warrior': ('猛者', '与える傷 +15%。'),
    'knight': ('盾の構え', 'ガードのマナ −30%。ガードで受けてから 2 秒の攻撃 +30%(パリィなら +60%)。受ける傷 −10%。与える傷 −20%。'),
    'mage': ('魔力の循環', 'スキルを使ってから 3 秒、マナの回復が 200% (重なる: 2 回で 300%)。'),
    'archer': ('満ちた弦', '最大まで溜めた矢はクリティカル率 +20%。基礎のクリティカル率が他のクラスより 5% 高い。与える傷 −20%。'),
    'assassin': ('格上殺し', '雑魚への傷 80%、精鋭とボスへの傷 130%。基礎のクリティカル率が他のクラスより 5% 高い。身軽: 短剣を持つ間、移動速度 +15%・ドッジのマナ −30%。'),
    'summoner': ('使い魔の絆', '呼んだ物(上級職の傀儡と起こした者も)の傷 120%。武器は杖(呼んだ物の強さは持っている杖の攻撃力)。呼んだ物は攻撃のたびにマナを使う。呼んだ物が出ている時に同じ呼ぶスキルを使うと、狙っている敵へ攻撃先を変える。最大HP 90%・最大マナ 90%・与える傷 −30%。'),   # 2026-11-22・23
}

# 召喚士のクラス(依頼者の決定 2026-11-22: 6 つ目の基本職。5 種の武器を全部召喚士の武器として扱う・左クリックは号令)。初めの武器は杖、値は魔導士に合わせた(私の判断)
SUMMONER_CLASS = {'weapon': 'mmmo:staff', 'hp_scale': 0.9, 'mana': 150, 'mana_per_level': 3, 'crit_chance': 0.05, 'crit_damage': 1.5,
                  'skills': ['summon_beast', 'summon_crystal'], 'ultimate': 'summon_charge', 'exclusive': ['summon_blade', 'summon_shield', 'summon_fists']}

TRIAL_LEVEL = 30
# 試練の目標の地図の印(x, z, 半径)。相手が湧く場所・落とす相手の場所・採れる場所(2026-11-22。祭壇と神殿の半径は私の判断)
# 2026-12-09(依頼者「試練差し替えて」): エルダの Lv14〜20 の敵から、Lv30 に合うカルムの奥とグラシエの入口の敵(Lv27〜33)へ差し替えた
TRIAL_AT = {
    'dust_wraith': (-925, -3850, 55), 'urn_guard': (-925, -3850, 55), 'vessel_shard': (-925, -3850, 55),                         # 沈んだ宮廷(カルム)
    'great_salt_scorpion': (-1825, -3700, 55), 'salt_scorpion': (-1825, -3700, 55), 'salt_crystal': (-1825, -3700, 55),         # 塩の原(カルム)
    'gold_lion': (-925, -3440, 34),                                                                                           # 獅子の門の台座
    'mirage_queen': (-1380, -4060, 34), 'mirage_fur': (-1380, -4060, 34), 'fire_plume': (-1380, -4060, 34),                     # 鏡の水盤
    'tax_collector': (-840, -3880, 34), 'old_coin': (-840, -3880, 34),                                                         # 徴税の庭
    'frost_sprite': (700, -2850, 55), 'frost_petal': (700, -2850, 55),                                                         # 湖の丘(グラシエ)
    'frost_wolf': (500, -3350, 55), 'frost_fang': (500, -3350, 55), 'ice_ibex': (500, -3350, 55), 'ibex_horn': (500, -3350, 55),   # ベルグホルムの斜面
    'snow_leopard': (1000, -3250, 55), 'leopard_pelt': (1000, -3250, 55),                                                      # グラシオンの東
}
TRIAL_EXP = 0.05   # 掛け直し(p4-balance.md 2026-11-15)


def dump(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')


def dialogue(lang):
    """ギルドの受付リナに「上級職について」の頁を足す(何度書いても同じ形)。"""
    path = os.path.join(RPG, 'dialogues/rina.json')
    with open(path, encoding='utf-8') as f:
        d = json.load(f)
    entries = [e for e in d['entries'] if not e['node'].startswith('job_')]
    old_order = list(d['nodes'])   # 頁の並び(職の頁は元の場所へ書き戻す。2026-12-08)
    nodes = {k: v for k, v in d['nodes'].items() if not k.startswith('job_')}
    head = []
    for job in JOBS:
        head.append({'when': ['quest_ready:trial_' + job], 'node': 'job_done_' + job})
    # 試練を報告できる時が一番先、それ以外の頁(idle など)は元のまま
    idle_i = next(i for i, e in enumerate(entries) if e['node'] == 'idle')
    entries = head + entries[:idle_i] + entries[idle_i:]
    # idle の選択肢に「上級職について」(レベル 30 から)
    idle = nodes['idle']
    idle['choices'] = [c for c in idle['choices'] if c.get('next') != 'job_menu']
    idle['choices'].insert(len(idle['choices']) - 1, {'text': 'dialogue.mmmo.rina.idle.job', 'when': ['has_class', 'level_at_least:%d' % TRIAL_LEVEL], 'next': 'job_menu'})
    lang['dialogue.mmmo.rina.idle.job'] = '上級職について'
    choices = []
    for job, (base, *_rest) in JOBS.items():
        name = lang.get('job.mmmo.' + job, job)
        choices.append({'text': 'dialogue.mmmo.rina.job_menu.take.' + job, 'when': ['class_is:' + base, 'quest_can:trial_' + job], 'do': ['accept:trial_' + job], 'next': 'job_given'})
        lang['dialogue.mmmo.rina.job_menu.take.' + job] = '%sの試練を受ける' % name
        choices.append({'text': 'dialogue.mmmo.rina.job_menu.become.' + job, 'when': ['class_is:' + base, 'quest_done:trial_' + job, 'job_not:' + job], 'do': ['job:' + job], 'next': 'job_set'})
        lang['dialogue.mmmo.rina.job_menu.become.' + job] = '%sに就く(上級職を変える時は費用)' % name
    for job, (name, _d, _s, _t, _sk, _u, quest) in RARE_JOBS.items():
        when = (['class_is:' + RARE_BASE[job]] if job in RARE_BASE else []) + ['quest_done:' + quest, 'job_not:' + job]
        choices.append({'text': 'dialogue.mmmo.rina.job_menu.become.' + job, 'when': when, 'do': ['job:' + job], 'next': 'job_set'})
        lang['dialogue.mmmo.rina.job_menu.become.' + job] = '%sに就く(上級職を変える時は費用)' % name
    choices.append({'text': 'dialogue.mmmo.rina.job_menu.cost', 'when': ['has_job'], 'do': ['job_quote']})
    choices.append({'text': 'dialogue.mmmo.rina.job_menu.back', 'next': 'idle'})
    lang['dialogue.mmmo.rina.job_menu.cost'] = '上級職を変える費用を聞く'
    lang['dialogue.mmmo.rina.job_menu.back'] = '戻る'
    nodes['job_menu'] = {'text': 'dialogue.mmmo.rina.job_menu', 'choices': choices}
    lang['dialogue.mmmo.rina.job_menu'] = 'レベル 30 を越えた冒険者は、上級職の試練を受けられます。試練を終えた職にはいつでも就けますよ。別の上級職に変える時だけ、費用をいただきます。'
    nodes['job_given'] = {'text': 'dialogue.mmmo.rina.job_given'}
    lang['dialogue.mmmo.rina.job_given'] = '試練の中身は依頼の帳面に書きました。終えたらここへ報告に来てください。'
    nodes['job_set'] = {'text': 'dialogue.mmmo.rina.job_set'}
    lang['dialogue.mmmo.rina.job_set'] = '新しい道の始まりですね。スキルの枠と奥義が変わっています。確かめてください。'
    for job in JOBS:
        name = lang.get('job.mmmo.' + job, job)
        nodes['job_done_' + job] = {'text': 'dialogue.mmmo.rina.job_done', 'choices': [
            {'text': 'dialogue.mmmo.rina.job_done.become.' + job, 'do': ['complete:trial_' + job, 'job:' + job], 'next': 'job_set'},
            {'text': 'dialogue.mmmo.rina.job_done.later', 'do': ['complete:trial_' + job], 'next': 'idle'}]}
        lang['dialogue.mmmo.rina.job_done.become.' + job] = '報告して%sに就く' % name
    lang['mmmo.no_arrows'] = '矢が無い'
    lang['skill.mmmo.triple_shot.desc'] = '複数の矢を同時につがえ、至近距離で扇の形に 3 本放つ。近い相手には全部当たる。'
    lang['skill.mmmo.arrow_rain.desc'] = '後ろへ跳びながら引き、着地と同時に空へ射上げる。前方 8 ブロック先の一帯へ矢を降らせる。'
    lang['dialogue.mmmo.rina.job_done'] = '試練を見事に終えましたね。ギルドが証を出します。'
    lang['dialogue.mmmo.rina.job_done.later'] = '報告だけして、職は後で決める'
    # 召喚士を選べるように(2026-11-22): 「もう少し考える」の前に足す(何度書いても同じ)
    ex = nodes['explain']
    ex['choices'] = [c for c in ex['choices'] if c['text'] != 'dialogue.mmmo.rina.explain.c6']
    ex['choices'].insert(len(ex['choices']) - 1, {'text': 'dialogue.mmmo.rina.explain.c6', 'do': ['class:summoner', 'accept:guild_register', 'guide'], 'next': 'registered'})
    lang['dialogue.mmmo.rina.explain.c6'] = '召喚士になる'
    tail = '召喚士は杖を持ち、獣や結晶を呼び出して戦わせます。'
    lang['dialogue.mmmo.rina.explain'] = lang['dialogue.mmmo.rina.explain'].replace('召喚士は武器を持たず、獣や結晶を呼び出して戦わせます。', '')
    if tail not in lang['dialogue.mmmo.rina.explain']:
        lang['dialogue.mmmo.rina.explain'] += tail
    # 職の頁を、前に職の頁が始まっていた場所へ(無ければ最後)。ほかの頁の並びは元のまま
    jobs_new = [k for k in nodes if k.startswith('job_')]
    ordered, placed = {}, False
    for k in old_order:
        if k.startswith('job_'):
            if not placed:
                for j in jobs_new: ordered[j] = nodes[j]
                placed = True
        elif k in nodes:
            ordered[k] = nodes[k]
    for k in nodes:
        if k not in ordered: ordered[k] = nodes[k]
    d['entries'], d['nodes'] = entries, ordered
    dump(path, d)


def save_png(im, path):
    """画素が同じなら書かない(PNG を圧縮し直した後に、古い圧縮で上書きしない)。"""
    from PIL import Image
    if os.path.exists(path):
        old = Image.open(path).convert('RGBA')
        if old.size == im.size and old.tobytes() == im.convert('RGBA').tobytes():
            return
    im.save(path)


def blade():
    """魔装士の魔法の刃(杖に重ねて描く。client/MagicBladeLook)。白い刃を属性の色で染める。持ち方は杖と同じ。"""
    from PIL import Image
    assets = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
    n = 32
    im = Image.new('RGBA', (n, n), (0, 0, 0, 0))
    # 杖の中ほど(12, 19)から先(31, 0)へ伸びる刃(32×32。階段が目立たない太さ)。芯は白、縁へ向かって薄く、先は細くなる
    ax, ay, bx, by = 12.0, 19.0, 31.0, 0.0
    lx, ly = bx - ax, by - ay
    ln = (lx * lx + ly * ly) ** 0.5
    for y in range(n):
        for x in range(n):
            t = ((x - ax) * lx + (y - ay) * ly) / (ln * ln)
            if t < 0 or t > 1:
                continue
            d = abs((x - ax) * ly - (y - ay) * lx) / ln
            half = 2.4 * min(1.0, (1 - t) * 4 + 0.25) * min(1.0, t * 6 + 0.4)
            if d > half:
                continue
            k = d / half
            v = int(255 - 60 * k)
            im.putpixel((x, y), (v, v, v, int(240 - 110 * k)))
    save_png(im, os.path.join(assets, 'textures/item/magic_blade.png'))
    # 魔装士の衝撃波(client/fx/WaveRender): 上へ反る三日月。白で描き、属性の色で染める。中心が濃く縁が薄い
    w, h = 64, 32
    wave = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    for y in range(h):
        for x in range(w):
            u = (x - w / 2) / (w / 2)
            top = 4 + 20 * u * u            # 外の弧(上)
            bottom = top + 9 * (1 - u * u) + 1  # 内の弧(下)。端ほど細い
            if top <= y <= bottom:
                k = 1 - abs((y - top) / max(1, bottom - top) - 0.35) / 0.65
                a = int(255 * max(0.0, min(1.0, k)) * (1 - 0.6 * abs(u)))
                wave.putpixel((x, y), (255, 255, 255, a))
    os.makedirs(os.path.join(assets, 'textures/fx'), exist_ok=True)
    save_png(wave, os.path.join(assets, 'textures/fx/blade_wave.png'))
    with open(os.path.join(assets, 'models/item/staff.json'), encoding='utf-8') as f:
        display = json.load(f)['display']
    # 魔装の段(custom_model_data 1〜3)は結晶の立体の刃(tools/gen_magi_blade.py。2026-12-09)
    overrides = [{'predicate': {'custom_model_data': k}, 'model': 'mmmo:item/magi_blade_%d' % k} for k in (1, 2, 3)]
    dump(os.path.join(assets, 'models/item/magic_blade.json'), {'parent': 'item/handheld', 'textures': {'layer0': 'mmmo:item/magic_blade'}, 'display': display, 'overrides': overrides})


def main():
    with open(LANG, encoding='utf-8') as f:
        lang = json.load(f)
    for sid, (name, desc, sd) in SKILLS.items():
        dump(os.path.join(RPG, 'skills', sid + '.json'), sd)
        lang['skill.mmmo.' + sid] = name
        lang['skill.mmmo.%s.desc' % sid] = desc
    for job, (base, desc, stats, (tname, tdesc), skills, ult, (qdesc, objs)) in JOBS.items():
        if lang.get('job.mmmo.' + job, job) == job:
            lang['job.mmmo.' + job] = {'dual_blade': '双剣士', 'necromancer': '死霊術師', 'elementalist': '精霊使い', 'berserker': '狂戦士', 'blade_thrower': '投刃士', 'bard': '吟遊詩人', 'spellblade': '魔装士'}.get(job, job)
        for s in skills + [ult]:
            assert s in SKILLS or os.path.exists(os.path.join(RPG, 'skills', s + '.json')), s
        dump(os.path.join(RPG, 'jobs', job + '.json'), {'base': base, 'advance_level': TRIAL_LEVEL, 'trial': 'trial_' + job, 'skills': skills,
                                                         'ultimate': ult, 'stats': stats, 'trait': job})
        lang['job.mmmo.%s.desc' % job] = desc
        lang['job.mmmo.%s.trait' % job] = tname
        lang['job.mmmo.%s.trait.desc' % job] = tdesc
        q = {'level': TRIAL_LEVEL, 'objectives': [], 'exp_ratio': TRIAL_EXP, 'turn_in': 'rina'}
        for kind, target, count in objs:
            o = {'type': kind, 'target': target, 'count': count}
            at = TRIAL_AT.get(target.split(':')[-1])
            if at: o.update(x=at[0], z=at[1], radius=at[2])
            q['objectives'].append(o)
        dump(os.path.join(RPG, 'quests', 'trial_%s.json' % job), q)
        lang['quest.mmmo.trial_' + job] = '%sの試練' % lang.get('job.mmmo.' + job, job)
        lang['quest.mmmo.trial_%s.desc' % job] = qdesc
    dump(os.path.join(RPG, 'classes', 'summoner.json'), SUMMONER_CLASS)
    # 召喚士の武器は杖だけ(依頼者の決定 2026-12-09。前は 5 種の武器を全部)
    dump(os.path.join(RPG, '..', 'tags/item/class_weapon/summoner.json'), {'values': ['mmmo:staff', '#mmmo:class_weapon/mage']})
    lang['class.mmmo.summoner'] = '召喚士'
    lang['mmmo.spirit.element'] = '精霊: %s'
    lang['entity.mmmo.summon_wolf'] = '使い魔の獣'
    lang['entity.mmmo.floating_summon'] = '呼び出した物'
    for cls, (tname, tdesc) in CLASS_TRAITS.items():
        lang['class.mmmo.%s.trait' % cls] = tname
        lang['class.mmmo.%s.trait.desc' % cls] = tdesc
    for sid, (name, desc, sd) in RARE_SKILLS.items():
        dump(os.path.join(RPG, 'skills', sid + '.json'), sd)
        lang['skill.mmmo.' + sid] = name
        lang['skill.mmmo.%s.desc' % sid] = desc
    for job, (name, desc, stats, (tname, tdesc), skills, ult, quest) in RARE_JOBS.items():
        with open(os.path.join(RPG, 'quests', quest + '.json'), encoding='utf-8') as f:
            level = json.load(f)['level']
        base = RARE_BASE.get(job, 'any')
        dump(os.path.join(RPG, 'jobs', job + '.json'), {'base': base, 'advance_level': TRIAL_LEVEL if base != 'any' else level, 'trial': quest, 'skills': skills, 'ultimate': ult, 'stats': stats, 'trait': job})
        lang['job.mmmo.' + job] = name
        lang['job.mmmo.%s.desc' % job] = desc
        lang['job.mmmo.%s.trait' % job] = tname
        lang['job.mmmo.%s.trait.desc' % job] = tdesc
    lang['mmmo.puppet.mode.attack'] = '傀儡: 攻撃モード'
    # 魔装士(2026-11-25): 属性の表示と、杖に重ねる刃(見た目だけのアイテム)
    lang['mmmo.blade.element'] = '魔法の刃: %s'
    lang['mmmo.blade.element.1'] = '火'
    lang['mmmo.blade.element.2'] = '氷'
    lang['mmmo.blade.element.3'] = '雷'
    lang['item.mmmo.magic_blade'] = '魔法の刃'
    blade()
    lang['entity.mmmo.puppet_guard'] = '盾の傀儡'
    lang['entity.mmmo.puppet_mage'] = '術の傀儡'
    lang['mmmo.puppet.mode.support'] = '傀儡: 補助モード'
    dialogue(lang)
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('jobs %d skills %d' % (len(JOBS), len(SKILLS)))


if __name__ == '__main__':
    main()
