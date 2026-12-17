"""防具の作り直し(依頼者の指示 2026-12-08「次は防具の作り直し」→「一旦回した箱で作ってみよう」→「型ごとに共通でやってみよう」)。

GeckoLib 4.7.5.1 は箱しか描かない(PolyMesh は読むだけ)ので、箱を傾けて重ね、丸み・反り・板の重なりを出す。
形は型ごとに 1 つ(全ての見た目で共通)。見た目ごとの違いは素材の色と模様だけ(tools/gen_armor_shared.py が見た目ごとに絵を塗る)。
そのため組み立て関数は素材の名前だけを P から取り、形(位置・大きさ・回転)は P によって変えない。主題の飾りは付けない。
絵は 1 単位 = DENS 画素(今までの 2 倍の細かさ)。骨の名前と位置は gen_gear3d.ARMOR_BONES のまま。
外套の下の鎧(_under)で消す肩の飾りは tag='shoulder' の箱(傾けた箱は origin が見た目の位置と違うため、高さでは決めない)。
座標: 1 = 1/16 ブロック。前 = z 負(north)、右 = x 負。頭 x -4..4 / y 24..32 / z -4..4、胴 x -4..4 / y 12..24 / z -2..2、
右腕 x -8..-4 / y 12..24、右脚 x -4..0 / y 0..12。
P の素材: metal metal2 trim leather leather2 cloth gem wood fur(地域の毛皮)、rgb(名前)。決まった素材: mail cloth_black cloth_white
porcelain bone bandage leaf fur_white。
"""
import math

DENS = 2
H, B, RA, RL, RB = 'armorHead', 'armorBody', 'armorRightArm', 'armorRightLeg', 'armorRightBoot'


class Kit:
    """箱を置く道具(a = gen_gear3d.Armor、GG = gen_gear3d)。"""

    def __init__(self, a, GG):
        self.a, self.GG = a, GG

    def box(self, bone, origin, size, mat, **kw):
        kw.setdefault('dens', DENS)
        self.a.box(bone, tuple(origin), tuple(size), mat, **kw)

    def pair(self, bone, origin, size, mat, **kw):
        kw.setdefault('dens', DENS)
        self.a.pair(bone, tuple(origin), tuple(size), mat, **kw)

    def put(self, bone, origin, size, mat, **kw):
        (self.pair if 'Right' in bone else self.box)(bone, origin, size, mat, **kw)

    def cbox(self, bone, c, size, mat, **kw):
        """中心 c の箱(回すなら中心で)。"""
        o = tuple(c[i] - size[i] / 2 for i in range(3))
        if kw.get('rot') and 'pivot' not in kw:
            kw['pivot'] = tuple(c)
        self.put(bone, o, size, mat, **kw)

    def octo(self, bone, cx, cz, y0, h, rx, rz, ch, mat, **kw):
        """縦の角を落とした箱(八角の柱): 中心 (cx, cz)、半幅 rx・rz、角の落とし ch。"""
        self.put(bone, (cx - rx + ch, y0, cz - rz), (2 * (rx - ch), h, 2 * rz), mat, **kw)
        kw2 = {k: v for k, v in kw.items() if k != 'pattern'}
        self.put(bone, (cx - rx, y0, cz - rz + ch), (2 * rx, h, 2 * (rz - ch)), mat, **kw2)
        s = ch * math.sqrt(2)
        for sx in (-1, 1):
            for sz in (-1, 1):
                c = (cx + sx * (rx - ch), y0 + h / 2, cz + sz * (rz - ch))
                self.put(bone, (c[0] - s / 2, y0, c[2] - s / 2), (s, h, s), mat, rot=(0, 45, 0), pivot=c, **kw2)

    def dome(self, bone, cx, cz, y0, rx, rz, layers, mat, mat_top=None):
        """段々にすぼむ頂(layers: [(高さ, 縮み)…])。"""
        y = y0
        for k, (hh, sh) in enumerate(layers):
            m = mat_top if (mat_top and k == len(layers) - 1) else mat
            self.octo(bone, cx, cz, y, hh, rx - sh, rz - sh, min(1.4, (rx - sh) * 0.35), m)
            y += hh
        return y


# ------------------------------------------------------------------ 兜(armorHead)
def helm_great(k, P):
    GG, tr = k.GG, P.rgb(P.trim)
    k.octo(H, 0, 0, 24.2, 7.6, 4.6, 4.6, 1.3, P.metal)
    k.dome(H, 0, 0, 31.8, 4.6, 4.6, [(0.9, 0.4), (0.7, 1.2), (0.5, 2.4)], P.metal, P.metal2)
    k.box(H, (-0.45, 32.6, -4.5), (0.9, 1.3, 9.0), P.trim, pattern=GG.dots(tr, 2, 0))
    k.box(H, (-4.3, 28.4, -4.85), (8.6, 1.0, 0.4), 'cloth_black')
    for s in (-1, 1):
        for (y0, hh) in ((29.4, 2.4), (24.3, 4.1)):
            k.cbox(H, (s * 2.25, y0 + hh / 2, -4.95), (4.7, hh, 0.7), P.metal, rot=(0, -s * 14, 0), pivot=(0, y0 + hh / 2, -5.45),
                   pattern=GG.dots((24, 22, 30), 2, 1) if (y0 < 28 and s < 0) else None)
    k.box(H, (-0.5, 24.3, -5.75), (1.0, 7.4, 0.6), P.metal2)
    k.box(H, (-4.85, 29.3, -4.85), (9.7, 0.6, 9.7), P.trim)
    k.box(H, (-4.8, 24.0, -4.8), (9.6, 0.6, 9.6), P.metal2)
    for s in (-1, 1):
        k.box(H, (s * 4.8 - (0.7 if s > 0 else 0), 26.5, -0.9), (0.7, 1.8, 1.8), P.trim)
    k.box(H, (-0.6, 33.6, -0.2), (1.2, 2.6, 1.2), P.metal2)
    k.box(H, (-0.9, 35.4, -0.5), (1.8, 1.4, 4.6), P.cloth, rot=(-28, 0, 0), pivot=(0, 35.6, 0))
    k.box(H, (-0.7, 34.2, 3.4), (1.4, 1.2, 3.2), P.cloth, rot=(-55, 0, 0), pivot=(0, 35.0, 3.6))


