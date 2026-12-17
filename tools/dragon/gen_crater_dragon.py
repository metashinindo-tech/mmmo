"""火口の竜(灰都アシュヴェルの火山の主)の骨組み・モデル・絵・発光マスク・動きを書き出す。

依頼者の指示(2026-11-20): 添付の絵(依頼者の AI 生成画像 4 枚: 立って翼を広げる・飛ぶ・這う・翼を畳んで座る)を写して作る。骨組みも絵から新しく作る
(ファフニールの骨組み dragon_rig.py の寸法と fafnir_anims.py の動きの部品は使わない。向きの計算の関数 rotm・euler・aim・elbow_ik だけ借りる)。

絵から測った骨組み(置き換え 2026-11-20: 依頼者の指摘「首・尾の長さ、胴に対する翼の大きさが絵と違う」で、絵に方眼を重ねて関節ごとに測り直した)。
  物差しは胴 T = 肩の関節から腰の関節まで。立ち姿の絵(横に人 = 1.8 ブロック)で T = 181 px = 5.7 ブロック = 33 単位(1 単位 = 16 / SCALE ブロック)。
  絵ごとの比(立ち姿 / 座る姿 / 飛ぶ姿。翼と尾は斜めに写ると短く見えるので、長く写っている絵を採る):
    頭 0.44〜0.58 T → 0.53 / 首 1.46・1.73 T → 1.5(太さ 0.21 → 0.29 T。S 字に曲がるので 6 節)
    尾 = 頭 + 首 + 胴の 1.35(立ち姿。奥へ曲がって短く写る)・1.9(座る姿)・1.76(這う姿)・2.7(飛ぶ姿)倍 → 1.8 倍 = 5.4 T(根元の太さ 0.38 T。12 節 + 先)
    翼(前脚を兼ねる): 腕(上腕 + 前腕)1.0・1.3・1.9 T → 1.4、指 5 本 1.1〜1.56・1.7〜2.0 T → 一番長い指 1.95(手首に鉤爪 3 本。手首から扇に開き、先に爪)
    後脚: 立った時の腰の高さ 0.86 T。腿 0.47・脛 0.35・かかとから先 0.27・足 0.33 T
    胸の厚み 0.67 T・腰の厚み 0.48 T、角: 後ろへ伸びる長い角 0.55 T、頬から下へ巻く角 0.2 T
絵から写した形: 赤い鱗(背)から灰白(腹)へ色が移る体、首・背・尾の鋸の背びれ、腹と尾の下の段々の鱗板、尾の先の黒い棘の束、
  橙に光る目、白い牙、紫の口と舌、膜は上が赤・下が灰、赤い鉤爪の後脚。
大きさ(依頼者の決定 2026-11-20「画像の通り」): 立ち姿で高さ 約 14・全長 約 35 ブロック(描画の倍率 SCALE)。
使い方: python3 tools/dragon/gen_crater_dragon.py  → assets/mmmo/geo・textures・animations、tools/preview/mob_crater_dragon*.png
"""
import json, math, os, sys
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
TOOLS = os.path.dirname(HERE)
sys.path.insert(0, HERE)
sys.path.insert(0, TOOLS)
from model_dsl import Model
from geo_export import export
from dragon_rig import rotm, euler, aim, elbow_ik, norm

NAME = 'crater_dragon'
SCALE = 2.8            # 描画の倍率(1 ブロック = 16 / 2.8 = 5.71 単位)。Java の描画と同じ値
ASSETS = os.path.join(TOOLS, '..', 'src', 'main', 'resources', 'assets', 'mmmo')
GEO, TEX, ANI = (os.path.join(ASSETS, d) for d in ('geo/entity', 'textures/entity', 'animations/entity'))
PREVIEW = os.path.join(TOOLS, 'preview')
D = math.radians

# ------------------------------------------------------------------ 骨組み(絵から測った寸法。モデルの単位、y は下向き、前が z 負)
GROUND = 24.0
BODY_Y = GROUND - 27.0                       # 這う姿勢の体の骨(胸と腰の境)の高さ 27(腹を地面から 12 単位浮かせ、後脚と翼の手首で立つ)
BELLY = 14.0                                 # 腹を地に着けた時の体の骨の高さ(胸の下の鱗板まで)
SHOULDER = (9.5, -5.0, -14.0)                # 左の肩(体の空間)
HUM, FORE = 20.0, 26.0                       # 上腕・前腕(腕 1.4 T)
WRIST_H = 4.6                                # 地に突いた手首の高さ
WRIST0 = (38.0, -22.0)                       # 這う姿勢の手首の位置(世界の x, z)。腕を体の横へ伸ばして突く(絵 4)
FINGER = (60.0, 64.0, 62.0, 56.0, 48.0)      # 指 5 本の長さ(外から内へ。一番長い指 1.95 T)
FAN_SPREAD = (6.0, 40.0, 76.0, 112.0, 146.0) # 広げた指の開き(前腕の向きからの角度)
FOLD_GAP = 9.0                               # 地に突いた時の指どうしの開き(度。半ば開いた扇)
HIP = (7.5, 1.0, 19.0)                       # 左の腰の関節(体の空間)。肩から腰まで T = 33
TAIL_Z = 24.0                                # 尾の付け根(体の空間の z)
THIGH, SHIN, META, PAW_H = 15.0, 11.5, 9.0, 2.0
FOOT0 = 16.0                                 # 這う姿勢の足(指の付け根)の位置(世界の z)
META_A = -40.0                               # かかとから先の骨の向き(度。負 = 下前へ)
NECK = [(9.6, 8.2), (9.0, 8.2), (8.4, 8.2), (7.8, 8.2), (7.3, 8.2), (7.0, 8.2)]        # (太さ, 長さ)。首 1.5 T
NECK_REST = [-14, -8, 0, 6, 10, 10]
HEAD_REST = 6
TAIL = [(12.5, 13.8), (11.6, 13.8), (10.7, 13.8), (9.8, 13.8), (8.9, 13.8), (8.0, 13.8), (7.1, 13.8), (6.2, 13.8), (5.4, 13.8), (4.6, 13.8), (3.9, 13.8),
        (3.2, 13.8)]                               # 尾 5.4 T(先を含む。12 節)
TAIL_REST = [-20, -10, 6, 10, 8, 4, 2, 0, 0, 2, 3, 3]
NECKS = ['neck%d' % i for i in range(len(NECK))]
TAILS = ['tail%d' % i for i in range(len(TAIL))] + ['tail_tip']
SIDES = ((1, 'l'), (-1, 'r'))
HIND = (('hl', 1), ('hr', -1))
UP = (0.0, -1.0, 0.0)


def lerp(a, b, k):
    return tuple(x + (y - x) * k for x, y in zip(a, b))


def sm(x):
    x = min(1.0, max(0.0, x))
    return x * x * (3 - 2 * x)


def kp(t, keys):
    """キーポーズの補間(滑らか)。keys: [(時刻, 値)]。"""
    if t <= keys[0][0]: return keys[0][1]
    for (t0, v0), (t1, v1) in zip(keys, keys[1:]):
        if t <= t1:
            return v0 + (v1 - v0) * (sm((t - t0) / (t1 - t0)) if t1 > t0 else 1.0)
    return keys[-1][1]


def S(t, L, k=1, ph=0.0):
    return math.sin(2 * math.pi * (t / L * k + ph))


class Body:
    """体の骨の姿勢: 前後の傾き rx(度。負 = 胸を起こす)、持ち上げ dy(上が正)、前後 dz(後ろが正)。脚と翼の手首を地に留める計算に使う。"""
    def __init__(self, rx=0.0, dy=0.0, dz=0.0):
        self.rx, self.dy, self.dz = rx, dy, dz
        self.O = np.array([0.0, BODY_Y - dy, dz])
        self.R = rotm(rx, 0, 0)

    def world(self, q):
        return self.O + self.R @ np.array(q, dtype=float)

    def local(self, w):
        return self.R.T @ (np.array(w, dtype=float) - self.O)


# ---- 後脚(腿 → 脛 → かかとから先 → 足。前後の面の中で解く。角度は「真下から後ろへ」の度)
def leg_world(body, s, foot_z=FOOT0, lift=0.0, meta=META_A, toe=0.0):
    """足(指の付け根)を世界の (foot_z, 地面 + lift) に置く時の、腿・脛・かかとから先・足の世界での向き。"""
    h = body.world((s * HIP[0], HIP[1], HIP[2]))
    hy, hz = h[1], h[2]
    ey, ez = GROUND - PAW_H - lift, foot_z
    ay, az = ey - META * math.cos(D(meta)), ez - META * math.sin(D(meta))
    dy_, dz_ = ay - hy, az - hz
    dist = min(math.hypot(dy_, dz_), THIGH + SHIN - 0.01)
    al = math.atan2(dz_, dy_)
    be = math.acos(max(-1.0, min(1.0, (THIGH ** 2 + dist ** 2 - SHIN ** 2) / (2 * THIGH * dist))))
    a1 = al - be
    ky, kz = hy + THIGH * math.cos(a1), hz + THIGH * math.sin(a1)
    a2 = math.atan2(az - kz, ay - ky)
    return (math.degrees(a1), math.degrees(a2), meta, toe)


def leg_local(body, world):
    a1, a2, a3, a4 = world
    return (a1 - body.rx, a2 - a1, a3 - a2, a4 - a3)


LEG_REST = leg_local(Body(), leg_world(Body(), 1))


# ---- 翼(上腕 → 前腕 → 手首 → 指 5 本)
class Wing:
    """翼の姿勢: 上腕・前腕の向き(体の空間)、面の法線の手掛かり、面の中で指が開く側の手掛かり、指の開き(度)。"""
    def __init__(self, hd, fd, hn, fn, hb, fb, fans):
        self.v = tuple(tuple(map(float, x)) for x in (hd, fd, hn, fn, hb, fb, fans))

    def mix(self, o, k):
        return WingMix(self, o, k)

    def frames(self):
        hd, fd, hn, fn, hb, fb, fans = self.v
        return aim(hd, hn, hb), aim(fd, fn, fb), fans


