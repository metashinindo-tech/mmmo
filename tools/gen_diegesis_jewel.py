#!/usr/bin/env python3
"""細工の台を Diegesis(任意)で遊ぶ時の 3D の場面: 模型・絵・場面の JSON。python3 tools/gen_diegesis_jewel.py

出力:
  assets/mmmo/models/diegesis/jewel/*.json     模型(Blockbench の Java Block 形式。原点の真ん中 x=8,z=8、底 y=0)
  assets/mmmo/textures/block/diegesis/jewel_sheet.png   色見本(4×4 の 16 色。石の形は手元の code が作る)
  assets/mmmo/diegesis/scenes/jeweling.json    場面(北向きの台、1 ブロック = 16 画素、+X が画面の左)
確かめ: tools/preview/diegesis_jewel.png(絵)
台(細工台の形)は場面の間だけ隠し、石の台・回し台・研磨盤(奥に立つ円盤。面で石を削る)・回すつまみ 2 つ・磨きの布を出す。
原石の形は 2D と同じ 120 点の輪郭を、回し台の上の平たい石として client/diegesis/JewelBehavior が作る(研磨盤 = 2D の上 = 奥)。
配置の数は JewelBehavior の定数と揃える。依頼者の指示 2026-12-12「次へ」→ 細工。
"""
import json
import math
import os

import numpy as np
from PIL import Image

import stable_png  # noqa: F401  画素が同じ PNG は書き直さない
from gen_diegesis_cook import box, hash2, grid

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo')
MODELS = os.path.join(RES, 'models/diegesis/jewel')
TEX = os.path.join(RES, 'textures/block/diegesis')
SCENE = os.path.join(RES, 'diegesis/scenes/jeweling.json')
PREVIEW = os.path.join(HERE, 'preview', 'diegesis_jewel.png')

# 色見本(番号 = 行 × 4 + 列)。JewelBehavior の SW_* と揃える
SWATCHES = [
    (150, 230, 255), (60, 150, 200), (40, 95, 150), (255, 255, 255),     # 0 石の上面・1 石の横・2 石の影・3 白(艶)
    (240, 192, 64), (110, 220, 110), (226, 60, 50), (40, 30, 40),        # 4 金・5 緑(揃った)・6 赤(欠け)・7 ひびの黒
    (255, 150, 90), (230, 90, 60), (200, 200, 210), (120, 120, 130),     # 8 熱い・9 とても熱い・10 研磨盤・11 暗い灰
    (140, 100, 60), (90, 60, 40), (250, 240, 200), (30, 30, 30),         # 12 木・13 濃い木・14 布・15 黒
]


def model(textures, elements):
    t = dict(textures)
    t.setdefault('particle', textures['0'])
    return {'textures': t, 'elements': elements}


def rot(el, angle, axis='y', origin=(8, 0, 8)):
    el['rotation'] = {'angle': angle, 'axis': axis, 'origin': list(origin)}
    return el


def tex_sheet():
    img = np.zeros((16, 16, 3))
    xs, ys = grid()
    for k, c in enumerate(SWATCHES):
        r, q = divmod(k, 4)
        n = 0.94 + 0.06 * hash2(xs[r * 4:r * 4 + 4, q * 4:q * 4 + 4], ys[r * 4:r * 4 + 4, q * 4:q * 4 + 4], 120 + k)
        img[r * 4:r * 4 + 4, q * 4:q * 4 + 4] = np.array(c)[None, None, :] * n[..., None]
    return img


TEXTURES = {'jewel_sheet': tex_sheet}

SHEET = 'mmmo:block/diegesis/jewel_sheet'


def sw_uv(k):
    """色見本 k を 1 色で貼る UV(画素 0〜16)。"""
    r, q = divmod(k, 4)
    u, v = q * 4 + 1, r * 4 + 1
    return [u, v, u + 2, v + 2]


def colored(el, k):
    for f in el['faces'].values():
        f['uv'] = sw_uv(k)
    return el


TABLE_R = 5.6     # 回し台の半径


def m_turntable():
    """回し台: 台座と八角の円盤(上面の高さ 2)。"""
    r = TABLE_R
    s = r * 0.42
    e = [box([6.5, 0, 6.5], [9.5, 1.2, 9.5], '#1'),
         box([8 - r, 1.2, 8 - s], [8 + r, 2, 8 + s]), box([8 - s, 1.2, 8 - r], [8 + s, 2, 8 + r]),
         rot(box([8 - r, 1.2, 8 - s], [8 + r, 2, 8 + s]), 45), rot(box([8 - s, 1.2, 8 - r], [8 + s, 2, 8 + r]), 45)]
    return model({'0': 'minecraft:block/smooth_stone', '1': 'minecraft:block/polished_deepslate'}, e)


WHEEL_R = 3.2


