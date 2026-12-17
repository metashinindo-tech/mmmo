"""GeckoLib の動き(.animation.json)を関数から作る小さな道具。

使い方: 時刻 t → Pose を返す関数を書き、sample() で標本化し、write() で書き出す。
回転は度(Java の向き。GeckoLib は休みの姿勢の回転に足す)、位置は 1/16 ブロックで y 正が上・z 負が前。
緩急のコツ: 溜めは長く、振りは 2〜3 コマ(0.1〜0.15 秒)、振り切ったら少し止めてから戻す(kp のキーで作る)。
"""
import json, math

PI = math.pi


def sm(x):
    x = min(1.0, max(0.0, x))
    return x * x * (3 - 2 * x)


def kp(t, keys):
    """キーの間を滑らかに補間する。keys: [(時刻, 値), ...](値は数かタプル)。"""
    if t <= keys[0][0]: return keys[0][1]
    for (t0, v0), (t1, v1) in zip(keys, keys[1:]):
        if t <= t1:
            a = sm((t - t0) / (t1 - t0)) if t1 > t0 else 1.0
            if isinstance(v0, tuple): return tuple(p + (q - p) * a for p, q in zip(v0, v1))
            return v0 + (v1 - v0) * a
    return keys[-1][1]


def S(t, L, k=1, ph=0.0):
    """周期 L の sin(k 倍の速さ、位相 ph)。"""
    return math.sin(2 * PI * (t / L * k + ph))


class Pose(dict):
    """骨ごとの rotation / position / scale。同じ骨に何度足しても加算される。"""
    def r(self, bone, x=0, y=0, z=0):
        e = self.setdefault(bone, {}); o = e.get('rotation', (0, 0, 0))
        e['rotation'] = (o[0] + x, o[1] + y, o[2] + z); return self

    def p(self, bone, x=0, y=0, z=0):
        e = self.setdefault(bone, {}); o = e.get('position', (0, 0, 0))
        e['position'] = (o[0] + x, o[1] + y, o[2] + z); return self

    def s(self, bone, k):
        e = self.setdefault(bone, {}); k = k if isinstance(k, tuple) else (k, k, k)
        o = e.get('scale', (1, 1, 1))
        e['scale'] = (o[0] * k[0], o[1] * k[1], o[2] * k[2]); return self


def sample(L, fn, step=0.05, loop=True, hold=False):
    """fn(t) を step 秒ごとに標本化した1つの動き。loop: 繰り返す、hold: 最後の姿で止まる(死亡など)。"""
    n = max(2, int(round(L / step)))
    times = [L * i / n for i in range(n + 1)]
    frames = [fn(t) for t in times]
    bones = {}
    for fr in frames:
        for b, e in fr.items():
            for ch in e: bones.setdefault(b, {}).setdefault(ch, {})
    for b, chs in bones.items():
        for ch in chs:
            dflt = (1, 1, 1) if ch == 'scale' else (0, 0, 0)
            for t, fr in zip(times, frames):
                chs[ch]['%.4g' % t] = [round(float(v), 3) for v in fr.get(b, {}).get(ch, dflt)]
    a = {'animation_length': round(L, 4), 'bones': bones}
    if loop: a['loop'] = True
    elif hold: a['loop'] = 'hold_on_last_frame'
    return a


def write(path, prefix, anims):
    """anims: {'idle': sample(...), ...} を animation.<prefix>.<名前> として書き出す。"""
    out = {'format_version': '1.8.0', 'animations': {'animation.%s.%s' % (prefix, k): v for k, v in anims.items()}}
    import slim_anim   # 見た目の変わらないキーを間引く(クライアントのメモリ。2026-11-27)
    out = slim_anim.slim(out)[0]
    json.dump(out, open(path, 'w'), separators=(',', ':'))
    print(path, len(anims), 'animations')