class WingMix:
    """2 つの翼の姿勢の間(k: 0 = a、1 = b)。向きの手掛かりを混ぜると途中で面が裏返る事があるので、骨の回転(休みの姿に近い表し方)と指の開きを混ぜる。"""
    def __init__(self, a, b_, k):
        self.a, self.b, self.k = a, b_, float(k)

    def mix(self, o, k):
        return WingMix(self, o, k)


def dirv(s, elev, sweep):
    """外へ水平に伸ばした向きを、elev(度、上が正)だけ持ち上げ、sweep(度、後ろが正)だけ後ろへ流す。"""
    e, w = D(elev), D(sweep)
    return (s * math.cos(e) * math.cos(w), -math.sin(e), math.cos(e) * math.sin(w))


def spread(s, elev, sweep=0.0, elev2=None, bend=0.0, fan=1.0, tuck=0.0):
    """広げた翼。elev2: 前腕の持ち上げ(既定は上腕と同じ)、bend: 前腕を後ろへ曲げる(度)、fan: 指の開きの割合(1 = 広げきり)、tuck: 指を後ろへ寄せる(度)。"""
    hd = dirv(s, elev, sweep)
    fd = dirv(s, elev if elev2 is None else elev2, sweep + bend)
    fans = tuple(180.0 - (180.0 - f) * fan + tuck for f in FAN_SPREAD)     # 指は腕の側(後ろ)へ寄せて畳む(5 本目と腕の間が開かない)
    return Wing(hd, fd, UP, UP, (0, 0, 1), (0, 0, 1), fans)


def grounded(s, body, wz=None, wx=None, lift=0.0, gap=None):
    """地に突いた翼(前脚)。絵 3・4 の形: 腕を体の横へ伸ばして手首を世界の (s·wx, 地面 + WRIST_H + lift, wz) に突き、指は手首から後ろへ扇に半ば開く。
    一番外の指は地面に沿い、内の指ほど体の脇へ向かって上がる(膜が腕から地面へ張った幕になる)。gap = 指どうしの開き(度)。"""
    wz, wx, gap = WRIST0[1] if wz is None else wz, WRIST0[0] if wx is None else wx, FOLD_GAP if gap is None else gap
    sh = np.array([s * SHOULDER[0], SHOULDER[1], SHOULDER[2]])
    hand = body.local((s * wx, GROUND - WRIST_H - lift, wz))
    el = elbow_ik(sh, hand, HUM, FORE, (0.0, -0.35, 1.0))      # 肘は後ろへ逃がす(上腕も前腕も外下へ斜めに伸びる)
    hd, fd = norm(el - sh), norm(hand - el)
    back = (0.0, 0.0, 1.0)
    n = norm(np.cross(fd, np.array(back)))                 # 翼の面 = 前腕と「後ろ」を含む面
    Rf = aim(fd, n, back)
    yw, zw = body.R @ Rf[:, 1], body.R @ Rf[:, 2]          # 指の向き = yw·cos f + zw·sin f(世界)
    a_, b_, c_ = yw[1], zw[1], -math.sin(D(3.0))           # 一番外の指は地面からわずかに上(3 度)
    base = math.atan2(b_, a_)
    dlt = math.acos(max(-1.0, min(1.0, c_ / math.hypot(a_, b_))))
    f1 = max((math.degrees(base + sg * dlt) % 360.0 for sg in (1, -1)), key=lambda f: math.sin(D(f)) if f < 180 else -9)
    fans = tuple(min(176.0, f1 + k * gap) for k in range(5))
    return Wing(hd, fd, n, n, back, back, fans)


def wing_local(w, near_h=None, near_f=None):
    if isinstance(w, WingMix):
        ea, fa, na = wing_local(w.a, near_h, near_f)
        eb, fb, nb = wing_local(w.b, near_h, near_f)
        return lerp(ea, eb, w.k), lerp(fa, fb, w.k), lerp(na, nb, w.k)
    Rh, Rf, fans = w.frames()
    return euler(Rh, near_h), euler(Rh.T @ Rf, near_f), fans


WING_REST = {nm: wing_local(grounded(s, Body())) for s, nm in SIDES}


# ------------------------------------------------------------------ 材質
RED_C, PALE_C = (172, 30, 34), (204, 194, 198)
MATS = {}


def mat(kind, col):
    key = (kind, col)
    for k, v in MATS.items():
        if v == key: return k
    MATS[len(MATS)] = key
    return len(MATS) - 1


RED = mat('scales', RED_C)
RED_DK = mat('scales', (118, 20, 26))
PALE = mat('scales', PALE_C)
HORN = mat('horn', (34, 20, 24))
CLAW = mat('horn', (30, 24, 28))
TOOTH = mat('bone', (238, 234, 226))
MOUTH = mat('flesh', (112, 66, 138))
EYE = mat('glow', (255, 150, 30))
SPIKE = mat('horn', (24, 14, 18))


def fade(y0, y1):
    """箱の中の y が y0 → y1 で赤から灰白へ移る鱗。"""
    return mat('fade:%.2f:%.2f:%d:%d:%d' % ((y0, y1) + PALE_C), RED_C)


m = Model()
b, pv = m.box, m.pivot


def part(parent, name, off=(0, 0, 0), rot=(0, 0, 0)):
    return m.part(parent, off, tuple(D(a) for a in rot), name=name)


def ridge(parent, y, z0, z1, n, w, h, a=22):
    """鋸の背びれ: 後ろの縁が立ち上がる板を n 枚(z0 → z1)。"""
    st = (z1 - z0) / n
    for i in range(n):
        q = pv(parent, 0, y, z0 + i * st, D(a), 0, 0)
        b(q, RED_DK, -w / 2, -h, 0, w, h, st * 0.95)


LAVA = mat('glow', (255, 96, 24))


def plates(parent, y, z0, z1, n, w, h, a=-20, seam=False):
    """腹の段々の鱗板: 後ろの縁が下がる灰白の板を n 枚。seam = 板の継ぎ目に溶岩の光(依頼者の許し 2026-11-25「変えていいよ」)。"""
    st = (z1 - z0) / n
    for i in range(n):
        q = pv(parent, 0, y, z0 + i * st, D(a), 0, 0)
        b(q, PALE, -w / 2, 0, 0, w, h, st * 0.95)
        if seam and i > 0: b(parent, LAVA, -w * 0.42, y - 0.15, z0 + i * st - 0.35, w * 0.84, 0.5, 0.7)


def rbox(parent, x, y, z, w, h, d, r, cap, fy=None, mt=None):
    """角を丸めた胴の箱(依頼者の指示 2026-11-25「腹の角をもう少し丸くスタイリッシュに」)。
    断面は八角形(幅いっぱいの帯 + 高さいっぱいの帯 + 斜めを埋める箱)、前後の端は一回り細い蓋で丸める。
    fy = (y0, y1): 赤から灰白へ移る高さ(元の箱の中の y)。分けた箱ごとにずらして、色の移りを元の 1 箱と同じにする。"""
    def put(x_, y_, z_, w_, h_, d_):
        m_ = mt if fy is None else fade(fy[0] - (y_ - y), fy[1] - (y_ - y))
        b(parent, m_, x_, y_, z_, w_, h_, d_)
    zc, dc = z + cap, d - 2 * cap
    # 断面を円に近い多角形に(四分円を 4 段で刻む)
    for a_ in (0.0, 0.38, 0.71, 0.92):
        ix, iy = r * (1 - math.cos(a_ * math.pi / 2)), r * (1 - math.sin(a_ * math.pi / 2))
        put(x + ix, y + iy, zc, w - 2 * ix, h - 2 * iy, dc)
    for z_ in (z, z + d - cap):
        put(x + r * 0.6, y + r * 0.45, z_, w - r * 1.2, h - r * 0.9, cap)
        put(x + r * 1.2, y + r * 0.2, z_, w - r * 2.4, h - r * 0.4, cap)


def claw(parent, x, y, z, L, t=1.0, rot=(35, 0, 0), mat_=None):
    """鉤爪(根元が太く、先が細く曲がる 2 節)。-z へ伸びる。"""
    c = pv(parent, x, y, z, D(rot[0]), D(rot[1]), D(rot[2]))
    b(c, mat_ if mat_ is not None else CLAW, -t / 2, -t / 2, -L * 0.6, t, t, L * 0.6)
    c2 = pv(c, 0, 0, -L * 0.55, D(28), 0, 0)
    b(c2, mat_ if mat_ is not None else CLAW, -t * 0.35, -t * 0.35, -L * 0.5, t * 0.7, t * 0.7, L * 0.5)
    return c


# ------------------------------------------------------------------ 形
root = m.root
body = part(root, 'body', (0, BODY_Y, 0), (0, 0, 0))
rbox(body, -9.0, -10.0, -21.0, 18.0, 22.0, 21.5, 6.0, 2.6, fy=(2.0, 11.0))  # 胸(厚い。角を丸める)
b(body, RED_DK, -7.5, -11.8, -20.0, 15.0, 2.6, 16.0)           # 肩の盛り上がり
ridge(body, -11.6, -20.0, 0.0, 5, 3.4, 2.8)
plates(body, 11.4, -20.5, 0.5, 5, 13.0, 1.7, seam=True)
for s in (-1, 1):                                               # 胸の脇の重なる鱗板
    for i in range(3):
        q = pv(body, s * 9.0, 2.0 + i * 2.8, -20.0 + i * 1.5, 0, 0, D(-s * 12))
        b(q, PALE, -0.5, 0, 0, 1.0, 3.0, 14.0 - i * 1.5)

