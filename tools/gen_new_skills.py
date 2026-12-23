"""新しいアクティブスキル(依頼者の指示 2026-11-16: アクティブスキルの作り直し ④)。共通 10 と、基本クラスの専用 2 つずつ。
働きの中身は Java の skill/Tricks(effect = trick、spell = 技の名前)。スキルの JSON と文をここから書く。
売り場は雑貨屋のスキルブック(gen_story.py・gen_story_glacier.py・gen_story_noct.py の *_general が SHOP_BOOKS を読む)。
専用はクラスの JSON の exclusive(SkillOwners: ほかのクラスは威力と効果が半分)。印は gen_items.py の SKILLS が ICONS を読む。数値は私の判断の初期値。
"""
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')

CAST = 'biped/skill/desaria_cast'


def T(motion, mana, cooldown, scale, radius, color, duration=0, status=None, knockback=0.4):
    d = dict(motion=motion, effect='trick', mana=mana, cooldown=cooldown, scale=scale, radius=radius, angle=360, knockback=knockback, color=color)
    if duration:
        d['duration'] = duration
    if status:
        d['status'] = {'effect': status[0], 'ticks': status[1]}
    return d


# 名前 → (表示名, 説明, 定義, 印の図柄, 持ち主のクラス("" = 共通))
SKILLS = {
    # ---- 共通
    'reflect_shield': ('反射の盾', '3 秒、前からの傷の半分を受け止め、その分と攻撃力の半分を相手へ返す。', T(CAST, 20, 400, 0.5, 2, 0xD8E8FF, duration=60), 'star', ''),
    'shadow_run': ('隠れ身', '4 秒、姿を消して速く走る。自分を狙っていた敵は見失う。', T(CAST, 20, 500, 1.0, 16, 0x4A3A6A, duration=80), 'wave', ''),
    # 精神統一(依頼者の指示 2026-12-08「10秒の間毎秒HP2%回復」。誰でも覚えられる本。マナ・クールタイム・売り場は私の判断)
    'mind_focus': ('精神統一', '10 秒の間、毎秒 最大HPの 2% を回復する。', T(CAST, 20, 600, 0.02, 0, 0x9AE0B0, duration=200), 'cross', ''),
    'chain_pull': ('鎖引き', '見ている先(12 ブロック)の敵を鎖で手元へ引き寄せ、攻撃力の 100% と 1 秒のスタン。', T(CAST, 15, 300, 1.0, 12, 0xA0A0B0, status=('mmmo:stun', 20)), 'bolt', ''),
    'ground_fissure': ('地割れ', '前へ 8 ブロック地を割る。線の上の敵に攻撃力の 160% と打ち上げ。', T(CAST, 20, 320, 1.6, 8, 0xB08850, knockback=0.2), 'whirl', ''),
    # 雷の印(依頼者の指示 2026-11-24: ISB のライトニングボルトにする。呪文のレベルは既存の魔法スキルに揃えて 8)
    'thunder_mark': ('雷の印', '狙った先に雷を落とす(Iron\'s Spells のライトニングボルト)。当たった敵を痺れさせる。',
                     {'motion': 'biped/skill/staff_raise', 'effect': 'spell', 'mana': 20, 'cooldown': 400, 'spell': 'irons_spellbooks:lightning_bolt', 'spell_level': 8,
                      'status': {'effect': 'mmmo:shock', 'ticks': 60}}, 'bolt', ''),
    'time_slow': ('時の鈍り', '周り(半径 8)の敵の時を 5 秒 鈍らせる(とても遅くなり、与える傷が減る)。', T(CAST, 25, 600, 1.0, 8, 0x9FD8E8, duration=100), 'icicle', ''),
    'vampiric_blade': ('吸血の刃', '8 秒、与えた傷の 15% だけ体力が戻る。', T(CAST, 20, 600, 0.15, 0, 0xB0202A, duration=160), 'flame', ''),
    'substitution': ('身代わり', '6 秒の間、次に受ける傷を 1 回だけ身代わりが受け、自分は 4 ブロック後ろへ跳ぶ。', T(CAST, 15, 480, 1.0, 4, 0x8A6A40, duration=120), 'cross', ''),
    'aerial_slash': ('空中二連斬り', '跳び上がって前(半径 3)を斬り(攻撃力の 120%)、続けて周りを斬り上げる(144%・打ち上げ)。', T(CAST, 20, 320, 1.2, 3, 0x7FD0FF, knockback=0.3), 'star_blade', ''),
    'charged_cannon': ('溜め砲', '1 秒溜めて(その間は遅くなる)、敵を貫く大きな弾を撃つ。攻撃力の 350%。', T(CAST, 30, 500, 3.5, 3, 0xFF8A3A, duration=20, knockback=1.0), 'flame', ''),
    # ---- 専用(槍の戦士)
    'war_cry': ('鬨の声', '叫んで自分と近く(8 ブロック)の仲間を 8 秒 高揚させ、周り(半径 4)の敵を押し返す。', T(CAST, 25, 700, 1.0, 8, 0xE8A040, duration=160, knockback=1.2), 'star', 'warrior'),
    'spear_vault': ('棒高跳び', '槍で跳んで前へ降り、着いた所の周り(半径 3)に攻撃力の 200% と 1 秒のスタン。', T('biped/skill/spear_pierce', 20, 360, 2.0, 3, 0xC0A060, status=('mmmo:stun', 20), knockback=0.8), 'thrust', 'warrior'),
    # ---- 専用(騎士)
    'shield_charge': ('盾突進', '盾を構えて 5 ブロック突進し、通り道の敵に攻撃力の 140% と 1 秒のスタン。', T('biped/skill/shield_bash', 20, 360, 1.4, 5, 0xE8D9A0, status=('mmmo:stun', 20), knockback=1.0), 'thrust', 'knight'),
    'riposte': ('受け流し', '2 秒の間、次に受ける傷を受け流し、相手に攻撃力の 250% を返して 1 秒 スタン。', T('biped/skill/knight_taunt', 15, 300, 2.5, 0, 0xFFF0B0, duration=40, status=('mmmo:stun', 20)), 'star_blade', 'knight'),
    # ---- 専用(魔法使い)
    'meteor': ('隕石', '見ている先(20 ブロック)に 1.5 秒後に隕石が落ちる。半径 4 に攻撃力の 300% と燃焼。', T('biped/skill/staff_raise', 35, 600, 3.0, 4, 0xFF6A2A, duration=30, status=('mmmo:burn', 80), knockback=1.0), 'flame', 'mage'),
    'mana_shield': ('魔力の盾', '8 秒、受ける傷の 6 割をマナで受ける(傷 1 につきマナ 2。マナが尽きると解ける)。', T('biped/skill/staff_cast', 10, 600, 0.6, 0, 0x7AA8FF, duration=160), 'cross', 'mage'),
    # ---- 専用(弓使い)
    'explosive_arrow': ('爆裂矢', '当たると弾ける矢を撃つ。当たった敵に攻撃力の 120%、周り(半径 3)に 96%。', T('biped/skill/triple_shot', 20, 300, 1.2, 3, 0xFF7A3A), 'flame', 'archer'),
    'backstep_shot': ('飛び退き撃ち', '後ろへ飛び退きながら、矢を扇に 3 本撃つ(それぞれ攻撃力の 100%)。', T('biped/skill/triple_shot', 20, 280, 1.0, 3, 0xC8D0D8), 'wave', 'archer'),
    # 跳躍撃ち(依頼者の指示 2026-11-20: 弓専用のアクティブスキル・店売り。動きは文書 G の跳躍撃ち。数値は私の判断の初期値)
    'leap_shot': ('跳躍撃ち', '真上へ跳び、頂点で体をひねって下へ矢を扇に 3 本射る(それぞれ攻撃力の 120%)。弓でしか使えない。矢を 3 本使う。',
                  dict(T('biped/skill/bow_leap', 20, 300, 1.2, 0, 0xD8E0A0), count=3, spread=10), 'wave', 'archer'),
    # 散らし射ち(依頼者の決定 2026-11-25: 狩人の固有から、弓専用の本へ。威力は矢 1 本 70 → 120%。売り場のレベルは私の判断)
    'hunter_volley': ('散らし射ち', '後ろへ宙返りして距離を取り、着地と同時に矢を 3 本、広く放つ。それぞれ攻撃力の 120% と 3 秒の出血。弓でしか使えない。矢を 3 本使う。',
                      dict(T('biped/skill/bow_flip', 15, 160, 1.2, 3, 0x9AC86A, status=('mmmo:bleed', 60), knockback=0.3), angle=120, lunge=-0.9, count=3, spread=20), 'wave', 'archer'),
    # ---- 専用(暗殺者)
    'smoke_bomb': ('煙玉', '煙を撒き、周り(半径 5)の敵を 1 秒 止めて見失わせる。自分は 3 秒 姿を消して速くなる。', T('biped/skill/shadow_step', 20, 480, 1.0, 5, 0x8A8A90, duration=60, status=('mmmo:stun', 20)), 'whirl', 'assassin'),
    'execute': ('処刑', '前(3.5 ブロック)の一番近い敵を突く。攻撃力の 200%、体力 3 割以下の敵(ボス以外)には 400%。', T('biped/skill/venom_edge', 20, 360, 2.0, 3.5, 0x8A1020, knockback=0.3), 'thrust', 'assassin'),
    # 裂け目刺し(依頼者の指示 2026-11-19: 4 ブロック以内の敵の背後から次元の裂け目を出して攻撃する。対象は 1 体。覚え方は専用・本。数値は私の判断の初期値)
    'rift_strike': ('裂け目刺し', '4 ブロック以内の敵 1 体(見ている向きに近い敵)の背後に次元の裂け目を開き、そこから刃で背中を刺す。必ず背後からの攻撃になる。攻撃力の 180%。', T('biped/skill/venom_edge', 25, 420, 1.8, 4, 0x9A4AE0, knockback=0.3), 'thrust', 'assassin'),
}

