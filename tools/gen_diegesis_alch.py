#!/usr/bin/env python3
"""調合の台を Diegesis(任意)で遊ぶ時の 3D の場面「層を積む」: 模型・絵・場面の JSON。python3 tools/gen_diegesis_alch.py

出力:
  assets/mmmo/models/diegesis/alch/*.json      模型(Blockbench の Java Block 形式。原点の真ん中 x=8,z=8、底 y=0)
  assets/mmmo/textures/block/diegesis/alch_mix.png   液の色見本(16×16)。左上の 15×15 = 混ざった色(横 = 赤の割合、縦 = 青の割合、
                                                    残りが黄。AlchGame.ryb と同じ)。右の列 = 白・金・緑・赤(線と印)
  assets/mmmo/diegesis/scenes/alchemy.json     場面(北向きの台、1 ブロック = 16 画素、+X が画面の左)
確かめ: tools/preview/diegesis_alch.png(絵)
台(醸造台の形)は場面の間だけ隠し、作業台・自分の筒(まん中)・見本の筒(左)・小瓶 3 本(手前)・捨て壺(右)を出す。
筒の中の層は手元の code が作る(client/diegesis/AlchBehavior。筒の高さ TUBE_H = フラスコの量 100)。
配置の数は AlchBehavior の定数と揃える。依頼者の指示 2026-12-13「調合のミニゲーム考え直さないか」→「層を積む」(初見でも分かりやすく)。
"""
import json
import os

import numpy as np
from PIL import Image

import stable_png  # noqa: F401  画素が同じ PNG は書き直さない
from gen_diegesis_cook import box

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo')
MODELS = os.path.join(RES, 'models/diegesis/alch')
TEX = os.path.join(RES, 'textures/block/diegesis')
SCENE = os.path.join(RES, 'diegesis/scenes/alchemy.json')
PREVIEW = os.path.join(HERE, 'preview', 'diegesis_alch.png')

# 前の作り(水盤の地図)の模型と絵。作り直しで使わなくなったので消す
OLD_MODELS = ['basin', 'bead', 'cross', 'jug', 'murk', 'ring', 'rod', 'sigil']
OLD_TEX = ['alch_glow', 'alch_murk']


def model(textures, elements):
    t = dict(textures)
    t.setdefault('particle', textures['0'])
    return {'textures': t, 'elements': elements}


# ---- 絵: 液の色(RYB → RGB。AlchGame.ryb と同じ角の色)

CORNER = [(1, 1, 1), (1, 0, 0), (1, 1, 0), (1, 0.5, 0), (0.163, 0.373, 0.6), (0.5, 0, 0.5), (0, 0.66, 0.2), (0.2, 0.094, 0)]
MIX_N = 15                     # 混ざった色の升の数(縦横)
SPECIAL = [(255, 255, 255), (240, 192, 64), (96, 224, 96), (255, 64, 48)]   # 右の列: 白・金・緑・赤


def ryb(r, y, b):
    out = []
    for ch in range(3):
        c000, c100, c010, c110, c001, c101, c011, c111 = [CORNER[k][ch] for k in range(8)]
        x00 = c000 * (1 - r) + c100 * r
        x10 = c010 * (1 - r) + c110 * r
        x01 = c001 * (1 - r) + c101 * r
        x11 = c011 * (1 - r) + c111 * r
        y0 = x00 * (1 - y) + x10 * y
        y1 = x01 * (1 - y) + x11 * y
        out.append(round(max(0, min(1, y0 * (1 - b) + y1 * b)) * 255))
    return out


def tex_mix():
    img = np.zeros((16, 16, 3), np.uint8)
    for j in range(MIX_N):          # 縦 = 青の割合
        for i in range(MIX_N):      # 横 = 赤の割合
            r, b = i / (MIX_N - 1), j / (MIX_N - 1)
            if r + b > 1:
                s = r + b
                r, b = r / s, b / s
            y = max(0.0, 1 - r - b)
            m = max(r, y, b)
            img[j, i] = ryb(r / m, y / m, b / m)
    for k, c in enumerate(SPECIAL):
        img[k, 15] = c
    img[MIX_N, :] = (40, 40, 40)
    return img


TEXTURES = {'alch_mix': tex_mix}

# ---- 模型

