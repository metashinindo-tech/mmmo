"""カジノの景品の「見た目だけの装備」(帽子・外套)の立体(依頼者の指示 2026-11-21: お洒落に。方向 = 上品なファンタジー + カジノ)。

マインクラフトでのお洒落さの決まり(依頼者へ示した理解。docs/notes/p4-casino.md の ⑤):
- ドットの密度はスキンと同じ(1 単位 = 1 画素 = 頭の 1/8)。細かすぎる模様や滑らかな曲面は使わない。
- 形で見せる: 遠目で分かる大きな形(広いつば・高い山・長い裾)。体から 1〜2 画素はみ出す重ね着。
- 色は少なく: 地の色 1 つ + 金か白 + 差し色 1 つ。陰影は tools/gear3d.py の 9 段(暗い側は青紫へ、明るい側は黄へ色相をずらす)。
- 左右を崩す小物を 1 つ(羽根・挟んだ札・片肩)。
- 顔とスキンを隠さない。
形と塗りの道具は tools/gear3d.py(防具の立体と同じ。骨は armorHead・armorBody)。
python3 tools/gen_cosmetics.py  → tools/preview/cosmetics_hats.png・cosmetics_cloaks.png(前と後ろの斜め)
"""
import json
import os
import sys

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import gear3d as G  # noqa: E402

PREVIEW = os.path.join(HERE, 'preview')
OUT = os.path.join(PREVIEW, 'cosmetics')

G.MATS.update({
    'felt_navy': ((44, 56, 104), 'cloth'),
    'velvet_purple': ((92, 56, 136), 'cloth'),
    'velvet_green': ((38, 88, 70), 'cloth'),
    'velvet_crimson': ((150, 34, 48), 'cloth'),
    'silk_black': ((40, 38, 48), 'cloth'),
    'satin_red': ((176, 36, 46), 'cloth'),
    'plume_white': ((238, 234, 226), 'bone'),
    'fur_white': ((232, 226, 214), 'fur'),
    'card_white': ((244, 240, 230), 'bone'),
    'gem_red': ((220, 50, 62), 'gem'),
})


def card_pip(f, x, y, w, h):
    """挟んだ札: 表(北の面)の真ん中に赤い印、角に小さな点。"""
    if f != 'north':
        return None
    if (x, y) in ((1, 1), (w - 2, h - 2)):
        return (190, 30, 40)
    if abs(x - (w - 1) / 2) + abs(y - (h - 1) / 2) <= 0.6:
        return (190, 30, 40)
    return None


def gold_edge(f, x, y, w, h):
    """裾や縁の金の線(一番下の行)。"""
    if f in G.SIDES and y == h - 1:
        return (226, 186, 96)
    return None


def stitch(f, x, y, w, h):
    """布の縁の縫い目(下から 2 行目に 2 画素おきの明るい点)。"""
    if f in G.SIDES and y == h - 2 and x % 3 == 1:
        return 1
    return None


# ------------------------------------------------------------------ 帽子(骨 armorHead。頭は x・z が -4〜4、y が 24〜32)

def hat_cavalier(g):
    """羽根飾りのつば広帽: 紺のフェルト。左のつばを立てて金の留め具で留め、白い大きな羽根を後ろへ流す。"""
    h = 'armorHead'
    g.box(h, (-4.5, 31.5, -4.5), (9, 4.5, 9), 'felt_navy')                           # 山
    g.box(h, (-4, 36, -4), (8, 1, 8), 'felt_navy')                                   # 山の頂(少し小さく)
    g.box(h, (-4.75, 32, -4.75), (9.5, 1.5, 9.5), 'velvet_crimson')                  # 帯
    g.box(h, (-8, 31, -8), (13, 1, 16), 'felt_navy', pattern=stitch)                 # つば(右と前後)
    g.box(h, (5, 31, -7), (4.5, 1, 14), 'felt_navy', rot=(0, 0, -62), pivot=(5, 31.5, 0))   # 左のつばを立てる
    g.box(h, (5.4, 33, -1.2), (0.8, 2.4, 2.4), 'gold')                               # 留め具
    g.box(h, (6.2, 33.5, -1.5), (1, 4.5, 3.5), 'plume_white', rot=(-10, 0, 0), pivot=(6.2, 33.5, 0))     # 羽根(根元)
    g.box(h, (6.4, 37, -0.5), (1, 3.5, 5.5), 'plume_white', rot=(-24, 0, 0), pivot=(6.4, 37, 0))        # 羽根(中)
    g.box(h, (6.6, 38.6, 3.5), (1, 2.6, 5.5), 'plume_white', rot=(-44, 0, 0), pivot=(6.6, 38.6, 3.5))   # 羽根(先)
    g.box(h, (6.7, 36.6, 7.6), (0.8, 1.8, 3), 'velvet_crimson', rot=(-62, 0, 0), pivot=(6.7, 36.6, 7.6))   # 羽根の先の差し色


