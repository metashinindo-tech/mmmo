"""Modular Staves(依頼者の別の MOD)の tools/gen_anims_fafnir.py の写し(竜の動きの部品)。gen_frost_wyvern.py が読み込んで A(動きの辞書)と各関数を使う。
読み込み先と名前だけ本作向けに直した。
"""

import json, math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'dragon_anim_base.py'), encoding='utf-8').read())
import numpy as np
import dragon_rig as DR

NAME = os.environ.get('DRAGON_NAME', 'frost_wyvern')
RIG = anim_post.Rig(json.load(open(GEO + NAME + '.geo.json')))
REST = RIG.rest
NECKS = ['neck0', 'neck1', 'neck2', 'neck3']
# 広げた時の指の長さと板の奥行きの倍率(本作の追加。gen_frost_wyvern.py が環境変数で渡す)
WING_SPREAD_K = float(os.environ.get('DRAGON_WING_K', '1'))
MEMB_SPREAD_K = float(os.environ.get('DRAGON_MEMB_K', '1'))
TAILS = ['tail0', 'tail1', 'tail2', 'tail3', 'tail4', 'tail5', 'tail_tip']
SIDES = ((1, 'l'), (-1, 'r'))
UP = (0, -1, 0)


def lerp(a, b, k):
    return tuple(x + (y - x) * k for x, y in zip(a, b))


# ------------------------------------------------------------------ 翼
def spread_dir(s, elev, sweep):
    """外へ水平に伸ばした向きを、elev(度、上が正)だけ持ち上げ、sweep(度、後ろが正)だけ後ろへ流す。"""
    e, w = math.radians(elev), math.radians(sweep)
    return (s * math.cos(e) * math.cos(w), -math.sin(e), math.cos(e) * math.sin(w))


class Wing:
    """翼の姿勢: 上腕・前腕の向き(体の空間)、面の法線の手掛かり、指の開く側、指の開き(度)。"""
    def __init__(self, hd, fd, hn, fn, back, fans):
        self.hd, self.fd, self.hn, self.fn, self.back, self.fans = (tuple(map(float, v)) for v in (hd, fd, hn, fn, back, fans))

    def mix(self, o, k):
        return Wing(*(lerp(a, b, k) for a, b in ((self.hd, o.hd), (self.fd, o.fd), (self.hn, o.hn), (self.fn, o.fn), (self.back, o.back), (self.fans, o.fans))))


def folded(s, hand=None, fans=DR.FINGER_FOLD, comp=None):
    """畳んだ翼。hand: 手首の位置(体の空間。既定は休みの姿勢)。comp=(体の x 回転(度), 体の位置 y(上が正), z): 体を動かした分を打ち消して手首を地に留める。"""
    if comp is not None:
        h = np.array(hand if hand is not None else (s * 11.5, 24.0 - DR.BODY_Y - DR.WRIST_H, -17.0), dtype=float)
        rx, dy, dz = comp
        h = DR.rotm(-rx, 0, 0) @ (h - np.array([0.0, -dy, dz]))
        hand = tuple(h)
    hd, fd = DR.folded_dirs(s, hand)
    return Wing(hd, fd, DR.FOLD_N, DR.FOLD_N, DR.fold_back(s), fans)


def spread(s, elev, sweep=0.0, elev2=None, bend=0.0, fan=1.0, tuck=0.0):
    """広げた翼。elev2: 前腕の持ち上げ(既定は上腕と同じ)、bend: 前腕を後ろへ畳む(度)、fan: 指の開きの割合、tuck: 指を後ろへ寄せる(度)。"""
    hd = spread_dir(s, elev, sweep)
    fd = spread_dir(s, elev if elev2 is None else elev2, sweep + bend)
    fans = tuple(DR.FINGER_SPREAD[0] + (f - DR.FINGER_SPREAD[0]) * fan + tuck for f in DR.FINGER_SPREAD)
    return Wing(hd, fd, UP, UP, (0, 0, 1), fans)


