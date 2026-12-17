#!/usr/bin/env python3
"""デザリアの見た目の絵(鎧装型の鎧。願いの色ごと)。
出力: assets/mmmo/textures/models/armor/desaria_<願い>_layer_1.png(兜・胸当て・靴)と _layer_2.png(脚当て)。
配置はバニラの防具の絵と同じ(64×32)。体に描くのは GearArmorItem.getArmorTexture(着ている人が鎧装を纏っている時)。
絵は自前(バニラの絵は写さない)。色は desaria/Wish の色と同じにする。
確認: tools/preview/desaria_armor.png(全部の願いを並べた拡大)。
"""
import os
from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, 'src/main/resources/assets/mmmo/textures/models/armor')
PREVIEW = os.path.join(ROOT, 'tools/preview')

# desaria/Wish の並びと色
WISHES = [('strike', 0xE05A3A), ('tenacity', 0xC8A050), ('guard', 0x5A8AE0), ('freedom', 0x5AD0A0),
          ('bond', 0xE07AB0), ('inquiry', 0x9A6AE0), ('wealth', 0xE0C040), ('dominion', 0x7A4AB0)]


def rgb(c):
    return ((c >> 16) & 255, (c >> 8) & 255, c & 255)


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def palette(color):
    base = rgb(color)
    steel = (84, 90, 112)                     # 鎧の地(鋼)
    return {
        'plate': mix(steel, base, 0.45),      # 板(願いの色を帯びた鋼)
        'dark': mix((26, 28, 38), base, 0.22),  # 継ぎ目と縁
        'lite': mix(mix(steel, base, 0.45), (255, 255, 255), 0.35),  # 板の上の光
        'trim': mix(base, (255, 255, 255), 0.10),   # 願いの色の縁取り
        'glow': mix(base, (255, 255, 255), 0.62),   # 紋の線
        'deep': mix(base, (0, 0, 0), 0.45),   # 縁取りの影
    }


def face(img, x0, y0, w, h, pal, seam=4, trim_top=False, trim_bottom=False):
    """1 つの面: 板の地、外周の暗い縁、上の光、横の継ぎ目。"""
    px = img.load()
    for y in range(h):
        for x in range(w):
            c = pal['plate']
            if y == 1 and 0 < x < w - 1:
                c = pal['lite']
            if seam and y % seam == seam - 1 and 0 < x < w - 1:
                c = pal['dark']
            if x == 0 or x == w - 1 or y == 0 or y == h - 1:
                c = pal['dark']
            px[x0 + x, y0 + y] = c + (255,)
    if trim_top:
        for x in range(w):
            px[x0 + x, y0] = pal['trim'] + (255,)
    if trim_bottom:
        for x in range(w):
            px[x0 + x, y0 + h - 1] = pal['trim'] + (255,)
            px[x0 + x, y0 + h - 2] = pal['deep'] + (255,)


def dot(img, x, y, c):
    img.load()[x, y] = c + (255,)


