"""歩容(四つ足の常歩・速歩・襲歩、二足の歩きと走り)を、足を地面に固定する逆運動学(IK)で作る道具。

考え方: 体は動きの中では進まない(その場の足踏み)。地面のほうが後ろへ流れる。接地している足は、地面と同じ速さで後ろへ動かす。
  1 周期で地面が流れる距離 = 歩幅(stride)。ゲームの中で 1 周期に進む距離が歩幅と同じなら、足は滑らない。
  速さが違う時は、Java(mob/Gaits)が再生の速さを「実際の速さ ÷ 設計の速さ」に合わせる。
横から見た平面(前 f・上 u、単位 px = 1/16 ブロック)で解く。脚の骨は x 回転だけを持たせる(model_dsl の rot=(x,0,0))。
角度は度で、x 回転と同じ符号(正 = 下向きの骨の先が後ろへ振れる)。骨の世界での角度 θ の向きは (前, 上) = (-sin θ, -cos θ)。

実物から取った数値(tools/gen_mobs.py の頭の「調べたこと」)を、歩容の定義(位相・接地率・歩幅)に使う。
"""
import json
import math
import re

import numpy as np

from anim_lib import Pose

AUTO = re.compile(r'^p\d+$')


def rot2(v, th):
    """平面のベクトル (前, 上) を、x 回転 th(度)だけ回す。"""
    c, s = math.cos(math.radians(th)), math.sin(math.radians(th))
    return (v[0] * c + v[1] * s, -v[0] * s + v[1] * c)


def ang_of(v):
    """ベクトル (前, 上) の向きを、骨の角度(真下 = 0、後ろ = 正)で返す。"""
    return math.degrees(math.atan2(-v[0], -v[1]))


def sm(x):
    x = min(1.0, max(0.0, x))
    return x * x * (3 - 2 * x)


def hermite(s, p0, p1, m0, m1):
    """区間 0..1 の三次補間(両端の位置と速さを合わせる)。"""
    s2, s3 = s * s, s * s * s
    return (2 * s3 - 3 * s2 + 1) * p0 + (s3 - 2 * s2 + s) * m0 + (-2 * s3 + 3 * s2) * p1 + (s3 - s2) * m1


class Skel:
    """model_dsl のモデルから、名前付きの骨の親子・位置(横から見た平面)・休めの角度を取る。"""

    def __init__(self, model):
        self.parent, self.off, self.rest, self.side, self.order = {}, {}, {}, {}, []

        def rec(part, pname, top):
            for c in part.children:
                if AUTO.match(c.name):
                    continue  # 名前の無い部位(箱・飾り)は骨組みに入れない
                x, y, z = c.off
                self.parent[c.name] = pname
                self.off[c.name] = (-z, 24 - y) if top else (-z, -y)
                self.rest[c.name] = math.degrees(c.rot[0])
                self.side[c.name] = x
                self.order.append(c.name)
                rec(c, c.name, False)
        rec(model.root, None, True)

    def length(self, bone):
        f, u = self.off[bone]
        return math.hypot(f, u)

    def fk(self, pose=None):
        """姿勢(Pose)から、骨ごとの (位置 (前, 上), 世界の角度)。x 回転と位置(y・z)だけを見る。"""
        pose = pose or {}
        P, A = {}, {}
        for b in self.order:
            p = self.parent[b]
            e = pose.get(b, {})
            add = e.get('rotation', (0, 0, 0))[0]
            mv = e.get('position', (0, 0, 0))
            pa = A[p] if p else 0.0
            base = P[p] if p else (0.0, 0.0)
            o = rot2(self.off[b], pa) if p else self.off[b]
            m = rot2((-mv[2], mv[1]), pa)
            P[b] = (base[0] + o[0] + m[0], base[1] + o[1] + m[1])
            A[b] = pa + self.rest[b] + add
        return P, A


