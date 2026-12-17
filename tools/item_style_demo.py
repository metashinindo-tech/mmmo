"""アイテムの絵の作り方 5 種類の試し(依頼者の指示 2026-11-17: 今までにないやり方を 5 種類、先に例を出す)。
MOD の絵は変えない。tools/preview/item_styles.png に、剣と薬瓶を 5 つのやり方で並べる(6 倍)。
  1 ボクセル彫刻 … 小さな立方体で立体を作り、斜めから写す
  2 版画(消しゴムはんこ)… 墨 1 色 + 色 1 版。彫り残しの線と、版のずれ
  3 切り絵の重ね貼り … 色紙を切って重ねる。塗りは平ら、紙の厚みの影だけ
  4 厚塗りを縮める … 大きく筆で塗った絵をゆがめて縮め、色を 12 色に減らす
  5 ステンドグラス … 鉛の線で区切った色ガラスの欠片
python3 tools/item_style_demo.py
"""
import math
import os
import sys
import zlib

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import item_art3 as A
import item_art3_items  # noqa: F401

N = 32
PREVIEW = os.path.join(A.ROOT, 'tools/preview')


def base(name):
    c = A.Canvas(zlib.crc32(name.encode()) & 0xffff)
    A.ART[name](c)
    return c


def outline(out, colour_of):
    """透明で、塗った画素に接する所へ縁を足す。"""
    a = out.copy()
    filled = out[..., 3] > 0
    for y in range(N):
        for x in range(N):
            if filled[y, x]:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                xx, yy = x + dx, y + dy
                if 0 <= xx < N and 0 <= yy < N and filled[yy, xx]:
                    a[y, x] = colour_of(xx, yy) + (255,)
                    break
    return a


