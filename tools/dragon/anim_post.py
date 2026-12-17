"""動きの仕上げ(gen_anims.py の write から呼ぶ)。標本化した動きを 0.05 秒刻みに読み直し、関節の約束事を足してから間引き直す。

- 腰から回る: 体のひねりの一部を腰へ移し、腰→胸の順に少し先行させる(脚は腰のひねりを打ち消して足を据える)
- 予備の沈み・着地の吸収: 当たりの表(TIMING)の時刻から、溜めの出だしと当たりの直後に腰を沈める
- 重心: 前に出た足の側へ腰を寄せる
- 肘・手首の遅れと行き過ぎ: 前腕・手(番犬は頭)をばねで追わせる(遅れの分だけ先の時刻を入力にして当たりの時刻は保つ)
- 頭の安定: 体の速い揺れの一部を頭で打ち消す(ゆっくりした姿勢の変化はそのまま)
- 揺れ物: 外套・裾・尾が体の回転に遅れてついてくる
- 接地: 床へめり込む足を二関節の逆運動学で床の上へ戻す(膝が曲がる)。足先の向きは保つ

回転は度・Java の ModelPart と同じ向き(x 正=前へ傾く/脚を後ろへ)。位置は 1/16 ブロック、y 正が上、z 負が前。
"""
import math

STEP = 0.05
# 間引きの許し(回転は度、位置は 1/16 ブロック)。GeckoLib は直線で補間するので、これ以内のずれは見分けられない
TOL_ROT, TOL_POS = 0.8, 0.05


def num(x, nd):
    v = round(float(x), nd)
    return int(v) if v == int(v) else v
# 仕上げを掛けない動き(倒れる・起き上がる・跪くなど、床との関係を作り込んだもの)
SKIP = ('death', 'down', 'spawn', 'birth', 'fx', 'hurt', 'stunned', 'wipe', 'pray', 'stagger', 'stagger_b', 'stagger_l', 'stagger_r')
CLOTH = ('cape', 'cape2', 'cape3', 'tabard_f', 'tabard_b', 'robe_f', 'robe_b', 'skirt_f', 'skirt_b', 'tunic_f', 'tunic_b', 'kilt_f', 'kilt_b',
         'coat_r', 'coat_l', 'coat_r2', 'coat_l2', 'scarf', 'scarf2', 'veil', 'plume', 'beard', 'ribbon')
TAILS = ('tail', 'tail0', 'tail1', 'tail2', 'tail3')
SPRING_BIPED = ('right_forearm', 'left_forearm', 'right_hand', 'left_hand')
SPRING_HOUND = ('head', 'head_l', 'head_r')
# 膝の曲がる向き(+1: 膝が前=脛が後ろへ折れる、-1: 逆関節)。決まらない時の既定
BEND = {'labyrinth_lord': -1}
# 空中の動き(足を床へ合わせない・溜めの沈みを入れない)。gen_anims_fafnir.py が決める
AIR = ()


# ------------------------------------------------------------------ 読み直しと書き戻し
def keyed(kf, t):
    ks = sorted((float(k), v) for k, v in kf.items())
    if t <= ks[0][0]: return list(ks[0][1])
    for (t0, v0), (t1, v1) in zip(ks, ks[1:]):
        if t <= t1:
            a = (t - t0) / (t1 - t0) if t1 > t0 else 1.0
            return [p + (q - p) * a for p, q in zip(v0, v1)]
    return list(ks[-1][1])


def decode(a):
    L = a['animation_length']
    n = max(2, int(round(L / STEP)))
    T = [L * i / n for i in range(n + 1)]
    ch = {}
    for b, chans in a['bones'].items():
        for c, kf in chans.items():
            ch[(b, c)] = [keyed(kf, t) for t in T]
    return T, ch


def get(ch, T, b, c):
    if (b, c) not in ch:
        ch[(b, c)] = [[1.0, 1.0, 1.0] if c == 'scale' else [0.0, 0.0, 0.0] for _ in T]
    return ch[(b, c)]


