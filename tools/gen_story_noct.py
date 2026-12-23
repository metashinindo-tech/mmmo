"""第4章 ノクト湿地の依頼と会話(P4、担当 gameplay-noct)。文と JSON を書く(tools/gen_story.py の道具を使い、gen_story.py は変えない。ブランチの衝突を避ける)。

筋(依頼者の決定 2026-11-14: 案 A「渡し賃の硬貨」。docs/notes/p4-noct.md): 湿地の葬送では死者の口に渡し賃のヴェル硬貨を含ませる。硬貨 = 願いを王へ預ける契約なので、
死者の最後の願いが器へ吸われ、器が暴れた時に持ち主の居ない願いが湿地に沈んで「澱」になった。澱から生まれたのが歪んだ願いの魔物。
- メイン 7(Lv40〜50。7 件目は死者の都の主 = 硬貨の大蛇)。サブ 20 + 館 1 + 村の限定 14(ミナモ 3・ナモリ 3・ヒソカ 8)。NPC 32(都 11・町 3×3・村 2×6)。分岐なし。
- 合流の前の仮: 1 件目の先の依頼は第 1 章の最後 root_source(グラシエが合流したら ice_fortress_key に直す)。
使い方: python3 tools/gen_story_noct.py
"""
from gen_new_skills import SHOP_BOOKS as NEW_BOOKS   # 新しいアクティブスキルのスキルブック(2026-11-16)
import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_story as G

RPG, LANG = G.RPG, G.LANG

# 狩場(ノクト)。依頼の目的地の中心と半径(WorldLayout.NOCT_ZONES と同じ中心)
ZN = {'coffin_marsh': (1550, -1500, 60), 'reed_flats': (1300, -1650, 60), 'toad_pond': (1150, -1250, 60), 'peat_moor': (1600, -1050, 60),
      'weed_shallows': (1900, -2000, 60), 'boat_graves': (1100, -2400, 60), 'puppet_wood': (1600, -2400, 55), 'grave_flats': (1000, -1750, 60)}


def kill(mob, n, zone):
    x, z, r = ZN[zone]
    return dict(type='kill', target='mmmo:' + mob, count=n, x=x, z=z, radius=r)


def deliver(item, n, zone):
    x, z, r = ZN[zone]
    return dict(type='deliver', target='mmmo:' + item, count=n, x=x, z=z, radius=r)


# NPC: 名前 → (表示名, 絵, x, y, z, 向き, 役目)。立つ所は建物の中の扉の内側か広場(GameTest noctNpcsStandAndAreReachable)
QUEST_NPCS = {
    'hinoe': ('葬送長ヒノエ', 'hinoe', 1600, 67, -1238, 180.0, 'quest'),
    'sada': ('渡し守サダ', 'sada', 1505, 69, -1921, -90.0, 'quest'),
    'ashio': ('葦刈りのアシオ', 'ashio', 1036, 66, -1911, 0.0, 'quest'),
    'yomogi': ('薬師ヨモギ', 'yomogi', 1455, 67, -975, 90.0, 'quest'),
    'mio': ('網元ミオ', 'mio', 1309, 66, -1170, -90.0, 'quest'),
    'kaneyoshi': ('鐘守カネヨシ', 'kaneyoshi', 1369, 68, -2339, 180.0, 'quest'),
    'gensai': ('隠者ゲンサイ', 'gensai', 1050, 68, -2255, 0.0, 'quest'),
    'yanagi': ('村長ヤナギ', 'yanagi', 1871, 64, -1112, 180.0, 'quest'),
    'houji': ('墓守ホウジ', 'houji', 1748, 70, -1954, 0.0, 'quest'),
}
# 施設の人と商人(都 = 受付・店ごとの人・鍛冶・銀行・鑑定、町 = 商人と鍛冶、村 = 商人)。依頼者の決定(街のルール): 最初の町と同じ役目を規模に応じて揃える。
# (名前, 表示名, x, y, z, 向き, 役目, 行い, 挨拶)
FOLK_NPCS = [
    ('kanae', '受付のカナエ', 1600, 67, -1318, 0.0, 'guild', 'guild', 'ノクティアの冒険者ギルドへようこそ。依頼は掲示板と、わたしに聞いてください。ステータスの振り直しも承ります。'),
    ('gai', '武器屋ガイ', 1578, 67, -1320, -90.0, 'merchant', 'shop:noctia_weapon', '湿気で錆びない刃を打ってる。棺の釘から鍛えた物もあるぞ。'),
    ('touko', '防具屋トウコ', 1578, 67, -1308, -90.0, 'merchant', 'shop:noctia_armor', '濡れても重くならない革と、軽い鎖だよ。沼の底は冷えるからね。'),
    ('ichika', '商人イチカ', 1577, 68, -1291, -90.0, 'merchant', 'shop:noct_general', '沼の雑貨屋よ。スキルブックとカードパックはここ。装備は専門の店へどうぞ。'),
    ('genji', '鍛冶屋ゲンジ', 1560, 67, -1319, 90.0, 'smith', 'shop:noct_smith', '買い取り、鑑定、修理。湿気で痛んだ物は何でも持ってこい。'),
    ('shiori', '銀行員シオリ', 1623, 67, -1308, 90.0, 'bank', 'bank', 'ノクティア銀行へようこそ。生きている方のお荷物も、お預かりします。'),
    ('mitsuru', '鑑定士ミツル', 1622, 67, -1320, 90.0, 'identifier', 'shop:noctia_identify', '拾った品の追加効果を見てやろう。澱に染まった物は、念入りにな。'),
    ('nemu', '薬屋ネム', 1590, 67, -1284, 0.0, 'merchant', 'shop:noctia_potion', '毒消しは多めに持っていきな。この湿地は、毒と鈍りの宝庫だよ。'),
    ('fumi', '記録係フミ', 1596, 67, -1320, 0.0, 'merchant', 'town:bestiary:noct', '沼で迷った人の話を聞いて、魔物の棲みかと落とす物を書き留めてきました。ノクトのことなら、この図録に。'),
    ('akiho', '交易場のアキホ', 1587, 67, -1284, 0.0, 'market', 'market', '取引所の交易場です。出した品は、どの都の交易場からでも見られます。'),
    ('kazura', '巻物屋カズラ', 1593, 67, -1284, 0.0, 'merchant', 'shop:noctia_scroll', '転移の巻物だ。沼を歩いて渡るより、よほど安全さ。'),
    ('kogure', '迎え舟の船頭コグレ', 1610, 67, -1282, 0.0, 'merchant', 'ferry', '迎え舟だよ。倒れた所の近くまで、舟で送ってやる。落とした物が泥に沈む前にな。死んでから 5 分の間だけ、料金は転移の巻物と同じだ。'),
    ('tamo', '商人タモ', 1467, 69, -1901, 90.0, 'merchant', 'market:miokuri', '渡しの町の商人です。品の種類を選んでください。'),
    ('rokurou', '舟大工ロクロウ', 1502, 69, -1918, 90.0, 'smith', 'skiff', '舟大工だ。朽ちた舟の木片を 8 つ持ってくりゃ、小舟を 1 艘継いでやる。湿地の水の上なら、ほかのどの舟より速いぞ。'),
    ('gou', '鍛冶屋ゴウ', 1467, 69, -1915, 90.0, 'smith', 'shop:noct_smith', '舟釘も剣も、同じ火で打つ。修理ならここだ。'),
    ('hama', '商人ハマ', 1018, 66, -1892, 90.0, 'merchant', 'market:yoshika', '葦の町の商人だよ。品の種類を選んでおくれ。'),
    ('yasu', '鍛冶屋ヤス', 1018, 66, -1904, 90.0, 'smith', 'shop:noct_smith', '葦の鎌も、泥に強い刃も、うちで研ぐ。修理もやるぞ。'),
    ('kusu', '商人クス', 1427, 67, -981, 0.0, 'merchant', 'market:nigayomo', '薬と泥炭の町の商人です。ご覧になりますか?'),
    ('tatara', '鍛冶屋タタラ', 1412, 67, -976, 0.0, 'smith', 'shop:noct_smith', '泥炭の火は低くて長い。いい刃が焼ける。'),
    ('uki', '商人ウキ', 1334, 66, -1177, 90.0, 'merchant', 'market:minamo', '湖の上の市へようこそ。揺れるから、足元に気をつけて。'),
    ('tsuzumi', '商人ツヅミ', 1393, 68, -2339, 180.0, 'merchant', 'market:narikane', '霧の鐘の村の商人さ。霧の日は、鐘を頼りに来ておくれ。'),
    ('nagi', '巡礼の商人ナギ', 1059, 68, -2251, 90.0, 'merchant', 'market:hisoka', '巡礼の道すがらの商いです。何か入り用ですか?'),
    ('koma', '商人コマ', 1888, 64, -1110, 180.0, 'merchant', 'market:oribe', '屋根の上の村の商人です。品をお選びください。'),
    ('mino', '商人ミノ', 1725, 67, -1939, 90.0, 'merchant', 'market:namori', '墓守の村の商人だ。花と灯りと、旅の物ならある。'),
]
NPCS = dict(QUEST_NPCS)
for _f in FOLK_NPCS:
    NPCS[_f[0]] = (_f[1], _f[0], _f[2], _f[3], _f[4], _f[5], _f[6])