lower = part(body, 'body_lower', (0, 0, 0), (0, 0, 0))
rbox(lower, -7.5, -8.5, -0.5, 15.0, 17.0, TAIL_Z + 0.5, 5.0, 2.2, fy=(1.0, 8.0))   # 腹と腰(角を丸める)
ridge(lower, -8.3, 0.5, TAIL_Z, 6, 3.2, 2.6)
plates(lower, 7.9, 0.0, TAIL_Z, 6, 11.0, 1.6, seam=True)

# 首(6 節。長い S 字)と頭
seg, z0 = body, -20.0
for i, (w, L) in enumerate(NECK):
    seg = part(seg, NECKS[i], (0, -3.5 if i == 0 else 0, z0), (NECK_REST[i], 0, 0))
    b(seg, fade(-w * 0.05, w * 0.45), -w / 2, -w / 2, -L, w, w, L + 1.0)
    ridge(seg, -w / 2 + 0.3, -L, 0.0, 2, 2.4, 2.2 - i * 0.12)
    plates(seg, w / 2 - 0.5, -L, 0.0, 2, w - 1.8, 1.3)
    z0 = -L
head = part(seg, 'head', (0, 0, z0), (HEAD_REST, 0, 0))
HS = 0.9                                                        # 頭の大きさ(頭 0.53 T)
_b, _pv = b, pv


def b(parent, mt, x, y, z, w, h, d):                            # 頭の部品は HS 倍で置く(頭を作り終えたら元へ戻す)
    return _b(parent, mt, x * HS, y * HS, z * HS, w * HS, h * HS, d * HS)


def pv(parent, x, y, z, xr, yr, zr):
    return _pv(parent, x * HS, y * HS, z * HS, xr, yr, zr)


b(head, fade(0.45, 3.24), -4.4, -4.2, -9.5, 8.8, 7.6, 10.2)      # 頭蓋
b(head, fade(0.63, 2.07), -3.1, -2.8, -19.5, 6.2, 4.8, 10.5)     # 鼻面
b(head, RED_DK, -3.3, -3.3, -18.5, 6.6, 1.0, 8.0)              # 鼻筋
b(head, RED_DK, -3.7, -5.0, -8.4, 7.4, 1.2, 4.6)               # 額の鱗板
b(head, RED_DK, -3.0, -5.7, -5.6, 6.0, 1.0, 4.0)               # 頭頂の鱗板
b(head, MOUTH, -2.6, 1.9, -18.9, 5.2, 0.4, 12.5)               # 上顎の内
for s in (-1, 1):
    b(head, EYE, (3.4 if s > 0 else -4.8), -2.6, -9.0, 1.4, 1.4, 2.0)     # 目(橙に光る)
    b(head, RED_DK, (3.0 if s > 0 else -5.1), -4.0, -9.9, 2.1, 1.1, 4.2)  # 眉の鱗
    b(head, RED_DK, (2.2 if s > 0 else -3.3), -3.7, -19.1, 1.1, 1.0, 1.6) # 鼻孔の縁
    for i in range(8):                                          # 上の牙
        L_ = 2.2 if i in (0, 2) else 1.4
        b(head, TOOTH, s * (1.8 + (0.3 if i < 2 else 0.55)) - 0.35, 2.1, -18.7 + i * 1.5, 0.7, L_, 0.7)
    # 後ろへ伸びる長い角(黒。3 節、わずかに反る)
    h1 = pv(head, s * 2.8, -4.2, -1.2, D(34), D(s * 10), 0)
    b(h1, HORN, -1.1, -1.1, 0, 2.2, 2.2, 7.5)
    h2 = pv(h1, 0, 0, 7.0, D(8), D(s * 4), 0)
    b(h2, HORN, -0.85, -0.85, 0, 1.7, 1.7, 7.0)
    h3 = pv(h2, 0, 0, 6.6, D(8), 0, 0)
    b(h3, HORN, -0.55, -0.55, 0, 1.1, 1.1, 6.0)
    # 頬から下へ巻く角(黒。外 → 下 → 前)
    c1 = pv(head, s * 4.2, 0.2, -1.8, D(-50), D(s * 28), 0)
    b(c1, HORN, -1.0, -1.0, 0, 2.0, 2.0, 5.2)
    c2 = pv(c1, 0, 0, 4.8, D(-58), 0, 0)
    b(c2, HORN, -0.8, -0.8, 0, 1.6, 1.6, 4.8)
    c3 = pv(c2, 0, 0, 4.4, D(-58), 0, 0)
    b(c3, HORN, -0.55, -0.55, 0, 1.1, 1.1, 4.0)
    for i in range(2):                                          # 後頭の棘
        sp = pv(head, s * (1.4 + i * 1.6), -3.5 + i * 1.6, 0.4, D(18 - i * 14), D(s * (14 + i * 16)), 0)
        b(sp, RED_DK, -0.55, -0.55, 0, 1.1, 1.1, 3.6 - i * 0.6)
jaw = part(head, 'jaw', (0, 2.5 * HS, -4.6 * HS), (10, 0, 0))
b(jaw, fade(0.27, 1.62), -2.9, 0, -14.2, 5.8, 2.0, 14.6)
b(jaw, MOUTH, -2.4, -0.3, -13.8, 4.8, 0.4, 13.2)
tongue = pv(jaw, 0, -0.4, -7.0, D(8), 0, 0)
b(tongue, MOUTH, -1.1, -0.5, -8.5, 2.2, 0.8, 9.0)               # 舌
b(tongue, MOUTH, -0.65, -0.3, -11.0, 1.3, 0.6, 2.8)
for s in (-1, 1):
    for i in range(7):
        b(jaw, TOOTH, s * 2.05 - 0.35, -1.3 if i != 1 else -2.0, -13.6 + i * 1.6, 0.7, 1.3 if i != 1 else 2.0, 0.7)
b, pv = _b, _pv

# 翼(前脚を兼ねる): 上腕 → 前腕 → 手首(鉤爪 3)→ 指 5 本(先に爪)。膜は上が赤・下が灰
MEMB_SIDE = {'l': 1, 'r': -1}      # 膜の赤い面の向き(指の骨の x)。広げた時に上が赤
MEMB_RGB = ((168, 34, 38), (124, 112, 118))    # 膜の色(上・下)
# 膜は 1 枚の翼に見せる(依頼者の指示 2026-11-20): 指と指の間を、要(手首)から扇に開く三角の面 1 枚で張り、形は絵の透明で切り抜く(geo_export の wing:)。
# 面の奥の縁は隣の指にぴったり沿い、後ろの縁は指先どうしを結ぶ弧。指の開きが変わる時は面の奥行きを tan(開き) の比で伸び縮みさせる(put_wing)。
# 一番内の指(5 本目)と腕の間は、前腕の後ろの三角(肘で奥行き FORE·tan(INNER_G0)、手首で 0)と、上腕の後ろの帯(肩まで同じ線で続く)の 2 枚。
# 広げた時、この 2 枚の後ろの縁は 5 本目の指の線に重なる(5 本目の指が翼の内側の後ろの縁の骨になる)。
SECTOR_G0 = tuple(FAN_SPREAD[k + 1] - FAN_SPREAD[k] for k in range(4))     # 広げた時の隣の指との開き
SECTOR_SAG = 0.10
INNER_G0 = 180.0 - FAN_SPREAD[4]                                           # 広げた時の 5 本目の指と前腕の開き
FORE_PANEL = FORE * math.tan(D(INNER_G0))                                  # 前腕の後ろの膜の、肘での奥行き
HUM_PANEL = (HUM + FORE) * math.tan(D(INNER_G0))                           # 上腕の後ろの膜の、肩での奥行き


def sheet(parent, nm, kind, y0, y1, depth):
    """膜の面 1 枚(上が赤・下が灰の 2 層)。kind = 切り抜きの形。"""
    t = MEMB_SIDE[nm]
    top, bot = mat(kind, MEMB_RGB[0]), mat(kind, MEMB_RGB[1])
    b(parent, top, -0.4 if t < 0 else 0.0, y0, 0.0, 0.4, y1 - y0, depth)
    b(parent, bot, 0.0 if t < 0 else -0.4, y0, 0.0, 0.4, y1 - y0, depth)


