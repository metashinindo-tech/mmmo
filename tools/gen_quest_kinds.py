#!/usr/bin/env python3
"""集めて届けるだけだった依頼 30 件を、3 種類に作り替える(依頼者の決定 2026-12-24「全部」)。

  荷運び haul    荷を受け取って運ぶ。打たれるたびに荷が 1 つ割れる(場面 quest/Scenes)
  嘘つき answer  3 人の話を聞いて、嘘をついた 1 人を当てる(会話 npc/DialogueRunner)
  選ぶ  choose   2 通りの品のどちらかを渡す。渡した方で、もらえる物が変わる
  1. python3 tools/gen_quest_kinds.py --plan   荷運びの道の表を tools/quest_scenes_plan.json に書く(gen_quest_scenes.py の表と同じ所。焼いた後で git checkout で戻す)
  2. ./gradlew runGameTestServer -PbakeScenes
  3. python3 tools/gen_quest_kinds.py --take   焼いた道を tools/quest_kinds_baked.json に写す
  4. python3 tools/gen_quest_kinds.py          依頼・場面・会話・文を書く
"""
import json, os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')
PLAN, BAKED, MINE = (os.path.join(ROOT, 'tools', n) for n in ('quest_scenes_plan.json', 'quest_scenes_baked.json', 'quest_kinds_baked.json'))

