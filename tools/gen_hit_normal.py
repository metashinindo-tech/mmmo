"""手本の動画(1 本目)の当たりの音に似せた 8 種(sounds/hit/normal1〜8.ogg)を作る。今は槍の通常攻撃の振りの音(swing.spear_normal)に使う。

    python3 tools/gen_hit_normal.py <手本の動画>

依頼者の決定 2026-11-25〜26: 手本の動画(依頼者が渡した、別のサーバーの通常攻撃の動画。git には入れない)の
当たりの音に似せる。動画の音は使わず、測った値から組み立て直す。
- 高い側(1200Hz より上): 8 回の当たりそれぞれの、時間と高さごとの強さ(BGM の底を引いた物)から波形を組み立て直す
  (位相は Griffin-Lim)。消え方は 0.09〜0.2 秒の減り方を伸ばす。
- 低い側(1200Hz より下): 8 回の平均の強さを高さ方向にならした雑音(BGM の細い線が消える)を 900Hz で切った「ドッ」。
  BGM は低い側に多いので、低い側は動画から組み立て直さない。
動画が無い時は作らない(今の ogg をそのまま使う)。sounds.json の行は gen_sounds.py が書く。
"""
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np
from scipy.ndimage import gaussian_filter, median_filter
from scipy.signal import butter, sosfilt, sosfiltfilt

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from synth import write  # noqa: E402

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/mmmo/sounds/hit')
SR = 44100
N, HOP = 1024, 128
WIN = np.hanning(N)
ONSETS = [18.23, 18.48, 18.73, 18.98, 19.24, 19.48, 19.74, 20.47]   # 動画の中の通常攻撃の当たり(秒)
LOCAL = (17.9, 20.9)        # BGM の底を測る区間(秒)
SPLIT = 1200                # 高い側と低い側の境(Hz)
BG_MULT = 3.0               # 高い側: BGM の底(10 パーセンタイル)の何倍を引くか


def load(video):
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        tmp = f.name
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', video, '-vn', '-ac', '1', '-ar', str(SR), tmp], check=True)
    with wave.open(tmp) as w:
        a = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(float) / 32768
    os.unlink(tmp)
    return a


def stft(x):
    fr = np.lib.stride_tricks.sliding_window_view(x, N)[::HOP] * WIN
    return np.fft.rfft(fr, axis=1)


def istft(X, L):
    fr = np.fft.irfft(X, n=N, axis=1) * WIN
    y = np.zeros(L + N)
    ws = np.zeros(L + N)
    for i, f in enumerate(fr):
        y[i * HOP:i * HOP + N] += f
        ws[i * HOP:i * HOP + N] += WIN ** 2
    return y[:L] / np.maximum(ws[:L], 1e-3)


def onset(a, t0):
    s = int((t0 - 0.05) * SR)
    x = a[s:s + int(0.12 * SR)]
    e = np.convolve(x ** 2, np.ones(64) / 64, 'same')
    return s + int(np.argmax(e > e.max() * 0.2))


def high_side(a, ons):
    """当たりごとに、強さ(BGM の底を引いた物)から波形を組み立て直す。"""
    loc = np.abs(stft(a[int(LOCAL[0] * SR):int(LOCAL[1] * SR)])) ** 2
    p10 = np.percentile(loc, 10, axis=0)
    dt = HOP / SR
    out = []
    for j, on in enumerate(ons):
        x = a[on - int(0.02 * SR):on + int(0.40 * SR)]
        P = np.abs(stft(x)) ** 2
        tt = (np.arange(len(P)) * HOP + N / 2) / SR - 0.02
        H = np.clip(P - BG_MULT * p10, 0, None)
        k = (tt > -0.012) & (tt < 0.215)
        H, t = H[k], tt[k]
        fit = (t > 0.09) & (t < 0.2)
        tf = t[fit]
        slope = np.minimum(np.polyfit(tf, np.log(H[fit] + 1e-12), 1)[0], -15)
        last = H[fit].mean(0) * np.exp(slope * (t[-1] - tf.mean()))
        H = np.vstack([H, np.array([last * np.exp(slope * dt * (i + 1)) for i in range(int(0.35 / dt))])])
        A = np.sqrt(H)
        T = len(A)
        L = (T - 1) * HOP + N
        X = A * np.exp(2j * np.pi * np.random.default_rng(j).random(A.shape))
        for _ in range(120):
            y = istft(X, L)
            X = A * np.exp(1j * np.angle(stft(np.pad(y, (0, N)))[:T]))
        y = istft(X, L)
        e = np.abs(y)
        y = y[:len(y) - int(np.argmax(e[::-1] > e.max() * 0.003))]
        y = y / np.abs(y).max() * 0.89
        fi = int(0.001 * SR)
        y[:fi] *= np.linspace(0, 1, fi)
        fo = int(0.02 * SR)
        y[-fo:] *= np.linspace(1, 0, fo)
        out.append(y)
    return out