# 売り場: 雑貨屋 → [(スキル, スキルブックのレベル)]
SHOP_BOOKS = {
    'general': [('reflect_shield', 4), ('chain_pull', 6)],
    'elda_general': [('mind_focus', 12), ('shadow_run', 12), ('vampiric_blade', 14), ('war_cry', 12), ('shield_charge', 12), ('meteor', 12), ('explosive_arrow', 12), ('smoke_bomb', 12)],
    'calm_general': [('ground_fissure', 22), ('substitution', 24), ('spear_vault', 22), ('riposte', 22), ('mana_shield', 22), ('backstep_shot', 22), ('execute', 22)],
    'glacie_general': [('time_slow', 32), ('aerial_slash', 34), ('rift_strike', 32), ('leap_shot', 32), ('hunter_volley', 32)],
    'noct_general': [('thunder_mark', 42), ('charged_cannon', 44)],
}
ICONS = {sid: (v[3], (150, 120, 60) if v[4] else (90, 120, 150)) for sid, v in SKILLS.items()}
# 補助のアクティブスキル(2026-11-17。tools/gen_support_skills.py)の本も同じ雑貨屋で売る
try:
    from gen_support_skills import SHOP_BOOKS as _SUPPORT_BOOKS, ICONS as _SUPPORT_ICONS
    for _shop, _books in _SUPPORT_BOOKS.items():
        SHOP_BOOKS.setdefault(_shop, []).extend(_books)
    ICONS.update(_SUPPORT_ICONS)
