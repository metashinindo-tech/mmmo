#!/usr/bin/env python3
"""依頼の場面(護衛・守り・追跡・調べ物・誘い込み・時間との勝負)を 1 か所から書く(依頼者の選択 2026-12-24「2 は B」)。

「倒す」だけだった依頼 30 件(地域ごとに 6 件)を、6 種類の場面に作り替える。
  1. python3 tools/gen_quest_scenes.py --plan      表から tools/quest_scenes_plan.json を書く
  2. ./gradlew runGameTestServer -PbakeScenes      地形から道筋を焼く(tools/quest_scenes_baked.json)
  (2 回目の分だけ焼く時は --plan --new。焼いた後で、前の baked と合わせる)
  3. python3 tools/gen_quest_scenes.py             依頼(目標)・場面(rpg/quest_scenes)・文を書く
地形(WorldShape.VERSION)が変わって点が立てなくなったら 1〜3 をやり直す(GameTest questScenesStandable が見る)。
"""
import json, os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')
PLAN, BAKED = (os.path.join(ROOT, 'tools', n) for n in ('quest_scenes_plan.json', 'quest_scenes_baked.json'))

# 種類: escort 護衛 / guard 守り / track 追跡 / inspect 調べ物 / lure 誘い込み / rush 時間との勝負
# length = 道のり(ブロック。guard は門からの距離、lure は狩場の手前へ戻る距離)、n = 点・数
SCENES = {
    # リーフェ
    'wataribe_wolves': dict(kind='escort', to=(-260, 60), length=150),
    'halven_wolves': dict(kind='guard', to=(-600, 120), length=55),
    'miel_bees': dict(kind='lure', to=(330, -380), length=10),
    'grania_goblins': dict(kind='track', to=(600, -560), length=120),
    'ruxe_boars': dict(kind='rush', to=(520, -120), length=190, n=5, back=True),
    'milfen_bees': dict(kind='inspect', to=(220, 480), n=4),
    # エルダ
    'elda_trail_patrol': dict(kind='escort', to=(-1225, -900), length=150),
    'canopy_hunt': dict(kind='guard', to=(-950, -2050), length=60),
    'fen_lights': dict(kind='lure', to=(-1430, -1740), length=10),
    'hollow_watch': dict(kind='track', to=(-1200, -2360), length=120),
    'glade_guard': dict(kind='rush', to=(-1650, -1080), length=170, n=5),
    'kiln_spiders': dict(kind='inspect', to=(-1650, -1930), n=4),
    # カルム
    'calm_caravan_guard': dict(kind='escort', to=(-1600, -3100), length=160),
    'calm_nomad_jackals': dict(kind='guard', to=(-2125, -3550), length=50),
    'calm_grain_scarabs': dict(kind='lure', to=(-1525, -3325), length=10),
    'calm_mirage_foxes': dict(kind='track', to=(-1450, -2875), length=130),
    'calm_windward_wraiths': dict(kind='rush', to=(-775, -3625), length=190, n=5, back=True),
    'calm_wadi_vultures': dict(kind='inspect', to=(-2125, -3100), n=4),
    # グラシエ
    'glacion_wolves': dict(kind='escort', to=(500, -3350), length=150),
    'ridge_ibex': dict(kind='guard', to=(1500, -2650), length=40),
    'lake_sprites': dict(kind='lure', to=(700, -2850), length=10),
    'pass_hunters': dict(kind='track', to=(1250, -3050), length=120),
    'plateau_apes': dict(kind='rush', to=(1150, -3400), length=190, n=5, back=True),
    'moor_leopards': dict(kind='inspect', to=(1000, -3250), n=4),
    # ノクト
    'marsh_patrol': dict(kind='escort', to=(1550, -1500), length=150),
    'reed_cutters': dict(kind='guard', to=(1300, -1650), length=60),
    'toad_pond_watch': dict(kind='lure', to=(1150, -1250), length=10),
    'peat_graves': dict(kind='track', to=(1600, -2400), length=120),
    'bell_mist': dict(kind='rush', to=(1600, -2400), length=170, n=5),
    'grave_flats_clear': dict(kind='inspect', to=(1000, -1750), n=4),
}


