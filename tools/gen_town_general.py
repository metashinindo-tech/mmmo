"""町の雑貨(依頼者の指示 2026-11-17「転移の巻物とパッシブを雑貨に移動して」)。

巻物屋(<町>_scroll: 転移の巻物とパッシブの書。gen_story・gen_passives が書く)の品を、その町の雑貨へ移す。
  - 町の雑貨 = 地域の雑貨(general・elda_general など: スキルブックとカードパック)+ その町の巻物屋の品。名前は <地域の雑貨>__<町>
    (レシピ書は地域の雑貨と同じ物が並ぶ: craft/RecipeBooks が「__」の前を見る)
  - 商人の会話: 「転移の巻物を見る」を外し、「雑貨を見る」を町の雑貨へ
  - 大きな町(巻物屋が別の人): 近くの雑貨の人の店を町の雑貨へ。巻物屋の人の店も町の雑貨へ
gen_story(・gen_story_glacier・gen_story_noct)と gen_passives の後に走らせる(gen_passives の最後から呼ぶ)。

スキルブック(依頼者の指示 2026-11-17「町ごとに別々のスキル三つ」「パッシブとアクティブのスキルブックは同じもの」「露天商限定入れないでね」):
  町の雑貨のスキルブックは町ごとに 3 冊(重なりが多い地域は 2 冊)。地域の雑貨のアクティブの書(蘇生を除く)と、その地域の通常のパッシブの書を混ぜて、
  町に順に配る(なるべく重ならない・町ごとに組み合わせが違う)。露天商だけの書は入れない。蘇生は最初の町(general__town)だけ。
"""
import glob
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')
GENERALS = ('general', 'elda_general', 'calm_general', 'glacie_general', 'noct_general')
NEAR = 40   # 大きな町で、巻物屋の人から雑貨の人を探す距離


def load(p):
    return json.load(open(p, encoding='utf-8'))


def dump(p, d):
    with open(p, 'w', encoding='utf-8') as f:
        json.dump(d, f, ensure_ascii=False, indent=2)
        f.write('\n')


def shop_of(choice):
    for a in choice.get('do', []):
        if a.startswith('shop:'):
            return a[5:]
    return None


BOOKS_PER_TOWN = 3
# 重なりが多い地域(3 冊ずつだと 2 町に並ぶ書が OVERLAP_MAX を超える)は 1 町 2 冊(依頼者の指示 2026-11-17)
BOOKS_FEW = 2
OVERLAP_MAX = 6
FIRST_TOWN = 'general__town'
REVIVE = 'revive'
REGION_OF = {'general': 'riefe', 'elda_general': 'elda', 'calm_general': 'calm', 'glacie_general': 'glacie', 'noct_general': 'noct'}
SKILL_BOOK, PASSIVE_BOOK = 'mmmo:skill_book', 'mmmo:passive_book'
# 上級職だけが読める書(依頼者の決定 2026-11-25「双剣士のスキルブックで覆える」)。地域の町の雑貨の全部に並べる(上級職になれるレベル 30 の地域 = グラシエ。私の判断)
# 2026-11-27: 払い返しは双剣士の 3 つ目の固有スキルに戻したので書は外す
JOB_BOOKS = {'glacie_general': [dict(item=SKILL_BOOK, level=34, skill='dual_rise')]}


def passive_region(level):
    """gen_passives.towns と同じ地域の分け方。"""
    return 'riefe' if level <= 10 else 'elda' if level < 20 else 'calm' if level < 30 else 'glacie' if level < 40 else 'noct'


def town_level(town):
    items = load(os.path.join(RPG, 'shops', town + '_scroll.json'))['items']
    return max([i.get('level', 1) for i in items if i.get('item') != PASSIVE_BOOK] or [1])


