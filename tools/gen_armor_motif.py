"""落とし物・製作の防具の主題の飾り(依頼者の指示 2026-12-08「見た目ごとに飾りを足す」)。

型ごとに共通の形(tools/gen_armor_hd.py)の上へ、見た目の主題(gen_gear3d.Look.motif: ice・root・bone…)ごとの飾りを足す。
形は「部位 × 型 × 主題」で 1 つ(geo/gear_shape/<品>_<型>__<主題>)。主題の飾りの無い部位は型だけの形のまま。
飾りの形は素材で変えない(色は見た目ごとの絵。tools/gen_armor_shared.py)。
座標は gen_armor_hd と同じ(前 = z 負、右 = x 負。腕・脚・靴は右を置けば左へ写す)。肩の上の飾りは tag='shoulder'(外套の下で消す)。
"""
import gen_armor_hd as HD

H, B, RA, RL, RB = HD.H, HD.B, HD.RA, HD.RL, HD.RB


def spike(k, bone, base, length, w, mat, rot=None, **kw):
    """base から上へ伸びる棒(rot で base を軸に傾ける)。"""
    x, y, z = base
    k.put(bone, (x - w / 2, y, z - w / 2), (w, length, w), mat, rot=rot, pivot=(x, y, z), **kw)


def crystal(k, bone, base, length, w, mat, rot=(0, 0, 0), **kw):
    """縦に 45° 回した結晶(頂は細い棒を重ねて尖らせる)。"""
    ax, ay, az = rot
    spike(k, bone, base, length, w, mat, rot=(ax, ay + 45, az), glow=True, **kw)
    spike(k, bone, base, length + w * 0.9, w * 0.45, mat, rot=(ax, ay + 45, az), glow=True, **kw)


def flower(k, bone, c, mat, core, r=0.9, **kw):
    x, y, z = c
    for a in (0, 45):
        k.put(bone, (x - r, y - r, z - 0.2), (2 * r, 2 * r, 0.4), mat, rot=(0, 0, a), pivot=(x, y, z), **kw)
    k.put(bone, (x - 0.35, y - 0.35, z - 0.45), (0.7, 0.7, 0.4), core, **kw)


def strips(k, xs, ytop, lens, z, mat, w=1.8, lean=6, t=0.5, mats=None, **kw):
    """背に垂れる布の短冊(長さ違いで裂けた裾。外へ少し開く)。"""
    for j, (x, L) in enumerate(zip(xs, lens)):
        m = mats[j % len(mats)] if mats else mat
        k.box(B, (x - w / 2, ytop - L, z), (w, L, t), m, rot=(lean, 0, (x / 5.0) * -4), pivot=(x, ytop, z), **kw)


# ------------------------------------------------------------------ 主題ごと
def m_crystal(item):
    def helm(k, P):
        crystal(k, H, (0, 32.6, 0.4), 3.6, 1.6, P.gem)
        crystal(k, H, (-2.6, 32.2, 0.8), 2.4, 1.2, P.gem, rot=(0, 0, 26))
        crystal(k, H, (2.4, 32.2, -0.4), 2.0, 1.1, P.gem, rot=(10, 0, -30))

    def armor(k, P):
        crystal(k, RA, (-7.0, 24.6, -0.6), 3.0, 1.4, P.gem, rot=(0, 0, 24), tag='shoulder')
        crystal(k, RA, (-8.6, 24.0, 1.0), 2.0, 1.0, P.gem, rot=(-15, 0, 48), tag='shoulder')
        k.box(B, (-1.0, 17.6, -4.2), (2.0, 2.0, 0.6), P.gem, rot=(0, 0, 45), pivot=(0, 18.6, -3.9), glow=True)
        k.box(B, (-1.5, 17.1, -4.0), (3.0, 3.0, 0.4), P.trim, rot=(0, 0, 45), pivot=(0, 18.6, -3.8))
        crystal(k, B, (1.6, 20.0, 3.6), 3.0, 1.3, P.gem, rot=(-30, 0, -20))
        crystal(k, B, (-2.0, 18.0, 3.6), 2.2, 1.0, P.gem, rot=(-35, 0, 25))

    def boots(k, P):
        crystal(k, RB, (-4.2, 4.0, 0.6), 1.8, 0.9, P.gem, rot=(0, 0, 40))
    return {'helm': helm, 'armor': armor, 'boots': boots}.get(item)


