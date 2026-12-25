"""専用UIの素材(枠・ボタン・ゲージ)を作る。python3 tools/gen_ui.py

出力: assets/mmmo/textures/gui/sprites/*.png と *.png.mcmeta(九分割の指定)、tools/preview/ui_sheet.png
様式: 濃紺の羊皮紙に金の縁取り。色は同じ系統の明暗で作る(KNOWHOW §10.5)。色の値は client/ui/UiTheme と合わせる。
九分割(nine_slice)は角を伸ばさずに枠を任意の大きさへ広げる。GUI 倍率が変わっても角が崩れない。
素材を足したら client/ui/UiSprites に名前を足す。
"""
import json
import os

import numpy as np
from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo/textures/gui/sprites')

# 色(RGB)。UiTheme の定数と同じ値にする
INK = (12, 14, 22)          # 一番外の縁
NAVY_D = (22, 26, 40)       # 地の暗い側
NAVY = (30, 36, 54)         # 地
NAVY_L = (44, 52, 76)       # 地の明るい側
GOLD_D = (112, 82, 40)
GOLD = (196, 160, 92)
GOLD_L = (240, 216, 140)
STEEL_D = (52, 58, 72)
# 羊皮紙と革(依頼者の決定 2026-11-17: 窓の地を暗い青から羊皮紙へ)
PAPER_L = (240, 226, 190)
PAPER = (228, 208, 164)
PAPER_D = (204, 178, 130)
SEPIA = (120, 86, 48)
LEATHER_L = (150, 100, 58)
LEATHER = (118, 76, 42)
LEATHER_D = (84, 52, 28)
STEEL = (92, 100, 120)


def _hash(x, y, seed):
    h = (x * 374761393 + y * 668265263 + seed * 144665) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0


def canvas(w, h):
    return np.zeros((h, w, 4), np.uint8)


def fill(px, x0, y0, x1, y1, col, a=255):
    px[y0:y1, x0:x1, :3] = col
    px[y0:y1, x0:x1, 3] = a


def frame(px, inset, col):
    """inset 画素だけ内側に 1 画素の枠線。"""
    h, w = px.shape[:2]
    a, b, c, d = inset, inset, w - inset, h - inset
    fill(px, a, b, c, b + 1, col)
    fill(px, a, d - 1, c, d, col)
    fill(px, a, b, a + 1, d, col)
    fill(px, c - 1, b, c, d, col)


def ground(px, x0, y0, x1, y1, top, bottom, seed, grain=5):
    """縦のなだらかな明暗 + 細かなざらつき(紙の質感)。"""
    for y in range(y0, y1):
        k = (y - y0) / max(1, y1 - y0 - 1)
        for x in range(x0, x1):
            n = (_hash(x, y, seed) - 0.5) * grain
            px[y, x, :3] = [int(np.clip(top[i] + (bottom[i] - top[i]) * k + n, 0, 255)) for i in range(3)]
            px[y, x, 3] = 255