# 荷運び: to = 荷のある狩場、length = 道のり、block = 荷の見た目
HAUL = {
    'shiosaki_gel': dict(to=(-420, 380), length=130, mobs=['meadow_slime'], pack=3, block='slime_block', goods='粘液の壺',
        desc='潮風の草地で粘液の壺を受け取り、シオサキのカイまで運ぼう。着いたその場で完了。\n打たれるたびに壺が 1 つ割れる。5 つとも無事なら、礼が増える。',
        goal='粘液の壺を運ぶ %s/%s', brief='スライムの粘液を網に塗ると、潮で傷まないんだ。草地で壺に詰めてあるんだが、重くてな。ここまで運んでくれないか。', wait='壺は北の草地だよ。割れ物だから、打たれないようにな。',
        begin='粘液の壺を 5 つ担いだ。割らずに、カイの所まで運ぼう。', done='カイ「おお、助かった。これで網があと 1 年もつ」'),
    'miel_stingers': dict(to=(330, -380), length=120, mobs=['flower_bee'], pack=3, block='honey_block', goods='蜜の瓶',
        desc='蜂鳴きの斜面で蜜の瓶を受け取り、ミエルのベルンまで運ぼう。着いたその場で完了。\n打たれるたびに瓶が 1 つ割れる。5 つとも無事なら、礼が増える。',
        goal='蜜の瓶を運ぶ %s/%s', brief='斜面で採った蜜の瓶が、置きっぱなしなんだ。蜜の匂いで、花蜂が必ず追って来る。針の先が瓶に当たらないように、ここまで運んでくれないか。', wait='瓶は東の斜面だ。蜂が来たら、背中を見せずに。',
        begin='蜜の瓶を 5 つ担いだ。甘い匂いに、羽音が近づいて来る。', done='ベルン「いい色の蜜だ。蜂には、後で花を植えて返しておくよ」'),
    'noll_pelts': dict(to=(-1650, -1080), length=140, mobs=['moss_wolf'], pack=3, block='brown_wool', goods='毛皮の束',
        desc='西の草地で毛皮の束を受け取り、ノルの村長ホブまで運ぼう。着いたその場で完了。\n打たれるたびに束が 1 つほどける。5 つとも無事なら、礼が増える。',
        goal='毛皮の束を運ぶ %s/%s', brief='丘の穴は冬が冷える。狩人が草地に毛皮の束を置いて行ってくれたんだが、苔狼が匂いを嗅ぎつけてな。取りに行ってくれるかい。', wait='束は丘の東の草地だ。狼は、束の匂いを追って来るぞ。',
        begin='毛皮の束を 5 つ担いだ。遠くで、狼が鳴いた。', done='ホブ「ふかふかだ。これで、子どもらが寒がらずに済むよ」'),
    'river_silk': dict(to=(-1650, -1930), length=150, mobs=['thorn_spider'], pack=2, block='white_wool', goods='糸玉',
        desc='森の口で糸玉を受け取り、渡し守ケイルまで運ぼう。着いたその場で完了。\n打たれるたびに糸玉が 1 つほどける。5 つとも無事なら、礼が増える。',
        goal='糸玉を運ぶ %s/%s', brief='筏を縛る綱が切れちまってな。棘蜘蛛の糸は水に強い。森の口に糸玉を巻いて置いてあるんだが、蜘蛛が取り返しに来る。運んでくれないか。', wait='糸玉は北西の森の口だ。蜘蛛の糸に当たると足が鈍るぞ。',
        begin='糸玉を 5 つ担いだ。後ろの木で、何かが糸を引いた。', done='ケイル「いい糸だ。この綱なら、大水でも切れやしねえ」'),
    'calm_glass_fins': dict(to=(-850, -3325), length=130, mobs=['sand_swimmer'], pack=2, block='orange_stained_glass', goods='ガラスの板',
        desc='ハフラの北の道でガラスの板を受け取り、井戸掘りムーサまで運ぼう。着いたその場で完了。\n打たれるたびに板が 1 枚割れる。5 枚とも無事なら、礼が増える。',
        goal='ガラスの板を運ぶ %s/%s', brief='雷で溶けた砂は、いいガラスになる。涸れ池で掘り出した板が 5 枚、北の道に置いてある。竪穴の明かり取りにはめたい。割らずに、ここまで頼む。', wait='板は北の道だ。砂泳ぎは、足音を追って来る。',
        begin='ガラスの板を 5 枚担いだ。足元の砂が、わずかに動いた。', done='ムーサ「見ろ、底まで光が届く。これで、昼は灯が要らん」'),
    'calm_vessel_shards': dict(to=(-925, -3850), length=160, mobs=['dust_wraith'], pack=2, block='terracotta', goods='古い器',
        desc='野営の北で古い器を受け取り、調査隊長オルハンまで運ぼう。着いたその場で完了。\n打たれるたびに器が 1 つ割れる。5 つとも無事なら、礼が増える。',
        goal='古い器を運ぶ %s/%s', brief='前庭の砂から、願いを入れる器が 5 つ出た。欠けのない器は初めてだ。野営の北まで運んだ所で、渇きの霊に追いつかれた。残りの道を頼む。', wait='器は野営の北だ。霊に囲まれたら、足を止めるな。',
        begin='古い器を 5 つ担いだ。器の底で、誰かがため息をついた。', done='オルハン「紋が読める……。扉の紋と、同じ手だ」'),
    'buyer_coins': dict(to=(1250, -3050), length=170, mobs=['key_hunter'], pack=2, block='barrel', goods='硬貨の箱',
        desc='鍵狩りの荷から硬貨の箱を取り、斥候シグリの所まで運ぼう。着いたその場で完了。\n打たれるたびに箱が 1 つ砕ける。5 つとも無事なら、礼が増える。',
        goal='硬貨の箱を運ぶ %s/%s', brief='鍵狩りの懐には、決まって同じ古い硬貨がある。北の道に、奴らの荷が隠してある。箱ごと、ここまで運び出してくれ。', wait='荷は北の道だ。奴らは、必ず追って来る。',
        begin='硬貨の箱を 5 つ担いだ。雪を踏む音が、後ろから増えて行く。', done='シグリ「……どの硬貨にも、同じ刻印だ。鋳た者が、どこかに居る」'),
    'spring_meat': dict(to=(1500, -2650), length=110, mobs=['frost_wolf'], pack=3, block='red_wool', goods='肉の包み',
        desc='南の尾根で岩羊の肉の包みを受け取り、湯の町のユルサまで運ぼう。着いたその場で完了。\n打たれるたびに包みが 1 つ奪われる。5 つとも無事なら、礼が増える。',
        goal='肉の包みを運ぶ %s/%s', brief='湯治の客に、焼いた串を出したくてね。狩人が尾根に肉を置いてあるんだけど、狼が寄ってきて運べないんだ。頼めるかい。', wait='肉は南の尾根だよ。匂いで狼が寄るからね。',
        begin='肉の包みを 5 つ担いだ。風下で、狼が鼻を鳴らした。', done='ユルサ「上等だよ! 一本、食べてお行き」'),
    'lantern_rites': dict(to=(1300, -1650), length=170, mobs=['coin_loach'], pack=2, block='lantern', goods='灯籠',
        desc='都の西の水辺で弔いの灯籠を受け取り、葬送長ヒノエの所まで運ぼう。着いたその場で完了。\n打たれるたびに灯が 1 つ消える。5 つとも無事なら、礼が増える。',
        goal='弔いの灯籠を運ぶ %s/%s', brief='都の西の水辺に、葦原から流れ着いた灯籠が 5 つあります。まだ、灯が残っています。消さずに、ここまで運んでください。泥鰌が、灯の下の硬貨を狙って来ます。', wait='灯籠は都の西の水辺です。打たれると、灯が消えます。',
        begin='灯籠を 5 つ預かった。小さな火が、手の中で揺れている。', done='ヒノエ「灯が、残っていますね。……今夜、川へ流しましょう」'),
    'coffin_planks': dict(to=(1550, -1500), length=130, mobs=['coffin_turtle'], pack=2, block='dark_oak_planks', goods='棺の板',
        desc='棺の沼で棺の板を受け取り、ノクティアの近くまで運ぼう。着いたその場で完了。\n打たれるたびに板が 1 枚折れる。5 枚とも無事なら、礼が増える。',
        goal='棺の板を運ぶ %s/%s', brief='葬儀屋さんから、棺の板の注文です。沼のほとりに切り出してあります。棺の亀が、自分の物だと思って追って来るんです。運んでもらえますか?', wait='板は棺の沼のほとりです。折れやすいので、気をつけて。',
        begin='棺の板を 5 枚担いだ。泥の中で、蓋の開く音がした。', done='葬儀屋が板を撫でた。「いい板です。静かに眠れるでしょう」'),
}