class Leg:
    """脚 1 本。upper・lower を IK で解き、その先(distal)の骨の角度は呼ぶ側が決める。

    bend: -1 = 関節(膝)が前へ出る(後ろ脚の大腿と下腿、人の脚)、+1 = 関節(肘)が後ろへ出る(前脚の上腕と前腕)。
    distal: 先の骨の名前(中足・足先など)。最後の骨の接地点は tip(その骨の枠での (前, 上))。
    """

    def __init__(self, sk, upper, lower, distal, bend, tip=(0.0, 0.0), pre=()):
        self.sk, self.upper, self.lower, self.distal, self.bend, self.tip, self.pre = sk, upper, lower, list(distal), bend, tip, list(pre)
        self.l1 = sk.length(lower)
        self.l2 = sk.length(distal[0])
        for b in [lower] + self.distal:
            assert abs(sk.off[b][0]) < 1e-6, b + ': 脚の骨は親の真下(y 方向)に付ける'

    def reach(self):
        return self.l1 + self.l2

    def joint_from_contact(self, contact, angles):
        """接地点と先の骨の世界の角度(distal の順)から、lower の先(最初の distal の付け根)の位置。"""
        p = (contact[0], contact[1])
        t = rot2(self.tip, angles[-1])
        p = (p[0] - t[0], p[1] - t[1])
        for i in range(len(self.distal) - 1, 0, -1):
            o = rot2(self.sk.off[self.distal[i]], angles[i - 1])
            p = (p[0] - o[0], p[1] - o[1])
        return p

    def solve(self, pose, P, A, contact, angles):
        """pose に脚の回転を書く。P・A は体幹を決めた後の fk の結果。戻り値: 届かなかった長さ(px。届けば 0)。"""
        sk = self.sk
        H = P[self.upper]
        J = self.joint_from_contact(contact, angles)
        dx, dy = J[0] - H[0], J[1] - H[1]
        d = math.hypot(dx, dy)
        lo, hi = abs(self.l1 - self.l2) + 1e-3, self.l1 + self.l2 - 1e-3
        miss = max(0.0, d - hi)
        dc = min(hi, max(lo, d))
        g = ang_of((dx, dy))
        a = math.degrees(math.acos(max(-1.0, min(1.0, (self.l1 ** 2 + dc ** 2 - self.l2 ** 2) / (2 * self.l1 * dc)))))
        t1 = g + self.bend * a
        K = (H[0] - self.l1 * math.sin(math.radians(t1)), H[1] - self.l1 * math.cos(math.radians(t1)))
        if miss > 0:
            t2 = g - self.bend * 0.5
        else:
            t2 = ang_of((J[0] - K[0], J[1] - K[1]))
        pa = A[sk.parent[self.upper]] if sk.parent[self.upper] else 0.0
        world = [t1, t2] + list(angles)
        names = [self.upper, self.lower] + self.distal
        prev = pa
        for n, w in zip(names, world):
            pose.r(n, x=w - prev - sk.rest[n])
            prev = w
        return miss


def limb_angle(P, bone, contact):
    """付け根(bone の位置)から接地点への向き(度。前へ出ていれば負)。"""
    return ang_of((contact[0] - P[bone][0], contact[1] - P[bone][1]))


# ------------------------------------------------------------------ 足の軌道
def foot_path(ph, duty, stride, f0, lift, ground=0.0, peak=0.45):
    """足(接地点)の位置と、接地の割合・遊脚の割合。ph: その脚の位相(0 = 着地)。

    接地中: 前 f0 + 歩幅×接地率/2 から、地面と同じ速さで後ろへ。
    遊脚: 後ろから前へ戻す。離れる時と着く時の速さを地面の速さに合わせる(着地で足が地面に対して止まって見える)。
    """
    A = stride * duty
    if ph < duty:
        s = ph / duty
        return (f0 + A * (0.5 - s), ground), s, None
    s = (ph - duty) / (1 - duty)
    m = -stride * (1 - duty)
    f = hermite(s, f0 - A / 2, f0 + A / 2, m, m)
    w = s ** (math.log(0.5) / math.log(peak))  # 一番高い所を peak の時刻へ寄せる
    u = ground + lift * math.sin(math.pi * w) ** 1.3
    return (f, u), None, s


