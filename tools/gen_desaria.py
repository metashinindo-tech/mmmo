#!/usr/bin/env python3
"""デザリアのデータ(願い・部品・デザリアのスキル)と文を 1 か所から書く。
出力: data/mmmo/rpg/desaria/wishes/<願い>.json、data/mmmo/rpg/desaria/parts/<部品>.json、data/mmmo/rpg/skills/desaria_*.json、
assets/mmmo/lang/ja_jp.json の該当の行。
作り直し(2026-11-13): 部品 = リソースで買う能力(パッシブ = 条件つきか常に効く量、スキル = 固有スキル。欠点(体力を払う・夜だけ・瀕死の時だけ)のある形は安い)。
願いには、補正を上げやすいステータス・銘とモチーフ名の候補・奥義の型・最後の形態の隠し条件を持たせる。
名前は自前(依頼者の資料の原作の名前と固有能力は使わない: 指示書)。数値は私(AI)の判断の初期値。
願いの並びと色は desaria/Wish.java、伸ばす物の種類は desaria/DesariaStat.java、ステータスの名前は playerclass/Stat.java と揃える。
"""
import glob
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')

# 伸ばす物: 名前 → (表示の文, 説明の中の言い方)
STATS = {
    'attack': ('攻撃力 +%s%%', '攻撃力 +{}%'), 'spell': ('魔力 +%s%%', '魔力 +{}%'),
    'crit_chance': ('クリティカル率 +%s%%', 'クリティカル率 +{}%'), 'crit_damage': ('クリティカル倍率 +%s%%', 'クリティカル倍率 +{}%'),
    'hp': ('最大HP +%s%%', '最大HP +{}%'), 'low_hp_reduction': ('瀕死の時、受ける傷 −%s%%', '瀕死の時に受ける傷 −{}%'),
    'reduction': ('受ける傷 −%s%%', '受ける傷 −{}%'), 'guard_cost': ('ガードの消費 -%s%%', 'ガードの消費 -{}%'),
    'speed': ('移動速度 +%s%%', '移動速度 +{}%'), 'evasion': ('回避率 +%s%%', '回避率 +{}%'),
    'heal': ('回復量 +%s%%', '回復量 +{}%'), 'mana': ('最大マナ +%s%%', '最大マナ +{}%'), 'mana_regen': ('マナの回復 +%s%%', 'マナの回復 +{}%'),
    'vel': ('ヴェルの獲得 +%s%%', 'ヴェルの獲得 +{}%'), 'drop': ('落とし物の確率 +%s%%', '落とし物の確率 +{}%'),
    'status_duration': ('状態異常の持続 +%s%%', '状態異常の持続 +{}%'), 'status_damage': ('状態異常の敵へ与える傷 +%s%%', '状態異常の敵へ与える傷 +{}%'),
    'cooldown': ('クールタイム -%s%%', 'クールタイム -{}%'), 'ultimate': ('奥義の威力 +%s%%', '奥義の威力 +{}%'), 'gauge': ('奥義ゲージの増える量 +%s%%', '奥義ゲージの増える量 +{}%'),
}

# 願い: 名前 → (表示名, 注釈(伸びるもの。指示書), レベル 1 つごとの成長, 行動の集計からの傾向の重み)
WISHES = {
    'strike': ('一撃', '奥義、単発火力、クリティカル', {'crit_damage': 0.005, 'attack': 0.003}, {'ultimate': 8, 'skill': 1, 'hit.sword': 0.05, 'hit.spear': 0.05, 'hit.dagger': 0.05}),
    'tenacity': ('不屈', '最大HP、耐久、瀕死時の粘り', {'hp': 0.003, 'low_hp_reduction': 0.002}, {'hurt': 1}),
    'guard': ('守護', '防御、ガード、パリィ、味方の保護', {'reduction': 0.001, 'guard_cost': 0.003}, {'parry': 6}),
    'freedom': ('自由', '移動、ドッジ、騎獣', {'speed': 0.001, 'evasion': 0.001}, {'dodge': 3}),
    'bond': ('絆', '回復、支援、NPCとの親交', {'heal': 0.003, 'mana': 0.003}, {'revive': 40}),
    'inquiry': ('探究', '属性、魔法、探索、隠し要素', {'spell': 0.003, 'mana_regen': 0.005}, {'hit.staff': 0.3, 'skill': 1.5}),
    'wealth': ('富', '金策、生産、取引', {'vel': 0.003, 'drop': 0.003}, {'kill': 1}),
    'dominion': ('支配', '状態異常、召喚、テイム', {'status_duration': 0.003, 'status_damage': 0.002}, {'skill': 2, 'hit.bow': 0.2}),
}

