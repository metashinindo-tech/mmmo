"""アイテムの絵を形から描き直す(依頼者の指示 2026-11-17「形のセンスがないから作り直せ」)。

引き継ぎ書「アイテムテクスチャ制作」と作成手順の絵に沿う:
  外形で何の物か分かる(塗りつぶしても分かる太い外形・特徴は外形に出す) → 素材ごとの地の色 → 1px の暗い縁(素材の最も暗い段)
  → 面の陰影(光は左上) → 明るい面 → 細部 → 光の点(つやのある物) → 外の明るい縁(平らな物だけ。手に持つ物は付けない)。
色は素材ごとに色相をずらした離散の段(ipix.ramp。0 縁・1〜5)。アンチエイリアスなし。

形は部品(多角形・楕円・太い線・点)で描く。部品ごとに素材と塗り方(round = 左上から光の当たる丸い塊、flat = 段の固定、
lin = 向きのある明暗)を決める。縁取りは最後に外形の外側へ 1px 足す(部品の間の線は sep=True の部品の縁)。
  python3 tools/item_art.py           全部書く(item_paint.py が最後に呼ぶ)
  python3 tools/item_art.py sword     指定だけ(手順の絵 tools/preview/art_steps_<名前>.png も)
確認: tools/preview/item_art.png(8 倍の一覧)。
"""
import math
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ipix

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
TEX = os.path.join(ROOT, 'src/main/resources/assets/mmmo/textures/item')
PREVIEW = os.path.join(ROOT, 'tools/preview')
N = 16
RIM = (150, 150, 158)
LIGHT = np.array([-0.62, -0.78])   # 光の来る向き(左上やや上)

# 素材の地の色(段の 3)
MAT = {
    'steel': 'a9b6c8', 'iron': '8c96a6', 'gold': 'e2a93c', 'brass': 'c79a4a', 'silver': 'c8cdd8',
    'wood': '9c6a3e', 'darkwood': '6e4a2e', 'leather': '8e5a36', 'cloth_red': 'b8383a', 'cloth_blue': '3a62b8',
    'paper': 'ead2a0', 'bone': 'e6dcc2', 'ivory': 'efe6cf', 'horn': 'b8a07a', 'fur_tan': 'c49a62', 'fur_gray': '9a958e',
    'ice': '8ad2f0', 'crystal_teal': '5ed6c8', 'ruby': 'd8323c', 'emerald': '3cbf5c', 'amethyst': '9a5ad8', 'sapphire': '3a7ae0',
    'amber': 'e89a2a', 'fire': 'f07028', 'green_liquid': '62c048', 'red_liquid': 'd03838', 'yellow_liquid': 'e8d050',
    'glass': 'b8dcec', 'leaf': '5a9a3a', 'moss': '6a8a3a', 'stone': '8a8478', 'dark': '4a4058', 'black': '3a3444',
    'salt': 'e4e8ee', 'peat': '6a4a32', 'web': 'dcdcd4', 'spore': 'b8a050', 'toad': '8aa040', 'ember': 'f0a040',
    'wind': '9ae0d0', 'sun': 'f6c840', 'jet': '4a4a5a', 'purple_cloth': '7a48a8', 'ferry': '7e8a74', 'coral': 'e8806a',
    'rust': 'a86a3e', 'copper': 'c07a48', 'straw': 'd8b860', 'sand_glass': 'e8d8a0', 'quartz': 'e8e0f0', 'clay': 'b87a58',
    'petal_ice': 'c8e8ff', 'flesh': 'c87868', 'yellow_eye': 'e8d040', 'feather_red': 'e05030', 'mane_gold': 'f0c040',
    'moss_fur': '7a8a4a', 'mirage': 'f0c890', 'lantern': 'f0d888', 'string': 'd8d0e0', 'bark': '7a5a3a', 'iron_dark': '6a7080',
    'bluesteel': '7aa0c8', 'teal': '3aa8a0', 'pink': 'e888b8', 'white': 'f0f0f0',
}
_RAMPS = {}


def ramp(m):
    if m not in _RAMPS:
        _RAMPS[m] = ipix.ramp(MAT[m])
    return _RAMPS[m]


