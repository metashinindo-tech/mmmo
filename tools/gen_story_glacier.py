"""第3章 グラシエ山脈の依頼と会話(P4、担当 gameplay-glacier)。文と JSON を書く(tools/gen_story.py の道具を使い、gen_story.py は変えない。ブランチの衝突を避ける)。

依頼者の決定(2026-11-14): 砦を狙う者は盗賊団の後ろ盾「硬貨の買い手」(カルムで古銭と鋳型を買い集めた者。名は出さず、灰色の外套の商人とだけ呼ぶ)。
章の終わりは「鍵は守り切るが、封印にひびが入る」。カルムの第 2 章の最後 shrine_depths(gameplay-calm。main へ未合流)の引き
「大祭殿の奥の壁に北の氷の砦の印」を受けて始まる。
- 合流の前の仮: 1 件目の先の依頼は第 1 章の最後 root_source(カルムが合流したら shrine_depths に直す)。依頼人は都グラシオンの伝令エイリク。
- メイン 7 件(7 件目は氷の砦と主)。サブは グラシエの敵を作る段で足す。施設の人(受付・店・鍛冶・銀行・鑑定)と村の商人 31 人。
使い方: python3 tools/gen_story_glacier.py
"""
from gen_new_skills import SHOP_BOOKS as NEW_BOOKS   # 新しいアクティブスキルのスキルブック(2026-11-16)
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_story as G

RPG, LANG = G.RPG, G.LANG

