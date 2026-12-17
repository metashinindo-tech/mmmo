"""効果音をコードから作る道具。numpy で波形を作り、ffmpeg(libvorbis、モノラル 44.1kHz)で .ogg にする。
1つの音は「立ち上がり・芯・余韻」の層を mixl() で重ねて作る(KNOWHOW §10.1、§10.5)。音量は控えめにする。
"""
import os
import subprocess
import tempfile
import wave

import numpy as np

SR = 44100
rng = np.random.default_rng(7)


def t_(d):
    return np.arange(int(SR * d)) / SR


def env(d, a=0.01, r=None, curve=3.0):
    """a 秒で立ち上がり、残りで curve 乗の形に減る包絡。"""
    t = t_(d)
    r = d - a if r is None else r
    return np.clip(t / max(a, 1e-4), 0, 1) * np.clip(1 - (t - a) / max(r, 1e-4), 0, 1) ** curve


def noise(d):
    return rng.standard_normal(int(SR * d))


def lp(x, fc):
    """1次のローパス。fc は数か、x と同じ長さの配列(時間で動かす)。"""
    a = np.exp(-2 * np.pi * np.asarray(fc, dtype=float) / SR) * np.ones(len(x))
    y = np.zeros(len(x))
    s = 0.0
    for i in range(len(x)):
        s = (1 - a[i]) * x[i] + a[i] * s
        y[i] = s
    return y


def hp(x, fc):
    return x - lp(x, fc)


def bp(x, lo, hi):
    return hp(lp(x, hi), lo)


def sweep(d, f0, f1):
    """f0 → f1 へ指数で動く正弦波。"""
    t = t_(d)
    f = f0 * (f1 / f0) ** (t / d)
    return np.sin(2 * np.pi * np.cumsum(f) / SR)


def tone(d, f, harm=(1,)):
    """倍音 harm を重ねた音(非整数の倍音で金属の響き)。"""
    t = t_(d)
    return sum(np.sin(2 * np.pi * f * k * t) / (i + 1) for i, k in enumerate(harm))


def reverb(x, d=0.6, mix=0.35):
    out = np.concatenate([x, np.zeros(int(SR * 0.25 * d / 0.6))])
    src = out.copy()
    for k, g in ((0.031, 0.5), (0.047, 0.42), (0.071, 0.36), (0.113, 0.3), (0.167, 0.24), (0.241, 0.18)):
        s = int(SR * k * d / 0.6)
        if s < len(src):
            out[s:] += src[:-s] * g * mix
    return out


def mixl(*xs):
    n = max(len(x) for x in xs)
    return sum(np.pad(x, (0, n - len(x))) for x in xs)


def write(path, x, peak=0.89):
    """正規化して .ogg に書く。peak は最大の振幅(小さい音は peak を下げる)。"""
    x = np.asarray(x, dtype=np.float64).copy()
    fade = min(len(x), int(SR * 0.02))
    x[-fade:] *= np.linspace(1, 0, fade)
    x = x / (np.max(np.abs(x)) + 1e-9) * peak
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        tmp = f.name
    with wave.open(tmp, 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((x * 32767).astype(np.int16).tobytes())
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', tmp, '-c:a', 'libvorbis', '-q:a', '4', '-ac', '1', path], check=True)
    os.remove(tmp)