def helm_kettle(k, P):
    GG, tr = k.GG, P.rgb(P.trim)
    # 鎖の頭巾(頬と首)
    k.octo(H, 0, 0, 22.4, 7.0, 4.65, 4.65, 1.2, 'mail')
    k.box(H, (-3.4, 25.0, -4.75), (6.8, 4.2, 0.3), 'cloth_black')
    # 鉢と広い鍔(縁は少し下へ反る)
    k.octo(H, 0, 0, 29.2, 2.6, 4.6, 4.6, 1.4, P.metal)
    k.dome(H, 0, 0, 31.8, 4.6, 4.6, [(1.0, 0.6), (0.7, 1.6), (0.4, 2.8)], P.metal, P.metal2)
    k.octo(H, 0, 0, 29.0, 0.7, 6.4, 6.4, 2.2, P.metal2, pattern=GG.dots(tr, 3, 0))
    for s in (-1, 1):
        k.cbox(H, (s * 6.6, 28.9, 0), (1.4, 0.5, 9.6), P.metal2, rot=(0, 0, s * 25))
        k.cbox(H, (0, 28.9, s * 6.6), (9.6, 0.5, 1.4), P.metal2, rot=(-s * 25, 0, 0))
    k.box(H, (-4.75, 29.7, -4.75), (9.5, 0.9, 9.5), P.leather2)
    k.box(H, (-0.4, 31.8, -4.3), (0.8, 2.2, 8.6), P.trim)


def helm_sallet(k, P):
    GG = k.GG
    k.octo(H, 0, 0.2, 25.0, 7.8, 4.7, 4.8, 1.4, P.metal, pattern=GG.slit)
    k.dome(H, 0, 0.2, 32.8, 4.7, 4.8, [(0.9, 0.6), (0.5, 1.8)], P.metal)
    k.box(H, (-0.5, 33.0, -4.2), (1.0, 1.6, 8.8), P.trim)                                  # 稜
    k.cbox(H, (0, 24.4, 5.1), (8.2, 1.2, 3.4), P.metal, rot=(-22, 0, 0), pivot=(0, 25.0, 4.0))   # 後ろへ伸びる尾
    k.cbox(H, (0, 23.2, 6.4), (7.4, 0.9, 2.0), P.metal2, rot=(-34, 0, 0), pivot=(0, 24.0, 5.6))
    k.cbox(H, (0, 24.0, -4.9), (9.4, 3.2, 0.9), P.metal2, rot=(10, 0, 0), pivot=(0, 25.6, -4.6))   # 顎当て
    for s in (-1, 1):
        k.cbox(H, (s * 4.9, 24.0, -2.2), (0.9, 3.2, 4.0), P.metal2, rot=(0, s * 10, 0))
    k.box(H, (-4.9, 28.6, -4.95), (9.8, 0.5, 0.3), P.trim)


def helm_barbute(k, P):
    GG = k.GG
    k.octo(H, 0, 0, 23.4, 9.0, 4.8, 4.8, 1.5, P.metal, pattern=GG.tslot)
    k.dome(H, 0, 0, 32.4, 4.8, 4.8, [(0.8, 0.7), (0.5, 1.9)], P.metal)
    k.box(H, (-0.5, 32.6, -3.4), (1.0, 1.9, 6.8), P.metal2)
    for s in (-1, 1):
        k.cbox(H, (s * 1.6, 27.0, -4.95), (2.2, 5.6, 0.5), P.metal, rot=(0, -s * 12, 0))   # 頬の張り出し
        k.box(H, (s * 4.85 - (0.4 if s > 0 else 0), 23.6, -1.1), (0.4, 2.2, 2.2), P.trim)
    k.box(H, (-4.9, 23.2, -4.9), (9.8, 0.6, 9.8), P.trim)


def helm_circlet(k, P):
    GG, gem = k.GG, P.rgb(P.gem)
    k.octo(H, 0, 0, 28.6, 1.4, 4.55, 4.55, 1.3, P.trim, pattern=GG.dots(gem, 3, 0))
    k.cbox(H, (0, 30.0, -4.85), (2.0, 2.4, 0.6), P.gem, rot=(0, 0, 45), glow=True)
    k.cbox(H, (0, 30.0, -4.65), (3.0, 1.0, 0.4), P.trim)
    for s in (-1, 1):                                                                       # 枝のように伸びる飾り
        k.cbox(H, (s * 4.5, 31.4, -1.2), (0.8, 3.4, 0.8), P.wood, rot=(0, 0, -20 * s))
        k.cbox(H, (s * 5.5, 33.3, -0.9), (0.7, 2.4, 0.7), P.wood, rot=(0, 0, -42 * s))
        k.cbox(H, (s * 5.0, 32.2, -2.0), (1.6, 0.5, 1.2), 'leaf', rot=(0, 30 * s, 20 * s))
        k.cbox(H, (s * 6.1, 34.4, -0.6), (1.4, 0.5, 1.0), 'leaf', rot=(0, -20 * s, 35 * s))
    # 後ろへ垂れる布(2 枚を少し開いて)
    for s in (-1, 1):
        k.cbox(H, (s * 2.3, 26.2, 4.9), (4.4, 8.6, 0.5), P.cloth, rot=(8, s * 8, 0), pivot=(s * 2.3, 30.4, 4.6))