# 嘘つき: who = 話を聞く 3 人、lie = 嘘をついた人の番号
LIAR = {
    'milfen_tusks': dict(who=['harold', 'edmund', 'hollis'], lie=2,
        desc='イネスの店から、石英の牙の細工が消えた。昨夜、店の近くに居た 3 人の話を聞き、嘘をついている 1 人を当てよう。',
        brief='父の店から、石英の牙の細工が消えたの。昨夜、店の近くに居たのは、交易場のハロルド、組合長のエドムント、記録係のホリス。3 人の話を聞いてきてくれない? 誰か 1 人が、嘘をついてるはず。',
        wait='ハロルドとエドムントとホリスよ。みんな、交易組合の辺りに居るわ。',
        ask='どうだった? ……嘘をついてるのは、誰だと思う?',
        say=['昨夜は雨がやむまで、交易場の軒先に居ました。店の灯は、もう消えていましたよ。', 'わしは帳場で、夜通し数字を見ておった。雨の音がうるさくて、かなわん夜だった。', '月がきれいな夜でしたから、広場を歩いていました。店の前には、誰も居ませんでしたよ。'],
        right='雨の夜に、月は見えないものね。……ホリスさん、図録に描き写したくて、黙って借りたんですって。言ってくれれば貸したのに。'),
    'grania_crystal': dict(who=['gideon', 'petra', 'wren'], lie=2,
        desc='マグヌスの道具小屋で、石割りの結晶角が折られた。小屋へ入れた 3 人の話を聞き、嘘をついている 1 人を当てよう。',
        brief='石を割る結晶角が、道具小屋で折れとった。昼に小屋の鍵を持っとったのは、鍛冶屋のギデオン、商人のペトラ、見張りのレン。話を聞いてきてくれ。嘘つきは、1 人だけだ。',
        wait='ギデオンとペトラとレンだ。3 人とも町に居る。',
        ask='聞いて来たか。……嘘をついとるのは、どいつだ。',
        say=['昼は炉の前だ。槌を振るい通しで、小屋へ行く暇なんざねえよ。', '昼はお店よ。ギデオンの槌の音が、ずっと聞こえてたわ。', '昼は高台で見張り。鍛冶場は静かで、煙も出てなかったから、ギデオンは留守だったんじゃない?'],
        right='槌の音は、ペトラも聞いとる。……レンの奴、角を剣に見立てて振り回して、折ったそうだ。正直に言えば、拳骨 1 つで済んだものを。'),
    'shrine_lanterns': dict(who=['kaede', 'mizuho', 'chiyo'], lie=1,
        desc='社の灯籠の火が、毎晩夜半に消える。参道の 3 人の話を聞き、嘘をついている 1 人を当てよう。',
        brief='社の灯籠の火が、夜半になると消えてしまうのです。迷い火のしわざとも思えません。目利きのカエデ、商人のミズホ、宿のちよ。3 人に、昨夜のことを聞いてきていただけますか。',
        wait='カエデとミズホとちよさんです。昨夜のことを、聞いてきてください。',
        ask='お帰りなさい。……どなたが、嘘をついているのでしょう。',
        say=['夜半まで鏡を磨いておりました。社の鈴が一度も鳴らない、風のない夜でした。', 'それは、風のしわざでしょう。夜半に強い風が吹いて、うちの暖簾も飛びそうでしたから。', '夜半に、お客さまが降りて来はりました。鈴が鳴らへんと、静かすぎて寝られへんて。'],
        right='風のない夜でしたね。……ミズホさん、油がもったいないと、消して回っていたそうです。油は、社の蔵にまだたくさんあるのですけれど。'),
    'deer_antlers': dict(who=['elsa', 'faro', 'neri'], lie=1,
        desc='納められた角鹿の角の 1 本が、木彫りにすり替えられていた。都の 3 人の話を聞き、嘘をついている 1 人を当てよう。',
        brief='弓の職人さんへ納める角鹿の角が、1 本だけ木彫りにすり替わっていました。角を持ってきた狩人さんは、もう発った後です。宿のエルサさん、雑貨屋のファロさん、薬屋のネリさんに、話を聞いてもらえますか?',
        wait='エルサさんとファロさんとネリさんです。3 人とも、都に居ます。',
        ask='お疲れさまです。……どなたの話が、おかしいと思いますか?',
        say=['その狩人さんなら、昨夜はうちの二階に。朝いちばんに発たれましたよ。', 'あの狩人かい? 昨夜は市場の裏で焚き火をしてたよ。朝までずっと、荷を枕に寝てたね。', '夜中に、宿の二階から咳が聞こえてね。薬を届けたら、背の高い狩人さんだったわ。'],
        right='狩人さんは、宿に居ましたね。……ファロさん、店の飾りに 1 本欲しくて、自分で彫ってすり替えたそうです。彫り物は、よくできていました。'),
    'calm_caravan_salt': dict(who=['jamila', 'tamuz', 'basim'], lie=2,
        desc='隊商の積み荷の塩に、砂が混じっていた。ザハラの 3 人の話を聞き、嘘をついている 1 人を当てよう。',
        brief='積み荷の塩に、砂が混じっていた。昨夜、荷の番は鍛冶屋のバシムに頼んであったんだが、何もなかったと言うんだ。宿のジャミーラと漁師のタムーズにも、話を聞いてみてくれ。',
        wait='ジャミーラとタムーズとバシムだ。昨夜のことを聞いてくれ。',
        ask='戻ったか。……誰の話が、合わない?',
        say=['昨夜は砂嵐よ。戸を全部閉めて、一晩じゅう誰も外へ出さなかったわ。', '嵐の間は、宿の広間で網を直していた。風の音で、話もできなかったよ。', '荷の番なら、しっかりやったさ。星を見ながら、朝まで荷のそばに座ってたよ。'],
        right='砂嵐の夜に、星か。……バシムは嵐が怖くて、炉の陰に隠れてたそうだ。命の方が大事だ。塩は、ふるいに掛ければ済む。'),
    'calm_fire_plumes': dict(who=['hala', 'huda', 'faris'], lie=0,
        desc='学者ザイドの写本に、火の羽の筆で落書きがあった。谷の町の 3 人の話を聞き、嘘をついている 1 人を当てよう。',
        brief='写本の余白に、赤い字で落書きがあった。火の羽の筆でしか書けない色だ。筆を扱う商人のハーラ、宿のフダ、鍛冶屋のファリスに話を聞いてくれ。誰か 1 人が、何かを隠している。',
        wait='ハーラとフダとファリスだ。筆のことを聞いてくれ。',
        ask='どうだった。……嘘をついているのは、誰だ?',
        say=['火の羽の筆ですか? 先月 1 本売れたきりです。昨日は、1 本も売っていませんよ。', 'お泊まりの方が、赤い字で手紙を書いていました。筆は、昨日この町で買ったそうです。', '昨日、ハーラの店から客が出て来た。細長い包みの先から、赤い羽がのぞいていたな。'],
        right='昨日、売ったのだな。……買ったのは、わたしの弟子だった。ハーラは、口止めされていたのだろう。落書きは、よく読むと、なかなかいい詩だ。'),
    'frost_petals': dict(who=['oddvar', 'tilda', 'saga'], lie=2,
        desc='湖の網が、夜明けに切られていた。湖の町の 3 人の話を聞き、嘘をついている 1 人を当てよう。',
        brief='霜の花弁を縫い付けた網が、夜明けに切られてたの。釣り人のオッドヴァル、宿のティルダ、商人のサーガ。朝早くに起きてた 3 人の話を、聞いてきてくれる?',
        wait='オッドヴァルとティルダとサーガよ。夜明けのことを聞いて。',
        ask='聞いてきてくれた? ……誰が、嘘をついてるのかしら。',
        say=['夜明け前から、湖の上で糸を垂れていた。霧が濃くてな、自分の竿の先も見えなかった。', '朝いちばんに、窓を開けたんです。湖は霧で真っ白で、何も見えませんでした。', '夜明けに、岸から見たの。湖の真ん中で、オッドヴァルが網を切ってたわ。間違いないわよ。'],
        right='あの霧じゃ、岸から湖の真ん中は見えないわね。……サーガが橇で氷を渡って、網を引っ掛けたんですって。言い出せなかったみたい。'),
    'miners_meat': dict(who=['brand', 'brynja', 'eskil'], lie=2,
        desc='坑夫の貯蔵庫から、岩羊の肉が消えた。坑の町の 3 人の話を聞き、嘘をついている 1 人を当てよう。',
        brief='貯蔵庫の肉が、一晩で消えやがった。昨夜は雪だ、外から来た奴なら足跡が残る。炉番のブラント、商人のブリニャ、鍛冶屋のエスキルに話を聞いてくれ。1 人、嘘をついてる奴が居る。',
        wait='ブラントとブリニャとエスキルだ。昨夜のことを聞いてくれ。',
        ask='戻ったか。……嘘つきは、どいつだ。',
        say=['夜中に、炉の煙を見に外へ出た。雪はまっさらで、足跡は俺の分だけだったぜ。', '夜中に戸を開けたら、膝まで雪よ。通りには、ブラントの足跡しか無かったわ。', '夜中に貯蔵庫の前を通ったら、狼の足跡があった。きっと、狼が食ったんだろうよ。'],
        right='狼の足跡なんぞ、誰も見てねえ。……エスキルめ、腹を空かせた弟子どもに食わせたんだと。言やあ、分けてやったのによ。'),
    'ferry_splinters': dict(who=['rokurou', 'gou', 'tsuyu'], lie=1,
        desc='渡し舟の綱が夜のうちに外れ、舟が流された。見送りの町の 3 人の話を聞き、嘘をついている 1 人を当てよう。',
        brief='夜のうちに、渡し舟が流された。おれは固く結んだはずだ。舟大工のロクロウ、鍛冶屋のゴウ、宿のつゆ。桟橋を見た 3 人の話を、聞いてきてくれ。',
        wait='ロクロウとゴウとつゆだ。綱のことを聞いてくれ。',
        ask='聞いたか。……誰が、嘘をついてる。',
        say=['杭に、結び目が残ってた。固いままだ。ほどけたんじゃねえ、切られたんだ。', '綱か? 結び方が甘くて、ほどけたんだろうよ。桟橋で見たが、ほどけた綱が 1 本伸びてたぜ。', '桟橋に、綱の切れ端が落ちていました。まっすぐな、刃物の切り口でした。'],
        right='結び目は、残ってたんだな。……切った小刀は、ゴウが研いだ品だった。舟で逃げた若いのを、かばったんだとよ。追っ手には、黙っておいてやるか。'),
    'sludge_antidote': dict(who=['kusu', 'tatara', 'sawa'], lie=2,
        desc='宿へ届けた解毒の薬が、水で薄められていた。ニガヨモの 3 人の話を聞き、嘘をついている 1 人を当てよう。',
        brief='宿へ届けた解毒の薬が、水で薄められてたんだよ。運んだのは商人のクス、荷を見たのは鍛冶屋のタタラ、受け取ったのは宿のさわ。3 人の話を聞いてきておくれ。1 人、嘘をついてる。',
        wait='クスとタタラとさわだよ。瓶の封のことを、よく聞いておくれ。',
        ask='お帰り。……嘘をついてるのは、誰だい。',
        say=['昨日の朝、瓶を 3 本、宿の台に置きました。封の蝋は、もちろん付いたままです。', '昨日の昼に宿へ寄ったら、台に瓶が 3 本あった。封の蝋は、まだ割れてなかったぜ。', '瓶なら、届いた時にはもう封が切れていました。わたしは、触っていませんよ。'],
        right='昼まで、封は付いてたんだね。……さわは、枕に薬を染ませれば、客がよく眠れると思ったんだって。叱っておいたよ。優しい嘘は、薬より苦いね。'),
}