def put_wing(p, s, nm, w):
    Rh = DR.aim(w.hd, w.hn, w.back)
    Rf = DR.aim(w.fd, w.fn, w.back)
    eh = DR.euler(Rh, REST['wing_' + nm])
    ef = DR.euler(Rh.T @ Rf, REST['wing_fore_' + nm])
    rh, rf = REST['wing_' + nm], REST['wing_fore_' + nm]
    p.r('wing_' + nm, *(a - b for a, b in zip(eh, rh)))
    p.r('wing_fore_' + nm, *(a - b for a, b in zip(ef, rf)))
    for k in range(4):
        p.r('finger%d_%s' % (k + 1, nm), x=w.fans[k] - DR.FINGER_FOLD[k])
    # 膜: 指が畳まれるほど縮める(広げきりで 1、畳みきりで 0.22)
    sp, fo = sum(DR.FINGER_SPREAD) / 4, sum(DR.FINGER_FOLD) / 4
    k = min(1.0, max(0.0, (sum(w.fans) / 4 - sp) / (fo - sp)))
    m = 1.0 - 0.78 * k
    # 本作の追加(氷晶の飛竜): 広げるほど指を伸ばし、板を奥へ広げる(畳んだ時は元の長さで、背の上へ突き出さない)。既定は 1 倍(ファフニールと同じ)
    wk, mk = WING_SPREAD_K, MEMB_SPREAD_K
    lw, lm = 1.0 + (wk - 1.0) * (1 - k), 1.0 + (mk - 1.0) * (1 - k)
    for k2 in range(4):
        if wk != 1.0: p.s('finger%d_%s' % (k2 + 1, nm), (1, lw, 1))
        p.s('memb%d_%s' % (k2 + 1, nm), (1, 1, m * lm))
    p.s('memb_fore_' + nm, (1, 1, (0.35 + 0.65 * (1 - k)) * lm)).s('memb_hum_' + nm, (1, 1, (0.4 + 0.6 * (1 - k)) * lm))
    return p


def wings(p, fn):
    """fn(s) → Wing を左右に置く。"""
    for s, nm in SIDES:
        put_wing(p, s, nm, fn(s))
    return p


# ------------------------------------------------------------------ 首・尾・脚
def neck(p, a, b=None, c=None, d=None, head=0.0, yaw=0.0, roll=0.0):
    vals = (a, a * 0.6 if b is None else b, a * 0.4 if c is None else c, a * 0.25 if d is None else d)
    for i, n in enumerate(NECKS):
        p.r(n, x=vals[i], y=yaw / 4, z=roll / 4)
    p.r('head', x=head)
    return p


def tail(p, t, L, swing=6.0, wave=3.0, lift=0.0, curl=0.0, k=1.0):
    """尾の節ごとに位相をずらした揺れ(根元から先へ波が伝わる)。lift: 尾全体の持ち上げ(度、正が上)、curl: 尾全体の横への巻き(度)。"""
    n_ = len(TAILS)
    for i, n in enumerate(TAILS):
        ph = -i * 0.11
        p.r(n, x=lift / n_ + wave * k * S(t, L, 1, ph), y=curl / n_ + swing * k * S(t, L, 1, ph - 0.05))
    return p


HIND = (('hl', 1), ('hr', -1))


def hind(p, nm, thigh=0.0, shin=0.0, hock=0.0, paw=0.0):
    p.r('leg_' + nm, x=thigh).r('shin_' + nm, x=shin).r('hock_' + nm, x=hock).r('paw_' + nm, x=paw)
    return p


def trail_legs(p, k=1.0, sway=0.0):
    """飛ぶ時: 後脚を後ろへ流す(爪先も後ろへ)。"""
    for nm, s in HIND:
        hind(p, nm, 62 * k + sway * s, -40 * k, 30 * k, 50 * k)
    return p


def dangle_legs(p, k=1.0, sway=0.0):
    """滞空: 後脚を下へ垂らし、少し前へ。"""
    for nm, s in HIND:
        hind(p, nm, 26 * k + sway * s, -20 * k, 10 * k, 30 * k)
    return p


def crouch(p, k):
    """身を沈める(腿を前、脛を後ろ。地面に足を着けたまま)。"""
    p.p('body', y=-3.0 * k)
    for nm, _ in HIND:
        hind(p, nm, -16 * k, 28 * k, -16 * k, 4 * k)
    return p


# ------------------------------------------------------------------ 羽ばたき
def flap(s, u, big=1.0, hover=False):
    """羽ばたき一周の翼(u: 0〜1)。0=振り上げきり → 0.42=打ち下ろしきり → 戻り(前腕を畳み指を狭めて上げる)。"""
    top, bot = (62, -34) if not hover else (66, -42)
    top, bot = top * big, bot * big
    e = kp(u, [(0, top), (0.42, bot), (0.5, bot + 4), (1.0, top)])
    e2 = kp((u - 0.07) % 1.0, [(0, top + 8), (0.42, bot - 6), (0.5, bot), (1.0, top + 8)])   # 翼の先は遅れて撓る
    sweep = kp(u, [(0, 8), (0.42, -8), (0.7, 12), (1.0, 8)]) if not hover else kp(u, [(0, 22), (0.42, -26), (0.75, 18), (1.0, 22)])
    bend = kp(u, [(0, 20), (0.2, 0), (0.42, 0), (0.7, 58), (1.0, 20)])
    fan = kp(u, [(0, 0.75), (0.2, 1.0), (0.45, 1.0), (0.75, 0.55), (1.0, 0.75)])
    return spread(s, e, sweep, e2, bend, fan)