for s, nm in SIDES:
    eh, ef, fans0 = WING_REST[nm]
    hum = part(body, 'wing_' + nm, (s * SHOULDER[0], SHOULDER[1], SHOULDER[2]), eh)
    b(hum, RED, -2.3, -1.0, -2.7, 4.6, HUM + 1.5, 5.4)
    b(hum, RED_DK, -2.9, -1.8, -3.3, 5.8, 4.4, 6.6)            # 肩
    fore = part(hum, 'wing_fore_' + nm, (0, HUM, 0), ef)
    b(fore, RED, -1.7, -0.8, -1.7, 3.4, FORE + 1.0, 3.4)
    b(fore, RED_DK, -2.1, -1.5, -2.1, 4.2, 3.4, 4.2)           # 肘
    mf = part(hum, 'memb_hum_' + nm, (0, 0, 0), (0, 0, 0))     # 上腕の後ろ(体の脇まで)の膜
    sheet(mf, nm, 'wingq:%.1f:%.2f:%.2f:0.00' % (HUM, HUM_PANEL, FORE_PANEL), 0.0, HUM, HUM_PANEL + 0.5)
    tr = part(fore, 'memb_fore_' + nm, (0, 0, 0), (0, 0, 0))   # 前腕の後ろ(5 本目の指まで)の膜
    sheet(tr, nm, 'wingq:%.1f:%.2f:0.00:0.00' % (FORE, FORE_PANEL), 0.0, FORE, FORE_PANEL + 0.5)
    wr = part(fore, 'wing_hand_' + nm, (0, FORE, 0), (0, 0, 0))   # 手首(地を突く拳と鉤爪 3 本)
    b(wr, RED_DK, -2.3, -1.2, -2.3, 4.6, 3.6, 4.6)
    for i in range(3):
        t = pv(wr, (i - 1) * 1.7, 1.6, -2.0, D(28), D(-(i - 1) * 14), 0)
        b(t, RED, -0.7, -0.6, -3.4, 1.4, 1.2, 3.6)             # 指の節
        claw(t, 0, 0.1, -3.3, 3.2, 1.0, (30, 0, 0))
    for k, L in enumerate(FINGER):
        f = part(wr, 'finger%d_%s' % (k + 1, nm), (0, 0, 0), (fans0[k], 0, 0))
        b(f, RED, -0.7, 0, -0.7, 1.4, L * 0.55, 1.4)            # 指の骨(先ほど細い)
        b(f, RED, -0.55, L * 0.55, -0.55, 1.1, L * 0.45, 1.1)
        cl = pv(f, 0, L - 0.2, 0, D(-90), 0, 0)                # 指先の爪(指の向きへ伸びて鉤に曲がる)
        claw(cl, 0, 0, -0.2, 3.8, 1.1, (-24, 0, 0))
        if k == 4: continue
        mem = part(f, 'memb%d_%s' % (k + 1, nm), (0, 0, 0), (0, 0, 0))   # 隣の指までの膜
        g0, Lb = SECTOR_G0[k], FINGER[k + 1]
        sheet(mem, nm, 'wing:%.1f:%.1f:%.1f:%.2f' % (g0, L, Lb, SECTOR_SAG), 0.0, L + 0.3, max(L, Lb) * math.sin(D(g0)) + 0.6)

# 後脚(獣の逆関節): 腿 → 脛 → かかとから先 → 足(赤い鉤爪)
for nm, s in HIND:
    lg = part(lower, 'leg_' + nm, (s * HIP[0], HIP[1], HIP[2]), (LEG_REST[0], 0, 0))
    b(lg, RED, -4.2, -3.0, -5.4, 8.4, THIGH + 3.5, 10.8)
    b(lg, RED_DK, -4.4, -3.3, -1.4, 8.8, 7.0, 6.2)
    for i in range(3):                                          # 腿の後ろの段々の鱗(灰白)
        q = pv(lg, 0, 1.0 + i * 4.0, 5.2, D(-25), 0, 0)
        b(q, PALE, -3.3, 0, 0, 6.6, 2.8, 1.5)
    sh = part(lg, 'shin_' + nm, (0, THIGH, 0), (LEG_REST[1], 0, 0))
    b(sh, RED, -2.9, -0.5, -2.9, 5.8, SHIN + 0.8, 5.8)
    for i in range(3):
        q = pv(sh, 0, 0.5 + i * 3.4, 2.7, D(-25), 0, 0)
        b(q, PALE, -2.2, 0, 0, 4.4, 2.6, 1.3)
    hk = part(sh, 'hock_' + nm, (0, SHIN, 0), (LEG_REST[2], 0, 0))
    b(hk, RED_DK, -2.2, -0.5, -2.2, 4.4, META + 0.5, 4.4)
    b(hk, RED_DK, -0.8, -1.4, 1.8, 1.6, 2.6, 1.6)              # かかとの蹴爪
    pw = part(hk, 'paw_' + nm, (0, META, 0), (LEG_REST[3], 0, 0))
    b(pw, RED, -3.2, 0, -5.4, 6.4, PAW_H, 7.0)
    for x in (-2.2, 0.0, 2.2):
        t = pv(pw, x, 0.9, -5.2, 0, D(-x * 6), 0)              # 指と爪は足の裏の高さに置く(地面へ潜らせない)
        b(t, RED, -0.8, -0.7, -3.0, 1.6, 1.4, 3.2)
        claw(t, 0, -0.3, -2.9, 3.4, 1.1, (8, 0, 0))

# 尾(10 節 + 先。体より長い)と、先の黒い棘の束
seg, z0 = lower, TAIL_Z
for i, (w, L) in enumerate(TAIL):
    seg = part(seg, TAILS[i], (0, -0.5 if i == 0 else 0, z0), (TAIL_REST[i], 0, 0))
    b(seg, fade(-w * 0.02, w * 0.4), -w / 2, -w / 2, -0.8, w, w * 0.92, L + 0.8)
    ridge(seg, -w / 2 + 0.3, 0.0, L, 3, max(1.4, 3.2 - i * 0.2), max(1.2, 2.6 - i * 0.14))
    plates(seg, w * 0.42 - 0.6, 0.0, L, 3, max(1.6, w - 1.6), 1.3)
    z0 = L
tip = part(seg, 'tail_tip', (0, 0, z0), (0, 0, 0))
b(tip, fade(-0.1, 1.0), -1.4, -1.4, -0.4, 2.8, 2.6, 9.0)
ridge(tip, -1.2, 0.0, 8.0, 3, 1.2, 1.0)
for (ax, ay, L_) in ((0, 0, 10.0), (-30, 0, 8.0), (22, 0, 7.0), (-6, 26, 8.0), (-6, -26, 8.0), (-18, 0, 5.5)):
    sp = pv(tip, 0, 0, 6.5 if L_ > 6.0 else 3.0, D(ax), D(ay), 0)    # 黒い棘(後ろへ扇に)
    b(sp, SPIKE, -0.65, -0.65, 0, 1.3, 1.3, L_ * 0.6)
    b(sp, SPIKE, -0.4, -0.4, L_ * 0.55, 0.8, 0.8, L_ * 0.45)


HANDMADE = True


def export_model():
    info = export(m, NAME, MATS, os.path.join(GEO, NAME + '.geo.json'), os.path.join(TEX, NAME + '.png'), os.path.join(TEX, NAME + '_glowmask.png'),
                  R=3.0, seed=137, hurt_y=6.0, bounds=(48, 32))
    print(NAME, info['size'], len(info['bones']), 'bones', info['faces'], 'faces')
    return info


# ------------------------------------------------------------------ 動き
class Pose(dict):
    def r(self, bone, x=0, y=0, z=0):
        e = self.setdefault(bone, {})
        o = e.get('rotation', (0, 0, 0))
        e['rotation'] = (o[0] + x, o[1] + y, o[2] + z)
        return self

    def p(self, bone, x=0, y=0, z=0):
        e = self.setdefault(bone, {})
        o = e.get('position', (0, 0, 0))
        e['position'] = (o[0] + x, o[1] + y, o[2] + z)
        return self

    def s(self, bone, k):
        e = self.setdefault(bone, {})
        o = e.get('scale', (1, 1, 1))
        e['scale'] = (o[0] * k[0], o[1] * k[1], o[2] * k[2])
        return self


def compact(seq, tol):
    """直線で繋いで tol 以内に収まるキーを省く。"""
    out, i = [seq[0]], 0
    while i < len(seq) - 1:
        j = len(seq) - 1
        while j > i + 1:
            (t0, v0), (t1, v1) = seq[i], seq[j]
            if all(max(abs(v0[c] + (v1[c] - v0[c]) * (seq[q][0] - t0) / (t1 - t0) - seq[q][1][c]) for c in range(3)) <= tol for q in range(i + 1, j)): break
            j -= 1
        out.append(seq[j])
        i = j
    return out


# 息遣い(依頼者の指示 2026-11-25「生物としての息遣いやわずかに体が上下する」): どの動きにも、胸が上下するゆっくりした呼吸を重ねる。
# 体の骨(start)を持ち上げ・胸を起こし、脚と翼の手首は今まで通り地に留める(Body から解く)ので、足は滑らない。首の根元も少し起きる。
# 繰り返す動きは長さの中にちょうど収まる回数(1 回 約 BREATH_P 秒)。数値は私の判断。
BREATH_P, BREATH_DY, BREATH_RX, BREATH_NECK = 3.2, 0.45, -0.7, -1.2
_BR = {'t': 0.0, 'P': BREATH_P}


def breath():
    return math.sin(2 * math.pi * _BR['t'] / _BR['P'])


def sample(L, fn, step=0.05, loop=True, hold=False):
    n = max(2, int(round(L / step)))
    times = [L * i / n for i in range(n + 1)]
    _BR['P'] = L / max(1, round(L / BREATH_P)) if loop else BREATH_P
    frames = []
    for t in times:
        _BR['t'] = t
        fr = fn(t)
        if 'neck0' in fr:
            r = list(fr['neck0'].get('rotation', (0, 0, 0)))
            r[0] += BREATH_NECK * breath()
            fr['neck0']['rotation'] = tuple(r)
        frames.append(fr)
    chans = {}
    for fr in frames:
        for bn, e in fr.items():
            for ch in e: chans.setdefault(bn, set()).add(ch)
    bones = {}
    for bn, cs in chans.items():
        bo = {}
        for ch in sorted(cs):
            dflt = (1, 1, 1) if ch == 'scale' else (0, 0, 0)
            seq = [(t, [round(float(x), 3) for x in fr.get(bn, {}).get(ch, dflt)]) for t, fr in zip(times, frames)]
            bo[ch] = {'%.4g' % t: v for t, v in compact(seq, {'rotation': 0.3, 'position': 0.03, 'scale': 0.01}[ch])}
        bones[bn] = bo
    bones.setdefault('head', {}).setdefault('rotation', {'0': [0.0, 0.0, 0.0]})
    a = {'animation_length': round(L, 4), 'bones': bones}
    if loop: a['loop'] = True
    elif hold: a['loop'] = 'hold_on_last_frame'
    return a


