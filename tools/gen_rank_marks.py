#!/usr/bin/env python3
"""ギルドのランクの印(名前の横に出す素材の色の小さな宝石。依頼者の指示 2026-11-14: 文字でなく素材の色)。

書く物:
  assets/mmmo/textures/font/rank_marks.png   8×8 の印を 7 つ横に並べた絵(木・石・銅・鉄・金・ダイヤ・ネザライト)
  assets/mmmo/font/rank.json                 文字 U+E000〜U+E006 に印を割り当てるフォント
色は guild/GuildRank.RGB と同じ。形は角を落とした四角に、左上の光・右下の影・縁を付ける。
"""
import json
import os

from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
RGB = [0xA0743C, 0x8E8E8E, 0xD9763F, 0xE4E4E4, 0xF5D23A, 0x4FE6DA, 0x6B5560]
FIRST = 0xE000
N = 7  # 印の大きさ(8×8 の左上 7×7。右の 1 列は字間)


def rgb(c):
    return (c >> 16) & 255, (c >> 8) & 255, c & 255


def mix(c, t, a):
    return tuple(int(round(x + (y - x) * a)) for x, y in zip(c, t))


def mark(base):
    img = Image.new('RGBA', (8, 8), (0, 0, 0, 0))
    b = rgb(base)
    dark, edge = mix(b, (0, 0, 0), 0.45), mix(b, (0, 0, 0), 0.65)
    light, shine = mix(b, (255, 255, 255), 0.35), mix(b, (255, 255, 255), 0.7)
    for y in range(N):
        for x in range(N):
            corner = (x in (0, N - 1)) and (y in (0, N - 1))
            if corner:
                continue
            border = x in (0, N - 1) or y in (0, N - 1)
            if border:
                c = edge
            elif x + y <= 3:
                c = light
            elif x + y >= 8:
                c = dark
            else:
                c = b
            img.putpixel((x, y), c + (255,))
    img.putpixel((2, 2), shine + (255,))
    return img


def main():
    sheet = Image.new('RGBA', (8 * len(RGB), 8), (0, 0, 0, 0))
    for k, c in enumerate(RGB):
        sheet.paste(mark(c), (8 * k, 0))
    os.makedirs(os.path.join(ASSETS, 'textures/font'), exist_ok=True)
    sheet.save(os.path.join(ASSETS, 'textures/font/rank_marks.png'))
    os.makedirs(os.path.join(ASSETS, 'font'), exist_ok=True)
    chars = ''.join(chr(FIRST + k) for k in range(len(RGB)))
    with open(os.path.join(ASSETS, 'font/rank.json'), 'w', encoding='utf-8') as f:
        json.dump({'providers': [{'type': 'bitmap', 'file': 'mmmo:font/rank_marks.png', 'ascent': 7, 'height': 8, 'chars': [chars]}]}, f, ensure_ascii=True, indent=2)
        f.write('\n')
    os.makedirs(os.path.join(ROOT, 'tools/preview'), exist_ok=True)
    sheet.resize((sheet.width * 12, sheet.height * 12), Image.NEAREST).save(os.path.join(ROOT, 'tools/preview/rank_marks.png'))
    print('rank marks: %d' % len(RGB))


if __name__ == '__main__':
    main()
