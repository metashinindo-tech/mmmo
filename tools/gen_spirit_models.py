"""精霊使いの精霊(火・水・風・地)の立体の模型(バニラのブロックの模型 JSON)と絵。python3 tools/gen_spirit_models.py
(依頼者の指示 2026-11-24「精霊もマイクラの質感で 3D モデル作って」)

マイクラの質感: 箱だけで組み、絵は 8×8 の画素の区画(材ごと)に画素の濃淡を散らす。光る所(目・芯・炎の先など)は別の模型で光らせる。
形の考え方(バニラのアレイ・ヴェックス・ブレイズの「浮かぶ小さな精霊」の組み方を借りる。形と絵は写さない):
- 共通: 大きな頭(6×6×6)、小さな胴、脚の代わりに細くなる尾、胴から離れて浮く腕。胴の前に属性の芯が光る。
- 火: 頭の上に段違いの炎の冠(先が黄色く光る)、尾は炎の色の濃淡。周りを炎の棒 4 本が回る。
- 水: 頭の上に雫の先、頭の横にひれ、尾は波打つ。周りを泡 3 つが回る。
- 風: 頭の後ろへ流れる髪の板、尾はねじれながら細くなる渦。周りを雲の切れ端 3 つが回る。
- 地: 石の頭に苔の帽子と双葉、太い石の腕、額に琥珀の結晶(光る)。周りを小石 3 つが回る。
座標: ブロックの模型の単位(16 = 1 ブロック)。前は +z(南)。真ん中は x = z = 8。
出力:
  assets/mmmo/models/summon/spirit_<属性>_body.json・_glow.json・_orbit.json   属性 = fire・water・air・earth
  assets/mmmo/textures/item/summon_spirit_<属性>.png(64×64。8×8 の区画)
  tools/preview/spirit_models.png
"""
import json
import os
import random

from PIL import Image, ImageDraw
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
PREVIEW = os.path.join(ROOT, 'tools/preview')
TILE, SIZE = 8, 64
ELEMENTS = ['fire', 'water', 'air', 'earth']