# ---- 1 ボクセル彫刻 ---------------------------------------------------------
def voxel(vox):
    """vox: {(x,y,z): 素材}。x は右手前、y は左手前、z は上。1 個 = 2×2 画素(上の面 2・左の面 1・右の面 1)。"""
    pts = []
    for (x, y, z), m in sorted(vox.items(), key=lambda kv: (kv[0][0] + kv[0][1], kv[0][2])):
        pts.append((x - y, (x + y) // 2 - z, m, (x, y, z)))
    minx = min(p[0] for p in pts)
    maxx = max(p[0] for p in pts) + 1
    miny = min(p[1] for p in pts)
    maxy = max(p[1] for p in pts) + 1
    ox = (N - (maxx - minx + 1)) // 2 - minx
    oy = (N - (maxy - miny + 1)) // 2 - miny
    out = np.zeros((N, N, 4), np.uint8)
    mats = np.full((N, N), '', dtype=object)
    for sx, sy, m, (x, y, z) in pts:
        r = A.ramp(m)
        top = 5 if (x + y + z) % 5 else 4
        for px, py, t in ((sx, sy, top), (sx + 1, sy, top), (sx, sy + 1, 3), (sx + 1, sy + 1, 2)):
            X, Y = px + ox, py + oy
            if 0 <= X < N and 0 <= Y < N:
                out[Y, X] = r[t] + (255,)
                mats[Y, X] = m
    return outline(out, lambda x, y: A.ramp(mats[y, x])[0])


def voxel_sword():
    v = {}
    for y in range(0, 21):
        z = int(round((20 - y) * 0.5))
        if y <= 12:      # 刃(切っ先は細い)
            for x in ((10,) if y < 2 else (9, 10, 11)):
                v[(x, y, z)] = 'steel'
        elif y == 13:    # 鍔
            for x in range(6, 15):
                v[(x, y, z)] = 'gold'
                v[(x, y, z + 1)] = 'gold'
        elif y <= 18:    # 柄
            v[(10, y, z)] = 'leather'
        else:            # 柄頭
            for x in (9, 10, 11):
                v[(x, y, z)] = 'gold'
    return voxel(v)


def voxel_flask():
    v = {}
    c, r = 8, 6.4
    for x in range(17):
        for y in range(17):
            for z in range(17):
                if (x - c) ** 2 + (y - c) ** 2 + (z - 8) ** 2 <= r * r:
                    v[(x, y, z)] = 'liq_green' if z <= 8 else 'glass'
    for z in range(15, 20):
        for x in (7, 8, 9):
            for y in (7, 8, 9):
                if abs(x - 8) + abs(y - 8) < 2:
                    v[(x, y, z)] = 'glass'
    for z in (20, 21, 22):
        for x in (7, 8, 9):
            for y in (7, 8, 9):
                v[(x, y, z)] = 'cork'
    return voxel(v)


# ---- 2 版画 -----------------------------------------------------------------
INK, PAPER = (40, 38, 66), (236, 226, 200)
ACCENT = {'gold': (206, 150, 48), 'brass': (206, 150, 48), 'liq_green': (86, 160, 92), 'liq_red': (196, 70, 60), 'cork': (176, 120, 70),
          'leather': (176, 96, 60), 'ruby': (196, 60, 60)}


def woodcut(name):
    c = base(name)
    rnd = np.random.RandomState(7)
    filled = c.mat != ''
    ink = np.zeros((N, N), bool)
    acc = np.zeros((N, N), bool)
    col = {}
    for y in range(N):
        for x in range(N):
            if not filled[y, x]:
                continue
            m, t = c.mat[y, x], c.tone[y, x]
            hatch = (x + 2 * y) % 4 == 0
            if m in ACCENT:
                acc[y, x] = True
                col[(x, y)] = ACCENT[m]
                ink[y, x] = t <= 1 or (t == 2 and hatch)
            else:
                ink[y, x] = t <= 2 or (t == 3 and hatch)
            # 彫り残しのかすれ(木目の向き)
            if ink[y, x] and y % 5 == 2 and rnd.rand() < 0.3:
                ink[y, x] = False
    out = np.zeros((N, N, 4), np.uint8)
    out[filled] = PAPER + (255,)
    for (x, y), cc in col.items():      # 色の版は右下へ 1 画素ずれる
        X, Y = x + 1, y + 1
        if X < N and Y < N and filled[Y, X]:
            out[Y, X] = cc + (255,)
    out[ink] = INK + (255,)
    return outline(out, lambda x, y: INK)


# ---- 3 切り絵 ---------------------------------------------------------------
def papercut(name):
    c = base(name)
    filled = c.mat != ''
    out = np.zeros((N, N, 4), np.uint8)
    # 台紙に落ちる影(右下へ 1 画素)
    for y in range(N - 1):
        for x in range(N - 1):
            if filled[y, x] and not filled[y + 1, x + 1]:
                out[y + 1, x + 1] = (30, 26, 40, 120)
    for y in range(N):
        for x in range(N):
            if not filled[y, x]:
                continue
            m = c.mat[y, x]
            r = A.ramp(m)

            def other(dx, dy):
                xx, yy = x + dx, y + dy
                return not (0 <= xx < N and 0 <= yy < N) or c.mat[yy, xx] != m or c.tone[yy, xx] == 0
            if c.tone[y, x] == 0:
                out[y, x] = r[1] + (255,)            # 上の紙が落とす影
            elif other(-1, 0) or other(0, -1):
                out[y, x] = r[5] + (255,)            # 紙の切り口(光の側)
            elif other(1, 0) or other(0, 1):
                out[y, x] = r[2] + (255,)            # 紙の厚みの影
            else:
                out[y, x] = r[4] + (255,)            # 平らな色紙
    return out


# ---- 4 厚塗りを縮める -------------------------------------------------------
def painted(name):
    return paint_big(np.array(A.draw(name).resize((N * 8, N * 8), Image.NEAREST)).astype(float), name)


def paint_big(a, name, pick=None, warp=1.0):
    """8 倍の大きさの絵(RGBA)を、筆の跡 → ゆがみ → 縮小 → 減色で 32×32 にする(塗りはここだけ。形は呼ぶ側)。"""
    S = 8
    rnd = np.random.RandomState(zlib.crc32(name.encode()) & 0xffff)
    big = Image.fromarray(a.astype(np.uint8), 'RGBA')
    d = ImageDraw.Draw(big)
    ys, xs = np.nonzero(a[..., 3] > 0)
    for _ in range(170):            # 筆の跡: その場所の色を拾い、少し色をずらして楕円で置く
        k = rnd.randint(len(ys))
        x, y = xs[k], ys[k]
        r, g, b, _a = a[y, x]
        f = 1 + rnd.uniform(-0.10, 0.12)
        colr = (int(min(255, r * f + rnd.uniform(-6, 10))), int(min(255, g * f)), int(min(255, b * f + rnd.uniform(-10, 6))), 255)
        w, h = rnd.uniform(4, 9), rnd.uniform(2, 4)
        ang = rnd.uniform(-0.9, -0.5)
        pts = [(x + math.cos(ang) * w * math.cos(t) - math.sin(ang) * h * math.sin(t), y + math.sin(ang) * w * math.cos(t) + math.cos(ang) * h * math.sin(t))
               for t in np.linspace(0, 2 * math.pi, 14)]
        d.polygon(pts, fill=colr)
    b = np.array(big).astype(float)
    # 手のゆらぎ: なめらかな波で絵をゆがめる
    yy, xx = np.mgrid[0:N * S, 0:N * S]
    p1, p2, p3, p4 = rnd.uniform(0, 6.28, 4)     # ゆらぎの波は絵ごとに違う
    wx = xx + warp * (3 * np.sin(yy / 23.0 + p1) + 1.5 * np.sin(yy / 9.0 + p2))
    wy = yy + warp * (3 * np.sin(xx / 27.0 + p3) + 1.5 * np.sin(xx / 11.0 + p4))
    b = b[np.clip(wy, 0, N * S - 1).astype(int), np.clip(wx, 0, N * S - 1).astype(int)]
    small = b.reshape(N, S, N, S, 4)
    alpha = small[..., 3].mean((1, 3))
    wsum = np.maximum(small[..., 3].sum((1, 3)), 1)
    rgb = (small[..., :3] * small[..., 3:4]).sum((1, 3)) / wsum[..., None]
    if pick is not None:             # 減色を呼ぶ側で決める(形の試し用。小さい面の色が消えないやり方)
        rgbi = pick(rgb.astype(np.uint8), alpha > 110)
    else:
        rgbi = Image.fromarray(rgb.astype(np.uint8), 'RGB').quantize(16, method=Image.MEDIANCUT, dither=Image.NONE).convert('RGB')
    out = np.dstack([np.array(rgbi), np.where(alpha > 110, 255, 0).astype(np.uint8)])
    out[out[..., 3] == 0] = 0
    return out


# ---- 5 ステンドグラス -------------------------------------------------------
LEAD = (34, 30, 44)


def glass(name):
    c = base(name)
    rnd = np.random.RandomState(zlib.crc32(name.encode()) & 0xffff)
    seeds = [(x + rnd.uniform(-1.6, 1.6), y + rnd.uniform(-1.6, 1.6)) for y in range(1, N, 5) for x in range(1, N, 5)]
    filled = (c.mat != '') & (c.tone > 0)
    cell = np.full((N, N), -1, int)
    for y in range(N):
        for x in range(N):
            if filled[y, x]:
                cell[y, x] = int(np.argmin([(x - sx) ** 2 + (y - sy) ** 2 for sx, sy in seeds]))
    out = np.zeros((N, N, 4), np.uint8)
    tones = {}
    for y in range(N):
        for x in range(N):
            if filled[y, x]:
                tones.setdefault((c.mat[y, x], cell[y, x]), []).append(c.tone[y, x])
    pick = {k: int(np.clip(round(np.mean(v)) + rnd.choice([-1, 0, 0, 1]), 2, 5)) for k, v in tones.items()}
    for y in range(N):
        for x in range(N):
            if c.mat[y, x] == '':
                continue
            if not filled[y, x]:
                out[y, x] = LEAD + (255,)
                continue
            k = (c.mat[y, x], cell[y, x])
            edge = False
            for dx, dy in ((1, 0), (0, 1)):
                xx, yy = x + dx, y + dy
                if 0 <= xx < N and 0 <= yy < N and filled[yy, xx] and (c.mat[yy, xx], cell[yy, xx]) != k:
                    edge = True
            out[y, x] = (LEAD if edge else A.ramp(k[0])[pick[k]]) + (255,)
    # 欠片ごとに、左上の角へ光
    seen = set()
    for y in range(N):
        for x in range(N):
            k = (c.mat[y, x], cell[y, x])
            if filled[y, x] and k not in seen and tuple(out[y, x, :3]) != LEAD:
                seen.add(k)
                if x + 1 < N and y + 1 < N and filled[y + 1, x + 1] and (c.mat[y + 1, x + 1], cell[y + 1, x + 1]) == k:
                    out[y + 1, x + 1] = A.ramp(k[0])[min(6, pick[k] + 1)] + (255,)
    return outline(out, lambda x, y: LEAD)


def main():
    os.makedirs(PREVIEW, exist_ok=True)
    cols = [
        ('1', voxel_sword(), voxel_flask()),
        ('2', woodcut('sword'), woodcut('ward_poison')),
        ('3', papercut('sword'), papercut('ward_poison')),
        ('4', painted('sword'), painted('ward_poison')),
        ('5', glass('sword'), glass('ward_poison')),
    ]
    K, P = 6, 14
    W = N * K + P
    sheet = Image.new('RGBA', (len(cols) * W + P, 2 * W + P + 16), (150, 148, 150, 255))
    d = ImageDraw.Draw(sheet)
    for i, (label, a, b) in enumerate(cols):
        d.text((P + i * W + N * K // 2 - 3, 3), label, fill=(20, 20, 24, 255))
        for j, im in enumerate((a, b)):
            big = Image.fromarray(np.asarray(im, np.uint8), 'RGBA').resize((N * K, N * K), Image.NEAREST)
            sheet.alpha_composite(big, (P + i * W, 16 + P // 2 + j * W))
    sheet.save(os.path.join(PREVIEW, 'item_styles.png'))
    print('item_styles.png')
    # 4(厚塗りを縮める)の例をもう少し(依頼者の指示)
    names = ['sword', 'ward_poison', 'ring', 'wolf_fang', 'travel_scroll', 'skill_book', 'frost_crystal', 'old_coin', 'key_gale_cave', 'heartwood',
             'lantern_glass', 'gem_fire_6', 'leopard_pelt', 'helm', 'trophy_arena_ten', 'queen_claw', 'necklace', 'marsh_herb', 'heat_orb', 'salt_crystal']
    K, P, C = 5, 10, 5
    W = N * K + P
    sheet = Image.new('RGBA', (C * W + P, ((len(names) + C - 1) // C) * W + P), (150, 148, 150, 255))
    for i, n in enumerate(names):
        big = Image.fromarray(np.asarray(painted(n), np.uint8), 'RGBA').resize((N * K, N * K), Image.NEAREST)
        sheet.alpha_composite(big, (P + (i % C) * W, P + (i // C) * W))
    sheet.save(os.path.join(PREVIEW, 'item_styles4.png'))
    print('item_styles4.png')


if __name__ == '__main__':
    main()