def start(rx=0.0, dy=0.0, dz=0.0):
    """体の骨の姿勢を置いて (Pose, Body) を返す。息遣いの上下と胸の起こしを足す(脚と翼の手首は Body から解くので地に残る)。"""
    br = breath()
    rx, dy = rx + BREATH_RX * br, dy + BREATH_DY * br
    p = Pose()
    p.r('body', x=rx).p('body', y=dy, z=dz)
    return p, Body(rx, dy, dz)


def put_leg(p, body, nm, s, world=None, **kw):
    """後脚。world = (腿, 脛, かかとから先, 足) の世界での向きを直に渡すか、無ければ足を地に置く(kw は leg_world へ)。"""
    loc = leg_local(body, world if world is not None else leg_world(body, s, **kw))
    for bone, v, r0 in zip(('leg_', 'shin_', 'hock_', 'paw_'), loc, LEG_REST):
        p.r(bone + nm, x=v - r0)
    return p


def legs(p, body, **kw):
    for nm, s in HIND: put_leg(p, body, nm, s, **kw)
    return p


def put_wing(p, s, nm, w):
    r_h, r_f, r_fans = WING_REST[nm]
    eh, ef, fans = wing_local(w, r_h, r_f)
    p.r('wing_' + nm, *(a - c for a, c in zip(eh, r_h)))
    p.r('wing_fore_' + nm, *(a - c for a, c in zip(ef, r_f)))
    for k in range(5):
        p.r('finger%d_%s' % (k + 1, nm), x=fans[k] - r_fans[k])
    # 膜: 面の奥の縁が隣の指(前腕と上腕の膜は 5 本目の指)に沿うよう、奥行きを tan(開き) の比で伸び縮みさせる
    for k in range(4):
        g = min(60.0, max(1.0, fans[k + 1] - fans[k]))
        p.s('memb%d_%s' % (k + 1, nm), (1, 1, math.tan(D(g)) / math.tan(D(SECTOR_G0[k]))))
    kin = math.tan(D(min(50.0, max(1.0, 180.0 - fans[4])))) / math.tan(D(INNER_G0))
    p.s('memb_fore_' + nm, (1, 1, kin)).s('memb_hum_' + nm, (1, 1, kin))
    return p


def wings(p, fn):
    for s, nm in SIDES: put_wing(p, s, nm, fn(s))
    return p


def neck(p, vals, head=0.0, yaw=0.0, roll=0.0):
    """首 6 節の曲げ(度。正 = 前へ下げる)と頭。yaw・roll は節に等分。"""
    for n, v in zip(NECKS, vals):
        p.r(n, x=v, y=yaw / len(NECKS), z=roll / len(NECKS))
    p.r('head', x=head)
    return p


def tail(p, t, L, swing=5.0, wave=2.5, lift=0.0, curl=0.0, base=0.0):
    """尾: 根元から先へ波が伝わる揺れ。lift = 全体の持ち上げ(度、正が上)、curl = 横への巻き、base = 根元 2 節だけの持ち上げ。"""
    n_ = len(TAILS)
    for i, n in enumerate(TAILS):
        ph = -i * 0.09
        p.r(n, x=lift / n_ + wave * S(t, L, 1, ph), y=curl / n_ + swing * S(t, L, 1, ph - 0.05))
    p.r('tail0', x=base * 0.6).r('tail1', x=base * 0.4)
    return p


def tail_ground(p, bd, t, L, swing=5.0, curl=0.0, tip=8.0):
    """地に着いた姿勢の尾: 根元から地面へ下ろし、地面に沿わせる(節ごとに世界での傾きと向きを決めて、親からの回転へ直す)。
    swing = 横の揺れ(先ほど大きい)、curl = 横への巻き(度。全体)、tip = 先の 3 節の持ち上げ(度)。"""
    n = len(TAIL)
    P, Rp = bd.world((0.0, -0.5, TAIL_Z)), bd.R
    for i, (w, Ls) in enumerate(TAIL):
        h = GROUND - P[1]
        th = -math.degrees(math.asin(max(-0.5, min(0.55, (h - (w * 0.42 + 2.4)) / (Ls * 1.6)))))    # 下の鱗板の縁が地面に触れる高さ
        if i >= n - 3: th += tip * (i - (n - 4)) / 3.0
        ps = curl * (i + 1) / n + swing * S(t, L, 1, -i * 0.09) * (0.3 + 0.7 * i / n)
        Rw = rotm(th, ps, 0)
        rest = (TAIL_REST[i], 0.0, 0.0)
        loc = euler(Rp.T @ Rw, rest)
        p.r(TAILS[i], *(a - c for a, c in zip(loc, rest)))
        P, Rp = P + Rw @ np.array([0.0, 0.0, Ls]), Rw
    return p


def flap(s, u, big=1.0, hover=False):
    """羽ばたき一周(u: 0〜1)。0 = 振り上げきり → 0.45 = 打ち下ろしきり → 前腕を曲げ指を狭めて上げる。翼の先は遅れて撓る。"""
    top, bot = ((58, -30) if not hover else (62, -38))
    top, bot = top * big, bot * big
    e = kp(u, [(0, top), (0.45, bot), (0.55, bot + 5), (1.0, top)])
    e2 = kp((u - 0.08) % 1.0, [(0, top + 10), (0.45, bot - 8), (0.55, bot), (1.0, top + 10)])
    sweep = kp(u, [(0, 6), (0.45, -10), (0.72, 12), (1.0, 6)]) if not hover else kp(u, [(0, 20), (0.45, -28), (0.76, 16), (1.0, 20)])
    bend = kp(u, [(0, 16), (0.2, 0), (0.45, 0), (0.72, 52), (1.0, 16)])
    fan = kp(u, [(0, 0.88), (0.2, 1.0), (0.48, 1.0), (0.76, 0.72), (1.0, 0.88)])
    return spread(s, e, sweep, e2, bend, fan)


def lift_of(u):
    return kp(u, [(0, -0.8), (0.45, 1.8), (0.65, 1.0), (1.0, -0.8)])


TRAIL = (62.0, 100.0, 70.0, 112.0)     # 飛ぶ時の後脚(後ろへ流す)
DANGLE = (-8.0, 46.0, -12.0, 34.0)     # 滞空の後脚(下へ垂らす)


def air_legs(p, body, a, b_=None, k=0.0, sway=0.0):
    w = a if b_ is None else lerp(a, b_, k)
    for nm, s in HIND:
        put_leg(p, body, nm, s, world=(w[0] + body.rx + sway * s, w[1] + body.rx, w[2] + body.rx, w[3] + body.rx))
    return p


def idle(t):
    L = 4.0
    br = S(t, L)
    p, bd = start(0.6 * br, 0.4 * br)
    legs(p, bd)
    wings(p, lambda s: grounded(s, bd))
    neck(p, [1.2 * S(t, L, 1, 0.1), 1.0 * S(t, L, 1, 0.15), 0.8 * S(t, L, 1, 0.2), 0, 0, 0], head=-1.5 * S(t, L, 1, 0.3), yaw=8 * S(t, L, 0.5))
    p.r('jaw', x=1.5 + 1.5 * max(0.0, S(t, L, 2)))
    return tail_ground(p, bd, t, L, 6)


def gait(L, stride, lift_h, bob, low, sway):
    """這う(絵 3): 翼の手首と後脚の対角を一緒に出す。体を low だけ沈め、首を低く伸ばす。"""
    def step(u):
        """接地 0〜0.62(前 → 後ろへ滑る)、遊脚 0.62〜1(持ち上げて前へ)。(前後のずれ, 持ち上げ) を返す。"""
        if u < 0.62: return stride * (0.5 - u / 0.62), 0.0
        v = (u - 0.62) / 0.38
        return stride * (-0.5 + sm(v)), lift_h * math.sin(math.pi * v)

    def f(t):
        u = (t / L) % 1.0
        p, bd = start(0.8 * S(t, L, 2, 0.1), -low + bob * S(t, L, 2), 0)
        p.r('body', y=sway * S(t, L), z=0.5 * sway * S(t, L, 1, 0.25))
        for nm, s in HIND:
            dz_, up = step((u + (0.55 if s > 0 else 0.05)) % 1.0)
            put_leg(p, bd, nm, s, foot_z=FOOT0 + dz_, lift=up, toe=22 * (up / lift_h))
        for s, nm in SIDES:
            dz_, up = step((u + (0.0 if s > 0 else 0.5)) % 1.0)
            put_wing(p, s, nm, grounded(s, bd, wz=WRIST0[1] + dz_, lift=up))
        neck(p, [6 + low * 0.6, 4 + low * 0.5, 2, -2 - low * 0.3, -4 - low * 0.4, -4], head=-2 + 2 * S(t, L, 2, 0.2), yaw=-sway * 0.8 * S(t, L))
        p.r('jaw', x=4 + low * 1.5)
        return tail_ground(p, bd, t, L, 9)
    return f


def fly(t):
    L = 1.6
    u = (t / L) % 1.0
    p, bd = start(kp(u, [(0, 2), (0.45, -2), (1.0, 2)]), lift_of(u))
    wings(p, lambda s: flap(s, u))
    neck(p, [10, 8, 4, -2, -8, -10], head=-6 + 3 * S(t, L, 1, 0.2))
    air_legs(p, bd, TRAIL, sway=3 * S(t, L))
    return tail(p, t, L, 3, 3, base=24)


def hover(t):
    L = 1.0
    u = (t / L) % 1.0
    p, bd = start(-30 + 3 * S(t, L, 1, 0.3), lift_of(u) * 1.3)
    wings(p, lambda s: flap(s, u, 1.05, hover=True))
    neck(p, [10, 12, 12, 8, 4, 2], head=10 + 2 * S(t, L, 1, 0.25))
    air_legs(p, bd, DANGLE, sway=4 * S(t, L))
    return tail(p, t, L, 4, 4, base=4)