def lift_of(u):
    """打ち下ろしで体が浮く(位置 y)。"""
    return kp(u, [(0, -0.6), (0.42, 1.4), (0.6, 0.8), (1.0, -0.6)])


A = {}


def idle(t):
    L = 4.0
    p = Pose()
    br = S(t, L)
    p.r('body', x=0.8 * br).p('body', y=0.35 * br)
    neck(p, 2.0 * S(t, L, 1, 0.15), head=-1.5 * S(t, L, 1, 0.3), yaw=4 * S(t, L, 0.5))
    p.r('jaw', x=1.5 + 1.5 * max(0.0, S(t, L, 2)))
    tail(p, t, L, 7, 2)
    wings(p, lambda s: folded(s, fans=tuple(f + 2.5 * S(t, L, 1, 0.1 * k) for k, f in enumerate(DR.FINGER_FOLD)), comp=(0.8 * br, 0.35 * br, 0)))
    return p


A['idle'] = sample(4.0, idle, step=0.1)


def gait(L, Aleg, stride, liftH, bob, low):
    def f(t):
        ph = 2 * PI * t / L
        p = Pose()
        for nm, s in HIND:  # 後脚(左 0、右 π)
            g = ph + (0 if s > 0 else PI)
            thigh = -Aleg * math.sin(g)
            up = max(0.0, math.cos(g))
            hind(p, nm, thigh, -Aleg * 0.5 * up, -Aleg * 0.45 * up, Aleg * 0.6 * up)

        def hand(s):  # 翼の手首(左 π/2、右 3π/2): 前後に運び、振り出す時に持ち上げる
            g = ph + (PI / 2 if s > 0 else 3 * PI / 2)
            z = -17.0 - stride * math.sin(g)
            y = 24.0 - DR.BODY_Y - DR.WRIST_H - liftH * max(0.0, math.cos(g))
            return folded(s, hand=(s * 11.5, y, z), comp=(low, bob * abs(math.sin(ph)), 0))
        wings(p, hand)
        p.r('body', x=low, z=1.5 * math.sin(ph), y=2.5 * math.sin(ph)).p('body', y=bob * abs(math.sin(ph)))
        neck(p, low * -0.6 + 2 * math.sin(2 * ph), yaw=-4 * math.sin(ph), head=-low * 0.4)
        p.r('jaw', x=2)
        return tail(p, t, L, 8, 2, 0, 0)
    return f


A['walk'] = sample(2.0, gait(2.0, 18, 5.0, 4.0, 0.5, 0))
A['run'] = sample(1.2, gait(1.2, 30, 8.0, 6.5, 1.2, 6))


def fly(t):
    L = 1.5
    u = (t / L) % 1.0
    p = Pose()
    wings(p, lambda s: flap(s, u))
    p.p('body', y=lift_of(u))
    p.r('body', x=kp(u, [(0, 2), (0.42, -2), (1.0, 2)]))
    neck(p, 18, 6, 4, 2, head=-14 + 3 * S(t, L, 1, 0.2))
    trail_legs(p, 1.0, 3 * S(t, L))
    return tail(p, t, L, 4, 3, 26, 0)


A['fly'] = sample(1.5, fly, step=0.05)


def hover(t):
    L = 0.9
    u = (t / L) % 1.0
    p = Pose()
    wings(p, lambda s: flap(s, u, 1.05, hover=True))
    p.p('body', y=lift_of(u) * 1.3)
    p.r('body', x=-26 + 3 * S(t, L, 1, 0.3))
    neck(p, 22, 12, 8, 4, head=12 + 2 * S(t, L, 1, 0.25))
    dangle_legs(p, 1.0, 4 * S(t, L))
    return tail(p, t, L, 5, 4, -30, 0)


A['hover'] = sample(0.9, hover, step=0.05)


def glide(t):
    L = 3.0
    p = Pose()
    wings(p, lambda s: spread(s, 10 + 4 * S(t, L), 6 + 3 * S(t, L, 1, 0.2), 14 + 5 * S(t, L, 1, -0.1), 4, 1.0))
    p.p('body', y=0.5 * S(t, L))
    neck(p, 18, 6, 4, 2, head=-12)
    trail_legs(p, 1.0, 2 * S(t, L, 2))
    return tail(p, t, L, 5, 2, 26, 0)


