"""召喚士の専用スキル「巨き拳」の拳の立体の模型(バニラのブロックの模型 JSON)と絵。python3 tools/gen_fist_model.py
(依頼者の指示 2026-11-26「自分の両隣に巨大な拳として召喚されて通常攻撃がこれに置き換わる」。
 作り直し 2 回目 2026-11-26「見た目全然ちゃうやん、元の動画しっかり観察して」。
 作り直し 3 回目 2026-11-27「拳の見た目が電マとかバイブにしか見えない、あと透明になるから直して」→ 依頼者の決定: 握った拳の形・長い腕なし・常に不透明)

形: 握った左の拳(後ろから見て、親指が右 = -x。右の拳は描く時に左右を返す)。手の甲と手首は紫黒の地に桃藤色の鱗の山形。指は淡い桃藤色。
4 本の指の付け根の節(人差し指と中指が前へ一番出る、小指は低く短い)・その下に折り込んだ指の中節・掌に入る指先・
内側(-x)から前へ回る親指。手首は短く、手首の縁は桃藤色のぎざぎざ、両脇と上に桃色の棘の房(鰓。描く時に揺らす)。
透ける所は無い。
座標: ブロックの模型の単位(16 = 1 ブロック)。拳は +z を向き、掌が下(-y)。描く時の芯は (8, 8, 21)(拳の真ん中)。
出力:
  assets/mmmo/models/summon/fist_arm.json(手の甲と手首。鱗)・fist_hand.json(指と親指)・fist_gill.json(右側の棘の房。付け根が原点)
  assets/mmmo/textures/item/summon_fist.png(64×64。16×16 の区画)
  tools/preview/fist_model.png
"""
import json
import os
import random

from PIL import Image, ImageDraw
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'mmmo')
PREVIEW = os.path.join(HERE, 'preview')
TILE, SIZE = 16, 64
TEX = 'mmmo:item/summon_fist'

# 色(依頼者の決定 2026-12-08「色を全然違うものに」→ 案 A: 黒鉄の甲・灰色の指・溶岩の橙の棘)
DARK = (38, 36, 40)        # 手の甲と手首の地(黒鉄)
DEEP = (62, 58, 62)
MAUVE = (150, 60, 20)      # (模様は使わない。残すだけ)
PINK = (240, 120, 30)
HAND = (96, 90, 92)        # 指(灰色)
HAND_EDGE = (120, 114, 116)
HAND_IN = (80, 74, 76)
GILL = (250, 140, 40)      # 棘の溶岩の橙
GILL_TIP = (255, 220, 120)


def rgb(c, d=0):
    return tuple(max(0, min(255, v + d)) for v in c) + (255,)


def tile_scale(px, u0, v0, seed, along_u=True):
    """前腕の鱗: 紫黒の地に、山形(拳の向きへ尖る)の縁が 4 段。along_u = 山形が u の向きへ並ぶ(横の面)、False は v(上下の面)。"""
    r = random.Random(seed)
    for y in range(TILE):
        for x in range(TILE):
            a, b = (x, y) if along_u else (y, x)
            # 山形: 段の位置 a から、横の位置 b の真ん中ほど前へ尖る
            d = (a + abs(b - 7.5) * 0.55) % 4
            c = PINK if d < 0.8 else MAUVE if d < 1.6 else DEEP if d < 2.4 else DARK
            if r.random() < 0.08:
                c = DEEP if c == DARK else DARK
            px[u0 + x, v0 + y] = rgb(c, r.randint(-5, 5))