def glide(t):
    L = 3.0
    p, bd = start(0, 0.6 * S(t, L))
    wings(p, lambda s: spread(s, 8 + 4 * S(t, L), 4 + 3 * S(t, L, 1, 0.2), 12 + 5 * S(t, L, 1, -0.1), 4, 1.0))
    neck(p, [10, 8, 4, -2, -8, -10], head=-6)
    air_legs(p, bd, TRAIL, sway=2 * S(t, L, 2))
    return tail(p, t, L, 4, 2, base=24)


def takeoff(t):
    """離陸(1.2 秒): 沈んで溜め、翼を広げて打ち下ろし、体を起こして浮く。"""
    k = kp(t, [(0, 0), (0.3, 1), (0.45, 0)])
    air = kp(t, [(0.4, 0), (0.6, 1)])
    p, bd = start(kp(t, [(0, 0), (0.3, 5), (0.55, -18), (1.2, -30)]), -4.0 * k + 3.0 * air)
    w = kp(t, [(0, 0), (0.3, 1), (1.2, 1)])
    u = kp(t, [(0.3, 0.0), (0.6, 0.45), (1.2, 1.0)])
    wings(p, lambda s: grounded(s, bd).mix(flap(s, u, 1.1, hover=True), w))
    for nm, s in HIND:
        g = leg_world(bd, s)
        put_leg(p, bd, nm, s, world=lerp(g, tuple(v + bd.rx for v in DANGLE), air))
    neck(p, [kp(t, [(0, 0), (0.3, 4), (1.2, 10)])] * 3 + [kp(t, [(0, 0), (1.2, 6)])] * 3, head=kp(t, [(0, 0), (1.2, 10)]))
    return tail(p, t, 1.2, 3, 3, base=kp(t, [(0, 0), (0.5, 10), (1.2, 4)]))


def land(t):
    """着地(1.0 秒): 滞空から降りて後脚で受け、翼を畳んで手首を突く。"""
    air = kp(t, [(0, 1), (0.42, 0)])
    imp = kp(t, [(0.38, 0), (0.48, 1), (0.95, 0)])
    p, bd = start(kp(t, [(0, -30), (0.42, -8), (0.52, 4), (0.95, 0)]), 3.0 * air - 3.5 * imp)
    w = kp(t, [(0, 1), (0.45, 1), (0.95, 0)])
    u = kp(t, [(0, 0.0), (0.4, 0.45), (0.95, 0.5)])
    wings(p, lambda s: grounded(s, bd).mix(flap(s, u, 1.1, hover=True), w))
    for nm, s in HIND:
        g = leg_world(bd, s)
        put_leg(p, bd, nm, s, world=lerp(g, tuple(v + bd.rx for v in DANGLE), air))
    neck(p, [kp(t, [(0, 10), (0.95, 0)])] * 3 + [kp(t, [(0, 6), (0.95, 0)])] * 3, head=kp(t, [(0, 10), (0.95, 0)]))
    return tail(p, t, 1.0, 3, 3, base=kp(t, [(0, 4), (0.5, 8), (1.0, 0)]))


def rear(t):
    """立って翼を広げる(絵 1): 後脚で立ち、胸を起こして翼を大きく広げ(左を高く、右を前へ低く)、首を S 字に曲げて口を開く。尾は地面へ流す。"""
    L = 4.0
    br = S(t, L)
    p, bd = start(-54 + 1.5 * br, 16.0 + 0.5 * br, -8.0)
    legs(p, bd, foot_z=FOOT0 - 14.0, meta=-24)
    wings(p, lambda s: spread(s, (64 if s > 0 else 6) + 3 * S(t, L, 1, 0.1), -4 if s > 0 else -30, (72 if s > 0 else 10) + 3 * S(t, L, 1, 0.2), 4, 1.0))
    neck(p, [-10, -2, 10, 22, 24, 18], head=16 + 2 * S(t, L, 1, 0.3), yaw=6 * S(t, L, 0.5))
    p.r('jaw', x=26 + 4 * S(t, L, 2))
    return tail_ground(p, bd, t, L, 5, curl=14, tip=6)


def sit(t):
    """翼を畳んで座る(絵 4): 腰を落として腹を地に着け、腕を体の横へ伸ばして手首の爪を地に突き、指の扇を地面に半ば開いて置き、頭を上げて見回す。尾は体の横へ巻く。"""
    L = 5.0
    br = S(t, L)
    p, bd = start(-8, BELLY - (GROUND - BODY_Y) + 0.3 * br)
    legs(p, bd, foot_z=FOOT0 - 4.0, meta=-62)
    wings(p, lambda s: grounded(s, bd, wz=WRIST0[1] + 4.0, wx=WRIST0[0] + 4.0, gap=12.0))
    neck(p, [-18 + 1.5 * br, -14, -6, 6, 12, 12], head=6 + 2 * S(t, L, 1, 0.3), yaw=16 * S(t, L, 0.5))
    p.r('jaw', x=2 + 2 * max(0.0, S(t, L, 2)))
    return tail_ground(p, bd, t, L, 2, curl=-150, tip=14)


def raid_meteor(t):
    """天墜の隕石: 胸を起こして吠え続け(溜めの間)、隕石が落ちてから体を戻す。"""
    w, a, r = secs('raid_meteor')
    if t < 0.9: return roar(t)
    if t < w + a: return roar(0.9 + ((t - 0.9) % 1.1))
    return roar(2.0 + 0.6 * min(1.0, (t - w - a) / r))


def raid_great_meteor(t):
    """大隕石(2026-11-26): 天墜の隕石と同じ姿(胸を起こして吠え続け、落ちてから体を戻す)。時刻だけが違う。"""
    w, a, r = secs('raid_great_meteor')
    if t < 0.9: return roar(t)
    if t < w + a: return roar(0.9 + ((t - 0.9) % 1.1))
    return roar(2.0 + 0.6 * min(1.0, (t - w - a) / r))


def roar(t):
    """咆哮(2.6 秒): 手首を突いたまま胸を起こし、首を高く上げ、0.8 から顎を開いて頭を振る。"""
    up = kp(t, [(0, 0), (0.6, 1), (2.2, 1), (2.6, 0)])
    shake = kp(t, [(0.75, 0), (0.9, 1), (2.0, 1), (2.3, 0)])
    p, bd = start(-12 * up, 1.5 * up)
    legs(p, bd)
    wings(p, lambda s: grounded(s, bd))
    neck(p, [-14 * up, -12 * up, -8 * up, -2 * up, 4 * up, 6 * up], head=-10 * up, yaw=12 * shake * S(t, 0.7), roll=8 * shake * S(t, 0.35))
    p.r('jaw', x=kp(t, [(0, 2), (0.6, 10), (0.85, 50), (2.0, 48), (2.4, 2)]) + 3 * shake * S(t, 0.1))
    return tail_ground(p, bd, t, 2.6, 8, tip=10 * up)


def collapse(k, roll=1.0):
    """崩れ落ちる(k: 0〜1): 腹を地に着けて横へ傾き、首を地へ伸ばし、翼を半ば開いて落とす。"""
    p, bd = start(2 * k, (BELLY - (GROUND - BODY_Y)) * k)
    p.r('body', z=10 * k * roll)
    legs(p, bd, foot_z=FOOT0 - 4.0 * k, meta=META_A - 22 * k)
    wings(p, lambda s: grounded(s, bd, wx=WRIST0[0] + 8.0 * k, gap=FOLD_GAP + 2.0 * k))
    neck(p, [14 * k, 10 * k, 6 * k, -4 * k, -10 * k, -8 * k], head=-6 * k, roll=-24 * k)
    p.r('jaw', x=2 + 22 * k)
    return tail_ground(p, bd, 0, 1.0, 0, curl=60 * k)


def death(t):
    return collapse(kp(t, [(0, 0), (0.5, -0.12), (1.5, 1)]))


# ------------------------------------------------------------------ 技の動き(時間は Java の CraterDragon と同じ。溜め = 赤いエリアが埋まる時間)
MOVES = {'bite': (16, 4, 16), 'claw': (18, 4, 18), 'tail_sweep': (22, 6, 22), 'breath': (28, 30, 20), 'sweep_breath': (26, 30, 20),
         'wing_gust': (24, 20, 20), 'eruption': (26, 34, 20), 'inferno': (50, 8, 44), 'takeoff': (0, 24, 0), 'dive': (24, 30, 20),
         'fire_rain': (24, 40, 16), 'land': (20, 8, 30), 'wake': (0, 50, 10), 'roar': (0, 30, 10),
         # レイドの大技(2026-11-25。技の時刻は動きの名前で表から引かれるので、天墜の隕石は自分の動きを持つ: 咆哮を溜めの間続ける)
         'raid_meteor': (60, 4, 30), 'raid_great_meteor': (100, 4, 30)}
GAIT_WALK, GAIT_RUN = (2.0, 14.0), (1.2, 20.0)      # (周期, 接地の間に足が後ろへ滑る量 = 単位)。1 周期に進む距離 = 滑る量 ÷ 0.62
REAR = dict(rx=-54.0, dy=16.0, dz=-8.0, foot=FOOT0 - 14.0, meta=-24.0)          # 立ち姿(絵 1)の体と足
SIT = dict(rx=-8.0, dy=BELLY - (GROUND - BODY_Y), dz=0.0, foot=FOOT0 - 4.0, meta=-62.0)   # 座る姿(絵 4)
STAND = dict(rx=0.0, dy=0.0, dz=0.0, foot=FOOT0, meta=META_A)                  # 這う姿
NECK_FWD = [10, 8, 4, -2, -8, -10]      # 首を前へまっすぐ伸ばす
NECK_COIL = [-12, -12, -10, -6, 0, 6]   # 首を引いて溜める
NECK_REAR = [-10, -2, 10, 22, 24, 18]   # 立ち姿の S 字


def secs(mv):
    return tuple(x / 20.0 for x in MOVES[mv])


