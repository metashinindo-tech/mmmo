"""BGM を繰り返しの継ぎ目で切って短くする(依頼者の指示 2026-12-08「bgm ループさせて短くできないか」)。

sounds/music/<名前>.ogg を読み、音の形がよく似た 2 つの所 S(始まり)と E(終わり)を探し、S〜E だけを残す。
client/audio/Bgm は曲を頭から繰り返すので、E の次に S が鳴る。E の手前 XFADE 秒は S の手前と重ねて(等しい力で)滑らかに戻す。
- S は頭から S_FROM〜S_TO 秒、長さ E − S は MIN_LEN〜MAX_LEN 秒の中で、
  S の前後と E の前後(前 PRE 秒・後 WIN 秒)の音の形(短い時間ごとの周波数の大きさ)の近さが一番高い組み合わせ。
- 波形でも ±50ms 合わせる(S の直後 0.2 秒と一番重なる所)。
- 声の数(モノラル・ステレオ)と ogg の質は元のまま(gen_sa3 の曲 = モノラル 質 6、依頼者の曲 = ステレオ 質 3)。
- 似た所が GOOD より低い曲は切らない(継ぎ目が目立つため)。

    python3 tools/loop_bgm.py                       PLAN の曲を全部(切り終わった曲は飛ばす)
    python3 tools/loop_bgm.py <名前> [...]          書き戻す
    python3 tools/loop_bgm.py --dry <名前> [...]    探すだけ
ffmpeg が無い時は imageio_ffmpeg の物を使う。
"""
import os
import shutil
import struct
import subprocess
import sys
import tempfile
import wave

import numpy as np

SR = 44100
HOP, SIZE, BINS = 1024, 2048, 256
S_FROM, S_TO = 3.0, 20.0
MIN_LEN, MAX_LEN = 40.0, 56.0
WIN, PRE = 4.0, 1.5
XFADE = 1.0
GOOD = 0.85
# 切った曲(2026-12-08)。名前 → (S を探す終わり, 長さの上限, 切った後の長さ)。切った後の長さ + 1 秒より短い曲は切り終わった物として飛ばす。
# 似た所が足りず切らなかった曲: boss 0.80・ash_king 0.81・raid_crater_dragon 0.79・raid_grudge_whale 0.85 弱・village 0.46(探す範囲を広げても GOOD に届かない)
PLAN = {
    'calm_wastes': (20.0, 56.0, 54.6), 'glacie_mountains': (20.0, 56.0, 51.2), 'raid_mask_owl': (20.0, 56.0, 42.0),
    'raid_vessel_colossus': (20.0, 56.0, 48.0), 'city': (20.0, 56.0, 45.0), 'town': (20.0, 56.0, 40.7),
    'raid_frost_wyvern': (30.0, 66.0, 62.1), 'raid_star_ram': (30.0, 66.0, 44.8),
}
MUSIC = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/mmmo/sounds/music')


def ffmpeg():
    exe = shutil.which('ffmpeg')
    if exe:
        return exe
    import imageio_ffmpeg
    return imageio_ffmpeg.get_ffmpeg_exe()


def info(path):
    """(声の数, 標本の速さ, 質の目安 kbps)。"""
    b = open(path, 'rb').read(400)
    j = b.find(b'\x01vorbis')
    return b[j + 11], struct.unpack('<I', b[j + 12:j + 16])[0], struct.unpack('<i', b[j + 20:j + 24])[0] // 1000


def read(path, ch):
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        tmp = f.name
    subprocess.run([ffmpeg(), '-v', 'error', '-y', '-i', path, '-ac', str(ch), '-ar', str(SR), tmp], check=True)
    with wave.open(tmp) as w:
        a = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(float).reshape(-1, ch) / 32768
    os.unlink(tmp)
    return a


def write(path, a, q):
    ch = a.shape[1]
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        tmp = f.name
    with wave.open(tmp, 'wb') as w:
        w.setnchannels(ch)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((np.clip(a, -1, 1) * 32767).astype(np.int16).tobytes())
    subprocess.run([ffmpeg(), '-v', 'error', '-y', '-i', tmp, '-c:a', 'libvorbis', '-q:a', str(q), path], check=True)
    os.unlink(tmp)


def spectra(m):
    n = (len(m) - SIZE) // HOP
    win = np.hanning(SIZE)
    F = np.array([np.log1p(np.abs(np.fft.rfft(m[i * HOP:i * HOP + SIZE] * win))[:BINS]) for i in range(n)])
    F -= F.mean(axis=1, keepdims=True)
    F /= np.linalg.norm(F, axis=1, keepdims=True) + 1e-9
    return F


def find_loop(a, s_to=S_TO, max_len=MAX_LEN):
    m = a.mean(axis=1)
    F = spectra(m)
    C = F @ F.T                                   # 時刻どうしの似ている度合い(cos)
    n = len(F)
    fps = SR / HOP
    w, p = int(WIN * fps), int(PRE * fps)
    best = (-1.0, 0, 0)
    for L in range(int(MIN_LEN * fps), int(max_len * fps) + 1):
        d = np.diagonal(C, offset=L)               # d[i] = C[i, i + L]
        cs = np.concatenate([[0.0], np.cumsum(d)])
        lo, hi = max(int(S_FROM * fps), p), min(int(s_to * fps), len(d) - w)
        if hi <= lo:
            continue
        i = np.arange(lo, hi)
        s = (cs[i + w] - cs[i - p]) / (w + p)
        k = int(np.argmax(s))
        if s[k] > best[0]:
            best = (float(s[k]), int(i[k]), int(i[k]) + L)
    score, si, ei = best
    S, E = si * HOP, ei * HOP
    # 波形で ±50ms 合わせる
    k, r = int(0.2 * SR), int(0.05 * SR)
    head = m[S:S + k]
    cands = [(float(np.dot(m[e:e + k], head)), e) for e in range(E - r, E + r)]
    E = max(cands)[1]
    return S, E, score


def main():
    args = sys.argv[1:]
    dry = '--dry' in args
    names = [x for x in args if x != '--dry'] or list(PLAN)
    for name in names:
        path = os.path.join(MUSIC, name + '.ogg')
        ch, sr, kbps = info(path)
        q = 6 if ch == 1 else 3
        a = read(path, ch)
        s_to, max_len, done = PLAN.get(name, (S_TO, MAX_LEN, 0.0))
        if len(a) / SR <= done + 1.0:
            print(name, '%.1f秒(切り終わっている)' % (len(a) / SR))
            continue
        S, E, score = find_loop(a, s_to, max_len)
        msg = '%s %.1f秒 → %.1f秒(S %.2f E %.2f 似ている度合い %.3f 声 %d 質 %d)' % (name, len(a) / SR, (E - S) / SR, S / SR, E / SR, score, ch, q)
        if score < GOOD:
            print(msg, '似た所が足りないので切らない')
            continue
        print(msg)
        if dry:
            continue
        x = int(XFADE * SR)
        out = a[S:E].copy()
        t = np.linspace(0, 1, x)[:, None]
        out[-x:] = a[E - x:E] * np.cos(t * np.pi / 2) + a[S - x:S] * np.sin(t * np.pi / 2)
        write(path, out, q)


if __name__ == '__main__':
    main()
