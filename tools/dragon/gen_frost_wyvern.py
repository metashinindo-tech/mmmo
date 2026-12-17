"""氷晶の飛竜(氷の砦の主)のモデル・絵・発光マスク・動きを書き出す。調べた事とコンセプトは tools/gen_mobs.py の frost_wyvern() の説明。

依頼者の指示(2026-11-14): Modular Staves(依頼者の別の MOD)の財宝を守る龍ファフニールと、Ice and Fire の竜と、イヴェルカーナの形と動きを参考にして作る。
- 骨組み・翼の向きの計算・動きの部品は、ファフニール(tools/dragon/dragon_rig.py・fafnir_anims.py・dragon_anim_base.py。依頼者の MOD の写し)をそのまま使い、
  形を氷の飛竜へ作り替えた(鱗の色・氷晶の翼・氷の結晶の背・氷の冠・鍵の形の尾の先)。
- イヴェルカーナ(カプコン)と Ice and Fire からは考え方だけを借りる(形・絵は写さない)。
使い方: python3 tools/dragon/gen_frost_wyvern.py  → assets/mmmo/geo・textures・animations、tools/preview/mob_frost_wyvern.png
"""
import json, math, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
TOOLS = os.path.dirname(HERE)
sys.path.insert(0, HERE)
sys.path.insert(0, TOOLS)
from model_dsl import Model
from geo_export import export
import dragon_rig as DR

NAME = 'frost_wyvern'
ASSETS = os.path.join(TOOLS, '..', 'src', 'main', 'resources', 'assets', 'mmmo')
GEO, TEX, ANI = (os.path.join(ASSETS, d) for d in ('geo/entity', 'textures/entity', 'animations/entity'))
PREVIEW = os.path.join(TOOLS, 'preview')

# 技の時間(tick: 溜め・発動・硬直)。Java の FrostWyvern と同じ。溜め = 赤いエリアが埋まる時間
MOVES = {'bite': (12, 4, 12), 'tail_stab': (18, 16, 14), 'tail_sweep': (16, 6, 16), 'breath': (24, 20, 16), 'sweep_breath': (22, 24, 16),
         'pillar_ring': (20, 30, 14), 'pillar_line': (18, 24, 14), 'wing_gust': (16, 20, 14), 'glide': (16, 26, 24), 'absolute_zero': (40, 8, 36),
         'roar': (0, 30, 10),
         # レイドの大技(2026-11-25。動きは咆哮・絶対零度の時刻を伸び縮みさせた物。技の時刻は動きの名前で表から引かれるので、技ごとに動きを持つ)
         'raid_cage': (34, 4, 24), 'raid_star': (50, 4, 30)}

# ------------------------------------------------------------------ 形(ファフニールの gen_fafnir.py を作り替え)
SC, SC_DK, BELLY, MEMB, HORN, BONE, ICE, GLOW, MOUTH, CLAW, ICE_DK = range(11)
MATS = {SC: ('scales', (204, 218, 236)), SC_DK: ('scales', (102, 124, 168)), BELLY: ('scales', (226, 232, 238)), MEMB: ('crystal', (150, 204, 238)),
        HORN: ('horn', (70, 84, 112)), BONE: ('bone', (222, 230, 238)), ICE: ('crystal', (170, 222, 250)), GLOW: ('glow', (140, 232, 255)),
        MOUTH: ('flesh', (74, 42, 76)), CLAW: ('horn', (40, 46, 62)), ICE_DK: ('crystal', (96, 150, 210))}

m = Model()
b, pv = m.box, m.pivot
D = math.radians


def part(parent, name, off=(0, 0, 0), rot=(0, 0, 0)):
    return m.part(parent, off, tuple(D(a) for a in rot), name=name)


def crystal(parent, x, y, z, h, w=1.6, lean=(0, 0, 0), mat=ICE):
    """氷の結晶の柱(上へ伸び、先が細る 3 段)。"""
    c = pv(parent, x, y, z, D(lean[0]), D(lean[1]), D(lean[2]))
    b(c, mat, -w / 2, -h * 0.55, -w / 2, w, h * 0.55, w)
    b(c, mat, -w * 0.35, -h * 0.85, -w * 0.35, w * 0.7, h * 0.3, w * 0.7)
    b(c, GLOW if h > 4 else mat, -w * 0.18, -h, -w * 0.18, w * 0.36, h * 0.15, w * 0.36)
    return c