except ImportError:
    pass


# Iron's Spells の呪文を唱える魔法スキル(依頼者の指示 2026-11-22「ISB から持ってきて 5 種類くらい魔法スキル作って」)。魔導士の専用(本で覚える)。
# 唱えるのは一瞬の呪文だけ。呪文のレベルとクールタイム・マナは私の判断(火炎弾 = Lv8・3 秒・15 に合わせた)。
# 名前 → (表示名, 説明, 呪文, 呪文のレベル, マナ, クールタイム, 状態異常 or None, 色, 印)
SPELLS = {
    'chain_lightning': ('連鎖雷', '雷を放ち、近くの敵へ次々に跳ね移らせる。当たった敵を痺れさせる。', 'irons_spellbooks:chain_lightning', 8, 20, 120, ('mmmo:shock', 40), 0xF2E14C, 'bolt'),
    'ray_of_frost': ('凍てつく光線', '前へまっすぐ冷気の光線を放ち、当たった敵を凍えさせる。', 'irons_spellbooks:ray_of_frost', 5, 18, 100, ('mmmo:freeze', 40), 0x9FD8F0, 'icicle'),
    'magic_missile': ('魔力の矢', '狙った先へ魔力の矢を撃つ。', 'irons_spellbooks:magic_missile', 8, 15, 80, None, 0xB070F0, 'star'),
    'firecracker': ('炸裂火花', '火花の弾を撃ち、当たった所で弾けさせる。周りの敵を燃やす。', 'irons_spellbooks:firecracker', 10, 20, 120, ('mmmo:burn', 60), 0xFF8A3A, 'flame'),
    'ball_lightning': ('雷球', 'ゆっくり進む雷の球を放ち、触れた敵を打つ。当たった敵を痺れさせる。', 'irons_spellbooks:ball_lightning', 8, 25, 160, ('mmmo:shock', 60), 0xC8D8FF, 'bolt'),
    # 依頼者の指示 2026-11-24: ISB の呪文を魔法使いの系統のスキルに。呪文のレベルは既存に揃えて 8(最大が 8 未満ならその最大)、突風だけ最大(10)。
    # 雷雨は魔法使いの初期スキル(氷柱と置き換え。classes/mage.json の skills)。マナとクールタイムは私の判断(持続・広い物は重く)
    'thunderstorm': ('雷雨', '自分の周りに雷雨を起こし、しばらくの間、近くの敵へ 2 秒ごとに稲妻を落とす。当たった敵を痺れさせる。', 'irons_spellbooks:thunderstorm', 8, 30, 400, ('mmmo:shock', 40), 0xB8C8FF, 'bolt'),
    'shockwave': ('ショックウェーブ', '自分を中心に雷の衝撃波を放ち、周りの敵を打つ。当たった敵を痺れさせる。', 'irons_spellbooks:shockwave', 8, 25, 200, ('mmmo:shock', 40), 0xF2E14C, 'whirl'),
    'blizzard': ('ブリザード', '狙った先に吹雪を起こし、中の敵を凍えさせ続ける。', 'irons_spellbooks:blizzard', 8, 30, 300, ('mmmo:freeze', 40), 0xBFE8FF, 'icicle'),
    'ice_spikes': ('アイススパイク', '狙った先の地面から氷の棘を突き出す。当たった敵を凍えさせる。', 'irons_spellbooks:ice_spikes', 8, 20, 160, ('mmmo:freeze', 40), 0x9FD8F0, 'icicle'),
    'sunbeam': ('サンビーム', '狙った先に天から光の柱を落とす。', 'irons_spellbooks:sunbeam', 8, 25, 200, None, 0xFFE08A, 'star'),
    'frostwave': ('フロストウェーブ', '自分を中心に冷気の波を広げ、周りの敵を凍えさせる。', 'irons_spellbooks:frostwave', 8, 25, 240, ('mmmo:freeze', 60), 0x9FD8F0, 'whirl'),
    'gust': ('突風', '前へ強い突風を起こし、敵を吹き飛ばす。壁に叩きつけられた敵は傷を受ける。', 'irons_spellbooks:gust', 10, 15, 160, None, 0xD8F0E8, 'wave'),
    'gravity_fissure': ('グラビティフィッシャー', '前へ重力の玉をゆっくり走らせ、周り(半径 3.5)の敵を引き寄せて押し潰す。玉の中の敵に 0.5 秒ごとに攻撃力の 30%。', 'irons_spellbooks:gravity_fissure', 5, 30, 300, None, 0x9A6AE0, 'whirl'),
}
# 魔法使いの初期スキル(classes/mage.json の skills)。専用の一覧には入れない。氷柱は初期から外したので専用(本で覚える)へ
MAGE_INITIAL = ('firebolt', 'thunderstorm')