def hat_witch(g):
    """魔女帽: 紫のビロード。広いつばと段になった高い山、先は後ろへ折れる。金の帯と留め金、先に小さな星。"""
    h = 'armorHead'
    g.box(h, (-8, 31, -8), (16, 1, 16), 'velvet_purple', pattern=stitch)             # つば
    g.box(h, (-4.5, 32, -4.5), (9, 3, 9), 'velvet_purple')                           # 山(1 段目)
    g.box(h, (-3.5, 35, -3.5), (7, 3, 7), 'velvet_purple')
    g.box(h, (-2.5, 38, -2.5), (5, 3, 5), 'velvet_purple')
    g.box(h, (-1.5, 40.5, -1.5), (3, 3, 3), 'velvet_purple', rot=(-22, 0, 0), pivot=(0, 40.5, 0))      # 折れ始め
    g.box(h, (-1, 42.6, 0.4), (2, 2.6, 2), 'velvet_purple', rot=(-52, 0, 0), pivot=(0, 42.6, 1.4))     # 先
    g.box(h, (-0.5, 43.2, 2.8), (1, 2, 1), 'velvet_purple', rot=(-80, 0, 0), pivot=(0, 43.2, 3.3))
    g.box(h, (-4.75, 32.25, -4.75), (9.5, 1.5, 9.5), 'gold')                         # 帯
    g.box(h, (-1.5, 32, -5.2), (3, 2, 0.6), 'gold', step=1)                          # 留め金
    g.box(h, (-0.5, 32.5, -5.4), (1, 1, 0.4), 'velvet_purple')                       # 留め金の穴
    g.box(h, (-0.6, 40.6, 5.2), (1.2, 1.2, 1.2), 'gold', rot=(0, 0, 45), pivot=(0, 41.2, 5.8), glow=True)   # 先の星


def hat_top(g):
    """シルクハット(カジノ): 黒い絹に赤い繻子の帯。帯にトランプの札を 1 枚挟む。つばの左右を少し巻く。"""
    h = 'armorHead'
    g.box(h, (-6, 31.5, -6), (12, 1, 12), 'silk_black')                              # つば
    g.box(h, (-6.5, 32, -5), (1, 1, 10), 'silk_black')                               # つばの巻き(左右)
    g.box(h, (5.5, 32, -5), (1, 1, 10), 'silk_black')
    g.box(h, (-4.25, 32.5, -4.25), (8.5, 7, 8.5), 'silk_black')                      # 筒
    g.box(h, (-4.5, 39, -4.5), (9, 1, 9), 'silk_black', step=1)                      # 天(少し広がる)
    g.box(h, (-4.5, 32.5, -4.5), (9, 2, 9), 'satin_red')                             # 帯
    g.box(h, (1.6, 33, -4.9), (2.6, 3.6, 0.4), 'card_white', rot=(0, 0, -14), pivot=(2.9, 33, -4.7), pattern=card_pip)   # 挟んだ札
    g.box(h, (-4.7, 33, -1), (0.4, 1, 2), 'gold')                                    # 帯の横の金の飾り


def hat_crown(g):
    """小さな王冠: 金の輪に 5 つの山、正面に赤い宝石。中は深紅のビロード。頭の左へ寄せて傾けて載せる。"""
    h = 'armorHead'
    piv = (1.5, 32, 0)
    r = (0, 0, -14)
    def b(o, s, m, **kw):
        g.box(h, o, s, m, rot=r, pivot=piv, **kw)
    b((-1.5, 32, -3), (6, 2, 6), 'gold')                                             # 輪
    b((-1, 34, -2.5), (5, 1.5, 5), 'velvet_crimson')                                 # 中のビロード
    for (x, z) in ((-1.5, -3), (3.5, -3), (-1.5, 2), (3.5, 2)):
        b((x, 34, z), (1, 2.2, 1), 'gold')                                           # 四隅の山
    b((1, 34, -3), (1, 3, 1), 'gold', step=1)                                        # 正面の山
    b((1, 34, 2), (1, 2.6, 1), 'gold')                                               # 後ろの山
    b((1, 32.5, -3.3), (1, 1, 0.4), 'gem_red')                                       # 宝石
    b((-1.2, 32.6, -3.2), (0.6, 0.8, 0.3), 'plume_white')                            # 輪の真珠(左右)
    b((3.6, 32.6, -3.2), (0.6, 0.8, 0.3), 'plume_white')