def paper(px, x0, y0, x1, y1, seed, burn=8):
    """羊皮紙: 明るい地に、大きなむら(染み)と細かな繊維、縁ほど焼けて暗い。"""
    w, h = x1 - x0, y1 - y0
    for y in range(y0, y1):
        for x in range(x0, x1):
            big = (_hash(x // 6, y // 6, seed) + _hash(x // 6 + 1, y // 6, seed) + _hash(x // 6, y // 6 + 1, seed)) / 3 - 0.5
            fine = _hash(x, y, seed + 9) - 0.5
            edge = min(x - x0, y - y0, x1 - 1 - x, y1 - 1 - y)
            e = max(0.0, 1 - edge / burn) if burn > 0 else 0.0
            col = [PAPER[i] + (PAPER_L[i] - PAPER[i]) * (0.5 + big) * 0.9 + fine * 7 - (PAPER[i] - PAPER_D[i]) * e * 1.2 for i in range(3)]
            px[y, x, :3] = [int(np.clip(c, 0, 255)) for c in col]
            px[y, x, 3] = 255


def wood_frame(w, h, band, seed, boards=2):
    """木と金の外枠(2026-11-25: メニューの外枠に揃えて全画面へ。依頼者「MMMO の全画面」)。外の band 画素は木の板、その内に金の帯(2 画素)と墨の線、中は無地の羊皮紙(縁の内側に薄い影)。
    角は小さな金の当て板(面取り・真ん中に鋲)。"""
    px = canvas(w, h)
    plain_paper(px, 0, 0, w, h, 23)
    wood_band(px, w, band, 5, h, boards)
    frame(px, band, BRASS)
    frame(px, band + 1, BRASS_D)
    frame(px, band + 2, INK)
    fill(px, band, band, w - band, band + 1, BRASS_H)       # 金の帯の上と左は明るく(光は左上から)
    fill(px, band, band, band + 1, h - band, BRASS_H)
    k0 = band + 3
    for k, a in ((k0, 0.10), (k0 + 1, 0.05)):
        for y in range(k, h - k):
            for x in range(k, w - k):
                if min(x, y, w - 1 - x, h - 1 - y) == k:
                    px[y, x, :3] = [int(px[y, x, i] * (1 - a)) for i in range(3)]
    c = band + 5   # 当て板の大きさ
    for cx, cy in ((0, 0), (w - c, 0), (0, h - c), (w - c, h - c)):
        for y in range(c):
            for x in range(c):
                if x + y < 2 or (c - 1 - x) + y < 2 or x + (c - 1 - y) < 2 or (c - 1 - x) + (c - 1 - y) < 2:
                    continue
                edge = min(x, y, c - 1 - x, c - 1 - y)
                col = INK if edge == 0 else BRASS_H if (x == 1 or y == 1) and edge == 1 else BRASS_D if edge == 1 else BRASS if (x + y) % 7 else BRASS_L
                px[cy + y, cx + x, :3] = col
                px[cy + y, cx + x, 3] = 255
        rivet(px, cx + c // 2 - 1, cy + c // 2 - 1)
    frame(px, 0, INK)
    for x, y in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        px[y, x, 3] = 0
    return px


def gauge_fill():
    """ゲージの中身(8×8)。白の明暗で描き、色は描く時に掛ける。上が明るく、下が暗い。引き伸ばして使う。"""
    s = 8
    px = canvas(s, s)
    ramp = (255, 236, 205, 184, 168, 150, 128, 104)
    for y in range(s):
        fill(px, 0, y, s, y + 1, (ramp[y],) * 3)
    return px, 0


# ---- メニュー(冒険の記録)の素材(依頼者の指示 2026-11-24。理論書 MMMO_UI_DESIGN_THEORY「羊皮紙+ゴシック: 外枠は石・鉄、中は羊皮紙」)
# 役割で素材を固定: 外枠 = 木と鉄(構造。2026-11-24 に石から木へ)、読む面 = 無地に近い羊皮紙、押せる物 = 鉄の板、選んでいる頁 = 羊皮紙の札 + 赤い宝石(描く時に足す)。
# バニラの nine_slice は辺と中を「並べて」描くので、模様の周期は辺の長さ(32)を割り切る数にする(石の継ぎ目が切れない)。
STONE_D = (46, 48, 58)
STONE = (78, 80, 92)
STONE_L = (102, 104, 116)
STONE_H = (124, 126, 138)
MORTAR = (32, 33, 40)
IRON_D = (44, 46, 56)
IRON = (96, 100, 112)
IRON_L = (146, 150, 162)
IRON_H = (196, 200, 210)
# 金具(2026-11-24: 鉄 → 金。帯・角の当て板・鋲・頁の札の縁・ボタン)
BRASS_D = (112, 82, 40)
BRASS = (184, 146, 78)
BRASS_L = (226, 196, 120)
BRASS_H = (252, 236, 176)


def stone(px, x0, y0, x1, y1, seed, bw=16, bh=8):
    """石積み(横 bw × 縦 bh の切り石、段ごとに半分ずらす)。石ごとに明るさを変え、左上を明るく右下を暗く、継ぎ目は暗い目地。"""
    for y in range(y0, y1):
        row = y // bh
        off = (bw // 2) * (row % 2)
        for x in range(x0, x1):
            bx = (x + off) // bw
            lx, ly = (x + off) % bw, y % bh
            if lx == 0 or ly == 0:
                col = MORTAR
            else:
                v = (_hash(bx, row, seed) - 0.5) * 18 + (_hash(x, y, seed + 3) - 0.5) * 6
                base = [STONE[i] + v for i in range(3)]
                if ly == 1 or lx == 1:
                    base = [STONE_L[i] + v for i in range(3)]
                if ly == bh - 1 or lx == bw - 1:
                    base = [STONE_D[i] + v * 0.5 for i in range(3)]
                col = tuple(int(np.clip(c, 0, 255)) for c in base)
            px[y, x, :3] = col
            px[y, x, 3] = 255


WOOD_D = (62, 38, 20)
WOOD = (104, 66, 36)
WOOD_M = (124, 80, 44)
WOOD_L = (152, 102, 58)


def wood_band(px, s, band, seed, h=None, boards=2):
    """木の枠(外周 band 画素)。上下の辺は横の木目、左右の辺は縦の木目(角は斜めで分ける)。板は 2 枚(幅 band/2)、長さ 16 ごとに継ぎ目(辺の真ん中 32 を割り切る)。
    h = 縦の大きさ(省くと s。横長の窓用)。boards = 板の枚数(細い枠は 1 枚)。"""
    w, h = s, h or s
    for y in range(h):
        for x in range(w):
            d = min(x, y, w - 1 - x, h - 1 - y)
            if d >= band:
                continue
            horiz = min(y, h - 1 - y) <= min(x, w - 1 - x)
            along, across = (x, min(y, h - 1 - y)) if horiz else (y, min(x, w - 1 - x))
            bw = band // boards
            board = across // bw
            k = across % bw
            seam = (along + 8 * board) % 16 == 0
            grain = _hash(along // 5, across, seed + board) * 0.6 + _hash(along, across, seed + 7) * 0.4
            if seam:
                col = WOOD_D
            elif k == 0:
                col = WOOD_L
            elif k == bw - 1:
                col = WOOD_D
            else:
                col = WOOD_M if grain > 0.7 else WOOD if grain > 0.25 else tuple(int(c * 0.85) for c in WOOD)
            px[y, x, :3] = col
            px[y, x, 3] = 255


def rivet(px, x, y):
    """鋲(3×3、金。左上が光る)。"""
    for dy in range(3):
        for dx in range(3):
            c = BRASS_H if (dx, dy) == (0, 0) else BRASS_D if (dx, dy) == (2, 2) else BRASS_L if dx + dy <= 1 else BRASS
            px[y + dy, x + dx, :3] = c
            px[y + dy, x + dx, 3] = 255


def plain_paper(px, x0, y0, x1, y1, seed):
    """読む面の羊皮紙(無地に近い。ごく弱いざらつきだけ)。"""
    for y in range(y0, y1):
        for x in range(x0, x1):
            n = (_hash(x, y, seed) - 0.5) * 4
            px[y, x, :3] = [int(np.clip(PAPER[i] + n, 0, 255)) for i in range(3)]
            px[y, x, 3] = 255


# ---- ボスの体力の帯と、制限時間の帯(依頼者の指示 2026-11-24「別にデザインして作り直して」)
BLOOD = (120, 20, 28)


def time_bar_body():
    """制限時間の帯(16×8、縁 3)。細い真鍮の縁と暗い溝(ボスの帯より細く、飾りなし)。"""
    w, h = 16, 8
    px = canvas(w, h)
    fill(px, 0, 0, w, h, INK)
    fill(px, 1, 1, w - 1, 2, BRASS_L)
    fill(px, 1, h - 2, w - 1, h - 1, BRASS_D)
    fill(px, 1, 2, w - 1, h - 2, (14, 14, 18))
    for x, y in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        px[y, x, 3] = 0
    return px, 3


def hourglass():
    """砂時計の印(9×11)。真鍮の枠と、上と下の砂。"""
    rows = [
        "kkkkkkkkk",
        "kBBBBBBBk",
        ".kgsssgk.",
        "..kgsgk..",
        "...kgk...",
        "....k....",
        "...kgk...",
        "..kg.gk..",
        ".kgsssgk.",
        "kBBBBBBBk",
        "kkkkkkkkk"]
    pal = {'k': INK, 'B': BRASS_L, 'g': (180, 210, 230), 's': (236, 200, 110)}
    px = canvas(9, 11)
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch in pal:
                px[y, x, :3] = pal[ch]
                px[y, x, 3] = 255
    return px, 0


def rarity_glow():
    """装備の枠の後ろのぼかした丸(64×64、白。色は描く時に掛ける。依頼者の見本 2026-11-24: 縁がふわっと消える光の丸)。
    真ん中から半径の 45% までは同じ濃さ、そこから縁へなめらかに消える。"""
    s = 64
    px = canvas(s, s)
    c = (s - 1) / 2
    for y in range(s):
        for x in range(s):
            r = ((x - c) ** 2 + (y - c) ** 2) ** 0.5 / (s / 2)
            t = min(1.0, max(0.0, (r - 0.45) / 0.55))
            a = 1.0 - t * t * (3 - 2 * t)
            px[y, x, :3] = (255, 255, 255)
            px[y, x, 3] = int(round(255 * a))
    return px, 0


# 全体地図の施設の印(9×9。黒い縁取り)。文字は 1 画素 1 文字: . = 透明、k = 縁、ほかは色
MAP_ICONS = {
    # 生産台(2026-11-25): 鍛冶台 = 金槌、錬金台 = 丸いフラスコ、調理台 = 鍋、細工台 = 宝石
    'craft_smith': ("""
.........
.kkkkk...
.kssssk..
.kkkkskk.
....kbk..
....kbk..
....kbk..
....kbk..
.....k...""", {'s': (170, 176, 190), 'b': (140, 96, 56)}),
    'craft_alchemy': ("""
...kkk...
...kwk...
...kwk...
..kgggk..
.kggggk..
.kgglggk.
.kggggk..
..kkkkk..
.........""", {'w': (220, 230, 240), 'g': (120, 200, 110), 'l': (210, 250, 200)}),
    'craft_cooking': ("""
.........
...w.w...
....w....
.kkkkkkk.
kkoooookk
.koooook.
.koooook.
..kkkkk..
.........""", {'w': (230, 230, 240), 'o': (120, 120, 130)}),
    'craft_jewel': ("""
.........
..kkkkk..
.kblbbbk.
kbbbbbbbk
.kbbbbbk.
..kbbbk..
...kbk...
....k....
.........""", {'b': (90, 170, 230), 'l': (220, 240, 255)}),
    # ギルド: 交差した 2 本の剣
    'guild': ("""
k.......k
kwk...kwk
.kwk.kwk.
..kwkwk..
...kwk...
..kgkgk..
.kgk.kgk.
kbk...kbk
kk.....kk""", {'w': (232, 232, 240), 'g': (240, 200, 90), 'b': (120, 80, 40)}),
    # 店: 口を縛った袋
    'merchant': ("""
...kkk...
...kyk...
..kkkkk..
.kgggggk.
kggyyyggk
kgyyggggk
kggyyyggk
.kgggggk.
..kkkkk..""", {'g': (110, 190, 90), 'y': (240, 210, 90)}),
    # 鍛冶場: 金床
    'smith': ("""
.........
kkkkkkkk.
kssssssskk
.kssssssk.
..kkssk...
...kssk...
..kssssk..
.kkkkkkkk.
.........""", {'s': (170, 176, 190)}),
    # 銀行: 積んだ金貨
    'bank': ("""
..kkkkk..
.kyyyyyk.
..kkkkk..
.kyyyyyk.
..kkkkk..
.kyyyyyk.
..kkkkk..
.kyyyyyk.
..kkkkk..""", {'y': (240, 200, 70)}),
    # 依頼人: 吹き出しの「!」
    'quest': ("""
.kkkkkkk.
kwwwrwwwk
kwwwrwwwk
kwwwrwwwk
kwwwwwwwk
kwwwrwwwk
.kkkkkkk.
..kwk....
..kk.....""", {'w': (248, 236, 200), 'r': (210, 60, 40)}),
    # 鑑定士: 虫眼鏡
    'identifier': ("""
..kkkk...
.kwbbwk..
kwbbbbwk.
kbbbbbbk.
kwbbbbwk.
.kwbbwk..
..kkkkg..
......kg.
.......kg""", {'w': (230, 236, 248), 'b': (150, 190, 230), 'g': (170, 120, 60)}),
    # 宿屋: 寝台(枕と掛け布)
    'inn': ("""
.........
k........
kk.......
kwkkkkkk.
kwwrrrrrk
kkkkkkkkk
kbk...kbk
kbk...kbk
.k.....k.""", {'w': (240, 236, 226), 'r': (200, 70, 80), 'b': (130, 90, 50)}),
    # 交換屋: 天秤
    'exchange': ("""
....k....
.kkkykkk.
.k..y..k.
kyk.y.kyk
kyyky.kyy
kkkky.kkk
....y....
..kyyyk..
..kkkkk..""", {'y': (240, 200, 90)}),
    # 交易場の係(2026-11-22。地図の印が無くて絵が欠けていた): 縞の日除けの屋台
    'market': ("""
.kkkkkkk.
kwtwtwtwk
kkkkkkkkk
.k.....k.
.k.....k.
kkkkkkkkk
kbbbbbbbk
kbbbbbbbk
kkkkkkkkk""", {'w': (240, 240, 232), 't': (80, 200, 170), 'b': (150, 100, 56)}),
    # カジノの係(2026-11-22。同じく欠けていた): 赤いさいころ(白い目)
    'casino': ("""
.kkkkkkk.
krrrrrrrk
krwrrrrrk
krrrrrrrk
krrrwrrrk
krrrrrrrk
krrrrrwrk
krrrrrrrk
.kkkkkkk.""", {'r': (220, 56, 76), 'w': (250, 246, 236)}),
    # 不動産屋: 家(赤い屋根・白い壁・扉)と鍵(2026-11-23)
    'estate': ("""
....k....
...krk...
..krrrk..
.krrrrrk.
kkkkkkkkk
.kwwwwwk.
.kwkkwwk.
.kwkykwk.
.kkkkkkk.""", {'r': (214, 92, 60), 'w': (240, 232, 210), 'y': (240, 200, 80)}),
    # ダンジョン: 石のアーチの入口と暗い中
    'dungeon': ("""
..kkkkk..
.ksssssk.
kssdddssk
ksdddddsk
ksdddddsk
ksdpdddsk
ksdddddsk
ksdddddsk
kkkkkkkkk""", {'s': (150, 140, 160), 'd': (40, 26, 56), 'p': (190, 110, 240)}),
    # 都市: 塔と旗の城
    'city': ("""
....kr...
....kk...
k.k.k.k.k
kwkkwkkwk
kwwwwwwwk
kwwwkwwwk
kwwkdkwwk
kwwkdkwwk
kkkkkkkkk""", {'w': (236, 226, 190), 'r': (210, 60, 50), 'd': (90, 60, 40)}),
    # 闘技場: 丸い壁と真ん中の砂
    'arena': ("""
..kkkkk..
.kwkwkwk.
kwyyyyywk
kkyyyyykk
kwyyyyywk
kkyyyyykk
kwyyyyywk
.kwkwkwk.
..kkkkk..""", {'w': (230, 210, 170), 'y': (230, 190, 100)}),
    # 砦: 石の塔
    'fort': ("""
.k.k.k.k.
.kskskssk
.ksssssk.
..ksssk..
..ksdsk..
..ksssk..
..ksdsk..
.ksssssk.
.kkkkkkk.""", {'s': (170, 170, 184), 'd': (60, 56, 70)}),
    # 洞窟: 岩山の口
    'cave': ("""
.........
...kkk...
..kbbbk..
.kbbbbbk.
.kbbdbbk.
kbbdddbbk
kbdddddbk
kbdddddbk
kkkkkkkkk""", {'b': (170, 120, 80), 'd': (36, 28, 24)}),
}


def map_icon(name):
    rows, colors = MAP_ICONS[name]
    rows = [r[:9].ljust(9, '.') for r in rows.strip('\n').split('\n')]
    px = canvas(9, 9)
    for y, row in enumerate(rows[:9]):
        for x, ch in enumerate(row):
            if ch == '.':
                continue
            c = (24, 20, 28) if ch == 'k' else colors[ch]
            px[y, x] = (*c, 255)
    return px, 0


SPRITES = {
    'gauge_fill': gauge_fill, 'rarity_glow': rarity_glow,
    
    'time_bar_body': time_bar_body, 'hourglass': hourglass,
    **{'map_' + k: (lambda k=k: map_icon(k)) for k in MAP_ICONS},
}


def nine(im, border, w, h):
    """プレビュー用の九分割(バニラの nine_slice と同じ考え方。中と辺は引き伸ばす)。"""
    sw, sh = im.size
    out = Image.new('RGBA', (w, h))
    b = border
    xs = [(0, b, 0, b), (b, sw - b, b, w - b), (sw - b, sw, w - b, w)]
    ys = [(0, b, 0, b), (b, sh - b, b, h - b), (sh - b, sh, h - b, h)]
    for sx0, sx1, dx0, dx1 in xs:
        for sy0, sy1, dy0, dy1 in ys:
            if dx1 > dx0 and dy1 > dy0 and sx1 > sx0 and sy1 > sy0:
                out.paste(im.crop((sx0, sy0, sx1, sy1)).resize((dx1 - dx0, dy1 - dy0), Image.NEAREST), (dx0, dy0))
    return out


def main():
    os.makedirs(OUT, exist_ok=True)
    made = {}
    for name, fn in SPRITES.items():
        px, border = fn()
        im = Image.fromarray(px, 'RGBA')
        im.save(os.path.join(OUT, name + '.png'))
        meta = os.path.join(OUT, name + '.png.mcmeta')
        if border > 0:
            with open(meta, 'w') as f:
                json.dump({'gui': {'scaling': {'type': 'nine_slice', 'width': im.size[0], 'height': im.size[1], 'border': border}}}, f, indent=2)
                f.write('\n')
        elif os.path.exists(meta):
            os.remove(meta)
        made[name] = (im, border)

    print(len(made), 'sprites')


if __name__ == '__main__':
    main()