# ------------------------------------------------------------------ 滑りの検査(書き出した geo と動きから、GeckoLib と同じ組み立てで測る)
def _rz(a): c, s = math.cos(a), math.sin(a); return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])
def _ry(a): c, s = math.cos(a), math.sin(a); return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
def _rx(a): c, s = math.cos(a), math.sin(a); return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def world_points(geo_path, frames, points):
    """frames: [Pose]、points: {名前: (骨, (dx, dy, dz) = 骨の要の点からのずれ(geo の座標))} → {名前: [(右, 上, 後ろ) px]}。"""
    g = json.load(open(geo_path))['minecraft:geometry'][0]
    bones = {b['name']: b for b in g['bones']}
    out = {k: [] for k in points}
    for fr in frames:
        mats = {}

        def M(name):
            if name in mats: return mats[name]
            b = bones[name]
            px, py, pz = b['pivot']; piv = np.array([-px, py, pz])
            r = b.get('rotation', [0, 0, 0]); e = fr.get(name, {})
            add = e.get('rotation', (0, 0, 0)); pp = e.get('position', (0, 0, 0))
            Rm = _rz(math.radians(r[2] + add[2])) @ _ry(-math.radians(r[1] + add[1])) @ _rx(-math.radians(r[0] + add[0]))
            A = np.eye(4); A[:3, :3] = Rm; A[:3, 3] = piv - Rm @ piv + np.array([-pp[0], pp[1], pp[2]])
            if b.get('parent'): A = M(b['parent']) @ A
            mats[name] = A; return A
        for k, (bone, d) in points.items():
            px, py, pz = bones[bone]['pivot']
            q = np.array([-(px + d[0]), py + d[1], pz + d[2], 1.0])
            out[k].append((M(bone) @ q)[:3])
    return out


def slip_report(geo_path, fn, L, stride, points, n=96, tol=0.12):
    """歩容 fn(周期 L 秒、歩幅 stride px)の接地点が、接地中に地面と同じ速さで後ろへ動いているかを測る。

    接地 = その点の高さが、周期の中の一番低い所から tol px 以内。戻り値: {点: (接地率, 前後の滑りの最大 px, 接地の高さ, 横の滑りの最大 px)}。
    滑り = 接地している間の「点の前後の位置 + 地面の流れ」のぶれ(0 なら完全に固定)。
    """
    ts = [L * i / n for i in range(n)]
    W = world_points(geo_path, [fn(t) for t in ts], points)
    rep = {}
    for k, pts in W.items():
        ys = np.array([p[1] for p in pts]); zs = np.array([p[2] for p in pts]); xs = np.array([p[0] for p in pts])
        low = ys.min()
        on = ys < low + tol
        # 地面の流れを足した位置(固定なら一定)。前 = -z。地面は 1 周期で stride だけ後ろ(+z)へ流れる
        fixed = zs - stride * np.arange(n) / n
        worst = side = 0.0
        if on.any():
            # 周期をまたぐ接地を 1 つにまとめるため、接地していない所から数え始める
            start = next((j for j in range(n) if not on[j]), 0)
            run, runx = [], []
            for q in range(n + 1):
                j = (start + q) % n
                if q < n and on[j]:
                    run.append(fixed[j] - (stride if j < start else 0.0)); runx.append(xs[j])
                else:
                    if len(run) > 1: worst = max(worst, max(run) - min(run)); side = max(side, max(runx) - min(runx))
                    run, runx = [], []
        rep[k] = (float(on.mean()), float(worst), float(low), float(side))
    return rep