def at(seq, T, t):
    """seq を時刻 t で読む(端は止める)。"""
    L = T[-1]
    t = min(L, max(0.0, t))
    f = t / L * (len(T) - 1)
    i = min(len(T) - 2, int(f))
    a = f - i
    return [p + (q - p) * a for p, q in zip(seq[i], seq[i + 1])]


def encode(a, T, ch, compact):
    bones = {}
    for (b, c), seq in sorted(ch.items()):
        seq2 = [(t, [num(x, 1 if c == 'rotation' else 2) for x in v]) for t, v in zip(T, seq)]
        dflt = [1.0, 1.0, 1.0] if c == 'scale' else [0.0, 0.0, 0.0]
        if c not in a['bones'].get(b, {}) and all(all(abs(x - d) < (0.3 if c == 'rotation' else 0.02) for x, d in zip(v, dflt)) for _, v in seq2):
            continue  # 仕上げで生まれたが動いていない通り道は書かない
        bones.setdefault(b, {})[c] = {'%.4g' % t: v for t, v in compact(seq2, TOL_ROT if c == 'rotation' else TOL_POS)}
    a['bones'] = bones


# ------------------------------------------------------------------ 骨組み(geo)
class Rig:
    def __init__(self, geo):
        g = geo['minecraft:geometry'][0]
        self.bones = {b['name']: b for b in g['bones']}
        self.parent = {n: b.get('parent') for n, b in self.bones.items()}
        self.pivot = {n: b['pivot'] for n, b in self.bones.items()}
        self.rest = {n: (b.get('rotation') or [0, 0, 0]) for n, b in self.bones.items()}
        self.chains = self._chains()
        self.biped = 'hips' in self.bones and 'body' in self.bones
        self.quad = any(c[0].startswith('leg_') for c in self.chains)

    def path(self, n):
        out = []
        while n:
            out.append(n)
            n = self.parent.get(n)
        return out[::-1]

    def _chains(self):
        kids = {}
        for n, p in self.parent.items(): kids.setdefault(p, []).append(n)
        out = []
        for n in self.bones:
            if n.endswith('_leg') or (n.startswith('leg_') and len(n) == 6):
                side = n[:-4] if n.endswith('_leg') else n[4:]
                names = [n]
                for nxt in ((side + '_shin', side + '_foot') if n.endswith('_leg') else ('shin_' + side, 'hock_' + side, 'paw_' + side)):
                    if nxt in self.bones and self.parent[nxt] == names[-1]: names.append(nxt)
                if len(names) >= 2: out.append(names)
        return out

    def low_point(self, bone):
        """骨の箱の一番低い角(骨の軸の空間で、要の点からのずれ (z, y))。休みの姿勢で求める。"""
        best = None
        ang = sum(self.rest[b][0] for b in self.path(bone))
        for c in self.bones[bone].get('cubes', []):
            o, s = c['origin'], c['size']
            cp, cr = c.get('pivot', [0, 0, 0]), (c.get('rotation') or [0, 0, 0])[0]
            for dz in (0, s[2]):
                for dy in (0, s[1]):
                    z, y = o[2] + dz, o[1] + dy
                    z, y = rot((z - cp[2], y - cp[1]), cr)
                    z, y = z + cp[2] - self.pivot[bone][2], y + cp[1] - self.pivot[bone][1]
                    # 休みの姿勢の世界での高さで比べる
                    wz, wy = rot((z, y), ang)
                    if best is None or wy < best[0]: best = (wy, (z, y))
        return best[1] if best else (0.0, 0.0)


def rot(v, deg):
    """x 軸まわりの回転(z, y)。正=上向きのものは前(-z)へ、下向きのものは後ろ(+z)へ。"""
    z, y = v
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return (z * c - y * s, z * s + y * c)