TABLE_TOP = 8.0
TUBE_IN = 1.6          # 筒の内側の半分の幅
TUBE_FLOOR = 0.6       # 筒の底の上面(模型の y)
TUBE_H = 10.0          # 液の入る高さ(= フラスコの量 100)


def m_table():
    """作業台: 濃い木の天板と脚。"""
    e = [box([0, 6.5, 0], [16, 8, 16]),
         box([0.5, 0, 0.5], [2, 6.5, 2], '#1'), box([14, 0, 0.5], [15.5, 6.5, 2], '#1'),
         box([0.5, 0, 14], [2, 6.5, 15.5], '#1'), box([14, 0, 14], [15.5, 6.5, 15.5], '#1'),
         box([1, 2, 1.2], [15, 3, 1.8], '#1')]
    return model({'0': 'minecraft:block/dark_oak_planks', '1': 'minecraft:block/dark_oak_log'}, e)


def m_tube():
    """筒: 木の台・ガラスの 4 枚の壁・口の縁(液の層は手元の code が中に作る)。"""
    a, b, t = 8 - TUBE_IN, 8 + TUBE_IN, 0.25
    top = TUBE_FLOOR + TUBE_H + 0.4
    e = [box([a - 0.8, 0, a - 0.8], [b + 0.8, TUBE_FLOOR, b + 0.8], '#1'),
         box([a - t, TUBE_FLOOR, b], [b + t, top, b + t]),
         box([a - t, TUBE_FLOOR, a], [a, top, b]), box([b, TUBE_FLOOR, a], [b + t, top, b]),
         box([a - t, TUBE_FLOOR, a - t], [b + t, top, a]),
         box([a - 0.4, top, a - 0.4], [b + 0.4, top + 0.3, a], '#1'), box([a - 0.4, top, b], [b + 0.4, top + 0.3, b + 0.4], '#1')]
    return model({'0': 'minecraft:block/white_stained_glass', '1': 'minecraft:block/spruce_planks'}, e)


FLASK_IN = {'from': [-0.9, 0.4, -0.9], 'to': [0.9, 3.2, 0.9]}


def m_flask():
    """小瓶: ガラスの胴と首、コルクの栓(液は場面の tank)。"""
    e = [box([7, 0, 7], [9, 3.4, 9]), box([7.5, 3.4, 7.5], [8.5, 4.6, 8.5]), box([7.4, 4.6, 7.4], [8.6, 5.3, 8.6], '#1')]
    return model({'0': 'minecraft:block/glass', '1': 'minecraft:block/stripped_oak_log'}, e)


WASTE_IN = {'from': [-1.6, 0.4, -1.6], 'to': [1.6, 2.8, 1.6]}


def m_waste():
    """捨て壺: 素焼きの壺(口が広い。中の液は場面の tank)。"""
    e = [box([6.2, 0, 6.2], [9.8, 0.4, 9.8]),
         box([6.2, 0.4, 6.2], [9.8, 2.8, 6.6]), box([6.2, 0.4, 9.4], [9.8, 2.8, 9.8]),
         box([6.2, 0.4, 6.6], [6.6, 2.8, 9.4]), box([9.4, 0.4, 6.6], [9.8, 2.8, 9.4]),
         box([5.8, 2.8, 5.8], [10.2, 3.4, 6.4], '#1'), box([5.8, 2.8, 9.6], [10.2, 3.4, 10.2], '#1'),
         box([5.8, 2.8, 6.4], [6.4, 3.4, 9.6], '#1'), box([9.6, 2.8, 6.4], [10.2, 3.4, 9.6], '#1')]
    return model({'0': 'minecraft:block/terracotta', '1': 'minecraft:block/brown_terracotta'}, e)


MODELS_ALL = {'table': m_table, 'tube': m_tube, 'flask': m_flask, 'waste': m_waste}

# ---- 場面

MINE = [7.0, TABLE_TOP, 10.0]      # 自分の筒(まん中)
SAMPLE = [11.8, TABLE_TOP, 10.0]   # 見本の筒(画面の左)
WASTE = [2.4, TABLE_TOP, 10.0]     # 捨て壺(画面の右)
FLASK_X = [12.0, 7.5, 3.0]         # 小瓶 1・2・3(手前の列。1 が画面の左)
FLASK_Z = 3.5