# ------------------------------------------------------------------ 四つ足
class Quad:
    """四つ足の骨組み(狼・猪)。骨の名前の約束:
    body(体全体)> chest(胸郭)> scapula_f?(肩甲骨)> arm_f?(上腕)> forearm_f?(前腕)> pastern_f?(中手)> paw_f?(指)
                 > loin(腰と骨盤)> thigh_h?(大腿)> shin_h?(下腿)> hock_h?(中足)> paw_h?(指)   (? = l / r)
    接地点は paw の付け根(指の付け根の肉球)。指の骨は接地中は地面に平らに置く。
    """
    LEGS = ('fl', 'fr', 'hl', 'hr')

    def __init__(self, sk, scap_follow=0.35, fore_follow=0.45, hind_follow=0.55):
        self.sk = sk
        self.scap_follow, self.fore_follow, self.hind_follow = scap_follow, fore_follow, hind_follow
        self.legs = {}
        for s_ in ('l', 'r'):
            self.legs['f' + s_] = Leg(sk, 'arm_f' + s_, 'forearm_f' + s_, ['pastern_f' + s_, 'paw_f' + s_], +1)
            self.legs['h' + s_] = Leg(sk, 'thigh_h' + s_, 'shin_h' + s_, ['hock_h' + s_, 'paw_h' + s_], -1)
        P, A = sk.fk()
        self.P0, self.A0 = P, A
        self.contact0 = {k: P['paw_' + k] for k in self.LEGS}
        self.body_f = P['body'][0]
        self.arm_f = self.contact0['fl'][0] - self.body_f      # 体の要の点から前足までの前後の距離
        self.arm_h = self.body_f - self.contact0['hl'][0]
        self.scap0 = {k: limb_angle(P, 'scapula_' + k, self.contact0[k]) for k in ('fl', 'fr')}
        self.limb0 = {k: limb_angle(P, self.legs[k].upper, self.contact0[k]) for k in self.LEGS}

    def trunk(self, pose, dy_f=0.0, dy_h=0.0, flex=0.0, pitch=0.0, dy=0.0, df=0.0):
        """体幹: 前(肩)と後ろ(腰)の上下 dy_f・dy_h(px)から、体の上下と前後の傾きを決める。flex: 背の丸め(度。正 = 丸める)。"""
        sn = max(-0.5, min(0.5, (dy_h - dy_f) / (self.arm_f + self.arm_h)))
        pose.p('body', y=dy_f + self.arm_f * sn + dy, z=-df).r('body', x=math.degrees(math.asin(sn)) + pitch)
        if flex:
            pose.r('chest', x=flex * 0.3).r('loin', x=-flex * 0.7)
        return pose

    def place(self, pose, contacts=None, swing=None, flexf=55.0, flexh=45.0, curl=55.0, lean=None, distal=None):
        """体幹を入れた pose に、4 本の脚を書く。contacts: {脚: (前, 上)}(無い脚は休めの接地点)、swing: {脚: 遊脚の割合 0..1}。

        肩甲骨は脚の向きに少し付いて回る。中手・中足の角度は脚の向きに付いて変わり、遊脚の間は手首・かかとを畳む(flexf・flexh 度)。
        指は接地中は地面に平ら、遊脚の間は後ろへ巻く(curl 度)。戻り値: 接地している脚が届かなかった長さの最大(px)。
        distal: {脚: (中手・中足の角度, 指の角度)}(世界の角度。0 = 真下、-90 = 前へ寝かせる)。伏せた姿勢など、先の骨を地面に寝かせる時に使う。
        """
        contacts, swing, sk, distal = contacts or {}, swing or {}, self.sk, distal or {}
        P, A = sk.fk(pose)
        miss = 0.0
        for k in self.LEGS:
            leg = self.legs[k]
            c = contacts.get(k, self.contact0[k])
            s = swing.get(k)
            # 畳むのは遊脚の前半(離れた直後に一番畳み、着地の前には伸ばし終える)
            bump = math.sin(math.pi * min(1.0, s / 0.8)) ** 1.2 if s is not None else 0.0
            fore = k[0] == 'f'
            meta0, paw0 = self.A0[leg.distal[0]], self.A0[leg.distal[1]]
            scap = self.scap_follow * (limb_angle(P, 'scapula_' + k, c) - self.scap0[k]) if fore else 0.0
            follow = self.fore_follow if fore else self.hind_follow
            best = None
            # 届かない時は、肩甲骨をもっと回し(前脚)、中手・中足を脚の向きへもっと寄せる(伸び切る直前の脚の形)
            for it in range(12):
                trial = Pose({b_: dict(e) for b_, e in pose.items()})
                if fore:
                    trial.r('scapula_' + k, x=scap)
                    P2, A2 = sk.fk(trial)
                else:
                    P2, A2 = P, A
                lam = limb_angle(P2, leg.upper, c) - self.limb0[k]
                meta = meta0 + follow * lam + (flexf if fore else flexh) * bump
                paw = paw0 + curl * bump + (meta - meta0) * 0.6 * bump
                if k in distal: meta, paw = distal[k]
                mi = leg.solve(trial, P2, A2, c, [meta, paw])
                if best is None or mi < best[0] - 1e-9: best = (mi, trial)
                if mi <= 1e-6: break
                if fore: scap += (-3.0 if c[0] > P2[leg.upper][0] else 3.0)
                follow = min(1.0, follow + 0.08)
            mi, trial = best
            for b_ in ['scapula_' + k] if fore else []:
                pose[b_] = trial[b_]
            for b_ in [leg.upper, leg.lower] + leg.distal:
                pose[b_] = trial[b_]
            if s is None: miss = max(miss, mi)
        return miss

    def gait(self, L, stride, duty, phase, trunk, lift=(2.2, 2.0), shift=(0.0, 0.0), extra=None, **kw):
        """歩容の関数 t → Pose。phase: {脚: 着地の位相}、trunk(p) → Quad.trunk の引数、extra(pose, p): 頭・尾などを足す。"""
        def fn(t):
            p = (t / L) % 1.0
            pose = Pose()
            self.trunk(pose, **trunk(p))
            contacts, swing = {}, {}
            for k in self.LEGS:
                fore = k[0] == 'f'
                c0 = self.contact0[k]
                c, st, sw = foot_path((p - phase[k]) % 1.0, duty, stride, c0[0] + shift[0 if fore else 1], lift[0 if fore else 1], c0[1])
                contacts[k] = c
                if sw is not None: swing[k] = sw
            fn.miss = max(getattr(fn, 'miss', 0.0), self.place(pose, contacts, swing, **kw))
            if extra: extra(pose, p)
            return pose
        return fn


