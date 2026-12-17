"""補助のアクティブスキル(依頼者の指示 2026-11-17)。働きの中身は Java の skill/SupportSkills(effect = support、spell = 技の名前)。
スキルの JSON・文・雑貨屋のスキルブックをここから書く。売り場は gen_new_skills.SHOP_BOOKS にも足す(gen_story 系が店を書き直しても残る)。
依頼者が決めた数値: 痺れの咆哮(1.5 秒・ボス 0.5 秒・半径 6)、多重障壁(狙いに一番近い仲間・マナ大きめ)、魔力の歌(3 割を渡す・回復 +20%・10 秒)、
戦士の歌(10 秒・傷 +10%・クリティカル率 +5%・クリティカル倍率 +0.3)、安息の歌(体力の 3 割)。加速の歌は前の案(10 秒・移動と攻撃速度 +15%)。ほかは私の判断。
"""
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')
CAST = 'biped/skill/desaria_cast'


def S(motion, mana, cooldown, radius, color, duration=0):
    d = dict(motion=motion, effect='support', mana=mana, cooldown=cooldown, scale=1.0, radius=radius, angle=360, knockback=0, color=color)
    if duration:
        d['duration'] = duration
    return d


# 名前 → (表示名, 説明, 定義, 印, 雑貨屋, 本のレベル)
SKILLS = {
    'paralyze_roar': ('痺れの咆哮', '叫んで周り(半径 6)の敵を 1.5 秒 痺れさせて止める(ボスは 0.5 秒)。', S('biped/skill/knight_taunt', 20, 400, 6, 0xF2E14C), 'bolt', 'elda_general', 14),
    'multi_barrier': ('多重障壁', '狙いに一番近い仲間(居なければ自分)に障壁を 3 枚張る(20 秒)。1 枚が攻撃を 1 回止める。',
                      S('biped/skill/staff_cast', 40, 600, 0, 0x9FD8FF, duration=400), 'cross', 'calm_general', 24),
    'song_haste': ('加速の歌', '近く(8 ブロック)の仲間の移動と攻撃速度を 10 秒 +15%。', S(CAST, 25, 400, 8, 0x8FE8C0, duration=200), 'wave', 'elda_general', 15),
    'song_mana': ('魔力の歌', '自分のマナの 3 割を狙いに一番近い仲間へ渡す。10 秒、近くの仲間のマナ回復 +20%。', S(CAST, 10, 600, 8, 0x7AA8FF, duration=200), 'wave', 'calm_general', 25),
    'song_war': ('戦士の歌', '10 秒、近くの仲間の与える傷 +10%・クリティカル率 +5%・クリティカル倍率 +0.3。', S(CAST, 30, 600, 8, 0xE8A040, duration=200), 'star', 'glacie_general', 33),
    'song_rest': ('安息の歌', '狙いに一番近い仲間(居なければ自分)の体力を最大の 3 割戻す。', S(CAST, 30, 300, 0, 0x8FE0A0), 'cross', 'general', 8),
}
ICONS = {sid: (v[3], (70, 140, 110)) for sid, v in SKILLS.items()}   # 補助は緑の札
SHOP_BOOKS = {}
for _sid, _v in SKILLS.items():
    SHOP_BOOKS.setdefault(_v[4], []).append((_sid, _v[5]))


def dump(path, d):
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(d, f, indent=2, ensure_ascii=False)
        f.write('\n')


def main():
    lang = json.load(open(LANG, encoding='utf-8'))
    for sid, (name, desc, defn, *_rest) in SKILLS.items():
        d = dict(defn)
        d['spell'] = sid
        dump(os.path.join(RPG, 'skills', sid + '.json'), d)
        lang['skill.mmmo.' + sid] = name
        lang['skill.mmmo.%s.desc' % sid] = desc
    for shop, books in SHOP_BOOKS.items():
        f = os.path.join(RPG, 'shops', shop + '.json')
        d = json.load(open(f, encoding='utf-8'))
        # 今の店に有る書はその場所のまま(後から別の生成元が書を足しても並びが動かないように。2026-12-09: 生成元のずれ)。この店の物でなくなった書は消す
        mine = dict(books)
        d['items'] = [e for e in d['items'] if not (e.get('item') == 'mmmo:skill_book' and e.get('skill') in SKILLS and e.get('skill') not in mine)]
        for sid, level in books:
            old = next((e for e in d['items'] if e.get('item') == 'mmmo:skill_book' and e.get('skill') == sid), None)
            if old is not None:
                old['level'] = level
                continue
            at = max([i + 1 for i, e in enumerate(d['items']) if e.get('item') == 'mmmo:skill_book'] or [0])
            d['items'].insert(at, dict(item='mmmo:skill_book', level=level, skill=sid))
        dump(f, d)
    with open(LANG, 'w', encoding='utf-8') as f:
        f.write(json.dumps(lang, ensure_ascii=False, indent=2) + '\n')
    print('support skills', len(SKILLS))


if __name__ == '__main__':
    main()
