"""GeckoLib の geo の絵を詰め直す(依頼者の指示 2026-12-08「絵を詰め直して。クオリティは下げない」)。

面の画素はそのまま写す(拡大・縮小・色の変換なし)。並べ方だけを変えて、余白の少ない大きさの絵にし、geo の UV と絵の大きさを書き換える。
同じ絵を使う geo は全部一緒に渡す(面の場所を共通に動かす)。光る絵(_glowmask)も同じ場所へ写す。

    python3 tools/tex_repack.py <geo> [<geo>...] --tex <png> [<png>...]

生成の道具からは repack(geo_paths, tex_paths) を呼ぶ(tools/dragon/gen_crater_dragon.py・gen_frost_wyvern.py)。
"""
import json
import os
import sys

from PIL import Image

STEP = 16           # 高さはこの倍数に切り上げる
WIDTHS = (256, 512, 1024, 2048)


def _faces(geo):
    for g in geo['minecraft:geometry']:
        for b in g.get('bones', []):
            for c in b.get('cubes', []):
                uv = c.get('uv')
                if isinstance(uv, dict):
                    for f in uv.values():
                        yield f


def _rect(f):
    (u, v), (w, h) = f['uv'], f['uv_size']
    return (min(u, u + w), min(v, v + h), abs(w), abs(h))


def _skyline(rects, W):
    """左下詰め(skyline)。rects: [(w, h)]。→ 場所の並び と 高さ(入らなければ None)。"""
    sky = [(0, 0, W)]     # (x, y, 幅)
    out = [None] * len(rects)
    order = sorted(range(len(rects)), key=lambda i: (-rects[i][1], -rects[i][0]))
    for i in order:
        w, h = rects[i]
        if w > W:
            return None, None
        best = None
        for j, (x, y, _) in enumerate(sky):
            if x + w > W:
                break
            top, k, span = y, j, 0
            while span < w:
                top = max(top, sky[k][1])
                span += sky[k][2]
                k += 1
                if span < w and k >= len(sky):
                    top = None
                    break
            if top is None:
                continue
            if best is None or (top + h, x) < (best[0] + h, best[1]):
                best = (top, x, j)
        if best is None:
            return None, None
        top, x, j = best
        out[i] = (x, top)
        # 空の線を直す
        new, end = [], x + w
        for (sx, sy, sw) in sky:
            se = sx + sw
            if se <= x or sx >= end:
                new.append((sx, sy, sw))
                continue
            if sx < x:
                new.append((sx, sy, x - sx))
            if se > end:
                new.append((end, sy, se - end))
        new.append((x, top + h, w))
        new.sort()
        merged = []
        for s in new:
            if merged and merged[-1][1] == s[1] and merged[-1][0] + merged[-1][2] == s[0]:
                merged[-1] = (merged[-1][0], s[1], merged[-1][2] + s[2])
            else:
                merged.append(s)
        sky = merged
    return out, max(y + rects[i][1] for i, (x, y) in enumerate(out)) if out else 0


def repack(geo_paths, tex_paths, verbose=True):
    geos = [json.load(open(p, encoding='utf-8')) for p in geo_paths]
    W0 = geos[0]['minecraft:geometry'][0]['description']['texture_width']
    H0 = geos[0]['minecraft:geometry'][0]['description']['texture_height']
    for g in geos:
        d = g['minecraft:geometry'][0]['description']
        assert (d['texture_width'], d['texture_height']) == (W0, H0), '絵の大きさが geo ごとに違う'
    rects = sorted({_rect(f) for g in geos for f in _faces(g) if _rect(f)[2] > 0 and _rect(f)[3] > 0})
    # 重なる面があれば詰め直さない(同じ画素を別の場所へ写すと絵が変わる)
    cells = {}
    for r in rects:
        x, y, w, h = r
        if any(v != int(v) for v in r):
            raise SystemExit('UV が整数でない: %s' % (r,))
        for yy in range(int(y), int(y + h)):
            for xx in range(int(x), int(x + w)):
                if cells.setdefault((xx, yy), r) != r:
                    raise SystemExit('重なる面がある: %s と %s' % (cells[(xx, yy)], r))
    best = None
    for W in WIDTHS:
        pos, H = _skyline([(int(w), int(h)) for (_, _, w, h) in rects], W)
        if pos is None:
            continue
        H = -(-H // STEP) * STEP
        if best is None or W * H < best[0] * best[1]:
            best = (W, H, pos)
    W, H, pos = best
    if W * H >= W0 * H0:
        if verbose:
            print('詰め直しても小さくならない: %dx%d' % (W0, H0))
        return False
    move = {r: p for r, p in zip(rects, pos)}
    for path in tex_paths:
        src = Image.open(path).convert('RGBA')
        assert src.size == (W0, H0), path
        dst = Image.new('RGBA', (W, H), (0, 0, 0, 0))
        for r, (nx, ny) in move.items():
            x, y, w, h = map(int, r)
            dst.paste(src.crop((x, y, x + w, y + h)), (nx, ny))
        if path.endswith('_glowmask.png') and not dst.getbbox():
            dst.putpixel((W - 1, H - 1), (255, 255, 255, 255))   # GeckoLib は光る絵が空だと落ちる
        dst.save(path, optimize=True)
    for p, g in zip(geo_paths, geos):
        for f in _faces(g):
            r = _rect(f)
            if r in move:
                nx, ny = move[r]
                (u, v), (w, h) = f['uv'], f['uv_size']
                f['uv'] = [u - r[0] + nx, v - r[1] + ny]
        d = g['minecraft:geometry'][0]['description']
        d['texture_width'], d['texture_height'] = W, H
        with open(p, 'w', encoding='utf-8') as fp:
            json.dump(g, fp, separators=(',', ':'))
    if verbose:
        print('%dx%d → %dx%d(面 %d)' % (W0, H0, W, H, len(rects)))
    return True


if __name__ == '__main__':
    a = sys.argv[1:]
    i = a.index('--tex')
    repack(a[:i], a[i + 1:])


def trim(geo_path, tex_paths, step=STEP, verbose=True):
    """並びはそのまま、使っていない下の余白だけを切る(絵の幅と面の場所は変えない)。"""
    g = json.load(open(geo_path, encoding='utf-8'))
    d = g['minecraft:geometry'][0]['description']
    W, H = d['texture_width'], d['texture_height']
    rs = [_rect(f) for f in _faces(g)]
    if not rs:
        return False
    nh = -(-int(max(r[1] + r[3] for r in rs)) // step) * step
    if nh >= H:
        return False
    for path in tex_paths:
        src = Image.open(path)
        assert src.size == (W, H), (path, src.size, (W, H))
        if src.crop((0, nh, W, H)).getbbox() and not path.endswith('_glowmask.png'):
            raise SystemExit('切る所に絵がある: ' + path)
        dst = src.crop((0, 0, W, nh))
        if path.endswith('_glowmask.png') and not dst.convert('RGBA').getbbox():
            dst = dst.convert('RGBA')
            dst.putpixel((W - 1, nh - 1), (255, 255, 255, 255))   # GeckoLib は光る絵が空だと落ちる
        dst.save(path, optimize=True)
    d['texture_height'] = nh
    with open(geo_path, 'w', encoding='utf-8') as fp:
        json.dump(g, fp, separators=(',', ':'))
    if verbose:
        print('%s: %dx%d → %dx%d' % (os.path.basename(geo_path), W, H, W, nh))
    return True