def mixv(a, b_, k):
    return [x + (y - x) * k for x, y in zip(a, b_)]


def stance(a, b_, k):
    return {key: a[key] + (b_[key] - a[key]) * k for key in a}


def posed(st, t, L, wing, neckv, head=0.0, jaw=2.0, yaw=0.0, roll=0.0, curl=0.0, swing=4.0, tip=8.0, body_yaw=0.0, body_roll=0.0, air=None):
    """体の構え st(rx・dy・dz・foot・meta)で 1 コマを組む。wing(s, 体) → Wing。air = 空中の後脚(TRAIL・DANGLE。指定すると足を地に置かない)。"""
    p, bd = start(st['rx'], st['dy'], st['dz'])
    if body_yaw or body_roll: p.r('body', y=body_yaw, z=body_roll)
    if air is None: legs(p, bd, foot_z=st['foot'], meta=st['meta'])
    else: air_legs(p, bd, air)
    for s_, nm in SIDES: put_wing(p, s_, nm, wing(s_, bd))
    neck(p, neckv, head=head, yaw=yaw, roll=roll)
    p.r('jaw', x=jaw)
    if air is None: tail_ground(p, bd, t, L, swing, curl=curl, tip=tip)
    else: tail(p, t, L, 4, 3, base=14)
    return p


def bite(t):
    """噛みつき: 首を引いて口を開け、前へ突き出して噛む。"""
    w, a, r = secs('bite')
    kw = kp(t, [(0, 0), (w * 0.8, 1), (w, 1)])
    ks = kp(t, [(w - 0.06, 0), (w + 0.08, 1), (w + a + r * 0.4, 1), (w + a + r, 0)])
    coil = kw * (1 - ks)
    st = dict(STAND, dz=4.0 * coil - 9.0 * ks, dy=-1.5 * ks, rx=-3.0 * coil + 3.0 * ks)
    nv = [c * coil + f * ks for c, f in zip(NECK_COIL, [16, 12, 6, -4, -10, -10])]
    return posed(st, t, 2.8, grounded, nv, head=-8 * coil + 4 * ks, jaw=2 + 40 * coil + 3 * ks)


def claw(t):
    """翼の爪の叩きつけ: 左の翼の腕を高く上げ、前へ振り下ろす。"""
    w, a, r = secs('claw')
    up = kp(t, [(0, 0), (w * 0.75, 1), (w - 0.04, 1), (w + 0.06, 0)])
    hit = kp(t, [(w - 0.04, 0), (w + 0.06, 1), (w + a + r * 0.4, 1), (w + a + r, 0)])
    st = dict(STAND, rx=-6.0 * up + 3.0 * hit, dy=1.5 * up - 1.5 * hit)

    def wing(s_, bd):
        if s_ < 0: return grounded(s_, bd)
        return grounded(s_, bd, wz=WRIST0[1] - 6.0 * up - 20.0 * hit, wx=WRIST0[0] - 14.0 * hit, lift=26.0 * up)
    return posed(st, t, 2.0, wing, [4 * hit, 3 * hit, 0, 0, 0, 0], jaw=2 + 16 * up, body_roll=5.0 * up - 4.0 * hit, body_yaw=-6.0 * up + 6.0 * hit)


def tail_sweep(t):
    """尾の薙ぎ: 尾を片側へ巻いて溜め、後ろを大きく薙ぐ。"""
    w, a, r = secs('tail_sweep')
    curl = kp(t, [(0, 0), (w, -85), (w + a, 85), (w + a + r * 0.5, 30), (w + a + r, 0)])
    tw = kp(t, [(0, 0), (w, 14), (w + a, -14), (w + a + r, 0)])
    return posed(STAND, t, 2.5, grounded, [0, 0, 0, 0, 0, 0], yaw=-tw * 2, jaw=2 + 14 * abs(tw) / 14, curl=curl, swing=0.0, tip=12.0, body_yaw=tw)


def breath_pose(mv, sweep):
    w, a, r = secs(mv)

    def f(t):
        kw = kp(t, [(0, 0), (w * 0.8, 1), (w, 1)])
        ks = kp(t, [(w - 0.1, 0), (w + 0.1, 1), (w + a, 1), (w + a + r, 0)])
        coil = kw * (1 - ks)
        nv = [c * coil + f_ * ks for c, f_ in zip(NECK_COIL, NECK_FWD)]
        yaw = (-50 + 100 * min(1.0, max(0.0, (t - w) / a))) * ks if sweep else 0.0
        shake = ks * S(t, 0.25)
        return posed(dict(STAND, dz=3.0 * coil - 3.0 * ks, rx=-4.0 * coil), t, 3.0, grounded, nv, head=-10 * coil - 2 * ks + 1.5 * shake,
                     jaw=2 + 8 * coil + 40 * ks + 3 * shake, yaw=yaw, body_yaw=yaw * 0.15)
    return f


def wing_gust(t):
    """翼の突風: 後脚で立ち、翼を広げて前へ 2 度打ち下ろす。"""
    w, a, r = secs('wing_gust')
    up = kp(t, [(0, 0), (w * 0.7, 1), (w + a, 1), (w + a + r, 0)])
    beat = max(kp(t, [(h - 0.22, 0), (h, 1), (h + 0.2, 0)]) if h - 0.22 <= t <= h + 0.2 else 0.0 for h in (w, w + a * 0.5))
    st = stance(STAND, dict(REAR, rx=-40.0, dy=11.0, dz=-5.0, foot=FOOT0 - 9.0), up)
    elev = 58 - 78 * beat
    return posed(st, t, 3.2, lambda s_, bd: grounded(s_, bd).mix(spread(s_, elev, -22, elev + 10 * (1 - beat), 8 * (1 - beat), 1.0), sm(up)),
                 mixv([0] * 6, [0, 6, 14, 18, 16, 10], up), head=8 * up, jaw=2 + 24 * up)


def eruption(t):
    """噴火: 胸を起こして両の手首を振り上げ、地面へ叩きつける(地面から溶岩の柱が上がる)。"""
    w, a, r = secs('eruption')
    up = kp(t, [(0, 0), (w * 0.75, 1), (w - 0.05, 1), (w + 0.08, 0)])
    hit = kp(t, [(w - 0.05, 0), (w + 0.08, 1), (w + a, 1), (w + a + r, 0)])
    shake = hit * S(t, 0.2)
    st = dict(STAND, rx=-28.0 * up + 4.0 * hit, dy=7.0 * up - 2.5 * hit + 0.4 * shake, dz=-2.0 * up)
    return posed(st, t, 3.5, lambda s_, bd: grounded(s_, bd, lift=30.0 * up, wx=WRIST0[0] - 8.0 * up), mixv([0] * 6, [0, 4, 10, 14, 12, 8], up),
                 head=6 * up + 10 * hit, jaw=2 + 20 * up + 30 * hit)


def inferno(t):
    """業火(大技): 立って翼を高く広げ、首を反らして溜め、頭を振り下ろして周りを焼く。"""
    w, a, r = secs('inferno')
    up = kp(t, [(0, 0), (w * 0.45, 1), (w + a + r * 0.5, 1), (w + a + r, 0)])
    fire = kp(t, [(w - 0.08, 0), (w + 0.1, 1), (w + a + r * 0.5, 1), (w + a + r, 0)])
    tremble = up * (1 - fire) * S(t, 0.15)
    st = stance(STAND, dict(REAR, rx=REAR['rx'] + 16.0 * fire), up)
    st['dy'] += 0.4 * tremble
    nv = mixv(mixv([0] * 6, [-14, -8, 0, 8, 10, 6], up), [10, 16, 24, 26, 22, 14], fire)
    elev = 66 - 80 * fire
    return posed(st, t, 4.0, lambda s_, bd: grounded(s_, bd).mix(spread(s_, elev, -6, elev + 8, 4, 1.0), sm(up)), nv,
                 head=-12 * up * (1 - fire) + 20 * fire, jaw=2 + 30 * up + 22 * fire + 3 * tremble)


def dive(t):
    """急降下(空中): 翼を高く上げて溜め、翼を後ろへ流して突っ込み、引き起こす。"""
    w, a, r = secs('dive')
    kw = kp(t, [(0, 0), (w * 0.8, 1), (w, 1)])
    kd = kp(t, [(w - 0.05, 0), (w + 0.15, 1), (w + a * 0.7, 1), (w + a, 0)])
    u = (t / 1.0) % 1.0
    st = dict(STAND, rx=-30.0 * (1 - kd) - 6.0 * kw + 26.0 * kd, dy=lift_of(u) * (1 - kd), foot=0, meta=0)
    return posed(st, t, 1.0, lambda s_, bd: flap(s_, u, 1.05, hover=True).mix(spread(s_, 24, 50, 34, 30, 0.7), kd),
                 mixv([10, 12, 12, 8, 4, 2], [8, 6, 2, -4, -8, -8], kd), head=10 * (1 - kd) - 4 * kd, jaw=2 + 10 * kw + 30 * kd, air=lerp(DANGLE, TRAIL, kd))


def fire_rain(t):
    """火の雨(空中): 滞空したまま首を下へ向け、火の玉を吐き続ける。"""
    w, a, r = secs('fire_rain')
    u = (t / 1.0) % 1.0
    ks = kp(t, [(w * 0.5, 0), (w, 1), (w + a, 1), (w + a + r, 0)])
    spit = ks * max(0.0, S(t - w, 0.4))
    st = dict(STAND, rx=-30 + 3 * S(t, 1.0, 1, 0.3), dy=lift_of(u) * 1.3, foot=0, meta=0)
    return posed(st, t, 1.0, lambda s_, bd: flap(s_, u, 1.05, hover=True), mixv([10, 12, 12, 8, 4, 2], [14, 18, 18, 16, 12, 8], ks),
                 head=10 + 16 * ks - 6 * spit, jaw=2 + 14 * ks + 30 * spit, air=DANGLE)


