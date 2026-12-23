"""P1 の NPC・会話・依頼の JSON と、その文(ja_jp.json)を1か所から書く。python3 tools/gen_story.py
文はここだけで直す(JSON と言語の両方を書き直す)。会話の決まりは npc/Dialogue.java のコメント。
"""
from gen_new_skills import SHOP_BOOKS as NEW_BOOKS   # 新しいアクティブスキルのスキルブック(2026-11-16)
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')

# 最初の町の NPC の立つ所は町の型の一覧(tools/gen_town1.py が書く mmmo_stamps/town1.json)が正(作り直し 2026-11-18)。
# 型で組んだ町(町の一覧, 中心の x, 地面の高さ, 中心の z)。ハルヴェンは tools/gen_ranch.py(作り直し 2026-11-18)
_TOWNS = [('town1.json', 0, 70, 420), ('halven.json', -450, 71, -60), ('grania.json', 420, 66, -800), ('shiosaki.json', -480, 66, 520), ('luxe.json', 650, 74, 120), ('wataribe.json', -130, 65, -200), ('ashihara.json', -250, 69, -820), ('miel.json', 220, 85, -580), ('silvara.json', -1450, 73, -1000), ('milfen.json', 460, 70, 250), ('torva.json', -1062, 65, -1582), ('hanamiya.json', -1660, 78, -1290), ('mycela.json', -1290, 72, -1440), ('canopia.json', -1730, 70, -2060), ('noll.json', -1840, 80, -1060), ('ashibe.json', -1560, 66, -1700), ('sumika.json', -1180, 70, -1760), ('shizuku.json', -1300, 72, -2440), ('calmard.json', -1300, 71, -3300), ('zahra.json', -1380, 70, -3620), ('milha.json', -1660, 68, -3760), ('wadia.json', -1980, 72, -3120), ('hufra.json', -1000, 70, -3150), ('garfa.json', -1700, 70, -3400), ('azal.json', -1950, 68, -3550), ('hawa.json', -850, 69, -3540), ('selka.json', -1500, 68, -3900)]   # WorldLayout.TOWN・ranch・quarry(段 0 の高さ)・fishing・lighthouse
_T1_SPOTS = {}
for _f, _x, _y, _z in _TOWNS:
    for _b in json.load(open(os.path.join(ROOT, 'src/main/resources/mmmo_stamps', _f), encoding='utf-8'))['buildings']:
        for _n, (_u, _yy, _w, _yaw) in _b['spots'].items():
            _T1_SPOTS[_n] = (_x + _u, _y + _yy, _z + _w, _yaw)


class _Npcs(dict):
    """NPC の表。型で組んだ町の NPC は、入れる時に町の型の立つ所へ置き換える。"""

    def __setitem__(self, k, v):
        if k in _T1_SPOTS:
            x, y, z, yaw = _T1_SPOTS[k]
            v = (v[0], v[1], x, y, z, float(yaw)) + tuple(v[6:])
        super().__setitem__(k, v)

    def update(self, d=(), **kw):
        for k, v in dict(d, **kw).items():
            self[k] = v


# NPC: 名前 → (表示名, 絵, x, y, z, 向き)。最初の町の NPC は上の _Npcs が町の型の立つ所へ置き換える
NPCS = _Npcs()
NPCS.update({
    'rina': ('受付のリナ', 'rina', -9, 71, 390, 0.0, 'guild'),
    'garou': ('ギルド長ガロウ', 'garou', 9, 71, 388, 0.0, 'quest'),
    'ord': ('狩人オルド', 'ord', 59, 71, 406, 0.0, 'quest'),
    # P2a: 店・修理・倉庫(町の東と西の家)
    'mira': ('商人ミラ', 'mira', -32, 71, 445, -90.0, 'merchant'),
    'dolg': ('鍛冶屋ドルグ', 'dolg', -53, 71, 407, -90.0, 'smith'),
    'selma': ('銀行員セルマ', 'selma', 34, 71, 431, 90.0, 'bank'),
    # 最初の町の専用の施設(依頼者の決定 2026-11-14)。取引所は建物と人だけ(依頼者の決定 2026-11-15: 今は作らない)。宿・不動産屋・貸し馬屋は仕組みあり
    'harlan': ('武器屋ハーラン', 'harlan', -31, 71, 405, -90.0, 'merchant'),
    'greta': ('防具屋グレタ', 'greta', -31, 71, 431, -90.0, 'merchant'),
    'eldwin': ('鑑定士エルドウィン', 'eldwin', 31, 71, 405, 90.0, 'identifier'),
    'bertram': ('取引所のベルトラム', 'bertram', -9, 71, 452, 180.0, 'market'),   # 交易場の係(2026-11-20)
    'clara': ('不動産屋クララ', 'clara', 31, 71, 446, 90.0, 'estate'),   # 役目 estate = 地図の不動産屋の印(2026-11-23)
    'tobin': ('馬番トビン', 'tobin', 50, 71, 438, 180.0, 'merchant'),
    'hanna': ('宿の女将ハンナ', 'hanna', 56, 71, 402, 0.0, 'inn'),   # 宿屋(依頼者の指示 2026-11-15。economy/Inn)
})


def talk(npc):
    _, _, x, _, z, _, _ = NPCS[npc]
    return dict(type='talk', target=npc, count=1, x=x, z=z, radius=3)


# 店: 名前 → (見出し, 売り物のレベル, 買い取るか, 修理するか, スキルブック [(スキル, 値段の目安のレベル)], 強化とカードの付け外しをするか, そのまま渡す品 [(アイテム, 値段の目安のレベル)])。売り物は装備の基礎アイテム全部(ノーマル・個体差なし)。値段は基準表の式
GEAR_ITEMS = ['sword', 'spear', 'dagger', 'bow', 'staff', 'helm', 'armor', 'greaves', 'boots', 'ring', 'necklace', 'bracelet']
SHOPS = {
    'general': ('ミラの雑貨', [], False, False, [('revive', 3)] + NEW_BOOKS['general'], False, [('card_pack', 5)]),
    'smith': ('ドルグの鍛冶場', [], True, True, [], True, [], dict(identify=True)),
}
# Wynncraft の店(依頼者の指示 2026-11-13): 品の種類ごとの店(武器・防具・装飾品・薬・巻物)が、その町のレベルの品を決まった値段で売る。
# 買い取りと鑑定は鍛冶屋(Wynncraft の Blacksmith と Identifier)。都シルヴァラは店ごとに人が立ち、他の町と村は商人の会話から選ぶ
WEAPONS = ['sword', 'spear', 'dagger', 'bow', 'staff']
ARMORS = ['helm', 'armor', 'greaves', 'boots']
ACCESSORIES = ['ring', 'necklace', 'bracelet']
BREWS = ['heal_tonic', 'mana_tonic', 'cure_tonic']
# 町: 名前 → (表示の短い名前, 売る品のレベル, 前の版の巻物の行き先(今は使わない))。巻物の値段はその町のレベル(TOWN_LEVEL)
TOWN_LEVEL = {'town': 5, 'silvara': 10, 'torva': 10, 'hanamiya': 12, 'mycela': 12, 'noll': 12, 'ashibe': 14, 'sumika': 14, 'canopia': 16, 'shizuku': 18}
ELDA_TOWNS = ['silvara', 'torva', 'hanamiya', 'mycela', 'noll', 'ashibe', 'sumika', 'canopia', 'shizuku']
MARKETS = {
    'town': ('リーフェ', [1, 4, 7, 10], ['silvara']),
    'silvara': ('シルヴァラ', [10, 13, 16, 19], [t for t in ['town'] + ELDA_TOWNS if t != 'silvara']),
    'torva': ('トルヴァ', [10, 12], [t for t in ['town'] + ELDA_TOWNS if t != 'torva']),
    'hanamiya': ('ハナミヤ', [12, 14], [t for t in ['town'] + ELDA_TOWNS if t != 'hanamiya']),
    'mycela': ('マイセラ', [12, 14], [t for t in ['town'] + ELDA_TOWNS if t != 'mycela']),
    'noll': ('ノル', [12, 14], [t for t in ['town'] + ELDA_TOWNS if t != 'noll']),
    'ashibe': ('アシベ', [14, 16], [t for t in ['town'] + ELDA_TOWNS if t != 'ashibe']),
    'sumika': ('スミカ', [14, 16], [t for t in ['town'] + ELDA_TOWNS if t != 'sumika']),
    'canopia': ('カノピア', [16, 18], [t for t in ['town'] + ELDA_TOWNS if t != 'canopia']),
    'shizuku': ('シズク', [18, 20], [t for t in ['town'] + ELDA_TOWNS if t != 'shizuku']),
}
# 装飾品屋は無くした(依頼者の指示 2026-11-16)。装飾品は作るか拾う
MARKET_KINDS = [('weapon', '武器屋', '武器を見る'), ('armor', '防具屋', '防具を見る'),
                ('potion', '薬屋', '薬を見る'), ('scroll', '巻物屋', '転移の巻物を見る')]
for _m, (_name, _levels, _dests) in MARKETS.items():
    SHOPS[_m + '_weapon'] = (_name + 'の武器屋', _levels, False, False, [], False, [], dict(gear=WEAPONS))
    SHOPS[_m + '_armor'] = (_name + 'の防具屋', _levels, False, False, [], False, [], dict(gear=ARMORS))
    SHOPS[_m + '_potion'] = (_name + 'の薬屋', [], False, False, [], False, [(b, lv) for lv in _levels for b in BREWS])
    SHOPS[_m + '_scroll'] = (_name + 'の巻物屋', [], False, False, [], False, [], dict(scrolls=[TOWN_LEVEL.get(_m, 1)]))
SHOPS['silvara_identify'] = ('シルヴァラの鑑定所', [], False, False, [], False, [], dict(identify=True))
SHOPS['town_identify'] = ('リーフェの鑑定所', [], False, False, [], False, [], dict(identify=True))
# 貸し馬屋(依頼者の決定 2026-11-15): 馬の笛(初めて吹くと自分の馬になる)
SHOPS['town_stable'] = ('リーフェの貸し馬屋', [], False, False, [], False, [('mount_whistle', 5)])


# 商人の会話の「雑貨を見る」の店(地域ごと)。無い町はエルダの雑貨
MARKET_GENERAL = {'town': 'general'}


def market_choices(market, general):
    """商人の会話の選択肢: 品の種類ごとの店と、雑貨(スキルブックとカードパック)。"""
    out = [(label, [], ['shop:%s_%s' % (market, kind)], None) for kind, _, label in MARKET_KINDS]
    return out + [('雑貨を見る', [], ['shop:' + general], None), ('やめておく', [], [], None)]

# メインクエストの章(序章 = 0)。ここに無い依頼はメインでない。関所と、先の章のメインの受注の条件に使う(world/Gates、quest/QuestRunner)
MAIN_CHAPTER = {'guild_register': 0, 'slime_trouble': 0, 'wolf_fangs': 0, 'woods_and_goblins': 0, 'gale_warden': 0}

# 依頼: 名前 → (表示名, 説明, 目安のレベル, 先の依頼, 目標, 経験値の割合, 報告先)
QUESTS = {
    'guild_register': ('ギルド登録', 'ギルドに冒険者として登録した。奥にいるギルド長ガロウに挨拶しよう。', 1, [],
                       [talk('garou')], 0.6, 'garou'),
    'slime_trouble': ('草原の異変', '町の北の草原で、スライムが増えている。3体倒してリナに報告しよう。\n押し潰しの溜め(黄の渦の印)には、スキル(1〜4)を当てると崩せる。', 1, ['guild_register'],
                      [dict(type='kill', target='mmmo:meadow_slime', count=3, x=0, z=280, radius=60)], 0.8, 'rina'),
    'wolf_fangs': ('牙の群れ', '西の丘の平原狼から、狼の牙を3本集めて狩人オルドに渡そう。\n飛びかかり(赤い剣の印)は、構えた直後のガード(R)でパリィすると崩せる。', 3, ['slime_trouble'],
                   [dict(type='deliver', target='mmmo:wolf_fang', count=3, x=-260, z=60, radius=70)], 0.8, 'ord'),
    'woods_and_goblins': ('森とゴブリン', '東の森の角猪を2頭、北のゴブリンの野営地のゴブリンを4体倒して、ガロウに報告しよう。\n盾構え・逆立て(青い盾の印)は、スキルを当てると崩せる。角猪は背中が弱い。', 5, ['wolf_fangs'],
                          [dict(type='kill', target='mmmo:horned_boar', count=2, x=250, z=-60, radius=70),
                           dict(type='kill', target='mmmo:goblin', count=4, x=90, z=-330, radius=55)], 0.9, 'garou'),
    'gale_warden': ('古の風穴', '町の北の果てにある古の風穴へ行き、奥に棲む風穴の番人を倒して、ガロウに報告しよう。\n足元の赤い円は大技の範囲。踏み鳴らしは跳べば当たらない。突進と嵐の後に胸の核が開いたら、正面から攻めよう。', 8, ['woods_and_goblins'],
                    [dict(type='reach', count=1, x=0, z=-480, radius=8),
                     dict(type='kill', target='mmmo:gale_warden', count=1, x=0, z=-630, radius=14)], 1.5, 'garou'),
}

# 会話: NPC → (入口の一覧 [(条件, 節)], 節 {名前: (文, 行い, [(選択肢の文, 条件, 行い, 次)])})
DIALOGUES = {
    'rina': ([(['no_class'], 'welcome'), (['quest_ready:slime_trouble'], 'slime_done'), (['quest_active:guild_register'], 'go_master'),
              (['quest_active:slime_trouble'], 'slime_wait'), ([], 'idle')], {
        'welcome': ('ようこそ、リーフェの冒険者ギルドへ!見ない顔ですね。冒険者の登録をしていきますか?', [], [
            ('はい、お願いします', [], [], 'explain'), ('また今度', [], [], None)]),
        'explain': ('では、あなたの戦い方を選んでください。戦士は長い槍で間合いの外から突き、薙ぎ払います。騎士は剣と盾を持ち、敵を引きつけて仲間を守ります。暗殺者は短剣の手数と急所への一撃、背後を取る動きが持ち味です。弓手は離れた所から矢を射かけます。魔導士は杖から魔力を放ち、火と氷の魔法を操ります。', [], [
            ('戦士になる', [], ['class:warrior', 'accept:guild_register', 'guide'], 'registered'),
            ('騎士になる', [], ['class:knight', 'accept:guild_register', 'guide'], 'registered'),
            ('暗殺者になる', [], ['class:assassin', 'accept:guild_register', 'guide'], 'registered'),
            ('弓手になる', [], ['class:archer', 'accept:guild_register', 'guide'], 'registered'),
            ('魔導士になる', [], ['class:mage', 'accept:guild_register', 'guide'], 'registered'),
            ('もう少し考える', [], [], None)]),
        'registered': ('登録しました!武器はそれを使ってください。「冒険者の心得」も渡しておきますね。最後に、奥のギルド長ガロウに挨拶をお願いします。', [], []),
        'go_master': ('ギルド長のガロウなら、この部屋の奥にいますよ。', [], [
            ('振り直しの費用を聞く', ['has_class'], ['respec_quote'], None), ('ステータスを振り直す', ['has_class'], ['respec'], None), ('またね', [], [], None)]),
        'slime_wait': ('スライムは町の北の草原に出ます。押し潰しの溜めには、スキルを当てると崩せますよ。', [], [
            ('振り直しの費用を聞く', ['has_class'], ['respec_quote'], None), ('ステータスを振り直す', ['has_class'], ['respec'], None), ('またね', [], [], None)]),
        'slime_done': ('スライム退治、お疲れさまでした!報告を受け付けますね。', [], [('報告する', [], ['complete:slime_trouble'], 'slime_thanks')]),
        'slime_thanks': ('これで草原も少し落ち着くはず。次の仕事はガロウから聞いてください。', [], []),
        'idle': ('冒険者ギルドへようこそ。困ったことがあれば、いつでもどうぞ。ステータスの振り直しも、ここで承ります。', [], [
            ('振り直しの費用を聞く', ['has_class'], ['respec_quote'], None), ('ステータスを振り直す', ['has_class'], ['respec'], None), ('またね', [], [], None)]),
    }),
    'garou': ([(['quest_ready:guild_register'], 'awaken'), (['quest_ready:gale_warden'], 'gale_done'), (['quest_active:gale_warden'], 'gale_wait'),
               (['quest_done:woods_and_goblins', 'quest_can:gale_warden'], 'gale_brief'), (['quest_ready:woods_and_goblins'], 'woods_done'),
               (['quest_done:wolf_fangs', 'quest_can:woods_and_goblins'], 'woods_brief'), (['quest_done:slime_trouble', 'quest_none:wolf_fangs'], 'see_hunter'),
               (['no_class'], 'need_register'), ([], 'idle')], {
        'awaken': ('お前が新入りか。……ほう、いい目をしている。近ごろ、歪んだ願いから生まれた魔物が増えている。', [], [
            ('どうすればいい?', [], ['complete:guild_register', 'accept:slime_trouble'], 'slime_brief')]),
        'slime_brief': ('まずは北の草原のスライムだ。3体倒してリナに報告しろ。奴が体を縮めて震えたら、押し潰しの合図だ。頭の上の黄の渦の印は「溜め」。スキルを当てれば崩れる。', [], []),
        'see_hunter': ('西の丘で狼が騒いでいる。狩人のオルドが困っていたぞ。東の家に寄ってやれ。', [], []),
        'woods_brief': ('牙の件、オルドから聞いた。次は東の森と北の野営地だ。角猪を2頭、ゴブリンを4体。盾を構えた奴には、スキルを叩き込め。', [], [
            ('引き受ける', [], ['accept:woods_and_goblins'], None)]),
        'woods_done': ('よくやった。だが、奴らが騒ぐ理由は北の「古の風穴」にあるらしい。……準備ができたら、また話そう。', [], [('報告する', [], ['complete:woods_and_goblins'], None)]),
        'gale_brief': ('ゴブリンどもが逃げていく先、町の北の果ての古の風穴に「番人」がいる。風をまとう巨体だ。胸の核が開いた時が好機だと、古い記録にある。足元の赤い印には踏み込むな。……行けるか?', [], [
            ('行く', [], ['accept:gale_warden'], None), ('もう少し鍛える', [], [], None)]),
        'gale_wait': ('風穴は町の北の果てだ。中の広間は入ると封じられる。番人は体力が半分を切ると吠えて暴れ出す。突進や嵐の後の隙に、胸の核を狙え。', [], []),
        'gale_done': ('番人を倒したか!これで風も鎮まるだろう。お前はもう立派なリーフェの冒険者だ。', [], [('報告する', [], ['complete:gale_warden'], 'gale_thanks')]),
        'gale_thanks': ('だが、歪んだ願いの源はまだ遠い。……今は休め。次の道は、また示す。', [], []),
        'need_register': ('まずは受付のリナに登録してもらえ。', [], []),
        'idle': ('鍛錬を怠るなよ。', [], []),
    }),
    'ord': ([(['quest_ready:wolf_fangs'], 'fang_done'), (['quest_active:wolf_fangs'], 'fang_wait'), (['quest_can:wolf_fangs'], 'fang_brief'), ([], 'idle')], {
        'fang_brief': ('ギルドの新入りか。西の丘の狼が群れで人を襲うようになった。牙を3本持ってきてくれないか。奴らは低く構えてから飛びかかってくる。赤い剣の印が見えたら、ガードを構えた瞬間に受け止めろ。崩れたところを叩け。', [], [
            ('引き受ける', [], ['accept:wolf_fangs'], None), ('今は無理だ', [], [], None)]),
        'fang_wait': ('牙は3本だ。飛びかかりを避けても、着地した後は隙だらけだぞ。', [], []),
        'fang_done': ('おお、牙が3本!助かった。礼を受け取ってくれ。', [], [('渡す', [], ['complete:wolf_fangs'], 'fang_thanks')]),
        'fang_thanks': ('ガロウにも伝えておく。次の仕事はあいつに聞いてくれ。', [], []),
        'idle': ('平原は広い。迷ったら冒険者の心得を開くといい。', [], []),
    }),
    # ミラ: 店(パッシブの通常の枠を開く依頼 2 件は廃止: 依頼者 2026-12-07「通常の枠 4・依頼の +2 は廃止」)
    'mira': ([([], 'idle')], {
        'idle': ('いらっしゃい!雑貨に薬に転移の巻物、旅の小物はうちで揃うよ。武器はハーラン、防具はグレタの店へ。要らない装備はドルグの鍛冶場が買い取ってくれる。', [],
                 [('雑貨を見る', [], ['shop:general'], None), ('薬を見る', [], ['shop:town_potion'], None), ('転移の巻物を見る', [], ['shop:town_scroll'], None), ('やめておく', [], [], None)]),
    }),
    'greta': ([([], 'idle')], {
        'idle': ('兜も鎧も靴も。身を守る物ならここだよ。', [],
                 [('防具を見る', [], ['shop:town_armor'], None), ('やめておく', [], [], None)]),
    }),
    'dolg': ([([], 'idle')], {
        'idle': ('要らない装備は買い取るぞ。拾ったばかりの未鑑定の品も、ここで鑑定してやる。', [], [('買い取り・鑑定・修理を頼む', [], ['shop:smith'], None), ('やめておく', [], [], None)]),
    }),
    'selma': ([([], 'idle')], {
        'idle': ('リーフェ銀行へようこそ。お荷物をお預かりします。', [], [('倉庫を開く', [], ['bank'], None), ('やめておく', [], [], None)]),
    }),
}