def m_ice(item):
    def helm(k, P):
        for x, h, a in ((-3.4, 2.4, 22), (-1.6, 3.6, 8), (0.2, 4.6, 0), (2.0, 3.4, -10), (3.6, 2.2, -24)):
            spike(k, H, (x, 32.6, -3.4), h, 1.1, 'ice', rot=(-12, 45, a))
        for x in (-3.0, -0.4, 2.4):
            spike(k, H, (x, 24.4, -5.0), -1.8, 0.6, 'ice')

    def armor(k, P):
        for j, (x, h, a) in enumerate(((-6.0, 3.6, 18), (-7.6, 2.8, 38), (-9.0, 2.0, 58))):
            spike(k, RA, (x, 24.4, 0.2 - j * 0.6), h, 1.2, 'ice', rot=(0, 45, a), tag='shoulder')
        for x, h in ((-3.4, 1.6), (-1.2, 2.4), (1.2, 2.0), (3.4, 1.4)):
            spike(k, B, (x, 12.4, -3.6), -h, 0.7, 'ice', rot=(0, 45, 0))
        k.box(B, (-4.9, 21.6, -3.9), (9.8, 1.0, 7.8), 'ice', rot=(0, 0, 4), pivot=(0, 22, 0))

    def boots(k, P):
        spike(k, RB, (-4.2, 3.6, -1.0), 2.0, 0.9, 'ice', rot=(0, 45, 40))
        spike(k, RB, (-4.2, 2.6, 1.0), 1.4, 0.8, 'ice', rot=(0, 45, 55))
    return {'helm': helm, 'armor': armor, 'boots': boots}.get(item)


def m_fire(item):
    def helm(k, P):
        for x, h, a in ((-1.4, 2.4, 14), (0.0, 3.6, 0), (1.4, 2.6, -16)):
            spike(k, H, (x, 32.4, 0.2), h, 1.2, 'gem_fire', rot=(-18, 45, a), glow=True)
        k.box(H, (-0.5, 29.2, -5.25), (1.0, 2.0, 0.4), 'gem_fire', glow=True)

    def armor(k, P):
        for (x, y, L, a) in ((-2.6, 14.2, 6.0, -14), (2.0, 13.4, 5.0, 18), (-0.4, 18.2, 4.0, 70)):   # 胸の裂け目の火
            k.box(B, (x - 0.3, y, -3.95), (0.6, L, 0.3), 'gem_fire', rot=(0, 0, a), pivot=(x, y, -3.8), glow=True)
        for j, (x, h, a) in enumerate(((-6.2, 2.6, 12), (-7.8, 2.0, 30))):
            spike(k, RA, (x, 24.4, -0.4 + j), h, 1.0, 'gem_fire', rot=(-10, 45, a), glow=True, tag='shoulder')

    def boots(k, P):
        k.pair(RB, (-4.6, 0.6, -1.4), (0.3, 2.4, 2.8), 'gem_fire', rot=(0, 0, 10), pivot=(-4.4, 1.6, 0), glow=True)
    return {'helm': helm, 'armor': armor, 'boots': boots}.get(item)


def m_root(item):
    def helm(k, P):
        for s in (-1, 1):
            spike(k, H, (s * 3.2, 32.2, 0.4), 3.2, 0.9, 'bark', rot=(0, 0, -s * 26))
            spike(k, H, (s * 4.4, 34.8, 0.4), 2.2, 0.7, 'bark', rot=(0, 0, -s * 52))
            k.box(H, (s * 4.6 - 0.9, 34.6, -0.6), (1.8, 0.4, 1.4), 'leaf', rot=(20, 30 * s, 20 * s), pivot=(s * 4.6, 34.8, 0))
        k.box(H, (-4.8, 31.6, -4.8), (9.6, 0.7, 9.6), 'moss', rot=(0, 0, 3), pivot=(0, 32, 0))

    def armor(k, P):
        for (x, y, L, a) in ((-3.6, 12.0, 11.0, -22), (1.0, 12.6, 10.0, 18), (3.4, 15.0, 6.0, -30)):   # 胸を這う根
            k.box(B, (x - 0.5, y, -3.95), (1.0, L, 0.6), 'bark', rot=(0, 0, a), pivot=(x, y, -3.7))
        for (x, y, L, a) in ((-2.4, 11.0, 12.0, 15), (2.2, 13.0, 9.0, -20)):
            k.box(B, (x - 0.5, y, 3.35), (1.0, L, 0.6), 'bark', rot=(0, 0, a), pivot=(x, y, 3.6))
        k.pair(RA, (-9.4, 23.6, -2.6), (4.6, 0.9, 5.2), 'moss', rot=(0, 0, 8), pivot=(-6, 24, 0), tag='shoulder')
        k.pair(RA, (-8.0, 24.4, -1.0), (1.6, 0.5, 1.2), 'leaf', rot=(25, 20, 10), pivot=(-7.2, 24.6, -0.4), tag='shoulder')

    def greaves(k, P):
        for j, (y, a) in enumerate(((3.6, 30), (6.6, -26), (9.4, 24))):
            k.pair(RL, (-4.5, y, -2.95), (4.9, 0.8, 5.9), 'bark', rot=(0, 0, a * 0.4), pivot=(-2, y + 0.4, 0))
        k.pair(RL, (-3.0, 7.4, -3.3), (1.4, 0.4, 1.0), 'leaf', rot=(0, 0, 30), pivot=(-2.4, 7.6, -3.0))
    return {'helm': helm, 'armor': armor, 'greaves': greaves}.get(item)