G.NPCS.update(NPCS)
talk, reach = G.talk, G.reach

# 店: 町のレベルのノーマル装備(都は店ごとに人、町と村は商人の会話から選ぶ)。巻物の行き先はノクトの他の町と村
LEVEL = {'noctia': 40, 'miokuri': 40, 'yoshika': 42, 'nigayomo': 44, 'minamo': 43, 'narikane': 46, 'hisoka': 47, 'oribe': 44, 'namori': 48}
MARKETS = {'noctia': ('ノクティア', [40, 43, 46, 49]), 'miokuri': ('ミオクリ', [40, 42]), 'yoshika': ('ヨシカ', [42, 44]), 'nigayomo': ('ニガヨモ', [44, 46]),
           'minamo': ('ミナモ', [42, 44]), 'narikane': ('ナリカネ', [46, 48]), 'hisoka': ('ヒソカ', [47, 49]), 'oribe': ('オリベ', [44, 46]), 'namori': ('ナモリ', [48, 50])}
SHOPS = {
    'noct_general': ('沼の雑貨', [], False, False, [('revive', 40)] + NEW_BOOKS['noct_general'], False, [('card_pack', 45)]),
    'noct_smith': ('沼の鍛冶場', [], True, True, [], True, [], dict(identify=True)),
    'noctia_identify': ('ノクティアの鑑定所', [], False, False, [], False, [], dict(identify=True)),
}
for _m, (_name, _levels) in MARKETS.items():
    _dests = [t for t in LEVEL if t != _m]
    SHOPS[_m + '_weapon'] = (_name + 'の武器屋', _levels, False, False, [], False, [], dict(gear=G.WEAPONS))
    SHOPS[_m + '_armor'] = (_name + 'の防具屋', _levels, False, False, [], False, [], dict(gear=G.ARMORS))
    SHOPS[_m + '_potion'] = (_name + 'の薬屋', [], False, False, [], False, [(b, lv) for lv in _levels for b in G.BREWS])
    SHOPS[_m + '_scroll'] = (_name + 'の巻物屋', [], False, False, [], False, [], dict(scrolls=[(d, LEVEL[d]) for d in _dests]))