def helm_hood(k, P):
    GG = k.GG
    k.octo(H, 0, 0.2, 23.0, 9.4, 4.85, 4.95, 1.6, P.cloth)
    k.dome(H, 0, 0.6, 32.4, 4.85, 4.6, [(1.0, 0.8), (0.6, 2.0)], P.cloth)
    k.cbox(H, (0, 33.2, 4.0), (3.4, 1.4, 3.6), P.cloth, rot=(-30, 0, 0))                     # 後ろへ尖る
    k.box(H, (-4.2, 24.8, -5.0), (8.4, 6.8, 0.3), 'cloth_black')
    k.cbox(H, (0, 31.6, -5.1), (8.8, 0.8, 0.8), P.cloth)                                      # 縁の折り返し
    for s in (-1, 1):
        k.cbox(H, (s * 4.6, 28.0, -4.9), (0.8, 7.0, 0.8), P.cloth)
    k.octo(H, 0, 0.2, 22.2, 1.4, 5.1, 5.2, 1.6, P.cloth)                                     # 首の巻き
    k.box(H, (-4.4, 29.4, -4.6), (8.8, 0.8, 0.2), P.metal, pattern=GG.dots(P.rgb(P.trim), 3, 0))


def helm_turban(k, P):
    k.octo(H, 0, 0, 27.0, 5.4, 4.8, 4.8, 1.6, P.cloth)
    for j in range(4):                                                                     # 斜めに巻いた布
        k.cbox(H, (0, 28.0 + j * 1.35, 0), (10.0 - j * 0.6, 1.1, 10.0 - j * 0.6), 'cloth_white' if j % 2 else P.cloth,
               rot=(0, j * 8, 6 if j % 2 else -6))
    k.dome(H, 0, 0, 32.4, 4.4, 4.4, [(0.8, 0.8), (0.6, 2.0)], P.cloth)
    k.cbox(H, (0, 31.4, -5.2), (2.0, 2.0, 0.6), P.gem, rot=(0, 0, 45), glow=True)            # 額の宝石
    k.cbox(H, (0, 31.4, -5.0), (2.8, 2.8, 0.4), P.trim, rot=(0, 0, 45))
    k.cbox(H, (0.6, 34.2, -4.8), (0.9, 3.0, 0.4), 'cloth_white', rot=(-10, 0, -15))          # 羽飾り
    k.cbox(H, (0, 24.6, -4.95), (9.2, 3.6, 0.5), P.cloth, rot=(-6, 0, 0))                    # 口元の覆い
    k.cbox(H, (0, 24.6, 4.6), (9.2, 6.2, 0.9), P.cloth, rot=(10, 0, 0), pivot=(0, 27.6, 4.3))   # 首の後ろの垂れ


def helm_spike(k, P):
    GG = k.GG
    k.octo(H, 0, 0, 25.0, 7.0, 4.75, 4.75, 1.5, P.metal, pattern=GG.lamellar)
    y = k.dome(H, 0, 0, 32.0, 4.75, 4.75, [(1.0, 1.0), (0.9, 2.0), (0.8, 3.0)], P.metal, P.metal2)
    k.octo(H, 0, 0, y, 1.6, 0.75, 0.75, 0.25, P.trim)
    k.octo(H, 0, 0, y + 1.6, 1.4, 0.4, 0.4, 0.12, P.trim)                                      # 頂の尖り
    # 鎖の垂れ(頬・首)
    k.octo(H, 0, 0, 22.4, 3.4, 4.95, 4.95, 1.6, 'mail')
    k.box(H, (-3.4, 23.0, -5.0), (6.8, 2.8, 0.3), 'cloth_black')
    k.cbox(H, (0, 28.0, -5.3), (1.0, 5.2, 0.8), P.metal2)                                       # 鼻当て
    k.box(H, (-4.95, 25.0, -4.95), (9.9, 0.6, 9.9), P.trim)


def helm_horned(k, P):
    GG = k.GG
    k.octo(H, 0, 0, 24.4, 8.0, 4.9, 4.9, 1.6, P.metal, pattern=GG.slit)
    k.dome(H, 0, 0, 32.4, 4.9, 4.9, [(0.9, 0.9), (0.5, 2.2)], P.metal)
    k.octo(H, 0, 0, 24.0, 1.4, 5.2, 5.2, 1.7, 'fur_white')
    k.box(H, (-0.5, 24.6, -5.5), (1.0, 6.4, 0.6), P.metal2)
    for s in (-1, 1):                                                                       # 角(外へ、上へ反る)
        pts = [(5.2, 30.6, 0.0, 2.0, 0), (6.9, 31.3, 0.1, 1.8, -25), (8.1, 32.8, 0.2, 1.5, -50), (8.6, 34.6, 0.3, 1.2, -75), (8.5, 36.2, 0.4, 0.9, -95)]
        for x, y, z, r, ang in pts:
            k.cbox(H, (s * x, y, z), (r * 1.25, r, r), 'bone', rot=(0, 0, -s * ang) if ang else None)


def helm_fur_hood(k, P):
    k.octo(H, 0, 0, 23.0, 10.0, 5.0, 5.0, 1.8, P.fur)
    k.dome(H, 0, 0, 33.0, 5.0, 5.0, [(0.8, 1.0)], P.fur)
    k.box(H, (-4.2, 24.4, -5.15), (8.4, 6.6, 0.3), 'cloth_black')
    k.octo(H, 0, 0, 23.0, 2.0, 5.5, 5.5, 1.9, 'fur_white')
    for s in (-1, 1):                                                                       # 獣の耳(少し外へ)
        k.cbox(H, (s * 3.0, 34.4, -0.6), (2.2, 2.4, 1.4), P.fur, rot=(0, 0, -s * 15))
        k.cbox(H, (s * 3.0, 34.3, -1.2), (1.2, 1.6, 0.3), 'porcelain', rot=(0, 0, -s * 15))
    k.cbox(H, (0, 31.8, -5.6), (8.0, 2.2, 1.8), P.fur, rot=(12, 0, 0))                      # 獣の鼻先
    for s in (-1, 1):
        k.cbox(H, (s * 3.0, 30.6, -6.2), (1.0, 1.0, 0.5), 'porcelain', rot=(0, 0, 45))          # 牙
    k.cbox(H, (0, 27.0, 5.0), (8.6, 8.0, 1.2), P.fur, rot=(10, 0, 0), pivot=(0, 31.0, 4.6))   # 背へ垂れる毛皮


