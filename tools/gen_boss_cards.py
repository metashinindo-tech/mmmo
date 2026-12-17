"""ボスカードの絵(依頼者の指示 2026-11-21: ボスカードにボスの絵柄)。python3 tools/gen_boss_cards.py

ボスの模型(GeckoLib の geo と絵)を tools/geoshot.py で斜め前から描き、ふつうの札と同じ形の白い札(4 倍の細かさ 64×64)に、白黒(墨・灰・白)で縁取った姿を収める。
並び(mmmo:boss の番号)は Java の loot/BossCards.ART が正(ここはその並びを読む)。
書く物: textures/item/card_boss_<ボス>.png、models/item/card_boss_<ボス>.json。札の模型の切り替えは tools/gen_items.py が足す。
確認: tools/preview/boss_cards.png
"""
import json
import os
import re
import sys

import numpy as np
from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import geoshot  # noqa: E402

ROOT = os.path.join(HERE, '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
JAVA = os.path.join(ROOT, 'src/main/java/com/mmmo/loot/BossCards.java')
PREVIEW = os.path.join(HERE, 'preview')
KEY = (255, 0, 255)
N = 32          # 札の大きさ(ふつうの札 16×16 の 2 倍の細かさ。依頼者の指示 2026-11-21: 64 から下げて単純に)
CREAM = (240, 236, 222)       # 札の白い面(ふつうの札と同じ)
JOKER_INK, JOKER_SHINE = (150, 80, 200), (254, 239, 255)   # 元にするジョーカーの札の印の色と光(白い面に塗り直す)
OUTLINE = (38, 34, 48)        # 姿の縁取り
INK, GRAY = (40, 40, 56), (150, 148, 158)   # 墨(ふつうの札の黒い印と同じ)と灰
INK_SHARE, GRAY_SHARE = 0.25, 0.3          # 姿の画素のうち墨・灰にする割合(暗い順。残りは白)
# 斜め前から(向き・見下ろし)。横に長い・下から見せたいボスは個別に
VIEW = {'grudge_whale': (185, 15), 'snow_leopard_queen': (185, 12), 'moss_wolf_king': (190, 12), 'plains_wolf_lord': (190, 12), 'gold_lion': (190, 12), 'sand_serpent': (170, 30), 'moth_swarm': (180, 10), 'endless_procession': (180, 20),
        'ash_phoenix': (240, 10), 'sunken_ash_king': (180, 8), 'orchestra_conductor': (200, 10), 'shadow_puppet': (180, 10), 'mask_owl': (240, 10), 'tax_collector': (190, 10)}
# 上の方の細い物(糸など)を切る割合(絵の高さに対して)
CROP_TOP = {'shadow_puppet': 0.4}


def bosses():
    """BossCards.ART の並び。"""
    s = open(JAVA, encoding='utf-8').read()
    m = re.search(r'ART\s*=\s*List\.of\(([^;]*)\);', s, re.S)
    consts = dict(re.findall(r'\b([A-Z_]+)\s*=\s*"([a-z_]+)"', s + open(JAVA.replace('BossCards', 'GlacieBossCards'), encoding='utf-8').read()))
    out = []
    for tok in re.findall(r'[A-Za-z_.]+|"[a-z_]+"', m.group(1)):
        tok = tok.split('.')[-1]
        out.append(tok.strip('"') if tok.startswith('"') else consts[tok])
    return out


def portrait(boss):
    geo = os.path.join(ASSETS, 'geo/entity/%s.geo.json' % boss)
    tex = os.path.join(ASSETS, 'textures/entity/%s.png' % boss)
    glow = os.path.join(ASSETS, 'textures/entity/%s_glowmask.png' % boss)
    tmp = os.path.join(PREVIEW, '_boss_%s.png' % boss)
    yaw, pitch = VIEW.get(boss, (210, 15))
    # 白黒の札: 絵を白に塗った物(透けはそのまま)で描き、面の向きの陰だけで形を出す。光る所(目など)は墨で残す
    src = Image.open(tex).convert('RGBA')
    white = Image.new('RGBA', src.size, (255, 255, 255, 255))
    white.putalpha(src.getchannel('A'))
    if os.path.exists(glow):
        g = Image.open(glow).convert('RGBA').resize(src.size)
        ga = np.asarray(g)[..., 3] > 40
        w = np.asarray(white).copy()
        w[ga, :3] = 0
        white = Image.fromarray(w, 'RGBA')
    wtex = os.path.join(PREVIEW, '_boss_white_%s.png' % boss)
    white.save(wtex)
    geoshot.shot(geo, wtex, tmp, yaw=yaw, pitch=pitch, size=360, glow_path=None, bg=KEY)
    os.remove(wtex)
    im = Image.open(tmp).convert('RGB')
    os.remove(tmp)
    a = np.asarray(im).astype(int)
    mask = (np.abs(a - np.array(KEY)).sum(axis=2) > 60)
    ys, xs = np.nonzero(mask)
    top = ys.min() + int((ys.max() - ys.min()) * CROP_TOP.get(boss, 0))
    keep = ys >= top
    box = (xs[keep].min(), top, xs[keep].max() + 1, ys.max() + 1)
    rgba = np.dstack([a, mask * 255]).astype(np.uint8)
    return Image.fromarray(rgba, 'RGBA').crop(box)


def card(boss):
    """ふつうの札と同じ形(白い札・暗い縁)を 2 倍の細かさ(32×32)で描き、白い面にボスの姿を少ない色で単純に描く
    (依頼者の指示 2026-11-21: ほかのカードと同じ大きさと白い地に揃えて、もっと単純に。細かいマス目は許可)。"""
    base = Image.open(os.path.join(ASSETS, 'textures/item/card_joker.png')).convert('RGBA').resize((N, N), Image.NEAREST)
    px = base.load()
    face = []
    for y in range(N):
        for x in range(N):
            r, g, b, a = px[x, y]
            if a and (r, g, b) in (JOKER_INK, JOKER_SHINE):
                px[x, y] = CREAM + (255,)
            if a and px[x, y][:3] == CREAM:
                face.append((x, y))
    fx0, fy0 = min(x for x, _ in face), min(y for _, y in face)
    fx1, fy1 = max(x for x, _ in face), max(y for _, y in face)
    # 姿(面の内に 1 マスの余白、縦横の比を保つ)
    p = portrait(boss)
    bw, bh = fx1 - fx0 + 1 - 2, fy1 - fy0 + 1 - 2
    k = min(bw / p.width, bh / p.height)
    w, h = max(1, round(p.width * k)), max(1, round(p.height * k))
    small = p.resize((w, h), Image.LANCZOS)
    a = np.asarray(small).copy()
    solid = a[..., 3] > 120
    # 白黒(依頼者の指示 2026-11-21: ふつうの札の黒い印と同じ墨の色と、灰と白の 3 つの濃さ)。明るさの段は姿ごとに
    # 明るさの並びで分ける(暗い 45% = 墨、次の 30% = 灰、残り = 白)ので、暗いボスも明るいボスも同じ割合で描ける
    # 面の向きの陰の明るさの順で 3 つに分ける(暗い面と目など = 墨、横の面 = 灰、明るい面 = 白)
    lum = a[..., :3].astype(float) @ np.array([0.299, 0.587, 0.114])
    vals = lum[solid]
    lo, hi = (np.percentile(vals, INK_SHARE * 100), np.percentile(vals, (INK_SHARE + GRAY_SHARE) * 100)) if vals.size else (0, 0)
    tone = np.where(lum > hi, 2, np.where(lum > lo, 1, 0)).astype(np.uint8)
    rgb = np.array([INK, GRAY, CREAM], dtype=np.uint8)[tone]
    ox, oy = fx0 + 1 + (bw - w) // 2, fy0 + 1 + (bh - h)
    for y in range(h):
        for x in range(w):
            if solid[y, x]:
                px[ox + x, oy + y] = tuple(int(c) for c in rgb[y, x]) + (255,)
    # 姿の縁取り(外側の 1 マスを暗い線)
    for y in range(-1, h + 1):
        for x in range(-1, w + 1):
            inside = 0 <= x < w and 0 <= y < h and solid[y, x]
            if inside:
                continue
            near = any(0 <= x + dx < w and 0 <= y + dy < h and solid[y + dy, x + dx] for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            X, Y = ox + x, oy + y
            if near and fx0 <= X <= fx1 and fy0 <= Y <= fy1:
                px[X, Y] = OUTLINE + (255,)
    return base


def main():
    os.makedirs(PREVIEW, exist_ok=True)
    ids = bosses()
    cards = []
    for b in ids:
        im = card(b)
        im.save(os.path.join(ASSETS, 'textures/item/card_boss_%s.png' % b))
        with open(os.path.join(ASSETS, 'models/item/card_boss_%s.json' % b), 'w', encoding='utf-8') as f:
            json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mmmo:item/card_boss_%s' % b}}, f, indent=2)
            f.write('\n')
        cards.append(im)
    cols = 8
    sheet = Image.new('RGBA', (cols * 136, ((len(cards) + cols - 1) // cols) * 136), (30, 30, 34, 255))
    for i, im in enumerate(cards):
        sheet.alpha_composite(im.resize((128, 128), Image.NEAREST), ((i % cols) * 136 + 4, (i // cols) * 136 + 4))
    sheet.save(os.path.join(PREVIEW, 'boss_cards.png'))
    print('boss cards', len(ids))


if __name__ == '__main__':
    main()
