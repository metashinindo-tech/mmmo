"""剣と短剣の通常攻撃の音を、手本の動画(2 本目)に似せて作る。

    python3 tools/gen_hit_blade.py <手本の動画>

依頼者の決定 2026-11-26: 2 本目の手本の動画(別のサーバーの通常攻撃。git には入れない)の振りの「ヒュッ」と
当たりの「バシッ」を、剣と短剣の通常攻撃に使う(槍は gen_hit_normal.py の 1 本目の音)。
動画の音は使わず、測った強さから組み立て直す(位相は Griffin-Lim)。この動画は BGM がほぼ無いので、高さで分けない。
- 当たり 8 種(sounds/hit/blade_normal1〜8.ogg): 似た形の当たり 8 回それぞれ。0.09〜0.2 秒の減り方で 0.2 秒伸ばす。
- 振り 1 種(sounds/swing/blade_normal1.ogg): 当たりの無い空振り(17.5 秒)。当たりの前の振りは当たりの音が重なるので使わない。
  音量は動画の比(振り = 当たりの約 6 割)と、当たりの段階の音量(0.55)から、振りの ogg の最大を下げて書く。
動画が無い時は作らない(今の ogg をそのまま使う)。sounds.json の行は gen_sounds.py が書く。
"""
import os
import sys

import numpy as np
from scipy.signal import butter, sosfiltfilt

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_hit_normal import HOP, N, SR, istft, load, stft  # noqa: E402
from synth import write  # noqa: E402

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/mmmo/sounds')
HITS = [5.125, 5.523, 5.873, 16.123, 16.515, 16.873, 10.163, 19.564]   # 当たりの鋭い立ち上がり(秒)
SWING = 17.47               # 空振りの「ヒュッ」(秒)
QUIET = (1.0, 27.0)         # BGM の底(10 パーセンタイル)を測る区間
BG_MULT = 3.0
SWING_TO_HIT = 0.58         # 動画の振りと当たりの大きさの比(最大の振幅)
HIT_VOLUME = 0.55           # 当たりを鳴らす音量(段階 light の volume。振りは音量 1 で鳴る)
HIT_GAIN = 4.0              # 当たりを大きく(依頼者の指示 2026-11-26「作り直して」。音量 1 が上限なので、大きい所を抑えて全体を持ち上げる。中身の大きさで約 +3dB。雑音の音なので、歪ませずに上げられるのはこのくらいまで。勝手に決めた)
SWING_GAIN = 2.0            # 振りを動画の比より大きく(依頼者の指示 2026-11-26「剣と短剣の振る音大きくして」。倍は勝手に決めた)


def louder(y, gain, peak=0.89):
    """大きくする。最大 peak を超える所だけ、すぐ下げてゆっくり戻す(先読み 1.5ms・戻り 30ms)。歪ませない。"""
    y = np.asarray(y, float) / (np.abs(y).max() + 1e-12) * peak * gain
    look = int(0.0015 * SR)
    need = np.maximum(np.abs(y) / peak, 1.0)
    need = np.array([need[max(0, i - look):i + look + 1].max() for i in range(len(need))])
    rel = np.exp(-1 / (0.03 * SR))
    g = np.empty_like(need)
    cur = 1.0
    for i, v in enumerate(need):
        cur = v if v > cur else max(v, cur * rel + v * (1 - rel))
        g[i] = cur
    return y / g


def floor(a):
    return np.percentile(np.abs(stft(a[int(QUIET[0] * SR):int(QUIET[1] * SR)])) ** 2, 10, axis=0)


def griffin(H, seed):
    A = np.sqrt(H)
    T = len(A)
    L = (T - 1) * HOP + N
    X = A * np.exp(2j * np.pi * np.random.default_rng(seed).random(A.shape))
    for _ in range(120):
        y = istft(X, L)
        X = A * np.exp(1j * np.angle(stft(np.pad(y, (0, N)))[:T]))
    return istft(X, L)


def hits(a, p10):
    dt = HOP / SR
    out = []
    for j, t0 in enumerate(HITS):
        on = int(t0 * SR)
        P = np.abs(stft(a[on - int(0.02 * SR):on + int(0.40 * SR)])) ** 2
        tt = (np.arange(len(P)) * HOP + N / 2) / SR - 0.02
        H = np.clip(P - BG_MULT * p10, 0, None)
        k = (tt > -0.012) & (tt < 0.215)
        H, t = H[k], tt[k]
        fit = (t > 0.09) & (t < 0.2)
        tf = t[fit]
        slope = np.minimum(np.polyfit(tf, np.log(H[fit] + 1e-12), 1)[0], -40)
        last = H[fit].mean(0) * np.exp(slope * (t[-1] - tf.mean()))
        H = np.vstack([H, np.array([last * np.exp(slope * dt * (i + 1)) for i in range(int(0.2 / dt))])])
        y = griffin(H, j)
        e = np.abs(y)
        y = y[:len(y) - int(np.argmax(e[::-1] > e.max() * 0.003))]
        fi = int(0.001 * SR)
        y[:fi] *= np.linspace(0, 1, fi)
        out.append(y)
    return out


def swing(a, p10):
    """空振り: 立ち上がりから 0.34 秒(次の当たりの前まで)+ 0.1 秒で消す。"""
    dt = HOP / SR
    el = np.sqrt(np.convolve(a ** 2, np.ones(220) / 220, 'same'))
    s = int((SWING - 0.03) * SR)
    on = s + int(np.argmax(el[s:s + int(0.12 * SR)] > el[s:s + int(0.12 * SR)].max() * 0.15))
    end = on + int(0.34 * SR)
    H = np.clip(np.abs(stft(a[on - int(0.01 * SR) - N // 2:end + N // 2])) ** 2 - BG_MULT * p10, 0, None)
    last = H[-3:].mean(0)
    H = np.vstack([H, np.array([last * np.exp(-50 * dt * (i + 1)) for i in range(int(0.1 / dt))])])
    y = griffin(H, 80)[N // 2:]
    e = np.abs(y)
    y = y[int(np.argmax(e > e.max() * 0.003)):]
    e = np.abs(y)
    y = y[:len(y) - int(np.argmax(e[::-1] > e.max() * 0.003))]
    fi = int(0.002 * SR)
    y[:fi] *= np.linspace(0, 1, fi)
    return y


def main():
    if len(sys.argv) < 2 or not os.path.exists(sys.argv[1]):
        print('手本の動画が無いので作らない(今の blade_normal の ogg を使う)')
        return
    a = load(sys.argv[1])
    p10 = floor(a)
    for j, y in enumerate(hits(a, p10)):
        write(os.path.join(RES, 'hit', 'blade_normal%d.ogg' % (j + 1)), louder(y, HIT_GAIN), 0.89)
    write(os.path.join(RES, 'swing', 'blade_normal1.ogg'), swing(a, p10), 0.89 * SWING_TO_HIT * HIT_VOLUME * SWING_GAIN)
    print('hit/blade_normal1〜%d.ogg、swing/blade_normal1.ogg' % len(HITS))


if __name__ == '__main__':
    main()
