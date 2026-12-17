#!/usr/bin/env python3
"""NPC との親交の好み(依頼者の決定 2026-11-14: 名前のある全員)を 1 か所から書く。何度書いても同じ形。

書く物:
  data/mmmo/rpg/affinity/<NPC>.json   大好き・好き・苦手な品と、段が上がった時のお返し
  lang/ja_jp.json                      親交の文

好みは役目(NPC の role)から好きな品の群を決め、名前から大好きな品 1 つと苦手な群 1 つを選ぶ(同じ役目でも人ごとに違う)。
個別に決めたい人は OVERRIDE に書く。数は私の判断の初期値。
"""
import hashlib
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RES = os.path.join(ROOT, 'src/main/resources')
RPG = os.path.join(RES, 'data/mmmo/rpg')
LANG = os.path.join(RES, 'assets/mmmo/lang/ja_jp.json')

GROUPS = {
    'meal': ['grilled_meat', 'grilled_fish', 'mushroom_soup', 'herb_porridge'],
    'treat': ['herb_tea', 'mushroom_cookie'],
    'potion': ['heal_tonic', 'mana_tonic', 'cure_tonic'],
    'ore': ['iron_ore', 'sylvan_ore'],
    'gem': ['quartz_gem', 'moss_crystal'],
    'herb': ['meadow_herb', 'forest_herb', 'sun_petal'],
    'wood': ['oak_timber', 'elder_timber'],
    'beast': ['wolf_fang', 'moss_pelt', 'deer_antler'],
    'slimy': ['slime_gel', 'spore_sac', 'spider_silk'],
}
# 役目 → 好きな群、お返し(段 1〜4)
ROLE = {
    'guild': (['meal', 'treat'], [('heal_tonic', 2), ('enhance_stone', 1), ('card_pack', 1), ('card_pack', 2)]),
    'merchant': (['treat', 'gem'], [('heal_tonic', 2), ('mana_tonic', 2), ('enhance_stone', 2), ('card_pack', 1)]),
    'smith': (['ore', 'wood'], [('enhance_stone', 1), ('enhance_stone', 2), ('enhance_stone', 3), ('card_pack', 1)]),
    'bank': (['gem', 'treat'], [('heal_tonic', 1), ('enhance_stone', 1), ('card_pack', 1), ('card_pack', 2)]),
    'identifier': (['gem', 'herb'], [('mana_tonic', 2), ('enhance_stone', 1), ('card_pack', 1), ('card_pack', 2)]),
    'inn': (['meal', 'treat'], [('heal_tonic', 2), ('mana_tonic', 2), ('enhance_stone', 1), ('card_pack', 1)]),   # 宿屋の主人(2026-11-15)
    'market': (['gem', 'treat'], [('heal_tonic', 2), ('mana_tonic', 1), ('enhance_stone', 1), ('card_pack', 1)]),   # 交易場の係(2026-11-20)
    'casino': (['gem', 'treat'], [('heal_tonic', 2), ('mana_tonic', 2), ('card_pack', 1), ('card_pack', 2)]),   # カジノの係(2026-11-21)
    'quest': (['meal', 'beast'], [('heal_tonic', 2), ('enhance_stone', 1), ('card_pack', 1), ('enhance_stone', 3)]),
    '': (['meal', 'herb'], [('heal_tonic', 1), ('mana_tonic', 1), ('enhance_stone', 1), ('card_pack', 1)]),
}
# ヤスミンは役目が変わった後も前の好み(商人の時の物)のまま(今のデータに揃えた。2026-12-09: 生成元のずれ)
OVERRIDE = {
    'yasmin': dict(loved=['mmmo:moss_crystal'], liked=['mmmo:herb_tea', 'mmmo:mushroom_cookie', 'mmmo:quartz_gem'],
                   disliked=['mmmo:heal_tonic', 'mmmo:mana_tonic', 'mmmo:cure_tonic'],
                   returns=[{'item': 'mmmo:heal_tonic', 'count': 2}, {'item': 'mmmo:mana_tonic', 'count': 2}, {'item': 'mmmo:enhance_stone', 'count': 2}, {'item': 'mmmo:card_pack', 'count': 1}]),
}


def pick(name, seq, salt):
    h = int(hashlib.md5((name + salt).encode()).hexdigest(), 16)
    return seq[h % len(seq)]


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')


TEXT = {
    'mmmo.affinity.stage.0': '他人', 'mmmo.affinity.stage.1': '顔見知り', 'mmmo.affinity.stage.2': '友人',
    'mmmo.affinity.stage.3': '親友', 'mmmo.affinity.stage.4': '心の友',
    'mmmo.affinity.bar': '%s との仲: %s(%s)',
    'mmmo.affinity.stage_up': '%s との仲が「%s」になった',
    'mmmo.affinity.return': '%s からお返しをもらった: %s ×%s',
    'mmmo.affinity.gift_already': '%s には今日はもう贈った',
    'mmmo.affinity.gift.loved': '%s は %s をとても喜んだ!',
    'mmmo.affinity.gift.liked': '%s は %s を喜んだ',
    'mmmo.affinity.gift.neutral': '%s は %s を受け取った',
    'mmmo.affinity.gift.disliked': '%s は %s に困った顔をした',
    'mmmo.affinity.favor_offer': '%s から頼まれ事: %s(終えたら話しかける)',
    'mmmo.affinity.favor_ready': '%s の頼まれ事を終えた。話しかけよう',
    'mmmo.affinity.favor_done': '%s の頼まれ事を終えた: 経験値 %s・%s ヴェル',
}


def main():
    with open(LANG, encoding='utf-8') as f:
        lang = json.load(f)
    lang.update(TEXT)
    n = 0
    for fn in sorted(os.listdir(os.path.join(RPG, 'npcs'))):
        npc = fn[:-5]
        with open(os.path.join(RPG, 'npcs', fn), encoding='utf-8') as f:
            role = json.load(f).get('role', '')
        likes, returns = ROLE.get(role, ROLE[''])
        others = [g for g in GROUPS if g not in likes]
        hate = pick(npc, others, 'hate')
        liked = [i for g in likes for i in GROUPS[g]]
        loved = pick(npc, [i for g in others if g != hate for i in GROUPS[g]] + liked, 'love')
        liked = [i for i in liked if i != loved]
        d = dict(loved=['mmmo:' + loved], liked=['mmmo:' + i for i in liked], disliked=['mmmo:' + i for i in GROUPS[hate]],
                 returns=[dict(item='mmmo:' + i, count=c) for i, c in returns])
        d.update(OVERRIDE.get(npc, {}))
        write(os.path.join(RPG, 'affinity', npc + '.json'), d)
        n += 1
    write(LANG, lang)
    print('affinity: %d npcs' % n)


if __name__ == '__main__':
    main()