def m_fungus(item):
    def cap(k, bone, c, r, h, mat, **kw):
        x, y, z = c
        k.octo(bone, x, z, y, h, r, r, r * 0.38, mat, **kw)
        k.octo(bone, x, z, y + h, h * 0.6, r * 0.65, r * 0.65, r * 0.25, mat, **kw)

    def helm(k, P):
        cap(k, H, (-2.6, 32.6, 1.0), 2.2, 0.8, 'cap_red')
        k.box(H, (-3.0, 32.0, 0.6), (0.8, 1.0, 0.8), 'porcelain')
        cap(k, H, (2.4, 32.4, -1.4), 1.4, 0.6, 'cap_brown')
        cap(k, H, (3.2, 29.0, 3.6), 1.0, 0.5, 'cap_red')

    def armor(k, P):
        cap(k, RA, (-7.0, 25.0, 0.0), 2.0, 0.8, 'cap_red', tag='shoulder')
        k.pair(RA, (-7.4, 24.2, -0.4), (0.8, 1.0, 0.8), 'porcelain', tag='shoulder')
        for (x, y, r) in ((2.6, 19.6, 1.2), (-2.8, 15.4, 0.9)):
            k.box(B, (x - r, y, -4.6), (2 * r, 0.6, 1.4), 'cap_brown', rot=(-15, 0, 0), pivot=(x, y, -3.8))
    return {'helm': helm, 'armor': armor}.get(item)


def m_glow(item):
    def helm(k, P):
        for s in (-1, 1):
            spike(k, H, (s * 2.0, 32.4, -1.0), 3.0, 0.4, 'string_dark', rot=(-15, 0, -s * 20))
            k.box(H, (s * 3.0 - 0.6, 35.0, -2.4), (1.2, 1.2, 1.2), P.gem, rot=(45, 45, 0), pivot=(s * 3.0, 35.6, -1.8), glow=True)

    def armor(k, P):
        for (x, y) in ((-3.0, 20.0), (2.6, 17.0), (-1.0, 15.0), (1.4, 21.6)):
            k.box(B, (x - 0.45, y - 0.45, -4.05), (0.9, 0.9, 0.4), P.gem, rot=(0, 0, 45), pivot=(x, y, -3.85), glow=True)
        k.pair(RA, (-8.0, 25.4, -0.5), (1.0, 1.0, 1.0), P.gem, rot=(45, 0, 45), pivot=(-7.5, 25.9, 0), glow=True, tag='shoulder')
        k.box(B, (2.6, 9.6, -3.9), (1.6, 2.2, 1.6), P.gem, rot=(0, 45, 0), pivot=(3.4, 10.7, -3.1), glow=True)   # 腰の灯り
        k.box(B, (3.3, 11.8, -3.2), (0.2, 1.0, 0.2), 'string_dark')
    return {'helm': helm, 'armor': armor}.get(item)


def m_web(item):
    def helm(k, P):
        for a in (-35, 0, 35):
            k.box(H, (-0.1, 26.0, -5.0), (0.2, 7.0, 0.2), 'web', rot=(0, 0, a), pivot=(0, 29.5, -4.9))
        k.box(H, (-3.4, 29.4, -5.05), (6.8, 0.2, 0.2), 'web')

    def armor(k, P):
        for a in (-50, -20, 20, 50):
            k.box(B, (-0.1, 12.0, -3.95), (0.2, 12.0, 0.2), 'web', rot=(0, 0, a), pivot=(0, 18.0, -3.9))
        for y, w in ((15.0, 7.0), (18.0, 5.0), (21.0, 3.0)):
            k.box(B, (-w / 2, y, -3.95), (w, 0.2, 0.2), 'web')
        k.box(B, (-0.9, 17.1, -4.4), (1.8, 1.8, 0.8), 'chitin_dark', rot=(0, 0, 45), pivot=(0, 18, -4.0))
        k.pair(RA, (-9.6, 16.0, -0.1), (0.2, 8.0, 0.2), 'web', rot=(0, 0, 20), pivot=(-9.5, 20, 0))
    return {'helm': helm, 'armor': armor}.get(item)


def m_chitin(item):
    def helm(k, P):
        for s in (-1, 1):
            k.put(H, (s * 2.6 - 0.5, 23.0, -5.6), (1.0, 2.6, 1.0), 'chitin_dark', rot=(30, 0, s * 25), pivot=(s * 2.6, 24.6, -5.0))

    def armor(k, P):
        for j in range(4):
            y = 13.0 + j * 2.6
            k.box(B, (-3.5 + j * 0.2, y, 3.0), (7.0 - j * 0.4, 2.4, 1.2), 'chitin_dark' if j % 2 else 'chitin', rot=(-12, 0, 0), pivot=(0, y + 2.4, 3.2))
        spike(k, B, (0, 23.4, 4.2), 3.0, 1.4, 'chitin', rot=(-35, 0, 0))
        spike(k, B, (0, 25.6, 5.6), 2.4, 1.0, 'chitin_dark', rot=(-70, 0, 0))
        k.box(B, (-0.4, 26.0, 7.4), (0.8, 1.4, 0.8), 'gem_red', rot=(-100, 0, 0), pivot=(0, 26.4, 7.6), glow=True)
    return {'helm': helm, 'armor': armor}.get(item)