def helm_mask(k, P):
    GG = k.GG
    k.octo(H, 0, 0.2, 23.0, 9.4, 4.8, 4.9, 1.6, P.cloth)
    k.dome(H, 0, 0.2, 32.4, 4.8, 4.9, [(1.0, 1.0), (0.6, 2.4)], P.cloth)
    k.cbox(H, (0, 27.2, -5.0), (8.0, 7.6, 0.6), 'porcelain', pattern=GG.eyes)
    for s in (-1, 1):
        k.cbox(H, (s * 3.6, 27.4, -4.6), (1.4, 7.2, 0.5), 'porcelain', rot=(0, s * 30, 0))     # 面の丸み
    k.cbox(H, (0, 27.0, -5.45), (1.0, 2.2, 0.5), 'porcelain')
    k.cbox(H, (0, 31.4, -5.25), (8.6, 0.9, 0.5), P.trim)
    k.cbox(H, (0, 24.0, -5.25), (5.0, 0.6, 0.4), P.trim)


def helm_wrapped(k, P):
    k.octo(H, 0, 0, 23.4, 9.2, 4.6, 4.6, 1.5, 'bandage')
    for j in range(4):
        k.cbox(H, (0, 25.0 + j * 2.0, 0), (9.8, 0.8, 9.8), 'bandage', rot=(0, 0, 6 if j % 2 else -6))
    k.box(H, (-3.5, 28.0, -4.95), (7.0, 1.0, 0.4), 'cloth_black')
    k.cbox(H, (0, 33.4, -4.8), (1.8, 1.8, 0.5), P.gem, rot=(0, 0, 45), glow=True)
    k.cbox(H, (3.6, 24.2, -0.2), (2.6, 1.0, 1.0), 'bandage', rot=(0, 0, -30))
    k.dome(H, 0, 0, 32.6, 4.6, 4.6, [(0.8, 1.0)], 'bandage')


def helm_skull(k, P):
    GG = k.GG
    k.octo(H, 0, 0, 24.0, 8.5, 4.75, 4.75, 1.6, 'porcelain', pattern=GG.eyes)
    k.dome(H, 0, 0, 32.5, 4.75, 4.75, [(0.9, 1.0), (0.5, 2.4)], 'porcelain')
    k.cbox(H, (0, 23.4, -4.75), (8.0, 1.8, 1.0), 'porcelain', pattern=lambda f, x, y, w, hh: (30, 26, 30) if f == 'north' and x % 2 == 1 else None)   # 歯
    k.cbox(H, (0, 25.8, 3.0), (9.8, 8.0, 3.6), P.cloth)                                    # 頭巾
    for s in (-1, 1):                                                                       # 小さな角
        k.cbox(H, (s * 5.4, 30.6, -1.6), (2.0, 1.5, 1.5), 'porcelain', rot=(0, 0, -s * 20))
        k.cbox(H, (s * 6.5, 31.6, -1.8), (1.5, 1.5, 1.2), 'porcelain', rot=(0, 0, -s * 45))


# ------------------------------------------------------------------ 胴と腕(armorBody / armorRightArm)
def _pauldron(k, P, mats, top=None):
    """肩当て: 外へ傾けた板を段々に重ねる(外套の下では消す)。mats: 3 段の素材。"""
    GG, tr = k.GG, P.rgb(P.trim)
    for j, (y, ang, w) in enumerate(((22.2, 8, 5.6), (20.7, 16, 5.3), (19.2, 24, 4.8))):
        k.pair(RA, (-4.4 - w, y, -3.1 + j * 0.1), (w, 1.9, 6.2 - j * 0.2), mats[j], rot=(0, 0, ang), pivot=(-5.0, y + 1.0, 0),
               tag='shoulder', pattern=GG.edge_rivets(tr) if j == 0 else None)
    k.pair(RA, (-8.9, 23.4, -2.9), (5.4, 1.3, 5.8), top or mats[0], rot=(0, 0, 6), pivot=(-5.0, 24.0, 0), tag='shoulder')


def _cuff(k, mat, y=12.0, h=2.4, r=2.55, **kw):
    k.pair(RA, (-6 - r, y, -r), (2 * r, h, 2 * r), mat, **kw)


def chest_plate(k, P):
    GG, tr = k.GG, P.rgb(P.trim)
    k.octo(B, 0, 0, 13.0, 11.0, 4.6, 2.7, 0.9, P.metal)
    for s in (-1, 1):
        k.cbox(B, (s * 2.3, 19.0, -2.75), (4.8, 9.6, 0.8), P.metal, rot=(-4, -s * 12, 0), pivot=(0, 19.0, -3.2), pattern=GG.edge_rivets(tr))
    k.box(B, (-0.4, 14.4, -3.75), (0.8, 9.2, 0.6), P.metal2)
    k.box(B, (-4.0, 23.4, -2.9), (8.0, 1.0, 5.8), P.metal2)
    k.box(B, (-3.2, 24.2, -2.5), (6.4, 0.8, 5.0), P.metal)
    k.box(B, (-4.85, 12.6, -2.95), (9.7, 1.2, 5.9), P.leather2)
    k.box(B, (-0.9, 12.4, -3.25), (1.8, 1.6, 0.4), P.trim)
    for j in range(3):
        w, d = 9.8 + j * 0.5, 6.0 + j * 0.4
        k.box(B, (-w / 2, 11.4 - j * 1.5, -d / 2), (w, 1.6, d), P.metal if j % 2 == 0 else P.metal2, pattern=GG.edge_rivets(tr) if j == 0 else None)
    k.box(B, (-1.8, 7.4, -3.6), (3.6, 5.2, 0.3), P.cloth, rot=(6, 0, 0), pivot=(0, 12.6, -3.4))
    _pauldron(k, P, (P.metal, P.metal2, P.metal))
    k.pair(RA, (-9.1, 24.4, -0.4), (3.2, 0.9, 0.8), P.trim, rot=(0, 0, 6), pivot=(-5.0, 24.0, 0), tag='shoulder')
    k.pair(RA, (-8.35, 16.8, -2.35), (4.7, 1.8, 4.7), P.metal2, pattern=GG.G.lames)
    k.pair(RA, (-8.7, 14.4, -2.7), (5.4, 2.4, 5.4), P.metal)
    k.pair(RA, (-9.35, 14.6, -1.1), (0.8, 2.0, 2.2), P.trim, rot=(0, 0, -18), pivot=(-8.7, 15.6, 0))
    k.pair(RA, (-8.55, 12.0, -2.55), (5.1, 2.4, 5.1), P.metal2, pattern=GG.edge_rivets(tr))