# 型(desaria/Form。名前と、型を選ぶ画面の説明。依頼者の決定 2026-11-13: 孵化の時に本人が選び、後から変えられない)
FORMS = {
    # 2026-11-19 デザリアの作り直し: 武器と防具は物として出さず、装備に宿る。操作は全部 Q
    'arms': ('武器', '権能のゲージが満ちて Q を押すと、持っている武器に異次元の裂け目から宿り、権能が始まる。権能の効き目の間だけ武器がデザリアの姿になり、きらめく。宿っている間はスキルのマナとクールタイムが半分、奥義のゲージが 200%。効き目が切れてから 60 秒は、ゲージが溜まらず放てない。どの武器にでも宿れる。'),
    'armor': ('防具', '権能のゲージが満ちて Q を押すと、今着ている胸の防具に宿り、権能が始まる。権能の効き目の間だけ防具一式がデザリアの姿になり、ドッジとガードのマナを使わない。効き目が切れてから 60 秒は、ゲージが溜まらず放てない。'),
    'field': ('領域', '権能のゲージが満ちて Q を押すと、その場に陣を張る(長さと広さは権能ごと)。陣の中の味方と敵に権能が弱く効き、節目の能力値は陣の中の味方に掛かる。長く押すほど狭く強い(半径 2/3・150% → 自分に付いて動く 3・200%)。'),
    'morph': ('変身', '権能のゲージが満ちて Q を押すと、獣に変身する(長さは権能ごと。もう一度 Q で解ける)。変身の間だけ権能が強く効く。左クリックが獣の攻撃、スキル 1〜4 が獣の技、速さと体力が上がる。変身の間はマナが毎秒 最大マナの 3% ずつ減り、尽きると解ける(始めるには 15% 要る)。'),
}
SKILL_COST = 4   # 形態 2・3 の増え幅(4)で取れる(2026-11-16)

# きっかけ: 名前 → 説明の頭({sec} = 効く秒)
TRIGGERS = {
    'always': '常に、', 'on_skill': 'スキルを使った後 {sec} 秒、', 'on_ultimate': '奥義を使った後 {sec} 秒、', 'on_hurt': '傷を受けた後 {sec} 秒、',
    'on_parry': 'パリィの後 {sec} 秒、', 'on_dodge': 'ドッジの後 {sec} 秒、', 'on_kill': '敵を倒した後 {sec} 秒、',
    'low_hp': '瀕死(体力 3 割以下)の間、', 'full_hp': '万全(体力 9 割以上)の間、', 'aura': '自分と半径 {radius} の仲間の',
}

# 型を強めるパッシブ(依頼者の指示 2026-11-14: 進化で得るパッシブはデザリアを強める物。前の「本人の能力値を上げる」副効果・主効果は置き換え。
# 武具と鎧装は数値を伸ばすだけでなく動きが変わる物)。願いを問わず、その型の人だけに候補として出る。中身は desaria/FormPassives。
# 名前 → (型, 表示名, 説明)
PASSIVES = {}   # 型を強めるパッシブは消した(2026-11-19: デザリアの作り直し)
PASSIVE_COST = 4


# 願いごとの追加: 補正を上げやすいステータス(Stat の名前 → 重み)、銘の候補(言葉)、モチーフ名の候補、奥義の型、隠し条件の候補
WISH_EXTRA = {
    'strike': ({'str': 1.0, 'dex': 0.6}, ['穿光', '断空', '烈火', '一閃', '破軍', '轟雷'], ['カラドボルグ', 'ブリューナク', 'ヴァジュラ', 'アロンダイト', 'ハルペー', 'クラウ・ソラス'], 'strike', ['ultimate:15', 'kill_low:20']),
    'tenacity': ({'def': 1.0, 'str': 0.5}, ['不倒', '鉄心', '堅忍', '巌', '金剛', '鋼魂'], ['ヘラクレス', 'アキレウス', 'ジークフリート', 'ベオウルフ', 'ヘクトル', 'スサノオ'], 'state', ['kill_low:20', 'hurt:800']),
    'guard': ({'def': 1.0, 'agi': 0.3}, ['守護', '城壁', '盾守', '護法', '堅陣', '不落'], ['アンキレ', 'スヴェル', 'プリドウェン', 'ヤタノカガミ', 'ガラハッド', 'アイアース'], 'state', ['parry:200', 'hurt:800']),
    'freedom': ({'agi': 1.0, 'dex': 0.5}, ['疾風', '天翔', '流星', '飛燕', '風神', '迅雷'], ['ヘルメス', 'スレイプニル', 'タラリア', 'ペガサス', 'フレスベルグ', 'ケツァルコアトル'], 'strike', ['dodge:400', 'kill_low:20']),
    'bond': ({'int': 0.8, 'def': 0.5}, ['慈雨', '結縁', '癒光', '和合', '連理', '陽だまり'], ['イズン', 'アスクレピオス', 'ブリギッド', 'ヘスティア', 'エイル', 'ユグドラシル'], 'summon', ['revive:10', 'skill:300']),
    'inquiry': ({'int': 1.0, 'dex': 0.4}, ['叡智', '星読', '秘奥', '真理', '魔導', '天眼'], ['ミーミル', 'トート', 'ソロモン', 'ヘカテ', 'ノルン', 'メルリン'], 'field', ['skill:400', 'ultimate:15']),
    'wealth': ({'dex': 1.0, 'agi': 0.4}, ['黄金', '豊穣', '福運', '財宝', '千両', '満月'], ['ファフニール', 'アンドヴァリ', 'ミダス', 'フォルトゥナ', 'プルトス', 'ダイコク'], 'summon', ['kill:1500', 'skill:300']),
    'dominion': ({'int': 0.8, 'str': 0.5}, ['支配', '呪縛', '冥府', '傀儡', '魔眼', '覇道'], ['ヘル', 'キルケー', 'モルガン', 'アラクネ', 'リリス', 'ロキ'], 'field', ['skill:400', 'kill:1500']),
}
# 武器の形 → 銘の後ろの字
KINDS = {'sword': '剣', 'staff': '杖', 'spear': '槍', 'dagger': '刃', 'bow': '弓',
         # 武器を使わない型は、名前に型の字が入る(Desarias.kindKey)
         'form_armor': '鎧', 'form_field': '域', 'form_morph': '化'}
