#!/usr/bin/env python3
"""スキルボードの画面(星図。依頼者の選び 2026-12-23「A で」)の素材を書く。開発用の道具で jar に入れない。

1. 部品の絵 assets/mmmo/textures/gui/board/parts.png: 128×128 の升に白で描く(色は描く時に掛ける)。升の番号は parts.json に書く。
   - 光・線・枠(滑らか)。枠の形と大きさは星図の初めの版(依頼者 2026-12-24「外枠の形とサイズはさっきの方がよかった」。ドット絵の硬貨・六角の枠はやめた)。
   - 紋章(ドット絵):  tools/board_glyphs.txt(1 枚ずつ手で点を打った 13×13 までの格子)。スキルの印と同じ作り方
     (依頼者 2026-12-23「アイコンが AI 画像ぽいから変えて」→ スキルボードの印。四つ角のキラキラ星・計算で引いた星や太陽や羅針盤をやめた)。
2. 星雲 nebula.png(盤と一緒に動く。区画の職の色)と、星の散らばり stars.png(並べて敷ける)。どちらも黒地で、光として足す。
3. 題の字 assets/mmmo/font/board_title.ttf・.json: Noto Serif CJK JP Black(SIL Open Font License 1.1)から、
   マス・スキル・職・ステータスの名前に使う字だけを抜き出し、TrueType の曲線へ直す
   (マイクラは CFF の字を読めない)。無い字はバニラの字へ落ちる。名前を足したら書き直す。

使い方: python3 tools/gen_board_ui.py(要る物: cairocffi・numpy・opencv・fonttools と、Noto Serif CJK の字)
"""
import json
import math
import os
import random

import cairocffi as cairo
import cv2
import numpy as np

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
OUT = os.path.join(ASSETS, 'textures/gui/board')
FONT_DIR = os.path.join(ASSETS, 'font')
FONT_SRC, FONT_INDEX = '/usr/share/fonts/opentype/noto/NotoSerifCJK-Black.ttc', 0
CELL, COLS = 128, 8
GLYPHS = os.path.join(ROOT, 'tools/board_glyphs.txt')
BOARD = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg/skill_board/board.json')
# 紋章のドット絵の 1 点の大きさ(升の画素)
DOT = 6
# 升の中の絵の半径(升の半分 = 64。まわりを空けて、縮めた時に隣の升がにじまないようにする)
R = 48
CLASS = [0x8FB0E0, 0xE07A5A, 0x9CCB6A, 0xB48AE6, 0x6CC8F0, 0xE07AB8]   # 上から時計回り(BoardView.sector と同じ)


def ring(c, r, w, a=1.0):
    c.set_source_rgba(1, 1, 1, a)
    c.set_line_width(w)
    c.new_sub_path()
    c.arc(0, 0, r, 0, 2 * math.pi)
    c.stroke()


def disc(c, r):
    c.set_source_rgba(1, 1, 1, 1)
    c.new_sub_path()
    c.arc(0, 0, r, 0, 2 * math.pi)
    c.fill()


def select(c):            # 選んだマスの印: 4 つの弧
    c.set_source_rgba(1, 1, 1, 1)
    c.set_line_width(3.4)
    c.set_line_cap(cairo.LINE_CAP_BUTT)
    for k in range(4):
        a = k * math.pi / 2 + 0.37
        c.new_sub_path()
        c.arc(0, 0, R, a, a + 0.83)
        c.stroke()


def passive_frame(c):     # パッシブの枠: 輪と 8 つの目盛り
    ring(c, R * 0.80, 6)
    c.set_line_width(4)
    for k in range(8):
        a = 2 * math.pi * k / 8
        c.move_to(R * 0.86 * math.cos(a), R * 0.86 * math.sin(a))
        c.line_to(R * math.cos(a), R * math.sin(a))
    c.stroke()


def sun(c, r, ri):        # ゲームチェンジャーの形: 角が 8 つ
    for k in range(16):
        a, rr = -math.pi / 2 + math.pi * k / 8, r if k % 2 == 0 else ri
        (c.move_to if k == 0 else c.line_to)(rr * math.cos(a), rr * math.sin(a))
    c.close_path()


def key_body(c):
    c.set_source_rgba(1, 1, 1, 1)
    sun(c, R, R * 0.66)
    c.fill()


def key_line(c):
    c.set_source_rgba(1, 1, 1, 1)
    c.set_line_width(3.2)
    sun(c, R - 2, R * 0.64)
    c.stroke()


def start_frame(c):       # 出発点の枠: 二重の輪
    ring(c, R * 0.80, 5.5)
    ring(c, R * 0.98, 2.4, 0.8)


SMOOTH = {'ring': lambda c: ring(c, R, 3.4), 'disc': lambda c: disc(c, R), 'select': select, 'passive': passive_frame,
          'key_body': key_body, 'key_line': key_line, 'start': start_frame, 'unique': lambda c: ring(c, R - 2, 7)}


