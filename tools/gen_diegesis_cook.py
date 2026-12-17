#!/usr/bin/env python3
"""料理の台を Diegesis(任意)で遊ぶ時の 3D の場面: 模型・絵・場面の JSON。python3 tools/gen_diegesis_cook.py

出力:
  assets/mmmo/models/diegesis/cook/*.json      模型(Blockbench の Java Block 形式。原点の真ん中 x=8,z=8、底 y=0)
  assets/mmmo/textures/block/diegesis/*.png    絵(16×16)。具は今の生肉・焼き肉の絵(minecraft:item/beef・cooked_beef)を寝かせて使う
  assets/mmmo/diegesis/scenes/cooking.json     場面(Diegesis の座標: 北向きの台、1 ブロック = 16 画素、+X が画面の左)
確かめ: tools/preview/diegesis_cook.png(絵)
配置の数(具の並び・鍋の内側・灰汁の高さ)は client/diegesis/CookBehavior の定数と揃える。依頼者の承認 2026-12-12(Diegesis の試作 案1)。
"""
import json
import os

import numpy as np
from PIL import Image

import stable_png  # noqa: F401  画素が同じ PNG は書き直さない

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo')
MODELS = os.path.join(RES, 'models/diegesis/cook')
TEX = os.path.join(RES, 'textures/block/diegesis')
SCENE = os.path.join(RES, 'diegesis/scenes/cooking.json')
PREVIEW = os.path.join(HERE, 'preview', 'diegesis_cook.png')


def hash2(x, y, seed):
    h = (np.asarray(x, np.int64) * 374761393 + np.asarray(y, np.int64) * 668265263 + seed * 144665) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0


def grid():
    ys, xs = np.mgrid[0:16, 0:16]
    return xs, ys


# ---- 絵

