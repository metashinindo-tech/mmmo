#!/usr/bin/env python3
"""レイドのボスの登場のバナー(依頼者の指示 2026-12-12「作り直して」→ モンハン風)の素材を書く。

1. 毛筆の字(assets/mmmo/font/raid_title.ttf と raid_title.json):
   Yuji Syuku(SIL Open Font License 1.1。npm の @fontsource/yuji-syuku の分割された .woff)から、
   ボス・敵の名前(entity.mmmo.*)と異名(mmmo.raid.epithet.*)に使う字だけを抜き出して 1 つにまとめる。
   字の無い時はバニラの字へ落ちる(raid_title.json の 2 番目)。ライセンスの文は assets/mmmo/font/ofl_yuji_syuku.txt。
2. 墨の筆の跡(assets/mmmo/textures/gui/raid_banner/brush.png): 名前の後ろに敷く横長の墨のかすれ(白。描く時に色を掛ける)。

使い方: npm pack @fontsource/yuji-syuku で取った tgz を展開し、その package フォルダを渡す。
  python3 tools/gen_raid_banner.py --fontsource /tmp/fontdl/ys/package
  (--fontsource を省くと 2 の絵だけ書き直す)
"""
import argparse
import json
import math
import os
import random
import re
import shutil

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
LANG = os.path.join(ASSETS, 'lang/ja_jp.json')
FONT_DIR = os.path.join(ASSETS, 'font')
BRUSH = os.path.join(ASSETS, 'textures/gui/raid_banner/brush.png')

# 字の大きさ(バニラの字の 1 行 = 8)と、絵の細かさ
FONT_SIZE, FONT_OVERSAMPLE = 12.0, 4.0


def needed_chars():
    lang = json.load(open(LANG, encoding='utf-8'))
    text = ''.join(v for k, v in lang.items() if k.startswith('entity.mmmo.') or k.startswith('mmmo.raid.epithet.'))
    return sorted(set(c for c in text if not c.isspace()))


def parse_ranges(spec):
    out = []
    for part in spec.split(','):
        part = part.strip().replace('U+', '')
        if not part:
            continue
        if '-' in part:
            a, b = part.split('-')
            out.append((int(a, 16), int(b, 16)))
        else:
            out.append((int(part, 16), int(part, 16)))
    return out


def build_font(pkg):
    from fontTools.ttLib import TTFont
    from fontTools.merge import Merger
    from fontTools import subset

    chars = needed_chars()
    uni = json.load(open(os.path.join(pkg, 'unicode.json')))
    chunks = {}
    for key, spec in uni.items():
        name = key.strip('[]')
        rs = parse_ranges(spec)
        hit = [c for c in chars if any(a <= ord(c) <= b for a, b in rs)]
        if hit:
            chunks[name] = hit
    tmp = '/tmp/raid_font_parts'
    shutil.rmtree(tmp, ignore_errors=True)
    os.makedirs(tmp)
    parts = []
    for name, hit in sorted(chunks.items()):
        src = os.path.join(pkg, 'files', f'yuji-syuku-{name}-400-normal.woff')
        if not os.path.exists(src):   # 分割の名前が字の種類(latin など)の物
            src = os.path.join(pkg, 'files', f'yuji-syuku-{name}-400-normal.woff')
        f = TTFont(src)
        opts = subset.Options()
        opts.layout_features = []
        opts.notdef_outline = True
        opts.glyph_names = False
        sub = subset.Subsetter(opts)
        sub.populate(unicodes=[ord(c) for c in hit])
        sub.subset(f)
        f.flavor = None
        out = os.path.join(tmp, f'{name}.ttf')
        f.save(out)
        parts.append(out)
    if len(parts) == 1:
        merged = TTFont(parts[0])
    else:
        merged = Merger().merge(parts)
    os.makedirs(FONT_DIR, exist_ok=True)
    merged.save(os.path.join(FONT_DIR, 'raid_title.ttf'))
    shutil.copy(os.path.join(pkg, 'LICENSE'), os.path.join(FONT_DIR, 'ofl_yuji_syuku.txt'))
    cmap = merged.getBestCmap()
    missing = [c for c in chars if ord(c) not in cmap]
    desc = {'providers': [
        {'type': 'ttf', 'file': 'mmmo:raid_title.ttf', 'size': FONT_SIZE, 'oversample': FONT_OVERSAMPLE, 'shift': [0, 0.5]},
        {'type': 'reference', 'id': 'minecraft:default'},
    ]}
    json.dump(desc, open(os.path.join(FONT_DIR, 'raid_title.json'), 'w'), indent=2)
    print(f'raid_title.ttf: {len(chars)} 字のうち {len(chars) - len(missing)} 字、分割 {len(parts)} 個、'
          f'{os.path.getsize(os.path.join(FONT_DIR, "raid_title.ttf")) // 1024} KB。無い字: {"".join(missing)}')


