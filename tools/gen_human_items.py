"""アイテムの絵 170 個を書き出す(依頼者の決定 2026-12-24「人の素材が良さそうだな」)。

元絵 = malcolmriley/unused-textures(https://github.com/malcolmriley/unused-textures、CC BY 4.0)。使う物だけを tools/item_src/unused_textures に置いた。
- human_item_map: 元絵をそのまま、または色だけ変えて使う 93 個
- human_item_kit: 元絵の形と明暗から組んだ 20 個(牙・角・羽など)
- human_item_missing: 自作の鍵 18 個
- human_item_more: 主の証・記念品・笛・湖の主など 39 個
item_paint.py の最後からも呼ぶ(第 4 版の絵を書いた後に上書きする)。
"""
import colorsys
import os

from PIL import Image

import human_item_kit
import human_item_map
import human_item_missing
import human_item_more

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = human_item_kit.U
OUT = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'mmmo', 'textures', 'item')
HAND = ('griffon_feather', 'golden_feather', 'harpy_quill', 'mimic_tooth', 'goblin_tooth', 'worm_fang', 'centaur_fletching')   # kit のうち手で打った物
PUPIL = [(6, 7), (7, 7), (8, 7), (9, 7), (5, 8), (6, 8), (7, 8), (8, 8), (9, 8), (10, 8), (7, 9), (8, 9)]


def recolor(im, hue, sat, val, mode):
    for y in range(16):
        for x in range(16):
            r, g, b, a = im.getpixel((x, y))
            h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
            if mode == 'warm' and not ((h < .17 or h > .8) and s > .2 and y > 5):   # 瓶の中身だけ
                continue
            if mode == 'pink' and not (h > .7 or h < .03):   # 玉だけ
                continue
            if mode == 'book' and not ((h < .07 or h > .95) and s > .4):   # 表紙だけ
                continue
            h = h if hue is None else hue
            im.putpixel((x, y), tuple(int(c * 255) for c in colorsys.hsv_to_rgb(h, min(1, s * sat), min(1, v * val))) + (a,))
    return im


def mapped(spec):
    im = Image.open(os.path.join(SRC, spec[0] + '.png')).convert('RGBA').crop((0, 0, 16, 16))
    if len(spec) == 1:
        return im
    if spec[1] == 'eye':   # 玉に横長の瞳を描き足す
        for p in PUPIL:
            im.putpixel(p, (38, 26, 20, 255))
        return im
    if spec[1] == 'ice':   # 灰色の玉を氷の色へ
        return human_item_kit.im(human_item_kit.tone(human_item_kit.px(im), '16324e 2f648c 62a4c8 aadcec f4feff'))
    hue, sat, val, mode = (list(spec[1:]) + [1, 1, None][len(spec) - 2:])[:4]
    return recolor(im, hue, sat, val, mode)


def art():
    out = {n: mapped(s) for n, s in {**human_item_map.DROP, **human_item_map.USE}.items()}
    out.update({n: human_item_kit.im(g) for n, g in human_item_kit.make().items()})
    out.update(human_item_missing.load())
    out.update({n: mapped(s) for n, s in human_item_more.MAP.items()})
    out.update(human_item_more.art())
    return out


def credits():
    """jar に入れる表記(CC BY 4.0: 作者・出どころ・ライセンス・変えたかどうか)。手で打った絵は載せない。"""
    spec = {**human_item_map.DROP, **human_item_map.USE, **human_item_more.MAP}
    same = [n for n, a in spec.items() if len(a) == 1]
    changed = [n for n, a in spec.items() if len(a) > 1] + list(human_item_more.FISH)
    built = [n for n in human_item_kit.make() if n not in HAND] + ['trophy_mount_max']
    with open(os.path.join(OUT, '..', '..', 'licenses', 'unused_textures.txt'), 'w') as f:
        f.write('''Item icons based on "Unused Textures" by malcolmriley
Source:  https://github.com/malcolmriley/unused-textures
License: Creative Commons Attribution 4.0 International (CC BY 4.0)
         https://creativecommons.org/licenses/by/4.0/
The author does not endorse MMMO. The original work is provided as-is, without warranties.

Files are in assets/mmmo/textures/item/.

Used unchanged:
%s

Changed (recolored or partly redrawn):
%s

Changed (cropped, recolored and recomposed):
%s
''' % (', '.join(same), ', '.join(changed), ', '.join(built)))
    return len(same), len(changed), len(built)


def main():
    items = art()
    for name, im in items.items():
        im.save(os.path.join(OUT, name + '.png'))
    print('human items', len(items), '元絵を使った数(そのまま・変えた・組んだ)', credits())


if __name__ == '__main__':
    main()
