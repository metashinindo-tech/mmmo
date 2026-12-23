"""終章 灰都アシュヴェルの依頼と会話(P4、2026-11-30)。文と JSON を書く(gen_story.py・gen_story_noct.py は変えない)。

依頼者の決定 2026-11-30: 灰都へは渡し守の舟で渡る(灰呑みを避けるミニゲーム。world/AshFerry)・黒幕の灰色の外套の商人は王の最後の臣下・
玉座の封印は今の条件(各地域のボス 5 体)のまま・依頼人は湖の外の渡し場。筋の細かい所は私の判断(docs/notes/p4-ashvel.md)。
- メイン 8(Lv50〜60。8 件目は Lv70 の灰に沈む王)。NPC 3: 老渡し守トモリ(外の渡し場)・記録守ウタ(本島の浜。王都の書記の亡霊)・侍従長オルヴェン(玉座の東の口)。
- 1 件目の依頼人はノクティアの葬送長ヒノエ(第 4 章の最後の報告の続き)。ヒノエの会話は gen_story_noct.py が書くので、ここで後から足す
  (gen_story_noct.py を流した後に、これを流す)。
使い方: python3 tools/gen_story_ashvel.py
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_story as G

RPG, LANG = G.RPG, G.LANG

# 場所(依頼の目的地の中心と半径)。渡し場と浜は world/AshFerryLayout(線 z = −1585、外の岸 x = 748、本島の岸 x = 371)
ZN = {'reed_flats': (1300, -1650, 60), 'boat_graves': (1100, -2400, 60), 'ash_ferry': (762, -1585, 14), 'sky_isles': (-40, -2090, 70),
      'archive': (200, -1675, 34), 'crater': (-40, -1845, 64), 'throne': (-60, -1405, 40)}


def kill(mob, n, zone):
    x, z, r = ZN[zone]
    return dict(type='kill', target='mmmo:' + mob, count=n, x=x, z=z, radius=r)


def deliver(item, n, zone):
    x, z, r = ZN[zone]
    return dict(type='deliver', target='mmmo:' + item, count=n, x=x, z=z, radius=r)


def reach(name, zone):
    x, z, r = ZN[zone]
    return dict(type='reach', target=name, count=1, x=x, z=z, radius=r)


def ferry():
    x, z, r = ZN['ash_ferry']
    return dict(type='ferry', target='ash_lake', count=1, x=x, z=z, radius=r)


# NPC: 名前 → (表示名, 絵, x, y, z, 向き, 役目)。立つ所は AshFerryLayout.ferrymanSpot / keeperSpot と、玉座の窪地の東の口の外
NPCS = {
    'tomori': ('老渡し守トモリ', 'tomori', 753, 64, -1589, 90.0, 'quest'),
    'uta': ('記録守ウタ', 'uta', 357, 64, -1591, -90.0, 'quest'),
    'olven': ('侍従長オルヴェン', 'olven', -35, 69, -1405, 90.0, 'quest'),
}


def talk(npc):
    _, _, x, _, z, _, _ = NPCS[npc]
    return dict(type='talk', target=npc, count=1, x=x, z=z, radius=3)


MAIN = ['ash_ferry_call', 'maw_lantern', 'cross_ash_lake', 'sky_isles_pages', 'burned_archive', 'crater_key', 'throne_gate', 'ash_king_requiem']
# 依頼: 名前 → (表示名, 説明, 目安のレベル, 先の依頼, 目標, 経験値の割合, 報告先, 依頼人, 頼む文, 待つ文, 報告の文, お礼の文)
# 経験値の割合は他の章の 2〜3 倍(依頼者の決定 2026-12-01「依頼とボスの経験値を厚く」。灰都は狩場が無いので、Lv50 → 60 の約 4.5 割を依頼で賄う。主は mob/AshvelBossExp)
STORY = {
    'ash_ferry_call': ('灰湖の渡し', 'ノクティアから西へ、灰の湖の東の岸の古い渡し場「灰湖の渡し」へ行き、老渡し守トモリに会おう。\n湖の水には入らないこと。灰呑みが、水に入った者を必ず呑む。', 50, ['dead_city_toll'],
                       [reach('ash_ferry', 'ash_ferry'), talk('tomori')], 2.2, 'tomori', 'hinoe',
                       '灰色の外套の商人は、鍵の記録を持って灰の湖を渡ったそうです。……あの湖を渡れる舟は、ひとつしかありません。東の岸の古い渡し場に、サダの師匠、老渡し守のトモリがいます。昔、灰都へ死者を送っていた人です。会ってください。',
                       '渡し場は都の西、灰の湖の東の岸です。湖の水には、決して足を入れないで。',
                       '……ヒノエの使いか。灰の湖を渡りたい、と。若いの、あの水の下に何がおるか知っとるか。',
                       '灰呑み。焼け落ちた町を背負った、湖の主じゃ。水に入った者は、必ず呑まれる。……だが、あれにも嫌いなものがある。'),
    'maw_lantern': ('灰呑みの嫌う灯', '葦原の灯り鷺から灯籠の硝子を 4 つ、舟の墓場の朽ちた舟の亡霊から朽ちた舟の木片を 4 つ集めて、渡し場のトモリに渡そう。\n灯と舟を直せば、灰の湖を渡れる。', 50, ['ash_ferry_call'],
                    [deliver('lantern_glass', 4, 'reed_flats'), deliver('boat_splinter', 4, 'boat_graves')], 2.2, 'tomori', 'tomori',
                    '灰呑みは、送り火を嫌う。死者を送る灯は、あれの喉の奥の火を思い出させるんじゃろう。……わしの灯籠は割れ、舟も朽ちた。葦原の灯り鷺の硝子を 4 つ、舟の墓場の亡霊が抱えとる木片を 4 つ。持って来てくれ。',
                    '硝子は葦原の灯り鷺、木片は舟の墓場の亡霊じゃ。どちらも 4 つ。',
                    'これで灯が点る。舟も、もう一度だけ水に浮く。',
                    '灯の油は長くはもたん。掲げ続ければ、すぐに尽きる。……使い所を間違えるな。'),
    'cross_ash_lake': ('灰の湖を渡る', '渡し場のトモリの舟で灰の湖を渡り、本島の浜にいる記録守ウタに会おう。\nA / D で舵。水が輪のように泡立ったら、そこへ舟を寄せるな。後ろから来たら、右クリック長押しで灯を掲げて退けよう。', 52, ['maw_lantern'],
                       [ferry(), talk('uta')], 2.6, 'uta', 'tomori',
                       '灯は出来た。わしの舟で渡す。……だが、灯があっても、あれは来る。水が輪のように泡立ったら、そこへ舟を寄せるな。下から来る。後ろから来たら、灯を掲げろ。向こうの浜には、まだ一人、書記が残っとるはずじゃ。生きてはおらんがな。',
                       '舟はいつでも出せる。乗るか。呑まれかけたら、わしが綱を引いて戻してやる。',
                       '……生きた人。舟で、灰呑みを越えて……?トモリの灯ですね。わたしは記録守のウタ。王都ヴェルの書記でした。燃えたのは、もうずっと昔のこと。',
                       '灰色の外套の人も、ここを通りました。北の浮き島へ。あの人は、わたしが書いた頁を探しています。'),
    'sky_isles_pages': ('浮き島の回廊', '本島の北の浜から浮き島の連なりへ入り、頂の空の番人を倒して、浜の記録守ウタに伝えよう。\n入るには回廊の鍵が要る。入口の浜で番をする骨たちを倒すと手に入る。浮き島は崩れる足場と灰の風が行く手を阻む。', 54, ['cross_ash_lake'],
                        [kill('sky_warden', 1, 'sky_isles'), talk('uta')], 2.6, 'uta', 'uta',
                        '北の灰の海の上の浮き島は、王の書庫へ頁を運んだ回廊です。頂の番人が、頁の書記たちを縛っています。番人を鎮めて、頁を風に返してください。……あの人が探しているものが、分かるはずです。',
                        '浮き島へは、本島の北の浜から渡れます。入口では骨たちが番をしていて、回廊の鍵を持っています。倒して鍵を。それから、頂の番人を。',
                        '番人が鎮まった……。書記たちの頁が、風に乗って戻ってきました。……読めます。三本の鍵のこと。そして、鍵を作らせた人の名。',
                        '鍵を作らせたのは、王の侍従長オルヴェン。……王を封じたのも、あの人でした。封じたのに、今は解こうとしている。'),
    'burned_archive': ('焼けた記録庫', '本島の東の焼けた記録庫で、夜に現れる灰の不死鳥を倒し、浜の記録守ウタに伝えよう。\n不死鳥は灰の山になっても、まわりの燃えさしの頁を全部壊さないと蘇る。', 56, ['sky_isles_pages'],
                       [kill('ash_phoenix', 1, 'archive'), talk('uta')], 2.6, 'uta', 'uta',
                       '島の東の焼けた記録庫には、王都の最後の記録が残っています。灰の不死鳥が、燃え残りの頁を抱いて守っている。頁は燃えても、何度でも蘇る。……夜に行って、燃えさしの頁を、ぜんぶ壊してください。',
                       '記録庫は浜から西、島の東の端です。不死鳥は夜に現れます。',
                       '最後の記録……読みます。「侍従長オルヴェン、鍵を三つに分け、ひとつを北の砦へ、ひとつを死者の都の渡し賃に、ひとつを火の山の竜に呑ませる」。',
                       '北の砦の鍵は、裏切った鍵守りの手で、あの人へ。死者の都の鍵も、あの人が持ち去った。残るは、火の山。……火口の竜が、最後の鍵を抱いています。'),
    'crater_key': ('火口の鍵', '島の真ん中の火の山へ登り、火口の竜を倒して、浜の記録守ウタに伝えよう。\n竜は火口の真ん中の足場で眠っている。業火は竜の懐の中だけが安全。', 58, ['burned_archive'],
                   [kill('crater_dragon', 1, 'crater'), talk('uta')], 2.8, 'uta', 'uta',
                   '火の山の火口で、竜が最後の鍵を呑んだまま眠っています。オルヴェンより先に、鍵を。……山腹の石段を上れば、火口へ出られます。',
                   '火の山は島の真ん中です。山腹の石段から火口へ。',
                   '……鍵は、無かった?竜の喉に、こじ開けた跡が……。遅かったのですね。',
                   '三本の鍵が揃いました。あの人は、玉座へ向かいます。島の南の、沈んだ玉座へ。……どうか、止めて。'),
    'throne_gate': ('沈んだ玉座', '島の南の沈んだ玉座へ行き、侍従長オルヴェンと話そう。', 60, ['crater_key'],
                    [reach('throne_pit', 'throne'), talk('olven')], 2.8, 'olven', 'uta',
                    '南の沈んだ玉座へ。王を目覚めさせても、王都は戻らない。……あの人に、それを伝えてください。わたしの声は、もう届かないから。',
                    '玉座は島の南です。窪地の東の口に、あの人がいます。',
                    '……来たか、渡し守の灯を持つ者。私はオルヴェン。王の最後の侍従だ。灰色の外套で大陸を巡り、硬貨と鍵を集めたのも、この私だ。',
                    '鍵は三本とも差した。だが玉座は開かぬ。王は民の願いを各地の主に預け、主たちが今も封を守っている。各地の主を鎮めた者だけが、王の前に立てる。……私には、それが出来なかった。'),
    'ash_king_requiem': ('灰に沈む王', '各地の主の証を携えて、夜の沈んだ玉座で灰に沈む王を倒し、侍従長オルヴェンに伝えよう。\n玉座は、各地域のボス(星降りの大角羊・仮面の大梟・願いの大器の巨像・氷晶の飛竜・恨みの鯨)を全部倒した人にだけ応える。', 70, ['throne_gate'],
                         [kill('sunken_ash_king', 1, 'throne'), talk('olven')], 3.4, 'olven', 'olven',
                         '王は、旱魃を終わらせたいと願っただけだった。その願いが、都を灰にした。……私は、もう一度、王に都を見せたかった。だが目覚めた王は、願いを喰らう炉だ。頼む。王を、眠らせてくれ。',
                         '玉座は夜に応える。各地の主の証を携えて来い。',
                         '……王の炉が、消えた。灰が、白い。長かった。本当に、長かった。',
                         '私の願いも、灰に返そう。鍵は、もう要らぬ。……ありがとう、灯を持つ者。王都ヴェルは、静かに眠る。'),
}
# 待機の会話
IDLE = {
    'tomori': '灰の湖は、今日も静かじゃ。……静かな時ほど、あれは近い。',
    'uta': 'ここは、王都の渡し場でした。毎朝、灯籠の舟が岸に着いて……。今は、灰が降るだけ。',
    'olven': '……王都ヴェル。あの頃は、灯の消えない都だった。',
}
# 待機の選択肢(舟に乗る)
IDLE_CHOICES = {'tomori': [('舟に乗る', ['quest_done:maw_lantern'], ['ashferry:ride'], None), ('またね', [], [], None)]}
# 待つ文に足す選択肢(舟に乗る)
WAIT_CHOICES = {'cross_ash_lake': [('舟に乗る', [], ['ashferry:ride'], None), ('またにする', [], [], None)]}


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
        json.dump(dict(level=level, requires=req, objectives=objs, exp_ratio=round(ratio * 0.21, 3), turn_in=turn_in, chapter=5),
                  open(os.path.join(RPG, 'quests', q + '.json'), 'w'), indent=2, ensure_ascii=False)
    givers = {}
    for q, v in STORY.items():
        givers.setdefault(v[7], []).append(q)
    for npc in NPCS:
        entries, nodes = [], {}
        # 1 報告
        for q, v in STORY.items():
            if v[6] != npc:
                continue
            nxt = next((q2 for q2, v2 in STORY.items() if q in v2[3] and v2[7] == npc), None)
            entries.append((['quest_ready:' + q], q + '_done'))
            nodes[q + '_done'] = (v[10], [], [('報告する', [], ['complete:' + q], q + '_thanks')])
            nodes[q + '_thanks'] = (v[11] or 'ありがとう。', [], [('話を聞く', [], [], nxt + '_brief')] if nxt else [])
        # 2 紹介
        for q in givers.get(npc, []):
            entries.append((['quest_can:' + q], q + '_brief'))
            nodes[q + '_brief'] = (STORY[q][8], [], [('引き受ける', [], ['accept:' + q], q + '_wait' if q in WAIT_CHOICES else None), ('今はやめておく', [], [], None)])
        # 3 待ち
        for q in givers.get(npc, []):
            entries.append((['quest_active:' + q], q + '_wait'))
            nodes[q + '_wait'] = (STORY[q][9], [], WAIT_CHOICES.get(q, [('わかった', [], [], None)]))
        nodes['idle'] = (IDLE[npc], [], IDLE_CHOICES.get(npc, []))
        entries.append(([], 'idle'))
        write_dialogue(lang, npc, entries, nodes)
    patch_hinoe(lang)
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('ashvel npcs', len(NPCS), 'quests', len(STORY))


def write_dialogue(lang, npc, entries, nodes):
    out_nodes = {}
    for nid, (text, acts, choices) in nodes.items():
        tk = 'dialogue.mmmo.%s.%s' % (npc, nid)
        lang[tk] = text
        out_nodes[nid] = node(lang, tk, acts, choices)
    json.dump({'entries': [{'when': w, 'node': n} for w, n in entries], 'nodes': out_nodes},
              open(os.path.join(RPG, 'dialogues', npc + '.json'), 'w'), indent=2, ensure_ascii=False)


def node(lang, tk, acts, choices):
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
    return n


def patch_hinoe(lang):
    """ヒノエ(第 4 章の最後の報告先)に、終章の 1 件目の紹介と待ちを足し、死者の都の報告のお礼から紹介へ続ける。"""
    path = os.path.join(RPG, 'dialogues', 'hinoe.json')
    d = json.load(open(path, encoding='utf-8'))
    q = 'ash_ferry_call'
    v = STORY[q]
    brief, wait = q + '_brief', q + '_wait'
    d['entries'] = [e for e in d['entries'] if e['node'] not in (brief, wait)]
    # 紹介と待ちは、メインの報告の後・待機の会話の前(gen_story_noct.py の並びと同じ: 報告 → 紹介 → 待ち)
    first_wait = next((i for i, e in enumerate(d['entries']) if e['node'].endswith('_wait') or e['node'] == 'idle'), len(d['entries']))
    d['entries'][first_wait:first_wait] = [{'when': ['quest_can:' + q], 'node': brief}, {'when': ['quest_active:' + q], 'node': wait}]
    tk = 'dialogue.mmmo.hinoe.'
    lang[tk + brief] = v[8]
    d['nodes'][brief] = node(lang, tk + brief, [], [('引き受ける', [], ['accept:' + q], None), ('今はやめておく', [], [], None)])
    lang[tk + wait] = v[9]
    d['nodes'][wait] = node(lang, tk + wait, [], [('わかった', [], [], None)])
    thanks = d['nodes']['dead_city_toll_thanks']
    lang[tk + 'dead_city_toll_thanks.c0'] = '話を聞く'
    thanks['choices'] = [{'text': tk + 'dead_city_toll_thanks.c0', 'next': brief}]
    json.dump(d, open(path, 'w'), indent=2, ensure_ascii=False)


if __name__ == '__main__':
    build()