def m_water(item):
    def helm(k, P):
        for j in range(3):
            k.box(H, (-0.35, 32.0 + j * 0.2, -3.0 + j * 2.6), (0.7, 2.8 - j * 0.6, 2.6), 'shell', rot=(-20, 0, 0), pivot=(0, 32.4, -1.7 + j * 2.6))
        for s in (-1, 1):
            k.box(H, (s * 5.0 - 0.3, 27.0, -0.8), (0.6, 3.6, 2.4), 'shell', rot=(-20, 0, -s * 20), pivot=(s * 5.0, 28.0, 0))

    def armor(k, P):
        for j in range(3):
            k.pair(RA, (-9.6 + j * 0.3, 21.4 + j * 1.0, -2.8 + j * 0.3), (5.2 - j * 0.8, 1.4, 5.6 - j * 0.6), 'shell', rot=(0, 0, 18 - j * 6),
                   pivot=(-6, 22 + j, 0), tag='shoulder', pattern=k.GG.lamellar)
        k.box(B, (-1.6, 17.0, -4.1), (0.8, 3.0, 0.5), 'coral', rot=(0, 0, 20), pivot=(-1.2, 17, -3.9))
        k.box(B, (-0.4, 16.4, -4.1), (0.8, 3.6, 0.5), 'coral', rot=(0, 0, -10), pivot=(0, 16.4, -3.9))
        k.box(B, (0.8, 16.8, -4.1), (0.8, 2.4, 0.5), 'coral', rot=(0, 0, -35), pivot=(1.2, 16.8, -3.9))

    def greaves(k, P):
        k.pair(RL, (-3.6, 7.0, -3.5), (3.2, 2.6, 0.6), 'shell', rot=(10, 0, 0), pivot=(-2, 8.3, -3.2), pattern=k.GG.lamellar)
    return {'helm': helm, 'armor': armor, 'greaves': greaves}.get(item)


def m_spirit(item):
    def helm(k, P):
        for a in range(0, 360, 45):
            k.box(H, (-0.4, 30.8, 5.2), (0.8, 2.2, 0.3), P.gem, rot=(0, 0, a), pivot=(0, 28.6, 5.35), glow=True)   # 背の光の輪

    def armor(k, P):
        k.box(B, (-0.5, 14.0, -3.95), (1.0, 8.0, 0.3), P.gem, glow=True)
        k.box(B, (-2.5, 18.0, -3.95), (5.0, 1.0, 0.3), P.gem, glow=True)
        k.box(B, (-1.0, 21.0, -4.1), (2.0, 2.0, 0.4), P.gem, rot=(0, 0, 45), pivot=(0, 22.0, -3.9), glow=True)
        k.pair(RA, (-9.0, 25.8, -0.6), (1.2, 1.2, 1.2), P.gem, rot=(45, 0, 45), pivot=(-8.4, 26.4, 0), glow=True, tag='shoulder')
        strips(k, (-2.6, 0.0, 2.6), 23.0, (11.0, 14.0, 10.0), 3.4, P.cloth, w=2.4, lean=4)
    return {'helm': helm, 'armor': armor}.get(item)


def m_puppet(item):
    def helm(k, P):
        spike(k, H, (0, 32.4, 0), 6.0, 0.25, 'string_dark')
        k.box(H, (-1.2, 38.2, -0.3), (2.4, 0.6, 0.6), 'wood_pale', rot=(0, 30, 0), pivot=(0, 38.5, 0))

    def armor(k, P):
        k.pair(RA, (-8.9, 23.4, -1.1), (2.2, 2.2, 2.2), 'wood_pale', rot=(0, 45, 0), pivot=(-7.8, 24.5, 0), tag='shoulder')
        spike(k, RA, (-7.8, 25.4, 0), 6.0, 0.25, 'string_dark', rot=(0, 0, -8), tag='shoulder')
        for y in (17.0, 13.6):
            k.pair(RA, (-8.6, y, -2.6), (5.2, 0.6, 5.2), 'wood_pale')
        k.box(B, (-0.9, 16.4, -4.0), (1.8, 1.8, 0.4), 'wood_pale', rot=(0, 0, 45), pivot=(0, 17.3, -3.8))

    def greaves(k, P):
        k.pair(RL, (-3.1, 5.0, -3.4), (2.2, 2.2, 2.2), 'wood_pale', rot=(0, 45, 0), pivot=(-2, 6.1, -2.3))
    return {'helm': helm, 'armor': armor, 'greaves': greaves}.get(item)