def exclusive(cls):
    return [sid for sid, v in SKILLS.items() if v[4] == cls] + ([sid for sid in SPELLS if sid not in MAGE_INITIAL] + ['icicle'] if cls == 'mage' else [])


def main():
    lang = json.load(open(LANG, encoding='utf-8'))
    for sid, (name, desc, defn, _, owner) in SKILLS.items():
        d = dict(defn)
        if d.get('effect') != 'spell':   # 呪文のスキル(雷の印)は呪文の名前のまま
            d['spell'] = sid
        with open(os.path.join(RPG, 'skills', sid + '.json'), 'w', encoding='utf-8') as f:
            json.dump(d, f, indent=2)
            f.write('\n')
        lang['skill.mmmo.' + sid] = name
        lang['skill.mmmo.%s.desc' % sid] = desc
    for sid, (name, desc, spell, lv, mana, cd, status, _color, _icon) in SPELLS.items():
        d = {'motion': 'biped/skill/staff_cast', 'effect': 'spell', 'mana': mana, 'cooldown': cd, 'spell': spell, 'spell_level': lv}
        if status:
            d['status'] = {'effect': status[0], 'ticks': status[1]}
        with open(os.path.join(RPG, 'skills', sid + '.json'), 'w', encoding='utf-8') as f:
            json.dump(d, f, indent=2)
            f.write('\n')
        lang['skill.mmmo.' + sid] = name
        lang['skill.mmmo.%s.desc' % sid] = desc
    # クラスの専用(exclusive)
    for cls in ('warrior', 'knight', 'mage', 'archer', 'assassin'):
        p = os.path.join(RPG, 'classes', cls + '.json')
        c = json.load(open(p, encoding='utf-8'))
        c['exclusive'] = exclusive(cls)
        with open(p, 'w', encoding='utf-8') as f:
            json.dump(c, f, indent=2)
            f.write('\n')
    with open(LANG, 'w', encoding='utf-8') as f:
        f.write(json.dumps(lang, ensure_ascii=False, indent=2) + '\n')
    print('new skills', len(SKILLS))


if __name__ == '__main__':
    main()