# NPC: 名前 → (表示名, 絵, x, y, z, 向き, 役目)。立つ所は転移地点の近くの平らな広場(GameTest glacierNpcsStandAndAreReachable)
NPCS = {
    'eirik': ('鍵守りの伝令エイリク', 'eirik', 764, 113, -3405, 90.0, 'quest'),
    'helga': ('鍵守りの団長ヘルガ', 'helga', 774, 113, -3410, 90.0, 'quest'),
    'gunnar': ('坑夫頭グンナル', 'gunnar', 304, 88, -3333, -90.0, 'quest'),
    'liv': ('網元リヴ', 'liv', 575, 74, -3077, 0.0, 'quest'),
    'sigrid': ('鍵守りの斥候シグリ', 'sigrid', 592, 86, -3562, 0.0, 'quest'),
    'dolma': ('僧院長ドルマ', 'dolma', 610, 117, -3598, 90.0, 'quest'),
    'eira': ('聖堂の司祭エイラ', 'eira', 1250, 151, -3616, 0.0, 'quest'),
}
# 施設の人(都 2 つ = 受付・店ごとの人・鍛冶・銀行・鑑定、町 = 商人と鍛冶、村 = 商人)。依頼者の決定(街のルール): 最初の町と同じ役目を規模に応じて揃える。
# 立つ所は建物の中の扉の内側(取引所の 3 人と村の商人は広場)。(名前, 表示名, x, y, z, 向き, 役目, 行い, 挨拶)
FOLK_NPCS = [('astrid', '受付のアストリッド', 720, 89, -3362, -90.0, 'guild', 'guild', 'グラシオンの冒険者ギルドへようこそ。依頼は掲示板と、わたしに聞いてください。ステータスの振り直しも承ります。'), ('bjorn', '武器屋ビョルン', 780, 89, -3366, 90.0, 'merchant', 'shop:glacion_weapon', '山の鉄で打った刃だ。寒さで折れたりはせん。'), ('ingrid', '防具屋イングリッド', 780, 89, -3355, 90.0, 'merchant', 'shop:glacion_armor', '毛皮の裏打ちの兜と鎧。雪の中でも指はかじかまないよ。'), ('ole', '商人オーレ', 780, 89, -3333, 90.0, 'merchant', 'shop:glacie_general', '山の雑貨屋だ。スキルブックとカードパックはここ。装備は専門の店へ。'), ('solveig', '薬屋ソルヴェイグ', 746, 89, -3331, 180.0, 'merchant', 'shop:glacion_potion', '凍えに効く薬もあるよ。山へ登るなら多めにね。'), ('knut', '巻物屋クヌート', 750, 89, -3328, 180.0, 'merchant', 'shop:glacion_scroll', '一度読めば、山の向こうの町へひとっ飛びだ。'), ('thorvald', '鍛冶屋トルヴァル', 679, 89, -3336, 180.0, 'smith', 'shop:glacie_smith', '鍛冶場だ。買い取り、鑑定、修理、何でも持ってきな。'), ('sigrun', '銀行員シグルン', 765, 101, -3384, 0.0, 'bank', 'bank', 'グラシオン銀行へようこそ。お預かりした品は、どの町の銀行でもお出しできます。'), ('leif', '交易場のレイフ', 754, 89, -3331, 180.0, 'market', 'market', '取引所の交易場だ。出した品は、どの都の交易場からでも見られる。'), ('ylva', '交易場のユルヴァ', 1285, 151, -3539, 180.0, 'market', 'market', '湯の都の交易場よ。売り物の値は、あなたが決めて。'), ('erland', '鑑定士エルランド', 733, 101, -3385, 0.0, 'identifier', 'shop:glacion_identify', '拾ったばかりの品は、霜の下に力を隠しておる。わしが見てやろう。'), ('maren', '受付のマーレン', 1281, 151, -3561, 0.0, 'guild', 'guild', 'フロスヴェイルの冒険者ギルドへようこそ。湯で温まってから、依頼をどうぞ。'), ('halvard', '武器屋ハルヴァルド', 1189, 151, -3561, 0.0, 'merchant', 'shop:frosvale_weapon', '氷を割る槍もあるぞ。'), ('runa', '防具屋ルーナ', 1203, 151, -3561, 0.0, 'merchant', 'shop:frosvale_armor', '湯の通りの防具屋よ。凍えた鎧は、湯気で一度温めるといいの。'), ('aslak', '商人アスラク', 1299, 151, -3561, 0.0, 'merchant', 'shop:glacie_general', '都の雑貨屋だよ。スキルブックとカードパックはここ。'), ('nils', '薬屋ニルス', 1277, 151, -3539, 180.0, 'merchant', 'shop:frosvale_potion', '薬は湯で溶くと、よく効くんだ。'), ('oddny', '巻物屋オドニー', 1281, 151, -3539, 180.0, 'merchant', 'shop:frosvale_scroll', '行き先の名を読めば、雪の道も一瞬よ。'), ('torsten', '鍛冶屋トルステン', 1313, 151, -3561, 0.0, 'smith', 'shop:glacie_smith', '鍛冶場だ。買い取りと鑑定、修理をやる。'), ('hilde', '銀行員ヒルデ', 1220, 151, -3561, 0.0, 'bank', 'bank', 'フロスヴェイル銀行へようこそ。お預かりした品は、どの町の銀行でもお出しできます。'), ('vidar', '鑑定士ヴィダル', 1298, 151, -3539, 180.0, 'identifier', 'shop:frosvale_identify', '紫水晶の窓の下なら、隠れた力もよく見える。'), ('brynja', '商人ブリニャ', 358, 88, -3357, 90.0, 'merchant', 'market:bergholm', '坑の町の店だよ。旅の装備ならお任せ。'), ('eskil', '鍛冶屋エスキル', 363, 88, -3338, 180.0, 'smith', 'shop:glacie_smith', '坑の鉄は硬い。修理ならここだ。'), ('saga', '商人サーガ', 618, 74, -3041, 90.0, 'merchant', 'market:seelinde', '湖の町の店です。氷の上でも滑らない靴もありますよ。'), ('ulf', '鍛冶屋ウルフ', 626, 74, -3029, 90.0, 'smith', 'shop:glacie_smith', '網の金具も剣も、同じ火で打つ。'), ('yrsa', '商人ユルサ', 1464, 87, -2762, 90.0, 'merchant', 'market:valme', '峠の湯の店だよ。湯上がりに、ゆっくり見ていって。'), ('stig', '鍛冶屋スティグ', 1464, 87, -2749, 90.0, 'smith', 'shop:glacie_smith', '湯気で錆びる前に、手入れしていきな。'), ('pema', '商人ペマ', 613, 117, -3599, 90.0, 'merchant', 'market:serak', '僧院の店です。旗と灯りの油と、旅の品を少し。'), ('arne', '商人アルネ', 598, 86, -3562, 0.0, 'merchant', 'market:findel', '鍵守りの野営の物資を分けてる。高いが、山の上まで運ぶのは骨なんだ。'), ('toke', '商人トーケ', 1318, 90, -3899, 90.0, 'merchant', 'market:isholt', '洞の中の店だよ。氷柱が落ちてこない所に品を置いてる。'), ('altan', '商人アルタン', 1544, 122, -3255, 0.0, 'merchant', 'market:tarun', '天幕の市へようこそ。山羊の毛の品が自慢だ。'), ('gerd', '商人ゲルド', 1119, 230, -2733, 0.0, 'merchant', 'market:kaldra', '狼煙の村の店だ。見張りの合間に売ってる。')]
# グラシエの町でしかできないこと(依頼者の決定 2026-11-15。economy/GlacieTownServices)。立つ所は広場(湯守は足湯の脇)
FOLK_NPCS += [('haldis', '湯守ハルディス', 1447, 87, -2806, -90.0, 'merchant', 'glacie_town:spa', '峠の湯は、山の熱がそのまま湧いてるんだ。浸かれば凍えた体もほどける。一刻に一度、ゆっくりおいき。'),
              ('vera', '湖の記録係ヴェーラ', 575, 74, -3075, 0.0, 'merchant', 'glacie_town:bestiary', '山で見た魔物と、落とし物を全部書き留めてるの。網元の娘の道楽よ。見ていく?'),
              ('brand', '炉番ブラント', 303, 88, -3337, -90.0, 'smith', 'glacie_town:smelt', '要らねえ装備は炉で溶かしてやる。強化石と鉄に戻るぞ。')]
GLACIE_TOWN = {'spa': [('湯に浸かる', [], ['glacie_town:spa'], None), ('やめておく', [], [], None)],
               'bestiary': [('魔物の図録を見る', [], ['glacie_town:bestiary'], None), ('やめておく', [], [], None)],
               'smelt': [('手に持った装備を溶かす', [], ['glacie_town:smelt'], None), ('やめておく', [], [], None)]}
for _f in FOLK_NPCS:
    NPCS[_f[0]] = (_f[1], _f[0], _f[2], _f[3], _f[4], _f[5], _f[6])
G.NPCS.update(NPCS)