def land_move(t):
    """着地の衝撃(空中 → 地上): 溜めの間は滞空(体は Java が下ろす)、当たりの瞬間に後脚で受けて、手首を突く。"""
    w, a, r = secs('land')
    return land(0.42 * t / w) if t < w else land(0.42 + 0.58 * (t - w) / (a + r))


def wake(t):
    """目覚め: 座った姿(絵 4)から立ち上がって翼を広げ(絵 1)、吠えてから這う姿へ下りる。"""
    w, a, r = secs('wake')
    L = w + a + r
    k1 = kp(t, [(0, 0), (1.1, 1)])
    k2 = kp(t, [(L - 0.7, 0), (L, 1)])
    st = stance(stance(SIT, REAR, k1), STAND, k2)
    spr = sm(k1) * (1 - sm(k2))
    shake = kp(t, [(1.1, 0), (1.3, 1), (L - 0.9, 1), (L - 0.6, 0)])
    nv = mixv(mixv([-18, -14, -6, 6, 12, 12], NECK_REAR, k1), [0] * 6, k2)
    return posed(st, t, 3.0, lambda s_, bd: grounded(s_, bd).mix(spread(s_, 60 if s_ > 0 else 40, -6, 70 if s_ > 0 else 50, 4, 1.0), spr), nv,
                 head=6 * (1 - k1) + 12 * k1 * (1 - k2), jaw=2 + 44 * shake + 3 * shake * S(t, 0.1), yaw=8 * shake * S(t, 0.7), roll=6 * shake * S(t, 0.35),
                 curl=-150 * (1 - k1), tip=8 + 6 * (1 - k1))


def build_anims():
    out = {}
    out['idle'] = sample(4.0, idle, step=0.1)
    out['walk'] = sample(GAIT_WALK[0], gait(GAIT_WALK[0], GAIT_WALK[1], 4.5, 0.5, 2.0, 3.0))
    out['run'] = sample(GAIT_RUN[0], gait(GAIT_RUN[0], GAIT_RUN[1], 6.5, 1.0, 4.0, 5.0))
    out['fly'] = sample(1.6, fly)
    out['hover'] = sample(1.0, hover)
    out['glide'] = sample(3.0, glide, step=0.1)
    out['rear'] = sample(4.0, rear, step=0.1)
    out['sit'] = sample(5.0, sit, step=0.1)
    out['death'] = sample(3.0, death, loop=False, hold=True)
    fns = {'bite': bite, 'claw': claw, 'tail_sweep': tail_sweep, 'breath': breath_pose('breath', False), 'sweep_breath': breath_pose('sweep_breath', True),
           'wing_gust': wing_gust, 'eruption': eruption, 'inferno': inferno, 'takeoff': takeoff, 'dive': dive, 'fire_rain': fire_rain, 'land': land_move,
           'wake': wake, 'roar': lambda t: roar(t * 1.3), 'raid_meteor': raid_meteor, 'raid_great_meteor': raid_great_meteor}
    for mv, fn in fns.items():
        out[mv] = sample(sum(secs(mv)), fn, loop=False)
        assert abs(out[mv]['animation_length'] - sum(secs(mv))) < 1e-3, mv
    for d, (x, z) in {'front': (-5, 0), 'back': (5, 0), 'left': (0, -5), 'right': (0, 5)}.items():
        out['flinch_' + d] = sample(0.5, lambda t, x=x, z=z: Pose().r('hurt', x=kp(t, [(0, 0), (0.1, x), (0.5, 0)]), z=kp(t, [(0, 0), (0.1, z), (0.5, 0)]))
                                    .r('head', x=kp(t, [(0, 0), (0.1, -x * 1.5), (0.5, 0)])), loop=False)
    out['down'] = sample(2.0, lambda t: collapse(kp(t, [(0, 0), (0.7, 1), (1.3, 1), (2.0, 0)])), loop=False)
    out['break'] = sample(3.0, lambda t: collapse(kp(t, [(0, 0), (0.8, 1), (2.1, 1), (3.0, 0)]), -1.0), loop=False)
    anims = {'animation.%s.%s' % (NAME, k): v for k, v in out.items()}
    have = {bn['name'] for bn in json.load(open(os.path.join(GEO, NAME + '.geo.json')))['minecraft:geometry'][0]['bones']}
    for key, a in anims.items():
        miss = set(a['bones']) - have
        assert not miss, (key, miss)
    json.dump({'format_version': '1.8.0', 'animations': anims}, open(os.path.join(ANI, NAME + '.animation.json'), 'w'), separators=(',', ':'))
    print(NAME, len(anims), 'anims')
    return anims


def write_tables():
    """技の時刻の表(data/mmmo/rpg/mob_moves。Java の技が引く)と、歩容の表(assets/mmmo/gaits.json。mob/Gaits が歩きの再生の速さを合わせる)。"""
    out = os.path.join(TOOLS, '..', 'src', 'main', 'resources', 'data', 'mmmo', 'rpg', 'mob_moves', NAME + '.json')
    json.dump({k: {'windup': w, 'active': a, 'recover': r} for k, (w, a, r) in MOVES.items()}, open(out, 'w', encoding='utf-8'), indent=2)
    open(out, 'a').write('\n')
    gpath = os.path.join(ASSETS, 'gaits.json')
    table = json.load(open(gpath, encoding='utf-8'))
    blocks = lambda g: round(g[1] / 0.62 * SCALE / 16.0, 4)
    table[NAME] = [{'anim': 'walk', 'length': GAIT_WALK[0], 'stride': blocks(GAIT_WALK), 'min_speed': 0.0},
                   {'anim': 'run', 'length': GAIT_RUN[0], 'stride': blocks(GAIT_RUN), 'min_speed': 3.2}]
    with open(gpath, 'w', encoding='utf-8') as f:
        json.dump({k: table[k] for k in sorted(table)}, f, indent=2)
        f.write('\n')


# 絵と見比べる姿勢(動きの名前, 時刻, 見る向き, 見下ろす角度)。先頭 4 つが依頼者の絵の 4 枚
POSES = (('rear', 1.0, 130, 4), ('fly', 0.5, 300, 45), ('walk', 0.5, 140, 30), ('sit', 1.0, 115, 30), ('idle', 0.0, 150, 8), ('hover', 0.2, 130, 10), ('sit', 1.0, 90, 2), ('rear', 1.0, 90, 2), ('glide', 0.0, 180, 75), ('hover', 0.2, 180, 5))


def preview():
    import geoshot
    from PIL import Image
    g, tx, gl, an = (os.path.join(GEO, NAME + '.geo.json'), os.path.join(TEX, NAME + '.png'), os.path.join(TEX, NAME + '_glowmask.png'),
                     os.path.join(ANI, NAME + '.animation.json'))
    ims = []
    for k, t, yaw, pitch in POSES:
        rot, pos, scl = geoshot.anim_pose(an, 'animation.%s.%s' % (NAME, k), t, with_scale=True)
        o = os.path.join(PREVIEW, 'mob_%s_%s%s.png' % (NAME, k, '_side' if 6 <= len(ims) < 8 else '_wing' if len(ims) >= 8 else ''))
        geoshot.shot(g, tx, o, yaw=yaw, pitch=pitch, size=900, pose=rot, pos=pos, scl=scl, glow_path=gl, bg=(40, 14, 16))
        ims.append(Image.open(o))
    sheet = Image.new('RGB', (1800, 1800))
    for i, im in enumerate(ims[:4]): sheet.paste(im, ((i % 2) * 900, (i // 2) * 900))
    sheet.save(os.path.join(PREVIEW, 'mob_%s.png' % NAME))
    # 依頼者の絵(tools/dragon/ref/)と並べる: 左 = 絵、右 = 模型
    refs = (('stand', 0), ('fly', 1), ('crawl', 2), ('sit', 3))
    cmp_ = Image.new('RGB', (1800, 4 * 520), (20, 8, 10))
    for name, i in refs:
        rp = os.path.join(HERE, 'ref', '%s_%s.jpg' % (NAME, name))
        if os.path.exists(rp):
            r = Image.open(rp).convert('RGB')
            r = r.resize((900, int(900 * r.size[1] / r.size[0])))
            cmp_.paste(r, (0, i * 520))
        import numpy as _np
        arr = _np.asarray(ims[i]).astype(int)
        mask = _np.abs(arr - _np.array([40, 14, 16])).sum(axis=2) > 24          # 背景でない所
        ys_, xs_ = _np.where(mask)
        box = (max(0, xs_.min() - 8), max(0, ys_.min() - 8), min(900, xs_.max() + 8), min(900, ys_.max() + 8))
        mine = ims[i].crop(box)
        k = min(880 / mine.size[0], 500 / mine.size[1])
        mine = mine.resize((int(mine.size[0] * k), int(mine.size[1] * k)))
        cmp_.paste(mine, (900 + (900 - mine.size[0]) // 2, i * 520 + (520 - mine.size[1]) // 2))
    cmp_.save(os.path.join(PREVIEW, 'mob_%s_compare.png' % NAME))
    wing = Image.new('RGB', (1800, 900))
    for i, im in enumerate(ims[8:10]): wing.paste(im, (i * 900, 0))
    wing.save(os.path.join(PREVIEW, 'mob_%s_wings.png' % NAME))


if __name__ == '__main__':
    for d in (GEO, TEX, ANI, PREVIEW): os.makedirs(d, exist_ok=True)
    # 模型・絵・光る絵は Blockbench で手作りした物(C:/tools/mmmo-models/crater_dragon。依頼者の承認 2026-12-08)なので書き直さない。動きだけ作る
    if not HANDMADE: export_model()
    build_anims()
    write_tables()
    preview()
