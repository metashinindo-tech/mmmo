#!/usr/bin/env python3
"""メニュー「冒険の記録」の見た目「破いた頁」(依頼者の選び 2026-12-24「2 とあ」)の素材を書く。開発用の道具で jar に入れない。

1. 版画 assets/mmmo/textures/gui/menu/print_<名前>.png: 320×180・6 色。このゲームの場面(tools/menu_src/*.jpg。
   紹介動画のコマを縮めた物)を、地域ごとの 6 色へ網点で落とす。画面では最近傍で 2 倍以上に広げる。
2. 破いた紙 sheet.png(左の頁。右の縁が破れ、後ろにもう 1 枚と影)と、紙の地 paper.png(札)。
3. 書体 assets/mmmo/font/menu_book.ttf: New Tegomin(SIL Open Font License 1.1)から、このゲームの文に使う字と、
   名前に使われやすい字(JIS 第一水準・かな・英数)を抜き出す。無い字はバニラの字へ落ちる(client/ui/menu/BookFont)。

使い方: python3 tools/gen_menu_book.py [New Tegomin の ttf](要る物: numpy・opencv・fonttools。ttf を渡さなければ字は書かない)
字の元: npm @expo-google-fonts/new-tegomin の 400Regular/NewTegomin_400Regular.ttf(ライセンスは同じ包みの LICENSE_FONT)
"""
import json
import os
import sys

import cv2
import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, 'tools/menu_src')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
OUT = os.path.join(ASSETS, 'textures/gui/menu')
W, H = 320, 180

# 名前: (暗い順の 6 色, 明るさの区切り)。区切りは絵の明るさの分位
CUTS = (.16, .36, .58, .78, .93)
PALETTES = {
    'riefe': '14242c 28474a 4c7a68 8db184 cfd9a4 f7f3d2',
    'elda': '10211f 1f4038 3f6b57 7a9c80 b9cbb0 eef0dc',
    'calm': '2a1710 57301c 945a30 c98d4c e9bf7e f9ebc4',
    'glacie': '131d33 2b3f63 53749a 8fabc4 c6d6df f4f6f0',
    'noct': '1b1420 3a2230 6e3436 b35a3e e39a5c f6d9a0',
    'ashvel': '17151a 33292b 5c4740 90705a c8a47c f0dcb4',
    'fire': '1a1226 3a2146 6d3566 b5566e e9985f f8dc9a',
    'owl': '10211f 1f4038 3f6b57 7a9c80 b9cbb0 eef0dc',
}


# 見せたい物がしおりと札に隠れないよう、寄せて切り出す所(640×360 の x0 y0 x1 y1)
CROPS = {'owl': (150, 20, 640, 296)}


def rgb(s):
    return [int(s[i:i + 2], 16) for i in (0, 2, 4)]


def caption_off(a):
    """紹介動画の左下の地名(白い字)を消す。"""
    x0, y0, x1, y1 = 24, 270, 280, 312
    part = a[y0:y1, x0:x1]
    white = (part.min(axis=2) > 175).astype(np.uint8) * 255
    mask = np.zeros(a.shape[:2], np.uint8)
    mask[y0:y1, x0:x1] = cv2.dilate(white, np.ones((5, 5), np.uint8))
    return cv2.inpaint(a, mask, 5, cv2.INPAINT_TELEA)