def rbox(parent, mat, x, y, z, w, h, d, r, cap):
    """角を丸めた胴の箱(ブラッシュアップ 2026-11-25: 火口の竜と同じ考え方。断面は円に近い多角形、前後の端は一回り細い蓋)。"""
    zc, dc = z + cap, d - 2 * cap
    for a_ in (0.0, 0.38, 0.71, 0.92):
        ix, iy = r * (1 - math.cos(a_ * math.pi / 2)), r * (1 - math.sin(a_ * math.pi / 2))
        b(parent, mat, x + ix, y + iy, zc, w - 2 * ix, h - 2 * iy, dc)
    for z_ in (z, z + d - cap):
        b(parent, mat, x + r * 0.6, y + r * 0.45, z_, w - r * 1.2, h - r * 0.9, cap)
        b(parent, mat, x + r * 1.2, y + r * 0.2, z_, w - r * 2.4, h - r * 0.4, cap)


BODY_Y = DR.BODY_Y
root = m.root
body = part(root, 'body', (0, BODY_Y, 0), (4, 0, 0))
# ブラッシュアップ(2026-11-25。依頼者の指示「作り直すというかブラッシュアップ」): 胴の角を丸め、鱗を白く、背の結晶を遠目でも分かる大きさに、
# 肩から外へ張り出す結晶、腹の鱗板の継ぎ目に冷気の光、胸に封印の錠の結晶(鍵守りと契った印)。骨の名前と動き・技・当たりは変えない。
rbox(body, SC, -8.0, -8.0, -15.0, 16.0, 15.0, 15.5, 5.0, 2.4)   # 胸(角を丸める)
b(body, SC_DK, -4.5, -9.6, -13.5, 9.0, 2.2, 12.5)           # 肩の盛り上がり(背の鞍)
b(body, BELLY, -4.5, 6.4, -13.0, 9.0, 1.2, 13.5)            # 胸の淡い鱗
for z_ in (-11.5, -8.5, -5.5, -2.5):
    b(body, GLOW, -3.6, 7.5, z_, 7.2, 0.3, 0.5)             # 鱗板の継ぎ目に冷気の光
b(body, ICE, -2.0, -3.5, -16.0, 4.0, 6.0, 1.4)              # 胸の封印の錠(氷の結晶に閉じた鍵穴)
b(body, ICE_DK, -2.8, -2.0, -15.6, 5.6, 3.0, 1.0)
b(body, GLOW, -0.7, -2.6, -16.5, 1.4, 2.0, 0.6)
b(body, GLOW, -0.35, -0.8, -16.5, 0.7, 2.2, 0.6)
# 背: 氷の結晶が鱗を割って生える(封印の冷気が体から噴き出した跡)
for i, (x, h, lz) in enumerate(((0, 9.5, -12.5), (-2.6, 6.5, -10.0), (2.4, 8.0, -8.0), (0, 12.0, -5.5), (-3.0, 6.0, -3.5), (2.8, 9.0, -2.0))):
    crystal(body, x, -9.6, lz, h, 2.6 if h > 8 else 2.0, (-18 + i * 3, 0, (-12 if x < 0 else 12 if x > 0 else 0)))
for s in (-1, 1):                                            # 肩から外へ張り出す結晶(長さを揃えない)
    crystal(body, s * 6.2, -6.5, -9.5, 8.5 if s < 0 else 7.0, 2.2, (-14, 0, s * 42))
    crystal(body, s * 6.8, -5.0, -6.0, 5.0 if s < 0 else 6.2, 1.6, (-26, 0, s * 58))
    crystal(body, s * 5.6, -7.6, -12.0, 4.2, 1.4, (-4, 0, s * 30))