# ------------------------------------------------------------------ 二足
class Biped:
    """二足の骨組み(ゴブリン・番人)。骨の名前の約束:
    body(骨盤。体全体)> thigh_?(大腿)> shin_?(下腿)> foot_?(足。足首が要の点)   (? = l / r)
    body > torso(腰から上)> …(頭・腕は呼ぶ側が動かす)
    足は蹠行(足の裏で立つ): かかとで着き、足の裏が着き、かかとが上がって指の付け根(ball)で蹴る。
    heel・ball: 足首から、かかとの接地点・指の付け根の接地点までの前後の距離(px)。
    """

    def __init__(self, sk, heel, ball):
        self.sk, self.heel, self.ball = sk, heel, ball
        self.legs = {s: Leg(sk, 'thigh_' + s, 'shin_' + s, ['foot_' + s], -1) for s in ('l', 'r')}
        P, A = sk.fk()
        self.P0, self.A0 = P, A
        self.ankle0 = {s: P['foot_' + s] for s in ('l', 'r')}
        self.ah = P['foot_l'][1]                    # 足首の高さ
        self.side = {s: sk.side['thigh_' + s] for s in ('l', 'r')}
        self.leg_len = P['thigh_l'][1] - self.ah

    def ankle(self, x, ang, ground=0.0):
        """足の基準の位置 x(足の裏が平らな時の足首の前後)と足の角度(正 = かかとが上がる)から、足首の位置。
        かかとが上がっている間は指の付け根が、つま先が上がっている間はかかとが地面に固定される。"""
        if ang >= 0:
            piv, tip = (x + self.ball, ground), (self.ball, -self.ah)
        else:
            piv, tip = (x - self.heel, ground), (-self.heel, -self.ah)
        t = rot2(tip, ang)
        return (piv[0] - t[0], piv[1] - t[1])

    def place(self, pose, feet=None, yaw=0.0, roll=0.0, lat=0.0, zsign=1.0, air=()):
        """body(と torso)を入れた pose に、両脚を書く。feet: {l/r: (足首の位置 (前, 上), 足の角度)}(無い脚は休めの位置で平ら)。
        yaw・roll: 骨盤の回し(度)。脚は逆へ回して前後の面に保つ。lat: 体の横への寄り(px)。足を元の所に残すよう、脚を傾ける。"""
        feet, sk = feet or {}, self.sk
        P, A = sk.fk(pose)
        miss = 0.0
        for s in ('l', 'r'):
            leg = self.legs[s]
            (tf, tu), ang = feet.get(s, (self.ankle0[s], 0.0))
            P2 = dict(P)
            H = P[leg.upper]
            P2[leg.upper] = (H[0] + self.side[s] * math.sin(math.radians(yaw)), H[1])
            mi = leg.solve(pose, P2, A, (tf, tu), [self.A0[leg.distal[0]] + ang])
            if s not in air: miss = max(miss, mi)
            pose.r(leg.upper, y=-yaw, z=-roll + zsign * math.degrees(math.atan2(lat, self.leg_len)))
        return miss

    def gait(self, L, stride, duty, body, lift=2.0, strike=15.0, toe_off=50.0, shift=0.0, extra=None, yaw=8.0, roll=3.0, sway=0.4, zsign=1.0, phase_l=0.0):
        """歩容の関数 t → Pose。body(p) → dict(dy, df, lean)。strike: 着地の時につま先が上がる角度、toe_off: 蹴る時にかかとが上がる角度。
        yaw: 骨盤の回し(振り出す側の腰が前へ出る)、roll: 骨盤の傾き、sway: 支える足の側への体の寄り(px)。"""
        ph = {'l': phase_l, 'r': phase_l + 0.5}
        A_ = stride * duty

        def foot(p_leg, f0):
            if p_leg < duty:
                s = p_leg / duty
                ang = strike * (-1 + sm(s / 0.18)) if s < 0.18 else (toe_off * sm((s - 0.55) / 0.45) if s > 0.55 else 0.0)
                return self.ankle(f0 + A_ * (0.5 - s), ang), ang, None
            s = (p_leg - duty) / (1 - duty)
            a0, a1 = self.ankle(f0 - A_ / 2, toe_off), self.ankle(f0 + A_ / 2, -strike)
            m = -stride * (1 - duty)
            f = hermite(s, a0[0], a1[0], m, m)
            u = a0[1] + (a1[1] - a0[1]) * sm(s) + lift * math.sin(math.pi * s ** 0.8) ** 1.2
            ang = toe_off + (-strike - toe_off) * sm(s / 0.9)
            return (f, u), ang, s

        def fn(t):
            p = (t / L) % 1.0
            pose = Pose()
            b = body(p)
            yw = yaw * math.cos(2 * math.pi * (p - ph['l']))
            # 支える足の側へ寄る: 左の接地の真ん中で左へ
            lat = sway * math.cos(2 * math.pi * (p - ph['l'] - duty / 2))
            rl = -roll * math.cos(2 * math.pi * (p - ph['l'] - duty / 2))
            pose.p('body', x=lat, y=b.get('dy', 0.0), z=-b.get('df', 0.0)).r('body', y=yw, z=rl)
            pose.r('torso', x=b.get('lean', 0.0), y=-yw * 1.4, z=-rl * 0.8)
            feet, air = {}, []
            for s in ('l', 'r'):
                a, ang, sw = foot((p - ph[s]) % 1.0, self.ankle0[s][0] + shift)
                feet[s] = (a, ang)
                if sw is not None: air.append(s)
            fn.miss = max(getattr(fn, 'miss', 0.0), self.place(pose, feet, yaw=yw, roll=rl, lat=lat, zsign=zsign, air=air))
            if extra: extra(pose, p, yw)
            return pose
        return fn


