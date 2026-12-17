"""天巣の隠れ里スヴァルティンド(依頼者の指示 2026-11-22: ワイバーンの飛行でしか行けない隠れ里。グラシエ山脈の高い峰の上)の中身を書く。
地形と建物は Java の world/SkyVillage。ここは NPC・会話・店・依頼・文(ja_jp.json は足すだけ。ほかの行は触らない)。
  里長スヴァンヒルド(依頼 2 件)、店のトーラ(里だけの店 + 依頼 1 件)、竜乗りエイナル(ワイバーンの強化の品の店。依頼者の選択 2026-11-22)。
  里だけの店(依頼者の選択: 珍しいスキルブック・高山の料理と薬): 他で売っていないレアのパッシブの書 4・レアのスキルの書 2、
  グラシエの料理 3 と僧院のバター茶・狼煙番の干し肉、レベル 45 の薬 3。品の選び方は私の判断。
  依頼 3 件(依頼者の選択「3 件ほど」): 鍵狩りの見張り(討伐。タルンの南の平地)・高山の料理の材料(納品。ヴァルメの北の荒れ地で揃う)・里の便り(フロスヴェイルの受付マーレンと話す)。
使い方: python3 tools/gen_sky_village.py
"""
import collections
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')

X, Z, TOP_Y = 1650, -3170, 218   # Java の SkyVillage と同じ


def jdiv(a, b):
    """Java の整数の割り算(0 へ切り捨て)。"""
    q = abs(a) // abs(b)
    return q if (a >= 0) == (b > 0) else -q


def inside_door(x0, z0, x1, z1, door):
    """GlacierVillages.Hut.doorCell の 1 つ内側(SkyVillage.npcSpot と同じ)。"""
    mx, mz = jdiv(x0 + x1, 2), jdiv(z0 + z1, 2)
    c = {0: (mx, z0), 1: (x1, mz), 2: (mx, z1), 3: (x0, mz)}[door]
    o = {0: (c[0], c[1] - 1), 1: (c[0] + 1, c[1]), 2: (c[0], c[1] + 1), 3: (c[0] - 1, c[1])}[door]
    return 2 * c[0] - o[0], 2 * c[1] - o[1]


HUTS = {'sky_elder': (X - 15, Z - 13, X - 8, Z - 7, 1), 'sky_shop': (X + 7, Z - 13, X + 13, Z - 8, 3), 'sky_rider': (X + 6, Z + 6, X + 14, Z + 12, 0)}
YAW = {0: 180.0, 1: -90.0, 2: 0.0, 3: 90.0}   # 戸口の方を向く

NPCS = {
    'svanhild': ('里長スヴァンヒルド', 'sky_elder', 'quest'),
    'tora': ('里の店のトーラ', 'sky_shop', 'merchant'),
    'einar': ('竜乗りエイナル', 'sky_rider', 'merchant'),   # 強化の品の店(依頼者の選択 2026-11-22)
}

QUESTS = {
    'sky_keepers': dict(name='鍵狩りの見張り', giver='svanhild', level=38,
                        desc='タルンの南の平地で、里を探る鍵狩りの傭兵を 6 体倒そう。倒し終えたその場で完了。',
                        obj=[dict(type='kill', target='mmmo:key_hunter', count=6, x=1550, z=-3100, radius=55)], exp=0.04,
                        brief='よく来た。ここは翼のある者しか来られぬ里、スヴァルティンド。……だが近ごろ、峰の西の平地に鍵狩りの傭兵がうろついている。里の在りかを探っておるのだ。6 人ほど、追い払ってくれぬか。',
                        wait='タルンの南の平地は、峰からすぐ西だ。奴らは群れで動く。'),
    'sky_letter': dict(name='里の便り', giver='svanhild', level=38,
                       desc='フロスヴェイルのギルドの受付マーレンに、里の便りを届けよう。話したその場で完了。',
                       obj=[dict(type='talk', target='maren', count=1, x=1281, z=-3561, radius=3)], exp=0.03,
                       brief='里の者は、ふもとへ下りぬ決まりだ。だが寒冷の都フロスヴェイルのギルドには、古くから便りを届けている。翼のあるおぬしに、頼めるだろうか。',
                       wait='フロスヴェイルは峰から北西へ。ギルドの受付のマーレンに渡してくれ。'),
    'sky_herbs': dict(name='高山の料理の材料', giver='tora', level=38,
                      desc='雪割草を 5 つと岩羊の肉を 3 つ集めて、トーラに届けよう。揃ったその場で納めて完了。',
                      obj=[dict(type='deliver', target='mmmo:snow_herb', count=5, x=1400, z=-2900, radius=55),
                           dict(type='deliver', target='mmmo:mountain_meat', count=3, x=1400, z=-2900, radius=55)], exp=0.04,
                      brief='峰の上じゃ草も肉も採れなくてね。ふもとで雪割草を 5 つと、岩羊の肉を 3 つ集めてきてくれない?里の粥と煮込みの分なの。',
                      wait='どちらもヴァルメの北の荒れ地で揃うわ。雪割草は採集場で、岩羊の肉は雪豹を狩ると手に入るの。'),
}

