"""部位の当たり判定の表(assets/mmmo/parts/<モブ>.json)。理論書「マイクラ風ファンタジーモンスター制作理論」7.4(依頼者の決定 2026-11-19)。
書き出し済みの geo と動き(animations/entity)から、部位の骨の支点が 1 tick ごとにどこにあるかを計算する(GeckoLib と同じ組み立て方。geoshot と同じ)。
Java の mob/parts/PartTable がサーバーとクライアントの両方で jar から読み、部位(PartEntity)を毎 tick その位置へ動かす。

部位の位置は、本体の足元から見た 前(ブロック)・右(ブロック)・上(ブロック)。部位の大きさは、その骨と子の骨の箱を覆う幅と高さ(休めの姿で計算)。
使い方: python3 tools/gen_parts.py [モブ ...](省略すると PARTS の全部)。動きを書き直したら(gen_mobs.py・--retime の後)実行し直す。
"""
import json
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo')

# モブ → 部位(名前, 骨, 大きさの元にする骨(この骨から下の箱を覆う。子の部位の骨の手前で止める))。最初の部位が頭
PARTS = {
    # 黄金の大蛇: 頭・首・胴の後ろ 2 つ・尾。胴の真ん中(胸の骨の籠)は本体の箱
    'coin_serpent': [('head', 'head'), ('neck', 'neck1'), ('back', 'tail2'), ('hips', 'tail5'), ('tail', 'tail8')],
    # 終わらない葬列: 頭(棺の蓋と魂)・先頭の列・後ろの列 3 つ。真ん中の列は本体の箱
    'endless_procession': [('head', 'head'), ('front', 'seg0'), ('back', 'seg4'), ('hips', 'seg6'), ('tail', 'seg9')],
    # 砂の大蛇: 頭・首・胴の後ろ(背の刃)・腰・尾
    'sand_serpent': [('head', 'head'), ('neck', 'neck1'), ('back', 'seg2'), ('hips', 'seg5'), ('tail', 'seg8')],
    # 氷河の大蟲: 頭(顎)・首・胴の後ろ 2 つ・尾
    'glacier_worm': [('head', 'head'), ('neck', 'neck2'), ('back', 'seg2'), ('hips', 'seg5'), ('tail', 'seg8')],
    # 火口の竜(描画 2.8 倍の大きな体): 頭・首 3・腰・尾 6・翼の前腕 2・後脚 2。胸は本体の箱。翼の膜と指は当たりに入れない。
    # 3 つ目 = 大きさ(ブロック)と、骨の支点から箱の中心までのずれ(骨の空間。模型の単位。y は上、z は後ろ)
    'crater_dragon': [('head', 'head', {'w': 3.0, 'h': 2.2, 'off': (0, 0, -9)}),
                      ('neck', 'neck0', {'w': 2.8, 'h': 2.6, 'off': (0, 0, -8.2)}), ('neck2', 'neck2', {'w': 2.6, 'h': 2.4, 'off': (0, 0, -8.2)}),
                      ('neck3', 'neck4', {'w': 2.4, 'h': 2.2, 'off': (0, 0, -8.2)}),
                      ('hips', 'body_lower', {'w': 3.6, 'h': 3.4, 'off': (0, 0, 12)}),
                      ('tail', 'tail0', {'w': 2.6, 'h': 2.4, 'off': (0, 0, 13.8)}), ('tail2', 'tail2', {'w': 2.3, 'h': 2.1, 'off': (0, 0, 13.8)}),
                      ('tail3', 'tail4', {'w': 2.0, 'h': 1.8, 'off': (0, 0, 13.8)}), ('tail4', 'tail6', {'w': 1.7, 'h': 1.5, 'off': (0, 0, 13.8)}),
                      ('tail5', 'tail8', {'w': 1.4, 'h': 1.2, 'off': (0, 0, 13.8)}), ('tail6', 'tail10', {'w': 1.2, 'h': 1.0, 'off': (0, 0, 13.8)}),
                      ('arm_l', 'wing_fore_l', {'w': 1.6, 'h': 3.0, 'off': (0, -13, 0)}), ('arm_r', 'wing_fore_r', {'w': 1.6, 'h': 3.0, 'off': (0, -13, 0)}),
                      ('leg_l', 'leg_hl', {'w': 2.0, 'h': 3.2, 'off': (0, -10, 0)}), ('leg_r', 'leg_hr', {'w': 2.0, 'h': 3.2, 'off': (0, -10, 0)})],
}
# 描画の倍率(模型を描画で拡大するモブ。位置に掛ける)
PART_SCALE = {'crater_dragon': 2.8}


def rx(a): c, s = math.cos(a), math.sin(a); return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
def ry(a): c, s = math.cos(a), math.sin(a); return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
def rz(a): c, s = math.cos(a), math.sin(a); return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def channel_at(keys, t):
    """動きの 1 つの項目(回転・位置)の、時刻 t の値(キーの間は線形。geoshot.anim_pose と同じ)。"""
    if isinstance(keys, list): return keys
    ks = sorted((float(k), v) for k, v in keys.items())
    if t <= ks[0][0]: return ks[0][1]
    for (t0, v0), (t1, v1) in zip(ks, ks[1:]):
        if t0 <= t <= t1:
            f = (t - t0) / (t1 - t0) if t1 > t0 else 0
            return [p + (q - p) * f for p, q in zip(v0, v1)]
    return ks[-1][1]


