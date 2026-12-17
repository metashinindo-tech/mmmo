"""効果音を Lumina SFX(https://github.com/LuminaBench/lumina-sfx)で作る(依頼者の決定 2026-12-02「28,29,30いれて」)。

使い方: python3 tools/gen_sfx.py [名前 ...]   (名前を省くと全部)
  Lumina SFX は開発用の道具で、配る jar には入れない。置き場所は環境変数 LUMINA_SFX(無ければ ~/lumina-sfx。無ければ下の版を git clone して npm ci)。
  必要な物: git・Node.js 22.20 以上・ffmpeg(Ogg Vorbis への書き出し)。
音の条件: Lumina の音は「Lumina Open Game Audio License 1.0」(ゲームに入れて配るのは可、クレジット不要、音の素材集として配るのは不可)。
  ここで使った録音は全部 CC0(Freesound。Lumina の書き出しの credits に出る)。

1 つの音 = Lumina の音の重ね(layers)+ 仕上げ(末尾の無音を切る → 一番大きい所を PEAK dB に揃える → 終わりを FADE 秒で消す。モノラル 44.1kHz の Ogg Vorbis)。
入れた音を変える時はここを直して実行する(sounds/ の ogg を手で直さない)。
"""
import json
import os
import re
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SOUNDS = os.path.join(ROOT, 'src/main/resources/assets/mmmo/sounds')
LUMINA_URL = 'https://github.com/LuminaBench/lumina-sfx'
LUMINA_REV = '81939e56b880532b2cb094954a50c5aa7a2ea302'   # 2026-12-02 に使った版


def L(i, g=None, o=None, p=None, m=None, d=None):
    return {k: v for k, v in dict(id=i, gain=g, offsetSec=o, params=p, macros=m, durationSec=d).items() if v is not None}


# 名前 → (書き出す先(sounds/ から)、重ね、全体の macros、一番大きい所 dB、終わりのフェード 秒)
SFX = {
    # 28 敵の技の予兆: 低いうなり + 力を溜める音(0.86 秒)
    'mob-telegraph': ('mob/telegraph.ogg',
                      [L('grizzly-grumbles-under-brush', d=0.85, m={'pitchShift': -5}), L('energy-blade-ignite', 0.6, m={'pitchShift': -8})],
                      {'size': 0.8, 'punch': 0.6}, -1.5, 0.15),
    # 29 ボスの咆哮: 獅子と熊を低く重ね、谷の響き(2.2 秒)
    'mob-roar': ('mob/roar.ogg',
                 [L('lion-calls-into-the-dark', d=2.2, m={'pitchShift': -6}), L('grizzly-grumbles-under-brush', 0.6, d=2.0, m={'pitchShift': -8})],
                 {'size': 0.9, 'space': 'canyon_echo', 'wetness': 0.2}, -1.0, 0.15),
    # 30 敵が倒れる: 重く倒れる + 膝をつく(0.6 秒)
    'mob-fall': ('mob/fall.ogg',
                 [L('heavy-fall-into-wet-leaves', p={'force': 0.8}), L('knees-strike-and-hands-catch', 0.4)],
                 {'size': 0.7}, -1.5, 0.015),
}


# ---- ボスの咆哮の試し(依頼者の指示 2026-12-09「モンスターの咆哮作成して」→ 効果音・ボスだけ)。
# python3 tools/gen_sfx.py --roars [名前 ...] で tools/preview/roars/ へ mp3(番号つき)と、続けて聞く 1 本(roars_all.mp3)を書く。sounds/ へは書かない。
# 依頼者が選んだ物だけ入れる(--roars --install [名前 ...] で sounds/mob/roar/<名前>.ogg へ。2026-12-09 に 46 個とも採用)。素材は Lumina の動物・風・氷・火・鐘の録音(声は動物の録音を低くして重ねる。形・名前は写さない)。
# 名前 → (番号, 日本語の名前, 重ね, 全体の macros, 中身の一言)
ROAR_MAX = 3.8   # 咆哮の長さの上限(秒)


def _R(n, jp, layers, macros, note):
    return (n, jp, layers, macros, note)