# 外した時の言葉
WRONG = {
    'milfen_tusks': 'うーん、それだと話が合わないわ。もう一度、3 人の話を聞いてみて。',
    'grania_crystal': '……いや、それじゃ話が合わん。もう一度、3 人に聞いて来い。',
    'shrine_lanterns': '……それでは、お話が合いません。もう一度、聞いてきていただけますか。',
    'deer_antlers': '……でも、それだとお話が合いませんね。もう一度、3 人に聞いてもらえますか?',
    'calm_caravan_salt': 'それじゃ、つじつまが合わない。もう一度、3 人の話を聞いてみてくれ。',
    'calm_fire_plumes': '……いや、それでは筋が通らん。もう一度、3 人の話を聞いてくれ。',
    'frost_petals': 'それだと、話が合わないわ。もう一度、3 人に聞いてきて。',
    'miners_meat': 'そいつは違うな。もう一度、3 人の話をよく聞いて来い。',
    'ferry_splinters': '……違うな。もう一度、3 人の話を聞いてこい。',
    'sludge_antidote': 'それだと、話が合わないよ。もう一度、3 人の話を聞いておいで。',
}

# 選ぶ: a・b = (渡す物, 数, もらう物, 数, 選ぶ時の言葉, 渡した後の言葉)
PICK = {
    'halven_meat': dict(desc='牧場の冬の蓄えを、どちらかで手伝おう。\n獣の肉 4 つなら「獣肉の串焼き」3 つ、野の薬草 5 つなら「野草のポタージュ」3 つをもらえる。',
        brief='案山子のせいで、羊が減っちゃった。冬の蓄えが足りないの。獣の肉 4 つか、野の薬草 5 つ、どっちかを持ってきてくれない? 肉なら串焼き、薬草ならポタージュにして、お裾分けするね。', wait='肉なら東の森の角猪、薬草なら草原の茂みだよ。どっちにする?',
        a=('game_meat', 4, 'riefe_meal_meat', 3, '獣の肉を渡す', '串焼きにするね! 焼きたて、持って行って。'), b=('meadow_herb', 5, 'riefe_meal_herb', 3, '野の薬草を渡す', '羊も人も食べられるね。ポタージュ、熱いから気をつけて。')),
    'ruxe_straw': dict(desc='羊を怯えさせる藁の匂いを、どちらかで断とう。\n呪いの藁 3 つなら「闘志の霊薬」2 つ、スライムの粘液 4 つなら「草原の傷薬」4 つをもらえる。',
        brief='羊たちが、北西から漂ってくる藁の匂いで暴れるの。案山子の藁を燃やして正体を確かめるか、スライムの粘液を小屋に塗って匂いを防ぐか。藁なら 3 つ、粘液なら 4 つ。どっちにするかは、任せるわ。', wait='藁は北西の案山子、粘液は草地のスライムよ。',
        a=('cursed_straw', 3, 'riefe_elixir', 2, '呪いの藁を渡して、燃やす', '……燃やすと、人の声がした。この藁、誰かが願いを編み込んでる。煙を浴びたお守りに、これを。'), b=('slime_gel', 4, 'riefe_heal', 4, 'スライムの粘液を渡して、塗る', '羊が静かになったわ。粘液の残りで、傷薬を練っておいた。')),
    'heartwood_tonic': dict(desc='眠ったままの人のための薬を、どちらかで作ろう。\n若木の芯 1 つなら「叡智の霊薬」2 つ、森の薬草 5 つなら「森の傷薬」4 つをもらえる。',
        brief='眠ったままの人に効く薬を作りたいの。若木の番兵の芯なら、深く眠る心に届く。森の薬草なら、弱った体を支えられる。芯なら 1 つ、薬草なら 5 つ。どちらを先に作るか、あなたが決めて。', wait='芯は西の根深の森の番兵、薬草は森の茂みよ。',
        a=('heartwood', 1, 'elda_elixir', 2, '若木の芯を渡す(心の薬)', 'まぶたが、少し動いたわ。……夢の中で、誰かと話しているみたい。残りは、あなたに。'), b=('forest_herb', 5, 'elda_heal', 4, '森の薬草を渡す(体の薬)', '頬に、赤みが戻った。これで冬を越せる。余った分は、傷薬にしておいたわ。')),
    'wish_shards': dict(desc='虚ろの森の謎を、どちらかから調べよう。\n願いの欠片 3 つなら「森の魔力水」4 つ、迷い火の残り火 3 つなら「森の傷薬」4 つをもらえる。',
        brief='虚ろ人は、願いを失った人の抜け殻らしい。虚ろ人の残す欠片から調べるか、森を漂う迷い火の残り火から調べるか。欠片なら 3 つ、残り火なら 3 つ。きみの勘で選んでくれ。', wait='欠片は東の虚ろの森、残り火は灯の沼の迷い火だ。',
        a=('wish_shard', 3, 'elda_mana', 4, '願いの欠片を渡す', '光に透かすと、字が見える。……「帰りたい」。どれも、同じ願いだ。'), b=('wisp_ember', 3, 'elda_heal', 4, '迷い火の残り火を渡す', '残り火が、東を向いて揺れている。迷い火は、虚ろ人の方へ帰りたがっているんだ。')),
    'calm_mirage_fur': dict(desc='砂丘の天幕の暑さしのぎを、どちらかで手伝おう。\n陽炎の毛 3 つなら「砂漠の花の砂糖漬け」3 つ、荒野の薬草 5 つなら「香草の辛味スープ」3 つをもらえる。',
        brief='今年の暑さは、駱駝も倒れる。陽炎の毛を天幕に織り込むか、荒野の薬草で汗の出る汁を作るか。毛なら 3 つ、薬草なら 5 つ。どちらでも、皆が助かる。', wait='毛は砂丘の蜃気楼の狐、薬草は荒野の茂みだ。',
        a=('mirage_fur', 3, 'calm_meal_treat', 3, '陽炎の毛を渡す', '天幕の中が、木陰のようだ。子どもらが、花の砂糖漬けを持って行けと言っている。'), b=('desert_herb', 5, 'calm_meal_herb', 3, '荒野の薬草を渡す', '辛い汁は、暑い日ほどうまい。皆で囲もう。お前の椀もある。')),
    'calm_old_coins': dict(desc='穀倉の冬の備えを、どちらかで手伝おう。\n古いヴェル硬貨 6 枚なら「鷹の目の霊薬」2 つ、塩の結晶 4 つなら「荒野の傷薬」4 つをもらえる。',
        brief='倉の麦が、冬まで持たん。古銭を都へ送って麦を買うか、塩で干し肉を作って食いつなぐか。古銭なら 6 枚、塩の結晶なら 4 つ。どちらかを頼めんか。', wait='古銭は穀倉の道の硬貨転がし、塩は涸れ池の塩晶蠍じゃ。',
        a=('old_coin', 6, 'calm_elixir', 2, '古い硬貨を渡す', '都の商人が、目の色を変えて麦を積んできよった。これは、おまけの霊薬じゃと。'), b=('salt_crystal', 4, 'calm_heal', 4, '塩の結晶を渡す', 'よい塩じゃ。肉も持つし、傷も清められる。余った塩で、薬を作っておいた。')),
    'ibex_horns': dict(desc='鍛冶屋トルヴァルの注文を、どちらかで満たそう。\n氷角 3 本なら「氷壁の霊薬」2 つ、霜の牙 3 つなら「雪原の傷薬」4 つをもらえる。',
        brief='鍛冶屋さんから、守備隊の装備の注文です。盾の縁に使う氷角を 3 本か、矢尻に使う霜の牙を 3 つ。どちらを先に作るかは、集めてくれた方に合わせるそうです。', wait='氷角は坂の岩羊、霜の牙は霜牙狼です。',
        a=('ibex_horn', 3, 'glacie_elixir', 2, '氷角を渡す(盾を作る)', '盾が 10 枚できるそうです。守備隊から、霊薬を預かっています。'), b=('frost_fang', 3, 'glacie_heal', 4, '霜の牙を渡す(矢を作る)', '矢が 60 本できるそうです。守備隊から、傷薬を預かっています。')),
    'leopard_pelts': dict(desc='僧院の若い僧の冬支度を、どちらかで手伝おう。\n雪豹の毛皮 3 枚なら「氷苺の氷菓」3 つ、岩羊の肉 4 つなら「岩羊の煮込み」3 つをもらえる。',
        brief='塔の上は、夜の風が刃のようです。若い僧の外套に、雪豹の毛皮を裏打ちするか。それとも、岩羊の肉で温かい煮込みを作るか。毛皮なら 3 枚、肉なら 4 つ。殺める命の重さは、同じです。あなたが選んでください。', wait='雪豹は都の東の雪原、岩羊は坂に居ます。',
        a=('leopard_pelt', 3, 'glacie_meal_treat', 3, '雪豹の毛皮を渡す', '夜の勤めで、咳をする者が居なくなりました。若い僧たちが、氷苺を摘んで来ています。'), b=('mountain_meat', 4, 'glacie_meal_meat', 3, '岩羊の肉を渡す', '鍋を囲むと、皆よく話します。沈黙の行は、明日からにしましょう。')),
    'peat_for_drying': dict(desc='ヨモギの薬作りを、どちらかで手伝おう。\n泥炭の塊 4 つなら「沼地の傷薬」4 つ、沼の薬草 5 つなら「沼の薬草の粥」3 つをもらえる。',
        brief='薬草が、湿気でみんな駄目になりそうなの。泥炭の火で乾かして薬にするか、新しい薬草を摘んで粥にするか。泥炭なら 4 つ、薬草なら 5 つ。どっちでも助かるよ。', wait='泥炭は北東の荒野の屍人、薬草は沼の茂みだよ。',
        a=('peat_lump', 4, 'nocte_heal', 4, '泥炭の塊を渡す(乾かす)', '低くて長い、いい火だ。からりと乾いたよ。これは、できたての傷薬。'), b=('marsh_herb', 5, 'nocte_meal_herb', 3, '沼の薬草を渡す(粥にする)', '摘みたては、香りが違うね。粥が炊けたから、お食べ。')),
    'eyes_in_water': dict(desc='夜の水面に浮かぶ目玉の正体を、どちらかで確かめよう。\n蛙の目玉 4 つなら「沼地の魔力水」4 つ、灯りの硝子 3 つなら「黒刃の霊薬」2 つをもらえる。',
        brief='夜の水面に、目玉が浮かんでるの。蛙の目だって聞いたけど、怖くて網が出せない。証拠に蛙の目玉を 4 つ持ってきてくれるか、灯りの硝子を 3 つ、水面を照らせるように持ってきてくれるか。どっちかお願い。', wait='目玉は蛙の池の蓮の目玉蛙、硝子は葦原の灯り鷺よ。',
        a=('toad_eye', 4, 'nocte_mana', 4, '蛙の目玉を渡す', '……ほんとに蛙だ。並べてみると、ちょっとかわいいかも。'), b=('lantern_glass', 3, 'nocte_elixir', 2, '灯りの硝子を渡す', '照らしたら、一斉に潜ったわ。蛙で合ってた。……でも、1 つだけ、沈まない目があったの。')),
}

