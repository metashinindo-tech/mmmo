"""遊びごとの隠し依頼のレアスキル 4 つ(依頼者の指示 2026-11-15。quest/Secrets)。スキルの定義と名前・説明・知らせの文を 1 か所から書く。
依頼と限定の店は gen_story.py、宿屋の店の選択肢は gen_inns.py、スキルの印は gen_items.py の SKILLS。動きは今ある物を借りる。数値は私の判断の初期値。
"""
import json
import os

ROOT = os.path.join(os.path.dirname(__file__), '..')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')

SKILLS = {
    # 切り札の一閃(賭場の裏の品): 光る札を 3 枚扇に飛ばす
    'ace_card': (dict(motion='biped/skill/triple_shot', effect='projectile', mana=22, cooldown=140, scale=2.0, color=0xF0D060, count=3, spread=18.0),
                 '切り札の一閃', '光る札を 3 枚、扇に投げる(攻撃力の 200% ずつ)。どの職でも覚えられる。'),
    # 疾風の駆け(風を駆る者): 風をまとって前へ駆け抜け、通り道の敵を打ち上げる
    'gale_charge': (dict(motion='biped/skill/shadow_step', effect='area', mana=18, cooldown=120, scale=2.4, radius=2.6, angle=80, forward=1.5, lunge=3.0,
                         launch=0.5, knockback=0.6, color=0xB8F0E0),
                    '疾風の駆け', '風をまとって前へ駆け抜け、通り道の敵を打ち上げる(攻撃力の 240%)。どの職でも覚えられる。'),
    # 黄金の嵐(宝探しの勘): 周りに金貨の嵐を巻き起こす
    'golden_storm': (dict(motion='biped/skill/sword_whirl', effect='area', mana=30, cooldown=240, scale=3.2, radius=4.5, angle=360, forward=0, knockback=0.9, color=0xF0C040),
                     '黄金の嵐', '周りに金貨の嵐を巻き起こす(攻撃力の 320%、半径 4.5)。どの職でも覚えられる。'),
    # 狩人の本能(精鋭狩り): 敵を貫く一撃を放ち、当てた敵を出血させる
    'hunter_instinct': (dict(motion='biped/skill/spear_pierce', effect='area', mana=20, cooldown=160, scale=2.8, radius=5.0, angle=30, forward=3.0, knockback=0.3, color=0xC04040,
                             back_scale=1.5, status=dict(effect='mmmo:bleed', ticks=80)),
                        '狩人の本能', '前の細い範囲を貫き(攻撃力の 280%。背中は 150%)、当てた敵を 4 秒出血させる。どの職でも覚えられる。'),
}

TEXT = {
    'mmmo.goal.card_win': 'カードの勝負に勝つ %s/%s',
    'mmmo.goal.inn_rest': '宿に泊まる %s/%s',
    'mmmo.goal.hidden_chest': '神秘の宝箱を開ける %s/%s',
    'mmmo.goal.elite_kill': '精鋭を倒す %s/%s',
    'mmmo.goal.lead': '連れて行く %s/%s',   # 前から名前が無かった目標の種類
    'mmmo.goal.defend': '守り抜く %s/%s',
    'mmmo.secret.found': '【隠し依頼】%s が始まった',
    'mmmo.secret.skill': '隠し依頼の報酬: %s を手に入れた',
    'mmmo.secret.shop.secret_card_shark': '隠し依頼の報酬: 金の麦亭の女将ハンナから「賭場の裏の品」を買えるようになった',
    'mmmo.secret.shop.secret_inn_regular': '隠し依頼の報酬: どの宿屋でも「宿の秘蔵の品」を買えるようになった',
}


def main():
    lang = json.load(open(LANG, encoding='utf-8'))
    for sid, (defn, name, desc) in SKILLS.items():
        with open(os.path.join(RPG, 'skills', sid + '.json'), 'w') as f:
            json.dump(defn, f, indent=2)
            f.write('\n')
        lang['skill.mmmo.' + sid] = name
        lang['skill.mmmo.%s.desc' % sid] = desc
    lang.update(TEXT)
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('secret skills', len(SKILLS))


if __name__ == '__main__':
    main()