A['glide'] = sample(3.0, glide, step=0.1)


def dive(t):
    L = 0.5
    p = Pose()
    wings(p, lambda s: spread(s, 26 + 2 * S(t, L), 52, 40, 70, 0.45))
    neck(p, 26, 10, 6, 4, head=-20)
    p.r('jaw', x=34 + 6 * S(t, L, 2))
    trail_legs(p, 1.1)
    return tail(p, t, L, 2, 2, 30, 0)


A['dive'] = sample(0.5, dive)


def takeoff(t):
    p = Pose()
    k = kp(t, [(0, 0), (0.3, 1), (0.42, 1), (0.5, 0)])
    crouch(p, k)
    w = kp(t, [(0, 0), (0.3, 1), (1.2, 1)])
    u = kp(t, [(0.3, 0.0), (0.55, 0.45), (1.2, 1.0)])
    wings(p, lambda s: folded(s).mix(flap(s, u, 1.1, hover=True), w))
    air = kp(t, [(0.4, 0), (0.55, 1)])
    p.r('body', x=kp(t, [(0, 0), (0.3, 6), (0.5, -18), (1.2, -24)]))
    dangle_legs(p, air)
    neck(p, kp(t, [(0, 0), (0.3, 12), (0.5, -8), (1.2, 20)]), head=kp(t, [(0, 0), (0.5, 10), (1.2, 12)]))
    return tail(p, t, 1.2, 3, 3, kp(t, [(0, 0), (0.5, 30), (1.2, -30)]))


A['takeoff'] = sample(1.2, takeoff, loop=False)


def land(t):
    p = Pose()
    w = kp(t, [(0, 1), (0.45, 1), (0.95, 0)])
    u = kp(t, [(0, 0.0), (0.4, 0.42), (0.95, 0.5)])
    wings(p, lambda s: folded(s).mix(flap(s, u, 1.1, hover=True), w))
    imp = kp(t, [(0.38, 0), (0.46, 1), (0.95, 0)])
    crouch(p, imp)
    air = kp(t, [(0, 1), (0.42, 0)])
    dangle_legs(p, air)
    p.r('body', x=kp(t, [(0, -24), (0.42, -6), (0.5, 4), (0.95, 0)]))
    neck(p, kp(t, [(0, 20), (0.46, 16), (0.95, 0)]), head=kp(t, [(0, 12), (0.95, 0)]))
    return tail(p, t, 1.0, 3, 3, kp(t, [(0, -30), (0.46, -20), (1.0, 0)]))


A['land'] = sample(1.0, land, loop=False)


# ------------------------------------------------------------------ 地上の技
def bite(t):
    """噛みつき(1.75秒): 0〜0.72 首を引いて持ち上げ顎を開く → 0.9 前下へ食らいつく → 首を振る → 戻る。"""
    p = Pose()
    n0 = kp(t, [(0, 0), (0.72, -22), (0.9, 30), (1.15, 26), (1.75, 0)])
    neck(p, n0, kp(t, [(0, 0), (0.72, -12), (0.9, 14), (1.15, 12), (1.75, 0)]), kp(t, [(0, 0), (0.72, -8), (0.9, 8), (1.75, 0)]),
         kp(t, [(0, 0), (0.72, -4), (0.9, 6), (1.75, 0)]), head=kp(t, [(0, 0), (0.72, 18), (0.9, -14), (1.15, -10), (1.75, 0)]),
         roll=kp(t, [(0.92, 0), (1.0, 14), (1.08, -12), (1.16, 8), (1.3, 0)]))
    p.r('jaw', x=kp(t, [(0, 2), (0.35, 6), (0.75, 48), (0.86, 48), (0.92, 0), (1.3, 0), (1.75, 2)]))
    p.r('body', x=kp(t, [(0, 0), (0.72, -5), (0.9, 7), (1.2, 5), (1.75, 0)])).p('body', z=kp(t, [(0, 0), (0.72, 1.5), (0.9, -2.5), (1.75, 0)]))
    bx, bz = kp(t, [(0, 0), (0.72, -5), (0.9, 7), (1.2, 5), (1.75, 0)]), kp(t, [(0, 0), (0.72, 1.5), (0.9, -2.5), (1.75, 0)])
    wings(p, lambda s: folded(s, hand=(s * 11.5, 24.0 - DR.BODY_Y - DR.WRIST_H - 3 * kp(t, [(0.6, 0), (0.75, 1), (0.88, 0)]), -17.0 - 3 * kp(t, [(0.6, 0), (0.88, 1), (1.75, 0)])),
                                  comp=(bx, 0, bz)))
    return tail(p, t, 1.75, 4, 3, kp(t, [(0, 0), (0.72, 20), (0.9, -14), (1.75, 0)]))