# 店: 町のレベルのノーマル装備(都は店ごとに人、町と村は商人の会話から選ぶ)。巻物の行き先はグラシエの他の町と村
LEVEL = {'glacion': 30, 'frosvale': 34, 'bergholm': 30, 'seelinde': 32, 'valme': 34, 'findel': 32, 'serak': 34, 'isholt': 36, 'tarun': 34, 'kaldra': 38}
MARKETS = {'glacion': ('グラシオン', [30, 33, 36, 39]), 'frosvale': ('フロスヴェイル', [32, 35, 38, 40]), 'bergholm': ('ベルグホルム', [30, 32]),
           'seelinde': ('ゼーリンデ', [32, 34]), 'valme': ('ヴァルメ', [34, 36]), 'findel': ('フィンデル', [32, 34]), 'serak': ('セラク', [34, 36]),
           'isholt': ('イスホル', [36, 38]), 'tarun': ('タルン', [34, 36]), 'kaldra': ('カルドラ', [38, 40])}
SHOPS = {
    'glacie_general': ('山の雑貨', [], False, False, [('revive', 30)] + NEW_BOOKS['glacie_general'], False, [('card_pack', 35)]),
    'glacie_smith': ('山の鍛冶場', [], True, True, [], True, [], dict(identify=True)),
    'glacion_identify': ('グラシオンの鑑定所', [], False, False, [], False, [], dict(identify=True)),
    'frosvale_identify': ('フロスヴェイルの鑑定所', [], False, False, [], False, [], dict(identify=True)),
}
for _m, (_name, _levels) in MARKETS.items():
    _dests = [t for t in LEVEL if t != _m]
    SHOPS[_m + '_weapon'] = (_name + 'の武器屋', _levels, False, False, [], False, [], dict(gear=G.WEAPONS))
    SHOPS[_m + '_armor'] = (_name + 'の防具屋', _levels, False, False, [], False, [], dict(gear=G.ARMORS))
    SHOPS[_m + '_potion'] = (_name + 'の薬屋', [], False, False, [], False, [(b, lv) for lv in _levels for b in G.BREWS])
    SHOPS[_m + '_scroll'] = (_name + 'の巻物屋', [], False, False, [], False, [], dict(scrolls=[(d, LEVEL[d]) for d in _dests]))
talk, reach, kill = G.talk, G.reach, None


def kill_at(mob, n, x, z, r):
    return dict(type='kill', target='mmmo:' + mob, count=n, x=x, z=z, radius=r)


# 狩場(グラシエ。WorldLayout.GLACIE_ZONES と同じ)。サブの目的地の中心と半径
Z = {'bergholm_slopes': (500, -3350), 'west_ridge': (300, -3100), 'lake_hills': (700, -2850), 'glacion_east': (1000, -3250), 'pass_fields': (1250, -3050),
     'valme_moor': (1400, -2900), 'south_ridge': (1500, -2650), 'tarun_flats': (1550, -3100), 'frost_plateau': (1150, -3400), 'north_plateau': (1400, -3650),
     'isholt_fields': (1300, -3800), 'north_cols': (350, -3850)}


def kill(mob, n, zone):
    x, z = Z[zone]
    return kill_at(mob, n, x, z, 55)


def deliver(item, n, zone):
    x, z = Z[zone]
    return dict(type='deliver', target='mmmo:' + item, count=n, x=x, z=z, radius=55)