for (x, y, z, w, h, d) in ((-7.6, -6.5, -10.0, 3.0, 2.0, 3.5), (4.5, -7.6, -6.0, 3.5, 1.5, 3.0), (5.6, -2.0, -12.0, 2.6, 3.0, 2.4), (-8.2, -1.0, -6.0, 1.4, 4.0, 5.0)):
    b(body, ICE_DK, x, y, z, w, h, d)                        # 鱗に張りついた氷の殻

lower = part(body, 'body_lower', (0, 0, 0), (-4, 0, 0))
rbox(lower, SC, -7.0, -7.0, -0.5, 14.0, 13.0, 15.0, 4.2, 2.0)   # 腹と腰(角を丸める)
b(lower, BELLY, -4.0, 5.8, 0.0, 8.0, 1.2, 13.5)             # 腹の淡い鱗
for z_ in (2.0, 5.0, 8.0, 11.0):
    b(lower, GLOW, -3.2, 6.9, z_, 6.4, 0.3, 0.5)
for i, (x, h, lz) in enumerate(((0, 8.5, 2.0), (-2.4, 5.5, 5.0), (2.2, 6.5, 7.5), (0, 7.0, 10.5))):
    crystal(lower, x, -7.4, lz, h, 2.0, (-24, 0, (-14 if x < 0 else 14 if x > 0 else 0)))
for (x, y, z, w, h, d) in ((3.0, -7.4, 4.0, 3.5, 1.2, 3.0), (-6.4, -4.0, 8.0, 2.4, 3.0, 3.5)):
    b(lower, ICE_DK, x, y, z, w, h, d)

# 首(4 節)と頭
NECK = [(6.6, 7.5), (6.0, 7.0), (5.4, 6.5), (4.8, 6.0)]
seg, z0 = body, -14.0
neck_rot = [-14, -8, -6, -4]
for i, (w, L) in enumerate(NECK):
    seg = part(seg, 'neck%d' % i, (0, -3.0 if i == 0 else 0, z0), (neck_rot[i], 0, 0))
    b(seg, SC, -w / 2, -w / 2, -L, w, w, L + 0.6)
    b(seg, BELLY, -w / 2 + 0.8, w / 2 - 0.4, -L, w - 1.6, 0.8, L)       # 喉の淡い鱗
    b(seg, GLOW, -0.6, w / 2 + 0.1, -L + 1.0, 1.2, 0.3, L - 2.0)        # 喉の奥の冷気の光(溜めで見える)
    crystal(seg, 0, -w / 2 + 0.2, -L / 2, 3.2 - i * 0.4, 1.2, (-35, 0, 0))
    z0 = -L
head = part(seg, "head", (0, 0, z0), (30, 0, 0))
b(head, SC, -3.6, -3.4, -7.0, 7.2, 6.4, 7.6)                # 頭蓋
b(head, SC, -2.6, -2.2, -14.5, 5.2, 4.0, 8.0)               # 鼻面
b(head, SC_DK, -2.8, -2.6, -14.0, 5.6, 1.0, 6.0)            # 鼻筋
b(head, MOUTH, -2.2, 1.6, -14.0, 4.4, 0.4, 9.0)             # 上顎の内
for s in (-1, 1):
    b(head, GLOW, (1.9 if s > 0 else -3.1), -2.0, -7.4, 1.2, 1.0, 0.4)   # 目(淡い水色に光る)
    b(head, SC_DK, (2.0 if s > 0 else -3.6), -3.0, -7.6, 1.6, 0.8, 2.6)  # 眉の鱗
    for i in range(4):                                       # 上の牙
        b(head, BONE, s * (1.2 + (0.3 if i == 0 else 0)) - 0.3, 1.8, -13.6 + i * 1.6, 0.6, 1.4 if i == 0 else 1.0, 0.6)
    b(head, SC_DK, (2.4 if s > 0 else -3.4), -1.4, -13.0, 1.0, 0.8, 1.2)   # 鼻孔の縁
    # 角: 後ろへ反り上がる 3 節(先は氷)
    h1 = pv(head, s * 2.6, -3.0, -1.5, D(-20), D(s * 18), D(-s * 8))
    b(h1, HORN, -0.9, -0.9, 0, 1.8, 1.8, 5.0)
    h2 = pv(h1, 0, 0, 4.6, D(-22), 0, 0)
    b(h2, HORN, -0.7, -0.7, 0, 1.4, 1.4, 4.4)
    h3 = pv(h2, 0, 0, 4.0, D(-28), 0, 0)
    b(h3, ICE, -0.45, -0.45, 0, 0.9, 0.9, 3.4)
    ck = pv(head, s * 3.4, 0.6, -2.5, 0, D(s * 40), 0)       # 頬の棘
    b(ck, ICE, -0.4, -0.4, 0, 0.8, 0.8, 3.0)