# 敵(pack = 1 度に出る数)・相手・足跡・飾り(点の番号とブロック。guard と lure は真ん中からのずれ)
DATA = {
    'wataribe_wolves': dict(mobs=['plains_wolf'], pack=3, who='timo'),
    'halven_wolves': dict(mobs=['plains_wolf'], pack=2, who='sheep', wards=3, props=[('hay_block', 5, 0), ('hay_block', 5, 1)]),
    'miel_bees': dict(mobs=['flower_bee'], pack=2, props=[('campfire', 0, 0)]),
    'grania_goblins': dict(mobs=['goblin'], pack=3, foot='boot'),
    'ruxe_boars': dict(mobs=['horned_boar'], pack=1, props=[(0, 'barrel')]),
    'milfen_bees': dict(mobs=['flower_bee'], pack=2, props=[(0, 'hay_block'), (1, 'barrel'), (2, 'honeycomb_block'), (3, 'bee_nest')]),
    'elda_trail_patrol': dict(mobs=['moss_wolf'], pack=3, who='pell'),
    'canopy_hunt': dict(mobs=['moss_wolf'], pack=2, who='bran', props=[('barrel', 2, 0), ('barrel', 3, 0), ('barrel', 2, 1)]),
    'fen_lights': dict(mobs=['wisp'], pack=2, props=[('lantern', 0, 0)]),
    'hollow_watch': dict(mobs=['hollow_man'], pack=3, foot='bare'),
    'glade_guard': dict(mobs=['horned_deer'], pack=1, props=[(k, 'lantern') for k in range(1, 6)]),
    'kiln_spiders': dict(mobs=['thorn_spider'], pack=2, props=[(0, 'oak_log'), (1, 'cobweb'), (2, 'oak_log'), (3, 'cobweb')]),
    'calm_caravan_guard': dict(mobs=['bandit'], pack=3, who='hugo'),
    'calm_nomad_jackals': dict(mobs=['coin_jackal'], pack=2, who='camel', wards=2, props=[('hay_block', 5, 0), ('water_cauldron', 5, 1)]),
    'calm_grain_scarabs': dict(mobs=['coin_scarab'], pack=2, props=[('gold_block', 0, 0)]),
    'calm_mirage_foxes': dict(mobs=['mirage_fox'], pack=2, foot='paw'),
    'calm_windward_wraiths': dict(mobs=['dust_wraith'], pack=2, props=[(0, 'water_cauldron')]),
    'calm_wadi_vultures': dict(mobs=['fire_vulture'], pack=2, props=[(k, 'chiseled_red_sandstone') for k in range(4)]),
    'glacion_wolves': dict(mobs=['frost_wolf'], pack=3, who='tobin'),
    'ridge_ibex': dict(mobs=['ice_ibex'], pack=1, who='berta', props=[('water_cauldron', 2, 0), ('water_cauldron', 3, 1)]),
    'lake_sprites': dict(mobs=['frost_sprite'], pack=2, props=[('campfire', 0, 0)]),
    'pass_hunters': dict(mobs=['key_hunter'], pack=3, foot='boot'),
    'plateau_apes': dict(mobs=['frost_wolf'], pack=2, props=[(0, 'water_cauldron')]),
    'moor_leopards': dict(mobs=['snow_leopard'], pack=2, props=[(0, 'lantern'), (1, 'red_carpet'), (2, 'bell'), (3, 'barrel')]),
    'marsh_patrol': dict(mobs=['coffin_turtle'], pack=2, who='hanna'),
    'reed_cutters': dict(mobs=['coin_loach'], pack=2, who='timo', wards=2, props=[('hay_block', 4, 0), ('hay_block', 4, 1), ('hay_block', 5, 0)]),
    'toad_pond_watch': dict(mobs=['eye_toad'], pack=2, props=[('honeycomb_block', 0, 0)]),
    'peat_graves': dict(mobs=['peat_walker'], pack=3, foot='drag'),
    'bell_mist': dict(mobs=['peat_walker'], pack=2, props=[(k, 'bell') for k in range(1, 6)]),
    'grave_flats_clear': dict(mobs=['rotten_boatman'], pack=2, props=[(k, 'mossy_cobblestone_wall') for k in range(4)]),
}