MAIN = ['noct_call', 'black_coins', 'ferry_lanterns', 'bitter_remedy', 'peat_dead', 'grave_names', 'dead_city_toll']
# 依頼: 名前 → (表示名, 説明, 目安のレベル, 先の依頼, 目標, 経験値の割合, 報告先, 依頼人, 頼む文, 待つ文, 報告の文, お礼の文)
STORY = {
    # ---- メイン(第4章)
    'noct_call': ('沼の都の弔い', '南のノクト湿地へ向かい、運河の都ノクティアの礼拝堂で、葬送長ヒノエに会おう。\n街道を南へ進めば、死者と生者が運河を挟んで暮らす都に着く。', 40, ['root_source'],
                  [reach('noctia', 1600, -1300, 30), talk('hinoe')], 1.0, 'hinoe', 'kanae',
                  'ノクティアへようこそ。北の山から来たのなら、冷えたでしょう。……この都は、運河の北が生者の街、南が死者の街。灯籠で死者を送るのが習いです。ただ近ごろ、送ったはずの死者が戻ってくる。礼拝堂の葬送長ヒノエが、腕の立つ人を探しています。',
                  '礼拝堂は都の南、運河を渡った先の死者の街の入口です。', '葬送長のヒノエです。……カナエから、あなたのことは聞いています。よく、霧を越えてこられました。', ''),
    'black_coins': ('黒ずむ渡し賃', '都の北の棺の沼で棺の亀を 4 体倒し、その先の渡し場の町ミオクリで渡し守サダに会おう。\n亀は足元に印を出して檻に閉じ込める。印の外へ出よう。', 41, ['noct_call'],
                   [kill('coffin_turtle', 4, 'coffin_marsh'), talk('sada')], 1.0, 'sada', 'hinoe',
                   '湿地では、死者の口にヴェル硬貨を 1 枚含ませて送ります。渡し賃です。……その硬貨が、近ごろ黒く濁る。そして、送った死者が起き上がる。ミオクリの渡し守サダが、舟の上で見たそうです。途中の棺の沼で、棺の亀が人を閉じ込めています。4 体、片付けてください。',
                   '棺の沼は都の北、ミオクリは川を渡った先です。', '硬貨が黒ずむのは、渡しの舟でも見た。……こっちへ来な。話そう。', '舟を出す前に、死者の口を見るのが俺の習いでな。そこで見たもんを、話すよ。'),
    'ferry_lanterns': ('迷う灯', '西の葦原で灯り鷺を 5 羽倒し、葦の町ヨシカで葦刈りのアシオに会おう。\n鷺の灯(周りの相手が吐き気)に包まれたら、離れて回復しよう。', 42, ['black_coins'],
                       [kill('lantern_heron', 5, 'reed_flats'), talk('ashio')], 1.0, 'ashio', 'sada',
                       '黒い硬貨を含んだ死者は、願いを引きずったまま起き上がる。……そして舟が迷うようになった。灯り鷺の灯を、死者の灯と見間違えるんだ。葦原の鷺を 5 羽、減らしてくれ。西の葦の町の葦刈りアシオが、葦原の様子を知ってる。',
                       '葦原はヨシカの南東だ。鷺の灯に近づきすぎるなよ。', '鷺を減らしてくれたのか。助かる。……話しておくことがある。', '葦の中で、妙な物を見たんだよ。硬貨が、泥の中から這い出してくる。'),
    'bitter_remedy': ('澱の毒', '蛙の池で蓮の目玉蛙から蛙の目玉を 4 つ集め、薬と泥炭の町ニガヨモの薬師ヨモギに渡そう。\n蛙の覗き込み(周りの相手が鈍る)に当たったら、距離を取ろう。', 43, ['ferry_lanterns'],
                      [deliver('toad_eye', 4, 'toad_pond')], 1.1, 'yomogi', 'ashio',
                      '葦の根元に黒い澱が溜まってる。触った手が、夜になると、勝手に誰かの名前を呼ぶんだ。……ニガヨモの薬師ヨモギなら分かるかもしれん。蛙の目玉が薬に要ると言ってた。池の蛙から 4 つ、頼む。',
                      '蛙の池はヨシカの南だ。目玉は 4 つ。', '蛙の目玉……。これで澱を調べられる。……やはり、これは死んだ人の願いだ。', '澱は、持ち主を失った願いが沈んで固まった物。生きている人の願いは、こんな匂いはしないよ。'),
    'peat_dead': ('死ねない屍人', '東の泥炭の荒野で泥炭の屍人を 4 体倒し、半ば沈んだ村オリベの村長ヤナギに会おう。\n屍人は体力が尽きる一撃を 1 度だけ受け流し、4 割で起き上がる。起き上がった後も倒し切ろう。', 45, ['bitter_remedy'],
                  [kill('peat_walker', 4, 'peat_moor'), talk('yanagi')], 1.2, 'yanagi', 'yomogi',
                  '澱は、死者の願いが沈んだ物。その願いが、体を借りて歩き出したのが、泥炭の屍人だよ。死にたくても死ねない者たちだ。……東のオリベの村長ヤナギが、屍人に屋根を壊されて困ってる。荒野の屍人を 4 体、鎮めてきてくれないかい。',
                  '泥炭の荒野はニガヨモの北東。オリベは東の海沿いの低地だよ。', '屍人を鎮めてくれたのか!屋根の上にも来ておったんじゃ。……聞いてくれ、あの者らが、どこから来るかを。', 'あれは、墓所から出てくるんじゃ。北の墓守の村ナモリの、骨堂からな。'),
    'grave_names': ('名を失った骨', '西の水草の浅瀬で水草の抱き手を 4 体倒し、墓守の村ナモリの墓守ホウジに会おう。\n抱きつきはスタンが長い。絡め草(足元の印)から先に離れよう。', 46, ['peat_dead'],
                    [kill('weed_embracer', 4, 'weed_shallows'), talk('houji')], 1.2, 'houji', 'yanagi',
                    'ナモリの墓守ホウジが、骨堂の話をしたがっておる。……途中の水草の浅瀬で、抱き手が旅人を離さん。4 体、鎮めてやってくれ。あれも、誰かの「離したくない」じゃ。',
                    '浅瀬はナモリの東じゃ。ナモリは北の廃都の台地の門前にある。', 'よく来なすった。……骨堂を見たかね。頭骨に名を描いて、花を供える。名の無い骨が、増えておる。', '名を失った死者は、硬貨に願いを預けたまま、行き場を無くす。その願いが、都の中で寄り集まって、墓の街を建て直しておる。'),
    'dead_city_toll': ('死者の都の渡し賃', '廃都の台地の死者の都へ入り、奥の主を倒して、ノクティアの葬送長ヒノエに報告しよう。\n主は硬貨の大蛇。とぐろの輪の中ではスタンする。鐘の鳴き声は、撒かれた硬貨から離れて避けよう。', 50, ['grave_names'],
                       [reach('dead_city', 1720, -2120, 40), dict(type='kill', target='mmmo:coin_serpent', count=1, x=1720, z=-2194, radius=30)], 1.6, 'hinoe', 'houji',
                       '死者の都は、生きていた頃の王都ヴェルの街並みを、墓で写した場所じゃ。主は、渡し賃の硬貨を鱗にした大蛇。「離さぬもの」と呼ばれておる。誰かを離したくない死者の願いが、固まった物じゃ。……門はこの村の北にある。ヒノエにも知らせてやってくれ。',
                       '門の前の道は、村の北から続く。中は墓の街じゃ。通りの墓と、塀の中の墳丘に、波が潜んでおる。主は大墳丘の奥じゃ。',
                       '「離さぬもの」を……!運河の水が、澄んだようです。送った死者たちの願いが、やっと、本当に渡れた。',
                       'ただ、あの硬貨を集めて回っていた灰色の外套の商人が、また姿を消しました。残りの鍵の記録を持ったまま、灰の都アシュヴェルの方へ。……それと、北の山の鍵守りから報せが届いています。砦の門を内から上げたのは、鍵守りの一人。その者が砦の鍵を持ち出し、あの商人に渡して姿を消したと。……あなたも、灰の都へ。'),
    # ---- サブ(20)
    'marsh_patrol': ('棺の沼の見回り', '棺の沼の棺の亀を 6 体倒そう。倒し終えたその場で完了。\n棺の檻(足元の印)は、遅れて閉じる。早めに外へ。', 40, ['noct_call'],
                     [kill('coffin_turtle', 6, 'coffin_marsh')], 0.7, 'kanae', 'kanae',
                     '棺の沼に、亀が増えて旅人を閉じ込めてます。6 体、お願いできますか?', '棺の沼は都の北です。', 'ありがとうございます!沼の道が通れます。', ''),
    'coffin_planks': ('棺の板の納品', '棺の沼の棺の亀から棺の板片を 4 つ集めよう。揃ったその場で納めて完了。', 41, ['noct_call'],
                      [deliver('coffin_plank', 4, 'coffin_marsh')], 0.7, 'kanae', 'kanae',
                      '葬儀屋さんから、棺の板片の注文です。棺の亀の甲羅から取れます。4 つ、集められますか?', '棺の沼の亀から、板片を 4 つです。', '古い棺の板ですね。葬儀屋さんも喜びます。', ''),
    'heron_glass': ('灯りの硝子', '葦原の灯り鷺から灯りの硝子を 4 つ集めよう。揃ったその場で納めて完了。', 42, ['marsh_patrol'],
                    [deliver('lantern_glass', 4, 'reed_flats')], 0.7, 'kanae', 'kanae',
                    '灯籠職人さんが、灯り鷺の硝子を欲しがってます。鷺の竿の灯りです。4 つ、お願いします。', '鷺は西の葦原にいます。', 'きれいな硝子ですね。灯籠が一段と明るくなります。', ''),
    'lantern_rites': ('弔いの灯籠', '葦原の硬貨喰いの泥鰌から渡し賃の硬貨を 4 つ集めよう。揃ったその場で納めて完了。', 42, ['noct_call'],
                      [deliver('ferry_coin', 4, 'reed_flats')], 0.7, 'hinoe', 'hinoe',
                      '送れずにいる死者の分の、渡し賃が足りません。泥鰌の腹に、飲まれた硬貨があります。4 つ、拾ってきてください。浄めて、お返しします。', '泥鰌は葦原と蛙の池にいます。', '浄めの火で、硬貨は静まります。ありがとう。', ''),
    'grave_flats_clear': ('墓所の原の見回り', '墓所の原の朽ちた舟の亡霊を 4 体倒そう。倒し終えたその場で完了。\n錨落としの後は隙が大きい。', 47, ['black_coins'],
                          [kill('rotten_boatman', 4, 'grave_flats')], 0.9, 'hinoe', 'hinoe',
                          '西の墓所の原に、舟の亡霊が漂っています。恨みを抱いたまま送られた、渡し守たちです。4 体、鎮めてください。', '墓所の原は都の西です。', '静かになりました。……あの方たちも、渡れますように。', ''),
    'ferry_splinters': ('舟板の継ぎ', '舟の墓場の朽ちた舟の亡霊から朽ちた舟の木片を 4 つ集めよう。揃ったその場で納めて完了。', 46, ['black_coins'],
                        [deliver('boat_splinter', 4, 'boat_graves')], 0.8, 'sada', 'sada',
                        '渡し舟の継ぎ板が足りん。墓場の舟の木片は、水に強い。亡霊が持ってる。4 つ、頼む。', '舟の墓場は西の果てだ。', 'いい板だ。これで次の舟が出せる。', ''),
    'drowned_ferrymen': ('沈んだ渡し守', '舟の墓場の朽ちた舟の亡霊を 4 体倒そう。倒し終えたその場で完了。\n澱の渦(毒)の中には留まらない。', 46, ['black_coins'],
                         [kill('rotten_boatman', 4, 'boat_graves')], 0.9, 'sada', 'sada',
                         '舟の墓場には、沈んだ俺の仲間たちがいる。……棹を振り回して、近づく舟を沈める。4 体、止めてやってくれ。', '舟の墓場は、ミオクリの遠い西だ。', '……あいつらも、渡れたかな。ありがとう。', ''),
    'reed_cutters': ('葦刈りの護衛', '葦原の硬貨喰いの泥鰌を 5 体倒そう。倒し終えたその場で完了。\n丸呑み(跳びかかり)は横へ避けて、後ろから。', 43, ['ferry_lanterns'],
                     [kill('coin_loach', 5, 'reed_flats')], 0.8, 'ashio', 'ashio',
                     '葦を刈りに出た者が、泥鰌に噛まれて帰ってきた。腹が硬貨でできてる、あの泥鰌だ。5 匹、減らしてくれ。', '泥鰌は葦原だ。噛まれると血が止まらん。', 'これで葦が刈れる。礼を言う。', ''),
    'toad_pond_watch': ('蛙の池の見張り', '蛙の池の蓮の目玉蛙を 4 体倒そう。倒し終えたその場で完了。\n舌に引き寄せられたら、すぐに距離を取ろう。', 44, ['ferry_lanterns'],
                        [kill('eye_toad', 4, 'toad_pond')], 0.8, 'ashio', 'ashio',
                        '池の蛙が、人を舌で引き寄せて踏みつぶす。見張りを立てたいが、先に 4 匹、減らしてくれ。', '蛙の池はヨシカの南だ。', '助かった。見張りが立てられる。', ''),
    'sludge_antidote': ('解毒の草', '泥炭の荒野の水草の抱き手から水草の束を 4 つ集めよう。揃ったその場で納めて完了。', 45, ['bitter_remedy'],
                        [deliver('drowned_weed', 4, 'peat_moor')], 0.8, 'yomogi', 'yomogi',
                        '澱の毒を抜くには、水草の束が要る。抱き手の体に絡んでる草だ。4 つ、取ってきておくれ。', '泥炭の荒野はニガヨモのすぐ東だよ。', 'これで解毒の薬が煎じられる。', ''),
    'peat_for_drying': ('乾し小屋の泥炭', '泥炭の荒野の泥炭の屍人から泥炭の塊を 4 つ集めよう。揃ったその場で納めて完了。', 45, ['bitter_remedy'],
                        [deliver('peat_lump', 4, 'peat_moor')], 0.8, 'yomogi', 'yomogi',
                        '薬草を乾すのに、泥炭の火が要る。屍人の体の泥炭は、よく燃えるの。4 つ、お願い。', '荒野は町の北東だよ。', 'いい泥炭。薬草がよく乾く。', ''),
    'net_menders': ('網の裂け目', '蛙の池の硬貨喰いの泥鰌を 5 体倒そう。倒し終えたその場で完了。', 43, ['black_coins'],
                    [kill('coin_loach', 5, 'toad_pond')], 0.8, 'mio', 'mio',
                    '網が泥鰌に食い破られてね。腹の硬貨が刃物みたいなんだ。蛙の池の泥鰌を 5 匹、お願い。', '蛙の池は湖の北西よ。', '網が張り直せる!ありがとう。', ''),
    'eyes_in_water': ('水面の目', '蛙の池の蓮の目玉蛙から蛙の目玉を 4 つ集めよう。揃ったその場で納めて完了。', 44, ['black_coins'],
                      [deliver('toad_eye', 4, 'toad_pond')], 0.8, 'mio', 'mio',
                      '夜の水面に、目玉が浮かんでるの。蛙の目だって聞いたから、証拠が欲しい。4 つ持ってきてくれる?', '蛙の池だよ。', '本当に目玉……。これで皆に見せられる。', ''),
    'bell_mist': ('霧の鐘守', '人形の枯れ林の糸引きの人形蜘蛛を 2 体倒そう。倒し終えたその場で完了。\n操り(足元の印)は、印から出て避けよう。', 47, ['peat_dead'],
                  [kill('puppet_spider', 2, 'puppet_wood')], 1.0, 'kaneyoshi', 'kaneyoshi',
                  '東の枯れ林で、蜘蛛が死者の人形を吊って歩かせとる。鐘の音も、糸に絡まれて鳴らん。2 体、止めてくれ。', '人形の枯れ林は村の北じゃ。強い蜘蛛じゃぞ。', '鐘が鳴る!霧の中でも、迷わんで済む。', ''),
    'string_bell': ('鐘紐の糸', '人形の枯れ林の糸引きの人形蜘蛛から操り糸を 3 つ集めよう。揃ったその場で納めて完了。', 48, ['peat_dead'],
                    [deliver('puppet_string', 3, 'puppet_wood')], 1.0, 'kaneyoshi', 'kaneyoshi',
                    '鐘紐が切れてな。蜘蛛の操り糸は、鐘の重さにも耐える。3 つ、頼む。', '蜘蛛は強いぞ。無理はするな。', 'この糸なら、鐘を吊れる。礼を言う。', ''),
    'hermit_strings': ('隠者の糸巻き', '人形の枯れ林の糸引きの人形蜘蛛から操り糸を 4 つ集めよう。揃ったその場で納めて完了。', 48, ['peat_dead'],
                       [deliver('puppet_string', 4, 'puppet_wood')], 1.0, 'gensai', 'gensai',
                       '……わしは、願いが糸で操られるのを、見たことがある。あの蜘蛛の糸を調べたい。4 本、持ってきてくれ。', '枯れ林は北の東の果てじゃ。', '糸が、光っておる。誰かの願いを、紡いだ糸だ……。', ''),
    'roof_weeds': ('屋根の水草', '泥炭の荒野の水草の抱き手を 4 体倒そう。倒し終えたその場で完了。', 46, ['bitter_remedy'],
                   [kill('weed_embracer', 4, 'peat_moor')], 0.9, 'yanagi', 'yanagi',
                   '抱き手が、屋根の上まで這い上がってくる。荒野の抱き手を 4 体、減らしてくれんか。', '泥炭の荒野はオリベの西じゃ。', '屋根が守れた。ありがとう。', ''),
    'sunken_stakes': ('沈んだ杭', '墓所の原の朽ちた舟の亡霊から朽ちた舟の木片を 4 つ集めよう。揃ったその場で納めて完了。', 47, ['bitter_remedy'],
                      [deliver('boat_splinter', 4, 'grave_flats')], 0.9, 'yanagi', 'yanagi',
                      '屋根を支える杭が腐ってのう。舟の木片は水に強い。墓所の原の亡霊から、4 つ頼む。', '墓所の原は西の果てじゃ。', 'しっかりした木じゃ。屋根が直せる。', ''),
    'skull_flowers': ('頭骨の花', '水草の浅瀬の水草の抱き手から水草の束を 3 つ集めよう。揃ったその場で納めて完了。', 47, ['peat_dead'],
                      [deliver('drowned_weed', 3, 'weed_shallows')], 0.9, 'houji', 'houji',
                      '頭骨に供える花が足りん。浅瀬の水草を編むと、花の代わりになる。3 つ、頼む。', '浅瀬はナモリの東じゃ。', 'いい水草じゃ。頭骨も喜ぶ。', ''),
    'peat_graves': ('墓土の見回り', '人形の枯れ林の泥炭の屍人を 4 体倒そう。倒し終えたその場で完了。\n屍人は体力 4 割で起き上がる。', 48, ['peat_dead'],
                    [kill('peat_walker', 4, 'puppet_wood')], 1.0, 'houji', 'houji',
                    '墓土から屍人が這い出す。枯れ林に向かう者も多い。4 体、鎮めてやってくれ。', '枯れ林は村の北じゃ。', '土が静まった。これで花が供えられる。', ''),
    # ---- 人形師の館(ナリカネの鐘守カネヨシ。依頼者の決定 2026-11-14)
    'manor_lady': ('館の奥方', '人形の枯れ林の北東の人形師の館へ入り、奥の劇場の主を倒して、ナリカネの鐘守カネヨシに報告しよう。\n主は糸繰りの女王。足元の印(操り)からはすぐ出よう。体力が半分を切ると、背中の劇場の幕が開く。', 45, ['peat_dead'],
                   [reach('puppet_manor', 1700, -2490, 12), dict(type='kill', target='mmmo:puppet_queen', count=1, x=1802, z=-2490, radius=20)], 1.4, 'kaneyoshi', 'kaneyoshi',
                   '枯れ林の奥に、古い貴族の館がある。奥方は、家族を一人も手放したくないと願ったそうじゃ。……その願いが、館を人形劇場にした。夜な夜な、鐘の音に混じって幕の上がる音がする。館の主を、鎮めてきてくれんか。',
                   '館は街道から東へ延びる小径の先じゃ。枯れ林の南を通るとよい。', '幕の音が止んだ……。奥方の人形は、どんな顔をしておった?', '家族を手元に置きたい、か。わしも鐘を鳴らすたび、迷った者を呼び戻したいと思う。……願いとは、紙一重じゃな。'),
    # ---- ミナモ(湖上の村)限定: 沈んだ村の網(網元ミオ)
    'minamo_relic_1': ('沈んだ村の網', 'ミナモの湖の 3 か所(西・北西・東)に網を入れて、沈んだ村の遺品を引き上げ、網元ミオに渡そう。', 43, ['black_coins'],
                       [reach('minamo_net_a', 1256, -1229, 6), reach('minamo_net_b', 1236, -1149, 6), reach('minamo_net_c', 1386, -1199, 6)], 0.8, 'mio', 'mio',
                       '湖の底には、昔の村が沈んでるの。網がよく引っかかるって言ったでしょ。……近ごろ、引っかかる物の中に、まだ持ち主を待ってる物がある気がして。西と北西と東の深みに、網を入れてきてくれない?',
                       '西・北西・東の深み。岸から泳いで行けるよ。', '鈴と指輪と、小さな櫛……。どれも、誰かに渡したかった物みたい。', 'この鈴、舟守の家の印が彫ってある。ミオクリの渡し守さんの家の物かも。'),
    'minamo_relic_2': ('舟守の鈴', '湖から引き上げた鈴を、ミオクリの渡し守サダに届けよう。', 43, ['minamo_relic_1'],
                       [talk('sada')], 0.7, 'sada', 'mio',
                       '鈴を、ミオクリの渡し守さんに届けてくれる?鈴の印は、あの人の家の物だと思う。', 'ミオクリは川を渡った先だよ。', '……爺さんの鈴だ。湖の村が沈んだ夜、最後の舟を出して戻らなかった。', '舟守は、自分の鈴を死者に預けて送る。爺さんは、自分の鈴を村の誰かに預けたんだな。……指輪の方は、墓守に見せてくれ。名が刻んである。'),
    'minamo_relic_3': ('名の刻まれた指輪', '湖から引き上げた指輪を、ナモリの墓守ホウジに見せよう。', 46, ['minamo_relic_2', 'peat_dead'],
                       [talk('houji')], 0.9, 'houji', 'sada',
                       '指輪に名が刻んである。ナモリの墓守なら、骨堂の名簿で分かるはずだ。……頼む。', 'ナモリは北の廃都の台地の門前だ。', '……この名は、骨堂の頭骨の一つと同じじゃ。名を描いた時に、指輪だけが見つからなんだ。', '指輪を頭骨の前に供えよう。湖の村の者たちも、これで少しは渡れる。網元にも礼を言うておいてくれ。'),
    # ---- ナモリ(墓守の村)限定: 名を描く(墓守ホウジ)
    'namori_name_1': ('名の無い頭骨', '骨堂の名の無い頭骨がくわえていた渡し賃の硬貨の、舟の刻印について、ミオクリの渡し守サダに聞こう。', 47, ['grave_names'],
                      [talk('sada')], 0.8, 'sada', 'houji',
                      '骨堂に、名を描けない頭骨が一つある。口に硬貨をくわえておったが、硬貨に舟の刻印がある。舟の家の者なら、分かるかもしれん。ミオクリの渡し守に聞いてくれ。', 'ミオクリは西じゃ。', '舟の刻印……。この舟は、舟の墓場に沈んだ渡し舟だ。', '舟の名は分かる。だが乗っていた客の名は、舟と一緒に沈んだ。……舟の墓場の亡霊が、まだ客の荷を抱えてるかもしれん。'),
    'namori_name_2': ('沈んだ渡し舟', '舟の墓場の沈んだ渡し舟へ行き、朽ちた舟の亡霊を 2 体倒して、客の荷を取り戻し、墓守ホウジに渡そう。', 47, ['namori_name_1'],
                      [reach('namori_wreck', 1100, -2400, 20), kill('rotten_boatman', 2, 'boat_graves')], 0.9, 'houji', 'sada',
                      '舟の墓場の、一番大きな渡し舟の残骸だ。亡霊は、客の荷を離さない。……取り戻して、墓守に渡してくれ。', '舟の墓場は西の果てだ。', '荷の中に、半分焼けた手紙があった。宛名は読める。「ノクティアの礼拝堂 名簿係へ」……。', '礼拝堂の名簿に、この者の名があるはずじゃ。葬送長に聞いてくれんか。'),
    'namori_name_3': ('名を描く', 'ノクティアの葬送長ヒノエに名簿を見せてもらい、ナモリの墓守ホウジに名を伝えよう。', 48, ['namori_name_2'],
                      [talk('hinoe'), talk('houji')], 1.0, 'houji', 'houji',
                      '礼拝堂の名簿を見せてもらってきてくれ。手紙の宛名と、舟の名を合わせれば、名が分かる。', 'ノクティアの礼拝堂は、運河を渡った死者の街の入口じゃ。',
                      '……「トワ」。舟に乗った、最後の客の名か。描こう。花も供えよう。', '名は、最後の贈り物じゃ。お前さんが運んできてくれた。……骨堂の灯が、一つ増えたわい。'),
    # ---- ナリカネ(霧の鐘の村)限定: 鐘守の当番(鐘守カネヨシ。その場で守る型 = quest/QuestEvents.defend)
    'narikane_bell': ('鐘守の当番', '霧の鐘の塔のそばで、鐘を鳴らし続けて 90 秒守ろう。鐘の音に寄ってくる亡者と灯り鷺から、迷い人の帰り道を守る。\n塔から離れると、鐘は止まる(数は止まったところから)。', 46, ['peat_dead'],
                      [dict(type='defend', target='narikane_bell', count=90, x=1380, z=-2356, radius=10)], 1.0, 'kaneyoshi', 'kaneyoshi',
                      '霧の夜には、鐘を鳴らし続けねばならん。迷った者は、鐘の音で村へ帰る。……じゃが近ごろ、鐘の音に亡者も寄ってくる。わしの腕では、もう当番が務まらん。90 秒、塔のそばで鐘を守ってくれんか。',
                      '塔から離れると鐘が止まる。亡者は、灯りに寄ってくるぞ。', '……鐘が鳴りやまなかった。霧の向こうから、旅人が一人、帰ってきたわい。', '鐘は、死んだ者も生きた者も呼ぶ。だから鐘守は、どちらを迎えるかを選ばねばならん。今夜は、生きた方を迎えられた。礼を言う。'),
    # ---- オリベ(半ば沈んだ村)限定: 屋根渡りの配達(村長ヤナギ。時間内 = quest/QuestEvents.TIME_LIMITS 60 秒)
    'oribe_roofs': ('屋根渡りの配達', '受けてから 60 秒のうちに、沈みかけた家 4 軒(西・南・東・北東)の屋根へ、乾いた泥炭を配ろう。\n間に合わなければ、受け直し。屋根から屋根へ跳んで渡ると速い。', 44, ['bitter_remedy'],
                    [reach('oribe_roof_a', 1874, -1132, 3), reach('oribe_roof_b', 1887, -1130, 3), reach('oribe_roof_c', 1907, -1124, 3), reach('oribe_roof_d', 1899, -1096, 3)], 0.8, 'yanagi', 'yanagi',
                    '水が上がる前に、沈みかけた家の屋根へ、乾いた泥炭を配らねばならん。濡れたら火が点かんでのう。屋根から屋根へ渡れば早い。60 秒のうちに 4 軒じゃ。',
                    '西・南・東・北東の 4 軒じゃ。急げ、急げ。', 'おお、間に合うたか!今夜はどの家も、火が焚ける。', '屋根の上で暮らすと、隣の屋根が道になる。……村の若い者も、昔はそうして配って回ったもんじゃ。'),
    # ---- ヒソカ(隠者の庵)限定: 隠者の問答(隠者ゲンサイ。8 つの願いの裏返しを 1 つずつ)
    'hisoka_q1': ('隠者の問答 その一', '棺の亀を 3 体倒し、ヒソカの隠者ゲンサイに答えを伝えよう。', 41, ['black_coins'],
                  [kill('coffin_turtle', 3, 'boat_graves')], 0.8, 'gensai', 'gensai',
                  '問う。「守りたい」と願った者は、何になる?……答えは、棺の亀の姿にある。3 体、見てきてくれ。',
                  '棺の亀は、まだ見ておらんか。', '……「閉じ込める」。そうじゃ。守りたいの願いは、裏返ると閉じ込めるになる。', '次の問いじゃ。'),
    'hisoka_q2': ('隠者の問答 その二', '灯り鷺を 3 体倒し、ヒソカの隠者ゲンサイに答えを伝えよう。', 42, ['hisoka_q1'],
                  [kill('lantern_heron', 3, 'reed_flats')], 0.8, 'gensai', 'gensai',
                  '問う。「自由」と願った者は、何になる?……答えは、灯り鷺の姿にある。3 体、見てきてくれ。',
                  '灯り鷺は、まだ見ておらんか。', '……「さまよう」。そうじゃ。自由の願いは、裏返るとさまようになる。', '次の問いじゃ。'),
    'hisoka_q3': ('隠者の問答 その三', '硬貨喰いの泥鰌を 3 体倒し、ヒソカの隠者ゲンサイに答えを伝えよう。', 43, ['hisoka_q2'],
                  [kill('coin_loach', 3, 'reed_flats')], 0.8, 'gensai', 'gensai',
                  '問う。「富」と願った者は、何になる?……答えは、硬貨喰いの泥鰌の姿にある。3 体、見てきてくれ。',
                  '硬貨喰いの泥鰌は、まだ見ておらんか。', '……「貪る」。そうじゃ。富の願いは、裏返ると貪るになる。', '次の問いじゃ。'),
    'hisoka_q4': ('隠者の問答 その四', '蓮の目玉蛙を 3 体倒し、ヒソカの隠者ゲンサイに答えを伝えよう。', 44, ['hisoka_q3'],
                  [kill('eye_toad', 3, 'toad_pond')], 0.8, 'gensai', 'gensai',
                  '問う。「知りたい」と願った者は、何になる?……答えは、蓮の目玉蛙の姿にある。3 体、見てきてくれ。',
                  '蓮の目玉蛙は、まだ見ておらんか。', '……「覗く」。そうじゃ。知りたいの願いは、裏返ると覗くになる。', '次の問いじゃ。'),
    'hisoka_q5': ('隠者の問答 その五', '水草の抱き手を 3 体倒し、ヒソカの隠者ゲンサイに答えを伝えよう。', 45, ['hisoka_q4'],
                  [kill('weed_embracer', 3, 'weed_shallows')], 0.8, 'gensai', 'gensai',
                  '問う。「絆」と願った者は、何になる?……答えは、水草の抱き手の姿にある。3 体、見てきてくれ。',
                  '水草の抱き手は、まだ見ておらんか。', '……「離さない」。そうじゃ。絆の願いは、裏返ると離さないになる。', '次の問いじゃ。'),
    'hisoka_q6': ('隠者の問答 その六', '朽ちた舟の亡霊を 3 体倒し、ヒソカの隠者ゲンサイに答えを伝えよう。', 46, ['hisoka_q5'],
                  [kill('rotten_boatman', 3, 'boat_graves')], 0.8, 'gensai', 'gensai',
                  '問う。「一撃」と願った者は、何になる?……答えは、朽ちた舟の亡霊の姿にある。3 体、見てきてくれ。',
                  '朽ちた舟の亡霊は、まだ見ておらんか。', '……「恨む」。そうじゃ。一撃の願いは、裏返ると恨むになる。', '次の問いじゃ。'),
    'hisoka_q7': ('隠者の問答 その七', '泥炭の屍人を 3 体倒し、ヒソカの隠者ゲンサイに答えを伝えよう。', 47, ['hisoka_q6'],
                  [kill('peat_walker', 3, 'grave_flats')], 0.8, 'gensai', 'gensai',
                  '問う。「折れない」と願った者は、何になる?……答えは、泥炭の屍人の姿にある。3 体、見てきてくれ。',
                  '泥炭の屍人は、まだ見ておらんか。', '……「死ねない」。そうじゃ。折れないの願いは、裏返ると死ねないになる。', '次の問いじゃ。'),
    'hisoka_q8': ('隠者の問答 その八', '糸引きの人形蜘蛛を 1 体倒し、ヒソカの隠者ゲンサイに答えを伝えよう。', 48, ['hisoka_q7'],
                  [kill('puppet_spider', 1, 'puppet_wood')], 0.8, 'gensai', 'gensai',
                  '問う。「従えたい」と願った者は、何になる?……答えは、糸引きの人形蜘蛛の姿にある。1 体、見てきてくれ。',
                  '糸引きの人形蜘蛛は、まだ見ておらんか。', '……「操る」。そうじゃ。従えたいの願いは、裏返ると操るになる。', 'これで 8 つ。願いは、どれも裏返る。裏返らぬ願いは無い。……ならば、裏返っても手放さずにおれるか。それが、わしの最後の問いじゃ。答えは要らん。持って行け。'),
}
# 物語の依頼(村と館): 終わった後に、報告先の人が話す
TALES = {q for q in STORY if q.startswith(('manor_', 'minamo_', 'namori_', 'hisoka_', 'narikane_', 'oribe_'))}
# 地域の記録(依頼者の決定 2026-11-15: 葦の町ヨシカでしかできないこと。葦刈りアシオが開く。中身は world/Records が今のデータから作る)
RECORD_TEXT = {
    'record.mmmo.title.nocte_marsh': 'ノクト湿地の記録(葦刈りの見張りの書き付け)',
    'record.mmmo.level': 'Lv %s ・ %s',
    'record.mmmo.role.minion': '雑魚', 'record.mmmo.role.elite': '精鋭', 'record.mmmo.role.boss': '主',
    'record.mmmo.places': '出る所: %s',
    'record.mmmo.resist': '効きにくい: %s',
    'record.mmmo.drop': '素材の落とし物: %s(%s%%)',
    'record.mmmo.gear_note': '装備の落とし物は、倒した場所で決まる(場所の頁)。',
    'record.mmmo.enemies': '出る敵: %s',
    'record.mmmo.gear': '落とす装備: %s',
    'record.mmmo.part.0': '武器 %s 種', 'record.mmmo.part.1': '防具 %s 部位', 'record.mmmo.part.2': '装飾品 %s 部位',
    'record.mmmo.part_name.0': '武器', 'record.mmmo.part_name.1': '防具', 'record.mmmo.part_name.2': '装飾品',
    'record.mmmo.rarity_line': '%sの%s: %s',
    'record.mmmo.no_affix': '追加効果なし',
}
RECORD_MOVES = {
    'coffin_turtle': ('技: 噛みつき(パリィ可)/ 蓋落とし(自分の周りに印)/ 棺の檻(足元に印。遅れて閉じ込めて動けなくする)', '攻略: 噛みつきはパリィ。蓋落としと檻は印の外へ。檻の溜めの間にスキルを当てると崩れる。'),
    'lantern_heron': ('技: 突き(パリィ可)/ 惑いの灯(周りの相手が吐き気)/ 飛び退き(離れる)', '攻略: 突きはパリィ。惑いの灯は光の外へ。飛び退いた後は寄ってくるので待ち構える。'),
    'coin_loach': ('技: 噛みつき(出血。パリィ可)/ 泥吐き(遠くへ泥の弾。毒)/ 丸呑み(溜めてから跳びかかる)', '攻略: 噛みつきはパリィ。丸呑みは溜めの間に横へ避け、着地の隙を打つ。'),
    'eye_toad': ('技: 舌(引き寄せる。パリィ可)/ 跳ねつぶし(足元に印)/ 覗き込み(範囲の相手が鈍る)', '攻略: 舌はパリィ。跳ねつぶしは印の外へ。覗き込みは溜めの間に崩すか範囲の外へ。'),
    'weed_embracer': ('技: 薙ぎ(パリィ可)/ 抱きつき(捕まると長く動けない)/ 絡め草(足元に印。足が鈍る)', '攻略: 薙ぎはパリィ。抱きつきは横へ避けて隙を打つ。絡め草は印の外へ。'),
    'rotten_boatman': ('技: 棹の薙ぎ(広い扇。パリィ可)/ 錨落とし(足元に印。出血)/ 澱の渦(自分の周り。毒)', '攻略: 薙ぎはパリィ。錨は印の外へ。渦は溜めの間にスキルで崩す。'),
    'peat_walker': ('技: 殴り(パリィ可)/ 叩きつけ(前の扇に重い一撃)。体力が尽きる一撃を 1 度だけ受け流し、4 割で起き上がる', '攻略: 1 度目に倒れても気を抜かず、起き上がりに備える。叩きつけは横へ避ける。'),
    'puppet_spider': ('技: 噛みつき(毒。パリィ可)/ 引き糸(遠くから引き寄せる)/ 操り(足元に印。遅れてスタン)', '攻略: 噛みつきはパリィ。引き糸は横へ避ける。操りは印の外へ。'),
    'coin_serpent': ('技: 咬みつき・尾の薙ぎ・突進(壁でダウン)・とぐろ(円の中はスタン)・硬貨撒き・鐘の鳴き声(硬貨が破裂)・とぐろの守り・澱の吐息(毒)・魂の灯り(第二形態。凍え)・咆哮',
                     '攻略: 撒かれた硬貨から離れて鐘を避ける。とぐろは円の外へ。第二形態は正面(胸の骨の籠)が弱点。突進ととぐろの後は大きな隙。'),
    'puppet_queen': ('技: 牙(毒)・脚の薙ぎ・糸の振り子(飛びかかり)・引き糸・操り(印でスタン)・糸の網(鈍り)・人形落とし・糸の繭の守り・幕引き(第二形態。前の広い帯)・咆哮',
                     '攻略: 操りの印からはすぐ出る。振り子は着地の円の外へ。第二形態は背中(腹の劇場)が弱点。振り子と幕引きの後は大きな隙。'),
}
# ノクトの祭壇の主(依頼者の決定 2026-11-15)
RECORD_MOVES.update({
    'endless_procession': ('技: 棺の顎(パリィ可)・尾の薙ぎ(目が眩む)・起き上がりの踏みつけ・葬列の行進(長い直線。壁でダウン)・迷い火の灯籠(印が遅れて燃え、惑う)・'
                           '弔いの鈴(外の輪。近くは安全)・棺の守り・弔いの大行進(第二形態。迷い火が 3 重に降る)・咆哮',
                           '攻略: 鈴は懐へ入ってかわす。行進は横へ逃げ、壁に当てるとダウン。第二形態は正面(開いた棺の中の魂)が弱点。行進と大行進の後は大きな隙。'),
    'bell_hermit': ('技: 大鋏(出血。パリィ可)・鋏の薙ぎ(前の広い扇)・抱き込み(長いスタン)・鐘打ち(周りの円。スタン)・鐘の檻(印に鐘が落ちてスタン)・'
                    '潜って突き上げ・澱の泡(前の直線。毒)・殻にこもる・弔鐘(第二形態。内から外へ輪が順に鳴る)・咆哮',
                    '攻略: 抱き込みは正面に立たない。檻の印からはすぐ出る。弔鐘は鳴った輪の内へ戻る。第二形態は背中(崩れた鐘楼の下の腹)が弱点。潜りと弔鐘の後は大きな隙。'),
    'grudge_whale': ('技: 呑み込み(パリィ可)・尾びれの打ちつけ(後ろ)・胸びれの薙ぎ(周りの円)・恨みの銛(印に銛が刺さる。出血)・浮上と墜落(大きな円)・'
                     '鯨の歌(外の輪。近くは安全。スタン)・澱の泡の網(閉じる円。毒)・恨みの雨(第二形態。銛が 3 回降る)・咆哮',
                     '攻略: 歌は腹の下へ。泡の網は閉じる前に外へ。墜落の円は早めに出る。第二形態は背中(尾の側の傷)が弱点。墜落と恨みの雨の後は大きな隙。'),
})
for _m, (_mv, _tip) in RECORD_MOVES.items():
    RECORD_TEXT['record.mmmo.moves.' + _m] = _mv
    RECORD_TEXT['record.mmmo.tip.' + _m] = _tip