def low_side(a, ons):
    """8 回の平均の強さを高さ方向にならした雑音(900Hz で切る)+ 当たりごとの響き(この後 SPLIT で切るので低い所だけ残る)。"""
    f = np.fft.rfftfreq(N, 1 / SR)
    med = np.median(np.abs(stft(a[int(LOCAL[0] * SR):int(LOCAL[1] * SR)])) ** 2, 0)
    Ps = [np.abs(stft(a[on - N // 2:on - N // 2 + int(0.25 * SR)])) ** 2 for on in ons]
    H = np.clip(np.mean(Ps, 0) - 1.5 * med, 0, None)
    lg = gaussian_filter(median_filter(np.log(H + 1e-12), size=(1, 25)), (1.0, 4))
    env = np.exp(lg)
    tt = np.arange(len(env)) * HOP / SR
    cut = tt < 0.16
    env = env[cut] * np.clip((0.16 - tt[cut]) / 0.05, 0, 1)[:, None] ** 2
    rng = np.random.default_rng(7)
    lp900 = butter(4, 900, fs=SR, output='sos')
    out = []
    for j, Pj in enumerate(Ps):
        E = Pj[0:3].mean(0)
        S = np.exp(median_filter(np.log(E + 1e-12), size=25))
        cand = [i for i in range(5, len(f) - 5) if f[i] > 1200 and E[i] == E[i - 3:i + 4].max() and E[i] > 2.5 * S[i] and E[i] > 5 * med[i]]
        cand = sorted(cand, key=lambda i: -(E[i] - S[i]))[:14]
        X = np.sqrt(env) * np.exp(2j * np.pi * np.random.default_rng(100 + j).random(env.shape))
        y = sosfilt(lp900, istft(X, (len(env) - 1) * HOP + N)[N // 2:])
        L = int(0.75 * SR)
        o = np.zeros(L)
        o[:len(y)] += y
        t = np.arange(L) / SR
        tj = np.arange(len(Pj)) * HOP / SR
        fit = (tj > 0.09) & (tj < 0.2)
        for i in cand:
            lm = np.log(E[i - 1:i + 2])
            d = 0.5 * (lm[0] - lm[2]) / (lm[0] - 2 * lm[1] + lm[2])
            fr = (i + d) * SR / N
            amp = np.sqrt(max(E[i] - S[i], 0)) * 4 / N * 0.6
            sl = np.polyfit(tj[fit], np.log(np.clip(Pj[fit, i] - med[i], 1e-12, None)), 1)[0]
            tau = np.clip(2.0 / max(-sl, 1e-3), 0.05, 0.25)
            o += amp * np.sin(2 * np.pi * fr * t + rng.random() * 2 * np.pi) * np.exp(-t / tau) * np.clip(t / 0.002, 0, 1)
        e = np.abs(o)
        o = o[:len(o) - int(np.argmax(e[::-1] > e.max() * 0.002))]
        o = o / np.abs(o).max() * 0.89
        fo = int(0.02 * SR)
        o[-fo:] *= np.linspace(1, 0, fo)
        out.append(o)
    return out


def main():
    if len(sys.argv) < 2 or not os.path.exists(sys.argv[1]):
        print('手本の動画が無いので作らない(今の hit/normal*.ogg を使う)')
        return
    a = load(sys.argv[1])
    ons = [onset(a, t) for t in ONSETS]
    hi, lo = high_side(a, ons), low_side(a, ons)
    hp_ = butter(4, SPLIT, 'highpass', fs=SR, output='sos')
    lp_ = butter(4, SPLIT, 'lowpass', fs=SR, output='sos')
    for j, (h, r) in enumerate(zip(hi, lo)):
        L = max(len(h), len(r))
        h, r = np.pad(h, (0, L - len(h))), np.pad(r, (0, L - len(r)))
        hl, hh, rl = sosfiltfilt(lp_, h), sosfiltfilt(hp_, h), sosfiltfilt(lp_, r)
        # 低い側の大きさは、組み立て直した高い側の元の低い所に合わせる
        g = np.sqrt((hl[:int(0.1 * SR)] ** 2).mean() / ((rl[:int(0.1 * SR)] ** 2).mean() + 1e-12))
        write(os.path.join(RES, 'normal%d.ogg' % (j + 1)), hh + g * rl, 0.89)
    print('hit/normal1〜%d.ogg' % len(hi))


if __name__ == '__main__':
    main()