# 文: desc = 依頼の説明、goal = 目標(%s/%s)、brief・wait = 頼む人の話(受ける前・受けている間)、begin・done = 始まりと終わり、clue = 跡・調べた物、who = 相手の名前
TEXT = {
    'wataribe_wolves': dict(
        desc='西の丘で足止めされている客を、渡し場まで送ろう。着いたその場で完了。\n近づくとついて来る。道中の 2 か所で狼が襲って来る。',
        goal='客を渡し場まで送る %s/%s', who='渡しの客',
        brief='渡しに乗るはずの客が、狼を怖がって西の丘から下りて来られん。迎えに行って、ここまで連れて来てくれ。', wait='客は丘の道の途中だ。離れすぎるなよ。',
        begin='渡しの客「来てくれたのか! 狼の声がするんだ。離れないでくれよ」', done='渡しの客「やっと着いた……。恩に着るよ」'),
    'halven_wolves': dict(
        desc='町の外の草地で、羊を 60 秒守り抜こう。守り切ったその場で完了。\n青緑の輪の中に居る間だけ時が進む。羊が全部倒れると、始めからやり直し。',
        goal='羊を守る %s/%s 秒', who='ハルヴェンの羊',
        brief='西の岩原の狼が、羊を狙って下りて来るんだ。群れを草地に出す間だけ、そばで守ってくれないかい!', wait='羊は町の南西の草地だよ。輪から出ないでね。',
        begin='狼の遠吠えが聞こえる。羊のそばを離れずに守ろう。', done='狼は諦めて岩原へ帰って行った。'),
    'miel_bees': dict(
        desc='荒れた花蜂を、煙の輪まで誘い込んで眠らせよう。4 匹でその場で完了。\n倒しても数えない。追わせながら、煙の輪の真ん中へ連れて来よう。',
        goal='花蜂を煙の輪へ誘い込む %s/%s',
        brief='斜面の花蜂が荒れて、巣箱まで襲いに来る。だが、あれも蜂だ。殺したくはない。煙を焚いておいたから、4 匹、輪まで誘い込んで眠らせてくれ。', wait='煙は斜面の手前だ。追わせて、輪の中へな。',
        begin='煙が立ちのぼっている。花蜂に追われながら、輪の中へ誘い込もう。', done='花蜂は煙に包まれて、おとなしく眠った。'),
    'grania_goblins': dict(
        desc='石切り場から道具を盗んだゴブリンの足跡を追い、隠れ家を突き止めて倒そう。倒し終えたその場で完了。\n光る跡を見つけると、次の足跡が見えるようになる。',
        goal='盗人の足跡を追う %s/%s',
        brief='石切り場の道具を、ゴブリンに盗まれたの。東へ逃げた足跡が残ってる。追いかけて、隠れ家ごと片付けてくれる?', wait='足跡は町の東からよ。光る所を順に見て行って。',
        done='盗まれた楔と槌を取り返した。',
        clue=['泥の付いた小さな靴跡。東へ続いている。', '折れた楔が落ちている。グラニアの刻印だ。', '焚き火の跡。灰がまだ温かい。', '靴跡が増えた。隠れ家はすぐ先だ。']),
    'ruxe_boars': dict(
        desc='油の樽を受け取り、火が尽きる前に灯台の村まで運ぼう。時間のうちに着けばその場で完了。\n光の柱を順に通る。角猪が道をふさぐが、倒さなくてもよい。',
        goal='灯台へ油を運ぶ %s/%s',
        brief='灯台の油が、もうすぐ切れるの。北西の道に油の樽を置いてあるから、火が消える前にここまで運んでくれる? 角猪が居座っているから気をつけて。', wait='樽は村の北西よ。突進は横へ避けて。',
        begin='油の樽を担いだ。灯台の火が消える前に走ろう!', done='油が間に合った。灯台の火が大きく燃え上がる。'),
    'milfen_bees': dict(
        desc='南の麦の野で、襲われた荷馬車の跡を 4 か所調べよう。調べ終えたその場で完了。\n光る所で少し立ち止まると調べられる。敵がそばに居る間は調べられない。',
        goal='荷馬車の跡を調べる %s/%s',
        brief='ミルフェンの交易組合だ。南の麦の野で、荷馬車が花蜂に襲われた。だが、花蜂は訳もなく荷を襲わん。何があったのか、跡を調べて来てくれ。', wait='麦の野は都の南西だ。蜂はまだ居るぞ。',
        done='原因が分かった。蜜の樽を運ぶ道を変えれば、蜂は襲って来ない。',
        clue=['散らばった干し草。車輪の跡が急に曲がっている。', '割れた樽。中身は蜜で、甘い匂いが残っている。', '蜜蝋の塊。花蜂の巣から削り取った物だ。', '壊された花蜂の巣。蜂は、盗まれた蜜を追って来たのだ。']),
    'elda_trail_patrol': dict(
        desc='苔むす林道で迷った旅人を、シルヴァラの近くまで送ろう。着いたその場で完了。\n近づくとついて来る。道中の 2 か所で苔狼が襲って来る。',
        goal='旅人を都まで送る %s/%s', who='迷った旅人',
        brief='シルヴァラのギルドへようこそ。南東の林道で、苔狼に囲まれて動けない旅人が居ます。迎えに行って、都まで送ってもらえますか?', wait='旅人は林道の途中です。離れすぎないように。',
        begin='迷った旅人「助かった……。森が鳴くたびに、道が変わる気がして」', done='迷った旅人「都の灯だ! ありがとう、冒険者さん」'),
    'canopy_hunt': dict(
        desc='大樹の下で、荷の番をする人を 60 秒守り抜こう。守り切ったその場で完了。\n青緑の輪の中に居る間だけ時が進む。荷番が倒れると、始めからやり直し。',
        goal='荷番を守る %s/%s 秒', who='荷番',
        brief='東の高台の狼が、木の下の荷を荒らしよる。荷番が一人で震えておるから、荷を上げ終えるまで守ってくれんか。', wait='荷番は木の下じゃ。輪から出るでないぞ。',
        begin='荷番「来た来た……! 荷を縛り終えるまで頼む!」', done='荷番「全部上がったよ。いやあ、寿命が縮んだ」'),
    'fen_lights': dict(
        desc='迷い火を、灯籠の輪まで誘い込んで納めよう。4 つでその場で完了。\n倒しても数えない。追わせながら、灯籠のそばへ連れて来よう。',
        goal='迷い火を灯籠へ納める %s/%s',
        brief='夜になると、東の沼から迷い火が来て網を焦がすの。おばあちゃんが言ってた。迷い火は、灯籠に入れてあげると帰れるんだって。4 つ、誘い込んであげて。', wait='灯籠は沼の手前に置いたよ。火は離れて撃ってくるから気をつけて。',
        begin='灯籠がひとつ、空のまま揺れている。迷い火を誘い込もう。', done='灯籠の中で、4 つの火が静かに揺れている。'),
    'hollow_watch': dict(
        desc='北の森の虚ろ人の足跡を追い、集まっている所を突き止めて倒そう。倒し終えたその場で完了。\n光る跡を見つけると、次の足跡が見えるようになる。',
        goal='虚ろ人の足跡を追う %s/%s',
        brief='北の森の虚ろ人が、少しずつ南へ下りてきている。裸足の足跡が残っているはずだ。どこへ集まっているのか、追って止めてくれ。', wait='足跡は虚ろの森の手前からだ。',
        done='虚ろ人は動かなくなった。南へ下りる者は、もう居ない。',
        clue=['裸足の足跡。歩幅がどれも同じだ。', '木の幹に爪の跡。同じ高さに、いくつも並んでいる。', '脱ぎ捨てられた外套。中の人は、寒さを忘れたらしい。', '足跡がひと所へ集まって行く。声がする。']),
    'glade_guard': dict(
        desc='参道の獣よけの灯を、火種が消える前に 5 つともそう。全部ともせばその場で完了。\n光の柱を順に通る。角鹿が道をふさぐが、倒さなくてもよい。',
        goal='獣よけの灯をともす %s/%s',
        brief='参道へ来る人が、角鹿に追われています。鹿は火を嫌うので、参道の 5 つの灯をともしてください。火種は長くは持ちません。', wait='火種は町の出口に。灯は南へ並んでいます。',
        begin='火種を受け取った。消える前に、参道の灯を順にともそう!', done='参道に 5 つの灯が並んだ。角鹿は遠巻きに見ている。'),
    'kiln_spiders': dict(
        desc='西の蜘蛛の巣の森で、戻らない木こりの跡を 4 か所調べよう。調べ終えたその場で完了。\n光る所で少し立ち止まると調べられる。敵がそばに居る間は調べられない。',
        goal='薪の山を調べる %s/%s',
        brief='西の蜘蛛の巣の森へ薪を取りに行った木こりが、昨日から戻らない。棘蜘蛛が巣くっている森だ。薪の山を回って、跡を調べてくれないか。', wait='薪の山は西の森に 4 つだ。糸玉に当たると足が鈍る。',
        done='木こりは無事に谷へ逃げていた。村へ知らせよう。',
        clue=['割りかけの薪。斧は、きちんと立てかけてある。', '糸に巻かれた弁当の包み。まだ手を付けていない。', '薪の山に引っかき傷。蜘蛛を斧の柄で追い払ったらしい。', '破れた巣と、谷へ下りる靴跡。糸を切って逃げたのだ。']),
    'calm_caravan_guard': dict(
        desc='隊商の轍で盗賊に狙われている商人を、カルマードの近くまで送ろう。着いたその場で完了。\n近づくとついて来る。道中の 2 か所で盗賊が襲って来る。',
        goal='商人を都まで送る %s/%s', who='はぐれた商人',
        brief='西の隊商の轍で、仲間とはぐれた商人が隠れている。盗賊に見つかる前に迎えに行って、都まで送ってくれ。', wait='商人は轍の途中だ。盗賊の目潰しの砂に気をつけろ。',
        begin='はぐれた商人「しっ……。奴ら、まだ近くに居る。都まで頼む」', done='はぐれた商人「積み荷より命だな。礼を言う」'),
    'calm_nomad_jackals': dict(
        desc='遊牧の天幕のそばで、駱駝を 60 秒守り抜こう。守り切ったその場で完了。\n青緑の輪の中に居る間だけ時が進む。駱駝が全部倒れると、始めからやり直し。',
        goal='駱駝を守る %s/%s 秒', who='遊牧の駱駝',
        brief='夜ごと、硬貨豺が駱駝を狙って来る。水を飲ませる間だけでいい、そばで見ていてくれ。', wait='駱駝は天幕の外の水場だ。輪から出るな。',
        begin='硬貨の鳴る音が近づいて来る。駱駝のそばを離れずに守ろう。', done='駱駝は水を飲み終え、のんびりと首を振った。'),
    'calm_grain_scarabs': dict(
        desc='硬貨転がしを、金の餌を置いた罠まで誘い込もう。4 匹でその場で完了。\n倒しても数えない。追わせながら、罠の輪へ連れて来よう。',
        goal='硬貨転がしを罠へ誘い込む %s/%s',
        brief='硬貨転がしが倉の壁に玉をぶつけて回る。殻が硬くて倒すのは骨だ。金の塊を餌に罠を掛けたから、4 匹、誘い込んでくれんか。', wait='罠は穀倉の道だ。玉転がしは横へ避けろよ。',
        begin='金の餌が光っている。硬貨転がしを輪の中へ誘い込もう。', done='硬貨転がしは餌に夢中だ。倉の壁は、これで守られた。'),
    'calm_mirage_foxes': dict(
        desc='駱駝を惑わせる蜃気楼の狐の足跡を追い、巣を突き止めて倒そう。倒し終えたその場で完了。\n光る跡を見つけると、次の足跡が見えるようになる。',
        goal='狐の足跡を追う %s/%s',
        brief='南の国境の砂丘で、蜃気楼の狐が駱駝を惑わせて隊列を乱す。姿は幻だが、足跡だけは本物だ。追って、巣を突き止めてくれないか。', wait='足跡は砂丘の手前からだ。幻は打てば消える。',
        done='幻は消えた。隊列はもう迷わない。',
        clue=['小さな足跡。周りの砂丘には、影が 3 つ映っている。', '足跡が途切れたように見える。……風下に続きがあった。', '額から落ちた硬貨。まだ陽炎をまとっている。', '巣の匂い。幻が濃くなって来た。']),
    'calm_windward_wraiths': dict(
        desc='砂原の水袋を受け取り、乾き切る前に地下水路の口まで運ぼう。時間のうちに着けばその場で完了。\n光の柱を順に通る。渇きの霊が寄って来るが、倒さなくてもよい。',
        goal='水袋を運ぶ %s/%s',
        brief='風上の砂原の水場から、水袋を運んでほしいのです。渇きの霊が水を吸うので、のんびりしていると乾いてしまいます。', wait='水場は村の東です。霊に囲まれたら、止まらずに抜けて。',
        begin='水袋が、もう軽くなり始めている。乾く前に走ろう!', done='水袋の水は、半分残っていた。水路の口に流し込む。'),
    'calm_wadi_vultures': dict(
        desc='涸れ川の底の崖で、古い刻み文を 4 か所写し取ろう。写し終えたその場で完了。\n光る所で少し立ち止まると写せる。敵がそばに居る間は写せない。',
        goal='崖の刻み文を写す %s/%s',
        brief='崖の刻み文を写したいのだが、火の羽の禿鷲が邪魔で近づけん。腕の立つ者なら写せるだろう。4 つ、頼めるか。', wait='刻み文は涸れ川の底だ。急降下の印から横へ避けるといい。',
        done='4 つの刻み文を写し終えた。続けて読むと、ひとつの祈りになる。',
        clue=['「水は、願う者の前から退く」', '「硬貨を投げた王は、井戸の底を見なかった」', '「鳥は火をまとい、乾いた川を見張る」', '「川が戻る日、名を呼べ」']),
    'glacion_wolves': dict(
        desc='坑の町への坂で立ち往生している荷運びを、グラシオンの近くまで送ろう。着いたその場で完了。\n近づくとついて来る。道中の 2 か所で霜牙狼が襲って来る。',
        goal='荷運びを都まで送る %s/%s', who='荷運び',
        brief='グラシオンのギルドへようこそ。西の坑の町へ下りる坂で、荷運びが霜牙狼に囲まれています。迎えに行って、都まで送ってもらえますか?', wait='荷運びは坂の途中です。狼は横腹を狙ってください。',
        begin='荷運び「荷車は置いて来た。命あっての荷だ……頼む」', done='荷運び「門だ! 今夜は温かい汁をおごらせてくれ」'),
    'ridge_ibex': dict(
        desc='湯の湧く所で、湯守を 60 秒守り抜こう。守り切ったその場で完了。\n青緑の輪の中に居る間だけ時が進む。湯守が倒れると、始めからやり直し。',
        goal='湯守を守る %s/%s 秒', who='湯守',
        brief='南の尾根の岩羊が下りてきて、湯船の縁を角で割っちまうんだよ。湯守が縁を直す間、守ってくれないかい。', wait='湯守は町の外の湯の口だよ。輪から出ないでおくれ。',
        begin='湯守「ひとつ直すと、ひとつ割られる。今日こそ終わらせるよ!」', done='湯守「よし、漏れない。ひと風呂浴びて行きな」'),
    'lake_sprites': dict(
        desc='霜の精を、焚き火の輪まで誘い込もう。4 体でその場で完了。\n倒しても数えない。追わせながら、火のそばへ連れて来よう。',
        goal='霜の精を焚き火へ誘い込む %s/%s',
        brief='夜になると、霜の精が氷の穴を凍らせて、網が下ろせないの。丘に焚き火をしておいたわ。温めると雪解け水になって、湖へ帰るのよ。4 体、誘い込んでくれる?', wait='焚き火は町の南東の丘よ。光を集めたら離れて。',
        begin='焚き火が燃えている。霜の精を、火のそばへ誘い込もう。', done='霜の精は澄んだ水になって、湖の方へ流れて行った。'),
    'pass_hunters': dict(
        desc='峠道に残る鍵狩りの足跡を追い、野営地を突き止めて倒そう。倒し終えたその場で完了。\n光る跡を見つけると、次の足跡が見えるようになる。',
        goal='鍵狩りの足跡を追う %s/%s',
        brief='峠道に、灰色の外套の商人に雇われた鍵狩りが居着いた。砦への道を探しているんだ。足跡を追って、野営地を突き止めてくれ。', wait='足跡は峠道の途中からだ。鉤を振りかぶったら横へ。',
        done='野営地に残った地図を焼いた。砦への道は、もう知られない。',
        clue=['重い靴跡。雪を払って隠そうとしている。', '折れた鉤の先。鍵の形に削りかけてある。', '灰色の布の切れ端。上等な織りだ。', '煙の匂い。野営地はすぐ先だ。']),
    'plateau_apes': dict(
        desc='霜の台地で湯の桶を受け取り、冷める前にフロスヴェイルまで運ぼう。時間のうちに着けばその場で完了。\n光の柱を順に通る。霜牙狼が寄って来るが、倒さなくてもよい。',
        goal='湯の桶を運ぶ %s/%s',
        brief='フロスヴェイルのギルドへようこそ。湯を運ぶ橇が、西の台地で大猿に壊されました。桶はまだ無事です。冷めて凍る前に、ここまで運んでもらえますか?', wait='桶は都の西の台地です。止まると、すぐ冷めます。',
        begin='桶から湯気が立っている。冷める前に走ろう!', done='湯はまだ熱い。聖堂の床が、ゆっくり温まって行く。'),
    'moor_leopards': dict(
        desc='都の東の雪原で、襲われた巡礼の跡を 4 か所調べよう。調べ終えたその場で完了。\n光る所で少し立ち止まると調べられる。敵がそばに居る間は調べられない。',
        goal='巡礼の跡を調べる %s/%s',
        brief='都へ下りる巡礼が、東の雪原で雪豹に襲われました。雪豹は本来、人を避けるはずなのに……。何があったのか、跡を調べてください。', wait='雪原は都グラシオンの東です。雪豹はまだ近くに居ます。',
        done='雪豹は子を探していただけだ。鍵狩りの檻のことを、僧院に知らせよう。',
        clue=['巡礼の灯籠。倒れたのではなく、そっと置かれている。', '赤い祈りの布。小さな牙の跡がある。子どもの雪豹だ。', '巡礼の鈴。鳴らないように、紐で縛ってある。', '空の檻と鍵狩りの印。巡礼は、捕まった子を逃がしたのだ。']),
    'marsh_patrol': dict(
        desc='棺の沼で立ち往生している旅人を、ノクティアの近くまで送ろう。着いたその場で完了。\n近づくとついて来る。道中の 2 か所で棺の亀が襲って来る。',
        goal='旅人を都まで送る %s/%s', who='墓参りの旅人',
        brief='棺の沼に、墓参りの旅人が取り残されています。棺の亀が人を閉じ込めるので、一人では動けないんです。都まで送ってもらえますか?', wait='旅人は沼の途中です。足元の印からは早めに出て。',
        begin='墓参りの旅人「棺の蓋が、ひとりでに開くんです……。どうか、都まで」', done='墓参りの旅人「帰って来られた。花は、来年また供えます」'),
    'reed_cutters': dict(
        desc='葦原で働く葦刈りを、60 秒守り抜こう。守り切ったその場で完了。\n青緑の輪の中に居る間だけ時が進む。葦刈りが全員倒れると、始めからやり直し。',
        goal='葦刈りを守る %s/%s 秒', who='葦刈り',
        brief='葦を刈りに出る者に、泥鰌が噛みつく。腹が硬貨でできてる、あの泥鰌だ。刈り終えるまで、そばで守ってくれ。', wait='葦刈りは村の外だ。輪から出るな。噛まれると血が止まらん。',
        begin='葦刈り「水が濁った。来るぞ、足元を見ててくれ!」', done='葦刈り「これだけあれば冬を越せる。助かった」'),
    'toad_pond_watch': dict(
        desc='蓮の目玉蛙を、縄の罠まで誘い込もう。4 匹でその場で完了。\n倒しても数えない。追わせながら、罠の輪へ連れて来よう。',
        goal='目玉蛙を罠へ誘い込む %s/%s',
        brief='池の蛙が、人を舌で引き寄せて踏みつぶす。蜜の塊を餌に縄の罠を掛けておいた。4 匹、誘い込んでくれ。', wait='罠は蛙の池のそばだ。舌に引かれても慌てるな。',
        begin='縄の罠に、蜜の餌。目玉蛙を輪の中へ誘い込もう。', done='蛙は縄の中で目を回している。池の底へ返してやろう。'),
    'peat_graves': dict(
        desc='墓土から這い出した屍人の跡を追い、集まる所を突き止めて鎮めよう。倒し終えたその場で完了。\n光る跡を見つけると、次の跡が見えるようになる。屍人は体力 4 割で起き上がる。',
        goal='屍人の跡を追う %s/%s',
        brief='墓土から屍人が這い出して、枯れ林へ向かっておる。引きずった跡を追って、集まる所で鎮めてやってくれ。', wait='跡は枯れ林の手前からじゃ。',
        done='屍人は土に還った。枯れ林に、静けさが戻る。',
        clue=['片足を引きずった跡。墓地の方から続いている。', '泥の付いた手形。何かを探して這っている。', '人形の糸が、枝から垂れている。呼ばれているのだ。', '跡が輪を描いている。ここに集まっている。']),
    'bell_mist': dict(
        desc='村から枯れ林まで並ぶ 5 つの小さな鐘を、響きが消える前に続けて鳴らそう。全部鳴らせばその場で完了。\n光の柱を順に通る。泥炭の屍人が寄って来るが、倒さなくてもよい。',
        goal='霧の鐘を鳴らす %s/%s',
        brief='東の枯れ林までの道に、霧よけの鐘が 5 つある。糸に絡まれて、もう長いこと鳴っておらん。ひとつの響きが消える前に、次を鳴らしておくれ。', wait='鐘は村の口から東へ並んでおる。止まるでないぞ。',
        begin='村の鐘が鳴った。響きが消える前に、次の鐘へ走ろう!', done='5 つの鐘が、ひとつの音になった。霧が林の奥へ退いて行く。'),
    'grave_flats_clear': dict(
        desc='墓所の原で、渡し守の墓を 4 か所回り、名を読み上げよう。読み終えたその場で完了。\n光る所で少し立ち止まると読める。敵がそばに居る間は読めない。',
        goal='渡し守の名を読む %s/%s',
        brief='西の墓所の原に、舟の亡霊が漂っています。名を呼ばれないまま送られた、渡し守たちです。墓を回って、名を読み上げてあげてください。', wait='墓所の原は都の西です。亡霊の錨に気をつけて。',
        done='4 人の名を呼び終えた。霧の向こうで、棹の音が遠ざかる。',
        clue=['「渡し守 ハツセ。川の始めを知る者」', '「渡し守 イサナ。最後の客に外套を貸す」', '「渡し守 トワ。舟を降りず」', '「渡し守 ミナモト。灯を消さずに待つ」']),
}

