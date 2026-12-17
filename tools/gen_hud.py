"""HUD の素材(依頼者の指示 2026-11-24「画面のUIがさみしいので写真のようにして」)。python3 tools/gen_hud.py

様式: 焦茶の木の枠と銅の縁、銅の六角形のレベル、台の左端に羅針盤、右端は飾りなし(依頼者の決定 2026-11-29「焦茶と銅」「両端はコンパス」。
それまでの明るい木・金・リボンと葉の飾りは Wynncraft に似ていたのでやめた)。絵はここで 1 画素ずつ描く(写さない)。
出力:
- assets/mmmo/textures/gui/sprites/hud_*.png(本作の HUD。client/ui/hud/VitalsHud・StatusHud・HotbarFrameHud)
- assets/minecraft/textures/gui/sprites/hud/hotbar.png・hotbar_selection.png・hotbar_offhand_left/right.png
  (バニラのホットバーと利き手でない手の枠の絵を置き換える。大きさはバニラと同じ 182×22・24×23・29×24)
- tools/preview/hud_sheet.png(画面の下の段を GUI 倍率 2・3 で組んだ見本)
"""
import json
import os

import numpy as np
from PIL import Image, ImageDraw
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

from gen_ui import _hash, canvas, fill, nine

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src/main/resources/assets')
OUT = os.path.join(RES, 'mmmo/textures/gui/sprites')
VANILLA = os.path.join(RES, 'minecraft/textures/gui/sprites/hud')

OUTLINE = (20, 11, 5)
WOOD_D = (44, 26, 14)
WOOD = (58, 36, 24)
WOOD_M = (70, 45, 30)
WOOD_L = (88, 58, 38)
WOOD_HI = (112, 74, 48)
GROOVE = (20, 11, 5)
# 枠の中(焦茶の一色。2026-11-29 までは羊皮紙のベージュ)
PAPER_L = (92, 62, 42)
PAPER = (78, 50, 34)
PAPER_D = (66, 42, 28)
PAPER_S = (40, 24, 14)
# 銅(この HUD の金色は全部銅に置き換える)
GOLD_D = (122, 69, 32)
GOLD = (184, 115, 58)
GOLD_L = (224, 154, 90)
GOLD_X = (248, 204, 156)
IRON = GOLD_L
IRON_D = GOLD_D
# 選んだ枠の中(明るい焦茶)
SEL_L = (122, 82, 56)
SEL_D = (90, 58, 38)