class Canvas:
    """16×16 の部品描き。mat[y][x] = 素材、tone[y][x] = 段(0 縁〜5、6 = 光の点)。"""

    def __init__(self):
        self.mat = [[None] * N for _ in range(N)]
        self.tone = np.zeros((N, N), int)
        self.part = np.full((N, N), -1, int)
        self.parts = 0

    # ---- 形
    @staticmethod
    def _inside_poly(pts, x, y):
        px, py = x + 0.5, y + 0.5
        inside = False
        j = len(pts) - 1
        for i in range(len(pts)):
            xi, yi = pts[i]
            xj, yj = pts[j]
            if (yi > py) != (yj > py) and px < (xj - xi) * (py - yi) / (yj - yi + 1e-9) + xi:
                inside = not inside
            j = i
        return inside

    def _put(self, cells, mat, shade, sep=False, base=3):
        """cells: [(x, y)]。shade: 'round' / 'flat' / 'lin:dx,dy' / int。"""
        cells = [(x, y) for x, y in cells if 0 <= x < N and 0 <= y < N]
        if not cells:
            return
        pid = self.parts
        self.parts += 1
        xs = np.array([c[0] for c in cells], float) + 0.5
        ys = np.array([c[1] for c in cells], float) + 0.5
        cx, cy = xs.mean(), ys.mean()
        rx = max(xs.max() - xs.min(), 1) / 2 + 0.5
        ry = max(ys.max() - ys.min(), 1) / 2 + 0.5
        cellset = set(cells)
        for (x, y) in cells:
            if isinstance(shade, int):
                t = shade
            elif shade == 'flat':
                t = base
            else:
                if shade in ('round', 'soft'):
                    v = np.array([(x + 0.5 - cx) / rx, (y + 0.5 - cy) / ry]) * (0.55 if shade == 'soft' else 1.0)
                else:   # lin:dx,dy
                    dx, dy = (float(s) for s in shade[4:].split(','))
                    d = np.array([dx, dy]) / math.hypot(dx, dy)
                    v = -d * (((x + 0.5 - cx) * d[0] + (y + 0.5 - cy) * d[1]) / max(rx, ry)) * -1
                l = -(v @ LIGHT)          # 光の方を向くほど +
                t = base + int(round(np.clip(l, -1.2, 1.2) * 1.4))
                # 右下の縁は一段暗く、左上の縁の内側は一段明るく
                if (x + 1, y) not in cellset or (x, y + 1) not in cellset:
                    if l < 0.2:
                        t -= 1
                if ((x - 1, y) not in cellset or (x, y - 1) not in cellset) and l > 0.1:
                    t += 1
            t = int(np.clip(t, 1, 5))
            if sep and ((x + 1, y) not in cellset or (x - 1, y) not in cellset or (x, y + 1) not in cellset or (x, y - 1) not in cellset):
                t = 0
            self.mat[y][x] = mat
            self.tone[y, x] = t
            self.part[y, x] = pid

    def poly(self, pts, mat, shade='round', sep=False, base=3):
        cells = [(x, y) for y in range(N) for x in range(N) if self._inside_poly(pts, x, y)]
        self._put(cells, mat, shade, sep, base)
        return self

    def bar(self, x0, y0, x1, y1, half, mat, shade='round', sep=False, base=3, taper=1.0):
        """(x0,y0)→(x1,y1) の太さ 2×half の帯(taper < 1 で先が細い)。"""
        dx, dy = x1 - x0, y1 - y0
        L = math.hypot(dx, dy)
        nx, ny = -dy / L, dx / L
        pts = [(x0 + nx * half, y0 + ny * half), (x1 + nx * half * taper, y1 + ny * half * taper),
               (x1 - nx * half * taper, y1 - ny * half * taper), (x0 - nx * half, y0 - ny * half)]
        return self.poly(pts, mat, shade, sep, base)

    def leaf(self, x0, y0, x1, y1, half, mat, shade='round', sep=False, base=3, at=0.45):
        """木の葉・穂先の形(両端が尖る。at = 一番太い所の位置)。"""
        dx, dy = x1 - x0, y1 - y0
        L = math.hypot(dx, dy)
        nx, ny = -dy / L, dx / L
        mx, my = x0 + dx * at, y0 + dy * at
        pts = [(x0, y0), (mx + nx * half, my + ny * half), (x1, y1), (mx - nx * half, my - ny * half)]
        return self.poly(pts, mat, shade, sep, base)

    def hole(self, cx, cy, rx, ry):
        """楕円の穴を開ける。"""
        for y in range(N):
            for x in range(N):
                if ((x + 0.5 - cx) / rx) ** 2 + ((y + 0.5 - cy) / ry) ** 2 <= 1.0:
                    self.mat[y][x] = None
                    self.tone[y, x] = 0
        return self

    def ellipse(self, cx, cy, rx, ry, mat, shade='round', sep=False, base=3):
        cells = [(x, y) for y in range(N) for x in range(N) if ((x + 0.5 - cx) / rx) ** 2 + ((y + 0.5 - cy) / ry) ** 2 <= 1.0]
        self._put(cells, mat, shade, sep, base)
        return self

    def rect(self, x0, y0, x1, y1, mat, shade='round', sep=False, base=3):
        cells = [(x, y) for y in range(y0, y1 + 1) for x in range(x0, x1 + 1)]
        self._put(cells, mat, shade, sep, base)
        return self

    def cells(self, cells, mat, shade='flat', sep=False, base=3):
        self._put(list(cells), mat, shade, sep, base)
        return self

    def line(self, pts, mat, tone=3, width=1):
        """折れ線(1px か 2px)。tone は段の数、'lin' で線の向きに沿って明るく。"""
        out = []
        pts = [(int(round(x)), int(round(y))) for x, y in pts]
        for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
            n = max(abs(x1 - x0), abs(y1 - y0), 1)
            for k in range(n + 1):
                x = round(x0 + (x1 - x0) * k / n)
                y = round(y0 + (y1 - y0) * k / n)
                out.append((x, y))
                if width == 2:
                    out.append((x + 1, y))
        seen = []
        for c in out:
            if c not in seen:
                seen.append(c)
        self._put(seen, mat, tone if isinstance(tone, (int, str)) else 3)
        return self

    def px(self, x, y, mat, tone):
        self.mat[y][x] = mat
        self.tone[y, x] = tone
        return self

    def spec(self, x, y):
        """光の点(最も明るい段より明るい)。"""
        if self.mat[y][x]:
            self.tone[y, x] = 6
        return self

    def dark(self, cells):
        """部品の間の暗い線(その画素の素材の縁の色)。"""
        for x, y in cells:
            if self.mat[y][x]:
                self.tone[y, x] = 0
        return self

    # ---- 仕上げ
    def render(self, rim=True, steps=None):
        h = w = N
        filled = np.array([[self.mat[y][x] is not None for x in range(w)] for y in range(h)])
        # 外形の外側の縁: 隣の素材の最も暗い段
        omat = [[None] * w for _ in range(h)]
        for y in range(h):
            for x in range(w):
                if filled[y, x]:
                    continue
                cnt = {}
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    xx, yy = x + dx, y + dy
                    if 0 <= xx < w and 0 <= yy < h and filled[yy, xx]:
                        cnt[self.mat[yy][xx]] = cnt.get(self.mat[yy][xx], 0) + 1
                if cnt:
                    omat[y][x] = max(cnt, key=cnt.get)
        shape = filled | np.array([[omat[y][x] is not None for x in range(w)] for y in range(h)])

        def color(m, t):
            r = ramp(m)
            if t >= 6:
                c = r[5].astype(int)
                return tuple(int(v) for v in np.clip(c + (255 - c) * 2 // 3, 0, 255))
            return tuple(int(v) for v in r[t])

        def img(maxtone, base_only=False, outline=True, spec=False, gray=None):
            a = np.zeros((h, w, 4), np.uint8)
            for y in range(h):
                for x in range(w):
                    if gray is not None and shape[y, x]:
                        a[y, x] = gray + (255,)
                        continue
                    if filled[y, x]:
                        t = self.tone[y, x]
                        if base_only:
                            t = 3 if t > 0 else (0 if outline else 3)
                        elif t == 6 and not spec:
                            t = 5
                        t = min(t, maxtone) if t > 0 else (0 if outline else min(3, maxtone))
                        if t == 0 and not outline:
                            t = 3
                        a[y, x] = color(self.mat[y][x], t) + (255,)
                    elif omat[y][x] is not None and outline:
                        a[y, x] = color(omat[y][x], 0) + (255,)
            return a

        final = img(6, spec=True)
        if rim:
            for y in range(h):
                for x in range(w):
                    if shape[y, x]:
                        continue
                    if any(0 <= x + dx < w and 0 <= y + dy < h and shape[y + dy, x + dx] for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                        final[y, x] = RIM + (255,)
        if steps is not None:
            steps.append(img(6, gray=(196, 196, 200)))                          # 1 外形
            steps.append(img(6, gray=(128, 128, 134)))                          # 2 灰
            steps.append(img(3, base_only=True, outline=False))                 # 3 地の色
            steps.append(img(3, base_only=True))                                # 4 縁取り
            steps.append(img(3))                                                # 5 面の陰影
            steps.append(img(4))                                                # 6 明るい面
            steps.append(img(5))                                                # 7 細部
            steps.append(img(6, spec=True))                                     # 8 光の点
            steps.append(final)                                                 # 9 外の縁
            for i, s in enumerate(steps):
                steps[i] = Image.fromarray(s, 'RGBA')
        return Image.fromarray(final, 'RGBA')


# ======================================================================
# 絵。ART[名前] = (描く関数, 手に持つ物か)
ART = {}


def art(name, handheld=False):
    def deco(fn):
        ART[name] = (fn, handheld)
        return fn
    return deco


# ---- 武器・防具 -------------------------------------------------------
@art('sword', True)
def _sword(c):
    # 刃(右上の切っ先から左下へ。光る筋と影の側)、短い金の鍔、革の柄、丸い柄頭
    c.bar(14.6, 1.4, 6.6, 9.4, 1.25, 'steel', 'soft', taper=0.55)
    c.line([(13, 2), (7, 8)], 'steel', 5)
    c.line([(14, 3), (8, 9)], 'steel', 2)
    c.bar(3.2, 7.2, 8.8, 12.8, 1.05, 'gold', 'round')
    c.dark([(5, 9), (6, 10)])
    c.bar(5.4, 10.6, 2.8, 13.2, 0.85, 'leather', 'round')
    c.ellipse(2.2, 13.8, 1.4, 1.4, 'gold', 'round')
    c.spec(13, 2)


@art('dagger', True)
def _dagger(c):
    c.bar(13.4, 2.6, 7.6, 8.4, 1.15, 'steel', 'soft', taper=0.45)
    c.line([(12, 3), (8, 7)], 'steel', 5)
    c.bar(4.8, 7.4, 8.6, 11.2, 0.95, 'brass', 'round')
    c.bar(6.0, 10.0, 3.6, 12.4, 0.85, 'darkwood', 'round')
    c.ellipse(3.0, 13.0, 1.3, 1.3, 'brass', 'round')
    c.spec(12, 3)


@art('spear', True)
def _spear(c):
    # 長い柄と、木の葉の形の大きな穂先、留めの金具
    c.bar(1.2, 14.8, 9.6, 6.4, 0.85, 'wood', 'round')
    c.leaf(8.2, 7.8, 15.2, 0.8, 2.2, 'steel', 'soft', at=0.4)
    c.line([(10, 5), (13, 2)], 'steel', 5)
    c.bar(7.4, 7.0, 9.0, 8.6, 1.1, 'brass', 'round', sep=True)
    c.spec(11, 4)


@art('staff', True)
def _staff(c):
    # 曲がった木の杖と、先の枝に抱えた青い宝珠
    c.bar(1.2, 14.8, 9.4, 6.6, 0.85, 'darkwood', 'round')
    c.line([(9, 6), (9, 4), (10, 2)], 'darkwood', 3)
    c.line([(10, 7), (12, 7), (14, 6)], 'darkwood', 2)
    c.ellipse(12.0, 4.0, 2.6, 2.6, 'sapphire', 'round')
    c.spec(11, 3)


@art('shield', True)
def _shield(c):
    # 上が平らで下が尖る盾。銀の縁、青い面、金の十字
    c.poly([(1.6, 1.4), (14.4, 1.4), (14.4, 8.0), (8.0, 15.0), (1.6, 8.0)], 'silver', 'round')
    c.poly([(3.0, 2.8), (13.0, 2.8), (13.0, 7.6), (8.0, 13.2), (3.0, 7.6)], 'cloth_blue', 'soft')
    c.rect(7, 4, 8, 11, 'gold', 'soft', sep=False, base=4)
    c.rect(5, 6, 10, 7, 'gold', 'soft', base=4)
    c.dark([(8, 8), (8, 9), (8, 10), (9, 7), (10, 7)])
    c.spec(3, 2)


@art('ring')
def _ring(c):
    # 少し上から見た金の指輪(太い輪と大きな穴)と、上に立てた赤い石
    c.ellipse(8.0, 9.8, 6.4, 5.2, 'gold', 'round')
    c.hole(8.0, 9.6, 4.0, 3.0)
    c.rect(6, 3, 9, 5, 'gold', 'round')
    c.ellipse(8.0, 3.4, 2.4, 2.2, 'ruby', 'round')
    c.spec(7, 2)
    c.spec(4, 7)


@art('necklace')
def _necklace(c):
    # 上で開いた鎖(輪の粒)と、下の涙の形の宝石
    for i, (x, y) in enumerate([(3, 1), (3, 2), (3, 3), (4, 4), (4, 5), (5, 6), (5, 7), (6, 8),
                                (12, 1), (12, 2), (12, 3), (11, 4), (11, 5), (10, 6), (10, 7), (9, 8)]):
        c.px(x, y, 'gold', 4 if i % 2 == 0 else 2)
    c.leaf(7.5, 8.2, 7.5, 15.4, 2.6, 'sapphire', 'round', at=0.55)
    c.cells([(7, 8), (8, 8)], 'gold', 4)
    c.spec(6, 10)


@art('bracelet')
def _bracelet(c):
    # 少し上から見た金の腕輪(手前が厚い輪)と、正面の大きな緑の石と左右の小さな石
    c.ellipse(8.0, 8.6, 7.2, 5.4, 'brass', 'round')
    c.hole(8.0, 7.2, 5.0, 3.0)
    c.ellipse(8.0, 12.2, 1.8, 1.6, 'emerald', 'round')
    c.cells([(4, 11), (12, 11)], 'emerald', 3)
    c.spec(3, 6)
    c.spec(7, 12)


# ---- 本・巻物・道具 -----------------------------------------------------
@art('travel_scroll')
def _scroll(c):
    # 斜めの紙と、下の巻いた筒、赤い紐
    c.poly([(5.6, 1.4), (14.4, 1.4), (11.8, 10.6), (3.0, 10.6)], 'paper', 'soft')
    c.bar(1.4, 12.0, 12.6, 12.0, 1.9, 'paper', 'lin:0,1')
    c.ellipse(1.8, 12.0, 1.2, 1.9, 'paper', 'flat', base=2)
    c.ellipse(1.8, 12.0, 0.6, 0.9, 'darkwood', 'flat', base=1)
    c.dark([(3, 10), (4, 10), (5, 10), (6, 10), (7, 10), (8, 10), (9, 10), (10, 10), (11, 10)])
    c.rect(7, 9, 8, 14, 'cloth_red', 'round')
    c.line([(6, 4), (11, 4)], 'paper', 2)
    c.line([(5, 6), (10, 6)], 'paper', 2)
    c.spec(13, 2)


@art('skill_book')
def _book(c):
    # 少し斜めの本: 厚い青い表紙、右と下の小口の紙、背、金の紋
    c.poly([(12.0, 2.6), (14.4, 3.8), (14.4, 14.6), (12.0, 13.4)], 'paper', 'lin:1,0')
    c.poly([(2.0, 13.4), (12.0, 13.4), (14.4, 14.6), (4.4, 14.6)], 'paper', 'flat', base=2)
    c.poly([(2.0, 1.4), (12.2, 1.4), (12.2, 13.4), (2.0, 13.4)], 'cloth_blue', 'soft')
    c.rect(2, 1, 3, 13, 'cloth_blue', 'flat', base=2)
    c.dark([(4, y) for y in range(2, 13)])
    c.ellipse(8.2, 7.2, 2.6, 2.6, 'gold', 'round')
    c.ellipse(8.2, 7.2, 1.0, 1.0, 'cloth_blue', 'flat', base=2)
    c.spec(6, 2)


# ---- 牙・毛皮・結晶 -----------------------------------------------------
@art('wolf_fang')
def _wolf_fang(c):
    # 根元の太い弓なりの牙(左上が根元、右下へ曲がって尖る)
    c.poly([(3.0, 2.4), (7.6, 2.4), (8.8, 5.2), (10.4, 8.8), (13.6, 14.2), (11.0, 13.0), (6.4, 9.4), (3.6, 5.6)], 'ivory', 'round')
    c.poly([(2.4, 1.2), (8.0, 1.2), (7.6, 3.6), (3.0, 3.8)], 'horn', 'round', sep=True)
    c.spec(5, 5)


@art('leopard_pelt')
def _pelt(c):
    # 広げた毛皮: 胴と四つ脚の角、頭の側の切れ込み、斑(毛の暗い段の塊)
    c.poly([(4.0, 2.6), (6.4, 2.6), (8.0, 1.2), (9.6, 2.6), (12.0, 2.6), (14.6, 1.0), (13.4, 5.0), (13.4, 10.6), (15.0, 14.6),
            (11.6, 12.8), (4.4, 12.8), (1.0, 14.6), (2.6, 10.6), (2.6, 5.0), (1.4, 1.0)], 'fur_tan', 'soft')
    for x, y in [(5, 5), (9, 4), (11, 7), (7, 8), (4, 9), (10, 10), (7, 11)]:
        c.cells([(x, y), (x + 1, y), (x, y + 1)], 'fur_tan', 1)


def crystal(c, bx, by, deg, length, half, mat, sep=True):
    """根元 (bx,by) から角度 deg(0 = 真上、+ = 右へ)に伸びる六角の結晶。左の面が明るく、右の面が暗い。"""
    a = math.radians(deg)
    ux, uy = math.sin(a), -math.cos(a)      # 伸びる向き
    nx, ny = -uy, ux                        # 右向き
    tip = (bx + ux * length, by + uy * length)
    sh = length - half * 1.3
    pts = [(bx - nx * half, by - ny * half), (bx + nx * half, by + ny * half),
           (bx + nx * half + ux * sh, by + ny * half + uy * sh), tip, (bx - nx * half + ux * sh, by - ny * half + uy * sh)]
    c.poly(pts, mat, 'lin:1,0', sep=sep)
    # 稜線(真ん中)から右を暗く、左の縁に光
    for k in range(1, int(length) - 1):
        x, y = bx + ux * k + nx * 0.4, by + uy * k + ny * 0.4
        xi, yi = int(x), int(y)
        if 0 <= xi < N and 0 <= yi < N and c.mat[yi][xi] == mat:
            c.tone[yi, xi] = max(2, c.tone[yi, xi] - 1)
        x, y = bx + ux * k - nx * (half - 1.0), by + uy * k - ny * (half - 1.0)
        xi, yi = int(x), int(y)
        if 0 <= xi < N and 0 <= yi < N and c.mat[yi][xi] == mat and c.tone[yi, xi] > 0:
            c.tone[yi, xi] = 5


@art('frost_crystal')
def _frost_crystal(c):
    # 斜めに伸びる 2 本と、手前のまっすぐな大きな 1 本(根元は一つの塊)
    crystal(c, 5.0, 14.6, -32, 10.0, 2.0, 'ice')
    crystal(c, 11.0, 14.6, 30, 10.0, 2.0, 'ice')
    crystal(c, 8.0, 15.4, 0, 14.6, 2.8, 'ice', sep=False)
    c.spec(7, 3)


@art('old_coin')
def _old_coin(c):
    # 厚みの見える古い金貨: 右下の縁の厚み、表の円、刻印の輪と星
    c.ellipse(8.8, 9.0, 6.2, 6.2, 'gold', 'flat', base=1)
    c.ellipse(8.0, 8.0, 6.2, 6.2, 'gold', 'round')
    c.ellipse(8.0, 8.0, 4.2, 4.2, 'gold', 'flat', base=3)
    c.cells([(7, 5), (8, 5), (5, 7), (10, 7), (5, 8), (10, 8), (7, 10), (8, 10)], 'gold', 2)
    c.cells([(7, 7), (8, 7), (7, 8), (8, 8)], 'gold', 4)
    c.spec(5, 3)


@art('heat_orb')
def _heat_orb(c):
    c.ellipse(8.0, 8.0, 6.2, 6.2, 'fire', 'round')
    c.ellipse(7.0, 7.0, 3.2, 3.2, 'sun', 'round')
    c.spec(6, 5)


@art('spider_silk')
def _silk(c):
    # 糸の玉: 白い球に、交差して巻いた筋(暗い段)、垂れた一本の糸
    c.ellipse(7.4, 7.6, 6.0, 6.0, 'web', 'round')
    for pts in [[(2, 6), (7, 3), (12, 4)], [(2, 10), (7, 6), (13, 7)], [(4, 12), (9, 9), (13, 10)], [(4, 3), (6, 8), (10, 12)]]:
        c.line(pts, 'web', 1)
    c.line([(12, 12), (13, 14), (15, 15)], 'web', 4)
    c.spec(4, 4)


@art('marsh_herb')
def _herb(c):
    # 束ねた薬草: 3 枚の尖った葉と茎、根元の赤い紐
    c.line([(7, 15), (7, 8)], 'leaf', 2)
    c.line([(8, 15), (8, 8)], 'leaf', 3)
    c.leaf(7.0, 10.0, 1.0, 2.0, 2.0, 'leaf', 'round', sep=True)
    c.leaf(9.0, 10.0, 15.0, 2.0, 2.0, 'leaf', 'round', sep=True)
    c.leaf(7.8, 9.6, 7.8, 0.4, 2.2, 'leaf', 'round', sep=True)
    c.rect(6, 11, 9, 12, 'cloth_red', 'round')


# ---- 薬瓶(守りの薬) -----------------------------------------------------
def _flask(c, liquid):
    # 丸い瓶: 首とコルク、ガラスの胴、中の液
    c.rect(6, 1, 9, 2, 'wood', 'round')
    c.rect(6, 3, 9, 4, 'glass', 'flat', base=3)
    c.ellipse(8.0, 10.0, 5.6, 5.4, 'glass', 'round')
    c.ellipse(8.0, 10.6, 4.4, 4.0, liquid, 'round')
    c.cells([(5, 7), (5, 8), (6, 6)], 'glass', 5)
    c.spec(6, 8)


@art('ward_poison')
def _ward_poison(c):
    _flask(c, 'green_liquid')


@art('ward_bleed')
def _ward_bleed(c):
    _flask(c, 'red_liquid')


@art('ward_stun')
def _ward_stun(c):
    _flask(c, 'yellow_liquid')


# ---- 共通の形 -----------------------------------------------------------
def fang(c, mat, root_mat=None, big=1.0, curve=1.0, flip=False):
    """弓なりの牙(左上が根元、右下へ曲がって尖る)。"""
    def X(x):
        return 15 - x if flip else x
    k = big
    pts = [(3.0, 2.4), (3.0 + 4.8 * k, 2.4), (4.0 + 5.0 * k, 5.2), (5.0 + 5.4 * k, 8.8 + 0.4 * curve), (13.8, 14.2), (11.0, 13.2 - curve),
           (3.0 + 3.6 * k, 9.4), (3.6, 5.6)]
    c.poly([(X(x), y) for x, y in pts], mat, 'round')
    if root_mat:
        c.poly([(X(x), y) for x, y in [(2.4, 1.2), (3.0 + 5.0 * k, 1.2), (2.8 + 4.6 * k, 3.6), (3.0, 3.8)]], root_mat, 'round', sep=True)
    c.spec(X(5), 5)


def coin(c, mat, mark=None, hole=False):
    c.ellipse(8.8, 9.0, 6.2, 6.2, mat, 'flat', base=1)
    c.ellipse(8.0, 8.0, 6.2, 6.2, mat, 'round')
    c.ellipse(8.0, 8.0, 4.2, 4.2, mat, 'flat', base=3)
    if hole:
        c.hole(8.0, 8.0, 1.6, 1.6)
        c.cells([(6, 6), (9, 6), (6, 9), (9, 9)], mat, 2)
    elif mark:
        c.cells(mark, mat, 2)
    c.spec(5, 3)


def orb(c, mat, inner=None, glow=True):
    c.ellipse(8.0, 8.0, 6.2, 6.2, mat, 'round')
    if inner:
        c.ellipse(7.0, 7.0, 3.2, 3.2, inner, 'round')
    c.spec(6, 5)


def ore(c, rock, vein):
    """ごつごつした石の塊と、光る鉱脈の粒。"""
    c.poly([(2.0, 7.0), (4.0, 3.0), (8.0, 2.0), (12.0, 3.4), (14.4, 7.4), (13.4, 12.4), (9.0, 14.4), (4.0, 13.6), (1.6, 10.4)], rock, 'round')
    c.dark([(7, 5), (8, 6), (6, 9), (10, 10), (11, 6)])
    for x, y in [(5, 5), (9, 4), (11, 8), (6, 10), (9, 11), (4, 8)]:
        c.px(x, y, vein, 4)
        c.px(x + 1, y + 1, vein, 2)
    c.spec(5, 5)


def plank(c, mat, nails=True, broken=True):
    """斜めの板切れ(木目の筋、割れた端、釘)。"""
    pts = [(1.6, 10.4), (10.4, 1.6), (14.4, 5.6), (12.0, 7.0), (13.0, 8.0), (5.6, 14.4)]
    if not broken:
        pts = [(1.6, 10.4), (10.4, 1.6), (14.4, 5.6), (5.6, 14.4)]
    c.poly(pts, mat, 'soft')
    c.line([(4, 10), (10, 4)], mat, 2)
    c.line([(6, 11), (11, 6)], mat, 2)
    if nails:
        c.px(4, 11, 'iron', 4)
        c.px(11, 4, 'iron', 4)


def pelt(c, mat, spots=None, tuft=False):
    c.poly([(4.0, 2.6), (6.4, 2.6), (8.0, 1.2), (9.6, 2.6), (12.0, 2.6), (14.6, 1.0), (13.4, 5.0), (13.4, 10.6), (15.0, 14.6),
            (11.6, 12.8), (4.4, 12.8), (1.0, 14.6), (2.6, 10.6), (2.6, 5.0), (1.4, 1.0)], mat, 'soft')
    for x, y in (spots or []):
        c.cells([(x, y), (x + 1, y), (x, y + 1)], spots and mat, 1)
    if tuft:
        for x, y in [(5, 6), (8, 5), (10, 8), (6, 10), (9, 11)]:
            c.line([(x, y), (x + 1, y - 1)], mat, 5)


def bell(c, mat, clapper=True, rope=None):
    c.poly([(5.0, 4.0), (11.0, 4.0), (12.0, 9.0), (14.4, 12.6), (1.6, 12.6), (4.0, 9.0)], mat, 'round')
    c.rect(7, 2, 8, 3, mat, 'round')
    c.line([(2, 12), (13, 12)], mat, 2)
    if clapper:
        c.ellipse(8.0, 14.0, 1.4, 1.2, mat, 'flat', base=2)
    if rope:
        c.line([(7, 0), (8, 1)], rope, 3)
    c.spec(6, 6)


def shard(c, mat, pts, facets=()):
    c.poly(pts, mat, 'lin:1,1')
    for a, b in facets:
        c.line([a, b], mat, 5)
    c.spec(int(pts[0][0]) + 1, int(pts[0][1]) + 1)


# ---- 防具 ---------------------------------------------------------------
@art('armor')
def _armor(c):
    # 胴鎧: 肩当て、胸の板、腰の帯
    c.poly([(3.0, 2.0), (6.0, 1.4), (8.0, 3.0), (10.0, 1.4), (13.0, 2.0), (14.6, 6.0), (12.4, 7.0), (12.4, 14.4), (3.6, 14.4), (3.6, 7.0), (1.4, 6.0)],
           'steel', 'soft')
    c.poly([(1.4, 2.8), (4.6, 1.6), (4.6, 6.4), (1.4, 6.4)], 'steel', 'round', sep=True)
    c.poly([(11.4, 1.6), (14.6, 2.8), (14.6, 6.4), (11.4, 6.4)], 'steel', 'round', sep=True)
    c.rect(4, 11, 11, 12, 'leather', 'round')
    c.px(8, 11, 'gold', 4)
    c.line([(8, 4), (8, 10)], 'steel', 2)
    c.spec(6, 4)


@art('helm')
def _helm(c):
    # 兜: 丸い鉢と頂の飾り、横の目の隙間、鼻当て、首の垂れ
    c.ellipse(8.0, 7.6, 6.2, 6.4, 'steel', 'round')
    c.rect(2, 8, 13, 13, 'steel', 'lin:1,0')
    c.hole(8.0, 13.8, 2.6, 2.2)
    c.rect(3, 8, 12, 8, 'black', 'flat', base=1)
    c.rect(7, 8, 8, 11, 'steel', 'flat', base=4)
    c.line([(8, 1), (8, 5)], 'cloth_red', 3, width=2)
    c.spec(5, 4)


@art('greaves')
def _greaves(c):
    # 脚甲: 腰の帯、膝で少し開いた左右の脚、丸い膝当て
    c.rect(2, 1, 13, 3, 'leather', 'round')
    c.poly([(2.4, 3.6), (7.0, 3.6), (6.6, 14.6), (3.0, 14.6), (1.6, 9.0)], 'steel', 'lin:1,0')
    c.poly([(9.0, 3.6), (13.6, 3.6), (14.4, 9.0), (13.0, 14.6), (9.4, 14.6)], 'steel', 'lin:1,0', sep=True)
    c.ellipse(4.4, 8.6, 1.8, 1.8, 'steel', 'round')
    c.ellipse(11.6, 8.6, 1.8, 1.8, 'steel', 'round')
    c.px(8, 2, 'gold', 4)
    c.spec(3, 5)


@art('boots')
def _boots(c):
    # 横から見た一足の長靴(二つ重ねて奥と手前)
    def boot(dx, mat, sep):
        c.poly([(1.6 + dx, 2.0), (6.4 + dx, 2.0), (6.4 + dx, 9.4), (10.6 + dx, 10.6), (11.4 + dx, 13.6), (1.6 + dx, 13.6)], mat, 'soft', sep=sep)
        c.rect(int(1.6 + dx), 12, int(11 + dx), 13, 'darkwood', 'flat', base=2)
        c.rect(int(2 + dx), 2, int(6 + dx), 3, mat, 'flat', base=4)
    boot(3.0, 'leather', True)
    boot(0.0, 'leather', False)
    c.spec(3, 4)


# ---- 牙・角・爪 ---------------------------------------------------------
@art('frost_fang')
def _frost_fang(c):
    fang(c, 'petal_ice', 'ice')


@art('glass_fang')
def _glass_fang(c):
    fang(c, 'sand_glass', 'clay', curve=1.4)


@art('king_fang')
def _king_fang(c):
    fang(c, 'ivory', 'gold', big=1.25)


@art('worm_fang')
def _worm_fang(c):
    fang(c, 'bluesteel', 'iron_dark', big=1.2, curve=2.0, flip=True)


@art('wind_fang')
def _wind_fang(c):
    fang(c, 'wind', 'teal', curve=0.6)


@art('quartz_tusk')
def _quartz_tusk(c):
    # 大きく反った石英の牙(右上へ反る)
    c.poly([(1.4, 14.6), (2.0, 10.6), (5.0, 7.0), (9.6, 4.0), (15.0, 1.4), (12.0, 5.0), (8.0, 9.0), (4.6, 13.0), (3.4, 14.6)], 'quartz', 'round')
    c.line([(3, 12), (7, 8), (12, 4)], 'quartz', 5)
    c.rect(1, 13, 3, 15, 'stone', 'round')
    c.spec(11, 3)


@art('queen_claw')
def _queen_claw(c):
    # 女王の氷爪: 毛の付いた指の付け根から伸びる、大きく曲がった 3 本の氷の爪
    c.ellipse(5.0, 11.4, 4.4, 3.6, 'fur_gray', 'round')
    c.poly([(3.0, 9.0), (3.4, 4.0), (6.0, 1.0), (5.4, 5.0), (5.6, 9.0)], 'petal_ice', 'round', sep=True)
    c.poly([(5.6, 9.6), (8.0, 4.4), (12.4, 2.0), (9.6, 6.0), (8.4, 10.6)], 'petal_ice', 'round', sep=True)
    c.poly([(8.0, 11.6), (11.6, 8.6), (15.0, 8.0), (11.6, 11.0), (9.0, 13.6)], 'petal_ice', 'round', sep=True)
    c.spec(4, 5)


@art('deer_antler')
def _antler(c):
    # 枝分かれした鹿の角
    c.line([(3, 14), (5, 10), (6, 6), (5, 2)], 'horn', 3, width=2)
    c.line([(5, 10), (9, 8), (12, 4)], 'horn', 3, width=2)
    c.line([(6, 6), (9, 3)], 'horn', 4)
    c.line([(9, 8), (13, 9)], 'horn', 2)
    c.line([(12, 4), (13, 1)], 'horn', 4)
    c.rect(2, 13, 4, 15, 'darkwood', 'round')


@art('ibex_horn')
def _ibex_horn(c):
    # 節の並ぶ大きく反った角(氷)
    c.poly([(2.0, 14.6), (2.6, 8.0), (5.0, 3.6), (9.0, 1.4), (13.0, 2.2), (14.6, 5.4), (13.6, 9.0), (11.6, 6.0), (9.0, 5.0), (6.6, 6.8), (5.4, 10.0), (5.0, 14.6)],
           'petal_ice', 'round')
    for a, b in [((3, 10), (5, 10)), ((3, 7), (6, 6)), ((6, 4), (7, 6)), ((9, 2), (9, 5)), ((12, 3), (11, 5))]:
        c.line([a, b], 'petal_ice', 1)
    c.spec(4, 6)


@art('bison_crystal')
def _bison_crystal(c):
    # 結晶の角: 根元の骨と、伸びる 2 本の結晶
    c.rect(2, 12, 7, 14, 'bone', 'round')
    crystal(c, 4.0, 12.6, 20, 11.0, 2.2, 'amethyst')
    crystal(c, 8.0, 13.6, 52, 8.0, 1.8, 'amethyst')
    c.spec(6, 4)


@art('bee_stinger')
def _stinger(c):
    # 根元に縞の残る、黒く光る長い針
    c.leaf(2.0, 14.0, 14.6, 1.4, 2.2, 'black', 'round', at=0.25)
    c.line([(5, 9), (13, 2)], 'black', 5)
    c.ellipse(3.0, 13.0, 2.6, 2.4, 'yellow_liquid', 'round')
    c.dark([(2, 12), (3, 13), (4, 14)])
    c.spec(11, 3)


# ---- 結晶・欠片 ---------------------------------------------------------
@art('ape_ice')
def _ape_ice(c):
    # 大猿の背から剥がれた氷の板(ぎざぎざの縁)
    shard(c, 'ice', [(2.0, 4.0), (6.0, 1.4), (9.0, 3.0), (13.6, 2.0), (14.6, 7.0), (12.4, 9.0), (13.6, 13.6), (8.0, 14.6), (5.0, 12.0), (1.4, 12.6)],
          [((4, 4), (7, 3)), ((4, 6), (5, 10))])
    c.dark([(8, 6), (9, 7), (10, 8), (9, 10)])


@art('king_ice')
def _king_ice(c):
    crystal(c, 3.0, 14.6, -20, 11.0, 2.0, 'bluesteel')
    crystal(c, 12.0, 14.6, 25, 10.0, 2.0, 'bluesteel')
    crystal(c, 8.0, 15.4, 0, 14.6, 3.0, 'ice', sep=False)
    c.spec(7, 3)


@art('salt_crystal')
def _salt(c):
    # 立方体の塩の結晶が重なった塊
    def cube(x, y, s, sep):
        c.poly([(x, y + s * 0.4), (x + s * 0.5, y), (x + s, y + s * 0.4), (x + s, y + s), (x + s * 0.5, y + s * 1.3), (x, y + s)], 'salt', 'round', sep=sep)
        c.line([(x + s * 0.5, y + s * 0.8), (x + s * 0.5, y + s * 1.2)], 'salt', 2)
    cube(1.0, 6.0, 6.0, True)
    cube(8.0, 5.0, 6.0, True)
    cube(4.0, 1.0, 8.0, False)
    c.spec(6, 4)


@art('chief_shard')
def _chief_shard(c):
    crystal(c, 8.0, 15.0, 18, 14.4, 3.2, 'wind', sep=False)
    c.spec(8, 3)


@art('wish_shard')
def _wish_shard(c):
    # 星の光を宿した金色の欠片
    shard(c, 'sun', [(5.0, 1.4), (11.6, 3.0), (14.6, 9.0), (9.0, 14.6), (3.0, 12.0), (1.6, 6.0)], [((5, 3), (3, 7)), ((7, 4), (11, 5))])
    c.cells([(8, 7), (7, 8), (9, 8), (8, 9)], 'white', 5)


@art('seal_key_shard')
def _seal_shard(c):
    # 封印の鍵の欠片: 斜めに割れた鍵の頭(輪)と、割れ口、刻まれた紋の光
    c.poly([(2.0, 4.0), (6.0, 1.4), (11.0, 2.4), (14.0, 6.0), (10.0, 8.0), (12.0, 10.0), (7.0, 14.6), (2.6, 11.0), (1.4, 7.0)], 'brass', 'round')
    c.hole(6.6, 7.4, 2.0, 2.0)
    c.dark([(10, 8), (11, 9), (11, 10)])
    c.cells([(4, 4), (8, 3), (10, 5)], 'teal', 4)
    c.spec(4, 3)


@art('vessel_shard')
def _vessel_shard(c):
    # 素焼きの器のかけら(曲がった面、縁の筋、模様)
    c.poly([(1.6, 4.0), (10.0, 1.6), (14.6, 6.0), (12.0, 10.0), (13.6, 14.4), (6.0, 13.0), (3.0, 9.6)], 'clay', 'lin:1,0')
    c.line([(2, 4), (10, 2)], 'clay', 5)
    c.line([(4, 8), (11, 6)], 'teal', 3)
    c.line([(5, 10), (11, 9)], 'clay', 2)


@art('mourning_jet')
def _jet(c):
    # 黒く磨かれた涙形の石
    c.leaf(8.0, 1.0, 8.0, 15.2, 5.0, 'jet', 'round', at=0.62)
    c.cells([(6, 7), (5, 8), (5, 9)], 'jet', 5)
    c.spec(6, 7)


@art('enhance_stone')
def _enhance(c):
    # 強化石: 青い石の塊に光の筋
    c.poly([(3.0, 4.0), (8.0, 1.4), (13.0, 4.0), (14.6, 10.0), (9.0, 14.6), (3.0, 13.0), (1.4, 8.0)], 'sapphire', 'round')
    c.line([(8, 2), (8, 8), (13, 10)], 'sapphire', 5)
    c.line([(8, 8), (3, 12)], 'sapphire', 2)
    c.spec(5, 4)


# ---- 硬貨・印 -----------------------------------------------------------
@art('buyer_coin')
def _buyer_coin(c):
    coin(c, 'silver', mark=[(7, 5), (8, 5), (7, 6), (6, 7), (7, 7), (8, 7), (9, 7), (7, 8), (7, 9), (8, 10)])


@art('ferry_coin')
def _ferry_coin(c):
    coin(c, 'ferry', hole=True)


@art('buyer_seal')
def _buyer_seal(c):
    # 印章: 木の握りと、下の金属の印面
    c.ellipse(8.0, 3.6, 3.0, 2.8, 'darkwood', 'round')
    c.rect(6, 5, 9, 9, 'darkwood', 'lin:1,0')
    c.poly([(3.0, 10.0), (13.0, 10.0), (14.0, 14.6), (2.0, 14.6)], 'brass', 'round')
    c.line([(4, 12), (11, 12)], 'brass', 2)
    c.spec(7, 2)


@art('coin_mold')
def _coin_mold(c):
    # 硬貨の鋳型: 四角い粘土の板に丸い窪み 2 つ
    c.poly([(1.4, 3.0), (14.6, 3.0), (14.6, 13.0), (1.4, 13.0)], 'clay', 'soft')
    c.rect(1, 12, 14, 13, 'clay', 'flat', base=1)
    for cx in (5.0, 11.0):
        c.ellipse(cx, 7.6, 2.4, 2.4, 'clay', 'flat', base=1)
        c.cells([(int(cx) - 1, 6)], 'clay', 4)
    c.spec(2, 4)


@art('arena_mark')
def _arena_mark(c):
    # 闘技場の印: 月桂の輪の中に交差した 2 本の剣
    c.ellipse(8.0, 8.0, 6.6, 6.6, 'leaf', 'round')
    c.hole(8.0, 8.0, 4.4, 4.4)
    c.hole(8.0, 1.0, 1.6, 1.2)
    c.line([(4, 4), (12, 12)], 'steel', 5)
    c.line([(12, 4), (4, 12)], 'steel', 4)
    c.cells([(5, 11), (11, 11), (4, 12), (12, 12)], 'gold', 4)
    c.spec(3, 6)


@art('oath_crest')
def _oath_crest(c):
    # 錆びた誓いの紋章: 盾の形の金属板と錆
    c.poly([(2.0, 1.6), (14.0, 1.6), (14.0, 8.0), (8.0, 14.8), (2.0, 8.0)], 'iron', 'round')
    c.ellipse(8.0, 6.6, 2.6, 2.6, 'brass', 'round')
    for x, y in [(3, 9), (4, 10), (12, 3), (11, 9), (6, 12)]:
        c.px(x, y, 'rust', 3)
    c.spec(4, 3)


@art('warlord_badge')
def _warlord_badge(c):
    # 戦頭の鉄章: 角のある兜の形の黒い鉄の章と赤い石
    c.poly([(1.4, 2.0), (4.0, 5.0), (12.0, 5.0), (14.6, 2.0), (13.6, 8.0), (11.0, 14.4), (5.0, 14.4), (2.4, 8.0)], 'iron_dark', 'round')
    c.ellipse(8.0, 9.0, 1.8, 1.8, 'ruby', 'round')
    c.line([(5, 7), (11, 7)], 'iron_dark', 1)
    c.spec(4, 6)


# ---- 毛皮・羽・草 -------------------------------------------------------
@art('moss_pelt')
def _moss_pelt(c):
    pelt(c, 'moss_fur', tuft=True)


@art('mirage_fur')
def _mirage(c):
    # 陽炎の毛: ふわりと束ねた明るい毛の房(先が揺らぐ)
    c.leaf(3.0, 14.0, 13.0, 2.0, 4.0, 'mirage', 'round', at=0.4)
    for a, b in [((5, 11), (10, 4)), ((6, 12), (12, 5)), ((4, 10), (8, 4))]:
        c.line([a, b], 'mirage', 5)
    c.line([(12, 3), (14, 1)], 'mirage', 4)
    c.rect(2, 13, 4, 15, 'leather', 'round')


@art('golden_mane')
def _mane(c):
    # 金のたてがみ: 波打つ毛の束を紐で束ねた物
    c.poly([(2.0, 3.0), (6.0, 1.4), (9.0, 3.0), (12.0, 1.4), (14.6, 4.0), (13.0, 8.0), (14.6, 12.0), (10.0, 14.6), (6.0, 12.6), (2.0, 14.6), (3.0, 9.0)],
           'mane_gold', 'round')
    for pts in [[(4, 4), (6, 8), (5, 12)], [(8, 3), (9, 7), (8, 12)], [(12, 4), (11, 9), (12, 12)]]:
        c.line(pts, 'mane_gold', 2)
    c.rect(2, 7, 13, 8, 'cloth_red', 'round')


@art('fire_plume')
def _plume(c):
    # 火の羽: 炎の色の羽根(軸と羽枝、先が明るい)
    c.leaf(2.0, 14.6, 14.4, 1.4, 3.6, 'feather_red', 'round', at=0.55)
    c.line([(2, 14), (13, 2)], 'sun', 4)
    for k in range(4, 12, 2):
        c.line([(k, 15 - k), (k - 2, 13 - k)], 'feather_red', 2)
    c.cells([(12, 2), (13, 3), (11, 3)], 'sun', 5)


@art('frost_petal')
def _petal(c):
    # 霜の花弁: 一枚の大きな花びら(霜の縁)
    c.leaf(3.0, 14.0, 12.0, 1.4, 5.0, 'petal_ice', 'round', at=0.55)
    c.line([(3, 13), (10, 4)], 'petal_ice', 2)
    c.cells([(6, 5), (5, 7), (11, 7), (10, 10)], 'white', 5)


@art('drowned_weed')
def _drowned_weed(c):
    # 水草の束: 波打つ長い葉と、濡れた根元
    for pts in [[(5, 15), (3, 10), (5, 6), (3, 1)], [(7, 15), (8, 9), (6, 4), (8, 0)], [(9, 15), (12, 10), (10, 5), (13, 2)]]:
        c.line(pts, 'teal', 3, width=2)
    c.rect(4, 12, 10, 13, 'moss', 'round')


@art('cursed_straw')
def _straw(c):
    # 呪いの藁人形の藁: 束ねた藁と紫の呪い布
    for x in range(3, 13, 2):
        c.line([(x, 1), (x + 1, 14)], 'straw', 4 if x % 4 == 1 else 2, width=2)
    c.rect(2, 6, 13, 8, 'purple_cloth', 'round')
    c.px(7, 7, 'black', 2)


@art('heartwood')
def _heartwood(c):
    # 若木の芯: 年輪の見える丸太の輪切り(上の切り口と横の樹皮)と、芯の緑の光
    c.rect(2, 7, 13, 11, 'bark', 'lin:1,0')
    c.ellipse(8.0, 11.0, 6.4, 3.6, 'bark', 'round')
    c.ellipse(8.0, 7.0, 6.4, 3.6, 'wood', 'flat', base=4)
    c.ellipse(8.0, 7.0, 4.4, 2.4, 'wood', 'flat', base=3)
    c.ellipse(8.0, 7.0, 2.4, 1.2, 'wood', 'flat', base=4)
    c.cells([(7, 7), (8, 7)], 'emerald', 5)


@art('ancient_seed')
def _ancient_seed(c):
    # 古樹の種: 大きな殻の種と、殻の筋、芽の光
    c.leaf(8.0, 1.0, 8.0, 15.0, 5.6, 'bark', 'round', at=0.55)
    c.line([(8, 2), (8, 14)], 'bark', 2)
    c.cells([(8, 3), (7, 4)], 'emerald', 5)
    c.spec(6, 6)


@art('spirit_seed')
def _spirit_seed(c):
    c.leaf(8.0, 1.0, 8.0, 15.0, 5.0, 'crystal_teal', 'round', at=0.55)
    c.line([(8, 3), (8, 13)], 'crystal_teal', 5)
    c.spec(6, 6)


@art('spore_sac')
def _spore(c):
    # 胞子の袋: 膨らんだ袋と、粒の斑、口の結び
    c.ellipse(8.0, 9.4, 6.0, 5.4, 'spore', 'round')
    c.poly([(6.0, 2.0), (10.0, 2.0), (9.0, 5.0), (7.0, 5.0)], 'spore', 'round', sep=True)
    for x, y in [(5, 8), (9, 7), (11, 11), (6, 12), (8, 10)]:
        c.px(x, y, 'spore', 1)
    c.spec(5, 7)


@art('toad_eye')
def _toad_eye(c):
    c.ellipse(8.0, 8.0, 6.2, 6.0, 'yellow_eye', 'round')
    c.rect(7, 4, 8, 11, 'black', 'flat', base=1)
    c.ellipse(8.0, 8.0, 6.2, 6.0, 'toad', 'flat', base=2)
    c.ellipse(8.0, 8.0, 5.0, 4.8, 'yellow_eye', 'round')
    c.rect(7, 4, 8, 11, 'black', 'flat', base=1)
    c.spec(5, 5)


@art('peat_lump')
def _peat(c):
    c.poly([(2.0, 6.0), (5.0, 3.0), (11.0, 2.6), (14.4, 6.0), (13.6, 12.6), (8.0, 14.4), (2.6, 12.6)], 'peat', 'round')
    for x, y in [(5, 6), (9, 5), (11, 9), (6, 10), (8, 8)]:
        c.px(x, y, 'moss', 3)


@art('bog_iron_ore')
def _bog_ore(c):
    ore(c, 'peat', 'rust')


@art('frost_ore')
def _frost_ore(c):
    ore(c, 'stone', 'ice')


# ---- 板・木片 -----------------------------------------------------------
@art('coffin_plank')
def _coffin(c):
    plank(c, 'darkwood')


@art('boat_splinter')
def _boat(c):
    plank(c, 'ferry', nails=False)


@art('noct_skiff')
def _skiff(c):
    # 小舟: 横から見た細長い舟と、立てた櫂
    c.poly([(1.0, 8.6), (15.0, 8.6), (13.0, 12.6), (3.0, 12.6)], 'ferry', 'lin:0,1')
    c.line([(2, 9), (14, 9)], 'ferry', 5)
    c.line([(10, 1), (8, 11)], 'wood', 3)
    c.rect(9, 1, 10, 3, 'wood', 'round')


# ---- 鐘・灯り・核 -------------------------------------------------------
@art('funeral_bell')
def _funeral_bell(c):
    bell(c, 'brass', rope='cloth_red')


@art('bell_clapper')
def _clapper(c):
    # 鐘の舌: 太い棒の先の重い玉
    c.bar(4.0, 2.0, 9.0, 9.0, 1.1, 'iron', 'round')
    c.ellipse(10.6, 11.0, 3.6, 3.6, 'iron', 'round')
    c.ellipse(3.6, 2.0, 1.6, 1.6, 'iron', 'round')
    c.spec(9, 9)


@art('lantern_glass')
def _lantern(c):
    # 灯りの硝子: 鉄の枠の小さな灯籠(上の環、四角い硝子の中に火)
    c.ellipse(8.0, 1.8, 1.8, 1.4, 'iron_dark', 'round')
    c.hole(8.0, 1.8, 0.8, 0.6)
    c.poly([(4.0, 3.0), (12.0, 3.0), (13.0, 5.0), (3.0, 5.0)], 'iron_dark', 'round')
    c.rect(4, 5, 11, 12, 'lantern', 'round')
    c.ellipse(8.0, 9.0, 1.8, 2.6, 'fire', 'round')
    c.cells([(8, 9)], 'sun', 5)
    c.rect(3, 13, 12, 14, 'iron_dark', 'round')
    c.line([(7, 5), (7, 12)], 'iron_dark', 2)
    c.spec(5, 6)


@art('gale_core')
def _gale_core(c):
    orb(c, 'wind', 'white')
    c.line([(3, 9), (6, 11), (10, 11), (13, 8)], 'teal', 2)


@art('sun_core')
def _sun_core(c):
    orb(c, 'sun', 'white')


@art('wisp_ember')
def _wisp(c):
    # 迷い火の残り火: 揺れる小さな炎
    c.leaf(8.0, 1.0, 8.0, 15.0, 5.0, 'fire', 'round', at=0.7)
    c.leaf(8.0, 5.0, 8.0, 14.6, 2.8, 'sun', 'round', at=0.7)
    c.px(11, 3, 'fire', 4)
    c.px(4, 6, 'fire', 3)


@art('glass_fin')
def _glass_fin(c):
    # 砂ガラスの鰭: 筋の入った扇形の鰭
    c.poly([(2.0, 14.0), (3.0, 3.0), (8.0, 1.4), (14.6, 4.0), (10.0, 9.0)], 'sand_glass', 'soft')
    for a in [(4, 3), (8, 2), (12, 4)]:
        c.line([(3, 13), a], 'sand_glass', 2)
    c.spec(5, 4)


@art('wyvern_scale')
def _wyvern_scale(c):
    # 飛竜の氷鱗: 盾の形の厚い鱗と、中央の稜
    c.poly([(3.0, 2.0), (13.0, 2.0), (14.0, 8.0), (8.0, 15.0), (2.0, 8.0)], 'bluesteel', 'round')
    c.line([(8, 3), (8, 13)], 'bluesteel', 5)
    c.line([(9, 3), (9, 12)], 'bluesteel', 2)
    c.spec(5, 4)


@art('grudge_harpoon')
def _harpoon(c):
    # 恨みの銛先: 返しのある鉄の穂先と、縄
    c.poly([(14.6, 1.4), (10.0, 4.0), (12.0, 6.0)], 'iron', 'round')
    c.bar(11.0, 5.0, 4.0, 12.0, 1.0, 'iron', 'round')
    c.poly([(9.0, 5.0), (6.0, 4.0), (8.0, 7.0)], 'iron', 'round')
    c.poly([(11.0, 7.0), (12.0, 10.0), (9.0, 8.0)], 'iron', 'round')
    c.line([(4, 12), (2, 13), (3, 15)], 'leather', 3)
    c.spec(13, 2)


@art('puppet_string')
def _puppet_string(c):
    # 操り糸: 十字の木の操り板と、垂れた 3 本の糸
    c.rect(2, 3, 13, 4, 'wood', 'round')
    c.rect(7, 1, 8, 7, 'wood', 'round')
    for x in (3, 8, 12):
        c.line([(x, 5), (x, 14)], 'string', 4)
    c.spec(3, 3)


@art('mount_whistle')
def _whistle(c):
    # 馬の笛: 角の形の笛と、吊り紐
    c.poly([(2.0, 11.0), (9.0, 5.0), (12.0, 3.0), (14.6, 4.0), (13.6, 7.0), (11.0, 8.0), (4.0, 13.6)], 'horn', 'round')
    c.ellipse(13.0, 5.0, 1.6, 1.6, 'darkwood', 'flat', base=1)
    c.line([(2, 11), (1, 7), (3, 4)], 'cloth_red', 3)
    c.cells([(8, 7), (6, 9)], 'darkwood', 1)
    c.spec(9, 5)


@art('house_key')
def _house_key(c):
    key(c, 'brass', 'brass')


@art('guide_book')
def _guide_book(c):
    c.poly([(12.0, 2.6), (14.4, 3.8), (14.4, 14.6), (12.0, 13.4)], 'paper', 'lin:1,0')
    c.poly([(2.0, 13.4), (12.0, 13.4), (14.4, 14.6), (4.4, 14.6)], 'paper', 'flat', base=2)
    c.poly([(2.0, 1.4), (12.2, 1.4), (12.2, 13.4), (2.0, 13.4)], 'emerald', 'soft')
    c.rect(2, 1, 3, 13, 'emerald', 'flat', base=2)
    c.dark([(4, y) for y in range(2, 13)])
    c.rect(6, 4, 10, 8, 'gold', 'round')
    c.rect(7, 5, 9, 7, 'paper', 'flat', base=4)
    c.spec(6, 2)



# ---- 鍵・証・種(色だけ違う家族) ---------------------------------------
def key(c, metal, gem):
    # 鍵: 丸い頭(穴と石)、長い軸(左上から右下)、先の段の付いた歯
    c.ellipse(4.4, 4.4, 3.6, 3.6, metal, 'round')
    c.hole(4.4, 4.4, 1.3, 1.3)
    c.bar(6.4, 6.4, 13.6, 13.6, 0.9, metal, 'round')
    c.poly([(9.6, 13.4), (11.6, 11.4), (12.6, 12.4), (11.6, 13.4), (12.6, 14.6), (10.6, 14.6)], metal, 'round')
    c.cells([(10, 12)], metal, 2)
    if gem != metal:
        c.ellipse(4.4, 4.4, 1.3, 1.3, gem, 'round')
    c.spec(2, 3)


DUNGEON_COLOR = {'gale_cave': 'wind', 'root_hollow': 'emerald', 'overgrown_temple': 'leaf', 'wish_shrine': 'sun', 'goblin_fort': 'ruby',
                 'bandit_fort': 'amber', 'bergholm_mine': 'iron', 'ice_fortress': 'ice', 'puppet_manor': 'amethyst', 'dead_city': 'jet'}
for _d, _g in DUNGEON_COLOR.items():
    def _mk_key(c, g=_g):
        key(c, 'brass', g)

    def _mk_token(c, g=_g):
        # 証: 六角の金属の札に、そのダンジョンの色の石
        # 証: 紐の環の付いた盾の形の銅の札に、そのダンジョンの色の石
        c.ellipse(8.0, 1.8, 1.8, 1.4, 'copper', 'round')
        c.hole(8.0, 1.8, 0.8, 0.6)
        c.poly([(2.6, 3.0), (13.4, 3.0), (13.4, 9.0), (8.0, 15.0), (2.6, 9.0)], 'copper', 'round')
        c.poly([(4.2, 4.6), (11.8, 4.6), (11.8, 8.6), (8.0, 12.8), (4.2, 8.6)], 'copper', 'flat', base=2)
        c.ellipse(8.0, 7.6, 2.6, 2.6, g, 'round')
        c.spec(4, 4)
    ART['key_' + _d] = (_mk_key, False)
    ART['token_' + _d] = (_mk_token, False)

SEED_COLOR = {'desert_herbs': 'sand_glass', 'forest_herbs': 'leaf', 'marsh_herbs': 'teal', 'meadow_herbs': 'emerald', 'snow_herbs': 'petal_ice'}
for _d, _g in SEED_COLOR.items():
    def _mk_seed(c, g=_g):
        # 種の袋: 口を縛った布の袋と、袋の色の葉の印
        c.poly([(3.0, 6.0), (6.0, 4.6), (10.0, 4.6), (13.0, 6.0), (14.4, 11.0), (12.0, 14.6), (4.0, 14.6), (1.6, 11.0)], 'paper', 'round')
        c.poly([(5.0, 1.4), (11.0, 1.4), (10.0, 4.6), (6.0, 4.6)], 'paper', 'round', sep=True)
        c.rect(5, 4, 10, 5, 'leather', 'round')
        c.leaf(8.0, 13.0, 8.0, 7.0, 2.0, g, 'round')
        c.spec(4, 7)
    ART['seed_' + _d] = (_mk_seed, False)


# ---- 属性のジェム(5 属性 × 6 段。段が上がるほど大きく、カットが凝り、台と光が付く) ----
GEM_ELEMENT = {'fire': 'ruby', 'water': 'sapphire', 'earth': 'amber', 'air': 'wind', 'thunder': 'sun'}


def gem(c, mat, tier):
    if tier == 1:      # 原石: ごつごつした小さな石
        c.poly([(5.0, 6.0), (8.0, 4.4), (11.4, 6.0), (11.0, 10.6), (7.0, 11.6), (4.4, 9.4)], mat, 'round')
        c.spec(6, 6)
        return
    if tier == 2:      # 磨いた楕円
        c.ellipse(8.0, 8.0, 3.6, 4.4, mat, 'round')
        c.spec(7, 5)
        return
    r = {3: 4.6, 4: 5.4, 5: 5.4, 6: 6.4}[tier]
    # ブリリアント: 上の平らな面(台座)と、下へ尖る面
    top = 8.0 - r * 0.45
    c.poly([(8.0 - r, top + 1.4), (8.0 - r * 0.55, top - 1.0), (8.0 + r * 0.55, top - 1.0), (8.0 + r, top + 1.4), (8.0, 8.0 + r * 1.05)], mat, 'lin:1,1')
    c.line([(8.0 - r + 1, top + 1.4), (8.0 + r - 1, top + 1.4)], mat, 5)
    c.line([(8.0 - r * 0.4, top + 2.4), (8.0, 8.0 + r * 0.8)], mat, 4)
    c.line([(8.0 + r * 0.4, top + 2.4), (8.0, 8.0 + r * 0.8)], mat, 2)
    if tier >= 5:      # 金の爪の台
        for x, y in [(8.0 - r - 0.4, top + 1.4), (8.0 + r + 0.4, top + 1.4)]:
            if 0 <= int(x) < N and 0 <= int(y) < N:
                c.px(int(x), int(y), 'gold', 4)
        c.cells([(7, int(8.0 + r * 1.05)), (8, int(8.0 + r * 1.05))], 'gold', 3)
    if tier == 6:      # 光の筋
        for x, y in [(1, 1), (14, 1), (1, 14), (14, 14)]:
            c.px(x, y, mat, 5)
    c.spec(int(8.0 - r * 0.5), int(top))


for _e, _m in GEM_ELEMENT.items():
    for _t in range(1, 7):
        def _mk_gem(c, m=_m, t=_t):
            gem(c, m, t)
        ART['gem_%s_%d' % (_e, _t)] = (_mk_gem, False)


# ---- 記念品の杯(作成手順の絵の杯) ---------------------------------------
def cup(c, mat, mark=None, mark_mat=None):
    c.poly([(3.0, 2.0), (13.0, 2.0), (12.0, 6.0), (10.0, 8.6), (6.0, 8.6), (4.0, 6.0)], mat, 'round')
    c.ellipse(2.6, 4.6, 1.8, 2.2, mat, 'round')
    c.hole(2.6, 4.6, 0.7, 1.0)
    c.ellipse(13.4, 4.6, 1.8, 2.2, mat, 'round')
    c.hole(13.4, 4.6, 0.7, 1.0)
    c.rect(7, 9, 8, 11, mat, 'round')
    c.poly([(4.0, 12.0), (12.0, 12.0), (13.0, 14.6), (3.0, 14.6)], 'darkwood', 'round')
    c.line([(4, 3), (11, 3)], mat, 5)
    if mark:
        c.cells(mark, mark_mat or mat, 4)
    c.spec(5, 4)


@art('trophy_arena_ten')
def _t_arena(c):
    cup(c, 'gold', [(7, 5), (8, 5), (7, 6), (8, 6)], 'cloth_red')


@art('trophy_card_master')
def _t_card(c):
    cup(c, 'silver', [(7, 4), (8, 4), (7, 5), (8, 5), (7, 6), (8, 6)], 'white')


@art('trophy_dungeon_all')
def _t_dungeon(c):
    cup(c, 'gold', [(7, 5), (8, 5), (7, 6), (8, 6)], 'emerald')


@art('trophy_mount_max')
def _t_mount(c):
    cup(c, 'copper', [(6, 4), (9, 4), (6, 5), (9, 5), (7, 6), (8, 6)], 'iron')


@art('trophy_secret_all')
def _t_secret(c):
    cup(c, 'gold', [(7, 4), (6, 5), (7, 5), (8, 5), (9, 5), (7, 6)], 'amethyst')


# ======================================================================
def draw(name):
    fn, handheld = ART[name]
    c = Canvas()
    fn(c)
    return c, handheld


def main(names):
    os.makedirs(PREVIEW, exist_ok=True)
    todo = names or list(ART)
    done = []
    for name in todo:
        c, handheld = draw(name)
        steps = [] if names else None
        im = c.render(rim=not handheld, steps=steps)
        im.save(os.path.join(TEX, name + '.png'))
        done.append((name, im))
        if steps:
            sheet = Image.new('RGBA', (len(steps) * 136, 136), (78, 74, 78, 255))
            for i, s in enumerate(steps):
                sheet.alpha_composite(s.resize((128, 128), Image.NEAREST), (i * 136 + 4, 4))
            sheet.save(os.path.join(PREVIEW, 'art_steps_%s.png' % name))
    cols = 8
    rows = (len(done) + cols - 1) // cols
    sheet = Image.new('RGBA', (cols * 136, rows * 136), (78, 74, 78, 255))
    for i, (name, im) in enumerate(done):
        sheet.alpha_composite(im.resize((128, 128), Image.NEAREST), ((i % cols) * 136 + 4, (i // cols) * 136 + 4))
    sheet.save(os.path.join(PREVIEW, 'item_art.png'))
    print('art', len(done))


if __name__ == '__main__':
    main(sys.argv[1:])