A['bite'] = sample(1.75, bite, loop=False)


def tail_whip(t):
    """尾の薙ぎ払い(2.0秒): 0〜0.8 尾を左へ溜め、体を右へひねって肩越しに見る → 0.8〜1.05 尾が右へ振り抜ける → 戻る。"""
    p = Pose()
    sw = kp(t, [(0, 0), (0.8, 1), (1.05, -1), (1.35, -0.9), (2.0, 0)])
    for i, n in enumerate(TAILS):
        d = 0.03 * i
        p.r(n, y=kp(t, [(0, 0), (0.8 + d, 14), (1.05 + d, -18), (1.35 + d, -15), (2.0, 0)]), x=kp(t, [(0, 0), (0.8, 4), (1.0, 8), (2.0, 0)]))
    p.r('body', y=-16 * sw, z=-3 * sw).r('body_lower', y=-10 * sw)
    neck(p, kp(t, [(0, 0), (0.8, -8), (1.1, 4), (2.0, 0)]), yaw=-36 * sw, head=kp(t, [(0, 0), (0.8, 8), (2.0, 0)]))
    p.r('jaw', x=kp(t, [(0, 2), (0.8, 20), (1.1, 30), (1.5, 6), (2.0, 2)]))
    wings(p, lambda s: folded(s, hand=(s * 11.5 + 3 * sw, 24.0 - DR.BODY_Y - DR.WRIST_H, -17.0 + s * 3 * sw)))
    return p


A['tail_whip'] = sample(2.0, tail_whip, loop=False)


def wing_blast(t):
    """翼の暴風(2.5秒): 後脚で立ち上がり、翼を前へ3度打ち下ろす(0.75・1.25・1.75)。"""
    p = Pose()
    up = kp(t, [(0, 0), (0.45, 1), (2.0, 1), (2.5, 0)])
    p.r('body', x=-28 * up).p('body', y=2.0 * up)
    for nm, _ in HIND:
        hind(p, nm, -14 * up, 24 * up, -8 * up, 0)
    beat = 0.0
    for h in (0.75, 1.25, 1.75):
        beat = max(beat, kp(t, [(h - 0.25, 0), (h, 1), (h + 0.22, 0)]) if h - 0.25 <= t <= h + 0.22 else 0.0)
    elev = 70 - 90 * beat
    w = kp(t, [(0, 0), (0.4, 1), (2.05, 1), (2.5, 0)])
    wings(p, lambda s: folded(s).mix(spread(s, elev, -24, elev + 10 * (1 - beat), 10 * (1 - beat), 1.0), w))
    neck(p, 10 * up, head=-6 * up, yaw=0)
    p.r('jaw', x=kp(t, [(0, 2), (0.6, 30), (2.0, 30), (2.5, 2)]))
    return tail(p, t, 2.5, 3, 3, 80 * up)


A['wing_blast'] = sample(2.5, wing_blast, loop=False)


def breath_charge(t):
    """息の溜め(1.0秒、最後の姿で止まる): 首を引いて持ち上げ、頭を下げて顎を開き始める。"""
    p = Pose()
    k = kp(t, [(0, 0), (0.85, 1)])
    neck(p, -22 * k, -14 * k, -10 * k, 6 * k, head=26 * k, yaw=0)
    p.r('jaw', x=4 + 22 * k + 2 * S(t, 0.12) * k)
    return p


A['breath_charge'] = sample(1.0, breath_charge, loop=False, hold=True)


def breath(t):
    """息を吐き続ける(0.6秒の繰り返し): 首を前へ伸ばして顎を大きく開き、首が細かく震える。"""
    L = 0.6
    p = Pose()
    neck(p, 14, 6, 4, 2, head=-16, yaw=0, roll=2.4 * S(t, L, 6))
    for i, n in enumerate(NECKS):
        p.r(n, y=0.8 * S(t, L, 4, i * 0.2))
    p.r('jaw', x=42 + 4 * S(t, L, 8))
    return p


A['breath'] = sample(0.6, breath, step=0.025)


