"""戦闘モーション設計理論(依頼者の文書「マイクラ戦闘モーション設計理論」2026-11-19)を、動きを書く道具にしたもの。

文書の規則をコードで守る:
  - B1・B2(力は体幹から末端へ。同じ順に止まる): 部位ごとに時刻をずらして姿勢を引く(LEAD)。腰が先、胸 +1 tick、手 +1.5、剣 +2。
    止まる順も同じずれで自然に揃う。
  - A(予備 → 打撃 → 余韻 → 収め)と節8 の補間: キーごとの補間の形(EASE)。打撃は加速('in')、余韻は減速 + わずかな行き過ぎ('over')。
  - 弧(原則4・C2): 手は肩を中心にした向き(左右・上下)と伸びで、剣は向きで持つので、間は弧になる。刃の向きは剣先の進む向きへ自動で向ける。
  - B3・B4(重心と踏み込み): 足は地面に置いた位置で持ち、脚は逆運動学で曲げる(足が滑らない・めり込まない)。踏み込みの着地は頂点のキーに置く。
  - B7(逆の手): 片手の技では左手を剣と逆へ、小さく、1 tick 遅れて動かす(LEAD の 'lhand' が剣より遅い)。
  - 二刀(E): 左手の剣も右と同じ規則で持つ(lead は手ごとに書ける)。

向き: x = 右、y = 前、z = 上(Epic Fight の人型)。角度は度。yaw の + = 左回り(左)、pitch の + = 上。
時刻は秒。キーと出力のコマは 0.05 秒(1 tick)の倍数。
"""
import math

import numpy as np

from ef_rig import rots

TICK = 0.05

# 部位ごとの先行(秒。+ = 早い)。文書 節8「部位の遅れ」: 腰を基準に 胸 +1、上腕 +1〜2、手首と剣 +2〜3 tick
LEAD = {'hip': 0.10, 'chest': 0.05, 'head': 0.05, 'rhand': 0.025, 'rsword': 0.0, 'lhand': -0.025, 'lsword': -0.05, 'legs': 0.0}
# 二刀: 左右とも主の武器なので、左手は右と同じ並び
LEAD_DUAL = dict(LEAD, lhand=0.025, lsword=0.0)

# 姿勢の値(キーで書かない値は前のキーのまま。最初のキーで書かない値は既定)
BASE = dict(
    x=0.0, y=0.0, z=0.0,          # 体(Root)の移動: 右・前・上(沈み = −)
    spin=0.0,                      # 体ごとの回転(足ごと回る。回転斬り)
    tilt=0.0,                      # 体ごと横へ倒す(+ = 左へ。腰の位置が中心。倒した軸のまわりに spin で回る。2026-12-02 二刀の傾き軸の回転斬り)
    hip=0.0,                       # 腰のひねり(足は地面に残る)
    lean=0.0,                      # 腰から前へ倒す(+ = 前)
    chest=0.0, clean=0.0, side=0.0,  # 胸のひねり・前へ倒す・横へ倒す(+ = 左へ)
    hy=0.0, hp=0.0,                # 頭(体のひねりは自動で打ち消して前を見る。その上の向き)
    lf_x=-0.15, lf_y=0.02, lf_z=0.0,  # 左足の置き場所(体の最初の向きで。z = 地面からの高さ)
    rf_x=0.15, rf_y=-0.02, rf_z=0.0,
    # 手: 肩からの向き(胸の向きで)と伸び(0〜1 = 腕の長さに対して)。剣: 向き(胸の向きで)
    r_yaw=8.0, r_pit=-55.0, r_ext=0.85, r_elb=0.0, rs_yaw=6.0, rs_pit=25.0,
    l_yaw=-8.0, l_pit=-70.0, l_ext=0.9, l_elb=0.0, ls_yaw=-6.0, ls_pit=-60.0,
    l_shaft=0.0,                   # 両手持ち(槍): 左手を右の武器の柄の上、右手から前へこの長さ(0 = 使わない)
    aim=0.0,                       # 1 = 右手と武器の向きを胸でなく体の向き(足の向き)で持つ(突き: 胸をひねっても切っ先は的へ)
    laim=0.0,                      # 1 = 左手と武器の向きも体の向きで持つ(2026-12-02 二刀の新しい 4 連。手の遅れで胸の向きとずれないように)
)
GROUP = {
    'x': 'legs', 'y': 'legs', 'z': 'legs', 'spin': 'hip', 'tilt': 'hip', 'hip': 'hip', 'lean': 'hip',
    'chest': 'chest', 'clean': 'chest', 'side': 'chest', 'hy': 'head', 'hp': 'head',
    'lf_x': 'legs', 'lf_y': 'legs', 'lf_z': 'legs', 'rf_x': 'legs', 'rf_y': 'legs', 'rf_z': 'legs',
    'r_yaw': 'rhand', 'r_pit': 'rhand', 'r_ext': 'rhand', 'r_elb': 'rhand', 'rs_yaw': 'rsword', 'rs_pit': 'rsword',
    'l_yaw': 'lhand', 'l_pit': 'lhand', 'l_ext': 'lhand', 'l_elb': 'lhand', 'ls_yaw': 'lsword', 'ls_pit': 'lsword',
    'l_shaft': 'rsword', 'aim': 'rsword', 'laim': 'lsword',
}
# 突き(文書 B8): 切っ先が先に伸び、体が続き、最後に前足が着く(斬りと順が逆)
LEAD_THRUST = {'rsword': 0.05, 'rhand': 0.05, 'chest': 0.025, 'head': 0.025, 'hip': 0.0, 'legs': -0.05, 'lhand': -0.025, 'lsword': -0.05}
# 左手が主の技(盾打ち): 左右の並びを入れ替える
LEAD_LEFT = dict(LEAD, lhand=0.025, lsword=0.0, rhand=-0.025, rsword=-0.05)


