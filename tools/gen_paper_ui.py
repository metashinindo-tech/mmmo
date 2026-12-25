#!/usr/bin/env python3
"""専用の画面と、戦闘中の表示(体力・マナ・レベル・持ち物の枠は除く)の紙の素材「切り貼りの色紙」を書く(依頼者の選び 2026-12-24「は」)。
開発用の道具で jar に入れない。使い方: python3 tools/gen_paper_ui.py(要る物: numpy・pillow。確認は tools/preview/paper_ui.png)

色紙を手で破いた切れ端。破れた口に白い繊維、右と下に影。九分割で、辺と真ん中は敷き詰める(破れ方の並びは継ぎ目で合う)。
名前は client/ui/UiSprites と同じ。
"""
import json
import os

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '../src/main/resources/assets/mmmo/textures/gui/sprites')
CREAM, LIGHT, MUSTARD, RED, TEAL, INK, FADED = 'ecdcb4', 'f8f0da', 'd9a441', 'b8372a', '2f6f73', '2a2030', 'c4b591'

# 名前: (色, 高さ(幅は 3 倍), 九分割の縁, 破れの深さ, 影の幅, 種)
SHEETS = {
    'panel': (CREAM, 120, 12, 2, 2, 1), 'dialog': (CREAM, 120, 12, 2, 2, 2), 'read_ground': (INK, 120, 12, 2, 0, 3),
    'inset': (LIGHT, 64, 5, 1, 1, 4), 'title_bar': (RED, 72, 6, 1, 1, 5), 'nameplate': (MUSTARD, 72, 6, 1, 1, 6),
    'button': (MUSTARD, 60, 5, 1, 1, 7), 'button_hover': (RED, 60, 5, 1, 1, 7), 'button_disabled': (FADED, 60, 5, 1, 1, 7),
    'tab': (LIGHT, 60, 5, 1, 1, 8), 'tab_selected': (INK, 60, 5, 1, 1, 8),
    'choice': (TEAL, 72, 6, 1, 1, 9), 'choice_first': (RED, 72, 6, 1, 1, 10), 'choice_hover': (MUSTARD, 72, 6, 1, 1, 9),
    'card': (CREAM, 64, 5, 1, 1, 11), 'card_mustard': (MUSTARD, 64, 5, 1, 1, 12), 'card_teal': (TEAL, 64, 5, 1, 1, 13),
    'card_faded': (FADED, 64, 5, 1, 1, 14), 'card_ring': (RED, 64, 6, 1, 1, 15), 'strip': (INK, 60, 5, 1, 1, 16),
}


def rgb(s):
    return np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], float)


def torn(n, b, depth, r):
    """辺の破れ(0〜depth の引っ込み)。真ん中の n-2b で 1 周する。"""
    mid, run = n - 2 * b, []
    while len(run) < mid:                       # 長さの揃わない段(3〜13 画素)
        run += [int(r.integers(0, depth + 1))] * int(r.integers(3, 18))
    run = np.array(run[:mid])
    run[-3:] = run[0]
    out = np.zeros(n, int)
    out[b:n - b] = run
    out[:b] = np.repeat(r.integers(0, depth + 1, 4), 4)[:b]
    out[n - b:] = np.repeat(r.integers(0, depth + 1, 4), 4)[:b]
    out[b - 2:b] = run[0]
    out[n - b:n - b + 2] = run[0]
    return out


def sheet(color, n, b, depth, shadow, seed):
    """高さ n、幅は 3 倍(横に長い札で、破れ方の繰り返しが見えないように)。"""
    r = np.random.default_rng(seed)
    w = n * 3
    top, bottom = torn(w, b, depth, r), torn(w, b, depth, r)
    left, right = torn(n, b, depth, r), torn(n, b, depth, r)
    y, x = np.mgrid[0:n, 0:w]
    m = (y >= top[x]) & (y < n - shadow - bottom[x]) & (x >= left[y]) & (x < w - shadow - right[y])
    out = np.zeros((n, w, 4), np.uint8)
    if shadow:
        s = np.zeros_like(m)
        s[shadow:, shadow:] = m[:-shadow, :-shadow]
        out[s] = (27, 20, 32, 130)
    inner = m.copy()
    inner[1:] &= m[:-1]
    inner[:-1] &= m[1:]
    inner[:, 1:] &= m[:, :-1]
    inner[:, :-1] &= m[:, 1:]
    grain = 1 + r.normal(0, .022, (n, w))
    base = rgb(color)
    out[m] = [*np.clip(base * .5 + 255 * .5, 0, 255).astype(int), 255]
    out[inner, :3] = np.clip(base * grain[inner][:, None], 0, 255).astype(np.uint8)
    return Image.fromarray(out, 'RGBA')


def seal():
    """鑑定書の判子(白。レア度の色はゲームで付ける)。縁の輪・掠れ・塗りつぶした中。"""
    r, n = np.random.default_rng(42), 34
    y, x = np.mgrid[0:n, 0:n]
    d = np.hypot(y - 16.5, x - 16.5)
    m = (d < 16.6) & ((d > 14.6) | (d < 13.2)) & ((r.random((n, n)) > .12) | (d < 11))
    out = np.zeros((n, n, 4), np.uint8)
    out[m] = (255, 255, 255, 240)
    return Image.fromarray(out, 'RGBA')


def main():
    seal().save(os.path.join(OUT, 'seal.png'))
    pv = Image.new('RGB', (1240, 900), (70, 92, 66))
    x = y = 8
    for name, (color, n, b, depth, shadow, seed) in SHEETS.items():
        im = sheet(color, n, b, depth, shadow, seed)
        im.save(os.path.join(OUT, name + '.png'))
        with open(os.path.join(OUT, name + '.png.mcmeta'), 'w') as f:
            json.dump({'gui': {'scaling': {'type': 'nine_slice', 'width': im.size[0], 'height': n, 'border': b}}}, f, indent=2)
            f.write('\n')
        if x + im.size[0] > 1230:
            x, y = 8, y + 130
        pv.paste(im, (x, y), im)
        x += im.size[0] + 10
    os.makedirs(os.path.join(HERE, 'preview'), exist_ok=True)
    pv.save(os.path.join(HERE, 'preview', 'paper_ui.png'))
    print(len(SHEETS), '枚。tools/preview/paper_ui.png')


if __name__ == '__main__':
    main()