ROARS = {
    'star_ram': _R(1, '星降りの大角羊', [L('goat-double-bleat', d=1.9, m={'pitchShift': -11, 'speed': 0.8}), L('cow-moo', 0.7, 0.15, m={'pitchShift': -9}), L('sheep-bell-jingle', 0.25, 0.9, m={'pitchShift': 7})],
                   {'size': 0.8, 'space': 'outdoor_open', 'wetness': 0.25}, '低い羊の声 + 牛の唸り + 星の鈴'),
    'gale_warden': _R(2, '風穴の番人', [L('lion-heard-through-a-viewing-shelter', d=2.4, m={'pitchShift': -9}), L('freefall-wind-burst-past-camera', 0.8), L('howling-wind-loop', 0.5, d=2.6, m={'pitchShift': -4})],
                      {'size': 0.9, 'space': 'cavern', 'wetness': 0.35}, '洞の奥からの唸り + 吹き抜ける風'),
    'moss_wolf_king': _R(3, '苔狼の王', [L('wolf-howl-behind-the-treeline', d=3.0, m={'pitchShift': -5}), L('grizzly-grumbles-under-brush', 0.55, d=1.6, m={'pitchShift': -3})],
                         {'size': 0.8, 'space': 'canyon_echo', 'wetness': 0.3}, '低い遠吠え + 唸り'),
    'beetle_queen': _R(4, '大角の甲虫の女王', [L('hive-lid-lifted-to-a-swarm', d=2.2, m={'pitchShift': -12}), L('goose-hissing-in-warning', 0.8, 0.1, m={'pitchShift': -9, 'speed': 0.7}), L('crickets-pause-at-a-passing-foot', 0.5, m={'pitchShift': -16})],
                       {'size': 0.8, 'grit': 0.35, 'space': 'outdoor', 'wetness': 0.2}, '低い羽音 + 威嚇の息 + 軋む鳴き'),
    'shadow_puppet': _R(5, '影絵', [L('tawny-owl-begins-its-night-call', d=2.4, m={'pitchShift': -12, 'speed': 0.8}), L('cat-hisses-and-springs-away', 0.7, 0.2, m={'pitchShift': -10, 'speed': 0.6}), L('cupboard-door-creak', 0.4, 0.6, m={'pitchShift': -6})],
                        {'size': 0.7, 'space': 'hallway', 'wetness': 0.55, 'distance': 0.2}, '遠い梟の声を歪ませた囁き + 軋み'),
    'walking_ancient': _R(6, '歩く古樹', [L('cupboard-door-creak', d=2.4, m={'pitchShift': -15, 'speed': 0.45}), L('grizzly-heard-across-a-creek', 0.7, 0.2, d=2.4, m={'pitchShift': -11}), L('gusts-rolling-a-dry-leaf-bed-gust-front-arriving', 0.35, d=2.6)],
                          {'size': 1.0, 'space': 'outdoor', 'wetness': 0.3}, '大木の軋み + 深い唸り + 葉のざわめき'),
    'mask_owl': _R(7, '仮面の大梟', [L('owl-double-hoot', d=1.9, m={'pitchShift': -8}), L('raven-caw', 0.8, 1.1, m={'pitchShift': -11, 'speed': 0.7}), L('owl-departs-a-low-branch', 0.4, 0.2)],
                   {'size': 0.8, 'space': 'canyon_echo', 'wetness': 0.35}, '低い梟の声 → 嗄れた叫び'),
    'blighted_spirit': _R(8, '蝕まれた森の精霊', [L('wolf-replies-over-moving-water', d=3.2, m={'pitchShift': -2}), L('cat-calls-at-a-kitchen-door', 0.6, 0.3, m={'pitchShift': -13, 'speed': 0.6}), L('swarm-recedes-into-blossom', 0.4, d=3.0, m={'pitchShift': -8})],
                          {'size': 0.8, 'space': 'cavern', 'wetness': 0.6}, '響く嘆きの声 + 蝕む羽音'),
    'hollow_knight': _R(9, '虚ろの騎士', [L('lion-heard-through-a-viewing-shelter', d=2.2, m={'pitchShift': -11}), L('hollow-metal-stagger-and-catch', 0.6, 0.1, m={'pitchShift': -7}), L('chain-rattle-short', 0.35, 1.2, m={'pitchShift': -5})],
                        {'size': 0.8, 'space': 'hallway', 'wetness': 0.5}, '鎧の中で響く空ろな唸り + 鎖'),
    'sand_serpent': _R(10, '砂の大蛇', [L('goose-hissing-in-warning', d=2.0, m={'pitchShift': -13, 'speed': 0.55}), L('gander-hisses-before-a-honk', 0.6, 0.3, m={'pitchShift': -10, 'speed': 0.7}), L('handful-of-sand-on-stone', 0.5, 0.1, m={'speed': 0.6}), L('grizzly-grumbles-under-brush', 0.35, d=1.8, m={'pitchShift': -12})],
                       {'size': 0.9, 'grit': 0.2, 'space': 'outdoor_open', 'wetness': 0.2}, '長い威嚇の息 + 砂の擦れ'),
    'bandit_lord': _R(11, '盗賊の首領', [L('grizzly-grumbles-under-brush', d=1.5, m={'pitchShift': 1}), L('dog-double-bark', 0.6, 0.5, m={'pitchShift': -10, 'speed': 0.8})],
                      {'size': 0.6, 'punch': 0.5, 'space': 'small_room', 'wetness': 0.25}, '荒い怒鳴り(獣の声を人の高さに)'),
    'gold_lion': _R(12, '金の獅子', [L('lion-calls-into-the-dark', d=2.6, m={'pitchShift': -3}), L('two-lions-call-across-an-enclosure', 0.6, 0.3, d=2.4, m={'pitchShift': -7}), L('coin-counter-count-batch', 0.3, 1.9, m={'pitchShift': 4})],
                    {'size': 0.9, 'punch': 0.4, 'space': 'canyon_echo', 'wetness': 0.25}, '獅子の咆哮 + 金貨の鳴り'),
    'moth_swarm': _R(13, '灯蛾の群れ', [L('hive-lid-lifted-to-a-swarm', d=2.4, m={'pitchShift': -3}), L('sparrows-startle-out-of-ivy', 0.7, 0.2, m={'pitchShift': -6}), L('turkey-wing-rustle', 0.6, 0.6, m={'speed': 0.8})],
                     {'size': 0.6, 'space': 'outdoor', 'wetness': 0.3}, '群れの羽音が膨らむ'),
    'mirage_queen': _R(14, '蜃気楼の女王狐', [L('cat-calls-at-a-kitchen-door', d=2.0, m={'pitchShift': -4}), L('dog-double-bark', 0.6, 0.9, m={'pitchShift': 6, 'speed': 1.2}), L('cat-hisses-and-springs-away', 0.5, 1.5, m={'pitchShift': -3})],
                       {'size': 0.6, 'space': 'canyon_echo', 'wetness': 0.55, 'distance': 0.15}, '狐の高い鳴き声が揺らいで響く'),
    'vessel_colossus': _R(15, '願いの大器の巨像', [L('millstone-first-turn', d=1.3, m={'pitchShift': -12, 'speed': 0.5}), L('deep-quarry-explosion-rock-slap', 0.6, 0.3, m={'pitchShift': -6}), L('jet-interior-takeoff-rumble', 0.6, d=2.8, m={'pitchShift': -9})],
                          {'size': 1.0, 'space': 'cavern', 'wetness': 0.4}, '石の擦れる低音 + 地鳴り'),
    'tax_collector': _R(16, '天秤の徴税人', [L('mechanical-warning-bell-sharp-trip', d=1.2, m={'pitchShift': -11}), L('chain-pulled-slowly-through-a-ring', 0.7, 0.2, m={'pitchShift': -6}), L('lion-heard-through-a-viewing-shelter', 0.45, 0.3, d=2.0, m={'pitchShift': -13})],
                        {'size': 0.8, 'space': 'hallway', 'wetness': 0.45}, '低い鐘 + 鎖 + 奥の唸り'),
    'snow_leopard_queen': _R(17, '雪豹の女王', [L('lion-heard-through-a-viewing-shelter', d=2.0, m={'pitchShift': 4}), L('cat-hisses-and-springs-away', 0.8, 1.3, m={'pitchShift': -7, 'speed': 0.7}), L('cat-calls-at-a-kitchen-door', 0.45, 0.1, m={'pitchShift': -9})],
                             {'size': 0.7, 'punch': 0.3, 'space': 'outdoor_open', 'wetness': 0.3}, '高めの豹の唸り → 鋭い威嚇'),
    'glacier_worm': _R(18, '氷河喰らい', [L('grizzly-feeding-in-low-brush-loop', d=2.6, m={'pitchShift': -15, 'speed': 0.5}), L('collapsed-ice-shelf-two-stage-pressure-burst', 0.6, 0.3), L('crevasse-ice-break', 0.6, 1.7)],
                       {'size': 1.0, 'space': 'cavern', 'wetness': 0.45}, '氷の下の地鳴り + 氷の割れ'),
    'ice_ape_king': _R(19, '氷背の大猿の王', [L('grizzly-grumbles-under-brush', d=2.2, m={'pitchShift': -1}), L('pig-grunts', 0.7, 0.2, m={'pitchShift': -9, 'speed': 0.8}), L('lion-calls-into-the-dark', 0.5, 0.6, d=1.8, m={'pitchShift': 2})],
                       {'size': 0.9, 'punch': 0.5, 'space': 'outdoor_open', 'wetness': 0.25}, '胸に響く荒い吠え'),
    'coin_agent': _R(20, '買い手の代理人', [L('lion-heard-through-a-viewing-shelter', d=1.8, m={'pitchShift': -8}), L('coin-counter-count-batch', 0.5, 0.2, m={'pitchShift': -5}), L('coin-counter-count-batch', 0.4, 1.0, m={'pitchShift': 3})],
                     {'size': 0.6, 'space': 'hallway', 'wetness': 0.4}, '抑えた唸り + 硬貨のざらつき'),
    'frost_wyvern': _R(21, '氷晶の飛竜', [L('lion-calls-into-the-dark', d=2.6, m={'pitchShift': 3, 'speed': 0.85}), L('raven-caw', 0.7, 0.4, m={'pitchShift': -12, 'speed': 0.55}), L('crevasse-ice-break', 0.4, 2.0), L('freefall-wind-burst-past-camera', 0.45, 0.2)],
                       {'size': 0.9, 'space': 'canyon_echo', 'wetness': 0.35}, '甲高い竜の叫び + 氷の軋み'),
    'endless_procession': _R(22, '終わらない葬列', [L('cow-calls-over-a-closing-rail', d=3.0, m={'pitchShift': -14, 'speed': 0.6}), L('donkey-brays-across-a-paddock', 0.5, 0.4, d=2.6, m={'pitchShift': -13, 'speed': 0.6}), L('mechanical-warning-bell-sharp-trip', 0.35, 1.6, m={'pitchShift': -14})],
                             {'size': 1.0, 'space': 'cavern', 'wetness': 0.55}, '長い弔いの唸り + 遠い鐘'),
    'puppet_queen': _R(23, '糸繰りの女王', [L('cat-hisses-and-springs-away', d=0.58, m={'pitchShift': -9, 'speed': 0.45}), L('goose-hissing-in-warning', 0.7, 0.5, m={'pitchShift': -6, 'speed': 0.7}), L('crickets-pause-at-a-passing-foot', 0.6, 0.1, m={'pitchShift': -18, 'speed': 0.7}), L('cupboard-door-creak', 0.3, 1.2, m={'pitchShift': 3})],
                       {'size': 0.7, 'grit': 0.3, 'space': 'hallway', 'wetness': 0.4}, '蜘蛛の威嚇の息 + かちかち鳴る顎'),
    'bell_hermit': _R(24, '沈み鐘の大宿借り', [L('mechanical-warning-bell-sharp-trip', d=1.2, m={'pitchShift': -15, 'speed': 0.7}), L('bubbles-rising-beside-a-submerged-wall-water-surging-in', 0.6, d=2.6), L('pig-grunts', 0.5, 0.5, m={'pitchShift': -13, 'speed': 0.7})],
                      {'size': 0.9, 'space': 'underwater', 'wetness': 0.5}, '水の中の鐘 + 泡 + 低い鳴き'),
    'mist_rider': _R(25, '霧の葬送騎士', [L('horse-whinny', d=2.1, m={'pitchShift': -8, 'speed': 0.75}), L('horse-snorting-in-a-stall', 0.5, 0.1, m={'pitchShift': -6}), L('crosswind-at-a-bridge-flagstaff-wind-dying-away', 0.45, d=2.8)],
                     {'size': 0.8, 'space': 'cavern', 'wetness': 0.6, 'distance': 0.15}, '亡霊の馬のいななきが霧に響く'),
    'orchestra_conductor': _R(26, '呪いの楽団の指揮者', [L('owl-answers-from-across-a-field', d=2.4, m={'pitchShift': -10, 'speed': 0.7}), L('desk-telephone-bell-ring', 0.4, 0.3, m={'pitchShift': -12, 'speed': 0.6}), L('two-ravens-trade-calls', 0.5, 0.8, m={'pitchShift': -8})],
                              {'size': 0.7, 'space': 'hallway', 'wetness': 0.6}, '歪んだ声 + 濁った鐘の和音'),
    'grudge_whale': _R(27, '恨みの鯨', [L('cow-moo', d=2.28, m={'pitchShift': -15, 'speed': 0.45}), L('calf-waits-for-its-mother', 0.6, 0.8, m={'pitchShift': -9, 'speed': 0.5}), L('bubbles-rising-beside-a-submerged-wall-water-surging-in', 0.4, d=3.2)],
                      {'size': 1.0, 'space': 'underwater', 'wetness': 0.6}, '深い鯨の歌のような長い唸り'),
    'coin_serpent': _R(28, '硬貨の大蛇', [L('goose-hissing-in-warning', d=1.8, m={'pitchShift': -10, 'speed': 0.6}), L('coin-counter-count-batch', 0.5, 0.3, m={'pitchShift': -8, 'speed': 0.7}), L('chain-pulled-slowly-through-a-ring', 0.6, 0.5, m={'pitchShift': -9})],
                      {'size': 0.9, 'grit': 0.2, 'space': 'cavern', 'wetness': 0.35}, '威嚇の息 + 硬貨の鱗の擦れ'),
    'ash_phoenix': _R(29, '灰の不死鳥', [L('raven-caw', d=0.9, m={'pitchShift': -4, 'speed': 0.6}), L('rooster-crow', 0.6, 0.2, m={'pitchShift': -7, 'speed': 0.8}), L('fire-in-a-sheltered-outdoor-brazier-flames-catching', 0.6, d=2.6)],
                      {'size': 0.8, 'space': 'canyon_echo', 'wetness': 0.3}, '猛禽の叫び + 燃え上がる炎'),
    'ash_lancer': _R(30, '灰の槍騎士', [L('lion-heard-through-a-viewing-shelter', d=2.0, m={'pitchShift': -8}), L('horse-snorting-in-a-stall', 0.6, 0.2, m={'pitchShift': -9}), L('ember-bed-under-damp-kindling-flames-catching', 0.4, d=2.4)],
                     {'size': 0.8, 'space': 'outdoor_open', 'wetness': 0.3}, '兜の奥の唸り + 燻る火'),
    'crater_dragon': _R(31, '火口の竜', [L('lion-calls-into-the-dark', d=3.4, m={'pitchShift': -9, 'speed': 0.75}), L('grizzly-grumbles-under-brush', 0.6, 0.2, d=2.6, m={'pitchShift': -12}), L('fire-breathing-up-a-stone-chimney-flames-catching', 0.5, 0.6, d=2.8), L('deep-industrial-blast', 0.35, 0.1, m={'pitchShift': -5})],
                        {'size': 1.0, 'punch': 0.5, 'space': 'canyon_echo', 'wetness': 0.3}, '大きく低い竜の咆哮 + 噴き上がる火'),
    'sunken_ash_king': _R(32, '灰に沈む王', [L('two-lions-call-across-an-enclosure', d=3.0, m={'pitchShift': -12, 'speed': 0.7}), L('cow-calls-over-a-closing-rail', 0.5, 0.4, m={'pitchShift': -16, 'speed': 0.55}), L('jet-interior-takeoff-rumble', 0.5, d=3.6, m={'pitchShift': -10}), L('mechanical-warning-bell-sharp-trip', 0.3, 2.2, m={'pitchShift': -16})],
                          {'size': 1.0, 'space': 'cavern', 'wetness': 0.5}, '玉座の間に響く王の咆哮 + 地鳴り + 弔いの鐘'),
    # ここから下は、定義がコードだけのボス(mob/MobDefs。JSON が無い)
    'plains_wolf_lord': _R(33, '平原狼の主', [L('wolf-pack-joins-a-valley-call', d=2.6, m={'pitchShift': -3}), L('dog-barks-from-behind-a-door', 0.5, 0.2, m={'pitchShift': -8})],
                           {'size': 0.7, 'space': 'outdoor_open', 'wetness': 0.25}, '群れを呼ぶ遠吠え'),
    'horned_boar_lord': _R(34, '角猪の主', [L('pig-grunts', d=1.2, m={'pitchShift': -10, 'speed': 0.7}), L('pigs-jostle-at-a-feed-trough', 0.6, 0.3, m={'pitchShift': -8}), L('cow-snorting-at-the-feed-rail', 0.6, 0.1, m={'pitchShift': -6})],
                           {'size': 0.8, 'punch': 0.5, 'space': 'outdoor_open', 'wetness': 0.2}, '荒い鼻息と低い唸り'),
    'meadow_slime_lord': _R(35, '草原スライムの主', [L('pig-turns-in-wet-bedding', d=1.2, m={'pitchShift': -8, 'speed': 0.7}), L('frogs-subside-after-a-splash', 0.6, 0.2, m={'pitchShift': -11}), L('bubbles-rising-beside-a-submerged-wall-water-surging-in', 0.6, d=2.2)],
                            {'size': 0.7, 'space': 'small_room', 'wetness': 0.4}, 'ぶくぶくと膨れる濡れた唸り'),
    'goblin_chief': _R(36, 'ゴブリンの首領', [L('turkey-gobble', d=0.8, m={'pitchShift': -9, 'speed': 0.8}), L('goat-calls-across-the-pen', 0.7, 0.4, m={'pitchShift': -6}), L('dog-double-bark', 0.5, 1.2, m={'pitchShift': -5})],
                       {'size': 0.5, 'punch': 0.4, 'space': 'small_room', 'wetness': 0.25}, '甲高い喚き声'),
    'crystal_mole': _R(37, '晶掘りの大土竜', [L('pig-roots-in-damp-loam', d=1.7, m={'pitchShift': -9}), L('ceramic-pot-cracked-under-pressure', 0.6, 0.9, m={'pitchShift': 3}), L('crevasse-ice-break', 0.5, 1.2, m={'pitchShift': 5})],
                       {'size': 0.7, 'space': 'cavern', 'wetness': 0.4}, '土を掻く唸り + 結晶の割れる音'),
    'rootbound_bear': _R(38, '根纏いの大熊', [L('grizzly-heard-across-a-creek', d=3.0, m={'pitchShift': -4}), L('grizzly-grumbles-under-brush', 0.7, 0.2, d=2.4, m={'pitchShift': -7}), L('cupboard-door-creak', 0.3, 0.8, m={'pitchShift': -6})],   # 低く伸ばすと一定の唸り(Lumina の検査 stationaryBuzz)になるので浅く
                         {'size': 0.9, 'punch': 0.4, 'space': 'outdoor', 'wetness': 0.3}, '熊の咆哮 + 根の軋み'),
    'glacier_mammoth': _R(39, '氷河担ぎの古象', [L('donkey-brays-across-a-paddock', d=3.4, m={'pitchShift': -14, 'speed': 0.6}), L('cow-calls-over-a-closing-rail', 0.6, 0.3, m={'pitchShift': -12, 'speed': 0.7}), L('collapsed-ice-shelf-single-concussive-blast', 0.4, 1.6, m={'pitchShift': -4})],
                          {'size': 1.0, 'space': 'canyon_echo', 'wetness': 0.3}, '長く低い象の吠え + 氷の崩れ'),
    'soul_crocodile': _R(40, '灯骸の大鰐', [L('grizzly-feeding-in-low-brush-loop', d=2.4, m={'pitchShift': -12, 'speed': 0.6}), L('goose-hissing-in-warning', 0.6, 0.4, m={'pitchShift': -14, 'speed': 0.5}), L('bubbles-rising-beside-a-submerged-wall-water-surging-in', 0.4, d=2.6)],
                         {'size': 0.9, 'space': 'cavern', 'wetness': 0.4}, '喉の奥の低い鳴き + 息'),
    'bronze_vulture': _R(41, '緑青浴びの大髭鷲', [L('raven-answers-from-a-pine', d=1.8, m={'pitchShift': -8, 'speed': 0.8}), L('crow-scolds-from-a-rooftop', 0.6, 0.6, m={'pitchShift': -10}), L('hollow-metal-stagger-and-catch', 0.4, 0.1, m={'pitchShift': -4})],
                         {'size': 0.8, 'space': 'canyon_echo', 'wetness': 0.35}, '嗄れた猛禽の叫び + 青銅の響き'),
    'frost_koi': _R(42, '凍て鯉の登り竜', [L('lion-heard-through-a-viewing-shelter', d=2.4, m={'pitchShift': 5, 'speed': 0.9}), L('bubbles-rising-beside-a-submerged-wall-water-surging-in', 0.5, d=2.4), L('crevasse-ice-break', 0.5, 1.6)],
                    {'size': 0.8, 'space': 'canyon_echo', 'wetness': 0.4}, '水を割って昇る高い唸り + 氷'),
    'wisp_shroud': _R(43, '骨纏いの鬼火', [L('tawny-owl-begins-its-night-call', d=2.8, m={'pitchShift': -14, 'speed': 0.6}), L('flames-moving-through-straw-bedding-flames-catching', 0.5, d=2.8), L('chain-rattle-short', 0.35, 0.8, m={'pitchShift': 4})],
                      {'size': 0.7, 'space': 'cavern', 'wetness': 0.6}, '火の揺らぐ嘆き + 骨の鳴り'),
    'canopy_weaver': _R(44, '樹冠の織り主', [L('cat-hisses-and-springs-away', m={'pitchShift': -12, 'speed': 0.5}), L('crickets-pause-at-a-passing-foot', 0.6, 0.2, m={'pitchShift': -16, 'speed': 0.7}), L('gusts-rolling-a-dry-leaf-bed-gust-front-arriving', 0.35, d=2.4)],
                        {'size': 0.8, 'grit': 0.25, 'space': 'outdoor', 'wetness': 0.3}, '樹の上からの威嚇の息 + 顎の音'),
    'sky_warden': _R(45, '灰都の空守り', [L('lion-calls-into-the-dark', d=2.8, m={'pitchShift': -5}), L('freefall-wind-burst-past-camera', 0.6, 0.1), L('mechanical-warning-bell-sharp-trip', 0.3, 1.8, m={'pitchShift': -12})],
                     {'size': 0.9, 'space': 'outdoor_open', 'wetness': 0.3}, '高みからの咆哮 + 風 + 鐘'),
    'tile_pangolin': _R(46, '瓦鱗の大穿山甲', [L('pig-sniffing-straw', d=1.2, m={'pitchShift': -10, 'speed': 0.7}), L('iron-pan-dragged-on-a-stone-hob', 0.6, 0.4, m={'pitchShift': -6}), L('handful-of-sand-on-stone', 0.5, 1.0, m={'speed': 0.6})],
                        {'size': 0.8, 'space': 'outdoor', 'wetness': 0.25}, '低い鼻息 + 瓦の鱗が擦れる音'),
}