# 氷の冠: 頭頂に、高さの違う氷の棘が 9 本、扇に並ぶ(鍵守りと契った印)
crown = part(head, 'crown', (0, 0, 0), (0, 0, 0))
for i in range(9):
    a = (i - 4) * 16
    h = 5.5 - abs(i - 4) * 0.8
    crystal(crown, math.sin(D(a)) * 2.6, -3.2, -3.5 + math.cos(D(a)) * 1.2 - 1.2, h, 0.9 if i % 2 else 1.2, (-24, 0, -a * 0.6))
b(crown, GLOW, -1.3, -3.9, -7.85, 2.6, 2.0, 0.3)             # 額の封印の紋
jaw = part(head, 'jaw', (0, 2.0, -4.0), (4, 0, 0))
b(jaw, SC, -2.4, 0, -10.2, 4.8, 1.6, 10.6)
b(jaw, MOUTH, -2.0, -0.3, -10.0, 4.0, 0.4, 9.6)
b(jaw, GLOW, -1.0, -0.45, -8.0, 2.0, 0.15, 6.0)             # 口の奥の冷気
for s in (-1, 1):
    for i in range(3):
        b(jaw, BONE, s * 1.3 - 0.3, -1.0, -9.6 + i * 1.8, 0.6, 1.0, 0.6)