SHOP = [dict(item='mmmo:passive_book', skill=s, level=40) for s in ('rare_05', 'rare_13', 'rare_15', 'rare_18')] \
    + [dict(item='mmmo:skill_book', skill=s, level=40) for s in ('clairvoyance', 'blaze_rush')] \
    + [dict(item='mmmo:' + i, level=lv) for i, lv in (('glacie_meal_meat', 40), ('glacie_meal_herb', 40), ('glacie_meal_treat', 40), ('serak_tea', 40), ('kaldra_jerky', 40))] \
    + [dict(item='mmmo:' + i, level=45) for i in ('heal_tonic', 'mana_tonic', 'cure_tonic')]

# 竜乗りの品(依頼者の選択 2026-11-22「強化の品」): スタミナと速さ。値段は馬の笛(Lv40)の半分(Wyverns.BOOST_PRICE)
RIDER_SHOP = [dict(item='mmmo:wyvern_stamina_feed', level=40), dict(item='mmmo:wyvern_speed_charm', level=40)]

LANG_ADD = collections.OrderedDict()
LANG_ADD['site.mmmo.svartind'] = '天巣の隠れ里スヴァルティンド'
LANG_ADD['shop.mmmo.sky_village'] = 'スヴァルティンドの店'
LANG_ADD['shop.mmmo.sky_rider'] = '竜乗りの品'
LANG_ADD['item.mmmo.wyvern_stamina_feed'] = '竜の滋養餌'
LANG_ADD['item.mmmo.wyvern_stamina_feed.desc'] = '使うと自分のワイバーンのスタミナの最大が %s%% 上がる(%s 回まで)'
LANG_ADD['item.mmmo.wyvern_speed_charm'] = '風切りの羽飾り'
LANG_ADD['item.mmmo.wyvern_speed_charm.desc'] = '使うと自分のワイバーンの飛ぶ速さが %s%% 上がる(%s 回まで)'
LANG_ADD['mmmo.wyvern.boost_stamina'] = 'ワイバーンのスタミナが上がった(%s / %s 回)'
LANG_ADD['mmmo.wyvern.boost_speed'] = 'ワイバーンの飛ぶ速さが上がった(%s / %s 回)'
LANG_ADD['mmmo.wyvern.boost_max'] = 'これ以上は上がらない'
LANG_ADD['mmmo.raid.wyvern_whistle'] = '飛竜の角笛を手に入れた。吹くと騎乗用のワイバーンが来る'


def dump(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)
        f.write('\n')