# ================================================================== 第1章 エルダ大森林(P4)
# 依頼者の決定 2026-11-13: 筋は A「精霊と茸の根」、メイン 6(7 件目はダンジョンとボスと一緒に)+ サブ 20、
# 都と町に施設(商人・鍛冶・依頼人。都は受付と銀行も)、村は依頼人と商人。分岐は作らない。
# NPC の立つ所は、建物の中か広場の、立てて転移地点から歩いて行ける所(GameTest eldaNpcsStandAndAreReachable)。
NPCS.update({
    # 都シルヴァラ
    'yunis': ('受付のユニス', 'yunis', -1436, 74, -1015, 43.0, 'guild'),
    'sena': ('精霊の巫女セナ', 'sena', -1450, 74, -1055, 0.0, 'quest'),
    'faro': ('商人ファロ', 'faro', -1436, 74, -993, 117.0, 'merchant'),
    'bran': ('鍛冶屋ブラン', 'bran', -1481, 74, -991, -106.0, 'smith'),
    'iris': ('銀行員イリス', 'iris', -1464, 74, -993, -117.0, 'bank'),
    'fenna': ('交易場のフェンナ', 'fenna', -1446, 74, -965, 90.0, 'market'),   # 交易場の係(2026-11-20。立つ所は東の市場の屋根の売り場: gen_silvara)
    # 都の専門店と鑑定所(市場の屋根の下)
    'galen': ('武器屋ガレン', 'galen', -1464, 74, -968, 90.0, 'merchant'),
    'berta': ('防具屋ベルタ', 'berta', -1460, 74, -968, -90.0, 'merchant'),
    'neri': ('薬屋ネリ', 'neri', -1440, 74, -968, 90.0, 'merchant'),
    'oska': ('巻物屋オスカ', 'oska', -1436, 74, -968, -90.0, 'merchant'),
    'viktor': ('鑑定士ヴィクトル', 'viktor', -1440, 74, -960, 90.0, 'identifier'),
    # 川港の町トルヴァ
    'kael': ('渡し守ケイル', 'kael', -1110, 66, -1600, -38.0, 'quest'),
    'nadia': ('商人ナディア', 'nadia', -1103, 66, -1570, -150.0, 'merchant'),
    'hugo': ('鍛冶屋フーゴ', 'hugo', -1097, 66, -1555, -178.0, 'smith'),
    # 桜の社の町ハナミヤ
    'tsubaki': ('宮守ツバキ', 'tsubaki', -1639, 84, -1272, 101.0, 'quest'),
    'mizuho': ('商人ミズホ', 'mizuho', -1643, 84, -1288, 55.0, 'merchant'),
    'tetsu': ('鍛冶屋テツ', 'tetsu', -1677, 84, -1286, -60.0, 'smith'),
    # 茸の町マイセラ
    'pell': ('薬師ペル', 'pell', -1270, 74, -1460, 31.0, 'quest'),
    'moro': ('茸番モロ', 'moro', -1290, 73, -1433, 0.0, 'quest'),
    'lila': ('商人リラ', 'lila', -1272, 73, -1420, 111.0, 'merchant'),
    'gorm': ('鍛冶屋ゴルム', 'gorm', -1311, 73, -1420, -108.0, 'smith'),
    # 村
    'willow': ('長老ウィロウ', 'willow', -1734, 71, -2062, -63.0, 'quest'),
    'timo': ('商人ティモ', 'timo', -1730, 71, -2076, 0.0, 'merchant'),
    'hob': ('村長ホブ', 'hob', -1844, 81, -1055, -63.0, 'quest'),
    'pip': ('商人ピップ', 'pip', -1855, 81, -1076, -33.0, 'merchant'),
    'nami': ('網元ナミ', 'nami', -1595, 67, -1702, -63.0, 'quest'),
    'yoshi': ('商人ヨシ', 'yoshi', -1592, 67, -1716, -4.0, 'merchant'),
    'kuro': ('炭焼きクロ', 'kuro', -1184, 71, -1758, -63.0, 'quest'),
    'suzu': ('商人スズ', 'suzu', -1193, 71, -1738, -144.0, 'merchant'),
    'alden': ('調査員アルデン', 'alden', -1301, 73, -2407, 27.0, 'quest'),
    'tove': ('商人トーヴェ', 'tove', -1310, 73, -2409, -49.0, 'merchant'),
})

SHOPS.update({
    'elda_general': ('森の雑貨', [], False, False, [('revive', 10)] + NEW_BOOKS['elda_general'], False, [('card_pack', 15)]),
    'elda_smith': ('森の鍛冶場', [], True, True, [], True, [], dict(identify=True)),
})

# 狩場(エルダ)。依頼の目的地の中心と半径
Z = {'mossy_trail': (-1225, -900, 60), 'blossom_bank': (-870, -1300, 60), 'spore_hollow': (-1300, -1220, 55), 'west_glade': (-1650, -1080, 55),
     'rootdeep': (-2100, -1280, 55), 'cap_wilds': (-2000, -1430, 60), 'fen_lights': (-1430, -1740, 55), 'webwood': (-1650, -1930, 55),
     'east_heights': (-950, -2050, 60), 'wild_caps': (-1750, -2350, 60), 'hollow_wood': (-1200, -2360, 55), 'divide_foot': (-1560, -2440, 55)}


def kill(mob, n, zone):
    x, z, r = Z[zone]
    return dict(type='kill', target='mmmo:' + mob, count=n, x=x, z=z, radius=r)


def deliver(item, n, zone):
    x, z, r = Z[zone]
    return dict(type='deliver', target='mmmo:' + item, count=n, x=x, z=z, radius=r)


def talk(npc):
    _, _, x, _, z, _, _ = NPCS[npc]
    return dict(type='talk', target=npc, count=1, x=x, z=z, radius=3)


def reach(name, x, z, r):
    """到達の目標。name = 目標の名前(到達は名前で数える。同じ名前の目標が別の依頼にあると一緒に数わるので、依頼ごとに別の名前にする)。"""
    return dict(type='reach', target=name, count=1, x=x, z=z, radius=r)


# 依頼(エルダ): 名前 → (表示名, 説明, 目安のレベル, 先の依頼, 目標, 経験値の割合, 報告先, 依頼人, 頼む文, 待つ文, 報告の文, お礼の文)
STORY = {
    # ---- メイン(第1章)
    'elda_call': ('西の森へ', '西のエルダ大森林で、人が願いを失う事件が続いている。都シルヴァラの巨木の根元の祠へ行き、精霊の巫女セナに会おう。\n街道を西へ進めば、森の都に着く。', 10, ['gale_warden'],
                  [reach('silvara', -1450, -1000, 30), talk('sena')], 1.0, 'sena', 'garou',
                  '番人の件の後、西の森から知らせが届いた。エルダの村で、人が「願い」を失って抜け殻のようになっているという。都シルヴァラの精霊の巫女が、冒険者を探している。……お前の出番だ。',
                  'シルヴァラは街道を西へ進んだ森の都だ。巨木の根元に祠がある。', '', ''),
    'spirit_plea': ('精霊の願い', '北の廃村シズクの調査の野営にいる調査員アルデンを訪ねよう。都の南東の苔むす林道で、道を塞ぐ苔狼を 4 体倒そう。\n苔狼は群れで来る。1 体を打つと仲間が集まる。跳びかかり(赤い円)は避けて、着地の隙に打とう。', 11, ['elda_call'],
                    [kill('moss_wolf', 4, 'mossy_trail'), talk('alden')], 1.0, 'alden', 'sena',
                    'よく来てくださいました。わたしはセナ。この巨木に宿る精霊に仕える者です。……精霊さまは、ひと月前から眠ったまま目を覚ましません。同じ頃から、北の村シズクの人々が願いを失いました。調査員のアルデンさんが野営しています。どうか、力を貸してください。',
                    'シズクは街道を北へ、分水嶺の麓です。南東の林道の苔狼が荒れていて、旅人が通れません。',
                    '君がセナさまの言っていた冒険者か。林道の狼を片付けてくれたそうだね。助かったよ。', '君が来てくれてよかった。村の様子は、自分の目で見てほしい。'),
    'hollow_village': ('虚ろの村', '廃村シズクを調べよう。干上がった願いの泉、北の崩れた祈り場、西の墓所を見て回り、アルデンに伝えよう。', 12, ['spirit_plea'],
                       [reach('shizuku_spring', -1300, -2440, 6), reach('shizuku_shrine', -1300, -2472, 7), reach('shizuku_graves', -1332, -2450, 8)], 1.0, 'alden', 'alden',
                       '村の人たちは、みんな願いを失って森へ消えた。今は「虚ろ人」と呼ばれている。泉は一夜で干上がり、まわりの色まで抜けた。泉と、北の祈り場と、西の墓所を見てきてくれないか。',
                       '泉は村の真ん中、祈り場は北、墓所は西だ。虚ろ人には近づかないほうがいい。',
                       '……泉の底から、白い糸のようなものが地下へ伸びていた?祈り場の床にも、墓所の土にも?それは、茸の根だ。',
                       '願いが、根に吸われて運ばれた……?確かめるには、他の村の話も要る。'),
    'lost_wishes': ('願いの抜けた跡', '森の村で、願いを失いかけた人の話を聞こう。樹上の村カノピアの長老ウィロウ、丘の穴の村ノルの村長ホブ、池の高床の村アシベの網元ナミ。最後に、茸の町マイセラの薬師ペルへ伝えよう。', 13, ['hollow_village'],
                    [talk('willow'), talk('hob'), talk('nami')], 1.1, 'pell', 'alden',
                    '他の村でも、急に元気をなくした人がいるらしい。カノピアのウィロウ、ノルのホブ、アシベのナミに話を聞いてくれ。茸と根のことなら、マイセラの薬師ペルが詳しい。聞いたことは、ペルに伝えてくれ。',
                    'カノピアは南西の大木の村、ノルは南西の丘、アシベは池の村だ。聞き終えたら、マイセラのペルへ。',
                    'どの村でも、倒れた人の枕元に白い茸の糸が生えていた……。間違いない。森の地下の茸の根の網が、願いを吸って運んでいる。',
                    '根の網は、どこかへ願いを集めているはず。確かめるには、網の茸を調べないと。'),
    'spore_roots': ('茸の根の網', 'マイセラの南の胞子の窪地で、胞子の茸人から胞子の袋を 5 つ集めて、薬師ペルに渡そう。\n胞子の輪(足元の印)の溜めには、スキルを当てると崩せる。', 14, ['lost_wishes'],
                    [deliver('spore_sac', 5, 'spore_hollow')], 1.1, 'pell', 'pell',
                    '茸人の胞子の袋を調べれば、根の網がどこへ伸びているか分かるかもしれない。南の窪地の茸人から、袋を 5 つ取ってきて。胞子を撒く前に体を縮めるから、そこを崩して。',
                    '胞子の袋は 5 つ。窪地は町の南だよ。',
                    '……袋の中の胞子が、みんな北西を向いて並んでいる。根の網の流れは、蜘蛛の巣の森へ向かってる。',
                    'あの森には、女王蜘蛛が巣を張っている。網の結び目を、守っているのかもしれない。'),
    'queen_nest': ('巣の女王', '北西の蜘蛛の巣の森で、女王蜘蛛を倒し、棘蜘蛛を 6 体倒そう。終えたらシルヴァラのセナへ。\n毒の雨(溜め)はスキルで崩せる。呼ばれた子は先に片付けよう。', 16, ['spore_roots'],
                   [kill('queen_spider', 1, 'webwood'), kill('thorn_spider', 6, 'webwood')], 1.3, 'sena', 'pell',
                   '根の網の結び目は、蜘蛛の巣の森の奥。女王蜘蛛を倒せば、網の流れが変わるはず。セナさんにも知らせてね。',
                   '女王は網と毒の雨を使う。子を呼ばれたら、まず子から。',
                   '女王を……!巨木の根が、少しだけ温かくなりました。精霊さまの寝息が、聞こえた気がします。',
                   'ですが、根の網の源は、もっと深い所にあるようです。……精霊さまの寝息を、辿ってみます。'),
    'root_source': ('根の源', 'シズクの北の崖の裂け目から「泉の底の根の洞」へ下り、奥に囚われた森の精霊を鎮めて、シルヴァラのセナに報告しよう。\n地面の赤いエリアは攻撃の範囲。赤が埋まり切る前に外へ出よう。背中の茸が弱点。', 20, ['queen_nest'],
                    [reach('root_hollow', -1300, -2523, 10), dict(type='kill', target='mmmo:blighted_spirit', count=1, x=-1300, z=-2473, radius=22)], 1.5, 'sena', 'sena',
                    '道が見えました。枯れた泉の真下……根の網の源に、精霊さまご自身が囚われています。茸に蝕まれ、吸い上げた願いを抱えたまま、苦しんでおられるのです。',
                    'シズクの北の崖に、根が裂いた入口があります。……どうか、鎮めてあげてください。地面が赤く染まったら、そこには立たないで。',
                    '……精霊さまの声が、戻ってきました。あの茸は、もう森の誰の願いも吸えません。倒れた人たちも、じきに目を覚ますでしょう。',
                    'その種は、精霊さまがあなたに託したものです。……けれど、あの茸の根を森へ持ち込んだのは、誰だったのでしょう。'),
    # ---- サブ(20)
    'elda_trail_patrol': ('林道の見回り', '苔むす林道の苔狼を 6 体倒そう。倒し終えたその場で完了。', 10, ['elda_call'],
                          [kill('moss_wolf', 6, 'mossy_trail')], 0.7, 'yunis', 'yunis',
                          'シルヴァラのギルドへようこそ。南東の林道で苔狼の群れが旅人を襲っています。6 体、お願いできますか?', '林道は都の南東です。群れの外側から 1 体ずつ。',
                          'ありがとうございます!林道も通りやすくなります。', 'また掲示板を見に来てくださいね。'),
    'deer_antlers': ('枝角の納品', '東の桜の土手の角鹿から鹿の角を 3 本集めよう。揃ったその場で納めて完了。\n突進(赤い円)は横へ避けて、止まった後の隙に。', 11, ['elda_call'],
                     [deliver('deer_antler', 3, 'blossom_bank')], 0.7, 'yunis', 'yunis',
                     '弓の職人さんから、角鹿の角の注文です。東の桜の土手で 3 本、集められますか?', '角鹿は東の桜の土手に。角の構えはスキルで崩せます。',
                     '立派な角ですね。職人さんも喜びます。', ''),
    'sentinel_watch': ('若木の番兵', '西の根深の森の若木の番兵を 1 体倒そう。倒し終えたその場で完了。\n叩き潰しはパリィで返せる。根の噴出(足元の印)は外へ出よう。', 15, ['elda_trail_patrol'],
                       [kill('sapling_sentinel', 1, 'rootdeep')], 0.9, 'yunis', 'yunis',
                       '西の根深の森で、若木の番兵が森番を追い払っています。普段は大人しいのに……。1 体、止めてください。', '番兵は重いので、簡単には怯みません。パリィで崩すのが近道です。',
                       '番兵を止めてくれたんですね。森番の方も戻れます。', ''),
    'river_silk': ('筏の綱', '棘蜘蛛から棘蜘蛛の糸を 4 つ集めよう。揃ったその場で納めて完了。', 12, [],
                   [deliver('spider_silk', 4, 'webwood')], 0.7, 'kael', 'kael',
                   '筏を縛る綱が切れちまってな。棘蜘蛛の糸は水に強い。4 つ、集めてくれないか。北西の蜘蛛の巣の森にいる。', '蜘蛛の糸玉に当たると足が鈍る。横へ動いて外せ。',
                   'いい糸だ。これで筏が組める。', ''),
    'east_heights_herd': ('高台の群れ', '北東の東の高台で、角鹿を 4 頭と苔狼を 4 体倒そう。倒し終えたその場で完了。', 16, ['river_silk'],
                          [kill('horned_deer', 4, 'east_heights'), kill('moss_wolf', 4, 'east_heights')], 0.8, 'kael', 'kael',
                          '川上の東の高台で、獣が水場を荒らしてる。角鹿と苔狼を 4 体ずつ、減らしてくれ。', '高台は川の東の北だ。',
                          '水場が静かになった。助かる。', ''),
    'shrine_lanterns': ('社の灯', '迷い火から迷い火の残り火を 4 つ集めよう。揃ったその場で納めて完了。\n迷い火は近づくと弾ける。弾けた後のしぼんだ間を狙おう。', 13, [],
                        [deliver('wisp_ember', 4, 'fen_lights')], 0.7, 'tsubaki', 'tsubaki',
                        '社の灯籠の火が、毎晩消えてしまうのです。迷い火の残り火なら、消えずに灯るといいます。池の多い森の灯の沼で、4 つ集めてください。', '灯の沼はアシベの東です。',
                        '青い火……きれい。これで灯籠が守れます。', ''),
    'glade_guard': ('西の草地', '西の草地の角鹿を 3 頭倒そう。倒し終えたその場で完了。', 12, [],
                    [kill('horned_deer', 3, 'west_glade')], 0.7, 'tsubaki', 'tsubaki',
                    '参道へ来る人が、西の草地の角鹿に追われています。3 頭、追い払ってください。', '草地は町の南です。',
                    '参拝の方も安心できます。ありがとうございました。', ''),
    'cap_wilds_cull': ('茸の野の間引き', '西の茸の野の胞子の茸人を 6 体倒そう。倒し終えたその場で完了。', 13, [],
                       [kill('spore_fungus', 6, 'cap_wilds')], 0.7, 'moro', 'moro',
                       '茸の野の茸人が増えすぎた。間引かないと、胞子で町まで霞んじまう。6 体だ。', '茸の野は西の海の近くだ。胞子の輪の外で待て。',
                       '空気が軽くなった気がするな。', ''),
    'wild_caps_hollows': ('荒れ野の影', '北西の茸の荒れ野の虚ろ人を 3 体倒そう。倒し終えたその場で完了。\n掴みかかりはパリィできない。避けて、よろめいた隙に打とう。', 18, ['cap_wilds_cull'],
                          [kill('hollow_man', 3, 'wild_caps')], 0.9, 'moro', 'moro',
                          '茸の荒れ野で、虚ろ人がうろついてる。茸を採りに行けん。3 体、頼む。', '虚ろ人は遅いが、掴まれると動けなくなる。',
                          '……あいつらも、元は村の誰かだったんだろうな。', ''),
    'heartwood_tonic': ('若木の芯', '若木の番兵から若木の芯を 1 つ手に入れよう。揃ったその場で納めて完了。', 15, [],
                        [deliver('heartwood', 1, 'rootdeep')], 0.8, 'pell', 'pell',
                        '眠ったままの人に効く薬を作りたい。若木の番兵の芯が要るの。西の根深の森で、1 つ。', '番兵を倒せば芯が取れる。',
                        'ありがとう。この芯で、眠り薬の反対を作ってみる。', ''),
    'web_cut': ('巣払い', '蜘蛛の巣の森の棘蜘蛛を 6 体倒そう。倒し終えたその場で完了。', 15, [],
                [kill('thorn_spider', 6, 'webwood')], 0.8, 'willow', 'willow',
                '吊り橋まで蜘蛛の糸が伸びてきておる。南の蜘蛛の巣の森で、棘蜘蛛を 6 匹払ってくれんか。', '蜘蛛の巣の森は村の南じゃ。毒の噛みつきに気をつけよ。',
                '橋の糸もこれで減るじゃろう。', ''),
    'canopy_hunt': ('高台の狼', '東の高台の苔狼を 5 体倒そう。倒し終えたその場で完了。', 14, [],
                    [kill('moss_wolf', 5, 'east_heights')], 0.7, 'willow', 'willow',
                    '東の高台の狼が、木の下の荷を荒らしよる。5 体、頼めるか。', '高台はここから東じゃ。',
                    '助かったわい。', ''),
    'noll_pelts': ('冬の毛皮', '苔狼から苔むした毛皮を 4 枚集めよう。揃ったその場で納めて完了。', 11, [],
                   [deliver('moss_pelt', 4, 'west_glade')], 0.7, 'hob', 'hob',
                   '丘の穴は冬が冷える。苔狼の毛皮は暖かいんだ。丘の東の「西の草地」の辺りで、4 枚頼むよ。', '苔狼は群れで来る。外側から少しずつ。',
                   'ふかふかだ!これで冬が越せる。', ''),
    'noll_letter': ('丘への便り', 'ホブの便りを、炭焼きの野営地スミカの炭焼きクロへ届けよう。届けたその場で完了。', 11, [],
                    [talk('kuro')], 0.6, 'hob', 'hob',
                    '炭焼きのクロは古い友達でね。炭を分けてほしいと伝えてくれないか。スミカはトルヴァの北の森の中だ。', 'スミカはトルヴァの北。窯の煙が目印だよ。',
                    'クロは元気だったかい?炭も届くって?よかった。', ''),
    'fen_lights': ('沼の灯', '灯の沼の迷い火を 5 体倒そう。倒し終えたその場で完了。', 14, [],
                   [kill('wisp', 5, 'fen_lights')], 0.7, 'nami', 'nami',
                   '夜になると、東の沼から迷い火が池まで来て網を焦がすの。5 つ、消してきて。', '迷い火は離れて撃ってくる。近づくと弾けるから、弾けた後を狙って。',
                   '今夜は網が焦げずにすむね。', ''),
    'fen_spores': ('池の胞子', '灯の沼の胞子の茸人を 4 体倒そう。倒し終えたその場で完了。', 14, ['fen_lights'],
                   [kill('spore_fungus', 4, 'fen_lights')], 0.7, 'nami', 'nami',
                   '沼の茸人の胞子が池に落ちて、魚が逃げちゃうの。4 体、お願い。', '茸人の胞子の輪は、溜めの間にスキルで崩せるよ。',
                   '池の水が澄んできた!', ''),
    'kiln_spiders': ('薪の山の蜘蛛', '西の蜘蛛の巣の森の棘蜘蛛を 5 体倒そう。倒し終えたその場で完了。', 13, [],
                     [kill('thorn_spider', 5, 'webwood')], 0.7, 'kuro', 'kuro',
                     '薪を取りに行く西の蜘蛛の巣の森に、棘蜘蛛が巣くっている。5 匹、追い払ってくれないか。', '糸玉に当たると足が鈍る。',
                     '薪が運べる。窯の火を絶やさずにすむ。', ''),
    'hollow_watch': ('北の見張り', '北の虚ろの森の虚ろ人を 4 体倒そう。倒し終えたその場で完了。', 18, ['kiln_spiders'],
                     [kill('hollow_man', 4, 'hollow_wood')], 0.9, 'kuro', 'kuro',
                     '北の森の虚ろ人が、少しずつ南へ下りてきている。4 体、止めてくれ。', '虚ろの森は川の源の辺りだ。',
                     '……窯の煙が、迷った者の目印になればいいが。', ''),
    'wish_shards': ('願いの欠片', '虚ろ人から願いの欠片を 3 つ集めよう。揃ったその場で納めて完了。', 19, ['hollow_village'],
                    [deliver('wish_shard', 3, 'hollow_wood')], 0.9, 'alden', 'alden',
                    '虚ろ人を倒すと、淡く光る欠片が残ることがある。失われた願いの残りかもしれない。3 つ、集めてくれないか。', '虚ろの森は野営の東だ。',
                    '……温かい。この欠片、誰かの願いだったんだな。', ''),
    'queen_again': ('巣の残り', '北の虚ろの森で、女王蜘蛛を 1 体と棘蜘蛛を 4 体倒そう。倒し終えたその場で完了。', 19, ['queen_nest'],
                    [kill('queen_spider', 1, 'hollow_wood'), kill('thorn_spider', 4, 'hollow_wood')], 1.0, 'alden', 'alden',
                    '虚ろの森にも、別の女王蜘蛛が巣を張った。根の網の結び目が、まだ残っているのかもしれない。', '女王は網と毒の雨を使う。子を呼ばれたら先に片付けて。',
                    'これで北の網も弱まるだろう。', ''),
}
MAIN_CHAPTER.update({'elda_call': 1, 'spirit_plea': 1, 'hollow_village': 1, 'lost_wishes': 1, 'spore_roots': 1, 'queen_nest': 1, 'root_source': 1})