def tile_collar(px, u0, v0, seed):
    """節の前の縁: ぎざぎざの桃藤色。"""
    r = random.Random(seed)
    for y in range(TILE):
        for x in range(TILE):
            t = (x + (y // 2) * 2) % 4
            c = PINK if t == 0 else MAUVE if t == 1 else DEEP
            px[u0 + x, v0 + y] = rgb(c, r.randint(-6, 6))


def tile_hand(px, u0, v0, seed):
    """指の肌: 淡い桃藤色。節の皺(横の細い線)が 2 本。"""
    r = random.Random(seed)
    for y in range(TILE):
        for x in range(TILE):
            c = HAND_IN if y in (5, 11) and 2 <= x <= 13 else HAND_EDGE if y == 0 else HAND
            px[u0 + x, v0 + y] = rgb(c, r.randint(-3, 3))


def tile_knuckle(px, u0, v0, seed):
    """指の付け根の節: 真ん中が明るく盛り上がり、縁が少し暗い。"""
    r = random.Random(seed)
    for y in range(TILE):
        for x in range(TILE):
            dx, dy = abs(x - 7.5) / 7.5, abs(y - 7.5) / 7.5
            c = HAND_EDGE if dx < 0.45 and dy < 0.45 else HAND if max(dx, dy) < 0.85 else HAND_IN
            px[u0 + x, v0 + y] = rgb(c, r.randint(-3, 3))


def tile_gill(px, u0, v0, seed):
    r = random.Random(seed)
    for y in range(TILE):
        for x in range(TILE):
            c = GILL_TIP if (x + y) % 5 == 0 else GILL
            px[u0 + x, v0 + y] = rgb(c, r.randint(-8, 8))


def tile_flat(px, u0, v0, seed, c, jit=5):
    r = random.Random(seed)
    for y in range(TILE):
        for x in range(TILE):
            px[u0 + x, v0 + y] = rgb(c, r.randint(-jit, jit))


TILES = ['scale_u', 'scale_v', 'collar', 'hand', 'gill', 'dark', 'knuckle']


# 無地の色のゆらぎ(0 = 完全な一色)
PLAIN_JIT = 2


def texture():
    img = Image.new('RGBA', (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()
    for i, name in enumerate(TILES):
        u0, v0 = (i % (SIZE // TILE)) * TILE, (i // (SIZE // TILE)) * TILE
        # 模様なしの無地(依頼者の指示 2026-11-27「その変な模様やめよう」→ 鱗・ぎざぎざ・皺・節の濃淡を消す。棘は残す)
        if name in ('scale_u', 'scale_v', 'dark'):
            tile_flat(px, u0, v0, 51, DARK, PLAIN_JIT)
        elif name == 'collar':
            tile_flat(px, u0, v0, 21, DEEP, PLAIN_JIT)
        elif name in ('hand', 'knuckle'):
            tile_flat(px, u0, v0, 31, HAND, PLAIN_JIT)
        elif name == 'gill':
            tile_gill(px, u0, v0, 41)
    return img


def uv(name):
    i = TILES.index(name)
    u, v = (i % (SIZE // TILE)) * TILE, (i // (SIZE // TILE)) * TILE
    k = 16 / SIZE
    return [u * k, v * k, (u + TILE) * k, (v + TILE) * k]


class Model:
    def __init__(self):
        self.parts = {'arm': [], 'hand': [], 'gill': []}

    def box(self, part, a, b, tile, rot=None, faces=None):
        """faces: 面ごとの区画(無ければ tile)。"""
        self.parts[part].append((a, b, tile, rot, faces or {}))

    def model(self, part):
        elems = []
        for a, b, tile, rot, faces in self.parts[part]:
            e = {'from': list(a), 'to': list(b),
                 'faces': {f: {'uv': uv(faces.get(f, tile)), 'texture': '#t'} for f in ('north', 'south', 'east', 'west', 'up', 'down')}}
            if rot:
                e['rotation'] = rot
            elems.append(e)
        return {'textures': {'t': TEX, 'particle': TEX}, 'elements': elems}


def build():
    m = Model()
    scale = {'east': 'scale_u', 'west': 'scale_u', 'up': 'scale_v', 'down': 'dark', 'north': 'dark', 'south': 'dark'}
    # 手首(短い。鱗)と、手首の縁(ぎざぎざ。少し張り出す)
    m.box('arm', (3.5, 4, 5), (12.5, 12.5, 13), 'scale_u', faces=scale)
    m.box('arm', (2.75, 3.25, 10), (13.25, 13.25, 12.5), 'collar', faces={'north': 'dark'})
    # 手の甲(鱗。後ろから前へ少し下がる)
    m.box('arm', (1.5, 7.5, 12), (14.5, 14, 19), 'scale_u', faces=scale)
    m.box('arm', (1, 7, 18.5), (15, 13.5, 24.5), 'scale_u', faces=scale)
    # 掌(指の下。指と同じ肌)
    m.box('hand', (1.5, 2, 13), (14.5, 8, 24), 'hand')
    # 指の付け根の節 4 つ(-x が人差し指。左の拳なので親指と人差し指が -x。人差し指と中指が前へ一番出る、小指は低く短い)
    for x0, x1, y0, y1, z1 in ((1, 4.6, 6.5, 13, 30), (4.6, 8.2, 6.5, 13.5, 30.5), (8.2, 11.6, 6, 13, 29.5), (11.6, 15, 5.5, 12, 28.5)):
        m.box('hand', (x0 + 0.1, y0, 24), (x1 - 0.1, y1, z1), 'knuckle', faces={'south': 'knuckle', 'up': 'knuckle'})
        # 折り込んだ指の中節(節の下。前の面が拳の正面になる)
        m.box('hand', (x0 + 0.2, 1.5, 22.5), (x1 - 0.2, y0, z1 - 1), 'hand')
        # 掌へ入る指先
        m.box('hand', (x0 + 0.4, 1, 17), (x1 - 0.4, 3, 23), 'hand')
    # 親指: 内側(-x)の付け根から前へ回り、人差し指と中指の中節の前を横切る
    m.box('hand', (-1, 2, 15), (2.5, 7.5, 24), 'hand')
    m.box('hand', (-0.5, 1.5, 23.5), (3, 6, 28), 'hand')
    m.box('hand', (1, 1.2, 27.5), (8.5, 4.8, 31), 'knuckle', faces={'south': 'hand'})
    # 棘の房(右側。付け根が原点、外(+x)と後ろ(−z)へ。長さの違う 4 本)
    for j, (y, ln, ang) in enumerate([(3.5, 8, 22.5), (1, 10, 45), (-1.5, 9, 22.5), (-4, 6.5, 45)]):
        rot = {'angle': ang, 'axis': 'y', 'origin': [0, y, 0]}
        m.box('gill', (0, y - 0.5, -ln), (1, y + 0.5, 0), 'gill', rot)
        m.box('gill', (0.15, y + 0.5, -ln * 0.6), (0.85, y + 1.4, -ln * 0.6 + 1.2), 'gill', rot)
    # 作り込み(依頼者の指示 2026-12-08「拳の形を作り込む」。召喚士の拳と双つの巨き拳で共通)
    # 指の付け根の節の上の棘(甲の地の色の台と、棘の色の先)
    for x0, x1, y1, z1 in ((1, 4.6, 13, 30), (4.6, 8.2, 13.5, 30.5), (8.2, 11.6, 13, 29.5), (11.6, 15, 12, 28.5)):
        cx = (x0 + x1) / 2
        m.box('hand', (cx - 1, y1 - 0.5, z1 - 4), (cx + 1, y1 + 2, z1 - 1), 'dark')
        m.box('hand', (cx - 0.5, y1 + 2, z1 - 3.2), (cx + 0.5, y1 + 4.5, z1 - 1.8), 'gill')
    # 手の甲の背の稜(真ん中の高い板と棘 3 本、両脇の段)
    m.box('arm', (6.5, 13.5, 11), (9.5, 17, 24), 'dark')
    m.box('arm', (7.25, 17, 12.5), (8.75, 20, 22), 'collar')
    for z in (13, 17, 21):
        m.box('arm', (7.4, 20, z), (8.6, 22.5, z + 1.6), 'gill')
    m.box('arm', (0.5, 12.5, 13), (3.5, 15, 23), 'collar')
    m.box('arm', (12.5, 12.5, 13), (15.5, 15, 23), 'collar')
    # 手首の太い枷と、後ろへ伸びる棘 5 本
    m.box('arm', (1.5, 2, 4), (14.5, 14.5, 8), 'collar', faces={'north': 'dark'})
    m.box('arm', (2.5, 3, 0), (13.5, 13.5, 4), 'dark')
    for x, y in ((3, 12), (13, 12), (3, 4), (13, 4), (8, 14)):
        m.box('arm', (x - 0.75, y - 0.75, -5), (x + 0.75, y + 0.75, 0), 'gill')
    return m


def _views(m, tex, yaw, pitch, W=300, H=300, k=9.0):
    """箱を奥行きの記録つきで塗る(正射影。yaw・pitch は度)。棘は手首の右脇に付けて描く。"""
    import math
    cy, sy, cp, sp = math.cos(math.radians(yaw)), math.sin(math.radians(yaw)), math.cos(math.radians(pitch)), math.sin(math.radians(pitch))

    def view(x, y, z):
        x, y, z = x - 8, y - 8, z - 18
        x, z = x * cy - z * sy, x * sy + z * cy
        y, z = y * cp - z * sp, y * sp + z * cp
        return W / 2 + x * k, H / 2 - y * k, z

    img = Image.new('RGBA', (W, H), (60, 70, 60, 255))
    px = img.load()
    zb = [[-1e9] * W for _ in range(H)]
    light = (0.35, 0.8, 0.45)
    for part, off in (('arm', (0, 0, 0)), ('hand', (0, 0, 0)), ('gill', (13.5, 8, 15))):
        for a, b, tile, rot, fmap in m.parts[part]:
            (x0, y0, z0), (x1, y1, z1) = [tuple(p + o for p, o in zip(v, off)) for v in (a, b)]
            i = TILES.index(tile)
            u0, v0 = (i % (SIZE // TILE)) * TILE, (i // (SIZE // TILE)) * TILE
            avg = tex.crop((u0, v0, u0 + TILE, v0 + TILE)).resize((1, 1), Image.BOX).getpixel((0, 0))
            for n, q in (((0, 1, 0), [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)]), ((0, -1, 0), [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)]),
                         ((1, 0, 0), [(x1, y0, z0), (x1, y1, z0), (x1, y1, z1), (x1, y0, z1)]), ((-1, 0, 0), [(x0, y0, z0), (x0, y1, z0), (x0, y1, z1), (x0, y0, z1)]),
                         ((0, 0, 1), [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]), ((0, 0, -1), [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)])):
                sh = 0.55 + 0.45 * max(0, n[0] * light[0] + n[1] * light[1] + n[2] * light[2])
                col = tuple(min(255, int(c * sh)) for c in avg[:3]) + (255,)
                pts = [view(*p) for p in q]
                xs, ys = [p[0] for p in pts], [p[1] for p in pts]
                zavg = sum(p[2] for p in pts) / 4
                for yy in range(max(0, int(min(ys))), min(H, int(max(ys)) + 1)):
                    for xx in range(max(0, int(min(xs))), min(W, int(max(xs)) + 1)):
                        # 四角(凸)の中か
                        inside = True
                        for j in range(4):
                            ax, ay, _ = pts[j]
                            bx, by, _ = pts[(j + 1) % 4]
                            if (bx - ax) * (yy - ay) - (by - ay) * (xx - ax) > 0.5:
                                inside = False
                                break
                        if not inside:
                            inside = True
                            for j in range(4):
                                ax, ay, _ = pts[j]
                                bx, by, _ = pts[(j + 1) % 4]
                                if (bx - ax) * (yy - ay) - (by - ay) * (xx - ax) < -0.5:
                                    inside = False
                                    break
                        if inside and zavg > zb[yy][xx]:
                            zb[yy][xx] = zavg
                            px[xx, yy] = col
    return img


def preview(m, tex, path):
    """左の拳を 3 方から(斜め前・横・後ろ斜め上)。"""
    views = [(25, 25), (-60, 15), (160, 35)]
    out = Image.new('RGBA', (300 * len(views) + 140, 300), (60, 70, 60, 255))
    for i, (yw, pt) in enumerate(views):
        out.paste(_views(m, tex, yw, pt), (300 * i, 0))
    t = tex.resize((128, 128), Image.NEAREST)
    out.paste(t, (300 * len(views) + 6, 6), t)
    ImageDraw.Draw(out).text((8, 8), 'giant fist (left)', fill=(240, 240, 240, 255))
    out.save(path)


def main():
    m = build()
    tex = texture()
    os.makedirs(os.path.join(ASSETS, 'models/summon'), exist_ok=True)
    tex.save(os.path.join(ASSETS, 'textures/item/summon_fist.png'))
    for part in ('arm', 'hand', 'gill'):
        with open(os.path.join(ASSETS, 'models/summon/fist_%s.json' % part), 'w') as f:
            json.dump(m.model(part), f, indent=1)
    os.makedirs(PREVIEW, exist_ok=True)
    preview(m, tex, os.path.join(PREVIEW, 'fist_model.png'))
    print('fist', {k: len(v) for k, v in m.parts.items()})


if __name__ == '__main__':
    main()