def bomb(t):
    """毒の塊を吐く(1.6秒): 0〜0.9 首を引き、1.05 突き出して吐く。首から上だけ(飛びながらでも使う)。"""
    p = Pose()
    neck(p, kp(t, [(0, 0), (0.9, -26), (1.05, 16), (1.25, 12), (1.6, 0)]), kp(t, [(0, 0), (0.9, -14), (1.05, 8), (1.6, 0)]),
         kp(t, [(0, 0), (0.9, -10), (1.05, 6), (1.6, 0)]), kp(t, [(0, 0), (0.9, 4), (1.05, 2), (1.6, 0)]),
         head=kp(t, [(0, 0), (0.9, 22), (1.05, -12), (1.6, 0)]))
    p.r('jaw', x=kp(t, [(0, 2), (0.5, 12), (0.9, 30), (1.05, 52), (1.3, 20), (1.6, 2)]))
    return p


A['bomb'] = sample(1.6, bomb, loop=False)


def roar(t):
    """恐怖の咆哮(2.6秒): 胸を起こし首を高く上げ、0.8 から顎を開いて頭を振る(兜が光る)。翼を半ば広げる。"""
    p = Pose()
    up = kp(t, [(0, 0), (0.6, 1), (2.2, 1), (2.6, 0)])
    p.r('body', x=-14 * up)
    for nm, _ in HIND:
        hind(p, nm, -6 * up, 10 * up, -4 * up, 0)
    shake = kp(t, [(0.75, 0), (0.9, 1), (2.0, 1), (2.3, 0)])
    neck(p, -26 * up, -14 * up, -8 * up, -2 * up, head=-6 * up, yaw=10 * shake * S(t, 0.7), roll=8 * shake * S(t, 0.35))
    p.r('jaw', x=kp(t, [(0, 2), (0.6, 10), (0.85, 56), (2.0, 54), (2.4, 2)]) + 3 * shake * S(t, 0.1))
    w = 0.5 * up
    wings(p, lambda s: folded(s).mix(spread(s, 40, 14, 52, 40, 0.8), w))
    return tail(p, t, 2.6, 6, 3, 14 * up)


A['roar'] = sample(2.6, roar, loop=False)


def drink(t):
    """泉の水を飲む(2.0秒の繰り返し): 頭を水面まで下げ、顎を小刻みに動かす。"""
    L = 2.0
    p = Pose()
    p.r('body', x=8)
    neck(p, 30, 14, 10, 6, head=24 + 3 * S(t, L, 2))
    p.r('jaw', x=6 + 8 * max(0.0, S(t, L, 4)))
    wings(p, lambda s: folded(s, hand=(s * 11.5, 24.0 - DR.BODY_Y - DR.WRIST_H, -20.0), comp=(8, 0, 0)))
    return tail(p, t, L, 5, 2)


A['drink'] = sample(2.0, drink, step=0.1)


def flip(t):
    """腹を突かれて横倒しに転がる(5.0秒): 0.5 で倒れ、脚と翼をばたつかせ、4.2〜5.0 で起き上がる。"""
    p = Pose()
    k = kp(t, [(0, 0), (0.45, 1), (0.55, 0.95), (4.2, 0.95), (5.0, 0)])
    p.r('root', z=96 * k).p('root', x=-21 * k, y=17 * k + 2 * kp(t, [(0.4, 0), (0.48, 1), (0.6, 0)]))
    kick = kp(t, [(0.5, 0), (0.7, 1), (4.0, 1), (4.3, 0)])
    for nm, s in HIND:
        hind(p, nm, 30 * kick * S(t, 0.45, 1, 0.25 if s > 0 else 0), -20 * kick, 10 * kick * S(t, 0.45), 20 * kick)
    wings(p, lambda s: folded(s).mix(spread(s, 50 + 20 * S(t, 0.6, 1, 0.3 if s > 0 else 0), 30, 60, 50, 0.6), 0.4 * kick))
    neck(p, -10 * kick, yaw=30 * kick * S(t, 1.1), head=10 * kick)
    p.r('jaw', x=10 + 40 * kick * max(0.0, S(t, 0.8)))
    return tail(p, t, 0.9, 20 * kick, 6 * kick)


A['flip'] = sample(5.0, flip, loop=False)