# 話の途中で話しかけられた時の文(依頼の目標の「話す」の相手)。NPC → [(条件, 文)]
CLUES = {
    'willow': [('quest_active:lost_wishes', '村の若いのが、ある朝から口もきかずに座り込んでおった。枕元に、白い茸の糸が生えておったよ。……ペルに伝えるがよい。')],
    'hob': [('quest_active:lost_wishes', 'うちの村でも一人、ぼうっとしたままの者がいる。寝床の下の土に、白い糸みたいな茸が這ってたんだ。')],
    'nami': [('quest_active:lost_wishes', '池の向こうの家のおじいさんがね、急に網を編まなくなったの。床板の隙間から、白い茸の根が覗いてた。')],
    'kuro': [('quest_active:noll_letter', 'ホブからの便りか。炭なら、窯が空いたら届けてやると伝えてくれ。')],
}

# 店と施設の人の決まった言葉: NPC → (挨拶, 行い)
FOLK = {
    'yunis': ('シルヴァラの冒険者ギルドへようこそ。依頼は掲示板と、わたしに聞いてください。ステータスの振り直しも承ります。', 'guild'),
    'faro': ('森の都の雑貨屋だよ。スキルブックとカードパックはここ。装備は市場の専門店へどうぞ。', 'shop:elda_general'),
    'galen': ('剣も槍も弓も、この市場で一番の品揃えだ。', 'shop:silvara_weapon'),
    'berta': ('兜から靴まで、森を歩く備えはここで揃うよ。', 'shop:silvara_armor'),
    'neri': ('傷薬にマナの薬、毒消しも。作った薬の方が効くけど、急ぐならうちのを。', 'shop:silvara_potion'),
    'oska': ('一度読めば、一番近い都までひとっ飛び。巻物はいかが。', 'shop:silvara_scroll'),
    'viktor': ('拾ったばかりの品は、力を隠しておる。わしが見てやろう。', 'shop:silvara_identify'),
    'harlan': ('剣も槍も短剣も、弓も杖も。振ってみたいなら奥の壁から選びな。', 'shop:town_weapon'),
    'eldwin': ('未鑑定の品かね。紫水晶の灯りの下なら、隠れた力もよく見える。', 'shop:town_identify'),
    'bran': ('鍛冶場だ。買い取り、鑑定、修理、何でも持ってきな。', 'shop:elda_smith'),
    'iris': ('シルヴァラ銀行へようこそ。お預かりした品は、どの町の銀行でもお出しできます。', 'bank'),
    'fenna': ('市場の交易場です。出された品は、どの都の交易場からでも見られますよ。', 'market'),
    'bertram': ('取引所へようこそ。冒険者どうしの売り買いは、この交易場でどうぞ。出した品は、どの都の交易場からでも見られます。', 'market'),
    'nadia': ('川港の店だよ。旅の装備ならお任せ。', 'market:torva'),
    'hugo': ('筏の金具も剣も、同じ火で打つ。修理なら任せな。', 'shop:elda_smith'),
    'mizuho': ('いらっしゃいませ。参道の店でございます。', 'market:hanamiya'),
    'tetsu': ('刃は研いでおく。修理もやるぞ。', 'shop:elda_smith'),
    'lila': ('傘の下の店へようこそ。ゆっくり見ていって。', 'market:mycela'),
    'gorm': ('茸の町の鍛冶場だ。煙突だけは石だぞ。', 'shop:elda_smith'),
    'timo': ('吊り橋の村の店だよ。品は少ないけど、ちゃんと揃ってる。', 'market:canopia'),
    'pip': ('丘の店へようこそ!頭をぶつけないでね。', 'market:noll'),
    'yoshi': ('池の村の店だ。濡れないように品は高い所に置いてる。', 'market:ashibe'),
    'suzu': ('炭焼きの野営の店です。煤だらけでごめんなさい。', 'market:sumika'),
    'tove': ('調査隊の物資を分けてる。高いけど、ここまで運ぶのは大変なんだ。', 'market:shizuku'),
    # 宿屋と不動産屋(依頼者の指示 2026-11-15)
    'hanna': ('「金の麦亭」へようこそ。一階は酒場、上は客室さ。泊まっていくなら、部屋代はあんたの稼ぎに見合った額だよ。', 'inn:hanna'),
    'clara': ('町の地区ごとに一軒ずつ、売り家がありますの。灯りと緑の札が目印よ。買えばあなたの家。扉はあなたと招いた方にしか開けられず、中は家具で好きに飾れて、休めて、倉庫も使えますわ。お一人様一軒まで。', 'estate'),
}
# 売り家(economy/Estate.HOUSES と同じ名前と並び)
CITY_HOUSES = [('milfen', '交易都市ミルフェン'), ('silvara', '樹海の都シルヴァラ'), ('calmard', '砂の都カルマード'), ('glacion', '山麓の都グラシオン'),
               ('frosvale', '寒冷の都フロスヴェイル'), ('noctia', '霧の都ノクティア')]   # economy/CityHouses.CITIES と同じ並び
HOUSES = [('manor', '北の塔の館'), ('merchant', '西の商人の館'), ('villa', '東の白亜の館'), ('brick', '南のレンガの家'), ('rectory', '教会の牧師館')]
IDLE = {
    'sena': '精霊さまは、まだ眠っておられます。……森の声を聞いてあげてください。',
    'kael': '川は今日も穏やかだ。',
    'tsubaki': '桜は、願いを聞く木だといわれています。',
    'pell': '茸は森の記憶を運ぶの。良いものも、悪いものも。',
    'moro': '傘の下は雨が降らん。いい町だろう。',
    'willow': '吊り橋は揺れるが、落ちはせん。',
    'hob': '丘の中は夏涼しく、冬暖かいんだ。',
    'nami': '池の魚は、願いを聞いてくれるんだって。',
    'kuro': '炭は、森の木が最後に残す火だ。',
    'alden': '泉の水は、どこへ消えたんだろうな。',
}


# ================================================================== 第2章 カルム荒野(P4)
# 依頼者の決定 2026-11-14: 筋は A「盗賊の売り物を追う」、メイン 6(7 件目は遺跡のダンジョンとボスと一緒に)+ サブ 20。
# 1 件目はシルヴァラのセナ(根の源の報告の後に「話を聞く」で続く)。都に施設と専門店、町に依頼人・商人・鍛冶、村に依頼人と商人。
# NPC の立つ所は、建物の中か広場・天幕の、転移地点から歩いて行ける所(GameTest calmNpcsStandAndAreReachable)。
NPCS.update({
    # 都カルマード
    'laila': ('受付のライラ', 'laila', -1352, 72, -3298, 90.0, 'guild'),
    'tariq': ('衛兵長タリク', 'tariq', -1352, 72, -3292, 90.0, 'quest'),
    'khalid': ('両替商ハリド', 'khalid', -1254, 72, -3287, -90.0, 'quest'),
    'amina': ('銀行員アミーナ', 'amina', -1250, 72, -3287, -90.0, 'bank'),
    'karim': ('交易場のカリーム', 'karim', -1270, 72, -3303, 0.0, 'market'),   # 交易場の係(2026-11-20。立つ所は市場の通りの薬屋の売り場: gen_calmard)
    'murad': ('鋳造所の番人ムラド', 'murad', -1301, 72, -3328, 180.0, 'quest'),
    'jamil': ('武器屋ジャミル', 'jamil', -1329, 72, -3302, 90.0, 'merchant'),
    'nour': ('防具屋ヌール', 'nour', -1329, 72, -3293, 90.0, 'merchant'),
    'fatima': ('商人ファティマ', 'fatima', -1328, 72, -3281, 90.0, 'merchant'),
    'omar': ('巻物屋オマル', 'omar', -1328, 72, -3280, 90.0, 'merchant'),
    # 砂の闘技場の受付(都の南。world/CalmArenaLayout の東の入口の外)
    'badr': ('闘技場の受付バドル', 'badr', -1409, 72, -3144, 0.0, 'merchant'),
    'yasmin': ('細工好きのヤスミン', 'yasmin', -1309, 72, -3270, 90.0, 'quest'),   # 装飾品屋は無くした(依頼 false_coins で話す相手として残す)
    'salma': ('薬屋サルマ', 'salma', -1270, 72, -3305, 0.0, 'merchant'),
    'hakim': ('鑑定士ハキム', 'hakim', -1288, 72, -3280, 0.0, 'identifier'),
    'rashid': ('鍛冶屋ラシード', 'rashid', -1354, 72, -3277, 90.0, 'smith'),
    # 隊商の町ザハラ
    'rahim': ('隊商頭ラヒム', 'rahim', -1357, 71, -3644, 0.0, 'quest'),
    'dalia': ('商人ダリア', 'dalia', -1398, 71, -3591, 0.0, 'merchant'),
    'basim': ('鍛冶屋バシム', 'basim', -1362, 71, -3591, 0.0, 'smith'),
    # 塩の町ミルハ
    'nasra': ('書庫守ナスラ', 'nasra', -1659, 75, -3771, 0.0, 'quest'),
    # ミルハだけの「塩の清め」(装備のカードを外す。economy/TownServices)
    'safiya': ('塩の清め師サフィヤ', 'safiya', -1658, 75, -3769, 0.0, 'merchant'),
    'kamal': ('商人カマル', 'kamal', -1675, 69, -3732, 0.0, 'merchant'),
    'idris': ('鍛冶屋イドリス', 'idris', -1645, 69, -3732, 0.0, 'smith'),
    # 崖の町ワディア
    'zayd': ('学者ザイド', 'zayd', -1980, 73, -3151, 0.0, 'quest'),
    # ワディアだけの「魔物の図録」(カルムの魔物と落とし物の全部。world/Bestiary)
    'farid': ('刻印の学者ファリド', 'farid', -1979, 73, -3149, 0.0, 'merchant'),
    'hala': ('商人ハーラ', 'hala', -1999, 73, -3101, 0.0, 'merchant'),
    'faris': ('鍛冶屋ファリス', 'faris', -2011, 73, -3101, 0.0, 'smith'),
    # 村
    'moussa': ('井戸掘りムーサ', 'moussa', -1031, 71, -3150, 90.0, 'quest'),
    'rania': ('商人ラニア', 'rania', -1000, 71, -3181, 0.0, 'merchant'),
    'yusuf': ('倉番ユースフ', 'yusuf', -1703, 71, -3367, 0.0, 'quest'),
    'mina': ('商人ミーナ', 'mina', -1691, 71, -3367, 0.0, 'merchant'),
    'aziz': ('族長アジーズ', 'aziz', -1944, 69, -3530, 0.0, 'quest'),
    'nadim': ('商人ナディム', 'nadim', -1931, 69, -3543, 0.0, 'merchant'),
    'farah': ('水番ファラ', 'farah', -867, 70, -3517, 0.0, 'quest'),
    'sami': ('商人サミ', 'sami', -834, 70, -3517, 0.0, 'merchant'),
    'orhan': ('調査隊長オルハン', 'orhan', -1516, 69, -3880, 0.0, 'quest'),
    'tamar': ('商人タマル', 'tamar', -1484, 69, -3880, 0.0, 'merchant'),
})