# 翼(前脚を兼ねる): 上腕 → 前腕 → 指 4 本。膜の代わりに氷晶の板(封印の紋が光る)
# 翼はファフニールより大きく(依頼者の指示 2026-11-14): 広げた時に指 2.2 倍、板の奥行き 2.0 倍。
# 形は元の長さで作り、動きの大きさ(scale)で広げた時だけ伸ばす(畳んだ時に指の骨が背の上へ突き出さないように。依頼者の指示 2026-11-14)
SPREAD_WING_K, SPREAD_MEMB_K = 2.2, 2.0
WING_K, MEMB_K = 1.0, 1.0
FINGERS = list(zip(tuple(round(L * WING_K, 1) for L in (23, 21, 19, 17)), DR.FINGER_FOLD))
for s, nm in ((1, 'l'), (-1, 'r')):
    (hx, hy, hz), (fx, fy, fz) = DR.rest_wing(s)
    hum = part(body, 'wing_' + nm, (s * DR.SHOULDER[0], DR.SHOULDER[1], DR.SHOULDER[2]), (hx, hy, hz))
    b(hum, SC, -2.2, -1.0, -2.6, 4.4, 16.0, 5.2)
    b(hum, SC_DK, -2.4, 2.0, -2.8, 4.8, 3.0, 5.6)
    crystal(hum, 0, 4.0, 2.4, 3.5, 1.2, (90, 0, 0))
    fore = part(hum, 'wing_fore_' + nm, (0, DR.HUM_L, 0), (fx, fy, fz))
    b(fore, SC, -1.6, -0.8, -1.6, 3.2, 25.0, 3.2)
    b(fore, SC_DK, -1.8, -1.2, -1.8, 3.6, 3.0, 3.6)            # 肘
    b(fore, ICE_DK, -1.9, 6.0, -1.9, 3.8, 2.0, 3.8)           # 前腕の氷の籠手
    b(fore, ICE_DK, -1.9, 14.0, -1.9, 3.8, 2.0, 3.8)
    mf = part(hum, 'memb_hum_' + nm, (0, 2.0, 0), (0, 0, 0))   # 前縁の膜
    b(mf, MEMB, -0.2, 0, -9.0 * MEMB_K, 0.4, 13.0, 9.0 * MEMB_K)
    wr = part(fore, 'wing_hand_' + nm, (0, 24.0, 0), (0, 0, 0))   # 手首(地を突く拳と鉤爪)
    b(wr, SC_DK, -2.0, -1.0, -2.0, 4.0, 3.0, 4.0)
    for i in range(3):
        t = pv(wr, (i - 1) * 1.3, 1.6, -1.6, D(40), 0, 0)
        b(t, CLAW, -0.45, -0.3, -2.4, 0.9, 1.0, 2.6)
    for k, (L, fan) in enumerate(FINGERS):
        f = part(wr, 'finger%d_%s' % (k + 1, nm), (0, 0, 0), (fan, 0, 0))
        b(f, SC_DK, -0.7, 0, -0.7, 1.4, L, 1.4)
        b(f, ICE, -0.5, L - 0.2, -0.5, 1.0, 2.4, 1.0)           # 指先の氷の棘
        mem = part(f, 'memb%d_%s' % (k + 1, nm), (0, 0, 0), (0, 0, 0))
        depth = (12.5 if k < 3 else 14.0) * MEMB_K
        b(mem, MEMB, -0.2, 1.0, 0.4, 0.4, L - 1.5, depth)       # 氷晶の板
        b(mem, GLOW, -0.3, L * 0.35, depth * 0.3, 0.6, L * 0.3, 0.6)   # 板の封印の紋の筋
        b(mem, ICE_DK, -0.3, L - 3.0, depth - 2.0, 0.6, 2.5, 2.0)      # 板の縁の厚い氷
    tr = part(fore, 'memb_fore_' + nm, (0, 3.0, 0), (0, 0, 0))   # 後縁の膜
    b(tr, MEMB, -0.2, 0, 0.6, 0.4, 23.0, 13.0 * MEMB_K)
    b(tr, GLOW, -0.3, 8.0, 7.0, 0.6, 7.0, 0.6)

# 後脚(獣の逆関節): 腿 → 脛 → かかと → 足
for s, nm in ((1, 'hl'), (-1, 'hr')):
    lg = part(lower, 'leg_' + nm, (s * 6.4, 1.0, 10.0), (-28, 0, 0))
    b(lg, SC, -3.6, -2.5, -4.2, 7.2, 13.0, 8.4)
    b(lg, SC_DK, -3.8, -2.8, -1.0, 7.6, 6.0, 5.0)
    b(lg, ICE_DK, s * 2.6 - 1.2, -1.0, -3.0, 2.4, 6.0, 5.0)   # 腿の氷の殻
    sh = part(lg, 'shin_' + nm, (0, 10.0, -0.2), (62, 0, 0))
    b(sh, SC, -2.6, -0.5, -2.6, 5.2, 10.5, 5.2)
    hk = part(sh, 'hock_' + nm, (0, 10.0, 0), (-58, 0, 0))
    b(hk, SC_DK, -2.0, -0.5, -2.0, 4.0, 7.0, 4.0)
    b(hk, ICE, -0.7, -1.0, 1.6, 1.4, 2.2, 1.2)               # かかとの氷の蹴爪
    pw = part(hk, 'paw_' + nm, (0, 6.5, 0), (24, 0, 0))
    b(pw, SC_DK, -2.8, 0, -4.6, 5.6, 2.0, 6.0)
    for x in (-1.9, 0.0, 1.9):
        t = pv(pw, x, 1.0, -4.6, D(25), 0, 0)
        b(t, CLAW, -0.5, -0.5, -2.8, 1.0, 1.2, 3.0)

