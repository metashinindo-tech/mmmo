"""巨き拳(召喚士の専用スキル)の音を、依頼者の手本の動画に似せて作る。

    python3 tools/gen_fist_sounds.py <巨き拳の手本の動画>

依頼者の指示 2026-11-26「ヒット時の音とか付けて」。手本の動画(git には入れない)の音を、gen_hit_blade.py と同じく
動画の音は使わずに、測った強さから組み立て直す(位相は Griffin-Lim)。手本の音(測った所):
- 叩きつけの「ドッ」(2.84 秒〜。中ほどの高さ、約 0.3 秒)→ sounds/fist/slam.ogg
- 飛びかかりの低い唸り(4.12 秒〜。250Hz ほど、長い)→ sounds/fist/rush.ogg(振り・飛ぶ時)
- 飛びかかりの当たりの「ズン」(6.00 秒〜。低い、約 0.45 秒)→ sounds/fist/hit.ogg
- 地面が割れる「バキッ」(6.78 秒〜。明るい、約 0.7 秒)→ sounds/fist/crack.ogg
動画が無い時は作らない(今の ogg をそのまま使う)。sounds.json の行は手で書いた(gen_sounds.py は 17 個と sounds.json を上書きするので実行しない)。
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_hit_blade import griffin, louder  # noqa: E402
from gen_hit_normal import HOP, N, SR, load, stft  # noqa: E402
from synth import write  # noqa: E402

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/mmmo/sounds', 'fist')
QUIET = (0.2, 2.6)          # 音の無い所(底を測る)
BG_MULT = 3.0
# 名前: (始め 秒, 長さ 秒, 消える速さ, 大きく)
PARTS = {
    'slam': (2.84, 0.42, 30, 3.0),
    'rush': (4.12, 0.85, 12, 3.0),
    'hit': (6.00, 0.45, 18, 3.0),
    'crack': (6.78, 0.75, 9, 2.5),
}


def part(a, p10, t0, dur, decay, seed):
    dt = HOP / SR
    on = int(t0 * SR)
    H = np.clip(np.abs(stft(a[on - N // 2:on + int(dur * SR) + N // 2])) ** 2 - BG_MULT * p10, 0, None)
    last = H[-3:].mean(0)
    H = np.vstack([H, np.array([last * np.exp(-decay * dt * (i + 1)) for i in range(int(0.15 / dt))])])
    y = griffin(H, seed)[N // 2:]
    e = np.abs(y)
    y = y[int(np.argmax(e > e.max() * 0.003)):]
    e = np.abs(y)
    y = y[:len(y) - int(np.argmax(e[::-1] > e.max() * 0.003))]
    fi = int(0.002 * SR)
    y[:fi] *= np.linspace(0, 1, fi)
    fo = int(0.03 * SR)
    y[-fo:] *= np.linspace(1, 0, fo)
    return y


def main():
    if len(sys.argv) < 2 or not os.path.exists(sys.argv[1]):
        print('手本の動画が無いので作らない(今の fist の ogg を使う)')
        return
    a = load(sys.argv[1])
    p10 = np.percentile(np.abs(stft(a[int(QUIET[0] * SR):int(QUIET[1] * SR)])) ** 2, 10, axis=0)
    os.makedirs(RES, exist_ok=True)
    for j, (name, (t0, dur, decay, gain)) in enumerate(PARTS.items()):
        y = part(a, p10, t0, dur, decay, 300 + j)
        write(os.path.join(RES, name + '.ogg'), louder(y, gain), 0.89)
        print(name, '%.2fs' % (len(y) / SR))


if __name__ == '__main__':
    main()
