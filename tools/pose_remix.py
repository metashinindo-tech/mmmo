"""Epic Fight の動きの「決めの姿勢」を部品にして、新しい振り付けを組む道具(依頼者の指示 2026-11-20「動きがダサい」の作り直し)。
Epic Fight の開発チームの許諾のもとで動きを読む(README の権利表記。tools/ef_remix.py と同じ)。

姿勢は Epic Fight のプロの姿勢(剣の握り・肘・膝の曲げ)をそのまま使い、並べ方・時刻・左右の写し・混ぜ方で新しい技にする。
時刻の付け方は依頼者の文書「マイクラ戦闘モーション設計理論」に従う:
  - 部位ごとのずれ(B1・B2): 腰と脚が先(+0.075 秒)、胸 +0.05、肩 +0.05、上腕 +0.025、前腕 +0.0125、剣 0。止まる順も同じ。
  - 4 相の補間(節8): 打撃は加速('in')、余韻は減速 + わずかな行き過ぎ('over')、構え・収めは 'io'。
  - 体の移動(踏み込み・跳び・回転)は姿勢と別に足す(体の移動は Root の位置と向き)。
"""
import math

import numpy as np

import ef_remix as R
from motion_theory import _ease

TICK = 0.05
_CACHE = {}

# 部位ごとの先行(秒)
LEAD = {'Root': 0.075, 'Thigh': 0.075, 'Leg': 0.075, 'Knee': 0.075, 'Torso': 0.075, 'Chest': 0.05, 'Head': 0.05,
        'Shoulder': 0.05, 'Arm': 0.025, 'Hand': 0.0125, 'Elbow': 0.0125, 'Tool': 0.0}
ARM = ('Shoulder', 'Arm', 'Hand', 'Tool', 'Elbow')
S = np.diag([-1.0, 1.0, 1.0, 1.0])


def _src(name):
    if name not in _CACHE:
        _CACHE[name] = R.load('biped/' + name)
    return _CACHE[name]


def kp(name, t, mirror=False):
    """Epic Fight の動き name の時刻 t の姿勢(骨 → 親からの行列)。Coord(体ごとの移動)は向きだけ Root へ畳み、
    Root の水平の位置は 0 にする(踏み込みは振り付けで足す)。mirror = 左右を写す。"""
    src = _src(name)
    pose = {j: R.sample(src, j, t).copy() for j in src['order'] if j != 'Coord'}
    if 'Coord' in src['tracks']:
        c = R.sample(src, 'Coord', t)
        c = c.copy()
        c[:3, 3] = 0.0
        pose['Root'] = c @ pose['Root']
    pose['Root'][0, 3] = 0.0
    pose['Root'][1, 3] = 0.0
    return mirrored(pose) if mirror else pose


def mirrored(pose):
    out = {}
    for j, m in pose.items():
        k = j[:-2] + ('_L' if j.endswith('_R') else '_R') if j.endswith(('_R', '_L')) else j
        out[k] = S @ m @ S
    return out


def mix(base, right=None, left=None, body=None, legs=None):
    """姿勢を混ぜる: base に、右腕(right の肩から先)・左腕・胴(body の Torso・Chest・Head)・脚と腰(legs の Root・脚)を差し替える。"""
    out = {j: m.copy() for j, m in base.items()}
    for src, side in ((right, '_R'), (left, '_L')):
        if src is not None:
            for p in ARM:
                out[p + side] = src[p + side].copy()
    if body is not None:
        for j in ('Torso', 'Chest', 'Head'):
            out[j] = body[j].copy()
    if legs is not None:
        for j in ('Root', 'Thigh_R', 'Leg_R', 'Knee_R', 'Thigh_L', 'Leg_L', 'Knee_L'):
            out[j] = legs[j].copy()
    return out


def blend(a, b, f):
    return {j: R._mat(R._slerp(R._quat(a[j]), R._quat(b[j]), f), a[j][:3, 3] + (b[j][:3, 3] - a[j][:3, 3]) * f) for j in a}


def _rz(deg):
    m = np.eye(4)
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    m[:2, :2] = [[c, -s], [s, c]]
    return m


def place(pose, move=(0, 0, 0), spin=0.0):
    """体を動かす: move = (右, 前, 上) の移動、spin = 体ごとの回転(度、+ = 左回り)。"""
    out = dict(pose)
    r = _rz(spin) @ pose['Root']
    r[:3, 3] = pose['Root'][:3, 3] + np.array(move, float)
    out['Root'] = r
    return out


def _lead(j, lead):
    base = j[:-2] if j.endswith(('_R', '_L')) else j
    return lead.get(base, 0.0)


def sequence(keys, lead=None, move_lead=None):
    """keys = [(時刻, 姿勢, 補間)]。1 tick ごとのコマ [(時刻, 骨 → 行列)]。骨ごとに先行のぶん先の時刻の姿勢を引く。
    体ごとの回転(Root の向き)は角度で補う(1 区間で 180 度を超える回転も回せるよう、place の spin を keys の 4 つ目に書く)。"""
    lead = LEAD if lead is None else lead
    for k in keys:
        assert abs(k[0] / TICK - round(k[0] / TICK)) < 1e-6, 'キーの時刻は 0.05 の倍数: %s' % k[0]
    total = keys[-1][0]
    joints = list(keys[0][1].keys())
    spins = [k[3] if len(k) > 3 else 0.0 for k in keys]

    def at(j, t):
        t = min(total, max(0.0, t))
        for i in range(1, len(keys)):
            if t <= keys[i][0] + 1e-9:
                t0, a = keys[i - 1][0], keys[i - 1][1]
                t1, b, e = keys[i][0], keys[i][1], keys[i][2] if len(keys[i]) > 2 else 'io'
                u = 0.0 if t1 <= t0 else (t - t0) / (t1 - t0)
                f = _ease(e, u)
                m = R._mat(R._slerp(R._quat(a[j]), R._quat(b[j]), min(1.0, max(0.0, f))), a[j][:3, 3] + (b[j][:3, 3] - a[j][:3, 3]) * f)
                if j == 'Root':
                    sp = spins[i - 1] + (spins[i] - spins[i - 1]) * f
                    m = _rz(sp) @ m
                    m[:3, 3] = (a[j][:3, 3] + (b[j][:3, 3] - a[j][:3, 3]) * f)
                return m
        m = keys[-1][1][j].copy()
        if j == 'Root':
            m = _rz(spins[-1]) @ m
            m[:3, 3] = keys[-1][1][j][:3, 3]
        return m

    frames = []
    n = int(round(total / TICK))
    for i in range(n + 1):
        t = i * TICK
        f = {j: at(j, t + _lead(j, lead)) for j in joints}
        if move_lead is not None:   # 体の移り変わり(踏み込み)だけ別の先行で(2026-12-02: 腰の向きは先に回し、体は剣の頂点に合わせて進める)
            f['Root'] = f['Root'].copy()
            f['Root'][:3, 3] = at('Root', t + move_lead)[:3, 3]
        frames.append((round(t, 4), f))
    return frames


def regrip(pose, side='R'):
    """逆手に握り替える(刃を手の反対側へ。Tool の向きを手の軸まわりに 180 度)。"""
    out = dict(pose)
    f = np.eye(4)
    f[1, 1] = f[2, 2] = -1.0
    out['Tool_' + side] = pose['Tool_' + side] @ f
    return out