def main():
    for nid, (title, hut, role) in NPCS.items():
        x0, z0, x1, z1, door = HUTS[hut]
        x, z = inside_door(x0, z0, x1, z1, door)
        dump(os.path.join(RPG, 'npcs', nid + '.json'), {'skin': nid, 'x': x, 'y': TOP_Y + 1, 'z': z, 'yaw': YAW[door], 'role': role})
        LANG_ADD['npc.mmmo.' + nid] = title
    for qid, q in QUESTS.items():
        dump(os.path.join(RPG, 'quests', qid + '.json'), {'level': q['level'], 'requires': ['glacie_call'], 'objectives': q['obj'], 'exp_ratio': q['exp'],
                                                          'turn_in': q['giver'], 'chapter': -1})
        LANG_ADD['quest.mmmo.' + qid] = q['name']
        LANG_ADD['quest.mmmo.' + qid + '.desc'] = q['desc']
    dump(os.path.join(RPG, 'shops', 'sky_village.json'), {'items': SHOP, 'sell': False, 'repair': False, 'enhance': False})
    dump(os.path.join(RPG, 'shops', 'sky_rider.json'), {'items': RIDER_SHOP, 'sell': False, 'repair': False, 'enhance': False})
    # 会話
    idle = {
        'svanhild': ('翼の音が聞こえたら、たいていは里の者か、迷い込んだ竜だ。……おぬしのように人を乗せた竜は、久しぶりに見た。', []),
        'tora': ('いらっしゃい。峰の上の店だから、ふもとじゃ見かけない書や料理があるわよ。', [('店を見る', 'shop:sky_village')]),
        'einar': ('竜は乗り手を選ぶ。おぬしの竜は、いい目をしている。……もっと遠く、もっと速く飛ばせたいなら、里の餌と羽飾りを分けてやろう。', [('品を見る', 'shop:sky_rider')]),
    }
    for nid in NPCS:
        entries, nodes = [], {}
        mine = [qid for qid, q in QUESTS.items() if q['giver'] == nid]
        for qid in mine:
            entries.append({'when': ['quest_active:' + qid], 'node': qid + '_wait'})
        for qid in mine:
            entries.append({'when': ['quest_can:' + qid], 'node': qid + '_brief'})
        entries.append({'when': [], 'node': 'idle'})
        for qid in mine:
            q = QUESTS[qid]
            nodes[qid + '_wait'] = {'text': 'dialogue.mmmo.%s.%s_wait' % (nid, qid)}
            nodes[qid + '_brief'] = {'text': 'dialogue.mmmo.%s.%s_brief' % (nid, qid), 'choices': [
                {'text': 'dialogue.mmmo.%s.%s_brief.c0' % (nid, qid), 'do': ['accept:' + qid]}, {'text': 'dialogue.mmmo.%s.%s_brief.c1' % (nid, qid)}]}
            LANG_ADD['dialogue.mmmo.%s.%s_wait' % (nid, qid)] = q['wait']
            LANG_ADD['dialogue.mmmo.%s.%s_brief' % (nid, qid)] = q['brief']
            LANG_ADD['dialogue.mmmo.%s.%s_brief.c0' % (nid, qid)] = '引き受ける'
            LANG_ADD['dialogue.mmmo.%s.%s_brief.c1' % (nid, qid)] = '今はやめておく'
        text, choices = idle[nid]
        node = {'text': 'dialogue.mmmo.%s.idle' % nid}
        LANG_ADD['dialogue.mmmo.%s.idle' % nid] = text
        if choices:
            node['choices'] = []
            for i, (label, do) in enumerate(choices):
                node['choices'].append({'text': 'dialogue.mmmo.%s.idle.c%d' % (nid, i), 'do': [do]})
                LANG_ADD['dialogue.mmmo.%s.idle.c%d' % (nid, i)] = label
            node['choices'].append({'text': 'dialogue.mmmo.%s.idle.c%d' % (nid, len(choices))})
            LANG_ADD['dialogue.mmmo.%s.idle.c%d' % (nid, len(choices))] = 'またね'
        nodes['idle'] = node
        dump(os.path.join(RPG, 'dialogues', nid + '.json'), {'entries': entries, 'nodes': nodes})
    # 文: 足すだけ(同じ鍵があれば値を替える)。並びと書き方は今のまま
    raw = open(LANG, encoding='utf-8').read()
    lang = json.loads(raw, object_pairs_hook=collections.OrderedDict)
    for k, v in LANG_ADD.items():
        lang[k] = v
    out = json.dumps(lang, ensure_ascii=False, indent=2)
    if raw.endswith('\n'):
        out += '\n'
    open(LANG, 'w', encoding='utf-8').write(out)
    print('sky village: npcs', len(NPCS), 'quests', len(QUESTS), 'shop items', len(SHOP), 'lang', len(LANG_ADD))


if __name__ == '__main__':
    main()