COMMON = {
    'mmmo.scene.ambush': '待ち伏せだ! 連れている人を守ろう。',
    'mmmo.scene.ambush_you': '物音がする。敵が寄って来た!',
    'mmmo.scene.den': '隠れ家を見つけた。残らず倒そう。',
    'mmmo.scene.clear_first': '敵を払ってから進もう',
    'mmmo.scene.guard_back': '輪の中へ戻ろう。離れている間は進まない',
    'mmmo.scene.busy': '敵がそばに居る間は、調べられない',
    'mmmo.scene.escort_fail': '連れていた人が倒れてしまった。始めの場所で、もう一度やり直せる。',
    'mmmo.scene.escort_lost': '連れていた人とはぐれてしまった。始めの場所で、もう一度やり直せる。',
    'mmmo.scene.guard_fail': '守り切れなかった。少し待てば、もう一度やり直せる。',
    'mmmo.scene.rush_fail': '間に合わなかった。出る所の輪に入れば、もう一度やり直せる。',
    'mmmo.scene.bar.time': 'あと %s 秒',
    'mmmo.scene.bar.health': '%sの体力',
    'mmmo.scene.bar.work': '調べている',
}
GUARD_SECONDS, PER_BLOCK, SLACK = 60, 4.6, 9
# 前の「倒す」依頼の、報酬の割合と倒した数(精鋭は雑魚 4 体分)。場面では倒す数が減るので、減った分の経験値を報酬に足して、合わせた量を前と同じにする
OLD = {
    'wataribe_wolves': (0.03, 5),
    'halven_wolves': (0.035, 6),
    'miel_bees': (0.035, 6),
    'grania_goblins': (0.04, 6),
    'ruxe_boars': (0.035, 4),
    'milfen_bees': (0.035, 5),
    'elda_trail_patrol': (0.035, 6),
    'canopy_hunt': (0.035, 5),
    'fen_lights': (0.035, 5),
    'hollow_watch': (0.045, 4),
    'glade_guard': (0.035, 3),
    'kiln_spiders': (0.035, 5),
    'calm_caravan_guard': (0.04, 5),
    'calm_nomad_jackals': (0.04, 6),
    'calm_grain_scarabs': (0.04, 4),
    'calm_mirage_foxes': (0.035, 4),
    'calm_windward_wraiths': (0.04, 4),
    'calm_wadi_vultures': (0.04, 3),
    'glacion_wolves': (0.035, 6),
    'ridge_ibex': (0.04, 5),
    'lake_sprites': (0.035, 5),
    'pass_hunters': (0.04, 5),
    'plateau_apes': (0.045, 12),
    'moor_leopards': (0.04, 4),
    'marsh_patrol': (0.021, 6),
    'reed_cutters': (0.024, 5),
    'toad_pond_watch': (0.024, 4),
    'peat_graves': (0.03, 4),
    'bell_mist': (0.03, 8),
    'grave_flats_clear': (0.027, 4),
}


sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import quest_scenes_more as MORE   # 2 回目の 23 件と、隠者の問答の謎解き(2026-12-24)
for mine, more in ((SCENES, MORE.SCENES), (DATA, MORE.DATA), (TEXT, MORE.TEXT), (OLD, MORE.OLD)): mine.update(more)


def ratio(q, kind, level):
    was, kills = OLD[q]
    pack = DATA[q]['pack']
    now = {'escort': pack * 2, 'guard': pack * 4, 'track': pack, 'inspect': pack * 2, 'lure': 0, 'rush': 0}[kind]
    return round(was + max(0, kills - now) / (12 + 2 * level), 3)   # 1 レベルに要る雑魚の数 = 12 + 2 × レベル(baseline.json)


def load(p):
    return json.load(open(p, encoding='utf-8'))


def plan():
    out = {}
    for q, s in SCENES.items():
        npc = load(os.path.join(RPG, 'npcs', load(os.path.join(RPG, 'quests', q + '.json'))['turn_in'] + '.json'))
        if '--new' in sys.argv and q in load(BAKED): continue   # まだ焼いていない物だけ
        out[q] = dict({'from': [int(npc['x'] // 1), int(round(npc['y'])), int(npc['z'] // 1)]}, **s)
    json.dump(out, open(PLAN, 'w'), indent=1)


def write():
    baked, lang = load(BAKED), load(LANG)
    for q, s in SCENES.items():
        b, d, t, k = baked[q], DATA[q], TEXT[q], s['kind']
        spots, spawns = b['spots'], b.get('spawns', [])
        scene = {'spots': spots}
        if 'trail' in b: scene['trail'] = b['trail']
        if spawns: scene['spawns'] = spawns
        scene.update(mobs=['mmmo:' + m for m in d['mobs']], pack=d['pack'])
        for key in ('who', 'wards', 'foot'):
            if key in d: scene[key] = d[key]
        if k == 'rush': scene['seconds'] = round(b['length'] / PER_BLOCK + SLACK)
        props = []
        for n, p in enumerate(d.get('props', [])):
            if len(p) == 2: at, block = spots[p[0]], p[1]                       # 点の上
            else: at, block = [spots[0][0] + p[1], spots[0][1], spots[0][2] + p[2]], p[0]    # 真ん中からのずれ
            if k in ('rush', 'inspect') and len(p) == 2: at = [at[0] + 1, at[1], at[2]]      # 立つ所をふさがない
            props.append({'block': 'minecraft:' + block, 'at': at, 'yaw': (n * 37 + 12) % 90 if block in ('barrel', 'hay_block', 'oak_log') else 0})
        if props: scene['props'] = props
        json.dump(scene, open(os.path.join(RPG, 'quest_scenes', q + '.json'), 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
        count = {'escort': 1, 'guard': GUARD_SECONDS, 'track': len(spots), 'inspect': len(spots), 'lure': 4, 'rush': len(spots) - 1}[k]
        path = os.path.join(RPG, 'quests', q + '.json')
        quest = load(path)
        quest['objectives'] = [{'type': k, 'target': q, 'count': count, 'x': spots[0][0], 'z': spots[0][2], 'radius': 8}]
        quest['exp_ratio'] = ratio(q, k, quest['level'])
        with open(path, 'w', encoding='utf-8') as f:
            f.write(json.dumps(quest, ensure_ascii=False, indent=2) + '\n')
        lang['quest.mmmo.%s.desc' % q] = t['desc']
        if 'name' in t: lang['quest.mmmo.' + q] = t['name']
        for key in ('goal', 'who', 'begin', 'done'):
            if key in t: lang['quest.mmmo.%s.%s' % (q, key)] = t[key]
        for n, c in enumerate(t.get('clue', [])): lang['quest.mmmo.%s.clue.%d' % (q, n + 1)] = c
        for key in ('brief', 'wait'):
            at = 'dialogue.mmmo.%s.%s_%s' % (quest['turn_in'], q, key)
            assert at in lang, at
            lang[at] = t[key]
    for q, (brief, hint) in MORE.RIDDLES.items():
        path = os.path.join(RPG, 'quests', q + '.json')
        quest = load(path)
        o = quest['objectives'][0]
        quest['objectives'] = [{'type': 'riddle', 'target': o['target'], 'count': o['count']}]
        with open(path, 'w', encoding='utf-8') as f:
            f.write(json.dumps(quest, ensure_ascii=False, indent=2) + '\n')
        ask = brief.split('答えは、')[1].rsplit('。', 2)[0]
        ask = ask[:-2] if ask.endswith('じゃ') else ask
        lang['quest.mmmo.%s.desc' % q] = '「%s」。\n問いの答えを見つけて %d 体倒し、隠者ゲンサイに答えを伝えよう。名前も居場所も教えてくれない。もう一度話すと、手がかりがもらえる。' % (ask, o['count'])
        lang['dialogue.mmmo.gensai.%s_brief' % q], lang['dialogue.mmmo.gensai.%s_wait' % q] = brief, hint
    lang['dialogue.mmmo.eira.cols_keepers_brief'] = '削られた 1 行の続きは、台地のもっと奥にあるはずです。鍵狩りも、もう台地へ入っています。凍った鍵守りと鍵狩りを、4 体ずつ退けてください。'   # 前の依頼が銘に変わったので
    lang.update(COMMON)
    with open(LANG, 'w', encoding='utf-8') as f:
        f.write(json.dumps(lang, ensure_ascii=False, indent=2) + '\n')


if __name__ == '__main__':
    if '--plan' in sys.argv: plan()
    else: write()
