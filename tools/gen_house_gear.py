"""家の設備(house/。依頼者の決定 2026-11-16: 生産台 4・植木鉢の畑・家の鍵・装備の組み替え台・郵便受け)の形・絵・文を 1 か所から書く。python3 tools/gen_house_gear.py

書く物:
  assets/mmmo/blockstates/<設備>.json・models/block/<設備>*.json・models/item/<設備>.json
  assets/mmmo/textures/item/seed_<草>.png・house_key.png(16×16)・models/item/seed_<草>.json・house_key.json
  data/mmmo/loot_table/blocks/<設備>.json(壊すと自分が落ちる)
  assets/mmmo/lang/ja_jp.json
家具屋で売る物は tools/gen_housing.py、クララの会話は tools/gen_story.py。確認は tools/preview/house_gear.png(git に入れない)。
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ipix  # noqa: E402
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
DATA = os.path.join(ROOT, 'src/main/resources/data/mmmo')
LANG = os.path.join(ASSETS, 'lang/ja_jp.json')
PREVIEW = os.path.join(ROOT, 'tools/preview')

# 家の生産台(町の生産台と同じ形と絵)
STATIONS = {'smith': '家の鍛冶台', 'alchemy': '家の調薬台', 'cooking': '家の調理台', 'jewel': '家の細工台'}
# 草の種(採集ポイント → 名前の頭, 袋の色)。house/Seeds.NODES と同じ並び
SEEDS = {'meadow_herbs': ('野の草', '8fbf50'), 'forest_herbs': ('森の草', '3f8f40'), 'snow_herbs': ('雪の草', 'b8d8e8'),
         'marsh_herbs': ('沼の草', '6f7f40'), 'desert_herbs': ('荒野の草', 'd0a060')}

SEED_GRID = ["..a..",
             ".aba.",
             "aabaa",
             "abbba",
             "aabaa",
             ".aaa."]
KEY_GRID = [".aaa.......",
            "ab.ba......",
            "a...aaaaaaa",
            "ab.ba..a.a.",
            ".aaa...a.a."]


def dump(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')


def faces(t):
    return {d: {'texture': t} for d in ('north', 'south', 'east', 'west', 'up', 'down')}


def loot(name):
    dump(os.path.join(DATA, 'loot_table/blocks', name + '.json'),
         {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'mmmo:' + name}],
                                                'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})


def facing_states(name, model):
    rot = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
    dump(os.path.join(ASSETS, 'blockstates', name + '.json'),
         {'variants': {'facing=%s' % f: ({'model': model, 'y': r} if r else {'model': model}) for f, r in rot.items()}})


def models():
    for line in STATIONS:
        name = 'home_%s_station' % line
        dump(os.path.join(ASSETS, 'blockstates', name + '.json'), {'variants': {'': {'model': 'mmmo:block/%s_station' % line}}})
        dump(os.path.join(ASSETS, 'models/item', name + '.json'), {'parent': 'mmmo:block/%s_station' % line})
        loot(name)
    # 植木鉢(段 0 = 土だけ、1 = 芽、2 = 茂って採れる)
    pot = {'pot': 'minecraft:block/terracotta', 'soil': 'minecraft:block/rooted_dirt', 'particle': 'minecraft:block/terracotta'}
    base = [{'from': [1, 0, 1], 'to': [15, 7, 15], 'faces': {**faces('#pot'), 'up': {'texture': '#soil'}}},
            {'from': [0.5, 6, 0.5], 'to': [15.5, 8, 15.5], 'faces': {**faces('#pot'), 'up': {'texture': '#soil', 'cullface': None}}}]
    for f in base[1]['faces'].values():
        f.pop('cullface', None)

    def cross(tex):
        return [{'from': [2, 7, 8], 'to': [14, 19, 8], 'shade': False, 'rotation': {'origin': [8, 8, 8], 'axis': 'y', 'angle': 45, 'rescale': True},
                 'faces': {'north': {'texture': tex}, 'south': {'texture': tex}}},
                {'from': [8, 7, 2], 'to': [8, 19, 14], 'shade': False, 'rotation': {'origin': [8, 8, 8], 'axis': 'y', 'angle': 45, 'rescale': True},
                 'faces': {'east': {'texture': tex}, 'west': {'texture': tex}}}]
    stages = {0: ([], {}), 1: (cross('#plant'), {'plant': 'minecraft:block/sweet_berry_bush_stage0'}),
              2: (cross('#plant'), {'plant': 'minecraft:block/sweet_berry_bush_stage3'})}
    for st, (extra, tex) in stages.items():
        dump(os.path.join(ASSETS, 'models/block', 'herb_planter_%d.json' % st),
             {'parent': 'minecraft:block/block', 'ambientocclusion': False, 'render_type': 'minecraft:cutout', 'textures': {**pot, **tex}, 'elements': base + extra})
    dump(os.path.join(ASSETS, 'blockstates/herb_planter.json'), {'variants': {'stage=%d' % s: {'model': 'mmmo:block/herb_planter_%d' % s} for s in stages}})
    dump(os.path.join(ASSETS, 'models/item/herb_planter.json'), {'parent': 'mmmo:block/herb_planter_2'})
    loot('herb_planter')
    # 郵便受け(柱と箱と赤い旗)
    mb = {'parent': 'minecraft:block/block', 'textures': {'post': 'minecraft:block/spruce_log', 'box': 'minecraft:block/dark_oak_planks',
                                                          'flag': 'minecraft:block/red_wool', 'slot': 'minecraft:block/black_wool', 'particle': 'minecraft:block/dark_oak_planks'},
          'elements': [{'from': [7, 0, 7], 'to': [9, 9, 9], 'faces': faces('#post')},
                       {'from': [4, 9, 3], 'to': [12, 15, 13], 'faces': faces('#box')},
                       {'from': [5, 13, 2.9], 'to': [11, 14, 3], 'faces': faces('#slot')},
                       {'from': [12, 11, 9], 'to': [12.5, 16, 10], 'faces': faces('#flag')},
                       {'from': [12, 14, 10], 'to': [12.5, 16, 12], 'faces': faces('#flag')}]}
    dump(os.path.join(ASSETS, 'models/block/mailbox.json'), mb)
    facing_states('mailbox', 'mmmo:block/mailbox')
    dump(os.path.join(ASSETS, 'models/item/mailbox.json'), {'parent': 'mmmo:block/mailbox'})
    loot('mailbox')
    # 組み替え台(台座・柱・肩の横木・腰の横木)
    ls = {'parent': 'minecraft:block/block', 'textures': {'wood': 'minecraft:block/dark_oak_planks', 'post': 'minecraft:block/stripped_dark_oak_log',
                                                          'cloth': 'minecraft:block/blue_wool', 'particle': 'minecraft:block/dark_oak_planks'},
          'elements': [{'from': [2, 0, 2], 'to': [14, 2, 14], 'faces': faces('#wood')},
                       {'from': [7, 2, 7], 'to': [9, 16, 9], 'faces': faces('#post')},
                       {'from': [2, 13, 7], 'to': [14, 15, 9], 'faces': faces('#post')},
                       {'from': [4, 7, 7], 'to': [12, 8.5, 9], 'faces': faces('#post')},
                       {'from': [4.5, 8.5, 6.5], 'to': [11.5, 13, 9.5], 'faces': faces('#cloth')}]}
    dump(os.path.join(ASSETS, 'models/block/loadout_stand.json'), ls)
    facing_states('loadout_stand', 'mmmo:block/loadout_stand')
    dump(os.path.join(ASSETS, 'models/item/loadout_stand.json'), {'parent': 'mmmo:block/loadout_stand'})
    loot('loadout_stand')


def icons(lang):
    from PIL import Image
    os.makedirs(PREVIEW, exist_ok=True)
    sheet = Image.new('RGBA', ((len(SEEDS) + 1) * 72, 72), (40, 40, 48, 255))
    imgs = []
    for node, (name, color) in SEEDS.items():
        img = ipix.sprite('\n'.join(SEED_GRID), {'a': (ipix.ramp('a07850'), 'flat', -0.3), 'b': (ipix.ramp(color), 'flat', 0.6)}, seed=3, fill=10)
        img.save(os.path.join(ASSETS, 'textures/item', 'seed_%s.png' % node))
        dump(os.path.join(ASSETS, 'models/item', 'seed_%s.json' % node), {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mmmo:item/seed_' + node}})
        lang['item.mmmo.seed_' + node] = name + 'の種'
        imgs.append(img)
    key = ipix.sprite('\n'.join(KEY_GRID), {'a': (ipix.ramp('d8b050'), 'flat', -0.2), 'b': (ipix.ramp('f0e0a0'), 'flat', 0.8)}, seed=5, fill=13)
    key.save(os.path.join(ASSETS, 'textures/item/house_key.png'))
    dump(os.path.join(ASSETS, 'models/item/house_key.json'), {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mmmo:item/house_key'}})
    imgs.append(key)
    for k, img in enumerate(imgs):
        big = img.resize((64, 64), Image.NEAREST)
        sheet.paste(big, (k * 72 + 4, 4), big)
    sheet.save(os.path.join(PREVIEW, 'house_gear.png'))


TEXT = {
    'block.mmmo.herb_planter': '植木鉢の畑',
    'block.mmmo.mailbox': '郵便受け',
    'block.mmmo.loadout_stand': '装備の組み替え台',
    'item.mmmo.house_key': '家の鍵',
    'item.mmmo.house_key.desc': '持って %s 秒じっとしていると、自分の家へ帰る。クールタイム %s 分。戦闘中・ダンジョンの中では使えない。',
    'mmmo.house_key.arrived': 'わが家に帰ってきた。',
    'mmmo.house_key.no_house': '帰る家が無い。',
    'mmmo.house_key.not_world': 'ここからは帰れない。',
    'mmmo.house_key.busy': '今は使えない。',
    'mmmo.house_key.combat': '戦いの最中は使えない。',
    'mmmo.house_key.no_room': '家の中に立てる所が無い。',
    'mmmo.house_key.have': '家の鍵はもう持っている。',
    'mmmo.house_key.given': '家の鍵を受け取った。',
    'mmmo.house.not_yours': '自分の家の中でしか使えない。',
    'mmmo.seed.desc': '家の植木鉢の畑に植えると「%s」が育つ。',
    'mmmo.seed.found': '%s を見つけた。家の植木鉢の畑に植えられる。',
    'mmmo.planter.planted': '%s を植えた。約 %s 分で採れる。',
    'mmmo.planter.growing': '育っている。あと約 %s 分。',
    'mmmo.planter.empty': '草の種を持って右クリックで植える。',
    'mmmo.planter.taken': 'もう植えてある(しゃがんで右クリックで抜く)。',
    'mmmo.mail.sent': '持ちきれない %s ×%s を郵便受けへ送った。',
    'mmmo.mail.collected': '郵便を受け取った。',
    'mmmo.mail.empty': '郵便は届いていない。',
    'mmmo.mail.left': '持ち物がいっぱいで %s 件が郵便受けに残っている。',
    'mmmo.mail.waiting': '郵便受けに %s 件届いている(家の郵便受けで受け取る)。',
    'mmmo.loadout.swap': '着替える',
    'mmmo.loadout.set': '組 %s',
    'mmmo.loadout.empty': '(空き)',
    'mmmo.loadout.hint': '「着替える」で今の装備とその組を入れ替える',
    'mmmo.loadout.swapped': '組 %s に着替えた。',
}


def main():
    with open(LANG, encoding='utf-8') as f:
        lang = json.load(f)
    models()
    icons(lang)
    for line, name in STATIONS.items():
        lang['block.mmmo.home_%s_station' % line] = name
    lang.update(TEXT)
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('house gear ok')


if __name__ == '__main__':
    main()
    # 書いたアイテムの絵を手順どおりに塗り直す(tools/item_paint.py。2026-11-17)
    import item_paint
    item_paint.main([])