COMMON = {
    'mmmo.scene.haul_ambush': '荷を狙って、敵が追って来た!',
    'mmmo.scene.haul_chip': '荷が割れた! 残り %s',
    'mmmo.scene.haul_ride': '荷を担いだままでは、乗り物に乗れない',
    'mmmo.scene.haul_fail': '荷が全部駄目になった。受け取る所で、もう一度やり直せる。',
    'mmmo.scene.haul_intact': '荷は 1 つも割れなかった! 礼に %s ヴェルを上乗せしてもらった。',
    'mmmo.scene.bar.goods': '%s 残り %s',
    'mmmo.quest.wrong': 'どうやら違う。もう一度、3 人の話を聞いて回ろう。',
    'mmmo.quest.stack': '%s × %s',
}


def load(p):
    return json.load(open(p, encoding='utf-8'))


def save(p, d):
    with open(p, 'w', encoding='utf-8') as f: f.write(json.dumps(d, ensure_ascii=False, indent=2) + '\n')


def quest(q):
    p = os.path.join(RPG, 'quests', q + '.json')
    return p, load(p)


def npc(n):
    return load(os.path.join(RPG, 'npcs', n + '.json'))


def plan():
    out = {}
    for q, s in HAUL.items():
        n = npc(quest(q)[1]['turn_in'])
        out[q] = {'kind': 'escort', 'to': list(s['to']), 'length': s['length'], 'from': [int(n['x'] // 1), int(round(n['y'])), int(n['z'] // 1)]}
    json.dump(out, open(PLAN, 'w'), indent=1)


def text(lang, key, value):
    lang[key] = value
    return key


def choice(lang, npc_, node, k, label, **more):
    return dict(text=text(lang, 'dialogue.mmmo.%s.%s.c%d' % (npc_, node, k), label), **more)


def entry(d, when, node, where):
    """会話の入口を足す(同じ節の前の入口は消す)。where = この条件の種類より前に置く。"""
    d['entries'] = [e for e in d['entries'] if e['node'] != node]
    i = next((k for k, e in enumerate(d['entries']) if not e['when'] or any(w.startswith(where) for w in e['when'])), len(d['entries']))
    d['entries'].insert(i, {'when': when, 'node': node})


def write():
    lang, baked = load(LANG), load(MINE)
    talk = {}
    def dia(n):
        if n not in talk: talk[n] = load(os.path.join(RPG, 'dialogues', n + '.json'))
        return talk[n]
    def base(q, t):
        path, d = quest(q)
        for k in ('desc', 'goal', 'begin', 'done', 'goods'):
            if k in t: lang['quest.mmmo.%s.%s' % (q, k)] = t[k]
        for k in ('brief', 'wait'):
            key = 'dialogue.mmmo.%s.%s_%s' % (d['turn_in'], q, k)
            assert key in lang, key
            lang[key] = t[k]
        for k in ('options', 'answer'): d.pop(k, None)
        return path, d
    for q, t in HAUL.items():
        path, d = base(q, t)
        spots = baked[q]
        save(path, dict(d, objectives=[{'type': 'haul', 'target': q, 'count': 1, 'x': spots[0][0], 'z': spots[0][2], 'radius': 8}]))
        scene = {'spots': spots, 'mobs': ['mmmo:' + m for m in t['mobs']], 'pack': t['pack'], 'props': [{'block': 'minecraft:' + t['block'], 'at': [spots[0][0] + 1, spots[0][1], spots[0][2]], 'yaw': 20}]}
        json.dump(scene, open(os.path.join(RPG, 'quest_scenes', q + '.json'), 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
    for q, t in LIAR.items():
        path, d = base(q, dict(t, goal='嘘をついた人を当てる %s/%s'))
        goals = []
        for w in t['who']:
            n = npc(w)
            goals.append({'type': 'talk', 'target': w, 'count': 1, 'x': int(n['x'] // 1), 'z': int(n['z'] // 1), 'radius': 3})
        giver = npc(d['turn_in'])
        goals.append({'type': 'answer', 'target': q, 'count': 1, 'x': int(giver['x'] // 1), 'z': int(giver['z'] // 1), 'radius': 3})
        save(path, dict(d, objectives=goals, answer=t['lie']))
        g, me = dia(d['turn_in']), d['turn_in']
        ask, right, wrong = q + '_ask', q + '_right', q + '_wrong'
        g['nodes'][ask] = {'text': text(lang, 'dialogue.mmmo.%s.%s' % (me, ask), t['ask']), 'choices': [
            dict(text='npc.mmmo.' + w, **{'do': ['answer:%s:%d' % (q, k)], 'next': right if k == t['lie'] else wrong}) for k, w in enumerate(t['who'])]
            + [choice(lang, me, ask, 3, 'もう少し考える')]}
        g['nodes'][right] = {'text': text(lang, 'dialogue.mmmo.%s.%s' % (me, right), t['right'])}
        g['nodes'][wrong] = {'text': text(lang, 'dialogue.mmmo.%s.%s' % (me, wrong), WRONG[q])}
        entry(g, ['heard:' + q], ask, 'quest_active')
        for k, w in enumerate(t['who']):
            s, node = dia(w), q + '_say'
            back = s['entries'][-1]['node']
            s['nodes'][node] = {'text': text(lang, 'dialogue.mmmo.%s.%s' % (w, node), t['say'][k]), 'choices': [choice(lang, w, node, 0, 'わかった'), choice(lang, w, node, 1, '別の用事', next=back)]}
            entry(s, ['quest_active:' + q], node, ('quest_active', 'quest_can'))
    for q, t in PICK.items():
        path, d = base(q, dict(t, goal='どちらかを渡す %s/%s'))
        o = d['objectives'][0]
        where = {k: o[k] for k in ('x', 'z', 'radius')}
        opts = [{'give': {'mmmo:' + x[0]: x[1]}, 'gift': ['mmmo:' + x[2]] * x[3]} for x in (t['a'], t['b'])]
        save(path, dict(d, objectives=[dict({'type': 'choose', 'target': q, 'count': 1}, **where)], options=opts))
        g, me = dia(d['turn_in']), d['turn_in']
        back = g['entries'][-1]['node']
        cs = []
        for k, x in enumerate((t['a'], t['b'])):
            node = '%s_given%d' % (q, k)
            g['nodes'][node] = {'text': text(lang, 'dialogue.mmmo.%s.%s' % (me, node), x[5])}
            cs.append(choice(lang, me, q + '_wait', k, x[4], when=['can_give:%s:%d' % (q, k)], **{'do': ['give:%s:%d' % (q, k)], 'next': node}))
        cs += [choice(lang, me, q + '_wait', 2, 'わかった'), choice(lang, me, q + '_wait', 3, '別の用事', next=back)]
        g['nodes'][q + '_wait']['choices'] = cs
    for n, d in talk.items(): save(os.path.join(RPG, 'dialogues', n + '.json'), d)
    lang.update(COMMON)
    save(LANG, lang)


if __name__ == '__main__':
    if '--plan' in sys.argv: plan()
    elif '--take' in sys.argv: json.dump({q: load(BAKED)[q]['spots'] for q in HAUL}, open(MINE, 'w'), separators=(',', ':'))
    else: write()