# ------------------------------------------------------------------ 外套(骨 armorBody。胴は x -4〜4、y 12〜24、z -2〜2。後ろが +z)

def cloak_hooded(g):
    """フード付きの外套: 深緑のビロード。肩を覆い、背はふくらはぎまで。フードは下ろして首の後ろに溜め、裾と縁に金の線。金の留め具。"""
    b = 'armorBody'
    g.box(b, (-5.5, 20.4, -2.8), (11, 3.8, 5.8), 'velvet_green', pattern=gold_edge)  # 肩
    g.box(b, (-5, 11.5, 2), (10, 9.5, 1), 'velvet_green', rot=(5, 0, 0), pivot=(0, 21, 2.5))                       # 背(上)
    g.box(b, (-5.5, 2.5, 2), (11, 9.5, 1), 'velvet_green', rot=(9, 0, 0), pivot=(0, 21, 2.5), pattern=gold_edge)   # 背(下。少し広がる)
    g.box(b, (-5.6, 12, -2.7), (2, 8.6, 0.8), 'velvet_green', pattern=gold_edge)     # 前の合わせ(左右)
    g.box(b, (3.6, 12, -2.7), (2, 8.6, 0.8), 'velvet_green', pattern=gold_edge)
    g.box(b, (-3.5, 21.5, 1.6), (7, 3.6, 3.4), 'velvet_green', step=-1)              # 下ろしたフード
    g.box(b, (-4, 24.4, 1), (8, 1, 3.4), 'velvet_green')                             # フードの縁
    g.box(b, (-1.1, 21.2, -3.3), (2.2, 2.2, 0.6), 'gold')                            # 留め具
    g.box(b, (-0.5, 21.8, -3.5), (1, 1, 0.4), 'gem_red')
    for bone, x0 in (('armorRightArm', -8.6), ('armorLeftArm', 3.6)):                # 肩に掛かる布(腕と一緒に動く)
        g.box(bone, (x0, 19.6, -2.7), (5, 4.6, 5.4), 'velvet_green', pattern=gold_edge)


def cloak_half(g):
    """片肩のマント: 深紅のビロードを左肩から背へ。白い毛皮の襟と、右肩へ渡す金の鎖。"""
    b = 'armorBody'
    g.box(b, (0.5, 8.5, 2), (8, 13, 1), 'velvet_crimson', rot=(6, 0, -5), pivot=(4, 21.5, 2.5), pattern=gold_edge)   # 背
    g.box(b, (7.8, 9.5, -2.6), (1, 12, 5.6), 'velvet_crimson', rot=(0, 0, -4), pivot=(8, 21.5, 0), pattern=gold_edge)  # 左腕の外
    g.box(b, (3.2, 14, -3), (5.2, 7.5, 0.8), 'velvet_crimson', pattern=gold_edge)    # 前へ掛かる端
    g.box(b, (0.5, 21, -3.3), (8.2, 3.2, 6.6), 'fur_white')                          # 毛皮の襟
    g.box(b, (-4.6, 20.6, -2.9), (5.4, 0.7, 0.5), 'gold', rot=(0, 0, 10), pivot=(0.5, 21, -2.7))   # 鎖
    g.box(b, (-5.4, 20.6, -3.1), (1.6, 1.6, 0.6), 'gold', step=1)                    # 右肩の留め具
    g.box(b, (-5, 21, -3.3), (0.8, 0.8, 0.4), 'gem_red')
    g.box('armorLeftArm', (3.6, 19.4, -2.8), (5.2, 4.8, 5.6), 'velvet_crimson', pattern=gold_edge)   # 左肩に掛かる布(腕と一緒に動く)


