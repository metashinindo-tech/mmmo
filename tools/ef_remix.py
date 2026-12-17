"""Epic Fight の動きを土台にして、本作の動きを作る道具(依頼者の決定 2026-11-11。Epic Fight の開発チームの許諾: README の権利表記)。

使い方(tools/gen_player_motions.py から):
    src = load('biped/combat/sword_auto1')            # Epic Fight の jar の中の動き
    frames, coord, marks = remix(src, marks={'antic': 0, 'pre_delay': 0, 'contact': 0.1, 'recovery': 0.4},
                                 windup=1.3, swing=0.8, hold=0.05, recover=1.0, dip=0.04)
直し方(KNOWHOW §10.4 の緩急):
- windup:  当たりの始まりまでを何倍の長さにするか(> 1 で溜めがゆっくり)
- swing:   当たりの間を何倍にするか(< 1 で振りが鋭い)
- hold:    当たりの終わりで止める秒(見得)
- recover: 当たりの後を何倍にするか
- free:    見得の終わりから動けるまでの秒(硬直。短いほどテンポが速い)
- dip:     振りの間に腰を落とす量(ブロック。重さが乗る)
時刻の印(antic / pre_delay / contact / recovery / total)は、同じ写しで新しい時刻へ移し、0.05 秒(1 tick)の倍数へ丸める。
動きのキーは 1/40 秒ごとに置き直す(Epic Fight と同じく、位置は直線、向きは球面で補う)。
Coord の骨(体ごとの移動。突進など)がある動きは、それも同じ時刻で写す(Epic Fight は最初の骨を Coord として読むので先頭に書く)。
"""
import json
import math
import os
import zipfile

import numpy as np

from ef_rig import find_ef_jar

STEP = 0.025
TICK = 0.05


def load(path):
    """Epic Fight の動き(animmodels/animations/<path>.json)を読む。戻り値: 骨 → (時刻の列, 行列の列)、並び順。"""
    with zipfile.ZipFile(find_ef_jar()) as z:
        data = json.loads(z.read('assets/epicfight/animmodels/animations/%s.json' % path))
    tracks, order = {}, []
    for e in data['animation']:
        tracks[e['name']] = (list(e['time']), [np.array(m, float).reshape(4, 4) for m in e['transform']])
        order.append(e['name'])
    total = max(max(ts) for ts, _ in tracks.values())
    return dict(tracks=tracks, order=order, total=total, name=path)


def _quat(m):
    r = m[:3, :3]
    tr = r[0, 0] + r[1, 1] + r[2, 2]
    if tr > 0:
        s = math.sqrt(tr + 1.0) * 2
        q = np.array([0.25 * s, (r[2, 1] - r[1, 2]) / s, (r[0, 2] - r[2, 0]) / s, (r[1, 0] - r[0, 1]) / s])
    elif r[0, 0] > r[1, 1] and r[0, 0] > r[2, 2]:
        s = math.sqrt(1.0 + r[0, 0] - r[1, 1] - r[2, 2]) * 2
        q = np.array([(r[2, 1] - r[1, 2]) / s, 0.25 * s, (r[0, 1] + r[1, 0]) / s, (r[0, 2] + r[2, 0]) / s])
    elif r[1, 1] > r[2, 2]:
        s = math.sqrt(1.0 + r[1, 1] - r[0, 0] - r[2, 2]) * 2
        q = np.array([(r[0, 2] - r[2, 0]) / s, (r[0, 1] + r[1, 0]) / s, 0.25 * s, (r[1, 2] + r[2, 1]) / s])
    else:
        s = math.sqrt(1.0 + r[2, 2] - r[0, 0] - r[1, 1]) * 2
        q = np.array([(r[1, 0] - r[0, 1]) / s, (r[0, 2] + r[2, 0]) / s, (r[1, 2] + r[2, 1]) / s, 0.25 * s])
    return q / np.linalg.norm(q)