# 待機の会話に選択肢を足す人(依頼の紹介の間も「別の用事」で待機の会話へ進める)
IDLE_CHOICES = {'ashio': [('湿地の記録を見る', [], ['record:noct'], None), ('またね', [], [], None)],
                # ニガヨモの調薬所(依頼者の決定 2026-11-15): 澱薬を煎じる
                'yomogi': [('料金を聞く', [], ['ward:quote'], None), ('毒除けの澱薬を煎じてもらう', [], ['ward:poison'], None), ('血止めの澱薬を煎じてもらう', [], ['ward:bleed'], None),
                           ('気付けの澱薬を煎じてもらう', [], ['ward:stun'], None), ('またね', [], [], None)]}

IDLE = {
    'hinoe': '灯籠は、死者の行き先を照らす物です。……消えさせてはなりません。',
    'sada': '舟は、死者を運ぶ物だ。生きてる客は、そのついでだよ。',
    'ashio': '葦は刈っても、また生える。死んだ者の願いも、そうならいいのにな。……湿地の記録なら、見せてやれる。葦刈りは、高い見張り台から湿地を見て、書き付けてきたんだ。',
    'yomogi': '苦い草ほど、よく効くの。人の世も、同じかもね。……澱薬なら煎じてあげる。蛙の目玉と水草の束を 1 つずつ持っておいで。飲めば 3 分、毒か血か気絶のどれか 1 つが付かなくなる。',
    'mio': '湖の底には、昔の村が沈んでるの。網がよく引っかかるわ。',
    'kaneyoshi': '鐘は、迷った者を呼ぶ物じゃ。死者でも、生者でもな。',
    'gensai': '……わしは、ここで待っておるだけじゃ。',
    'yanagi': '屋根の上の暮らしも、慣れれば悪くないぞ。',
    'houji': '頭骨に名を描くのが、わしの仕事じゃ。名は、最後の贈り物じゃよ。',
}
CLUES = {
    'hinoe': [('quest_active:noct_call', 'ノクティアへようこそ。……お待ちしておりました。冷えた体を、温めてください。'),
              # ナモリの限定クエスト「名を描く」: 礼拝堂の名簿を見せる
              ('quest_active:namori_name_3', '名簿ですね。……舟の名と、手紙の宛名。その日の最後の舟に乗った客は、一人だけです。「トワ」。まだ、送りの灯籠を流していない名でした。墓守のホウジさんに、伝えてあげてください。')],
    'sada': [('quest_active:black_coins', '棺の亀の沼を抜けてきたのか。……硬貨の話は、船着き場で聞かせよう。')],
    'ashio': [('quest_active:ferry_lanterns', '鷺の灯を抜けてきたのか。……葦の中で、見たものの話をしよう。')],
    'yomogi': [('quest_active:bitter_remedy', '蛙の目玉は、4 つ揃ってる?……袋ごと、渡してくれればいいよ。')],
    'yanagi': [('quest_active:peat_dead', '屍人を鎮めてくれたか。……おお、無事でよかった。')],
    'houji': [('quest_active:grave_names', '浅瀬の抱き手を片付けたか。……こっちへ来て、骨堂を見ていきなされ。'), ('quest_active:dead_city_toll', '門は村の北じゃ。……墓の街の主は、強いぞ。')],
}