def distribute_books(made, old=None):
    """old = 書き直す前の町の雑貨の表(sid → 品)。前に配った書の組は、まだ有る書ならそのまま残す(2026-12-08: 生成元のずれ。後から手で足した書も残る)。"""
    old = old or {}
    passives = {}
    for f in sorted(glob.glob(os.path.join(RPG, 'passives', '*.json'))):
        d = load(f)
        if d.get('tier') == 'normal':
            passives.setdefault(passive_region(d['level']), []).append(dict(item=PASSIVE_BOOK, level=d['level'], skill=os.path.basename(f)[:-5]))
    revive = None
    for general, region in REGION_OF.items():
        g = load(os.path.join(RPG, 'shops', general + '.json'))
        actives = [i for i in g['items'] if i['item'] == SKILL_BOOK and i.get('skill') != REVIVE]
        if general == 'general':
            revive = next((i for i in g['items'] if i['item'] == SKILL_BOOK and i.get('skill') == REVIVE), None)
        pas = sorted(passives.get(region, []), key=lambda i: (i['level'], i['skill']))
        actives = sorted(actives, key=lambda i: (i['level'], i['skill']))
        # アクティブとパッシブを交互に並べる(町ごとに両方が混ざる)
        pool = []
        for k in range(max(len(actives), len(pas))):
            if k < len(pas):
                pool.append(pas[k])
            if k < len(actives):
                pool.append(actives[k])
        towns = sorted([sid for sid in made if sid.startswith(general + '__')], key=lambda sid: (town_level(sid.split('__')[1]), sid))
        per = BOOKS_PER_TOWN if BOOKS_PER_TOWN * len(towns) - len(pool) <= OVERLAP_MAX else BOOKS_FEW
        per = max(per, -(-len(pool) // len(towns)))   # 書が町より多い地域は全部が どこかで売られるまで増やす
        used, at = set(), 0
        for k, sid in enumerate(towns):
            # 順に配る。前の町と同じ組になる時は 1 つずらす
            while True:
                books = [pool[(at + j) % len(pool)] for j in range(per)]
                key = frozenset(b['skill'] for b in books)
                if key not in used or len(used) >= len(pool):
                    break
                at += 1
            used.add(key)
            at += per
            valid = {b['skill'] for b in pool}
            prev = [i for i in old.get(sid, []) if i['item'] in (SKILL_BOOK, PASSIVE_BOOK) and i.get('skill') != REVIVE
                    and i not in JOB_BOOKS.get(general, []) and i.get('skill') in valid]
            if prev:
                books = prev
            town = sid.split('__')[1]
            scroll = [i for i in load(os.path.join(RPG, 'shops', town + '_scroll.json'))['items'] if i['item'] != PASSIVE_BOOK]
            d = load(os.path.join(RPG, 'shops', sid + '.json'))
            d['items'] = ([revive] if sid == FIRST_TOWN and revive else []) + books + JOB_BOOKS.get(general, []) + \
                [i for i in g['items'] if i['item'] != SKILL_BOOK] + scroll
            dump(os.path.join(RPG, 'shops', sid + '.json'), d)


def main():
    lang = load(LANG)
    dialogues = {os.path.basename(f)[:-5]: load(f) for f in glob.glob(os.path.join(RPG, 'dialogues', '*.json'))}
    npcs = {n: load(os.path.join(RPG, 'npcs', n + '.json')) for n in dialogues if os.path.exists(os.path.join(RPG, 'npcs', n + '.json'))}
    made = {}
    old = {os.path.basename(f)[:-5]: load(f)['items'] for f in glob.glob(os.path.join(RPG, 'shops', '*general__*.json'))}   # 書き直す前の町の雑貨

    def combined(general, town):
        sid = '%s__%s' % (general, town)
        if sid not in made:
            g = load(os.path.join(RPG, 'shops', general + '.json'))
            s = load(os.path.join(RPG, 'shops', town + '_scroll.json'))
            d = dict(g)
            d['items'] = list(g['items']) + list(s['items'])
            dump(os.path.join(RPG, 'shops', sid + '.json'), d)
            lang['shop.mmmo.' + sid] = lang.get('shop.mmmo.%s_scroll' % town, town).replace('巻物屋', '雑貨')
            made[sid] = True
        return sid

    def retarget(choice, sid):
        choice['do'] = ['shop:' + sid if a.startswith('shop:') else a for a in choice['do']]

    # もう町の雑貨へ向いている会話(2 回目): 品だけ作り直す(巻物屋の品が gen_passives で変わるため)
    for d in dialogues.values():
        for n in d['nodes'].values():
            for c in n.get('choices', []):
                s = shop_of(c) or ''
                if '__' in s:
                    combined(*s.split('__'))
    changed = set()
    alone = []   # 巻物屋だけの人(大きな町)
    for name, d in dialogues.items():
        for nid, n in d['nodes'].items():
            cs = n.get('choices', [])
            scroll = [c for c in cs if (shop_of(c) or '').endswith('_scroll')]
            gens = [c for c in cs if shop_of(c) in GENERALS]
            if not scroll:
                continue
            town = shop_of(scroll[0])[:-len('_scroll')]
            if gens:
                sid = combined(shop_of(gens[0]), town)
                retarget(gens[0], sid)
                n['choices'] = [c for c in cs if c not in scroll]
                changed.add(name)
            else:
                alone.append((name, nid, town))
    for name, nid, town in alone:
        me = npcs[name]
        best = None
        for other, d in dialogues.items():
            if other == name or other not in npcs:
                continue
            o = npcs[other]
            dist = ((o['x'] - me['x']) ** 2 + (o['z'] - me['z']) ** 2) ** 0.5
            if dist > NEAR:
                continue
            for onid, n in d['nodes'].items():
                for c in n.get('choices', []):
                    if shop_of(c) in GENERALS and (best is None or dist < best[0]):
                        best = (dist, other, c)
        if best is None:
            print('雑貨の人が近くに居ない:', name, town)
            continue
        sid = combined(shop_of(best[2]), town)
        retarget(best[2], sid)
        for c in dialogues[name]['nodes'][nid]['choices']:
            if (shop_of(c) or '').endswith('_scroll'):
                retarget(c, sid)
        changed |= {name, best[1]}
    for name in changed:
        dump(os.path.join(RPG, 'dialogues', name + '.json'), dialogues[name])
    distribute_books(made, old)
    dump(LANG, lang)
    print('town_general: 町の雑貨 %d・会話 %d' % (len(made), len(changed)))


if __name__ == '__main__':
    main()
