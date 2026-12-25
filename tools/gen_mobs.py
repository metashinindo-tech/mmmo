"""P1 の雑魚 4 種とボスのモデル・絵・動き(GeckoLib)。敵はバニラと同じ質感(tools/vanilla_geo.py)、NPC は geo_export。python3 tools/gen_mobs.py [名前...]
出力: assets/mmmo/geo/entity/<名前>.geo.json、textures/entity/<名前>.png(+ _glowmask)、animations/entity/<名前>.animation.json、
      tools/preview/mob_<名前>.png(前・横・後ろ・斜め上 + 技の途中)

座標(KNOWHOW §10.2): モデルは Java の空間(1/16 ブロック、y 下向き、足元 y=24、前が z 負、+x がモブの左)。
動きの回転は度(Java と同じ符号: x 正 = 前へ倒れる)、位置は y 上向き。
技の時刻(溜め・発動・硬直の tick)は MOVES に1か所で書き、data/mmmo/rpg/mob_moves/<モブ>.json に書き出す(Java の技はこの表を引く)。
反応の長さ(FLINCH_TICKS など)は Java の MmmoMob と同じ値にする(GameTest が動きの長さと突き合わせる)。
怯み(4方向)・ダウン・崩れ・死亡は、全部のモブに同じ形で自動で足す(KNOWHOW §10.4)。

歩きは gait_lib.py の逆運動学で、足を地面に固定して作る(足が滑らない)。歩容ごとの周期と歩幅は assets/mmmo/gaits.json に書き、
Java(mob/Gaits)が実際の速さに合う歩容を選んで再生の速さを合わせる。main() が滑りを測り、0.6px を超えたら止める。
動きのコマ並べ(tools/preview/motion_<モブ>_<動き>.png)で形を確かめる。

調べたこと(実物の体と歩き方。2026-11 に Web で調査):
- 歩容は速さで変わる。境目はフルード数 Fr = 速さ² ÷(重力 × 脚の長さ)で決まり、体の大きさが違っても同じ: 常歩 → 速歩は Fr 0.35〜0.6、
  速歩 → 襲歩は Fr 2〜3。同じ Fr なら、歩幅 ÷ 脚の長さ・接地率・位相が同じになる(力学的な相似)。大きさの違う体へは √(脚の長さの比)で時間と速さを直す。
- 犬(肩の高さ 0.61m のマリノア 5 頭、0.4〜10 m/s)の計測: 周期 = 0.383 + 1.168·e^(−速さ) 秒(4 m/s から先はほぼ 0.4 秒で一定、歩幅だけが伸びる)、
  接地率 = 0.652 − 0.21·ln(速さ)(2 m/s から先は 0.5 を切る)、遊脚は約 0.27 秒で一定。常歩は 1.2〜1.3 m/s で接地率 0.58〜0.64、速歩は 2.3〜2.5 m/s で 0.42。
  位相(周期の割合): 常歩 = 同じ側の前足は後ろ足の 0.16〜0.25 あと、速歩 = 対角が同時、回転襲歩 = 前・前(0.2 あと)・後ろ・後ろ。
  襲歩の宙に浮く間は、前足が離れた後(背を丸めて後ろ脚を引き込む)が先に現れ、もっと速いと後ろ足が離れた後(伸び切る)も現れる。背の屈伸は 8 m/s から先で目立つ。
- 四つ足の体: 重心は前脚のすぐ後ろ。後ろ脚が押し、前脚は受け止める。頭と首の上げ下げで重心を動かす。速いほど足は体の中心線の近くに着く。
  着地の直前に足を後ろへ引き、地面と同じ速さで着く(着地で足が滑らない)。肉食の獣は胴を曲げて歩幅を稼ぎ、草食の獣は胴が硬く脚で稼ぐ。
- 狼: 肩の高さ 80〜85cm・体の長さ 105〜160cm・尾 29〜50cm。脚は他の犬の仲間より長く、胸は深く(肘まで下がる)幅が狭い。首は太く、肩から首の上の毛が長い。
  頭は大きく鼻面は長くて太い。耳は小さい三角。ふだんは速歩で移動し、足跡の間隔は 56〜86cm(1 周期で 1.1〜1.7m)。緩い襲歩では頭が上がってから沈む。
  犬の骨: 肩甲骨は地面に対して約 45 度、上腕は肩甲骨とほぼ直角、肩の上から肘までと肘から地面までがほぼ同じ長さ。
- 猪: 前が重いくさび形(見た目の 7 割が前半分)。肩甲骨の後ろが盛り上がり、首は太く短くてほぼ動かない。頭は体の長さの 1/3。脚は短く細く、後ろ半身は小さい。
  豚の常歩は 2 本と 3 本で交互に支え、対角の脚が揃いやすい。驚くと短く速く走ってから速歩に落ちる。全力は時速 40〜48km の跳ねる襲歩。
- 人の歩き: 接地 6 割・遊脚 4 割、両足が着く間が 2 割。かかとで着き(膝は伸び、股関節は 30 度前)、足の裏が着き、かかとが上がって指の付け根で蹴る(膝は 30〜40 度、
  遊脚で 65 度まで曲がる)。骨盤は振り出す側が約 8 度前へ回り、遊脚の側が約 5 度下がる。体は片足で立つ時に一番高く、両足が着く時に一番低い。走りには両足が着く間が無い。
- チンパンジーの二足歩行(腰と膝を曲げたまま): 骨盤の回しが人の約 5 倍で、同じ速さなら歩幅が人より長い。骨盤と脚の動きが大きく、左右の揺れも大きい → ゴブリンに使う。
- 重い体の歩き: 回転を遅くし、着地のあと腰が大きく沈んでから、ゆっくり持ち上がる(速く落ちて、ゆっくり上がる)。左右の手足を同じ時刻に同じ形にしない → 番人に使う。
- ナメクジ・カタツムリ: 足の裏を後ろから前へ筋肉の波が走る。波と波の間は地面に止まり、体の縁は一定の速さで滑る → スライムに使う。
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from anim_lib import Pose, S, kp, sample, sm, write
from geo_export import export
import vanilla_geo
from gait_lib import Biped, Quad, Skel, Spider, slip_report
from geoshot import anim_pose, shot
from model_dsl import Model

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
PREVIEW = os.path.join(ROOT, 'tools/preview')

# 技の動き: モブ → {名前: (溜め tick, 発動の後 tick, 硬直 tick)}。合計 / 20 が動きの長さ
MOVES = {
    'meadow_slime': {'tackle': (12, 4, 10), 'slam': (16, 6, 18)},
    'plains_wolf': {'bite': (8, 3, 6), 'lunge': (14, 6, 14), 'howl': (10, 20, 4)},
    'horned_boar': {'gore': (10, 4, 8), 'charge': (20, 24, 30), 'bristle': (6, 40, 4)},
    'goblin': {'slash': (10, 12, 8), 'throw': (12, 2, 8), 'guard': (2, 40, 4), 'hop': (0, 8, 4)},
    # リーフェ P4 の新しい敵(依頼者の決定 2026-11-14 案 A)
    'scarecrow': {'slash': (12, 12, 10), 'throw': (14, 2, 10), 'guard': (2, 40, 4), 'hop': (0, 8, 4)},
    # 傀儡子の傀儡(味方。skill/puppet。依頼者の指示 2026-11-17)。盾 = slash(斬る)・guard(挑発)、術 = throw(術を放つ)・guard(補助と回復の詠唱)
    'puppet_guard': {'slash': (10, 6, 8), 'throw': (12, 2, 8), 'guard': (6, 14, 6), 'hop': (0, 8, 4)},
    'puppet_mage': {'slash': (10, 6, 8), 'throw': (10, 2, 8), 'guard': (6, 14, 6), 'hop': (0, 8, 4)},
    'goblin_warlord': {'slash': (14, 12, 12), 'throw': (14, 2, 10), 'guard': (2, 60, 6), 'hop': (0, 8, 4)},
    'flower_bee': {'sting': (10, 6, 10), 'pollen': (16, 4, 16)},
    'crystal_bison': {'gore': (12, 4, 10), 'charge': (22, 24, 32), 'bristle': (6, 50, 6)},
    # ボス(風穴の番人): 技 8 種 + 形態変化の咆哮
    'gale_warden': {'slam': (14, 4, 16), 'sweep': (16, 6, 16), 'stomp': (18, 4, 18), 'gale_shot': (12, 16, 10), 'charge': (20, 24, 30),
                    'tornado': (16, 30, 12), 'guard': (6, 60, 6), 'storm': (40, 6, 30), 'roar': (0, 30, 10)},
    # エルダ大森林(P4)
    'moss_wolf': {'bite': (8, 3, 6), 'lunge': (16, 6, 14)},
    'horned_deer': {'toss': (12, 4, 10), 'charge': (18, 20, 28), 'guard': (4, 40, 6)},
    'thorn_spider': {'bite': (8, 3, 8), 'web': (14, 2, 12)},
    'spore_fungus': {'headbutt': (10, 4, 10), 'spores': (18, 8, 16)},
    'wisp': {'bolt': (12, 2, 10), 'burst': (20, 4, 24)},
    'hollow_man': {'claw': (12, 5, 12), 'grab': (20, 8, 24)},
    'sapling_sentinel': {'smash': (20, 4, 22), 'roots': (24, 10, 20)},
    'queen_spider': {'bite': (10, 3, 10), 'net': (16, 2, 14), 'rain': (20, 10, 16), 'summon': (14, 20, 10)},
    # ボス(蝕まれた森の精霊): 技 10 種 + 咆哮。溜めの長さ = 予兆の赤いエリアが埋まる時間
    'blighted_spirit': {'gore': (14, 4, 14), 'sweep': (18, 5, 16), 'stomp': (20, 4, 18), 'charge': (24, 22, 30), 'roots': (16, 26, 12),
                        'spore_rain': (30, 30, 16), 'guard': (6, 60, 6), 'root_line': (18, 12, 16), 'bloom': (36, 6, 30),
                        'root_field': (22, 20, 18), 'roar': (0, 30, 10)},
    # ボス祭壇(P4): 苔狼の王・歩く古樹・虚ろの騎士。技 8〜9 種 + 咆哮。溜めの長さ = 赤いエリアが埋まる時間
    'moss_wolf_king': {'bite': (10, 3, 10), 'claw': (14, 5, 14), 'lunge': (18, 6, 16), 'rush': (18, 22, 26), 'howl': (16, 24, 8),
                       'tail': (10, 4, 10), 'circle': (10, 40, 20), 'moon': (30, 6, 24), 'roar': (0, 30, 10)},
    'walking_ancient': {'smash': (20, 4, 22), 'vine_lash': (16, 6, 16), 'stomp': (22, 4, 20), 'roots': (20, 24, 16), 'leaf_storm': (30, 30, 18),
                        'guard': (6, 60, 6), 'seeds': (14, 10, 12), 'uproot': (22, 14, 18), 'topple': (40, 8, 44), 'bloom': (30, 60, 16), 'roar': (0, 30, 10)},
    'hollow_knight': {'slash': (12, 4, 12), 'combo': (10, 30, 16), 'thrust': (14, 4, 12), 'lunge': (16, 14, 20), 'parry': (4, 40, 6),
                      'cleave': (28, 4, 26), 'wave': (22, 14, 18), 'blades': (26, 26, 16), 'roar': (0, 30, 10)},
    # 森に呑まれた神殿(P4。エルダの 2 つ目のダンジョン): 大角の甲虫と、主の大角の甲虫の女王(技 9 種 + 咆哮)
    'horn_beetle': {'gore': (10, 3, 10), 'charge': (16, 16, 22)},
    # グラシエ山脈(P4。Lv30〜40。依頼者の決定 2026-11-14: 案 A「氷と封印」)
    'frost_wolf': {'bite': (8, 3, 6), 'lunge': (14, 6, 14), 'howl': (14, 20, 8)},
    'ice_ibex': {'toss': (12, 4, 10), 'charge': (18, 20, 28), 'guard': (4, 40, 6)},
    'snow_leopard': {'bite': (8, 4, 8), 'lunge': (16, 6, 16), 'tail_lash': (12, 6, 14)},
    'frost_sprite': {'bolt': (12, 2, 10), 'burst': (22, 4, 24)},
    'frozen_keeper': {'smash': (22, 4, 24), 'roots': (26, 10, 22)},
    'key_hunter': {'slash': (10, 4, 12), 'lunge': (14, 5, 16), 'hook': (18, 8, 20)},
    'ice_ape': {'slash': (16, 12, 14), 'throw': (18, 3, 12), 'pound': (24, 4, 26), 'roar': (14, 20, 10)},
    'hunter_captain': {'slash': (10, 4, 12), 'lunge': (14, 5, 16), 'hook': (18, 8, 20), 'cleave': (22, 4, 24), 'call': (12, 16, 8)},
    'snow_leopard_queen': {'bite': (10, 4, 10), 'lunge': (18, 6, 18), 'tail_lash': (14, 6, 16), 'howl': (16, 24, 8), 'claw': (14, 5, 14),
                           'twin_lash': (22, 6, 22), 'rush': (12, 40, 22), 'roar': (0, 30, 10)},
    'ice_ape_king': {'slash': (16, 12, 14), 'throw': (18, 3, 12), 'pound': (24, 4, 26), 'leap': (20, 14, 24), 'avalanche': (22, 24, 18), 'roar': (0, 30, 10)},
    'coin_agent': {'slash': (10, 4, 12), 'lunge': (14, 5, 16), 'hook': (18, 8, 20), 'cleave': (22, 4, 24), 'coin_storm': (20, 24, 16), 'coin_burst': (18, 4, 20),
                   'call': (12, 16, 8), 'roar': (0, 30, 10)},
    'glacier_worm': {'bite': (14, 4, 14), 'sweep': (18, 8, 18), 'slam': (26, 16, 30), 'breath': (24, 30, 18), 'spit': (16, 18, 14), 'burrow': (24, 50, 26),
                     'tremor': (22, 20, 18), 'charge': (18, 24, 22), 'geyser': (20, 60, 26), 'roar': (0, 30, 10)},
    'beetle_queen': {'gore': (14, 4, 14), 'sweep': (16, 5, 16), 'charge': (18, 22, 28), 'shell': (6, 60, 8), 'brood': (16, 20, 10),
                     'spray': (16, 12, 12), 'slam': (22, 4, 20), 'glide': (16, 30, 24), 'dive': (24, 12, 30), 'roar': (0, 30, 10)},
    # 死者の都(P4。ノクトの 1 つ目のダンジョン)の主: 硬貨の大蛇(技 9 種 + 咆哮)
    'coin_serpent': {'bite': (12, 4, 14), 'tail': (16, 5, 16), 'rush': (18, 22, 28), 'coil': (14, 40, 20), 'scatter': (16, 6, 14),
                     'toll': (20, 10, 18), 'guard': (6, 60, 8), 'breath': (16, 12, 12), 'souls': (24, 20, 24), 'roar': (0, 30, 10)},
    # ノクト湿地(P4)の敵 8 種(願いの裏返し 8 つ)。溜め・発動・硬直(tick)
    'coffin_turtle': {'bite': (12, 4, 12), 'lid': (22, 6, 20), 'cage': (24, 12, 20)},
    'lantern_heron': {'peck': (10, 3, 10), 'glare': (20, 6, 18), 'flit': (6, 8, 8)},
    'coin_loach': {'bite': (10, 4, 10), 'spit': (14, 2, 12), 'gulp': (22, 8, 24)},
    'eye_toad': {'tongue': (12, 3, 12), 'stomp': (20, 10, 20), 'gaze': (24, 10, 20)},
    'weed_embracer': {'lash': (12, 5, 12), 'embrace': (20, 8, 24), 'tangle': (22, 10, 20)},
    'rotten_boatman': {'sweep': (14, 5, 14), 'anchor': (24, 12, 20), 'whirl': (22, 8, 20)},
    'peat_walker': {'punch': (12, 5, 12), 'slam': (22, 5, 22)},
    'puppet_spider': {'bite': (10, 4, 10), 'strings': (14, 2, 12), 'puppet': (24, 12, 20)},
    # 人形師の館(P4。ノクトの 2 つ目のダンジョン)の主: 糸繰りの女王(技 9 種 + 咆哮)
    'puppet_queen': {'bite': (12, 4, 14), 'sweep': (16, 5, 16), 'swing': (22, 14, 26), 'strings': (16, 4, 14), 'puppet': (24, 12, 20),
                     'web': (16, 6, 14), 'dolls': (20, 10, 18), 'guard': (6, 60, 8), 'curtain': (28, 10, 26), 'roar': (0, 30, 10)},
    # ノクトの祭壇の主(P4): 終わらない葬列・沈み鐘の大宿借り・恨みの鯨(技 8〜9 種 + 咆哮)
    'endless_procession': {'bite': (12, 4, 14), 'sweep': (16, 5, 16), 'trample': (22, 4, 22), 'march': (18, 24, 28), 'lanterns': (20, 16, 18),
                           'bell': (18, 10, 18), 'guard': (6, 60, 8), 'dirge': (32, 30, 30), 'roar': (0, 30, 10)},
    'bell_hermit': {'pinch': (12, 4, 14), 'sweep': (16, 5, 16), 'hug': (18, 8, 24), 'toll': (18, 10, 18), 'cage': (24, 12, 20), 'burrow': (24, 14, 26),
                    'spit': (14, 12, 12), 'guard': (6, 60, 8), 'knell': (30, 36, 30), 'roar': (0, 30, 10)},
    'grudge_whale': {'gulp': (14, 6, 16), 'tail': (16, 5, 18), 'fin': (14, 6, 16), 'harpoons': (20, 12, 18), 'breach': (30, 14, 34), 'song': (24, 16, 20),
                     'fog': (18, 30, 18), 'deluge': (34, 40, 34), 'roar': (0, 30, 10)},
    # リーフェ P4: ゴブリンの地下砦の主(技 8 種 + 形態変化の咆哮)
    'goblin_chief': {'cleave': (16, 4, 16), 'spin': (18, 6, 18), 'leap': (18, 6, 22), 'scrap': (14, 24, 12), 'call': (16, 24, 8),
                     'rush': (18, 22, 26), 'quake': (16, 26, 22), 'burst': (36, 6, 30), 'roar': (0, 30, 10)},
    # リーフェ P4: ボス祭壇の主 3(技 8 種 + 形態変化の咆哮)
    'plains_wolf_lord': {'bite': (10, 3, 10), 'claw': (14, 5, 14), 'lunge': (18, 6, 16), 'rush': (18, 22, 26), 'howl': (16, 24, 8),
                         'tail': (10, 4, 10), 'gale': (20, 6, 20), 'cyclone': (34, 6, 28), 'roar': (0, 30, 10)},
    'horned_boar_lord': {'gore': (12, 4, 12), 'charge': (20, 24, 30), 'bristle': (6, 60, 8), 'sweep': (16, 5, 16), 'stomp': (18, 4, 18),
                         'uproot': (16, 22, 18), 'rampage': (16, 40, 30), 'boulders': (20, 24, 16), 'roar': (0, 30, 10)},
    'meadow_slime_lord': {'tackle': (12, 4, 12), 'slam': (18, 4, 18), 'bounce': (18, 8, 20), 'split': (16, 20, 10), 'spit': (14, 22, 12),
                          'roll': (16, 22, 24), 'hops': (14, 30, 22), 'flash': (34, 6, 28), 'roar': (0, 30, 10)},
}
# 共通の反応の長さ(tick)。Java の MmmoMob と合わせる
FLINCH_TICKS, DOWN_TICKS, BREAK_TICKS = 10, 40, 60
# 歩容の表: モブ → [{anim, length, stride, min_speed}](遅い順)。assets/mmmo/gaits.json に書く
GAITS = {}


def length(mob, move):
    w, a, r = MOVES[mob][move]
    return (w + a + r) / 20.0


def phase(t, mob, move):
    """技の動きの中の位置: (段階, 段階の中の割合)。段階 = 'wind' / 'act' / 'rec'。"""
    w, a, r = (x / 20.0 for x in MOVES[mob][move])
    if t < w: return 'wind', t / w if w else 1.0
    if t < w + a: return 'act', (t - w) / a if a else 1.0
    return 'rec', (t - w - a) / r if r else 1.0


# ================================================================== 共通の反応(全モブ)
def reactions(L_hit=FLINCH_TICKS / 20.0, hold=None, collapse=None):
    """hold(pose, k): 怯みの強さ k(0〜1)に合わせて、脚などを書き足す(歩きの上書き)。
    collapse(pose, k, dead): 崩れ落ちた姿勢を書く(k: 0 = 立ち、1 = 倒れ切り。dead: 0〜1 = 息絶えて力が抜ける分)。
    体ごと横へ倒す動きは使わない(依頼者の指定 2026-11-12)。体つきごとの崩れ方: 四つ足 = 脚が折れて伏せる、ゴブリン = 尻もち、
    番人 = 片膝をつく、スライム = 平たく潰れる。死ぬ時は崩れた姿のまま灰になる(灰の粒は Java の mob/DeathAsh)。"""
    def H(pose, k):
        if hold: hold(pose, k)
        return pose

    def flinch(axis, sign):
        def fn(t):
            k = kp(t, [(0, 0.0), (0.06, 1.0), (0.2, 0.7), (L_hit, 0.0)])
            p = Pose()
            if axis == 'x': p.r('hurt', x=sign * 18 * k).p('root', z=-sign * 0.8 * k)
            else: p.r('hurt', z=sign * 16 * k).p('root', x=sign * 0.6 * k)
            return H(p, k)
        return sample(L_hit, fn, loop=False)

    def down(L):
        # ダウン: 一気に崩れ落ち、しばらく動けず、最後に立ち直る
        def fn(t):
            k = kp(t, [(0, 0.0), (0.12, 0.35), (0.32, 1.0), (L - 0.55, 1.0), (L - 0.08, 0.0)])
            heave = 0.04 * S(t, 0.9) if 0.4 < t < L - 0.6 else 0.0     # 荒い息
            return collapse(Pose(), min(1.0, k + heave), 0.0)
        return sample(L, fn, loop=False)

    def broken(L):
        # 崩れ: よろめいて踏みとどまろうとしてから、力が抜けて崩れ落ちる。長く動けない
        def fn(t):
            sway = kp(t, [(0, 0.0), (0.12, 1.0), (0.5, 1.0), (0.72, 0.0)]) * S(t, 0.36)
            k = kp(t, [(0, 0.0), (0.15, 0.22), (0.5, 0.16), (0.9, 1.0), (L - 0.6, 1.0), (L - 0.08, 0.0)])
            heave = 0.05 * S(t, 1.1) if 1.0 < t < L - 0.7 else 0.0
            return collapse(Pose(), min(1.0, k + heave), 0.0).r('hurt', z=5 * sway)
        return sample(L, fn, loop=False)

    def death(t):
        k = kp(t, [(0, 0.0), (0.15, 0.3), (0.5, 1.0)])
        return collapse(Pose(), k, kp(t, [(0.3, 0.0), (0.8, 1.0)]))

    return {
        'flinch_front': flinch('x', -1), 'flinch_back': flinch('x', 1),
        'flinch_left': flinch('z', 1), 'flinch_right': flinch('z', -1),
        'down': down(DOWN_TICKS / 20.0), 'break': broken(BREAK_TICKS / 20.0),
        'death': sample(1.0, death, loop=False, hold=True),
    }


# ================================================================== 四つ足(狼・猪)
def quad(m, M, body_y, body, head, legs, tail):
    """body: (幅, 高さ, 長さ)、head: (幅, 高さ, 長さ, 首の高さ)、legs: (太さ, 長さ, 前後の位置)。骨: body head jaw leg_fl/fr/hl/hr tail。"""
    bw, bh, bl = body
    b = m.part(m.root, (0, body_y, 0), name='body')
    m.box(b, M['body'], -bw / 2, -bh / 2, -bl / 2, bw, bh, bl)
    hw, hh, hl, hy = head
    h = m.part(b, (0, hy, -bl / 2), name='head')
    m.box(h, M['head'], -hw / 2, -hh / 2, -hl, hw, hh, hl)
    jaw = m.part(h, (0, hh / 2 - 0.5, -hl * 0.4), name='jaw')
    lt, ll, lz = legs
    for name, x, z in (('leg_fl', 1, -1), ('leg_fr', -1, -1), ('leg_hl', 1, 1), ('leg_hr', -1, 1)):
        g = m.part(b, (x * (bw / 2 - lt / 2), 24 - body_y - ll, z * lz), name=name)
        m.box(g, M['leg'], -lt / 2, 0, -lt / 2, lt, ll, lt)
    tl = m.part(b, (0, -bh / 2 + 1, bl / 2), (-0.7, 0, 0), name='tail') if tail else None
    return b, h, jaw, tl


def quad_walk(L, swing, bob):
    def fn(t):
        a = swing * S(t, L)
        return (Pose().r('leg_fl', x=a).r('leg_hr', x=a).r('leg_fr', x=-a).r('leg_hl', x=-a)
                .p('body', y=bob * abs(S(t, L))).r('head', x=2 * S(t, L, 2)).r('tail', y=10 * S(t, L)))
    return fn


def rad(d):
    return math.radians(d)


def wolf(moss=False, frost=False, leopard=False, spirit=False, morph=False):
    """平原狼(moss = True で苔狼: 色を森の色にし、背と肩と尾に苔の房を足す。骨と大きさは同じ)。実物の狼の体つき: 肩の高さ 80〜85cm・脚が長い・胸は深くて幅が狭い・腹は巻き上がる・首は太く毛が長い・
    頭は大きく鼻面が長い・耳は小さい三角・尾は長く垂らす。趾行(指で立つ): かかと(hock)は地面から高い。
    骨: 肩甲骨は前下がり、上腕は後ろ下がりで肘は胸の底の高さ、前腕はほぼ垂直。大腿は前下がり、下腿は後ろ下がり、中足はほぼ垂直。
    絵はバニラと同じ質感(箱は整数の大きさ、目や模様は塗りの印)。"""
    m = Model()
    FUR, PALE, DARK, NOSE, EYE, TOOTH = range(6)
    mats = {FUR: ('fur', (138, 128, 110)), PALE: ('fur', (204, 196, 176)), DARK: ('fur', (92, 84, 74)),
            NOSE: ('flat', (34, 30, 30)), EYE: ('eye', (255, 196, 70)), TOOTH: ('bone', (236, 230, 214))}
    MOSS, LICHEN, ICE, ICE_DK, GLOW = 6, 7, 8, 9, 10
    if leopard:
        # 雪豹(グラシエ): 淡い灰白の毛、目は淡い緑灰に光る。斑紋は氷の欠片
        mats.update({FUR: ('fur', (208, 206, 200)), PALE: ('fur', (238, 236, 230)), DARK: ('fur', (96, 98, 104)),
                     EYE: ('eye', (176, 236, 210)), ICE: ('crystal', (172, 224, 250)), ICE_DK: ('crystal', (98, 156, 214)), GLOW: ('glow', (150, 236, 255))})
    if frost:
        # 霜牙狼(グラシエ): 冬毛の白と灰青、目は淡い水色に光る
        mats.update({FUR: ('fur', (214, 220, 228)), PALE: ('fur', (240, 242, 246)), DARK: ('fur', (120, 134, 156)),
                     EYE: ('eye', (140, 232, 255)), ICE: ('crystal', (172, 224, 250)), ICE_DK: ('crystal', (98, 156, 214)), GLOW: ('glow', (150, 236, 255))})
    if moss:
        mats.update({FUR: ('fur', (84, 92, 72)), PALE: ('fur', (150, 156, 128)), DARK: ('fur', (52, 60, 46)),
                     EYE: ('eye', (170, 255, 120)), MOSS: ('moss', (84, 126, 48)), LICHEN: ('moss', (150, 168, 92))})
    body = m.part(m.root, (0, 12.6, 0), name='body')
    chest = m.part(body, (0, 0, 0), name='chest')
    loin = m.part(body, (0, 0, 0), name='loin')
    m.box(chest, FUR, -3, -3, -8, 6, 7, 9)            # 胸郭(深く、幅は狭い)
    m.box(chest, PALE, -2.5, 0, -9, 5, 5, 2)          # 胸の前の飾り毛
    m.box(loin, FUR, -2.5, -2.4, 1, 5, 5, 5)          # 腰(腹は巻き上がる)
    m.box(loin, FUR, -2.5, -2.2, 5, 5, 6, 4)          # 骨盤
    B = {}
    for s, sx in (('l', 1), ('r', -1)):
        sc = m.part(chest, (sx * 2.5, -1.6, -4.6), (rad(-35), 0, 0), name='scapula_f' + s)
        m.box(sc, FUR, -0.4 if sx > 0 else -0.6, -0.8, -1.5, 1, 5, 3)
        arm = m.part(sc, (-sx * 0.5, 4.0, 0), (rad(80), 0, 0), name='arm_f' + s)
        m.box(arm, FUR, -1, -0.5, -1, 2, 5, 3)
        fa = m.part(arm, (0, 4.2, 0), (rad(-50), 0, 0), name='forearm_f' + s)
        m.box(fa, PALE, -1, -0.2, -1, 2, 5, 2)
        pa = m.part(fa, (0, 5.0, 0), (rad(-10), 0, 0), name='pastern_f' + s)
        m.box(pa, PALE, -1, -0.2, -1, 2, 2, 2)
        paw = m.part(pa, (0, 1.3, 0), (rad(15), 0, 0), name='paw_f' + s)
        m.box(paw, PALE, -1, -0.48, -2.2, 2, 1, 3)
        th = m.part(loin, (sx * 2.0, 0.33, 6.0), (rad(-30), 0, 0), name='thigh_h' + s)
        m.box(th, FUR, -1.5, -1, -1.5, 3, 6, 4)
        sh = m.part(th, (0, 4.6, 0), (rad(75), 0, 0), name='shin_h' + s)
        m.box(sh, PALE, -1, -0.2, -1, 2, 5, 2)
        hk = m.part(sh, (0, 4.9, 0), (rad(-50), 0, 0), name='hock_h' + s)
        m.box(hk, PALE, -1, -0.3, -1, 2, 3, 2)
        paw = m.part(hk, (0, 3.0, 0), (rad(5), 0, 0), name='paw_h' + s)
        m.box(paw, PALE, -1, -0.36, -2, 2, 1, 3)
        B['arm' + s], B['th' + s] = arm, th
    neck = m.part(chest, (0, -1.0, -7.6), (rad(-38), 0, 0), name='neck')
    m.box(neck, FUR, -2, -2, -5, 4, 4, 6)
    m.box(neck, PALE, -2.5, 0.5, -4, 5, 2, 4)         # 首の下の長い毛
    head = m.part(neck, (0, -0.3, -4.4), (rad(62), 0, 0), name='head')   # 鼻先を水平より少し下へ(46 度では上を向いて見えた: 依頼者の指摘 2026-11-13)
    m.box(head, FUR, -2.5, -2.5, -4, 5, 4, 5)
    if leopard:
        m.box(head, FUR, -1.5, -0.6, -5.6, 3, 2.4, 1.8)  # 猫の短い鼻面
        m.box(head, PALE, -3.0, -0.8, -3.2, 6, 2.4, 3)   # 張った頬
    else:
        m.box(head, FUR, -1.5, -0.5, -7, 3, 2, 3)         # 鼻面
    ears = {}
    for sx in (-1, 1):
        ear = m.part(head, (sx * (2.0 if leopard else 1.5), -2.4, -0.5), (rad(-6), 0, sx * 0.12), name='ear_' + ('l' if sx > 0 else 'r'))
        if leopard: m.box(ear, FUR, -0.8, -1.2, -0.5, 1.6, 1.2, 1)     # 小さく丸い耳
        else: m.box(ear, FUR, -1, -2, -0.5, 2, 2, 1)
        ears[sx] = ear
    jaw = m.part(head, (0, 1.4, -3.2), name='jaw')
    m.box(jaw, PALE, -1.5, 0, -3.6 if not leopard else -2.2, 3, 1, 4 if not leopard else 2.6)
    if leopard:
        # 雪豹の尾: 体と同じくらい長く太い。先の半分は氷の鞭に置き換わる(節ごとに外へ向いた氷の棘、芯が光る)
        t1 = m.part(loin, (0, -1.3, 8.4), (rad(-38), 0, 0), name='tail1')
        m.box(t1, FUR, -1.3, -1.3, -0.3, 2.6, 2.6, 6)
        t2 = m.part(t1, (0, 0, 5.6), (rad(12), 0, 0), name='tail2')
        m.box(t2, FUR, -1.4, -1.4, 0, 2.8, 2.8, 4)
        m.box(t2, ICE_DK, -1.2, -1.2, 3.6, 2.4, 2.4, 2.4)
        t3 = m.part(t2, (0, 0, 5.6), (rad(18), 0, 0), name='tail3')
        for i in range(4):
            m.box(t3, ICE if i % 2 else ICE_DK, -0.9 + i * 0.12, -0.9 + i * 0.12, i * 1.8, 1.8 - i * 0.24, 1.8 - i * 0.24, 1.9)
            for sx in (-1, 1):
                sp = m.part(t3, (sx * 0.8, -0.6, i * 1.8 + 0.8), (rad(-30), 0, sx * rad(55)))
                m.box(sp, ICE, -0.3, -1.6 + i * 0.25, -0.3, 0.6, 1.6 - i * 0.25, 0.6)
        m.box(t3, GLOW, -0.25, -0.25, 0.4, 0.5, 0.5, 6.4)
    else:
        t1 = m.part(loin, (0, -1.3, 8.4), (rad(-62), 0, 0), name='tail1')
        m.box(t1, FUR, -1, -1, -0.3, 2, 2, 4)
        t2 = m.part(t1, (0, 0, 3.0), (rad(-10), 0, 0), name='tail2')
        m.box(t2, FUR, -1.5, -1.5, 0, 3, 3, 4)
        t3 = m.part(t2, (0, 0, 3.2), (rad(8), 0, 0), name='tail3')
        m.box(t3, FUR, -1, -1, 0, 2, 2, 3)
    decals = [
        (EYE, head, -2.5, -1.6, -4.2, 1, 1, 0.4), (EYE, head, 1.5, -1.6, -4.2, 1, 1, 0.4),
        (DARK, head, -2.5, -2.7, -4, 5, 0.4, 5),                         # 頭の上の濃い毛
        (NOSE, head, -0.5, -0.6, -7.2, 1, 1, 0.4),
        (PALE, head, -2.7, -0.5, -4, 0.4, 2, 3), (PALE, head, 2.3, -0.5, -4, 0.4, 2, 3),   # 頬の白い毛
        (TOOTH, jaw, -1.5, -0.2, -3.8, 3, 1, 0.4),
        (DARK, ears[-1], -1, -2.2, -0.5, 2, 1, 1), (DARK, ears[1], -1, -2.2, -0.5, 2, 1, 1),
        (DARK, chest, -2, -3.2, -8, 4, 0.4, 9), (DARK, loin, -1.5, -2.6, 1, 3, 0.4, 8), (DARK, neck, -1, -2.2, -5, 2, 0.4, 6),   # 背の濃い毛
        (PALE, chest, -3, 3.8, -8, 6, 0.4, 9), (PALE, loin, -2.5, 2.4, 1, 5, 0.4, 5),      # 腹
    ]
    if not leopard: decals.append((DARK, t3, -1, -1, 2, 2, 2, 1.2))      # 尾の先
    if not (moss or frost or leopard or spirit or morph):
        # ファンタジーの姿(依頼者の決定 2026-11-14 案 A。地域の主題「風と麦の平原が、風穴から漏れる歪んだ願いで変わり始める」):
        # 首から背へ、刃のような草の葉が鬣の代わりに生える(後ろへ寝た細い葉の列。先は黄色く枯れる)、尾の先半分は風の渦になって光る。
        # 借りた考え(形・名前は写さない): モンスターハンターの風をまとう古龍は、体の周りの風の層を見て間合いを測らせる → 尾の渦は
        # 遠目でも分かる大きさにし、跳びかかりの前に揺れが速くなる動きと組む(動きは今の lunge のまま)。
        BLADE, BLADE_T, WIND, WIND2 = 6, 7, 8, 9
        mats.update({BLADE: ('moss', (112, 168, 64)), BLADE_T: ('moss', (204, 196, 92)), WIND: ('glow', (190, 245, 232)), WIND2: ('glow', (120, 214, 220))})
        for (bone, z0, n, hgt) in ((neck, -4.5, 3, 4), (chest, -7.5, 5, 5), (loin, 1.5, 4, 4)):
            for i in range(n):
                z = z0 + i * 1.8
                for sx in (-1, 1):
                    m.box(bone, BLADE, -0.5, -hgt, -0.5, 1, hgt, 1, off=(sx * 0.9, -2.2 if bone is not loin else -2.0, z), rot=(rad(-48), 0, sx * rad(14)))
                    m.box(bone, BLADE_T, -0.5, -hgt - 1.6, -0.5, 1, 1.6, 1, off=(sx * 0.9, -2.2 if bone is not loin else -2.0, z), rot=(rad(-48), 0, sx * rad(14)))
        # 尾の渦(tail2 と tail3 の周りを巻く光る帯。毛の箱の上に重ねる)
        for (bone, ln, r) in ((t2, 4, 2.3), (t3, 3, 2.0)):
            for k in range(6):
                a = k * math.pi / 3
                m.box(bone, WIND if k % 2 == 0 else WIND2, -0.5, -0.5, 0, 1, 1, ln * 0.6,
                      off=(r * math.cos(a), r * math.sin(a), ln * (k / 6.0) * 0.6), rot=(0, 0, a + rad(35)))
        m.box(t3, WIND, -1.5, -1.5, 2.6, 3, 3, 2)
        m.box(t3, WIND2, -2.5, -0.5, 3.4, 5, 1, 1, rot=(0, 0, rad(30)))
    if spirit:
        # 願いの獣(召喚型デザリアの獣。依頼者の指示 2026-11-15: 見た目の作り直し)。コンセプト = 持ち主の願いが結晶になって獣の形をとった物。
        # 実物: 狼の体つきはそのまま(上の骨と箱)。毛は銀に近い白(描く時に願いの色を掛けるので、色の無い明るさで作る)。
        # 借りた考え(形・名前は写さない): モンスターハンターの幻獣(白い体・額の一本角・雷をまとう)= 額の角と体の周りの光で「ただの獣でない」を
        # 遠目で見せる。迅竜の刃の翼 = 前脚の外側に沿う刃の列で、跳びかかりの線を目で追える。
        # ありえない体: 肩と背骨は毛を食い破って生えた願いの結晶の柱に置き換わり、額から結晶の角が一本、尾は光の帯の三つ編み、
        # 前脚の外側に結晶の刃、足先は結晶の爪。結晶の芯と目は光る(_glowmask)。
        mats.update({FUR: ('fur', (214, 216, 226)), PALE: ('fur', (240, 242, 248)), DARK: ('fur', (160, 164, 182)),
                     EYE: ('eye', (255, 255, 255)), ICE: ('crystal', (236, 236, 255)), ICE_DK: ('crystal', (196, 198, 236)), GLOW: ('glow', (255, 255, 255))})

        def shard(parent, x, y, z, L, w, pitch, yaw, roll):
            f1 = m.part(parent, (x, y, z), (rad(pitch), rad(yaw), rad(roll)))
            m.box(f1, ICE_DK, -w / 2, -L * 0.6, -w / 2, w, L * 0.6, w)
            f2 = m.part(f1, (0, -L * 0.6, 0), (rad(-10), 0, 0))
            m.box(f2, ICE, -w * 0.32, -L * 0.4, -w * 0.32, w * 0.64, L * 0.4, w * 0.64)
            m.box(f1, GLOW, -w * 0.15, -L * 0.55, -w * 0.15, w * 0.3, L * 0.5, w * 0.3)
        for sx in (-1, 1):
            shard(chest, sx * 2.0, -2.8, -6.5, 6.0, 1.6, 30, 0, sx * 24)      # 肩の柱(前へ)
            shard(chest, sx * 2.3, -2.2, -4.0, 4.4, 1.3, 14, 0, sx * 36)
            shard(loin, sx * 1.8, -2.0, 5.5, 3.2, 1.0, -16, 0, sx * 30)       # 腰の柱(後ろへ)
            for i in range(3):                                               # 前脚の外側の刃の列
                shard(B['arm' + ('l' if sx > 0 else 'r')], sx * 1.0, 1.0 + i * 1.3, 0.6, 2.4 - i * 0.4, 0.6, 115, 0, sx * 70)
        for i, (z, L) in enumerate(((-7.0, 3.6), (-5.0, 4.4), (-3.0, 3.8), (-1.0, 3.0))):
            shard(chest, 0, -3.1, z, L, 1.0, -6 + i * 7, 0, 0)               # 背骨の結晶の列
        for z, L in ((2.6, 2.8), (4.6, 3.2), (6.8, 2.2)):
            shard(loin, 0, -2.5, z, L, 0.9, -12, 0, 0)
        shard(head, 0, -2.4, -3.2, 5.0, 1.2, -58, 0, 0)                      # 額の一本角(前上へ)
        for (bone, ln) in ((t1, 4), (t2, 4), (t3, 3)):                        # 尾は光の帯の三つ編み
            for k in range(3):
                a = k * math.pi * 2 / 3
                m.box(bone, GLOW if k == 0 else ICE, -0.4, -0.4, 0, 0.8, 0.8, ln, off=(1.1 * math.cos(a), 1.1 * math.sin(a), 0), rot=(0, 0, a))
        m.box(t3, GLOW, -0.8, -0.8, 2.8, 1.6, 1.6, 3.2)
        decals += [(GLOW, head, -2.6, -1.7, -4.25, 1.2, 1.0, 0.3), (GLOW, head, 1.4, -1.7, -4.25, 1.2, 1.0, 0.3),
                   (ICE_DK, chest, -3.2, -1.5, -7, 0.4, 3, 5), (ICE_DK, chest, 2.8, -1.5, -7, 0.4, 3, 5)]
    if moss:
        # 苔の房: 首から背、腰、尾の付け根(毛の上に盛る)。肩には地衣の斑
        m.box(chest, MOSS, -2.5, -4, -7, 5, 1, 7)
        m.box(chest, MOSS, -1.5, -5, -5, 3, 1, 3)
        m.box(loin, MOSS, -2, -3.4, 2, 4, 1, 5)
        m.box(neck, MOSS, -1.5, -3, -4, 3, 1, 4)
        m.box(t1, MOSS, -1, -2, 0, 2, 1, 3)
        decals += [(LICHEN, chest, -3.2, -2, -6, 0.4, 2, 3), (LICHEN, chest, 2.8, -1, -4, 0.4, 2, 2),
                   (LICHEN, loin, -2.7, -1, 4, 0.4, 2, 3), (MOSS, head, -1.5, -2.7, -3, 3, 0.4, 2)]
    if leopard:
        # 斑紋は氷の欠片(毛の上に埋まった薄い氷の板。黒い縁の代わりに濃い氷)と、肩の小さな結晶、目の光
        for part_, x, y, z, w, h in ((chest, -3.2, -2.0, -7.0, 0.4, 1.4), (chest, -3.2, 0.2, -4.0, 0.4, 1.2), (chest, 2.8, -1.4, -6.0, 0.4, 1.4),
                                     (chest, 2.8, 0.6, -2.6, 0.4, 1.2), (loin, -2.7, -1.6, 3.0, 0.4, 1.4), (loin, 2.3, -0.6, 4.5, 0.4, 1.4),
                                     (loin, -2.7, 0.2, 7.0, 0.4, 1.2), (loin, 2.3, -1.8, 7.6, 0.4, 1.2)):
            m.box(part_, ICE_DK, x, y, z, w, h, 1.6)
        for z in (-6.5, -3.5, 3.0, 6.0):
            m.box(chest if z < 0 else loin, ICE, -0.8, -3.6 if z < 0 else -3.0, z, 1.6, 0.9, 1.4)
        decals += [(GLOW, head, -2.6, -1.7, -4.25, 1.2, 1.0, 0.3), (GLOW, head, 1.4, -1.7, -4.25, 1.2, 1.0, 0.3),
                   (DARK, head, -0.5, -0.5, -5.8, 1, 0.8, 0.3)]
    if frost:
        # 氷の牙: 肩甲骨の上から前へ反って突き出す大きな牙 2 対(体を食い破って生えた冷気の結晶)、背骨に沿って小さな結晶の列、
        # 尾の先の氷柱、喉の下の霜の房と氷柱、鼻面の霜。結晶の芯は淡く光る
        def fang(parent, x, y, z, L, w, pitch, yaw, roll):
            f1 = m.part(parent, (x, y, z), (rad(pitch), rad(yaw), rad(roll)))
            m.box(f1, ICE_DK, -w / 2, -L * 0.55, -w / 2, w, L * 0.55, w)
            f2 = m.part(f1, (0, -L * 0.55, 0), (rad(-22), 0, 0))
            m.box(f2, ICE, -w * 0.36, -L * 0.3, -w * 0.36, w * 0.72, L * 0.3, w * 0.72)
            f3 = m.part(f2, (0, -L * 0.3, 0), (rad(-18), 0, 0))
            m.box(f3, ICE, -w * 0.2, -L * 0.18, -w * 0.2, w * 0.4, L * 0.18, w * 0.4)
            m.box(f1, GLOW, -w * 0.15, -L * 0.5, -w * 0.15, w * 0.3, L * 0.45, w * 0.3)
        for sx in (-1, 1):
            fang(chest, sx * 2.2, -2.6, -5.5, 7.5, 1.6, 38, 0, sx * 28)       # 肩の大きな牙(前へ反る)
            fang(chest, sx * 2.6, -1.8, -3.0, 5.0, 1.2, 20, 0, sx * 42)       # その後ろの小さな牙
            fang(loin, sx * 2.0, -2.0, 6.5, 3.5, 1.0, -10, 0, sx * 30)        # 腰の牙
        for i, (z, L) in enumerate(((-7.5, 3.0), (-5.8, 3.8), (-3.8, 3.2), (-1.8, 2.6))):
            fang(chest, 0, -3.0, z, L, 1.0, -8 + i * 6, 0, 0)                 # 背骨の結晶の列
        for z, L in ((2.5, 2.4), (4.5, 2.8), (6.8, 2.0)):
            fang(loin, 0, -2.4, z, L, 0.9, -14, 0, 0)
        fang(t3, 0, 0, 2.6, 4.0, 1.2, 85, 0, 0)                               # 尾の先の氷柱(後ろへ)
        m.box(neck, PALE, -2.0, 1.5, -4.5, 4, 2, 4)                           # 喉の下の霜の房
        for x in (-1.2, 0.0, 1.2):
            ic = m.part(neck, (x, 3.4, -3.0 + x * 0.5), (rad(4), 0, 0))
            m.box(ic, ICE, -0.35, 0, -0.35, 0.7, 1.8 - abs(x) * 0.4, 0.7)    # 喉の氷柱
        m.box(head, ICE, -1.6, -0.9, -7.2, 3.2, 0.6, 2.4)                     # 鼻面の霜
        decals += [(GLOW, head, -2.6, -1.7, -4.25, 1.2, 1.2, 0.3), (GLOW, head, 1.4, -1.7, -4.25, 1.2, 1.2, 0.3),
                   (ICE_DK, chest, -3.2, -1, -7, 0.4, 3, 4), (ICE_DK, chest, 2.8, -1, -7, 0.4, 3, 4)]
    return m, mats, 10.0, decals


def boar():
    """角猪。実物の猪の体つき: 前が重いくさび形(見た目の量の 7 割が前半分)・肩甲骨の後ろが盛り上がる・首は太く短くてほぼ動かない・
    頭は体の長さの 1/3・脚は短く細い・後ろ半身は小さい・背にたてがみ・尾はまっすぐ。蹄行(蹄で立つ)。絵はバニラと同じ質感。"""
    m = Model()
    HIDE, BRISTLE, SNOUT, EYE, TUSK, HOOF, BELLY = range(7)
    mats = {HIDE: ('hide', (112, 80, 60)), BRISTLE: ('fur', (60, 44, 36)), SNOUT: ('skin', (186, 128, 116)),
            EYE: ('eye', (255, 120, 60)), TUSK: ('bone', (232, 222, 196)), HOOF: ('flat', (46, 38, 34)), BELLY: ('hide', (92, 66, 50))}
    body = m.part(m.root, (0, 11.5, 0), name='body')
    chest = m.part(body, (0, 0, 0), name='chest')
    loin = m.part(body, (0, 0, 0), name='loin')
    m.box(chest, HIDE, -5, -4, -9.5, 10, 10, 10)
    m.box(chest, HIDE, -3, -6, -8.5, 6, 2, 6)                # 肩の盛り上がり
    crest = m.part(chest, (0, -5.2, -4.5), name='crest')    # たてがみ(怒ると立つ)
    m.box(crest, BRISTLE, -1, -1.8, -4.5, 2, 2, 6)
    m.box(crest, BRISTLE, -1, 0.2, 1.5, 2, 1, 4)
    m.box(loin, HIDE, -4, -3.2, 0.5, 8, 8, 5)
    m.box(loin, HIDE, -3.5, -2.6, 5.5, 7, 7, 4)
    m.box(loin, BRISTLE, -1, -4.2, 0.5, 2, 1, 6)
    for s, sx in (('l', 1), ('r', -1)):
        sc = m.part(chest, (sx * 4.2, -1.5, -5.5), (rad(-25), 0, 0), name='scapula_f' + s)
        m.box(sc, HIDE, -0.3 if sx > 0 else -0.7, -0.8, -2, 1, 6, 4)
        arm = m.part(sc, (-sx * 1.0, 4.5, 0), (rad(65), 0, 0), name='arm_f' + s)
        m.box(arm, HIDE, -1.5, -0.5, -1.5, 3, 5, 3)
        fa = m.part(arm, (0, 3.6, 0), (rad(-40), 0, 0), name='forearm_f' + s)
        m.box(fa, HIDE, -1, -0.2, -1, 2, 4, 2)
        pa = m.part(fa, (0, 3.9, 0), (rad(-6), 0, 0), name='pastern_f' + s)
        m.box(pa, BELLY, -1, -0.2, -1, 2, 2, 2)
        paw = m.part(pa, (0, 2.2, 0), (rad(6), 0, 0), name='paw_f' + s)
        m.box(paw, HOOF, -1, -0.93, -1.5, 2, 2, 2)
        th = m.part(loin, (sx * 3.0, 0.8, 6.5), (rad(-28), 0, 0), name='thigh_h' + s)
        m.box(th, HIDE, -1.5, -1.4, -2, 3, 7, 4)
        sh = m.part(th, (0, 4.4, 0), (rad(66), 0, 0), name='shin_h' + s)
        m.box(sh, HIDE, -1, -0.2, -1, 2, 5, 2)
        hk = m.part(sh, (0, 4.6, 0), (rad(-42), 0, 0), name='hock_h' + s)
        m.box(hk, BELLY, -1, -0.3, -1, 2, 3, 2)
        paw = m.part(hk, (0, 3.1, 0), (rad(4), 0, 0), name='paw_h' + s)
        m.box(paw, HOOF, -1, -0.9, -1.4, 2, 2, 2)
    neck = m.part(chest, (0, 0.0, -9.0), (rad(12), 0, 0), name='neck')
    m.box(neck, HIDE, -4, -4, -3, 8, 7, 4)
    head = m.part(neck, (0, 0.2, -2.8), (rad(14), 0, 0), name='head')
    m.box(head, HIDE, -3, -3, -4.5, 6, 6, 5)
    m.box(head, HIDE, -2, -1.5, -8, 4, 4, 4)
    m.box(head, SNOUT, -1.5, -1, -9, 3, 3, 1)                # 鼻の円盤
    for sx in (-1, 1):
        ear = m.part(head, (sx * 2.5, -3.0, -0.6), (rad(-10), 0, sx * 0.3), name='ear_' + ('l' if sx > 0 else 'r'))
        m.box(ear, HIDE, -1, -2, -0.5, 2, 2, 1)
    horn = m.part(head, (0, -3.0, -3.4), (0.35, 0, 0))       # 額の角(先が前へ)
    m.box(horn, TUSK, -1, -3, -1, 2, 3, 2)
    m.box(horn, TUSK, -0.5, -5, -0.5, 1, 2, 1)
    jaw = m.part(head, (0, 2.5, -4.0), name='jaw')
    m.box(jaw, BELLY, -2, 0, -3.8, 4, 1, 4)
    for sx in (-1, 1):
        m.box(jaw, TUSK, -0.5, -3, -0.5, 1, 3, 1, off=(sx * 2.3, 0.6, -2.9), rot=(0.5, 0, -sx * 0.3))  # 牙(下あごから上へ反る)
    t1 = m.part(loin, (0, -1.9, 9.2), (rad(-70), 0, 0), name='tail1')
    m.box(t1, HIDE, -0.5, -0.5, 0, 1, 1, 3)
    t2 = m.part(t1, (0, 0, 2.8), (rad(-8), 0, 0), name='tail2')
    m.box(t2, BRISTLE, -1, -1, 0, 2, 2, 2)
    # ファンタジーの姿(依頼者の決定 2026-11-14 案 A): 額の角と牙が石英の結晶に置き換わり(光る芯)、背には苔と小石が載る
    # (平原の土を背負ったまま眠り、歪んだ願いを吸った石が角から育った)。肩の盛り上がりからも結晶の群れが突き出る。
    # 借りた考え(形・名前は写さない): モンスターハンターの猪の大型(突進を繰り返す・牙を左右に振る・群れの長)→ 突進の前の前足の掻きと、
    # 遠目で分かる大きな頭の武器。牙と角を一番明るくして、正面から見て突進の向きが分かるようにする。
    QUARTZ, QUARTZ_C, MOSS_B, PEBBLE = 7, 8, 9, 10
    mats.update({QUARTZ: ('stone', (226, 220, 236)), QUARTZ_C: ('glow', (244, 214, 255)), MOSS_B: ('moss', (96, 132, 60)), PEBBLE: ('stone', (138, 134, 126))})
    horn.children = [c for c in horn.children if not c.name.startswith('p')]   # 元の骨の角の箱を外す
    m.box(horn, QUARTZ, -1.5, -3, -1.5, 3, 3, 3)
    m.box(horn, QUARTZ_C, -1, -6, -1, 2, 3, 2)
    m.box(horn, QUARTZ_C, -0.5, -8, -0.5, 1, 2, 1)
    m.box(horn, QUARTZ, -0.5, -4, -0.5, 1, 2, 1, off=(1.6, -1, 0.5), rot=(0, 0, rad(-30)))
    m.box(horn, QUARTZ, -0.5, -3, -0.5, 1, 2, 1, off=(-1.6, -1, 0.5), rot=(0, 0, rad(30)))
    for sx in (-1, 1):
        m.box(jaw, QUARTZ, -1, -4, -1, 2, 4, 2, off=(sx * 2.4, 0.6, -2.9), rot=(0.6, 0, -sx * 0.35))
        m.box(jaw, QUARTZ_C, -0.5, -7, -0.5, 1, 3, 1, off=(sx * 2.4, 0.6, -2.9), rot=(0.6, 0, -sx * 0.35))
    for (x, z, h, a) in ((-2.2, -6.5, 4, -0.4), (2.0, -7.5, 5, 0.35), (0.3, -5.0, 6, 0.05), (-1.0, -3.5, 3, -0.2)):
        m.box(chest, QUARTZ, -0.8, -h, -0.8, 2, h, 2, off=(x, -6.0, z), rot=(rad(-25), 0, a))
        m.box(chest, QUARTZ_C, -0.3, -h - 2, -0.3, 1, 2, 1, off=(x, -6.0, z), rot=(rad(-25), 0, a))
    m.box(chest, MOSS_B, -4, -5.2, -2.5, 8, 1, 3)
    m.box(loin, MOSS_B, -3.5, -4.0, 0.5, 7, 1, 7)
    for (bone, x, y, z) in ((chest, -3, -5.8, -1.5), (chest, 2, -5.6, -2.5), (loin, -2, -4.8, 2), (loin, 1.5, -4.8, 4.5), (loin, -0.5, -4.9, 6)):
        m.box(bone, PEBBLE, -0.8, -1, -0.8, 2, 1, 2, off=(x, y, z))
    decals = [
        (EYE, head, -3.2, -1.8, -3.5, 0.4, 1, 1), (EYE, head, 2.8, -1.8, -3.5, 0.4, 1, 1),
        (HOOF, head, -1.5, 0, -9.2, 1, 1, 0.4), (HOOF, head, 0.5, 0, -9.2, 1, 1, 0.4),   # 鼻の穴
        (BRISTLE, neck, -1, -4.2, -3, 2, 0.4, 4), (BRISTLE, head, -1, -3.2, -4.5, 2, 0.4, 2),
        (BELLY, chest, -5, 5.8, -9.5, 10, 0.4, 10), (BELLY, loin, -4, 4.6, 0.5, 8, 0.4, 5),
    ]
    return m, mats, 10.0, decals


def slime():
    """草原スライム。骨の無い軟体。下・中・上の 3 層を別の骨にして、動きの遅れ(揺れ)を出す。縁の前後左右は、這う時の波に使う。絵はバニラと同じ質感。"""
    m = Model()
    GEL, TOP, EYE, MOUTH = range(4)
    mats = {GEL: ('gel', (104, 190, 92)), TOP: ('gel', (136, 214, 116)), EYE: ('flat', (28, 48, 28)), MOUTH: ('flat', (40, 70, 36))}
    body = m.part(m.root, (0, 24, 0), name='body')
    m.box(body, GEL, -6, -5, -6, 12, 5, 12)
    mid = m.part(body, (0, -5, 0), name='mid')
    m.box(mid, GEL, -5.5, -4, -5.5, 11, 4, 11)
    top = m.part(mid, (0, -4, 0), name='top')
    m.box(top, GEL, -5, -2, -5, 10, 2, 10)
    m.box(top, TOP, -3, -3, -3, 6, 1, 6)
    for name, x, z, w, d in (('lobe_f', 0, -6, 9, 2), ('lobe_b', 0, 6, 9, 2), ('lobe_l', 6, 0, 2, 9), ('lobe_r', -6, 0, 2, 9)):
        lb = m.part(body, (x, 0, z), name=name)
        m.box(lb, GEL, -w / 2, -2, -d / 2, w, 2, d)
    decals = [
        (EYE, mid, -3.5, -3, -5.7, 2, 2, 0.4), (EYE, mid, 1.5, -3, -5.7, 2, 2, 0.4),
        (MOUTH, mid, -1, 0, -5.7, 2, 1, 0.4),
        (TOP, top, -5, -2.2, -5, 10, 0.4, 10),
    ]
    # ファンタジーの姿(依頼者の決定 2026-11-14 案 A): 体の中に陽の結晶の核が育ち(光る。体の横と上へ突き破って出る)、頭から花が咲く
    # (平原の草と陽だまりを溶かし込んだ粘体が、風穴の願いで核を持った)。借りた考え(形・名前は写さない): モンスターハンターの
    # 小さな相手は弱点が光って見える → 核の破片を遠目で分かる黄色に光らせ、潰しにかかる場所を体で示す。
    SUN, SUN2, STEM, PETAL, PISTIL = 4, 5, 6, 7, 8
    mats.update({SUN: ('glow', (255, 214, 92)), SUN2: ('glow', (255, 168, 60)), STEM: ('moss', (70, 130, 50)),
                 PETAL: ('cloth', (246, 240, 236)), PISTIL: ('glow', (255, 220, 70))})
    core = m.part(mid, (0, -1.5, 0.5), name='core')
    m.box(core, SUN, -2, -2, -2, 4, 4, 4)
    # 横と後ろへ体を突き破る結晶(回さずに、外へ向けて伸ばす)と、上へ突き出る結晶
    m.box(core, SUN, 2, -1.5, -1.5, 6, 3, 3)
    m.box(core, SUN2, 7, -1, -1, 2, 2, 2)
    m.box(core, SUN2, -7, -0.5, -1, 5, 3, 3)
    m.box(core, SUN, -8.5, 0, -0.5, 2, 2, 2)
    m.box(core, SUN, -1.5, -1, 2, 3, 3, 6)
    m.box(core, SUN2, -1, -0.5, 7, 2, 2, 2)
    m.box(core, SUN2, 1, -6, 1, 2, 4, 2)
    m.box(core, SUN, -2.5, -5, -1.5, 2, 3, 2)
    stem = m.part(top, (0.5, -2.8, 0.5), (rad(-8), 0, rad(6)), name='flower')
    m.box(stem, STEM, -0.5, -4, -0.5, 1, 4, 1)
    m.box(stem, STEM, 0, -2, -0.5, 2, 1, 1, rot=(0, 0, rad(-30)))
    for k in range(5):
        a = k * 2 * math.pi / 5
        m.box(stem, PETAL, -1, -0.5, -0.5, 2, 1, 3, off=(1.6 * math.cos(a), -4.4, 1.6 * math.sin(a)), rot=(0, -a + math.pi / 2, rad(-20)))
    m.box(stem, PISTIL, -1, -5.2, -1, 2, 1, 2)
    return m, mats, 6.0, decals


UPRIGHT_THIGH, UPRIGHT_SHIN, UPRIGHT_TORSO = -4.0, 8.0, 3.0


def upright(m, thigh=UPRIGHT_THIGH, shin=UPRIGHT_SHIN, torso=UPRIGHT_TORSO):
    """人型の二足を、ほぼ真っ直ぐに立たせる(依頼者の指示 2026-11-19: 膝が折れて前傾した姿勢が多い → 人型の二足だけ直す。
    ゴブリンとその骨を使う物・虚ろ人・傀儡・猿・鳥・四つ足は今のまま)。
    休めの形の大腿(thigh_l/r)・下腿(shin_l/r)の曲げと、上体(torso)の前傾を小さくする。足(foot_l/r)は世界の向きを保つ(平らなまま)。
    脚が伸びて長くなった分だけ骨盤(body)を上げ、足の裏を地面に残す。上体の子の頭と腕は世界の向きを保つ(前傾を減らした分を足す)。
    もう真っ直ぐな物(曲げが小さい物)はそのまま。"""
    def find(p, n):
        if p.name == n: return p
        for c in p.children:
            r = find(c, n)
            if r is not None: return r
        return None
    body = find(m.root, 'body')
    th, sh, ft = find(m.root, 'thigh_l'), find(m.root, 'shin_l'), find(m.root, 'foot_l')
    if th is None or sh is None or ft is None or body is None: return m
    a1, a2 = th.rot[0], sh.rot[0]
    n1, n2 = rad(thigh), rad(shin)
    if a1 > n1:
        return m
    l1, l2 = sh.off[1], ft.off[1]
    grow = (l1 * math.cos(n1) + l2 * math.cos(n1 + n2)) - (l1 * math.cos(a1) + l2 * math.cos(a1 + a2))
    for s in ('l', 'r'):
        t_, s_, f_ = find(m.root, 'thigh_' + s), find(m.root, 'shin_' + s), find(m.root, 'foot_' + s)
        fw = t_.rot[0] + s_.rot[0] + f_.rot[0]
        t_.rot = (n1,) + tuple(t_.rot[1:])
        s_.rot = (n2,) + tuple(s_.rot[1:])
        f_.rot = (fw - n1 - n2,) + tuple(f_.rot[1:])
    body.off = (body.off[0], body.off[1] - grow, body.off[2])
    tor = find(m.root, 'torso')
    if tor is not None and tor.rot[0] > rad(torso):
        d = tor.rot[0] - rad(torso)
        tor.rot = (rad(torso),) + tuple(tor.rot[1:])
        for c in tor.children:
            if c.name in ('head', 'arm_l', 'arm_r'):
                c.rot = (c.rot[0] + d,) + tuple(c.rot[1:])
    return m


def goblin():
    """ゴブリン。小さな人型を、腰と膝を曲げたまま歩く類人猿(チンパンジーの二足歩行)の体つきで作る:
    頭が大きい・背は丸く前かがみ・腕は長く手が膝に届く・脚は短く曲がったまま・足は大きく平たい。耳は長く尖る。絵はバニラと同じ質感。"""
    m = Model()
    SKIN, CLOTH, BLADE, WOOD, EYE, IRON, DARK, TOOTH = range(8)
    mats = {SKIN: ('skin', (108, 146, 70)), CLOTH: ('leather', (106, 78, 54)), BLADE: ('metal', (196, 202, 210)),
            WOOD: ('wood', (128, 94, 58)), EYE: ('eye', (255, 70, 50)), IRON: ('metal', (118, 118, 124)),
            DARK: ('skin', (76, 106, 52)), TOOTH: ('bone', (232, 226, 204))}
    body = m.part(m.root, (0, 15.86, 0), name='body')          # 骨盤
    m.box(body, CLOTH, -2.5, -1.6, -1.5, 5, 3, 3)
    cf = m.part(body, (0, 0.6, -1.5), name='cloth_f')          # 腰布(前と後ろ。歩くと揺れる)
    m.box(cf, CLOTH, -1.5, 0, -1, 3, 3, 1)
    cb = m.part(body, (0, 0.6, 1.5), name='cloth_b')
    m.box(cb, CLOTH, -2, 0, 0, 4, 3, 1)
    for s, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 1.5, 0, 0), (rad(-32), 0, 0), name='thigh_' + s)
        m.box(th, SKIN, -1, -0.4, -1, 2, 5, 2)
        sh = m.part(th, (0, 4.3, 0), (rad(64), 0, 0), name='shin_' + s)
        m.box(sh, SKIN, -1, -0.2, -1, 2, 5, 2)
        ft = m.part(sh, (0, 4.2, 0), (rad(-32), 0, 0), name='foot_' + s)
        m.box(ft, DARK, -1, -0.07, -3, 2, 1, 4)
    torso = m.part(body, (0, -1.2, 0), (rad(16), 0, 0), name='torso')
    m.box(torso, SKIN, -2.5, -3.2, -1.5, 5, 4, 3)               # 腹
    m.box(torso, CLOTH, -3, -6.4, -2, 6, 4, 4)                  # 胸(革の胴着)
    m.box(torso, SKIN, -2, -7, 1.5, 4, 3, 1)                    # 丸い背
    head = m.part(torso, (0, -6.4, -0.6), (rad(-12), 0, 0), name='head')
    m.box(head, SKIN, -3, -6, -3.5, 6, 6, 6)
    m.box(head, SKIN, -0.5, -3, -5.5, 1, 2, 2)                  # 長い鼻
    ears = {}
    for sx in (-1, 1):
        ear = m.part(head, (sx * 3.0, -3.3, 0.2), (0, sx * 0.35, -sx * 0.3), name='ear_' + ('l' if sx > 0 else 'r'))
        m.box(ear, SKIN, 0 if sx > 0 else -4, -0.5, -0.5, 4, 1, 1)
        ears[sx] = ear
    jaw = m.part(head, (0, -1.0, -1.0), name='jaw')
    m.box(jaw, SKIN, -2.5, 0, -3, 5, 1, 3)
    arms = {}
    for s, sx in (('l', 1), ('r', -1)):
        a = m.part(torso, (sx * 3.6, -5.6, 0), (rad(-26), 0, 0), name='arm_' + s)
        m.box(a, SKIN, -1, -0.6, -1, 2, 5, 2)
        m.box(a, CLOTH, -1.5, -1.1, -1.5, 3, 2, 3)              # 肩当て
        fa = m.part(a, (0, 4.4, 0), (rad(-20), 0, 0), name='forearm_' + s)
        m.box(fa, SKIN, -1, -0.2, -1, 2, 5, 2)
        arms[s] = fa
    # ファンタジーの姿(依頼者の決定 2026-11-14 案 A): 左腕(盾の腕)が、錆びた鉄くずの束に置き換わる(拾った釘・鎖・刃こぼれの板を
    # 歪んだ願いで腕の形に縛った)。肘から先は太く重い塊、肩は釘の刺さった板。盾も錆びた鉄板にする。
    # 借りた考え(形・名前は写さない): モンスターハンターの小さな獣人の群れは、拾った道具で武装して見た目で役目が分かる →
    # 重い腕で受ける(ガード)役が遠目で分かる大きさにする。
    RUST, RUST2, NAIL, CHAIN_C = 8, 9, 10, 11
    mats.update({RUST: ('metal', (138, 82, 52)), RUST2: ('metal', (104, 70, 54)), NAIL: ('metal', (150, 150, 156)), CHAIN_C: ('metal', (84, 82, 86))})
    a_l = arms['l']
    a_l.children = [c for c in a_l.children if not c.name.startswith('p')]     # 元の肌の前腕の箱を外す
    m.box(a_l, RUST, -1.5, -0.4, -1.5, 3, 6, 3)
    m.box(a_l, RUST2, -2, 2, -2, 4, 3, 4)
    m.box(a_l, RUST, -1.2, 4.6, -1.2, 3, 2, 3, rot=(0, rad(20), 0))
    for (x, y, z, h, a) in ((1.6, 1, -0.5, 3, -0.6), (-1.8, 3, 0.4, 2, 0.7), (0.3, 2.5, -2.2, 3, 0.2), (0.9, 5.2, 1.6, 2, -0.3)):
        m.box(a_l, NAIL, -0.3, -h, -0.3, 1, h, 1, off=(x, y, z), rot=(rad(30), 0, a))
    m.box(a_l, CHAIN_C, -2.2, 0, -0.5, 1, 5, 1, rot=(0, 0, rad(-12)))
    dagger = m.part(arms['r'], (0, 4.8, 0), name='dagger')
    m.box(dagger, WOOD, -0.5, -0.5, -1, 1, 1, 2)
    m.box(dagger, BLADE, -0.5, -0.5, -6, 1, 1, 5)
    shield = m.part(arms['l'], (1.6, 2.4, 0), name='shield')
    m.box(shield, RUST2, 0, -3.5, -3.5, 1, 7, 7)
    m.box(shield, RUST, 0.6, -2.5, -2.5, 1, 5, 5)
    for (y, z) in ((-3, -3), (-3, 2.6), (2.6, -3), (2.6, 2.6)):
        m.box(shield, NAIL, 1.0, y, z, 1, 1, 1)
    decals = [
        (EYE, head, -2, -4, -3.7, 1, 1, 0.4), (EYE, head, 1, -4, -3.7, 1, 1, 0.4),
        (DARK, head, -3, -5, -3.7, 2, 1, 0.4), (DARK, head, 1, -5, -3.7, 2, 1, 0.4),   # 眉
        (TOOTH, jaw, -2.5, -0.2, -3.2, 1, 1, 0.4), (TOOTH, jaw, 1.5, -0.2, -3.2, 1, 1, 0.4),   # 下の牙
        (DARK, ears[-1], -4.2, -0.5, -0.5, 1.2, 1, 1), (DARK, ears[1], 3, -0.5, -0.5, 1.2, 1, 1),
        (DARK, arms['l'], -1.2, 3.8, -1.2, 2.4, 1.2, 2.4), (DARK, arms['r'], -1.2, 3.8, -1.2, 2.4, 1.2, 2.4),   # 手
        (IRON, torso, -1, -0.8, -1.7, 2, 1, 0.4),                         # 帯の金具
        (IRON, shield, 0.8, -1, -1, 0.4, 2, 2),
    ]
    return m, mats, 9.0, decals


# ================================================================== 動き
def slime_anims():
    """草原スライムの動き。脚が無いので、ナメクジ・カタツムリの這い方(足の裏を後ろから前へ波が走り、体は一定の速さで滑る)にする:
    1 周期ごとに体が前後に伸び縮みし、前の縁が伸びてから後ろの縁が追い付く。上の層と核は遅れて付いてくる。体積は保つ(伸びたら細く低く)。"""
    mob = 'meadow_slime'

    def blob(pose, sq=0.0, lag=0.0, side=0.0):
        """sq: つぶれ(正 = 低く広く、負 = 高く細く)。体積を保つ。lag: 上の層と核の遅れ(px。正 = 後ろへ残る)。"""
        w = 1 / math.sqrt(max(0.3, 1 - sq))
        pose.s('body', (w, 1 - sq, w))
        pose.p('mid', z=lag * 0.5, x=side * 0.5).p('top', z=lag * 0.6, x=side * 0.6)
        return pose

    def idle(t):
        w = S(t, 2.4)
        pose = blob(Pose(), sq=0.05 * w, lag=0.25 * S(t, 2.4, ph=0.2), side=0.3 * S(t, 4.8))
        for lb, ph_ in (('lobe_f', 0.0), ('lobe_l', 0.25), ('lobe_b', 0.5), ('lobe_r', 0.75)):
            pose.s(lb, (1 + 0.08 * S(t, 2.4, ph=ph_), 1, 1 + 0.08 * S(t, 2.4, ph=ph_)))
        return pose

    # 這う: 2.0 ブロック/秒。周期 0.7 秒・1 周期で 22.4px(波が 1 つ通る)。足は無いので滑りの検査は無い
    CL, CS = 0.7, 22.4
    def crawl(t):
        p = (t / CL) % 1.0
        st = math.sin(2 * math.pi * p)             # 伸び(正)・縮み(負)
        pose = Pose().s('body', (1 - 0.07 * st, 1 - 0.10 * st, 1 + 0.20 * st))
        pose.p('mid', z=0.9 * math.cos(2 * math.pi * p)).p('top', z=1.3 * math.cos(2 * math.pi * (p - 0.08)))
        pose.s('mid', (1, 1 + 0.06 * st, 1)).r('mid', x=4 * st).r('top', x=5 * math.sin(2 * math.pi * (p - 0.1)))
        # 前の縁が先に伸び(p=0.15)、後ろの縁は遅れて引き寄せられる(p=0.65)
        pose.p('lobe_f', z=-1.4 * max(0.0, math.sin(2 * math.pi * (p + 0.1)))).s('lobe_f', (1, 1 - 0.25 * max(0.0, st), 1 + 0.5 * max(0.0, st)))
        pose.p('lobe_b', z=-1.2 * max(0.0, math.sin(2 * math.pi * (p - 0.4)))).s('lobe_b', (1, 1 + 0.3 * max(0.0, -st), 1))
        pose.s('lobe_l', (1 - 0.15 * st, 1, 1)).s('lobe_r', (1 - 0.15 * st, 1, 1))
        return pose

    def tackle(t):  # 後ろへ縮んで溜め、前へ伸びて跳ぶ(体は Java が飛ばす)。着地でつぶれる
        ph, k = phase(t, mob, 'tackle')
        if ph == 'wind':
            c = sm(k)
            return blob(Pose(), sq=0.22 * c, lag=2.2 * c).r('body', x=-12 * c).s('lobe_b', (1, 1, 1 + 0.4 * c))
        if ph == 'act':
            return blob(Pose(), sq=-0.22, lag=-1.6 + 3.0 * k).r('body', x=16).s('lobe_f', (1, 1, 1.5))
        sq = kp(k, [(0, 0.30), (0.25, -0.08), (0.5, 0.06), (1, 0.0)])
        return blob(Pose(), sq=sq, lag=-1.5 * (1 - sm(k)) * math.cos(6 * k)).r('body', x=16 * (1 - sm(min(1, k * 3))))

    def slam(t):  # 震えながら深く縮み、高く跳ぶ(体は Java が飛ばす)。発動の終わりに地面を叩く
        ph, k = phase(t, mob, 'slam')
        if ph == 'wind':
            c = sm(k)
            qv = 0.03 * S(t, 0.12) * c
            return blob(Pose(), sq=0.42 * c + qv, lag=0.4 * S(t, 0.12) * c)
        if ph == 'act':
            st = kp(k, [(0, -0.30), (0.6, -0.20), (0.85, 0.0), (1, 0.45)])
            return blob(Pose(), sq=st, lag=1.2 * (1 - k))
        sq = kp(k, [(0, 0.48), (0.15, 0.30), (0.4, -0.06), (0.6, 0.05), (1, 0.0)])
        return blob(Pose(), sq=sq, side=0.6 * math.sin(10 * k) * (1 - k))

    a = {'idle': sample(4.8, idle), 'walk': sample(CL, crawl, step=CL / 20), 'tackle': sample(length(mob, 'tackle'), tackle, step=0.025, loop=False),
         'slam': sample(length(mob, 'slam'), slam, step=0.025, loop=False)}
    def collapse(pose, k, dead):
        # 平たく潰れて広がる(体積は保つ)。上の層ほど遅れて沈み、縁は外へ流れる
        c = sm(k)
        blob(pose, sq=0.62 * c + 0.1 * dead)
        pose.s('top', (1 + 0.15 * c, 1 - 0.35 * c, 1 + 0.15 * c))
        for lb in ('lobe_f', 'lobe_b'): pose.s(lb, (1, 1, 1 + 0.5 * c))
        for lb in ('lobe_l', 'lobe_r'): pose.s(lb, (1 + 0.5 * c, 1, 1))
        return pose

    a.update(reactions(hold=lambda pose, k: blob(pose, sq=0.12 * k), collapse=collapse))
    return a, [gait_entry('walk', CL, CS, 0.0)], {}, {}


def gait_entry(anim, L, stride_px, lo):
    """歩容の表の 1 行。stride_px: 1 周期に進む距離(px)。lo: この歩容を使い始める速さ(ブロック/秒)。設計の速さ = 歩幅 ÷ 周期。"""
    return {'anim': anim, 'length': round(L, 4), 'stride': round(stride_px / 16.0, 4), 'min_speed': lo}


def quad_reactions(q, relax=None, drop=(7.0, 7.0), slide=(5.0, 3.0, 3.5, 2.0), limp=None):
    """四つ足の反応。脚の骨を全部書いて、下で流れている歩きを止める(怯みの間に脚だけ歩かない)。
    崩れ: 前脚から折れて胸が落ち、続いて腰が落ちて伏せる。前足は前へ投げ出し、後ろ足は腹の下へ畳む。足は地面に置いたまま。
    drop: 胸と腰が落ちる量(px。腹が地面に着く量)。slide: 足が前へ滑る量(左前・右前・左後・右後、px)。limp(pose, k, dead): 頭・尾など。"""
    def hold(pose, k):
        q.trunk(pose, dy_f=-0.8 * k, dy_h=-0.5 * k)
        q.place(pose)
        if relax: relax(pose, k)

    def collapse(pose, k, dead):
        f = sm(min(1.0, k * 1.35))                  # 前が先に折れる
        h = sm(max(0.0, (k - 0.2) / 0.8))
        q.trunk(pose, dy_f=-drop[0] * f, dy_h=-drop[1] * h, flex=6 * k)
        c = q.contact0
        # 後ろ脚は、かかとから先(中足)を地面に寝かせ、膝を前へ出して腹の横に畳む
        lay = {k_: (q.A0['hock_' + k_] + (-86 - q.A0['hock_' + k_]) * h, 0.0) for k_ in ('hl', 'hr')}
        q.place(pose, {'fl': (c['fl'][0] + slide[0] * f, c['fl'][1]), 'fr': (c['fr'][0] + slide[1] * f, c['fr'][1]),
                       'hl': (c['hl'][0] + slide[2] * h, c['hl'][1]), 'hr': (c['hr'][0] + slide[3] * h, c['hr'][1])}, distal=lay)
        if limp: limp(pose, k, dead)
        return pose
    return reactions(hold=hold, collapse=collapse)


def wolf_anims(mob='plains_wolf', build=wolf):
    """平原狼の動き。歩容は実物の犬(肩の高さ 0.61m のマリノア)の計測を、肩の高さ 0.875 ブロックへ力学的な相似(フルード数)で直した値:
      周期 = √k ×(0.383 + 1.168·e^(−u))、接地率 = 0.652 − 0.21·ln u(u = 速さ ÷ √k、k = 0.875 ÷ 0.61)。
      常歩 = 4 拍(左後 → 左前 → 右後 → 右前。同じ側の前は後ろの 0.22 周期あと)、体は支える脚の真上で一番高い(倒立振り子)。
      速歩 = 対角の 2 本が同時、体は接地の真ん中で一番低い(ばね)。襲歩 = 回転襲歩(前・前・後ろ・後ろ)、前足の着地で頭が下がり、
      前足が離れた後の宙で背を丸めて後ろ脚を前へ引き込む。接地の間の足の振れ幅は、どの歩容でも脚の長さで決まるほぼ同じ値(±25 度)。"""
    q = Quad(Skel(build()[0]))

    def head(pose, neck=0.0, nod=0.0, jaw=0.0, ears=0.0, level=0.85):
        """頭を水平に保つ(体が傾いても、首が打ち消す)。neck: 首を下げる(度)。"""
        tilt = pose.get('body', {}).get('rotation', (0, 0, 0))[0] + pose.get('chest', {}).get('rotation', (0, 0, 0))[0]
        pose.r('neck', x=neck - level * tilt + nod).r('head', x=-neck * 0.7 - nod * 0.5).r('jaw', x=jaw)
        pose.r('ear_l', x=ears).r('ear_r', x=ears)
        return pose

    def tail(pose, lift=0.0, sway=0.0, wave=0.0):
        pose.r('tail1', x=lift, y=sway).r('tail2', x=lift * 0.25 + wave, y=sway * 0.8).r('tail3', x=wave * 1.5, y=sway * 0.6)
        return pose

    def idle(t):
        br = S(t, 3.0)
        pose = q.trunk(Pose(), dy_f=0.12 * br, dy_h=0.05 * br)
        q.place(pose)
        look = kp(t % 6.0, [(0, 0.0), (1.0, 0.0), (1.4, 18.0), (2.6, 18.0), (3.0, 0.0), (4.0, -14.0), (4.8, -14.0), (5.2, 0.0), (6.0, 0.0)])
        head(pose, neck=6 + 1.5 * br).r('head', y=look).r('neck', y=look * 0.5)
        flick = kp(t % 3.0, [(0, 0.0), (2.2, 0.0), (2.3, 14.0), (2.45, 0.0), (3.0, 0.0)])
        pose.r('ear_l', z=-flick)
        return tail(pose, sway=5 * S(t, 6.0))

    # 常歩: 1.39 ブロック/秒。周期 0.80 秒・歩幅 17.8px・接地率 0.62
    def walk_extra(pose, p):
        head(pose, neck=20, nod=2.5 * math.cos(4 * math.pi * (p - 0.53)))
        pose.r('chest', y=1.6 * math.sin(2 * math.pi * (p - 0.1))).r('loin', y=-1.8 * math.sin(2 * math.pi * (p - 0.1)))
        tail(pose, sway=7 * math.sin(2 * math.pi * (p - 0.2)))
    WL, WS, WD = 0.80, 17.8, 0.62
    walk = q.gait(WL, WS, WD, {'hl': 0.0, 'fl': 0.22, 'hr': 0.5, 'fr': 0.72},
                  lambda p: dict(dy_h=0.35 * math.cos(4 * math.pi * (p - WD / 2)), dy_f=0.35 * math.cos(4 * math.pi * (p - 0.22 - WD / 2))),
                  lift=(1.9, 1.6), extra=walk_extra, flexf=50, flexh=38)

    # 速歩: 3.0 ブロック/秒(ふだんの移動)。周期 0.575 秒・歩幅 27.6px・接地率 0.42。対角の脚が同時
    def trot_extra(pose, p):
        head(pose, neck=12)
        tail(pose, lift=26, sway=5 * math.sin(2 * math.pi * p), wave=3 * math.sin(4 * math.pi * p))
    TL, TS, TD = 0.575, 27.6, 0.42
    trot = q.gait(TL, TS, TD, {'hl': 0.0, 'fr': 0.0, 'hr': 0.5, 'fl': 0.5},
                  lambda p: dict(dy_f=-0.55 * math.cos(4 * math.pi * (p - TD / 2)), dy_h=-0.55 * math.cos(4 * math.pi * (p - TD / 2)), dy=-0.7),
                  lift=(2.4, 2.0), extra=trot_extra, flexf=62, flexh=45)

    # 襲歩(回転襲歩): 4.7 ブロック/秒(追う時)。周期 0.487 秒・歩幅 36.6px・接地率 0.30。左前 → 右前 →(宙)→ 右後 → 左後
    def gallop_extra(pose, p):
        head(pose, neck=8, ears=-28, level=0.9)
        tail(pose, lift=48, wave=8 * math.sin(2 * math.pi * (p - 0.3)))
    GL, GS, GD = 0.487, 36.6, 0.30
    gallop = q.gait(GL, GS, GD, {'fl': 0.0, 'fr': 0.20, 'hr': 0.58, 'hl': 0.76},
                    lambda p: dict(dy_f=-1.0 * math.cos(2 * math.pi * (p - 0.10 - GD / 2)), dy_h=-1.0 * math.cos(2 * math.pi * (p - 0.67 - GD / 2)),
                                   flex=11 * math.cos(2 * math.pi * (p - 0.52)), dy=-1.3),
                    lift=(3.2, 3.0), shift=(0.5, 2.0), extra=gallop_extra, flexf=78, flexh=60)

    # 全力の襲歩: 9.2 ブロック/秒(遠吠えで速くなった時)。周期 0.46 秒・歩幅 67.7px・接地率 0.17。宙に浮く間が 2 回(丸めた時と伸び切った時)
    def sprint_extra(pose, p):
        head(pose, neck=4, ears=-40, level=0.95)
        tail(pose, lift=56, wave=10 * math.sin(2 * math.pi * (p - 0.3)))
    SL, SS, SD = 0.46, 67.7, 0.17
    sprint = q.gait(SL, SS, SD, {'fl': 0.0, 'fr': 0.18, 'hr': 0.53, 'hl': 0.68},
                    lambda p: dict(dy_f=-1.3 * math.cos(2 * math.pi * (p - 0.09 - SD / 2)), dy_h=-1.3 * math.cos(2 * math.pi * (p - 0.605 - SD / 2)),
                                   flex=17 * math.cos(2 * math.pi * (p - 0.42)), dy=-1.6),
                    lift=(3.6, 3.4), shift=(0.8, 3.0), extra=sprint_extra, flexf=88, flexh=70)

    def bite(t):  # 身を引いて口を開け、首を突き出して噛む
        ph, k = phase(t, mob, 'bite')
        if ph == 'wind': back, snap, open_ = sm(k), 0.0, sm(k)
        elif ph == 'act': back, snap, open_ = 1 - sm(min(1, k * 3)), sm(min(1, k * 3)), 1 - sm(min(1, k * 2.5))
        else: back, snap, open_ = 0.0, 1 - sm(k), 0.0
        pose = q.trunk(Pose(), dy_f=-1.2 * back - 0.6 * snap, dy_h=-0.4 * back + 0.5 * snap, df=-1.6 * back + 3.2 * snap)
        q.place(pose)
        head(pose, neck=-14 * back + 22 * snap, jaw=42 * open_, ears=-25 * (back + snap))
        pose.r('head', x=-10 * back + 6 * snap)
        return tail(pose, lift=14 * back + 20 * snap)

    def lunge(t):  # 後ろ脚を畳んで沈み、跳びかかる。着地は前のめりで止まる(隙)
        ph, k = phase(t, mob, 'lunge')
        if ph == 'wind':
            c = sm(k)
            pose = q.trunk(Pose(), dy_f=-1.8 * c, dy_h=-3.6 * c, df=-2.2 * c, flex=10 * c)
            q.place(pose)
            head(pose, neck=6 * c, ears=-35 * c, jaw=14 * c)
            return tail(pose, lift=-10 * c, wave=4 * S(t, 0.15) * c)
        if ph == 'act':
            up = math.sin(math.pi * k)
            pose = q.trunk(Pose(), dy_f=2.0 + 1.0 * up, dy_h=2.0 - 0.5 * up, flex=-10 + 6 * k)
            c0 = q.contact0
            reach, tuck = 6.0 - 3.0 * k, 5.5
            q.place(pose, {'fl': (c0['fl'][0] + reach, 3.2), 'fr': (c0['fr'][0] + reach - 1.2, 3.6), 'hl': (c0['hl'][0] - tuck, 3.4), 'hr': (c0['hr'][0] - tuck + 1.0, 3.8)},
                    {'fl': 0.85, 'fr': 0.8, 'hl': 0.2, 'hr': 0.25})
            head(pose, neck=-6, jaw=40, ears=-40, level=1.0)
            return tail(pose, lift=55)
        r = 1 - sm(k)
        land = kp(k, [(0, 1.0), (0.25, 1.0), (1, 0.0)])
        pose = q.trunk(Pose(), dy_f=-2.4 * land, dy_h=-0.6 * land, df=1.5 * land)
        q.place(pose)
        head(pose, neck=16 * land, jaw=10 * r, ears=-20 * r)
        return tail(pose, lift=20 * r)

    def howl(t):  # 前足を踏ん張り、鼻先を空へ向けて吠える
        ph, k = phase(t, mob, 'howl')
        up = 1.0 if ph == 'act' else (sm(k) if ph == 'wind' else 1 - sm(k))
        pose = q.trunk(Pose(), dy_f=1.0 * up, dy_h=-1.6 * up, df=-0.8 * up)
        q.place(pose)
        head(pose, neck=-34 * up, jaw=24 * up * (0.75 + 0.25 * S(t, 0.35)), ears=-30 * up, level=1.0)
        pose.r('head', x=-30 * up)
        return tail(pose, lift=-8 * up)

    def relax(pose, k):
        head(pose, neck=10 * k, ears=-30 * k, jaw=12 * k)

    a = {'idle': sample(6.0, idle), 'walk': sample(WL, walk, step=WL / 24), 'trot': sample(TL, trot, step=TL / 24),
         'gallop': sample(GL, gallop, step=GL / 24), 'sprint': sample(SL, sprint, step=SL / 24),
         'bite': sample(length(mob, 'bite'), bite, loop=False), 'lunge': sample(length(mob, 'lunge'), lunge, loop=False)}
    if 'howl' in MOVES[mob]: a['howl'] = sample(length(mob, 'howl'), howl, loop=False)

    def tail_lash(t):  # 雪豹: 体を半分ひねり、尾(氷の鞭)を横から後ろへ大きく薙ぐ。頭は相手を見たまま
        ph, k = phase(t, mob, 'tail_lash')
        if ph == 'wind': c, turn, sweep = sm(k), 28 * sm(k), -60 * sm(k)
        elif ph == 'act': c, turn, sweep = 1.0, 28 - 70 * k, -60 + 150 * k
        else: c, turn, sweep = 1 - sm(k), -42 * (1 - sm(k)), 90 * (1 - sm(k))
        pose = q.trunk(Pose(), dy_f=0.4 * c, dy_h=0.6 * c)
        q.place(pose)
        pose.r('loin', y=turn).r('chest', y=-turn * 0.3)
        head(pose, neck=4 * c).r('head', y=-turn * 0.5)
        return tail(pose, lift=-24 * c, sway=sweep, wave=12 * c)
    if 'tail_lash' in MOVES[mob]: a['tail_lash'] = sample(length(mob, 'tail_lash'), tail_lash, loop=False)
    def limp(pose, k, dead):
        # 首が落ちてあごが地面に着く。耳は寝て、尾は力なく垂れる。息絶えると頭が横へ転がる
        head(pose, neck=34 * k, ears=-35 * k, jaw=14 * k + 10 * dead, level=0.3)
        pose.r('head', z=22 * dead, x=-34 * k * 0.7 + 8 * k)
        tail(pose, lift=32 * k)                    # 尾は地面に沿って伸びる

    a.update(quad_reactions(q, relax, drop=(7.2, 7.3), slide=(5.0, 3.0, 3.6, 3.1), limp=limp))
    gaits = [gait_entry('walk', WL, WS, 0.0), gait_entry('trot', TL, TS, 2.2), gait_entry('gallop', GL, GS, 3.9), gait_entry('sprint', SL, SS, 7.0)]
    checks = {'walk': (walk, WL, WS), 'trot': (trot, TL, TS), 'gallop': (gallop, GL, GS), 'sprint': (sprint, SL, SS)}
    return a, gaits, checks, {k: ('paw_' + k, (0, 0, 0)) for k in Quad.LEGS}


def boar_anims(mob='horned_boar', build=None, stride=1.0):
    """角猪の動き。脚が短く体が重いので、歩幅は短く回転は速い。背は硬い(草食の体は胴を曲げず、脚で走る)。
    常歩 = 対角に近い 4 拍(豚は対角の 2 本で支える間が長い)、速歩 = 対角の 2 拍、突進 = 交叉襲歩(左前 → 右前 → 左後 → 右後)。"""
    build = build or boar
    q = Quad(Skel(build()[0]), scap_follow=0.3, fore_follow=0.35, hind_follow=0.5)

    def head(pose, low=0.0, jaw=0.0, ears=0.0):
        tilt = pose.get('body', {}).get('rotation', (0, 0, 0))[0]
        pose.r('neck', x=low * 0.4 - 0.5 * tilt).r('head', x=low * 0.6).r('jaw', x=jaw).r('ear_l', x=ears).r('ear_r', x=ears)
        return pose

    def tail(pose, lift=0.0, sway=0.0):
        pose.r('tail1', x=lift, y=sway).r('tail2', x=lift * 0.3, y=sway * 1.5)
        return pose

    def idle(t):
        br = S(t, 2.6)
        pose = q.trunk(Pose(), dy_f=0.15 * br, dy_h=0.05 * br)
        q.place(pose)
        root_ = kp(t % 5.2, [(0, 0.0), (2.6, 0.0), (3.0, 1.0), (3.3, 0.6), (3.6, 1.0), (4.2, 0.0), (5.2, 0.0)])  # 時々、鼻で地面を探る
        head(pose, low=4 * br + 16 * root_, jaw=6 * root_)
        twitch = kp(t % 2.6, [(0, 0.0), (1.8, 0.0), (1.9, 16.0), (2.05, 0.0), (2.6, 0.0)])
        pose.r('ear_r', z=twitch)
        return tail(pose, sway=14 * S(t, 0.65))

    # 常歩: 1.2 ブロック/秒。周期 0.80 秒・歩幅 15.4px・接地率 0.64
    WL, WS, WD = 0.80, 15.4 * stride, 0.64
    walk = q.gait(WL, WS, WD, {'hl': 0.0, 'fl': 0.35, 'hr': 0.5, 'fr': 0.85},
                  lambda p: dict(dy_h=0.3 * math.cos(4 * math.pi * (p - WD / 2)), dy_f=0.3 * math.cos(4 * math.pi * (p - 0.35 - WD / 2)), dy=-0.2),
                  lift=(1.6, 1.4), flexf=45, flexh=35, curl=30,
                  extra=lambda pose, p: tail(head(pose, low=6 + 2 * math.cos(4 * math.pi * (p - 0.2))), sway=12 * math.sin(4 * math.pi * p)))
    # 速歩: 2.6 ブロック/秒(ふだんの移動と追う時)。周期 0.58 秒・歩幅 24.1px・接地率 0.42
    TL, TS, TD = 0.58, 24.1 * stride, 0.42
    trot = q.gait(TL, TS, TD, {'hl': 0.0, 'fr': 0.0, 'hr': 0.5, 'fl': 0.5},
                  lambda p: dict(dy_f=-0.5 * math.cos(4 * math.pi * (p - TD / 2)), dy_h=-0.5 * math.cos(4 * math.pi * (p - TD / 2)), dy=-0.7),
                  lift=(2.0, 1.8), flexf=58, flexh=42, curl=35,
                  extra=lambda pose, p: tail(head(pose, low=8, ears=-10), lift=30, sway=8 * math.sin(4 * math.pi * p)))
    # 襲歩: 11 ブロック/秒(突進)。周期 0.34 秒・歩幅 59.8px・接地率 0.17
    GL, GS, GD = 0.34, 59.8 * stride, 0.17
    def gallop_extra(pose, p):
        tail(head(pose, low=22, ears=-25), lift=60)
        pose.s('crest', (1.0, 1.5, 1.0))
    gallop = q.gait(GL, GS, GD, {'fl': 0.0, 'fr': 0.25, 'hl': 0.60, 'hr': 0.78},
                    lambda p: dict(dy_f=-0.9 * math.cos(2 * math.pi * (p - 0.125 - GD / 2)), dy_h=-0.9 * math.cos(2 * math.pi * (p - 0.69 - GD / 2)),
                                   flex=5 * math.cos(2 * math.pi * (p - 0.48)), dy=-1.2),
                    lift=(2.6, 2.4), shift=(0.4, 1.6), flexf=80, flexh=60, curl=40, extra=gallop_extra)

    def gore(t):  # 頭を下げて溜め、牙を下から上へ突き上げる
        ph, k = phase(t, mob, 'gore')
        if ph == 'wind': low, thr = sm(k), 0.0
        elif ph == 'act': low, thr = 1 - sm(min(1, k * 2)), sm(min(1, k * 2))
        else: low, thr = 0.0, 1 - sm(k)
        pose = q.trunk(Pose(), dy_f=-1.6 * low + 1.0 * thr, dy_h=0.3 * low - 0.6 * thr, df=-1.2 * low + 3.0 * thr)
        q.place(pose)
        head(pose, low=30 * low - 34 * thr, jaw=10 * thr, ears=-20 * (low + thr))
        return tail(pose, lift=20 * low + 40 * thr)

    def charge(t):  # 前足で地面を掻いて溜め、頭を下げて突進。終わりはふらつく(隙)
        ph, k = phase(t, mob, 'charge')
        if ph == 'wind':
            c = sm(min(1, k * 3))
            pose = q.trunk(Pose(), dy_f=-1.4 * c, dy_h=0.2 * c, df=-1.0 * c)
            sc = (t % 0.35) / 0.35                      # 右の前足で掻く: 前へ出して、地面を後ろへ引く
            c0 = q.contact0['fr']
            if sc < 0.45: foot, sw = (c0[0] + 2.5 - 5.0 * sm(sc / 0.45), c0[1]), None
            else: foot, sw = (c0[0] - 2.5 + 5.0 * sm((sc - 0.45) / 0.55), c0[1] + 1.8 * math.sin(math.pi * (sc - 0.45) / 0.55)), (sc - 0.45) / 0.55
            q.place(pose, {'fr': foot} if c > 0.5 else None, {'fr': sw} if (c > 0.5 and sw is not None) else None, flexf=40)
            head(pose, low=24 * c, ears=-25 * c)
            pose.s('crest', (1.0, 1 + 0.5 * c, 1.0))
            return tail(pose, lift=50 * c, sway=10 * S(t, 0.2) * c)
        if ph == 'act':
            return gallop(t)
        pose = q.trunk(Pose(), dy_f=-0.8 * (1 - k), dy_h=-0.3 * (1 - k))
        q.place(pose)
        pose.r('hurt', z=6 * S(t, 0.5) * (1 - k))
        head(pose, low=14 * (1 - k) + 5 * S(t, 0.5) * (1 - k))
        return tail(pose, sway=10 * S(t, 0.4) * (1 - k))

    def bristle(t):  # 身を低くして毛を逆立てる
        ph, k = phase(t, mob, 'bristle')
        up = 1.0 if ph == 'act' else (sm(k) if ph == 'wind' else 1 - sm(k))
        pose = q.trunk(Pose(), dy_f=-2.2 * up, dy_h=-1.6 * up)
        q.place(pose)
        head(pose, low=18 * up, ears=-30 * up)
        pose.s('crest', (1 + 0.15 * up, 1 + 0.9 * up, 1.0))
        return tail(pose, lift=55 * up, sway=6 * S(t, 0.12) * up)

    a = {'idle': sample(5.2, idle), 'walk': sample(WL, walk, step=WL / 24), 'trot': sample(TL, trot, step=TL / 24), 'gallop': sample(GL, gallop, step=GL / 24),
         'gore': sample(length(mob, 'gore'), gore, loop=False), 'charge': sample(length(mob, 'charge'), charge, step=0.025, loop=False),
         'bristle': sample(length(mob, 'bristle'), bristle, loop=False)}
    def limp(pose, k, dead):
        # 重い頭が落ちてあごが地面に着く。たてがみは寝る
        head(pose, low=-8 * k, ears=-30 * k, jaw=4 * k + 6 * dead)
        pose.r('head', z=14 * dead).r('crest', x=-6 * k)
        tail(pose, lift=-10 * k)

    a.update(quad_reactions(q, lambda pose, k: head(pose, low=12 * k, ears=-25 * k), drop=(6.3, 6.4), slide=(4.0, 2.5, 3.1, 2.6), limp=limp))
    gaits = [gait_entry('walk', WL, WS, 0.0), gait_entry('trot', TL, TS, 1.7), gait_entry('gallop', GL, GS, 5.5)]
    checks = {'walk': (walk, WL, WS), 'trot': (trot, TL, TS), 'gallop': (gallop, GL, GS)}
    return a, gaits, checks, {k: ('paw_' + k, (0, 0, 0)) for k in Quad.LEGS}


def goblin_anims(mob='goblin', build=None):
    """ゴブリンの動き。腰と膝を曲げたままの二足歩行(類人猿型): 骨盤を大きく回して歩幅を稼ぐ(人の約 5 倍の回し)・
    上体は前かがみで左右に揺れる・支える足の側へ体を寄せる。人の歩き(接地 6 割・両足が着く間が 2 回・かかとで着いて指の付け根で蹴る・
    体は片足で立つ時に一番高い)を、脚の長さ 0.5 ブロックへ相似で縮めた: 小刻みで回転が速い。
    1.9 ブロック/秒より速い時は走り(宙に浮く間がある・足の前の方で着く・体は接地の真ん中で一番低い)。"""
    build = build or goblin
    bp = Biped(Skel(build()[0]), heel=0.9, ball=1.6)

    def arms(pose, swing=0.0, bend=0.0, guard=0.0):
        """腕: 脚と逆に振る。左は盾を体の前に構え気味、右は短剣。"""
        pose.r('arm_l', x=-swing * 0.6 - 12, z=-6).r('forearm_l', x=-bend * 0.7 - 25)
        pose.r('arm_r', x=swing, z=6).r('forearm_r', x=-bend - 8 - max(0.0, -swing) * 0.4)
        return pose

    def face(pose, look=0.0, jaw=0.0, ears=0.0):
        pose.r('head', y=look).r('jaw', x=jaw).r('ear_l', z=-ears).r('ear_r', z=ears)
        return pose

    def stand(pose, dy=0.0, df=0.0, lean=0.0, yaw=0.0, feet=None):
        pose.p('body', y=dy, z=-df).r('body', y=yaw).r('torso', x=lean)
        bp.place(pose, feet, yaw=yaw)
        return pose

    def idle(t):
        br = S(t, 2.2)
        shift = kp(t % 4.4, [(0, 0.0), (1.2, 0.0), (1.8, 1.0), (3.4, 1.0), (4.0, 0.0), (4.4, 0.0)])  # 体重を片足へ移す
        pose = Pose().p('body', x=0.5 * shift, y=-0.25 + 0.12 * br - 0.2 * shift).r('torso', x=1.5 * br, z=-3 * shift)
        bp.place(pose, lat=0.5 * shift)
        dart = kp(t % 4.4, [(0, 0.0), (0.5, 0.0), (0.6, 28.0), (1.3, 28.0), (1.4, -22.0), (2.3, -22.0), (2.45, 0.0), (4.4, 0.0)])  # きょろきょろ見回す
        arms(pose, swing=3 * br, bend=6)
        twitch = kp(t % 2.2, [(0, 0.0), (1.5, 0.0), (1.58, 14.0), (1.7, 0.0), (2.2, 0.0)])
        pose.r('dagger', x=10 * S(t, 1.1))
        return face(pose, look=dart, ears=4 * br + twitch)

    def cloth(pose, p, amp):
        pose.r('cloth_f', x=-amp * abs(math.cos(2 * math.pi * p)) - 4).r('cloth_b', x=amp * abs(math.sin(2 * math.pi * p)) + 4)

    # 歩き: 1.3 ブロック/秒。周期 0.56 秒・歩幅 11.6px・接地率 0.60
    WL, WS, WD = 0.56, 11.6, 0.60
    def walk_extra(pose, p, yw):
        arms(pose, swing=20 * math.cos(2 * math.pi * p), bend=10)
        face(pose, ears=5 * math.cos(4 * math.pi * p))
        pose.r('head', y=yw * 0.5, x=2 * math.cos(4 * math.pi * (p - 0.1)))
        cloth(pose, p, 12)
    walk = bp.gait(WL, WS, WD, lambda p: dict(dy=-0.55 + 0.3 * math.cos(4 * math.pi * (p - WD / 2)), lean=4),
                   lift=1.5, strike=14, toe_off=40, yaw=18, roll=4, sway=0.5, extra=walk_extra)

    # 走り: 3.0 ブロック/秒(ふだんの移動と追う時)。周期 0.52 秒・歩幅 25px・接地率 0.32
    RL, RS, RD = 0.52, 25.0, 0.32
    def run_extra(pose, p, yw):
        arms(pose, swing=38 * math.cos(2 * math.pi * p), bend=55)
        face(pose, ears=10 * math.cos(4 * math.pi * (p - 0.1)) + 12, jaw=8)
        pose.r('head', y=yw * 0.5, x=-10)
        cloth(pose, p, 26)
    run = bp.gait(RL, RS, RD, lambda p: dict(dy=-0.9 - 0.55 * math.cos(4 * math.pi * (p - RD / 2)), lean=16),
                  lift=3.0, strike=3, toe_off=55, yaw=14, roll=3, sway=0.3, extra=run_extra)

    def slash(t):  # 短剣を振りかぶり、振り下ろし → 横薙ぎの 2 回
        ph, k = phase(t, mob, 'slash')
        if ph == 'wind':
            c = sm(k)
            pose = stand(Pose(), dy=-0.8 * c, df=-0.8 * c, lean=-8 * c)
            pose.r('torso', y=-28 * c)
            arms(pose, bend=10).r('arm_r', x=-150 * c, z=-14 * c).r('forearm_r', x=-50 * c)
            return face(pose, jaw=14 * c, ears=10 * c)
        if ph == 'act':
            if k < 0.5:
                qk = sm(min(1, k / 0.25))
                pose = stand(Pose(), dy=-0.8 - 0.6 * qk, df=-0.8 + 2.6 * qk, lean=-8 + 26 * qk)
                pose.r('torso', y=-28 + 50 * qk)
                arms(pose, bend=10).r('arm_r', x=-150 + 185 * qk, z=-14).r('forearm_r', x=-50 + 40 * qk)
            else:
                qk = sm(min(1, (k - 0.5) / 0.25))
                pose = stand(Pose(), dy=-1.4, df=1.8, lean=18)
                pose.r('torso', y=22 - 60 * qk)
                arms(pose, bend=10).r('arm_r', x=-60, y=-70 + 130 * qk, z=-25).r('forearm_r', x=-20)
            return face(pose, jaw=20, ears=14)
        r = 1 - sm(k)
        pose = stand(Pose(), dy=-1.4 * r, df=1.8 * r, lean=18 * r)
        pose.r('torso', y=-38 * r)
        arms(pose, bend=10).r('arm_r', x=-60 * r, y=60 * r, z=-25 * r).r('forearm_r', x=-20 * r)
        return face(pose, jaw=8 * r)

    def throw(t):  # 体をひねって腕を引き、投げる
        ph, k = phase(t, mob, 'throw')
        if ph == 'wind': c, f = sm(k), 0.0
        elif ph == 'act': c, f = 1 - sm(k), sm(k)
        else: c, f = 0.0, 1 - sm(k)
        pose = stand(Pose(), dy=-0.6 * c - 0.4 * f, df=-1.0 * c + 2.0 * f, lean=-10 * c + 20 * f)
        pose.r('torso', y=-32 * c + 22 * f)
        arms(pose, bend=10).r('arm_r', x=-165 * c + 10 * f).r('forearm_r', x=-60 * c)
        return face(pose, jaw=10 * (c + f))

    def guard(t):  # 腰を落として盾を体の前へ
        ph, k = phase(t, mob, 'guard')
        up = 1.0 if ph == 'act' else (sm(k) if ph == 'wind' else 1 - sm(k))
        pose = stand(Pose(), dy=-1.6 * up, df=-0.4 * up, lean=8 * up)
        pose.r('torso', y=18 * up)
        arms(pose, bend=10).r('arm_l', x=-62 * up, y=-28 * up).r('forearm_l', x=-40 * up)
        return face(pose, ears=-10 * up)

    def hop(t):  # 後ろへ跳ぶ(体は Java が動かす): 膝を畳んで浮き、着地で沈む
        ph, k = phase(t, mob, 'hop')
        if ph == 'act':
            up = math.sin(math.pi * k)
            a0 = bp.ankle0
            feet = {'l': ((a0['l'][0] + 1.0, a0['l'][1] + 2.2 * up), 25 * up), 'r': ((a0['r'][0] - 0.6, a0['r'][1] + 2.8 * up), 30 * up)}
            pose = stand(Pose(), dy=0.6 * up, lean=-10, feet=feet)
            arms(pose, swing=-20, bend=30)
            return face(pose, ears=16 * up)
        land = kp(k, [(0, 1.0), (0.3, 1.0), (1, 0.0)])
        pose = stand(Pose(), dy=-1.5 * land, lean=10 * land - 10 * (1 - sm(k)) * 0)
        arms(pose, bend=10 + 20 * land)
        return face(pose)

    def hold(pose, k):
        pose.p('body', y=-0.6 * k)
        bp.place(pose)
        arms(pose, bend=10 + 15 * k)
        face(pose, jaw=12 * k, ears=14 * k)

    a = {'idle': sample(4.4, idle), 'walk': sample(WL, walk, step=WL / 24), 'run': sample(RL, run, step=RL / 24)}
    for nm, fn_, st in (('slash', slash, 0.025), ('throw', throw, 0.05), ('guard', guard, 0.05), ('hop', hop, 0.05)):
        if nm in MOVES[mob]: a[nm] = sample(length(mob, nm), fn_, step=st, loop=False)
    def collapse(pose, k, dead):
        # 尻もち: 膝が抜けて骨盤が後ろへ落ち、尻を地面に着く。かかとは地面に置いたまま足が前へ滑り出て、つま先が上を向く。
        # 上体は後ろへのけ反り、両手を後ろに突く。息絶えると仰向けに力が抜ける
        c = sm(k)
        pose.p('body', y=-6.3 * c, z=3.2 * c).r('torso', x=-30 * c - 34 * dead)
        feet = {}
        for s_, fwd in (('l', 3.6), ('r', 2.4)):
            x0 = bp.ankle0[s_][0]
            feet[s_] = (bp.ankle(x0 + fwd * c, -38 * c), -38 * c)
        bp.place(pose, feet)
        pose.r('arm_l', x=62 * c + 20 * dead, z=-14 * c).r('forearm_l', x=18 * c)
        pose.r('arm_r', x=58 * c + 20 * dead, z=14 * c).r('forearm_r', x=16 * c)
        pose.r('cloth_f', x=-50 * c).r('cloth_b', x=40 * c)
        face(pose, jaw=22 * k, ears=20 * k)
        return pose.r('head', x=14 * c - 30 * dead, z=10 * dead)

    a.update(reactions(hold=hold, collapse=collapse))
    gaits = [gait_entry('walk', WL, WS, 0.0), gait_entry('run', RL, RS, 1.9)]
    checks = {'walk': (walk, WL, WS), 'run': (run, RL, RS)}
    pts = {}
    for s_ in ('l', 'r'):
        pts['heel_' + s_] = ('foot_' + s_, (0, -bp.ah, 0.9))
        pts['ball_' + s_] = ('foot_' + s_, (0, -bp.ah, -1.6))
    return a, gaits, checks, pts


# ================================================================== NPC(人。3 人とも同じ形で、絵だけ違う)
NPC_SKINS = {
    # 名前: (肌, 髪, 上着, 下, 飾り)
    'rina': ((236, 200, 170), (120, 70, 40), (70, 110, 190), (60, 60, 80), (240, 230, 210)),
    'garou': ((220, 180, 150), (150, 150, 150), (150, 50, 40), (70, 50, 40), (200, 170, 60)),
    'ord': ((210, 170, 130), (60, 40, 30), (80, 120, 60), (110, 80, 50), (140, 100, 60)),
    # P2a: 商人(緑がかった上着に金の飾り)、鍛冶屋(日焼けした肌に革の前掛け)、銀行員(紺の上着に銀の飾り)
    'mira': ((238, 205, 175), (200, 140, 60), (150, 90, 130), (80, 60, 70), (230, 190, 80)),
    'dolg': ((190, 140, 105), (40, 36, 34), (110, 80, 55), (60, 56, 60), (160, 160, 170)),
    'selma': ((232, 198, 172), (70, 70, 90), (40, 60, 110), (50, 50, 66), (200, 205, 215)),
    # P4 エルダ大森林(都・町・村の人)。森の人は緑と茶、社の町は白と朱、川港は青、茸の町は赤茶、村はそれぞれの土地の色
    'yunis': ((236, 204, 176), (90, 60, 40), (60, 110, 70), (60, 56, 50), (230, 220, 190)),
    'sena': ((240, 214, 190), (30, 34, 40), (238, 234, 226), (170, 40, 44), (220, 180, 70)),
    'faro': ((214, 176, 140), (130, 90, 50), (120, 140, 60), (90, 70, 50), (200, 170, 80)),
    'bran': ((196, 150, 112), (170, 80, 40), (100, 76, 52), (56, 52, 56), (150, 150, 160)),
    'iris': ((234, 202, 178), (210, 200, 180), (50, 80, 70), (44, 50, 50), (196, 204, 210)),
    'kael': ((200, 158, 120), (60, 50, 40), (60, 90, 140), (80, 70, 60), (180, 160, 120)),
    'nadia': ((226, 190, 160), (40, 30, 30), (70, 120, 160), (70, 60, 70), (230, 200, 100)),
    'hugo': ((186, 140, 104), (90, 90, 90), (90, 70, 50), (50, 50, 56), (140, 140, 150)),
    'tsubaki': ((242, 220, 200), (24, 22, 26), (240, 238, 232), (190, 50, 60), (220, 90, 120)),
    'mizuho': ((236, 210, 186), (40, 30, 30), (200, 120, 140), (60, 50, 70), (230, 200, 120)),
    'tetsu': ((200, 160, 120), (30, 30, 30), (70, 60, 56), (40, 40, 44), (160, 150, 140)),
    'pell': ((232, 200, 172), (150, 60, 40), (150, 70, 56), (90, 80, 60), (210, 240, 130)),
    'moro': ((210, 172, 136), (110, 80, 50), (120, 90, 60), (80, 64, 46), (200, 190, 160)),
    'lila': ((236, 206, 178), (220, 170, 90), (170, 80, 60), (90, 70, 60), (240, 230, 200)),
    'gorm': ((180, 136, 100), (60, 40, 30), (80, 70, 60), (50, 46, 46), (130, 130, 140)),
    'willow': ((220, 190, 160), (220, 220, 210), (80, 100, 60), (70, 60, 44), (150, 180, 100)),
    'timo': ((226, 192, 160), (110, 70, 40), (110, 120, 70), (80, 66, 50), (200, 160, 90)),
    'hob': ((224, 182, 146), (130, 90, 50), (140, 110, 60), (90, 80, 50), (200, 180, 120)),
    'pip': ((236, 196, 160), (180, 110, 50), (170, 140, 80), (100, 80, 50), (240, 210, 120)),
    'nami': ((210, 168, 130), (40, 40, 50), (60, 110, 120), (70, 70, 64), (220, 210, 170)),
    'yoshi': ((214, 176, 140), (60, 50, 40), (110, 120, 90), (70, 60, 50), (190, 180, 140)),
    'kuro': ((170, 130, 100), (30, 28, 28), (60, 56, 54), (40, 38, 40), (110, 100, 90)),
    'suzu': ((226, 190, 160), (60, 40, 30), (110, 90, 80), (70, 60, 56), (200, 150, 110)),
    'alden': ((226, 192, 164), (120, 100, 70), (120, 110, 90), (70, 64, 56), (180, 160, 110)),
    # グラシエ山脈(第3章のメイン。依頼者の決定 2026-11-14: 砦を狙う者は「硬貨の買い手」)
    'eirik': ((232, 200, 176), (210, 190, 150), (40, 70, 130), (60, 60, 70), (200, 210, 220)),
    'helga': ((226, 196, 172), (230, 226, 216), (30, 50, 100), (50, 50, 60), (210, 170, 60)),
    'gunnar': ((200, 160, 128), (120, 70, 40), (90, 70, 50), (60, 50, 40), (150, 150, 150)),
    'liv': ((236, 206, 184), (200, 160, 90), (70, 110, 130), (70, 70, 74), (220, 220, 230)),
    'sigrid': ((228, 198, 172), (150, 60, 40), (220, 224, 230), (80, 80, 90), (40, 70, 130)),
    'dolma': ((196, 156, 120), (30, 28, 30), (150, 40, 40), (180, 120, 40), (220, 180, 60)),
    'eira': ((236, 210, 190), (230, 230, 236), (230, 232, 240), (140, 180, 220), (120, 200, 240)),
    # グラシエの施設の人(店・鍛冶・受付・銀行・鑑定)と村の商人
    'astrid': ((224, 190, 160), (150, 90, 50), (130, 100, 70), (50, 50, 56), (190, 150, 110)),
    'bjorn': ((224, 190, 160), (170, 110, 60), (150, 140, 120), (50, 50, 56), (190, 150, 110)),
    'ingrid': ((236, 212, 192), (60, 50, 44), (60, 60, 80), (60, 60, 70), (140, 200, 230)),
    'ole': ((236, 212, 192), (60, 50, 44), (150, 140, 120), (80, 76, 70), (220, 220, 230)),
    'freya': ((236, 212, 192), (60, 50, 44), (120, 60, 50), (70, 60, 50), (220, 220, 230)),
    'solveig': ((232, 204, 180), (60, 50, 44), (120, 60, 50), (70, 60, 50), (220, 220, 230)),
    'knut': ((210, 170, 136), (220, 200, 150), (60, 60, 80), (50, 50, 56), (200, 170, 60)),
    'thorvald': ((210, 170, 136), (60, 50, 44), (40, 70, 130), (50, 50, 56), (140, 200, 230)),
    'sigrun': ((236, 212, 192), (200, 200, 206), (90, 110, 140), (60, 60, 70), (220, 220, 230)),
    'erland': ((210, 170, 136), (170, 110, 60), (130, 100, 70), (60, 60, 70), (220, 220, 230)),
    'maren': ((224, 190, 160), (220, 200, 150), (40, 70, 130), (50, 50, 56), (220, 220, 230)),
    'halvard': ((232, 204, 180), (200, 200, 206), (120, 60, 50), (50, 50, 56), (200, 170, 60)),
    'runa': ((224, 190, 160), (200, 200, 206), (70, 90, 70), (80, 76, 70), (140, 200, 230)),
    'aslak': ((236, 212, 192), (60, 50, 44), (70, 90, 70), (60, 60, 70), (220, 220, 230)),
    'kari': ((236, 212, 192), (200, 200, 206), (70, 90, 70), (50, 50, 56), (220, 220, 230)),
    'nils': ((224, 190, 160), (220, 200, 150), (150, 140, 120), (80, 76, 70), (140, 200, 230)),
    'oddny': ((224, 190, 160), (200, 200, 206), (60, 60, 80), (80, 76, 70), (220, 220, 230)),
    'torsten': ((232, 204, 180), (170, 110, 60), (60, 60, 80), (50, 50, 56), (190, 150, 110)),
    'hilde': ((210, 170, 136), (200, 200, 206), (150, 140, 120), (80, 76, 70), (140, 200, 230)),
    'vidar': ((236, 212, 192), (170, 110, 60), (130, 100, 70), (80, 76, 70), (190, 150, 110)),
    'brynja': ((232, 204, 180), (200, 200, 206), (120, 60, 50), (50, 50, 56), (200, 170, 60)),
    'eskil': ((232, 204, 180), (150, 90, 50), (60, 60, 80), (50, 50, 56), (140, 200, 230)),
    'saga': ((224, 190, 160), (60, 50, 44), (130, 100, 70), (80, 76, 70), (190, 150, 110)),
    'ulf': ((210, 170, 136), (60, 50, 44), (130, 100, 70), (60, 60, 70), (220, 220, 230)),
    'yrsa': ((224, 190, 160), (200, 200, 206), (40, 70, 130), (50, 50, 56), (220, 220, 230)),
    'stig': ((232, 204, 180), (150, 90, 50), (130, 100, 70), (70, 60, 50), (200, 170, 60)),
    'pema': ((232, 204, 180), (220, 200, 150), (60, 60, 80), (60, 60, 70), (190, 150, 110)),
    'arne': ((210, 170, 136), (220, 200, 150), (130, 100, 70), (70, 60, 50), (190, 150, 110)),
    'toke': ((232, 204, 180), (220, 200, 150), (130, 100, 70), (70, 60, 50), (190, 150, 110)),
    'altan': ((232, 204, 180), (220, 200, 150), (150, 140, 120), (70, 60, 50), (200, 170, 60)),
    'gerd': ((232, 204, 180), (60, 50, 44), (120, 60, 50), (60, 60, 70), (190, 150, 110)),
    # 天巣の隠れ里スヴァルティンド(2026-11-22): 里長スヴァンヒルド(白髪・紺の外套)、店のトーラ(赤茶の髪・毛皮)、竜乗りエイナル(黒髪・革の胴着と青い飾り)
    'svanhild': ((236, 214, 196), (226, 226, 222), (40, 52, 92), (60, 60, 72), (200, 170, 90)),
    'tora': ((230, 200, 176), (140, 70, 40), (150, 110, 70), (90, 70, 56), (220, 210, 190)),
    'einar': ((214, 180, 150), (30, 28, 30), (92, 64, 44), (50, 46, 50), (70, 120, 190)),
    # グラシエの町でしかできないこと(2026-11-15): 湯守・湖の記録係・炉番
    'haldis': ((236, 200, 176), (230, 230, 236), (200, 120, 90), (70, 64, 60), (240, 220, 200)),
    'orm': ((214, 186, 164), (176, 180, 190), (74, 62, 96), (52, 48, 60), (168, 138, 216)),
    'vera': ((236, 206, 184), (200, 160, 100), (60, 90, 130), (60, 60, 70), (220, 220, 230)),
    'brand': ((200, 150, 112), (50, 40, 36), (90, 70, 56), (50, 46, 44), (220, 120, 50)),
    'tove': ((232, 200, 176), (200, 180, 140), (140, 100, 70), (80, 70, 60), (210, 190, 140)),
    # シルヴァラの専門店と鑑定所(Wynncraft の店。依頼者の指示 2026-11-13)
    'galen': ((200, 156, 120), (60, 50, 40), (140, 60, 50), (60, 56, 60), (170, 170, 180)),
    'berta': ((228, 190, 160), (180, 120, 60), (90, 100, 120), (70, 64, 60), (150, 150, 160)),
    'lucia': ((238, 206, 180), (40, 30, 40), (150, 70, 140), (70, 50, 80), (230, 200, 90)),
    'neri': ((226, 196, 166), (120, 160, 90), (90, 140, 110), (70, 80, 60), (220, 220, 180)),
    'oska': ((210, 170, 136), (220, 220, 210), (60, 70, 140), (50, 50, 70), (200, 180, 120)),
    'viktor': ((216, 180, 150), (90, 80, 90), (50, 40, 60), (40, 36, 44), (180, 160, 220)),
    # 最初の町の専用の施設(2026-11-14)
    'harlan': ((196, 150, 112), (40, 34, 30), (120, 40, 36), (56, 50, 50), (170, 170, 180)),
    'greta': ((230, 196, 166), (200, 150, 80), (80, 90, 110), (64, 60, 60), (190, 190, 200)),
    'eldwin': ((220, 186, 156), (200, 200, 210), (80, 50, 110), (44, 36, 56), (190, 150, 230)),
    'bertram': ((214, 176, 140), (110, 80, 50), (150, 110, 50), (70, 60, 50), (230, 200, 90)),
    'clara': ((240, 210, 186), (60, 40, 30), (70, 110, 90), (60, 56, 60), (240, 230, 210)),
    'tobin': ((206, 164, 126), (160, 110, 60), (110, 90, 60), (70, 60, 44), (180, 150, 100)),
    'hanna': ((232, 196, 166), (170, 70, 40), (170, 60, 50), (80, 64, 56), (240, 220, 180)),
    # P4 ノクト湿地(都・町・村の人)。喪の黒と霧の灰、灯りの金、湿地の苔緑と泥の茶。鍛冶は日焼け、商人は暖色。
    'hinoe': ((238, 212, 190), (28, 30, 38), (30, 32, 44), (24, 24, 32), (214, 186, 100)),
    'kanae': ((236, 204, 178), (80, 56, 44), (56, 86, 100), (50, 52, 60), (226, 214, 190)),
    'gai': ((204, 160, 124), (60, 46, 40), (92, 90, 100), (54, 52, 58), (170, 170, 180)),
    'touko': ((234, 200, 172), (120, 84, 56), (70, 96, 84), (52, 56, 54), (196, 180, 130)),
    'ichika': ((226, 190, 156), (150, 100, 60), (120, 130, 80), (84, 70, 52), (214, 184, 90)),
    'genji': ((190, 144, 108), (44, 38, 34), (96, 74, 56), (52, 50, 54), (150, 150, 160)),
    'shiori': ((236, 206, 182), (60, 60, 80), (40, 56, 90), (44, 46, 60), (200, 204, 216)),
    'mitsuru': ((232, 198, 168), (180, 176, 170), (90, 60, 110), (56, 48, 66), (210, 190, 230)),
    'ryo': ((222, 186, 150), (90, 66, 50), (150, 110, 70), (70, 60, 56), (210, 210, 220)),
    'nemu': ((238, 208, 184), (110, 150, 120), (90, 130, 100), (56, 70, 60), (220, 230, 200)),
    'kazura': ((230, 196, 164), (70, 50, 70), (120, 90, 140), (60, 50, 64), (224, 200, 120)),
    'sada': ((196, 154, 118), (66, 60, 56), (64, 84, 96), (60, 56, 52), (180, 160, 120)),
    # 終章(2026-11-30): 老渡し守トモリ(白髪・藍の外套・灯の琥珀)、記録守ウタ(王都の書記の亡霊。青白い肌・灰の衣・魂の青)、侍従長オルヴェン(灰色の外套・金の縁)
    'tomori': ((200, 160, 128), (214, 212, 206), (40, 52, 72), (50, 48, 46), (230, 178, 86)),
    'uta': ((196, 212, 222), (226, 228, 232), (150, 156, 168), (108, 114, 126), (110, 220, 232)),
    'olven': ((214, 182, 150), (72, 72, 76), (112, 112, 116), (50, 48, 54), (204, 172, 84)),
    'tamo': ((220, 184, 148), (130, 96, 56), (110, 136, 90), (80, 68, 52), (210, 180, 90)),
    'gou': ((188, 142, 106), (40, 34, 32), (100, 78, 56), (54, 52, 56), (150, 150, 160)),
    'ashio': ((200, 162, 124), (150, 130, 80), (140, 130, 90), (86, 76, 56), (190, 170, 110)),
    'hama': ((224, 188, 152), (100, 80, 60), (160, 120, 80), (84, 70, 56), (210, 190, 100)),
    'yasu': ((192, 146, 110), (56, 44, 38), (104, 84, 60), (56, 52, 54), (150, 152, 162)),
    'yomogi': ((236, 208, 184), (90, 120, 90), (100, 140, 100), (60, 72, 64), (220, 226, 190)),
    'kusu': ((222, 188, 152), (110, 90, 60), (124, 132, 84), (80, 72, 54), (204, 184, 96)),
    'tatara': ((186, 140, 104), (46, 40, 36), (110, 86, 60), (58, 54, 56), (150, 150, 160)),
    'mio': ((232, 198, 170), (60, 84, 100), (70, 110, 130), (54, 62, 72), (200, 216, 224)),
    'uki': ((218, 182, 148), (120, 90, 60), (130, 150, 110), (80, 72, 58), (206, 184, 100)),
    'kaneyoshi': ((200, 160, 124), (176, 176, 176), (120, 110, 90), (70, 64, 56), (196, 166, 80)),
    'tsuzumi': ((222, 186, 150), (96, 70, 50), (150, 130, 90), (80, 70, 56), (212, 186, 96)),
    'gensai': ((214, 176, 144), (200, 200, 196), (86, 82, 78), (60, 58, 56), (150, 140, 120)),
    'nagi': ((226, 190, 156), (60, 50, 44), (140, 120, 100), (76, 66, 56), (206, 180, 100)),
    'yanagi': ((204, 164, 128), (150, 150, 146), (96, 120, 100), (66, 66, 58), (180, 170, 120)),
    'koma': ((222, 186, 150), (104, 76, 52), (130, 140, 100), (80, 70, 56), (210, 184, 96)),
    'houji': ((206, 166, 130), (210, 210, 206), (50, 54, 60), (36, 38, 44), (226, 220, 200)),
    'mino': ((224, 188, 152), (80, 64, 54), (110, 124, 96), (78, 68, 56), (208, 186, 100)),
    'kogure': ((196, 156, 120), (40, 40, 44), (44, 48, 60), (34, 36, 44), (226, 196, 120)),
    'rokurou': ((192, 150, 112), (70, 56, 46), (96, 84, 70), (58, 52, 48), (170, 150, 110)),
}
# ダンジョンの入口の交換屋(2026-11-15。tools/gen_dungeon_trade.py): 旅の装いに、ダンジョンの土地の色
NPC_SKINS.update({
    'ansel': ((220, 186, 150), (120, 100, 80), (110, 130, 120), (70, 66, 60), (200, 190, 150)),
    'fennel': ((236, 210, 184), (90, 120, 60), (90, 120, 70), (70, 60, 50), (200, 220, 140)),
    'ivo': ((214, 176, 140), (60, 50, 40), (120, 110, 70), (80, 70, 50), (200, 180, 100)),
    'zafir': ((196, 150, 110), (30, 26, 22), (230, 220, 190), (150, 120, 70), (226, 184, 72)),
    'hamid': ((180, 132, 94), (40, 32, 28), (150, 70, 50), (100, 80, 60), (200, 170, 90)),
    'gregor': ((210, 170, 136), (110, 70, 40), (100, 90, 80), (70, 60, 56), (170, 160, 150)),
    'shion': ((236, 214, 200), (230, 230, 236), (60, 50, 80), (40, 36, 50), (190, 180, 220)),
    'oriha': ((240, 218, 206), (40, 30, 40), (120, 40, 60), (50, 40, 50), (220, 200, 160)),
    'eyvind': ((236, 220, 206), (210, 200, 180), (90, 110, 140), (70, 76, 90), (200, 220, 240)),
    'jorund': ((200, 160, 126), (80, 70, 60), (90, 80, 70), (60, 56, 52), (180, 140, 80)),
    # 巨像の番人(砂の海の見張り。日焼けした肌に砂色の外套、緑青の飾り。2026-11-29)
    # 凍った大滝の番人(滝の麓の見張り。白い肌に灰金の髭、青灰の毛皮の外套、銀の飾り。2026-11-29)
    'hakon': ((236, 214, 196), (196, 184, 150), (90, 104, 124), (62, 60, 66), (200, 210, 220)),
    # 骸の番人(沼の民の巫女。青白い肌に黒髪、苔色の衣に骨の飾り。2026-11-29)
    # 千年樹の番人(森の民の見張り。日に焼けた肌に栗色の髪、苔色の外套に木の葉の飾り。2026-11-29)
    # 浮き島の番人(灰都の生き残りの見張り。煤けた肌に赤銅の髪、灰色の外套に金の留め具。2026-11-29)
    'ember': ((200, 160, 130), (150, 70, 40), (90, 88, 92), (52, 48, 52), (210, 170, 80)),
    'sorrel': ((214, 178, 140), (110, 70, 40), (76, 110, 60), (84, 64, 44), (180, 200, 110)),
    'kagari': ((226, 214, 200), (30, 30, 36), (84, 100, 70), (60, 50, 44), (230, 226, 210)),
    'kasim': ((176, 128, 92), (36, 30, 26), (196, 170, 120), (96, 74, 52), (84, 160, 130)),
})
# リーフェ平原の残り(2026-11-15。gen_story.py の序章の残り): 平原の人は麦色・若草・空色、港の都は紺と白、石切りは灰と土、村はそれぞれの土地の色
NPC_SKINS.update({
    'elsie': ((240, 220, 204), (200, 170, 120), (40, 40, 60), (40, 40, 60), (240, 240, 240)),
    'aldric': ((226, 194, 164), (90, 70, 50), (40, 60, 110), (60, 60, 70), (230, 220, 190)),
    'corvin': ((214, 176, 140), (60, 46, 36), (40, 90, 130), (90, 80, 70), (220, 190, 110)),
    'brunhild': ((220, 180, 150), (200, 120, 60), (90, 70, 60), (60, 56, 56), (170, 170, 180)),
    'osric': ((232, 204, 180), (120, 110, 100), (30, 40, 80), (40, 40, 60), (210, 210, 220)),
    'mabel': ((236, 210, 190), (150, 60, 50), (110, 70, 130), (60, 50, 70), (230, 200, 120)),
    'edmund': ((222, 190, 160), (160, 160, 160), (30, 50, 90), (50, 50, 60), (220, 190, 110)),
    'ines': ((238, 214, 192), (100, 60, 40), (190, 200, 220), (80, 90, 120), (230, 200, 120)),
    'bruno': ((206, 164, 124), (110, 80, 50), (120, 150, 80), (90, 70, 50), (210, 190, 120)),
    'greer': ((228, 196, 166), (180, 160, 120), (200, 190, 150), (110, 90, 60), (240, 236, 226)),
    'tam': ((196, 150, 112), (60, 40, 30), (110, 80, 55), (60, 56, 60), (160, 160, 170)),
    'nell': ((236, 206, 176), (200, 150, 70), (140, 170, 90), (110, 90, 60), (230, 210, 120)),
    'magnus': ((210, 170, 136), (130, 130, 130), (120, 116, 110), (80, 76, 70), (180, 170, 150)),
    'petra': ((230, 198, 170), (70, 50, 40), (150, 120, 90), (90, 80, 70), (220, 200, 160)),
    'gideon': ((190, 146, 110), (50, 40, 34), (90, 86, 84), (56, 52, 52), (170, 170, 180)),
    'wren': ((234, 204, 176), (120, 80, 50), (110, 120, 90), (80, 70, 60), (200, 190, 150)),
    'umi': ((214, 172, 132), (40, 36, 34), (60, 90, 120), (70, 70, 80), (230, 230, 230)),
    'kai': ((200, 156, 116), (30, 30, 34), (90, 120, 140), (60, 70, 80), (220, 220, 210)),
    # 地域の漁師(2026-12-13。魚の納品の依頼): 森の釣り人・オアシスの漁師・氷上釣り
    'sora': ((226, 190, 156), (70, 50, 30), (90, 130, 80), (80, 70, 50), (200, 190, 140)),
    'tamuz': ((176, 128, 90), (30, 24, 20), (220, 200, 160), (120, 90, 60), (60, 140, 150)),
    'oddvar': ((236, 206, 186), (200, 170, 110), (150, 60, 50), (70, 70, 80), (230, 230, 235)),
    'lior': ((224, 192, 162), (200, 200, 200), (170, 50, 50), (60, 60, 70), (240, 240, 240)),
    'maris': ((236, 208, 180), (220, 200, 150), (200, 200, 190), (110, 100, 80), (150, 190, 110)),
    'sendo': ((206, 166, 128), (150, 150, 150), (80, 90, 70), (60, 56, 50), (190, 170, 120)),
    'kiku': ((240, 214, 192), (40, 30, 30), (200, 110, 60), (90, 60, 50), (240, 230, 200)),
    'kaya': ((230, 200, 170), (60, 50, 40), (170, 160, 100), (100, 90, 60), (200, 190, 120)),
    'gen': ((200, 160, 120), (40, 36, 32), (110, 130, 80), (70, 70, 56), (190, 180, 120)),
    'melli': ((238, 210, 182), (220, 170, 60), (230, 190, 80), (120, 90, 60), (240, 236, 200)),
    'bern': ((216, 180, 144), (110, 90, 60), (200, 190, 150), (100, 90, 70), (230, 200, 90)),
    'lysa': ((236, 208, 184), (80, 60, 50), (40, 70, 120), (60, 60, 70), (240, 236, 226)),
})
# 宿屋の主人 21 人(2026-11-15。tools/gen_inns.py)。前掛けの白と、町の土地の色
NPC_SKINS.update({
    'elsa': ((240, 214, 190), (200, 170, 100), (80, 130, 80), (70, 60, 50), (240, 236, 226)),
    'wendel': ((210, 170, 130), (110, 80, 50), (130, 100, 70), (70, 60, 50), (240, 236, 226)),
    'chiyo': ((240, 216, 196), (34, 30, 32), (150, 60, 70), (60, 50, 60), (240, 236, 226)),
    'bram': ((214, 176, 140), (80, 60, 40), (140, 80, 60), (80, 64, 50), (240, 236, 226)),
    'hazel': ((236, 206, 176), (150, 110, 60), (100, 140, 70), (90, 76, 56), (240, 236, 226)),
    'fuki': ((238, 210, 184), (40, 36, 34), (90, 120, 110), (70, 70, 60), (240, 236, 226)),
    'hotaru': ((230, 200, 170), (30, 28, 30), (70, 66, 64), (50, 46, 46), (240, 236, 226)),
    'zaynab': ((200, 154, 114), (30, 24, 20), (60, 90, 140), (230, 220, 200), (226, 184, 72)),
    'jamila': ((206, 160, 120), (36, 28, 22), (190, 120, 60), (110, 80, 60), (226, 184, 72)),
    'nabil': ((180, 130, 92), (40, 32, 28), (230, 226, 216), (150, 130, 100), (240, 236, 226)),
    'huda': ((196, 150, 110), (34, 26, 22), (140, 60, 50), (90, 70, 56), (226, 184, 72)),
    'ragna': ((240, 222, 206), (220, 200, 150), (60, 80, 120), (70, 70, 80), (240, 236, 226)),
    'hedda': ((226, 196, 170), (170, 90, 50), (110, 90, 70), (60, 56, 56), (240, 236, 226)),
    'tilda': ((242, 226, 212), (230, 220, 190), (120, 160, 190), (80, 90, 110), (240, 236, 226)),
    'gudrun': ((232, 204, 180), (130, 120, 110), (150, 70, 60), (80, 70, 66), (240, 236, 226)),
    'bodil': ((244, 228, 214), (200, 190, 180), (190, 196, 210), (90, 96, 110), (240, 236, 226)),
    'akane': ((236, 210, 190), (30, 26, 30), (120, 40, 56), (40, 34, 44), (220, 190, 120)),
    # 最初の町の北西の小さな家に隠れている、キャラの枠の人(2026-11-29): 銀の髪・夜色の外套・月の色の飾り
    'yura': ((232, 214, 204), (200, 204, 214), (52, 48, 86), (34, 30, 52), (214, 206, 150)),
    'tsuyu': ((232, 206, 186), (40, 36, 40), (80, 90, 120), (50, 50, 60), (240, 236, 226)),
    'ume': ((236, 208, 186), (60, 50, 44), (110, 130, 80), (70, 66, 56), (240, 236, 226)),
    'sawa': ((230, 200, 172), (50, 40, 36), (90, 120, 70), (60, 60, 50), (240, 236, 226)),
    'kazue': ((220, 188, 160), (90, 80, 70), (90, 100, 80), (60, 60, 54), (240, 236, 226)),
})
# カルム荒野(P4): 日焼けした肌、白・藍・黄土・砂の色の衣、金の飾り
NPC_SKINS.update({
    'laila': ((214, 168, 128), (40, 28, 24), (40, 60, 120), (230, 220, 200), (226, 184, 72)),
    'tariq': ((176, 124, 86), (30, 24, 20), (150, 40, 36), (90, 70, 50), (180, 180, 190)),
    'badr': ((150, 104, 72), (24, 20, 18), (190, 150, 60), (110, 40, 36), (226, 184, 72)),
    'safiya': ((214, 170, 132), (36, 26, 22), (236, 232, 222), (150, 190, 200), (200, 200, 210)),
    'farid': ((188, 140, 100), (70, 60, 56), (60, 70, 110), (200, 180, 140), (226, 184, 72)),
    # エルダでしかできないこと(2026-11-14): 祠守は白と若葉、製材所の木工は木屑の茶、社の目利きは白と朱に鏡の銀
    'liora': ((240, 216, 192), (60, 90, 50), (236, 234, 220), (110, 160, 80), (190, 230, 140)),
    'kaede': ((242, 220, 200), (30, 24, 26), (240, 238, 232), (180, 48, 56), (200, 205, 215)),
    'miko': ((236, 206, 180), (150, 70, 50), (170, 90, 70), (90, 70, 56), (230, 220, 180)),
    'khalid': ((196, 148, 104), (60, 44, 30), (236, 226, 200), (120, 90, 60), (226, 184, 72)),
    'amina': ((206, 160, 120), (30, 22, 18), (30, 90, 110), (220, 210, 190), (200, 200, 210)),
    'murad': ((170, 120, 84), (220, 216, 206), (130, 100, 70), (90, 70, 50), (226, 184, 72)),
    'jamil': ((186, 136, 96), (36, 26, 20), (180, 90, 40), (80, 60, 44), (160, 160, 170)),
    'nour': ((216, 172, 132), (70, 40, 24), (110, 130, 90), (200, 190, 170), (180, 140, 80)),
    'yasmin': ((222, 182, 144), (30, 22, 18), (170, 60, 110), (240, 230, 210), (226, 184, 72)),
    'hollis': ((230, 196, 168), (150, 110, 70), (90, 70, 50), (60, 50, 44), (200, 180, 120)),
    'fumi': ((242, 214, 190), (30, 28, 36), (70, 90, 110), (50, 48, 56), (190, 200, 210)),
    # カジノの係(2026-11-21): 赤と黒の制服に金の飾り
    'vivienne': ((238, 206, 180), (196, 150, 70), (150, 30, 40), (36, 32, 40), (232, 196, 80)),
    'lucien': ((226, 190, 160), (40, 34, 36), (40, 36, 44), (30, 28, 34), (190, 40, 50)),
    'renard': ((224, 186, 150), (180, 90, 40), (150, 30, 40), (36, 32, 40), (232, 196, 80)),
    'marco': ((190, 146, 110), (30, 26, 24), (36, 34, 42), (28, 26, 32), (200, 40, 50)),
    'gaston': ((214, 176, 144), (90, 70, 56), (36, 34, 42), (28, 26, 32), (200, 40, 50)),
    'odette': ((240, 210, 186), (60, 30, 30), (150, 30, 40), (36, 32, 40), (232, 196, 80)),
    'basil': ((200, 160, 124), (170, 170, 176), (36, 34, 42), (28, 26, 32), (232, 196, 80)),
    'harold': ((226, 190, 160), (120, 90, 60), (40, 70, 110), (60, 56, 50), (220, 190, 90)),
    'fenna': ((236, 204, 176), (190, 120, 60), (60, 110, 80), (70, 60, 44), (230, 200, 120)),
    'karim': ((180, 130, 90), (30, 24, 20), (190, 150, 70), (220, 205, 180), (200, 60, 50)),
    'leif': ((228, 196, 170), (220, 190, 130), (60, 90, 130), (70, 64, 60), (200, 210, 220)),
    'ylva': ((236, 210, 190), (240, 230, 200), (120, 60, 70), (60, 56, 60), (220, 200, 140)),
    'akiho': ((240, 212, 188), (40, 34, 40), (140, 60, 90), (50, 44, 56), (210, 180, 220)),
    'salma': ((200, 154, 112), (50, 34, 24), (70, 140, 110), (220, 210, 190), (240, 240, 230)),
    'omar': ((180, 130, 92), (40, 30, 22), (90, 70, 140), (210, 200, 180), (226, 184, 72)),
    'hakim': ((174, 126, 90), (200, 196, 186), (60, 50, 80), (120, 100, 80), (150, 120, 200)),
    'rashid': ((150, 104, 70), (28, 22, 18), (120, 90, 60), (70, 56, 44), (200, 120, 60)),
    'fatima': ((208, 162, 120), (44, 30, 22), (200, 140, 60), (230, 220, 200), (170, 60, 50)),
    'rahim': ((168, 118, 80), (40, 30, 24), (220, 210, 190), (110, 80, 56), (30, 60, 120)),
    'dalia': ((214, 170, 130), (60, 36, 24), (190, 110, 60), (230, 220, 200), (226, 184, 72)),
    'basim': ((150, 106, 74), (30, 24, 20), (110, 80, 56), (60, 48, 40), (200, 120, 60)),
    'nasra': ((222, 186, 150), (240, 240, 236), (200, 200, 196), (170, 160, 150), (120, 170, 200)),
    'kamal': ((190, 140, 100), (50, 36, 26), (140, 150, 170), (220, 214, 200), (240, 240, 236)),
    'idris': ((158, 110, 76), (36, 28, 22), (100, 86, 70), (66, 54, 44), (200, 120, 60)),
    'zayd': ((196, 150, 110), (90, 64, 40), (120, 80, 50), (200, 180, 140), (240, 230, 200)),
    'hala': ((206, 160, 118), (40, 28, 22), (160, 70, 50), (220, 200, 170), (226, 184, 72)),
    'faris': ((160, 112, 78), (34, 26, 20), (140, 90, 60), (80, 60, 46), (200, 120, 60)),
    'moussa': ((150, 104, 72), (30, 24, 20), (200, 150, 100), (160, 120, 80), (230, 220, 200)),
    'rania': ((200, 150, 108), (40, 30, 24), (210, 120, 60), (220, 200, 170), (120, 60, 40)),
    'yusuf': ((176, 128, 90), (130, 126, 120), (170, 140, 90), (110, 90, 60), (90, 130, 60)),
    'mina': ((210, 166, 126), (56, 38, 26), (110, 140, 80), (220, 210, 190), (200, 150, 60)),
    'aziz': ((140, 98, 68), (200, 196, 190), (30, 40, 70), (40, 40, 50), (30, 60, 130)),
    'nadim': ((158, 112, 78), (30, 26, 22), (40, 50, 90), (60, 56, 60), (200, 170, 90)),
    'farah': ((214, 170, 128), (46, 32, 24), (90, 150, 170), (230, 220, 200), (240, 240, 236)),
    'sami': ((188, 138, 98), (40, 30, 22), (160, 150, 120), (110, 100, 80), (90, 150, 170)),
    'orhan': ((206, 164, 124), (120, 90, 60), (150, 130, 90), (110, 90, 64), (200, 170, 90)),
    'tamar': ((214, 172, 134), (70, 46, 30), (130, 110, 80), (160, 140, 100), (226, 184, 72)),
})


def npc(skin):
    skin_c, hair_c, coat_c, leg_c, trim_c = NPC_SKINS[skin]
    m = Model()
    SKIN, HAIR, COAT, LEG, TRIM, EYE = 0, 1, 2, 3, 4, 5
    mats = {SKIN: ('flesh', skin_c), HAIR: ('fur', hair_c), COAT: ('cloth', coat_c), LEG: ('cloth', leg_c),
            TRIM: ('gold' if skin == 'garou' else 'leather', trim_c), EYE: ('void', (40, 40, 60))}
    body = m.part(m.root, (0, 12, 0), name='body')
    m.box(body, COAT, -4, -12, -2, 8, 12, 4)
    m.box(body, TRIM, -4.2, -1.5, -2.2, 8.4, 1.5, 4.4)  # 帯
    head = m.part(body, (0, -12, 0), name='head')
    m.box(head, SKIN, -4, -8, -4, 8, 8, 8)
    m.box(head, HAIR, -4.3, -8.5, -4.3, 8.6, 3, 8.6)
    m.box(head, HAIR, -4.3, -5.5, 0.5, 8.6, 5, 3.8)  # 後ろ髪
    if skin == 'garou':
        m.box(head, HAIR, -3, -2.2, -4.4, 6, 2.6, 1)  # ひげ
    for sx in (-1, 1):
        m.box(head, EYE, sx * 1.8 - 0.6, -4.5, -4.15, 1.2, 1.2, 0.2)
    for name, sx in (('arm_l', 1), ('arm_r', -1)):
        a = m.part(body, (sx * 5.5, -11, 0), name=name)
        m.box(a, COAT, -1.5, -1, -1.5, 3, 9, 3)
        m.box(a, SKIN, -1.4, 8, -1.4, 2.8, 3, 2.8)
    for name, sx in (('leg_l', 1), ('leg_r', -1)):
        g = m.part(m.root, (sx * 2, 12, 0), name=name)
        m.box(g, LEG, -2, 0, -2, 4, 12, 4)
    return m, mats, 14.0


def npc_anims():
    idle = sample(3.0, lambda t: Pose().p('body', y=0.25 * S(t, 3.0)).r('head', y=10 * S(t, 6.0), x=3 * S(t, 3.0)).r('arm_l', z=-2 - 2 * S(t, 3.0)).r('arm_r', z=2 + 2 * S(t, 3.0)))

    def walk(t):
        a = 30 * S(t, 0.9)
        return Pose().r('leg_l', x=a).r('leg_r', x=-a).r('arm_l', x=-a * 0.7).r('arm_r', x=a * 0.7).p('body', y=0.4 * abs(S(t, 0.9)))

    def talk(t):  # 話す: 右手で身ぶり、頭が少し動く
        return (Pose().r('arm_r', x=-35 - 15 * S(t, 1.2), z=10 + 8 * S(t, 0.8)).r('head', x=4 * S(t, 0.6), y=6 * S(t, 2.4))
                .r('arm_l', z=-4).p('body', y=0.2 * S(t, 1.2)))

    def wave(t):
        up = kp(t, [(0, 0.0), (0.2, 1.0), (1.0, 1.0), (1.2, 0.0)])
        return Pose().r('arm_r', x=-150 * up, z=20 * up + 20 * up * S(t, 0.4)).r('head', x=-6 * up)

    a = {'idle': idle, 'walk': sample(0.9, walk), 'talk': sample(2.4, talk), 'wave': sample(1.2, wave, loop=False)}
    def collapse(pose, k, dead):
        # 膝から崩れて座り込む(脚は 1 本の骨なので後ろへ畳む)。頭と腕が垂れる
        c = sm(k)
        return (pose.r('leg_l', x=88 * c).r('leg_r', x=88 * c).p('body', y=-10 * c).p('leg_l', y=-10 * c).p('leg_r', y=-10 * c)
                .r('body', x=10 * c + 12 * dead).r('head', x=20 * c + 15 * dead).r('arm_l', x=-10 * c, z=-4 * c).r('arm_r', x=-10 * c, z=4 * c))

    a['death'] = reactions(collapse=collapse)['death']
    return a


# ================================================================== ボス: 風穴の番人(石の巨人。胸に風の核)
def warden():
    """風穴の番人(石の巨人。胸に風の核)。人型の骨組み: 骨盤 → 大腿 → 下腿 → 足、腰 → 胴 → 頭、肩 → 上腕 → 前腕 → 拳。
    重さを見せる体つき: 上半身と前腕・拳が大きく、脚は太く短め。絵はバニラと同じ質感。
    ファンタジーの姿(依頼者の決定 2026-11-14 案 A。地域の主題「風穴から漏れる歪んだ願い」): 岩の関節(首・腰・肩・肘・手首・膝)が離れて
    宙に浮き、間を光る風の紋(細い光の柱と輪)がつなぐ。継ぎ目の周りに小さな岩の欠片が浮く。骨の位置は変えず、岩の箱を縮めて隙間を作る
    (歩きの逆運動学は骨の位置で解くので、足の滑りは変わらない)。借りた考え(形・名前は写さない): モンスターハンターの風をまとう古龍は、
    体の周りの風を見て間合いを測らせる → 光る継ぎ目を遠目で分かる太さにし、胸の核(弱点)と同じ色にして、風の体だと一目で分かるようにする。"""
    m = Model()
    STONE, MOSS, CORE, RUNE, DARK = range(5)
    mats = {STONE: ('stone', (128, 126, 118)), MOSS: ('moss', (88, 112, 74)), CORE: ('glow', (120, 220, 235)),
            RUNE: ('glow', (130, 235, 250)), DARK: ('stone', (70, 70, 72))}
    def link(bone, y0, h, w=2):
        """継ぎ目の光る風の紋: 真ん中の光の柱と、上下の光の輪(四隅の光る粒)。"""
        m.box(bone, RUNE, -w / 2, y0, -w / 2, w, h, w)
        for (dx, dz) in ((1, 1), (-1, 1), (1, -1), (-1, -1)):
            m.box(bone, CORE, -0.5, -0.5, -0.5, 1, 1, 1, off=(dx * (w / 2 + 1.5), y0 + h / 2, dz * (w / 2 + 1.5)))

    def chips(bone, y, r, n, seed):
        """継ぎ目の周りに浮く小さな岩の欠片。"""
        for k in range(n):
            a = (k + seed * 0.37) * 2 * math.pi / n
            m.box(bone, STONE if k % 2 else DARK, -1, -1, -1, 2, 2, 2, off=(r * math.cos(a), y + (k % 3 - 1) * 0.8, r * math.sin(a)),
                  rot=(0.4 * k, 0.7 * k, 0.3))

    body = m.part(m.root, (0, 0.3, 0), name='body')             # 骨盤
    m.box(body, DARK, -6.5, -3.5, -5, 13, 5.5, 10)
    link(body, -7.6, 4.2, 3)                                     # 腰の継ぎ目
    chips(body, -5.8, 8.5, 4, 1)
    feet = {}
    for s, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 5.5, 0, 0), (rad(-14), 0, 0), name='thigh_' + s)
        m.box(th, STONE, -3.5, -1.5, -3.5, 7, 11, 7)
        link(th, 9.5, 3.5)                                       # 膝の継ぎ目
        sh = m.part(th, (0, 11.5, 0), (rad(28), 0, 0), name='shin_' + s)
        m.box(sh, STONE, -3, 1.5, -3, 6, 7.5, 6)
        m.box(sh, DARK, -3.5, 0.5, -4, 7, 4, 2)                  # 膝当て
        link(sh, 9.0, 1.4)                                       # 足首の継ぎ目
        ft = m.part(sh, (0, 10.0, 0), (rad(-14), 0, 0), name='foot_' + s)
        m.box(ft, DARK, -4, -0.6, -5.6, 8, 3.4, 10)
        feet[s] = ft
    torso = m.part(body, (0, -4.3, 0), name='torso')            # 腰から上
    m.box(torso, STONE, -10, -18, -6, 20, 15, 12)
    m.box(torso, MOSS, -10.5, -19, -6.5, 21, 3, 13)             # 肩の苔
    core = m.part(torso, (0, -10, -6), name='core')
    m.box(core, CORE, -3, -3, -1.5, 6, 6, 2)
    head = m.part(torso, (0, -18, -2), name='head')
    m.box(head, STONE, -5, -10.5, -5, 10, 8, 9)
    m.box(head, DARK, -5.5, -5.5, -5.5, 11, 2, 2)
    link(head, -2.6, 3.6, 3)                                     # 首の継ぎ目(頭は胴の上に浮く)
    chips(head, -1.5, 7, 3, 2)
    fists = {}
    for s, sx in (('l', 1), ('r', -1)):
        a = m.part(torso, (sx * 13, -15, 0), name='arm_' + s)
        m.box(a, MOSS, -4, -6, -4, 8, 3, 8)                      # 肩の岩(上に浮く)
        link(a, -3, 3.2)                                         # 肩の継ぎ目
        m.box(a, STONE, -3.5, 0.2, -3.5, 7, 7.3, 7)
        link(a, 7.5, 1.8)                                        # 肘の継ぎ目
        chips(a, 8.5, 6, 3, 3 if sx > 0 else 4)
        fa = m.part(a, (0, 9, 0), (rad(-12), 0, 0), name='forearm_' + s)
        m.box(fa, STONE, -4, 0.5, -4, 8, 5.5, 8)
        link(fa, 6.0, 1.4)                                       # 手首の継ぎ目
        fist = m.part(fa, (0, 5, 0), name='fist_' + s)
        m.box(fist, DARK, -4.5, 2.4, -4.5, 9, 8, 9)
        fists[s] = fist
    decals = [
        (RUNE, head, -3.5, -8.0, -5.2, 2, 1, 0.4), (RUNE, head, 1.5, -8.0, -5.2, 2, 1, 0.4),   # 目
        (MOSS, head, -5, -10.7, -5, 10, 0.4, 9),
        (RUNE, torso, -4, -14.5, -6.2, 8, 1, 0.4), (RUNE, torso, -4, -6.5, -6.2, 8, 1, 0.4),   # 核の上下の紋
        (DARK, torso, -10, -6, -6.2, 20, 1, 0.4), (DARK, torso, -10, -6, 5.8, 20, 1, 0.4),     # 胴の継ぎ目
        (RUNE, fists['l'], 4.3, 5, -3, 0.4, 3, 6), (RUNE, fists['r'], -4.7, 5, -3, 0.4, 3, 6),
        (MOSS, feet['l'], -4, -0.8, -3, 8, 0.4, 5), (MOSS, feet['r'], -4, -0.8, -3, 8, 0.4, 5),
    ]
    upright(m)                                                     # 人型は真っ直ぐ立つ(依頼者の指示 2026-11-19)
    return m, mats, 18.0, decals


def warden_anims():
    """風穴の番人の動き。重い体の歩き: 回転は遅く、足が着くたびに腰が大きく沈み、ゆっくり持ち上がる。上体は支える足の側へ大きく寄り、
    腕は脚と逆に遅れて振れる。歩きの数値は人の歩き(接地 6 割・体は片足で立つ時に一番高い)を、脚の長さ 1.5 ブロックへ相似で伸ばした値。"""
    mob = 'gale_warden'
    bp = Biped(Skel(warden()[0]), heel=3.6, ball=4.2)

    def arms(pose, swing=0.0, bend=0.0, out=3.0):
        pose.r('arm_l', x=-swing, z=-out).r('forearm_l', x=-bend).r('arm_r', x=swing, z=out).r('forearm_r', x=-bend)
        return pose

    def stand(pose, dy=0.0, df=0.0, lean=0.0, yaw=0.0, feet=None, lat=0.0):
        pose.p('body', x=lat, y=dy, z=-df).r('body', y=yaw).r('torso', x=lean)
        bp.place(pose, feet, yaw=yaw, lat=lat)
        return pose

    def idle(t):
        br = S(t, 3.0)
        pose = stand(Pose(), dy=-0.6 + 0.4 * br, lean=1.5 * br)
        arms(pose, swing=2 * br, bend=4, out=3 + 2 * br)
        return pose.r('head', x=3 * br, y=6 * S(t, 6.0)).s('core', 1 + 0.06 * S(t, 1.0))

    # 歩き: 1.7 ブロック/秒。周期 1.2 秒・歩幅 32.6px・接地率 0.64
    WL, WS, WD = 1.2, 32.6, 0.64
    def walk_extra(pose, p, yw):
        arms(pose, swing=13 * math.cos(2 * math.pi * (p - 0.06)), bend=8 + 4 * math.cos(2 * math.pi * (p - 0.15)))
        pose.r('head', y=yw * 0.6, x=2 * math.cos(4 * math.pi * (p - 0.12))).s('core', 1 + 0.05 * math.cos(4 * math.pi * p))
    walk = bp.gait(WL, WS, WD, lambda p: dict(dy=-2.0 + 1.3 * math.cos(4 * math.pi * (p - WD / 2)) - 0.5 * math.cos(8 * math.pi * (p - 0.03)), lean=5),
                   lift=3.4, strike=12, toe_off=30, yaw=7, roll=3, sway=1.6, extra=walk_extra)

    # 速歩き(小走り): 3.0 ブロック/秒(第二形態)。周期 0.95 秒・歩幅 45.6px・接地率 0.46
    RL, RS, RD = 0.95, 45.6, 0.46
    def jog_extra(pose, p, yw):
        arms(pose, swing=22 * math.cos(2 * math.pi * (p - 0.05)), bend=30)
        pose.r('head', y=yw * 0.6, x=-4).s('core', 1.1 + 0.08 * math.cos(4 * math.pi * p))
    jog = bp.gait(RL, RS, RD, lambda p: dict(dy=-3.4 - 1.2 * math.cos(4 * math.pi * (p - RD / 2)), lean=11),
                  lift=5.0, strike=4, toe_off=38, yaw=9, roll=3, sway=1.0, extra=jog_extra)

    # 突進の走り: 12 ブロック/秒。周期 0.6 秒・歩幅 115px・接地率 0.18(大きく跳ぶ歩幅)
    CL, CS, CD = 0.6, 115.2, 0.18
    def run_extra(pose, p, yw):
        arms(pose, swing=10 * math.cos(2 * math.pi * p), bend=40)
        pose.r('arm_l', x=35).r('arm_r', x=35).r('head', y=yw * 0.6, x=-18).s('core', 1.2)
    run = bp.gait(CL, CS, CD, lambda p: dict(dy=-4.2 - 1.5 * math.cos(4 * math.pi * (p - CD / 2)), lean=26),
                  lift=7.0, strike=0, toe_off=45, yaw=10, roll=2, sway=0.6, extra=run_extra)

    def ph(t, mv):
        return phase(t, mob, mv)

    def slam(t):  # 両腕を振り上げ、膝を使って正面へ叩きつける
        p, k = ph(t, 'slam')
        if p == 'wind': up, dn = sm(k), 0.0
        elif p == 'act': up, dn = 1 - sm(min(1, k * 2)), sm(min(1, k * 2))
        else: up, dn = 0.0, 1 - sm(k)
        pose = stand(Pose(), dy=-1.0 + 1.2 * up - 4.5 * dn, df=-1.0 * up + 2.5 * dn, lean=-10 * up + 24 * dn)
        arms(pose, bend=10 * up + 6 * dn)
        return pose.r('arm_l', x=-160 * up - 42 * dn).r('arm_r', x=-160 * up - 42 * dn).r('head', x=-12 * up + 8 * dn)

    def sweep(t):  # 右腕を引いて、横へ大きく薙ぐ
        p, k = ph(t, 'sweep')
        if p == 'wind': tw, arm = 50 * sm(k), sm(k)
        elif p == 'act': tw, arm = 50 - 110 * sm(k), 1.0
        else: tw, arm = -60 * (1 - sm(k)), 1 - sm(k)
        pose = stand(Pose(), dy=-2.2 * arm, lean=6 * arm, yaw=tw * 0.25)
        pose.r('torso', y=tw * 0.75)
        arms(pose, bend=6)
        return pose.r('arm_r', x=-60 * arm, z=62 * arm).r('forearm_r', x=-10 * arm).r('arm_l', z=-12 * arm)

    def stomp(t):  # 右足を高く上げて、地面を踏み鳴らす
        p, k = ph(t, 'stomp')
        a0 = bp.ankle0['r']
        if p == 'wind': up, dn = sm(k), 0.0
        elif p == 'act': up, dn = 1 - sm(min(1, k * 3)), sm(min(1, k * 3))
        else: up, dn = 0.0, 1 - sm(k)
        feet = {'r': ((a0[0] + 3.0 * up + 2.0 * dn, a0[1] + 10.0 * up), -12 * up)}
        pose = stand(Pose(), dy=-0.8 * up - 3.2 * dn, df=1.0 * dn, lean=-6 * up + 9 * dn, feet=feet, lat=2.2 * up)
        arms(pose, bend=10, out=3 + 26 * up)
        return pose.r('torso', z=-5 * up).r('head', x=6 * dn)

    def gale_shot(t):  # 核を光らせ、右手を突き出して風弾を 3 発
        p, k = ph(t, 'gale_shot')
        if p == 'wind': c, push = sm(k), 0.0
        elif p == 'act': c, push = 1.0, abs(S(t, 0.3))
        else: c, push = 1 - sm(k), 0.0
        pose = stand(Pose(), dy=-1.2 * c, df=-0.8 * c + 1.2 * push, lean=3 * c)
        pose.r('torso', y=14 * c)
        arms(pose, bend=6)
        return pose.s('core', 1 + 0.35 * c).r('arm_r', x=-84 * c - 8 * push).r('forearm_r', x=-18 * c + 16 * push)

    def charge(t):  # 身を低くして突進。終わりはよろけて膝をつく(隙)
        p, k = ph(t, 'charge')
        if p == 'wind':
            c = sm(k)
            a0 = bp.ankle0['r']
            pose = stand(Pose(), dy=-3.5 * c, df=-1.5 * c, lean=24 * c, feet={'r': ((a0[0] - 6.0 * c, a0[1] + 1.5 * c), 24 * c)})
            arms(pose, bend=40 * c)
            return pose.r('arm_l', x=35 * c).r('arm_r', x=35 * c).r('head', x=-16 * c)
        if p == 'act':
            return run(t)
        kn = math.sin(math.pi * min(1, k * 1.4)) if k < 0.72 else 0.0
        a0 = bp.ankle0['r']
        pose = stand(Pose(), dy=-3.4 * (1 - k) - 5.0 * kn, df=2.0 * kn, lean=24 * (1 - sm(k)) + 10 * kn, feet={'r': ((a0[0] - 5.0 * kn, a0[1] + 2.4 * kn), 40 * kn)})
        arms(pose, bend=20 * (1 - k) + 20 * kn)
        return pose.r('arm_l', x=-25 * kn).r('head', x=14 * kn)

    def tornado(t):  # 腕を回して竜巻を呼ぶ
        p, k = ph(t, 'tornado')
        up = 1.0 if p == 'act' else (sm(k) if p == 'wind' else 1 - sm(k))
        pose = stand(Pose(), dy=-1.5 * up, lean=-6 * up)
        arms(pose, bend=20 * up)
        return (pose.r('arm_l', x=-120 * up, y=40 * S(t, 0.6) * up).r('arm_r', x=-120 * up, y=-40 * S(t, 0.6) * up)
                .r('torso', y=6 * S(t, 0.6) * up).s('core', 1 + 0.3 * up).r('head', x=-20 * up))

    def guard(t):  # 膝を落とし、両腕を胸の前で組んで核を隠す
        p, k = ph(t, 'guard')
        up = 1.0 if p == 'act' else (sm(k) if p == 'wind' else 1 - sm(k))
        pose = stand(Pose(), dy=-3.0 * up, lean=8 * up)
        arms(pose, bend=55 * up)
        return pose.r('arm_l', x=-62 * up, y=-42 * up).r('arm_r', x=-62 * up, y=42 * up).s('core', 1 - 0.5 * up).r('head', x=8 * up)

    def storm(t):  # 長い溜め(核が膨らむ)→ 周りへ嵐を放つ
        p, k = ph(t, 'storm')
        if p == 'wind':
            c = sm(k)
            qv = 1 + 0.04 * S(t, 0.15)
            pose = stand(Pose(), dy=-4.0 * c, lean=14 * c)
            arms(pose, bend=50 * c)
            return pose.s('core', (1 + 0.8 * k) * qv).r('arm_l', x=-30 * c, z=-40 * c).r('arm_r', x=-30 * c, z=40 * c).r('head', x=10 * c)
        if p == 'act':
            c = sm(min(1, k * 2.5))
            pose = stand(Pose(), dy=-4.0 + 5.0 * c, lean=14 - 26 * c)
            arms(pose, bend=50 - 50 * c)
            return pose.s('core', 1.9).r('arm_l', x=-30 + 30 * c, z=-40 - 62 * c).r('arm_r', x=-30 + 30 * c, z=40 + 62 * c).r('head', x=10 - 40 * c)
        r = 1 - sm(k)
        pose = stand(Pose(), dy=1.0 * r - 2.5 * math.sin(math.pi * k), lean=-12 * r + 14 * math.sin(math.pi * k))
        arms(pose, bend=10 * math.sin(math.pi * k))
        return pose.s('core', 1 + 0.9 * r).r('arm_l', z=-102 * r).r('arm_r', z=102 * r).r('head', x=-30 * r)

    def roar(t):  # 形態変化: 足を踏ん張り、胸を張って吠える
        p, k = ph(t, 'roar')
        up = 1.0 if p == 'act' else (sm(k) if p == 'wind' else 1 - sm(k))
        pose = stand(Pose(), dy=-2.0 * up, lean=-12 * up)
        arms(pose, bend=35 * up)
        return (pose.r('head', x=-32 * up).r('arm_l', z=-64 * up, x=-20 * up).r('arm_r', z=64 * up, x=-20 * up)
                .s('core', 1 + 0.5 * up + 0.1 * S(t, 0.2)).p('torso', x=0.3 * S(t, 0.08) * up))

    def hold(pose, k):
        pose.p('body', y=-1.5 * k)
        bp.place(pose)
        arms(pose, bend=12 * k, out=3 + 8 * k)

    fns = dict(slam=slam, sweep=sweep, stomp=stomp, gale_shot=gale_shot, charge=charge, tornado=tornado, guard=guard, storm=storm, roar=roar)
    a = {'idle': sample(6.0, idle), 'walk': sample(WL, walk, step=WL / 24), 'jog': sample(RL, jog, step=RL / 24), 'run': sample(CL, run, step=CL / 24)}
    for mv, fn in fns.items(): a[mv] = sample(length(mob, mv), fn, step=0.025 if mv == 'charge' else 0.05, loop=False)
    def collapse(pose, k, dead):
        # 片膝をつく: 右の膝が地面に落ち、左足は前で踏ん張る。上体は前へ傾き、重い腕が垂れる。胸の核の光が弱まる(息絶えると消える)
        c = sm(k)
        pose.p('body', y=-9.6 * c, z=-1.5 * c).r('torso', x=14 * c + 16 * dead)
        xl, xr = bp.ankle0['l'][0], bp.ankle0['r'][0]
        feet = {'l': (bp.ankle(xl + 5.0 * c, 0.0), 0.0), 'r': (bp.ankle(xr - 9.0 * c, 62 * c), 62 * c)}
        bp.place(pose, feet)
        arms(pose, swing=0.0, bend=10 * c, out=3 + 4 * c)
        pose.r('arm_l', x=-10 * c - 8 * dead).r('arm_r', x=-22 * c - 8 * dead)
        return pose.r('head', x=18 * c + 14 * dead).s('core', 1 - 0.45 * c - 0.5 * dead)

    a.update(reactions(hold=hold, collapse=collapse))
    gaits = [gait_entry('walk', WL, WS, 0.0), gait_entry('jog', RL, RS, 2.5), gait_entry('run', CL, CS, 6.0)]
    checks = {'walk': (walk, WL, WS), 'jog': (jog, RL, RS), 'run': (run, CL, CS)}
    pts = {}
    for s_ in ('l', 'r'):
        pts['heel_' + s_] = ('foot_' + s_, (0, -bp.ah, 3.6))
        pts['ball_' + s_] = ('foot_' + s_, (0, -bp.ah, -4.2))
    return a, gaits, checks, pts


# ================================================================== エルダ大森林(P4。Lv10〜20)
# 雑魚 6 = 苔狼・角鹿・棘蜘蛛・胞子の茸人・迷い火・虚ろ人、精鋭 2 = 若木の番兵・女王蜘蛛(依頼者の決定 2026-11-13: 案 A)。
# 調べたこと(実物の体と歩き方。2026-11 に Web で調査):
# - 鹿(アカシカ・ニホンジカ): 肩の高さ 0.9〜1.2m。脚は細く長く、前脚の前腕と後ろ脚の中足は縦にまっすぐ。首は長く斜め上へ立て、頭は小さく鼻面が長い。
#   常歩は 4 拍、速歩は対角の 2 拍、速い時は交叉襲歩と跳ね(後ろ脚をそろえて蹴る)。角は雄だけで、主の幹から前と上へ枝(尖)が出る。
#   威嚇は頭を下げて角を前へ向け、突き上げる。驚くと前足で地面を打つ。
# - 蜘蛛: 脚は 8 本、交互の 4 本ずつ(左 1・右 2・左 3・右 4 と、その逆)で支える(交互四脚歩行)。遊脚の間に体は少し沈む。
#   脚は付け根(基節)で水平に振り、腿節を上げて膝(腿節と脛節の間)を体より高く保ち、脛節から先を地面へ下ろす。前の 2 対は前へ、後ろの 2 対は後ろへ張る。
#   跳びかかる時と威嚇は前の脚を上げて頭胸部を起こす。糸は腹の先の糸疣から出す。
# - キノコ: 傘の裏のひだから胞子を落とす。傘は熟すと開いて平たくなる → 茸人は傘を揺すって胞子を撒く。
# - 狐火・鬼火: 地面から少し浮いた青白い炎の玉。ゆらゆらと揺れ、近づくと離れる。


def ground_quad(m, body, hind, sole=0.6):
    """四つ足の休めの姿勢で、後ろ足を前足と同じ高さにそろえ(大腿の付け根を上下)、体を下ろして 4 本の足の箱の底を地面(y=24)に着ける。
    sole: 足の骨の付け根から、足の箱の底までの長さ(px)。"""
    for _ in range(3):
        P, _ = Skel(m).fk()
        d = P['paw_hl'][1] - P['paw_fl'][1]
        for th in hind: th.off = (th.off[0], th.off[1] + d, th.off[2])
        P, _ = Skel(m).fk()
        body.off = (body.off[0], body.off[1] + P['paw_fl'][1] - sole, body.off[2])


def ground_biped(m, body, ah):
    """二足の休めの姿勢で、足首の高さを ah にする(足の箱の底を地面に着ける)。"""
    for _ in range(2):
        P, _ = Skel(m).fk()
        body.off = (body.off[0], body.off[1] + P['foot_l'][1] - ah, body.off[2])


def deer(ibex=False):
    """角鹿。鹿の体つき: 脚が細く長い・胴は深く短め・首は長く斜め上・頭は小さく鼻面が長い・枝分かれした大きな角・短い白い尾。
    骨は狼と同じ約束(Quad)。前脚の前腕と後ろ脚の中足はほぼ縦。蹄は小さい。角には森の苔が付く。"""
    m = Model()
    FUR, PALE, DARK, HOOF, NOSE, EYE, ANTLER, MOSS, WHITE = range(9)
    mats = {FUR: ('fur', (146, 102, 62)), PALE: ('fur', (214, 192, 154)), DARK: ('fur', (96, 66, 40)), HOOF: ('bone', (56, 46, 40)),
            NOSE: ('flat', (30, 26, 24)), EYE: ('flat', (22, 18, 16)), ANTLER: ('bone', (214, 198, 160)), MOSS: ('moss', (88, 130, 50)),
            WHITE: ('fur', (238, 232, 220))}
    ICE, ICE_DK, GLOW, BEARD = 9, 10, 11, 12
    if ibex:
        # 氷角の岩羊(グラシエ): 灰褐色の冬毛、胸と脚の前は濃く、腹は白い。角は氷の柱に置き換わる
        mats.update({FUR: ('fur', (146, 132, 112)), PALE: ('fur', (220, 212, 196)), DARK: ('fur', (78, 66, 56)), HOOF: ('bone', (48, 42, 40)),
                     ICE: ('crystal', (176, 226, 250)), ICE_DK: ('crystal', (104, 162, 218)), GLOW: ('glow', (150, 236, 255)), BEARD: ('fur', (96, 84, 72))})
    body = m.part(m.root, (0, 6.0, 0), name='body')
    chest = m.part(body, (0, 0, 0), name='chest')
    loin = m.part(body, (0, 0, 0), name='loin')
    m.box(chest, FUR, -3, -4, -9, 6, 8, 10)
    m.box(loin, FUR, -3, -3.5, 1, 6, 7, 9)
    hind = []
    for s, sx in (('l', 1), ('r', -1)):
        sc = m.part(chest, (sx * 2.5, -2.0, -6.0), (rad(-30), 0, 0), name='scapula_f' + s)
        m.box(sc, FUR, -0.4 if sx > 0 else -0.6, -1, -1.5, 1, 6, 3)
        arm = m.part(sc, (-sx * 0.5, 5.0, 0), (rad(70), 0, 0), name='arm_f' + s)
        m.box(arm, FUR, -1, -0.5, -1, 2, 5, 2)
        fa = m.part(arm, (0, 5.0, 0), (rad(-40), 0, 0), name='forearm_f' + s)
        m.box(fa, FUR, -0.5, -0.2, -0.5, 1, 7, 1)
        pa = m.part(fa, (0, 7.0, 0), (rad(10), 0, 0), name='pastern_f' + s)
        m.box(pa, PALE, -0.5, -0.2, -0.5, 1, 4, 1)
        paw = m.part(pa, (0, 3.6, 0), (rad(-10), 0, 0), name='paw_f' + s)
        m.box(paw, HOOF, -0.5, -0.4, -1.5, 1, 1, 2)
        th = m.part(loin, (sx * 2.0, 0.5, 7.5), (rad(-25), 0, 0), name='thigh_h' + s)
        m.box(th, FUR, -1.5, -1, -2, 3, 7, 4)
        sh = m.part(th, (0, 6.5, 0), (rad(70), 0, 0), name='shin_h' + s)
        m.box(sh, FUR, -1, -0.2, -1, 2, 7, 2)
        hk = m.part(sh, (0, 6.8, 0), (rad(-50), 0, 0), name='hock_h' + s)
        m.box(hk, PALE, -0.5, -0.3, -0.5, 1, 6, 1)
        paw = m.part(hk, (0, 6.0, 0), (rad(5), 0, 0), name='paw_h' + s)
        m.box(paw, HOOF, -0.5, -0.4, -1.5, 1, 1, 2)
        hind.append(th)
    neck = m.part(chest, (0, -2.5, -8.0), (rad(-52), 0, 0), name='neck')
    m.box(neck, FUR, -1.5, -1.5, -7, 3, 3, 8)
    m.box(neck, PALE, -1.5, 0.5, -6, 3, 1, 5)                    # 喉の明るい毛
    head = m.part(neck, (0, -0.2, -6.2), (rad(66), 0, 0), name='head')
    m.box(head, FUR, -2, -2, -4.5, 4, 4, 5)
    m.box(head, FUR, -1.5, -1, -7.5, 3, 3, 3)                    # 鼻面
    jaw = m.part(head, (0, 1.6, -4.2), name='jaw')
    m.box(jaw, PALE, -1, 0, -3.3, 2, 1, 4)
    ears = {}
    for sx in (-1, 1):
        ear = m.part(head, (sx * 2.0, -1.6, -0.5), (0, sx * 0.3, -sx * 0.45), name='ear_' + ('l' if sx > 0 else 'r'))
        m.box(ear, FUR, 0 if sx > 0 else -3, -0.5, -0.5, 3, 1, 2)
        ears[sx] = ear
    antlers = {}
    if ibex:
        # 角: 頭の上から後ろへ大きく弧を描く氷の柱(前の面に節の畝が並ぶ。根元は角質、先へ行くほど氷)。顎の下の長い髭に氷柱
        for sx in (-1, 1):
            seg = m.part(head, (sx * 1.0, -2.2, -1.8), (rad(-48), 0, -sx * rad(10)), name='antler_' + ('l' if sx > 0 else 'r'))
            antlers[sx] = seg
            w = 2.2
            for i in range(7):
                mat = DARK if i < 2 else ICE_DK if i < 4 else ICE
                m.box(seg, mat, -w / 2, -3.0, -w / 2, w, 3.0, w)
                m.box(seg, ICE if i >= 2 else PALE, -w / 2 - 0.15, -2.4, -w / 2 - 0.3, w + 0.3, 0.6, 0.6)   # 前の面の節の畝
                if i in (3, 5): m.box(seg, GLOW, -0.25, -2.6, -0.25, 0.5, 2.2, 0.5)
                seg = m.part(seg, (0, -3.0, 0), (rad(-13 - i * 1.5), 0, -sx * rad(3)))   # 弧は半円より少し小さく(先は背の上で後ろを向く)
                w *= 0.86
            m.box(seg, ICE, -w / 2, -2.0, -w / 2, w, 2.0, w)
        m.box(jaw, BEARD, -0.8, 0.6, -2.6, 1.6, 2.6, 2.0)                  # 顎の髭
        for x in (-0.5, 0.5):
            ic = m.part(jaw, (x, 3.2, -1.6), (0, 0, 0))
            m.box(ic, ICE, -0.3, 0, -0.3, 0.6, 1.6, 0.6)
        # 背の霜の殻(肩から腰へ、氷の板が鱗のように重なる)
        for i, z in enumerate((-8.0, -5.5, -3.0)):
            pl = m.part(chest, (0, -4.2, z), (rad(-12), 0, 0))
            m.box(pl, ICE_DK if i % 2 else ICE, -2.4, -1.0, -1.2, 4.8, 1.2, 2.6)
        for z in (2.0, 4.6, 7.2):
            pl = m.part(loin, (0, -3.7, z), (rad(-10), 0, 0))
            m.box(pl, ICE, -2.2, -1.0, -1.2, 4.4, 1.1, 2.4)
    for sx in ((-1, 1) if not ibex else ()):
        an = m.part(head, (sx * 1.2, -2.0, -1.5), (rad(-18), 0, -sx * rad(22)), name='antler_' + ('l' if sx > 0 else 'r'))
        m.box(an, ANTLER, -0.5, -8, -0.5, 1, 8, 1)               # 主の幹
        m.box(an, ANTLER, -0.5, -2.5, -2.5, 1, 1, 2)             # 眉の尖(前へ)
        m.box(an, ANTLER, -0.5, -5, -2.5, 1, 1, 2)
        m.box(an, ANTLER, 0.5 if sx > 0 else -2.5, -6.5, -0.5, 2, 1, 1)   # 外への枝
        m.box(an, ANTLER, -0.5, -10, -1.5, 1, 2, 1)              # 先の二股
        m.box(an, ANTLER, -0.5, -10, 0.5, 1, 2, 1)
        antlers[sx] = an
    t1 = m.part(loin, (0, -2.5, 10.0), (rad(-40), 0, 0), name='tail1')
    m.box(t1, WHITE, -1, -0.5, 0, 2, 1, 2)
    ground_quad(m, body, hind)
    decals = [
        (EYE, head, -2.2, -1.2, -3.5, 0.4, 1, 1), (EYE, head, 1.8, -1.2, -3.5, 0.4, 1, 1),
        (NOSE, head, -1, -0.8, -7.7, 2, 1, 0.4),
        (DARK, head, -2, -2.2, -4.5, 4, 0.4, 5), (DARK, neck, -1, -1.7, -7, 2, 0.4, 8),            # 頭と首の上の濃い毛
        (PALE, chest, -3, 3.8, -9, 6, 0.4, 10), (PALE, loin, -3, 3.3, 1, 6, 0.4, 9),             # 腹
        (WHITE, loin, -2, -1, 9.8, 4, 4, 0.4),                                                   # 尻の白い斑
        (DARK, chest, -1, -4.2, -9, 2, 0.4, 10), (DARK, loin, -1, -3.7, 1, 2, 0.4, 9),           # 背の線
        (PALE, chest, -3.2, -2, -8, 0.4, 1, 1), (PALE, chest, -3.2, -1, -5, 0.4, 1, 1), (PALE, loin, -3.2, -2, 3, 0.4, 1, 1),   # 白い点
        (PALE, chest, 2.8, -2, -7, 0.4, 1, 1), (PALE, loin, 2.8, -1, 4, 0.4, 1, 1), (PALE, loin, 2.8, -2.5, 6, 0.4, 1, 1),
    ]
    if not ibex:
        decals += [(MOSS, antlers[-1], -0.7, -7, -0.7, 1.4, 2, 1.4), (MOSS, antlers[1], -0.7, -4, -0.7, 1.4, 2, 1.4)]
    else:
        decals += [(DARK, chest, -3.2, -2, -9, 0.4, 6, 3), (DARK, chest, 2.8, -2, -9, 0.4, 6, 3),
                   (GLOW, head, -2.3, -1.3, -3.6, 0.4, 0.8, 0.8), (GLOW, head, 1.9, -1.3, -3.6, 0.4, 0.8, 0.8)]
    return m, mats, 14.0, decals


def deer_anims(mob='horned_deer', build=deer, breath=1.0):
    """角鹿の動き。脚が長く胴が硬い草食の体: 歩幅は脚で稼ぎ、背はほとんど曲げない。首で頭の高さを保つ。
    数値は狼の歩容を、脚の長さの比(17 ÷ 11.4)の平方根で相似に直した値(力学的な相似)。速い時は交叉襲歩(前・前・後ろ・後ろ)。"""
    q = Quad(Skel(build()[0]), scap_follow=0.3, fore_follow=0.45, hind_follow=0.5)

    def head(pose, low=0.0, jaw=0.0, ears=0.0, look=0.0):
        """low: 頭を下げる(度)。体の傾きは首が打ち消す。"""
        tilt = pose.get('body', {}).get('rotation', (0, 0, 0))[0]
        pose.r('neck', x=low * 0.7 - 0.8 * tilt, y=look * 0.5).r('head', x=low * 0.3, y=look * 0.5).r('jaw', x=jaw)
        pose.r('ear_l', x=ears).r('ear_r', x=ears)
        return pose

    def tail(pose, lift=0.0, flick=0.0):
        return pose.r('tail1', x=lift, y=flick)

    def idle(t):
        br = S(t, 3.2)
        pose = q.trunk(Pose(), dy_f=0.12 * br * breath, dy_h=0.05 * br * breath)       # breath: 呼吸の大きさ(大きな体のボスは深く)
        q.place(pose)
        graze = kp(t % 8.0, [(0, 0.0), (3.0, 0.0), (3.6, 1.0), (5.4, 1.0), (6.0, 0.0), (8.0, 0.0)])   # 草を食む
        chew = graze * max(0.0, S(t, 0.5))
        look = kp(t % 8.0, [(0, 0.0), (0.8, 0.0), (1.1, 26.0), (2.2, 26.0), (2.5, 0.0), (6.6, 0.0), (6.9, -20.0), (7.6, -20.0), (7.9, 0.0)])
        head(pose, low=4 + 60 * graze + 1.5 * br, jaw=8 * chew, look=look)
        flick = kp(t % 2.8, [(0, 0.0), (2.1, 0.0), (2.2, 18.0), (2.35, 0.0), (2.8, 0.0)])
        pose.r('ear_r', z=flick).r('ear_l', z=-flick * 0.6)
        return tail(pose, flick=12 * kp(t % 4.0, [(0, 0.0), (3.2, 0.0), (3.3, 1.0), (3.5, -1.0), (3.6, 0.0), (4.0, 0.0)]))

    # 常歩: 1.69 ブロック/秒。周期 0.98 秒・歩幅 26.5px・接地率 0.62
    WL, WS, WD = 0.98, 26.5, 0.62
    walk = q.gait(WL, WS, WD, {'hl': 0.0, 'fl': 0.22, 'hr': 0.5, 'fr': 0.72},
                  lambda p: dict(dy_h=0.4 * math.cos(4 * math.pi * (p - WD / 2)), dy_f=0.4 * math.cos(4 * math.pi * (p - 0.22 - WD / 2)), dy=-0.7),
                  lift=(2.6, 2.2), flexf=60, flexh=45, curl=30,
                  extra=lambda pose, p: tail(head(pose, low=10 + 4 * math.cos(4 * math.pi * (p - 0.55)), ears=-4), flick=4 * math.sin(2 * math.pi * p)))
    # 速歩: 3.66 ブロック/秒(ふだんの移動と追う時)。周期 0.70 秒・歩幅 41px・接地率 0.42。対角の脚が同時
    TL, TS, TD = 0.70, 41.0, 0.42
    trot = q.gait(TL, TS, TD, {'hl': 0.0, 'fr': 0.0, 'hr': 0.5, 'fl': 0.5},
                  lambda p: dict(dy_f=-0.6 * math.cos(4 * math.pi * (p - TD / 2)), dy_h=-0.6 * math.cos(4 * math.pi * (p - TD / 2)), dy=-1.6),
                  lift=(3.4, 2.8), flexf=75, flexh=55, curl=35,
                  extra=lambda pose, p: tail(head(pose, low=4, ears=-12), lift=30))
    # 襲歩: 9.0 ブロック/秒(突進)。周期 0.50 秒・歩幅 72px・接地率 0.20。交叉襲歩: 左前 → 右前 → 左後 → 右後
    GL, GS, GD = 0.50, 72.0, 0.20
    def gallop_extra(pose, p):
        tail(head(pose, low=30, ears=-30), lift=50)
    gallop = q.gait(GL, GS, GD, {'fl': 0.0, 'fr': 0.18, 'hl': 0.58, 'hr': 0.74},
                    lambda p: dict(dy_f=-1.1 * math.cos(2 * math.pi * (p - 0.09 - GD / 2)), dy_h=-1.1 * math.cos(2 * math.pi * (p - 0.66 - GD / 2)),
                                   flex=4 * math.cos(2 * math.pi * (p - 0.5)), dy=-1.4),
                    lift=(4.0, 3.6), shift=(0.6, 2.0), flexf=90, flexh=65, curl=40, extra=gallop_extra)

    def toss(t):  # 頭を低く下げて角を前へ向け、下から上へ突き上げる。後ろ脚で踏ん張る
        ph, k = phase(t, mob, 'toss')
        if ph == 'wind': low, thr = sm(k), 0.0
        elif ph == 'act': low, thr = 1 - sm(min(1, k * 2)), sm(min(1, k * 2))
        else: low, thr = 0.0, 1 - sm(k)
        pose = q.trunk(Pose(), dy_f=-2.4 * low + 1.6 * thr, dy_h=0.4 * low - 1.0 * thr, df=-1.6 * low + 3.4 * thr)
        q.place(pose)
        head(pose, low=62 * low - 40 * thr, jaw=6 * thr, ears=-30 * (low + thr))
        return tail(pose, lift=20 * low + 40 * thr)

    def charge(t):  # 前足で地面を打って溜め、角を前へ下げて突進。終わりは前のめりに止まる(隙)
        ph, k = phase(t, mob, 'charge')
        if ph == 'wind':
            c = sm(min(1, k * 3))
            pose = q.trunk(Pose(), dy_f=-1.8 * c, dy_h=0.3 * c, df=-1.2 * c)
            sc = (t % 0.4) / 0.4                        # 右の前足で地面を打つ: 持ち上げて、強く下ろす
            c0 = q.contact0['fr']
            if sc < 0.5: foot, sw = (c0[0] + 1.5 * sm(sc / 0.5), c0[1] + 3.5 * math.sin(math.pi * sc / 0.5) ** 0.7), sc / 0.5
            else: foot, sw = (c0[0] + 1.5 * (1 - sm((sc - 0.5) / 0.5)), c0[1]), None
            q.place(pose, {'fr': foot} if c > 0.5 else None, {'fr': sw} if (c > 0.5 and sw is not None) else None, flexf=60)
            head(pose, low=48 * c, ears=-30 * c)
            return tail(pose, lift=45 * c, flick=8 * S(t, 0.2) * c)
        if ph == 'act':
            return gallop(t)
        land = kp(k, [(0, 1.0), (0.3, 1.0), (1, 0.0)])
        pose = q.trunk(Pose(), dy_f=-2.2 * land, dy_h=-0.4 * land, df=1.4 * land)
        q.place(pose)
        head(pose, low=30 * land + 6 * S(t, 0.6) * land, ears=-20 * land)
        return tail(pose, lift=20 * land)

    def guard(t):  # 前脚を開いて踏ん張り、頭を下げて角の枝を前へ並べる(構え)
        ph, k = phase(t, mob, 'guard')
        up = 1.0 if ph == 'act' else (sm(k) if ph == 'wind' else 1 - sm(k))
        pose = q.trunk(Pose(), dy_f=-2.6 * up, dy_h=-0.6 * up, df=-0.8 * up)
        c0 = q.contact0
        q.place(pose, {'fl': (c0['fl'][0] + 2.0 * up, c0['fl'][1]), 'fr': (c0['fr'][0] + 2.0 * up, c0['fr'][1])})
        head(pose, low=56 * up + 2 * S(t, 0.4) * up, ears=-35 * up)
        return tail(pose, lift=30 * up)

    a = {'idle': sample(8.0, idle), 'walk': sample(WL, walk, step=WL / 24), 'trot': sample(TL, trot, step=TL / 24),
         'gallop': sample(GL, gallop, step=GL / 24),
         'toss': sample(length(mob, 'toss'), toss, loop=False), 'charge': sample(length(mob, 'charge'), charge, step=0.025, loop=False),
         'guard': sample(length(mob, 'guard'), guard, loop=False)}

    def limp(pose, k, dead):
        # 長い首が落ち、あごが地面に着く。重い角で頭が横へ傾く
        head(pose, low=44 * k, ears=-30 * k, jaw=4 * k + 6 * dead)
        pose.r('head', z=18 * dead)
        tail(pose, lift=-10 * k)

    a.update(quad_reactions(q, lambda pose, k: head(pose, low=14 * k, ears=-25 * k), drop=(9.0, 9.0), slide=(6.0, 4.0, 4.4, 3.6), limp=limp))
    gaits = [gait_entry('walk', WL, WS, 0.0), gait_entry('trot', TL, TS, 2.2), gait_entry('gallop', GL, GS, 6.0)]
    checks = {'walk': (walk, WL, WS), 'trot': (trot, TL, TS), 'gallop': (gallop, GL, GS)}
    return a, gaits, checks, {k: ('paw_' + k, (0, 0, 0)) for k in Quad.LEGS}


# ------------------------------------------------------------------ 蜘蛛(棘蜘蛛・女王蜘蛛)
SPIDERS = {
    # 体の高さ H・頭胸部 (幅, 高さ, 長さ)・腹 (幅, 高さ, 長さ)・腿節と脛節の長さ・腿節の上げ(度)・付け根の横と前後・脚の太さ
    'thorn_spider': dict(H=5.0, ceph=(6, 4, 7), abd=(8, 6, 9), Lf=6.0, Lt=10.0, up=35.0, cx=3.0, cz=(-2.5, -0.8, 0.8, 2.5), t=1, hurt=5.0),
    'queen_spider': dict(H=9.0, ceph=(10, 7, 11), abd=(14, 11, 16), Lf=10.0, Lt=17.0, up=35.0, cx=5.0, cz=(-4.0, -1.3, 1.3, 4.0), t=2, hurt=9.0),
    'puppet_spider': dict(H=7.0, ceph=(8, 6, 9), abd=(11, 9, 12), Lf=8.0, Lt=13.0, up=35.0, cx=4.0, cz=(-3.2, -1.1, 1.1, 3.2), t=1.5, hurt=7.0),
    # 人形師の館の主(P4。Lv45。案 A: 依頼者の決定 2026-11-14)。ボスなので、さらに BOSS_GROW 倍になる
    'puppet_queen': dict(H=10.0, ceph=(12, 8, 13), abd=(18, 12, 20), Lf=12.0, Lt=19.0, up=35.0, cx=6.0, cz=(-4.8, -1.6, 1.6, 4.8), t=2.5, hurt=10.0),
}
SPIDER_FAN = (42, 14, -16, -44)   # 脚の水平の向き(度。前の 2 対は前へ、後ろの 2 対は後ろへ張る)


def spider(name):
    """蜘蛛の体: 頭胸部(body)と、その後ろの大きな腹(abdomen)、前の牙(上顎)2 本、脚 8 本。
    棘蜘蛛 = 森の棘の生えた緑褐色の体(腹の上に棘の列)。女王蜘蛛 = 大きく、頭胸部に棘の冠、腹に卵の袋の模様、紫の目。"""
    P = SPIDERS[name]
    queen = name == 'queen_spider'
    theater = name == 'puppet_queen'
    puppet = name in ('puppet_spider', 'puppet_queen')
    m = Model()
    CHITIN, BELLY, THORN, EYE, FANG, MARK, DARK = range(7)
    if theater:
        # 糸繰りの女王: 黒紫の殻、骨の白、灯の金の目、人形の衣は深紅。腹は劇場の木と金の縁、幕は赤
        mats = {CHITIN: ('hide', (44, 34, 52)), BELLY: ('hide', (92, 70, 98)), THORN: ('bone', (232, 218, 186)), EYE: ('eye', (255, 206, 120)),
                FANG: ('bone', (36, 30, 30)), MARK: ('cloth', (150, 36, 58)), DARK: ('hide', (24, 20, 30))}
    elif puppet:
        mats = {CHITIN: ('hide', (50, 46, 58)), BELLY: ('hide', (96, 88, 104)), THORN: ('bone', (226, 216, 192)), EYE: ('eye', (255, 226, 150)),
                FANG: ('bone', (40, 34, 30)), MARK: ('cloth', (104, 98, 118)), DARK: ('hide', (28, 24, 34))}
    else:
      mats = {CHITIN: ('hide', (70, 78, 46) if not queen else (52, 44, 58)), BELLY: ('hide', (104, 96, 60) if not queen else (88, 70, 92)),
            THORN: ('bone', (176, 168, 112) if not queen else (196, 170, 208)), EYE: ('eye', (255, 70, 50) if not queen else (210, 110, 255)),
            FANG: ('bone', (40, 34, 30)), MARK: ('moss', (110, 140, 60) if not queen else (170, 120, 190)), DARK: ('hide', (40, 44, 28) if not queen else (32, 26, 36))}
    H, (cw, ch, cd), (aw, ah, ad) = P['H'], P['ceph'], P['abd']
    body = m.part(m.root, (0, 24 - H, 0), name='body')
    m.box(body, CHITIN, -cw / 2, -ch / 2, -cd / 2, cw, ch, cd)
    abd = m.part(body, (0, -ch / 2 + 1, cd / 2 - 0.5), (rad(-12), 0, 0), name='abdomen')
    m.box(abd, CHITIN, -aw / 2, -ah / 2 - 1, 0, aw, ah, ad)
    spin = m.part(abd, (0, 0, ad), name='spinner')
    m.box(spin, DARK, -1, -1, -0.5, 2, 2, 2 if not queen else 3)
    fangs = {}
    for s, sx in (('l', 1), ('r', -1)):
        f = m.part(body, (sx * (1 if not queen else 2), ch / 2 - 1, -cd / 2), name='fang_' + s)
        m.box(f, FANG, -0.5 if not queen else -1, 0, -1 if not queen else -2, 1 if not queen else 2, 2 if not queen else 4, 1 if not queen else 2)
        fangs[s] = f
    tips = {}
    t = P['t']
    up = P['up']
    rise = H + P['Lf'] * math.sin(rad(up))
    down = math.degrees(math.asin(min(1.0, rise / P['Lt'])))
    for s, sx in (('l', 1), ('r', -1)):
        for i in range(4):
            k = s + str(i)
            cx = m.part(body, (sx * P['cx'], 0, P['cz'][i]), (0, sx * rad(SPIDER_FAN[i]), 0), name='coxa_' + k)
            m.box(cx, CHITIN, -t / 2, -t / 2, -t / 2, t, t, t)
            fe = m.part(cx, (0, 0, 0), (0, 0, -sx * rad(up)), name='femur_' + k)
            m.box(fe, CHITIN, 0 if sx > 0 else -P['Lf'], -t / 2, -t / 2, P['Lf'], t, t)
            ti = m.part(fe, (sx * P['Lf'], 0, 0), (0, 0, sx * rad(up + down)), name='tibia_' + k)
            m.box(ti, DARK, 0 if sx > 0 else -P['Lt'], -t / 2, -t / 2, P['Lt'], t, t)
            tips[k] = (sx * P['Lt'], 0.0, 0.0)
    # 棘(腹の上に 2 列)と、女王は頭胸部の冠
    rows = ((-aw / 4, aw / 4) if not queen else (-aw / 3.5, 0, aw / 3.5))
    if name == 'morph_spider': rows = ()          # 変身の蜘蛛は棘の代わりに光の灯籠(morph_spider_base)
    for x in rows:
        for j in range(3 if not queen else 4):
            z = ad * (0.15 + 0.22 * j)
            m.box(abd, THORN, x - 0.5, -ah / 2 - 1 - (2 if not queen else 3), z, 1, 2 if not queen else 3, 1)
    if queen:
        for x in (-3, -1, 1, 3):
            m.box(body, THORN, x - 0.5, -ch / 2 - (3 if abs(x) < 2 else 2), -cd / 2 + 2, 1, 3 if abs(x) < 2 else 2, 1)
    if puppet:
        # 操り棒と人形(依頼者の指示 2026-11-14: 糸が見えるように作り直し)。腹の後ろから操り棒の柱が立ち、上の梁が前へ伸びて、梁の先の十字から
        # 光る糸 3 本(頭・両手)が真下へ垂れ、その先に死者の人形が吊られて腹の上で足をぶらつかせる。人形は糸の付け根(十字の下)を軸に振り子のように揺れる。
        # 骨: abdomen > cross(柱)> bar(梁と十字・糸)> puppet(人形。軸は頭の糸の付け根)> pup_arm_l / pup_arm_r
        STRING = 7
        mats[STRING] = ('glow', (255, 232, 160))                      # 糸は淡い金に光る(願いを縛る糸)
        POST, SZ = 18.0, ad * 0.85 - ad * 0.4                       # 柱の高さ、柱から人形の真上までの前後
        if theater:
            POST, SZ = 25.0, ad * 0.88 - ad * 0.52                  # 女王: 人形は劇場の舞台の真ん中に立つ(足が舞台の床に届く)
        cross = m.part(abd, (0, -ah / 2 - 1, ad * (0.88 if theater else 0.85)), name='cross')
        m.box(cross, DARK, -0.6, -POST, -0.6, 1.2, POST, 1.2)
        m.box(cross, THORN, -1.0, -3.0, -1.0, 2.0, 1.2, 2.0)            # 柱の根の骨の留め具
        m.box(cross, THORN, -1.0, -POST * 0.55, -1.0, 2.0, 1.0, 2.0)
        bar = m.part(cross, (0, -POST, 0), name='bar')
        m.box(bar, DARK, -0.6, -1.2, -SZ - 0.6, 1.2, 1.2, SZ + 1.2)     # 前へ伸びる梁
        m.box(bar, THORN, -4.8, -1.2, -SZ - 0.6, 9.6, 1.2, 1.2)         # 十字の横木(両手の糸)
        m.box(bar, THORN, -0.6, -1.2, -SZ - 2.2, 1.2, 1.2, 3.2)         # 十字の縦木(頭の糸)
        m.box(bar, THORN, -5.4, -1.6, -SZ - 1.0, 1.2, 2.0, 2.0)         # 横木の端の骨の玉
        m.box(bar, THORN, 4.2, -1.6, -SZ - 1.0, 1.2, 2.0, 2.0)
        m.box(bar, THORN, -0.8, -2.0, -0.8, 1.6, 1.6, 1.6)              # 梁の付け根
        HAND = 4.0
        m.box(bar, STRING, -0.3, 0, -SZ - 0.3, 0.6, 6.0, 0.6)           # 頭の糸
        m.box(bar, STRING, -HAND - 0.3, 0, -SZ - 0.3, 0.6, 5.3, 0.6)    # 両手の糸
        m.box(bar, STRING, HAND - 0.3, 0, -SZ - 0.3, 0.6, 5.3, 0.6)
        q = 1.3 if theater else 1.0
        Q = lambda part, mat, x, y, z, w, h, d: m.box(part, mat, x * q, y * q, z * q, w * q, h * q, d * q)
        if theater:   # 女王の糸は人形の大きさに合わせて長く
            m.box(bar, STRING, -0.3, 0, -SZ - 0.3, 0.6, 6.0 * q, 0.6)
            m.box(bar, STRING, -HAND * q - 0.3, 0, -SZ - 0.3, 0.6, 5.3 * q, 0.6)
            m.box(bar, STRING, HAND * q - 0.3, 0, -SZ - 0.3, 0.6, 5.3 * q, 0.6)
        pup = m.part(bar, (0, 0, -SZ), name='puppet')                   # 人形(軸 = 頭の糸の付け根。下へ吊られる)
        Q(pup, THORN, -1.5, 6.0, -1.3, 3.0, 3.0, 2.6)                   # 頭骨
        Q(pup, MARK, -1.9, 9.0, -1.3, 3.8, 5.0, 2.6)                    # 経帷子の胴(女王の人形は奥方の深紅の衣)
        Q(pup, MARK, -2.2, 12.6, -1.5, 4.4, 1.6, 3.0)                   # 裾
        if theater:
            Q(pup, MARK, -3.0, 13.6, -2.2, 6.0, 4.6, 4.4)               # 奥方の広がった裾(足は隠れる)
            Q(pup, THORN, -1.0, 4.8, 0.6, 2.0, 1.6, 1.6)                # 結い上げた髪の骨の櫛
            Q(pup, EYE, -2.3, 9.4, -1.6, 4.6, 0.6, 0.4)                 # 胸の金の飾り
        else:
            Q(pup, THORN, -1.6, 14.2, -0.6, 1.1, 3.8, 1.1)              # 垂れた脚(骨)
            Q(pup, THORN, 0.5, 14.2, -0.6, 1.1, 3.6, 1.1)
        Q(pup, MARK, -1.9, 10.0, -1.6, 3.8, 0.6, 0.4)                   # 胸を縛る糸の跡
        for s_, sx in (('l', 1), ('r', -1)):                             # 腕は糸に引かれて上へ(手の先が糸の先)
            pa = m.part(pup, (sx * 2.4 * q, 9.6 * q, 0), (0, 0, sx * rad(20)), name='pup_arm_' + s_)
            Q(pa, MARK, -0.6, -4.0, -0.6, 1.2, 4.0, 1.2)
            Q(pa, THORN, -0.8, -4.9, -0.8, 1.6, 1.2, 1.6)
        if theater:
            # 腹が人形劇場に置き換わった(依頼者の決定 2026-11-14: コンセプト「家族を手元に置きたい願いが操る劇場になった館の奥方」)。
            # 腹の上に舞台の床・額縁の柱と梁(金の縁)・奥の書割・両脇の赤い幕。閉じた幕 curtain は第二形態で開く(層 phase2 が縮めて消す)。
            WOOD, GOLDM, CURT = 8, 9, 10
            mats[WOOD] = ('wood', (78, 44, 36))
            mats[GOLDM] = ('metal', (214, 172, 70))
            mats[CURT] = ('cloth', (156, 28, 40))
            top = -ah / 2 - 1
            z0, z1 = ad * 0.18, ad * 0.92
            m.box(abd, WOOD, -aw / 2 + 0.5, top - 1.2, z0, aw - 1, 1.2, z1 - z0)                 # 舞台の床
            m.box(abd, GOLDM, -aw / 2 + 0.3, top - 1.5, z0 - 0.3, aw - 0.6, 0.5, 0.6)              # 舞台の縁の金
            stage = m.part(abd, (0, top - 1.2, z0), name='stage')
            FH = 22.0                                                                          # 額縁の高さ
            for sx in (1, -1):
                m.box(stage, WOOD, sx * (aw / 2 - 1.5) - 1.0, -FH, -1.0, 2.0, FH, 2.0)            # 額縁の柱
                m.box(stage, GOLDM, sx * (aw / 2 - 1.5) - 1.3, -FH, -1.3, 2.6, 1.0, 2.6)          # 柱頭
                m.box(stage, GOLDM, sx * (aw / 2 - 1.5) - 1.3, -1.0, -1.3, 2.6, 1.0, 2.6)         # 柱の礎
                m.box(stage, CURT, sx * (aw / 2 - 3.5) - 1.0, -FH + 2, -0.4, 2.0, FH - 3, 1.4)    # 脇の幕(開いた幕の束)
            m.box(stage, WOOD, -aw / 2 + 0.5, -FH - 2.0, -1.0, aw - 1, 2.0, 2.0)               # 額縁の梁
            m.box(stage, GOLDM, -aw / 2 + 0.2, -FH - 2.4, -1.2, aw - 0.4, 0.6, 2.4)            # 梁の金の縁
            m.box(stage, GOLDM, -2.0, -FH - 5.0, -0.8, 4.0, 2.8, 1.6)                          # 梁の上の紋章
            m.box(stage, CURT, -aw / 2 + 1.5, -FH, -0.6, aw - 3, 1.6, 1.2)                     # 上の飾り幕
            m.box(stage, WOOD, -aw / 2 + 2, -FH + 1, (z1 - z0) - 1.6, aw - 4, FH - 1, 1.2)     # 奥の書割
            m.box(stage, DARK, -aw / 2 + 3, -FH + 3, (z1 - z0) - 1.8, aw - 6, FH - 6, 0.3)     # 書割の夜空
            curtain = m.part(stage, (0, 0, 0.8), name='curtain')                                # 閉じた幕(第一形態)
            m.box(curtain, CURT, -aw / 2 + 2.6, -FH + 1.6, -0.4, aw - 5.2, FH - 1.6, 0.8)
            m.box(curtain, GOLDM, -0.3, -FH + 1.6, -0.6, 0.6, FH - 1.6, 0.4)                   # 合わせ目の金の房
            # 前の脚の先が操り棒に置き換わっている(脚の先に十字の木と、垂れる光る糸)
            for s_, sx in (('l', 1), ('r', -1)):
                def find(part_, nm):
                    if part_.name == nm: return part_
                    for ch_ in part_.children:
                        r_ = find(ch_, nm)
                        if r_: return r_
                    return None
                tib = find(body, 'tibia_' + s_ + '0')
                L_ = P['Lt']
                m.box(tib, WOOD, sx * (L_ - 1.2) - 0.6, -0.6, -3.0, 1.2, 1.2, 6.0)
                m.box(tib, GOLDM, sx * (L_ - 1.2) - 0.8, -0.8, -0.8, 1.6, 1.6, 1.6)
                m.box(tib, STRING, sx * (L_ - 1.2) - 0.25, 0.6, -2.8, 0.5, 5.0, 0.5)
                m.box(tib, STRING, sx * (L_ - 1.2) - 0.25, 0.6, 2.3, 0.5, 5.0, 0.5)
    m.tips = tips
    decals = [(EYE, body, -2 if not queen else -3, -ch / 2 + 0.6, -cd / 2 - 0.2, 1 if not queen else 2, 1, 0.4),
              (EYE, body, 1 if not queen else 1, -ch / 2 + 0.6, -cd / 2 - 0.2, 1 if not queen else 2, 1, 0.4),
              (EYE, body, -1, -ch / 2 + 1.8, -cd / 2 - 0.2, 0.6, 0.6, 0.4), (EYE, body, 0.4, -ch / 2 + 1.8, -cd / 2 - 0.2, 0.6, 0.6, 0.4),
              (BELLY, body, -cw / 2, ch / 2 - 0.2, -cd / 2, cw, 0.4, cd), (BELLY, abd, -aw / 2, ah / 2 - 1.2, 0, aw, 0.4, ad),
              (MARK, abd, -1, -ah / 2 - 1.2, ad * 0.2, 2, 0.4, ad * 0.6), (MARK, abd, -aw / 2 - 0.2, -1, ad * 0.3, 0.4, 2, ad * 0.4),
              (MARK, abd, aw / 2 - 0.2, -1, ad * 0.3, 0.4, 2, ad * 0.4)]
    if puppet:
        pup_ = [c for c in [c for c in [c for c in abd.children if c.name == 'cross'][0].children if c.name == 'bar'][0].children if c.name == 'puppet'][0]
        decals += [(DARK, pup_, -1.1, 6.8, -1.5, 0.8, 0.8, 0.4), (DARK, pup_, 0.3, 6.8, -1.5, 0.8, 0.8, 0.4), (DARK, pup_, -0.8, 8.2, -1.5, 1.6, 0.4, 0.4)]
        for zz in (0.25, 0.45, 0.65):                                    # 腹の脇の白い肋の模様(骨の籠を背負う)
            decals += [(THORN, abd, -aw / 2 - 0.2, -ah / 2, ad * zz, 0.4, ah * 0.7, 0.8), (THORN, abd, aw / 2 - 0.2, -ah / 2, ad * zz, 0.4, ah * 0.7, 0.8)]
    if queen:
        decals += [(MARK, abd, -aw / 2 + 2, -ah / 2 - 1.2, ad * 0.55, 3, 0.4, 3), (MARK, abd, aw / 2 - 5, -ah / 2 - 1.2, ad * 0.55, 3, 0.4, 3),
                   (EYE, body, -4.5, -ch / 2 + 1.5, -cd / 2 - 0.2, 1, 1, 0.4), (EYE, body, 3.5, -ch / 2 + 1.5, -cd / 2 - 0.2, 1, 1, 0.4)]
    return m, mats, P['hurt'], decals


def spider_anims(mob):
    """蜘蛛の動き(gait_lib.Spider の数値の逆運動学)。歩きと走りは交互四脚歩行: 左 0・右 1・左 2・右 3 と、その逆の 4 本が半周期ずれる。
    体は支える脚が替わる時に少し沈み、左右へ小さく振れる。棘蜘蛛は小刻みで速く、女王蜘蛛は重くゆっくり。"""
    P = SPIDERS[mob]
    queen = mob == 'queen_spider'
    theater = mob == 'puppet_queen'
    puppet = mob in ('puppet_spider', 'puppet_queen')
    sp = Spider(os.path.join(ASSETS, 'geo/entity', mob + '.geo.json'), spider(mob)[0].tips)
    A_ = ('l0', 'r1', 'l2', 'r3')
    ph = {k: (0.0 if k in A_ else 0.5) + 0.04 * int(k[1]) for k in Spider.LEGS}   # 前から後ろへ少しずつ遅れる
    sz = P['H'] / 5.0

    def fangs(pose, open_=0.0):
        return pose.r('fang_l', z=-open_, x=-open_ * 0.6).r('fang_r', z=open_, x=-open_ * 0.6)

    def lifted(targets, legs, up, fwd=0.0, out=0.0):
        """前の脚を持ち上げる(威嚇・跳びかかり)。"""
        for k in legs:
            h = sp.home[k]
            side = 1 if h[0] > 0 else -1
            targets[k] = (h[0] + side * out, up, h[2] - fwd)
        return targets

    def sway_puppet(pose, t, L, amp=1.0):
        """操り人形の死者: 糸で吊られてぶらぶら揺れ、両手が遅れて上下する。操り棒の十字も傾く。"""
        if puppet:
            # 柱は少しだけ傾き、人形は糸の付け根を軸に遅れて振れる(振り子)。手は糸に留まるので腕はわずかに動くだけ
            pose.r('cross', z=2 * amp * S(t, L / 2, ph=0.15), x=1.5 * amp * S(t, L / 2, ph=0.4))
            pose.r('puppet', z=-5 * amp * S(t, L / 2, ph=0.35), x=-3 * amp * S(t, L / 2, ph=0.6))
            pose.r('pup_arm_l', z=3 * amp * S(t, L / 2, ph=0.5)).r('pup_arm_r', z=-3 * amp * S(t, L / 2, ph=0.5))
        return pose

    def idle(t):
        br = S(t, 2.4)
        pose = Pose().p('body', y=0.15 * br * sz).r('abdomen', x=1.5 * br)
        tap = kp(t % 4.8, [(0, 0.0), (3.2, 0.0), (3.35, 1.0), (3.5, 0.0), (3.65, 1.0), (3.8, 0.0), (4.8, 0.0)])   # 前の脚で地面を叩く
        tg = lifted({}, ['l0'], 1.6 * sz * tap, 0.6 * sz * tap)
        sp.place(pose, tg)
        sway_puppet(pose, t, 4.8)
        return fangs(pose, 8 * max(0.0, S(t, 1.2)) * kp(t % 4.8, [(0, 1.0), (2.0, 1.0), (2.4, 0.0), (4.8, 0.0)]))

    def body_walk(amp, sway):
        def f(pose, p):
            pose.p('body', y=-amp * sz * abs(math.cos(2 * math.pi * p))).r('body', y=sway * math.sin(2 * math.pi * p))
            pose.r('abdomen', x=2 * math.cos(4 * math.pi * p), y=-sway * 1.5 * math.sin(2 * math.pi * p))
        return f

    if theater:
        # 歩き: 1.2 ブロック/秒。周期 0.85 秒・歩幅 16.3px・接地率 0.62。走り: 2.5 ブロック/秒。周期 0.6 秒・歩幅 24px・接地率 0.52(BOSS_GROW の前の大きさ)
        WL, WS, WD, RL, RS, RD, lift_w, lift_r, run_min = 0.85, 16.3, 0.62, 0.6, 24.0, 0.52, 3.8, 4.8, 2.0
    elif puppet:
        # 歩き: 1.35 ブロック/秒。周期 0.7 秒・歩幅 15.1px・接地率 0.6。走り: 3.2 ブロック/秒。周期 0.42 秒・歩幅 21.5px・接地率 0.5
        WL, WS, WD, RL, RS, RD, lift_w, lift_r, run_min = 0.7, 15.1, 0.6, 0.42, 21.5, 0.5, 2.8, 3.6, 2.2
    elif not queen:
        # 歩き: 1.5 ブロック/秒。周期 0.5 秒・歩幅 12px・接地率 0.6。走り: 3.6 ブロック/秒。周期 0.36 秒・歩幅 20.7px・接地率 0.5
        WL, WS, WD, RL, RS, RD, lift_w, lift_r, run_min = 0.5, 12.0, 0.6, 0.36, 20.7, 0.5, 2.2, 3.0, 2.4
    else:
        # 歩き: 1.2 ブロック/秒。周期 0.8 秒・歩幅 15.4px・接地率 0.62。走り: 2.6 ブロック/秒。周期 0.55 秒・歩幅 22.9px・接地率 0.52
        WL, WS, WD, RL, RS, RD, lift_w, lift_r, run_min = 0.8, 15.4, 0.62, 0.55, 22.9, 0.52, 3.4, 4.4, 2.0
    walk = sp.gait(WL, WS, WD, ph, body=body_walk(0.25, 2.0), lift=lift_w, extra=lambda pose, p: sway_puppet(fangs(pose, 4), p * WL, WL, 1.6))
    run = sp.gait(RL, RS, RD, ph, body=body_walk(0.4, 3.0), lift=lift_r, extra=lambda pose, p: sway_puppet(fangs(pose, 10), p * RL, RL, 2.2))

    def rear(pose, k_up, df=0.0, dy=0.0):
        """頭胸部を起こす(前を持ち上げ、後ろへ体重を移す)。"""
        return pose.p('body', y=dy + 1.2 * sz * k_up, z=-df).r('body', x=-22 * k_up)

    def bite(t):  # 前を起こして牙を開き、体ごと前へ突っ込んで噛む
        p_, k = phase(t, mob, 'bite')
        if p_ == 'wind': u, f = sm(k), 0.0
        elif p_ == 'act': u, f = 1 - sm(min(1, k * 2.5)), sm(min(1, k * 2.5))
        else: u, f = 0.0, 1 - sm(k)
        pose = rear(Pose(), u, df=-1.0 * sz * u + 2.6 * sz * f, dy=-0.8 * sz * f).r('body', x=10 * f)
        tg = lifted({}, ['l0', 'r0'], 3.5 * sz * u, -1.5 * sz * u, 1.0 * sz * u)
        sp.place(pose, tg)
        return fangs(pose, 34 * u - 10 * f)

    def web(t):  # 腹を前へ振り上げ、糸疣から糸の塊を前へ飛ばす
        p_, k = phase(t, mob, 'web')
        if p_ == 'wind': c, f = sm(k), 0.0
        elif p_ == 'act': c, f = 1 - sm(k), sm(k)
        else: c, f = 0.0, 1 - sm(k)
        pose = Pose().p('body', y=-0.8 * sz * c, z=1.0 * sz * c - 0.6 * sz * f).r('body', x=10 * c)
        pose.r('abdomen', x=-48 * c - 20 * f).s('spinner', 1 + 0.4 * c)
        sp.place(pose)
        return fangs(pose, 12 * c)

    def net(t):  # 女王: 体を沈めて腹を高く振り上げ、網を相手の上へ投げる
        p_, k = phase(t, mob, 'net')
        if p_ == 'wind': c, f = sm(k), 0.0
        elif p_ == 'act': c, f = 1 - sm(k), sm(k)
        else: c, f = 0.0, 1 - sm(k)
        pose = Pose().p('body', y=-1.6 * sz * c + 0.6 * sz * f).r('body', x=8 * c - 6 * f)
        pose.r('abdomen', x=-60 * c - 30 * f).s('spinner', 1 + 0.5 * c)
        sp.place(pose)
        return fangs(pose, 14 * c)

    def rain(t):  # 女王: 前の 4 本を高く掲げて頭胸部を起こし、腹を脈打たせて毒を空へ撒く
        p_, k = phase(t, mob, 'rain')
        up = 1.0 if p_ == 'act' else (sm(k) if p_ == 'wind' else 1 - sm(k))
        pump = 0.5 + 0.5 * S(t, 0.25) if p_ == 'act' else 0.0
        pose = rear(Pose(), up * 0.9).r('abdomen', x=24 * up - 10 * pump).s('abdomen', (1 + 0.06 * pump, 1 + 0.1 * pump, 1 + 0.06 * pump))
        tg = lifted({}, ['l0', 'r0'], 9.0 * up * (1 + 0.08 * S(t, 0.5)), -3.0 * up, 3.0 * up)
        tg = lifted(tg, ['l1', 'r1'], 5.0 * up, -1.0 * up, 2.0 * up)
        sp.place(pose, tg)
        return fangs(pose, 30 * up)

    def summon(t):  # 女王: 体を伏せ、腹を震わせて子を産み落とす
        p_, k = phase(t, mob, 'summon')
        up = 1.0 if p_ == 'act' else (sm(k) if p_ == 'wind' else 1 - sm(k))
        sh = 0.5 * S(t, 0.12) * up if p_ == 'act' else 0.0
        pose = Pose().p('body', y=-2.4 * up, x=sh).r('abdomen', x=14 * up, z=4 * sh)
        pose.s('abdomen', 1 + 0.08 * up + 0.04 * S(t, 0.3) * up).s('spinner', 1 + 0.6 * up)
        sp.place(pose)
        return fangs(pose, 6 * up)

    def hold(pose, k):
        pose.p('body', y=-0.9 * sz * k)
        sp.place(pose)
        fangs(pose, 18 * k)

    def collapse(pose, k, dead):
        # 腹から地面に落ち、脚は外へ広がって伸びる。息絶えると脚を体の下へ縮める(蜘蛛の死に方)
        c = sm(k)
        drop = P['H'] - P['ceph'][1] / 2 - 0.4
        pose.p('body', y=-drop * c).r('abdomen', x=10 * c)
        tg = {}
        for kk in Spider.LEGS:
            h = sp.home[kk]
            spread = 1 + 0.18 * c - 0.62 * dead
            tg[kk] = (h[0] * spread, 2.5 * sz * dead + 0.3 * sz * (1 - dead) * c * 0, h[2] * spread)
        sp.place(pose, tg)
        return fangs(pose, 20 * c - 14 * dead)

    a = {'idle': sample(4.8, idle), 'walk': sample(WL, walk, step=WL / 24), 'run': sample(RL, run, step=RL / 24)}
    def strings(t):  # 糸を飛ばす: 腹を持ち上げ、十字を前へ倒して糸を放つ。人形の両手が跳ね上がる
        p_, k = phase(t, mob, 'strings')
        if p_ == 'wind': c, f = sm(k), 0.0
        elif p_ == 'act': c, f = 1 - sm(k), sm(k)
        else: c, f = 0.0, 1 - sm(k)
        pose = Pose().p('body', y=-0.8 * sz * c, z=0.8 * sz * c - 0.6 * sz * f).r('body', x=8 * c)
        # 十字の柱を後ろへ引いてから前へ振り抜く。人形は遅れて大きく振られる(糸の付け根が軸)
        pose.r('abdomen', x=-30 * c - 12 * f).r('cross', x=18 * c - 22 * f).r('puppet', x=-14 * c + 20 * f, z=6 * S(t, 0.3) * (c + f))
        sp.place(pose)
        return fangs(pose, 12 * c)

    def puppet_(t):  # 操り: 前の脚を高く掲げて十字を振り、人形を踊らせて相手を縛る
        p_, k = phase(t, mob, 'puppet')
        up = 1.0 if p_ == 'act' else (sm(k) if p_ == 'wind' else 1 - sm(k))
        dance = S(t, 0.35) * up if p_ != 'rec' else 0.0
        # 柱を左右へ振って人形を踊らせる: 人形は柱と逆へ遅れて振れ、腕は糸に引かれてわずかに跳ねる
        pose = rear(Pose(), up * 0.7).r('cross', z=14 * dance, x=-10 * up).r('puppet', z=-18 * S(t, 0.35, ph=0.15) * up, x=6 * dance)
        pose.r('pup_arm_l', z=6 * dance).r('pup_arm_r', z=6 * dance).r('abdomen', x=12 * up)
        tg = lifted({}, ['l0', 'r0'], 7.0 * up, -2.0 * up, 2.4 * up)
        tg = lifted(tg, ['l1', 'r1'], 3.5 * up, -0.8 * up, 1.6 * up)
        sp.place(pose, tg)
        return fangs(pose, 22 * up)

    def env(t, mv):
        """溜めで 0 → 1、発動の間 1、硬直で 1 → 0。"""
        p_, k = phase(t, mob, mv)
        return sm(k) if p_ == 'wind' else (1.0 if p_ == 'act' else 1 - sm(k))

    def sweep(t):  # 前の脚の薙ぎ: 体を右へひねって溜め、前の 2 本を横へ広げたまま左へ払う
        p_, k = phase(t, mob, 'sweep')
        tw = 24 * sm(k) if p_ == 'wind' else (24 - 58 * sm(min(1, k * 2)) if p_ == 'act' else -34 * (1 - sm(k)))
        up = env(t, 'sweep')
        pose = rear(Pose(), 0.4 * up).r('body', y=tw)
        tg = lifted({}, ['l0', 'r0'], 3.0 * sz * up, -1.0 * sz * up, 3.0 * sz * up)
        sp.place(pose, tg)
        return sway_puppet(fangs(pose, 14 * up), t, 1.0, 2.0 * up)

    def swing(t):  # 糸の振り子: 深く沈んで糸を天井へ放ち、体を引き上げて振り子で飛ぶ(移るのは体)。着地で沈む
        p_, k = phase(t, mob, 'swing')
        if p_ == 'wind': c, air_, land = sm(k), 0.0, 0.0
        elif p_ == 'act': c, air_, land = 0.0, 1.0, 0.0
        else: c, air_, land = 0.0, 0.0, 1 - sm(k)
        pose = Pose().p('body', y=-1.6 * sz * c + 1.0 * sz * air_ - 1.8 * sz * land).r('body', x=-12 * c + 16 * air_)
        pose.r('abdomen', x=-26 * c - 10 * air_ + 8 * land).s('spinner', 1 + 0.6 * c)
        tg = None
        if air_ > 0:   # 宙では脚を体の下へ縮める
            tg = {kk: (sp.home[kk][0] * 0.55, 2.5 * sz, sp.home[kk][2] * 0.7) for kk in Spider.LEGS}
        sp.place(pose, tg)
        return sway_puppet(fangs(pose, 20 * air_ + 10 * c), t, 0.8, 2.5 * (air_ + land))

    def dolls(t):  # 人形落とし: 体を震わせて十字の柱を揺さぶり、簀の子の人形を落とす
        p_, k = phase(t, mob, 'dolls')
        up = env(t, 'dolls')
        sh = S(t, 0.12) * up if p_ != 'rec' else 0.0
        pose = Pose().p('body', y=-1.0 * sz * up, x=0.4 * sh).r('abdomen', x=10 * up, z=3 * sh).r('cross', z=16 * sh, x=-8 * up)
        pose.r('puppet', z=-20 * S(t, 0.24, ph=0.2) * up).r('pup_arm_l', z=10 * sh).r('pup_arm_r', z=-10 * sh)
        sp.place(pose)
        return fangs(pose, 10 * up)

    def guard(t):  # 糸の繭の守り: 身を沈め、前の 4 本で頭を覆う
        up = env(t, 'guard')
        pose = Pose().p('body', y=-1.4 * sz * up).r('body', x=8 * up)
        tg = lifted({}, ['l0', 'r0'], 2.0 * sz * up, 1.6 * sz * up, -1.6 * sz * up)
        tg = lifted(tg, ['l1', 'r1'], 1.2 * sz * up, 0.8 * sz * up, -0.8 * sz * up)
        sp.place(pose, tg)
        return sway_puppet(fangs(pose, -6 * up), t, 2.0, 0.6)

    def curtain(t):  # 幕引き: 高く立ち上がって前の 4 本を掲げ、劇場の腹を前へ振り下ろして幕を落とす
        p_, k = phase(t, mob, 'curtain')
        if p_ == 'wind': u, f = sm(k), 0.0
        elif p_ == 'act': u, f = 1 - sm(min(1, k * 3)), sm(min(1, k * 3))
        else: u, f = 0.0, 1 - sm(k)
        pose = rear(Pose(), 1.1 * u, dy=-1.2 * sz * f).r('body', x=14 * f).r('abdomen', x=30 * u - 24 * f).r('cross', x=-12 * u + 20 * f)
        tg = lifted({}, ['l0', 'r0'], 9.0 * sz * u, -3.0 * sz * u + 2.0 * sz * f, 2.5 * sz * u)
        tg = lifted(tg, ['l1', 'r1'], 5.0 * sz * u, -1.5 * sz * u, 2.0 * sz * u)
        sp.place(pose, tg)
        return sway_puppet(fangs(pose, 28 * u), t, 0.6, 3.0 * (u + f))

    def roar(t):  # 咆哮: 立ち上がって牙を開き、全身を震わせる(人形が激しく踊る)
        up = env(t, 'roar')
        sh = S(t, 0.1) * up
        pose = rear(Pose(), 1.0 * up).p('body', x=0.3 * sh).r('abdomen', x=18 * up, z=2 * sh)
        tg = lifted({}, ['l0', 'r0'], 8.0 * sz * up, -2.5 * sz * up, 3.0 * sz * up)
        tg = lifted(tg, ['l1', 'r1'], 4.0 * sz * up, -1.0 * sz * up, 2.0 * sz * up)
        sp.place(pose, tg)
        return sway_puppet(fangs(pose, 40 * up), t, 0.5, 4.0 * up)

    fns = dict(bite=bite, web=web, net=net, rain=rain, summon=summon, strings=strings, puppet=puppet_,
               sweep=sweep, swing=swing, dolls=dolls, guard=guard, curtain=curtain, roar=roar)
    for mv in MOVES[mob]: a[mv] = sample(length(mob, mv), fns[mv], loop=False)
    if theater:
        def phase2(t):  # 第二形態: 腹の劇場の幕が開き、奥方の人形が脈打つように大きくなる
            return Pose().s('curtain', 0.01).s('puppet', 1.08 + 0.06 * S(t, 1.0))
        a['phase2'] = sample(4.0, phase2, step=0.1)
    a.update(reactions(hold=hold, collapse=collapse))
    gaits = [gait_entry('walk', WL, WS, 0.0), gait_entry('run', RL, RS, run_min)]
    checks = {'walk': (walk, WL, WS), 'run': (run, RL, RS)}
    return a, gaits, checks, {k: ('tibia_' + k, sp.tip[k]) for k in Spider.LEGS}



# ------------------------------------------------------------------ 甲虫(大角の甲虫・大角の甲虫の女王)
BEETLES = {
    # 大きさの倍率 k(女王 = 1)・体の高さ H・色
    'horn_beetle': dict(k=0.42, H=10.0, hurt=4.0),
    'beetle_queen': dict(k=1.0, H=10.0, hurt=9.0),
    # カルム荒野(P4)の硬貨転がし(元の大きさ。2 倍は CALM_GROW で掛ける)
    'coin_scarab': dict(k=0.42, H=10.0, hurt=4.0, scarab=True),
}
# 硬貨転がしの玉の半径(倍率 k を掛ける前の px)。玉の直径は体の長さの 7 割ほど(実物はほぼ 1:1)。90 度で同じ形になる玉を、
# 歩きの 1 周期で 90 度転がす(歩幅 8px ÷(半径 × k)≈ π/2)
SCARAB_BALL_R = 9.0
# 脚(前・中・後): 付け根の (横, 下, 前後)、腿節・脛節・跗節の長さ、腿節の上げ(度)、水平の向き(度)
BEETLE_LEGS = (
    dict(at=(4.5, 3.0, -3.0), Lf=9.0, Lt=9.0, La=5.0, up=28.0, fan=40.0),
    dict(at=(5.5, 3.5, 1.0), Lf=8.0, Lt=8.0, La=4.0, up=26.0, fan=-2.0),
    dict(at=(5.5, 3.5, 4.0), Lf=8.5, Lt=8.5, La=4.5, up=26.0, fan=-38.0),
)


class Insect(Spider):
    """六つ足(甲虫)。骨の約束は八つ足と同じ(coxa / femur / tibia、<s><i> の i = 0 前 〜 2 後ろ)。跗節(tarsus)は脛節の子で動かさない。"""
    LEGS = tuple(s + str(i) for s in 'lr' for i in range(3))


def beetle(name):
    """甲虫(モチーフ: ヘラクレスオオカブト。調べた事: 胸の背(前胸背板)が一番硬く、そこから伸びる長い胸角は先が下へ反り、
    下に栗色の毛が生える。頭の角は上へ反り、背に歯が並び、胸角と挟む形。頭・胸・脚は黒い光沢、前翅はオリーブから黄土色に黒い斑点、
    真ん中の合わせ目は黒い。触角は先が櫛状。脚は 3 対とも胸から出る。飛ぶ時は前翅を高く持ち上げて後翅をはばたかせ、体をほとんど立てる。
    モンハンの甲虫の大型(ゲネル・セルタス)からは、重い戦車のような体・ゆっくり重い突進・体ごとぶつける振り回し・口からの粘液の噴射・
    仲間を呼ぶ分泌の形と、部位ごとに区切った硬い殻の読みやすい輪郭を借りる。形は写さない)。
    骨: body(中・後胸)> pronotum(前胸背板)> 胸角 horn_p1〜3、body > head > 頭角 horn_c1〜2・大あご mandible_*・触角 antenna_*(> antenna_club_*)、
    body > abdomen(> abd_tip)、body > 前翅 elytra_*、body > 後翅 wing_*(> wing_tip_*)、body > coxa > femur > tibia(> tarsus)。
    女王だけファンタジーの要素(コンセプト「森に呑まれた神殿の主」): 前翅が苔むした神殿の石組みに置き換わり、目地と刻印が光る。
    前翅の上に折れた柱・柱頭・崩れた屋根の欠片が立ち、柱と角から蔓が垂れる。胸の盾の後ろに小さな大樹が根を張る(骨 tree。待機で揺れる)。"""
    P = BEETLES[name]
    k = P['k']
    queen = name == 'beetle_queen'
    scarab = P.get('scarab', False)
    m = Model()
    BLACK, SHELL, HORN, EYE, BELLY, FUR, WING, SPOT, GLOW, DARK, RUNE, TSTONE, TSTONE_D, MOSS, BARK, LEAF = range(16)
    mats = {BLACK: ('hide', (34, 30, 36) if queen else (40, 44, 38)), SHELL: ('hide', (176, 150, 72) if queen else (150, 128, 70)),
            HORN: ('hide', (46, 40, 44) if queen else (52, 54, 46)), EYE: ('eye', (255, 170, 60)), BELLY: ('hide', (62, 50, 58) if queen else (58, 56, 50)),
            FUR: ('fur', (150, 92, 50)), WING: ('glow', (214, 220, 200)), SPOT: ('flat', (30, 26, 24)), GLOW: ('glow', (255, 170, 70)), DARK: ('hide', (24, 20, 24)),
            RUNE: ('glow', (214, 240, 140)), TSTONE: ('stone', (150, 146, 128)), TSTONE_D: ('stone', (104, 102, 92)),
            MOSS: ('moss', (78, 116, 50)), BARK: ('wood', (92, 66, 42)), LEAF: ('moss', (60, 124, 54))}
    COIN, COIN_D, WISH = 16, 17, 18
    if scarab:
        mats.update({BLACK: ('metal', (58, 50, 40)), SHELL: ('metal', (118, 92, 44)), HORN: ('metal', (70, 60, 44)), BELLY: ('hide', (52, 44, 36)),
                     DARK: ('metal', (40, 34, 28)), EYE: ('eye', (255, 200, 90)), COIN: ('metal', (226, 184, 72)), COIN_D: ('metal', (168, 128, 44)),
                     WISH: ('glow', (255, 222, 120))})
    if queen:
        SHELL = TSTONE                                          # 前翅は神殿の石組み
    B = lambda part, mat, x, y, z, w, h, d: m.box(part, mat, x * k, y * k, z * k, w * k, h * k, d * k)
    Pt = lambda parent, off, name_: m.part(parent, tuple(c * k for c in off), name=name_)
    H = P['H']
    body = m.part(m.root, (0, 24 - H * k, 0), name='body')
    B(body, BLACK, -7, -4, -4, 14, 8, 8)                        # 中胸・後胸
    B(body, BELLY, -6, 3.5, -3.5, 12, 1, 7)                     # 胸の腹側
    # 前胸背板(一番硬い胸の盾)と胸角
    pro = Pt(body, (0, -2, -4), 'pronotum')
    B(pro, BLACK, -8, -5, -11, 16, 8, 11)
    B(pro, BLACK, -9, -3, -9, 18, 5, 7)                         # 横のふくらみ
    B(pro, DARK, -3, -6, -10, 6, 1, 8)                          # 背の稜線
    if scarab:
        # 糞虫の胸の盾は丸く低い。角は無い(動きの骨だけ置く)
        hp1 = Pt(pro, (0, -4, -10), 'horn_p1')
        hp2 = Pt(hp1, (0, 0.5, -9), 'horn_p2')
        Pt(hp2, (0, 1.0, -8), 'horn_p3')
        B(pro, BLACK, -7, -6, -10, 14, 1.5, 9)                  # 盾の丸み
    else:
        hp1 = Pt(pro, (0, -4, -10), 'horn_p1')
        B(hp1, HORN, -2, -2, -9, 4, 4, 9)
        B(hp1, HORN, -3.5, 1, -6, 1.5, 2, 2)                        # 胸角の付け根の横の歯
        B(hp1, HORN, 2, 1, -6, 1.5, 2, 2)
        hp2 = Pt(hp1, (0, 0.5, -9), 'horn_p2')
        B(hp2, HORN, -1.5, -1.5, -8, 3, 3, 8)
        B(hp2, FUR, -1, 1.5, -7, 2, 1, 6)                           # 下の栗色の毛
        hp3 = Pt(hp2, (0, 1.0, -8), 'horn_p3')                      # 先は下へ反る
        B(hp3, HORN, -1, -1, -3, 2, 2, 3)
        B(hp3, HORN, -0.75, 0.5, -4.5, 1.5, 2, 1.5)
    # 頭(胸の盾の下)と頭角・大あご・触角
    head = Pt(body, (0, 1, -4), 'head')
    B(head, BLACK, -4, -3, -6, 8, 6, 6)
    B(head, DARK, -2.5, -1, -8, 5, 3, 2)                        # 頭楯
    if scarab:
        # 頭楯は平たい半円の鋤で、縁に 6 つの歯(砂を掘り、玉を作る道具)。頭角の骨は置くだけ
        hc1 = Pt(head, (0, -1, -8), 'horn_c1')
        Pt(hc1, (0, -3, -9), 'horn_c2')
        B(head, DARK, -6, -1.5, -10, 12, 1.5, 4)
        B(head, DARK, -4.5, -1.5, -11.5, 9, 1.5, 1.5)
        for q in range(6):
            B(head, HORN, -5.5 + q * 2.0, -1.2, -12.5 if 1 <= q <= 4 else -11, 1.0, 1.0, 1.0)
    else:
        hc1 = Pt(head, (0, -1, -8), 'horn_c1')                      # 頭角: 前へ伸びて上へ反る(段で反りを作る)
        B(hc1, HORN, -1.5, -1.5, -5, 3, 3, 5)
        B(hc1, HORN, -1.25, -3, -9, 2.5, 3, 4)
        hc2 = Pt(hc1, (0, -3, -9), 'horn_c2')
        B(hc2, HORN, -1, -2.5, -4, 2, 3, 4)
        B(hc2, HORN, -0.75, -5, -6, 1.5, 3, 2)
        for zz in (-2.5, -5.5):
            B(hc1, HORN, -0.5, -2.5 if zz > -4 else -4, zz, 1, 1, 1)  # 背の歯
    for s_, sx in (('l', 1), ('r', -1)):
        mb = Pt(head, (sx * 2, 2, -7), 'mandible_' + s_)
        B(mb, DARK, -0.75 if sx > 0 else -1.25, -0.5, -3, 2, 1.5, 3)
        B(mb, DARK, -1.25 if sx > 0 else -0.25, -0.25, -4, 1.5, 1, 1.5)
        an = Pt(head, (sx * 3.5, -1, -6), 'antenna_' + s_)
        B(an, DARK, -0.4, -0.4, -4, 0.8, 0.8, 4)
        ac = Pt(an, (0, 0, -4), 'antenna_club_' + s_)
        for q in range(3):                                      # 櫛状の先
            B(ac, DARK, -1 + q * 0.75 - 0.4, -1.2, -1.2, 0.5, 2.4, 1.2)
    # 腹と腹の先(分泌の腺が光る)
    abd = Pt(body, (0, 0, 4), 'abdomen')
    B(abd, BLACK, -7, -3, 0, 14, 7, 14)
    for q in range(4):
        B(abd, BELLY, -6.5 + q * 0.5, 3.5, 1 + q * 3.3, 13 - q, 0.8, 3)   # 腹の節
    tip = Pt(abd, (0, 0, 14), 'abd_tip')
    B(tip, BLACK, -5, -2, -1, 10, 5, 4)
    B(tip, GLOW, -2, 2.2, 0, 4, 0.8, 2.5)
    # 前翅(背の合わせ目から左右へ。縁は下へ回り込む)と後翅(前翅の下に畳む)
    for s_, sx in (('l', 1), ('r', -1)):
        el = Pt(body, (0, -4.5, -3.5), 'elytra_' + s_)
        x0 = 0 if sx > 0 else -8.5
        B(el, SHELL, x0, -1.5, 0, 8.5, 2, 19.5)
        B(el, SHELL, (7.5 if sx > 0 else -9), -0.5, 1, 1.5, 3.5, 17.5)     # 縁の折れ
        B(el, SHELL, x0 + (1 if sx > 0 else 1.5), -2.2, 2, 6, 1, 14)        # 背のふくらみ
        B(el, SHELL, x0 + 1, -1, 19.5, 6.5, 1.5, 1.5)                        # 先の丸み
        B(el, DARK, -0.4 if sx > 0 else -0.6, -1.7, 0, 1, 0.4, 19.5)        # 合わせ目
        wg = Pt(body, (sx * 1, -4.2, -1), 'wing_' + s_)
        B(wg, WING, 0 if sx > 0 else -7, -0.15, 0, 7, 0.3, 9)
        wt = Pt(wg, (0, 0, 9), 'wing_tip_' + s_)
        B(wt, WING, 0 if sx > 0 else -6.5, -0.15, 0, 6.5, 0.3, 9)
    # 脚 6 本(腿節は平たく太く、脛節の外に歯、跗節は節と爪)
    tips = {}
    for s_, sx in (('l', 1), ('r', -1)):
        for i, L in enumerate(BEETLE_LEGS):
            kk = s_ + str(i)
            ax, ay, az = L['at']
            Lf, Lt, La, up = L['Lf'], L['Lt'], L['La'], L['up']
            rise = (H - ay) + Lf * math.sin(rad(up))
            down = math.degrees(math.asin(min(1.0, rise / (Lt + La))))
            cx = m.part(body, (sx * ax * k, ay * k, az * k), (0, sx * rad(L['fan']), 0), name='coxa_' + kk)
            B(cx, BLACK, -1.5, -1.5, -1.5, 3, 3, 3)
            fe = m.part(cx, (0, 0, 0), (0, 0, -sx * rad(up)), name='femur_' + kk)
            B(fe, BLACK, 0 if sx > 0 else -Lf, -1.25, -1.5, Lf, 2.5, 3)
            if queen and i > 0:                                                # 腿の上の苔
                B(fe, MOSS, (Lf * 0.3 if sx > 0 else -Lf * 0.8), -1.75, -1.2, Lf * 0.5, 0.5, 2.4)
            ti = m.part(fe, (sx * Lf * k, 0, 0), (0, 0, sx * rad(up + down)), name='tibia_' + kk)
            B(ti, BLACK, 0 if sx > 0 else -Lt, -1, -1, Lt, 2, 2)
            for q in (0.35, 0.6, 0.85):                                        # 脛の歯
                B(ti, DARK, (q * Lt if sx > 0 else -q * Lt - 1), -1.6, -0.4, 1, 0.8, 0.8)
            ta = Pt(ti, (sx * Lt, 0, 0), 'tarsus_' + kk)
            for q in range(3):
                B(ta, DARK, (q * La / 3 if sx > 0 else -(q + 1) * La / 3), -0.6 + q * 0.1, -0.6 + q * 0.1, La / 3, 1.2 - q * 0.2, 1.2 - q * 0.2)
            B(ta, DARK, (La - 0.5 if sx > 0 else -La - 0.5), -0.3, -0.9, 1, 0.6, 0.6)   # 爪
            B(ta, DARK, (La - 0.5 if sx > 0 else -La - 0.5), -0.3, 0.3, 1, 0.6, 0.6)
            tips[kk] = (sx * (Lt + La) * k, 0.0, 0.0)
    m.tips = tips
    if queen:
        # ファンタジーの要素(依頼者の指示 2026-11-13: コンセプトに沿ったありえない姿)。森に呑まれた神殿の主:
        # 前翅そのものが苔むした神殿の石組みになり、その上に折れた柱と崩れた屋根の欠片が立つ。胸の盾の後ろには小さな大樹が根を張り、
        # 根が殻を伝って垂れる。柱と胸角から蔓が垂れる。前翅の目地と刻印は森の魔力で光る(デカール)。
        def pillar(parent, px, pz, h, cap, lean):
            c = m.part(parent, (px * k, -2 * k, pz * k), (rad(lean[0]), 0, rad(lean[1])))
            B(c, TSTONE_D, -1.75, -1, -1.75, 3.5, 1, 3.5)                      # 台座
            B(c, TSTONE, -1.1, -1 - h, -1.1, 2.2, h, 2.2)                      # 柱身
            B(c, TSTONE_D, -1.15, -1 - h * 0.55, -1.15, 2.3, 0.6, 2.3)         # 継ぎ目
            if cap:
                B(c, TSTONE_D, -1.75, -2 - h, -1.75, 3.5, 1, 3.5)              # 柱頭
            else:
                B(c, TSTONE, -0.6, -1.8 - h, -0.4, 1.4, 0.8, 1.2)              # 折れた先
            B(c, MOSS, -1.2, -1 - h * 0.3, -1.2, 0.5, h * 0.3, 2.4)            # 柱を這う苔
            return c
        for s_, sx in (('l', 1), ('r', -1)):
            el = [c for c in body.children if c.name == 'elytra_' + s_][0]
            for (px, pz, h, cap, lean) in (((4.2, 4, 10, True, (6, -sx * 4)), (4.6, 14.5, 6, False, (-8, sx * 6))) if sx > 0 else
                                           ((4.4, 8, 7, False, (4, sx * 8)), (4.0, 16.5, 9, True, (-5, -sx * 3)))):
                pl = pillar(el, px * sx, pz, h, cap, lean)
                for q in range(2):                                             # 柱から垂れる蔓
                    B(pl, LEAF, (-1.3 if q else 0.9), -1 - h * 0.9, (0.9 if q else -1.3), 0.4, h * (0.55 if q else 0.8), 0.4)
            # 崩れた屋根の欠片(段の付いた石板。右の前翅の柱の上に斜めに乗る)
            if sx < 0:
                rf = m.part(el, (-4.2 * k, -11 * k, 8 * k), (rad(-6), 0, rad(14)))
                B(rf, TSTONE_D, -4, -1, -2.5, 7, 1, 5)
                B(rf, TSTONE, -3.2, -2, -2, 5.4, 1, 4)
                B(rf, TSTONE, -2.2, -3, -1.5, 3.4, 1, 3)
                B(rf, MOSS, -2.4, -3.4, -1.2, 2.6, 0.4, 2.4)
            # 石組みの上の苔の塊と、殻の縁から垂れる蔓
            for (px, pz, w, d) in ((2.5, 1.5, 4, 3), (5.5, 10, 3, 4), (2, 18, 4, 2)):
                B(el, MOSS, (px if sx > 0 else -px - w), -2.6, pz, w, 0.5, d)
            for pz in (3, 9, 15):
                B(el, LEAF, (8.6 if sx > 0 else -9.0), 0.5, pz, 0.4, 4 + (pz % 4), 0.4)
        # 胸の盾の後ろに根を張る小さな大樹(根が盾の両肩を伝って垂れる)
        tree = Pt(pro, (0, -5, -2), 'tree')
        B(tree, BARK, -1.5, -9, -1.5, 3, 9, 3)                                  # 幹
        B(tree, BARK, -0.8, -12, -0.8, 1.6, 3, 1.6)
        for (rx, rz, ry, ang) in ((1, 0, 0, -50), (-1, 0, 0, 50), (0, 1, 30, 0), (0, -1, -30, 0)):   # 根
            rt = m.part(tree, (rx * 1.2 * k, 0, rz * 1.2 * k), (rad(rz * 55), 0, rad(ang)))
            B(rt, BARK, -0.6, -0.6, -0.6, 1.2, 6, 1.2)
        for (bx, by, ang) in ((1, -7, -55), (-1, -9, 50)):                       # 枝
            br = m.part(tree, (bx * 1 * k, by * k, 0), (0, 0, rad(ang)))
            B(br, BARK, -0.5, -5, -0.5, 1, 5, 1)
        B(tree, LEAF, -6, -17, -5, 12, 5, 10)                                  # 樹冠
        B(tree, LEAF, -4.5, -19.5, -3.5, 9, 2.5, 7)
        B(tree, LEAF, -7.5, -15, -3, 2, 2.5, 6)
        B(tree, LEAF, 5.5, -15.5, -2.5, 2, 2.5, 5)
        B(tree, LEAF, -3, -13, -6, 6, 1.5, 1.5)
        for sx in (1, -1):                                                     # 盾の肩を伝う根
            B(pro, BARK, sx * 4 - 0.6, -5.4, -4, 1.2, 0.6, 5)
            B(pro, BARK, sx * 7.4 - 0.6, -5, -5, 1.2, 4, 1.2)
            B(pro, MOSS, sx * 5 - 2, -5.4, -9, 4, 0.5, 3)
        # 胸角から垂れる蔓
        B(hp2, LEAF, -0.2, 1.5, -5, 0.4, 5, 0.4)
        B(hp2, LEAF, 1.0, 1.5, -2, 0.4, 3.5, 0.4)
    scarab_glow = []
    if scarab:
        # ファンタジーの要素(コンセプト「渇きと硬貨」): 遺跡の硬貨を丸めて玉にするうちに、硬貨が前翅へ食い込んで殻の一部になった。
        # 前翅の筋(条溝)に沿って硬貨が並び、縁の金が光る。転がす玉は古い硬貨が溶け合った金の塊で、継ぎ目から願いの光が漏れる。
        for s_, sx in (('l', 1), ('r', -1)):
            el = [c for c in body.children if c.name == 'elytra_' + s_][0]
            for q in range(3):                                                 # 条溝
                B(el, DARK, (1.5 + q * 2.4 if sx > 0 else -2.5 - q * 2.4), -2.3, 2, 0.5, 0.4, 16)
            for (px, pz) in ((3.0, 4.5), (5.5, 9.5), (3.0, 14.5)):             # 食い込んだ硬貨
                B(el, COIN, (px - 1.5 if sx > 0 else -px - 1.5), -2.6, pz - 1.5, 3, 0.6, 3)
                B(el, COIN_D, (px - 0.7 if sx > 0 else -px - 0.7), -2.9, pz - 0.7, 1.4, 0.4, 1.4)
                scarab_glow.append((WISH, el, (px - 0.4 if sx > 0 else -px - 0.4), -3.0, pz - 0.4, 0.8, 0.3, 0.8))
        r = SCARAB_BALL_R
        ball = Pt(m.root, (0, 0, 0), 'ball_at')
        ball.off = (0, 24 - r * k, -(14.5 + r) * k)
        bl = Pt(ball, (0, 0, 0), 'ball')
        # 90 度回しても同じ形(x 軸まわり): 芯と、上下・前後へ同じに張り出す板
        B(bl, COIN, -r, -r * 0.72, -r * 0.72, 2 * r, r * 1.44, r * 1.44)
        B(bl, COIN_D, -r * 0.86, -r, -r * 0.5, r * 1.72, 2 * r, r)
        B(bl, COIN_D, -r * 0.86, -r * 0.5, -r, r * 1.72, r, 2 * r)
        for (yy, zz) in ((-1, 0), (1, 0), (0, -1), (0, 1)):                     # 継ぎ目の願いの光(4 面に同じに)
            w_, h_, d_ = 1.5 * r, (0.06 * r if yy else 0.1 * r), (0.1 * r if yy else 0.06 * r)   # 継ぎ目の細い光の筋(面を横切る)
            scarab_glow.append((WISH, bl, -w_ / 2, (yy * r * 1.01 - h_ / 2 if yy else 0.2 * r), (zz * r * 1.01 - d_ / 2 if zz else 0.2 * r), w_, h_, d_))
            for (cx, cy) in ((-0.4, -0.35), (0.35, -0.3), (-0.1, 0.5)):        # 面に浮く硬貨の縁
                c2 = 0.26 * r
                if yy: B(bl, COIN, cx * r - c2 / 2, yy * r * 1.0 - (0.06 * r if yy > 0 else 0), cy * r - c2 / 2, c2, 0.06 * r, c2)
                else: B(bl, COIN, cx * r - c2 / 2, cy * r - c2 / 2, zz * r * 1.0 - (0.06 * r if zz > 0 else 0), c2, c2, 0.06 * r)
            c_ = 0.24 * r
            for xs in (-1, 1):                                                   # 両脇の面に埋まった硬貨
                B(bl, COIN, (-r * 1.04 if xs < 0 else r * 1.04 - 0.1 * r), (yy * r * 0.55 - c_ / 2), (zz * r * 0.55 - c_ / 2), 0.1 * r, c_, c_)
    decals = [(EYE, head, -4.2, -2, -5, 0.4, 2, 2), (EYE, head, 3.8, -2, -5, 0.4, 2, 2)]
    if queen:
        # 前翅の石組みの光る目地(横の目地と、段ごとにずらした縦の目地)と、柱の刻印・胸の稜線の筋
        for s_, sx in (('l', 1), ('r', -1)):
            el = [c for c in body.children if c.name == 'elytra_' + s_][0]
            x0 = 0.6 if sx > 0 else -8.1
            for q, z in enumerate((5, 10, 15)):
                decals.append((RUNE, el, x0, -2.25, z, 7.5, 0.3, 0.4))
                zx = (3 if q % 2 else 5.5)
                decals.append((RUNE, el, (zx if sx > 0 else -zx - 0.4), -2.25, z - 4.6, 0.4, 0.3, 4.2))
            decals.append((RUNE, el, (8.95 if sx > 0 else -9.35), 0, 2, 0.3, 1, 15))   # 縁の刻印
        decals.append((RUNE, pro, -0.5, -6.1, -9, 1, 0.3, 7))
    decals = [(mt, pp, x * k, y * k, z * k, w * k, h * k, d * k) for (mt, pp, x, y, z, w, h, d) in decals + scarab_glow]
    # 前翅の黒い斑点(左右で違う位置)
    for s_, sx in (('l', 1), ('r', -1)):
        el = [c for c in body.children if c.name == 'elytra_' + s_][0]
        for q in range(0 if scarab else 5 if queen else 3):
            px = (1.5 + 5 * Noise_rand(q, 3 if sx > 0 else 7)) * sx - (1 if sx < 0 else 0)
            pz = 2 + 16 * Noise_rand(q, 5 if sx > 0 else 9)
            decals.append((SPOT, el, px * k, -2.4 * k, pz * k, 1.2 * k, 0.4 * k, 1.2 * k))
    return m, mats, P['hurt'] * (1 if queen else 1), decals


# ================================================================== グラシエ山脈(P4。Lv30〜40)
# 雑魚 6 = 霜牙狼・氷角の岩羊・雪豹・霜の精・凍った鍵守り・鍵狩りの傭兵、精鋭 2 = 氷背の大猿・傭兵の隊長(依頼者の決定 2026-11-14: 案 A「氷と封印」)。
# 見た目のファンタジーの部分は、地域の主題(氷の砦と封印の鍵、硬貨で願いを買う盗賊)から決める(CLAUDE.md「モンスターを作る時」)。
# 調べたこと(実物の体と動き。2026-11 に Web と図鑑の知識で):
# - 冬の狼(シンリンオオカミの北の群れ・ホッキョクオオカミ): 冬毛は白から淡い灰、首と肩の毛が長く厚い。群れで獲物を囲み、先頭が吠えて仲間を呼ぶ。
#   体と骨は平原狼と同じ(`wolf`)。モンハンの近いもの: ベリオロス(氷の牙が体から突き出す竜。牙を折ると弱る)、ドスバギィ(群れの頭が眠りの息で仲間を呼ぶ)。
#   借りる考え方: 体から突き出した氷の牙を遠目で分かる大きさにする、群れの頭の遠吠えで仲間が来る。形は写さない。
#   霜牙狼のファンタジー: 砦の冷気を吸った狼の肩・背・腰から氷の牙が毛を割って生え、前へ反る。尾の先は氷柱、喉に霜の房と氷柱、目が淡く光る。
# - アイベックス(アルプスアイベックス): 雄は体の長さほどの太い角が後ろへ弧を描き、前の面に節の畝が並ぶ。顎に髭。崖の急な岩を跳んで登る。
#   雄どうしは後ろ脚で立ち上がり、頭から打ち下ろしてぶつかる。冬毛は灰褐色、胸と脚の前は濃い。モンハンの近いもの: ケルビ(角を構えて頭突き)、
#   ドドブランゴ(雪山で突進して雪を巻き上げる)。借りる考え方: 角を構える合図・真っ直ぐの突進と壁にぶつかった後の隙。形は写さない。
#   氷角の岩羊のファンタジー: 角が根元から先へ氷の柱に置き換わり、節の畝が氷、芯が光る。背に霜の殻の板が鱗のように重なる。髭に氷柱。
# - ユキヒョウ: 淡い灰白の毛に黒い輪の斑(ロゼット)、体の長さほどの太く長い尾(岩場で釣り合いを取り、寝る時は顔に巻く)、短い鼻面と張った頬、小さく丸い耳。
#   崖の上から待ち伏せて跳びかかる(体の 6 倍を跳ぶ)。骨は狼と同じ約束(猫らしさは頭・耳・尾・毛色で出す)。モンハンの近いもの: ベリオロス
#   (氷の地で尾を振り回す・跳びかかる)、ナルガクルガ(尾の棘を振り回す・跳びかかり)。借りる考え方: 尾を薙ぐ前に体をひねる合図・跳びかかりの後の隙。
#   雪豹のファンタジー: 尾の先の半分が氷の鞭に置き換わり、節ごとに外へ向いた棘と光る芯。斑紋は毛に埋まった氷の欠片。
# - 霜の精(実物の無い精霊。手掛かり = 雪の結晶の六角の形と、霜の花(フロストフラワー: 薄い氷の上に花のように育つ霜)):
#   凍った願いの欠片が花の形に固まった精。骨は迷い火と同じ。モンハンの近いもの: 無し(小さな浮遊の精霊は迷い火と同じ考え方: 遅い弾と溜めの爆発)。
#   霜の精のファンタジー: 光る芯の周りに氷晶の花弁 6 枚、先に光る棘、上に雌しべの氷の柱、下に氷柱の鎖、周りを回る雪の結晶。
# - 凍った鍵守り(手掛かり = 氷河から出る昔の人(アイスマン)・中世の大兜と板金の甲冑・城の大きな鍵と鍵束を預かる鍵番):
#   封印の鍵を預かった番人が自ら氷に籠もった姿。重い二足は若木の番兵と同じ骨(動きを共用)。モンハンの近いもの: 無し(人型の重い番人。
#   借りる考え方は若木の番兵と同じ: 長い振りかぶりの叩きつけ・離れた相手の足元への地面の技)。
#   鍵守りのファンタジー: 甲冑の継ぎ目を内側から氷が突き破り、左肩と背に大きな氷晶の房、兜の上に氷の冠、胸に光る鍵穴、右手に体ほどの鍵。
# - 鍵狩りの傭兵(手掛かり = 冬山の傭兵・猟師の装い(頭巾・毛皮の襟・長い外套・長靴)、鎖鎌・引っかけ鉤の投げ方(頭上で回して投げ、手繰る)):
#   硬貨の買い手に雇われ、封印の鍵を狩る人。人の骨と人の歩き・走り。モンハンの近いもの: 無し(人の敵。借りる考え方 = 鉤を回す長い合図と、
#   投げた後の手繰りの隙)。傭兵のファンタジー: 買い手の硬貨が左の前腕を食い破り、硬貨の鱗の腕になり継ぎ目と手の甲の硬貨が金に光る。
# - 氷背の大猿(手掛かり = ニホンザル(雪の中で暮らす猿。白い長毛)・ゴリラ(厚い胸・長い腕・拳で地面を叩く威嚇・胸を張って吼える)・雪男の伝承):
#   モンハンの近いもの: ドドブランゴ(雪山の大猿。雪玉を投げる・叩きつけ・咆哮で手下を呼ぶ)、ラージャン(拳の叩きつけ)。借りる考え方:
#   両の拳を頭上で組む長い合図 → 叩きつけの円、投げる前に腕を大きく引く、咆哮の間は無防備。骨はゴブリン(類人猿の二足)と同じで大きくして使う。
#   大猿のファンタジー: 背の毛が氷河に置き換わり、背骨に沿って氷の板が重なる尾根(継ぎ目が光る)、両の拳が氷の塊に包まれ指の節から棘、肩から氷晶。
# - 傭兵の隊長(手掛かり = 傭兵団の頭(兜・胸当て・毛皮の外套・長剣)、指笛で仲間を呼ぶ):
#   モンハンの近いもの: 無し(人の敵。群れの頭が仲間を呼ぶ考え方はドスジャギィ等の「頭が吼えて子分を呼ぶ」)。骨と動きは傭兵と同じで少し大きく。
#   隊長のファンタジー: 硬貨の侵食が深く、左腕から左肩・左の頬まで硬貨の鱗、左目だけが金に光る。額に買い手の硬貨の紋。


def frost_wyvern():
    """氷晶の飛竜(氷の砦の主。Lv40。依頼者の決定 2026-11-14: 案 B「氷晶の飛竜」)。モデルと動きは tools/dragon/gen_frost_wyvern.py が書く(この表の外)。
    依頼者の指示: Modular Staves(依頼者の別の MOD)の財宝を守る龍ファフニール、Ice and Fire の竜、イヴェルカーナの形と動きを参考にして作る。
    - ファフニール(依頼者の MOD): 骨組み(翼 = 前脚、指を扇に開いて膜を張る、首 4 節・尾 6 節、獣の逆関節の後脚)・翼の向きの計算(dragon_rig)・
      動きの部品(歩き・噛みつき・尾・翼の突風・息の溜めと息・咆哮・滑空・死)をそのまま写し、形を作り替えた。
    - Ice and Fire(LGPL-3.0): 竜の考え方(羽ばたきの周期、扇に開く指、飛ぶ時に脚を後ろへ流す、息の溜めで首を引く)。コードと素材は写さない
      (ファフニールの作りが既にこの考え方を取り込んでいる)。
    - イヴェルカーナ(モンハン。カプコン): 調べた事 = 氷を纏う古龍。頭・翼・尾が弱点で壊せる。尾の突きを 2〜3 回続け、体を横へ向けて尾を持ち上げるのが合図。
      足元へ息を吐くと氷柱が輪になって内から外へ突き出す(怒ると広がる)。息は真っ直ぐと薙ぎ払い。氷の塊を降らせる・氷の壁。飛ぶのは息・回転の尾・長い突きの時だけ。
      大技(絶対零度)は溜めてから広い範囲を凍らせる。形・名前・絵は写さず、技の流れと合図の考え方だけを借りる。
    - モチーフの実物: コウモリの翼(指の骨の間に膜)、ユキヒョウの白と灰の毛色、氷の結晶(六角の柱)。
    - ファンタジーの要素(コンセプト「鍵守りと契り、砦の地下で封印の鍵を守る」): 翼の膜が氷晶の板に置き換わり封印の紋が光る、背と首と尾から氷の結晶が鱗を割って生える、
      頭に高さの違う 9 本の氷の棘の冠、尾の先が封印の鍵の形の氷塊(軸・2 本の歯・持ち手の輪、芯が光る)。
    """
    raise SystemExit('tools/dragon/gen_frost_wyvern.py を使う')


def Noise_rand(i, seed):
    """斑点の位置の決まった乱数(0〜1)。"""
    return ((i * 73856093) ^ (seed * 19349663)) % 1000 / 1000.0


def beetle_anims(mob):
    """甲虫の動き(Insect の数値の逆運動学)。歩きと走りは三脚歩行: 左前・右中・左後 と、その逆の 3 本が半周期ずれる。
    待機は触角と大あごが小さく動き、腹がゆっくり脈打つ。突き上げは前胸を曲げて胸角と頭角で挟み上げる(ヘラクレスの闘い方)。
    角の薙ぎは体ごと振る(重い体のぶつけ)。飛ぶ時は前翅を高く持ち上げ、後翅を開いてはばたき、体を起こす。"""
    P = BEETLES[mob]
    queen = mob == 'beetle_queen'
    ins = Insect(os.path.join(ASSETS, 'geo/entity', mob + '.geo.json'), beetle(mob)[0].tips)
    A_ = ('l0', 'r1', 'l2')
    ph = {k: (0.0 if k in A_ else 0.5) + 0.03 * int(k[1]) for k in Insect.LEGS}
    sz = P['H'] * P['k'] / 4.0
    belly_drop = (P['H'] - 4.5) * P['k']

    def face(pose, mand=0.0, ant=0.0, ant_y=0.0):
        """大あごの開き(度)・触角の起き(度)と左右の振り。"""
        pose.r('mandible_l', y=-mand).r('mandible_r', y=mand)
        pose.r('antenna_l', x=-ant, y=-12 - ant_y).r('antenna_r', x=-ant, y=12 + ant_y)
        pose.r('antenna_club_l', y=-10 - ant * 0.3).r('antenna_club_r', y=10 + ant * 0.3)
        return pose

    def wings(pose, o, buzz=0.0, unfold=None):
        """前翅を持ち上げて開き(o: 0〜1)、後翅を横へ広げる(unfold: 先の開き 0〜1)。buzz: 後翅のはばたき(度)。"""
        u = o if unfold is None else unfold
        pose.r('elytra_l', z=-62 * o, x=-18 * o, y=-10 * o).r('elytra_r', z=62 * o, x=-18 * o, y=10 * o)
        pose.r('wing_l', z=-70 * o - buzz, y=-35 * u, x=-10 * u).r('wing_r', z=70 * o + buzz, y=35 * u, x=-10 * u)
        pose.r('wing_tip_l', y=-30 * u, z=-buzz * 0.4).r('wing_tip_r', y=30 * u, z=buzz * 0.4)
        return pose

    def tucked(sc=0.55, up_=0.0):
        """脚を体へ寄せて持ち上げる(飛ぶ・殻にこもる)。"""
        tg = {}
        for k in Insect.LEGS:
            h = ins.home[k]
            tg[k] = (h[0] * sc, up_, h[2] * (0.6 + 0.4 * sc))
        return tg

    def lifted(targets, legs, up_, fwd=0.0, out=0.0):
        for k in legs:
            h = ins.home[k]
            side = 1 if h[0] > 0 else -1
            targets[k] = (h[0] + side * out, up_, h[2] - fwd)
        return targets

    def idle(t):
        br = S(t, 2.8)
        pose = Pose().p('body', y=0.12 * br * sz).r('head', x=2 * S(t, 3.6), y=4 * S(t, 5.6)).r('pronotum', x=1.5 * S(t, 3.6))
        pose.r('abdomen', x=1.2 * br).r('abd_tip', x=3 * S(t, 1.4))
        face(pose, 6 + 6 * max(0.0, S(t, 1.2)), 6 * S(t, 0.9), 8 * S(t, 2.2, ph=0.3))
        if queen:
            pose.r('tree', z=1.5 * S(t, 2.8), x=1.0 * S(t + 0.7, 2.8))   # 背の大樹がゆっくり揺れる
        ins.place(pose)
        return pose

    def body_walk(amp, sway):
        def f(pose, p):
            pose.p('body', y=-amp * sz * abs(math.cos(2 * math.pi * p))).r('body', y=sway * math.sin(2 * math.pi * p))
            pose.r('head', y=-sway * 0.8 * math.sin(2 * math.pi * p)).r('abdomen', y=-sway * 0.6 * math.sin(2 * math.pi * p))
            face(pose, 4, 4 * math.sin(4 * math.pi * p), 0)
        return f

    if not queen:
        # 歩き: 1.4 ブロック/秒。周期 0.36 秒・歩幅 8px・接地率 0.58。走り: 3.3 ブロック/秒。周期 0.17 秒・歩幅 9px・接地率 0.5
        WL, WS, WD, RL, RS, RD, lift_w, lift_r, run_min = 0.36, 8.0, 0.58, 0.17, 9.0, 0.5, 1.2, 1.4, 2.2
    else:
        # 歩き: 1.3 ブロック/秒。周期 0.75 秒・歩幅 15.6px・接地率 0.6。走り: 3.0 ブロック/秒。周期 0.5 秒・歩幅 24px・接地率 0.5
        WL, WS, WD, RL, RS, RD, lift_w, lift_r, run_min = 0.75, 15.6, 0.6, 0.5, 24.0, 0.5, 3.6, 4.8, 2.0
    walk = ins.gait(WL, WS, WD, ph, body=body_walk(0.2, 2.0), lift=lift_w)
    run = ins.gait(RL, RS, RD, ph, body=body_walk(0.35, 3.0), lift=lift_r)

    def gore(t):  # 頭を下げ前胸を起こして角を開き、体ごと前へ出ながら前胸を閉じて挟み上げる
        p_, k = phase(t, mob, 'gore')
        if p_ == 'wind': d, f = sm(k), 0.0
        elif p_ == 'act': d, f = 1 - sm(min(1, k * 2)), sm(min(1, k * 2))
        else: d, f = 0.0, 1 - sm(k)
        pose = Pose().p('body', y=-0.8 * sz * d, z=0.8 * sz * d - 1.6 * sz * f).r('body', x=8 * d - 12 * f)
        pose.r('head', x=24 * d - 30 * f).r('pronotum', x=-16 * d + 10 * f).r('horn_p2', x=-6 * d + 6 * f).r('horn_c1', x=8 * d - 10 * f)
        face(pose, 18 * d, 10 * d)
        ins.place(pose)
        return pose

    def sweep(t):  # 体を横へ引いてから、体ごと大きく振り回す(角と体でぶつける)
        p_, k = phase(t, mob, 'sweep')
        if p_ == 'wind': w, f = sm(k), 0.0
        elif p_ == 'act': w, f = 1 - sm(min(1, k * 1.6)), sm(min(1, k * 1.6))
        else: w, f = 0.0, 1 - sm(k)
        pose = Pose().r('body', y=-24 * w + 30 * f, z=4 * w - 5 * f).r('head', y=-28 * w + 30 * f, x=8 * (w + f)).r('pronotum', y=-6 * w + 8 * f)
        pose.r('abdomen', y=14 * w - 20 * f)
        face(pose, 10 * (w + f), 6)
        ins.place(pose)
        return pose

    def charge(t):  # 角を前へ低く構え、触角を伏せて走る(脚は走りの周期)
        p_, k = phase(t, mob, 'charge')
        low = sm(k) if p_ == 'wind' else (1.0 if p_ == 'act' else 1 - sm(k))
        if p_ == 'act':
            pose = run(t)
        else:
            pose = Pose()
            ins.place(pose)
        pose.p('body', y=-0.6 * sz * low).r('head', x=20 * low).r('pronotum', x=6 * low)
        face(pose, 4, -20 * low, 10 * low)
        return pose

    def shell(t):  # 脚を縮めて体を伏せ、前胸の盾を下げて頭を隠す(殻にこもる)
        p_, k = phase(t, mob, 'shell')
        c = sm(k) if p_ == 'wind' else (1.0 if p_ == 'act' else 1 - sm(k))
        pose = Pose().p('body', y=-belly_drop * c).r('head', x=-14 * c).r('pronotum', x=10 * c)
        face(pose, 0, -24 * c, -10 * c)
        ins.place(pose, {k_: (v[0] * (1 - 0.15 * c), v[1], v[2]) for k_, v in tucked(0.85).items()})
        return pose

    def brood(t):  # 体を沈め、腹の先を上げて分泌を撒き、翅を細かく震わせて子を呼ぶ
        p_, k = phase(t, mob, 'brood')
        up_ = 1.0 if p_ == 'act' else (sm(k) if p_ == 'wind' else 1 - sm(k))
        sh = 0.4 * S(t, 0.12) * up_ if p_ == 'act' else 0.0
        pose = Pose().p('body', y=-1.2 * sz * up_, x=sh).r('abdomen', x=-10 * up_, z=3 * sh).r('abd_tip', x=-30 * up_)
        wings(pose, 0.15 * up_, 4 * S(t, 0.1) * up_, 0.0)
        face(pose, 8, 20 * up_)
        ins.place(pose)
        return pose

    def spray(t):  # 前胸と頭を持ち上げ、大あごを開いて口から粘る酸を前へ噴く(腹が脈打つ)
        p_, k = phase(t, mob, 'spray')
        c = sm(k) if p_ == 'wind' else (1.0 if p_ == 'act' else 1 - sm(k))
        pump = 0.5 + 0.5 * S(t, 0.2) if p_ == 'act' else 0.0
        pose = Pose().r('body', x=-8 * c).r('pronotum', x=-10 * c).r('head', x=-6 * c + 12 * pump * c).r('abdomen', x=4 * c - 4 * pump)
        face(pose, 30 * c, 16 * c)
        tg = lifted({}, ['l0', 'r0'], 1.5 * sz * c, 0.5 * sz * c)
        ins.place(pose, tg)
        return pose

    def slam(t):  # 中脚と後脚で立ち上がり、前脚を広げてから、体ごと叩きつける
        p_, k = phase(t, mob, 'slam')
        if p_ == 'wind': u, f = sm(k), 0.0
        elif p_ == 'act': u, f = 1 - sm(min(1, k * 3)), sm(min(1, k * 3))
        else: u, f = 0.0, 1 - sm(k)
        pose = Pose().p('body', y=1.6 * sz * u - 0.9 * sz * f).r('body', x=-26 * u + 6 * f).r('head', x=-10 * u + 16 * f).r('pronotum', x=-8 * u + 6 * f)
        face(pose, 24 * u, 20 * u)
        tg = lifted({}, ['l0', 'r0'], 4.5 * sz * u, 1.0 * sz * u, 1.5 * sz * u)
        ins.place(pose, tg)
        return pose

    def glide(t):  # 前翅を高く持ち上げて後翅を開き、体を起こして低く飛ぶ(進むのは Java)
        p_, k = phase(t, mob, 'glide')
        o = sm(k) if p_ == 'wind' else (1.0 if p_ == 'act' else 1 - sm(k))
        pose = Pose().p('body', y=2.0 * sz * o).r('body', x=-12 * o).r('head', x=18 * o).r('abd_tip', x=10 * o)
        wings(pose, o, 18 * S(t, 0.06) * o)
        face(pose, 4, -16 * o, 12 * o)
        ins.place(pose, tucked(0.55, 2.0 * sz * o) if o > 0.3 else None)
        return pose

    def dive(t):  # 翅を開き脚を畳んで飛び上がり、角を下へ向けて落ちる(体を持ち上げるのは Java)
        p_, k = phase(t, mob, 'dive')
        o = sm(k) if p_ == 'wind' else (1.0 if p_ == 'act' else 1 - sm(k))
        nose = sm(k) if p_ == 'act' else (1 - sm(k) if p_ == 'rec' else 0.0)
        pose = Pose().r('body', x=-14 * o + 34 * nose).r('head', x=20 * nose).r('pronotum', x=6 * nose)
        wings(pose, o, 20 * S(t, 0.06) * o)
        face(pose, 10 * nose, -20 * o)
        ins.place(pose, tucked(0.6, 1.0 * sz * o) if p_ == 'act' else None)
        return pose

    def roar(t):  # 前を起こして前翅を持ち上げ、後翅を震わせ、大あごを開いて触角を広げる威嚇
        p_, k = phase(t, mob, 'roar')
        o = sm(min(1, k * 4)) if p_ == 'act' else (1 - sm(k) if p_ == 'rec' else 0.0)
        pose = Pose().r('body', x=-12 * o).r('head', x=-20 * o).r('pronotum', x=-12 * o).r('abd_tip', x=-20 * o)
        wings(pose, 0.7 * o, 24 * S(t, 0.05) * o, 0.5 * o)
        face(pose, 32 * o, 28 * o, 14 * o)
        tg = lifted({}, ['l0', 'r0'], 2.5 * sz * o, 0.6 * sz * o, 1.0 * sz * o)
        ins.place(pose, tg)
        return pose

    def hold(pose, k):
        pose.p('body', y=-0.6 * sz * k).r('pronotum', x=-6 * k)
        face(pose, 14 * k, -10 * k)
        ins.place(pose)

    def collapse(pose, k, dead):
        # 腹から落ちて脚は外へ広がり、息絶えると脚を体の下へ縮める(崩れた姿のまま灰になる)
        c = sm(k)
        pose.p('body', y=-belly_drop * c).r('head', x=14 * c).r('pronotum', x=6 * c)
        face(pose, 20 * c * (1 - dead), -30 * c)
        tg = {}
        for kk in Insect.LEGS:
            h = ins.home[kk]
            spread = 1 + 0.15 * c - 0.55 * dead
            tg[kk] = (h[0] * spread, 2.0 * sz * dead, h[2] * spread)
        ins.place(pose, tg)
        return pose

    if P.get('scarab'):
        # 硬貨転がし: 歩きと走りの 1 周期で玉を 90 度転がす(玉は 90 度で同じ形なので繋ぎ目が出ない。前へ転がる向き)
        walk0, run0 = walk, run
        def walk(t, f=walk0): return f(t).r('ball', x=-90.0 * ((t / WL) % 1.0))
        def run(t, f=run0): return f(t).r('ball', x=-90.0 * ((t / RL) % 1.0))
        walk.miss, run.miss = getattr(walk0, 'miss', 0.0), getattr(run0, 'miss', 0.0)
    a = {'idle': sample(5.6, idle), 'walk': sample(WL, walk, step=WL / 24), 'run': sample(RL, run, step=RL / 24)}
    fns = dict(gore=gore, sweep=sweep, charge=charge, shell=shell, brood=brood, spray=spray, slam=slam, glide=glide, dive=dive, roar=roar)
    for mv in MOVES[mob]: a[mv] = sample(length(mob, mv), fns[mv], loop=False)
    a.update(reactions(hold=hold, collapse=collapse))
    gaits = [gait_entry('walk', WL, WS, 0.0), gait_entry('run', RL, RS, run_min)]
    checks = {'walk': (walk, WL, WS), 'run': (run, RL, RS)}
    return a, gaits, checks, {k: ('tibia_' + k, ins.tip[k]) for k in Insect.LEGS}

# ------------------------------------------------------------------ 胞子の茸人
def fungus():
    """胞子の茸人。短い脚で立つ茸: 太い柄の胴・大きな傘の頭・短い腕。傘の裏はひだ、上は白い斑点、胞子の袋がほのかに光る。"""
    m = Model()
    STEM, CAP, SPOT, GILL, EYE, ROOT, SPORE = range(7)
    mats = {STEM: ('skin', (214, 204, 176)), CAP: ('hide', (166, 66, 50)), SPOT: ('flat', (238, 230, 210)), GILL: ('cloth', (196, 168, 130)),
            EYE: ('eye', (190, 255, 120)), ROOT: ('hide', (120, 100, 76)), SPORE: ('glow', (206, 244, 120))}
    body = m.part(m.root, (0, 14.0, 0), name='body')
    m.box(body, STEM, -3, -2, -2.5, 6, 3, 5)
    feet = {}
    for s, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 1.8, 0, 0), (rad(-20), 0, 0), name='thigh_' + s)
        m.box(th, STEM, -1.5, -0.5, -1.5, 3, 4, 3)
        sh = m.part(th, (0, 4.0, 0), (rad(40), 0, 0), name='shin_' + s)
        m.box(sh, STEM, -1.5, -0.3, -1.5, 3, 4, 3)
        ft = m.part(sh, (0, 4.0, 0), (rad(-20), 0, 0), name='foot_' + s)
        m.box(ft, ROOT, -1.5, -0.07, -3, 3, 1, 4)
        feet[s] = ft
    torso = m.part(body, (0, -1.5, 0), (rad(6), 0, 0), name='torso')
    m.box(torso, STEM, -3.5, -7, -3, 7, 7, 6)
    head = m.part(torso, (0, -7, 0), name='head')                     # 傘
    m.box(head, GILL, -6, -1, -6, 12, 1, 12)
    m.box(head, CAP, -7, -4, -7, 14, 3, 14)
    m.box(head, CAP, -5, -6, -5, 10, 2, 10)
    m.box(head, CAP, -3, -7, -3, 6, 1, 6)
    sacs = m.part(head, (0, -6, 0), name='spores')                    # 傘の上の胞子の袋
    m.box(sacs, SPORE, -4, -1, 1, 2, 1, 2)
    m.box(sacs, SPORE, 2, -1, -3, 2, 1, 2)
    m.box(sacs, SPORE, -1, -2, -1, 2, 1, 2)
    arms = {}
    for s, sx in (('l', 1), ('r', -1)):
        a = m.part(torso, (sx * 4.0, -5.5, 0), (rad(-10), 0, 0), name='arm_' + s)
        m.box(a, STEM, -1, -0.5, -1, 2, 4, 2)
        fa = m.part(a, (0, 3.5, 0), (rad(-15), 0, 0), name='forearm_' + s)
        m.box(fa, STEM, -1, -0.2, -1, 2, 3, 2)
        m.box(fa, ROOT, -1.5, 2.5, -1.5, 3, 2, 3)                     # 根の塊の手
        arms[s] = fa
    ground_biped(m, body, 0.93)
    decals = [
        (EYE, torso, -2.5, -6, -3.2, 1, 2, 0.4), (EYE, torso, 1.5, -6, -3.2, 1, 2, 0.4),
        (ROOT, torso, -1, -3.5, -3.2, 2, 1, 0.4),                        # 口
        (SPOT, head, -5, -4.2, -5, 2, 0.4, 2), (SPOT, head, 2, -4.2, 3, 3, 0.4, 2), (SPOT, head, -3, -6.2, 1, 2, 0.4, 2),
        (SPOT, head, 1, -6.2, -4, 2, 0.4, 2), (SPOT, head, -7.2, -3, -2, 0.4, 2, 3), (SPOT, head, 6.8, -3, 1, 0.4, 2, 2),
        (SPOT, head, -2, -3, -7.2, 3, 2, 0.4), (SPOT, head, 3, -3, 6.8, 2, 2, 0.4),
        (ROOT, feet['l'], -1.5, 0.5, -3.2, 3, 0.4, 1), (ROOT, feet['r'], -1.5, 0.5, -3.2, 3, 0.4, 1),
    ]
    upright(m)                                                     # 人型は真っ直ぐ立つ(依頼者の指示 2026-11-19)
    return m, mats, 8.0, decals


def fungus_anims():
    """胞子の茸人の動き。短い脚でよちよち歩く: 骨盤を大きく傾け、体を左右へ揺らし、重い傘が遅れて揺れる。"""
    mob = 'spore_fungus'
    bp = Biped(Skel(fungus()[0]), heel=0.9, ball=1.8)

    def arms(pose, swing=0.0, bend=0.0, out=8.0):
        pose.r('arm_l', x=-swing, z=-out).r('forearm_l', x=-bend).r('arm_r', x=swing, z=out).r('forearm_r', x=-bend)
        return pose

    def stand(pose, dy=0.0, df=0.0, lean=0.0, feet=None):
        pose.p('body', y=dy, z=-df).r('torso', x=lean)
        bp.place(pose, feet)
        return pose

    def idle(t):
        br = S(t, 2.8)
        pose = stand(Pose(), dy=-0.2 + 0.15 * br, lean=1.5 * br)
        arms(pose, swing=3 * br, bend=8)
        pose.r('head', x=2 * S(t, 2.8, ph=0.15), z=3 * S(t, 5.6)).s('spores', 1 + 0.12 * S(t, 1.4))
        return pose

    # 歩き: 1.25 ブロック/秒。周期 0.6 秒・歩幅 12px・接地率 0.6
    WL, WS, WD = 0.6, 12.0, 0.6
    def walk_extra(pose, p, yw):
        arms(pose, swing=14 * math.cos(2 * math.pi * p), bend=12)
        pose.r('head', z=-6 * math.sin(2 * math.pi * (p - 0.12)), x=2 * math.cos(4 * math.pi * (p - 0.1)))
    walk = bp.gait(WL, WS, WD, lambda p: dict(dy=-0.8 + 0.3 * math.cos(4 * math.pi * (p - WD / 2)), lean=3),
                   lift=1.4, strike=10, toe_off=30, yaw=12, roll=8, sway=0.7, extra=walk_extra)

    def headbutt(t):  # 体を反らして傘を後ろへ引き、前へ倒れ込むように傘で打つ
        ph, k = phase(t, mob, 'headbutt')
        if ph == 'wind': b, f = sm(k), 0.0
        elif ph == 'act': b, f = 1 - sm(min(1, k * 2.5)), sm(min(1, k * 2.5))
        else: b, f = 0.0, 1 - sm(k)
        pose = stand(Pose(), dy=-0.6 * b - 1.0 * f, df=-0.8 * b + 1.8 * f, lean=-24 * b + 34 * f)
        arms(pose, swing=-30 * b + 20 * f, bend=20)
        return pose.r('head', x=-10 * b + 16 * f)

    def spores(t):  # しゃがんで傘を膨らませ、跳ねるように伸びて傘を揺すり、胞子を周りへ撒く
        ph, k = phase(t, mob, 'spores')
        if ph == 'wind':
            c = sm(k)
            pose = stand(Pose(), dy=-2.0 * c, lean=8 * c)
            arms(pose, bend=40 * c, out=8 + 20 * c)
            return pose.s('head', (1 + 0.2 * c, 1 - 0.1 * c, 1 + 0.2 * c)).s('spores', 1 + 0.6 * c).r('head', z=4 * S(t, 0.2) * c)
        if ph == 'act':
            sh = S(t, 0.1)
            pose = stand(Pose(), dy=0.6, lean=-6)
            arms(pose, bend=10, out=40)
            return pose.s('head', (1.25, 0.85, 1.25)).s('spores', 1.8).r('head', z=12 * sh, x=6 * S(t, 0.1, ph=0.25))
        r = 1 - sm(k)
        pose = stand(Pose(), dy=-1.2 * r, lean=14 * r)
        arms(pose, bend=10, out=8 + 10 * r)
        return pose.s('head', (1 + 0.1 * r, 1 - 0.1 * r, 1 + 0.1 * r)).s('spores', 0.6 + 0.4 * sm(k)).r('head', x=10 * r)

    def hold(pose, k):
        pose.p('body', y=-0.5 * k)
        bp.place(pose)
        arms(pose, bend=10 + 15 * k)
        pose.r('head', x=6 * k)

    def collapse(pose, k, dead):
        # 尻もち: 短い脚が前へ投げ出され、柄の胴が後ろへ傾き、重い傘が前へ垂れる。息絶えると傘がしぼむ
        c = sm(k)
        pose.p('body', y=-4.6 * c, z=2.2 * c).r('torso', x=-24 * c - 14 * dead)
        feet = {}
        for s_, fwd in (('l', 2.6), ('r', 1.8)):
            x0 = bp.ankle0[s_][0]
            feet[s_] = (bp.ankle(x0 + fwd * c, -36 * c), -36 * c)
        bp.place(pose, feet)
        pose.r('arm_l', x=40 * c, z=-20 * c).r('arm_r', x=36 * c, z=20 * c)
        return pose.r('head', x=30 * c + 10 * dead, z=8 * dead).s('head', (1, 1 - 0.25 * dead, 1)).s('spores', 1 - 0.5 * c)

    a = {'idle': sample(5.6, idle), 'walk': sample(WL, walk, step=WL / 24),
         'headbutt': sample(length(mob, 'headbutt'), headbutt, loop=False), 'spores': sample(length(mob, 'spores'), spores, loop=False)}
    a.update(reactions(hold=hold, collapse=collapse))
    gaits = [gait_entry('walk', WL, WS, 0.0)]
    checks = {'walk': (walk, WL, WS)}
    pts = {}
    for s_ in ('l', 'r'):
        pts['heel_' + s_] = ('foot_' + s_, (0, -bp.ah, 0.9))
        pts['ball_' + s_] = ('foot_' + s_, (0, -bp.ah, -1.8))
    return a, gaits, checks, pts


# ------------------------------------------------------------------ 迷い火
def wisp():
    """迷い火。地面から浮いた青白い炎: 丸い炎の体の上に細る炎の舌、下に流れる尾、周りを回る火の粉。顔は炎の中の暗い目。
    当たり判定は地面から立つ柱(歩いて動く)で、見た目だけが浮いている。"""
    m = Model()
    CORE, FLAME, OUTER, EYE, EMBER = range(5)
    mats = {CORE: ('glow', (236, 252, 255)), FLAME: ('glow', (126, 216, 255)), OUTER: ('glow', (70, 150, 232)), EYE: ('flat', (16, 30, 62)),
            EMBER: ('glow', (176, 238, 255))}
    body = m.part(m.root, (0, 7.0, 0), name='body')                   # 浮いている芯(地面から 17px)
    flame = m.part(body, (0, 0, 0), name='flame')
    m.box(flame, FLAME, -3, -3, -3, 6, 6, 6)
    tip1 = m.part(flame, (0, -3, 0), name='tip1')
    m.box(tip1, FLAME, -2, -3, -2, 4, 3, 4)
    tip2 = m.part(tip1, (0.5, -3, 0.5), name='tip2')
    m.box(tip2, CORE, -1, -3, -1, 2, 3, 2)
    for s, sx in (('l', 1), ('r', -1)):
        lk = m.part(flame, (sx * 3, -1, 0), name='lick_' + s)
        m.box(lk, OUTER, 0 if sx > 0 else -2, -3, -1, 2, 3, 2)
    tail = m.part(flame, (0, 3, 1), name='tail')
    m.box(tail, OUTER, -2, 0, -2, 4, 2, 4)
    tail2 = m.part(tail, (0, 2, 1), name='tail2')
    m.box(tail2, OUTER, -1, 0, -1, 2, 3, 2)
    orbit = m.part(body, (0, 0, 0), name='orbit')
    m.box(orbit, EMBER, 6, -1, 0, 1, 1, 1)
    m.box(orbit, EMBER, -4, 1, 5, 1, 1, 1)
    m.box(orbit, EMBER, -3, -2, -6, 1, 1, 1)
    orbit2 = m.part(body, (0, 0, 0), (rad(25), 0, rad(15)), name='orbit2')
    m.box(orbit2, EMBER, 5, 0, 4, 1, 1, 1)
    m.box(orbit2, EMBER, -6, 0, -2, 1, 1, 1)
    decals = [(EYE, flame, -2, -1, -3.2, 1, 2, 0.4), (EYE, flame, 1, -1, -3.2, 1, 2, 0.4),
              (CORE, flame, -1, 1, -3.2, 2, 1, 0.4),
              (CORE, flame, -1, -2.5, -3.2, 2, 1, 0.4), (OUTER, flame, -3, 2, -3.2, 6, 1, 0.4), (OUTER, flame, -3, 2, 2.8, 6, 1, 0.4)]
    return m, mats, 17.0, decals


def frost_sprite():
    """霜の精(グラシエ)。骨は迷い火と同じ(動きを共用)。凍った願いの欠片が花の形に固まった精: 光る芯の周りに氷晶の花弁 6 枚が開き、
    花弁の先は細い氷の棘。上の炎の舌の代わりに雌しべのような氷の柱、下に垂れる氷柱の鎖、周りを回る雪の結晶の欠片。顔は芯の奥の暗い目。"""
    m = Model()
    CORE, PETAL, PETAL_DK, EYE, FLAKE, GLOW = range(6)
    mats = {CORE: ('glow', (226, 248, 255)), PETAL: ('crystal', (176, 226, 250)), PETAL_DK: ('crystal', (104, 164, 222)), EYE: ('flat', (18, 34, 66)),
            FLAKE: ('glow', (200, 240, 255)), GLOW: ('glow', (140, 228, 255))}
    body = m.part(m.root, (0, 7.0, 0), name='body')
    flame = m.part(body, (0, 0, 0), name='flame')
    m.box(flame, CORE, -2.5, -2.5, -2.5, 5, 5, 5)                     # 芯
    for i in range(6):                                                # 花弁 6 枚(芯から外へ開いて上へ反る)
        a = i * 60
        pt = m.part(flame, (0, 0.5, 0), (rad(-26), rad(a), 0))
        m.box(pt, PETAL_DK if i % 2 else PETAL, -1.8, -1.0, -6.5, 3.6, 0.8, 4.5)
        tip = m.part(pt, (0, -0.6, -6.3), (rad(-28), 0, 0))
        m.box(tip, PETAL, -1.0, -0.6, -2.4, 2.0, 0.6, 2.4)
        m.box(tip, GLOW, -0.25, -0.7, -3.4, 0.5, 0.5, 1.4)           # 花弁の先の光る棘
    tip1 = m.part(flame, (0, -2.5, 0), name='tip1')
    m.box(tip1, PETAL, -1.2, -3, -1.2, 2.4, 3, 2.4)
    tip2 = m.part(tip1, (0, -3, 0), name='tip2')
    m.box(tip2, GLOW, -0.6, -2.5, -0.6, 1.2, 2.5, 1.2)
    for s, sx in (('l', 1), ('r', -1)):
        lk = m.part(flame, (sx * 2.5, -1, 0), name='lick_' + s)      # 横の小さな葉
        m.box(lk, PETAL_DK, 0 if sx > 0 else -2, -2.5, -0.5, 2, 2.5, 1)
    tail = m.part(flame, (0, 2.5, 0), name='tail')
    m.box(tail, PETAL_DK, -1.2, 0, -1.2, 2.4, 2, 2.4)
    tail2 = m.part(tail, (0, 2, 0), name='tail2')
    m.box(tail2, PETAL, -0.6, 0, -0.6, 1.2, 3, 1.2)
    m.box(tail2, GLOW, -0.3, 3, -0.3, 0.6, 1.2, 0.6)
    orbit = m.part(body, (0, 0, 0), name='orbit')
    for x, y, z in ((7, -1, 0), (-5, 1, 5), (-3, -2, -7)):
        m.box(orbit, FLAKE, x - 0.5, y - 0.1, z - 1.0, 1, 0.2, 2)       # 雪の結晶(十字)
        m.box(orbit, FLAKE, x - 1.0, y - 0.1, z - 0.5, 2, 0.2, 1)
    orbit2 = m.part(body, (0, 0, 0), (rad(25), 0, rad(15)), name='orbit2')
    for x, y, z in ((6, 0, 4), (-7, 0, -2)):
        m.box(orbit2, FLAKE, x - 0.5, y - 0.1, z - 1.0, 1, 0.2, 2)
        m.box(orbit2, FLAKE, x - 1.0, y - 0.1, z - 0.5, 2, 0.2, 1)
    decals = [(EYE, flame, -1.8, -1.0, -2.7, 1, 1.6, 0.4), (EYE, flame, 0.8, -1.0, -2.7, 1, 1.6, 0.4)]
    return m, mats, 17.0, decals


def wisp_anims(mob='wisp'):
    """迷い火の動き(霜の精も同じ骨で共用)。上下にゆらゆら漂い、炎の舌が揺らめき、火の粉が回る。進む時は前へ傾き、尾が後ろへ流れる。"""

    def flicker(pose, t, k=1.0, lean=0.0):
        pose.s('flame', (1 + 0.05 * S(t, 0.31) * k, 1 + 0.07 * S(t, 0.23) * k, 1 + 0.05 * S(t, 0.37) * k))
        pose.r('tip1', z=8 * S(t, 0.6) * k, x=6 * S(t, 0.45) * k + lean * 0.6).r('tip2', z=12 * S(t, 0.4) * k, x=8 * S(t, 0.35) * k + lean)
        pose.r('lick_l', z=-10 * S(t, 0.5) * k).r('lick_r', z=10 * S(t, 0.55) * k)
        pose.r('tail', x=10 * S(t, 0.8) * k - lean).r('tail2', x=14 * S(t, 0.7) * k - lean * 1.2)
        return pose

    def idle(t):
        pose = Pose().p('body', y=0.8 * S(t, 2.4)).r('body', z=3 * S(t, 4.8))
        pose.r('orbit', y=360 * t / 4.8).r('orbit2', y=-360 * t / 2.4)
        return flicker(pose, t)

    # 漂い: 2.0 ブロック/秒。周期 1.0 秒・進む距離 32px(足が無いので滑りは無い)
    FL, FS = 1.0, 32.0
    def walk(t):
        pose = Pose().p('body', y=0.6 * S(t, FL)).r('body', x=14)
        pose.r('orbit', y=720 * t / FL).r('orbit2', y=-360 * t / FL)
        return flicker(pose, t, 1.2, lean=22)

    def bolt(t):  # 後ろへ引いて炎を膨らませ、前へ突き出して炎の弾を放つ
        ph, k = phase(t, mob, 'bolt')
        if ph == 'wind': c, f = sm(k), 0.0
        elif ph == 'act': c, f = 1 - sm(k), sm(k)
        else: c, f = 0.0, 1 - sm(k)
        pose = Pose().p('body', z=1.5 * c - 2.0 * f, y=0.8 * c).r('body', x=-12 * c + 18 * f)
        pose.s('body', 1 + 0.25 * c - 0.1 * f).r('orbit', y=360 * t / 0.6).r('orbit2', y=-360 * t / 0.6)
        return flicker(pose, t, 1 + c, lean=-10 * c + 20 * f)

    def burst(t):  # 震えながら大きく膨らみ、弾けて周りを焼く。弾けた後はしぼんで弱々しく揺れる(隙)
        ph, k = phase(t, mob, 'burst')
        if ph == 'wind':
            c = sm(k)
            pose = Pose().p('body', x=0.4 * S(t, 0.08) * c, y=-1.5 * c).s('body', 1 + 0.6 * c)
            pose.r('orbit', y=360 * t / 0.3).r('orbit2', y=-360 * t / 0.3)
            return flicker(pose, t, 1 + 2 * c)
        if ph == 'act':
            pose = Pose().p('body', y=-1.5).s('body', 1.6 + 0.6 * sm(k))
            return flicker(pose, t, 3.0)
        r = sm(k)
        pose = Pose().p('body', y=-4.0 * (1 - r) + 0.3 * S(t, 0.4)).s('body', 0.55 + 0.45 * r)
        pose.r('orbit', y=120 * t)
        return flicker(pose, t, 0.4)

    def hold(pose, k):
        pose.p('body', y=-1.0 * k).s('body', 1 - 0.15 * k)
        flicker(pose, 0.0, 1 + 2 * k)

    def collapse(pose, k, dead):
        # 地面近くまで沈み、炎が小さくなって揺らぐ。息絶えると消えかけの種火になる
        c = sm(k)
        pose.p('body', y=-11.0 * c).s('body', 1 - 0.35 * c - 0.45 * dead)
        pose.s('tip1', 1 - 0.5 * c).s('tail', 1 - 0.6 * c)
        return flicker(pose, k * 0.7, 0.5)

    a = {'idle': sample(4.8, idle), 'walk': sample(FL, walk, step=FL / 24),
         'bolt': sample(length(mob, 'bolt'), bolt, loop=False), 'burst': sample(length(mob, 'burst'), burst, loop=False)}
    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', FL, FS, 0.0)], {}, {}


# ------------------------------------------------------------------ 虚ろ人
def hollow():
    """虚ろ人(願いを奪われて抜け殻になった人)。背が高く痩せた人型: 長い手足・前かがみの背・垂れたあご・空っぽの目の穴に小さな光。
    灰色にひび割れた肌に、破れた布をまとう。"""
    m = Model()
    SKIN, DARK, RAG, EYE, HOLE, CRACK, CLAW = range(7)
    mats = {SKIN: ('hide', (138, 136, 126)), DARK: ('hide', (82, 78, 74)), RAG: ('cloth', (92, 84, 74)), EYE: ('eye', (206, 226, 255)),
            HOLE: ('flat', (18, 16, 20)), CRACK: ('flat', (64, 60, 58)), CLAW: ('bone', (204, 194, 172))}
    body = m.part(m.root, (0, 4.0, 0), name='body')
    m.box(body, RAG, -3, -2, -1.5, 6, 3, 3)
    feet = {}
    for s, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 1.8, 0, 0), (rad(-12), 0, 0), name='thigh_' + s)
        m.box(th, SKIN, -1, -0.5, -1, 2, 9, 2)
        sh = m.part(th, (0, 9.0, 0), (rad(24), 0, 0), name='shin_' + s)
        m.box(sh, SKIN, -1, -0.3, -1, 2, 9, 2)
        ft = m.part(sh, (0, 9.0, 0), (rad(-12), 0, 0), name='foot_' + s)
        m.box(ft, DARK, -1, -0.07, -3, 2, 1, 4)
        feet[s] = ft
    torso = m.part(body, (0, -1.5, 0), (rad(18), 0, 0), name='torso')
    m.box(torso, SKIN, -3, -11, -2, 6, 11, 4)
    m.box(torso, RAG, -3.5, -5, -2.5, 7, 4, 5)                        # 腰に巻いた布
    cb = m.part(torso, (0, -9, 2), name='cloth_b')                    # 背に垂れる布
    m.box(cb, RAG, -3, 0, 0, 6, 9, 1)
    head = m.part(torso, (0, -11, -0.5), (rad(-14), 0, 0), name='head')
    m.box(head, SKIN, -2.5, -6, -3, 5, 6, 5)
    jaw = m.part(head, (0, -1.2, -0.5), name='jaw')
    m.box(jaw, DARK, -2, 0, -2.5, 4, 2, 3)
    arms = {}
    for s, sx in (('l', 1), ('r', -1)):
        a = m.part(torso, (sx * 4.0, -10, 0), (rad(-6), 0, 0), name='arm_' + s)
        m.box(a, SKIN, -1, -0.5, -1, 2, 9, 2)
        fa = m.part(a, (0, 8.5, 0), (rad(-10), 0, 0), name='forearm_' + s)
        m.box(fa, SKIN, -1, -0.2, -1, 2, 9, 2)
        m.box(fa, CLAW, -1, 8.5, -1.5, 1, 2, 1)
        m.box(fa, CLAW, 0, 8.5, -0.5, 1, 3, 1)
        m.box(fa, CLAW, -1, 8.5, 0.5, 1, 2, 1)
        arms[s] = fa
    ground_biped(m, body, 0.93)
    decals = [
        (HOLE, head, -2, -4.5, -3.2, 2, 2, 0.4), (HOLE, head, 0.5, -4.5, -3.2, 2, 2, 0.4),     # 目の穴
        (EYE, head, -1.5, -4, -3.4, 0.6, 0.6, 0.4), (EYE, head, 1.0, -4, -3.4, 0.6, 0.6, 0.4),  # 穴の奥の小さな光
        (HOLE, jaw, -1.5, 0.5, -2.7, 3, 1, 0.4),
        (CRACK, head, -2.7, -5, -1, 0.4, 3, 1), (CRACK, torso, -1, -10, -2.2, 1, 4, 0.4), (CRACK, torso, 1, -8, -2.2, 1, 3, 0.4),
        (CRACK, torso, -3.2, -9, 0, 0.4, 3, 1), (DARK, torso, -2, -9, -2.2, 4, 0.4, 0.4), (DARK, torso, -2, -7.5, -2.2, 4, 0.4, 0.4),   # 肋
        (CRACK, arms['l'], -1.2, 2, -1, 0.4, 3, 1), (CRACK, arms['r'], 0.8, 4, -1, 0.4, 3, 1),
        (DARK, head, -2.5, -6.2, -3, 5, 0.4, 5),
    ]
    return m, mats, 18.0, decals


def hollow_anims(mob='hollow_man', build=hollow):
    """虚ろ人の動き。足を引きずるようなゆっくりした歩き: 足は低く上がり、着く時に体がぐらりと揺れる。腕は力なく垂れて遅れて揺れる。"""
    bp = Biped(Skel(build()[0]), heel=0.9, ball=1.8)

    def arms(pose, swing=0.0, bend=0.0, out=4.0, lag=0.0):
        pose.r('arm_l', x=-swing, z=-out).r('forearm_l', x=-bend).r('arm_r', x=swing + lag, z=out).r('forearm_r', x=-bend)
        return pose

    def stand(pose, dy=0.0, df=0.0, lean=0.0, feet=None):
        pose.p('body', y=dy, z=-df).r('torso', x=lean)
        bp.place(pose, feet)
        return pose

    def idle(t):
        br = S(t, 3.6)
        sway = S(t, 7.2)
        pose = stand(Pose(), dy=-0.4 + 0.2 * br, lean=2 * br).r('torso', z=3 * sway)
        arms(pose, swing=4 * sway, bend=6, out=4 + 1.5 * br)
        twitch = kp(t % 7.2, [(0, 0.0), (5.0, 0.0), (5.1, 18.0), (5.25, -6.0), (5.4, 0.0), (7.2, 0.0)])   # 首がかくりと傾く
        return pose.r('head', z=6 * sway + twitch, x=4 * br).r('jaw', x=10 + 4 * br).r('cloth_b', x=3 * sway)

    # 歩き: 1.15 ブロック/秒。周期 1.1 秒・歩幅 20.2px・接地率 0.65
    WL, WS, WD = 1.1, 20.2, 0.65
    def walk_extra(pose, p, yw):
        arms(pose, swing=10 * math.cos(2 * math.pi * (p - 0.12)), bend=8, out=5, lag=4 * math.sin(2 * math.pi * p))
        pose.r('head', z=-6 * math.sin(2 * math.pi * (p - 0.15)), y=yw * 0.4).r('jaw', x=12).r('cloth_b', x=6 + 4 * math.cos(4 * math.pi * p))
    walk = bp.gait(WL, WS, WD, lambda p: dict(dy=-0.9 + 0.5 * math.cos(4 * math.pi * (p - WD / 2)), lean=10),
                   lift=1.2, strike=6, toe_off=30, yaw=10, roll=6, sway=0.8, extra=walk_extra)

    def claw(t):  # 右腕を高く振り上げ、斜めに引き裂く
        ph, k = phase(t, mob, 'claw')
        if ph == 'wind':
            c = sm(k)
            pose = stand(Pose(), dy=-0.6 * c, df=-0.6 * c, lean=-6 * c).r('torso', y=-26 * c)
            arms(pose, bend=10).r('arm_r', x=-160 * c, z=-20 * c).r('forearm_r', x=-40 * c)
            return pose.r('jaw', x=24 * c)
        if ph == 'act':
            qk = sm(min(1, k / 0.4))
            pose = stand(Pose(), dy=-0.6 - 1.0 * qk, df=-0.6 + 2.6 * qk, lean=-6 + 26 * qk).r('torso', y=-26 + 50 * qk)
            arms(pose, bend=10).r('arm_r', x=-160 + 190 * qk, z=-20 + 10 * qk, y=30 * qk).r('forearm_r', x=-40 + 30 * qk)
            return pose.r('jaw', x=30)
        r = 1 - sm(k)
        pose = stand(Pose(), dy=-1.6 * r, df=2.0 * r, lean=20 * r).r('torso', y=24 * r)
        arms(pose, bend=10).r('arm_r', x=30 * r, z=-10 * r, y=30 * r).r('forearm_r', x=-10 * r)
        return pose.r('jaw', x=12 + 18 * r)

    def grab(t):  # 腕を大きく開いて沈み、前へ倒れ込むように両腕で掴みかかる。外すと前のめりによろめく(隙)
        ph, k = phase(t, mob, 'grab')
        if ph == 'wind':
            c = sm(k)
            pose = stand(Pose(), dy=-2.0 * c, df=-1.0 * c, lean=14 * c)
            arms(pose, swing=0, bend=20 * c, out=4 + 60 * c).r('arm_l', x=-40 * c).r('arm_r', x=-40 * c)
            return pose.r('head', x=-20 * c).r('jaw', x=34 * c)
        if ph == 'act':
            qk = sm(min(1, k / 0.35))
            pose = stand(Pose(), dy=-2.0 + 0.8 * qk, df=-1.0 + 3.0 * qk, lean=14 + 22 * qk)
            arms(pose, bend=20 - 15 * qk, out=64 - 52 * qk).r('arm_l', x=-40 - 60 * qk).r('arm_r', x=-40 - 60 * qk)
            return pose.r('head', x=-20 + 10 * qk).r('jaw', x=34)
        r = 1 - sm(k)
        st = kp(k, [(0, 1.0), (0.4, 1.0), (1, 0.0)])
        pose = stand(Pose(), dy=-1.6 * st, df=2.0 * st, lean=36 * st)
        arms(pose, bend=10, out=12 * r).r('arm_l', x=-100 * r).r('arm_r', x=-100 * r)
        return pose.r('head', x=-10 * r, z=8 * S(t, 0.6) * r).r('jaw', x=12 + 20 * r)

    def hold(pose, k):
        pose.p('body', y=-0.8 * k)
        bp.place(pose)
        arms(pose, bend=10 + 15 * k)
        pose.r('head', x=12 * k).r('jaw', x=20 * k)

    def collapse(pose, k, dead):
        # 両膝から崩れ落ちる: 膝が地面に着き、つま先で支え、上体は前へ垂れて腕が地面に垂れる。息絶えると首が落ちる
        c = sm(k)
        pose.p('body', y=-8.6 * c, z=-1.0 * c).r('torso', x=24 * c + 14 * dead)
        feet = {}
        for s_, back in (('l', 7.0), ('r', 7.6)):
            x0 = bp.ankle0[s_][0]
            feet[s_] = (bp.ankle(x0 - back * c, 58 * c), 58 * c)
        bp.place(pose, feet)
        arms(pose, bend=8 * c, out=4 + 6 * c).r('arm_l', x=-18 * c).r('arm_r', x=-24 * c)
        return pose.r('head', x=26 * c + 24 * dead, z=10 * dead).r('jaw', x=20 * k + 10 * dead)

    a = {'idle': sample(7.2, idle), 'walk': sample(WL, walk, step=WL / 24)}
    for nm, fn_ in (('claw', claw), ('grab', grab)):
        if nm in MOVES[mob]: a[nm] = sample(length(mob, nm), fn_, loop=False)
    a.update(reactions(hold=hold, collapse=collapse))
    gaits = [gait_entry('walk', WL, WS, 0.0)]
    checks = {'walk': (walk, WL, WS)}
    pts = {}
    for s_ in ('l', 'r'):
        pts['heel_' + s_] = ('foot_' + s_, (0, -bp.ah, 0.9))
        pts['ball_' + s_] = ('foot_' + s_, (0, -bp.ah, -1.8))
    return a, gaits, checks, pts


# ------------------------------------------------------------------ 鍵狩りの傭兵(グラシエ。硬貨の買い手に雇われ、封印の鍵を狩る)
def hunter():
    """鍵狩りの傭兵。人の傭兵: 頭巾と毛皮の襟の長い革の外套・口を覆う襟巻き・右手に剣(アイテムを描画で持たせる)・左手に鎖の鉤。
    ファンタジー: 買い手から受け取った硬貨が左の前腕を食い破り、腕が硬貨の鱗で覆われ継ぎ目が金に光る。手の甲に光る大きな硬貨、
    頭巾の奥の目も同じ金に光る。腰に狩った鍵を下げる(戦利品)。"""
    m = Model()
    SKIN, COAT, HOOD, FUR, METAL, COIN, GLOW, SCARF, DARK, BOOT = range(10)
    mats = {SKIN: ('skin', (206, 168, 136)), COAT: ('leather', (92, 70, 54)), HOOD: ('cloth', (60, 66, 78)), FUR: ('fur', (214, 208, 196)),
            METAL: ('metal', (124, 126, 134)), COIN: ('metal', (204, 168, 76)), GLOW: ('glow', (255, 206, 96)), SCARF: ('cloth', (112, 48, 52)),
            DARK: ('leather', (50, 42, 38)), BOOT: ('leather', (62, 50, 42))}
    body = m.part(m.root, (0, 4.0, 0), name='body')
    m.box(body, COAT, -3.2, -1.2, -1.8, 6.4, 3, 3.6)
    feet = {}
    for s_, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 1.6, 0.5, 0), (rad(-4), 0, 0), name='thigh_' + s_)
        m.box(th, DARK, -1.2, -0.5, -1.2, 2.4, 8, 2.4)
        sh = m.part(th, (0, 7.5, 0), (rad(8), 0, 0), name='shin_' + s_)
        m.box(sh, BOOT, -1.2, -0.3, -1.2, 2.4, 7.5, 2.4)
        m.box(sh, FUR, -1.4, -0.6, -1.4, 2.8, 1.2, 2.8)                # 長靴の毛の縁
        ft = m.part(sh, (0, 7.5, 0), (rad(-4), 0, 0), name='foot_' + s_)
        m.box(ft, BOOT, -1.2, -0.07, -3, 2.4, 1, 4.2)
        feet[s_] = ft
    cf = m.part(body, (0, 1.0, -1.9), name='cloth_f')                 # 外套の前の裾
    m.box(cf, COAT, -3.0, 0, -0.6, 6.0, 7.5, 0.6)
    cb = m.part(body, (0, 1.0, 1.9), name='cloth_b')                  # 外套の後ろの裾
    m.box(cb, COAT, -3.4, 0, 0, 6.8, 9.5, 0.6)
    m.box(cb, FUR, -3.4, 9.0, -0.1, 6.8, 0.8, 0.8)
    torso = m.part(body, (0, -1.0, 0), (rad(3), 0, 0), name='torso')
    m.box(torso, COAT, -3.2, -10, -1.8, 6.4, 10, 3.6)
    m.box(torso, FUR, -3.8, -10.6, -2.4, 7.6, 2.2, 4.8)                # 毛皮の襟
    m.box(torso, DARK, -3.5, -1.6, -2.1, 7.0, 1.2, 4.2)                # 帯
    m.box(torso, COIN, -0.7, -1.8, -2.4, 1.4, 1.6, 0.4)                # 帯の留め金(硬貨)
    m.box(torso, DARK, -3.0, -8.6, -2.0, 1.0, 7, 0.4)                  # 胸の革紐
    for i, z in enumerate((-1.2, 0.2, 1.4)):                           # 腰に下げた狩った鍵
        k_ = m.part(torso, (-3.6, -1.0, z), (0, 0, rad(-8 + i * 6)))
        m.box(k_, METAL, -0.2, 0, -0.2, 0.4, 3.2 + i * 0.5, 0.4)
        m.box(k_, METAL, -0.6, -0.8, -0.2, 1.2, 0.8, 0.4)
        m.box(k_, METAL, -0.7, 2.6 + i * 0.5, -0.2, 0.7, 0.6, 0.4)
    m.box(torso, SCARF, -0.8, -9.6, 1.8, 1.8, 6, 0.4)                  # 背へ垂れる襟巻きの端
    head = m.part(torso, (0, -10.2, -0.2), name='head')
    m.box(head, SKIN, -2.3, -5.4, -2.3, 4.6, 5.4, 4.6)
    m.box(head, HOOD, -2.9, -6.2, -2.9, 5.8, 1.0, 5.8)                 # 頭巾(上・後ろ・横。顔は開ける)
    m.box(head, HOOD, -2.9, -6.2, 2.1, 5.8, 6.4, 0.8)
    m.box(head, HOOD, -2.9, -5.4, -2.9, 0.7, 5.4, 5.0)
    m.box(head, HOOD, 2.2, -5.4, -2.9, 0.7, 5.4, 5.0)
    m.box(head, HOOD, -1.2, -6.8, -3.3, 2.4, 1.0, 1.2)                 # 頭巾の尖り
    m.box(head, SCARF, -2.6, -2.2, -2.7, 5.2, 2.4, 5.2)                # 口を覆う襟巻き
    jaw = m.part(head, (0, -1.0, -0.5), name='jaw')                    # 骨だけ(動きの約束)
    arms = {}
    for s_, sx in (('l', 1), ('r', -1)):
        a = m.part(torso, (sx * 4.1, -9.4, 0), (rad(-4), 0, 0), name='arm_' + s_)
        m.box(a, COAT, -1.2, -0.6, -1.2, 2.4, 6.8, 2.4)
        if s_ == 'r': m.box(a, METAL, -1.7, -1.3, -1.7, 3.4, 2.6, 3.4)   # 右の肩当て
        else: m.box(a, FUR, -1.6, -1.0, -1.6, 3.2, 1.8, 3.2)
        fa = m.part(a, (0, 6.3, 0), (rad(-8), 0, 0), name='forearm_' + s_)
        if s_ == 'r':
            m.box(fa, COAT, -1.1, -0.2, -1.1, 2.2, 5.2, 2.2)
            m.box(fa, DARK, -1.3, 4.6, -1.3, 2.6, 1.8, 2.6)            # 手袋
        else:
            m.box(fa, COIN, -1.3, -0.2, -1.3, 2.6, 6.4, 2.6)           # 硬貨の鱗の腕
            for j, (y, rx, rz) in enumerate(((0.8, 20, 30), (2.2, -15, -25), (3.6, 25, -10), (5.0, -20, 35))):   # 突き出た硬貨
                cp = m.part(fa, (0.9 if j % 2 else -0.9, y, -1.0 if j < 2 else 1.0), (rad(rx), 0, rad(rz)))
                m.box(cp, COIN, -1.0, -1.0, -0.2, 2.0, 2.0, 0.4)
                m.box(cp, GLOW, -0.4, -0.4, -0.3, 0.8, 0.8, 0.6)
            cn = m.part(fa, (0, 5.6, -1.3), name='coin_eye')           # 手の甲の大きな硬貨
            m.box(cn, COIN, -1.4, -1.4, -0.4, 2.8, 2.8, 0.5)
            m.box(cn, GLOW, -0.6, -0.6, -0.5, 1.2, 1.2, 0.6)
        arms[s_] = fa
    m.part(arms['r'], (0, 6.0, -0.4), name='sword')                    # 剣の握り(骨だけ。アイテムを描画で持たせる)
    chain = m.part(arms['l'], (0, 6.2, 0), name='chain')               # 鉤の鎖(手から垂れる。投げる時は伸びる)
    m.box(chain, METAL, -0.3, 0, -0.3, 0.6, 9, 0.6)
    tip = m.part(chain, (0, 9.0, 0), name='hook_tip')                  # 鉤(三つ又。鎖の先。鎖が伸びる時は大きさを打ち消す)
    m.box(tip, METAL, -0.4, 0, -0.4, 0.8, 2.6, 0.8)
    for rz in (0, 120, 240):
        pr = m.part(tip, (0, 2.4, 0), (0, rad(rz), 0))
        m.box(pr, METAL, -0.3, 0, -1.8, 0.6, 0.6, 1.8)
        m.box(pr, METAL, -0.3, -1.4, -2.1, 0.6, 1.6, 0.6)
    ground_biped(m, body, 0.93)
    decals = [
        (GLOW, head, -1.8, -3.9, -2.5, 1.1, 0.6, 0.4), (GLOW, head, 0.7, -3.9, -2.5, 1.1, 0.6, 0.4),     # 頭巾の奥の金の目
        (DARK, head, -2.0, -4.8, -2.5, 4.0, 0.6, 0.4),                                                   # 頭巾の影
        (FUR, torso, -0.3, -8, -2.0, 0.6, 7, 0.4),                                                       # 外套の合わせ目
        (GLOW, arms['l'], -1.4, 1.5, -1.4, 0.4, 3.5, 0.4), (GLOW, arms['l'], 1.0, 2.5, 1.0, 0.4, 3.0, 0.4),   # 硬貨の継ぎ目の光
        (COIN, arms['l'], -1.4, -0.4, -1.4, 2.8, 0.6, 2.8),
    ]
    return m, mats, 15.0, decals


def hunter_anims(mob='key_hunter', build=hunter):
    """鍵狩りの傭兵の動き。人の歩き(接地 6 割・かかとで着いて指の付け根で蹴る・腕は脚と逆に振る)と、追う時の走り。
    技: 斬り(剣を振りかぶって斜めに)/ 突き(沈んで踏み込み、剣を真っすぐ)/ 鎖の鉤(頭上で鉤を回して投げ、鎖が伸びて引き戻す)。"""
    bp = Biped(Skel(build()[0]), heel=0.9, ball=1.8)

    def arms(pose, swing=0.0, bend=0.0):
        pose.r('arm_l', x=-swing, z=-5).r('forearm_l', x=-bend - 6)
        pose.r('arm_r', x=swing - 6, z=6).r('forearm_r', x=-bend - 14).r('sword', x=70)
        return pose

    def stand(pose, dy=0.0, df=0.0, lean=0.0, yaw=0.0, feet=None):
        pose.p('body', y=dy, z=-df).r('body', y=yaw).r('torso', x=lean)
        bp.place(pose, feet, yaw=yaw)
        return pose

    def coats(pose, a, b):
        return pose.r('cloth_f', x=-a).r('cloth_b', x=b)

    def idle(t):
        br = S(t, 4.0)
        look = kp(t % 8.0, [(0, 0.0), (2.5, 0.0), (2.9, 24.0), (4.6, 24.0), (5.0, -10.0), (6.4, -10.0), (6.8, 0.0), (8.0, 0.0)])
        pose = stand(Pose(), dy=-0.15 + 0.1 * br, lean=1.2 * br)
        arms(pose, swing=2 * br, bend=6)
        pose.r('chain', x=3 * S(t, 2.0), z=2 * S(t, 4.0, ph=0.3))
        return coats(pose.r('head', y=look, x=2 * br), 2, 2 + br)

    # 歩き: 1.4 ブロック/秒。周期 0.95 秒・歩幅 21.3px・接地率 0.62
    WL, WS, WD = 0.95, 21.3, 0.62
    def walk_extra(pose, p, yw):
        sw = math.cos(2 * math.pi * p)
        arms(pose, swing=18 * sw, bend=10)
        pose.r('chain', x=18 * sw + 16 + 6 * math.sin(2 * math.pi * p)).r('head', y=yw * 0.4)     # 鎖は腕の振りに遅れて下へ垂れる
        coats(pose, 4 + 6 * abs(math.cos(2 * math.pi * p)), 4 + 6 * abs(math.sin(2 * math.pi * p)))
    walk = bp.gait(WL, WS, WD, lambda p: dict(dy=-1.0 + 0.25 * math.cos(4 * math.pi * (p - WD / 2)), lean=3),
                   lift=2.0, strike=14, toe_off=40, yaw=8, roll=3, sway=0.35, extra=walk_extra)

    # 走り: 3.2 ブロック/秒。周期 0.62 秒・歩幅 31.7px・接地率 0.36
    RL, RS, RD = 0.62, 31.7, 0.36
    def run_extra(pose, p, yw):
        sw = math.cos(2 * math.pi * p)
        arms(pose, swing=42 * sw, bend=60)
        pose.r('chain', x=42 * sw + 66 + 24 + 10 * math.sin(2 * math.pi * p)).r('head', y=yw * 0.4, x=-8)   # 走ると鎖は後ろへ流れる
        coats(pose, 10 + 8 * abs(sw), 22 + 12 * abs(math.sin(2 * math.pi * p)))
    run = bp.gait(RL, RS, RD, lambda p: dict(dy=-1.4 - 0.5 * math.cos(4 * math.pi * (p - RD / 2)), lean=13),
                  lift=4.0, strike=4, toe_off=55, yaw=10, roll=3, sway=0.25, extra=run_extra)

    def slash(t):  # 剣を右肩の上へ振りかぶり、踏み込んで左下へ斜めに斬り下ろす
        ph, k = phase(t, mob, 'slash')
        if ph == 'wind':
            c = sm(k)
            pose = stand(Pose(), dy=-0.6 * c, df=-0.6 * c, lean=-6 * c, yaw=-14 * c).r('torso', y=-26 * c)
            arms(pose, bend=8).r('arm_r', x=-150 * c, z=-24 * c).r('forearm_r', x=-30 * c)
            return coats(pose.r('head', y=20 * c), 4, 4)
        if ph == 'act':
            qk = sm(min(1, k / 0.35))
            pose = stand(Pose(), dy=-0.6 - 0.9 * qk, df=-0.6 + 2.8 * qk, lean=-6 + 24 * qk, yaw=-14 + 30 * qk).r('torso', y=-26 + 58 * qk)
            arms(pose, bend=8).r('arm_r', x=-150 + 175 * qk, z=-24 + 4 * qk, y=-30 * qk).r('forearm_r', x=-30 + 20 * qk)
            return coats(pose.r('head', y=20 - 30 * qk), 4 + 10 * qk, 4 + 14 * qk)
        r = 1 - sm(k)
        pose = stand(Pose(), dy=-1.5 * r, df=2.2 * r, lean=18 * r, yaw=16 * r).r('torso', y=32 * r)
        arms(pose, bend=8).r('arm_r', x=25 * r, z=-20 * r, y=-30 * r).r('forearm_r', x=-10 * r)
        return coats(pose.r('head', y=-10 * r), 4 + 10 * r, 4 + 14 * r)

    def lunge(t):  # 腰を落として剣を脇へ引き、踏み込んで真っすぐ突く(体は Java が前へ運ぶ)
        ph, k = phase(t, mob, 'lunge')
        if ph == 'wind':
            c = sm(k)
            pose = stand(Pose(), dy=-1.6 * c, df=-0.8 * c, lean=8 * c, yaw=-24 * c).r('torso', y=-20 * c)
            arms(pose, bend=8).r('arm_r', x=-40 * c, z=-6 * c).r('forearm_r', x=-80 * c).r('sword', x=20 * c).r('arm_l', x=-40 * c, z=-20 * c)
            return coats(pose.r('head', y=24 * c), 6 * c, 8 * c)
        if ph == 'act':
            qk = sm(min(1, k / 0.3))
            pose = stand(Pose(), dy=-1.6 + 0.4 * qk, df=-0.8 + 3.6 * qk, lean=8 + 14 * qk, yaw=-24 + 34 * qk).r('torso', y=-20 + 32 * qk)
            arms(pose, bend=8).r('arm_r', x=-40 - 50 * qk, z=-6).r('forearm_r', x=-80 + 80 * qk).r('sword', x=20 - 2 * qk).r('arm_l', x=-40 + 70 * qk, z=-20)
            return coats(pose.r('head', y=24 - 14 * qk), 6 + 8 * qk, 8 + 24 * qk)
        r = 1 - sm(k)
        pose = stand(Pose(), dy=-1.2 * r, df=2.8 * r, lean=22 * r, yaw=10 * r).r('torso', y=12 * r)
        arms(pose, bend=8).r('arm_r', x=-90 * r, z=-6 * r).r('sword', x=18 * r).r('arm_l', x=30 * r, z=-20 * r)
        return coats(pose.r('head', y=10 * r), 14 * r, 32 * r)

    REACH = 6.0   # 鎖の伸び(倍。鎖の長さ 9px × 6 ≒ 3.4 ブロック + 腕)
    def hook(t):  # 左手の鎖を頭の上で回し、体ごと投げて鎖が伸び、絡めて引き戻す
        ph, k = phase(t, mob, 'hook')
        if ph == 'wind':
            c = sm(k)
            pose = stand(Pose(), dy=-0.5 * c, df=-0.4 * c, lean=-4 * c, yaw=20 * c).r('torso', y=24 * c)
            arms(pose, bend=8).r('arm_l', x=-165 * c, z=-10 * c).r('forearm_l', x=-10 * c)
            pose.r('chain', x=360 * 2.5 * k * k)                       # 頭の上で回す(だんだん速く)
            return coats(pose.r('head', y=-18 * c), 3, 6 * c)
        if ph == 'act':
            qk = sm(min(1, k / 0.3))
            pose = stand(Pose(), dy=-0.5 - 0.7 * qk, df=-0.4 + 2.2 * qk, lean=-4 + 16 * qk, yaw=20 - 30 * qk).r('torso', y=24 - 36 * qk)
            arms(pose, bend=8).r('arm_l', x=-165 + 75 * qk, z=-10 + 10 * qk).r('forearm_l', x=-10 + 10 * qk)
            ext = 1 + (REACH - 1) * qk
            pose.s('chain', (1, ext, 1)).s('hook_tip', (1, 1 / ext, 1))
            return coats(pose.r('head', y=-18 + 26 * qk), 3 + 8 * qk, 6 + 14 * qk)
        r = 1 - sm(k)
        ext = 1 + (REACH - 1) * (1 - sm(min(1, k / 0.6)))           # 鎖を手繰って引き戻す
        pose = stand(Pose(), dy=-1.2 * r, df=1.8 * r - 0.6 * math.sin(math.pi * k), lean=12 * r - 6 * math.sin(math.pi * k), yaw=-10 * r).r('torso', y=-12 * r)
        arms(pose, bend=8 + 50 * math.sin(math.pi * k)).r('arm_l', x=-90 * r + 20 * math.sin(math.pi * k), z=0).r('forearm_l', x=-40 * math.sin(math.pi * k))
        pose.s('chain', (1, ext, 1)).s('hook_tip', (1, 1 / ext, 1))
        return coats(pose.r('head', y=8 * r), 3 + 8 * r, 6 + 14 * r)

    def hold(pose, k):
        pose.p('body', y=-0.6 * k)
        bp.place(pose)
        arms(pose, bend=10 + 20 * k)
        pose.r('head', x=10 * k)

    def collapse(pose, k, dead):
        # 片膝を着き、剣を地面に突いて耐える。息絶えると横へ崩れる
        c = sm(k)
        pose.p('body', y=-6.0 * c, z=-0.6 * c).r('torso', x=16 * c + 20 * dead, z=-14 * dead)
        x0l, x0r = bp.ankle0['l'][0], bp.ankle0['r'][0]
        feet = {'l': (bp.ankle(x0l + 2.0 * c, -10 * c), -10 * c), 'r': (bp.ankle(x0r - 6.5 * c, 60 * c), 60 * c)}
        bp.place(pose, feet)
        arms(pose, bend=10 * c).r('arm_r', x=-40 * c, z=-10 * c).r('forearm_r', x=-20 * c).r('sword', x=40 * c).r('arm_l', x=-10 * c)
        return coats(pose.r('head', x=24 * c + 20 * dead, z=10 * dead), 10 * c, 20 * c)

    a = {'idle': sample(8.0, idle), 'walk': sample(WL, walk, step=WL / 24), 'run': sample(RL, run, step=RL / 24),
         'slash': sample(length(mob, 'slash'), slash, step=0.025, loop=False), 'lunge': sample(length(mob, 'lunge'), lunge, step=0.025, loop=False),
         'hook': sample(length(mob, 'hook'), hook, step=0.025, loop=False)}
    a.update(reactions(hold=hold, collapse=collapse))
    gaits = [gait_entry('walk', WL, WS, 0.0), gait_entry('run', RL, RS, 2.0)]
    checks = {'walk': (walk, WL, WS), 'run': (run, RL, RS)}
    pts = {}
    for s_ in ('l', 'r'):
        pts['heel_' + s_] = ('foot_' + s_, (0, -bp.ah, 0.9))
        pts['ball_' + s_] = ('foot_' + s_, (0, -bp.ah, -1.8))
    return a, gaits, checks, pts


# ------------------------------------------------------------------ 氷河喰らい(坑の町の奥の廃坑の主。ボス。元の大きさ = BOSS_GROW で拡大)
WORM_SEGS = 9


def glacier_worm():
    """氷河喰らい(廃坑の主。Lv36。依頼者の決定 2026-11-15: 掘り起こされた古い獣 = 氷河を掘る大蟲)。
    - モチーフの実物: 氷河に棲むコオリミミズ(氷の中で生きる小さな環形動物)、ムカデ(体節ごとの甲殻と短い脚)、アリジゴクとミミズトカゲの顎と掘り方
      (頭を楔にして押し進む・四方に開く口)。
    - モンハンの近いもの: 氷のアグナコトル(アグナコトル亜種。氷の中を潜って進み、足元から突き上げる・体を高く持ち上げて叩きつける・口から冷気の線)、
      ディアブロス(潜行からの突き上げ)、ナルガやガララアジャラ(長い体の薙ぎ払い)。借りる考え方: 潜る前に頭を床へ向ける合図、潜った所の床が揺れる跡、
      突き上げの前の印、体を高く持ち上げる長い合図からの叩きつけ、長い体をひねってからの薙ぎ。形・名前・絵は写さない。
    - ファンタジー(コンセプト「氷河に閉じ込められていた古い獣を、硬貨の買い手の採掘が掘り起こした」): 背の甲殻が古い氷河の氷の板に置き換わり、
      板の中に昔の坑夫の道具(つるはし・曲がった線路)と買い手の硬貨が閉じ込められている。頭は氷の楔(掘る為のシャベル)、口は四方に開く氷の牙の大顎、
      喉の奥が冷たく光る。第二形態で背の氷が割れて芯の青い結晶が突き出す(core_*。動き phase2 が骨を拡大する)= 弱点。目は無く、頭の脇に光る感覚の穴。"""
    m = Model()
    SHELL, SHELL_DK, BELLY, ICE, ICE_DK, GLOW, CLAW, WOOD, METAL, COIN, PIT = range(11)
    mats = {SHELL: ('chitin', (70, 84, 112)), SHELL_DK: ('chitin', (42, 50, 70)), BELLY: ('skin', (176, 182, 196)), ICE: ('crystal', (176, 226, 252)),
            ICE_DK: ('crystal', (100, 160, 220)), GLOW: ('glow', (150, 236, 255)), CLAW: ('bone', (214, 222, 232)), WOOD: ('wood', (104, 76, 50)),
            METAL: ('metal', (120, 124, 132)), COIN: ('metal', (214, 176, 72)), PIT: ('glow', (110, 200, 255))}
    decals = []
    body = m.part(m.root, (0, 12, 0), name='body')

    def trunk(part, w, h, L, z0=0.0):
        """体節の胴: 角を落とした太い筒(八角に近い断面)、前の縁の継ぎ目の環、腹。"""
        m.box(part, SHELL, -w / 2, -h / 2 + 2, z0, w, h - 4, L)
        m.box(part, SHELL, -w / 2 + 2.5, -h / 2, z0, w - 5, h, L)
        m.box(part, SHELL_DK, -w / 2 - 0.6, -h / 2 + 2.5, z0, w + 1.2, h - 5, 1.6)        # 継ぎ目の環
        m.box(part, BELLY, -w / 2 + 3, h / 2 - 1.2, z0 + 1, w - 6, 1.6, L - 2)

    def glacier(part, w, h, L, i, z0=0.0):
        """背の氷河: 大小の氷の塊が段になって重なり、上へ後ろへ反った氷の棘が突き出す(遠目で分かる大きさ)。"""
        big = 6.5 if i % 2 == 0 else 4.0
        m.box(part, ICE_DK, -w / 2 + 1, -h / 2 - 2.5, z0 + 1, w - 2, 3, L - 2)
        m.box(part, ICE if i % 2 else ICE_DK, -w * 0.32, -h / 2 - 2.5 - big, z0 + 2, w * 0.64, big, L * 0.55)
        m.box(part, ICE, -w * 0.22, -h / 2 - 2.5 - big * 0.6, z0 + L * 0.5, w * 0.44, big * 0.6, L * 0.45)
        decals.append((GLOW, part, -w * 0.32, -h / 2 - 2.6 - big, z0 + 2, w * 0.64, 0.4, 1.2))
        for sx, ln in ((-1, 7 + (i % 3) * 2), (0, 9 + (i % 2) * 4), (1, 6 + ((i + 1) % 3) * 2)):
            sp = m.part(part, (sx * w * 0.24, -h / 2 - 2.5 - big * 0.7, z0 + L * 0.45), (rad(32), 0, -sx * rad(14)))
            m.box(sp, ICE, -1.2, -ln, -1.2, 2.4, ln, 2.4)
            m.box(sp, ICE_DK, -0.6, -ln - 2, -0.6, 1.2, 2, 1.2)

    def pleura(part, w, h, L, z0=0.0, legs=True):
        """脇の甲殻の張り出し(下へ反る板)と、短い爪の脚 1 対。"""
        for sx in (-1, 1):
            pl = m.part(part, (sx * (w / 2 - 0.5), -h / 2 + 3, z0 + L * 0.5), (0, 0, sx * rad(-38)))
            m.box(pl, SHELL_DK, -0.6, -1, -L * 0.42, 1.2 + 3.5, 2.2, L * 0.84) if sx > 0 else m.box(pl, SHELL_DK, -4.1, -1, -L * 0.42, 4.7, 2.2, L * 0.84)
            if legs:
                lg = m.part(part, (sx * (w / 2 - 1.5), h / 2 - 2.5, z0 + L * 0.5), (rad(-18), 0, sx * rad(-50)))
                m.box(lg, SHELL_DK, -1.1, 0, -1.1, 2.2, 6, 2.2)
                cl = m.part(lg, (0, 6, 0), (rad(40), 0, 0))
                m.box(cl, CLAW, -0.8, 0, -0.8, 1.6, 3.5, 1.6)

    trunk(body, 26, 24, 16, -8)
    glacier(body, 26, 24, 16, 0, -8)
    pleura(body, 26, 24, 16, -8)
    # 後ろの体節(だんだん細く、腹は地面に着いたまま。休む形は緩い S 字)
    REST_YAW = (10, 8, 2, -9, -11, -6, 4, 9, 6)
    prev, ph, segs = body, 24.0, []
    for i in range(1, WORM_SEGS + 1):
        w = 25 - i * 1.6
        h = w * 0.92
        L = 17
        s = m.part(prev, (0, (ph - h) / 2, 8 if i == 1 else 15), (0, rad(REST_YAW[i - 1]), 0), name='seg%d' % i)
        trunk(s, w, h, L)
        glacier(s, w, h, L, i)
        pleura(s, w, h, L, legs=i <= 8)
        if i in (1, 3, 5, 7):                                            # 第二形態で突き出す芯の結晶(普段は板の下に小さく)
            c = m.part(s, (0, -h / 2 - 2.0, L * 0.3), name='core_%d' % i)
            m.box(c, GLOW, -0.6, -1.4, -0.6, 1.2, 1.4, 1.2)
            m.box(c, ICE, -0.3, -2.0, -0.3, 0.6, 0.6, 0.6)
        if i == 3:                                                       # 氷に閉じ込められたつるはし
            pk = m.part(s, (-w * 0.3, -h / 2 - 5.0, L * 0.35), (rad(-30), 0, rad(25)))
            m.box(pk, WOOD, -0.5, -8, -0.5, 1.0, 9, 1.0)
            m.box(pk, METAL, -3.5, -8.8, -0.6, 7, 1.2, 1.2)
        if i == 5:                                                       # 背に巻き付いた曲がった線路
            for k_, (rz, yy) in enumerate(((-60, -h / 2 + 2), (0, -h / 2 - 3.2), (60, -h / 2 + 2))):
                rl = m.part(s, ((k_ - 1) * w * 0.44, yy, 3), (0, 0, rad(rz)))
                m.box(rl, METAL, -2.6, -0.3, -0.3, 5.2, 0.7, 0.7)
                m.box(rl, METAL, -2.6, -0.3, 3.4, 5.2, 0.7, 0.7)
        if i in (2, 6):                                                  # 板の中の買い手の硬貨
            for k_ in range(3):
                m.box(s, COIN, -w * 0.3 + k_ * w * 0.25, -h / 2 - 2.8, 3 + k_ * 3, 1.6, 0.6, 1.6)
        segs.append(s)
        prev, ph = s, h
    # 尾の先: 氷の錐
    tip = m.part(prev, (0, 0, 16), name='tail')
    for k_ in range(5):
        r_ = 5.0 - k_ * 0.9
        m.box(tip, ICE if k_ % 2 else ICE_DK, -r_, -r_, k_ * 2.6, 2 * r_, 2 * r_, 2.8)
    # 首(3 節で高く持ち上がる)と頭
    n1 = m.part(body, (0, -4, -7), (rad(-52), 0, 0), name='neck1')
    trunk(n1, 23, 22, 18, -18)
    glacier(n1, 23, 22, 18, 1, -18)
    n2 = m.part(n1, (0, 0, -17), (rad(-30), 0, 0), name='neck2')
    trunk(n2, 21, 20, 17, -17)
    glacier(n2, 21, 20, 17, 2, -17)
    n3 = m.part(n2, (0, 0, -16), (rad(-6), 0, 0), name='neck3')
    trunk(n3, 20, 19, 15, -15)
    glacier(n3, 20, 19, 15, 3, -15)
    head = m.part(n3, (0, 0, -14), (rad(92), 0, 0), name='head')
    m.box(head, SHELL, -12, -10, -18, 24, 20, 18)
    m.box(head, SHELL, -10, -12, -16, 20, 24, 14)
    m.box(head, SHELL_DK, -12.4, -2, -18.4, 24.8, 7, 3)
    # 氷の楔(掘る為のシャベル): 頭の上から前へ大きく張り出す
    wedge = m.part(head, (0, -11, -6), (rad(-14), 0, 0), name='wedge')
    m.box(wedge, ICE, -12, -4, -18, 24, 4, 20)
    m.box(wedge, ICE_DK, -9, -6.5, -13, 18, 2.5, 13)
    m.box(wedge, ICE, -4, -9, -9, 8, 3, 8)
    m.box(wedge, GLOW, -8, -4.2, -18.2, 16, 0.6, 1)
    for sx in (-1, 1):                                                   # 頭の脇の角(後ろへ反る氷)
        hn = m.part(head, (sx * 11, -7, -4), (rad(40), 0, sx * rad(32)))
        m.box(hn, ICE, -1.5, -9, -1.5, 3, 9, 3)
        m.box(hn, ICE_DK, -0.8, -13, -0.8, 1.6, 4, 1.6)
    # 四方に開く大顎(上・下・左・右)。内側に氷の牙、先に鉤
    jaws = {'jaw_u': ((0, -6, -18), (-6.5, -2, -14, 13, 4, 14)), 'jaw_d': ((0, 6, -18), (-6.5, -2, -14, 13, 4, 14)),
            'jaw_l': ((7, 0, -18), (-2, -6.5, -14, 4, 13, 14)), 'jaw_r': ((-7, 0, -18), (-2, -6.5, -14, 4, 13, 14))}
    for nm, (at, (x, y, z, w, h, d)) in jaws.items():
        j = m.part(head, at, name=nm)
        m.box(j, SHELL_DK, x, y, z, w, h, d)
        if nm in ('jaw_u', 'jaw_d'):
            sy = 1 if nm == 'jaw_u' else -1
            for k_ in range(5):
                m.box(j, ICE, -5.5 + k_ * 2.5, (2 if sy > 0 else -4.5), -13 + (k_ % 2) * 2, 1.4, 2.5, 1.4)
            m.box(j, CLAW, -2, (1.5 if sy > 0 else -4), -16.5, 4, 2.5, 3)
        else:
            sx = 1 if nm == 'jaw_l' else -1
            for k_ in range(5):
                m.box(j, ICE, (-4.5 if sx > 0 else 2), -5.5 + k_ * 2.5, -13 + (k_ % 2) * 2, 2.5, 1.4, 1.4)
            m.box(j, CLAW, (-4 if sx > 0 else 1.5), -2, -16.5, 2.5, 4, 3)
    m.box(head, GLOW, -4.5, -4.5, -18.6, 9, 9, 0.8)                     # 喉の奥の冷たい光
    m.box(head, ICE_DK, -6, -6, -18.3, 12, 12, 0.4)
    decals += [(PIT, head, -12.2, -6, -15, 0.4, 1.6, 1.6), (PIT, head, -12.2, -2, -11, 0.4, 1.4, 1.4), (PIT, head, -12.2, -6, -7, 0.4, 1.2, 1.2),
               (PIT, head, 11.8, -6, -15, 0.4, 1.6, 1.6), (PIT, head, 11.8, -2, -11, 0.4, 1.4, 1.4), (PIT, head, 11.8, -6, -7, 0.4, 1.2, 1.2)]
    return m, mats, 36.0, decals


def glacier_worm_anims():
    """氷河喰らいの動き。脚は飾り(歩かない): 体節を左右にくねらせる波が頭から尾へ流れ、体は滑るように進む。首は持ち上げたまま、頭は相手へ向く。
    潜る(burrow・geyser): 頭を床へ向けて突っ込み、体ごと床の下へ沈む → 床の下(見えない。Java が姿を消す)→ 突き上げて体を高く持ち上げ、落ち着く。"""
    mob = 'glacier_worm'
    SEGS = ['seg%d' % i for i in range(1, WORM_SEGS + 1)]
    NECK = ('neck1', 'neck2', 'neck3')
    CORES = ['core_%d' % i for i in (1, 3, 5, 7)]

    def serp(pose, t, amp, L, lift=0.0):
        """体節の横の波(頭から尾へ流れる)。lift: 体節を上下にも少し波打たせる。"""
        for i, s in enumerate(SEGS):
            pose.r(s, y=amp * S(t, L, ph=-0.11 * (i + 1)), x=lift * S(t, L, ph=-0.11 * (i + 1) + 0.25))
        pose.r('tail', y=amp * 1.2 * S(t, L, ph=-0.11 * (WORM_SEGS + 1)))
        return pose

    def neck(pose, rear=0.0, dip=0.0, yaw=0.0, head=0.0):
        """rear: 持ち上げ(負 = 高く)、dip: 頭を下げる、yaw: 首の横向き、head: 頭だけの縦の向き。"""
        pose.r('neck1', x=rear * 0.5 + dip * 0.4, y=yaw * 0.4).r('neck2', x=rear * 0.3 + dip * 0.35, y=yaw * 0.35).r('neck3', x=rear * 0.2 + dip * 0.25, y=yaw * 0.25)
        return pose.r('head', x=head - rear * 0.6)

    def jaws(pose, o):
        """大顎の開き(0 = 閉じ、1 = 全開)。"""
        return pose.r('jaw_u', x=-38 * o).r('jaw_d', x=38 * o).r('jaw_l', y=-38 * o).r('jaw_r', y=38 * o)

    def idle(t):
        pose = Pose()
        serp(pose, t, 3.0, 6.0)
        neck(pose, rear=3 * S(t, 5.0), yaw=10 * S(t, 9.0, ph=0.2), head=4 * S(t, 4.5, ph=0.4))
        jaws(pose, 0.12 + 0.1 * max(0, S(t, 3.0)))
        return pose.p('body', y=0.3 * S(t, 4.0))

    WL, WS = 1.6, 51.0
    def walk(t):
        pose = Pose()
        serp(pose, t, 9.0, WL, lift=1.5)
        neck(pose, rear=2 * S(t, WL / 2), yaw=-6 * S(t, WL, ph=0.1), head=-2 * S(t, WL / 2))
        jaws(pose, 0.1)
        return pose
    RL, RS = 0.8, 64.0
    def run(t):
        pose = Pose()
        serp(pose, t, 14.0, RL, lift=2.0)
        neck(pose, rear=8, dip=10, yaw=-8 * S(t, RL, ph=0.1))
        jaws(pose, 0.25)
        return pose

    def bite(t):  # 頭を引いて大顎を開き、首を伸ばして噛み付く
        ph, k = phase(t, mob, 'bite')
        pose = Pose()
        serp(pose, t, 2.0, 3.0)
        if ph == 'wind': c = sm(k); neck(pose, rear=-12 * c, head=-10 * c); jaws(pose, c)
        elif ph == 'act': q = sm(min(1, k / 0.4)); neck(pose, rear=-12 + 30 * q, dip=14 * q, head=-10 + 18 * q); jaws(pose, 1 - q)
        else: r_ = 1 - sm(k); neck(pose, rear=18 * r_, dip=14 * r_, head=8 * r_); jaws(pose, 0.1)
        return pose

    def sweep(t):  # 長い体を一度反対へひねってから、尾を大きく薙ぐ(体の周りの円)
        ph, k = phase(t, mob, 'sweep')
        pose = Pose()
        if ph == 'wind': c = sm(k); sw = -28 * c; turn = 20 * c
        elif ph == 'act': q = sm(k); sw = -28 + 70 * q; turn = 20 - 50 * q
        else: r_ = 1 - sm(k); sw = 42 * r_; turn = -30 * r_
        for i, s in enumerate(SEGS): pose.r(s, y=sw * (0.5 + 0.06 * i))
        neck(pose, rear=-4, yaw=-turn)
        pose.r('body', y=turn)
        return jaws(pose, 0.2)

    def slam(t):  # 体を高く持ち上げ(長い合図)、頭の氷の楔から前へ叩きつける。しばらく頭が床に刺さる
        ph, k = phase(t, mob, 'slam')
        pose = Pose()
        serp(pose, t, 2.0, 3.0)
        if ph == 'wind':
            c = sm(k); neck(pose, rear=-34 * c, head=-14 * c); jaws(pose, 0.4 * c); pose.p('body', y=2.5 * c)
        elif ph == 'act':
            q = sm(min(1, k / 0.18)); neck(pose, rear=-34 + 80 * q, dip=26 * q, head=-14 + 40 * q + 4 * S(k, 0.25) * q); jaws(pose, 0.4 * (1 - q)); pose.p('body', y=2.5 - 3.5 * q)
        else:
            stuck = kp(k, [(0, 1.0), (0.55, 1.0), (1.0, 0.0)])
            neck(pose, rear=46 * stuck, dip=26 * stuck, head=26 * stuck + 4 * S(k, 0.2) * stuck); pose.p('body', y=-1.0 * stuck)
        return pose

    def breath(t):  # 大顎を全開にして首を前へ倒し、冷気の線を吐く(左右へ少し振る)
        ph, k = phase(t, mob, 'breath')
        pose = Pose()
        serp(pose, t, 1.5, 3.0)
        if ph == 'wind': c = sm(k); neck(pose, rear=-16 * c, head=-14 * c); jaws(pose, 0.5 * c)
        elif ph == 'act': neck(pose, rear=6, dip=8, head=6, yaw=10 * math.sin(k * math.pi * 2)); jaws(pose, 1.0 + 0.05 * S(k, 0.1))
        else: r_ = 1 - sm(k); neck(pose, rear=6 * r_, dip=8 * r_, head=6 * r_); jaws(pose, r_)
        return pose

    def spit(t):  # 首を引いて、3 回に分けて氷塊を吐く
        ph, k = phase(t, mob, 'spit')
        pose = Pose()
        serp(pose, t, 2.0, 3.0)
        if ph == 'wind': c = sm(k); neck(pose, rear=-14 * c, head=-12 * c); jaws(pose, 0.3 * c)
        elif ph == 'act':
            j = max(0.0, 1 - ((k * 3) % 1.0) / 0.35)
            neck(pose, rear=-14 + 18 * j, dip=6 * j, head=-12 + 16 * j); jaws(pose, 0.3 + 0.7 * j)
        else: r_ = 1 - sm(k); neck(pose, rear=-4 * r_, head=-4 * r_); jaws(pose, 0.3 * r_)
        return pose

    SINK = 95.0                                                     # 床の下へ沈む量(px。元の大きさ)
    def dive(pose, k):
        """潜る: 頭を床へ向けて突っ込み(前半)、体ごと沈む(後半)。"""
        a, b = sm(min(1, k / 0.45)), sm(max(0, (k - 0.35) / 0.65))
        neck(pose, rear=50 * a, dip=30 * a, head=30 * a)
        jaws(pose, 0.6 * a)
        for i, s in enumerate(SEGS): pose.r(s, x=-6 * b * (1 if i < 3 else 0.3))
        return pose.p('body', y=-SINK * b, z=-6 * b)

    def emerge(pose, k):
        """突き上げ: 床の下から頭を上に体を高く伸ばして出て(前半)、落ち着く(後半)。"""
        up = sm(min(1, k / 0.35))
        settle = sm(max(0, (k - 0.45) / 0.55))
        neck(pose, rear=-40 * (1 - settle), head=-24 * (1 - settle))
        jaws(pose, 0.9 * (1 - settle) + 0.1)
        return pose.p('body', y=-SINK * (1 - up) + 4 * up * (1 - settle))

    def burrow_like(name):
        def fn(t):
            ph, k = phase(t, mob, name)
            pose = Pose()
            if ph == 'wind': return dive(pose, k)
            if ph == 'act': return neck(pose, rear=40).p('body', y=-SINK - 30)        # 床の下(見えない)
            return emerge(pose, k)
        return fn

    def tremor(t):  # 体を持ち上げて 2 度、床を叩いて揺らす(天井の氷柱が落ちる)
        ph, k = phase(t, mob, 'tremor')
        pose = Pose()
        if ph == 'wind': c = sm(k); neck(pose, rear=-28 * c, head=-10 * c); jaws(pose, 0.5 * c); pose.p('body', y=2 * c)
        elif ph == 'act':
            h = abs(math.sin(k * 2 * math.pi))                        # 2 度の叩きつけ
            neck(pose, rear=-28 + 50 * (1 - h), dip=14 * (1 - h), head=-10 + 20 * (1 - h)); jaws(pose, 0.5)
            for i, s in enumerate(SEGS): pose.r(s, x=3 * (1 - h) * S(k, 0.25, ph=i * 0.1))
            pose.p('body', y=2 - 3 * (1 - h))
        else: r_ = 1 - sm(k); neck(pose, rear=14 * r_, dip=8 * r_); jaws(pose, 0.2)
        return pose

    def charge(t):  # 頭を低く構えて体を S 字に縮め、速いくねりで真っ直ぐ突き進む
        ph, k = phase(t, mob, 'charge')
        pose = Pose()
        if ph == 'wind':
            c = sm(k); neck(pose, rear=10 * c, dip=16 * c, head=-6 * c); jaws(pose, 0.3 * c)
            for i, s in enumerate(SEGS): pose.r(s, y=22 * c * (1 if i % 4 < 2 else -1))
        elif ph == 'act': serp(pose, t, 18.0, 0.5, lift=2.5); neck(pose, rear=10, dip=16, head=-6); jaws(pose, 0.5)
        else:
            r_ = 1 - sm(k); neck(pose, rear=10 * r_ - 10 * math.sin(math.pi * k), dip=16 * r_); jaws(pose, 0.2)
            for i, s in enumerate(SEGS): pose.r(s, y=10 * r_ * S(k, 0.5, ph=i * 0.1))
        return pose

    def roar(t):
        ph, k = phase(t, mob, 'roar')
        pose = Pose()
        up = kp(t, [(0, 0.0), (0.25, 1.0), (1.6, 1.0), (2.0, 0.0)])
        neck(pose, rear=-36 * up, head=-30 * up + 3 * S(t, 0.12) * up)
        jaws(pose, 1.1 * up)
        for i, s in enumerate(SEGS): pose.r(s, y=4 * up * S(t, 0.2, ph=i * 0.1))
        return pose

    def phase2(t):  # 第二形態: 背の氷が割れて、芯の結晶が突き出たまま脈打つ(別の層で流し続ける)
        pose = Pose()
        for i, c in enumerate(CORES):
            pulse = 0.4 * S(t, 2.0, ph=i * 0.25)
            pose.s(c, (4.0 + pulse, 5.5 + pulse, 4.0 + pulse))
        return pose

    def hold(pose, k):
        neck(pose, rear=12 * k, head=10 * k)
        jaws(pose, 0.6 * k)

    def collapse(pose, k, dead):
        # 首が崩れて頭が床に落ち、体節が力を失って伸びる
        c = sm(k)
        neck(pose, rear=55 * c, dip=30 * c, head=10 * c + 10 * dead)
        jaws(pose, 0.5 * c + 0.4 * dead)
        for i, s in enumerate(SEGS): pose.r(s, y=(6 * c + 4 * dead) * (1 if i % 2 else -1))
        return pose.p('body', y=-1.5 * c)

    a = {'idle': sample(18.0, idle, step=0.1), 'walk': sample(WL, walk, step=WL / 24), 'run': sample(RL, run, step=RL / 16),
         'phase2': sample(4.0, phase2, step=0.1)}
    for name, fn in (('bite', bite), ('sweep', sweep), ('slam', slam), ('breath', breath), ('spit', spit), ('burrow', burrow_like('burrow')),
                     ('tremor', tremor), ('charge', charge), ('geyser', burrow_like('geyser')), ('roar', roar)):
        a[name] = sample(length(mob, name), fn, loop=False)
    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', WL, WS, 0.0), gait_entry('run', RL, RS, 3.0)], {}, {}


# ------------------------------------------------------------------ 若木の番兵(精鋭)
def sentinel():
    """若木の番兵。森を守る若い木の巨人: 太く短い脚(根の足)・幹の胴・節くれた顔に琥珀の目・頭に葉の冠・長い枝の腕と根の爪。
    幹には苔と、樹液の光る割れ目。"""
    m = Model()
    BARK, DARK, LEAF, LEAF2, MOSS, EYE, SAP = range(7)
    mats = {BARK: ('wood', (106, 80, 54)), DARK: ('wood', (72, 54, 38)), LEAF: ('moss', (76, 136, 50)), LEAF2: ('moss', (112, 162, 62)),
            MOSS: ('moss', (92, 120, 58)), EYE: ('eye', (255, 206, 96)), SAP: ('glow', (255, 178, 78))}
    body = m.part(m.root, (0, 2.0, 0), name='body')                   # 骨盤
    m.box(body, DARK, -5, -4, -4, 10, 6, 8)
    feet = {}
    for s, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 3.5, 0, 0), (rad(-12), 0, 0), name='thigh_' + s)
        m.box(th, BARK, -2.5, -1, -2.5, 5, 10, 5)
        sh = m.part(th, (0, 9.0, 0), (rad(24), 0, 0), name='shin_' + s)
        m.box(sh, BARK, -2.5, -0.5, -2.5, 5, 9, 5)
        ft = m.part(sh, (0, 8.5, 0), (rad(-12), 0, 0), name='foot_' + s)
        m.box(ft, DARK, -3, -1.18, -4.5, 6, 4, 8)
        m.box(ft, DARK, -3, 1.82, -6.5, 1, 1, 2)                       # 根の指
        m.box(ft, DARK, 2, 1.82, -6.5, 1, 1, 2)
        feet[s] = ft
    torso = m.part(body, (0, -3.5, 0), (rad(8), 0, 0), name='torso')
    m.box(torso, BARK, -7, -16, -5, 14, 16, 10)
    m.box(torso, MOSS, -7.5, -17, -5.5, 15, 3, 11)                    # 肩の苔
    core = m.part(torso, (0, -9, -5), name='core')                    # 樹液の光る割れ目
    m.box(core, SAP, -1, -3, -0.5, 2, 6, 1)
    head = m.part(torso, (0, -16, -1), name='head')
    m.box(head, BARK, -4, -6, -4, 8, 6, 8)
    crown = m.part(head, (0, -6, 0), name='crown')
    m.box(crown, LEAF, -7, -5, -7, 14, 5, 14)
    m.box(crown, LEAF2, -5, -8, -5, 10, 3, 10)
    m.box(crown, DARK, -0.5, -10, -0.5, 1, 3, 1)                      # 新芽の枝
    m.box(crown, LEAF2, -1.5, -11, -1.5, 3, 1, 3)
    hands = {}
    for s, sx in (('l', 1), ('r', -1)):
        a = m.part(torso, (sx * 9, -14, 0), (rad(-6), 0, 0), name='arm_' + s)
        m.box(a, BARK, -2.5, -2, -2.5, 5, 11, 5)
        m.box(a, LEAF, -3.5, -4, -3.5, 7, 3, 7)                        # 肩の葉
        fa = m.part(a, (0, 10, 0), (rad(-12), 0, 0), name='forearm_' + s)
        m.box(fa, BARK, -2, -0.5, -2, 4, 10, 4)
        hd = m.part(fa, (0, 9.5, 0), name='hand_' + s)
        m.box(hd, DARK, -3, 0, -3, 6, 3, 6)
        for fx, fz in ((-2.5, -2.5), (1.5, -2.5), (-0.5, 1.5)):
            m.box(hd, DARK, fx, 3, fz, 1, 4, 1)                          # 根の爪
        hands[s] = hd
    ground_biped(m, body, 2.82)
    decals = [
        (EYE, head, -3, -4, -4.2, 2, 1, 0.4), (EYE, head, 1, -4, -4.2, 2, 1, 0.4),
        (DARK, head, -3.5, -5, -4.2, 3, 0.6, 0.4), (DARK, head, 0.5, -5, -4.2, 3, 0.6, 0.4),       # 眉の節
        (DARK, head, -2, -2, -4.2, 4, 1, 0.4),                                                   # 口の割れ目
        (DARK, torso, -5, -14, -5.2, 1, 12, 0.4), (DARK, torso, 4, -13, -5.2, 1, 11, 0.4),        # 樹皮の溝
        (DARK, torso, -7.2, -15, -3, 0.4, 13, 1), (DARK, torso, 6.8, -12, 1, 0.4, 10, 1),
        (SAP, torso, -1.5, -12.5, -5.3, 3, 1, 0.4), (SAP, torso, -1.5, -5.5, -5.3, 3, 1, 0.4),
        (MOSS, feet['l'], -3, -1.4, -3, 6, 0.4, 4), (MOSS, feet['r'], -3, -1.4, -3, 6, 0.4, 4),
        (LEAF2, crown, -7.2, -4, -4, 0.4, 2, 3), (LEAF2, crown, 6.8, -3, 1, 0.4, 2, 3),
    ]
    upright(m)                                                     # 人型は真っ直ぐ立つ(依頼者の指示 2026-11-19)
    return m, mats, 22.0, decals


# ------------------------------------------------------------------ 凍った鍵守り(グラシエの精鋭。骨は若木の番兵と同じ約束 = 動きを共用)
def keeper():
    """凍った鍵守り。封印の鍵を預かった古い番人が、番を続けるために自ら氷に籠もった姿。石の甲冑の継ぎ目から氷が内側から突き破って生え、
    左肩と背から大きな氷晶の房、兜の上に氷の冠、胸の真ん中に光る鍵穴(封印の刻印)。右手に体ほどの大きな鍵(先の歯は氷に包まれて光る)、
    左手に小さな鍵の束。背に凍って固まった外套(裾に氷柱)。"""
    m = Model()
    STONE, DARK, ICE, ICE_DK, CLOTH, EYE, RUNE, METAL = range(8)
    mats = {STONE: ('stone', (128, 134, 146)), DARK: ('stone', (82, 88, 102)), ICE: ('crystal', (178, 226, 250)), ICE_DK: ('crystal', (100, 158, 214)),
            CLOTH: ('cloth', (54, 70, 104)), EYE: ('glow', (150, 232, 255)), RUNE: ('glow', (170, 240, 255)), METAL: ('metal', (150, 156, 170))}
    def spike(parent, at, rot, w, h, mat=ICE, tip=True):
        """氷晶の柱 1 本(根元が太く、先が細い。先は光る)。"""
        sp = m.part(parent, at, rot)
        m.box(sp, mat, -w / 2, -h, -w / 2, w, h, w)
        if tip: m.box(sp, ICE, -w / 4, -h - w * 0.9, -w / 4, w / 2, w * 0.9, w / 2)
        return sp
    body = m.part(m.root, (0, 2.0, 0), name='body')
    m.box(body, DARK, -5, -4, -4, 10, 6, 8)
    m.box(body, CLOTH, -3, 1, -4.6, 6, 7, 0.6)                        # 前垂れ(凍って硬い)
    m.box(body, ICE, -3, 7.6, -4.7, 6, 0.8, 0.8)
    feet = {}
    for s_, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 3.5, 0, 0), (rad(-12), 0, 0), name='thigh_' + s_)
        m.box(th, STONE, -2.5, -1, -2.5, 5, 10, 5)
        m.box(th, DARK, -2.8, 6.5, -2.8, 5.6, 2, 5.6)                 # 膝当て
        sh = m.part(th, (0, 9.0, 0), (rad(24), 0, 0), name='shin_' + s_)
        m.box(sh, STONE, -2.5, -0.5, -2.5, 5, 9, 5)
        spike(sh, (sx * 0.6, 3.0, -2.4), (rad(-62), 0, sx * rad(14)), 1.8, 3.2, ICE_DK)     # 脛を破って生えた氷
        ft = m.part(sh, (0, 8.5, 0), (rad(-12), 0, 0), name='foot_' + s_)
        m.box(ft, DARK, -3, -1.18, -4.5, 6, 4, 8)
        m.box(ft, ICE_DK, -3.2, 1.6, -4.8, 6.4, 1.2, 8.6)              # 足に張りついた氷
        feet[s_] = ft
    torso = m.part(body, (0, -3.5, 0), (rad(8), 0, 0), name='torso')
    m.box(torso, STONE, -7, -16, -5, 14, 16, 10)
    m.box(torso, DARK, -7.4, -4, -5.4, 14.8, 3, 10.8)                 # 帯
    m.box(torso, ICE, -4, -13.5, -5.6, 8, 8, 0.8)                     # 胸の氷の窓(奥に鍵穴)
    m.box(torso, CLOTH, -6.5, -15.5, 5, 13, 19, 1)                    # 凍った外套
    for i, x in enumerate((-5.5, -2.5, 0.5, 3.5)):
        m.box(torso, ICE, x, 3.5, 5.1, 1.2, 2.5 + (i % 2) * 1.5, 0.8)   # 外套の裾の氷柱
    core = m.part(torso, (0, -9.5, -5.7), name='core')                # 封印の鍵穴(光る)
    m.box(core, RUNE, -1.2, -2.6, -0.3, 2.4, 2.4, 0.6)
    m.box(core, RUNE, -0.5, -0.4, -0.3, 1.0, 2.8, 0.6)
    # 左肩と背の氷晶の房(甲冑を内側から突き破った)
    for at, rot, w, h in (((5.5, -16, -1), (rad(-10), 0, rad(30)), 3.2, 11), ((7, -14, 2), (rad(20), 0, rad(55)), 2.6, 8),
                          ((3.5, -16, 2.5), (rad(28), 0, rad(8)), 2.4, 9), ((6.5, -12, -3.5), (rad(-35), 0, rad(70)), 2.0, 6),
                          ((-2, -14, 5.5), (rad(55), 0, rad(-12)), 2.6, 9), ((1.5, -9, 5.5), (rad(62), 0, rad(18)), 2.0, 7),
                          ((-5, -8, 5.5), (rad(70), 0, rad(-30)), 1.8, 5)):
        spike(torso, at, rot, w, h, ICE if w > 2.3 else ICE_DK)
    head = m.part(torso, (0, -16, -1), name='head')
    m.box(head, STONE, -4, -7, -4, 8, 7, 8)                           # 大兜
    m.box(head, DARK, -4.3, -4.2, -4.3, 8.6, 1.4, 8.6)
    m.box(head, DARK, -0.6, -7, -4.4, 1.2, 7, 0.6)                    # 鼻筋
    crown = m.part(head, (0, -7, 0), name='crown')                    # 氷の冠(5 本の棘)
    m.box(crown, ICE_DK, -4, -1.2, -4, 8, 1.2, 8)
    for i, (x, z, h) in enumerate(((0, -3, 8), (-3, -1.5, 6), (3, -1.5, 6), (-2.5, 2.5, 5), (2.5, 2.5, 5))):
        spike(crown, (x, -1, z), (rad(-8 if z < 0 else 12), 0, rad(-x * 4)), 1.8 if i else 2.2, h)
    hands = {}
    for s_, sx in (('l', 1), ('r', -1)):
        a = m.part(torso, (sx * 9, -14, 0), (rad(-6), 0, 0), name='arm_' + s_)
        m.box(a, STONE, -2.5, -2, -2.5, 5, 11, 5)
        m.box(a, DARK, -3.6, -4, -3.6, 7.2, 4, 7.2)                    # 肩当て
        fa = m.part(a, (0, 10, 0), (rad(-12), 0, 0), name='forearm_' + s_)
        m.box(fa, STONE, -2, -0.5, -2, 4, 10, 4)
        m.box(fa, ICE_DK, -2.4, 4, -2.4, 4.8, 5, 4.8)                  # 籠手に張りついた氷
        if s_ == 'l': spike(fa, (2, 2, 0), (0, 0, rad(-50)), 1.6, 4, ICE_DK)       # 左の籠手を破った氷
        hd = m.part(fa, (0, 9.5, 0), name='hand_' + s_)
        m.box(hd, DARK, -3, 0, -3, 6, 3, 6)
        hands[s_] = hd
    # 右手の大きな鍵(握りの上に輪、下へ長い柄、先に氷で包まれた歯)
    key = m.part(hands['r'], (0, 1.5, 0), name='key')
    m.box(key, METAL, -1.1, -5, -1.1, 2.2, 22, 2.2)                   # 柄
    m.box(key, METAL, -2.6, -9.5, -0.8, 5.2, 1.2, 1.6)                # 輪
    m.box(key, METAL, -2.6, -6.2, -0.8, 5.2, 1.2, 1.6)
    m.box(key, METAL, -2.6, -9.5, -0.8, 1.2, 4.5, 1.6)
    m.box(key, METAL, 1.4, -9.5, -0.8, 1.2, 4.5, 1.6)
    m.box(key, ICE_DK, -2.0, 11, -2.0, 4.0, 7, 4.0)                    # 歯を包む氷
    m.box(key, ICE, -1.4, 11.6, -7.0, 2.8, 2.4, 5.4)                   # 歯(前へ)
    m.box(key, ICE, -1.4, 14.8, -5.8, 2.8, 2.2, 4.2)
    m.box(key, ICE, -1.0, 11.0, -8.6, 2.0, 1.6, 1.8)
    m.box(key, RUNE, -0.5, 12.2, -7.2, 1.0, 1.2, 1.2)
    m.box(key, RUNE, -0.5, 13.0, -2.2, 1.0, 3.0, 0.4)
    # 左手の鍵の束(輪に下がった小さな鍵 3 本)
    ring = m.part(hands['l'], (0, 3, -1.5), name='keyring')
    m.box(ring, METAL, -1.2, 0, -0.2, 2.4, 0.5, 0.4)
    for i, x in enumerate((-1.0, 0.0, 1.0)):
        m.box(ring, METAL, x - 0.2, 0.5, -0.2, 0.4, 3 + i * 0.6, 0.4)
        m.box(ring, METAL, x - 0.2, 3 + i * 0.6, -0.9, 0.4, 0.6, 0.8)
    ground_biped(m, body, 2.82)
    decals = [
        (EYE, head, -3, -4.6, -4.2, 2.6, 0.7, 0.4), (EYE, head, 0.4, -4.6, -4.2, 2.6, 0.7, 0.4),    # 兜の覗き穴の光
        (DARK, torso, -5, -14, -5.2, 1, 12, 0.4), (DARK, torso, 4, -13, -5.2, 1, 11, 0.4),
        (ICE_DK, torso, -7.2, -15, -3, 0.4, 13, 1), (ICE_DK, torso, 6.8, -12, 1, 0.4, 10, 1),       # 継ぎ目から滲む氷
        (RUNE, torso, -1.0, -15.3, -5.3, 2, 1, 0.4), (RUNE, torso, -1.0, -2.6, -5.5, 2, 1, 0.4),
        (ICE, feet['l'], -3, -1.4, -3, 6, 0.4, 4), (ICE, feet['r'], -3, -1.4, -3, 6, 0.4, 4),
    ]
    upright(m)                                                     # 人型は真っ直ぐ立つ(依頼者の指示 2026-11-19)
    return m, mats, 22.0, decals


def sentinel_anims(mob='sapling_sentinel', build=sentinel):
    """若木の番兵の動き。重い体の歩き(番人と同じ考え): 回転は遅く、足が着くたびに腰が沈み、ゆっくり持ち上がる。枝の腕は大きく遅れて揺れ、
    葉の冠は歩みに合わせて揺れる。"""
    bp = Biped(Skel(build()[0]), heel=3.0, ball=3.8)

    def arms(pose, swing=0.0, bend=0.0, out=4.0):
        pose.r('arm_l', x=-swing, z=-out).r('forearm_l', x=-bend).r('arm_r', x=swing, z=out).r('forearm_r', x=-bend)
        return pose

    def stand(pose, dy=0.0, df=0.0, lean=0.0, feet=None):
        pose.p('body', y=dy, z=-df).r('torso', x=lean)
        bp.place(pose, feet)
        return pose

    def idle(t):
        br = S(t, 3.6)
        pose = stand(Pose(), dy=-0.6 + 0.4 * br, lean=1.5 * br)
        arms(pose, swing=2 * br, bend=6, out=4 + 2 * br)
        return pose.r('crown', z=3 * S(t, 7.2), x=2 * br).r('head', y=8 * S(t, 7.2, ph=0.25)).s('core', 1 + 0.08 * S(t, 1.8))

    # 歩き: 1.15 ブロック/秒。周期 1.3 秒・歩幅 23.9px・接地率 0.65
    WL, WS, WD = 1.3, 23.9, 0.65
    def walk_extra(pose, p, yw):
        arms(pose, swing=12 * math.cos(2 * math.pi * (p - 0.08)), bend=10 + 4 * math.cos(2 * math.pi * (p - 0.15)), out=5)
        pose.r('crown', z=-4 * math.sin(2 * math.pi * (p - 0.2)), x=2 * math.cos(4 * math.pi * (p - 0.25)))
    def walk_body(p):
        d = (p * 2) % 1.0
        sink = kp(d, [(0, 0.0), (0.12, -1.2), (0.55, 0.3), (1.0, 0.0)])
        return dict(dy=-1.0 + sink, lean=4)
    walk = bp.gait(WL, WS, WD, walk_body, lift=2.0, strike=8, toe_off=30, yaw=6, roll=3, sway=1.0, extra=walk_extra)

    def smash(t):  # 両腕を頭の上へ高く振り上げ、体ごと前へ叩き下ろす
        ph, k = phase(t, mob, 'smash')
        if ph == 'wind':
            c = sm(k)
            pose = stand(Pose(), dy=-1.0 * c, df=-1.4 * c, lean=-14 * c)
            arms(pose, bend=30 * c, out=4 + 6 * c).r('arm_l', x=-150 * c).r('arm_r', x=-150 * c)
            return pose.r('head', x=-14 * c).r('crown', x=-8 * c)
        if ph == 'act':
            qk = sm(min(1, k / 0.5))
            pose = stand(Pose(), dy=-1.0 - 2.4 * qk, df=-1.4 + 4.4 * qk, lean=-14 + 44 * qk)
            arms(pose, bend=30 - 25 * qk, out=10 - 6 * qk).r('arm_l', x=-150 + 120 * qk).r('arm_r', x=-150 + 120 * qk)
            return pose.r('head', x=-14 + 24 * qk).r('crown', x=-8 + 18 * qk)
        r = 1 - sm(k)
        pose = stand(Pose(), dy=-3.4 * r, df=3.0 * r, lean=30 * r)
        arms(pose, bend=5, out=4).r('arm_l', x=-30 * r).r('arm_r', x=-30 * r)
        return pose.r('head', x=10 * r).r('crown', x=10 * r)

    def roots(t):  # 腰を落として両腕の爪を地面へ突き立て、根を相手の足元から突き上げる
        ph, k = phase(t, mob, 'roots')
        if ph == 'wind':
            c = sm(min(1, k * 1.6))
            pose = stand(Pose(), dy=-4.0 * c, lean=34 * c)
            arms(pose, bend=10 * c, out=4 + 14 * c).r('arm_l', x=-70 * c).r('arm_r', x=-70 * c)
            return pose.r('head', x=-20 * c).s('core', 1 + 0.4 * c)
        if ph == 'act':
            pose = stand(Pose(), dy=-4.0 + 0.3 * S(t, 0.1), lean=34)
            arms(pose, bend=10, out=18).r('arm_l', x=-70 + 3 * S(t, 0.1)).r('arm_r', x=-70 - 3 * S(t, 0.1))
            return pose.r('head', x=-20).s('core', 1.5 + 0.2 * S(t, 0.2))
        r = 1 - sm(k)
        pose = stand(Pose(), dy=-4.0 * r, lean=34 * r)
        arms(pose, bend=10 * r, out=4 + 14 * r).r('arm_l', x=-70 * r).r('arm_r', x=-70 * r)
        return pose.r('head', x=-20 * r).s('core', 1 + 0.4 * r)

    def hold(pose, k):
        pose.p('body', y=-1.2 * k)
        bp.place(pose)
        arms(pose, bend=12 * k, out=4 + 8 * k)
        pose.r('crown', x=8 * k)

    def collapse(pose, k, dead):
        # 片膝をつく(番人と同じ): 右の膝が地面に落ち、左足は前で踏ん張る。上体は前へ傾き、枝の腕が垂れ、冠の葉が落ちるように傾く
        c = sm(k)
        pose.p('body', y=-8.0 * c, z=-1.2 * c).r('torso', x=16 * c + 14 * dead)
        xl, xr = bp.ankle0['l'][0], bp.ankle0['r'][0]
        feet = {'l': (bp.ankle(xl + 4.0 * c, 0.0), 0.0), 'r': (bp.ankle(xr - 8.0 * c, 62 * c), 62 * c)}
        bp.place(pose, feet)
        arms(pose, bend=10 * c, out=4 + 4 * c)
        pose.r('arm_l', x=-10 * c - 8 * dead).r('arm_r', x=-20 * c - 8 * dead)
        return pose.r('head', x=18 * c + 14 * dead).r('crown', x=12 * c, z=10 * dead).s('core', 1 - 0.4 * c - 0.5 * dead)

    a = {'idle': sample(7.2, idle), 'walk': sample(WL, walk, step=WL / 24)}
    for nm, fn_ in (('smash', smash), ('roots', roots)):
        if nm in MOVES[mob]: a[nm] = sample(length(mob, nm), fn_, loop=False)
    a.update(reactions(hold=hold, collapse=collapse))
    gaits = [gait_entry('walk', WL, WS, 0.0)]
    checks = {'walk': (walk, WL, WS)}
    pts = {}
    for s_ in ('l', 'r'):
        pts['heel_' + s_] = ('foot_' + s_, (0, -bp.ah, 3.0))
        pts['ball_' + s_] = ('foot_' + s_, (0, -bp.ah, -3.8))
    return a, gaits, checks, pts


# ------------------------------------------------------------------ ボス: 蝕まれた森の精霊
def spirit():
    """蝕まれた森の精霊。大きな牡鹿の姿の森の精霊が、茸に乗っ取られた姿。骨は角鹿と同じ約束(Quad)で、体は 2 倍。
    苔むした暗い毛・枝のように広がる角(先に光る茸)・白い菌糸のまだら・脇腹の棚茸・光る目。
    背中に茸のつぼみ 3 つ(bloom_a〜c)。第二形態で開いて大きくなる(動き phase2 が骨を拡大する)= 弱点。"""
    m = Model()
    HIDE, PALE, DARK, HOOF, EYE, ANTLER, MOSS, MYC, CAP, GLOW, GILL = range(11)
    mats = {HIDE: ('fur', (74, 88, 62)), PALE: ('fur', (150, 158, 122)), DARK: ('fur', (44, 54, 40)), HOOF: ('bone', (38, 34, 30)),
            EYE: ('glow', (214, 240, 120)), ANTLER: ('wood', (112, 88, 62)), MOSS: ('moss', (86, 128, 52)), MYC: ('bone', (226, 224, 206)),
            CAP: ('hide', (150, 62, 110)), GLOW: ('glow', (196, 236, 110)), GILL: ('bone', (236, 214, 190))}
    body = m.part(m.root, (0, 12.0, 0), name='body')
    chest = m.part(body, (0, 0, 0), name='chest')
    loin = m.part(body, (0, 0, 0), name='loin')
    m.box(chest, HIDE, -6, -8, -18, 12, 16, 20)
    m.box(chest, DARK, -7, -10, -17, 14, 5, 13)                  # 肩の盛り上がり
    m.box(loin, HIDE, -6, -7, 2, 12, 14, 18)
    hind = []
    for s, sx in (('l', 1), ('r', -1)):
        sc = m.part(chest, (sx * 5.0, -4.0, -12.0), (rad(-30), 0, 0), name='scapula_f' + s)
        m.box(sc, HIDE, -0.8 if sx > 0 else -1.2, -2, -3, 2, 12, 6)
        arm = m.part(sc, (-sx * 1.0, 10.0, 0), (rad(70), 0, 0), name='arm_f' + s)
        m.box(arm, HIDE, -2, -1, -2, 4, 10, 4)
        fa = m.part(arm, (0, 10.0, 0), (rad(-40), 0, 0), name='forearm_f' + s)
        m.box(fa, DARK, -1, -0.4, -1, 2, 14, 2)
        pa = m.part(fa, (0, 14.0, 0), (rad(10), 0, 0), name='pastern_f' + s)
        m.box(pa, PALE, -1, -0.4, -1, 2, 8, 2)
        paw = m.part(pa, (0, 7.2, 0), (rad(-10), 0, 0), name='paw_f' + s)
        m.box(paw, HOOF, -1.5, -0.8, -3, 3, 2, 4)
        th = m.part(loin, (sx * 4.0, 1.0, 15.0), (rad(-25), 0, 0), name='thigh_h' + s)
        m.box(th, HIDE, -3, -2, -4, 6, 14, 8)
        sh = m.part(th, (0, 13.0, 0), (rad(70), 0, 0), name='shin_h' + s)
        m.box(sh, HIDE, -2, -0.4, -2, 4, 14, 4)
        hk = m.part(sh, (0, 13.6, 0), (rad(-50), 0, 0), name='hock_h' + s)
        m.box(hk, DARK, -1, -0.6, -1, 2, 12, 2)
        paw = m.part(hk, (0, 12.0, 0), (rad(5), 0, 0), name='paw_h' + s)
        m.box(paw, HOOF, -1.5, -0.8, -3, 3, 2, 4)
        hind.append(th)
    neck = m.part(chest, (0, -5.0, -16.0), (rad(-52), 0, 0), name='neck')
    m.box(neck, HIDE, -3, -3, -14, 6, 6, 16)
    m.box(neck, PALE, -3, 1, -12, 6, 2, 10)                      # 喉の明るい毛
    m.box(neck, MOSS, -2, -5, -13, 4, 2, 14)                     # たてがみの苔
    head = m.part(neck, (0, -0.4, -12.4), (rad(66), 0, 0), name='head')
    m.box(head, HIDE, -4, -4, -9, 8, 8, 10)
    m.box(head, HIDE, -3, -2, -15, 6, 6, 6)                      # 鼻面
    jaw = m.part(head, (0, 3.2, -8.4), name='jaw')
    m.box(jaw, PALE, -2, 0, -6.6, 4, 2, 8)
    for sx in (-1, 1):
        ear = m.part(head, (sx * 4.0, -3.2, -1.0), (0, sx * 0.3, -sx * 0.45), name='ear_' + ('l' if sx > 0 else 'r'))
        m.box(ear, DARK, 0 if sx > 0 else -6, -1, -1, 6, 2, 4)
    antlers = {}
    for sx in (-1, 1):
        an = m.part(head, (sx * 2.4, -4.0, -3.0), (rad(-18), 0, -sx * rad(24)), name='antler_' + ('l' if sx > 0 else 'r'))
        m.box(an, ANTLER, -1, -18, -1, 2, 18, 2)                 # 主の幹
        m.box(an, ANTLER, -1, -5, -6, 2, 2, 5)                   # 眉の尖(前へ)
        m.box(an, ANTLER, -1, -11, -7, 2, 2, 6)
        m.box(an, ANTLER, 1 if sx > 0 else -7, -14, -1, 6, 2, 2)  # 外への枝
        m.box(an, ANTLER, 5 if sx > 0 else -7, -20, -1, 2, 6, 2)  # 枝の立ち上がり
        m.box(an, ANTLER, -1, -24, -4, 2, 7, 2)                  # 先の二股(前)
        m.box(an, ANTLER, -1, -25, 2, 2, 8, 2)                   # 先の二股(後ろ)
        m.box(an, ANTLER, -1, -19, -3, 2, 2, 6)                  # 二股の付け根
        m.box(an, GLOW, -1, -26, -4, 2, 2, 2)                    # 先の光る茸
        m.box(an, GLOW, 5 if sx > 0 else -7, -22, -1, 2, 2, 2)
        m.box(an, GLOW, -1, -12, -9, 2, 2, 2)
        m.box(an, MOSS, -1, -13, 1, 2, 6, 1)                     # 垂れた苔
        antlers[sx] = an
    t1 = m.part(loin, (0, -5.0, 20.0), (rad(-40), 0, 0), name='tail1')
    m.box(t1, PALE, -2, -1, 0, 4, 2, 4)
    # 背中の茸のつぼみ(第二形態で開く)。付け根が背にある
    blooms = {}
    for name, par, off in (('bloom_a', chest, (0, -10.0, -9.0)), ('bloom_b', loin, (-2.0, -7.0, 6.0)), ('bloom_c', loin, (2.5, -7.0, 14.0))):
        b = m.part(par, off, name=name)
        m.box(b, MYC, -1, -3, -1, 2, 3, 2)                       # 柄
        m.box(b, GILL, -2, -4, -2, 4, 1, 4)                      # ひだ
        m.box(b, CAP, -3, -6, -3, 6, 2, 6)                       # 傘
        m.box(b, CAP, -2, -7, -2, 4, 1, 4)
        blooms[name] = b
    m.box(chest, CAP, 6, -3, -11, 2, 1, 4)                       # 脇腹の棚茸
    m.box(chest, CAP, 6, 0, -8, 3, 1, 4)
    m.box(loin, CAP, -8, -2, 8, 2, 1, 4)
    m.box(loin, CAP, -9, 1, 10, 3, 1, 4)
    ground_quad(m, body, hind, sole=1.2)
    decals = [
        (EYE, head, -4.2, -2.4, -7, 0.4, 2, 2), (EYE, head, 3.8, -2.4, -7, 0.4, 2, 2),
        (DARK, head, -2, -1.6, -15.2, 4, 2, 0.4),                                              # 鼻
        (DARK, head, -4, -4.2, -9, 8, 0.4, 10),
        (PALE, chest, -6, 7.8, -18, 12, 0.4, 20), (PALE, loin, -6, 6.8, 2, 12, 0.4, 18),       # 腹
        (DARK, chest, -2, -8.2, -4, 4, 0.4, 6), (DARK, loin, -2, -7.2, 2, 4, 0.4, 18),         # 背の線
        # 白い菌糸のまだら(左右で違う)
        (MYC, chest, -6.2, -4, -14, 0.4, 5, 4), (MYC, chest, -6.2, 1, -8, 0.4, 3, 6), (MYC, loin, -6.2, -3, 12, 0.4, 6, 5),
        (MYC, chest, 5.8, -2, -16, 0.4, 4, 3), (MYC, loin, 5.8, -4, 4, 0.4, 5, 7), (MYC, loin, 5.8, 2, 14, 0.4, 3, 4),
        (MYC, neck, -3.2, -2, -10, 0.4, 4, 5), (MYC, head, -3, -4.4, -6, 3, 0.4, 4),
        # 光る筋(菌糸の脈)
        (GLOW, chest, -6.4, -1, -15, 0.4, 1, 9), (GLOW, loin, -6.4, 0, 5, 0.4, 1, 8), (GLOW, chest, 5.9, 2, -13, 0.4, 1, 7), (GLOW, loin, 5.9, -1, 9, 0.4, 1, 9),
        (GLOW, blooms['bloom_a'], -1, -7.2, -1, 2, 0.4, 2), (GLOW, blooms['bloom_b'], -1, -7.2, -1, 2, 0.4, 2), (GLOW, blooms['bloom_c'], -1, -7.2, -1, 2, 0.4, 2),
        (MOSS, chest, -7, -10.2, -17, 14, 0.4, 13), (MOSS, antlers[-1], -1.2, -17, -1.2, 2.4, 3, 2.4), (MOSS, antlers[1], -1.2, -9, -1.2, 2.4, 3, 2.4),
    ]
    return m, mats, 28.0, decals


def spirit_anims():
    """蝕まれた森の精霊の動き。角鹿の歩容を、脚の長さの比(2 倍)の平方根で相似に直した値(周期 ×1.41、歩幅 ×2)。
    重い体: 溜めは深く長く、振りは短く、振り切った後に沈む。技は予兆の赤いエリアが埋まる間(溜め)、向きを変えない。"""
    mob = 'blighted_spirit'
    q = Quad(Skel(spirit()[0]), scap_follow=0.3, fore_follow=0.45, hind_follow=0.5)
    c0 = q.contact0

    def head(pose, low=0.0, jaw=0.0, ears=0.0, look=0.0, tilt=0.0):
        """low: 頭を下げる(度)。体の傾きは首が打ち消す。look: 左右、tilt: 首のひねり。"""
        bt = pose.get('body', {}).get('rotation', (0, 0, 0))[0]
        pose.r('neck', x=low * 0.7 - 0.8 * bt, y=look * 0.55, z=tilt * 0.5).r('head', x=low * 0.3, y=look * 0.45, z=tilt * 0.5).r('jaw', x=jaw)
        pose.r('ear_l', x=ears).r('ear_r', x=ears)
        return pose

    def tail(pose, lift=0.0, flick=0.0):
        return pose.r('tail1', x=lift, y=flick)

    def shake(pose, a):
        """角を振る(頭の小刻みな横揺れ)。"""
        return pose.r('head', z=a).r('antler_l', z=a * 0.3).r('antler_r', z=a * 0.3)

    def idle(t):
        br = S(t, 3.6)
        pose = q.trunk(Pose(), dy_f=0.3 * br, dy_h=0.12 * br)
        q.place(pose)
        look = kp(t % 9.0, [(0, 0.0), (1.0, 0.0), (1.6, 22.0), (3.2, 22.0), (3.8, 0.0), (5.6, 0.0), (6.2, -18.0), (7.6, -18.0), (8.2, 0.0), (9.0, 0.0)])
        twitch = kp(t % 4.5, [(0, 0.0), (3.6, 0.0), (3.7, 1.0), (3.8, -1.0), (3.9, 0.6), (4.0, 0.0), (4.5, 0.0)])     # 侵された体の引きつり
        head(pose, low=10 + 3 * br, look=look, tilt=6 * twitch)
        pose.r('ear_r', z=10 * twitch).r('ear_l', z=-6 * twitch)
        return tail(pose, flick=14 * twitch)

    # 常歩(ゆっくり。ふだんの歩き): 1.62 ブロック/秒。周期 1.70 秒・歩幅 44px・接地率 0.68
    WL, WS, WD = 1.70, 44.0, 0.68
    walk = q.gait(WL, WS, WD, {'hl': 0.0, 'fl': 0.22, 'hr': 0.5, 'fr': 0.72},
                  lambda p: dict(dy_h=0.7 * math.cos(4 * math.pi * (p - WD / 2)), dy_f=0.7 * math.cos(4 * math.pi * (p - 0.22 - WD / 2)), dy=-1.0),
                  lift=(4.4, 3.8), flexf=55, flexh=42, curl=28,
                  extra=lambda pose, p: tail(head(pose, low=14 + 5 * math.cos(4 * math.pi * (p - 0.55)), ears=-4), flick=4 * math.sin(2 * math.pi * p)))
    # 常歩(大股。間合いを詰める時): 2.39 ブロック/秒。周期 1.386 秒・歩幅 53px・接地率 0.62
    SL, SS, SD = 1.386, 53.0, 0.62
    stride = q.gait(SL, SS, SD, {'hl': 0.0, 'fl': 0.22, 'hr': 0.5, 'fr': 0.72},
                    lambda p: dict(dy_h=0.8 * math.cos(4 * math.pi * (p - SD / 2)), dy_f=0.8 * math.cos(4 * math.pi * (p - 0.22 - SD / 2)), dy=-1.4),
                    lift=(5.2, 4.4), flexf=60, flexh=45, curl=30,
                    extra=lambda pose, p: tail(head(pose, low=12 + 5 * math.cos(4 * math.pi * (p - 0.55)), ears=-8), flick=4 * math.sin(2 * math.pi * p)))
    # 速歩: 5.18 ブロック/秒(追う時)。周期 0.99 秒・歩幅 82px・接地率 0.42
    TL, TS, TD = 0.99, 82.0, 0.42
    trot = q.gait(TL, TS, TD, {'hl': 0.0, 'fr': 0.0, 'hr': 0.5, 'fl': 0.5},
                  lambda p: dict(dy_f=-1.2 * math.cos(4 * math.pi * (p - TD / 2)), dy_h=-1.2 * math.cos(4 * math.pi * (p - TD / 2)), dy=-3.2),
                  lift=(6.8, 5.6), flexf=75, flexh=55, curl=35,
                  extra=lambda pose, p: tail(head(pose, low=8, ears=-12), lift=30))
    # 襲歩: 12.7 ブロック/秒(突進)。周期 0.707 秒・歩幅 144px・接地率 0.20
    GL, GS, GD = 0.707, 144.0, 0.20
    gallop = q.gait(GL, GS, GD, {'fl': 0.0, 'fr': 0.18, 'hl': 0.58, 'hr': 0.74},
                    lambda p: dict(dy_f=-2.2 * math.cos(2 * math.pi * (p - 0.09 - GD / 2)), dy_h=-2.2 * math.cos(2 * math.pi * (p - 0.66 - GD / 2)),
                                   flex=4 * math.cos(2 * math.pi * (p - 0.5)), dy=-2.8),
                    lift=(10.0, 9.0), shift=(1.2, 4.0), flexf=90, flexh=65, curl=40,
                    extra=lambda pose, p: tail(head(pose, low=38, ears=-30), lift=50))

    def rear(pose, up, tuck=1.0):
        """後ろ脚で立ち上がる: 前を up(0〜1)だけ持ち上げ、前足を胸の前へ畳む。"""
        q.trunk(pose, dy_f=13.0 * up, dy_h=-2.5 * up, df=-2.0 * up)
        lift = {k: (c0[k][0] + 3.0 * up, c0[k][1] + 12.0 * up * tuck) for k in ('fl', 'fr')}
        q.place(pose, lift if up > 0.02 else None, {'fl': 0.45, 'fr': 0.4} if up > 0.3 else None, flexf=80)
        return pose

    def gore(t):  # 頭を低く構え、角を下から前へ突き上げる
        ph, k = phase(t, mob, 'gore')
        if ph == 'wind': low, thr = sm(k), 0.0
        elif ph == 'act': low, thr = 1 - sm(min(1, k * 2)), sm(min(1, k * 2))
        else: low, thr = 0.0, 1 - sm(k)
        pose = q.trunk(Pose(), dy_f=-5.0 * low + 3.4 * thr, dy_h=0.8 * low - 2.0 * thr, df=-3.2 * low + 7.0 * thr)
        q.place(pose)
        head(pose, low=64 * low - 42 * thr, jaw=6 * thr, ears=-30 * (low + thr))
        return tail(pose, lift=20 * low + 40 * thr)

    def sweep(t):  # 頭を右へ引いて低く溜め、角で左へ大きく薙ぐ
        ph, k = phase(t, mob, 'sweep')
        if ph == 'wind': side, low = 55 * sm(k), sm(k)
        elif ph == 'act': side, low = 55 - 125 * sm(min(1, k * 1.6)), 1.0
        else: side, low = -70 * (1 - sm(k)), 1 - sm(k)
        pose = q.trunk(Pose(), dy_f=-4.0 * low, dy_h=-0.6 * low, df=-1.0 * low + (3.0 if ph == 'act' else 0.0) * sm(k))
        q.place(pose)
        pose.r('chest', y=side * 0.18)
        head(pose, low=40 * low, look=side, tilt=-side * 0.25, ears=-28 * low)
        return tail(pose, lift=24 * low, flick=-side * 0.3)

    def stomp(t):  # 立ち上がり、前脚を揃えて叩きつける
        ph, k = phase(t, mob, 'stomp')
        if ph == 'wind':
            pose = rear(Pose(), sm(min(1, k * 1.4)))
            head(pose, low=-14 * sm(k), ears=-20)
            return tail(pose, lift=30 * sm(k))
        if ph == 'act':
            up = 1 - sm(min(1, k * 2.2))
            pose = rear(Pose(), up, tuck=up)
            if up < 0.05: q.trunk(pose, dy_f=-3.0, dy_h=-0.5)
            head(pose, low=30 * (1 - up), ears=-30)
            return tail(pose, lift=30)
        land = 1 - sm(k)
        pose = q.trunk(Pose(), dy_f=-5.0 * land, dy_h=-1.0 * land, df=2.0 * land)
        q.place(pose)
        head(pose, low=30 * land, ears=-24 * land)
        return tail(pose, lift=18 * land)

    def charge(t):  # 前足で地面を掻いて溜め、角を前へ下げて突進。終わりは前のめりに止まる(隙)
        ph, k = phase(t, mob, 'charge')
        if ph == 'wind':
            c = sm(min(1, k * 3))
            pose = q.trunk(Pose(), dy_f=-3.6 * c, dy_h=0.6 * c, df=-2.4 * c)
            sc = (t % 0.4) / 0.4
            cf = c0['fr']
            if sc < 0.5: foot, sw = (cf[0] + 3.0 * sm(sc / 0.5), cf[1] + 7.0 * math.sin(math.pi * sc / 0.5) ** 0.7), sc / 0.5
            else: foot, sw = (cf[0] + 3.0 * (1 - sm((sc - 0.5) / 0.5)), cf[1]), None
            q.place(pose, {'fr': foot} if c > 0.5 else None, {'fr': sw} if (c > 0.5 and sw is not None) else None, flexf=60)
            head(pose, low=52 * c, ears=-30 * c)
            return tail(pose, lift=45 * c, flick=8 * S(t, 0.2) * c)
        if ph == 'act':
            return gallop(t)
        land = kp(k, [(0, 1.0), (0.4, 1.0), (1, 0.0)])
        pose = q.trunk(Pose(), dy_f=-4.4 * land, dy_h=-0.8 * land, df=2.8 * land)
        q.place(pose)
        head(pose, low=34 * land + 6 * S(t, 0.6) * land, ears=-20 * land, jaw=10 * land)
        return tail(pose, lift=20 * land)

    def roots(t):  # 右の前足を高く上げ、地面へ打ち込む。根が走る間は頭を下げて踏ん張る
        ph, k = phase(t, mob, 'roots')
        cf = c0['fr']
        if ph == 'wind':
            up = sm(min(1, k * 1.3))
            pose = q.trunk(Pose(), dy_f=1.5 * up, dy_h=-0.5 * up)
            q.place(pose, {'fr': (cf[0] + 2.0 * up, cf[1] + 11.0 * up)}, {'fr': 0.45} if up > 0.3 else None, flexf=85)
            head(pose, low=-6 * up, ears=-16 * up)
            return tail(pose, lift=26 * up)
        hold = 1.0 if ph == 'act' else 1 - sm(k)
        pose = q.trunk(Pose(), dy_f=-4.6 * hold, dy_h=-0.8 * hold, df=1.4 * hold)
        q.place(pose, {'fr': (cf[0] + 3.0 * hold, cf[1])})
        head(pose, low=44 * hold + 2.5 * S(t, 0.18) * hold, ears=-30 * hold)
        return tail(pose, lift=20 * hold)

    def spore_rain(t):  # 首を高く反らせ、角を振って胞子を撒く
        ph, k = phase(t, mob, 'spore_rain')
        up = sm(k) if ph == 'wind' else 1.0 if ph == 'act' else 1 - sm(k)
        pose = q.trunk(Pose(), dy_f=2.4 * up, dy_h=-1.6 * up, df=-1.0 * up)
        q.place(pose)
        sway = S(t, 0.36) * up * (1.0 if ph != 'wind' else k)
        head(pose, low=-34 * up, jaw=14 * up, ears=-20 * up, tilt=16 * sway)
        shake(pose, 8 * sway)
        for b in ('bloom_a', 'bloom_b', 'bloom_c'): pose.r(b, z=10 * sway, x=6 * S(t, 0.3, ph=0.2) * up)
        return tail(pose, lift=40 * up, flick=10 * sway)

    def guard(t):  # 前脚を開いて踏ん張り、頭を下げて角の枝を前へ並べる(構え)
        ph, k = phase(t, mob, 'guard')
        up = 1.0 if ph == 'act' else (sm(k) if ph == 'wind' else 1 - sm(k))
        pose = q.trunk(Pose(), dy_f=-5.2 * up, dy_h=-1.2 * up, df=-1.6 * up)
        q.place(pose, {'fl': (c0['fl'][0] + 4.0 * up, c0['fl'][1]), 'fr': (c0['fr'][0] + 4.0 * up, c0['fr'][1])})
        head(pose, low=58 * up + 2 * S(t, 0.4) * up, ears=-35 * up)
        return tail(pose, lift=30 * up)

    def root_line(t):  # 角を地面すれすれまで下げ、前へ鋤き込む
        ph, k = phase(t, mob, 'root_line')
        if ph == 'wind': low, thr = sm(k), -0.6 * sm(k)
        elif ph == 'act': low, thr = 1.0, -0.6 + 1.6 * sm(min(1, k * 2.5))
        else: low, thr = 1 - sm(k), 1 - sm(k)
        pose = q.trunk(Pose(), dy_f=-6.5 * low, dy_h=0.6 * low, df=4.0 * thr)
        q.place(pose)
        head(pose, low=74 * low, ears=-30 * low, jaw=4 * low)
        return tail(pose, lift=30 * low)

    OPEN = (2.3, 1.7, 2.3)   # 第二形態の、開いた茸の大きさ(つぼみの何倍か)

    def open_scale(f):
        return (OPEN[0] * f, OPEN[1] * f, OPEN[2] * f)

    def bloom(t):  # 身を縮めて震え、背の茸を一気にふくらませて胞子を噴く。噴いた後は息が上がる(隙)
        ph, k = phase(t, mob, 'bloom')
        if ph == 'wind':
            c = sm(min(1, k * 1.5))
            tr = S(t, 0.14) * (0.3 + 0.7 * k)
            pose = q.trunk(Pose(), dy_f=-6.0 * c + 0.4 * tr, dy_h=-5.0 * c, flex=10 * c)
            q.place(pose)
            head(pose, low=50 * c, ears=-34 * c, tilt=3 * tr)
            for b in ('bloom_a', 'bloom_b', 'bloom_c'): pose.s(b, open_scale(1 + 0.12 * k + 0.03 * tr)).r(b, z=4 * tr)
            return tail(pose, lift=-10 * c)
        if ph == 'act':
            u = sm(min(1, k * 3))
            pose = q.trunk(Pose(), dy_f=-6.0 + 9.0 * u, dy_h=-5.0 + 6.0 * u, flex=10 - 16 * u)
            q.place(pose)
            head(pose, low=50 - 80 * u, jaw=16 * u, ears=-34)
            for b in ('bloom_a', 'bloom_b', 'bloom_c'): pose.s(b, open_scale(1.12 + 0.25 * math.sin(math.pi * min(1, k * 1.5))))
            return tail(pose, lift=50 * u)
        sag = kp(k, [(0, 0.0), (0.25, 1.0), (0.75, 1.0), (1, 0.0)])
        pant = S(t, 0.5) * sag
        pose = q.trunk(Pose(), dy_f=3.0 * (1 - sm(min(1, k * 4))) - 3.0 * sag + 0.5 * pant, dy_h=1.0 * (1 - sm(min(1, k * 4))) - 1.4 * sag)
        q.place(pose)
        head(pose, low=-30 * (1 - sm(min(1, k * 4))) + 36 * sag + 3 * pant, jaw=10 * sag + 4 * pant, ears=-20 * sag)
        for b in ('bloom_a', 'bloom_b', 'bloom_c'): pose.s(b, open_scale(1 + 0.12 * (1 - sm(min(1, k * 3)))))
        return tail(pose, lift=-6 * sag)

    def root_field(t):  # 高く立ち上がって叩きつけ(1 回目)、もう一度小さく跳ねて叩きつける(2 回目)
        ph, k = phase(t, mob, 'root_field')
        if ph == 'wind':
            pose = rear(Pose(), sm(min(1, k * 1.25)))
            head(pose, low=-20 * sm(k), jaw=10 * sm(k), ears=-20)
            return tail(pose, lift=36 * sm(k))
        if ph == 'act':
            up = kp(k, [(0, 1.0), (0.14, 0.0), (0.38, 0.0), (0.56, 0.7), (0.68, 0.7), (0.78, 0.0), (1, 0.0)])
            pose = rear(Pose(), up, tuck=min(1.0, up * 1.4))
            if up < 0.05: q.trunk(pose, dy_f=-3.4, dy_h=-0.6)
            head(pose, low=32 * (1 - up) - 16 * up, ears=-30)
            return tail(pose, lift=30)
        land = 1 - sm(k)
        pose = q.trunk(Pose(), dy_f=-5.0 * land, dy_h=-1.0 * land, df=2.0 * land)
        q.place(pose)
        head(pose, low=32 * land, ears=-24 * land, jaw=8 * land)
        return tail(pose, lift=18 * land)

    def roar(t):  # 四肢を踏ん張り、首を伸ばして吼える
        ph, k = phase(t, mob, 'roar')
        up = kp(t, [(0, 0.0), (0.22, 1.0), (1.45, 1.0), (2.0, 0.0)])
        tr = S(t, 0.11) * up
        pose = q.trunk(Pose(), dy_f=-2.4 * up + 0.3 * tr, dy_h=-1.8 * up, df=-2.0 * up)
        q.place(pose, {'fl': (c0['fl'][0] + 3.0 * up, c0['fl'][1]), 'fr': (c0['fr'][0] + 3.0 * up, c0['fr'][1])})
        head(pose, low=-22 * up + 2 * tr, jaw=30 * up + 3 * tr, ears=-40 * up, tilt=3 * tr)
        for b in ('bloom_a', 'bloom_b', 'bloom_c'): pose.r(b, z=6 * tr)
        return tail(pose, lift=46 * up, flick=6 * tr)

    def phase2(t):  # 第二形態: 背の茸が開いたまま、ゆっくり脈打つ(別の層で流し続ける)
        pose = Pose()
        for i, b in enumerate(('bloom_a', 'bloom_b', 'bloom_c')):
            pulse = 0.06 * S(t, 2.0, ph=i * 0.3)
            pose.s(b, (OPEN[0] + pulse, OPEN[1] + pulse * 0.5, OPEN[2] + pulse)).r(b, z=3 * S(t, 4.0, ph=i * 0.21), x=2 * S(t, 4.0, ph=0.4 + i * 0.17))
        return pose

    # 体が大きい分、歩容のコマを細かくする(足の滑りを 0.6px に収める)
    a = {'idle': sample(9.0, idle), 'walk': sample(WL, walk, step=WL / 32), 'stride': sample(SL, stride, step=SL / 32), 'trot': sample(TL, trot, step=TL / 32),
         'gallop': sample(GL, gallop, step=GL / 40), 'phase2': sample(4.0, phase2, step=0.1)}
    for name, fn in (('gore', gore), ('sweep', sweep), ('stomp', stomp), ('roots', roots), ('spore_rain', spore_rain), ('guard', guard),
                     ('root_line', root_line), ('bloom', bloom), ('root_field', root_field), ('roar', roar)):
        a[name] = sample(length(mob, name), fn, loop=False)
    a['charge'] = sample(length(mob, 'charge'), charge, step=0.025, loop=False)

    def limp(pose, k, dead):
        # 長い首が落ち、あごが地面に着く。重い角で頭が横へ傾く。背の茸はしおれる
        head(pose, low=46 * k, ears=-30 * k, jaw=4 * k + 8 * dead)
        pose.r('head', z=20 * dead)
        for b in ('bloom_a', 'bloom_b', 'bloom_c'): pose.r(b, z=14 * dead)
        tail(pose, lift=-10 * k)

    a.update(quad_reactions(q, lambda pose, k: head(pose, low=14 * k, ears=-25 * k), drop=(18.0, 18.0), slide=(12.0, 8.0, 8.8, 7.2), limp=limp))
    gaits = [gait_entry('walk', WL, WS, 0.0), gait_entry('stride', SL, SS, 2.0), gait_entry('trot', TL, TS, 3.6), gait_entry('gallop', GL, GS, 8.5)]
    checks = {'walk': (walk, WL, WS), 'stride': (stride, SL, SS), 'trot': (trot, TL, TS), 'gallop': (gallop, GL, GS)}
    return a, gaits, checks, {k: ('paw_' + k, (0, 0, 0)) for k in Quad.LEGS}



# ================================================================== ボス祭壇のボス(P4)
# 体は今の敵の形を足元(y = 24)を中心に k 倍した物。動きは元の大きさで作り、位置の量だけ k 倍する(足の滑りの検査も同じく直す)。
def scale_model(res, k):
    m, mats, hurt_y, decals = res

    def walk(part, top):
        ox, oy, oz = part.off
        part.off = (ox * k, 24 + (oy - 24) * k, oz * k) if top else (ox * k, oy * k, oz * k)
        part.cubes = [(mat, x * k, y * k, z * k, w * k, h * k, d * k) for (mat, x, y, z, w, h, d) in part.cubes]
        for c in part.children: walk(c, False)
    for c in m.root.children: walk(c, True)
    decals = [(mat, part, x * k, y * k, z * k, w * k, h * k, d * k) for (mat, part, x, y, z, w, h, d) in decals]
    return m, mats, hurt_y * k, decals


def scale_pose(pose, k):
    for b, e in pose.items():
        if 'position' in e: e['position'] = tuple(v * k for v in e['position'])
    return pose


def scale_anims(res, k):
    a, gaits, checks, pts = res
    for an in a.values():
        for b, chs in an['bones'].items():
            if 'position' in chs:
                for key, v in chs['position'].items(): chs['position'][key] = [round(x * k, 3) for x in v]
    gaits = [dict(g, stride=round(g['stride'] * k, 4), min_speed=round(g['min_speed'] * k, 3)) for g in gaits]

    def wrap(fn):
        def f(t): return scale_pose(fn(t), k)
        f.miss = getattr(fn, 'miss', 0.0)
        return f
    checks = {n: (wrap(fn), L, S_ * k) for n, (fn, L, S_) in checks.items()}
    pts = {n: (b, tuple(v * k for v in off)) for n, (b, off) in pts.items()}
    return a, gaits, checks, pts


def pose_at(anim, t=0.0):
    """標本化した動きの、時刻 t に一番近い姿(Pose)。"""
    p = Pose()
    for b, chs in anim['bones'].items():
        for ch, keys in chs.items():
            v = keys[min(keys, key=lambda s_: abs(float(s_) - t))]
            if ch == 'rotation': p.r(b, *v)
            elif ch == 'position': p.p(b, *v)
            else: p.s(b, tuple(v))
    return p


def mix(base, delta, w):
    """base + delta × w(回転と位置は足す、大きさは掛ける)。新しい Pose を返す。"""
    out = Pose()
    for b, e in base.items():
        for ch, v in e.items():
            if ch == 'rotation': out.r(b, *v)
            elif ch == 'position': out.p(b, *v)
            else: out.s(b, tuple(v))
    for b, e in delta.items():
        for ch, v in e.items():
            if ch == 'rotation': out.r(b, *(x * w for x in v))
            elif ch == 'position': out.p(b, *(x * w for x in v))
            else: out.s(b, tuple(1 + (x - 1) * w for x in v))
    return out


def keyed(mob, move, rest, wind, act, hit=0.35, shake=None):
    """静止の姿 rest に、溜めの姿 wind・発動の姿 act の差分を重ねた技の動き(全部の骨を書くので、下で流れる歩きは止まる)。
    溜めで wind へ、発動の始め hit の割合で act へ移って保ち、硬直でゆっくり戻る。shake(t): 小刻みな揺れの差分(省略可)。"""
    def fn(t):
        ph, k = phase(t, mob, move)
        if ph == 'wind': ww, wa = sm(k), 0.0
        elif ph == 'act':
            q_ = sm(min(1.0, k / hit)) if hit > 0 else 1.0
            ww, wa = 1 - q_, q_
        else: ww, wa = 0.0, 1 - sm(k)
        p = mix(mix(rest, wind, ww), act, wa)
        if shake: p = mix(p, shake(t), 1.0)
        return p
    return sample(length(mob, move), fn, loop=False)


def P(**bones):
    """差分の姿: P(neck=(x, y, z), body_p=(x, y, z), ...)。名前の後ろに _p で位置、_s で大きさ。"""
    p = Pose()
    for name, v in bones.items():
        if name.endswith('_p'): p.p(name[:-2], *v)
        elif name.endswith('_s'): p.s(name[:-2], v)
        else: p.r(name, *v)
    return p


KING_K, ANCIENT_K, KNIGHT_K = 2.2, 1.7, 1.25
APE_K, CAPTAIN_K = 2.6, 1.15
# 大きくした体は滑りの量(px)も同じ割合で大きくなる(元の敵の滑りの検査を通った動きを拡大しているので、上限も同じ倍率)
BOSS_SCALE = {'moss_wolf_king': KING_K, 'walking_ancient': ANCIENT_K, 'hollow_knight': KNIGHT_K, 'ice_ape': APE_K, 'hunter_captain': CAPTAIN_K,
              'snow_leopard_queen': 1.7, 'ice_ape_king': APE_K * 1.25, 'coin_agent': 1.3, 'vessel_colossus': 2.0, 'bandit_lord': 1.2,
              'sand_serpent': 2.2, 'gold_lion': 2.4, 'mirage_queen': 2.6}
# ボスは全部さらに二回り(1.5 倍。依頼者の決定 2026-11-13。Java の MmmoMob.BOSS_GROW と同じ値)
BOSS_GROW = 1.5
BOSSES = ('gale_warden', 'blighted_spirit', 'moss_wolf_king', 'walking_ancient', 'hollow_knight', 'beetle_queen', 'glacier_worm', 'snow_leopard_queen',
          'ice_ape_king', 'coin_agent', 'vessel_colossus', 'bandit_lord', 'sand_serpent', 'gold_lion', 'mirage_queen',
          'goblin_chief', 'plains_wolf_lord', 'horned_boar_lord', 'meadow_slime_lord', 'coin_serpent', 'puppet_queen')
for _b in BOSSES: BOSS_SCALE[_b] = BOSS_SCALE.get(_b, 1.0) * BOSS_GROW


def wolf_king_base():
    """苔狼の王(元の大きさ)。苔狼より幅広く厚い体(太い脚・深い胸・太い首・広い頭)に、首から肩の厚い苔のたてがみ・背の骨の棘・額の古傷・明るく光る目。"""
    m, mats, hy, decals = wolf(moss=True)
    BONE, GLOW = 8, 9
    mats.update({BONE: ('bone', (222, 214, 188)), GLOW: ('glow', (190, 255, 120))})
    parts = {}
    def find(p):
        parts[p.name] = p
        for c in p.children: find(c)
    find(m.root)
    # しっかりした体つき(依頼者の指示 2026-11-13): 骨の長さ(歩幅)はそのまま、胸・腰・首・頭を幅広く、胸を深く、脚を太く
    def thicken(part, dx, dy=0, dz=0):
        holders = [q for q in part.children if q.name[0] == 'p' and q.name[1:].isdigit() and q.cubes]    # 箱は名前の無い子の部品が持つ
        boxes = [c for q in holders for c in q.cubes]
        x0 = min(c[1] for c in boxes); x1 = max(c[1] + c[4] for c in boxes)
        yc = sum(c[2] + c[5] / 2 for c in boxes) / len(boxes)
        for q in holders: q.cubes = [(mat, x - dx / 2, y, z - dz / 2, w + dx, h + dy, d + dz) for (mat, x, y, z, w, h, d) in q.cubes]
        for i, (mat, pp, x, y, z, w, h, d) in enumerate(decals):
            if pp is not part: continue
            cx = x + w / 2
            if w >= 0.8 * (x1 - x0): x, w = x - dx / 2, w + dx
            elif cx < -0.6: x -= dx / 2
            elif cx > 0.6: x += dx / 2
            if y > yc: y += dy
            decals[i] = (mat, pp, x, y, z - dz / 2 if d > 1 else z, w, h, d + dz if d > 1 else d)
    thicken(parts['chest'], 2, 1)
    thicken(parts['loin'], 2)
    thicken(parts['neck'], 2, 1)
    thicken(parts['head'], 2)
    thicken(parts['jaw'], 1)
    for s_ in ('l', 'r'):
        for n_ in ('arm_f', 'forearm_f', 'pastern_f', 'paw_f', 'thigh_h', 'shin_h', 'hock_h', 'paw_h'): thicken(parts[n_ + s_], 1, 0, 1)
        for n_ in ('scapula_f', 'thigh_h'):
            ox, oy, oz = parts[n_ + s_].off
            parts[n_ + s_].off = (ox * 1.3, oy, oz)
    m.box(parts['neck'], 6, -4, -3.5, -5, 8, 2, 7)               # たてがみ
    m.box(parts['chest'], 6, -4.5, -4.5, -8, 9, 2, 6)
    m.box(parts['neck'], 6, -4, 1.5, -4, 8, 2, 4)                # 喉の房
    for i, z in enumerate((-6, -3, 0)):
        m.box(parts['chest' if z < 1 else 'loin'], BONE, -0.5, -6.5 + i * 0.5, z, 1, 2, 1)
    m.box(parts['loin'], BONE, -0.5, -4.5, 3, 1, 1, 1)
    decals += [(GLOW, parts['head'], -2.5, -1.6, -4.3, 1, 1, 0.4), (GLOW, parts['head'], 1.5, -1.6, -4.3, 1, 1, 0.4),
               (5, parts['head'], 0.5, -2.7, -3, 1, 0.4, 3)]                       # 額の古傷
    return m, mats, hy, decals


def wolf_king():
    return scale_model(wolf_king_base(), KING_K)


def wolf_king_anims():
    mob = 'moss_wolf_king'
    a, gaits, checks, pts = wolf_anims(mob, wolf_king_base)
    rest = pose_at(a['idle'], 0.0)
    legs_f = lambda x: {'arm_fl': (x, 0, 0), 'forearm_fl': (-x * 0.6, 0, 0)}
    a['claw'] = keyed(mob, 'claw', rest, P(chest=(0, -18, 0), neck=(0, -20, 0), arm_fl=(-70, 0, -10), forearm_fl=(40, 0, 0), jaw=(20, 0, 0)),
                      P(chest=(0, 22, 0), neck=(0, 26, 0), arm_fl=(-20, 0, 30), forearm_fl=(10, 0, 0), jaw=(30, 0, 0)), hit=0.4)
    a['rush'] = keyed(mob, 'rush', rest, P(chest=(8, 0, 0), neck=(18, 0, 0), ear_l=(-30, 0, 0), ear_r=(-30, 0, 0), tail1=(-10, 0, 0)),
                      P(chest=(-6, 0, 0), neck=(-10, 0, 0), jaw=(40, 0, 0), ear_l=(-40, 0, 0), ear_r=(-40, 0, 0), tail1=(40, 0, 0)),
                      shake=lambda t: P(arm_fl=(30 * S(t, 0.25), 0, 0), arm_fr=(-30 * S(t, 0.25), 0, 0), thigh_hl=(-25 * S(t, 0.25), 0, 0), thigh_hr=(25 * S(t, 0.25), 0, 0)))
    a['tail'] = keyed(mob, 'tail', rest, P(loin=(0, -16, 0), tail1=(10, -40, 0), tail2=(0, -20, 0), neck=(0, 25, 0)),
                      P(loin=(0, 28, 0), tail1=(-10, 70, 0), tail2=(0, 30, 0), neck=(0, -10, 0)), hit=0.3)
    a['circle'] = keyed(mob, 'circle', rest, P(chest=(6, 0, 0), neck=(14, 0, 0), ear_l=(-35, 0, 0), ear_r=(-35, 0, 0)),
                        P(chest=(-4, 0, 0), neck=(-8, 0, 0), jaw=(36, 0, 0), tail1=(45, 0, 0)),
                        shake=lambda t: P(arm_fl=(34 * S(t, 0.24), 0, 0), arm_fr=(-34 * S(t, 0.24), 0, 0), thigh_hl=(-28 * S(t, 0.24), 0, 0), thigh_hr=(28 * S(t, 0.24), 0, 0)))
    a['moon'] = keyed(mob, 'moon', rest, P(chest=(-10, 0, 0), neck=(-40, 0, 0), head=(-30, 0, 0), jaw=(30, 0, 0), tail1=(-10, 0, 0)),
                      P(chest=(4, 0, 0), neck=(20, 0, 0), jaw=(40, 0, 0), ear_l=(-40, 0, 0), ear_r=(-40, 0, 0), tail1=(30, 0, 0)), hit=0.2)
    a['roar'] = keyed(mob, 'roar', rest, P(), P(chest=(-8, 0, 0), neck=(-24, 0, 0), head=(-14, 0, 0), jaw=(38, 0, 0), ear_l=(-40, 0, 0), ear_r=(-40, 0, 0)),
                      hit=0.25, shake=lambda t: P(head=(0, 0, 3 * S(t, 0.12))))
    return scale_anims((a, gaits, checks, pts), KING_K)


def ancient_base():
    """歩く古樹(元の大きさ)。若木の番兵より古い大樹の巨人: 厚い苔の肩・大きな冠・顎の苔の髭・背中の洞(中に光る心臓。弱点)。"""
    m, mats, hy, decals = sentinel()
    HOLE, HEART, BEARD = 7, 8, 9
    mats.update({HOLE: ('flat', (30, 22, 16)), HEART: ('glow', (255, 196, 90)), BEARD: ('moss', (70, 104, 46))})
    parts = {}
    def find(p):
        parts[p.name] = p
        for c in p.children: find(c)
    find(m.root)
    heart = m.part(parts['torso'], (0, -9, 5), name='heart')                   # 背中の洞の心臓
    m.box(heart, HOLE, -3, -4, -0.6, 6, 8, 1)
    m.box(heart, HEART, -1.5, -2.5, -1.4, 3, 5, 1)
    m.box(parts['crown'], 2, -9, -4, -9, 18, 4, 18)                            # 大きな冠
    m.box(parts['crown'], 3, -6, -10, -6, 12, 3, 12)
    m.box(parts['head'], BEARD, -3.5, -1, -4.5, 7, 4, 2)                         # 苔の髭
    m.box(parts['torso'], 4, -8, -18, -6, 16, 3, 12)                             # 肩の厚い苔
    return m, mats, hy, decals


def ancient():
    return scale_model(ancient_base(), ANCIENT_K)


def ancient_anims():
    mob = 'walking_ancient'
    a, gaits, checks, pts = sentinel_anims(mob, ancient_base)
    rest = pose_at(a['idle'], 0.0)
    # 自然魔法(依頼者の指示 2026-11-13): 蔓の鞭 = 右の枝を引いてから前へ突き出し、蔓を放つ。花の魔法陣 = 両の枝を広げて掲げ、冠を揺らして唱え続ける
    a['vine_lash'] = keyed(mob, 'vine_lash', rest, P(torso=(0, -30, 0), arm_r=(-40, 0, 50), forearm_r=(-50, 0, 0), head=(0, -10, 0)),
                           P(torso=(6, 20, 0), arm_r=(-95, 0, 5), forearm_r=(-5, 0, 0), head=(4, 10, 0)), hit=0.3)
    a['bloom'] = keyed(mob, 'bloom', rest, P(torso=(-10, 0, 0), arm_l=(-120, 0, -60), arm_r=(-120, 0, 60), head=(-16, 0, 0), crown=(-8, 0, 0)),
                       P(torso=(-14, 0, 0), arm_l=(-140, 0, -75), arm_r=(-140, 0, 75), forearm_l=(-20, 0, 0), forearm_r=(-20, 0, 0), head=(-20, 0, 0)),
                       hit=0.15, shake=lambda t: P(crown=(0, 0, 6 * S(t, 0.4)), arm_l=(0, 0, 5 * S(t, 0.5)), arm_r=(0, 0, -5 * S(t, 0.5))))
    a['stomp'] = keyed(mob, 'stomp', rest, P(torso=(-12, 0, 0), arm_l=(-40, 0, -30), arm_r=(-40, 0, 30), thigh_l=(-50, 0, 0), shin_l=(40, 0, 0)),
                       P(torso=(10, 0, 0), arm_l=(10, 0, -20), arm_r=(10, 0, 20), body_p=(0, -1.5, 0)), hit=0.25)
    a['leaf_storm'] = keyed(mob, 'leaf_storm', rest, P(torso=(-16, 0, 0), arm_l=(-160, 0, -20), arm_r=(-160, 0, 20), head=(-20, 0, 0), crown=(-10, 0, 0)),
                            P(torso=(-16, 0, 0), arm_l=(-170, 0, -40), arm_r=(-170, 0, 40), head=(-24, 0, 0), crown=(0, 0, 0)),
                            shake=lambda t: P(crown=(0, 0, 8 * S(t, 0.3)), arm_l=(0, 0, 6 * S(t, 0.2)), arm_r=(0, 0, -6 * S(t, 0.2))))
    a['guard'] = keyed(mob, 'guard', rest, P(arm_l=(-90, 0, 50), arm_r=(-90, 0, -50), forearm_l=(-40, 0, 0), forearm_r=(-40, 0, 0), torso=(14, 0, 0), head=(14, 0, 0)),
                       P(arm_l=(-90, 0, 50), arm_r=(-90, 0, -50), forearm_l=(-40, 0, 0), forearm_r=(-40, 0, 0), torso=(14, 0, 0), head=(14, 0, 0)))
    a['seeds'] = keyed(mob, 'seeds', rest, P(torso=(-10, 0, 0), crown=(-20, 0, 0), head=(-14, 0, 0)),
                       P(torso=(12, 0, 0), crown=(24, 0, 0), head=(10, 0, 0)), hit=0.2,
                       shake=lambda t: P(crown=(4 * S(t, 0.1), 0, 0)))
    a['uproot'] = keyed(mob, 'uproot', rest, P(torso=(30, 0, 0), arm_l=(-80, 0, -20), arm_r=(-80, 0, 20), body_p=(0, -2, 0)),
                        P(torso=(-20, 0, 0), arm_l=(-150, 0, -30), arm_r=(-150, 0, 30), head=(-20, 0, 0)), hit=0.3)
    a['topple'] = keyed(mob, 'topple', rest, P(torso=(-25, 0, 0), arm_l=(-170, 0, -10), arm_r=(-170, 0, 10), head=(-20, 0, 0)),
                        P(torso=(60, 0, 0), arm_l=(-120, 0, -10), arm_r=(-120, 0, 10), head=(20, 0, 0), body_p=(0, -3, -3)), hit=0.5)
    a['roar'] = keyed(mob, 'roar', rest, P(), P(torso=(-14, 0, 0), arm_l=(-50, 0, -60), arm_r=(-50, 0, 60), head=(-24, 0, 0), crown=(-8, 0, 0)),
                      hit=0.25, shake=lambda t: P(crown=(0, 0, 5 * S(t, 0.15))))
    return scale_anims((a, gaits, checks, pts), ANCIENT_K)


def knight_base():
    """虚ろの騎士(元の大きさ)。虚ろ人の体に、欠けた兜・胸当て(真ん中に光の抜けた穴 = 弱点)・肩当て・裂けた外套・右手の長剣。"""
    m, mats, hy, decals = hollow()
    METAL, DARKM, CAPE, GLOW = 7, 8, 9, 10
    mats.update({METAL: ('metal', (150, 150, 158)), DARKM: ('metal', (88, 88, 96)), CAPE: ('cloth', (64, 40, 46)), GLOW: ('glow', (170, 210, 255))})
    parts = {}
    def find(p):
        parts[p.name] = p
        for c in p.children: find(c)
    find(m.root)
    m.box(parts['head'], METAL, -3, -6.5, -3.5, 6, 4, 6)                      # 兜
    m.box(parts['head'], DARKM, -3, -2.5, -3.5, 1, 2, 6)
    m.box(parts['head'], DARKM, 2, -2.5, -3.5, 1, 2, 6)
    m.box(parts['torso'], METAL, -3.5, -11, -2.5, 7, 6, 5)                     # 胸当て
    hole = m.part(parts['torso'], (0, -8.5, -2.6), name='hole')
    m.box(hole, GLOW, -1, -1, -0.5, 2, 2, 1)
    for s_ in ('l', 'r'):
        m.box(parts['arm_' + s_], DARKM, -1.5, -1.5, -1.5, 3, 3, 3)             # 肩当て
    m.box(parts['cloth_b'], CAPE, -3.5, 0, 0.5, 7, 13, 1)                      # 外套
    # 右手の握り(骨だけ)。剣は Epic Fight の長剣のアイテムを描画で持たせる(client/mob/HeldItemLayer。依頼者の指示 2026-11-13)
    m.part(parts['forearm_r'], (0, 9.5, -0.5), name='sword')
    upright(m)                                                     # 人型は真っ直ぐ立つ(依頼者の指示 2026-11-19)
    return m, mats, hy, decals


def knight():
    return scale_model(knight_base(), KNIGHT_K)


def knight_anims():
    mob = 'hollow_knight'
    a, gaits, checks, pts = hollow_anims(mob, knight_base)
    rest = mix(pose_at(a['idle'], 0.0), P(arm_r=(-30, 0, 0), forearm_r=(-30, 0, 0), sword=(60, 0, 0)), 1.0)    # 剣を前に構える
    a['idle'] = sample(2.0, lambda t: mix(rest, P(torso=(2 * S(t, 2.0), 0, 0), head=(0, 4 * S(t, 2.0, ph=0.25), 0)), 1.0))
    up = P(torso=(-8, -20, 0), arm_r=(-150, 0, -10), forearm_r=(-20, 0, 0), sword=(0, 0, 0))
    a['slash'] = keyed(mob, 'slash', rest, up, P(torso=(18, 25, 0), arm_r=(-10, 0, 20), forearm_r=(-10, 0, 0), sword=(40, 0, 0)), hit=0.3)

    def combo_shake(t):
        ph, k = phase(t, mob, 'combo')
        if ph != 'act': return P()
        n = min(2, int(k * 3)); kk = (k * 3) % 1.0
        side = (-1, 1, 0)[n]
        sw = sm(min(1, kk / 0.4))
        if n < 2: return P(torso=(0, 30 * side * (2 * sw - 1), 0), arm_r=(-60, 0, 40 * side * (2 * sw - 1)))
        return P(torso=(20 * sw, 0, 0), arm_r=(-140 + 140 * sw, 0, 0))
    a['combo'] = keyed(mob, 'combo', rest, P(torso=(0, -15, 0), arm_r=(-60, 0, -30)), P(), hit=0.1, shake=combo_shake)
    a['thrust'] = keyed(mob, 'thrust', rest, P(torso=(0, -30, 0), arm_r=(-70, 0, 0), forearm_r=(10, 0, 0), sword=(30, 0, 0), body_p=(0, 0, 1.5)),
                        P(torso=(16, 20, 0), arm_r=(-90, 0, 0), forearm_r=(0, 0, 0), sword=(20, 0, 0), body_p=(0, -0.6, -2.5)), hit=0.25)
    a['lunge'] = keyed(mob, 'lunge', rest, P(torso=(10, -25, 0), arm_r=(-60, 0, 10), body_p=(0, -1.2, 1.5)),
                       P(torso=(28, 10, 0), arm_r=(-95, 0, 0), sword=(15, 0, 0), body_p=(0, -1.0, -2.0)), hit=0.2)
    a['parry'] = keyed(mob, 'parry', rest, P(arm_r=(-80, 0, -40), forearm_r=(-50, 0, 0), sword=(80, 0, 0), torso=(4, -10, 0)),
                       P(arm_r=(-80, 0, -40), forearm_r=(-50, 0, 0), sword=(80, 0, 0), torso=(4, -10, 0)))
    a['cleave'] = keyed(mob, 'cleave', rest, P(torso=(-16, 0, 0), arm_r=(-175, 0, 0), arm_l=(-175, 0, 0), forearm_r=(-10, 0, 0), sword=(-20, 0, 0)),
                        P(torso=(34, 0, 0), arm_r=(-30, 0, 0), arm_l=(-30, 0, 0), sword=(50, 0, 0), body_p=(0, -1.5, -1)), hit=0.4,
                        shake=lambda t: P(arm_r=(2 * S(t, 0.1), 0, 0)))
    a['wave'] = keyed(mob, 'wave', rest, P(torso=(-10, 0, 0), arm_r=(-170, 0, 0), arm_l=(-170, 0, 0)),
                      P(torso=(40, 0, 0), arm_r=(-60, 0, 0), arm_l=(-60, 0, 0), sword=(80, 0, 0), body_p=(0, -2.0, 0)), hit=0.3)
    a['blades'] = keyed(mob, 'blades', rest, P(torso=(-12, 0, 0), arm_r=(-180, 0, 20), sword=(-10, 0, 0), head=(-20, 0, 0)),
                        P(torso=(-12, 0, 0), arm_r=(-180, 0, 20), sword=(-10, 0, 0), head=(-20, 0, 0)),
                        shake=lambda t: P(arm_r=(0, 0, 4 * S(t, 0.2))))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(torso=(-12, 0, 0), arm_r=(-40, 0, 40), arm_l=(-40, 0, -40), head=(-22, 0, 0), jaw=(30, 0, 0)), hit=0.25)
    return scale_anims((a, gaits, checks, pts), KNIGHT_K)


# ------------------------------------------------------------------ 氷背の大猿(グラシエの精鋭。骨はゴブリンと同じ約束 = 類人猿の二足。大きくして使う)
def ape_base():
    """氷背の大猿(元の大きさ。APE_K 倍して使う)。ゴブリンと同じ骨の位置(脚・腰・頭・顎・耳)に、大猿の体を付ける:
    厚い白い毛の胸と肩・長く太い腕・小さめの頭に突き出た眉と口・青灰の顔。背の毛が氷河に置き換わり、背骨に沿って氷の板が重なって尾根になる
    (板の継ぎ目が光る)。両の拳は氷の塊に包まれ、指の節から氷の棘。肩から氷晶。"""
    m = Model()
    FUR, FUR_DK, SKIN, ICE, ICE_DK, GLOW, EYE, DARK = range(8)
    mats = {FUR: ('fur', (226, 228, 232)), FUR_DK: ('fur', (176, 184, 196)), SKIN: ('skin', (104, 122, 150)), ICE: ('crystal', (176, 226, 252)),
            ICE_DK: ('crystal', (96, 152, 212)), GLOW: ('glow', (150, 232, 255)), EYE: ('eye', (255, 196, 90)), DARK: ('skin', (62, 74, 96))}
    body = m.part(m.root, (0, 15.86, 0), name='body')
    m.box(body, FUR, -3, -1.8, -2, 6, 3.4, 4)
    cf = m.part(body, (0, 0.6, -1.5), name='cloth_f')                  # 腰の長い毛の房(前・後ろ。歩くと揺れる)
    m.box(cf, FUR_DK, -2, 0, -1, 4, 2.6, 1)
    cb = m.part(body, (0, 0.6, 1.5), name='cloth_b')
    m.box(cb, FUR_DK, -2.5, 0, 0, 5, 3, 1)
    for s_, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 1.5, 0, 0), (rad(-32), 0, 0), name='thigh_' + s_)
        m.box(th, FUR, -1.4, -0.4, -1.4, 2.8, 5, 2.8)
        sh = m.part(th, (0, 4.3, 0), (rad(64), 0, 0), name='shin_' + s_)
        m.box(sh, FUR, -1.2, -0.2, -1.2, 2.4, 5, 2.4)
        ft = m.part(sh, (0, 4.2, 0), (rad(-32), 0, 0), name='foot_' + s_)
        m.box(ft, SKIN, -1.3, -0.07, -3.2, 2.6, 1, 4.4)
        m.box(ft, DARK, -1.3, -0.07, -3.6, 2.6, 1, 0.4)                  # 足の指
    torso = m.part(body, (0, -1.2, 0), (rad(16), 0, 0), name='torso')
    m.box(torso, FUR, -3.2, -3.4, -2.0, 6.4, 4.2, 4.0)                # 腹
    m.box(torso, FUR, -3.9, -7.4, -2.6, 7.8, 4.6, 5.2)                # 厚い胸
    m.box(torso, SKIN, -2.0, -6.6, -2.8, 4.0, 3.0, 0.4)               # 胸の素肌
    # 背の氷河: 背骨に沿って氷の板が重なり、上ほど大きく後ろへ反る
    # (背から後ろへ大きく張り出す氷の塊が段に積み重なり、上ほど厚い。段の上の縁が光り、上の縁から氷の棘が上と後ろへ突き出る)
    for i, (y, w, h, d) in enumerate(((-0.4, 4.0, 2.4, 1.6), (-2.6, 5.4, 2.6, 2.4), (-4.9, 6.4, 2.8, 3.2), (-7.0, 6.8, 2.6, 3.8))):
        sl = m.part(torso, (0, y, 2.0), (rad(-6 * i), 0, 0))
        m.box(sl, ICE if i % 2 else ICE_DK, -w / 2, -h, 0, w, h, d)
        m.box(sl, GLOW, -w / 2 - 0.05, -h - 0.05, d - 0.6, w + 0.1, 0.4, 0.4)    # 段の縁の光
        for j, sx in enumerate((-0.32, 0.0, 0.32)):
            sp = m.part(sl, (sx * w, -h, d * (0.45 + 0.25 * (j % 2))), (rad(28 + 10 * j), 0, rad(-sx * 50)))
            m.box(sp, ICE, -0.5, -1.6 - i * 0.5 - (j == 1) * 0.8, -0.5, 1.0, 1.6 + i * 0.5 + (j == 1) * 0.8, 1.0)
    head = m.part(torso, (0, -6.4, -0.6), (rad(-12), 0, 0), name='head')
    m.box(head, SKIN, -2.2, -4.6, -2.8, 4.4, 4.6, 4.2)
    m.box(head, FUR, -2.8, -5.6, -1.8, 5.6, 3.2, 4.6)                 # 頭と頬の毛
    m.box(head, FUR, -3.2, -3.4, -1.4, 6.4, 2.8, 3.6)
    m.box(head, DARK, -2.4, -4.0, -3.2, 4.8, 0.9, 0.8)                # 突き出た眉
    m.box(head, SKIN, -1.6, -2.4, -3.8, 3.2, 1.6, 1.4)                # 口元
    ears = {}
    for sx in (-1, 1):
        ear = m.part(head, (sx * 3.0, -3.3, 0.2), (0, sx * 0.35, -sx * 0.3), name='ear_' + ('l' if sx > 0 else 'r'))
        m.box(ear, SKIN, -0.5 if sx > 0 else -0.5, -0.6, -0.4, 1.0, 1.2, 0.8)
        ears[sx] = ear
    jaw = m.part(head, (0, -1.0, -1.0), name='jaw')
    m.box(jaw, SKIN, -1.5, 0, -2.8, 3.0, 1.0, 2.6)
    m.box(jaw, ICE, -1.3, -0.8, -2.9, 0.6, 0.8, 0.5)                  # 氷の牙
    m.box(jaw, ICE, 0.7, -0.8, -2.9, 0.6, 0.8, 0.5)
    arms = {}
    for s_, sx in (('l', 1), ('r', -1)):
        a = m.part(torso, (sx * 4.2, -5.8, 0), (rad(-26), 0, 0), name='arm_' + s_)
        m.box(a, FUR, -1.5, -1.2, -1.5, 3.0, 5.6, 3.0)
        m.box(a, FUR_DK, -1.9, -1.8, -1.9, 3.8, 2.4, 3.8)              # 肩の毛
        fa = m.part(a, (0, 4.4, 0), (rad(-20), 0, 0), name='forearm_' + s_)
        m.box(fa, FUR, -1.4, -0.2, -1.4, 2.8, 4.4, 2.8)
        m.box(fa, ICE_DK, -1.9, 3.8, -1.9, 3.8, 3.0, 3.8)              # 氷の塊に包まれた拳
        m.box(fa, ICE, -1.6, 6.6, -1.6, 3.2, 0.6, 3.2)
        for j, x in enumerate((-1.2, 0.0, 1.2)):                       # 指の節から生えた氷の棘
            sp = m.part(fa, (x, 5.0, -1.8), (rad(-70), 0, 0))
            m.box(sp, ICE, -0.35, -1.4 - (j % 2) * 0.4, -0.35, 0.7, 1.4 + (j % 2) * 0.4, 0.7)
        arms[s_] = fa
    m.part(arms['r'], (0, 4.8, 0), name='dagger')                      # 骨だけ(ゴブリンと同じ約束)
    m.part(arms['l'], (1.0, 2.4, 0), name='shield')
    for at, rot, w, h in (((3.6, -7.2, 0.6), (0, 0, rad(40)), 1.4, 3.4), ((4.0, -6.6, -1.0), (rad(-25), 0, rad(65)), 1.0, 2.4),
                          ((-3.8, -7.0, 1.0), (rad(20), 0, rad(-50)), 1.2, 2.8)):
        sp = m.part(torso, at, rot)                                    # 肩から生えた氷晶
        m.box(sp, ICE, -w / 2, -h, -w / 2, w, h, w)
    decals = [
        (EYE, head, -1.6, -3.4, -2.9, 1.0, 0.7, 0.4), (EYE, head, 0.6, -3.4, -2.9, 1.0, 0.7, 0.4),
        (DARK, head, -0.6, -2.2, -3.9, 1.2, 0.6, 0.4),                                  # 鼻の穴
        (FUR_DK, torso, -3.9, -6.0, -1.0, 0.4, 3, 2), (FUR_DK, torso, 3.5, -5.0, -1.0, 0.4, 3, 2),
        (GLOW, arms['l'], -1.95, 4.4, -1.95, 0.4, 1.8, 0.4), (GLOW, arms['r'], 1.55, 4.4, -1.95, 0.4, 1.8, 0.4),
    ]
    return m, mats, 9.5, decals


def ape():
    return scale_model(ape_base(), APE_K)


def ape_anims():
    """氷背の大猿の動き。歩き・走り・斬り(拳の振り下ろし → 横殴り)・投げ(氷塊)はゴブリンの動きを大きくして使う(類人猿の二足の考え方が同じ)。
    叩きつけ: 両の拳を頭の上で組み、背を反らしてから、体ごと地面へ振り下ろす。咆哮: 胸を張って腕を広げ、頭を上げて吼える。"""
    mob = 'ice_ape'
    a, gaits, checks, pts = goblin_anims(mob, ape_base)
    rest = pose_at(a['idle'], 0.0)
    a['pound'] = keyed(mob, 'pound', rest,
                       P(torso=(-26, 0, 0), head=(-10, 0, 0), arm_l=(-175, 0, 18), arm_r=(-175, 0, -18), forearm_l=(-30, 0, 0), forearm_r=(-30, 0, 0),
                         body_p=(0, 0.6, 0.6), jaw=(20, 0, 0)),
                       P(torso=(44, 0, 0), head=(10, 0, 0), arm_l=(-40, 0, 10), arm_r=(-40, 0, -10), forearm_l=(-10, 0, 0), forearm_r=(-10, 0, 0),
                         body_p=(0, -1.6, -1.0), jaw=(30, 0, 0)), hit=0.3, shake=lambda t: P(torso=(0, 0, 1.5 * S(t, 0.1))))
    a['roar'] = keyed(mob, 'roar', rest, P(torso=(10, 0, 0), arm_l=(-30, 0, 0), arm_r=(-30, 0, 0)),
                      P(torso=(-18, 0, 0), head=(-34, 0, 0), jaw=(40, 0, 0), arm_l=(-70, 0, 60), arm_r=(-70, 0, -60), forearm_l=(-30, 0, 0),
                        forearm_r=(-30, 0, 0), ear_l=(0, 0, -20), ear_r=(0, 0, 20)), hit=0.25, shake=lambda t: P(head=(0, 0, 3 * S(t, 0.12))))
    return scale_anims((a, gaits, checks, pts), APE_K)


# ------------------------------------------------------------------ 傭兵の隊長(グラシエの精鋭。骨と動きは鍵狩りの傭兵と同じ。少し大きくして使う)
def captain_base():
    """傭兵の隊長(元の大きさ)。鍵狩りの傭兵の体に、頭巾の代わりの兜(額に買い手の硬貨の紋)・胸当て・両肩当て・肩から背への毛皮の外套。
    硬貨の侵食が傭兵より深い: 左腕から左肩・左の頬まで硬貨の鱗が広がり、左目だけが金に光る。剣は大剣(アイテムを描画で持たせる)。"""
    m, mats, hy, decals = hunter()
    SKIN, COAT, HOOD, FUR, METAL, COIN, GLOW, SCARF, DARK, BOOT = range(10)
    METAL_DK, CAPE = 10, 11
    mats.update({METAL_DK: ('metal', (84, 86, 96)), CAPE: ('cloth', (92, 36, 42))})
    parts = {}
    def find(p):
        parts[p.name] = p
        for c in p.children: find(c)
    find(m.root)
    head, torso = parts['head'], parts['torso']
    m.box(head, METAL, -3.0, -6.6, -3.0, 6.0, 2.4, 6.0)                # 兜
    m.box(head, METAL_DK, -3.1, -4.4, -3.1, 6.2, 0.6, 6.2)
    m.box(head, METAL_DK, -0.4, -4.4, -3.3, 0.8, 2.4, 0.5)             # 鼻当て
    m.box(head, COIN, -1.0, -6.4, -3.3, 2.0, 2.0, 0.4)                 # 額の硬貨の紋
    m.box(head, COIN, 1.0, -3.6, -2.6, 1.4, 2.6, 0.4)                  # 左の頬の硬貨の鱗
    m.box(torso, METAL, -3.5, -9.6, -2.3, 7.0, 6.0, 1.0)               # 胸当て
    m.box(torso, METAL_DK, -3.5, -4.0, -2.3, 7.0, 0.8, 1.0)
    m.box(torso, FUR, -4.4, -11.0, -1.6, 8.8, 2.6, 4.8)                # 毛皮の外套の肩
    m.box(torso, CAPE, -3.8, -10.0, 2.0, 7.6, 11.0, 0.6)               # 外套
    m.box(parts['cloth_b'], CAPE, -3.8, 0, 0.7, 7.6, 10.5, 0.6)
    m.box(parts['arm_l'], COIN, -1.8, -1.4, -1.8, 3.6, 2.8, 3.6)       # 左肩まで硬貨の鱗
    for j, (y, rz) in enumerate(((0.6, 30), (2.6, -25))):
        cp = m.part(parts['arm_l'], (1.3, y, -0.6 + j), (rad(15), 0, rad(rz)))
        m.box(cp, COIN, -1.0, -1.0, -0.2, 2.0, 2.0, 0.4)
        m.box(cp, GLOW, -0.4, -0.4, -0.3, 0.8, 0.8, 0.6)
    m.box(parts['arm_r'], METAL_DK, -1.4, 2.0, -1.4, 2.8, 2.0, 2.8)    # 右の上腕の帯金
    decals[:2] = [(GLOW, head, 0.7, -3.9, -2.5, 1.1, 0.6, 0.4), (DARK, head, -1.8, -3.9, -2.5, 1.1, 0.6, 0.4)]   # 金に光るのは左目だけ
    decals.append((GLOW, head, 1.1, -3.0, -2.7, 0.4, 1.6, 0.4))
    return m, mats, hy, decals


def captain():
    return scale_model(captain_base(), CAPTAIN_K)


def captain_anims():
    """傭兵の隊長の動き。傭兵の動き(歩き・走り・斬り・突き・鎖の鉤)に、大振りと笛を足す。
    大振り: 大剣を両手で頭の上へ担ぎ、踏み込んで真下へ叩き斬る。笛: 左手の指を口に当て、右手の剣を掲げて仲間を呼ぶ。"""
    mob = 'hunter_captain'
    a, gaits, checks, pts = hunter_anims(mob, captain_base)
    rest = pose_at(a['idle'], 0.0)
    a['cleave'] = keyed(mob, 'cleave', rest,
                        P(torso=(-14, -10, 0), arm_r=(-170, 0, 10), arm_l=(-165, 0, -20), forearm_r=(-30, 0, 0), forearm_l=(-40, 0, 0), sword=(-40, 0, 0),
                          body_p=(0, -0.4, 0.8)),
                        P(torso=(32, 6, 0), arm_r=(-50, 0, 0), arm_l=(-55, 0, -20), forearm_r=(-10, 0, 0), forearm_l=(-20, 0, 0), sword=(10, 0, 0),
                          body_p=(0, -1.8, -2.4)), hit=0.3)
    a['call'] = keyed(mob, 'call', rest, P(arm_l=(-70, 0, 30), forearm_l=(-110, 0, 0), head=(-6, 0, 0)),
                      P(arm_l=(-80, 0, 34), forearm_l=(-120, 0, 0), head=(-14, 0, 0), arm_r=(-160, 0, -10), forearm_r=(-10, 0, 0), sword=(-60, 0, 0)),
                      hit=0.3, shake=lambda t: P(head=(0, 0, 1.5 * S(t, 0.1))))
    return scale_anims((a, gaits, checks, pts), CAPTAIN_K)


# ------------------------------------------------------------------ グラシエの祭壇の主 3(獣・獣・人。依頼者の決定 2026-11-15: 案 A)
QUEEN_K, APE_KING_K, AGENT_K = 1.7, APE_K * 1.25, 1.3


def _parts(m):
    parts = {}
    def find(p):
        parts[p.name] = p
        for c in p.children: find(c)
    find(m.root)
    return parts


def queen_base():
    """雪豹の女王(元の大きさ。QUEEN_K 倍して使う)。雪豹の体に、氷の鞭の尾がもう 1 本(2 本の尾が左右へ開く)、首の周りの氷晶のたてがみ、
    頭の上の氷の冠(5 本の棘)、背骨に沿って大きくなった氷の斑、明るく光る目。"""
    m, mats, hy, decals = wolf(leopard=True)
    FUR, PALE, DARK, EYE, ICE, ICE_DK, GLOW = 0, 1, 2, 3, None, None, None
    names = {v[0]: k for k, v in mats.items()}
    keys = list(mats)
    ICE = [k for k, v in mats.items() if v == ('crystal', (172, 224, 250))][0]
    ICE_DK = [k for k, v in mats.items() if v == ('crystal', (98, 156, 214))][0]
    GLOW = [k for k, v in mats.items() if v == ('glow', (150, 236, 255))][0]
    P_ = _parts(m)
    loin, chest, head = P_['loin'], P_['chest'], P_['head']
    t1 = P_['tail1']
    t1.rot = (t1.rot[0], t1.rot[1] - 0.32, t1.rot[2])
    # 2 本目の尾(左へ開く。動きは 1 本目を左右反転して写す: queen_anims)
    b1 = m.part(loin, (0, -1.3, 8.4), (rad(-38), 0.32, 0), name='tailb1')
    m.box(b1, FUR, -1.3, -1.3, -0.3, 2.6, 2.6, 6)
    b2 = m.part(b1, (0, 0, 5.6), (rad(12), 0, 0), name='tailb2')
    m.box(b2, FUR, -1.4, -1.4, 0, 2.8, 2.8, 4)
    m.box(b2, ICE_DK, -1.2, -1.2, 3.6, 2.4, 2.4, 2.4)
    b3 = m.part(b2, (0, 0, 5.6), (rad(18), 0, 0), name='tailb3')
    for i in range(4):
        m.box(b3, ICE if i % 2 else ICE_DK, -0.9 + i * 0.12, -0.9 + i * 0.12, i * 1.8, 1.8 - i * 0.24, 1.8 - i * 0.24, 1.9)
        for sx in (-1, 1):
            sp = m.part(b3, (sx * 0.8, -0.6, i * 1.8 + 0.8), (rad(-30), 0, sx * rad(55)))
            m.box(sp, ICE, -0.3, -1.6 + i * 0.25, -0.3, 0.6, 1.6 - i * 0.25, 0.6)
    m.box(b3, GLOW, -0.25, -0.25, 0.4, 0.5, 0.5, 6.4)
    # 首の周りの氷晶のたてがみ(胸の上から前と横へ反る)
    for k_, (x, y, z, rx, rz, ln) in enumerate(((0, -3.2, -8.0, -60, 0, 4.5), (-2.4, -2.8, -7.4, -50, 35, 3.8), (2.4, -2.8, -7.4, -50, -35, 3.8),
                                                (-3.0, -1.5, -6.0, -20, 60, 3.2), (3.0, -1.5, -6.0, -20, -60, 3.2), (-1.2, -3.6, -5.5, -25, 15, 4.0),
                                                (1.2, -3.6, -5.5, -25, -15, 4.0))):
        sp = m.part(chest, (x, y, z), (rad(rx), 0, rad(rz)))
        m.box(sp, ICE if k_ % 2 else ICE_DK, -0.6, -ln, -0.6, 1.2, ln, 1.2)
    # 頭の氷の冠
    for k_, (x, z, ln, rz) in enumerate(((0, -1.0, 4.2, 0), (-1.6, -0.4, 3.2, 20), (1.6, -0.4, 3.2, -20), (-2.4, 0.6, 2.4, 35), (2.4, 0.6, 2.4, -35))):
        sp = m.part(head, (x, -2.5, z), (rad(-15), 0, rad(rz)))
        m.box(sp, ICE, -0.4, -ln, -0.4, 0.8, ln, 0.8)
        m.box(sp, GLOW, -0.2, -ln - 0.5, -0.2, 0.4, 0.5, 0.4)
    # 背の大きな氷の斑(背骨に沿って突き出す結晶)
    for part_, z, ln in ((chest, -6.0, 3.0), (chest, -3.0, 3.6), (loin, 2.0, 3.4), (loin, 5.0, 2.8), (loin, 7.5, 2.0)):
        sp = m.part(part_, (0, -3.2 if part_ is chest else -2.6, z), (rad(25), 0, 0))
        m.box(sp, ICE, -0.7, -ln, -0.7, 1.4, ln, 1.4)
    return m, mats, hy, decals


def _mirror_tail(a):
    """2 本目の尾(tailb*)に、1 本目(tail*)の動きを左右反転して写す。"""
    for anim in a.values():
        bones = anim.get('bones', {})
        for i in (1, 2, 3):
            src = bones.get('tail%d' % i)
            if not src or 'rotation' not in src: continue
            bones['tailb%d' % i] = {'rotation': {t: [v[0], -v[1], -v[2]] for t, v in src['rotation'].items()}}
    return a
# ================================================================== 死者の都の主(P4。ノクト湿地のダンジョン 1 つ目、Lv50)
SERPENT_TAIL, SERPENT_NECK = 10, 4


def coin_serpent_model():
    """硬貨の大蛇「離さぬもの」(依頼者の決定 2026-11-14: 案 A。願いの裏返し 絆 → 離さない)。
    調べた事(2026-11 に Web で調査):
    - モチーフの実物 = 蛇。脚が無く、体の節(椎骨と肋骨)が頭から尾まで同じ形で並ぶ。陸ではふつう横うねり(体の S 字の波が頭から尾へ流れ、
      波の外側で地面を押して進む)で進む。獲物には頭を引いて S 字に溜めてから一気に伸ばして咬み、締める蛇は体を巻き付けて締める。
      頭は首より少し太い。腹側は幅の広い腹板が 1 列。舌は先が二つに割れ、出し入れして匂いを嗅ぐ。
      ハルシュタットの骨堂では、十字の下の頭骨 2 つに蛇が描かれている(死の印)→ 死者の都の主を蛇にする。
    - モンハンの近いモンスター = ガララアジャラ(蛇竜)。長い体で相手の周りを巻いて囲み、何度か回って出口の位置を変えてから締める。
      尾から鱗を飛ばして地面に刺し、自分の出す音(鳴き声・鱗の震え)で鱗を爆発させる(当たると気絶)。首の後ろの「鳴甲」で音を出す。
      → 考え方だけ借りる: 巻いて囲む・撒いた物を音で破裂させる・首の後ろの音を出す飾り。形・名前・絵は写さない。
    コンセプト(第4章: 死者の口の渡し賃のヴェル硬貨 = 願いを王へ預ける契約。器が暴れて持ち主の居ない願いが澱になった):
    死者の都に溜まった渡し賃の硬貨が、蛇の鱗に全部置き換わった。首の後ろは硬貨の襟(鐘のように鳴らす)、尾の先は硬貨の房(鐘)。
    頭は冠をかぶった骸の頭骨の面。体の脇に、抱えて離さない石棺が 2 つ(硬貨の鎖で縛る)。胸の骨の籠の中に、囚われた死者の魂の灯り
    (第二形態で鱗の硬貨が剥がれ落ちて見える = 弱点)。光る所は発光の絵(目・冠の石・魂・硬貨の房)。
    骨: body(胸。中に rib_l/rib_r と soul)> neck0〜3 > head(> jaw・tongue・crown)、neck3 > collar、body > tail0〜9 > bell。
    硬貨の鱗は節ごとの coins_*(第二形態の層 phase2 が縮めて消す)。石棺 coffin_a(tail2)・coffin_b(tail5)。"""
    m = Model()
    HIDE, BELLY, GOLD, GOLD_D, BONE, SOCKET, EYE, SOUL, STONE, STONE_D, TONGUE, GEM, RIB = range(13)
    mats = {HIDE: ('hide', (58, 46, 60)), BELLY: ('bone', (176, 164, 132)), GOLD: ('metal', (212, 168, 66)), GOLD_D: ('metal', (150, 112, 44)),
            BONE: ('bone', (228, 216, 188)), SOCKET: ('flat', (18, 14, 22)), EYE: ('glow', (120, 232, 255)), SOUL: ('glow', (160, 244, 255)),
            STONE: ('stone', (146, 142, 130)), STONE_D: ('stone', (102, 100, 94)), TONGUE: ('hide', (150, 44, 56)), GEM: ('glow', (110, 226, 255)),
            RIB: ('bone', (200, 190, 162))}
    W0, T0, L = 14.0, 13.0, 9.0

    def coins(seg, name, w, h, z0, z1):
        """節の硬貨の鱗: 背は 2 枚並びの列を 3 段(少しずつ重ね、ずらす)、両脇は 2 枚ずつ。くすんだ硬貨と、抜けた所(下の皮が見える)を混ぜる。"""
        c = m.part(seg, (0, 0, 0), name=name)
        n = 3
        step = (z1 - z0) / n
        for j in range(n):
            off = 0.8 if j % 2 else -0.8
            for q, (x0, ww) in enumerate(((-w / 2 - 0.4 + off, w / 2 + 0.2), (off + 0.2, w / 2 + 0.2))):
                hsh = (len(name) * 31 + j * 7 + q * 13 + int(z0 * 3)) % 11
                if hsh == 0: continue                               # 抜けた硬貨
                m.box(c, GOLD_D if hsh in (3, 7) else GOLD, x0, -h / 2 - 1.0 - (0.3 if q == j % 2 else 0), z0 + j * step - 0.4, ww, 1.2, step + 0.8)
        for sx in (-1, 1):
            for q in range(2):
                if (len(name) + q * 5 + (sx > 0) * 3) % 7 == 0: continue
                m.box(c, GOLD_D if q else GOLD, (w / 2) if sx > 0 else (-w / 2 - 0.7), -h / 2 + 0.5 + q * 0.6, z0 + q * (z1 - z0) / 2 - 0.3, 0.7, h * 0.55, (z1 - z0) / 2 + 0.6)
        return c

    body = m.part(m.root, (0, 24 - T0 / 2, 0), name='body')
    # 胸: 下半分は腹(皮と腹板)、上半分は骨の籠の中に魂の灯り(第一形態は硬貨の鱗で隠れる)
    m.box(body, HIDE, -W0 / 2, 0, -4.5, W0, T0 / 2, 9)
    m.box(body, BELLY, -W0 / 2 + 2, T0 / 2 - 0.6, -4, W0 - 4, 0.8, 8)
    soul = m.part(body, (0, -3, 0), name='soul')
    m.box(soul, SOUL, -3, -2.5, -3, 6, 5, 6)
    for sx, nm in ((-1, 'rib_l'), (1, 'rib_r')):
        rb = m.part(body, (sx * W0 / 2, 0, 0), name=nm)
        for zz in (-3.5, -0.5, 2.5):
            m.box(rb, RIB, -0.5, -6, zz, 1, 6, 1)
            m.box(rb, RIB, -2.5 if sx > 0 else 0, -6.6, zz, 2.5, 1, 1)
    coins(body, 'coins_body', W0, T0, -4.5, 4.5)
    for sx in (-1, 1):                                          # 胸の両脇は籠を覆う大きな硬貨
        m.box(m.part(body, (0, 0, 0), name='coins_side_' + ('l' if sx < 0 else 'r')), GOLD, sx * (W0 / 2) - (0.8 if sx < 0 else 0), -6, -4.5, 0.8, 6, 9)
    # 尾(10 節、細る)と尾の先の硬貨の房(鐘)
    prev, z = body, 4.5
    for i in range(SERPENT_TAIL):
        w = W0 - 0.75 * (i + 1)
        h = T0 * w / W0
        seg = m.part(prev, (0, 0, z) if prev is body else (0, 0, L), name='tail%d' % i)
        # 地面に腹を着ける(節ごとに少し下げる: 胸の中心より細い分)
        m.box(seg, HIDE, -w / 2, T0 / 2 - h, 0, w, h, L)
        m.box(seg, BELLY, -w / 2 + 1, T0 / 2 - 0.8, 0.5, w - 2, 0.8, L - 1)
        cs = m.part(seg, (0, T0 / 2 - h / 2, 0), name='coins_t%d' % i)
        coins(cs, 'coins_t%d_s' % i, w, h, 0, L)
        prev = seg
    bell = m.part(prev, (0, 0, L), name='bell')
    for (bx, by, bz, bw) in ((-2.5, 1.0, 0, 5), (-2, -1.5, 2, 4), (-1.5, 2.5, 3.5, 3), (-1, 0, 5.5, 2)):
        m.box(bell, GOLD, bx, by, bz, bw, bw * 0.8, bw * 0.6)
    m.box(bell, GEM, -1, 1.5, 1.5, 2, 2, 1)
    # 石棺 2 つ(体の脇に抱え、硬貨の鎖で縛る)
    for nm, seg_i, sx in (('coffin_a', 2, 1), ('coffin_b', 5, -1)):
        host = body
        for i in range(seg_i + 1):
            host = [c for c in host.children if c.name == 'tail%d' % i][0]
        w = W0 - 0.75 * (seg_i + 1)
        cf = m.part(host, (sx * (w / 2 + 0.2), T0 / 2 - 5, 0), name=nm)
        x0 = 0 if sx > 0 else -6
        m.box(cf, STONE, x0, -2, -1, 6, 6, 12)
        m.box(cf, STONE_D, x0 - 0.4, -3, -1.4, 6.8, 1.2, 12.8)      # 蓋
        m.box(cf, BONE, x0 + 2, -4.2, 0.5, 2.5, 1.4, 2.5)          # 蓋の上の寝そべる死者の像(頭・体)
        m.box(cf, STONE_D, x0 + 1.5, -3.8, 3.2, 3.5, 1.0, 6)
        for zz in (1.5, 7.5):
            m.box(cf, GOLD_D, x0 - 0.5, -3.2, zz, 7, 7.4, 0.9)      # 硬貨の鎖
    # 首(4 節、上へ起こす)・頭(冠の頭骨の面)・顎・舌・首の後ろの硬貨の襟
    rise = (-42, -26, 18, 32)
    prev = body
    for i in range(SERPENT_NECK):
        w = W0 - 0.6 * (i + 1)
        nk = m.part(prev, (0, 0, -4.5) if prev is body else (0, 0, -8), (rad(rise[i]), 0, 0), name='neck%d' % i)
        m.box(nk, HIDE, -w / 2, -w * 0.45, -8, w, w * 0.9, 8)
        m.box(nk, BELLY, -w / 2 + 1.5, w * 0.45 - 0.6, -7.5, w - 3, 0.8, 7)
        coins(m.part(nk, (0, 0, 0), name='coins_n%d' % i), 'coins_n%d_s' % i, w, w * 0.9, -8, 0)
        prev = nk
    collar = m.part(prev, (0, -2, -2), name='collar')
    for k_ in range(5):
        ang = -70 + 35 * k_
        fan = m.part(collar, (0, 0, 0), (0, 0, rad(ang)), name='collar%d' % k_)
        m.box(fan, GOLD if k_ % 2 == 0 else GOLD_D, -1.5, -13, -0.5, 3, 7, 1)
        m.box(fan, GEM, -0.5, -13.5, -0.7, 1, 1, 0.4)
    head = m.part(prev, (0, 0, -8), (rad(-8), 0, 0), name='head')
    m.box(head, HIDE, -5, -3.5, -6, 10, 7, 6)                     # 蛇の頭の後ろ(面の陰)
    m.box(head, BONE, -5.5, -4.5, -15, 11, 6.5, 10)               # 頭骨の面
    m.box(head, BONE, -4, -3.5, -19, 8, 4.5, 4)                   # 鼻面
    m.box(head, BONE, -3, -0.2, -19.5, 1.5, 3, 1.2)               # 上の牙
    m.box(head, BONE, 1.5, -0.2, -19.5, 1.5, 3, 1.2)
    m.box(head, SOCKET, -5.0, -4.8, -14, 3.6, 3.2, 4)            # 眼窩(大きく深い)
    m.box(head, SOCKET, 1.4, -4.8, -14, 3.6, 3.2, 4)
    m.box(head, EYE, -3.9, -5.0, -12.6, 1.4, 1.2, 1.4)            # 眼窩の奥の光
    m.box(head, EYE, 2.5, -5.0, -12.6, 1.4, 1.2, 1.4)
    m.box(head, SOCKET, -1.2, -3.8, -19.3, 2.4, 1.6, 1.2)          # 鼻の穴
    m.box(head, BONE, -6.0, -2.0, -12, 1.0, 2.5, 6)               # 頬骨
    m.box(head, BONE, 5.0, -2.0, -12, 1.0, 2.5, 6)
    m.box(head, RIB, -5.6, -5.2, -8, 11.2, 0.8, 2)                # 額の稜線
    for tx in (-3.6, -2.2, -0.8, 0.6, 2.0):                        # 上の歯の列
        m.box(head, BONE, tx, 0.9, -18.8 + abs(tx) * 0.3, 1.0, 1.4, 1.0)
    jaw = m.part(head, (0, 2, -6), name='jaw')
    m.box(jaw, BONE, -4.5, 0, -12.5, 9, 2, 12.5)
    m.box(jaw, BONE, -3, -2.5, -12.4, 1.2, 2.5, 1)                # 下の牙
    m.box(jaw, BONE, 1.8, -2.5, -12.4, 1.2, 2.5, 1)
    tongue = m.part(jaw, (0, 0, -10), name='tongue')
    m.box(tongue, TONGUE, -0.6, -0.4, -5, 1.2, 0.6, 5)
    m.box(tongue, TONGUE, -1.6, -0.4, -7, 1, 0.6, 2.2)
    m.box(tongue, TONGUE, 0.6, -0.4, -7, 1, 0.6, 2.2)
    crown = m.part(head, (0, -4.5, -10), name='crown')
    m.box(crown, GOLD, -6, -1.5, -5, 12, 1.5, 1)                  # 冠の輪(前・後・左右)
    m.box(crown, GOLD, -6, -1.5, 4, 12, 1.5, 1)
    m.box(crown, GOLD, -6, -1.5, -4, 1, 1.5, 8)
    m.box(crown, GOLD, 5, -1.5, -4, 1, 1.5, 8)
    for (cx_, cz_, hh) in ((-5, -5, 3), (-1, -5, 4.5), (3, -5, 3), (-6, 0, 2.5), (5, 0, 2.5), (-1, 4, 2.5)):
        m.box(crown, GOLD_D, cx_, -1.5 - hh, cz_, 2, hh, 1)       # 冠の尖り
    m.box(crown, GEM, -0.5, -4, -5.4, 1, 1.2, 0.5)
    decals = [(SOCKET, head, -3.5, -4.6, -15.1, 7, 0.4, 0.4)]
    return m, mats, 14.0, decals


def coin_serpent_anims():
    """硬貨の大蛇の動き。横うねり: 体の波が胸から尾へ流れる(尾ほど振れが大きい)。頭は波に釣られず前を向く。
    技は keyed(静止の姿に溜めと発動の差分を重ねる)。第二形態の層 phase2 は硬貨の鱗を縮めて消し、骨の籠を開いて魂を脈打たせる。"""
    mob = 'coin_serpent'
    N = SERPENT_TAIL

    def wave(pose, t, L, amp, phi=0.62, grow=1.6):
        """横うねり(周期 L 秒、振れ amp 度)。節の向き(絶対)を波にして、親との差を節の回転にする。"""
        prev = amp * 0.4 * math.sin(2 * math.pi * t / L + phi)
        pose.r('body', y=prev)
        pose.r('neck0', y=-prev * 0.8)
        for i in range(N):
            th = (amp + grow * i) * math.sin(2 * math.pi * t / L - i * phi)
            pose.r('tail%d' % i, y=th - prev)
            prev = th
        pose.r('bell', y=-prev * 0.3)
        return pose

    def tongue(pose, t, every=2.2):
        k = (t % every) / every
        out = kp(k, [(0, 0.0), (0.06, 1.0), (0.12, 0.2), (0.18, 1.0), (0.26, 0.0), (1.0, 0.0)])
        pose.p('tongue', z=-3.0 * out).s('tongue', (1, 1, 0.2 + 0.8 * out))
        return pose

    def idle(t):
        p = wave(Pose(), t, 4.0, 3.0)
        p.r('neck0', x=2 * S(t, 4.0)).r('neck2', x=-2 * S(t, 4.0)).r('head', y=6 * S(t, 4.0, ph=0.25), x=2 * S(t, 2.0))
        return tongue(p, t)

    FL, FS = 1.2, 36.0                                          # うねりの周期と 1 周期に進む距離(px)
    def walk(t):
        p = wave(Pose(), t, FL, 13.0)
        p.r('neck0', x=8).r('neck3', x=-6).r('head', x=-2, y=3 * S(t, FL))
        return tongue(p, t, 1.4)

    a = {'idle': sample(4.0, idle, step=0.1), 'walk': sample(FL, walk, step=FL / 24)}
    rest = pose_at(a['idle'], 0.0)
    rattle = lambda t, amp=10: P(bell=(0, amp * S(t, 0.1), amp * 0.6 * S(t, 0.08)))
    curl = lambda deg: P(**{'tail%d' % i: (0, deg, 0) for i in range(N)})

    a['bite'] = keyed(mob, 'bite', rest, P(neck0=(-22, 0, 0), neck1=(-14, 0, 0), neck2=(26, 0, 0), neck3=(20, 0, 0), head=(-12, 0, 0), body_p=(0, 0, 2)),
                      P(neck0=(26, 0, 0), neck1=(16, 0, 0), neck2=(-12, 0, 0), neck3=(-16, 0, 0), head=(6, 0, 0), jaw=(34, 0, 0), body_p=(0, 0, -4)), hit=0.3)
    a['tail'] = keyed(mob, 'tail', rest, mix(curl(9), P(body=(0, -16, 0), neck0=(0, 16, 0)), 1.0),
                      mix(curl(-13), P(body=(0, 32, 0), neck0=(0, -26, 0)), 1.0), hit=0.25)

    def rush_shake(t):
        ph, k = phase(t, mob, 'rush')
        return wave(Pose(), t, 0.45, 15.0) if ph == 'act' else P()
    a['rush'] = keyed(mob, 'rush', rest, mix(curl(5), P(neck0=(12, 0, 0), neck1=(10, 0, 0), neck2=(-6, 0, 0), head=(-10, 0, 0), body_p=(0, 0, 3)), 1.0),
                      P(neck0=(30, 0, 0), neck1=(14, 0, 0), neck2=(-10, 0, 0), neck3=(-16, 0, 0), head=(-6, 0, 0), jaw=(16, 0, 0)), hit=0.15, shake=rush_shake)

    def coil_shake(t):
        ph, k = phase(t, mob, 'coil')
        if ph == 'wind': return rattle(t, 14)
        if ph == 'act':
            sq = sm(max(0.0, (k - 0.75) / 0.25))                # 終わりに締める
            return mix(rattle(t, 8), curl(8 * sq), 1.0)
        return P()
    a['coil'] = keyed(mob, 'coil', rest, P(neck0=(-16, 0, 0), neck1=(-10, 0, 0), head=(-8, 0, 0), tail8=(-20, 0, 0), tail9=(-25, 0, 0)),
                      mix(curl(22), P(body=(0, 24, 0), neck0=(0, 22, 0), neck1=(0, 10, 0), head=(0, 16, 0), jaw=(12, 0, 0)), 1.0), hit=0.2, shake=coil_shake)
    a['scatter'] = keyed(mob, 'scatter', rest, P(tail5=(-8, 0, 0), tail6=(-14, 0, 0), tail7=(-16, 0, 0), tail8=(-18, 0, 0), tail9=(-18, 0, 0), neck0=(-6, 0, 0)),
                         P(tail5=(6, 24, 0), tail6=(10, 20, 0), tail7=(10, 18, 0), tail8=(8, 14, 0), tail9=(6, 10, 0), body=(0, -10, 0)), hit=0.3,
                         shake=lambda t: rattle(t, 12))
    a['toll'] = keyed(mob, 'toll', rest, P(neck0=(-24, 0, 0), neck1=(-14, 0, 0), head=(-16, 0, 0), jaw=(18, 0, 0), collar_s=1.5),
                      P(neck0=(-28, 0, 0), neck1=(-16, 0, 0), head=(-22, 0, 0), jaw=(42, 0, 0), collar_s=1.8), hit=0.2,
                      shake=lambda t: mix(P(head=(0, 0, 4 * S(t, 0.12)), collar=(0, 0, 3 * S(t, 0.09))), rattle(t, 12), 1.0))
    guard = mix(curl(24), P(body=(0, 16, 0), neck0=(28, 0, 0), neck1=(20, 0, 0), neck2=(-4, 0, 0), head=(12, 0, 0)), 1.0)
    a['guard'] = keyed(mob, 'guard', rest, guard, guard)

    def breath_shake(t):
        ph, k = phase(t, mob, 'breath')
        return P(head=(0, 16 * math.sin(2 * math.pi * k * 1.5), 0), neck3=(0, 8 * math.sin(2 * math.pi * k * 1.5), 0)) if ph == 'act' else P()
    a['breath'] = keyed(mob, 'breath', rest, P(neck0=(-20, 0, 0), neck1=(-8, 0, 0), head=(-20, 0, 0), jaw=(10, 0, 0)),
                        P(neck0=(16, 0, 0), neck2=(10, 0, 0), head=(10, 0, 0), jaw=(46, 0, 0)), hit=0.2, shake=breath_shake)
    a['souls'] = keyed(mob, 'souls', rest, P(neck0=(-34, 0, 0), neck1=(-20, 0, 0), head=(-18, 0, 0), body=(-12, 0, 0), body_p=(0, -2, 0), jaw=(28, 0, 0)),
                       P(neck0=(-36, 0, 0), neck1=(-22, 0, 0), head=(-26, 0, 0), body=(-14, 0, 0), body_p=(0, -2, 0), jaw=(52, 0, 0)), hit=0.25,
                       shake=lambda t: P(head=(0, 0, 3 * S(t, 0.15))))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(neck0=(-30, 0, 0), neck1=(-14, 0, 0), head=(-26, 0, 0), jaw=(52, 0, 0), collar_s=1.7), hit=0.25,
                      shake=lambda t: rattle(t, 12))

    def phase2(t):
        p = Pose()
        for nm in ['coins_body', 'coins_side_l', 'coins_side_r'] + ['coins_n%d_s' % i for i in range(SERPENT_NECK)] + ['coins_t%d_s' % i for i in range(N)]:
            p.s(nm, 0.01)
        p.r('rib_l', z=-22 + 3 * S(t, 2.0)).r('rib_r', z=22 - 3 * S(t, 2.0))
        p.s('soul', 1.15 + 0.15 * S(t, 1.0))
        return p
    a['phase2'] = sample(4.0, phase2, step=0.1)

    def hold(pose, k):
        pose.r('neck0', x=10 * k).r('head', x=-8 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.r('neck0', x=30 * c).r('neck1', x=18 * c).r('neck2', x=-8 * c).r('neck3', x=-22 * c).r('head', x=-6 * c)
        pose.r('jaw', x=18 * dead)
        for i in range(N): pose.r('tail%d' % i, y=3 * c * (1 if i % 2 else -1))
        return pose

    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', FL, FS, 0.0)], {}, {}


# ================================================================== カルム荒野(P4。Lv20〜30)
# 雑魚 6 = 砂泳ぎ・塩晶蠍・硬貨豺・盗賊・渇きの霊・器の番人、精鋭 2 = 盗賊頭・塩晶の大蠍(依頼者の決定 2026-11-14: 案 A「渇きと硬貨」)。
# 見た目のファンタジー(依頼者の指示): 体の一部を、荒野の筋(願いを吸い尽くされた砂・硬貨の紋 = 願いの器・塩・雷で溶けた砂のガラス)の物に置き換える。
# 調べたこと(2026-11 に Web で調査。形・名前・絵は写さず考え方だけ借りる):
# - 蠍: 武器が 2 つ(前の鋏 = 触肢、後ろの毒針 = 尾節)。尾(後腹部)は 5 節 + 尾節で、背の上へ弧を描いて前・横・後ろへ素早く刺す。
#   体は頭胸部・前腹部(幅広、背板)・後腹部(細い尾)。威嚇は尾を上げて鋏を前へ出す。脚は 4 対で素早く走る。
#   → 塩晶蠍・塩晶の大蠍(尾の節が塩の結晶。毒針は光る結晶)。MH のゲネル・セルタス: 尾を高く掲げて突く・大きく振り回す・腰を振る。
# - 砂を泳ぐ魚竜(MH のガレオス・ドスガレオス): 砂に潜って泳ぎ、跳び出して噛む。頭を上げて砂を吐く。背びれで切る。目はほぼ見えず音で狩る。
#   → 砂泳ぎ(背びれが雷で溶けた砂のガラス = 閃電岩の刃。ひびが光る)。潜って足元へ突き上がる・噛む・砂を吐く。
# - ジャッカル(キンイロジャッカル): つがいと手伝いの家族で狩り、二頭だと一頭の 3 倍よく捕る。動きはそろっている。狐より脚が長く足先は細い。
#   遠吠えで仲間を呼ぶ。獲物は穴に埋める。→ 硬貨豺(背に古いヴェル硬貨が鱗のように生える。遺跡の硬貨を埋めて集めるうちに体へ食い込んだ)。
#   MH のジャギィ: 群れで囲み、回り込んで跳びかかる。
# - 盗賊・盗賊頭: 遺跡の鋳型と古い硬貨を掘り出して売る一団。胸に器の欠片を埋め込み、欠片が金に光る(第2章の筋)。
# - 渇きの霊: 吸い尽くされた願いの残り。砂の渦の中を割れた器の欠片と硬貨が回る(迷い火の考え方: 浮く体、撃つ・弾ける)。
# - 器の番人: 遺跡(願いを集めた大祭殿)を守る砂岩の人形。頭が器で、中に願いの火(若木の番兵の重い体の考え方)。


def _parts(m):
    out = {}
    def find(p):
        out[p.name] = p
        for c in p.children: find(c)
    find(m.root)
    return out


def sand_swimmer():
    """砂泳ぎ。平たい魚と蜥蜴の間の体: 菱形の頭と長い鼻面、低い胴、太い尾と縦の尾びれ、小さな胸びれ。
    背びれは雷で溶けた砂のガラスの刃が並び、ひびが橙に光る。目は小さく濁る(砂の中で音で狩る)。"""
    m = Model()
    SKIN, BELLY, DARK, GLASS, CRACK, EYE, TOOTH = range(7)
    mats = {SKIN: ('hide', (170, 142, 96)), BELLY: ('hide', (222, 204, 160)), DARK: ('hide', (118, 92, 60)), GLASS: ('bone', (176, 214, 206)),
            CRACK: ('glow', (255, 168, 70)), EYE: ('flat', (90, 84, 70)), TOOTH: ('bone', (236, 228, 206))}
    body = m.part(m.root, (0, 21.0, 0), name='body')
    m.box(body, SKIN, -3, -2.5, -6, 6, 5, 12)
    head = m.part(body, (0, -0.5, -6), name='head')
    m.box(head, SKIN, -2.5, -2, -5, 5, 4, 5)
    m.box(head, SKIN, -1.5, -1.2, -9, 3, 2, 4)                       # 長い鼻面
    jaw = m.part(head, (0, 1.0, -4.5), name='jaw')
    m.box(jaw, BELLY, -1.5, 0, -4.5, 3, 1, 5)
    t1 = m.part(body, (0, 0, 6), name='tail1')
    m.box(t1, SKIN, -2.5, -2, 0, 5, 4, 7)
    t2 = m.part(t1, (0, 0, 7), name='tail2')
    m.box(t2, SKIN, -1.5, -1.5, 0, 3, 3, 7)
    tf = m.part(t2, (0, 0, 7), name='tail_fin')
    m.box(tf, DARK, -0.5, -3.5, 0, 1, 7, 4)
    dorsal = m.part(body, (0, -2.5, 0), name='dorsal')
    for (z, h) in ((-5, 4), (-2.5, 7), (0.5, 8), (3.5, 6)):
        m.box(dorsal, GLASS, -0.5, -h, z, 1, h, 2)
    m.box(t1, GLASS, -0.5, -6, 1.5, 1, 4, 2)
    m.box(t1, GLASS, -0.5, -5, 4.5, 1, 3, 2)
    fins = {}
    for s, sx in (('l', 1), ('r', -1)):
        f = m.part(body, (sx * 3.0, 1.8, -3.0), (0, 0, -sx * rad(15)), name='fin_' + s)
        m.box(f, DARK, 0 if sx > 0 else -4, -0.5, -1.5, 4, 1, 3)
        fins[s] = f
        h = m.part(body, (sx * 2.6, 1.8, 4.0), (0, 0, -sx * rad(10)), name='hfin_' + s)
        m.box(h, DARK, 0 if sx > 0 else -3, -0.5, -1, 3, 1, 2)
    decals = [(EYE, head, -2.7, -1.2, -3.8, 0.4, 1, 1), (EYE, head, 2.3, -1.2, -3.8, 0.4, 1, 1),
              (BELLY, body, -3, 2.3, -6, 6, 0.4, 12), (BELLY, t1, -2.5, 1.8, 0, 5, 0.4, 7),
              (DARK, body, -1, -2.7, -6, 2, 0.4, 12), (DARK, head, -1, -2.2, -5, 2, 0.4, 5),
              (TOOTH, jaw, -1.5, -0.2, -4.6, 0.4, 0.6, 3), (TOOTH, jaw, 1.1, -0.2, -4.6, 0.4, 0.6, 3), (TOOTH, head, -1.5, 0.6, -9.2, 3, 0.4, 0.4),
              (CRACK, dorsal, -0.7, -6, -2.3, 0.4, 4, 0.4), (CRACK, dorsal, -0.7, -7, 0.8, 0.4, 5, 0.4), (CRACK, dorsal, 0.3, -5, 3.8, 0.4, 3, 0.4),
              (CRACK, dorsal, 0.3, -3, -4.6, 0.4, 2, 0.4), (CRACK, t1, -0.7, -5, 2, 0.4, 3, 0.4),
              (DARK, body, -3.2, -1, -4, 0.4, 1, 2), (DARK, body, 2.8, -1, -1, 0.4, 1, 2), (DARK, body, -3.2, 0, 2, 0.4, 1, 2)]
    return m, mats, 6.0, decals


def sand_swimmer_anims():
    """砂泳ぎの動き。足で歩かず、体を左右にくねらせて砂の上を泳ぐ(頭・胴・尾が少しずつ遅れる波)。胸びれで砂を掻く。
    潜り: 頭から砂へ突っ込み、背びれだけ出して進み、相手の足元で跳び出す。"""
    mob = 'sand_swimmer'
    FL, FS = 0.8, 24.0      # 1.5 ブロック/秒

    def wave(pose, t, L, a=1.0):
        pose.r('body', y=8 * a * S(t, L)).r('head', y=-6 * a * S(t, L, ph=0.1)).r('tail1', y=-14 * a * S(t, L, ph=0.2)).r('tail2', y=-18 * a * S(t, L, ph=0.35))
        pose.r('tail_fin', y=-16 * a * S(t, L, ph=0.5))
        pose.r('fin_l', x=25 * a * S(t, L), z=-10 * a * S(t, L, ph=0.25)).r('fin_r', x=-25 * a * S(t, L), z=10 * a * S(t, L, ph=0.25))
        return pose

    def idle(t):
        pose = Pose().p('body', y=0.2 * S(t, 2.0)).r('jaw', x=4 * max(0.0, S(t, 3.0)))
        return wave(pose, t, 3.0, 0.3)

    def walk(t):
        return wave(Pose().p('body', y=0.3 * abs(S(t, FL))), t, FL, 1.0)

    def bite(t):
        ph, k = phase(t, mob, 'bite')
        if ph == 'wind': c, f = sm(k), 0.0
        elif ph == 'act': c, f = 1 - sm(k), sm(k)
        else: c, f = 0.0, 1 - sm(k)
        pose = Pose().p('body', z=1.5 * c - 4.0 * f, y=0.6 * c).r('body', x=-10 * c + 6 * f).r('head', x=-20 * c + 10 * f).r('jaw', x=40 * c - 30 * f)
        return wave(pose, t, 0.5, 0.2)

    def dive(t):
        ph, k = phase(t, mob, 'dive')
        if ph == 'wind':
            c = sm(k)
            pose = Pose().p('body', y=2.0 * sm(min(1, k * 2)) - 9.0 * sm(max(0, k * 2 - 1))).r('body', x=-25 * sm(min(1, k * 2)) + 45 * sm(max(0, k * 2 - 1)))
            return wave(pose, t, 0.4, 0.5 * c)
        if ph == 'act':
            pose = Pose().p('body', y=-9.0)
            return wave(pose, t, 0.3, 1.2)
        c = sm(k)
        pose = Pose().p('body', y=-9.0 + 9.0 * sm(min(1, k * 2)) + 2.0 * math.sin(math.pi * min(1, k * 2))).r('body', x=-30 * (1 - c)).r('jaw', x=30 * (1 - c))
        return wave(pose, t, 0.5, 0.4)

    def spit(t):
        ph, k = phase(t, mob, 'spit')
        if ph == 'wind': c, f = sm(k), 0.0
        elif ph == 'act': c, f = 1 - sm(k), sm(k)
        else: c, f = 0.0, 1 - sm(k)
        pose = Pose().r('body', x=-14 * c - 4 * f).r('head', x=-30 * c + 12 * f).r('jaw', x=20 * c + 30 * f).s('head', 1 + 0.12 * c)
        return wave(pose, t, 0.6, 0.2)

    def hold(pose, k):
        pose.p('body', y=-0.5 * k).r('fin_l', z=20 * k).r('fin_r', z=-20 * k).r('jaw', x=20 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.r('body', z=70 * c + 15 * dead).p('body', y=-1.0 * c).r('tail1', y=20 * c).r('jaw', x=30 * c)
        return pose

    a = {'idle': sample(3.0, idle), 'walk': sample(FL, walk, step=FL / 24)}
    for mv, fn in (('bite', bite), ('dive', dive), ('spit', spit)): a[mv] = sample(length(mob, mv), fn, loop=False)
    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', FL, FS, 0.0)], {}, {}


# ================================================================== ノクト湿地(P4)の敵
# 依頼者の決定 2026-11-14: 案 A「沼の獣と弔いの亡者」。願いの裏返し 8 つ → 敵 8 種。コンセプト: 渡し賃の硬貨で願いを王へ預けた死者の、持ち主の居ない願いが
# 澱になって湿地に沈み、湿地の生き物と死者の体を借りて歪んだ。どの敵も「体の一部が弔いの道具・硬貨・灯・糸に置き換わった」姿にする。
# 光る所は発光の絵(目・灯り・硬貨)。技の時刻は MOVES(上)。動きは keyed(静止の姿への差分)。

def _pack(mob, idle_len, idle, WL, WS, walk, moves, hold, collapse, extra=None):
    """ノクトの敵の動きの組み立て。walk は歩き(足の滑りの検査は付けない: 逆運動学を使わない動きなので)。moves: 技名 → 標本化した動き。"""
    a = {'idle': sample(idle_len, idle), 'walk': sample(WL, walk, step=WL / 24)}
    for mv in MOVES[mob]:
        a[mv] = moves[mv]
    a.update(reactions(hold=hold, collapse=collapse))
    if extra: a.update(extra)
    return a, [gait_entry('walk', WL, WS, 0.0)], {}, {}


# ------------------------------------------------------------------ 棺の亀(閉じ込める)
def coffin_turtle():
    """棺の亀。調べた事(2026-11 に Web で調査): 亀 = 腹甲と背甲が肋骨と一体になった甲羅、首を引っ込める(曲頸 / 潜頸)、短く太い脚と爪、
    角質のくちばし、陸ではゆっくり歩く。モンハンの近いモンスター = ボルボロス・ダイミョウザザミ系の「硬い殻と、殻を打ち付ける技」の考え方。
    形・名前・絵は写さず、考え方だけ借りる(硬い背・重い打ち付け・隙)。
    コンセプト(願い「守護」の裏返し = 閉じ込める。弔いの棺): 甲羅が弔いの棺の蓋に置き換わった。蓋の縁に錆びた釘、鎖が垂れ、蓋の割れ目と鍵穴から
    閉じ込められた魂の灯り(発光)。頭は骸骨の面をかぶる。蓋に苔。骨: body > shell(> chain_l/chain_r)・neck > head > jaw・leg_*・tail。"""
    m = Model()
    SKIN, DARK, LID, LID_D, RUST, MOSS, EYE, GLOW, BONE, CHAIN = range(10)
    mats = {SKIN: ('hide', (92, 108, 78)), DARK: ('hide', (54, 66, 50)), LID: ('wood', (96, 74, 56)), LID_D: ('wood', (62, 46, 36)),
            RUST: ('iron', (150, 92, 54)), MOSS: ('moss', (80, 124, 60)), EYE: ('eye', (255, 190, 70)), GLOW: ('glow', (255, 178, 70)),
            BONE: ('bone', (226, 214, 184)), CHAIN: ('chain', (116, 114, 108))}
    body = m.part(m.root, (0, 15, 0), name='body')
    m.box(body, SKIN, -6, -2, -9, 12, 5, 18)
    m.box(body, DARK, -5, 2, -8, 10, 1, 16)
    for name, x, z in (('leg_fl', 1, -1), ('leg_fr', -1, -1), ('leg_hl', 1, 1), ('leg_hr', -1, 1)):
        g = m.part(body, (x * 6.5, 2, z * 6), name=name)
        m.box(g, SKIN, -2.2, 0, -2.2, 4.4, 5.5, 4.4)
        m.box(g, DARK, -2.6, 5.5, -3.2, 5.2, 1.5, 5.8)
        for cx in (-1.8, 0.2):
            m.box(g, BONE, cx, 5.8, -3.8, 1.2, 1.1, 0.8)
    shell = m.part(body, (0, -2, 0), name='shell')
    m.box(shell, LID, -8, -3, -11, 16, 3, 12)                                   # 棺の蓋: 肩の側(前)は幅広、足の側(後ろ)は狭い
    m.box(shell, LID, -5.5, -3, 1, 11, 3, 10)
    m.box(shell, LID_D, -8.5, -1.2, -11.5, 17, 1.2, 13)
    m.box(shell, LID_D, -6, -1.2, 0.5, 12, 1.2, 11.5)
    m.box(shell, LID, -6, -5.6, -10, 12, 2.6, 10.5)
    m.box(shell, LID, -4, -5.6, 1, 8, 2.6, 9)
    m.box(shell, LID_D, -3.6, -7.8, -9, 7.2, 2.2, 8.5)
    m.box(shell, LID_D, -2.6, -7.8, 1, 5.2, 2.2, 7)
    m.box(shell, BONE, -0.8, -8.2, -8.5, 1.6, 0.5, 15)                           # 蓋の上の十字
    m.box(shell, BONE, -3.2, -8.2, -5.5, 6.4, 0.5, 1.6)
    for (nx, nz, ny) in ((-8, -10, -1.8), (7, -10, -1.8), (-8, -3, -1.8), (7, -3, -1.8), (-5.5, 4, -1.8), (4.5, 4, -1.8), (-5.5, 9, -1.8), (4.5, 9, -1.8)):
        m.box(shell, RUST, nx, ny, nz, 1.4, 1.4, 1.4)                            # 縁の錆びた釘
    for (mx, mz, mw, md) in ((-5, -8, 3.5, 3), (2, -4, 3, 3.5), (-2, 3, 3, 3), (1, 7, 2.5, 2.5)):
        m.box(shell, MOSS, mx, -8.0 if abs(mx) < 3 else -6.0, mz, mw, 0.7, md)    # 蓋の苔
    for sx, nm in ((1, 'chain_l'), (-1, 'chain_r')):                              # 縁から垂れる鎖(錠前の先が地面近く)
        ch = m.part(shell, (sx * 8.4, -0.8, -3), name=nm)
        m.box(ch, CHAIN, -0.5, 0, -0.5, 1, 6.5, 1)
        m.box(ch, RUST, -1.1, 6, -1.1, 2.2, 2.0, 2.2)
    tail = m.part(body, (0, 0, 9), name='tail')
    m.box(tail, SKIN, -1.5, -1, 0, 3, 2.5, 6)
    neck = m.part(body, (0, -0.5, -9), name='neck')
    m.box(neck, SKIN, -2.6, -2.6, -5, 5.2, 5.2, 6)
    m.box(neck, DARK, -2.2, 0.6, -5, 4.4, 1.6, 6)
    head = m.part(neck, (0, 0, -5), name='head')
    m.box(head, SKIN, -3.2, -3, -5.5, 6.4, 5.4, 6.5)
    m.box(head, BONE, -3.5, -3.8, -4.5, 7, 1.4, 5)                                # 骸骨の面(額)
    m.box(head, BONE, -2.3, -0.2, -8, 4.6, 1.6, 2.6)                              # くちばしの上
    m.box(head, BONE, -1.6, 0.4, -8.6, 1, 1.2, 0.8)
    jaw = m.part(head, (0, 1.6, -5), name='jaw')
    m.box(jaw, DARK, -2.4, 0, -4.8, 4.8, 1.4, 5)
    m.box(jaw, BONE, -1.7, -0.9, -5.0, 3.4, 1.0, 0.8)
    decals = [(EYE, head, -2.9, -1.8, -5.7, 1.2, 1.4, 0.4), (EYE, head, 1.7, -1.8, -5.7, 1.2, 1.4, 0.4),
              (GLOW, shell, -6.3, -4.2, -9.5, 0.5, 2.4, 0.4), (GLOW, shell, 5.8, -4.2, -9.5, 0.5, 2.4, 0.4),    # 蓋の割れ目の灯り
              (GLOW, shell, -0.6, -7.0, -10.4, 1.2, 2.2, 0.4),                                                   # 鍵穴
              (GLOW, shell, -4.9, -5.6, -3.2, 3, 0.4, 0.5), (GLOW, shell, 2.5, -5.6, 3.2, 2.5, 0.4, 0.5),
              (BONE, head, -2.5, -0.5, -5.8, 5, 0.4, 0.4)]
    return m, mats, 14.0, decals


def coffin_turtle_anims():
    """棺の亀の動き。短い脚で重く歩く(対角の脚が同時に動き、甲羅がゆっくり左右に揺れる)。
    噛みつき = 首を引いて前へ伸ばす。蓋落とし = 脚を縮めて甲羅を持ち上げ、叩きつける。檻 = 首と脚を縮めて蓋を閉じ、鎖を振る。"""
    mob = 'coffin_turtle'

    def idle(t):
        br = S(t, 3.6)
        p = Pose().p('body', y=0.2 * br).r('neck', x=3 * br).r('head', x=-3 * br).r('jaw', x=3 + 2 * S(t, 7.2))
        return p.r('chain_l', z=4 * S(t, 2.4)).r('chain_r', z=-4 * S(t, 2.4, ph=0.3)).r('tail', y=6 * S(t, 4.8))

    WL, WS = 1.2, 12.0

    def walk(t):
        a = 24 * S(t, WL)
        p = Pose().r('leg_fl', x=a).r('leg_hr', x=a).r('leg_fr', x=-a).r('leg_hl', x=-a)
        p.p('body', y=-0.5 * abs(S(t, WL))).r('shell', z=2.5 * S(t, WL)).r('body', y=3 * S(t, WL))
        p.r('neck', x=-4 + 3 * S(t, WL, 2)).r('head', x=3 * S(t, WL, 2)).r('tail', y=10 * S(t, WL))
        return p.r('chain_l', z=6 * S(t, WL, 2)).r('chain_r', z=-6 * S(t, WL, 2))

    rest = Pose()
    moves = {
        'bite': keyed(mob, 'bite', rest, P(neck=(-14, 0, 0), head=(-8, 0, 0), jaw=(30, 0, 0), neck_p=(0, 0, 3), body_p=(0, 0, 1)),
                      P(neck=(18, 0, 0), head=(10, 0, 0), jaw=(-6, 0, 0), neck_p=(0, 0, -4), body_p=(0, 0, -3)), hit=0.3),
        'lid': keyed(mob, 'lid', rest, P(shell_p=(0, -5, 0), shell=(-14, 0, 0), neck=(-10, 0, 0), leg_fl=(14, 0, 0), leg_fr=(14, 0, 0), leg_hl=(-10, 0, 0), leg_hr=(-10, 0, 0),
                                         body_p=(0, -1.5, 0), chain_l=(0, 0, 30), chain_r=(0, 0, -30)),
                     P(shell_p=(0, 1.2, 0), shell=(10, 0, 0), body_p=(0, 2.0, 0), neck=(10, 0, 0), chain_l=(0, 0, -10), chain_r=(0, 0, 10)), hit=0.25),
        'cage': keyed(mob, 'cage', rest, P(neck_p=(0, 0, 4), neck=(-20, 0, 0), head=(-14, 0, 0), jaw=(10, 0, 0), shell=(-8, 0, 0), chain_l=(0, 0, 50), chain_r=(0, 0, -50), body_p=(0, -0.8, 0)),
                      P(neck_p=(0, 0, 5), shell=(6, 0, 0), chain_l=(0, 0, -30), chain_r=(0, 0, 30), body_p=(0, 1.0, 0), neck=(-6, 0, 0)), hit=0.3,
                      shake=lambda t: P(chain_l=(0, 0, 16 * S(t, 0.25)), chain_r=(0, 0, -16 * S(t, 0.25)))),
    }

    def hold(pose, k):
        pose.r('neck', x=-12 * k).p('neck', z=3 * k).r('head', x=-6 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=2.2 * c).r('leg_fl', z=-24 * c).r('leg_fr', z=24 * c).r('leg_hl', z=-20 * c).r('leg_hr', z=20 * c)
        pose.r('neck', x=22 * c).p('neck', y=1.2 * c).r('head', x=14 * c + 14 * dead).r('jaw', x=16 * dead).r('shell', x=-6 * c)
        return pose

    return _pack(mob, 7.2, idle, WL, WS, walk, moves, hold, collapse)


# ------------------------------------------------------------------ 灯り鷺(さまよう)
def heron():
    """灯り鷺(依頼者の指示 2026-11-14: 形と歩きを作り直し)。
    調べた事(2026-11 に Web で調査):
    - モチーフの実物 = 鷺(アオサギ)。長い脚と S 字に曲がる長い首、槍のような嘴。目の上から後頭部へ黒い筋が走り、後頭部から黒い冠羽が 2 本垂れる。
      胸に長い飾り羽が垂れる。翼をたたむと初列風切(黒)が尾の上まで届く。脚の途中で後ろへ曲がる関節は踵(かかと)で、指は前 3 本・後ろ 1 本。
      餌を探す時はゆっくり忍び足で歩き(walk slowly)、首を縮めた S 字から一気に突く。歩く鳥の多くは首振り(頭が止まる相と前へ突き出す相)をし、
      鷺も歩きの 1 周期に 2 回首を振る(片足の接地ごとに 1 回)。
    - モンハンの近いモンスター = ホロロホルル(夜鳥。鱗粉で相手を混乱させる)。考え方だけ借りる: 光と粉で惑わせる・惑わせた後に突く。形・名前・絵は写さない。
    コンセプト(願い「自由」の裏返し = さまよう。霧の中で旅人を沼へ誘う迷い火): 額の骨から細い提灯の竿が前へ伸び、嘴の前に灯り(発光)が下がる。
    背の飾り羽は枯れた葦に置き換わり、翼の縁は溶けた蝋が垂れて固まった破れ布になる。胸の飾り羽の先にも蝋の雫が光る。
    骨: body > torso(> neck0 > neck1 > neck2 > head(> lure > lure2 > lamp・plume)、arm_l/arm_r(たたんだ翼)、tail)、thigh/shin/foot_*(踵が後ろへ曲がる)。"""
    m = Model()
    FEATHER, FEATHER_D, REED, BEAK, EYE, LAMP, FRAME, SKIN, WAX, BLACK, WHITE, CLAW = range(12)
    mats = {FEATHER: ('cloth', (176, 186, 192)), FEATHER_D: ('cloth', (104, 116, 130)), REED: ('moss', (134, 128, 76)), BEAK: ('horn', (222, 182, 74)),
            EYE: ('eye', (255, 226, 120)), LAMP: ('glow', (255, 226, 132)), FRAME: ('iron', (64, 58, 54)), SKIN: ('hide', (164, 150, 104)),
            WAX: ('glow', (250, 236, 190)), BLACK: ('cloth', (36, 38, 46)), WHITE: ('cloth', (226, 230, 228)), CLAW: ('bone', (60, 54, 46))}
    body = m.part(m.root, (0, 7.0, 0), name='body')
    torso = m.part(body, (0, 0, 0), (rad(-6), 0, 0), name='torso')
    m.box(torso, FEATHER, -3.5, -3.6, -5.5, 7, 6.2, 11)                         # 胴
    m.box(torso, WHITE, -3.0, 1.8, -5.2, 6, 1.2, 8)                             # 腹
    m.box(torso, FEATHER, -3.0, -4.4, -6.5, 6, 3.4, 3.0)                        # 胸の張り
    for k_, (px, ln) in enumerate(((-1.8, 6.5), (-0.4, 8.0), (1.0, 7.0), (2.2, 5.5))):   # 胸の飾り羽(先に蝋の雫)
        m.box(torso, WHITE, px - 0.5, -1.2, -7.0 - 0.2 * k_, 1.0, ln, 0.8)
        m.box(torso, WAX, px - 0.5, -1.2 + ln, -7.0 - 0.2 * k_, 1.0, 0.9, 0.8)
    for k_, (rx, rz, rl, ra) in enumerate(((-2.0, -2.5, 8, -8), (-0.6, -0.5, 10, 4), (0.8, 1.5, 9, -4), (2.0, 3.0, 7, 10), (-1.2, 3.5, 6, -14), (0.2, 5.0, 8, 12))):
        rd = m.part(torso, (rx, -3.6, rz), (rad(30 + 4 * k_), 0, rad(ra)), name=None)   # 背の枯れ葦(蓑毛の代わり)
        m.box(rd, REED, -0.45, -rl, -0.45, 0.9, rl, 0.9)
        m.box(rd, FEATHER_D, -0.7, -rl - 1.6, -0.5, 1.4, 1.8, 1.0)               # 穂
    tail = m.part(torso, (0, -1.6, 5.5), (rad(24), 0, 0), name='tail')
    for tx, ln in ((-2.2, 5.5), (-0.7, 7), (0.8, 7), (2.3, 5.5)):
        m.box(tail, FEATHER_D, tx - 0.7, -0.5, 0, 1.4, 1, ln)
    for s, sx in (('l', 1), ('r', -1)):                                          # たたんだ翼: 体の脇に沿って後ろへ、先は黒い風切が尾の上まで
        a = m.part(torso, (sx * 3.6, -3.0, -3.5), name='arm_' + s)
        x0 = 0 if sx > 0 else -1.2
        m.box(a, FEATHER, x0, 0, 0, 1.2, 5.2, 8.5)                               # 雨覆
        m.box(a, FEATHER_D, x0, 1.6, 3.0, 1.2, 4.2, 7.5)                         # 次列
        m.box(a, BLACK, x0 + (0.2 if sx > 0 else -0.2), 0.8, 7.5, 1.0, 3.0, 7.0) # 初列(黒)
        for wz, wl in ((1.5, 2.6), (4.2, 3.4), (7.0, 2.2), (9.6, 3.0)):          # 縁から垂れて固まった蝋
            m.box(a, WAX, x0 + (0.1 if sx > 0 else -0.1), 5.2 if wz < 3 else 5.6, wz, 1.0, wl, 0.9)
    # 脚: 腿(羽毛) > 脛(裸) > 足。踵は後ろへ曲がる(休めの角度: 腿 20°後ろ、脛 16°前、足は平ら)
    for s, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 2.2, 1.6, 1.0), (rad(20), 0, 0), name='thigh_' + s)
        m.box(th, FEATHER_D, -1.4, -0.6, -1.4, 2.8, 4.2, 2.8)
        m.box(th, SKIN, -0.7, 3.6, -0.7, 1.4, 2.6, 1.4)
        sh = m.part(th, (0, 6.0, 0), (rad(-36), 0, 0), name='shin_' + s)
        m.box(sh, SKIN, -0.7, 0, -0.7, 1.4, 10.0, 1.4)
        m.box(sh, SKIN, -0.9, -0.3, -0.9, 1.8, 1.2, 1.8)                         # 踵の節
        ft = m.part(sh, (0, 10.0, 0), (rad(16), 0, 0), name='foot_' + s)
        m.box(ft, SKIN, -0.8, -0.2, -4.6, 1.6, 0.8, 5.0)                         # 中指
        m.box(ft, SKIN, -2.6, -0.2, -3.4, 2.0, 0.8, 0.9)                         # 外指・内指
        m.box(ft, SKIN, 0.6, -0.2, -3.4, 2.0, 0.8, 0.9)
        m.box(ft, SKIN, -0.5, -0.2, 0.2, 1.0, 0.8, 2.2)                          # 後ろ指
        m.box(ft, CLAW, -0.5, 0.0, -5.2, 1.0, 0.6, 0.8)
    n0 = m.part(torso, (0, -3.0, -5.5), (rad(-35), 0, 0), name='neck0')
    m.box(n0, FEATHER, -1.7, -6, -1.7, 3.4, 6.5, 3.4)
    m.box(n0, WHITE, -0.6, -6, -1.9, 1.2, 6.2, 0.4)                               # 喉の白い筋
    n1 = m.part(n0, (0, -6, 0), (rad(62), 0, 0), name='neck1')
    m.box(n1, FEATHER, -1.4, -6, -1.4, 2.8, 6.5, 2.8)
    m.box(n1, BLACK, -0.4, -6, -1.6, 0.8, 6.2, 0.4)                               # 首の前の黒い斑の列
    n2 = m.part(n1, (0, -6, 0), (rad(-34), 0, 0), name='neck2')
    m.box(n2, WHITE, -1.2, -5, -1.2, 2.4, 5.5, 2.4)
    head = m.part(n2, (0, -5, 0), (rad(62), 0, 0), name='head')
    m.box(head, WHITE, -1.7, -1.7, -3.2, 3.4, 3.4, 4.8)
    m.box(head, BEAK, -0.9, -0.7, -13, 1.8, 1.5, 10)
    m.box(head, BEAK, -0.7, 0.8, -12, 1.4, 0.8, 8)
    m.box(head, BLACK, -1.8, -1.9, -1.8, 3.6, 0.8, 3.6)                           # 目の上から後頭部への黒い筋
    plume = m.part(head, (0, -1.4, 1.4), (rad(-62), 0, 0), name='plume')            # 後頭部から垂れる黒い冠羽 2 本
    m.box(plume, BLACK, -0.9, -0.4, 0, 0.7, 0.7, 7)
    m.box(plume, BLACK, 0.2, -0.4, 0, 0.7, 0.7, 5.5)
    lure = m.part(head, (0, -1.8, -1.0), (rad(-20), 0, 0), name='lure')              # 額の骨から伸びる竿
    m.box(lure, WAX, -0.4, -7, -0.4, 0.8, 7, 0.8)
    lm = m.part(lure, (0, -7, 0), (rad(70), 0, 0), name='lure2')
    m.box(lm, WAX, -0.4, -6, -0.4, 0.8, 6, 0.8)
    lamp = m.part(lm, (0, -6, 0), (rad(-100), 0, 0), name='lamp')
    m.box(lamp, FRAME, -0.3, -0.6, -0.3, 0.6, 0.8, 0.6)
    m.box(lamp, FRAME, -2.4, 0, -2.4, 4.8, 0.8, 4.8)
    m.box(lamp, FRAME, -2.4, 4.4, -2.4, 4.8, 0.8, 4.8)
    for lx, lz in ((-2.2, -2.2), (1.4, -2.2), (-2.2, 1.4), (1.4, 1.4)):
        m.box(lamp, FRAME, lx, 0.6, lz, 0.8, 3.8, 0.8)
    m.box(lamp, LAMP, -1.5, 0.8, -1.5, 3, 3.4, 3)
    m.box(lamp, WAX, -0.5, 5.2, -0.5, 1.0, 1.4, 1.0)                              # 灯りの下に垂れる蝋
    ground_biped(m, body, 0.6)
    decals = [(EYE, head, -1.75, -0.9, -2.2, 0.4, 1.0, 1.0), (EYE, head, 1.35, -0.9, -2.2, 0.4, 1.0, 1.0)]
    return m, mats, 14.0, decals


def heron_anims():
    """灯り鷺の動き(依頼者の指示 2026-11-14: 歩きを作り直し)。
    歩き = 忍び足: 足は逆運動学で地面に固定し(滑りの検査を通す)、踵が後ろへ曲がる。遊脚は指を丸めて高く引き上げ、ゆっくり前へ下ろす。
    首振り: 片足の接地ごとに 1 回(1 周期に 2 回)。頭が止まる相(首を縮めながら体だけ前へ進む)と、頭を前へ突き出す相。
    突き = 首を縮めて S 字に溜め、一気に伸ばす。惑いの灯 = 翼を広げ、首を高く上げて灯りを揺らす。飛び退き = 翼を打って後ろへ跳ぶ。"""
    mob = 'lantern_heron'
    bp = Biped(Skel(heron()[0]), heel=0.4, ball=4.0)
    for s_ in ('l', 'r'): bp.legs[s_].bend = 1                                  # 踵が後ろへ出る(鳥の脚)

    def wings(pose, open_=0.0, flap=0.0):
        return pose.r('arm_l', z=-open_ - flap, y=-0.4 * open_).r('arm_r', z=open_ + flap, y=0.4 * open_)

    def lantern(pose, t, k=1.0):
        return pose.r('lure', x=4 * k * S(t, 2.0)).r('lure2', x=6 * k * S(t, 2.0, ph=0.2)).r('lamp', z=7 * k * S(t, 2.0, ph=0.4), x=-4 * k * S(t, 2.0, ph=0.3))

    def idle(t):
        br = S(t, 3.0)
        pose = Pose().p('body', y=0.15 * br).r('torso', x=1 * br)
        bp.place(pose)
        pose.r('neck1', x=3 * br).r('neck2', x=-4 * br).r('head', x=2 * S(t, 6.0), y=10 * kp(t % 6.0, [(0, 0.0), (2.0, 0.0), (2.3, 1.0), (3.8, 1.0), (4.1, -0.6), (5.4, -0.6), (5.7, 0.0), (6.0, 0.0)]))
        lantern(pose, t)
        pose.r('plume', x=4 * S(t, 2.4)).r('tail', x=2 * br)
        return wings(pose, 2 * br)

    # 歩き: 0.9 ブロック/秒(忍び足)。周期 1.2 秒・歩幅 17.3px・接地率 0.62
    WL, WS, WD = 1.2, 17.3, 0.62
    def bob(p):
        """首振りの量(0 = 首を縮め切る、1 = 伸ばし切る)。1 周期に 2 回: 頭が止まる相 72%(体が前へ出る分だけ首が縮む)・突き出す相 28%。"""
        q = (2 * p + 0.15) % 1.0
        return 1 - q / 0.72 if q < 0.72 else sm((q - 0.72) / 0.28)

    def walk_extra(pose, p, yw):
        b = bob(p)
        # 首を縮める = neck0 を起こし neck1 を畳む。頭は水平を保つ
        pose.r('neck0', x=-10 + 16 * b).r('neck1', x=8 - 14 * b).r('neck2', x=4 - 6 * b).r('head', x=-2 + 4 * b, y=yw * 0.3)
        wings(pose, 1.5, 1.5 * math.sin(4 * math.pi * p))
        pose.r('tail', x=4 * math.cos(4 * math.pi * p)).r('plume', x=6 + 8 * b)
        lantern(pose, p * WL, 1.6)
    walk = bp.gait(WL, WS, WD, lambda p: dict(dy=-0.5 + 0.4 * math.cos(4 * math.pi * (p - WD / 2)), lean=-2),
                   lift=4.5, strike=4, toe_off=40, yaw=4, roll=2, sway=0.5, extra=walk_extra)

    rest = Pose()
    bp.place(rest)
    moves = {
        'peck': keyed(mob, 'peck', rest, P(neck0=(-16, 0, 0), neck1=(-24, 0, 0), neck2=(-18, 0, 0), head=(-10, 0, 0), body_p=(0, 0.4, 1.2)),
                      P(neck0=(26, 0, 0), neck1=(34, 0, 0), neck2=(28, 0, 0), head=(18, 0, 0), body_p=(0, 0.6, -2.4), torso=(14, 0, 0)), hit=0.25),
        'glare': keyed(mob, 'glare', rest, P(neck0=(-10, 0, 0), neck1=(-16, 0, 0), neck2=(-14, 0, 0), head=(-22, 0, 0), arm_l=(0, -20, -70), arm_r=(0, 20, 70), body_p=(0, -0.8, 0),
                                             lure=(-14, 0, 0), plume=(-20, 0, 0)),
                       P(arm_l=(0, -24, -84), arm_r=(0, 24, 84), neck1=(-8, 0, 0), head=(-14, 0, 0), body_p=(0, -1.0, 0)), hit=0.3,
                       shake=lambda t: P(lamp=(0, 0, 26 * S(t, 0.3)), arm_l=(0, 0, 6 * S(t, 0.2)), arm_r=(0, 0, -6 * S(t, 0.2)))),
        'flit': keyed(mob, 'flit', rest, P(arm_l=(0, -10, -60), arm_r=(0, 10, 60), neck0=(-10, 0, 0), torso=(-12, 0, 0), body_p=(0, 1.0, 0), shin_l=(14, 0, 0), shin_r=(14, 0, 0)),
                      P(arm_l=(0, 0, -20), arm_r=(0, 0, 20), neck0=(12, 0, 0), torso=(10, 0, 0), body_p=(0, -2.0, 0), shin_l=(-10, 0, 0), shin_r=(-10, 0, 0)), hit=0.3,
                      shake=lambda t: P(arm_l=(0, 0, -30 * S(t, 0.2)), arm_r=(0, 0, 30 * S(t, 0.2)))),
    }

    def hold(pose, k):
        pose.p('body', y=-0.6 * k)
        bp.place(pose)
        pose.r('neck0', x=-16 * k).r('neck2', x=-12 * k)

    def collapse(pose, k, dead):
        # 踵を折って腹から地面に座り込み、翼が垂れ、首が前へ落ちる
        c = sm(k)
        pose.p('body', y=-9.5 * c)
        feet = {}
        for s_ in ('l', 'r'):
            x0 = bp.ankle0[s_][0]
            feet[s_] = (bp.ankle(x0 + 1.0 * c, 0.0), 0.0)
        bp.place(pose, feet)
        pose.r('neck0', x=30 * c).r('neck1', x=20 * c).r('neck2', x=20 * c + 20 * dead).r('head', x=20 * c)
        wings(pose, 30 * c)
        return pose.r('lamp', z=20 * c).r('lure', x=-20 * c).r('plume', x=-10 * c)

    a = {'idle': sample(6.0, idle), 'walk': sample(WL, walk, step=WL / 24)}
    for mv in MOVES[mob]: a[mv] = moves[mv]
    a.update(reactions(hold=hold, collapse=collapse))
    pts = {}
    for s_ in ('l', 'r'):
        pts['heel_' + s_] = ('foot_' + s_, (0, -bp.ah, 0.4))
        pts['ball_' + s_] = ('foot_' + s_, (0, -bp.ah, -4.0))
    return a, [gait_entry('walk', WL, WS, 0.0)], {'walk': (walk, WL, WS)}, pts


# ------------------------------------------------------------------ 硬貨喰いの泥鰌(貪る)
LOACH_SEG = 4


def loach():
    """硬貨喰いの泥鰌。調べた事(2026-11 に Web で調査): どじょう = 細長く平たい円筒の体、口の周りに 5 対(10 本)のひげ、小さな目、小さな鰭、
    ぬめる皮。泥に潜り、腸でも呼吸する。泳ぐ時は体を横にうねらせる。モンハンの近いモンスター = ジンオウガの小型のようなものではなく、
    魚竜種(ガノトトス・ラギアクルス小型)の「泥や水から飛び出して噛む」考え方のみ借りる。
    コンセプト(願い「富」の裏返し = 貪る): 渡し賃の硬貨を呑み込み続けて、腹が硬貨で膨れ、皮を破って硬貨が覗く。背の鰭は硬貨の列に置き換わる。
    ひげは金の鎖。骨: body(胸)> seg1 > seg2 > seg3 > tail(> fin)、body > head(> jaw・barbel_*)・fin_l/fin_r。"""
    m = Model()
    SKIN, BELLY, GOLD, GOLD_D, FIN, EYE, MOUTH, MUD = range(8)
    mats = {SKIN: ('hide', (96, 88, 56)), BELLY: ('hide', (186, 168, 112)), GOLD: ('gold', (222, 176, 70)), GOLD_D: ('gold', (156, 118, 44)),
            FIN: ('membrane', (130, 110, 70)), EYE: ('eye', (255, 220, 100)), MOUTH: ('flesh', (130, 54, 50)), MUD: ('hide', (74, 62, 44))}
    body = m.part(m.root, (0, 18, 0), name='body')
    m.box(body, SKIN, -5.5, -4, -6, 11, 9, 12)
    m.box(body, BELLY, -4.5, 3.6, -5.5, 9, 1.4, 11)
    prev, z, w, L = body, 6, 11, 9.5
    for i in range(LOACH_SEG - 1):
        w2 = w - 1.6 * (i + 1)
        seg = m.part(prev, (0, 0, z), name='seg%d' % (i + 1))
        m.box(seg, SKIN, -w2 / 2, -w2 * 0.36, 0, w2, w2 * 0.85, L)
        m.box(seg, BELLY, -w2 / 2 + 1, w2 * 0.42 - 0.4, 0.5, w2 - 2, 1, L - 1)
        for j in range(2):                                                         # 背の硬貨の列(鰭の代わり)
            m.box(seg, GOLD if (i + j) % 2 else GOLD_D, -0.5, -w2 * 0.36 - 1.6, 0.8 + j * 4.2, 1.0, 2.4, 3.4)
        prev, z = seg, L
    tail = m.part(prev, (0, 0, z), name='tail')
    m.box(tail, SKIN, -2.2, -1.8, 0, 4.4, 3.6, 5)
    fin = m.part(tail, (0, 0, 4.5), name='fin')
    m.box(fin, FIN, -0.4, -4, 0, 0.8, 8, 4.5)
    m.box(fin, GOLD_D, -0.6, -4.2, 3.5, 1.2, 8.4, 0.8)
    for j in range(2):                                                             # 胸の背の硬貨
        m.box(body, GOLD if j else GOLD_D, -0.5, -6.2, -3.5 + j * 5, 1, 2.6, 3.6)
    for (cx, cy, cz, cw) in ((-5.9, 1.0, -2, 2.6), (5.0, 0.4, 0, 2.8), (-5.8, 2.0, 3.5, 2.4)):   # 皮を破って覗く硬貨
        m.box(body, GOLD, cx, cy, cz, 0.9, cw, cw)
        m.box(body, GOLD_D, cx + (0.5 if cx < 0 else -0.2), cy + 0.5, cz + 0.5, 0.5, cw - 1, cw - 1)
    for (cx, cy, cz) in ((-3.0, 4.6, -2.0), (0.4, 4.8, 0.5), (-1.5, 4.4, 3.0)):     # 腹から覗く硬貨
        m.box(body, GOLD, cx, cy, cz, 2.8, 0.8, 2.8)
    for s, sx in (('l', 1), ('r', -1)):
        f = m.part(body, (sx * 5.5, 3, -3), (0, sx * rad(-30), rad(sx * 30)), name='fin_' + s)
        m.box(f, FIN, -0.2 if sx > 0 else -3.8, -0.3, -2.5, 4, 0.6, 5)
    head = m.part(body, (0, 0.5, -6), name='head')
    m.box(head, SKIN, -4.5, -3.4, -7, 9, 7.2, 7)
    m.box(head, SKIN, -3.6, -2.4, -10, 7.2, 5, 3.2)
    m.box(head, MUD, -4.6, -3.6, -4, 9.2, 1.4, 4)
    jaw = m.part(head, (0, 1.6, -6.5), name='jaw')
    m.box(jaw, BELLY, -3.4, 0, -4, 6.8, 1.6, 4.5)
    m.box(jaw, MOUTH, -3, -0.8, -3.6, 6, 0.8, 3.8)
    for bx, bz, ang in ((-3.6, -9.6, -40), (3.6, -9.6, 40), (-4.4, -7.6, -62), (4.4, -7.6, 62)):    # ひげ(金の鎖)
        b = m.part(head, (bx, 0.4, bz), (rad(14), rad(ang), 0), name='barbel_%d' % (1 if bx > 0 else 0) + ('a' if bz < -8 else 'b'))
        m.box(b, GOLD_D, -0.4, -0.4, -6, 0.8, 0.8, 6)
        m.box(b, GOLD, -0.8, -0.8, -7.4, 1.6, 1.6, 1.6)
    decals = [(EYE, head, -4.1, -2.6, -6.2, 0.4, 1.4, 1.4), (EYE, head, 3.7, -2.6, -6.2, 0.4, 1.4, 1.4),
              (GOLD, head, -1.2, -3.6, -3.2, 2.4, 0.4, 2.4), (BELLY, body, -5.6, 2.2, -5.5, 0.4, 2, 11)]
    return m, mats, 10.0, decals


def loach_anims():
    """硬貨喰いの泥鰌の動き。胸から尾へ流れる横うねりで進む(尾ほど大きく振れ、頭は前を向く)。噛みつき = S 字に溜めて前へ伸ばす。
    泥吐き = 頭を持ち上げて口を開く。丸呑み = 体を縮めて溜め、大きく口を開けて跳びかかる。"""
    mob = 'coin_loach'
    segs = ['body', 'seg1', 'seg2', 'seg3', 'tail']

    def wave(p, t, L, amp, k=1.0):
        for i, nm in enumerate(segs):
            p.r(nm, y=amp * (0.4 + 0.5 * i) * math.sin(2 * math.pi * (t / L - 0.13 * i)) * k)
        p.r('head', y=-amp * 0.7 * math.sin(2 * math.pi * (t / L - 0.0)))
        p.r('fin', y=amp * 1.2 * math.sin(2 * math.pi * (t / L - 0.7)))
        return p

    def idle(t):
        p = wave(Pose(), t, 3.6, 5, 0.5)
        return p.r('jaw', x=4 + 4 * S(t, 2.4)).r('fin_l', z=6 * S(t, 1.8)).r('fin_r', z=-6 * S(t, 1.8)).r('barbel_1a', y=8 * S(t, 1.2)).r('barbel_0a', y=-8 * S(t, 1.2))

    WL = 0.9

    def walk(t):
        p = wave(Pose(), t, WL, 14)
        p.p('body', y=-0.3 * abs(S(t, WL)))
        return p.r('jaw', x=6).r('fin_l', z=14 * S(t, WL, 2)).r('fin_r', z=-14 * S(t, WL, 2))

    rest = Pose()
    moves = {
        'bite': keyed(mob, 'bite', rest, P(body=(0, 22, 0), seg1=(0, -30, 0), seg2=(0, 18, 0), head=(-6, -18, 0), jaw=(34, 0, 0)),
                      P(body=(0, -16, 0), seg1=(0, 14, 0), seg2=(0, -8, 0), head=(6, 12, 0), jaw=(-4, 0, 0), body_p=(0, 0, -3)), hit=0.3),
        'spit': keyed(mob, 'spit', rest, P(body=(-14, 0, 0), seg1=(8, 0, 0), head=(-18, 0, 0), jaw=(40, 0, 0), body_p=(0, -1, 2)),
                      P(body=(-8, 0, 0), head=(-8, 0, 0), jaw=(30, 0, 0), body_p=(0, -1, 0)), hit=0.2),
        'gulp': keyed(mob, 'gulp', rest, P(body=(0, 28, 0), seg1=(0, -34, 0), seg2=(0, 26, 0), seg3=(0, -16, 0), head=(0, -20, 0), jaw=(8, 0, 0), body_p=(0, 0.5, 2)),
                      P(body=(10, -12, 0), seg1=(0, 12, 0), head=(-8, 6, 0), jaw=(56, 0, 0), body_p=(0, -2, -4), barbel_1a=(0, 20, 0), barbel_0a=(0, -20, 0)), hit=0.3),
    }

    def hold(pose, k):
        pose.r('head', x=-8 * k).r('jaw', x=14 * k).p('body', z=2 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=2.4 * c).r('body', z=14 * c).r('seg1', y=10 * c).r('seg2', y=-14 * c).r('seg3', y=10 * c).r('tail', y=-12 * c)
        pose.r('jaw', x=20 * c + 12 * dead).r('fin_l', z=20 * c).r('fin_r', z=-20 * c)
        return pose

    return _pack(mob, 3.6, idle, WL, 22.0, walk, moves, hold, collapse)


# ------------------------------------------------------------------ 蓮の目玉蛙(覗く)
def toad():
    """蓮の目玉蛙。調べた事(2026-11 に Web で調査): 蛙 = 広く平たい頭と大きな口、頭の上に飛び出した目、背中の皮のいぼ、短い前脚と大きく折りたたんだ後ろ脚、
    長く粘る舌を一瞬で伸ばして獲物を引き寄せる、喉の袋を膨らませる、跳ぶ前に低くかがむ。モンハンの近いモンスター = ゲネポス系ではなく
    ドスジャギィ以外の小型の「舌・跳躍」ではなく、アケノシルム系の「舌で捕らえて引き寄せる」考え方のみ借りる。形・名前・絵は写さない。
    コンセプト(願い「探究」の裏返し = 覗く): 背に目玉が生えて(大小 7 つ。光る)、蓮の葉が背を覆い、葉の真ん中の蓮のつぼみの中にも目。喉の袋は
    開いた目の瞼のよう。骨: body(> lotus(> leaf・bud)・eye_a〜eye_g・throat)> head(> jaw・tongue・eye_hl/hr)・leg_fl/fr/hl/hr。"""
    m = Model()
    SKIN, BELLY, DARK, EYE, PUPIL, LEAF, LEAF_D, PETAL, MUCUS, TONGUE = range(10)
    mats = {SKIN: ('hide', (82, 112, 60)), BELLY: ('hide', (204, 206, 156)), DARK: ('hide', (50, 70, 42)), EYE: ('eye', (232, 240, 120)), PUPIL: ('flat', (18, 22, 12)),
            LEAF: ('moss', (70, 140, 76)), LEAF_D: ('moss', (46, 100, 56)), PETAL: ('cloth', (240, 170, 190)), MUCUS: ('sac', (160, 190, 110)), TONGUE: ('flesh', (190, 70, 86))}
    body = m.part(m.root, (0, 17.5, 0), name='body')
    m.box(body, SKIN, -7.5, -4.5, -8, 15, 8.5, 17)
    m.box(body, BELLY, -6, 3.2, -7, 12, 1.6, 15)
    m.box(body, DARK, -7.7, -3.5, 1, 15.4, 2, 6)
    for nm, x, z, big in (('leg_fl', 1, -1, 0), ('leg_fr', -1, -1, 0), ('leg_hl', 1, 1, 1), ('leg_hr', -1, 1, 1)):
        g = m.part(body, (x * (7.2 if big else 6.4), 1.5, z * (5.5 if big else 6.5)), name=nm)
        if big:
            m.box(g, SKIN, -2.6, -1, -3.2, 5.2, 4, 7)                  # 折りたたんだ腿
            m.box(g, DARK, -2.2, 2.4, -2.4, 4.4, 2.6, 5.6)
            m.box(g, SKIN, -3.2 if x > 0 else -2.0, 4.8, -5.5, 5.2 if x < 0 else 5.2, 1.2, 8.5)   # 水かきのある足
        else:
            m.box(g, SKIN, -1.8, 0, -1.8, 3.6, 4.4, 3.6)
            m.box(g, SKIN, -2.6, 4.4, -3.6, 5.2, 1.2, 4.8)
    head = m.part(body, (0, -2, -7.5), name='head')
    m.box(head, SKIN, -6.5, -2.2, -7, 13, 5, 7.5)
    m.box(head, DARK, -6, -2.6, -5, 12, 0.8, 4)
    jaw = m.part(head, (0, 2.0, -7), name='jaw')
    m.box(jaw, BELLY, -5.8, -0.4, 0, 11.6, 1.8, 7)
    m.box(jaw, MUCUS, -5, -0.8, 0.5, 10, 0.6, 6)
    tongue = m.part(jaw, (0, -0.2, -0.5), name='tongue')
    m.box(tongue, TONGUE, -1.6, -0.4, -4, 3.2, 0.8, 4)                  # 口の中にたたんだ舌(技で前へ伸びる)
    m.box(tongue, TONGUE, -2.2, -0.4, -5, 4.4, 0.8, 1.2)
    throat = m.part(head, (0, 2.6, -3.5), name='throat')
    m.box(throat, BELLY, -3.4, 0, -3, 6.8, 2.4, 6)
    m.box(throat, MUCUS, -2.4, 0.4, -2.4, 4.8, 1.6, 4.8)
    for s, sx in (('hl', 1), ('hr', -1)):                              # 頭の上の大きな目
        e = m.part(head, (sx * 4.6, -2.6, -4.2), name='eye_' + s)
        m.box(e, SKIN, -2.2, -2.2, -2.2, 4.4, 2.4, 4.4)
        m.box(e, EYE, -2.0, -3.6, -2.0, 4, 2.4, 4)
    # 背の目(大小 7)。短い茎の上に目玉、瞼のいぼ
    for i, (ex, ez, es, eh) in enumerate(((-4.5, -4, 2.6, 2.4), (4.5, -3, 2.2, 2.0), (-5.5, 2, 3.0, 2.8), (5.6, 2.8, 2.6, 2.2), (-2.4, 7, 2.0, 1.6), (2.8, 6.5, 2.4, 1.8), (-0.6, -0.8, 2.0, 1.6))):
        eb = m.part(body, (ex, -4.5, ez), name='eye_' + 'abcdefg'[i])
        m.box(eb, SKIN, -es / 2 - 0.4, -eh * 0.4, -es / 2 - 0.4, es + 0.8, eh * 0.4 + 0.6, es + 0.8)
        m.box(eb, EYE, -es / 2, -eh - 0.5, -es / 2, es, eh, es)
    lotus = m.part(body, (0, -4.5, 3), name='lotus')                    # 背を覆う蓮の葉(割れた葉)
    m.box(lotus, LEAF, -6.5, -1.2, -3, 13, 0.8, 11)
    m.box(lotus, LEAF_D, -7.4, -0.6, -1, 3, 0.8, 5)
    m.box(lotus, LEAF_D, 4.6, -0.6, -2, 3, 0.8, 5)
    m.box(lotus, LEAF, -3, -1.8, -4, 6, 0.8, 3)
    bud = m.part(lotus, (0, -1.2, 1), name='bud')                         # 蓮のつぼみと、その中の目
    for pa in (-45, 0, 45):
        pt = m.part(bud, (0, 0, 0), (0, 0, rad(pa)), name='petal%d' % (pa // 45 + 1))
        m.box(pt, PETAL, -1.2, -5.5, -0.6, 2.4, 5.5, 1.2)
    m.box(bud, EYE, -1.2, -3.4, -1.2, 2.4, 2.4, 2.4)
    m.box(bud, SKIN, -0.8, -1.2, -0.8, 1.6, 1.4, 1.6)
    decals = [(PUPIL, head, -5.6, -4.1, -5.3, 1.4, 1.4, 0.4), (PUPIL, head, 3.8, -4.1, -5.3, 1.4, 1.4, 0.4),
              (DARK, body, -4, -4.7, -5, 1.2, 0.4, 1.2), (DARK, body, 1.5, -4.7, -1, 1.4, 0.4, 1.4), (DARK, body, -6.5, -4.7, 4.5, 1.2, 0.4, 1.2),
              (DARK, body, 5.5, -4.7, 6.8, 1.2, 0.4, 1.2), (LEAF_D, lotus, -1.2, -1.4, -1, 0.5, 0.4, 7), (LEAF_D, lotus, -4.5, -1.4, 0, 3, 0.4, 0.5),
              (LEAF_D, lotus, 2, -1.4, 1, 3.5, 0.4, 0.5)]
    return m, mats, 12.0, decals


def toad_anims():
    """蓮の目玉蛙の動き。ぴょん、ぴょんと低く跳ね歩く(後ろ脚をたたんで伸ばす)。背の目はそれぞれ違う向きへ動いてこちらを見る。
    舌 = 口を開けて舌を一気に伸ばす。跳ねつぶし = 深くかがんで跳び、着地で潰す。覗き込み = 喉を膨らませて背の目を全部こちらへ向ける。"""
    mob = 'eye_toad'
    eyes = ['eye_' + c for c in 'abcdefg']

    def look(p, t, k=1.0):
        for i, nm in enumerate(eyes):
            p.r(nm, y=18 * k * S(t, 3.0 + 0.4 * i, ph=0.13 * i), x=8 * k * S(t, 2.2 + 0.3 * i, ph=0.21 * i))
        return p

    def idle(t):
        br = S(t, 2.4)
        p = look(Pose(), t).s('throat', (1 + 0.08 * br, 1 + 0.25 * br, 1 + 0.08 * br)).p('body', y=0.1 * br)
        p.r('head', x=2 * br).r('lotus', z=2 * S(t, 4.8)).r('bud', z=3 * S(t, 3.0))
        return p.r('eye_hl', y=10 * S(t, 5.0), x=6 * S(t, 3.0)).r('eye_hr', y=10 * S(t, 5.0, ph=0.3), x=6 * S(t, 3.0, ph=0.2))

    WL = 0.8

    def walk(t):
        q = S(t, WL)
        up = max(0.0, S(t, WL, ph=0.25))
        p = look(Pose(), t, 0.5).p('body', y=-2.4 * up).r('body', x=-8 * up)
        p.r('leg_hl', x=-40 * up).r('leg_hr', x=-40 * up).r('leg_fl', x=30 * up).r('leg_fr', x=30 * up).r('head', x=6 * up).r('jaw', x=4 + 8 * up)
        return p.r('lotus', z=3 * q).r('bud', z=-4 * q)

    def tongue_shake(t):
        ph, k = phase(t, mob, 'tongue')
        z = 0.0 if ph == 'wind' else (3.2 * sm(min(1.0, k * 3)) if ph == 'act' else 3.2 * (1 - sm(min(1.0, k * 2.5))))
        return P(tongue_s=(1.0, 1.0, 1.0 + z))

    rest = Pose()
    moves = {
        'tongue': keyed(mob, 'tongue', rest, P(head=(-10, 0, 0), jaw=(40, 0, 0), body_p=(0, 0.6, 1.5), leg_fl=(10, 0, 0), leg_fr=(10, 0, 0)),
                        P(head=(2, 0, 0), jaw=(46, 0, 0), body_p=(0, 0, -2.5)), hit=0.2, shake=tongue_shake),
        'stomp': keyed(mob, 'stomp', rest, P(body_p=(0, 3.0, 2), body=(14, 0, 0), leg_hl=(-60, 0, 0), leg_hr=(-60, 0, 0), leg_fl=(24, 0, 0), leg_fr=(24, 0, 0), head=(-10, 0, 0), jaw=(12, 0, 0)),
                       P(body_p=(0, 0.6, -4), body=(-18, 0, 0), leg_hl=(36, 0, 0), leg_hr=(36, 0, 0), leg_fl=(-30, 0, 0), leg_fr=(-30, 0, 0), jaw=(30, 0, 0)), hit=0.3),
        'gaze': keyed(mob, 'gaze', rest, P(body_p=(0, -0.8, 0), head=(-14, 0, 0), throat_s=(1.5, 2.6, 1.5), jaw=(14, 0, 0), leg_hl=(-18, 0, 0), leg_hr=(-18, 0, 0),
                                           bud=(0, 0, 0), eye_a=(0, 0, 0)),
                      P(head=(-8, 0, 0), throat_s=(1.6, 3.0, 1.6), jaw=(20, 0, 0), body_p=(0, -1.2, 0)), hit=0.3,
                      shake=lambda t: P(eye_a=(14 * S(t, 0.2), 0, 0), eye_c=(-14 * S(t, 0.2), 0, 0), eye_e=(10 * S(t, 0.15), 0, 0), eye_g=(12 * S(t, 0.18), 0, 0), bud=(0, 0, 8 * S(t, 0.25)))),
    }

    def hold(pose, k):
        pose.r('head', x=-8 * k).p('body', y=0.5 * k).r('body', x=-4 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=4.4 * c).r('leg_fl', z=-50 * c).r('leg_fr', z=50 * c).r('leg_hl', z=-40 * c, x=-20 * c).r('leg_hr', z=40 * c, x=-20 * c)
        pose.r('head', x=14 * c + 10 * dead).r('jaw', x=18 * c + 14 * dead).s('throat', (1 - 0.2 * dead, 1 - 0.4 * dead, 1 - 0.2 * dead))
        for i, nm in enumerate(eyes): pose.s(nm, 1 - 0.7 * dead)
        return pose

    a = _pack(mob, 4.8, idle, WL, 16.0, walk, moves, hold, collapse)
    return a



# ------------------------------------------------------------------ 朽ちた舟の亡霊(恨む)
def boatman():
    """朽ちた舟の亡霊。調べた事(2026-11 に Web で調査): 渡し守 = 長い棹で舟を押して進める(棹は水底を突き、先に鉤が付く事もある)、フード付きの外套、
    舳先に提灯を下げる。ギリシャ神話の渡し守カローンは渡し賃(硬貨)を受け取って死者を川の向こうへ渡す(硬貨を持たない死者は岸に残る)。
    棹さし(舟を棹で進める): 舟の脇で棹を斜めに水底へ突き、棹に体重をかけて後ろへ押し、舟が進む間は棹の先が底に留まる。押し切ったら棹を抜いて、
    水の上を前へ戻してまた突く。モンハンには舟や長物で動く近い形のモンスターは見当たらない(2026-11 の調べた範囲)。形・名前・絵は写さない。
    コンセプト(願い「一撃」の裏返し = 恨む): 渡し賃を貰えなかった渡し守が、舟と一緒に朽ちて湿地に残った。下半身は朽ちた舟の舳先そのもの(板と肋骨と
    折れた舳先)、腰から上が灰色の亡霊。手の棹の先に鉤、舳先に灯り(発光)、艫から千切れた綱が垂れる。顔は頭巾の奥の暗闇に光る目。
    骨: body > hull(> prow・lantern・rope)・torso(> head(> jaw)・arm_l > forearm_l・arm_r > forearm_r > pole・cloak_a〜c)。"""
    m = Model()
    WOOD, WOOD_D, GHOST, GHOST_D, EYE, SOCKET, LAMP, FRAME, ROPE, MOSS, BONE = range(11)
    mats = {WOOD: ('wood', (104, 92, 76)), WOOD_D: ('wood', (62, 54, 46)), GHOST: ('cloth', (126, 140, 140)), GHOST_D: ('cloth', (72, 84, 88)),
            EYE: ('eye', (150, 240, 220)), SOCKET: ('flat', (14, 16, 18)), LAMP: ('glow', (255, 214, 120)), FRAME: ('iron', (66, 60, 56)),
            ROPE: ('rope', (150, 130, 94)), MOSS: ('moss', (80, 120, 64)), BONE: ('bone', (212, 204, 182))}
    body = m.part(m.root, (0, 19, 0), name='body')
    hull = m.part(body, (0, 0, 0), name='hull')
    m.box(hull, WOOD_D, -5, 1, -13, 10, 3.5, 27)                                  # 舟底
    for sx in (-1, 1):                                                            # 舷(板の間に隙間、朽ちて高さが不ぞろい)
        x0 = 5.2 if sx > 0 else -6.8
        for j, (z0, ln, hh) in enumerate(((-12, 8, 7), (-3.5, 7, 5.5), (4, 9, 6.5))):
            m.box(hull, WOOD, x0, 1 - hh, z0, 1.6, hh, ln)
            m.box(hull, WOOD_D, x0 - 0.2, 1 - hh, z0 + 0.3, 2, 0.8, ln - 0.6)
        for z0, hh in ((-11, 9), (-4, 8), (3, 10), (9, 7)):                        # 肋骨(折れた先)
            m.box(hull, WOOD_D, x0 + (0.0 if sx > 0 else 0.0), -hh + 1, z0, 1.2, hh, 1.2)
    prow = m.part(hull, (0, 0, -13), name='prow')
    m.box(prow, WOOD, -1.2, -6, -2, 2.4, 8, 2.4)
    m.box(prow, WOOD, -1.2, -9, -4, 2.4, 3.4, 2.4)
    m.box(prow, WOOD_D, -1.6, -9.6, -4.4, 3.2, 1, 3.2)
    lantern = m.part(prow, (0, -9, -3), name='lantern')
    m.box(lantern, FRAME, -0.4, 0.8, -0.4, 0.8, 2.5, 0.8)
    m.box(lantern, FRAME, -2.0, 3.2, -2.0, 4, 0.8, 4)
    m.box(lantern, LAMP, -1.4, 4, -1.4, 2.8, 3, 2.8)
    m.box(lantern, FRAME, -2.0, 7, -2.0, 4, 0.8, 4)
    rope = m.part(hull, (0, -2, 13.5), (rad(55), 0, 0), name='rope')               # 艫から後ろへ垂れる千切れた綱(地面に刺さらない長さ)
    m.box(rope, ROPE, -0.6, 0, -0.6, 1.2, 6, 1.2)
    m.box(rope, ROPE, -0.6, 5.4, -0.2, 1.2, 3.5, 1.2)
    for mx, mz, mw, md in ((-5.5, -2, 2.4, 3), (4.2, 5, 2.4, 3), (-1, -10, 3, 2.6)):     # 舟の苔
        m.box(hull, MOSS, mx, -0.4, mz, mw, 0.9, md)
    torso = m.part(body, (0, -3.5, -1), name='torso')
    m.box(torso, GHOST, -3.5, -10, -2, 7, 10, 4)
    m.box(torso, GHOST_D, -4, -3, -2.5, 8, 3.5, 5)                                 # 舟に溶ける腰
    for s, sx in (('a', -2), ('b', 0.2), ('c', 2.2)):
        cl = m.part(torso, (sx, -1, 2), name='cloak_' + s)                         # 背に垂れる破れた外套
        m.box(cl, GHOST_D, -1.1, 0, 0, 2.2, 8 + (s == 'b') * 3, 0.9)
    head = m.part(torso, (0, -10, 0), name='head')
    m.box(head, SOCKET, -2.2, -5.4, -2.4, 4.4, 5, 4.6)
    m.box(head, GHOST, -3, -7, -2.4, 6, 2, 5.6)                                    # 頭巾
    m.box(head, GHOST, -3, -6.2, -3.2, 1.2, 7, 5.6)
    m.box(head, GHOST, 1.8, -6.2, -3.2, 1.2, 7, 5.6)
    m.box(head, GHOST_D, -3.4, -6.4, 2.4, 6.8, 7.4, 1.4)
    m.box(head, GHOST, -1, -8.2, -0.5, 2, 1.4, 3)                                  # 頭巾の先
    jaw = m.part(head, (0, -1.2, -1.5), name='jaw')
    m.box(jaw, BONE, -1.6, 0, -1.5, 3.2, 1.4, 3)
    arms = {}
    for s, sx in (('l', 1), ('r', -1)):
        a = m.part(torso, (sx * 4.4, -9, 0), (rad(-10), 0, 0), name='arm_' + s)
        m.box(a, GHOST, -1.0, -0.5, -1.0, 2, 8, 2)
        fa = m.part(a, (0, 8, 0), (rad(-20), 0, 0), name='forearm_' + s)
        m.box(fa, GHOST_D, -0.9, -0.3, -0.9, 1.8, 7, 1.8)
        m.box(fa, BONE, -1.2, 6.5, -1.2, 2.4, 2.4, 2.4)
        arms[s] = fa
    pole = m.part(arms['r'], (0, 7.5, 0), name='pole')                             # 棹(要 = 握る所。下の先 BOAT_POLE_TIP に鉄の石突きと鉤)
    m.box(pole, WOOD, -0.7, -24, -0.7, 1.4, 44.5, 1.4)
    m.box(pole, WOOD_D, -1.0, -10, -1.0, 2.0, 1.4, 2.0)                           # 巻いた縄の握り
    m.box(pole, WOOD_D, -1.0, 6, -1.0, 2.0, 1.4, 2.0)
    m.box(pole, FRAME, -0.9, 19.5, -0.9, 1.8, 2.9, 1.8)                           # 石突き
    m.box(pole, FRAME, -0.5, 18.0, -2.8, 1.0, 1.0, 2.4)                           # 鉤
    decals = [(EYE, head, -1.9, -4.4, -2.5, 1.3, 1.0, 0.4), (EYE, head, 0.6, -4.4, -2.5, 1.3, 1.0, 0.4),
              (EYE, torso, -0.5, -5, -2.1, 1, 1, 0.4), (BONE, torso, -2.5, -8.5, -2.1, 5, 0.4, 0.4), (BONE, torso, -2.5, -6.5, -2.1, 5, 0.4, 0.4),
              (WOOD_D, hull, -4.5, 1, -12.8, 9, 0.4, 25), (LAMP, hull, -5.8, -2, -4, 0.4, 1.0, 1.6)]
    return m, mats, 14.0, decals


class GeoFK:
    """書き出した geo を読み、姿勢(Pose)での骨の上の点の世界の位置を出す(gait_lib.world_points と同じ組み立て。geo を 1 回だけ読む)。"""

    def __init__(self, mob):
        g = json.load(open(os.path.join(ASSETS, 'geo/entity', mob + '.geo.json')))['minecraft:geometry'][0]
        self.bones = {b['name']: b for b in g['bones']}

    def rot(self, name, add):
        from gait_lib import _rx, _ry, _rz
        r = self.bones[name].get('rotation', [0, 0, 0])
        return _rz(math.radians(r[2] + add[2])) @ _ry(-math.radians(r[1] + add[1])) @ _rx(-math.radians(r[0] + add[0]))

    def point(self, pose, bone, d):
        import numpy as np
        mats = {}

        def M(name):
            if name in mats: return mats[name]
            b = self.bones[name]
            px, py, pz = b['pivot']; piv = np.array([-px, py, pz])
            e = pose.get(name, {})
            Rm = self.rot(name, e.get('rotation', (0, 0, 0))); pp = e.get('position', (0, 0, 0))
            A = np.eye(4); A[:3, :3] = Rm; A[:3, 3] = piv - Rm @ piv + np.array([-pp[0], pp[1], pp[2]])
            if b.get('parent'): A = M(b['parent']) @ A
            mats[name] = A
            return A
        px, py, pz = self.bones[bone]['pivot']
        return (M(bone) @ np.array([-(px + d[0]), py + d[1], pz + d[2], 1.0]))[:3]


BOAT_POLE_TIP = 22.4      # 棹の要(握る所)から下の先までの長さ(px)


def aim_pole(fk, pose, target, guess=(0.0, 0.0, 0.0)):
    """棹の先を target(右, 上, 後ろ)へ置く: 棹の骨の回し(x・z)と、握る所のずれ(棹に沿って滑らせる長さ)を Newton で解いて pose に書く。
    戻り値: (解, 届かなかった長さ px)。手が棹の上を滑るので、腕の動きと棹の先の位置を別々に決められる。"""
    import numpy as np
    def apply(u):
        q = Pose()
        for b, e in pose.items():
            for ch, v in e.items():
                q.setdefault(b, {})[ch] = v
        R = fk.rot('pole', (u[0], 0, u[1]))
        t = R @ np.array([0.0, -u[2], 0.0])
        q.setdefault('pole', {})['rotation'] = (u[0], 0, u[1])
        q['pole']['position'] = (-t[0], t[1], t[2])
        return q
    def f(u): return fk.point(apply(u), 'pole', (0, -BOAT_POLE_TIP, 0)) - np.array(target)
    u = np.array(guess, dtype=float)
    for _ in range(12):
        r = f(u)
        if np.linalg.norm(r) < 1e-3: break
        J = np.zeros((3, 3))
        for k in range(3):
            du = np.zeros(3); du[k] = 1e-3
            J[:, k] = (f(u + du) - r) / 1e-3
        u = u - np.linalg.lstsq(J, r, rcond=None)[0]
        u[2] = max(-12.0, min(12.0, u[2]))
    q = apply(u)
    pose.clear(); pose.update(q)
    return tuple(u), float(np.linalg.norm(f(u)))


def boatman_anims():
    """朽ちた舟の亡霊の動き(依頼者の指示 2026-11-14: 歩きを作り直し)。足は無く、舟の下半身が地面を滑る。
    進み = 棹さし: 右の脇で棹の先を地面に突き、上体を前へ倒しながら腕で後ろへ押す(その間、棹の先は地面に留まる = 滑りの検査を通す)。
    押し切ったら棹を抜き、先を高く上げて前へ戻す。押す間は舟が少し前へ出て舳先が持ち上がり、戻す間は沈む。外套は遅れてなびく。
    待機 = 棹を地面に突いたまま寄りかかる。技は棹を地面から上げて持った姿(rest)からの差分。"""
    mob = 'rotten_boatman'
    from gait_lib import foot_path
    fk = GeoFK(mob)
    RIGHT = 10.5                                    # 棹の先の横の位置(右へ。舷の外)

    def upper(pose, lean, push, t, L, cloak=8.0):
        """上体と腕: push = 0(腕を前へ伸ばして棹を突く)〜 1(後ろへ押し切る)。"""
        pose.r('torso', x=lean, y=-10 + 12 * push, z=-3)
        pose.r('arm_r', x=-80 + 125 * push, z=24 - 6 * push).r('forearm_r', x=-30 - 60 * push)       # 押すほど肘を曲げて手を胸の高さに保つ
        pose.r('arm_l', x=-12 + 8 * push, z=-30).r('forearm_l', x=-60)              # 左手は舷の縁に置く
        pose.r('head', x=-lean * 0.6 + 4, y=6 - 8 * push).r('jaw', x=8)
        for nm, ph in (('cloak_a', 0.0), ('cloak_b', 0.15), ('cloak_c', 0.3)): pose.r(nm, x=cloak + 6 * S(t, L, ph=ph))
        return pose

    # 待機: 棹を前の地面に突いて寄りかかり、ゆっくり息をする(棹の先は動かない)
    def idle(t):
        br = S(t, 3.2)
        pose = Pose().p('body', y=-0.5 + 0.4 * br).r('hull', x=1.5 * br)
        upper(pose, 6 + 2 * br, 0.3 + 0.03 * br, t, 3.2)
        pose.r('lantern', z=5 * S(t, 2.4)).r('rope', x=8 * S(t, 2.4)).r('jaw', x=4 * br)
        idle.guess, miss = aim_pole(fk, pose, (RIGHT, 0.0, -6.0), getattr(idle, 'guess', (0.0, 0.0, 0.0)))
        idle.miss = max(getattr(idle, 'miss', 0.0), miss)
        return pose

    # 進み: 1.0 ブロック/秒。周期 1.5 秒・歩幅 24px・接地率 0.55(棹の先が地面に着いている割合)
    WL, WS, WD = 1.5, 24.0, 0.55
    F0 = 2.0                                        # 接地の真ん中での棹の先の前後(前が正)

    def walk(t):
        p = (t / WL) % 1.0
        (f, u), st, sw = foot_path(p, WD, WS, F0, 9.0)
        push = st if st is not None else 1 - sm(sw)
        surge = math.sin(math.pi * st) if st is not None else 0.0
        pose = Pose().p('body', y=-0.6 + 0.4 * surge, z=-0.8 * surge).r('hull', x=-3 * surge + 1.5)
        upper(pose, 8 + 14 * (push if st is not None else 0.5 * push), push, t, WL, cloak=16 + 8 * surge)
        pose.r('lantern', z=6 * S(t, WL, 2)).r('rope', x=10 + 10 * S(t, WL))
        walk.guess, miss = aim_pole(fk, pose, (RIGHT, u, -f), getattr(walk, 'guess', (0.0, 0.0, 0.0)))
        walk.miss = max(getattr(walk, 'miss', 0.0), miss)
        return pose

    # 技の元の姿: 棹を地面から上げ、両手で斜めに構える(先は前の膝の高さ)
    held = Pose().p('body', y=-0.5)
    upper(held, 8, 0.2, 0.0, 3.2)
    held.r('arm_l', x=-60, z=-10).r('forearm_l', x=-30)
    aim_pole(fk, held, (RIGHT - 2, 7.0, -16.0))
    def sweep(t):
        """棹の薙ぎ: 上体を右へひねって棹の先を右後ろへ引き、腰の高さで前を右から左へ大きく払う(棹の先の弧を解いて置く)。"""
        ph, k = phase(t, mob, 'sweep')
        th0 = math.degrees(math.atan2(RIGHT - 2, 16.0))
        if ph == 'wind': th, tw = th0 + (125 - th0) * sm(k), sm(k)
        elif ph == 'act': q_ = sm(min(1.0, k / 0.45)); th, tw = 125 - 160 * q_, 1 - 2 * q_
        else: th, tw = -35 + (th0 + 35) * sm(k), -1 + sm(k)
        pose = Pose().p('body', y=-0.5)
        upper(pose, 10, 0.2, t, 1.0, cloak=10 + 20 * abs(tw))
        pose.r('torso', y=40 * tw).r('hull', y=12 * tw).r('head', y=24 * tw).r('jaw', x=20 + 10 * abs(tw))
        pose.r('arm_r', x=-10 - 20 * max(0.0, -tw), z=20).r('arm_l', x=-60, z=-10).r('forearm_l', x=-30)
        r_, hy = 26.0, fk.point(pose, 'pole', (0, 0, 0))[1]          # 棹をほぼ水平に保つ: 先は手より少し低い高さで、体から 26px の弧
        sweep.guess, miss = aim_pole(fk, pose, (r_ * math.sin(math.radians(th)), max(4.0, hy - 4.0), -r_ * math.cos(math.radians(th))), getattr(sweep, 'guess', (0.0, 0.0, 0.0)))
        sweep.miss = max(getattr(sweep, 'miss', 0.0), miss)
        return pose

    moves = {
        'sweep': sample(length(mob, 'sweep'), sweep, loop=False),
        'anchor': keyed(mob, 'anchor', held, P(torso=(-18, 0, 0), arm_r=(-70, 0, 0), arm_l=(-60, 0, 0), forearm_r=(-20, 0, 0), pole=(-40, 0, 0), head=(-14, 0, 0), jaw=(26, 0, 0), body_p=(0, -1.2, 0)),
                        P(torso=(28, 0, 0), arm_r=(30, 0, 0), arm_l=(20, 0, 0), pole=(14, 0, 0), head=(14, 0, 0), jaw=(10, 0, 0), body_p=(0, 1.0, -3), hull=(8, 0, 0)), hit=0.25),
        'whirl': keyed(mob, 'whirl', held, P(torso=(0, 20, 0), arm_r=(-30, 0, 20), pole=(-40, 0, 0), head=(-10, 0, 0), jaw=(24, 0, 0), body_p=(0, -0.8, 0)),
                       P(arm_r=(-30, 0, 20), pole=(-50, 0, 0), jaw=(30, 0, 0), body_p=(0, -1.0, 0)), hit=0.3,
                       shake=lambda t: P(torso=(0, 70 * S(t, 0.3), 0), hull=(0, -50 * S(t, 0.3), 0), cloak_a=(40, 0, 0), cloak_b=(46, 0, 0), cloak_c=(52, 0, 0))),
    }

    def hold(pose, k):
        for b, e in held.items():
            for ch, v in e.items(): pose.setdefault(b, {})[ch] = v
        pose.r('torso', x=-10 * k).r('head', x=-12 * k).r('jaw', x=16 * k).p('body', y=0.4 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        for b, e in held.items():
            for ch, v in e.items(): pose.setdefault(b, {})[ch] = v
        pose.p('body', y=2.6 * c).r('torso', x=30 * c + 10 * dead).r('head', x=26 * c + 20 * dead).r('arm_l', x=20 * c).r('arm_r', x=40 * c).r('hull', x=-6 * c)
        pose.r('jaw', x=20 * c + 14 * dead).s('lantern', 1 - 0.5 * dead)
        return pose

    a = {'idle': sample(6.4, idle), 'walk': sample(WL, walk, step=WL / 24)}
    for mv in MOVES[mob]: a[mv] = moves[mv]
    a.update(reactions(hold=hold, collapse=collapse))
    assert idle.miss < 0.05 and walk.miss < 0.05 and sweep.miss < 0.5, ('棹の先が届かない', idle.miss, walk.miss, sweep.miss)
    return a, [gait_entry('walk', WL, WS, 0.0)], {'walk': (walk, WL, WS)}, {'pole_tip': ('pole', (0, -BOAT_POLE_TIP, 0))}


# ------------------------------------------------------------------ 泥炭の屍人(死ねない)
def peat():
    """泥炭の屍人。調べた事(2026-11 に Web で調査): 泥炭湿地の遺体(沼の人)は、酸性で冷たい泥炭に漬かって皮膚と髪が鞣され、焦げ茶色に保存される。
    首に縄(絞首)・目と口を閉じた安らかな顔・爪や髪まで残る事がある(デンマークのトーロン人など)。泥炭は切り出して乾かし、燃料にする。
    モンハンの近いモンスター = ブラキ系・ネルスキュラ系ではなく、アルセルタス亡骸の寄生のような「死んでも動く・起き上がる」考え方のみ借りる。
    コンセプト(願い「不屈」の裏返し = 死ねない): 泥炭に漬かって朽ちなかった死者。首に縄、口に渡し賃の硬貨(光る)。体の半分が泥炭の塊と根に置き換わった:
    左の前腕が巨大な泥炭の塊(根とヒースが生える)、背から根が突き出し、肋が開いた胸に泥炭が詰まる。目は閉じて、瞼の下に小さな光。
    骨は虚ろ人と同じ(body・torso・head・jaw・arm_*・forearm_*・thigh/shin/foot_*)。"""
    m = Model()
    PEAT, PEAT_L, ROOT, HEATHER, MOSS, ROPE, COIN, RUST, BONE, EYE, DARK = range(11)
    mats = {PEAT: ('hide', (74, 56, 40)), PEAT_L: ('hide', (112, 88, 58)), ROOT: ('wood', (92, 72, 48)), HEATHER: ('moss', (150, 96, 150)),
            MOSS: ('moss', (82, 118, 60)), ROPE: ('rope', (178, 150, 100)), COIN: ('glow', (255, 206, 100)), RUST: ('iron', (150, 86, 46)),
            BONE: ('bone', (206, 192, 160)), EYE: ('eye', (255, 214, 130)), DARK: ('flat', (22, 16, 12))}
    body = m.part(m.root, (0, 4.0, 0), name='body')
    m.box(body, PEAT_L, -3.5, -2, -2, 7, 3, 4)
    for s, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 2.2, 0, 0), (rad(-12), 0, 0), name='thigh_' + s)
        m.box(th, PEAT, -1.6, -0.5, -1.6, 3.2, 9, 3.2)
        sh = m.part(th, (0, 9, 0), (rad(24), 0, 0), name='shin_' + s)
        m.box(sh, PEAT, -1.4, -0.3, -1.4, 2.8, 9, 2.8)
        m.box(sh, PEAT_L, -1.8, 3, -1.8, 3.6, 2.6, 3.6)
        ft = m.part(sh, (0, 9, 0), (rad(-12), 0, 0), name='foot_' + s)
        m.box(ft, PEAT_L, -1.6, -0.07, -3.4, 3.2, 1, 4.6)
    torso = m.part(body, (0, -1.5, 0), (rad(14), 0, 0), name='torso')
    m.box(torso, PEAT, -4, -11, -2.6, 8, 11, 5.2)
    m.box(torso, DARK, -2.6, -9.5, -2.8, 5.2, 6.5, 0.8)                           # 胸の開き
    for zz in (-8.8, -7.0, -5.2):
        m.box(torso, BONE, -3, zz, -3.0, 6, 0.8, 0.8)
    m.box(torso, PEAT_L, -2.2, -8.8, -2.6, 4.4, 4.2, 1.4)                         # 詰まった泥炭
    m.box(torso, PEAT_L, -4.4, -4.5, -3, 8.8, 4, 6)
    m.box(torso, MOSS, -4.2, -11.4, -1, 3, 1.2, 3)
    for k_, (rx, ry, rz, ang, ln) in enumerate(((-2.5, -10, 2.6, 28, 11), (1.0, -9, 2.6, -18, 14), (2.8, -6, 2.6, 36, 9), (-1.2, -5, 2.6, -34, 8))):   # 背から突き出す根
        rt = m.part(torso, (rx, ry, rz), (rad(-26 - 4 * k_), 0, rad(ang)), name='root_%d' % k_)
        m.box(rt, ROOT, -0.9, -ln, -0.9, 1.8, ln, 1.8)
        m.box(rt, HEATHER, -1.4, -ln - 1.8, -1.4, 2.8, 2.4, 2.8)
    head = m.part(torso, (0, -11, -0.5), (rad(-8), 0, 0), name='head')
    m.box(head, PEAT, -2.8, -6.2, -3, 5.6, 6.4, 5.6)
    m.box(head, PEAT_L, -3.1, -6.6, -2.6, 6.2, 1.4, 5.2)                           # なめされた髪
    m.box(head, ROPE, -3.2, -0.6, -3.2, 6.4, 1.2, 6.4)                             # 首の縄
    m.box(head, ROPE, -0.5, -0.4, -3.8, 1, 8, 1)
    jaw = m.part(head, (0, -1.3, -0.5), name='jaw')
    m.box(jaw, PEAT, -2.2, 0, -2.6, 4.4, 2.2, 3.4)
    m.box(jaw, COIN, -1.3, 0.3, -2.9, 2.6, 1.0, 0.5)                               # 口の渡し賃
    arms = {}
    for s, sx in (('l', 1), ('r', -1)):
        a = m.part(torso, (sx * 5.0, -10, 0), (rad(-6), 0, 0), name='arm_' + s)
        m.box(a, PEAT, -1.3, -0.5, -1.3, 2.6, 8.5, 2.6)
        if s == 'l':
            m.box(a, PEAT_L, -2.2, -1.5, -2.2, 4.4, 3, 4.4)
            m.box(a, MOSS, -2.0, -2.2, -1, 3, 0.9, 2.6)
        fa = m.part(a, (0, 8.5, 0), (rad(-10), 0, 0), name='forearm_' + s)
        if s == 'l':                                                                # 巨大な泥炭の塊の腕
            m.box(fa, PEAT_L, -4, -0.5, -3.6, 8, 11, 7.2)
            m.box(fa, PEAT, -4.4, 3.5, -3.2, 8.8, 1.2, 6.4)
            m.box(fa, ROOT, -3.0, 10, -1.0, 1.2, 4, 1.2)
            m.box(fa, ROOT, 0.2, 10.4, -2.4, 1.2, 3.6, 1.2)
            m.box(fa, ROOT, 1.6, 10, 0.6, 1.2, 4.4, 1.2)
            m.box(fa, HEATHER, -3.4, -2.2, -1.5, 3.2, 2.6, 3.2)
            m.box(fa, HEATHER, 0.4, -1.6, 0.6, 3.0, 2.2, 3.0)
            m.box(fa, MOSS, -1.5, -1.0, -3.4, 3.4, 0.9, 2.2)
        else:
            m.box(fa, PEAT, -1.2, -0.2, -1.2, 2.4, 9, 2.4)
            m.box(fa, ROPE, -1.5, 7.2, -1.5, 3, 1.6, 3)                              # 縛られた手首
            for fx in (-0.9, 0.0, 0.9):
                m.box(fa, PEAT_L, fx - 0.4, 9, -0.7, 0.8, 2.4, 0.8)
        arms[s] = fa
    ground_biped(m, body, 0.93)
    decals = [(DARK, head, -2.2, -3.8, -3.1, 1.6, 0.6, 0.4), (DARK, head, 0.6, -3.8, -3.1, 1.6, 0.6, 0.4),
              (EYE, head, -1.9, -3.6, -3.3, 1.0, 0.3, 0.4), (EYE, head, 0.9, -3.6, -3.3, 1.0, 0.3, 0.4),
              (RUST, torso, -3.8, -6, -2.8, 1.6, 1.4, 0.4), (RUST, arms['r'], 0.4, 3, -1.3, 1, 1.6, 0.4), (PEAT_L, torso, 1, -9, -2.9, 1.4, 1, 0.4)]
    upright(m)                                                     # 人型は真っ直ぐ立つ(依頼者の指示 2026-11-19)
    return m, mats, 18.0, decals


# ------------------------------------------------------------------ 水草の抱き手(離さない)
def weed():
    """水草の抱き手。調べた事(2026-11 に Web で調査): 水草(藻・モ・アナカリス・金魚藻)は細く長い茎と葉が水中でゆらゆら揺れ、足や櫂に絡みつく
    (水難事故の原因として知られる)。沈んだ遺体には藻や水草が絡み、水流で腕が持ち上がって「手招き」して見える。
    モンハンの近いモンスター = ネルスキュラ・ボルボロス系ではなく、ドボルベルク系の「長い腕で掴んで離さない」ではなく、イソネミクニ系の
    「触手で絡めて動きを止める」考え方のみ借りる。形・名前・絵は写さない。
    コンセプト(願い「絆」の裏返し = 離さない): 沈んだ人の腕に水草が絡み、人の形で立ち上がった。顔は青白く、口と眼窩から水草が溢れる。腕は長く広げて抱きとめる形。
    薬指に光る指輪(離さないと誓った証)。腰から下は水草の裳。骨は虚ろ人と同じ(body・torso・head・jaw・arm_*・forearm_*・thigh/shin/foot_*)+ weed_* の房。"""
    m = Model()
    SKIN, SKIN_D, WEED, WEED_L, WEED_D, RING, EYE, DARK, BONE = range(9)
    mats = {SKIN: ('hide', (150, 164, 170)), SKIN_D: ('hide', (96, 108, 116)), WEED: ('moss', (74, 114, 58)), WEED_L: ('moss', (118, 160, 82)),
            WEED_D: ('moss', (42, 74, 40)), RING: ('glow', (255, 222, 120)), EYE: ('eye', (200, 250, 190)), DARK: ('flat', (14, 24, 18)), BONE: ('bone', (214, 208, 186))}
    body = m.part(m.root, (0, 4.5, 0), name='body')
    m.box(body, WEED_D, -3.4, -2, -2, 6.8, 3, 4)
    for s, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 1.8, 0, 0), (rad(-10), 0, 0), name='thigh_' + s)
        m.box(th, SKIN_D, -1, -0.5, -1, 2, 9, 2)
        sh = m.part(th, (0, 9, 0), (rad(20), 0, 0), name='shin_' + s)
        m.box(sh, SKIN_D, -1, -0.3, -1, 2, 9, 2)
        m.box(sh, WEED, -1.6, 1, -1.6, 3.2, 3, 3.2)
        ft = m.part(sh, (0, 9, 0), (rad(-10), 0, 0), name='foot_' + s)
        m.box(ft, WEED_D, -1.2, -0.07, -3, 2.4, 1, 4)
    for k_, (wx, wz, ln) in enumerate(((-3, -1.5, 11), (-1, -2.2, 13), (1.2, -2.2, 12), (3, -1.5, 10), (-3.2, 1.6, 12), (0, 2.4, 14), (3.2, 1.6, 11))):    # 腰の水草の裳
        wf = m.part(body, (wx, -0.5, wz), name='weed_%d' % k_)
        m.box(wf, WEED if k_ % 2 else WEED_L, -0.7, 0, -0.3, 1.4, ln, 0.7)
    torso = m.part(body, (0, -1.5, 0), (rad(10), 0, 0), name='torso')
    m.box(torso, SKIN, -2.8, -11.5, -1.8, 5.6, 11.5, 3.6)
    m.box(torso, WEED, -3.2, -9, -2.2, 6.4, 5, 4.4)
    m.box(torso, WEED_D, -3.4, -11.6, -2.4, 2.4, 3, 4.8)
    m.box(torso, WEED_D, 1, -11.6, -2.4, 2.4, 3, 4.8)
    for zz in (-8.2, -6.6, -5.0):
        m.box(torso, BONE, -2.2, zz, -2.0, 4.4, 0.6, 0.6)
    head = m.part(torso, (0, -11.5, 0), (rad(-8), 0, 0), name='head')
    m.box(head, SKIN, -2.6, -6.2, -2.8, 5.2, 6.4, 5.2)
    m.box(head, WEED_D, -3.2, -7.2, -3.2, 6.4, 3, 6.4)                             # 頭に絡んだ水草
    m.box(head, WEED, -3.4, -6.4, -3.4, 1.4, 8.4, 6.8)
    m.box(head, WEED, 2.0, -6.4, -3.4, 1.4, 8.4, 6.8)
    for k_, (hx, hl) in enumerate(((-2.4, 6), (0.2, 8), (2.2, 5))):
        hw = m.part(head, (hx, -5, 2.6), name='weed_h%d' % k_)
        m.box(hw, WEED_L, -0.6, 0, 0, 1.2, hl, 0.7)
    jaw = m.part(head, (0, -1.2, -0.5), name='jaw')
    m.box(jaw, SKIN_D, -2, 0, -2.4, 4, 2, 3)
    m.box(jaw, WEED, -1.1, 0.4, -2.6, 2.2, 3.8, 0.7)                                # 口から溢れる水草
    arms = {}
    for s, sx in (('l', 1), ('r', -1)):
        a = m.part(torso, (sx * 3.8, -10.5, 0), (rad(-6), 0, 0), name='arm_' + s)
        m.box(a, SKIN, -1, -0.5, -1, 2, 11, 2)
        m.box(a, WEED, -1.5, 3, -1.5, 3, 4, 3)
        fa = m.part(a, (0, 10.5, 0), (rad(-10), 0, 0), name='forearm_' + s)
        m.box(fa, SKIN, -0.9, -0.2, -0.9, 1.8, 10.5, 1.8)
        m.box(fa, WEED_D, -1.4, 2, -1.4, 2.8, 3, 2.8)
        for fx in (-0.9, 0, 0.9):
            m.box(fa, SKIN_D, fx - 0.3, 10.3, -0.5, 0.6, 3.4, 0.6)
        wa = m.part(fa, (0, 1.5, 0), name='weed_a%s' % s)                           # 腕から垂れる水草
        m.box(wa, WEED_L, -0.5, 0, -1.0, 1, 12, 0.6)
        wb = m.part(fa, (0, 5, 0), name='weed_b%s' % s)
        m.box(wb, WEED, -0.5, 0, 0.6, 1, 10, 0.6)
        if s == 'r': m.box(fa, RING, -1.2, 11.4, -1.2, 2.4, 0.9, 2.4)              # 光る指輪
        arms[s] = fa
    ground_biped(m, body, 0.93)
    decals = [(DARK, head, -2.0, -4.2, -2.9, 1.6, 1.4, 0.4), (DARK, head, 0.4, -4.2, -2.9, 1.6, 1.4, 0.4),
              (EYE, head, -1.6, -3.9, -3.1, 0.8, 0.8, 0.4), (EYE, head, 0.8, -3.9, -3.1, 0.8, 0.8, 0.4), (RING, arms['l'], -0.5, 11.2, -0.8, 1, 0.5, 1.6)]
    upright(m)                                                     # 人型は真っ直ぐ立つ(依頼者の指示 2026-11-19)
    return m, mats, 18.0, decals


def humanoid_anims(mob, build, spec, WL=1.1, WS=20.2, WD=0.65, lean=10, lag=4.0, wbones=()):
    """二足の亡者(泥炭の屍人・水草の抱き手)の動き。虚ろ人と同じ足の運び(逆運動学)。spec: 技名 → 型('swing' 片腕で引き裂く / 'lunge' 両腕で掴みかかる /
    'smash' 両腕を振り上げて叩きつける / 'raise' 両腕を広げて掲げ、全身を震わせる)。"""
    bp = Biped(Skel(build()[0]), heel=0.9, ball=1.8)
    names = list(spec)

    def arms(pose, swing=0.0, bend=0.0, out=4.0, lg=0.0):
        pose.r('arm_l', x=-swing, z=-out).r('forearm_l', x=-bend).r('arm_r', x=swing + lg, z=out).r('forearm_r', x=-bend)
        return pose

    def stand(pose, dy=0.0, df=0.0, ln=0.0, feet=None):
        pose.p('body', y=dy, z=-df).r('torso', x=ln)
        bp.place(pose, feet)
        return pose

    def idle(t):
        br = S(t, 3.6)
        sway = S(t, 7.2)
        pose = stand(Pose(), dy=-0.4 + 0.2 * br, ln=2 * br).r('torso', z=3 * sway)
        arms(pose, swing=4 * sway, bend=6, out=4 + 1.5 * br)
        for i, nm in enumerate(wbones):
            pose.r(nm, x=7 * S(t, 2.4, ph=0.13 * i), z=4 * S(t, 3.2, ph=0.09 * i))
        return pose.r('head', z=5 * sway, x=4 * br).r('jaw', x=8 + 4 * br)

    def walk_extra(pose, p, yw):
        arms(pose, swing=10 * math.cos(2 * math.pi * (p - 0.12)), bend=8, out=5, lg=lag * math.sin(2 * math.pi * p))
        pose.r('head', z=-6 * math.sin(2 * math.pi * (p - 0.15)), y=yw * 0.4).r('jaw', x=12)
        for i, nm in enumerate(wbones):
            pose.r(nm, x=16 + 10 * math.sin(2 * math.pi * (p - 0.1 * i)), z=5 * math.cos(2 * math.pi * (p - 0.07 * i)))
    walk = bp.gait(WL, WS, WD, lambda p: dict(dy=-0.9 + 0.5 * math.cos(4 * math.pi * (p - WD / 2)), lean=lean),
                   lift=1.2, strike=6, toe_off=30, yaw=10, roll=6, sway=0.8, extra=walk_extra)

    def swing(mv):
        def fn(t):
            ph, k = phase(t, mob, mv)
            if ph == 'wind':
                c = sm(k)
                pose = stand(Pose(), dy=-0.6 * c, df=-0.6 * c, ln=-6 * c).r('torso', y=-26 * c)
                arms(pose, bend=10).r('arm_r', x=-160 * c, z=-20 * c).r('forearm_r', x=-40 * c)
                return pose.r('jaw', x=24 * c)
            if ph == 'act':
                qk = sm(min(1, k / 0.4))
                pose = stand(Pose(), dy=-0.6 - 1.0 * qk, df=-0.6 + 2.6 * qk, ln=-6 + 26 * qk).r('torso', y=-26 + 50 * qk)
                arms(pose, bend=10).r('arm_r', x=-160 + 190 * qk, z=-20 + 10 * qk, y=30 * qk).r('forearm_r', x=-40 + 30 * qk)
                return pose.r('jaw', x=30)
            r = 1 - sm(k)
            pose = stand(Pose(), dy=-1.6 * r, df=2.0 * r, ln=20 * r).r('torso', y=24 * r)
            arms(pose, bend=10).r('arm_r', x=30 * r, z=-10 * r, y=30 * r).r('forearm_r', x=-10 * r)
            return pose.r('jaw', x=12 + 18 * r)
        return fn

    def lunge(mv):
        def fn(t):
            ph, k = phase(t, mob, mv)
            if ph == 'wind':
                c = sm(k)
                pose = stand(Pose(), dy=-2.0 * c, df=-1.0 * c, ln=14 * c)
                arms(pose, swing=0, bend=20 * c, out=4 + 60 * c).r('arm_l', x=-40 * c).r('arm_r', x=-40 * c)
                return pose.r('head', x=-20 * c).r('jaw', x=34 * c)
            if ph == 'act':
                qk = sm(min(1, k / 0.35))
                pose = stand(Pose(), dy=-2.0 + 0.8 * qk, df=-1.0 + 3.0 * qk, ln=14 + 22 * qk)
                arms(pose, bend=20 - 15 * qk, out=64 - 52 * qk).r('arm_l', x=-40 - 60 * qk).r('arm_r', x=-40 - 60 * qk)
                return pose.r('head', x=-20 + 10 * qk).r('jaw', x=34)
            r = 1 - sm(k)
            st = kp(k, [(0, 1.0), (0.4, 1.0), (1, 0.0)])
            pose = stand(Pose(), dy=-1.6 * st, df=2.0 * st, ln=36 * st)
            arms(pose, bend=10, out=12 * r).r('arm_l', x=-100 * r).r('arm_r', x=-100 * r)
            return pose.r('head', x=-10 * r, z=8 * S(t, 0.6) * r).r('jaw', x=12 + 20 * r)
        return fn

    def smash(mv):
        def fn(t):
            ph, k = phase(t, mob, mv)
            if ph == 'wind':
                c = sm(k)
                pose = stand(Pose(), dy=0.2 * c, df=0.8 * c, ln=-14 * c)
                arms(pose, bend=24 * c, out=14 * c).r('arm_l', x=-168 * c).r('arm_r', x=-168 * c)
                return pose.r('head', x=-16 * c).r('jaw', x=28 * c)
            if ph == 'act':
                qk = sm(min(1, k / 0.3))
                pose = stand(Pose(), dy=0.2 - 2.0 * qk, df=0.8 + 2.2 * qk, ln=-14 + 54 * qk)
                arms(pose, bend=24 - 14 * qk, out=14 - 6 * qk).r('arm_l', x=-168 + 150 * qk).r('arm_r', x=-168 + 150 * qk)
                return pose.r('head', x=-16 + 30 * qk).r('jaw', x=34)
            r = 1 - sm(k)
            st = kp(k, [(0, 1.0), (0.5, 1.0), (1, 0.0)])
            pose = stand(Pose(), dy=-1.8 * st, df=3.0 * st, ln=40 * st)
            arms(pose, bend=12, out=8 * r).r('arm_l', x=-18 * st).r('arm_r', x=-18 * st)
            return pose.r('head', x=14 * r).r('jaw', x=10 + 20 * r)
        return fn

    def raise_(mv):
        def fn(t):
            ph, k = phase(t, mob, mv)
            up = sm(k) if ph == 'wind' else (1.0 if ph == 'act' else 1 - sm(k))
            tr = 0.5 * S(t, 0.15) * up if ph == 'act' else 0.0
            pose = stand(Pose(), dy=-1.2 * up, df=0.0, ln=-8 * up)
            arms(pose, bend=14 * up, out=4 + 70 * up).r('arm_l', x=-120 * up + 6 * tr).r('arm_r', x=-120 * up - 6 * tr)
            for i, nm in enumerate(wbones):
                pose.r(nm, x=(14 + 16 * S(t, 0.4 + 0.05 * i)) * up, z=8 * S(t, 0.5, ph=0.1 * i) * up)
            return pose.r('head', x=-24 * up, z=8 * tr).r('jaw', x=34 * up).r('torso', z=5 * tr)
        return fn
    tmpl = {'swing': swing, 'lunge': lunge, 'smash': smash, 'raise': raise_}

    def hold(pose, k):
        pose.p('body', y=-0.8 * k)
        bp.place(pose)
        arms(pose, bend=10 + 15 * k)
        pose.r('head', x=12 * k).r('jaw', x=20 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=-8.6 * c, z=-1.0 * c).r('torso', x=24 * c + 14 * dead)
        feet = {}
        for s_, back in (('l', 7.0), ('r', 7.6)):
            x0 = bp.ankle0[s_][0]
            feet[s_] = (bp.ankle(x0 - back * c, 58 * c), 58 * c)
        bp.place(pose, feet)
        arms(pose, bend=8 * c, out=4 + 6 * c).r('arm_l', x=-18 * c).r('arm_r', x=-24 * c)
        return pose.r('head', x=26 * c + 24 * dead, z=10 * dead).r('jaw', x=20 * k + 10 * dead)

    a = {'idle': sample(7.2, idle), 'walk': sample(WL, walk, step=WL / 24)}
    for mv, ty in spec.items():
        a[mv] = sample(length(mob, mv), tmpl[ty](mv), loop=False)
    a.update(reactions(hold=hold, collapse=collapse))
    gaits = [gait_entry('walk', WL, WS, 0.0)]
    checks = {'walk': (walk, WL, WS)}
    pts = {}
    for s_ in ('l', 'r'):
        pts['heel_' + s_] = ('foot_' + s_, (0, -bp.ah, 0.9))
        pts['ball_' + s_] = ('foot_' + s_, (0, -bp.ah, -1.8))
    return a, gaits, checks, pts


SPIDERS['salt_scorpion'] = dict(H=4.5, ceph=(7, 3, 7), abd=(8, 3, 9), Lf=6.0, Lt=10.0, up=35.0, cx=3.0, cz=(-2.5, -0.8, 0.8, 2.5), t=1, hurt=4.5)
SPIDERS['great_salt_scorpion'] = dict(H=7.0, ceph=(12, 5, 12), abd=(14, 5, 15), Lf=9.0, Lt=14.0, up=32.0, cx=5.0, cz=(-4.0, -1.3, 1.3, 4.0), t=2, hurt=8.0)


def scorpion(name):
    """塩晶蠍(大蠍も同じ形で大きい)。蜘蛛の骨(頭胸部・前腹部・脚 8 本)に、前の鋏(触肢: 上腕・鋏・動く指)と、
    背の上へ弧を描く尾(5 節 + 毒針)を足す。尾の節は塩の結晶に置き換わり(白く角ばった塊、継ぎ目が淡く光る)、毒針は光る結晶。
    大蠍は尾の先が塩の柱の束、背の板にも塩の結晶が生える。"""
    great = name == 'great_salt_scorpion'
    m, mats, hurt_y, decals = spider(name)
    CHITIN, BELLY, THORN, EYE, FANG, MARK, DARK = range(7)
    SALT, SALT_GLOW = 7, 8
    mats.update({CHITIN: ('hide', (150, 112, 74)), BELLY: ('hide', (204, 176, 132)), THORN: ('bone', (238, 236, 230)), EYE: ('eye', (255, 120, 90)),
                 FANG: ('bone', (60, 44, 34)), MARK: ('hide', (120, 86, 56)), DARK: ('hide', (96, 70, 48)),
                 SALT: ('bone', (240, 238, 234)), SALT_GLOW: ('glow', (255, 196, 210))})
    P_ = SPIDERS[name]
    k = P_['H'] / 4.0
    parts = _parts(m)
    body, abd = parts['body'], parts['abdomen']
    cw, ch, cd = P_['ceph']
    aw, ah, ad = P_['abd']
    for s, sx in (('l', 1), ('r', -1)):
        arm = m.part(body, (sx * cw / 2, -0.5 * k, -cd / 2), (rad(-10), sx * rad(-40), 0), name='palp_' + s)
        m.box(arm, CHITIN, -1.0 * k, -1.0 * k, -5 * k, 2.0 * k, 2.0 * k, 5 * k)
        claw = m.part(arm, (0, 0, -5 * k), (0, sx * rad(60), 0), name='claw_' + s)
        m.box(claw, CHITIN, -1.75 * k, -1.5 * k, -4.0 * k, 3.5 * k, 3.0 * k, 4.0 * k)
        m.box(claw, SALT, -1.0 * k, -2.2 * k, -3.0 * k, 1.2 * k, 0.8 * k, 1.2 * k)                       # 鋏の上の塩の粒
        m.box(claw, DARK, -0.6 * k + sx * 0.8 * k, -0.8 * k, -7.0 * k, 1.2 * k, 1.6 * k, 3.0 * k)        # 動かない指
        finger = m.part(claw, (-sx * 0.8 * k, 0, -4.0 * k), name='finger_' + s)
        m.box(finger, DARK, -0.6 * k, -0.8 * k, -3.0 * k, 1.2 * k, 1.6 * k, 3.0 * k)
    # 尾: 前腹部の後ろから上へ。節ごとに少しずつ細く、上へ曲がる
    prev, z0 = abd, ad
    seg_len, angles = 3.0 * k, (50, 32, 32, 30, 28)
    for i, ang in enumerate(angles):
        seg = m.part(prev, (0, -0.5 * k if i == 0 else 0, z0), (rad(ang), 0, 0), name='tail%d' % (i + 1))
        w = (2.6 - 0.25 * i) * k
        m.box(seg, SALT, -w / 2, -w / 2, 0, w, w, seg_len)
        m.box(seg, SALT, -w / 2 - 0.3 * k, -w / 2 - 0.6 * k, 0.6 * k, 1.0 * k, 1.0 * k, 1.2 * k)       # 角の結晶
        m.box(seg, SALT, w / 2 - 0.7 * k, -w / 2 - 0.4 * k, 1.4 * k, 1.0 * k, 0.8 * k, 1.0 * k)
        decals.append((SALT_GLOW, seg, -w / 2 - 0.1, -0.2 * k, seg_len - 0.4, w + 0.2, 0.4 * k, 0.4))
        prev, z0 = seg, seg_len
    sting = m.part(prev, (0, 0, seg_len), (rad(40), 0, 0), name='stinger')
    m.box(sting, SALT_GLOW, -1.0 * k, -1.0 * k, 0, 2.0 * k, 2.0 * k, 2.2 * k)
    m.box(sting, SALT_GLOW, -0.4 * k, -0.4 * k, 2.0 * k, 0.8 * k, 0.8 * k, 1.8 * k)
    if great:
        for x in (-1.6, 0.0, 1.6):
            m.box(sting, SALT, x * k - 0.5 * k, -3.0 * k, 0.5 * k, 1.0 * k, 2.6 * k, 1.0 * k)    # 塩の柱の束
        for x in (-aw / 3, aw / 3):
            m.box(abd, SALT, x - 1.0, -ah / 2 - 1 - 3.0, ad * 0.3, 2.0, 3.0, 2.0)
            m.box(abd, SALT, x - 0.5, -ah / 2 - 1 - 4.5, ad * 0.6, 1.0, 4.5, 1.0)
    decals += [(SALT_GLOW, abd, -aw / 2 + 1, -ah / 2 - 1.2, ad * 0.4, 1, 0.4, 1), (SALT_GLOW, abd, aw / 2 - 2, -ah / 2 - 1.2, ad * 0.7, 1, 0.4, 1)]
    return m, mats, hurt_y, decals


def scorpion_anims(mob):
    """蠍の動き。歩きは蜘蛛と同じ交互四脚歩行(gait_lib.Spider)。技は鋏の挟み(両の鋏を開いて前へ、指を閉じる)と、
    尾の突き(尾を引いて溜め、前へ振り下ろす)。大蠍は塩の雨(尾を高く振り立てて塩を撒く)と尾の薙ぎ払い(体ごと尾を横へ振る)。"""
    keep = MOVES[mob]
    MOVES[mob] = {'bite': keep['bite']}
    try:
        a, gaits, checks, pts = spider_anims(mob)
    finally:
        MOVES[mob] = keep
    rest = pose_at(a['idle'], 0.0)
    a['bite'] = keyed(mob, 'bite', rest, P(palp_l=(0, -30, 0), palp_r=(0, 30, 0), claw_l=(0, -25, 0), claw_r=(0, 25, 0), finger_l=(0, 30, 0), finger_r=(0, -30, 0),
                                         body=(-8, 0, 0), body_p=(0, 0.6, 1.0)),
                      P(palp_l=(0, 25, 0), palp_r=(0, -25, 0), claw_l=(0, 15, 0), claw_r=(0, -15, 0), finger_l=(0, -10, 0), finger_r=(0, 10, 0),
                        body=(6, 0, 0), body_p=(0, -0.3, -1.5)), hit=0.3)
    a['sting'] = keyed(mob, 'sting', rest, P(tail1=(-20, 0, 0), tail2=(-15, 0, 0), tail3=(-10, 0, 0), stinger=(-30, 0, 0), body=(-6, 0, 0)),
                       P(tail1=(30, 0, 0), tail2=(25, 0, 0), tail3=(20, 0, 0), tail4=(15, 0, 0), stinger=(25, 0, 0), body=(8, 0, 0), body_p=(0, -0.4, -1.0)), hit=0.25)
    if 'rain' in MOVES[mob]:
        a['rain'] = keyed(mob, 'rain', rest, P(tail1=(-25, 0, 0), tail2=(-15, 0, 0), stinger=(-20, 0, 0), body=(-10, 0, 0), body_p=(0, 1.0, 0)),
                          P(tail1=(-30, 0, 0), tail2=(-20, 0, 0), stinger=(-30, 0, 0), body=(-10, 0, 0), body_p=(0, 1.0, 0)),
                          shake=lambda t: P(tail1=(0, 12 * S(t, 0.2), 0), tail3=(0, 18 * S(t, 0.2, ph=0.2), 0), stinger=(0, 0, 20 * S(t, 0.15))))
    if 'sweep' in MOVES[mob]:
        a['sweep'] = keyed(mob, 'sweep', rest, P(body=(0, -35, 0), tail1=(0, 40, 0), tail2=(0, 20, 0), palp_l=(0, -20, 0), palp_r=(0, 20, 0)),
                           P(body=(0, 50, 0), tail1=(0, -60, 0), tail2=(0, -35, 0), tail3=(0, -20, 0)), hit=0.35)
    return a, gaits, checks, pts


def coin_jackal():
    """硬貨豺。狼の骨(平原狼と同じ)で、砂色の細い体・大きな耳。背から首と尾の付け根へ、古いヴェル硬貨が鱗のように重なって生える
    (遺跡の硬貨を埋めて集めるうちに体へ食い込んだ)。硬貨の縁は金、真ん中は器の紋の打ち出し(淡く光る)。"""
    m, mats, hy, decals = wolf()
    FUR, PALE, DARK, NOSE, EYE, TOOTH = range(6)
    GOLD, GOLD_DARK, SHINE = 6, 7, 8
    mats.update({FUR: ('fur', (196, 160, 104)), PALE: ('fur', (236, 218, 180)), DARK: ('fur', (140, 104, 64)), EYE: ('eye', (255, 210, 90)),
                 GOLD: ('metal', (226, 184, 72)), GOLD_DARK: ('metal', (168, 128, 44)), SHINE: ('glow', (255, 232, 140))})
    parts = _parts(m)
    for s in ('l', 'r'):
        ear = parts['ear_' + s]
        sx = 1 if s == 'l' else -1
        m.box(ear, FUR, 0 if sx > 0 else -2, -3.5, -0.8, 2, 4, 1.6)          # 大きな耳
    # 硬貨の鱗(背の線に沿って 2 列ずつ、少しずつ重ねる)
    for part, zs, y in ((parts['neck'], (-6.5, -4.5, -2.5), -1.9), (parts['chest'], (-7, -5, -3, -1), -4.1), (parts['loin'], (1, 3, 5, 7), -3.6)):
        for i, z in enumerate(zs):
            for x in (-1.6, 0.4):
                m.box(part, GOLD if (i + int(x > 0)) % 2 == 0 else GOLD_DARK, x, y - 0.6, z, 1.2, 0.6, 1.6)
            decals.append((SHINE, part, -0.4, y - 0.8, z + 0.4, 0.8, 0.4, 0.8))
    m.box(parts['tail1'], GOLD, -0.7, -1.4, 0.5, 1.4, 0.5, 1.4)
    return m, mats, hy, decals


def mirage_fox():
    """蜃気楼の狐(モチーフ: フェネック。調べた事: 犬の仲間で一番小さく、体に比べて一番大きな三角の耳(熱を逃がし、砂の下の獲物の音を聞く)、
    麦わら色の毛と白い腹、黒い鼻、先の黒い太い尾(体の半分ほど)、細い脚、足の裏まで毛が生える。体の 4 倍の距離を跳ぶ。
    モンハンの狐の大型(タマミツネ)からは、しなやかに滑るような身のこなし・尾を大きく振る見せ場・幻のような技で惑わす形を借りる。形は写さない)。
    骨は狼(平原狼と同じ)。ファンタジーの要素(コンセプト「渇きと硬貨」、荒野の陽炎): 本物の尾の両脇に、陽炎でできた 2 本の幻の尾が揺れる
    (淡い金に光る、熱で揺らぐ段)。額には磨かれた古い硬貨が埋まり、鏡のように光って幻を映す(幻の分身はここから出る)。"""
    m, mats, hy, decals = wolf()
    FUR, PALE, DARK, NOSE, EYE, TOOTH = range(6)
    HEAT, HEAT2, COIN, SHINE = 6, 7, 8, 9
    mats.update({FUR: ('fur', (218, 186, 130)), PALE: ('fur', (246, 236, 212)), DARK: ('fur', (176, 118, 70)), EYE: ('eye', (255, 226, 130)),
                 HEAT: ('glow', (255, 232, 170)), HEAT2: ('glow', (255, 206, 120)), COIN: ('metal', (226, 184, 72)), SHINE: ('glow', (255, 244, 200))})
    parts = _parts(m)
    for s_ in ('l', 'r'):
        ear = parts['ear_' + s_]
        m.box(ear, FUR, -1.6, -5.5, -0.4, 3.2, 5.5, 0.8)                   # 大きな三角の耳(段で尖らせる)
        m.box(ear, FUR, -1.0, -7.5, -0.4, 2.0, 2.0, 0.8)
        m.box(ear, FUR, -0.5, -8.5, -0.4, 1.0, 1.0, 0.8)
        decals.append((PALE, ear, -1.0, -6.5, -0.6, 2.0, 5.0, 0.4))         # 耳の内の白い毛
    t1, t2, t3 = parts['tail1'], parts['tail2'], parts['tail3']
    m.box(t2, FUR, -2, -2, 0, 4, 4, 4.5)                                    # 太い尾
    m.box(t3, FUR, -1.8, -1.8, 0, 3.6, 3.6, 4)
    m.box(t3, DARK, -1.4, -1.4, 3.6, 2.8, 2.8, 1.5)                         # 先の黒(濃い)
    for side, sx in (('l', 1), ('r', -1)):                                  # 陽炎の幻の尾 2 本
        g1 = m.part(t1, (sx * 0.8, -0.5, 1.0), (rad(-8), rad(sx * 34), 0), name='mirage_' + side)
        m.box(g1, HEAT2, -1.2, -1.2, 0, 2.4, 2.4, 3.5)
        g2 = m.part(g1, (0, 0, 3.5), (rad(-6), rad(sx * 10), 0), name='mirage2_' + side)
        m.box(g2, HEAT, -1.6, -1.6, 0, 3.2, 3.2, 3.5)
        g3 = m.part(g2, (0, 0, 3.5), (rad(10), 0, 0), name='mirage3_' + side)
        m.box(g3, HEAT, -1.1, -1.1, 0, 2.2, 2.2, 3.0)
        m.box(g3, HEAT2, -0.6, -0.6, 3.0, 1.2, 1.2, 1.2)
    head = parts['head']
    m.box(head, COIN, -1.0, -2.7, -3.9, 2.0, 0.5, 2.0)                      # 額の硬貨の鏡
    decals.append((SHINE, head, -0.6, -2.95, -3.5, 1.2, 0.4, 1.2))
    return m, mats, hy, decals


def mirage_fox_anims():
    """蜃気楼の狐の動き。歩き・噛みつき・跳びかかりは狼の骨の動き。幻(額の硬貨を光らせる): 前脚を踏ん張って頭を高く上げ、
    3 本の尾を扇のように開いて振る。"""
    mob = 'mirage_fox'
    a, gaits, checks, pts = wolf_anims(mob, mirage_fox)
    rest = pose_at(a['idle'], 0.0)
    a['mirage'] = keyed(mob, 'mirage', rest, P(neck=(-25, 0, 0), head=(-10, 0, 0), tail1=(-30, 0, 0), mirage_l=(0, 25, 0), mirage_r=(0, -25, 0)),
                        P(neck=(-35, 0, 0), head=(-20, 0, 0), tail1=(-45, 0, 0), mirage_l=(-20, 45, 0), mirage_r=(-20, -45, 0),
                          mirage2_l=(0, 20, 0), mirage2_r=(0, -20, 0)), hit=0.3,
                        shake=lambda t: P(tail1=(0, 10 * S(t, 0.3), 0), mirage_l=(0, 12 * S(t, 0.25), 0), mirage_r=(0, -12 * S(t, 0.25), 0)))
    return a, gaits, checks, pts


def vulture():
    """火の羽の禿鷲(モチーフ: シロエリハゲワシ・ミミヒダハゲワシ。調べた事: 羽の無い頭と首(血で汚れないため。暑い時は首を伸ばし、肌が赤くなる)、
    首の付け根の白い襟巻き、鉤の大きな嘴、黄色い目、翼は広くて先の初列風切が指のように分かれる(上昇気流に乗って輪を描く)、
    正面から見ると翼を浅い V に上げる、足の爪は弱く歩くのに向く、獲物を見つけると舞い降りて首を伸ばして走り寄る。
    モンハンの鳥竜(イャンクック・イャンガルルガ)からは、走り寄って啄む連打・低く構えた首・空へ上がって狙った所へ急降下する形を借りる。形は写さない)。
    骨: body(骨盤)> thigh > shin > foot(二足)、body > torso(胸)> neck > head(> beak)、torso > wing > wing_mid > wing_tip、body > tail。
    ファンタジーの要素(コンセプト「渇きと硬貨」: 旱魃で死んだ者から、残った願いの火を啄んできた): 初列風切と尾羽の先が願いの金の火になって燃え、
    白い襟巻きは古い硬貨の重なった襟に置き換わる。"""
    m = Model()
    DARK, BROWN, PALE, SKIN, BEAK, LEG, CLAW, EYE, FIRE, FIRE2, COIN, COIN_D = range(12)
    mats = {DARK: ('fur', (64, 50, 42)), BROWN: ('fur', (120, 92, 64)), PALE: ('fur', (214, 198, 170)), SKIN: ('flesh', (196, 104, 88)),
            BEAK: ('bone', (226, 210, 170)), LEG: ('hide', (178, 168, 156)), CLAW: ('bone', (60, 54, 50)), EYE: ('eye', (255, 220, 90)),
            FIRE: ('glow', (255, 168, 60)), FIRE2: ('glow', (255, 226, 130)), COIN: ('metal', (226, 184, 72)), COIN_D: ('metal', (168, 128, 44))}
    body = m.part(m.root, (0, 12.0, 0), name='body')
    m.box(body, BROWN, -3, -2.5, -1, 6, 5, 6)                               # 腰と腹
    feet = {}
    for s_, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 2.2, 1.5, 1.5), (rad(-35), 0, 0), name='thigh_' + s_)
        m.box(th, BROWN, -1.5, -0.8, -1.5, 3, 4.5, 3)                      # 羽の脛当て
        sh = m.part(th, (0, 4.0, 0), (rad(55), 0, 0), name='shin_' + s_)
        m.box(sh, LEG, -0.7, -0.2, -0.7, 1.4, 5.0, 1.4)
        ft = m.part(sh, (0, 4.8, 0), (rad(-20), 0, 0), name='foot_' + s_)
        for (zz, xx, ln) in ((-1, -0.9, 3.2), (-1, 0.0, 3.6), (-1, 0.9, 3.2)):  # 前の 3 本の指と爪
            m.box(ft, LEG, xx - 0.4, -0.5, zz - ln, 0.8, 0.8, ln)
            m.box(ft, CLAW, xx - 0.3, -0.3, zz - ln - 0.8, 0.6, 0.6, 0.8)
        m.box(ft, LEG, -0.4, -0.5, 0.0, 0.8, 0.8, 1.6)                        # 後ろの指
        feet[s_] = ft
    torso = m.part(body, (0, -1.5, 0), (rad(-28), 0, 0), name='torso')
    m.box(torso, DARK, -3.5, -3.5, -9, 7, 7, 9.5)                           # 胸と背
    m.box(torso, BROWN, -3, 2.8, -8.5, 6, 1.2, 8)                           # 胸の羽
    # 硬貨の襟(首の付け根を巻く。白い襟巻きの置き換え)
    m.box(torso, COIN_D, -3.2, -4.0, -10.5, 6.4, 6.0, 2.5)
    for (xx, yy) in ((-2.6, -3.6), (-0.8, -4.2), (1.0, -4.2), (2.6, -3.6), (-3.4, -1.6), (3.0, -1.6), (-2.6, 0.6), (2.6, 0.6), (-0.8, 1.2), (1.0, 1.2)):
        m.box(torso, COIN, xx - 0.8, yy - 0.8, -11.2, 1.6, 1.6, 0.5)
    neck = m.part(torso, (0, -1.0, -10.5), (rad(-35), 0, 0), name='neck')
    m.box(neck, SKIN, -1.0, -1.0, -5.0, 2.0, 2.0, 5.5)                      # 羽の無い首
    head = m.part(neck, (0, 0, -5.0), (rad(55), 0, 0), name='head')
    m.box(head, SKIN, -1.6, -1.9, -3.2, 3.2, 3.0, 3.6)
    beak = m.part(head, (0, -0.6, -3.2), name='beak')
    m.box(beak, BEAK, -0.9, -0.8, -3.0, 1.8, 1.8, 3.0)
    m.box(beak, BEAK, -0.7, 0.6, -3.3, 1.4, 1.4, 1.0)                       # 鉤
    m.box(beak, CLAW, -0.5, 1.6, -3.1, 1.0, 0.6, 0.6)
    wings = {}
    for s_, sx in (('l', 1), ('r', -1)):                                    # 翼(広げた形で作り、たたむのは動きで)
        w1 = m.part(torso, (sx * 3.2, -2.6, -6.5), name='wing_' + s_)
        m.box(w1, DARK, 0 if sx > 0 else -6, -0.7, -1.5, 6, 1.4, 6)          # 雨覆
        m.box(w1, BROWN, 0 if sx > 0 else -6, -0.5, 4.5, 6, 1.0, 2)
        w2 = m.part(w1, (sx * 6, 0, 0), name='wing_mid_' + s_)
        m.box(w2, DARK, 0 if sx > 0 else -7, -0.6, -1.5, 7, 1.2, 5)
        m.box(w2, BROWN, 0 if sx > 0 else -7, -0.4, 3.5, 7, 0.8, 4)          # 次列風切
        w3 = m.part(w2, (sx * 7, 0, 0), name='wing_tip_' + s_)
        for i in range(5):                                                   # 初列風切: 指のように分かれ、先が願いの火
            ln = 8.0 - i * 0.9
            zz = -1.2 + i * 1.6
            m.box(w3, DARK, 0 if sx > 0 else -ln * 0.55, -0.4, zz, ln * 0.55, 0.8, 1.2)
            m.box(w3, FIRE if i % 2 else FIRE2, (ln * 0.55 if sx > 0 else -ln), -0.35, zz + 0.1, ln * 0.45, 0.7, 1.0)
        wings[s_] = w1
    tail = m.part(body, (0, -1.0, 4.5), (rad(-12), 0, 0), name='tail')
    m.box(tail, DARK, -3, -0.5, 0, 6, 1, 4.5)
    for i, xx in enumerate((-2.4, -0.8, 0.8, 2.4)):
        m.box(tail, FIRE if i % 2 else FIRE2, xx - 0.7, -0.4, 4.5, 1.4, 0.8, 2.0)   # 尾羽の先の火
    ground_biped(m, body, 0.4)
    decals = [(EYE, head, -1.7, -1.1, -2.6, 0.4, 0.8, 0.8), (EYE, head, 1.3, -1.1, -2.6, 0.4, 0.8, 0.8),
              (PALE, torso, -3.0, 3.6, -8.0, 6, 0.4, 7), (SKIN, head, -1.2, -2.1, -2.8, 2.4, 0.4, 2.4)]
    return m, mats, 9.0, decals


def vulture_anims():
    """火の羽の禿鷲の動き。地上: 翼をたたみ、首を低く前へ出してよたよた歩く(Biped)。空: 翼を広げてゆっくりはばたき、脚は後ろへたたむ(fly、
    Java が空にいる間だけ流す)。技: 急降下(空で翼を半分たたんで狙い、翼を後ろへ流して脚を前へ突き出して落ちる。着いた所で翼を広げて踏ん張る)・
    啄み(地上。首を引いて振り下ろす)・火の羽(空。翼を前へ打ち振って燃える羽を飛ばす)。"""
    mob = 'fire_vulture'
    bp = Biped(Skel(vulture()[0]), heel=1.6, ball=3.0)

    def fold(pose, c=1.0):
        """翼をたたむ(c = 1 で、たたみ切り): 上腕は後ろへ、前腕は前へ折り返し、手は後ろへ(Z 字)。"""
        pose.r('wing_l', y=80 * c, z=-10 * c).r('wing_r', y=-80 * c, z=10 * c)
        pose.r('wing_mid_l', y=-160 * c).r('wing_mid_r', y=160 * c)
        pose.r('wing_tip_l', y=165 * c).r('wing_tip_r', y=-165 * c)
        return pose

    def flap(pose, p, amp=1.0):
        """はばたき(p: 位相 0〜1)。打ち下ろし → 打ち上げ。手先は遅れて振れる。"""
        a = math.sin(2 * math.pi * p)
        b = math.sin(2 * math.pi * (p - 0.12))
        pose.r('wing_l', z=-(10 + 32 * a) * amp, y=-6 * amp).r('wing_r', z=(10 + 32 * a) * amp, y=6 * amp)
        pose.r('wing_mid_l', z=-12 * b * amp).r('wing_mid_r', z=12 * b * amp)
        pose.r('wing_tip_l', z=-16 * b * amp, y=-8 * amp).r('wing_tip_r', z=16 * b * amp, y=8 * amp)
        return pose

    def tuck(pose, c=1.0):
        """脚を後ろへたたむ(空)。"""
        for s_ in ('l', 'r'):
            pose.r('thigh_' + s_, x=-60 * c).r('shin_' + s_, x=-40 * c).r('foot_' + s_, x=30 * c)
        return pose

    def stand(pose, dy=0.0, df=0.0, lean=0.0, feet=None):
        pose.p('body', y=dy, z=-df).r('torso', x=lean)
        bp.place(pose, feet)
        return pose

    def idle(t):
        br = S(t, 3.2)
        pose = stand(Pose(), dy=0.1 * br, lean=1.5 * br)
        fold(pose)
        look = kp(t % 6.4, [(0, 0.0), (2.0, 0.0), (2.3, 1.0), (4.0, 1.0), (4.3, -0.6), (5.8, -0.6), (6.1, 0.0), (6.4, 0.0)])
        return pose.r('neck', x=4 * br, y=20 * look).r('head', y=10 * look, x=-3 * br).r('tail', x=3 * S(t, 1.6))

    # 歩き: 0.9 ブロック/秒。周期 0.8 秒・歩幅 11.5px・接地率 0.62
    WL, WS, WD = 0.8, 11.5, 0.62
    def walk_extra(pose, p, yw):
        fold(pose)
        bob = math.cos(4 * math.pi * p)
        pose.r('neck', x=-6 + 10 * bob, y=-yw * 0.6).r('head', x=-6 * bob).r('tail', y=6 * math.sin(2 * math.pi * p))
    walk = bp.gait(WL, WS, WD, lambda p: dict(dy=-0.3 + 0.2 * math.cos(4 * math.pi * (p - WD / 2)), lean=4),
                   lift=1.4, strike=10, toe_off=26, yaw=10, roll=5, sway=0.5, extra=walk_extra)

    def air(t, amp=1.0, L=0.9):
        p = (t / L) % 1.0
        pose = Pose().p('body', y=-1.0 * math.sin(2 * math.pi * (p + 0.25))).r('torso', x=18).r('body', x=-10)
        tuck(pose)
        flap(pose, p, amp)
        return pose.r('neck', x=-10).r('head', x=8).r('tail', x=-8)

    def swoop(t):
        ph_, k = phase(t, mob, 'swoop')
        if ph_ == 'wind':                                                   # 宙で翼を半分たたみ、首を伸ばして狙う
            c = sm(k)
            pose = air(t, 1 - 0.7 * c)
            fold(pose, 0.35 * c)
            return pose.r('neck', x=-12 * c).r('head', x=14 * c)
        if ph_ == 'act':                                                    # 翼を後ろへ流し、脚を前へ突き出して落ちる
            pose = Pose().r('body', x=20).r('torso', x=6)
            fold(pose, 0.55)
            pose.r('wing_l', z=-30).r('wing_r', z=30)
            for s_ in ('l', 'r'):
                pose.r('thigh_' + s_, x=50).r('shin_' + s_, x=-35).r('foot_' + s_, x=-25)
            return pose.r('neck', x=-20).r('head', x=20).r('tail', x=-15)
        r = 1 - sm(k)                                                       # 着いて翼を広げて踏ん張り、たたむ
        pose = stand(Pose(), dy=-1.2 * r, lean=-14 * r)
        fold(pose, 1 - r)
        flap(pose, 0.25, 0.6 * r)
        return pose.r('neck', x=14 * r).r('head', x=-10 * r)

    rest = pose_at(sample(3.2, idle), 0.0)
    a = {'idle': sample(6.4, idle), 'walk': sample(WL, walk, step=WL / 24), 'fly': sample(0.9, air, step=0.9 / 18)}
    a['swoop'] = sample(length(mob, 'swoop'), swoop, loop=False)
    a['peck'] = keyed(mob, 'peck', rest, P(neck=(-40, 0, 0), head=(10, 0, 0), torso=(-6, 0, 0)),
                      P(neck=(55, 0, 0), head=(20, 0, 0), torso=(14, 0, 0), body_p=(0, -0.6, -1.2)), hit=0.3)
    fly0 = pose_at(a['fly'], 0.0)
    a['feather'] = keyed(mob, 'feather', fly0, P(wing_l=(0, 40, -30), wing_r=(0, -40, 30), neck=(-10, 0, 0)),
                         P(wing_l=(0, -55, 25), wing_r=(0, 55, -25), wing_tip_l=(0, -30, 0), wing_tip_r=(0, 30, 0), neck=(10, 0, 0)), hit=0.3)

    def hold(pose, k):
        pose.p('body', y=-0.5 * k)
        bp.place(pose)
        fold(pose)
        pose.r('neck', x=-20 * k).r('head', x=10 * k)

    def collapse(pose, k, dead):
        # 脚を折って腹を地に着け、翼をだらりと広げ、首を前へ垂らす
        c = sm(k)
        pose.p('body', y=-4.5 * c)
        feet_ = {}
        for s_, back in (('l', 2.4), ('r', 2.8)):
            x0 = bp.ankle0[s_][0]
            feet_[s_] = (bp.ankle(x0 - back * c, 40 * c), 40 * c)
        bp.place(pose, feet_)
        fold(pose, 1 - 0.6 * c)
        pose.r('wing_l', z=20 * c).r('wing_r', z=-20 * c)
        return pose.r('torso', x=10 * c).r('neck', x=30 * c + 30 * dead).r('head', x=10 * c + 20 * dead)

    a.update(reactions(hold=hold, collapse=collapse))
    gaits = [gait_entry('walk', WL, WS, 0.0)]
    checks = {'walk': (walk, WL, WS)}
    pts = {}
    for s_ in ('l', 'r'):
        pts['heel_' + s_] = ('foot_' + s_, (0, -bp.ah, 1.6))
        pts['ball_' + s_] = ('foot_' + s_, (0, -bp.ah, -3.0))
    return a, gaits, checks, pts


def human():
    """人型(盗賊の体。依頼者の指示 2026-11-14: 盗賊は人型)。背を起こした人の割合: 脚 12・胴 12・頭 7(高さ 2 ブロック弱)。
    骨は二足の約束(body > thigh > shin > foot、body > torso > head・arm > forearm)。手は爪の無い人の手。"""
    m = Model()
    SKIN, DARK, RAG, EYE, HOLE, CRACK, CLAW = range(7)
    mats = {SKIN: ('flesh', (176, 130, 92)), DARK: ('hide', (96, 70, 48)), RAG: ('cloth', (196, 172, 128)), EYE: ('flat', (40, 30, 24)),
            HOLE: ('flat', (40, 30, 24)), CRACK: ('flat', (150, 112, 80)), CLAW: ('hide', (150, 110, 78))}
    body = m.part(m.root, (0, 12.0, 0), name='body')
    m.box(body, RAG, -4, -1.5, -2, 8, 3, 4)                                 # 腰
    for s, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 2.0, 1.0, 0), (rad(-4), 0, 0), name='thigh_' + s)
        m.box(th, RAG, -1.9, -0.5, -1.9, 3.8, 6.5, 3.8)
        sh = m.part(th, (0, 6.0, 0), (rad(8), 0, 0), name='shin_' + s)
        m.box(sh, RAG, -1.8, -0.3, -1.8, 3.6, 5.6, 3.6)
        ft = m.part(sh, (0, 5.3, 0), (rad(-4), 0, 0), name='foot_' + s)
        m.box(ft, DARK, -1.9, -0.6, -3.2, 3.8, 1.6, 4.6)                   # 革の靴
    torso = m.part(body, (0, -1.0, 0), (rad(3), 0, 0), name='torso')
    m.box(torso, RAG, -4, -12, -2, 8, 12, 4)
    cb = m.part(torso, (0, -11, 2), name='cloth_b')                        # 背の布
    m.box(cb, RAG, -3.5, 0, 0, 7, 10, 0.6)
    head = m.part(torso, (0, -12, 0), name='head')
    m.box(head, SKIN, -3.5, -7, -3.5, 7, 7, 7)
    for s, sx in (('l', 1), ('r', -1)):
        a = m.part(torso, (sx * 5.5, -11.2, 0), (0, 0, rad(-3 * sx)), name='arm_' + s)
        m.box(a, RAG, -1.5, -0.8, -1.5, 3, 6.8, 3)
        fa = m.part(a, (0, 5.8, 0), (rad(-8), 0, 0), name='forearm_' + s)
        m.box(fa, SKIN, -1.3, -0.2, -1.3, 2.6, 5.2, 2.6)
        m.box(fa, SKIN, -1.4, 4.8, -1.5, 2.8, 1.6, 3.0)                    # 手
    ground_biped(m, body, 1.0)
    decals = [(EYE, head, -2.4, -4.2, -3.7, 1.2, 0.8, 0.3), (EYE, head, 1.2, -4.2, -3.7, 1.2, 0.8, 0.3)]
    return m, mats, 18.0, decals


def human_anims(mob, build):
    """人型の動き(盗賊)。背を起こした普通の歩き: かかとから着き、腕を脚と逆に振る。崩れる時は膝を着いて前へ倒れる。"""
    bp = Biped(Skel(build()[0]), heel=1.0, ball=2.0)

    def arms(pose, swing=0.0, bend=0.0, out=3.0):
        pose.r('arm_l', x=-swing, z=-out).r('forearm_l', x=-bend).r('arm_r', x=swing, z=out).r('forearm_r', x=-bend)
        return pose

    def stand(pose, dy=0.0, df=0.0, lean=0.0, feet=None):
        pose.p('body', y=dy, z=-df).r('torso', x=lean)
        bp.place(pose, feet)
        return pose

    def idle(t):
        br = S(t, 3.0)
        pose = stand(Pose(), dy=0.15 * br, lean=1.5 * br).r('torso', z=1.5 * S(t, 6.0))
        arms(pose, swing=2 * S(t, 6.0), bend=8, out=3 + br)
        return pose.r('head', y=8 * S(t, 6.0, ph=0.3), x=2 * br).r('cloth_b', x=2 * S(t, 3.0))

    # 歩き: 1.3 ブロック/秒。周期 0.92 秒・歩幅 19px・接地率 0.62
    WL, WS, WD = 0.92, 19.0, 0.62
    def walk_extra(pose, p, yw):
        arms(pose, swing=22 * math.cos(2 * math.pi * p), bend=12, out=3)
        pose.r('head', y=-yw * 0.5).r('cloth_b', x=8 + 4 * math.cos(4 * math.pi * p))
    walk = bp.gait(WL, WS, WD, lambda p: dict(dy=-1.0 + 0.4 * math.cos(4 * math.pi * (p - WD / 2)), lean=5),
                   lift=2.2, strike=12, toe_off=28, yaw=8, roll=3, sway=0.5, extra=walk_extra)

    def hold(pose, k):
        pose.p('body', y=-0.8 * k)
        bp.place(pose)
        arms(pose, bend=10 + 25 * k)
        pose.r('head', x=14 * k).r('torso', x=10 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=-6.4 * c, z=-1.0 * c).r('torso', x=22 * c + 16 * dead)
        feet = {}
        for s_, back in (('l', 5.0), ('r', 5.6)):
            x0 = bp.ankle0[s_][0]
            feet[s_] = (bp.ankle(x0 - back * c, 58 * c), 58 * c)
        bp.place(pose, feet)
        arms(pose, bend=8 * c, out=3 + 6 * c).r('arm_l', x=-18 * c).r('arm_r', x=-24 * c)
        return pose.r('head', x=24 * c + 24 * dead, z=10 * dead)

    a = {'idle': sample(6.0, idle), 'walk': sample(WL, walk, step=WL / 24)}
    a.update(reactions(hold=hold, collapse=collapse))
    gaits = [gait_entry('walk', WL, WS, 0.0)]
    checks = {'walk': (walk, WL, WS)}
    pts = {}
    for s_ in ('l', 'r'):
        pts['heel_' + s_] = ('foot_' + s_, (0, -bp.ah, 1.0))
        pts['ball_' + s_] = ('foot_' + s_, (0, -bp.ah, -2.0))
    return a, gaits, checks, pts


def bandit_base():
    """盗賊(元の大きさ)。人型に、頭の布(巻いた布と顔を覆う布。目のところだけ開く)・砂色の上着・赤い腰帯・斜めの革の帯・ゆったりした下衣。
    胸の真ん中に遺跡の器の欠片が埋まり、金に光る(遺跡の遺物の力)。右手に曲刀(描画で持たせる)。"""
    m, mats, hy, decals = human()
    WRAP, SASH, LEATHER, SHARD, SHARD_GLOW = 7, 8, 9, 10, 11
    mats.update({WRAP: ('cloth', (70, 72, 110)), SASH: ('cloth', (168, 52, 40)), LEATHER: ('hide', (96, 66, 42)), SHARD: ('bone', (176, 104, 60)),
                 SHARD_GLOW: ('glow', (255, 206, 90))})
    parts = _parts(m)
    m.box(parts['head'], WRAP, -3.8, -7.6, -3.8, 7.6, 3.4, 7.6)                # 頭に巻いた布
    m.box(parts['head'], WRAP, -3.7, -3.3, -3.8, 7.4, 3.4, 0.8)                # 顔を覆う布(目の所だけ開く)
    tail = m.part(parts['head'], (0, -6, 3.6), name='wrap_tail')
    m.box(tail, WRAP, -1, 0, 0, 2, 6, 1)
    m.box(parts['torso'], 2, -4.3, -12.2, -2.3, 8.6, 9, 4.6)                  # 上着
    m.box(parts['torso'], SASH, -4.4, -3.6, -2.4, 8.8, 1.6, 4.8)              # 腰帯
    m.box(parts['torso'], LEATHER, -3.2, -11.8, -2.5, 1.2, 8.5, 0.5)          # 斜めの革の帯
    shard = m.part(parts['torso'], (0.8, -8, -2.5), name='shard')
    m.box(shard, SHARD, -1.2, -1.2, -0.4, 2.4, 2.4, 0.8)
    decals.append((SHARD_GLOW, shard, -0.6, -0.6, -0.6, 1.2, 1.2, 0.4))
    for s in ('l', 'r'):
        m.box(parts['thigh_' + s], 2, -2.3, 0, -2.3, 4.6, 6.2, 4.6)           # ゆったりした下衣
        m.box(parts['shin_' + s], LEATHER, -2.0, 3.0, -2.0, 4.0, 1.0, 4.0)    # 脛に巻いた革
    m.part(parts['forearm_r'], (0, 5.8, -0.5), name='sword')
    return m, mats, hy, decals


def bandit_anims_base(mob, build):
    a, gaits, checks, pts = human_anims(mob, build)
    rest = mix(pose_at(a['idle'], 0.0), P(torso=(4, 0, 0), arm_r=(-30, 0, 0), forearm_r=(-25, 0, 0), sword=(70, 0, 0)), 1.0)
    a['idle'] = sample(2.0, lambda t: mix(rest, P(torso=(2 * S(t, 2.0), 0, 0), head=(0, 6 * S(t, 2.0, ph=0.25), 0)), 1.0))
    return a, gaits, checks, pts, rest


def bandit_anims():
    """盗賊の動き。歩きは人型の二足(曲刀を前に構える)。切り付け(振りかぶって袈裟に)と、目潰しの砂(左手で砂を掬って投げる)。"""
    mob = 'bandit'
    a, gaits, checks, pts, rest = bandit_anims_base(mob, bandit_base)
    a['slash'] = keyed(mob, 'slash', rest, P(torso=(-6, -25, 0), arm_r=(-150, 0, -10), forearm_r=(-20, 0, 0)),
                       P(torso=(16, 30, 0), arm_r=(-15, 0, 25), forearm_r=(-10, 0, 0), sword=(40, 0, 0), body_p=(0, -0.3, -1.0)), hit=0.3)
    a['sand'] = keyed(mob, 'sand', rest, P(torso=(25, 10, 0), arm_l=(-10, 0, -10), forearm_l=(-20, 0, 0), body_p=(0, -1.2, 0)),
                      P(torso=(-5, -20, 0), arm_l=(-110, 0, 20), forearm_l=(-5, 0, 0)), hit=0.2)
    return a, gaits, checks, pts


CHIEF_K = 1.3


def chief_base():
    """盗賊頭(元の大きさ)。盗賊の体に、器の欠片と古い硬貨を縫い付けた鎧(胸・肩・腰の垂れ)、大きな頭の布と赤い外套。
    胸の欠片は大きく、周りに光るひびが広がる。右手に大きな曲刀。"""
    m, mats, hy, decals = bandit_base()
    COIN, PLATE, CAPE, GLOW2 = 12, 13, 14, 15
    mats.update({COIN: ('metal', (214, 172, 70)), PLATE: ('metal', (120, 104, 84)), CAPE: ('cloth', (132, 36, 32)), GLOW2: ('glow', (255, 180, 70))})
    parts = _parts(m)
    m.box(parts['torso'], PLATE, -4.6, -12.4, -2.8, 9.2, 6, 5.6)                # 胸当て
    for i, x in enumerate((-3, -1, 1, 3)):
        for j, y in enumerate((-12, -10, -8)):
            if (i + j) % 2 == 0: m.box(parts['torso'], COIN, x - 0.7, y, -3.1, 1.4, 1.4, 0.4)   # 縫い付けた硬貨
    for s_ in ('l', 'r'):
        m.box(parts['arm_' + s_], PLATE, -2.2, -1.6, -2.2, 4.4, 3, 4.4)        # 肩当て
        m.box(parts['arm_' + s_], COIN, -1, -2.2, -1, 2, 0.6, 2)
    m.box(parts['torso'], PLATE, -4.6, -4, -2.8, 9.2, 3, 5.6)                   # 腰の垂れ
    m.box(parts['head'], 7, -4.2, -8.2, -4.2, 8.4, 4, 8.4)                      # 大きな頭の布
    m.box(parts['cloth_b'], CAPE, -4.4, 0, 0.6, 8.8, 15, 1)                     # 外套
    m.box(parts['shard'], 10, -1.8, -1.8, -0.7, 3.6, 3.6, 0.9)
    decals += [(GLOW2, parts['torso'], -2.8, -10.5, -3.0, 0.4, 3, 0.4), (GLOW2, parts['torso'], 3.0, -10, -3.0, 0.4, 2.5, 0.4),
               (GLOW2, parts['torso'], -1.5, -6.4, -3.0, 3, 0.4, 0.4)]
    return m, mats, hy, decals


def chief():
    return scale_model(chief_base(), CHIEF_K)


def chief_anims():
    """盗賊頭の動き。大きな曲刀の振り下ろし(切り付け)、両手の叩き割り(重い。溜めが長い)、守りの構え、呼び子(左手を口へ)。"""
    mob = 'bandit_chief'
    a, gaits, checks, pts, rest = bandit_anims_base(mob, chief_base)
    a['slash'] = keyed(mob, 'slash', rest, P(torso=(-8, -25, 0), arm_r=(-155, 0, -10), forearm_r=(-20, 0, 0)),
                       P(torso=(18, 30, 0), arm_r=(-15, 0, 25), forearm_r=(-10, 0, 0), sword=(40, 0, 0), body_p=(0, -0.3, -1.2)), hit=0.3)
    a['cleave'] = keyed(mob, 'cleave', rest, P(torso=(-18, 0, 0), arm_r=(-175, 0, 0), arm_l=(-175, 0, 0), forearm_r=(-10, 0, 0), sword=(-20, 0, 0)),
                        P(torso=(34, 0, 0), arm_r=(-30, 0, 0), arm_l=(-30, 0, 0), sword=(50, 0, 0), body_p=(0, -1.5, -1)), hit=0.4,
                        shake=lambda t: P(arm_r=(2 * S(t, 0.1), 0, 0)))
    a['guard'] = keyed(mob, 'guard', rest, P(arm_r=(-80, 0, -40), forearm_r=(-50, 0, 0), sword=(80, 0, 0), torso=(6, -10, 0)),
                       P(arm_r=(-80, 0, -40), forearm_r=(-50, 0, 0), sword=(80, 0, 0), torso=(6, -10, 0)))
    a['whistle'] = keyed(mob, 'whistle', rest, P(arm_l=(-150, 0, 30), forearm_l=(-90, 0, 0), head=(-10, 0, 0)),
                         P(arm_l=(-150, 0, 30), forearm_l=(-90, 0, 0), head=(-20, 0, 0), torso=(-6, 0, 0)), hit=0.2,
                         shake=lambda t: P(head=(0, 0, 3 * S(t, 0.1))))
    return scale_anims((a, gaits, checks, pts), CHIEF_K)


# ------------------------------------------------------------------ ボス: 盗賊の首領(カルムのダンジョン 2 つ目の主)
LORD_K = 1.2


def lord_base():
    """盗賊の首領(元の大きさ。依頼者の決定 2026-11-14: 案 A)。盗賊の人型に、大きな頭の布と金の仮面(目の細い切れ込みが光る)、硬貨を縫い付けた長い外套、
    肩当て、胸に埋めた大きな器の欠片。両手に曲刀(右は金、左は鉄。描画で持たせる)。
    調べた事: モチーフは砂漠の隊商を襲う騎馬の盗賊の頭(顔を覆う布・幅広の曲刀(シャムシール)・宝飾の帯と外套)。モンハンの人型に近い素早い大型
    (ナルガクルガ・ジンオウガの身のこなし)からは、速い連撃・回り込み・後ろへの跳び退き・溜めてからの大振りの形を借りる。形は写さない。
    ファンタジーの要素(コンセプト「渇きと硬貨」、遺跡の器の欠片の力): 胸の欠片から金のひびが体へ走り、第二形態で欠片が暴れて左腕が金の器の殻に覆われる
    (vessel_arm・vessel_fore: ふだんは腕の中に隠れていて、第二形態の層で大きくして表へ出す)。"""
    m, mats, hy, decals = bandit_base()
    COIN, PLATE, CAPE, GLOW2, MASK, VESSEL = 12, 13, 14, 15, 16, 17
    mats.update({COIN: ('metal', (226, 184, 72)), PLATE: ('metal', (96, 84, 70)), CAPE: ('cloth', (110, 28, 30)), GLOW2: ('glow', (255, 190, 80)),
                 MASK: ('metal', (232, 196, 86)), VESSEL: ('metal', (214, 160, 60))})
    parts = _parts(m)
    head = parts['head']
    m.box(head, 7, -4.2, -8.4, -4.2, 8.4, 3.4, 8.4)                         # 大きな頭の布
    m.box(head, MASK, -3.8, -5.0, -4.1, 7.6, 4.6, 0.8)                      # 金の仮面
    decals += [(GLOW2, head, -2.8, -3.8, -4.3, 2.0, 0.6, 0.3), (GLOW2, head, 0.8, -3.8, -4.3, 2.0, 0.6, 0.3)]
    tail = m.part(head, (0, -7, 4.2), name='wrap_tail2')
    m.box(tail, 7, -1.5, 0, 0, 3, 9, 1)
    m.box(parts['torso'], PLATE, -4.6, -12.4, -2.8, 9.2, 5, 5.6)             # 胸当て
    for (x, y) in ((-3, -11.5), (3, -11.5), (-3, -9.5), (3, -9.5), (-1.5, -7.5), (1.5, -7.5)):
        m.box(parts['torso'], COIN, x - 0.7, y, -3.1, 1.4, 1.4, 0.4)
    m.box(parts['shard'], 10, -2.2, -2.2, -0.8, 4.4, 4.4, 1.0)               # 大きな欠片
    decals += [(GLOW2, parts['torso'], -3.5, -11, -3.0, 0.4, 4, 0.4), (GLOW2, parts['torso'], 3.2, -10, -3.0, 0.4, 5, 0.4),
               (GLOW2, parts['torso'], -2, -6, -3.0, 4, 0.4, 0.4), (GLOW2, parts['torso'], 0.6, -12.2, -3.0, 0.4, 2.5, 0.4)]
    for s_ in ('l', 'r'):
        m.box(parts['arm_' + s_], PLATE, -2.4, -1.8, -2.4, 4.8, 3.2, 4.8)    # 肩当て
        m.box(parts['arm_' + s_], COIN, -1, -2.4, -1, 2, 0.6, 2)
    m.box(parts['cloth_b'], CAPE, -4.6, 0, 0.6, 9.2, 17, 1)                  # 長い外套
    for k in range(4):
        m.box(parts['cloth_b'], COIN, -3.5 + k * 2.2, 14.5, 1.5, 1.2, 1.2, 0.3)
    va = m.part(parts['arm_l'], (0, 0, 0), name='vessel_arm')               # 第二形態の器の殻(ふだんは腕の中)
    m.box(va, VESSEL, -1.3, -0.6, -1.3, 2.6, 6.2, 2.6)
    vf = m.part(parts['forearm_l'], (0, 0, 0), name='vessel_fore')
    m.box(vf, VESSEL, -1.1, 0.0, -1.1, 2.2, 6.2, 2.2)
    m.part(parts['forearm_l'], (0, 5.8, -0.5), name='sword_l')
    return m, mats, hy, decals


def lord():
    return scale_model(lord_base(), LORD_K)


def lord_anims():
    """盗賊の首領の動き。両手の曲刀を低く構える。二刀の連撃(右・左・両手の振り下ろし)、回転斬り、投げ刀(左手で 3 本)、砂の煙幕(足元へ叩きつける)、
    背後へ消える(しゃがんで跳ぶ → 振り下ろし)、手下を呼ぶ(右の刀を掲げる)、突き(低く構えて一直線)、受け流しの構え、
    (第二形態)器の腕の叩きつけ・欠片の嵐(胸を張って欠片を撒く)、咆哮。第二形態の層: 左腕の器の殻が表へ出る。"""
    mob = 'bandit_lord'
    a, gaits, checks, pts, rest = bandit_anims_base(mob, lord_base)
    rest = mix(rest, P(arm_l=(-30, 0, 0), forearm_l=(-25, 0, 0), sword_l=(70, 0, 0), torso=(4, 0, 0)), 1.0)
    a['idle'] = sample(2.0, lambda t: mix(rest, P(torso=(2 * S(t, 2.0), 0, 0), head=(0, 6 * S(t, 2.0, ph=0.25), 0)), 1.0))

    def combo_shake(t):
        ph, k = phase(t, mob, 'combo')
        if ph != 'act': return P()
        n = min(2, int(k * 3)); kk = (k * 3) % 1.0
        sw = sm(min(1, kk / 0.4))
        if n == 0: return P(torso=(0, 40 * (2 * sw - 1), 0), arm_r=(-70, 0, 40 * (2 * sw - 1)))
        if n == 1: return P(torso=(0, -40 * (2 * sw - 1), 0), arm_l=(-70, 0, -40 * (2 * sw - 1)))
        return P(torso=(20 * sw, 0, 0), arm_r=(-150 + 140 * sw, 0, 0), arm_l=(-150 + 140 * sw, 0, 0))
    a['combo'] = keyed(mob, 'combo', rest, P(torso=(0, -15, 0), arm_r=(-60, 0, -30), arm_l=(-60, 0, 30)), P(), hit=0.1, shake=combo_shake)

    def spin_shake(t):
        ph, k = phase(t, mob, 'spin')
        return P(body=(0, 360 * k, 0)) if ph == 'act' else P()
    a['spin'] = keyed(mob, 'spin', rest, P(torso=(10, -40, 0), arm_r=(-90, 0, 80), arm_l=(-90, 0, -80), body_p=(0, -0.8, 0)),
                      P(torso=(10, 0, 0), arm_r=(-90, 0, 90), arm_l=(-90, 0, -90), body_p=(0, -0.8, 0)), hit=0.1, shake=spin_shake)
    a['knives'] = keyed(mob, 'knives', rest, P(torso=(0, 30, 0), arm_l=(-100, 0, 60), forearm_l=(-60, 0, 0)),
                        P(torso=(0, -30, 0), arm_l=(-90, 0, -40), forearm_l=(0, 0, 0)), hit=0.3)
    a['smoke'] = keyed(mob, 'smoke', rest, P(torso=(-10, 0, 0), arm_l=(-160, 0, 20)),
                       P(torso=(30, 0, 0), arm_l=(-20, 0, 20), body_p=(0, -1.0, 0)), hit=0.3)
    a['vanish'] = keyed(mob, 'vanish', rest, P(torso=(30, 0, 0), body_p=(0, -1.6, 0), arm_r=(-20, 0, 30), arm_l=(-20, 0, -30)),
                        P(torso=(24, 0, 0), arm_r=(-160, 0, 0), arm_l=(-160, 0, 0), body_p=(0, -0.6, -1.0)), hit=0.5,
                        shake=lambda t: P(arm_r=(80 * sm(min(1, max(0, (t - 0.5) * 4))), 0, 0), arm_l=(80 * sm(min(1, max(0, (t - 0.5) * 4))), 0, 0)))
    a['call'] = keyed(mob, 'call', rest, P(arm_r=(-170, 0, 10), head=(-14, 0, 0)), P(arm_r=(-175, 0, 0), head=(-20, 0, 0), torso=(-8, 0, 0)), hit=0.2,
                      shake=lambda t: P(arm_r=(0, 0, 6 * S(t, 0.3))))
    a['lunge'] = keyed(mob, 'lunge', rest, P(torso=(20, -25, 0), arm_r=(-60, 0, 10), arm_l=(-60, 0, -10), body_p=(0, -1.4, 1.5)),
                       P(torso=(30, 10, 0), arm_r=(-95, 0, 0), arm_l=(-95, 0, 0), sword=(15, 0, 0), sword_l=(15, 0, 0), body_p=(0, -1.0, -2.0)), hit=0.2)
    a['parry'] = keyed(mob, 'parry', rest, P(arm_r=(-80, 0, -40), arm_l=(-80, 0, 40), forearm_r=(-50, 0, 0), forearm_l=(-50, 0, 0), sword=(80, 0, 0), sword_l=(80, 0, 0)),
                       P(arm_r=(-80, 0, -40), arm_l=(-80, 0, 40), forearm_r=(-50, 0, 0), forearm_l=(-50, 0, 0), sword=(80, 0, 0), sword_l=(80, 0, 0)))
    a['slam'] = keyed(mob, 'slam', rest, P(torso=(-16, 0, 0), arm_l=(-175, 0, -10), forearm_l=(-10, 0, 0)),
                      P(torso=(36, 0, 0), arm_l=(-40, 0, 0), forearm_l=(0, 0, 0), head=(14, 0, 0), body_p=(0, -1.6, -1.2)), hit=0.35)
    a['shards'] = keyed(mob, 'shards', rest, P(torso=(-20, 0, 0), arm_l=(-60, 0, -80), arm_r=(-60, 0, 80), head=(-20, 0, 0)),
                        P(torso=(-24, 0, 0), arm_l=(-90, 0, -100), arm_r=(-90, 0, 100), head=(-26, 0, 0)), hit=0.3,
                        shake=lambda t: P(torso=(0, 0, 3 * S(t, 0.2))))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(torso=(-14, 0, 0), arm_l=(-50, 0, -60), arm_r=(-50, 0, 60), head=(-24, 0, 0)),
                      hit=0.25, shake=lambda t: P(head=(0, 0, 3 * S(t, 0.12))))

    def phase2(t):  # 第二形態: 左腕の器の殻が表へ出て脈打つ
        k = 1.5 + 0.04 * S(t, 1.0)
        return Pose().s('vessel_arm', (k, 1.06, k)).s('vessel_fore', (k + 0.1, 1.06, k + 0.1)).s('shard', 1.3 + 0.08 * S(t, 0.8))
    a['phase2'] = sample(2.0, phase2, step=0.1)
    return scale_anims((a, gaits, checks, pts), LORD_K)


def dust_wraith():
    """渇きの霊。迷い火の形の、砂の渦の体(光らない砂色の炎の形)。真ん中に金の芯(残った願いの火)、周りを割れた器の欠片(素焼きの破片と金の縁)と
    古い硬貨が回る。目は暗い穴。"""
    m, mats, hy, decals = wisp()
    CORE, FLAME, OUTER, EYE, EMBER = range(5)
    SHARD, RIM = 5, 6
    mats.update({CORE: ('glow', (255, 214, 120)), FLAME: ('hide', (206, 178, 124)), OUTER: ('hide', (172, 140, 92)), EYE: ('flat', (40, 28, 18)),
                 EMBER: ('hide', (226, 204, 156)), SHARD: ('stone', (176, 98, 60)), RIM: ('metal', (226, 184, 72))})
    parts = _parts(m)
    for orb, pts_ in ((parts['orbit'], ((5, -3, 2), (-6, 0, 3), (2, 2, -6))), (parts['orbit2'], ((6, 1, -3), (-4, -2, -5)))):
        for (x, y, z) in pts_:
            m.box(orb, SHARD, x - 1, y - 1, z - 0.5, 2, 2, 1)
            m.box(orb, RIM, x - 1, y - 1.4, z - 0.5, 2, 0.4, 1)
    m.box(parts['orbit'], RIM, -1, 4, 5, 1.2, 1.2, 0.4)                           # 硬貨
    m.box(parts['orbit2'], RIM, 4, -3, 4, 1.2, 1.2, 0.4)
    return m, mats, hy, decals


def urn_base():
    """器の番人。若木の番兵の重い体の骨で、砂岩の人形: 胴と手足は切り石、継ぎ目に金の帯。頭は口の開いた器(素焼きの首と金の縁)で、
    中に願いの火(金の光)が灯る。目は器の胴の金の光。"""
    m, mats, hy, decals = sentinel()
    BARK, DARK, LEAF, LEAF2, MOSS, EYE, SAP = range(7)
    CLAY, FIRE = 7, 8
    mats.update({BARK: ('stone', (212, 188, 138)), DARK: ('stone', (168, 144, 100)), LEAF: ('stone', (176, 98, 60)), LEAF2: ('metal', (226, 184, 72)),
                 MOSS: ('stone', (196, 170, 120)), EYE: ('eye', (255, 210, 110)), SAP: ('glow', (255, 196, 90)),
                 CLAY: ('stone', (184, 104, 64)), FIRE: ('glow', (255, 226, 150))})
    parts = _parts(m)
    head = parts['head']
    m.box(head, CLAY, -3.5, -9, -3.5, 7, 3, 7)                                  # 器の首
    m.box(head, LEAF2, -4.5, -10, -4.5, 9, 1, 9)                                # 金の縁
    m.box(head, FIRE, -2.5, -11.5, -2.5, 5, 2, 5)                               # 願いの火
    m.box(head, FIRE, -1.5, -13, -1.5, 3, 1.5, 3)
    return m, mats, hy, decals


def urn_anims():
    """器の番人の動き。若木の番兵の重い歩きと叩き潰し。器の光: 頭の器を前へ傾け、溜めて光を放つ。"""
    mob = 'urn_guard'
    a, gaits, checks, pts = sentinel_anims(mob, urn_base)
    rest = pose_at(a['idle'], 0.0)
    a['beam'] = keyed(mob, 'beam', rest, P(torso=(-10, 0, 0), head=(-20, 0, 0), arm_l=(-30, 0, -30), arm_r=(-30, 0, 30)),
                      P(torso=(14, 0, 0), head=(30, 0, 0), arm_l=(-10, 0, -40), arm_r=(-10, 0, 40), body_p=(0, -0.6, 0)), hit=0.2,
                      shake=lambda t: P(head=(0, 0, 2 * S(t, 0.1))))
    return a, gaits, checks, pts


# ------------------------------------------------------------------ ボス: 願いの大器の巨像(カルムのダンジョン 1 つ目の主)
COLOSSUS_K = 2.0


def colossus_base():
    """願いの大器の巨像(元の大きさ。依頼者の決定 2026-11-14: 案 A。見た目の作り直し 2026-11-21: 依頼者の指示)。灰の王が民の願いを集めた大祭殿の守り。
    調べた事: モチーフはアブ・シンベルとメムノンの巨像(砂岩の座像・肩の張った胴・腰布(シェンティ)の板・腕輪)と、古代の両手付きの大甕
    (アンフォラ: 丸い胴・細い首・反った口・両脇の取っ手)。メムノンの巨像は地震で割れ、北の像は腰から上を別の色の砂岩の 5 段の積み石で
    積み直してある(下半分に大きなひび。腕・帯・腰布の欠片が周りに散っていた)→ 上体を色の違う積み石の段にし、右の肩を欠けさせ、腹にひびを入れる。
    大祭殿は階段井戸(チャンド・バオリ: 四角い穴の壁を段の輪が下る)→ 胸を、段の輪が奥へ下る四角い空洞にし、底で願いの火が燃える。
    モンハンの岩の大型(グラビモス・バサルモス)からは、重い岩の殻・ゆっくり重い一撃と踏み鳴らし・口からの熱線の薙ぎ払い・殻が割れて中の熱が
    むき出しになる形を、ガランゴルムからは、左右の腕に別の物をまとい(溶岩の腕と苔の腕)それで殴る形を借りる。形は写さない。
    骨は若木の番兵と同じ(歩きと叩き潰しの動きを使う。骨の名前は作り直しの前と同じ)。
    ファンタジーの要素(コンセプト「願いを集めた器」): 頭の代わりに、体の 3 分の 1 ほどもある大甕が載る(顔は無い)。胴の割れ目から願いの火が漏れ、
    硬貨があふれて肩へこぼれる。口から金の火が立つ。右腕は、あふれた硬貨が固まった金の腕(左より太く、継ぎ目が光る。薙ぎ払いと地割れの腕)。
    左腕は砂岩のまま。背には欠けた硬貨の輪が後光のように立つ。
    第二形態: 甕の胴が割れて(shell が消え、中の破片 shards と大きな火 flare が出る)、胸のひび(cracks)から金の火が漏れる。"""
    m = Model()
    STONE, DARK, CUT, CLAY, GOLD, COIN, EYE, FIRE, FIRE2, CRACK, RED, SHARD = range(12)
    mats = {STONE: ('stone', (214, 190, 140)), DARK: ('stone', (166, 142, 100)), CUT: ('stone', (236, 218, 176)), CLAY: ('stone', (190, 112, 68)),
            GOLD: ('metal', (226, 184, 72)), COIN: ('metal', (244, 210, 104)), EYE: ('eye', (255, 214, 120)), FIRE: ('glow', (255, 228, 154)),
            FIRE2: ('glow', (255, 176, 70)), CRACK: ('glow', (255, 200, 90)), RED: ('stone', (170, 78, 52)), SHARD: ('stone', (150, 86, 52))}
    body = m.part(m.root, (0, 2.0, 0), name='body')                    # 骨盤
    m.box(body, DARK, -5.5, -4, -4.5, 11, 6, 9)
    m.box(body, GOLD, -6, -4.5, -5, 12, 1.2, 10)                       # 金の帯
    m.box(body, COIN, -1.5, -5.4, -6, 3, 3, 1)                         # 帯の硬貨の留め具
    for x0 in (-5, -1.5, 2):                                            # 腰布の板(前と後ろ)
        m.box(body, CUT, x0, 1.5, -5.2, 3.2, 6, 1)
        m.box(body, CUT, x0, 1.5, 4.2, 3.2, 5, 1)
    m.box(body, RED, -1.5, 5.5, -5.4, 3.2, 2, 1.2)                     # 真ん中の板の紅の裾
    feet = {}
    for s, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 3.5, 0, 0), (rad(-12), 0, 0), name='thigh_' + s)
        m.box(th, STONE, -2.8, -1, -2.8, 5.6, 10, 5.6)
        sh = m.part(th, (0, 9.0, 0), (rad(24), 0, 0), name='shin_' + s)
        m.box(sh, STONE, -2.6, -0.5, -2.6, 5.2, 9, 5.2)
        m.box(sh, GOLD, -2.9, -0.8, -2.9, 5.8, 1.4, 5.8)               # 膝の金の輪
        m.box(sh, CUT, -3.0, 2.2, -3.0, 6, 2.6, 6)                     # 脛の段(階段井戸の段の輪)
        m.box(sh, GOLD, -2.9, 6.5, -2.9, 5.8, 1.0, 5.8)                # 足首の輪
        ft = m.part(sh, (0, 8.5, 0), (rad(-12), 0, 0), name='foot_' + s)
        m.box(ft, DARK, -3.2, -1.18, -4.5, 6.4, 4, 8.5)
        for tx in (-2.6, -0.8, 1.0):                                    # 指
            m.box(ft, STONE, tx, 0.82, -6.2, 1.6, 2, 1.8)
        feet[s] = ft
    torso = m.part(body, (0, -3.5, 0), (rad(8), 0, 0), name='torso')
    # 背の側: 色の違う積み石の 4 段(メムノンの巨像の積み直し)
    for i in range(4):
        m.box(torso, STONE if i % 2 else CUT, -7.5, -16 + 4 * i, 0, 15, 4, 5)
    # 胸: 階段井戸の空洞。外の枠(奥行き 5)→ 中の段(3)→ 奥の段(1.5)の順に、四角い穴が小さくなりながら奥へ下る
    for (x0, y0, w, h, d, mat) in ((-7.5, -16, 15, 2.5, 5, STONE), (-7.5, -4.5, 15, 4.5, 5, STONE), (-7.5, -13.5, 3, 9, 5, STONE), (4.5, -13.5, 3, 9, 5, STONE),
                                   (-4.5, -13.5, 9, 1.5, 3, CUT), (-4.5, -6, 9, 1.5, 3, CUT), (-4.5, -12, 1.5, 6, 3, CUT), (3, -12, 1.5, 6, 3, CUT),
                                   (-3, -12, 6, 1.5, 1.5, DARK), (-3, -7.5, 6, 1.5, 1.5, DARK), (-3, -10.5, 1.5, 3, 1.5, DARK), (1.5, -10.5, 1.5, 3, 1.5, DARK)):
        m.box(torso, mat, x0, y0, -d, w, h, d)
    m.box(torso, CUT, -1, -17, -5.5, 9, 3, 11)                        # 肩の線(左は残る)
    m.box(torso, DARK, -6.5, -16.6, -5.2, 5.5, 2.6, 10.4)             # 右の肩は欠けている
    m.box(torso, DARK, -8.0, -15.2, -3.5, 1.5, 2, 6)                  # 欠けた肩の縁
    core = m.part(torso, (0, -9, -0.4), name='core')                  # 井戸の底の願いの火(脈打つ)
    m.box(core, FIRE2, -1.5, -1.5, -1.0, 3, 3, 1.2)
    m.box(core, FIRE, -1.0, -1.0, -1.6, 2, 2, 1)
    cracks = m.part(torso, (0, 0, 0.6), name='cracks')                # 第二形態のひび(ふだんは胸の枠の内に隠れる)
    for (x0, y0, w, h) in ((-6.8, -15, 1, 8), (5.6, -12.5, 1, 8), (-6.5, -3.6, 5, 1), (2, -2.4, 5, 1), (-1, -15.6, 1, 2)):
        m.box(cracks, CRACK, x0, y0, -5.5, w, h, 1)
    halo = m.part(torso, (0, -13, 5.5), (rad(-8), 0, 0), name='halo')  # 背の硬貨の輪(右上が欠けている)
    for k in range(-7, 8):
        wo = math.sqrt(max(0.0, 56.25 - k * k))
        wi = math.sqrt(25.0 - k * k) if abs(k) < 5 else 0.0
        if wi > 0:
            m.box(halo, GOLD, wi, k - 0.5, 0, wo - wi, 1, 1)
            if not (-6 <= k <= -2):                                      # 欠けた所
                m.box(halo, GOLD, -wo, k - 0.5, 0, wo - wi, 1, 1)
        elif not (k <= -5):
            m.box(halo, GOLD, -wo, k - 0.5, 0, 2 * wo, 1, 1)
        else:
            m.box(halo, GOLD, 0.5, k - 0.5, 0, wo - 0.5, 1, 1)
    m.box(halo, COIN, -1.5, -1.5, 0, 3, 3, 1.2)
    for (x0, y0, w, h) in ((-0.5, -5, 1, 3.5), (-0.5, 1.5, 1, 3.5), (1.5, -0.5, 3.5, 1), (-5, -0.5, 3.5, 1)):
        m.box(halo, GOLD, x0, y0, 0, w, h, 1)
    head = m.part(torso, (0, -16, -1), name='head')                    # 首の台・甕の脚と、大甕
    m.box(head, CUT, -3.5, -1.5, -3.5, 7, 1.5, 7)
    m.box(head, CLAY, -2.5, -3.6, -2.5, 5, 2.2, 5)                     # 甕の脚(細い。胴を肩の上へ持ち上げる)
    shell = m.part(head, (0, 0, 0), name='shell')                      # 甕の胴(第二形態で割れて消える)。体の 3 分の 1 ほど。下はすぼまり、段で丸みを出す
    m.box(shell, CLAY, -4, -5, -4, 8, 1.5, 8)
    m.box(shell, CLAY, -6, -6.5, -6, 12, 1.5, 12)
    m.box(shell, CLAY, -8, -8.5, -8, 16, 2, 16)
    m.box(shell, CLAY, -9.5, -14, -9.5, 19, 5.5, 19)                   # 胴のふくらみ
    m.box(shell, CLAY, -8.5, -16, -8.5, 17, 2, 17)
    m.box(shell, CLAY, -7, -17.5, -7, 14, 1.5, 14)
    m.box(shell, CLAY, -5, -19, -5, 10, 1.5, 10)                       # 肩
    m.box(shell, RED, -9.7, -12.1, -9.7, 19.4, 1.8, 19.4)              # 胴の紅の帯
    m.box(shell, GOLD, -9.7, -9.9, -9.7, 19.4, 1, 19.4)
    m.box(shell, GOLD, -9.7, -13.7, -9.7, 19.4, 1, 19.4)
    for s, sx in (('l', 1), ('r', -1)):                                 # 両脇の取っ手(肩から張り出して胴へ戻る)
        m.box(shell, CLAY, 5 if sx > 0 else -11.5, -18.6, -1, 6.5, 1.4, 2)
        m.box(shell, CLAY, 10.1 if sx > 0 else -11.5, -18.6, -1, 1.4, 5.6, 2)
        m.box(shell, CLAY, 9.2 if sx > 0 else -11.5, -14.4, -1, 2.3, 1.4, 2)
    for (x0, y0, w, h) in ((3.0, -14, 1.2, 2.2), (2.0, -12.2, 1.2, 2.2), (3.2, -10.4, 1.2, 2.0), (0.8, -11.2, 3.6, 1.2), (2.4, -8.6, 1.4, 1.2)):   # 胴の割れ目(願いの火が漏れる)
        m.box(shell, CRACK, x0, y0, -10.0, w, h, 1.2)
    for (x0, y0, z0, w, h, d) in ((2.2, -8.2, -10.6, 2.2, 1.2, 1.6), (3.4, -6.8, -10.2, 2.2, 1.4, 1.8), (4.8, -5.2, -9.0, 2.2, 1.4, 2), (6.0, -3.6, -7.4, 2.2, 1.4, 2),
                                  (6.6, -2.2, -5.6, 2.4, 1.4, 2.2), (5.6, -1.4, -4.6, 5, 1.4, 4.2), (7.2, -2.6, -3.4, 2.2, 1.2, 2.2), (1.0, -0.9, -5.4, 2, 1, 2)):   # あふれて左の肩へこぼれた硬貨
        m.box(shell, COIN, x0, y0, z0, w, h, d)
    shards = m.part(head, (0, 0, 0), name='shards')                    # 割れた胴の破片と底の椀(ふだんは胴の内に隠れる)
    m.box(shards, SHARD, -5.8, -6.4, -5.8, 11.6, 1.3, 11.6)
    m.box(shards, SHARD, -7.8, -8.4, -7.8, 15.6, 1.9, 15.6)
    for (x0, z0, w, d, hgt) in ((-9, -9, 5, 1.2, 7), (3, -9, 4.5, 1.2, 4.5), (-9, 7.8, 4, 1.2, 8), (3.5, 7.8, 4, 1.2, 4), (-9, -3, 1.2, 6, 6), (7.8, -2, 1.2, 5, 7.5)):
        m.box(shards, SHARD, x0, -8.4 - hgt, z0, w, hgt, d)
    flare = m.part(head, (0, -10, 0), name='flare')                    # 溢れる願いの火(ふだんは胴の内に低く)
    m.box(flare, FIRE2, -6, -4, -6, 12, 7, 12)
    m.box(flare, FIRE, -4, -7, -4, 8, 3, 8)
    crown = m.part(head, (0, -19, 0), name='crown')                    # 甕の首と口と、願いの火
    m.box(crown, CLAY, -3, -3.2, -3, 6, 3.2, 6)
    m.box(crown, CLAY, -4.5, -4.4, -4.5, 9, 1.2, 9)                    # 反った口
    m.box(crown, GOLD, -5.2, -5.4, -5.2, 10.4, 1, 10.4)                # 金の縁
    m.box(crown, FIRE, -3.5, -7.4, -3.5, 7, 2, 7)
    m.box(crown, FIRE2, -2.5, -9.8, -2.5, 5, 2.4, 5)
    m.box(crown, FIRE, -1.5, -11.8, -1.5, 3, 2, 3)
    m.box(crown, FIRE2, -0.6, -13.4, -0.6, 1.2, 1.6, 1.2)
    m.box(crown, FIRE2, 2.5, -8.8, -1, 1.4, 2.4, 1.4)                  # 炎の舌
    m.box(crown, FIRE2, -3.9, -8.4, 0.5, 1.4, 2, 1.4)
    hands = {}
    # 左腕: 砂岩のまま(肩当てに段、腕輪)
    a = m.part(torso, (9.5, -14, 0), (rad(-6), 0, 0), name='arm_l')
    m.box(a, STONE, -2.8, -2, -2.8, 5.6, 11, 5.6)
    m.box(a, CUT, -4, -4, -4, 8, 4, 8)
    m.box(a, CUT, -3, -5.2, -3, 6, 1.2, 6)
    m.box(a, COIN, -1, -6.2, -1, 2, 1, 2)
    fa = m.part(a, (0, 10, 0), (rad(-12), 0, 0), name='forearm_l')
    m.box(fa, STONE, -2.4, -0.5, -2.4, 4.8, 10, 4.8)
    m.box(fa, GOLD, -2.7, 4, -2.7, 5.4, 3, 5.4)                        # 腕輪
    hd = m.part(fa, (0, 9.5, 0), name='hand_l')
    m.box(hd, DARK, -3.2, 0, -3.2, 6.4, 4, 6.4)                        # 石の拳
    m.box(hd, STONE, -3.4, 1, -3.6, 6.8, 1, 1)
    hands['l'] = hd
    # 右腕: 欠けた肩の付け根から先は、硬貨が固まった金の腕(太い。継ぎ目が光る)
    a = m.part(torso, (-9.5, -14, 0), (rad(-6), 0, 0), name='arm_r')
    m.box(a, STONE, -2.8, -2, -2.8, 5.6, 4, 5.6)                       # 残った石の付け根
    m.box(a, DARK, -3, -3.2, -3, 6, 1.4, 6)
    m.box(a, GOLD, -3.2, 2, -3.2, 6.4, 7.4, 6.4)
    m.box(a, FIRE2, -3.3, 1.2, -3.3, 6.6, 1, 6.6)                      # 石と金の継ぎ目
    for (x0, y0, z0, w, h, d) in ((-1.2, 3, -4.2, 2.4, 2.4, 1), (0.6, 6, -4.2, 2.2, 2.2, 1), (-4.2, 4, -1.2, 1, 2.4, 2.4), (-4.2, 7, 0.6, 1, 2, 2),
                                  (3.2, 5, -1, 1, 2.4, 2.4), (-1, 5, 3.2, 2.4, 2.4, 1)):
        m.box(a, COIN, x0, y0, z0, w, h, d)
    fa = m.part(a, (0, 10, 0), (rad(-12), 0, 0), name='forearm_r')
    m.box(fa, GOLD, -3.3, -0.5, -3.3, 6.6, 10.5, 6.6)
    m.box(fa, FIRE2, -3.4, 4.8, -3.4, 6.8, 1, 6.8)                     # 光る継ぎ目
    for (x0, y0, z0, w, h, d) in ((-2, 0.5, -4.3, 4, 4, 1), (-1.2, 6.2, -4.3, 2.6, 2.6, 1), (-4.3, 1.5, -1.5, 1, 3, 3), (-4.3, 6.4, -0.5, 1, 2.4, 2.4),
                                  (3.3, 2.5, -1.2, 1, 2.6, 2.6), (3.3, 6.6, -1.6, 1, 2.2, 2.2), (-1.5, 2, 3.3, 3, 3, 1)):
        m.box(fa, COIN, x0, y0, z0, w, h, d)
    hd = m.part(fa, (0, 10, 0), name='hand_r')
    m.box(hd, GOLD, -4.5, 0, -4.5, 9, 6, 9)                            # 硬貨の塊の拳(大きい)
    m.box(hd, COIN, -4.7, 1.4, -5.3, 9.4, 1.6, 1.4)
    m.box(hd, COIN, -2.5, 6, -2.5, 5, 1, 5)
    m.box(hd, COIN, -5.5, 2, -2, 1.2, 3, 4)
    m.box(hd, COIN, 4.3, 2.6, -1.5, 1.2, 2.6, 3)
    m.box(hd, FIRE2, -4.6, 3.6, -4.6, 9.2, 1, 9.2)                     # 光る継ぎ目
    hands['r'] = hd
    ground_biped(m, body, 2.82)
    decals = [
        (GOLD, torso, -4.5, -13.9, -5.3, 9, 0.4, 0.4), (GOLD, torso, -4.5, -4.5, -5.3, 9, 0.4, 0.4),       # 井戸の口の金の縁
        (GOLD, torso, -4.9, -13.5, -5.3, 0.4, 9, 0.4), (GOLD, torso, 4.5, -13.5, -5.3, 0.4, 9, 0.4),
        (DARK, torso, -7.7, -12, 1, 0.4, 9, 3), (DARK, torso, 7.3, -12, 1, 0.4, 9, 3),                     # 脇の継ぎ目
        (DARK, torso, -5.5, -3.8, -5.2, 0.4, 3.4, 0.4), (DARK, torso, -5.5, -1.0, -5.2, 2.4, 0.4, 0.4),   # 腹のひび
        (DARK, torso, -3.4, -1.0, -5.2, 0.4, 1.4, 0.4),
        (DARK, feet['l'], -3.2, -1.4, -3, 6.4, 0.4, 4), (DARK, feet['r'], -3.2, -1.4, -3, 6.4, 0.4, 4),
    ]
    for row, y0 in enumerate((-14.5, -10.5, -6.5, -2.5)):                # 背の積み石に嵌まった古い硬貨
        for col_ in (-3, -1, 1, 3):
            if (row + (col_ + 3) // 2) % 2 == 0:
                decals.append((COIN, torso, col_ * 1.9 - 0.8, y0, 5.0, 1.6, 1.6, 0.4))
    upright(m)                                                     # 人型は真っ直ぐ立つ(依頼者の指示 2026-11-19)
    return m, mats, 22.0, decals


def colossus():
    return scale_model(colossus_base(), COLOSSUS_K)


def colossus_anims():
    """願いの大器の巨像の動き。若木の番兵の重い歩きと叩き潰しの骨の動き。技: 薙ぎ払い(右腕を体ごと横へ)・器の光(甕を前へ傾けて溜める)・
    硬貨の雨(両腕を上げ、甕を空へ向ける)・地割れ(拳を地へ叩きつけて前へ)・番人を呼ぶ(両腕を開く)・踏み鳴らし・守り(腕を胸の前で組む)・
    願いの奔流(第二形態。甕を前へ傾け、火を吐き続ける)・王の声(第二形態。両腕を広げ、甕を天へ)・咆哮。
    第二形態の層(phase2): 甕の胴が割れて消え、破片と大きな火が出て脈打つ。胸のひびが表へ出る。"""
    mob = 'vessel_colossus'
    a, gaits, checks, pts = sentinel_anims(mob, colossus_base)
    rest = pose_at(a['idle'], 0.0)
    a['sweep'] = keyed(mob, 'sweep', rest, P(torso=(0, -40, 0), arm_r=(-60, 0, 70), forearm_r=(-20, 0, 0), head=(0, -10, 0)),
                       P(torso=(6, 45, 0), arm_r=(-80, 0, -10), forearm_r=(-10, 0, 0), head=(0, 15, 0)), hit=0.3)
    a['beam'] = keyed(mob, 'beam', rest, P(torso=(-12, 0, 0), head=(-20, 0, 0), crown=(-10, 0, 0), arm_l=(-30, 0, -40), arm_r=(-30, 0, 40)),
                      P(torso=(18, 0, 0), head=(34, 0, 0), crown=(10, 0, 0), arm_l=(-10, 0, -50), arm_r=(-10, 0, 50), body_p=(0, -0.8, 0)), hit=0.2,
                      shake=lambda t: P(head=(0, 0, 2 * S(t, 0.1))))
    a['coin_rain'] = keyed(mob, 'coin_rain', rest, P(torso=(-16, 0, 0), arm_l=(-160, 0, -20), arm_r=(-160, 0, 20), head=(-30, 0, 0)),
                           P(torso=(-18, 0, 0), arm_l=(-170, 0, -45), arm_r=(-170, 0, 45), head=(-34, 0, 0), crown=(-10, 0, 0)), hit=0.2,
                           shake=lambda t: P(crown=(0, 0, 6 * S(t, 0.25)), arm_l=(0, 0, 5 * S(t, 0.3)), arm_r=(0, 0, -5 * S(t, 0.3))))
    a['fissure'] = keyed(mob, 'fissure', rest, P(torso=(-20, 0, 0), arm_r=(-170, 0, 10), forearm_r=(-10, 0, 0), body_p=(0, 0.5, 0)),
                         P(torso=(40, 0, 0), arm_r=(-60, 0, 0), forearm_r=(0, 0, 0), head=(14, 0, 0), body_p=(0, -2.5, -1.5)), hit=0.3)
    a['call'] = keyed(mob, 'call', rest, P(torso=(-8, 0, 0), arm_l=(-60, 0, -70), arm_r=(-60, 0, 70), head=(-14, 0, 0)),
                      P(torso=(-12, 0, 0), arm_l=(-90, 0, -90), arm_r=(-90, 0, 90), head=(-20, 0, 0)), hit=0.4,
                      shake=lambda t: P(core=(0, 0, 0)))
    a['stomp'] = keyed(mob, 'stomp', rest, P(torso=(-12, 0, 0), arm_l=(-40, 0, -30), arm_r=(-40, 0, 30), thigh_l=(-50, 0, 0), shin_l=(40, 0, 0)),
                       P(torso=(10, 0, 0), arm_l=(10, 0, -20), arm_r=(10, 0, 20), body_p=(0, -1.5, 0)), hit=0.25)
    a['guard'] = keyed(mob, 'guard', rest, P(arm_l=(-90, 0, 50), arm_r=(-90, 0, -50), forearm_l=(-40, 0, 0), forearm_r=(-40, 0, 0), torso=(14, 0, 0), head=(10, 0, 0)),
                       P(arm_l=(-90, 0, 50), arm_r=(-90, 0, -50), forearm_l=(-40, 0, 0), forearm_r=(-40, 0, 0), torso=(14, 0, 0), head=(10, 0, 0)))
    a['torrent'] = keyed(mob, 'torrent', rest, P(torso=(-14, 0, 0), head=(-24, 0, 0), arm_l=(-50, 0, -40), arm_r=(-50, 0, 40)),
                         P(torso=(22, 0, 0), head=(40, 0, 0), crown=(14, 0, 0), arm_l=(-20, 0, -60), arm_r=(-20, 0, 60), body_p=(0, -1.0, 0)), hit=0.15,
                         shake=lambda t: P(head=(0, 0, 3 * S(t, 0.12)), crown=(3 * S(t, 0.2), 0, 0)))
    a['voice'] = keyed(mob, 'voice', rest, P(torso=(-10, 0, 0), arm_l=(-80, 0, -80), arm_r=(-80, 0, 80), head=(-26, 0, 0)),
                       P(torso=(-20, 0, 0), arm_l=(-130, 0, -100), arm_r=(-130, 0, 100), head=(-40, 0, 0), crown=(-10, 0, 0)), hit=0.5,
                       shake=lambda t: P(crown=(0, 0, 5 * S(t, 0.18)), torso=(0, 0, 2 * S(t, 0.3))))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(torso=(-14, 0, 0), arm_l=(-50, 0, -60), arm_r=(-50, 0, 60), head=(-24, 0, 0), crown=(-8, 0, 0)),
                      hit=0.25, shake=lambda t: P(crown=(0, 0, 5 * S(t, 0.15))))

    def phase2(t):  # 第二形態: 甕の胴が割れ(殻を消す)、破片と大きな火が出て脈打つ。胸のひびが表へ出る
        pulse = 0.08 * S(t, 1.2)
        return (Pose().s('shell', (0.01, 0.01, 0.01)).p('flare', y=-5.0).s('flare', (1.35 + pulse, 1.6 + 2 * pulse, 1.35 + pulse))
                .p('cracks', z=-0.7).s('core', 1.25 + pulse))
    a['phase2'] = sample(2.4, phase2, step=0.1)
    return scale_anims((a, gaits, checks, pts), COLOSSUS_K)



# ================================================================== カルム荒野の祭壇の主(P4。依頼者の決定 2026-11-14)
# 調べた事(2026-11 に Web で調査。形・名前・絵は写さず考え方だけ借りる):
# - 砂の大蛇(モチーフ: 砂漠の蛇(サイドワインダー・サンドボア)と、砂を泳ぐ魚竜): 体をくねらせて砂の上と中を進み、獲物の足元から跳び出す。
#   MH のドスガレオス: 砂に潜って泳ぎ回り、跳び出して噛む・頭を上げて砂を吐く(3 発を首を振って撒く)・背びれで切る・目がほぼ見えず音で狩る。
#   潜っている間に打つと砂から出て倒れる。MH のナルガクルガ・ガララアジャラ: 長い体で相手を囲んで締める、尾の打ち据え。
#   ファンタジーの要素(コンセプト「渇きと硬貨」、干上がった井戸の主): 井戸の水を吸い尽くした体の背から、雷で溶けた砂のガラスの刃が
#   体を突き破って並んで生え(内側のひびが橙に光る)、首の周りはガラスの板の頭巾になる。第二形態で背の刃が割れて伸びる(層 phase2)。
# - 金の獅子(モチーフ: ライオン): 雄はたてがみ(首と肩)、大きな前脚で押さえて噛む、短く速い突進からの跳びかかり、咆哮で群れを従える。
#   MH のテオ・テスカトル(獅子の古龍): たてがみ、跳びかかり、突進、怒りの終わりの大爆発(体の周りの大きな輪)。MH のラージャン: 金の毛と、
#   跳び上がって叩きつける・突進。ファンタジーの要素(獅子の門の番、硬貨 = 願いの預け札): たてがみが王の古い硬貨の板が重なってできていて、
#   打ち合うと鳴り、撒くと飛ぶ。胴と脚の所々が金をかぶせた石の板。第二形態でたてがみが日輪のように開く(層 phase2)。
# - 蜃気楼の女王狐(モチーフ: フェネックと、尾の多い狐の伝承): 大きな耳、しなやかな跳び、幻で惑わす。MH のタマミツネ: 尾を振り回す・
#   回って薙ぐ・跳び退いて回りながら飛びかかる・口から一直線の水の線を首を振って撒く。ファンタジーの要素(鏡の水盤の主、陽炎と鏡):
#   陽炎でできた尾と、額の大きな硬貨の鏡、冠のような硬貨の飾り。光を集めて鏡から光の線を撃ち、幻の狐を呼ぶ。
#   第二形態で鏡の板の尾がさらに 6 本、扇のように開いて九尾になる(層 phase2。ふだんは太い尾の中に重ねて隠す)。

SERPENT_K, LION_K, QUEEN_K = 2.2, 2.4, 2.6
SERPENT_SEGS = 8


def serpent_base():
    """砂の大蛇(元の大きさ)。低く長い体(前の胴 + 節 8 + 尾の先)、持ち上げた首 2 節と、菱形の大きな頭と顎。背の刃は砂のガラス(ひびが光る)、
    首の周りはガラスの板の頭巾、頭の後ろへ 2 本のガラスの角。腹は淡い鱗の帯。第二形態の刃(fin2_*)は、ふだん節の中に隠す。"""
    m = Model()
    SKIN, BELLY, DARK, GLASS, CRACK, EYE, TOOTH, BAND = range(8)
    mats = {SKIN: ('hide', (186, 150, 98)), BELLY: ('hide', (230, 210, 166)), DARK: ('hide', (126, 96, 60)), GLASS: ('bone', (172, 216, 210)),
            CRACK: ('glow', (255, 160, 64)), EYE: ('glow', (255, 196, 80)), TOOTH: ('bone', (238, 230, 210)), BAND: ('hide', (150, 112, 70))}
    decals = []
    body = m.part(m.root, (0, 20.5, 0), name='body')
    m.box(body, SKIN, -3.5, -3.5, -3, 7, 7, 6)
    decals += [(BELLY, body, -3.5, 3.1, -3, 7, 0.4, 6), (BAND, body, -3.7, -1, -1, 0.4, 2, 2), (BAND, body, 3.3, -1, -1, 0.4, 2, 2)]
    # 首 2 節(持ち上げる)と頭
    n1 = m.part(body, (0, -1.5, -3), (rad(-40), 0, 0), name='neck1')
    m.box(n1, SKIN, -3, -3, -6, 6, 6, 6)
    decals.append((BELLY, n1, -3, 2.6, -6, 6, 0.4, 6))
    n2 = m.part(n1, (0, 0, -6), (rad(-25), 0, 0), name='neck2')
    m.box(n2, SKIN, -2.7, -2.7, -6, 5.4, 5.4, 6)
    decals.append((BELLY, n2, -2.7, 2.3, -6, 5.4, 0.4, 6))
    hood = m.part(n2, (0, 0, -3), name='hood')                     # ガラスの板の頭巾(首の両脇へ張り出す)
    for sx in (1, -1):
        m.box(hood, GLASS, 2.6 if sx > 0 else -7.6, -4, -2.5, 5, 7, 0.8)
        m.box(hood, GLASS, 2.6 if sx > 0 else -5.6, -5.5, -2.0, 3, 1.5, 0.8)
        decals.append((CRACK, hood, (3.6 if sx > 0 else -6.6), -2, -2.7, 3, 0.4, 0.3))
        decals.append((CRACK, hood, (4.6 if sx > 0 else -5.0), -3.5, -2.7, 0.4, 4, 0.3))
    head = m.part(n2, (0, 0, -6), (rad(62), 0, 0), name='head')
    m.box(head, SKIN, -3.5, -3, -8, 7, 5, 8)
    m.box(head, SKIN, -2.5, -2.2, -12, 5, 3.4, 4)                  # 鼻面
    m.box(head, DARK, -3.8, -3.4, -6, 7.6, 1, 5)                   # 眉の張り出し
    for sx in (1, -1):                                              # ガラスの角(後ろへ)
        h1 = m.part(head, (sx * 2.2, -3, -1), (rad(-30), rad(sx * 12), 0), name='horn_' + ('l' if sx > 0 else 'r'))
        m.box(h1, GLASS, -0.8, -0.8, 0, 1.6, 1.6, 6)
        m.box(h1, GLASS, -0.5, -0.5, 6, 1.0, 1.0, 3)
        decals.append((CRACK, h1, -0.3, -1.0, 1, 0.6, 0.4, 4))
    jaw = m.part(head, (0, 2, -1), name='jaw')
    m.box(jaw, BELLY, -3, 0, -11, 6, 1.6, 11)
    decals += [(EYE, head, -3.7, -2.2, -6.5, 0.4, 1.2, 1.6), (EYE, head, 3.3, -2.2, -6.5, 0.4, 1.2, 1.6),
               (TOOTH, jaw, -2.6, -0.4, -10.8, 0.5, 0.8, 7), (TOOTH, jaw, 2.1, -0.4, -10.8, 0.5, 0.8, 7), (TOOTH, head, -2.5, 1.0, -12.1, 5, 0.6, 0.4),
               (DARK, head, -1, -3.2, -8, 2, 0.4, 8)]
    # 胴の節(後ろへ。細くなる)
    widths = [7, 6.6, 6.2, 5.8, 5.2, 4.6, 4.0, 3.2]
    heights = [6.6, 6.2, 5.8, 5.4, 4.8, 4.2, 3.6, 3.0]
    parent, z0 = body, 3
    for i in range(SERPENT_SEGS):
        w, h = widths[i], heights[i]
        seg = m.part(parent, (0, 0, z0), name='seg%d' % (i + 1))
        m.box(seg, SKIN if i % 2 == 0 else BAND, -w / 2, 3.5 - h, 0, w, h, 6)
        decals.append((BELLY, seg, -w / 2, 3.1, 0, w, 0.4, 6))
        decals.append((DARK, seg, -0.8, 3.5 - h - 0.2, 0, 1.6, 0.4, 6))
        # 背のガラスの刃(体を突き破って生える)
        if i < SERPENT_SEGS - 1:
            fh = max(2.0, 6.0 - i * 0.6)
            m.box(seg, GLASS, -0.6, 3.5 - h - fh, 1.5, 1.2, fh, 3)
            decals.append((CRACK, seg, -0.8, 3.5 - h - fh + 0.8, 2.6, 0.4, fh - 1.2, 0.4))
            f2 = m.part(seg, (0, 3.5, 3), name='fin2_%d' % (i + 1))  # 第二形態の刃(ふだんは節の中)
            m.box(f2, GLASS, -0.5, -h + 0.4, -1.5, 1.0, h - 0.6, 3)
            decals.append((CRACK, f2, -0.6, -h + 1.0, -0.2, 0.3, h - 2.0, 0.3))
        parent, z0 = seg, 6
    tip = m.part(parent, (0, 0, 6), name='tail_tip')
    m.box(tip, DARK, -1.2, 1.0, 0, 2.4, 2.5, 5)
    m.box(tip, GLASS, -0.4, -1.5, 1, 0.8, 2.5, 3)
    # 前の胴の刃
    m.box(body, GLASS, -0.7, -3.5 - 6.5, -1.5, 1.4, 6.5, 3)
    decals.append((CRACK, body, -0.9, -9, -0.3, 0.4, 5, 0.4))
    f0 = m.part(body, (0, 3.5, 0), name='fin2_0')
    m.box(f0, GLASS, -0.6, -6.4, -1.5, 1.2, 6.0, 3)
    return m, mats, 8.0, decals


def serpent():
    return scale_model(serpent_base(), SERPENT_K)


def serpent_anims():
    """砂の大蛇の動き。体を左右にくねらせる波が頭から尾へ流れる(節ごとに少し遅れる)。首は持ち上げて左右へゆっくり揺れる。
    噛みつき(首を引いて突き出す)、尾の打ち据え(後ろ半分を振る)、砂吐き(頭を上げ首を左右へ振って 3 発)、潜り(頭から砂へ沈み、相手の足元で跳び出す)、
    砂泳ぎ(首を下げ背の刃だけを出して突き進む)、締め付け(体を丸めて輪になる)、ガラスの雨(背の刃を震わせる)、叩きつけ(高く伸び上がって前へ倒れ込む)、
    (第二形態)流砂(頭を下げて地面へ砂を吐き込む)・刃の破裂(体を縮めてから一気に背の刃を開く)、咆哮。第二形態の層: 背の刃が割れて伸びる。"""
    mob = 'sand_serpent'
    FL, FS = 1.2, 30.0

    def wave(pose, t, L, a=1.0):
        for i in range(SERPENT_SEGS):
            pose.r('seg%d' % (i + 1), y=a * (9 + i * 0.8) * S(t, L, ph=-(i + 1) * 0.11))
        pose.r('body', y=a * 6 * S(t, L))
        pose.r('tail_tip', y=a * 14 * S(t, L, ph=-0.99))
        return pose

    def neck(pose, up=0.0, sway=0.0, jaw=0.0, head=0.0):
        pose.r('neck1', x=-up, y=sway * 0.6).r('neck2', x=-up * 0.6, y=sway * 0.4).r('head', x=up * 1.4 + head).r('jaw', x=jaw)
        return pose

    def idle(t):
        p = neck(Pose(), sway=10 * S(t, 4.0), jaw=4 * max(0.0, S(t, 2.0)))
        p.r('hood', x=0).s('hood', 1 + 0.03 * S(t, 2.0))
        return wave(p, t, 4.0, 0.35)

    def walk(t):
        return wave(neck(Pose(), up=-6, sway=6 * S(t, FL, ph=0.15)), t, FL, 1.0)

    def ph3(mv, t):
        ph, k = phase(t, mob, mv)
        if ph == 'wind': return sm(k), 0.0, ph, k
        if ph == 'act': return 1 - sm(min(1, k * 3)), sm(min(1, k * 3)), ph, k
        return 0.0, 1 - sm(k), ph, k

    def bite(t):
        c, f, _, _ = ph3('bite', t)
        p = neck(Pose(), up=-14 * c + 22 * f, jaw=40 * c + 10 * f, head=-20 * c + 10 * f).p('body', z=2.0 * c - 5.0 * f)
        return wave(p, t, 1.0, 0.2)

    def tail(t):
        c, f, _, _ = ph3('tail', t)
        p = neck(Pose(), sway=-20 * c + 15 * f)
        for i in range(SERPENT_SEGS):
            w = (i + 1) / SERPENT_SEGS
            p.r('seg%d' % (i + 1), y=(25 * c - 45 * f) * w)
        return p

    def spit(t):
        c, f, ph, k = ph3('spit', t)
        sweep = (S(k, 1.0) * 30) if ph == 'act' else 0.0
        p = neck(Pose(), up=18 * c + 10 * f, jaw=25 * c + 35 * f, head=-25 * c, sway=sweep)
        p.s('hood', 1 + 0.25 * (c + f))
        return wave(p, t, 1.4, 0.2)

    def dive(t):
        ph, k = phase(t, mob, 'dive')
        if ph == 'wind':
            d = sm(k)
            p = neck(Pose(), up=-30 * d, head=-30 * d).p('body', y=-14 * d).r('body', x=20 * d)
            return wave(p, t, 0.6, 0.8)
        if ph == 'act':
            if k < 0.75:
                return wave(neck(Pose(), up=-30).p('body', y=-14), t, 0.4, 1.0)
            e = sm((k - 0.75) / 0.25)
            return neck(Pose(), up=-30 + 70 * e, jaw=40 * e).p('body', y=-14 + 16 * e).r('body', x=20 - 30 * e)
        r = 1 - sm(k)
        return wave(neck(Pose(), up=40 * r, jaw=40 * r).p('body', y=2 * r).r('body', x=-10 * r), t, 1.0, 0.3)

    def swim(t):
        ph, k = phase(t, mob, 'swim')
        d = sm(k) if ph == 'wind' else (1.0 if ph == 'act' else 1 - sm(k))
        p = neck(Pose(), up=-36 * d, head=-10 * d).p('body', y=-4.5 * d)
        return wave(p, t, 0.5, 0.6 + 0.6 * d)

    def coil(t):
        c, f, ph, k = ph3('coil', t)
        g = c + f
        p = neck(Pose(), up=20 * g, jaw=30 * f, sway=-30 * g)
        for i in range(SERPENT_SEGS):
            p.r('seg%d' % (i + 1), y=-38 * g)
        return p

    def glass(t):
        ph, k = phase(t, mob, 'glass')
        d = sm(k) if ph == 'wind' else (1.0 if ph == 'act' else 1 - sm(k))
        p = neck(Pose(), up=12 * d, jaw=20 * d)
        for i in range(SERPENT_SEGS):
            p.r('seg%d' % (i + 1), z=4 * d * S(t, 0.15, ph=i * 0.2))
        return wave(p, t, 2.0, 0.3)

    def quake(t):
        c, f, ph, k = ph3('quake', t)
        p = neck(Pose(), up=40 * c - 50 * f, head=-30 * c + 30 * f, jaw=30 * c).p('body', y=4 * c - 1 * f, z=2 * c - 4 * f)
        p.r('body', x=-20 * c + 14 * f)
        return p

    def quicksand(t):
        ph, k = phase(t, mob, 'quicksand')
        d = sm(k) if ph == 'wind' else (1.0 if ph == 'act' else 1 - sm(k))
        p = neck(Pose(), up=-20 * d, head=-30 * d, jaw=40 * d * (0.8 + 0.2 * S(t, 0.3)))
        return wave(p, t, 1.0, 0.4)

    def burst(t):
        c, f, ph, k = ph3('burst', t)
        p = neck(Pose(), up=30 * f - 10 * c, jaw=40 * f).p('body', y=-2 * c + 1 * f)
        for i in range(SERPENT_SEGS):
            p.r('seg%d' % (i + 1), y=-20 * c, x=-4 * f)
            p.s('fin2_%d' % (i + 1), (1.0, 1.0 + 1.6 * f, 1.0))
        p.s('fin2_0', (1.0, 1.0 + 1.6 * f, 1.0))
        return p

    def roar(t):
        c, f, ph, k = ph3('roar', t)
        g = c + f if ph != 'rec' else f
        p = neck(Pose(), up=40 * g, jaw=45 * g, head=-30 * g).s('hood', 1 + 0.35 * g)
        if ph == 'act': p.r('head', z=3 * S(t, 0.12))
        return p

    def hold(pose, k):
        neck(pose, up=-15 * k, jaw=20 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        neck(pose, up=-38 * c, jaw=30 * c + 10 * dead, head=-20 * c).p('body', y=-1.0 * c).r('head', z=25 * dead)
        for i in range(SERPENT_SEGS):
            pose.r('seg%d' % (i + 1), y=6 * c * S(i * 0.3, 1.0))
        return pose

    a = {'idle': sample(4.0, idle), 'walk': sample(FL, walk, step=FL / 24)}
    for mv, fn in (('bite', bite), ('tail', tail), ('spit', spit), ('dive', dive), ('swim', swim), ('coil', coil), ('glass', glass),
                   ('quake', quake), ('quicksand', quicksand), ('burst', burst), ('roar', roar)):
        a[mv] = sample(length(mob, mv), fn, loop=False)
    a.update(reactions(hold=hold, collapse=collapse))

    def phase2(t):  # 第二形態: 背の刃が割れて伸び、ゆっくり脈打つ
        k = 2.4 + 0.1 * S(t, 1.2)
        p = Pose()
        for i in range(SERPENT_SEGS + 1): p.s('fin2_%d' % i, (1.0, k, 1.0))
        return p.s('hood', 1.2)
    a['phase2'] = sample(2.4, phase2, step=0.1)
    return scale_anims((a, [gait_entry('walk', FL, FS, 0.0)], {}, {}), SERPENT_K)


def lion_base():
    """金の獅子(元の大きさ)。狼の骨を太く厚くした大きな猫の体: 深い胸と太い前脚、広い頭と短い鼻面、房のある尾。
    首の周りのたてがみは王の古い硬貨の板が何重にも重なってできている(金と濃い金、真ん中の紋が淡く光る)。肩・腰・前脚に金をかぶせた石の板。
    第二形態の日輪(sun_*: 首の中の細い光の筋)は、層で大きくしてたてがみの外へ放射状に出す。"""
    m, mats, hy, decals = wolf()
    FUR, PALE, DARK, NOSE, EYE, TOOTH = range(6)
    GOLD, GOLD_DARK, SHINE, STONE, MANE = 6, 7, 8, 9, 10
    mats.update({FUR: ('fur', (206, 162, 86)), PALE: ('fur', (238, 214, 160)), DARK: ('fur', (150, 104, 50)), EYE: ('glow', (255, 220, 110)),
                 GOLD: ('metal', (232, 190, 70)), GOLD_DARK: ('metal', (176, 130, 40)), SHINE: ('glow', (255, 236, 150)),
                 STONE: ('stone', (196, 176, 136)), MANE: ('fur', (172, 112, 46))})
    parts = _parts(m)

    def thicken(part, dx, dy=0, dz=0):
        holders = [q for q in part.children if q.name[0] == 'p' and q.name[1:].isdigit() and q.cubes]
        boxes = [c for q in holders for c in q.cubes]
        if not boxes: return
        x0 = min(c[1] for c in boxes); x1 = max(c[1] + c[4] for c in boxes)
        yc = sum(c[2] + c[5] / 2 for c in boxes) / len(boxes)
        for q in holders: q.cubes = [(mat, x - dx / 2, y, z - dz / 2, w + dx, h + dy, d + dz) for (mat, x, y, z, w, h, d) in q.cubes]
        for i, (mat, pp, x, y, z, w, h, d) in enumerate(decals):
            if pp is not part: continue
            cx = x + w / 2
            if w >= 0.8 * (x1 - x0): x, w = x - dx / 2, w + dx
            elif cx < -0.6: x -= dx / 2
            elif cx > 0.6: x += dx / 2
            if y > yc: y += dy
            decals[i] = (mat, pp, x, y, z - dz / 2 if d > 1 else z, w, h, d + dz if d > 1 else d)
    thicken(parts['chest'], 3, 1.5)
    thicken(parts['loin'], 2)
    thicken(parts['neck'], 3, 1)
    thicken(parts['head'], 3, 0.5)
    thicken(parts['jaw'], 1.5)
    for s_ in ('l', 'r'):
        for n_ in ('arm_f', 'forearm_f', 'pastern_f', 'paw_f'): thicken(parts[n_ + s_], 1.6, 0, 1.4)
        for n_ in ('thigh_h', 'shin_h', 'hock_h', 'paw_h'): thicken(parts[n_ + s_], 1.2, 0, 1)
        for n_ in ('scapula_f', 'thigh_h'):
            ox, oy, oz = parts[n_ + s_].off
            parts[n_ + s_].off = (ox * 1.35, oy, oz)
        ear = parts['ear_' + s_]
        ear.cubes = []
        for q in ear.children: q.cubes = [(mat, x, y + 1.0, z, w, h * 0.6, d) for (mat, x, y, z, w, h, d) in q.cubes]   # 丸く小さい耳
    neck, head, chest, loin = parts['neck'], parts['head'], parts['chest'], parts['loin']
    # 硬貨のたてがみ: 首の前の輪(内の毛の房 + 2 重の硬貨の板)
    mane = m.part(neck, (0, -0.5, -3.0), (rad(38), 0, 0), name='mane')
    for w_, h_ in ((7, 13), (10, 11), (11, 10), (13, 7)):                      # 丸い毛の房(四角に見えないよう段に重ねる)
        m.box(mane, MANE, -w_ / 2, -h_ / 2, -1.5, w_, h_, 4)
    for ring, (r0, n, sz) in enumerate(((6.2, 12, 2.4), (8.0, 16, 2.0))):
        for i in range(n):
            a = 2 * math.pi * (i + 0.5 * ring) / n
            x, y = math.cos(a) * r0, math.sin(a) * r0
            mat = GOLD if (i + ring) % 2 == 0 else GOLD_DARK
            m.box(mane, mat, x - sz / 2, y - sz / 2, -0.8 + ring * 0.9, sz, sz, 0.8)
            decals.append((SHINE, mane, x - 0.4, y - 0.4, -1.0 + ring * 0.9, 0.8, 0.8, 0.3))
    m.box(mane, MANE, -4.5, -6.5, 1.5, 9, 4, 5)                         # 首の後ろへ流れる毛
    # 日輪の光の筋(第二形態の層で 3.2 倍にして、たてがみの外へ出す)
    sun = m.part(mane, (0, 0, 0.5), name='sun')
    for i in range(12):
        a = 2 * math.pi * i / 12
        for j in range(3):
            rr = 1.0 + j * 0.9
            m.box(sun, SHINE if j == 2 else GOLD, math.cos(a) * rr - 0.4, math.sin(a) * rr - 0.4, -0.4, 0.8, 0.8, 0.8)
    # 金をかぶせた石の板(肩・腰・前脚)
    for part, x, y, z, w, h, d in ((chest, -5.5, -4.6, -6, 2.2, 3.5, 5), (chest, 3.3, -4.6, -6, 2.2, 3.5, 5), (loin, -4.2, -4.2, 2, 2, 3, 4),
                                   (loin, 2.2, -4.2, 2, 2, 3, 4)):
        m.box(part, STONE, x, y, z, w, h, d)
        m.box(part, GOLD, x - 0.2, y - 0.4, z + 0.5, w + 0.4, 0.6, d - 1)
    for s_ in ('l', 'r'):
        m.box(parts['forearm_f' + s_], GOLD, -1.6, 0.5, -1.6, 3.2, 1.2, 3.2)
    m.box(parts['tail3'], MANE, -1.8, -1.8, 1.5, 3.6, 3.6, 3.0)           # 尾の房
    m.box(parts['tail3'], GOLD, -0.9, -0.9, 4.2, 1.8, 1.8, 1.0)
    m.box(head, GOLD, -2.8, -3.6, -2.5, 5.6, 0.8, 2.2)                     # 額の金の飾り
    decals += [(EYE, head, -2.9, -1.8, -4.4, 1.2, 0.8, 0.4), (EYE, head, 1.7, -1.8, -4.4, 1.2, 0.8, 0.4), (SHINE, head, -0.5, -3.9, -2, 1, 0.4, 1)]
    return m, mats, hy, decals


def lion():
    return scale_model(lion_base(), LION_K)


def lion_anims():
    """金の獅子の動き。歩きと噛みつき・跳びかかり(lunge)は狼の骨の動き。爪の薙ぎ(前脚を振る)、突進(低く走る)、尾の払い、
    硬貨撒き(首を振ってたてがみを鳴らす)、叩きつけ(後ろ脚で立ち上がり両前脚で叩く)、守り(頭を下げてたてがみを前へ)、
    (第二形態)日輪(伏せて力を溜め、たてがみを広げて爆ぜる)・流星(高く跳んで落ちる)、咆哮。第二形態の層: 日輪の筋が開く。"""
    mob = 'gold_lion'
    a, gaits, checks, pts = wolf_anims(mob, lion_base)
    rest = pose_at(a['idle'], 0.0)
    a['claw'] = keyed(mob, 'claw', rest, P(chest=(0, -18, 0), neck=(0, -20, 0), arm_fl=(-75, 0, -10), forearm_fl=(40, 0, 0), jaw=(20, 0, 0)),
                      P(chest=(0, 24, 0), neck=(0, 28, 0), arm_fl=(-20, 0, 34), forearm_fl=(10, 0, 0), jaw=(30, 0, 0)), hit=0.4)
    a['rush'] = keyed(mob, 'rush', rest, P(chest=(10, 0, 0), neck=(20, 0, 0), tail1=(-10, 0, 0)),
                      P(chest=(-6, 0, 0), neck=(-8, 0, 0), jaw=(40, 0, 0), tail1=(40, 0, 0)),
                      shake=lambda t: P(arm_fl=(32 * S(t, 0.25), 0, 0), arm_fr=(-32 * S(t, 0.25), 0, 0), thigh_hl=(-26 * S(t, 0.25), 0, 0), thigh_hr=(26 * S(t, 0.25), 0, 0)))
    a['tail'] = keyed(mob, 'tail', rest, P(loin=(0, -16, 0), tail1=(10, -40, 0), tail2=(0, -20, 0), neck=(0, 25, 0)),
                      P(loin=(0, 28, 0), tail1=(-10, 70, 0), tail2=(0, 30, 0), neck=(0, -10, 0)), hit=0.3)
    a['coins'] = keyed(mob, 'coins', rest, P(neck=(-10, -25, 0), mane=(0, 0, -15)), P(neck=(-14, 25, 0), mane=(0, 0, 20), jaw=(30, 0, 0)), hit=0.3,
                       shake=lambda t: P(mane=(0, 0, 6 * S(t, 0.1))))
    a['slam'] = keyed(mob, 'slam', rest, P(body=(-40, 0, 0), body_p=(0, 4, 2), arm_fl=(-110, 0, 0), arm_fr=(-110, 0, 0), neck=(10, 0, 0), jaw=(30, 0, 0)),
                      P(body=(12, 0, 0), body_p=(0, -1.5, -3), arm_fl=(-20, 0, 0), arm_fr=(-20, 0, 0), neck=(-10, 0, 0), jaw=(20, 0, 0)), hit=0.4)
    a['guard'] = keyed(mob, 'guard', rest, P(neck=(25, 0, 0), head=(10, 0, 0), mane=(-20, 0, 0), body_p=(0, -1.2, 0)),
                       P(neck=(25, 0, 0), head=(10, 0, 0), mane=(-20, 0, 0), body_p=(0, -1.2, 0)))
    a['sunburst'] = keyed(mob, 'sunburst', rest, P(body_p=(0, -2.5, 0), neck=(20, 0, 0), mane=(0, 0, 0), mane_s=(1.25, 1.25, 1.0)),
                          P(body_p=(0, 0.5, 0), neck=(-35, 0, 0), head=(-20, 0, 0), jaw=(40, 0, 0), mane_s=(1.6, 1.6, 1.0)), hit=0.2,
                          shake=lambda t: P(mane=(0, 0, 4 * S(t, 0.12))))
    a['meteor'] = keyed(mob, 'meteor', rest, P(body_p=(0, -2.5, 0), body=(10, 0, 0), neck=(15, 0, 0)),
                        P(body=(20, 0, 0), arm_fl=(-60, 0, 0), arm_fr=(-60, 0, 0), thigh_hl=(40, 0, 0), thigh_hr=(40, 0, 0), jaw=(35, 0, 0)), hit=0.15)
    a['roar'] = keyed(mob, 'roar', rest, P(), P(chest=(-8, 0, 0), neck=(-26, 0, 0), head=(-14, 0, 0), jaw=(40, 0, 0), mane_s=(1.15, 1.15, 1.0)),
                      hit=0.25, shake=lambda t: P(head=(0, 0, 3 * S(t, 0.12))))

    def phase2(t):  # 第二形態: 日輪の筋がたてがみの外へ開き、ゆっくり回って脈打つ
        k = 3.2 + 0.15 * S(t, 1.0)
        return Pose().s('sun', (k, k, 1.0)).r('sun', z=360 * t / 4.0).s('mane', 1.1)
    a['phase2'] = sample(4.0, phase2, step=0.1)
    return scale_anims((a, gaits, checks, pts), LION_K)


def queen_base():
    """蜃気楼の女王狐(元の大きさ)。蜃気楼の狐の体に、硬貨の冠(額の大きな鏡の硬貨と、3 つの尖り)、首の白い襟毛、長い耳の先の金の環。
    陽炎の幻の尾 2 本に加えて、鏡の板の尾 6 本(qtail_*)を太い尾の中に重ねて隠し、第二形態の層で扇のように開いて九尾になる。"""
    m, mats, hy, decals = mirage_fox()
    FUR, PALE, DARK, NOSE, EYE, TOOTH = range(6)
    HEAT, HEAT2, COIN, SHINE = 6, 7, 8, 9
    MIRROR, MIRROR2 = 10, 11
    mats.update({FUR: ('fur', (232, 206, 156)), PALE: ('fur', (250, 244, 228)), DARK: ('fur', (196, 140, 86)), EYE: ('glow', (170, 236, 255)),
                 MIRROR: ('glow', (214, 240, 255)), MIRROR2: ('metal', (150, 196, 220))})
    parts = _parts(m)
    head, neck, t1 = parts['head'], parts['neck'], parts['tail1']
    m.box(head, COIN, -1.8, -3.2, -4.4, 3.6, 0.6, 3.0)                     # 大きな鏡の硬貨
    decals.append((SHINE, head, -1.2, -3.45, -4.0, 2.4, 0.4, 2.2))
    for x, h_ in ((-2.2, 2.0), (0, 3.0), (2.2, 2.0)):                       # 冠の尖り
        m.box(head, COIN, x - 0.5, -3.2 - h_, -2.2, 1.0, h_, 1.0)
        decals.append((SHINE, head, x - 0.3, -3.2 - h_ - 0.2, -2.0, 0.6, 0.4, 0.6))
    for s_ in ('l', 'r'):
        m.box(parts['ear_' + s_], COIN, -1.1, -7.0, -0.6, 2.2, 0.6, 1.2)    # 耳の金の環
    m.box(neck, PALE, -3.2, -1.5, -5.5, 6.4, 5, 5)                         # 白い襟毛
    m.box(parts['chest'], PALE, -3.4, 1.0, -8, 6.8, 2.5, 5)
    # 鏡の板の尾 6 本(太い尾の中に重ねて隠す。層で開く)
    for i in range(6):
        q = m.part(t1, (0, -0.3, 0.6), name='qtail_%d' % i)
        m.box(q, MIRROR2, -0.6, -0.6, 0, 1.2, 1.2, 4.2)
        m.box(q, MIRROR, -0.8, -0.8, 4.2, 1.6, 1.6, 4.0)
        m.box(q, MIRROR, -0.5, -0.5, 8.2, 1.0, 1.0, 2.0)
        decals.append((SHINE, q, -0.3, -1.0, 5.0, 0.6, 0.4, 2.5))
    return m, mats, hy, decals


def queen():
    return scale_model(queen_base(), QUEEN_K)


def queen_anims():
    """雪豹の女王の動き。雪豹の動き(歩き・走り・噛みつき・跳びかかり・尾の鞭・遠吠え)を大きくし、爪の薙ぎ・2 本の尾の叩きつけ・連続の跳びかかりを足す。"""
    mob = 'snow_leopard_queen'
    a, gaits, checks, pts = wolf_anims(mob, queen_base)
    rest = pose_at(a['idle'], 0.0)
    a['claw'] = keyed(mob, 'claw', rest, P(chest=(0, -20, 0), neck=(0, -18, 0), arm_fl=(-75, 0, -12), forearm_fl=(40, 0, 0), jaw=(20, 0, 0)),
                      P(chest=(0, 24, 0), neck=(0, 22, 0), arm_fl=(-20, 0, 34), forearm_fl=(10, 0, 0), jaw=(30, 0, 0)), hit=0.35)
    a['twin_lash'] = keyed(mob, 'twin_lash', rest, P(loin=(-8, 0, 0), chest=(-10, 0, 0), tail1=(-60, 0, 0), tail2=(-30, 0, 0), tail3=(-20, 0, 0), neck=(-12, 0, 0)),
                           P(loin=(10, 0, 0), chest=(8, 0, 0), tail1=(70, 0, 0), tail2=(40, 0, 0), tail3=(20, 0, 0), neck=(10, 0, 0), jaw=(25, 0, 0)), hit=0.3)
    a['rush'] = keyed(mob, 'rush', rest, P(chest=(8, 0, 0), neck=(14, 0, 0), ear_l=(-30, 0, 0), ear_r=(-30, 0, 0)),
                      P(chest=(-6, 0, 0), neck=(-8, 0, 0), jaw=(35, 0, 0), tail1=(30, 0, 0)),
                      shake=lambda t: P(arm_fl=(35 * S(t, 0.3), 0, 0), arm_fr=(-35 * S(t, 0.3), 0, 0), thigh_hl=(-30 * S(t, 0.3), 0, 0), thigh_hr=(30 * S(t, 0.3), 0, 0)))
    a['roar'] = keyed(mob, 'roar', rest, P(chest=(6, 0, 0), neck=(10, 0, 0)), P(chest=(-12, 0, 0), neck=(-30, 0, 0), jaw=(45, 0, 0), ear_l=(-40, 0, 0), ear_r=(-40, 0, 0)),
                      hit=0.25, shake=lambda t: P(neck=(0, 0, 3 * S(t, 0.12))))
    return scale_anims((_mirror_tail(a), gaits, checks, pts), QUEEN_K)


def ape_king_base():
    """氷背の大猿の王(元の大きさ = 大猿の元の大きさ。APE_KING_K 倍して使う)。背の氷河が山になる(大きく尖った氷の峰 5 つ・継ぎ目の光)、
    頭に氷の冠、顎から垂れる氷柱の髭、拳の氷の塊がさらに大きく、肩から太い氷晶。"""
    m, mats, hy, decals = ape_base()
    FUR, FUR_DK, SKIN, ICE, ICE_DK, GLOW, EYE, DARK = range(8)
    P_ = _parts(m)
    torso, head, jaw = P_['torso'], P_['head'], P_['jaw']
    for k_, (x, y, z, rx, rz, w, ln) in enumerate(((0, -7.5, 4.0, 40, 0, 2.6, 11), (-2.6, -6.5, 4.0, 45, -20, 2.0, 8), (2.6, -6.5, 4.0, 45, 20, 2.0, 8.5),
                                                   (-1.4, -4.0, 4.6, 60, -10, 1.8, 7), (1.6, -3.5, 4.6, 60, 12, 1.8, 6.5))):
        pk = m.part(torso, (x, y, z), (rad(rx), 0, rad(rz)))
        m.box(pk, ICE if k_ % 2 else ICE_DK, -w / 2, -ln, -w / 2, w, ln, w)
        m.box(pk, ICE, -w / 4, -ln - 1.4, -w / 4, w / 2, 1.4, w / 2)
        decals.append((GLOW, pk, -w / 2, -ln * 0.5, -w / 2 - 0.05, w, 0.4, 0.3))
    for k_, (x, ln, rz) in enumerate(((0, 3.2, 0), (-1.5, 2.4, 22), (1.5, 2.4, -22), (-2.6, 1.8, 40), (2.6, 1.8, -40))):
        cr = m.part(head, (x, -5.4, -0.5), (rad(-10), 0, rad(rz)))
        m.box(cr, ICE, -0.4, -ln, -0.4, 0.8, ln, 0.8)
        m.box(cr, GLOW, -0.2, -ln - 0.4, -0.2, 0.4, 0.4, 0.4)
    for k_, x in enumerate((-1.0, 0.0, 1.0)):
        m.box(jaw, ICE, x - 0.3, 1.0, -2.6 + abs(x) * 0.3, 0.6, 1.6 + (k_ == 1) * 0.8, 0.6)
    for s_ in ('l', 'r'):
        fa = P_['forearm_' + s_]
        m.box(fa, ICE_DK, -2.4, 3.6, -2.4, 4.8, 3.6, 4.8)
    return m, mats, hy, decals


def ape_king():
    return scale_model(ape_king_base(), APE_KING_K)


def ape_king_anims():
    """氷背の大猿の王の動き。大猿の動き(ゴブリンの骨)を大きくし、跳びかかりの叩きつけ(屈んで跳び、両の拳で着地)と雪崩(胸を叩いて背の氷河を揺らす)を足す。"""
    mob = 'ice_ape_king'
    a, gaits, checks, pts = goblin_anims(mob, ape_king_base)
    rest = pose_at(a['idle'], 0.0)
    a['pound'] = keyed(mob, 'pound', rest,
                       P(torso=(-26, 0, 0), head=(-10, 0, 0), arm_l=(-175, 0, 18), arm_r=(-175, 0, -18), forearm_l=(-30, 0, 0), forearm_r=(-30, 0, 0),
                         body_p=(0, 0.6, 0.6), jaw=(20, 0, 0)),
                       P(torso=(44, 0, 0), head=(10, 0, 0), arm_l=(-40, 0, 10), arm_r=(-40, 0, -10), forearm_l=(-10, 0, 0), forearm_r=(-10, 0, 0),
                         body_p=(0, -1.6, -1.0), jaw=(30, 0, 0)), hit=0.3, shake=lambda t: P(torso=(0, 0, 1.5 * S(t, 0.1))))
    a['leap'] = keyed(mob, 'leap', rest,
                      P(torso=(20, 0, 0), arm_l=(30, 0, 20), arm_r=(30, 0, -20), body_p=(0, -1.8, 0.5)),
                      P(torso=(30, 0, 0), arm_l=(-60, 0, 10), arm_r=(-60, 0, -10), forearm_l=(-10, 0, 0), forearm_r=(-10, 0, 0), body_p=(0, -1.2, -1.0), jaw=(30, 0, 0)),
                      hit=0.6, shake=lambda t: P(torso=(0, 0, 1.0 * S(t, 0.1))))
    a['avalanche'] = keyed(mob, 'avalanche', rest, P(torso=(-12, 0, 0), arm_l=(-80, 0, 50), arm_r=(-80, 0, -50), head=(-20, 0, 0), jaw=(30, 0, 0)),
                           P(torso=(-16, 0, 0), arm_l=(-60, 0, 20), arm_r=(-60, 0, -20), head=(-30, 0, 0), jaw=(40, 0, 0)),
                           hit=0.2, shake=lambda t: P(arm_l=(25 * S(t, 0.25), 0, 0), arm_r=(-25 * S(t, 0.25), 0, 0), torso=(0, 0, 2 * S(t, 0.25))))
    a['roar'] = keyed(mob, 'roar', rest, P(torso=(10, 0, 0), arm_l=(-30, 0, 0), arm_r=(-30, 0, 0)),
                      P(torso=(-18, 0, 0), head=(-34, 0, 0), jaw=(40, 0, 0), arm_l=(-70, 0, 60), arm_r=(-70, 0, -60), forearm_l=(-30, 0, 0),
                        forearm_r=(-30, 0, 0), ear_l=(0, 0, -20), ear_r=(0, 0, 20)), hit=0.25, shake=lambda t: P(head=(0, 0, 3 * S(t, 0.12))))
    return scale_anims((a, gaits, checks, pts), APE_KING_K)


def agent_base():
    """買い手の代理人(元の大きさ = 傭兵の元の大きさ。AGENT_K 倍して使う)。傭兵の隊長の体に、硬貨の仮面(目の切れ込みが金に光る)、硬貨を連ねた肩当てと
    外套の裾の金の縁、胸に買い手の大きな硬貨の紋。体の周りを硬貨の輪(coins)が回り続ける(別の層の動き)= 買い手の力。剣は金の剣(描画で持たせる)。"""
    m, mats, hy, decals = captain_base()
    SKIN, COAT, HOOD, FUR, METAL, COIN, GLOW, SCARF, DARK, BOOT, METAL_DK, CAPE = range(12)
    P_ = _parts(m)
    head, torso, cb = P_['head'], P_['torso'], P_['cloth_b']
    m.box(head, COIN, -2.5, -5.0, -2.75, 5.0, 3.6, 0.5)                 # 硬貨の仮面
    m.box(head, GLOW, -1.8, -3.9, -2.85, 1.2, 0.5, 0.3)
    m.box(head, GLOW, 0.6, -3.9, -2.85, 1.2, 0.5, 0.3)
    m.box(torso, COIN, -1.6, -8.4, -2.5, 3.2, 3.2, 0.5)                 # 胸の硬貨の紋
    m.box(torso, GLOW, -0.5, -7.3, -2.6, 1.0, 1.0, 0.3)
    for s_ in ('l', 'r'):                                                # 硬貨を連ねた肩当て
        ar = P_['arm_' + s_]
        for k_ in range(3):
            m.box(ar, COIN, -1.9, -1.5 + k_ * 1.1, -1.9, 3.8, 0.8, 3.8)
    m.box(cb, COIN, -3.9, 10.4, 0.6, 7.8, 0.6, 0.8)                     # 外套の裾の金の縁
    ring = m.part(torso, (0, -5, 0), name='coins')                     # 体の周りを回る硬貨の輪
    for k_ in range(8):
        a_ = k_ * math.pi / 4
        cp = m.part(ring, (math.cos(a_) * 7.5, (k_ % 2) * 1.2 - 0.6, math.sin(a_) * 7.5), (0, -a_, rad(15)))
        m.box(cp, COIN, -0.9, -0.9, -0.15, 1.8, 1.8, 0.3)
        m.box(cp, GLOW, -0.35, -0.35, -0.2, 0.7, 0.7, 0.4)
    return m, mats, hy, decals


def agent():
    return scale_model(agent_base(), AGENT_K)


def agent_anims():
    """買い手の代理人の動き。傭兵の動き(歩き・走り・斬り・突き・鎖の鉤)に、大振り・硬貨の嵐(左手を掲げて硬貨を降らせる)・硬貨の爆ぜ(両手を広げる)・
    指笛を足す。硬貨の輪は別の層(coins)で回り続ける。"""
    mob = 'coin_agent'
    a, gaits, checks, pts = hunter_anims(mob, agent_base)
    rest = pose_at(a['idle'], 0.0)
    a['cleave'] = keyed(mob, 'cleave', rest,
                        P(torso=(-14, -10, 0), arm_r=(-170, 0, 10), arm_l=(-165, 0, -20), forearm_r=(-30, 0, 0), forearm_l=(-40, 0, 0), sword=(-40, 0, 0),
                          body_p=(0, -0.4, 0.8)),
                        P(torso=(32, 6, 0), arm_r=(-50, 0, 0), arm_l=(-55, 0, -20), forearm_r=(-10, 0, 0), forearm_l=(-20, 0, 0), sword=(10, 0, 0),
                          body_p=(0, -1.8, -2.4)), hit=0.3)
    a['coin_storm'] = keyed(mob, 'coin_storm', rest, P(arm_l=(-170, 0, -10), forearm_l=(-10, 0, 0), head=(-14, 0, 0), torso=(-6, 0, 0)),
                            P(arm_l=(-175, 0, -5), forearm_l=(0, 0, 0), head=(-20, 0, 0), torso=(-8, 0, 0)), hit=0.2,
                            shake=lambda t: P(arm_l=(0, 0, 4 * S(t, 0.2))))
    a['coin_burst'] = keyed(mob, 'coin_burst', rest, P(arm_l=(-40, 0, -60), arm_r=(-40, 0, 60), torso=(10, 0, 0), body_p=(0, -0.8, 0)),
                            P(arm_l=(-80, 0, -100), arm_r=(-80, 0, 100), torso=(-12, 0, 0), head=(-14, 0, 0)), hit=0.25)
    a['call'] = keyed(mob, 'call', rest, P(arm_l=(-70, 0, 30), forearm_l=(-110, 0, 0), head=(-6, 0, 0)),
                      P(arm_l=(-80, 0, 34), forearm_l=(-120, 0, 0), head=(-14, 0, 0), arm_r=(-160, 0, -10), forearm_r=(-10, 0, 0), sword=(-60, 0, 0)),
                      hit=0.3, shake=lambda t: P(head=(0, 0, 1.5 * S(t, 0.1))))
    a['roar'] = keyed(mob, 'roar', rest, P(torso=(6, 0, 0)), P(torso=(-12, 0, 0), arm_l=(-60, 0, -70), arm_r=(-60, 0, 70), head=(-20, 0, 0)), hit=0.25)
    a['coins'] = sample(4.0, lambda t: Pose().r('coins', y=360 * t / 4.0), step=0.1)   # 別の層で回り続ける
    return scale_anims((a, gaits, checks, pts), AGENT_K)

    """蜃気楼の女王狐の動き。歩き・噛みつき・跳びかかりは狼の骨、幻(mirage)は蜃気楼の狐の動き。狐火(首を振って 3 つ撃つ)、尾の薙ぎ(体ごと回る)、
    鏡の光(頭を下げて額の鏡を前へ向け、首を振る)、陽炎(尾を高く掲げて揺らす)、消えて背後へ(しゃがんで跳ぶ)、
    (第二形態)鏡の光の放射(九尾を開いて天を仰ぐ)・鏡の嵐(尾を大きく振る)、咆哮。第二形態の層: 鏡の板の尾 6 本が扇に開く。"""
    mob = 'mirage_queen'
    a, gaits, checks, pts = mirage_fox_anims_for(mob, queen_base)
    rest = pose_at(a['idle'], 0.0)
    a['foxfire'] = keyed(mob, 'foxfire', rest, P(neck=(-20, -20, 0), jaw=(20, 0, 0)), P(neck=(-20, 20, 0), jaw=(35, 0, 0)), hit=0.15,
                         shake=lambda t: P(neck=(0, 25 * S(t, 0.5), 0)))
    a['sweep'] = keyed(mob, 'sweep', rest, P(body=(0, -30, 0), tail1=(-20, -60, 0), mirage_l=(0, -30, 0), mirage_r=(0, -30, 0)),
                       P(body=(0, 330, 0), tail1=(-20, 60, 0), mirage_l=(0, 30, 0), mirage_r=(0, 30, 0)), hit=0.6)
    a['beam'] = keyed(mob, 'beam', rest, P(neck=(10, -20, 0), head=(-10, 0, 0), body_p=(0, -1.0, 0)), P(neck=(10, 20, 0), head=(-10, 0, 0), body_p=(0, -1.0, 0)),
                      hit=0.9)
    a['haze'] = keyed(mob, 'haze', rest, P(tail1=(-60, 0, 0), mirage_l=(-30, 40, 0), mirage_r=(-30, -40, 0)),
                      P(tail1=(-70, 0, 0), mirage_l=(-40, 55, 0), mirage_r=(-40, -55, 0), neck=(-20, 0, 0)), hit=0.3,
                      shake=lambda t: P(tail1=(0, 15 * S(t, 0.3), 0), mirage_l=(0, 14 * S(t, 0.25), 0), mirage_r=(0, -14 * S(t, 0.25), 0)))
    a['blink'] = keyed(mob, 'blink', rest, P(body_p=(0, -2.0, 0), neck=(20, 0, 0), ear_l=(-40, 0, 0), ear_r=(-40, 0, 0)),
                       P(body_p=(0, 0.5, -1.5), neck=(-15, 0, 0), jaw=(40, 0, 0)), hit=0.5)
    fan = {('qtail_%d' % i): (-20 - 6 * (i % 3), (-1 if i % 2 else 1) * (40 + 18 * (i // 2)), 0) for i in range(6)}
    a['prism'] = keyed(mob, 'prism', rest, P(neck=(-30, 0, 0), head=(-20, 0, 0), tail1=(-60, 0, 0)),
                       P(neck=(-45, 0, 0), head=(-25, 0, 0), tail1=(-70, 0, 0), jaw=(30, 0, 0), mirage_l=(-30, 60, 0), mirage_r=(-30, -60, 0)), hit=0.2)
    a['storm'] = keyed(mob, 'storm', rest, P(tail1=(-50, 0, 0), neck=(-15, 0, 0)), P(tail1=(-60, 0, 0), neck=(-25, 0, 0), jaw=(30, 0, 0)), hit=0.2,
                       shake=lambda t: P(tail1=(0, 35 * S(t, 0.6), 0), mirage_l=(0, 25 * S(t, 0.6, ph=0.2), 0), mirage_r=(0, -25 * S(t, 0.6, ph=0.2), 0)))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(chest=(-8, 0, 0), neck=(-30, 0, 0), head=(-20, 0, 0), jaw=(40, 0, 0), ear_l=(-30, 0, 0), ear_r=(-30, 0, 0)),
                      hit=0.25, shake=lambda t: P(head=(0, 0, 3 * S(t, 0.12))))

    def phase2(t):  # 第二形態: 鏡の板の尾 6 本が扇に開いて揺れる(九尾)
        p = Pose()
        for i in range(6):
            x, y, z = fan['qtail_%d' % i]
            p.r('qtail_%d' % i, x=x + 5 * S(t, 1.6, ph=i * 0.15), y=y + 6 * S(t, 2.0, ph=i * 0.1)).s('qtail_%d' % i, 1.25)
        return p
    a['phase2'] = sample(4.0, phase2, step=0.1)
    return scale_anims((a, gaits, checks, pts), QUEEN_K)


def mirage_fox_anims_for(mob, build):
    """蜃気楼の狐の動き(狼の骨 + 幻)を、別のモブの名前で作る。"""
    a, gaits, checks, pts = wolf_anims(mob, build)
    rest = pose_at(a['idle'], 0.0)
    a['mirage'] = keyed(mob, 'mirage', rest, P(neck=(-25, 0, 0), head=(-10, 0, 0), tail1=(-30, 0, 0), mirage_l=(0, 25, 0), mirage_r=(0, -25, 0)),
                        P(neck=(-35, 0, 0), head=(-20, 0, 0), tail1=(-45, 0, 0), mirage_l=(-20, 45, 0), mirage_r=(-20, -45, 0),
                          mirage2_l=(0, 20, 0), mirage2_r=(0, -20, 0)), hit=0.3,
                        shake=lambda t: P(tail1=(0, 10 * S(t, 0.3), 0), mirage_l=(0, 12 * S(t, 0.25), 0), mirage_r=(0, -12 * S(t, 0.25), 0)))
    return a, gaits, checks, pts


MOVES.update({
    # カルム荒野(P4)。基の動きの技(claw・grab・smash・roots)は、基の動きを作るのに要るので残す(Java は使わない)
    'sand_swimmer': {'bite': (8, 3, 8), 'dive': (16, 16, 20), 'spit': (12, 2, 12)},
    'salt_scorpion': {'bite': (10, 3, 10), 'sting': (14, 4, 14)},
    'coin_jackal': {'bite': (8, 3, 6), 'lunge': (14, 6, 14)},
    'bandit': {'slash': (10, 4, 10), 'sand': (12, 2, 12)},
    'dust_wraith': {'bolt': (12, 2, 10), 'burst': (20, 4, 24)},
    'urn_guard': {'smash': (20, 4, 22), 'roots': (24, 10, 20), 'beam': (22, 8, 18)},
    'bandit_chief': {'slash': (12, 4, 12), 'cleave': (24, 4, 24), 'guard': (4, 40, 6), 'whistle': (12, 20, 8)},
    'great_salt_scorpion': {'bite': (12, 3, 12), 'sting': (16, 4, 16), 'rain': (20, 10, 16), 'sweep': (16, 5, 18)},
    # 足したモブ 3(依頼者の選択 2026-11-14)
    'coin_scarab': {'gore': (10, 3, 10), 'charge': (14, 16, 20), 'shell': (6, 40, 8)},
    'mirage_fox': {'bite': (8, 3, 6), 'lunge': (12, 6, 12), 'mirage': (10, 6, 10)},
    'fire_vulture': {'swoop': (16, 18, 30), 'peck': (10, 3, 10), 'feather': (14, 4, 14)},
    # 願いの大祭殿の主(依頼者の決定 2026-11-14)
    'bandit_lord': {'combo': (10, 30, 16), 'spin': (16, 10, 18), 'knives': (12, 4, 14), 'smoke': (14, 6, 12), 'vanish': (10, 16, 14),
                    'call': (12, 20, 8), 'lunge': (14, 10, 18), 'parry': (4, 40, 6), 'slam': (20, 4, 22), 'shards': (22, 24, 16), 'roar': (0, 30, 10)},
    # カルムの祭壇の主(依頼者の決定 2026-11-14)
    'sand_serpent': {'bite': (10, 3, 10), 'tail': (12, 4, 12), 'spit': (14, 10, 14), 'dive': (16, 30, 20), 'swim': (16, 20, 20), 'coil': (16, 6, 18),
                     'glass': (18, 16, 16), 'quake': (20, 4, 22), 'quicksand': (24, 40, 18), 'burst': (30, 6, 24), 'roar': (0, 30, 10)},
    'gold_lion': {'bite': (10, 3, 10), 'claw': (14, 5, 14), 'lunge': (18, 6, 16), 'rush': (18, 22, 26), 'tail': (10, 4, 10), 'coins': (16, 6, 16),
                  'slam': (20, 4, 22), 'guard': (6, 50, 6), 'sunburst': (36, 8, 30), 'meteor': (24, 20, 24), 'roar': (0, 30, 10)},
    'mirage_queen': {'bite': (8, 3, 6), 'lunge': (12, 6, 12), 'mirage': (12, 8, 10), 'foxfire': (14, 20, 12), 'sweep': (12, 5, 14), 'beam': (20, 10, 18),
                     'haze': (16, 6, 14), 'blink': (10, 10, 14), 'prism': (30, 8, 24), 'storm': (24, 30, 18), 'roar': (0, 30, 10)},
    'vessel_colossus': {'smash': (20, 4, 22), 'sweep': (18, 6, 18), 'beam': (24, 10, 18), 'coin_rain': (26, 24, 16), 'fissure': (22, 14, 18),
                        'call': (20, 20, 12), 'stomp': (22, 4, 20), 'guard': (6, 60, 6), 'torrent': (30, 40, 20), 'voice': (40, 40, 24), 'roar': (0, 30, 10)},
})
BOSS_SCALE['bandit_chief'] = CHIEF_K


# ================================================================== リーフェ P4 の新しい敵(依頼者の決定 2026-11-14 案 A)
def _strip(part):
    """骨の箱(名前の無い子)を外す。骨の位置と名前の付いた子の骨は残す(歩きの逆運動学と動きはそのまま使える)。"""
    part.children = [c for c in part.children if not c.name.startswith('p')]


def _bones(m):
    out = {}
    def walk(p):
        out[p.name] = p
        for c in p.children: walk(c)
    walk(m.root)
    return out


def scarecrow():
    """歩く案山子(リーフェの麦畑の雑魚)。ゴブリンと同じ骨(腰と膝を曲げた二足)に、麦わらの体を作る。
    実物の案山子: 十字の木の柱に古着を着せて藁を詰め、頭は袋か南瓜、つばの広い帽子、腕の先から藁がはみ出す。
    ファンタジーの姿(コンセプト「風穴の願いで、麦畑を守る人形が歩き出した」): 頭は割れた南瓜で、割れ目と目と口の中が灯りのように光る。
    体は藁の束が服を破ってはみ出し、背には十字の柱が刺さったまま。武器は古い鎌(dagger の骨)、盾の骨には吊るした角灯。
    借りた考え(形・名前は写さない): モンスターハンターの小さな獣人は、拾った道具で役目が見た目で分かる → 鎌と角灯を遠目で分かる大きさにする。
    動きはゴブリンの前かがみの歩きを使う(人形らしいぎこちなさは、腕を広げた姿勢で出す)。"""
    m, mats, hy, _ = goblin()
    B = _bones(m)
    STRAW, STRAW_D, CLOTH, PUMPKIN, PUMP_D, GLOW, HAT, POLE, BLADE, LAMP = range(20, 30)
    mats = {STRAW: ('fur', (212, 180, 92)), STRAW_D: ('fur', (170, 136, 64)), CLOTH: ('cloth', (110, 92, 120)),
            PUMPKIN: ('skin', (222, 128, 40)), PUMP_D: ('skin', (170, 88, 28)), GLOW: ('glow', (255, 214, 96)),
            HAT: ('leather', (92, 70, 48)), POLE: ('wood', (120, 88, 56)), BLADE: ('metal', (160, 164, 170)), LAMP: ('glow', (255, 196, 80))}
    for n in ('body', 'cloth_f', 'cloth_b', 'thigh_l', 'shin_l', 'foot_l', 'thigh_r', 'shin_r', 'foot_r', 'torso', 'head', 'ear_l', 'ear_r', 'jaw',
              'arm_l', 'forearm_l', 'arm_r', 'forearm_r', 'dagger', 'shield'):
        _strip(B[n])
    m.box(B['body'], STRAW_D, -2.5, -1.6, -1.5, 5, 3, 3)
    m.box(B['cloth_f'], CLOTH, -1.5, 0, -1, 3, 3, 1)
    m.box(B['cloth_b'], CLOTH, -2, 0, 0, 4, 3, 1)
    for s in ('l', 'r'):
        m.box(B['thigh_' + s], POLE, -0.5, -0.4, -0.5, 1, 5, 1)
        m.box(B['thigh_' + s], STRAW, -1, 3, -1, 2, 2, 2)
        m.box(B['shin_' + s], POLE, -0.5, -0.2, -0.5, 1, 5, 1)
        m.box(B['foot_' + s], STRAW_D, -1, -0.07, -2.5, 2, 1, 3)
        m.box(B['arm_' + s], CLOTH, -1.5, -1.1, -1.5, 3, 4, 3)
        m.box(B['forearm_' + s], POLE, -0.5, -0.2, -0.5, 1, 5, 1)
        m.box(B['forearm_' + s], STRAW, -1.5, 3.8, -1.5, 3, 2, 3)            # 袖から出る藁
        m.box(B['forearm_' + s], STRAW, -0.5, 5.5, -0.5, 1, 2, 1, rot=(0.3, 0, 0.4))
    t = B['torso']
    m.box(t, CLOTH, -3, -6.4, -2, 6, 6, 4)
    m.box(t, STRAW, -2.5, -1.5, -1.5, 5, 2, 3)
    for (x, y, z, a) in ((-3.2, -4, -1, 0.6), (3.2, -3, 0, -0.6), (0, -6.8, 1.8, 0.2), (-1.5, -2, -2.4, 0.3), (2, -5.5, -2.3, -0.4)):
        m.box(t, STRAW, -0.5, -2.5, -0.5, 1, 3, 1, off=(x, y, z), rot=(0.4, 0, a))   # 服を破ってはみ出す藁
    m.box(t, POLE, -0.5, -12, 1.8, 1, 14, 1)                               # 背に刺さったままの十字の柱
    m.box(t, POLE, -5, -9, 1.8, 10, 1, 1)
    h = B['head']
    m.box(h, PUMPKIN, -3.5, -6.5, -3.5, 7, 6, 7)
    m.box(h, PUMP_D, -1.5, -7, -1.5, 3, 1, 3)
    m.box(h, POLE, -0.5, -8.5, -0.5, 1, 2, 1)
    m.box(h, PUMP_D, 2.3, -6.6, -2, 1.4, 4, 4, rot=(0, 0, 0.3))              # 割れた殻(右の頬が欠ける)
    m.box(h, GLOW, 2.0, -5, -1.5, 1, 3, 3)                                    # 割れ目の奥の灯り
    m.box(h, HAT, -5, -7.2, -5, 10, 1, 10)                                     # つばの広い帽子
    m.box(h, HAT, -3, -10, -3, 6, 3, 6)
    m.box(B['ear_l'], STRAW, 0, -0.5, -0.5, 3, 1, 1)
    m.box(B['ear_r'], STRAW, -3, -0.5, -0.5, 3, 1, 1)
    m.box(B['jaw'], PUMPKIN, -2.5, 0, -3, 5, 1, 3)
    d = B['dagger']
    m.box(d, POLE, -0.5, -0.5, -9, 1, 1, 10)                                   # 鎌の柄(前へ長く)
    m.box(d, BLADE, -0.5, -0.5, -10, 1, 5, 1)                                  # 鎌の刃(柄の先から下へ)
    m.box(d, BLADE, -0.5, 3.5, -12, 1, 1, 2)                                   # 刃の先は前へ曲がる
    m.box(d, BLADE, -0.5, 1.5, -11, 1, 2, 1)
    sh = B['shield']
    m.box(sh, POLE, 0, -0.5, -0.5, 1, 3, 1)
    m.box(sh, LAMP, -1, 2.5, -1.5, 3, 3, 3)                                    # 吊るした角灯
    m.box(sh, POLE, -1.2, 5.5, -1.7, 3.4, 0.6, 3.4)
    decals = [(GLOW, h, -2.5, -4.5, -3.7, 1.5, 1.5, 0.4), (GLOW, h, 1, -4.5, -3.7, 1.5, 1.5, 0.4),     # 目
              (GLOW, h, -2, -2.4, -3.7, 4, 1, 0.4), (PUMP_D, h, -1, -2.4, -3.75, 1, 1, 0.4),          # ぎざぎざの口
              (PUMP_D, h, -3.5, -6.5, -0.5, 7, 6, 0.4)]                                               # 南瓜の筋
    upright(m, thigh=-8.0, shin=16.0)                              # 人型は真っ直ぐ立つ(依頼者の指示 2026-11-19。ゴブリンの走りの歩幅に届くよう少しだけ曲げを残す)
    return m, mats, hy, decals


def _puppet(mage):
    """傀儡子の傀儡(味方の召喚物。依頼者の指示 2026-11-17)。ゴブリンと同じ骨(腰と膝を曲げた二足)に、木の操り人形の体を作る。
    実物の操り人形(マリオネット): 木の胴と手足を球の関節で繋ぎ、頭と肩と手の糸を上の十字の操り板から吊る。吊られているので膝と腰が少し折れる
    (ゴブリンの前かがみの歩きがそのまま合う)。
    ファンタジーの姿(コンセプト「マナで動く人形」): 操り板は誰の手も無く頭の上に浮き、糸はマナの光。胸の真ん中にマナの核が光る。
    盾の傀儡 = 兜と大盾と短い剣(青い光)。術の傀儡 = とんがり帽子と法衣と、光の玉の付いた杖・浮かぶ魔導書(紫の光)。役目が遠目の形と光の色で分かるようにする。"""
    m, _mats, hy, _ = goblin()
    B = _bones(m)
    WOOD, WOOD_D, JOINT, IRON, GLOW, CLOTH, CLOTH_D, PAGE = range(40, 48)
    glow = (190, 120, 255) if mage else (110, 214, 255)
    mats = {WOOD: ('wood', (196, 160, 112) if mage else (156, 112, 70)), WOOD_D: ('wood', (128, 96, 64) if mage else (104, 72, 46)),
            JOINT: ('metal', (88, 84, 96)), IRON: ('metal', (150, 160, 176)), GLOW: ('glow', glow),
            CLOTH: ('cloth', (92, 62, 150)), CLOTH_D: ('cloth', (58, 40, 104)), PAGE: ('bone', (236, 228, 204))}
    for n in ('body', 'cloth_f', 'cloth_b', 'thigh_l', 'shin_l', 'foot_l', 'thigh_r', 'shin_r', 'foot_r', 'torso', 'head', 'ear_l', 'ear_r', 'jaw',
              'arm_l', 'forearm_l', 'arm_r', 'forearm_r', 'dagger', 'shield'):
        _strip(B[n])
    m.box(B['body'], WOOD_D, -2.5, -1.6, -1.5, 5, 3, 3)                      # 腰の木の塊
    m.box(B['body'], JOINT, -3, -0.4, -1, 6, 1, 2)                           # 脚の付け根の軸
    skirt = CLOTH if mage else IRON
    m.box(B['cloth_f'], skirt, -2, 0, -1, 4, 4 if mage else 3, 1)            # 前垂れ(術 = 法衣の裾、盾 = 鉄の草摺)
    m.box(B['cloth_b'], skirt, -2.5, 0, 0, 5, 5 if mage else 3, 1)
    for s_ in ('l', 'r'):
        m.box(B['thigh_' + s_], WOOD, -1, -0.4, -1, 2, 4, 2)
        m.box(B['thigh_' + s_], JOINT, -1.2, 3.4, -1.2, 2.4, 1.6, 2.4)       # 膝の球の関節
        m.box(B['shin_' + s_], WOOD, -0.8, 0.8, -0.8, 1.6, 4, 1.6)
        m.box(B['foot_' + s_], WOOD_D, -1, -0.07, -2.6, 2, 1, 3.4)
        m.box(B['arm_' + s_], JOINT, -1.3, -1.2, -1.3, 2.6, 2.2, 2.6)        # 肩の球の関節
        m.box(B['arm_' + s_], WOOD, -0.8, 0.6, -0.8, 1.6, 3.6, 1.6)
        m.box(B['forearm_' + s_], JOINT, -1.1, -0.6, -1.1, 2.2, 1.6, 2.2)    # 肘
        m.box(B['forearm_' + s_], WOOD, -0.8, 0.8, -0.8, 1.6, 3.4, 1.6)
        m.box(B['forearm_' + s_], WOOD_D, -1, 4, -1, 2, 1.4, 2)              # 手
    t = B['torso']
    m.box(t, WOOD, -2.5, -3.2, -1.5, 5, 3.4, 3)                              # 腹(木の樽)
    m.box(t, WOOD, -3, -6.6, -2, 6, 4, 4)                                    # 胸
    m.box(t, JOINT, -3.2, -3.6, -2.2, 6.4, 0.8, 4.4)                         # 胴の鉄の帯
    m.box(t, GLOW, -1, -5.6, -2.4, 2, 2, 1)                                  # マナの核(胸の真ん中)
    m.box(t, GLOW, -1, -5.6, 1.4, 2, 2, 1)                                   # 背にも抜ける
    if mage:
        m.box(t, CLOTH, -3.4, -7, -2.3, 6.8, 2, 4.6)                         # 法衣の肩掛け
        m.box(t, CLOTH_D, -3.4, -5, 1.6, 6.8, 6, 1)                          # 背の外套
    else:
        m.box(t, IRON, -3.4, -7, -2.4, 6.8, 2.4, 1)                          # 胸当ての上の縁
        m.box(t, IRON, -3.4, -7, 1.6, 6.8, 2.4, 1)
    # 操り板(頭の上に浮く十字)と、光の糸(頭・両肩へ)。胴の骨に付けるので、歩きの揺れと一緒に動く
    cy = -19.0
    m.box(t, WOOD_D, -5, cy, -0.8, 10, 1, 1.4)
    m.box(t, WOOD_D, -0.7, cy, -4, 1.4, 1, 8)
    m.box(t, GLOW, -0.5, cy - 0.6, -0.5, 1, 0.6, 1)
    for (x, z, y1) in ((-4.4, 0, -7.4), (4.4, 0, -7.4), (0, -3.4, -12.6), (0, 3.4, -12.6)):
        m.box(t, GLOW, x - 0.2, cy + 1, z - 0.2, 0.4, y1 - (cy + 1), 0.4)
    h = B['head']
    m.box(h, WOOD, -3, -6, -3, 6, 6, 6)
    m.box(B['jaw'], WOOD_D, -2.5, 0, -3, 5, 1, 3)                            # 口は下あごが上下する腹話術の人形の形
    if mage:
        m.box(h, CLOTH, -5, -6.8, -5, 10, 1, 10)                             # とんがり帽子(つば → 3 段)
        m.box(h, CLOTH, -3, -9, -3, 6, 2.4, 6)
        m.box(h, CLOTH_D, -2, -11.4, -1.6, 4, 2.6, 4)
        m.box(h, CLOTH, -1, -13.4, -0.2, 2, 2, 2)                            # 先は後ろへずれる
        m.box(h, GLOW, -3.1, -7.6, -3.1, 6.2, 0.8, 6.2)                      # 帽子の帯が光る
    else:
        m.box(h, IRON, -3.5, -7, -3.5, 7, 3, 7)                              # 兜
        m.box(h, IRON, -3.5, -4, -3.6, 7, 1, 1)                              # 眉庇
        m.box(h, IRON, -0.6, -9, -3, 1.2, 2.4, 6)                            # 鶏冠
        m.box(h, IRON, -3.6, -4, -1, 1, 3, 3)                                # 頬当て
        m.box(h, IRON, 2.6, -4, -1, 1, 3, 3)
    d = B['dagger']
    sh = B['shield']
    if mage:
        m.box(d, WOOD_D, -0.5, -0.5, -9, 1, 1, 12)                           # 杖(前へ長く)
        m.box(d, IRON, -1, -1, -10, 2, 2, 1)
        m.box(d, GLOW, -1.5, -1.5, -13, 3, 3, 3)                             # 先の光の玉
        m.box(d, IRON, -0.4, -2.6, -11.9, 0.8, 1, 0.8)                       # 玉を抱える爪
        m.box(d, IRON, -0.4, 1.6, -11.9, 0.8, 1, 0.8)
        m.box(sh, CLOTH_D, 0.6, -0.5, -3, 0.8, 5, 6)                         # 浮かぶ魔導書(表紙)
        m.box(sh, PAGE, 1.4, 0, -2.6, 0.8, 4, 2.4, rot=(0, 0.35, 0))         # 開いた頁
        m.box(sh, PAGE, 1.4, 0, 0.2, 0.8, 4, 2.4, rot=(0, -0.35, 0))
        m.box(sh, GLOW, 2.0, 1.2, -0.5, 0.6, 1.6, 1)                         # 頁の上の印
    else:
        m.box(d, WOOD_D, -0.5, -0.5, -1.5, 1, 1, 3)                          # 剣の柄
        m.box(d, IRON, -1.5, -0.6, -2.4, 3, 1.2, 1)                          # 鍔
        m.box(d, IRON, -0.7, -0.4, -9.4, 1.4, 0.8, 7)                        # 刃
        m.box(d, GLOW, -0.25, -0.5, -8.6, 0.5, 1, 5.6)                       # 刃の樋が光る
        m.box(sh, WOOD_D, 0, -6, -4.5, 1, 12, 9)                             # 大盾(体の半分を隠す)
        m.box(sh, IRON, 0.5, -6.5, -5, 1, 1, 10)                             # 縁
        m.box(sh, IRON, 0.5, 5.5, -5, 1, 1, 10)
        m.box(sh, IRON, 0.5, -5.5, -5, 1, 11, 1)
        m.box(sh, IRON, 0.5, -5.5, 4, 1, 11, 1)
        m.box(sh, GLOW, 1.0, -3, -0.6, 0.6, 6, 1.2)                          # 盾の印(十字)
        m.box(sh, GLOW, 1.0, -1.2, -2.4, 0.6, 1.2, 4.8)
    decals = [(GLOW, h, -2.2, -3.6, -3.2, 1.4, 1.2, 0.4), (GLOW, h, 0.8, -3.6, -3.2, 1.4, 1.2, 0.4),     # 目
              (WOOD_D, h, -3, -1.2, -3.1, 6, 0.4, 0.4)]                                                    # あごの切れ目
    return m, mats, hy, decals


def puppet_guard():
    return _puppet(False)


def puppet_mage():
    return _puppet(True)


WARLORD_K = 1.45
BISON_K = 1.35


def warlord_base():
    """ゴブリンの戦頭(リーフェの精鋭。ゴブリンの尾根と地下砦)。ゴブリンと同じ骨で、元の大きさのまま作り、WARLORD_K 倍にする。
    ファンタジーの姿: 鉄くずの腕はさらに大きな塊になって肩まで覆い、大きな盾は拾った鉄板を釘で継いだ壁。胸当てと兜も鉄くず。
    兜の角は錆びた刃の切れ端。歪んだ願いの印として、盾の真ん中と兜の目の隙間が赤く光る。
    借りた考え(形・名前は写さない): モンスターハンターの群れの長は体が大きく、群れと同じ形のまま武器が重くなる → ゴブリンの骨と動きのまま、
    盾を体の半分を隠す大きさにして、正面からは崩せない重装だと一目で分かるようにする(背中が弱点)。"""
    m, mats, hy, decals = goblin()
    B = _bones(m)
    PLATE, PLATE_D, RED, HORN = 30, 31, 32, 33
    mats.update({PLATE: ('metal', (120, 96, 80)), PLATE_D: ('metal', (84, 72, 66)), RED: ('glow', (255, 70, 50)), HORN: ('metal', (150, 116, 90))})
    t = B['torso']
    m.box(t, PLATE, -3.5, -6.8, -2.5, 7, 4.5, 5)                               # 胸当て
    m.box(t, PLATE_D, -4.5, -7.5, -2, 2, 2, 4)
    m.box(t, PLATE_D, 2.5, -7.5, -2, 2, 2, 4)
    h = B['head']
    m.box(h, PLATE, -3.5, -6.6, -4, 7, 3, 7)                                   # 兜
    m.box(h, RED, -2.5, -4.2, -4.1, 5, 0.6, 0.4)                               # 兜の目の隙間の赤い光
    for sx in (-1, 1):
        m.box(h, HORN, -0.5, -4, -0.5, 1, 4, 1, off=(sx * 3, -6, 0), rot=(0.2, 0, -sx * 0.5))
    a = B['arm_l']
    m.box(a, PLATE_D, -2, -2, -2, 4, 4, 4)                                     # 鉄くずの肩
    sh = B['shield']
    _strip(sh)
    m.box(sh, PLATE_D, 0, -6, -5, 1, 12, 10)                                   # 鉄板を継いだ大盾
    m.box(sh, PLATE, 0.6, -5, -4, 1, 4, 8)
    m.box(sh, PLATE, 0.6, 0, -4.5, 1, 5, 9)
    m.box(sh, RED, 1.2, -1.5, -1.5, 0.6, 3, 3)
    for (y, z) in ((-5.5, -4.5), (-5.5, 4), (5, -4.5), (5, 4), (-0.5, -4.5), (-0.5, 4)):
        m.box(sh, PLATE_D, 1.0, y, z, 1, 1, 1)
    d = B['dagger']
    _strip(d)
    m.box(d, PLATE_D, -0.5, -0.5, -1, 1, 1, 2)
    m.box(d, PLATE, -1, -0.5, -8, 2, 1, 7)                                     # 鉈のような幅広の刃
    return m, mats, hy, decals


def goblin_warlord():
    return scale_model(warlord_base(), WARLORD_K)


# 大きくした精鋭も、滑りの上限を同じ倍率にする(元の敵の滑りの検査を通った動きを拡大している)
BOSS_SCALE['goblin_warlord'] = WARLORD_K
BOSS_SCALE['crystal_bison'] = BISON_K


def bison_base():
    """結晶角の野牛(リーフェの精鋭。石切り場の荒れ野と湖畔)。角猪の骨(四つ足・前が重い)のまま、野牛の体に作り直し、BISON_K 倍にする。
    実物のバイソン: 肩の大きなこぶ(背骨の長い突起に付いた首の筋)・頭は低く大きい・前半身の長い毛(肩から前脚と顎の下)・後ろ半身は短い毛で細い・
    角は短く横から上へ曲がる。頭を低く下げて突進し、前足で地面を掻いてから走る。群れの雄は頭どうしをぶつけ合う。
    ファンタジーの姿(コンセプト「石切り場の石英を食べて育った角」): 角は石英の大きな結晶の群れに置き換わり(光る芯)、こぶの上から
    結晶の柱が背骨に沿って何本も突き出す(遠目でも分かる高さ)。前半身の毛には砕けた石の粉が絡んで灰色。
    借りた考え(形・名前は写さない): モンスターハンターの牙獣の突進は、前足で地面を掻く溜めが見えてからまっすぐ来る → 溜めを長めにして、
    結晶の角を正面から一番明るく見せる(突進の向きが分かる)。"""
    m, mats, hy, decals = boar()
    B = _bones(m)
    FUR, FUR_D, Q, QC, HOOF2 = 40, 41, 42, 43, 44
    mats.update({FUR: ('fur', (92, 70, 54)), FUR_D: ('fur', (128, 120, 112)), Q: ('stone', (228, 222, 238)), QC: ('glow', (240, 206, 255)),
                 HOOF2: ('flat', (40, 34, 30))})
    ch = B['chest']
    m.box(ch, FUR_D, -5.5, -8.5, -9, 11, 5, 8)                                 # 肩のこぶ(前の長い毛)
    m.box(ch, FUR_D, -5.5, 3, -10, 11, 4, 4)                                   # 胸の下の長い毛
    for (z, h) in ((-8, 7), (-5.5, 9), (-3, 7), (-0.5, 5)):
        m.box(ch, Q, -1, -h, -1, 2, h, 2, off=(0, -8.0, z), rot=(rad(-15), 0, 0))
        m.box(ch, QC, -0.5, -h - 2, -0.5, 1, 2, 1, off=(0, -8.0, z), rot=(rad(-15), 0, 0))
    for sx in (-1, 1):
        m.box(ch, Q, -1, -5, -1, 2, 5, 2, off=(sx * 3.5, -7.5, -6), rot=(rad(-10), 0, -sx * 0.4))
    hd = B['head']
    m.box(hd, FUR_D, -3.5, -3.5, -5, 7, 3, 4)                                  # 額の毛
    m.box(hd, FUR_D, -2, 2.5, -7, 4, 3, 3)                                     # 顎の下の毛
    for sx in (-1, 1):                                                           # 結晶の角(横から上へ)
        m.box(hd, Q, -1, -1, -1, 4, 2, 2, off=(sx * 3.5, -2.5, -2.5), rot=(0, 0, -sx * 0.2) if sx > 0 else (0, math.pi, 0.2))
        m.box(hd, Q, -1, -5, -1, 2, 5, 2, off=(sx * 6.5, -3.0, -2.5), rot=(0, 0, -sx * 0.35))
        m.box(hd, QC, -0.5, -8, -0.5, 1, 3, 1, off=(sx * 6.5, -3.0, -2.5), rot=(0, 0, -sx * 0.35))
    return m, mats, hy, decals


def crystal_bison():
    return scale_model(bison_base(), BISON_K)


GOBLIN_CHIEF_K = 1.6


def goblin_chief_base():
    """ゴブリンの首領(リーフェのダンジョン「ゴブリンの地下砦」の主。Lv7)。ゴブリンと同じ骨(腰と膝を曲げた類人猿の二足)のまま、元の大きさで作り、GOBLIN_CHIEF_K 倍にする。
    実物の群れの長(チンパンジーの群れの第一位の雄): 体は群れの誰より大きく、肩と腕が太い。毛を逆立て、枝を引きずって走り、地面を叩いて威嚇する
    (ディスプレイ)。物を投げ、跳びかかる。仲間を声で呼び集める。
    借りた考え(形・名前は写さない): モンスターハンターの牙獣種の類人猿のボスは、腕の叩きつけ・跳んでからの倒れ込み・物を投げる・威嚇の動きで隙を見せる。
    鳥竜種の群れの長は、吠えて子分を呼び、子分と一緒に囲む → 跳びかかり・投げ・呼び声を技にし、大技の後に倒れ込んだ隙を作る。
    ファンタジーの姿(コンセプト「風穴の欠片を盗み、願いを食わせて大きくなった略奪者の王」): 胸に風穴の結晶の欠片が埋まり、そこから淡い青の結晶が
    体を食い破って生える(背と右肩の大きな結晶の柱・胸から首への光る筋)。左の前腕は結晶そのものに置き換わり、指の代わりに結晶の爪。
    右手は鉄くずを継いだ大鉈。頭には鉄くずと結晶の冠。背には牧場の町から奪った若草色の旗を外套にしている(物語の役目: 牧場の町を襲った首領)。
    攻略の答え: 胸の結晶が弱点。崩れ・ダウン・跳びかかり・突進・暴風の後の隙に、正面から 2 倍。"""
    m, mats, hy, decals = goblin()
    B = _bones(m)
    SCRAP, SCRAP_D, CRY, CORE, BANNER, BANNER_D, GOLD, TUSK = 50, 51, 52, 53, 54, 55, 56, 57
    mats.update({SCRAP: ('metal', (128, 92, 70)), SCRAP_D: ('metal', (86, 74, 70)), CRY: ('stone', (170, 222, 236)), CORE: ('glow', (200, 246, 255)),
                 BANNER: ('cloth', (196, 160, 88)), BANNER_D: ('cloth', (110, 150, 80)), GOLD: ('metal', (210, 170, 70)), TUSK: ('bone', (236, 228, 204))})
    SKIN = 0                                                                   # goblin() の肌
    t = B['torso']
    m.box(t, SKIN, -3.5, -7.4, -2.5, 7, 5, 5)                          # 太い胸と肩(群れの長の厚い上半身)
    m.box(t, SCRAP, -3.8, -6.6, -2.8, 3, 4, 1)                                  # 鉄くずの胸当て(左半分。右は結晶が破った)
    m.box(t, CRY, -0.5, -6.8, -3.2, 3, 3, 1.4)                                  # 胸の結晶の欠片
    m.box(t, CORE, 0.3, -6.0, -3.6, 1.5, 1.5, 0.6)
    for (x, y, z, h, rx, rz) in ((2.0, -7.5, 1.6, 7, -0.5, -0.35), (0.0, -7.8, 2.2, 9, -0.6, 0.05), (-2.2, -7.0, 2.0, 5, -0.5, 0.4),
                                  (3.4, -7.0, 0.0, 6, -0.1, -0.9), (1.0, -4.5, 2.4, 4, -1.0, -0.2)):
        m.box(t, CRY, -1, -h, -1, 2, h, 2, off=(x, y, z), rot=(rx, 0, rz))          # 体を食い破って生える結晶の柱
        m.box(t, CORE, -0.5, -h - 1.2, -0.5, 1, 1.4, 1, off=(x, y, z), rot=(rx, 0, rz))
    cb = B['cloth_b']
    _strip(cb)
    m.box(cb, BANNER, -3, 0, 0.6, 6, 7, 1)                                       # 奪った旗の外套(麦色の地に若草色の帯。裾は裂ける)
    m.box(cb, BANNER_D, -3, 2, 0.7, 6, 1, 1)
    m.box(cb, BANNER, -3, 7, 0.6, 2, 1.5, 1)
    m.box(cb, BANNER, 1, 7, 0.6, 2, 2, 1)
    m.box(cb, GOLD, -1, 4, 1.4, 2, 2, 0.4)                                       # 旗の紋(麦の穂の金具)
    h = B['head']
    m.box(h, SCRAP_D, -3.5, -7.0, -3.5, 7, 1.5, 7)                               # 鉄くずの冠の輪
    for (x, z, hh, mat) in ((-3, -3, 3, SCRAP), (0, -3.5, 4, CRY), (3, -3, 3, SCRAP), (-3.2, 1, 2, SCRAP), (3.2, 1, 2, SCRAP), (0, 3, 3, CRY)):
        m.box(h, mat, -0.5, -hh, -0.5, 1, hh, 1, off=(x, -7.0, z))
    m.box(h, CORE, -0.4, -11.6, -3.9, 0.8, 0.8, 0.8)
    j = B['jaw']
    for sx in (-1, 1):
        m.box(j, TUSK, -0.5, -2.5, -0.5, 1, 3, 1, off=(sx * 2.0, 0, -2.6), rot=(0.2, 0, -sx * 0.15))   # 下の牙(大きく上へ)
    for s in ('l', 'r'):
        m.box(B['arm_' + s], SKIN, -1.5, -0.8, -1.5, 3, 4, 3)                # 太い腕
    m.box(B['arm_r'], SCRAP, -2, -1.6, -2, 4, 2.5, 4)                            # 右の肩当て
    fl = B['forearm_l']
    _strip(fl)
    m.box(fl, CRY, -1.5, -0.2, -1.5, 3, 6, 3)                                    # 結晶に置き換わった左の前腕
    m.box(fl, CORE, -0.6, 1, -1.7, 1.2, 4, 0.4)
    m.box(fl, CRY, -2.2, 1.5, -0.5, 1, 3, 1, rot=(0, 0, 0.5))
    sh = B['shield']
    _strip(sh)
    for (z, a) in ((-1.2, 0.3), (0, 0.0), (1.2, -0.3)):
        m.box(sh, CRY, -2.4, 2.2, -0.5, 1, 4, 1, off=(0, 0, z), rot=(0.2, a, 0))  # 結晶の爪(指の代わり)
        m.box(sh, CORE, -2.4, 5.4, -0.5, 1, 1, 1, off=(0, 0, z), rot=(0.2, a, 0))
    d = B['dagger']
    _strip(d)
    m.box(d, SCRAP_D, -0.5, -0.5, -1.5, 1, 1, 3)                                 # 柄
    m.box(d, SCRAP, -0.5, -1.0, -14, 1, 3.5, 12.5)                               # 鉄くずを継いだ大鉈の刃
    m.box(d, SCRAP_D, -0.6, -1.4, -13, 1.2, 1, 4)
    m.box(d, SCRAP_D, -0.6, 1.8, -8, 1.2, 1, 3)
    m.box(d, CRY, -0.4, -1.8, -14.5, 0.8, 2, 2)                                  # 刃の先に食い込んだ結晶
    decals = decals + [(CORE, t, 0.8, -4.6, -2.7, 0.6, 3.2, 0.4), (CORE, t, -0.4, -5.2, -2.7, 1.2, 0.6, 0.4),   # 胸から首へ光る筋
                       (CORE, fl, 1.3, 2, -0.6, 0.4, 3, 1.2)]
    return m, mats, hy, decals


def goblin_chief():
    return scale_model(goblin_chief_base(), GOBLIN_CHIEF_K)


BOSS_SCALE['goblin_chief'] = GOBLIN_CHIEF_K * BOSS_GROW


def goblin_chief_anims():
    """首領の動き。歩き・走り・反応はゴブリンの物(同じ骨)を使い、技は両手の大鉈と結晶の腕で作る(keyed: 静止の姿に溜めと発動の差分を重ねる)。"""
    mob = 'goblin_chief'
    a, gaits, checks, pts = goblin_anims('goblin', goblin_chief_base)
    for k in ('slash', 'throw', 'guard', 'hop'): a.pop(k)
    rest = mix(pose_at(a['idle'], 0.0), P(arm_r=(-30, 0, 0), forearm_r=(-30, 0, 0), dagger=(40, 0, 0), arm_l=(-20, 0, -10)), 1.0)   # 大鉈を前に下げて構える
    a['idle'] = sample(2.4, lambda t: mix(rest, P(torso=(3 * S(t, 2.4), 0, 0), head=(0, 6 * S(t, 2.4, ph=0.25), 0), jaw=(4 + 4 * S(t, 1.2), 0, 0)), 1.0))
    over = P(torso=(-14, 0, 0), arm_r=(-170, 0, -10), forearm_r=(-20, 0, 0), arm_l=(-160, 0, 10), dagger=(-10, 0, 0), head=(-12, 0, 0), jaw=(20, 0, 0))
    a['cleave'] = keyed(mob, 'cleave', rest, over,
                        P(torso=(32, 0, 0), arm_r=(-40, 0, 0), arm_l=(-50, 0, 0), dagger=(50, 0, 0), body_p=(0, -1.5, -1.5)), hit=0.35)
    a['spin'] = keyed(mob, 'spin', rest, P(torso=(6, -60, 0), body=(0, -30, 0), arm_r=(-90, 0, -70), dagger=(20, 0, 0), arm_l=(-30, 0, 40)),
                      P(torso=(10, 70, 0), body=(0, 40, 0), arm_r=(-90, 0, -20), dagger=(30, 0, 0), arm_l=(-40, 0, -20), body_p=(0, -1.0, 0)), hit=0.5)
    a['leap'] = keyed(mob, 'leap', rest, P(torso=(28, 0, 0), arm_r=(40, 0, -10), arm_l=(40, 0, 10), body_p=(0, -2.5, 1), head=(-20, 0, 0)),
                      P(torso=(46, 0, 0), arm_r=(-30, 0, 0), arm_l=(-30, 0, 0), dagger=(60, 0, 0), body_p=(0, -2.0, -2.0), jaw=(30, 0, 0)), hit=0.4)
    a['scrap'] = keyed(mob, 'scrap', rest, P(torso=(-16, -30, 0), arm_l=(-175, 0, 0), forearm_l=(-30, 0, 0), head=(-10, 0, 0)),
                       P(torso=(20, 20, 0), arm_l=(-30, 0, 0), forearm_l=(0, 0, 0)), hit=0.15,
                       shake=lambda t: P(arm_l=(-60 * max(0.0, S(t, 0.4)), 0, 0)) if phase(t, mob, 'scrap')[0] == 'act' else P())
    a['call'] = keyed(mob, 'call', rest, P(torso=(-22, 0, 0), arm_r=(-150, 0, -30), arm_l=(-150, 0, 30), head=(-34, 0, 0), jaw=(35, 0, 0)),
                      P(torso=(-22, 0, 0), arm_r=(-150, 0, -30), arm_l=(-150, 0, 30), head=(-34, 0, 0), jaw=(40, 0, 0)),
                      shake=lambda t: P(arm_r=(20 * S(t, 0.3), 0, 0), arm_l=(-20 * S(t, 0.3), 0, 0), torso=(4 * S(t, 0.3), 0, 0)))
    a['rush'] = keyed(mob, 'rush', rest, P(torso=(36, 0, 0), arm_l=(-70, 0, -20), arm_r=(10, 0, 0), body_p=(0, -1.6, 1), head=(-30, 0, 0)),
                      P(torso=(42, 0, 0), arm_l=(-80, 0, -10), arm_r=(20, 0, 0), body_p=(0, -1.2, -1.2), head=(-34, 0, 0), jaw=(25, 0, 0)), hit=0.1)

    def quake_shake(t):
        ph, k = phase(t, mob, 'quake')
        if ph != 'act': return P()
        kk = (k * 3) % 1.0
        down = sm(min(1.0, kk / 0.3)) - sm(max(0.0, (kk - 0.55) / 0.45))
        return P(torso=(50 * down - 10, 0, 0), arm_r=(130 * down, 0, 0), arm_l=(120 * down, 0, 0), body_p=(0, -1.5 * down, -1.0 * down))
    a['quake'] = keyed(mob, 'quake', rest, over, over, hit=0.0, shake=quake_shake)
    a['burst'] = keyed(mob, 'burst', rest, P(torso=(18, 0, 0), arm_r=(-20, 0, -10), arm_l=(-30, 0, 20), head=(20, 0, 0), body_p=(0, -1.5, 0)),
                       P(torso=(-24, 0, 0), arm_r=(-100, 0, -90), arm_l=(-100, 0, 90), head=(-30, 0, 0), jaw=(40, 0, 0)), hit=0.3,
                       shake=lambda t: P(torso=(0, 0, 3 * S(t, 0.12))) if phase(t, mob, 'burst')[0] == 'wind' else P())
    a['roar'] = keyed(mob, 'roar', rest, P(), P(torso=(-16, 0, 0), arm_r=(-60, 0, -50), arm_l=(-60, 0, 50), head=(-26, 0, 0), jaw=(40, 0, 0)), hit=0.25,
                      shake=lambda t: P(torso=(0, 0, 3 * S(t, 0.15))))
    return scale_anims((a, gaits, checks, pts), GOBLIN_CHIEF_K)



# ================================================================== リーフェ P4 のボス祭壇の主 3(依頼者の決定 2026-11-14 案 A)
WOLF_LORD_K, BOAR_LORD_K, SLIME_LORD_K = 2.0, 2.2, 2.6


def _thicken(m, decals, part, dx, dy=0, dz=0):
    """部位の箱を幅広く(骨の長さ = 歩幅は変えない)。苔狼の王と同じやり方。"""
    holders = [q for q in part.children if q.name[0] == 'p' and q.name[1:].isdigit() and q.cubes]
    for q in holders: q.cubes = [(mat, x - dx / 2, y, z - dz / 2, w + dx, h + dy, d + dz) for (mat, x, y, z, w, h, d) in q.cubes]


def wolf_lord_base():
    """平原狼の主(西の岩丘の祭壇。元の大きさ)。平原狼(刃の草の鬣・風の渦の尾)を群れの長の体に作り直す。
    実物の狼の群れの長: 体が大きく首と肩の毛が厚い。遠吠えで群れを集め、群れで獲物を囲む。長い距離を速歩で走り、最後に跳びかかる。
    借りた考え(形・名前は写さない): モンスターハンターの牙竜種(狼に似た竜)は、前脚の叩きつけ・跳び退き・回転する尾・力を溜めて
    体の周りの層をまとう(第二形態)動きで、間合いと溜めが見える → 尾の渦を体の半分ほどの大きさにし、溜めの間に渦の刃を放つ技にする。
    ファンタジーの姿(コンセプト「風穴の風に呼ばれて平原の群れを率いる主」): 鬣の刃の草は背丈ほどの風の刃に育ち、根元から淡く光る。
    尾は丸ごと風の渦に置き換わり、渦の輪が尾の周りを三重に巻く。額から後ろへ二本の風の角(光る刃)。肩の毛は麦の穂の色。"""
    m, mats, hy, decals = wolf()
    B = _bones(m)
    MANE, GLOW, GLOW2, WHEAT = 20, 21, 22, 23
    mats.update({MANE: ('moss', (126, 176, 70)), GLOW: ('glow', (200, 250, 236)), GLOW2: ('glow', (130, 220, 228)), WHEAT: ('fur', (206, 178, 104))})
    for n in ('chest', 'loin', 'neck', 'head'): _thicken(m, decals, B[n], 2, 1 if n in ('chest', 'neck') else 0)
    for (bone, z0, n, hgt) in ((B['neck'], -4.5, 3, 7), (B['chest'], -7.5, 5, 9), (B['loin'], 1.5, 3, 6)):
        for i in range(n):
            for sx in (-1, 1):
                off = (sx * 1.2, -2.6, z0 + i * 2.0)
                m.box(bone, MANE, -0.5, -hgt, -0.5, 1, hgt, 1.6, off=off, rot=(rad(-50), 0, sx * rad(18)))      # 背丈ほどの風の刃
                m.box(bone, GLOW, -0.4, -hgt - 2.2, -0.4, 0.8, 2.2, 1.2, off=off, rot=(rad(-50), 0, sx * rad(18)))
    m.box(B['chest'], WHEAT, -4, -4, -8, 8, 3, 7)                                    # 肩の麦色の厚い毛
    m.box(B['neck'], WHEAT, -3.5, 1, -4, 7, 2, 5)
    for sx in (-1, 1):
        m.box(B['head'], GLOW2, -0.5, -0.5, 0, 1, 1, 6, off=(sx * 2.0, -3.6, -1), rot=(rad(25), sx * rad(15), 0))   # 風の角
    for (bone, r, ln) in ((B['tail1'], 2.6, 4), (B['tail2'], 3.4, 5), (B['tail3'], 4.0, 5)):
        for k in range(8):
            a = k * math.pi / 4
            m.box(bone, GLOW if k % 2 == 0 else GLOW2, -0.5, -0.5, 0, 1, 1, ln * 0.7,
                  off=(r * math.cos(a), r * math.sin(a), ln * (k / 8.0) * 0.5), rot=(0, 0, a + rad(35)))
    decals += [(GLOW, B['head'], -2.5, -1.6, -4.3, 1, 1, 0.4), (GLOW, B['head'], 1.5, -1.6, -4.3, 1, 1, 0.4)]
    return m, mats, hy, decals


def wolf_lord():
    return scale_model(wolf_lord_base(), WOLF_LORD_K)


BOSS_SCALE['plains_wolf_lord'] = WOLF_LORD_K * BOSS_GROW


def wolf_lord_anims():
    mob = 'plains_wolf_lord'
    a, gaits, checks, pts = wolf_anims(mob, wolf_lord_base)
    rest = pose_at(a['idle'], 0.0)
    a['claw'] = keyed(mob, 'claw', rest, P(chest=(0, -18, 0), neck=(0, -20, 0), arm_fl=(-70, 0, -10), forearm_fl=(40, 0, 0), jaw=(20, 0, 0)),
                      P(chest=(0, 22, 0), neck=(0, 26, 0), arm_fl=(-20, 0, 30), forearm_fl=(10, 0, 0), jaw=(30, 0, 0)), hit=0.4)
    a['rush'] = keyed(mob, 'rush', rest, P(chest=(8, 0, 0), neck=(18, 0, 0), ear_l=(-30, 0, 0), ear_r=(-30, 0, 0), tail1=(-10, 0, 0)),
                      P(chest=(-6, 0, 0), neck=(-10, 0, 0), jaw=(40, 0, 0), ear_l=(-40, 0, 0), ear_r=(-40, 0, 0), tail1=(40, 0, 0)),
                      shake=lambda t: P(arm_fl=(30 * S(t, 0.25), 0, 0), arm_fr=(-30 * S(t, 0.25), 0, 0), thigh_hl=(-25 * S(t, 0.25), 0, 0), thigh_hr=(25 * S(t, 0.25), 0, 0)))
    a['tail'] = keyed(mob, 'tail', rest, P(loin=(0, -16, 0), tail1=(10, -40, 0), tail2=(0, -20, 0), neck=(0, 25, 0)),
                      P(loin=(0, 28, 0), tail1=(-10, 70, 0), tail2=(0, 30, 0), neck=(0, -10, 0)), hit=0.3)
    # 風の刃: 身を沈めて尾を高く掲げ、頭を振り上げて前へ放つ
    a['gale'] = keyed(mob, 'gale', rest, P(chest=(10, 0, 0), neck=(20, 0, 0), tail1=(-50, 0, 0), tail2=(-20, 0, 0), body_p=(0, -1.2, 0)),
                      P(chest=(-12, 0, 0), neck=(-30, 0, 0), head=(-10, 0, 0), jaw=(35, 0, 0), tail1=(30, 0, 0)), hit=0.2)
    # 旋風: 尾の渦を回しながら身を伏せて溜め、跳ね起きて体の周りへ解き放つ
    a['cyclone'] = keyed(mob, 'cyclone', rest, P(chest=(14, 0, 0), neck=(30, 0, 0), body_p=(0, -2.0, 0), tail1=(-30, 0, 0)),
                         P(chest=(-16, 0, 0), neck=(-36, 0, 0), jaw=(40, 0, 0), ear_l=(-40, 0, 0), ear_r=(-40, 0, 0), tail1=(-20, 0, 0)), hit=0.25,
                         shake=lambda t: P(tail1=(0, 50 * S(t, 0.3), 0), tail2=(0, 40 * S(t, 0.3, ph=0.2), 0)))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(chest=(-8, 0, 0), neck=(-24, 0, 0), head=(-14, 0, 0), jaw=(38, 0, 0), ear_l=(-40, 0, 0), ear_r=(-40, 0, 0)),
                      hit=0.25, shake=lambda t: P(head=(0, 0, 3 * S(t, 0.12))))
    return scale_anims((a, gaits, checks, pts), WOLF_LORD_K)


def boar_lord_base():
    """角猪の主(東の林の祭壇。元の大きさ)。角猪(石英の角と牙・背の苔と小石)を、背に苔むした小山を背負う大猪に作り直す。
    実物の猪の大きな雄: 肩が盛り上がり、牙は上へ反って長い。泥浴びと牙研ぎで木の皮を剥ぐ。向きを変えて何度も突っ込む。
    借りた考え(形・名前は写さない): モンスターハンターの猪の群れの長は、突進のあと振り向いてまた突っ込む。土を被った獣竜は、
    頭の叩きつけと体の土を振り落として周りを打つ → 連続の突進と、背の小山の岩を振り落とす技にする。
    ファンタジーの姿(コンセプト「林の土と石英を背負って育った主」): 背中の毛が苔と土の小山に置き換わり、小山の上に石英の結晶の群れと
    小さな木(葉の塊)が生える。牙は大きな石英の結晶で根元から光る。額の角は三本の結晶の冠。"""
    m, mats, hy, decals = boar()
    B = _bones(m)
    MOSS, SOIL, QZ, QC, LEAF, BARK, ROCK = 30, 31, 32, 33, 34, 35, 36
    mats.update({MOSS: ('moss', (88, 130, 56)), SOIL: ('stone', (110, 88, 64)), QZ: ('stone', (232, 226, 240)), QC: ('glow', (246, 214, 255)),
                 LEAF: ('moss', (70, 120, 50)), BARK: ('wood', (96, 72, 48)), ROCK: ('stone', (128, 128, 130))})
    ch, lo = B['chest'], B['loin']
    m.box(ch, SOIL, -5, -9, -8, 10, 5, 10)                                     # 背の小山(土)
    m.box(ch, MOSS, -5.5, -10, -7.5, 11, 2, 9)
    m.box(lo, SOIL, -4.5, -7, -1, 9, 4, 8)
    m.box(lo, MOSS, -5, -8, -0.5, 10, 2, 7)
    for (x, z, h_, b_) in ((-2.5, -6, 6, ch), (2, -3, 8, ch), (0, -1, 5, ch), (-2, 3, 5, lo), (2.5, 5, 4, lo)):
        m.box(b_, QZ, -1, -h_, -1, 2, h_, 2, off=(x, -9.5 if b_ is ch else -7.5, z), rot=(rad(-10), 0, rad(8) * (1 if x > 0 else -1)))
        m.box(b_, QC, -0.5, -h_ - 1.5, -0.5, 1, 1.5, 1, off=(x, -9.5 if b_ is ch else -7.5, z), rot=(rad(-10), 0, rad(8) * (1 if x > 0 else -1)))
    m.box(ch, BARK, -0.5, -15, -5.5, 1.5, 6, 1.5)                               # 小山の上の小さな木
    m.box(ch, LEAF, -3, -19, -8, 6, 4, 6)
    m.box(ch, ROCK, 3, -11, -7, 3, 2, 3)
    m.box(lo, ROCK, -4, -9, 2, 3, 2, 3)
    hd = B['head']
    for sx in (-1, 1):                                                            # 石英の大牙(上へ反る)
        m.box(hd, QZ, -1, -5, -1, 2, 5, 2, off=(sx * 3.0, 1.5, -6), rot=(rad(-20), 0, -sx * rad(15)))
        m.box(hd, QC, -0.5, -7, -0.5, 1, 2, 1, off=(sx * 3.0, 1.5, -6), rot=(rad(-20), 0, -sx * rad(15)))
    for (x, a_) in ((-1.5, 0.35), (0, 0), (1.5, -0.35)):
        m.box(hd, QZ, -0.5, -4, -0.5, 1, 4, 1, off=(x, -3.0, -2), rot=(rad(-30), 0, a_))   # 額の結晶の冠
    return m, mats, hy, decals


def boar_lord():
    return scale_model(boar_lord_base(), BOAR_LORD_K)


BOSS_SCALE['horned_boar_lord'] = BOAR_LORD_K * BOSS_GROW


def boar_lord_anims():
    mob = 'horned_boar_lord'
    a, gaits, checks, pts = boar_anims(mob, boar_lord_base)
    rest = pose_at(a['idle'], 0.0)
    a['sweep'] = keyed(mob, 'sweep', rest, P(chest=(0, -20, 0), neck=(10, -25, 0), head=(10, 0, 0)),
                       P(chest=(0, 22, 0), neck=(-10, 30, 0), head=(-15, 0, 0), jaw=(20, 0, 0)), hit=0.4)
    a['stomp'] = keyed(mob, 'stomp', rest, P(chest=(-18, 0, 0), arm_fl=(-50, 0, 0), arm_fr=(-50, 0, 0), neck=(-14, 0, 0), body_p=(0, 1.0, 0)),
                       P(chest=(10, 0, 0), arm_fl=(10, 0, 0), arm_fr=(10, 0, 0), neck=(20, 0, 0), body_p=(0, -1.5, 0)), hit=0.25)
    # 地割れ: 頭を地面に叩きつけ、前へ結晶を走らせる
    a['uproot'] = keyed(mob, 'uproot', rest, P(chest=(-10, 0, 0), neck=(-30, 0, 0), head=(-20, 0, 0)),
                        P(chest=(12, 0, 0), neck=(40, 0, 0), head=(20, 0, 0), body_p=(0, -1.2, 0)), hit=0.15)
    a['rampage'] = keyed(mob, 'rampage', rest, P(chest=(8, 0, 0), neck=(26, 0, 0), arm_fl=(-30, 0, 0)),
                         P(chest=(4, 0, 0), neck=(30, 0, 0), jaw=(20, 0, 0)),
                         shake=lambda t: P(arm_fl=(35 * S(t, 0.22), 0, 0), arm_fr=(-35 * S(t, 0.22), 0, 0), thigh_hl=(-30 * S(t, 0.22), 0, 0), thigh_hr=(30 * S(t, 0.22), 0, 0)))
    # 岩の振り落とし: 体を左右に大きく揺すって背の小山の岩を飛ばす
    a['boulders'] = keyed(mob, 'boulders', rest, P(chest=(-6, 0, 0), body_p=(0, -1.0, 0)), P(chest=(-4, 0, 0)), hit=0.1,
                          shake=lambda t: P(body=(0, 0, 14 * S(t, 0.3)), neck=(0, 20 * S(t, 0.3, ph=0.15), 0)))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(chest=(-10, 0, 0), neck=(-30, 0, 0), head=(-20, 0, 0), jaw=(35, 0, 0)), hit=0.25,
                      shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12))))
    return scale_anims((a, gaits, checks, pts), BOAR_LORD_K)


def slime_lord_base():
    """草原スライムの主(南西の池の祭壇。元の大きさ)。草原スライム(陽の結晶の核・頭の白い花)を大きくした主。
    実物の粘菌(変形菌)の大きな群れ: 栄養を求めて網のように広がり、日の当たる所へ集まって子実体を立てる。体は分かれても、また一つにまとまる。
    借りた考え(形・名前は写さない): モンスターハンターのゴム質の皮の鳥竜は、頭の冠を光らせて目をくらませ、毒の塊を吐き、死んだふりで隙を作る
    → 核の閃光(溜めの長い大技)、粘液の塊を遠くへ吐く技、体を分けて子を出す技にする。
    ファンタジーの姿(コンセプト「陽だまりと平原の花を溶かし込んで育った主」): 核は体の半分ほどの陽の結晶の塊になり、上と横へ大きく突き破る。
    頭には花の冠(白と黄の大きな花が輪になって咲く)、体の縁から麦の穂が飛び出し、小さな子スライムが体に貼り付く。"""
    m, mats, hy, decals = slime()
    B = _bones(m)
    SUN, SUN2, PETAL, PETAL2, PISTIL, STEM, WHEAT, KID = 40, 41, 42, 43, 44, 45, 46, 47
    mats.update({SUN: ('glow', (255, 214, 92)), SUN2: ('glow', (255, 168, 60)), PETAL: ('cloth', (246, 240, 236)), PETAL2: ('cloth', (250, 214, 90)),
                 PISTIL: ('glow', (255, 220, 70)), STEM: ('moss', (70, 130, 50)), WHEAT: ('fur', (214, 184, 98)), KID: ('gel', (124, 204, 108))})
    c = B['core']
    m.box(c, SUN, -3, -9, -2, 6, 5, 4)                                      # 上へ突き破る大きな結晶
    m.box(c, SUN2, -1, -12, -1, 2, 3, 2)
    m.box(c, SUN, 4, -4, -3, 4, 4, 4, rot=(0, 0, rad(-25)))
    m.box(c, SUN2, -8, -3, 1, 4, 3, 3, rot=(0, 0, rad(25)))
    t = B['top']
    for k in range(8):                                                       # 花の冠
        a = k * 2 * math.pi / 8
        x, z = 4.2 * math.cos(a), 4.2 * math.sin(a)
        m.box(t, STEM, -0.5, -3, -0.5, 1, 3, 1, off=(x, -2, z))
        m.box(t, PETAL if k % 2 == 0 else PETAL2, -1.5, -0.5, -1.5, 3, 1, 3, off=(x, -5.2, z), rot=(0, a, 0))
        m.box(t, PISTIL, -0.5, -1, -0.5, 1, 1, 1, off=(x, -5.6, z))
    b = B['body']
    for (x, z, a) in ((-6.5, -2, 0.5), (6.5, 1, -0.5), (-3, 6.5, 0.3), (3, -6.5, -0.3), (5, 5, -0.6)):
        m.box(b, WHEAT, -0.5, -5, -0.5, 1, 5, 1, off=(x, -2, z), rot=(rad(20) * (1 if z > 0 else -1), 0, a))   # 縁から飛び出す麦の穂
        m.box(b, WHEAT, -1, -7, -1, 2, 2.5, 2, off=(x, -2, z), rot=(rad(20) * (1 if z > 0 else -1), 0, a))
    for (x, y, z) in ((-6, -3, 3), (5.5, -6, -3)):
        m.box(B['mid'], KID, -1.5, -1.5, -1.5, 3, 3, 3, off=(x, y, z))       # 貼り付いた子スライム
    return m, mats, hy, decals


def slime_lord():
    return scale_model(slime_lord_base(), SLIME_LORD_K)


BOSS_SCALE['meadow_slime_lord'] = SLIME_LORD_K * BOSS_GROW


def slime_lord_anims():
    """這う動き・反応は草原スライムの物を使い、技は体の伸び縮み(大きさ)と層のずれで作る。"""
    mob = 'meadow_slime_lord'
    a, gaits, checks, pts = slime_anims()
    for k in ('tackle', 'slam'): a.pop(k)
    rest = pose_at(a['idle'], 0.0)
    squash = P(body_s=(1.25, 0.7, 1.25), mid_p=(0, -1.5, 0), top_p=(0, -1.0, 0))
    stretch = P(body_s=(0.85, 1.35, 0.85), mid_p=(0, 2.0, 0), top_p=(0, 1.5, 0))
    a['tackle'] = keyed(mob, 'tackle', rest, P(body_s=(1.1, 0.85, 1.1), body_p=(0, 0, 2.0), top=(-15, 0, 0)), P(body_s=(0.85, 1.05, 1.35), body_p=(0, 0, -4.0), top=(20, 0, 0)), hit=0.3)
    a['slam'] = keyed(mob, 'slam', rest, stretch, squash, hit=0.2)
    a['bounce'] = keyed(mob, 'bounce', rest, squash, stretch, hit=0.3, shake=lambda t: P(top=(10 * S(t, 0.2), 0, 0)))
    a['split'] = keyed(mob, 'split', rest, P(body_s=(1.3, 0.8, 1.3)), P(body_s=(1.4, 0.75, 1.4), top=(0, 0, 0)), shake=lambda t: P(mid=(0, 0, 8 * S(t, 0.2)), top=(0, 0, -8 * S(t, 0.2))))
    a['spit'] = keyed(mob, 'spit', rest, P(body_s=(0.95, 1.1, 1.0), top=(-25, 0, 0), mid=(-10, 0, 0)), P(body_s=(1.05, 0.95, 1.1), top=(25, 0, 0), mid=(10, 0, 0)), hit=0.15)
    a['roll'] = keyed(mob, 'roll', rest, P(body_s=(1.1, 0.9, 1.1), mid=(-20, 0, 0)), P(body_s=(0.95, 1.0, 1.15), mid=(25, 0, 0), top=(30, 0, 0)),
                      shake=lambda t: P(lobe_f=(0, 0, 0), body=(10 * S(t, 0.2), 0, 0)))

    def hops(t):
        ph, k = phase(t, mob, 'hops')
        if ph != 'act': return P()
        kk = (k * 3) % 1.0
        up = math.sin(math.pi * kk)
        return P(body_p=(0, 6 * up, 0), body_s=(1 - 0.15 * up, 1 + 0.2 * up, 1 - 0.15 * up))
    a['hops'] = keyed(mob, 'hops', rest, squash, P(), hit=0.0, shake=hops)
    a['flash'] = keyed(mob, 'flash', rest, P(body_s=(1.15, 0.8, 1.15), top=(0, 0, 0), mid_p=(0, -1.0, 0)), P(body_s=(0.9, 1.3, 0.9), mid_p=(0, 1.5, 0)), hit=0.2,
                       shake=lambda t: P(core=(0, 30 * S(t, 0.5), 0)))
    a['roar'] = keyed(mob, 'roar', rest, P(), stretch, hit=0.25, shake=lambda t: P(top=(0, 0, 6 * S(t, 0.15))))
    return scale_anims((a, gaits, checks, pts), SLIME_LORD_K)


def bee():
    """花蜂(リーフェの花畑の雑魚)。実物のマルハナバチ: 太い毛の胸と、縞の腹、2 対の透けた翅(前翅が大きい)、
    腹の先に針、頭に触角と大きな複眼。飛ぶ時は翅を毎秒 200 回打ち、花の前で止まって浮く。刺す時は腹を前へ曲げる。
    ファンタジーの姿(コンセプト「花畑の蜜と歪んだ願いが混じった」): 腹が丸ごと咲いた花になり(花びらが腹を包み、真ん中の花芯が光る)、
    針は花の真ん中から伸びる黄色い棘。翅は花びらの形で光る。地面から立つ柱が当たり判定で、見た目だけが浮く(迷い火と同じ)。
    借りた考え(形・名前は写さない): モンスターハンターの羽虫は、刺す前に腹を前へ構えて一瞬止まる → 刺しの溜めで腹を前へ曲げて見せる。"""
    m = Model()
    FUZZ, FUZZ_D, PETAL, PETAL2, CORE, EYE, STING, WING, LEG = range(9)
    mats = {FUZZ: ('fur', (236, 196, 64)), FUZZ_D: ('fur', (62, 48, 36)), PETAL: ('cloth', (238, 120, 164)), PETAL2: ('cloth', (250, 184, 206)),
            CORE: ('glow', (255, 224, 90)), EYE: ('flat', (24, 20, 26)), STING: ('glow', (255, 236, 120)), WING: ('glow', (255, 222, 236)),
            LEG: ('hide', (50, 40, 34))}
    body = m.part(m.root, (0, 9.0, 0), name='body')                            # 浮いている体(地面から 15px)
    thorax = m.part(body, (0, 0, 0), name='flame')                             # 迷い火と同じ骨の名(揺らぎの動きを共用しない。名前だけ)
    m.box(thorax, FUZZ, -2.5, -2.5, -2.5, 5, 5, 5)
    m.box(thorax, FUZZ_D, -2.6, -0.5, -2.6, 5.2, 1, 5.2)
    head = m.part(thorax, (0, -0.5, -2.5), name='head')
    m.box(head, FUZZ_D, -2, -2, -3, 4, 4, 3)
    for sx in (-1, 1):
        m.box(head, FUZZ_D, -0.5, -4, -0.5, 1, 4, 1, off=(sx * 1, -1.5, -2.5), rot=(rad(-30), 0, -sx * 0.3))
    abd = m.part(thorax, (0, 0.5, 2.5), (rad(20), 0, 0), name='abdomen')
    m.box(abd, PETAL, -2.5, -2.5, 0, 5, 5, 5)
    for k in range(6):
        a = k * math.pi / 3
        m.box(abd, PETAL if k % 2 else PETAL2, -1.5, -0.5, 0, 3, 1, 4, off=(2.6 * math.cos(a), 2.6 * math.sin(a), 0.5), rot=(0, 0, a + math.pi / 2))
    m.box(abd, CORE, -1.5, -1.5, 4.5, 3, 3, 1)
    sting = m.part(abd, (0, 0, 5.5), name='sting')
    m.box(sting, STING, -0.5, -0.5, 0, 1, 1, 3)
    for s, sx in (('l', 1), ('r', -1)):
        w = m.part(thorax, (sx * 1.5, -2.5, -0.5), name='wing_' + s)
        m.box(w, WING, 0 if sx > 0 else -6, -0.5, -1.5, 6, 1, 4)
        w2 = m.part(thorax, (sx * 1.5, -2.5, 1.0), name='wing2_' + s)
        m.box(w2, WING, 0 if sx > 0 else -4, -0.5, -0.5, 4, 1, 3)
        for z in (-1.5, 0, 1.5):
            m.box(thorax, LEG, -0.5, 0, -0.5, 1, 3, 1, off=(sx * 1.8, 2.3, z), rot=(0.3, 0, -sx * 0.4))
    decals = [(EYE, head, -2.2, -1.5, -3.2, 1.4, 2, 0.4), (EYE, head, 0.8, -1.5, -3.2, 1.4, 2, 0.4)]
    return m, mats, 15.0, decals


def bee_anims():
    """花蜂の動き。翅を速く打って上下に小さく揺れながら浮き、進む時は前へ傾く。刺し = 腹を前へ曲げて構え、前へ突っ込んで刺し、
    後ろへ離れる。花粉 = 腹を上へ向けて震わせ、花粉の雲を振りまく(溜めの間は大きく揺れる)。"""
    mob = 'flower_bee'

    def flap(pose, t, k=1.0):
        a = 38 * S(t, 0.06)
        pose.r('wing_l', z=-a * k - 10).r('wing_r', z=a * k + 10).r('wing2_l', z=-a * 0.8 * k - 6).r('wing2_r', z=a * 0.8 * k + 6)
        return pose

    def idle(t):
        pose = Pose().p('body', y=0.7 * S(t, 1.2)).r('body', z=4 * S(t, 2.4)).r('abdomen', x=20 + 4 * S(t, 1.2))
        return flap(pose, t)

    FL, FS = 0.8, 32.0
    def walk(t):
        pose = Pose().p('body', y=0.5 * S(t, FL)).r('body', x=16).r('abdomen', x=26)
        return flap(pose, t, 1.2)

    def sting(t):
        ph, k = phase(t, mob, 'sting')
        if ph == 'wind': c, f = sm(k), 0.0
        elif ph == 'act': c, f = 1 - sm(k), sm(min(1.0, k * 2))
        else: c, f = 0.0, 1 - sm(k)
        pose = Pose().p('body', z=2.0 * c - 5.0 * f, y=1.0 * c - 1.5 * f).r('body', x=-15 * c + 25 * f).r('abdomen', x=20 + 70 * c + 50 * f)
        pose.s('sting', 1 + 0.6 * c)
        return flap(pose, t, 1 + c)

    def pollen(t):
        ph, k = phase(t, mob, 'pollen')
        if ph == 'wind':
            c = sm(k)
            pose = Pose().p('body', y=-1.5 * c, x=0.4 * S(t, 0.08) * c).r('abdomen', x=20 - 70 * c).s('abdomen', 1 + 0.3 * c)
            return flap(pose, t, 1 + 1.5 * c)
        if ph == 'act':
            pose = Pose().p('body', y=-1.5).r('abdomen', x=-50).s('abdomen', 1.3 + 0.2 * sm(k))
            return flap(pose, t, 2.5)
        r = sm(k)
        pose = Pose().p('body', y=-1.5 * (1 - r) - 2.0 * (1 - r) * (1 - r)).r('abdomen', x=-50 * (1 - r) + 20 * r)
        return flap(pose, t, 0.6)

    def hold(pose, k):
        pose.p('body', y=-1.0 * k).r('abdomen', x=40 * k)
        flap(pose, 0.0, 1 + k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=-13.0 * c).r('body', z=70 * c * (0.5 + dead)).r('abdomen', x=50 * c)
        pose.r('wing_l', z=-60 * c).r('wing_r', z=60 * c)
        return pose

    a = {'idle': sample(2.4, idle), 'walk': sample(FL, walk, step=FL / 24),
         'sting': sample(length(mob, 'sting'), sting, loop=False), 'pollen': sample(length(mob, 'pollen'), pollen, loop=False)}
    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', FL, FS, 0.0)], {}, {}

MOBS = {
    'meadow_slime': (slime, slime_anims, 'tackle'),
    'plains_wolf': (wolf, wolf_anims, 'lunge'),
    'horned_boar': (boar, boar_anims, 'charge'),
    'goblin': (goblin, goblin_anims, 'slash'),
    'gale_warden': (warden, warden_anims, 'slam'),
    'moss_wolf': (lambda: wolf(moss=True), lambda: wolf_anims('moss_wolf', lambda: wolf(moss=True)), 'lunge'),
    'frost_wolf': (lambda: wolf(frost=True), lambda: wolf_anims('frost_wolf', lambda: wolf(frost=True)), 'lunge'),
    'ice_ibex': (lambda: deer(ibex=True), lambda: deer_anims('ice_ibex', lambda: deer(ibex=True)), 'charge'),
    'snow_leopard': (lambda: wolf(leopard=True), lambda: wolf_anims('snow_leopard', lambda: wolf(leopard=True)), 'tail_lash'),
    'frost_sprite': (frost_sprite, lambda: wisp_anims('frost_sprite'), 'burst'),
    'frozen_keeper': (keeper, lambda: sentinel_anims('frozen_keeper', keeper), 'smash'),
    'key_hunter': (hunter, hunter_anims, 'hook'),
    'ice_ape': (ape, ape_anims, 'pound'),
    'hunter_captain': (captain, captain_anims, 'cleave'),
    'glacier_worm': (glacier_worm, glacier_worm_anims, 'slam'),
    'snow_leopard_queen': (queen, queen_anims, 'twin_lash'),
    'ice_ape_king': (ape_king, ape_king_anims, 'leap'),
    'coin_agent': (agent, agent_anims, 'coin_storm'),
    'horned_deer': (deer, deer_anims, 'toss'),
    'thorn_spider': (lambda: spider('thorn_spider'), lambda: spider_anims('thorn_spider'), 'bite'),
    'spore_fungus': (fungus, fungus_anims, 'spores'),
    'wisp': (wisp, wisp_anims, 'burst'),
    'hollow_man': (hollow, hollow_anims, 'grab'),
    'sapling_sentinel': (sentinel, sentinel_anims, 'smash'),
    'queen_spider': (lambda: spider('queen_spider'), lambda: spider_anims('queen_spider'), 'rain'),
    'blighted_spirit': (spirit, spirit_anims, 'stomp'),
    'moss_wolf_king': (wolf_king, wolf_king_anims, 'claw'),
    'walking_ancient': (ancient, ancient_anims, 'topple'),
    'hollow_knight': (knight, knight_anims, 'cleave'),
    'horn_beetle': (lambda: beetle('horn_beetle'), lambda: beetle_anims('horn_beetle'), 'gore'),
    'beetle_queen': (lambda: beetle('beetle_queen'), lambda: beetle_anims('beetle_queen'), 'glide'),
    'coin_serpent': (coin_serpent_model, coin_serpent_anims, 'coil'),
    'puppet_queen': (lambda: spider('puppet_queen'), lambda: spider_anims('puppet_queen'), 'curtain'),
    # カルム荒野(P4)
    'sand_swimmer': (sand_swimmer, sand_swimmer_anims, 'dive'),
    'salt_scorpion': (lambda: scorpion('salt_scorpion'), lambda: scorpion_anims('salt_scorpion'), 'sting'),
    'coin_jackal': (coin_jackal, lambda: wolf_anims('coin_jackal', coin_jackal), 'lunge'),
    'bandit': (bandit_base, bandit_anims, 'slash'),
    'dust_wraith': (dust_wraith, wisp_anims, 'burst'),
    'urn_guard': (urn_base, urn_anims, 'beam'),
    'bandit_chief': (chief, chief_anims, 'cleave'),
    'great_salt_scorpion': (lambda: scorpion('great_salt_scorpion'), lambda: scorpion_anims('great_salt_scorpion'), 'rain'),
    'coin_scarab': (lambda: beetle('coin_scarab'), lambda: beetle_anims('coin_scarab'), 'charge'),
    'mirage_fox': (mirage_fox, lambda: mirage_fox_anims(), 'mirage'),
    'fire_vulture': (vulture, vulture_anims, 'swoop'),
    'vessel_colossus': (colossus, colossus_anims, 'beam'),
    'bandit_lord': (lord, lord_anims, 'spin'),
    'sand_serpent': (serpent, serpent_anims, 'quake'),
    'gold_lion': (lion, lion_anims, 'slam'),
    'mirage_queen': (queen, queen_anims, 'beam'),
    # リーフェ(P4)
    'scarecrow': (scarecrow, lambda: goblin_anims('scarecrow', scarecrow), 'slash'),
    'puppet_guard': (puppet_guard, lambda: goblin_anims('puppet_guard', puppet_guard), 'slash'),
    'puppet_mage': (puppet_mage, lambda: goblin_anims('puppet_mage', puppet_mage), 'throw'),
    'goblin_warlord': (goblin_warlord, lambda: scale_anims(goblin_anims('goblin_warlord', warlord_base), WARLORD_K), 'slash'),
    'flower_bee': (bee, bee_anims, 'sting'),
    'crystal_bison': (crystal_bison, lambda: scale_anims(boar_anims('crystal_bison', bison_base), BISON_K), 'charge'),
    'goblin_chief': (goblin_chief, goblin_chief_anims, 'cleave'),
    'plains_wolf_lord': (wolf_lord, wolf_lord_anims, 'gale'),
    'horned_boar_lord': (boar_lord, boar_lord_anims, 'uproot'),
    'meadow_slime_lord': (slime_lord, slime_lord_anims, 'bounce'),
}
# 絵の外枠(ブロック。大きいモブだけ広げる)
BOUNDS = {'gale_warden': (4, 4), 'sapling_sentinel': (4, 4), 'frozen_keeper': (4, 4), 'key_hunter': (8, 3), 'ice_ape': (5, 5), 'hunter_captain': (8, 3), 'queen_spider': (4, 3), 'blighted_spirit': (6, 6),
          'moss_wolf_king': (4, 4), 'walking_ancient': (8, 8), 'hollow_knight': (4, 4), 'beetle_queen': (4, 3),
          'glacier_worm': (14, 8), 'snow_leopard_queen': (6, 4), 'ice_ape_king': (6, 7), 'coin_agent': (10, 4)}
BOUNDS.update({'gale_warden': (4, 4), 'sapling_sentinel': (4, 4), 'queen_spider': (4, 3), 'blighted_spirit': (6, 6),
          'moss_wolf_king': (4, 4), 'walking_ancient': (8, 8), 'hollow_knight': (4, 4), 'beetle_queen': (4, 3),
          'urn_guard': (4, 4), 'bandit_chief': (3, 4), 'vessel_colossus': (8, 8), 'bandit_lord': (3, 4), 'great_salt_scorpion': (4, 3), 'sand_swimmer': (3, 2), 'coin_scarab': (3, 2), 'fire_vulture': (3, 2),
          'sand_serpent': (8, 6), 'gold_lion': (5, 5), 'mirage_queen': (5, 5),
          'goblin_warlord': (3, 3), 'crystal_bison': (3, 3), 'goblin_chief': (4, 4), 'plains_wolf_lord': (4, 4), 'horned_boar_lord': (4, 4), 'meadow_slime_lord': (5, 5)})   # main の合流で 2 つになった表を 1 つにまとめる
BOUNDS.update({'coin_serpent': (13, 4), 'puppet_queen': (5, 5)})
def _unscaled_geo_anims(mob, build, anims, bounds):
    """geo を読んで脚を解く動き(甲虫)は、元の大きさの geo で作ってから位置の量を倍にする(大きい geo で解くと歩幅と合わない)。"""
    def fn():
        import shutil, tempfile
        geo = os.path.join(ASSETS, 'geo/entity', mob + '.geo.json')
        keep = open(geo, 'rb').read()
        m, mats, hurt_y, decals = build()
        tmp = tempfile.mkdtemp()
        seed = sum(ord(c) * (i + 1) for i, c in enumerate(mob)) & 0xFFFF
        vanilla_geo.export(m, mob, mats, os.path.join(tmp, 'g.json'), os.path.join(tmp, 't.png'), os.path.join(tmp, 'gl.png'),
                           decals=decals, seed=seed, hurt_y=hurt_y, bounds=bounds)
        shutil.copy(os.path.join(tmp, 'g.json'), geo)
        try:
            return anims()
        finally:
            open(geo, 'wb').write(keep)
            shutil.rmtree(tmp)
    return fn


for _b in BOSSES:
    _build, _anims, _show = MOBS[_b]
    if _b in ('beetle_queen', 'puppet_queen'): _anims = _unscaled_geo_anims(_b, _build, _anims, BOUNDS[_b])
    MOBS[_b] = ((lambda f: lambda: scale_model(f(), BOSS_GROW))(_build), (lambda f: lambda: scale_anims(f(), BOSS_GROW))(_anims), _show)
    BOUNDS[_b] = tuple(int(math.ceil(v * BOSS_GROW)) for v in BOUNDS[_b])


# ================================================================== ダンジョンの中ボス(依頼者の指示 2026-11-27「ダンジョンの中ボスを考えて」→「その地域に一体で」)
# 地域ごとに 1 体。その地域のダンジョン 2 つの、主の間の前の部屋の最後の波に出る。ボスと同じく BOSS_GROW 倍にする。

def crystal_mole_base():
    """晶掘りの大土竜(リーフェの中ボス。古の風穴とゴブリンの地下砦。元の大きさ)。
    実物のモグラ(調べた事): 胴は円筒で首が見えない、目は毛に埋もれて小さく耳たぶが無い、前足は体の横へ張り出した大きな鋤で手のひらが外を向く
    (指の外にもう 1 本の骨の「偽の親指」があって幅を広げる)、前足を左右へ掻いて土の中を泳ぐように進む、毛はどの向きにも倒れるビロード、
    短い尾は後ろを探る触り手。ホシバナモグラは鼻先に 22 本の肉の触手が星形に開き、とても速く動いて辺りを探る。土を押し上げて塚を作る。
    借りた考え(形・名前は写さない): モンスターハンターの砂に潜る飛竜は、地中を追ってきて足元から突き上げ、出た後に角が刺さって動けない隙がある。
    土を纏う獣竜は前脚で土砂を掻き飛ばす → 潜って追い、足元から突き上げる技(出た後は穴にはまって隙)と、前足の土の掻き飛ばしにする。
    ファンタジーの姿(コンセプト「風穴の結晶を掘って食べ続けた主」: ゴブリンはこれの掘った穴を辿って地下砦を広げた): 背の毛を食い破って
    風穴の結晶(淡い水色に光る)が尾根のように並んで突き出し、前足の鋤の爪は 5 本とも結晶に置き換わる。鼻の星の触手は結晶の光の筋になる。
    骨の名前は角猪と同じ(歩きと反応は角猪の動きを使う)。crest = 背の結晶の尾根(怒ると伸びる)。"""
    m = Model()
    FUR, FUR_L, SKIN, CLAW, CRY, CRY_D, FLESH, EYE, NOSE = range(9)
    mats = {FUR: ('fur', (64, 58, 70)), FUR_L: ('fur', (96, 88, 100)), SKIN: ('skin', (214, 150, 160)), CLAW: ('bone', (226, 222, 208)),
            CRY: ('glow', (168, 232, 255)), CRY_D: ('stone', (92, 152, 196)), FLESH: ('flesh', (118, 56, 62)), EYE: ('flat', (16, 14, 20)),
            NOSE: ('glow', (255, 190, 214))}
    body = m.part(m.root, (0, 17.4, 0), name='body')
    chest = m.part(body, (0, 0, 0), name='chest')
    loin = m.part(body, (0, 0, 0), name='loin')
    m.box(chest, FUR, -5.5, -4.5, -10, 11, 9, 10.5)                         # 円筒の胴(前)
    m.box(chest, FUR, -4.5, -5.3, -9, 9, 1, 8.5)                            # 背の丸み
    m.box(loin, FUR, -5, -4, 0.5, 10, 8.5, 9)
    m.box(loin, FUR, -4, -3, 9.5, 8, 6.5, 2)                                # 丸い尻
    # 背の結晶の尾根(毛を食い破る。根元は裂けた皮)
    crest = m.part(chest, (0, -4.8, -4), name='crest')
    for (z, h, a, x) in ((-4.5, 5, -0.15, 0.4), (-2, 8, 0.12, -0.6), (0.5, 10, -0.05, 0.5), (3, 7, 0.2, -0.3)):
        m.box(crest, FLESH, -1.6, -0.6, -1.6, 3.2, 1.0, 3.2, off=(x, 0, z))
        m.box(crest, CRY_D, -1.1, -h * 0.45, -1.1, 2.2, h * 0.45, 2.2, off=(x, 0, z), rot=(rad(-18), 0, a))
        m.box(crest, CRY, -0.7, -h, -0.7, 1.4, h * 0.6, 1.4, off=(x, 0, z), rot=(rad(-18), 0, a))
    for (x, z, h, a) in ((-3.2, -6, 4, -0.5), (3.0, -3.5, 5, 0.5), (-3.4, -1, 3, -0.6)):   # 肩の脇の小さな結晶
        m.box(chest, FLESH, -1.1, -0.5, -1.1, 2.2, 0.8, 2.2, off=(x, -4.6, z))
        m.box(chest, CRY, -0.6, -h, -0.6, 1.2, h, 1.2, off=(x, -4.6, z), rot=(rad(-15), 0, a))
    for (x, z, h, a) in ((0.3, 2.5, 6, 0.1), (-1.8, 5.5, 4, -0.3), (1.9, 7.0, 3, 0.4)):    # 腰の結晶
        m.box(loin, FLESH, -1.3, -0.5, -1.3, 2.6, 0.8, 2.6, off=(x, -4.3, z))
        m.box(loin, CRY_D, -0.9, -h * 0.5, -0.9, 1.8, h * 0.5, 1.8, off=(x, -4.3, z), rot=(rad(-25), 0, a))
        m.box(loin, CRY, -0.6, -h, -0.6, 1.2, h * 0.6, 1.2, off=(x, -4.3, z), rot=(rad(-25), 0, a))
    for s_, sx in (('l', 1), ('r', -1)):
        # 前足: 体の横へ張り出した鋤(手のひらが外を向く)。爪は結晶
        sc = m.part(chest, (sx * 5.2, -0.5, -7.0), (rad(-25), 0, 0), name='scapula_f' + s_)
        m.box(sc, FUR, -1.0 if sx > 0 else -1.4, -0.8, -2, 2.4, 4, 4)
        arm = m.part(sc, (sx * 0.6, 2.6, 0), (rad(60), 0, 0), name='arm_f' + s_)
        m.box(arm, FUR, -1.6, -0.5, -1.6, 3.2, 3.2, 3.2)
        fa = m.part(arm, (0, 3.2, 0), (rad(-40), 0, 0), name='forearm_f' + s_)
        m.box(fa, FUR_L, -1.4, -0.2, -1.4, 2.8, 2.8, 2.8)
        pa = m.part(fa, (0, 3.0, 0), (rad(-6), 0, 0), name='pastern_f' + s_)
        m.box(pa, SKIN, -1.2, -0.2, -1.2, 2.4, 1.4, 2.4)
        paw = m.part(pa, (0, 1.6, 0), (rad(6), 0, 0), name='paw_f' + s_)
        m.box(paw, SKIN, -2.8, -0.9, -3.4, 5.6, 1.6, 4.8, rot=(0, 0, sx * 0.3))                 # 鋤の手のひら
        for i, xx in enumerate((-2.2, -1.1, 0.0, 1.1, 2.2)):                                      # 結晶の爪 5 本
            ln = 2.6 + (0.6 if i in (1, 2, 3) else 0)
            m.box(paw, CRY_D, xx - 0.45, -0.6, -3.4 - ln * 0.5, 0.9, 1.0, ln * 0.5, rot=(0, 0, sx * 0.3))
            m.box(paw, CRY, xx - 0.3, -0.5, -3.4 - ln, 0.6, 0.8, ln * 0.5, rot=(0, 0, sx * 0.3))
        m.box(paw, CLAW, -0.4 + sx * 2.9, -0.6, -2.6, 0.8, 1.0, 2.4)                          # 偽の親指
        # 後ろ足: 短く小さい
        th = m.part(loin, (sx * 3.6, 1.0, 7.0), (rad(-28), 0, 0), name='thigh_h' + s_)
        m.box(th, FUR, -1.4, -1.2, -1.8, 2.8, 4.5, 3.4)
        sh = m.part(th, (0, 3.8, 0), (rad(66), 0, 0), name='shin_h' + s_)
        m.box(sh, FUR_L, -0.9, -0.2, -0.9, 1.8, 3.2, 1.8)
        hk = m.part(sh, (0, 3.0, 0), (rad(-42), 0, 0), name='hock_h' + s_)
        m.box(hk, SKIN, -0.8, -0.2, -0.8, 1.6, 1.8, 1.6)
        pw = m.part(hk, (0, 2.3, 0), (rad(4), 0, 0), name='paw_h' + s_)
        m.box(pw, SKIN, -1.2, -0.9, -1.8, 2.4, 1.6, 2.8)
        m.box(pw, CLAW, -1.0, -0.4, -2.4, 2.0, 0.8, 0.6)
    neck = m.part(chest, (0, 0.5, -10), (rad(10), 0, 0), name='neck')
    m.box(neck, FUR, -3.8, -3.6, -2.5, 7.6, 7, 3)                             # 首は毛に埋もれて見えない
    head = m.part(neck, (0, 0.6, -2.3), (rad(8), 0, 0), name='head')
    m.box(head, FUR, -3, -2.8, -4.5, 6, 5.2, 5)
    m.box(head, FUR_L, -1.7, -1.5, -8.5, 3.4, 3.1, 4.2)                       # 長い鼻づら
    nose = m.part(head, (0, 0.1, -8.6), name='nose')
    m.box(nose, SKIN, -2.0, -1.9, -0.8, 4.0, 4.0, 0.8)                         # 鼻の円盤
    for i in range(12):                                                       # 星の触手(結晶の光の筋)
        a = i * 2 * math.pi / 12
        m.box(nose, NOSE if i % 2 else CRY, -0.35, -0.35, -0.9, 0.7, 2.4, 0.9, off=(1.9 * math.sin(a), -1.9 * math.cos(a), -0.4), rot=(0, 0, -a))
    for sx in (-1, 1):
        ear = m.part(head, (sx * 2.6, -2.2, -1.0), name='ear_' + ('l' if sx > 0 else 'r'))
        m.box(ear, FUR, -0.6, -0.4, -0.6, 1.2, 0.6, 1.2)                       # 耳たぶは無い(毛の小さな盛り上がり)
    jaw = m.part(head, (0, 2.1, -4.6), name='jaw')
    m.box(jaw, SKIN, -1.4, 0, -3.6, 2.8, 0.9, 3.8)
    for xx in (-0.9, 0.0, 0.9):
        m.box(jaw, CLAW, xx - 0.25, -0.5, -3.4, 0.5, 0.6, 0.5)
    t1 = m.part(loin, (0, -1.5, 10.6), (rad(-60), 0, 0), name='tail1')
    m.box(t1, SKIN, -0.6, -0.6, 0, 1.2, 1.2, 2.6)
    t2 = m.part(t1, (0, 0, 2.4), (rad(-8), 0, 0), name='tail2')
    m.box(t2, SKIN, -0.8, -0.8, 0, 1.6, 1.6, 1.6)
    m.box(t2, CRY, -0.5, -0.5, 1.4, 1.0, 1.0, 1.6)                            # 尾の先の結晶の芽
    decals = [(EYE, head, -3.2, -1.2, -3.8, 0.4, 0.6, 0.6), (EYE, head, 2.8, -1.2, -3.8, 0.4, 0.6, 0.6),
              (FUR_L, chest, -5, 4.6, -9.5, 10, 0.4, 10), (FUR_L, loin, -4.5, 4.6, 0.5, 9, 0.4, 8.5)]
    return m, mats, 8.0, decals


MOLE_K = 1.3


def crystal_mole():
    return scale_model(crystal_mole_base(), MOLE_K)


def crystal_mole_anims():
    """晶掘りの大土竜の動き。歩き・走り・反応は角猪の動き(同じ骨の名前)。gore = 鼻の突き、charge = 突進、bristle = 結晶の逆立て。
    claw = 前足の鋤の左右の掻き(2 回)、spray = 土の掻き飛ばし、burrow = 潜る(掘って沈む → 地中 → 突き上げて出て、穴にはまる)、
    hum = 結晶の共鳴(身を伏せて尾根を震わせ、光とともに解き放つ)、spikes = 結晶の群れ(立ち上がって前足を叩きつける)、roar = 咆哮(星の鼻を開く)。"""
    mob = 'crystal_mole'
    a, gaits, checks, pts = boar_anims(mob, crystal_mole_base, stride=0.75)   # 脚が短いので歩幅は角猪の 3/4
    rest = pose_at(a['idle'], 0.0)
    a['claw'] = keyed(mob, 'claw', rest, P(chest=(-16, 0, 0), arm_fl=(-60, 0, -30), arm_fr=(-60, 0, 30), neck=(-10, 0, 0), body_p=(0, 1.2, 0)),
                      P(chest=(-10, 0, 0), neck=(-6, 0, 0), body_p=(0, 0.8, 0)), hit=0.3,
                      shake=lambda t: P(arm_fl=(-40 + 70 * S(t, 0.4), 30 * S(t, 0.4), 0), arm_fr=(-40 - 70 * S(t, 0.4), -30 * S(t, 0.4), 0),
                                        chest=(0, 14 * S(t, 0.4), 0)))
    a['spray'] = keyed(mob, 'spray', rest, P(chest=(12, 0, 0), arm_fl=(-50, 0, 0), arm_fr=(-50, 0, 0), neck=(26, 0, 0), body_p=(0, -1.0, 0)),
                       P(chest=(-6, 0, 0), arm_fl=(70, 0, 0), arm_fr=(70, 0, 0), neck=(-10, 0, 0), nose=(0, 0, 0)), hit=0.2)
    a['burrow'] = keyed(mob, 'burrow', rest, P(chest=(22, 0, 0), neck=(30, 0, 0), arm_fl=(-70, 0, -20), arm_fr=(-70, 0, 20), body_p=(0, -4.0, 0)),
                        P(chest=(30, 0, 0), neck=(30, 0, 0), body_p=(0, -40.0, 0)), hit=0.35,
                        shake=lambda t: P(arm_fl=(40 * S(t, 0.2), 0, 0), arm_fr=(-40 * S(t, 0.2), 0, 0)))
    a['hum'] = keyed(mob, 'hum', rest, P(chest=(10, 0, 0), neck=(16, 0, 0), body_p=(0, -1.6, 0), crest_s=(1.2, 1.5, 1.2)),
                     P(chest=(-14, 0, 0), neck=(-24, 0, 0), crest_s=(1.4, 1.9, 1.4), nose_s=(1.5, 1.5, 1.0)), hit=0.15,
                     shake=lambda t: P(crest=(0, 0, 4 * S(t, 0.08)), body=(0, 0, 1.5 * S(t, 0.1))))
    a['spikes'] = keyed(mob, 'spikes', rest, P(chest=(-34, 0, 0), arm_fl=(-90, 0, -20), arm_fr=(-90, 0, 20), neck=(-20, 0, 0), body_p=(0, 3.0, 0)),
                        P(chest=(14, 0, 0), arm_fl=(30, 0, 0), arm_fr=(30, 0, 0), neck=(20, 0, 0), body_p=(0, -1.4, 0)), hit=0.2)
    a['roar'] = keyed(mob, 'roar', rest, P(), P(chest=(-12, 0, 0), neck=(-30, 0, 0), head=(-14, 0, 0), jaw=(30, 0, 0), nose_s=(1.6, 1.6, 1.0),
                                                crest_s=(1.15, 1.3, 1.15)), hit=0.25, shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12))))
    return scale_anims((a, gaits, checks, pts), MOLE_K)


MOVES['crystal_mole'] = {'gore': (10, 4, 12), 'charge': (18, 22, 28), 'bristle': (6, 50, 8), 'claw': (12, 14, 14), 'spray': (16, 6, 16),
                         'burrow': (20, 50, 30), 'hum': (28, 4, 22), 'spikes': (24, 20, 18), 'roar': (0, 30, 10)}
BOUNDS['crystal_mole'] = tuple(int(math.ceil(v * BOSS_GROW)) for v in (3, 3))
BOSS_SCALE['crystal_mole'] = MOLE_K * BOSS_GROW
MOBS['crystal_mole'] = ((lambda: scale_model(crystal_mole(), BOSS_GROW)), (lambda: scale_anims(crystal_mole_anims(), BOSS_GROW)), 'burrow')


def rootbound_bear_base():
    """根纏いの大熊(エルダの中ボス。泉の底の根の洞と森に呑まれた神殿。元の大きさ)。骨の名前は角猪と同じ(歩きと反応は角猪の動き)。
    実物のヒグマ(調べた事): 肩の上に大きな筋肉の瘤があり、前足で掘る力が強い。頭は大きく丸い耳、鼻づらは長め。足の裏を地に着けて歩く(蹠行)。
    前足の爪は長く曲がり、木の皮を剥ぎ、倒木を返す。威嚇の時は後ろ脚で立ち上がり、前足で打ち下ろし、突進して寸前で止まる(はったり)。
    冬は木の根元の穴で眠る。
    借りた考え(形・名前は写さない): モンスターハンターの牙獣は、立ち上がって前足を振り回す連打、腹ばいで滑る突進、蜂の巣を食べて怒る
    → 立ち上がりの打ち下ろし、前足の振り回し、突進にする。森の獣竜の、地面から根や蔦を走らせる技も借りる。
    ファンタジーの姿(コンセプト「神殿の大樹の根元の穴で眠り続けた森の主。眠る間に神殿を呑んだ根が体を通り抜け、背に森が育った」):
    背中の毛が苔の外套と小さな森(若木・棚の茸・花)に置き換わり、前足の肘から先は樹皮の鎧と根の爪になる。腹から根が垂れ、目は泉の光。
    crest = 背の森(怒ると茸が開く)。"""
    m = Model()
    FUR, FUR_D, MUZ, CLAW, BARK, BARK_D, ROOT, MOSS2, LEAF, FUNGUS, FUNGI_G, EYE, FLOWER, NOSE = range(14)
    mats = {FUR: ('fur', (92, 66, 46)), FUR_D: ('fur', (62, 44, 32)), MUZ: ('fur', (150, 120, 92)), CLAW: ('bone', (60, 52, 44)),
            BARK: ('wood', (96, 74, 52)), BARK_D: ('wood', (64, 50, 36)), ROOT: ('wood', (118, 88, 60)), MOSS2: ('moss', (84, 124, 54)),
            LEAF: ('moss', (88, 146, 60)), FUNGUS: ('wood', (206, 170, 104)), FUNGI_G: ('glow', (214, 246, 150)), EYE: ('glow', (200, 255, 170)),
            FLOWER: ('cloth', (238, 226, 120)), NOSE: ('flat', (30, 24, 22))}
    body = m.part(m.root, (0, 11.0, 0), name='body')
    chest = m.part(body, (0, 0, 0), name='chest')
    loin = m.part(body, (0, 0, 0), name='loin')
    m.box(chest, FUR, -6, -5.5, -11, 12, 11, 11.5)                           # 太い胸
    m.box(chest, FUR_D, -4.5, -8, -9.5, 9, 3, 7)                             # 肩の瘤
    m.box(loin, FUR, -5.5, -5, 0.5, 11, 10, 9)
    m.box(loin, FUR, -4.5, -4, 9.5, 9, 7.5, 2)                               # 尻
    # 背の森(苔の外套・若木・棚の茸・花)
    crest = m.part(chest, (0, -8.0, -4), name='crest')
    m.box(crest, MOSS2, -5.0, -1.0, -6.0, 10, 2.0, 11)
    m.box(crest, BARK_D, -0.7, -9, -0.7, 1.4, 9, 1.4, off=(1.0, 0, 0.5), rot=(rad(-8), 0, rad(6)))     # 若木
    m.box(crest, LEAF, -3.0, -2.6, -3.0, 6, 3.0, 6, off=(1.6, -10.0, 0.2))
    m.box(crest, LEAF, -2.0, -2.0, -2.0, 4, 2.4, 4, off=(-1.0, -8.2, 1.8))
    for (x, y, z, w, g) in ((-4.6, -0.5, -3.5, 3.0, 1), (4.4, -0.2, 0.5, 3.4, 0), (-3.0, -1.4, 3.0, 2.4, 1), (3.2, -1.6, -4.0, 2.2, 1)):
        m.box(crest, FUNGUS, -w / 2, -0.4, -w / 2, w, 0.8, w, off=(x, y, z))                        # 棚の茸
        if g: m.box(crest, FUNGI_G, -w / 2 + 0.4, 0.4, -w / 2 + 0.4, w - 0.8, 0.3, w - 0.8, off=(x, y, z))
    for (x, z) in ((-2.4, -5.0), (2.8, 3.6), (-1.0, 4.4)):
        m.box(crest, FLOWER, -0.6, -1.6, -0.6, 1.2, 1.2, 1.2, off=(x, -1.0, z))
    m.box(loin, MOSS2, -4.6, -6.0, 0.5, 9.2, 1.6, 8.5)
    for (x, z, h, a) in ((-2.0, 3.0, 4, -0.3), (2.2, 6.0, 3, 0.35)):
        m.box(loin, BARK_D, -0.6, -h, -0.6, 1.2, h, 1.2, off=(x, -5.6, z), rot=(rad(-20), 0, a))
        m.box(loin, LEAF, -1.0, -h - 1.4, -1.0, 2.0, 1.6, 2.0, off=(x, -5.6, z), rot=(rad(-20), 0, a))
    for (b_, x, z, ln, a) in ((chest, -2.6, -7.0, 4.5, 0.15), (chest, 2.0, -3.0, 5.5, -0.1), (loin, -1.6, 3.0, 4.0, 0.12), (loin, 2.4, 6.5, 3.5, -0.2)):
        m.box(b_, ROOT, -0.45, 0, -0.45, 0.9, ln, 0.9, off=(x, 5.0, z), rot=(rad(8), 0, a))         # 腹から垂れる根
    for s_, sx in (('l', 1), ('r', -1)):
        sc = m.part(chest, (sx * 5.2, -2.5, -7.5), (rad(-20), 0, 0), name='scapula_f' + s_)
        m.box(sc, FUR, -1.2 if sx > 0 else -1.8, -1.0, -2.4, 3, 6, 4.8)
        arm = m.part(sc, (-sx * 0.4, 5.0, 0), (rad(55), 0, 0), name='arm_f' + s_)
        m.box(arm, FUR, -2.0, -0.5, -2.0, 4, 5.0, 4)
        fa = m.part(arm, (0, 4.6, 0), (rad(-40), 0, 0), name='forearm_f' + s_)
        m.box(fa, BARK, -2.0, -0.2, -2.0, 4, 4.4, 4)                       # 肘から先は樹皮の鎧
        m.box(fa, BARK_D, -2.2, 1.4, -2.2, 4.4, 0.8, 4.4)
        m.box(fa, ROOT, -0.5, 0.5, -0.5, 1.0, 3.5, 1.0, off=(sx * 2.0, 0, 0.8), rot=(0, 0, sx * 0.25))
        pa = m.part(fa, (0, 4.2, 0), (rad(-6), 0, 0), name='pastern_f' + s_)
        m.box(pa, BARK_D, -1.9, -0.2, -1.9, 3.8, 1.6, 3.8)
        paw = m.part(pa, (0, 1.8, 0), (rad(6), 0, 0), name='paw_f' + s_)
        m.box(paw, BARK_D, -2.2, -0.9, -3.0, 4.4, 1.6, 4.4)
        for xx in (-1.6, -0.55, 0.55, 1.6):                                  # 根の爪(長く曲がる)
            m.box(paw, ROOT, xx - 0.35, -0.6, -5.2, 0.7, 0.9, 2.4)
            m.box(paw, CLAW, xx - 0.25, 0.1, -5.8, 0.5, 0.7, 0.8)
        th = m.part(loin, (sx * 3.6, 0.5, 7.0), (rad(-25), 0, 0), name='thigh_h' + s_)
        m.box(th, FUR, -2.0, -1.5, -2.5, 4, 7, 5)
        sh = m.part(th, (0, 5.6, 0), (rad(62), 0, 0), name='shin_h' + s_)
        m.box(sh, FUR, -1.5, -0.2, -1.5, 3, 4.6, 3)
        hk = m.part(sh, (0, 4.4, 0), (rad(-40), 0, 0), name='hock_h' + s_)
        m.box(hk, FUR_D, -1.4, -0.2, -1.4, 2.8, 2.4, 2.8)
        pw = m.part(hk, (0, 2.6, 0), (rad(4), 0, 0), name='paw_h' + s_)
        m.box(pw, FUR_D, -1.8, -0.9, -2.6, 3.6, 1.6, 4.4)
        m.box(pw, CLAW, -1.6, -0.4, -3.2, 3.2, 0.8, 0.8)
    neck = m.part(chest, (0, -0.5, -11), (rad(12), 0, 0), name='neck')
    m.box(neck, FUR, -4.2, -4.2, -3.0, 8.4, 8, 3.6)
    head = m.part(neck, (0, 0.6, -2.8), (rad(10), 0, 0), name='head')
    m.box(head, FUR, -4, -3.5, -5.5, 8, 7, 6)                                # 大きな頭
    m.box(head, MUZ, -2.2, -1.2, -9.0, 4.4, 3.8, 3.6)                        # 鼻づら
    m.box(head, NOSE, -1.2, -1.3, -9.4, 2.4, 1.4, 0.6)
    for sx in (-1, 1):
        ear = m.part(head, (sx * 3.2, -3.4, -2.0), name='ear_' + ('l' if sx > 0 else 'r'))
        m.box(ear, FUR_D, -1.1, -2.0, -0.6, 2.2, 2.2, 1.2)                     # 丸い耳
        m.box(ear, MOSS2, -0.8, -2.4, -0.4, 1.6, 0.6, 0.8)
    m.box(head, MOSS2, -3.0, -4.2, -4.5, 6, 1.0, 4.0)                        # 額の苔
    m.box(head, BARK_D, -0.5, -6.0, -0.5, 1.0, 2.6, 1.0, off=(-1.5, -3.8, -2.5), rot=(rad(-15), 0, rad(-20)))   # 額から芽吹く枝
    m.box(head, LEAF, -1.0, -1.0, -1.0, 2.0, 1.6, 2.0, off=(-2.6, -9.2, -3.4))
    jaw = m.part(head, (0, 2.6, -5.0), name='jaw')
    m.box(jaw, MUZ, -2.0, 0, -3.8, 4.0, 1.2, 4.0)
    for xx in (-1.4, 1.4):
        m.box(jaw, CLAW, xx - 0.3, -0.8, -3.6, 0.6, 0.9, 0.6)
    t1 = m.part(loin, (0, -2.5, 11.0), (rad(-60), 0, 0), name='tail1')
    m.box(t1, FUR_D, -1.0, -1.0, 0, 2.0, 2.0, 1.8)
    t2 = m.part(t1, (0, 0, 1.6), name='tail2')
    m.box(t2, MOSS2, -0.8, -0.8, 0, 1.6, 1.6, 1.0)
    decals = [(EYE, head, -4.2, -1.6, -4.6, 0.4, 1.0, 1.0), (EYE, head, 3.8, -1.6, -4.6, 0.4, 1.0, 1.0),
              (MUZ, chest, -5, 5.6, -10, 10, 0.4, 9), (FUR_D, loin, -4.5, 5.0, 1.0, 9, 0.4, 8)]
    return m, mats, 12.0, decals


BEAR_K = 1.15


def rootbound_bear():
    return scale_model(rootbound_bear_base(), BEAR_K)


def rootbound_bear_anims():
    """根纏いの大熊の動き。歩き・走り・反応は角猪の動き(同じ骨の名前)。gore = 前足の払い、charge = 突進、bristle = 身を伏せて背の森を逆立てる(守り)。
    rear = 後ろ脚で立ち上がり両の前足を打ち下ろす、roots = 前足で地面を打って根を走らせる、spores = 体を震わせて背の茸の胞子を撒く、
    bellow = 吠え声、grove = 立ち上がって吠え、周りに根の輪を立てる(第二形態)、roar = 咆哮。"""
    mob = 'rootbound_bear'
    a, gaits, checks, pts = boar_anims(mob, rootbound_bear_base)
    rest = pose_at(a['idle'], 0.0)
    a['rear'] = keyed(mob, 'rear', rest, P(body=(-48, 0, 0), body_p=(0, 5.0, 3.0), arm_fl=(-80, 0, -20), arm_fr=(-80, 0, 20), forearm_fl=(60, 0, 0), forearm_fr=(60, 0, 0),
                                           neck=(30, 0, 0), jaw=(25, 0, 0), thigh_hl=(35, 0, 0), thigh_hr=(35, 0, 0)),
                      P(body=(10, 0, 0), body_p=(0, -1.5, 0), arm_fl=(25, 0, 0), arm_fr=(25, 0, 0), neck=(-10, 0, 0), head=(20, 0, 0)), hit=0.25)
    a['roots'] = keyed(mob, 'roots', rest, P(chest=(-18, 0, 0), arm_fr=(-70, 0, 0), neck=(-10, 0, 0), body_p=(0, 1.5, 0)),
                       P(chest=(10, 0, 0), arm_fr=(30, 0, 0), neck=(16, 0, 0), body_p=(0, -1.0, 0)), hit=0.2)
    a['spores'] = keyed(mob, 'spores', rest, P(chest=(6, 0, 0), crest_s=(1.15, 1.3, 1.15)), P(crest_s=(1.3, 1.5, 1.3)), hit=0.15,
                        shake=lambda t: P(body=(0, 0, 10 * S(t, 0.2)), neck=(0, 16 * S(t, 0.2, ph=0.1), 0)))
    a['bellow'] = keyed(mob, 'bellow', rest, P(neck=(16, 0, 0), head=(10, 0, 0), chest=(6, 0, 0)), P(neck=(-30, 0, 0), head=(-22, 0, 0), jaw=(40, 0, 0)), hit=0.2,
                        shake=lambda t: P(head=(0, 0, 3 * S(t, 0.1))))
    a['grove'] = keyed(mob, 'grove', rest, P(body=(-44, 0, 0), body_p=(0, 4.5, 2.5), arm_fl=(-70, 0, -30), arm_fr=(-70, 0, 30), neck=(-20, 0, 0), jaw=(35, 0, 0)),
                       P(body=(8, 0, 0), body_p=(0, -1.2, 0), arm_fl=(20, 0, 0), arm_fr=(20, 0, 0), neck=(-30, 0, 0), jaw=(35, 0, 0), crest_s=(1.2, 1.4, 1.2)), hit=0.2)
    a['roar'] = keyed(mob, 'roar', rest, P(), P(chest=(-10, 0, 0), neck=(-34, 0, 0), head=(-18, 0, 0), jaw=(40, 0, 0)), hit=0.25, shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12))))
    return scale_anims((a, gaits, checks, pts), BEAR_K)


MOVES['rootbound_bear'] = {'gore': (12, 4, 12), 'charge': (18, 20, 28), 'bristle': (4, 40, 6), 'rear': (22, 4, 22), 'roots': (16, 18, 16),
                           'spores': (14, 24, 12), 'bellow': (18, 6, 16), 'grove': (26, 24, 20), 'roar': (0, 30, 10)}
BOUNDS['rootbound_bear'] = tuple(int(math.ceil(v * BOSS_GROW)) for v in (3, 4))
BOSS_SCALE['rootbound_bear'] = BEAR_K * BOSS_GROW
MOBS['rootbound_bear'] = ((lambda: scale_model(rootbound_bear(), BOSS_GROW)), (lambda: scale_anims(rootbound_bear_anims(), BOSS_GROW)), 'rear')


def tile_pangolin_base():
    """瓦鱗の大穿山甲(カルムの中ボス。願いの祭殿と盗賊の砦。元の大きさ)。骨の名前は角猪と同じ(歩きと反応は角猪の動き)。
    実物のセンザンコウ(調べた事): 体の上側は重なり合う角質の鱗(毛が固まった物)で覆われ、縁は刃のように鋭い。頭は小さく円錐で歯が無く、
    体より長い舌で蟻を舐め取る。前足の爪は大きく、蟻塚を掘るので爪を守るため拳を握って歩き、後ろ脚だけで立って太い尾で釣り合いを取ることもある。
    驚くと体を丸めて鱗の球になり、尾で頭と腹を包む。尾は太く、木の枝に巻き付けられる。
    借りた考え(形・名前は写さない): モンスターハンターの岩を纏う獣竜は、体を丸めて転がり、壁で跳ね返る。後ろ脚で立ち上がり体を叩きつける
    → 丸まって転がる突進(壁で跳ね返って目を回す)と、立ち上がりからの叩きつけにする。
    ファンタジーの姿(コンセプト「祭殿の屋根の下で眠り続け、崩れた屋根の釉の瓦を食べ続けた獣。盗賊はこれを砦の破城の獣に飼っている」):
    鱗が祭殿の釉を掛けた瓦(青緑と瑠璃、縁に金の線)に置き換わり、背の鱗は瓦の列のように並んで立つ。腹は柔らかい桃色の皮(弱点)。
    crest = 背の瓦の立ち鱗(怒ると逆立つ)。"""
    m = Model()
    KER, KER_D, TILE, TILE2, TRIM, BELLY, CLAW, EYE, TONGUE = range(9)
    mats = {KER: ('hide', (124, 92, 62)), KER_D: ('hide', (88, 64, 44)), TILE: ('stone', (58, 168, 168)), TILE2: ('stone', (44, 82, 168)),
            TRIM: ('gold', (222, 182, 72)), BELLY: ('skin', (214, 164, 150)), CLAW: ('bone', (60, 50, 42)), EYE: ('flat', (20, 16, 14)),
            TONGUE: ('skin', (200, 90, 110))}

    def plates(bone, x0, x1, z0, z1, y, rows, cols, tilt, lift=0.0):
        # 重なり合う瓦の鱗: 後ろの列ほど上に重ねる。色は列ごとに青緑と瑠璃、縁に金の線
        for i in range(rows):
            for j in range(cols):
                w = (x1 - x0) / cols
                d = (z1 - z0) / rows
                x = x0 + w * (j + 0.5)
                z = z0 + d * (i + 0.5)
                mat = TILE if (i + j) % 2 == 0 else TILE2
                yy = y - abs(x) * 0.35 - lift * i / max(rows - 1, 1)
                m.box(bone, mat, -w * 0.55, -0.7, -d * 0.6, w * 1.1, 1.2, d * 1.25, off=(x, yy, z), rot=(rad(tilt), 0, -x * 0.06))
                m.box(bone, TRIM, -w * 0.5, -0.75, d * 0.55, w * 1.0, 0.5, 0.3, off=(x, yy, z), rot=(rad(tilt), 0, -x * 0.09))

    def flank(bone, sx, xw, z0, z1, ys, cols):
        # 脇腹の瓦: 下の段ほど外へ張り出す(上の段に重ねる)
        for k, y in enumerate(ys):
            for j in range(cols):
                d = (z1 - z0) / cols
                z = z0 + d * (j + 0.5)
                mat = TILE if (j + k) % 2 == 0 else TILE2
                m.box(bone, mat, -0.6, -1.6, -d * 0.62, 1.2, 3.2, d * 1.25, off=(sx * (xw + 0.3 + 0.25 * k), y, z), rot=(0, 0, sx * rad(12)))
                m.box(bone, TRIM, -0.65, 1.2, -d * 0.6, 1.3, 0.5, d * 1.2, off=(sx * (xw + 0.3 + 0.25 * k), y, z), rot=(0, 0, sx * rad(12)))

    body = m.part(m.root, (0, 12.5, 0), name='body')
    chest = m.part(body, (0, 0, 0), name='chest')
    loin = m.part(body, (0, 0, 0), name='loin')
    for sx in (-1, 1):
        flank(chest, sx, 5.0, -10, 0.5, (-2.4, 0.6), 4)
        flank(loin, sx, 5.5, 0.5, 9.5, (-3.2, -0.2, 2.6), 4)
    m.box(chest, KER, -5, -4.5, -10, 10, 9, 10.5)
    m.box(chest, BELLY, -4, 3.6, -9.5, 8, 1.4, 9.5)                          # 柔らかい腹
    m.box(loin, KER, -5.5, -5.5, 0.5, 11, 11, 9)                             # 背の丸い盛り上がり
    m.box(loin, BELLY, -4.5, 4.6, 1.0, 9, 1.2, 8)
    plates(chest, -5.2, 5.2, -10, 0.5, -4.8, 4, 4, -16, 1.0)
    plates(loin, -5.8, 5.8, 0.5, 9.5, -5.8, 4, 4, -16, -1.0)
    crest = m.part(loin, (0, -6.8, 3), name='crest')
    for (z, h) in ((-6, 2.6), (-3, 3.4), (0, 3.8), (3, 3.2)):                 # 背の瓦の立ち鱗(瓦の列)
        m.box(crest, TILE2, -1.8, -h, -0.6, 3.6, h, 1.2, off=(0, 0, z), rot=(rad(-25), 0, 0))
        m.box(crest, TRIM, -1.9, -h - 0.4, -0.65, 3.8, 0.6, 1.3, off=(0, 0, z), rot=(rad(-25), 0, 0))
    for s_, sx in (('l', 1), ('r', -1)):
        sc = m.part(chest, (sx * 4.6, -1.0, -7.0), (rad(-20), 0, 0), name='scapula_f' + s_)
        m.box(sc, KER, -1.0 if sx > 0 else -1.6, -1.0, -2.0, 2.6, 5, 4)
        arm = m.part(sc, (0, 4.0, 0), (rad(55), 0, 0), name='arm_f' + s_)
        m.box(arm, KER, -1.5, -0.5, -1.5, 3, 4.0, 3)
        plates(arm, -1.6, 1.6, -1.6, 1.6, 0.2, 1, 1, -5)
        fa = m.part(arm, (0, 3.8, 0), (rad(-40), 0, 0), name='forearm_f' + s_)
        m.box(fa, KER_D, -1.3, -0.2, -1.3, 2.6, 3.6, 2.6)
        pa = m.part(fa, (0, 3.4, 0), (rad(-6), 0, 0), name='pastern_f' + s_)
        m.box(pa, KER_D, -1.2, -0.2, -1.2, 2.4, 1.6, 2.4)
        paw = m.part(pa, (0, 1.8, 0), (rad(6), 0, 0), name='paw_f' + s_)
        m.box(paw, KER_D, -1.6, -0.9, -2.0, 3.2, 1.6, 3.2)                   # 拳を握って歩く
        for xx in (-1.0, 0.0, 1.0):
            m.box(paw, CLAW, xx - 0.35, -1.2, -2.6, 0.7, 2.0, 0.9, rot=(rad(30), 0, 0))     # 大きな爪(内へ曲げる)
        th = m.part(loin, (sx * 4.0, 1.0, 7.0), (rad(-25), 0, 0), name='thigh_h' + s_)
        m.box(th, KER, -1.8, -1.5, -2.2, 3.6, 6, 4.4)
        sh = m.part(th, (0, 4.8, 0), (rad(62), 0, 0), name='shin_h' + s_)
        m.box(sh, KER, -1.3, -0.2, -1.3, 2.6, 4.0, 2.6)
        hk = m.part(sh, (0, 3.8, 0), (rad(-40), 0, 0), name='hock_h' + s_)
        m.box(hk, KER_D, -1.2, -0.2, -1.2, 2.4, 2.2, 2.4)
        pw = m.part(hk, (0, 2.4, 0), (rad(4), 0, 0), name='paw_h' + s_)
        m.box(pw, KER_D, -1.5, -0.9, -2.4, 3.0, 1.6, 3.8)
        m.box(pw, CLAW, -1.3, -0.5, -3.0, 2.6, 0.8, 0.8)
    neck = m.part(chest, (0, 0.0, -10), (rad(10), 0, 0), name='neck')
    m.box(neck, KER, -3.2, -3.2, -3.0, 6.4, 6.0, 3.4)
    plates(neck, -3.4, 3.4, -3.0, 0.4, -3.2, 2, 3, -14)
    head = m.part(neck, (0, 0.8, -2.8), (rad(12), 0, 0), name='head')
    m.box(head, KER, -2.2, -2.2, -4.5, 4.4, 4.0, 4.6)                        # 小さな円錐の頭
    m.box(head, KER_D, -1.3, -1.2, -8.0, 2.6, 2.4, 3.6)
    m.box(head, KER_D, -0.8, -0.6, -9.2, 1.6, 1.4, 1.3)
    plates(head, -2.3, 2.3, -4.5, 0.0, -2.2, 2, 2, -12)
    for sx in (-1, 1):
        ear = m.part(head, (sx * 2.1, -1.4, -0.8), name='ear_' + ('l' if sx > 0 else 'r'))
        m.box(ear, KER_D, -0.4, -0.6, -0.4, 0.8, 0.9, 0.8)
    jaw = m.part(head, (0, 1.6, -7.0), name='jaw')
    m.box(jaw, KER_D, -0.9, 0, -2.0, 1.8, 0.6, 2.2)
    m.box(jaw, TONGUE, -0.25, 0.1, -4.5, 0.5, 0.3, 2.6)                     # 長い舌の先
    t1 = m.part(loin, (0, -1.5, 9.5), (rad(30), 0, 0), name='tail1')
    m.box(t1, KER, -3.4, -3.0, 0, 6.8, 5.6, 7)                               # 太い尾
    plates(t1, -3.6, 3.6, 0, 7, -3.0, 3, 3, -16)
    t2 = m.part(t1, (0, 0.5, 6.8), (rad(10), 0, 0), name='tail2')
    m.box(t2, KER, -2.4, -2.2, 0, 4.8, 4.0, 7)
    plates(t2, -2.6, 2.6, 0, 7, -2.2, 3, 2, -16)
    m.box(t2, TRIM, -0.8, -0.8, 6.6, 1.6, 1.6, 1.4)
    decals = [(EYE, head, -2.3, -1.0, -3.6, 0.4, 0.7, 0.7), (EYE, head, 1.9, -1.0, -3.6, 0.4, 0.7, 0.7)]
    return m, mats, 9.0, decals


PANGOLIN_K = 1.25


def tile_pangolin():
    return scale_model(tile_pangolin_base(), PANGOLIN_K)


def tile_pangolin_anims():
    """瓦鱗の大穿山甲の動き。歩き・走り・反応は角猪の動き(同じ骨の名前)。gore = 前足の爪の掻き上げ、charge = 丸まって転がる(頭と脚をしまい、尾で包んで回る)、
    bristle = 丸まって瓦を逆立てる(守り)、rear = 後ろ脚で立ち、尾で支えて体ごと叩きつける、tail = 尾の薙ぎ払い(後ろの扇)、
    scales = 体を震わせて瓦の鱗を撒く、dig = 前足で砂を掻き飛ばす、rampage = 3 度続けて転がる(第二形態。回り方は charge と同じ)、roar = 咆哮。"""
    mob = 'tile_pangolin'
    a, gaits, checks, pts = boar_anims(mob, tile_pangolin_base, stride=0.8)
    rest = pose_at(a['idle'], 0.0)
    ball = P(chest=(40, 0, 0), loin=(-30, 0, 0), neck=(80, 0, 0), head=(60, 0, 0), tail1=(120, 0, 0), tail2=(70, 0, 0),
             arm_fl=(-80, 0, 0), arm_fr=(-80, 0, 0), thigh_hl=(60, 0, 0), thigh_hr=(60, 0, 0), body_p=(0, -2.5, 0))

    def roll(name):
        w, ac, rc = MOVES[mob][name]
        tw = w * time_k(mob)
        return keyed(mob, name, rest, ball, ball, hit=0.0,
                     shake=lambda t: P(body=(-720.0 * max(0.0, t * 20 - tw) / 20.0 if t * 20 > tw else 0.0, 0, 0)))
    a['charge'] = roll('charge')
    a['rampage'] = roll('rampage')
    a['bristle'] = keyed(mob, 'bristle', rest, ball, ball, hit=0.0, shake=lambda t: P(crest_s=(1.3, 1.6, 1.3)))
    a['rear'] = keyed(mob, 'rear', rest, P(body=(-55, 0, 0), body_p=(0, 3.0, 3.0), tail1=(40, 0, 0), tail2=(20, 0, 0), arm_fl=(-60, 0, -20), arm_fr=(-60, 0, 20), neck=(-10, 0, 0)),
                      P(body=(12, 0, 0), body_p=(0, -1.5, 0), arm_fl=(30, 0, 0), arm_fr=(30, 0, 0), neck=(10, 0, 0)), hit=0.25)
    a['tail'] = keyed(mob, 'tail', rest, P(body=(0, 40, 0), tail1=(0, -40, 0), tail2=(0, -30, 0)), P(body=(0, -60, 0), tail1=(0, 50, 0), tail2=(0, 40, 0)), hit=0.25)
    a['scales'] = keyed(mob, 'scales', rest, P(chest=(8, 0, 0), crest_s=(1.2, 1.4, 1.2)), P(crest_s=(1.3, 1.6, 1.3)), hit=0.15,
                        shake=lambda t: P(body=(0, 0, 9 * S(t, 0.15)), loin=(0, 8 * S(t, 0.15, ph=0.05), 0)))
    a['dig'] = keyed(mob, 'dig', rest, P(chest=(16, 0, 0), arm_fl=(-50, 0, 0), arm_fr=(-50, 0, 0), neck=(26, 0, 0), body_p=(0, -1.0, 0)),
                     P(chest=(-4, 0, 0), arm_fl=(70, 0, 0), arm_fr=(70, 0, 0), neck=(-6, 0, 0)), hit=0.2,
                     shake=lambda t: P(arm_fl=(50 * S(t, 0.2), 0, 0), arm_fr=(-50 * S(t, 0.2), 0, 0)))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(chest=(-12, 0, 0), neck=(-34, 0, 0), head=(-20, 0, 0), jaw=(30, 0, 0), crest_s=(1.2, 1.4, 1.2)), hit=0.25,
                      shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12))))
    return scale_anims((a, gaits, checks, pts), PANGOLIN_K)


MOVES['tile_pangolin'] = {'gore': (10, 4, 12), 'charge': (16, 28, 30), 'bristle': (6, 50, 8), 'rear': (22, 4, 22), 'tail': (14, 4, 14),
                          'scales': (16, 20, 12), 'dig': (14, 6, 14), 'rampage': (20, 70, 34), 'roar': (0, 30, 10)}
BOUNDS['tile_pangolin'] = tuple(int(math.ceil(v * BOSS_GROW)) for v in (3, 3))
BOSS_SCALE['tile_pangolin'] = PANGOLIN_K * BOSS_GROW
MOBS['tile_pangolin'] = ((lambda: scale_model(tile_pangolin(), BOSS_GROW)), (lambda: scale_anims(tile_pangolin_anims(), BOSS_GROW)), 'charge')


def soul_crocodile_base():
    """灯骸の大鰐(ノクトの中ボス。死者の都と操り人形の館。元の大きさ)。骨の名前は角猪と同じ(歩きと反応は角猪の動き)。
    実物のワニ(調べた事): 体は低く長く、脚は横へ張り出す(腹を浮かせて歩く高歩きもする)。背は骨の板(鱗板)が列に並び、尾は横に平たく、
    付け根に 2 列の鶏冠が立つ。目と鼻の穴は頭の上にあり、水から目だけ出して待ち伏せる。顎は長く、上下の歯が噛み合う。
    獲物を咥えて体ごと回る「死の回転」で肉を引きちぎる。短い間なら駆ける。
    借りた考え(形・名前は写さない): モンスターハンターの海の竜は、体ごと回って周りを薙ぎ、口から光の球を吐く。
    顎の強い獣竜は踏み込んで噛みつく → 噛みつき、体ごとの回転、口からの魂の球にする。
    ファンタジーの姿(コンセプト「沈んだ都の堀に棲んでいた主。死んでも館の操り師の糸に繋がれ、都の魂を体に溜めて動き続ける」):
    後ろ半分の肉が朽ちて肋骨が剥き出しになり、その籠の中に魂の灯(青白く光る)が溜まる。背の鱗板は死者の都の小さな墓標に置き換わり、
    顎と脚から操り糸(白い糸)が垂れる。尾の先は骨の塊に灯籠が下がる。目は魂の光。crest = 肋骨の籠の魂の灯(怒ると膨らむ)。"""
    m = Model()
    HIDE, HIDE_D, BELLY, BONE_, TOOTH, STONE_, SOUL, SOUL2, EYE, STRING, LANT = range(11)
    mats = {HIDE: ('hide', (62, 72, 52)), HIDE_D: ('hide', (40, 48, 36)), BELLY: ('skin', (150, 150, 112)), BONE_: ('bone', (206, 198, 172)),
            TOOTH: ('bone', (232, 226, 206)), STONE_: ('stone', (110, 112, 108)), SOUL: ('glow', (120, 232, 240)), SOUL2: ('glow', (190, 250, 255)),
            EYE: ('glow', (150, 240, 255)), STRING: ('cloth', (230, 230, 222)), LANT: ('gold', (70, 64, 52))}
    body = m.part(m.root, (0, 16.2, 0), name='body')
    chest = m.part(body, (0, 0, 0), name='chest')
    loin = m.part(body, (0, 0, 0), name='loin')
    m.box(chest, HIDE, -5, -3.5, -11, 10, 7, 11.5)
    m.box(chest, BELLY, -4.2, 3.0, -10.5, 8.4, 0.8, 10.5)
    for i, z in enumerate((-9.5, -6.5, -3.5, -0.5)):                         # 背の墓標の鱗板(2 列)
        for sx in (-1, 1):
            h = 2.2 + (i % 2) * 0.8
            m.box(chest, STONE_, -0.9, -h, -0.5, 1.8, h, 1.0, off=(sx * 2.2, -3.4, z), rot=(rad(-8), 0, sx * rad(6)))
            m.box(chest, STONE_, -0.6, -h - 0.5, -0.5, 1.2, 0.5, 1.0, off=(sx * 2.2, -3.4, z), rot=(rad(-8), 0, sx * rad(6)))
    # 後ろ半分: 朽ちた肋骨の籠(背骨と肋骨)
    m.box(loin, BONE_, -0.8, -3.6, 0.5, 1.6, 1.4, 10)                          # 背骨
    m.box(loin, HIDE_D, -3.5, 1.5, 0.5, 7, 1.6, 9)                             # 腹の残りの皮
    for z in (1.5, 3.5, 5.5, 7.5):
        for sx in (-1, 1):
            m.box(loin, BONE_, -0.4, -0.4, -0.4, 0.8, 5.8, 0.8, off=(sx * 3.6, -3.0, z), rot=(0, 0, sx * rad(-12)))
            m.box(loin, BONE_, -0.4, -0.4, -0.4, 2.8, 0.8, 0.8, off=(sx * 0.8 if sx > 0 else -3.6, -3.2, z))
    crest = m.part(loin, (0, -0.5, 5), name='crest')
    for (x, y, z, w) in ((0, 0, -2.5, 3.4), (-1.0, 0.8, 0.5, 2.8), (1.2, -0.4, 2.5, 2.6)):   # 籠の中の魂の灯
        m.box(crest, SOUL, -w / 2, -w / 2, -w / 2, w, w, w, off=(x, y, z))
        m.box(crest, SOUL2, -w / 4, -w / 4, -w / 4, w / 2, w / 2, w / 2, off=(x, y, z))
    for s_, sx in (('l', 1), ('r', -1)):
        sc = m.part(chest, (sx * 5.0, -0.5, -8.0), (rad(-15), 0, 0), name='scapula_f' + s_)
        m.box(sc, HIDE, -1.0 if sx > 0 else -1.8, -1.0, -1.6, 2.8, 3.5, 3.2)
        arm = m.part(sc, (sx * 0.8, 2.6, 0), (rad(55), 0, 0), name='arm_f' + s_)
        m.box(arm, HIDE, -1.4, -0.5, -1.4, 2.8, 3.4, 2.8)
        fa = m.part(arm, (0, 3.2, 0), (rad(-40), 0, 0), name='forearm_f' + s_)
        m.box(fa, HIDE_D, -1.2, -0.2, -1.2, 2.4, 3.2, 2.4)
        m.box(fa, STRING, -0.15, 0, -0.15, 0.3, 4.0, 0.3, off=(sx * 1.2, -3.0, 0))      # 操り糸
        pa = m.part(fa, (0, 3.0, 0), (rad(-6), 0, 0), name='pastern_f' + s_)
        m.box(pa, HIDE_D, -1.0, -0.2, -1.0, 2.0, 1.4, 2.0)
        paw = m.part(pa, (0, 1.6, 0), (rad(6), 0, 0), name='paw_f' + s_)
        m.box(paw, HIDE_D, -1.6, -0.9, -2.4, 3.2, 1.6, 3.6)
        for xx in (-1.1, 0.0, 1.1):
            m.box(paw, BONE_, xx - 0.25, -0.4, -3.0, 0.5, 0.7, 0.8)
        th = m.part(loin, (sx * 4.0, 1.0, 8.0), (rad(-25), 0, 0), name='thigh_h' + s_)
        m.box(th, BONE_, -0.8, -1.2, -0.8, 1.6, 4.6, 1.6)                       # 朽ちた後ろ脚は骨
        m.box(th, HIDE_D, -1.6, -1.4, -1.8, 3.2, 2.4, 3.6)
        sh = m.part(th, (0, 4.0, 0), (rad(62), 0, 0), name='shin_h' + s_)
        m.box(sh, BONE_, -0.7, -0.2, -0.7, 1.4, 3.8, 1.4)
        hk = m.part(sh, (0, 3.6, 0), (rad(-40), 0, 0), name='hock_h' + s_)
        m.box(hk, BONE_, -0.7, -0.2, -0.7, 1.4, 2.2, 1.4)
        pw = m.part(hk, (0, 2.3, 0), (rad(4), 0, 0), name='paw_h' + s_)
        m.box(pw, BONE_, -1.4, -0.7, -2.6, 2.8, 1.2, 3.8)
    neck = m.part(chest, (0, 0.0, -11), (rad(6), 0, 0), name='neck')
    m.box(neck, HIDE, -3.8, -3.0, -3.0, 7.6, 6.0, 3.4)
    head = m.part(neck, (0, 0.4, -2.8), (rad(4), 0, 0), name='head')
    m.box(head, HIDE, -3.4, -2.8, -5.0, 6.8, 4.4, 5.4)                        # 頭(目と鼻は上)
    m.box(head, HIDE_D, -2.4, -1.8, -14.0, 4.8, 2.6, 9.2)                     # 長い上顎
    m.box(head, HIDE_D, -1.4, -2.3, -14.0, 2.8, 0.6, 1.4)                     # 鼻の盛り上がり
    for i in range(7):                                                        # 上の歯(噛み合わせ)
        z = -13.4 + i * 1.3
        for sx in (-1, 1):
            m.box(head, TOOTH, -0.25, 0, -0.25, 0.5, 0.9, 0.5, off=(sx * 2.2, 0.7, z))
    for sx in (-1, 1):
        m.box(head, HIDE_D, -1.0, -1.0, -1.0, 2.0, 1.4, 2.0, off=(sx * 2.2, -2.9, -3.0))   # 目の盛り上がり
        ear = m.part(head, (sx * 2.8, -1.8, -0.6), name='ear_' + ('l' if sx > 0 else 'r'))
        m.box(ear, HIDE_D, -0.5, -0.4, -0.5, 1.0, 0.8, 1.0)
    jaw = m.part(head, (0, 1.6, -4.4), name='jaw')
    m.box(jaw, BELLY, -2.2, 0, -9.6, 4.4, 1.4, 9.8)
    for i in range(6):
        z = -9.0 + i * 1.4
        for sx in (-1, 1):
            m.box(jaw, TOOTH, -0.25, -0.8, -0.25, 0.5, 0.9, 0.5, off=(sx * 2.0, 0, z))
    for (x, z, ln) in ((-1.5, -6.0, 5.0), (1.0, -3.5, 6.5), (0.0, -8.5, 4.0)):
        m.box(jaw, STRING, -0.15, 0, -0.15, 0.3, ln, 0.3, off=(x, 1.2, z))     # 顎から垂れる操り糸
    t1 = m.part(loin, (0, -1.5, 10.5), (rad(-4), 0, 0), name='tail1')
    m.box(t1, BONE_, -0.9, -0.9, 0, 1.8, 1.8, 9)                              # 尾の骨(肉は削げた)
    m.box(t1, HIDE_D, -1.8, -1.6, 4.0, 3.6, 3.4, 5.0)
    for z in (1.5, 4.5, 7.5):
        m.box(t1, STONE_, -0.4, -2.4, -0.4, 0.8, 1.6, 0.8, off=(0, 0, z))
    t2 = m.part(t1, (0, 0, 8.8), (rad(2), 0, 0), name='tail2')
    m.box(t2, HIDE_D, -1.3, -1.2, 0, 2.6, 2.6, 7)
    m.box(t2, BONE_, -1.6, -1.6, 6.4, 3.2, 3.2, 2.4)                          # 尾の先の骨の塊
    m.box(t2, LANT, -0.9, 1.4, 7.0, 1.8, 2.2, 1.8)                            # 下がる灯籠
    m.box(t2, SOUL, -0.6, 1.7, 7.3, 1.2, 1.6, 1.2)
    decals = [(EYE, head, -3.25, -3.1, -3.6, 0.4, 0.8, 0.8), (EYE, head, 2.85, -3.1, -3.6, 0.4, 0.8, 0.8)]
    return m, mats, 9.0, decals


CROC_K = 1.2


def soul_crocodile():
    return scale_model(soul_crocodile_base(), CROC_K)


def soul_crocodile_anims():
    """灯骸の大鰐の動き。歩き・走り・反応は角猪の動き(同じ骨の名前)。gore = 踏み込んで噛みつく、charge = 腹で滑る突進、bristle = 籠の魂を膨らませて守る、
    roll = 体ごとの死の回転(2 回り)、tail = 尾の薙ぎ払い(後ろ)、spit = 口から魂の球、wail = 籠の魂が泣く(体を反らせる)、souls = 魂を放つ(第二形態)、roar = 咆哮。"""
    mob = 'soul_crocodile'
    a, gaits, checks, pts = boar_anims(mob, soul_crocodile_base, stride=0.6)
    rest = pose_at(a['idle'], 0.0)
    a['gore'] = keyed(mob, 'gore', rest, P(neck=(-14, 0, 0), jaw=(40, 0, 0), body_p=(0, 0, 1.5)), P(neck=(8, 0, 0), jaw=(0, 0, 0), body_p=(0, 0, -3.0)), hit=0.2)
    a['charge'] = keyed(mob, 'charge', rest, P(body_p=(0, -1.2, 0), arm_fl=(-60, 0, 0), arm_fr=(-60, 0, 0), thigh_hl=(60, 0, 0), thigh_hr=(60, 0, 0), neck=(-6, 0, 0)),
                        P(body_p=(0, -2.0, 0), arm_fl=(70, 0, 0), arm_fr=(70, 0, 0), thigh_hl=(70, 0, 0), thigh_hr=(70, 0, 0), jaw=(20, 0, 0)), hit=0.0,
                        shake=lambda t: P(body=(0, 8 * S(t, 0.3), 0), tail1=(0, -14 * S(t, 0.3), 0)))
    a['bristle'] = keyed(mob, 'bristle', rest, P(crest_s=(1.3, 1.3, 1.3), body_p=(0, -0.8, 0)), P(crest_s=(1.5, 1.5, 1.5)), hit=0.0,
                         shake=lambda t: P(crest=(0, 0, 3 * S(t, 0.2))))
    w, ac, rc = MOVES[mob]['roll']
    tw = w * time_k(mob)
    a['roll'] = keyed(mob, 'roll', rest, P(jaw=(30, 0, 0), arm_fl=(-40, 0, 0), arm_fr=(-40, 0, 0)), P(jaw=(0, 0, 0)), hit=0.0,
                      shake=lambda t: P(body=(0, 0, -720.0 * min(1.0, max(0.0, (t * 20 - tw) / ac)))))
    a['tail'] = keyed(mob, 'tail', rest, P(body=(0, 40, 0), tail1=(0, -40, 0), tail2=(0, -30, 0)), P(body=(0, -60, 0), tail1=(0, 55, 0), tail2=(0, 45, 0)), hit=0.25)
    a['spit'] = keyed(mob, 'spit', rest, P(neck=(16, 0, 0), jaw=(10, 0, 0), crest_s=(1.2, 1.2, 1.2)), P(neck=(-12, 0, 0), jaw=(45, 0, 0)), hit=0.15)
    a['wail'] = keyed(mob, 'wail', rest, P(chest=(8, 0, 0), crest_s=(1.3, 1.3, 1.3)), P(chest=(-16, 0, 0), neck=(-30, 0, 0), jaw=(40, 0, 0), crest_s=(1.7, 1.7, 1.7)), hit=0.2,
                      shake=lambda t: P(crest=(0, 6 * S(t, 0.15), 0)))
    a['souls'] = keyed(mob, 'souls', rest, P(chest=(10, 0, 0), crest_s=(1.4, 1.4, 1.4)), P(chest=(-10, 0, 0), neck=(-24, 0, 0), jaw=(35, 0, 0), crest_s=(1.8, 1.8, 1.8)), hit=0.2,
                       shake=lambda t: P(body=(0, 0, 3 * S(t, 0.1))))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(chest=(-10, 0, 0), neck=(-28, 0, 0), jaw=(45, 0, 0), crest_s=(1.3, 1.3, 1.3)), hit=0.25,
                      shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12))))
    return scale_anims((a, gaits, checks, pts), CROC_K)


MOVES['soul_crocodile'] = {'gore': (10, 4, 12), 'charge': (18, 22, 30), 'bristle': (6, 50, 8), 'roll': (14, 24, 22), 'tail': (14, 4, 14),
                           'spit': (16, 14, 14), 'wail': (24, 4, 20), 'souls': (22, 26, 18), 'roar': (0, 30, 10)}
BOUNDS['soul_crocodile'] = tuple(int(math.ceil(v * BOSS_GROW)) for v in (4, 2))
BOSS_SCALE['soul_crocodile'] = CROC_K * BOSS_GROW
MOBS['soul_crocodile'] = ((lambda: scale_model(soul_crocodile(), BOSS_GROW)), (lambda: scale_anims(soul_crocodile_anims(), BOSS_GROW)), 'roll')



# ================================================================== カルムの上へ登るダンジョン「倒れかけた巨像」の主「緑青浴びの大髭鷲」(2026-11-29)
VULTURE_K = 2.3        # 火の羽の禿鷲の骨組みの × 2.3(さらにボスの 1.5)


def bronze_vulture_base():
    """緑青浴びの大髭鷲(カルムの倒れかけた巨像の冠に巣くう主。Lv30)。骨の名前は火の羽の禿鷲と同じ(二足と翼の動きの約束)。
    調べた事(2026-11-29 に Web で調査):
    - モチーフの実物 = ヒゲワシ(ラマーガイヤー)。食べ物の 7〜9 割が骨という唯一の脊椎動物。大きな骨は高く持ち上げて岩場へ落として割り、髄を食べる。
      翼は 2.5m を超える暗い灰色、嘴の下に黒い髭の房、目は赤い輪に囲まれ、目から嘴へ黒い帯(仮面)。胸・首・頭は本来は白いが、
      鉄の酸化物を含む泉や赤土で自ら水浴び・砂浴びをして赤茶に染める(染め方の濃さは年齢と強さの印)。崖の高い所に巣を作る。
    - モンハンの近いモンスター = セルレギオス(体を覆う刃の鱗を飛ばして出血させ、落ちた鱗は地面に残って踏むと切れる。空へ跳んで後ろ脚で蹴る、
      尾を軸に回って爪で薙ぐ)。考え方だけ借りる: 刃の羽を投げて地面に残す・跳んで蹴る・尾で回る。形・名前・絵は写さない。
    コンセプト(巨像の冠に何百年も巣くい、像の緑青で砂浴びを続けてきた): 赤土ではなく像の緑青で染まった胸と首。風切羽と尾羽は、浴び続けた
    青銅が羽に食い込んで刃の板になった(翼の外の半分が重ねた青銅の刃。遠目に分かる大きさ)。頭には像の冠の欠片を組み込んだ青銅の羽冠。
    目の赤い輪は光る(_glowmask)。骨を落とす代わりに、像から剥がした青銅の塊を高くから落とす。
    骨: body > thigh > shin > foot、body > torso > neck > head > beak、torso > wing > wing_mid > wing_tip、body > tail、head > crest。"""
    m = Model()
    (SLATE, SLATE2, VERD, VERD2, PALE, MASK, BEAK, LEG, CLAW, EYE, RING, BRONZE, BRONZE2, EDGE, BEARD) = range(15)
    mats = {SLATE: ('fur', (58, 62, 70)), SLATE2: ('fur', (40, 42, 50)), VERD: ('fur', (92, 156, 128)), VERD2: ('fur', (64, 118, 98)),
            PALE: ('fur', (214, 206, 186)), MASK: ('fur', (26, 24, 28)), BEAK: ('bone', (150, 150, 140)), LEG: ('hide', (120, 140, 126)),
            CLAW: ('bone', (36, 34, 36)), EYE: ('eye', (250, 236, 200)), RING: ('glow', (240, 70, 50)), BRONZE: ('metal', (84, 160, 130)),
            BRONZE2: ('metal', (58, 120, 98)), EDGE: ('metal', (196, 150, 84)), BEARD: ('fur', (30, 28, 30))}
    body = m.part(m.root, (0, 12.0, 0), name='body')
    m.box(body, SLATE, -3.4, -2.6, -1.2, 6.8, 5.2, 6.4)                     # 腰と腹(ずんぐり)
    m.box(body, VERD2, -3.0, 1.8, -1.0, 6.0, 1.0, 5.6)                     # 腹(染まった羽)
    for s_, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 2.4, 1.5, 1.5), (rad(-35), 0, 0), name='thigh_' + s_)
        m.box(th, VERD, -1.7, -0.8, -1.7, 3.4, 4.6, 3.4)                   # 羽の脛当て(ズボンのように厚い)
        m.box(th, VERD2, -1.8, 2.8, -1.8, 3.6, 1.0, 3.6)
        sh = m.part(th, (0, 4.0, 0), (rad(55), 0, 0), name='shin_' + s_)
        m.box(sh, LEG, -0.8, -0.2, -0.8, 1.6, 5.0, 1.6)
        for k in range(4):                                                 # 鱗の段
            m.box(sh, BRONZE2, -0.9, 0.6 + k * 1.1, -0.9, 1.8, 0.3, 1.8)
        ft = m.part(sh, (0, 4.8, 0), (rad(-20), 0, 0), name='foot_' + s_)
        for (zz, xx, ln) in ((-1, -1.0, 3.4), (-1, 0.0, 3.9), (-1, 1.0, 3.4)):
            m.box(ft, LEG, xx - 0.45, -0.5, zz - ln, 0.9, 0.9, ln)
            m.box(ft, CLAW, xx - 0.35, -0.3, zz - ln - 1.1, 0.7, 0.7, 1.1)     # 鉤爪
            m.box(ft, CLAW, xx - 0.25, 0.2, zz - ln - 1.5, 0.5, 0.5, 0.5)
        m.box(ft, LEG, -0.45, -0.5, 0.0, 0.9, 0.9, 1.8)
        m.box(ft, CLAW, -0.35, -0.3, 1.8, 0.7, 0.7, 1.0)
    torso = m.part(body, (0, -1.5, 0), (rad(-28), 0, 0), name='torso')
    m.box(torso, SLATE, -3.8, -3.6, -9.5, 7.6, 7.2, 10.0)                  # 胸と背
    m.box(torso, VERD, -3.4, 2.4, -9.2, 6.8, 1.6, 8.6)                     # 胸(緑青に染まる)
    m.box(torso, VERD, -3.9, -1.0, -10.4, 7.8, 4.6, 2.0)                   # 胸の膨らみ
    for r_, y_ in enumerate((-0.6, 1.0, 2.6)):                             # 胸の羽の段(鱗のように)
        for k in range(4):
            m.box(torso, VERD2, -3.3 + k * 1.8 + (0.9 if r_ % 2 else 0), y_, -10.6, 1.4, 0.5, 0.4)
    for k in range(5):                                                     # 背の青銅の刃(肩羽が刃になる)
        m.box(torso, BRONZE2, -3.0 + k * 1.5, -4.2, -7.5 + k * 0.3, 1.0, 0.8, 5.5)
        m.box(torso, EDGE, -2.9 + k * 1.5, -4.5, -2.4 + k * 0.3, 0.8, 0.4, 0.6)
    neck = m.part(torso, (0, -1.0, -10.5), (rad(-35), 0, 0), name='neck')
    m.box(neck, VERD, -1.8, -1.8, -5.2, 3.6, 3.6, 5.8)                      # 羽のある首(太い。禿鷲と違う)
    m.box(neck, VERD2, -2.0, -1.2, -1.6, 4.0, 3.0, 1.6)
    head = m.part(neck, (0, 0, -5.0), (rad(55), 0, 0), name='head')
    m.box(head, PALE, -2.0, -2.2, -3.6, 4.0, 3.6, 4.2)                      # 頭(淡い)
    m.box(head, VERD, -2.1, -2.4, -0.2, 4.2, 3.8, 1.0)
    for sx in (-1, 1):                                                     # 目から嘴への黒い帯(仮面)
        m.box(head, MASK, sx * 2.0 - (0.3 if sx > 0 else 0), -1.4, -3.8, 0.3, 0.9, 2.6)
    beak = m.part(head, (0, -0.4, -3.6), name='beak')
    m.box(beak, BEAK, -0.9, -0.8, -3.6, 1.8, 1.7, 3.6)
    m.box(beak, BEAK, -0.7, 0.5, -3.9, 1.4, 1.4, 1.0)                       # 鉤
    m.box(beak, CLAW, -0.5, 1.5, -3.7, 1.0, 0.7, 0.6)
    for k in range(3):                                                     # 嘴の下の髭(黒い房。先は青銅の針金)
        xx = -0.7 + k * 0.7
        m.box(beak, BEARD, xx - 0.25, 0.8, -1.6, 0.5, 2.4 - 0.3 * abs(k - 1), 0.5)
        m.box(beak, EDGE, xx - 0.2, 3.1 - 0.3 * abs(k - 1), -1.6, 0.4, 0.5, 0.4)
    crest = m.part(head, (0, -2.2, -1.0), name='crest')                    # 冠の欠片を組んだ羽冠(像の冠の 8 つの塔の名残)
    m.box(crest, BRONZE2, -2.2, -0.6, -1.6, 4.4, 0.8, 3.6)
    for k, (xx, zz, hh) in enumerate(((-1.8, -1.2, 2.2), (-0.6, -1.6, 2.8), (0.6, -1.6, 2.8), (1.8, -1.2, 2.2), (-1.4, 0.8, 1.8), (1.4, 0.8, 1.8))):
        m.box(crest, BRONZE if k % 2 else BRONZE2, xx - 0.45, -0.6 - hh, zz - 0.45, 0.9, hh, 0.9)
        m.box(crest, EDGE, xx - 0.3, -0.9 - hh, zz - 0.3, 0.6, 0.4, 0.6)
    for s_, sx in (('l', 1), ('r', -1)):                                    # 翼(広げた形。外の半分が青銅の刃)
        w1 = m.part(torso, (sx * 3.5, -2.8, -6.8), name='wing_' + s_)
        x0 = 0 if sx > 0 else -6.5
        m.box(w1, SLATE, x0, -0.8, -1.6, 6.5, 1.6, 6.4)                     # 雨覆
        m.box(w1, VERD2, x0, -0.9, -1.8, 6.5, 0.4, 2.0)                     # 前縁(染まる)
        m.box(w1, SLATE2, x0, -0.6, 4.8, 6.5, 1.0, 2.4)
        w2 = m.part(w1, (sx * 6.5, 0, 0), name='wing_mid_' + s_)
        x1 = 0 if sx > 0 else -7.5
        m.box(w2, SLATE, x1, -0.7, -1.6, 7.5, 1.4, 5.4)
        for i in range(5):                                                 # 次列風切: 青銅の刃が重なる(後ろへ長く)
            xx = x1 + i * 1.5
            m.box(w2, BRONZE if i % 2 else BRONZE2, xx, -0.5, 3.6, 1.3, 0.6, 4.6 - 0.2 * i)
            m.box(w2, EDGE, xx + 0.15, -0.55, 8.2 - 0.2 * i, 1.0, 0.5, 0.5)
        w3 = m.part(w2, (sx * 7.5, 0, 0), name='wing_tip_' + s_)
        for i in range(6):                                                 # 初列風切: 指のように分かれた刃
            ln = 9.5 - i * 0.9
            zz = -1.4 + i * 1.5
            m.box(w3, SLATE2, 0 if sx > 0 else -ln * 0.4, -0.45, zz, ln * 0.4, 0.9, 1.2)
            m.box(w3, BRONZE if i % 2 else BRONZE2, (ln * 0.4 if sx > 0 else -ln), -0.4, zz + 0.1, ln * 0.6, 0.8, 1.0)
            m.box(w3, EDGE, (ln - 0.6 if sx > 0 else -ln), -0.45, zz + 0.2, 0.6, 0.7, 0.8)
    tail = m.part(body, (0, -1.0, 4.6), (rad(-12), 0, 0), name='tail')
    m.box(tail, SLATE2, -3.2, -0.5, 0, 6.4, 1.0, 4.0)
    for i, xx in enumerate((-2.6, -1.3, 0.0, 1.3, 2.6)):                   # 楔の形の長い尾(刃)
        ln = 6.5 - abs(i - 2) * 1.0
        m.box(tail, BRONZE if i % 2 else BRONZE2, xx - 0.6, -0.4, 4.0, 1.2, 0.8, ln)
        m.box(tail, EDGE, xx - 0.45, -0.45, 4.0 + ln, 0.9, 0.7, 0.6)
    ground_biped(m, body, 0.4)
    decals = [(RING, head, -2.1, -1.5, -3.0, 0.3, 1.0, 1.0), (RING, head, 1.8, -1.5, -3.0, 0.3, 1.0, 1.0),
              (EYE, head, -2.15, -1.3, -2.8, 0.3, 0.6, 0.6), (EYE, head, 1.85, -1.3, -2.8, 0.3, 0.6, 0.6),
              (VERD, torso, -3.2, 3.9, -8.5, 6.4, 0.4, 7.0)]
    return m, mats, 9.0, decals


def bronze_vulture():
    return scale_model(bronze_vulture_base(), VULTURE_K)


def bronze_vulture_anims():
    """緑青浴びの大髭鷲の動き。地上は翼をたたんで首を低く歩く(禿鷲と同じ歩き)。空は大きくゆっくりはばたく。
    技: peck = 首を引いて振り下ろす啄み、rake = 跳んで両脚の爪で蹴る、wing = 片翼を打ち振る(両側)、blades = 翼を前へ打ち振って刃の羽を飛ばす、
    gust = 翼を大きく広げて打ち下ろす突風、drop = 舞い上がって青銅の塊を落とし、降りて踏ん張る、dive = 舞い上がって狙い、翼をたたんで急降下(着いて嘴が刺さって隙)、
    bath = 緑青の砂浴び(体を伏せて翼を震わせる。第二形態)、spin = 尾を軸に回って爪で薙ぐ、roar = 咆哮。"""
    mob = 'bronze_vulture'
    bp = Biped(Skel(bronze_vulture_base()[0]), heel=1.6, ball=3.0)

    def fold(pose, c=1.0):
        pose.r('wing_l', y=80 * c, z=-10 * c).r('wing_r', y=-80 * c, z=10 * c)
        pose.r('wing_mid_l', y=-160 * c).r('wing_mid_r', y=160 * c)
        pose.r('wing_tip_l', y=165 * c).r('wing_tip_r', y=-165 * c)
        return pose

    def flap(pose, p, amp=1.0):
        a = math.sin(2 * math.pi * p)
        b = math.sin(2 * math.pi * (p - 0.12))
        pose.r('wing_l', z=-(10 + 34 * a) * amp, y=-6 * amp).r('wing_r', z=(10 + 34 * a) * amp, y=6 * amp)
        pose.r('wing_mid_l', z=-12 * b * amp).r('wing_mid_r', z=12 * b * amp)
        pose.r('wing_tip_l', z=-18 * b * amp, y=-8 * amp).r('wing_tip_r', z=18 * b * amp, y=8 * amp)
        return pose

    def tuck(pose, c=1.0):
        for s_ in ('l', 'r'):
            pose.r('thigh_' + s_, x=-60 * c).r('shin_' + s_, x=-40 * c).r('foot_' + s_, x=30 * c)
        return pose

    def stand(pose, dy=0.0, df=0.0, lean=0.0, feet=None):
        pose.p('body', y=dy, z=-df).r('torso', x=lean)
        bp.place(pose, feet)
        return pose

    def idle(t):
        br = S(t, 3.6)
        pose = stand(Pose(), dy=0.1 * br, lean=1.5 * br)
        fold(pose)
        look = kp(t % 7.2, [(0, 0.0), (2.2, 0.0), (2.5, 1.0), (4.4, 1.0), (4.7, -0.7), (6.5, -0.7), (6.8, 0.0), (7.2, 0.0)])
        return pose.r('neck', x=4 * br, y=22 * look).r('head', y=12 * look, x=-3 * br).r('tail', x=3 * S(t, 1.8)).r('crest', x=2 * S(t, 2.4))

    WL, WS, WD = 0.9, 11.5, 0.62
    def walk_extra(pose, p, yw):
        fold(pose)
        bob = math.cos(4 * math.pi * p)
        pose.r('neck', x=-6 + 10 * bob, y=-yw * 0.6).r('head', x=-6 * bob).r('tail', y=6 * math.sin(2 * math.pi * p))
    walk = bp.gait(WL, WS, WD, lambda p: dict(dy=-0.3 + 0.2 * math.cos(4 * math.pi * (p - WD / 2)), lean=4),
                   lift=1.4, strike=10, toe_off=26, yaw=10, roll=5, sway=0.5, extra=walk_extra)

    def air(t, amp=1.0, L=1.1):
        p = (t / L) % 1.0
        pose = Pose().p('body', y=-1.0 * math.sin(2 * math.pi * (p + 0.25))).r('torso', x=18).r('body', x=-10)
        tuck(pose)
        flap(pose, p, amp)
        return pose.r('neck', x=-10).r('head', x=8).r('tail', x=-8)

    def lift_off(t, mv, stay_air):
        """舞い上がり(溜め)→ 空(発動)→ 降りて踏ん張る(硬直)。stay_air(pose, t, k): 発動の間の姿。"""
        ph_, k = phase(t, mob, mv)
        if ph_ == 'wind':
            c = sm(k)
            pose = stand(Pose(), dy=-1.0 * (1 - c), lean=-10 * c)
            fold(pose, 1 - c)
            flap(pose, (t / 0.5) % 1.0, c)
            return pose.r('neck', x=-10 * c)
        if ph_ == 'act':
            return stay_air(air(t), t, k)
        r = 1 - sm(k)
        pose = stand(Pose(), dy=-1.4 * r, lean=-14 * r)
        fold(pose, 1 - r)
        flap(pose, 0.25, 0.7 * r)
        return pose.r('neck', x=14 * r).r('head', x=-10 * r)

    def drop(t):
        def hold(pose, t_, k):
            # 爪に掴んだ塊を放す: 脚を下へ伸ばす
            c = kp(k, [(0, 0.0), (0.3, 1.0), (0.5, 1.0), (0.7, 0.0), (1.0, 0.0)])
            for s_ in ('l', 'r'):
                pose.r('thigh_' + s_, x=-60 + 80 * c).r('shin_' + s_, x=-40 + 30 * c)
            return pose.r('neck', x=-25).r('head', x=30)
        return lift_off(t, 'drop', hold)

    def dive(t):
        ph_, k = phase(t, mob, 'dive')
        if ph_ == 'wind':
            c = sm(k)
            pose = air(t, 1 - 0.6 * c)
            fold(pose, 0.3 * c)
            return pose.r('neck', x=-14 * c).r('head', x=16 * c)
        if ph_ == 'act':                                                    # 翼をたたんで落ちる
            pose = Pose().r('body', x=35).r('torso', x=10)
            fold(pose, 0.8)
            for s_ in ('l', 'r'):
                pose.r('thigh_' + s_, x=50).r('shin_' + s_, x=-35).r('foot_' + s_, x=-25)
            return pose.r('neck', x=-25).r('head', x=25).r('tail', x=-20)
        r = 1 - sm(k)                                                       # 嘴が床に刺さって、もがいて抜く(隙)
        pose = stand(Pose(), dy=-2.0 * r, lean=30 * r)
        fold(pose, 1 - 0.5 * r)
        flap(pose, (t / 0.4) % 1.0, 0.4 * r)
        return pose.r('neck', x=40 * r + 6 * S(t, 0.3) * r).r('head', x=20 * r)

    rest = pose_at(sample(3.6, idle), 0.0)
    a = {'idle': sample(7.2, idle), 'walk': sample(WL, walk, step=WL / 24), 'fly': sample(1.1, air, step=1.1 / 18)}
    a['peck'] = keyed(mob, 'peck', rest, P(neck=(-40, 0, 0), head=(10, 0, 0), torso=(-6, 0, 0)),
                      P(neck=(55, 0, 0), head=(20, 0, 0), torso=(14, 0, 0), body_p=(0, -0.6, -1.4)), hit=0.3)
    a['rake'] = keyed(mob, 'rake', rest, P(body_p=(0, -1.2, 1.0), torso=(-20, 0, 0), wing_l=(0, 40, -40), wing_r=(0, -40, 40),
                                             thigh_l=(-30, 0, 0), thigh_r=(-30, 0, 0)),
                      P(body_p=(0, 2.5, -2.0), torso=(-35, 0, 0), wing_l=(0, -10, -60), wing_r=(0, 10, 60), thigh_l=(70, 0, 0), thigh_r=(70, 0, 0),
                        shin_l=(-50, 0, 0), shin_r=(-50, 0, 0), foot_l=(-40, 0, 0), foot_r=(-40, 0, 0), neck=(-20, 0, 0)), hit=0.25)
    a['wing'] = keyed(mob, 'wing', rest, P(torso=(0, 30, 0), wing_l=(0, 20, -50), wing_mid_l=(0, 30, 0), wing_r=(0, -20, 50), wing_mid_r=(0, -30, 0)),
                      P(torso=(0, -40, 0), wing_l=(0, -60, -20), wing_tip_l=(0, -40, 0), wing_r=(0, 60, 20), wing_tip_r=(0, 40, 0), neck=(0, 20, 0)), hit=0.2)
    a['blades'] = keyed(mob, 'blades', rest, P(wing_l=(0, 50, -45), wing_r=(0, -50, 45), wing_mid_l=(0, 20, 0), wing_mid_r=(0, -20, 0), neck=(-14, 0, 0),
                                                 crest_s=(1.2, 1.2, 1.2)),
                        P(wing_l=(0, -70, -20), wing_r=(0, 70, 20), wing_tip_l=(0, -40, 0), wing_tip_r=(0, 40, 0), neck=(12, 0, 0), torso=(8, 0, 0)), hit=0.3)
    a['gust'] = keyed(mob, 'gust', rest, P(body_p=(0, -0.8, 0), wing_l=(0, 0, -80), wing_r=(0, 0, 80), torso=(-18, 0, 0), neck=(-20, 0, 0)),
                      P(body_p=(0, 0.6, 0), wing_l=(0, 0, 30), wing_r=(0, 0, -30), wing_tip_l=(0, 0, 25), wing_tip_r=(0, 0, -25), torso=(10, 0, 0)), hit=0.15,
                      shake=lambda t: P(wing_tip_l=(0, 4 * S(t, 0.15), 0), wing_tip_r=(0, -4 * S(t, 0.15), 0)))
    a['drop'] = sample(length(mob, 'drop'), drop, loop=False)
    a['dive'] = sample(length(mob, 'dive'), dive, loop=False)
    a['bath'] = keyed(mob, 'bath', rest, P(body_p=(0, -1.6, 0), torso=(14, 0, 0), wing_l=(0, 30, -20), wing_r=(0, -30, 20), neck=(30, 0, 0)),
                      P(body_p=(0, -2.0, 0), torso=(20, 0, 0), wing_l=(0, 10, -45), wing_r=(0, -10, 45), neck=(40, 0, 0), tail=(-20, 0, 0)), hit=0.2,
                      shake=lambda t: P(wing_l=(0, 0, -8 * S(t, 0.12)), wing_r=(0, 0, 8 * S(t, 0.12)), body=(0, 6 * S(t, 0.2), 0)))
    w_, ac_, rc_ = MOVES[mob]['spin']
    tw_ = w_ * time_k(mob)
    a['spin'] = keyed(mob, 'spin', rest, P(tail=(-20, 0, 0), thigh_l=(-20, 0, 0), wing_l=(0, 20, -30), wing_r=(0, -20, 30)),
                      P(thigh_l=(50, 0, 0), shin_l=(-30, 0, 0), wing_l=(0, -20, -50), wing_r=(0, 20, 50)), hit=0.0,
                      shake=lambda t: P(body=(0, -360.0 * min(1.0, max(0.0, (t * 20 - tw_) / ac_)), 0)))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(torso=(-16, 0, 0), neck=(-35, 0, 0), head=(-20, 0, 0), wing_l=(0, 10, -70), wing_r=(0, -10, 70),
                                              crest_s=(1.3, 1.3, 1.3)), hit=0.25,
                      shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12)), wing_tip_l=(0, 0, -5 * S(t, 0.1)), wing_tip_r=(0, 0, 5 * S(t, 0.1))))

    def hold(pose, k):
        pose.p('body', y=-0.5 * k)
        bp.place(pose)
        fold(pose)
        pose.r('neck', x=-20 * k).r('head', x=10 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=-4.5 * c)
        feet_ = {}
        for s_, back in (('l', 2.4), ('r', 2.8)):
            x0 = bp.ankle0[s_][0]
            feet_[s_] = (bp.ankle(x0 - back * c, 40 * c), 40 * c)
        bp.place(pose, feet_)
        fold(pose, 1 - 0.6 * c)
        pose.r('wing_l', z=20 * c).r('wing_r', z=-20 * c)
        return pose.r('torso', x=10 * c).r('neck', x=30 * c + 30 * dead).r('head', x=10 * c + 20 * dead)

    a.update(reactions(hold=hold, collapse=collapse))
    gaits = [gait_entry('walk', WL, WS, 0.0)]
    checks = {'walk': (walk, WL, WS)}
    pts = {}
    for s_ in ('l', 'r'):
        pts['heel_' + s_] = ('foot_' + s_, (0, -bp.ah, 1.6))
        pts['ball_' + s_] = ('foot_' + s_, (0, -bp.ah, -3.0))
    return scale_anims((a, gaits, checks, pts), VULTURE_K)


MOVES['bronze_vulture'] = {'peck': (10, 4, 12), 'rake': (16, 8, 16), 'wing': (18, 4, 18), 'blades': (20, 6, 18), 'gust': (24, 4, 20),
                           'drop': (20, 40, 24), 'dive': (26, 16, 40), 'bath': (20, 40, 20), 'spin': (14, 10, 18), 'roar': (0, 30, 10)}
BOUNDS['bronze_vulture'] = tuple(int(math.ceil(v * BOSS_GROW)) for v in (4, 3))
BOSS_SCALE['bronze_vulture'] = VULTURE_K * BOSS_GROW
MOBS['bronze_vulture'] = ((lambda: scale_model(bronze_vulture(), BOSS_GROW)), (lambda: scale_anims(bronze_vulture_anims(), BOSS_GROW)), 'dive')



# ================================================================== グラシエの上へ登るダンジョン「凍った大滝」の主「凍て鯉の登り竜」(2026-11-29)
def frost_koi():
    """凍て鯉の登り竜(グラシエの凍った大滝の頂の泉の主。Lv40)。ボスの元の大きさ(さらにボスの 1.5 倍)。
    調べた事(2026-11-29 に Web で調査):
    - モチーフ = 錦鯉と、中国の「鯉の滝登り(登竜門)」の言い伝え。登竜門は伝説の山から落ちる滝の頂にあり、跳び越えた鯉は竜になる。
      鯉の実物: 太く深い胴、口の脇の 2 対の髭、大きな鱗の重なり、背びれは長く、尾びれは二叉。錦鯉は白地に紅・墨・金の模様。
    - モンハンの近いモンスター = ガノトトス(水竜。陸でも水中と同じように戦い、腰で横へ体当たり(ヒップチェック)、水から跳び出して叩きつけ、
      水のブレスを撃つ)。考え方だけ借りる: 腰の体当たり・跳んで叩きつける・水(ここでは凍る息)の線・泉に潜って相手の下から出る。形・名前・絵は写さない。
    コンセプト(滝の頂まで登りきって竜になりかけた瞬間に、滝ごと凍りついた錦鯉): 前の半分は竜になりかけ(氷の角が額から生え、首に氷の刃のたてがみ、
    鰭だった所から鱗に覆われた爪の前脚、目は青く光る)、後ろの半分はまだ鯉のまま(紅白の錦の鱗・二叉の尾びれ)。背びれは氷の結晶の棘に変わりかけ。
    竜の半分は氷で硬く、鯉の半分は柔らかい(後ろが弱い)。
    骨: body > chest > neck > head > jaw・whisker_l/r・horn、chest > arm_l/r > forearm_l/r、body > tail1 > tail2 > tail3 > fin、body > fin_l/r(腹びれ)。"""
    m = Model()
    (WHITE, RED, RED2, GOLD, INK, BELLY, ICE, ICE2, GLOW, CLAW, DRAGON, FIN, MOUTH) = range(13)
    mats = {WHITE: ('scales', (236, 232, 222)), RED: ('scales', (214, 70, 44)), RED2: ('scales', (176, 46, 32)), GOLD: ('gold', (222, 184, 90)),
            INK: ('scales', (40, 40, 48)), BELLY: ('scales', (246, 240, 226)), ICE: ('crystal', (150, 206, 246)), ICE2: ('crystal', (104, 160, 222)),
            GLOW: ('glow', (150, 230, 255)), CLAW: ('bone', (220, 236, 246)), DRAGON: ('scales', (120, 168, 200)), FIN: ('flesh', (240, 150, 110)),
            MOUTH: ('flat', (90, 30, 34))}
    body = m.part(m.root, (0, 10.0, 0), name='body')                          # 胴の真ん中(腹は地に近い)
    m.box(body, WHITE, -5.0, -6.0, -6.0, 10.0, 11.0, 14.0)                    # 太く深い胴(鯉の半分)
    m.box(body, BELLY, -4.4, 4.0, -5.6, 8.8, 1.4, 13.2)
    for (xx, zz, w, d) in ((-5.1, -3.0, 4.0, 5.0), (1.5, 2.0, 3.6, 4.5), (-2.0, 5.0, 4.0, 3.0)):  # 紅の模様
        m.box(body, RED, xx, -6.1, zz, w, 6.0, d)
    m.box(body, RED2, -5.1, -6.2, 0.5, 10.2, 0.6, 3.0)
    m.box(body, INK, 4.9, -2.0, 3.0, 0.4, 2.4, 2.2)                           # 墨の斑
    for k in range(5):                                                       # 背の氷の結晶の棘(背びれが変わりかけ。前ほど大きい)
        hh = 6.0 - k * 0.9
        m.box(body, ICE if k % 2 else ICE2, -0.9, -6.0 - hh, -4.5 + k * 2.6, 1.8, hh, 2.0)
        m.box(body, GLOW, -0.4, -6.4 - hh, -4.2 + k * 2.6, 0.8, 0.6, 0.8)
    for s_, sx in (('l', 1), ('r', -1)):                                     # 腹びれ(鯉の半分)
        f = m.part(body, (sx * 4.6, 3.5, 4.0), (0, 0, sx * rad(40)), name='fin_' + s_)
        m.box(f, FIN, 0 if sx > 0 else -4.5, -0.3, -1.0, 4.5, 0.6, 3.5)
    chest = m.part(body, (0, -0.5, -6.0), name='chest')                       # 胸(竜の半分の始まり。氷の鱗が鯉の鱗を食う)
    m.box(chest, DRAGON, -5.4, -5.8, -6.5, 10.8, 10.8, 7.0)
    m.box(chest, BELLY, -4.8, 4.2, -6.2, 9.6, 1.2, 6.4)
    for k in range(4):                                                       # 竜の鱗の段(氷)
        m.box(chest, ICE2 if k % 2 else ICE, -5.6, -5.0 + k * 2.4, -6.6, 11.2, 0.8, 2.0)
    for k in range(3):                                                       # 鯉の鱗が残る所(胸の後ろ)
        m.box(chest, RED if k % 2 else WHITE, -5.5 + k * 3.8, -5.9, -1.5, 3.2, 3.0, 1.2)
    for s_, sx in (('l', 1), ('r', -1)):                                     # 爪の前脚(胸びれが脚に変わった)
        arm = m.part(chest, (sx * 5.0, 2.0, -4.0), (rad(20), 0, sx * rad(-15)), name='arm_' + s_)
        m.box(arm, DRAGON, -1.5, -1.0, -1.5, 3.0, 5.0, 3.0)
        m.box(arm, FIN, sx * 1.2 - (0.3 if sx > 0 else 0), -0.5, 0.8, 0.6, 3.5, 3.0)     # 残った胸びれの膜
        fa = m.part(arm, (0, 4.5, 0), (rad(-35), 0, 0), name='forearm_' + s_)
        m.box(fa, DRAGON, -1.3, -0.3, -1.3, 2.6, 4.0, 2.6)
        for i in range(3):
            m.box(fa, CLAW, -1.1 + i * 0.9, 3.4, -2.6, 0.6, 0.8, 1.6)
            m.box(fa, CLAW, -1.0 + i * 0.9, 3.0, -3.6, 0.4, 0.6, 1.0)
    neck = m.part(chest, (0, -1.0, -6.0), (rad(-12), 0, 0), name='neck')
    m.box(neck, DRAGON, -4.2, -4.2, -4.5, 8.4, 8.4, 5.0)
    for k in range(7):                                                       # 氷の刃のたてがみ(首の上と脇に放射)
        a = -60 + k * 20
        xx, yy = 3.8 * math.sin(math.radians(a)), -4.2 * math.cos(math.radians(a))
        mn = m.part(neck, (xx, yy, -2.0), (rad(25), 0, rad(a)))
        m.box(mn, ICE if k % 2 else ICE2, -0.6, -4.5 + abs(k - 3) * 0.6, -0.8, 1.2, 4.5 - abs(k - 3) * 0.6, 3.0)
        m.box(mn, GLOW, -0.3, -4.7 + abs(k - 3) * 0.6, -0.4, 0.6, 0.6, 0.6)
    head = m.part(neck, (0, 0.5, -4.5), name='head')
    m.box(head, WHITE, -4.0, -4.0, -6.5, 8.0, 7.0, 6.5)                       # 鯉の頭(丸い)
    m.box(head, RED, -4.1, -4.1, -4.0, 8.2, 2.2, 3.5)                         # 頭の紅(丹頂)
    m.box(head, DRAGON, -4.1, -1.0, -2.0, 8.2, 3.0, 2.0)                      # 頬から竜の鱗が這う
    m.box(head, WHITE, -3.0, -2.5, -8.0, 6.0, 4.0, 1.6)                       # 口先
    m.box(head, MOUTH, -2.0, 0.0, -8.1, 4.0, 1.0, 0.4)
    jaw = m.part(head, (0, 2.0, -3.0), name='jaw')
    m.box(jaw, BELLY, -3.0, 0.0, -5.0, 6.0, 1.4, 5.0)
    for s_, sx in (('l', 1), ('r', -1)):                                     # 口の脇の 2 対の髭(長く垂れる。先が凍る)
        w = m.part(head, (sx * 2.6, 0.6, -7.2), (rad(30), 0, sx * rad(25)), name='whisker_' + s_)
        m.box(w, GOLD, -0.3, 0.0, -0.3, 0.6, 6.5, 0.6)
        m.box(w, ICE, -0.4, 6.5, -0.4, 0.8, 1.5, 0.8)
        m.box(head, GOLD, sx * 1.6 - 0.25, 1.2, -7.6, 0.5, 2.0, 0.5)            # 短い髭
    horn = m.part(head, (0, -4.0, -2.0), name='horn')                         # 額から生える氷の角(枝分かれ)
    for s_, sx in (('l', 1), ('r', -1)):
        h1 = m.part(horn, (sx * 2.0, 0, 0), (rad(-35), 0, sx * rad(20)))
        m.box(h1, ICE2, -0.7, -6.0, -0.7, 1.4, 6.0, 1.4)
        m.box(h1, ICE, -0.6, -9.0, -0.6, 1.2, 3.0, 1.2)
        h2 = m.part(h1, (0, -4.0, 0), (rad(30), 0, sx * rad(35)))
        m.box(h2, ICE, -0.5, -3.5, -0.5, 1.0, 3.5, 1.0)
        m.box(h1, GLOW, -0.3, -9.4, -0.3, 0.6, 0.6, 0.6)
    t1 = m.part(body, (0, -0.5, 8.0), name='tail1')                           # 鯉の後ろ半分
    m.box(t1, WHITE, -4.0, -5.0, 0, 8.0, 9.0, 7.0)
    m.box(t1, RED, -4.1, -5.1, 1.5, 8.2, 4.5, 4.0)
    t2 = m.part(t1, (0, 0, 7.0), name='tail2')
    m.box(t2, WHITE, -3.0, -4.0, 0, 6.0, 7.0, 6.0)
    m.box(t2, INK, -3.1, -4.1, 2.0, 2.5, 2.5, 2.5)
    m.box(t2, RED, 0.5, -4.1, 0.5, 2.6, 3.5, 3.0)
    t3 = m.part(t2, (0, 0, 6.0), name='tail3')
    m.box(t3, WHITE, -2.0, -3.0, 0, 4.0, 5.0, 4.0)
    fin = m.part(t3, (0, -0.5, 4.0), name='fin')                               # 二叉の尾びれ(大きく、縁が凍る)
    for sy, ang in ((-1, -30), (1, 30)):
        lobe = m.part(fin, (0, 0, 0), (rad(ang), 0, 0))
        m.box(lobe, FIN, -0.4, -1.0 if sy < 0 else -1.0, 0, 0.8, 2.0, 9.0)
        m.box(lobe, RED, -0.45, -1.0, 2.0, 0.9, 2.0, 4.0)
        m.box(lobe, ICE, -0.5, -1.1, 8.0, 1.0, 2.2, 2.0)
    decals = [(GLOW, head, -4.1, -2.6, -5.0, 0.3, 1.2, 1.2), (GLOW, head, 3.8, -2.6, -5.0, 0.3, 1.2, 1.2),
              (INK, head, -4.15, -2.4, -4.8, 0.2, 0.6, 0.6), (INK, head, 3.95, -2.4, -4.8, 0.2, 0.6, 0.6)]
    return m, mats, 10.0, decals


def frost_koi_anims():
    """凍て鯉の登り竜の動き。歩き = 爪の前脚で這い、後ろ半分は鯉のまま左右にくねる(尾びれが遅れて振れる)。
    技: bite = 首を引いて噛みつく、whisker = 首を振って長い髭で前を薙ぐ、hip = 体をひねって腰で横へ体当たり、tail = 尾で後ろを打つ、
    beam = 首を上げてから凍る息を前へ吐く、leap = 尾で跳ね上がって(鯉の滝登り)叩きつける、dive = 泉に潜って(沈む)相手の下で跳び出す、
    hail = 第二形態。角を光らせて氷柱を呼ぶ、mane = 第二形態。たてがみを開いて冷気を放つ、roar = 咆哮。"""
    mob = 'frost_koi'
    WL = 1.0

    def wave(pose, t, L, a=1.0):
        pose.r('tail1', y=a * 10 * S(t, L, ph=-0.15)).r('tail2', y=a * 14 * S(t, L, ph=-0.3)).r('tail3', y=a * 18 * S(t, L, ph=-0.45))
        pose.r('fin', y=a * 22 * S(t, L, ph=-0.6)).r('body', y=a * 4 * S(t, L))
        pose.r('fin_l', z=-a * 10 * S(t, L, ph=0.2)).r('fin_r', z=a * 10 * S(t, L, ph=0.2))
        return pose

    def head(pose, up=0.0, jaw=0.0, sway=0.0):
        pose.r('neck', x=-up * 0.6, y=sway * 0.6).r('head', x=-up * 0.4, y=sway * 0.4).r('jaw', x=jaw)
        return pose

    def paws(pose, p, a=1.0):
        for s_, ph in (('l', 0.0), ('r', 0.5)):
            q = math.sin(2 * math.pi * (p + ph))
            pose.r('arm_' + s_, x=a * 28 * q).r('forearm_' + s_, x=a * -20 * max(0.0, -q))
        return pose

    def idle(t):
        p = head(Pose(), up=3 * S(t, 3.0), jaw=6 * max(0.0, S(t, 2.0)), sway=8 * S(t, 5.0))
        p.r('whisker_l', z=6 * S(t, 1.6)).r('whisker_r', z=-6 * S(t, 1.6, ph=0.3)).p('body', y=0.3 * S(t, 3.0))
        return wave(p, t, 2.4, 0.4)

    def walk(t):
        p = (t / WL) % 1.0
        pose = head(Pose(), up=-4, sway=6 * S(t, WL))
        paws(pose, p)
        pose.p('body', y=0.5 * abs(math.sin(2 * math.pi * p)))
        return wave(pose, t, WL, 1.0)

    rest = pose_at(sample(2.4, idle), 0.0)
    a = {'idle': sample(4.8, idle), 'walk': sample(WL, walk, step=WL / 24)}
    a['bite'] = keyed(mob, 'bite', rest, P(neck=(-20, 0, 0), head=(-10, 0, 0), jaw=(45, 0, 0), body_p=(0, 0, 2.0)),
                      P(neck=(14, 0, 0), head=(10, 0, 0), jaw=(0, 0, 0), body_p=(0, 0, -4.0)), hit=0.2)
    a['whisker'] = keyed(mob, 'whisker', rest, P(neck=(0, 40, 0), head=(0, 20, 0), whisker_l=(0, 0, 40), whisker_r=(0, 0, 40)),
                         P(neck=(0, -45, 0), head=(0, -25, 0), whisker_l=(0, 0, -50), whisker_r=(0, 0, -50)), hit=0.3)
    a['hip'] = keyed(mob, 'hip', rest, P(body=(0, -25, 0), tail1=(0, 30, 0), tail2=(0, 20, 0), neck=(0, 20, 0)),
                     P(body=(0, 30, -15), tail1=(0, -35, 0), tail2=(0, -25, 0), body_p=(2.5, 1.0, 0), neck=(0, -20, 0)), hit=0.25)
    a['tail'] = keyed(mob, 'tail', rest, P(tail1=(0, 35, 0), tail2=(0, 30, 0), tail3=(0, 25, 0), body=(0, -10, 0)),
                      P(tail1=(0, -45, 0), tail2=(0, -40, 0), tail3=(0, -35, 0), fin=(0, -30, 0), body=(0, 15, 0)), hit=0.2)
    a['beam'] = keyed(mob, 'beam', rest, P(neck=(-35, 0, 0), head=(-20, 0, 0), jaw=(20, 0, 0), horn_s=(1.15, 1.15, 1.15)),
                      P(neck=(10, 0, 0), head=(5, 0, 0), jaw=(50, 0, 0), body_p=(0, 0, 1.5)), hit=0.15,
                      shake=lambda t: P(head=(0, 6 * S(t, 0.5), 0)))

    def leap(t):
        ph, k = phase(t, mob, 'leap')
        if ph == 'wind':                                                       # 尾を巻いて溜める
            c = sm(k)
            pose = head(Pose(), up=-10 * c).r('tail1', x=-20 * c, y=30 * c).r('tail2', y=30 * c).r('tail3', y=30 * c).p('body', y=1.5 * c)
            return pose
        if ph == 'act':                                                        # 宙で体を反らせて(滝登り)、頭から落ちる
            c = kp(k, [(0, 0.0), (0.5, 1.0), (1.0, -0.6)])
            pose = head(Pose(), up=30 * c, jaw=30).r('body', x=-30 * c).r('tail1', x=25 * c).r('tail2', x=25 * c).r('tail3', x=20 * c)
            for s_ in ('l', 'r'):
                pose.r('arm_' + s_, x=-60).r('forearm_' + s_, x=-30)
            return pose
        r = 1 - sm(k)                                                          # 氷に頭を打って刺さり、もがく(隙)
        pose = head(Pose(), up=-30 * r, jaw=20 * r).r('body', x=15 * r).p('body', y=2.5 * r)
        return wave(pose, t, 0.4, 0.8 * r)

    def dive(t):
        ph, k = phase(t, mob, 'dive')
        if ph == 'wind':
            d = sm(k)
            return wave(head(Pose(), up=-30 * d).p('body', y=-10 * d).r('body', x=25 * d), t, 0.5, 0.8)
        if ph == 'act':
            if k < 0.8:
                return head(Pose(), up=-30).p('body', y=-30)
            e = sm((k - 0.8) / 0.2)
            return head(Pose(), up=-30 + 80 * e, jaw=45 * e).p('body', y=-30 + 31 * e).r('body', x=-40 * e)
        r = 1 - sm(k)
        return wave(head(Pose(), up=40 * r, jaw=30 * r).r('body', x=-15 * r), t, 0.6, 0.6)

    a['leap'] = sample(length(mob, 'leap'), leap, loop=False)
    a['dive'] = sample(length(mob, 'dive'), dive, loop=False)
    a['hail'] = keyed(mob, 'hail', rest, P(neck=(-40, 0, 0), head=(-25, 0, 0), horn_s=(1.3, 1.3, 1.3)),
                      P(neck=(-45, 0, 0), head=(-30, 0, 0), jaw=(35, 0, 0), horn_s=(1.4, 1.4, 1.4)), hit=0.2,
                      shake=lambda t: P(horn=(0, 0, 3 * S(t, 0.15))))
    a['mane'] = keyed(mob, 'mane', rest, P(neck=(15, 0, 0), body_p=(0, 1.0, 0), arm_l=(-20, 0, 0), arm_r=(-20, 0, 0)),
                      P(neck=(-25, 0, 0), jaw=(40, 0, 0), body_p=(0, -0.5, 0), arm_l=(30, 0, 0), arm_r=(30, 0, 0)), hit=0.15,
                      shake=lambda t: P(body=(0, 0, 3 * S(t, 0.12))))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(neck=(-35, 0, 0), head=(-20, 0, 0), jaw=(50, 0, 0), horn_s=(1.2, 1.2, 1.2)), hit=0.25,
                      shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12)), fin=(0, 10 * S(t, 0.3), 0)))

    def hold(pose, k):
        pose.p('body', y=-0.6 * k)
        pose.r('neck', x=-15 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=-2.5 * c)
        for s_ in ('l', 'r'):
            pose.r('arm_' + s_, x=-50 * c, z=(1 if s_ == 'l' else -1) * -40 * c)
        return pose.r('neck', x=25 * c + 15 * dead).r('head', x=10 * c).r('tail1', y=20 * c).r('tail2', y=20 * c).r('jaw', x=20 * dead)

    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', WL, 12.0, 0.0)], {}, {}


MOVES['frost_koi'] = {'bite': (12, 4, 14), 'whisker': (16, 6, 16), 'hip': (18, 4, 22), 'tail': (14, 4, 16), 'beam': (24, 20, 20),
                      'leap': (22, 18, 40), 'dive': (20, 46, 24), 'hail': (24, 30, 20), 'mane': (22, 4, 24), 'roar': (0, 30, 10)}
BOUNDS['frost_koi'] = tuple(int(math.ceil(v * BOSS_GROW)) for v in (4, 3))
BOSS_SCALE['frost_koi'] = BOSS_GROW
MOBS['frost_koi'] = ((lambda: scale_model(frost_koi(), BOSS_GROW)), (lambda: scale_anims(frost_koi_anims(), BOSS_GROW)), 'leap')



# ================================================================== ノクトの上へ登るダンジョン「巨獣の骸」の主「骨纏いの鬼火」(2026-11-29)
def wisp_shroud():
    """骨纏いの鬼火(ノクトの巨獣の骸の頭骨の上の主。Lv48)。ボスの元の大きさ(さらにボスの 1.5 倍)。
    調べた事(2026-11-29 に Web で調査):
    - モチーフ = 鬼火(ウィル・オ・ウィスプ、イグニス・ファトゥス「愚か者の火」)。沼や墓地の上に浮かぶ青白い火の玉で、揺れる灯りのように見えて
      旅人を沼の奥へ誘い込む。亡霊や精霊の仕業とされ、死体の蝋燭(corpse-candle)とも呼ばれる。
    - モンハンの近いモンスター = オストガロア(骸龍。他の竜の骨を粘液で体にまとって鎧と擬態にし、骨の墓場に棲む。触腕で地をなぎ払い、
      本体の顔は隠れていて、触腕を壊すと本体が倒れて弱点が出る)。考え方だけ借りる: 骨をまとった体・根の腕でなぎ払う・骨の鎧が割れると弱る。
      形・名前・絵は写さない。
    コンセプト(骸に巣食う亡霊): 立ち上がった巨獣の魂が鬼火になって骸に残り、胸の根の繭で、沼の根と泥と小さな獣の骨を編んで体にした。
    体の芯は青い魂の火(肋骨の籠の中で燃える心臓)、腕は根の束の先に骨の爪、頭は角のある小さな獣の頭骨で目と冠が青く燃える。
    脚は無く、腰から下は垂れた根の裾で宙に浮く。背から 3 本の根が伸びて先に鬼火の灯り(誘いの火)が下がる。肩に苔と朽ちた布。
    背の灯りの根元は骨が無く柔らかい(後ろが弱い)。
    骨: body > trail1〜4・chest > neck > head > jaw・horn・crown、chest > arm_l/r > forearm_l/r > claw_l/r、chest > lure1〜3 > lure1b〜3b、chest > cape。"""
    m = Model()
    (BONE, BONE2, ROOT, ROOT2, MOSS, GLOW, GLOW2, VOID, CLAW, CLOTH, MUD) = range(11)
    mats = {BONE: ('bone', (228, 222, 204)), BONE2: ('bone', (196, 186, 160)), ROOT: ('wood', (70, 52, 38)), ROOT2: ('wood', (98, 74, 50)),
            MOSS: ('fur', (88, 106, 58)), GLOW: ('glow', (140, 236, 255)), GLOW2: ('glow', (70, 150, 240)), VOID: ('void', (18, 20, 30)),
            CLAW: ('horn', (64, 60, 62)), CLOTH: ('cloth', (50, 58, 48)), MUD: ('flesh', (68, 56, 44))}
    body = m.part(m.root, (0, 9.0, 0), name='body')                            # 腰(根の結び目。宙に浮く)
    m.box(body, ROOT, -4.0, -3.0, -3.0, 8.0, 5.0, 6.0)
    m.box(body, MUD, -3.5, 1.5, -2.5, 7.0, 1.5, 5.0)
    m.box(body, BONE2, -4.5, -2.0, -2.0, 1.2, 3.0, 4.0)                          # 骨盤の欠片
    m.box(body, BONE2, 3.3, -2.0, -2.0, 1.2, 3.0, 4.0)
    for i, (xx, zz) in enumerate(((-2.5, -2.0), (2.5, -2.0), (-2.5, 2.0), (2.5, 2.0))):   # 垂れた根の裾(地面の少し上まで)
        t = m.part(body, (xx, 2.0, zz), (rad(8 if zz > 0 else -8), 0, rad(6 if xx < 0 else -6)), name='trail%d' % (i + 1))
        m.box(t, ROOT, -0.9, 0, -0.9, 1.8, 7.0, 1.8)
        m.box(t, ROOT2, -0.6, 7.0, -0.6, 1.2, 4.0, 1.2)
        m.box(t, MUD, -0.4, 11.0, -0.4, 0.8, 1.5, 0.8)
        m.box(t, ROOT2, 0.6, 3.0, -0.4, 0.8, 5.0, 0.8)
    chest = m.part(body, (0, -3.0, 0), name='chest')                            # 胸: 肋骨の籠の中に魂の火
    m.box(chest, BONE, -0.9, -13.0, 2.8, 1.8, 13.0, 1.6)                         # 背骨
    for i in range(5):                                                         # 肋骨(左右と前。前の真ん中は開いて火が見える)
        yy = -11.5 + i * 2.3
        w = 4.6 - abs(i - 2) * 0.5
        m.box(chest, BONE, -w - 0.5, yy, -2.8, 1.0, 1.1, 6.0)
        m.box(chest, BONE, w - 0.5, yy, -2.8, 1.0, 1.1, 6.0)
        m.box(chest, BONE2, -w, yy + 0.3, -3.4, w - 1.2, 1.0, 1.0)
        m.box(chest, BONE2, 1.2, yy + 0.3, -3.4, w - 1.2, 1.0, 1.0)
    m.box(chest, GLOW, -2.2, -9.0, -1.8, 4.4, 5.0, 4.0)                          # 魂の火の心臓
    m.box(chest, GLOW2, -3.2, -10.0, -2.5, 6.4, 7.0, 5.0)
    m.box(chest, ROOT, -3.8, -1.5, -2.5, 7.6, 2.0, 5.0)                          # 籠の下を縛る根
    for sx in (-1, 1):                                                         # 肩甲骨と肩の苔
        m.box(chest, BONE2, sx * 3.0 - (2.5 if sx < 0 else 0), -13.5, 1.6, 2.5, 4.0, 1.0)
        m.box(chest, MOSS, sx * 3.5 - (3.0 if sx < 0 else 0), -14.2, -2.0, 3.0, 1.2, 4.5)
    cape = m.part(chest, (0, -13.0, 3.2), name='cape')                         # 朽ちた布(背に垂れる。裾は裂けている)
    for i in range(5):
        L = 8 + (i * 7) % 5
        m.box(cape, CLOTH, -4.5 + i * 1.8, 0, 0, 1.7, L, 0.4)
    m.box(cape, MOSS, -4.6, -0.5, -0.2, 9.2, 1.2, 0.8)
    for i, (xx, ang) in enumerate(((-2.5, -25), (0.0, 0), (2.5, 25))):          # 背の誘いの根と鬼火
        l1 = m.part(chest, (xx, -12.0, 3.5), (rad(-35), 0, rad(ang)), name='lure%d' % (i + 1))
        m.box(l1, ROOT, -0.6, -7.0, -0.6, 1.2, 7.0, 1.2)
        l2 = m.part(l1, (0, -7.0, 0), (rad(85), 0, 0), name='lure%db' % (i + 1))
        m.box(l2, ROOT2, -0.45, -6.0, -0.45, 0.9, 6.0, 0.9)
        m.box(l2, ROOT2, -0.3, -6.0, -0.3, 0.6, -2.5 * -1, 0.6, off=(0, -6.0, 0))
        m.box(l2, GLOW, -1.2, -10.5, -1.2, 2.4, 2.4, 2.4)
        m.box(l2, GLOW2, -1.6, -10.9, -1.6, 3.2, 0.6, 3.2)
    neck = m.part(chest, (0, -13.0, 1.0), (rad(-15), 0, 0), name='neck')
    for i in range(3):
        m.box(neck, BONE if i % 2 == 0 else BONE2, -1.1, -1.6 - i * 1.4, -1.1, 2.2, 1.2, 2.2)
    head = m.part(neck, (0, -4.5, -0.5), name='head')                           # 角のある小さな獣の頭骨
    m.box(head, BONE, -3.0, -4.0, -3.0, 6.0, 4.5, 5.0)
    m.box(head, BONE, -2.0, -2.8, -8.5, 4.0, 2.8, 5.5)                           # 鼻面
    m.box(head, BONE2, -2.2, -1.2, -8.8, 4.4, 1.0, 1.0)
    m.box(head, VOID, -1.0, -2.0, -8.9, 2.0, 0.8, 0.4)                           # 鼻の穴
    for sx in (-1, 1):
        m.box(head, VOID, sx * 1.6 - (1.2 if sx < 0 else 0), -3.4, -3.2, 1.2, 1.6, 0.6)   # 眼窩
        m.box(head, CLAW, sx * 1.8 - (0.3 if sx < 0 else 0), -0.5, -8.2, 0.3, 1.6, 0.3)    # 上の牙
    jaw = m.part(head, (0, 0.5, -2.0), name='jaw')
    m.box(jaw, BONE2, -1.8, 0, -6.5, 3.6, 1.2, 6.5)
    for i in range(4):
        m.box(jaw, CLAW, -1.6 + i * 1.0, -0.8, -6.2 + (i % 2) * 0.4, 0.3, 0.8, 0.3)
    horn = m.part(head, (0, -4.0, -0.5), name='horn')                           # 角: 後ろへ反って先が上へ
    for sx in (-1, 1):
        h1 = m.part(horn, (sx * 2.2, 0, 0), (rad(-55), 0, sx * rad(-15)))
        m.box(h1, BONE2, -0.7, -4.5, -0.7, 1.4, 4.5, 1.4)
        h2 = m.part(h1, (0, -4.5, 0), (rad(40), 0, 0))
        m.box(h2, BONE, -0.5, -3.5, -0.5, 1.0, 3.5, 1.0)
        m.box(h2, CLAW, -0.3, -4.5, -0.3, 0.6, 1.0, 0.6)
    crown = m.part(head, (0, -4.5, 0), name='crown')                            # 頭の上で揺れる鬼火の冠
    for i, (xx, zz, hh) in enumerate(((-1.5, -1.0, 3.0), (0.5, 0.0, 4.5), (1.8, 1.2, 2.5), (-0.4, 1.5, 3.5))):
        m.box(crown, GLOW if i % 2 else GLOW2, xx - 0.6, -hh, zz - 0.6, 1.2, hh, 1.2)
    for sx, s_ in ((1, 'l'), (-1, 'r')):                                      # 根の束の腕と骨の爪
        arm = m.part(chest, (sx * 5.2, -11.5, 0), (0, 0, sx * rad(-12)), name='arm_' + s_)
        m.box(arm, ROOT, -1.4, -1.0, -1.4, 2.8, 8.5, 2.8)
        m.box(arm, ROOT2, sx * 0.9 - 0.4, 0.0, -1.6, 0.8, 7.5, 0.8)
        m.box(arm, BONE2, -1.6, 2.5, -0.6, 3.2, 1.2, 1.2)                        # 縛った骨の欠片
        m.box(arm, MOSS, -1.6, -1.4, -1.6, 3.2, 1.4, 3.2)
        fa = m.part(arm, (0, 7.5, 0), (rad(-20), 0, 0), name='forearm_' + s_)
        m.box(fa, ROOT, -1.1, 0, -1.1, 2.2, 8.0, 2.2)
        m.box(fa, BONE, -1.3, 1.0, -1.4, 2.6, 2.5, 0.6)                          # 籠手の骨
        claw = m.part(fa, (0, 8.0, 0), name='claw_' + s_)
        m.box(claw, BONE2, -1.2, 0, -1.2, 2.4, 1.5, 2.4)
        for i in range(3):
            f = m.part(claw, (-0.9 + i * 0.9, 1.4, -0.8), (rad(-25), 0, 0))
            m.box(f, BONE, -0.35, 0, -0.35, 0.7, 4.5, 0.7)
            m.box(f, CLAW, -0.3, 4.5, -0.6, 0.6, 1.6, 0.6)
    decals = [(GLOW, head, -2.75, -3.2, -3.35, 0.9, 0.9, 0.2), (GLOW, head, 1.85, -3.2, -3.35, 0.9, 0.9, 0.2)]
    return m, mats, 9.0, decals


def wisp_shroud_anims():
    """骨纏いの鬼火の動き。浮いたまま漂う(体がゆっくり上下し、根の裾と背の灯りが遅れて揺れ、冠の火が揺らぐ)。脚は無い。
    技: claw = 右の爪を振りかぶって薙ぐ、sweep = 両腕を開いて体ごとねじり、根で周りを薙ぐ、grasp = 前へ滑って両腕で掴みかかる、
    spikes = 両腕を床へ突き立てて根の棘を走らせる、miasma = 顎を開いて瘴気を吐く、wisps = 背の灯りを掲げて鬼火を放つ、
    blink = 縮んで消え、相手の後ろに現れて爪を振る、slam = 高く浮き上がって叩きつける(後は骨の鎧が割れてうなだれる)、
    pull = 第二形態。腕を広げて引き寄せ、弾ける、rain = 第二形態。天を仰いで骨を降らせる、roar = 咆哮。"""
    mob = 'wisp_shroud'
    WL = 2.0

    def drift(pose, t, a=1.0):
        pose.p('body', y=0.8 * S(t, 2.4))
        for i in range(4):
            pose.r('trail%d' % (i + 1), x=a * 8 * S(t, 1.6, ph=i * 0.25), z=a * 5 * S(t, 2.0, ph=i * 0.3))
        for i in range(3):
            pose.r('lure%d' % (i + 1), x=6 * S(t, 2.2, ph=i * 0.33), z=4 * S(t, 2.8, ph=i * 0.2))
            pose.r('lure%db' % (i + 1), x=8 * S(t, 1.8, ph=i * 0.4))
        pose.r('cape', x=6 + 4 * S(t, 1.5)).s('crown', 1.0 + 0.12 * S(t, 0.35))
        pose.r('jaw', x=4 + 4 * max(0.0, S(t, 3.0)))
        return pose

    def idle(t):
        p = Pose().r('neck', x=3 * S(t, 3.2)).r('head', y=8 * S(t, 4.8))
        for s_, sx in (('l', 1), ('r', -1)):
            p.r('arm_' + s_, x=4 * S(t, 2.4, ph=0.2 if sx > 0 else 0.6), z=sx * -3 * S(t, 2.4))
        return drift(p, t)

    def walk(t):
        p = Pose().r('body', x=12).r('neck', x=-8).r('head', x=-4)
        for s_, sx in (('l', 1), ('r', -1)):
            p.r('arm_' + s_, x=18 + 6 * S(t, WL, ph=0 if sx > 0 else 0.5)).r('forearm_' + s_, x=-10)
        return drift(p, t, 1.4)

    rest = pose_at(sample(4.8, idle), 0.0)
    a = {'idle': sample(4.8, idle), 'walk': sample(WL, walk, step=WL / 24)}
    a['claw'] = keyed(mob, 'claw', rest, P(chest=(0, 30, 0), arm_r=(-120, 0, -20), forearm_r=(-30, 0, 0), neck=(0, -15, 0)),
                      P(chest=(10, -35, 0), arm_r=(-60, 0, 50), forearm_r=(-10, 0, 0), claw_r=(30, 0, 0), neck=(5, 15, 0), body_p=(0, 0, -2.0)), hit=0.2)
    a['sweep'] = keyed(mob, 'sweep', rest, P(chest=(0, 50, 0), arm_l=(-20, 0, 70), arm_r=(-20, 0, -70), trail1=(0, 0, 30), trail3=(0, 0, 30)),
                       P(chest=(0, -70, 0), body=(0, -40, 0), arm_l=(-20, 0, 80), arm_r=(-20, 0, -80), trail2=(0, 0, -30), trail4=(0, 0, -30)), hit=0.35)
    a['grasp'] = keyed(mob, 'grasp', rest, P(chest=(-15, 0, 0), arm_l=(30, 0, 30), arm_r=(30, 0, -30), body_p=(0, -1.0, 2.0)),
                       P(chest=(25, 0, 0), body=(20, 0, 0), arm_l=(-95, 0, -10), arm_r=(-95, 0, 10), claw_l=(30, 0, 0), claw_r=(30, 0, 0),
                         body_p=(0, 1.0, -4.0)), hit=0.3)
    a['spikes'] = keyed(mob, 'spikes', rest, P(chest=(-20, 0, 0), arm_l=(-150, 0, 10), arm_r=(-150, 0, -10), body_p=(0, -2.5, 0)),
                        P(chest=(40, 0, 0), arm_l=(-40, 0, 5), arm_r=(-40, 0, -5), forearm_l=(-30, 0, 0), forearm_r=(-30, 0, 0), body_p=(0, 3.0, -1.0)), hit=0.15)
    a['miasma'] = keyed(mob, 'miasma', rest, P(neck=(-30, 0, 0), head=(-15, 0, 0), jaw=(15, 0, 0), chest=(-10, 0, 0)),
                        P(neck=(20, 0, 0), head=(10, 0, 0), jaw=(55, 0, 0), chest=(10, 0, 0), body_p=(0, 0, -1.0)), hit=0.15,
                        shake=lambda t: P(head=(0, 8 * S(t, 0.6), 0)))
    a['wisps'] = keyed(mob, 'wisps', rest, P(lure1=(-30, 0, -20), lure2=(-35, 0, 0), lure3=(-30, 0, 20), arm_l=(-60, 0, 30), arm_r=(-60, 0, -30), crown_s=(1.3, 1.3, 1.3)),
                       P(lure1=(-60, 0, -40), lure2=(-70, 0, 0), lure3=(-60, 0, 40), arm_l=(-160, 0, 20), arm_r=(-160, 0, -20), neck=(-25, 0, 0),
                         crown_s=(1.6, 1.6, 1.6)), hit=0.2, shake=lambda t: P(chest=(0, 0, 3 * S(t, 0.2))))

    def blink(t):
        ph, k = phase(t, mob, 'blink')
        if ph == 'wind':
            c = sm(k)
            return drift(P(chest=(-20 * c, 0, 0), body_p=(0, -2 * c, 0), arm_l=(-40 * c, 0, 20 * c), arm_r=(-40 * c, 0, -20 * c)).s('body', 1 - 0.3 * c), t)
        if ph == 'act':
            if k < 0.55:
                return P().s('body', 0.05)
            e = sm((k - 0.55) / 0.45)
            p = P(chest=(10 * e, -40 + 80 * e, 0), arm_r=(-120 + 80 * e, 0, -20 + 70 * e), forearm_r=(-30, 0, 0)).s('body', 0.05 + 0.95 * sm(min(1.0, (k - 0.55) / 0.1)))
            return drift(p, t)
        return drift(P(chest=(10 * (1 - sm(k)), 40 * (1 - sm(k)), 0), arm_r=(-40 * (1 - sm(k)), 0, 50 * (1 - sm(k)))), t)

    def slam(t):
        ph, k = phase(t, mob, 'slam')
        if ph == 'wind':
            c = sm(k)
            return drift(P(body_p=(0, -6 * c, 0), arm_l=(-170 * c, 0, 15 * c), arm_r=(-170 * c, 0, -15 * c), chest=(-15 * c, 0, 0), neck=(-20 * c, 0, 0)), t)
        if ph == 'act':
            c = kp(k, [(0, 0.0), (0.6, 0.0), (0.75, 1.0), (1.0, 1.0)])
            return P(body_p=(0, -6 + 9 * c, -2 * c), arm_l=(-170 + 140 * c, 0, 15), arm_r=(-170 + 140 * c, 0, -15), chest=(-15 + 55 * c, 0, 0), neck=(-20 + 40 * c, 0, 0))
        r = 1 - sm(k)                                                          # 骨の鎧が割れ、うなだれて揺らぐ(隙)
        p = P(body_p=(0, 3 * r, 0), chest=(45 * r, 0, 8 * r * S(t, 0.4)), neck=(35 * r, 0, 0), arm_l=(20 * r, 0, 40 * r), arm_r=(20 * r, 0, -40 * r))
        return drift(p.s('crown', 1 - 0.6 * r), t, 0.5)

    a['blink'] = sample(length(mob, 'blink'), blink, loop=False)
    a['slam'] = sample(length(mob, 'slam'), slam, loop=False)
    a['pull'] = keyed(mob, 'pull', rest, P(arm_l=(-60, 0, 100), arm_r=(-60, 0, -100), chest=(-20, 0, 0), crown_s=(1.4, 1.4, 1.4)),
                      P(arm_l=(-80, 0, -10), arm_r=(-80, 0, 10), chest=(30, 0, 0), forearm_l=(-60, 0, 0), forearm_r=(-60, 0, 0), crown_s=(1.8, 1.8, 1.8)), hit=0.6,
                      shake=lambda t: P(body=(0, 0, 3 * S(t, 0.15))))
    a['rain'] = keyed(mob, 'rain', rest, P(neck=(-45, 0, 0), head=(-25, 0, 0), arm_l=(-150, 0, 40), arm_r=(-150, 0, -40)),
                      P(neck=(-55, 0, 0), head=(-30, 0, 0), jaw=(50, 0, 0), arm_l=(-170, 0, 60), arm_r=(-170, 0, -60), crown_s=(1.7, 1.7, 1.7)), hit=0.2,
                      shake=lambda t: P(chest=(0, 0, 3 * S(t, 0.12))))
    a['roar'] = keyed(mob, 'roar', rest, P(chest=(15, 0, 0)), P(chest=(-25, 0, 0), neck=(-35, 0, 0), head=(-20, 0, 0), jaw=(55, 0, 0),
                                                               arm_l=(-40, 0, 70), arm_r=(-40, 0, -70), crown_s=(1.8, 1.8, 1.8)), hit=0.25,
                      shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12))))

    def hold(pose, k):
        pose.p('body', y=-0.6 * k)
        pose.r('chest', x=-12 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=8 * c).s('crown', max(0.05, 1 - c - 0.5 * dead))
        for s_, sx in (('l', 1), ('r', -1)):
            pose.r('arm_' + s_, x=10 * c, z=sx * 50 * c)
        return pose.r('chest', x=40 * c + 20 * dead).r('neck', x=30 * c).r('jaw', x=30 * dead)

    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', WL, 14.0, 0.0)], {}, {}


MOVES['wisp_shroud'] = {'claw': (12, 4, 14), 'sweep': (18, 4, 20), 'grasp': (16, 10, 18), 'spikes': (20, 14, 18), 'miasma': (22, 20, 20),
                        'wisps': (20, 30, 18), 'blink': (14, 24, 18), 'slam': (22, 18, 40), 'pull': (24, 14, 24), 'rain': (24, 30, 20), 'roar': (0, 30, 10)}
BOUNDS['wisp_shroud'] = tuple(int(math.ceil(v * BOSS_GROW)) for v in (3, 3))
BOSS_SCALE['wisp_shroud'] = BOSS_GROW
MOBS['wisp_shroud'] = ((lambda: scale_model(wisp_shroud(), BOSS_GROW)), (lambda: scale_anims(wisp_shroud_anims(), BOSS_GROW)), 'slam')



# ================================================================== エルダの上へ登るダンジョン「千年樹の洞」の主「樹冠の織り主」(2026-11-29)
def canopy_weaver():
    """樹冠の織り主(エルダの千年樹の頂の受け皿の主。Lv22)。ボスの元の大きさ(さらにボスの 1.5 倍)。
    調べた事(2026-11-29 に Web で調査):
    - モチーフ = 黄金の糸の女郎蜘蛛(ジョロウグモ類 Trichonephila)。森に棲む大きな円網の蜘蛛で、網を張る支えの糸は黄色い(金色)。
      脚は暗い黄色と茶の縞で、関節ごとに短い毛の房があり、網に掛かった獲物の震えを感じ取る。腹は大きくふくらむ。
    - モンハンの近いモンスター = ネルスキュラ(鋏角種。網を張って獲物を絡め取り、捕らえたゲリョスの皮をまとう。爪で薙ぎ、糸で動きを封じ、毒・眠りを使う)。
      考え方だけ借りる: 糸で絡めて動けなくする・爪の薙ぎ・上の糸から降りて襲う。形・名前・絵は写さない。
    コンセプト(樹冠に巣を張る主): 千年樹と一緒に育った女郎蜘蛛。腹は生きた木のこぶになって苔に覆われ、背に若木が根を張ってツツジの花が咲く。
    こぶの割れ目から琥珀の樹液が光る。脚は樹皮の縞で、関節ごとに葉の房(毛の房の代わり)。8 つの目は琥珀色、牙は黒い。糸は金色。
    腹の後ろ(糸疣)は柔らかい(後ろが弱い)。
    骨: body > head > fang_l/r・palp_l/r、body > abdomen > sapling・spinner、body > leg_l1〜4 > leg_l1b〜4b、leg_r1〜4 > leg_r1b〜4b。"""
    m = Model()
    (BARK, BARK2, BAND, MOSS, LEAF, FLOWER, AMBER, AMBER2, FANG, CHITIN, EYE, SILK, WOOD) = range(13)
    mats = {BARK: ('wood', (72, 54, 36)), BARK2: ('wood', (110, 84, 52)), BAND: ('hide', (196, 160, 60)), MOSS: ('fur', (80, 112, 50)),
            LEAF: ('fur', (96, 146, 58)), FLOWER: ('cloth', (200, 120, 190)), AMBER: ('glow', (255, 186, 70)), AMBER2: ('glow', (240, 140, 40)),
            FANG: ('horn', (40, 34, 32)), CHITIN: ('shell', (64, 52, 40)), EYE: ('eye', (255, 200, 80)), SILK: ('cloth', (232, 210, 120)),
            WOOD: ('wood', (130, 100, 64))}
    body = m.part(m.root, (0, 13.0, 0), name='body')                            # 頭胸部(低く構える)
    m.box(body, CHITIN, -4.5, -2.5, -5.0, 9.0, 5.0, 9.0)
    m.box(body, BARK2, -3.5, -3.2, -4.0, 7.0, 1.0, 7.0)                         # 背の甲の樹皮の模様
    m.box(body, BAND, -0.5, -3.4, -4.5, 1.0, 0.6, 8.0)
    head = m.part(body, (0, -0.5, -5.0), name='head')
    m.box(head, CHITIN, -3.0, -2.0, -3.0, 6.0, 4.0, 3.5)
    for i, (xx, yy) in enumerate(((-1.8, -2.2), (-0.6, -2.4), (0.6, -2.4), (1.8, -2.2), (-2.4, -1.2), (-1.0, -1.4), (1.0, -1.4), (2.4, -1.2))):
        m.box(head, EYE, xx - 0.35, yy, -3.2, 0.7, 0.7, 0.4)                     # 8 つの目
    for sx, s_ in ((1, 'l'), (-1, 'r')):
        f = m.part(head, (sx * 1.2, 1.5, -3.0), (rad(20), 0, 0), name='fang_' + s_)  # 黒い牙(鋏角)
        m.box(f, CHITIN, -0.9, 0, -0.9, 1.8, 2.5, 1.8)
        m.box(f, FANG, -0.4, 2.5, -0.9, 0.8, 2.2, 0.8)
        pp = m.part(head, (sx * 2.6, 1.0, -2.5), (rad(-30), 0, sx * rad(-15)), name='palp_' + s_)   # 触肢
        m.box(pp, BARK, -0.5, 0, -0.5, 1.0, 3.5, 1.0)
        m.box(pp, LEAF, -0.7, 3.2, -0.7, 1.4, 1.0, 1.4)
    ab = m.part(body, (0, -2.0, 4.0), (rad(-12), 0, 0), name='abdomen')         # 腹: 苔むした木のこぶ
    m.box(ab, BARK, -5.0, -5.0, 0, 10.0, 9.0, 14.0)                             # 丸いこぶ(芯と、角を落とした外の層)
    m.box(ab, BARK, -6.0, -4.0, 1.5, 12.0, 7.0, 11.0)
    m.box(ab, BARK, -4.0, -6.0, 1.5, 8.0, 11.0, 11.0)
    m.box(ab, BARK, -4.0, -4.0, -0.8, 8.0, 7.0, 16.0)
    m.box(ab, BARK2, -6.3, -3.0, 3.0, 12.6, 1.6, 8.0)                          # 年輪のような縞
    m.box(ab, BAND, -6.4, 0.0, 4.0, 12.8, 1.0, 6.0)
    m.box(ab, MOSS, -4.5, -6.8, 2.0, 9.0, 1.2, 10.0)
    m.box(ab, MOSS, -5.6, -5.2, 2.5, 1.2, 2.0, 8.0)
    m.box(ab, MOSS, 4.4, -5.2, 3.5, 1.2, 2.5, 7.0)
    for sx in (-1, 1):                                                         # こぶの脇の棚茸
        m.box(ab, WOOD, sx * 6.0 - (2.5 if sx < 0 else 0), 1.0, 8.0, 2.5, 0.8, 3.5)
        m.box(ab, WOOD, sx * 6.0 - (1.8 if sx < 0 else 0), -1.2, 9.5, 1.8, 0.8, 2.5)
    for (xx, yy, zz, w, h, d) in ((-6.3, -3.0, 5.0, 0.6, 4.0, 1.0), (5.7, -2.0, 7.0, 0.6, 3.5, 1.0), (-2.0, -6.2, 10.5, 4.0, 1.0, 0.6),
                                  (1.5, 4.8, 4.0, 1.0, 0.6, 5.0)):
        m.box(ab, AMBER, xx, yy, zz, w, h, d)                                    # こぶの割れ目から光る樹液
    m.box(ab, AMBER2, -1.5, -2.0, 14.9, 3.0, 3.0, 0.6)
    sp = m.part(ab, (0, -6.5, 6.0), name='sapling')                            # 背に根を張った若木とツツジの花
    m.box(sp, WOOD, -0.6, -7.0, -0.6, 1.2, 7.0, 1.2)
    m.box(sp, WOOD, -0.4, -5.0, -0.4, 3.0, 0.8, 0.8)
    m.box(sp, LEAF, -3.0, -10.0, -3.0, 6.0, 3.5, 6.0)
    m.box(sp, LEAF, 1.0, -7.0, -2.0, 4.0, 2.5, 4.0)
    for (xx, zz) in ((-2.0, -2.2), (1.2, 1.4), (2.8, -1.0), (-1.0, 2.0)):
        m.box(sp, FLOWER, xx, -10.4, zz, 1.2, 0.8, 1.2)
    for sx in (-1, 1):
        m.box(sp, MOSS, sx * 1.5 - (2.0 if sx < 0 else 0), -0.5, -1.5, 2.0, 0.8, 3.0)   # 根元の苔
    spn = m.part(ab, (0, 0, 15.0), name='spinner')                              # 糸疣(金の糸が垂れる)
    m.box(spn, CHITIN, -1.5, -1.5, 0, 3.0, 3.0, 1.5)
    m.box(spn, SILK, -0.3, 1.5, 0.6, 0.6, 5.0, 0.6)
    yaws = (-55, -20, 15, 48)
    for sx, s_ in ((1, 'l'), (-1, 'r')):
        for i in range(4):
            leg = m.part(body, (sx * 4.2, -0.5, -3.5 + i * 2.4), (0, sx * rad(-yaws[i]), sx * rad(-45)), name='leg_%s%d' % (s_, i + 1))
            L1 = 11.0 - abs(i - 1.5) * 0.6
            x0 = 0 if sx > 0 else -L1
            m.box(leg, BARK, x0, -0.9, -0.9, L1, 1.8, 1.8)
            for b in range(3):                                                 # 樹皮の縞(暗い黄と茶)
                m.box(leg, BAND, x0 + L1 * (0.2 + 0.3 * b), -1.0, -1.0, 1.2, 2.0, 2.0)
            m.box(leg, LEAF, (L1 - 1.2) * sx - (1.2 if sx < 0 else 0) + (0 if sx > 0 else 1.2) - (0 if sx > 0 else 1.2), -1.6, -1.4, 2.4, 1.2, 2.8)   # 関節の葉の房
            low = m.part(leg, (sx * L1, 0, 0), (0, 0, sx * rad(110)), name='leg_%s%db' % (s_, i + 1))
            L2 = 14.0 - abs(i - 1.5) * 0.5
            x1 = 0 if sx > 0 else -L2
            m.box(low, BARK2, x1, -0.7, -0.7, L2, 1.4, 1.4)
            m.box(low, BAND, x1 + L2 * 0.45, -0.8, -0.8, 1.2, 1.6, 1.6)
            m.box(low, FANG, (L2 - 1.5) * sx - (1.5 if sx < 0 else 0) + (0 if sx > 0 else 1.5) - (0 if sx > 0 else 1.5), -0.5, -0.5, 1.5, 1.0, 1.0)
    return m, mats, 10.0, []


def canopy_weaver_anims():
    """樹冠の織り主の動き。歩き = 4 本ずつ交互に(左 1・右 2・左 3・右 4 と その逆)脚を上げて前へ運ぶ。腹の若木が揺れる。
    技: bite = 身を沈めてから牙で噛みつく、swipe = 前の 2 対の脚を振り上げて薙ぐ、silk = 腹を前へ巻き込んで金の糸を撃つ、
    web = 腹を上げて網を投げる、reel = 糸を撃ってから脚で手繰り寄せる、spin = 後ろへ腹を振って糸を撒く、
    drop = 高く跳び上がって(上の糸へ)相手の上へ落ちる(後は脚が絡まって隙)、seeds = 第二形態。若木を震わせて樹液の種を降らせる、
    bloom = 第二形態。若木の花を開いて胞子と糸を周りに撒く、roar = 咆哮。"""
    mob = 'canopy_weaver'
    WL = 0.9

    def legs(pose, p, a=1.0):
        for s_, off in (('l', 0.0), ('r', 0.5)):
            for i in range(4):
                ph = (p + off + (0.5 if i % 2 else 0.0)) % 1.0
                q = math.sin(2 * math.pi * ph)
                lift = max(0.0, math.cos(2 * math.pi * ph))
                sx = 1 if s_ == 'l' else -1
                pose.r('leg_%s%d' % (s_, i + 1), y=a * 14 * q, z=sx * a * -12 * lift).r('leg_%s%db' % (s_, i + 1), z=sx * a * -10 * lift)
        return pose

    def sway(pose, t, a=1.0):
        pose.r('sapling', x=a * 4 * S(t, 2.2), z=a * 5 * S(t, 2.8)).r('abdomen', x=a * 2 * S(t, 2.0)).r('spinner', x=6 * S(t, 1.4))
        pose.r('palp_l', x=8 * S(t, 1.1)).r('palp_r', x=8 * S(t, 1.1, ph=0.4))
        return pose

    def idle(t):
        p = Pose().p('body', y=0.3 * S(t, 2.4)).r('fang_l', z=4 * max(0.0, S(t, 3.0))).r('fang_r', z=-4 * max(0.0, S(t, 3.0)))
        return sway(legs(p, t / 4.8, 0.15), t)

    def walk(t):
        p = (t / WL) % 1.0
        pose = Pose().p('body', y=0.4 * abs(math.sin(4 * math.pi * p)))
        return sway(legs(pose, p), t, 1.4)

    rest = pose_at(sample(4.8, idle), 0.0)
    a = {'idle': sample(4.8, idle), 'walk': sample(WL, walk, step=WL / 24)}
    FRONT = dict(leg_l1=(0, 0, -40), leg_r1=(0, 0, 40), leg_l2=(0, 0, -30), leg_r2=(0, 0, 30))
    a['bite'] = keyed(mob, 'bite', rest, P(body_p=(0, 1.5, 1.5), head=(15, 0, 0), fang_l=(0, 0, 30), fang_r=(0, 0, -30)),
                      P(body_p=(0, -0.5, -3.0), head=(-15, 0, 0), fang_l=(0, 0, -20), fang_r=(0, 0, 20)), hit=0.2)
    a['swipe'] = keyed(mob, 'swipe', rest, P(body=(-15, 0, 0), leg_l1=(0, -40, -70), leg_r1=(0, 40, 70), leg_l2=(0, -20, -50), leg_r2=(0, 20, 50)),
                       P(body=(10, 0, 0), leg_l1=(0, 50, -10), leg_r1=(0, -50, 10), leg_l2=(0, 40, -10), leg_r2=(0, -40, 10)), hit=0.25)
    a['silk'] = keyed(mob, 'silk', rest, P(abdomen=(-50, 0, 0), body=(-10, 0, 0), **FRONT), P(abdomen=(-70, 0, 0), spinner=(-30, 0, 0), body=(-15, 0, 0), **FRONT), hit=0.1)
    a['web'] = keyed(mob, 'web', rest, P(abdomen=(30, 0, 0), body_p=(0, 1.5, 0)), P(abdomen=(-60, 0, 0), spinner=(-40, 0, 0), body_p=(0, -1.0, 0), body=(-10, 0, 0)), hit=0.2)
    a['reel'] = keyed(mob, 'reel', rest, P(abdomen=(-55, 0, 0), **FRONT), P(abdomen=(-30, 0, 0), leg_l1=(0, 50, -20), leg_r1=(0, -50, 20), body_p=(0, 0, 2.0)), hit=0.5,
                      shake=lambda t: P(leg_l1=(0, 10 * S(t, 0.3), 0), leg_r1=(0, -10 * S(t, 0.3), 0)))
    a['spin'] = keyed(mob, 'spin', rest, P(body=(0, 30, 0), abdomen=(0, -20, 0)), P(body=(0, -40, 0), abdomen=(-20, 40, 0), spinner=(-40, 0, 0)), hit=0.25)

    def drop(t):
        ph, k = phase(t, mob, 'drop')
        if ph == 'wind':
            c = sm(k)
            return sway(legs(Pose().p('body', y=2.5 * c), 0, 0).r('abdomen', x=20 * c), t)
        if ph == 'act':                                                        # 宙で脚を広げて落ちる
            c = kp(k, [(0, 0.0), (0.3, 1.0), (1.0, 1.0)])
            pose = Pose().r('abdomen', x=-25 * c).r('head', x=-20 * c)
            for s_, sx in (('l', 1), ('r', -1)):
                for i in range(4):
                    pose.r('leg_%s%d' % (s_, i + 1), z=sx * 35 * c).r('leg_%s%db' % (s_, i + 1), z=sx * -30 * c)
            return pose
        r = 1 - sm(k)                                                          # 脚が絡まってもがく(隙)
        pose = Pose().p('body', y=3.0 * r).r('body', z=8 * r * S(t, 0.5))
        for s_, sx in (('l', 1), ('r', -1)):
            for i in range(4):
                pose.r('leg_%s%d' % (s_, i + 1), y=20 * r * S(t, 0.4, ph=i * 0.25), z=sx * 30 * r)
        return sway(pose, t)

    a['drop'] = sample(length(mob, 'drop'), drop, loop=False)
    a['seeds'] = keyed(mob, 'seeds', rest, P(abdomen=(25, 0, 0), sapling_s=(1.2, 1.2, 1.2)), P(abdomen=(-15, 0, 0), sapling=(-20, 0, 0), sapling_s=(1.35, 1.35, 1.35)), hit=0.2,
                       shake=lambda t: P(sapling=(0, 0, 10 * S(t, 0.15)), abdomen=(0, 0, 3 * S(t, 0.15))))
    a['bloom'] = keyed(mob, 'bloom', rest, P(body_p=(0, 2.0, 0), abdomen=(20, 0, 0)), P(body_p=(0, -1.5, 0), abdomen=(-30, 0, 0), sapling_s=(1.5, 1.5, 1.5),
                                                                                       **FRONT), hit=0.15, shake=lambda t: P(body=(0, 0, 3 * S(t, 0.12))))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(head=(-20, 0, 0), fang_l=(0, 0, 40), fang_r=(0, 0, -40), abdomen=(-30, 0, 0), **FRONT), hit=0.25,
                      shake=lambda t: P(body=(0, 0, 3 * S(t, 0.12))))

    def hold(pose, k):
        pose.p('body', y=0.8 * k)
        pose.r('abdomen', x=10 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=6 * c)
        for s_, sx in (('l', 1), ('r', -1)):
            for i in range(4):
                pose.r('leg_%s%d' % (s_, i + 1), z=sx * (30 * c + 30 * dead)).r('leg_%s%db' % (s_, i + 1), z=sx * (-60 * c - 40 * dead))
        return pose.r('abdomen', x=15 * c).r('head', x=15 * c)

    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', WL, 12.0, 0.0)], {}, {}


MOVES['canopy_weaver'] = {'bite': (12, 4, 14), 'swipe': (16, 6, 18), 'silk': (18, 6, 18), 'web': (20, 6, 20), 'reel': (18, 12, 18), 'spin': (14, 4, 16),
                          'drop': (22, 18, 40), 'seeds': (24, 30, 20), 'bloom': (22, 4, 24), 'roar': (0, 30, 10)}
BOUNDS['canopy_weaver'] = tuple(int(math.ceil(v * BOSS_GROW)) for v in (4, 2))
BOSS_SCALE['canopy_weaver'] = BOSS_GROW
MOBS['canopy_weaver'] = ((lambda: scale_model(canopy_weaver(), BOSS_GROW)), (lambda: scale_anims(canopy_weaver_anims(), BOSS_GROW)), 'drop')



# ================================================================== 灰都の上へ登るダンジョン「浮き島の連なり」の主「灰都の空守り」(2026-11-29)
def sky_warden():
    """灰都の空守り(灰都の浮き島の連なりの一番上の島の主。Lv57)。ボスの元の大きさ(さらにボスの 1.5 倍)。
    調べた事(2026-11-29 に Web で調査):
    - モチーフ = ゴシックの大聖堂の屋根のガーゴイル(雨樋の口。名はフランス語の「喉」から。屋根の縁から突き出て、口から雨水を壁の外へ吐く)。
      魔除け・守りの像とされ、ルーアンの竜ガルグイユを聖人が鎮めて頭を教会に掲げた言い伝えがある。
    - モンハンの近いモンスター = クシャルダオラ(鋼の体の風の古龍。風の弾と線を吐き、地を這う竜巻を呼び、空から舞い降りて爪で叩く。
      体に風の鎧をまとい、頭を壊すと風が弱まる)。考え方だけ借りる: 風の息・残る竜巻・空からの急降下・風の鎧。形・名前・絵は写さない。
    コンセプト(空の番人): 灰都の宮殿の屋根にいた雨樋の守り像が、島を浮かべた力(泣く黒曜石の核)を胸に宿して動き出した。
    体は灰の石(黒石の縁と金の飾り)、胸の真ん中で紫の核が光り、翼は宮殿の屋根瓦の板が鎖で繋がって宙に浮く(板と板の間は空いている)。
    口は雨樋の喉のまま長く突き出て、奥で灰の火が燃える。角は屋根の飾りの尖塔。背の核の後ろは石が薄い(後ろが弱い)。
    骨: body > thigh_l/r > shin_l/r > foot_l/r・tail1 > tail2 > tail3、body > chest > neck > head > jaw・horn、chest > arm_l/r > forearm_l/r、
    chest > wing_l/r > wing_l2/r2。"""
    m = Model()
    (STONE, STONE2, DARK, GOLD, CORE, EMBER, TILE, CHAIN, CLAW, ASH) = range(10)
    mats = {STONE: ('stone', (128, 124, 120)), STONE2: ('stone', (104, 100, 98)), DARK: ('stone', (58, 52, 60)), GOLD: ('gold', (212, 172, 80)),
            CORE: ('glow', (190, 90, 255)), EMBER: ('glow', (255, 140, 50)), TILE: ('stone', (66, 60, 72)), CHAIN: ('chain', (96, 96, 106)),
            CLAW: ('horn', (40, 36, 42)), ASH: ('stone', (156, 152, 146))}
    body = m.part(m.root, (0, 10.0, 1.0), name='body')                          # 腰
    m.box(body, STONE, -4.0, -2.5, -2.5, 8.0, 5.0, 5.5)
    m.box(body, DARK, -4.3, 1.5, -2.8, 8.6, 1.2, 6.0)                          # 黒石の帯
    m.box(body, GOLD, -0.8, 1.4, -3.0, 1.6, 1.4, 0.5)
    for sx, s_ in ((1, 'l'), (-1, 'r')):                                      # 逆関節の脚(屋根に蹲る像の脚)
        th = m.part(body, (sx * 3.2, 1.0, 0), (rad(-35), 0, 0), name='thigh_' + s_)
        m.box(th, STONE, -1.8, 0, -1.8, 3.6, 7.0, 3.6)
        m.box(th, ASH, -1.9, 2.0, -2.0, 3.8, 1.0, 0.4)
        sh = m.part(th, (0, 7.0, 0), (rad(70), 0, 0), name='shin_' + s_)
        m.box(sh, STONE2, -1.4, 0, -1.4, 2.8, 6.5, 2.8)
        ft = m.part(sh, (0, 6.5, 0), (rad(-35), 0, 0), name='foot_' + s_)
        m.box(ft, STONE2, -1.6, 0, -3.0, 3.2, 1.4, 4.0)
        for i in range(3):
            m.box(ft, CLAW, -1.4 + i * 1.1, 0.2, -4.6, 0.7, 1.0, 1.8)
    t1 = m.part(body, (0, 0, 3.0), (rad(25), 0, 0), name='tail1')               # 石の尾(先は尖塔の飾り)
    m.box(t1, STONE, -1.5, -1.5, 0, 3.0, 3.0, 6.0)
    t2 = m.part(t1, (0, 0, 6.0), (rad(15), 0, 0), name='tail2')
    m.box(t2, STONE2, -1.1, -1.1, 0, 2.2, 2.2, 6.0)
    m.box(t2, DARK, -1.2, -1.6, 2.0, 2.4, 0.6, 2.0)
    t3 = m.part(t2, (0, 0, 6.0), (rad(10), 0, 0), name='tail3')
    m.box(t3, STONE2, -0.8, -0.8, 0, 1.6, 1.6, 4.0)
    m.box(t3, GOLD, -1.2, -1.2, 4.0, 2.4, 2.4, 1.0)
    m.box(t3, DARK, -0.5, -0.5, 5.0, 1.0, 1.0, 2.5)
    chest = m.part(body, (0, -2.5, -0.5), (rad(28), 0, 0), name='chest')       # 前へ屈んだ胸
    m.box(chest, STONE, -5.0, -9.0, -3.5, 10.0, 9.0, 7.0)
    m.box(chest, DARK, -5.3, -9.3, 2.0, 10.6, 9.6, 1.6)                         # 背の黒石の板
    m.box(chest, DARK, -1.6, -7.0, -3.9, 3.2, 4.0, 0.6)                         # 核の枠
    m.box(chest, CORE, -1.1, -6.5, -4.1, 2.2, 3.0, 0.6)                         # 胸の核(紫に光る)
    m.box(chest, CORE, -0.6, -6.0, 3.4, 1.2, 2.0, 0.4)                          # 背の核の光(石が薄い)
    for sx in (-1, 1):
        m.box(chest, GOLD, sx * 4.0 - (1.0 if sx < 0 else 0), -9.6, -3.0, 1.0, 1.0, 5.5)   # 肩の金の飾り
        m.box(chest, ASH, sx * 3.0 - (1.6 if sx < 0 else 0), -3.0, -3.8, 1.6, 2.6, 0.5)
    for sx, s_ in ((1, 'l'), (-1, 'r')):                                      # 腕と爪
        arm = m.part(chest, (sx * 5.5, -7.5, -0.5), (rad(25), 0, sx * rad(-15)), name='arm_' + s_)
        m.box(arm, STONE, -1.6, -0.5, -1.6, 3.2, 7.0, 3.2)
        m.box(arm, GOLD, -1.8, 0.5, -1.8, 3.6, 0.8, 3.6)
        fa = m.part(arm, (0, 6.5, 0), (rad(-50), 0, 0), name='forearm_' + s_)
        m.box(fa, STONE2, -1.3, 0, -1.3, 2.6, 6.0, 2.6)
        for i in range(3):
            f = m.part(fa, (-0.9 + i * 0.9, 6.0, -0.6), (rad(-20), 0, 0))
            m.box(f, STONE2, -0.4, 0, -0.4, 0.8, 1.8, 0.8)
            m.box(f, CLAW, -0.35, 1.8, -0.6, 0.7, 2.0, 0.7)
    for sx, s_ in ((1, 'l'), (-1, 'r')):                                      # 翼: 鎖で繋がった屋根瓦の板が宙に浮く
        w1 = m.part(chest, (sx * 3.0, -8.0, 2.8), (rad(-20), sx * rad(-25), sx * rad(-30)), name='wing_' + s_)
        x0 = 0 if sx > 0 else -12.0
        m.box(w1, DARK, x0, -0.8, -0.8, 12.0, 1.6, 1.6)                         # 翼の骨(黒石の梁)
        m.box(w1, GOLD, (11.0 if sx > 0 else -12.0), -1.2, -1.2, 1.0, 2.4, 2.4)
        for i in range(4):
            xx = (1.5 + i * 2.8) * sx - (2.3 if sx < 0 else 0)
            m.box(w1, TILE, xx, 1.4 + i * 0.3, -0.5, 2.3, 7.0 - i * 0.8, 0.8)    # 瓦の板(梁から下へ、間を空けて)
            m.box(w1, ASH, xx, 1.4 + i * 0.3, -0.7, 2.3, 0.8, 1.0)
            m.box(w1, CHAIN, xx + 1.0, 0.6, -0.2, 0.3, 1.0, 0.3)                 # 板を吊る鎖
        w2 = m.part(w1, (sx * 12.0, 0, 0), (0, 0, sx * rad(-25)), name='wing_%s2' % s_)
        x1 = 0 if sx > 0 else -10.0
        m.box(w2, DARK, x1, -0.6, -0.6, 10.0, 1.2, 1.2)
        for i in range(3):
            xx = (1.0 + i * 3.0) * sx - (2.4 if sx < 0 else 0)
            m.box(w2, TILE, xx, 1.2, -0.4, 2.4, 9.0 - i * 1.5, 0.8)
            m.box(w2, CHAIN, xx + 1.0, 0.4, -0.15, 0.3, 1.0, 0.3)
        m.box(w2, DARK, (9.0 if sx > 0 else -10.0), -2.5, -0.5, 1.0, 3.0, 1.0)   # 翼の先の尖塔
    neck = m.part(chest, (0, -9.0, -1.5), (rad(-40), 0, 0), name='neck')
    m.box(neck, STONE2, -1.8, -4.0, -1.8, 3.6, 4.0, 3.6)
    head = m.part(neck, (0, -4.0, 0), (rad(10), 0, 0), name='head')            # 雨樋の喉の頭(口が長く突き出る)
    m.box(head, STONE, -3.0, -3.5, -3.0, 6.0, 5.0, 5.0)
    m.box(head, STONE, -2.0, -2.5, -8.5, 4.0, 3.0, 5.5)                          # 長い口(雨樋)
    m.box(head, DARK, -2.1, -2.7, -8.6, 4.2, 0.6, 5.0)                           # 樋の溝の縁
    m.box(head, EMBER, -1.0, -1.0, -8.7, 2.0, 1.2, 0.4)                          # 喉の奥の灰の火
    m.box(head, STONE2, -3.2, -4.0, -3.2, 1.2, 1.4, 1.4)                         # 眉の張り
    m.box(head, STONE2, 2.0, -4.0, -3.2, 1.2, 1.4, 1.4)
    for sx in (-1, 1):
        m.box(head, CLAW, sx * 1.6 - (0.3 if sx < 0 else 0), 0.4, -8.0, 0.4, 1.4, 0.4)   # 牙
        m.box(head, STONE2, sx * 3.0 - (0.8 if sx < 0 else 0), -2.0, -1.5, 0.8, 2.6, 2.0)  # 耳の飾り
    jaw = m.part(head, (0, 1.5, -2.5), name='jaw')
    m.box(jaw, STONE2, -1.8, 0, -5.5, 3.6, 1.4, 5.5)
    m.box(jaw, EMBER, -0.8, -0.2, -5.0, 1.6, 0.3, 3.5)
    horn = m.part(head, (0, -3.5, -0.5), name='horn')                          # 屋根の尖塔の角
    for sx in (-1, 1):
        h1 = m.part(horn, (sx * 1.8, 0, 0), (rad(-40), 0, sx * rad(-12)))
        m.box(h1, DARK, -0.7, -4.0, -0.7, 1.4, 4.0, 1.4)
        m.box(h1, GOLD, -0.9, -4.6, -0.9, 1.8, 0.6, 1.8)
        m.box(h1, DARK, -0.4, -6.5, -0.4, 0.8, 2.0, 0.8)
    decals = [(EMBER, head, -2.4, -3.0, -3.1, 0.9, 0.7, 0.2), (EMBER, head, 1.5, -3.0, -3.1, 0.9, 0.7, 0.2)]
    return m, mats, 10.0, decals


def sky_warden_anims():
    """灰都の空守りの動き。蹲った像のように前へ屈み、翼の瓦がゆっくり上下に揺れる(鎖で吊られて浮いている)。歩きは逆関節の脚で重く運ぶ。
    技: claw = 右の爪を振りかぶって薙ぐ、tail = 体を回して石の尾で後ろを打つ、gust = 翼を大きく打って前へ風を起こす(吹き飛ばす)、
    breath = 首を引いてから雨樋の口から灰の火を前へ吐く、shards = 翼を振って瓦の破片を相手の周りへ降らせる、tornado = 翼で巻いて相手の所に竜巻を残す、
    dive = 高く舞い上がってから相手へ急降下(後は地に爪を立てて隙)、stomp = 両腕を上げて床を叩く、
    lift = 第二形態。胸の核を開いて周りを浮かせる、skyfall = 第二形態。天を仰いで空から石を降らせる、roar = 咆哮。"""
    mob = 'sky_warden'
    WL = 1.3

    def flutter(pose, t, a=1.0):
        for s_, sx in (('l', 1), ('r', -1)):
            pose.r('wing_' + s_, z=sx * a * 8 * S(t, 2.4)).r('wing_%s2' % s_, z=sx * a * 10 * S(t, 2.4, ph=0.2))
        pose.r('tail1', y=6 * S(t, 3.2)).r('tail2', y=8 * S(t, 3.2, ph=0.2)).r('tail3', y=10 * S(t, 3.2, ph=0.4))
        return pose

    def idle(t):
        p = Pose().r('neck', x=3 * S(t, 3.0)).r('head', y=10 * S(t, 5.0)).r('jaw', x=4 * max(0.0, S(t, 2.6))).p('body', y=0.3 * S(t, 3.0))
        return flutter(p, t)

    def walk(t):
        p = (t / WL) % 1.0
        pose = Pose().p('body', y=0.8 * abs(math.sin(2 * math.pi * p)))
        for s_, ph in (('l', 0.0), ('r', 0.5)):
            q = math.sin(2 * math.pi * (p + ph))
            pose.r('thigh_' + s_, x=-24 * q).r('shin_' + s_, x=18 * max(0.0, -q)).r('foot_' + s_, x=10 * q)
            pose.r('arm_' + s_, x=12 * q)
        return flutter(pose.r('chest', z=3 * S(t, WL)), t, 0.6)

    rest = pose_at(sample(3.0, idle), 0.0)
    a = {'idle': sample(6.0, idle), 'walk': sample(WL, walk, step=WL / 24)}
    WINGS_UP = dict(wing_l=(0, 0, -50), wing_r=(0, 0, 50), wing_l2=(0, 0, -30), wing_r2=(0, 0, 30))
    WINGS_DOWN = dict(wing_l=(0, 0, 40), wing_r=(0, 0, -40), wing_l2=(0, 0, 30), wing_r2=(0, 0, -30))
    a['claw'] = keyed(mob, 'claw', rest, P(chest=(-10, 25, 0), arm_r=(-130, 0, -20), forearm_r=(-40, 0, 0)),
                      P(chest=(15, -30, 0), arm_r=(-40, 0, 40), forearm_r=(-10, 0, 0), body_p=(0, 0, -2.0)), hit=0.2)
    a['tail'] = keyed(mob, 'tail', rest, P(body=(0, -30, 0), tail1=(0, 40, 0), tail2=(0, 30, 0)),
                      P(body=(0, 60, 0), tail1=(0, -50, 0), tail2=(0, -40, 0), tail3=(0, -30, 0)), hit=0.25)
    a['gust'] = keyed(mob, 'gust', rest, P(chest=(-20, 0, 0), body_p=(0, -1.0, 1.5), **WINGS_UP), P(chest=(20, 0, 0), body_p=(0, 0.5, -1.0), **WINGS_DOWN), hit=0.2)
    a['breath'] = keyed(mob, 'breath', rest, P(neck=(-40, 0, 0), head=(-20, 0, 0), jaw=(20, 0, 0), chest=(-15, 0, 0)),
                        P(neck=(10, 0, 0), head=(5, 0, 0), jaw=(45, 0, 0), chest=(10, 0, 0)), hit=0.15, shake=lambda t: P(head=(0, 6 * S(t, 0.5), 0)))
    a['shards'] = keyed(mob, 'shards', rest, P(chest=(-10, 0, 0), **WINGS_UP), P(chest=(10, 0, 0), **WINGS_DOWN), hit=0.25,
                        shake=lambda t: P(wing_l2=(0, 0, 8 * S(t, 0.2)), wing_r2=(0, 0, -8 * S(t, 0.2))))
    a['tornado'] = keyed(mob, 'tornado', rest, P(body=(0, 40, 0), **WINGS_UP), P(body=(0, -50, 0), chest=(10, 0, 0), **WINGS_DOWN), hit=0.3)

    def dive(t):
        ph, k = phase(t, mob, 'dive')
        if ph == 'wind':                                                       # 翼を打って舞い上がる
            c = sm(k)
            p = Pose().p('body', y=-14 * c).r('chest', x=-20 * c)
            for s_, sx in (('l', 1), ('r', -1)):
                p.r('wing_' + s_, z=sx * -45 * S(t, 0.35)).r('wing_%s2' % s_, z=sx * -25 * S(t, 0.35, ph=0.15))
                p.r('thigh_' + s_, x=30 * c).r('shin_' + s_, x=40 * c)
            return p
        if ph == 'act':                                                        # 翼を畳んで頭から突っ込む
            c = sm(min(1.0, k * 2))
            p = Pose().p('body', y=-14 * (1 - c)).r('chest', x=40 * c).r('neck', x=20 * c)
            for s_, sx in (('l', 1), ('r', -1)):
                p.r('wing_' + s_, z=sx * 60 * c).r('arm_' + s_, x=-90 * c)
            return p
        r = 1 - sm(k)                                                          # 爪を床に立てて息を吐く(隙)
        p = Pose().r('chest', x=45 * r).r('neck', x=25 * r).p('body', y=2.0 * r)
        for s_, sx in (('l', 1), ('r', -1)):
            p.r('arm_' + s_, x=-40 * r).r('wing_' + s_, z=sx * 30 * r)
        return flutter(p, t, 0.3)

    a['dive'] = sample(length(mob, 'dive'), dive, loop=False)
    a['stomp'] = keyed(mob, 'stomp', rest, P(chest=(-30, 0, 0), arm_l=(-160, 0, 10), arm_r=(-160, 0, -10), body_p=(0, -1.5, 0)),
                       P(chest=(35, 0, 0), arm_l=(-40, 0, 0), arm_r=(-40, 0, 0), body_p=(0, 1.5, -1.0)), hit=0.15)
    a['lift'] = keyed(mob, 'lift', rest, P(chest=(-25, 0, 0), arm_l=(-60, 0, 60), arm_r=(-60, 0, -60), **WINGS_UP),
                      P(chest=(-35, 0, 0), arm_l=(-90, 0, 80), arm_r=(-90, 0, -80), neck=(-30, 0, 0), jaw=(40, 0, 0), **WINGS_UP), hit=0.3,
                      shake=lambda t: P(chest=(0, 0, 3 * S(t, 0.15))))
    a['skyfall'] = keyed(mob, 'skyfall', rest, P(neck=(-50, 0, 0), head=(-25, 0, 0), **WINGS_UP), P(neck=(-60, 0, 0), head=(-30, 0, 0), jaw=(50, 0, 0), **WINGS_UP), hit=0.2,
                         shake=lambda t: P(wing_l=(0, 0, -6 * S(t, 0.2)), wing_r=(0, 0, 6 * S(t, 0.2))))
    a['roar'] = keyed(mob, 'roar', rest, P(chest=(15, 0, 0)), P(chest=(-25, 0, 0), neck=(-35, 0, 0), head=(-20, 0, 0), jaw=(55, 0, 0), **WINGS_UP), hit=0.25,
                      shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12))))

    def hold(pose, k):
        pose.p('body', y=0.8 * k)
        pose.r('chest', x=12 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=6 * c)
        for s_, sx in (('l', 1), ('r', -1)):
            pose.r('thigh_' + s_, x=-60 * c).r('shin_' + s_, x=90 * c).r('wing_' + s_, z=sx * (50 * c + 20 * dead))
        return pose.r('chest', x=40 * c + 20 * dead).r('neck', x=20 * c).r('jaw', x=25 * dead)

    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', WL, 14.0, 0.0)], {}, {}


MOVES['sky_warden'] = {'claw': (12, 4, 14), 'tail': (16, 4, 18), 'gust': (18, 6, 20), 'breath': (22, 20, 20), 'shards': (20, 30, 18), 'tornado': (22, 6, 22),
                       'dive': (26, 16, 40), 'stomp': (18, 4, 20), 'lift': (24, 12, 24), 'skyfall': (24, 30, 20), 'roar': (0, 30, 10)}
BOUNDS['sky_warden'] = tuple(int(math.ceil(v * BOSS_GROW)) for v in (3, 3))
BOSS_SCALE['sky_warden'] = BOSS_GROW
MOBS['sky_warden'] = ((lambda: scale_model(sky_warden(), BOSS_GROW)), (lambda: scale_anims(sky_warden_anims(), BOSS_GROW)), 'dive')


def glacier_mammoth_base():
    """氷河担ぎの古象(グラシエの中ボス。氷の砦と坑の町の奥の廃坑。元の大きさ)。骨の名前は角猪と同じ(歩きと反応は角猪の動き)。鼻は trunk1〜3 を足した。
    実物のマンモス(調べた事): 肩が高く盛り上がり(脂肪のこぶ)、背は腰へ向かって下がる。頭は大きく丸い山形、耳は小さい(寒さに耐える)。
    長い毛の外套が腹の下まで垂れ、尾は短い。牙は長く、外へ開いてから内へ巻く。脚は太い柱で、足の裏は丸い。鼻で掴み・振り回す。
    借りた考え(形・名前は写さない): モンスターハンターの牙獣の大きいものは、牙で薙いで、前脚を上げて踏み下ろし、雪を撒き上げて体当たりする。
    背に重いものを負った獣は、体を揺すって背から物を落とす → 牙の薙ぎ払い、立ち上がりの踏み下ろし、背の氷を揺すり落とす技にする。
    ファンタジーの姿(コンセプト「山脈の氷河の底で眠っていた古い象。硬貨の買い手が坑を掘って氷ごと掘り起こし、鍵狩りが砦の番に鎖で繋ぐ」):
    背に掘り起こされた時の氷河の塊が丸ごと凍りついて残り、山のように盛り上がる。塊の中に鉱脈と、封印の古い鍵(錆びた金)が閉じ込められて光る。
    牙は青い氷の結晶に置き換わって大きく巻き、鼻の先と脚に鍵狩りの鉄の枷と切れた鎖。crest = 背の氷河の塊(怒ると膨らむ)。"""
    m = Model()
    FUR, FUR_D, SKIN, ICE, ICE_D, GLOW, ORE, KEY, IRON, EYE, TUSK = range(11)
    mats = {FUR: ('fur', (96, 64, 42)), FUR_D: ('fur', (64, 42, 30)), SKIN: ('hide', (70, 58, 52)), ICE: ('crystal', (168, 216, 240)),
            ICE_D: ('crystal', (110, 168, 214)), GLOW: ('glow', (170, 236, 255)), ORE: ('stone', (96, 92, 100)), KEY: ('gold', (176, 132, 60)),
            IRON: ('metal', (88, 90, 96)), EYE: ('glow', (190, 240, 255)), TUSK: ('crystal', (200, 236, 255))}
    body = m.part(m.root, (0, 16.2, 0), name='body')
    chest = m.part(body, (0, 0, 0), name='chest')
    loin = m.part(body, (0, 0, 0), name='loin')
    m.box(chest, FUR, -5.5, -5.5, -10.5, 11, 10, 10.5)                       # 胸と肩のこぶ
    m.box(chest, FUR_D, -4.5, -7.5, -9.0, 9, 2.4, 6)
    m.box(loin, FUR, -5.0, -4.0, 0, 10, 8.4, 9.5)                             # 腰は低い
    for side in (-1, 1):                                                     # 腹の下まで垂れる毛の外套
        for z0, ln in ((-10, 5.5), (-5, 6.0), (0, 5.4), (5, 4.6)):
            m.box(chest if z0 < 0 else loin, FUR_D, -0.6, 0, -2.5, 1.2, ln - 1.6, 5, off=(side * 5.4, 3.0, z0 + 2.5), rot=(0, 0, side * rad(-4)))
    m.box(loin, FUR_D, -4.6, 4.2, 0.5, 9.2, 2.2, 8.5)
    crest = m.part(chest, (0, -5.6, -1.0), name='crest')                     # 背の氷河の塊(低く広い台に、傾いた氷の柱が何本も突き出る)
    m.box(crest, ICE_D, -5.6, -2.6, -8.0, 11.2, 3.0, 15)
    m.box(crest, ICE, -4.4, -4.6, -6.5, 8.8, 2.4, 11)
    for (x, z, w, h, rx, rz, mat) in ((-2.2, -4.0, 3.4, 7.5, 18, -14, ICE), (1.8, -1.0, 3.0, 9.5, -6, 12, ICE_D), (-1.0, 2.5, 2.6, 6.0, -22, -8, ICE),
                                       (3.4, 3.5, 2.0, 4.5, -10, 30, ICE), (-4.0, 0.5, 2.0, 4.0, 4, -34, ICE_D), (0.4, -6.4, 2.2, 4.6, 34, 6, ICE_D),
                                       (4.6, -4.6, 1.8, 3.4, 12, 40, ICE), (-4.4, 4.6, 1.6, 3.0, -30, -26, ICE)):
        m.box(crest, mat, -w / 2, -h, -w / 2, w, h, w, off=(x, -4.0, z), rot=(rad(rx), 0, rad(rz)))
        m.box(crest, GLOW, -0.25, -h * 0.8, -0.25, 0.5, h * 0.6, 0.5, off=(x, -4.0, z), rot=(rad(rx), 0, rad(rz)))   # 光る芯
    for side in (-1, 1):                                                     # 脇腹へ垂れる氷
        m.box(crest, ICE, -0.8, 0, -3.0, 1.6, 3.6, 6.0, off=(side * 5.6, -1.0, -2.0), rot=(0, 0, side * rad(-10)))
        m.box(crest, ICE_D, -0.6, 0, -1.5, 1.2, 4.4, 3.0, off=(side * 5.7, -1.0, 4.0), rot=(0, 0, side * rad(-6)))
    for (x, y, z) in ((-3.0, -4.0, -2.0), (2.6, -3.4, 2.0), (-0.4, -4.4, 5.0), (3.8, -2.0, -5.0)):
        m.box(crest, ORE, -0.8, -0.8, -0.8, 1.6, 1.6, 1.6, off=(x, y, z), rot=(rad(30), rad(20), 0))   # 閉じ込められた鉱石
    m.box(crest, KEY, -0.5, -6.0, -0.5, 1.0, 6.0, 1.0, off=(-2.8, -4.2, 1.0), rot=(rad(-28), 0, rad(-24)))   # 封印の古い鍵(柄が斜めに突き出る)
    m.box(crest, KEY, -1.5, -1.5, -0.4, 3.0, 3.0, 0.8, off=(-5.4, -9.4, 3.6), rot=(rad(-28), 0, rad(-24)))
    for s_, sx in (('l', 1), ('r', -1)):
        sc = m.part(chest, (sx * 4.6, -0.5, -7.5), (rad(-15), 0, 0), name='scapula_f' + s_)
        m.box(sc, FUR, -1.6 if sx > 0 else -2.4, -1.0, -2.0, 4.0, 3.8, 4.0)
        arm = m.part(sc, (sx * 0.4, 2.6, 0), (rad(55), 0, 0), name='arm_f' + s_)
        m.box(arm, FUR, -1.9, -0.5, -1.9, 3.8, 3.6, 3.8)
        fa = m.part(arm, (0, 3.2, 0), (rad(-40), 0, 0), name='forearm_f' + s_)
        m.box(fa, FUR_D, -1.7, -0.2, -1.7, 3.4, 3.2, 3.4)
        pa = m.part(fa, (0, 3.0, 0), (rad(-6), 0, 0), name='pastern_f' + s_)
        m.box(pa, SKIN, -1.6, -0.2, -1.6, 3.2, 1.4, 3.2)
        m.box(pa, IRON, -1.9, 0.0, -1.9, 3.8, 0.8, 3.8)                     # 鉄の枷
        paw = m.part(pa, (0, 1.6, 0), (rad(6), 0, 0), name='paw_f' + s_)
        m.box(paw, SKIN, -1.9, -0.9, -2.0, 3.8, 1.6, 3.8)
        for xx in (-1.1, 0.0, 1.1):
            m.box(paw, TUSK, xx - 0.35, -0.2, -2.3, 0.7, 0.8, 0.5)
        th = m.part(loin, (sx * 3.6, 1.0, 7.0), (rad(-25), 0, 0), name='thigh_h' + s_)
        m.box(th, FUR, -1.9, -1.4, -2.0, 3.8, 4.8, 4.0)
        sh = m.part(th, (0, 4.0, 0), (rad(62), 0, 0), name='shin_h' + s_)
        m.box(sh, FUR_D, -1.6, -0.2, -1.6, 3.2, 3.8, 3.2)
        hk = m.part(sh, (0, 3.6, 0), (rad(-40), 0, 0), name='hock_h' + s_)
        m.box(hk, SKIN, -1.5, -0.2, -1.5, 3.0, 2.2, 3.0)
        pw = m.part(hk, (0, 2.3, 0), (rad(4), 0, 0), name='paw_h' + s_)
        m.box(pw, SKIN, -1.8, -0.7, -2.0, 3.6, 1.2, 3.8)
        if sx > 0:
            m.box(hk, IRON, -1.8, 0.4, -1.8, 3.6, 0.8, 3.6)
            m.box(hk, IRON, -0.3, 1.2, -0.3, 0.6, 2.6, 0.6, off=(1.6, 0, 0.6))   # 切れた鎖
    neck = m.part(chest, (0, -1.5, -10.5), (rad(10), 0, 0), name='neck')
    m.box(neck, FUR, -4.0, -3.5, -2.8, 8.0, 7.0, 3.2)
    head = m.part(neck, (0, 0.0, -2.6), (rad(10), 0, 0), name='head')
    m.box(head, FUR, -4.3, -4.6, -5.6, 8.6, 8.4, 6.2)                         # 頭
    m.box(head, FUR_D, -3.2, -8.4, -4.6, 6.4, 3.8, 5.0)                       # 山形の頭頂
    m.box(head, FUR_D, -1.8, -10.0, -3.6, 3.6, 1.8, 3.0)
    m.box(head, SKIN, -2.4, 0.8, -6.2, 4.8, 3.6, 1.6)                         # 鼻の付け根
    for sx in (-1, 1):
        ear = m.part(head, (sx * 3.9, -1.6, -1.6), name='ear_' + ('l' if sx > 0 else 'r'))
        m.box(ear, FUR_D, -0.6 if sx > 0 else -1.0, -1.2, -1.0, 1.6, 2.4, 2.0)
        # 牙: 外へ開いてから内へ巻く青い氷の結晶(3 節)
        t1 = m.part(head, (sx * 2.2, 2.4, -5.4), (rad(-60), sx * rad(-18), 0), name='tusk1_' + ('l' if sx > 0 else 'r'))
        m.box(t1, TUSK, -1.1, -1.1, -5.5, 2.2, 2.2, 5.5)
        t2 = m.part(t1, (0, 0, -5.2), (rad(-30), sx * rad(20), 0))
        m.box(t2, TUSK, -0.9, -0.9, -5.0, 1.8, 1.8, 5.0)
        m.box(t2, GLOW, -0.3, -0.9, -4.0, 0.6, 0.3, 3.0)
        t3 = m.part(t2, (0, 0, -4.8), (rad(-40), sx * rad(30), 0))
        m.box(t3, ICE, -0.7, -0.7, -3.4, 1.4, 1.4, 3.4)
        m.box(t3, ICE_D, -1.2, -1.2, -1.8, 2.4, 2.4, 1.0)                    # 結晶の節
        m.box(t3, ICE_D, -0.5, -1.8, -2.6, 1.0, 1.0, 1.0, rot=(rad(30), 0, 0))
    jaw = m.part(head, (0, 2.6, -3.4), name='jaw')
    m.box(jaw, SKIN, -1.8, 0, -2.4, 3.6, 1.6, 2.8)
    tr1 = m.part(head, (0, 2.8, -6.0), (rad(10), 0, 0), name='trunk1')       # 鼻
    m.box(tr1, SKIN, -1.5, 0, -1.5, 3.0, 4.4, 3.0)
    tr2 = m.part(tr1, (0, 4.2, 0), (rad(8), 0, 0), name='trunk2')
    m.box(tr2, SKIN, -1.2, 0, -1.2, 2.4, 4.0, 2.4)
    m.box(tr2, IRON, -1.5, 1.4, -1.5, 3.0, 0.8, 3.0)                         # 鼻の枷
    tr3 = m.part(tr2, (0, 3.8, 0), (rad(-20), 0, 0), name='trunk3')
    m.box(tr3, SKIN, -0.9, 0, -0.9, 1.8, 3.2, 1.8)
    m.box(tr3, FUR_D, -1.1, 2.8, -1.4, 2.2, 0.8, 1.6)
    t1 = m.part(loin, (0, -1.5, 9.4), (rad(30), 0, 0), name='tail1')
    m.box(t1, FUR_D, -0.7, -0.7, 0, 1.4, 1.4, 2.6)
    t2 = m.part(t1, (0, 0, 2.4), (rad(10), 0, 0), name='tail2')
    m.box(t2, FUR_D, -1.0, -1.0, 0, 2.0, 2.0, 2.0)
    decals = [(EYE, head, -3.85, -1.2, -4.0, 0.4, 0.8, 0.8), (EYE, head, 3.45, -1.2, -4.0, 0.4, 0.8, 0.8)]
    return m, mats, 10.0, decals


MAMMOTH_K = 1.4


def glacier_mammoth():
    return scale_model(glacier_mammoth_base(), MAMMOTH_K)


def glacier_mammoth_anims():
    """氷河担ぎの古象の動き。歩き・走り・反応は角猪の動き(同じ骨の名前)。gore = 牙の薙ぎ払い(右から左)、charge = 突進、bristle = 背の氷を膨らませて守る、
    rear = 立ち上がって踏み下ろす、trunk = 鼻の打ち下ろし、shake = 体を揺すって背の氷を落とす、breath = 鼻から冷気を吹く、avalanche = 雪崩(第二形態。2 度踏み鳴らす)、roar = 咆哮。"""
    mob = 'glacier_mammoth'
    a, gaits, checks, pts = boar_anims(mob, glacier_mammoth_base, stride=0.6)
    rest = pose_at(a['idle'], 0.0)
    a['gore'] = keyed(mob, 'gore', rest, P(neck=(-10, 30, 0), head=(0, 20, -10)), P(neck=(10, -35, 0), head=(0, -25, 12), body_p=(0, 0, -1.5)), hit=0.25)
    a['charge'] = keyed(mob, 'charge', rest, P(neck=(18, 0, 0), body_p=(0, -0.6, 1.0), trunk1=(-30, 0, 0)), P(neck=(24, 0, 0), body_p=(0, -0.4, -3.0), trunk1=(-50, 0, 0)), hit=0.0,
                        shake=lambda t: P(body=(3 * S(t, 0.25), 0, 0)))
    a['bristle'] = keyed(mob, 'bristle', rest, P(crest_s=(1.2, 1.2, 1.2), body_p=(0, -0.6, 0), neck=(12, 0, 0)), P(crest_s=(1.35, 1.35, 1.35)), hit=0.0,
                         shake=lambda t: P(crest=(0, 0, 2 * S(t, 0.2))))
    a['rear'] = keyed(mob, 'rear', rest, P(body=(-32, 0, 0), body_p=(0, 3.0, 2.0), arm_fl=(-50, 0, 0), arm_fr=(-50, 0, 0), neck=(-20, 0, 0), trunk1=(-80, 0, 0)),
                      P(body=(6, 0, 0), body_p=(0, -1.0, -1.0), arm_fl=(20, 0, 0), arm_fr=(20, 0, 0), neck=(16, 0, 0), trunk1=(10, 0, 0)), hit=0.3)
    a['trunk'] = keyed(mob, 'trunk', rest, P(neck=(-14, 0, 0), trunk1=(-110, 0, 0), trunk2=(-40, 0, 0), trunk3=(-30, 0, 0)),
                       P(neck=(12, 0, 0), trunk1=(20, 0, 0), trunk2=(10, 0, 0), trunk3=(0, 0, 0)), hit=0.2)
    a['shake'] = keyed(mob, 'shake', rest, P(body_p=(0, -0.8, 0), crest_s=(1.15, 1.15, 1.15)), P(crest_s=(1.1, 1.1, 1.1)), hit=0.0,
                       shake=lambda t: P(body=(0, 0, 10 * S(t, 0.12)), crest=(0, 0, 8 * S(t, 0.12))))
    a['breath'] = keyed(mob, 'breath', rest, P(neck=(-16, 0, 0), trunk1=(-90, 0, 0), trunk2=(-20, 0, 0), chest=(6, 0, 0)),
                        P(neck=(8, 0, 0), trunk1=(-70, 0, 0), trunk2=(-10, 0, 0)), hit=0.0, shake=lambda t: P(trunk3=(0, 8 * S(t, 0.15), 0)))
    a['avalanche'] = keyed(mob, 'avalanche', rest, P(body=(-30, 0, 0), body_p=(0, 3.0, 2.0), arm_fl=(-50, 0, 0), arm_fr=(-50, 0, 0), crest_s=(1.3, 1.3, 1.3)),
                           P(body=(6, 0, 0), body_p=(0, -1.0, -1.0), arm_fl=(20, 0, 0), arm_fr=(20, 0, 0), crest_s=(1.4, 1.4, 1.4)), hit=0.0,
                           shake=lambda t: P(body=(-24 * max(0.0, S(t, 0.5)), 0, 0)))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(neck=(-28, 0, 0), trunk1=(-120, 0, 0), trunk2=(-40, 0, 0), crest_s=(1.2, 1.2, 1.2)), hit=0.25,
                      shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12))))
    return scale_anims((a, gaits, checks, pts), MAMMOTH_K)


MOVES['glacier_mammoth'] = {'gore': (12, 4, 14), 'charge': (18, 24, 30), 'bristle': (6, 50, 8), 'rear': (22, 4, 24), 'trunk': (12, 4, 12),
                            'shake': (16, 20, 14), 'breath': (16, 20, 16), 'avalanche': (24, 40, 30), 'roar': (0, 30, 10)}
BOUNDS['glacier_mammoth'] = tuple(int(math.ceil(v * BOSS_GROW)) for v in (4, 4))
BOSS_SCALE['glacier_mammoth'] = MAMMOTH_K * BOSS_GROW
MOBS['glacier_mammoth'] = ((lambda: scale_model(glacier_mammoth(), BOSS_GROW)), (lambda: scale_anims(glacier_mammoth_anims(), BOSS_GROW)), 'rear')


MOBS.update({
    'coffin_turtle': (coffin_turtle, coffin_turtle_anims, 'cage'),
    'lantern_heron': (heron, heron_anims, 'glare'),
    'coin_loach': (loach, loach_anims, 'gulp'),
    'eye_toad': (toad, toad_anims, 'gaze'),
    'rotten_boatman': (boatman, boatman_anims, 'sweep'),
    'peat_walker': (peat, lambda: humanoid_anims('peat_walker', peat, {'punch': 'swing', 'slam': 'smash'}, WL=1.2, WS=21.6, lean=12), 'slam'),
    'weed_embracer': (weed, lambda: humanoid_anims('weed_embracer', weed, {'lash': 'swing', 'embrace': 'lunge', 'tangle': 'raise'}, WL=0.95, WS=20.0, lean=8,
                                                   wbones=['weed_%d' % i for i in range(7)] + ['weed_h0', 'weed_h1', 'weed_h2', 'weed_al', 'weed_ar', 'weed_bl', 'weed_br']), 'embrace'),
    'puppet_spider': (lambda: spider('puppet_spider'), lambda: spider_anims('puppet_spider'), 'puppet'),
})
BOUNDS.update({'coin_loach': (3, 3), 'rotten_boatman': (3, 3), 'eye_toad': (3, 3), 'lantern_heron': (3, 3), 'puppet_spider': (3, 3), 'coffin_turtle': (3, 3)})


# ================================================================== ノクトの祭壇の主(P4。依頼者の決定 2026-11-15)
# 終わらない葬列・沈み鐘の大宿借り・恨みの鯨。どれも「湿地に沈んだ死者の最後の願いが澱になって歪んだ姿」。願いの裏返し: さまよう・閉じ込める・恨む。
# 元の大きさで作り、BOSS_GROW 倍に広げる(下の NOCT_ALTAR_BOSSES)。技の時刻は MOVES。動きは keyed(静止の姿への差分)。

PROC_SEGS, PROC_BODY = 10, 2          # 節の数(頭から 0..9)と、真ん中の骨 body になる節
PROC_LANTERNS = (1, 3, 5, 7)          # 灯籠を立てる節
PROC_COFFINS = (4, 6, 8)              # 担いだ小さな棺を背に載せる節


def proc_bone(i):
    return 'body' if i == PROC_BODY else 'seg%d' % i


def procession():
    """終わらない葬列(Lv43。願いの裏返し 自由 → さまよう)。
    調べた事(2026-11 に Web で調査):
    - モチーフの実物 = 大百足(オオムカデ。Scolopendra)。同じ形の節が頭から尾まで並び、節ごとに脚が 1 対(19〜23 対)。頭の下の 1 対は毒の牙(顎肢)に
      変わっている。触角は長い。歩く時は脚の波が頭から尾へ流れ(逆行波)、速く走ると体の横のうねり(1.6 波ほど)が足され、脚の波(2 波ほど)とずれた
      位相で重なる(脚の波と体の波の空間の周波数が違う方が安定して速い)。襲う時は前の節を持ち上げてから牙で抱え込む。
    - モンハンの近いモンスター = ショウグンギザミ(多脚の甲殻種)の「長い脚で横へ素早く回り込み、届く距離の長い薙ぎ」、ネルスキュラの「体を起こしてから
      叩きつける」。考え方だけ借りる(脚の多い体の回り込み・起き上がりの溜め・長い薙ぎ)。形・名前・絵は写さない。
    コンセプト(湿地に沈んだ死者の最後の願い「墓へ帰りたい」が裏返り、墓へ着けなかった葬列が澱で一つの体になって、いつまでもさまよう):
    頭は担がれていた棺。蓋が左右に割れて顎になり、中に眠れない死者の魂(発光)。顎の牙は棺を担いでいた腕、触角は弔いの蝋燭の竿。
    節は喪の黒布をかぶった肉(脇に肋)、脚は節ごとに 1 対の灰色の腕(手のひらで地面を歩く)。背の 4 つの節に灯籠の竿(灯籠は技で飛んでゆき迷い火になる)。
    尾の先に弔いの鈴と、引きずる白い布 2 本。第二形態で喪の布が燃え落ち、棺の蓋が開いたままになる(中の魂が弱点)。
    骨: body(節 2)> seg1 > seg0 > head(> lid_l・lid_r・fang_l(> fang_l_hand)・fang_r・ant_l・ant_r・soul)、body > seg3 > … > seg9 > bell・streamer_a・streamer_b。
    節ごとに cloth<i>(布)・leg_l<i>(> arm_l<i>)・leg_r<i>(> arm_r<i>)、灯籠は lantern<i>。"""
    m = Model()
    FLESH, FLESH_D, CLOTH, CLOTH_D, TRIM, BONE, LIMB, LIMB_D, NAIL, WOOD, WOOD_D, BRONZE, SOUL, LAMP, IRON, CANDLE = range(16)
    mats = {FLESH: ('hide', (74, 66, 80)), FLESH_D: ('hide', (46, 40, 52)), CLOTH: ('cloth', (36, 32, 44)), CLOTH_D: ('cloth', (24, 22, 30)),
            TRIM: ('cloth', (218, 212, 198)), BONE: ('bone', (222, 212, 186)), LIMB: ('skin', (156, 154, 144)), LIMB_D: ('skin', (114, 112, 104)),
            NAIL: ('bone', (64, 58, 54)), WOOD: ('wood', (96, 70, 50)), WOOD_D: ('wood', (62, 44, 34)), BRONZE: ('metal', (180, 132, 66)),
            SOUL: ('glow', (150, 236, 255)), LAMP: ('glow', (255, 198, 112)), IRON: ('metal', (92, 92, 98)), CANDLE: ('bone', (236, 230, 214))}
    L, W, H = 9.0, 13.0, 8.0
    Y0 = 24 - 11.0

    def width(i):
        return W - 0.5 * abs(i - PROC_BODY) - (0.4 * (i - 6) if i > 6 else 0)

    def seg_body(seg, i, z0):
        w, h = width(i), H - 0.25 * abs(i - PROC_BODY)
        zc = z0 + 0.6                                                                     # 節の肉(前後に継ぎ目の細い所を残す)
        m.box(seg, FLESH, -w / 2, -h / 2, zc, w, h, L - 1.6)
        m.box(seg, FLESH, -w / 2 + 2, -h / 2 - 2, zc + 0.8, w - 4, 2, L - 3.2)            # 背の盛り上がり(丸い背)
        m.box(seg, FLESH_D, -w / 2 + 2.5, -h / 2 + 1, z0, w - 5, h - 2, L)                 # 継ぎ目の細い所
        m.box(seg, FLESH_D, -w / 2 + 1, h / 2 - 0.6, zc + 0.3, w - 2, 0.8, L - 2.2)         # 腹
        for sx in (-1, 1):                                                                # 脇の肋(布の下から覗く)
            for k in (1.6, 4.6):
                m.box(seg, BONE, (w / 2 - 0.3) if sx > 0 else (-w / 2 - 0.7), -h / 2 + 1.5, zc + k, 1.0, h - 2.5, 1.0)
        cl = m.part(seg, (0, 0, 0), name='cloth%d' % i)
        m.box(cl, CLOTH, -w / 2 + 1.4, -h / 2 - 3.0, zc, w - 2.8, 1.2, L - 1.6)          # 背にかぶせた喪の布
        m.box(cl, CLOTH, -w / 2 - 0.5, -h / 2 - 1.2, zc, w + 1.0, 1.4, L - 1.6)
        m.box(cl, TRIM, -0.6, -h / 2 - 3.3, zc, 1.2, 0.4, L - 1.6)                        # 背の白い筋
        for sx in (-1, 1):
            x0 = w / 2 + 0.0 if sx > 0 else -w / 2 - 0.8
            for q, (dz, dl, hh) in enumerate(((0.0, 2.6, 0.95), (2.6, 2.2, 0.7), (4.8, 2.6, 0.85))):   # 脇へ垂れる裂けた布
                hh = h * hh + (0.6 if (i + q) % 2 else 0)
                m.box(cl, CLOTH_D if q != 1 else CLOTH, x0, -h / 2 - 0.4, zc + dz, 0.8, hh, dl)
                m.box(cl, TRIM, x0 - 0.05, -h / 2 - 0.4 + hh - 0.6, zc + dz, 0.9, 0.6, dl)
        for sx, nm in ((1, 'l'), (-1, 'r')):                                              # 脚 = 灰色の腕(肘で折れ、手のひらで地面を歩く)
            up = m.part(seg, (sx * w / 2, 1.5, z0 + L / 2), (0, 0, sx * rad(20)), name='leg_%s%d' % (nm, i))
            m.box(up, LIMB, 0 if sx > 0 else -7, -0.9, -0.9, 7, 1.8, 1.8)
            fo = m.part(up, (sx * 7, 0, 0), (0, 0, -sx * rad(20)), name='arm_%s%d' % (nm, i))
            m.box(fo, LIMB_D, -0.8, 0, -0.8, 1.6, 6, 1.6)
            m.box(fo, LIMB, -1.3, 5.6, -1.8, 2.6, 0.8, 2.8)                                # 手のひら
            for fx in (-1.1, -0.2, 0.7):
                m.box(fo, NAIL, fx, 5.9, -2.5, 0.45, 0.5, 0.8)                             # 指
        if i in PROC_LANTERNS:                                                            # 灯籠の竿
            sx = 1 if i % 4 == 1 else -1
            ln = m.part(seg, (0, -h / 2 - 1.0, z0 + L / 2), name='lantern%d' % i)
            m.box(ln, WOOD_D, -0.5, -10, -0.5, 1, 10, 1)
            m.box(ln, WOOD_D, 0 if sx > 0 else -4.5, -10, -0.5, 4.5, 1, 1)
            m.box(ln, IRON, sx * 3.8 - 0.2, -9.2, -0.2, 0.4, 1.4, 0.4)
            m.box(ln, WOOD, sx * 3.8 - 1.5, -7.8, -1.5, 3.0, 0.6, 3.0)
            m.box(ln, LAMP, sx * 3.8 - 1.1, -7.2, -1.1, 2.2, 3.0, 2.2)
            m.box(ln, WOOD, sx * 3.8 - 1.5, -4.2, -1.5, 3.0, 0.6, 3.0)
            m.box(ln, TRIM, sx * 3.8 - 0.3, -3.6, -0.3, 0.6, 2.2, 0.2)                     # 下がる白い紙垂
        if i in PROC_COFFINS:                                                             # 背に担いだ小さな棺(縄で縛る)
            cf = m.part(seg, (0, -h / 2 - 3.0, zc + (L - 1.6) / 2), (0, rad(8 if i % 4 == 0 else -8), 0), name='coffin%d' % i)
            m.box(cf, WOOD, -3.2, -4.0, -4.5, 6.4, 4.0, 9)
            m.box(cf, WOOD_D, -3.6, -4.8, -4.9, 7.2, 1.0, 9.8)
            m.box(cf, TRIM, -0.5, -5.0, -3.5, 1.0, 0.3, 7)
            m.box(cf, TRIM, -2.2, -5.0, -1.5, 4.4, 0.3, 1.0)
            for rz in (-2.5, 2.5):
                m.box(cf, LIMB_D, -3.8, -5.0, rz, 7.6, 5.2, 0.6)                         # 縄
    body = m.part(m.root, (0, Y0, 0), name='body')
    seg_body(body, PROC_BODY, -L / 2)
    # 前の節(-z へ伸びる)
    prev = body
    for i in range(PROC_BODY - 1, -1, -1):
        sg = m.part(prev, (0, 0, -L / 2 if prev is body else -L), name=proc_bone(i))
        seg_body(sg, i, -L)
        prev = sg
    front = prev
    # 後ろの節(+z へ伸びる)
    prev = body
    for i in range(PROC_BODY + 1, PROC_SEGS):
        sg = m.part(prev, (0, 0, L / 2 if prev is body else L), name=proc_bone(i))
        seg_body(sg, i, 0)
        prev = sg
    tail = prev
    # 尾の先: 弔いの鈴と引きずる白い布
    bell = m.part(tail, (0, -1.0, L), name='bell')
    m.box(bell, WOOD_D, -2.5, -4.5, -0.5, 5, 1, 1)
    m.box(bell, BRONZE, -2.0, -3.5, -0.8, 4, 4, 3.6)
    m.box(bell, BRONZE, -2.6, 0.3, -1.4, 5.2, 0.8, 4.8)
    m.box(bell, IRON, -0.5, 1.1, 0.3, 1, 1.4, 1)
    for nm, sx in (('streamer_a', 1), ('streamer_b', -1)):
        st = m.part(tail, (sx * 3.0, 1.5, L - 0.5), (0, sx * rad(8), 0), name=nm)
        m.box(st, TRIM, -1.5, 0, 0, 3, 0.3, 15)
        m.box(st, CLOTH_D, -1.5, 0.05, 13.5, 3, 0.3, 1.5)
    # 頭: 担がれていた棺。蓋が左右に割れて顎になる
    head = m.part(front, (0, -1.5, -L), (rad(-8), 0, 0), name='head')
    m.box(head, WOOD, -7, -4, -17, 14, 8, 17)
    m.box(head, WOOD, -5.5, -4, -21, 11, 7.5, 4)                    # 棺の先(足の側は細い)
    m.box(head, WOOD_D, -7.5, 3.6, -17.5, 15, 1.0, 18)              # 底の縁
    m.box(head, WOOD_D, -6, 3.4, -21.5, 12, 1.0, 4.5)
    for (bx, bz) in ((-7.6, -14), (6.6, -14), (-7.6, -4), (6.6, -4)):
        m.box(head, BRONZE, bx, -1.5, bz, 1.0, 2.6, 2.0)            # 担ぎ棒の金具
    for sx in (-1, 1):
        m.box(head, WOOD_D, (7.4 if sx > 0 else -9.4), -0.8, -17, 2.0, 1.4, 16)   # 担ぎ棒(折れて短い)
    soul = m.part(head, (0, -2.0, -10), name='soul')
    m.box(soul, SOUL, -4.5, -1.5, -8, 9, 3, 15)                     # 中の魂(蓋が開くと見える)
    m.box(soul, BONE, -2.0, -2.6, -7, 4.0, 1.6, 3.6)                # 眠れない死者の顔
    for sx, nm in ((1, 'lid_l'), (-1, 'lid_r')):
        ld = m.part(head, (sx * 7.2, -4.0, 0), name=nm)
        x0 = -7.2 if sx > 0 else 0
        m.box(ld, WOOD_D, x0, -1.5, -21.5, 7.2, 1.5, 21.5)
        m.box(ld, WOOD, x0 + 0.5, -2.3, -20.5, 6.2, 0.8, 19.5)
        m.box(ld, TRIM, (-2.6 if sx > 0 else 0.6), -2.5, -15, 2.0, 0.3, 10)      # 蓋の白い十字(半分ずつ)
        m.box(ld, TRIM, (-5.8 if sx > 0 else 0.6), -2.5, -12.5, 5.2, 0.3, 1.8)
        for kz in (-20, -14, -8, -2):
            m.box(ld, BRONZE, (-1.0 if sx > 0 else 0.1), -2.1, kz, 0.9, 0.7, 0.9)  # 縁の鋲
        for kz in (-18, -12, -6):                                                 # 蓋の内側の牙(釘)
            m.box(ld, IRON, (-1.8 if sx > 0 else 0.9), 0, kz, 0.9, 2.0, 0.9)
    for sx, nm in ((1, 'fang_l'), (-1, 'fang_r')):                   # 顎の牙 = 棺を担いでいた腕
        fg = m.part(head, (sx * 5.5, 3.0, -16), (0, sx * rad(20), 0), name=nm)
        m.box(fg, LIMB, -0.9, -0.9, -6.5, 1.8, 1.8, 6.5)
        hd = m.part(fg, (0, 0, -6.5), (0, -sx * rad(55), 0), name=nm + '_hand')
        m.box(hd, LIMB_D, -0.8, -0.8, -4, 1.6, 1.6, 4)
        m.box(hd, LIMB, -1.3, -1.0, -5.6, 2.6, 2.0, 1.8)
        m.box(hd, NAIL, -1.0, -0.6, -6.4, 0.5, 0.5, 0.8)
        m.box(hd, NAIL, 0.4, -0.6, -6.4, 0.5, 0.5, 0.8)
    for sx, nm in ((1, 'ant_l'), (-1, 'ant_r')):                     # 触角 = 弔いの蝋燭の竿
        an = m.part(head, (sx * 4.5, -4.6, -19), (rad(-35), sx * rad(18), 0), name=nm)
        m.box(an, WOOD_D, -0.4, -0.4, -12, 0.8, 0.8, 12)
        m.box(an, CANDLE, -0.8, -2.2, -12.8, 1.6, 2.2, 1.6)
        m.box(an, LAMP, -0.4, -3.4, -12.4, 0.8, 1.2, 0.8)
    decals = []
    return m, mats, 12.0, decals


def procession_anims():
    """終わらない葬列の動き。歩き: 脚の波が頭から尾へ流れ(逆行波。左右は半周期ずれ)、体の横のうねりは脚の波より長い波で重なる。
    技は keyed。第二形態の層 phase2 は喪の布を消し、棺の蓋を半ば開けたまま魂を脈打たせる。"""
    mob = 'endless_procession'
    N = PROC_SEGS

    def wave(pose, t, Lw, amp, phi=0.5):
        th = [amp * math.sin(2 * math.pi * t / Lw - i * phi) for i in range(N)]
        pose.r('body', y=th[PROC_BODY])
        for i in range(PROC_BODY - 1, -1, -1): pose.r(proc_bone(i), y=th[i] - th[i + 1])
        for i in range(PROC_BODY + 1, N): pose.r(proc_bone(i), y=th[i] - th[i - 1])
        pose.r('head', y=-th[0] * 0.6)
        return pose

    def legs(pose, t, Lw, swing, lift, waves=2.0):
        for i in range(N):
            for nm, off in (('l', 0.0), ('r', 0.5)):
                ph = 2 * math.pi * (t / Lw * waves - i * 0.11 + off)
                sx = 1 if nm == 'l' else -1
                pose.r('leg_%s%d' % (nm, i), y=swing * math.sin(ph), z=-sx * lift * max(0.0, math.cos(ph)))
                pose.r('arm_%s%d' % (nm, i), z=sx * lift * 0.6 * max(0.0, math.cos(ph)))
        return pose

    def streamers(pose, t, amp=6):
        pose.r('streamer_a', y=amp * S(t, 1.6), x=2 * S(t, 1.1)).r('streamer_b', y=-amp * S(t, 1.7, ph=0.3), x=2 * S(t, 1.3, ph=0.2))
        pose.r('bell', z=4 * S(t, 1.2))
        return pose

    def idle(t):
        p = wave(Pose(), t, 4.0, 2.5)
        legs(p, t, 8.0, 4, 3, 1.0)
        p.r('head', x=2 * S(t, 2.0)).r('ant_l', x=3 * S(t, 2.4)).r('ant_r', x=3 * S(t, 2.4, ph=0.4))
        p.r('fang_l', y=4 * S(t, 2.0)).r('fang_r', y=-4 * S(t, 2.0))
        return streamers(p, t)

    WL, WS = 1.4, 30.0
    def walk(t):
        p = wave(Pose(), t, WL, 7.0)
        legs(p, t, WL, 26, 18)
        p.r('head', x=4).r('ant_l', x=6 * S(t, WL / 2)).r('ant_r', x=6 * S(t, WL / 2, ph=0.5))
        return streamers(p, t, 10)

    a = {'idle': sample(4.0, idle, step=0.1), 'walk': sample(WL, walk, step=WL / 28)}
    rest = pose_at(a['idle'], 0.0)
    lids = lambda deg: P(lid_l=(0, 0, deg), lid_r=(0, 0, -deg))
    curl = lambda deg, first=PROC_BODY + 1: P(**{proc_bone(i): (0, deg, 0) for i in range(first, N)})
    front_up = lambda a1, a0, ah: P(seg1=(a1, 0, 0), seg0=(a0, 0, 0), head=(ah, 0, 0),
                                   leg_l0=(0, 30, -40), leg_r0=(0, -30, 40), leg_l1=(0, 20, -35), leg_r1=(0, -20, 35))
    lan = lambda k: P(**{'lantern%d_s' % i: k for i in PROC_LANTERNS})

    a['bite'] = keyed(mob, 'bite', rest, mix(mix(lids(40), P(fang_l=(0, 30, 0), fang_r=(0, -30, 0), seg0=(-12, 0, 0), head=(-14, 0, 0)), 1.0), P(), 1.0),
                      mix(lids(0), P(fang_l=(0, -25, 0), fang_r=(0, 25, 0), seg0=(10, 0, 0), head=(12, 0, 0), body_p=(0, 0, -3)), 1.0), hit=0.3)
    a['sweep'] = keyed(mob, 'sweep', rest, mix(curl(-8), P(body=(0, 10, 0)), 1.0), mix(curl(13), P(body=(0, -22, 0), bell=(0, 0, 25)), 1.0), hit=0.3)

    def trample_shake(t):
        ph, k = phase(t, mob, 'trample')
        if ph == 'wind': return P(leg_l0=(0, 14 * S(t, 0.2), 0), leg_r0=(0, -14 * S(t, 0.2), 0), leg_l1=(0, 12 * S(t, 0.24), 0), leg_r1=(0, -12 * S(t, 0.24), 0))
        return P()
    a['trample'] = keyed(mob, 'trample', rest, mix(front_up(-28, -16, 12), lids(25), 1.0), mix(front_up(10, 6, 4), lids(0), 1.0), hit=0.2, shake=trample_shake)

    def march_shake(t):
        ph, k = phase(t, mob, 'march')
        if ph != 'act': return P()
        return legs(wave(Pose(), t, 0.5, 9.0), t, 0.5, 30, 20)
    a['march'] = keyed(mob, 'march', rest, P(body_p=(0, -1.5, 2), head=(10, 0, 0), seg0=(6, 0, 0), ant_l=(20, 0, 0), ant_r=(20, 0, 0)),
                       mix(lids(18), P(head=(4, 0, 0), body_p=(0, -0.5, 0)), 1.0), hit=0.15, shake=march_shake)
    a['lanterns'] = keyed(mob, 'lanterns', rest, mix(lan(1.35), P(**{'lantern%d_p' % i: (0, 2.5, 0) for i in PROC_LANTERNS}), 1.0),
                          mix(lan(0.01), P(head=(-8, 0, 0)), 1.0), hit=0.2,
                          shake=lambda t: P(**{'lantern%d' % i: (0, 0, 8 * S(t, 0.3, ph=i * 0.2)) for i in PROC_LANTERNS}))
    a['bell'] = keyed(mob, 'bell', rest, P(seg8=(-18, 0, 0), seg9=(-26, 0, 0), bell=(0, 0, 20)), P(seg8=(-22, 0, 0), seg9=(-30, 0, 0), bell=(0, 0, -20)), hit=0.15,
                      shake=lambda t: P(bell=(0, 0, 28 * S(t, 0.16)), streamer_a=(0, 10 * S(t, 0.3), 0), streamer_b=(0, -10 * S(t, 0.3), 0)))
    guard = mix(curl(24), P(seg1=(0, -22, 0), seg0=(0, -22, 0), head=(18, -10, 0), fang_l=(0, -20, 0), fang_r=(0, 20, 0), body_p=(0, -1, 0)), 1.0)
    a['guard'] = keyed(mob, 'guard', rest, guard, guard)

    def dirge_shake(t):
        ph, k = phase(t, mob, 'dirge')
        if ph == 'act': return mix(P(bell=(0, 0, 25 * S(t, 0.2)), head=(0, 6 * S(t, 0.5), 0)), lan(1.0 + 0.25 * abs(S(t, 0.4))), 1.0)
        return P()
    a['dirge'] = keyed(mob, 'dirge', rest, mix(front_up(-40, -22, -8), mix(lids(55), lan(1.4), 1.0), 1.0),
                       mix(front_up(-44, -24, -14), mix(lids(70), P(fang_l=(0, 40, 0), fang_r=(0, -40, 0)), 1.0), 1.0), hit=0.25, shake=dirge_shake)
    a['roar'] = keyed(mob, 'roar', rest, P(), mix(front_up(-22, -12, -16), mix(lids(65), P(fang_l=(0, 40, 0), fang_r=(0, -40, 0)), 1.0), 1.0), hit=0.25,
                      shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12)), bell=(0, 0, 20 * S(t, 0.14))))

    def phase2(t):
        p = Pose()
        for i in range(N): p.s('cloth%d' % i, 0.01)
        p.r('lid_l', z=26 + 4 * S(t, 1.0)).r('lid_r', z=-26 - 4 * S(t, 1.0))
        p.s('soul', 1.15 + 0.12 * S(t, 0.8))
        return p
    a['phase2'] = sample(4.0, phase2, step=0.1)

    def hold(pose, k):
        pose.r('head', x=12 * k).r('seg0', x=6 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=-3.0 * c).r('head', x=18 * c).r('seg0', x=8 * c)
        for i in range(N):
            for nm, sx in (('l', 1), ('r', -1)):
                pose.r('leg_%s%d' % (nm, i), z=-sx * 24 * c, y=sx * 6 * c * (1 if i % 2 else -1)).r('arm_%s%d' % (nm, i), z=sx * 30 * c)
        pose.r('lid_l', z=20 * dead).r('lid_r', z=-20 * dead)
        return pose

    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', WL, WS, 0.0)], {}, {}


def bell_hermit():
    """沈み鐘の大宿借り(Lv46。願いの裏返し 守護 → 閉じ込める)。
    調べた事(2026-11 に Web で調査):
    - モチーフの実物 = ヤドカリ。頭胸部は硬く、腹は柔らかく右巻きにねじれ、拾った巻貝の殻へ差し込んで背負う(殻は体と一緒に大きくなれないので住み替える)。
      目は眼柄の先、触角は長い。鋏脚は左右で大きさが違い、大きい方で殻の口に蓋をして身を守る。歩くのは前の 2 対の歩脚で、後ろの 2 対は小さく殻を押さえる。
    - モンハンの近いモンスター = ダイミョウザザミ(背負った頭骨の殻・鋏を構える守り・殻にこもると弾かれる・潜って殻の角で下から突き上げる・
      鋏を広げて抱き込む・泡を吐く・後ろ向きの体当たり)、ショウグンギザミ(殻ごとに戦い方が変わり、殻が壊れると背が弱点になる)。
      考え方だけ借りる(殻にこもる守り・潜って下から突き上げる・抱き込み・壊れた殻の下が弱点)。形・名前・絵は写さない。
    コンセプト(霧の鐘の村の鐘楼が湿地へ沈み、迷い人の魂を「守ってやりたい」願いが裏返って、鐘の中に閉じ込めて離さない):
    背負うのは上の折れた鐘楼(石レンガの胴・四方の鐘の窓・中で揺れる青銅の鐘・欠けた尖塔・垂れる水草・貝の代わりに付いた渡し賃の硬貨)。
    鐘の窓の奥に閉じ込めた魂の灯り(発光)。体は錆びた赤茶の甲羅、右の大鋏は鐘を打つ撞木のように太い。第二形態で鐘楼の背の壁が崩れ、
    柔らかい腹と魂が見える(背中が弱点)。
    骨: body(頭胸部)> eye_l・eye_r・ant_l・ant_r・claw_l(> palm_l > finger_l)・claw_r(> palm_r > finger_r)・leg_l1/2(> shin_l1/2)・leg_r1/2(> shin_r1/2)・
    abdomen(> soul)・shell(> bell・stone_a・stone_b・stone_c・weed_a・weed_b・weed_c)。"""
    m = Model()
    SHELL, SHELL_D, JOINT, EYE, STONE, STONE_D, MOSS, BRONZE, BRONZE_D, SOUL, SOFT, WEED, GOLD, IRON, CLAW_T = range(15)
    mats = {SHELL: ('hide', (138, 74, 58)), SHELL_D: ('hide', (90, 46, 40)), JOINT: ('skin', (206, 170, 148)), EYE: ('eye', (190, 244, 255)),
            STONE: ('stone', (128, 128, 122)), STONE_D: ('stone', (92, 94, 90)), MOSS: ('moss', (78, 112, 64)), BRONZE: ('metal', (164, 120, 62)),
            BRONZE_D: ('metal', (96, 120, 100)), SOUL: ('glow', (150, 236, 255)), SOFT: ('skin', (200, 150, 150)), WEED: ('moss', (58, 92, 56)),
            GOLD: ('metal', (204, 164, 70)), IRON: ('metal', (84, 84, 90)), CLAW_T: ('bone', (60, 40, 38))}
    body = m.part(m.root, (0, 15, -3), name='body')
    # 頭胸部: 前が狭い甲羅。上に溝、縁は暗い
    m.box(body, SHELL, -6, -4, -9, 12, 7, 11)
    m.box(body, SHELL, -5, -5, -8, 10, 1.2, 9)
    m.box(body, SHELL_D, -6.4, 2.4, -9.4, 12.8, 0.9, 11.8)
    m.box(body, SHELL_D, -0.5, -5.4, -8, 1, 0.5, 8)
    m.box(body, JOINT, -3, 1.0, -10, 6, 2.5, 1.5)                       # 口の脚
    for sx, nm in ((1, 'eye_l'), (-1, 'eye_r')):                        # 眼柄と目
        e = m.part(body, (sx * 2.2, -4.5, -8.5), (rad(-20), 0, -sx * rad(12)), name=nm)
        m.box(e, JOINT, -0.6, -4.5, -0.6, 1.2, 4.5, 1.2)
        m.box(e, EYE, -1.1, -6.2, -1.1, 2.2, 2.0, 2.2)
    for sx, nm in ((1, 'ant_l'), (-1, 'ant_r')):                        # 長い触角
        an = m.part(body, (sx * 1.0, -2.5, -9.5), (rad(-28), sx * rad(25), 0), name=nm)
        m.box(an, SHELL_D, -0.3, -0.3, -14, 0.6, 0.6, 14)
    # 鋏脚(右 = -x が大きい撞木の鋏、左は小さい)
    for sx, nm, k in ((-1, 'r', 1.0), (1, 'l', 0.62)):
        cl = m.part(body, (sx * 5.0, 1.0, -8), (0, sx * rad(28), 0), name='claw_' + nm)
        m.box(cl, SHELL, -1.6 * k, -1.6 * k, -6 * k, 3.2 * k, 3.2 * k, 6 * k)
        m.box(cl, JOINT, -1.2 * k, -1.2 * k, -0.6, 2.4 * k, 2.4 * k, 1.2)
        pm = m.part(cl, (0, 0, -6 * k), (0, -sx * rad(40), 0), name='palm_' + nm)
        m.box(pm, SHELL, -3.2 * k, -3.2 * k, -8 * k, 6.4 * k, 6.4 * k, 8 * k)
        m.box(pm, SHELL_D, -3.4 * k, -3.4 * k, -8.2 * k, 6.8 * k, 1.0 * k, 3 * k)
        for bx in (-2.2, 0.0, 2.2):
            m.box(pm, CLAW_T, bx * k - 0.4, -3.8 * k, -6.5 * k, 0.8, 0.8, 0.8)        # 甲の粒
        m.box(pm, SHELL, -2.6 * k, 0.8 * k, -14 * k, 5.2 * k, 2.4 * k, 6 * k)         # 動かない下の指
        m.box(pm, CLAW_T, -2.2 * k, 0.4 * k, -14.6 * k, 4.4 * k, 0.8, 1.2)
        fg = m.part(pm, (0, -1.8 * k, -8 * k), name='finger_' + nm)
        m.box(fg, SHELL, -2.4 * k, -1.6 * k, -6.5 * k, 4.8 * k, 2.2 * k, 6.5 * k)
        m.box(fg, CLAW_T, -2.0 * k, 0.4 * k, -6.8 * k, 4.0 * k, 0.6, 1.2)
        for tz in (-2, -4, -5.8):
            m.box(fg, CLAW_T, -0.4, 0.5 * k, tz * k, 0.8, 0.8, 0.6)                   # 噛み合わせの歯
    # 歩脚 2 対(肩から上へ出て、膝で折れて地面へ)
    for sx, nm in ((1, 'l'), (-1, 'r')):
        for j, zz in ((1, -4.0), (2, 0.5)):
            lg = m.part(body, (sx * 6, 1.0, zz), (0, sx * rad(-12 + 22 * (j - 1)), -sx * rad(30)), name='leg_%s%d' % (nm, j))
            m.box(lg, SHELL, 0 if sx > 0 else -8, -1.1, -1.1, 8, 2.2, 2.2)
            m.box(lg, JOINT, (7.4 if sx > 0 else -8.2), -1.0, -1.0, 0.8, 2.0, 2.0)
            sh = m.part(lg, (sx * 8, 0, 0), (0, 0, sx * rad(105)), name='shin_%s%d' % (nm, j))
            m.box(sh, SHELL, 0 if sx > 0 else -12, -0.9, -0.9, 12, 1.8, 1.8)
            m.box(sh, CLAW_T, (12 if sx > 0 else -13.6), -0.5, -0.5, 1.6, 1.0, 1.0)
            m.box(sh, SHELL_D, (3 if sx > 0 else -9), -1.1, -1.1, 6, 0.5, 2.2)
    # 腹: 柔らかくねじれて殻の中へ(第二形態で見える)
    ab = m.part(body, (0, -2, 2), (rad(-30), 0, 0), name='abdomen')
    m.box(ab, SOFT, -4.5, -10, -1, 9, 10, 8)
    m.box(ab, SOFT, -3.5, -16, 0, 7, 6, 6)
    soul = m.part(ab, (0, -9, 3), name='soul')
    m.box(soul, SOUL, -2.5, -2.5, -2.5, 5, 5, 5)
    # 殻: 上の折れた鐘楼(後ろへ傾く)
    sh = m.part(body, (0, -3, 4.5), (rad(-22), 0, 0), name='shell')
    T = 7.0
    m.box(sh, STONE, -T, -16, -T, 2 * T, 16, 1.6)                       # 前の壁
    m.box(sh, STONE, -T, -16, -T, 1.6, 16, 2 * T)                       # 左右の壁
    m.box(sh, STONE, T - 1.6, -16, -T, 1.6, 16, 2 * T)
    for nm, x0, w in (('stone_a', -T, 4.6), ('stone_b', -T + 4.6, 4.8), ('stone_c', -T + 9.4, 4.6)):   # 後ろの壁(第二形態で崩れる)
        st = m.part(sh, (x0 + w / 2, -8, T - 0.8), name=nm)
        m.box(st, STONE_D if nm == 'stone_b' else STONE, -w / 2, -8, -0.8, w, 16, 1.6)
    m.box(sh, STONE_D, -T - 0.6, -17.2, -T - 0.6, 2 * T + 1.2, 1.2, 2 * T + 1.2)   # 胴と鐘の窓の間の帯
    m.box(sh, STONE_D, -T - 0.4, -1.0, -T - 0.4, 2 * T + 0.8, 1.0, 2 * T + 0.8)    # 殻の口の縁
    for (px, pz) in ((-T, -T), (T - 3, -T), (-T, T - 3), (T - 3, T - 3)):        # 鐘の窓の四隅の柱
        m.box(sh, STONE, px, -27, pz, 3, 10, 3)
    for (lx, lz, lw, ld) in ((-T + 3, -T, 2 * T - 6, 1.4), (-T + 3, T - 1.4, 2 * T - 6, 1.4), (-T, -T + 3, 1.4, 2 * T - 6), (T - 1.4, -T + 3, 1.4, 2 * T - 6)):
        m.box(sh, STONE_D, lx, -27, lz, lw, 2.2, ld)                              # 窓の上の楣
    m.box(sh, STONE_D, -T - 0.6, -28.4, -T - 0.6, 2 * T + 1.2, 1.4, 2 * T + 1.2)   # 鐘の窓の上の帯
    # 欠けた尖塔(片側が崩れて段になる)
    m.box(sh, STONE, -6, -31, -6, 12, 2.6, 12)
    m.box(sh, STONE_D, -4.5, -34, -5, 8, 3, 8)
    m.box(sh, STONE, -3, -37, -4, 5, 3, 5)
    m.box(sh, STONE_D, -2, -39.5, -3.5, 2.5, 2.5, 2.5)
    for (mx, my, mz, mw, md) in ((-6, -31.4, -2, 5, 6), (1, -34.4, -4, 3, 4), (-T - 0.5, -12, -3, 0.6, 5), (T - 0.1, -6, 1, 0.6, 4)):
        m.box(sh, MOSS, mx, my, mz, mw, 0.6 if mw > 1 else 4, md)                 # 苔
    for (gx, gy, gz) in ((-T - 0.4, -6, -4), (-T - 0.4, -10, 2), (T - 0.2, -4, -2), (T - 0.2, -13, 3), (-3, -12, -T - 0.4), (2, -5, -T - 0.4), (4, -14, -T - 0.4)):
        m.box(sh, GOLD, gx, gy, gz, 0.6 if abs(gx) > 5 else 1.4, 1.4, 0.6 if abs(gx) <= 5 else 1.4)   # 貝の代わりに付いた渡し賃の硬貨
    # 中の鐘(鐘の窓の中で揺れる)と、閉じ込めた魂の灯り
    bell = m.part(sh, (0, -26.5, 0), name='bell')
    m.box(bell, IRON, -0.5, 0, -0.5, 1, 1.2, 1)
    m.box(bell, BRONZE, -3.0, 1.2, -3.0, 6, 5.5, 6)
    m.box(bell, BRONZE_D, -3.8, 6.4, -3.8, 7.6, 1.4, 7.6)
    m.box(bell, IRON, -0.8, 7.6, -0.8, 1.6, 1.4, 1.6)
    for (sx_, sz_) in ((0, -T + 1), (0, T - 2.5), (-T + 1, 0), (T - 2.5, 0)):
        m.box(sh, SOUL, sx_ - 0.75, -22, sz_, 1.5, 1.8, 1.5)
    # 垂れる水草(殻の縁から)
    for nm, (wx, wz) in (('weed_a', (-T, -3)), ('weed_b', (T - 0.6, 2)), ('weed_c', (-2, -T))):
        wd = m.part(sh, (wx + 0.3, -1, wz), name=nm)
        m.box(wd, WEED, -0.4, 0, -0.8, 0.8, 7, 1.6)
        m.box(wd, WEED, -0.3, 6.5, -0.4, 0.6, 3, 0.8)
    decals = []
    return m, mats, 14.0, decals


def bell_hermit_anims():
    """沈み鐘の大宿借りの動き。歩き: 歩脚 2 対を対角で交互に(左 1・右 2 と、左 2・右 1)、殻がゆっくり揺れる。
    技は keyed。第二形態の層 phase2 は鐘楼の背の壁を崩して消し、腹の魂を脈打たせる。"""
    mob = 'bell_hermit'

    def legs(pose, t, Lw, swing, lift):
        for nm, j, off in (('l', 1, 0.0), ('r', 2, 0.0), ('l', 2, 0.5), ('r', 1, 0.5)):
            ph = 2 * math.pi * (t / Lw + off)
            sx = 1 if nm == 'l' else -1
            pose.r('leg_%s%d' % (nm, j), y=sx * swing * math.sin(ph), z=-sx * lift * max(0.0, math.cos(ph)))
        return pose

    def idle(t):
        p = legs(Pose(), t, 6.0, 2, 1)
        p.r('shell', z=2 * S(t, 4.0), x=1 * S(t, 3.0)).r('bell', z=4 * S(t, 2.0)).p('body', y=0.3 * S(t, 3.0))
        p.r('eye_l', x=6 * S(t, 2.5)).r('eye_r', x=6 * S(t, 2.5, ph=0.3)).r('ant_l', y=6 * S(t, 1.8)).r('ant_r', y=-6 * S(t, 1.9))
        p.r('finger_r', x=-6 * max(0.0, S(t, 3.0))).r('claw_r', y=3 * S(t, 4.0))
        for w in ('weed_a', 'weed_b', 'weed_c'): p.r(w, z=6 * S(t, 2.2, ph=len(w) * 0.1), x=4 * S(t, 1.7))
        return p

    WL, WS = 1.1, 18.0
    def walk(t):
        p = legs(Pose(), t, WL, 22, 22)
        p.r('shell', z=5 * S(t, WL), x=-2).r('bell', z=10 * S(t, WL, ph=0.2)).p('body', y=0.6 * abs(S(t, WL)))
        p.r('claw_r', y=6 * S(t, WL), x=-6).r('claw_l', y=-6 * S(t, WL), x=-6)
        for w in ('weed_a', 'weed_b', 'weed_c'): p.r(w, z=10 * S(t, WL, ph=0.3), x=6)
        return p

    a = {'idle': sample(6.0, idle, step=0.1), 'walk': sample(WL, walk, step=WL / 24)}
    rest = pose_at(a['idle'], 0.0)
    ring = lambda t, amp=26, f=0.3: P(bell=(0, 0, amp * S(t, f)))

    a['pinch'] = keyed(mob, 'pinch', rest, P(claw_r=(-24, 26, 0), palm_r=(0, 10, 0), finger_r=(-38, 0, 0), body=(-4, 0, 0)),
                       P(claw_r=(6, -12, 0), palm_r=(0, -10, 0), finger_r=(4, 0, 0), body=(4, 0, 0), body_p=(0, 0, -2)), hit=0.3)
    a['sweep'] = keyed(mob, 'sweep', rest, P(claw_r=(-10, 70, 0), palm_r=(0, 20, 0), body=(0, 18, 0), shell=(0, 8, 0)),
                       P(claw_r=(-6, -58, 0), palm_r=(0, -18, 0), body=(0, -24, 0), shell=(0, -10, 0)), hit=0.25)
    a['hug'] = keyed(mob, 'hug', rest, P(claw_r=(-16, 58, 0), claw_l=(-16, -58, 0), finger_r=(-34, 0, 0), finger_l=(-34, 0, 0), body=(-6, 0, 0)),
                     P(claw_r=(0, -22, 0), claw_l=(0, 22, 0), palm_r=(0, -20, 0), palm_l=(0, 20, 0), finger_r=(2, 0, 0), finger_l=(2, 0, 0), body=(6, 0, 0), body_p=(0, 0, -3)), hit=0.3)
    a['toll'] = keyed(mob, 'toll', rest, P(shell=(-14, 0, 0), body=(-6, 0, 0), claw_r=(-40, 0, 0)), P(shell=(12, 0, 0), body=(4, 0, 0), claw_r=(20, 0, 0)), hit=0.2,
                      shake=lambda t: ring(t, 34, 0.22))
    a['cage'] = keyed(mob, 'cage', rest, P(claw_r=(-60, 10, 0), claw_l=(-60, -10, 0), finger_r=(-30, 0, 0), finger_l=(-30, 0, 0), body=(-10, 0, 0)),
                      P(claw_r=(24, 0, 0), claw_l=(24, 0, 0), finger_r=(4, 0, 0), finger_l=(4, 0, 0), body=(8, 0, 0)), hit=0.2, shake=lambda t: ring(t, 18, 0.25))

    def burrow_shake(t):
        ph, k = phase(t, mob, 'burrow')
        if ph == 'wind': return P(body_p=(0, -14 * sm(k), 0), shell=(0, 0, 6 * S(t, 0.2)))
        if ph == 'act': return P(body_p=(0, -14 * (1 - sm(min(1.0, k * 1.6))), 0))
        return P()
    a['burrow'] = keyed(mob, 'burrow', rest, P(claw_r=(30, -20, 0), claw_l=(30, 20, 0), eye_l=(40, 0, 0), eye_r=(40, 0, 0)),
                        P(shell=(-18, 0, 0), claw_r=(-30, 30, 0), claw_l=(-30, -30, 0), body_p=(0, 2, 0)), hit=0.4, shake=burrow_shake)
    a['spit'] = keyed(mob, 'spit', rest, P(body=(-10, 0, 0), claw_r=(-10, 30, 0), claw_l=(-10, -30, 0)), P(body=(8, 0, 0), body_p=(0, 0, -2)), hit=0.2,
                      shake=lambda t: P(body=(0, 4 * S(t, 0.2), 0)))
    guard = P(claw_r=(14, -34, 0), palm_r=(0, -24, 0), claw_l=(14, 34, 0), palm_l=(0, 24, 0), eye_l=(60, 0, 0), eye_r=(60, 0, 0), ant_l=(30, 0, 0), ant_r=(30, 0, 0),
              body_p=(0, -3, 0), shell=(8, 0, 0), leg_l1=(0, 0, 20), leg_r1=(0, 0, -20), leg_l2=(0, 0, 20), leg_r2=(0, 0, -20))
    a['guard'] = keyed(mob, 'guard', rest, guard, guard)

    def knell_shake(t):
        ph, k = phase(t, mob, 'knell')
        if ph == 'act': return mix(P(shell=(16 * math.sin(2 * math.pi * k * 3), 0, 0), body=(6 * math.sin(2 * math.pi * k * 3), 0, 0)), ring(t, 40, 0.18), 1.0)
        if ph == 'wind': return ring(t, 12, 0.3)
        return P()
    a['knell'] = keyed(mob, 'knell', rest, P(shell=(-20, 0, 0), claw_r=(-50, 20, 0), claw_l=(-50, -20, 0), body=(-8, 0, 0)), P(claw_r=(-20, 20, 0), claw_l=(-20, -20, 0)),
                       hit=0.1, shake=knell_shake)
    a['roar'] = keyed(mob, 'roar', rest, P(), P(claw_r=(-50, 40, 0), claw_l=(-50, -40, 0), finger_r=(-36, 0, 0), finger_l=(-36, 0, 0), body=(-12, 0, 0), eye_l=(-20, 0, 0), eye_r=(-20, 0, 0)),
                      hit=0.25, shake=lambda t: ring(t, 30, 0.2))

    def phase2(t):
        p = Pose()
        for nm in ('stone_a', 'stone_b', 'stone_c'): p.s(nm, 0.01)
        p.s('soul', 1.2 + 0.2 * S(t, 0.9)).r('abdomen', x=3 * S(t, 1.8))
        return p
    a['phase2'] = sample(4.0, phase2, step=0.1)

    def hold(pose, k):
        pose.r('body', x=8 * k).r('eye_l', x=30 * k).r('eye_r', x=30 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=-4.5 * c).r('shell', x=10 * c, z=6 * c).r('claw_r', x=24 * c, y=-14 * c).r('claw_l', x=24 * c, y=14 * c)
        for nm, sx in (('l', 1), ('r', -1)):
            for j in (1, 2): pose.r('leg_%s%d' % (nm, j), z=sx * 22 * c).r('shin_%s%d' % (nm, j), z=-sx * 20 * c)
        pose.r('eye_l', x=50 * dead).r('eye_r', x=50 * dead)
        return pose

    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', WL, WS, 0.0)], {}, {}


WHALE_HARPOONS = 12
WHALE_FLOAT = 34.0     # 腹の下の高さ(px。元の大きさ)。当たり判定は地面から立つ柱で、見た目だけが浮く


def grudge_whale():
    """恨みの鯨(Lv49。願いの裏返し 一撃 → 恨む)。
    調べた事(2026-11 に Web で調査):
    - モチーフの実物 = ザトウクジラ。体長 12〜16m、胸びれが体長の 1/3 ほどと長く、縁はこぶで波打つ。頭の上と下顎にこぶ(結節)、喉から腹へ畝(うね)が並ぶ。
      尾びれは上下に打って泳ぐ(魚の尾は左右)。水面で尾びれを叩きつける・体ごと跳び上がって背から落ちる・胸びれを叩く。群れで獲物の周りに
      泡の輪を吐いて囲み、下から口を開けて呑み込む(泡の網)。長く複雑な歌を歌う。体にフジツボが付く。
    - モンハンの近いモンスター = パオウルムー(喉の袋に空気を溜めて宙に浮き、上から体ごと押し潰す・空気の弾)、アマツマガツチ(宙に浮いたまま長い体で
      薙ぎ、上昇から叩きつけ)。考え方だけ借りる(浮いたまま戦う・上がってから体ごと落ちる・吐いた物で囲む)。形・名前・絵は写さない。
    コンセプト(湿地へ迷い込んで銛打ちに仕留められた鯨の、最後の「一撃で仕留め返したい」願いが裏返り、恨みとして骨から抜け出して宙を泳ぐ):
    背と脇腹に、仕留め損ねた者たちの銛と折れた櫂が無数に刺さったまま(傷口は澱の色に光る)。フジツボの代わりに渡し賃の硬貨が頭と顎にこびり付く。
    尾びれは帆のように裂けている。目は白く濁り、口の奥と喉の畝が澱の色に光る。技で背の銛を撃ち返す(恨み = 刺された物を返す)。
    第二形態で傷口が開いて澱が噴き、尾の側の傷が弱点になる(背中 = 後ろから)。
    骨: body > head(> jaw)・fin_l・fin_r・tail0 > tail1 > tail2 > fluke、body > harpoons(> hp0〜hp11)・wounds。"""
    m = Model()
    HIDE, HIDE_D, BELLY, GROOVE, EYE, MAW, GOLD, GOLD_D, WOOD, WOOD_D, IRON, ROPE, WOUND, FLUKE, BONE = range(15)
    mats = {HIDE: ('hide', (54, 64, 82)), HIDE_D: ('hide', (36, 42, 56)), BELLY: ('skin', (164, 172, 178)), GROOVE: ('hide', (118, 128, 138)),
            EYE: ('eye', (226, 236, 232)), MAW: ('glow', (150, 124, 236)), GOLD: ('metal', (200, 160, 70)), GOLD_D: ('metal', (138, 108, 52)),
            WOOD: ('wood', (114, 86, 58)), WOOD_D: ('wood', (76, 56, 40)), IRON: ('metal', (100, 100, 108)), ROPE: ('cloth', (178, 158, 114)),
            WOUND: ('glow', (170, 120, 255)), FLUKE: ('hide', (44, 52, 68)), BONE: ('bone', (214, 206, 186))}
    Yb = 24 - WHALE_FLOAT - 9

    def rb(part, mat, x, y, z, w, h, d, r):
        """角を丸めた胴(ブラッシュアップ 2026-11-25: 断面を円に近い多角形にする。前後は次の節へ続くので蓋は付けない)。"""
        for a_ in (0.0, 0.38, 0.71, 0.92):
            ix, iy = r * (1 - math.cos(a_ * math.pi / 2)), r * (1 - math.sin(a_ * math.pi / 2))
            m.box(part, mat, x + ix, y + iy, z, w - 2 * ix, h - 2 * iy, d)

    # ブラッシュアップ(2026-11-25。依頼者の指示「作り直すというかブラッシュアップ」): 胴・頭・尾の角を丸める、背筋のこぶ、右の脇腹に恨みが骨から抜け出した跡
    # (肋骨が覗き、奥で澱が光る。遠目でも分かる大きさ)、喉の畝の間の澱の光。骨の名前と動き・技・当たりは変えない。
    body = m.part(m.root, (0, Yb, 0), name='body')
    rb(body, HIDE, -11, -9, -14, 22, 18, 28, 7.0)
    m.box(body, BELLY, -6.5, 8.4, -14, 13, 1.4, 28)
    for gx in (-5.5, -2.4, 0.7, 3.8):                                    # 腹の畝
        m.box(body, GROOVE, gx, 9.6, -14, 1.2, 0.4, 28)
    m.box(body, HIDE_D, -2.5, -10.5, 2, 5, 1.6, 8)                       # 背の小さなこぶ(背びれ)
    for k, bz in enumerate((-12, -7, -2, 11)):
        m.box(body, HIDE_D, -1.2, -9.9, bz, 2.4, 1.0, 2.6 - 0.3 * k)     # 背筋のこぶ
    m.box(body, WOUND, 10.5, -4.5, -9, 0.7, 9, 15)                       # 右の脇腹: 奥で光る澱
    m.box(body, HIDE_D, 10.4, -5.6, -10, 0.9, 1.2, 17)                   # 裂け目の縁(上・下)
    m.box(body, HIDE_D, 10.4, 4.4, -10, 0.9, 1.2, 17)
    for k in range(6):
        m.box(body, BONE, 10.9, -5.2 + (0.5 if k % 2 else 0), -8.4 + k * 2.6, 0.9, 10.0 - (1.0 if k in (0, 5) else 0), 1.0)   # 覗く肋骨
    # 頭(上にこぶ、硬貨のフジツボ)と下顎
    head = m.part(body, (0, 0, -14), name='head')
    rb(head, HIDE, -10, -8, -18, 20, 15, 18, 5.0)
    rb(head, HIDE, -8, -6.5, -24, 16, 11, 6, 4.0)
    for (tx, tz) in ((-3, -22), (2, -20), (-1, -16), (4, -14), (-5, -12), (1, -10), (-2, -6)):
        m.box(head, HIDE_D, tx, -9, tz, 1.6, 1.2, 1.6)                   # 頭の上のこぶ
    for (gx, gy, gz, gw) in ((-8.6, -4, -20, 2.4), (6.4, -3, -18, 2.6), (-6, -7.2, -16, 3), (3, -7.4, -9, 2.4), (-9.6, 1, -10, 2), (8.0, 2, -13, 2.2)):
        m.box(head, GOLD if gw > 2.3 else GOLD_D, gx, gy, gz, gw, 1.2, gw)       # 渡し賃の硬貨のフジツボ
    m.box(head, MAW, -7.5, 5.6, -23, 15, 1.4, 20)                        # 口の奥の澱の光(顎が開くと見える)
    for sx in (-1, 1):
        m.box(head, HIDE_D, sx * 10 - (1.0 if sx > 0 else 0), -1.5, -11, 1.0, 3, 3)   # 目の周り
    jaw = m.part(head, (0, 6.5, -2), name='jaw')
    m.box(jaw, BELLY, -9, 0, -22, 18, 3.5, 22)
    m.box(jaw, HIDE, -9.4, -1.0, -22.4, 1.4, 3.6, 22.4)
    m.box(jaw, HIDE, 8.0, -1.0, -22.4, 1.4, 3.6, 22.4)
    for gx in (-5, -1.5, 2):
        m.box(jaw, GROOVE, gx, 3.4, -20, 1.2, 0.4, 20)                   # 喉の畝
    for gx in (-3.2, 0.3):
        m.box(jaw, WOUND, gx, 3.45, -19, 0.6, 0.3, 17)                   # 畝の間の澱の光
    for (gx, gz) in ((-9.8, -18), (8.6, -14), (-9.8, -8), (8.6, -6)):
        m.box(jaw, GOLD, gx, 0, gz, 1.2, 1.6, 1.6)
    # 胸びれ(長く、縁がこぶで波打つ。先が裂ける)
    for sx, nm in ((1, 'fin_l'), (-1, 'fin_r')):
        fn = m.part(body, (sx * 10.5, 5, -9), (rad(10), sx * rad(-30), sx * rad(25)), name=nm)
        x0 = 0 if sx > 0 else -26
        m.box(fn, HIDE, x0, -1, -3, 26, 2, 7)
        m.box(fn, BELLY, x0, 0.8, -2.5, 26, 0.4, 6)
        for k in range(5):
            m.box(fn, HIDE_D, (x0 + 2 + k * 5) if sx > 0 else (x0 + 21 - k * 5), -1.2, -3.6, 2, 2.4, 1.2)   # 縁のこぶ
        m.box(fn, FLUKE, (26 if sx > 0 else -29), -0.6, -1, 3, 1.2, 3)
    # 尾(上下に打つ)と、帆のように裂けた尾びれ
    t0 = m.part(body, (0, -1, 14), name='tail0')
    rb(t0, HIDE, -9, -7, 0, 18, 14, 14, 5.5)
    m.box(t0, BELLY, -5, 6.6, 0, 10, 1, 14)
    t1 = m.part(t0, (0, 0, 14), name='tail1')
    rb(t1, HIDE, -6.5, -5, 0, 13, 10, 12, 4.0)
    m.box(t1, HIDE_D, -1, -6.4, 0, 2, 1.6, 12)
    t2 = m.part(t1, (0, 0, 12), name='tail2')
    m.box(t2, HIDE, -4, -3.5, 0, 8, 7, 10)
    fl = m.part(t2, (0, 0, 10), name='fluke')
    m.box(fl, HIDE, -3, -2, 0, 6, 4, 4)
    for sx in (-1, 1):
        for (fx, fz, fw, fd) in ((2, 1, 8, 7), (9, 3, 6, 6), (14, 5, 5, 4.5), (5, 7, 4, 2.5)):
            m.box(fl, FLUKE, fx if sx > 0 else -fx - fw, -0.8, fz, fw, 1.6, fd)
        m.box(fl, ROPE, (11 if sx > 0 else -12), -0.4, 8, 1, 0.8, 5)               # 裂け目に絡んだ綱
    # 背の銛と折れた櫂(技で撃ち返す)。傷口は澱の色に光る
    hp = m.part(body, (0, -9, 0), name='harpoons')
    spots = ((-7, -10, -25, 12), (-3, -6, 20, -14), (2, -12, -15, 18), (6, -4, 30, 8), (-9, 2, -40, -10), (8, 4, 35, 15),
             (-4, 8, -10, 25), (3, 10, 18, -20), (-6, -2, -30, 5), (5, -9, 25, -5), (0, 4, 5, 30), (-2, -14, -8, -25))
    wounds = m.part(body, (0, -9, 0), name='wounds')
    for k, (sx_, sz_, rz, rx) in enumerate(spots):
        h_ = m.part(hp, (sx_, 0, sz_), (rad(rx), 0, rad(rz)), name='hp%d' % k)
        if k % 4 == 3:                                                   # 折れた櫂
            m.box(h_, WOOD_D, -0.5, -10, -0.5, 1, 10, 1)
            m.box(h_, WOOD, -1.6, -14, -0.4, 3.2, 4.5, 0.8)
        else:                                                            # 銛(柄・鉄の返し・綱)
            m.box(h_, WOOD, -0.5, -12, -0.5, 1, 12, 1)
            m.box(h_, IRON, -0.7, -1.2, -0.7, 1.4, 2.4, 1.4)
            m.box(h_, ROPE, -0.3, -12, 0.5, 0.6, 0.6, 3 + k % 3)
        m.box(wounds, WOUND, sx_ - 1.2, -0.4, sz_ - 1.2, 2.4, 0.6, 2.4)
    for (sx_, sz_) in ((-11.2, -6), (10.6, 4), (-11.2, 8)):              # 脇腹の傷と短い銛
        m.box(wounds, WOUND, sx_, 6, sz_, 0.6, 2.4, 2.4)
    decals = [(EYE, head, -10.4, -0.8, -10.4, 0.4, 1.6, 1.8), (EYE, head, 10.0, -0.8, -10.4, 0.4, 1.6, 1.8)]
    return m, mats, 24.0 - WHALE_FLOAT, decals


def grudge_whale_anims():
    """恨みの鯨の動き。宙に浮いてゆっくり上下し、尾を上下に打って泳ぐ(波が体から尾びれへ流れる)。胸びれは翼のように大きく打つ。
    技は keyed。第二形態の層 phase2 は傷口の光を大きくし、顎を少し開けたままにする。"""
    mob = 'grudge_whale'

    def swim(pose, t, Lw, amp):
        for i, nm in enumerate(('tail0', 'tail1', 'tail2', 'fluke')):
            pose.r(nm, x=(amp * (0.4 + 0.35 * i)) * math.sin(2 * math.pi * t / Lw - i * 0.7))
        pose.r('body', x=amp * 0.15 * math.sin(2 * math.pi * t / Lw + 0.6)).r('head', x=-amp * 0.1 * math.sin(2 * math.pi * t / Lw + 0.6))
        return pose

    def fins(pose, t, Lw, amp):
        pose.r('fin_l', z=amp * S(t, Lw)).r('fin_r', z=-amp * S(t, Lw))
        return pose

    def harp(pose, t, amp=3):
        for k in range(WHALE_HARPOONS): pose.r('hp%d' % k, z=amp * S(t, 1.5 + 0.1 * k, ph=k * 0.13))
        return pose

    def idle(t):
        # 息遣い(2026-11-25。依頼者の指示「生物としての息遣い」): 8 秒で 1 周。ゆっくり体を傾け(鯨の横揺れ)、胸びれは左右で少しずれ、
        # 5 秒過ぎに 1 度、頭を上げて深く息をつく(顎が開き、体が少し浮く)。出だし(t = 0)の姿は前と同じ(技の動きの基準)。
        L = 8.0
        p = swim(Pose(), t, 4.0, 6)
        fins(p, t, 4.0, 8)
        breath = math.sin(math.pi * (t - 5.0) / 1.6) ** 2 if 5.0 < t < 6.6 else 0.0
        p.r('fin_r', z=1.6 * S(t, L)).r('fin_l', x=1.2 * S(t, L))
        p.p('body', y=1.6 * S(t, 4.0) + 1.1 * breath).r('body', z=2.4 * S(t, L)).r('head', y=4.5 * S(t, L), x=-3.5 * breath)
        p.r('jaw', x=2 + 2 * S(t, 2.0) + 6 * breath)
        return harp(p, t)

    WL, WS = 2.0, 34.0
    def walk(t):
        p = swim(Pose(), t, WL, 14)
        fins(p, t, WL, 14)
        p.p('body', y=1.2 * S(t, WL, ph=0.25))
        return harp(p, t, 5)

    a = {'idle': sample(8.0, idle, step=0.1), 'walk': sample(WL, walk, step=WL / 24)}
    rest = pose_at(a['idle'], 0.0)
    shoot = lambda k: P(**{'hp%d_s' % i: k for i in range(WHALE_HARPOONS)})
    arch = lambda d: P(tail0=(d, 0, 0), tail1=(d * 1.2, 0, 0), tail2=(d * 1.3, 0, 0), fluke=(d * 1.2, 0, 0))

    a['gulp'] = keyed(mob, 'gulp', rest, P(head=(-16, 0, 0), jaw=(40, 0, 0), body=(-8, 0, 0), body_p=(0, 2, 4)),
                      P(head=(6, 0, 0), jaw=(0, 0, 0), body=(8, 0, 0), body_p=(0, -3, -10)), hit=0.4)
    a['tail'] = keyed(mob, 'tail', rest, mix(arch(-22), P(body=(12, 0, 0), body_p=(0, 2, 0)), 1.0), mix(arch(26), P(body=(-10, 0, 0)), 1.0), hit=0.25)
    a['fin'] = keyed(mob, 'fin', rest, P(body=(0, 0, -34), fin_l=(0, 0, -40), fin_r=(0, 0, 20)), P(body=(0, 0, 30), fin_l=(0, 0, 46), fin_r=(0, 0, -10)), hit=0.3)
    a['harpoons'] = keyed(mob, 'harpoons', rest, mix(shoot(1.25), mix(P(body=(-10, 0, 0), wounds_s=1.4), arch(-12), 1.0), 1.0),
                          mix(shoot(0.01), P(body=(6, 0, 0), wounds_s=1.6), 1.0), hit=0.15, shake=lambda t: P(body=(0, 0, 3 * S(t, 0.2))))

    def breach_shake(t):
        ph, k = phase(t, mob, 'breach')
        if ph == 'wind': return P(body_p=(0, 22 * sm(k), 0), fin_l=(0, 0, 20 * S(t, 0.5)), fin_r=(0, 0, -20 * S(t, 0.5)))
        if ph == 'act': return P(body_p=(0, 22 * (1 - sm(min(1.0, k * 2.2))) - 6 * sm(min(1.0, k * 2.2)), 0))
        return P(body_p=(0, -6 * (1 - sm(k)), 0))
    a['breach'] = keyed(mob, 'breach', rest, mix(P(body=(-30, 0, 0), head=(-6, 0, 0)), arch(10), 1.0), mix(P(body=(16, 0, 0), jaw=(10, 0, 0)), arch(-14), 1.0),
                        hit=0.3, shake=breach_shake)
    a['song'] = keyed(mob, 'song', rest, P(head=(-14, 0, 0), body=(-6, 0, 0), jaw=(14, 0, 0)), P(head=(-18, 0, 0), body=(-8, 0, 0), jaw=(26, 0, 0), wounds_s=1.3), hit=0.25,
                      shake=lambda t: P(body=(0, 0, 2 * S(t, 0.12)), jaw=(3 * S(t, 0.25), 0, 0)))

    def fog_shake(t):
        ph, k = phase(t, mob, 'fog')
        if ph == 'act': return mix(P(body=(0, 360 * k, 0), jaw=(18, 0, 0)), fins(Pose(), t, 0.6, 22), 1.0)
        return P()
    a['fog'] = keyed(mob, 'fog', rest, P(body=(0, 0, 20), head=(-8, 0, 0)), P(body=(0, 0, 20)), hit=0.1, shake=fog_shake)

    def deluge_shake(t):
        ph, k = phase(t, mob, 'deluge')
        if ph == 'wind': return P(body_p=(0, 18 * sm(k), 0))
        if ph == 'act': return mix(P(body_p=(0, 18, 0)), shoot(0.6 + 0.6 * abs(math.sin(2 * math.pi * k * 3))), 1.0)
        return P(body_p=(0, 18 * (1 - sm(k)), 0))
    a['deluge'] = keyed(mob, 'deluge', rest, mix(P(body=(-20, 0, 0), jaw=(30, 0, 0), wounds_s=1.5), arch(-16), 1.0), P(body=(-14, 0, 0), jaw=(36, 0, 0), wounds_s=1.8),
                        hit=0.2, shake=deluge_shake)
    a['roar'] = keyed(mob, 'roar', rest, P(), P(head=(-22, 0, 0), body=(-10, 0, 0), jaw=(40, 0, 0), wounds_s=1.5, fin_l=(0, 0, -30), fin_r=(0, 0, 30)), hit=0.25,
                      shake=lambda t: P(body=(0, 0, 3 * S(t, 0.14))))

    def phase2(t):
        p = Pose()
        p.s('wounds', 1.5 + 0.25 * S(t, 0.8)).r('jaw', x=8 + 3 * S(t, 1.6))
        return p
    a['phase2'] = sample(4.0, phase2, step=0.1)

    def hold(pose, k):
        pose.r('body', x=6 * k).p('body', y=-2 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=-(WHALE_FLOAT - 2) * c).r('body', z=10 * c).r('head', x=8 * c).r('fin_l', z=30 * c).r('fin_r', z=-30 * c)
        pose.r('tail0', x=6 * c).r('tail1', x=6 * c).r('fluke', x=10 * c).r('jaw', x=16 * dead)
        return pose

    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', WL, WS, 0.0)], {}, {}


NOCT_ALTAR_BOSSES = ('endless_procession', 'bell_hermit', 'grudge_whale')
MOBS.update({
    'endless_procession': (procession, procession_anims, 'trample'),
    'bell_hermit': (bell_hermit, bell_hermit_anims, 'hug'),
    'grudge_whale': (grudge_whale, grudge_whale_anims, 'breach'),
})
BOUNDS.update({'endless_procession': (11, 4), 'bell_hermit': (5, 5), 'grudge_whale': (6, 6)})
for _b in NOCT_ALTAR_BOSSES:
    BOSS_SCALE[_b] = BOSS_GROW
    _build, _anims, _show = MOBS[_b]
    MOBS[_b] = ((lambda f: lambda: scale_model(f(), BOSS_GROW))(_build), (lambda f: lambda: scale_anims(f(), BOSS_GROW))(_anims), _show)
    BOUNDS[_b] = tuple(int(math.ceil(v * BOSS_GROW)) for v in BOUNDS[_b])


# ================================================================== カルムの夜の主「灯蛾の群れ」(依頼者の指示 2026-11-19)
# 蛾 400 匹が集まって剣・獣・弓の形を作る。形は Java(client/mob/MothSwarmModel)が tools の書いた形の表(assets/mmmo/swarm/moth_swarm.json)から
# 蛾の骨ごとに動かす(全部の蛾を動きのファイルに書くと重いので)。動きのファイルは群れ全体(swarm)と、形の中の部位の合図の骨(ctl・ctl2)だけを動かす。
#   ctl  の回転 x = 獣の脚の振り(度)、位置 x = 弓の弦を引く量(px)
#   ctl2 の回転 x = 獣の左前脚を上げる(度)、回転 z = 右前脚を上げる(度)
SWARM_N = 400
SWARM_PIVOT = 30.0           # 群れの真ん中(swarm の骨)の地面からの高さ(px。元の大きさ)
SWARM_FORMS = ('sword', 'beast', 'bow')
# 形の表の部位(Java と同じ番号): 0 = ふつう、1〜4 = 獣の左前・右前・左後・右後の脚、5 = 弓の弦、6 = 弓の矢
SWARM_TAG = {'': 0, 'fl': 1, 'fr': 2, 'hl': 3, 'hr': 4, 'string': 5, 'arrow': 6, **{'d%d' % j: 10 + j for j in range(8)}}
# 短剣の群れ(2026-12-08): 短剣 8 本が前を向いて縦の輪に並ぶ(輪の真ん中と半径。px・元の大きさ)
DAGGER_N, DAGGER_RING_C, DAGGER_RING_R = 8, (0.0, 10.0, 2.0), 19.0
DAGGER_K = 0.52             # 写実の短剣(長さ 43px)を輪の短剣の長さへ縮める倍率


def swarm_orient(nv):
    """板の法線 nv(geo の向き)へ向ける回転(GeckoLib の骨の回転 x・y。ラジアン)。Java の client/mob/MothSwarmModel.orient と同じ式。"""
    nx, ny, nz = nv
    l_ = math.sqrt(nx * nx + ny * ny + nz * nz) or 1.0
    nx, ny, nz = nx / l_, ny / l_, nz / l_
    return math.acos(max(-1.0, min(1.0, ny))), math.atan2(-nx, nz)


def _swarm_real_shapes():
    """写実の 4 形(依頼者の承認 2026-12-08「全部リアルに」)。形ごとに乱数の種を分ける(1 つ直しても他の形が変わらない)。各 SWARM_N 匹。
    大剣: 飾りの無い粗い鉄の塊。刃先近くまで同じ幅、斜めに落とした鈍い切っ先、刃こぼれ 7 か所、鍛えの筋、太い棒の鍔、長い巻いた柄、角い柄頭。
    獣: 狼。深い胸、締まった腰、首の毛、尖った耳、垂れた太い尾。脚の付け根は動きの支点(hips)のまま。
    弓: 平たい反り弓(腕の先が前へ反る)、握り、矢の棚、弦の両端、弦・矢(矢柄・鏃・矢羽)。
    短剣の群れ: 菱形の断面の短剣(鍔の先に丸い玉、丸い柄頭)を 8 本、前へ切っ先を向けて縦の輪に並べる。1 本ごとに部位 d0〜d7。"""
    import random

    def mk(seed):
        R = random.Random(seed)
        out = []
        V = lambda a, b, k: tuple(a[i] + (b[i] - a[i]) * k for i in range(3))

        def norm(v):
            l_ = math.sqrt(sum(c * c for c in v)) or 1
            return tuple(c / l_ for c in v)

        def cross(a, b):
            return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

        def add(p, nv=(0, 0, 1), tag=''):
            out.append((tuple(p), tag, norm(nv)))

        def tube(n, pts, r0, r1, tag='', sq=(1, 1)):
            L_ = [math.dist(pts[k], pts[k + 1]) for k in range(len(pts) - 1)]
            tot = sum(L_)
            for _ in range(n):
                d = R.random() * tot
                k = 0
                while k < len(L_) - 1 and d > L_[k]:
                    d -= L_[k]
                    k += 1
                f = d / L_[k] if L_[k] else 0
                c = V(pts[k], pts[k + 1], f)
                ax = norm(tuple(pts[k + 1][i] - pts[k][i] for i in range(3)))
                ref = (1, 0, 0) if abs(ax[0]) < 0.9 else (0, 1, 0)
                u = norm(cross(ax, ref))
                w = cross(ax, u)
                a = R.uniform(0, 2 * math.pi)
                r = r0 + (r1 - r0) * ((sum(L_[:k]) + d) / tot)
                nv = tuple(sq[0] * math.cos(a) * u[i] + sq[1] * math.sin(a) * w[i] for i in range(3))
                add(tuple(c[i] + r * nv[i] for i in range(3)), nv, tag)

        def shell(n, c, r, tag='', cond=None):
            k = 0
            while k < n:
                v = norm((R.gauss(0, 1), R.gauss(0, 1), R.gauss(0, 1)))
                if cond and not cond(v): continue
                add((c[0] + v[0] * r[0], c[1] + v[1] * r[1], c[2] + v[2] * r[2]), (v[0] / r[0], v[1] / r[1], v[2] / r[2]), tag)
                k += 1

        def box(n, a, b, tag=''):
            """箱の表面(面積で重み)。"""
            dx, dy, dz = [b[i] - a[i] for i in range(3)]
            F = [(dy * dz, 0), (dy * dz, 1), (dx * dz, 2), (dx * dz, 3), (dx * dy, 4), (dx * dy, 5)]
            tot = sum(f for f, _ in F)
            for _ in range(n):
                r = R.random() * tot
                for f, i in F:
                    if r < f: break
                    r -= f
                p = [R.uniform(a[j], b[j]) for j in range(3)]
                nv = [0, 0, 0]
                ax = i // 2
                p[ax] = a[ax] if i % 2 == 0 else b[ax]
                nv[ax] = -1 if i % 2 == 0 else 1
                add(p, nv, tag)
        return R, out, add, tube, shell, box

    def fit(out, R, fill):
        while len(out) > SWARM_N:
            k = R.randrange(len(out))
            if out[k][1] == '': out.pop(k)
        while len(out) < SWARM_N: fill()
        return out

    def greatsword():
        R, out, add, tube, shell, box = mk(101)
        TOP, BASE, W, T = 64.0, 6.0, 6.0, 1.3              # 刃の半幅 6・半厚 1.3

        def half(y):
            if y < TOP - 9: return W
            t = (y - (TOP - 9)) / 9
            return W * (1 - t) + 0.6 * t                  # 鈍い斜めの切っ先

        def tipx(y):
            return 0 if y < TOP - 9 else -W * ((y - (TOP - 9)) / 9) * 0.55   # 片側へ寄った切っ先

        nicks = [(R.uniform(BASE + 5, TOP - 12), R.uniform(0.6, 1.6), R.choice((1, -1))) for _ in range(7)]

        def nick(y, s):
            for ny, h, ss in nicks:
                if ss == s and abs(y - ny) < h: return 1.2 * (1 - abs(y - ny) / h)
            return 0
        for s in (1, -1):                                   # 刃の縁(密に)
            for k in range(70):
                y = BASE + (TOP - BASE) * (k + R.random()) / 70
                add((tipx(y) + half(y) - nick(y, s) if s > 0 else -half(y) + nick(y, s), y, R.choice((-T, T)) * R.uniform(0.6, 1)), (s, 0, 0))
        for k in range(100):                                # 刃の面
            y = BASE + (TOP - BASE) * R.random()
            h = half(y)
            zf = R.choice((-T, T))
            add((R.uniform(-h, h) * 0.92, y, zf), (0, 0, 1 if zf > 0 else -1))
        for k in range(24):                                 # 鍛えの筋
            y = BASE + 2 + (TOP - BASE - 12) * (k + 0.5) / 24
            zf = R.choice((-T - 0.2, T + 0.2))
            add((R.uniform(-0.3, 0.3), y, zf), (0, 0, 1 if zf > 0 else -1))
        box(56, (-10, 2.8, -2.4), (10, 6.0, 2.4))          # 太い棒の鍔
        box(10, (-2.6, 6, -1.6), (2.6, 8, 1.6))            # 鍔の上の受け
        tube(44, [(0, 3.2, 0), (0, -17, 0)], 1.5, 1.5)      # 長い柄
        for k in range(10):                                 # 柄の巻き
            y = 2 - 19 * (k + 0.5) / 10
            tube(1, [(0, y, 0), (0, y - 0.3, 0)], 1.75, 1.75)
        box(12, (-2.2, -21, -2.2), (2.2, -17, 2.2))        # 角い柄頭
        return fit(out, R, lambda: add((R.uniform(-W, W), R.uniform(BASE, TOP - 10), R.choice((-T, T)))))

    def dagger():
        """短剣 1 本(刃先が y 正。鍔が y = 3.8)。"""
        R, out, add, tube, shell, box = mk(202)
        TOP, BASE = 34.0, 5.0

        def half(y):
            t = (y - BASE) / (TOP - BASE)
            return max(0.1, 2.6 * (1 - t ** 2.2)) if t > 0.08 else 2.2
        for s in (1, -1):
            for k in range(80):
                y = BASE + (TOP - BASE) * (k + R.random()) / 80
                add((s * half(y), y, R.uniform(-0.15, 0.15)), (s, 0, 0))
        for k in range(70):                                 # 菱形の断面の面
            y = BASE + (TOP - BASE) * R.random()
            h = half(y)
            x = R.uniform(-h, h)
            z = 0.8 * (1 - abs(x) / max(h, 0.01)) * R.choice((-1, 1))
            add((x, y, z), (x * 0.3, 0, z))
        for k in range(20):                                 # 真ん中の稜
            y = BASE + 1 + (TOP - BASE - 3) * (k + 0.5) / 20
            add((0, y, R.choice((-0.85, 0.85))), (0, 0, 1))
        box(14, (-2.3, BASE, -0.5), (2.3, BASE + 2.4, 0.5))
        tube(30, [(-7, 3.8, 0), (7, 3.8, 0)], 0.9, 0.9)    # 鍔
        shell(8, (7.6, 3.8, 0), (1.2, 1.2, 1.2))
        shell(8, (-7.6, 3.8, 0), (1.2, 1.2, 1.2))
        tube(40, [(0, 3, 0), (0, -7, 0)], 1.25, 1.4)        # 柄
        shell(16, (0, -8.6, 0), (1.9, 1.7, 1.9))            # 丸い柄頭
        return fit(out, R, lambda: add((R.uniform(-2, 2), R.uniform(BASE, TOP - 6), R.choice((-0.5, 0.5)))))

    def beast():
        R, out, add, tube, shell, box = mk(303)
        shell(70, (0, -8.5, -8), (6.0, 8.2, 9.5))                              # 深い胸
        shell(30, (0, -7, 7), (5.0, 6.0, 7.5), cond=lambda v: v[1] > -0.6)      # 腰(腹が締まる)
        shell(26, (0, -8, 13), (5.6, 6.8, 4.8))                                 # 尻
        tube(24, [(0, -4, -15), (0, 0, -19.5), (0, 3, -22.5)], 4.8, 3.4)        # 太い首
        shell(28, (0, -1, -16), (6.8, 7.5, 6.0), cond=lambda v: v[1] > -0.2)    # 首の毛
        shell(22, (0, 3.2, -25), (3.7, 3.4, 4.2))                               # 頭
        tube(14, [(0, 2.6, -28.5), (0, 1.2, -35.5)], 2.2, 1.2)                  # 鼻面
        tube(6, [(0, -0.4, -28), (0, -1.4, -33.5)], 1.4, 0.8)                   # 下顎
        for s in (1, -1):
            tube(5, [(s * 2.3, 5.6, -24.2), (s * 2.9, 10, -24.6)], 1.3, 0.15)  # 尖った耳
            add((s * 2.2, 3.8, -28.4), (s, 0, -0.5))                            # 目
        for tag, s in (('fl', 1), ('fr', -1)):
            tube(10, [(s * 4.6, -7, -11), (s * 4.9, -15, -12.5)], 2.6, 1.9, tag)
            tube(7, [(s * 4.9, -15, -12.5), (s * 4.8, -24.5, -11.5)], 1.6, 1.2, tag)
            tube(4, [(s * 4.8, -24.5, -11.5), (s * 4.7, -27.6, -12.6)], 1.1, 1.0, tag)
            shell(5, (s * 4.7, -28.5, -13.6), (1.4, 0.7, 1.9), tag)
        for tag, s in (('hl', 1), ('hr', -1)):
            tube(12, [(s * 4.6, -7, 12), (s * 5.1, -15.5, 9)], 3.4, 2.4, tag)
            tube(8, [(s * 5.1, -15.5, 9), (s * 5.0, -22, 14.5)], 2.0, 1.2, tag)
            tube(5, [(s * 5.0, -22, 14.5), (s * 4.9, -28, 12.6)], 1.1, 1.0, tag)
            shell(5, (s * 4.9, -28.6, 11.8), (1.4, 0.7, 1.9), tag)
        tube(24, [(0, -4.5, 19), (0, -8, 23), (0, -13, 25.5), (0, -17, 26)], 1.6, 2.8)   # 垂れた太い尾
        return fit(out, R, lambda: shell(1, (0, -8, 0), (5.8, 7.5, 15)))

    def bow():
        R, out, add, tube, shell, box = mk(404)

        def limb(s):
            y = 37 * s
            z = 12 * s * s
            if s > 0.78: z -= 90 * (s - 0.78) ** 2
            return y, z
        for sg in (1, -1):
            pts = [(0, sg * limb(k / 30)[0], limb(k / 30)[1]) for k in range(3, 31)]
            for i in range(len(pts) - 1):                  # 平たく先へ細る腕
                f = i / (len(pts) - 1)
                r = 2.0 * (1 - f) + 0.7 * f
                tube(5, [pts[i], pts[i + 1]], r, r, '', sq=(1.0, 0.55))
        tube(34, [(0, -8, -0.6), (0, 8, -0.6)], 2.2, 2.2, '', sq=(0.85, 1.15))      # 握り
        box(6, (-0.8, 1.2, -3.4), (0.8, 2.6, -1.8))                                # 矢の棚
        ty, tz = limb(1.0)
        for sg in (1, -1): shell(4, (0, sg * ty, tz), (0.9, 0.9, 0.9))              # 弦の両端
        for k in range(56):
            y = -ty + 2 * ty * (k + 0.5) / 56
            add((R.uniform(-0.1, 0.1), y, tz), (0, 0, 1), 'string')
        for k in range(30): add((0, 0, tz - (tz + 20) * (k + 0.5) / 30), (0, 1, 0), 'arrow')
        for k in range(12):
            f = k / 11
            w = 1.8 * (1 - f)
            add((R.uniform(-w, w), R.uniform(-0.25, 0.25), -20 - 4.5 * f), (0, 1, 0), 'arrow')
        for k in range(12):
            a = (k % 3) * 2.09
            add((1.6 * math.cos(a), 1.6 * math.sin(a), tz - 1 - 5 * (k // 3) / 3), (-math.sin(a), math.cos(a), 0), 'arrow')
        return fit(out, R, lambda: tube(1, [(0, limb(k / 24)[0], limb(k / 24)[1]) for k in range(2, 25)], 2.0, 0.8))

    def dagger_ring():
        """短剣 1 本の形から 1 本ごとに SWARM_N / DAGGER_N 匹を選び、輪に並べる(鍔が輪の上、切っ先が前 = z 負。長さは DAGGER_K 倍)。"""
        one = dagger()
        per = SWARM_N // DAGGER_N
        rc = DAGGER_RING_C
        out = []
        for j in range(DAGGER_N):
            R = random.Random(505 + j)
            pick = R.sample(range(len(one)), per)
            a = 2 * math.pi * j / DAGGER_N + math.pi / DAGGER_N
            cx, cy = rc[0] + DAGGER_RING_R * math.cos(a), rc[1] + DAGGER_RING_R * math.sin(a)
            t_ = (-math.sin(a), math.cos(a), 0.0)          # 輪の接線(刃の幅)
            r_ = (math.cos(a), math.sin(a), 0.0)           # 輪の外(刃の厚み)
            f_ = (0.0, 0.0, -1.0)                          # 前(切っ先)
            for i in pick:
                (x, y, z), _t, (nx, ny, nz) = one[i]
                u, v, w = x * DAGGER_K, (y - 3.8) * DAGGER_K, z * DAGGER_K
                p = (cx + t_[0] * u + r_[0] * w, cy + t_[1] * u + r_[1] * w, rc[2] + f_[2] * v)
                nv = tuple(t_[k] * nx + f_[k] * ny + r_[k] * nz for k in range(3))
                out.append((p, 'd%d' % j, nv))
        return out

    return greatsword(), dagger_ring(), beast(), bow()


def _swarm_shapes():
    """形ごとの蛾の位置(swarm の骨の真ん中から。px・geo の向き: x = 左、y = 上、z = 後ろ。元の大きさ)と部位。毎回同じ形(乱数の種を固定)。
    形は輪郭が読めるよう、体積の中ではなく面の上に並べ、縁(刃・弓の腕の縁)ほど密にする(ムクドリの群れも縁ほど密)。"""
    import random
    R = random.Random(4127)
    V = lambda a, b, k: tuple(a[i_] + (b[i_] - a[i_]) * k for i_ in range(3))

    def norm(v):
        l_ = math.sqrt(sum(c * c for c in v)) or 1.0
        return tuple(c / l_ for c in v)

    def cross(a, b):
        return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

    def tube(n, pts, r0, r1, tag='', squash=(1.0, 1.0)):
        """折れ線 pts に沿った管の表面(半径 r0 → r1)。squash: 管の断面の 2 方向の縮み。"""
        L = [math.dist(pts[k], pts[k + 1]) for k in range(len(pts) - 1)]
        tot = sum(L)
        out = []
        for _ in range(n):
            d = R.random() * tot
            k = 0
            while k < len(L) - 1 and d > L[k]:
                d -= L[k]
                k += 1
            f = d / L[k] if L[k] else 0.0
            c = V(pts[k], pts[k + 1], f)
            ax = norm(tuple(pts[k + 1][i_] - pts[k][i_] for i_ in range(3)))
            ref = (1, 0, 0) if abs(ax[0]) < 0.9 else (0, 1, 0)
            u = norm(cross(ax, ref))
            w = cross(ax, u)
            a = R.uniform(0, 2 * math.pi)
            r = r0 + (r1 - r0) * ((sum(L[:k]) + d) / tot)
            nv = tuple(squash[0] * math.cos(a) * u[i_] + squash[1] * math.sin(a) * w[i_] for i_ in range(3))
            out.append((tuple(c[i_] + r * nv[i_] for i_ in range(3)), tag, norm(nv)))
        return out

    def shell(n, c, r, tag='', upper=None):
        """楕円体の表面。upper: (軸, 下限) の時、その軸の向きの値が下限より大きい所だけ。"""
        out = []
        while len(out) < n:
            v = norm((R.gauss(0, 1), R.gauss(0, 1), R.gauss(0, 1)))
            if upper and v[upper[0]] < upper[1]: continue
            out.append(((c[0] + v[0] * r[0], c[1] + v[1] * r[1], c[2] + v[2] * r[2]), tag, norm((v[0] / r[0], v[1] / r[1], v[2] / r[2]))))
        return out

    def line(n, a, b, j=0.0, tag='', nv=(1, 0, 0)):
        return [(tuple(V(a, b, (k + 0.5) / n)[i_] + R.uniform(-j, j) for i_ in range(3)), tag, nv) for k in range(n)]

    K = SWARM_N / 300.0
    def n_(c):
        return max(1, int(round(c * K)))

    # 大剣・獣・弓・短剣の群れの形は写実の形(_swarm_real_shapes。依頼者の承認 2026-12-08)
    sword, daggers, beast, bow = _swarm_real_shapes()
    scatter = shell(SWARM_N, (0, 4, 0), (26, 20, 26))
    for i_ in range(len(scatter)):
        (x, y, z), t_, nv = scatter[i_]
        k = R.uniform(0.55, 1.0)
        scatter[i_] = ((x * k, 4 + (y - 4) * k, z * k), t_, nv)

    def fit(sh, fill):
        # 数を SWARM_N に揃える(足りない分は fill から、多い分は間引く。部位の付いた蛾は残す)
        while len(sh) < SWARM_N: sh.append(fill())
        while len(sh) > SWARM_N:
            k = R.randrange(len(sh))
            if sh[k][1] == '': sh.pop(k)
        return sh
    return {'sword': sword, 'beast': beast, 'bow': bow, 'daggers': daggers, 'scatter': scatter}


def moth_swarm():
    """灯蛾の群れ(カルムの塩原の夜の主。Lv27)。
    調べた事(2026-11 に Web で調査):
    - モチーフの実物 1 = ムクドリの群れ(マーマレーション)。何万羽が一つの体のように形を変え、涙の滴・渦・長い縄などへ移り変わる。
      先導役は居ない。一羽ずつが近くの 6〜7 羽にだけ合わせる(離れ過ぎない・ぶつからない・同じ向きへ)。群れは縁ほど密になる。
    - モチーフの実物 2 = 灯りに集まる蛾(夜に光へ寄る)。
    - モンハンの近いモンスター = アトラル・カ。廃墟の瓦礫を糸で組んだ巨大な「動く城」を操り、本体は胸の繭に隠れている。
      十分に傷を受けると城が崩れ、本体と直接戦う。考え方だけ借りる(集めた物で大きな形を作り、本体は中に隠れ、崩すと本体が出る)。形・名前・絵は写さない。
    コンセプト(塩原で死んだ旅人たちの願い「灯りが欲しい」が蛾になって群れた。女王は最初に死んだ旅人の灯の芯): 蛾 400 匹がそれぞれ淡い灯の色に光る。
    群れは剣・獣・弓の形をとる(旅人の持っていた物と、連れていた獣)。女王は白く光る大きな蛾で、形の真ん中に隠れ、組み直す間だけ姿を見せる。
    骨: body > swarm(群れの真ん中。形ごとの技はここを動かす)> moth_000〜moth_399、body > queen、body > ctl・ctl2(合図の骨。箱なし)。
    休めの形は剣(蛾の骨の位置 = 剣の形)。"""
    import random
    m = Model()
    MOTH, MOTH2, MOTH3, QUEEN, QWING, QEYE = range(6)
    mats = {MOTH: ('glow', (255, 214, 140)), MOTH2: ('glow', (255, 186, 104)), MOTH3: ('glow', (248, 236, 196)),
            QUEEN: ('glow', (255, 250, 232)), QWING: ('glow', (226, 240, 255)), QEYE: ('eye', (255, 120, 80))}
    body = m.part(m.root, (0, 24 - SWARM_PIVOT, 0), name='body')
    swarm = m.part(body, (0, 0, 0), name='swarm')
    R = random.Random(911)
    for i, ((x, y, z), _, nv) in enumerate(_swarm_shapes()['sword']):
        # 蛾の羽(薄い板)を形の面に沿わせる(板の法線を形の面の向き nv へ。Java の MothSwarmModel.orient と同じ)
        b, a_ = swarm_orient(nv)
        mo = m.part(swarm, (x, -y, z), (-b, -a_, 0.0), name='moth_%03d' % i)
        m.box(mo, (MOTH, MOTH2, MOTH3)[i % 3], -1.2, -0.12, -0.8, 2.4, 0.25, 1.6)
    q = m.part(body, (0, 0, 0), name='queen')
    m.box(q, QUEEN, -0.8, -0.8, -2.5, 1.6, 1.6, 5)
    for sx in (1, -1):
        m.box(q, QWING, 0.6 if sx > 0 else -6.6, -0.2, -3, 6, 0.4, 5)
        m.box(q, QWING, 0.6 if sx > 0 else -4.6, -0.2, 2, 4, 0.4, 3)
    m.box(q, QEYE, -0.9, -0.9, -2.7, 0.6, 0.6, 0.4)
    m.box(q, QEYE, 0.3, -0.9, -2.7, 0.6, 0.6, 0.4)
    m.part(body, (0, 0, 0), name='ctl')
    m.part(body, (0, 0, 0), name='ctl2')
    return m, mats, 30.0, []


def moth_swarm_anims():
    """灯蛾の群れの動き(群れ全体と合図の骨だけ)。形の表(assets/mmmo/swarm/moth_swarm.json)もここで書く(BOSS_GROW 倍した位置)。
    大剣: cleave・thrust・whirl・triple(三連斬)・crescents(鱗刃)・skyfall(天降る大剣)。獣: pounce・claws・rush・devour(群れ喰らい)・breath(鱗粉の息)。短剣の群れ: barrage・blades・storm。
    弓: volley・rain・fan・comet(灯の大矢)・snipe(狙い撃ち)。咆哮・night(灯火の夜。第二形態)。組み直しの間は scatter(群れの渦)。"""
    mob = 'moth_swarm'
    sh = _swarm_shapes()
    k = BOSS_GROW
    out = {'scale': k, 'pivot': SWARM_PIVOT * k, 'tags': [SWARM_TAG[t] for _, t, _n in sh['beast']],
           'tags_bow': [SWARM_TAG[t] for _, t, _n in sh['bow']], 'tags_dagger': [SWARM_TAG[t] for _, t, _n in sh['daggers']],
           'dagger_ring': [v * k for v in DAGGER_RING_C], 'moth_scale': {'sword': 1.0, 'beast': 1.4, 'bow': 0.95, 'daggers': 0.85, 'scatter': 1.0},
           'hips': {'fl': [4.5 * k, -15 * k, -11 * k], 'fr': [-4.5 * k, -15 * k, -11 * k], 'hl': [4.5 * k, -15 * k, 12 * k], 'hr': [-4.5 * k, -15 * k, 12 * k]},
           'string_half': 34 * k}
    for nm in ('sword', 'beast', 'bow', 'daggers', 'scatter'):
        out[nm] = [[round(v * k, 3) for v in p_] for p_, _, _n in sh[nm]]
        out[nm + '_n'] = [[round(v, 3) for v in n_] for _, _, n_ in sh[nm]]
    path = os.path.join(ASSETS, 'swarm', 'moth_swarm.json')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(out, f, separators=(',', ':'))
        f.write('\n')

    def base(t, amp=1.0):
        return Pose().p('body', y=1.2 * amp * S(t, 2.4)).r('swarm', z=2.5 * amp * S(t, 3.6), x=1.5 * amp * S(t, 2.9))

    def idle(t):
        return base(t)

    WL, WS = 0.8, 40.0
    def walk(t):
        return base(t, 0.6).r('ctl', x=28 * S(t, WL))

    def scatter(t):
        return Pose().p('body', y=2.0 * S(t, 1.0)).r('swarm', y=360 * t / 1.0)

    def ph(t, mv):
        p_, k_ = phase(t, mob, mv)
        if p_ == 'wind': return sm(k_), 0.0, 0.0
        if p_ == 'act': return 1.0, k_, 0.0
        return 1.0, 1.0, sm(k_)

    # 動きの作り込み(2026-12-08 依頼者「モーションも凝って」): 溜めは引いてから終わりでぐっと深く(予備動作)、振りは速く抜けて行き過ぎてから戻る(行き過ぎ)、
    # 戻りは小さく揺れて収まる(余韻)。back = 行き過ぎのある 0→1、settle = 収まりの揺れ、antic = 溜め
    def back(k_, over=0.18):
        k_ = max(0.0, min(1.0, k_))
        return k_ + over * math.sin(math.pi * k_) * (1 if k_ > 0.5 else 0.3)

    def settle(r_, amp):
        return amp * math.sin(r_ * math.pi * 2.5) * (1 - r_)

    def antic(w_):
        return sm(w_) + 0.15 * math.sin(math.pi * min(1.0, w_ * 1.3)) * (w_ > 0.6)

    # ---- 大剣
    def cleave(t):   # 刃を横へ寝かせて片側へ大きく引き、前を横切って薙ぎ抜け、行き過ぎてから戻る
        w, a, r = ph(t, 'cleave')
        sw = back(min(1.0, a / 0.4), 0.22)
        yaw = 80 * antic(w) - 175 * sw
        return base(t, 0.3).r('swarm', x=85 * w * (1 - r), y=yaw * (1 - r) + settle(r, 12), z=-12 * sw * (1 - r)).p('body', y=-3 * w * (1 - a) + 2 * sw * (1 - r))

    def thrust(t):   # 刃先を前へ倒して後ろへ深く引き、体ごと踏み込んでまっすぐ突き出す
        w, a, r = ph(t, 'thrust')
        sw = back(min(1.0, a / 0.3), 0.15)
        return base(t, 0.3).r('swarm', x=90 * w * (1 - r) + settle(r, 6)).p('swarm', z=(14 * antic(w) - 40 * sw) * (1 - r), y=-6 * w * (1 - r))

    def whirl(t):    # 刃を水平に寝かせ、身を沈めて 2 回転、最後に少し流れて止まる
        w, a, r = ph(t, 'whirl')
        spin = 720 * sm(a) + 40 * math.sin(math.pi * r) * (1 - r)
        return base(t, 0.3).r('swarm', x=88 * w * (1 - r), y=spin * (1 - r) - 30 * antic(w) * (1 - a), z=8 * math.sin(a * 4 * math.pi) * (1 - r)).p('swarm', y=-8 * w * (1 - r))

    def triple(t):   # 三連斬: 右から左へ薙ぐ → 返して左から右へ → 振りかぶって叩きつける
        w, a, r = ph(t, 'triple')
        if a <= 0:
            yaw, x, lift, slam = 70 * antic(w), 85 * w, 0.0, 0.0
        elif a < 0.36:
            k_ = back(a / 0.36, 0.2)
            yaw, x, lift, slam = 70 - 150 * k_, 85, 0.0, 0.0
        elif a < 0.7:
            k_ = back((a - 0.36) / 0.34, 0.2)
            yaw, x, lift, slam = -80 + 160 * k_, 85, 0.0, 0.0
        else:
            k_ = (a - 0.7) / 0.3
            yaw, x = 80 * (1 - sm(min(1.0, k_ * 2))), 85 * (1 - sm(min(1.0, k_ * 2)))
            lift = sm(min(1.0, k_ * 2.5)) * (1 - sm(max(0.0, (k_ - 0.4) / 0.6)))
            slam = sm(max(0.0, (k_ - 0.4) / 0.6))
        return base(t, 0.3).r('swarm', x=(x - 35 * lift + 105 * slam) * (1 - r) + settle(r, 10), y=yaw * (1 - r)).p('swarm', y=(6 * lift - 4 * slam) * (1 - r), z=-12 * slam * (1 - r))

    def crescents(t):   # 鱗刃: 大剣を高く掲げて光を溜め、斜めに振り下ろして刃を飛ばす
        w, a, r = ph(t, 'crescents')
        down = back(min(1.0, a / 0.35), 0.25)
        return base(t, 0.3).r('swarm', x=(-30 * antic(w) + 110 * down) * (1 - r) + settle(r, 10), z=(25 * w - 50 * down) * (1 - r)) \
            .p('swarm', y=6 * w * (1 - a) - 4 * down * (1 - r)).s('swarm', 1 + 0.08 * w * (1 - a))

    def skyfall(t):  # 天降る大剣: 身を沈めてから空へ一気に昇りつつ切っ先を下へ返し、とんでもない速さで落ちて刺さる。刺さったまま震え、抜けて起き上がる
        w, a, r = ph(t, 'skyfall')
        dip = 4 * math.sin(math.pi * min(1.0, w / 0.25)) * (w < 0.25)
        up = sm(max(0.0, (w - 0.2) / 0.8))
        fall = sm(min(1.0, a / 0.25))
        y = -dip + 95 * up * (1 - fall)
        flip = 180 * up * (1 - r)
        quiver = 3 * math.sin(t * 90) * (a > 0.25) * (1 - r)
        return base(t, 0.2).p('body', y=y - 6 * fall * (1 - r)).r('swarm', x=flip + quiver + settle(r, 14), z=quiver).s('swarm', 1 + 0.25 * up * (1 - r))

    # ---- 獣
    def pounce(t):   # 身を低く沈めて尻を振り、伸び上がって跳び、着いて前のめりに踏ん張る
        w, a, r = ph(t, 'pounce')
        up = math.sin(math.pi * a)
        wig = 6 * math.sin(w * math.pi * 6) * w * (1 - a)
        return base(t, 0.2).p('swarm', y=-5 * antic(w) * (1 - a) + 7 * up - 2 * math.sin(math.pi * r)) \
            .r('swarm', x=-14 * up + 9 * w * (1 - a) + 10 * math.sin(math.pi * r), y=wig).r('ctl', x=-40 * up + 22 * w * (1 - a))

    def claws(t):    # 左前脚・右前脚の順に振り下ろし、体を左右へひねる
        w, a, r = ph(t, 'claws')
        left = math.sin(math.pi * min(1.0, a * 2)) if a < 0.5 else 0.0
        right = math.sin(math.pi * min(1.0, (a - 0.5) * 2)) if a >= 0.5 else 0.0
        return base(t, 0.2).r('ctl2', x=75 * (w * (1 - a) * 0.6 + left), z=75 * right).r('swarm', x=-8 * w * (1 - r), y=(14 * left - 14 * right) * (1 - r), z=6 * left - 6 * right)

    def rush(t):     # 低く構えて、脚を速く回しながら突っ込み、止まる時に前へつんのめる
        w, a, r = ph(t, 'rush')
        return base(t, 0.2).r('swarm', x=10 * w * (1 - r) + 14 * math.sin(math.pi * r)).r('ctl', x=40 * S(t, 0.3) * (1 - r) * (a > 0 or w > 0.9))

    def devour(t):   # 群れ喰らい: 獣の体が前へ長く伸びて蛾の川になって走り抜け、向こうで縮んで獣に戻る
        w, a, r = ph(t, 'devour')
        st = math.sin(math.pi * a)
        return base(t, 0.2).r('swarm', x=12 * antic(w) * (1 - a)).p('swarm', y=-4 * w * (1 - r)).s('swarm', (1 - 0.35 * st, 1 - 0.45 * st, 1 + 1.4 * st)) \
            .r('ctl', x=40 * S(t, 0.25) * (a > 0) * (1 - r))

    def breath(t):   # 鱗粉の息: 頭を下げて胸をふくらませ、首を左右へ振りながら吹きつける
        w, a, r = ph(t, 'breath')
        sway = 22 * math.sin(a * 2 * math.pi * 1.5) * (1 - r)
        return base(t, 0.2).r('swarm', x=-10 * antic(w) * (1 - a) + 10 * (a > 0) * (1 - r), y=sway).s('swarm', 1 + 0.12 * w * (1 - a)).p('swarm', y=-2 * (a > 0) * (1 - r))

    # ---- 弓
    def draw_(t, mv, shots, deep=10):
        w, a, r = ph(t, mv)
        if a <= 0: return deep * w
        if r > 0: return 0.0
        n = len(shots)
        for i, s0 in enumerate(shots):
            s1 = shots[i + 1] if i + 1 < n else 1.0
            if a < s1:
                kk = (a - s0) / (s1 - s0)
                return deep * sm(kk / 0.6) if i + 1 < n else 0.0
        return 0.0

    def recoil(t, mv, shots):   # 放った直後に弓が跳ねる
        w, a, r = ph(t, mv)
        if a <= 0 or r > 0: return 0.0
        return max([math.exp(-((a - s0) / 0.05) ** 2) for s0 in shots] + [0.0])

    def volley(t):
        sh_ = [0.0, 0.33, 0.66]
        return base(t, 0.3).p('ctl', x=draw_(t, 'volley', sh_)).r('swarm', x=-8 * recoil(t, 'volley', sh_))

    def rain(t):     # 弓を空へ向けて射ち上げる
        w, a, r = ph(t, 'rain')
        sh_ = [0.0, 0.5]
        return base(t, 0.3).r('swarm', x=-65 * w * (1 - r) - 8 * recoil(t, 'rain', sh_)).p('ctl', x=draw_(t, 'rain', sh_))

    def fan(t):      # 弓を横に寝かせ、一度に広がる矢を放つ
        w, a, r = ph(t, 'fan')
        return base(t, 0.3).r('swarm', z=80 * w * (1 - r), x=-10 * recoil(t, 'fan', [0.0])).p('ctl', x=draw_(t, 'fan', [0.0]))

    def comet(t):    # 灯の大矢: 弓を大きく引き絞って震え、放つと反動で大きくのけぞる
        w, a, r = ph(t, 'comet')
        shake_ = 1.5 * math.sin(t * 80) * w * (w > 0.6) * (1 - a)
        return base(t, 0.3).p('ctl', x=draw_(t, 'comet', [0.0], 18)).r('swarm', x=-22 * recoil(t, 'comet', [0.0]) + settle(r, 8) + shake_, z=shake_ * 0.6) \
            .s('swarm', 1 + 0.06 * w * (1 - a))

    def snipe(t):    # 狙い撃ち: 二度引いて、狙いを変えながら放つ
        w, a, r = ph(t, 'snipe')
        sh_ = [0.0, 0.5]
        return base(t, 0.3).p('ctl', x=draw_(t, 'snipe', sh_, 12)).r('swarm', y=-25 * math.sin(math.pi * a) * (1 - r), x=-10 * recoil(t, 'snipe', sh_))

    # ---- 短剣の群れ(合図の骨 ctl: 回転 z = 輪の回り(度)、位置 z = 短剣の飛び出し(px。1 本ずつ遅れて出る))
    def barrage(t):  # 輪を速く回しながら、短剣を次々と撃ち出す
        w, a, r = ph(t, 'barrage')
        out = 0.0 if a <= 0 or r > 0 else 70 * abs(math.sin(a * math.pi * 4))
        return base(t, 0.3).r('ctl', z=90 * w + 900 * a + 40 * r).p('ctl', z=out).r('swarm', x=-6 * w * (1 - r))

    def blades(t):   # 刃の輪: 短剣を水平の輪に寝かせ、広げて 2 回転する
        w, a, r = ph(t, 'blades')
        return base(t, 0.3).r('swarm', x=90 * antic(w) * (1 - r), y=720 * sm(a) * (1 - r)).s('swarm', (1 + 0.7 * w * (1 - r), 1, 1 + 0.7 * w * (1 - r))).r('ctl', z=200 * w + 300 * a)

    def storm(t):    # 短剣の雨: 輪ごと高く昇り、切っ先を下へ向けて次々と落とす
        w, a, r = ph(t, 'storm')
        out = 0.0 if a <= 0 or r > 0 else 60 * abs(math.sin(a * math.pi * 3))
        return base(t, 0.3).p('swarm', y=16 * antic(w) * (1 - r)).r('swarm', x=-80 * w * (1 - r)).r('ctl', z=180 * w + 500 * a).p('ctl', z=out)

    # ---- 共通
    def roar(t):
        w, a, r = ph(t, 'roar')
        pulse = math.sin(math.pi * a)
        return base(t).s('swarm', 1 + 0.25 * pulse).p('body', y=3 * pulse)

    def night(t):    # 灯火の夜: 群れが高く昇ってほどけるように大きく広がって回り、終わりに降りて形へ戻る
        w, a, r = ph(t, 'night')
        up = antic(w) * (1 - r)
        return base(t, 0.3).p('body', y=26 * up).s('swarm', 1 + 0.8 * up).r('swarm', y=720 * a + 40 * w, x=10 * math.sin(a * math.pi * 4) * up)

    def hold(pose, k_):
        pose.s('swarm', 1 - 0.08 * k_)

    def collapse(pose, k_, dead):
        c = sm(k_)
        pose.p('body', y=-16 * c).s('swarm', (1 + 0.6 * c, 1 - 0.7 * c, 1 + 0.6 * c)).p('queen', y=-4 * c).r('ctl', x=-20 * c)
        return pose.s('queen', 1 - 0.5 * dead)

    a = {'idle': sample(3.6, idle), 'walk': sample(WL, walk, step=WL / 16), 'scatter': sample(1.0, scatter, step=1.0 / 20)}
    for mv, fn in (('cleave', cleave), ('thrust', thrust), ('whirl', whirl), ('triple', triple), ('crescents', crescents), ('skyfall', skyfall),
                   ('pounce', pounce), ('claws', claws), ('rush', rush), ('devour', devour), ('breath', breath),
                   ('volley', volley), ('rain', rain), ('fan', fan), ('comet', comet), ('snipe', snipe),
                   ('barrage', barrage), ('blades', blades), ('storm', storm), ('roar', roar), ('night', night)):
        a[mv] = sample(length(mob, mv), fn, loop=False)
    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', WL, WS, 0.0)], {}, {}


MOVES['moth_swarm'] = {'cleave': (16, 5, 14), 'thrust': (14, 6, 14), 'whirl': (18, 20, 16), 'triple': (14, 22, 16), 'crescents': (18, 8, 16), 'skyfall': (34, 8, 24),
                       'pounce': (12, 6, 14), 'claws': (10, 8, 12), 'rush': (14, 10, 14), 'devour': (14, 14, 16), 'breath': (18, 24, 14),
                       'volley': (14, 18, 12), 'rain': (20, 30, 16), 'fan': (16, 6, 14), 'comet': (30, 6, 18), 'snipe': (16, 24, 12),
                       'barrage': (12, 24, 12), 'blades': (16, 16, 14), 'storm': (18, 22, 14), 'roar': (0, 30, 10), 'night': (24, 70, 30)}
MOBS['moth_swarm'] = (moth_swarm, moth_swarm_anims, 'cleave')
BOUNDS['moth_swarm'] = (4, 6)
BOSS_SCALE['moth_swarm'] = BOSS_GROW
MOBS['moth_swarm'] = ((lambda f: lambda: scale_model(f(), BOSS_GROW))(moth_swarm), (lambda f: lambda: scale_anims(f(), BOSS_GROW))(moth_swarm_anims), 'cleave')
BOUNDS['moth_swarm'] = tuple(int(math.ceil(v * BOSS_GROW)) for v in BOUNDS['moth_swarm'])


# ================================================================== 灰都アシュヴェル本島の祭壇の主「灰の不死鳥」(依頼者の指示 2026-11-20)
PHOENIX_K = 2.2        # 元の大きさ × 2.2(さらにボスの 1.5)


def ash_phoenix_base():
    """灰の不死鳥(灰都アシュヴェル・本島の焼けた記録庫の祭壇の主。Lv52)。元の大きさ(PHOENIX_K 倍、さらにボスの 1.5 倍)。宙に浮いて戦う。
    見た目は伝説のフェニックス(依頼者の指示 2026-11-20: 「フェニックスのような見た目」)。
    調べた事(2026-11 に Web で調査):
    - モチーフの実物 1 = キンケイ(金鶏)。金の冠羽(先がわずかに赤)、首の後ろの橙のケープ(黒い横帯。広げると顔を覆う)、緋色の胸と腹、
      金の腰、体の 2/3 を占める長い尾(中央の尾羽に斑)。脚と嘴は黄色。
    - モチーフの実物 2 = 大きな猛禽(イヌワシ)。長く幅の広い翼の先の風切り羽が指のように開く。鉤の嘴、太い脚と鉤爪。
      伝説の不死鳥は、寿命が来ると香木の巣で自らを焼き、その灰から蘇る。
    - モンハンの近いモンスター = テオ・テスカトル(炎の鎧をまとい、溜めてから周り全部を焼く大爆発)と、バゼルギウス(落とした物が少し後に爆ぜる)。
      考え方だけ借りる: 溜めの長い大爆発は遠くへ逃げるのが答え・地面に書いた炎の文字が後から爆ぜる。形・名前・絵は写さない。
    形: 緋色の体を斜めに起こして浮き、金の冠羽を後ろへなびかせ、首に橙のケープ。翼は根元が深紅・中ほどが橙・先が金で、
    風切りの先が炎になる。尾は体の倍の長さの流れる飾り羽。
    コンセプト(都が焼け落ちた時に記録を守りきれなかった書記の願い「何度燃えても書き直したい」): 長い尾羽の先の目玉模様が、
    燃えながら文字の光る記録の頁になっている。
    倒れると灰の山になり、周りに燃えさしの頁が刺さる(頁を全部壊すまで、残った頁の分だけ蘇る。依頼者の決定: 何度でも)。蘇ると炎が青くなる。
    炎は橙(fire_*)と青(fire2_*)の 2 組の骨で、どちらを見せるかと、灰の山(ash)を見せるかは Java の描画(client/mob/AshPhoenixModel)が決める。
    骨: body > torso / neck > head(> fire_crown)、body > wing_l > wing2_l(> fire_wl)、wing_l > fire_vl、右も、
    body > tail > tail2 > tail3(> fire_tl)、body > leg_l > talon_l、torso > fire_chest、root > ash(灰の山)。fire_ の骨は fire2_ の組もある。"""
    m = Model()
    (CRIM, SCAR, ORNG, GOLDF, DEEP, BREAST, RUFF, BEAK, TALON, EYE, FIRE, FIRE_HI, BLUE, BLUE_HI, ASH, EMBER, PAGE, INK, CHAR, BONE, DOWN) = range(21)
    mats = {CRIM: ('scales', (178, 36, 30)), SCAR: ('flat', (222, 62, 32)), ORNG: ('flat', (244, 128, 38)), GOLDF: ('flat', (252, 198, 74)),
            DEEP: ('scales', (104, 22, 22)), BREAST: ('scales', (232, 78, 34)), RUFF: ('flat', (246, 152, 46)), BEAK: ('gold', (234, 186, 72)),
            TALON: ('gold', (196, 148, 60)), EYE: ('glow', (255, 240, 170)), FIRE: ('glow', (255, 136, 40)), FIRE_HI: ('glow', (255, 218, 100)),
            BLUE: ('glow', (80, 150, 255)), BLUE_HI: ('glow', (170, 220, 255)), ASH: ('stone', (88, 84, 82)), EMBER: ('glow', (255, 96, 40)),
            PAGE: ('flat', (230, 210, 164)), INK: ('glow', (255, 196, 90)), CHAR: ('flat', (46, 36, 32)), BONE: ('bone', (206, 196, 172)),
            DOWN: ('fur', (214, 70, 34))}
    FLAMES = (('fire', FIRE, FIRE_HI), ('fire2', BLUE, BLUE_HI))

    def feather(parent, org, rot, L, w, cols, h=0.6, bars=None):
        """付け根 org から +z へ伸びる羽(長さ L・幅 w)。cols の色を根元から順に等分。bars = 横帯の色(羽の上に細い帯)。"""
        f = m.part(parent, org, rot)
        n = len(cols)
        for i, c in enumerate(cols):
            m.box(f, c, -w / 2, -h / 2, L * i / n, w, h, L / n + 0.05)
        if bars is not None:
            for k in range(1, int(L // 3)):
                m.box(f, bars, -w / 2 - 0.05, -h / 2 - 0.1, k * 3.0, w + 0.1, h + 0.2, 0.5)
        return f

    def flame_at(tag, parent, org, rot, z, F, H, big=1.0):
        """parent の下に、feather と同じ付け根・向きの部品を作って先 z に炎を灯す(炎の骨の中に置く)。"""
        f = m.part(parent, org, rot)
        m.box(f, F, -0.9 * big, -1.0 * big, z - 0.4, 1.8 * big, 1.8 * big, 2.2 * big)
        m.box(f, H, -0.45 * big, -1.9 * big, z + 0.6 * big, 0.9 * big, 1.4 * big, 1.6 * big)
        return f

    body = m.part(m.root, (0, 12.0, 0), name='body')                   # 宙に浮く(地面 y = 28)
    # 胴: 斜めに起こした緋色の体(前 = -z が上)
    torso = m.part(body, (0, 0, 0), (rad(-35), 0, 0), name='torso')
    m.box(torso, CRIM, -3.5, -3.4, -6.0, 7.0, 6.8, 12.0)
    m.box(torso, BREAST, -3.2, -1.6, -7.0, 6.4, 5.4, 6.5)               # 緋色の胸
    m.box(torso, DOWN, -2.8, 2.6, -4.0, 5.6, 1.4, 8.0)                 # 腹の綿毛
    m.box(torso, DEEP, -3.9, -4.1, -4.5, 7.8, 1.6, 9.0)                # 背の深紅
    m.box(torso, GOLDF, -3.0, -4.0, 4.0, 6.0, 4.0, 4.0)                # 金の腰
    for k in range(3):                                                  # 胸の羽の重なり
        m.box(torso, SCAR if k % 2 else BREAST, -2.8 + k * 0.3, -1.0 + k * 1.6, -7.4, 5.6 - k * 0.6, 1.2, 1.0)
    for tag, F, H in FLAMES:
        fc = m.part(torso, (0, 0, 0), name=tag + '_chest')              # 胸の羽の縁が燃える
        for k, (x_, y_) in enumerate(((-2.4, -0.6), (2.4, -0.6), (-1.4, 1.6), (1.4, 1.6), (0.0, 3.0))):
            m.box(fc, F if k % 2 == 0 else H, x_ - 0.6, y_ - 0.6, -7.9, 1.2, 1.2, 1.0)
    # 首: 橙のケープ(黒い横帯)
    neck = m.part(body, (0, -3.0, -4.0), (rad(15), 0, 0), name='neck')
    m.box(neck, SCAR, -1.8, -7.0, -1.8, 3.6, 7.5, 3.6)
    for k in range(4):
        y_ = -6.2 + k * 1.7
        m.box(neck, RUFF, -2.6 - k * 0.25, y_, -0.6, 5.2 + k * 0.5, 1.7, 3.4 + k * 0.4)   # ケープの段(下ほど広い)
        m.box(neck, CHAR, -2.7 - k * 0.25, y_ + 1.2, 1.0, 5.4 + k * 0.5, 0.5, 2.0 + k * 0.4)
    # 頭: 鉤の嘴・光る目・金の冠羽(先が赤)
    head = m.part(neck, (0, -7.0, 0), (rad(-15), 0, 0), name='head')
    m.box(head, SCAR, -1.9, -3.4, -2.8, 3.8, 3.6, 5.0)
    m.box(head, GOLDF, -1.6, -3.7, -2.0, 3.2, 0.8, 4.0)                # 金の頭頂
    m.box(head, BEAK, -0.9, -2.3, -5.2, 1.8, 1.6, 2.6)                 # 嘴
    m.box(head, BEAK, -0.6, -1.0, -5.9, 1.2, 1.4, 1.2)                 # 鉤の先
    m.box(head, DEEP, -0.8, -0.8, -4.6, 1.6, 0.6, 2.0)                 # 下の嘴
    for sx in (-1, 1):
        m.box(head, EYE, sx * 1.95 - 0.3, -2.7, -1.8, 0.6, 0.9, 1.2)
        m.box(head, GOLDF, sx * 1.95 - 0.35, -3.3, -2.4, 0.7, 0.5, 2.6) # 目の上の金の筋
    crest = [(-1.0, 30, 7.0), (0.0, 40, 9.0), (1.0, 30, 7.0), (-0.6, 18, 6.0), (0.6, 18, 6.0)]
    for x_, ang, L in crest:
        org, rot = (x_, -3.4, -0.5), (rad(ang), rad(-x_ * 8), 0)
        feather(head, org, rot, L, 0.8, (GOLDF, GOLDF, SCAR), h=0.8)
    for tag, F, H in FLAMES:
        cr = m.part(head, (0, 0, 0), name=tag + '_crown')
        for x_, ang, L in crest:
            flame_at(tag, cr, (x_, -3.4, -0.5), (rad(ang), rad(-x_ * 8), 0), L, F, H, 0.8)
    # 翼: 根元が深紅・中ほどが橙・先が金。風切りは指のように開き、先が燃える
    for sd, sx in (('l', 1), ('r', -1)):
        w1 = m.part(body, (sx * 3.5, -3.5, -1.0), name='wing_' + sd)
        x0 = 0 if sx > 0 else -11.0
        m.box(w1, CRIM, x0, -0.7, -2.0, 11.0, 1.4, 3.0)                # 前縁
        m.box(w1, DEEP, x0, -1.3, 0.6, 11.0, 0.8, 3.0)                 # 小雨覆い
        sec = []
        for i in range(6):
            fx = sx * (0.95 + i * 1.85)
            sec.append(((fx, -0.1, 0.8), (0, sx * rad(-3 * i), 0), 11.0 - i * 0.2))
            feather(w1, (fx, -0.6, 0.6), (0, 0, 0), 6.0, 1.9, (SCAR, SCAR, ORNG), h=0.5)   # 雨覆い
        for org, rot, L in sec:
            feather(w1, org, rot, L, 1.8, (ORNG, ORNG, GOLDF))           # 次列風切り
        for tag, F, H in FLAMES:
            fv = m.part(w1, (0, 0, 0), name=tag + '_v' + sd)
            for org, rot, L in sec:
                flame_at(tag, fv, org, rot, L, F, H, 0.8)
        w2 = m.part(w1, (sx * 11.0, 0, 0), name='wing2_' + sd)
        x1 = 0 if sx > 0 else -7.5
        m.box(w2, CRIM, x1, -0.6, -1.6, 7.5, 1.2, 2.4)
        m.box(w2, SCAR, x1, -0.8, 0.6, 7.5, 0.6, 3.0)
        pri = []
        for i in range(7):
            fx = sx * (0.8 + i * 1.1)
            pri.append(((fx, 0.0, 0.6), (0, sx * rad(-(10 + i * 11)), 0), 12.0 + i * 1.2))
        for org, rot, L in pri:
            feather(w2, org, rot, L, 1.7, (SCAR, ORNG, GOLDF))           # 初列風切り(先ほど外へ開く)
        for tag, F, H in FLAMES:
            fw = m.part(w2, (0, 0, 0), name=tag + '_w' + sd)
            for org, rot, L in pri:
                flame_at(tag, fw, org, rot, L, F, H)
    # 尾: 体の倍の長さの流れる飾り羽。先の目玉模様が燃える記録の頁(文字が光る)
    tail = m.part(body, (0, 3.0, 5.5), (rad(-12), 0, 0), name='tail')
    for k, ang in enumerate((-30, -16, 16, 30)):                        # 横の飾り羽(緋と金)
        feather(tail, (0, 0, 0), (0, rad(ang), 0), 13.0 - abs(ang) * 0.1, 1.6, (SCAR, ORNG, GOLDF))
    for k, ang in enumerate((-9, 0, 9)):
        feather(tail, (0, -0.6, 0), (0, rad(ang), 0), 6.0, 2.4, (GOLDF,), h=0.8)   # 金の上尾筒
    STREAM = (-1.4, 0.0, 1.4)
    for x_ in STREAM:
        feather(tail, (x_, 0.4, 0), (0, rad(x_ * 3), 0), 12.0, 1.3, (ORNG, ORNG), bars=DEEP)
    tail2 = m.part(tail, (0, 0.4, 12.0), (rad(-10), 0, 0), name='tail2')
    for x_ in STREAM:
        feather(tail2, (x_ * 1.6, 0, 0), (0, rad(x_ * 5), 0), 11.0, 1.2, (ORNG, GOLDF), bars=DEEP)
    tail3 = m.part(tail2, (0, 0, 11.0), (rad(-10), 0, 0), name='tail3')
    pages = []
    for x_ in STREAM:
        px = x_ * 3.4
        pages.append(px)
        m.box(tail3, GOLDF, px - 0.5, -0.3, -0.5, 1.0, 0.6, 2.0)
        m.box(tail3, PAGE, px - 1.6, -0.3, 1.2, 3.2, 0.6, 4.0)          # 燃える頁
        for r in range(3):
            m.box(tail3, INK, px - 1.1, -0.45, 1.8 + r * 1.1, 2.2, 0.3, 0.4)   # 光る文字
        m.box(tail3, CHAR, px - 1.7, -0.35, 4.8, 3.4, 0.7, 0.8)        # 焦げた縁
    for tag, F, H in FLAMES:
        ft = m.part(tail3, (0, 0, 0), name=tag + '_tl')
        for px in pages:
            m.box(ft, F, px - 1.4, -1.3, 5.2, 2.8, 1.6, 1.4)
            m.box(ft, H, px - 0.6, -2.3, 5.6, 1.2, 1.2, 1.0)
    # 脚: たたんだ金の脚と鉤爪
    for sd, sx in (('l', 1), ('r', -1)):
        lg = m.part(body, (sx * 1.8, 3.0, 1.5), (rad(35), 0, 0), name='leg_' + sd)
        m.box(lg, DOWN, -1.2, 0, -1.2, 2.4, 2.6, 2.4)
        m.box(lg, TALON, -0.5, 2.4, -0.5, 1.0, 2.4, 1.0)
        tl = m.part(lg, (0, 4.8, 0), name='talon_' + sd)
        for x_ in (-0.9, 0.0, 0.9):
            m.box(tl, TALON, x_ - 0.4, 0, -2.4, 0.8, 0.8, 2.6)
            m.box(tl, CHAR, x_ - 0.4, 0.6, -2.9, 0.8, 1.0, 0.8)
        m.box(tl, TALON, -0.4, 0, 0.2, 0.8, 0.8, 1.6)
    # 灰の山(倒れた後。ふだんは描画で隠す)
    ash = m.part(m.root, (0, 28.0, 0), name='ash')
    for (x_, z_, w_, h_) in ((0, 0, 14, 4), (0, 0, 10, 7), (0, 0, 6, 9), (5, 3, 6, 3), (-5, -2, 6, 3), (2, -5, 5, 2)):
        m.box(ash, ASH, x_ - w_ / 2, -h_, z_ - w_ / 2, w_, h_, w_)
    for (x_, z_) in ((2, 1), (-3, -1), (0, -3), (4, 4), (-1, 3)):
        m.box(ash, EMBER, x_ - 0.6, -9.2 + abs(x_) * 0.8, z_ - 0.6, 1.2, 1.0, 1.2)
    m.box(ash, GOLDF, -0.4, -12.0, -0.4, 0.8, 3.0, 0.8)                # 灰から突き出た金の冠羽
    return m, mats, 28.0, []


def ash_phoenix_anims():
    """灰の不死鳥の動き(宙に浮く)。大きくゆっくり羽ばたき、頁の羽がはためく。技: 翼の払い(wing)・滑空の突っ込み(swoop)・燃える頁の吹雪(pages)・
    火の雨(firerain)・灰の竜巻(tornado)・炎の書き付け(script)・大爆発(nova。溜めて体を丸め、一気に開く)・羽ばたきの押し返し(flap)・咆哮(roar)。
    灰の山(ash。倒れた後に繰り返し)。"""
    mob = 'ash_phoenix'

    def flap(pose, t, rate=2.0, amp=1.0):
        a = S(t, rate)
        pose.r('wing_l', z=(-8 + 32 * a) * amp).r('wing_r', z=(8 - 32 * a) * amp)
        pose.r('wing2_l', z=(-4 + 22 * S(t, rate, ph=0.12)) * amp).r('wing2_r', z=(4 - 22 * S(t, rate, ph=0.12)) * amp)
        pose.r('tail', x=5 * S(t, rate, ph=0.3), y=4 * S(t, rate * 2, ph=0.2)).r('tail2', x=8 * S(t, rate, ph=0.45)).r('tail3', x=10 * S(t, rate, ph=0.6))
        return pose

    def idle(t):
        pose = Pose().p('body', y=1.2 * S(t, 2.0)).r('neck', x=4 * S(t, 4.0)).r('head', y=12 * S(t, 8.0))
        pose.r('leg_l', x=8 * S(t, 2.0)).r('leg_r', x=8 * S(t, 2.0, ph=0.1))
        return flap(pose, t)

    FL, FS = 1.0, 48.0
    def walk(t):
        pose = Pose().p('body', y=0.8 * S(t, FL)).r('body', x=18).r('neck', x=-12)
        pose.r('leg_l', x=35).r('leg_r', x=35)
        return flap(pose, t, rate=FL, amp=1.2)

    def ash(t):
        return Pose().p('body', y=-200.0)                               # 鳥の体は描画で隠す(念のため地面の下へ)

    rest = idle(0.0)
    a = {'idle': sample(8.0, idle), 'walk': sample(FL, walk, step=FL / 24), 'ash': sample(2.0, ash)}
    a['wing'] = keyed(mob, 'wing', rest, P(body=(0, 40, 0), wing_r=(0, -30, 15), wing_l=(0, 0, 20)),
                      P(body=(0, -50, 0), wing_r=(0, 40, -25), wing2_r=(0, 20, 0), wing_l=(0, 0, -10)), hit=0.3)
    a['swoop'] = keyed(mob, 'swoop', rest, P(body=(-25, 0, 0), body_p=(0, -4.0, 2.0), wing_l=(0, 0, 45), wing_r=(0, 0, -45)),
                       P(body=(30, 0, 0), body_p=(0, 2.0, -3.0), wing_l=(0, 0, 0), wing_r=(0, 0, 0), leg_l=(-80, 0, 0), leg_r=(-80, 0, 0)), hit=0.25)
    a['pages'] = keyed(mob, 'pages', rest, P(body=(-10, 0, 0), wing_l=(0, -40, 40), wing_r=(0, 40, -40), neck=(-15, 0, 0)),
                       P(body=(10, 0, 0), wing_l=(0, 30, -10), wing_r=(0, -30, 10), neck=(15, 0, 0)), hit=0.2)
    a['firerain'] = keyed(mob, 'firerain', rest, P(body_p=(0, -4.0, 0), wing_l=(0, 0, 60), wing_r=(0, 0, -60), neck=(-30, 0, 0)),
                          P(body_p=(0, -4.0, 0), wing_l=(0, 0, -25), wing_r=(0, 0, 25)), hit=0.2,
                          shake=lambda t: P(wing_l=(0, 0, 15 * S(t, 0.3)), wing_r=(0, 0, -15 * S(t, 0.3))))
    a['tornado'] = keyed(mob, 'tornado', rest, P(body=(0, -30, 0), wing_l=(0, 0, 40), wing_r=(0, 0, -40)),
                         P(body=(0, 30, 0), wing_l=(0, 0, -30), wing_r=(0, 0, 30)), hit=0.3,
                         shake=lambda t: P(body=(0, 25 * S(t, 0.4), 0)))
    a['script'] = keyed(mob, 'script', rest, P(neck=(25, 0, 0), head=(25, 0, 0), body=(15, 0, 0)), P(neck=(40, 0, 0), head=(30, 0, 0), body=(25, 0, 0)), hit=0.3,
                        shake=lambda t: P(head=(0, 15 * S(t, 0.5), 0)))
    a['nova'] = keyed(mob, 'nova', rest, P(wing_l=(0, -70, -40), wing_r=(0, 70, 40), wing2_l=(0, -60, 0), wing2_r=(0, 60, 0), neck=(30, 0, 0), body_p=(0, -2.0, 0)),
                      P(wing_l=(0, 0, 70), wing_r=(0, 0, -70), wing2_l=(0, 0, 30), wing2_r=(0, 0, -30), neck=(-35, 0, 0), body=(-15, 0, 0)), hit=0.15,
                      shake=lambda t: P(body=(0, 0, 2 * S(t, 0.12))))
    a['flap'] = keyed(mob, 'flap', rest, P(wing_l=(0, 0, 60), wing_r=(0, 0, -60), body=(-10, 0, 0)), P(wing_l=(0, 0, -40), wing_r=(0, 0, 40), body=(10, 0, 0)), hit=0.3)
    a['roar'] = keyed(mob, 'roar', rest, P(neck=(15, 0, 0)), P(neck=(-35, 0, 0), head=(-15, 0, 0), wing_l=(0, 0, 60), wing_r=(0, 0, -60)), hit=0.25,
                      shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12))))

    def hold(pose, k):
        pose.p('body', y=1.2 * k).r('body', x=-8 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=13.0 * c).r('body', x=20 * c, z=10 * c)
        pose.r('wing_l', z=-30 * c).r('wing_r', z=30 * c).r('neck', x=30 * c).r('head', z=15 * dead)
        return pose

    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', FL, FS, 0.0)], {}, {}


MOVES['ash_phoenix'] = {'wing': (16, 5, 16), 'swoop': (22, 10, 22), 'pages': (20, 6, 16), 'firerain': (22, 24, 16), 'tornado': (20, 40, 18), 'script': (24, 30, 16),
                        'nova': (44, 6, 36), 'flap': (16, 4, 14), 'roar': (0, 30, 10)}
BOSS_SCALE['ash_phoenix'] = PHOENIX_K * BOSS_GROW
MOBS['ash_phoenix'] = ((lambda: scale_model(ash_phoenix_base(), PHOENIX_K * BOSS_GROW)), (lambda: scale_anims(ash_phoenix_anims(), PHOENIX_K * BOSS_GROW)), 'nova')
BOUNDS['ash_phoenix'] = (14, 10)


def ash_page():
    """燃えさしの頁(灰の不死鳥が倒れた時に周りへ刺さる。world/AshPage)。斜めに地面へ刺さった大きな羊皮紙の頁で、縁が燃え、根元に燃えさし。
    骨: body > flame。"""
    m = Model()
    PAGE, PAGE2, CHAR, INK, FIRE, FIRE_HI, EMBER = range(7)
    mats = {PAGE: ('flat', (226, 206, 160)), PAGE2: ('flat', (196, 172, 124)), CHAR: ('flat', (46, 36, 32)), INK: ('flat', (40, 30, 30)),
            FIRE: ('glow', (255, 136, 40)), FIRE_HI: ('glow', (255, 214, 96)), EMBER: ('glow', (255, 96, 40))}
    body = m.part(m.root, (0, 24.0, 0), name='body')
    sheet = m.part(body, (0, 0, 0), (rad(-15), 0, rad(8)))
    m.box(sheet, PAGE, -6.0, -20.0, -0.5, 12.0, 20.0, 1.0)
    for k in range(6):
        m.box(sheet, INK, -4.5, -18.0 + k * 2.6, -0.7, 9.0 - (k % 3) * 1.5, 0.6, 0.3)
    m.box(sheet, CHAR, -6.2, -20.6, -0.6, 12.4, 1.2, 1.2)
    m.box(sheet, CHAR, 5.0, -20.0, -0.6, 1.4, 20.0, 1.2)
    flame = m.part(sheet, (0, -20.0, 0), name='flame')
    for x_, h_ in ((-4.0, 3.0), (-1.0, 4.5), (2.0, 3.5), (5.0, 2.5)):
        m.box(flame, FIRE, x_ - 1.0, -h_, -0.8, 2.0, h_, 1.6)
        m.box(flame, FIRE_HI, x_ - 0.5, -h_ - 1.0, -0.5, 1.0, 1.4, 1.0)
    for x_, z_ in ((-3.0, 1.5), (2.5, -1.5), (0.0, 2.5)):
        m.box(body, EMBER, x_ - 0.8, -1.0, z_ - 0.8, 1.6, 1.0, 1.6)
        m.box(body, CHAR, x_ - 1.4, -0.6, z_ - 1.4, 2.8, 0.6, 2.8)
    return m, mats, 24.0, []


def ash_page_anims():
    """燃えさしの頁の動き: 炎が揺らめく(絵の拡大はしない)。打たれると頁が揺れる(反応)。"""
    def idle(t):
        return Pose().r('flame', z=5 * S(t, 0.7), x=4 * S(t, 0.5)).p('flame', y=0.3 * S(t, 0.4))
    a = {'idle': sample(2.8, idle), 'walk': sample(2.8, idle)}

    def hold(pose, k):
        pose.r('body', z=6 * k)

    def collapse(pose, k, dead):
        return pose.r('body', x=70 * sm(k))
    a.update(reactions(hold=hold, collapse=collapse))
    return a, [], {}, {}


MOVES['ash_page'] = {}                          # 技は無い(物)
MOBS['ash_page'] = (ash_page, ash_page_anims, 'idle')
BOUNDS['ash_page'] = (3, 3)


# ================================================================== エルダ大森林の夜の主「仮面の大梟」(依頼者の指示 2026-11-20)
OWL_K = 2.0            # 元の大きさ × 2.0(さらにボスの 1.5)
OWL_MASKS = ('ear', 'eye', 'fang', 'sleep', 'lie')


def mask_owl_base():
    """仮面の大梟(エルダ大森林・虚ろの森の夜の主。Lv18)。元の大きさ(OWL_K 倍、さらにボスの 1.5 倍)。宙に浮いて戦う。
    調べた事(2026-11 に Web で調査):
    - モチーフの実物 = フクロウ(ワシミミズク)。丸く大きな頭と、音を集める皿の形の顔(顔盤)。左右で高さの違う耳の孔で音の場所を割り出す。
      羽根の縁がぎざぎざで音を立てずに飛ぶ。首は 270 度回る。耳に見える羽角。脚は羽毛に包まれ、指は前 2 本・後ろ 2 本で鋭い爪。獲物は急降下で掴む。
    - モンハンの近いモンスター = ホロロホルル(夜の梟の鳥竜。宙に浮いて戦い、鱗粉をまいて混乱・眠りにする)。考え方だけ借りる:
      宙に浮いて急降下で掴む・粉をまいて鈍らせる。形・名前・絵は写さない。
    コンセプト(森の神に仮面を捧げた人々の願い「森が私たちを見守ってくれますように」。捧げられた仮面に宿った「見張る」願いが梟になった):
    羽根が木彫りの仮面に置き換わり(翼の覆い羽・胸・羽角)、どの仮面の目も淡く光る。顔は付け替える大きな仮面で、仮面ごとに戦い方が変わる
    (耳 = 音で狩る、目 = 見た者を撃つ、牙 = 暴れる、眠り = 粉で鈍らせる、嘘 = 分身。依頼者の指示 2026-11-20)。
    5 枚とも割れると、顔は空洞の虚ろ(第二形態)。どの仮面を見せるかは Java の描画(client/mob/MaskOwlModel)が骨を隠して決める。
    骨: body > head > mask_ear / mask_eye / mask_fang / mask_sleep / mask_lie / hollow、body > wing_l > wing2_l(右も)、body > tail、body > leg_l > talon_l(右も)。"""
    m = Model()
    (FEATH, FEATH2, BREAST, BAR, WOOD, WOOD2, HOLE, GLOW, TALON, GREEN, GOLD, RED, PURPLE, WHITE, GHOST) = range(15)
    mats = {FEATH: ('fur', (118, 96, 72)), FEATH2: ('fur', (74, 58, 44)), BREAST: ('fur', (196, 176, 140)), BAR: ('fur', (120, 98, 70)),
            WOOD: ('wood', (156, 116, 74)), WOOD2: ('wood', (112, 80, 52)), HOLE: ('flat', (16, 12, 10)), GLOW: ('glow', (255, 196, 90)),
            TALON: ('bone', (52, 44, 40)), GREEN: ('wood', (104, 160, 86)), GOLD: ('metal', (214, 172, 72)), RED: ('wood', (168, 52, 42)),
            PURPLE: ('wood', (120, 84, 164)), WHITE: ('wood', (230, 226, 214)), GHOST: ('glow', (170, 230, 255))}
    # ブラッシュアップ(2026-11-25。依頼者の指示「仮面をしっかりと調べてもっと作り込んで、体型を少しスリムに。文化を混ぜて仮面ごとに変える」)。
    # 仮面の下調べ(2026-11-25 に Web で調査。形・模様の考え方だけを借り、特定の面は写さない):
    # - 耳 = 北米北西海岸の木彫りの面(クワクワカワクゥの変身の面など): フォームライン(太さの変わる黒い線)、卵形(ovoid)の目の枠と U 字、黒・赤・緑、
    #   突き出た目と誇張した口、杉の樹皮の房。紐を引くと左右に開く面がある → 大きく立つ耳の板に U 字を彫る。
    # - 目 = 古代エジプトの葬祭の面: 金の肌(神の肉は金、髪はラピスラズリ)、青と金の縞の頭巾、外へ長く引いた化粧の線の目、額に護りの目(ウジャト)と丸い鋲、つけ髭。
    # - 牙 = バリ島の魔女ランダの面: 飛び出した目に同心の輪、外へ反る牙と上の歯の列、炎の飾りの付いた長い舌、目の上の炎、ほつれた長い髪。白・黒・赤(と金)。
    # - 眠り = 能面: 檜を彫って胡粉(貝の白)を塗る。若い女の面は高い位置のぼかした眉・脇の三筋の髪・お歯黒・ふっくらした頬。翁は「へ」の字の目。
    #   どちらとも取れる中間の表情 → 「へ」の字に閉じた目と、わずかに開いた口。
    # - 嘘 = ヴェネツィアの謝肉祭の面: 白いバウタ(口が無く、角ばった顎が前へ張り出す。黒い三角帽と着ける)、ザンニの長い鼻、道化(アルレッキーノ)の菱。
    #   長い鼻を嘘の印にし、片頬に金の唐草、もう片頬に黒い菱。
    body = m.part(m.root, (0, 10.0, 0), name='body')                   # 宙に浮く(地面 y = 24)
    m.box(body, FEATH, -4.2, -7.0, -3.6, 8.4, 13.0, 7.6)               # 胴(卵の形: 真ん中が膨らみ、上下を細く。前より細身)
    m.box(body, FEATH, -5.0, -4.0, -3.2, 10.0, 6.0, 6.8)
    m.box(body, FEATH, -3.4, -8.0, -2.8, 6.8, 1.0, 6.0)
    m.box(body, FEATH, -3.0, 6.0, -2.6, 6.0, 1.6, 5.4)
    m.box(body, BREAST, -4.0, -3.0, -4.4, 8.0, 5.6, 0.9)               # 胸の膨らみ
    m.box(body, BREAST, -3.5, -5.5, -4.0, 7.0, 11.0, 0.6)              # 胸(明るい羽に横縞)
    for r_, y_ in enumerate((-4.4, -1.9, 0.6, 3.1)):                   # 胸の羽の段(半分ずらして鱗のように重ねる)
        for k in range(3):
            m.box(body, BAR, -3.2 + k * 2.2 + (0.55 if r_ % 2 else -0.55) + 0.55, y_, -4.6, 1.5, 0.6, 0.4)
    for k in range(5):                                                 # 首の襟羽
        m.box(body, BREAST if k % 2 else FEATH, -3.9 + k * 1.6, -7.4, -4.1, 1.4, 1.8 + 0.3 * (k % 2), 0.5)
    for y_ in (-4.0, -1.0, 2.0):                                       # 背の羽の段
        m.box(body, FEATH2, -3.6, y_, 3.7, 7.2, 0.8, 0.5)
    for x_, y_ in ((-2.0, -2.0), (2.0, 1.0), (0.0, 4.0)):              # 胸の小さな仮面(目と口)
        m.box(body, WOOD, x_ - 1.2, y_ - 1.0, -4.9, 2.4, 2.2, 0.6)
        m.box(body, WOOD2, x_ - 1.2, y_ - 1.3, -4.9, 2.4, 0.4, 0.6)
        m.box(body, GLOW, x_ - 0.8, y_ - 0.6, -5.0, 0.6, 0.6, 0.2)
        m.box(body, GLOW, x_ + 0.2, y_ - 0.6, -5.0, 0.6, 0.6, 0.2)
        m.box(body, HOLE, x_ - 0.5, y_ + 0.5, -5.0, 1.0, 0.3, 0.2)
    # 頭: 丸く大きい。羽角は角の付いた仮面の欠片
    head = m.part(body, (0, -7.5, -0.5), name='head')
    m.box(head, FEATH, -5.2, -9.0, -4.3, 10.4, 9.0, 8.6)               # 丸く大きな頭(胴より広い)
    m.box(head, FEATH, -6.0, -7.5, -3.3, 12.0, 6.0, 6.6)               # 頬の膨らみ
    m.box(head, FEATH, -4.2, -10.0, -3.3, 8.4, 1.0, 6.6)
    m.box(head, FEATH2, -3.7, -10.6, -2.3, 7.4, 0.8, 4.6)
    for sx in (-1, 1):
        tuft = m.part(head, (sx * 3.4, -8.6, -1.0), (rad(-15), 0, -sx * rad(25)))
        m.box(tuft, WOOD2, -1.0, -4.5, -1.0, 2.0, 4.5, 2.0)
        m.box(tuft, WOOD, -0.6, -6.0, -0.6, 1.2, 1.6, 1.2)
        m.box(tuft, GLOW, -0.7, -3.4, -1.1, 0.5, 0.5, 0.2)             # 羽角の仮面の目
        m.box(tuft, GLOW, 0.2, -3.4, -1.1, 0.5, 0.5, 0.2)
        m.box(head, BREAST, sx * 5.2 - (0 if sx > 0 else 0.8), -8.2, -4.6, 0.8, 7.4, 0.5)   # 顔盤の縁(明るい羽の輪)
    m.box(head, BREAST, -4.4, -9.4, -4.6, 8.8, 0.8, 0.5)
    m.box(head, HOLE, -4.8, -8.6, -4.5, 9.6, 8.2, 0.3)                  # 顔盤の奥(仮面の下)

    LAPIS, LILAC, BARK = 15, 16, 17
    mats[LAPIS] = ('metal', (44, 74, 168))
    mats[LILAC] = ('wood', (212, 196, 230))
    mats[BARK] = ('cloth', (150, 110, 70))

    def face(name, mat):
        f = m.part(head, (0, -4.5, -5.2), name=name)
        m.box(f, mat, -5.2, -4.4, -1.0, 10.4, 8.8, 1.0)                 # 仮面の板(顔より大きく、前へ張り出す)
        m.box(f, mat, -4.2, -5.4, -0.9, 8.4, 1.0, 1.0)
        m.box(f, mat, -4.2, 4.4, -0.9, 8.4, 1.0, 1.0)
        m.box(f, WOOD2, -5.6, -0.6, -0.6, 11.2, 1.2, 0.8)               # 仮面を留める木の留め具
        return f
    # 耳の仮面(緑。北西海岸の木彫りの面から): 立った大きな耳の板に U 字、卵形の黒い枠に突き出た目、誇張した赤い口、杉の樹皮の房
    f = face('mask_ear', GREEN)
    for sx in (-1, 1):
        ear = m.part(f, (sx * 4.4, -4.6, -0.5), (0, 0, sx * rad(14)))
        m.box(ear, GREEN, -1.6, -5.2, -0.4, 3.2, 5.6, 0.8)
        m.box(ear, HOLE, -1.0, -4.6, -0.6, 2.0, 0.5, 0.3)               # U 字(黒い線)
        m.box(ear, HOLE, -1.0, -4.6, -0.6, 0.5, 3.4, 0.3)
        m.box(ear, HOLE, 0.5, -4.6, -0.6, 0.5, 3.4, 0.3)
        m.box(ear, RED, -0.5, -4.1, -0.65, 1.0, 2.6, 0.3)
        m.box(f, HOLE, sx * 2.3 - 1.7, -2.6, -1.2, 3.4, 2.8, 0.3)       # 卵形の枠
        m.box(f, HOLE, sx * 2.3 - 1.3, -3.0, -1.2, 2.6, 0.4, 0.3)
        m.box(f, WHITE, sx * 2.3 - 1.1, -2.1, -1.5, 2.2, 1.8, 0.4)      # 突き出た目
        m.box(f, GLOW, sx * 2.3 - 0.5, -1.7, -1.7, 1.0, 1.0, 0.3)
        m.box(f, HOLE, sx * 2.4 - 1.8, -3.9, -1.2, 3.6, 0.6, 0.3)       # 太い眉
        m.box(f, RED, sx * 3.7 - 0.8, 0.9, -1.2, 1.6, 0.5, 0.3)         # 頬の U 字(赤)
        m.box(f, RED, sx * 3.7 - 0.8, 0.9, -1.2, 0.5, 1.5, 0.3)
        m.box(f, RED, sx * 3.7 + 0.3, 0.9, -1.2, 0.5, 1.5, 0.3)
    m.box(f, GREEN, -0.8, -1.6, -1.8, 1.6, 2.8, 0.8)                    # 鼻(くちばしのように盛り上がる)
    m.box(f, HOLE, -0.9, 1.0, -1.9, 1.8, 0.4, 0.4)
    m.box(f, RED, -3.0, 2.4, -1.3, 6.0, 1.7, 0.4)                       # 誇張した口(赤い唇に歯)
    m.box(f, HOLE, -2.5, 2.8, -1.45, 5.0, 0.9, 0.3)
    for x_ in (-2.2, -1.0, 0.2, 1.4):
        m.box(f, WHITE, x_, 2.8, -1.55, 0.8, 0.5, 0.3)
    for k in range(7):                                                  # 杉の樹皮の房
        m.box(f, BARK, -4.9 + k * 1.45, 5.4, -0.7, 1.0, 2.0 + (k % 3) * 0.8, 0.5)
    # 目の仮面(金。エジプトの葬祭の面から): 青と金の縞の頭巾、化粧の線を引いた目、額の護りの目と鋲、つけ髭。縞の上にも小さな目
    f = face('mask_eye', GOLD)
    m.box(f, LAPIS, -6.2, -6.2, -0.7, 12.4, 1.8, 0.9)
    m.box(f, GOLD, -6.2, -4.5, -0.75, 12.4, 0.3, 0.9)
    for sx in (-1, 1):
        for k in range(5):
            m.box(f, LAPIS if k % 2 == 0 else GOLD, sx * 5.2 - (0 if sx > 0 else 1.6), -4.2 + k * 1.9, -0.8, 1.6, 1.9, 0.9)   # 脇の垂れ(縞)
        m.box(f, LAPIS, sx * 4.4 - (0 if sx > 0 else 2.2), 5.3, -0.8, 2.2, 2.2, 0.9)
        m.box(f, GOLD, sx * 4.4 - (0 if sx > 0 else 2.2), 6.3, -0.85, 2.2, 0.4, 0.9)
        m.box(f, HOLE, sx * 2.0 - 1.5, -1.9, -1.2, 3.0, 1.8, 0.3)       # 目(黒い縁取り)
        m.box(f, WHITE, sx * 2.0 - 1.1, -1.6, -1.3, 2.2, 1.2, 0.3)
        m.box(f, GLOW, sx * 2.0 - 0.5, -1.5, -1.4, 1.0, 1.0, 0.2)
        m.box(f, HOLE, sx * 3.3 - (0 if sx > 0 else 2.0), -1.3, -1.2, 2.0, 0.5, 0.3)   # 外へ引いた化粧の線
        m.box(f, LAPIS, sx * 2.1 - 1.7, -2.8, -1.2, 3.4, 0.5, 0.3)      # 眉(青)
    m.box(f, HOLE, -1.3, -4.5, -1.2, 2.6, 1.2, 0.3)                     # 額の護りの目
    m.box(f, GLOW, -0.6, -4.3, -1.3, 1.2, 0.8, 0.2)
    m.box(f, HOLE, -0.3, -3.3, -1.2, 0.5, 0.9, 0.3)
    m.box(f, HOLE, 0.5, -3.3, -1.2, 1.2, 0.4, 0.3)
    for x_ in (-3.8, -2.7, 2.0, 3.1):
        m.box(f, LAPIS, x_, -4.2, -1.2, 0.7, 0.7, 0.3)                  # 丸い鋲
    m.box(f, GOLD, -0.5, -1.0, -1.5, 1.0, 2.8, 0.5)                     # 鼻筋
    m.box(f, HOLE, -1.1, 2.7, -1.2, 2.2, 0.4, 0.3)                      # 閉じた口
    for k in range(3):
        m.box(f, LAPIS if k % 2 == 0 else GOLD, -0.8, 5.4 + k * 1.0, -1.0 - k * 0.3, 1.6, 1.0, 1.0)   # つけ髭(先が前へ反る)
    for x_, y_ in ((-6.1, -3.0), (5.5, -3.0), (-6.1, 0.8), (5.5, 0.8), (-6.1, 4.6), (5.5, 4.6), (-2.2, -5.7), (1.6, -5.7)):
        m.box(f, GLOW, x_, y_, -1.0, 0.6, 0.6, 0.2)                     # 縞の上の小さな目
    # 牙の仮面(赤。バリのランダの面から): 金の冠、同心の輪の飛び出した目、開いた鼻、歯の列と外へ反る牙、炎の飾りの長い舌、ほつれた髪
    f = face('mask_fang', RED)
    for k in range(5):
        hgt = 1.2 if k % 2 == 0 else 0.3
        m.box(f, GOLD, -5.0 + k * 2.1, -6.4 - hgt, -0.9, 1.8, 1.4 + hgt, 0.9)
    for sx in (-1, 1):
        m.box(f, WHITE, sx * 2.2 - 1.5, -2.8, -1.9, 3.0, 2.6, 0.9)      # 飛び出した目
        m.box(f, GOLD, sx * 2.2 - 1.0, -2.3, -2.1, 2.0, 1.6, 0.3)
        m.box(f, HOLE, sx * 2.2 - 0.5, -1.95, -2.25, 1.0, 0.9, 0.3)
        m.box(f, GLOW, sx * 2.2 - 0.25, -1.75, -2.35, 0.5, 0.5, 0.2)
        br = m.part(f, (sx * 2.4, -3.6, -1.3), (0, 0, sx * rad(-22)))
        m.box(br, HOLE, -1.8, -0.5, 0, 3.6, 1.0, 0.5)                   # 吊り上がった太い眉
        m.box(br, GOLD, -1.4 if sx > 0 else 0.6, -1.3, 0, 0.8, 0.8, 0.4)   # 目の上の炎
        tk = m.part(f, (sx * 3.4, 3.6, -1.5), (0, 0, sx * rad(-16)))
        m.box(tk, WHITE, -0.5, -4.2, -0.3, 1.0, 4.4, 0.8)               # 下顎から上へ反る牙
        tk2 = m.part(f, (sx * 2.5, 1.8, -1.5), (0, 0, sx * rad(12)))
        m.box(tk2, WHITE, -0.4, 0, -0.3, 0.8, 2.8, 0.7)                 # 上顎から下へ伸びる牙
        for k in range(3):
            m.box(f, FEATH2, sx * (5.3 + k * 0.5) - (0 if sx > 0 else 0.9), -3.0 + k, -0.4, 0.9, 7.6 - k * 1.2, 0.6)   # ほつれた髪
    m.box(f, RED, -1.2, -0.4, -1.8, 2.4, 1.6, 0.8)                      # 開いた鼻
    m.box(f, HOLE, -0.9, 0.6, -1.9, 0.6, 0.5, 0.3)
    m.box(f, HOLE, 0.3, 0.6, -1.9, 0.6, 0.5, 0.3)
    m.box(f, HOLE, -3.4, 1.6, -1.3, 6.8, 2.6, 0.4)                      # 大きな口
    for x_ in (-2.0, -0.9, 0.2, 1.3):
        m.box(f, WHITE, x_, 1.6, -1.5, 0.8, 1.0, 0.4)                   # 上の歯の列
    m.box(f, RED, -1.1, 3.2, -1.7, 2.2, 5.8, 0.5)                       # 長い舌
    for k in range(3):
        m.box(f, GOLD, -0.7 + 0.2 * k, 4.4 + k * 1.5, -1.85, 1.4 - 0.4 * k, 0.5, 0.3)   # 舌の炎の飾り
    # 眠りの仮面(紫。能面から): 胡粉の白い面にふっくらした頬、高い眉、脇の三筋の髪、「へ」の字に閉じた目、わずかに開いた口とお歯黒、額の三日月
    f = face('mask_sleep', PURPLE)
    m.box(f, LILAC, -4.2, -4.6, -1.3, 8.4, 9.4, 0.4)
    for sx in (-1, 1):
        m.box(f, LILAC, sx * 2.5 - 1.4, 0.3, -1.6, 2.8, 2.4, 0.4)       # 頬
        m.box(f, HOLE, sx * 2.5 - 2.0, -5.4, -1.4, 4.0, 1.0, 0.4)       # 分けた髪
        for k in range(3):
            m.box(f, HOLE, sx * (3.5 + k * 0.45) - 0.15, -4.4, -1.45, 0.3, 4.6 + k * 0.8, 0.3)   # 脇の三筋
        m.box(f, PURPLE, sx * 2.0 - 0.9, -3.7, -1.45, 1.8, 0.7, 0.3)    # 高い眉
        m.box(f, HOLE, sx * 2.0 - 1.1, -1.3, -1.45, 2.2, 0.4, 0.3)      # 「へ」の字の目(真ん中が上、両端が下がる)
        m.box(f, HOLE, sx * 2.0 - 1.6, -0.9, -1.45, 0.6, 0.4, 0.3)
        m.box(f, HOLE, sx * 2.0 + 1.0, -0.9, -1.45, 0.6, 0.4, 0.3)
    m.box(f, LILAC, -0.5, -0.6, -1.8, 1.0, 2.2, 0.4)                    # 低い鼻筋
    m.box(f, RED, -1.3, 2.6, -1.5, 2.6, 0.4, 0.3)                       # 唇
    m.box(f, HOLE, -0.9, 3.0, -1.5, 1.8, 0.4, 0.3)                      # お歯黒
    m.box(f, RED, -1.0, 3.4, -1.5, 2.0, 0.4, 0.3)
    m.box(f, GLOW, -0.9, -2.6, -1.5, 1.8, 0.5, 0.2)                     # 額の三日月
    m.box(f, GLOW, -1.3, -3.0, -1.5, 0.5, 0.6, 0.2)
    m.box(f, GLOW, 0.8, -3.0, -1.5, 0.5, 0.6, 0.2)
    # 嘘の仮面(白。ヴェネツィアの謝肉祭の面から): 黒い三角帽、張り出した眉、口が無く前へ突き出す角ばった顎、長い鼻、片目は笑い片目は泣く、金の唐草と黒い菱
    f = face('mask_lie', WHITE)
    m.box(f, HOLE, -6.0, -6.8, -1.8, 12.0, 1.4, 2.6)                    # 三角帽のつば
    m.box(f, HOLE, -4.0, -8.0, -1.0, 8.0, 1.4, 1.6)
    m.box(f, GOLD, -6.0, -5.5, -1.9, 12.0, 0.3, 0.3)
    m.box(f, WHITE, -4.6, -3.3, -1.6, 9.2, 0.9, 0.7)                    # 張り出した眉
    m.box(f, WHITE, -3.4, 1.6, -2.6, 6.8, 3.8, 1.8)                     # 口の無い、前へ突き出す顎
    m.box(f, WHITE, -2.6, 4.6, -3.2, 5.2, 1.0, 1.4)
    m.box(f, WHITE, -0.7, -1.7, -5.6, 1.4, 1.6, 4.8)                    # 長い鼻(嘘の印)
    m.box(f, WHITE, -0.5, -2.3, -7.0, 1.0, 1.2, 1.6)
    m.box(f, HOLE, -3.4, -1.6, -1.2, 2.4, 0.6, 0.3)                     # 笑う目(弧)
    m.box(f, HOLE, -3.6, -1.2, -1.2, 0.6, 0.6, 0.3)
    m.box(f, HOLE, -1.4, -1.2, -1.2, 0.6, 0.6, 0.3)
    m.box(f, GHOST, -2.5, -1.1, -1.3, 0.6, 0.6, 0.2)
    m.box(f, HOLE, 1.1, -2.0, -1.2, 2.4, 0.7, 0.3)                      # 泣く目
    m.box(f, GHOST, 1.9, -1.3, -1.3, 0.6, 2.4, 0.2)                     # 涙
    for x_, y_, w_ in ((-4.6, 0.0, 1.8), (-4.2, 0.6, 1.0), (-4.8, -0.6, 0.8)):
        m.box(f, GOLD, x_, y_, -1.2, w_, 0.3, 0.3)                      # 金の唐草
    for x_, y_ in ((3.6, 0.2), (4.4, -0.7), (4.4, 1.1)):
        m.box(f, HOLE, x_, y_, -1.2, 0.8, 0.8, 0.3)                     # 黒い菱(道化の柄)
    # 虚ろの顔(第二形態): 顔盤そのものが空洞になり、奥に小さな光が 2 つ浮く
    hol = m.part(head, (0, -4.5, -4.2), name='hollow')
    m.box(hol, HOLE, -4.4, -3.8, -0.4, 8.8, 7.6, 0.5)
    m.box(hol, FEATH2, -5.0, -4.6, -0.8, 10.0, 0.8, 0.8)
    m.box(hol, FEATH2, -5.0, 3.8, -0.8, 10.0, 0.8, 0.8)
    m.box(hol, FEATH2, -5.0, -4.6, -0.8, 0.8, 9.2, 0.8)
    m.box(hol, FEATH2, 4.2, -4.6, -0.8, 0.8, 9.2, 0.8)
    for sx in (-1, 1):
        m.box(hol, GHOST, sx * 1.9 - 0.7, -1.4, -0.7, 1.4, 1.4, 0.3)
    # 翼: 覆い羽が仮面の列。風切り羽は先の節に
    for sd, sx in (('l', 1), ('r', -1)):
        w1 = m.part(body, (sx * 4.2, -5.0, 0.0), name='wing_' + sd)
        x0 = 0 if sx > 0 else -8.0
        m.box(w1, FEATH, x0, -1.0, -2.5, 8.0, 2.0, 6.0)
        m.box(w1, FEATH2, x0, 0.0, 3.5, 8.0, 1.0, 5.0)                   # 後ろの羽(幅広い)
        for k in range(3):                                              # 覆い羽の仮面
            cx = sx * (1.4 + k * 2.4)
            m.box(w1, WOOD if k % 2 == 0 else WOOD2, cx - 1.1, -1.4, -1.6, 2.2, 0.6, 2.4)
            m.box(w1, GLOW, cx - 0.7, -1.5, -1.2, 0.5, 0.2, 0.5)
            m.box(w1, GLOW, cx + 0.2, -1.5, -1.2, 0.5, 0.2, 0.5)
        w2 = m.part(w1, (sx * 8.0, 0, 0), name='wing2_' + sd)
        x1 = 0 if sx > 0 else -10.0
        m.box(w2, FEATH, x1, -0.8, -2.0, 10.0, 1.6, 5.0)
        for k in range(5):                                              # 風切り羽(後ろへ長く、先ほど外へ。縞)
            fx = sx * (1.0 + k * 2.0)
            m.box(w2, FEATH2 if k % 2 else FEATH, fx - 0.9, -0.5, 2.5, 1.8, 1.0, 6.5 + k * 0.9)
            m.box(w2, BAR, fx - 0.9, -0.6, 5.0 + k * 0.4, 1.8, 0.2, 0.8)
        m.box(w2, FEATH2, sx * 10.0 - (0 if sx > 0 else 2.0), -0.5, -1.5, 2.0, 1.0, 6.0)   # 翼の先
        for k in range(2):
            cx = sx * (2.0 + k * 3.6)
            m.box(w2, WOOD, cx - 1.0, -1.2, -1.2, 2.0, 0.5, 2.2)
            m.box(w2, GLOW, cx - 0.6, -1.3, -0.8, 0.4, 0.2, 0.4)
            m.box(w2, GLOW, cx + 0.2, -1.3, -0.8, 0.4, 0.2, 0.4)
    tail = m.part(body, (0, 4.5, 3.8), (rad(30), 0, 0), name='tail')
    for k, tx in enumerate((-2.2, 0.0, 2.2)):                          # 尾羽 3 枚(真ん中が長い。縞)
        ln = 7.6 if k == 1 else 6.4
        m.box(tail, FEATH2 if k == 1 else FEATH, tx - 1.0, 0, -0.6 + 0.2 * abs(k - 1), 2.0, ln, 1.0)
        m.box(tail, BAR, tx - 0.9, 2.0, 0.45, 1.8, 0.6, 0.3)
        m.box(tail, BAR, tx - 0.9, 4.4, 0.45, 1.8, 0.6, 0.3)
    for sd, sx in (('l', 1), ('r', -1)):
        lg = m.part(body, (sx * 1.9, 6.0, -0.5), name='leg_' + sd)
        m.box(lg, BREAST, -1.4, 0, -1.4, 2.8, 4.0, 2.8)                 # 羽毛に包まれた脚
        tl = m.part(lg, (0, 4.0, 0), name='talon_' + sd)
        m.box(tl, TALON, -1.6, 0, -2.6, 1.0, 1.0, 3.0)                  # 前の指 2 本・後ろの指
        m.box(tl, TALON, 0.6, 0, -2.6, 1.0, 1.0, 3.0)
        m.box(tl, TALON, -0.5, 0, 0.4, 1.0, 1.0, 2.0)
        m.box(tl, TALON, -1.6, 1.0, -3.4, 1.0, 1.4, 1.0)                # 爪の先
        m.box(tl, TALON, 0.6, 1.0, -3.4, 1.0, 1.4, 1.0)
    decals = []
    return m, mats, 24.0, decals


def mask_owl_anims():
    """仮面の大梟の動き(宙に浮く)。ゆっくり羽ばたいて上下に漂い、首を傾げる。進む時は前へ傾いて羽ばたきが速くなる。
    技: 爪(talon)・翼の払い(wing)・急降下の掴み(grab)・音の無い滑空(glide)・仮面の雨(rain)・ホーと鳴く輪(hoot)・
    目の光線(目の仮面 beam)・鱗粉の輪(眠りの仮面 powder)・連続の爪(牙の仮面 claws)・急降下(牙の仮面 dive)・
    仮面の付け替え(swap)・咆哮(roar)。見失った時の首回し(search。繰り返し)。"""
    mob = 'mask_owl'

    def flap(pose, t, rate=1.6, amp=1.0):
        a = S(t, rate)
        pose.r('wing_l', z=(-10 + 35 * a) * amp).r('wing_r', z=(10 - 35 * a) * amp)
        pose.r('wing2_l', z=(-5 + 20 * S(t, rate, ph=0.12)) * amp).r('wing2_r', z=(5 - 20 * S(t, rate, ph=0.12)) * amp)
        pose.r('tail', x=4 * S(t, rate, ph=0.3))
        return pose

    def idle(t):
        # 息遣いと梟らしい首(2026-11-25。依頼者の指示「生物としての息遣い」): 3.2 秒の呼吸で胸がわずかに起きる。首はゆっくり振るだけでなく、
        # 梟のように「かくっ」と傾げて止め、すっと戻す(2 回。左右で深さを変える)。途中で 1 度、素早く横を見る。出だし(t = 0)の姿は前と同じ(技の動きの基準)。
        def snap(t0, t1, hold0, hold1):
            if t <= t0 or t >= hold1 + (t1 - hold1): return 0.0
            if t < hold0: return ((t - t0) / (hold0 - t0)) ** 0.5
            if t < hold1: return 1.0
            return 1.0 - ((t - hold1) / (t1 - hold1)) ** 2
        tilt = 18 * snap(2.0, 4.2, 2.15, 3.6) - 12 * snap(6.4, 8.0, 6.55, 7.5)
        glance = 34 * snap(4.8, 5.9, 4.92, 5.5)
        pose = Pose().p('body', y=1.0 * S(t, 1.6)).r('body', x=1.4 * S(t, 3.2)).r('head', z=6 * S(t, 6.4) + tilt, y=10 * S(t, 9.6) + glance, x=-1.4 * S(t, 3.2))
        pose.r('leg_l', x=6 * S(t, 1.6)).r('leg_r', x=6 * S(t, 1.6, ph=0.1))
        return flap(pose, t)

    FL, FS = 0.8, 40.0
    def walk(t):
        pose = Pose().p('body', y=0.8 * S(t, FL)).r('body', x=20).r('head', x=-18)
        pose.r('leg_l', x=30).r('leg_r', x=30)
        return flap(pose, t, rate=FL, amp=1.2)

    def search(t):  # 見失って首を大きく回す(左右 120 度)
        pose = Pose().p('body', y=0.6 * S(t, 1.6)).r('head', y=120 * math.sin(2 * math.pi * t / 3.2))
        return flap(pose, t, rate=1.6, amp=0.8)

    rest = idle(0.0)
    a = {'idle': sample(9.6, idle), 'walk': sample(FL, walk, step=FL / 24), 'search': sample(3.2, search)}
    a['talon'] = keyed(mob, 'talon', rest, P(body=(-20, 0, 0), body_p=(0, -1.5, 1.5), leg_l=(-30, 0, 0), leg_r=(-30, 0, 0), wing_l=(0, 0, 30), wing_r=(0, 0, -30)),
                       P(body=(25, 0, 0), body_p=(0, 1.0, -3.0), leg_l=(-80, 0, 0), leg_r=(-70, 0, 0), talon_l=(-30, 0, 0), talon_r=(-30, 0, 0)), hit=0.3)
    a['wing'] = keyed(mob, 'wing', rest, P(body=(0, 40, 0), wing_r=(0, -30, 10), wing_l=(0, 0, 20)),
                      P(body=(0, -50, 0), wing_r=(0, 40, -20), wing2_r=(0, 20, 0), wing_l=(0, 0, -10)), hit=0.3)
    a['grab'] = keyed(mob, 'grab', rest, P(body=(-25, 0, 0), body_p=(0, -4.0, 2.0), wing_l=(0, 0, 45), wing_r=(0, 0, -45), leg_l=(-20, 0, 0), leg_r=(-20, 0, 0)),
                      P(body=(30, 0, 0), body_p=(0, 2.0, -3.0), wing_l=(0, 0, -20), wing_r=(0, 0, 20), leg_l=(-90, 0, 0), leg_r=(-90, 0, 0), talon_l=(-40, 0, 0), talon_r=(-40, 0, 0)), hit=0.25)
    a['glide'] = keyed(mob, 'glide', rest, P(body=(-15, 0, 0), body_p=(0, -2.0, 1.0), wing_l=(0, 0, 40), wing_r=(0, 0, -40)),
                       P(body=(20, 0, 0), wing_l=(0, 0, 2), wing_r=(0, 0, -2), wing2_l=(0, 0, 0), wing2_r=(0, 0, 0), leg_l=(40, 0, 0), leg_r=(40, 0, 0)), hit=0.2)
    a['rain'] = keyed(mob, 'rain', rest, P(body_p=(0, -3.0, 0), wing_l=(0, 0, 60), wing_r=(0, 0, -60), head=(-20, 0, 0)),
                      P(body_p=(0, -3.0, 0), wing_l=(0, 0, -30), wing_r=(0, 0, 30), wing2_l=(0, 0, -20), wing2_r=(0, 0, 20)), hit=0.2,
                      shake=lambda t: P(wing_l=(0, 0, 15 * S(t, 0.3)), wing_r=(0, 0, -15 * S(t, 0.3))))
    a['hoot'] = keyed(mob, 'hoot', rest, P(head=(15, 0, 0), body=(8, 0, 0)), P(head=(-25, 0, 0), body=(-10, 0, 0), wing_l=(0, 0, 25), wing_r=(0, 0, -25)), hit=0.2,
                      shake=lambda t: P(head=(0, 0, 3 * S(t, 0.15))))
    a['beam'] = keyed(mob, 'beam', rest, P(head=(10, 0, 0), body=(-6, 0, 0), wing_l=(0, 0, 30), wing_r=(0, 0, -30)), P(head=(-5, 0, 0), body=(8, 0, 0)), hit=0.15,
                      shake=lambda t: P(head=(0, 2 * S(t, 0.2), 0)))
    a['powder'] = keyed(mob, 'powder', rest, P(body_p=(0, -2.0, 0), wing_l=(0, 0, 55), wing_r=(0, 0, -55)), P(body_p=(0, -1.0, 0), wing_l=(0, 0, -35), wing_r=(0, 0, 35)), hit=0.2,
                        shake=lambda t: P(wing_l=(0, 0, 25 * S(t, 0.25)), wing_r=(0, 0, -25 * S(t, 0.25))))
    a['claws'] = keyed(mob, 'claws', rest, P(body=(-15, 0, 0), leg_l=(-40, 0, 0), leg_r=(-10, 0, 0)), P(body=(20, 0, 0), leg_l=(-90, 0, 0), leg_r=(-90, 0, 0)), hit=0.2,
                       shake=lambda t: P(leg_l=(-30 * abs(S(t, 0.3)), 0, 0), leg_r=(-30 * abs(S(t, 0.3, ph=0.5)), 0, 0)))
    a['dive'] = keyed(mob, 'dive', rest, P(body=(-30, 0, 0), body_p=(0, -6.0, 3.0), wing_l=(0, 0, 70), wing_r=(0, 0, -70)),
                      P(body=(45, 0, 0), body_p=(0, 2.0, -4.0), wing_l=(0, -30, 10), wing_r=(0, 30, -10), leg_l=(-80, 0, 0), leg_r=(-80, 0, 0)), hit=0.25)
    a['swap'] = keyed(mob, 'swap', rest, P(wing_l=(0, -60, -30), wing_r=(0, 60, 30), wing2_l=(0, -60, 0), wing2_r=(0, 60, 0), head=(15, 0, 0)),
                      P(wing_l=(0, 0, 30), wing_r=(0, 0, -30), head=(-15, 0, 0)), hit=0.6)
    a['roar'] = keyed(mob, 'roar', rest, P(head=(15, 0, 0)), P(head=(-30, 0, 0), body=(-12, 0, 0), wing_l=(0, 0, 60), wing_r=(0, 0, -60)), hit=0.25,
                      shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12))))

    def hold(pose, k):
        pose.p('body', y=1.2 * k).r('body', x=-8 * k)

    def collapse(pose, k, dead):
        c = sm(k)
        pose.p('body', y=11.0 * c).r('body', x=20 * c, z=10 * c)
        pose.r('wing_l', z=-30 * c).r('wing_r', z=30 * c).r('wing2_l', z=-20 * c).r('wing2_r', z=20 * c).r('head', x=30 * c, z=15 * dead)
        return pose

    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', FL, FS, 0.0)], {}, {}


MOVES['mask_owl'] = {'talon': (16, 4, 14), 'wing': (16, 5, 16), 'grab': (22, 8, 22), 'glide': (22, 14, 18), 'rain': (20, 24, 16), 'hoot': (18, 6, 14),
                     'beam': (18, 10, 14), 'powder': (20, 8, 16), 'claws': (10, 12, 12), 'dive': (16, 8, 20), 'swap': (14, 6, 10), 'roar': (0, 30, 10)}
BOSS_SCALE['mask_owl'] = OWL_K * BOSS_GROW
MOBS['mask_owl'] = ((lambda: scale_model(mask_owl_base(), OWL_K * BOSS_GROW)), (lambda: scale_anims(mask_owl_anims(), OWL_K * BOSS_GROW)), 'grab')
BOUNDS['mask_owl'] = (12, 10)


# ================================================================== リーフェ平原の夜の主「星降りの大角羊」(依頼者の指示 2026-11-20)
RAM_K = 2.2            # 角鹿の骨 × 2.2(さらにボスの 1.5)


def ram_base():
    """星降りの大角羊(リーフェ平原・東の牧場の夜の主。Lv8)。元の大きさ(RAM_K 倍、さらにボスの 1.5 倍)。
    調べた事(2026-11 に Web で調査):
    - モチーフの実物 = オオツノヒツジ(ビッグホーン)の雄。体はずんぐりと厚く、脚は短めで太い。角は頭の横から後ろ・下・前へ巻いて一周近くする。
      雄どうしは後ろ脚で立ち上がり、体ごと落ちる勢いで角をぶつけ合う(音が遠くまで響く)。危ない時は後ろ脚で蹴る。
    - モンハンの近いモンスター = ディアブロス(角を前に下げた突進。突進で岩に角が刺さると動けなくなる)と、
      バゼルギウス(空から落とした物が少し後に爆ぜる)。考え方だけ借りる: 突進は星の水晶に当たると角が刺さって大きな隙(ダウン)、
      踏み鳴らしで落とした星は水晶になって地面に残り、放っておくと弾ける。形・名前・絵は写さない。
    コンセプト(平原の羊飼いの願い「迷った羊が星を目印に帰れるように」): 羊の毛が夜空に置き換わり、毛の中で星が瞬き、背に星座の線が光る。
    巻いた角は星の水晶で、巻きの真ん中に小さな星が宿る。目は星の光。
    骨: 角鹿(Quad)と同じ + 角は antler_l / antler_r の鎖(巻き)。動きは角鹿の歩き・突き上げ(toss)・突進(charge)と、keyed の技。"""
    m, mats, hy, decals = deer()
    decals = [d for d in decals if d[0] != 7]                          # 角鹿の角の苔(角を作り替えるので外す)
    B = _bones(m)
    for sd in ('l', 'r'):
        B['antler_' + sd].cubes = []
        B['antler_' + sd].children = []
    FUR, PALE, DARK, HOOF = 0, 1, 2, 3
    WOOL, WOOL2, STAR, STAR2, HORN, HORN_DK, LINE = 20, 21, 22, 23, 24, 25, 26
    mats.update({FUR: ('fur', (70, 72, 108)), PALE: ('fur', (150, 150, 184)), DARK: ('fur', (42, 42, 72)), HOOF: ('bone', (40, 36, 48)),
                 WOOL: ('fur', (36, 42, 92)), WOOL2: ('fur', (26, 30, 70)), STAR: ('glow', (255, 244, 196)), STAR2: ('glow', (176, 204, 255)),
                 HORN: ('crystal', (154, 172, 255)), HORN_DK: ('crystal', (98, 106, 214)), LINE: ('glow', (150, 186, 255))})
    ch, lo, nk, hd = B['chest'], B['loin'], B['neck'], B['head']
    # 夜空の毛(体を厚く包む。肩と尻が盛り上がる)
    m.box(ch, WOOL, -4.2, -5.6, -9.6, 8.4, 10.0, 11.0)
    m.box(ch, WOOL2, -3.6, -6.6, -8.6, 7.2, 1.2, 9.0)
    m.box(lo, WOOL, -4.0, -5.0, 0.4, 8.0, 9.0, 10.0)
    m.box(lo, WOOL2, -3.4, -6.0, 1.4, 6.8, 1.2, 8.0)
    m.box(nk, WOOL, -2.4, -2.4, -6.0, 4.8, 4.8, 6.6)                    # 首の毛
    for sd in ('l', 'r'):                                              # 腿の毛と、太い脚(野生の羊は脚が太く短め)
        m.box(B['thigh_h' + sd], WOOL2, -1.9, -1.2, -2.4, 3.8, 5.0, 4.8)
        m.box(B['arm_f' + sd], WOOL2, -1.4, -0.6, -1.4, 2.8, 3.4, 2.8)
        m.box(B['forearm_f' + sd], FUR, -0.8, -0.2, -0.8, 1.6, 6.6, 1.6)
        m.box(B['pastern_f' + sd], PALE, -0.8, -0.2, -0.8, 1.6, 3.6, 1.6)
        m.box(B['shin_h' + sd], FUR, -1.2, -0.2, -1.2, 2.4, 6.6, 2.4)
        m.box(B['hock_h' + sd], PALE, -0.8, -0.3, -0.8, 1.6, 5.6, 1.6)
        for pw in ('paw_f', 'paw_h'):
            m.box(B[pw + sd], HOOF, -0.9, -0.4, -1.8, 1.8, 1.2, 2.4)
    # 毛の房(四角い輪郭を崩す。肩の上は盛り上がる)
    for (part, x, y, z, w_) in ((ch, 0.0, -7.6, -6.5, 5.0), (ch, -3.6, -4.0, -9.8, 3.0), (ch, 3.6, -4.0, -9.8, 3.0), (ch, 0.0, 3.8, -8.0, 4.0),
                                (ch, -4.6, 0.0, -5.0, 2.4), (ch, 4.6, 0.0, -5.0, 2.4), (lo, -4.4, -1.0, 6.0, 2.4), (lo, 4.4, -1.0, 6.0, 2.4),
                                (lo, 0.0, -6.6, 6.5, 4.0), (lo, 0.0, -2.0, 10.0, 3.6)):
        m.box(part, WOOL2, x - w_ / 2, y - w_ / 2, z - w_ / 2, w_, w_, w_)
    m.box(nk, WOOL2, -2.8, 0.6, -5.4, 5.6, 3.2, 5.0)                    # 喉の下の垂れた毛
    m.box(hd, PALE, -1.6, -1.1, -7.7, 3.2, 3.2, 3.4)                    # 白い鼻面
    # 毛の中で瞬く星と、背の星座の線
    for (part, x, y, z) in ((ch, -2.0, -6.7, -7.0), (ch, 1.5, -6.7, -4.0), (ch, -0.5, -6.7, -1.5), (lo, 1.8, -6.1, 3.0), (lo, -1.6, -6.1, 6.0),
                            (lo, 0.4, -6.1, 8.4), (ch, -4.3, -3.0, -6.0), (ch, 4.3, -1.0, -3.0), (lo, -4.1, -2.0, 5.0), (lo, 4.1, -3.4, 7.0),
                            (ch, -4.3, 1.5, -2.0), (ch, 4.3, 2.5, -7.5), (lo, -4.1, 2.5, 2.5), (lo, 4.1, 1.0, 3.5), (ch, -4.3, -4.5, -1.5), (lo, 4.1, -4.0, 1.5)):
        decals.append((STAR, part, x - 0.5, y, z - 0.5, 1.0, 0.4 if abs(x) < 4 else 1.0, 1.0) if abs(x) < 4 else (STAR, part, x, y - 0.5, z - 0.5, 0.4, 1.0, 1.0))
    for (part, x0, z0, x1, z1) in ((ch, -2.0, -7.0, 1.5, -4.0), (ch, 1.5, -4.0, -0.5, -1.5), (lo, 1.8, 3.0, -1.6, 6.0), (lo, -1.6, 6.0, 0.4, 8.4)):
        xs, zs = sorted((x0, x1)), sorted((z0, z1))
        decals.append((LINE, part, xs[0], -6.75 if part is ch else -6.15, zs[0], max(0.4, xs[1] - xs[0]), 0.2, 0.4))
        decals.append((LINE, part, xs[1] - 0.4, -6.75 if part is ch else -6.15, zs[0], 0.4, 0.2, max(0.4, zs[1] - zs[0])))
    # 巻いた星の水晶の角(頭の横から後ろ・下・前へ一周近く巻く。巻きの真ん中に星)
    for sx, sd in ((1, 'l'), (-1, 'r')):
        # 大きく太い角(依頼者の指示 2026-11-20: もっと大きく)。根元は頭より太く、一周して先は頬の前へ出る
        seg = m.part(hd, (sx * 2.2, -2.4, -0.8), (rad(-70), 0, -sx * rad(26)), name='antler_' + sd)
        w = 4.2
        for i in range(9):
            m.box(seg, HORN if i % 2 == 0 else HORN_DK, -w / 2, -3.6, -w / 2, w, 3.6, w)
            m.box(seg, STAR2 if i in (2, 5, 7) else HORN_DK, -w / 2 - 0.2, -2.2, -w / 2 - 0.3, w + 0.4, 1.0, 1.0)   # 節の畝
            seg = m.part(seg, (0, -3.6, 0), (rad(-37), 0, -sx * rad(5)))
            w *= 0.9
        m.box(seg, STAR2, -w / 2, -2.2, -w / 2, w, 2.2, w)
        core = m.part(hd, (sx * 5.0, -2.2, 2.4))
        m.box(core, STAR, -1.4, -1.4, -1.4, 2.8, 2.8, 2.8)                # 巻きの真ん中の星
    decals += [(STAR, hd, -2.2, -1.2, -3.5, 0.4, 1, 1), (STAR, hd, 1.8, -1.2, -3.5, 0.4, 1, 1)]   # 星の目
    # ブラッシュアップ(2026-11-25。依頼者の指示「レイドボスの見た目強化」。骨は足さない)
    # - 背を食い破って生える星の水晶(肩が一番高く、尻へ向けて低くなる。後ろへ傾き、長さも太さも揃えない)。遠目にも分かる大きさ
    # - 脇腹を斜めに渡る天の川(淡い紫の帯と、帯に沿った小さな星)
    # - 胸の前に垂れる毛の房、顎の髭、蹄の上の毛と蹄の星の縁、尾の先の星(ほうき星)
    NEB, NEB2 = 27, 28
    mats.update({NEB: ('fur', (74, 60, 146)), NEB2: ('fur', (104, 92, 184))})
    for (part, x, z, h, w_, back, side) in ((ch, 0.0, -6.4, 11.0, 2.6, 14, 0), (ch, -1.8, -4.4, 6.0, 1.9, 24, -16), (ch, 1.6, -2.6, 14.0, 3.0, 20, 10), (ch, -0.8, -0.4, 8.0, 2.2, 30, -8),
                                           (lo, 0.9, 2.6, 9.5, 2.5, 28, 12), (lo, -1.3, 5.0, 5.5, 1.8, 36, -18), (lo, 0.3, 7.6, 6.5, 1.9, 42, 6)):
        top = -7.4 if part is ch else -6.6
        sp = m.part(part, (x, top + 0.8, z), (rad(-back), 0, rad(side)))      # 後ろ(尾の方)へ傾く
        m.box(sp, HORN_DK, -w_ / 2, -h * 0.55, -w_ / 2, w_, h * 0.55, w_)          # 根元(濃い)
        m.box(sp, HORN, -w_ * 0.4, -h * 0.9, -w_ * 0.4, w_ * 0.8, h * 0.4, w_ * 0.8)
        m.box(sp, STAR2, -w_ * 0.25, -h, -w_ * 0.25, w_ * 0.5, h * 0.14, w_ * 0.5)  # 光る先
        m.box(part, WOOL2, x - w_ * 0.8, top - 0.2, z - w_ * 0.8, w_ * 1.6, 1.0, w_ * 1.6)   # 毛が盛り上がって割れた根元
    for sx in (-1, 1):                                                 # 天の川(左右で少しずらす)
        for k, (part, z, y, ln) in enumerate(((ch, -8.6, 1.6, 3.0), (ch, -6.0, 0.2, 3.4), (ch, -3.0, -1.4, 3.2), (lo, 0.8, -2.6, 3.4), (lo, 4.0, -3.8, 3.2), (lo, 7.0, -4.8, 2.6))):
            xx = (4.2 if part is ch else 4.0) * sx - (0.15 if sx < 0 else 0.0)
            m.box(part, NEB if k % 2 == 0 else NEB2, xx, y + (0.4 if sx < 0 else 0), z, 0.15, 1.6 + 0.4 * (k % 3), ln)
            decals.append((STAR2 if k % 2 else STAR, part, xx + (0.16 if sx > 0 else -0.2), y + 0.5 + 0.3 * (k % 2), z + ln * 0.3 * (1 + k % 2), 0.2, 0.5, 0.5))
    for k, (x, ln) in enumerate(((-3.0, 3.4), (-1.4, 5.0), (0.2, 3.8), (1.8, 5.6), (3.2, 3.0))):   # 胸の前に垂れる毛の房
        m.box(ch, WOOL2 if k % 2 else WOOL, x - 0.8, 2.6, -10.2 + 0.3 * (k % 2), 1.6, ln, 1.4)
    m.box(hd, WOOL2, -0.8, 1.6, -6.4, 1.6, 2.6, 1.4)                    # 顎の髭
    m.box(hd, WOOL, -0.5, 4.0, -6.1, 1.0, 1.2, 0.9)
    for sd in ('l', 'r'):
        m.box(B['pastern_f' + sd], WOOL2, -1.1, 2.0, -1.1, 2.2, 1.6, 2.2)   # 蹄の上の毛
        m.box(B['hock_h' + sd], WOOL2, -1.1, 3.6, -1.1, 2.2, 1.8, 2.2)
        for pw in ('paw_f', 'paw_h'):
            m.box(B[pw + sd], STAR2, -0.95, -0.45, -1.9, 1.9, 0.35, 0.3)   # 蹄の星の縁
    tl = B['tail1']
    m.box(tl, WOOL2, -1.0, -0.4, 0.0, 2.0, 2.0, 3.2)                    # 尾の毛
    m.box(tl, STAR, -0.6, 0.0, 3.0, 1.2, 1.2, 1.2)                      # 尾の先の星
    return m, mats, hy, decals


def star_pillar():
    """星の水晶の柱(星降りの大角羊が落とす。world/StarCrystal。依頼者の指示 2026-11-20: 自作の水晶の柱)。
    八角の太い水晶の柱(高さ 3 ブロック)で、芯に星の光の筋、先は尖り、根元に小さな水晶が斜めに生えて土くれが散る。頂に星が浮いて回る。
    骨: body(柱)> star(頂の星)。"""
    m = Model()
    HORN, HORN_DK, STAR, STAR2, ROCK = range(5)
    mats = {HORN: ('crystal', (154, 172, 255)), HORN_DK: ('crystal', (98, 106, 214)), STAR: ('glow', (255, 244, 196)),
            STAR2: ('glow', (176, 204, 255)), ROCK: ('stone', (70, 66, 84))}
    body = m.part(m.root, (0, 48.0, 0), name='body')                  # 地面(y = 48)
    m.box(body, HORN, -3.0, -40.0, -3.0, 6.0, 40.0, 6.0)               # 柱(八角: 四角と 45 度回した四角)
    oc = m.part(body, (0, 0, 0), (0, rad(45), 0))
    m.box(oc, HORN_DK, -2.8, -38.0, -2.8, 5.6, 38.0, 5.6)
    for y0, w in ((-44.0, 4.4), (-47.0, 3.0), (-49.0, 1.6)):           # 尖った先
        m.box(body, HORN, -w / 2, y0, -w / 2, w, 4.0 if w > 2 else 2.0, w)
    m.box(body, STAR2, -1.0, -36.0, -3.2, 2.0, 30.0, 0.4)               # 芯の光の筋(前後左右)
    m.box(body, STAR2, -1.0, -36.0, 2.8, 2.0, 30.0, 0.4)
    m.box(body, STAR2, -3.2, -36.0, -1.0, 0.4, 30.0, 2.0)
    m.box(body, STAR2, 2.8, -36.0, -1.0, 0.4, 30.0, 2.0)
    for k, (a, h) in enumerate(((20, 12), (110, 8), (200, 14), (290, 9))):   # 根元の小さな水晶
        sh = m.part(body, (0, 0, 0), (0, rad(a), 0))
        tl = m.part(sh, (0, 0, -3.4), (rad(-28), 0, 0))
        m.box(tl, HORN_DK if k % 2 else HORN, -1.4, -h, -1.4, 2.8, h, 2.8)
        m.box(tl, STAR2, -0.6, -h - 1.4, -0.6, 1.2, 1.4, 1.2)
    for x, z, w in ((-5.0, 2.0, 2.4), (4.0, -4.5, 2.0), (3.5, 4.5, 1.6), (-4.0, -5.0, 1.8)):   # 土くれ
        m.box(body, ROCK, x - w / 2, -w * 0.6, z - w / 2, w, w * 0.6, w)
    star = m.part(body, (0, -54.0, 0), name='star')                     # 頂に浮く星(十字)
    m.box(star, STAR, -2.0, -0.6, -0.6, 4.0, 1.2, 1.2)
    m.box(star, STAR, -0.6, -2.0, -0.6, 1.2, 4.0, 1.2)
    m.box(star, STAR, -0.6, -0.6, -2.0, 1.2, 1.2, 4.0)
    return m, mats, 48.0, []


def star_pillar_anims():
    """柱の動き: 頂の星がゆっくり回って上下する。"""
    def idle(t):
        return Pose().r('star', y=360 * t / 4.0, z=10 * S(t, 2.0)).p('star', y=0.8 * S(t, 2.0))
    return {'idle': sample(4.0, idle)}, [], {}, {}


MOVES['star_crystal'] = {}                       # 技は無い(物。見本の絵は 4 方向だけ)
MOBS['star_crystal'] = (star_pillar, star_pillar_anims, 'idle')
BOUNDS['star_crystal'] = (4, 5)


def ram_anims():
    """星降りの大角羊の動き。角鹿の歩き・角の突き上げ(toss)・突進(charge。前足で地面を打って溜める)に、
    頭突き(後ろ脚で立ち上がって落ちる勢いでぶつける butt)・後ろ蹴り(kick)・踏み鳴らし(前足を上げて叩く。星が落ちる stamp)・
    跳びかかり(身を沈めて跳ぶ leap)・星座の線(頭を上げて角を光らせる lines)・流れ星(第二形態。天を仰いで星を呼ぶ meteor)・咆哮を足す。"""
    mob = 'star_ram'
    a, gaits, checks, pts = deer_anims(mob, ram_base, breath=3.2)       # 息遣い(2026-11-25): 胸と肩が、見て分かる深さで上下する
    rest = pose_at(a['idle'], 0.0)
    a['butt'] = keyed(mob, 'butt', rest, P(body=(-30, 0, 0), body_p=(0, -3.0, 2.0), neck=(-25, 0, 0), arm_fl=(-60, 0, 0), arm_fr=(-55, 0, 0)),
                      P(body=(14, 0, 0), body_p=(0, 0.5, -3.0), neck=(35, 0, 0), head=(15, 0, 0)), hit=0.3)
    a['kick'] = keyed(mob, 'kick', rest, P(body=(10, 0, 0), neck=(15, 0, 0), thigh_hl=(-25, 0, 0), thigh_hr=(-25, 0, 0)),
                      P(body=(16, 0, 0), neck=(20, 0, 0), thigh_hl=(55, 0, 0), thigh_hr=(55, 0, 0), shin_hl=(-30, 0, 0), shin_hr=(-30, 0, 0)), hit=0.25)
    a['stamp'] = keyed(mob, 'stamp', rest, P(body=(-18, 0, 0), body_p=(0, -1.0, 0.8), arm_fl=(-55, 0, 0), arm_fr=(-50, 0, 0), neck=(-20, 0, 0)),
                       P(body=(6, 0, 0), arm_fl=(10, 0, 0), arm_fr=(10, 0, 0), neck=(12, 0, 0)), hit=0.15,
                       shake=lambda t: P(neck=(0, 0, 2 * S(t, 0.2))))
    a['leap'] = keyed(mob, 'leap', rest, P(body_p=(0, 2.0, 1.0), neck=(15, 0, 0), body=(6, 0, 0)),
                      P(body_p=(0, 0.5, -2.0), body=(12, 0, 0), neck=(25, 0, 0), head=(12, 0, 0)), hit=0.3)
    a['lines'] = keyed(mob, 'lines', rest, P(neck=(-30, 0, 0), head=(-15, 0, 0), body=(-6, 0, 0)), P(neck=(-40, 0, 0), head=(-25, 0, 0), body=(-8, 0, 0)),
                       hit=0.2, shake=lambda t: P(head=(0, 0, 3 * S(t, 0.25))))
    a['meteor'] = keyed(mob, 'meteor', rest, P(neck=(-45, 0, 0), head=(-30, 0, 0), body=(-12, 0, 0), body_p=(0, -1.0, 0)),
                        P(neck=(-50, 0, 0), head=(-35, 0, 0), body=(-14, 0, 0), jaw=(25, 0, 0)), hit=0.2,
                        shake=lambda t: P(head=(0, 0, 2 * S(t, 0.15))))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(neck=(-30, 0, 0), head=(-20, 0, 0), jaw=(35, 0, 0), body=(-6, 0, 0)), hit=0.25,
                      shake=lambda t: P(head=(0, 0, 4 * S(t, 0.12))))
    return a, gaits, checks, pts


MOVES['star_ram'] = {'toss': (18, 4, 14), 'charge': (26, 24, 34), 'guard': (4, 40, 6), 'butt': (20, 4, 16), 'kick': (16, 4, 16),
                     'stamp': (22, 22, 16), 'leap': (24, 8, 24), 'lines': (24, 24, 18), 'meteor': (26, 40, 18), 'roar': (0, 30, 10)}
BOSS_SCALE['star_ram'] = RAM_K * BOSS_GROW
MOBS['star_ram'] = ((lambda: scale_model(ram_base(), RAM_K * BOSS_GROW)), (lambda: scale_anims(ram_anims(), RAM_K * BOSS_GROW)), 'butt')
BOUNDS['star_ram'] = (10, 10)


# ================================================================== ノクトの墓の平原の夜の主「呪いの楽団」(依頼者の指示 2026-11-19)
BAND_K = 1.25          # 奏者(傭兵の骨 × 1.25)
CONDUCTOR_K = 1.55     # 指揮者(傭兵の骨 × 1.55、さらにボスの 1.5)


def _bare(m):
    """傭兵の骨から、名前の無い箱の子を全部外す(名前の付いた骨は残す。歩き・技の動きはそのまま使える)。"""
    import re as _re
    def walk(pt):
        pt.children = [c for c in pt.children if not _re.match(r'^p\d+$', c.name)]
        pt.cubes = []
        for c in pt.children: walk(c)
    walk(m.root)


def band_body(kind):
    """呪いの楽団の体(奏者 3 体と指揮者で同じ骨)。kind = 'violin' / 'horn' / 'harp' / 'conductor'。
    調べた事(2026-11 に Web で調査):
    - モチーフの実物 = 葬送の楽団。燕尾服の奏者と指揮者。弦(ヴァイオリン: 胴の f 字の孔・顎当て・弓)、金管(角笛 = ホルン: 巻いた管と大きく開いた朝顔)、
      竪琴(三角の枠と縦に張った弦。指で弾く)、指揮者(指揮棒で拍と入りを示す)。
    - モンハンの近いモンスター: 人型の楽団に近い形のモンスターは無い。考え方は狩猟笛(旋律で味方全員の攻撃力・防御力を上げ、体力を回復する)から借りる:
      奏者の演奏が楽団全員の強化になる(弦 = 攻撃、角笛 = 防御、竪琴 = 回復)。形・名前・絵は写さない。
    コンセプト(死者の都の弔いの楽団。「葬送の曲を永遠に奏で続けたい」という歪んだ願い): 骨の奏者が楽器と体を食い合っている。
    - 弦: 肋骨がヴァイオリンの胴になり、f 字の孔から魂の緑の光が漏れる。顎の下に棹が伸び、右手の弓は前腕の骨。
    - 角笛: 頭が朝顔(ホルンの開いた口)に置き換わり、首から胸へ金の管が巻き付く。朝顔の奥が光る。
    - 竪琴: 背骨と肩甲骨から竪琴の枠が肩の上へ生え、魂の糸の弦が張られる。両手で自分の背の弦を弾く。
    - 指揮者: 心臓の代わりに胸の中でメトロノームの振り子が揺れる(光る)。シルクハットと長い燕尾、右手の指揮棒は操り棒のように長い。"""
    m, mats, hy, decals = hunter()
    _bare(m)
    P_ = _parts(m)
    (BONE, COAT, SHIRT, TIE, SHOE, WOOD, GOLD, GLOW, DARK, STRING, BRASS, SPRUCE, EBONY, SATIN, HAIR) = range(15)
    mats = {BONE: ('bone', (226, 220, 200)), COAT: ('cloth', (30, 28, 36)), SHIRT: ('cloth', (214, 210, 200)), TIE: ('cloth', (118, 30, 40)),
            SHOE: ('leather', (24, 20, 22)), WOOD: ('wood', (122, 62, 34)), GOLD: ('metal', (204, 168, 80)), GLOW: ('glow', (150, 238, 200)),
            DARK: ('flat', (14, 12, 16)), STRING: ('flat', (178, 226, 210)), BRASS: ('metal', (192, 150, 64)), SPRUCE: ('wood', (178, 104, 46)),
            EBONY: ('flat', (30, 24, 24)), SATIN: ('cloth', (52, 46, 60)), HAIR: ('flat', (232, 226, 206))}
    body, torso, head = P_['body'], P_['torso'], P_['head']

    def ring_z(parent, r, w, depth, z, mat, n=8):
        """z 軸のまわりの中空の八角の輪(外の半径 r・厚み w・奥行き depth。z から -z の向きへ)。"""
        seg = 2 * r * math.tan(math.pi / n) + 0.05
        for k_ in range(n):
            q = m.part(parent, (0, 0, 0), (0, 0, 2 * math.pi * k_ / n))
            m.box(q, mat, -seg / 2, -r, z - depth, seg, w, depth)

    def ring_y(parent, r, tube, mat, off=(0, 0, 0), rot=(0, 0, 0), n=10):
        """y 軸のまわりの管の輪(胴に巻く管)。"""
        c = m.part(parent, off, rot)
        seg = 2 * r * math.tan(math.pi / n) + tube * 0.5
        for k_ in range(n):
            q = m.part(c, (0, 0, 0), (0, 2 * math.pi * k_ / n, 0))
            m.box(q, mat, -seg / 2, -tube / 2, -r - tube / 2, seg, tube, tube)
        return c

    # ---- 体(燕尾服の骨の楽士)
    m.box(body, COAT, -2.7, -1.2, -1.7, 5.4, 2.8, 3.4)
    for sd in ('l', 'r'):
        m.box(P_['thigh_' + sd], COAT, -1.1, -0.5, -1.1, 2.2, 8.0, 2.2)
        m.box(P_['shin_' + sd], COAT, -1.0, -0.3, -1.0, 2.0, 6.6, 2.0)
        m.box(P_['shin_' + sd], BONE, -0.6, 6.2, -0.6, 1.2, 1.4, 1.2)      # 裾から覗く脛の骨
        m.box(P_['foot_' + sd], SHOE, -1.1, -0.07, -2.8, 2.2, 1, 3.9)
        m.box(P_['foot_' + sd], SHOE, -0.9, -0.5, -1.0, 1.8, 0.6, 2.0)
    m.box(torso, COAT, -3.1, -10.0, -1.8, 6.2, 10.0, 3.6)                # 燕尾服
    m.box(torso, SHIRT, -1.2, -9.9, -1.95, 2.4, 6.0, 0.3)                 # 胸のシャツ
    m.box(torso, SATIN, -2.9, -9.9, -2.05, 1.6, 7.0, 0.3)                 # 襟(左右)
    m.box(torso, SATIN, 1.3, -9.9, -2.05, 1.6, 7.0, 0.3)
    for y_ in (-5.6, -4.0, -2.4):                                         # 釦
        m.box(torso, GOLD, -0.3, y_, -2.1, 0.6, 0.6, 0.3)
    m.box(torso, TIE, -1.3, -9.9, -2.25, 2.6, 0.9, 0.5)                   # 蝶ネクタイ
    m.box(torso, TIE, -0.4, -10.0, -2.4, 0.8, 1.1, 0.6)
    m.box(torso, COAT, -3.6, -10.4, -1.9, 1.6, 1.2, 3.8)                  # 肩の張り
    m.box(torso, COAT, 2.0, -10.4, -1.9, 1.6, 1.2, 3.8)
    tails = P_['cloth_b']
    tl = 10.5 if kind == 'conductor' else 8.5
    m.box(tails, COAT, -2.7, 0, 0, 2.5, tl, 0.5)                          # 燕尾(二股)
    m.box(tails, COAT, 0.2, 0, 0, 2.5, tl, 0.5)
    m.box(tails, SATIN, -2.7, tl - 0.8, -0.05, 5.4, 0.8, 0.6)
    m.box(head, BONE, -2.1, -5.0, -2.1, 4.2, 4.6, 4.2)                   # 頭蓋
    m.box(head, BONE, -1.7, -1.0, -2.3, 3.4, 1.4, 2.6)                   # 頬
    m.box(P_['jaw'], BONE, -1.5, -0.2, -2.2, 3.0, 1.0, 2.2)               # 顎(動く)
    m.box(head, BONE, -0.3, -2.0, -2.35, 0.6, 0.8, 0.3)                   # 鼻の孔の縁
    # 腕(長くする: 指先が腿の半ばに届く)
    for sd, sx in (('l', 1), ('r', -1)):
        a = P_['arm_' + sd]
        m.box(a, COAT, -1.1, -0.6, -1.1, 2.2, 7.6, 2.2)
        fa = P_['forearm_' + sd]
        fa.off = (0, 7.2, 0)
        m.box(fa, COAT, -1.0, -0.2, -1.0, 2.0, 2.6, 2.0)                  # 袖
        m.box(fa, SHIRT, -1.05, 2.3, -1.05, 2.1, 0.6, 2.1)                # 袖口
        m.box(fa, BONE, -0.5, 2.8, -0.5, 1.0, 4.0, 1.0)                   # 前腕の骨
        m.box(fa, BONE, -0.8, 6.6, -0.6, 1.6, 1.2, 1.0)                   # 骨の手のひら
        for k_ in range(2):                                              # 指
            m.box(fa, BONE, -0.9 + k_ * 0.8, 7.7, -0.6, 1.0, 1.6, 1.0)
        m.box(fa, BONE, (0.6 if sx > 0 else -1.6), 6.8, -1.0, 1.0, 1.2, 1.0)   # 親指
    P_['sword'].off = (0, 8.0, -0.4)
    P_['chain'].off = (0, 8.0, 0)
    decals.clear()
    decals += [(DARK, head, -1.7, -3.6, -2.15, 1.3, 1.3, 0.3), (DARK, head, 0.4, -3.6, -2.15, 1.3, 1.3, 0.3),
               (GLOW, head, -1.3, -3.2, -2.25, 0.6, 0.6, 0.3), (GLOW, head, 0.8, -3.2, -2.25, 0.6, 0.6, 0.3)]
    sw = P_['sword']
    if kind == 'violin':
        # 胸の肋骨がそのままヴァイオリンの胴になっている(胸いっぱいの大きさ。下の膨らみ・くびれ・上の膨らみ・角、表板と横板)。
        # 箱は 1 画素より細くできないので、弦は 1 本の魂の光の糸(緒止め板から渦巻きまで)で見せる
        vb = m.part(torso, (0.5, -5.2, -1.9), (0, 0, rad(-12)), name='violin')
        for y0, h_, w_ in ((0.6, 3.8, 6.0), (-1.0, 1.6, 4.0), (-4.6, 3.6, 5.2)):
            m.box(vb, WOOD, -w_ / 2, y0, -1.2, w_, h_, 1.0)               # 横板と裏板
            m.box(vb, SPRUCE, -w_ / 2 + 0.4, y0 + 0.3, -1.6, w_ - 0.8, h_ - 0.6, 1.0)   # 表板(盛り上がり)
        for sx_ in (-1, 1):
            m.box(vb, WOOD, sx_ * 2.2 - 0.5, -1.4, -1.25, 1.0, 1.0, 1.0)  # くびれの角
            m.box(vb, WOOD, sx_ * 2.2 - 0.5, 0.2, -1.25, 1.0, 1.0, 1.0)
            m.box(vb, GLOW, sx_ * 1.7 - 0.5, -1.1, -1.75, 1.0, 2.8, 0.2)  # f 字の孔(光が漏れる)
            m.box(vb, GLOW, sx_ * 1.7 - (1.0 if sx_ < 0 else 0.0), -1.4, -1.75, 1.0, 1.0, 0.2)
            m.box(vb, GLOW, sx_ * 1.7 - (0.0 if sx_ < 0 else 1.0), 1.4, -1.75, 1.0, 1.0, 0.2)
        m.box(vb, BONE, -1.4, 1.2, -2.6, 2.8, 1.0, 1.0)                   # 駒(骨)
        m.box(vb, EBONY, -0.8, 2.4, -1.85, 1.6, 2.0, 1.0)                 # 緒止め板
        m.box(vb, EBONY, 1.0, 3.2, -1.9, 2.0, 1.2, 1.0)                   # 顎当て
        m.box(vb, WOOD, -0.6, -11.6, -1.2, 1.2, 7.2, 1.0)                 # 棹
        m.box(vb, EBONY, -0.8, -11.8, -2.0, 1.6, 8.6, 1.0)                # 指板
        m.box(vb, WOOD, -0.7, -14.0, -1.3, 1.4, 2.4, 1.2)                 # 糸巻き箱
        for k_ in range(2):
            for sx_ in (-1, 1):
                m.box(vb, EBONY, (0.7 if sx_ > 0 else -1.7), -13.6 + k_ * 1.2, -1.0, 1.0, 1.0, 1.0)   # 糸巻き
        m.box(vb, WOOD, -0.8, -15.4, -1.4, 1.6, 1.4, 1.4)                 # 渦巻き
        m.box(vb, SPRUCE, -0.5, -15.1, -1.6, 1.0, 1.0, 0.3)
        m.box(vb, STRING, -0.5, -13.8, -2.3, 1.0, 16.4, 0.3)               # 魂の弦
        # 弓(右の前腕の骨が伸びた棹。節が残る。毛は白い馬の毛)
        m.box(sw, BONE, -0.5, -0.6, -0.5, 1.0, 15.0, 1.0)
        for y_ in (3.0, 7.0, 11.0):
            m.box(sw, BONE, -0.7, y_, -0.7, 1.4, 1.0, 1.4)
        m.box(sw, EBONY, -0.6, -0.4, -1.8, 1.2, 2.2, 1.4)                 # 毛箱
        m.box(sw, GOLD, -0.7, 0.2, -0.7, 1.4, 1.0, 1.4)
        m.box(sw, BONE, -0.5, 14.0, -1.8, 1.0, 1.2, 1.4)                  # 先
        m.box(sw, HAIR, -0.4, 1.8, -1.6, 0.8, 12.2, 0.6)                  # 弓の毛
    elif kind == 'horn':
        head.cubes = []
        for c in list(head.children):
            if c.name.startswith('p'): head.children.remove(c)
        P_['jaw'].children = []
        decals.clear()
        # 頭が朝顔(ホルンの開いた口)に置き換わっている。中は空洞で、奥に魂の光
        bell = m.part(head, (0, -2.4, -0.6), (rad(-12), 0, 0), name='bell')
        steps = ((0.9, 0.5), (1.15, 0.6), (1.5, 0.7), (1.95, 0.8), (2.55, 0.9), (3.3, 0.9), (4.2, 0.8))
        z_ = 0.6
        for r_, d_ in steps:
            ring_z(bell, r_, 0.45 if r_ < 3 else 0.55, d_, z_, BRASS)
            z_ -= d_
        ring_z(bell, 4.45, 0.45, 0.3, z_, GOLD)                           # 口の縁の巻き
        m.box(bell, DARK, -1.2, -1.2, 0.0, 2.4, 2.4, 0.2)                 # のど(奥)
        m.box(bell, GLOW, -0.8, -0.8, -0.1, 1.6, 1.6, 0.2)
        m.box(bell, GLOW, -0.3, -0.3, -0.4, 0.6, 0.6, 0.3)
        m.box(head, BRASS, -0.5, -2.4, -0.2, 1.0, 2.6, 1.0)               # 首へ下りる管
        # 胴に巻き付いた管(傾いた輪が 3 重)・回転弁 3 つと指かけ・抜き差し管
        ring_y(torso, 3.9, 0.7, BRASS, (0, -8.2, 0), (rad(10), 0, rad(-8)))
        ring_y(torso, 4.1, 0.7, BRASS, (0, -5.8, 0), (rad(-8), 0, rad(6)))
        ring_y(torso, 3.7, 0.6, BRASS, (0, -3.4, 0), (rad(6), 0, rad(12)))
        for k_ in range(3):
            v = m.part(torso, (-1.4 + k_ * 1.2, -6.8, -2.4))
            ring_z(v, 0.55, 0.3, 1.0, 0.5, GOLD, n=6)                     # 回転弁
            m.box(v, BRASS, -0.35, -0.35, -0.6, 0.7, 0.7, 0.3)            # 蓋
            m.box(v, GOLD, -0.15, 0.4, -0.8, 0.3, 1.6, 0.3)               # 指かけ
        m.box(torso, BRASS, -0.4, -10.4, -2.6, 0.8, 3.8, 0.8)             # 弁から朝顔へ上る管
        for sx_ in (-1, 1):                                              # 背の抜き差し管(U の字)
            m.box(torso, BRASS, sx_ * 1.6 - 0.35, -8.0, 1.8, 0.7, 3.6, 0.7)
            m.box(torso, BRASS, sx_ * 1.6 - 0.35 + sx_ * 1.0, -8.0, 1.8, 0.7, 3.6, 0.7)
            m.box(torso, BRASS, min(sx_ * 1.6, sx_ * 2.6) - 0.35, -4.6, 1.8, 1.7, 0.7, 0.7)
    elif kind == 'harp':
        # 背骨から生えた竪琴(背に 1 台。肩の横へ張り出す): 柱は背骨(椎骨が積み重なる)、上の首木は反った木と金の縁、
        # 斜めの共鳴胴は下へ広がり背に響き孔。弦は魂の糸で、首木の糸巻きから共鳴胴まで(長い弦が柱の側)
        # 背丈は他の奏者に揃える(頂の灯が角笛の朝顔の上の縁と同じくらい。依頼者の指示 2026-11-19)。柱は腰の背骨から伸びる
        f = m.part(torso, (0, -2.0, 2.0), name='harp')
        NY, X0, BY = -12.6, -9.6, -1.6                                   # 首木の高さ・遠い端・共鳴胴が柱に着く高さ
        for k_ in range(8):                                              # 柱(椎骨)
            y_ = -0.4 - k_ * 1.6
            m.box(f, BONE, -0.6, y_ - 1.2, -0.6, 1.2, 1.3, 1.2)
            m.box(f, BONE, -1.0, y_ - 0.3, -0.8, 2.0, 1.0, 1.6)
        m.box(f, GOLD, -1.1, -14.2, -1.1, 2.2, 1.0, 2.2)                 # 柱頭
        m.box(f, GLOW, -0.6, -15.4, -0.6, 1.2, 1.2, 1.2)                 # 魂の灯
        for x0, y0, a_ in ((-0.6, NY, 8), (-3.6, NY - 0.4, -2), (-6.6, NY, -14), (-9.0, NY + 0.9, -30)):   # 首木(反る)
            seg = m.part(f, (x0, y0, 0), (0, 0, rad(a_)))
            m.box(seg, WOOD, -3.1, -0.8, -0.7, 3.2, 1.6, 1.4)
            m.box(seg, GOLD, -3.1, 0.8, -0.75, 3.2, 1.0, 1.5)
        SY = NY + 1.4
        ang = math.atan2(-X0, BY - SY)
        L = math.hypot(X0, BY - SY)
        sb = m.part(f, (X0, SY, 0), (0, 0, -ang))                        # 共鳴胴(下へ広がる)
        for k_ in range(4):
            w_ = 1.6 + k_ * 0.5
            m.box(sb, WOOD, -w_ / 2, k_ * L / 4, -1.0 - k_ * 0.2, w_, L / 4 + 0.1, 2.0 + k_ * 0.4)
            m.box(sb, DARK, -0.5, k_ * L / 4 + 1.0, 1.0 + k_ * 0.2, 1.0, 1.0, 0.2)   # 背の響き孔
        m.box(sb, GOLD, -1.6, L - 0.6, -1.8, 3.2, 1.0, 3.6)
        for k_ in range(4):                                              # 弦と糸巻き(長い弦が柱の側)
            x_ = -2.0 - k_ * 2.0
            t_ = (x_ - X0) / math.sin(ang)
            y_end = SY + t_ * math.cos(ang)
            y_top = NY + 0.8
            m.box(f, STRING, x_ - 0.5, y_top, -0.3, 1.0, y_end - y_top, 0.6)
            m.box(f, GOLD, x_ - 0.5, y_top - 1.0, -1.0, 1.0, 1.0, 1.0)
        m.box(torso, BONE, -0.6, -10.0, 1.7, 1.2, 1.4, 1.0)               # 背骨の付け根
    elif kind == 'conductor':
        m.box(head, COAT, -2.4, -9.8, -2.4, 4.8, 5.0, 4.8)                # シルクハット
        m.box(head, COAT, -3.4, -5.0, -3.4, 6.8, 0.6, 6.8)
        m.box(head, TIE, -2.5, -5.8, -2.5, 5.0, 0.8, 5.0)
        m.box(head, GLOW, -0.3, -5.9, -2.6, 0.6, 0.6, 0.2)
        # 開いた胸: 肋骨の奥でメトロノームが心臓の代わりに拍を刻む
        m.box(torso, DARK, -1.7, -8.8, -1.9, 3.4, 5.2, 0.4)
        for y_ in (-8.6, -6.6):                                           # 肋骨(左右 2 本ずつ。振り子の窓を空ける)
            m.box(torso, BONE, -2.2, y_, -2.2, 1.6, 1.0, 0.4)
            m.box(torso, BONE, 0.6, y_, -2.2, 1.6, 1.0, 0.4)
        for k_, w_ in enumerate((2.2, 1.8, 1.4, 1.0, 0.6)):               # メトロノームの箱(先細り)
            m.box(torso, WOOD, -w_ / 2, -4.3 - k_ * 0.9, -1.75, w_, 0.9, 0.5)
        met = m.part(torso, (0, -8.4, -1.95), name='metronome')           # 振り子(模型の側で拍に合わせて振る)
        m.box(met, GOLD, -0.5, 0, -0.5, 1.0, 4.0, 0.3)
        m.box(met, GLOW, -0.8, 1.4, -0.6, 1.6, 1.0, 0.6)                  # 重り
        # 指揮棒(長い。持ち手はコルク、先に魂の光)
        m.box(sw, SPRUCE, -0.7, -2.0, -0.7, 1.4, 2.8, 1.4)
        m.box(sw, BONE, -0.5, -17.0, -0.5, 1.0, 15.2, 1.0)
        m.box(sw, GLOW, -0.6, -18.2, -0.6, 1.2, 1.4, 1.2)
    return m, mats, hy, decals


def band_anims(mob, kind, base):
    """楽団の動き。傭兵の動き(歩き・斬り slash・突き lunge・鉤 hook。斬り = 弓・朝顔・弦・指揮棒で払う、鉤 = 音の糸を投げて引く)に、
    演奏(play。繰り返し)と、奏者ごとの大技(弦 = 金切り声の直線 shriek、角笛 = 吹き飛ばしの扇 blast、竪琴 = 音符の雨 notes)、
    指揮者の指揮(conduct。繰り返し)・合図(cue)・(独奏)クレッシェンド・スタッカート・フォルティッシモ・咆哮を足す。"""
    a, gaits, checks, pts = hunter_anims(mob, base)
    rest = pose_at(a['idle'], 0.0)
    def loop(fn, L=1.2):
        return sample(L, fn, step=0.05)
    if kind != 'conductor':
        a['fallen'] = loop(lambda t: mix(rest, P(body_p=(0, -7.5, 1.5), thigh_l=(-95, 0, -8), shin_l=(100, 0, 0), foot_l=(-10, 0, 0),
                                                     thigh_r=(-95, 0, 8), shin_r=(100, 0, 0), foot_r=(-10, 0, 0), torso=(38, 0, 0), head=(30 + 3 * S(t, 2.4), 0, 10),
                                                     arm_l=(10, 0, -8), arm_r=(10, 0, 8), forearm_l=(-10, 0, 0), forearm_r=(-10, 0, 0)), 1.0), 2.4)
    if kind == 'violin':
        a['play'] = loop(lambda t: mix(rest, P(arm_l=(-80, 30, -30), forearm_l=(-90, 0, 0), arm_r=(-70, 0, 20 + 25 * S(t, 1.2)), forearm_r=(-40, 0, 0),
                                                   sword=(0, 0, -60 + 40 * S(t, 1.2)), head=(10, 0, 20), torso=(0, 0, 4 * S(t, 2.4))), 1.0))
        a['shriek'] = keyed(mob, 'shriek', rest, P(arm_r=(-70, 0, 40), sword=(0, 0, -80), head=(0, 0, 20), torso=(-6, 20, 0)),
                            P(arm_r=(-70, 0, -10), sword=(0, 0, 40), head=(-14, 0, 10), torso=(10, -20, 0)), hit=0.2,
                            shake=lambda t: P(sword=(0, 0, 25 * S(t, 0.15))))
    elif kind == 'horn':
        a['play'] = loop(lambda t: mix(rest, P(arm_l=(-60, 0, 20), forearm_l=(-60, 0, 0), arm_r=(-60, 0, -20), forearm_r=(-60, 0, 0),
                                                   head=(-10 + 4 * S(t, 1.2), 0, 0), torso=(-6 + 3 * S(t, 1.2), 0, 0)), 1.0))
        a['blast'] = keyed(mob, 'blast', rest, P(head=(20, 0, 0), torso=(12, 0, 0), body_p=(0, -0.6, 0.6)),
                           P(head=(-20, 0, 0), torso=(-14, 0, 0), arm_l=(-30, 0, -40), arm_r=(-30, 0, 40), body_p=(0, 0, 1.0)), hit=0.15,
                           shake=lambda t: P(head=(0, 0, 3 * S(t, 0.1))))
    elif kind == 'harp':
        a['play'] = loop(lambda t: mix(rest, P(arm_l=(-150, 0, -50 + 15 * S(t, 0.6)), forearm_l=(-50, 0, 0), arm_r=(-150, 0, 50 - 15 * S(t, 0.6, ph=0.3)),
                                                   forearm_r=(-50, 0, 0), head=(-14, 0, 0), torso=(-4, 0, 0)), 1.0))
        a['notes'] = keyed(mob, 'notes', rest, P(arm_l=(-170, 0, -60), arm_r=(-170, 0, 60), head=(-20, 0, 0)),
                           P(arm_l=(-120, 0, -30), arm_r=(-120, 0, 30), head=(-26, 0, 0), torso=(-8, 0, 0)), hit=0.2,
                           shake=lambda t: P(arm_l=(0, 0, 8 * S(t, 0.2)), arm_r=(0, 0, -8 * S(t, 0.2, ph=0.5))))
    else:
        a['conduct'] = loop(lambda t: mix(rest, P(arm_r=(-110 + 30 * S(t, 1.2), 0, 30 * S(t, 2.4)), forearm_r=(-30, 0, 0), sword=(-20, 0, 0),
                                                      arm_l=(-60, 0, -30 + 15 * S(t, 1.2, ph=0.25)), forearm_l=(-40, 0, 0), head=(-6, 0, 6 * S(t, 2.4))), 1.0), 2.4)
        a['cue'] = keyed(mob, 'cue', rest, P(arm_r=(-120, 0, 0), sword=(-30, 0, 0)), P(arm_r=(-80, -40, 0), sword=(-60, 0, 0), head=(-10, -20, 0)), hit=0.3)
        a['crescendo'] = keyed(mob, 'crescendo', rest, P(arm_r=(-170, 0, 20), arm_l=(-170, 0, -20), head=(-26, 0, 0), torso=(-10, 0, 0)),
                               P(arm_r=(-20, 0, 60), arm_l=(-20, 0, -60), head=(10, 0, 0), torso=(18, 0, 0), body_p=(0, -1.0, -0.6)), hit=0.2)
        a['staccato'] = keyed(mob, 'staccato', rest, P(arm_r=(-140, 0, 0), sword=(-20, 0, 0)), P(arm_r=(-60, 0, 0), sword=(30, 0, 0)), hit=0.15,
                              shake=lambda t: P(arm_r=(25 * abs(S(t, 0.3)), 0, 0)))
        a['fortissimo'] = keyed(mob, 'fortissimo', rest, P(arm_r=(-175, 0, 10), arm_l=(-175, 0, -10), head=(-30, 0, 0)),
                                P(arm_r=(-175, 0, 30), arm_l=(-175, 0, -30), head=(-34, 0, 0)), hit=0.2,
                                shake=lambda t: P(arm_r=(0, 0, 10 * S(t, 0.4)), arm_l=(0, 0, -10 * S(t, 0.4))))
        a['roar'] = keyed(mob, 'roar', rest, P(torso=(8, 0, 0)), P(torso=(-14, 0, 0), arm_l=(-70, 0, -80), arm_r=(-70, 0, 80), head=(-24, 0, 0)), hit=0.25)
    return a, gaits, checks, pts


MOVES.update({
    'orchestra_violin': {'slash': (14, 4, 14), 'lunge': (14, 5, 14), 'hook': (18, 8, 18), 'shriek': (20, 10, 16)},
    'orchestra_horn': {'slash': (14, 4, 14), 'lunge': (14, 5, 14), 'hook': (18, 8, 18), 'blast': (22, 6, 18)},
    'orchestra_harp': {'slash': (14, 4, 14), 'lunge': (14, 5, 14), 'hook': (18, 8, 18), 'notes': (20, 24, 16)},
    'orchestra_conductor': {'slash': (12, 4, 14), 'lunge': (14, 5, 16), 'hook': (18, 8, 20), 'cue': (6, 10, 6), 'crescendo': (30, 6, 30),
                            'staccato': (14, 18, 16), 'fortissimo': (22, 30, 16), 'roar': (0, 30, 10)},
})
for _kind in ('violin', 'horn', 'harp'):
    _n = 'orchestra_' + _kind
    MOBS[_n] = ((lambda k_: lambda: scale_model(band_body(k_), BAND_K))(_kind),
                (lambda k_, n_: lambda: scale_anims(band_anims(n_, k_, lambda: band_body(k_)), BAND_K))(_kind, _n),
                {'violin': 'shriek', 'horn': 'blast', 'harp': 'notes'}[_kind])
    BOUNDS[_n] = (5, 6) if _kind != 'harp' else (6, 7)
BOSS_SCALE['orchestra_conductor'] = CONDUCTOR_K * BOSS_GROW
MOBS['orchestra_conductor'] = ((lambda: scale_model(band_body('conductor'), CONDUCTOR_K * BOSS_GROW)),
                               (lambda: scale_anims(band_anims('orchestra_conductor', 'conductor', lambda: band_body('conductor')), CONDUCTOR_K * BOSS_GROW)),
                               'crescendo')
BOUNDS['orchestra_conductor'] = (8, 10)


# ================================================================== カルムの沈んだ中庭の主「天秤の徴税人」(依頼者の指示 2026-11-19)
COLLECTOR_K = 1.6


def collector_base():
    """天秤の徴税人(カルム荒野・沈んだ徴税の中庭の祭壇の主。Lv32)。人型でない、宙に浮く天秤の化け物(依頼者の指示 2026-11-19)。
    元の大きさ(COLLECTOR_K 倍、さらにボスの 1.5 倍)。
    調べた事(2026-11 に Web で調査):
    - モチーフの実物 = 等腕の天秤。真ん中の支点(刃の支点)で釣り合う竿、竿の両端から鎖や紐で吊った 2 枚の皿、竿の傾きを示す指針、
      支える柱。硬貨を量る天秤には、硬貨の重さの分銅を組にして持ち歩いた。市場では棹秤(先に鉤、反対に動く分銅)も使う。徴税人は帳簿と印章を持つ役人。
    - モンハンの近いモンスター = ネルギガンテ。棘は生えた時は白く脆い弱点で、放っておくと黒く硬くなって攻撃を弾き、
      溜め切ると大技(飛び込み)で一気に吐き出して棘が戻る。考え方だけ借りる(溜まっていく物が体に見え、溜まり切ると大技で精算される。
      溜まる前に壊せば崩れる)。形・名前・絵は写さない。
    コンセプト(王国が滅んでも帳簿を合わせ続けたいと願った徴税官の歪んだ願い: 「全ての貸し借りを釣り合わせる」): 徴税官の体はもう無く、
    天秤そのものが化け物になって宙に浮く。柱が胴で、役人の長衣の切れ端が肩(竿の下)から垂れる。柱の頂に割れた硬貨の仮面の顔と役人の帽子、
    仮面の割れ目から支点が生えて竿を担ぐ。竿の両端の皿が手の代わりで、薙ぐ・叩く・挟む。左の皿にはプレイヤーから取り立てた税(与えた傷の一部)、
    右の皿には自分が与えた傷が溜まり、竿が傾く(傾きは Java の描画が付ける: client/mob/TaxCollectorModel)。
    柱の下は脚の代わりに、棹秤の竿が尾になって垂れ(先に取り立ての鉤)、左右に鎖で吊った分銅、鎖で繋いだ帳簿。周りを硬貨が回る。
    骨: body > head > scale_post > beam > pan_l / pan_r、body > robe、body > tail > tail2(鉤)、body > weight_l / weight_r、body > ledger、body > orbit。"""
    m = Model()
    ROBE, ROBE2, GOLD, BRASS, PARCH, CHAINM, COIN, GLOW, DARK, HAT = range(10)
    mats = {ROBE: ('cloth', (58, 46, 76)), ROBE2: ('cloth', (40, 32, 54)), GOLD: ('metal', (216, 176, 70)), BRASS: ('metal', (170, 132, 72)),
            PARCH: ('flat', (218, 200, 154)), CHAINM: ('metal', (118, 108, 96)), COIN: ('metal', (232, 196, 92)), GLOW: ('glow', (255, 222, 120)),
            DARK: ('flat', (20, 16, 22)), HAT: ('cloth', (34, 28, 44))}
    body = m.part(m.root, (0, 14.0, 0), name='body')                  # 柱の真ん中(地面から 26px)
    # 柱(胴): 太い真鍮の柱に金の節。下ほど細る
    m.box(body, BRASS, -1.6, -12.0, -1.6, 3.2, 14.0, 3.2)
    m.box(body, BRASS, -1.2, 2.0, -1.2, 2.4, 6.0, 2.4)
    for y_, w_ in ((-11.0, 4.4), (-6.0, 4.0), (-1.0, 4.4), (4.0, 3.4), (7.4, 3.0)):
        m.box(body, GOLD, -w_ / 2, y_, -w_ / 2, w_, 1.2, w_)
    m.box(body, GOLD, -1.5, -7.2, -2.3, 3.0, 3.0, 0.6)                 # 胸の秤の紋
    m.box(body, GLOW, -0.5, -6.2, -2.5, 1.0, 1.0, 0.4)
    # 肩(竿の下)から垂れる役人の長衣の切れ端(揺れる)
    robe = m.part(body, (0, -12.0, 0), name='robe')
    m.box(robe, ROBE2, -5.0, -0.6, -3.0, 10.0, 1.8, 6.0)               # 肩掛け
    m.box(robe, GOLD, -5.0, 1.0, -3.05, 10.0, 0.8, 6.1)
    for k_, (x_, ln, z_) in enumerate(((-4.2, 13.0, -2.8), (-2.0, 16.0, -2.9), (0.6, 11.0, -2.9), (2.8, 15.0, -2.8),
                                        (-4.0, 12.0, 2.2), (-1.4, 17.0, 2.3), (1.4, 14.0, 2.3), (3.6, 10.0, 2.2))):
        m.box(robe, ROBE if k_ % 2 else ROBE2, x_ - 1.1, 1.0, z_, 2.2, ln, 0.6)   # 裂けた裾
        m.box(robe, GOLD, x_ - 1.1, 1.0 + ln - 0.8, z_ - 0.05, 2.2, 0.8, 0.7)
    # 頂の顔: 割れた硬貨の仮面と役人の帽子。割れ目の奥が光り、支点が生える
    head = m.part(body, (0, -13.0, 0), name='head')
    m.box(head, DARK, -2.8, -6.0, -2.2, 5.6, 6.0, 4.4)                 # 仮面の奥(頭)
    for y0, h_, w_ in ((-6.4, 1.0, 4.6), (-5.4, 5.0, 6.6), (-0.4, 1.0, 4.6)):   # 丸い硬貨の仮面(左右に割れる)
        m.box(head, COIN, -w_ / 2, y0, -3.2, w_ / 2 - 0.6, h_, 1.0)
        m.box(head, COIN, 0.6, y0, -3.2, w_ / 2 - 0.6, h_, 1.0)
    m.box(head, GLOW, -0.6, -6.4, -3.0, 1.2, 7.0, 0.6)                 # 割れ目の奥の光
    m.box(head, GOLD, -3.3, -5.4, -3.3, 6.6, 1.0, 0.4)                 # 仮面の縁の刻み
    m.box(head, HAT, -2.6, -11.6, -2.4, 5.2, 5.4, 4.8)                 # 役人の高い帽子
    m.box(head, HAT, -3.6, -6.6, -3.4, 7.2, 0.8, 6.8)
    m.box(head, GOLD, -2.7, -7.4, -2.5, 5.4, 0.8, 5.0)
    post = m.part(head, (0, -3.4, -3.8), name='scale_post')           # 割れ目から生えた支点の柱(帽子の前を上る)
    m.box(post, BRASS, -0.8, -12.0, -0.8, 1.6, 12.6, 1.6)
    for y_, w_ in ((-0.4, 2.6), (-3.6, 2.2), (-7.0, 2.0)):
        m.box(post, GOLD, -w_ / 2, y_, -w_ / 2, w_, 1.0, w_)
    for sx_ in (-1, 1):                                                # 仮面の上を這う根
        rt = m.part(post, (sx_ * 0.6, 0.2, 0.3), (0, 0, rad(sx_ * 60)))
        m.box(rt, GOLD, -0.5, 0, -0.5, 1.0, 2.6, 1.0)
    m.box(post, GOLD, -1.6, -13.4, -1.6, 3.2, 1.6, 3.2)                # 支点の台
    beam = m.part(post, (0, -13.0, 0), name='beam')
    m.box(beam, BRASS, -17.0, -0.8, -0.8, 34.0, 1.6, 1.6)              # 竿
    m.box(beam, BRASS, -1.8, -1.0, -1.0, 3.6, 2.0, 2.0)                # 支点の刃
    m.box(beam, GOLD, -0.5, -5.2, -0.4, 1.0, 4.4, 0.8)                 # 指針(上へ)
    m.box(beam, GLOW, -0.5, -6.0, -0.5, 1.0, 1.0, 1.0)
    for x_ in (-12.0, -7.0, 7.0, 12.0):                                # 竿の目盛り
        m.box(beam, GOLD, x_ - 0.5, -1.0, -1.0, 1.0, 2.0, 2.0)
    for sd, sx in (('l', 1), ('r', -1)):
        m.box(beam, GOLD, sx * 16.6 - 1.0, -1.2, -1.0, 2.0, 2.4, 2.0)  # 竿の端の吊り金具
        pan = m.part(beam, (sx * 16.6, 0, 0), name='pan_' + sd)
        for k_ in range(3):                                            # 皿を吊る鎖 3 本
            a_ = k_ * 2 * math.pi / 3
            ch = m.part(pan, (0, 0.8, 0), (rad(-24 * math.cos(a_)), 0, rad(24 * math.sin(a_))))
            m.box(ch, CHAINM, -0.5, 0, -0.5, 1.0, 10.4, 1.0)
        m.box(pan, BRASS, -4.6, 10.2, -4.6, 9.2, 1.0, 9.2)             # 皿(手の代わり。大きい)
        for x0, z0, w_, d_ in ((-5.0, -5.0, 10.0, 0.8), (-5.0, 4.2, 10.0, 0.8), (-5.0, -5.0, 0.8, 10.0), (4.2, -5.0, 0.8, 10.0)):
            m.box(pan, BRASS, x0, 9.2, z0, w_, 1.2, d_)               # 皿の縁
        m.box(pan, GOLD, -1.2, 11.2, -1.2, 2.4, 1.0, 2.4)              # 皿の底の飾り
        for j, (x_, z_, h_) in enumerate(((-2.0, -1.4, 2.6), (1.6, 1.0, 2.0), (0.0, 2.4, 1.4), (-2.4, 2.0, 1.0), (2.4, -2.0, 1.2), (0.2, -0.2, 3.2))):   # 硬貨の山
            m.box(pan, GOLD, x_ - 1.3, 10.2 - h_, z_ - 1.3, 2.6, h_, 2.6)
        m.box(pan, GLOW, -0.6, 6.4, -0.6, 1.2, 0.8, 1.2)               # 山の頂の光る硬貨
    # 柱の下: 棹秤の竿が尾になって垂れる(目盛りと、先に取り立ての鉤)
    tail = m.part(body, (0, 8.2, 0), name='tail')
    m.box(tail, BRASS, -0.7, 0, -0.7, 1.4, 7.0, 1.4)
    m.box(tail, GOLD, -1.0, 3.0, -1.0, 2.0, 0.8, 2.0)
    tail2 = m.part(tail, (0, 7.0, 0), name='tail2')
    m.box(tail2, BRASS, -0.6, 0, -0.6, 1.2, 5.0, 1.2)
    m.box(tail2, GOLD, -1.0, 4.6, -1.0, 2.0, 1.2, 2.0)
    m.box(tail2, CHAINM, -0.5, 5.8, -0.5, 1.0, 3.0, 1.0)                # 鉤(下へ伸びて前へ曲がり、上へ返る)
    m.box(tail2, CHAINM, -0.5, 8.8, -3.6, 1.0, 1.0, 4.1)
    m.box(tail2, CHAINM, -0.5, 6.4, -4.6, 1.0, 3.4, 1.0)
    m.box(tail2, GLOW, -0.5, 6.0, -4.6, 1.0, 1.0, 1.0)
    # 左右に鎖で吊った分銅
    for sd, sx in (('l', 1), ('r', -1)):
        w = m.part(body, (sx * 2.2, 4.4, 0), name='weight_' + sd)
        m.box(w, CHAINM, -0.4, 0, -0.4, 0.8, 4.0, 0.8)
        m.box(w, GOLD, -1.0, 4.0, -1.0, 2.0, 1.2, 2.0)
        m.box(w, GOLD, -1.6, 5.2, -1.6, 3.2, 2.6, 3.2)
        m.box(w, GLOW, -0.6, 5.8, -1.7, 1.2, 1.2, 0.3)                 # 分銅の刻印
    # 鎖で繋いだ帳簿(背の右に垂れる)
    led = m.part(body, (-1.0, -4.0, 1.8), (rad(10), 0, rad(-14)), name='ledger')
    m.box(led, CHAINM, -0.4, 0, -0.4, 0.8, 3.4, 0.8)
    m.box(led, DARK, -2.0, 3.4, -0.8, 4.0, 5.0, 1.8)
    m.box(led, PARCH, -1.8, 3.6, -1.0, 3.6, 4.6, 1.4)
    m.box(led, GOLD, -2.0, 5.4, -0.9, 4.0, 0.6, 2.0)
    # 周りを回る硬貨
    orbit = m.part(body, (0, -4.0, 0), name='orbit')
    for x_, y_, z_ in ((7.5, -2.0, 1.0), (-6.0, 1.0, 5.0), (-3.0, -3.0, -7.0), (5.0, 2.5, -5.5)):
        m.box(orbit, COIN, x_ - 1.0, y_ - 1.0, z_ - 0.3, 2.0, 2.0, 0.6)
        m.box(orbit, GLOW, x_ - 0.4, y_ - 0.4, z_ - 0.4, 0.8, 0.8, 0.8)
    decals = [(GLOW, head, -2.4, -3.8, -3.3, 1.4, 0.8, 0.4), (GLOW, head, 1.0, -3.8, -3.3, 1.4, 0.8, 0.4),   # 仮面の金の目
              (DARK, head, -1.2, -1.8, -3.3, 0.6, 0.6, 0.4), (DARK, head, 0.6, -1.8, -3.3, 0.6, 0.6, 0.4)]
    return m, mats, 40.0, decals


def collector_anims():
    """天秤の徴税人の動き(宙に浮く天秤の化け物)。ゆっくり上下に漂い、皿と分銅と尾の鉤が揺れ、硬貨が周りを回る。進む時は前へ傾く。
    技: 薙ぎ(右の皿で横に薙ぐ slash)・突進(体ごと前へ倒れ込み、尾の鉤で突く lunge)・鉤(尾の竿が伸びて前の相手を引っ掛ける hook)・
    硬貨投げ(左の皿を跳ね上げて硬貨をまく coins)・分銅落とし(高く浮いてから落ちる。分銅が開く weights)・傾け(竿を左右へ大きく傾ける tilt)・
    取り立て(両方の皿を前で打ち合わせる collect。天秤が右へ傾いた時)・判決(体ごと前へ振り下ろす verdict。第二形態)・
    秤の嵐(竿ごと回る storm。第二形態)・咆哮(皿を掲げて震える roar)。竿の傾きは Java の描画(TaxCollectorModel)が足す。"""
    mob = 'tax_collector'

    def drift(pose, t, k=1.0, lean=0.0):
        pose.r('pan_l', x=4 * S(t, 2.6) * k, z=3 * S(t, 3.1) * k).r('pan_r', x=4 * S(t, 2.6, ph=0.5) * k, z=3 * S(t, 3.1, ph=0.3) * k)
        pose.r('robe', x=4 * S(t, 2.0) * k + lean * 0.5).r('tail', x=6 * S(t, 2.4) * k + lean * 0.8).r('tail2', x=8 * S(t, 2.4, ph=0.2) * k + lean * 0.6)
        pose.r('weight_l', z=6 * S(t, 1.8) * k, x=lean * 0.7).r('weight_r', z=-6 * S(t, 1.8, ph=0.4) * k, x=lean * 0.7)
        pose.r('ledger', z=-4 * S(t, 2.2) * k)
        pose.r('orbit', y=360 * t / 4.8)
        return pose

    def idle(t):
        pose = Pose().p('body', y=1.0 * S(t, 2.4)).r('body', z=2 * S(t, 4.8)).r('head', y=6 * S(t, 4.8, ph=0.3))
        return drift(pose, t)

    FL, FS = 1.2, 48.0
    def walk(t):
        pose = Pose().p('body', y=0.8 * S(t, FL)).r('body', x=12)
        return drift(pose, t, 1.4, lean=18)

    rest = idle(0.0)

    def storm(t):  # 浮き上がって竿ごと 2 回転する(皿が外へ振られる)
        ph, k = phase(t, mob, 'storm')
        if ph == 'wind':
            c = sm(k)
            return drift(Pose().p('body', y=-3.0 * c).r('body', y=-30 * c).r('pan_l', z=-20 * c).r('pan_r', z=20 * c), t)
        if ph == 'act':
            return drift(Pose().p('body', y=-3.0).r('body', y=-30 + 750 * k).r('pan_l', z=-45).r('pan_r', z=45), t, 2.0)
        r = 1 - sm(k)
        return drift(Pose().p('body', y=-3.0 * r).r('body', y=720).r('pan_l', z=-45 * r).r('pan_r', z=45 * r), t)

    a = {'idle': sample(4.8, idle), 'walk': sample(FL, walk, step=FL / 24)}
    a['slash'] = keyed(mob, 'slash', rest, P(body=(0, 45, 0), pan_r=(-20, 0, 35), pan_l=(0, 0, -10)),
                       P(body=(0, -55, 0), pan_r=(35, 0, -70), pan_l=(0, 0, 25)), hit=0.3)
    a['lunge'] = keyed(mob, 'lunge', rest, P(body=(-25, 0, 0), body_p=(0, -1.5, 3.0), tail=(30, 0, 0)),
                       P(body=(35, 0, 0), body_p=(0, 1.5, -6.0), tail=(-70, 0, 0), tail2=(-20, 0, 0)), hit=0.3)
    a['hook'] = keyed(mob, 'hook', rest, P(body=(-10, 0, 0), tail=(35, 0, 0)),
                      P(body=(12, 0, 0), tail=(-85, 0, 0), tail2=(-10, 0, 0), tail_s=(1.0, 2.2, 1.0)), hit=0.25)
    a['coins'] = keyed(mob, 'coins', rest, P(body=(0, 20, 0), pan_l=(0, 0, -35), beam=(0, 0, -8)),
                       P(body=(0, -15, 0), pan_l=(-30, 0, 80), beam=(0, 0, 10)), hit=0.3)
    a['weights'] = keyed(mob, 'weights', rest, P(body_p=(0, -7.0, 0), weight_l=(0, 0, -70), weight_r=(0, 0, 70), pan_l=(0, 0, -20), pan_r=(0, 0, 20)),
                         P(body_p=(0, 3.0, 0), weight_l=(0, 0, 15), weight_r=(0, 0, -15)), hit=0.15,
                         shake=lambda t: P(body=(0, 0, 2 * S(t, 0.12))))
    a['tilt'] = keyed(mob, 'tilt', rest, P(scale_post=(0, 0, -28), body=(0, 0, -10), pan_l=(0, 0, 18)),
                      P(scale_post=(0, 0, 28), body=(0, 0, 10), pan_r=(0, 0, -18)), hit=0.4)
    # 皿の z: 左の皿は - で外へ・+ で内へ、右の皿は逆。x は - で前へ
    a['collect'] = keyed(mob, 'collect', rest, P(pan_l=(30, 0, -55), pan_r=(30, 0, 55), body_p=(0, -3.0, 1.5), body=(-12, 0, 0)),
                         P(pan_l=(-35, 0, 56), pan_r=(-35, 0, -56), body_p=(0, 2.0, -3.0), body=(18, 0, 0)), hit=0.2,
                         shake=lambda t: P(scale_post=(0, 0, 3 * S(t, 0.15))))
    a['verdict'] = keyed(mob, 'verdict', rest, P(body=(-30, 0, 0), body_p=(0, -4.0, 2.5), head=(-15, 0, 0)),
                         P(body=(55, 0, 0), body_p=(0, 3.0, -4.0), head=(10, 0, 0)), hit=0.3)
    a['storm'] = sample(length(mob, 'storm'), storm, loop=False)
    a['roar'] = keyed(mob, 'roar', rest, P(body=(10, 0, 0)), P(body=(-14, 0, 0), pan_l=(0, 0, -40), pan_r=(0, 0, 40), head=(-20, 0, 0)), hit=0.25,
                      shake=lambda t: P(head=(0, 0, 3 * S(t, 0.12)), beam=(0, 0, 2 * S(t, 0.1))))

    def hold(pose, k):
        pose.p('body', y=1.0 * k).r('body', x=-6 * k)

    def collapse(pose, k, dead):
        # 浮く力が抜けて地面へ落ち、柱が傾いて皿が地に着く。息絶えると硬貨の光が消える
        c = sm(k)
        pose.p('body', y=10.0 * c).r('body', z=14 * c, x=6 * c)
        pose.r('pan_l', z=-25 * c).r('pan_r', z=25 * c).r('tail', x=60 * c).r('scale_post', z=-12 * c)
        pose.s('orbit', 1 - 0.9 * max(c, dead))
        return pose

    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', FL, FS, 0.0)], {}, {}


MOVES['tax_collector'] = {'slash': (14, 4, 14), 'lunge': (14, 5, 16), 'hook': (18, 8, 20), 'coins': (14, 6, 14), 'weights': (18, 24, 16),
                          'tilt': (16, 6, 18), 'collect': (30, 6, 30), 'verdict': (22, 8, 20), 'storm': (22, 30, 16), 'roar': (0, 30, 10)}
BOSS_SCALE['tax_collector'] = COLLECTOR_K * BOSS_GROW
MOBS['tax_collector'] = ((lambda: scale_model(collector_base(), COLLECTOR_K * BOSS_GROW)),
                         (lambda: scale_anims(collector_anims(), COLLECTOR_K * BOSS_GROW)), 'collect')
BOUNDS['tax_collector'] = (12, 9)


# ================================================================== 影の間の中ボス「影絵」(依頼者の指示 2026-11-19)
def shadow_puppet():
    """影絵(エルダの森に呑まれた神殿・影の間の中ボス。Lv17)。
    調べた事(2026-11 に Web で調査):
    - モチーフの実物 = ジャワの影絵芝居(ワヤン・クリ)の人形。水牛の革を薄く削いで細かく透かし彫りした平たい人形で、腕は肩と肘で曲がり、
      手に付いた細い操り棒で動かす。体の真ん中には太い主の棒。後ろから灯りを当てて白い幕に影を映す。顔は横向き(長い鼻・吊り目)、
      細く長い腕は膝まで届く。芝居の始めと終わりには「グヌンガン(カヨン)」= 生命の樹・聖なる山を表す木の葉の形の人形を幕の真ん中に立てる。
    - モンハンの近いモンスター = ナルガクルガ(闇に紛れる迅竜)。暗がりから素早く跳び、尾を叩きつけ、叩きつけの後は尾が地面に刺さって隙ができる。
      怒ると目が赤く光り、速くなる。考え方だけ借りる(闇の中では捉えにくく速い・大技の後に隙・光が見せる)。形・名前・絵は写さない。
    コンセプト(神殿で森の神に捧げた影絵の芝居。演者が絶えた後も、大樹の根が操り棒になって人形を動かし続けている。灯りの無い所では影だけになり、
    光を当てた時だけ人形の体を持つ): 黒い革の人形で、透かし彫りの穴が苔の光で淡く光る。背には体を食い破ってグヌンガン(生命の樹の葉の形)が生え、
    中に光る大樹の模様。両手と冠から上へ伸びる操り棒は、天井から垂れた大樹の根(人形を動かしているのは森)。
    骨: body > torso > neck > head > crown > rod_head、torso > gunungan、torso > arm_l/arm_r > fore_ > hand_ > rod_、body > skirt、body > leg_l/leg_r。
    平たい人形(厚み 1.2px)。床に伏せた影・壁に貼り付いた影の姿は Java の描画(client/mob/ShadowPuppetRenderer)で倒し・潰す。"""
    m = Model()
    LACE, SOLID, EYE, TREE, ROOT, MOSS, LACE2 = range(7)
    mats = {LACE: ('lace', (24, 18, 32)), SOLID: ('void', (14, 11, 20)), EYE: ('eye', (200, 255, 176)), TREE: ('glow', (150, 232, 120)),
            ROOT: ('wood', (78, 58, 40)), MOSS: ('flat', (70, 104, 46)), LACE2: ('lace', (34, 24, 40))}
    T = 0.6     # 板の厚みの半分
    body = m.part(m.root, (0, 2.0, 0), name='body')                    # 腰(地面から 22px)
    torso = m.part(body, (0, 0, 0), name='torso')
    # 胸(肩で広く、腰へ細る。縁は塗りつぶしの革)
    for i, (y0, w) in enumerate(((-16, 11), (-13, 10), (-10, 8.5), (-7, 7), (-4, 6))):
        m.box(torso, LACE if i % 2 == 0 else LACE2, -w / 2, y0, -T, w, 3, 2 * T)
    m.box(torso, SOLID, -5.6, -16.6, -T - 0.1, 11.2, 0.8, 2 * T + 0.2)      # 肩の線
    m.box(torso, SOLID, -3.2, -1.2, -T - 0.1, 6.4, 1.2, 2 * T + 0.2)        # 帯
    # 首飾り(三日月の形の透かし)
    for i, (x, y) in enumerate(((-3.5, -15.2), (-2, -14.2), (0, -13.8), (2, -14.2), (3.5, -15.2))):
        m.box(torso, SOLID, x - 0.7, y, -T - 0.2, 1.4, 1.0, 2 * T + 0.4)
    neck = m.part(torso, (0, -16, 0), name='neck')
    m.box(neck, SOLID, -1, -3, -T, 2, 3.2, 2 * T)
    head = m.part(neck, (0, -3, 0), name='head')
    # 横顔(右 = +x を向く): 額から長い鼻、細いあご、吊り目
    m.box(head, LACE, -3, -7, -T, 5, 7, 2 * T)
    m.box(head, SOLID, 2, -5.2, -T, 3.6, 1.0, 2 * T)                        # 鼻筋
    m.box(head, SOLID, 5.2, -4.8, -T, 1.4, 0.9, 2 * T)                      # 鼻先(長い)
    m.box(head, SOLID, 1.5, -2.2, -T, 2.6, 1.2, 2 * T)                      # 口とあご
    m.box(head, SOLID, 0.5, -1.0, -T, 2.2, 1.0, 2 * T)
    m.box(head, EYE, 0.6, -4.9, -T - 0.25, 2.2, 0.6, 2 * T + 0.5)          # 吊り目(光る)
    crown = m.part(head, (-0.5, -7, 0), name='crown')
    m.box(crown, LACE2, -3, -3, -T, 6, 3, 2 * T)
    m.box(crown, LACE, -2, -6, -T, 4, 3, 2 * T)
    m.box(crown, SOLID, -1, -8, -T, 2, 2, 2 * T)
    m.box(crown, TREE, -0.4, -9, -T - 0.1, 0.8, 1.2, 2 * T + 0.2)          # 冠の先の灯
    curl = m.part(crown, (-3, -2, 0), (0, 0, rad(-30)), name='curl')       # 後ろへ巻く髪飾り
    m.box(curl, LACE, -4, -1, -T, 4, 2, 2 * T)
    m.box(curl, SOLID, -5, 0, -T, 1.6, 3, 2 * T)
    # 冠から天井へ伸びる根(主の操り棒)
    rh = m.part(crown, (0, -9, 0), name='rod_head')
    m.box(rh, ROOT, -0.5, -12, -0.5, 1, 12, 1)
    rh2 = m.part(rh, (0, -12, 0), (0, 0, rad(8)), name='rod_head2')
    m.box(rh2, ROOT, -0.4, -12, -0.4, 0.8, 12, 0.8)
    m.box(rh2, ROOT, 0.3, -6, -0.3, 2.5, 0.6, 0.6)                          # 脇根
    m.box(rh, MOSS, -0.7, -4, -0.7, 1.4, 1.6, 1.4)
    # 背のグヌンガン(生命の樹の葉の形。体を食い破って生える)
    gn = m.part(torso, (0, -12, 1.4), name='gunungan')
    for i, (y0, w) in enumerate(((-2, 15), (-5, 14), (-8, 12.5), (-11, 10.5), (-14, 8), (-17, 5.5), (-20, 3), (-22, 1.4))):
        m.box(gn, LACE if i % 2 == 0 else LACE2, -w / 2, y0, -0.5, w, 3 if i < 7 else 2, 1.0)
    m.box(gn, SOLID, -7.6, 0.6, -0.6, 15.2, 0.8, 1.2)                       # 葉の付け根
    # 葉の中の光る大樹(幹・枝・根)
    m.box(gn, TREE, -0.5, -16, -0.7, 1.0, 16, 1.4)
    for y, w, rot_ in ((-13, 4, 25), (-9, 5.5, 20), (-5, 6, 12)):
        for sx in (1, -1):
            br = m.part(gn, (0, y, 0), (0, 0, rad(sx * rot_)))
            m.box(br, TREE, 0 if sx > 0 else -w, -0.4, -0.7, w, 0.8, 1.4)
    for sx in (1, -1):
        rt = m.part(gn, (0, 0, 0), (0, 0, rad(sx * -35)))
        m.box(rt, TREE, -0.35, 0, -0.7, 0.7, 3, 1.4)
    # 腕(肩・肘で曲がる細く長い腕。手の操り棒は天井から垂れた根)
    for sd, sx in (('l', 1), ('r', -1)):
        arm = m.part(torso, (sx * 5.2, -15.5, 0), (rad(-10), 0, rad(sx * -24)), name='arm_' + sd)
        m.box(arm, LACE2, -0.9, 0, -T, 1.8, 11, 2 * T)
        m.box(arm, SOLID, -1.1, 2.5, -T - 0.1, 2.2, 0.8, 2 * T + 0.2)      # 腕輪
        fore = m.part(arm, (0, 11, 0), (rad(-25), 0, rad(sx * 30)), name='fore_' + sd)
        m.box(fore, LACE, -0.7, 0, -T, 1.4, 11, 2 * T)
        m.box(fore, SOLID, -0.9, 9.2, -T - 0.1, 1.8, 0.8, 2 * T + 0.2)      # 手首の輪
        hand = m.part(fore, (0, 11, 0), name='hand_' + sd)
        m.box(hand, SOLID, -1, 0, -T, 2, 2, 2 * T)
        for i, fx in enumerate((-0.9, -0.2, 0.5)):                          # 長い指(先が反る)
            fg = m.part(hand, (fx, 2, 0), (0, 0, rad(-sx * (10 + 8 * i))))
            m.box(fg, SOLID, -0.3, 0, -T, 0.6, 3.2, 2 * T)
        th = m.part(hand, (sx * 0.9, 1.0, 0), (0, 0, rad(sx * 40)))
        m.box(th, SOLID, -0.3, 0, -T, 0.6, 2.0, 2 * T)
        rod = m.part(hand, (0, 1, 0), (0, 0, rad(sx * 6)), name='rod_' + sd)
        m.box(rod, ROOT, -0.4, -14, -0.4, 0.8, 14, 0.8)
        rod2 = m.part(rod, (0, -14, 0), (0, 0, rad(sx * -10)), name='rod2_' + sd)
        m.box(rod2, ROOT, -0.35, -14, -0.35, 0.7, 14, 0.7)
        m.box(rod2, ROOT, -2.6 if sx > 0 else 0.3, -9, -0.3, 2.3, 0.5, 0.6)
        m.box(rod, MOSS, -0.6, -6, -0.6, 1.2, 1.4, 1.2)
    # 腰布(裾が広がり、後ろが長い)
    skirt = m.part(body, (0, 0, 0), name='skirt')
    for i, (y0, x0, w) in enumerate(((0, -4.5, 9), (3, -5.2, 11), (6, -6, 13), (9, -6.6, 14))):
        m.box(skirt, LACE if i % 2 else LACE2, x0, y0, -T, w, 3, 2 * T)
    m.box(skirt, SOLID, -7.2, 11.4, -T - 0.1, 14.4, 0.8, 2 * T + 0.2)       # 裾の縁
    m.box(skirt, SOLID, -8.4, 7, -T, 2.0, 5, 2 * T)                          # 後ろへ垂れる裾(左 = 後ろ)
    # 脚(横向きの足。両足とも顔と同じ +x を向く)
    for sd, sx, fx in (('l', 1, 1.4), ('r', -1, -1.6)):
        leg = m.part(body, (fx, 12, 0), name='leg_' + sd)
        m.box(leg, SOLID, -0.9, 0, -T, 1.8, 8, 2 * T)
        m.box(leg, SOLID, -1.0, 8, -T, 4.2, 2, 2 * T)                         # 足(前 = +x)
        m.box(leg, LACE2, -1.1, 2, -T - 0.05, 2.2, 1.0, 2 * T + 0.1)          # 足首の飾り
    return m, mats, 18.0, []


SHADOW_SHADE = (72, 42, 108, 255)


def shadow_puppet_anims():
    """影絵の動き。操り棒(根)に吊られた人形の動き: 腕は肩と肘だけで回り、手が棒に引かれて上がる。体は揺れ、足はほとんど浮いて滑る。
    技: grasp(影の手。両腕を振り上げ、三度床を掻く)・stitch(影縫い。片腕を引いて前へ突き出す)・sweep(壁の腕。壁から片腕を大きく伸ばして薙ぐ)・
    snuff(吹き消し。頭を突き出して吹く)・beast(影絵の狼。両手を合わせて狼の影を作り、身を投げて跳ぶ)・swat(払い。光の中で片腕を払う)・咆哮。"""
    mob = 'shadow_puppet'
    # 影の時の淡い光の絵(_shade: 体のある所を薄い紫に塗る。Java の ShadowPuppetRenderer が足して描き、夜の床でも影の輪郭が見える)
    from PIL import Image
    import numpy as np
    tex = os.path.join(ASSETS, 'textures/entity', mob + '.png')
    if os.path.exists(tex):
        t_ = np.array(Image.open(tex).convert('RGBA'))
        sh = np.zeros_like(t_)
        on = t_[:, :, 3] > 0
        sh[on] = SHADOW_SHADE
        Image.fromarray(sh, 'RGBA').save(os.path.join(ASSETS, 'textures/entity', mob + '_shade.png'), optimize=True)
    # 動きの回転 x の向き: 正 = 上へ伸びる骨(体・頭)が前へ傾く、負 = 下へ垂れる骨(腕・脚)が前へ振れる

    def base(t, amp=1.0):
        p = Pose().p('body', y=0.8 * amp * S(t, 2.6)).r('torso', z=3 * amp * S(t, 5.2))
        p.r('head', z=4 * amp * S(t, 3.4, ph=0.2)).r('gunungan', z=-2.5 * amp * S(t, 4.1))
        p.r('arm_l', z=10 * amp * S(t, 2.6)).r('fore_l', z=-14 * amp * S(t, 2.6, ph=0.15))
        p.r('arm_r', z=-10 * amp * S(t, 2.6, ph=0.5)).r('fore_r', z=14 * amp * S(t, 2.6, ph=0.65))
        p.r('rod_l', z=-6 * amp * S(t, 2.6)).r('rod_r', z=6 * amp * S(t, 2.6, ph=0.5))
        p.r('rod_head', z=3 * amp * S(t, 3.1)).r('skirt', z=-2 * amp * S(t, 2.6, ph=0.3))
        return p

    def idle(t):
        return base(t)

    # 滑り: 周期 1.2 秒・進む距離 40px(足はほとんど地面に着かない)
    WL, WS = 1.2, 40.0
    def walk(t):
        p = base(t, 0.6).r('body', x=8).r('skirt', x=-10 + 4 * S(t, WL))
        p.r('leg_l', x=14 * S(t, WL)).r('leg_r', x=-14 * S(t, WL))
        p.r('arm_l', x=-18 * S(t, WL)).r('arm_r', x=18 * S(t, WL))
        return p.p('body', y=-1.0 - 0.6 * abs(S(t, WL)))

    def ph(t, mv):
        p_, k_ = phase(t, mob, mv)
        if p_ == 'wind': return sm(k_), 0.0, 0.0
        if p_ == 'act': return 1.0, k_, 0.0
        return 1.0, 1.0, sm(k_)

    def grasp(t):    # 両腕を高く振り上げ、三度床へ掻き下ろす
        w, a, r = ph(t, 'grasp')
        up = w * (1 - r)
        claw = 0.0 if a <= 0 or r > 0 else abs(math.sin(math.pi * 3 * a))
        p = base(t, 0.3).r('arm_l', z=150 * up - 120 * claw, x=-30 * claw).r('arm_r', z=-150 * up + 120 * claw, x=-30 * claw)
        p.r('fore_l', z=-30 * up + 40 * claw).r('fore_r', z=30 * up - 40 * claw)
        return p.r('torso', x=-6 * up + 20 * claw).r('head', x=-10 * up + 14 * claw).s('gunungan', 1 + 0.15 * up)

    def stitch(t):   # 右腕を後ろへ引いて、針を刺すように前の床へ突き出す
        w, a, r = ph(t, 'stitch')
        pull = w * (1 - a)
        jab = sm(a / 0.4) * (1 - r)
        p = base(t, 0.2).r('arm_r', x=50 * pull - 95 * jab, z=-10 * pull).r('fore_r', x=30 * pull - 20 * jab)
        return p.r('torso', y=-20 * pull + 25 * jab, x=12 * jab).r('arm_l', z=40 * jab)

    def sweep(t):    # 壁から左腕を大きく伸ばし、部屋を横切って薙ぐ
        w, a, r = ph(t, 'sweep')
        p = base(t, 0.2).s('arm_l', (1.0, 1 + 0.9 * w * (1 - r), 1.0)).s('fore_l', (1.0, 1 + 0.9 * w * (1 - r), 1.0))
        swing = -70 + 140 * sm(a)
        p.r('arm_l', x=-80 * w * (1 - r), y=swing * w * (1 - r), z=20 * w * (1 - r))
        return p.r('torso', y=-15 * w * (1 - a) + 20 * a * (1 - r)).r('head', x=-12 * w * (1 - r))

    def snuff(t):    # 首を突き出し、頬をふくらませて(冠が揺れて)吹く
        w, a, r = ph(t, 'snuff')
        blow = math.sin(math.pi * a) if a > 0 and r <= 0 else 0.0
        p = base(t, 0.4).r('neck', x=20 * w * (1 - r)).r('head', x=14 * w * (1 - r) + 10 * blow).p('head', z=-1.5 * blow)
        return p.r('crown', x=-14 * blow).r('curl', z=-20 * blow).r('torso', x=10 * w * (1 - r))

    def beast(t):    # 両手を胸の前で重ね(狼の影)、身を低くしてから前へ身を投げる
        w, a, r = ph(t, 'beast')
        lunge = sm(a / 0.5) * (1 - r)
        p = base(t, 0.2).r('arm_l', x=-80 * w * (1 - r), z=-20 * w * (1 - r)).r('arm_r', x=-80 * w * (1 - r), z=20 * w * (1 - r))
        p.r('fore_l', x=-30 * w * (1 - r)).r('fore_r', x=-30 * w * (1 - r))
        p.r('body', x=18 * w * (1 - r) + 20 * lunge).p('body', y=2.0 * w * (1 - a), z=-4 * lunge)
        return p.r('leg_l', x=-30 * lunge).r('leg_r', x=30 * lunge).r('head', x=-12 * lunge)

    def swat(t):     # 光の中で、右腕を横に払う
        w, a, r = ph(t, 'swat')
        p = base(t, 0.2).r('arm_r', z=-90 * w * (1 - a) + 60 * sm(a) * (1 - r), y=-60 * sm(a) * (1 - r)).r('fore_r', z=20 * w * (1 - r))
        return p.r('torso', y=-15 * w * (1 - a) + 25 * sm(a) * (1 - r))

    def roar(t):     # 腕を広げ、頭をそらして、背の葉が大きく開く
        w, a, r = ph(t, 'roar')
        pulse = math.sin(math.pi * a)
        p = base(t, 0.3).r('arm_l', z=110 * pulse).r('arm_r', z=-110 * pulse).r('head', x=-25 * pulse).r('neck', x=-10 * pulse)
        return p.s('gunungan', 1 + 0.3 * pulse).r('torso', x=-8 * pulse)

    def hold(pose, k_):
        pose.r('arm_l', z=20 * k_).r('arm_r', z=-20 * k_).r('head', x=10 * k_)

    def collapse(pose, k_, dead):
        # 操り棒の根が緩み、糸の切れた人形のように腰から折れて膝を突き、腕と頭が垂れる
        c = sm(k_)
        pose.p('body', y=-8 * c).r('body', x=6 * c).r('torso', x=12 * c).r('head', x=16 * c + 10 * dead).r('neck', x=6 * c)
        pose.r('arm_l', z=-6 * c, x=-10 * c).r('arm_r', z=6 * c, x=-10 * c).r('fore_l', z=10 * c).r('fore_r', z=-10 * c)
        pose.r('leg_l', x=80 * c).r('leg_r', x=70 * c).r('skirt', x=10 * c)
        pose.r('rod_l', z=30 * c * (1 + dead)).r('rod_r', z=-30 * c * (1 + dead)).r('rod_head', z=20 * c * (1 + dead))
        return pose.s('gunungan', 1 - 0.3 * dead)

    a = {'idle': sample(5.2, idle), 'walk': sample(WL, walk, step=WL / 24)}
    for mv, fn in (('grasp', grasp), ('stitch', stitch), ('sweep', sweep), ('snuff', snuff), ('beast', beast), ('swat', swat), ('roar', roar)):
        a[mv] = sample(length(mob, mv), fn, loop=False)
    a.update(reactions(hold=hold, collapse=collapse))
    return a, [gait_entry('walk', WL, WS, 0.0)], {}, {}


MOVES['shadow_puppet'] = {'grasp': (14, 24, 12), 'stitch': (12, 6, 12), 'sweep': (18, 8, 16), 'snuff': (6, 14, 8), 'beast': (16, 10, 14),
                          'swat': (8, 4, 12), 'roar': (0, 30, 10)}
MOBS['shadow_puppet'] = (shadow_puppet, shadow_puppet_anims, 'grasp')
BOUNDS['shadow_puppet'] = (3, 5)
BOSS_SCALE['shadow_puppet'] = BOSS_GROW
MOBS['shadow_puppet'] = ((lambda f: lambda: scale_model(f(), BOSS_GROW))(shadow_puppet), (lambda f: lambda: scale_anims(f(), BOSS_GROW))(shadow_puppet_anims), 'grasp')
BOUNDS['shadow_puppet'] = tuple(int(math.ceil(v * BOSS_GROW)) for v in BOUNDS['shadow_puppet'])


# ================================================================== 変身型デザリアの獣(依頼者の指示 2026-11-23: 理論書 docs/ref/monster_theory.md の通りに作り直す)
# 共通のコンセプト: 願いを宿した人が、その願いに体を明け渡して獣へ転じた姿。人の体を食い破って、願いの光が結晶になって噴き出す。
# 絵は色の無い明るさで作り、描く時に願いの色を掛ける(client/fx/MorphBeastRenderer。召喚型の獣と同じ)。光る芯は _glowmask。
# 技はプレイヤーの技(当たりはサーバーで即時。desaria/morph/Morphs)なので、理論書 5.2 の溜めの下限(敵の技を避ける時間)は当てはまらない。
# 動きは見せるだけ: 溜めは短く(2〜6 tick)、振りは 2〜3 tick、見得を 4 tick 以上残す(5.1)。
# 歩きは持ち主(プレイヤー)の速さで歩容を選ぶ(mob/Gaits と同じ表。歩き 4.3・走り 5.6 ブロック/秒 + 獣の速さの増し)。
MORPH_WOLF_K = 1.35      # 平原狼(肩の高さ 0.875)の 1.35 倍 = 肩の高さ約 1.18 ブロック(大きな狼。人の背丈より低く、人が乗り移って違和感の無い大きさ)


def morph_wolf_base():
    """変身型の狼(願いの狼)。
    実物(gen_mobs.py の冒頭と wolf() の調査をそのまま使う): 肩の高さ 80〜85cm、脚が長く胸は深い、首は太く毛が長い。ふだんは速歩、追う時は回転襲歩。
    骨組みの型 = 獣型(理論書 3.1)。大きさの倍率 k = 0.875 × 1.35 ÷ 0.61(実物の犬)= 1.94、時間の倍率 √k = 1.39(歩容は持ち主の速さで選び、再生の速さを合わせる)。
    借りた考え(形・名前は写さない): モンスターハンターの雷狼竜は、遠吠えで背の甲殻に雷光虫を集めて「溜めた状態」に変わり、背が光って開く。
    → 遠吠え(howl)で背の光の刃が立ち上がる姿勢を見せる。群れ(pack)は、分かれた光の尾がそれぞれ幻の狼になる、という読み方にする。
    ありえない体(コンセプト「願いに体を明け渡す」から): 首から肩の鬣が願いの光の刃の列に置き換わり(後ろへ寝る)、尾は根元で 3 本の光の尾に裂け、
    前腕は肘から先が結晶の鞘に覆われ、指先は結晶の爪になる。光る所は鬣の芯・3 本の尾の芯・爪の付け根・目。
    看板の部位(理論書 3.5): 3 本の尾 = 群れ(pack)の出どころ、前腕の結晶の鞘 = 引き裂き(maul)の出どころ。
    理論書 2.1: 新しく足す箱は全部 1 単位以上、細部は絵。"""
    m, mats, hy, decals = wolf(morph=True)
    FUR, PALE, DARK, NOSE, EYE, TOOTH = range(6)
    ICE, ICE_DK, GLOW = 8, 9, 10
    # 色の無い明るさ(願いの色を掛ける)。毛は明るい灰、結晶は白に近い、芯は白(光る)
    mats.update({FUR: ('fur', (196, 198, 206)), PALE: ('fur', (232, 234, 240)), DARK: ('fur', (128, 130, 146)), EYE: ('eye', (255, 255, 255)),
                 ICE: ('crystal', (236, 238, 255)), ICE_DK: ('crystal', (178, 182, 220)), GLOW: ('glow', (255, 255, 255))})
    P = _parts(m)
    chest, loin, neck, head = P['chest'], P['loin'], P['neck'], P['head']
    # 鬣 = 光の刃の列(首 3 対・肩 4 対。後ろへ 50 度寝る。根元は結晶、先は細く、芯が光る)
    def blade(bone, x, z, L, w, lean, roll):
        b1 = m.part(bone, (x, -2.0, z), (rad(-lean), 0, rad(roll)))
        m.box(b1, ICE_DK, -w / 2, -L * 0.55, -w / 2, w, L * 0.55, w)
        m.box(b1, GLOW, -0.5, -L * 0.5, -0.5, 1, L * 0.45, 1)
        b2 = m.part(b1, (0, -L * 0.55, 0), (rad(-12), 0, 0))
        m.box(b2, ICE, -max(1.0, w * 0.6) / 2, -L * 0.45, -0.5, max(1.0, w * 0.6), L * 0.45, 1)
    for i, (z, L) in enumerate(((-4.0, 5.0), (-2.4, 6.5), (-0.8, 7.0))):
        for sx in (-1, 1): blade(neck, sx * 1.0, z, L, 2.0, 42, sx * 16)
    for i, (z, L) in enumerate(((-7.6, 9.0), (-5.8, 8.0), (-4.0, 6.5), (-2.2, 5.0), (-0.4, 3.5))):
        for sx in (-1, 1): blade(chest, sx * 1.2, z + 0.0, L, 2.0, 40 + i * 4, sx * 20)
    # 尾 = 根元で 3 本に裂ける。真ん中は元の尾の骨(tail2・tail3)を光の尾にし、左右の 2 本は tail1 から分かれて外へ開く
    for bone in (P['tail2'], P['tail3']):
        bone.cubes = []
    m.box(P['tail2'], ICE_DK, -1.0, -1.0, 0, 2, 2, 4)
    m.box(P['tail2'], GLOW, -0.5, -0.5, 0.5, 1, 1, 3)
    m.box(P['tail3'], ICE, -1.0, -1.0, 0, 2, 2, 4)
    m.box(P['tail3'], GLOW, -0.5, -0.5, 0, 1, 1, 5)
    for sx in (-1, 1):
        side = m.part(P['tail1'], (sx * 0.6, 0, 3.0), (rad(10), sx * rad(26), 0), name='tail_side_' + ('l' if sx > 0 else 'r'))
        m.box(side, ICE_DK, -1.0, -1.0, 0, 2, 2, 4)
        m.box(side, GLOW, -0.5, -0.5, 0.5, 1, 1, 3)
        tip = m.part(side, (0, 0, 4.0), (rad(14), sx * rad(8), 0), name='tail_side_tip_' + ('l' if sx > 0 else 'r'))
        m.box(tip, ICE, -1.0, -1.0, 0, 2, 2, 3)
        m.box(tip, GLOW, -0.5, -0.5, 0, 1, 1, 4)
    # 前腕の結晶の鞘と、指先の結晶の爪(前へ 3 本)
    for s in ('l', 'r'):
        fa, paw = P['forearm_f' + s], P['paw_f' + s]
        m.box(fa, ICE_DK, -1.5, 0.5, -1.5, 3, 4, 3)
        m.box(fa, GLOW, -1.0, 1.0, -1.6, 2, 1, 1)
        for i, x in enumerate((-1.0, 0.0, 1.0)):
            c = m.part(paw, (x * 0.8, 0.3, -2.2), (rad(-25), 0, 0))
            m.box(c, ICE, -0.5, -0.5, -2.0, 1, 1, 2)
    decals += [(GLOW, head, -2.6, -1.7, -4.25, 1.2, 1.0, 0.3), (GLOW, head, 1.4, -1.7, -4.25, 1.2, 1.0, 0.3),
               (ICE_DK, head, -0.5, -2.7, -3.5, 1, 0.4, 3)]                  # 額の筋
    return m, mats, hy, decals


def morph_wolf_anims():
    """変身型の狼の動き。歩き・速歩・襲歩・全力の襲歩・反応は平原狼の動き(wolf_anims。足を地面に固定、滑りを検査)をそのまま使う。
    噛みつき(通常攻撃)= bite、跳びかかり = lunge、遠吠え = howl。引き裂き(maul)と群れ(pack)をここで足す。
    引き裂き: 前のめりに後ろ脚で立ち上がりかけ(溜め 3)、結晶の鞘の前腕を左右から振り下ろす(振り 2 + 見得 4)、四つ足に戻る。
    群れ: 低く構えて 3 本の尾を扇に開き(溜め 6)、尾を前へ振り出して幻の狼を放つ(発動の間 尾は開いたまま)、尾を畳む。"""
    a, gaits, checks, pts = wolf_anims('morph_wolf', morph_wolf_base)
    q = Quad(Skel(morph_wolf_base()[0]))
    mob = 'morph_wolf'

    def maul(t):
        ph, k = phase(t, mob, 'maul')
        if ph == 'wind': up, swipe = sm(k), 0.0
        elif ph == 'act': up, swipe = 1.0 - 0.6 * sm(min(1, k * 2.5)), sm(min(1, k * 2.5))
        else: up, swipe = 0.4 * (1 - sm(k)), 1 - sm(k)
        pose = q.trunk(Pose(), dy_f=4.5 * up - 1.5 * swipe, dy_h=-1.2 * up, df=-1.0 * up + 2.0 * swipe)
        c0 = q.contact0
        lift = {'fl': (c0['fl'][0] + 2.0 * up + 3.0 * swipe, 5.0 * up * (1 - swipe) + 0.0), 'fr': (c0['fr'][0] + 1.5 * up + 3.5 * swipe, 5.5 * up * (1 - swipe))}
        q.place(pose, lift, {'fl': 0.5 * up, 'fr': 0.5 * up})
        pose.r('neck', x=-18 * up + 20 * swipe).r('head', x=10 * up - 8 * swipe).r('jaw', x=30 * up)
        pose.r('ear_l', x=-30 * up).r('ear_r', x=-30 * up)
        pose.r('tail1', x=20 * up)
        return pose

    def pack(t):
        ph, k = phase(t, mob, 'pack')
        if ph == 'wind': c, fan = sm(k), sm(k)
        elif ph == 'act': c, fan = 1.0, 1.0
        else: c, fan = 1 - sm(k), 1 - sm(k)
        pose = q.trunk(Pose(), dy_f=-2.0 * c, dy_h=-1.0 * c, df=-0.8 * c)
        q.place(pose)
        pose.r('neck', x=14 * c).r('head', x=-8 * c).r('jaw', x=18 * c)
        pose.r('ear_l', x=-30 * c).r('ear_r', x=-30 * c)
        pose.r('tail1', x=30 * fan).r('tail2', x=10 * fan)
        pose.r('tail_side_l', y=40 * fan, x=-10 * fan).r('tail_side_r', y=-40 * fan, x=-10 * fan)
        pose.r('tail_side_tip_l', y=15 * fan).r('tail_side_tip_r', y=-15 * fan)
        return pose

    a['maul'] = sample(length(mob, 'maul'), maul, loop=False)
    a['pack'] = sample(length(mob, 'pack'), pack, loop=False)
    return scale_anims((a, gaits, checks, pts), MORPH_WOLF_K)


MOVES['morph_wolf'] = {'bite': (2, 3, 5), 'lunge': (3, 6, 6), 'howl': (6, 14, 4), 'maul': (3, 6, 6), 'pack': (6, 8, 6)}
MOBS['morph_wolf'] = ((lambda: scale_model(morph_wolf_base(), MORPH_WOLF_K)), morph_wolf_anims, 'maul')
BOUNDS['morph_wolf'] = (3, 3)


def morph_ape_base():
    """変身型の大猿(願いの大猿。前の熊を置き換え: 依頼者の指示 2026-11-24「熊と猛獣が被る」→ 大猿(腕で戦う))。模型は実際の大きさ(倍率 1)。肩の高さ 22px = 1.375 ブロック。
    実物(ゴリラ): 前肢が後肢より長く、拳の指の背(第 2 節)を地に着けて歩く(ナックル歩行)ので肩が腰より高い。胸と肩と腕が非常に厚く、首は短く頭は肩に埋まる。
    雄は頭頂に骨の稜(矢状稜)があり額が突き出る。立ち上がって胸を叩く。
    歩き方(2026-11-24 に Web で調査): 霊長類はふつう対角順序・対角対の歩き(左後 → 右前 → 右後 → 左前)を使うが、類人猿は好みが無く、
    対角順序と側方順序の間を行き来する(動物園のゴリラ 13 頭などの計測)。速い時は襲歩。→ 歩きは対角順序(霊長類らしさを見せる)、走りは襲歩。
    骨組みの型 = 獣型(理論書 3.1)の前後の脚の長さを入れ替えた物。大きさの倍率 k = 1.375 ÷ 1.4(ゴリラの拳で立った肩の高さ約 1.4m)≒ 1。
    借りた考え(形・名前は写さない): モンスターハンターの牙獣の大猿たちは、両腕を地面に着けて構えてから跳びかかり、掴んで叩きつける。
    岩の腕の牙獣は、腕に宿した物を投げたり殴りつけたりして、腕が武器だと一目で分かる。
    ありえない体(コンセプト「願いに体を明け渡す」・腕で戦う): 肩甲骨の所から背中を割って、願いの結晶でできた大きな第二の腕が 2 本生える
    (休む時は背に沿って畳む。掴み投げと岩投げの時に開いて前へ伸びる)。頭頂の稜は結晶の冠に置き換わる。
    看板の部位(3.5): 背の結晶の腕 = 掴み投げ(grab)と岩投げ(rock)の出どころ、拳 = 通常攻撃と跳び乗り。新しく足す箱は全部 1 単位以上(2.1)。"""
    m = Model()
    FUR, PALE, DARK, SKIN, EYE, TOOTH, ICE, ICE_DK, GLOW = range(9)
    mats = {FUR: ('fur', (150, 148, 156)), PALE: ('fur', (206, 206, 214)), DARK: ('fur', (96, 94, 104)), SKIN: ('skin', (120, 118, 130)),
            EYE: ('eye', (255, 255, 255)), TOOTH: ('bone', (236, 232, 220)), ICE: ('crystal', (236, 238, 255)), ICE_DK: ('crystal', (176, 180, 218)),
            GLOW: ('glow', (255, 255, 255))}
    body = m.part(m.root, (0, 8.75, 0), name='body')
    chest = m.part(body, (0, 0, 0), name='chest')
    loin = m.part(body, (0, 0, 0), name='loin')
    m.box(chest, FUR, -6, -6, -8, 12, 10, 9)              # 厚い胸と肩
    m.box(chest, PALE, -5, -7, -6, 10, 2, 7)              # 背の銀の毛(雄)
    m.box(chest, SKIN, -4, 3, -8.2, 8, 1, 6)              # 胸の皮
    m.box(loin, FUR, -4.5, -3.5, 1, 9, 7, 7)              # 腰(肩より低く小さい)
    for s, sx in (('l', 1), ('r', -1)):
        sc = m.part(chest, (sx * 5.5, -3.0, -5.0), (rad(-10), 0, 0), name='scapula_f' + s)
        m.box(sc, FUR, -2, -2, -2.5, 4, 5, 5)
        arm = m.part(sc, (0, 3.0, 0), (rad(38), 0, 0), name='arm_f' + s)
        m.box(arm, FUR, -2.25, -0.5, -2.25, 4.5, 9.5, 4.5)  # 上腕(太く長い)
        fa = m.part(arm, (0, 9.0, 0), (rad(-55), 0, 0), name='forearm_f' + s)
        m.box(fa, FUR, -2, 0, -2, 4, 7, 4)
        pa = m.part(fa, (0, 6.9, 0), (rad(-4), 0, 0), name='pastern_f' + s)
        m.box(pa, SKIN, -2, 0, -2, 4, 1.5, 4)
        paw = m.part(pa, (0, 1.4, 0), (0, 0, 0), name='paw_f' + s)
        m.box(paw, SKIN, -2.25, -2.0, -2.5, 4.5, 2, 4)      # 拳(指の背で立つ)
        th = m.part(loin, (sx * 3.2, 0.0, 5.0), (rad(-30), 0, 0), name='thigh_h' + s)
        m.box(th, FUR, -2, -1, -2.5, 4, 8, 5)
        sh = m.part(th, (0, 7.0, 0), (rad(48), 0, 0), name='shin_h' + s)
        m.box(sh, DARK, -1.75, 0, -1.75, 3.5, 8, 3.5)
        hk = m.part(sh, (0, 8.0, 0), (rad(-18), 0, 0), name='hock_h' + s)
        m.box(hk, DARK, -1.75, 0, -1.75, 3.5, 1.5, 3.5)
        paw = m.part(hk, (0, 1.4, 0), (0, 0, 0), name='paw_h' + s)
        m.box(paw, SKIN, -2, -2.0, -4.0, 4, 2, 5.5)         # 足の裏(長い)
    neck = m.part(chest, (0, -2.0, -8.0), (rad(-4), 0, 0), name='neck')
    m.box(neck, FUR, -3, -2.5, -2, 6, 5, 3)
    head = m.part(neck, (0, 0.0, -2.0), (rad(4), 0, 0), name='head')
    m.box(head, FUR, -3.5, -3.5, -4.5, 7, 7, 5)
    m.box(head, SKIN, -3, -0.5, -5.5, 6, 4, 2)            # 顔
    m.box(head, DARK, -3.5, -2.5, -5.5, 7, 1.5, 1.5)      # 突き出た眉
    for sx in (-1, 1):
        ear = m.part(head, (sx * 3.6, -1.0, -2.0), name='ear_' + ('l' if sx > 0 else 'r'))
        m.box(ear, SKIN, -0.5, -1, -0.5, 1, 2, 1)
    jaw = m.part(head, (0, 2.6, -4.0), name='jaw')
    m.box(jaw, SKIN, -2.5, 0, -2.0, 5, 1.5, 2.5)
    t1 = m.part(loin, (0, -2.0, 8.0), (rad(-40), 0, 0), name='tail1')
    m.box(t1, FUR, -1, -1, 0, 2, 2, 1)
    # 頭頂の結晶の冠(矢状稜の置き換え)
    for i, (z, h) in enumerate(((-3.5, 3.0), (-2.0, 4.0), (-0.5, 3.0))):
        m.box(head, ICE_DK, -1, -3.5 - h, z, 2, h, 1.5)
    m.box(head, GLOW, -0.5, -7.0, -2.0, 1, 3, 1)
    # 背の結晶の第二の腕(肩甲骨から生える。休む時は背に沿って後ろへ畳む)
    for s, sx in (('l', 1), ('r', -1)):
        root = m.part(chest, (sx * 3.0, -6.5, -4.0), (rad(-75), 0, sx * rad(-14)), name='garm_' + s)
        m.box(root, ICE_DK, -1.5, -7, -1.5, 3, 7, 3)
        m.box(root, GLOW, -0.5, -6, -1.6, 1, 5, 1)
        fore = m.part(root, (0, -7.0, 0), (rad(160), 0, 0), name='gfore_' + s)
        m.box(fore, ICE, -1.5, -7, -1.5, 3, 7, 3)
        m.box(fore, GLOW, -0.5, -6, 1.6, 1, 5, 0.0 + 1)
        fist = m.part(fore, (0, -7.0, 0), name='gfist_' + s)
        m.box(fist, ICE_DK, -2.5, -4, -2.5, 5, 4, 5)
        for x in (-1.5, 0.0, 1.5):
            m.box(fist, ICE, x - 0.5, -5.5, -2.5, 1, 1.5, 1)
    decals = [(GLOW, head, -2.4, -1.4, -5.75, 1.2, 0.8, 0.3), (GLOW, head, 1.2, -1.4, -5.75, 1.2, 0.8, 0.3),
              (DARK, head, -1.5, 1.2, -5.75, 3, 0.6, 0.3), (TOOTH, jaw, -1.5, 0.1, -2.2, 3, 0.6, 0.3)]
    return m, mats, 12.0, decals


def morph_ape_anims():
    """変身型の大猿の動き。歩き = 対角順序の 4 拍(左後 → 右前 → 右後 → 左前)、接地率 0.65、周期 1.0 秒。体は拳の側が高く、肩が左右に揺れる。
    走り = 回転襲歩(左前 → 右前 → 右後 → 左後)、接地率 0.35、周期 0.6 秒。
    技(通常攻撃 = punch、技 = grab・leap・hurl・beat)。プレイヤーの技なので溜めは短い。
    殴り: 片腕を振りかぶって前へ打つ。掴み投げ: 背の結晶の腕を前へ開いて掴み(溜め)、頭の上を越えて後ろへ投げる。跳び乗り: 拳で地を押して跳び、両拳で落ちる。
    岩投げ: 背の結晶の腕を頭の上へ振りかぶり、前へ投げ下ろす。胸叩き: 後ろ脚で立ち上がり、両の拳で胸を交互に叩いて吠える。"""
    mob = 'morph_ape'
    q = Quad(Skel(morph_ape_base()[0]))

    def head(pose, neck=0.0, jaw=0.0, yaw=0.0):
        return pose.r('neck', x=neck, y=yaw * 0.5).r('head', x=-neck * 0.5, y=yaw * 0.5).r('jaw', x=jaw)

    def garms(pose, open_=0.0, lift=0.0):
        """背の結晶の腕: open_ = 前へ開く(0..1)、lift = 頭の上へ振りかぶる(0..1)。"""
        for s, sx in (('l', 1), ('r', -1)):
            pose.r('garm_' + s, x=165 * open_ + 75 * lift, z=sx * 20 * open_).r('gfore_' + s, x=-160 * max(open_, lift))
        return pose

    def idle(t):
        br = S(t, 3.2)
        pose = q.trunk(Pose(), dy_f=0.2 * br, dy_h=0.08 * br)
        q.place(pose)
        look = kp(t % 6.4, [(0, 0.0), (1.4, 0.0), (2.0, -16.0), (3.4, -16.0), (4.0, 0.0), (6.4, 0.0)])
        head(pose, neck=2 + 1.2 * br, yaw=look)
        garms(pose, 0.05 + 0.03 * br)
        return pose

    def walk_extra(pose, p):
        head(pose, neck=6 + 2 * math.cos(4 * math.pi * p), yaw=3 * math.sin(2 * math.pi * p))
    WL, WS, WD = 1.0, 18.0, 0.65
    walk = q.gait(WL, WS, WD, {'hl': 0.0, 'fr': 0.25, 'hr': 0.5, 'fl': 0.75},
                  lambda p: dict(dy_h=0.4 * math.cos(4 * math.pi * (p - WD / 2)), dy_f=0.4 * math.cos(4 * math.pi * (p - 0.25 - WD / 2))),
                  lift=(2.6, 2.0), shift=(0.0, 0.0), extra=walk_extra, flexf=45, flexh=35)

    def gallop_extra(pose, p):
        head(pose, neck=0)
    GL, GS, GD = 0.60, 36.0, 0.35
    gallop = q.gait(GL, GS, GD, {'fl': 0.0, 'fr': 0.14, 'hr': 0.55, 'hl': 0.68},
                    lambda p: dict(dy_f=-1.0 * math.cos(2 * math.pi * (p - 0.07 - GD / 2)), dy_h=-1.0 * math.cos(2 * math.pi * (p - 0.6 - GD / 2)),
                                   flex=6 * math.cos(2 * math.pi * (p - 0.5)), dy=-1.4),
                    lift=(3.2, 2.8), shift=(-1.0, 1.0), extra=gallop_extra, flexf=70, flexh=50)

    def rear(pose, up):
        c0 = q.contact0
        q.trunk(pose, dy_f=11.0 * up, dy_h=-1.0 * up, df=-3.0 * up)
        q.place(pose, {'fl': (c0['fl'][0] - 3.0 * up, 9.0 * up), 'fr': (c0['fr'][0] - 3.0 * up, 9.0 * up)}, {'fl': 0.5 * up, 'fr': 0.5 * up})
        return pose

    def punch(t):
        ph, k = phase(t, mob, 'punch')
        if ph == 'wind': c, sw = sm(k), 0.0
        elif ph == 'act': c, sw = 1.0, sm(min(1, k * 2.5))
        else: c, sw = 1 - sm(k), 1 - sm(k)
        c0 = q.contact0
        pose = q.trunk(Pose(), dy_f=1.2 * c, df=-1.0 * c + 3.0 * sw)
        q.place(pose, {'fr': (c0['fr'][0] - 2.0 * c + 7.0 * sw, 5.0 * c * (1 - sw) + 3.0 * sw)}, {'fr': 0.6 * c})
        pose.r('chest', y=-12 * c + 18 * sw)
        head(pose, neck=-6 * c + 6 * sw, jaw=18 * c)
        return pose

    def grab(t):
        ph, k = phase(t, mob, 'grab')
        if ph == 'wind': o, th = sm(k), 0.0
        elif ph == 'act': o, th = 1.0 - sm(k), sm(k)
        else: o, th = 0.0, 1 - sm(k)
        pose = q.trunk(Pose(), dy_f=2.0 * o + 3.0 * th, df=-1.0 * th)
        q.place(pose)
        arc = math.sin(math.pi * th)
        for s, sx in (('l', 1), ('r', -1)):
            pose.r('garm_' + s, x=165 * o + 75 * arc, z=sx * 20 * o).r('gfore_' + s, x=-160 * max(o, 0.5 * arc))
        head(pose, neck=-10 * o - 14 * th, jaw=24 * o)
        return pose

    def leap(t):
        ph, k = phase(t, mob, 'leap')
        if ph == 'wind': crouch, fly, land = sm(k), 0.0, 0.0
        elif ph == 'act': crouch, fly, land = 0.0, math.sin(math.pi * k), sm(k)
        else: crouch, fly, land = 0.0, 0.0, 1 - sm(k)
        c0 = q.contact0
        pose = q.trunk(Pose(), dy_f=-2.5 * crouch + 3.0 * fly - 2.0 * land, dy_h=-2.0 * crouch, df=-1.5 * crouch + 2.0 * land)
        lift = 4.0 * fly
        q.place(pose, {kk: (c0[kk][0], lift) for kk in Quad.LEGS} if fly > 0.05 else None)
        pose.r('arm_fl', x=-40 * fly).r('arm_fr', x=-40 * fly)
        head(pose, neck=-10 * fly + 8 * land, jaw=20 * (fly + land))
        return pose

    def hurl(t):
        ph, k = phase(t, mob, 'hurl')
        if ph == 'wind': lift, thr = sm(k), 0.0
        elif ph == 'act': lift, thr = 1 - sm(min(1, k * 2.5)), sm(min(1, k * 2.5))
        else: lift, thr = 0.0, 1 - sm(k)
        pose = rear(Pose(), 0.4 * lift)
        for s in ('l', 'r'):
            pose.r('garm_' + s, x=75 * lift + 165 * thr).r('gfore_' + s, x=-80 * lift - 160 * thr)
        head(pose, neck=-16 * lift + 10 * thr, jaw=20 * thr)
        return pose

    def beat(t):
        ph, k = phase(t, mob, 'beat')
        up = sm(k) if ph == 'wind' else (1.0 if ph == 'act' else 1 - sm(k))
        pose = rear(Pose(), up)
        hit = 0.5 + 0.5 * math.sin(2 * math.pi * t / 0.3)
        pose.r('arm_fl', x=-80 * up, z=-30 * up * hit).r('arm_fr', x=-80 * up, z=30 * up * (1 - hit))
        pose.r('forearm_fl', x=-60 * up).r('forearm_fr', x=-60 * up)
        garms(pose, 0.3 * up, 0.0)
        head(pose, neck=-26 * up, jaw=36 * up)
        return pose

    a = {'idle': sample(6.4, idle), 'walk': sample(WL, walk, step=WL / 24), 'gallop': sample(GL, gallop, step=GL / 24)}
    for n, fn in (('punch', punch), ('grab', grab), ('leap', leap), ('hurl', hurl), ('beat', beat)):
        a[n] = sample(length(mob, n), fn, loop=False)

    def relax(pose, k):
        head(pose, neck=8 * k, jaw=10 * k)
    a.update(quad_reactions(q, relax, drop=(8.0, 8.0), slide=(5.0, 4.0, 3.0, 3.0)))
    gaits = [gait_entry('walk', WL, WS, 0.0), gait_entry('gallop', GL, GS, 3.2)]
    checks = {'walk': (walk, WL, WS), 'gallop': (gallop, GL, GS)}
    return a, gaits, checks, {k: ('paw_' + k, (0, 0, 0)) for k in Quad.LEGS}


MOVES['morph_ape'] = {'punch': (3, 4, 6), 'grab': (4, 6, 6), 'leap': (3, 8, 6), 'hurl': (5, 4, 6), 'beat': (4, 16, 6)}
MOBS['morph_ape'] = (morph_ape_base, morph_ape_anims, 'grab')
BOUNDS['morph_ape'] = (3, 4)


SPIDERS['morph_spider'] = dict(H=8.0, ceph=(9, 6, 10), abd=(13, 10, 14), Lf=9.0, Lt=15.0, up=35.0, cx=4.5, cz=(-3.6, -1.2, 1.2, 3.6), t=2, hurt=8.0)


def morph_spider_base():
    """変身型の蜘蛛(願いの蜘蛛)。模型は実際の大きさ(倍率 1)。体の高さ 8px・脚を広げた幅 約 2.3 ブロック。
    実物(gen_mobs.py の spider / spider_anims と理論書 12.4 の調査をそのまま使う): 8 本脚の交互四脚歩行(左 0・右 1・左 2・右 3 と逆の 4 本が交代)、
    タランチュラの接地率 0.63〜0.68、速いと歩調と歩幅が増えて接地率が下がる。頭胸部の前に上顎(牙)、腹の後ろに糸疣。骨組みは既存の蜘蛛の型を使い回す(3.1)。
    借りた考え(形・名前は写さない): モンスターハンターの炎を宿す蜘蛛の古龍は、腹が内側から光り、溜めて大技を出す時に腹の光が強まるので腹を見れば次が読める。
    毒棘を纏う蜘蛛の飛竜は、糸と毒で相手を縛ってから噛む。
    ありえない体(コンセプト「願いに体を明け渡す」): 腹は殻が割れて願いの光を閉じ込めた灯籠になる(縦の殻の板の間から芯が光る)、糸疣は光の糸を紡ぐ光の管、
    上顎は結晶の牙、脚の先は結晶の爪。看板の部位(3.5): 灯籠の腹 = 糸(web)と瘴気(miasma)の出どころ、結晶の牙 = 毒牙(fang)。新しく足す箱は全部 1 単位以上(2.1)。"""
    m, mats, hy, decals = spider('morph_spider')
    CHITIN, BELLY, THORN, EYE, FANG, MARK, DARK = range(7)
    ICE, ICE_DK, GLOW = 7, 8, 9
    mats.update({CHITIN: ('hide', (150, 150, 162)), BELLY: ('hide', (196, 196, 206)), THORN: ('bone', (220, 220, 232)), EYE: ('eye', (255, 255, 255)),
                 FANG: ('crystal', (230, 232, 255)), MARK: ('hide', (120, 120, 136)), DARK: ('hide', (96, 96, 110)),
                 ICE: ('crystal', (236, 238, 255)), ICE_DK: ('crystal', (176, 180, 218)), GLOW: ('glow', (255, 255, 255))})
    P = _parts(m)
    abd, spin, body = P['abdomen'], P['spinner'], P['body']
    aw, ah, ad = SPIDERS['morph_spider']['abd']
    # 灯籠の腹: 元の殻を外し、光る芯を、殻の帯(縦に 5 本・横に 3 本)が間を空けて籠のように囲む。腹の下は殻のまま
    abd.cubes = []
    m.box(abd, GLOW, -aw / 2 + 1, -ah / 2, 1, aw - 2, ah - 2, ad - 2)
    m.box(abd, CHITIN, -aw / 2, ah / 2 - 2, 0, aw, 1, ad)
    for x in (-aw / 2, -aw / 4 - 0.5, -0.5, aw / 4 - 0.5, aw / 2 - 1):
        m.box(abd, ICE_DK, x, -ah / 2 - 1, 0, 1, 1, ad)                    # 上の縦の帯
    for z in (0, ad / 2 - 0.5, ad - 1):
        m.box(abd, ICE, -aw / 2, -ah / 2 - 1, z, aw, ah, 1)                  # 横の輪(前・中・後ろ)
    for sx in (-1, 1):
        m.box(abd, ICE_DK, (aw / 2 - 1) if sx > 0 else -aw / 2, -ah / 2 - 1, ad * 0.25, 1, ah, 1)
        m.box(abd, ICE_DK, (aw / 2 - 1) if sx > 0 else -aw / 2, -ah / 2 - 1, ad * 0.75 - 1, 1, ah, 1)
    # 糸疣 = 光の管
    m.box(spin, GLOW, -1, -1, 1.5, 2, 2, 2)
    m.box(spin, ICE, -1.5, -1.5, 0.5, 3, 1, 1)
    # 結晶の牙(上顎の先を長く)
    for s in ('l', 'r'):
        f = P['fang_' + s]
        m.box(f, FANG, -1, 2, -2, 2, 3, 2)
    decals += [(GLOW, body, -2.5, -2.4, -5.2, 1.2, 1.0, 0.3), (GLOW, body, 1.3, -2.4, -5.2, 1.2, 1.0, 0.3),
               (GLOW, body, -0.6, -2.8, -5.2, 1.2, 0.8, 0.3)]
    return m, mats, hy, decals


MOVES['morph_spider'] = {'bite': (2, 4, 6), 'swing': (4, 8, 6), 'web': (3, 3, 6), 'rain': (6, 10, 6)}
MOBS['morph_spider'] = (morph_spider_base, lambda: spider_anims('morph_spider'), 'web')
BOUNDS['morph_spider'] = (4, 3)


MORPH_RAVAGER_K = 1.6    # 角猪(肩の高さ約 0.8 ブロック)の 1.6 倍 = 肩の高さ約 1.3 ブロック(甲の上でもう少し高い)


def morph_ravager_base():
    """変身型の荒獣(願いの破城獣。前はバニラの略奪獣の姿を借りていた)。角猪の骨(四つ足・前が重い・蹄行)と歩き(足の固定と滑りの検査済み)を使い回し(理論書 3.1)、
    MORPH_RAVAGER_K 倍にする。モチーフはサイ(インドサイ: 肩が高く、皮膚が鎧の板のように折り重なる・鼻の上の 1 本角・頭を下げて突進し、短い距離で速い)。
    大きさの倍率 k = 1.6、時間の倍率 √k = 1.26。
    借りた考え(形・名前は写さない): モンスターハンターの角竜は、頭を下げて角で突進し、止まらずに曲がって戻る。突進の前の頭の下げで向きが読める。
    頭を鎚にする獣竜は、頭を振り上げてから地面へ叩きつける。
    ありえない体(コンセプト「願いに体を明け渡す」): 鼻の角と額は願いの結晶の破城角(前へ伸びる楔の束。芯が光る)に置き換わり、背の皮膚の板は結晶の甲になって、
    甲の真ん中に鐘の形の結晶が突き出る(咆哮で鳴る)。看板の部位(3.5): 破城角 = 突進(charge)と突き上げ(gore)の出どころ、鐘の甲 = 咆哮(bellow)の出どころ。
    角猪の石英・苔・小石の飾りは外す。新しく足す箱は全部 1 単位以上(2.1)。"""
    m, mats, hy, decals = boar()
    HIDE, BRISTLE, SNOUT, EYE, TUSK, HOOF, BELLY = range(7)
    drop = {7, 8, 9, 10}
    def strip(part):
        part.children = [c for c in part.children if not (c.name.startswith('p') and c.cubes and all(cb[0] in drop for cb in c.cubes))]
        for c in part.children: strip(c)
    strip(m.root)
    ICE, ICE_DK, GLOW, PLATE = 11, 12, 13, 14
    mats.update({HIDE: ('hide', (168, 166, 170)), BRISTLE: ('fur', (120, 118, 128)), SNOUT: ('skin', (190, 188, 194)), EYE: ('eye', (255, 255, 255)),
                 TUSK: ('bone', (230, 230, 240)), HOOF: ('flat', (70, 70, 80)), BELLY: ('hide', (140, 138, 146)),
                 ICE: ('crystal', (236, 238, 255)), ICE_DK: ('crystal', (176, 180, 218)), GLOW: ('glow', (255, 255, 255)), PLATE: ('stone', (196, 198, 214))})
    B = _parts(m)
    head, chest, loin, jaw = B['head'], B['chest'], B['loin'], B['jaw']
    # 破城角: 鼻の上から前へ伸びる楔(根元が太く 2 段で細る)と、額から斜め前へ出る 2 本
    ram = m.part(head, (0, -2.0, -6.0), (rad(-30), 0, 0))
    m.box(ram, ICE_DK, -3, -3, -4, 6, 6, 5)
    m.box(ram, GLOW, -1, -1, -5, 2, 2, 2)
    tip = m.part(ram, (0, 0, -4.0), (rad(-12), 0, 0))
    m.box(tip, ICE, -2, -2, -5, 4, 4, 5)
    m.box(tip, ICE_DK, -1, -1, -8, 2, 2, 3)
    m.box(tip, GLOW, -0.5 - 0.5, -2.5, -4, 2, 1, 4)
    for sx in (-1, 1):
        h2 = m.part(head, (sx * 2.2, -3.0, -3.0), (rad(-50), 0, sx * rad(18)))
        m.box(h2, ICE_DK, -1, -4, -1, 2, 4, 2)
        m.box(h2, ICE, -0.5, -6, -0.5, 1, 2, 1)
    # 背の結晶の甲(肩から腰へ重なる板)と、真ん中の鐘
    for (bone, z, w, y) in ((chest, -8.5, 10, -5.0), (chest, -5.0, 11, -5.5), (chest, -1.5, 10, -5.0), (loin, 1.0, 9, -3.8), (loin, 4.5, 8, -3.2)):
        m.box(bone, PLATE, -w / 2, y - 1.5, z, w, 2, 3)
        m.box(bone, ICE_DK, -w / 2 + 1, y - 2.0, z + 1, w - 2, 1, 1)
    bell = m.part(chest, (0, -7.0, -4.5), name='bell')
    m.box(bell, ICE_DK, -2.5, -1, -2.5, 5, 1, 5)
    m.box(bell, ICE, -2, -5, -2, 4, 4, 4)
    m.box(bell, GLOW, -1, -6, -1, 2, 6, 2)
    m.box(bell, ICE, -1, -7, -1, 2, 2, 2)
    decals += [(GLOW, head, -3.2, -1.8, -3.5, 0.4, 1, 1), (GLOW, head, 2.8, -1.8, -3.5, 0.4, 1, 1)]
    return m, mats, hy, decals


def morph_ravager_anims():
    """変身型の荒獣の動き。歩き・速歩・襲歩・突き上げ(gore = 通常攻撃)・突進(charge)・反応は角猪の動き(boar_anims)を使い回す。
    咆哮(bellow): 前足を踏ん張って頭を振り上げ、鐘の甲を震わせて吠える。踏み鳴らし(stomp): 前半身を持ち上げ(溜め)、両の前足で地面を叩く(振り 2 + 見得 4)。"""
    mob = 'morph_ravager'
    a, gaits, checks, pts = boar_anims(mob, morph_ravager_base)
    q = Quad(Skel(morph_ravager_base()[0]))

    def bellow(t):
        ph, k = phase(t, mob, 'bellow')
        up = sm(k) if ph == 'wind' else (1.0 if ph == 'act' else 1 - sm(k))
        pose = q.trunk(Pose(), dy_f=0.8 * up, dy_h=-1.0 * up, df=-0.6 * up)
        q.place(pose)
        pose.r('neck', x=-24 * up).r('head', x=-18 * up).r('jaw', x=30 * up * (0.8 + 0.2 * S(t, 0.25)))
        pose.r('bell', z=3 * up * S(t, 0.15))
        return pose

    def stomp(t):
        ph, k = phase(t, mob, 'stomp')
        if ph == 'wind': up, down = sm(k), 0.0
        elif ph == 'act': up, down = 1 - sm(min(1, k * 2.5)), sm(min(1, k * 2.5))
        else: up, down = 0.0, 1 - sm(k)
        c0 = q.contact0
        pose = q.trunk(Pose(), dy_f=4.5 * up - 1.2 * down, dy_h=-1.0 * up, df=-1.0 * up + 1.0 * down)
        q.place(pose, {'fl': (c0['fl'][0] + 1.0 * up, 4.0 * up), 'fr': (c0['fr'][0] + 1.0 * up, 4.0 * up)}, {'fl': 0.5 * up, 'fr': 0.5 * up})
        pose.r('neck', x=-10 * up + 12 * down).r('head', x=6 * down).r('jaw', x=14 * up)
        return pose

    a['bellow'] = sample(length(mob, 'bellow'), bellow, loop=False)
    a['stomp'] = sample(length(mob, 'stomp'), stomp, loop=False)
    return scale_anims((a, gaits, checks, pts), MORPH_RAVAGER_K)


MOVES['morph_ravager'] = {'gore': (3, 4, 6), 'charge': (4, 16, 8), 'bristle': (4, 10, 4), 'bellow': (6, 12, 6), 'stomp': (6, 6, 8)}
MOBS['morph_ravager'] = ((lambda: scale_model(morph_ravager_base(), MORPH_RAVAGER_K)), morph_ravager_anims, 'charge')
BOUNDS['morph_ravager'] = (4, 4)


# ================================================================== 首なしの槍騎士 3 体(依頼者の指示 2026-11-25)
# 灰の槍騎士 ash_lancer(灰都の夜の主)・霧の葬送騎士 mist_rider(ノクト湿地の主)・荒野の遍歴騎士 wander_knight(カルム荒野を巡回する精鋭)。
# 調べた事(形・名前・絵は写さず、考え方だけ借りる):
# - 首なしの騎士(デュラハン。アイルランドの言い伝え): 黒い馬に乗り、自分の頭を脇に抱えるか鞍に提げる。頭は腐れた燐の光でぼんやり光り、
#   夜道を照らす灯りに使う、と言われる。馬は鼻から火花を噴く。止まった所で人が死ぬ = 走り続ける者。→ 頭を灯籠に入れて槍の先に掲げる・
#   首の切り口から光が噴く・技の中心は走り抜ける突撃、に使った。
# - 馬上の槍(騎槍): 普段は穂先を上に立てて持ち(腕は肘を曲げて前)、突撃の時に脇へ挟んで寝かせる(コーチド・ランス)。手の前に鍔(バンプレート)。
#   左手は盾か手綱。狙いは少し低めに構えてから合わせる。→ 構え = 槍を立てる、突撃 = 脇に挟んで前傾、突き = 肘を伸ばして押し出す。
# - モンスターハンターの近い動き(騎乗した相手は居ないので、突進する大型と槍の型から): 角竜の突進(長い直線・通り過ぎてから向き直る隙)、
#   ランスの突進 → フィニッシュ突き・なぎ払い・盾の構え。→ 突撃は予告の線を出してまっすぐ走り抜け、止まった後が隙。徒歩は突きと払いと盾。
# - 馬: 形と動きは騎獣(SWEM の馬。mount_horse)をそのまま使い、絵だけ変える(依頼者の決定)。乗り手の模型だけをここで作り、
#   馬は描画で重ねる(client/mob/LancerRenderer・mob/kinds/KnightSteed)。乗り手の腰は鞍の高さ RIDER_SEAT まで上げる(動きで上げる。徒歩の時は 0)。
# ありえない体(コンセプトから):
# - 灰の槍騎士(灰都 = 焼けた都の亡霊の騎士): 黒鉄の鎧(依頼者の指示)。首の切り口から青い鬼火が噴き、頭は槍の先の灯籠の籠の中で燃える。鎧の継ぎ目が青く光る。
# - 霧の葬送騎士(ノクト湿地 = 沈んだ葬列): 鎧の中は沼の水。首の切り口と継ぎ目から水が光って溢れ、肩と背を食い破って蒲と葦が生える。槍は弔いの幟。
# - 荒野の遍歴騎士(カルム荒野 = 砂に呑まれた遍歴): 錆びた鎧の中は砂。首の切り口から砂が噴き上がり、背へ砂の滝が流れ落ちる(外套の代わり)。槍に赤い小旗。
RIDER_SEAT = 21.0           # 鞍の上(馬の背 32px + 1)− 立った時の腰の高さ(12px)
STEED_WALK, STEED_GALLOP = (1.625, 2.0), (0.56, 9.0)     # 馬の動きの長さ(秒)と、その動きが合う速さ(ブロック/秒。馬の描画と同じ値: KnightSteed)
RIDER_LOOKS = {
    'ash_lancer': dict(plate=(44, 44, 54), dark=(24, 24, 32), trim=(104, 112, 138), cape=(34, 30, 40), glow=(110, 190, 255)),
    'mist_rider': dict(plate=(108, 126, 124), dark=(62, 80, 82), trim=(176, 190, 172), cape=(200, 204, 196), glow=(120, 232, 204)),
    'wander_knight': dict(plate=(136, 86, 56), dark=(88, 56, 42), trim=(180, 152, 106), cape=(204, 172, 116), glow=(255, 212, 130)),
}
LANCE_LEN = 44.0


def rider_base(kind):
    """首なしの槍騎士の乗り手(元の大きさ。馬は別)。人型の骨に、板金の鎧・首の切り口の噴き出し・右手の騎槍(骨 lance)。種類ごとの飾りは上の説明。"""
    L = RIDER_LOOKS[kind]
    m, mats, hy, decals = human()
    del decals[:]                                              # 目は無い(首なし)
    PLATE, DARK, TRIM, CAPE, GLOW, WOOD, X1, X2 = 7, 8, 9, 10, 11, 12, 13, 14
    mats.update({PLATE: ('metal', L['plate']), DARK: ('metal', L['dark']), TRIM: ('metal', L['trim']), CAPE: ('cloth', L['cape']), GLOW: ('glow', L['glow']),
                 WOOD: ('hide', (70, 52, 40))})
    parts = _parts(m)
    head, torso, body, cb = parts['head'], parts['torso'], parts['body'], parts['cloth_b']
    _strip(head)
    _strip(cb)
    # 鎧
    m.box(torso, PLATE, -4.6, -12.4, -2.8, 9.2, 7.2, 5.6)                      # 胸甲
    m.box(torso, DARK, -4.3, -5.4, -2.5, 8.6, 3.0, 5.0)                        # 腹の板
    m.box(torso, TRIM, -4.7, -5.8, -2.9, 9.4, 0.8, 5.8)                        # 帯
    m.box(torso, PLATE, -2.8, -13.6, -2.8, 5.6, 1.6, 5.6)                      # 喉輪(首の付け根)
    m.box(body, PLATE, -4.6, -1.8, -2.6, 9.2, 3.6, 5.2)                        # 腰の垂れ
    for s_, sx in (('l', 1), ('r', -1)):
        arm, fa, th, sh, ft = (parts[n + s_] for n in ('arm_', 'forearm_', 'thigh_', 'shin_', 'foot_'))
        m.box(arm, PLATE, -2.4, -2.0, -2.4, 4.8, 3.6, 4.8)                     # 肩当て
        m.box(arm, TRIM, -2.6 if sx < 0 else 1.8, -2.4, -2.0, 0.8, 1.2, 4.0)   # 肩の縁
        m.box(arm, DARK, -1.7, 1.8, -1.7, 3.4, 4.0, 3.4)                       # 上腕
        m.box(fa, PLATE, -1.7, 0.2, -1.7, 3.4, 4.4, 3.4)                       # 腕当て
        m.box(fa, DARK, -1.6, 4.6, -1.7, 3.2, 2.0, 3.4)                        # 籠手
        m.box(th, PLATE, -2.2, 0.2, -2.2, 4.4, 5.6, 4.4)                       # 腿当て
        m.box(sh, PLATE, -2.0, 0.0, -2.0, 4.0, 5.4, 4.0)                       # 脛当て
        m.box(sh, TRIM, -2.2, -0.6, -2.4, 4.4, 1.4, 1.0)                       # 膝
        m.box(ft, DARK, -2.1, -0.8, -3.5, 4.2, 2.0, 5.2)                       # 鉄靴
        decals.append((GLOW, sh, -0.4, 1.4, -2.1, 0.8, 3.0, 0.3))              # 脛の継ぎ目の光
    decals += [(GLOW, torso, -0.4, -11.4, -2.9, 0.8, 5.0, 0.3), (GLOW, torso, -3.0, -8.6, -2.9, 6.0, 0.6, 0.3)]   # 胸の継ぎ目(十字)
    # 首の切り口から噴く物(骨 neck_fire: 揺らす)
    nf = m.part(head, (0, -1.0, 0), name='neck_fire')
    m.box(nf, GLOW, -1.8, -3.6, -1.8, 3.6, 3.6, 3.6)
    nf2 = m.part(nf, (0, -3.4, 0), name='neck_fire2')
    m.box(nf2, GLOW, -1.1, -3.2, -1.1, 2.2, 3.2, 2.2)
    m.box(nf2, GLOW, -0.5, -5.0, -0.5, 1.0, 1.8, 1.0)
    # 騎槍(骨 lance: 前腕の先 = +y が穂先。握りの後ろに石突き、手の前に鍔)
    ln = m.part(parts['forearm_r'], (0, 5.6, -0.2), name='lance')
    m.box(ln, WOOD, -0.7, -11.0, -0.7, 1.4, LANCE_LEN + 5.0, 1.4)              # 柄
    m.box(ln, DARK, -1.0, -11.5, -1.0, 2.0, 2.0, 2.0)                          # 石突き
    m.box(ln, TRIM, -2.4, 2.4, -2.4, 4.8, 0.9, 4.8)                            # 鍔
    m.box(ln, PLATE, -1.6, 3.3, -1.6, 3.2, 1.6, 3.2)
    m.box(ln, PLATE, -0.9, LANCE_LEN - 10.0, -0.9, 1.8, 6.0, 1.8)              # 穂の根
    m.box(ln, TRIM, -0.6, LANCE_LEN - 4.0, -0.6, 1.2, 5.0, 1.2)                # 穂先
    m.box(ln, TRIM, -0.3, LANCE_LEN + 1.0, -0.3, 0.6, 2.4, 0.6)
    if kind == 'ash_lancer':
        mats.update({X1: ('bone', (212, 206, 190)), X2: ('flat', (10, 10, 14))})
        # 灯籠の籠(穂の根を囲む。中に自分の頭が燃える)
        lt = m.part(ln, (0, LANCE_LEN - 15.0, 0), name='lantern')
        for cx, cz in ((-2.9, -2.9), (2.3, -2.9), (-2.9, 2.3), (2.3, 2.3)): m.box(lt, DARK, cx, -4.5, cz, 0.6, 9.0, 0.6)   # 籠の柱
        m.box(lt, DARK, -3.2, -5.3, -3.2, 6.4, 0.9, 6.4)
        m.box(lt, DARK, -3.2, 4.4, -3.2, 6.4, 0.9, 6.4)
        m.box(lt, TRIM, -2.2, 5.3, -2.2, 4.4, 0.8, 4.4)
        sk = m.part(lt, (0, 0, 0), name='skull')
        m.box(sk, X1, -2.0, -2.2, -2.0, 4.0, 4.4, 4.0)                         # 頭(籠の中)
        decals += [(GLOW, sk, -1.5, -0.6, -2.1, 1.0, 1.0, 0.3), (GLOW, sk, 0.5, -0.6, -2.1, 1.0, 1.0, 0.3), (X2, sk, -0.9, 1.0, -2.1, 1.8, 0.5, 0.3)]
        m.box(lt, GLOW, -2.4, -4.2, -2.4, 4.8, 1.2, 4.8)                       # 籠の中の火(頭の上下)
        m.box(lt, GLOW, -2.4, 3.0, -2.4, 4.8, 1.2, 4.8)
        # 左腕の盾(凧形。表に青い火の紋)
        sd = m.part(parts['forearm_l'], (1.9, 2.0, 0), name='shield')
        m.box(sd, PLATE, 0.0, -5.0, -4.0, 0.9, 9.0, 8.0)
        m.box(sd, PLATE, 0.0, 4.0, -2.6, 0.9, 3.0, 5.2)
        m.box(sd, PLATE, 0.0, 7.0, -1.2, 0.9, 2.0, 2.4)
        m.box(sd, TRIM, 0.3, -5.4, -4.4, 0.7, 0.8, 8.8)
        decals += [(GLOW, sd, 0.8, -2.4, -0.6, 0.3, 6.0, 1.2), (GLOW, sd, 0.8, -1.0, -2.4, 0.3, 1.2, 4.8)]
        # 裂けた黒い外套(煙のように 3 枚)
        for i, (x0, w, h) in enumerate(((-4.4, 3.2, 15.0), (-1.0, 2.4, 18.0), (1.6, 2.8, 13.0))): m.box(cb, CAPE, x0, 0, 0.6 + 0.2 * i, w, h, 0.7)
    elif kind == 'mist_rider':
        mats.update({X1: ('hide', (96, 120, 70)), X2: ('hide', (92, 62, 40))})
        # 肩と背を食い破って生える蒲と葦(骨 reed_*: 揺らす)
        for i, (px, pz, h, tilt) in enumerate(((-5.4, 1.0, 13.0, -10), (-3.6, 2.6, 17.0, -4), (0.4, 3.0, 20.0, 2), (3.8, 2.6, 16.0, 6), (5.6, 1.0, 12.0, 12))):
            rd = m.part(torso, (px, -11.5, pz), (rad(8), 0, rad(tilt)), name='reed_%d' % i)
            m.box(rd, X1, -0.4, -h, -0.4, 0.8, h, 0.8)                         # 茎
            m.box(rd, X2, -0.8, -h - 1.0, -0.8, 1.6, 4.2, 1.6)                 # 蒲の穂
            m.box(rd, X1, -0.2, -h + 4.0, 0.4, 0.4, 5.0, 2.2)                  # 葉
        # 弔いの薄布(長い白い外套)と、槍の幟
        m.box(cb, CAPE, -4.6, 0, 0.6, 9.2, 20.0, 0.6)
        m.box(cb, CAPE, -3.0, 20.0, 0.6, 2.2, 4.0, 0.6)
        m.box(cb, CAPE, 1.2, 20.0, 0.6, 2.6, 2.6, 0.6)
        bn = m.part(ln, (0.7, LANCE_LEN - 12.0, 0), name='banner')
        m.box(bn, CAPE, 0, -14.0, -0.2, 9.0, 14.0, 0.4)
        m.box(bn, CAPE, 0, -17.0, -0.2, 3.0, 3.0, 0.4)
        m.box(bn, CAPE, 6.0, -16.0, -0.2, 3.0, 2.0, 0.4)
        decals += [(GLOW, bn, 2.6, -11.0, -0.4, 3.8, 0.8, 0.8), (GLOW, bn, 4.1, -12.6, -0.4, 0.8, 7.0, 0.8)]   # 幟の印(光る十字)
        for s_ in ('l', 'r'):                                                # 継ぎ目から溢れる水(肘と膝)
            decals.append((GLOW, parts['arm_' + s_], -1.8, 5.2, -1.8, 3.6, 0.8, 3.6))
            decals.append((GLOW, parts['thigh_' + s_], -2.3, 5.4, -2.3, 4.6, 0.8, 4.6))
    else:
        mats.update({X1: ('cloth', (224, 190, 128)), X2: ('cloth', (176, 54, 40))})
        # 首から噴き上がって背へ流れ落ちる砂の滝(外套の代わり。骨 cloth_b: 揺らす)
        m.box(cb, X1, -4.2, -1.0, 0.4, 8.4, 9.0, 1.6)
        m.box(cb, X1, -3.4, 8.0, 0.6, 6.8, 6.0, 1.2)
        m.box(cb, X1, -2.2, 14.0, 0.8, 4.4, 5.0, 0.8)
        m.box(torso, X1, -3.4, -13.9, -1.0, 6.8, 1.2, 4.2)                     # 喉輪に溜まった砂
        for s_ in ('l', 'r'): decals.append((X1, parts['arm_' + s_], -1.9, 5.0, -1.9, 3.8, 1.0, 3.8))   # 肘から漏れる砂
        pn = m.part(ln, (0.7, LANCE_LEN - 13.0, 0), name='banner')              # 赤い小旗
        m.box(pn, X2, 0, -5.0, -0.2, 7.0, 5.0, 0.4)
        m.box(pn, X2, 7.0, -4.0, -0.2, 3.0, 3.0, 0.4)
    return m, mats, hy, decals


def rider_anims(mob, kind):
    """乗り手の動き。馬上: 鞍の高さに座り(腰を RIDER_SEAT 上げる)、槍を立てて持つ。歩きと駆け足は馬の動きの長さに合わせた揺れだけ(足は鐙)。
    技: 突き・払い・突撃(脇に挟んで前傾)・竿立ち(馬が立ち上がって踏み下ろす)。種類ごとの技と、灰の槍騎士の徒歩の動きは下で足す。"""
    seat = P(body_p=(0, RIDER_SEAT, 0), thigh_l=(-68, 0, -24), thigh_r=(-68, 0, 24), shin_l=(74, 0, 0), shin_r=(74, 0, 0), foot_l=(-8, 0, 0), foot_r=(-8, 0, 0))
    carry = P(arm_r=(-6, 0, 10), forearm_r=(-80, 0, 0), lance=(-84, 0, 0), arm_l=(-28, 0, -6), forearm_l=(-52, 0, 0))   # 槍を立て、左手は手綱
    rest = mix(seat, carry, 1.0)
    couch = P(arm_r=(-24, 0, 16), forearm_r=(2, 0, 0), lance=(78, 0, 0), torso=(16, -6, 0))                            # 脇に挟んで寝かせる(差分)

    def loop(L, bob, lean, flap):
        def fn(t):
            return mix(rest, P(body_p=(0, bob * S(t, L, 2), 0), torso=(lean + 1.5 * S(t, L, 2, ph=0.2), 0, 1.0 * S(t, L)), cloth_b=(flap + 4 * S(t, L, 2, ph=0.4), 0, 0),
                               neck_fire=(6 * S(t, L, 3), 0, 8 * S(t, L, 2)), neck_fire2=(10 * S(t, L, 2, ph=0.3), 0, 12 * S(t, L, 3, ph=0.1)),
                               banner=(0, 10 * S(t, L, 2), 0), lance=(2 * S(t, L, 2, ph=0.1), 0, 0)), 1.0)
        return fn
    a = {'idle': sample(3.96, loop(3.96, 0.15, 0.0, 2.0)), 'walk': sample(STEED_WALK[0], loop(STEED_WALK[0], 0.5, 2.0, 8.0), step=STEED_WALK[0] / 26),
         'gallop': sample(STEED_GALLOP[0], lambda t: mix(loop(STEED_GALLOP[0], 1.2, 12.0, 32.0)(t), P(lance=(14, 0, 0), arm_l=(-10, 0, 0)), 1.0), step=STEED_GALLOP[0] / 14)}

    def hold(pose, k):
        pose.r('torso', x=10 * k).r('arm_l', x=-28 - 12 * k, z=-6).r('forearm_l', x=-52)

    def collapse(pose, k, dead):
        c = sm(k)
        if kind != 'ash_lancer':                                             # いつも馬上: 座ったまま前へ崩れる(死ぬ時も鞍の上)
            for b, e in seat.items():
                for ch, v in e.items(): (pose.r if ch == 'rotation' else pose.p)(b, *v)
        return pose.r('torso', x=34 * c + 8 * dead).r('arm_r', x=-6 + 18 * c, z=10).r('forearm_r', x=-80 + 62 * c).r('lance', x=-84 - 62 * c) \
                   .r('arm_l', x=-28 + 26 * c, z=-6).r('forearm_l', x=-52 + 40 * c).r('neck_fire', x=20 * c).s('neck_fire', (1 - 0.5 * dead,) * 3)
    a.update(reactions(hold=hold, collapse=collapse))
    a['thrust'] = keyed(mob, 'thrust', rest, mix(P(torso=(-4, -22, 0), body_p=(0, 0, 1.0)), couch, 1.0),
                        P(torso=(18, 14, 0), arm_r=(-74, 0, 4), forearm_r=(60, 0, 0), lance=(76, 0, 0), body_p=(0, -0.4, -2.0)), hit=0.3)
    a['sweep'] = keyed(mob, 'sweep', rest, P(torso=(0, -52, 0), arm_r=(-44, 0, 24), forearm_r=(40, 0, 0), lance=(84, 0, 0)),
                       P(torso=(6, 52, 0), arm_r=(-50, 0, 10), forearm_r=(40, 0, 0), lance=(84, 0, 0)), hit=0.6)
    a['charge'] = keyed(mob, 'charge', rest, mix(P(torso=(-6, 0, 0)), couch, 0.6), mix(P(torso=(12, 0, 0), body_p=(0, -0.6, -1.6), cloth_b=(40, 0, 0)), couch, 1.0), hit=0.15,
                        shake=lambda t: P(body_p=(0, 1.0 * S(t, STEED_GALLOP[0]), 0), cloth_b=(6 * S(t, 0.2), 0, 0), banner=(0, 14 * S(t, 0.25), 0)))
    a['rear'] = keyed(mob, 'rear', rest, P(body_p=(0, 5.0, 4.0), torso=(-24, 0, 0), arm_r=(20, 0, 8), arm_l=(-20, 0, 0)),
                      P(body_p=(0, -1.0, -1.5), torso=(22, 0, 0), arm_r=(-18, 0, 4)), hit=0.5)
    return a, rest, seat, couch


def rider_gaits():
    return [gait_entry('walk', STEED_WALK[0], STEED_WALK[1] * STEED_WALK[0] * 16.0, 0.0), gait_entry('gallop', STEED_GALLOP[0], STEED_GALLOP[1] * STEED_GALLOP[0] * 16.0, 4.5)]


def wander_knight_anims():
    a, rest, seat, couch = rider_anims('wander_knight', 'wander_knight')
    return a, rider_gaits(), {}, {}


def mist_rider_anims():
    """霧の葬送騎士: 馬上の技に、幟で霧を撒く(mist)・葬列を呼ぶ(phantom: 槍を天へ掲げる)・咆哮(roar: 幟を地へ突く)。"""
    mob = 'mist_rider'
    a, rest, seat, couch = rider_anims(mob, mob)
    a['mist'] = keyed(mob, 'mist', rest, P(torso=(-4, -44, 0), arm_r=(-50, 0, 16), forearm_r=(45, 0, 0), lance=(40, 0, 0)),
                      P(torso=(4, 44, 0), arm_r=(-50, 0, 6), forearm_r=(45, 0, 0), lance=(40, 0, 0)), hit=0.7,
                      shake=lambda t: P(banner=(0, 30 * S(t, 0.3), 0)))
    a['phantom'] = keyed(mob, 'phantom', rest, P(torso=(-6, 0, 0), arm_r=(-50, 0, 6), forearm_r=(45, 0, 0), lance=(10, 0, 0)),
                         P(torso=(-12, 0, 0), arm_r=(-92, 0, 6), forearm_r=(80, 0, 0), lance=(22, 0, 0), arm_l=(-40, 0, -30)), hit=0.3,
                         shake=lambda t: P(lance=(0, 0, 3 * S(t, 0.12)), neck_fire_s=(1.3, 1.3, 1.3)))
    a['roar'] = keyed(mob, 'roar', rest, P(), P(torso=(-16, 0, 0), arm_r=(-92, 0, 10), forearm_r=(80, 0, 0), lance=(26, 0, 0), arm_l=(-60, 0, -40), neck_fire_s=(1.8, 2.2, 1.8)), hit=0.25,
                      shake=lambda t: P(neck_fire=(10 * S(t, 0.15), 0, 10 * S(t, 0.11))))
    return a, rider_gaits(), {}, {}


def ash_lancer_anims():
    """灰の槍騎士: 馬上の技に、灯籠の光(lantern: 灯籠を高く掲げて前へ向ける)・咆哮(roar)。
    徒歩(第二形態。Java の loopOverride が foot_idle / foot_walk を流す): 盾を前に槍を立てる構え、突き(foot_thrust)・払い(foot_sweep)・盾打ち(bash)・冥馬を呼ぶ(call)。"""
    mob = 'ash_lancer'
    a, rest, seat, couch = rider_anims(mob, mob)
    a['lantern'] = keyed(mob, 'lantern', rest, P(torso=(-10, 0, 0), arm_r=(-50, 0, 6), forearm_r=(45, 0, 0), lance=(12, 0, 0)),
                         P(torso=(6, 0, 0), arm_r=(-40, 0, 6), forearm_r=(40, 0, 0), lance=(46, 0, 0)), hit=0.2,
                         shake=lambda t: P(lantern_s=(1 + 0.12 * S(t, 0.15),) * 3))
    # 咆哮は登場の時にも使う(馬上のまま槍を掲げる)。馬から降りるのは咆哮の終わり(Java の AshLancer.dismount。鬼火の演出で切り替える)
    a['roar'] = keyed(mob, 'roar', rest, P(), P(torso=(-16, 0, 0), arm_r=(-92, 0, 10), forearm_r=(80, 0, 0), lance=(26, 0, 0), arm_l=(-60, 0, -40), neck_fire_s=(1.8, 2.2, 1.8)), hit=0.25,
                      shake=lambda t: P(neck_fire=(10 * S(t, 0.15), 0, 10 * S(t, 0.11))))
    # 徒歩: 立った姿(腰と脚は休めの形 = 何も書かない)。盾を前、槍は立てる
    stand = P(arm_r=(-6, 0, 10), forearm_r=(-80, 0, 0), lance=(-84, 0, 0), arm_l=(-36, 0, 16), forearm_l=(-70, 0, 0), torso=(4, 10, 0))
    flick = lambda t, L: P(neck_fire=(6 * S(t, L, 3), 0, 8 * S(t, L, 2)), neck_fire2=(10 * S(t, L, 2, ph=0.3), 0, 12 * S(t, L, 3, ph=0.1)))
    a['foot_idle'] = sample(3.0, lambda t: mix(mix(stand, flick(t, 3.0), 1.0), P(torso=(1.5 * S(t, 3.0), 0, 0), body_p=(0, 0.15 * S(t, 3.0), 0), cloth_b=(2 * S(t, 1.5), 0, 0)), 1.0))
    WL = 1.0

    def fwalk(t):
        s = S(t, WL)
        return mix(mix(stand, flick(t, WL), 1.0), P(thigh_l=(26 * s, 0, 0), thigh_r=(-26 * s, 0, 0), shin_l=(18 * max(0.0, -S(t, WL, ph=0.25)), 0, 0), shin_r=(18 * max(0.0, S(t, WL, ph=0.25)), 0, 0),
                                                    body_p=(0, -0.5 + 0.4 * S(t, WL, 2), 0), torso=(3, 4 * s, 0), cloth_b=(10 + 4 * S(t, WL, 2), 0, 0)), 1.0)
    a['foot_walk'] = sample(WL, fwalk, step=WL / 20)
    a['foot_thrust'] = keyed(mob, 'foot_thrust', stand, P(torso=(-2, -30, 0), arm_r=(-24, 0, 16), forearm_r=(2, 0, 0), lance=(78, 0, 0), body_p=(0, -0.6, 1.5)),
                             P(torso=(16, 14, 0), arm_r=(-74, 0, 4), forearm_r=(60, 0, 0), lance=(76, 0, 0), body_p=(0, -1.0, -3.0), thigh_l=(-30, 0, 0), thigh_r=(22, 0, 0)), hit=0.3)
    a['foot_sweep'] = keyed(mob, 'foot_sweep', stand, P(torso=(0, -62, 0), arm_r=(-44, 0, 24), forearm_r=(40, 0, 0), lance=(84, 0, 0)),
                            P(torso=(6, 42, 0), arm_r=(-50, 0, 10), forearm_r=(40, 0, 0), lance=(84, 0, 0), body_p=(0, -0.8, 0)), hit=0.6)
    a['bash'] = keyed(mob, 'bash', stand, P(torso=(0, 24, 0), arm_l=(-10, 0, 20), forearm_l=(-20, 0, 0), body_p=(0, -0.6, 1.0)),
                      P(torso=(10, -26, 0), arm_l=(-50, 0, -20), forearm_l=(-10, 0, 0), body_p=(0, -0.8, -2.6), thigh_l=(-26, 0, 0), thigh_r=(18, 0, 0)), hit=0.3)
    a['call'] = keyed(mob, 'call', stand, P(torso=(-6, 0, 0), arm_r=(-50, 0, 6), forearm_r=(45, 0, 0), lance=(10, 0, 0)),
                      P(torso=(-12, 0, 0), arm_r=(-92, 0, 6), forearm_r=(80, 0, 0), lance=(22, 0, 0), neck_fire_s=(1.5, 1.8, 1.5)), hit=0.3,
                      shake=lambda t: P(lance=(0, 0, 3 * S(t, 0.12))))
    return a, rider_gaits(), {}, {}


RIDER_K = 1.15              # 主 2 体の倍(さらに BOSS_GROW)。遍歴騎士は元の大きさ
MOVES['wander_knight'] = {'thrust': (14, 4, 14), 'sweep': (16, 5, 16), 'charge': (24, 30, 20), 'rear': (20, 6, 20)}
MOBS['wander_knight'] = ((lambda: rider_base('wander_knight')), wander_knight_anims, 'charge')
BOUNDS['wander_knight'] = (6, 5)
MOVES['mist_rider'] = {'thrust': (14, 4, 14), 'sweep': (16, 5, 16), 'charge': (24, 30, 20), 'rear': (20, 6, 20), 'mist': (18, 8, 16), 'phantom': (22, 10, 18), 'roar': (0, 30, 10)}
BOSS_SCALE['mist_rider'] = RIDER_K * BOSS_GROW
MOBS['mist_rider'] = ((lambda: scale_model(rider_base('mist_rider'), RIDER_K * BOSS_GROW)), (lambda: scale_anims(mist_rider_anims(), RIDER_K * BOSS_GROW)), 'phantom')
BOUNDS['mist_rider'] = (11, 9)
MOVES['ash_lancer'] = {'thrust': (14, 4, 14), 'sweep': (16, 5, 16), 'charge': (24, 30, 20), 'rear': (20, 6, 20), 'lantern': (22, 10, 18), 'roar': (0, 30, 10),
                       'foot_thrust': (14, 4, 14), 'foot_sweep': (16, 5, 16), 'bash': (12, 4, 14), 'call': (20, 10, 16)}
BOSS_SCALE['ash_lancer'] = RIDER_K * BOSS_GROW
MOBS['ash_lancer'] = ((lambda: scale_model(rider_base('ash_lancer'), RIDER_K * BOSS_GROW)), (lambda: scale_anims(ash_lancer_anims(), RIDER_K * BOSS_GROW)), 'lantern')
BOUNDS['ash_lancer'] = (11, 9)


# ================================================================== 灰都の湖の主「灰呑み」(依頼者の指示 2026-11-19)
# 戦う敵ではない(倒せない・MmmoMob ではない)。湖に入った人を下から呑み込んで水の底へ引き込み、灰都へ渡れなくする(world/AshvelLake)。
# 書き出しは python3 tools/gen_mobs.py lake_maw(MOBS には入れない: 怯み・歩容・技の表は使わない)。描画は LAKE_MAW_K 倍(Java の LakeMaw.SCALE と同じ)。
LAKE_MAW_K = 9.0   # 6 → 9(依頼者の指示 2026-11-22「もっとでかく」)
LAKE_MAW_SEGS = 10
LAKE_MAW_SEG_L = 11
# 胴の節ごとの高さと幅の半分(px。頭の側から尾へ細る)
LAKE_MAW_H = (8, 8, 7.5, 7, 6.5, 6, 5, 4, 3, 2)
LAKE_MAW_W = (7.5, 7.5, 7, 6.5, 6, 5.5, 4.5, 3.5, 2.5, 1.5)
LAKE_MAW_Y = 15        # 胴の芯の高さ(Java の y。足元 24 から 9px 上 = 実寸 9 × K / 16 ブロック)
# 動きの長さ(tick。Java の LakeMaw と同じ値)
LAKE_MAW_LUNGE = 25
LAKE_MAW_SWALLOW = 40


def lake_maw():
    """灰呑み(灰都の湖の主)。
    調べた事(2026-11 に Web で調査):
    - モチーフの実物 1 = フクロウナギ(深海のウナギの仲間)。口が体に比べて極端に大きく、顎の付け根がゆるく、獲物を袋のような喉ごと呑む。
      体は細長く、後ろへ鞭のように細る。目は小さい。
    - モチーフの実物 2 = ナガスクジラ・ザトウクジラの突進摂餌(ランジ)。尾で加速し、口を約 90 度まで開き、喉の畝が元の約 4 倍に膨らんで
      水ごと獲物を包み、ゆっくり絞って水を出す。下顎は左右 2 本の骨で、外と下へ回って口を大きく広げる。
    - モチーフの実物 3 = リュウグウノツカイ・ウナギの泳ぎ(体全体を左右にくねらせ、波が頭から尾へ流れ、尾の側ほど振れが大きい)。
    - モンハンの近いモンスター = ジエン・モーラン(砂の海を泳ぐ超大型。背に鉱石を背負い、船の横を泳ぐ・腹から体ごと叩きつける)、
      ナバルデウス(水中の超大型の鯨。区域を泳ぎ回り、決まった所で止まって襲う)、ラギアクルス(長い体で水中を泳ぐ)。
      考え方だけ借りる(背に物を背負った超大型が水面を泳ぎ、近づいた者を下から襲う)。形・名前・絵は写さない。
    コンセプト(灰都アシュヴェルを閉ざす湖の主。焼け落ちた湖畔の町ごと呑み込んで、背に負ったまま泳いでいる):
    - 背 = 焼けた町の残骸が玄武岩と灰の殻ごと生えている(鐘楼・煙突・焼けた梁・都の門のアーチ・折れた尖塔)。煙突の口と鐘楼の鐘は熾火の色に光る。
    - 口 = 歯の代わりに、黒い鉄の落とし格子(都の門の格子)が上下の顎に並ぶ。「都へ渡る門」そのものが口になっている。
    - 喉の奥と口の床 = 呑んだ町の火が燃え続けるかまどの光。脇腹に熾火のひび。小さな熾火の目が左右に 3 つずつ。
    骨: root > spine0(首。頭と胸びれ)> spine1 > … > spine9 > tail_fin。spine0 > head > jaw > pouch。"""
    m = Model()
    ASH, ASH_D, BELLY, BASALT, BASALT_L, EMBER, EYE, IRON, WOOD, WOOD_D, STONE, STONE_D, BELL, FIN, MAW = range(15)
    mats = {ASH: ('hide', (62, 58, 56)), ASH_D: ('hide', (42, 39, 38)), BELLY: ('skin', (128, 114, 102)), BASALT: ('stone', (34, 32, 35)),
            BASALT_L: ('stone', (58, 55, 58)), EMBER: ('glow', (255, 116, 36)), EYE: ('eye', (255, 170, 60)), IRON: ('metal', (64, 60, 58)),
            WOOD: ('wood', (62, 46, 36)), WOOD_D: ('wood', (38, 29, 24)), STONE: ('stone', (96, 90, 86)), STONE_D: ('stone', (66, 62, 60)),
            BELL: ('glow', (255, 196, 90)), FIN: ('hide', (52, 44, 44)), MAW: ('glow', (255, 92, 28))}
    L = LAKE_MAW_SEG_L
    spines = []
    parent = m.root
    for i in range(LAKE_MAW_SEGS):
        off = (0, LAKE_MAW_Y, 0) if i == 0 else (0, 0, L)
        sp = m.part(parent, off, name='spine%d' % i)
        h, w = LAKE_MAW_H[i], LAKE_MAW_W[i]
        m.box(sp, ASH, -w, -h, 0, 2 * w, 2 * h, L + 1)
        m.box(sp, BELLY, -w + 1, h - 1, 0, 2 * w - 2, 1.4, L + 1)                     # 腹(灰の白さ)
        if h >= 3:
            for k, (pz, pw) in enumerate(((1, L * 0.45), (L * 0.55, L * 0.4))):     # 背の玄武岩の殻(2 枚ずつ、継ぎ目を空ける)
                m.box(sp, BASALT if (i + k) % 2 else BASALT_L, -w + 0.6, -h - 1.4, pz, 2 * w - 1.2, 1.6, pw)
            for sx in (-1, 1):                                                         # 脇腹の熾火のひび(斜めに 2 本)
                x0 = w - 0.6 if sx > 0 else -w - 0.4
                m.box(sp, EMBER, x0, -h * 0.3, 2 + (i % 3), 1, 1, L * 0.35)
                m.box(sp, EMBER, x0, h * 0.2, L * 0.45 + (i % 2), 1, 1, L * 0.3)
                m.box(sp, ASH_D, x0 - (0.4 if sx < 0 else -0.4), -h * 0.7, 1, 1, 1.4 * h, L - 1)   # 脇の暗い筋(体の段)
        spines.append(sp)
        parent = sp
    s0, s1, s2, s3, s4, s5, s6, s7, s8, s9 = spines
    # ---- 頭(長い上顎)と、ゆるい大きな下顎・喉の袋
    head = m.part(s0, (0, 0, 0), name='head')
    m.box(head, ASH, -8, -8, -26, 16, 11, 27)                                     # 頭の上半分(口の天井まで)
    m.box(head, ASH, -6.5, -6.5, -31, 13, 9, 6)                                   # 吻
    m.box(head, BASALT, -7, -9.4, -24, 14, 1.6, 10)                               # 頭の上の玄武岩の兜
    m.box(head, BASALT_L, -5, -10.4, -13, 10, 2.2, 11)
    for (tx, tz) in ((-4, -20), (3, -17), (-2, -9), (4, -6)):                     # 兜の上の小さな瓦礫
        m.box(head, STONE_D, tx, -11.8, tz, 2, 1.6, 2)
    m.box(head, MAW, -6, 2.4, -29, 12, 1, 28)                                     # 口の天井の奥の光(顎が開くと見える)
    m.box(head, MAW, -4, -1, 0, 8, 4, 1)                                          # 喉の奥のかまどの口
    for sx in (-1, 1):                                                            # 上顎の縁の落とし格子(下へ垂れる鉄の格子)
        xe = 7 if sx > 0 else -8
        for k in range(8):
            m.box(head, IRON, xe, 3, -29 + k * 3.4, 1, 3.6, 1)
        m.box(head, IRON, xe, 2.6, -29.5, 1, 1, 28)                               # 格子の横木
    for k in range(5):
        m.box(head, IRON, -5.5 + k * 2.6, 3, -31.6, 1, 3.2, 1)                     # 吻の前の格子
    for k, ez in enumerate((-21, -17.5, -14)):                                    # 熾火の目(左右に 3 つずつ。後ろほど小さい)
        sz = 1 if k else 1.4
        m.box(head, EYE, 7.6, -5 + k * 0.4, ez, 1, sz, sz)
        m.box(head, EYE, -8.6, -5 + k * 0.4, ez, 1, sz, sz)
    jaw = m.part(head, (0, 3, 0), name='jaw')
    m.box(jaw, ASH, -7.5, 0, -30, 15, 4, 30)
    m.box(jaw, MAW, -5.5, -0.6, -28, 11, 1, 27)                                   # 口の床のかまどの光
    for sx in (-1, 1):                                                            # 下顎の縁の格子(上へ立つ)
        xe = 6.5 if sx > 0 else -7.5
        for k in range(7):
            m.box(jaw, IRON, xe, -2.6, -27.5 + k * 3.6, 1, 2.8, 1)
    pouch = m.part(jaw, (0, 4, -14), name='pouch')                                # 喉の袋(畝が膨らむ)
    m.box(pouch, BELLY, -6.5, 0, -14, 13, 4, 26)
    for gx in (-4.5, -1.5, 1.5, 4.5):
        m.box(pouch, ASH_D, gx - 0.5, 3.4, -13, 1, 1, 24)                         # 畝
    # ---- 胸びれ(小さく、縁が焦げて裂ける)
    for sx, nm in ((1, 'fin_l'), (-1, 'fin_r')):
        fn = m.part(s0, (sx * 7.5, 4, 6), (0, sx * rad(-25), sx * rad(30)), name=nm)
        x0 = 0 if sx > 0 else -10
        m.box(fn, FIN, x0, -0.5, -2, 10, 1, 6)
        m.box(fn, FIN, (x0 + 7) if sx > 0 else x0 - 2, -0.5, 1, 5, 1, 3)
        m.box(fn, EMBER, (x0 + 8) if sx > 0 else x0 + 1, -0.6, -2.4, 1, 1, 1)
    # ---- 背の焼けた町(頭から尾へ: 鐘楼・煙突・梁・門・煙突・尖塔・瓦礫)
    top = lambda i: -LAKE_MAW_H[i] - 1.4
    # 鐘楼(spine1)
    y = top(1)
    m.box(s1, STONE_D, -3, y - 2, 2, 6, 2, 6)                                     # 土台
    m.box(s1, STONE, -2.5, y - 13, 2.5, 5, 11, 5)                                 # 塔
    m.box(s1, STONE_D, -3, y - 14, 2, 6, 1, 6)                                    # 鐘の段の床
    m.box(s1, BELL, -1, y - 13, 4, 2, 2, 2)                                       # 熾火の鐘(窓から光る)
    m.box(s1, WOOD_D, -1, y - 13.6, 2.4, 2, 2.6, 0.8)                             # 鐘の窓の枠(前)
    m.box(s1, WOOD_D, -3.2, y - 17, 1.8, 6.4, 3, 6.4)                             # 焼けた屋根
    m.box(s1, WOOD_D, -1.5, y - 19, 3.5, 3, 2, 3)
    m.box(s1, IRON, -0.5, y - 22, 4.5, 1, 3, 1)                                   # 屋根の上の折れた尖り
    # 煙突 2 本と、崩れた壁(spine2)
    y = top(2)
    m.box(s2, STONE_D, 2, y - 7, 2, 2, 7, 2)
    m.box(s2, EMBER, 2, y - 7.6, 2, 2, 1, 2)
    m.box(s2, STONE_D, -4, y - 5, 6, 2, 5, 2)
    m.box(s2, EMBER, -4, y - 5.6, 6, 2, 1, 2)
    m.box(s2, STONE, -5, y - 3, 1, 7, 3, 1)
    m.box(s2, STONE, -2, y - 4.5, 1, 2, 1.5, 1)
    # 焼けた梁と落ちた屋根(spine3)
    y = top(3)
    beams = m.part(s3, (0, y, 3))
    for k, (bx, rz, rx) in enumerate(((-3, 25, -30), (0, -15, -40), (3, 35, -20))):
        b = m.part(beams, (bx, 0, k * 2.5), (rad(rx), 0, rad(rz)))
        m.box(b, WOOD_D if k % 2 else WOOD, -0.5, -9, -0.5, 1, 9, 1)
    m.box(s3, WOOD_D, -4, y - 2, 6, 8, 2, 4)
    m.box(s3, EMBER, -1, y - 2.4, 7, 2, 1, 1)
    # 都の門のアーチ(spine4。格子は口と同じ鉄)
    y = top(4)
    for sx in (-1, 1):
        m.box(s4, STONE, (3 if sx > 0 else -5), y - 9, 3, 2, 9, 2)
    m.box(s4, STONE_D, -5.5, y - 11, 2.5, 11, 2, 3)
    m.box(s4, STONE, -2, y - 12.5, 3, 4, 1.5, 2)
    for k in range(3):
        m.box(s4, IRON, -2 + k * 1.6, y - 9, 3.5, 1, 6, 1)                         # 落とし格子(半ば降りて止まっている)
    m.box(s4, EMBER, -3, y - 1, 3.5, 6, 1, 1)                                     # 門の下の熾火
    # 煙突(spine5)
    y = top(5)
    m.box(s5, STONE_D, -1, y - 6, 3, 2, 6, 2)
    m.box(s5, EMBER, -1, y - 6.6, 3, 2, 1, 2)
    m.box(s5, STONE, 1.5, y - 2.5, 6, 3, 2.5, 3)
    # 折れて傾いた尖塔(spine6)
    y = top(6)
    sp6 = m.part(s6, (0, y, 4), (rad(-25), 0, rad(15)))
    m.box(sp6, STONE, -1.5, -8, -1.5, 3, 8, 3)
    m.box(sp6, STONE_D, -1, -11, -1, 2, 3, 2)
    m.box(sp6, IRON, -0.5, -13, -0.5, 1, 2, 1)
    # 小さな瓦礫(spine7・spine8)
    for sp, i in ((s7, 7), (s8, 8)):
        y = top(i)
        m.box(sp, STONE_D, -1.5, y - 2, 2, 3, 2, 3)
        m.box(sp, WOOD_D, -0.5, y - 4, 6, 1, 4, 1)
    # ---- 尾びれ(縦の櫂。縁が焼けてぎざぎざ)
    tf = m.part(s9, (0, 0, L), name='tail_fin')
    for (fy, fh, fz, fd) in ((-7, 14, 0, 6), (-6, 12, 6, 4), (-4.5, 9, 10, 3), (-8, 3, 2, 3), (5, 3, 1, 3)):
        m.box(tf, FIN, -0.5, fy, fz, 1, fh, fd)
    m.box(tf, EMBER, -0.6, -1, 1, 1, 1, 7)
    decals = []
    return m, mats, 12.0, decals


def lake_maw_anims():
    """灰呑みの動き。
    swim(4 秒の繰り返し): ウナギの泳ぎ。波が頭から尾へ流れ、尾の側ほど振れが大きい。頭は波と逆に少し振って前を向いたまま。顎はゆっくり息をする。
    lunge(LAKE_MAW_LUNGE tick): 下から突き上げる。首から前が上へ起き(-70 度)、顎が 75 度まで開き、喉の袋が膨らむ(突進摂餌)。
    swallow(LAKE_MAW_SWALLOW tick): 顎を叩き閉じ、袋が大きく膨らんでから絞られ、頭から水の底へ潜る(首から前が +55 度まで下がる)。最後の姿で止まる。"""
    LS = 4.0

    def wave(pose, t, amp=1.0):
        for i in range(LAKE_MAW_SEGS):
            a = (3.0 + i * 1.5) * amp
            pose.r('spine%d' % i, y=a * math.sin(2 * PI * (t / LS) - i * 0.62))
        pose.r('head', y=-4.0 * amp * math.sin(2 * PI * (t / LS) + 0.4))
        pose.r('tail_fin', y=14 * amp * math.sin(2 * PI * (t / LS) - LAKE_MAW_SEGS * 0.62))

    def swim(t):
        pose = Pose()
        wave(pose, t)
        pose.r('jaw', x=3 + 3 * math.sin(2 * PI * t / LS))
        for nm, sx in (('fin_l', 1), ('fin_r', -1)):
            pose.r(nm, z=sx * 12 * math.sin(2 * PI * t / LS * 2))
        return pose

    PI = math.pi
    Ll = LAKE_MAW_LUNGE / 20.0

    def lunge(t):
        pose = Pose()
        wave(pose, t, amp=0.3)
        k = sm(t / (Ll * 0.7))
        pose.r('spine0', x=-70 * k)
        for i, a in ((1, 12), (2, 10), (3, 6)):
            pose.r('spine%d' % i, x=a * k)                          # 首から先が起きる分、胴は弓なりに下がる
        j = sm((t - Ll * 0.2) / (Ll * 0.5))
        pose.r('jaw', x=75 * j)
        pose.s('pouch', (1 + 0.25 * j, 1 + 0.6 * j, 1))
        pose.r('head', x=-8 * j)
        for nm, sx in (('fin_l', 1), ('fin_r', -1)):
            pose.r(nm, z=sx * 35 * j)
        return pose

    Lsw = LAKE_MAW_SWALLOW / 20.0

    def swallow(t):
        pose = Pose()
        wave(pose, t, amp=0.35)
        shut = 1 - sm(t / 0.15)
        pose.r('jaw', x=75 * shut)
        bulge = kp(t, [(0, 0.6), (0.3, 1.0), (1.2, 0.8), (Lsw, 0.3)])
        pose.s('pouch', (1 + 0.45 * bulge, 1 + 1.1 * bulge, 1 + 0.15 * bulge))
        dive = kp(t, [(0, -70), (0.35, -60), (1.0, 20), (1.6, 55), (Lsw, 55)])
        pose.r('spine0', x=dive)
        tail = sm((t - 0.6) / 1.0)
        for i, a in ((1, 12), (2, 10), (3, 6)):
            pose.r('spine%d' % i, x=a * (1 - sm(t / 1.0)))
        for i in range(5, LAKE_MAW_SEGS):
            pose.r('spine%d' % i, x=-9 * tail)                      # 潜る時に尾が持ち上がる
        pose.r('tail_fin', x=-20 * tail)
        return pose

    return {'swim': sample(LS, swim), 'lunge': sample(Ll, lunge, loop=False, hold=True), 'swallow': sample(Lsw, swallow, loop=False, hold=True)}


def lake_maw_main():
    """灰呑みのモデル・絵・動き・プレビュー(tools/preview/mob_lake_maw.png と motion_lake_maw_<動き>.png)。"""
    from PIL import Image
    name = 'lake_maw'
    m, mats, hurt_y, decals = lake_maw()
    geo = os.path.join(ASSETS, 'geo/entity', name + '.geo.json')
    tex = os.path.join(ASSETS, 'textures/entity', name + '.png')
    glow = os.path.join(ASSETS, 'textures/entity', name + '_glowmask.png')
    seed = sum(ord(c) * (i + 1) for i, c in enumerate(name)) & 0xFFFF
    info = {'bones': '手作り', 'size': '-', 'faces': '-'} if name in HANDMADE else         vanilla_geo.export(m, name, mats, geo, tex, glow, decals=decals, seed=seed, hurt_y=hurt_y, bounds=(4, 4))
    anim = os.path.join(ASSETS, 'animations/entity', name + '.animation.json')
    anims = lake_maw_anims()
    write(anim, name, anims)
    os.makedirs(PREVIEW, exist_ok=True)
    shots = []
    for i, (yaw, pitch) in enumerate(((200, 15), (270, 10), (20, 25), (150, 50))):
        p = os.path.join(PREVIEW, '_%s_%d.png' % (name, i))
        shot(geo, tex, p, yaw, pitch, 480, glow_path=glow)
        shots.append(p)
    for an, tt in (('lunge', LAKE_MAW_LUNGE / 20.0), ('swallow', 0.35)):
        pose, pos = anim_pose(anim, 'animation.%s.%s' % (name, an), tt)
        p = os.path.join(PREVIEW, '_%s_%s.png' % (name, an))
        shot(geo, tex, p, 240, 10, 480, pose, pos, glow)
        shots.append(p)
    ims = [Image.open(p) for p in shots]
    sheet = Image.new('RGB', (480 * 3, 480 * 2))
    for i, im in enumerate(ims):
        sheet.paste(im.convert('RGB'), (480 * (i % 3), 480 * (i // 3)))
        os.remove(shots[i])
    sheet.save(os.path.join(PREVIEW, 'mob_%s.png' % name))
    for an in anims:
        Ln = anims[an]['animation_length']
        loop = anims[an].get('loop') is True
        cells = []
        for j in range(8):
            pose, pos = anim_pose(anim, 'animation.%s.%s' % (name, an), Ln * j / (8 if loop else 7))
            p = os.path.join(PREVIEW, '_%s_s%d.png' % (name, j))
            shot(geo, tex, p, 270 if an != 'swim' else 180, 6 if an != 'swim' else 80, 300, pose, pos, glow)
            cells.append(p)
        row = Image.new('RGB', (300 * 8, 300))
        for j, p in enumerate(cells):
            row.paste(Image.open(p).convert('RGB'), (300 * j, 0))
            os.remove(p)
        row.save(os.path.join(PREVIEW, 'motion_%s_%s.png' % (name, an)))
    print(name, info['bones'], info['size'], 'faces', info['faces'])


def npcs():
    """NPC: 形と絵は tools/gen_npc_skins.py(依頼者の指示 2026-11-17: マインクラフトの人の形と 64×64 の皮に直した)。動きだけここで書く。"""
    import gen_npc_skins
    gen_npc_skins.main()
    anim = os.path.join(ASSETS, 'animations/entity', 'npc.animation.json')
    write(anim, 'npc', npc_anims())


# カルムの雑魚と精鋭(人型を除く)は元の 2 倍の大きさ(依頼者の指示 2026-11-14)。模型・動き・歩幅・絵の外枠を倍にする。
# 蠍は geo を読んで脚を解くので、元の大きさの geo で動きを作ってから倍にする(甲虫の女王と同じ)。
CALM_GROW = 2.0
CALM_BIG = ('sand_swimmer', 'salt_scorpion', 'coin_jackal', 'dust_wraith', 'urn_guard', 'coin_scarab', 'mirage_fox', 'fire_vulture', 'great_salt_scorpion')
for _b in CALM_BIG:
    _build, _anims, _show = MOBS[_b]
    _bounds = BOUNDS.get(_b, (2, 2))
    if _b in ('salt_scorpion', 'great_salt_scorpion', 'coin_scarab'): _anims = _unscaled_geo_anims(_b, _build, _anims, _bounds)
    MOBS[_b] = ((lambda f: lambda: scale_model(f(), CALM_GROW))(_build), (lambda f: lambda: scale_anims(f(), CALM_GROW))(_anims), _show)
    BOUNDS[_b] = tuple(int(math.ceil(v * CALM_GROW)) for v in _bounds)
    BOSS_SCALE[_b] = CALM_GROW


# 大きくしたボス(BOSS_SCALE の倍率 k。カルムの雑魚・精鋭 CALM_BIG は除く)は、構え・溜め(windup)と戻り(recover)、待機(idle)の時間を √k 倍に延ばす
# (理論書 4.1「時間は大きさの平方根で延ばす」。依頼者の指示 2026-11-19)。振り(active)は Java の当たりの tick と結び付くので変えない。
# 歩きは Java の mob/Gaits が実際の速さに合わせて再生するので、歩幅が k 倍になった分だけ既に遅く回る。
# 動きは元の MOVES の時刻で作ってから、段階ごとに延ばす(warp)。Java が引く表(mob_moves)は延ばした値。
def time_k(name):
    return math.sqrt(BOSS_SCALE[name]) if name in BOSS_SCALE and name not in CALM_BIG else 1.0


def timed_moves(name):
    s = time_k(name)
    return {mv: (int(round(w * s)), a, int(round(r * s))) for mv, (w, a, r) in MOVES[name].items()}


def warp(an, old, new):
    """技の動き 1 つを、溜め・発動・硬直の段階ごとに old → new の tick へ延ばす。"""
    (w0, a0, r0), (w1, a1, r1) = [tuple(x / 20.0 for x in v) for v in (old, new)]
    def f(t):
        if t <= w0: return t * w1 / w0 if w0 else 0.0
        if t <= w0 + a0: return t - w0 + w1
        return w1 + a1 + ((t - w0 - a0) * r1 / r0 if r0 else 0.0)
    an['animation_length'] = round(w1 + a1 + r1, 4)
    for b, chs in an['bones'].items():
        for ch, keys in chs.items():
            if isinstance(keys, dict):
                chs[ch] = {'%.4g' % f(float(t)): v for t, v in keys.items()}


def stretch(an, s):
    """動き 1 つの時間を s 倍に延ばす(キーの時刻と長さ)。"""
    an['animation_length'] = round(an['animation_length'] * s, 4)
    for b, chs in an['bones'].items():
        for ch, keys in chs.items():
            if isinstance(keys, dict):
                chs[ch] = {'%.4g' % (float(t) * s): v for t, v in keys.items()}


# Blockbench で手作りしたモブ(C:/tools/mmmo-models/<名前>。依頼者の承認 2026-12-08)。模型・絵・光る絵は書き直さない(骨と動きはここの定義のまま)
HANDMADE = {'ash_bone_guard', 'grudge_whale', 'vessel_colossus', 'ash_lancer', 'ash_page', 'ash_phoenix', 'bronze_vulture', 'canopy_weaver', 'coin_bone_hound', 'crystal_mole', 'frost_koi', 'glacier_mammoth', 'lake_maw', 'mask_owl', 'mist_rider', 'morph_ape', 'morph_ravager', 'morph_spider', 'morph_wolf', 'moth_swarm', 'orchestra_conductor', 'orchestra_harp', 'orchestra_horn', 'orchestra_violin', 'page_scribe', 'puppet_guard', 'puppet_mage', 'rootbound_bear', 'shadow_puppet', 'sky_warden', 'soul_crocodile', 'star_crystal', 'star_ram', 'sunken_ash_king', 'tax_collector', 'tile_pangolin', 'wander_knight', 'wisp_shroud',
            'goblin', 'plains_wolf', 'horned_boar', 'meadow_slime', 'gale_warden', 'moss_wolf', 'horned_deer', 'thorn_spider', 'spore_fungus', 'wisp', 'hollow_man', 'sapling_sentinel', 'plains_wolf_lord', 'horned_boar_lord', 'meadow_slime_lord', 'goblin_warlord', 'goblin_chief', 'crystal_bison', 'flower_bee', 'scarecrow', 'queen_spider', 'horn_beetle', 'beetle_queen', 'moss_wolf_king', 'hollow_knight', 'walking_ancient', 'blighted_spirit', 'eye_toad', 'lantern_heron', 'peat_walker', 'rotten_boatman', 'weed_embracer', 'coffin_turtle', 'coin_loach', 'puppet_spider', 'coin_serpent', 'puppet_queen', 'frost_sprite', 'frost_wolf', 'frozen_keeper', 'hunter_captain', 'ice_ape', 'ice_ibex', 'key_hunter', 'snow_leopard', 'ice_ape_king', 'glacier_worm', 'snow_leopard_queen', 'bandit', 'bandit_chief', 'coin_jackal', 'coin_scarab', 'dust_wraith', 'fire_vulture', 'great_salt_scorpion', 'mirage_fox', 'salt_scorpion', 'sand_swimmer', 'urn_guard', 'coin_agent', 'bandit_lord', 'sand_serpent', 'gold_lion', 'mirage_queen', 'endless_procession', 'bell_hermit'}
# ================================================================== 金の鶏(経験値の宝。依頼者の指示 2026-12-07)
# 打たれると 3 秒で爆ぜる。それまでに倒せば経験値が大量、爆ぜても少し入る(Java の mob/kinds/GoldenChicken)。
# 技の時刻: burst = 導火の 3 秒(溜め 60 tick)→ 爆ぜる。Java の GoldenChicken.FUSE と同じ値。
MOVES['golden_chicken'] = {'burst': (60, 2, 2)}


def golden_chicken():
    """金の鶏(リアル寄り)。調べた事(実物の雄鶏の体): 卵形の胴で胸を張り、背は尾へ向けて下がってから尾羽が高く弧を描く(鎌羽)。
    首には細長い蓑毛(ハックル)が肩へ垂れ、腰にも鞍毛が垂れる。頭は小さく、単冠(ぎざぎざのとさか)が額から後頭部へ、嘴の下に肉垂が 2 枚、
    耳の下に耳朶。嘴は短く下へ曲がる。脚は羽毛の腿の下に鱗の脛(跗蹠)、脛の後ろに蹴爪、指は前 3 本・後ろ 1 本。歩く時は首を前後に振る
    (片足の接地ごとに 1 回)。驚くと翼を半ば広げて走る。
    コンセプト: 羽が金属の金に変わった鶏(宝)。とさかと肉垂だけは血の通った赤で、生き物らしさを残す。羽の縁と目に金の光(発光)。
    骨: body > torso(> neck0 > neck1 > head(> comb・wattle)、arm_l/arm_r(たたんだ翼)、tail > sickle)、thigh/shin/foot_*。"""
    m = Model()
    GOLD, GOLD_D, GOLD_L, COMB, BEAK, SHANK, EYE, GLOW, LOBE, CLAW, WICK, SPARK, CRACK = range(13)
    mats = {GOLD: ('metal', (226, 176, 58)), GOLD_D: ('metal', (164, 112, 34)), GOLD_L: ('metal', (252, 216, 110)), COMB: ('skin', (204, 44, 36)),
            BEAK: ('bone', (238, 198, 96)), SHANK: ('hide', (230, 184, 74)), EYE: ('eye', (255, 150, 40)), GLOW: ('glow', (255, 232, 150)),
            LOBE: ('skin', (236, 220, 190)), CLAW: ('bone', (96, 74, 40)),
            WICK: ('leather', (70, 52, 36)), SPARK: ('glow', (255, 150, 50)), CRACK: ('glow', (255, 110, 40))}
    body = m.part(m.root, (0, 14.0, 0), name='body')
    torso = m.part(body, (0, 0, 0), (rad(-14), 0, 0), name='torso')
    m.box(torso, GOLD, -3.5, -3.4, -4.5, 7, 6.6, 9.5)                          # 胴(卵形の芯)
    m.box(torso, GOLD, -3.0, -2.8, -6.0, 6, 5.4, 1.6)                          # 張った胸
    m.box(torso, GOLD_D, -2.6, 3.0, -4.0, 5.2, 1.0, 6.5)                       # 腹(影)
    m.box(torso, GOLD_L, -2.8, -4.0, 1.0, 5.6, 1.0, 4.0)                       # 腰の鞍毛(上)
    for k_, sx in enumerate((-2.6, -1.0, 0.6, 2.2)):                           # 鞍毛の垂れ(腰の脇へ)
        m.box(torso, GOLD_L, sx - 0.4, -3.6, 4.0 + 0.3 * k_, 0.8, 3.6, 1.2)
    tail = m.part(torso, (0, -2.2, 4.6), (rad(46), 0, 0), name='tail')         # 尾の付け根: 後ろ上へ立つ
    for tx, ln in ((-2.0, 5.0), (-0.7, 6.0), (0.7, 6.0), (2.0, 5.0)):           # 尾羽(覆い)
        m.box(tail, GOLD_D, tx - 0.6, -0.5, 0, 1.2, 1.0, ln)
    sickle = m.part(tail, (0, -0.2, 5.4), (rad(-8), 0, 0), name='sickle')      # 鎌羽: 尾の先から後ろへ折れて弧を描く
    for tx, ln in ((-1.4, 4.0), (0.0, 5.0), (1.4, 4.0)):
        m.box(sickle, GOLD_L, tx - 0.45, -0.4, 0, 0.9, 0.8, ln)
        tip = m.part(sickle, (tx, 0, ln), (rad(-62), 0, 0), name=None)        # 先は下へ垂れる
        m.box(tip, GOLD_L, -0.45, -0.4, 0, 0.9, 0.8, 3.0)
        m.box(tip, GLOW, -0.45, -0.4, 2.2, 0.9, 0.8, 0.8)                     # 先の光
    for s, sx in (('l', 1), ('r', -1)):                                        # たたんだ翼: 胴の脇に沿って後ろへ
        a = m.part(torso, (sx * 3.5, -2.4, -3.0), name='arm_' + s)
        x0 = 0 if sx > 0 else -1.1
        m.box(a, GOLD, x0, 0, 0, 1.1, 4.4, 6.5)                                # 雨覆
        m.box(a, GOLD_D, x0, 1.8, 2.5, 1.1, 3.2, 5.0)                          # 風切
        m.box(a, GLOW, x0 + (0.1 if sx > 0 else -0.1), 4.6, 3.0, 0.9, 0.5, 3.8) # 風切の縁の光
    for s, sx in (('l', 1), ('r', -1)):                                        # 脚: 羽毛の腿 > 鱗の脛 > 指
        th = m.part(body, (sx * 1.9, 2.4, 0.6), (rad(22), 0, 0), name='thigh_' + s)
        m.box(th, GOLD_D, -1.4, -0.6, -1.4, 2.8, 3.8, 2.8)
        sh = m.part(th, (0, 3.6, 0), (rad(-38), 0, 0), name='shin_' + s)
        m.box(sh, SHANK, -0.6, 0, -0.6, 1.2, 4.6, 1.2)
        m.box(sh, CLAW, -0.3, 2.6, 0.5, 0.6, 0.6, 1.0)                         # 蹴爪
        ft = m.part(sh, (0, 4.6, 0), (rad(16), 0, 0), name='foot_' + s)
        m.box(ft, SHANK, -0.5, -0.2, -3.4, 1.0, 0.7, 3.8)                      # 中指
        m.box(ft, SHANK, -1.9, -0.2, -2.4, 1.6, 0.7, 0.8)                      # 外指・内指
        m.box(ft, SHANK, 0.3, -0.2, -2.4, 1.6, 0.7, 0.8)
        m.box(ft, SHANK, -0.4, -0.2, 0.2, 0.8, 0.7, 1.6)                       # 後ろ指
        m.box(ft, CLAW, -0.4, 0.0, -3.9, 0.8, 0.5, 0.6)
    n0 = m.part(torso, (0, -2.8, -4.4), (rad(-30), 0, 0), name='neck0')
    m.box(n0, GOLD, -1.6, -4.0, -1.6, 3.2, 4.6, 3.2)
    for k_, (hx, hz) in enumerate(((-1.8, -0.6), (1.0, -0.6), (-1.8, 0.8), (1.0, 0.8), (-0.4, 1.4))):   # 蓑毛: 首から肩へ垂れる細長い羽
        m.box(n0, GOLD_L, hx, -4.2, hz, 0.8, 5.0 + 0.4 * (k_ % 2), 0.9)
    n1 = m.part(n0, (0, -4.0, 0), (rad(18), 0, 0), name='neck1')
    m.box(n1, GOLD_L, -1.4, -3.0, -1.4, 2.8, 3.4, 2.8)
    head = m.part(n1, (0, -3.0, 0), (rad(12), 0, 0), name='head')
    m.box(head, GOLD_L, -1.5, -2.2, -2.6, 3.0, 2.8, 3.6)
    m.box(head, BEAK, -0.7, -1.2, -4.1, 1.4, 1.0, 1.6)                         # 上の嘴
    m.box(head, BEAK, -0.6, -1.2, -4.6, 1.2, 1.6, 0.6)                         # 嘴の先(下へ曲がる)
    m.box(head, BEAK, -0.6, -0.2, -3.8, 1.2, 0.6, 1.2)                         # 下の嘴
    m.box(head, LOBE, -1.7, -0.6, -0.6, 0.4, 1.0, 1.0)                         # 耳朶
    m.box(head, LOBE, 1.3, -0.6, -0.6, 0.4, 1.0, 1.0)
    comb = m.part(head, (0, -2.2, -1.2), name='comb')                           # 単冠: 額から後頭部へ、ぎざぎざ 5 つ
    m.box(comb, COMB, -0.4, -1.0, -2.4, 0.8, 1.0, 4.6)
    for k_, (cz, ch) in enumerate(((-2.2, 1.0), (-1.2, 1.6), (-0.2, 1.9), (0.8, 1.6), (1.8, 1.2))):
        m.box(comb, COMB, -0.4, -1.0 - ch, cz, 0.8, ch, 0.8)
    wattle = m.part(head, (0, 0.4, -3.2), name='wattle')                         # 肉垂 2 枚
    m.box(wattle, COMB, -0.9, 0, -0.4, 0.8, 2.2, 1.0)
    m.box(wattle, COMB, 0.1, 0, -0.4, 0.8, 2.2, 1.0)
    # 爆ぜる体の予告(依頼者の指示 2026-12-07): 背から導火線が立ち、先で火花が散る。胴の金の殻に割れ目が走り、中の火が漏れる
    wick = m.part(torso, (1.0, -3.4, 1.8), (rad(18), 0, rad(-16)), name='wick')  # 背の後ろ寄り(首に隠れない)
    m.box(wick, WICK, -0.4, -3.6, -0.4, 0.8, 3.8, 0.8)
    wick2 = m.part(wick, (0, -3.6, 0), (rad(-45), 0, 0), name='wick2')           # 先は後ろへ曲がる
    m.box(wick2, WICK, -0.4, -2.4, -0.4, 0.8, 2.6, 0.8)
    spark = m.part(wick2, (0, -2.6, 0), name='spark')
    m.box(spark, SPARK, -1.0, -1.8, -1.0, 2.0, 2.0, 2.0)
    m.box(spark, GLOW, -0.5, -2.8, -0.5, 1.0, 1.0, 1.0)
    ground_biped(m, body, 0.5)
    decals = [(EYE, head, -1.55, -1.5, -1.8, 0.4, 0.8, 0.8), (EYE, head, 1.15, -1.5, -1.8, 0.4, 0.8, 0.8)]
    for sx in (-1, 1):                                                          # 脇腹の割れ目(ぎざぎざに 3 本の筋)
        x = 3.4 if sx > 0 else -3.6
        for (y0, z0, hh, ww) in ((-2.6, -3.0, 1.0, 2.0), (-1.6, -1.2, 1.0, 1.0), (-0.8, -0.4, 2.2, 1.0), (1.2, 0.4, 1.0, 2.2), (0.0, 2.4, 1.0, 1.0)):
            decals.append((CRACK, torso, x, y0, z0, 0.2, hh, ww))
    for (x0, y0, ww, hh) in ((-1.6, -2.4, 1.0, 2.0), (-0.8, -0.6, 2.0, 1.0), (0.6, 0.2, 1.0, 2.0)):   # 胸の割れ目
        decals.append((CRACK, torso, x0, y0, -6.1, ww, hh, 0.2))
    return m, mats, 8.0, decals


def golden_chicken_anims():
    """金の鶏の動き。歩き = せかせか歩き: 足は逆運動学で地面に固定し、片足の接地ごとに首を 1 回振る(頭が止まる相と突き出す相)。
    burst(導火 3 秒): 羽を逆立てて体が膨らみ、翼を広げて震え、震えが速くなっていく → 爆ぜる直前に最大に膨らむ。"""
    mob = 'golden_chicken'
    bp = Biped(Skel(golden_chicken()[0]), heel=0.3, ball=2.6)
    for s_ in ('l', 'r'): bp.legs[s_].bend = 1                                  # 踵が後ろへ出る(鳥の脚)

    def wings(pose, open_=0.0, flap=0.0):
        return pose.r('arm_l', z=-open_ - flap, y=-0.3 * open_).r('arm_r', z=open_ + flap, y=0.3 * open_)

    def flicker(pose, t, k=1.0):
        """導火線の火花のちらつき(大きさが不規則に脈打つ)と、線の揺れ。"""
        f = 0.5 + 0.5 * math.sin(t * 37.0) * math.sin(t * 23.0 + 1.0)
        pose.s('spark', 0.75 + (0.45 + 0.35 * k) * f)
        return pose.r('wick', z=4 * S(t, 0.7)).r('wick2', x=6 * S(t, 0.9, ph=0.3))

    def idle(t):
        br = S(t, 2.0)
        pose = Pose().p('body', y=0.12 * br).r('torso', x=1 * br)
        bp.place(pose)
        look = kp(t % 4.0, [(0, 0.0), (0.8, 0.0), (0.9, 1.0), (1.8, 1.0), (1.9, -0.8), (2.8, -0.8), (2.9, 0.0), (4.0, 0.0)])
        peck = kp(t % 4.0, [(0, 0.0), (3.0, 0.0), (3.15, 1.0), (3.3, 0.0), (3.45, 1.0), (3.6, 0.0), (4.0, 0.0)])
        pose.r('neck0', x=2 * br + 30 * peck).r('neck1', x=10 * peck).r('head', y=24 * look, x=-2 * br + 10 * peck)
        pose.r('tail', x=2 * br).r('sickle', x=3 * S(t, 2.0, ph=0.3)).r('wattle', x=4 * S(t, 1.0))
        flicker(pose, t)
        return wings(pose, 1.5 * br)

    # 歩き: 周期 0.5 秒・歩幅 9px(1.1 ブロック/秒)・接地率 0.6
    WL, WS, WD = 0.5, 9.0, 0.6

    def bob(p):
        """首振り(0 = 首を引き切る、1 = 突き出し切る)。1 周期に 2 回: 頭が止まる相 70%・突き出す相 30%。"""
        q = (2 * p + 0.15) % 1.0
        return 1 - q / 0.7 if q < 0.7 else sm((q - 0.7) / 0.3)

    def walk_extra(pose, p, yw):
        b = bob(p)
        pose.r('neck0', x=-8 + 18 * b).r('neck1', x=6 - 12 * b).r('head', x=2 - 6 * b, y=yw * 0.3)
        wings(pose, 2.0, 2.0 * math.sin(4 * math.pi * p))
        pose.r('tail', x=3 * math.cos(4 * math.pi * p)).r('sickle', x=4 * math.cos(4 * math.pi * p + 0.6)).r('wattle', x=10 * math.sin(4 * math.pi * p))
        flicker(pose, p * WL)
    walk = bp.gait(WL, WS, WD, lambda p: dict(dy=-0.3 + 0.3 * math.cos(4 * math.pi * (p - WD / 2)), lean=-1),
                   lift=2.6, strike=6, toe_off=36, yaw=5, roll=3, sway=0.4, extra=walk_extra)

    rest = Pose()
    bp.place(rest)
    W_ = MOVES[mob]['burst'][0] / 20.0

    def shake(t):
        f = max(0.05, 0.22 - 0.16 * min(1.0, t / W_))                           # 震えは導火が進むほど速く
        a_ = 4 + 10 * min(1.0, t / W_)
        p_ = P(torso=(a_ * 0.4 * S(t, f), 0, a_ * 0.5 * S(t, f, ph=0.25)), arm_l=(0, 0, -a_ * S(t, f)), arm_r=(0, 0, a_ * S(t, f)),
               head=(0, a_ * 1.2 * S(t, f * 1.3), 0))
        return flicker(p_, t, 1.0 + 2.0 * min(1.0, t / W_))                   # 火花は導火が進むほど大きく暴れる
    moves = {
        'burst': keyed(mob, 'burst', rest,
                       P(torso_s=1.28, neck0=(-22, 0, 0), neck1=(-10, 0, 0), head=(-14, 0, 0), arm_l=(0, -14, -64), arm_r=(0, 14, 64), tail=(18, 0, 0),
                         sickle=(14, 0, 0), comb_s=1.3, wattle_s=1.3, body_p=(0, -0.6, 0)),
                       P(torso_s=1.5, neck0=(-30, 0, 0), head=(-20, 0, 0), arm_l=(0, -20, -90), arm_r=(0, 20, 90), tail=(26, 0, 0), sickle=(20, 0, 0), body_p=(0, -1.2, 0)),
                       hit=0.5, shake=shake),
    }

    def hold(pose, k):
        pose.p('body', y=-0.4 * k)
        bp.place(pose)
        pose.r('neck0', x=-14 * k).r('head', x=-8 * k)
        wings(pose, 30 * k)

    def collapse(pose, k, dead):
        # 踵を折って腹から座り込み、翼が垂れ、首が前へ落ちる
        c = sm(k)
        pose.p('body', y=-5.0 * c)
        feet = {}
        for s_ in ('l', 'r'):
            x0 = bp.ankle0[s_][0]
            feet[s_] = (bp.ankle(x0 + 0.6 * c, 0.0), 0.0)
        bp.place(pose, feet)
        pose.r('neck0', x=30 * c).r('neck1', x=16 * c + 20 * dead).r('head', x=14 * c)
        wings(pose, 26 * c)
        return pose.r('tail', x=-20 * c).r('sickle', x=-10 * c)

    a = {'idle': sample(4.0, idle), 'walk': sample(WL, walk, step=WL / 24)}
    for mv in MOVES[mob]: a[mv] = moves[mv]
    a.update(reactions(hold=hold, collapse=collapse))
    pts = {}
    for s_ in ('l', 'r'):
        pts['heel_' + s_] = ('foot_' + s_, (0, -bp.ah, 0.3))
        pts['ball_' + s_] = ('foot_' + s_, (0, -bp.ah, -2.6))
    return a, [gait_entry('walk', WL, WS, 0.0)], {'walk': (walk, WL, WS)}, pts


MOBS['golden_chicken'] = (golden_chicken, golden_chicken_anims, 'burst')


# ================================================================== 主の魚(釣り。依頼者の決定 2026-12-13「五体自作」。docs/notes/p4-fishing.md)
# 主の池に 1 匹ずつ。Hands-On Fishing は AbstractFish の実体を針へ泳がせ、掛かった魚を重さで 1.0〜1.8 倍に描く(Catches.scale)。
# 模型の長さ = 重さの一番軽い時の体長(L0)。Hands-On の体長 = 当たり判定の幅 + 0.1(CatchRoll.bodyLength)なので、Java の幅 = L0 − 0.1。
# 力は重さで決まり、体長 6 ブロック以上は怪物級の力 6(CatchRoll.power)。大きく描かれた時(1.8 倍)も力が変わらないよう、
# 力 3〜5 の主は 1.8 × L0 < 6 にした(案の表の体長は 1.8 倍の時の長さ。グラシエは案の 6 → 5.9)。ノクトは L0 = 6 で、いつも力 6。
# 動き(全部の主で同じ名前): idle = 池を回る、swim = 速く泳ぐ、thrash = 掛かって暴れる、leap = 跳ねる(水から出て体をひねって落ちる)、
# ram = 体当たり、cast = 体を反らせて呼ぶ(渦・根・泡・冷気・暗がり)、spit = 首を振って飛ばす(鰭・氷柱・小魚)。
# 骨の約束: body > head > jaw、body > tail1 > tail2 > tail3 > fin、body > fin_l / fin_r(胸びれ)。体の一部の飾りは魚ごとの骨(extra で動かす)。
LORD_FISH_LEN = {'lord_moon_eye': 1.67, 'lord_moss_ancient': 2.22, 'lord_glass_spring': 2.78, 'lord_star_ice': 3.28, 'lord_silt_ancient': 6.0}
LORD_FISH_MOVES = ['swim', 'thrash', 'leap', 'ram', 'cast', 'spit']
EXTRA_STRIPS = {}


def lord_fish_anims(mob, amp=1.0, leap_h=24.0, extra=None):
    """主の魚の動き(設計の大きさ。位置は模型と一緒に scale_anims で直す)。extra(pose, t, kind, k): 魚ごとの飾りの骨を動かす(k = 技の強さ 0〜1)。"""
    def X(p, t, kind, k=0.0):
        if extra: extra(p, t, kind, k)
        return p

    def wave(p, t, L, a):
        p.r('body', y=a * 4 * S(t, L))
        p.r('tail1', y=a * 9 * S(t, L, ph=-0.12)).r('tail2', y=a * 13 * S(t, L, ph=-0.25)).r('tail3', y=a * 16 * S(t, L, ph=-0.38))
        p.r('fin', y=a * 20 * S(t, L, ph=-0.5)).r('head', y=-a * 3 * S(t, L, ph=0.1))
        return p

    def fins(p, t, L, a):
        return p.r('fin_l', y=a * 16 * S(t, L), z=a * 10 * S(t, L, ph=0.25)).r('fin_r', y=-a * 16 * S(t, L), z=-a * 10 * S(t, L, ph=0.25))

    def idle(t):
        p = wave(Pose(), t, 3.0, 0.5 * amp)
        fins(p, t, 1.5, 0.8).r('jaw', x=4 + 4 * S(t, 3.0)).p('body', y=0.4 * S(t, 3.0))
        return X(p, t, 'idle')

    def swim(t):
        p = wave(Pose(), t, 1.2, amp)
        fins(p, t, 0.6, 1.0).r('jaw', x=3)
        return X(p, t, 'swim')

    def thrash(t):
        p = wave(Pose(), t, 0.8, 1.6 * amp)
        fins(p, t, 0.4, 1.4).r('jaw', x=18 + 10 * S(t, 0.4)).r('body', z=12 * S(t, 1.6), x=-6 * S(t, 0.8, ph=0.25))
        p.r('head', y=10 * S(t, 0.4)).p('body', y=1.0 * S(t, 0.8))
        return X(p, t, 'thrash', 1.0)

    def leap(t):
        # 水中で溜めて(尾を引く)、斜めに跳び出し、宙で体を反らせ、頭から落ちて水しぶき
        y = kp(t, [(0, 0.0), (0.2, -2.0), (0.6, leap_h), (0.95, leap_h * 0.85), (1.35, -3.0), (1.6, 0.0)])
        pitch = kp(t, [(0, 0.0), (0.2, 12.0), (0.45, -50.0), (0.8, -10.0), (1.15, 45.0), (1.4, 25.0), (1.6, 0.0)])
        bend = kp(t, [(0, 0.0), (0.2, -20.0), (0.5, 15.0), (0.8, 30.0), (1.15, -15.0), (1.6, 0.0)])
        p = Pose().p('body', y=y).r('body', x=pitch, z=kp(t, [(0, 0.0), (0.6, 0.0), (0.95, 40.0), (1.35, 10.0), (1.6, 0.0)]))
        p.r('tail1', x=bend * 0.6).r('tail2', x=bend * 0.8).r('tail3', x=bend).r('fin', x=bend * 0.8, y=25 * S(t, 0.3))
        p.r('jaw', x=kp(t, [(0, 4.0), (0.5, 30.0), (1.2, 10.0), (1.6, 4.0)]))
        p.r('fin_l', y=40, z=30).r('fin_r', y=-40, z=-30)
        return X(p, t, 'leap', kp(t, [(0, 0.0), (0.5, 1.0), (1.2, 1.0), (1.6, 0.0)]))

    def ram(t):
        # S 字に溜めて、頭から一直線に突っ込む
        w = sm(min(1.0, t / 0.45))
        hit = kp(t, [(0.45, 0.0), (0.6, 1.0), (0.85, 1.0), (1.2, 0.0)])
        p = Pose().r('body', y=-16 * w * (1 - hit)).r('tail1', y=26 * w * (1 - hit)).r('tail2', y=-20 * w * (1 - hit)).r('tail3', y=18 * w * (1 - hit))
        p.p('body', z=3 * w * (1 - hit) - 12 * hit).r('head', x=10 * hit).r('jaw', x=4 + 34 * hit)
        p.r('fin_l', y=-30 * hit, z=20 * w).r('fin_r', y=30 * hit, z=-20 * w).r('fin', y=30 * S(t, 0.25) * hit)
        return X(p, t, 'ram', max(w * (1 - hit), hit))

    def cast(t):
        # 頭を上げて体を反らせ、鰭を広げて震える(呼ぶ・渦・冷気・暗がり)
        k = kp(t, [(0, 0.0), (0.35, 1.0), (1.25, 1.0), (1.6, 0.0)])
        p = Pose().r('body', x=-22 * k).r('tail1', x=10 * k).r('tail2', x=12 * k).r('tail3', x=10 * k).r('head', x=-10 * k)
        p.r('jaw', x=40 * k).r('fin_l', y=50 * k, z=35 * k).r('fin_r', y=-50 * k, z=-35 * k).p('body', y=3 * k)
        p.r('body', z=4 * k * S(t, 0.15)).r('fin', y=14 * k * S(t, 0.2))
        return X(p, t, 'cast', k)

    def spit(t):
        # 首を引いて、振り抜いて飛ばす
        back = kp(t, [(0, 0.0), (0.35, 1.0), (0.45, -0.6), (0.7, -0.4), (1.0, 0.0)])
        p = Pose().r('body', x=-12 * back, y=-14 * back).r('head', x=-12 * back).r('jaw', x=max(0.0, -back) * 50 + 6)
        p.r('tail1', y=20 * back).r('tail2', y=16 * back).r('fin_l', y=40 * max(0.0, -back), z=20).r('fin_r', y=-40 * max(0.0, -back), z=-20)
        return X(p, t, 'spit', abs(back))

    a = {'idle': sample(3.0, idle), 'swim': sample(1.2, swim), 'thrash': sample(0.8, thrash, step=0.025),
         'leap': sample(1.6, leap, loop=False), 'ram': sample(1.2, ram, loop=False), 'cast': sample(1.6, cast, loop=False),
         'spit': sample(1.0, spit, loop=False)}
    EXTRA_STRIPS[mob] = list(LORD_FISH_MOVES)
    return a, [], {}, {}


# 当たり判定の高さ(ブロック。Java の LordFish.Kind と同じ値)。模型の胴の真ん中を判定の真ん中へ置く(Hands-On は判定の高さの半分を体の芯として回す)
LORD_FISH_H = {'lord_moon_eye': 0.45, 'lord_moss_ancient': 0.5, 'lord_glass_spring': 0.9, 'lord_star_ice': 0.7, 'lord_silt_ancient': 1.6}


def _lord(build, mob, design_len):
    """設計の長さ design_len の模型を、主の体長 LORD_FISH_LEN へ縮める・伸ばす倍率。"""
    return LORD_FISH_LEN[mob] * 16.0 / design_len


def _lord_model(build, mob, design_len):
    """主の模型: 体長へ合わせて拡縮し、前後の真ん中を実体の真ん中へ(口が判定の前の縁に来る。Hands-On は口を判定の前の縁とみなす)、
    胴の真ん中を判定の高さの真ん中へ動かす。"""
    m, mats, hurt_y, decals = scale_model(build(), _lord(build, mob, design_len))
    lo, hi = [1e9], [-1e9]

    def walk(part, oz):
        z0 = oz + part.off[2]
        for (_, x, y, z, w, h, d) in part.cubes:
            lo[0], hi[0] = min(lo[0], z0 + z), max(hi[0], z0 + z + d)
        for c in part.children: walk(c, z0)
    walk(m.root, 0.0)
    cz = (lo[0] + hi[0]) / 2
    body = next(c for c in m.root.children if c.name == 'body')
    dy = (24 - LORD_FISH_H[mob] * 8) - body.off[1]
    for c in m.root.children:
        c.off = (c.off[0], c.off[1] + dy, c.off[2] - cz)
    return m, mats, hurt_y, decals


def lord_moon_eye():
    """月眼の大魚(リーフェ平原の主。月見の池。体長 1.67 ブロック、掛かると 3 まで)。
    調べた事(2026-12-13 に Web で調査):
    - モチーフ = ムーンアイ(Hiodon tergisus。北米の川)。銀色で左右に平たく体高が高い(体高は体長の 1/3.1〜3.4)。目がとても大きく、
      暗がりで反射層(タペタム)が光るので「月の目」。背は緑がかった銀、腹は銀白。背びれは尻びれの真上の後ろ寄り、尾びれは二叉。
      腹の真ん中に腹びれから肛門まで肉の竜骨。頭に鱗が無く、口は先にあって歯が多い。水面近くで夕方と夜に虫や小魚を目で追って食べる。
    - モンハンの近いモンスター = イソネミクニ(海竜種。人魚のような鰭を持ち、鰭を投げ、粉で眠らせる)と、ガノトトス(水から跳び出して体当たり)。
      考え方だけ借りる: 水から跳ねて体ごとぶつかる・目くらまし(ここでは水しぶきと月の光)。形・名前・絵は写さない。
    コンセプト(月見の池の主。池の小島の月の祠に祀られる): 月ばかり見上げていた魚の額に、満月が水晶になって生えた。背びれは三日月の刃に変わり、
    縁が月光で光る。体の横の線に月の満ち欠けの光の点が並ぶ。月光で水辺の物を引き寄せる。
    骨: body > head > jaw・moon(額の満月)、body > blade(三日月の刃)、body > tail1 > tail2 > tail3 > fin、body > fin_l/fin_r・pel_l/pel_r。"""
    m = Model()
    BACK, SILVER, BELLY, FIN, EYE, MOON, GLOW, BLADE, MOUTH, KEEL = range(10)
    mats = {BACK: ('scales', (92, 128, 108)), SILVER: ('scales', (204, 212, 220)), BELLY: ('scales', (240, 240, 234)), FIN: ('membrane', (176, 186, 196)),
            EYE: ('eye', (236, 232, 196)), MOON: ('crystal', (224, 232, 252)), GLOW: ('glow', (214, 230, 255)), BLADE: ('crystal', (170, 196, 236)),
            MOUTH: ('flat', (80, 40, 48)), KEEL: ('flesh', (228, 214, 210))}
    body = m.part(m.root, (0, 17.0, 0), name='body')                          # 胴の真ん中(左右に平たく、体高が高い)
    m.box(body, SILVER, -2.0, -5.0, -7.0, 4.0, 10.0, 14.0)
    m.box(body, BACK, -2.1, -5.1, -7.0, 4.2, 3.0, 14.0)                       # 緑がかった銀の背
    m.box(body, BELLY, -1.8, 3.2, -6.5, 3.6, 2.0, 13.0)
    m.box(body, KEEL, -0.4, 5.0, -2.0, 0.8, 0.8, 8.0)                         # 腹の肉の竜骨
    for i, (z, ph) in enumerate(((-5.0, 0), (-2.0, 1), (1.0, 2), (4.0, 3))):  # 体の横の線の月の満ち欠け(新月 → 満月)
        for sx in (1, -1):
            m.box(body, GLOW, sx * 2.0 - (0.2 if sx > 0 else 0.1), -0.6, z, 0.3, 1.2, 0.4 + 0.4 * ph)
    blade = m.part(body, (0, -4.6, -3.0), name='blade')                       # 三日月の刃(背びれが変わった。前から立ち上がり後ろへ反る鎌。縁が光る)
    R, N = 11.0, 10
    for i in range(N + 1):                                                    # 中心 (z=R, y=0) の四分円の外の縁から、中心へ向けて刃の幅だけ埋める(真ん中ほど太い)
        a = math.pi - (math.pi / 2) * i / N
        z, y = R + R * math.cos(a), -R * math.sin(a)
        wdt = 0.6 + 4.4 * math.sin(math.pi * i / N) ** 0.8
        zi, yi = z - math.cos(a) * wdt, y + math.sin(a) * wdt                 # 内の縁
        z0, z1, y0, y1 = min(z, zi) - 0.6, max(z, zi) + 0.6, min(y, yi) - 0.6, max(y, yi) + 0.6
        m.box(blade, BLADE, -0.4, y0, z0, 0.8, y1 - y0, z1 - z0)
        if 0 < i < N:
            m.box(blade, GLOW, -0.25, y - 0.9 + 0.5 * math.sin(a), z - 0.5 - 0.5 * math.cos(a), 0.5, 0.8, 1.0)   # 外の縁の月光
    m.box(blade, GLOW, -0.25, -R - 0.5, R + 0.4, 0.5, 0.8, 2.0)                # 後ろへ尖った先
    head = m.part(body, (0, 0.2, -7.0), name='head')
    m.box(head, SILVER, -1.8, -4.6, -6.5, 3.6, 8.6, 6.5)                      # 頭(鱗が無い。短く、高い)
    m.box(head, BACK, -1.9, -4.7, -6.0, 3.8, 2.0, 6.0)
    m.box(head, SILVER, -1.4, -2.6, -8.2, 2.8, 4.2, 1.8)                      # 口先
    m.box(head, MOUTH, -1.0, 0.2, -8.3, 2.0, 0.6, 0.4)
    for sx in (1, -1):                                                        # とても大きな目(銀の虹彩が暗がりで光る。丸く見えるよう十字に重ねる)
        ex = sx * 1.8 - (0.3 if sx > 0 else 0.0)
        m.box(head, EYE, ex, -2.4, -6.2, 0.3, 2.8, 3.6)
        m.box(head, EYE, ex, -2.9, -5.7, 0.3, 3.8, 2.6)
        m.box(head, MOUTH, ex + sx * 0.05, -1.7, -5.2, 0.3, 1.6, 1.6)          # 瞳
    jaw = m.part(head, (0, 1.0, -6.5), name='jaw')
    m.box(jaw, BELLY, -1.3, 0.0, -1.8, 2.6, 1.0, 2.2)
    moon = m.part(head, (0, -4.6, -3.2), (rad(-20), 0, 0), name='moon')       # 額の満月の水晶(丸に見えるよう十字に重ねる)
    m.box(moon, MOON, -2.6, -4.6, -0.6, 5.2, 3.6, 1.2)
    m.box(moon, MOON, -1.8, -5.4, -0.7, 3.6, 5.2, 1.4)
    m.box(moon, MOON, -3.0, -4.0, -0.5, 6.0, 2.4, 1.0)
    m.box(moon, GLOW, -1.2, -4.6, -0.9, 2.4, 3.4, 0.4)                        # 月の芯
    m.box(moon, MOON, -0.8, -1.2, -0.4, 1.6, 1.4, 0.8)                        # 額に埋まる根
    for s_, sx in (('l', 1), ('r', -1)):
        f = m.part(body, (sx * 2.0, 2.4, -6.0), (0, sx * rad(-35), sx * rad(25)), name='fin_' + s_)   # 胸びれ
        m.box(f, FIN, 0 if sx > 0 else -0.5, -0.2, 0, 0.5, 1.8, 4.0)
        pv = m.part(body, (sx * 1.2, 4.6, 0.0), (rad(20), 0, sx * rad(30)), name='pel_' + s_)        # 腹びれ(腹の真ん中)
        m.box(pv, FIN, -0.3, 0, 0, 0.6, 2.4, 2.4)
    t1 = m.part(body, (0, 0.0, 7.0), name='tail1')
    m.box(t1, SILVER, -1.7, -4.2, 0, 3.4, 8.2, 6.0)
    m.box(t1, BACK, -1.8, -4.3, 0, 3.6, 2.4, 6.0)
    m.box(t1, BELLY, -1.4, 2.6, 0, 2.8, 1.4, 5.0)
    m.box(t1, FIN, -0.3, 3.8, 1.0, 0.6, 3.0, 5.0)                             # 尻びれ(刃の真下)
    t2 = m.part(t1, (0, 0.0, 6.0), name='tail2')
    m.box(t2, SILVER, -1.3, -2.9, 0, 2.6, 5.6, 5.0)
    m.box(t2, BACK, -1.4, -3.0, 0, 2.8, 1.6, 5.0)
    t3 = m.part(t2, (0, 0.0, 5.0), name='tail3')
    m.box(t3, SILVER, -0.9, -1.6, 0, 1.8, 3.2, 3.0)
    fin = m.part(t3, (0, 0.0, 2.8), name='fin')                               # 二叉の尾びれ(先が月光で光る)
    for sy, ang in ((-1, 32), (1, -32)):
        lobe = m.part(fin, (0, 0, 0), (rad(ang), 0, 0))
        m.box(lobe, FIN, -0.3, -1.4, 0, 0.6, 2.8, 5.0)
        m.box(lobe, FIN, -0.3, -1.0, 5.0, 0.6, 2.0, 2.2)
        m.box(lobe, GLOW, -0.2, -0.7, 7.0, 0.4, 1.4, 0.9)
    m.box(fin, FIN, -0.3, -1.6, 0, 0.6, 3.2, 2.6)
    decals = []
    return m, mats, 9.0, decals


def lord_moon_eye_extra(p, t, kind, k):
    """額の満月は脈打たず(拡縮をしない)、刃は泳ぎに遅れて揺れる。呼ぶ時は刃が立ち、月が前を向く。"""
    p.r('blade', x=-6 * k if kind == 'cast' else 2 * S(t, 1.5), z=3 * S(t, 1.2, ph=0.3))
    p.r('moon', x=-14 * k if kind in ('cast', 'leap') else 0)
    p.r('pel_l', z=8 * S(t, 1.0)).r('pel_r', z=-8 * S(t, 1.0))


def lord_moss_ancient():
    """苔鎧の古魚(エルダ大森林の主。沈み木の淵。体長 2.22 ブロック、掛かると 4 まで)。
    調べた事(2026-12-13 に Web で調査):
    - モチーフ = ピラルクー(Arapaima gigas。アマゾン。淡水で一番大きな魚の一つ、3m・200kg)。魚雷形で、頭は平たく骨ばって銅を帯びた緑、口は上を向く。
      背びれと尻びれは尾のすぐ前まで下がって、尾と一緒に大きな櫂になる。尾は太く短い。鱗は大きく黒緑で、尾へ向かって赤い斑(「赤い魚」= ピラルクー)。
      鱗は硬い外の層と、合板のように重なる膠原の層でできた鎧。浮き袋で空気を吸うので、10〜20 分ごとに水面へ上がる。
    - モンハンの近いモンスター = ジュラトドス(魚竜種。沼の泥を体に塗って鎧にし、水の下から跳ね上がって襲う)。
      考え方だけ借りる: 周りの物(ここでは沈んだ木)を鎧にする・水の底から突き上げる(ここでは根の棘)。形・名前・絵は写さない。
    コンセプト(沈み木の淵の主): 倒れた大木と一緒に淵の底で眠り続けた古い魚。鱗の鎧が樹皮に置き換わり、苔むした板が重なる。
    背に若木が根を張って枝を伸ばし、蔓が脇腹に垂れる。若木の芽と苔の所々が森の光で光る。尾の赤い斑は残る。
    骨: body > head > jaw、body > tree > vine_l/vine_r、body > tail1 > tail2 > tail3 > fin(櫂)、body > fin_l/fin_r。"""
    m = Model()
    BARK, BARK2, MOSS, MOSS2, BELLY, HEAD, RED, FIN, EYE, GLOW, LEAF, MOUTH, VINE = range(13)
    mats = {BARK: ('wood', (92, 70, 50)), BARK2: ('wood', (70, 54, 40)), MOSS: ('moss', (86, 128, 58)), MOSS2: ('moss', (60, 98, 44)),
            BELLY: ('scales', (196, 190, 160)), HEAD: ('hide', (112, 116, 70)), RED: ('scales', (176, 58, 40)), FIN: ('membrane', (70, 62, 50)),
            EYE: ('eye', (240, 200, 90)), GLOW: ('glow', (170, 240, 120)), LEAF: ('moss', (104, 160, 64)), MOUTH: ('flat', (60, 30, 30)),
            VINE: ('moss', (70, 110, 46))}
    body = m.part(m.root, (0, 18.0, 0), name='body')                          # 魚雷形の胴
    m.box(body, BARK, -4.5, -4.5, -7.0, 9.0, 9.0, 14.0)
    m.box(body, BELLY, -4.0, 3.2, -6.5, 8.0, 1.8, 13.0)
    for i, z in enumerate((-6.5, -2.5, 1.5)):                                 # 樹皮の鱗の板(重なって段になる。後ろの板が前の板に被る)
        for sx in (1, -1):
            m.box(body, BARK2 if i % 2 else BARK, sx * 4.6 - (1.0 if sx > 0 else 0.0), -4.0, z, 1.0, 6.0, 4.6)
            m.box(body, MOSS2, sx * 4.7 - (0.8 if sx > 0 else 0.2), -4.6, z + 0.5, 1.0, 1.6, 3.6)     # 板の上の縁の苔
    m.box(body, MOSS, -4.8, -5.4, -6.8, 9.6, 1.6, 13.0)                      # 背の苔
    for (x, z) in ((-3.0, -4.0), (2.4, 0.5), (-1.0, 4.0)):                   # 苔の中で光る所
        m.box(body, GLOW, x, -5.7, z, 1.2, 0.4, 1.2)
    head = m.part(body, (0, 0.4, -7.0), name='head')                          # 平たく骨ばった頭(銅を帯びた緑)
    m.box(head, HEAD, -4.2, -3.6, -7.0, 8.4, 6.8, 7.0)
    m.box(head, HEAD, -3.4, -2.6, -9.6, 6.8, 4.6, 2.8)
    m.box(head, BARK2, -4.3, -3.8, -5.5, 8.6, 1.2, 5.0)                       # 頭の上の樹皮の兜
    m.box(head, MOSS, -3.0, -4.4, -4.0, 6.0, 0.8, 3.0)
    for sx in (1, -1):
        m.box(head, EYE, sx * 4.2 - (0.3 if sx > 0 else 0.0), -1.8, -7.2, 0.3, 1.4, 1.4)
        m.box(head, MOUTH, sx * 4.25 - (0.3 if sx > 0 else 0.0), -1.4, -6.8, 0.3, 0.6, 0.6)
    jaw = m.part(head, (0, 0.6, -9.6), (rad(-14), 0, 0), name='jaw')          # 上を向いた口
    m.box(jaw, BELLY, -3.2, -0.2, 0.0, 6.4, 2.2, 5.0)
    m.box(jaw, MOUTH, -2.8, -0.6, 0.2, 5.6, 0.5, 4.4)
    tree = m.part(body, (0, -5.4, -1.0), name='tree')                         # 背に根を張った若木
    for (x, z, ang) in ((-2.4, -1.0, 40), (2.4, 0.5, -40), (0.0, 2.6, 0), (-1.2, -2.6, 20)):       # 背を這う根
        r_ = m.part(tree, (x * 0.3, 0.2, z * 0.3), (0, rad(ang), 0))
        m.box(r_, BARK2, -0.5, -0.4, -0.5, 1.0, 0.8, 4.4)
    m.box(tree, BARK, -0.9, -9.0, -0.9, 1.8, 9.0, 1.8)                        # 幹
    b1 = m.part(tree, (0, -6.0, 0), (rad(30), 0, rad(35)))
    m.box(b1, BARK, -0.5, -5.0, -0.5, 1.0, 5.0, 1.0)
    b2 = m.part(tree, (0, -7.5, 0), (rad(-25), 0, rad(-40)))
    m.box(b2, BARK, -0.5, -4.4, -0.5, 1.0, 4.4, 1.0)
    for (part_, y) in ((tree, -9.0), (b1, -5.0), (b2, -4.4)):                 # 葉の房と光る芽
        m.box(part_, LEAF, -2.4, y - 3.2, -2.4, 4.8, 3.4, 4.8)
        m.box(part_, MOSS2, -1.8, y - 3.8, -1.8, 3.6, 0.8, 3.6)
        m.box(part_, GLOW, -0.5, y - 4.2, -0.5, 1.0, 0.8, 1.0)
    for s_, sx in (('l', 1), ('r', -1)):                                      # 枝から脇腹へ垂れる蔓
        v = m.part(tree, (sx * 2.0, -6.0, 0.5), (0, 0, sx * rad(-28)), name='vine_' + s_)
        m.box(v, VINE, -0.35, 0.0, -0.35, 0.7, 9.0, 0.7)
        m.box(v, LEAF, -0.9, 3.0, -0.6, 1.8, 1.2, 1.2)
        m.box(v, LEAF, -0.9, 7.0, -0.6, 1.8, 1.2, 1.2)
        m.box(v, GLOW, -0.3, 9.0, -0.3, 0.6, 0.8, 0.6)
        f = m.part(body, (sx * 4.5, 2.6, -5.5), (0, sx * rad(-40), sx * rad(30)), name='fin_' + s_)   # 胸びれ
        m.box(f, FIN, 0 if sx > 0 else -0.6, -0.3, 0, 0.6, 2.2, 4.0)
    t1 = m.part(body, (0, 0.0, 7.0), name='tail1')
    m.box(t1, BARK, -4.0, -4.0, 0, 8.0, 8.0, 6.0)
    m.box(t1, BELLY, -3.4, 2.8, 0, 6.8, 1.4, 5.5)
    m.box(t1, MOSS, -4.2, -4.8, 0, 8.4, 1.4, 5.5)
    for sx in (1, -1):
        m.box(t1, RED, sx * 4.0 - (0.4 if sx > 0 else 0.0), -1.0, 1.5, 0.4, 3.0, 3.0)        # 赤い斑(尾へ向かって増える)
    t2 = m.part(t1, (0, 0.0, 6.0), name='tail2')
    m.box(t2, BARK2, -3.2, -3.4, 0, 6.4, 6.8, 6.0)
    for sx in (1, -1):
        m.box(t2, RED, sx * 3.2 - (0.4 if sx > 0 else 0.0), -2.4, 0.5, 0.4, 5.0, 5.0)
    m.box(t2, FIN, -0.5, -7.6, 0.5, 1.0, 4.4, 5.5)                            # 後ろへ下がった背びれ(尾と一緒に櫂)
    m.box(t2, FIN, -0.5, 3.2, 0.5, 1.0, 4.2, 5.5)                             # 尻びれ
    m.box(t2, RED, -0.55, -7.6, 4.0, 1.1, 4.0, 1.6)
    m.box(t2, RED, -0.55, 3.6, 4.0, 1.1, 3.6, 1.6)
    t3 = m.part(t2, (0, 0.0, 6.0), name='tail3')
    m.box(t3, BARK, -2.2, -2.6, 0, 4.4, 5.2, 3.0)
    fin = m.part(t3, (0, 0.0, 2.8), name='fin')                                # 太く短い丸い尾(縁が赤い)
    m.box(fin, FIN, -0.6, -4.2, 0, 1.2, 8.4, 4.0)
    m.box(fin, RED, -0.65, -4.4, 3.0, 1.3, 8.8, 1.6)
    m.box(fin, FIN, -0.6, -3.0, 4.4, 1.2, 6.0, 0.8)
    return m, mats, 10.0, []


def lord_moss_ancient_extra(p, t, kind, k):
    """若木は泳ぎに遅れて揺れ、蔓は振り子のように垂れる。根の棘を呼ぶ時は若木が光って伸び上がる。"""
    sway = 4 * S(t, 2.0, ph=0.2) + (6 * k * S(t, 0.2) if kind in ('cast', 'thrash') else 0)
    p.r('tree', x=-sway * 0.5 - (10 * k if kind == 'leap' else 0), z=sway)
    p.r('vine_l', x=10 * S(t, 1.6), z=6 * S(t, 2.2) + (20 * k if kind == 'leap' else 0))
    p.r('vine_r', x=10 * S(t, 1.6, ph=0.4), z=-6 * S(t, 2.2) - (20 * k if kind == 'leap' else 0))


def lord_glass_spring():
    """涸れ泉の主(カルム荒野の主。涸れ谷の泉。体長 2.78 ブロック、掛かると 5 まで)。
    調べた事(2026-12-13 に Web で調査):
    - モチーフ = デビルズホールパプフィッシュ(Cyprinodon diabolis。ネバダの砂漠の洞穴の泉 1 か所だけに住む。2〜3cm)。頭と目が大きく、体は短くずんぐり。
      腹びれが無いのが決まった特徴。尾びれは丸い。雄は金属のような青で、全部の鰭の縁が黒く、背は金に光り、鰓蓋に紫の照り。雌と子は黄色っぽい。
      33 度の温かい泉の水。泉が涸れていく砂漠に取り残された魚(湖が縮んで、泉ごとに分かれた)。
    - モンハンの近いモンスター = イソネミクニ(鰭を投げ、外れた鰭は地面に刺さって残る)。考え方だけ借りる: 鰭を飛ばす・刺さった物が足場を邪魔する。
      形・名前・絵は写さない。
    コンセプト(涸れ谷の泉の主): 泉が涸れていく間、熱い砂に焼かれて体が砂漠のガラスに変わった。体の中を砂時計のように砂が流れ(泉の残りの時)、
    鰭は割れたガラスの刃になって縁が黒い(実物の黒い縁)。腹びれは無い。熱で湯気と泡を吹く。
    骨: body > head > jaw、body > dorsal(ガラスの刃の背びれ)・anal、body > tail1 > tail2 > tail3 > fin、body > fin_l/fin_r。"""
    m = Model()
    GLASS, GLASS2, EDGE, SAND, SANDG, GOLD, BLUE, VIOLET, EYE, MOUTH, BLACK = range(11)
    mats = {GLASS: ('crystal', (150, 206, 214)), GLASS2: ('crystal', (112, 168, 196)), EDGE: ('flat', (30, 34, 44)), SAND: ('stone', (232, 196, 128)),
            SANDG: ('glow', (255, 206, 120)), GOLD: ('gold', (222, 184, 92)), BLUE: ('scales', (60, 110, 190)), VIOLET: ('crystal', (150, 110, 200)),
            EYE: ('eye', (90, 170, 255)), MOUTH: ('flat', (50, 30, 40)), BLACK: ('flat', (20, 20, 26))}
    body = m.part(m.root, (0, 16.0, 0), name='body')                          # 短くずんぐりした胴(ガラス)
    m.box(body, GLASS, -4.2, -4.6, -6.0, 8.4, 9.2, 12.0)                      # 丸みのある胴(角を落とす)
    m.box(body, GLASS, -3.2, -6.0, -6.0, 6.4, 12.0, 12.0)
    m.box(body, GOLD, -1.0, -6.5, -5.5, 2.0, 0.8, 11.0)                       # 背の金の照りの筋
    m.box(body, BLUE, -4.3, 1.0, -5.5, 8.6, 3.4, 11.0)                        # 腹の側の青(雄の色が残る)
    m.box(body, BLUE, -3.3, 4.2, -5.5, 6.6, 1.9, 11.0)
    for sx in (1, -1):                                                        # 体の中を斜めに流れ落ちる砂(ガラスの窓越しに見える。光る砂の筋)
        x0 = sx * 4.25 - (0.3 if sx > 0 else 0.0)
        m.box(body, GLASS2, x0 - sx * 0.02, -4.4, -5.2, 0.3, 8.0, 10.4)        # 暗い窓(中が見える所)
        for i in range(9):
            z, y = -4.8 + i * 1.1, -4.0 + i * 0.75
            m.box(body, SAND, x0 + sx * 0.02, y, z, 0.3, 1.4, 1.2)
            if i % 2 == 0: m.box(body, SANDG, x0 + sx * 0.04, y + 0.3, z + 0.3, 0.3, 0.6, 0.6)
        m.box(body, SAND, x0 + sx * 0.02, 1.6, -1.0, 0.3, 1.8, 6.0)            # 下に溜まった砂の山(砂時計)
        m.box(body, SAND, x0 + sx * 0.02, 0.6, 0.8, 0.3, 1.2, 3.0)
    dorsal = m.part(body, (0, -6.0, -2.0), name='dorsal')                     # ガラスの刃の背びれ(割れた板が後ろへ並ぶ。縁が黒い)
    for i, (z, h) in enumerate(((0.0, 6.0), (2.4, 7.0), (4.8, 6.0), (7.0, 4.4))):
        sh = m.part(dorsal, (0, 0, z), (rad(-18), 0, 0))
        m.box(sh, GLASS2 if i % 2 else GLASS, -0.5, -h, -0.8, 1.0, h, 2.4)
        m.box(sh, EDGE, -0.55, -h - 0.4, -0.6, 1.1, 0.6, 2.0)
    head = m.part(body, (0, 0.0, -6.0), name='head')                          # 大きな頭
    m.box(head, GLASS, -4.0, -4.2, -7.5, 8.0, 8.4, 7.5)
    m.box(head, GLASS, -3.0, -5.4, -7.0, 6.0, 10.8, 7.0)
    m.box(head, GOLD, -1.0, -5.9, -6.5, 2.0, 0.6, 6.0)
    m.box(head, GLASS, -3.0, -2.6, -9.6, 6.0, 5.4, 2.2)
    for sx in (1, -1):
        m.box(head, VIOLET, sx * 4.0 - (0.4 if sx > 0 else 0.0), -2.0, -1.8, 0.4, 5.0, 1.8)   # 鰓蓋の紫の照り
        m.box(head, EYE, sx * 4.0 - (0.4 if sx > 0 else 0.0), -3.6, -6.6, 0.4, 3.0, 3.0)      # 大きな目(青く光る)
        m.box(head, BLACK, sx * 4.05 - (0.4 if sx > 0 else 0.0), -2.8, -5.8, 0.4, 1.4, 1.4)
    jaw = m.part(head, (0, 1.6, -9.6), name='jaw')
    m.box(jaw, GLASS2, -2.6, 0.0, 0.0, 5.2, 1.4, 3.6)
    m.box(jaw, MOUTH, -2.2, -0.4, 0.2, 4.4, 0.4, 3.0)
    for s_, sx in (('l', 1), ('r', -1)):                                      # 胸びれ(ガラスの刃。腹びれは無い)
        f = m.part(body, (sx * 4.2, 1.0, -4.0), (0, sx * rad(-30), sx * rad(30)), name='fin_' + s_)
        m.box(f, GLASS2, 0 if sx > 0 else -0.6, -0.5, 0, 0.6, 3.6, 4.8)
        m.box(f, EDGE, (0 if sx > 0 else -0.6), -0.6, 4.4, 0.65, 3.8, 0.6)
    anal = m.part(body, (0, 6.0, 3.0), name='anal')
    for i, z in enumerate((0.0, 2.2)):
        sh = m.part(anal, (0, 0, z), (rad(20), 0, 0))
        m.box(sh, GLASS2, -0.5, 0, -0.8, 1.0, 4.0, 2.2)
        m.box(sh, EDGE, -0.55, 3.6, -0.6, 1.1, 0.6, 1.8)
    t1 = m.part(body, (0, 0.0, 6.0), name='tail1')
    m.box(t1, GLASS, -3.4, -5.0, 0, 6.8, 10.0, 5.0)
    m.box(t1, BLUE, -3.5, 0.6, 0, 7.0, 3.6, 4.6)
    for sx in (1, -1):
        m.box(t1, SAND, sx * 3.45 - (0.3 if sx > 0 else 0.0), -3.0, 0.8, 0.3, 4.0, 1.6)
        m.box(t1, SANDG, sx * 3.5 - (0.3 if sx > 0 else 0.0), -1.4, 1.2, 0.3, 1.6, 0.6)
    t2 = m.part(t1, (0, 0.0, 5.0), name='tail2')
    m.box(t2, GLASS2, -2.4, -3.6, 0, 4.8, 7.2, 4.0)
    for sx in (1, -1):                                                        # 尾の付け根の縦の帯(雄の印)
        m.box(t2, BLACK, sx * 2.45 - (0.3 if sx > 0 else 0.0), -3.4, 1.4, 0.3, 6.8, 0.8)
    t3 = m.part(t2, (0, 0.0, 4.0), name='tail3')
    m.box(t3, GLASS, -1.6, -2.6, 0, 3.2, 5.2, 2.0)
    fin = m.part(t3, (0, 0.0, 1.8), name='fin')                                # 丸い尾びれ(割れたガラスの扇。縁が黒い)
    for i in range(5):
        ang = -50 + i * 25
        sh = m.part(fin, (0, 0, 0), (rad(ang), 0, 0))
        m.box(sh, GLASS2 if i % 2 else GLASS, -0.4, -1.2, 0, 0.8, 2.4, 7.0 - abs(i - 2) * 0.8)
        m.box(sh, EDGE, -0.45, -1.2, 6.4 - abs(i - 2) * 0.8, 0.9, 2.4, 0.7)
    return m, mats, 10.0, []


def lord_glass_spring_extra(p, t, kind, k):
    """ガラスの刃の背びれは鳴るように細かく震え、鰭を飛ばす時は大きく開いてから閉じる。"""
    p.r('dorsal', x=(20 * k if kind == 'spit' else -8 * k if kind == 'cast' else 2 * S(t, 0.9)))
    p.r('anal', x=-6 * k if kind == 'cast' else 2 * S(t, 0.9, ph=0.5))


def lord_star_ice():
    """星氷の主(グラシエ山脈の主。星落ちの湖。体長 3.28 ブロック、掛かると 5.9 まで)。
    調べた事(2026-12-13 に Web で調査):
    - モチーフ = Tide 2 の「ウラニアパイシーズ」(空想の魚。図鑑の文は「天から来た魚だと信じる釣り人が多い。釣った者に幸運を運ぶ」)と、
      うお座(Pisces。紐で結ばれた 2 匹の魚の星座)。体は細長く、尾びれは長い吹き流し。
    - モンハンの近いモンスター = ザボアザギル(両生種。体から出す液を凍らせて氷の鎧と棘をまとい、吐いた氷の塊が周りへ散って落ち、
      相手を氷で閉じ込める。氷の下から突き上げる)。考え方だけ借りる: 体から生える氷・周りに降る氷・凍らせて足止め。形・名前・絵は写さない。
    コンセプト(星落ちの湖の主): 湖に落ちた星を呑んだ魚。体の中の星の冷たさで、背と肩から氷の結晶が体を食い破って生え(芯が光る)、
    夜空の色の鱗に星座の光の点と線が浮かぶ。長い吹き流しの尾びれの先は凍る。
    骨: body > head > jaw、body > crystal(背の結晶の房)・crys_l/crys_r(肩の結晶)、body > tail1 > tail2 > tail3 > fin、body > fin_l/fin_r。"""
    m = Model()
    NIGHT, NIGHT2, BELLY, STAR, ICE, ICE2, CORE, FIN, FINICE, EYE, MOUTH = range(11)
    mats = {NIGHT: ('scales', (40, 52, 104)), NIGHT2: ('scales', (28, 34, 74)), BELLY: ('scales', (150, 170, 210)), STAR: ('glow', (236, 240, 255)),
            ICE: ('crystal', (170, 220, 250)), ICE2: ('crystal', (110, 170, 230)), CORE: ('glow', (150, 220, 255)), FIN: ('membrane', (80, 110, 180)),
            FINICE: ('crystal', (200, 236, 255)), EYE: ('eye', (200, 230, 255)), MOUTH: ('flat', (30, 26, 50))}
    body = m.part(m.root, (0, 16.0, 0), name='body')
    m.box(body, NIGHT, -3.5, -5.5, -8.0, 7.0, 11.0, 16.0)
    m.box(body, NIGHT2, -3.6, -5.6, -8.0, 7.2, 3.0, 16.0)
    m.box(body, BELLY, -3.0, 3.8, -7.5, 6.0, 1.8, 15.0)
    stars = [(-6.0, -2.0), (-3.0, -3.5), (0.5, -1.0), (3.5, -3.0), (6.0, 0.5)]   # 体の横の星座(うお座の紐のように点を線で結ぶ)
    for sx in (1, -1):
        x0 = sx * 3.55 - (0.3 if sx > 0 else 0.0)
        for (z, y) in stars:
            m.box(body, STAR, x0, y - 0.5, z - 0.5, 0.3, 1.0, 1.0)
        for (z0, y0), (z1, y1) in zip(stars, stars[1:]):
            n = 4
            for j in range(1, n):
                q = j / n
                m.box(body, STAR, x0 + sx * 0.02, y0 + (y1 - y0) * q - 0.15, z0 + (z1 - z0) * q - 0.15, 0.25, 0.3, 0.3)
    crystal = m.part(body, (0, -5.5, -2.0), name='crystal')                   # 背を食い破って生えた結晶の房(芯が光る)
    for (x, z, h, ax, az, w) in ((0.0, 0.0, 12.0, -10, 0, 2.6), (-1.6, 3.0, 8.0, 15, 25, 2.0), (1.6, 3.4, 9.0, 18, -22, 2.0),
                                  (0.0, -3.4, 7.0, -28, 0, 1.8), (-1.4, 6.0, 5.0, 25, 30, 1.4), (1.4, -1.0, 5.5, -10, -35, 1.4)):
        c = m.part(crystal, (x, 0.6, z), (rad(ax), 0, rad(az)))
        m.box(c, ICE if h > 7 else ICE2, -w / 2, -h, -w / 2, w, h, w)
        m.box(c, ICE2, -w / 2 - 0.4, -1.6, -w / 2 - 0.4, w + 0.8, 1.6, w + 0.8)   # 鱗を割った付け根
        m.box(c, CORE, -w / 4, -h * 0.8, -w / 4 - 0.05, w / 2, h * 0.6, w / 2 + 0.1)
        m.box(c, ICE, -w / 3, -h - 1.2, -w / 3, w * 2 / 3, 1.2, w * 2 / 3)        # 尖った先
    for s_, sx in (('l', 1), ('r', -1)):                                      # 肩から横へ突き出る結晶
        c = m.part(body, (sx * 3.4, -2.0, -5.0), (rad(-20), 0, sx * rad(-60)), name='crys_' + s_)
        m.box(c, ICE2, -1.4, -1.6, -1.4, 2.8, 1.6, 2.8)                        # 鱗を割った付け根
        m.box(c, ICE2, -1.1, -9.0, -1.1, 2.2, 9.0, 2.2)
        m.box(c, CORE, -0.45, -7.6, -1.15, 0.9, 5.4, 0.3)
        m.box(c, ICE, -0.7, -10.4, -0.7, 1.4, 1.4, 1.4)
        c2 = m.part(c, (0, -3.0, 1.4), (rad(40), 0, 0))
        m.box(c2, ICE, -0.7, -5.0, -0.7, 1.4, 5.0, 1.4)
        m.box(c2, CORE, -0.25, -4.0, -0.75, 0.5, 2.8, 0.2)
        f = m.part(body, (sx * 3.5, 2.6, -6.5), (0, sx * rad(-35), sx * rad(30)), name='fin_' + s_)  # 長い胸びれ(先が凍る)
        m.box(f, FIN, 0 if sx > 0 else -0.5, -0.3, 0, 0.5, 2.0, 6.0)
        m.box(f, FINICE, 0 if sx > 0 else -0.5, -0.3, 5.6, 0.5, 2.0, 1.2)
    head = m.part(body, (0, 0.0, -8.0), name='head')
    m.box(head, NIGHT, -3.2, -4.8, -7.0, 6.4, 9.2, 7.0)
    m.box(head, NIGHT2, -3.3, -4.9, -6.5, 6.6, 2.2, 6.5)
    m.box(head, NIGHT, -2.4, -2.4, -9.0, 4.8, 4.8, 2.2)
    m.box(head, ICE, -0.8, -6.0, -4.0, 1.6, 1.8, 3.0)                         # 額の小さな結晶
    for sx in (1, -1):
        m.box(head, EYE, sx * 3.2 - (0.3 if sx > 0 else 0.0), -2.6, -6.0, 0.3, 2.2, 2.2)
        m.box(head, STAR, sx * 3.25 - (0.3 if sx > 0 else 0.0), 0.4, -3.0, 0.3, 0.8, 0.8)
    jaw = m.part(head, (0, 1.2, -9.0), name='jaw')
    m.box(jaw, BELLY, -2.0, 0.0, 0.0, 4.0, 1.2, 4.0)
    m.box(jaw, MOUTH, -1.6, -0.4, 0.2, 3.2, 0.4, 3.4)
    t1 = m.part(body, (0, 0.0, 8.0), name='tail1')
    m.box(t1, NIGHT, -2.8, -4.4, 0, 5.6, 8.8, 7.0)
    m.box(t1, NIGHT2, -2.9, -4.5, 0, 5.8, 2.4, 7.0)
    m.box(t1, FIN, -0.4, 4.2, 1.0, 0.8, 3.6, 5.0)
    for sx in (1, -1):
        m.box(t1, STAR, sx * 2.85 - (0.3 if sx > 0 else 0.0), -1.0, 3.0, 0.3, 1.0, 1.0)
    t2 = m.part(t1, (0, 0.0, 7.0), name='tail2')
    m.box(t2, NIGHT, -2.0, -3.0, 0, 4.0, 6.0, 6.0)
    m.box(t2, ICE2, -0.6, -5.0, 1.0, 1.2, 2.2, 1.4)
    t3 = m.part(t2, (0, 0.0, 6.0), name='tail3')
    m.box(t3, NIGHT2, -1.3, -1.8, 0, 2.6, 3.6, 3.6)
    fin = m.part(t3, (0, 0.0, 3.4), name='fin')                                # 長い吹き流しの尾びれ(2 本が離れて流れる。先が凍る)
    for ang in (24, -24):
        lobe = m.part(fin, (0, 0, 0), (rad(ang), 0, 0))
        m.box(lobe, FIN, -0.3, -2.2, 0, 0.6, 4.4, 8.0)
        m.box(lobe, FIN, -0.3, -1.6, 8.0, 0.6, 3.2, 4.0)
        m.box(lobe, FINICE, -0.4, -1.8, 11.6, 0.8, 3.6, 2.0)
        m.box(lobe, STAR, -0.35, -0.3, 4.0, 0.7, 0.6, 0.6)
    return m, mats, 10.0, []


def lord_star_ice_extra(p, t, kind, k):
    """背の結晶は揺れず(重い氷)、呼ぶ時に体ごと反って結晶を空へ向ける。肩の結晶は胸びれと一緒に少し開く。"""
    p.r('crystal', x=-12 * k if kind == 'cast' else 0)
    p.r('crys_l', z=-10 * k).r('crys_r', z=10 * k)


def lord_silt_ancient():
    """澱の古魚(ノクト湿地の主。澱の大沼。体長 6 ブロック、掛かると 10.8 まで。いつも怪物級の力 6)。
    調べた事(2026-12-13 に Web で調査):
    - モチーフ = シーラカンス(Latimeria。「生きた化石」。1.5m 前後)。鱗は厚い骨の鎧で、深い金属のような青(茶に近いことも)に不揃いな白い斑。
      肉のある葉のような鰭が 7 つ(胸・腹・第二背びれ・尻びれ)で、中に骨があり、手足のように右胸と左腹が揃って「馬の速歩」のように交互に動く。
      第一背びれは扇のように立てたり畳んだりできる。尾は三つに分かれ、真ん中に小さな房(副尾)が伸びる。頭蓋に蝶番があって口が大きく開く。
      吻の器官で弱い電気を感じて暗がりで獲物を探す。夜に動き、昼は洞穴に隠れる。
    - モンハンの近いモンスター = ジュラトドス(魚竜種。沼の泥を体に塗り固めて鎧にし、泥を吐いて動きを奪い、潜ってから下から跳ね上がる)。
      考え方だけ借りる: 泥の鎧・泥で動きを鈍らせる・潜って引き込む。形・名前・絵は写さない。
    コンセプト(澱の大沼の主): 沼の澱の底で化石になりかけたまま生きている古い魚。厚い鱗は化石の骨の板になって割れ目が走り、泥が塗り重なって垂れる。
    白い斑だった所は肉が朽ちて穴になり、その穴に沼の鬼火が棲みついて、青白い火が穴から立ちのぼる(体の一部が鬼火に置き換わった)。
    葉のような鰭は泥にまみれた骨の脚。暗がりでは鬼火だけが見える。
    骨: body > head > jaw、body > dorsal1(扇)・dorsal2(葉)・anal、body > tail1 > tail2 > tail3 > fin(三つの尾)、body > fin_l/fin_r・pel_l/pel_r、
    body > wisp(穴の鬼火)。"""
    m = Model()
    BONE, BONE2, CRACK, MUD, MUD2, BLUE, HOLE, WISP, WISP2, FLESH, EYE, MOUTH = range(12)
    mats = {BONE: ('bone', (196, 188, 164)), BONE2: ('bone', (156, 148, 126)), CRACK: ('flat', (60, 54, 46)), MUD: ('hide', (74, 60, 44)),
            MUD2: ('hide', (52, 42, 32)), BLUE: ('scales', (54, 70, 96)), HOLE: ('flat', (12, 12, 14)), WISP: ('glow', (150, 240, 220)),
            WISP2: ('glow', (90, 200, 210)), FLESH: ('flesh', (86, 92, 104)), EYE: ('eye', (170, 255, 230)), MOUTH: ('flat', (30, 20, 24))}
    body = m.part(m.root, (0, 12.0, 0), name='body')                          # 重く太い胴
    m.box(body, BLUE, -6.0, -8.0, -10.0, 12.0, 16.0, 20.0)
    m.box(body, MUD2, -6.2, 5.0, -9.5, 12.4, 3.4, 19.0)                       # 腹の泥
    for i, z in enumerate((-9.5, -4.5, 0.5, 5.5)):                            # 化石の骨の板(背と脇)。割れ目が走る
        m.box(body, BONE if i % 2 else BONE2, -5.4, -8.8, z, 10.8, 2.0, 4.4)
        m.box(body, CRACK, -0.3, -8.9, z + 1.0, 0.6, 0.4, 2.6)
        for sx in (1, -1):
            m.box(body, BONE2 if i % 2 else BONE, sx * 6.0 - (1.2 if sx > 0 else 0.0), -6.0, z + 0.2, 1.2, 6.5, 4.2)
            m.box(body, CRACK, sx * 6.1 - (1.2 if sx > 0 else 0.0) + (0.9 if sx > 0 else 0.0), -4.5, z + 1.8, 0.4, 4.0, 0.5)
    for (x, y, z, w, h) in ((-6.3, 0.0, -8.0, 1.0, 5.0), (5.3, 1.0, -2.0, 1.0, 4.0), (-6.3, 2.0, 4.0, 1.0, 3.6), (5.3, -1.0, 7.0, 1.0, 5.0)):
        m.box(body, MUD, x, y, z, w, h, 3.0)                                  # 塗り重なって垂れる泥
        m.box(body, MUD2, x, y + h, z + 1.0, w, 2.0, 1.2)
    holes = [(1, -2.0, -6.0), (-1, 0.5, -1.0), (1, 1.5, 3.5), (-1, -3.0, 6.0), (1, -4.5, -1.0), (-1, -4.5, -6.5)]
    wisp = m.part(body, (0, 0, 0), name='wisp')                              # 穴に棲む鬼火(白い斑だった穴から立ちのぼる青白い火)
    for (sx, y, z) in holes:
        x0 = sx * 6.0 - (0.6 if sx > 0 else 0.0)
        m.box(body, HOLE, x0 + (0.1 if sx > 0 else -0.1), y - 1.4, z - 1.4, 0.6, 2.8, 2.8)
        m.box(wisp, WISP, x0 + sx * 0.4, y - 1.0, z - 1.0, 0.8, 2.0, 2.0)
        m.box(wisp, WISP2, x0 + sx * 1.0, y - 3.0, z - 0.8, 1.0, 2.4, 1.6)
        m.box(wisp, WISP, x0 + sx * 1.5, y - 5.0, z - 0.5, 0.8, 2.0, 1.0)
        m.box(wisp, WISP2, x0 + sx * 1.8, y - 6.4, z - 0.3, 0.6, 1.2, 0.6)
    dorsal1 = m.part(body, (0, -8.5, -4.0), name='dorsal1')                   # 第一背びれ(骨の扇)
    for i in range(5):
        r_ = m.part(dorsal1, (0, 0, i * 1.6), (rad(-30 + i * 10), 0, 0))
        m.box(r_, BONE, -0.4, -7.0 + i * 0.8, -0.4, 0.8, 7.0 - i * 0.8, 0.8)
    m.box(dorsal1, FLESH, -0.25, -5.0, 0.0, 0.5, 5.0, 6.4)
    dorsal2 = m.part(body, (0, -8.0, 7.0), (rad(-25), 0, 0), name='dorsal2')  # 第二背びれ(肉の葉。泥まみれ)
    m.box(dorsal2, FLESH, -1.2, -4.0, -1.2, 2.4, 4.0, 2.4)
    m.box(dorsal2, MUD, -0.6, -8.0, -1.8, 1.2, 4.4, 3.6)
    anal = m.part(body, (0, 8.0, 7.0), (rad(25), 0, 0), name='anal')
    m.box(anal, FLESH, -1.2, 0, -1.2, 2.4, 3.6, 2.4)
    m.box(anal, MUD2, -0.6, 3.4, -1.8, 1.2, 4.0, 3.6)
    for s_, sx in (('l', 1), ('r', -1)):                                      # 葉のような鰭(骨の脚。肉の柄 + 扇)
        f = m.part(body, (sx * 6.0, 4.0, -7.0), (rad(30), sx * rad(-20), sx * rad(-40)), name='fin_' + s_)
        m.box(f, FLESH, -1.4, -1.4, -1.4, 2.8, 5.0, 2.8)
        m.box(f, BONE2, -1.5, 0.0, -0.8, 3.0, 1.0, 1.6)
        m.box(f, MUD, -0.5, 4.0, -2.2, 1.0, 5.0, 4.4)
        m.box(f, BONE, -0.55, 8.6, -1.8, 1.1, 0.8, 3.6)
        p_ = m.part(body, (sx * 4.0, 8.0, 3.0), (rad(40), 0, sx * rad(-25)), name='pel_' + s_)
        m.box(p_, FLESH, -1.2, -0.6, -1.2, 2.4, 4.0, 2.4)
        m.box(p_, MUD2, -0.5, 3.4, -2.0, 1.0, 4.0, 4.0)
    head = m.part(body, (0, 0.0, -10.0), name='head')                         # 骨の兜の頭(蝶番で口が大きく開く)
    m.box(head, BLUE, -5.4, -7.0, -9.0, 10.8, 13.0, 9.0)
    m.box(head, BONE, -5.6, -7.6, -8.5, 11.2, 3.0, 8.0)
    m.box(head, BONE2, -5.7, -4.6, -4.0, 11.4, 6.0, 3.6)                      # 鰓蓋の骨の板
    m.box(head, CRACK, -5.75, -3.0, -2.2, 11.5, 0.5, 0.5)
    m.box(head, BONE, -4.2, -5.0, -12.0, 8.4, 6.0, 3.2)                       # 吻
    for (x, z) in ((-1.6, -11.6), (1.6, -11.6), (0.0, -12.2)):                # 吻の器官の孔(暗がりで光る)
        m.box(head, WISP2, x - 0.4, -3.6, z - 0.2, 0.8, 0.8, 0.4)
    for sx in (1, -1):
        m.box(head, HOLE, sx * 5.5 - (0.5 if sx > 0 else 0.0), -3.6, -8.0, 0.5, 2.8, 2.8)
        m.box(head, EYE, sx * 5.6 - (0.4 if sx > 0 else 0.0), -3.0, -7.4, 0.4, 1.6, 1.6)
        m.box(head, MUD, sx * 5.5 - (0.8 if sx > 0 else 0.0), 2.0, -8.0, 0.8, 3.6, 5.0)
    jaw = m.part(head, (0, 3.0, -8.5), name='jaw')
    m.box(jaw, BONE2, -4.2, 0.0, -3.0, 8.4, 3.0, 6.0)
    m.box(jaw, MOUTH, -3.6, -0.6, -2.6, 7.2, 0.6, 5.4)
    for i in range(4):
        m.box(jaw, BONE, -3.0 + i * 2.0, -1.2, -2.8, 0.8, 1.0, 0.8)           # 歯
    t1 = m.part(body, (0, 0.0, 10.0), name='tail1')
    m.box(t1, BLUE, -5.0, -6.6, 0, 10.0, 13.2, 7.0)
    m.box(t1, BONE2, -4.6, -7.4, 0.5, 9.2, 1.8, 6.0)
    m.box(t1, MUD2, -5.2, 4.0, 0.5, 10.4, 2.6, 6.0)
    for sx in (1, -1):
        x0 = sx * 5.0 - (0.6 if sx > 0 else 0.0)
        m.box(t1, HOLE, x0 + (0.1 if sx > 0 else -0.1), -2.0, 2.0, 0.6, 2.6, 2.6)
        m.box(t1, WISP, x0 + sx * 0.4, -1.4, 2.6, 0.6, 1.4, 1.4)
        m.box(t1, WISP2, x0 + sx * 0.9, -2.8, 2.9, 0.8, 1.2, 0.8)
    t2 = m.part(t1, (0, 0.0, 7.0), name='tail2')
    m.box(t2, BLUE, -3.8, -5.2, 0, 7.6, 10.4, 6.0)
    m.box(t2, BONE, -3.4, -5.8, 0.5, 6.8, 1.4, 5.0)
    t3 = m.part(t2, (0, 0.0, 6.0), name='tail3')
    m.box(t3, BLUE, -2.6, -4.0, 0, 5.2, 8.0, 4.0)
    fin = m.part(t3, (0, 0.0, 3.6), name='fin')                                # 三つに分かれた尾(上下の扇 + 真ん中の副尾)
    for ang in (38, -38):
        lobe = m.part(fin, (0, 0, 0), (rad(ang), 0, 0))
        m.box(lobe, FLESH, -0.8, -2.4, 0, 1.6, 4.8, 7.0)
        m.box(lobe, BONE2, -0.85, -2.6, 6.0, 1.7, 5.2, 1.0)
        m.box(lobe, MUD2, -0.9, -2.4, 2.0, 1.8, 1.4, 3.0)
    m.box(fin, FLESH, -1.0, -1.2, 0, 2.0, 2.4, 9.0)                           # 副尾(真ん中の小さな房)
    m.box(fin, BONE, -1.6, -2.0, 8.6, 3.2, 4.0, 2.4)
    return m, mats, 12.0, []


def lord_silt_ancient_extra(p, t, kind, k):
    """葉のような鰭は右胸と左腹が揃って交互に漕ぐ(実物の速歩)。第一背びれの扇は技の時に開き、穴の鬼火は細かく揺れる。"""
    L = 2.4 if kind == 'idle' else 1.2
    p.r('fin_l', x=18 * S(t, L)).r('pel_r', x=18 * S(t, L)).r('fin_r', x=-18 * S(t, L)).r('pel_l', x=-18 * S(t, L))
    p.r('dorsal1', x=-14 * k + 3 * S(t, 2.0)).r('dorsal2', z=8 * S(t, L, ph=0.3)).r('anal', z=-8 * S(t, L, ph=0.3))
    p.p('wisp', y=0.3 * S(t, 0.7), x=0.15 * S(t, 0.5))


MOVES['lord_moss_ancient'] = {}
BOUNDS['lord_moss_ancient'] = (4, 3)
MOBS['lord_moss_ancient'] = ((lambda: _lord_model(lord_moss_ancient, 'lord_moss_ancient', 47.0)),
                             (lambda: scale_anims(lord_fish_anims('lord_moss_ancient', 0.8, 24.0, lord_moss_ancient_extra), _lord(lord_moss_ancient, 'lord_moss_ancient', 47.0))), 'leap')
MOVES['lord_glass_spring'] = {}
BOUNDS['lord_glass_spring'] = (5, 3)
MOBS['lord_glass_spring'] = ((lambda: _lord_model(lord_glass_spring, 'lord_glass_spring', 38.0)),
                             (lambda: scale_anims(lord_fish_anims('lord_glass_spring', 0.9, 22.0, lord_glass_spring_extra), _lord(lord_glass_spring, 'lord_glass_spring', 38.0))), 'spit')
MOVES['lord_star_ice'] = {}
BOUNDS['lord_star_ice'] = (6, 4)
MOBS['lord_star_ice'] = ((lambda: _lord_model(lord_star_ice, 'lord_star_ice', 54.0)),
                         (lambda: scale_anims(lord_fish_anims('lord_star_ice', 1.0, 22.0, lord_star_ice_extra), _lord(lord_star_ice, 'lord_star_ice', 54.0))), 'cast')
MOVES['lord_silt_ancient'] = {}
BOUNDS['lord_silt_ancient'] = (11, 6)
MOBS['lord_silt_ancient'] = ((lambda: _lord_model(lord_silt_ancient, 'lord_silt_ancient', 60.0)),
                             (lambda: scale_anims(lord_fish_anims('lord_silt_ancient', 0.7, 18.0, lord_silt_ancient_extra), _lord(lord_silt_ancient, 'lord_silt_ancient', 60.0))), 'ram')
MOVES['lord_moon_eye'] = {}
BOUNDS['lord_moon_eye'] = (3, 2)
MOBS['lord_moon_eye'] = ((lambda: _lord_model(lord_moon_eye, 'lord_moon_eye', 42.0)),
                         (lambda: scale_anims(lord_fish_anims('lord_moon_eye', 1.0, 22.0, lord_moon_eye_extra), _lord(lord_moon_eye, 'lord_moon_eye', 42.0))), 'leap')


def main(names):
    for sub in ('geo/entity', 'textures/entity', 'animations/entity'):
        os.makedirs(os.path.join(ASSETS, sub), exist_ok=True)
    os.makedirs(PREVIEW, exist_ok=True)
    from PIL import Image
    for name in names:
        build, anims_fn, show = MOBS[name]
        m, mats, hurt_y, decals = build()
        geo = os.path.join(ASSETS, 'geo/entity', name + '.geo.json')
        tex = os.path.join(ASSETS, 'textures/entity', name + '.png')
        glow = os.path.join(ASSETS, 'textures/entity', name + '_glowmask.png')
        seed = sum(ord(c) * (i + 1) for i, c in enumerate(name)) & 0xFFFF  # 毎回同じ絵になるように(hash() は起動ごとに変わる)
        if name in HANDMADE:
            info = {'bones': '手作り', 'size': '-', 'faces': '-'}
        else:
            info = vanilla_geo.export(m, name, mats, geo, tex, glow, decals=decals, seed=seed, hurt_y=hurt_y, bounds=BOUNDS.get(name, (2, 2)))
            if name in POST_TEX: POST_TEX[name](tex, glow)
        anim = os.path.join(ASSETS, 'animations/entity', name + '.animation.json')
        anims, gaits, checks, points = anims_fn()
        GAITS[name] = gaits
        # 足の滑りの検査: 接地している間、接地点が地面と同じ速さで後ろへ動いていること(ずれは 0.6px = 約 4cm まで)
        for gname, (fn, GLn, stride) in checks.items():
            rep = slip_report(geo, fn, GLn, stride, points, tol=0.12 * max(1.0, hurt_y / 9.0))
            worst = max(v[1] for v in rep.values())
            print('  %s/%s: 設計 %.2f ブロック/秒、接地率 %s、滑り最大 前後 %.2fpx 横 %.2fpx、届かず %.2fpx' % (
                name, gname, stride / 16.0 / GLn, ' '.join('%s=%.2f' % (k, v[0]) for k, v in rep.items()), worst, max(v[3] for v in rep.values()), getattr(fn, 'miss', 0.0)))
            assert worst < 0.6 * BOSS_SCALE.get(name, 1.0), '%s/%s: 足が滑っている(%.2fpx)' % (name, gname, worst)
            assert getattr(fn, 'miss', 0.0) < 0.05, '%s/%s: 足が届かない(%.2fpx)' % (name, gname, fn.miss)
        for mv in MOVES[name]:
            assert abs(anims[mv]['animation_length'] - length(name, mv)) < 1e-6, (name, mv)
        if time_k(name) > 1.0:
            for mv, nv in timed_moves(name).items(): warp(anims[mv], MOVES[name][mv], nv)
            if 'idle' in anims: stretch(anims['idle'], time_k(name))
        unscale(name, anims, geo)
        write(anim, name, anims)
        shots = []
        for i, (yaw, pitch) in enumerate(((200, 15), (270, 10), (20, 15), (150, 45))):
            p = os.path.join(PREVIEW, '_%s_%d.png' % (name, i))
            shot(geo, tex, p, yaw, pitch, 360, glow_path=glow)
            shots.append(p)
        w, a, r = MOVES[name].get(show, (1, 0, 0))
        for j, tt in enumerate(((w - 1) / 20.0, (w + a * 0.5) / 20.0) if show in MOVES[name] else ()):
            pose, pos = anim_pose(anim, 'animation.%s.%s' % (name, show), tt)
            p = os.path.join(PREVIEW, '_%s_m%d.png' % (name, j))
            shot(geo, tex, p, 250, 15, 360, pose, pos, glow)
            shots.append(p)
        ims = [Image.open(p) for p in shots]
        sheet = Image.new('RGB', (360 * len(ims), 360))
        for i, im in enumerate(ims):
            sheet.paste(im.convert('RGB'), (360 * i, 0))
            os.remove(shots[i])
        sheet.save(os.path.join(PREVIEW, 'mob_%s.png' % name))
        # 動きのコマ並べ(横から。左が前): 歩容は 1 周期を 8 コマ、技は溜め → 発動 → 硬直を 8 コマ
        strips = [g['anim'] for g in gaits] + ['idle', 'down', 'break', 'death'] + list(MOVES[name]) + EXTRA_STRIPS.get(name, [])
        for an in (x for x in strips if x in anims):
            Ln = anims[an]['animation_length']
            loop = anims[an].get('loop') is True
            cells = []
            for j in range(8):
                pose, pos = anim_pose(anim, 'animation.%s.%s' % (name, an), Ln * j / (8 if loop else 7))
                p = os.path.join(PREVIEW, '_%s_s%d.png' % (name, j))
                shot(geo, tex, p, 270, 6, 300, pose, pos, glow)
                cells.append(p)
            row = Image.new('RGB', (300 * 8, 300))
            for j, p in enumerate(cells):
                row.paste(Image.open(p).convert('RGB'), (300 * j, 0))
                os.remove(p)
            row.save(os.path.join(PREVIEW, 'motion_%s_%s.png' % (name, an)))
        print(name, info['bones'], info['size'], 'faces', info['faces'])
    # 歩容の表(mob/Gaits が jar から読む)。指定したモブだけ書き直す
    gpath = os.path.join(ASSETS, 'gaits.json')
    table = json.load(open(gpath, encoding='utf-8')) if os.path.exists(gpath) else {}
    table.update(GAITS)
    with open(gpath, 'w', encoding='utf-8') as f:
        json.dump({k: table[k] for k in sorted(table)}, f, indent=2)
        f.write('\n')
    out = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg/mob_moves')
    os.makedirs(out, exist_ok=True)
    for mob, mv_ in MOVES.items():
        if not mv_: continue                                       # 技の無い物(星の水晶の柱など)
        with open(os.path.join(out, mob + '.json'), 'w', encoding='utf-8') as f:
            json.dump({mv: {'windup': w, 'active': a, 'recover': r} for mv, (w, a, r) in timed_moves(mob).items()}, f, indent=2)
            f.write('\n')


# 絵の付いた骨の拡縮(理論書 2.3・9 章 3。依頼者の指示 2026-11-19「出現と脈打ちだけ直す」)。拡縮は画素の大きさを変えてしまう(ミクセル)。
# - 出現(0 から生える・開く): 0 か 1 で一瞬に出す(0.5 未満は 0、以上は 1)。
# - 脈打ち(1 の周りでふくらむ・縮む): 拡縮をやめる(1 のまま。光る絵はそのまま)。
# - 伸びる物(鎖・舌・腕・針・とさか)と柔らかい体(炎の精・スライム・蛾の群れ)は例外で残す(作り直しは別。下の 2 つの表)。
UNSCALE_SOFT = {'wisp', 'frost_sprite', 'dust_wraith', 'meadow_slime', 'meadow_slime_lord', 'moth_swarm', 'mount_horse'}
UNSCALE_KEEP = {('coin_agent', 'chain'), ('coin_agent', 'hook_tip'), ('hunter_captain', 'chain'), ('hunter_captain', 'hook_tip'),
                ('key_hunter', 'chain'), ('key_hunter', 'hook_tip'), ('coin_serpent', 'tongue'), ('shadow_puppet', 'arm_l'), ('shadow_puppet', 'fore_l'),
                ('thorn_spider', 'spinner'), ('queen_spider', 'spinner'), ('queen_spider', 'abdomen'), ('puppet_queen', 'spinner'),
                ('flower_bee', 'abdomen'), ('flower_bee', 'sting'), ('horned_boar', 'crest'), ('horned_boar_lord', 'crest'), ('crystal_bison', 'crest'),
                ('sand_swimmer', 'head'), ('lake_maw', 'pouch')}
UNSCALE_KEEP_MOBS = {'frost_wyvern'}   # 翼の指(伸びる)
UNSCALE_KEEP |= {(k_, 'neck_fire') for k_ in ('ash_lancer', 'mist_rider', 'wander_knight')}   # 首の切り口から噴く火・水・砂(柔らかい物。2026-11-25)


def _scale_vals(keys):
    out = []
    for v in (keys.values() if isinstance(keys, dict) else [keys]):
        if isinstance(v, dict):
            for k2 in ('pre', 'post', 'vector'):
                if k2 in v: out.append(v[k2])
        else:
            out.append(v)
    return [x if isinstance(x, list) else [x] * 3 for x in out]


def unscale(name, anims, geo_path):
    """動きの一覧 anims(名前 → 動き)の、絵の付いた骨(子に箱のある骨)の拡縮を、出現は 0/1 に、脈打ちは消す。直した数を返す。"""
    if name in UNSCALE_SOFT or name in UNSCALE_KEEP_MOBS: return 0
    bones = json.load(open(geo_path))['minecraft:geometry'][0]['bones']
    boxed = {b['name'] for b in bones if b.get('cubes')}
    kids = {}
    for b in bones: kids.setdefault(b.get('parent'), []).append(b['name'])
    def has_box(b):
        st = [b]
        while st:
            n = st.pop()
            if n in boxed: return True
            st += kids.get(n, [])
        return False
    n = 0
    for an in anims.values():
        for b, chs in an.get('bones', {}).items():
            if 'scale' not in chs or (name, b) in UNSCALE_KEEP or not has_box(b): continue
            vals = [x for v in _scale_vals(chs['scale']) for x in v if isinstance(x, (int, float))]
            if not vals or all(abs(x - 1) < 1e-6 or abs(x) < 1e-6 for x in vals): continue
            if min(vals) < 0.5:
                snap = lambda v: [0 if x < 0.5 else 1 for x in (v if isinstance(v, list) else [v] * 3)]
                keys = chs['scale']
                if isinstance(keys, dict):
                    chs['scale'] = {t: ({k2: snap(vv) for k2, vv in v.items()} if isinstance(v, dict) else snap(v)) for t, v in keys.items()}
                else:
                    chs['scale'] = snap(keys)
            else:
                del chs['scale']
            n += 1
    return n


def unscale_main(names):
    """書き出し済みの動きに unscale を掛ける(何度実行しても同じ)。"""
    for name in names:
        ap = os.path.join(ASSETS, 'animations/entity', name + '.animation.json')
        gp = os.path.join(ASSETS, 'geo/entity', name + '.geo.json')
        if not (os.path.exists(ap) and os.path.exists(gp)): continue
        data = json.load(open(ap))
        n = unscale(name, data['animations'], gp)
        if n:
            json.dump(__import__('slim_anim').slim(data)[0], open(ap, 'w'), separators=(',', ':'))   # キーを間引く(2026-11-27)
            print(name, n, 'channels')


def write_moves():
    out = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg/mob_moves')
    os.makedirs(out, exist_ok=True)
    for mob in MOVES:
        with open(os.path.join(out, mob + '.json'), 'w', encoding='utf-8') as f:
            json.dump({mv: {'windup': w, 'active': a, 'recover': r} for mv, (w, a, r) in timed_moves(mob).items()}, f, indent=2)
            f.write('\n')


def retime_main(names):
    """書き出し済みの動き(animations/entity/<モブ>.animation.json)の技と待機を、作り直さずに √k 倍へ延ばす(time_k)。
    延ばした後の長さになっている技は触らない(何度実行しても同じ)。技の表(mob_moves)も書き直す。
    作り直すと今の動きと変わってしまうモブ(生成器の方が後から変わった物)があるので、書き出し済みの物に掛ける。"""
    for name in names:
        s_ = time_k(name)
        if s_ <= 1.0: continue
        path = os.path.join(ASSETS, 'animations/entity', name + '.animation.json')
        data = json.load(open(path))
        an = data['animations']
        done = 0
        for mv, nv in timed_moves(name).items():
            key = 'animation.%s.%s' % (name, mv)
            if key not in an: continue
            L = an[key]['animation_length']
            if abs(L - length(name, mv)) < 1e-6 and nv != MOVES[name][mv]:
                warp(an[key], MOVES[name][mv], nv)
                done += 1
            else:
                assert abs(L - sum(nv) / 20.0) < 1e-6, (name, mv, L)
        # 待機は、この実行で技を延ばした時だけ延ばす(技が延びていれば待機も延ばし済み)
        idle = an.get('animation.%s.idle' % name)
        if idle is not None and done: stretch(idle, s_)
        json.dump(data, open(path, 'w'), separators=(',', ':'))
        print(name, 'x%.2f' % s_, done, 'moves')
    write_moves()



# ================================================================== 灰都の骨の雑魚(灰骨の衛兵・頁骨の書記・硬貨骨の猟犬。依頼者の指示 2026-11-29「見た目は不気味にして高クオリティ」)
# 調べた事(人の骨): 肋骨は 12 対(上の 7 対は胸骨へ軟骨でつながる真肋、8〜10 は上の軟骨へ、11・12 は前が浮く浮遊肋)。肋骨は背骨から横へ出て
#   前下がりに回り込む。鎖骨は胸骨の上から肩の先へ、肩甲骨は背の上の平たい三角。腰は腰椎だけで胸と骨盤がつながる(骨の体は腰が細く空く)。
#   前腕は橈骨と尺骨の 2 本、下腿は脛骨と細い腓骨の 2 本。頭蓋は額の張り出し(眉弓)の下に眼窩が落ちくぼみ、鼻の穴は逆さのハート形、下顎は別の骨。
# 灰都の主題(焼けた都・燃え残った願い): 骨は灰をかぶって煤け、骨の中や継ぎ目に「燃え続ける願いの火」(橙の光)が残る。
ASHBONE = {}


def _ash_skeleton(hunch=0.0, finger_len=(1.8, 1.5), spine=True, skull=True):
    """灰の骨の人型(盗賊の人型と同じ骨の名前と関節の位置: 歩きの逆運動学をそのまま使う)。箱は骨そのもの: 一本ずつの骨・関節の膨らみ・
    椎骨・肋骨・指の節。hunch = 背を前へ丸める角度(度)。返り値: (Model, mats, hurt_y, decals, 部位の辞書, 材質の番号)。"""
    m = Model()
    BONE, BONE_DK, CART, SOOT, ASH, EMBER, EMBER2, EYE = range(8)
    mats = {BONE: ('bone', (206, 196, 174)), BONE_DK: ('bone', (154, 142, 124)), CART: ('bone', (110, 98, 88)),
            SOOT: ('flat', (22, 18, 18)), ASH: ('stone', (88, 82, 78)), EMBER: ('glow', (255, 156, 70)), EMBER2: ('glow', (255, 92, 38)),
            EYE: ('eye', (255, 204, 110))}
    dec = []
    body = m.part(m.root, (0, 12.0, 0), name='body')
    # 骨盤: 腸骨の翼・仙骨・恥骨の弓
    for sx in (1, -1):
        m.box(body, BONE, -1.3 if sx > 0 else -1.3, -1.6, -0.7, 2.6, 2.2, 1.8, off=(sx * 2.3, 0, 0.2), rot=(0, rad(-sx * 18), rad(sx * 14)))
        m.box(body, BONE_DK, -0.9, -0.6, -0.9, 1.8, 1.4, 1.8, off=(sx * 2.0, 1.0, 0))   # 股関節の受け
    m.box(body, BONE_DK, -1.0, -1.4, 0.7, 2.0, 2.6, 1.2)                          # 仙骨
    m.box(body, BONE, -1.7, 0.5, -1.7, 3.4, 0.8, 0.8)                             # 恥骨の弓
    dec += [(ASH, body, -1.0, -1.5, 1.85, 2.0, 1.2, 0.2)]
    P = {'body': body}
    for s, sx in (('l', 1), ('r', -1)):
        th = m.part(body, (sx * 2.0, 1.0, 0), (rad(-4), 0, 0), name='thigh_' + s)
        m.box(th, BONE_DK, -1.0, -0.7, -1.0, 2.0, 1.6, 2.0)                       # 大腿骨の頭
        m.box(th, BONE, -0.6, 0.6, -0.6, 1.2, 4.8, 1.2)                           # 大腿骨
        m.box(th, BONE_DK, -1.1, 5.0, -1.0, 2.2, 1.4, 1.9)                        # 膝の膨らみ
        m.box(th, BONE, -0.6, 5.2, -1.5, 1.2, 1.0, 0.6)                           # 膝の皿
        sh = m.part(th, (0, 6.0, 0), (rad(8), 0, 0), name='shin_' + s)
        m.box(sh, BONE, -0.75, 0.0, -0.75, 1.2, 5.0, 1.1)                         # 脛骨
        m.box(sh, BONE_DK, sx * 0.5 - 0.25, 0.5, -0.15, 0.5, 4.3, 0.5)            # 腓骨(外側の細い骨)
        m.box(sh, BONE_DK, -0.95, 4.7, -0.85, 1.9, 0.8, 1.6)                      # くるぶし
        ft = m.part(sh, (0, 5.3, 0), (rad(-4), 0, 0), name='foot_' + s)
        m.box(ft, BONE_DK, -0.8, -0.4, 0.0, 1.6, 1.4, 1.6)                        # かかとの骨
        m.box(ft, BONE, -1.0, -0.4, -1.3, 2.0, 1.0, 1.5)                          # 足根
        for i, x in enumerate((-0.95, -0.2, 0.55)):                               # 中足と趾(隙間を空けて並べる)
            toe = m.part(ft, (x + 0.22, 0.25, -1.2), (0, rad((i - 1) * -6), 0))
            m.box(toe, BONE, -0.22, 0, -2.1, 0.45, 0.6, 2.1)
            m.box(toe, CART, -0.2, 0.15, -2.6, 0.4, 0.45, 0.5)
        P['thigh_' + s], P['shin_' + s], P['foot_' + s] = th, sh, ft
        dec += [(ASH, sh, -0.75, 3.0, -0.8, 1.2, 2.0, 0.2), (SOOT, th, -0.6, 4.0, -0.65, 1.2, 0.8, 0.2), (EMBER2, th, -0.1, 1.2, -0.65, 0.2, 2.4, 0.1),
                (ASH, ft, -1.0, -0.45, -1.3, 2.0, 0.2, 1.5)]
    torso = m.part(body, (0, -1.0, 0.4), (rad(3 + hunch), 0, 0), name='torso')
    P['torso'] = torso
    # 背骨: 椎骨を一つずつ(腰椎は太く、胸椎は棘突起が後ろへ出る)
    for i in range(12 if spine else 0):
        y = -0.2 - i * 1.0
        w = 1.4 if i < 4 else 1.15
        m.box(torso, BONE if i % 2 == 0 else BONE_DK, -w / 2, y - 0.75, 0.5, w, 0.75, 1.2)
        if i >= 3: m.box(torso, BONE_DK, -0.25, y - 0.6, 1.7, 0.5, 0.5, 0.8)
    # 肋骨: 背骨から横へ出て前下がりに回り込む。上 3 対は胸骨まで、下 2 対は前が浮く
    for i, (y0, hw) in enumerate(((-10.5, 2.9), (-9.3, 3.3), (-8.1, 3.6), (-6.9, 3.7), (-5.7, 3.4))):
        for sx in (1, -1):
            m.box(torso, BONE, 0 if sx > 0 else -(hw - 0.9), y0, 1.0, hw - 0.9, 0.55, 0.6, off=(sx * 0.9 if sx > 0 else -0.9, 0, 0))   # 背の弧
            sd = m.part(torso, (sx * (hw - 0.3), y0, 1.3), (rad(22), rad(sx * 8), 0))
            m.box(sd, BONE, -0.3, 0, -3.0, 0.6, 0.55, 3.0)                                               # 横の弧(前下がり)
            if i < 3:
                m.box(torso, CART, 1.0 if sx > 0 else -(hw - 0.6), y0 + 1.05, -1.95, hw - 1.6, 0.5, 0.5)    # 前の軟骨(煤けて暗い)
    m.box(torso, BONE_DK, -0.5, -11.0, -2.1, 1.0, 4.4, 0.6)                       # 胸骨
    m.box(torso, BONE_DK, -0.35, -6.6, -1.95, 0.7, 0.9, 0.45)                     # 剣状突起
    # 鎖骨と肩甲骨
    for sx in (1, -1):
        m.box(torso, BONE, -2.4, -0.3, -0.3, 4.8, 0.6, 0.6, off=(sx * 2.7, -11.4, -1.2), rot=(0, rad(sx * 12), rad(-sx * 6)))
        m.box(torso, BONE_DK, -1.4, 0, -0.3, 2.8, 3.6, 0.6, off=(sx * 2.9, -11.2, 1.9), rot=(rad(-8), 0, rad(sx * 10)))
    dec += [(SOOT, torso, -0.7, -3.8, 0.45, 1.4, 1.6, 0.2)]
    head = m.part(torso, (0, -12.2, 0.2), (rad(-hunch * 0.6), 0, 0), name='head')
    P['head'] = head
    m.box(head, BONE_DK, -0.6, -1.6, 0.2, 1.2, 1.7, 1.2)                          # 首の骨
    if skull:
        m.box(head, BONE, -2.8, -7.6, -2.6, 5.6, 4.4, 5.6)                            # 頭蓋
        m.box(head, BONE, -2.4, -7.0, 2.8, 4.8, 3.6, 0.8)                             # 後頭の張り
        m.box(head, BONE, -2.9, -4.6, -3.1, 5.8, 0.8, 0.7)                            # 眉弓(目の上に影を落とす)
        m.box(head, BONE_DK, -2.3, -3.8, -2.85, 4.6, 2.3, 2.6)                        # 顔(頬と上顎)
        for sx in (1, -1):
            m.box(head, BONE, 0 if sx > 0 else -0.7, -3.1, -2.4, 0.7, 0.9, 2.3, off=(sx * 2.25, 0, 0))   # 頬骨
        m.box(head, BONE, -1.8, -1.6, -2.75, 3.6, 0.6, 1.6)                           # 上の歯
    jaw = m.part(head, (0, -1.0, -0.4), (rad(8), 0, 0), name='jaw')
    P['jaw'] = jaw
    m.box(jaw, BONE, -1.8, 0.0, -2.3, 3.6, 0.6, 1.5)                              # 下の歯
    m.box(jaw, BONE_DK, -1.9, 0.5, -2.4, 3.8, 0.9, 1.9)                           # 下顎の前
    for sx in (1, -1):
        m.box(jaw, BONE_DK, 0 if sx > 0 else -0.6, -1.6, -0.6, 0.6, 2.9, 1.2, off=(sx * 1.9, 0, 0))   # 下顎の枝
    if skull:
        dec += [(SOOT, head, -2.0, -3.75, -2.95, 1.6, 1.5, 0.2), (SOOT, head, 0.4, -3.75, -2.95, 1.6, 1.5, 0.2),   # 眼窩
                (EYE, head, -1.45, -3.2, -3.05, 0.6, 0.6, 0.2), (EYE, head, 0.85, -3.2, -3.05, 0.6, 0.6, 0.2),   # 奥の火(瞳)
                (SOOT, head, -0.4, -2.3, -2.95, 0.8, 0.7, 0.2),                                                 # 鼻の穴
                (SOOT, head, -1.8, -1.2, -2.85, 3.6, 0.2, 0.2), (SOOT, jaw, -1.8, 0.0, -2.4, 3.6, 0.2, 0.2),     # 歯の合わせ目
                (ASH, head, -2.8, -7.7, -2.6, 5.6, 0.2, 5.6)]
        for x in (-1.3, -0.4, 0.5, 1.4): dec += [(SOOT, head, x - 0.05, -1.6, -2.85, 0.15, 0.6, 0.2), (SOOT, jaw, x - 0.05, 0.0, -2.4, 0.15, 0.6, 0.2)]
    f1, f2 = finger_len
    for s, sx in (('l', 1), ('r', -1)):
        a = m.part(torso, (sx * 5.0, -11.2, 0), (0, 0, rad(-3 * sx)), name='arm_' + s)
        m.box(a, BONE_DK, -1.1, -1.0, -1.1, 2.2, 2.0, 2.2)                        # 肩の球
        m.box(a, BONE, -0.6, 0.8, -0.6, 1.2, 4.4, 1.2)                            # 上腕骨
        m.box(a, BONE_DK, -0.95, 5.0, -0.8, 1.9, 1.1, 1.6)                        # 肘
        fa = m.part(a, (0, 5.8, 0), (rad(-8), 0, 0), name='forearm_' + s)
        m.box(fa, BONE, -0.85, 0.2, -0.55, 0.65, 4.7, 0.65)                       # 橈骨
        m.box(fa, BONE_DK, 0.2, 0.0, -0.35, 0.6, 4.9, 0.6)                        # 尺骨
        m.box(fa, BONE_DK, -0.95, 4.85, -0.75, 1.9, 0.9, 1.5)                     # 手根
        for i, x in enumerate((-0.75, -0.25, 0.25, 0.75)):                         # 長い指(2 節。少し曲げる)
            g1 = m.part(fa, (x, 5.6, -0.25), (rad(-12 - i * 3), 0, rad(sx * (i - 1.5) * 4)))
            m.box(g1, BONE, -0.22, 0, -0.22, 0.45, f1 + (0.3 if i in (1, 2) else 0), 0.45)
            g2 = m.part(g1, (0, f1 + (0.3 if i in (1, 2) else 0), 0), (rad(-22), 0, 0))
            m.box(g2, BONE, -0.2, 0, -0.2, 0.4, f2, 0.4)
            m.box(g2, CART, -0.17, f2, -0.27, 0.34, 0.6, 0.34)                     # 黒ずんだ爪先
        th_ = m.part(fa, (-sx * 0.9, 5.2, -0.5), (rad(-30), 0, rad(sx * 30)))     # 親指
        m.box(th_, BONE, -0.22, 0, -0.22, 0.45, 1.6, 0.45)
        P['arm_' + s], P['forearm_' + s] = a, fa
        dec += [(ASH, fa, -0.85, 2.5, -0.6, 0.65, 2.0, 0.2), (EMBER2, a, -0.1, 1.6, -0.65, 0.2, 2.6, 0.1)]   # 骨のひびから漏れる火
    cb = m.part(torso, (0, -11, 2.4), name='cloth_b')
    P['cloth_b'] = cb
    ground_biped(m, body, 1.0)
    mt = dict(BONE=BONE, BONE_DK=BONE_DK, CART=CART, SOOT=SOOT, ASH=ASH, EMBER=EMBER, EMBER2=EMBER2, EYE=EYE)
    return m, mats, 18.0, dec, P, mt


def _rib_fire(m, torso, mats, dec, core, edge, y=-8.3, size=2.8):
    """肋の中で燃える願いの火: 芯(明るい)と外の炎(暗い橙)を重ね、上へ細る炎の舌を 3 枚。"""
    fire = m.part(torso, (0, y, -0.1), name='rib_fire')
    m.box(fire, edge, -size / 2 - 0.2, -size / 2, -size / 2 - 0.1, size + 0.4, size, size + 0.2)
    m.box(fire, core, -size / 2 + 0.4, -size / 2 + 0.3, -size / 2 + 0.3, size - 0.8, size - 0.6, size - 0.6)
    for i, (x, h) in enumerate(((-0.7, 2.4), (0.2, 3.6), (0.9, 2.0))):
        tg = m.part(fire, (x, -size / 2, 0), (rad(4 - i * 4), 0, rad((i - 1) * 10)), name='flame_%d' % i)
        m.box(tg, edge, -0.35, -h, -0.35, 0.7, h, 0.7)
    return fire


def ash_bone_guard():
    """灰骨の衛兵(灰都の雑魚。Lv54〜58)。焼けた宮殿の近衛兵の骨が、燃え残った願いの火で立ち続ける。
    実物: 人の骨の割合(肋骨・鎖骨と肩甲骨・腰椎だけの細い腰・2 本の前腕の骨)。近衛の兜は頭蓋に溶けて張り付き、左目の上へ鉄が垂れる。
    借りた考え(形・名前は写さない): モンスターハンターの盾と剣で戦う骨の兵や、盾を前に押し出して突っ込む大型(盾蟹)の「盾で受けて押し返す」流れ
    → 盾を構えて歩き、構えた盾ごと体当たりする。剣は 2 連の袈裟。
    ありえない体(コンセプト「焼けた宮殿の門を守り続ける」): 左の前腕の骨は、焼けて溶けた宮殿の鉄の門と一つに溶け合い、門そのものが盾になる
    (縦の鉄格子・横の桟・槍の穂先の飾り・下へ垂れて固まった鉄、継ぎ目がまだ赤く光る)。肋の中で願いの火が燃え、倒れる時に弾ける。
    胸当ては左半分だけ残り、溶けた縁が光る。焼け焦げた近衛の陣羽織が背と腰の前に垂れる。"""
    m, mats, hy, dec, P, mt = _ash_skeleton()
    IRON, IRON_DK, GOLD, RED, RED_DK, HOT, HOT2, RUST, BLADE = 8, 9, 10, 11, 12, 13, 14, 15, 16
    mats.update({IRON: ('metal', (78, 74, 80)), IRON_DK: ('metal', (46, 42, 48)), GOLD: ('metal', (172, 136, 62)), RED: ('cloth', (102, 30, 30)),
                 RED_DK: ('cloth', (60, 20, 22)), HOT: ('glow', (255, 120, 40)), HOT2: ('glow', (255, 196, 110)), RUST: ('metal', (120, 70, 46)),
                 BLADE: ('metal', (138, 132, 128))})
    torso, head, body = P['torso'], P['head'], P['body']
    _rib_fire(m, torso, mats, dec, mt['EMBER'], mt['EMBER2'])
    # 頭蓋に溶けて張り付いた近衛の兜: 鉢・後ろの垂れ・頭頂の鉄の飾り(焼けて棘になった羽根飾り)・左目の上へ垂れた鉄
    m.box(head, IRON, -3.0, -8.0, -2.4, 6.0, 2.2, 6.0)
    m.box(head, IRON_DK, -3.1, -6.0, 0.8, 6.2, 3.0, 2.8)
    m.box(head, GOLD, -3.05, -6.3, -2.5, 6.1, 0.4, 0.4)
    for i, (z, h) in enumerate(((-1.4, 2.4), (-0.2, 3.4), (1.0, 2.8), (2.2, 1.8))):
        sp = m.part(head, (0, -8.0, z), (rad(-20 - i * 8), 0, 0))
        m.box(sp, IRON_DK, -0.35, -h, -0.35, 0.7, h, 0.7)
        m.box(sp, RUST, -0.2, -h - 0.6, -0.2, 0.4, 0.6, 0.4)
    m.box(head, IRON, 0.2, -6.0, -2.9, 2.6, 1.6, 0.5)                             # 左目の上へ垂れた鉄
    m.box(head, IRON, 1.0, -4.4, -3.15, 0.9, 1.2, 0.4)
    m.box(head, IRON_DK, 1.2, -3.2, -3.2, 0.5, 0.9, 0.35)
    dec += [(HOT, head, 0.2, -4.5, -3.0, 2.6, 0.2, 0.2), (HOT, head, -3.05, -6.0, 0.8, 0.2, 0.2, 2.8)]
    # 左半分だけの胸当て(溶けた縁が光る)
    m.box(torso, IRON, 0.2, -11.4, -2.6, 3.8, 5.4, 0.8, rot=(rad(-4), rad(-12), 0))
    m.box(torso, IRON_DK, 0.3, -6.2, -2.4, 3.3, 0.6, 0.6, rot=(rad(-4), rad(-12), 0))
    dec += [(HOT2, torso, 0.2, -11.4, -2.7, 0.2, 5.4, 0.3)]
    for i, y in enumerate((-10.6, -8.8, -7.0)):
        m.box(torso, IRON_DK, 0.1, y, -2.2, 0.4, 0.5 + i * 0.4, 0.4)              # 縁から垂れた鉄
    # 右の肩当て(焼けた鉄の板 2 段)
    m.box(P['arm_r'], IRON, -1.8, -1.7, -1.9, 3.4, 1.4, 3.8, rot=(0, 0, rad(-14)))
    m.box(P['arm_r'], IRON_DK, -1.9, -0.6, -1.8, 3.2, 1.2, 3.6, rot=(0, 0, rad(-20)))
    m.box(P['arm_r'], GOLD, -1.85, -1.75, -1.95, 3.5, 0.3, 0.3, rot=(0, 0, rad(-14)))
    # 焼け焦げた近衛の陣羽織: 背(cloth_b)と腰の前。裾は長さを揃えずに破れている
    cb = P['cloth_b']
    for i, (x, L) in enumerate(((-3.0, 9.5), (-1.6, 12.0), (-0.2, 10.5), (1.2, 13.0), (2.4, 8.5))):
        m.box(cb, RED if i % 2 else RED_DK, x, 0, 0, 1.4, L, 0.4)
        dec.append((mt['SOOT'], cb, x, L - 1.4, -0.05, 1.4, 1.4, 0.5))
    dec.append((GOLD, cb, -3.0, 0.4, 0.38, 6.6, 0.4, 0.1))
    front = m.part(body, (0, 0.2, -1.8), name='tabard_f')
    for i, (x, L) in enumerate(((-1.6, 6.5), (-0.4, 8.0), (0.8, 5.5))):
        m.box(front, RED_DK if i == 1 else RED, x, 0, -0.2, 1.2, L, 0.4)
    m.box(front, GOLD, -1.8, -0.3, -0.3, 3.8, 0.5, 0.5)
    dec.append((mt['SOOT'], front, -0.4, 6.6, -0.25, 1.2, 1.4, 0.5))
    # 左の前腕は焼けた宮殿の鉄の門と溶け合う。腕を前へ曲げて門を前に構える姿を骨の休め(bind)に入れる
    al, fl = P['arm_l'], P['forearm_l']
    al.rot = (rad(-22), 0, rad(-10))
    fl.rot = (rad(-58), 0, 0)
    gate = m.part(fl, (0.6, 3.0, -1.2), (rad(80), rad(-8), 0), name='gate')
    for i in range(6):                                                             # 縦の鉄格子(下は溶けて長さが揃わない)
        x = -4.2 + i * 1.6
        L = (12.0, 11.0, 13.2, 12.4, 10.6, 11.6)[i]
        m.box(gate, IRON, x, -6.5, -0.45, 0.8, L, 0.8)
        m.box(gate, IRON_DK, x + 0.15, L - 7.0, -0.35, 0.5, 1.0 + (i % 3) * 0.6, 0.6)   # 垂れて固まった鉄
        pk = m.part(gate, (x + 0.4, -6.5, 0))                                       # 槍の穂先の飾り
        m.box(pk, GOLD, -0.5, -0.6, -0.5, 1.0, 0.6, 1.0)
        m.box(pk, IRON_DK, -0.3, -2.0, -0.3, 0.6, 1.4, 0.6)
        m.box(pk, IRON_DK, -0.15, -2.7, -0.15, 0.3, 0.7, 0.3)
    for y in (-4.6, -0.4, 3.4):                                                    # 横の桟(少し歪む)
        m.box(gate, IRON_DK, -4.6, y, -0.7, 9.6, 0.8, 1.0, rot=(0, 0, rad(2 if y < 0 else -3)))
    m.box(gate, GOLD, -1.4, -2.4, -0.9, 2.8, 2.8, 0.5)                             # 門の紋の円盤(宮殿の紋)
    m.box(gate, IRON_DK, -0.8, -1.8, -1.15, 1.6, 1.6, 0.3)
    dec += [(HOT, gate, -4.6, -0.4, -0.75, 9.6, 0.2, 0.1), (HOT2, gate, -0.4, -1.4, -1.2, 0.8, 0.8, 0.1),
            (HOT, gate, -2.6, 3.4, -0.75, 0.2, 2.5, 0.1), (HOT, gate, 2.2, 3.4, -0.75, 0.2, 2.0, 0.1)]
    m.box(fl, IRON_DK, -1.1, 1.6, -1.2, 2.2, 2.4, 2.0)                             # 腕の骨を呑む溶けた鉄の塊
    dec.append((HOT, fl, -1.1, 3.8, -1.25, 2.2, 0.2, 0.2))
    # 右手の剣(刃こぼれした近衛の長剣。柄・鍔・刃。刃の根元の溝が赤く光る)
    sw = m.part(P['forearm_r'], (0, 6.0, -0.4), (rad(-62), 0, 0), name='blade')
    m.box(sw, RUST, -0.4, -1.8, -0.4, 0.8, 2.4, 0.8)
    m.box(sw, GOLD, -0.5, -2.4, -0.5, 1.0, 0.6, 1.0)
    m.box(sw, GOLD, -2.0, 0.6, -0.5, 4.0, 0.7, 1.0)
    m.box(sw, BLADE, -0.9, 1.3, -0.25, 1.8, 8.4, 0.5)
    m.box(sw, BLADE, -0.7, 9.7, -0.25, 1.4, 2.2, 0.5)
    m.box(sw, BLADE, -0.4, 11.9, -0.25, 0.8, 1.2, 0.5)
    m.box(sw, IRON_DK, 0.55, 4.0, -0.3, 0.4, 1.0, 0.6)                             # 刃こぼれ(暗い欠け)
    m.box(sw, IRON_DK, -0.95, 7.2, -0.3, 0.4, 0.8, 0.6)
    dec += [(HOT, sw, -0.15, 1.4, -0.3, 0.3, 4.5, 0.1), (HOT, sw, -0.15, 1.4, 0.2, 0.3, 4.5, 0.1)]
    return m, mats, 20.0, dec


def ash_bone_guard_anims():
    """灰骨の衛兵の動き。盾(門)を前に構えて人型の歩き。斬り(2 連の袈裟: 右上から左下、返して左下から右上)・
    盾打ち(門を前へ押し出して半歩踏み込む)。待機は顎がわずかに震え、肋の火が揺れる。"""
    mob = 'ash_bone_guard'
    a, gaits, checks, pts = human_anims(mob, ash_bone_guard)
    def flick(t, k=1.0):
        return P(jaw=(4 * k * (0.5 + 0.5 * S(t, 0.4)), 0, 0), flame_0=(0, 0, 8 * S(t, 0.5)), flame_1=(0, 0, -10 * S(t, 0.7, ph=0.3)),
                 flame_2=(0, 0, 9 * S(t, 0.45, ph=0.6)), rib_fire_s=(1 + 0.08 * S(t, 0.6),) * 3)
    rest = mix(pose_at(a['idle'], 0.0), P(torso=(4, 0, 0), arm_r=(-20, 0, 6), forearm_r=(-20, 0, 0)), 1.0)
    base_idle = a['idle']
    a['idle'] = sample(4.0, lambda t: mix(mix(pose_at(base_idle, t), P(arm_r=(-20, 0, 6), forearm_r=(-20, 0, 0)), 1.0), flick(t), 1.0))
    def combo(t):
        ph_, k = phase(t, mob, 'combo')
        if ph_ == 'wind':
            c = sm(k)
            return mix(rest, P(torso=(-8 * c, -30 * c, 0), arm_r=(-160 * c, 0, -15 * c), forearm_r=(-25 * c, 0, 0), head=(0, 10 * c, 0), jaw=(12 * c, 0, 0)), 1.0)
        if ph_ == 'act':
            w, a_, r = MOVES[mob]['combo']
            tt = k * a_
            if tt < 6:      # 1 太刀目: 右上から左下へ袈裟
                q_ = sm(min(1.0, tt / 2.5))
                return mix(rest, P(torso=(-8 + 26 * q_, -30 + 62 * q_, 0), arm_r=(-160 + 140 * q_, 0, -15 + 40 * q_), forearm_r=(-25 + 10 * q_, 0, 0),
                                   body_p=(0, -0.3 * q_, -1.2 * q_), jaw=(12, 0, 0)), 1.0)
            q_ = sm(min(1.0, (tt - 6) / 2.5))   # 2 太刀目: 返して左下から右上へ
            return mix(rest, P(torso=(18 - 22 * q_, 32 - 60 * q_, 0), arm_r=(-20 - 110 * q_, 0, 25 - 45 * q_), forearm_r=(-15 - 10 * q_, 0, 0),
                               body_p=(0, -0.3, -1.2 - 1.0 * q_), jaw=(12 - 6 * q_, 0, 0)), 1.0)
        r_ = 1 - sm(k)
        return mix(rest, P(torso=(-4 * r_, -28 * r_, 0), arm_r=(-130 * r_, 0, -20 * r_), forearm_r=(-25 * r_, 0, 0), body_p=(0, -0.3 * r_, -2.2 * r_), jaw=(6 * r_, 0, 0)), 1.0)
    a['combo'] = sample(length(mob, 'combo'), combo, loop=False)
    a['bash'] = keyed(mob, 'bash', rest, P(torso=(-6, 25, 0), arm_l=(10, 0, -10), forearm_l=(20, 0, 0), body_p=(0, 0.4, 1.0), head=(8, -15, 0)),
                      P(torso=(14, -15, 0), arm_l=(-30, 0, 10), forearm_l=(-10, 0, 0), body_p=(0, -0.4, -3.0), head=(-6, 10, 0), jaw=(18, 0, 0)), hit=0.3,
                      shake=lambda t: flick(t, 0.6))
    return a, gaits, checks, pts


def page_scribe():
    """頁骨の書記(灰都の雑魚。Lv54〜58)。焼けた記録庫で、燃える願いの文を書き続ける書記の骨。
    実物: 人の骨(上と同じ)を、机に向かい続けた猫背に曲げる(背 22 度・首は前へ突き出す)。指は長く、ペンを握る形に曲がる。
    借りた考え(形・名前は写さない): モンスターハンターの粉塵を置いて遅れて爆ぜさせる大型(砕竜の粘菌)の「置いた印が時間差で爆ぜる」流れ
    → 床に書いた火の文字が、少し後で燃え上がる。遠くからインクを投げ、近寄られたらペン先の指で引っかく。
    ありえない体(コンセプト「燃え残った願いの記録」): 頭蓋の代わりに燃えるインク壺が首に載り(黒いインクが煮え、口から青白い炎が立つ。
    羽根ペンが刺さったまま)、下顎だけが壺の底に残って歯を鳴らす。背骨は綴じた紙の束に置き換わり(赤い綴じ糸、焦げた小口、文字の行が光る)、
    背から頁が 3 枚、焼けた翼のように開いて震える。右手の指先は金属のペン先。左手は開いた帳面を持ち、頁の文字が燃える。体の周りを焼けた頁が回る。"""
    m, mats, hy, dec, P, mt = _ash_skeleton(hunch=22.0, finger_len=(2.0, 1.7), spine=False, skull=False)
    PAPER, PAPER_DK, INK, GLASS, BRASS, CORD, ROBE, ROBE_DK, BLUE, BLUE2, SCRIPT, FEATHER = range(8, 20)
    mats.update({PAPER: ('cloth', (222, 208, 172)), PAPER_DK: ('cloth', (160, 138, 104)), INK: ('flat', (16, 14, 26)), GLASS: ('crystal', (58, 70, 78)),
                 BRASS: ('metal', (150, 120, 62)), CORD: ('cloth', (140, 34, 30)), ROBE: ('cloth', (84, 78, 76)), ROBE_DK: ('cloth', (50, 44, 46)),
                 BLUE: ('glow', (150, 214, 255)), BLUE2: ('glow', (230, 246, 255)), SCRIPT: ('glow', (255, 170, 80)), FEATHER: ('fur', (196, 190, 178))})
    torso, head, body = P['torso'], P['head'], P['body']
    # 背骨を綴じた紙の束に置き換える
    for i in range(7):
        y = -0.3 - i * 1.7
        bk = m.part(torso, (0, y, 1.2), (rad((i % 2) * 4 - 2), rad((i % 3 - 1) * 5), 0), name='folio_%d' % i)
        m.box(bk, PAPER if i % 2 == 0 else PAPER_DK, -1.2, -1.6, -0.6, 2.4, 1.6, 1.6)
        m.box(bk, CORD, -1.25, -1.0, 0.95, 2.5, 0.35, 0.2)                          # 綴じ糸
        dec += [(SCRIPT, bk, -1.0, -1.3, -0.65, 2.0, 0.2, 0.1), (SCRIPT, bk, -0.8, -0.7, -0.65, 1.4, 0.2, 0.1),
                (mt['SOOT'], bk, -1.25, -1.6, -0.6, 0.1, 1.6, 1.6)]
    # 背から開く 3 枚の頁(焼けた翼のように)
    for i, (x, yaw, L) in enumerate(((-0.8, -38, 7.0), (0.2, 4, 8.5), (1.0, 40, 6.5))):
        lf = m.part(torso, (x, -10.0, 2.2), (rad(-30), rad(yaw), rad((i - 1) * -12)), name='leaf_%d' % i)
        m.box(lf, PAPER, -1.6, -L, 0, 3.2, L, 0.3)
        m.box(lf, PAPER_DK, -1.4, -L - 0.8, 0, 2.2, 0.8, 0.3)
        for j in range(int(L // 1.4)):
            dec.append((SCRIPT, lf, -1.2, -L + 0.6 + j * 1.4, -0.05, 2.0 - (j % 2) * 0.7, 0.2, 0.1))
        dec.append((mt['SOOT'], lf, -1.6, -L - 0.8, -0.05, 3.2, 1.2, 0.4))
    # 頭蓋の代わりの燃えるインク壺(頭の骨の箱を外し、下顎だけ残す)
    m.box(head, GLASS, -2.6, -4.6, -2.6, 5.2, 3.6, 5.2)                            # 壺の胴
    m.box(head, GLASS, -2.0, -5.3, -2.0, 4.0, 0.7, 4.0)                            # 壺の肩(丸みの段)
    m.box(head, GLASS, -2.9, -3.8, -2.0, 5.8, 2.2, 4.0)                            # 胴の膨らみ(角を落とす)
    m.box(head, GLASS, -2.0, -3.8, -2.9, 4.0, 2.2, 5.8)
    m.box(head, BRASS, -2.8, -1.1, -2.8, 5.6, 0.7, 5.6)                            # 底の真鍮の輪
    m.box(head, BRASS, -1.6, -6.4, -1.6, 3.2, 1.2, 3.2)                            # 首
    m.box(head, BRASS, -1.9, -6.8, -1.9, 3.8, 0.5, 3.8)                            # 口の縁
    m.box(head, INK, -1.3, -6.9, -1.3, 2.6, 0.4, 2.6)                              # 煮えるインク
    flame = m.part(head, (0, -6.9, 0), name='ink_flame')
    m.box(flame, BLUE, -1.2, -2.2, -1.2, 2.4, 2.2, 2.4)
    m.box(flame, BLUE2, -0.6, -1.6, -0.6, 1.2, 1.6, 1.2)
    t1 = m.part(flame, (0.2, -2.2, 0), (0, 0, rad(-8)), name='ink_flame2')
    m.box(t1, BLUE, -0.7, -2.0, -0.7, 1.4, 2.0, 1.4)
    t2 = m.part(t1, (0, -2.0, 0), (0, 0, rad(14)), name='ink_flame3')
    m.box(t2, BLUE, -0.35, -1.4, -0.35, 0.7, 1.4, 0.7)
    for i, (x, z, h) in enumerate(((-2.0, -1.2, 1.6), (1.7, 0.6, 2.2), (-0.6, 2.0, 1.2), (0.9, -2.0, 1.8))):
        m.box(head, INK, x - 0.3, -5.2, z - 0.3, 0.6, h, 0.6)                     # 縁から垂れたインク
    quill = m.part(head, (0.6, -6.8, 0.4), (rad(18), 0, rad(-26)), name='quill')
    m.box(quill, mt['BONE_DK'], -0.2, -9.0, -0.2, 0.4, 9.0, 0.4)
    for j in range(6):
        w = 1.6 - abs(j - 2.5) * 0.3
        m.box(quill, FEATHER, 0.2, -8.6 + j * 1.2, -0.15, w, 1.1, 0.3)
        m.box(quill, FEATHER, -0.2 - w * 0.7, -8.4 + j * 1.2, -0.15, w * 0.7, 1.0, 0.3)
    dec += [(SCRIPT, head, -2.65, -4.0, -2.65, 5.3, 0.2, 0.2), (SCRIPT, head, -1.2, -3.2, -2.7, 2.4, 0.2, 0.1),   # ガラスに映る火の文字
            (BLUE2, head, -1.0, -6.95, -1.0, 2.0, 0.1, 2.0)]
    jaw = P['jaw']
    jaw.off = (0, -0.2, -1.6)                                                      # 壺の底に残った下顎(前へ垂れる)
    jaw.rot = (rad(18), 0, 0)
    # 書記の外套(肩から胸の上と背、裾は焦げて破れ、端が燃える)
    for sx in (1, -1):                                                             # 肩から垂れる短い外套(肩の線に沿って下がる)
        mt_ = m.part(torso, (sx * 2.2, -11.9, 0.2), (0, 0, rad(sx * 24)), name='mantle_' + ('l' if sx > 0 else 'r'))
        m.box(mt_, ROBE, -2.6, 0, -2.9, 5.2, 1.0, 5.8)
        for j, L in enumerate((2.6, 3.6, 2.2, 3.2)):
            m.box(mt_, ROBE_DK if j % 2 else ROBE, -2.4 + j * 1.25 if sx > 0 else 1.2 - j * 1.25, 1.0, -2.8, 1.2, L, 0.4)
            dec.append((SCRIPT, mt_, -2.4 + j * 1.25 if sx > 0 else 1.2 - j * 1.25, 0.7 + L, -2.85, 1.2, 0.3, 0.5))
    m.box(head, ROBE_DK, -2.6, -5.0, 2.4, 5.2, 5.4, 1.8)                           # 背へ落ちた頭巾
    cb = P['cloth_b']
    for i, (x, L) in enumerate(((-3.6, 11.0), (-2.2, 14.0), (-0.8, 12.5), (0.6, 15.0), (2.0, 11.5), (3.2, 13.5))):
        m.box(cb, ROBE if i % 2 else ROBE_DK, x - 0.2, 0, -0.2, 1.4, L, 0.5)
        dec.append((SCRIPT, cb, x - 0.2, L - 0.5, -0.25, 1.4, 0.4, 0.6))
    front = m.part(body, (0, -0.4, -1.6), name='robe_f')
    for i, (x, L) in enumerate(((-2.6, 8.0), (-1.2, 9.5), (0.2, 7.5), (1.6, 9.0))):
        m.box(front, ROBE_DK if i % 2 else ROBE, x, 0, -0.3, 1.3, L, 0.4)
        dec.append((SCRIPT, front, x, L - 0.4, -0.35, 1.3, 0.4, 0.5))
    m.box(body, CORD, -3.0, -1.4, -2.0, 6.0, 0.6, 3.8)                             # 腰の紐
    # 右手: 指先が金属のペン先
    fr = P['forearm_r']
    for c in fr.children:
        for g in c.children:
            if g.cubes and len(g.cubes) == 2: g.cubes[1] = (BRASS, -0.22, g.cubes[1][2] - 0.1, -0.32, 0.44, 1.2, 0.44)
    m.box(fr, INK, -1.0, 2.6, -0.8, 2.0, 1.6, 1.6)                                 # インクで黒く染まった手首
    # 左手: 開いた帳面(頁の文字が燃える)
    fl = P['forearm_l']
    fl.rot = (rad(-50), 0, rad(6))
    book = m.part(fl, (0, 5.6, -0.6), (rad(40), 0, 0), name='book')
    for sx in (1, -1):
        pg = m.part(book, (0, 0, 0), (0, rad(sx * 18), 0))
        m.box(pg, PAPER_DK, 0 if sx > 0 else -3.4, -0.3, -2.4, 3.4, 0.4, 4.8)
        m.box(pg, PAPER, 0.2 if sx > 0 else -3.2, -0.6, -2.2, 3.0, 0.3, 4.4)
        for j in range(4): dec.append((SCRIPT, pg, (0.5 if sx > 0 else -2.9), -0.65, -1.8 + j * 1.0, 2.4 - (j % 2) * 0.8, 0.1, 0.2))
    # 体の周りを回る焼けた頁
    orbit = m.part(body, (0, -6.0, 0), name='orbit')
    for i in range(3):
        ang = i * 2 * math.pi / 3
        pg = m.part(orbit, (math.cos(ang) * 7.0, -1.5 * i, math.sin(ang) * 7.0), (rad(10), -ang, rad(-15 + i * 12)), name='page_%d' % i)
        m.box(pg, PAPER, -1.2, -1.6, -0.1, 2.4, 3.2, 0.2)
        dec += [(SCRIPT, pg, -1.0, -1.2, -0.15, 2.0, 0.2, 0.3), (SCRIPT, pg, -1.0, -0.4, -0.15, 1.4, 0.2, 0.3), (SCRIPT, pg, -1.0, 0.4, -0.15, 1.8, 0.2, 0.3),
                (mt['SOOT'], pg, -1.2, 1.0, -0.15, 2.4, 0.6, 0.3)]
    return m, mats, 18.0, dec


def page_scribe_anims():
    """頁骨の書記の動き。猫背で歩き、周りの頁がゆっくり回る。書き(右手のペン先で空に文を書いて、床へ振り下ろす: 火の文字が後で燃え上がる)・
    インク(壺を前へ傾けて、首を振ってインクの塊を飛ばす)・引っかき(ペン先の指で斜めに裂く)。待機は下顎が歯を鳴らし、背の頁が震える。"""
    mob = 'page_scribe'
    a, gaits, checks, pts = human_anims(mob, page_scribe)
    def life(t, k=1.0):
        chatter = 10 * k * max(0.0, S(t, 0.25)) * (1 if (t % 2.0) < 0.8 else 0)
        return P(jaw=(chatter, 0, 0), leaf_0=(6 * S(t, 0.9), -6 * S(t, 1.3), 0), leaf_1=(5 * S(t, 1.1, ph=0.3), 0, 0), leaf_2=(6 * S(t, 0.8, ph=0.6), 6 * S(t, 1.2), 0),
                 ink_flame=(0, 0, 6 * S(t, 0.5)), ink_flame2=(0, 0, -10 * S(t, 0.6, ph=0.2)), ink_flame3=(0, 0, 14 * S(t, 0.4, ph=0.5)),
                 orbit=(0, (t % 6.0) / 6.0 * 360.0, 0), page_0=(0, 0, 10 * S(t, 1.4)), page_1=(0, 0, 10 * S(t, 1.4, ph=0.33)), page_2=(0, 0, 10 * S(t, 1.4, ph=0.66)))
    base_idle, base_walk = a['idle'], a['walk']
    a['idle'] = sample(6.0, lambda t: mix(pose_at(base_idle, t), life(t), 1.0))
    WL = base_walk['animation_length']
    a['walk'] = sample(WL, lambda t: mix(pose_at(base_walk, t), mix(life(t, 0.5), P(orbit=(0, 0, 0)), 1.0), 1.0), step=WL / 24)
    rest = pose_at(a['idle'], 0.0)
    a['script'] = keyed(mob, 'script', rest,
                        P(torso=(-12, -20, 0), arm_r=(-150, 0, -20), forearm_r=(-30, 0, 0), head=(-10, 10, 0), leaf_0=(-25, 0, 0), leaf_1=(-30, 0, 0), leaf_2=(-25, 0, 0)),
                        P(torso=(26, 10, 0), arm_r=(-30, 0, 20), forearm_r=(-10, 0, 0), head=(14, -6, 0), body_p=(0, -1.4, -0.6), jaw=(16, 0, 0),
                          leaf_0=(20, 0, 0), leaf_1=(25, 0, 0), leaf_2=(20, 0, 0)), hit=0.4, shake=lambda t: life(t, 0.6))
    a['ink'] = keyed(mob, 'ink', rest, P(torso=(-14, 0, 0), head=(-30, 0, 0), arm_l=(10, 0, -10)),
                     P(torso=(20, 0, 0), head=(40, 0, 0), body_p=(0, -0.4, -0.8), jaw=(20, 0, 0)), hit=0.25, shake=lambda t: life(t, 0.4))
    a['scratch'] = keyed(mob, 'scratch', rest, P(torso=(-6, -30, 0), arm_r=(-120, 0, -30), forearm_r=(-40, 0, 0), jaw=(14, 0, 0)),
                         P(torso=(18, 30, 0), arm_r=(-20, 0, 30), forearm_r=(-5, 0, 0), body_p=(0, -0.4, -1.4), jaw=(22, 0, 0)), hit=0.3)
    return a, gaits, checks, pts


_WOLF_BONES = ('body', 'chest', 'loin', 'neck', 'head', 'jaw', 'ear_l', 'ear_r', 'tail1', 'tail2', 'tail3') + tuple(
    b + s for s in ('l', 'r') for b in ('scapula_f', 'arm_f', 'forearm_f', 'pastern_f', 'paw_f', 'thigh_h', 'shin_h', 'hock_h', 'paw_h'))


def coin_bone_hound():
    """硬貨骨の猟犬(灰都の雑魚。Lv54〜58。群れで出る)。焼けた都で、死者の渡し賃を集め続ける猟犬の骨。
    実物: 犬の骨(狼の骨と同じ関節の位置): 細長い頭蓋と長い鼻面・大きな犬歯・深く狭い胸郭(肋骨 13 対)・細い腰・長い脚の骨・趾で立つ。
    借りた考え(形・名前は写さない): モンスターハンターの素早い牙獣(獄狼竜)の、間を置かない短い連続の噛みつきと、横へ回り込んでからの噛みつき
    → 群れで横へ回り込み、跳びかかって噛む。
    ありえない体(コンセプト「死者の渡し賃」): 背骨は溶けた渡し賃の硬貨が溶け合った鎖に置き換わり(首から尾の先まで、硬貨が斜めに重なって連なる。
    継ぎ目は溶けた金が赤く光る)、両の眼窩には死者の目に載せた硬貨が嵌まって光る。胸郭の中には溶けた硬貨の塊が赤く燃え、吠えると硬貨の欠片を撒く。"""
    m, mats, hy, decals = wolf(moss=True)
    keep = set(_WOLF_BONES)
    bones = {}
    def walk(p):
        bones[p.name] = p
        p.children = [c for c in p.children if c.name in keep]
        for c in p.children: walk(c)
    walk(m.root)
    BONE, BONE_DK, CART, SOOT, GOLD, GOLD_DK, VERD, HOT, HOT2, EYE = range(10)
    mats = {BONE: ('bone', (200, 190, 168)), BONE_DK: ('bone', (148, 136, 118)), CART: ('bone', (104, 94, 84)), SOOT: ('flat', (22, 18, 18)),
            GOLD: ('metal', (214, 170, 70)), GOLD_DK: ('metal', (150, 112, 44)), VERD: ('metal', (96, 140, 112)), HOT: ('glow', (255, 150, 50)),
            HOT2: ('glow', (255, 214, 120)), EYE: ('eye', (255, 220, 120))}
    dec = []
    b = bones
    chest, loin, neck, head, jaw = b['chest'], b['loin'], b['neck'], b['head'], b['jaw']
    # 胸郭: 背の線から前下がりに回る肋骨 6 対と胸骨。中に溶けた硬貨の塊が燃える
    for i, z in enumerate((-7.4, -6.1, -4.8, -3.5, -2.2, -0.9)):
        dep = (5.8, 6.4, 6.6, 6.4, 5.6, 4.4)[i]
        for sx in (1, -1):
            rb = m.part(chest, (sx * 1.0, -2.6, z), (rad(-14), 0, rad(sx * -16)))
            m.box(rb, BONE, -0.3, 0, -0.3, 0.6, dep, 0.6)
            m.box(rb, CART, -0.28, dep, -0.28, 0.56, 0.9, 0.56, rot=(0, 0, rad(sx * 40)))
    m.box(chest, BONE_DK, -0.5, 3.4, -8.4, 1.0, 0.8, 6.4, rot=(rad(-6), 0, 0))     # 胸骨
    m.box(chest, GOLD_DK, -1.8, -1.0, -6.6, 3.6, 3.4, 5.0)                          # 溶けた硬貨の塊
    m.box(chest, HOT, -1.4, -0.6, -6.2, 2.8, 2.6, 4.2)
    for i, (x, z, L) in enumerate(((-0.8, -5.6, 1.8), (0.5, -4.4, 2.6), (-0.2, -3.0, 1.4))):
        m.box(chest, HOT2 if i == 1 else HOT, x - 0.2, 2.3, z - 0.2, 0.4, L, 0.4)     # 胸の底から垂れる溶けた金
    # 背骨の代わりの硬貨の鎖: 首・胸・腰・尾に、斜めに重なった硬貨を連ねる
    def coins(part, z0, z1, y, n, size=1.7, tilt=28):
        for i in range(n):
            z = z0 + (z1 - z0) * i / max(1, n - 1)
            c = m.part(part, (0, y, z), (rad(tilt), 0, rad((i % 2) * 8 - 4)))
            m.box(c, GOLD if i % 3 else VERD, -size / 2, -size / 2, -0.25, size, size, 0.5)
            dec.append((HOT, c, -size / 2 + 0.2, size / 2 - 0.15, -0.3, size - 0.4, 0.15, 0.6))
            dec.append((GOLD_DK, c, -0.3, -0.3, -0.3, 0.6, 0.6, 0.1))
    coins(chest, -8.0, 0.8, -3.0, 7, 2.0)
    coins(loin, 1.2, 8.6, -2.6, 6, 1.8)
    coins(neck, -5.0, 0.0, -1.6, 4, 1.6)
    for k, t_ in enumerate(('tail1', 'tail2', 'tail3')):
        coins(b[t_], 0.2, (3.6, 3.0, 2.8)[k], 0, (3, 3, 3)[k], (1.5, 1.3, 1.1)[k], 70)
    m.box(b['tail3'], GOLD_DK, -0.4, -0.4, 2.8, 0.8, 0.8, 1.2)
    # 骨盤
    m.box(loin, BONE_DK, -2.4, -2.2, 5.4, 4.8, 2.0, 3.4)
    m.box(loin, BONE, -1.6, -0.6, 6.0, 3.2, 1.8, 2.4)
    m.box(loin, BONE_DK, -0.5, -2.0, 1.0, 1.0, 1.0, 4.6)                            # 腰椎の芯(硬貨の下)
    # 首の椎骨
    m.box(neck, BONE_DK, -0.6, -1.0, -5.0, 1.2, 1.2, 5.6)
    # 頭蓋: 長い鼻面・張った頬骨・大きな犬歯・目の硬貨
    m.box(head, BONE, -1.9, -2.6, -3.4, 3.8, 3.0, 4.0)                              # 脳函
    m.box(head, BONE, -1.4, -2.4, 0.4, 2.8, 2.2, 1.0)                               # 後頭の稜
    m.box(head, BONE_DK, -0.3, -3.2, -2.8, 0.6, 0.7, 3.8)                           # 矢状稜
    m.box(head, BONE_DK, -1.3, -0.9, -6.0, 2.6, 1.6, 2.8)                           # 鼻面の根元
    m.box(head, BONE_DK, -1.0, -0.7, -8.4, 2.0, 1.3, 2.6)                           # 鼻面の先(細る)
    m.box(head, BONE, -1.1, -1.5, -7.4, 2.2, 0.7, 4.0)
    for sx in (1, -1):
        m.box(head, BONE, 0 if sx > 0 else -0.8, -1.4, -4.2, 0.8, 1.0, 3.2, off=(sx * 2.0, 0, 0))   # 頬骨の弓
        m.box(head, BONE, -0.3, 0.6, -0.3, 0.6, 2.2, 0.6, off=(sx * 1.0, 0, -7.4), rot=(rad(10), 0, 0))   # 上の犬歯(長い)
        dec.append((SOOT, head, 0.4 if sx > 0 else -2.2, -2.5, -3.75, 1.8, 1.6, 0.2))               # 落ちくぼんだ眼窩
        cn = m.part(head, (sx * 1.3, -1.7, -3.8), (0, rad(sx * 20), 0), name='eye_coin_' + ('l' if sx > 0 else 'r'))
        m.box(cn, GOLD, -0.75, -0.75, -0.25, 1.5, 1.5, 0.45)
        dec += [(HOT2, cn, -0.5, -0.5, -0.35, 1.0, 1.0, 0.1)]
    for x in (-1.1, -0.4, 0.3, 0.9):
        dec.append((SOOT, head, x, 0.6, -8.25, 0.2, 0.2, 4.0))
    m.box(jaw, BONE_DK, -1.3, 0.0, -4.6, 2.6, 0.9, 5.0)                            # 下顎
    m.box(jaw, BONE, -1.2, -0.5, -4.4, 2.4, 0.5, 4.2)                              # 下の歯
    for sx in (1, -1):
        m.box(jaw, BONE, -0.25, -1.6, -0.25, 0.5, 1.6, 0.5, off=(sx * 0.9, 0, -4.2), rot=(rad(-8), 0, 0))   # 下の犬歯
    for x in (-1.0, -0.3, 0.4):
        dec.append((SOOT, jaw, x, -0.55, -4.45, 0.2, 0.2, 4.0))
    dec += [(SOOT, head, -0.5, -0.9, -8.25, 1.0, 0.6, 0.2)]                         # 鼻の穴
    for sx in (1, -1):
        e = b['ear_' + ('l' if sx > 0 else 'r')]
        m.box(e, BONE_DK, -0.3, -1.2, -0.3, 0.6, 1.2, 0.6)                        # 耳の付け根の骨の突起
    # 脚の骨
    for s in ('l', 'r'):
        m.box(b['scapula_f' + s], BONE_DK, -0.3, -0.8, -1.0, 0.6, 4.2, 2.0)
        m.box(b['arm_f' + s], BONE_DK, -0.9, -0.7, -0.9, 1.8, 1.6, 1.8)
        m.box(b['arm_f' + s], BONE, -0.5, 0.6, -0.5, 1.0, 3.6, 1.0)
        m.box(b['forearm_f' + s], BONE_DK, -0.8, -0.4, -0.8, 1.6, 1.2, 1.6)
        m.box(b['forearm_f' + s], BONE, -0.6, 0.5, -0.45, 0.55, 4.5, 0.55)
        m.box(b['forearm_f' + s], BONE_DK, 0.05, 0.5, -0.3, 0.5, 4.3, 0.5)
        m.box(b['pastern_f' + s], BONE, -0.6, -0.2, -0.6, 1.2, 1.9, 1.2)
        m.box(b['thigh_h' + s], BONE_DK, -1.0, -0.9, -1.0, 2.0, 1.6, 2.0)
        m.box(b['thigh_h' + s], BONE, -0.55, 0.6, -0.55, 1.1, 3.8, 1.1)
        m.box(b['thigh_h' + s], BONE_DK, -0.9, 4.2, -0.9, 1.8, 1.0, 1.8)
        m.box(b['shin_h' + s], BONE, -0.55, 0.0, -0.5, 1.0, 4.9, 1.0)
        m.box(b['hock_h' + s], BONE_DK, -0.6, -0.4, -0.2, 1.2, 1.0, 1.4)           # かかとの突起
        m.box(b['hock_h' + s], BONE, -0.5, 0.4, -0.5, 1.0, 2.6, 1.0)
        for paw in ('paw_f' + s, 'paw_h' + s):
            for i, x in enumerate((-0.85, -0.3, 0.25, 0.8)):
                tp = m.part(b[paw], (x, -0.3, -0.4), (rad(-6), rad((i - 1.5) * -6), 0))
                m.box(tp, BONE, -0.22, 0, -1.7, 0.45, 0.7, 1.7)
                m.box(tp, CART, -0.15, 0.25, -2.25, 0.3, 0.4, 0.55)
            m.box(b[paw], BONE_DK, -0.8, -0.5, -0.6, 1.6, 0.8, 1.2)
    return m, mats, 10.0, dec


COIN_HOUND_K = 1.4


def coin_bone_hound_anims():
    """硬貨骨の猟犬の動き。歩き・噛みつき・跳びかかりは狼の骨の動き。撒き(howl の枠): 首を振り上げて顎を大きく開き、胸の硬貨の欠片を撒き散らす。"""
    a, gaits, checks, pts = wolf_anims('coin_bone_hound', coin_bone_hound)
    base = a['idle']
    a['idle'] = sample(base['animation_length'], lambda t: mix(pose_at(base, t), P(jaw=(6 + 6 * max(0.0, S(t, 0.3)) * (1 if (t % 2.4) < 0.6 else 0), 0, 0)), 1.0))
    return a, gaits, checks, pts


ASH_GUARD_K = 1.15
MOVES['ash_bone_guard'] = {'combo': (12, 14, 14), 'bash': (14, 6, 16)}
MOBS['ash_bone_guard'] = ((lambda: scale_model(ash_bone_guard(), ASH_GUARD_K)), (lambda: scale_anims(ash_bone_guard_anims(), ASH_GUARD_K)), 'combo')
BOUNDS['ash_bone_guard'] = (3, 3)
MOVES['page_scribe'] = {'script': (16, 6, 14), 'ink': (12, 4, 12), 'scratch': (8, 4, 10)}
MOBS['page_scribe'] = (page_scribe, page_scribe_anims, 'script')
BOUNDS['page_scribe'] = (3, 3)
MOVES['coin_bone_hound'] = {'bite': (7, 3, 6), 'lunge': (12, 6, 12), 'howl': (10, 12, 8)}
MOBS['coin_bone_hound'] = ((lambda: scale_model(coin_bone_hound(), COIN_HOUND_K)), (lambda: scale_anims(coin_bone_hound_anims(), COIN_HOUND_K)), 'lunge')
BOUNDS['coin_bone_hound'] = (3, 2)


# ================================================================== 灰都の裏ボス「灰に沈む王」(依頼者の指示 2026-11-29: 地面から上半身が出ていて動けないボス、見た目は不気味に)
ASH_KING_K = 2.5     # 描画の倍率(模型の高さ 4.3 ブロック → 約 10.7 ブロック)。絵の細かさを保つため、模型は小さく作って描画で大きくする


def sunken_ash_king():
    """灰に沈む王(灰都の裏ボス。Lv65)。腰から下が灰の山に埋まった、10 ブロックほどの巨大な骨の上半身。動けない。
    調べた事: 人の骨(肋骨 12 対・鎖骨と肩甲骨・腰椎・橈骨と尺骨・下顎は別の骨)。灰の雑魚(_ash_skeleton)と同じ骨の作りを大きくする。
    借りた考え(形・名前は写さない): モンスターハンターの、本体を地中に隠して長い触腕で地面を薙ぎ・叩き・掴む古龍(骸龍)の
    「動かない本体 + 遠くまで届く腕で場を支配する」形、腕を叩きつけた後の手首と、開いた胸の奥の光る核を弱点として見せる流れ。
    コンセプト(灰都の最後の王): 都が焼けた夜、王は民の願いを全部胸に抱えて灰に沈んだ。肋の中は願いの炉になり(硬貨・頁・灯籠・赤い糸が
    燃え続ける)、王冠は頭蓋に溶けて流れ、両腕には燃える鎖、灰の山からは民の骨の手が王へ伸びる。
    ありえない体: 胸郭の前は左右の扉のように開き(cage_l / cage_r)、中の炉(core)が露わになる。眼窩の奥と炉の火は橙(第三形態で青)。
    骨: root > mound(灰の山と民の手 grasp_*) ・ sink(第二形態で沈む) > body(腰椎) > chest > cage_l/cage_r・core・rchain*・neck > head > jaw・
    arm_l/r > forearm_l/r > hand_l/r > 指。"""
    m = Model()
    BONE, BONE_DK, CART, SOOT, ASH, ASH_DK, EMBER, EMBER2, EYE, GOLD, GOLD_DK, GEM, IRON, IRON_HOT, PAPER, THREAD, LIGHT = range(17)
    mats = {BONE: ('bone', (198, 188, 166)), BONE_DK: ('bone', (146, 134, 116)), CART: ('bone', (104, 92, 82)), SOOT: ('flat', (18, 14, 14)),
            ASH: ('stone', (112, 106, 102)), ASH_DK: ('stone', (70, 66, 64)), EMBER: ('glow', (255, 150, 60)), EMBER2: ('glow', (255, 86, 34)),
            EYE: ('eye', (255, 210, 120)), GOLD: ('metal', (210, 166, 70)), GOLD_DK: ('metal', (140, 102, 40)), GEM: ('glow', (255, 60, 50)),
            IRON: ('metal', (58, 54, 60)), IRON_HOT: ('glow', (255, 120, 50)), PAPER: ('cloth', (214, 198, 160)), THREAD: ('glow', (255, 70, 70)),
            LIGHT: ('glow', (255, 236, 180))}
    dec = []
    # ---- 灰の山(動かない)。段を重ねて丸くし、上に燃えさしの点
    mound = m.part(m.root, (0, 24, 0), name='mound')
    for (r_, y0, h, mat) in ((29, 0, 2.5, ASH_DK), (22, -2.5, 2.5, ASH), (15, -5, 2.5, ASH), (9, -7.5, 2.0, ASH_DK), (5, -9.0, 1.5, ASH)):
        for k_ in range(6):                                                        # 丸く見えるように 15 度ずつ回した正方形を重ねる
            m.box(mound, mat, -r_ * 0.72, y0 - h, -r_ * 0.72, r_ * 1.44, h, r_ * 1.44, rot=(0, rad(k_ * 15), 0))
    for i in range(26):
        a_ = i * 2.39996
        r_ = 6 + (i * 37 % 19)
        y_ = -2.5 if r_ > 22 else -5 if r_ > 16 else -7.5
        dec.append((EMBER2 if i % 3 else EMBER, mound, math.cos(a_) * r_ - 0.5, y_ - 0.1, math.sin(a_) * r_ - 0.5, 1.0, 0.2, 1.0))
    # 灰の山に散る願いの残り: 硬貨の山・頁・倒れた灯籠・突き立った剣
    for (x, z, n) in ((-17, -10, 5), (14, -15, 4), (19, 8, 4), (-12, 15, 3)):
        for j in range(n):
            m.box(mound, GOLD if j % 2 else GOLD_DK, x + (j % 3) * 1.1 - 1, -3.2 - (j // 3) * 0.5, z + (j % 2) * 1.2 - 0.6, 1.2, 0.5, 1.2)
    for (x, z, yaw) in ((-6, -18, 20), (21, -4, -35), (-22, 2, 60)):
        pg = m.part(mound, (x, -2.6, z), (rad(-80), rad(yaw), rad(10)))
        m.box(pg, PAPER, -1.4, -1.8, 0, 2.8, 3.6, 0.3)
        dec.append((EMBER, pg, -1.4, 1.4, -0.05, 2.8, 0.4, 0.4))
    lan = m.part(mound, (-19, -3.2, -6), (rad(70), rad(30), 0))
    m.box(lan, IRON, -1.4, -3.2, -1.4, 2.8, 0.6, 2.8)
    m.box(lan, IRON, -1.2, -2.6, -1.2, 2.4, 2.6, 2.4)
    m.box(lan, LIGHT, -0.8, -2.4, -0.8, 1.6, 2.2, 1.6)
    for (x, z, rx, rz) in ((10, -20, -14, 12), (-24, -12, 10, -18), (24, 14, 18, 10)):
        sw = m.part(mound, (x, -2.4, z), (rad(rx), 0, rad(rz)))
        m.box(sw, IRON, -0.5, -9.0, -0.25, 1.0, 9.0, 0.5)
        m.box(sw, GOLD_DK, -1.6, -9.6, -0.4, 3.2, 0.6, 0.8)
        m.box(sw, CART, -0.3, -12.0, -0.3, 0.6, 2.4, 0.6)
    # 民の骨の手: 灰から王へ伸びる(第二形態の呼び出しで動く)
    for i, (x, z, len_, lean) in enumerate(((-15, -16, 6.5, 30), (8, -22, 7.5, 20), (21, -11, 5.5, 25), (-23, 6, 6.0, 35), (17, 17, 7.0, 15), (-9, 21, 5.0, 30))):
        yaw = math.degrees(math.atan2(-x, -z))
        g = m.part(mound, (x, -2.2 if abs(x) + abs(z) > 30 else -4.6, z), (rad(-lean), rad(yaw), 0), name='grasp_%d' % i)
        m.box(g, BONE_DK, -0.5, -len_, -0.5, 1.0, len_, 1.0)
        m.box(g, BONE, -0.9, -len_ - 1.2, -0.6, 1.8, 1.4, 1.2)
        for j in range(4):
            f = m.part(g, (-0.7 + j * 0.47, -len_ - 1.2, 0), (rad(-25 - j * 6), 0, rad((j - 1.5) * -8)))
            m.box(f, BONE, -0.18, -2.0, -0.18, 0.36, 2.0, 0.36)
            f2 = m.part(f, (0, -2.0, 0), (rad(-40), 0, 0))
            m.box(f2, BONE, -0.16, -1.4, -0.16, 0.32, 1.4, 0.32)
        dec.append((SOOT, g, -0.5, -2.0, -0.55, 1.0, 2.0, 0.1))
    # ---- 王
    sink = m.part(m.root, (0, 24, 0), name='sink')
    body = m.part(sink, (0, -5, 2), name='body')
    for i in range(5):                                                             # 腰椎(灰から出ている)
        y = 2 - i * 3
        m.box(body, BONE if i % 2 else BONE_DK, -2.6, y - 2.6, 0, 5.2, 2.6, 4.6)
        m.box(body, BONE_DK, -4.8, y - 2.0, 1.2, 9.6, 1.0, 2.0)
        m.box(body, BONE_DK, -0.8, y - 2.2, 4.6, 1.6, 1.6, 2.4)
        dec.append((SOOT, body, -2.6, y - 0.1, -0.05, 5.2, 0.2, 4.7))
    for sx in (1, -1):                                                             # 灰から覗く腸骨の縁
        m.box(body, BONE_DK, -4.0, -1.2, -1.6, 8.0, 2.4, 3.2, off=(sx * 8.5, 2.4, 2.0), rot=(rad(-10), rad(-sx * 22), rad(sx * 18)))
    chest = m.part(body, (0, -11, 1), (rad(18), 0, 0), name='chest')
    for i in range(8):                                                             # 胸椎と棘突起
        y = -1 - i * 3.0
        m.box(chest, BONE if i % 2 == 0 else BONE_DK, -2.2, y - 2.6, 5.0, 4.4, 2.6, 4.0)
        m.box(chest, BONE_DK, -0.7, -0.8, 0, 1.4, 1.6, 3.4, off=(0, y - 1.4, 8.6), rot=(rad(-25), 0, 0))
    # 肋骨: 背の弧と横の弧は胸に固定。前の軟骨と割れた胸骨は左右の扉(cage_l / cage_r)。下の 2 対は前が浮く
    RIB = ((-3.0, 12.0), (-6.1, 14.0), (-9.2, 15.5), (-12.3, 16.0), (-15.4, 15.5), (-18.5, 14.0), (-21.6, 11.5))
    cages = {}
    for sx, s in ((1, 'l'), (-1, 'r')):
        cages[sx] = m.part(chest, (sx * 9.0, -12.0, -6.5), name='cage_' + s)
    for i, (y0, hw) in enumerate(RIB):
        for sx in (1, -1):
            m.box(chest, BONE, 0 if sx > 0 else -(hw - 3.5), y0, 5.4, hw - 3.5, 1.8, 1.8, off=(sx * 2.2 if sx > 0 else -2.2, 0, 0))   # 背の弧
            sd = m.part(chest, (sx * (hw - 0.8), y0, 6.2), (rad(22), rad(sx * 6), 0))
            m.box(sd, BONE, -0.9, 0, -12.0, 1.8, 1.8, 12.0)                         # 横の弧(前下がり)
            m.box(sd, BONE_DK, -0.95, -0.05, -6.0, 1.9, 0.6, 2.0)                    # 焼けた節
            if i >= 2:
                cg = cages[sx]
                fy = y0 + 4.5 - (-12.0)
                fx0, fx1 = 1.6, hw - 1.4
                bx = m.part(cg, (sx * fx0 - sx * 9.0, fy, -1.4), (0, rad(-sx * 10), 0))
                m.box(bx, BONE_DK, 0 if sx > 0 else -(fx1 - fx0), 0, -0.7, fx1 - fx0, 1.2, 1.4, rot=(0, 0, rad(sx * 8)))   # 前の軟骨(煤けて暗い)
        if i == 3:
            dec.append((EMBER2, chest, -hw + 0.5, y0 + 0.4, 5.3, 2 * hw - 1, 0.2, 0.2))
    for sx in (1, -1):                                                             # 割れた胸骨(左右の扉に半分ずつ。割れ目が光る)
        cg = cages[sx]
        m.box(cg, BONE_DK, (0.2 if sx > 0 else -2.2) - sx * 9.0, -10.5 + 12.0 - 12.0, -2.6, 2.0, 11.5, 1.8)
        for j in range(4):
            m.box(cg, BONE_DK, (0.1 if sx > 0 else -0.7) - sx * 9.0, -9.5 + j * 2.6, -2.7, 0.6, 1.0, 1.0)   # 割れ目の歯形
        dec.append((EMBER, cg, (0.15 if sx > 0 else -0.35) - sx * 9.0, -10.4, -2.75, 0.2, 11.3, 0.2))
    # 願いの炉(core): 光の塊と、中で燃える願いの影(硬貨・頁・灯籠・赤い糸)
    core = m.part(chest, (0, -12.5, -0.5), name='core')
    m.box(core, EMBER2, -7.0, -7.0, -5.0, 14.0, 14.0, 10.0)
    m.box(core, EMBER, -5.0, -5.4, -5.3, 10.0, 10.8, 0.4)
    m.box(core, LIGHT, -2.6, -3.0, -5.6, 5.2, 6.0, 0.4)
    for (x, y, w, h, mat) in ((-4.6, -4.2, 1.4, 1.4, GOLD), (-3.0, 2.6, 1.6, 1.6, GOLD_DK), (3.4, -1.0, 1.4, 1.4, GOLD), (2.0, 3.6, 1.2, 1.2, GOLD),
                              (-1.2, -6.0, 2.6, 3.2, PAPER), (3.8, -5.6, 2.0, 2.6, PAPER)):
        m.box(core, mat, x, y, -6.1, w, h, 0.5)
    m.box(core, IRON, -5.6, 0.0, -6.3, 2.6, 0.4, 2.0)                               # 灯籠の影(枠)
    m.box(core, IRON, -5.6, -2.8, -6.3, 0.4, 2.8, 0.4)
    m.box(core, IRON, -3.4, -2.8, -6.3, 0.4, 2.8, 0.4)
    for j, (x, y, yaw, L) in enumerate(((-6.0, -1.0, 30, 10.0), (-2.0, 5.0, -50, 9.0), (2.0, -4.6, 70, 11.0))):   # 赤い糸(願いの縁)
        t_ = m.part(core, (x, y, -5.8), (0, 0, rad(yaw)))
        m.box(t_, THREAD, 0, -0.15, -0.15, L, 0.3, 0.3)
    for i, (x, h) in enumerate(((-4.0, 6.0), (-1.0, 9.0), (2.5, 7.0), (5.0, 4.5))):   # 炉から立つ炎の舌(肋の隙間から上へ)
        fl = m.part(core, (x, -7.0, -1.0), (rad(-6), 0, rad((i - 1.5) * 8)), name='core_flame_%d' % i)
        m.box(fl, EMBER2, -1.2, -h * 0.55, -1.2, 2.4, h * 0.55, 2.4)
        f2 = m.part(fl, (0, -h * 0.55, 0), (rad(6), 0, rad((1.5 - i) * 6)), name='core_flame2_%d' % i)
        m.box(f2, EMBER, -0.7, -h * 0.45, -0.7, 1.4, h * 0.45, 1.4)
    # 鎖骨と肩甲骨
    for sx in (1, -1):
        m.box(chest, BONE, -8.4, -1.0, -1.0, 16.8, 2.0, 2.0, off=(sx * 9.4, -23.0, -4.6), rot=(0, rad(sx * 18), rad(-sx * 8)))
        m.box(chest, BONE_DK, -4.6, 0, -0.8, 9.2, 11.0, 1.6, off=(sx * 9.0, -23.0, 8.6), rot=(rad(-6), 0, rad(sx * 12)))
    # 肋から垂れる燃える鎖(引き寄せの鎖)
    prev = chest
    pos = (3.0, -3.0, -8.0)
    for i in range(7):
        ln = m.part(prev, pos, (rad(6), rad(90 if i % 2 else 0), 0), name='rchain_%d' % i)
        m.box(ln, IRON, -1.0, 0, -0.35, 0.7, 3.2, 0.7)
        m.box(ln, IRON, 0.3, 0, -0.35, 0.7, 3.2, 0.7)
        m.box(ln, IRON, -1.0, -0.3, -0.35, 2.0, 0.6, 0.7)
        m.box(ln, IRON, -1.0, 2.9, -0.35, 2.0, 0.6, 0.7)
        if i % 2 == 0: dec.append((IRON_HOT, ln, -1.05, 0.4, -0.4, 0.2, 2.2, 0.8))
        prev, pos = ln, (0, 2.9, 0)
    m.box(prev, IRON, -1.4, 3.0, -1.4, 2.8, 2.8, 2.8)                              # 鎖の先の錘(溶けた錠)
    dec.append((IRON_HOT, prev, -1.45, 4.2, -1.45, 2.9, 0.3, 2.9))
    # ---- 首と頭
    neck = m.part(chest, (0, -24.5, 3.0), (rad(24), 0, 0), name='neck')
    for i in range(3):
        y = -i * 2.6
        m.box(neck, BONE if i % 2 == 0 else BONE_DK, -2.0, y - 2.4, -2.0, 4.0, 2.4, 4.0)
        m.box(neck, BONE_DK, -3.6, y - 1.8, -0.6, 7.2, 1.0, 1.8)
    head = m.part(neck, (0, -7.4, -1.0), (rad(-34), 0, 0), name='head')
    m.box(head, BONE, -7.6, -16.0, -8.6, 15.2, 10.4, 16.2)                         # 頭蓋
    m.box(head, BONE, -7.0, -15.4, 8.0, 14.0, 9.0, 2.2)                            # 後頭
    m.box(head, BONE, -8.6, -9.8, -10.0, 17.2, 2.2, 2.4)                           # 眉弓
    m.box(head, BONE_DK, -6.6, -7.8, -9.6, 13.2, 6.0, 7.0)                         # 顔と上顎
    for sx in (1, -1):
        m.box(head, BONE, 0 if sx > 0 else -2.4, -6.4, -8.6, 2.4, 2.6, 8.0, off=(sx * 6.0, 0, 0))   # 頬骨
        m.box(head, BONE_DK, 0 if sx > 0 else -1.4, -8.0, -1.0, 1.4, 6.0, 5.0, off=(sx * 6.8, 0, 0))   # こめかみの窪み
    m.box(head, BONE, -5.2, -1.9, -9.4, 10.4, 1.6, 4.6)                            # 上の歯の並び
    for j, x in enumerate((-4.6, -2.8, -1.0, 0.8, 2.6, 4.2)):
        L = 2.2 if j in (0, 5) else 1.2
        m.box(head, BONE, x, -0.3, -9.2, 1.0 if j in (0, 5) else 1.4, L, 1.2)      # 歯(端の 2 本は長い牙)
    dec += [(SOOT, head, -5.6, -8.0, -9.7, 4.4, 4.0, 0.2), (SOOT, head, 1.2, -8.0, -9.7, 4.4, 4.0, 0.2),    # 深い眼窩
            (SOOT, head, -1.0, -4.0, -9.7, 2.0, 2.1, 0.2),                                                    # 鼻の穴
            (SOOT, head, -5.2, -0.4, -9.5, 10.4, 0.2, 0.3)]
    for x in (-3.8, -2.0, -0.2, 1.6, 3.4): dec.append((SOOT, head, x, -1.9, -9.5, 0.2, 1.6, 0.2))
    for (x, y, z, w, h, d) in ((-2.0, -17.1, -6.0, 0.2, 0.2, 9.0), (-2.0, -17.1, -6.0, 5.0, 0.2, 0.2), (3.0, -17.1, -6.0, 0.2, 0.2, 5.0),
                               (-8.1, -14.0, -3.0, 0.2, 5.0, 0.2), (-8.1, -12.0, -3.0, 0.2, 0.2, 6.0), (8.0, -15.0, 2.0, 0.2, 4.0, 0.2)):
        dec.append((EMBER2, head, x, y, z, w, h, d))                                # 頭蓋のひびから漏れる火
    for sx, s in ((1, 'l'), (-1, 'r')):                                             # 眼窩の奥の火と、上へ流れる火の尾
        e = m.part(head, (sx * 3.4, -6.0, -9.5), name='eye_' + s)
        m.box(e, EYE, -1.1, -1.1, -0.3, 2.2, 2.2, 0.5)
        tl = m.part(e, (sx * 1.4, -1.2, 0.2), (rad(-50), 0, rad(-sx * 18)), name='eye_trail_' + s)   # 眼窩の外の隅から後ろへ流れる火
        m.box(tl, EMBER2, -0.4, -5.0, -0.4, 0.8, 5.0, 0.8)
        tl2 = m.part(tl, (0, -5.0, 0), (rad(-10), 0, rad(-sx * 10)), name='eye_trail2_' + s)
        m.box(tl2, EMBER2, -0.25, -3.5, -0.25, 0.5, 3.5, 0.5)
    # 頭蓋に溶けた王冠: 輪・尖り(溶けて曲がる)・宝石・額と眼窩へ垂れた金
    crown = m.part(head, (0, -12.4, 0.4), name='crown')
    m.box(crown, GOLD, -8.5, -3.0, -9.5, 17.0, 3.0, 1.0)
    m.box(crown, GOLD, -8.5, -3.0, 8.5, 17.0, 3.0, 1.0)
    m.box(crown, GOLD, -9.5, -3.0, -9.5, 1.0, 3.0, 19.0)
    m.box(crown, GOLD, 8.5, -3.0, -9.5, 1.0, 3.0, 19.0)
    m.box(crown, GOLD_DK, -8.6, -0.4, -9.6, 17.2, 0.6, 1.1)
    for j, (x, z, h, lean) in enumerate(((-6.5, -9.5, 5.0, -14), (-2.5, -9.5, 7.0, 6), (2.5, -9.5, 6.0, 34), (6.5, -9.5, 4.0, -10),
                                         (-9.5, -2.0, 5.0, 0), (9.5, 1.0, 3.0, 40), (-3.0, 9.0, 4.0, 0), (3.0, 9.0, 5.0, -20))):
        sp = m.part(crown, (x, -3.0, z), (rad(-6 if z < 0 else 6), 0, rad(lean)))
        m.box(sp, GOLD, -0.8, -h, -0.5, 1.6, h, 1.0)
        m.box(sp, GOLD_DK, -0.5, -h - 1.0, -0.4, 1.0, 1.0, 0.8)
        if j < 4: dec.append((GEM, sp, -0.5, -h * 0.5 - 0.5, -0.55, 1.0, 1.0, 0.1))
    for (x, y0, L) in ((1.8, 0.0, 7.5), (3.0, 0.0, 4.0), (-6.0, 0.0, 3.0), (-1.0, 0.0, 2.0), (7.0, 0.0, 5.0)):
        m.box(crown, GOLD, x, y0, -9.9, 0.9, L, 0.6)                                # 額へ垂れた金(一本は右の眼窩の上を流れる)
        m.box(crown, GOLD_DK, x - 0.2, y0 + L - 0.6, -10.0, 1.3, 0.9, 0.8)
    m.box(crown, GOLD, -9.9, 0.0, -6.0, 0.6, 6.0, 0.9)
    jaw = m.part(head, (0, -2.0, -1.0), (rad(14), 0, 0), name='jaw')
    m.box(jaw, BONE_DK, -5.6, 0.8, -8.6, 11.2, 2.6, 4.4)                           # 下顎の前
    m.box(jaw, BONE, -5.0, -0.5, -8.2, 10.0, 1.3, 3.6)                             # 下の歯
    for x in (-4.6, 3.6):
        m.box(jaw, BONE, x, -2.0, -8.0, 1.0, 1.6, 1.0)                              # 下の牙
    for sx in (1, -1):
        m.box(jaw, BONE_DK, 0 if sx > 0 else -1.6, -5.0, -4.4, 1.6, 8.4, 4.4, off=(sx * 5.4, 0, 0))   # 下顎の枝
    for x in (-3.4, -1.6, 0.2, 2.0, 3.8): dec.append((SOOT, jaw, x, -0.5, -8.3, 0.2, 1.3, 0.2))
    # ---- 腕(灰の山に手を突いて身を起こす姿を休めにする)。前腕に燃える鎖が巻き付き、手首に溶けた枷
    for sx, s in ((1, 'l'), (-1, 'r')):
        arm = m.part(chest, (sx * 17.5, -21.5, 1.0), (rad(-42), rad(-sx * 14), rad(-sx * 18)), name='arm_' + s)
        m.box(arm, BONE_DK, -3.6, -3.4, -3.6, 7.2, 6.8, 7.2)                        # 肩の球
        m.box(arm, BONE, -2.0, 2.4, -2.0, 4.0, 16.0, 4.0)                           # 上腕骨
        m.box(arm, BONE_DK, -3.2, 18.0, -2.8, 6.4, 3.6, 5.6)                        # 肘
        dec += [(EMBER2, arm, -0.2, 5.0, -2.05, 0.4, 8.0, 0.1), (SOOT, arm, -2.0, 14.0, -2.05, 4.0, 4.0, 0.1)]
        fa = m.part(arm, (0, 20.0, 0), (rad(-42), 0, 0), name='forearm_' + s)
        m.box(fa, BONE, -2.8, 0.0, -1.6, 2.2, 18.0, 2.2)                            # 橈骨
        m.box(fa, BONE_DK, 0.6, -1.0, -1.0, 2.0, 19.0, 2.0)                         # 尺骨
        m.box(fa, BONE_DK, -1.4, -2.4, 0.6, 2.8, 3.0, 2.4)                          # 肘頭
        m.box(fa, BONE_DK, -3.2, 17.4, -2.4, 6.4, 3.0, 4.8)                         # 手根
        m.box(fa, IRON, -3.9, 14.6, -3.0, 7.8, 2.8, 6.0)                            # 溶けた枷
        dec += [(IRON_HOT, fa, -3.95, 16.9, -3.05, 7.9, 0.3, 6.1), (EMBER, fa, -0.2, 3.0, -1.65, 0.2, 9.0, 0.1)]
        for j, y in enumerate((3.0, 7.5, 12.0)):                                    # 巻き付いた鎖(斜めの帯)
            m.box(fa, IRON, -3.4, -0.6, -2.4, 6.8, 1.2, 4.8, off=(0, y, 0), rot=(0, 0, rad(sx * (18 if j % 2 else -18))))
            dec.append((IRON_HOT, fa, -0.4, y - 0.2, -2.45, 0.8, 0.4, 0.1))
        prev, pos = fa, (sx * 1.0, 17.0, 3.0)
        for i in range(5):                                                          # 枷から垂れる鎖
            ln = m.part(prev, pos, (rad(10), rad(90 if i % 2 else 0), 0), name='chain_%s%d' % (s, i))
            m.box(ln, IRON, -0.8, 0, -0.3, 0.6, 2.6, 0.6)
            m.box(ln, IRON, 0.2, 0, -0.3, 0.6, 2.6, 0.6)
            m.box(ln, IRON, -0.8, -0.2, -0.3, 1.6, 0.5, 0.6)
            if i % 2: dec.append((IRON_HOT, ln, -0.85, 0.4, -0.35, 0.2, 1.6, 0.7))
            prev, pos = ln, (0, 2.4, 0)
        hand = m.part(fa, (0, 19.6, -0.2), (rad(70), 0, 0), name='hand_' + s)
        m.box(hand, BONE_DK, -3.8, 0.0, -1.6, 7.6, 5.4, 3.2)                        # 掌の骨
        for i, x in enumerate((-2.85, -0.95, 0.95, 2.85)):
            L1 = (6.0, 7.2, 7.0, 5.6)[i]
            f1 = m.part(hand, (x, 5.2, 0), (rad(-14), 0, rad(sx * (i - 1.5) * -5)), name='f%s%da' % (s, i))
            m.box(f1, BONE, -0.8, 0, -0.8, 1.6, L1, 1.6)
            m.box(f1, BONE_DK, -0.95, L1 - 0.6, -0.95, 1.9, 1.2, 1.9)
            f2 = m.part(f1, (0, L1, 0), (rad(-26), 0, 0), name='f%s%db' % (s, i))
            m.box(f2, BONE, -0.7, 0, -0.7, 1.4, L1 * 0.7, 1.4)
            f3 = m.part(f2, (0, L1 * 0.7, 0), (rad(-30), 0, 0), name='f%s%dc' % (s, i))
            m.box(f3, BONE, -0.6, 0, -0.6, 1.2, L1 * 0.45, 1.2)
            m.box(f3, CART, -0.45, L1 * 0.45, -0.75, 0.9, 1.6, 0.9)                 # 黒い爪
        th = m.part(hand, (-sx * 3.8, 3.0, -0.6), (rad(-20), 0, rad(sx * 40)), name='thumb_' + s)
        m.box(th, BONE, -0.8, 0, -0.8, 1.6, 5.0, 1.6)
        t2 = m.part(th, (0, 5.0, 0), (rad(-30), 0, 0))
        m.box(t2, BONE, -0.7, 0, -0.7, 1.4, 3.6, 1.4)
        m.box(t2, CART, -0.45, 3.6, -0.75, 0.9, 1.4, 0.9)
    return m, mats, 40.0, dec


def _ash_king_base_pose():
    return Pose()


def sunken_ash_king_anims():
    """灰に沈む王の動き。待機: 灰に手を突いたまま、ゆっくり胸で息をし(炉の明滅)、頭がわずかに傾いて辺りを見回し、顎が時々鳴る。
    鎖と炎の舌は揺れ、民の手は時々握る。沈んだ待機(第二形態の後): 沈む骨(sink)を下げて、胸まで灰に沈んだ姿。技は下の各関数。"""
    mob = 'sunken_ash_king'

    def life(t, k=1.0):
        p = P(chest=(1.5 * S(t, 4.0), 0, 0), core_s=((1 + 0.04 * S(t, 4.0)),) * 3, head=(2 * S(t, 7.0, ph=0.2), 8 * S(t, 9.0), 3 * S(t, 11.0)),
              jaw=(4 * max(0.0, S(t, 0.35)) * (1 if (t % 4.0) < 0.7 else 0), 0, 0),
              eye_trail_l=(6 * S(t, 0.7), 0, 6 * S(t, 0.9)), eye_trail_r=(6 * S(t, 0.8, ph=0.4), 0, -6 * S(t, 1.0)),
              eye_trail2_l=(0, 0, 12 * S(t, 0.5)), eye_trail2_r=(0, 0, -12 * S(t, 0.55)))
        for i in range(4):
            p = mix(p, P(**{'core_flame_%d' % i: (4 * S(t, 0.6 + 0.1 * i, ph=i * 0.25), 0, 8 * S(t, 0.5 + 0.07 * i)),
                            'core_flame2_%d' % i: (0, 0, 14 * S(t, 0.4 + 0.05 * i, ph=0.3))}), k)
        for i in range(7): p = mix(p, P(**{'rchain_%d' % i: (5 * S(t, 2.2, ph=i * 0.1), 0, 3 * S(t, 3.1, ph=i * 0.12))}), k)
        for s in ('l', 'r'):
            for i in range(5): p = mix(p, P(**{'chain_%s%d' % (s, i): (6 * S(t, 1.8, ph=i * 0.12), 0, 4 * S(t, 2.6))}), k)
            for i in range(4):
                tw = 6 * max(0.0, S(t, 3.0, ph=0.2 * i + (0.5 if s == 'r' else 0)))
                p = mix(p, P(**{'f%s%da' % (s, i): (-tw, 0, 0), 'f%s%db' % (s, i): (-tw, 0, 0)}), 1.0)
        for i in range(6):
            cl = max(0.0, S(t, 5.0, ph=i * 0.17)) * 20
            p = mix(p, P(**{'grasp_%d' % i: (cl * 0.3, 0, 0)}), 1.0)
        return p

    a = {}
    a['idle'] = sample(12.0, lambda t: life(t))
    a['walk'] = a['idle']
    SINK = 11.0
    a['idle_sunk'] = sample(12.0, lambda t: mix(life(t), P(sink_p=(0, -SINK, 0), chest=(14, 0, 0), arm_l=(-18, 0, 12), arm_r=(-18, 0, -12),
                                                         forearm_l=(30, 0, 0), forearm_r=(30, 0, 0), head=(-12, 0, 0)), 1.0))
    rest = pose_at(a['idle'], 0.0)

    def lerp(p0, p1, k):
        return mix(mix(Pose(), p0, 1 - k), p1, k)

    def seq(keys, tick):
        """keys = [(tick, 差分の姿), ...](tick の順)。間は滑らかにつなぐ。"""
        if tick <= keys[0][0]: return keys[0][1]
        for (t0, p0), (t1, p1) in zip(keys, keys[1:]):
            if tick <= t1: return lerp(p0, p1, sm((tick - t0) / max(1e-6, t1 - t0)))
        return keys[-1][1]

    def make(mv, keys, extra=None):
        def fn(t):
            p = mix(rest, seq(keys, t * 20.0), 1.0)
            if extra: p = mix(p, extra(t, t * 20.0), 1.0)
            return p
        a[mv] = sample(length(mob, mv), fn, loop=False)

    def tremble(amp, t0, t1, bones=('chest', 'head', 'arm_l', 'arm_r')):
        def f(t, tk):
            if not (t0 <= tk <= t1): return Pose()
            g = amp * min(1.0, (tk - t0) / 6.0) * min(1.0, (t1 - tk) / 4.0)
            return P(**{b: (g * S(t, 0.09, ph=i * 0.3), g * 0.6 * S(t, 0.11, ph=i * 0.2), g * 0.5 * S(t, 0.13)) for i, b in enumerate(bones)})
        return f

    def both(f, g):
        return lambda t, tk: mix(f(t, tk), g(t, tk), 1.0)

    Z = Pose()
    OPEN_L = P(**{'fl%d%s' % (i, j): (22, 0, (i - 1.5) * 6 if j == 'a' else 0) for i in range(4) for j in 'abc'}, thumb_l=(0, 0, 25))
    OPEN_R = P(**{'fr%d%s' % (i, j): (22, 0, -(i - 1.5) * 6 if j == 'a' else 0) for i in range(4) for j in 'abc'}, thumb_r=(0, 0, -25))
    FIST_L = P(**{'fl%d%s' % (i, j): (-38, 0, 0) for i in range(4) for j in 'abc'}, thumb_l=(-30, 0, -20))
    FIST_R = P(**{'fr%d%s' % (i, j): (-38, 0, 0) for i in range(4) for j in 'abc'}, thumb_r=(-30, 0, 20))
    CAGE_OPEN = P(cage_l=(0, -72, 0), cage_r=(0, 72, 0), core_s=(1.25, 1.25, 1.25))

    # 両腕の薙ぎ払い: 腰をひねって両腕を後ろへ引き絞り(睨む)、一気に前で交差させ、振り抜いた勢いで体が流れてから戻る
    make('sweep', [(0, Z),
                   (10, P(chest=(-6, -10, 0), body=(0, -12, 0), arm_l=(-30, 0, -40), arm_r=(-30, 0, 40), head=(-6, 8, 0))),
                   (22, mix(P(chest=(-14, -16, 0), body=(0, -18, 0), arm_l=(-46, 20, -72), arm_r=(-46, -20, 72), forearm_l=(26, 0, 0), forearm_r=(26, 0, 0),
                              head=(10, 10, 0), jaw=(14, 0, 0)), mix(OPEN_L, OPEN_R, 1.0), 1.0)),
                   (24, P(chest=(-15, -17, 0), body=(0, -19, 0), arm_l=(-48, 22, -76), arm_r=(-48, -22, 76), forearm_l=(28, 0, 0), forearm_r=(28, 0, 0), head=(12, 10, 0), jaw=(16, 0, 0))),
                   (28, P(chest=(20, 14, 0), body=(0, 14, 0), arm_l=(4, 56, 42), arm_r=(4, -56, -42), forearm_l=(-12, 0, 0), forearm_r=(-12, 0, 0), head=(14, -6, 0), jaw=(28, 0, 0))),
                   (34, P(chest=(24, 26, 0), body=(0, 22, 0), arm_l=(10, 66, 52), arm_r=(10, -48, -36), forearm_l=(-16, 0, 0), forearm_r=(-8, 0, 0), head=(16, -14, 0), jaw=(20, 0, 0))),
                   (44, P(chest=(18, 16, 0), body=(0, 14, 0), arm_l=(6, 50, 40), arm_r=(6, -40, -30), head=(10, -8, 0), jaw=(8, 0, 0))),
                   (58, Z)])
    # 片腕の叩きつけ(左): 腕を天へ振り上げて指を開き、胸ごと落として手のひらで地を叩く。跳ね返り、指が灰を掻いて戻る
    make('slam', [(0, Z),
                  (8, P(chest=(-6, -8, 4), arm_l=(-80, 0, -8), forearm_l=(30, 0, 0), head=(-6, 8, 0))),
                  (18, mix(P(chest=(-16, -18, 10), body=(0, -10, 0), arm_l=(-168, 0, -12), forearm_l=(42, 0, 0), hand_l=(-36, 0, 0), head=(-14, 18, 0), jaw=(22, 0, 0)), OPEN_L, 1.0)),
                  (20, mix(P(chest=(-17, -19, 10), body=(0, -10, 0), arm_l=(-172, 0, -12), forearm_l=(44, 0, 0), hand_l=(-38, 0, 0), head=(-15, 18, 0), jaw=(24, 0, 0)), OPEN_L, 1.0)),
                  (23, mix(P(chest=(26, 12, -6), body=(0, 8, 0), arm_l=(14, 0, 6), forearm_l=(-8, 0, 0), hand_l=(-6, 0, 0), head=(20, -4, 0), jaw=(10, 0, 0)), OPEN_L, 1.0)),
                  (27, mix(P(chest=(18, 8, -4), body=(0, 6, 0), arm_l=(6, 0, 4), forearm_l=(-4, 0, 0), head=(12, -2, 0), jaw=(16, 0, 0)), OPEN_L, 1.0)),
                  (40, mix(P(chest=(16, 6, -4), body=(0, 4, 0), arm_l=(8, 0, 4), forearm_l=(-4, 0, 0), head=(10, 0, 0), jaw=(6, 0, 0)), FIST_L, 1.0)),
                  (56, Z)], extra=tremble(1.5, 23, 34, ('chest', 'head')))
    # 連続の叩きつけ(第二形態から): 左・右・左と相手を追って叩き、最後に両の拳を振り上げて叩き落とす
    W_P, A_P = MOVES[mob]['pound'][0], MOVES[mob]['pound'][1]
    hits = [W_P + 1 + k for k in POUND_AT]

    def up(side, extra_=0):
        arm, fa, op = ('arm_l', 'forearm_l', OPEN_L) if side == 'l' else ('arm_r', 'forearm_r', OPEN_R)
        sg = 1 if side == 'l' else -1
        return mix(P(chest=(-12, -14 * sg, 6 * sg), **{arm: (-160 - extra_, 0, -10 * sg), fa: (40, 0, 0)}, head=(-10, 14 * sg, 0), jaw=(20, 0, 0)), op, 1.0)

    def down(side):
        arm, fa = ('arm_l', 'forearm_l') if side == 'l' else ('arm_r', 'forearm_r')
        sg = 1 if side == 'l' else -1
        return P(chest=(24, 12 * sg, -6 * sg), **{arm: (14, 0, 6 * sg), fa: (-8, 0, 0)}, head=(18, -4 * sg, 0), jaw=(12, 0, 0))

    both_up = mix(mix(P(chest=(-22, 0, 0), arm_l=(-175, 0, 10), arm_r=(-175, 0, -10), forearm_l=(30, 0, 0), forearm_r=(30, 0, 0), head=(-26, 0, 0), jaw=(36, 0, 0),
                        body_p=(0, 3, 0)), FIST_L, 1.0), FIST_R, 1.0)
    both_down = mix(mix(P(chest=(32, 0, 0), arm_l=(20, 0, -6), arm_r=(20, 0, 6), forearm_l=(-10, 0, 0), forearm_r=(-10, 0, 0), head=(26, 0, 0), jaw=(18, 0, 0),
                          body_p=(0, -1, 0)), FIST_L, 1.0), FIST_R, 1.0)
    make('pound', [(0, Z), (hits[0] - 8, up('l')), (hits[0], down('l')), (hits[1] - 7, up('r')), (hits[1], down('r')),
                   (hits[2] - 7, up('l', 6)), (hits[2], down('l')), (hits[3] - 9, both_up), (hits[3], both_down), (hits[3] + 10, both_down),
                   (length(mob, 'pound') * 20, Z)], extra=tremble(2.0, hits[3], hits[3] + 10, ('chest', 'head', 'neck')))
    # 床崩し(第二形態から): 両の拳を組んで高く掲げ、灰の山へ振り下ろす。床が割れて落ちる
    W_Q = MOVES[mob]['quake'][0]
    make('quake', [(0, Z), (12, P(chest=(-10, 0, 0), arm_l=(-120, -30, 30), arm_r=(-120, 30, -30), head=(-14, 0, 0))),
                   (W_Q - 2, mix(mix(P(chest=(-26, 0, 0), arm_l=(-178, -34, 34), arm_r=(-178, 34, -34), forearm_l=(20, 0, 0), forearm_r=(20, 0, 0), head=(-30, 0, 0),
                                      jaw=(40, 0, 0), body_p=(0, 4, 0)), FIST_L, 1.0), FIST_R, 1.0)),
                   (W_Q + 3, mix(mix(P(chest=(36, 0, 0), arm_l=(30, -20, 20), arm_r=(30, 20, -20), forearm_l=(-6, 0, 0), forearm_r=(-6, 0, 0), head=(30, 0, 0), jaw=(10, 0, 0),
                                      body_p=(0, -2, 0)), FIST_L, 1.0), FIST_R, 1.0)),
                   (W_Q + 20, mix(mix(P(chest=(30, 0, 0), arm_l=(26, -16, 16), arm_r=(26, 16, -16), head=(22, 0, 0), jaw=(26, 0, 0)), FIST_L, 1.0), FIST_R, 1.0)),
                   (length(mob, 'quake') * 20, Z)], extra=tremble(2.4, W_Q + 3, W_Q + 18, ('chest', 'head', 'neck', 'arm_l', 'arm_r')))
    # 掴み上げ(右): 指を開いて前へ伸ばし、握り潰すように閉じ、顔の前まで持ち上げて覗き込む(顎を開く)、最後に叩き落とす
    w_g, a_g, r_g = MOVES[mob]['grab']
    T0 = w_g + a_g
    reach = mix(P(chest=(16, 16, 0), body=(0, -6, 0), arm_r=(-14, -12, -12), forearm_r=(-22, 0, 0), hand_r=(-32, 0, 0), head=(18, -12, 0), jaw=(12, 0, 0)), OPEN_R, 1.0)
    caught = mix(P(chest=(14, 14, 0), body=(0, -6, 0), arm_r=(-14, -12, -12), forearm_r=(-22, 0, 0), hand_r=(-20, 0, 0), head=(16, -10, 0), jaw=(6, 0, 0)), FIST_R, 1.0)
    lift = mix(P(chest=(-10, -14, 0), arm_r=(-118, 0, -26), forearm_r=(-34, 0, 0), hand_r=(24, 0, 0), head=(-18, -26, -8), jaw=(10, 0, 0)), FIST_R, 1.0)
    gaze = mix(P(chest=(-6, -18, 0), arm_r=(-112, 0, -30), forearm_r=(-40, 0, 0), hand_r=(28, 0, 0), head=(-12, -30, -12), jaw=(42, 0, 0)), FIST_R, 1.0)
    smash = mix(P(chest=(28, 6, 0), arm_r=(18, 0, 2), forearm_r=(-10, 0, 0), hand_r=(-4, 0, 0), head=(20, 0, 0), jaw=(18, 0, 0)), FIST_R, 1.0)
    END = length(mob, 'grab') * 20
    make('grab', [(0, Z), (w_g, reach), (w_g + 3, caught), (T0 + 10, lift), (T0 + 26, gaze), (T0 + 40, gaze), (T0 + 46, mix(gaze, P(arm_r=(-20, 0, 0)), 1.0)),
                  (T0 + 50, smash), (T0 + 58, smash), (END, Z)],
         extra=lambda t, tk: P(**{'fr%d%s' % (i, j): (3 * S(t, 0.12), 0, 0) for i in range(4) for j in 'ab'}) if T0 + 10 < tk < T0 + 46 else Pose())
    # 胸の炉の光: 肋の扉が軋んで少し開き → 開き切って炉が膨らむ(体を反らし、顎を外す)。撃つ間は胸が脈打ち、終わりに扉が叩き閉まる
    w_b, a_b, r_b = MOVES[mob]['beam']
    make('beam', [(0, Z), (8, P(cage_l=(0, -8, 0), cage_r=(0, 8, 0), chest=(-4, 0, 0))), (12, P(cage_l=(0, -4, 0), cage_r=(0, 4, 0), chest=(-2, 0, 0))),
                  (20, mix(P(chest=(-10, 0, 0), head=(-14, 0, 0), jaw=(20, 0, 0), arm_l=(-10, 0, -20), arm_r=(-10, 0, 20)), P(cage_l=(0, -40, 0), cage_r=(0, 40, 0)), 1.0)),
                  (w_b - 2, mix(P(chest=(-18, 0, 0), head=(-26, 0, 0), jaw=(38, 0, 0), arm_l=(-16, 0, -34), arm_r=(-16, 0, 34), forearm_l=(24, 0, 0), forearm_r=(24, 0, 0)), CAGE_OPEN, 1.0)),
                  (w_b + 2, mix(P(chest=(-8, 0, 0), head=(-6, 0, 0), jaw=(44, 0, 0), arm_l=(-10, 0, -30), arm_r=(-10, 0, 30), forearm_l=(20, 0, 0), forearm_r=(20, 0, 0)),
                                mix(CAGE_OPEN, P(core_s=(1.12, 1.12, 1.12)), 1.0), 1.0)),
                  (w_b + a_b, mix(P(chest=(-8, 0, 0), head=(-6, 0, 0), jaw=(44, 0, 0), arm_l=(-10, 0, -30), arm_r=(-10, 0, 30), forearm_l=(20, 0, 0), forearm_r=(20, 0, 0)),
                                  mix(CAGE_OPEN, P(core_s=(1.12, 1.12, 1.12)), 1.0), 1.0)),
                  (w_b + a_b + 5, P(cage_l=(0, 8, 0), cage_r=(0, -8, 0), chest=(14, 0, 0), head=(12, 0, 0), jaw=(6, 0, 0))),
                  (w_b + a_b + 9, P(cage_l=(0, -3, 0), cage_r=(0, 3, 0), chest=(8, 0, 0), head=(8, 0, 0))),
                  (length(mob, 'beam') * 20, Z)],
         extra=lambda t, tk: P(core_s=((1 + 0.07 * S(t, 0.15)),) * 3, chest=(1.5 * S(t, 0.1), 0, 0)) if w_b <= tk <= w_b + a_b else Pose())
    # 硬貨の雨: 胸を膨らませて溜め、両腕を天へ振り上げて炉の願いを噴き上げる。降る間は腕を掲げたまま震える
    w_c, a_c, r_c = MOVES[mob]['coins']
    arms_up = mix(mix(P(chest=(-24, 0, 0), arm_l=(-152, 0, -24), arm_r=(-152, 0, 24), forearm_l=(-14, 0, 0), forearm_r=(-14, 0, 0), head=(-40, 0, 0), jaw=(36, 0, 0),
                        cage_l=(0, -30, 0), cage_r=(0, 30, 0), core_s=(1.15, 1.15, 1.15)), OPEN_L, 1.0), OPEN_R, 1.0)
    make('coins', [(0, Z), (w_c - 6, P(chest=(12, 0, 0), arm_l=(10, 0, 10), arm_r=(10, 0, -10), head=(14, 0, 0), core_s=(0.9, 0.9, 0.9))),
                   (w_c + 3, arms_up), (w_c + a_c, arms_up), (length(mob, 'coins') * 20, Z)], extra=tremble(1.6, w_c + 3, w_c + a_c))
    # 衛兵を呼ぶ: 両手を灰の山へ突き入れ(指を開く)、掴んだ物を引き抜くように腕を引き上げる。民の手が灰から伸び上がる
    w_s, a_s, r_s = MOVES[mob]['summon']
    dig = mix(mix(P(chest=(24, 0, 0), arm_l=(34, 0, 12), arm_r=(34, 0, -12), forearm_l=(24, 0, 0), forearm_r=(24, 0, 0), hand_l=(34, 0, 0), hand_r=(34, 0, 0), head=(22, 0, 0)),
                  OPEN_L, 1.0), OPEN_R, 1.0)
    pull = mix(mix(P(chest=(-14, 0, 0), arm_l=(-60, 0, -10), arm_r=(-60, 0, 10), forearm_l=(40, 0, 0), forearm_r=(40, 0, 0), head=(-30, 0, 0), jaw=(30, 0, 0)), FIST_L, 1.0), FIST_R, 1.0)
    rise = P(**{'grasp_%d' % i: (-24, 0, 0) for i in range(6)}, **{'grasp_%d_p' % i: (0, 3.5, 0) for i in range(6)})
    make('summon', [(0, Z), (w_s, dig), (w_s + 10, mix(pull, rise, 1.0)), (w_s + a_s, mix(pull, rise, 1.0)), (length(mob, 'summon') * 20, Z)],
         extra=tremble(1.2, w_s - 6, w_s + 2, ('chest', 'arm_l', 'arm_r')))
    # 外へ広がる火柱: 両の手のひらを灰へ押し付け、輪が出るたびに胸を突き下ろす
    w_p, a_p, r_p = MOVES[mob]['pillars']
    press = P(chest=(18, 0, 0), arm_l=(14, 0, 8), arm_r=(14, 0, -8), forearm_l=(-14, 0, 0), forearm_r=(-14, 0, 0), head=(20, 0, 0), jaw=(24, 0, 0), core_s=(1.1, 1.1, 1.1))
    keys = [(0, Z), (w_p - 6, P(chest=(-14, 0, 0), arm_l=(-54, 0, -12), arm_r=(-54, 0, 12), head=(-22, 0, 0), cage_l=(0, -12, 0), cage_r=(0, 12, 0)))]
    for k_ in range(4):
        keys += [(w_p + 1 + k_ * PILLAR_GAP, mix(press, P(chest=(8, 0, 0), head=(6, 0, 0)), 1.0)), (w_p + 4 + k_ * PILLAR_GAP, press)]
    keys += [(w_p + a_p, press), (length(mob, 'pillars') * 20, Z)]
    make('pillars', keys)
    # 肋の鎖: 体を反らして鎖を振りかぶり、前へ叩きつけるように投げ、腕を突っ張って引き戻す
    w_h, a_h, r_h = MOVES[mob]['chain']
    back = P(chest=(-20, 0, 0), head=(-12, 0, 0), **{'rchain_%d' % i: (50 if i == 0 else 14, 0, 0) for i in range(7)})
    out = P(chest=(22, 0, 0), head=(16, 0, 0), jaw=(20, 0, 0), **{'rchain_%d' % i: (-100 if i == 0 else -4, 0, 0) for i in range(7)},
            **{'rchain_%d_s' % i: (1.0, 2.4, 1.0) for i in range(7)})
    brace = P(chest=(-14, 0, 0), head=(-8, 0, 0), arm_l=(10, 0, 14), arm_r=(10, 0, -14), forearm_l=(-20, 0, 0), forearm_r=(-20, 0, 0), jaw=(14, 0, 0),
              **{'rchain_%d' % i: (-40 if i == 0 else 6, 0, 0) for i in range(7)}, **{'rchain_%d_s' % i: (1.0, 1.4, 1.0) for i in range(7)})
    make('chain', [(0, Z), (w_h - 2, back), (w_h + 3, out), (w_h + a_h, out), (w_h + a_h + 8, brace), (w_h + a_h + 16, brace), (length(mob, 'chain') * 20, Z)],
         extra=tremble(1.4, w_h + a_h, w_h + a_h + 16, ('chest', 'arm_l', 'arm_r')))
    # 王冠の閃光: 頭を大きく反らせ(王冠が光を集める)、前へ突き出して光を放つ。眩しさに顔を背けるように頭を振る
    w_f, a_f, r_f = MOVES[mob]['flash']
    make('flash', [(0, Z), (w_f - 4, P(chest=(-16, 0, 0), neck=(-34, 0, 0), head=(-34, 0, 0), jaw=(12, 0, 0), arm_l=(-20, 0, -20), arm_r=(-20, 0, 20))),
                   (w_f + 2, P(chest=(12, 0, 0), neck=(28, 0, 0), head=(24, 0, 0), jaw=(34, 0, 0), crown_s=(1.18, 1.18, 1.18), arm_l=(-10, 0, -40), arm_r=(-10, 0, 40))),
                   (w_f + a_f + 8, P(chest=(8, 0, 0), neck=(16, 0, 0), head=(14, 20, 0), jaw=(20, 0, 0))),
                   (length(mob, 'flash') * 20, Z)], extra=tremble(1.2, w_f - 10, w_f, ('head', 'neck')))
    # 咆哮: 顎が外れるほど開き、両腕を広げ、頭を振る
    roar_p = P(chest=(-18, 0, 0), neck=(-20, 0, 0), head=(-30, 0, 0), jaw=(48, 0, 0), arm_l=(-40, 0, -42), arm_r=(-40, 0, 42), forearm_l=(30, 0, 0), forearm_r=(30, 0, 0),
               cage_l=(0, -16, 0), cage_r=(0, 16, 0))
    make('roar', [(0, Z), (5, roar_p), (34, roar_p), (40, Z)], extra=lambda t, tk: P(head=(2.5 * S(t, 0.08), 3 * S(t, 0.1), 0), jaw=(4 * S(t, 0.07), 0, 0)) if 4 < tk < 34 else Pose())
    # 沈む(第二形態へ): 両腕で灰を掻いてもがきながら、胸まで灰に沈む(終わりの姿が沈んだ待機と同じ)
    SUNK = P(sink_p=(0, -SINK, 0), chest=(14, 0, 0), arm_l=(-18, 0, 12), arm_r=(-18, 0, -12), forearm_l=(30, 0, 0), forearm_r=(30, 0, 0), head=(-12, 0, 0))
    make('sink', [(0, Z), (6, P(chest=(-20, 0, 0), head=(-34, 0, 0), jaw=(46, 0, 0), arm_l=(-70, 0, -40), arm_r=(-70, 0, 40))),
                  (16, P(sink_p=(0, -4, 0), chest=(10, 0, 0), head=(-20, 0, 0), jaw=(40, 0, 0), arm_l=(20, 0, -10), arm_r=(-80, 0, 30), forearm_r=(40, 0, 0))),
                  (26, P(sink_p=(0, -8, 0), chest=(16, 0, 0), head=(-26, 0, 0), jaw=(44, 0, 0), arm_l=(-80, 0, -30), arm_r=(20, 0, 10), forearm_l=(40, 0, 0))),
                  (40, SUNK), (52, SUNK)], extra=tremble(2.0, 4, 40, ('chest', 'head', 'arm_l', 'arm_r')))
    # 灰都の終焉(第三形態の大技): 灰から身を起こして両腕を広げ、肋の扉を開き切る(炉が膨れ上がる)。震えが強まり、
    # 最後に腕を胸の前へ集めて溜め、一気に放つ。放った後は力尽きたように前へ崩れ、ゆっくり身を起こす
    w_d, a_d, r_d = MOVES[mob]['doom']
    rise_ = mix(P(body_p=(0, 7, 0), chest=(-20, 0, 0), neck=(-10, 0, 0), head=(-30, 0, 0), jaw=(40, 0, 0), arm_l=(-60, 0, -70), arm_r=(-60, 0, 70),
                  forearm_l=(10, 0, 0), forearm_r=(10, 0, 0)), mix(CAGE_OPEN, mix(OPEN_L, OPEN_R, 1.0), 1.0), 1.0)
    swell = mix(rise_, P(core_s=(1.25, 1.25, 1.25), chest=(-6, 0, 0), arm_l=(-20, 0, -10), arm_r=(-20, 0, 10)), 1.0)
    gather = mix(P(body_p=(0, 6, 0), chest=(10, 0, 0), head=(16, 0, 0), jaw=(10, 0, 0), arm_l=(-70, -50, 20), arm_r=(-70, 50, -20), forearm_l=(-60, 0, 0), forearm_r=(-60, 0, 0)),
                 mix(CAGE_OPEN, mix(FIST_L, FIST_R, 1.0), 1.0), 1.0)
    unleash = mix(P(body_p=(0, 8, 0), chest=(-24, 0, 0), neck=(-16, 0, 0), head=(-36, 0, 0), jaw=(50, 0, 0), arm_l=(-80, 0, -80), arm_r=(-80, 0, 80), forearm_l=(0, 0, 0),
                    forearm_r=(0, 0, 0), core_s=(1.4, 1.4, 1.4)), mix(CAGE_OPEN, mix(OPEN_L, OPEN_R, 1.0), 1.0), 1.0)
    spent = P(body_p=(0, -1, 0), chest=(34, 0, 0), neck=(18, 0, 0), head=(20, 0, 0), jaw=(24, 0, 0), arm_l=(30, 0, 10), arm_r=(30, 0, -10), forearm_l=(30, 0, 0),
              forearm_r=(30, 0, 0), cage_l=(0, -20, 0), cage_r=(0, 20, 0), core_s=(0.85, 0.85, 0.85))
    make('doom', [(0, Z), (24, rise_), (w_d - 30, swell), (w_d - 8, gather), (w_d - 1, gather), (w_d + 2, unleash), (w_d + a_d + 4, unleash),
                  (w_d + a_d + 16, spent), (w_d + a_d + r_d - 16, spent), (length(mob, 'doom') * 20, Z)],
         extra=lambda t, tk: (tremble(0.5 + 3.0 * min(1.0, tk / max(1, w_d)), 20, w_d)(t, tk) if tk < w_d else tremble(1.0, w_d + a_d + 16, w_d + a_d + r_d - 16, ('chest', 'head'))(t, tk)))

    # ---- 前半の場のギミック(2026-12-08。場の外の間だけ)
    # 玉座の欠片: 体をひねって右腕を背の玉座の壁へ伸ばし、欠片を掴んで引き剥がし、頭越しに場へ投げ込む
    w_k, a_k, r_k = MOVES[mob]['shard']
    make('shard', [(0, Z), (12, mix(P(chest=(-4, 26, 0), body=(0, 20, 0), arm_r=(64, 0, -26), forearm_r=(30, 0, 0), head=(-10, 40, 0)), OPEN_R, 1.0)),
                   (w_k - 2, mix(P(chest=(-10, 32, 0), body=(0, 24, 0), arm_r=(84, 0, -30), forearm_r=(40, 0, 0), head=(-14, 44, 0), jaw=(16, 0, 0)), FIST_R, 1.0)),
                   (w_k + 2, mix(P(chest=(-16, -14, 0), body=(0, -10, 0), arm_r=(-150, 0, -12), forearm_r=(20, 0, 0), head=(-18, -10, 0), jaw=(26, 0, 0)), FIST_R, 1.0)),
                   (w_k + 6, mix(P(chest=(22, -22, 0), body=(0, -16, 0), arm_r=(-30, 0, 4), forearm_r=(-10, 0, 0), head=(18, -12, 0), jaw=(20, 0, 0)), OPEN_R, 1.0)),
                   (w_k + a_k + 4, P(chest=(16, -14, 0), body=(0, -10, 0), arm_r=(-10, 0, 6), head=(12, -8, 0))),
                   (length(mob, 'shard') * 20, Z)], extra=tremble(1.2, w_k - 8, w_k - 1, ('chest', 'arm_r')))
    # 王冠の視線: 首を伸ばして王冠に光を集め、顔を前へ。光を放つ間は顔をゆっくり横へ振って場をなぞる
    w_z, a_z, r_z = MOVES[mob]['gaze']
    make('gaze', [(0, Z), (w_z - 10, P(chest=(-10, 0, 0), neck=(-30, 0, 0), head=(-30, 0, 0), jaw=(10, 0, 0), crown_s=(1.2, 1.2, 1.2))),
                  (w_z, P(chest=(6, 0, 0), neck=(12, 0, 0), head=(14, 0, 0), jaw=(14, 0, 0), crown_s=(1.28, 1.28, 1.28))),
                  (w_z + a_z, P(chest=(6, 0, 0), neck=(12, 0, 0), head=(14, 0, 0), jaw=(14, 0, 0), crown_s=(1.28, 1.28, 1.28))),
                  (length(mob, 'gaze') * 20, Z)],
         extra=lambda t, tk: P(head=(0, -28 + 56 * sm((tk - w_z) / a_z), 0), neck=(0, -14 + 28 * sm((tk - w_z) / a_z), 0)) if w_z <= tk <= w_z + a_z else Pose())
    # 王の吐息: 胸の扉を開いて大きく息を吸い(体を反らす)、前へ身を乗り出して顎を外し、灰の波を吐き続ける
    w_r, a_r, r_r = MOVES[mob]['breath']
    inhale = mix(P(chest=(-22, 0, 0), neck=(-20, 0, 0), head=(-36, 0, 0), jaw=(12, 0, 0), arm_l=(-36, 0, -40), arm_r=(-36, 0, 40), core_s=(1.25, 1.25, 1.25)),
                 P(cage_l=(0, -34, 0), cage_r=(0, 34, 0)), 1.0)
    exhale = P(chest=(28, 0, 0), neck=(22, 0, 0), head=(22, 0, 0), jaw=(50, 0, 0), arm_l=(20, 0, -20), arm_r=(20, 0, 20), forearm_l=(-10, 0, 0), forearm_r=(-10, 0, 0),
               cage_l=(0, -20, 0), cage_r=(0, 20, 0), core_s=(0.9, 0.9, 0.9))
    make('breath', [(0, Z), (w_r - 6, inhale), (w_r, inhale), (w_r + 4, exhale), (w_r + a_r, exhale), (w_r + a_r + 12, P(chest=(12, 0, 0), head=(10, 0, 0), jaw=(10, 0, 0))),
                    (length(mob, 'breath') * 20, Z)], extra=both(tremble(0.8, 10, w_r), tremble(2.0, w_r + 2, w_r + a_r, ('chest', 'head', 'neck'))))
    # 影の手: 右手を灰の山へ深く突き入れ、床下を這わせるように押し込む
    w_w, a_w, r_w = MOVES[mob]['shadow']
    plunge = mix(P(chest=(20, -10, 0), arm_r=(46, 0, -8), forearm_r=(30, 0, 0), hand_r=(40, 0, 0), head=(20, -10, 0), jaw=(16, 0, 0)), OPEN_R, 1.0)
    make('shadow', [(0, Z), (w_w - 8, mix(P(chest=(-8, -12, 0), arm_r=(-60, 0, -14), forearm_r=(30, 0, 0), head=(-8, -10, 0)), OPEN_R, 1.0)), (w_w, plunge),
                    (w_w + a_w, mix(plunge, P(arm_r=(8, 0, 0), hand_r=(10, 0, 0)), 1.0)), (length(mob, 'shadow') * 20, Z)])
    # 燃える鎖の綱引き: 肋の鎖を振りかぶって場の縁へ投げ、両の拳で鎖を握って体を反らし、引くたびに胸と頭が後ろへ揺れる
    w_t, a_t, r_t = MOVES[mob]['tug']
    throw_b = P(chest=(-20, 0, 0), head=(-12, 0, 0), **{'rchain_%d' % i: (50 if i == 0 else 14, 0, 0) for i in range(7)})
    throw_o = P(chest=(22, 0, 0), head=(16, 0, 0), jaw=(20, 0, 0), **{'rchain_%d' % i: (-100 if i == 0 else -4, 0, 0) for i in range(7)},
                **{'rchain_%d_s' % i: (1.0, 2.4, 1.0) for i in range(7)})
    haul = mix(mix(P(chest=(-18, 0, 0), body=(0, 0, 0), neck=(-8, 0, 0), head=(-10, 0, 0), jaw=(24, 0, 0), arm_l=(-50, -20, 10), arm_r=(-50, 20, -10),
                     forearm_l=(-50, 0, 0), forearm_r=(-50, 0, 0), **{'rchain_%d' % i: (-60 if i == 0 else 4, 0, 0) for i in range(7)},
                     **{'rchain_%d_s' % i: (1.0, 2.0, 1.0) for i in range(7)}), FIST_L, 1.0), FIST_R, 1.0)
    make('tug', [(0, Z), (w_t - 6, throw_b), (w_t, throw_o), (w_t + 10, haul), (w_t + a_t, haul), (length(mob, 'tug') * 20, Z)],
         extra=lambda t, tk: P(chest=(-10 * max(0.0, S(tk / 20.0, 2.0)), 0, 0), head=(-8 * max(0.0, S(tk / 20.0, 2.0)), 0, 0),
                               arm_l=(-14 * max(0.0, S(tk / 20.0, 2.0)), 0, 0), arm_r=(-14 * max(0.0, S(tk / 20.0, 2.0)), 0, 0)) if w_t + 10 < tk < w_t + a_t else Pose())

    def hold(pose, k):
        pose.r('chest', x=10 * k).r('head', x=14 * k).r('jaw', x=10 * k)

    def collapse(pose, k, dead):
        # 崩れ: 両腕が折れて前へ倒れ込み、額を灰に着ける。息絶えると灰の山へ沈み切る
        c = sm(k)
        pose.p('sink', y=-(6 * c + 26 * dead)).r('chest', x=32 * c).r('neck', x=20 * c).r('head', x=16 * c + 10 * dead).r('jaw', x=20 * c)
        pose.r('arm_l', x=24 * c, z=20 * c).r('arm_r', x=24 * c, z=-20 * c).r('forearm_l', x=40 * c).r('forearm_r', x=40 * c)
        pose.r('cage_l', y=-20 * dead).r('cage_r', y=20 * dead)
        return pose

    a.update(reactions(hold=hold, collapse=collapse))
    # 動けない体: 怯みで体ごと(灰の山ごと)ずれないように、root の位置は使わない
    for an in a.values():
        if 'root' in an['bones']:
            an['bones']['root'].pop('position', None)
            if not an['bones']['root']: del an['bones']['root']
    return a, [], {}, {}


# 連続の叩きつけの当たり(発動からの tick。Java の SunkenAshKing.POUND_AT と同じ)・火柱の輪の間(Java の PILLAR_GAP と同じ)
POUND_AT = (0, 12, 24, 38)
PILLAR_GAP = 6
MOVES['sunken_ash_king'] = {'sweep': (24, 8, 26), 'slam': (20, 4, 32), 'pound': (18, 42, 30), 'quake': (30, 8, 30), 'grab': (20, 8, 70),
                            'beam': (32, 40, 28), 'coins': (26, 34, 20), 'summon': (24, 20, 24), 'chain': (22, 10, 26), 'pillars': (28, 24, 26),
                            'flash': (26, 6, 30), 'roar': (0, 30, 10), 'sink': (0, 40, 12), 'doom': (110, 6, 70),
                            # 前半の場のギミック(2026-12-08。Java の SunkenAshKing と同じ)
                            'shard': (26, 10, 20), 'gaze': (30, 60, 20), 'breath': (50, 30, 30), 'shadow': (20, 8, 16), 'tug': (30, 200, 24)}
MOBS['sunken_ash_king'] = (sunken_ash_king, sunken_ash_king_anims, 'beam')


def _blue_flames(tex, glow):
    """第三形態の絵(<名前>_blue.png と発光の絵): 光る所(発光の絵に色のある画素)だけ、色相を橙から青へ回す。"""
    import colorsys
    from PIL import Image
    t, g = Image.open(tex).convert('RGBA'), Image.open(glow).convert('RGBA')
    tp, gp = t.load(), g.load()
    def turn(c):
        h, l, s_ = colorsys.rgb_to_hls(c[0] / 255, c[1] / 255, c[2] / 255)
        r, g_, b = colorsys.hls_to_rgb((h + 0.5) % 1.0, min(1.0, l * 1.05), s_ * 0.9)
        return (int(r * 255), int(g_ * 255), int(b * 255), c[3])
    def hot(c):
        # 発光の絵に無い面(内側の面など)にも炎の色が残るので、赤〜橙の鮮やかな色も回す(金の色相 0.11 は回さない)
        h, l, s_ = colorsys.rgb_to_hls(c[0] / 255, c[1] / 255, c[2] / 255)
        return c[3] > 0 and (h < 0.085 or h > 0.97) and s_ > 0.6 and l > 0.3
    for y in range(t.size[1]):
        for x in range(t.size[0]):
            if gp[x, y][3] == 0:
                if hot(tp[x, y]): tp[x, y] = turn(tp[x, y])
                continue
            tp[x, y] = turn(tp[x, y])
            gp[x, y] = turn(gp[x, y])
    t.save(tex[:-4] + '_blue.png')
    g.save(glow[:-len('_glowmask.png')] + '_blue_glowmask.png')


POST_TEX = {'sunken_ash_king': _blue_flames}
BOUNDS['sunken_ash_king'] = (5, 5)

if __name__ == '__main__':
    args = sys.argv[1:]
    if args[:1] == ['--retime']:
        retime_main(args[1:] or [n for n in MOBS if time_k(n) > 1.0])
    elif args[:1] == ['--unscale']:
        unscale_main(args[1:] or sorted(n[:-len('.geo.json')] for n in os.listdir(os.path.join(ASSETS, 'geo/entity'))))
    elif args == ['npc']:
        npcs()
    elif args == ['lake_maw']:
        lake_maw_main()
    else:
        main(args or list(MOBS))
        if not args: npcs()