def fk(rig, ch, i, bone):
    """骨 bone の要の点の位置(z, y)と、骨の傾き(度)。"""
    W, A = None, 0.0
    prev = None
    for b in rig.path(bone):
        pv = rig.pivot[b]
        pos = ch[(b, 'position')][i] if (b, 'position') in ch else [0, 0, 0]
        r = ch[(b, 'rotation')][i][0] if (b, 'rotation') in ch else 0.0
        if W is None:
            W = (pv[2] + pos[2], pv[1] + pos[1])
        else:
            off = rot((pv[2] - rig.pivot[prev][2] + pos[2], pv[1] - rig.pivot[prev][1] + pos[1]), A)
            W = (W[0] + off[0], W[1] + off[1])
        A += rig.rest[b][0] + r
        prev = b
    return W, A


def tilt_ok(rig, ch, i, bone):
    """倒れ・横転の最中は接地させない。"""
    for b in rig.path(bone):
        if (b, 'rotation') not in ch: continue
        x, y, z = ch[(b, 'rotation')][i]
        if abs(z) > 15: return False
        if b == 'root' and abs(x) > 20: return False
    if ('root', 'position') in ch and ch[('root', 'position')][i][1] < -8: return False  # 跪く・伏せる
    return True


# ------------------------------------------------------------------ 仕上げ
def finish(name, key, a, rig, timing, compact):
    short = key.rsplit('.', 1)[-1]
    T, ch = decode(a)
    if short in SKIP:  # 仕上げは掛けず、間引きだけ揃える
        encode(a, T, ch, compact)
        return
    loop = a.get('loop') is True
    air = short in AIR
    if not loop and short not in ('idle',) and not air:
        hits = timing.get(key, {}).get('hits', [])
        if rig.biped:
            hips_lead(rig, T, ch)
            dip(rig, T, ch, hits, name)
            weight(rig, T, ch)
            spring(T, ch, SPRING_BIPED)
            steady_head(rig, T, ch)
        elif rig.quad:
            dip(rig, T, ch, hits, name)
            spring(T, ch, SPRING_HOUND)
        drag(rig, T, ch)
    if not air: ground(rig, T, ch, name)
    encode(a, T, ch, compact)


def hips_lead(rig, T, ch):
    """体のひねり(y)の35%を腰へ移し、腰は0.08秒・胸は0.04秒先の姿勢を取る(下から上へ回る)。脚は腰のひねりを打ち消す。"""
    if ('body', 'rotation') not in ch: return
    body = [list(v) for v in ch[('body', 'rotation')]]
    hips = [list(v) for v in get(ch, T, 'hips', 'rotation')]
    nh, nb = [], []
    for t in T:
        b8, b4, h8 = at(body, T, t + 0.08), at(body, T, t + 0.04), at(hips, T, t + 0.08)
        nh.append([h8[0], h8[1] + 0.35 * b8[1], h8[2]])
        nb.append([at(body, T, t + 0.03)[0], 0.65 * b4[1], b4[2]])
    for i in range(len(T)):
        d = nh[i][1] - hips[i][1]
        for leg in ('right_leg', 'left_leg'):
            if leg in rig.bones: get(ch, T, leg, 'rotation')[i][1] -= d
    ch[('hips', 'rotation')] = nh
    ch[('body', 'rotation')] = nb


def dip(rig, T, ch, hits, name):
    """溜めの出だしに膝を沈めてから伸び上がり、当たりの直後に重さを受けて沈む(腰を下げれば接地で膝が曲がる)。"""
    if not hits: return
    legs = rig.chains[0] if rig.chains else None
    if not legs: return
    hip = rig.pivot[legs[0]][1]
    d = 0.17 * hip / 2  # 脚の長さに比例(人型で約1.15)
    first = hits[0]
    pos = get(ch, T, 'root', 'position')
    for i, t in enumerate(T):
        k = 0.0
        a0, a1, a2 = 0.0, min(0.18, first * 0.3), min(0.42, first * 0.65)
        if t <= a1: k += smooth(t / a1) if a1 > 0 else 0
        elif t <= a2: k += 1 - smooth((t - a1) / (a2 - a1))
        for h in hits:  # 着地・当たりの重さ
            b0, b1, b2 = h, h + 0.06, h + 0.36
            if b0 < t <= b1: k += 0.8 * smooth((t - b0) / (b1 - b0))
            elif b1 < t <= b2: k += 0.8 * (1 - smooth((t - b1) / (b2 - b1)))
        pos[i][1] -= d * k