def prints():
    for name, pal in PALETTES.items():
        a = cv2.imread(os.path.join(SRC, name + '.jpg'))
        a = caption_off(a)
        if name in CROPS:
            x0, y0, x1, y1 = CROPS[name]
            a = a[y0:y1, x0:x1]
        a = cv2.bilateralFilter(a, 7, 40, 7)
        a = cv2.resize(a, (W, H), interpolation=cv2.INTER_AREA)
        light = cv2.createCLAHE(2.2, (4, 4)).apply(cv2.cvtColor(a, cv2.COLOR_BGR2GRAY)).astype(float)
        cuts = np.quantile(light, CUTS)
        light += (np.tile(np.array([[0, .5], [.75, .25]]), (H // 2, W // 2)) * 6 - 2.2) * 1.6
        out = np.array([rgb(c) for c in pal.split()], np.uint8)[np.digitize(light, cuts)]
        cv2.imwrite(os.path.join(OUT, f'print_{name}.png'), out[:, :, ::-1])


def load_prints():
    """読み込み中の画面の版画 load_<地域>.png(640×360・6 色。依頼者の選び 2026-12-24)。"""
    for name in ('riefe', 'elda', 'calm', 'glacie', 'noct', 'ashvel'):
        own = os.path.join(SRC, name + '_load.jpg')   # 読み込み中だけの元絵(グラシエの元の写真は雲で町が見えない)
        a = cv2.imread(own) if os.path.exists(own) else caption_off(cv2.imread(os.path.join(SRC, name + '.jpg')))
        a = cv2.bilateralFilter(a, 7, 32, 7)
        light = cv2.createCLAHE(2.0, (4, 4)).apply(cv2.cvtColor(a, cv2.COLOR_BGR2GRAY)).astype(float)
        cuts = np.quantile(light, CUTS)
        dots = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16
        light += np.tile(dots, (90, 160)) * 12 - 6
        out = np.array([rgb(c) for c in PALETTES[name].split()], np.uint8)[np.digitize(light, cuts)]
        Image.fromarray(out).quantize(6, dither=Image.Dither.NONE).save(os.path.join(OUT, f'load_{name}.png'))


def torn(rows, seed, base, spread):
    """破れた縁の x(行ごと)。大きなうねりに、2 行ごとの小さな欠けを足す。"""
    r = np.random.default_rng(seed)
    y = np.arange(rows)
    wave = sum(a * np.sin(y / k + p) for a, k, p in ((spread, 23, r.uniform(0, 6)), (spread * .6, 9.5, r.uniform(0, 6)), (spread * .35, 4.1, r.uniform(0, 6))))
    chip = np.repeat(r.integers(-1, 2, rows // 2 + 1), 2)[:rows]
    return np.round(base + wave + chip).astype(int)


SHEET_W, SHEET_H, SHEET_EDGE = 128, 256, 112


def sheet():
    paper = cv2.imread(os.path.join(SRC, 'paper.png'))
    cv2.imwrite(os.path.join(OUT, 'paper.png'), paper)
    tall = np.vstack([paper, paper[::-1]])[:SHEET_H, :SHEET_W].astype(float)
    img = np.zeros((SHEET_H, SHEET_W, 4), np.uint8)
    front = torn(SHEET_H, 7, SHEET_EDGE, 3.4)
    back = np.maximum(torn(SHEET_H, 8, SHEET_EDGE + 4, 2.8), front + 1)
    for y in range(SHEET_H):
        b = min(SHEET_W, back[y])
        img[y, :min(SHEET_W, b + 5)] = (0x20, 0x14, 0x1b, 150)          # 影
        img[y, :b, :3], img[y, :b, 3] = (tall[y, :b] * np.array([.66, .74, .80])).astype(np.uint8), 255
        f = front[y]
        img[y, :f, :3] = tall[y, :f].astype(np.uint8)
        img[y, f - 1:f, :3] = np.clip(tall[y, f - 1:f] * 1.10 + 8, 0, 255).astype(np.uint8)   # 破れた口の白い繊維
    cv2.imwrite(os.path.join(OUT, 'sheet.png'), img)


def font(src):
    from fontTools import subset
    from fontTools.ttLib import TTFont
    texts = json.load(open(os.path.join(ASSETS, 'lang/ja_jp.json'), encoding='utf-8'))
    chars = set(''.join(str(v) for v in texts.values()))
    chars |= {chr(c) for c in range(0x20, 0x7F)} | {chr(c) for c in range(0x3041, 0x30FF)}
    for hi in range(0x88, 0x99):                      # JIS 第一水準の漢字
        for lo in range(0x40, 0xFD):
            try:
                chars.add(bytes([hi, lo]).decode('shift_jis'))
            except UnicodeDecodeError:
                pass
    f = TTFont(src)
    have = f.getBestCmap()
    opts = subset.Options()
    opts.layout_features, opts.hinting, opts.name_IDs, opts.notdef_outline = [], False, [0, 1, 2, 4, 6, 13, 14], True
    opts.drop_tables += ['GSUB', 'GPOS', 'GDEF', 'vhea', 'vmtx', 'VORG', 'DSIG']
    s = subset.Subsetter(opts)
    s.populate(unicodes=[ord(c) for c in chars if len(c) == 1 and ord(c) in have])
    s.subset(f)
    path = os.path.join(ASSETS, 'font/menu_book.ttf')
    f.save(path)
    print(f'menu_book.ttf: {len(f.getBestCmap())} 字、{os.path.getsize(path) // 1024} KB。無い字: '
          + ''.join(sorted(c for c in set("".join(map(str, texts.values()))) if ord(c) not in have and ord(c) > 32)))


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    prints()
    sheet()
    load_prints()
    if len(sys.argv) > 1:
        font(sys.argv[1])