# ---- 攻城戦の撃つ傭兵の音の試し(依頼者の指示 2026-12-09「撃つ役の作り込み」。依頼者が選んだ物だけ入れる)。
# python3 tools/gen_sfx.py --siege [名前 ...] で tools/preview/siege/ へ mp3(番号つき)を書く。sounds/ へは書かない。
# 名前 → (番号, 日本語の名前, 重ね, 全体の macros, 中身の一言)。素材は Lumina の木・縄・石・火薬の録音(CC0 と Lumina)
SIEGE_MAX = 3.0
SIEGE = {
    # 溜め(巻き上げ・引き絞り): 撃つ前の約 1 秒
    'charge_a': _R(1, '溜め A', [L('barn-timber-creak', d=1.1, m={'pitchShift': -4}), L('dry-rope-drawn-over-a-beam', 0.7, 0.1)], {'size': 0.6}, '木の軋み + 縄を引く'),
    'charge_b': _R(2, '溜め B', [L('padded-sling-strap-and-swivel-creak', m={'pitchShift': -5}), L('open-road-motorcycle-tiny-gear-or-ratchet-adjustment', 0.6, 0.2, m={'pitchShift': -6})], {'size': 0.5}, '革紐の軋み + 歯止めの音'),
    'charge_c': _R(3, '溜め C', [L('millstone-first-turn', d=1.2, m={'pitchShift': -3}), L('old-gate-hinge-oiled-turn', 0.6, 0.2, m={'pitchShift': -5})], {'size': 0.7}, '石臼が回る重さ + 蝶番'),
    # 投石機が放つ
    'mangonel_a': _R(4, '投石機 A', [L('melee-swing', p={'speed': 0.3}, m={'pitchShift': -7}), L('heavy-fall-onto-empty-crates', 0.8, 0.12, p={'force': 0.7}, m={'pitchShift': -3})], {'size': 0.7, 'punch': 0.6}, '低い振り + 腕が当たる木の音'),
    'mangonel_b': _R(5, '投石機 B', [L('barn-timber-creak', 0.6, d=0.4, m={'pitchShift': -6}), L('melee-swing', 0.9, 0.15, p={'speed': 0.45}, m={'pitchShift': -5}), L('loose-plank-lowered-onto-beam', 0.8, 0.3)], {'size': 0.6, 'punch': 0.5}, '軋み → 振り → 板が当たる'),
    'mangonel_c': _R(6, '投石機 C', [L('dry-rope-drawn-over-a-beam', 0.7, d=0.5, p={'intensity': 0.9}), L('heavy-fall-onto-empty-crates', 1.0, 0.25, p={'force': 0.9}, m={'pitchShift': -5}), L('melee-swing', 0.7, 0.2, m={'pitchShift': -8})], {'size': 0.8, 'punch': 0.7}, '縄が走る + 重い木の打ち'),
    # 平衡錘投石機が放つ(遅く重い)
    'trebuchet_a': _R(7, '平衡錘 A', [L('barn-timber-creak', d=1.3, m={'pitchShift': -9}), L('melee-swing', 0.9, 0.6, p={'speed': 0.15}, m={'pitchShift': -11}), L('heavy-fall-onto-empty-crates', 0.9, 1.0, p={'force': 1.0}, m={'pitchShift': -7})], {'size': 0.9, 'space': 'outdoor_open', 'wetness': 0.15}, '大きな軋み → 重い振り → 錘が落ちる'),
    'trebuchet_b': _R(8, '平衡錘 B', [L('millstone-first-turn', m={'pitchShift': -6}), L('melee-swing', 0.9, 0.5, p={'speed': 0.2}, m={'pitchShift': -10}), L('loose-plank-lowered-onto-beam', 1.0, 0.9, m={'pitchShift': -6})], {'size': 0.9, 'space': 'outdoor_open', 'wetness': 0.2}, '石臼の重さ → 振り → 梁が鳴る'),
    'trebuchet_c': _R(9, '平衡錘 C', [L('dry-rope-drawn-over-a-beam', 0.8, d=0.8, p={'intensity': 1.0}, m={'pitchShift': -5}), L('melee-swing', 1.0, 0.45, p={'speed': 0.1}, m={'pitchShift': -12}), L('deep-quarry-explosion-rock-slap', 0.35, 0.8, p={'intensity': 0.3}, m={'pitchShift': -5})], {'size': 1.0, 'space': 'outdoor_open', 'wetness': 0.2}, '縄 → 低い振り → 地響き'),
    # 大砲が放つ
    'cannon_a': _R(10, '大砲 A', [L('antique-powder-report', p={'intensity': 0.9}, m={'pitchShift': -4}), L('deep-quarry-explosion-rock-slap', 0.5, 0.02, p={'intensity': 0.6}, m={'pitchShift': -3})], {'size': 0.9, 'punch': 0.8, 'space': 'outdoor_open', 'wetness': 0.25}, '古い火薬の発射 + 低い響き'),
    'cannon_b': _R(11, '大砲 B', [L('flight-cannon-burst-exterior', p={'force': 0.4}, m={'pitchShift': -9}), L('antique-powder-report', 0.8, 0.0, m={'pitchShift': -7})], {'size': 0.9, 'punch': 0.9, 'space': 'canyon_echo', 'wetness': 0.2}, '低く太い発射 + 谷の響き'),
    'cannon_c': _R(12, '大砲 C', [L('antique-powder-report', 1.0, p={'intensity': 1.0}, m={'pitchShift': -2}), L('masonry-dust-blast', 0.4, 0.05, m={'pitchShift': -4})], {'size': 0.8, 'punch': 0.9}, '鋭い発射 + 煙の吹き出し'),
    # 着弾(石・土)
    'impact_a': _R(13, '着弾 A', [L('clay-brick-corner-hard-impact-and-scatter', p={'force': 0.9}, m={'pitchShift': -3}), L('masonry-rubble-settling', 0.7, 0.35)], {'size': 0.8, 'punch': 0.8}, '石の角に当たって散る + 瓦礫'),
    'impact_b': _R(14, '着弾 B', [L('masonry-dust-blast', p={'weight': 0.9}, m={'pitchShift': -4}), L('dust-burst-from-a-broken-wall', 0.7, 0.1)], {'size': 0.9, 'punch': 0.7, 'space': 'outdoor', 'wetness': 0.15}, '石壁が崩れる + 土煙'),
    'impact_c': _R(15, '着弾 C', [L('harbor-retaining-wall-single-concussive-blast', 0.8, p={'force': 0.6}, m={'pitchShift': -3}), L('masonry-rubble-settling', 0.8, 0.4, p={'density': 0.8})], {'size': 1.0, 'punch': 0.8, 'space': 'outdoor_open', 'wetness': 0.2}, '重い衝撃 + 崩れて落ちる石'),
}