def m_gold(item):
    def helm(k, P):
        k.octo(H, 0, 0, 29.0, 0.8, 4.95, 4.95, 1.6, 'gold')
        for x, h in ((-2.6, 1.6), (0, 2.6), (2.6, 1.6)):
            k.box(H, (x - 0.5, 29.6, -5.1), (1.0, h, 0.4), 'gold', rot=(0, 0, 45) if h < 2 else None, pivot=(x, 29.8 + h / 2, -4.9))

    def armor(k, P):
        for j in range(7):
            x = -4.2 + j * 1.4
            y = 20.6 - abs(j - 3) * 0.7
            k.box(B, (x - 0.6, y - 0.6, -4.05), (1.2, 1.2, 0.4), 'gold', rot=(0, 0, 45), pivot=(x, y, -3.85))
        k.pair(RA, (-9.8, 21.0, -3.0), (5.8, 0.8, 6.0), 'gold', rot=(0, 0, 14), pivot=(-6, 21.4, 0), tag='shoulder')

    def greaves(k, P):
        k.pair(RL, (-3.3, 5.3, -3.6), (2.6, 2.6, 0.6), 'gold', rot=(0, 0, 45), pivot=(-2, 6.6, -3.3))
    return {'helm': helm, 'armor': armor, 'greaves': greaves}.get(item)


def m_fur(item):
    def helm(k, P):
        k.octo(H, 0, 0.4, 22.6, 2.2, 5.4, 5.4, 1.9, P.fur)
        k.box(H, (-4.0, 23.0, 4.4), (8.0, 1.6, 2.4), P.fur, rot=(-25, 0, 0), pivot=(0, 24.0, 4.6))

    def armor(k, P):
        k.octo(B, 0, 0, 21.2, 3.2, 5.6, 3.7, 1.5, P.fur)
        for j, x in enumerate((-2.2, -0.6, 1.0, 2.6)):
            k.box(B, (x - 0.35, 18.6 + (j % 2) * 0.4, -4.3), (0.7, 1.6, 0.5), 'bone', rot=(0, 0, 12 - j * 8), pivot=(x, 20.2, -4.1))
        k.box(B, (-1.4, 4.0, 3.2), (2.8, 9.0, 1.6), P.fur, rot=(12, 0, 6), pivot=(0, 13.0, 3.6))   # 尾

    def boots(k, P):
        k.pair(RB, (-4.9, 4.6, -3.1), (5.8, 1.8, 6.2), P.fur, rot=(0, 0, -4), pivot=(-2, 5.5, 0))
    return {'helm': helm, 'armor': armor, 'boots': boots}.get(item)


def m_holy(item):
    def helm(k, P):
        k.box(H, (-0.4, 29.8, -5.25), (0.8, 3.0, 0.4), P.trim)
        k.box(H, (-1.2, 31.2, -5.25), (2.4, 0.8, 0.4), P.trim)
        for a in range(0, 180, 30):
            k.box(H, (-0.3, 26.0, 5.0), (0.6, 7.0, 0.3), P.trim, rot=(0, 0, a), pivot=(0, 29.5, 5.15))   # 背の日輪

    def armor(k, P):
        k.box(B, (-2.4, 4.0, -3.95), (4.8, 18.0, 0.4), P.cloth, rot=(4, 0, 0), pivot=(0, 22, -3.8))   # 前垂れ
        k.box(B, (-0.5, 13.0, -4.25), (1.0, 6.0, 0.3), P.trim)
        k.box(B, (-2.0, 16.6, -4.25), (4.0, 1.0, 0.3), P.trim)
        k.box(B, (-0.5, 16.6, -4.45), (1.0, 1.0, 0.3), P.gem, glow=True)
        for s in (-1, 1):                                                         # 背の小さな翼
            for j in range(3):
                k.box(B, (s * 1.2 - 0.6 + s * j * 1.4, 15.0 + j * 1.2, 3.4), (1.2, 7.0 - j * 1.4, 0.4), 'feather', rot=(-15, s * 10, -s * (20 + j * 18)),
                      pivot=(s * 1.2, 21.5, 3.6))
    return {'helm': helm, 'armor': armor}.get(item)


def m_flower(item):
    def helm(k, P):
        flower(k, H, (-3.6, 31.2, -4.9), 'petal', P.gem)
        flower(k, H, (-2.0, 32.4, -4.6), 'petal', 'gold', r=0.7)
        k.box(H, (-4.6, 30.8, -4.9), (3.4, 0.5, 0.4), 'leaf', rot=(0, 0, -20), pivot=(-2.9, 31.0, -4.7))

    def armor(k, P):
        flower(k, RA, (-6.4, 24.9, -2.0), 'petal', P.gem, tag='shoulder')
        flower(k, RA, (-8.2, 24.4, 1.0), 'petal', 'gold', r=0.7, tag='shoulder')
        flower(k, B, (-2.6, 21.0, -4.0), 'petal', P.gem)
        flower(k, B, (2.8, 19.6, -4.0), 'petal', 'gold', r=0.7)
        k.box(B, (-4.4, 19.8, -4.1), (9.0, 0.5, 0.4), 'leaf', rot=(0, 0, -10), pivot=(0, 20.2, -3.9))

    def boots(k, P):
        flower(k, RB, (-4.7, 4.2, 0.0), 'petal', P.gem, r=0.7)
    return {'helm': helm, 'armor': armor, 'boots': boots}.get(item)