def smooth(x):
    x = min(1.0, max(0.0, x))
    return x * x * (3 - 2 * x)


def weight(rig, T, ch):
    """前に出た脚の側へ腰を寄せ(最大0.6)、少し傾ける。"""
    if 'right_leg' not in rig.bones or 'left_leg' not in rig.bones: return
    r, l = get(ch, T, 'right_leg', 'rotation'), get(ch, T, 'left_leg', 'rotation')
    if all(abs(a[0] - b[0]) < 1 for a, b in zip(r, l)): return
    pos, rr = get(ch, T, 'hips', 'position'), get(ch, T, 'hips', 'rotation')
    for i in range(len(T)):
        d = l[i][0] - r[i][0]          # 正: 右脚が前
        k = max(-1.0, min(1.0, d / 40.0))
        pos[i][0] += -0.6 * k          # 右脚は x 負の側
        rr[i][2] += 3.0 * k


def spring(T, ch, bones):
    """ばね(固有振動数3.5Hz・減衰0.6)で遅れて追い、少し行き過ぎて戻る。遅れの分は入力を先の時刻にして打ち消す。"""
    w, z = 2 * math.pi * 3.5, 0.6
    lag = 2 * z / w
    sub = 10
    dt = STEP / sub
    for b in bones:
        if (b, 'rotation') not in ch: continue
        seq = ch[(b, 'rotation')]
        L = T[-1]
        out = []
        y = list(at(seq, T, lag))
        v = [0.0, 0.0, 0.0]
        for i, t in enumerate(T):
            if i > 0:
                for s in range(sub):
                    tt = T[i - 1] + (s + 1) * dt
                    u = at(seq, T, min(L, tt + lag))
                    for k in range(3):
                        acc = w * w * (u[k] - y[k]) - 2 * z * w * v[k]
                        v[k] += acc * dt
                        y[k] += v[k] * dt
            out.append(list(y))
        # 元の姿勢からのずれは最大12度(速い振りで刃の向きが変わりすぎない)。終わりは元の姿勢へ寄せる(つなぎ目で跳ねない)
        n = len(T)
        for i in range(n):
            f = smooth((T[i] - (L - 0.15)) / 0.15) if L > 0.3 else 0
            out[i] = [q + max(-12.0, min(12.0, p - q)) * (1 - f) for p, q in zip(out[i], seq[i])]
        ch[(b, 'rotation')] = out


def steady_head(rig, T, ch):
    """体の速い揺れ(0.3秒の均しとの差)の35%を頭で打ち消す。"""
    if 'head' not in rig.bones: return
    parents = [b for b in rig.path('head') if b != 'head']
    tot = [[sum((ch[(b, 'rotation')][i][k] if (b, 'rotation') in ch else 0.0) for b in parents) for k in range(2)] for i in range(len(T))]
    win = int(round(0.15 / STEP))
    head = get(ch, T, 'head', 'rotation')
    for i in range(len(T)):
        lo, hi = max(0, i - win), min(len(T), i + win + 1)
        for k in range(2):
            avg = sum(tot[j][k] for j in range(lo, hi)) / (hi - lo)
            head[i][k] -= 0.35 * (tot[i][k] - avg)


def drag(rig, T, ch):
    """揺れ物: 親の傾き・ひねりの変化(0.1秒前との差)に遅れてついてくる。"""
    def world(b, i, k):
        return sum((ch[(p, 'rotation')][i][k] if (p, 'rotation') in ch else 0.0) for p in rig.path(b)[:-1])
    lagN = int(round(0.1 / STEP))
    for b in CLOTH + TAILS:
        if b not in rig.bones: continue
        r = get(ch, T, b, 'rotation')
        tail = b in TAILS
        for i in range(len(T)):
            j = max(0, i - lagN)
            dx = world(b, i, 0) - world(b, j, 0)
            dy = world(b, i, 1) - world(b, j, 1)
            r[i][0] -= (0.5 if tail else 0.7) * dx
            if tail or b.startswith('cape'): r[i][1] -= 0.6 * dy