MAIN = ['glacie_call', 'coin_buyer', 'burned_village', 'monastery_watch', 'three_keys', 'climb_route', 'ice_fortress_key']
# 依頼: 名前 → (表示名, 説明, 目安のレベル, 先の依頼, 目標, 経験値の割合, 報告先, 依頼人, 頼む文, 待つ文, 報告の文, お礼の文)
STORY = {
    'glacie_call': ('北の砦の印', '東のグラシエ山脈へ向かい、谷を塞ぐ城塞都市グラシオンの広場の奥で、鍵守りの団長ヘルガに会おう。\n街道を東へ進めば、山脈の入口の都に着く。', 30, ['root_source'],
                    [reach('glacion', 750, -3350, 30), talk('helga')], 1.0, 'helga', 'eirik',
                    '南の遺跡で、北の氷の砦の印を見た者がいると聞いた。……わたしは鍵守りの伝令。山の砦と、そこに封じた鍵を代々守る騎士団だ。団長が、腕の立つ者を探している。',
                    '団長ヘルガは広場の奥、城へ上がる石段の下におられる。', '', ''),
    'coin_buyer': ('硬貨の買い手', '山の町で、灰色の外套の商人の話を聞こう。西の坑の町ベルグホルムの坑夫頭グンナル、南西の氷湖の町ゼーリンデの網元リヴ。聞いたことは団長ヘルガへ。', 31, ['glacie_call'],
                   [talk('gunnar'), talk('liv')], 1.1, 'helga', 'helga',
                   'よく来てくれた。……この冬、山に盗賊が増えた。南の荒野の連中だ。古い硬貨で道案内を買い、砦への道を嗅ぎ回っている。その硬貨を配っている者がいる。灰色の外套の商人だ。坑の町と湖の町で見たという者がいる。話を聞いてきてくれ。',
                   'ベルグホルムは都の西の高原、ゼーリンデは南の峰の向こうの氷湖の岸だ。湖へは都の南の台地から岩の切り通しを抜けて行く。',
                   '……古い硬貨で地図を買い、湖の渡しで砦の噂を聞いて回った、か。間違いない。その商人は、砦の鍵を狙っている。',
                   '盗賊は北西の谷へ向かったらしい。雪に埋もれた廃村のあたりだ。'),
    'burned_village': ('焼かれた廃村', '北西の谷の雪の廃村フィンデルを調べよう。凍った井戸と、倒れた見張り塔を見て、村の東の鍵守りの野営にいる斥候シグリに伝えよう。', 33, ['coin_buyer'],
                       [reach('findel_well', 570, -3570, 5), reach('findel_tower', 588, -3545, 5), talk('sigrid')], 1.1, 'sigrid', 'helga',
                       'フィンデルは、砦へ登る道の麓の村だった。冬の初めに焼かれ、今は雪の下だ。斥候のシグリが野営を張っている。井戸と、倒れた見張り塔を見て、シグリと話してくれ。',
                       'フィンデルは都の北西の谷、廃村の東の外れに鍵守りの白い天幕がある。',
                       '井戸の氷に、古い硬貨が何枚も閉じ込められていた?見張り塔の根元にも……。硬貨で願いを預けて、火を放ったんだ。砦の結界を、外から削るつもりだったのかもしれない。',
                       '足跡は、崖の僧院の方へ続いている。僧院長に知らせないと。'),
    'monastery_watch': ('崖の僧院', '廃村の野営の東の石段を登り、崖の僧院セラクの僧院長ドルマに会い、一番上の瞑想の塔から砦を見よう。', 34, ['burned_village'],
                        [talk('dolma'), reach('serak_tower', 692, -3638, 6)], 1.2, 'dolma', 'sigrid',
                        '僧院は、砦と麓をつなぐ最後の場所だ。僧院長ドルマは、砦の鍵と砦の主のことを一番よく知っている。石段は野営の東から登れる。',
                        '石段は長い。崖の棚を一つずつ登れば、僧院の門に着く。',
                        '……塔から砦が見えましたか。頂の砦には、鍵守りと契った氷背の大猿の王が眠っています。王は封印そのものを守る。だが、硬貨に込められた願いは冷気を濁らせる。王の眠りが浅くなっているのです。',
                        '鍵のことは、フロスヴェイルの聖堂の記録に残っています。司祭エイラを訪ねなさい。'),
    'three_keys': ('三本の鍵', '寒冷の都フロスヴェイルの氷の聖堂へ行き、司祭エイラに会い、聖堂の奥の祭壇を見よう。', 35, ['monastery_watch'],
                   [talk('eira'), reach('frosvale_altar', 1250, -3616, 4)], 1.2, 'eira', 'dolma',
                   '封印の鍵は三本。そのうちの一本が、この山の砦にあります。残りの二本のことは、フロスヴェイルの聖堂の記録にしか残っていません。司祭エイラなら読めるでしょう。',
                   'フロスヴェイルは都グラシオンの東の門から、山の肩を登った先の都です。聖堂は広場の北。',
                   '……祭壇の記録の、残り二本の鍵の在りかの行が、削り取られていました。削ったのは、灰色の外套の商人。先月、祈りに来たふりをして……。あの者は、三本とも集めるつもりです。',
                   '砦へ登る道は、僧院の上から崖を削った細道です。団長ヘルガに伝えてください。'),
    'climb_route': ('砦への登攀', '崖の僧院の一番上の棚から、つづら折りの細道と二つの吊り橋を越えて、氷の砦の門まで登ろう。門の様子を団長ヘルガに伝えよう。', 37, ['three_keys'],
                    [reach('fortress_gate', 705, -3688, 5)], 1.3, 'helga', 'eira',
                    '団長に知らせを送りました。……あなたは、先に砦の門を見てきてください。僧院の一番上の棚の東から、崖を削った道が頂へ続いています。',
                    '吊り橋は二つ。最後は氷河の上を渡って、門の前の裂け目を越えます。',
                    '門の鉄格子が、内から上げられていた?……鍵守りの誰かが、手引きをしたのか。いや、今は詮索より先だ。砦の主が目を覚ます前に、鍵の間へ。',
                    '支度が整ったら、砦の奥の封印の間へ行ってくれ。'),
    # 主を氷晶の飛竜 → 氷背の大猿の王(依頼者の指示 2026-11-22: 飛竜はレイドのボスにしたので、ダンジョンには代わりのボス。報告の会話はそのまま)
    'ice_fortress_key': ('氷の砦の鍵', '氷の砦の前庭から地下へ下り、奥の主の間で狂った氷背の大猿の王を鎮めて、封印の間の鍵を守り、団長ヘルガに報告しよう。', 40, ['climb_route'],
                         [reach('ice_fortress', 705, -3707, 10), kill_at('ice_ape_king', 1, 711, -3774, 17)], 1.5, 'helga', 'helga',
                         '砦の地下で、氷背の大猿の王が暴れている。封印の間の扉には、灰色の外套の手下が押し寄せたらしい。……鍵を、頼む。',
                         '砦の前庭から石段で地下へ。中庭、回廊、大広間を抜けた奥が主の間だ。',
                         '大猿の王は鎮まり、鍵は守られた……。だが封印の氷に、ひびが入った。ひびの奥から聞こえたのは、南の湿地の、死者の都の方角からの声だという。灰色の外套の商人は、逃げた。',
                         '残り二本の鍵を、あの商人より先に見つけねばならない。南の湿地へ……。'),
    # ---- サブ(20)。満たしたその場で完了。依頼人: アストリッド 3・グンナル 2・リヴ 2・シグリ 2・ドルマ 2・エイラ 2・マーレン 2・ユルサ 2・アルタン 2・トーケ 1
    'glacion_wolves': ('街道の霜牙狼', '都の西の坑の町への坂で、霜牙狼を 6 体倒そう。倒し終えたその場で完了。\n群れは横に回り込む。壁を背にして 1 体ずつ。', 30, ['glacie_call'],
                       [kill('frost_wolf', 6, 'bergholm_slopes')], 0.7, 'astrid', 'astrid',
                       'グラシオンのギルドへようこそ。西の坑の町へ下りる坂で、霜牙狼の群れが荷車を襲っています。6 体、お願いできますか?', '坂は都の西の門の先です。背の氷の牙は硬いので、横腹を狙ってください。',
                       'ありがとうございます!荷車がまた通れます。', ''),
    'ibex_horns': ('氷角の納品', '坑の町への坂の氷角の岩羊から氷角を 3 本集めよう。揃ったその場で納めて完了。\n頭を下げたら突進。横へ避けて、止まった後に。', 31, ['glacion_wolves'],
                   [deliver('ibex_horn', 3, 'bergholm_slopes')], 0.7, 'astrid', 'astrid',
                   '鍛冶屋さんから、氷角の注文です。溶けない氷の角は、盾の縁に使うそうです。坑の町への坂で 3 本、集められますか?', '岩羊は坂の岩場にいます。',
                   '溶けないんですね、本当に……。鍛冶屋さんに届けます。', ''),
    'east_road_watch': ('東の街道', '都の東の街道で、雪豹を 3 体と霜牙狼を 3 体倒そう。倒し終えたその場で完了。', 33, ['ibex_horns'],
                        [kill('snow_leopard', 3, 'glacion_east'), kill('frost_wolf', 3, 'glacion_east')], 0.8, 'astrid', 'astrid',
                        '東の門から寒冷の都へ向かう街道で、雪豹と狼が旅人を待ち伏せています。3 体ずつ、減らしてください。', '雪豹は尾の氷の鞭を振ります。尾を上げたら下がって。',
                        '街道の見回りの方からも、お礼が届いています。', ''),
    'miners_meat': ('坑夫の飯', '岩羊の肉を 5 つ集めよう。揃ったその場で納めて完了。坑の町への坂の岩羊が落とす。', 31, ['coin_buyer'],
                    [deliver('mountain_meat', 5, 'bergholm_slopes')], 0.7, 'gunnar', 'gunnar',
                    '坑道に入る前は、腹に脂を入れねえと寒さで動けねえ。岩羊の肉を 5 つ、分けてくれねえか。町の東の坂にいる。', '岩羊は群れで坂を下りてくる。',
                    'これで若いのも、もう一度坑に入れる。', ''),
    'old_mine_worm': ('廃坑の大蟲', '坑の町の奥の廃坑の一番奥で、氷河喰らいを鎮めよう。倒し終えたその場で完了。\n地面に潜ったら、足元の印から離れよう。浮き上がった直後の頭が弱点。', 36, ['miners_meat'],
                      [kill_at('glacier_worm', 1, 415, -3180, 20)], 1.1, 'gunnar', 'gunnar',
                      '古い坑道の奥で、氷河を掘る大蟲が目を覚ました。掘り起こしたのは俺たちだ。……頼む、あいつを鎮めてくれ。', '廃坑は町の奥の坑口からだ。広間を 2 つ抜けた先に、大蟲の巣がある。',
                      '静かになった……。坑に、また鶴嘴の音が戻る。', ''),
    'lake_sprites': ('湖の灯', '氷湖の町の南東の丘で、霜の精を 5 体倒そう。倒し終えたその場で完了。\n精が光を集めたら、弾ける前に離れよう。', 32, ['coin_buyer'],
                     [kill('frost_sprite', 5, 'lake_hills')], 0.7, 'liv', 'liv',
                     '夜になると、湖の上に霜の精が集まって、氷の穴を凍らせてしまうの。網が下ろせない。丘の 5 体、追い払ってくれる?', '精は町の南東の丘に出るわ。',
                     'これで今夜は網が下ろせる。ありがとう。', ''),
    'frost_petals': ('霜の花弁', '霜の精から霜の花弁を 4 つ集めよう。揃ったその場で納めて完了。都の西の尾根にも精がいる。', 32, ['lake_sprites'],
                     [deliver('frost_petal', 4, 'west_ridge')], 0.7, 'liv', 'liv',
                     '霜の花弁を網の浮きに縫うと、氷の下でも魚が寄ってくるの。都の西の尾根の精から、4 つ集めてきて。', '西の尾根は、坑の町の南よ。',
                     'きれい……。これで春まで網がもつわ。', ''),
    'pass_hunters': ('峠の雇われ', '都の東の峠道で、鍵狩りを 5 体倒そう。倒し終えたその場で完了。\n鉤を振りかぶったら、引き寄せられる前に横へ。', 34, ['burned_village'],
                     [kill('key_hunter', 5, 'pass_fields')], 0.8, 'sigrid', 'sigrid',
                     '峠道に、灰色の外套の商人に雇われた鍵狩りが居座っている。砦への道を探しているんだ。5 人、止めてくれ。', '峠道は都の東、湯の町への途中だ。',
                     '峠の見張りを増やす。……雇い主は、まだ姿を見せない。', ''),
    'buyer_coins': ('買い手の硬貨', '鍵狩りから買い手の硬貨を 4 枚集めよう。揃ったその場で納めて完了。', 34, ['pass_hunters'],
                    [deliver('buyer_coin', 4, 'pass_fields')], 0.8, 'sigrid', 'sigrid',
                    '鍵狩りの懐には、決まって同じ古い硬貨がある。4 枚集めてくれ。どこで鋳られた物か、調べたい。', '峠道の鍵狩りが持っている。',
                    '……目の紋だ。廃村の井戸の氷の中のと、同じ硬貨だ。', ''),
    'moor_leopards': ('雪原の雪豹', '都の東の雪原で、雪豹を 4 体倒そう。倒し終えたその場で完了。', 35, ['monastery_watch'],
                      [kill('snow_leopard', 4, 'glacion_east')], 0.8, 'dolma', 'dolma',
                      '都へ下りる巡礼が、東の雪原で雪豹に襲われました。雪豹は本来、人を避けるはずなのに……。4 体、退けてください。', '雪原は都グラシオンの東です。',
                      '巡礼の道が戻りました。旗に、あなたの名を書いておきましょう。', ''),
    'leopard_pelts': ('僧の外套', '雪豹から雪豹の毛皮を 3 枚集めよう。揃ったその場で納めて完了。東の雪原の雪豹が落とす。', 35, ['moor_leopards'],
                      [deliver('leopard_pelt', 3, 'glacion_east')], 0.8, 'dolma', 'dolma',
                      '塔の上は、夜の風が刃のようです。若い僧の外套に、雪豹の毛皮を 3 枚、裏打ちしたいのです。東の雪原にも雪豹がいます。', '雪原は、都グラシオンの東です。',
                      '温かい……。これで、夜の見張りも続けられます。', ''),
    'keeper_shards': ('鍵の欠片', '北の台地の凍った鍵守りから封印の鍵の欠片を 3 つ集めよう。揃ったその場で納めて完了。\n鍵守りの盾の構えは、横か後ろから。', 37, ['three_keys'],
                      [deliver('seal_key_shard', 3, 'north_plateau')], 0.9, 'eira', 'eira',
                      '北の台地で、昔の鍵守りが氷のまま歩いているそうです。その胸の欠片は、封印の鍵の写し。削られた記録の手がかりになるかもしれません。3 つ、持ってきてください。', '北の台地は、聖堂の都の北東です。',
                      '……欠片の刻印が、記録の削られた行と同じ形です。読めるかもしれない。', ''),
    'cols_keepers': ('北の台地の鍵守り', '北の台地で、凍った鍵守りを 4 体と鍵狩りを 4 体倒そう。倒し終えたその場で完了。', 39, ['keeper_shards'],
                     [kill('frozen_keeper', 4, 'north_plateau'), kill('key_hunter', 4, 'north_plateau')], 1.0, 'eira', 'eira',
                     '欠片の刻印は、北の台地を指していました。鍵狩りも、もう台地へ入っています。凍った鍵守りと鍵狩りを、4 体ずつ退けてください。', '北の台地は、聖堂のすぐ東です。',
                     '台地の鍵守りは、眠りに戻りました。……鍵狩りより先に、刻印を読み解かないと。', ''),
    'plateau_apes': ('台地の大猿', '聖堂の都の西の霜の台地で、氷背の大猿を 3 体倒そう。倒し終えたその場で完了。\n背の氷を叩きつけたら、跳ねた氷の欠片に注意。', 37, ['three_keys'],
                     [kill('ice_ape', 3, 'frost_plateau')], 0.9, 'maren', 'maren',
                     'フロスヴェイルのギルドへようこそ。西の霜の台地で、大猿が湯を運ぶ橇を壊しています。3 体、お願いできますか?', '台地は都の西の門の先です。',
                     '橇がまた通れます。お湯が冷めずに届きますね。', ''),
    'ape_ice': ('大猿の背氷', '氷背の大猿から大猿の背氷を 3 つ集めよう。揃ったその場で納めて完了。', 37, ['plateau_apes'],
                [deliver('ape_ice', 3, 'frost_plateau')], 0.9, 'maren', 'maren',
                '大猿の背氷は、湯の通りの氷室に使うと夏まで溶けないそうです。霜の台地の大猿から、3 つ集めてください。', '大猿は台地の岩陰に群れています。',
                'ずっしり重い……。氷室の方も喜びます。', ''),
    'ridge_ibex': ('湯治場の守り', '湯の町の南の尾根で、氷角の岩羊を 5 頭倒そう。倒し終えたその場で完了。', 35, ['coin_buyer'],
                   [kill('ice_ibex', 5, 'south_ridge')], 0.8, 'yrsa', 'yrsa',
                   '南の尾根の岩羊が、湯の湧く所まで下りてきて、湯船の縁を角で割っちまうんだよ。5 頭、追い返してくれないかい。', '尾根は町の南。岩羊は崖の上から跳んでくるよ。',
                   'これで湯船も直せる。湯上がりの一杯、おまけしとくよ。', ''),
    'spring_meat': ('湯上がりの串', '岩羊の肉を 4 つ集めよう。揃ったその場で納めて完了。南の尾根の岩羊が落とす。', 35, ['ridge_ibex'],
                    [deliver('mountain_meat', 4, 'south_ridge')], 0.8, 'yrsa', 'yrsa',
                    '湯治の客に、焼いた串を出したくてね。岩羊の肉を 4 つ、頼めるかい。', '南の尾根の岩羊だよ。',
                    'いい脂だ。湯気の中で焼くと、たまらないよ。', ''),
    'tarun_wolves': ('天幕の市の狼', '天幕の市の南の平原で、霜牙狼を 6 体倒そう。倒し終えたその場で完了。', 35, ['coin_buyer'],
                     [kill('frost_wolf', 6, 'tarun_flats')], 0.8, 'altan', 'altan',
                     '夜になると、狼が山羊の囲いを狙ってくる。6 頭、減らしてくれないか。市の南の平原にいる。', '平原は市の南だ。群れの頭から狙え。',
                     '山羊も、ようやく眠れる。', ''),
    'tarun_captain': ('市を狙う隊長', '天幕の市の南の平原で、鍵狩りの隊長を 1 体と鍵狩りを 4 体倒そう。倒し終えたその場で完了。\n隊長が角笛を吹いたら、呼ばれた鍵狩りを先に。', 36, ['burned_village', 'tarun_wolves'],
                      [kill('hunter_captain', 1, 'tarun_flats'), kill('key_hunter', 4, 'tarun_flats')], 1.0, 'altan', 'altan',
                      '鍵狩りの隊長が、市の外れに陣を張った。古い硬貨で、うちの売り子から砦への道を聞き出そうとしている。追い払ってくれ。', '隊長は大剣を振る。大振りの後が隙だ。',
                      '陣は空になった。……硬貨は、川へ捨てたよ。あんな物で道は売れない。', ''),
    # ---- 村の限定のレシピ(5。依頼者の決定 2026-11-15: カルム・エルダと同じ型。終えると調理台でその料理が作れる)
    'recipe_serak': ('僧院のバター茶', '霜の花弁を 3 つと雪割草を 3 つ集めよう。揃ったその場で納めて完了。\n終えると、調理台で「僧院のバター茶」が作れる(最大マナ)。', 34, ['glacie_call'],
                     [deliver('frost_petal', 3, 'west_ridge'), deliver('snow_herb', 3, 'west_ridge')], 0.8, 'pema', 'pema',
                     '塔の上の見張りに、温かい茶を届けたいの。霜の花弁で香りを付けて、雪割草を煮出すのが僧院のやり方。材料を集めてくれたら、作り方を教えるわ。', '霜の花弁は都の西の尾根の霜の精。雪割草は雪の野に咲いているわ。',
                     'いい香り……。作り方を書いておいたわ。調理台で作れるはずよ。', ''),
    'recipe_findel': ('野営の鍋', '岩羊の肉を 3 つと樅の木材を 2 本集めよう。揃ったその場で納めて完了。\n終えると、調理台で「野営の鍋」が作れる(最大HP)。', 32, ['glacie_call'],
                      [deliver('mountain_meat', 3, 'bergholm_slopes'), deliver('fir_timber', 2, 'bergholm_slopes')], 0.8, 'arne', 'arne',
                      '鍵守りの野営では、樅の薪でとろ火にかけた岩羊の鍋を食う。冷えた体には何よりだ。肉と薪を集めてくれたら、鍋の作り方を教えてやる。', '岩羊は坑の町への坂、樅の切り株は山のあちこちにある。',
                      'これだけあれば一冬もつ。作り方はこうだ。調理台で作れるぞ。', ''),
    'recipe_isholt': ('氷室の燻し肉', '大猿の背氷を 2 つと岩羊の肉を 3 つ集めよう。揃ったその場で納めて完了。\n終えると、調理台で「氷室の燻し肉」が作れる(受ける傷の軽減)。', 36, ['glacie_call'],
                      [deliver('ape_ice', 2, 'isholt_fields'), deliver('mountain_meat', 3, 'isholt_fields')], 0.8, 'toke', 'toke',
                      '洞の奥の氷室で、肉を燻してから凍らせるんだ。大猿の背氷なら、氷室が夏までもつ。肉と一緒に集めてくれ。', '大猿も雪豹も、村の南の野にいる。雪豹も肉を落とす。',
                      'これで氷室が使える。燻し方を教えるよ。調理台で作れる。', ''),
    'recipe_tarun': ('天幕の香草チーズ', '霜の牙を 3 つと雪割草を 2 つ集めよう。揃ったその場で納めて完了。\n終えると、調理台で「天幕の香草チーズ」が作れる(クリティカル倍率)。', 34, ['glacie_call'],
                     [deliver('frost_fang', 3, 'tarun_flats'), deliver('snow_herb', 2, 'tarun_flats')], 0.8, 'altan', 'altan',
                     '山羊の乳を固めて、雪割草で巻くのがうちのチーズだ。狼の牙は、乳を固める石の代わりに沈める。牙と草を集めてくれたら、作り方を教えよう。', '霜牙狼は市の南の平原に群れている。',
                     'いい牙だ。作り方はこれだ。調理台で作れる。', ''),
    'recipe_kaldra': ('狼煙番の辛い干し肉', '岩羊の肉を 4 つと雪割草を 2 つ集めよう。揃ったその場で納めて完了。\n終えると、調理台で「狼煙番の辛い干し肉」が作れる(クリティカル率)。', 38, ['glacie_call'],
                      [deliver('mountain_meat', 4, 'south_ridge'), deliver('snow_herb', 2, 'south_ridge')], 0.8, 'gerd', 'gerd',
                      '見張りは眠気との戦いだ。辛い干し肉を噛めば目が覚める。肉と、辛みに使う雪割草の根を集めてくれたら、作り方を教えてやる。', '岩羊は南の尾根にいる。',
                      'これで一晩中見張れる。作り方はこうだ。調理台で作れるぞ。', ''),
    'isholt_apes': ('洞の入口', '氷の洞の村の南の野で、氷背の大猿を 3 体と雪豹を 3 体倒そう。倒し終えたその場で完了。', 39, ['three_keys'],
                    [kill('ice_ape', 3, 'isholt_fields'), kill('snow_leopard', 3, 'isholt_fields')], 1.0, 'toke', 'toke',
                    '洞の入口の野に、大猿と雪豹が居着いちまった。品を運ぶ橇が出せない。3 体ずつ、頼む。', '野は村の南だ。大猿の叩きつけは、氷柱より重い。',
                    '橇が出せる。洞の中の店も、これで品が揃う。', ''),
}
IDLE = {
    'eirik': '鍵守りは、山の砦と鍵を代々守ってきた。',
    'helga': '山は人を選ぶ。だが、選ばれた者は裏切らない。',
    'gunnar': '坑道の奥は、冬でも暖かい。火の匂いがするがな。',
    'liv': '氷の下の魚は、春まで眠ってる。網は、氷の穴から下ろすの。',
    'sigrid': '雪は足跡を隠すが、硬貨は隠さない。',
    'dolma': '旗は、風に願いを預ける印です。硬貨とは違う。',
    'eira': '聖堂の氷は、溶けない祈りの形です。',
}
CLUES = {
    'gunnar': [('quest_active:coin_buyer', '灰色の外套の商人か。古い硬貨で、砦へ登る道の地図を買っていった。うちの若いのが、その硬貨で酒を飲んだよ。翌朝から、ぼうっとしてな。')],
    'liv': [('quest_active:coin_buyer', 'ええ、見たわ。渡しの船に古い硬貨を払って、砦の主のことばかり聞いていった。氷の湖を見て、「鍵はあの山の上か」って。')],
}