def _mat(q, t):
    w, x, y, z = q
    m = np.eye(4)
    m[:3, :3] = [[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                 [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                 [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]]
    m[:3, 3] = t
    return m


def _slerp(a, b, f):
    d = float(np.dot(a, b))
    if d < 0:
        b, d = -b, -d
    if d > 0.9995:
        q = a + (b - a) * f
        return q / np.linalg.norm(q)
    th = math.acos(d)
    return (math.sin((1 - f) * th) * a + math.sin(f * th) * b) / math.sin(th)


def sample(src, joint, t):
    """骨 joint の時刻 t の行列(キーの間は補う。範囲の外は端のキー)。"""
    ts, ms = src['tracks'][joint]
    if t <= ts[0]:
        return ms[0]
    if t >= ts[-1]:
        return ms[-1]
    i = max(k for k in range(len(ts)) if ts[k] <= t)
    f = (t - ts[i]) / (ts[i + 1] - ts[i]) if ts[i + 1] > ts[i] else 0.0
    q = _slerp(_quat(ms[i]), _quat(ms[i + 1]), f)
    return _mat(q, ms[i][:3, 3] + (ms[i + 1][:3, 3] - ms[i][:3, 3]) * f)


def _q(x):
    return round(round(x / TICK) * TICK, 4)


def remix(src, marks, windup=1.0, swing=1.0, hold=0.0, recover=1.0, dip=0.0, cut=None, lead=0.0, free=None):
    """marks: 元の時刻の印(antic・pre_delay・contact・recovery。攻撃でない動きは空でよい)。
    cut: 元の動きの使う長さ(None = 全部)。lead: 頭に足す溜めの秒(最初の姿で止める。元の当たりが 0 秒の動きに溜めを足す)。
    free: 見得の終わりから動けるまでの秒(None = 元の recovery を写した時刻)。硬直を短くしてテンポを上げる時に使う。
    戻り値: (frames = [(時刻, 骨 → 行列)], 骨の並び, 新しい印 {antic, pre_delay, contact, recovery, total})。"""
    T = min(src['total'], cut) if cut else src['total']
    p = marks.get('pre_delay', T * 0.3)
    c = marks.get('contact', min(T, p + 0.1))
    # 区間: [0,p] 溜め / [p,c] 振り / c で見得 / [c,T] 戻り。新しい長さ(先に印を tick へ丸める)
    P = _q(lead + p * windup)
    C = max(round(P + TICK, 4), _q(P + (c - p) * swing))
    H = _q(C + hold)
    Tn = max(H + TICK, _q(H + (T - c) * recover))

    def to_src(tau):
        if tau <= lead:
            return 0.0
        if tau <= P:
            return p * (tau - lead) / max(1e-6, P - lead)
        if tau <= C:
            return p + (c - p) * (tau - P) / max(1e-6, C - P)
        if tau <= H:
            return c
        return c + (T - c) * (tau - H) / max(1e-6, Tn - H)

    def to_new(t):
        if t <= p:
            return lead + (P - lead) * t / max(1e-6, p)
        if t <= c:
            return P + (C - P) * (t - p) / max(1e-6, c - p)
        return H + (Tn - H) * (t - c) / max(1e-6, T - c)

    new_marks = {'total': Tn}
    if marks:
        new_marks['pre_delay'] = P
        new_marks['contact'] = C
        new_marks['antic'] = min(P, _q(to_new(marks.get('antic', 0.0))))
        new_marks['recovery'] = max(H, min(Tn, _q(to_new(marks.get('recovery', c)) if free is None else H + free)))
    n = int(round(Tn / STEP))
    frames = []
    root_name = 'Root'
    for i in range(n + 1):
        tau = round(i * STEP, 4)
        t = to_src(tau)
        local = {j: sample(src, j, t) for j in src['order']}
        if dip:
            # 振りの間だけ腰を落とす(溜めの終わりから見得の終わりへ、なめらかに出入り)
            a, b = max(0.0, P - 0.1), H + 0.15
            k = 0.0 if tau <= a or tau >= b else math.sin(math.pi * (tau - a) / (b - a))
            m = local[root_name].copy()
            m[:3, 3] = m[:3, 3] + _down(src) * dip * k
            local[root_name] = m
        frames.append((tau, local))
    return frames, list(src['order']), new_marks


def _down(src):
    """Root の親の空間での「下」の向き。Coord がある動きは Coord の空間(y が上)、無い動きは世界(z が上)。"""
    return np.array([0.0, -1.0, 0.0]) if 'Coord' in src['tracks'] else np.array([0.0, 0.0, -1.0])


def write(frames, order, path):
    """EF の animation json を書く(骨の並びは元の通り。Coord があれば先頭)。"""
    order = sorted(order, key=lambda j: 0 if j == 'Coord' else 1)
    anim = [{'name': j, 'time': [round(t, 4) for t, _ in frames],
             'transform': [[round(float(v), 6) for v in m[j].reshape(-1)] for _, m in frames]} for j in order]
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump({'animation': anim}, f, separators=(',', ':'))


def for_preview(frames):
    """プレビュー用: Coord がある動きは Root を Coord と重ねて世界の向きにする。"""
    out = []
    for t, local in frames:
        if 'Coord' in local:
            local = dict(local)
            local['Root'] = local['Coord'] @ local['Root']
        out.append((t, local))
    return out
