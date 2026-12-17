#!/usr/bin/env python3
"""酒場のカードゲーム(依頼者の決定 2026-11-14: 宿屋の 1 階の酒場の卓で、ブロックの上で遊ぶ)の素材とデータを 1 か所から書く。

書く物:
  assets/mmmo/textures/block/card_face.png・card_back.png   卓の上の札の表と裏
  assets/mmmo/textures/block/card_table_top.png              卓の天板(緑の羅紗に金の縁)
  assets/mmmo/models/block/card_table.json、blockstates/card_table.json
  data/mmmo/rpg/card_tables/<卓>.json                       相手(見た目・掛け金・上手さ・デッキ)
  lang/ja_jp.json                                            文
確認: tools/preview/card_table_tex.png
"""
import json
import os

from PIL import Image, ImageDraw
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RES = os.path.join(ROOT, 'src/main/resources')
ASSETS = os.path.join(RES, 'assets/mmmo')
RPG = os.path.join(RES, 'data/mmmo/rpg')
LANG = os.path.join(ASSETS, 'lang/ja_jp.json')

# 卓 → (相手の名前, 見た目, 掛け金, 上手さ, デッキ [(スート, 数字 or ボス)])。決まった 6 枚(A・3・5・9・J・K。A は数字 14 で持つ)、
# ボスカードは 1 枚まで、決まった札の 1 枚と入れ替え(tavern/CardDuel)
TABLES = {
    'riefe': ('酒場の賭け師ベン', 'tobin', 50, 0.3,
              [('spade', 14), ('heart', 3), ('club', 5), ('diamond', 9), ('heart', 11), ('club', 13)]),
    'silvara': ('札読みのシエナ', 'iris', 200, 0.65,
                [('spade', 14), ('heart', 3), ('diamond', 9), ('club', 11), ('spade', 13), ('boss', 'hollow_knight')]),
}
FIXED = [1, 3, 5, 9, 11, 13]

TEXT = {
    'block.mmmo.card_table': 'カードの卓',
    'entity.mmmo.card_dealer': 'カードの相手',
    'mmmo.cards.taken_seat': 'その席は使われている',
    'mmmo.cards.not_fixed': '置けるのは A・3・5・9・J・K とボスカードだけ',
    'mmmo.cards.one_boss': 'ボスカードは 1 枚だけ',
    'mmmo.cards.need_deck': 'A・3・5・9・J・K の 6 枚(1 枚をボスカードに替えてよい。ボスカードの数字は替えた札の数字)が要る',
    'mmmo.cards.poor_both': '掛け金が足りない人がいる',
    'mmmo.cards.begin': '勝負開始(掛け金 %s ヴェル)。6 枚全部が手札。毎ターン星の札をめくり、手札を押して伏せて出す。先に星 7 つ',
    'mmmo.cards.win': '勝った!(星 %s 対 %s)%s ヴェルを受け取った',
    'mmmo.cards.lose': '負けた…(星 %s 対 %s)',
    'mmmo.cards.draw': '引き分け(星 %s 対 %s)。掛け金 %s ヴェルが戻った',
    'mmmo.cards.rule_high': '大きい数字が勝つ',
    'mmmo.cards.rule_low': '小さい数字が勝つ',
    'mmmo.cards.count': '%s/%s 枚',
    'mmmo.cards.ready': '用意できた(%s/%s 枚)',
    'mmmo.cards.token_high': '大',
    'mmmo.cards.token_low': '小',
    'mmmo.cards.declare_you': '大小を決める(左 = 大・右 = 小)',
    'mmmo.cards.declare_wait': '負けた側が大小を決めている',
    'mmmo.cards.you_declare': '前のターンに負けたので、大小を決める(卓の真ん中の左 = 大きい方が勝つ、右 = 小さい方が勝つ)',
    'mmmo.cards.rival_boss': '相手のデッキにボスカード「%s」(数字 %s)が入っている: %s',
    # ボスカードの効果はどのボスも同じ(依頼者の決定 2026-11-21)
    'mmmo.cards.boss_rule': '酒場の星取り: %s — %s(数字は入れ替えた札のまま)',
    'mmmo.cards.wins': '星 %s',
    'mmmo.cards.result_win': '勝ち',
    'mmmo.cards.result_lose': '負け',
    'mmmo.cards.result_draw': '引き分け',
    'mmmo.cards.dealer_hint': '%s「A・3・5・9・J・K のカードを持って、卓の手前の枠を押して並べな。ボスカードがあれば 1 枚だけ替えていい(数字は替えた札のまま、技つき)。並べたら卓の真ん中を押せば勝負だ。札は 6 枚全部が手札で、お互いの残りは丸見え。毎ターン星の札(1〜3)をめくって、伏せて 1 枚ずつ出す。『大きい方が勝つ』か『小さい方が勝つ』かは、前の勝負に負けた方が決める(最初はくじ)。勝てば星をもらい、同じ数字なら星は次へ持ち越し。先に星 7 つ。掛け金は %s ヴェル」',
}