# 奥義 → 名前の頭の言葉(《言葉、モチーフ》)
ULT_WORDS = {'sword_ultimate': '断ち斬れ', 'spear_ultimate': '穿ち貫け', 'assassin_ultimate': '影を絶て', 'archer_ultimate': '星を射よ',
             'starburst': '星よ爆ぜよ', 'ult_state': '昂ぶれ', 'ult_field': '裁け', 'ult_summon': '来たれ'}
# デザリアのアクティブスキル(24)は消した(依頼者の決定 2026-11-19: デザリアの作り直し。主役は Q の権能)
# 契約(デザリア全体の決まり。依頼者の決定 2026-11-16: 欠点はスキルごとでなく、選んだ 1 つが全部のデザリアのスキルに掛かる。判定は skill/Flaws、倍率は DesariaSkills.RULES)
RULE_COST = 2
# 進化の強める向き(依頼者の決定 2026-11-20。形態 2・4・6。働きは desaria/Breaks の grown)
GROWTHS = {
    'long': ('長く', '権能の効き目の長さ +20%(時止めの武器は、止められる数 +1)。'),
    'strong': ('強く', '権能の強さ +20%(傷の量・止める長さ・立ち上がる体力など。権能ごとに違う)。'),
    'gauge': ('溜まりやすく', 'Q のゲージの溜まり +20%。'),
}
# 節目の能力値(形態 3・5・7 で +10%・15%・20%)
BOOST_STATS = {'str': '筋力', 'int': '知力', 'dex': '技量', 'def': '防御', 'agi': '敏捷'}