def _ease(kind, u):
    if kind == 'in':      # 打撃: 加速しながら頂点へ
        return u * u
    if kind == 'out':     # 減速
        return 1 - (1 - u) ** 2
    if kind == 'over':    # 余韻: 減速してわずかに行き過ぎてから収まる(行き過ぎ 約 6%)
        s = 0.9
        v = u - 1
        return 1 + (s + 1) * v ** 3 + s * v ** 2
    if kind == 'snap':    # 1 tick で入る(打撃の頂点)
        return 1.0 if u > 0 else 0.0
    if kind == 'lin':
        return u
    return u * u * (3 - 2 * u)   # 'io': 構え・収め


class Track:
    """キー(時刻・姿勢の値・補間)の並び → 好きな時刻の姿勢の値。"""

    def __init__(self, keys):
        self.keys = []
        cur = dict(BASE)
        for k in keys:
            t, vals = k[0], k[1]
            ease = k[2] if len(k) > 2 else 'io'
            assert abs(t / TICK - round(t / TICK)) < 1e-6, 'キーの時刻は 0.05 の倍数: %s' % t
            for name in vals:
                assert name in BASE, '知らない値: ' + name
            cur = dict(cur)
            cur.update(vals)
            self.keys.append((t, cur, ease))
        self.total = self.keys[-1][0]

    def value(self, name, t):
        ks = self.keys
        if t <= ks[0][0]:
            return ks[0][1][name]
        for i in range(1, len(ks)):
            t1, v1, e1 = ks[i]
            if t <= t1 + 1e-9:
                t0, v0, _ = ks[i - 1]
                u = 0.0 if t1 <= t0 else (t - t0) / (t1 - t0)
                return v0[name] + (v1[name] - v0[name]) * _ease(e1, u)
        return ks[-1][1][name]

    def sample(self, t, lead):
        return {n: self.value(n, min(self.total, max(0.0, t + lead[GROUP[n]]))) for n in BASE}


# ------------------------------------------------------------------ 姿勢を組む
def _nrm(v):
    n = np.linalg.norm(v)
    return v / n if n > 1e-9 else v


def _between(a, b):
    a, b = _nrm(a), _nrm(b)
    v, c = np.cross(a, b), float(np.dot(a, b))
    if np.linalg.norm(v) < 1e-9:
        if c > 0:
            return np.eye(3)
        p = _nrm(np.cross(a, [1, 0, 0] if abs(a[0]) < 0.9 else [0, 1, 0]))
        return 2 * np.outer(p, p) - np.eye(3)
    vx = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
    return np.eye(3) + vx + vx @ vx / (1 + c)


def _dir(yaw, pitch):
    y, p = math.radians(yaw), math.radians(pitch)
    return np.array([-math.sin(y) * math.cos(p), math.cos(y) * math.cos(p), math.sin(p)])


