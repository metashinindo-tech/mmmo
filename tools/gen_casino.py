#!/usr/bin/env python3
"""カジノ(依頼者の決定 2026-11-21。docs/notes/p4-casino.md)の素材とデータを 1 か所から書く。何度書いても同じ形。
python3 tools/gen_casino.py

書く物:
  assets/mmmo/textures/gui/casino/symbol_<絵柄>.png   スロットの絵柄(32×32。魔物の模型を tools/geoshot.py で描いて色を減らす)
  assets/mmmo/textures/gui/casino/coin.png            コインの印(16×16)
  assets/mmmo/textures/block/slot_machine.png、models/block/slot_machine.json、blockstates/slot_machine.json   スロット台
  assets/mmmo/textures/item/<薬>.png、models/item/<薬>.json、textures/mob_effect/<効果>.png   カジノ限定の薬 2 つと効果の印
  data/mmmo/rpg/casino/milfen.json                    両替の値段と景品(casino/CasinoDef)
  lang/ja_jp.json                                     名前と画面の文
絵柄の並びと倍率は Java の casino/Slots が正(ここは絵だけ。並びは SYMBOLS と揃える)。
確認: tools/preview/casino_assets.png
"""
import glob
import json
import os
import sys

import numpy as np
from PIL import Image, ImageDraw
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import geoshot  # noqa: E402
import pixel_icon  # noqa: E402

ROOT = os.path.join(HERE, '..')
RES = os.path.join(ROOT, 'src/main/resources')
ASSETS = os.path.join(RES, 'assets/mmmo')
RPG = os.path.join(RES, 'data/mmmo/rpg')
LANG = os.path.join(ASSETS, 'lang/ja_jp.json')
PREVIEW = os.path.join(HERE, 'preview')
KEY = (255, 0, 255)
O = (38, 34, 48)

# スロットの絵柄(casino/Slots.SYMBOLS と同じ並び。弱い順。後ろの 2 つはボス): 魔物、描く向き(向き・見下ろし)
SYMBOLS = [('meadow_slime', 200, 15), ('plains_wolf', 210, 12), ('horned_boar', 210, 12), ('thorn_spider', 200, 25),
           ('hollow_knight', 200, 10), ('moss_wolf_king', 200, 12)]
SYMBOL_PX, SYMBOL_COLORS = 32, 8


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')


# ---- スロットの絵柄