def m_feather(item):
    def helm(k, P):
        for j, a in enumerate((-30, -12, 6)):
            k.box(H, (3.8, 29.0, 0.6 + j * 0.8), (1.4, 6.0 - j, 0.4), 'feather' if j != 1 else P.cloth, rot=(-20 - j * 10, 0, a), pivot=(4.5, 29.0, 1.0 + j * 0.8))

    def armor(k, P):
        for j in range(5):
            k.pair(RA, (-9.8 + j * 0.25, 18.4 + j * 1.3, -3.1), (1.2, 3.2, 6.2), 'feather' if j % 2 else P.cloth,
                   rot=(0, 0, 18 + j * 4), pivot=(-6, 20 + j * 1.3, 0), tag='shoulder')
        k.octo(B, 0, 0, 22.2, 2.0, 5.2, 3.5, 1.4, 'feather')

    def boots(k, P):
        k.pair(RB, (-4.9, 3.0, 0.4), (0.4, 4.0, 1.4), 'feather', rot=(-25, 0, 18), pivot=(-4.7, 3.0, 1.0))
    return {'helm': helm, 'armor': armor, 'boots': boots}.get(item)


def m_caravan(item):
    def helm(k, P):
        k.box(H, (-1.6, 22.4, 4.4), (3.2, 7.0, 0.6), P.cloth, rot=(15, 0, 0), pivot=(0, 29.4, 4.5))   # 布の尾

    def armor(k, P):
        k.box(B, (-5.1, 12.6, -3.3), (10.2, 2.4, 6.6), P.cloth, rot=(0, 0, -4), pivot=(0, 13.8, 0))
        for x in (-4.0, -2.0, 0.0, 2.0, 4.0):
            k.box(B, (x - 0.3, 9.4, -3.6), (0.6, 3.4, 0.6), 'cloth_white' if x % 4 == 0 else P.cloth, rot=(6, 0, 0), pivot=(x, 12.8, -3.3))
            k.box(B, (x - 0.5, 9.0, -3.7), (1.0, 0.6, 0.8), 'gold', rot=(6, 0, 0), pivot=(x, 12.8, -3.3))
        for j in range(5):
            x = -3.8 + j * 1.9
            k.box(B, (x - 0.55, 20.4 - abs(j - 2) * 0.8, -4.05), (1.1, 1.1, 0.4), 'gold', rot=(0, 0, 45), pivot=(x, 20.95 - abs(j - 2) * 0.8, -3.85))
    return {'helm': helm, 'armor': armor}.get(item)


def m_coffin(item):
    def helm(k, P):
        for s in (-1, 1):
            k.box(H, (s * 4.95 - 0.3, 25.0, -2.0), (0.6, 0.6, 4.0), 'iron_black')
            k.box(H, (s * 4.95 - 0.35, 27.6, -0.35), (0.7, 0.7, 0.7), 'iron_black', rot=(45, 0, 0), pivot=(s * 4.95, 27.95, 0))

    def armor(k, P):
        k.box(B, (-3.2, 12.6, -4.1), (6.4, 11.0, 0.8), 'plank')                                # 棺の蓋の胸板
        for s in (-1, 1):
            k.box(B, (s * 3.2 - 0.9, 12.6, -4.05), (1.8, 11.0, 0.7), 'plank', rot=(0, -s * 25, 0), pivot=(s * 3.2, 18, -3.7))
        for y in (14.0, 18.5, 22.0):
            k.box(B, (-3.5, y, -4.3), (7.0, 0.7, 0.4), 'iron_black')
        k.box(B, (-0.5, 15.0, -4.5), (1.0, 6.0, 0.3), 'gem_red', glow=True)
        k.pair(RA, (-9.6, 21.4, -3.0), (5.8, 3.0, 6.0), 'plank', rot=(0, 0, 10), pivot=(-6, 22.9, 0), tag='shoulder')
        k.pair(RA, (-9.8, 22.4, -3.2), (6.2, 0.6, 6.4), 'iron_black', rot=(0, 0, 10), pivot=(-6, 22.9, 0), tag='shoulder')
    return {'helm': helm, 'armor': armor}.get(item)