# 権能(依頼者の決定 2026-11-18・19。働きは desaria/Breaks。今は一撃と不屈の、武器と防具の形)。
# 名前 → (願い, 表示名, 名前に入る字, 武器の形, 防具の形)
BREAKS = {
    'reverse': ('strike', '逆因果', '逆理', '10 秒の間、通常攻撃は振る前に傷が入る(見ている敵へ。16 マスまで届く)。',
                '10 秒の間、敵が技を構えた瞬間に、その敵の攻撃力の半分を敵が先に受ける。'),
    'inherit': ('strike', '死の継承', '継死', '15 秒の間に倒した敵は、もう一度倒された扱いになる(自分の経験値・ヴェル・落とし物・依頼の数が 2 回分。ボスは除く)。',
                ''),   # 防具の形は無い(依頼者の決定 2026-11-20)
    'certain': ('strike', '確定', '必定', '3 秒の間、全ての攻撃がクリティカルになり、防御を無視する。', '3 秒の間、受ける傷が全て 1 になる。'),
    'rewind': ('tenacity', '巻き戻し', '巻戻し', '直前 3 秒の自分の攻撃が、もう一度全部起きる。', '20 秒の間に倒れる傷を受けると、5 秒前の自分(位置・体力・マナ・状態異常)に戻る。'),
    'delay': ('tenacity', '遅延', '遅延', '5 秒の間、攻撃の動きが 300% 速になる。', '10 秒の間、敵から受けた傷が 3 秒遅れて来る。その間に攻撃してきた敵を倒せば、その傷は消える。'),
    'stop': ('tenacity', '時止め', '刻止め', '攻撃した敵の時を 3 秒止める。3 体まで(30 秒で終わる。ボスは止まる時間が半分)。', '3 秒の間、無敵(動ける)。'),
    # 2026-11-20: 残りの願い 6 つ(働きは desaria/BreakWishes)。反転と等価は武器の形が無い
    'revert': ('guard', '反転', '反転', '', '10 秒の間に最初に受けた攻撃の傷が、回復になる。'),
    'shield': ('guard', '盾化', '堅壁', '15 秒の間に倒した敵が、その場に 10 秒 盾として残る(近くの味方の受ける傷が半分・敵の弾を止める)。', '15 秒の間、受けた攻撃が盾になり、次の攻撃を 1 回止める(3 つまで)。'),
    'equal': ('guard', '等価', '等価', '', '10 秒の間、受けた傷の分だけマナが増える。'),
    'behind': ('freedom', '背後', '背理', '10 秒の間、攻撃を当てると敵の背後へ出る(1 秒に 1 度)。', '15 秒の間、ドッジすると攻撃してきた敵の背後へ出る。'),
    'weightless': ('freedom', '無重', '浮遊', '10 秒の間、空中で当てた攻撃が周りの敵にも半分入る。', '20 秒の間、壁を歩ける(壁に向かって進むと登る。しゃがむと張り付く)。'),
    'blink': ('freedom', '縮地', '縮地', '10 秒の間、通常攻撃を振ると、狙った敵(16 マスまで)との間を一瞬で詰める。', '15 秒の間、ドッジすると見ている方へ 8 マス一瞬で離れる。'),
    'share': ('bond', '分け合い', '共命', '10 秒の間、自分の一撃が、近く(8 マス)の仲間の攻撃力でももう一度入る(半分)。', '15 秒の間、自分の防具の守り(受ける傷の軽減)を近くの仲間も持つ。'),
    'borrow': ('bond', '借用', '借理', '一番近い仲間のスキルのクールタイムを肩代わりする(仲間はすぐ使え、自分の同じ枠が待つ)。', '15 秒の間、近くの仲間に掛かった強化を自分にも写す。'),
    'oath': ('bond', '誓約', '誓約', '一番近い仲間を指名する。2 分の間、その仲間が倒した敵は自分が倒した扱いにもなる(経験値・ヴェル・落とし物)。', '30 秒の間、仲間が倒れると、距離に関係なく自分の体力を半分渡してすぐ起こす。'),
    'ransom': ('wealth', '身代金', '贖金', 'ヴェル(雑魚 100 体ぶん)を払い、次の一撃が 300% になる。', '1 分の間、倒れる傷を受けると、ヴェル(1 レベル分の稼ぎの 500%)を払って体力 3 割で耐える。'),
    'invest': ('wealth', '投資', '前借', '30 秒の間、レベル +10(能力値と装備の効き。上のレベルの装備も効く)。終わると本当のレベルが 5 下がる。', 'ヴェル(1 レベル分の稼ぎの 300%)を払い、最大HPの 3 割のヴェルの盾(吸収)が付く。'),
    'turn': ('dominion', '同士討ち', '離反', '10 秒の間、当てた敵の狙いが他の敵へ向く(5 秒)。', '15 秒の間、自分への攻撃が曲がり、攻撃した敵の近くの敵に当たる。'),
    'forbid': ('dominion', '禁止', '禁忌', '10 秒の間、当てた敵は、その時使っていた技を 1 分使えなくなる。', '20 秒の間、一度受けた種類の攻撃(近接・飛び道具)を 10 秒 受けなくなる。'),
    'thrall': ('dominion', '隷属', '隷属', '10 秒の間、当てた敵が 10 秒 味方になる(ボスは除く)。', '20 秒の間、自分よりレベルの低い敵は自分を狙えず、攻撃も効かない。'),
}
# 単純な権能(依頼者の決定 2026-11-23「もっと時間限定の分かりやすい効果」。Java の desaria/SimpleBreaks)。上の BREAKS は前の権能の文(SimpleBreaks.ENABLED = false の時)。
# 背後・縮地は前のまま。長さは SimpleBreaks.SECONDS と同じ値。(攻め = 武器、守り = 防具、陣 = 両方を半分の強さで陣の中の味方全員に、変身 = 両方を自分に)
SIMPLE_ON = True
SIMPLE_SECONDS = {'inherit': 30, 'certain': 20, 'stop': 20, 'oath': 30}   # ほかは 25 秒
SIMPLE = {
    'reverse': ('通常攻撃が、見ている敵へ 16 マスまで届く。', '受けた傷の半分を、攻撃してきた敵へ跳ね返す。'),
    'inherit': ('倒した敵の経験値・ヴェル・落とし物が 200% (ボスは除く)。', '敵を 1 体倒すごとに、体力が 10% 回復する。'),
    'certain': ('クリティカル率 +50%。', '受ける傷 −50%。'),   # 攻め: 全部クリティカル → クリティカル率 +50%(依頼者の指示 2026-11-24)
    'rewind': ('当てた攻撃の 30% が、少し後にもう一度入る。', '倒れる傷を 1 回だけ無かったことにし、体力 50% で耐える。'),
    'delay': ('攻撃速度 +50%。', '周り 8 マスの敵の動きが遅くなる。'),
    'stop': ('当てた敵が 2 秒止まる(1 体 1 回。ボスは半分)。', '怯まず押し返されない。受ける傷 −30%。'),
    'revert': ('与えた傷の 10% だけ体力が回復する。', '受けた傷の 30% が、体力の回復になる。'),
    'shield': ('攻撃を当てるたび、次に受ける一撃が半分になる。', '受ける傷 −40%。'),
    'equal': ('スキル(魔法)のマナの減りが半分。', '受けた傷の分だけマナが増える。'),
    'weightless': ('高く跳べる。空中で当てた攻撃 +50%。', '落ちても傷を受けない。壁を歩ける。'),
    'share': ('自分と近く(8 マス)の仲間の攻撃 +20%。', '自分と近く(8 マス)の仲間の受ける傷 −20%。'),
    'borrow': ('自分と近く(8 マス)の仲間のスキルのクールタイムが 200% の速さで減る。', '近くの仲間に掛かった強化を、自分にも写す。'),
    'oath': ('近く(32 マス)の仲間が倒した敵の報酬(経験値・ヴェル・落とし物)も自分に入る。', '自分と近く(8 マス)の仲間の体力が、毎秒 2% 回復する。'),
    'ransom': ('ヴェル(雑魚 100 体ぶん)を払い、攻撃 +50%。', '倒れる傷を 1 回だけ、ヴェル(1 レベル分の稼ぎの 500%)を払って体力 3 割で耐える。'),
    'invest': ('能力値 +20%。終わった後の 30 秒は −10%。', 'ヴェル(1 レベル分の稼ぎの 300%)を払い、最大HP +30%。'),
    'turn': ('当てた敵が 5 秒、ほかの敵を狙う(ボスは除く)。', '自分を狙う敵の 3 割が、5 秒ほかの敵を狙う(ボスは除く)。'),
    'forbid': ('当てた敵は 5 秒、技を使えない。', '飛び道具を受けない。'),
    'thrall': ('当てた敵(ボス以外)が 10 秒、味方になる(1 体 1 回)。', '自分よりレベルの低い敵に狙われない。'),
}
# 陣の長さ(秒)・陣の半径・変身の長さ(秒)。Java の Breaks.FORM_TIME と同じ並び・同じ値にする(依頼者の指示 2026-11-20: 効果によって個別に)
FORM_TIME = {
    'reverse': (15, 10, 30), 'inherit': (25, 12, 40), 'certain': (20, 10, 20), 'rewind': (20, 12, 30), 'delay': (20, 12, 20), 'stop': (10, 8, 10),
    'revert': (15, 10, 30), 'shield': (30, 10, 30), 'equal': (25, 12, 40),
    'behind': (20, 14, 30), 'weightless': (15, 10, 40), 'blink': (10, 12, 20),
    'share': (20, 12, 30), 'borrow': (30, 14, 40), 'oath': (30, 12, 40),
    'ransom': (30, 12, 60), 'invest': (30, 14, 20),
    'turn': (10, 10, 20), 'forbid': (15, 10, 20), 'thrall': (15, 10, 15),
}
# 権能の領域(陣の中・弱い。20 秒。押した長さで狭く強く、最大まで溜めると自分に付く)と変身(変身の間・強い)の形(依頼者の決定 2026-11-18・20)
BREAK_FORMS = {
    'reverse': ('陣の中の味方の通常攻撃は、振る前に見ている敵へ半分の傷が入る。', '獣の攻撃が外れても、見ている敵(届く距離の 200% まで)に当たる。'),
    'inherit': ('陣の中で倒れた敵の場所に墓標が立ち、近く(8 マス)の敵の攻撃を引きつける(壊れるか 30 秒で消える)。', '変身の間に倒した数だけ命が増え(5 つまで)、倒れる傷を受けても命を 1 つ使って体力 3 割で耐える。'),
    'certain': ('陣の中の味方のクリティカル率 +20%。', '変身の間、クリティカル率が 40% より下がらない。'),
    'rewind': ('陣の中の敵は 5 秒ごとに、陣に入った時の場所へ戻される(ボスは除く)。', '変身を解いた時、変身の間に受けた傷が全部戻る。'),
    'delay': ('陣の中の味方の攻撃速度 +50%。', '変身の間、周り 16 マスの敵の動きと攻撃がとても遅くなる。'),
    'stop': ('陣に入った敵は 1 秒止まる(1 体 1 度。ボスは半分)。', '変身した瞬間、周り 24 マスの自分以外の全てが 2 秒止まる(ボスは半分)。'),
    'revert': ('陣の中の味方それぞれ、最初に受けた攻撃の傷が 1 回だけ回復になる。', '変身の間、自分の攻撃は背後から当たった扱い(+30%)、敵の攻撃は正面で受けた扱い(−30%)。'),
    'shield': ('陣の縁が壁になる。外から入る敵の弾は消え、外の敵は押し返される(味方は通れる)。', '体が城壁になる。遅くなる代わりに、正面からの攻撃を全て止める。'),
    'equal': ('陣の中の味方は、受けた傷の半分だけマナが増える。', '体力とマナが 1 つの器になる(受ける傷を先にマナで受ける)。'),
    'behind': ('陣の中でドッジすると、見ている場所へ一瞬で移れる(陣の中だけ)。', '獣の攻撃のたびに、敵の背後へ移ってから当たる。'),
    'weightless': ('陣の中は重さが無い。敵は浮いて動けず、味方は高く跳べる。', '空中に立てる(落ちない。しゃがむと降りる)。壁も歩ける。'),
    'blink': ('陣の中の敵が中心へ引き寄せられる(ボスは除く)。', '獣の攻撃が、見えている敵の全部(16 マス・8 体まで)に届く。'),
    'share': ('陣の中の味方は、誰か 1 人でも立っている限り倒れない(体力 1 で止まる)。', '近くの仲間 1 人ごとに、自分の攻撃 +10%(+40% まで)。'),
    'borrow': ('陣の中の全員の強化が、全員に掛かる。', '変身の間、近くの仲間に掛かった強化を自分にも写す。'),
    'oath': ('陣の中で倒れた味方は、その場で起き上がる(1 人 1 回)。', '仲間全員の居場所が光って見え、ドッジすると一番近い仲間の所へ跳ぶ。'),
    'ransom': ('置く時に持ち主がヴェル(雑魚 100 体ぶん)を払うと、陣の中の味方の攻撃が 150%。陣の中の味方が倒れる傷を受けると、持ち主のヴェル(1 レベル分の稼ぎの 500%)で耐える(体力 3 割)。', '変身の間、毎秒ヴェル(雑魚 50 体ぶん)を払うと、減ったマナが戻る(ヴェルで変身が続く)。'),
    'invest': ('陣の中の味方はレベル +1。', '変身の間、レベル +5。解くと本当のレベルが 3 下がる。'),
    'turn': ('陣の中の敵どうしが攻撃し合う。', '変身の間、当てた敵の狙いが他の敵へ向く。'),
    'forbid': ('陣の中の敵は大技(重い攻撃)を使えない。', '変身の間、当てた敵は 10 秒 技を一切使えず、ふつうの攻撃だけになる。'),
    'thrall': ('陣の中で倒れた敵(本作の敵・ボス以外)が、10 秒 味方として起き上がる(報酬は無い)。', '変身の間、当てた敵が 10 秒 味方になる(ボスは除く)。'),
}
# きっかけ → (説明, 名前に入る字)。Q のゲージが溜まる行動(溜まる量は Breaks.TRIGGERS)
# 溜まりやすさ(Breaks.TRIGGERS。達成しやすい物ほど少ない)
BREAK_EASE = {'crit': '1 回 10', 'guard': '1 回 8', 'low': '1 回 10', 'kill': '1 体 12', 'skill': '1 回 8', 'dodge': '1 回 10', 'air': '1 回 15',
              'parry': '1 回 25', 'vel': '雑魚 1 体ぶんで 8、1 回で 40 まで', 'mana': '最大マナぶんで 40'}