def symbol(mob, yaw, pitch):
    geo = os.path.join(ASSETS, 'geo/entity/%s.geo.json' % mob)
    tex = os.path.join(ASSETS, 'textures/entity/%s.png' % mob)
    glow = os.path.join(ASSETS, 'textures/entity/%s_glowmask.png' % mob)
    tmp = os.path.join(PREVIEW, '_casino_%s.png' % mob)
    geoshot.shot(geo, tex, tmp, yaw=yaw, pitch=pitch, size=320, glow_path=glow if os.path.exists(glow) else None, bg=KEY)
    a = np.asarray(Image.open(tmp).convert('RGB')).astype(int)
    os.remove(tmp)
    mask = np.abs(a - np.array(KEY)).sum(axis=2) > 60
    ys, xs = np.nonzero(mask)
    p = Image.fromarray(np.dstack([a, mask * 255]).astype(np.uint8), 'RGBA').crop((xs.min(), ys.min(), xs.max() + 1, ys.max() + 1))
    n = SYMBOL_PX - 2
    k = min(n / p.width, n / p.height)
    w, h = max(1, round(p.width * k)), max(1, round(p.height * k))
    small = np.asarray(p.resize((w, h), Image.LANCZOS)).copy()
    solid = small[..., 3] > 120
    rgb = np.asarray(Image.fromarray(small[..., :3]).quantize(colors=SYMBOL_COLORS, method=Image.Quantize.MEDIANCUT).convert('RGB'))
    out = Image.new('RGBA', (SYMBOL_PX, SYMBOL_PX), (0, 0, 0, 0))
    px = out.load()
    ox, oy = (SYMBOL_PX - w) // 2, (SYMBOL_PX - h) // 2
    for y in range(h):
        for x in range(w):
            if solid[y, x]:
                px[ox + x, oy + y] = tuple(int(c) for c in rgb[y, x]) + (255,)
    for y in range(-1, h + 1):   # 縁取り
        for x in range(-1, w + 1):
            if 0 <= x < w and 0 <= y < h and solid[y, x]:
                continue
            if any(0 <= x + dx < w and 0 <= y + dy < h and solid[y + dy, x + dx] for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                if 0 <= ox + x < SYMBOL_PX and 0 <= oy + y < SYMBOL_PX:
                    px[ox + x, oy + y] = O + (255,)
    return out


# ---- スロット台(北向き。正面 = 北の面)。部品: 名前 → (from, to)。絵は 1 単位 = 1 画素で 64×64 に詰める

PARTS = [
    ('base', (1, 0, 3), (15, 3, 15)),
    ('body', (2, 3, 4), (14, 20, 15)),
    ('tray', (4, 3, 1), (12, 5, 4)),
    ('shelf', (2, 8, 2), (14, 10, 4)),
    ('screen', (2, 10, 3), (14, 20, 4)),   # 画面(縁 1 画素の中 = x 3〜13・y 11〜19 にリール 3 本。動く絵柄は client/fx/SlotReels が上に描く)
    ('sign', (3, 20, 6), (13, 26, 13)),
]
# レバー(依頼者の決定 2026-11-21: 台とは別に置く。台の右隣の台座と棒)。棒と玉は、倒れた時に根元(LEVER_PIVOT)で手前へ回す
LEVER_PARTS = [
    ('post', (4, 0, 4), (12, 9, 12)),
    ('base', (3, 9, 3), (13, 11, 13)),
    ('arm', (7.5, 11, 7.5), (8.5, 20, 8.5)),
    ('ball', (6.5, 20, 6.5), (9.5, 23, 9.5)),
]
LEVER_PIVOT, LEVER_PULL = [8, 11, 8], -45
# 遊びの机(② ルーレット・ブラックジャック・ポーカー。緑の羅紗の天板と暗い木の脚。天板の高さ 14 = casino/table/TableSpot.TOP)
TABLE_PARTS = [
    ('leg', (2, 0, 2), (14, 11, 14)),
    ('felt', (0, 11, 0), (16, 14, 16)),
]
FELT, FELT_D, WOOD, WOOD_D = (30, 110, 62), (24, 92, 52), (70, 44, 28), (48, 30, 20)
# パチンコ台(④ 2026-11-21。横 2 × 縦 2 の 4 ブロックで 1 台。part = 客から見て 0 左下・1 右下・2 左上・3 右上)。北向きの模型では、客から見た左が x の大きい側。
# 正面のガラスの中(盤面)= 横は左右の縁 2 を除く 28、縦は下の 7 と上の 2 を除く 23(casino/pachinko/PinballBoard の W・H。2026-11-26 にピンボールへ置き換え。盤面と玉は client/casino/PachinkoRender が描く)
PACHINKO_PARTS = [
    [('pbody0', (0, 0, 3), (16, 16, 15)), ('ptray', (3, 3, 1), (14, 5, 3))],
    [('pbody1', (0, 0, 3), (16, 16, 15)), ('phandle', (2, 2, 0), (7, 7, 3))],
    [('pbody2', (0, 0, 3), (16, 16, 15))],
    [('pbody3', (0, 0, 3), (16, 16, 15))],
]
NAVY, NAVY_L = (20, 24, 56), (34, 40, 84)
# ルーレットの回転盤の並び(ヨーロッパ式。0 が 1 つ)と赤の数字。casino/table/Roulette と揃える
WHEEL = [0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26]
REDS = {1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36}
DIGITS = {'0': ('111', '101', '101', '101', '111'), '1': ('010', '110', '010', '010', '111'), '2': ('111', '001', '111', '100', '111'), '3': ('111', '001', '111', '001', '111'),
          '4': ('101', '101', '111', '001', '001'), '5': ('111', '100', '111', '001', '111'), '6': ('111', '100', '111', '101', '111'), '7': ('111', '001', '010', '010', '010'),
          '8': ('111', '101', '111', '101', '111'), '9': ('111', '101', '111', '001', '111')}


def wheel_image(size=128):
    """回転盤(上から見た絵。上 = 並びの 0 番、時計回り)。外から: 金の縁・玉の走る溝・数字の輪・色の枡・金の中心。"""
    big = size * 4
    im = Image.new('RGBA', (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    c = big / 2

    def ring(r, fill):
        d.ellipse((c - r * big / 2, c - r * big / 2, c + r * big / 2, c + r * big / 2), fill=fill)

    ring(1.0, GOLD_D + (255,))
    ring(0.96, GOLD + (255,))
    ring(0.9, WOOD_D + (255,))
    ring(0.8, DARK + (255,))
    n = len(WHEEL)
    step = 360.0 / n
    for i, num in enumerate(WHEEL):
        col = (40, 150, 70) if num == 0 else (RED if num in REDS else (26, 24, 30))
        a0 = -90 + (i - 0.5) * step
        r = 0.78 * big / 2
        d.pieslice((c - r, c - r, c + r, c + r), a0, a0 + step, fill=col + (255,), outline=GOLD_D + (255,))
    ring(0.42, WOOD + (255,))
    ring(0.36, GOLD + (255,))
    ring(0.12, GOLD_L + (255,))
    im = im.resize((size, size), Image.LANCZOS)
    # 数字(3×5 画素の字。枡ごとに回して置く)
    for i, num in enumerate(WHEEL):
        s = str(num)
        tile = Image.new('RGBA', (len(s) * 4 + 1, 7), (0, 0, 0, 0))
        for k, ch in enumerate(s):
            for yy, row in enumerate(DIGITS[ch]):
                for xx, bit in enumerate(row):
                    if bit == '1':
                        tile.putpixel((1 + k * 4 + xx, 1 + yy), (255, 255, 255, 255))
        ang = i * step
        rot = tile.rotate(-ang, expand=True, resample=Image.NEAREST)
        rr = 0.62 * size / 2
        x = size / 2 + rr * np.sin(np.radians(ang)) - rot.width / 2
        y = size / 2 - rr * np.cos(np.radians(ang)) - rot.height / 2
        im.alpha_composite(rot, (int(round(x)), int(round(y))))
    a = np.asarray(im).copy()
    a[..., 3] = np.where(a[..., 3] > 127, 255, 0)
    return Image.fromarray(a)


def chip_image():
    """チップ(白い円に縁の刻み。色は描く時に掛ける)。"""
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.ellipse((1, 1, 14, 14), fill=(255, 255, 255, 255), outline=(90, 90, 90, 255))
    d.ellipse((4, 4, 11, 11), outline=(170, 170, 170, 255))
    for (x, y) in ((7, 1), (8, 1), (7, 14), (8, 14), (1, 7), (1, 8), (14, 7), (14, 8)):
        im.putpixel((x, y), (60, 60, 60, 255))
    return im
ATLAS = 64
RED, RED_D, RED_L = (176, 36, 44), (120, 22, 30), (214, 70, 70)
GOLD, GOLD_D, GOLD_L = (232, 190, 80), (160, 116, 40), (255, 236, 150)
DARK, GLASS = (28, 24, 34), (20, 30, 44)


def face_size(frm, to, face):
    dx, dy, dz = (to[i] - frm[i] for i in range(3))
    w, h = {'north': (dx, dy), 'south': (dx, dy), 'east': (dz, dy), 'west': (dz, dy), 'up': (dx, dz), 'down': (dx, dz)}[face]
    return max(1, int(round(w))), max(1, int(round(h)))


def paint(d, name, face, x, y, w, h, icons):
    """部品の 1 面を塗る。"""
    shade = {'north': 1.0, 'south': 0.75, 'east': 0.85, 'west': 0.85, 'up': 1.1, 'down': 0.6}[face]

    def c(rgb):
        return tuple(min(255, int(v * shade)) for v in rgb) + (255,)

    box = (x, y, x + w - 1, y + h - 1)
    if name in ('base', 'tray', 'shelf', 'arm'):
        d.rectangle(box, fill=c(GOLD), outline=c(GOLD_D))
        if name == 'shelf' and face in ('up', 'north'):
            for i, col in enumerate((RED_L, (90, 200, 120), (90, 150, 240))):   # 押しボタン 3 つ
                d.rectangle((x + 2 + i * 4, y + h // 2 - (1 if h > 1 else 0), x + 3 + i * 4, y + h // 2), fill=col + (255,))
        if name == 'tray' and face == 'up':
            d.rectangle((x + 1, y + 1, x + w - 2, y + h - 2), fill=c(DARK))
    elif name == 'ball':
        d.rectangle(box, fill=c(RED_L), outline=c(RED_D))
    elif name == 'screen':
        d.rectangle(box, fill=c(GOLD), outline=c(GOLD_D))
        if face == 'north':
            d.rectangle((x + 1, y + 1, x + w - 2, y + h - 2), fill=GLASS + (255,))
            # リールの窓(幅 10・高さ 6 の白い帯。絵柄 3 つは client/fx/SlotReels がこの上に描く)と、当たりの線の印
            d.rectangle((x + 1, y + 2, x + w - 2, y + h - 3), fill=(240, 236, 222, 255))
            for xx in (x + 1, x + w - 2):
                d.point((xx, y + h // 2), fill=RED_L + (255,))
    elif name.startswith('pbody'):
        part = int(name[-1])
        d.rectangle(box, fill=c(RED), outline=c(RED_D))
        if face == 'north':
            # 盤面(紺)。下の段は上の 9 行、上の段は下の 14 行。左の列は左の縁 2、右の列は右の縁 2 を残す
            bx0, bx1 = (x + 2, x + w - 1) if part % 2 == 0 else (x, x + w - 3)
            by0, by1 = (y, y + 8) if part < 2 else (y + 2, y + h - 1)
            d.rectangle((x, y, x + w - 1, y + h - 1), fill=c(RED))
            d.rectangle((bx0, by0, bx1, by1), fill=c(NAVY))
            for yy in range(by0, by1 + 1):
                for xx in range(bx0, bx1 + 1):
                    if (xx * 7 + yy * 13 + part * 5) % 23 == 0:
                        d.point((xx, yy), fill=c(NAVY_L))
            # 盤面の縁に金の線
            if part % 2 == 0:
                d.line((bx0 - 1, by0, bx0 - 1, by1), fill=c(GOLD))
            else:
                d.line((bx1 + 1, by0, bx1 + 1, by1), fill=c(GOLD))
            if part < 2:
                d.line((bx0, by1 + 1, bx1, by1 + 1), fill=c(GOLD))
            else:
                d.line((bx0, by0 - 1, bx1, by0 - 1), fill=c(GOLD))
                d.line((x, y, x + w - 1, y), fill=c(GOLD_L))
    elif name == 'ptray':
        d.rectangle(box, fill=(190, 194, 204, 255), outline=(120, 124, 136, 255))
    elif name == 'phandle':
        d.rectangle(box, fill=c(GOLD), outline=c(GOLD_D))
        if face == 'north':
            d.rectangle((x + 1, y + 1, x + w - 2, y + h - 2), fill=c(GOLD_L))
            d.rectangle((x + 2, y + 2, x + w - 3, y + h - 3), fill=c(DARK))
    elif name == 'felt':
        if face == 'up':
            d.rectangle(box, fill=FELT + (255,))
            for yy in range(y, y + h):
                for xx in range(x, x + w):
                    if (xx * 3 + yy * 5) % 7 == 0:
                        d.point((xx, yy), fill=FELT_D + (255,))
        else:
            d.rectangle(box, fill=c(WOOD), outline=c(GOLD_D))
    elif name == 'leg':
        d.rectangle(box, fill=c(WOOD_D), outline=c(WOOD))
    elif name == 'post':
        d.rectangle(box, fill=c(RED), outline=c(RED_D))
        if face != 'up' and face != 'down':
            d.rectangle((x + 2, y + 2, x + w - 3, y + h - 3), outline=c(GOLD_D))
    elif name == 'sign':
        d.rectangle(box, fill=c(RED_D), outline=c(GOLD))
        if face in ('north', 'south'):
            for i in range(3):   # 金の「7」を 3 つ
                x0 = x + 1 + i * 3
                d.line((x0, y + 1, x0 + 1, y + 1), fill=GOLD_L + (255,))
                d.line((x0 + 1, y + 2, x0 + 1, y + 2), fill=GOLD_L + (255,))
                d.line((x0, y + 3, x0, y + 4), fill=GOLD_L + (255,))
    else:   # body
        d.rectangle(box, fill=c(RED), outline=c(RED_D))
        if face == 'north':
            d.rectangle((x + 1, y + 1, x + w - 2, y + 2), fill=c(GOLD))
            d.rectangle((x + 3, y + h - 6, x + w - 4, y + h - 3), fill=c(DARK))          # 払い出し口
            d.line((x + 2, y + h - 8, x + w - 3, y + h - 8), fill=c(GOLD))
        elif face in ('east', 'west'):
            d.rectangle((x + 2, y + 3, x + w - 3, y + h - 4), outline=c(GOLD_D))
            d.rectangle((x + w // 2 - 1, y + h // 2 - 1, x + w // 2, y + h // 2), fill=c(GOLD_L))
        elif face == 'up':
            d.rectangle((x + 1, y + 1, x + w - 2, y + h - 2), outline=c(GOLD_D))


def block_model(name, parts, icons, pulled=None, facing=True, state=True):
    """部品の箱を 1 枚の絵に詰めて、ブロックの模型を書く。pulled = (軸の点, 角度) を渡すと、棒と玉を倒した模型 <name>_pulled も書く。"""
    atlas = Image.new('RGBA', (ATLAS, ATLAS), (0, 0, 0, 0))
    d = ImageDraw.Draw(atlas)
    cx, cy, row_h = 0, 0, 0
    elements = []
    for part, frm, to in parts:
        faces = {}
        for face in ('north', 'south', 'east', 'west', 'up', 'down'):
            w, h = face_size(frm, to, face)
            if cx + w > ATLAS:
                cx, cy, row_h = 0, cy + row_h, 0
            assert cy + h <= ATLAS, name + ' の絵が 64×64 に収まらない'
            paint(d, part, face, cx, cy, w, h, icons)
            k = 16 / ATLAS
            faces[face] = {'uv': [cx * k, cy * k, (cx + w) * k, (cy + h) * k], 'texture': '#all'}
            cx += w
            row_h = max(row_h, h)
        elements.append({'from': list(frm), 'to': list(to), 'faces': faces})
    os.makedirs(os.path.join(ASSETS, 'textures/block'), exist_ok=True)
    atlas.save(os.path.join(ASSETS, 'textures/block/%s.png' % name))
    tex = {'all': 'mmmo:block/' + name, 'particle': 'minecraft:block/gold_block'}
    write(os.path.join(ASSETS, 'models/block/%s.json' % name), {'textures': tex, 'elements': elements})
    rot = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
    if not state:
        return atlas
    if not facing:
        variants = {'': {'model': 'mmmo:block/' + name}}
    elif pulled is None:
        variants = {'facing=' + f: dict({'model': 'mmmo:block/' + name}, **({'y': r} if r else {})) for f, r in rot.items()}
    else:
        origin, angle = pulled
        moved = [dict(e, rotation={'origin': origin, 'axis': 'x', 'angle': angle}) if part in ('arm', 'ball') else e for (part, _, _), e in zip(parts, elements)]
        write(os.path.join(ASSETS, 'models/block/%s_pulled.json' % name), {'textures': tex, 'elements': moved})
        variants = {'facing=%s,pulled=%s' % (f, 'true' if on else 'false'): dict({'model': 'mmmo:block/' + name + ('_pulled' if on else '')}, **({'y': r} if r else {}))
                    for f, r in rot.items() for on in (False, True)}
    write(os.path.join(ASSETS, 'blockstates/%s.json' % name), {'variants': variants})
    return atlas


# ---- 16×16 の絵(コイン・薬・効果の印)

COIN = (["................", ".....oooooo.....", "...ooyyyyyyoo...", "..oyyYYYYYYyyo..", "..oyYYyyyyYYyo..", ".oyYYyoYYoyYYyo.",
         ".oyYyoYYYYoyYyo.", ".oyYyYYooYYyYyo.", ".oyYyYYooYYyYyo.", ".oyYyoYYYYoyYyo.", ".oyYYyoYYoyYYdo.", "..oyYYyyyyYYdo..",
         "..oyyYYYYYYddo..", "...ooyyyyddoo...", ".....oooooo.....", "................"],
        {'o': O, 'y': (232, 190, 80), 'Y': (255, 236, 150), 'd': (160, 116, 40)})


def tonic(liquid, light, mark):
    """丸い瓶(金の栓)。mark = 瓶の中の印の色。"""
    rows = ["................", "......oooo......", "......oyyo......", "......oggo......", ".....ogwwgo.....", "....ogllllgo....",
            "...ogllLLllgo...", "...oglLmmLlgo...", "..ogllmMMmllgo..", "..ogllmMMmllgo..", "..oglllmmlllgo..", "...ogllllllgo...",
            "...oglllllldo...", "....ogggggdo....", ".....oooooo.....", "................"]
    return rows, {'o': O, 'y': (232, 190, 80), 'g': (200, 220, 230), 'w': (245, 250, 255), 'l': liquid, 'L': light, 'm': mark, 'M': (255, 255, 240), 'd': (140, 160, 175)}


TONICS = {
    'wisdom_tonic': tonic((70, 110, 220), (130, 170, 250), (200, 220, 255)),
    'fortune_tonic': tonic((60, 170, 90), (120, 220, 140), (240, 220, 110)),
    'fest_tonic': tonic((220, 150, 40), (250, 200, 90), (255, 245, 200)),   # 祝祭の秘薬(経験値 2 倍。依頼者の指示 2026-12-02: 経験値の催しの代わり)
}
EFFECTS = {
    # 知恵(経験値): 開いた本と上向きの光
    'casino_wisdom': (["................", ".......yy.......", "......yYYy......", ".......yy.......", "................", "..ooooo..ooooo..",
                       ".obbbbbooBBBBBo.", ".obwwwwboBwwwwo.", ".obwwwwboBwwwwo.", ".obwwwwboBwwwwo.", ".obwwwwboBwwwwo.", ".obbbbbooBBBBBo.",
                       "..ooooooooooooo.", "................", "................", "................"],
                      {'o': O, 'b': (60, 90, 190), 'B': (90, 130, 230), 'w': (236, 236, 226), 'y': (240, 210, 100), 'Y': (255, 245, 190)}),
    # 幸運(落とし物): 四つ葉
    'casino_fortune': (["................", "....ooo..ooo....", "...ogggoogggo...", "..ogGGggggGGgo..", "..ogGGggggGGgo..", "...ogggGGgggo...",
                        "....ooggGggoo...", "...ogggGGgggo...", "..ogGGggggGGgo..", "..ogGGgoogGGgo..", "...ogggoogggo...", "....ooo.oboo....",
                        "........obo.....", ".......obo......", ".......oo.......", "................"],
                       {'o': O, 'g': (70, 170, 80), 'G': (130, 220, 130), 'b': (110, 80, 50)}),
    # 祝祭(経験値 2 倍): 開いた本と二つの星
    'casino_fest': (["................", "..y.........y...", ".yYy.......yYy..", "..y.........y...", "................", "..ooooo..ooooo..",
                     ".obbbbbooBBBBBo.", ".obwwwwboBwwwwo.", ".obwwwwboBwwwwo.", ".obwwwwboBwwwwo.", ".obwwwwboBwwwwo.", ".obbbbbooBBBBBo.",
                     "..ooooooooooooo.", "................", "................", "................"],
                    {'o': O, 'b': (190, 120, 30), 'B': (230, 165, 60), 'w': (250, 244, 226), 'y': (240, 210, 100), 'Y': (255, 245, 190)}),
}

# ---- 景品(依頼者の決めた値段 2026-11-21: 薬 100、珍しいスキルの本 2000、家具・飾り・消耗品 20〜1000。見た目の装備と騎獣は後の段)
#      (品, コイン, レベル, スキル)。どれを置くか・細かい値段は私の判断の初期値
import gen_mount  # noqa: E402

MOUNT_COINS = 3500
# 景品の見直し(依頼者 2026-12-07「難易度高すぎる」): 全部の景品のコインを 1/10、スキルの書とパッシブの書は最低 300 枚
PRIZE_SCALE = 0.1
SKILL_MIN_COINS = 300


# 経験値の薬は決め打ち(依頼者 2026-12-07「経験値系は 50 と 150」: 知恵の秘薬 50・祝祭の秘薬 150)
FIXED_COINS = {'mmmo:wisdom_tonic': 50, 'mmmo:fest_tonic': 150}


def prize_coins(item, coins):
    if item in FIXED_COINS:
        return FIXED_COINS[item]
    c = max(1, int(round(coins * PRIZE_SCALE)))
    return max(SKILL_MIN_COINS, c) if item in ('mmmo:skill_book', 'mmmo:passive_book') else c


# 釣具(依頼者の決定 2026-12-13: 店に無い釣具をカジノに。コインは決まった時の案 × 1.5、端数は切り上げ)。入っていない MOD の品は並ばない
FISHING_PRIZE_LEVEL = 45
DYES = ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink', 'gray', 'light_gray', 'cyan', 'purple', 'blue', 'brown', 'green', 'red', 'black']
FISHING_PRIZES = [('mmmo:coin_float', 750), ('handson_fishing:neptunium_reel', 600), ('tide:enchanted_golden_apple_bobber', 225),
                  ('tide:echo_bobber', 90), ('tide:nautilus_bobber', 90), ('handson_fishing:duck_float', 60), ('handson_fishing:puffer_float', 60),
                  ('tide:golden_apple_bobber', 45), ('tide:apple_bobber', 23)] + [('tide:%s_bobber' % c, 8) for c in DYES] \
    + [('mmmo:lord_bait_' + r, 30) for r in ('riefe', 'elda', 'calm', 'glacie', 'nocte')]   # 主の餌(依頼者の決定 2026-12-13。案 20 × 1.5)

PRIZES = [
    ('mmmo:wisdom_tonic', 100, 1, ''),
    ('mmmo:fortune_tonic', 100, 1, ''),
    ('mmmo:fest_tonic', 200, 1, ''),   # 祝祭の秘薬(依頼者の指示 2026-12-02: 経験値 2 倍を 10 分、200 コイン)
    ('mmmo:skill_book', 2000, 32, 'time_slow'),
    ('mmmo:skill_book', 2000, 34, 'aerial_slash'),
    ('mmmo:skill_book', 2000, 42, 'thunder_mark'),
    ('mmmo:skill_book', 2000, 44, 'charged_cannon'),
    ('mmmo:skill_book', 2000, 26, 'overdrive'),   # レアスキル(依頼者の指示 2026-11-23「カジノは既存のレアスキル」)
    ('mmmo:skill_book', 2000, 16, 'clairvoyance'),   # レアスキル(依頼者の指示 2026-11-23「カジノは既存のレアスキル」)
    ('mmmo:skill_book', 2000, 36, 'time_debt'),   # レアスキル(依頼者の指示 2026-11-23「カジノは既存のレアスキル」)
    ('mmmo:skill_book', 2000, 46, 'madness'),   # レアスキル(依頼者の指示 2026-11-23「カジノは既存のレアスキル」)
    ('mmmo:skill_book', 2000, 28, 'blaze_rush'),   # レアスキル(依頼者の指示 2026-11-23「カジノは既存のレアスキル」)
    ('mmmo:skill_book', 2000, 18, 'burst_orb'),   # レアスキル(依頼者の指示 2026-11-23「カジノは既存のレアスキル」)
    ('mmmo:skill_book', 2000, 38, 'oracle'),   # レアスキル(依頼者の指示 2026-11-23「カジノは既存のレアスキル」)
    ('mmmo:skill_book', 2000, 20, 'devour_shield'),   # レアスキル(依頼者の指示 2026-11-23「カジノは既存のレアスキル」)
    ('mmmo:skill_book', 2000, 32, 'hunter_volley'),   # 散らし射ち(依頼者の指示 2026-11-25「カジノにも置いて」。弓専用)
    # カジノの景品だけのレアスキル(依頼者の指示 2026-11-27「交換できるレアスキルの数増やして」。tools/gen_rare_skills.py・skill/CasinoSkills)
    ('mmmo:skill_book', 2000, 20, 'gamble_strike'),
    ('mmmo:skill_book', 2000, 22, 'chip_scatter'),
    ('mmmo:skill_book', 2000, 24, 'seven_roll'),
    ('mmmo:skill_book', 2000, 30, 'double_up'),
    ('mmmo:skill_book', 2000, 34, 'poker_face'),
    ('mmmo:skill_book', 2000, 40, 'fever_time'),
    ('mmmo:heal_tonic', 20, 20, ''),
    ('mmmo:mana_tonic', 20, 20, ''),
    ('mmmo:heal_tonic', 40, 40, ''),
    ('mmmo:mana_tonic', 40, 40, ''),
    ('mmmo:heal_tonic', 60, 60, ''),
    ('mmmo:mana_tonic', 60, 60, ''),
    ('mmmo:card_pack', 50, 30, ''),
    ('handcrafted:red_cushion', 30, 1, ''),
    ('handcrafted:golden_medium_pot', 200, 1, ''),
    ('handcrafted:fancy_painting', 300, 1, ''),
    ('handcrafted:dark_oak_couch', 400, 1, ''),
    ('handcrafted:cherry_fancy_bed', 600, 1, ''),
    ('mmmo:trophy_shelf', 1000, 1, ''),
    ('mmmo:wyvern_whistle', 10000, 40, ''),   # 飛竜の角笛(依頼者の選択 2026-11-22: 入手はレイドとカジノ。値段は私の判断)
]
COIN_PRICE = 100   # 1 枚のヴェル(私の案。仮)

# ---- 中間の景品(依頼者の指示 2026-11-27「中間くらいの枚数で交換できる物」→ 選択「パッシブの書」「生産素材」)。値段は私の判断
#      生産素材: ボスや精鋭の珍しい補助の素材(★2 = 300 枚・★3 = 600 枚。tools/gen_craft.py の ING_IDS)
#      パッシブの書: レアのパッシブ全部(露天商でしか出ない物。400 + 15 × レベル枚、50 枚単位)
def mid_prizes():
    import gen_craft
    out = []
    for name, (_, level, stars) in sorted(gen_craft.ING_IDS.items(), key=lambda kv: (kv[1][2], kv[1][1], kv[0])):
        if stars >= 2:
            out.append(('mmmo:' + name, 300 if stars == 2 else 600, level, ''))
    for f in sorted(glob.glob(os.path.join(RPG, 'passives', 'rare_*.json'))):
        with open(f, encoding='utf-8') as h:
            d = json.load(h)
        if d.get('tier') != 'rare':
            continue
        level = d.get('level', 1)
        out.append(('mmmo:passive_book', int(round((400 + 15 * level) / 50.0)) * 50, level, os.path.basename(f)[:-5]))
    return out


PRIZES += mid_prizes()

# ---- 見た目の書(見た目だけの装備。依頼者の決定 2026-11-26「1」= 見た目の書。並びと形は tools/gen_sample_gear.py)
#      値段は依頼者の幅(200〜3000)の中で私の判断: 外套 900・帽子 600
#      1 組の 8 つ(緋炎など)はカジノに置かず、ダンジョンの交換屋の見た目にした(依頼者の指示 2026-11-26 12:38)
import gen_sample_gear  # noqa: E402


def look_coins(look):
    name = look[len('sample_'):]
    if name in gen_sample_gear.PIECES:
        return 600 if gen_sample_gear.PIECES[name][0] == 'helm' else 900
    return 2400


# 闘技場の印の交換の見た目(月桂冠・獅子の毛皮。docs/notes/p4-sample-gear.md 2026-11-27)はカジノに置かない
NOT_CASINO = {'sample_hat_laurel', 'sample_cloak_lion'}
LOOK_BOOKS = [(look, look_coins(look)) for look in gen_sample_gear.NAMES if look[len('sample_'):] in gen_sample_gear.PIECES and look not in NOT_CASINO]
LOOK_BOOK_ICON = (["................", "...oooooooooo...", "..oyppppppppyo..", "..opPPPPPPPPpo..", "..opPppppppPpo..", "..opPpyyypPpwo..",
                   "..opPpyYypPpwo..", "..opPpyyypPpwo..", "..opPppppppPpo..", "..opPPPPPPPPpo..", "..oyppppppppyo..", "..owwwwwwwwwwo..",
                   "..owddddddddwo..", "...oooooooooo...", "................", "................"],
                  {'o': O, 'p': (110, 52, 140), 'P': (150, 84, 182), 'y': (232, 190, 80), 'Y': (255, 236, 160), 'w': (236, 230, 214), 'd': (190, 180, 160)})

TEXT = {
    'item.mmmo.look_book': '見た目の書',
    # 演出(依頼者の指示 2026-11-26「射幸心を煽るように」。client/casino/CasinoFx・client/ui/hud/CasinoWinHud)
    'mmmo.casino.fx.reach': 'リーチ!',
    'mmmo.casino.fx.reach_strong': 'スーパーリーチ!!',
    # 机の遊びの実況(2026-11-27「競馬なら逆転まくり」。client/casino/TableRender)
    'mmmo.casino.race.call.lead': '%s 番 %s 先頭!',
    'mmmo.casino.race.call.reverse': '大逆転!! %s 番 %s',
    'mmmo.casino.race.call.stretch': '最後の直線!',
    'mmmo.casino.race.call.goal': 'ゴール!',
    'mmmo.casino.arena.call.reverse': '逆転!!',
    'mmmo.casino.arena.call.pinch': 'ピンチ!',
    'mmmo.casino.arena.call.ko': '決着!',
    'mmmo.casino.blackjack.call.natural': 'ブラックジャック!!',
    'mmmo.casino.blackjack.call.dealer_natural': '配り手のブラックジャック…',
    'mmmo.casino.poker.call.hand': '%s!!',
    # スロットの演出の脚本(2026-11-27。casino/SlotShow・client/fx/SlotReels・client/ui/hud/SlotFxHud)
    'mmmo.casino.fx.reach_king': '王のリーチ!!!',
    'mmmo.casino.fx.notice.3': 'チャンス!',
    'mmmo.casino.fx.notice.4': '激アツ!!',
    'mmmo.casino.fx.notice.5': 'プレミア!!!',
    'mmmo.casino.fx.cutin.1': 'いけるか…',
    'mmmo.casino.fx.cutin.2': '来い!',
    'mmmo.casino.fx.cutin.3': '勝負!!',
    'mmmo.casino.fx.cutin.4': '決めろ!!',
    'mmmo.casino.fx.cutin.5': '揃え!!!',
    'mmmo.casino.fx.big': '大当たり!',
    'mmmo.casino.fx.jackpot': '超大当たり!!',
    'mmmo.casino.fx.coins': '+%s 枚',
    'mmmo.casino.fx.balls': '+%s 玉',
    'item.mmmo.look_book.named': '見た目の書: %s',
    'item.mmmo.look_book.desc': '使うと、身に着けた防具と',
    'item.mmmo.look_book.desc2': 'もう片方の手の武器の見た目が替わる(性能はそのまま)',
    'item.mmmo.look_book.desc3': 'しゃがんで使うと元に戻す。何度でも使える',
    'mmmo.look_book.parts': '着せられる所: %s',
    'mmmo.look_book.parts.all': '防具 4 つと武器',
    'mmmo.look_book.parts.over': '鎧の上から羽織る',
    'mmmo.look_book.dressed': '見た目を替えた(%s 品)',
    'mmmo.look_book.cleared': '見た目を元に戻した(%s 品)',
    'mmmo.look_book.none': '着せられる装備を身に着けていない',
    'mmmo.look_book.none_clear': '元に戻す見た目が無い',
    'mmmo.look_book.unknown': 'この書の見た目が分からない',
    'gear.mmmo.skin': '見た目: %s',
    'mmmo.casino.tab.look': '見た目',
    'mmmo.casino.hint.look': '押すとその見た目の書と交換',
    'block.mmmo.slot_machine': 'スロット台',
    'item.mmmo.wisdom_tonic': '知恵の秘薬',
    'item.mmmo.wisdom_tonic.desc': '倒した敵の経験値が %s%%',
    'item.mmmo.fortune_tonic': '幸運の秘薬',
    'item.mmmo.fortune_tonic.desc': '倒した敵が装備を落とす確率が %s%%',
    'item.mmmo.fest_tonic': '祝祭の秘薬',
    'item.mmmo.fest_tonic.desc': 'ワールドの全員の、倒した敵の経験値が %s%%',
    'mmmo.fest.start': '%s が祝祭の秘薬を飲んだ ― %s 分の間、ワールドの全員の倒した敵の経験値が %s%%',
    'mmmo.fest.end': '祝祭の秘薬の効き目が切れた',
    'mmmo.casino.tonic.time': 'カジノ限定。飲んでから %s 分の間',
    'effect.mmmo.casino_wisdom': '知恵の秘薬',
    'effect.mmmo.casino_fortune': '幸運の秘薬',
    'effect.mmmo.casino_fest': '祝祭の秘薬',
    'mmmo.casino.title': 'カジノ',
    'mmmo.casino.tab.exchange': '両替',
    'mmmo.casino.tab.mount': '騎獣',
    'mmmo.casino.hint.mount': '押すとその毛色の笛と交換',
    'mmmo.casino.tab.prize': '景品',
    'mmmo.casino.coins': 'コイン %s 枚',
    'mmmo.casino.rate': 'コイン 1 枚 = %s ヴェル(ヴェルには戻せない)',
    'mmmo.casino.buy': 'コイン %s 枚を買う',
    'mmmo.casino.buy_cost': '%s ヴェル',
    'mmmo.casino.prize_cost': '%s 枚',
    'mmmo.casino.hint.exchange': 'コインは遊びと景品に使う',
    'mmmo.casino.hint.prize': '押すとコインと交換',
    'mmmo.casino.no_vel': 'ヴェルが足りない',
    'mmmo.casino.no_coins': 'コインが足りない',
    'block.mmmo.slot_lever': 'スロットのレバー',
    'mmmo.casino.slot.title': 'スロット',
    'mmmo.casino.slot.bet': '賭け %s 枚',
    'mmmo.casino.slot.win': '当たり! +%s 枚',
    'mmmo.casino.slot.lose': 'はずれ',
    'mmmo.casino.slot.status': '賭け %s 枚 ・ コイン %s 枚',
    'mmmo.casino.slot.user': '%s ・ 賭け %s 枚',
    'mmmo.casino.slot.hint.bet': '台を右クリック: 賭けを変える',
    'mmmo.casino.slot.hint.spin': 'レバーを右クリック: 回す',
    'mmmo.casino.slot.pay3': '3 つ揃い',
    'mmmo.casino.slot.pay2': '左の 2 つ',
    'mmmo.casino.slot.jackpot': '%s がスロットで大当たり! コイン %s 枚',
    'mmmo.casino.slot.busy': 'この台は使われている',
    'mmmo.map.role.casino': 'カジノ',
    # 遊びの机(② 2026-11-21)
    'block.mmmo.casino_table': '遊戯の机',
    'mmmo.casino.roulette.title': 'ルーレット',
    'mmmo.casino.blackjack.title': 'ブラックジャック',
    'mmmo.casino.poker.title': 'ポーカー',
    'mmmo.casino.table.chip': 'チップ %s',
    'mmmo.casino.table.status': 'チップ %s 枚 ・ コイン %s 枚',
    'mmmo.casino.table.clear': '取り消し',
    'mmmo.casino.table.bet_here': '賭ける',
    'mmmo.casino.table.betting': '受付中 あと %s 秒',
    'mmmo.casino.table.wait': '次の回を待とう',
    'mmmo.casino.table.limit': '1 つの枠に %s 枚、1 回に合わせて %s 枚まで',
    'mmmo.casino.table.taken': 'この席は使われている',
    'mmmo.casino.table.bet_max': '1 席の賭けは %s 枚まで',
    'mmmo.casino.table.won': '当たり! +%s 枚(コイン %s 枚)',
    'mmmo.casino.table.lost': 'はずれ(コイン %s 枚)',
    'mmmo.casino.table.push': '引き分け',
    'mmmo.casino.table.lose': '負け',
    'mmmo.casino.table.dealer': '配り手',
    'mmmo.casino.roulette.zone.37': '1-18',
    'mmmo.casino.roulette.zone.38': '偶数',
    'mmmo.casino.roulette.zone.39': '赤',
    'mmmo.casino.roulette.zone.40': '黒',
    'mmmo.casino.roulette.zone.41': '奇数',
    'mmmo.casino.roulette.zone.42': '19-36',
    'mmmo.casino.roulette.zone.44': '取り消し',
    'mmmo.casino.roulette.green': '緑',
    'mmmo.casino.roulette.spinning': '回っています…',
    'mmmo.casino.roulette.result': '%s %s',
    'mmmo.casino.blackjack.act.1': '引く',
    'mmmo.casino.blackjack.act.2': '止める',
    'mmmo.casino.blackjack.act.3': '倍',
    'mmmo.casino.blackjack.total': '%s: %s',
    'mmmo.casino.blackjack.bust': 'バスト',
    'mmmo.casino.blackjack.natural': 'ブラックジャック',
    'mmmo.casino.blackjack.turn': '%s の番 あと %s 秒',
    'mmmo.casino.poker.act.1': '決定',
    'mmmo.casino.poker.choose': '捨てる札を選ぶ あと %s 秒',
    'mmmo.casino.poker.hand.0': '役なし',
    'mmmo.casino.poker.hand.1': 'ワンペア',
    'mmmo.casino.poker.hand.2': 'ツーペア',
    'mmmo.casino.poker.hand.3': 'スリーカード',
    'mmmo.casino.poker.hand.4': 'ストレート',
    'mmmo.casino.poker.hand.5': 'フラッシュ',
    'mmmo.casino.poker.hand.6': 'フルハウス',
    'mmmo.casino.poker.hand.7': 'フォーカード',
    'mmmo.casino.poker.hand.8': 'ストレートフラッシュ',
    # 魔物レース・魔物の闘技(③ 2026-11-21)
    'mmmo.casino.race.title': '魔物レース',
    'mmmo.casino.arena.title': '魔物の闘技',
    'mmmo.casino.pool.open': '賭けを受付中',
    'mmmo.casino.pool.winner': '%s の勝ち!',
    'mmmo.casino.race.running': 'レース中',
    'mmmo.casino.arena.running': '勝負中',
    'mmmo.casino.race.odds': '調子 %s 配当 %s%%',
    'mmmo.casino.arena.odds': '強さ %s 配当 %s%%',
    'mmmo.casino.arena.hp': 'HP %s',
    'mmmo.casino.hud.pool.bet': '右クリック: %s に賭ける(当たれば %s%%)',
    'mmmo.casino.hud.race.rule': '1 着になる魔物に賭ける。最初の賭けから 7 秒で走る\n調子が良いほど勝ちやすく、倍率は低い',
    'mmmo.casino.hud.arena.rule': '勝つ魔物に賭ける。最初の賭けから 7 秒で始まる\n強いほど勝ちやすく、倍率は低い',
    # 宝箱とミミック(依頼者の選択 2026-11-27)
    'mmmo.casino.mimic.title': '宝箱とミミック',
    'mmmo.casino.mimic.count': 'ミミック %s 匹',
    'mmmo.casino.mimic.cash': '降りる',
    'mmmo.casino.mimic.cash_for': '降りる %s 枚',
    'mmmo.casino.mimic.idle': '宝箱を押して開ける ・ ミミック %s 匹',
    'mmmo.casino.mimic.playing': '%s ・ 今 %s → 次 %s',
    'mmmo.casino.mimic.bet': '賭け %s 枚 ・ ミミック %s 匹',
    'mmmo.casino.mimic.result_win': '%s +%s 枚',
    'mmmo.casino.mimic.result_lost': '%s はミミックに噛まれた',
    'mmmo.casino.mimic.busy': 'ほかの人が遊んでいる',
    'mmmo.casino.mimic.locked': 'ミミックの数は始める前に選ぶ',
    'mmmo.casino.mimic.bitten': 'ミミックだ! 賭けを失った(コイン %s 枚)',
    'mmmo.casino.mimic.call.shake1': 'ガタッ…',
    'mmmo.casino.mimic.call.shake2': 'ガタガタッ!!',
    'mmmo.casino.mimic.call.glow': '金の光が漏れている…!',
    'mmmo.casino.mimic.call.safe': '宝箱! %s',
    'mmmo.casino.mimic.call.bitten': 'ミミックだ!!',
    'mmmo.casino.mimic.call.clear': '全部開けた!!',
    'mmmo.casino.hud.mimic.rule': '宝箱を 1 つずつ開ける。開けるほど倍率が上がる\nいつでも降りられる。ミミックを開けたら賭けを失う\n強く揺れる箱は危ない。金の光は宝箱',
    'mmmo.casino.hud.mimic.chest': '右クリック: この箱を開ける(始めはチップを賭ける)',
    'mmmo.casino.hud.mimic.count': '右クリック: ミミックの数(1〜3 匹。多いほど高倍率)',
    'mmmo.casino.hud.mimic.cash': '右クリック: 降りて今の倍率で受け取る',
    # パチンコ(④ 2026-11-21)
    # ピンボール(依頼者の指示 2026-11-26「パチンコはピンボールに変えて」。キーの名前はパチンコのまま)
    'block.mmmo.pachinko_machine': 'ピンボール台',
    'mmmo.casino.pachinko.title': 'ピンボール',
    'mmmo.casino.pachinko.status': 'コイン %s 枚',
    'mmmo.casino.pachinko.hint.start': '盤面を右クリック: 始める(コイン %s 枚で玉 %s つ)',
    'mmmo.casino.pachinko.hint.flip': '左右クリック: フリッパー ・ スペース: 台を揺らす',
    'mmmo.casino.pachinko.hint.launch': '発射: 右クリックを長押しして離す(長いほど強い)',
    'mmmo.casino.pachinko.pay': '%s 点ごとにコイン 1 枚(1 回 最大 %s 枚)',
    'mmmo.casino.pachinko.points': '魔物を倒す %s ・ 光った穴 %s',
    'mmmo.casino.pachinko.playing': '%s 点 ・ 倍率 ×%s ・ 玉 %s/%s',
    'mmmo.casino.pachinko.watch': '%s ・ %s 点',
    'mmmo.casino.pachinko.jackpot': 'ジャックポット!',
    'mmmo.casino.pachinko.result': '%s 点 → コイン %s 枚(コイン %s 枚)',
    'mmmo.casino.pachinko.result_short': '%s 点 → %s 枚',
    # 作り込み(依頼者の指示 2026-11-26「もっと凝って操作気持ちよくして」)
    'mmmo.casino.pachinko.msg.monster': '魔物を倒した!',
    'mmmo.casino.pachinko.msg.boss': 'ボス出現!穴を狙え',
    'mmmo.casino.pachinko.msg.mult': '倍率 ×%s!',
    'mmmo.casino.pachinko.msg.lanes': 'キックバック点灯!',
    'mmmo.casino.pachinko.msg.multiball': 'マルチボール!',
    'mmmo.casino.pachinko.msg.save': 'ボールセーブ!',
    'mmmo.casino.pachinko.msg.kickback': 'キックバック!',
    'mmmo.casino.pachinko.msg.warn': '揺らしすぎ!',
    'mmmo.casino.pachinko.msg.tilt': 'TILT',
    'mmmo.casino.pachinko.status.monsters': '魔物 %s/%s',
    'mmmo.casino.pachinko.status.boss': '穴が光っている',
    'mmmo.casino.pachinko.status.multiball': 'マルチボール',
    'mmmo.casino.pachinko.status.save': 'セーブ %s 秒',
    'mmmo.casino.pachinko.status.kickback': 'キックバック',
    'mmmo.casino.pachinko.super': '%s がピンボールで %s 点!コイン %s 枚',
    'mmmo.casino.hud.chip': '右クリック: チップを切り替える(1・5・10・50 枚)',
    'mmmo.casino.hud.clear': '右クリック: この回の自分の賭けを取り消す',
    'mmmo.casino.hud.bet': '右クリック: この席にチップを賭ける(1 席 %s 枚まで)',
    'mmmo.casino.hud.roulette.rule': '枠を右クリックで賭ける。最初の賭けから 7 秒で回る',
    'mmmo.casino.hud.roulette.number': '右クリック: 数字 %s に賭ける(当たれば 3600%%)',
    'mmmo.casino.hud.roulette.outside': '右クリック: %s に賭ける(当たれば 200%%。0 は半分戻る)',
    'mmmo.casino.hud.blackjack.rule': '21 に近い方が勝ち。配り手は 17 以上で止まる\n勝ち 200%、最初の 2 枚で 21 は 250%',
    'mmmo.casino.hud.blackjack.1': '右クリック: もう 1 枚引く(21 を超えると負け)',
    'mmmo.casino.hud.blackjack.2': '右クリック: 今の数で止める',
    'mmmo.casino.hud.blackjack.3': '右クリック: 賭けを倍にして 1 枚だけ引く\n最初の 2 枚の時だけ',
    'mmmo.casino.hud.poker.rule': '配り手より上の役で勝ち\n同じ役で札が強ければ賭けが戻る',
    'mmmo.casino.hud.poker.1': '右クリック: 印を付けた札を替えて勝負',
    'mmmo.casino.hud.poker.card': '右クリック: 捨てる札に印を付ける(もう一度で戻す)',
}


def main():
    os.makedirs(PREVIEW, exist_ok=True)
    os.makedirs(os.path.join(ASSETS, 'textures/gui/casino'), exist_ok=True)
    syms = []
    for mob, yaw, pitch in SYMBOLS:
        im = symbol(mob, yaw, pitch)
        im.save(os.path.join(ASSETS, 'textures/gui/casino/symbol_%s.png' % mob))
        syms.append(im)
    icons = []
    for im in syms:   # 台の画面に描く小さな印の色 = 絵柄の平均の色
        a = np.asarray(im).astype(float)
        m = a[..., 3] > 0
        icons.append(tuple(int(v) for v in a[m][:, :3].mean(axis=0)))
    atlas = block_model('slot_machine', PARTS, icons)
    lever = block_model('slot_lever', LEVER_PARTS, icons, pulled=(LEVER_PIVOT, LEVER_PULL))
    block_model('casino_table', TABLE_PARTS, icons, facing=False)
    for k, parts in enumerate(PACHINKO_PARTS):
        block_model('pachinko_machine_%d' % k, parts, icons, state=False)
    write(os.path.join(ASSETS, 'blockstates/pachinko_machine.json'), {'variants': {
        'facing=%s,part=%d' % (f, k): dict({'model': 'mmmo:block/pachinko_machine_%d' % k}, **({'y': r} if r else {}))
        for f, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270)) for k in range(4)}})
    wheel = wheel_image()
    wheel.save(os.path.join(ASSETS, 'textures/gui/casino/wheel.png'))
    chip_image().save(os.path.join(ASSETS, 'textures/gui/casino/chip.png'))
    Image.new('RGBA', (4, 4), (255, 255, 255, 255)).save(os.path.join(ASSETS, 'textures/gui/casino/white.png'))
    pixel_icon.save(os.path.join(ASSETS, 'textures/gui/casino/coin.png'), *COIN)
    for name, (rows, pal) in TONICS.items():
        pixel_icon.save(os.path.join(ASSETS, 'textures/item', name + '.png'), rows, pal)
        write(os.path.join(ASSETS, 'models/item', name + '.json'), {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mmmo:item/' + name}})
    os.makedirs(os.path.join(ASSETS, 'textures/mob_effect'), exist_ok=True)
    for name, (rows, pal) in EFFECTS.items():
        pixel_icon.save(os.path.join(ASSETS, 'textures/mob_effect', name + '.png'), rows, pal)
    write(os.path.join(RPG, 'casino/milfen.json'), dict(coin_price=COIN_PRICE, prizes=[
        dict(goods=dict({'item': item, 'level': level}, **({'skill': skill} if skill else {})), coins=prize_coins(item, coins)) for item, coins, level, skill in PRIZES]
        # 珍しい毛色の騎獣の笛(依頼者の決定 2026-11-21: 合成で低い割合で出ていた毛色を流用し、一覧から選べる。1 色 MOUNT_COINS 枚。毛色は tools/gen_mount.py の SPECIAL)
        + [dict(goods={'item': 'mmmo:mount_whistle', 'level': 1, 'target': coat}, coins=prize_coins('mmmo:mount_whistle', MOUNT_COINS)) for coat, _ in gen_mount.SPECIAL.values()]
        + [dict(goods={'item': 'mmmo:look_book', 'level': 1, 'target': look}, coins=prize_coins('mmmo:look_book', c)) for look, c in LOOK_BOOKS]
        + [dict(goods={'item': item, 'level': FISHING_PRIZE_LEVEL}, coins=c) for item, c in FISHING_PRIZES]))
    pixel_icon.save(os.path.join(ASSETS, 'textures/item/look_book.png'), *LOOK_BOOK_ICON)
    import item_art4   # 薬と見た目の書は第 4 版で描き直す(16×16 に戻さない。2026-11-26)
    item_art4.redraw(list(TONICS) + ['look_book'])
    write(os.path.join(ASSETS, 'models/item/look_book.json'), {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mmmo:item/look_book'}})
    # 「使う」をスキル発動より優先するブロック(武器を持って右クリックしても、スキルでなく台・レバー・机が動く。client/input/CombatInput)
    tag_path = os.path.join(RPG, '..', 'tags/block/use_before_heavy.json')
    with open(tag_path, encoding='utf-8') as f:
        tag = json.load(f)
    for b in ('slot_machine', 'slot_lever', 'casino_table', 'pachinko_machine'):
        if 'mmmo:' + b not in tag['values']:
            tag['values'].append('mmmo:' + b)
    with open(tag_path, 'w', encoding='utf-8') as f:
        json.dump(tag, f, ensure_ascii=False, indent=2)
        f.write('\n')
    with open(LANG, encoding='utf-8') as f:
        lang = json.load(f)
    lang.update(TEXT)
    for k in ('mmmo.casino.slot.spin', 'mmmo.casino.slot.won', 'mmmo.casino.slot.lost'):   # 使わなくなった文
        lang.pop(k, None)
    write(LANG, lang)
    # 確認の絵
    sheet = Image.new('RGBA', (6 * 100 + 80, 100 + 264), (40, 42, 48, 255))
    for i, im in enumerate(syms):
        sheet.alpha_composite(im.resize((96, 96), Image.NEAREST), (i * 100 + 6, 4))
    sheet.alpha_composite(atlas.resize((256, 256), Image.NEAREST), (6, 104))
    sheet.alpha_composite(lever.resize((128, 128), Image.NEAREST), (270, 190))
    x = 270
    for path in ['textures/gui/casino/coin.png'] + ['textures/item/%s.png' % n for n in TONICS] + ['textures/mob_effect/%s.png' % n for n in EFFECTS]:
        sheet.alpha_composite(Image.open(os.path.join(ASSETS, path)).convert('RGBA').resize((64, 64), Image.NEAREST), (x, 110))
        x += 68
    sheet.alpha_composite(wheel.resize((256, 256), Image.NEAREST), (410, 104))
    sheet.save(os.path.join(PREVIEW, 'casino_assets.png'))
    print('casino: %d symbols, %d prizes' % (len(syms), len(PRIZES)))


if __name__ == '__main__':
    main()
