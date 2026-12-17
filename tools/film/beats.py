"""曲の拍と盛り上がりを調べる(開発用。PV の編集で、切りを拍に合わせるため)。

py -3 tools/film/beats.py <ogg> [<ogg> ...]
出すもの: 長さ、テンポ(BPM)、最初の拍の時刻、1 秒ごとの音の大きさ(盛り上がりの山と谷を見る)。
"""
import subprocess
import sys

import numpy as np

import imageio_ffmpeg

FF = imageio_ffmpeg.get_ffmpeg_exe()
RATE = 22050
HOP = 512


def decode(path):
    r = subprocess.run([FF, '-v', 'error', '-i', path, '-f', 's16le', '-ac', '1', '-ar', str(RATE), '-'], capture_output=True, check=True)
    return np.frombuffer(r.stdout, dtype=np.int16).astype(np.float32) / 32768


def analyse(path):
    x = decode(path)
    n = len(x) // HOP
    frames = x[:n * HOP].reshape(n, HOP)
    spec = np.abs(np.fft.rfft(frames * np.hanning(HOP), axis=1))
    flux = np.maximum(0, np.diff(np.log1p(spec), axis=0)).sum(axis=1)
    flux = (flux - flux.mean()) / (flux.std() + 1e-9)
    fr = RATE / HOP
    # テンポ: 60〜180 BPM の自己相関の山
    ac = np.correlate(flux, flux, 'full')[len(flux) - 1:]
    lo, hi = int(fr * 60 / 180), int(fr * 60 / 60)
    lag = lo + int(np.argmax(ac[lo:hi]))
    bpm = 60 * fr / lag
    # 拍の位相: 拍の間隔で折りたたんだ強さが一番大きい所
    period = fr * 60 / bpm
    best, phase = -1, 0
    for ph in np.linspace(0, period, 64, endpoint=False):
        idx = (np.arange(ph, len(flux), period)).astype(int)
        s = flux[idx[idx < len(flux)]].sum()
        if s > best:
            best, phase = s, ph
    rms = [float(np.sqrt(np.mean(x[i * RATE:(i + 1) * RATE] ** 2))) for i in range(len(x) // RATE)]
    print('%s: %.1f 秒 / %.1f BPM / 最初の拍 %.3f 秒 / 拍 %.3f 秒' % (path.split('/')[-1], len(x) / RATE, bpm, phase / fr, 60 / bpm))
    m = max(rms) or 1
    print('  1 秒ごとの大きさ(0〜9): ' + ''.join(str(min(9, int(r / m * 9.99))) for r in rms))


if __name__ == '__main__':
    for p in sys.argv[1:]:
        analyse(p)