def build():
    lang = json.load(open(LANG, encoding='utf-8'))
    for sub in ('npcs', 'dialogues', 'quests'):
        os.makedirs(os.path.join(RPG, sub), exist_ok=True)
    for npc, (name, skin, x, y, z, yaw, role) in NPCS.items():
        lang['npc.mmmo.' + npc] = name
        json.dump(dict(skin=skin, x=x, y=y, z=z, yaw=yaw, role=role), open(os.path.join(RPG, 'npcs', npc + '.json'), 'w'), indent=2)
    for q, v in STORY.items():
        name, desc, level, req, objs, ratio, turn_in = v[:7]
        lang['quest.mmmo.' + q] = name
        lang['quest.mmmo.%s.desc' % q] = desc
        json.dump(dict(level=level, requires=req, objectives=objs, exp_ratio=round(ratio * (0.21 if q == 'ice_fortress_key' else 0.26 if q in MAIN else 0.05), 3),  # 掛け直し(p4-balance.md 2026-11-15)
                       turn_in=turn_in, chapter=3 if q in MAIN else -1),
                  open(os.path.join(RPG, 'quests', q + '.json'), 'w'), indent=2, ensure_ascii=False)
    givers = {}
    for q, v in STORY.items():
        givers.setdefault(v[7], []).append(q)
    for npc in NPCS:
        entries, nodes = [], {}
        for q, v in STORY.items():
            if v[6] == npc and q in MAIN:
                nxt = next((q2 for q2, v2 in STORY.items() if q in v2[3] and v2[7] == npc), None)
                entries.append((['quest_ready:' + q], q + '_done'))
                nodes[q + '_done'] = (v[10], [], [('報告する', [], ['complete:' + q], q + '_thanks')])
                nodes[q + '_thanks'] = (v[11] or 'ありがとう。', [], [('話を聞く', [], [], nxt + '_brief')] if nxt else [])
        for cond, text in CLUES.get(npc, []):
            q = cond.split(':')[1]
            key = 'clue_' + q
            entries.append(([cond], key))
            entries.append((['quest_ready:' + q], key))
            nodes[key] = (text, [], [])
        for q in givers.get(npc, []):
            entries.append((['quest_active:' + q], q + '_wait'))
            nodes[q + '_wait'] = (STORY[q][9], [], [])
        for q in givers.get(npc, []):
            entries.append((['quest_can:' + q], q + '_brief'))
            nodes[q + '_brief'] = (STORY[q][8], [], [('引き受ける', [], ['accept:' + q], None), ('今はやめておく', [], [], None)])
        folk = next((f for f in FOLK_NPCS if f[0] == npc), None)
        if folk:
            act, text = folk[7], folk[8]
            if act == 'guild':
                choices = [('振り直しの費用を聞く', ['has_class'], ['respec_quote'], None), ('ステータスを振り直す', ['has_class'], ['respec'], None), ('またね', [], [], None)]
            elif act.startswith('market:'):
                choices = G.market_choices(act.split(':')[1], 'glacie_general')
            elif act == 'bank':
                choices = [('倉庫を開く', [], ['bank'], None), ('やめておく', [], [], None)]
            elif act == 'market':
                choices = [('交易場を使う', [], ['market'], None), ('やめておく', [], [], None)]   # 交易場(2026-11-20)
            elif act.startswith('glacie_town:'):
                choices = GLACIE_TOWN[act.split(':')[1]]
            else:
                choices = [('品物を見る', [], [act], None), ('やめておく', [], [], None)]
            nodes['idle'] = (text, [], choices)
        else:
            nodes['idle'] = (IDLE.get(npc, '……。'), [], [])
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
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('glacier npcs', len(NPCS), 'quests', len(STORY), 'shops', len(SHOPS))
    # 続けて足す物(gen_story の終わりと同じ。ここで会話と巻物屋を書き直すと消えるので: 2026-12-09 生成元のずれ)
    import gen_passives   # パッシブの書(巻物屋)
    gen_passives.main()
    import gen_town_general   # 巻物屋の品を町の雑貨へ
    gen_town_general.main()
    import gen_guild      # ギルドの掲示板とボスの依頼の会話
    gen_guild.main()


if __name__ == '__main__':
    build()