def wood(px, x0, y0, x1, y1, seed, base=WOOD, dark=WOOD_D, light=WOOD_M):
    """横に木目の入った板。"""
    for y in range(y0, y1):
        line = _hash(0, y, seed)
        for x in range(x0, x1):
            n = _hash(x // 3, y, seed) * 0.6 + line * 0.4
            col = dark if n < 0.22 else light if n > 0.8 else base
            px[y, x, :3] = col
            px[y, x, 3] = 255


def outline_rect(px, x0, y0, x1, y1, col=OUTLINE):
    fill(px, x0, y0, x1, y0 + 1, col)
    fill(px, x0, y1 - 1, x1, y1, col)
    fill(px, x0, y0, x0 + 1, y1, col)
    fill(px, x1 - 1, y0, x1, y1, col)


def rivet(px, x, y):
    px[y, x, :3] = IRON
    px[y, x, 3] = 255
    px[y + 1, x + 1, :3] = IRON_D
    px[y + 1, x + 1, 3] = 255


# ---- バニラのホットバーの置き換え ----

def hotbar():
    """182×22。枠は木、枠の中はベージュの一色(依頼者の指示 2026-11-24「羊皮紙じゃなくて一色」。項目は x = 3 + 20i、y = 3 に 16×16 で描かれる)。"""
    w, h = 182, 22
    px = canvas(w, h)
    wood(px, 0, 0, w, h, 11)
    fill(px, 1, 1, w - 1, 2, WOOD_L)
    outline_rect(px, 0, 0, w, h)
    for i in range(9):
        x0, x1 = 2 + 20 * i, 20 + 20 * i
        fill(px, x0, 2, x1, 20, PAPER)
        if i < 8:
            fill(px, x1, 2, x1 + 1, 20, WOOD_D)
            fill(px, x1 + 1, 2, x1 + 2, 20, WOOD_M)
    return px


def hotbar_selection():
    """24×23。銅の縁と明るい焦茶の中(項目はこの上に描かれる)。"""
    w, h = 24, 23
    px = canvas(w, h)
    outline_rect(px, 0, 0, w, h)
    fill(px, 1, 1, w - 1, 3, GOLD)
    fill(px, 1, h - 3, w - 1, h - 1, GOLD_D)
    fill(px, 1, 1, 3, h - 1, GOLD)
    fill(px, w - 3, 1, w - 1, h - 1, GOLD_D)
    fill(px, 1, 1, w - 1, 2, GOLD_L)
    fill(px, 1, 1, 2, h - 1, GOLD_L)
    for (x, y) in ((1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)):
        px[y, x, :3] = GOLD_X
    for y in range(3, h - 3):
        t = (y - 3) / (h - 7)
        col = tuple(int(SEL_L[k] * (1 - t) + SEL_D[k] * t) for k in range(3))
        fill(px, 3, y, w - 3, y + 1, col, 235)
    fill(px, 3, 3, w - 3, 4, SEL_D, 235)
    fill(px, 3, 3, 4, h - 3, SEL_D, 235)
    return px


def slot_cell(px, x0, y0, x1, y1):
    """羊皮紙の枠の中(上と左は沈んだ影、下と右は明るい縁)。"""
    fill(px, x0, y0, x1, y1, PAPER)
    for y in range(y0, y1):
        for x in range(x0, x1):
            if _hash(x, y, 31) > 0.86:
                px[y, x, :3] = PAPER_L
            elif _hash(x, y, 37) > 0.9:
                px[y, x, :3] = PAPER_D
    fill(px, x0, y0, x1, y0 + 1, PAPER_S)
    fill(px, x0, y0, x0 + 1, y1, PAPER_S)
    fill(px, x0 + 1, y1 - 1, x1, y1, PAPER_L)
    fill(px, x1 - 1, y0 + 1, x1, y1, PAPER_L)


def offhand(right):
    """利き手でない手の枠(29×24)。木の箱に羊皮紙の枠、ホットバーの台の側へ木の留め具。項目は箱の x 3〜19・y 4〜20 に描かれる。"""
    w, h = 29, 24
    px = canvas(w, h)
    wood(px, 0, 1, 22, 23, 17)
    fill(px, 1, 2, 21, 3, WOOD_HI)
    outline_rect(px, 0, 1, 22, 23)
    slot_cell(px, 3, 4, 19, 20)
    outline_rect(px, 2, 3, 20, 21, WOOD_D)
    # 台への留め具
    wood(px, 22, 8, 29, 16, 19, WOOD_M, WOOD, WOOD_L)
    fill(px, 22, 8, 29, 9, OUTLINE)
    fill(px, 22, 15, 29, 16, OUTLINE)
    rivet(px, 24, 11)
    return px[:, ::-1].copy() if right else px


def skill_slot(kind):
    """スキルの枠(20×20。印は 2〜18)。kind: plain = 焦茶、selected = 銅の縁と明るい焦茶(発動のキーで使う枠)、ult = 銅の縁と焦茶(奥義)。"""
    w = 20
    px = canvas(w, w)
    outline_rect(px, 0, 0, w, w)
    if kind == 'plain':
        outline_rect(px, 1, 1, w - 1, w - 1, WOOD_D)
        slot_cell(px, 2, 2, w - 2, w - 2)
        return px
    fill(px, 1, 1, w - 1, w - 1, GOLD)
    fill(px, 1, 1, w - 1, 2, GOLD_L)
    fill(px, 1, 1, 2, w - 1, GOLD_L)
    fill(px, 1, w - 2, w - 1, w - 1, GOLD_D)
    fill(px, w - 2, 1, w - 1, w - 1, GOLD_D)
    if kind == 'ult':
        slot_cell(px, 2, 2, w - 2, w - 2)
        for (x, y) in ((1, 1), (w - 2, 1), (1, w - 2), (w - 2, w - 2)):
            px[y, x, :3] = GOLD_X
        return px
    for y in range(2, w - 2):
        t = (y - 2) / (w - 5)
        col = tuple(int(SEL_L[k] * (1 - t) + SEL_D[k] * t) for k in range(3))
        fill(px, 2, y, w - 2, y + 1, col)
    fill(px, 2, 2, w - 2, 3, SEL_D)
    fill(px, 2, 2, 3, w - 2, SEL_D)
    return px


def plate():
    """スキルの枠の後ろの木の台(九分割 16×16、縁 4)。"""
    w = 16
    px = canvas(w, w)
    wood(px, 0, 0, w, w, 29)
    fill(px, 1, 1, w - 1, 2, WOOD_HI)
    fill(px, 1, w - 2, w - 1, w - 1, WOOD_D)
    outline_rect(px, 0, 0, w, w)
    return px, 4


# ---- 本作の HUD ----

def frame():
    """ホットバーの台(222×27)。ホットバーは x 20〜202・y 5〜27 に乗る。上の溝(x 16〜206・y 1〜4)に奥義ゲージを描く。
    左端(x 0〜14)は空けて羅針盤(hud_compass。HotbarFrameHud が重ねる)。右端は飾りなし(依頼者の指示 2026-11-29「右端の留め具消していい」)。"""
    w, h = 222, 27
    px = canvas(w, h)
    # 台
    wood(px, 14, 0, w - 14, h, 5)
    outline_rect(px, 14, 0, w - 14, h)
    fill(px, 15, 1, w - 15, 2, WOOD_HI)
    fill(px, 16, 1, w - 16, 4, GROOVE)       # 奥義ゲージの溝
    fill(px, 16, 4, w - 16, 5, GOLD_D)
    for x in (16, w - 18):
        rivet(px, x, 8)
        rivet(px, x, 22)
    return px


def compass():
    """羅針盤の盤(22×22)。銅の輪と暗い面、上に北の印。針は HotbarFrameHud が描く。"""
    n = 22
    px = canvas(n, n)
    c = (n - 1) / 2
    for y in range(n):
        for x in range(n):
            d = ((x - c) ** 2 + (y - c) ** 2) ** 0.5
            if d > 11:
                continue
            col = OUTLINE if d > 10 else GOLD_L if (d > 8.5 and x + y < n - 1) else GOLD if d > 8.5 else GOLD_D if d > 7.6 else (30, 20, 12)
            px[y, x, :3] = col
            px[y, x, 3] = 255
    # 四方の目盛り(北は明るい)
    for (x, y, col) in ((10, 4, GOLD_X), (11, 4, GOLD_X), (10, 17, GOLD_D), (11, 17, GOLD_D), (4, 10, GOLD_D), (4, 11, GOLD_D), (17, 10, GOLD_D), (17, 11, GOLD_D)):
        px[y, x, :3] = col
    return px


def panel():
    """体力・マナの枠(九分割 32×20、縁 4)。焦茶の板、縁の内側に銅の線。"""
    w, h = 32, 20
    px = canvas(w, h)
    wood(px, 0, 0, w, h, 23, WOOD_M, WOOD, WOOD_L)
    fill(px, 2, h // 2, w - 2, h // 2 + 1, WOOD)   # 板の継ぎ目
    fill(px, 1, 1, w - 1, 2, WOOD_HI)
    fill(px, 1, 1, 2, h - 1, WOOD_L)
    fill(px, 1, h - 2, w - 1, h - 1, WOOD_D)
    fill(px, w - 2, 1, w - 1, h - 1, WOOD_D)
    outline_rect(px, 0, 0, w, h)
    outline_rect(px, 1, 1, w - 1, h - 1, GOLD_D)
    return px, 4


def bar():
    """ゲージの溝(九分割 8×6、縁 1)。"""
    px = canvas(8, 6)
    fill(px, 0, 0, 8, 6, OUTLINE)
    fill(px, 1, 1, 7, 5, GROOVE)
    fill(px, 1, 1, 7, 2, (28, 18, 10))
    return px, 1


def _poly_mask(w, h, pts, scale=4):
    im = Image.new('L', (w * scale, h * scale), 0)
    ImageDraw.Draw(im).polygon([(x * scale, y * scale) for x, y in pts], fill=255)
    return np.asarray(im.resize((w, h), Image.BOX)) > 127


def _hex(w, h, inset):
    q = h / 4
    return [(w / 2, inset), (w - inset, q + inset * 0.6), (w - inset, h - q - inset * 0.6), (w / 2, h - inset), (inset, h - q - inset * 0.6), (inset, q + inset * 0.6)]


def level():
    """レベルの銅の六角形(24×26。頂点が上と下)。縁は銅、面は焦茶。"""
    w, h = 24, 26
    px = canvas(w, h)
    for inset, col in ((0, OUTLINE), (1, GOLD_D), (2, GOLD_L), (3, GOLD), (4, GOLD_D), (5, WOOD_M)):
        m = _poly_mask(w, h, _hex(w, h, inset))
        px[m, :3] = col
        px[m, 3] = 255
    # 下半分の面は少し暗く、右下の縁は影
    m = _poly_mask(w, h, _hex(w, h, 5))
    for y in range(h // 2, h):
        for x in range(w):
            if m[y, x]:
                px[y, x, :3] = WOOD
    m3 = _poly_mask(w, h, _hex(w, h, 2)) & ~_poly_mask(w, h, _hex(w, h, 4))
    for y in range(h):
        for x in range(w):
            if m3[y, x] and (x > w / 2 and y > h / 2):
                px[y, x, :3] = GOLD_D
    px[2, w // 2, :3] = GOLD_X
    return px


def heart():
    """体力の印(依頼者の指示 2026-11-29 で戻した)。"""
    rows = [".kk.kk.", "kRrkRRk", "kRRRRRk", "kRRRRRk", ".kRRRk.", "..kRk..", "...k..."]
    return _icon(rows, {'k': (60, 12, 16), 'R': (214, 52, 60), 'r': (255, 170, 170)})


def gem():
    """マナの印(依頼者の指示 2026-11-29 で戻した)。"""
    rows = ["..kkk..", ".kBbBk.", "kBbBBBk", "kBBBBBk", ".kBBBk.", "..kBk..", "...k..."]
    return _icon(rows, {'k': (14, 30, 70), 'B': (60, 130, 230), 'b': (170, 220, 255)})


def _icon(rows, cols):
    px = canvas(len(rows[0]), len(rows))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != '.':
                px[y, x, :3] = cols[c]
                px[y, x, 3] = 255
    return px


def status_frame():
    """状態異常の印の枠(九分割 18×18、縁 3)。中は暗い。"""
    w = 18
    px = canvas(w, w)
    fill(px, 0, 0, w, w, OUTLINE)
    fill(px, 1, 1, w - 1, w - 1, WOOD_M)
    fill(px, 1, 1, w - 1, 2, WOOD_HI)
    fill(px, 1, w - 2, w - 1, w - 1, WOOD_D)
    fill(px, 2, 2, w - 2, w - 2, OUTLINE)
    fill(px, 3, 3, w - 3, w - 3, (46, 32, 30))
    fill(px, 3, 3, w - 3, 4, (30, 20, 18))
    return px, 3


SPRITES = {'hud_panel': panel, 'hud_bar': bar, 'hud_status': status_frame, 'hud_plate': plate}
PLAIN = {'hud_frame': frame, 'hud_level': level, 'hud_compass': compass, 'hud_heart': heart, 'hud_gem': gem,
         'hud_slot': lambda: skill_slot('plain'), 'hud_slot_selected': lambda: skill_slot('selected'), 'hud_slot_ult': lambda: skill_slot('ult')}


def save(px, path, border=0):
    im = Image.fromarray(px, 'RGBA')
    im.save(path)
    meta = path + '.mcmeta'
    if border:
        with open(meta, 'w') as f:
            json.dump({'gui': {'scaling': {'type': 'nine_slice', 'width': im.size[0], 'height': im.size[1], 'border': border}}}, f, indent=2)
            f.write('\n')
    elif os.path.exists(meta):
        os.remove(meta)
    return im


def main():
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(VANILLA, exist_ok=True)
    made = {}
    for name, fn in SPRITES.items():
        px, b = fn()
        made[name] = (save(px, os.path.join(OUT, name + '.png'), b), b)
    for name, fn in PLAIN.items():
        made[name] = (save(fn(), os.path.join(OUT, name + '.png')), 0)
    made['hotbar'] = (save(hotbar(), os.path.join(VANILLA, 'hotbar.png')), 0)
    made['hotbar_selection'] = (save(hotbar_selection(), os.path.join(VANILLA, 'hotbar_selection.png')), 0)
    made['offhand_left'] = (save(offhand(False), os.path.join(VANILLA, 'hotbar_offhand_left.png')), 0)
    made['offhand_right'] = (save(offhand(True), os.path.join(VANILLA, 'hotbar_offhand_right.png')), 0)

    # 見本: 画面の下(幅 320)を組む。配置は UiLayout.vitals と同じ計算
    W, H = 320, 64
    ui = Image.new('RGBA', (W, H), (70, 110, 170, 255))
    hbx, hby = W // 2 - 91, H - 22
    ui.alpha_composite(made['hud_frame'][0], (hbx - 20, hby - 5))
    ui.alpha_composite(made['hotbar'][0], (hbx, hby))
    ui.alpha_composite(made['offhand_left'][0], (hbx - 29, H - 23))
    ui.alpha_composite(nine(*made['hud_plate'], 118, 26), (W - 124, H - 29))
    for i, k in enumerate(('hud_slot_selected', 'hud_slot', 'hud_slot', 'hud_slot', 'hud_slot_ult')):
        ui.alpha_composite(made[k][0], (W - 121 + i * 22 + (4 if i == 4 else 0), H - 26))
    ui.alpha_composite(made['hotbar_selection'][0], (hbx - 1, hby - 1))
    xp = Image.new('RGBA', (80, 3), (240, 192, 64, 255))
    ui.alpha_composite(xp, (hbx - 4, hby - 4))
    lvl = (W // 2 - 12, hby - 27)
    pw = lvl[0] - 6 - hbx
    for x in (hbx, lvl[0] + 24 + 6):
        ui.alpha_composite(nine(*made['hud_panel'], pw, 20), (x, hby - 25))
        ui.alpha_composite(nine(*made['hud_bar'], pw - 14, 6), (x + (10 if x == hbx else 4), hby - 13))
    ui.alpha_composite(made['hud_heart'][0], (hbx + 2, hby - 13))
    ui.alpha_composite(made['hud_gem'][0], (lvl[0] + 30 + pw - 9, hby - 13))
    ui.alpha_composite(made['hud_compass'][0], (hbx - 25, hby - 1))
    ui.alpha_composite(made['hud_level'][0], lvl)
    for i in range(4):
        ui.alpha_composite(nine(*made['hud_status'], 18, 18), (10 + i * 20, 4))
    sheet = Image.new('RGBA', (W * 3, H * 5 + 10), (40, 40, 40, 255))
    sheet.alpha_composite(ui.resize((W * 2, H * 2), Image.NEAREST), (0, 0))
    sheet.alpha_composite(ui.resize((W * 3, H * 3), Image.NEAREST), (0, H * 2 + 10))
    os.makedirs(os.path.join(HERE, 'preview'), exist_ok=True)
    sheet.convert('RGB').save(os.path.join(HERE, 'preview', 'hud_sheet.png'))
    print(len(made), 'sprites; tools/preview/hud_sheet.png')


if __name__ == '__main__':
    main()