def death(t):
    p = Pose()
    k = kp(t, [(0, 0), (1.4, 1)])
    p.r('root', z=70 * kp(t, [(0.8, 0), (1.6, 1)])).p('root', x=-14 * kp(t, [(0.8, 0), (1.6, 1)]), y=6 * kp(t, [(0.8, 0), (1.6, 1)]) - 2 * k)
    for nm, _ in HIND:
        hind(p, nm, -10 * k, 30 * k, -10 * k, 10 * k)
    wings(p, lambda s: folded(s).mix(spread(s, 20 if s > 0 else -10, 30, 10 if s > 0 else -20, 30, 0.7), 0.6 * k))
    neck(p, kp(t, [(0, 0), (0.6, -30), (1.6, 40), (3.0, 44)]), 20 * k, 10 * k, 6 * k, head=kp(t, [(0, 0), (0.6, -10), (1.6, 20)]), roll=-20 * k)
    p.r('jaw', x=kp(t, [(0, 2), (0.6, 50), (1.6, 30), (3.0, 26)]))
    return tail(p, t, 3.0, 0, 0, -20 * k, 120 * k)


A['death'] = sample(3.0, death, loop=False, hold=True)


def spawn(t):
    """宝の山の上で目覚める(3.5秒): 首を巻いて伏せた姿から頭を上げ、翼を広げて吠え、畳む。"""
    p = Pose()
    sleep = kp(t, [(0, 1), (0.6, 1), (1.6, 0)])
    p.p('body', y=-5 * sleep)
    for nm, _ in HIND:
        hind(p, nm, -20 * sleep, 40 * sleep, -20 * sleep, 0)
    neck(p, 30 * sleep - 18 * kp(t, [(1.6, 0), (2.0, 1), (3.0, 1), (3.5, 0)]), yaw=60 * sleep, head=20 * sleep)
    w = kp(t, [(1.6, 0), (2.1, 1), (3.0, 1), (3.5, 0)])
    wings(p, lambda s: folded(s).mix(spread(s, 48, 10, 60, 20, 1.0), w))
    p.r('jaw', x=kp(t, [(0, 0), (1.9, 6), (2.15, 54), (2.9, 50), (3.3, 2)]))
    return tail(p, t, 3.5, 4, 2, 0, 200 * sleep)


A['spawn'] = sample(3.5, spawn, loop=False)
A['hurt'] = sample(0.4, lambda t: Pose().r('hurt', x=kp(t, [(0, 0), (0.08, -4), (0.4, 0)]), z=kp(t, [(0, 0), (0.08, 2), (0.4, 0)])), loop=False)

# ------------------------------------------------------------------ 追加の技(連携・第二・第三形態)
def bite2(t):
    """二度目の噛みつき(1.3秒): 首を横へ振って溜め、0.7 で低く食らいつく(遅らせで早く避けた人に当てる)。"""
    p = Pose()
    neck(p, kp(t, [(0, 10), (0.5, -14), (0.7, 30), (0.95, 24), (1.3, 0)]), kp(t, [(0, 6), (0.5, -8), (0.7, 14), (1.3, 0)]),
         kp(t, [(0, 4), (0.5, -6), (0.7, 8), (1.3, 0)]), kp(t, [(0, 2), (0.5, -2), (0.7, 6), (1.3, 0)]),
         head=kp(t, [(0, -6), (0.5, 16), (0.7, -14), (1.3, 0)]), yaw=kp(t, [(0, 0), (0.45, -26), (0.7, 14), (1.0, 6), (1.3, 0)]))
    p.r('jaw', x=kp(t, [(0, 4), (0.3, 20), (0.6, 50), (0.72, 0), (1.0, 0), (1.3, 2)]))
    bx = kp(t, [(0, 4), (0.5, -4), (0.7, 7), (1.3, 0)])
    p.r('body', x=bx, y=kp(t, [(0, 0), (0.45, -6), (0.7, 4), (1.3, 0)]))
    wings(p, lambda s: folded(s, comp=(bx, 0, 0)))
    return tail(p, t, 1.3, 6, 3, kp(t, [(0, 0), (0.7, -10), (1.3, 0)]))


A['bite2'] = sample(1.3, bite2, loop=False)


def turn_whip(t):
    """振り向き尾(1.6秒): 体ごと半回転しながら尾を大きく振り回す(体の向きはサーバーが回す)。0.85 で振り抜く。"""
    p = Pose()
    sw = kp(t, [(0, 0), (0.5, 1), (0.85, -1), (1.1, -0.8), (1.6, 0)])
    for i, n in enumerate(TAILS):
        d = 0.025 * i
        p.r(n, y=kp(t, [(0, 0), (0.5 + d, 20), (0.85 + d, -24), (1.1 + d, -18), (1.6, 0)]), x=kp(t, [(0, 0), (0.5, 6), (0.85, 10), (1.6, 0)]))
    p.r('body', y=-20 * sw, z=-4 * sw).r('body_lower', y=-14 * sw)
    neck(p, kp(t, [(0, 0), (0.5, -10), (0.9, 6), (1.6, 0)]), yaw=-30 * sw, head=kp(t, [(0, 0), (0.5, 10), (1.6, 0)]))
    p.r('jaw', x=kp(t, [(0, 2), (0.5, 30), (0.9, 40), (1.3, 6), (1.6, 2)]))
    wings(p, lambda s: folded(s, hand=(s * 11.5 + 4 * sw, 24.0 - DR.BODY_Y - DR.WRIST_H, -17.0 + s * 4 * sw)))
    return p


