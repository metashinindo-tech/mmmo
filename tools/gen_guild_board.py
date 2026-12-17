#!/usr/bin/env python3
"""ギルドの掲示板のブロック(依頼者の指示 2026-12-08「ギルドボードも作成して」)。壁に掛ける板。右クリックで依頼の掲示板が開く(guild/GuildBoardBlock)。

書く物: textures/block/guild_board_<0..3>.png(16 画素)・models/block/guild_board_<0..3>.json・blockstates/guild_board.json(町の地形が置くだけで、アイテムは無い)。
絵: 濃い樫の枠に、くすんだ板の地。紙の貼り紙が 2〜3 枚(羊皮紙の色に文字の線、赤か黒の留め針、1 枚は手配書の似顔の枠、1 枚は封蝋)。紙ごとに少し傾く(1 画素ずらす)。
sheet = 絵の違い 0〜3(並べた時に揃わないように。町の型が置く時に選ぶ)。
確認: tools/preview/guild_board.png
"""
import json
import os
import random

from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
SHEETS = 4

FRAME, FRAME_HI, FRAME_LO = (74, 50, 30), (102, 72, 44), (48, 32, 20)
CORK = [(150, 112, 74), (139, 102, 66), (160, 122, 82), (131, 95, 61)]
PAPER, PAPER_LO, INK = (236, 222, 186), (208, 190, 150), (88, 70, 52)
PIN_RED, PIN_BLACK, WAX = (196, 48, 40), (40, 36, 34), (170, 34, 34)


def board(k):
    R = random.Random(9100 + k)
    im = Image.new('RGBA', (16, 16))
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = CORK[(x * 3 + y * 5 + R.randint(0, 3)) % 4] + (255,)
    for i in range(16):   # 枠(左と上が明るく、右と下が暗い)
        px[i, 0] = FRAME_HI + (255,)
        px[0, i] = FRAME_HI + (255,)
        px[i, 15] = FRAME_LO + (255,)
        px[15, i] = FRAME_LO + (255,)
    for i in range(1, 15):
        px[i, 1] = FRAME + (255,)
        px[1, i] = FRAME + (255,)
        px[i, 14] = FRAME + (255,)
        px[14, i] = FRAME + (255,)
    # 貼り紙(左上 x, y、幅、高さ、種類)
    layouts = [
        [(3, 3, 5, 6, 'text'), (9, 2, 4, 5, 'wanted'), (7, 9, 6, 4, 'text')],
        [(2, 3, 6, 5, 'wanted'), (9, 4, 4, 6, 'text'), (3, 9, 5, 4, 'seal')],
        [(3, 2, 4, 5, 'seal'), (8, 3, 5, 6, 'text'), (3, 8, 6, 5, 'text')],
        [(2, 2, 5, 5, 'text'), (8, 2, 5, 5, 'text'), (5, 8, 6, 5, 'wanted')],
    ][k]
    for (x0, y0, w, h, kind) in layouts:
        for y in range(y0, y0 + h):
            for x in range(x0, x0 + w):
                if 2 <= x <= 13 and 2 <= y <= 13:
                    edge = x in (x0 + w - 1,) or y in (y0 + h - 1,)
                    px[x, y] = (PAPER_LO if edge else PAPER) + (255,)
        if kind == 'text':
            for y in range(y0 + 1, y0 + h - 1, 2):
                for x in range(x0 + 1, x0 + w - 1 - (R.randint(0, 1) if y > y0 + 1 else 0)):
                    if 2 <= x <= 13:
                        px[x, y] = INK + (255,)
        elif kind == 'wanted':     # 似顔の枠と下の数字の線
            for x in range(x0 + 1, x0 + w - 1):
                px[x, y0 + 1] = INK + (255,)
            for y in range(y0 + 2, y0 + h - 2):
                for x in range(x0 + 1, x0 + w - 1):
                    if 2 <= x <= 13 and 2 <= y <= 13:
                        px[x, y] = (120, 96, 70, 255) if (x + y) % 2 else (100, 80, 58, 255)
            for x in range(x0 + 1, x0 + w - 2):
                px[x, y0 + h - 2] = INK + (255,)
        else:                      # 封蝋つきの書状
            for y in range(y0 + 1, y0 + h - 2, 2):
                for x in range(x0 + 1, x0 + w - 1):
                    px[x, y] = INK + (255,)
            px[x0 + w // 2, y0 + h - 2] = WAX + (255,)
        px[x0 + w // 2, y0] = (PIN_RED if (x0 + k) % 2 else PIN_BLACK) + (255,)   # 留め針
    return im


def model(k):
    tex = 'mmmo:block/guild_board_%d' % k
    side = {'uv': [0, 0, 2, 16], 'texture': '#frame'}
    return {
        'parent': 'block/block',
        'textures': {'front': tex, 'frame': 'minecraft:block/dark_oak_planks', 'particle': 'minecraft:block/dark_oak_planks'},
        'elements': [{'from': [0, 0, 14], 'to': [16, 16, 16], 'faces': {
            'north': {'uv': [0, 0, 16, 16], 'texture': '#front'}, 'south': {'uv': [0, 0, 16, 16], 'texture': '#frame', 'cullface': 'south'},
            'east': side, 'west': side, 'up': {'uv': [0, 0, 16, 2], 'texture': '#frame'}, 'down': {'uv': [0, 0, 16, 2], 'texture': '#frame'}}}],
    }


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


def main():
    os.makedirs(os.path.join(ASSETS, 'textures/block'), exist_ok=True)
    sheet = Image.new('RGBA', (16 * SHEETS * 8 + 8 * SHEETS, 128), (30, 30, 36, 255))
    for k in range(SHEETS):
        im = board(k)
        im.save(os.path.join(ASSETS, 'textures/block/guild_board_%d.png' % k))
        write(os.path.join(ASSETS, 'models/block/guild_board_%d.json' % k), model(k))
        sheet.paste(im.resize((128, 128), Image.NEAREST), (k * 136, 0))
    variants = {}
    for k in range(SHEETS):
        for fc, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
            v = {'model': 'mmmo:block/guild_board_%d' % k}
            if y:
                v['y'] = y
            variants['facing=%s,sheet=%d' % (fc, k)] = v
    write(os.path.join(ASSETS, 'blockstates/guild_board.json'), {'variants': variants})
    os.makedirs(os.path.join(ROOT, 'tools/preview'), exist_ok=True)
    sheet.save(os.path.join(ROOT, 'tools/preview/guild_board.png'))
    print('guild_board: %d sheets' % SHEETS)


if __name__ == '__main__':
    main()