SHOPS.update({
    'calm_general': ('荒野の雑貨', [], False, False, [('revive', 20)] + NEW_BOOKS['calm_general'], False, [('card_pack', 25)]),
    'calm_smith': ('荒野の鍛冶場', [], True, True, [], True, [], dict(identify=True)),
})
CALM_TOWNS = ['calmard', 'zahra', 'milha', 'wadia', 'hufra', 'garfa', 'azal', 'hawa', 'selka']
TOWN_LEVEL.update({'calmard': 20, 'zahra': 20, 'hufra': 20, 'milha': 22, 'garfa': 22, 'hawa': 22, 'wadia': 24, 'azal': 24, 'selka': 28})
CALM_MARKETS = {
    'calmard': ('カルマード', [20, 23, 26, 29]), 'zahra': ('ザハラ', [20, 22]), 'milha': ('ミルハ', [22, 24]), 'wadia': ('ワディア', [24, 26]),
    'hufra': ('ハフラ', [20, 22]), 'garfa': ('ガルファ', [22, 24]), 'azal': ('アザル', [24, 26]), 'hawa': ('ハワ', [22, 24]), 'selka': ('セルカ', [28, 30]),
}
for _m, (_name, _levels) in CALM_MARKETS.items():
    _dests = ['silvara'] + [t for t in CALM_TOWNS if t != _m]
    MARKETS[_m] = (_name, _levels, _dests)
    MARKET_GENERAL[_m] = 'calm_general'
    SHOPS[_m + '_weapon'] = (_name + 'の武器屋', _levels, False, False, [], False, [], dict(gear=WEAPONS))
    SHOPS[_m + '_armor'] = (_name + 'の防具屋', _levels, False, False, [], False, [], dict(gear=ARMORS))
    SHOPS[_m + '_potion'] = (_name + 'の薬屋', [], False, False, [], False, [(b, lv) for lv in _levels for b in BREWS])
    SHOPS[_m + '_scroll'] = (_name + 'の巻物屋', [], False, False, [], False, [], dict(scrolls=[_levels[0] if _levels else TOWN_LEVEL[_m]]))   # 行き先は一番近い都市(TravelScrollItem)。値段の目安のレベルだけ
SHOPS['calmard_identify'] = ('カルマードの鑑定所', [], False, False, [], False, [], dict(identify=True))
# ザハラだけの限定の薬と食事(依頼者の決定 2026-11-14。中身は economy/TownServices.specialBrew)
SHOPS['zahra_potion'][6].extend([('caravan_stew', 20), ('sandward_tea', 20), ('spring_elixir', 20)])

# 狩場(カルム)。依頼の目的地の中心と半径(WorldLayout.CALM_ZONES と同じ)
Z.update({'wish_shrine': (-1500, -4087, 22), 'bandit_fort': (-1850, -3286, 16), 'border_dunes': (-1450, -2875, 55), 'east_sands': (-700, -2875, 55), 'red_mesa': (-2050, -2950, 55), 'caravan_track': (-1600, -3100, 55),
          'hufra_pans': (-850, -3325, 55), 'wadi_bed': (-2125, -3100, 55), 'grain_road': (-1525, -3325, 55), 'windward': (-775, -3625, 55),
          'nomad_dunes': (-2125, -3550, 55), 'salt_flats': (-1825, -3700, 55), 'dig_outskirts': (-1450, -3775, 55), 'sunken_court': (-925, -3850, 55)})

STORY.update({
    # ---- メイン(第2章)
    'calm_call': ('荒野の取引', '北の分水嶺を越えた先、カルム荒野の都カルマードへ行き、両替商ハリドに会おう。\n茸の根は、荒野の大市場から隊商の荷に紛れて森へ入ったらしい。', 20, ['root_source'],
                  [reach('calmard', -1300, -3300, 30), talk('khalid')], 1.0, 'khalid', 'sena',
                  '精霊さまが教えてくださいました。あの茸の根は、北の荒野から隊商の荷に紛れて森へ入ったのです。分水嶺の向こう、カルム荒野の都カルマードには大きな市場があります。荷の出入りなら、両替商のハリドさんが詳しいはず。……どうか、確かめてきてください。',
                  'カルマードは、シズクの北の分水嶺を越えた荒野の都です。両替商のハリドさんは、東の銀行にいます。',
                  '茸の根の荷か……覚えがある。森へ向かう隊商に、妙に湿った木箱があった。荷主は、古銭の商いもしていた男だ。', '荷主の古銭が、どうも気にかかる。'),
    'false_coins': ('偽の古銭', '市場で古銭を買い取った武器屋ジャミルと細工好きのヤスミンに話を聞き、南の国境の砂丘の硬貨豺が埋めた古いヴェル硬貨を 5 枚、ハリドに渡そう。\n硬貨豺は群れで来る。跳びかかり(赤い円)は横へ避けよう。', 21, ['calm_call'],
                    [talk('jamil'), talk('yasmin'), deliver('old_coin', 5, 'border_dunes')], 1.0, 'khalid', 'khalid',
                    '近頃、市場に「偽の古銭」と称した古い硬貨が安く出回っている。ジャミルとヤスミンが買い取ったそうだ。話を聞いてくれ。それと、南の砂丘の硬貨豺は古銭を埋めて集める癖がある。5 枚、持ってきてほしい。',
                    'ジャミルは西の武器屋、ヤスミンは市場の通りだ。砂丘は都の南、分水嶺の麓にある。',
                    '……本物だ。偽どころか、灰の王の時代のヴェル硬貨そのものだよ。こんな数が出回るのは、誰かが王の遺跡を掘っているからだ。売り歩いているのは、盗賊どもだろう。',
                    '盗賊のことは、ギルドにいる衛兵長タリクに話してある。彼を訪ねてくれ。'),
    'bandit_den': ('盗賊の拠点', '都の西の穀倉の道で、盗賊を 6 人と盗賊頭を 1 人倒し、衛兵長タリクに報告しよう。\n盗賊頭の守りの構えはスキルで崩せる。呼び子で呼ばれた盗賊は先に片付けよう。', 23, ['false_coins'],
                   [kill('bandit', 6, 'grain_road'), kill('bandit_chief', 1, 'grain_road')], 1.1, 'tariq', 'tariq',
                   'ハリドから聞いた。古銭を売り歩く盗賊の一団が、西の穀倉の道に陣を張っている。頭を叩けば、出どころも吐くだろう。手を貸してくれ。',
                   '穀倉の道は都の西だ。頭は呼び子で手下を呼ぶ。',
                   '頭を倒したか!懐から、硬貨の鋳型の欠片が出てきた。……奴ら、古銭を掘るだけじゃない。王の時代の鋳型まで持ち出している。',
                   '鋳型の残りは、手下が西へ運んだらしい。'),
    'stolen_molds': ('奪われた鋳型', '穀倉の道の西、赤い台地の上の盗賊の砦へ乗り込み、首領を倒して奪われた硬貨の鋳型を取り返し、西の崖の町ワディアの学者ザイドに届けよう。\n首領の受け流しの構えはスキルで崩せる。背後へ消える技は、足元の円から離れてかわそう。', 26, ['bandit_den'],
                     [reach('bandit_fort', -1850, -3214, 10), kill('bandit_lord', 1, 'bandit_fort'), deliver('coin_mold', 1, 'bandit_fort')], 1.4, 'zayd', 'tariq',
                     '鋳型の残りは、西の赤い台地の上の砦へ運ばれた。盗賊の首領がそこに陣取っている。首領を倒して鋳型を取り返し、西の崖の町ワディアの学者ザイドに見せてくれ。王の時代の文字が読める男だ。',
                     '砦は穀倉の道の西、街道から坂を上った台地の上だ。鋳型は首領が持っている。ワディアは都の西、縞の崖の下の町だ。',
                     'これは……!硬貨の紋の鋳型だ。刻まれているのは「器」の印。王の時代、硬貨は器と呼ばれていた。だが、何を入れる器なのかが分からない。',
                     '都の鋳造所の古い番人と、塩の町の書庫なら、答えがあるかもしれない。'),
    'coin_crest': ('硬貨の紋の意味', '都カルマードの鋳造所の番人ムラドと、塩の町ミルハの書庫守ナスラに、硬貨の紋のことを聞き、学者ザイドに伝えよう。', 26, ['stolen_molds'],
                   [talk('murad'), talk('nasra')], 1.2, 'zayd', 'zayd',
                   '器の紋の意味を確かめたい。都の鋳造所の番人ムラドは、王の時代の記録を守っている。塩の町ミルハの書庫守ナスラは、古文書に詳しい。二人に話を聞いてきてくれ。',
                   '鋳造所は都の広場の北、ミルハは都の北西の塩の平原の縁だ。',
                   '硬貨は、民が小さな願いを王へ預ける「預け札」……そして集めた願いは、北の大祭殿へ運ばれた。セルカの調査隊が掘っている遺跡が、その大祭殿だ。今も流通する硬貨が、封印を少しずつ削っている……盗賊が掘り出せば、なおさらだ。',
                   '遺跡の扉が開く前に、調査隊長オルハンに知らせないと。'),
    'ruin_gate': ('遺跡の扉', '北東の砂に沈んだ前庭で、器の番人を 3 体倒し、発掘の野営セルカの遺跡の扉を見て、調査隊長オルハンに報告しよう。\n器の光(溜めの構え)はスキルで崩せる。', 28, ['coin_crest'],
                  [kill('urn_guard', 3, 'sunken_court'), reach('selka_gate', -1500, -3935, 8)], 1.3, 'orhan', 'zayd',
                  'セルカの遺跡の扉は、器の番人が守る前庭と繋がっているらしい。北東の砂に沈んだ前庭の番人を止めてから、扉を見てきてくれ。オルハンには、わたしから知らせを送っておく。',
                  '前庭はセルカの東、セルカは都の北だ。扉は野営の北の掘り場にある。',
                  '前庭の番人が止まると同時に、扉の紋が金色に光った!……奥は、願いを集めた大祭殿で間違いない。灰の王が、何をしようとしたのか。すべては、あの奥にある。',
                  '奥へ入るのは、支度が整ってからだ。扉の向こうからは、乾いた風の音がする。'),
    # 主を巨像 → 金の獅子(依頼者の指示 2026-11-22: 巨像はレイドのボスにしたので、ダンジョンには代わりのボス。報告の会話はそのまま)
    'shrine_depths': ('願いの大祭殿', 'セルカの掘り場の門の奥、願いの大祭殿の階段井戸を下り、奥の願いの井戸の間で金の獅子を鎮め、調査隊長オルハンに報告しよう。', 30, ['ruin_gate'],
                      [reach('wish_shrine', -1500, -4087, 22), kill('gold_lion', 1, 'wish_shrine')], 1.5, 'orhan', 'orhan',
                      '支度が整ったなら、行ってくれ。門の奥は、民の願いを集めた大祭殿だ。底の井戸の間に、何かがいる。……灰の王が何をしようとしたのか、確かめてきてほしい。',
                      '大祭殿は門の奥、階段井戸の底からさらに北だ。',
                      '……金の獅子が、王の声で話したと?旱魃を終わらせるため、王は民の願いを集めた。だが足りず、もっと、もっとと……。その願いの器が、灰の王を生んだのか。',
                      '大祭殿の奥の壁に、北の氷の砦の印が刻まれていた。封印の鍵の 1 本は、あの山の向こうにある。'),
    # ---- サブ(20)
    'calm_dune_patrol': ('砂丘の見回り', '南の国境の砂丘の硬貨豺を 6 体倒そう。倒し終えたその場で完了。', 20, ['calm_call'],
                         [kill('coin_jackal', 6, 'border_dunes')], 0.7, 'laila', 'laila',
                         'カルマードの冒険者ギルドへようこそ。南の砂丘で硬貨豺が旅人を襲っています。6 体、お願いできますか?', '砂丘は都の南です。1 体を打つと群れが集まります。',
                         'ありがとうございます!隊商も安心して通れます。', 'また掲示板を見に来てくださいね。'),
    'calm_swimmer_hunt': ('砂の下の影', '都の南東の「東の砂原」の砂泳ぎを 5 体倒そう。倒し終えたその場で完了。\n潜り(足元の赤い円)は横へ避けて、跳び出した後の隙に。', 21, ['calm_dune_patrol'],
                          [kill('sand_swimmer', 5, 'east_sands')], 0.7, 'laila', 'laila',
                          '東の砂原で、砂の下から人を襲う砂泳ぎが出ています。5 体、退治してください。', '砂泳ぎは潜ったら足元に印が出ます。',
                          '砂原の道も通れるようになりました。', ''),
    'calm_vulture_watch': ('空の影', '東の風上の砂原の火の羽の禿鷲を 3 羽倒そう。倒し終えたその場で完了。\n空にいる間は魔法や弓で落とせる。急降下の後は地上に降りる。', 24, ['calm_swimmer_hunt'],
                           [kill('fire_vulture', 3, 'windward')], 0.8, 'laila', 'laila',
                           '風上の砂原の空を、燃える羽の禿鷲が回っています。降りてきた所を狙えば倒せるはず。3 羽、お願いします。', '急降下の印が出たら横へ。降りた後が狙い目です。',
                           'もう空を見上げて歩かずにすみます。', ''),
    'calm_caravan_guard': ('隊商の轍', '都の西の隊商の轍の盗賊を 5 人倒そう。倒し終えたその場で完了。\n目潰しの砂は、左手が下がったら下がろう。', 22, ['false_coins'],
                           [kill('bandit', 5, 'caravan_track')], 0.8, 'tariq', 'tariq',
                           '西の隊商の轍で、盗賊が荷を狙っている。5 人、追い払ってくれ。', '盗賊の目潰しの砂に気をつけろ。',
                           '轍が静かになった。隊商頭たちも喜ぶ。', ''),
    'calm_dig_raid': ('掘り場の盗賊', '北の発掘地の外れで、盗賊を 6 人と盗賊頭を 1 人倒そう。倒し終えたその場で完了。', 28, ['bandit_den'],
                      [kill('bandit', 6, 'dig_outskirts'), kill('bandit_chief', 1, 'dig_outskirts')], 1.0, 'tariq', 'tariq',
                      '盗賊の別の一団が、セルカの掘り場の外れで勝手に掘っている。遺跡を荒らされる前に、頭ごと叩いてくれ。', '発掘地の外れはセルカの南だ。',
                      'これで調査隊も落ち着いて掘れるだろう。', ''),
    # ---- 村の限定のレシピ(依頼者の決定 2026-11-14)。終えると、その村の料理を調理台で作れる(rpg/recipes の unlock)
    'recipe_hufra': ('竪穴の蒸し焼き', '竪穴の村ハフラの井戸掘りムーサに、砂獣の肉 3 つと塩の結晶 2 つを届けよう。\n肉は砂泳ぎと硬貨豺、塩は塩晶蠍と塩の塊から。終えると「竪穴の蒸し焼き」を調理台で作れる。', 22, ['calm_call'],
                     [deliver('dune_meat', 3, 'hufra_pans'), deliver('salt_crystal', 2, 'hufra_pans')], 0.8, 'moussa', 'moussa',
                     'この村の蒸し焼きを知ってるか。肉を塩で包んで、竪穴の底の熱い砂に埋めるんだ。作り方を教えてやるから、砂獣の肉を 3 つと塩の結晶を 2 つ、持ってきな。', '肉は砂泳ぎか硬貨豺、塩は塩晶蠍だ。',
                     'よし、見てろ。塩で包んで、埋めて、待つ。……どうだ、柔らかいだろう。', '作り方は覚えたな。調理台で「竪穴の蒸し焼き」を作れるぞ。身が締まって、傷を受けにくくなる。'),
    'recipe_garfa': ('穀倉の麦菓子', '穀倉の道で、麦を転がして盗む硬貨転がしを 4 匹倒し、荒野の薬草 3 つを穀倉の村ガルファの倉番ユースフに届けよう。\n終えると「穀倉の麦菓子」を調理台で作れる。', 24, ['calm_call'],
                     [kill('coin_scarab', 4, 'grain_road'), deliver('desert_herb', 3, 'grain_road')], 0.9, 'yusuf', 'yusuf',
                     '倉の麦を、硬貨転がしが玉にして転がしていくんだ。穀倉の道で 4 匹、退治してくれ。ついでに荒野の薬草を 3 つ。礼に、この村の麦菓子の作り方を教える。', '硬貨転がしは村の東の穀倉の道だ。',
                     '麦が守れた。さあ、薬草を練り込んで焼くんだ。', '調理台で「穀倉の麦菓子」を作れる。頭が冴えて、マナが増える菓子だ。'),
    'recipe_azal': ('遊牧の干し肉', '遊牧の砂丘で硬貨豺を 5 匹倒し、火の羽 2 つを遊牧の野営アザルの族長アジーズに届けよう。\n火の羽は火の羽の禿鷲から。終えると「遊牧の干し肉」を調理台で作れる。', 26, ['calm_call'],
                    [kill('coin_jackal', 5, 'nomad_dunes'), deliver('fire_plume', 2, 'nomad_dunes')], 0.9, 'aziz', 'aziz',
                    '旅の者よ。我らの干し肉は、火の羽の熱で一晩かけて干す。砂丘の豺を 5 匹狩り、火の羽を 2 つ持ってくれば、作り方を授けよう。', '豺は野営の西の砂丘、火の羽は禿鷲が落とす。',
                    '良い狩りだ。肉を薄く裂き、羽の熱の上に吊るす。', '調理台で「遊牧の干し肉」を作れる。噛むほどに足が軽くなる。'),
    'recipe_hawa': ('風の塔の香草茶', '風の塔の村ハワの水番ファラに、陽炎の毛 2 つと荒野の薬草 4 つを届けよう。\n陽炎の毛は蜃気楼の狐から。終えると「風の塔の香草茶」を調理台で作れる。', 24, ['calm_call'],
                    [deliver('mirage_fur', 2, 'windward'), deliver('desert_herb', 4, 'windward')], 0.8, 'farah', 'farah',
                    '風の塔で冷やした水で淹れる香草茶が、この村の自慢なの。陽炎の毛で茶を漉すと、香りが逃げないのよ。毛を 2 つと荒野の薬草を 4 つ、お願いできる?', '陽炎の毛は蜃気楼の狐。薬草は荒野の茂みから。',
                    'ありがとう。こうして毛の束で漉して、塔の風で冷ますの。', '調理台で「風の塔の香草茶」を作れるわ。飲むと体が風のように軽くなって、攻撃をかわしやすくなる。'),
    'recipe_selka': ('発掘隊の薬草酒', '発掘地の外れで渇きの霊を 4 体倒し、砂ガラスの鰭 1 つと荒野の薬草 3 つを発掘の野営セルカの調査隊長オルハンに届けよう。\n終えると「発掘隊の薬草酒」を調理台で作れる。', 28, ['calm_call'],
                     [kill('dust_wraith', 4, 'dig_outskirts'), deliver('glass_fin', 1, 'dig_outskirts'), deliver('desert_herb', 3, 'dig_outskirts')], 1.0, 'orhan', 'orhan',
                     '夜の掘り場に渇きの霊が出て、隊員が眠れん。4 体、鎮めてくれ。それと砂ガラスの鰭を 1 つと荒野の薬草を 3 つ。隊に伝わる薬草酒の作り方を教えよう。', '渇きの霊は掘り場の南の外れだ。',
                     '静かになった。さて、薬草を砂ガラスの杯で漬けるんだ。杯が肝心でな。', '調理台で「発掘隊の薬草酒」を作れる。古い文字が読めるほど頭が冴える。魔力が上がるぞ。'),
    'calm_mirage_foxes': ('幻の狐', '南の国境の砂丘の蜃気楼の狐を 4 体倒そう。倒し終えたその場で完了。\n幻を出されたら、どれかを打てば数が減る。本物を打てば全部消える。', 21, [],
                          [kill('mirage_fox', 4, 'border_dunes')], 0.7, 'rahim', 'rahim',
                          '南の国境の砂丘で、蜃気楼の狐が駱駝を惑わせて隊列を乱す。4 匹、片付けてくれないか。', '幻は打てば消える。本物は額の硬貨が光るやつだ。',
                          'これで隊列を乱されずにすむ。', ''),
    'calm_caravan_salt': ('隊商の塩', '東のハフラの涸れ池の塩晶蠍から、塩の結晶を 4 つ集めよう。揃ったその場で納めて完了。', 23, ['calm_mirage_foxes'],
                          [deliver('salt_crystal', 4, 'hufra_pans')], 0.8, 'rahim', 'rahim',
                          '次の隊商に、上等の塩を積みたい。ハフラの涸れ池の塩晶蠍の結晶は、塩田の塩より白いんだ。4 つ、頼めるか。', '尾を引いたら横へ。毒の針だ。',
                          'いい塩だ。高く売れるぞ。', ''),
    'calm_salt_flats': ('塩の平原', '西の塩の平原の塩晶蠍を 6 体倒そう。倒し終えたその場で完了。', 25, [],
                        [kill('salt_scorpion', 6, 'salt_flats')], 0.8, 'nasra', 'nasra',
                        '塩田へ向かう道に、塩晶蠍が増えすぎています。6 体、減らしてください。', '平原は町の西です。尾の突きは毒です。',
                        '塩田の人たちが戻れます。', ''),
    'calm_great_scorpion': ('塩晶の大蠍', '西の塩の平原の塩晶の大蠍を 1 体倒そう。倒し終えたその場で完了。\n塩の雨(溜めの構え)はスキルで崩せる。尾を振り立てたら離れよう。', 28, ['calm_salt_flats'],
                            [kill('great_salt_scorpion', 1, 'salt_flats')], 1.0, 'nasra', 'nasra',
                            '平原の主、塩晶の大蠍が塩田の近くまで来ています。古文書にも記された大蠍です。どうか、止めてください。', '塩の雨の印から出てください。',
                            '……大蠍の殻の塩は、古文書の頃と同じ白さでした。', ''),
    'calm_wadi_vultures': ('崖の禿鷲', '南西の涸れ川の底の火の羽の禿鷲を 3 羽倒そう。倒し終えたその場で完了。', 23, [],
                           [kill('fire_vulture', 3, 'wadi_bed')], 0.8, 'zayd', 'zayd',
                           '崖の書き写しをしていると、禿鷲が急降下してきて邪魔をする。涸れ川の底の禿鷲を 3 羽、追い払ってくれ。', '急降下の印から横へ避けるといい。',
                           'これで落ち着いて写せる。', ''),
    'calm_fire_plumes': ('火の羽の筆', '涸れ川の底の火の羽の禿鷲から、火の羽を 3 枚集めよう。揃ったその場で納めて完了。', 24, ['calm_wadi_vultures'],
                         [deliver('fire_plume', 3, 'wadi_bed')], 0.8, 'zayd', 'zayd',
                         '火の羽の芯は、古い文字を写す筆にちょうどいい。3 枚、取ってきてくれないか。', '羽は禿鷲が落とす。',
                         '燃えているのに、紙は焦げない。不思議な羽だ。', ''),
    'calm_hufra_pans': ('涸れ池の砂泳ぎ', '村の東のハフラの涸れ池の砂泳ぎを 5 体倒そう。倒し終えたその場で完了。', 22, [],
                        [kill('sand_swimmer', 5, 'hufra_pans')], 0.7, 'moussa', 'moussa',
                        '井戸を掘りに行く涸れ池に、砂泳ぎが棲みついた。5 匹、追い払ってくれ。', '潜ったら足元に印が出る。',
                        '井戸掘りに戻れるよ。', ''),
    'calm_glass_fins': ('ガラスの鰭', '涸れ池の砂泳ぎから砂ガラスの鰭を 4 つ集めよう。揃ったその場で納めて完了。', 23, ['calm_hufra_pans'],
                        [deliver('glass_fin', 4, 'hufra_pans')], 0.7, 'moussa', 'moussa',
                        '砂泳ぎの鰭は、雷で溶けた砂のガラスだ。竪穴の明かり取りにはめたい。4 つ、頼む。', '鰭は砂泳ぎが落とす。',
                        '穴の底まで光が届くようになる。', ''),
    'calm_grain_scarabs': ('穀倉の硬貨転がし', '村の東の穀倉の道の硬貨転がしを 4 体倒そう。倒し終えたその場で完了。\n玉転がしは横へ避けて、壁際へ誘うとダウンする。', 23, [],
                           [kill('coin_scarab', 4, 'grain_road')], 0.8, 'yusuf', 'yusuf',
                           '硬貨転がしが倉の壁に玉をぶつけて回る。4 匹、止めてくれんか。', '玉の陰に隠れたら後ろへ回るといい。',
                           '倉の壁が守られた。', ''),
    'calm_old_coins': ('古銭の始末', '古いヴェル硬貨を 6 枚集めよう。揃ったその場で納めて完了。\n硬貨転がしや硬貨豺が落とす。', 24, ['calm_grain_scarabs'],
                       [deliver('old_coin', 6, 'grain_road')], 0.8, 'yusuf', 'yusuf',
                       '古銭は盗賊に狙われる。倉で預かって、まとめて都へ送ろうと思う。6 枚、集めてくれ。', '穀倉の道の硬貨転がしが持っておる。',
                       '確かに預かった。盗賊には渡さん。', ''),
    'calm_nomad_jackals': ('群れを守る', '西の遊牧の砂丘の硬貨豺を 6 体倒そう。倒し終えたその場で完了。', 25, [],
                           [kill('coin_jackal', 6, 'nomad_dunes')], 0.8, 'aziz', 'aziz',
                           '夜ごと硬貨豺が駱駝の柵に寄ってくる。6 匹、追い払ってくれ。', '群れの外側から 1 匹ずつだ。',
                           '駱駝たちも、今夜はよく眠れる。', ''),
    'calm_mirage_fur': ('陽炎の毛', '遊牧の砂丘の蜃気楼の狐から陽炎の毛を 3 つ集めよう。揃ったその場で納めて完了。', 26, ['calm_nomad_jackals'],
                        [deliver('mirage_fur', 3, 'nomad_dunes')], 0.8, 'aziz', 'aziz',
                        '陽炎の毛を天幕の布に織り込むと、暑さが和らぐと言い伝えられている。3 つ、持ってきてくれ。', '幻の狐は毛を落とさない。本物を狙え。',
                        '良い毛だ。孫の天幕に織り込もう。', ''),
    'calm_windward_wraiths': ('風上の渇きの霊', '東の風上の砂原の渇きの霊を 4 体倒そう。倒し終えたその場で完了。\n渦の溜めにスキルを当てると崩せる。', 25, [],
                              [kill('dust_wraith', 4, 'windward')], 0.8, 'farah', 'farah',
                              '風上の砂原から、渇きの霊が地下水路の口まで来ます。水を吸われる前に、4 体お願いします。', '渦の後のしぼんだ間が狙い目です。',
                              '水の音が戻りました。', ''),
    'calm_hawa_letter': ('地下水路の便り', 'ファラの便りを、竪穴の村ハフラの井戸掘りムーサへ届けよう。届けたその場で完了。', 22, [],
                         [talk('moussa')], 0.6, 'farah', 'farah',
                         '地下水路の水が少し減っています。ハフラの井戸掘りムーサさんに、井戸の水の具合を聞きたいの。この便りを届けてください。', 'ハフラは都の東の、竪穴の村です。',
                         'ムーサさんの井戸も、少し減っているのね……。', ''),
    'calm_vessel_shards': ('器の欠片', '北東の砂に沈んだ前庭の器の番人や渇きの霊から、器の欠片を 4 つ集めよう。揃ったその場で納めて完了。', 29, ['coin_crest'],
                           [deliver('vessel_shard', 4, 'sunken_court')], 1.0, 'orhan', 'orhan',
                           '前庭の番人の頭は、願いを入れる器と同じ焼き物だ。欠片を 4 つ集めてくれれば、扉の紋と比べられる。', '前庭は野営の東だ。番人の光の溜めは崩せる。',
                           '……同じ土、同じ紋だ。扉と番人は、一緒に作られたんだな。', ''),
})
MAIN_CHAPTER.update({'calm_call': 2, 'false_coins': 2, 'bandit_den': 2, 'stolen_molds': 2, 'coin_crest': 2, 'ruin_gate': 2, 'shrine_depths': 2})