def ground(rig, T, ch, name):
    """床へめり込む足先を床の上へ戻す(二関節の逆運動学)。足首から先は世界での向きを保つ。"""
    if not rig.chains: return
    for chain in rig.chains:
        thigh, shin, rest = chain[0], chain[1], chain[2:]
        end_bone = chain[-1]
        low = rig.low_point(end_bone)
        # 休みの姿勢の足先の高さ = 床
        base = {(b, 'rotation'): [[0.0, 0.0, 0.0]] for b in rig.path(end_bone)}
        W0, A0 = fk(rig, base, 0, end_bone)
        floor = W0[1] + rot(low, A0)[1]
        default = BEND.get(name, 1)
        for i in range(len(T)):
            if not tilt_ok(rig, ch, i, end_bone): continue
            We, Ae = fk(rig, ch, i, end_bone)
            E = (We[0] + rot(low, Ae)[0], We[1] + rot(low, Ae)[1])
            if E[1] >= floor - 0.05: continue
            H, Ap = fk(rig, ch, i, thigh)
            Ap -= rig.rest[thigh][0] + (ch[(thigh, 'rotation')][i][0] if (thigh, 'rotation') in ch else 0.0)
            Ea = (E[0], floor)
            if rest:  # 足首から先はそのまま動かす: 足首の目標 = 足先の目標 - (足首→足先)
                Wa, _ = fk(rig, ch, i, rest[0])
                target = (Ea[0] - (E[0] - Wa[0]), Ea[1] - (E[1] - Wa[1]))
                L2v = (rig.pivot[rest[0]][2] - rig.pivot[shin][2], rig.pivot[rest[0]][1] - rig.pivot[shin][1])
            else:  # 脛の先(足先の角)まで
                target = Ea
                L2v = low
            L1v = (rig.pivot[shin][2] - rig.pivot[thigh][2], rig.pivot[shin][1] - rig.pivot[thigh][1])
            L1, L2 = math.hypot(*L1v), math.hypot(*L2v)
            a1 = math.degrees(math.atan2(L1v[0], -L1v[1]))   # 休みの向き(真下からの角度、後ろが正)
            a2 = math.degrees(math.atan2(L2v[0], -L2v[1]))
            Dz, Dy = target[0] - H[0], target[1] - H[1]
            dlen = math.hypot(Dz, Dy)
            if dlen >= L1 + L2 - 1e-3 or dlen < abs(L1 - L2) + 1e-3: continue
            g = math.degrees(math.atan2(Dz, -Dy))
            ca = (L1 * L1 + dlen * dlen - L2 * L2) / (2 * L1 * dlen)
            ck = (L1 * L1 + L2 * L2 - dlen * dlen) / (2 * L1 * L2)
            a = math.degrees(math.acos(max(-1, min(1, ca))))
            bend = 180 - math.degrees(math.acos(max(-1, min(1, ck))))
            # 曲げる向き: 今の脛の折れ方に合わせる(はっきりしなければ既定)
            rt = ch[(thigh, 'rotation')][i][0] if (thigh, 'rotation') in ch else 0.0
            rs = ch[(shin, 'rotation')][i][0] if (shin, 'rotation') in ch else 0.0
            cur = rig.rest[shin][0] + rs + (a2 - a1)
            s = (1 if cur > 0 else -1) if abs(cur) > 4 else default
            seg1 = g - s * a
            seg2 = seg1 + s * bend
            # 世界の角度(骨の傾き + 休みの向き)から、骨ごとの動きの回転へ
            new_t = seg1 - a1 - Ap - rig.rest[thigh][0]
            phiT = Ap + rig.rest[thigh][0] + new_t
            new_s = seg2 - a2 - phiT - rig.rest[shin][0]
            phiS = phiT + rig.rest[shin][0] + new_s
            old_phiS = Ap + rig.rest[thigh][0] + rt + rig.rest[shin][0] + rs
            get(ch, T, thigh, 'rotation')[i][0] = new_t
            get(ch, T, shin, 'rotation')[i][0] = new_s
            if rest:  # 足首から先の世界の向きを保つ
                get(ch, T, rest[0], 'rotation')[i][0] -= (phiS - old_phiS)