# ------------------------------------------------------------------ 八つ足(蜘蛛)
class Spider:
    """八つ足の骨組み(棘蜘蛛・女王蜘蛛)。骨の名前の約束:
    body(頭胸部。体全体)> coxa_<s><i>(付け根。y 回転 = 脚の水平の向き)> femur_<s><i>(z 回転 = 上げ下げ)> tibia_<s><i>(z 回転 = 膝)
    (<s> = l / r、<i> = 0 前 〜 3 後ろ)。接地点 = 脛の先(tip: 脛の要の点からのずれ、geo の座標)。
    脚は体の横へ張り出すので、横から見た平面では解けない。書き出した geo を読み、world_points と同じ組み立て(GeckoLib と同じ行列)で
    3 つの角度を数値の逆運動学(減衰つきの最小二乗)で解く。座標は world_points と同じ (右, 上, 後ろ) px、地面 = 上 0。
    """
    LEGS = tuple(s + str(i) for s in 'lr' for i in range(4))

    def __init__(self, geo_path, tip):
        g = json.load(open(geo_path))['minecraft:geometry'][0]
        self.bones = {b['name']: b for b in g['bones']}
        self.tip = tip
        self.sol = {k: np.zeros(3) for k in self.LEGS}
        self.rest = {k: self.foot(Pose(), k) for k in self.LEGS}
        # 休めの接地点: 休みの姿勢の脛の先を、地面(上 0)へ下ろした所
        self.home = {k: np.array([v[0], 0.0, v[2]]) for k, v in self.rest.items()}

    def _local(self, name, e):
        b = self.bones[name]
        px, py, pz = b['pivot']; piv = np.array([-px, py, pz])
        r = b.get('rotation', [0, 0, 0]); add = e.get('rotation', (0, 0, 0)); pp = e.get('position', (0, 0, 0))
        Rm = _rz(math.radians(r[2] + add[2])) @ _ry(-math.radians(r[1] + add[1])) @ _rx(-math.radians(r[0] + add[0]))
        A = np.eye(4); A[:3, :3] = Rm; A[:3, 3] = piv - Rm @ piv + np.array([-pp[0], pp[1], pp[2]])
        return A

    def _chain(self, name, pose):
        A = self._local(name, pose.get(name, {}))
        p = self.bones[name].get('parent')
        return self._chain(p, pose) @ A if p else A

    def _tip(self, base, k, ang):
        """base: coxa の親までの行列。ang: (coxa の y, femur の z, tibia の z) の足し分。"""
        A = base @ self._local('coxa_' + k, {'rotation': (0, ang[0], 0)})
        A = A @ self._local('femur_' + k, {'rotation': (0, 0, ang[1])})
        A = A @ self._local('tibia_' + k, {'rotation': (0, 0, ang[2])})
        px, py, pz = self.bones['tibia_' + k]['pivot']; d = self.tip[k]
        return (A @ np.array([-(px + d[0]), py + d[1], pz + d[2], 1.0]))[:3]

    def foot(self, pose, k):
        base = self._chain(self.bones['coxa_' + k]['parent'], pose)
        e = lambda b, i: pose.get(b + k, {}).get('rotation', (0, 0, 0))[i]
        return self._tip(base, k, (e('coxa_', 1), e('femur_', 2), e('tibia_', 2)))

    def solve(self, pose, k, target):
        """脚 k の 3 つの角度を、脛の先が target(右, 上, 後ろ)に来るように解いて pose に書く。戻り値: 残ったずれ(px)。
        前の答えから始めた時と、休みの姿勢から始めた時の良いほうを取る(膝が裏返った答えへ落ちない)。"""
        base = self._chain(self.bones['coxa_' + k]['parent'], pose)
        target = np.asarray(target, dtype=np.float64)
        best = None
        for x0 in (self.sol[k], np.zeros(3)):
            x, e = self._lm(base, k, x0.copy(), target)
            x = (x + 180.0) % 360.0 - 180.0          # 一周ぶんの回し過ぎを戻す(動きの補間で脚が回らないように)
            # 膝(脛の付け根)が付け根より下へ落ちた答え(裏返った膝)は、ずれが大きい扱いにする
            score = e + (100.0 if self._knee(base, k, x) < self._knee(base, k, np.zeros(3)) - 6.0 else 0.0) + 1e-4 * float(np.abs(x).sum())
            if best is None or score < best[2]: best = (x, e, score)
        x, e, _ = best
        self.sol[k] = x
        pose.r('coxa_' + k, y=x[0]).r('femur_' + k, z=x[1]).r('tibia_' + k, z=x[2])
        return e

    def _knee(self, base, k, ang):
        """膝(脛の付け根)の高さ。"""
        A = base @ self._local('coxa_' + k, {'rotation': (0, ang[0], 0)}) @ self._local('femur_' + k, {'rotation': (0, 0, ang[1])})
        px, py, pz = self.bones['tibia_' + k]['pivot']
        return float((A @ np.array([-px, py, pz, 1.0]))[1])

    def _lm(self, base, k, x, target):
        """Levenberg–Marquardt。戻り値: (角度, ずれ)。"""
        err = self._tip(base, k, x) - target
        lam = 0.1
        for _ in range(120):
            n = np.linalg.norm(err)
            if n < 1e-3: break
            J = np.zeros((3, 3))
            for i in range(3):
                dx = np.zeros(3); dx[i] = 0.05
                J[:, i] = (self._tip(base, k, x + dx) - self._tip(base, k, x - dx)) / 0.1
            step = np.clip(-np.linalg.solve(J.T @ J + lam * np.eye(3), J.T @ err), -15, 15)
            e2 = self._tip(base, k, x + step) - target
            if np.linalg.norm(e2) < n:
                x, err, lam = x + step, e2, max(1e-4, lam * 0.3)
            else:
                lam *= 5
                if lam > 1e6: break
        return x, float(np.linalg.norm(err))

    def place(self, pose, targets=None):
        """体を入れた pose に 8 本の脚を書く。targets: {脚: (右, 上, 後ろ)}(無い脚は休めの接地点)。戻り値: ずれの最大(px)。"""
        targets = targets or {}
        return max(self.solve(pose, k, targets.get(k, self.home[k])) for k in self.LEGS)

    def gait(self, L, stride, duty, phase, body=None, lift=2.0, extra=None):
        """歩容の関数 t → Pose。phase: {脚: 着地の位相}、body(pose, p): 体を動かす、extra(pose, p): 牙・腹などを足す。"""
        def fn(t):
            p = (t / L) % 1.0
            pose = Pose()
            if body: body(pose, p)
            tg = {}
            for k in self.LEGS:
                h = self.home[k]
                (f, u), _, _ = foot_path((p - phase[k]) % 1.0, duty, stride, -h[2], lift, 0.0)
                tg[k] = (h[0], u, -f)
            fn.miss = max(getattr(fn, 'miss', 0.0), self.place(pose, tg))
            if extra: extra(pose, p)
            return pose
        return fn