def m_tomb(item):
    def armor(k, P):
        for j in range(5):
            k.box(B, (-4.9, 12.0 + j * 2.4, -3.4), (9.8, 0.9, 6.8), 'bandage', rot=(0, 0, 9 if j % 2 else -9), pivot=(0, 12.5 + j * 2.4, 0))
        for j in range(3):
            k.pair(RA, (-8.8, 13.0 + j * 3.0, -2.8), (5.6, 0.9, 5.6), 'bandage', rot=(0, 0, 8 if j % 2 else -8), pivot=(-6, 13.5 + j * 3, 0))
        k.box(B, (-1.0, 19.0, -4.0), (2.0, 2.0, 0.4), 'gem_gold', rot=(0, 0, 45), pivot=(0, 20.0, -3.8), glow=True)
        k.box(B, (1.0, 6.0, 3.4), (1.4, 7.0, 0.4), 'bandage', rot=(8, 0, -6), pivot=(1.7, 13, 3.6))   # ほどけた端

    def greaves(k, P):
        for j in range(3):
            k.pair(RL, (-4.5, 3.6 + j * 2.6, -2.9), (4.9, 0.8, 5.8), 'bandage', rot=(0, 0, 9 if j % 2 else -9), pivot=(-2, 4 + j * 2.6, 0))
    return {'armor': armor, 'greaves': greaves}.get(item)


def m_ruin(item):
    def armor(k, P):
        strips(k, (-3.4, -1.0, 1.4, 3.6), 23.4, (19.0, 15.0, 17.0, 12.0), 3.3, P.cloth, w=2.4, lean=5)   # 裂けた外套
        k.box(B, (-3.6, 15.4, -4.0), (2.6, 2.0, 0.4), 'rust', rot=(0, 0, 12), pivot=(-2.3, 16.4, -3.8))
        k.box(B, (1.0, 19.0, -4.0), (2.4, 1.5, 0.4), 'rust', rot=(0, 0, -8), pivot=(2.2, 19.7, -3.8))
    return {'armor': armor}.get(item)


def m_boat(item):
    def armor(k, P):
        k.box(B, (-6.2, 17.6, -3.95), (12.4, 0.8, 0.8), 'rope', rot=(0, 0, 38), pivot=(0, 18.0, -3.55))
        k.box(B, (-6.2, 17.6, 3.15), (12.4, 0.8, 0.8), 'rope', rot=(0, 0, 38), pivot=(0, 18.0, 3.55))
        k.box(B, (-0.3, 14.0, -4.3), (0.6, 4.0, 0.5), 'iron_black')                          # 錨
        k.box(B, (-1.4, 17.2, -4.3), (2.8, 0.6, 0.5), 'iron_black')
        for s in (-1, 1):
            k.box(B, (s * 1.2 - 0.3, 13.4, -4.3), (0.6, 1.8, 0.5), 'iron_black', rot=(0, 0, s * 40), pivot=(s * 0.2, 14.0, -4.05))
        k.pair(RA, (-9.4, 20.8, -3.0), (5.6, 3.4, 6.0), 'plank', rot=(0, 0, 10), pivot=(-6, 22.5, 0), tag='shoulder')
    return {'armor': armor}.get(item)


def m_soldier(item):
    def helm(k, P):
        for j in range(3):
            k.box(H, (-0.6, 32.4 + j * 0.3, -2.4 + j * 1.8), (1.2, 2.6 - j * 0.4, 1.8), P.cloth, rot=(-25 - j * 15, 0, 0), pivot=(0, 33.0, -1.5 + j * 1.8))

    def armor(k, P):
        for z, sz in ((-3.95, -1), (3.45, 1)):
            k.box(B, (-3.0, 6.0, z), (6.0, 17.0, 0.5), P.cloth, rot=(-sz * 3, 0, 0), pivot=(0, 23, z))
        k.box(B, (-1.5, 16.0, -4.3), (3.0, 3.0, 0.4), P.trim, rot=(0, 0, 45), pivot=(0, 17.5, -4.1))
        k.box(B, (-0.6, 16.9, -4.5), (1.2, 1.2, 0.3), P.gem, rot=(0, 0, 45), pivot=(0, 17.5, -4.35), glow=True)
        k.box(B, (-3.2, 5.6, -4.0), (6.4, 0.6, 0.6), P.trim, rot=(3, 0, 0), pivot=(0, 23, -3.95))
    return {'helm': helm, 'armor': armor}.get(item)


def m_sand(item):
    def helm(k, P):
        k.box(H, (-4.6, 22.6, 4.5), (9.2, 8.0, 0.6), P.cloth, rot=(12, 0, 0), pivot=(0, 30.6, 4.6))   # 首の後ろの布

    def armor(k, P):
        k.octo(B, 0, 0, 21.4, 2.6, 5.4, 3.6, 1.4, P.cloth)
        k.box(B, (-4.6, 5.0, 3.4), (9.2, 17.6, 0.8), P.cloth, rot=(6, 0, 0), pivot=(0, 22.6, 3.6))
        k.box(B, (-5.2, 20.0, -3.95), (4.0, 3.0, 0.5), P.cloth, rot=(0, 0, -30), pivot=(-3.2, 22.0, -3.7))
    return {'helm': helm, 'armor': armor}.get(item)