def solver(geo):
    bones = {b['name']: b for b in geo['bones']}

    def world(anim, t):
        rot, pos = {}, {}
        if anim is not None:
            for b, chs in anim.get('bones', {}).items():
                if 'rotation' in chs: rot[b] = channel_at(chs['rotation'], t)
                if 'position' in chs: pos[b] = channel_at(chs['position'], t)
        mats = {}

        def M(name):
            if name in mats: return mats[name]
            b = bones[name]
            px, py, pz = b['pivot']; piv = np.array([-px, py, pz])
            r = b.get('rotation', [0, 0, 0]); add = rot.get(name, (0, 0, 0))
            Rm = rz(math.radians(r[2] + add[2])) @ ry(-math.radians(r[1] + add[1])) @ rx(-math.radians(r[0] + add[0]))
            pp = pos.get(name, (0, 0, 0))
            A = np.eye(4); A[:3, :3] = Rm; A[:3, 3] = piv - Rm @ piv + np.array([-pp[0], pp[1], pp[2]])
            if b.get('parent'): A = M(b['parent']) @ A
            mats[name] = A
            return A

        def at(name, off=(0, 0, 0)):
            b = bones[name]
            px, py, pz = b['pivot']
            p = M(name) @ np.array([-px - off[0], py + off[1], pz + off[2], 1.0])
            return p[:3]
        return at, M
    return bones, world


def part_size(bones, root_bone, stop):
    """root_bone から下(stop の骨の手前まで)の箱を覆う 幅(前後と左右の大きい方)・高さ(ブロック)と、骨の支点から見た箱の中心の高さ。"""
    kids = {}
    for b in bones.values():
        kids.setdefault(b.get('parent'), []).append(b['name'])
    lo, hi = np.array([1e9] * 3), np.array([-1e9] * 3)
    todo = [root_bone]
    while todo:
        n = todo.pop()
        for c in bones[n].get('cubes', []):
            o, s = np.array(c['origin'], float), np.array(c['size'], float)
            lo = np.minimum(lo, o); hi = np.maximum(hi, o + s)
        for k in kids.get(n, []):
            if k not in stop: todo.append(k)
    if lo[0] > hi[0]: return 1.0, 1.0, 0.0
    w = max(hi[0] - lo[0], hi[2] - lo[2]) / 16.0
    h = (hi[1] - lo[1]) / 16.0
    piv_y = bones[root_bone]['pivot'][1]
    return round(w, 3), round(h, 3), round(((lo[1] + hi[1]) / 2 - piv_y) / 16.0, 3)


def build(mob):
    geo = json.load(open(os.path.join(ASSETS, 'geo/entity', mob + '.geo.json')))['minecraft:geometry'][0]
    anims = json.load(open(os.path.join(ASSETS, 'animations/entity', mob + '.animation.json')))['animations']
    bones, world = solver(geo)
    spec = [(e[0], e[1], e[2] if len(e) > 2 else None) for e in PARTS[mob]]
    K = PART_SCALE.get(mob, 1.0)
    stop = {b for _, b, _ in spec}
    parts, offs = [], {}
    for i, (pid, bone, opt) in enumerate(spec):
        if opt is not None:                                        # 大きさと中心を直に決めた部位
            parts.append({'id': pid, 'bone': bone, 'w': opt['w'], 'h': opt['h'], 'cy': 0.0})
            offs[pid] = opt.get('off', (0, 0, 0))
            continue
        # 大きさは、その骨から次の部位の骨の手前まで(首は頭の手前、胴は次の胴の手前)
        w, h, cy = part_size(bones, bone, stop - {bone})
        parts.append({'id': pid, 'bone': bone, 'w': w, 'h': h, 'cy': cy})
    out = {'parts': parts, 'anims': {}}
    for full, an in anims.items():
        name = full.split('.')[-1]
        L = float(an['animation_length'])
        n = max(1, int(round(L * 20)))
        frames = []
        for k in range(n + 1):
            at, _ = world(an, k / 20.0)
            row = []
            for p in parts:
                x, y, z = at(p['bone'], offs.get(p['id'], (0, 0, 0)))
                # 前 = −z、右 = +x(GeckoLib の模型の空間)、上 = y。骨の支点から箱の中心の高さへ
                row.append([round(-z * K / 16.0, 3), round(x * K / 16.0, 3), round(y * K / 16.0 + p['cy'], 3)])
            frames.append(row)
        out['anims'][name] = {'loop': an.get('loop') is True, 'frames': frames}
    at, _ = world(None, 0.0)
    rest = [at(p['bone'], offs.get(p['id'], (0, 0, 0))) for p in parts]
    out['rest'] = [[round(-v[2] * K / 16.0, 3), round(v[0] * K / 16.0, 3), round(v[1] * K / 16.0 + p['cy'], 3)] for v, p in zip(rest, parts)]
    path = os.path.join(ASSETS, 'parts', mob + '.json')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(out, f, separators=(',', ':'))
        f.write('\n')
    print(mob, len(parts), 'parts', len(out['anims']), 'anims', os.path.getsize(path), 'bytes', [(p['id'], p['w'], p['h']) for p in parts], 'rest', out['rest'])


if __name__ == '__main__':
    for m in sys.argv[1:] or list(PARTS):
        build(m)