# 尾(6 節)と、先の封印の鍵の形の氷塊(軸・2 本の歯・持ち手の輪。芯が光る)
TAIL = [(9.0, 10.0), (7.6, 10.0), (6.2, 10.0), (5.0, 9.5), (3.8, 9.0), (2.8, 8.5)]
seg, z0 = lower, 14.0
tail_rot = [-14, -8, -6, -4, 2, 6]
for i, (w, L) in enumerate(TAIL):
    seg = part(seg, 'tail%d' % i, (0, -1.0 if i == 0 else 0, z0), (tail_rot[i], 0, 0))
    b(seg, SC, -w / 2, -w / 2, -0.5, w, w * 0.92, L + 0.5)
    b(seg, BELLY, -w / 2 + 0.6, w * 0.42, 0, w - 1.2, 0.6, L)
    crystal(seg, 0, -w / 2 + 0.2, L / 2, 3.6 - i * 0.35, 1.3 - i * 0.08, (-40, 0, 0), ICE if i % 2 else ICE_DK)
    z0 = L
tip = part(seg, 'tail_tip', (0, 0, z0), (0, 0, 0))
b(tip, ICE, -0.9, -0.9, 0, 1.8, 1.8, 9.0)                    # 鍵の軸
b(tip, GLOW, -0.3, -0.3, 0.5, 0.6, 0.6, 8.0)                 # 芯の光
b(tip, ICE, -0.8, 0.9, 5.0, 1.6, 2.6, 1.4)                   # 鍵の歯 1
b(tip, ICE, -0.8, 0.9, 7.2, 1.6, 1.8, 1.4)                   # 鍵の歯 2
for (x, y, w, h) in ((-2.6, -2.6, 5.2, 1.0), (-2.6, 1.6, 5.2, 1.0), (-2.6, -2.6, 1.0, 5.2), (1.6, -2.6, 1.0, 5.2)):
    b(tip, ICE_DK, x, y, 9.0, w, h, 2.4)                     # 持ち手の輪
b(tip, GLOW, -0.8, -0.8, 9.6, 1.6, 1.6, 1.2)


def export_model():
    info = export(m, NAME, MATS, os.path.join(GEO, NAME + '.geo.json'), os.path.join(TEX, NAME + '.png'), os.path.join(TEX, NAME + '_glowmask.png'),
                  R=3.0, seed=91, hurt_y=6.0, bounds=(10, 8))
    print(NAME, info['size'], len(info['bones']), 'bones')
    return info


