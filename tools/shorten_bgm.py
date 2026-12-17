"""BGM を短くする(依頼者の決定 2026-11-29「60 秒まで」)。sounds/music/<名前>.ogg を読み、LIMIT 秒までに縮めて書き戻す。

    python3 tools/shorten_bgm.py <名前> [...]

- 繰り返せるように切った曲(tools/cut_bgm.py の CUTS): 曲の頭(繰り返しで戻る所)の直後とよく似た所 E を LIMIT 秒の内で探し
  (3 秒の音の形が一番近い所。波形でも ±50ms 合わせる)、E で切る。E の手前 XFADE 秒は、今の曲の末尾(頭へ滑らかに戻るように作ってある所)と重ねる。
- 終わりのある曲(繰り返しの継ぎ目を作っていない曲)と、LIMIT 秒の内に似た所(GOOD 以上)が無い曲: LIMIT 秒で切り、終わりの FADE 秒を小さくしていく。
- LIMIT を KEEP 秒まで超える曲はそのまま。
- 音量はそのまま(元の曲を読み直さない)。ogg の質 3(約 110kbps。cut_bgm.py と同じ)。
"""
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np

SR = 44100
LIMIT = 60.0
SEARCH_FROM = 45.0   # E を探す所の始まり(秒)
KEEP = 1.0           # LIMIT をこれだけ超える曲はそのまま(リーフェ平原 60.7 秒)
GOOD = 0.5           # 似ている度合いがこれより低ければ、継ぎ目を作らず終わりを消していく
WIN = 3.0            # 似ているかを比べる長さ(秒)
XFADE = 0.5          # 継ぎ目で重ねる長さ(秒)
FADE = 3.0           # 終わりのある曲の消える長さ(秒)
MUSIC = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/mmmo/sounds/music')
LOOPED = {'glacie_mountains', 'elda_forest', 'calm_wastes', 'nocte_marsh', 'riefe_plains', 'dungeon'}   # cut_bgm.py の CUTS


def read(path):
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        tmp = f.name
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', path, '-ac', '2', '-ar', str(SR), tmp], check=True)
    with wave.open(tmp) as w:
        a = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(float).reshape(-1, 2) / 32768
    os.unlink(tmp)
    return a


def write(path, a):
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        tmp = f.name
    with wave.open(tmp, 'wb') as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((np.clip(a, -1, 1) * 32767).astype(np.int16).tobytes())
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', tmp, '-c:a', 'libvorbis', '-q:a', '3', path], check=True)
    os.unlink(tmp)


def frames(m, start, n):
    """start から n 標本の、短い時間ごとの音の形(対数の大きさの並び)。"""
    hop, size = 1024, 2048
    out = []
    for i in range(start, start + n - size, hop):
        out.append(np.log1p(np.abs(np.fft.rfft(m[i:i + size] * np.hanning(size)))[:256]))
    return np.array(out)


def find_end(a):
    m = a.mean(axis=1)
    w = int(WIN * SR)
    ref = frames(m, 0, w)
    ref = (ref - ref.mean()) / (ref.std() + 1e-9)
    best, best_s = None, -1e9
    for e in range(int(SEARCH_FROM * SR), int(LIMIT * SR), 2048):
        f = frames(m, e, w)
        f = (f - f.mean()) / (f.std() + 1e-9)
        s = (f * ref).mean()
        if s > best_s:
            best, best_s = e, s
    # 波形で ±50ms 合わせる(頭の 0.2 秒と一番重なる所)
    k, r = int(0.2 * SR), int(0.05 * SR)
    head = m[:k]
    lo, hi = max(int(SEARCH_FROM * SR), best - r), min(int(LIMIT * SR), best + r)
    cands = [(float(np.dot(m[e:e + k], head)), e) for e in range(lo, hi)]
    return max(cands)[1], best_s


def main():
    names = sys.argv[1:]
    if not names:
        print('使い方: python3 tools/shorten_bgm.py <名前> [...]')
        return
    for name in names:
        path = os.path.join(MUSIC, name + '.ogg')
        a = read(path)
        if len(a) <= (LIMIT + KEEP) * SR:
            print(name, round(len(a) / SR, 1), '秒(そのまま)')
            continue
        e, score = find_end(a) if name in LOOPED else (0, 0.0)
        if name in LOOPED and score >= GOOD:
            x = int(XFADE * SR)
            out = a[:e].copy()
            t = np.linspace(0, 1, x)[:, None]
            out[-x:] = a[e - x:e] * np.cos(t * np.pi / 2) + a[len(a) - x:] * np.sin(t * np.pi / 2)
            print(name, round(len(a) / SR, 1), '→', round(e / SR, 2), '秒(繰り返しの継ぎ目。似ている度合い %.2f)' % score)
        else:
            n = int(LIMIT * SR)
            out = a[:n].copy()
            f = int(FADE * SR)
            out[-f:] *= np.linspace(1, 0, f)[:, None]
            print(name, round(len(a) / SR, 1), '→', LIMIT, '秒(終わりを消していく%s)' % ('。似た所が無い %.2f' % score if name in LOOPED else ''))
        write(path, out)


if __name__ == '__main__':
    main()