# ------------------------------------------------------------------ 武器の通り道(当たり判定用)
def _rx(a):
    c, s = math.cos(a), math.sin(a)
    return [[1, 0, 0], [0, c, -s], [0, s, c]]


def _ry(a):
    c, s = math.cos(a), math.sin(a)
    return [[c, 0, s], [0, 1, 0], [-s, 0, c]]


def _rz(a):
    c, s = math.cos(a), math.sin(a)
    return [[c, -s, 0], [s, c, 0], [0, 0, 1]]


def _mm(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def _mv(a, v):
    return [sum(a[i][k] * v[k] for k in range(3)) for i in range(3)]


def bone_matrix(rig, ch, i, bone):
    """GeckoLib と同じ規則(geoview.py と同じ)で骨の変換を組む。返り値は (回転3x3, 平行移動)。x は鏡写し(-x)の空間。"""
    R, t = [[1, 0, 0], [0, 1, 0], [0, 0, 1]], [0.0, 0.0, 0.0]
    for b in rig.path(bone):
        px, py, pz = rig.pivot[b]
        piv = [-px, py, pz]
        rest = rig.rest[b]
        add = ch[(b, 'rotation')][i] if (b, 'rotation') in ch else [0, 0, 0]
        pp = ch[(b, 'position')][i] if (b, 'position') in ch else [0, 0, 0]
        Rl = _mm(_mm(_rz(math.radians(rest[2] + add[2])), _ry(-math.radians(rest[1] + add[1]))), _rx(-math.radians(rest[0] + add[0])))
        tl = [piv[k] - _mv(Rl, piv)[k] for k in range(3)]
        tl = [tl[0] - pp[0], tl[1] + pp[1], tl[2] + pp[2]]
        # 親の変換に続ける: M = M_parent * A_local
        t = [t[k] + _mv(R, tl)[k] for k in range(3)]
        R = _mm(R, Rl)
    return R, t


def tip_of(rig, bone):
    """骨の箱のうち、要の点から一番遠い角(鏡写しの空間)。"""
    px, py, pz = rig.pivot[bone]
    best, far = None, -1
    for c in rig.bones[bone].get('cubes', []):
        o, s = c['origin'], c['size']
        for dx in (0, s[0]):
            for dy in (0, s[1]):
                for dz in (0, s[2]):
                    gx, gy, gz = o[0] + dx, o[1] + dy, o[2] + dz
                    d = (gx - px) ** 2 + (gy - py) ** 2 + (gz - pz) ** 2
                    if d > far: far, best = d, [-gx, gy, gz]
    return best


def blade_frames(rig, a, bone, t0, t1):
    """t0〜t1 秒の、骨の要の点(握り)と先端の位置。実体の足元から見たブロック単位(左・上・前)。"""
    T, ch = decode(a)
    px, py, pz = rig.pivot[bone]
    grip, tip = [-px, py, pz], tip_of(rig, bone)
    if tip is None: return []
    out = []
    for i, t in enumerate(T):
        if t < t0 - 1e-6 or t > t1 + 1e-6: continue
        R, tr = bone_matrix(rig, ch, i, bone)
        g = [_mv(R, grip)[k] + tr[k] for k in range(3)]
        p = [_mv(R, tip)[k] + tr[k] for k in range(3)]
        # GeckoLib の空間 → 実体の向き(左 = -X、前 = -Z)。1/16 ブロック
        out.append([round(t, 3)] + [round(v / 16, 3) for v in (-g[0], g[1], -g[2], -p[0], p[1], -p[2])])
    return out