CLUES.update({
    'jamil': [('quest_active:false_coins', 'あの古銭か。安いから買い取ったが、刃を研ぐと金の粉が出る。偽物にしちゃ上等すぎる。売りに来たのは、顔を布で覆った連中だ。')],
    'yasmin': [('quest_active:false_coins', '首飾りにしようと思って買ったの。でも夜になると、硬貨の紋がうっすら光るのよ。……気味が悪くて、しまい込んじゃった。')],
    'murad': [('quest_active:coin_crest', '鋳造所の古い帳面では、硬貨は「預け札」と書かれておる。一枚ごとに、民が小さな願いを王へ預けた印じゃ。旱魃を終わらせる大願のためにな。')],
    'nasra': [('quest_active:coin_crest', '書庫の古文書に、器の紋のことがあります。集めた願いは硬貨から外され、北の大祭殿へ運ばれた、と。……その祭殿の場所は、今のセルカの辺りです。')],
    'moussa': [('quest_active:calm_hawa_letter', 'ファラからの便りか。うちの井戸も、この冬から水が細くなった。地下の水が、どこかへ吸われているようだと伝えてくれ。')],
})
# パッシブの通常の 7・8 枠目を開く依頼(passive_slot_1・2)は廃止(依頼者 2026-12-07: 通常の枠は初めから 4 で、依頼で増えない)
# 貸し馬屋トビン(依頼者の指示 2026-11-15: 逃げた馬を連れ戻すと、馬の笛が買える。mount/RunawayHorse)
QUESTS['runaway_horse'] = ('逃げた馬', '貸し馬屋トビンの栗毛の馬が、柵を跳び越えて北の草原へ逃げた。そばまで行くとついてくるので、貸し馬屋の放牧場まで連れ帰ろう。',
                           3, [], [dict(type='lead', target='runaway_horse', count=1, x=40, z=290, radius=24)], 0.6, 'tobin')
DIALOGUES['tobin'] = ([(['quest_done:runaway_horse'], 'stable'), (['quest_active:runaway_horse'], 'horse_wait'), ([], 'horse_brief')], {
    'horse_brief': ('困ったよ。貸し出す前の栗毛が一頭、柵を跳び越えて北の草原へ逃げちまった。連れ戻してくれたら、礼に馬の笛を 1 本やるよ。', [],
                    [('引き受ける', [], ['accept:runaway_horse'], None), ('今は無理だ', [], [], None)]),
    'horse_wait': ('北の草原に居るはずだ。そばまで行けば、あいつはついてくる。ここの放牧場まで連れてきてくれ。', [], []),
    'stable': ('あの時は助かったよ。渡した笛を吹けば、そいつがあんたの馬だ。よく乗って、よく世話をすれば、速くなって息も長く続く。もう 1 本要るなら売ってやる。笛を 2 本持ってくれば、合わせて上の位の馬にしてやるよ。', [],
               [('笛を買う', [], ['shop:town_stable'], None), ('笛を合成する(両手に笛を持つ)', [], ['mount_fuse'], None), ('やめておく', [], [], None)]),
})
# その町でしかできないこと(economy/TownServices)
DIALOGUES['safiya'] = ([([], 'idle')], {
    'idle': ('ミルハの塩は、物に染みた縁を清めると言われているよ。旅の無事を祈ってるからね。', [],
             []),   # 塩の清め(カードを外す)は無くした(2026-11-20)
})
DIALOGUES['farid'] = ([([], 'idle')], {
    'idle': ('王の時代の刻印を読むついでに、荒野の魔物のことも書き留めてきた。どこに何が棲み、何を落とすか。カルムのことなら、この図録に全部ある。見ていくか?', [],
             [('魔物の図録を見る', [], ['town:bestiary:calm'], None), ('やめておく', [], [], None)]),
})
# 砂の闘技場の受付(対人の試合。arena/Arena)
DIALOGUES['badr'] = ([([], 'idle')], {
    'idle': ('ここは砂の闘技場だ。腕に覚えのある者どうしが、砂の上で 2 本先取の勝負をする。試合の間は二人とも Lv30 の強さに揃えるから、腕だけの勝負だ。負けても何も失わん。勝てば印が 3 枚、負けても 1 枚出る。印はカードパックや剣闘士の見た目の書と換えてやる。', [],
             [('試合に並ぶ', [], ['arena:queue'], None), ('並ぶのをやめる', [], ['arena:leave'], None), ('今週の順位を見る', [], ['arena:rank'], None),
              ('印を品と交換する', [], ['arena:shop'], None), ('やめておく', [], [], None)]),
})
# ---- エルダでしかできないこと(依頼者の決定 2026-11-14・15)
# 都シルヴァラ「精霊の加護」・ハナミヤ「再鑑定」(トルヴァ「武器の作り変え」のオスウィンは外した: 依頼者の指示 2026-11-27)・マイセラ「魔物の図録」(economy/TownServices・world/Bestiary)
NPCS.update({
    'liora': ('祠守リオラ', 'liora', -1452, 74, -1056, 0.0, 'merchant'),  # 巨木の根元の祠(セナの隣)
    'kaede': ('社の目利きカエデ', 'kaede', -1667, 94, -1331, -90.0, 'merchant'),  # ハナミヤの拝殿の中
    'miko': ('菌読みのミコ', 'miko', -1290, 73, -1434, 0.0, 'merchant'),  # マイセラの茸番モロの隣
})
DIALOGUES['liora'] = ([([], 'idle')], {
    'idle': ('巨木の精霊さまは、祈る人に小さな加護をくださいます。20 分の間、倒した魔物から得る経験と、見つかる装備が少し増えます。祈れるのは 1 時間に 1 度だけですよ。', [],
             [('巨木に祈る', [], ['town:bless'], None), ('やめておく', [], [], None)]),
})
DIALOGUES['kaede'] = ([([], 'idle')], {
    'idle': ('社の鏡は、品に宿る力をもう一度映し直します。鑑定の済んだ装備を手に持ってきてください。補正値の種類はそのまま、強さだけを全部映し直します。良くなるか悪くなるかは鏡しだい。何度でも映せますが、同じ品を映すたびにお代は 300% になります。', [],
             [('手に持った装備を映し直す', [], ['town:reidentify'], None), ('やめておく', [], [], None)]),
})
# 魔物の図録(依頼者の指示 2026-11-21: 図録の無い地域に置く): リーフェはミルフェンの交易組合の館(立つ所は gen_milfen)
NPCS.update({'hollis': ('組合の記録係ホリス', 'hollis', 475, 72, 305, 180.0, 'merchant')})
DIALOGUES['hollis'] = ([([], 'idle')], {
    'idle': ('組合の荷を襲う魔物は、全部ここに書き留めてあります。リーフェのどこに何が棲み、何を落とすか。この図録をどうぞ。', [],
             [('魔物の図録を見る', [], ['town:bestiary:riefe'], None), ('やめておく', [], [], None)]),
})
# カジノ(依頼者の決定 2026-11-21: ミルフェンの城)。立つ所は城の型(tools/gen_builds.py の CASINO_CASHIER・CASINO_PRIZE)を世界の座標へ直した値
NPCS.update({'vivienne': ('両替係のヴィヴィアン', 'vivienne', 419, 91, 220, -90.0, 'casino'),
             'lucien': ('景品係のリュシアン', 'lucien', 429, 91, 185, 0.0, 'casino')})
DIALOGUES['vivienne'] = ([([], 'idle')], {
    'idle': ('ミルフェン城の遊戯場へようこそ。遊びにはコインをお使いいただきます。コインはヴェルでお求めになれますが、ヴェルへはお戻しできません。', [],
             [('コインを買う', [], ['casino:exchange'], None), ('やめておく', [], [], None)]),
})
# 遊びの机の配り手(② 2026-11-21。立つ所は world/MilfenLayout.CASINO_DEALERS)。話すと遊び方を教える
NPCS.update({'gaston': ('ルーレット係のガストン', 'gaston', 445, 105, 201, -90.0, 'casino'),
             'odette': ('配り手のオデット', 'odette', 445, 105, 193, -90.0, 'casino'),
             'basil': ('配り手のバジル', 'basil', 433, 105, 193, -90.0, 'casino')})
DIALOGUES['gaston'] = ([([], 'idle')], {
    'idle': ('ルーレットへようこそ。机の枠を右クリックすると、チップの枚数だけ賭けられます。赤と黒、奇数と偶数、前半と後半は当たれば 200%、数字 1 つは 3600%。0 が出ると数字の 0 に賭けた方だけの当たりです。最初の賭けから 15 秒で玉を入れます。チップの大きさは机の左下の枠で切り替えを。', [],
             [('わかった', [], [], None)]),
})
DIALOGUES['odette'] = ([([], 'idle')], {
    'idle': ('ブラックジャックは、札の合計を 21 に近づける勝負。絵札は 10、A は 11 か 1 に数えます。席の「賭ける」を右クリックで座って賭け、番が来たら「引く」「止める」「倍」を押してください。21 を超えたら負け。勝てば 200%、最初の 2 枚で 21 なら 250%。私は 17 以上で止まります。', [],
             [('わかった', [], [], None)]),
})
DIALOGUES['basil'] = ([([], 'idle')], {
    'idle': ('ポーカーは私と 5 枚ずつの勝負だ。賭けて配られたら、捨てたい札を右クリックで選んで「決定」。替えられるのは 1 回きり。私より上の役なら勝ちで、役が大きいほど払いも大きい。ワンペアとツーペアは 200%、スリーカード・ストレート・フラッシュは 300%、フルハウス 500%、フォーカード 1000%、ストレートフラッシュは 5000%。同じ役でも札が強ければ賭けは返す。', [],
             [('わかった', [], [], None)]),
})
# 魔物レースと魔物の闘技の係(③ 2026-11-21。左右の翼)
NPCS.update({'renard': ('レース係のルナール', 'renard', 457, 91, 198, 90.0, 'casino'),
             'marco': ('闘技係のマルコ', 'marco', 400, 91, 194, -90.0, 'casino')})