def m_wheel():
    """研磨盤: 面を手前へ向けた八角の円盤(半径 3.2、厚み 0.8。原点 = 円盤の真ん中の下)。"""
    r = WHEEL_R
    s = r * 0.42
    e = [box([8 - r, r - s, 7.6], [8 + r, r + s, 8.4]), box([8 - s, 0, 7.6], [8 + s, 2 * r, 8.4]),
         rot(box([8 - r, r - s, 7.6], [8 + r, r + s, 8.4]), 45, 'z', (8, r, 8)), rot(box([8 - s, 0, 7.6], [8 + s, 2 * r, 8.4]), 45, 'z', (8, r, 8)),
         box([7.2, r - 0.8, 8.4], [8.8, r + 0.8, 8.9], '#1')]
    for el in e[:4]:
        colored(el, 10)
    return model({'0': SHEET, '1': 'minecraft:block/iron_block'}, e)


def m_grinder():
    """研磨盤の台: 奥の石の柱と軸受け(研磨盤は場面の別の節)。"""
    e = [box([5.5, 0, 9.5], [10.5, 2.4, 13.5]), box([7, 2.4, 10], [9, 5.6, 12]), box([7.6, 4.2, 8.2], [8.4, 5.0, 10.2], '#1')]
    return model({'0': 'minecraft:block/polished_blackstone', '1': 'minecraft:block/iron_block'}, e)


def m_knob():
    """回すつまみ: 小さな台と丸い頭。"""
    e = [box([7, 0, 7], [9, 0.6, 9], '#1'), box([7.3, 0.6, 7.3], [8.7, 1.8, 8.7]), box([7.1, 1.8, 7.1], [8.9, 2.4, 8.9])]
    return model({'0': 'minecraft:block/gold_block', '1': 'minecraft:block/polished_deepslate'}, e)


def m_cloth():
    """磨きの布: 丸めた布の塊。"""
    e = [box([6.6, 0, 6.6], [9.4, 0.8, 9.4]), box([7, 0.8, 7], [9, 1.4, 9])]
    for el in e:
        colored(el, 14)
    return model({'0': SHEET}, e)


MODELS_ALL = {'turntable': m_turntable, 'wheel': m_wheel, 'grinder': m_grinder, 'knob': m_knob, 'cloth': m_cloth}

# ---- 場面

BASE_TOP = 8.0
GEM = [8.0, BASE_TOP + 2.05, 6.8]      # 石の真ん中の下(回し台の上面)
GEM_K = 0.095                           # 2D の 1 = 0.095 画素(原石の半径 41 → 3.9)
GEM_H = 1.3
WHEEL_Y = GEM[1] + GEM_H / 2 - WHEEL_R  # 研磨盤の原点(真ん中が石の高さの半分)


def scene():
    gx, gy, gz = GEM
    nodes = [
        {'id': 'base', 'pos': [8, 0, 8], 'visual': {'model': 'mmmo:diegesis/forge/base'}, 'pickable': False},
        {'id': 'turntable', 'pos': [gx, BASE_TOP, gz], 'visual': {'model': 'mmmo:diegesis/jewel/turntable'}, 'pickable': False},
        {'id': 'grinder', 'pos': [gx, BASE_TOP, gz + 4.0], 'visual': {'model': 'mmmo:diegesis/jewel/grinder'}, 'pickable': False},
        {'id': 'wheel', 'pos': [gx, WHEEL_Y + WHEEL_R, gz + 41 * GEM_K + 0.45],   # 原点 = 円盤の真ん中(そこを軸に回る)
         'visual': {'model': 'mmmo:diegesis/jewel/wheel', 'anchor': [8, WHEEL_R, 8]},
         'collider': {'from': [-WHEEL_R, -WHEEL_R, -0.6], 'to': [WHEEL_R, WHEEL_R, 0.6]}, 'tooltip': 'mmmo.jewel3d.wheel'},
        {'id': 'gem', 'pos': GEM, 'collider': {'from': [-4.2, 0, -4.2], 'to': [4.2, GEM_H + 0.3, 4.2]}},
        {'id': 'marks', 'pos': GEM, 'pickable': False},
        {'id': 'knob_left', 'pos': [14.0, BASE_TOP, 3.0], 'visual': {'model': 'mmmo:diegesis/jewel/knob'},
         'collider': {'from': [-1.2, 0, -1.2], 'to': [1.2, 2.6, 1.2]}, 'tooltip': 'mmmo.jewel3d.knob_left'},
        {'id': 'knob_right', 'pos': [2.0, BASE_TOP, 3.0], 'visual': {'model': 'mmmo:diegesis/jewel/knob'},
         'collider': {'from': [-1.2, 0, -1.2], 'to': [1.2, 2.6, 1.2]}, 'tooltip': 'mmmo.jewel3d.knob_right'},
        {'id': 'cloth', 'pos': [13.2, BASE_TOP, 11.5], 'visual': {'model': 'mmmo:diegesis/jewel/cloth'}, 'pickable': False},
        {'id': 'lamp', 'pos': [gx, gy + 6, gz - 2], 'pickable': False, 'light': {'level': 10, 'radius': 14, 'color': '#40FFFFFF', 'flicker': 0}},
    ]
    return {
        '$comment': 'tools/gen_diegesis_jewel.py が書く。手で直さない',
        'camera': {'position': [8, 28, -2.5], 'target': [8, 9.5, 8.2], 'fov': 44},
        'idle_visible': False,
        'work_plane': GEM[1],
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
    print('ok', len(TEXTURES), 'textures', len(MODELS_ALL), 'models', 'wheel_y', round(WHEEL_Y, 3))


if __name__ == '__main__':
    main()
