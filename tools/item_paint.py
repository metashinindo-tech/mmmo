"""アイテムの絵(16×16)の塗り直し(依頼者の指示 2026-11-17: 引き継ぎ書「アイテムテクスチャ制作」と、ドット絵の作成手順の絵に沿う)。

各生成の道具(gen_items.py ほか)が書いた絵を「設計」(外形と素材の塗り分け)として読み、手順どおりに塗り直す。
  1 外形(塗りつぶし)  2 外形の中を地の色  3 素材ごとの地の色
  4 暗い縁取り(素材の色相の最も暗い段。1px)  5 面の陰影(光は左上: 左上を明るく、右下を暗く)
  6 明るい面  7 細部(元の絵の明暗を素材の段へ写す)  8 光の点(つやのある素材だけ)  9 外の縁(明るい灰色の 1px。平らな物だけ)
色は素材ごとに色相をずらした離散の段(ipix.ramp: 影は青紫へ、光は黄へ)。アンチエイリアスなし。

形から描き直した絵(tools/item_art.py の ART)は塗らず、最後に item_art.py が書く(2026-11-17)。
設計は tools/item_src/<名前>.png に取っておく(塗った絵を再び塗らないため)。生成の道具が絵を書き直した時は、
その絵を新しい設計として取り直す(tools/item_src/painted.json の指紋で見分ける)。
  python3 tools/item_paint.py            全部
  python3 tools/item_paint.py sword ring 指定だけ(手順の絵 tools/preview/item_steps_<名前>.png も書く)
出力の確認: tools/preview/item_paint.png(上が元、下が塗り直し。8倍)。
"""
import colorsys
import hashlib
import json
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ipix
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
TEX = os.path.join(ROOT, 'src/main/resources/assets/mmmo/textures/item')
MODELS = os.path.join(ROOT, 'src/main/resources/assets/mmmo/models/item')
SRC = os.path.join(ROOT, 'tools/item_src')
PREVIEW = os.path.join(ROOT, 'tools/preview')
RIM = (150, 150, 158)          # 9 外の縁の色
OUTLINE_LUM = 72               # これより暗く彩度の低い画素は縁取り(設計の 'o')
GROUP_HUE = 0.08               # 同じ素材と見なす色相の差
NEUTRAL_SAT = 0.16             # これより彩度の低い色は「灰色の素材」(金属・石・骨)
LIGHT = np.array([-1.0, -1.0]) / np.sqrt(2)   # 光の来る向き(左上)


def _hex(c):
    return '%02x%02x%02x' % tuple(int(v) for v in c[:3])