DIALOGUES['renard'] = ([([], 'idle')], {
    'idle': ('魔物レースへようこそ! 机の上を 6 体の小さな魔物が走ります。1 着になると思う魔物の枠を右クリックして賭けてください。調子の良い魔物ほど勝ちやすい分、倍率は低め。最初の賭けから 20 秒で出走です。', [],
             [('わかった', [], [], None)]),
})
DIALOGUES['marco'] = ([([], 'idle')], {
    'idle': ('ここは魔物の闘技だ。小さな魔物が 2 体、机の上で殴り合う。勝つと思う方の枠を右クリックして賭けな。強さと倍率は試合の前に出してある。強い方は勝ちやすいが、払いは渋い。最初の賭けから 20 秒で始めるぜ。', [],
             [('わかった', [], [], None)]),
})
DIALOGUES['lucien'] = ([([], 'idle')], {
    'idle': ('お集めになったコインは、こちらで景品とお取り替えいたします。ここでしか手に入らない品もございますよ。', [],
             [('景品を見る', [], ['casino:prize'], None), ('やめておく', [], [], None)]),
})
DIALOGUES['miko'] = ([([], 'idle')], {
    'idle': ('茸の糸は森じゅうに張っていて、どこで何が起きたか教えてくれるの。エルダの魔物がどこに棲んで、何を落とすか、全部この図録に写してあるわ。見ていく?', [],
             [('魔物の図録を見る', [], ['town:bestiary:elda'], None), ('やめておく', [], [], None)]),
})
# エルダの村の限定のレシピ(カルムと同じ型)。終えると、その村の料理を調理台で作れる(rpg/recipes の unlock)
STORY.update({
    'recipe_canopia': ('梢の樹蜜焼き', '網の森で棘蜘蛛を 4 匹倒し、樹液 2 つを樹上の村カノピアの長老ウィロウに届けよう。\n樹液は古樫の木から。終えると「梢の樹蜜焼き」を調理台で作れる。', 16, ['elda_call'],
                       [kill('thorn_spider', 4, 'webwood'), deliver('tree_sap', 2, 'webwood')], 0.9, 'willow', 'willow',
                       '梢の蜂は、蜘蛛の糸に巣を取られて困っておる。網の森の棘蜘蛛を 4 匹、払ってくれぬか。ついでに樹液を 2 つ。礼に、この村の樹蜜焼きを教えよう。', '網の森は村の南東じゃ。樹液は古樫を伐ると出る。',
                       'ありがたい。樹液に蜜を溶いて、肉に塗って梢の風で焼くのじゃ。', '調理台で「梢の樹蜜焼き」を作れるぞ。クリティカルの一撃が重くなる。'),
    'recipe_noll': ('穴蔵の根菜煮', '森の薬草 3 つと苦根 2 つを、丘の穴の村ノルの村長ホブに届けよう。\nどちらも森の薬草の茂みから。終えると「穴蔵の根菜煮」を調理台で作れる。', 12, ['elda_call'],
                    [deliver('forest_herb', 3, 'west_glade'), deliver('bitter_root', 2, 'west_glade')], 0.7, 'hob', 'hob',
                    'うちの穴蔵の根菜煮はね、苦根を入れるのがこつなんだ。森の薬草を 3 つと苦根を 2 つ持ってきてくれたら、作り方を教えるよ。', '薬草の茂みは、村の東の空き地にもあるよ。',
                    'よしよし。苦根は先に茹でこぼして、穴蔵の竈でことこと煮るんだ。', '調理台で「穴蔵の根菜煮」を作れるよ。食べると、薬や癒しがよく効くようになる。'),
    'recipe_ashibe': ('池の燻し魚', '灯の沼で迷い火を 4 つ鎮め、迷い火の残り火 2 つを池の村アシベの網元ナミに届けよう。\n終えると「池の燻し魚」を調理台で作れる。', 14, ['elda_call'],
                      [kill('wisp', 4, 'fen_lights'), deliver('wisp_ember', 2, 'fen_lights')], 0.8, 'nami', 'nami',
                      '池の魚は、迷い火の残り火で燻すと身が軽くなるの。灯の沼の迷い火を 4 つ鎮めて、残り火を 2 つ持ってきて。燻し方を教えるわ。', '灯の沼は村の東よ。',
                      'いい火ね。網に魚を並べて、残り火の煙でゆっくり燻すの。', '調理台で「池の燻し魚」を作れるわ。食べると水鳥みたいに身軽になって、攻撃をかわしやすくなる。'),
    'recipe_sumika': ('炭火の串焼き', '東の高台で角鹿を 4 頭狩り、鹿肉 3 つを炭焼きの野営地スミカの炭焼きクロに届けよう。\n終えると「炭火の串焼き」を調理台で作れる。', 15, ['elda_call'],
                      [kill('horned_deer', 4, 'east_heights'), deliver('venison', 3, 'east_heights')], 0.8, 'kuro', 'kuro',
                      '窯の炭が一番うまくなるのは、串焼きを焼く時だ。東の高台で角鹿を 4 頭狩って、鹿肉を 3 つ持ってこい。焼き方を教えてやる。', '高台は野営地の北東だ。突進は横へ避けろ。',
                      '上等な肉だ。炭は真っ赤じゃなく、白くなってからだ。', '調理台で「炭火の串焼き」を作れる。食うと体が温まって、技の戻りが早くなる。'),
})
FOLK.update({
    'laila': ('カルマードの冒険者ギルドへようこそ。依頼は掲示板と、わたしに聞いてください。ステータスの振り直しも承ります。', 'guild'),
    'fatima': ('荒野の雑貨だよ。スキルブックとカードパックはここ。装備は市場の専門店へどうぞ。', 'shop:calm_general'),
    'jamil': ('曲刀も槍も弓も、市場で一番の品揃えだ。', 'shop:calmard_weapon'),
    'nour': ('砂除けの兜に、日除けの鎧。荒野の備えはここで揃うよ。', 'shop:calmard_armor'),
    'salma': ('傷薬にマナの薬、毒消しも。蠍の毒には毒消しを忘れずに。', 'shop:calmard_potion'),
    'omar': ('一度読めば、一番近い都へひとっ飛び。巻物はいかが。', 'shop:calmard_scroll'),
    'hakim': ('砂から出た品は、力を隠しておる。わしが見てやろう。', 'shop:calmard_identify'),
    'rashid': ('鍛冶場だ。買い取り、鑑定、修理、何でも持ってきな。', 'shop:calm_smith'),
    'amina': ('カルマード銀行へようこそ。お預かりした品は、どの町の銀行でもお出しできます。', 'bank'),
    'karim': ('砂の都の交易場だ。売るのも買うのも、値は自分で決めな。', 'market'),
    'dalia': ('隊商宿の店よ。旅の装備ならお任せ。薬の棚には、ザハラでしか出さない香辛料煮込みと砂除けの茶、湧き水の霊薬もあるわ。', 'market:zahra'),
    'basim': ('駱駝の蹄鉄も剣も、同じ火で打つ。修理なら任せな。', 'shop:calm_smith'),
    'kamal': ('塩の町の店へようこそ。塩漬けの干し肉もあるよ。', 'market:milha'),
    'idris': ('塩は鉄を錆びさせる。こまめに手入れしな。', 'shop:calm_smith'),
    'hala': ('崖の下の店です。梯子を上らなくても買えますよ。', 'market:wadia'),
    'faris': ('岩陰の鍛冶場だ。風が強い日は火がよく起きる。', 'shop:calm_smith'),
    'rania': ('竪穴の村の店だよ。穴の中は涼しいでしょう。', 'market:hufra'),
    'mina': ('倉の村の店です。品は倉からすぐ出せます。', 'market:garfa'),
    'nadim': ('天幕の店へようこそ。次の水場へ移る前に、何か買っていきな。', 'market:azal'),
    'sami': ('風の塔の村の店だよ。品は風の通る所に置いてる。', 'market:hawa'),
    'tamar': ('調査隊の物資を分けてる。ここまで運ぶのは大変なんだ。', 'market:selka'),
})
IDLE.update({
    'tariq': '城壁の門は、日の入りと共に閉めている。遅れるなよ。',
    'khalid': '硬貨は嘘をつかない。だが、人は硬貨で嘘をつく。',
    'murad': '鋳造所の炉は、王の時代から一度も火を落としておらん。',
    'rahim': '砂の上の道は、毎日形を変える。星だけが変わらん。',
    'nasra': '塩は、何でも長く残します。言葉も、記憶も。',
    'zayd': 'この崖の縞の一本一本が、千年の年月だ。',
    'moussa': '穴の底は、夏でも涼しいんだ。',
    'yusuf': '倉には、三年分の麦が眠っておる。',
    'aziz': '水場から水場へ。我らは砂と共に生きる。',
    'farah': '地下水路は、山の雪が送ってくれる水の道です。',
    'orhan': '掘れば掘るほど、分からないことが増えていく。',
})


# ================================================================== 序章 リーフェ平原の残り(P4。依頼者の指示 2026-11-15「リーフェ平原の残りの内容を終わらせて」)
# 順 7: メインを 8 へ(登録 → 草原の異変 → デザリアの目覚め → 牙 → 牧場の町の異変 → 森とゴブリン → ゴブリンの地下砦 → 風穴の番人 → エルダへ)、
# サブ 20、都ミルフェン・町 2・村 5 の人と店。立つ所は建物の中(GameTest で型の中の空いた所を探した)。数値と文は私の判断の初期値。
TOWN_LEVEL.update({'milfen': 8, 'ranch': 5, 'quarry': 8, 'fishing': 3, 'lighthouse': 6, 'ferry': 4, 'reeds': 9, 'apiary': 7})
RIEFE_MARKETS = {
    'milfen': ('ミルフェン', [4, 7, 10]), 'ranch': ('ハルヴェン', [4, 6]), 'quarry': ('グラニア', [7, 9]), 'fishing': ('シオサキ', [2, 4]),
    'lighthouse': ('ルクセ', [5, 7]), 'ferry': ('ワタリベ', [3, 5]), 'reeds': ('アシハラ', [8, 10]), 'apiary': ('ミエル', [6, 8]),
}
for _m, (_name, _levels) in RIEFE_MARKETS.items():
    SHOPS[_m + '_weapon'] = (_name + 'の武器屋', _levels, False, False, [], False, [], dict(gear=WEAPONS))
    SHOPS[_m + '_armor'] = (_name + 'の防具屋', _levels, False, False, [], False, [], dict(gear=ARMORS))
    SHOPS[_m + '_potion'] = (_name + 'の薬屋', [], False, False, [], False, [(b, lv) for lv in _levels for b in BREWS])
    SHOPS[_m + '_scroll'] = (_name + 'の巻物屋', [], False, False, [], False, [], dict(scrolls=[TOWN_LEVEL[_m]]))
    MARKET_GENERAL[_m] = 'general'

NPCS.update({
    # 最初の町の教会
    'elsie': ('シスター・エルシー', 'elsie', 31, 71, 383, 90.0, 'quest'),
    # 交易都市ミルフェン
    'aldric': ('ミルフェンの受付アルドリック', 'aldric', 473, 72, 280, 180.0, 'guild'),
    'corvin': ('商人コルヴィン', 'corvin', 503, 71, 232, 90.0, 'merchant'),
    'brunhild': ('鍛冶屋ブリュンヒルド', 'brunhild', 501, 72, 272, 90.0, 'smith'),
    'osric': ('銀行員オズリック', 'osric', 447, 72, 281, 180.0, 'bank'),
    'harold': ('交易場のハロルド', 'harold', 493, 72, 305, 180.0, 'market'),   # 交易場の係(2026-11-20。立つ所は交易組合の館: gen_milfen)
    'mabel': ('鑑定士メイベル', 'mabel', 423, 72, 288, -90.0, 'identifier'),
    'edmund': ('交易組合長エドムント', 'edmund', 489, 72, 305, 180.0, 'quest'),
    'ines': ('商家の娘イネス', 'ines', 464, 72, 302, 180.0, 'quest'),
    # 牧場の町ハルヴェン
    'bruno': ('牧場主ブルーノ', 'bruno', -471, 74, -29, 0.0, 'quest'),
    'greer': ('粉屋のグリア', 'greer', -410, 72, -79, 0.0, 'merchant'),
    'tam': ('蹄鉄屋タム', 'tam', -411, 72, -101, 0.0, 'smith'),
    'nell': ('牧童のネル', 'nell', -501, 72, -61, -90.0, 'quest'),
    # 石切りの段町グラニア
    'magnus': ('石工の親方マグヌス', 'magnus', 420, 67, -765, 0.0, 'quest'),
    'petra': ('商人ペトラ', 'petra', 404, 72, -807, 0.0, 'merchant'),
    'gideon': ('鍛冶屋ギデオン', 'gideon', 384, 72, -807, 0.0, 'smith'),
    'wren': ('見張りのレン', 'wren', 434, 72, -807, 0.0, 'quest'),
    # 村
    'umi': ('網元のうみ', 'umi', -460, 65, 531, 0.0, 'merchant'),
    'kai': ('漁師のカイ', 'kai', -510, 66, 536, 0.0, 'quest'),
    'lior': ('灯台守リオル', 'lior', 652, 75, 106, 0.0, 'merchant'),
    'maris': ('羊飼いマリス', 'maris', 639, 76, 148, 0.0, 'quest'),
    'sendo': ('渡し守のせんどう', 'sendo', -142, 66, -230, 0.0, 'quest'),
    'kiku': ('茶屋のきく', 'kiku', -138, 66, -192, 180.0, 'merchant'),
    'kaya': ('葦編みのかや', 'kaya', -241, 71, -843, 90.0, 'merchant'),
    'gen': ('葦舟の源', 'gen', -229, 71, -829, 90.0, 'quest'),
    'melli': ('蜜屋のメリ', 'melli', 219, 86, -595, 0.0, 'merchant'),
    'bern': ('養蜂家ベルン', 'bern', 192, 86, -576, -90.0, 'quest'),
})
FOLK.update({
    'aldric': ('ミルフェンの冒険者ギルドへようこそ。交易の護衛の仕事も多いぞ。ステータスの振り直しも受け付けている。', 'guild'),
    'corvin': ('海と街道の品が集まる店だよ。武器でも薬でも、何でも見ていってくれ。', 'market:milfen'),
    'brunhild': ('港の船の金具を打つ鍛冶場だ。買い取り、鑑定、修理。持ってきな。', 'shop:smith'),
    'osric': ('ミルフェン銀行でございます。お預かりの品は、どの町の銀行でもお出しします。', 'bank'),
    'harold': ('交易組合の交易場へようこそ。品を出すのも買うのも、ここで承ります。', 'market'),
    'mabel': ('未鑑定の品ね。光にかざせば、隠れた力も見えるわ。', 'shop:town_identify'),
    'greer': ('粉と干し草と、旅の品も少し置いてるよ。', 'market:ranch'),
    'tam': ('蹄鉄を打つ手で、剣も直してやる。研ぎもな。', 'shop:smith'),
    'petra': ('石切りの町の店よ。坂を上り下りして疲れたら、薬もあるわ。', 'market:quarry'),
    'gideon': ('石の鑿も剣も同じ鉄だ。修理なら任せろ。', 'shop:smith'),
    'umi': ('漁師の村の店さ。干物の匂いは勘弁しておくれ。', 'market:fishing'),
    'lior': ('灯台の下の店だ。夜も灯りは消さないよ。', 'market:lighthouse'),
    'kiku': ('渡しを待つ間に、お茶と旅の品をどうぞ。', 'market:ferry'),
    'kaya': ('葦で編んだ籠と、旅の品を置いています。', 'market:reeds'),
    'melli': ('花と蜜の村の店よ。甘い匂いにつられて蜂が来ても、慌てないでね。', 'market:apiary'),
})
Z.update({'slime_meadow': (0, 280, 60), 'wolf_hills': (-260, 60, 70), 'boar_woods': (250, -60, 70), 'goblin_camp': (90, -330, 55),
          'cape_meadow': (-420, 380, 55), 'south_fields': (220, 480, 55), 'west_rocks': (-600, 120, 55), 'east_pasture': (520, -120, 55),
          'flower_slope': (330, -380, 55), 'goblin_ridge': (-430, -560, 55), 'quarry_wilds': (600, -560, 55), 'lakeshore': (-470, -860, 55)})

