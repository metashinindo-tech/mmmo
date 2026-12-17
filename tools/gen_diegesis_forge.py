#!/usr/bin/env python3
"""鍛冶の台を Diegesis(任意)で遊ぶ時の 3D の場面: 模型・絵・場面の JSON。python3 tools/gen_diegesis_forge.py

出力:
  assets/mmmo/models/diegesis/forge/*.json     模型(Blockbench の Java Block 形式。原点の真ん中 x=8,z=8、底 y=0)
  assets/mmmo/textures/block/diegesis/forge_*.png
  assets/mmmo/diegesis/scenes/smithing.json    場面(北向きの台、1 ブロック = 16 画素、+X が画面の左)
確かめ: tools/preview/diegesis_forge.png(絵)
台(鍛冶台の形)は場面の間だけ隠し、石の台・金床・炉・ふいご・水と油の桶・槌を出す(弓は木の作業台と小刀)。
鉄(弓は木)の各マスは手元の code が形を作る(client/diegesis/ForgeBehavior。長さ = 2D の柱の高さ、金の線 = 狙い)。
色は forge_sheet の色見本(4×4 の 16 色)を UV で選ぶ。配置の数は ForgeBehavior の定数と揃える。依頼者の指示 2026-12-12「次へ」→ 鍛冶。
"""
import json
import os

import numpy as np
from PIL import Image

import stable_png  # noqa: F401  画素が同じ PNG は書き直さない
from gen_diegesis_cook import box, hash2, grid

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo')
MODELS = os.path.join(RES, 'models/diegesis/forge')
TEX = os.path.join(RES, 'textures/block/diegesis')
SCENE = os.path.join(RES, 'diegesis/scenes/smithing.json')
PREVIEW = os.path.join(HERE, 'preview', 'diegesis_forge.png')

# 色見本(4×4。番号 = 行 × 4 + 列)。ForgeBehavior の SW_* と揃える
SWATCHES = [
    (60, 58, 62), (110, 40, 30), (190, 50, 30), (230, 110, 40),      # 0 冷えた鉄・1 暗い赤・2 赤・3 橙
    (250, 190, 70), (255, 245, 210), (240, 192, 64), (255, 255, 255),  # 4 黄・5 白(焼ける)・6 金・7 白
    (226, 60, 50), (70, 70, 74), (176, 132, 84), (120, 84, 50),       # 8 赤(ひび)・9 ひびの黒・10 木・11 濃い木
    (80, 190, 80), (140, 110, 70), (200, 160, 110), (40, 40, 40),     # 12 緑・13 節・14 明るい木・15 黒
]


def model(textures, elements):
    t = dict(textures)
    t.setdefault('particle', textures['0'])
    return {'textures': t, 'elements': elements}


# ---- 絵

def tex_sheet():
    img = np.zeros((16, 16, 3))
    xs, ys = grid()
    for k, c in enumerate(SWATCHES):
        r, q = divmod(k, 4)
        n = 0.92 + 0.08 * hash2(xs[r * 4:r * 4 + 4, q * 4:q * 4 + 4], ys[r * 4:r * 4 + 4, q * 4:q * 4 + 4], 80 + k)
        img[r * 4:r * 4 + 4, q * 4:q * 4 + 4] = np.array(c)[None, None, :] * n[..., None]
    return img