def rounded(d, box, r, fill, outline=None):
    d.rounded_rectangle(box, radius=r, fill=fill, outline=outline)


def face():
    img = Image.new('RGBA', (32, 48), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    rounded(d, (0, 0, 31, 47), 3, (246, 240, 224, 255), (120, 96, 52, 255))
    d.rectangle((2, 2, 29, 45), outline=(214, 188, 120, 255))
    return img


def back():
    img = Image.new('RGBA', (32, 48), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    rounded(d, (0, 0, 31, 47), 3, (120, 28, 36, 255), (60, 12, 16, 255))
    for y in range(4, 44, 4):
        for x in range(4, 28, 4):
            if (x + y) % 8 == 0:
                d.point((x, y), fill=(210, 170, 90, 255))
    d.rectangle((3, 3, 28, 44), outline=(210, 170, 90, 255))
    d.ellipse((10, 17, 21, 30), outline=(230, 196, 110, 255))
    return img


def top():
    img = Image.new('RGBA', (16, 16), (40, 110, 60, 255))
    d = ImageDraw.Draw(img)
    for y in range(16):
        for x in range(16):
            if (x * 7 + y * 13) % 11 == 0:
                img.putpixel((x, y), (34, 98, 52, 255))
    return img


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')


def main():
    tex = os.path.join(ASSETS, 'textures/block')
    os.makedirs(tex, exist_ok=True)
    f, b, t = face(), back(), top()
    f.save(os.path.join(tex, 'card_face.png'))
    b.save(os.path.join(tex, 'card_back.png'))
    t.save(os.path.join(tex, 'card_table_top.png'))
    prev = Image.new('RGBA', (32 * 2 + 16 + 8, 48), (50, 50, 50, 255))
    prev.paste(f, (0, 0))
    prev.paste(b, (36, 0))
    prev.paste(t, (72, 0))
    os.makedirs(os.path.join(ROOT, 'tools/preview'), exist_ok=True)
    prev.resize((prev.width * 6, prev.height * 6), Image.NEAREST).save(os.path.join(ROOT, 'tools/preview/card_table_tex.png'))
    # 卓のブロック(天板は羅紗、側は暗い樫)
    write(os.path.join(ASSETS, 'models/block/card_table.json'), {
        'parent': 'minecraft:block/block',
        'textures': {'particle': 'minecraft:block/dark_oak_planks', 'top': 'mmmo:block/card_table_top', 'side': 'minecraft:block/dark_oak_planks'},
        'elements': [{'from': [0, 0, 0], 'to': [16, 14, 16], 'faces': {
            'up': {'texture': '#top'}, 'down': {'texture': '#side'},
            'north': {'texture': '#side', 'uv': [0, 2, 16, 16]}, 'south': {'texture': '#side', 'uv': [0, 2, 16, 16]},
            'east': {'texture': '#side', 'uv': [0, 2, 16, 16]}, 'west': {'texture': '#side', 'uv': [0, 2, 16, 16]}}}]})
    variants = {}
    for facing in ('north', 'east', 'south', 'west'):
        for part in range(6):
            variants['facing=%s,part=%d' % (facing, part)] = {'model': 'mmmo:block/card_table'}
    write(os.path.join(ASSETS, 'blockstates/card_table.json'), {'variants': variants})
    with open(LANG, encoding='utf-8') as fh:
        lang = json.load(fh)
    lang.update(TEXT)
    for tid, (name, skin, bet, skill, deck) in TABLES.items():
        vals = sorted(1 if r == 14 else r for su, r in deck if su != 'boss')
        bosses = [r for su, r in deck if su == 'boss']
        rest = list(FIXED)
        for v in vals:
            rest.remove(v)
        assert len(deck) == 6 and len(bosses) <= 1 and len(rest) == len(bosses), (tid, vals)
        write(os.path.join(RPG, 'card_tables', tid + '.json'),
              dict(skin=skin, bet=bet, skill=skill, deck=[dict(boss=r) if su == 'boss' else dict(suit=su, rank=r) for su, r in deck]))
        lang['npc.mmmo.card_dealer_' + tid] = name
    write(LANG, lang)
    print('tavern: %d tables' % len(TABLES))


if __name__ == '__main__':
    main()