def glyphs():
    """board_glyphs.txt → [(名前, 種類, 使う物, 点)]。"""
    out = []
    for ln in open(GLYPHS, encoding='utf-8'):
        ln = ln.rstrip('\n')
        if not ln or ln[0] == ';':
            continue
        if ln[0] == '=':
            w = ln.split()
            out.append((w[1], w[2], w[3:], []))
        else:
            out[-1][3].append(ln)
    for name, kind, use, rows in out:
        most = 9 if kind == 'stat' else 13
        assert 0 < len(rows) <= most and all(len(r) == len(rows[0]) <= most for r in rows), f'{name}: {most}×{most} までの四角にする'
    return out


def parts():
    ax = np.arange(CELL) - CELL / 2 + 0.5
    xx, yy = np.meshgrid(ax, ax)
    d, prof = np.hypot(xx, yy) / 62, np.abs(yy) / 48
    cells = {
        'glow': (np.exp(-(d * 2.1) ** 2) - math.exp(-2.1 ** 2)) * np.clip((1 - d) * 6, 0, 1),        # 光の玉
        'line': np.clip((1 - prof) * 5, 0, 1),                                                       # 線の芯(縁だけ柔らかい)
        'line_glow': np.clip(np.exp(-(prof * 2.0) ** 2) - math.exp(-4), 0, 1),                       # 線の光
        'wave': (np.exp(-((d - 0.74) / 0.05) ** 2) + 0.12 * np.exp(-((d - 0.64) / 0.08) ** 2)) * np.clip((1 - d) * 8, 0, 1),   # 広がる輪
        'plain': np.ones((CELL, CELL)),
    }
    for name, draw in SMOOTH.items():
        surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, CELL, CELL)
        c = cairo.Context(surf)
        c.translate(CELL / 2, CELL / 2)
        draw(c)
        surf.flush()
        cells[name] = np.frombuffer(surf.get_data(), np.uint8).reshape(CELL, CELL, 4)[:, :, 3].astype(np.float32) / 255

    def dots(a, k):
        big = np.kron(a.astype(np.float32), np.ones((k, k), np.float32))
        y, x = (CELL - big.shape[0]) // 2, (CELL - big.shape[1]) // 2
        out = np.zeros((CELL, CELL), np.float32)
        out[y:y + big.shape[0], x:x + big.shape[1]] = big
        return out
    passives = {}
    for name, kind, use, rows in glyphs():
        cells['g_' + name] = dots(np.array([[ch == '#' for ch in r] for r in rows]), DOT)
        for u in use:
            assert 'normal_' + u not in passives, 'パッシブ ' + u + ' が 2 度出る'
            passives['normal_' + u] = 'g_' + name
    nodes = json.load(open(BOARD, encoding='utf-8'))['nodes']
    for n in nodes:   # 盤のマス全部に紋章があるか
        ok = n['value'] in passives if n['kind'] == 'passive' else 'g_' + n['value'] in cells if n['kind'] in ('keystone', 'stat', 'start') else True
        assert ok, f"紋章が無い: {n['kind']} {n['value']}(tools/board_glyphs.txt に足す)"
    rows = -(-len(cells) // COLS)
    rgba = np.full((CELL * rows, CELL * COLS, 4), 255, np.uint8)
    rgba[:, :, 3] = 0
    index = {}
    for k, (name, a) in enumerate(cells.items()):
        x, y = k % COLS * CELL, k // COLS * CELL
        rgba[y:y + CELL, x:x + CELL, 3] = np.round(np.clip(a, 0, 1) * 255)
        index[name] = k
    cv2.imwrite(os.path.join(OUT, 'parts.png'), rgba)
    with open(os.path.join(OUT, 'parts.json'), 'w', encoding='utf-8') as f:
        json.dump({'rows': rows, 'cells': index, 'passives': passives}, f, indent=1)
        f.write('\n')
    print(f'parts.png: {len(cells)} 升({rows} 段)')


def noise(seed, n, scale):
    rng = np.random.default_rng(seed)
    out, amp = np.zeros((n, n), np.float32), 1.0
    for k in range(5):
        s = max(2, int(scale / 2 ** k))
        g = rng.random((n // s + 3, n // s + 3)).astype(np.float32)
        out += amp * cv2.resize(g, (n, n), interpolation=cv2.INTER_CUBIC)
        amp *= 0.5
    out -= out.min()
    return out / out.max()


def nebula():
    n = 512
    ax = (np.arange(n) - n / 2 + 0.5) / (n / 2)
    xx, yy = np.meshgrid(ax, ax)
    ang, d = np.degrees(np.arctan2(yy, xx)), np.hypot(xx, yy)
    sec = ((ang + 90) / 60) % 6
    cloud, dark = noise(8, n, 110) ** 2.1, noise(3, n, 170)
    im = np.zeros((n, n, 3), np.float32) + np.array([12, 16, 34], np.float32) * (0.35 + 0.65 * dark[..., None])
    for i, h in enumerate(CLASS):
        w = np.clip(1 - np.abs((sec - i + 3) % 6 - 3) * 1.1, 0, 1) ** 1.4 * np.exp(-((d - 0.42) / 0.36) ** 2) * cloud
        im += w[..., None] * np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], np.float32) * 0.62
    fade = np.clip((1 - d) / 0.35, 0, 1)                                    # 端は消えて、下の夜空へ溶ける
    rng = np.random.default_rng(1)
    im += rng.random((n, n, 1)) * 1.6 - 0.8                                 # 帯状の段を散らす
    out = np.clip(im[:, :, ::-1] * (fade * fade * (3 - 2 * fade))[..., None], 0, 255)
    cv2.imwrite(os.path.join(OUT, 'nebula.png'), np.round(out).astype(np.uint8))


def stars():
    n, up = 512, 2
    im = np.zeros((n * up, n * up), np.float32)
    rng = random.Random(2)
    for _ in range(330):
        x, y, a = rng.random() * n * up, rng.random() * n * up, rng.random() ** 3
        r = 0.8 + 1.5 * a
        for dx in range(-5, 6):
            for dy in range(-5, 6):
                v = max(0.0, 1 - math.hypot(dx, dy) / (r * 1.6)) * (0.25 + 0.75 * a)
                px, py = int(x + dx) % (n * up), int(y + dy) % (n * up)
                im[py, px] = max(im[py, px], v)
    im = cv2.resize(im, (n, n), interpolation=cv2.INTER_AREA)
    cv2.imwrite(os.path.join(OUT, 'stars.png'), cv2.merge([np.round(np.clip(im * 1.3, 0, 1) * 255).astype(np.uint8)] * 3))


def to_truetype(f):
    """CFF(3 次曲線)の字を glyf(2 次曲線)へ直す。"""
    from fontTools.pens.cu2quPen import Cu2QuPen
    from fontTools.pens.ttGlyphPen import TTGlyphPen
    from fontTools.ttLib import newTable
    glyphs, order, out = f.getGlyphSet(), f.getGlyphOrder(), {}
    for name in order:
        pen = TTGlyphPen(glyphs)
        glyphs[name].draw(Cu2QuPen(pen, 0.6, reverse_direction=True))
        out[name] = pen.glyph()
    f['loca'] = newTable('loca')
    f['glyf'] = glyf = newTable('glyf')
    glyf.glyphOrder, glyf.glyphs = order, out
    glyf.compile(f)
    for name, (adv, _) in f['hmtx'].metrics.items():
        g = out[name]
        f['hmtx'].metrics[name] = (adv, g.xMin if g.numberOfContours else 0)
    m = f['maxp']
    m.tableVersion = 0x00010000
    for k, v in dict(maxZones=1, maxTwilightPoints=0, maxStorage=0, maxFunctionDefs=0, maxInstructionDefs=0, maxStackElements=0,
                     maxSizeOfInstructions=0, maxComponentElements=0, maxPoints=0, maxContours=0, maxCompositePoints=0,
                     maxCompositeContours=0, maxComponentDepth=0).items():
        setattr(m, k, v)
    m.compile(f)
    f['post'].formatType = 3.0
    for t in ('CFF ', 'VORG'):
        if t in f:
            del f[t]
    f.sfntVersion = '\000\001\000\000'


def title_font():
    from fontTools import subset
    from fontTools.ttLib import TTCollection
    lang = json.load(open(os.path.join(ASSETS, 'lang/ja_jp.json'), encoding='utf-8'))
    keys = ('passive.mmmo.', 'skill.mmmo.', 'class.mmmo.', 'stat.mmmo.', 'board.mmmo.')
    text = ''.join(v for k, v in lang.items() if k.startswith(keys) and not k.endswith('.desc'))
    chars = sorted(set(ch for ch in text if not ch.isspace()) | set(map(chr, range(0x20, 0x7F))))
    f = TTCollection(FONT_SRC).fonts[FONT_INDEX]
    opts = subset.Options()
    opts.layout_features = []
    opts.notdef_outline = True
    opts.name_IDs = [0, 1, 2, 4, 6, 13, 14]
    sub = subset.Subsetter(opts)
    sub.populate(unicodes=[ord(ch) for ch in chars])
    sub.subset(f)
    to_truetype(f)
    path = os.path.join(FONT_DIR, 'board_title.ttf')
    f.save(path)
    have = f.getBestCmap()
    json.dump({'providers': [{'type': 'ttf', 'file': 'mmmo:board_title.ttf', 'size': 13.0, 'oversample': 4.0, 'shift': [0, 0.5]},
                             {'type': 'reference', 'id': 'minecraft:default'}]}, open(os.path.join(FONT_DIR, 'board_title.json'), 'w'), indent=2)
    print(f'board_title.ttf: {len(chars)} 字、{os.path.getsize(path) // 1024} KB。無い字: {"".join(c for c in chars if ord(c) not in have)}')


def main():
    os.makedirs(OUT, exist_ok=True)
    parts()
    nebula()
    stars()
    for name in ('nebula', 'stars'):
        with open(os.path.join(OUT, name + '.png.mcmeta'), 'w') as f:
            f.write('{"texture": {"blur": true}}\n')
    title_font()


if __name__ == '__main__':
    main()