def chest_brigandine(k, P):
    GG, tr = k.GG, P.rgb(P.trim)
    k.octo(B, 0, 0, 9.0, 4.0, 4.8, 2.75, 0.9, 'mail')
    k.octo(B, 0, 0, 12.6, 11.0, 4.65, 2.65, 0.9, P.cloth, pattern=GG.grid_studs(tr))
    for s in (-1, 1):                                                                       # 前の打ち合わせ(斜めの縁)
        k.cbox(B, (s * 1.2, 18.0, -2.8), (0.6, 10.0, 0.3), P.leather2, rot=(0, 0, s * 8))
    k.box(B, (-4.85, 12.6, -2.85), (9.7, 1.5, 5.7), P.leather2)
    k.box(B, (-0.75, 12.35, -3.05), (1.5, 2.0, 0.4), P.trim)
    k.octo(B, 0, 0, 22.4, 2.0, 5.1, 3.2, 1.1, P.fur)
    k.pair(RA, (-8.4, 14.6, -2.4), (4.8, 8.0, 4.8), 'mail')
    k.pair(RA, (-8.8, 20.8, -2.8), (5.6, 2.6, 5.6), P.metal2, rot=(0, 0, 10), pivot=(-6, 22, 0), tag='shoulder', pattern=GG.edge_rivets(tr))
    k.pair(RA, (-9.0, 19.4, -2.6), (5.2, 1.8, 5.2), P.metal2, rot=(0, 0, 20), pivot=(-6, 20.3, 0), tag='shoulder')
    _cuff(k, P.leather, 12.0, 3.0, 2.5, pattern=GG.grid_studs(tr))


