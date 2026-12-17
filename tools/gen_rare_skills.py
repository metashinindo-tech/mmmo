"""レアのアクティブスキル(依頼者の指示 2026-11-17)。働きの中身は Java の skill/RareSkills(effect = rare、spell = 技の名前)。
スキルの JSON・文・露天商の品(スキルブック)をここから書く。印は gen_items.py の SKILLS が ICONS を読む。
依頼者が決めた数値: 超加速(15 秒・移動 +50%・攻撃速度 +20%・酸素 3 倍で減り溺れの傷・待ち 60 秒)、狂気(5 倍・体力 1。2026-11-24 に 15 倍)、爆炎(体力の 2 割)、神託(15 秒)。
ほかの数値(マナ・クールタイム・威力・範囲・ドッジのマナとクールタイムの減り 50%)は私の判断の初期値。
"""
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')

CAST = 'biped/skill/desaria_cast'


def R(motion, mana, cooldown, scale, radius, color, duration=0, hp_cost=0.0, knockback=0.4):
    d = dict(motion=motion, effect='rare', mana=mana, cooldown=cooldown, scale=scale, radius=radius, angle=360, knockback=knockback, color=color)
    if duration:
        d['duration'] = duration
    if hp_cost:
        d['hp_cost'] = hp_cost
    return d


# 名前 → (表示名, 説明, 定義, 印の図柄, 売る地域, 本のレベル)
SKILLS = {
    'overdrive': ('超加速', '15 秒、移動 +50%・攻撃速度 +20%・ドッジのマナとクールタイムが半分。その間は酸素が 300% の速さで減り、尽きると溺れる。',
                  R(CAST, 25, 1200, 1.0, 0, 0x7FE8FF, duration=300), 'wave', 'calm', 26),
    'clairvoyance': ('千里眼', '15 秒、クリティカル率 +30%。近くの敵が光り、輪郭が見える。その間は視界が暗くなる。',
                     R(CAST, 20, 900, 1.0, 0, 0xC8B0FF, duration=300), 'star', 'elda', 16),
    'time_debt': ('時借', '周り(半径 8)の敵の動きを 6 秒 7 割遅くする。借りた時は返す: 終わると 6 秒、自分の動きが半分になる。',
                  R(CAST, 25, 900, 1.0, 8, 0x9FD8E8, duration=120), 'icicle', 'glacie', 36),
    'madness': ('狂気', '体力が 1 になる。次に与える 1 撃の傷が 1500%。', R(CAST, 15, 1200, 1.0, 0, 0xB0102A), 'flame', 'noct', 46),
    'blaze_rush': ('爆炎', '背で爆ぜた勢いで狙った敵(10 ブロック)へ跳び、斬って(攻撃力の 250%)そのまま爆破する(半径 3 に 200%)。体力の 2 割を払う。',
                   R('biped/skill/shadow_step', 25, 600, 2.5, 3, 0xFF7A2A, hp_cost=0.2, knockback=0.8), 'flame', 'calm', 28),
    'burst_orb': ('爆裂', '遅い玉を撃つ。敵か地面に当たると爆発する(半径 3.5 に攻撃力の 220%)。',
                  R('biped/skill/staff_cast', 25, 400, 2.2, 3.5, 0xFF9A3A, knockback=0.8), 'whirl', 'elda', 18),
    'oracle': ('神託', '15 秒、自分の弓の矢・魔力弾・スキルの弾が、狙いに一番近い敵へ曲がって当たる。',
               R(CAST, 25, 1200, 1.0, 0, 0xFFE89A, duration=300), 'bolt', 'glacie', 38),
    'devour_shield': ('悪食の盾', '8 秒、ガードで受けた攻撃を飲み込んで消し、傷 1 につきマナ 2 に変える(10 回まで)。その間は攻撃できない。',
                      R('biped/skill/knight_taunt', 15, 900, 1.0, 0, 0x7A2A9A, duration=160), 'cross', 'elda', 20),
    # カジノの景品だけ(依頼者の指示 2026-11-27「交換できるレアスキルの数増やして」。Java は skill/CasinoSkills。売る所 casino = 露天商には並ばない)
    'gamble_strike': ('一か八か', '次に与える 1 撃が、半分の見込みで 400%。外れると 0(空振り)。',
                      R(CAST, 15, 600, 1.0, 0, 0xFFD24A), 'star', 'casino', 20),
    'double_up': ('倍プッシュ', '10 秒、与える傷も受ける傷も 200%。',
                  R(CAST, 20, 1200, 1.0, 0, 0xE84050, duration=200), 'flame', 'casino', 30),
    'seven_roll': ('777', '数字を 3 つ回す。3 つ揃い(49 回に 1 回)= 周り(半径 6)に攻撃力の 1000% の大爆発、2 つ揃い = 半径 4 に 300%。外れると体力を 15% 戻す。',
                   R(CAST, 25, 900, 1.0, 4, 0xFFB040, knockback=0.8), 'whirl', 'casino', 24),
    'chip_scatter': ('ルーレット撃ち', '前の 80 度の中へ、ばらばらの向きに魔力の玉を 6 つ撃つ(1 つ攻撃力の 80%)。',
                     R('biped/skill/staff_cast', 20, 400, 0.8, 0, 0xE84050), 'wave', 'casino', 22),
    'poker_face': ('ポーカーフェイス', '6 秒、姿を消し、周り(半径 16)の敵に狙われない。その間の最初の 1 撃は 250%(当てると解ける)。',
                   R(CAST, 20, 900, 1.0, 0, 0x8890A8, duration=120), 'cross', 'casino', 34),
    'fever_time': ('確変', '12 秒、敵を倒すたびに全部のスキルのクールタイムが 3 秒縮む。',
                   R(CAST, 25, 1200, 1.0, 0, 0xFF60C0, duration=240), 'bolt', 'casino', 40),
}
ICONS = {sid: (v[3], (150, 60, 150)) for sid, v in SKILLS.items()}   # レアは紫の札