# 投刃士の刃を投げる音の試し(依頼者の指示 2026-12-10「投刃士の投擲音作って」。依頼者が選んだ物だけ入れる)。python3 tools/gen_sfx.py --throw → tools/preview/throw/
THROW = {
    'throw_a': _R(1, '投擲 A', [L('knife-pass-by-the-sleeve', m={'pitchShift': 2}), L('light-blade-swish', 0.7, 0.03, p={'pace': 0.9})], {'size': 0.5, 'punch': 0.6}, '刃が袖を抜ける + 細い風切り'),
    'throw_b': _R(2, '投擲 B', [L('light-blade-swish', p={'pace': 1.0}, m={'pitchShift': 4}), L('steel-parry-and-release', 0.35, 0.0, m={'pitchShift': 7})], {'size': 0.4, 'punch': 0.7}, '鋭い風切り + 刃の金属の鳴り'),
    'throw_c': _R(3, '投擲 C', [L('magnetic-sheath-heavy-blade-draw', 0.6, d=0.35, m={'pitchShift': 5}), L('knife-pass-by-the-sleeve', 0.9, 0.08)], {'size': 0.5, 'punch': 0.5}, '抜く音 → 放つ'),
    'throw_d': _R(4, '投擲 D', [L('supersonic-missile-close-needle-whistle', 0.5, m={'pitchShift': 6}), L('light-blade-swish', 0.8, 0.0, p={'pace': 0.8})], {'size': 0.4, 'punch': 0.6}, '回る刃の笛のような鳴り + 風切り'),
    'throw_e': _R(5, '投擲 E', [L('staff-sweep', 0.7, m={'pitchShift': 8}), L('steel-parry-and-release', 0.25, 0.02, m={'pitchShift': 9})], {'size': 0.35, 'punch': 0.7}, '短い払い + 小さな金属の響き'),
    'throw_f': _R(6, '投擲 F', [L('pneumatic-dart-launch', 0.6, m={'pitchShift': -2}), L('knife-pass-by-the-sleeve', 0.8, 0.02, m={'pitchShift': 3})], {'size': 0.4, 'punch': 0.8}, '弾くように放つ + 刃の通り'),
}