def scene():
    layer_y = TABLE_TOP + TUBE_FLOOR
    nodes = [
        {'id': 'table', 'pos': [8, 0, 8], 'visual': {'model': 'mmmo:diegesis/alch/table'}, 'pickable': False},
        {'id': 'mine_layers', 'pos': [MINE[0], layer_y, MINE[2]], 'pickable': False},
        {'id': 'sample_layers', 'pos': [SAMPLE[0], layer_y, SAMPLE[2]], 'pickable': False},
        {'id': 'marks', 'pos': [MINE[0], layer_y, MINE[2]], 'pickable': False},
        {'id': 'mine', 'pos': MINE, 'visual': {'model': 'mmmo:diegesis/alch/tube', 'glass': 0.6, 'double_sided': True}, 'pickable': False},
        {'id': 'sample', 'pos': SAMPLE, 'visual': {'model': 'mmmo:diegesis/alch/tube', 'glass': 0.6, 'double_sided': True}, 'pickable': False},
        {'id': 'waste', 'pos': WASTE, 'visual': {'model': 'mmmo:diegesis/alch/waste'},
         'tank': {'tank': 'brew', 'inner': WASTE_IN},
         'collider': {'from': [-2.4, 0, -2.4], 'to': [2.4, 3.6, 2.4]}, 'tooltip': 'mmmo.alch3d.waste'},
        {'id': 'glow', 'pos': [MINE[0], TABLE_TOP + 7, MINE[2] - 2], 'pickable': False,
         'light': {'level': 0, 'radius': 16, 'color': '#80FFFFFF', 'flicker': 0.05}},
        {'id': 'burner', 'pos': [MINE[0], TABLE_TOP + 0.2, MINE[2] - 2.2], 'pickable': False,
         'emitter': {'particle': 'diegesis:flame', 'rate': 0, 'spread': 0.8, 'velocity': [0, 1.2, 0], 'scale': 0.8}},
    ]
    for k in range(3):
        nodes.append({'id': f'flask_{k}', 'pos': [FLASK_X[k], TABLE_TOP, FLASK_Z],
                      'visual': {'model': 'mmmo:diegesis/alch/flask', 'glass': 0.8, 'double_sided': True},
                      'tank': {'tank': ['red', 'blue', 'yellow'][k], 'inner': FLASK_IN},
                      'collider': {'from': [-1.6, 0, -1.6], 'to': [1.6, 5.6, 1.6]}, 'tooltip': f'mmmo.alch3d.flask_{k}'})
    return {
        '$comment': 'tools/gen_diegesis_alch.py が書く。手で直さない',
        'camera': {'position': [7.4, 27, -12], 'target': [7.4, 12, 8], 'fov': 44},
        'idle_visible': False,
        'work_plane': TABLE_TOP,
        'interface': {'inventory_panel': False, 'hover_outline': True},
        'nodes': nodes,
    }


def main():
    for d in (MODELS, TEX, os.path.dirname(SCENE), os.path.dirname(PREVIEW)):
        os.makedirs(d, exist_ok=True)
    for name in OLD_MODELS:
        p = os.path.join(MODELS, name + '.json')
        if os.path.exists(p):
            os.remove(p)
    for name in OLD_TEX:
        p = os.path.join(TEX, name + '.png')
        if os.path.exists(p):
            os.remove(p)
    tiles = []
    for name, fn in TEXTURES.items():
        img = Image.fromarray(fn(), 'RGB')
        img.save(os.path.join(TEX, name + '.png'))
        tiles.append(img.resize((256, 256), Image.NEAREST))
    for name, fn in MODELS_ALL.items():
        with open(os.path.join(MODELS, name + '.json'), 'w', encoding='utf-8') as f:
            json.dump(fn(), f, ensure_ascii=False, indent=1)
            f.write('\n')
    with open(SCENE, 'w', encoding='utf-8') as f:
        json.dump(scene(), f, ensure_ascii=False, indent=1)
        f.write('\n')
    sheet = Image.new('RGB', (264 * len(tiles), 264), (30, 30, 30))
    for k, t in enumerate(tiles):
        sheet.paste(t, (4 + 264 * k, 4))
    sheet.save(PREVIEW)
    print('ok', len(TEXTURES), 'textures', len(MODELS_ALL), 'models')


if __name__ == '__main__':
    main()