A['turn_whip'] = sample(1.6, turn_whip, loop=False)


def gold_rain(t):
    """黄金の雨(2.0秒): 後脚で立ち上がって翼を広げ、1.1 で前脚(翼の手首)を宝の山へ叩きつけて金塊を撒く。"""
    p = Pose()
    up = kp(t, [(0, 0), (0.75, 1), (0.95, 1), (1.1, -0.25), (1.5, -0.2), (2.0, 0)])
    p.r('body', x=-26 * max(0.0, up) + 10 * max(0.0, -up)).p('body', y=2.0 * max(0.0, up))
    for nm, _ in HIND:
        hind(p, nm, -14 * max(0.0, up), 26 * max(0.0, up), -8 * max(0.0, up), 0)
    w = kp(t, [(0, 0), (0.6, 1), (0.95, 1), (1.1, 0), (2.0, 0)])
    wings(p, lambda s: folded(s, hand=(s * 13, 24.0 - DR.BODY_Y - DR.WRIST_H, -22.0), comp=(10 * max(0.0, -up), 0, 0))
          .mix(spread(s, 64, -10, 76, 20, 1.0), w))
    neck(p, kp(t, [(0, 0), (0.8, -16), (1.1, 22), (1.5, 14), (2.0, 0)]), head=kp(t, [(0, 0), (0.8, -8), (1.1, 12), (2.0, 0)]))
    p.r('jaw', x=kp(t, [(0, 2), (0.8, 40), (1.1, 50), (1.6, 10), (2.0, 2)]))
    return tail(p, t, 2.0, 4, 3, 60 * max(0.0, up))


A['gold_rain'] = sample(2.0, gold_rain, loop=False)


def stomp(t):
    """踏み潰し(1.3秒): 腹の下に入り込んだ者を、左の後脚を高く上げて 0.75 で踏みつける。"""
    p = Pose()
    lift = kp(t, [(0, 0), (0.55, 1), (0.68, 1), (0.75, 0), (1.3, 0)])
    hind(p, 'hl', -48 * lift, 70 * lift, -30 * lift, 20 * lift)
    hind(p, 'hr', 6 * lift, 8 * lift, 0, 0)
    p.r('body', z=-6 * lift + 3 * kp(t, [(0.72, 0), (0.78, 1), (1.0, 0)]), x=kp(t, [(0, 0), (0.55, -6), (0.78, 4), (1.3, 0)]))
    p.p('body', y=kp(t, [(0, 0), (0.55, 1.0), (0.78, -1.5), (1.3, 0)]))
    neck(p, kp(t, [(0, 0), (0.55, 18), (0.8, 26), (1.3, 0)]), head=kp(t, [(0, 0), (0.55, 20), (1.3, 0)]))
    p.r('jaw', x=kp(t, [(0, 2), (0.6, 30), (0.85, 40), (1.3, 2)]))
    wings(p, lambda s: folded(s))
    return tail(p, t, 1.3, 4, 3)


A['stomp'] = sample(1.3, stomp, loop=False)


def cling(t):
    """天井張り付き(1.2秒の繰り返し): 翼の爪で天井の岩を掴み、脚を上げて真下を睨む。"""
    L = 1.2
    p = Pose()
    wings(p, lambda s: spread(s, 78 + 2 * S(t, L), 4, 84, 26, 0.9))
    for nm, sg in HIND:
        hind(p, nm, -64 + 4 * S(t, L, 1, 0.2 if sg > 0 else 0.7), 50, -20, -10)
    p.r('body', x=-6 + 1.5 * S(t, L))
    neck(p, 30, 16, 10, 6, head=28 + 4 * S(t, L, 1, 0.3), yaw=8 * S(t, L, 0.5))
    p.r('jaw', x=10 + 6 * max(0.0, S(t, L, 2)))
    return tail(p, t, L, 6, 4, -50)


A['cling'] = sample(1.2, cling, step=0.05)

