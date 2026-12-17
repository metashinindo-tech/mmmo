"""依頼者が用意した BGM を、繰り返しの継ぎ目が目立たない所で切って sounds/music/<名前>.ogg に書く。

    python3 tools/cut_bgm.py <名前> <元の曲(mp3 など)>

依頼者の指示 2026-11-26「全部使うとファイル大きくなるからいい感じ部分で切って」。
- 切る所(CUTS)は、前奏の後の始まり S と、S の直後とよく似た所 E(3 秒の音の形が一番近い所。波形でも ±50ms 合わせた)。
- E の手前 XFADE 秒を、S の手前と重ねて消し入れる(繰り返す時に E から S へ滑らかに戻る)。
- 音量は前のリーフェ平原の曲と同じ平均の大きさ(TARGET_RMS)に揃える。ogg の質 3(約 110kbps)。
"""
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/mmmo/sounds/music')
# 名前 → (始まりの標本, 終わりの標本, 重ねる秒)。元の曲を 44100Hz で読んだ時の位置
CUTS = {
    'glacie_mountains': (950272, 4086275, 1.5),
    'elda_forest': (1185792, 4455299, 2.5),
    'calm_wastes': (1030144, 4494003, 1.5),
    'nocte_marsh': (108544, 2328947, 1.5),
    'riefe_plains': (399872, 3077755, 1.5),   # 2026-11-26 差し替え(依頼者の曲「komorebi no nakade」)
    'dungeon': (994304, 3880851, 2.5),        # 2026-11-26 総点検で切った(元は 7ccdb02e の dungeon.ogg、7 分 46 秒)
}
# 大きさの手本: 前のリーフェ平原の曲の平均の大きさ(-23.73dB。リーフェの曲を差し替えたので値で持つ)
TARGET_RMS = 10 ** (-23.73 / 20)


def read(path, ch):
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        tmp = f.name
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', path, '-ac', str(ch), '-ar', str(SR), tmp], check=True)
    with wave.open(tmp) as w:
        a = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(float).reshape(-1, ch) / 32768
    os.unlink(tmp)
    return a


def main():
    if len(sys.argv) < 3 or sys.argv[1] not in CUTS or not os.path.exists(sys.argv[2]):
        print('使い方: python3 tools/cut_bgm.py <%s> <元の曲>' % '|'.join(CUTS))
        return
    name, src = sys.argv[1], sys.argv[2]
    s, e, xf = CUTS[name]
    a = read(src, 2)
    x = int(xf * SR)
    out = a[s:e].copy()
    t = np.linspace(0, 1, x)[:, None]
    out[-x:] = a[e - x:e] * np.cos(t * np.pi / 2) + a[s - x:s] * np.sin(t * np.pi / 2)
    g = min(TARGET_RMS / np.sqrt((out ** 2).mean()), 0.98 / np.abs(out).max())
    out *= g
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        tmp = f.name
    with wave.open(tmp, 'wb') as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((np.clip(out, -1, 1) * 32767).astype(np.int16).tobytes())
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', tmp, '-c:a', 'libvorbis', '-q:a', '3', os.path.join(OUT, name + '.ogg')], check=True)
    os.unlink(tmp)
    print(name, round(len(out) / SR, 1), '秒')


if __name__ == '__main__':
    main()