class Builder:
    """姿勢の値 → 骨の行列。rig = ef_rig.Rig。"""

    def __init__(self, rig):
        self.rig = rig
        w = rig.world
        self.l_up = np.linalg.norm(w['Hand_R'][:3, 3] - w['Arm_R'][:3, 3])
        self.l_lo = np.linalg.norm(w['Tool_R'][:3, 3] - w['Hand_R'][:3, 3])
        self.l_th = np.linalg.norm(w['Leg_R'][:3, 3] - w['Thigh_R'][:3, 3])
        self.l_sh = self.l_th
        # 足の先(Leg_ の骨から、休めの姿勢で真下へ脛の長さ)
        self.foot_local = {}
        for s in 'RL':
            leg = w['Leg_' + s]
            self.foot_local[s] = np.linalg.inv(leg) @ np.append(leg[:3, 3] - np.array([0, 0, self.l_sh]), 1.0)
        self.ground = w['Leg_R'][2, 3] - self.l_sh
        self.rest_tool = {s: w['Tool_' + s][:3, :3] for s in 'RL'}

    def _pose(self, spins, absolute, root):
        return self.rig.pose(spins, absolute, {'Root': root})

    def _limb(self, spins, absolute, root, upper, lower, end_of, target, pole):
        """2 本の骨(upper・lower)の先が target に来るように回す。end_of(world) = 先の位置。"""
        _, w = self._pose(spins, absolute, root)
        S, K, E = w[upper][:3, 3], w[lower][:3, 3], end_of(w)
        l1, l2 = np.linalg.norm(K - S), np.linalg.norm(E - K)
        d = target - S
        dist = max(1e-4, min(np.linalg.norm(d), l1 + l2 - 1e-4))
        dn = _nrm(d)
        a = (l1 * l1 - l2 * l2 + dist * dist) / (2 * dist)
        h = math.sqrt(max(l1 * l1 - a * a, 0.0))
        p = np.asarray(pole, float)
        p = _nrm(p - np.dot(p, dn) * dn)
        spins[upper] = _between(K - S, dn * a + p * h) @ spins.get(upper, np.eye(3))
        _, w = self._pose(spins, absolute, root)
        K, E = w[lower][:3, 3], end_of(w)
        spins[lower] = _between(E - K, S + dn * dist - K) @ spins.get(lower, np.eye(3))
        _, w = self._pose(spins, absolute, root)
        return float(np.linalg.norm(end_of(w) - target))

    def build(self, v, edge_r=None, edge_l=None):
        """v = 姿勢の値。edge_* = 刃の向き(剣先の進む向き。世界)。戻り値 (骨 → 親からの行列, 骨 → 世界の行列, 剣の向き R・L)。"""
        rz = lambda d: rots(('z', d))   # noqa: E731
        A_spin = rz(v['spin'])
        A_root = A_spin @ rz(v['hip'])
        spins = {'Root': A_root}
        L_t = rz(v['chest'] * 0.4) @ rots(('x', -v['lean']))
        spins['Torso'] = A_root @ L_t @ A_root.T
        A_t = A_root @ L_t
        L_c = rz(v['chest'] * 0.6) @ rots(('x', -v['clean'])) @ rots(('y', -v['side']))
        spins['Chest'] = A_t @ L_c @ A_t.T
        A_c = A_t @ L_c
        # 頭: 体のひねりを打ち消して前を見る(体ごとの回転は打ち消さない)
        L_h = rz(-(v['hip'] + v['chest']) * 0.85 + v['hy']) @ rots(('x', v['hp'] + v['lean'] * 0.6 + v['clean'] * 0.6))
        spins['Head'] = A_c @ L_h @ A_c.T
        root = np.array([v['x'], v['y'], v['z']])
        # 脚: 足を地面の置き場所へ(逆運動学。膝は前へ)
        for s, px in (('L', 'lf_'), ('R', 'rf_')):
            foot = A_spin @ np.array([v[px + 'x'], v[px + 'y'], 0.0]) + np.array([0, 0, self.ground + v[px + 'z']])
            fl = self.foot_local[s]
            self._limb(spins, None, root, 'Thigh_' + s, 'Leg_' + s, lambda w, fl=fl, s=s: (w['Leg_' + s] @ fl)[:3], foot,
                       A_root @ np.array([0.15 if s == 'R' else -0.15, 1.0, 0.0]))
        # 腕: 手(Tool_ の位置)を肩からの向きと伸びへ。肘は外・下・後ろ(r_elb で上へ開く)
        _, w = self._pose(spins, None, root)
        dirs = {}
        for s, px in (('R', 'r_'), ('L', 'l_')):
            S = w['Arm_' + s][:3, 3]
            F = A_spin if ((s == 'R' and v['aim'] > 0.5) or (s == 'L' and v['laim'] > 0.5)) else A_c
            target = S + F @ _dir(v[px + 'yaw'], v[px + 'pit']) * v[px + 'ext'] * (self.l_up + self.l_lo)
            if s == 'L' and v['l_shaft'] > 0:   # 両手持ち: 左手は柄の上
                _, w2 = self._pose(spins, None, root)
                target = w2['Tool_R'][:3, 3] + _nrm(dirs['R']) * v['l_shaft']
            sgn = 1 if s == 'R' else -1
            e = math.radians(v[px + 'elb'])
            pole = A_c @ np.array([sgn * (0.55 + 0.3 * math.sin(e)), -0.35, -0.75 * math.cos(e) + 0.4 * math.sin(e)])
            self._limb(spins, None, root, 'Arm_' + s, 'Hand_' + s, lambda w, s=s: w['Tool_' + s][:3, 3], target, pole)
            dirs[s] = F @ _dir(v[px[0] + 's_yaw'], v[px[0] + 's_pit']) if not (s == 'L' and v['l_shaft'] > 0) else dirs['R']
        # 剣: 刃(Tool の −Z)を向きへ、刃の縁(Tool の +Y)を進む向きへ
        absolute = {}
        for s, edge in (('R', edge_r), ('L', edge_l)):
            d = _nrm(dirs[s])
            e = edge if edge is not None else A_c @ np.array([0, 0, 1.0])
            e = e - np.dot(e, d) * d
            if np.linalg.norm(e) < 1e-6:
                e = np.cross(d, [1, 0, 0])
            e = _nrm(e)
            W = np.column_stack([np.cross(e, -d), e, -d])
            absolute['Tool_' + s] = W @ self.rest_tool[s].T
        local, world = self._pose(spins, absolute, root)
        if v['tilt']:   # 体ごと左右へ倒す: Root(親の無い骨)を腰の位置のまわりに回す。子は親からの行列なので一緒に倒れる
            t = np.eye(4)
            t[:3, :3] = rots(('y', -v['tilt']))
            c = local['Root'][:3, 3].copy()
            local = dict(local)
            local['Root'] = t @ local['Root']
            local['Root'][:3, 3] = c
            world = self.rig.world_of(local)
        return local, world, dirs


