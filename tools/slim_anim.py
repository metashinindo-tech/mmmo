"""GeckoLib の動き(.animation.json)のキーを、見た目の変わらない範囲で間引く(依頼者の指示 2026-11-27「削減できそうなメモリ」)。

GeckoLib はキー 1 つ・軸 1 つごとに物を作るので、0.05 秒ごとに標本化した動き(anim_lib.sample)はメモリを大きく使う
(全 97 本で約 113 万キー × 3 軸 = 約 340 万の Keyframe。クライアントのヒープの約 300MB)。
直線で補うキー(lerp_mode が無いか linear)の並びだけを、前後のキーを直線で結んだ値との差が許し幅の内なら外す
(Ramer–Douglas–Peucker 法。外したキーの時刻でも、結んだ直線と元の値の差は許し幅を超えない)。
catmullrom・pre/post・式(文字列)のキーは触らない。時刻 0 と最後のキーは必ず残す。

使い方: python3 tools/slim_anim.py [ファイル ...](無ければ assets/mmmo/animations/entity の全部)。anim_lib.write などの書き出しからも呼ぶ。
"""
import glob
import json
import os
import sys

# 許し幅(私の判断): 回転 0.25 度、位置 0.02(1/16 ブロック単位 = 0.00125 ブロック)、大きさ 0.002
TOL = {'rotation': 0.25, 'position': 0.02, 'scale': 0.002}


def _vec(v):
    """直線で補うキーなら [x, y, z](数)、そうでなければ None。"""
    if isinstance(v, list) and len(v) == 3 and all(isinstance(x, (int, float)) for x in v):
        return v
    if isinstance(v, dict) and set(v) <= {'vector', 'lerp_mode'} and v.get('lerp_mode', 'linear') == 'linear':
        return _vec(v.get('vector'))
    return None


def _rdp(pts, tol):
    """pts: [(時刻, [x, y, z])]。残す添字の集合。"""
    keep = {0, len(pts) - 1}
    stack = [(0, len(pts) - 1)]
    while stack:
        a, b = stack.pop()
        if b - a < 2:
            continue
        ta, va = pts[a]
        tb, vb = pts[b]
        worst, at = -1.0, -1
        for i in range(a + 1, b):
            t, v = pts[i]
            f = (t - ta) / (tb - ta) if tb > ta else 0.0
            err = max(abs(v[k] - (va[k] + (vb[k] - va[k]) * f)) for k in range(3))
            if err > worst:
                worst, at = err, i
        if worst > tol:
            keep.add(at)
            stack.append((a, at))
            stack.append((at, b))
    return keep


def slim_channel(ch, values):
    """1 つの軸の束(時刻の文字列 → 値)を間引いた新しい dict。直線でないキーは区切りとして残す。"""
    if not isinstance(values, dict) or len(values) < 3:
        return values
    tol = TOL.get(ch)
    if tol is None:
        return values
    items = []
    for k, v in values.items():
        try:
            items.append((float(k), k, v))
        except ValueError:
            return values
    items.sort()
    keep = set()
    run = []

    def flush():
        if len(run) >= 3:
            for i in _rdp([(t, vec) for (t, _k, _v, vec) in run], tol):
                keep.add(run[i][1])
        else:
            for r in run:
                keep.add(r[1])

    for t, k, v in items:
        vec = _vec(v)
        if vec is None:
            flush()
            run = []
            keep.add(k)
            continue
        run.append((t, k, v, vec))
    flush()
    return {k: v for (t, k, v) in items if k in keep}


def slim(data):
    """動きのファイル全体(dict)を間引く(書き換えた dict を返す)。外したキーの数も返す。"""
    removed = 0
    for anim in data.get('animations', {}).values():
        for bone in anim.get('bones', {}).values():
            for ch in list(bone):
                before = bone[ch]
                after = slim_channel(ch, before)
                if isinstance(before, dict):
                    removed += len(before) - len(after)
                bone[ch] = after
    return data, removed


def slim_file(path):
    data = json.load(open(path, encoding='utf-8'))
    data, removed = slim(data)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, separators=(',', ':'))
    return removed


if __name__ == '__main__':
    here = os.path.dirname(os.path.abspath(__file__))
    files = sys.argv[1:] or sorted(glob.glob(os.path.join(here, '..', 'src/main/resources/assets/mmmo/animations/entity/*.json')))
    total = 0
    for p in files:
        n = slim_file(p)
        total += n
    print('slim_anim:', len(files), 'files,', total, 'keys removed')