def build_brush():
    """横長の墨の筆の跡。左の入りは丸く濃く溜まり、右へ払って細く抜ける。上下の縁はぎざぎざ、毛の筋のかすれが縁と抜けに走る。"""
    import cairocffi as cairo
    W, H = 512, 96
    rnd = random.Random(1212)
    surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H)
    ctx = cairo.Context(surf)
    x0, x1, mid = 10.0, W - 6.0, H / 2

    def half(t):
        """筆の太さの半分(t = 0 入り 〜 1 抜け)。入りでふくらみ、後ろ 3 割で払って細る。"""
        base = 34 if t < 0.06 else 30
        if t < 0.05:
            base *= math.sqrt(max(0.0, 1 - ((0.05 - t) / 0.05) ** 2)) * 0.85 + 0.15   # 入りは丸く
        if t > 0.62:
            base *= max(0.0, 1 - ((t - 0.62) / 0.38) ** 1.6)
        return base

    # 本体: 上下の縁をぎざぎざに揺らした塗り
    n = 160
    top, bot = [], []
    for k in range(n + 1):
        t = k / n
        x = x0 + (x1 - x0) * t
        bend = -4 * math.sin(t * math.pi)            # 少し上へ反る
        hh = half(t)
        top.append((x, mid + bend - hh * (1 + rnd.uniform(-0.08, 0.05))))
        bot.append((x, mid + bend + hh * (1 + rnd.uniform(-0.05, 0.08))))
    ctx.move_to(*top[0])
    for pt in top[1:]:
        ctx.line_to(*pt)
    for pt in reversed(bot):
        ctx.line_to(*pt)
    ctx.close_path()
    ctx.set_source_rgba(1, 1, 1, 0.92)
    ctx.fill()
    # かすれ: 縁と抜けに、毛の筋の抜けた細い線を消しゴムで引く
    ctx.set_operator(cairo.OPERATOR_DEST_OUT)
    for _ in range(90):
        v = rnd.random()
        edge = abs(v - 0.5) * 2
        if rnd.random() > 0.25 + edge * 0.9:
            continue
        t0 = rnd.uniform(0.15, 0.9) if edge < 0.6 else rnd.uniform(0.05, 0.85)
        t1 = min(1.0, t0 + rnd.uniform(0.05, 0.35))
        xa, xb = x0 + (x1 - x0) * t0, x0 + (x1 - x0) * t1
        bend = -4 * math.sin(t0 * math.pi)
        y = mid + bend + (v - 0.5) * 2 * half(t0) * 0.95
        ctx.set_source_rgba(0, 0, 0, rnd.uniform(0.5, 1.0))
        ctx.set_line_width(rnd.uniform(0.8, 2.2))
        ctx.set_line_cap(cairo.LINE_CAP_ROUND)
        ctx.move_to(xa, y)
        ctx.line_to(xb, y + rnd.uniform(-1, 1))
        ctx.stroke()
    # 抜けの筋(払いの先は毛がばらける)
    for _ in range(40):
        t0 = rnd.uniform(0.7, 0.98)
        xa = x0 + (x1 - x0) * t0
        y = mid - 4 * math.sin(t0 * math.pi) + rnd.uniform(-1, 1) * half(t0)
        ctx.set_source_rgba(0, 0, 0, 1)
        ctx.set_line_width(rnd.uniform(0.6, 1.4))
        ctx.move_to(xa, y)
        ctx.line_to(xa + rnd.uniform(10, 40), y)
        ctx.stroke()
    ctx.set_operator(cairo.OPERATOR_OVER)
    # 飛び散った墨の点
    for _ in range(22):
        x = rnd.uniform(30, W - 40)
        y = rnd.choice([rnd.uniform(2, 10), rnd.uniform(H - 10, H - 2)])
        ctx.set_source_rgba(1, 1, 1, rnd.uniform(0.4, 0.85))
        ctx.arc(x, y, rnd.uniform(0.6, 1.8), 0, 2 * math.pi)
        ctx.fill()
    os.makedirs(os.path.dirname(BRUSH), exist_ok=True)
    surf.write_to_png(BRUSH)
    print('brush.png', W, H)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--fontsource', help='@fontsource/yuji-syuku の package フォルダ')
    a = ap.parse_args()
    if a.fontsource:
        build_font(a.fontsource)
    build_brush()


if __name__ == '__main__':
    main()
