"""灰の王冠(灰に沈む王のレイドを呼ぶ物。2026-12-10)の形を書く。絵はバニラの物を使う(新しい絵は無い)。

python3 tools/gen_ash_crown.py
  assets/mmmo/blockstates/ash_crown.json   1 つの形
  assets/mmmo/models/block/ash_crown.json  黒い布の座布団・金の縁・金の冠の帯と歯(北東の歯が 1 つ折れている)・炎の宝石・中に積もった灰
"""
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')

GOLD, CLOTH, TRIM, GEM, ASH, RAW = 'minecraft:block/gold_block', 'minecraft:block/black_wool', 'minecraft:block/gilded_blackstone', \
    'minecraft:block/magma', 'minecraft:block/light_gray_concrete_powder', 'minecraft:block/raw_gold_block'


def box(f, t, tex, shade=True):
    faces = {d: {'texture': '#' + tex} for d in ('north', 'south', 'east', 'west', 'up', 'down')}
    e = {'from': list(f), 'to': list(t), 'faces': faces}
    if not shade:
        e['shade'] = False
    return e


def crown():
    el = []
    # 座布団(黒い布)と金の縁
    el.append(box((1, 0, 1), (15, 2, 15), 'trim'))
    el.append(box((2, 2, 2), (14, 4, 14), 'cloth'))
    # 冠の帯(4 面。厚み 1)
    lo, hi, y0, y1 = 4, 12, 4, 7
    el.append(box((lo, y0, lo), (hi, y1, lo + 1), 'gold'))
    el.append(box((lo, y0, hi - 1), (hi, y1, hi), 'gold'))
    el.append(box((lo, y0, lo + 1), (lo + 1, y1, hi - 1), 'gold'))
    el.append(box((hi - 1, y0, lo + 1), (hi, y1, hi - 1), 'gold'))
    # 歯(四隅と各面の真ん中。北東の角の歯は折れて短い)
    for (x, z, top) in [(lo, lo, 10), (hi - 1, lo, 8), (lo, hi - 1, 10), (hi - 1, hi - 1, 10)]:
        el.append(box((x, y1, z), (x + 1, top, z + 1), 'raw'))
    for (f, t) in [((7.5, y1, lo), (8.5, 11, lo + 1)), ((7.5, y1, hi - 1), (8.5, 11, hi)), ((lo, y1, 7.5), (lo + 1, 11, 8.5)), ((hi - 1, y1, 7.5), (hi, 11, 8.5))]:
        el.append(box(f, t, 'gold'))
    # 炎の宝石(各面の真ん中。光って見えるよう陰を付けない)
    for (f, t) in [((7, 5, lo - 0.3), (9, 6.5, lo)), ((7, 5, hi), (9, 6.5, hi + 0.3)), ((lo - 0.3, 5, 7), (lo, 6.5, 9)), ((hi, 5, 7), (hi + 0.3, 6.5, 9))]:
        el.append(box(f, t, 'gem', shade=False))
    # 冠の中に積もった灰
    el.append(box((lo + 1, 4, lo + 1), (hi - 1, 5, hi - 1), 'ash'))
    return {'parent': 'minecraft:block/block', 'ambientocclusion': False,
            'textures': {'particle': GOLD, 'gold': GOLD, 'cloth': CLOTH, 'trim': TRIM, 'gem': GEM, 'ash': ASH, 'raw': RAW},
            'elements': el}


def main():
    os.makedirs(os.path.join(ASSETS, 'models/block'), exist_ok=True)
    with open(os.path.join(ASSETS, 'blockstates/ash_crown.json'), 'w') as f:
        json.dump({'variants': {'': {'model': 'mmmo:block/ash_crown'}}}, f, indent=2)
        f.write('\n')
    with open(os.path.join(ASSETS, 'models/block/ash_crown.json'), 'w') as f:
        json.dump(crown(), f, indent=2)
        f.write('\n')
    print('ash_crown: blockstates と models/block を書いた')


if __name__ == '__main__':
    main()