def motion(rig, keys, lead=LEAD):
    """キー → [(時刻, 骨 → 親からの行列)](1 tick ごと)。刃の縁は剣先の進む向き(止まっている時は前の向き)。"""
    b = Builder(rig)
    tr = Track(keys)
    n = int(round(tr.total / TICK))
    vals = [tr.sample(i * TICK, lead) for i in range(n + 1)]
    # 剣先の向きの流れ(刃の縁を決める)
    raw = [b.build(v)[2] for v in vals]
    frames = []
    edge = {'R': None, 'L': None}
    for i, v in enumerate(vals):
        for s in 'RL':
            a, c = raw[max(0, i - 1)][s], raw[min(n, i + 1)][s]
            mv = c - a
            if np.linalg.norm(mv) > 0.08:
                edge[s] = _nrm(mv)
        local, _w, _d = b.build(v, edge['R'], edge['L'])
        frames.append((round(i * TICK, 4), local))
    return frames


def tip_path(rig, frames, side='R', length=0.9):
    """剣先の通り道(世界)。プレビューと検査に使う。"""
    out = []
    for _t, local in frames:
        w = rig.world_of(local)
        tl = w['Tool_' + side]
        out.append(tl[:3, 3] + tl[:3, :3] @ np.array([0, 0, -length]))
    return out


def check_chain(keys, hits, lead=LEAD):
    """B1 の検査(文書 節3): 打撃の前の速さの山が、腰 → 胸 → 手 → 剣 の順に右へずれているか。動かない部位は見ない。"""
    tr = Track(keys)
    order = ['hip', 'chest', 'rhand', 'rsword']
    dt = TICK / 2
    for h in hits:
        peaks = []
        for g in order:
            names = [n for n in BASE if GROUP[n] == g and n not in ('x', 'y', 'z')]
            best, bt = 0.0, None
            t = h - 0.3
            while t <= h + 1e-9:
                sp = sum(abs(tr.value(n, t + lead[g]) - tr.value(n, t - dt + lead[g])) for n in names)
                if sp > best + 1e-6:
                    best, bt = sp, t
                t += dt
            if bt is not None and best > 0.5:
                peaks.append((g, bt))
        ts = [t for _g, t in peaks]
        assert all(ts[i] <= ts[i + 1] + 1e-6 for i in range(len(ts) - 1)), '体幹から末端の順になっていない %s @%.2f' % (peaks, h)