def layer1(pal):
    img = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
    # 兜: 上・下・右・前・左・後ろ
    face(img, 8, 0, 8, 8, pal, seam=0)
    for k in range(8):                       # 兜の峰(前から後ろへ願いの色)
        dot(img, 11, k, pal['trim'])
        dot(img, 12, k, pal['trim'])
    for (x0, w) in ((0, 8), (8, 8), (16, 8), (24, 8)):
        face(img, x0, 8, w, 8, pal, seam=0, trim_bottom=True)
    # 前: 額の紋と目の細い窓(透ける)
    for x in (11, 12):
        dot(img, x, 9, pal['glow'])
        dot(img, x, 10, pal['trim'])
    for x in (9, 10, 13, 14):
        img.load()[x, 12] = (0, 0, 0, 0)
    for y in (13, 14):
        dot(img, 11, y, pal['dark'])
        dot(img, 12, y, pal['dark'])
    # 横と後ろ: 頬当ての線
    for x0 in (0, 16, 24):
        for x in range(2, 6):
            dot(img, x0 + x, 11, pal['deep'])
    # 胸当て: 上・下・右・前・左・後ろ
    face(img, 20, 16, 8, 4, pal, seam=0)
    face(img, 28, 16, 8, 4, pal, seam=0)
    for (x0, w) in ((16, 4), (20, 8), (28, 4), (32, 8)):
        face(img, x0, 20, w, 12, pal, seam=4, trim_top=True)
    # 胸の紋(菱形の核と上下へ伸びる線)
    cx = 23
    for (dx, dy) in ((0, 0), (1, 0), (0, 1), (1, 1)):
        dot(img, cx + dx, 24 + dy, pal['glow'])
    for (dx, dy) in ((-1, 0), (2, 0), (-1, 1), (2, 1), (0, -1), (1, -1), (0, 2), (1, 2)):
        dot(img, cx + dx, 24 + dy, pal['trim'])
    for y in (27, 28, 29):
        dot(img, cx, y, pal['deep'])
        dot(img, cx + 1, y, pal['deep'])
    # 背の線
    for y in range(22, 30):
        dot(img, 35, y, pal['deep'])
        dot(img, 36, y, pal['deep'])
    dot(img, 35, 22, pal['glow'])
    dot(img, 36, 22, pal['glow'])
    # 腕: 肩当て(上)と腕の上半分
    face(img, 44, 16, 4, 4, pal, seam=0, trim_top=True)
    face(img, 48, 16, 4, 4, pal, seam=0)
    for k in range(4):
        face(img, 40 + k * 4, 20, 4, 7, pal, seam=3, trim_top=True, trim_bottom=True)
    # 籠手(手首の所)
    for k in range(4):
        face(img, 40 + k * 4, 28, 4, 4, pal, seam=0, trim_top=True)
    # 靴: 脚の面の下の 5 行と底
    face(img, 8, 16, 4, 4, pal, seam=0)
    for k in range(4):
        face(img, k * 4, 27, 4, 5, pal, seam=0, trim_top=True)
    return img


def layer2(pal):
    img = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
    # 腰(胴の面の下の 5 行): 帯と留め金
    for (x0, w) in ((16, 4), (20, 8), (28, 4), (32, 8)):
        face(img, x0, 27, w, 5, pal, seam=0, trim_top=True)
    dot(img, 23, 28, pal['glow'])
    dot(img, 24, 28, pal['glow'])
    dot(img, 23, 29, pal['trim'])
    dot(img, 24, 29, pal['trim'])
    # 脚当て: 上の面と、脚の面(靴の手前まで)
    face(img, 4, 16, 4, 4, pal, seam=0)
    for k in range(4):
        face(img, k * 4, 20, 4, 8, pal, seam=4, trim_bottom=True)
    # 膝の紋(前の面)
    dot(img, 5, 24, pal['glow'])
    dot(img, 6, 24, pal['glow'])
    return img


def main():
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(PREVIEW, exist_ok=True)
    sheet = Image.new('RGBA', (64 * 4 * 2 + 8, 32 * 4 * len(WISHES)), (40, 40, 48, 255))
    for i, (wish, color) in enumerate(WISHES):
        pal = palette(color)
        a, b = layer1(pal), layer2(pal)
        a.save(os.path.join(OUT, 'desaria_%s_layer_1.png' % wish))
        b.save(os.path.join(OUT, 'desaria_%s_layer_2.png' % wish))
        sheet.alpha_composite(a.resize((256, 128), Image.NEAREST), (0, i * 128))
        sheet.alpha_composite(b.resize((256, 128), Image.NEAREST), (264, i * 128))
    sheet.save(os.path.join(PREVIEW, 'desaria_armor.png'))
    print('desaria armor textures', len(WISHES) * 2)


if __name__ == '__main__':
    main()