def tex_pan():
    """鉄の鍋: 暗い鉄に細かいむらと油の照り。"""
    xs, ys = grid()
    n = hash2(xs, ys, 11)
    v = 46 + 14 * n + 8 * hash2(xs // 2, ys // 2, 12)
    rgb = np.stack([v, v * 0.98, v * 0.95], -1)
    shine = (np.abs((xs + ys) - 12) < 1.5) & (hash2(xs, ys, 13) > 0.4)
    rgb[shine] += 26
    return rgb


def tex_scum():
    """灰汁: 茶がかった泡。"""
    xs, ys = grid()
    n = hash2(xs, ys, 31)
    bub = hash2(xs // 2, ys // 2, 32)
    v = 160 + 50 * n
    rgb = np.stack([v * 0.92, v * 0.80, v * 0.58], -1)
    rgb[bub > 0.8] = [236, 226, 200]
    return rgb


def tex_plate():
    """白い皿: 縁に青の線。"""
    xs, ys = grid()
    v = 228 + 14 * hash2(xs, ys, 41)
    rgb = np.stack([v, v, v * 0.98], -1)
    ring = (np.maximum(np.abs(xs - 7.5), np.abs(ys - 7.5)) > 6.0) & (np.maximum(np.abs(xs - 7.5), np.abs(ys - 7.5)) < 7.0)
    rgb[ring] = [70, 110, 170]
    return rgb


def tex_flame_ring():
    """火口の輪: 煤けた鉄。"""
    xs, ys = grid()
    v = 34 + 20 * hash2(xs, ys, 51)
    return np.stack([v * 1.05, v, v * 0.95], -1)


TEXTURES = {
    'cook_pan': tex_pan,
    'cook_scum': tex_scum,
    'cook_plate': tex_plate,
    'cook_burner': tex_flame_ring,
}


# ---- 模型

def box(fr, to, tex='#0', uv_scale=1.0):
    faces = {}
    for f in ('north', 'south', 'east', 'west', 'up', 'down'):
        if f in ('north', 'south'):
            u0, u1, v0, v1 = fr[0], to[0], 16 - to[1], 16 - fr[1]
        elif f in ('east', 'west'):
            u0, u1, v0, v1 = fr[2], to[2], 16 - to[1], 16 - fr[1]
        else:
            u0, u1, v0, v1 = fr[0], to[0], fr[2], to[2]
        uv = [max(0, min(16, round(c * uv_scale, 3))) for c in (u0, v0, u1, v1)]
        if uv[0] == uv[2]:
            uv[2] = min(16, uv[0] + 1)
        if uv[1] == uv[3]:
            uv[3] = min(16, uv[1] + 1)
        faces[f] = {'uv': uv, 'texture': tex}
    return {'from': [round(c, 3) for c in fr], 'to': [round(c, 3) for c in to], 'faces': faces}


def model(textures, elements):
    t = dict(textures)
    t['particle'] = textures['0']
    return {'textures': t, 'elements': elements}


def m_burner():
    """火口: 五徳の輪と十字の爪(高さ 1)。"""
    e = [box([3, 0, 3], [13, 0.6, 4]), box([3, 0, 12], [13, 0.6, 13]),
         box([3, 0, 4], [4, 0.6, 12]), box([12, 0, 4], [13, 0.6, 12])]
    for a, b in (([7.5, 0, 1.5], [8.5, 1, 5]), ([7.5, 0, 11], [8.5, 1, 14.5]),
                 ([1.5, 0, 7.5], [5, 1, 8.5]), ([11, 0, 7.5], [14.5, 1, 8.5])):
        e.append(box(a, b))
    return model({'0': 'mmmo:block/diegesis/cook_burner'}, e)


PAN_IN = (2.5, 13.5)     # 鍋の内側(模型の x・z)
PAN_FLOOR = 0.6          # 鍋の底の上面(模型の y)


def m_pan():
    """浅い鉄の鍋: 角を落とした底と低い縁、手前へ伸びる木の柄。"""
    a, b = PAN_IN
    e = [box([a, 0, a + 1], [b, PAN_FLOOR, b - 1]), box([a + 1, 0, a], [b - 1, PAN_FLOOR, a + 1]),
         box([a + 1, 0, b - 1], [b - 1, PAN_FLOOR, b])]
    h = 2.0
    e += [box([a + 1, 0, a - 0.6], [b - 1, h, a]), box([a + 1, 0, b], [b - 1, h, b + 0.6]),
          box([a - 0.6, 0, a + 1], [a, h, b - 1]), box([b, 0, a + 1], [b + 0.6, h, b - 1])]
    for cx, cz in ((a, a), (b - 1, a), (a, b - 1), (b - 1, b - 1)):   # 角の斜め
        e.append(box([cx, 0, cz], [cx + 1, h * 0.8, cz + 1]))
    e.append(box([7.4, 1.2, a - 3], [8.6, 1.8, a - 0.6], '#1'))     # 柄は手前(見る側)へ
    e.append(box([7.2, 1.3, a - 8.5], [8.8, 2.1, a - 3], '#1'))
    return model({'0': 'mmmo:block/diegesis/cook_pan', '1': 'minecraft:block/dark_oak_log'}, e)


PIECE_SIZE = 2.6        # 具の絵の大きさ(4 切れの時。画素)
PIECE_T = 0.35          # 具の厚みの半分
PIECE_SCALE = [round(PIECE_SIZE / 16, 4), round(PIECE_SIZE / 16, 4), 0.7]   # 絵(16 画素・厚み 1)を寝かせる前の倍率


def m_board():
    """まな板(焼けた具を上げる所)。"""
    return model({'0': 'minecraft:block/stripped_oak_log'},
                 [box([6.3, 0, 1.5], [9.7, 0.8, 14.5]), box([7.2, 0.1, 0.5], [8.8, 0.6, 1.5])])


def m_plate():
    """白い皿: 平らな底と少し上がった縁。"""
    e = [box([3.5, 0, 3.5], [12.5, 0.4, 12.5]),
         box([2.5, 0.2, 3], [13.5, 0.9, 3.8]), box([2.5, 0.2, 12.2], [13.5, 0.9, 13]),
         box([2.5, 0.2, 3.8], [3.3, 0.9, 12.2]), box([12.7, 0.2, 3.8], [13.5, 0.9, 12.2])]
    return model({'0': 'mmmo:block/diegesis/cook_plate'}, e)


POT_IN = (4.0, 12.0)     # 煮込み鍋の内側(模型の x・z)
POT_H = 7.0


def m_pot():
    """煮込み鍋: 厚い壁と底、両脇の取っ手。"""
    a, b = POT_IN
    e = [box([a, 0, a], [b, 1, b], '#1'),
         box([a - 1, 0, a - 1], [b + 1, POT_H, a]), box([a - 1, 0, b], [b + 1, POT_H, b + 1]),
         box([a - 1, 0, a], [a, POT_H, b]), box([b, 0, a], [b + 1, POT_H, b]),
         box([a - 2.2, 5, 7], [a - 1, 5.8, 9]), box([b + 1, 5, 7], [b + 2.2, 5.8, 9])]
    return model({'0': 'minecraft:block/cauldron_side', '1': 'minecraft:block/cauldron_inner'}, e)


def m_scum():
    """灰汁の泡の塊。"""
    return model({'0': 'mmmo:block/diegesis/cook_scum'},
                 [box([7, 0, 7], [9, 0.3, 9]), box([7.4, 0.2, 7.6], [8.4, 0.55, 8.6]), box([8.2, 0.1, 6.8], [8.9, 0.4, 7.5])])


MODELS_ALL = {
    'burner': m_burner, 'pan': m_pan, 'board': m_board,
    'plate': m_plate, 'pot': m_pot, 'scum': m_scum,
}


# ---- 場面

PAN_POS = [9.5, 17, 9]        # 鍋・煮込み鍋・皿の置き場(火口の上)
BOARD_POS = [2.2, 16, 8]
MAX_PIECES = 6
SCUM = 12


def scene():
    nodes = [
        {'id': 'burner', 'pos': [9.5, 16, 9], 'visual': {'model': 'mmmo:diegesis/cook/burner'}, 'pickable': False},
        {'id': 'flame', 'pos': [9.5, 16.1, 9], 'pickable': False,
         'emitter': {'particle': 'diegesis:flame', 'rate': 20, 'spread': 6.5, 'velocity': [0, 1, 0], 'scale': 1.8},
         'light': {'level': 10, 'radius': 14, 'color': '#60FF9A40', 'flicker': 0.3}},
        {'id': 'knob_base', 'pos': [14.3, 16, 1.6], 'scale': 0.3, 'pickable': False,
         'visual': {'model': 'diegesis:diegesis/control/knob_base'}},
        {'id': 'knob', 'pos': [14.3, 16, 1.6], 'scale': 0.3, 'visual': {'model': 'diegesis:diegesis/control/knob'},
         'collider': {'from': [-5, 0, -5], 'to': [5, 6, 5]}, 'tooltip': 'mmmo.cook3d.knob'},
        {'id': 'board', 'pos': BOARD_POS, 'visual': {'model': 'mmmo:diegesis/cook/board'},
         'collider': {'from': [-1.8, 0, -6.6], 'to': [1.8, 1.2, 6.6]}, 'tooltip': 'mmmo.cook3d.board'},
        {'id': 'pan', 'pos': PAN_POS, 'visual': {'model': 'mmmo:diegesis/cook/pan'},
         'collider': {'from': [-0.8, 1.2, -14], 'to': [0.8, 2.4, -5.5]}, 'tooltip': 'mmmo.cook3d.pan'},
        {'id': 'sizzle', 'pos': [9.5, 17.7, 9], 'pickable': False,
         'emitter': {'particle': 'diegesis:spark', 'rate': 0, 'spread': 4.5, 'velocity': [0, 6, 0], 'color': '#FFF0D070', 'scale': 0.8}},
        {'id': 'pot', 'pos': PAN_POS, 'hidden': True, 'visual': {'model': 'mmmo:diegesis/cook/pot'},
         'tank': {'tank': 'soup', 'inner': {'from': [-4, 1, -4], 'to': [4, POT_H - 0.6, 4]}, 'round': False, 'inset': 0.05},
         'emitter': {'particle': 'diegesis:bubble', 'rate': 0, 'in_liquid': True}},
        {'id': 'steam', 'pos': [9.5, 17 + POT_H, 9], 'pickable': False,
         'emitter': {'particle': 'diegesis:steam', 'rate': 0, 'spread': 3, 'velocity': [0, 4, 0], 'scale': 1.6}},
        {'id': 'plate', 'pos': PAN_POS, 'hidden': True, 'visual': {'model': 'mmmo:diegesis/cook/plate'},
         'collider': {'from': [-5.5, 0, -5], 'to': [5.5, 2, 5]}},
        {'id': 'dish', 'pos': [9.5, 17.5, 9], 'hidden': True, 'pickable': False, 'rotation': [0, 0, 0], 'scale': 0.7,
         'visual': {'item': 'minecraft:bowl'}},
    ]
    t, h = PIECE_T, PIECE_SIZE / 2
    for i in range(MAX_PIECES):
        look = {'pos': [0, 0, 0], 'rotation': [-90, 0, 0], 'scale': PIECE_SCALE, 'pickable': False}
        nodes.append({'id': f'piece_{i}', 'pos': [9.5, 17 + PAN_FLOOR + t, 9], 'hidden': True,
                      'collider': {'from': [-h, -t - 0.2, -h], 'to': [h, t + 0.2, h]},
                      'children': [dict(look, id=f'piece_{i}_raw', visual={'item': 'minecraft:beef', 'item_display': 'none', 'anchor': [8, 8, 8]}),
                                   dict(look, id=f'piece_{i}_ck', hidden=True,
                                        visual={'item': 'minecraft:cooked_beef', 'item_display': 'none', 'anchor': [8, 8, 8]})]})
        nodes.append({'id': f'smoke_{i}', 'pos': [9.5, 17 + PAN_FLOOR + 2 * PIECE_T, 9], 'pickable': False,
                      'emitter': {'particle': 'diegesis:smoke', 'rate': 0, 'spread': 0.5, 'velocity': [0, 3, 0], 'scale': 0.9}})
    surface = 17 + 1 + (POT_H - 0.6 - 1) * 0.75   # 汁の面(場面の y): 壺の底 + 中身 3/4
    for k in range(SCUM):
        nodes.append({'id': f'scum_{k}', 'pos': [9.5, round(surface, 2), 9], 'hidden': True,
                      'visual': {'model': 'mmmo:diegesis/cook/scum'},
                      'collider': {'from': [-1.3, -0.3, -1.3], 'to': [1.3, 0.8, 1.3]}, 'tooltip': 'mmmo.cook3d.scum'})
    return {
        '$comment': 'tools/gen_diegesis_cook.py が書く。手で直さない',
        'camera': {'position': [8, 37, -9], 'target': [8, 16.5, 8], 'fov': 50},
        'idle_visible': False,
        'work_plane': 17,
        'interface': {'inventory_panel': False, 'hover_outline': True},
        'captions': {'edge': 'top'},
        'nodes': nodes,
    }


def main():
    os.makedirs(MODELS, exist_ok=True)
    os.makedirs(TEX, exist_ok=True)
    os.makedirs(os.path.dirname(SCENE), exist_ok=True)
    os.makedirs(os.path.dirname(PREVIEW), exist_ok=True)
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
    print('ok', len(TEXTURES), 'textures', len(MODELS_ALL), 'models, scene', SCENE)


if __name__ == '__main__':
    main()