def build():
    lang = json.load(open(LANG, encoding='utf-8'))
    for sub in ('npcs', 'dialogues', 'quests'):
        os.makedirs(os.path.join(RPG, sub), exist_ok=True)
    for npc, (name, skin, x, y, z, yaw, role) in NPCS.items():
        lang['npc.mmmo.' + npc] = name
        _p = os.path.join(RPG, 'npcs', npc + '.json')
        _nl = os.path.exists(_p) and open(_p, 'rb').read().endswith(b'\n')   # 手で付いた末尾の改行は残す(2026-12-09: 生成元のずれ)
        with open(_p, 'w') as _f:
            json.dump(dict(skin=skin, x=x, y=y, z=z, yaw=yaw, role=role), _f, indent=2)
            if _nl: _f.write('\n')
    for q, v in STORY.items():
        name, desc, level, req, objs, ratio, turn_in = v[:7]
        lang['quest.mmmo.' + q] = name
        lang['quest.mmmo.%s.desc' % q] = desc
        json.dump(dict(level=level, requires=req, objectives=objs, exp_ratio=round(ratio * (0.21 if q in MAIN else 0.03), 3),  # 掛け直し(p4-balance.md 2026-11-15)
                       turn_in=turn_in, chapter=4 if q in MAIN else -1),
                  open(os.path.join(RPG, 'quests', q + '.json'), 'w'), indent=2, ensure_ascii=False)
    givers = {}
    # 紹介の順: メイン → 村と館の物語の依頼 → ほかのサブ(メインの紹介が、サブの紹介や後日談に塞がれないように)
    for q, v in sorted(STORY.items(), key=lambda kv: 0 if kv[0] in MAIN else 1 if kv[0] in TALES else 2):
        givers.setdefault(v[7], []).append(q)
    for npc in NPCS:
        entries, nodes = [], {}
        folk = next((f for f in FOLK_NPCS if f[0] == npc), None)
        # 用事のある人(施設の人・記録・調薬)は、依頼の紹介と待ちの間も「別の用事」で待機の会話へ進める
        more = [('別の用事', [], [], 'idle')] if folk or npc in IDLE_CHOICES else []

        def brief(q):
            entries.append((['quest_can:' + q], q + '_brief'))
            nodes[q + '_brief'] = (STORY[q][8], [], [('引き受ける', [], ['accept:' + q], None), ('今はやめておく', [], [], None)] + more)

        # 1 メインの報告
        for q, v in STORY.items():
            if v[6] == npc and q in MAIN:
                nxt = next((q2 for q2, v2 in STORY.items() if q in v2[3] and v2[7] == npc and q2 in MAIN), None)
                entries.append((['quest_ready:' + q], q + '_done'))
                nodes[q + '_done'] = (v[10], [], [('報告する', [], ['complete:' + q], q + '_thanks')])
                nodes[q + '_thanks'] = (v[11] or 'ありがとう。', [], [('話を聞く', [], [], nxt + '_brief')] if nxt else [])
        # 2 メインの紹介(サブの待ち・後日談・紹介より先。総点検 2026-11-15: 塞がれると章が進まなくなる)
        for q in givers.get(npc, []):
            if q in MAIN: brief(q)
        # 3 手がかり
        for cond, text in CLUES.get(npc, []):
            q = cond.split(':')[1]
            key = 'clue_' + q
            entries.append(([cond], key))
            entries.append((['quest_ready:' + q], key))
            nodes[key] = (text, [], [])
        # 4 待ち
        for q in givers.get(npc, []):
            entries.append((['quest_active:' + q], q + '_wait'))
            nodes[q + '_wait'] = (STORY[q][9], [], [('わかった', [], [], None)] + more if more else [])
        # 5 村と館の物語の依頼(サブ。満たした時に自動で終わる)の後日談: 報告先の人が、終わった後の話(報告の文 + お礼の文)をする。
        #   選択肢: 同じ人の続きを受けられるなら「話を聞く」、その人のほかのサブ(受けられる物だけ)、「またね」。
        #   続きを受けている間は待ち(4)、続きも終えたら続きの後日談。後日談が 2 つ重なる時は、続きのある方 → 新しい方
        subs = [q for q in givers.get(npc, []) if q not in MAIN]
        after, plain = [], []
        for q, v in STORY.items():
            if q not in TALES or v[6] != npc:
                continue
            nxt = next((q2 for q2, v2 in STORY.items() if q in v2[3] and v2[7] == npc and q2 in TALES), None)
            text = v[10] + ('\n' + v[11] if v[11] else '')
            others = [('「%s」を聞く' % STORY[q2][0], ['quest_can:' + q2], [], q2 + '_brief') for q2 in subs if q2.split('_')[0] != q.split('_')[0]]
            if nxt:
                after.append((['quest_done:' + q, 'quest_can:' + nxt], q + '_after'))
                nodes[q + '_after'] = (text, [], [('話を聞く', [], [], nxt + '_brief')] + others + [('またね', [], [], None)])
                plain.append((['quest_done:' + q, 'quest_none:' + nxt], q + '_after_plain'))
                nodes[q + '_after_plain'] = (text, [], others + [('またね', [], [], None)])
            else:
                plain.append((['quest_done:' + q], q + '_after'))
                nodes[q + '_after'] = (text, [], others + [('またね', [], [], None)])
        entries += after + plain[::-1]
        # 6 サブの紹介
        for q in givers.get(npc, []):
            if q not in MAIN: brief(q)
        if folk:
            act, text = folk[7], folk[8]
            if act == 'guild':
                choices = [('振り直しの費用を聞く', ['has_class'], ['respec_quote'], None), ('ステータスを振り直す', ['has_class'], ['respec'], None), ('またね', [], [], None)]
            elif act.startswith('market:'):
                choices = G.market_choices(act.split(':')[1], 'noct_general')
            elif act == 'skiff':
                choices = [('料金を聞く', [], ['skiff:quote'], None), ('小舟を継いでもらう', [], ['skiff:build'], None), ('やめておく', [], [], None)]
            elif act == 'ferry':
                choices = [('料金を聞く', [], ['ferry:quote'], None), ('迎え舟に乗る', [], ['ferry:ride'], None), ('やめておく', [], [], None)]
            elif act == 'bank':
                choices = [('倉庫を開く', [], ['bank'], None), ('やめておく', [], [], None)]
            elif act == 'market':
                choices = [('交易場を使う', [], ['market'], None), ('やめておく', [], [], None)]   # 交易場(2026-11-20)
            elif act.startswith('town:bestiary:'):
                choices = [('魔物の図録を見る', [], [act], None), ('やめておく', [], [], None)]   # 魔物の図録(2026-11-21)
            else:
                choices = [('品物を見る', [], [act], None), ('やめておく', [], [], None)]
            nodes['idle'] = (text, [], choices)
        else:
            nodes['idle'] = (IDLE.get(npc, '……。'), [], IDLE_CHOICES.get(npc, []))
        entries.append(([], 'idle'))
        out_nodes = {}
        for nid, (text, acts, choices) in nodes.items():
            tk = 'dialogue.mmmo.%s.%s' % (npc, nid)
            lang[tk] = text
            cs = []
            for i, (ct, when, cacts, nx) in enumerate(choices):
                ck = '%s.c%d' % (tk, i)
                lang[ck] = ct
                c = {'text': ck}
                if when: c['when'] = when
                if cacts: c['do'] = cacts
                if nx: c['next'] = nx
                cs.append(c)
            n = {'text': tk}
            if acts: n['do'] = acts
            if cs: n['choices'] = cs
            out_nodes[nid] = n
        json.dump({'entries': [{'when': w, 'node': n} for w, n in entries], 'nodes': out_nodes},
                  open(os.path.join(RPG, 'dialogues', npc + '.json'), 'w'), indent=2, ensure_ascii=False)
    os.makedirs(os.path.join(RPG, 'shops'), exist_ok=True)
    for shop, v in SHOPS.items():
        title, levels, sell, repair, books, enhance, goods = v[:7]
        extra = v[7] if len(v) > 7 else {}
        lang['shop.mmmo.' + shop] = title
        items = [dict(item='mmmo:' + it, level=lv) for lv in levels for it in extra.get('gear', G.GEAR_ITEMS)]
        items += [dict(item='mmmo:skill_book', level=lv, skill=sk) for sk, lv in books]
        items += [dict(item='mmmo:' + it, level=lv) for it, lv in goods]
        items += [dict(item='mmmo:travel_scroll', level=lv, target=t) for t, lv in extra.get('scrolls', [])]
        out = dict(items=items, sell=sell, repair=repair, enhance=enhance)
        if extra.get('identify'): out['identify'] = True
        G.write_shop_keeping(os.path.join(RPG, 'shops', shop + '.json'), out)
    lang.update(RECORD_TEXT)
    lang.update({'mmmo.ferry.quote': '迎え舟の料金は %s ヴェル。倒れた所の近くまで送る。', 'mmmo.ferry.none': '迎えに行ける所が無い(迎え舟は、死んでから 5 分の間だけ)。',
                 'mmmo.ferry.poor': 'ヴェルが足りない(%s ヴェル)。', 'mmmo.ferry.done': '迎え舟で、倒れた所の近くへ着いた(%s ヴェル)。',
                 'mmmo.skiff.quote': '小舟は、朽ちた舟の木片 %s つと %s ヴェル。', 'mmmo.skiff.planks': '朽ちた舟の木片が足りない(%s つ要る)。',
                 'mmmo.skiff.poor': 'ヴェルが足りない(%s ヴェル)。', 'mmmo.skiff.done': '朽ち舟の小舟を継いでもらった(%s ヴェル)。水の上を見て使うと浮かべられる。',
                 'item.mmmo.noct_skiff': '朽ち舟の小舟', 'entity.mmmo.noct_skiff': '朽ち舟の小舟',
                 'mmmo.ward.quote': '澱薬は、蛙の目玉 %s つと水草の束 %s つと %s ヴェル。', 'mmmo.ward.materials': '材料が足りない(蛙の目玉 %s つ・水草の束 %s つ)。',
                 'mmmo.ward.poor': 'ヴェルが足りない(%s ヴェル)。', 'mmmo.ward.done': '%s を煎じてもらった(%s ヴェル)。', 'mmmo.craft.ward': '飲むと %2$s 分、%1$s が付かない',
                 'item.mmmo.ward_poison': '毒除けの澱薬', 'item.mmmo.ward_bleed': '血止めの澱薬', 'item.mmmo.ward_stun': '気付けの澱薬',
                 'effect.mmmo.ward_poison': '状態異常耐性(毒)', 'effect.mmmo.ward_bleed': '状態異常耐性(出血)', 'effect.mmmo.ward_stun': '状態異常耐性(スタン)',
                 'mmmo.quest.time_limit': '「%s」: %s 秒のうちに終えよう。', 'mmmo.quest.time_left': '「%s」: あと %s 秒', 'mmmo.quest.time_up': '「%s」: 時間切れ。もう一度受け直そう。'})
    # 追加効果の名前だけ(値の %s と単位を除く。affix.mmmo.* から作る)
    for k, v in list(lang.items()):
        if k.startswith('affix.mmmo.'):
            lang['record.mmmo.affix.' + k[len('affix.mmmo.'):]] = re.sub(r'\s*%s(/\d*秒| 段| ランク)?', '', v).replace('(固定)', '(固定値)').strip()
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('noct npcs', len(NPCS), 'quests', len(STORY), 'shops', len(SHOPS))
    # 続けて足す物(gen_story の終わりと同じ。ここで会話と巻物屋を書き直すと消えるので: 2026-12-09 生成元のずれ)
    import gen_passives   # パッシブの書(巻物屋)
    gen_passives.main()
    import gen_town_general   # 巻物屋の品を町の雑貨へ
    gen_town_general.main()
    import gen_guild      # ギルドの掲示板とボスの依頼の会話
    gen_guild.main()
    import gen_story_ashvel   # 終章の入口(ヒノエの会話に足す)
    gen_story_ashvel.build()


if __name__ == '__main__':
    build()