STORY.update({
    # ---- メイン(序章に足す 3。依頼人はガロウ。ガロウの会話は下で手で足す)
    # 「デザリアの目覚め」は外した(デザリアを止めた: 依頼者の決定 2026-12-08。草原の異変 → 狼の牙・剣の丘の祈り)
    'ranch_trouble': ('牧場の町の異変', '西の牧場の町ハルヴェンの畑を、東の捨て牧の野から来る歩く案山子が荒らしている。捨て牧の野で歩く案山子を 4 体倒し、牧場主ブルーノに知らせよう。\n案山子は火に弱い。燃える種は横へ避け、跳び退きの後を追おう。', 5, ['wolf_fangs'],
                      [kill('scarecrow', 4, 'east_pasture'), talk('bruno')], 0.9, 'bruno', 'garou', '', '',
                      'ギルドの冒険者か!東の牧草地は、うちが捨てた古い放牧地だ。立てっぱなしの案山子が、ある晩から歩き出して……。片付けてくれたのか、恩に着る。',
                      '案山子の胸に、光る石が埋まっていた。風穴の方から来た石だと、皆が噂している。ガロウにも伝えてくれ。'),
    'goblin_fort': ('ゴブリンの地下砦', '北西の岩山の地下砦に、ゴブリンの首領がいる。門から地下へ下り、首領を倒して、ガロウに報告しよう。\n首領は体力が半分を切ると吠えて暴れ出す。足元の赤い印には踏み込むな。', 7, ['woods_and_goblins'],
                    [reach('goblin_fort_gate', -282, -700, 10), dict(type='kill', target='mmmo:goblin_chief', count=1, x=-392, z=-664, radius=14)], 1.2, 'garou', 'garou', '', '', '', ''),
    # ---- サブ(20)
    'church_prayer': ('剣の丘の祈り', '北の古戦場の剣の丘へ行き、倒れた人々のために祈ろう。着いたその場で完了。', 4, ['slime_trouble'],
                      [reach('sword_hill_prayer', 116, -166, 8)], 0.6, 'elsie', 'elsie',
                      '北の剣の丘は、昔の戦の跡です。風穴が騒ぎ出してから、丘で泣き声を聞いたという人がいます。……代わりに祈ってきてもらえますか?', '剣の丘は町の北、街道から東へ外れた所です。',
                      'ありがとう。丘の風も、少し静かになるでしょう。', ''),
    'milfen_bees': ('交易路の蜂', '南の黄金の麦の野で、花蜂を 5 匹倒そう。倒し終えたその場で完了。\n花粉の溜めは離れて待ち、刺しの突っ込みは横へ。', 6, ['wolf_fangs'],
                    [kill('flower_bee', 5, 'south_fields')], 0.7, 'edmund', 'edmund',
                    'ミルフェンの交易組合だ。南の麦の野で、荷馬車が花蜂に襲われている。5 匹、追い払ってくれ。', '麦の野は都の南西だ。蜂は群れると厄介だぞ。',
                    '荷が通れるようになった。組合から礼を出そう。', ''),
    'milfen_tusks': ('石英の牙', '北の捨て牧の野の角猪から石英の牙を 2 本集めよう。揃ったその場で納めて完了。', 6, ['wolf_fangs'],
                     [deliver('quartz_tusk', 2, 'east_pasture')], 0.7, 'ines', 'ines',
                     '父の店で、石英の牙の細工が評判なの。北の捨て牧の野の角猪から、2 本取ってきてくれない?', '角猪は背中が弱いわ。突進の後に回り込んで。',
                     'きれいな牙!父も喜ぶわ。', ''),
    'milfen_warlord': ('鉄くずの戦頭', '北西の鉄くずの尾根で、ゴブリンの戦頭を 1 体倒そう。倒し終えたその場で完了。\n大盾の正面は硬い。背中へ回ろう。', 9, ['milfen_bees'],
                       [kill('goblin_warlord', 1, 'goblin_ridge')], 0.9, 'edmund', 'edmund',
                       '北西の尾根の戦頭が、隊商から鉄を奪って盾にしている。あれを倒さねば、北の道は開かん。', '戦頭の大盾は正面からでは崩れん。背中を狙え。',
                       '戦頭を倒したか!北の道も通れる。', ''),
    'halven_meat': ('冬の蓄え', '角猪から獣の肉を 4 つ集めよう。揃ったその場で納めて完了。', 5, ['wolf_fangs'],
                    [deliver('game_meat', 4, 'boar_woods')], 0.7, 'nell', 'nell',
                    '案山子のせいで、牧場の羊が減っちゃった。冬の蓄えに、獣の肉を 4 つ分けてくれない?東の森の角猪が近いよ。', '角猪は東の森。牙の突き上げに気をつけて。',
                    'ありがとう!これで冬も越せる。', ''),
    'halven_wolves': ('羊を守れ', '西の風削りの岩原で、平原狼を 6 体倒そう。倒し終えたその場で完了。', 4, ['wolf_fangs'],
                      [kill('plains_wolf', 6, 'west_rocks')], 0.7, 'nell', 'nell',
                      '西の岩原の狼が、夜になると羊を狙いに来るんだ。6 体、追い払って!', '岩原は町の西、海の手前だよ。',
                      'これで羊も安心して眠れるね。', ''),
    'halven_bison': ('湖畔の野牛', '北の葦風の湖畔林で、結晶角の野牛を 1 頭倒そう。倒し終えたその場で完了。\n突進の後に結晶が弾ける。止まった所から離れよう。', 9, ['ranch_trouble'],
                     [kill('crystal_bison', 1, 'lakeshore')], 0.9, 'bruno', 'bruno',
                     '北の湖畔に、角が結晶の野牛が出た。うちの牛の群れが怯えて柵を破りそうだ。……頼めるか。', '野牛は背中が弱い。突進は横へ避けろ。',
                     'あの野牛を倒したのか!牛たちも落ち着くだろう。', ''),
    'grania_crystal': ('結晶の角', '東の砕石の荒れ野の結晶角の野牛から、野牛の結晶角を 2 本集めよう。揃ったその場で納めて完了。', 9, ['ranch_trouble'],
                       [deliver('bison_crystal', 2, 'quarry_wilds')], 0.9, 'magnus', 'magnus',
                       '石を割るのに、野牛の結晶角が要る。並の鑿では、最近の石は硬すぎてな。2 本、頼む。', '野牛は砕石の荒れ野だ。角の構えはスキルで崩せ。',
                       'いい角だ。これで石が割れる。', ''),
    'grania_goblins': ('石切り場の見張り', '東の砕石の荒れ野で、ゴブリンを 6 体倒そう。倒し終えたその場で完了。', 8, ['wolf_fangs'],
                       [kill('goblin', 6, 'quarry_wilds')], 0.8, 'wren', 'wren',
                       '石切り場の道具を、ゴブリンが盗みに来るの。荒れ野の 6 体、片付けてくれる?', '荒れ野は町の東。盾を構えたらスキルを当てて。',
                       '見張りが楽になったわ。ありがとう。', ''),
    'grania_pit': ('古い採石穴', '南東の古い採石穴の入口まで行き、中の様子を見てこよう。着いたその場で完了。', 7, ['wolf_fangs'],
                   [reach('grania_old_pit', 590, -720, 10)], 0.6, 'magnus', 'magnus',
                   '南東の古い採石穴から、夜に光が漏れていると石工たちが言う。入口まで見てきてくれ。', '採石穴は町の南東、荒れ野の手前だ。',
                   '光る石か……。風穴の欠片が、地の底まで回っているのかもしれん。', ''),
    'shiosaki_slimes': ('浜のスライム', '南西の潮風の草地で、草原スライムを 6 体倒そう。倒し終えたその場で完了。', 2, ['slime_trouble'],
                        [kill('meadow_slime', 6, 'cape_meadow')], 0.6, 'kai', 'kai',
                        '岬の草地のスライムが、干してる網に絡まって困ってるんだ。6 体、頼めるかい。', '草地は村の北だよ。',
                        '網が無事だ!助かったよ。', ''),
    'shiosaki_gel': ('網の手入れ', '草原スライムからスライムの粘液を 4 つ集めよう。揃ったその場で納めて完了。', 3, ['shiosaki_slimes'],
                     [deliver('slime_gel', 4, 'cape_meadow')], 0.6, 'kai', 'kai',
                     'スライムの粘液を網に塗ると、潮で傷まないんだ。4 つ、集めてくれないか。', '潮風の草地のスライムから取れるよ。',
                     'これで網も長持ちする。ありがとな。', ''),
    'ruxe_straw': ('呪いの藁', '北西の捨て牧の野の歩く案山子から呪いの藁を 3 つ集めよう。揃ったその場で納めて完了。', 6, ['wolf_fangs'],
                   [deliver('cursed_straw', 3, 'east_pasture')], 0.7, 'maris', 'maris',
                   '羊たちが、北西から漂ってくる藁の匂いで暴れるの。案山子の藁を燃やして、どんな物か確かめたい。3 つ、お願い。', '案山子は北西の捨て牧の野よ。',
                   'この藁……燃やすと青い火が出るわ。ただの藁じゃない。', ''),
    'ruxe_boars': ('灯台の道', '北西の捨て牧の野で、角猪を 4 頭倒そう。倒し終えたその場で完了。', 6, ['wolf_fangs'],
                   [kill('horned_boar', 4, 'east_pasture')], 0.7, 'maris', 'maris',
                   '灯台へ油を運ぶ道に、角猪が居座っているの。4 頭、どかしてくれる?', '牧草地は村の北西。突進は横へ避けて。',
                   '油が届けば、灯台の火も絶えないわ。', ''),
    'wataribe_wolves': ('渡しの客', '西の丘で、平原狼を 5 体倒そう。倒し終えたその場で完了。', 3, ['slime_trouble'],
                        [kill('plains_wolf', 5, 'wolf_hills')], 0.6, 'sendo', 'sendo',
                        '渡しの客が、西の丘で狼に追われてな。5 体、追い払ってくれ。', '丘は川の南西だ。',
                        '客も安心して渡れる。', ''),
    'wataribe_mill': ('崩れた大風車', '南西の崩れた大風車まで行き、様子を見てこよう。着いたその場で完了。', 4, ['wataribe_wolves'],
                      [reach('wataribe_windmill', -200, 250, 10)], 0.6, 'sendo', 'sendo',
                      '南の崩れた大風車に、夜な夜な灯りが見える。わしは渡しを離れられん。見てきてくれんか。', '大風車は町の西、川を渡った南だ。',
                      '誰も居なかったか……。風の音だったのかもしれんな。', ''),
    'ashihara_goblins': ('尾根のゴブリン', '西の鉄くずの尾根で、ゴブリンを 6 体倒そう。倒し終えたその場で完了。', 8, ['wolf_fangs'],
                         [kill('goblin', 6, 'goblin_ridge')], 0.8, 'gen', 'gen',
                         '尾根のゴブリンが、葦舟を盗んで湖を渡ってくる。6 体、懲らしめてくれ。', '尾根は村の南西。鉄くずの盾にはスキルだ。',
                         '舟も戻ってきた。ありがてえ。', ''),
    'ashihara_badge': ('戦頭の鉄章', '鉄くずの尾根のゴブリンの戦頭から、戦頭の鉄章を 1 つ持ち帰ろう。手に入れたその場で納めて完了。', 9, ['ashihara_goblins'],
                       [deliver('warlord_badge', 1, 'goblin_ridge')], 0.9, 'gen', 'gen',
                       '戦頭どもは、胸に鉄の印を付けている。あれを持ち帰れば、村の皆も安心する。', '戦頭は尾根の奥だ。背中を狙え。',
                       'これが戦頭の印か……。もう怖がることはねえ。', ''),
    'miel_bees': ('荒れた花蜂', '南東の蜂鳴きの斜面で、花蜂を 6 匹倒そう。倒し終えたその場で完了。', 7, ['wolf_fangs'],
                  [kill('flower_bee', 6, 'flower_slope')], 0.7, 'bern', 'bern',
                  '斜面の花蜂が、腹に花を咲かせて荒れている。うちの蜂の巣箱まで襲いに来るんだ。6 匹、頼む。', '斜面は村の南東。花粉の溜めの間は離れて。',
                  '巣箱が守られた。蜜を少し分けよう。', ''),
    'miel_stingers': ('花蜂の針', '蜂鳴きの斜面の花蜂から花蜂の針を 4 本集めよう。揃ったその場で納めて完了。', 7, ['miel_bees'],
                      [deliver('bee_stinger', 4, 'flower_slope')], 0.7, 'bern', 'bern',
                      '花蜂の針から、蜂を落ち着かせる香を作れるんだ。4 本、集めてくれないか。', '針は花蜂から取れる。刺されないように。',
                      'これで香が作れる。ありがとう。', ''),
})
MAIN_CHAPTER.update({'ranch_trouble': 0, 'goblin_fort': 0})
# 釣り(依頼者の決定 2026-11-17。fishing/Fishing、tools/gen_fishing.py): 漁師カイの主の魚の依頼。依頼の話が主の居る所と時の手がかり。
# 魚は本作の主の魚(依頼者の決定 2026-12-13「五体自作」。主の池で主の餌を付けた時だけ掛かる)。釣ったその場で納めて完了
def _fish(f):
    return dict(type='deliver', target='mmmo:' + f, count=1, x=0, z=0, radius=1)


STORY.update({
    'fish_lord_riefe': ('月見の池の主', 'リーフェ平原の月見の池で、夜に現れる主「月眼の大魚」を釣ろう。竿の餌の枠に主の餌を付けて。釣ったその場で納めて完了。', 6, ['shiosaki_gel'],
                [_fish('lord_moon_eye')], 0.8, 'kai', 'kai',
                'この辺りの月見の池には主がいる。額に満月を生やした大きな魚で、夜にしか掛からない。主の餌を竿に付けて池で待てば、きっと掛かる。釣ってみないか。',
                '主は月見の池の夜だ。主の餌は俺の店にある。竿の強さは 2 は要る。', 'これが月見の池の主か……!', ''),
    'fish_lord_elda': ('沈み木の淵の主', 'エルダ大森林の沈み木の淵で、雨か夜に現れる主「苔鎧の古魚」を釣ろう。竿の餌の枠に主の餌を付けて。釣ったその場で納めて完了。', 16, ['fish_lord_riefe'],
                [_fish('lord_moss_ancient')], 0.8, 'kai', 'kai',
                '森の沈み木の淵には、背に若木を生やした古い魚が居るって話だ。雨か夜に、主の餌に食いつくらしい。',
                '森の主は雨か夜だ。主の餌はソラの店にある。竿の強さは 3 は要る。', '森の主まで釣るとは……。', ''),
    'fish_lord_calm': ('涸れ谷の泉の主', 'カルム荒野の涸れ谷の泉で、朝に現れる主「涸れ泉の主」を釣ろう。竿の餌の枠に主の餌を付けて。釣ったその場で納めて完了。', 26, ['fish_lord_elda'],
                [_fish('lord_glass_spring')], 0.8, 'kai', 'kai',
                '荒野の涸れ谷の泉には、ガラスの体をした主が居る。朝のうちだけ、主の餌に食いつくんだと。',
                '荒野の主は朝(5 時〜11 時)だ。竿の強さは 4 は要る。', '砂が流れてる……本当にガラスの魚だ。', ''),
    'fish_lord_glacie': ('星落ちの湖の主', 'グラシエ山脈の星落ちの湖で、夜に現れる主「星氷の主」を釣ろう。竿の餌の枠に主の餌を付けて。釣ったその場で納めて完了。', 36, ['fish_lord_calm'],
                [_fish('lord_star_ice')], 0.8, 'kai', 'kai',
                '山の星落ちの湖には、星を呑んで凍りついた魚が居る。夜にだけ、主の餌に掛かるらしい。',
                '山の主は夜だ。竿の強さは 4 は要る。', '星を釣り上げたようなもんだ。', ''),
    'fish_lord_nocte': ('澱の大沼の主', 'ノクト湿地の澱の大沼で、雨か夜に現れる主「澱の古魚」を釣ろう。竿の餌の枠に主の餌を付けて。釣ったその場で納めて完了。', 46, ['fish_lord_glacie'],
                [_fish('lord_silt_ancient')], 0.8, 'kai', 'kai',
                '湿地の澱の大沼の底には、化石になりかけた古い魚が居る。体の穴に鬼火が棲んでるって話だ。最後の主だ。',
                '湿地の主は雨か夜だ。とんでもない大物だから、竿の強さは 5 が要る。', 'これで全部の主を釣ったな。あんたは本物の釣り人だ。', ''),
})
# 依頼の品の報酬(依頼者の指示 2026-11-22「浮きはクエストでも貰えるように」)。主の依頼ごとに浮きを 1 つ。どの浮きかは私の判断(先へ進むほど効きの強い物)
# 主の依頼の品の報酬: その地域の本作の浮き(2026-12-13。前は Stardew Fishing の浮き。Stardew Fishing を外したので差し替えた)
QUEST_ITEMS = {'fish_lord_riefe': ['mmmo:straw_float'], 'fish_lord_elda': ['mmmo:moss_float'],
               'fish_lord_calm': ['mmmo:gold_dust_float'], 'fish_lord_glacie': ['mmmo:ice_float'],
               'fish_lord_nocte': ['mmmo:wisp_float'],
               'runaway_horse': ['mmmo:mount_whistle']}   # 依頼者の指示 2026-12-23
IDLE.update({'edmund': '交易は街道と海の両方だ。どちらも止めるわけにはいかん。', 'ines': '港の船は、いつか遠い国から来たのよ。',
             'bruno': '牧場の朝は早い。案山子の夢を見なきゃいいがな。', 'nell': '羊は百匹いるよ。名前も全部覚えてる!',
             'magnus': '石は嘘をつかん。叩けば分かる。', 'wren': '高台からは、町が全部見えるのよ。',
             'kai': '岬の向こうは、ずっと海だ。', 'maris': '灯台の光は、羊たちも好きなの。', 'sendo': '川は今日も穏やかじゃ。',
             'gen': '湖の葦は、風で歌う。', 'bern': '蜂は、願いを運ぶって言われてる。', 'elsie': '祈りは、誰かの願いを支える力です。'})
# メインの順(依頼者の決定 2026-11-14 案 A): 牙はデザリアの目覚めの後、森とゴブリンは牧場の町の後、風穴の番人は地下砦の後
QUESTS['wolf_fangs'] = QUESTS['wolf_fangs'][:3] + (['slime_trouble'],) + QUESTS['wolf_fangs'][4:]   # デザリアの目覚めを外した(2026-12-08)
QUESTS['woods_and_goblins'] = QUESTS['woods_and_goblins'][:3] + (['ranch_trouble'],) + QUESTS['woods_and_goblins'][4:]
QUESTS['gale_warden'] = QUESTS['gale_warden'][:3] + (['goblin_fort'],) + QUESTS['gale_warden'][4:]
# 遊びごとの隠し依頼(依頼者の指示 2026-11-15。quest/Secrets が確率で始める。目標の場所は無い = 地図に出ない。サブと同じく満たしたその場で終わる)
QUESTS.update({
    'secret_card_shark': ('賭場の影', '金の麦亭の酒場の奥から、誰かがあなたの勝ちっぷりを見ている。カードの勝負にさらに 5 回勝とう。', 5, [],
                          [dict(type='card_win', target='any', count=5, x=0, z=0, radius=1)], 0.8, 'hanna'),
    'secret_wind_rider': ('風を駆る者', '馬と風が一つになった。風の門岩・星見の台・鷲の岩を、馬で巡ろう。', 15, [],
                          [reach('wind_rider_arch', -604, -250, 12), reach('wind_rider_terrace', 700, -142, 12), reach('wind_rider_eagle', -300, -372, 12)], 1.0, 'tobin'),
    'secret_inn_regular': ('宿の常連', '宿の主人たちの間で、あなたの名前が噂になっている。宿にさらに 3 回泊まろう。', 10, [],
                           [dict(type='inn_rest', target='any', count=3, x=0, z=0, radius=1)], 0.8, 'hanna'),
    'secret_treasure': ('宝探しの勘', '地図に無い場所の宝箱の匂いが分かるようになってきた。神秘の宝箱をさらに 2 つ開けよう。', 15, [],
                        [dict(type='hidden_chest', target='any', count=2, x=0, z=0, radius=1)], 1.0, 'rina'),
    'secret_elite_hunter': ('精鋭狩り', '強い魔物ほど、あなたを避けるようになった。精鋭をさらに 5 体倒そう。', 15, [],
                            [dict(type='elite_kill', target='any', count=5, x=0, z=0, radius=1)], 1.0, 'garou'),
})
# 限定の店(隠し依頼の報酬): 賭場の裏の品(カードパックを安く・強化石・切り札の書)、宿の秘蔵の品(薬を安く・ザハラの料理・蘇生の書)
SHOPS['secret_gambler'] = ('賭場の裏の品', [], False, False, [('ace_card', 12)], False, [('card_pack', 2)])
SHOPS['secret_inn'] = ('宿の秘蔵の品', [], False, False, [('revive', 5)], False, [('heal_tonic', 1), ('mana_tonic', 1), ('caravan_stew', 10), ('spring_elixir', 10)])
# ガロウの会話(依頼人として): 目覚め・牧場・地下砦の案内と、地下砦の報告。第1章の案内(build_story)より後ろへ足す(序章を前の順で終えた人には第1章を先に出す)
def _riefe_garou():
    _ge, _gn = DIALOGUES['garou']
    _ge[:] = [e for e in _ge if e[1] not in ('see_hunter', 'woods_brief', 'gale_brief')]
    _at = next(k for k, (w, n) in enumerate(_ge) if n == 'need_register')
    _ge[_at:_at] = [
        (['quest_ready:goblin_fort'], 'fort_done'), (['quest_active:goblin_fort'], 'fort_wait'),
        (['quest_done:goblin_fort', 'quest_can:gale_warden'], 'gale_brief'),
        (['quest_done:woods_and_goblins', 'quest_can:goblin_fort'], 'fort_brief'),
        (['quest_done:ranch_trouble', 'quest_can:woods_and_goblins'], 'woods_brief'),
        (['quest_active:ranch_trouble'], 'ranch_wait'), (['quest_done:wolf_fangs', 'quest_can:ranch_trouble'], 'ranch_brief'),
        (['quest_done:slime_trouble', 'quest_none:wolf_fangs'], 'see_hunter'),
    ]
    _gn.update({
        'ranch_brief': ('西の牧場の町ハルヴェンから知らせだ。東の捨て牧の野の案山子が、歩いて畑を荒らすという。……案山子が、だ。片付けて、牧場主のブルーノに知らせてやれ。', [], [
            ('引き受ける', [], ['accept:ranch_trouble'], None), ('今は無理だ', [], [], None)]),
        'ranch_wait': ('捨て牧の野は町の東、街道の外れだ。案山子は火に弱い。終わったらハルヴェンのブルーノへ。', [], []),
        'woods_brief': ('案山子の胸に光る石、か。……風穴の欠片だな。次は東の森と北の野営地だ。角猪を2頭、ゴブリンを4体。盾を構えた奴には、スキルを叩き込め。', [], [
            ('引き受ける', [], ['accept:woods_and_goblins'], None)]),
        'woods_done': ('よくやった。ゴブリンどもは、北西の岩山の地下に砦を構えている。首領が風穴の欠片を身に付けて、手下を集めているらしい。……準備ができたら、また話そう。', [], [('報告する', [], ['complete:woods_and_goblins'], None)]),
        'fort_brief': ('北西の岩山の地下砦だ。門から地下へ下りれば、広間ごとに手下が湧く。奥の玉座に首領がいる。体力が半分を切ると吠えて暴れ出す。……行けるか?', [], [
            ('行く', [], ['accept:goblin_fort'], None), ('もう少し鍛える', [], [], None)]),
        'fort_wait': ('地下砦は北西の岩山だ。葦の村への道から枝道が出ている。足元の赤い印には踏み込むな。', [], []),
        'fort_done': ('首領を倒したか!胸の欠片は、やはり風穴の物だ。……すべての源は、北の果ての古の風穴にある。', [], [('報告する', [], ['complete:goblin_fort'], 'fort_thanks')]),
        'fort_thanks': ('風穴の番人のことを話そう。準備ができたら、また声をかけろ。', [], []),
        'gale_brief': ('風穴の「番人」だ。風をまとう巨体で、胸の核が開いた時が好機だと、古い記録にある。足元の赤い印には踏み込むな。……行けるか?', [], [
            ('行く', [], ['accept:gale_warden'], None), ('もう少し鍛える', [], [], None)]),
    })


