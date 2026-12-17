#!/usr/bin/env python3
"""露天商(依頼者の決定 2026-11-14)の定義を 1 か所から書く。何度書いても同じ形。

書く物:
  data/mmmo/rpg/peddlers/<地域>.json   店を出す場所の候補・1 回に並べる数・品の候補(重み)
  lang/ja_jp.json                       店と露天商の名前

品: スキルブック(店に無い共通のスキル)・カードパック・強化石・珍しい素材(他の地域の触媒)・装飾品。全て一点もの。
場所は狩場と町の間の、道から外れすぎない所(私の判断)。中身は序章とエルダだけ。重みと数は私の判断の初期値。
"""
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RES = os.path.join(ROOT, 'src/main/resources')
RPG = os.path.join(RES, 'data/mmmo/rpg')
LANG = os.path.join(RES, 'assets/mmmo/lang/ja_jp.json')

BOOKS = ['sword_lunge', 'sword_rising', 'sword_wave', 'sword_whirl']


def item(name, level, weight=1, **kw):
    g = dict(item='mmmo:' + name, level=level)
    g.update(kw)
    return dict(goods=g, weight=weight)


def book(skill, level, weight=2):
    return item('skill_book', level, weight, skill=skill)


def region(book_lv, pack_lv, gear_lvs, materials):
    out = [book(s, book_lv) for s in BOOKS]
    out += [item('card_pack', pack_lv, 3)]   # 強化石は売らない(強化を無くした: 2026-11-21)
    out += [item(m, lv, 2) for m, lv in materials]
    out += [item(g, lv, 1) for lv in gear_lvs for g in ('ring', 'necklace', 'bracelet')]
    return out


PEDDLERS = {
    'riefe': dict(name='旅の露天商(リーフェ)', count=6,
                  spots=[(-150, 180), (150, 100), (-320, -120), (320, -220), (40, -170), (-80, 520)],
                  items=region(8, 6, [8, 10], [('wisp_ember', 13), ('glow_moss', 12), ('spirit_seed', 15), ('gale_core', 15)])),
    'elda': dict(name='旅の露天商(エルダ)', count=6,
                 spots=[(-1150, -1100), (-1000, -1250), (-1550, -1200), (-1400, -1600), (-1480, -1950), (-1080, -2100), (-1850, -1350)],
                 items=region(16, 16, [16, 18, 20], [('wish_shard', 18), ('gale_core', 18), ('spirit_seed', 18), ('slime_gel', 5)])),
}


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')


def main():
    with open(LANG, encoding='utf-8') as f:
        lang = json.load(f)
    lang['entity.mmmo.peddler'] = '旅の露天商'
    for r, d in PEDDLERS.items():
        path = os.path.join(RPG, 'peddlers', r + '.json')
        items = list(d['items'])
        # ほかの生成元が後から足した品(レアのパッシブの書: gen_passives、レアスキルの書: gen_rare_skills)は、今の並びのまま後ろに残す(2026-12-09: 生成元のずれ)
        if os.path.exists(path):
            with open(path, encoding='utf-8') as f:
                items += [e for e in json.load(f)['items'] if e not in items]
        write(path, dict(spots=[dict(x=x, z=z) for x, z in d['spots']], count=d['count'], items=items))
        lang['shop.mmmo.peddler_' + r] = d['name']
    write(LANG, lang)
    print('peddlers: %d' % len(PEDDLERS))


if __name__ == '__main__':
    main()