def chest_lamellar(k, P):
    GG, gem = k.GG, P.rgb(P.gem)
    k.octo(B, 0, 0, 11.0, 13.0, 4.7, 2.9, 1.0, P.metal, pattern=GG.lamellar)
    for j in range(2):                                                                     # 下へ開く札の裾
        w, d = 10.0 + j * 0.6, 6.0 + j * 0.4
        k.box(B, (-w / 2, 9.4 - j * 1.8, -d / 2), (w, 2.0, d), P.metal2 if j == 0 else P.metal, pattern=GG.lamellar)
    k.box(B, (-4.95, 13.0, -3.1), (9.9, 1.5, 6.2), P.cloth)
    k.box(B, (-0.75, 12.75, -3.4), (1.5, 2.0, 0.4), P.trim)
    k.octo(B, 0, 0, 22.0, 2.2, 4.1, 3.2, 1.0, P.cloth)
    k.cbox(B, (0, 19.7, -3.25), (2.6, 2.6, 0.5), P.trim, rot=(0, 0, 45), pattern=lambda f, x, y, w, h: gem if f == 'north' and abs(x - w // 2) + abs(y - h // 2) <= 1 else None)
    for j in range(3):                                                                     # 札を重ねた肩
        k.pair(RA, (-4.2 - 5.6, 22.4 - j * 2.0, -2.85 + j * 0.05), (5.6, 2.2, 5.7 - j * 0.1), P.metal, rot=(0, 0, 8 + j * 8),
               pivot=(-4.8, 23.4 - j * 2.0, 0), tag='shoulder', pattern=GG.lamellar)
    _cuff(k, P.leather, 12.0, 3.5, 2.5, pattern=GG.dots(P.rgb(P.trim), 2, 1))


def chest_scale(k, P):
    GG = k.GG
    k.octo(B, 0, 0, 11.0, 13.0, 4.7, 2.9, 1.0, P.metal, pattern=GG.scales)
    k.box(B, (-5.0, 9.0, -3.0), (10.0, 2.5, 6.0), P.leather2)
    for s in (-1, 1):
        k.cbox(B, (s * 2.6, 8.4, -3.0), (3.8, 3.4, 0.4), P.metal, rot=(8, 0, 0), pivot=(s * 2.6, 10.0, -3.0), pattern=GG.scales)
    k.box(B, (-4.95, 13.0, -3.1), (9.9, 1.2, 6.2), P.leather2)
    k.octo(B, 0, 0, 22.4, 2.0, 4.5, 3.3, 1.0, P.trim)
    for j in range(2):
        k.pair(RA, (-4.2 - 5.8, 21.8 - j * 2.6, -2.95), (5.8, 2.9, 5.9), P.metal, rot=(0, 0, 10 + j * 10), pivot=(-4.8, 23 - j * 2.6, 0),
               tag='shoulder', pattern=GG.scales)
    _cuff(k, P.leather, 12.0, 3.5, 2.5, pattern=GG.G.wrap)


def chest_leather(k, P):
    GG, tr = k.GG, P.rgb(P.trim)
    k.octo(B, 0, 0, 11.5, 12.5, 4.6, 2.6, 0.9, P.leather)
    k.box(B, (-4.85, 12.5, -2.85), (9.7, 1.5, 5.7), P.leather2)
    k.box(B, (-0.75, 12.25, -3.05), (1.5, 2.0, 0.4), P.trim)
    k.cbox(B, (0, 18.2, -2.85), (1.0, 11.0, 0.4), P.leather2, rot=(0, 0, 38))               # 斜めの革紐
    k.cbox(B, (-2.6, 20.8, -3.05), (1.2, 1.2, 0.3), P.trim)
    k.octo(B, 0, 0, 22.4, 2.0, 5.0, 3.1, 1.1, P.cloth)
    k.cbox(B, (3.4, 10.0, -2.9), (2.0, 5.0, 0.5), P.cloth, rot=(6, 0, -6), pivot=(3.4, 12.5, -2.9))   # 腰の垂れ
    k.cbox(B, (3.4, 9.0, 3.0), (2.4, 3.0, 1.6), P.leather2)                                  # 腰の袋
    k.pair(RA, (-8.7, 20.0, -2.7), (5.4, 4.0, 5.4), P.leather, rot=(0, 0, 10), pivot=(-6, 22, 0), tag='shoulder', pattern=GG.dots(tr, 2, 1))
    _cuff(k, P.leather2, 12.0, 3.5, 2.5, pattern=GG.G.wrap)


def chest_robe(k, P):
    GG, tr = k.GG, P.rgb(P.trim)
    k.octo(B, 0, 0, 12.0, 12.0, 4.6, 2.6, 0.9, P.cloth)
    for j in range(3):                                                                     # 下へ開く裾
        w, d = 9.4 + j * 0.8, 5.4 + j * 0.6
        k.box(B, (-w / 2, 9.0 - j * 2.0, -d / 2), (w, 2.4, d), P.cloth)
    k.box(B, (-1.0, 5.2, -3.55), (2.0, 18.6, 0.4), P.trim)                                     # 前の縁取り
    k.box(B, (-4.85, 12.5, -2.85), (9.7, 1.5, 5.7), P.leather2)
    k.cbox(B, (0, 13.25, -3.05), (1.4, 1.4, 0.4), P.gem, rot=(0, 0, 45), glow=True)
    k.octo(B, 0, 0, 22.0, 2.5, 5.0, 3.1, 1.1, P.metal, pattern=GG.dots(tr, 3, 0))           # 喉当て
    k.cbox(B, (0, 14.4, 3.1), (8.8, 18.0, 0.8), P.cloth, rot=(5, 0, 0), pivot=(0, 23.4, 2.8))  # 背の外套
    k.pair(RA, (-9.0, 19.5, -2.9), (5.8, 4.5, 5.8), P.metal, rot=(0, 0, 12), pivot=(-6, 22, 0), tag='shoulder', pattern=GG.edge_rivets(tr))
    k.pair(RA, (-8.8, 9.6, -2.8), (5.6, 6.2, 5.6), P.cloth, rot=(0, 0, -4), pivot=(-6, 15.7, 0))   # 袖(少し開く)


def chest_fur_coat(k, P):
    GG, tr = k.GG, P.rgb(P.trim)
    k.octo(B, 0, 0, 9.0, 15.0, 4.7, 2.8, 1.0, P.leather)
    k.octo(B, 0, 0, 21.4, 3.0, 5.3, 3.4, 1.4, 'fur_white')
    for s in (-1, 1):
        k.box(B, (s * 2.45 - 1.2, 9.0, -3.05), (2.4, 12.5, 0.4), 'fur_white')
    k.box(B, (-4.95, 13.0, -3.1), (9.9, 1.5, 6.2), P.leather2)
    k.box(B, (-1.0, 12.75, -3.4), (2.0, 2.0, 0.4), P.trim)
    for s in (-1, 1):
        k.cbox(B, (s * 0.9, 17.0, -3.3), (0.7, 0.7, 0.3), 'bone', rot=(0, 0, 45))            # 留めの牙
    k.pair(RA, (-9.4, 18.8, -3.1), (6.2, 5.4, 6.2), P.fur, rot=(0, 0, 10), pivot=(-6, 22, 0), tag='shoulder')
    k.pair(RA, (-8.5, 12.0, -2.5), (5.0, 7.0, 5.0), P.leather, pattern=GG.dots(tr, 3, 5))
    k.pair(RA, (-8.7, 12.0, -2.7), (5.4, 1.6, 5.4), 'fur_white')


# ------------------------------------------------------------------ 脚(armorRightLeg)
def _waist(k, P):
    k.pair(RL, (-4.3, 10.5, -2.7), (4.7, 1.5, 5.4), P.leather2)


def legs_plate(k, P):
    GG, tr = k.GG, P.rgb(P.trim)
    k.pair(RL, (-4.35, 6.6, -2.35), (4.7, 5.6, 4.7), P.leather2)
    k.pair(RL, (-4.5, 7.0, -2.8), (4.9, 4.6, 0.9), P.metal, rot=(6, 0, 0), pivot=(-2, 9.3, -2.6), pattern=GG.edge_rivets(tr))
    k.pair(RL, (-4.6, 7.2, -2.4), (0.9, 4.4, 3.6), P.metal, rot=(0, 0, -6), pivot=(-4.1, 9.4, 0))
    k.pair(RL, (-4.4, 10.9, -2.95), (4.6, 1.2, 4.8), P.metal2)
    k.pair(RL, (-4.25, 4.6, -3.0), (4.3, 2.3, 1.1), P.metal)
    k.pair(RL, (-3.75, 4.2, -3.25), (3.3, 3.1, 0.6), P.metal, rot=(0, 0, 45), pivot=(-2.1, 5.75, -3.0))
    k.pair(RL, (-4.85, 4.5, -2.6), (1.0, 2.5, 2.6), P.metal2, rot=(0, -18, 0), pivot=(-4.4, 5.7, -1.3))
    k.pair(RL, (-2.45, 5.3, -3.45), (0.7, 0.7, 0.3), P.trim)
    k.pair(RL, (-4.3, 3.4, -2.55), (4.6, 1.6, 5.1), P.metal2, pattern=GG.G.lames)


def legs_mail(k, P):
    GG, tr = k.GG, P.rgb(P.trim)
    _waist(k, P)
    k.pair(RL, (-4.3, 3.0, -2.5), (4.6, 7.6, 5.0), 'mail')
    k.pair(RL, (-4.45, 6.4, -2.95), (4.9, 4.4, 1.0), P.leather, rot=(5, 0, 0), pivot=(-2, 8.6, -2.6), pattern=GG.grid_studs(tr))
    k.pair(RL, (-3.9, 3.6, -3.3), (3.8, 2.4, 1.0), P.metal, pattern=GG.edge_rivets(tr))
    k.pair(RL, (-3.4, 3.3, -3.5), (2.8, 2.8, 0.5), P.metal, rot=(0, 0, 45), pivot=(-2.0, 4.7, -3.3))


def legs_leather(k, P):
    GG, tr = k.GG, P.rgb(P.trim)
    _waist(k, P)
    k.pair(RL, (-4.3, 3.5, -2.5), (4.6, 7.4, 5.0), P.leather)
    k.pair(RL, (-4.45, 7.4, -2.7), (4.9, 1.0, 5.4), P.leather2)
    k.pair(RL, (-4.0, 3.6, -3.1), (4.0, 3.0, 0.8), P.leather2, rot=(4, 0, 0), pivot=(-2, 5.1, -2.8), pattern=GG.dots(tr, 2, 1))
    k.pair(RL, (-4.75, 5.6, -1.6), (0.5, 4.6, 3.2), P.cloth, rot=(0, 0, -6), pivot=(-4.5, 10.2, 0))    # 外側の垂れ布


def legs_cloth(k, P):
    GG = k.GG
    _waist(k, P)
    k.pair(RL, (-4.45, 3.0, -2.7), (4.9, 8.4, 5.4), P.cloth)
    k.pair(RL, (-4.6, 3.2, -2.85), (5.2, 1.6, 5.7), P.cloth, rot=(0, 0, -4), pivot=(-2, 4, 0))   # 膝下のたるみ
    k.pair(RL, (-4.25, 1.4, -2.6), (4.5, 2.2, 5.2), P.leather2, pattern=GG.G.wrap)
    k.pair(RL, (-4.55, 7.6, -3.15), (4.9, 3.2, 0.5), P.trim, rot=(4, 0, 0), pivot=(-2, 10.8, -3.0), pattern=GG.dots(P.rgb(P.gem), 2, 1))


def legs_fur(k, P):
    GG, tr = k.GG, P.rgb(P.trim)
    _waist(k, P)
    k.pair(RL, (-4.3, 3.0, -2.5), (4.6, 8.0, 5.0), P.leather)
    k.pair(RL, (-4.7, 6.8, -2.9), (5.4, 4.2, 5.8), P.fur)
    k.pair(RL, (-4.8, 6.2, -2.4), (1.4, 1.6, 4.8), P.fur, rot=(0, 0, -12), pivot=(-4.2, 7, 0))   # 毛の房
    k.pair(RL, (-4.1, 3.5, -3.2), (3.8, 2.5, 1.0), P.metal, pattern=GG.edge_rivets(tr))
    k.pair(RL, (-4.3, 5.6, -2.7), (4.6, 0.6, 5.4), P.leather2)


# ------------------------------------------------------------------ 靴(armorRightBoot)
def _sole(k, P, front=-4.0):
    k.pair(RB, (-4.5, 0.0, front), (5.0, 0.6, 2.0 - front + 0.5), P.leather2)


def boots_sabaton(k, P):
    GG, tr = k.GG, P.rgb(P.trim)
    k.pair(RB, (-4.35, 1.6, -2.35), (4.7, 3.2, 4.7), P.metal)
    for s in (-1, 1):
        k.cbox(RB, (-2 + s * 1.15, 3.2, -2.55), (2.5, 3.0, 0.6), P.metal, rot=(0, -s * 16, 0), pivot=(-2, 3.2, -2.95))
    k.pair(RB, (-4.45, 4.5, -2.5), (4.9, 0.8, 5.0), P.metal2, pattern=GG.dots(tr, 2, 0))
    for j in range(3):
        k.pair(RB, (-4.4 + j * 0.15, 0.7 - j * 0.2, -2.8 - j * 0.55), (4.8 - j * 0.3, 1.2, 1.6), P.metal if j % 2 == 0 else P.metal2,
               rot=(14 + j * 6, 0, 0), pivot=(-2, 1.2, -2.8 - j * 0.55))
    k.pair(RB, (-3.1, 0.0, -4.7), (2.2, 0.8, 1.4), P.metal, rot=(0, 45, 0), pivot=(-2.0, 0.4, -4.0))
    k.pair(RB, (-4.5, 0.0, -2.6), (5.0, 1.0, 5.2), P.leather2)
    k.pair(RB, (-4.55, 1.0, 1.9), (5.1, 1.2, 0.8), P.metal2)


def boots_leather(k, P):
    k.pair(RB, (-4.4, 0.5, -2.6), (4.8, 5.4, 5.2), P.leather)
    k.pair(RB, (-4.6, 4.6, -2.8), (5.2, 1.6, 5.6), P.leather2, rot=(0, 0, -3), pivot=(-2, 5.4, 0))   # 折り返し
    k.pair(RB, (-4.0, 0.5, -3.7), (4.0, 1.8, 1.4), P.leather, rot=(10, 0, 0), pivot=(-2, 1.4, -3.0))
    _sole(k, P)
    k.pair(RB, (-4.5, 2.4, -2.7), (5.0, 0.7, 5.4), P.leather2)
    k.pair(RB, (-2.4, 2.3, -2.95), (0.8, 1.0, 0.3), P.trim)


def boots_fur(k, P):
    k.pair(RB, (-4.4, 0.5, -2.6), (4.8, 5.4, 5.2), P.leather)
    k.pair(RB, (-4.75, 4.2, -2.95), (5.5, 2.2, 5.9), P.fur)
    k.pair(RB, (-4.85, 3.6, -2.3), (1.2, 1.6, 4.6), P.fur, rot=(0, 0, -14), pivot=(-4.3, 4.4, 0))
    k.pair(RB, (-4.0, 0.5, -3.7), (4.0, 1.8, 1.4), P.leather, rot=(10, 0, 0), pivot=(-2, 1.4, -3.0))
    _sole(k, P)
    k.pair(RB, (-3.6, 0.5, -4.15), (3.2, 1.2, 0.4), P.metal)


def boots_wrap(k, P):
    k.pair(RB, (-4.3, 0.0, -3.6), (4.6, 0.8, 6.0), P.leather2)
    for j in range(4):                                                                     # 斜めに巻いた布
        k.pair(RB, (-4.45, 0.8 + j * 1.3, -2.65), (4.9, 0.9, 5.3), P.cloth if j % 2 else 'cloth_white', rot=(0, 0, 5 if j % 2 else -5),
               pivot=(-2, 1.25 + j * 1.3, 0))
    k.pair(RB, (-4.0, 0.5, -3.7), (4.0, 1.0, 1.1), P.leather)
    k.pair(RB, (-4.5, 5.6, -2.7), (5.0, 0.6, 5.4), P.trim)
    k.pair(RB, (-0.4, 4.0, -2.0), (0.4, 2.4, 1.0), P.cloth, rot=(0, 0, 15), pivot=(-0.2, 5.2, 0))   # 結び目の垂れ


def boots_greave(k, P):
    GG = k.GG
    k.pair(RB, (-4.4, 0.5, -2.6), (4.8, 6.4, 5.2), P.leather)
    for s in (-1, 1):                                                                       # 前の脛当て(中央で尖る)
        k.cbox(RB, (-2 + s * 1.15, 4.2, -2.95), (2.5, 6.0, 0.7), P.metal, rot=(0, -s * 16, 0), pivot=(-2, 4.2, -3.4))
    k.pair(RB, (-2.35, 1.4, -3.75), (0.7, 6.0, 0.5), P.metal2, pattern=GG.G.ridge)
    k.pair(RB, (-4.0, 0.5, -3.8), (4.0, 2.0, 1.3), P.metal2)
    _sole(k, P)


BUILDERS = {
    ('helm', 'great'): helm_great, ('helm', 'kettle'): helm_kettle, ('helm', 'sallet'): helm_sallet, ('helm', 'barbute'): helm_barbute,
    ('helm', 'circlet'): helm_circlet, ('helm', 'hood'): helm_hood, ('helm', 'turban'): helm_turban, ('helm', 'spike'): helm_spike,
    ('helm', 'horned'): helm_horned, ('helm', 'fur_hood'): helm_fur_hood, ('helm', 'mask'): helm_mask, ('helm', 'wrapped'): helm_wrapped,
    ('helm', 'skull'): helm_skull,
    ('armor', 'plate'): chest_plate, ('armor', 'brigandine'): chest_brigandine, ('armor', 'lamellar'): chest_lamellar,
    ('armor', 'scale'): chest_scale, ('armor', 'leather'): chest_leather, ('armor', 'robe'): chest_robe, ('armor', 'fur_coat'): chest_fur_coat,
    ('greaves', 'plate'): legs_plate, ('greaves', 'mail'): legs_mail, ('greaves', 'leather'): legs_leather, ('greaves', 'cloth'): legs_cloth,
    ('greaves', 'fur'): legs_fur,
    ('boots', 'sabaton'): boots_sabaton, ('boots', 'leather'): boots_leather, ('boots', 'fur'): boots_fur, ('boots', 'wrap'): boots_wrap,
    ('boots', 'greave'): boots_greave,
}


def soften(a, GG):
    """見本の組の防具(gen_sample_gear の組ごとの形)を作り直す: 大きな箱は縦の角を落として丸く(八角の柱)、絵は 1 単位 = DENS 画素。
    外套の下で消す肩の飾り(腕の骨の SHOULDER_Y より上の箱)には tag を付ける(角を落とした後は高さで決められないため)。"""
    G = GG.G
    out = []
    for c in a.cubes:
        tag = c.tag or ('shoulder' if c.bone in ('armorRightArm', 'armorLeftArm') and c.origin[1] >= GG.SHOULDER_Y else None)
        w, h, d = c.size
        kw = dict(glow=c.glow, step=c.step, dens=DENS, tag=tag)
        if c.rot or w < 2.5 or d < 2.5 or h < 0.6:
            out.append(G.Cube(c.bone, c.origin, c.size, c.mat, rot=c.rot, pivot=c.pivot, pattern=c.pattern, **kw))
            continue
        ox, oy, oz = c.origin
        ch = min(1.3, 0.22 * min(w, d))
        out.append(G.Cube(c.bone, (ox + ch, oy, oz), (w - 2 * ch, h, d), c.mat, pattern=c.pattern, **kw))
        out.append(G.Cube(c.bone, (ox, oy + 0.02, oz + ch), (w, h - 0.04, d - 2 * ch), c.mat, pattern=c.pattern, **kw))
        s = ch * math.sqrt(2)
        for cx in (ox + ch, ox + w - ch):
            for cz in (oz + ch, oz + d - ch):
                out.append(G.Cube(c.bone, (cx - s / 2, oy + 0.01, cz - s / 2), (s, h - 0.02, s), c.mat, rot=(0, 45, 0),
                                  pivot=(cx, oy + h / 2, cz), **kw))
    a.cubes = out
    return a