# 依頼者が選んだ投擲の音(2026-12-10「投擲は5番当たった時の音は2番」): --throw --install で sounds/<置き場所>.ogg へ(音の名前は ModSounds.BLADE_THROW・BLADE_HIT と sounds.json)
# 2026-12-18 にバニラの音へ替えた(依頼者の決定: 投げる = item.trident.throw、刺さる = item.trident.hit。sounds.json の blade.*)。--install では書かない
THROW_INSTALL = {}


def siege(names, table=None, folder='siege', install=None):
    """攻城戦の撃つ傭兵の音(と投刃士の投擲音: table = THROW、folder = 'throw')の試しを tools/preview/<folder>/ へ mp3 で書く(咆哮の試しと同じ仕上げ)。"""
    table = SIEGE if table is None else table
    dest = os.path.join(ROOT, 'tools/preview/' + folder)
    os.makedirs(dest, exist_ok=True)
    lum = lumina()
    length = {x['id']: x['durationSec'] for x in json.load(open(os.path.join(lum, 'catalog.json')))['sounds']}
    made = []
    with tempfile.TemporaryDirectory() as work:
        cwd = os.getcwd()
        os.chdir(lum)
        try:
            for name in sorted(names or table, key=lambda n: table[n][0]):
                num, jp, layers, macros, note = table[name]
                layers = [{k: v for k, v in ly.items() if k != 'durationSec' or v < length[ly['id']] - 0.01} for ly in layers]
                spec = os.path.join(work, name + '.json')
                json.dump({'id': 'siege-' + name.replace('_', '-'), 'layers': layers, 'macros': macros}, open(spec, 'w'))
                r = run(['node', 'scripts/remix.mjs', '--spec', spec, '--format', 'wav', '--dest', os.path.join(work, 'raw')])
                res = json.loads(r.stdout or '{}') if r.stdout.strip().startswith('{') else {}
                assert res.get('pass'), name + ': ' + (r.stdout + r.stderr)[-500:]
                lic = sorted({c.get('license') or 'Lumina' for c in res.get('credits', [])})
                trimmed = os.path.join(work, name + '.wav')
                subprocess.check_call(['ffmpeg', '-y', '-loglevel', 'error', '-i', res['file'], '-af',
                                       'areverse,silenceremove=start_periods=1:start_threshold=-55dB:start_silence=0.02,areverse,'
                                       'silenceremove=start_periods=1:start_threshold=-58dB', '-ac', '1', '-ar', '44100', trimmed])
                mx = float(re.search(r'max_volume: (-?[\d.]+)', run(['ffmpeg', '-i', trimmed, '-af', 'volumedetect', '-f', 'null', '-']).stderr).group(1))
                dur = min(float(run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', trimmed]).stdout), SIEGE_MAX)
                wav = os.path.join(dest, '%02d_%s.wav' % (num, name))
                subprocess.check_call(['ffmpeg', '-y', '-loglevel', 'error', '-i', trimmed, '-af',
                                       'atrim=0:%.3f,volume=%.2fdB,afade=t=out:st=%.3f:d=0.2' % (dur, -1.0 - mx, max(0, dur - 0.2)), wav])
                subprocess.check_call(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libmp3lame', '-q:a', '3', wav[:-4] + '.mp3'])
                if install and name in install:
                    ogg = os.path.join(SOUNDS, install[name] + '.ogg')
                    os.makedirs(os.path.dirname(ogg), exist_ok=True)
                    subprocess.check_call(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libvorbis', '-q:a', '6', ogg + '.part.ogg'])
                    os.replace(ogg + '.part.ogg', ogg)
                made.append((num, name, jp, dur, note, wav))
                print('%02d %-14s %.2f 秒  %s  素材 %s' % (num, name, dur, note, ', '.join(lic)), flush=True)
        finally:
            os.chdir(cwd)
    return made


def lumina():
    path = os.environ.get('LUMINA_SFX') or os.path.expanduser('~/lumina-sfx')
    if not os.path.isdir(os.path.join(path, 'scripts')):
        subprocess.check_call(['git', 'clone', '-q', LUMINA_URL, path])
        subprocess.check_call(['git', '-C', path, 'checkout', '-q', LUMINA_REV])
    if not os.path.isdir(os.path.join(path, 'node_modules')):
        subprocess.check_call(['npm', 'ci', '--silent'], cwd=path)
    return path


def run(cmd):
    return subprocess.run(cmd, capture_output=True, text=True)


def build(name, lum, work):
    out, layers, macros, peak, fade = SFX[name]
    spec = os.path.join(work, name + '.json')
    design = {'id': name, 'layers': layers}
    if macros:
        design['macros'] = macros
    json.dump(design, open(spec, 'w'))
    raw_dir = os.path.join(work, 'raw')
    r = run(['node', 'scripts/remix.mjs', '--spec', spec, '--format', 'wav', '--dest', raw_dir])
    res = json.loads(r.stdout or '{}') if r.stdout.strip().startswith('{') else {}
    assert res.get('pass'), name + ': ' + (r.stdout + r.stderr)[-400:]
    licenses = sorted({c.get('license') or 'Lumina' for c in res.get('credits', [])})
    raw = res['file']
    trimmed = os.path.join(work, name + '.trim.wav')
    subprocess.check_call(['ffmpeg', '-y', '-loglevel', 'error', '-i', raw, '-af',
                           'areverse,silenceremove=start_periods=1:start_threshold=-58dB:start_silence=0.02,areverse,'
                           'silenceremove=start_periods=1:start_threshold=-60dB', '-ac', '1', '-ar', '44100', trimmed])
    mx = float(re.search(r'max_volume: (-?[\d.]+)', run(['ffmpeg', '-i', trimmed, '-af', 'volumedetect', '-f', 'null', '-']).stderr).group(1))
    dur = float(run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', trimmed]).stdout)
    fd = min(fade, dur / 3)
    dest = os.path.join(SOUNDS, out)
    tmp = dest + '.part.ogg'
    subprocess.check_call(['ffmpeg', '-y', '-loglevel', 'error', '-i', trimmed, '-af',
                           'volume=%.2fdB,afade=t=out:st=%.3f:d=%.3f' % (peak - mx, dur - fd, fd), '-c:a', 'libvorbis', '-q:a', '6', tmp])
    os.replace(tmp, dest)
    print('%-14s → %-20s %.2f 秒  素材 %s' % (name, out, dur, ', '.join(licenses)))


def roars(names, install=False):
    """咆哮の試しを tools/preview/roars/ へ mp3 で書き、続けて聞く 1 本も作る。"""
    dest = os.path.join(ROOT, 'tools/preview/roars')
    os.makedirs(dest, exist_ok=True)
    lum = lumina()
    todo = sorted(names or ROARS, key=lambda n: ROARS[n][0])
    length = {x['id']: x['durationSec'] for x in json.load(open(os.path.join(lum, 'catalog.json')))['sounds']}
    made = []
    with tempfile.TemporaryDirectory() as work:
        cwd = os.getcwd()
        os.chdir(lum)
        try:
            for name in todo:
                num, jp, layers, macros, note = ROARS[name]
                # 元の録音より長い durationSec は Lumina が受けないので外す(元の長さのまま使う)
                layers = [{k: v for k, v in ly.items() if k != 'durationSec' or v < length[ly['id']] - 0.01} for ly in layers]
                spec = os.path.join(work, name + '.json')
                json.dump({'id': 'roar-' + name.replace('_', '-'), 'layers': layers, 'macros': macros}, open(spec, 'w'))
                r = run(['node', 'scripts/remix.mjs', '--spec', spec, '--format', 'wav', '--dest', os.path.join(work, 'raw')])
                res = json.loads(r.stdout or '{}') if r.stdout.strip().startswith('{') else {}
                assert res.get('pass'), name + ': ' + (r.stdout + r.stderr)[-500:]
                lic = sorted({c.get('license') or 'Lumina' for c in res.get('credits', [])})
                trimmed = os.path.join(work, name + '.wav')
                subprocess.check_call(['ffmpeg', '-y', '-loglevel', 'error', '-i', res['file'], '-af',
                                       'areverse,silenceremove=start_periods=1:start_threshold=-55dB:start_silence=0.02,areverse,'
                                       'silenceremove=start_periods=1:start_threshold=-58dB', '-ac', '1', '-ar', '44100', trimmed])
                mx = float(re.search(r'max_volume: (-?[\d.]+)', run(['ffmpeg', '-i', trimmed, '-af', 'volumedetect', '-f', 'null', '-']).stderr).group(1))
                dur = float(run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', trimmed]).stdout)
                dur = min(dur, ROAR_MAX)   # 伸ばした声(速さを落とした物)は長くなるので、頭から ROAR_MAX 秒で切って消す
                wav = os.path.join(dest, '%02d_%s.wav' % (num, name))
                subprocess.check_call(['ffmpeg', '-y', '-loglevel', 'error', '-i', trimmed, '-af',
                                       'atrim=0:%.3f,volume=%.2fdB,afade=t=out:st=%.3f:d=0.35' % (dur, -1.0 - mx, max(0, dur - 0.35)), wav])
                subprocess.check_call(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libmp3lame', '-q:a', '3', wav[:-4] + '.mp3'])
                if install:   # 依頼者が選んだ物を入れる: sounds/mob/roar/<名前>.ogg(音の名前は mob.roar.<名前>。ModSounds.ROARS と sounds.json)
                    ogg = os.path.join(SOUNDS, 'mob/roar', name + '.ogg')
                    os.makedirs(os.path.dirname(ogg), exist_ok=True)
                    subprocess.check_call(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libvorbis', '-q:a', '6', ogg + '.part.ogg'])
                    os.replace(ogg + '.part.ogg', ogg)
                made.append((num, name, jp, dur, note, wav))
                print('%02d %-20s %.2f 秒  %s  素材 %s' % (num, name, dur, note, ', '.join(lic)))
        finally:
            os.chdir(cwd)
    return made


def main():
    if '--throw' in sys.argv:
        if '--install' in sys.argv:
            siege(list(THROW_INSTALL), THROW, 'throw', THROW_INSTALL)
        else:
            siege([a for a in sys.argv[1:] if not a.startswith('--')], THROW, 'throw')
        return
    if '--siege' in sys.argv:
        siege([a for a in sys.argv[1:] if not a.startswith('--')])
        return
    if '--roars' in sys.argv:
        roars([a for a in sys.argv[1:] if not a.startswith('--')], install='--install' in sys.argv)
        return
    names = sys.argv[1:] or list(SFX)
    lum = lumina()
    with tempfile.TemporaryDirectory() as work:
        cwd = os.getcwd()
        os.chdir(lum)
        try:
            for n in names:
                build(n, lum, work)
        finally:
            os.chdir(cwd)


if __name__ == '__main__':
    main()