def m_rogue(item):
    def helm(k, P):
        k.box(H, (-4.9, 23.6, -5.1), (9.8, 3.6, 0.5), 'cloth_black', rot=(-8, 0, 0), pivot=(0, 27.2, -4.9))   # 口元の布
        k.box(H, (3.6, 22.0, 3.6), (1.6, 6.0, 0.4), 'cloth_black', rot=(10, 0, -12), pivot=(4.4, 28, 3.8))

    def armor(k, P):
        k.box(B, (-4.6, 4.0, 3.4), (9.2, 19.0, 0.8), 'cloth_black', rot=(5, 0, 0), pivot=(0, 23, 3.6))
        k.box(B, (-3.8, 13.6, -4.2), (1.2, 3.0, 0.7), 'leather_black', rot=(0, 0, -25), pivot=(-3.2, 15.1, -3.9))   # 胸の小刀
        k.box(B, (-3.4, 16.4, -4.1), (0.4, 1.4, 0.4), 'iron_black', rot=(0, 0, -25), pivot=(-3.2, 15.1, -3.9))
        k.box(B, (-5.0, 15.0, -4.0), (10.0, 0.7, 0.5), 'leather_black', rot=(0, 0, 30), pivot=(0, 17.5, -3.8))
    return {'helm': helm, 'armor': armor}.get(item)


def m_miner(item):
    def helm(k, P):
        k.box(H, (-1.2, 32.6, -5.6), (2.4, 2.0, 1.0), 'iron_black')
        k.box(H, (-0.8, 33.0, -6.0), (1.6, 1.2, 0.5), 'gem_fire', glow=True)                 # 額の灯
        k.box(H, (-4.9, 29.9, -4.9), (9.8, 0.6, 9.8), 'leather_black')

    def armor(k, P):
        k.box(B, (2.0, 10.0, -4.2), (2.0, 2.6, 1.6), 'iron_black', rot=(0, 20, 0), pivot=(3, 11.3, -3.4))
        k.box(B, (2.3, 10.4, -4.4), (1.4, 1.8, 0.4), 'gem_fire', rot=(0, 20, 0), pivot=(3, 11.3, -3.4), glow=True)
        k.box(B, (-0.5, 9.0, 3.2), (1.0, 14.0, 1.0), 'wood', rot=(0, 0, 30), pivot=(0, 16, 3.7))   # 背負った鶴嘴
        k.box(B, (-4.0, 21.2, 3.0), (8.0, 1.2, 1.4), 'iron_black', rot=(0, 0, 30), pivot=(0, 16, 3.7))
    return {'helm': helm, 'armor': armor}.get(item)


def m_bone(item):
    def armor(k, P):
        for j in range(4):
            y = 14.0 + j * 2.2
            for s in (-1, 1):
                k.box(B, (s * 2.3 - 2.0, y, -4.0), (4.0, 0.9, 0.7), 'porcelain', rot=(0, 0, s * 12), pivot=(s * 0.4, y + 0.45, -3.7))   # 肋骨
        k.box(B, (-0.6, 13.5, -4.15), (1.2, 9.5, 0.8), 'porcelain')
        for j in range(5):
            y = 13.2 + j * 2.2
            k.box(B, (-0.7, y, 3.3), (1.4, 1.4, 0.9), 'porcelain', rot=(-15, 0, 0), pivot=(0, y + 0.7, 3.6))   # 背骨
        k.pair(RA, (-10.0, 22.2, -2.2), (3.6, 3.2, 4.4), 'porcelain', rot=(0, 0, 14), pivot=(-8, 23.8, 0), tag='shoulder', pattern=k.GG.eyes_small)

    def greaves(k, P):
        k.pair(RL, (-3.2, 5.2, -3.6), (2.4, 2.4, 1.0), 'porcelain', rot=(0, 0, 45), pivot=(-2, 6.4, -3.1))
    return {'armor': armor, 'greaves': greaves}.get(item)


MOTIFS = {
    'crystal': m_crystal, 'salt': m_crystal, 'ice': m_ice, 'fire': m_fire, 'root': m_root, 'fungus': m_fungus, 'glow': m_glow,
    'web': m_web, 'chitin': m_chitin, 'water': m_water, 'spirit': m_spirit, 'puppet': m_puppet, 'gold': m_gold, 'fur': m_fur,
    'holy': m_holy, 'flower': m_flower, 'feather': m_feather, 'caravan': m_caravan, 'coffin': m_coffin, 'tomb': m_tomb,
    'ruin': m_ruin, 'boat': m_boat, 'soldier': m_soldier, 'sand': m_sand, 'rogue': m_rogue, 'miner': m_miner, 'bone': m_bone,
}


def builder(motif, item):
    """主題 × 部位の飾りの組み立て(無ければ None)。"""
    f = MOTIFS.get(motif)
    return f(item) if f else None
