"""騎乗用のワイバーン(乗って空を飛ぶ騎獣)の骨組み・モデル・絵・発光マスク・動きを書き出す。

依頼者の指示(2026-11-21): 添付の絵(依頼者の AI 生成画像 4 枚: 人の横で翼の手首を地に突いて立つ・人の上を飛ぶ・暗い所を飛ぶ・頭の寄り)を写して作る。
  騎乗用。乗り方は「自由に飛ぶ(スタミナ制)」、攻撃は「移動専用」、大きさは「画像の通り」(依頼者の決定 2026-11-21)。
  骨組みの作りは火口の竜(gen_crater_dragon.py)と同じ(翼が前脚を兼ねる。手首を地に突いて歩く)。寸法はこの絵から新しく測った。

モチーフの実物と、近いモンスター(CLAUDE.md「モンスターを作る時」):
  実物: 翼竜(プテラノドン類)とコウモリ。翼は前脚(上腕 → 前腕 → 長い指の骨が膜を張る)で、地上では翼を畳み、手首を地に突いて四つ足で歩く(翼で歩く)。
    飛び立つ時は前脚で地を押して跳ね上がる。膜は指の間と、腕の後ろから脇腹までに張る。
  モンスターハンター: リオレウスなどの飛竜種(翼の手首を地に突いて歩く・滞空して羽ばたく・滑空)。形・名前・絵は写さず、翼で歩く体の使い方だけを借りる。
  ファンタジーの所(私の判断。騎乗用の物語上の役目は依頼者が未決のため、絵にある物だけにする): 頭の後ろの 2 対の鰭(縁がぎざぎざの鮭色の板)、赤く光る目。

絵から測った寸法(立ち姿の絵: 人 = 1.8 ブロック = 190 px → 105 px / ブロック。飛ぶ絵: 人 = 150 px → 83 px / ブロック。1 単位 = 1/16 ブロック、描画の倍率 1):
  背の高さ 2.9 ブロック(46)・腹の高さ 1.6(26)・胴(肩から腰)1.25(20)
  上腕 1.6(26。肩から外へ水平)・前腕 2.6(42。肘から地の手首へほぼ垂直)・指 4 本 4.25〜2.75(68・62・54・44)。手首に親指の鉤爪
  翼を畳んだ時、指は手首から後ろ上へ束ねて立てる(絵 1)。広げた翼の端から端まで 約 10 ブロック
  後脚: 腰の高さ 2.0(32)。太く、指 3 本 + 後ろ 1 本に桃白の爪。尾は細く短め(2.5 ブロック)
  頭: 長さ 1.1(18)。口は大きく開く(上顎の両脇に長い牙、下顎の縁に歯、紫の舌)。頭の後ろに鮭色の鰭が 2 対(上へ立つ板と、顎の後ろから横後ろへ張る板)
色: 鱗は暗い緑灰、脚と腹は黒に近い茶、膜と鰭は鮭色、爪は根元が桃色で先が白、口の中は鮭色、舌は紫、目は赤く光る。
使い方: python3 tools/dragon/gen_mount_wyvern.py  → assets/mmmo/geo・textures・animations、tools/preview/mob_mount_wyvern*.png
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

NAME = 'mount_wyvern'
SCALE = 1.0            # 描画の倍率。Java の描画と同じ値
ASSETS = os.path.join(TOOLS, '..', 'src', 'main', 'resources', 'assets', 'mmmo')
GEO, TEX, ANI = (os.path.join(ASSETS, d) for d in ('geo/entity', 'textures/entity', 'animations/entity'))
PREVIEW = os.path.join(TOOLS, 'preview')
D = math.radians

# ------------------------------------------------------------------ 骨組み(モデルの単位、y は下向き、前が z 負)
GROUND = 24.0
BODY_Y = GROUND - 36.0                       # 立ち姿の体の骨(胸と腰の境)の高さ 36
SHOULDER = (6.5, -7.0, -11.0)                # 左の肩(体の空間)
HUM, FORE = 26.0, 42.0                       # 上腕・前腕
WRIST_H = 3.0                                # 地に突いた手首の高さ
WRIST0 = (33.0, -13.0)                       # 立ち姿の手首の位置(世界の x, z)
ELBOW_POLE = (0.25, -1.0, 0.1)               # 地に突いた時、肘は上へ(背より高く。絵 1 の Π の形)
FINGER = (68.0, 62.0, 54.0, 44.0)            # 指 4 本の長さ(外から内へ)
NF = len(FINGER)
FAN_SPREAD = (8.0, 34.0, 62.0, 90.0)         # 広げた指の開き(前腕の向きからの角度)。一番内の指は腕に直角(膜の後ろの縁の骨)
FOLD = (128.0, 134.0, 140.0, 146.0)          # 畳んだ指(手首から後ろ上へ束ねて立てる。絵 1)
HIP = (5.0, 4.0, 12.0)                       # 左の腰の関節(体の空間)
TAIL_Z = 15.0                                # 尾の付け根(体の空間の z)
THIGH, SHIN, META, PAW_H = 16.0, 15.0, 11.0, 2.0    # 腰の高さより長くして、立つ時も膝を前・かかとを後ろへ折る(絵 1。依頼者の指摘 2026-11-21「伸びっぱなし」)
FOOT0 = 8.0                                  # 立ち姿の足(指の付け根)の位置(世界の z)
META_A = -38.0                               # かかとから先の骨の向き(度。負 = 下前へ)
NECK = [(9.0, 5.5), (8.2, 5.5), (7.6, 5.0)]  # (太さ, 長さ)。首は短く太い
NECK_REST = [-18, -6, 6]
HEAD_REST = 14
TAIL = [(7.0, 7.0), (6.0, 7.0), (5.0, 7.0), (4.0, 7.0), (3.0, 6.5)]
TAIL_REST = [-16, -8, -4, 0, 2]
NECKS = ['neck%d' % i for i in range(len(NECK))]
TAILS = ['tail%d' % i for i in range(len(TAIL))] + ['tail_tip']
SIDES = ((1, 'l'), (-1, 'r'))
HIND = (('hl', 1), ('hr', -1))
UP = (0.0, -1.0, 0.0)
SEAT = (0.0, -9.5, -5.0)                     # 乗り手の座る所(体の空間。肩の間の背の上)。Java の WyvernEntity.SEAT_Y と合わせる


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
    """体の骨の姿勢: 前後の傾き rx(度。負 = 胸を起こす)、持ち上げ dy(上が正)、前後 dz(後ろが正)。"""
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


# ---- 翼(上腕 → 前腕 → 手首 → 指 4 本)
class Wing:
    def __init__(self, hd, fd, hn, fn, hb, fb, fans):
        self.v = tuple(tuple(map(float, x)) for x in (hd, fd, hn, fn, hb, fb, fans))

    def mix(self, o, k):
        return WingMix(self, o, k)

    def frames(self):
        hd, fd, hn, fn, hb, fb, fans = self.v
        return aim(hd, hn, hb), aim(fd, fn, fb), fans


class WingMix:
    def __init__(self, a, b_, k):
        self.a, self.b, self.k = a, b_, float(k)

    def mix(self, o, k):
        return WingMix(self, o, k)


def dirv(s, elev, sweep):
    e, w = D(elev), D(sweep)
    return (s * math.cos(e) * math.cos(w), -math.sin(e), math.cos(e) * math.sin(w))


def spread(s, elev, sweep=0.0, elev2=None, bend=0.0, fan=1.0):
    """広げた翼。elev2: 前腕の持ち上げ(既定は上腕と同じ)、bend: 前腕を後ろへ曲げる(度)、fan: 指の開きの割合(0 = 畳んだ束、1 = 広げきり)。"""
    hd = dirv(s, elev, sweep)
    fd = dirv(s, elev if elev2 is None else elev2, sweep + bend)
    fans = tuple(f0 + (f1 - f0) * fan for f0, f1 in zip(FOLD, FAN_SPREAD))
    return Wing(hd, fd, UP, UP, (0, 0, 1), (0, 0, 1), fans)


def grounded(s, body, wz=None, wx=None, lift=0.0, fold=FOLD):
    """地に突いた翼(前脚)。絵 1 の形: 上腕を肩から外へ水平に出して肘を背より高く上げ、前腕をほぼ垂直に下ろして手首を
    世界の (s·wx, 地面 + WRIST_H + lift, wz) に突く。指は手首から後ろ上へ束ねて立てる。"""
    wz, wx = WRIST0[1] if wz is None else wz, WRIST0[0] if wx is None else wx
    sh = np.array([s * SHOULDER[0], SHOULDER[1], SHOULDER[2]])
    hand = body.local((s * wx, GROUND - WRIST_H - lift, wz))
    el = elbow_ik(sh, hand, HUM, FORE, (s * ELBOW_POLE[0], ELBOW_POLE[1], ELBOW_POLE[2]))
    hd, fd = norm(el - sh), norm(hand - el)
    back = (0.0, 0.0, 1.0)
    n = norm(np.cross(fd, np.array(back)))
    return Wing(hd, fd, n, n, back, back, fold)


def wing_local(w, near_h=None, near_f=None):
    if isinstance(w, WingMix):
        ea, fa, na = wing_local(w.a, near_h, near_f)
        eb, fb, nb = wing_local(w.b, near_h, near_f)
        return lerp(ea, eb, w.k), lerp(fa, fb, w.k), lerp(na, nb, w.k)
    Rh, Rf, fans = w.frames()
    return euler(Rh, near_h), euler(Rh.T @ Rf, near_f), fans


WING_REST = {nm: wing_local(grounded(s, Body())) for s, nm in SIDES}


# ------------------------------------------------------------------ 材質
SCALE_C, DARK_C = (54, 64, 58), (36, 31, 31)
MATS = {}


def mat(kind, col):
    key = (kind, col)
    for k, v in MATS.items():
        if v == key: return k
    MATS[len(MATS)] = key
    return len(MATS) - 1


GREEN = mat('scales', SCALE_C)               # 背・首・頭・腕の鱗(暗い緑灰)
GREEN_DK = mat('scales', (42, 50, 46))
DARK = mat('scales', DARK_C)                 # 腹と脚(黒に近い茶)
FRILL = mat('hide', (176, 110, 94))          # 鰭(鮭色)
FRILL_DK = mat('hide', (140, 82, 70))
GUM = mat('flesh', (168, 106, 96))           # 口の中(鮭色)
TONGUE = mat('flesh', (96, 82, 112))         # 舌(紫)
TOOTH = mat('bone', (240, 236, 214))
CLAW_B = mat('horn', (204, 146, 146))        # 爪の根元(桃色)
CLAW_T = mat('bone', (242, 238, 230))        # 爪の先(白)
EYE = mat('glow', (255, 16, 16))


def fade(y0, y1):
    """箱の中の y が y0 → y1 で緑灰から黒茶へ移る鱗(腹)。"""
    return mat('fade:%.2f:%.2f:%d:%d:%d' % ((y0, y1) + DARK_C), SCALE_C)


m = Model()
b, pv = m.box, m.pivot


def part(parent, name, off=(0, 0, 0), rot=(0, 0, 0)):
    return m.part(parent, off, tuple(D(a) for a in rot), name=name)


def claw(parent, x, y, z, L, t=1.0, rot=(35, 0, 0)):
    """鉤爪(根元が桃色で太く、先が白く細く曲がる 2 節)。-z へ伸びる。"""
    c = pv(parent, x, y, z, D(rot[0]), D(rot[1]), D(rot[2]))
    b(c, CLAW_B, -t / 2, -t / 2, -L * 0.55, t, t, L * 0.55)
    c2 = pv(c, 0, 0, -L * 0.5, D(30), 0, 0)
    b(c2, CLAW_T, -t * 0.35, -t * 0.35, -L * 0.55, t * 0.7, t * 0.7, L * 0.55)
    return c


def frill(parent, x, y, z, rot, spikes, t=0.7, mt=None):
    """鰭: 根元を揃えた細い板を扇に並べ、縁をぎざぎざにする。spikes = [(長さ, 幅, 開き度)]。+y の向きへ立つ。"""
    q = pv(parent, x, y, z, D(rot[0]), D(rot[1]), D(rot[2]))
    for i, (L, w, a) in enumerate(spikes):
        r = pv(q, 0, 0, 0, D(a), 0, 0)
        b(r, (mt if mt is not None else FRILL) if i % 2 == 0 else FRILL_DK, -t / 2, -L, -w / 2, t, L, w)
    return q


# ------------------------------------------------------------------ 形
root = m.root
body = part(root, 'body', (0, BODY_Y, 0), (0, 0, 0))
b(body, fade(1.0, 7.0), -7.0, -9.0, -16.0, 14.0, 17.0, 17.0)     # 胸(厚い)
b(body, GREEN_DK, -5.5, -10.2, -15.0, 11.0, 2.0, 13.0)          # 背の盛り上がり(鞍を置く所)
for s in (-1, 1):                                                # 肩の鱗の段
    b(body, GREEN, s * 5.5 - 2.0, -9.6, -14.0, 4.0, 5.0, 7.0)
lower = part(body, 'body_lower', (0, 0, 0), (0, 0, 0))
b(lower, fade(0.5, 5.5), -5.5, -7.0, 0.0, 11.0, 13.0, TAIL_Z + 1.0)   # 腹と腰
b(lower, GREEN_DK, -4.0, -7.8, 1.0, 8.0, 1.6, TAIL_Z - 1.0)

# 首(3 節。短く太い)と頭
seg, z0 = body, -16.0
for i, (w, L) in enumerate(NECK):
    seg = part(seg, NECKS[i], (0, -4.0 if i == 0 else 0, z0), (NECK_REST[i], 0, 0))
    b(seg, fade(-w * 0.1, w * 0.45), -w / 2, -w / 2, -L, w, w, L + 1.0)
    z0 = -L
head = part(seg, 'head', (0, 0, z0), (HEAD_REST, 0, 0))
b(head, GREEN, -4.2, -4.4, -8.0, 8.4, 7.0, 8.6)                 # 頭蓋
b(head, GREEN, -3.2, -3.4, -17.5, 6.4, 4.6, 10.0)               # 上顎(長い鼻面)
b(head, GREEN_DK, -3.4, -3.8, -16.5, 6.8, 1.0, 8.5)             # 鼻筋
b(head, GREEN_DK, -4.6, -5.2, -8.6, 9.2, 1.4, 5.0)              # 眉の張り出し(目の上を覆う)
b(head, GUM, -2.9, 1.0, -17.2, 5.8, 0.6, 14.0)                  # 上顎の内(鮭色)
for s in (-1, 1):
    b(head, EYE, (3.9 if s > 0 else -5.1), -3.4, -7.4, 1.2, 1.4, 1.6)    # 目(赤く光る)
    b(head, GUM, s * 2.85 - 0.45, 0.6, -17.2, 0.9, 1.0, 13.0)            # 上の歯茎(両脇)
    for i in range(8):                                                   # 上の牙(長い。白)
        L_ = 2.8 if i in (1, 4) else 2.0
        b(head, TOOTH, s * 2.6 - 0.35, 1.4, -16.6 + i * 1.6, 0.7, L_, 0.7)
    # 鰭 1: 頭の後ろの上から立つ板(目の後ろ。上へ高く、少し後ろへ反る)
    frill(head, s * 3.2, -4.4, -1.5, (-12, 0, s * 10), [(9.0, 3.4, 0), (11.5, 3.0, -7), (8.5, 3.0, -15), (6.5, 2.6, 8), (5.0, 2.4, -24)])
    # 鰭 2: 顎の後ろから横後ろへ張る板
    frill(head, s * 4.0, 0.5, -0.5, (-70, s * 35, s * 70), [(8.0, 3.6, 0), (10.0, 3.2, -10), (7.0, 3.0, 11), (6.0, 2.8, -21), (4.5, 2.4, 22)])
jaw = part(head, 'jaw', (0, 1.6, -3.5), (24, 0, 0))
b(jaw, GREEN, -3.0, 0, -14.0, 6.0, 2.4, 14.6)                   # 下顎
b(jaw, DARK, -2.6, 2.2, -12.0, 5.2, 0.8, 11.0)
b(jaw, GUM, -2.6, -0.4, -13.6, 5.2, 0.6, 13.4)                  # 下顎の内(鮭色)
tongue = pv(jaw, 0, -0.6, -3.0, D(-6), 0, 0)
b(tongue, TONGUE, -1.1, -0.5, -8.0, 2.2, 0.9, 8.4)              # 舌(紫)
b(tongue, TONGUE, -0.7, -0.4, -11.0, 1.4, 0.7, 3.4)
for s in (-1, 1):
    for i in range(6):                                          # 下の歯(縁に沿って)
        b(jaw, TOOTH, s * 2.35 - 0.35, -1.5, -13.0 + i * 1.8, 0.7, 1.6, 0.7)

# 翼(前脚を兼ねる): 上腕 → 前腕 → 手首(親指の鉤爪)→ 指 4 本(先に爪)
SECTOR_G0 = tuple(FAN_SPREAD[k + 1] - FAN_SPREAD[k] for k in range(NF - 1))
SECTOR_SAG = 0.10
INNER = FINGER[-1]                       # 一番内の指の長さ = 前腕の後ろの膜の、手首での奥行き
FORE_PANEL = (INNER * 0.92, INNER)       # 前腕の後ろの膜(肘・手首での奥行き)
HUM_PANEL = (TAIL_Z + 10.0, INNER * 0.92)    # 上腕の後ろの膜(肩・肘での奥行き)。肩では脇腹から腰まで張る
MEMB_RGB = ((160, 92, 78), (138, 78, 66))    # 膜の色(上・下)
MEMB_SIDE = {'l': 1, 'r': -1}


def sheet(parent, nm, kind, y0, y1, depth):
    """膜の面 1 枚(上・下の 2 層)。kind = 切り抜きの形。"""
    t = MEMB_SIDE[nm]
    top, bot = mat(kind, MEMB_RGB[0]), mat(kind, MEMB_RGB[1])
    b(parent, top, -0.35 if t < 0 else 0.0, y0, 0.0, 0.35, y1 - y0, depth)
    b(parent, bot, 0.0 if t < 0 else -0.35, y0, 0.0, 0.35, y1 - y0, depth)


for s, nm in SIDES:
    eh, ef, fans0 = WING_REST[nm]
    hum = part(body, 'wing_' + nm, (s * SHOULDER[0], SHOULDER[1], SHOULDER[2]), eh)
    b(hum, GREEN, -1.9, -1.0, -1.9, 3.8, HUM + 1.5, 3.8)
    b(hum, GREEN_DK, -2.6, -1.8, -2.6, 5.2, 4.6, 5.2)          # 肩
    fore = part(hum, 'wing_fore_' + nm, (0, HUM, 0), ef)
    b(fore, GREEN, -1.6, -1.2, -1.6, 3.2, FORE + 1.0, 3.2)
    b(fore, GREEN_DK, -2.1, -2.0, -2.1, 4.2, 4.0, 4.2)         # 肘(角ばった節)
    mh = part(hum, 'memb_hum_' + nm, (0, 0, 0), (0, 0, 0))     # 上腕の後ろ(脇腹まで)の膜
    sheet(mh, nm, 'wingq:%.1f:%.2f:%.2f:0.10' % (HUM, HUM_PANEL[0], HUM_PANEL[1]), 0.0, HUM, HUM_PANEL[0] + 0.5)
    mf = part(fore, 'memb_fore_' + nm, (0, 0, 0), (0, 0, 0))   # 前腕の後ろ(一番内の指まで)の膜
    sheet(mf, nm, 'wingq:%.1f:%.2f:%.2f:0.06' % (FORE, FORE_PANEL[0], FORE_PANEL[1]), 0.0, FORE, max(FORE_PANEL) + 0.5)
    wr = part(fore, 'wing_hand_' + nm, (0, FORE, 0), (0, 0, 0))   # 手首(地を突く節と親指の鉤爪)
    b(wr, GREEN_DK, -2.0, -1.5, -2.0, 4.0, 3.6, 4.0)
    th = pv(wr, 0, 1.0, -1.8, D(40), 0, 0)
    b(th, GREEN, -0.7, -0.6, -2.6, 1.4, 1.2, 2.8)
    claw(th, 0, 0, -2.5, 6.5, 1.8, (20, 0, 0))                 # 手首の親指の鉤爪(大きい。絵 1・4。依頼者の指摘 2026-11-22)
    for k, L in enumerate(FINGER):
        f = part(wr, 'finger%d_%s' % (k + 1, nm), (0, 0, 0), (fans0[k], 0, 0))
        b(f, GREEN, -0.8, 0, -0.8, 1.6, L * 0.5, 1.6)           # 指の骨(先ほど細い)
        b(f, GREEN_DK, -0.6, L * 0.5, -0.6, 1.2, L * 0.5, 1.2)
        cl = pv(f, 0, L - 0.2, 0, D(-90), 0, 0)                # 指先の爪(桃白)
        claw(cl, 0, 0, -0.2, 6.0, 1.6, (-24, 0, 0))            # 指先の爪(大きい。絵 4)
        if k == NF - 1: continue
        mem = part(f, 'memb%d_%s' % (k + 1, nm), (0, 0, 0), (0, 0, 0))   # 隣の指までの膜
        g0, Lb = SECTOR_G0[k], FINGER[k + 1]
        sheet(mem, nm, 'wing:%.1f:%.1f:%.1f:%.2f' % (g0, L, Lb, SECTOR_SAG), 0.0, L + 0.3, max(L, Lb) * math.sin(D(g0)) + 0.6)

# 後脚(太い逆関節): 腿 → 脛 → かかとから先 → 足(指 3 本 + 後ろ 1 本、桃白の爪)
for nm, s in HIND:
    lg = part(lower, 'leg_' + nm, (s * HIP[0], HIP[1], HIP[2]), (LEG_REST[0], 0, 0))
    b(lg, DARK, -3.2, -3.0, -3.8, 6.4, THIGH + 3.0, 7.6)
    sh = part(lg, 'shin_' + nm, (0, THIGH, 0), (LEG_REST[1], 0, 0))
    b(sh, DARK, -2.3, -0.8, -2.3, 4.6, SHIN + 1.2, 4.6)
    hk = part(sh, 'hock_' + nm, (0, SHIN, 0), (LEG_REST[2], 0, 0))
    b(hk, DARK, -1.8, -0.6, -1.8, 3.6, META + 0.6, 3.6)
    pw = part(hk, 'paw_' + nm, (0, META, 0), (LEG_REST[3], 0, 0))
    b(pw, DARK, -2.6, 0, -3.6, 5.2, PAW_H, 5.0)
    for x in (-1.9, 0.0, 1.9):
        t = pv(pw, x, 0.8, -3.4, 0, D(-x * 8), 0)
        b(t, DARK, -0.7, -0.6, -2.6, 1.4, 1.2, 2.8)
        claw(t, 0, -0.2, -2.5, 5.5, 1.5, (8, 0, 0))             # 足の爪(大きい。絵 1)
    claw(pw, 0, 0.8, 1.2, 4.2, 1.3, (8, 180, 0))                # 後ろの指

# 尾(5 節 + 先。細く短め)
seg, z0 = lower, TAIL_Z
for i, (w, L) in enumerate(TAIL):
    seg = part(seg, TAILS[i], (0, -2.0 if i == 0 else 0, z0), (TAIL_REST[i], 0, 0))
    b(seg, fade(-w * 0.05, w * 0.4), -w / 2, -w / 2, -0.6, w, w * 0.9, L + 0.6)
    z0 = L
tip = part(seg, 'tail_tip', (0, 0, z0), (0, 0, 0))
b(tip, GREEN, -1.0, -1.0, -0.4, 2.0, 1.8, 5.0)
b(tip, FRILL_DK, -0.35, -2.4, 0.5, 0.7, 4.6, 4.0)                # 尾の先の小さな鰭


def export_model():
    info = export(m, NAME, MATS, os.path.join(GEO, NAME + '.geo.json'), os.path.join(TEX, NAME + '.png'), os.path.join(TEX, NAME + '_glowmask.png'),
                  R=1.0, seed=211, hurt_y=36.0, bounds=(14, 8))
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


def sample(L, fn, step=0.05, loop=True, hold=False):
    n = max(2, int(round(L / step)))
    times = [L * i / n for i in range(n + 1)]
    frames = [fn(t) for t in times]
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
    p = Pose()
    p.r('body', x=rx).p('body', y=dy, z=dz)
    return p, Body(rx, dy, dz)


def put_leg(p, body, nm, s, world=None, **kw):
    loc = leg_local(body, world if world is not None else leg_world(body, s, **kw))
    for bone, v, r0 in zip(('leg_', 'shin_', 'hock_', 'paw_'), loc, LEG_REST):
        p.r(bone + nm, x=v - r0)
    return p


def legs(p, body, **kw):
    for nm, s in HIND: put_leg(p, body, nm, s, **kw)
    return p


def panel_k(f_inner):
    """腕の後ろの膜の奥行きの割合: 一番内の指が腕に直角(90 度)で 1、畳むほど(指が肘へ向くほど)浅くなる。"""
    return max(0.3, math.sin(D(min(178.0, max(2.0, f_inner)))) ** 1.5)


def put_wing(p, s, nm, w):
    r_h, r_f, r_fans = WING_REST[nm]
    eh, ef, fans = wing_local(w, r_h, r_f)
    p.r('wing_' + nm, *(a - c for a, c in zip(eh, r_h)))
    p.r('wing_fore_' + nm, *(a - c for a, c in zip(ef, r_f)))
    for k in range(NF):
        p.r('finger%d_%s' % (k + 1, nm), x=fans[k] - r_fans[k])
    for k in range(NF - 1):        # 指の間の膜: 面の奥の縁が隣の指に沿うよう、奥行きを tan(開き) の比で伸び縮みさせる
        g = min(60.0, max(1.0, fans[k + 1] - fans[k]))
        p.s('memb%d_%s' % (k + 1, nm), (1, 1, math.tan(D(g)) / math.tan(D(SECTOR_G0[k]))))
    k_ = panel_k(fans[-1])
    p.s('memb_fore_' + nm, (1, 1, k_)).s('memb_hum_' + nm, (1, 1, k_))
    return p


def wings(p, fn):
    for s, nm in SIDES: put_wing(p, s, nm, fn(s))
    return p


def neck(p, vals, head=0.0, yaw=0.0):
    for n, v in zip(NECKS, vals):
        p.r(n, x=v, y=yaw / len(NECKS))
    p.r('head', x=head)
    return p


def tail(p, t, L, swing=5.0, wave=2.5, lift=0.0):
    n_ = len(TAILS)
    for i, n in enumerate(TAILS):
        ph = -i * 0.1
        p.r(n, x=lift / n_ + wave * S(t, L, 1, ph), y=swing * S(t, L, 1, ph - 0.05))
    return p


def flap(s, u, big=1.0, hover=False):
    """羽ばたき一周(u: 0〜1)。0 = 振り上げきり(絵 2・3 の V 字)→ 0.45 = 打ち下ろしきり → 前腕を曲げ指を狭めて上げる。"""
    top, bot = ((44, -28) if not hover else (46, -34))
    top, bot = top * big, bot * big
    e = kp(u, [(0, top), (0.45, bot), (0.55, bot + 5), (1.0, top)])
    e2 = kp((u - 0.08) % 1.0, [(0, top + 12), (0.45, bot - 8), (0.55, bot), (1.0, top + 12)])
    sweep = kp(u, [(0, 4), (0.45, -8), (0.72, 10), (1.0, 4)]) if not hover else kp(u, [(0, 16), (0.45, -24), (0.76, 14), (1.0, 16)])
    bend = kp(u, [(0, 14), (0.2, 0), (0.45, 0), (0.72, 48), (1.0, 14)])
    fan = kp(u, [(0, 0.88), (0.2, 1.0), (0.48, 1.0), (0.76, 0.55), (1.0, 0.88)])
    return spread(s, e, sweep, e2, bend, fan)


def lift_of(u):
    return kp(u, [(0, -0.6), (0.45, 1.2), (0.65, 0.7), (1.0, -0.6)])


TRAIL = (-45.0, 50.0, -35.0, 40.0)    # 飛ぶ時の後脚(膝を前へ上げ、脛を後ろへ折り、足を前下へ。絵 2・3 と同じく折る)
DANGLE = (-70.0, 25.0, -50.0, 40.0)   # 滞空の後脚(膝を前へ高く上げ、脛を下後ろへ、足を前へ出して指を下へ握る。絵 2・3)


def air_legs(p, body, a, b_=None, k=0.0, sway=0.0):
    w = a if b_ is None else lerp(a, b_, k)
    for nm, s in HIND:
        put_leg(p, body, nm, s, world=(w[0] + body.rx + sway * s, w[1] + body.rx, w[2] + body.rx, w[3] + body.rx))
    return p


def idle(t):
    L = 4.0
    br = S(t, L)
    p, bd = start(0.6 * br, 0.3 * br)
    legs(p, bd)
    wings(p, lambda s: grounded(s, bd))
    neck(p, [1.2 * S(t, L, 1, 0.1), 1.0 * S(t, L, 1, 0.15), 0], head=-1.5 * S(t, L, 1, 0.3), yaw=6 * S(t, L, 0.5))
    p.r('jaw', x=2 * max(0.0, S(t, L, 2)))
    return tail(p, t, L, 5, 2)


def gait(L, stride, lift_h, bob, low, sway):
    """翼で歩く: 翼の手首と後脚の対角を一緒に出す。"""
    def step(u):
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
        neck(p, [4 + low * 0.6, 2, -2], head=-2 + 2 * S(t, L, 2, 0.2), yaw=-sway * 0.8 * S(t, L))
        p.r('jaw', x=2 + low)
        return tail(p, t, L, 7, 2)
    return f


def fly(t):
    L = 1.2
    u = (t / L) % 1.0
    p, bd = start(kp(u, [(0, 2), (0.45, -2), (1.0, 2)]), lift_of(u))
    wings(p, lambda s: flap(s, u))
    neck(p, [6, 4, 2], head=-4 + 3 * S(t, L, 1, 0.2))
    p.r('jaw', x=10 + 3 * S(t, L, 1, 0.3))
    air_legs(p, bd, TRAIL, sway=3 * S(t, L))
    return tail(p, t, L, 3, 3, lift=-10)


def hover(t):
    """滞空(絵 2・3): 翼を V 字に振り上げて打ち下ろし、後脚を垂らして指を握り、頭を下げて口を開く。乗り手が座れるよう体は大きく傾けない。"""
    L = 0.9
    u = (t / L) % 1.0
    p, bd = start(-10 + 2 * S(t, L, 1, 0.3), lift_of(u) * 1.3)
    wings(p, lambda s: flap(s, u, 1.05, hover=True))
    neck(p, [12, 10, 8], head=12 + 2 * S(t, L, 1, 0.25))
    p.r('jaw', x=26 + 4 * S(t, L, 1, 0.3))
    air_legs(p, bd, DANGLE, sway=4 * S(t, L))
    return tail(p, t, L, 4, 4, lift=-8)


def glide(t):
    L = 3.0
    p, bd = start(2, 0.5 * S(t, L))
    wings(p, lambda s: spread(s, 6 + 4 * S(t, L), 4 + 3 * S(t, L, 1, 0.2), 10 + 5 * S(t, L, 1, -0.1), 4, 1.0))
    neck(p, [6, 4, 2], head=-4)
    p.r('jaw', x=8)
    air_legs(p, bd, TRAIL, sway=2 * S(t, L, 2))
    return tail(p, t, L, 4, 2, lift=-10)


def takeoff(t):
    """飛び立つ(0.8 秒): 沈んで溜め、手首で地を押して跳ね上がり、翼を広げて打ち下ろす。"""
    k = kp(t, [(0, 0), (0.25, 1), (0.4, 0)])
    air = kp(t, [(0.3, 0), (0.55, 1)])
    p, bd = start(kp(t, [(0, 0), (0.25, 4), (0.5, -10), (0.8, -10)]), -4.0 * k + 3.0 * air)
    w = kp(t, [(0, 0), (0.3, 1)])
    u = kp(t, [(0.3, 0.0), (0.8, 0.5)])
    wings(p, lambda s: grounded(s, bd).mix(flap(s, u, 1.05, hover=True), w))
    for nm, s in HIND:
        g = leg_world(bd, s)
        put_leg(p, bd, nm, s, world=lerp(g, tuple(v + bd.rx for v in DANGLE), air))
    neck(p, [kp(t, [(0, 0), (0.8, 12)]), kp(t, [(0, 0), (0.8, 10)]), kp(t, [(0, 0), (0.8, 8)])], head=kp(t, [(0, 0), (0.8, 12)]))
    p.r('jaw', x=kp(t, [(0, 2), (0.8, 26)]))
    return tail(p, t, 0.8, 3, 3)


def land(t):
    """降りる(0.7 秒): 滞空から後脚で受け、翼を畳んで手首を突く。"""
    air = kp(t, [(0, 1), (0.3, 0)])
    imp = kp(t, [(0.25, 0), (0.35, 1), (0.7, 0)])
    p, bd = start(kp(t, [(0, -10), (0.3, -2), (0.4, 3), (0.7, 0)]), 3.0 * air - 3.0 * imp)
    w = kp(t, [(0, 1), (0.3, 1), (0.7, 0)])
    u = kp(t, [(0, 0.0), (0.3, 0.45), (0.7, 0.5)])
    wings(p, lambda s: grounded(s, bd).mix(flap(s, u, 1.05, hover=True), w))
    for nm, s in HIND:
        g = leg_world(bd, s)
        put_leg(p, bd, nm, s, world=lerp(g, tuple(v + bd.rx for v in DANGLE), air))
    neck(p, [kp(t, [(0, 12), (0.7, 0)]), kp(t, [(0, 10), (0.7, 0)]), kp(t, [(0, 8), (0.7, 0)])], head=kp(t, [(0, 12), (0.7, 0)]))
    p.r('jaw', x=kp(t, [(0, 26), (0.7, 2)]))
    return tail(p, t, 0.7, 3, 3)


GAIT_WALK, GAIT_RUN = (1.4, 10.0), (0.8, 16.0)      # (周期, 接地の間に足が後ろへ滑る量 = 単位)


def build_anims():
    out = {}
    out['idle'] = sample(4.0, idle, step=0.1)
    out['walk'] = sample(GAIT_WALK[0], gait(GAIT_WALK[0], GAIT_WALK[1], 4.0, 0.4, 1.5, 2.5))
    out['run'] = sample(GAIT_RUN[0], gait(GAIT_RUN[0], GAIT_RUN[1], 6.0, 0.9, 3.0, 4.0))
    out['fly'] = sample(1.2, fly)
    out['hover'] = sample(0.9, hover)
    out['glide'] = sample(3.0, glide, step=0.1)
    out['takeoff'] = sample(0.8, takeoff, loop=False, hold=True)
    out['land'] = sample(0.7, land, loop=False)
    anims = {'animation.%s.%s' % (NAME, k): v for k, v in out.items()}
    have = {bn['name'] for bn in json.load(open(os.path.join(GEO, NAME + '.geo.json')))['minecraft:geometry'][0]['bones']}
    for key, a in anims.items():
        miss = set(a['bones']) - have
        assert not miss, (key, miss)
    json.dump({'format_version': '1.8.0', 'animations': anims}, open(os.path.join(ANI, NAME + '.animation.json'), 'w'), separators=(',', ':'))
    print(NAME, len(anims), 'anims')
    return anims


# 絵と見比べる姿勢(動きの名前, 時刻, 見る向き, 見下ろす角度)。先頭 3 つが依頼者の絵(立つ・飛ぶ・頭の寄り)
POSES = (('idle', 0.0, 200, 4), ('hover', 0.0, 160, -14), ('idle', 0.0, 215, 4), ('hover', 0.0, 180, -25), ('walk', 0.3, 120, 20), ('fly', 0.3, 90, 2),
         ('hover', 0.0, 90, 2), ('idle', 0.0, 90, 2))


def preview():
    import geoshot
    from PIL import Image
    g, tx, gl, an = (os.path.join(GEO, NAME + '.geo.json'), os.path.join(TEX, NAME + '.png'), os.path.join(TEX, NAME + '_glowmask.png'),
                     os.path.join(ANI, NAME + '.animation.json'))
    ims = []
    for i, (k, t, yaw, pitch) in enumerate(POSES):
        rot, pos, scl = geoshot.anim_pose(an, 'animation.%s.%s' % (NAME, k), t, with_scale=True)
        o = os.path.join(PREVIEW, 'mob_%s_%d_%s.png' % (NAME, i, k))
        geoshot.shot(g, tx, o, yaw=yaw, pitch=pitch, size=900, pose=rot, pos=pos, scl=scl, glow_path=gl, bg=(120, 10, 10))
        ims.append(Image.open(o))
    sheet = Image.new('RGB', (1800, 1800))
    for i, im in enumerate(ims[4:8]): sheet.paste(im, ((i % 2) * 900, (i // 2) * 900))
    sheet.save(os.path.join(PREVIEW, 'mob_%s.png' % NAME))
    # 依頼者の絵(tools/dragon/ref/)と並べる: 左 = 絵、右 = 模型
    refs = ('stand', 'fly', 'head', 'dark')
    cmp_ = Image.new('RGB', (1800, 4 * 600), (20, 8, 10))
    for i, name in enumerate(refs):
        r = Image.open(os.path.join(HERE, 'ref', '%s_%s.jpg' % (NAME, name))).convert('RGB').resize((600, 600))
        cmp_.paste(r, (150, i * 600))
        arr = np.asarray(ims[i]).astype(int)
        mask = np.abs(arr - np.array([120, 10, 10])).sum(axis=2) > 24
        ys_, xs_ = np.where(mask)
        box = (max(0, xs_.min() - 8), max(0, ys_.min() - 8), min(900, xs_.max() + 8), min(900, ys_.max() + 8))
        mine = ims[i].crop(box)
        k = min(880 / mine.size[0], 580 / mine.size[1])
        mine = mine.resize((int(mine.size[0] * k), int(mine.size[1] * k)))
        cmp_.paste(mine, (900 + (900 - mine.size[0]) // 2, i * 600 + (600 - mine.size[1]) // 2))
    cmp_.save(os.path.join(PREVIEW, 'mob_%s_compare.png' % NAME))


if __name__ == '__main__':
    for d in (GEO, TEX, ANI, PREVIEW): os.makedirs(d, exist_ok=True)
    export_model()
    build_anims()
    preview()