BREAK_TRIGGERS = {
    'dodge': ('ドッジするたび', '残影'), 'guard': ('ガードで受けるたび', '堅盾'), 'parry': ('パリィするたび', '閃き'), 'crit': ('クリティカルが出るたび', '一点'),
    'skill': ('スキルを使うたび', '詠唱'), 'kill': ('敵を倒すたび', '葬送'), 'air': ('空中で敵に当てるたび', '天翔'), 'low': ('体力 4 割以下で、傷を与えるか受けるたび', '瀬戸際'),
    'vel': ('ヴェルを得るたび(多いほど多く)', '黄金'), 'mana': ('マナを使うたび(多いほど多く)', '魔泉'),   # 2026-11-20
}


def pct(v):
    s = ('%.2f' % (v * 100)).rstrip('0').rstrip('.')
    return s


def dump(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write('\n')


# 職の極めの組み替え(依頼者の決定 2026-11-16: デザリアの進化(形態 2・4・6)で源・条件・効果のうち 1 つを差し替える)。
# 中身は playerclass/Mastery(名前はそこの enum と同じ)。部品はリソースを使わない(候補ごとに 1 つ付く)。
MASTERY_SOURCES = {
    'walk_speed': '移動速度', 'def': '防御', 'dex': '技量', 'str': '筋力', 'int': '知力', 'agi': '敏捷', 'crit_damage': 'クリティカル倍率',
    'poison': '毒', 'attack_speed': '攻撃速度', 'spell_cost': 'スキルのマナ軽減', 'melee_raw': '固定の傷', 'thorns': '反撃・反射',
    'max_hp': '最大HP', 'mana_regen': 'マナ回復', 'life_steal': '体力吸収', 'melee_pct': '通常攻撃の傷 %', 'spell_pct': 'スキルの傷 %',
}
# 名前 → (表示, 顕現の間のゆるみ)
MASTERY_CONDS = {
    'air': ('空中から当てる', '跳び上がる途中も数える'),
    'behind': ('背後から当てる', '横からも数える'),
    'poisoned': ('毒の付いた敵', '毒以外の状態異常も数える'),
    'far': ('20 マス以上離れた敵', '15 マスから'),
    'chain': ('同じ敵へ続けて当てる(5 回で満)', '重なりが消えるまで 200%'),
    'skill': ('スキルで当てる', 'スキルの後 3 秒の通常攻撃も数える'),
    'always': ('いつも', 'ゆるむ物なし'),
    'dagger': ('短剣の通常攻撃', '剣も数える'),
}
# 名前 → (部品の表示, 効果の文(%s = 量))
MASTERY_EFFECTS = {
    'damage': ('与える傷', '与える傷 +%s'),
    'leech': ('吸収', '当てた傷の %s を体力へ'),
    'shield': ('守護', '当てた後 3 秒、受ける傷 −%s'),   # 2026-12-08: 言語の「守護」に揃えた(用語の統一)
    'thorns': ('返し', '挑発の間、受けた傷の %s を相手へ返す'),
    'heal': ('癒しの分け', '回復した量の %s を近くの仲間へ'),
    'mana': ('マナの分け', 'スキルで近くの仲間のマナ(賢者の量の %s)'),
}
MASTERY_DRAWBACKS = {
    'none': 'なし', 'ground': '地上で当てた傷 −%s', 'front': '正面から当てた傷 −%s', 'immune': '毒の効かない敵へ −%s',
    'near': '8 マス以内の敵へ −%s', 'decay': '2 秒当てないと重なりが消える', 'low_mana': '最大マナ −%s', 'slow': '移動速度 −%s',
    'weak': '自分の与える傷 −%s', 'frail': '最大HP −%s',
}
MASTERY_PLUS = 3
MASTERY_MENU = {
    'mmmo.menu.mastery': '極め',
    'mmmo.mastery.none': '極めの無い職',
    'mmmo.mastery.tip.title': '職の極め %s',
    'mmmo.mastery.tip.source': '源: %s(付与 4.5 行で 100%%)',
    'mmmo.mastery.tip.cond': '条件: %s',
    'mmmo.mastery.tip.effect': '効果: %s',
    'mmmo.mastery.tip.drawback': '欠点: %s',
    'mmmo.mastery.tip.sprout': '芽(基本職): 上限 +10%%・欠点なし',
    'mmmo.mastery.tip.resonant': '共鳴(願いと職が合う): 欠点が半分',
    'mmmo.mastery.tip.loose': '顕現の間: %s',
    'mmmo.mastery.tip.armor': '鎧装: 欠点なし・上限 −5%%',
    'mmmo.mastery.tip.morph': '変身: 極め度 100%% 扱い・マナの減り 150%%',
    'mmmo.mastery.tip.final': '極め度 100%%: 最終スキルの代償 −5 → −3',
    'mmmo.mastery.tip.rewrite': 'デザリアの進化(形態 2・4・6)で組み替えられる',
}


def mastery(lang):
    n = 0
    for k, v in MASTERY_MENU.items():
        lang[k] = v
    for sid, name in MASTERY_SOURCES.items():
        lang['mmmo.mastery.source.' + sid] = name
        pid = 'mastery_src_' + sid
        dump(os.path.join(RPG, 'desaria/parts', pid + '.json'), dict(slot='mastery', wish='', cost=0))
        lang['desaria.mmmo.part.' + pid] = '極めの源「%s」' % name
        lang['desaria.mmmo.part.%s.desc' % pid] = '職の極めの源を「%s」の付与に組み替える。' % name
        n += 1
    for cid, (name, loose) in MASTERY_CONDS.items():
        lang['mmmo.mastery.cond.' + cid] = name
        lang['mmmo.mastery.cond.%s.loose' % cid] = loose
        pid = 'mastery_cond_' + cid
        dump(os.path.join(RPG, 'desaria/parts', pid + '.json'), dict(slot='mastery', wish='', cost=0))
        lang['desaria.mmmo.part.' + pid] = '極めの条件「%s」' % name
        lang['desaria.mmmo.part.%s.desc' % pid] = '職の極めの条件を「%s」に組み替える(欠点も条件に合わせて変わる)。' % name
        n += 1
    for eid, (name, text) in MASTERY_EFFECTS.items():
        lang['mmmo.mastery.effect.' + eid] = text
        pid = 'mastery_eff_' + eid
        dump(os.path.join(RPG, 'desaria/parts', pid + '.json'), dict(slot='mastery', wish='', cost=0))
        lang['desaria.mmmo.part.' + pid] = '極めの効果「%s」' % name
        lang['desaria.mmmo.part.%s.desc' % pid] = '職の極めの効果を「%s」に組み替える(攻め役と支え役の間では変わらない)。' % (text % '上限 × 極め度')
        n += 1
    for did, text in MASTERY_DRAWBACKS.items():
        lang['mmmo.mastery.drawback.' + did] = text
    for i in range(1, MASTERY_PLUS + 1):
        pid = 'mastery_plus_%d' % i
        dump(os.path.join(RPG, 'desaria/parts', pid + '.json'), dict(slot='mastery', wish='', cost=0))
        lang['desaria.mmmo.part.' + pid] = '極めの源 +' + ('' if i == 1 else str(i))
        lang['desaria.mmmo.part.%s.desc' % pid] = '職の極めの源を、付与 1 行ぶん足す(%d つまで)。' % MASTERY_PLUS
        n += 1
    return n


def main():
    lang = json.load(open(LANG, encoding='utf-8'))
    parts_count = [0]
    for old in glob.glob(os.path.join(RPG, 'desaria/*/*.json')):
        os.remove(old)
    for stat, (text, _) in STATS.items():
        lang['desaria.mmmo.stat.' + stat] = text
    for form, (name, desc) in FORMS.items():
        lang['desaria.mmmo.form.' + form] = name
        lang['desaria.mmmo.form.%s.desc' % form] = desc
    for wish, (name, note, growth, records) in WISHES.items():
        assert all(s in STATS for s in growth), wish
        stats, titles, motifs, ult, hidden = WISH_EXTRA[wish]
        tids = ['%s_%d' % (wish, i) for i in range(len(titles))]
        mids = ['%s_%d' % (wish, i) for i in range(len(motifs))]
        dump(os.path.join(RPG, 'desaria/wishes', wish + '.json'),
             dict(growth=growth, records=records, stats=stats, titles=tids, motifs=mids, ultimate=ult, hidden=hidden))
        for tid, t in zip(tids, titles):
            lang['desaria.mmmo.title.' + tid] = t
        for mid, m in zip(mids, motifs):
            lang['desaria.mmmo.motif.' + mid] = m
        lang['desaria.mmmo.wish.' + wish] = name
        lang['desaria.mmmo.wish.%s.desc' % wish] = note
    for kind, ch in KINDS.items():
        lang['desaria.mmmo.kind.' + kind] = ch
    for ult, word in ULT_WORDS.items():
        lang['desaria.mmmo.ult_word.' + ult] = word
    # デザリアのアクティブスキルは消した(2026-11-19)。契約の部品 rule_<形>
    for old in glob.glob(os.path.join(RPG, 'skills/desaria_*.json')):
        os.remove(old)
    # 契約は消した(依頼者の決定 2026-11-20)。代わりに進化の強める向き(形態 2・4・6)と節目の能力値(形態 3・5・7)
    for old in glob.glob(os.path.join(RPG, 'desaria/parts/rule_*.json')):
        os.remove(old)
    for k in [k for k in lang if k.startswith('desaria.mmmo.part.rule_') or k == 'mmmo.menu.desaria.focus.rule']:
        del lang[k]
    lang['mmmo.menu.desaria.focus.grow'] = '権能を強める'
    lang['mmmo.menu.desaria.focus.boost'] = '節目: 能力値を上げる'
    for way, (name, desc) in GROWTHS.items():
        pid = 'grow_' + way
        dump(os.path.join(RPG, 'desaria/parts', pid + '.json'), dict(slot='grow', wish='', cost=0))
        lang['desaria.mmmo.part.' + pid] = name
        lang['desaria.mmmo.part.%s.desc' % pid] = desc
        parts_count[0] += 1
    for stat, sname in BOOST_STATS.items():
        for pct in (10, 15, 20):
            pid = 'boost_%s_%d' % (stat, pct)
            dump(os.path.join(RPG, 'desaria/parts', pid + '.json'), dict(slot='boost', wish='', cost=0))
            lang['desaria.mmmo.part.' + pid] = '%s +%d%%' % (sname, pct)
            lang['desaria.mmmo.part.%s.desc' % pid] = '顕現している間(武器 = 宿っている間、防具 = 権能で胸に宿っている間、変身 = 変身の間、領域 = 陣の中の味方)、振った%sの点 +%d%%。' % (sname, pct)
            parts_count[0] += 1
    # 権能ときっかけ(部品 break_<名前>・trigger_<名前>。孵化で自動で付く: Breaks.ensure)
    for old in glob.glob(os.path.join(RPG, 'desaria/parts/break_*.json')):
        if os.path.basename(old)[6:-5] not in BREAKS:
            os.remove(old)   # 消した権能(看破 2026-11-20)
    for k in [k for k in lang if k.startswith('desaria.mmmo.break.insight') or k.startswith('desaria.mmmo.part.break_insight')]:
        del lang[k]
    for bid, (wish, name, title, arms, armor) in BREAKS.items():
        assert wish in WISHES, bid
        pid = 'break_' + bid
        dump(os.path.join(RPG, 'desaria/parts', pid + '.json'), dict(slot='break', wish=wish, cost=0))
        lang['desaria.mmmo.break.' + bid] = name
        lang['desaria.mmmo.break.%s.title' % bid] = title
        ft, fr, mt = FORM_TIME[bid]
        field_txt = '%s(陣 %d 秒・半径 %d)' % (BREAK_FORMS[bid][0], ft, fr)
        morph_txt = '%s(変身 %d 秒)' % (BREAK_FORMS[bid][1], mt)
        if SIMPLE_ON and bid in SIMPLE:
            sec = SIMPLE_SECONDS.get(bid, 25)
            sa, sd = SIMPLE[bid]
            arms = ('%d 秒の間、%s' % (sec, sa)) if arms else ''
            armor = ('%d 秒の間、%s' % (sec, sd)) if armor else ''
            field_txt = '%d 秒の間、陣の中の味方全員に、次の両方が半分の強さで掛かる(確率の物は半分の確率)。%s / %s(半径 %d)' % (sec, sa, sd, fr)
            morph_txt = '%d 秒の間、変身した自分に次の両方が掛かる。%s / %s' % (sec, sa, sd)
        lang['desaria.mmmo.break.%s.arms' % bid] = arms
        lang['desaria.mmmo.break.%s.armor' % bid] = armor
        lang['desaria.mmmo.break.%s.field' % bid] = field_txt
        lang['desaria.mmmo.break.%s.morph' % bid] = morph_txt
        lang['desaria.mmmo.part.' + pid] = '権能「%s」' % name
        lang['desaria.mmmo.part.%s.desc' % pid] = 'Q のゲージが満ちると、Q で放つ。\n武器: %s\n防具: %s\n領域: %s\n変身: %s' % (arms or '(無い。武器のデザリアには生まれない)', armor or '(無い。防具のデザリアには生まれない)', field_txt, morph_txt)
        parts_count[0] += 1
    for tid, (desc, title) in BREAK_TRIGGERS.items():
        pid = 'trigger_' + tid
        dump(os.path.join(RPG, 'desaria/parts', pid + '.json'), dict(slot='trigger', wish='', cost=0))
        lang['desaria.mmmo.trigger.%s.title' % tid] = title
        lang['desaria.mmmo.part.' + pid] = '溜まる条件: %s' % desc   # 「きっかけ」→「溜まる条件」(依頼者の指示 2026-11-24)
        lang['desaria.mmmo.part.%s.desc' % pid] = '%s、Q のゲージが溜まる(%s)。' % (desc, BREAK_EASE[tid])
        parts_count[0] += 1
    lang['effect.mmmo.weightless'] = '無重'
    lang['mmmo.desaria.tomb'] = '墓標'
    lang['mmmo.desaria.break.born'] = '権能が生まれた: %s(メニューの「デザリア」の頁)'
    lang['mmmo.desaria.break.fire'] = '%s'
    lang['mmmo.desaria.break.unpaid'] = 'ヴェルが足りない(払いの要る効果は出ない)'
    lang['mmmo.desaria.break.not_ready'] = '権能のゲージ %s / 100'
    lang['mmmo.desaria.break.locked'] = '権能はまだ使えない'
    lang['mmmo.desaria.break.no_charge'] = '回数が残っていない(敵を倒すと戻る)'
    lang['mmmo.desaria.break.no_combo'] = '同じ敵に通常攻撃を 3 回続けて当てると放てる'
    lang['mmmo.desaria.break.no_ult'] = '奥義のゲージが足りない(15)'
    # 消したデザリアのスキルと型の文を消す
    for k in [k for k in lang if k.startswith('skill.mmmo.desaria_') or k.startswith('desaria.mmmo.form.summon') or k.startswith('desaria.mmmo.summon.')
              or k == 'mmmo.menu.desaria.focus.skill' or k == 'desaria.mmmo.kind.form_summon']:
        del lang[k]
    parts = 0
    for pid, (form, name, desc) in PASSIVES.items():
        assert form in FORMS, pid
        dump(os.path.join(RPG, 'desaria/parts', pid + '.json'), dict(slot='main', wish='', form=form, cost=PASSIVE_COST))
        lang['desaria.mmmo.part.' + pid] = name
        lang['desaria.mmmo.part.%s.desc' % pid] = desc
        parts += 1
    parts += mastery(lang)
    # 消えた部品の文を消す
    for k in list(lang):
        if k.startswith('desaria.mmmo.part.'):
            pid = k[len('desaria.mmmo.part.'):].split('.')[0]
            if not os.path.exists(os.path.join(RPG, 'desaria/parts', pid + '.json')):
                del lang[k]
    with open(LANG, 'w', encoding='utf-8') as f:
        f.write(json.dumps(lang, ensure_ascii=False, indent=2) + '\n')
    print('wishes', len(WISHES), 'parts', parts + parts_count[0], 'skills', parts_count[0])


if __name__ == '__main__':
    main()