def _lum(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def _hsv(c):
    return colorsys.rgb_to_hsv(c[0] / 255, c[1] / 255, c[2] / 255)


def _blur(a, n=2):
    for _ in range(n):
        p = np.pad(a, 1, mode='edge')
        a = sum(p[1 + dy:1 + dy + a.shape[0], 1 + dx:1 + dx + a.shape[1]] for dy in (-1, 0, 1) for dx in (-1, 0, 1)) / 9.0
    return a


N4 = ((0, -1), (-1, 0), (1, 0), (0, 1))
N8 = N4 + ((-1, -1), (1, -1), (-1, 1), (1, 1))


def _neighbors(y, x, h, w, ring=N4):
    for dx, dy in ring:
        yy, xx = y + dy, x + dx
        if 0 <= yy < h and 0 <= xx < w:
            yield yy, xx


def analyse(img):
    """設計の絵 → (不透明, 縁取り, 素材の番号の図, 素材ごとの色の一覧)。"""
    a = np.array(img.convert('RGBA'))
    h, w = a.shape[:2]
    opaque = a[..., 3] > 0
    outline = np.zeros((h, w), bool)
    for y in range(h):
        for x in range(w):
            if opaque[y, x]:
                c = a[y, x]
                _, s, _ = _hsv(c)
                if _lum(c) < OUTLINE_LUM and s < 0.6:
                    outline[y, x] = True
    # 素材: 縁取り以外の色を色相で束ねる
    colors = {}
    for y in range(h):
        for x in range(w):
            if opaque[y, x] and not outline[y, x]:
                colors.setdefault(tuple(int(v) for v in a[y, x, :3]), []).append((y, x))
    groups = []   # [[色...]]
    for c in sorted(colors, key=lambda c: -len(colors[c])):
        hh, ss, _ = _hsv(c)
        placed = False
        for g in groups:
            gh, gs, _ = _hsv(g[0])
            if (ss < NEUTRAL_SAT) == (gs < NEUTRAL_SAT) and (ss < NEUTRAL_SAT or min(abs(hh - gh), 1 - abs(hh - gh)) < GROUP_HUE):
                g.append(c)
                placed = True
                break
        if not placed:
            groups.append([c])
    mat = np.full((h, w), -1, int)
    for gi, g in enumerate(groups):
        for c in g:
            for y, x in colors[c]:
                mat[y, x] = gi
    return a, opaque, outline, mat, groups, colors


def _base(group, colors):
    """素材の地の色: 画素の多さで重みを付けた、明るさの真ん中の色。"""
    items = sorted(group, key=_lum)
    total = sum(len(colors[c]) for c in items)
    acc = 0
    for c in items:
        acc += len(colors[c])
        if acc >= total / 2:
            return c
    return items[-1]


def _glossy(base):
    """つやのある素材(光の点を打つ): 明るい灰色(金属・ガラス)か、鮮やかで明るい色(宝石・液体・金)。"""
    hh, s, v = _hsv(base)
    return (s < NEUTRAL_SAT and v > 0.55) or (s > 0.45 and v > 0.55)


def paint(img, rim=True, steps=None):
    """設計 → 塗り直した 16×16。steps に一覧を渡すと各段の絵を足す(手順の確認用)。"""
    a, opaque, outline, mat, groups, colors = analyse(img)
    h, w = opaque.shape
    ramps = [ipix.ramp(_hex(_base(g, colors))) for g in groups]
    out = np.zeros((h, w, 4), np.uint8)

    def snap():
        if steps is not None:
            steps.append(Image.fromarray(out.copy(), 'RGBA'))

    # 縁取りの画素の素材: 隣の素材の多い方(隣に無ければ 1 つ外まで)
    def owner(y, x):
        cnt = {}
        for ring in (N8, None):
            if ring is None:
                for yy in range(max(0, y - 2), min(h, y + 3)):
                    for xx in range(max(0, x - 2), min(w, x + 3)):
                        if mat[yy, xx] >= 0:
                            cnt[mat[yy, xx]] = cnt.get(mat[yy, xx], 0) + 1
            else:
                for yy, xx in _neighbors(y, x, h, w, ring):
                    if mat[yy, xx] >= 0:
                        cnt[mat[yy, xx]] = cnt.get(mat[yy, xx], 0) + 1
            if cnt:
                return max(cnt, key=cnt.get)
        return 0 if groups else -1

    own = mat.copy()
    for y in range(h):
        for x in range(w):
            if outline[y, x]:
                own[y, x] = owner(y, x)
    # 外形の閉じた縁取り: 不透明の画素が透明に接していて縁取りでない所は、外側に 1px の縁を足す
    shape = opaque.copy()
    add = np.zeros((h, w), bool)
    for y in range(h):
        for x in range(w):
            # 細い所(4 方向の不透明の隣が 2 つ以下: 鎖・刃・茎)は太らせない
            if opaque[y, x] and not outline[y, x] and sum(opaque[yy, xx] for yy, xx in _neighbors(y, x, h, w)) >= 3:
                for yy, xx in _neighbors(y, x, h, w):
                    if not opaque[yy, xx]:
                        add[yy, xx] = True
                        own[yy, xx] = own[yy, xx] if own[yy, xx] >= 0 else mat[y, x]
    for y in range(h):
        for x in range(w):
            if add[y, x] and own[y, x] < 0:
                own[y, x] = owner(y, x)
    shape |= add
    edge = outline | add

    # 1 外形
    out[shape] = (196, 196, 200, 255)
    snap()
    # 2 外形の中を地の色(灰)
    out[shape] = (128, 128, 134, 255)
    snap()
    # 3 素材の地の色
    for y in range(h):
        for x in range(w):
            if shape[y, x] and own[y, x] >= 0:
                out[y, x, :3] = ramps[own[y, x]][3]
    snap()
    # 4 暗い縁取り
    for y in range(h):
        for x in range(w):
            if edge[y, x] and own[y, x] >= 0:
                out[y, x, :3] = ramps[own[y, x]][0]
    snap()
    # 5〜7 陰影: 外形の面の向き(ぼかした外形の勾配)と、元の絵の明暗(素材ごとに p5〜p95 で 0〜1)
    inner = shape & ~edge
    blur = _blur(shape.astype(float), 2)
    gy, gx = np.gradient(blur)
    norm = np.sqrt(gx * gx + gy * gy) + 1e-6
    face = (-gx * LIGHT[0] - gy * LIGHT[1]) / norm * np.clip(norm * 4, 0, 1)   # 外向きの面が光の方を向くほど +
    # 塊の中の位置(左上ほど明るい)も少し
    ys, xs = np.nonzero(inner)
    pos = np.zeros((h, w))
    if len(ys):
        cy, cx = ys.mean(), xs.mean()
        span = max(ys.max() - ys.min(), xs.max() - xs.min(), 1)
        for y, x in zip(ys, xs):
            pos[y, x] = -((x - cx) + (y - cy)) / span
    orig = np.zeros((h, w))
    for gi, g in enumerate(groups):
        m = (mat == gi) & inner
        if not m.any():
            continue
        lum = np.array([[_lum(a[y, x]) for x in range(w)] for y in range(h)])
        lo, hi = np.percentile(lum[m], [5, 95])
        orig[m] = np.clip((lum[m] - lo) / max(hi - lo, 1), 0, 1) if hi > lo else 0.5
    # 段の割り当て: 元の色に明るさの最も近い段(元の絵の明暗を保つ)。元の素材が 2 色以下の平らな塗りの時だけ、面の向きで ±1 段
    tone = np.zeros((h, w), int)
    flat = {gi: len(g) <= 2 for gi, g in enumerate(groups)}
    for y, x in zip(ys, xs):
        g = own[y, x] if mat[y, x] < 0 else mat[y, x]
        own[y, x] = g
        lums = [_lum(c) for c in ramps[g]]
        k = min(range(1, 6), key=lambda i: abs(lums[i] - _lum(a[y, x])) if mat[y, x] >= 0 else abs(i - 3))
        if mat[y, x] < 0 or flat[g]:
            f = face[y, x] + 0.5 * pos[y, x]
            k += 1 if f > 0.45 else -1 if f < -0.45 else 0
        tone[y, x] = int(np.clip(k, 1, 5))
    # 5 面の陰影(暗い側だけ先に)
    for y, x in zip(ys, xs):
        out[y, x, :3] = ramps[own[y, x]][min(tone[y, x], 3)]
    snap()
    # 6 明るい面
    for y, x in zip(ys, xs):
        out[y, x, :3] = ramps[own[y, x]][min(tone[y, x], 4)]
    snap()
    # 7 細部(最も明るい段まで)
    for y, x in zip(ys, xs):
        out[y, x, :3] = ramps[own[y, x]][tone[y, x]]
    snap()
    # 8 光の点: つやのある素材の大きな塊の、左上の最も明るい所に 1px
    for gi, g in enumerate(groups):
        m = inner & (own == gi)
        if m.sum() < 10 or not _glossy(_base(g, colors)):
            continue
        best, score = None, -9
        for y, x in zip(*np.nonzero(m)):
            if any(edge[yy, xx] for yy, xx in _neighbors(y, x, h, w)):
                continue
            s = tone[y, x] + 0.15 * (-(x + y))
            if s > score:
                best, score = (y, x), s
        if best:
            c = ramps[gi][5].astype(int)
            out[best[0], best[1], :3] = np.clip(c + (255 - c) // 2, 0, 255)
    snap()
    # 9 外の縁
    if rim:
        for y in range(h):
            for x in range(w):
                if not shape[y, x] and any(shape[yy, xx] for yy, xx in _neighbors(y, x, h, w)):
                    out[y, x] = RIM + (255,)
        snap()
    return Image.fromarray(out, 'RGBA')


def _handheld(name):
    p = os.path.join(MODELS, name + '.json')
    if not os.path.exists(p):
        return False
    try:
        return 'handheld' in json.load(open(p)).get('parent', '')
    except ValueError:
        return False


def _digest(path):
    # 画素の指紋(2026-12-09: 前はファイルの中身の指紋で、PNG を圧縮し直した後は毎回「書き直された」と見て、塗った絵をもう一度塗っていた)
    with Image.open(path) as im:
        im = im.convert('RGBA')
        return hashlib.sha1(('%dx%d:' % im.size).encode() + im.tobytes()).hexdigest()


ART_SET = 'item_art4'   # 第 4 版(130 品はゼロから作った形。依頼者の決定 2026-11-17)。'item_art3' = 第 3 版、'item_art' = 第 2 版(16×16。絵の控えは tools/item_keep/v2/)

SKIP = ('bow_obj', 'bow')   # 立体の模型の絵(平らなアイテムの絵でない)


def main(names):
    os.makedirs(SRC, exist_ok=True)
    os.makedirs(PREVIEW, exist_ok=True)
    rec_path = os.path.join(SRC, 'painted.json')
    rec = json.load(open(rec_path)) if os.path.exists(rec_path) else {}
    all_names = sorted(f[:-4] for f in os.listdir(TEX) if f.endswith('.png'))
    # 形から描き直した絵は、ART_SET の道具が書く(第 3 版 = 32×32 の item_art3。'item_art' にすると前の 16×16 へ戻る)
    if ART_SET == 'item_art4':
        import item_art4 as item_art
    elif ART_SET == 'item_art3':
        import item_art3 as item_art
        import item_art3_items   # noqa: F401
    else:
        import item_art
    todo = [n for n in (names or all_names) if n not in item_art.ART]
    done = []
    for name in todo:
        path = os.path.join(TEX, name + '.png')
        if name in SKIP or name.startswith(('desaria_bow_', 'magi_blade_')) or not os.path.exists(path):   # デザリアの弓・魔装の刃も立体の模型の絵(tools/gen_desaria_bows・gen_magi_blade。2026-12-08)
            continue
        img = Image.open(path).convert('RGBA')
        if img.size != (16, 16):
            continue
        src = os.path.join(SRC, name + '.png')
        # 生成の道具が書き直した(塗った後の指紋と違う)時は、今の絵を新しい設計にする
        if rec.get(name) != _digest(path) or not os.path.exists(src):
            img.save(src)
        design = Image.open(src).convert('RGBA')
        steps = [] if names else None
        out = paint(design, rim=not _handheld(name), steps=steps)
        out.save(path)
        rec[name] = _digest(path)
        done.append((name, design, out))
        if steps:
            sheet = Image.new('RGBA', (len(steps) * 136, 136), (78, 74, 78, 255))
            for i, s in enumerate(steps):
                sheet.alpha_composite(s.resize((128, 128), Image.NEAREST), (i * 136 + 4, 4))
            sheet.save(os.path.join(PREVIEW, 'item_steps_%s.png' % name))
    with open(rec_path, 'w') as f:
        json.dump(rec, f, indent=1, sort_keys=True)
        f.write('\n')   # 2026-12-08: 入っている物に揃えた
    cols = 16
    rows = (len(done) + cols - 1) // cols
    sheet = Image.new('RGBA', (cols * 136, rows * 272), (78, 74, 78, 255))
    for i, (name, d, o) in enumerate(done):
        x, y = (i % cols) * 136, (i // cols) * 272
        sheet.alpha_composite(d.resize((128, 128), Image.NEAREST), (x + 4, y + 4))
        sheet.alpha_composite(o.resize((128, 128), Image.NEAREST), (x + 4, y + 140))
    sheet.save(os.path.join(PREVIEW, 'item_paint.png'))
    print('painted', len(done))
    if not names:
        item_art.main([])   # 最後に、形から描き直した絵を書く(依頼者の指示 2026-11-17)
        import gen_human_items
        gen_human_items.main()   # 人が描いた素材を元にした 170 個で上書きする(依頼者の決定 2026-12-24)


if __name__ == '__main__':
    main(sys.argv[1:])