def tex_coal():
    """炭の床: 黒い塊と赤く光る隙間(場面で光らせる)。"""
    xs, ys = grid()
    n = hash2(xs // 2, ys // 2, 91)
    hot = hash2(xs, ys, 92)
    v = np.where(n > 0.55, 30 + 30 * hot, 160 + 90 * hot)
    return np.stack([v, v * np.where(n > 0.55, 1, 0.45), v * np.where(n > 0.55, 1, 0.15)], -1)


TEXTURES = {'forge_sheet': tex_sheet, 'forge_coal': tex_coal}


# ---- 模型

def m_base():
    """石の台(高さ 8)。"""
    return model({'0': 'minecraft:block/polished_blackstone', '1': 'minecraft:block/polished_blackstone_bricks'},
                 [box([0, 0, 0], [16, 7, 16], '#1'), box([0, 7, 0], [16, 8, 16])])


def m_anvil():
    """金床: 脚・腰・天板(10 × 5.5、高さ 5)と角。"""
    e = [box([3, 0, 1.5], [11, 1.2, 6.5]), box([5, 1.2, 2.5], [9, 3.4, 5.5]), box([1, 3.4, 1.2], [13, 5, 6.8]),
         box([13, 3.8, 2.6], [15, 4.8, 5.4]), box([15, 4.0, 3.2], [16, 4.6, 4.8])]
    return model({'0': 'minecraft:block/anvil'}, e)


def m_bench():
    """木の作業台(弓を削る。天板は金床と同じ高さ)。"""
    e = [box([1, 3.6, 1.2], [13, 5, 6.8]), box([1.5, 0, 1.6], [2.5, 3.6, 2.6], '#1'), box([11.5, 0, 1.6], [12.5, 3.6, 2.6], '#1'),
         box([1.5, 0, 5.4], [2.5, 3.6, 6.4], '#1'), box([11.5, 0, 5.4], [12.5, 3.6, 6.4], '#1')]
    return model({'0': 'minecraft:block/oak_planks', '1': 'minecraft:block/oak_log'}, e)


def m_furnace():
    """炉: 煉瓦の箱(6 × 7、高さ 6)と前の口。炭の床は場面の別の模型。"""
    e = [box([5, 0, 4.5], [11, 6, 5.2]),                       # 奥の壁
         box([5, 0, 5.2], [5.8, 6, 11.5]), box([10.2, 0, 5.2], [11, 6, 11.5]),   # 横の壁
         box([5.8, 0, 5.2], [10.2, 2.6, 11.5]),                # 床
         box([5, 6, 4.5], [11, 6.8, 11.5]),                    # 天井
         box([5.8, 2.6, 10.8], [10.2, 3.1, 11.5])]             # 口の縁
    return model({'0': 'minecraft:block/bricks'}, e)


def m_coal():
    return model({'0': 'mmmo:block/diegesis/forge_coal'}, [box([6, 0, 5.4], [10, 0.6, 10.8])])


def m_bellows():
    """ふいご: 革の袋と木の板と口。"""
    e = [box([6, 0, 6], [10, 0.5, 10], '#1'), box([6.3, 0.5, 6.3], [9.7, 2.2, 9.7]), box([6, 2.2, 6], [10, 2.7, 10], '#1'),
         box([7.6, 0.8, 3.6], [8.4, 1.5, 6.3], '#2'), box([7.2, 2.7, 9.2], [8.8, 3.1, 11.5], '#1')]
    return model({'0': 'minecraft:block/brown_wool', '1': 'minecraft:block/spruce_planks', '2': 'minecraft:block/iron_block'}, e)


TUB_IN = 1.5     # 桶の内側の半分の幅


def m_tub():
    """桶: 木の桶(内側 3 × 3、高さ 3)。液は場面の tank。"""
    a, b, h = 8 - TUB_IN, 8 + TUB_IN, 3.0
    e = [box([a - 0.5, 0, a - 0.5], [b + 0.5, 0.4, b + 0.5]),
         box([a - 0.5, 0, a - 0.5], [b + 0.5, h, a]), box([a - 0.5, 0, b], [b + 0.5, h, b + 0.5]),
         box([a - 0.5, 0, a], [a, h, b]), box([b, 0, a], [b + 0.5, h, b]),
         ]
    for y0, y1 in ((1.0, 1.4), (2.2, 2.5)):   # 鉄の箍(外周だけ。中の液を隠さない)
        e += [box([a - 0.6, y0, a - 0.6], [b + 0.6, y1, a - 0.5], '#1'), box([a - 0.6, y0, b + 0.5], [b + 0.6, y1, b + 0.6], '#1'),
              box([a - 0.6, y0, a - 0.5], [a - 0.5, y1, b + 0.5], '#1'), box([b + 0.5, y0, a - 0.5], [b + 0.6, y1, b + 0.5], '#1')]
    return model({'0': 'minecraft:block/spruce_planks', '1': 'minecraft:block/iron_block'}, e)


def m_hammer():
    """槌: 柄(+X へ)と頭。原点 = 頭の下の真ん中。"""
    e = [box([7.3, 0, 7.2], [8.7, 1.4, 8.8], '#1'), box([8.7, 0.45, 7.75], [13.5, 0.95, 8.25])]
    return model({'0': 'minecraft:block/dark_oak_log', '1': 'minecraft:block/iron_block'}, e)


def m_knife():
    """小刀: 刃と柄。原点 = 刃先の下。"""
    e = [box([7.8, 0, 7.6], [8.2, 0.9, 10.4], '#1'), box([7.75, 0, 10.4], [8.25, 0.7, 12.8])]
    return model({'0': 'minecraft:block/dark_oak_log', '1': 'minecraft:block/iron_block'}, e)


MODELS_ALL = {
    'base': m_base, 'anvil': m_anvil, 'bench': m_bench, 'furnace': m_furnace, 'coal': m_coal,
    'bellows': m_bellows, 'tub': m_tub, 'hammer': m_hammer, 'knife': m_knife,
}

# ---- 場面

BASE_TOP = 8.0
ANVIL = [9.0, BASE_TOP, 8.0]          # 金床の置き場(天板は x 2〜14・z 1.2〜6.8)
ANVIL_TOP = BASE_TOP + 5.0
BLADE = [12.0, ANVIL_TOP, 6.8]        # 鉄の形の原点(天板の奥。マス 0 が画面の左で -X へ並び、長さは手前 -Z へ伸びる)
FURNACE = [12.0, BASE_TOP, 12.4]      # 炉(奥の左。口を手前へ向けるので 180° 回す)
BELLOWS = [15.0, BASE_TOP, 7.6]
WATER = [6.6, BASE_TOP, 12.2]
OIL = [2.6, BASE_TOP, 12.2]
HAMMER_REST = [3.0, BASE_TOP, 8.6]   # 槌と小刀を置く所(金床の奥の台の上)
MAX_CELLS = 9
CELL_W = 10.0 / MAX_CELLS


def scene():
    cx, cy, cz = BLADE
    nodes = [
        {'id': 'base', 'pos': [8, 0, 8], 'visual': {'model': 'mmmo:diegesis/forge/base'}, 'pickable': False},
        {'id': 'anvil', 'pos': ANVIL, 'visual': {'model': 'mmmo:diegesis/forge/anvil'}, 'pickable': False},
        {'id': 'bench', 'pos': ANVIL, 'hidden': True, 'visual': {'model': 'mmmo:diegesis/forge/bench'}, 'pickable': False},
        {'id': 'furnace', 'pos': FURNACE, 'rotation': [0, 180, 0], 'visual': {'model': 'mmmo:diegesis/forge/furnace'},
         'collider': {'from': [-3, 0, -3.5], 'to': [3, 7, 3.5]}, 'tooltip': 'mmmo.forge3d.furnace'},
        {'id': 'coal', 'pos': [FURNACE[0], BASE_TOP + 2.6, FURNACE[2]], 'rotation': [0, 180, 0], 'visual': {'model': 'mmmo:diegesis/forge/coal', 'emissive': True}, 'pickable': False},
        {'id': 'fire', 'pos': [FURNACE[0], BASE_TOP + 3.2, FURNACE[2] - 0.5], 'pickable': False,
         'emitter': {'particle': 'diegesis:flame', 'rate': 10, 'spread': 1.8, 'velocity': [0, 2.5, 0], 'scale': 1.6},
         'light': {'level': 10, 'radius': 14, 'color': '#70FF8A30', 'flicker': 0.35}},
        {'id': 'bellows', 'pos': BELLOWS, 'scale': 0.8, 'visual': {'model': 'mmmo:diegesis/forge/bellows'},
         'collider': {'from': [-2.2, 0, -2.2], 'to': [2.2, 3.4, 2.2]}, 'tooltip': 'mmmo.forge3d.bellows'},
        {'id': 'water', 'pos': WATER, 'visual': {'model': 'mmmo:diegesis/forge/tub'},
         'tank': {'tank': 'water', 'inner': {'from': [-TUB_IN, 0.4, -TUB_IN], 'to': [TUB_IN, 2.8, TUB_IN]}},
         'collider': {'from': [-2.1, 0, -2.1], 'to': [2.1, 3.2, 2.1]}, 'tooltip': 'mmmo.forge3d.water'},
        {'id': 'oil', 'pos': OIL, 'visual': {'model': 'mmmo:diegesis/forge/tub'},
         'tank': {'tank': 'oil', 'inner': {'from': [-TUB_IN, 0.4, -TUB_IN], 'to': [TUB_IN, 2.8, TUB_IN]}},
         'collider': {'from': [-2.1, 0, -2.1], 'to': [2.1, 3.2, 2.1]}, 'tooltip': 'mmmo.forge3d.oil'},
        {'id': 'steam', 'pos': [WATER[0], BASE_TOP + 3.2, WATER[2]], 'pickable': False,
         'emitter': {'particle': 'diegesis:steam', 'rate': 0, 'spread': 1.2, 'velocity': [0, 4, 0], 'scale': 1.6}},
        {'id': 'blade', 'pos': BLADE, 'pickable': False},
        {'id': 'marks', 'pos': BLADE, 'pickable': False},
        {'id': 'hammer', 'pos': HAMMER_REST, 'visual': {'model': 'mmmo:diegesis/forge/hammer'}, 'pickable': False},
        {'id': 'knife', 'pos': HAMMER_REST, 'hidden': True, 'visual': {'model': 'mmmo:diegesis/forge/knife'}, 'pickable': False},
        {'id': 'glow', 'pos': [7, ANVIL_TOP + 2, 4], 'pickable': False, 'light': {'level': 0, 'radius': 10, 'color': '#60FFA040', 'flicker': 0.1}},
    ]
    for i in range(MAX_CELLS):
        x = cx - (i + 0.5) * CELL_W
        nodes.append({'id': f'cell_{i}', 'pos': [round(x, 3), cy, cz], 'hidden': True,
                      'collider': {'from': [round(-CELL_W / 2, 3), -0.2, -6.2], 'to': [round(CELL_W / 2, 3), 1.6, 0.2]}})
    return {
        '$comment': 'tools/gen_diegesis_forge.py が書く。手で直さない',
        'camera': {'position': [8, 30, -6.5], 'target': [8, 11, 7.5], 'fov': 48},
        'idle_visible': False,
        'work_plane': ANVIL_TOP,
        'interface': {'inventory_panel': False, 'hover_outline': True},
        'nodes': nodes,
    }


def main():
    for d in (MODELS, TEX, os.path.dirname(SCENE), os.path.dirname(PREVIEW)):
        os.makedirs(d, exist_ok=True)
    tiles = []
    for name, fn in TEXTURES.items():
        img = Image.fromarray(np.clip(fn(), 0, 255).astype(np.uint8), 'RGB')
        img.save(os.path.join(TEX, name + '.png'))
        tiles.append(img.resize((128, 128), Image.NEAREST))
    for name, fn in MODELS_ALL.items():
        with open(os.path.join(MODELS, name + '.json'), 'w', encoding='utf-8') as f:
            json.dump(fn(), f, ensure_ascii=False, indent=1)
            f.write('\n')
    with open(SCENE, 'w', encoding='utf-8') as f:
        json.dump(scene(), f, ensure_ascii=False, indent=1)
        f.write('\n')
    sheet = Image.new('RGB', (136 * len(tiles), 136), (30, 30, 30))
    for k, t in enumerate(tiles):
        sheet.paste(t, (4 + 136 * k, 4))
    sheet.save(PREVIEW)
    print('ok', len(TEXTURES), 'textures', len(MODELS_ALL), 'models')


if __name__ == '__main__':
    main()