def dump(path, d):
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(d, f, indent=2, ensure_ascii=False)
        f.write('\n')


def main():
    lang = json.load(open(LANG, encoding='utf-8'))
    for sid, (name, desc, defn, _icon, _region, _level) in SKILLS.items():
        d = dict(defn)
        d['spell'] = sid
        dump(os.path.join(RPG, 'skills', sid + '.json'), d)
        lang['skill.mmmo.' + sid] = name
        lang['skill.mmmo.%s.desc' % sid] = desc
    # カジノのレアスキルの結果の文(skill/CasinoSkills)
    lang.update({
        'mmmo.skill.gamble_strike.win': '一か八か: 当たり! 400%',
        'mmmo.skill.gamble_strike.lose': '一か八か: 外れ…',
        'mmmo.skill.seven_roll.0': '%s %s %s …外れ(体力を少し戻した)',
        'mmmo.skill.seven_roll.1': '%s %s %s 2 つ揃い!',
        'mmmo.skill.seven_roll.2': '%s %s %s 3 つ揃い!!! 大爆発',
    })
    # 露天商: レアのパッシブと同じく、地域の露天商がスキルブックを売る(私の判断)
    for region in ('riefe', 'elda', 'calm', 'glacie', 'noct'):
        f = os.path.join(RPG, 'peddlers', region + '.json')
        if not os.path.exists(f):
            continue
        d = json.load(open(f, encoding='utf-8'))
        d['items'] = [e for e in d['items'] if not (e['goods'].get('item') == 'mmmo:skill_book' and e['goods'].get('skill') in SKILLS)]
        for sid, v in SKILLS.items():
            if v[4] == region:
                d['items'].append(dict(goods=dict(item='mmmo:skill_book', level=v[5], skill=sid), weight=1))
        dump(f, d)
    with open(LANG, 'w', encoding='utf-8') as f:
        f.write(json.dumps(lang, ensure_ascii=False, indent=2) + '\n')
    print('rare skills', len(SKILLS))


if __name__ == '__main__':
    main()