def cloak_casino(g):
    """カジノのケープ: 黒い絹の短いケープに赤い裏地。高い襟、背は燕尾の 2 本。胸に金の鎖と赤い菱の留め具。"""
    b = 'armorBody'
    g.box(b, (-6.5, 16.5, -3.2), (13, 6.6, 6.4), 'silk_black')                       # ケープ
    g.box(b, (-6.3, 16, -3), (12.6, 0.6, 6), 'satin_red')                            # 裾からのぞく裏地
    g.box(b, (-4.6, 7, 2.3), (4.2, 9.5, 0.8), 'silk_black', rot=(7, 0, 3), pivot=(-2.5, 16.5, 2.7), pattern=gold_edge)   # 燕尾(左右)
    g.box(b, (0.4, 7, 2.3), (4.2, 9.5, 0.8), 'silk_black', rot=(7, 0, -3), pivot=(2.5, 16.5, 2.7), pattern=gold_edge)
    g.box(b, (-4.6, 23, 1.6), (9.2, 5, 1), 'silk_black')                             # 高い襟(後ろ)
    g.box(b, (-5.4, 23, -1.4), (1, 4.2, 3.6), 'silk_black', rot=(0, 0, 8), pivot=(-5, 23, 0))    # 襟(左右。外へ開く)
    g.box(b, (4.4, 23, -1.4), (1, 4.2, 3.6), 'silk_black', rot=(0, 0, -8), pivot=(5, 23, 0))
    g.box(b, (-4.2, 23.2, 1.3), (8.4, 4.6, 0.4), 'satin_red')                        # 襟の裏地
    for bone, x0 in (('armorRightArm', -8.7), ('armorLeftArm', 3.7)):                # 肩を覆う部分(腕と一緒に動く)
        g.box(bone, (x0, 17.5, -3), (5, 6.6, 6), 'silk_black')
        g.box(bone, (x0 + 0.2, 17, -2.8), (4.6, 0.6, 5.6), 'satin_red')
    g.box(b, (-3, 21, -3.5), (6, 0.6, 0.4), 'gold')                                  # 鎖
    g.box(b, (-1, 20, -3.7), (2, 2, 0.5), 'gem_red', rot=(0, 0, 45), pivot=(0, 21, -3.5))   # 赤い菱


HATS = [('hat_cavalier', hat_cavalier, '羽根飾りのつば広帽'), ('hat_witch', hat_witch, '魔女帽'), ('hat_top', hat_top, 'シルクハット'), ('hat_crown', hat_crown, '小さな王冠')]
CLOAKS = [('cloak_hooded', cloak_hooded, 'フード付きの外套'), ('cloak_half', cloak_half, '片肩のマント'), ('cloak_casino', cloak_casino, 'カジノのケープ')]


def sheet(items, out, views, size=330):
    from geoshot import shot
    os.makedirs(OUT, exist_ok=True)
    rows = []
    for name, fn, _ in items:
        g = G.Gear(name)
        G.mannequin(g)
        fn(g)
        geo, img, glow = G.build(g)
        gp, tp, glp = (os.path.join(OUT, name + ext) for ext in ('.geo.json', '.png', '_glow.png'))
        json.dump(geo, open(gp, 'w'), indent=1)
        img.save(tp)
        has_glow = glow.getbbox() is not None
        if has_glow:
            glow.save(glp)
        row = Image.new('RGB', (size * len(views), size), (58, 60, 66))
        for i, (yaw, pitch) in enumerate(views):
            p = os.path.join(OUT, '_v.png')
            shot(gp, tp, p, yaw=yaw, pitch=pitch, size=size, glow_path=glp if has_glow else None, bg=(58, 60, 66))
            row.paste(Image.open(p).convert('RGB'), (size * i, 0))
            os.remove(p)
        rows.append(row)
        print(name, 'cubes', len(g.cubes) - 6, 'tex', img.size)
    full = Image.new('RGB', (rows[0].width, size * len(rows)), (40, 40, 44))
    d = ImageDraw.Draw(full)
    for i, r in enumerate(rows):
        full.paste(r, (0, size * i))
        d.text((6, size * i + 4), str(i + 1), fill=(255, 255, 255))
    full.save(os.path.join(PREVIEW, out))


def main():
    sheet(HATS, 'cosmetics_hats.png', ((205, 14), (150, 14), (25, 18)))
    sheet(CLOAKS, 'cosmetics_cloaks.png', ((205, 12), (25, 14), (330, 14)))


if __name__ == '__main__':
    main()