def hexc(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


class Spirit:
    def __init__(self, name):
        self.name = name
        self.mats = {}
        self.parts = {'body': [], 'glow': [], 'orbit': []}

    def mat(self, key, base, jitter=18, pattern=None, dark=None):
        """材(8×8 の区画)。pattern: speck(暗い点)・grad(上が明るい)・streak(縦の筋)・wave(横の波)・glow(真ん中が明るい)。"""
        self.mats[key] = (len(self.mats), hexc(base), jitter, pattern, hexc(dark) if dark else None)

    def box(self, part, a, b, mat, rot=None):
        self.parts[part].append((a, b, mat, rot))

    def tile_uv(self, mat):
        i = self.mats[mat][0]
        u, v = (i % (SIZE // TILE)) * TILE, (i // (SIZE // TILE)) * TILE
        k = 16 / SIZE
        return [u * k, v * k, (u + TILE) * k, (v + TILE) * k]

    def texture(self):
        img = Image.new('RGBA', (SIZE, SIZE), (0, 0, 0, 0))
        px = img.load()
        for key, (i, base, jit, pat, dark) in self.mats.items():
            u0, v0 = (i % (SIZE // TILE)) * TILE, (i // (SIZE // TILE)) * TILE
            r = random.Random(i * 7919 + len(self.name))
            for y in range(TILE):
                for x in range(TILE):
                    d = r.randint(-jit, jit)
                    if pat == 'grad':
                        d += int((TILE / 2 - y) * 5)
                    elif pat == 'streak':
                        d += 14 if (x + (y // 3)) % 3 == 0 else -6
                    elif pat == 'wave':
                        d += 16 if (y + (1 if x % 4 < 2 else 0)) % 3 == 0 else -4
                    elif pat == 'glow':
                        d += int(28 - 9 * (abs(x - 3.5) + abs(y - 3.5)))
                    c = base
                    if pat == 'speck' and r.random() < 0.18 and dark:
                        c = dark
                    if pat == 'moss' and r.random() < 0.3 and dark:
                        c = dark
                    px[u0 + x, v0 + y] = tuple(max(0, min(255, ch + d)) for ch in c) + (255,)
        return img

    def model(self, part):
        elems = []
        for a, b, mat, rot in self.parts[part]:
            uv = self.tile_uv(mat)
            faces = {f: {'uv': uv, 'texture': '#t'} for f in ('north', 'south', 'east', 'west', 'up', 'down')}
            e = {'from': list(a), 'to': list(b), 'faces': faces}
            if part == 'glow':
                e['shade'] = False
            if rot:
                e['rotation'] = rot
            elems.append(e)
        tex = 'mmmo:item/summon_spirit_' + self.name
        return {'textures': {'t': tex, 'particle': tex}, 'elements': elems}


def body_common(s, head, torso, tail1, tail2, arm, core='core', eye='eye', arm_size=1):
    s.box('body', (5, 8, 5), (11, 14, 11), head)
    s.box('body', (6, 5, 6), (10, 8, 10), torso)
    s.box('body', (6.5, 3, 6.5), (9.5, 5, 9.5), tail1)
    s.box('body', (7.25, 1, 7.25), (8.75, 3, 8.75), tail2)
    w = arm_size
    s.box('body', (4 - w, 5, 7.5 - w / 2), (4.5, 8, 8.5 + w / 2), arm)
    s.box('body', (11.5, 5, 7.5 - w / 2), (12 + w, 8, 8.5 + w / 2), arm)
    # 目と芯(光る。前の面のわずか前)
    s.box('glow', (6, 10, 11), (7.5, 11.5, 11.15), eye)
    s.box('glow', (8.5, 10, 11), (10, 11.5, 11.15), eye)
    s.box('glow', (7, 5.75, 10), (9, 7.75, 10.15), core)


def fire():
    s = Spirit('fire')
    s.mat('head', '#C4401C', 16, 'grad')
    s.mat('torso', '#8E2A14', 14, 'speck', '#5A160A')
    s.mat('tail1', '#E0701E', 18, 'streak')
    s.mat('tail2', '#F4B23A', 18, 'streak')
    s.mat('flame', '#F08A1E', 20, 'streak')
    s.mat('flame_hi', '#FFE27A', 12, 'glow')
    s.mat('rod', '#E8A030', 14, 'streak')
    s.mat('rod_tip', '#FFF0A0', 10, 'glow')
    s.mat('eye', '#FFF6C8', 4, 'glow')
    s.mat('core', '#FFD060', 6, 'glow')
    body_common(s, 'head', 'torso', 'tail1', 'tail2', 'flame')
    # 炎の冠(段違い)
    for a, b in [((5.5, 14, 6), (8, 17, 8.5)), ((8.5, 14, 5.5), (10.5, 16, 8)), ((6.5, 14, 8.5), (9.5, 15.5, 10.5)), ((9, 14, 8.5), (10.5, 15, 10.5))]:
        s.box('body', a, b, 'flame')
    for a, b in [((6.25, 17, 6.75), (7.25, 18.5, 7.75)), ((9, 16, 6.25), (10, 17, 7.25)), ((7.5, 15.5, 9), (8.5, 16.5, 10))]:
        s.box('glow', a, b, 'flame_hi')
    # 回る炎の棒 4 本
    for dx, dz in [(5.5, 0), (-5.5, 0), (0, 5.5), (0, -5.5)]:
        x, z = 8 + dx, 8 + dz
        s.box('orbit', (x - 0.6, 4.5, z - 0.6), (x + 0.6, 9.5, z + 0.6), 'rod')
        s.box('orbit', (x - 0.4, 9.5, z - 0.4), (x + 0.4, 10.5, z + 0.4), 'rod_tip')
    return s


def water():
    s = Spirit('water')
    s.mat('head', '#2F7FC8', 14, 'wave')
    s.mat('torso', '#2560A0', 12, 'wave')
    s.mat('tail1', '#3A9AD8', 14, 'wave')
    s.mat('tail2', '#7CC8F0', 12, 'wave')
    s.mat('fin', '#5AB4E8', 12, 'streak')
    s.mat('drop', '#A8E2FF', 8, 'grad')
    s.mat('bubble', '#C8F0FF', 8, 'glow')
    s.mat('eye', '#E8FFFF', 4, 'glow')
    s.mat('core', '#7FF0FF', 6, 'glow')
    body_common(s, 'head', 'torso', 'tail1', 'tail2', 'fin')
    s.box('body', (6.5, 14, 6.5), (9.5, 15.5, 9.5), 'head')
    s.box('body', (7.25, 15.5, 7.25), (8.75, 17, 8.75), 'drop')
    s.box('body', (7.6, 17, 7.6), (8.4, 18, 8.4), 'drop')
    # 頭の横のひれ(薄い板)
    s.box('body', (3.8, 9.5, 6.5), (5, 13, 9.5), 'fin', {'angle': -22.5, 'axis': 'z', 'origin': [5, 11, 8]})
    s.box('body', (11, 9.5, 6.5), (12.2, 13, 9.5), 'fin', {'angle': 22.5, 'axis': 'z', 'origin': [11, 11, 8]})
    # 波打つ尾の先
    s.box('body', (7.75, 0, 8.5), (8.25, 1.5, 10), 'tail2')
    # 回る泡 3 つ
    for x, y, z, r in [(13.5, 9, 8, 0.9), (4, 6, 12, 0.7), (6, 11, 3, 0.6)]:
        s.box('orbit', (x - r, y - r, z - r), (x + r, y + r, z + r), 'bubble')
    return s


def air():
    s = Spirit('air')
    s.mat('head', '#D8F0EC', 12, 'grad')
    s.mat('torso', '#B6E0DA', 12, 'streak')
    s.mat('tail1', '#9CD6CE', 12, 'streak')
    s.mat('tail2', '#E8FFFA', 10, 'streak')
    s.mat('hair', '#88CCC4', 12, 'streak')
    s.mat('cloud', '#F4FFFC', 8, 'grad')
    s.mat('eye', '#3AB8A8', 4, 'glow')
    s.mat('core', '#C8FFF4', 6, 'glow')
    body_common(s, 'head', 'torso', 'tail1', 'tail2', 'hair')
    # 後ろへ流れる髪の板
    s.box('body', (5.5, 12.5, 2.5), (10.5, 14, 5), 'hair', {'angle': 22.5, 'axis': 'x', 'origin': [8, 13, 5]})
    s.box('body', (6.5, 10.5, 1.5), (9.5, 12, 5), 'hair', {'angle': 22.5, 'axis': 'x', 'origin': [8, 11, 5]})
    # ねじれる渦の尾
    for i, (x, z) in enumerate([(9.2, 8.6), (8.6, 9.4), (7.4, 9), (7, 7.6)]):
        s.box('body', (x - 0.5, 0.5 - i * 0.5, z - 0.5), (x + 0.5, 1.5 - i * 0.5, z + 0.5), 'tail2')
    # 回る雲の切れ端
    for x, y, z in [(14, 8, 8), (3, 10, 6), (8, 5, 2.5)]:
        s.box('orbit', (x - 1.3, y - 0.5, z - 1), (x + 1.3, y + 0.5, z + 1), 'cloud')
        s.box('orbit', (x - 0.6, y + 0.5, z - 0.6), (x + 0.8, y + 1.1, z + 0.6), 'cloud')
    return s


def earth():
    s = Spirit('earth')
    s.mat('head', '#7A7468', 16, 'speck', '#4E4A42')
    s.mat('torso', '#625C52', 14, 'speck', '#3E3A34')
    s.mat('tail1', '#6E5A44', 14, 'speck', '#4A3C2C')
    s.mat('tail2', '#8A7254', 12, 'speck', '#5C4A34')
    s.mat('moss', '#4E8A34', 14, 'moss', '#2E5A20')
    s.mat('leaf', '#6CC048', 12, 'grad')
    s.mat('arm', '#6E685E', 16, 'speck', '#46423A')
    s.mat('pebble', '#8A8478', 16, 'speck', '#5A564E')
    s.mat('amber', '#FFB436', 6, 'glow')
    s.mat('eye', '#FFE08A', 4, 'glow')
    s.mat('core', '#FFC24A', 6, 'glow')
    body_common(s, 'head', 'torso', 'tail1', 'tail2', 'arm', arm_size=2)
    # 苔の帽子と双葉
    s.box('body', (4.75, 13.5, 4.75), (11.25, 14.5, 11.25), 'moss')
    s.box('body', (5.5, 14.5, 5.5), (10, 15, 9.5), 'moss')
    s.box('body', (7.6, 15, 7.6), (8.4, 17, 8.4), 'leaf')
    s.box('body', (5.5, 16.5, 7.5), (7.6, 17, 9), 'leaf', {'angle': 22.5, 'axis': 'z', 'origin': [7.6, 16.7, 8]})
    s.box('body', (8.4, 16.5, 7.5), (10.5, 17, 9), 'leaf', {'angle': -22.5, 'axis': 'z', 'origin': [8.4, 16.7, 8]})
    # 額の琥珀(光る)
    s.box('glow', (7.25, 12, 11), (8.75, 13.5, 11.4), 'amber')
    # 回る小石
    for x, y, z, r in [(14, 7, 9, 1.1), (2.5, 9, 7, 0.9), (9, 4.5, 2.5, 0.8)]:
        s.box('orbit', (x - r, y - r, z - r), (x + r, y + r * 0.8, z + r), 'pebble')
    return s


# ---- 見本の絵(軽い等角の投影。面の平均の色と向きの明るさ)

def preview(spirits, path):
    W, H = 220, 260
    img = Image.new('RGBA', (W * len(spirits), H), (34, 36, 44, 255))
    d = ImageDraw.Draw(img)
    for n, s in enumerate(spirits):
        tex = s.texture()
        boxes = [(a, b, m, p) for p in ('body', 'orbit', 'glow') for a, b, m, _ in s.parts[p]]

        def proj(x, y, z):
            # 等角: x 右下、z 左下、y 上
            sx = (x - 8) * 6 - (z - 8) * 6
            sy = -(y) * 9 + ((x - 8) + (z - 8)) * 3.2
            return W * n + W / 2 + sx, H - 40 + sy

        faces = []
        for a, b, m, part in boxes:
            (x0, y0, z0), (x1, y1, z1) = a, b
            i = s.mats[m][0]
            u0, v0 = (i % (SIZE // TILE)) * TILE, (i // (SIZE // TILE)) * TILE
            avg = tex.crop((u0, v0, u0 + TILE, v0 + TILE)).resize((1, 1), Image.BOX).getpixel((0, 0))
            for pts, shade in [([(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], 1.0),
                               ([(x1, y0, z0), (x1, y1, z0), (x1, y1, z1), (x1, y0, z1)], 0.8),
                               ([(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)], 0.62)]:
                if part == 'glow':
                    shade = 1.15
                depth = sum(p[0] + p[2] - p[1] * 0.01 for p in pts) / 4
                col = tuple(min(255, int(c * shade)) for c in avg[:3]) + (255,)
                faces.append((depth, [proj(*p) for p in pts], col))
        for _, poly, col in sorted(faces, key=lambda f: f[0]):
            d.polygon(poly, fill=col, outline=(0, 0, 0, 90))
        d.text((W * n + 8, 8), s.name, fill=(230, 230, 230, 255))
        img.paste(tex.resize((64, 64), Image.NEAREST), (W * n + W - 70, 6))
    img.save(path)


def main():
    spirits = [fire(), water(), air(), earth()]
    os.makedirs(os.path.join(ASSETS, 'models/summon'), exist_ok=True)
    for s in spirits:
        s.texture().save(os.path.join(ASSETS, 'textures/item/summon_spirit_%s.png' % s.name))
        for part in ('body', 'glow', 'orbit'):
            with open(os.path.join(ASSETS, 'models/summon/spirit_%s_%s.json' % (s.name, part)), 'w') as f:
                json.dump(s.model(part), f, indent=1)
    os.makedirs(PREVIEW, exist_ok=True)
    preview(spirits, os.path.join(PREVIEW, 'spirit_models.png'))
    print('spirits', len(spirits))


if __name__ == '__main__':
    main()