# ------------------------------------------------------------------ 動き(ファフニールの動きの部品を、本作の技の時間へ合わせる)
def build_anims():
    os.environ['DRAGON_NAME'] = NAME
    os.environ['DRAGON_WING_K'], os.environ['DRAGON_MEMB_K'] = str(SPREAD_WING_K), str(SPREAD_MEMB_K)
    F = {'__file__': os.path.join(HERE, 'fafnir_anims.py'), '__name__': 'fafnir_anims'}
    exec(open(os.path.join(HERE, 'fafnir_anims.py'), encoding='utf-8').read(), F)
    sample, Pose, kp, S, A = F['sample'], F['Pose'], F['kp'], F['S'], F['A']

    def mixp(p, q, k):
        out = Pose()
        for bone in set(p) | set(q):
            for ch in set(p.get(bone, {})) | set(q.get(bone, {})):
                d = (1, 1, 1) if ch == 'scale' else (0, 0, 0)
                a, c = p.get(bone, {}).get(ch, d), q.get(bone, {}).get(ch, d)
                out.setdefault(bone, {})[ch] = tuple(x + (y - x) * k for x, y in zip(a, c))
        return out

    def ticks(mv):
        return tuple(x / 20.0 for x in MOVES[mv])

    def retime(fn, src_hit, src_len, mv):
        """元の動き fn(当たり src_hit 秒・長さ src_len 秒)を、技の溜め・発動・硬直へ伸び縮みさせる。"""
        w, a, r = ticks(mv)

        def g(t):
            if t < w: return fn(src_hit * t / w if w else src_hit)
            return fn(src_hit + (src_len - src_hit) * min(1.0, (t - w) / (a + r)))
        return sample(w + a + r, g, loop=False)

    def held(charge, loop_fn, loop_len, mv, extra=None):
        """溜め(charge 0〜1 秒) → 発動の間は loop_fn を繰り返す → 硬直で溜めの姿から戻る。extra(p, 発動の割合) で書き足す。"""
        w, a, r = ticks(mv)

        def g(t):
            if t < w: return breathe(charge(1.0 * t / w), t, 0.6)
            if t < w + a:
                p = loop_fn((t - w) % loop_len)
                if extra: extra(p, (t - w) / a)
                return p
            k = (t - w - a) / r
            p = mixp(loop_fn(0.0), Pose(), F['sm'](k))
            return breathe(p, t, 0.6 * k, 1.8)      # 吐き切った後の荒い息(戻りながら)
        return sample(w + a + r, g, loop=False)

    def yaw_sweep(p, u):
        """首と体を左から右へ振る(薙ぎ払いの息)。"""
        y = -50 + 100 * u
        for n in F['NECKS']: p.r(n, y=y / 4)
        p.r('body', y=y * 0.25)

    def head_down(p, u):
        """足元へ息を吐く(氷柱の輪): 首を下げ、頭を地面へ向ける。"""
        for n in F['NECKS']: p.r(n, x=10)
        p.r('head', x=20)

    # 息遣い(2026-11-25。依頼者の指示「生物としての息遣いやわずかに体が上下する」): 3.6 秒で 1 呼吸。胸が上がると腰は逆へ少し反り(背骨がしなる)、
    # 首は沈みを打ち消して頭を据える。待機は 2 呼吸の間に、ゆっくり片側を見て首をかしげ、重心を移す。溜めと息の間にも弱く重ね、崩れ・ダウンの間は速く荒い息。
    BREATH = 3.6

    def breathe(p, t, k=1.0, period=BREATH):
        br = S(t, period)
        p.r('body', x=0.9 * k * br).p('body', y=0.45 * k * br).r('body_lower', x=-0.6 * k * br)
        for n in F['NECKS']: p.r(n, x=-0.22 * k * br)
        return p

    def ease(t, pts):
        for (t0, v0), (t1, v1) in zip(pts, pts[1:]):
            if t <= t1: return v0 + (v1 - v0) * F['sm']((t - t0) / (t1 - t0)) if t1 > t0 else v1
        return pts[-1][1]

    def idle(t):
        L = BREATH * 2
        p = Pose()
        br = S(t, BREATH)
        sway = S(t, L)
        p.r('body', x=1.3 * br, z=0.7 * sway).p('body', y=0.6 * br, x=0.3 * sway).r('body_lower', x=-0.7 * br, z=-0.4 * sway)
        look = ease(t, [(0, 0), (1.0, 0), (2.4, 1), (3.6, 1), (4.8, -0.55), (5.9, -0.55), (L, 0)])
        tilt = ease(t, [(0, 0), (2.5, 0), (2.9, 1), (3.4, 1), (3.8, 0), (L, 0)])
        F['neck'](p, 2.2 * S(t, BREATH, 1, 0.15), head=-1.8 * S(t, BREATH, 1, 0.3) + 3 * tilt, yaw=15 * look, roll=7 * tilt)
        p.r('jaw', x=1.5 + 1.8 * max(0.0, S(t, BREATH, 1, 0.05)))
        F['tail'](p, t, BREATH, 7, 2)
        F['wings'](p, lambda s: F['folded'](s, fans=tuple(f + 3.0 * S(t, BREATH, 1, 0.1 * k) for k, f in enumerate(DR.FINGER_FOLD)), comp=(1.3 * br, 0.6 * br, 0)))
        return p

    out = {}
    for k in ('walk', 'run', 'death', 'roar'):
        out[k] = A[k]
    out['idle'] = sample(BREATH * 2, idle, step=0.1)
    out['roar'] = retime(F['roar'], 0.85, 2.6, 'roar')
    out['bite'] = retime(F['bite'], 0.9, 1.75, 'bite')
    out['tail_stab'] = retime(F['tail_whip'], 0.95, 2.0, 'tail_stab')
    out['tail_sweep'] = retime(F['turn_whip'], 0.85, 1.6, 'tail_sweep')
    out['breath'] = held(F['breath_charge'], F['breath'], 0.6, 'breath')
    out['sweep_breath'] = held(F['breath_charge'], F['breath'], 0.6, 'sweep_breath', yaw_sweep)
    out['pillar_ring'] = held(F['breath_charge'], F['breath'], 0.6, 'pillar_ring', head_down)
    out['pillar_line'] = retime(F['stomp'], 0.75, 1.3, 'pillar_line')
    out['wing_gust'] = retime(F['wing_blast'], 0.75, 2.5, 'wing_gust')
    out['absolute_zero'] = retime(F['gold_rain'], 1.1, 2.0, 'absolute_zero')
    out['raid_cage'] = retime(F['roar'], 0.85, 2.6, 'raid_cage')
    out['raid_star'] = retime(F['gold_rain'], 1.1, 2.0, 'raid_star')

    def glide(t):
        w, a, r = ticks('glide')
        if t < w: return F['takeoff'](0.45 * t / w)
        if t < w + a: return F['glide']((t - w) % 3.0)
        return F['land'](0.45 + 0.55 * (t - w - a) / r)
    out['glide'] = sample(sum(ticks('glide')), glide, loop=False)
    # 反応: 怯み(前後左右)・ダウン・崩れ
    for d, (x, z) in {'front': (-6, 0), 'back': (6, 0), 'left': (0, -6), 'right': (0, 6)}.items():
        out['flinch_' + d] = sample(0.5, lambda t, x=x, z=z: Pose().r('body', x=kp(t, [(0, 0), (0.1, x), (0.5, 0)]), z=kp(t, [(0, 0), (0.1, z), (0.5, 0)]))
                                    .r('head', x=kp(t, [(0, 0), (0.1, -x * 1.5), (0.5, 0)])), loop=False)
    def pant(L):
        """倒れている間の荒い息(出だしと起き上がりでは消える)。"""
        return lambda p, t: breathe(p, t, 1.6 * math.sin(math.pi * min(1.0, t / L)) ** 2, 1.1)

    out['down'] = sample(2.0, lambda t: pant(2.0)(F['death'](min(1.2, t * 1.2) if t < 1.0 else max(0.0, 1.2 - (t - 1.0) * 1.2)), t), loop=False)
    out['break'] = sample(3.0, lambda t: pant(3.0)(F['death'](min(1.4, t * 1.4) if t < 1.5 else max(0.0, 1.4 - (t - 1.5) * 0.95)), t), loop=False)
    for mv in MOVES:
        assert abs(out[mv]['animation_length'] - sum(ticks(mv))) < 1e-3, mv
    anims = {'animation.%s.%s' % (NAME, k): v for k, v in out.items()}
    rig = F['anim_post'].Rig(json.load(open(os.path.join(GEO, NAME + '.geo.json'))))
    have = set(F['pivots'](NAME))
    for key, a in anims.items():
        a['bones'] = {bn: v for bn, v in a['bones'].items() if bn in have}
        if 'head' in have and 'rotation' not in a['bones'].get('head', {}):
            a['bones'].setdefault('head', {})['rotation'] = {'0': [0.0, 0.0, 0.0]}
        F['anim_post'].finish(NAME, key, a, rig, {}, F['compact'])
    json.dump({'format_version': '1.8.0', 'animations': anims}, open(os.path.join(ANI, NAME + '.animation.json'), 'w'), separators=(',', ':'))
    print(NAME, len(anims), 'anims')
    return anims


def write_moves():
    """技の時刻の表(data/mmmo/rpg/mob_moves/frost_wyvern.json。Java の技はこの表を引く)。"""
    out = os.path.join(TOOLS, '..', 'src', 'main', 'resources', 'data', 'mmmo', 'rpg', 'mob_moves', NAME + '.json')
    json.dump({k: {'windup': w, 'active': a, 'recover': r} for k, (w, a, r) in MOVES.items()}, open(out, 'w', encoding='utf-8'), indent=2)
    open(out, 'a').write('\n')


if __name__ == '__main__':
    for d in (GEO, TEX, ANI, PREVIEW): os.makedirs(d, exist_ok=True)
    export_model()
    build_anims()
    write_moves()