def build_story():
    """STORY・CLUES・FOLK・IDLE から、依頼と会話を QUESTS・DIALOGUES へ足す(依頼人と報告先の節を、依頼の順に並べる)。"""
    givers = {}
    for q, v in STORY.items():
        name, desc, level, req, objs, ratio, turn_in, giver = v[:8]
        QUESTS[q] = (name, desc, level, req, objs, ratio, turn_in)
        givers.setdefault(giver, []).append(q)
    npcs = list(dict.fromkeys(list(FOLK) + list(IDLE) + list(CLUES) + [v[6] for v in STORY.values()] + [v[7] for v in STORY.values()]))
    for npc in npcs:
        if npc == 'garou':
            continue
        entries, nodes = [], {}
        for q, v in STORY.items():
            if v[6] == npc and q in MAIN_CHAPTER:  # メインでない依頼は満たしたその場で終わるので、報告の節は作らない
                nxt = next((q2 for q2, v2 in STORY.items() if q in v2[3] and v2[7] == npc and q2 in MAIN_CHAPTER) , None) if q in MAIN_CHAPTER else None
                entries.append((['quest_ready:' + q], q + '_done'))
                nodes[q + '_done'] = (v[10], [], [('報告する', [], ['complete:' + q], q + '_thanks')])
                nodes[q + '_thanks'] = (v[11] or 'ありがとう。', [], [('話を聞く', [], [], nxt + '_brief')] if nxt else [])
        for cond, text in CLUES.get(npc, []):
            # 話しかけた時に「話す」の目標を数えるので、最後の 1 人と話した時には依頼が「満たした」になっている(quest_active は外れる)
            q = cond.split(':')[1]
            key = 'clue_' + q
            entries.append(([cond], key))
            entries.append((['quest_ready:' + q], key))
            nodes[key] = (text, [], [])
        for q in givers.get(npc, []):
            v = STORY[q]
            entries.append((['quest_active:' + q], q + '_wait'))
            nodes[q + '_wait'] = (v[9], [], [])
        for q in givers.get(npc, []):
            v = STORY[q]
            entries.append((['quest_can:' + q], q + '_brief'))
            nodes[q + '_brief'] = (v[8], [], [('引き受ける', [], ['accept:' + q], None), ('今はやめておく', [], [], None)])
        if npc in FOLK:
            text, act = FOLK[npc]
            if act == 'guild':
                choices = [('振り直しの費用を聞く', ['has_class'], ['respec_quote'], None), ('ステータスを振り直す', ['has_class'], ['respec'], None), ('またね', [], [], None)]
            elif act.startswith('market:'):
                _mk = act.split(':')[1]
                choices = market_choices(_mk, MARKET_GENERAL.get(_mk, 'elda_general'))
            elif act == 'stable':
                # 貸し馬屋(依頼者の決定 2026-11-15): 笛を買う・笛を合成する(両手に笛を持って話しかける)
                choices = [('笛を買う', [], ['shop:town_stable'], None), ('笛を合成する(両手に笛を持つ)', [], ['mount_fuse'], None), ('やめておく', [], [], None)]
            elif act.startswith('inn:'):
                choices = [('泊まる(体力とマナが戻り、ここが復活の場所になる)', [], [act], None)]
                # 隠し依頼の限定の店(quest/Secrets): 宿の常連はどの宿でも、賭場の影はハンナ(金の麦亭の酒場)だけ
                choices.append(('宿の秘蔵の品を見る', ['quest_done:secret_inn_regular'], ['shop:secret_inn'], None))
                if npc == 'hanna': choices.append(('賭場の裏の品を見る', ['quest_done:secret_card_shark'], ['shop:secret_gambler'], None))
                choices.append(('やめておく', [], [], None))
            elif act == 'estate':
                # 選ぶ物は 1 つの頁に 8 つまで(DialoguePayload)。町の家・都市の家・家具屋は次の頁へ
                choices = [('この町の家', [], [], 'town_houses'), ('ほかの都市の家', [], [], 'cities'), ('家具と建材を見る', [], [], 'decor'),
                           ('家の鍵をもらう(失くした時)', [], ['house:key'], None), ('家を手放す(半額が戻る)', [], ['house:sell'], None), ('やめておく', [], [], None)]
                nodes['town_houses'] = ('この町の売り家は 5 軒。灯りと緑の札が目印よ。', [],
                                        [('値段を聞く', [], ['house:quote'], None)] + [(name + 'を買う', [], ['house:buy:' + h], None) for h, name in HOUSES]
                                        + [('やめておく', [], [], None)])
                # 大都市の売り家(依頼者の決定 2026-11-16: 今ある家を各大都市 3 軒。economy/CityHouses。名前は tools/gen_housing.py)
                nodes['cities'] = ('大きな都市にも売り家がありますの。どちらの都市かしら。', [],
                                   [(cname, [], [], 'city_' + c) for c, cname in CITY_HOUSES] + [('やめておく', [], [], None)])
                for c, cname in CITY_HOUSES:
                    nodes['city_' + c] = (cname + 'の売り家は 3 軒。広い順に大・中・小よ。お一人様一軒、今の家を手放せば買い替えられますわ。手放した家に置いた家具はそのまま残るから、持っていく物は先にしまってね。', [],
                                          [('値段を聞く', [], ['house:quote:' + c], None)]
                                          + [('家(%s)を買う' % s, [], ['house:buy:%s_%d' % (c, k + 1)], None) for k, s in enumerate(('大', '中', '小'))]
                                          + [('ほかの都市を見る', [], [], 'cities'), ('やめておく', [], [], None)])
                # 家具屋(依頼者の決定 2026-11-16: 家の中だけ自由に置く・壊す。店は tools/gen_housing.py)
                nodes['decor'] = ('家具は家の中なら好きに置いて、壊して並べ替えてもいいのよ。床や壁を張り替える建材もありますわ。', [],
                                  [('木の家具(%s)' % n, [], ['shop:house_wood_' + w], None) for w, n in (('oak', 'オーク'), ('spruce', 'トウヒ'), ('dark_oak', 'ダークオーク'), ('cherry', 'サクラ'))]
                                  + [('小物', [], ['shop:house_goods'], None), ('建材(16 個ずつ)', [], ['shop:house_build'], None), ('やめておく', [], [], None)])
            elif act == 'bank':
                choices = [('倉庫を開く', [], ['bank'], None), ('やめておく', [], [], None)]
            elif act == 'market':
                choices = [('交易場を使う', [], ['market'], None), ('やめておく', [], [], None)]   # 交易場(2026-11-20)
            else:
                choices = [('品物を見る', [], [act], None), ('やめておく', [], [], None)]
            nodes['idle'] = (text, [], choices)
        else:
            nodes['idle'] = (IDLE.get(npc, '……。'), [], [])
        entries.append(([], 'idle'))
        DIALOGUES[npc] = (entries, nodes)
    # ガロウ: 第1章の 1 件目(番人の後)
    g_entries, g_nodes = DIALOGUES['garou']
    v = STORY['elda_call']
    i = next(k for k, (w, n) in enumerate(g_entries) if n == 'need_register')
    g_entries[i:i] = [(['quest_active:elda_call'], 'elda_wait'), (['quest_can:elda_call'], 'elda_brief')]
    g_nodes['elda_brief'] = (v[8], [], [('行く', [], ['accept:elda_call'], None), ('もう少し準備する', [], [], None)])
    g_nodes['elda_wait'] = (v[9], [], [])
    # わが家(買った家の中でしゃがんで右クリック。economy/Estate)。話す人は居ない
    DIALOGUES['home'] = ([([], 'idle')], {'idle': ('わが家だ。暖炉の火が静かに揺れている。', [], [
        ('休む(全回復・ここで復活)', [], ['home:rest'], None), ('倉庫を開く', [], ['bank'], None),
        ('そばにいる人を招く(扉を開けられる)', [], ['house:invite_near'], None), ('招いた人を見る', [], ['house:guests'], None),
        ('招いた人を全部外す', [], ['house:uninvite_all'], None), ('やめておく', [], [], None)])})


build_story()
_riefe_garou()
# 漁師カイ: 釣りの記録と竿の店(2026-11-17)
_kai_entries, _kai_nodes = DIALOGUES['kai']
_KAI_FISH = [('釣具を見る', [], ['shop:fisher_tackle_riefe'], None), ('魚の納品の依頼を見る', [], ['board:fisher_riefe'], None), ('釣りの記録を見る', [], ['fishlog'], None)]   # 魚の依頼(2026-12-13。tools/gen_fishing.py も同じ選択肢を足す)
_kai_nodes['idle'] = (_kai_nodes['idle'][0], [], _KAI_FISH + [('またね', [], [], None)])
# 依頼の話の途中でも竿と記録を選べる(依頼者の指示 2026-11-17)。断る・閉じるの選択肢の前に入れる
for _k, (_t, _w, _c) in list(_kai_nodes.items()):
    if _k.endswith('_brief'):
        _kai_nodes[_k] = (_t, _w, _c[:1] + _KAI_FISH + _c[1:])
    elif _k.endswith('_wait'):
        _kai_nodes[_k] = (_t, _w, _c + _KAI_FISH + [('またね', [], [], None)])


# 依頼の経験値の掛け直し(バランスの決定 2026-11-15。docs/notes/p4-balance.md): 章ごとの倍率と例外
EXP_SCALE = {0: 0.26, 1: 0.37, 2: 0.25, -1: 0.05}
EXP_SCALE_QUEST = {'root_source': 0.25, 'shrine_depths': 0.26}


def _exp(q, ratio):
    return round(ratio * EXP_SCALE_QUEST.get(q, EXP_SCALE[MAIN_CHAPTER.get(q, -1)]), 3)


def write_shop_keeping(path, out):
    """店を書く(gen_story_glacier・gen_story_noct から。2026-12-09: 生成元のずれ)。今のファイルが有る時は、
    ほかの生成元が後から足したスキルブック(gen_support_skills など)を残し、書の並びは今のファイルの順にする。末尾の改行も今のまま。"""
    nl = False
    if os.path.exists(path):
        raw = open(path, 'rb').read()
        nl = raw.endswith(b'\n')
        old = [e for e in json.loads(raw.decode('utf-8')).get('items', []) if e.get('item') == 'mmmo:skill_book']
        items = out['items']
        gen = {e['skill']: e for e in items if e.get('item') == 'mmmo:skill_book'}
        books = [gen.get(e['skill'], e) for e in old] + [e for s, e in gen.items() if s not in {o['skill'] for o in old}]
        at = next((i for i, e in enumerate(items) if e.get('item') == 'mmmo:skill_book'), None)
        if at is None:
            at = sum(1 for e in items if e.get('item') in ('mmmo:' + g for g in GEAR_ITEMS))
        rest = [e for e in items if e.get('item') != 'mmmo:skill_book']
        at = min(at, len(rest))
        out = dict(out, items=rest[:at] + books + rest[at:])
    with open(path, 'w') as f:
        json.dump(out, f, indent=2)
        if nl:
            f.write('\n')


def main():
    lang = json.load(open(LANG, encoding='utf-8'))
    for sub in ('npcs', 'dialogues', 'quests'):
        os.makedirs(os.path.join(RPG, sub), exist_ok=True)
    def _dump(obj, path, **kw):
        # 手で直した時に付いた末尾の改行は残す(2026-12-08: 生成元のずれ)
        nl = os.path.exists(path) and open(path, 'rb').read().endswith(b'\n')
        with open(path, 'w') as f:
            json.dump(obj, f, indent=2, **kw)
            if nl:
                f.write('\n')
    for npc, (name, skin, x, y, z, yaw, role) in NPCS.items():
        lang['npc.mmmo.' + npc] = name
        # role = 全体地図の印(NpcDef.ROLES)
        _dump(dict(skin=skin, x=x, y=y, z=z, yaw=yaw, role=role), os.path.join(RPG, 'npcs', npc + '.json'))
    for q, (name, desc, level, req, objs, ratio, turn_in) in QUESTS.items():
        lang['quest.mmmo.' + q] = name
        lang['quest.mmmo.%s.desc' % q] = desc
        qd = dict(level=level, requires=req, objectives=objs, exp_ratio=_exp(q, ratio), turn_in=turn_in, chapter=MAIN_CHAPTER.get(q, -1))
        if q in QUEST_ITEMS:
            qd['items'] = QUEST_ITEMS[q]
        _dump(qd, os.path.join(RPG, 'quests', q + '.json'), ensure_ascii=False)
    os.makedirs(os.path.join(RPG, 'shops'), exist_ok=True)
    for shop, v in SHOPS.items():
        title, levels, sell, repair, books, enhance, goods = v[:7]
        extra = v[7] if len(v) > 7 else {}
        lang['shop.mmmo.' + shop] = title
        items = [dict(item='mmmo:' + it, level=lv) for lv in levels for it in extra.get('gear', GEAR_ITEMS)]
        # スキルブック(スキルの名前, 値段の目安のレベル)
        items += [dict(item='mmmo:skill_book', level=lv, skill=sk) for sk, lv in books]
        items += [dict(item='mmmo:' + it, level=lv) for it, lv in goods]
        # 転移の巻物(値段の目安のレベル。行き先は無く、一番近い都市へ飛ぶ: 依頼者の指示 2026-11-14)
        items += [dict(item='mmmo:travel_scroll', level=lv) for lv in extra.get('scrolls', [])]
        out = dict(items=items, sell=sell, repair=repair, enhance=enhance)
        if extra.get('identify'): out['identify'] = True
        path = os.path.join(RPG, 'shops', shop + '.json')
        if shop.endswith('_scroll') and os.path.exists(path):
            # 前に配ったパッシブの書は残す(続けて gen_passives が並べ直す。2026-12-08: 生成元のずれ)
            items += [i for i in json.load(open(path, encoding='utf-8'))['items'] if i.get('item') == 'mmmo:passive_book']
        _dump(out, path)
    for npc, (entries, nodes) in DIALOGUES.items():
        out_nodes = {}
        for nid, (text, acts, choices) in nodes.items():
            if isinstance(choices, str) and choices.startswith('MARKET:'):
                m = choices.split(':')[1]
                choices = market_choices(m, MARKET_GENERAL.get(m, 'elda_general'))
            tk = 'dialogue.mmmo.%s.%s' % (npc, nid)
            lang[tk] = text
            cs = []
            for i, (ct, when, cacts, nxt) in enumerate(choices):
                ck = '%s.c%d' % (tk, i)
                lang[ck] = ct
                c = {'text': ck}
                if when: c['when'] = when
                if cacts: c['do'] = cacts
                if nxt: c['next'] = nxt
                cs.append(c)
            n = {'text': tk}
            if acts: n['do'] = acts
            if cs: n['choices'] = cs
            out_nodes[nid] = n
        json.dump({'entries': [{'when': w, 'node': n} for w, n in entries], 'nodes': out_nodes},
                  open(os.path.join(RPG, 'dialogues', npc + '.json'), 'w'), indent=2, ensure_ascii=False)
    # リナの「上級職について」の頁(tools/gen_jobs.py)。ここで書き直すと消えるので、続けて足す
    import gen_jobs
    gen_jobs.dialogue(lang)
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('npcs', len(NPCS), 'quests', len(QUESTS), 'dialogues', len(DIALOGUES), 'shops', len(SHOPS))
    # パッシブの書(巻物屋に足す。tools/gen_passives.py)。ここで巻物屋を書き直すと消えるので、続けて足す
    import gen_passives
    gen_passives.main()
    import gen_town_general   # 巻物屋の品を町の雑貨へ(依頼者の指示 2026-11-17)
    gen_town_general.main()
    # ギルドの受付の「依頼の掲示板」(tools/gen_guild.py)。ここで会話を書き直すと消えるので、続けて足す(2026-11-15 の合流から抜けていた)
    import gen_guild
    gen_guild.main()


if __name__ == '__main__':
    main()
