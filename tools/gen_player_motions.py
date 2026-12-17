"""プレイヤーの動き(Epic Fight の人型)と、当たりの時刻の表を同時に書く。動きは Epic Fight の動きを土台に緩急を足した物(tools/ef_remix.py)。動きと判定の時刻をずらさないための唯一の正。

python3 tools/gen_player_motions.py
出力:
  src/main/resources/assets/mmmo/animmodels/animations/<名前>.json   EF の動き
  src/main/resources/assets/mmmo/animmodels/motions.json              当たりの時刻の表(combat/motion/MotionTiming が読む)
  tools/preview/motion_<名前>.png                                     コマ並べ(形と向きの確認用)

動きの方針(KNOWHOW §10.4): 溜めはゆっくり → 振りは 2〜3 コマ → 振り切って一瞬止める(見得)→ ゆっくり戻す。
時刻は 0.05 秒(1 tick)の倍数にする。サーバーの当たり判定は tick ごとなので、ずれが出ない。

表の時刻(秒)の意味(EF の AttackAnimation.Phase と同じ):
  antic     ここから向きを変えられない
  pre_delay 当たりの始まり
  contact   当たりの終わり
  recovery  ここから動ける(次の入力を受け付ける)
  total     動きの長さ
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from ef_rig import ROOT, Rig, preview, rots, weapon_tip, write_anim

ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo/animmodels')
PREVIEW = os.path.join(ROOT, 'tools/preview')

rig = Rig()


def P(spin=None, tool=None, root=None):
    """1 コマの姿勢。spin: 骨 → 回転、tool: 武器の向き(休めの向き = 前 からの回転)、root: 体の移動 (右, 前, 上)。"""
    return rig.pose(spin or {}, {'Tool_R': tool} if tool is not None else None, {'Root': root} if root else None)[0]


MOTIONS = {}

# ================================================================== Epic Fight の動きを土台にした本作の動き(依頼者の決定 2026-11-11)
# Epic Fight の開発チームの許諾のもとで、Epic Fight の動きを読み、緩急(溜め・鋭い振り・見得・戻り)と腰の沈みを足して書き直す(tools/ef_remix.py)。
# marks は Epic Fight 側の当たりの時刻(gameasset/Animations の定義を jar で確認した値)。新しい時刻は remix が同じ写しで出す。
import ef_remix as R


def ef(name, base, kind, grade, marks, transition=0.1, **opts):
    frames, order, mk = R.remix(R.load('biped/' + base), marks, **opts)
    m = dict(kind=kind, grade=grade, transition=transition, frames=frames, order=order, base=base)
    if kind in ('attack', 'shot', 'skill'):
        m.update(antic=mk['antic'], pre_delay=mk['pre_delay'], contact=mk['contact'], recovery=mk['recovery'])
    MOTIONS[name] = m
    return m


def ef_lock(name, base, kind, marks, lock=None, transition=0.05, **opts):
    """ドッジ(kind dodge)とガードの受け・パリィ(kind guard)。lock: 動けない時間の終わり(秒。None = 最後まで)。表の recovery に書く。"""
    m = ef(name, base, kind, 'light', marks, transition=transition, **opts)
    m['lock'] = lock if lock is not None else m['frames'][-1][0]


def ef_guard_hold(name, base, total=2.0, sink=0.05, breath=0.008, transition=0.15):
    """ガードの構え(kind loop、繰り返す)。元の構えの姿から腰を sink だけ落とし、total 秒で一巡する息(上下に breath)を足す。"""
    src = R.load('biped/' + base)
    frames = []
    n = int(round(total / R.STEP))
    for i in range(n + 1):
        tau = round(i * R.STEP, 4)
        local = {j: R.sample(src, j, 0.0) for j in src['order']}
        m = local['Root'].copy()
        m[:3, 3] = m[:3, 3] + R._down(src) * (sink + breath * (1 - math.cos(2 * math.pi * tau / total)) / 2)
        local['Root'] = m
        frames.append((tau, local))
    MOTIONS[name] = dict(kind='loop', grade='light', transition=transition, frames=frames, order=list(src['order']), base=base)


def ef_hold(name, base, upto, total, grade, transition=0.15, tremble=0.006):
    """溜めの構え(kind action): 元の動きの 0〜upto 秒を 0.3 秒で構え、total 秒まで止めて小刻みに震える(力を溜めている)。"""
    src = R.load('biped/' + base)
    frames = []
    n = int(round(total / R.STEP))
    for i in range(n + 1):
        tau = round(i * R.STEP, 4)
        t = upto * min(1.0, tau / 0.3)
        local = {j: R.sample(src, j, t) for j in src['order']}
        if tau > 0.3:
            m = local['Root'].copy()
            m[:3, 3] = m[:3, 3] + R._down(src) * (0.02 + tremble * math.sin(tau * 90.0))
            local['Root'] = m
        frames.append((tau, local))
    MOTIONS[name] = dict(kind='action', grade=grade, transition=transition, frames=frames, order=list(src['order']), base=base)


# 通常攻撃・強攻撃(剣と杖)は Epic Fight の動きをそのまま使う(依頼者の決定 2026-11-12。下の EF_MOTIONS)。手作りで残すのは剣の溜めの構えと杖の瞑想。下の姿勢の定義は、それらが使う。
# ------------------------------------------------------------------ 剣のコンボ1段目: 右から左への横薙ぎ(P0 のモーション導入検証)
# 構え: 剣を右前に軽く上げ、少し腰を落とす
ready = P({
    'Torso': rots(('z', -8)), 'Chest': rots(('z', -6)),
    'Arm_R': rots(('x', 30), ('y', -12)), 'Hand_R': rots(('x', 45)),
    'Arm_L': rots(('x', 12), ('y', 10)), 'Hand_L': rots(('x', 25)),
    'Thigh_L': rots(('x', 12)), 'Leg_L': rots(('x', -14)), 'Thigh_R': rots(('x', -8)), 'Leg_R': rots(('x', -6)),
}, tool=rots(('x', 35)), root=(0, 0, -0.03))
# 溜め: 体を右へひねり、剣を右の後ろへ引く。左手は前へ出して的を指す
windup = P({
    'Torso': rots(('z', -22)), 'Chest': rots(('z', -34), ('x', 4)), 'Head': rots(('z', 30)),
    'Arm_R': rots(('y', -72), ('z', -52)), 'Hand_R': rots(('z', -48)),
    'Arm_L': rots(('x', 62), ('y', 14)), 'Hand_L': rots(('x', 18)),
    'Thigh_L': rots(('x', 18)), 'Leg_L': rots(('x', -22)), 'Thigh_R': rots(('x', -14)), 'Leg_R': rots(('x', -12)),
}, tool=rots(('z', -128), ('y', -8)), root=(0, -0.04, -0.07))
# 振りの途中: 剣が体の正面を通る(ここを置かないと、剣が体の中を通って補われる)
mid = P({
    'Torso': rots(('z', 2)), 'Chest': rots(('z', 6), ('x', -6)), 'Head': rots(('z', -4)),
    'Arm_R': rots(('x', 84), ('z', -14)), 'Hand_R': rots(('z', 6)),
    'Arm_L': rots(('x', 10), ('y', 26)), 'Hand_L': rots(('x', 30)),
    'Thigh_L': rots(('x', 30)), 'Leg_L': rots(('x', -30)), 'Thigh_R': rots(('x', -22)), 'Leg_R': rots(('x', -8)),
}, tool=rots(('z', -18)), root=(0, 0.10, -0.10))
# 振り切り: 体を左へひねり切り、剣は左前へ。左手は後ろへ引いて釣り合いを取る
follow = P({
    'Torso': rots(('z', 20)), 'Chest': rots(('z', 38), ('x', -8)), 'Head': rots(('z', -26)),
    'Arm_R': rots(('x', 78), ('z', 44)), 'Hand_R': rots(('z', 26)),
    'Arm_L': rots(('x', -34), ('y', 30)), 'Hand_L': rots(('x', 20)),
    'Thigh_L': rots(('x', 34)), 'Leg_L': rots(('x', -36)), 'Thigh_R': rots(('x', -26)), 'Leg_R': rots(('x', -6)),
}, tool=rots(('z', 96), ('y', 6)), root=(0, 0.18, -0.12))
# 見得: 振り切りからわずかに行き過ぎて止まる
hold = P({
    'Torso': rots(('z', 22)), 'Chest': rots(('z', 42), ('x', -9)), 'Head': rots(('z', -28)),
    'Arm_R': rots(('x', 74), ('z', 50)), 'Hand_R': rots(('z', 30)),
    'Arm_L': rots(('x', -38), ('y', 32)), 'Hand_L': rots(('x', 20)),
    'Thigh_L': rots(('x', 34)), 'Leg_L': rots(('x', -37)), 'Thigh_R': rots(('x', -26)), 'Leg_R': rots(('x', -6)),
}, tool=rots(('z', 104), ('y', 8)), root=(0, 0.18, -0.125))

# biped/combat/sword_combo1 は Epic Fight の動きをそのまま使う(下の EF_MOTIONS)

# ------------------------------------------------------------------ 剣のコンボ2段目: 左から右への返し薙ぎ(P1)
LUNGE = {'Thigh_L': rots(('x', 30)), 'Leg_L': rots(('x', -32)), 'Thigh_R': rots(('x', -22)), 'Leg_R': rots(('x', -8))}
CROUCH = {'Thigh_L': rots(('x', 18)), 'Leg_L': rots(('x', -22)), 'Thigh_R': rots(('x', -14)), 'Leg_R': rots(('x', -12))}


def J(*dicts):
    out = {}
    for d in dicts:
        out.update(d)
    return out


c2_windup = P(J(CROUCH, {
    'Torso': rots(('z', 20)), 'Chest': rots(('z', 36), ('x', -4)), 'Head': rots(('z', -30)),
    'Arm_R': rots(('x', 70), ('z', 56)), 'Hand_R': rots(('z', 40)),
    'Arm_L': rots(('x', -20), ('y', 24)), 'Hand_L': rots(('x', 20)),
}), tool=rots(('z', 132), ('y', 6)), root=(0, 0.02, -0.07))
c2_mid = P(J(LUNGE, {
    'Torso': rots(('z', -2)), 'Chest': rots(('z', -6), ('x', -6)), 'Head': rots(('z', 4)),
    'Arm_R': rots(('x', 88), ('z', 10)), 'Hand_R': rots(('z', -6)),
    'Arm_L': rots(('x', 8), ('y', 24)), 'Hand_L': rots(('x', 30)),
}), tool=rots(('z', 14), ('x', 6)), root=(0, 0.10, -0.10))
c2_follow = P(J(LUNGE, {
    'Torso': rots(('z', -22)), 'Chest': rots(('z', -40), ('x', -6)), 'Head': rots(('z', 28)),
    'Arm_R': rots(('x', 62), ('y', -58), ('z', -30)), 'Hand_R': rots(('z', -24)),
    'Arm_L': rots(('x', 40), ('y', 30)), 'Hand_L': rots(('x', 40)),
}), tool=rots(('z', -100), ('x', 10)), root=(0, 0.16, -0.11))
c2_hold = P(J(LUNGE, {
    'Torso': rots(('z', -24)), 'Chest': rots(('z', -44), ('x', -7)), 'Head': rots(('z', 30)),
    'Arm_R': rots(('x', 58), ('y', -64), ('z', -34)), 'Hand_R': rots(('z', -28)),
    'Arm_L': rots(('x', 44), ('y', 32)), 'Hand_L': rots(('x', 40)),
}), tool=rots(('z', -108), ('x', 12)), root=(0, 0.16, -0.115))

# biped/combat/sword_combo2 は Epic Fight の動きをそのまま使う(下の EF_MOTIONS)

# ------------------------------------------------------------------ 剣のコンボ3段目: 踏み込んで真上からの斬り下ろし(締め)
c3_raise = P(J(CROUCH, {
    'Torso': rots(('x', 6)), 'Chest': rots(('x', 14)), 'Head': rots(('x', -8)),
    'Arm_R': rots(('x', 158), ('y', -8)), 'Hand_R': rots(('x', 30)),
    'Arm_L': rots(('x', 150), ('y', 14)), 'Hand_L': rots(('x', 40)),
}), tool=rots(('x', 128)), root=(0, -0.05, -0.04))
c3_mid = P(J(LUNGE, {
    'Torso': rots(('x', -4)), 'Chest': rots(('x', -8)),
    'Arm_R': rots(('x', 104), ('y', -4)), 'Hand_R': rots(('x', 10)),
    'Arm_L': rots(('x', 96), ('y', 16)), 'Hand_L': rots(('x', 20)),
}), tool=rots(('x', 40)), root=(0, 0.16, -0.10))
c3_down = P({
    'Torso': rots(('x', -12)), 'Chest': rots(('x', -22)), 'Head': rots(('x', 16)),
    'Arm_R': rots(('x', 44), ('y', -4)), 'Hand_R': rots(('x', 6)),
    'Arm_L': rots(('x', 40), ('y', 16)), 'Hand_L': rots(('x', 14)),
    'Thigh_L': rots(('x', 46)), 'Leg_L': rots(('x', -52)), 'Thigh_R': rots(('x', -30)), 'Leg_R': rots(('x', -14)),
}, tool=rots(('x', -30)), root=(0, 0.32, -0.20))
c3_hold = P({
    'Torso': rots(('x', -13)), 'Chest': rots(('x', -24)), 'Head': rots(('x', 18)),
    'Arm_R': rots(('x', 40), ('y', -4)), 'Hand_R': rots(('x', 4)),
    'Arm_L': rots(('x', 36), ('y', 16)), 'Hand_L': rots(('x', 12)),
    'Thigh_L': rots(('x', 47)), 'Leg_L': rots(('x', -54)), 'Thigh_R': rots(('x', -31)), 'Leg_R': rots(('x', -14)),
}, tool=rots(('x', -36)), root=(0, 0.32, -0.21))

# biped/combat/sword_combo3 は Epic Fight の動きをそのまま使う(下の EF_MOTIONS)

# ------------------------------------------------------------------ 剣のダッシュ攻撃: 走り込みからの突き
d_pull = P(J(CROUCH, {
    'Torso': rots(('z', -14)), 'Chest': rots(('z', -30), ('x', -8)), 'Head': rots(('z', 26)),
    'Arm_R': rots(('x', -34), ('y', -18)), 'Hand_R': rots(('x', 96)),
    'Arm_L': rots(('x', 70), ('y', 10)), 'Hand_L': rots(('x', 14)),
}), tool=rots(('x', 4)), root=(0, 0.0, -0.08))
d_thrust = P({
    'Torso': rots(('z', 12), ('x', -8)), 'Chest': rots(('z', 26), ('x', -16)), 'Head': rots(('z', -20), ('x', 10)),
    'Arm_R': rots(('x', 86), ('z', 8)), 'Hand_R': rots(('x', 2)),
    'Arm_L': rots(('x', -40), ('y', 20)), 'Hand_L': rots(('x', 20)),
    'Thigh_L': rots(('x', 48)), 'Leg_L': rots(('x', -50)), 'Thigh_R': rots(('x', -34)), 'Leg_R': rots(('x', -10)),
}, tool=rots(('x', -2)), root=(0, 0.62, -0.18))
d_hold = P({
    'Torso': rots(('z', 13), ('x', -9)), 'Chest': rots(('z', 28), ('x', -17)), 'Head': rots(('z', -21), ('x', 10)),
    'Arm_R': rots(('x', 84), ('z', 9)), 'Hand_R': rots(('x', 2)),
    'Arm_L': rots(('x', -44), ('y', 22)), 'Hand_L': rots(('x', 20)),
    'Thigh_L': rots(('x', 49)), 'Leg_L': rots(('x', -52)), 'Thigh_R': rots(('x', -35)), 'Leg_R': rots(('x', -10)),
}, tool=rots(('x', -4)), root=(0, 0.64, -0.19))

# biped/combat/sword_dash は Epic Fight の動きをそのまま使う(下の EF_MOTIONS)

# ------------------------------------------------------------------ 剣の空中攻撃: 落ちながらの斬り下ろし
a_raise = P({
    'Chest': rots(('x', 12)), 'Head': rots(('x', -6)),
    'Arm_R': rots(('x', 156), ('y', -10)), 'Hand_R': rots(('x', 30)),
    'Arm_L': rots(('x', 60), ('y', 20)), 'Hand_L': rots(('x', 30)),
    'Thigh_L': rots(('x', 40)), 'Leg_L': rots(('x', -70)), 'Thigh_R': rots(('x', 10)), 'Leg_R': rots(('x', -50)),
}, tool=rots(('x', 124)))
a_down = P({
    'Torso': rots(('x', -10)), 'Chest': rots(('x', -24)), 'Head': rots(('x', 16)),
    'Arm_R': rots(('x', 36), ('y', -6)), 'Hand_R': rots(('x', 4)),
    'Arm_L': rots(('x', -30), ('y', 26)), 'Hand_L': rots(('x', 20)),
    'Thigh_L': rots(('x', 30)), 'Leg_L': rots(('x', -40)), 'Thigh_R': rots(('x', -20)), 'Leg_R': rots(('x', -30)),
}, tool=rots(('x', -40)), root=(0, 0.0, -0.06))
a_hold = P({
    'Torso': rots(('x', -11)), 'Chest': rots(('x', -26)), 'Head': rots(('x', 17)),
    'Arm_R': rots(('x', 32), ('y', -6)), 'Hand_R': rots(('x', 3)),
    'Arm_L': rots(('x', -34), ('y', 28)), 'Hand_L': rots(('x', 20)),
    'Thigh_L': rots(('x', 31)), 'Leg_L': rots(('x', -42)), 'Thigh_R': rots(('x', -20)), 'Leg_R': rots(('x', -31)),
}, tool=rots(('x', -46)), root=(0, 0.0, -0.07))

# biped/combat/sword_air は Epic Fight の動きをそのまま使う(下の EF_MOTIONS)

# ------------------------------------------------------------------ 剣の強攻撃: 右肩に担いで溜め、踏み込んで袈裟斬り
h_charge = P({
    'Torso': rots(('z', -18), ('x', 4)), 'Chest': rots(('z', -32), ('x', 8)), 'Head': rots(('z', 30)),
    'Arm_R': rots(('x', 128), ('y', -34)), 'Hand_R': rots(('x', 60)),
    'Arm_L': rots(('x', 74), ('y', 18)), 'Hand_L': rots(('x', 20)),
    'Thigh_L': rots(('x', 26)), 'Leg_L': rots(('x', -34)), 'Thigh_R': rots(('x', -20)), 'Leg_R': rots(('x', -22)),
}, tool=rots(('x', 140), ('z', 24)), root=(0, -0.06, -0.13))
h_charge2 = P({
    'Torso': rots(('z', -20), ('x', 5)), 'Chest': rots(('z', -35), ('x', 9)), 'Head': rots(('z', 32)),
    'Arm_R': rots(('x', 132), ('y', -36)), 'Hand_R': rots(('x', 62)),
    'Arm_L': rots(('x', 76), ('y', 18)), 'Hand_L': rots(('x', 20)),
    'Thigh_L': rots(('x', 28)), 'Leg_L': rots(('x', -37)), 'Thigh_R': rots(('x', -21)), 'Leg_R': rots(('x', -24)),
}, tool=rots(('x', 146), ('z', 26)), root=(0, -0.07, -0.15))
h_mid = P(J(LUNGE, {
    'Torso': rots(('z', 0), ('x', -6)), 'Chest': rots(('z', 4), ('x', -12)),
    'Arm_R': rots(('x', 110), ('y', -10)), 'Hand_R': rots(('x', 10)),
    'Arm_L': rots(('x', 20), ('y', 24)), 'Hand_L': rots(('x', 30)),
}), tool=rots(('x', 36), ('z', -10)), root=(0, 0.22, -0.12))
h_follow = P({
    'Torso': rots(('z', 22), ('x', -14)), 'Chest': rots(('z', 40), ('x', -24)), 'Head': rots(('z', -28), ('x', 14)),
    'Arm_R': rots(('x', 40), ('z', 46)), 'Hand_R': rots(('z', 24)),
    'Arm_L': rots(('x', -46), ('y', 30)), 'Hand_L': rots(('x', 20)),
    'Thigh_L': rots(('x', 50)), 'Leg_L': rots(('x', -56)), 'Thigh_R': rots(('x', -34)), 'Leg_R': rots(('x', -14)),
}, tool=rots(('x', -28), ('z', 96)), root=(0, 0.44, -0.24))
h_hold = P({
    'Torso': rots(('z', 24), ('x', -15)), 'Chest': rots(('z', 43), ('x', -26)), 'Head': rots(('z', -30), ('x', 15)),
    'Arm_R': rots(('x', 36), ('z', 50)), 'Hand_R': rots(('z', 27)),
    'Arm_L': rots(('x', -50), ('y', 32)), 'Hand_L': rots(('x', 20)),
    'Thigh_L': rots(('x', 51)), 'Leg_L': rots(('x', -58)), 'Thigh_R': rots(('x', -35)), 'Leg_R': rots(('x', -14)),
}, tool=rots(('x', -33), ('z', 104)), root=(0, 0.44, -0.25))

# 溜めの構え(長押しの間。最後まで行くと自動で放つ = 最大溜め 1.0 秒)
MOTIONS['biped/combat/sword_charge'] = dict(
    kind='action', grade='heavy', transition=0.15,
    frames=[(0.00, h_charge), (0.50, h_charge2), (1.00, h_charge)],
)
# 短剣の溜めの構え(P2b): 剣と同じ姿
MOTIONS['biped/combat/dagger_charge'] = dict(
    kind='action', grade='heavy', transition=0.15,
    frames=[(0.00, h_charge), (0.50, h_charge2), (1.00, h_charge)],
)
# 槍の溜めの構え(P2b): 剣と同じ姿(腰を落として引く)。放つ動きは Epic Fight の槍の技(下の EF_MOTIONS)
MOTIONS['biped/combat/spear_charge'] = dict(
    kind='action', grade='heavy', transition=0.15,
    frames=[(0.00, h_charge), (0.50, h_charge2), (1.00, h_charge)],
)
# biped/combat/sword_heavy は Epic Fight の動きをそのまま使う(下の EF_MOTIONS。Sweeping Edge)

# ================================================================== 杖(魔導士)。Tool_R の向き = 杖の先
# 構え: 杖を右手で立てて持つ
s_ready = P({
    'Torso': rots(('z', -6)), 'Chest': rots(('z', -4)),
    'Arm_R': rots(('x', 34), ('y', -10)), 'Hand_R': rots(('x', 46)),
    'Arm_L': rots(('x', 10), ('y', 10)), 'Hand_L': rots(('x', 20)),
    'Thigh_L': rots(('x', 10)), 'Leg_L': rots(('x', -12)), 'Thigh_R': rots(('x', -6)), 'Leg_R': rots(('x', -6)),
}, tool=rots(('x', 78)), root=(0, 0, -0.02))

# ------------------------------------------------------------------ 魔力弾1段目: 杖を引いて前へ突き出す
b1_pull = P(J(CROUCH, {
    'Torso': rots(('z', -12)), 'Chest': rots(('z', -22), ('x', 4)), 'Head': rots(('z', 20)),
    'Arm_R': rots(('x', 6), ('y', -22)), 'Hand_R': rots(('x', 78)),
    'Arm_L': rots(('x', 50), ('y', 8)), 'Hand_L': rots(('x', 16)),
}), tool=rots(('x', 56)), root=(0, -0.03, -0.05))
b1_thrust = P(J(LUNGE, {
    'Torso': rots(('z', 8), ('x', -4)), 'Chest': rots(('z', 18), ('x', -8)), 'Head': rots(('z', -14)),
    'Arm_R': rots(('x', 88), ('z', 6)), 'Hand_R': rots(('x', 4)),
    'Arm_L': rots(('x', -24), ('y', 22)), 'Hand_L': rots(('x', 20)),
}), tool=rots(('x', 8)), root=(0, 0.08, -0.08))
b1_hold = P(J(LUNGE, {
    'Torso': rots(('z', 9), ('x', -3)), 'Chest': rots(('z', 20), ('x', -6)), 'Head': rots(('z', -15)),
    'Arm_R': rots(('x', 92), ('z', 7)), 'Hand_R': rots(('x', 8)),
    'Arm_L': rots(('x', -28), ('y', 24)), 'Hand_L': rots(('x', 20)),
}), tool=rots(('x', 16)), root=(0, 0.07, -0.08))

# biped/combat/staff_bolt1 は廃止(杖の通常攻撃は Epic Fight の長剣の動き、強攻撃は瞑想。下の EF_MOTIONS と staff_meditate)

# ------------------------------------------------------------------ 魔力弾2段目: 左から右へ薙ぎ、正面を通る瞬間に撃つ
b2_windup = P(J(CROUCH, {
    'Torso': rots(('z', 14)), 'Chest': rots(('z', 26)), 'Head': rots(('z', -22)),
    'Arm_R': rots(('x', 72), ('z', 44)), 'Hand_R': rots(('z', 30)),
    'Arm_L': rots(('x', -10), ('y', 20)), 'Hand_L': rots(('x', 20)),
}), tool=rots(('z', 84), ('y', 10)), root=(0, 0, -0.05))
b2_mid = P(J(LUNGE, {
    'Torso': rots(('z', 0), ('x', -3)), 'Chest': rots(('z', 0), ('x', -6)),
    'Arm_R': rots(('x', 86)), 'Hand_R': rots(('x', 4)),
    'Arm_L': rots(('x', 6), ('y', 22)), 'Hand_L': rots(('x', 26)),
}), tool=rots(('x', 10)), root=(0, 0.06, -0.07))
b2_follow = P(J(LUNGE, {
    'Torso': rots(('z', -14)), 'Chest': rots(('z', -28), ('x', -4)), 'Head': rots(('z', 22)),
    'Arm_R': rots(('x', 66), ('y', -50), ('z', -20)), 'Hand_R': rots(('z', -16)),
    'Arm_L': rots(('x', 30), ('y', 26)), 'Hand_L': rots(('x', 36)),
}), tool=rots(('z', -72), ('x', 14)), root=(0, 0.08, -0.07))

# biped/combat/staff_bolt2 は廃止(杖の通常攻撃は Epic Fight の長剣の動き、強攻撃は瞑想。下の EF_MOTIONS と staff_meditate)

# ------------------------------------------------------------------ 魔力弾3段目: 頭上に掲げ、振り下ろして撃つ(締め)
b3_raise = P(J(CROUCH, {
    'Torso': rots(('x', 5)), 'Chest': rots(('x', 12)), 'Head': rots(('x', -8)),
    'Arm_R': rots(('x', 152), ('y', -8)), 'Hand_R': rots(('x', 24)),
    'Arm_L': rots(('x', 70), ('y', 16)), 'Hand_L': rots(('x', 30)),
}), tool=rots(('x', 112)), root=(0, -0.04, -0.04))
b3_slam = P(J(LUNGE, {
    'Torso': rots(('x', -8)), 'Chest': rots(('x', -16)), 'Head': rots(('x', 10)),
    'Arm_R': rots(('x', 78), ('y', -4)), 'Hand_R': rots(('x', 4)),
    'Arm_L': rots(('x', -30), ('y', 24)), 'Hand_L': rots(('x', 20)),
}), tool=rots(('x', 0)), root=(0, 0.14, -0.10))
b3_hold = P(J(LUNGE, {
    'Torso': rots(('x', -9)), 'Chest': rots(('x', -18)), 'Head': rots(('x', 11)),
    'Arm_R': rots(('x', 74), ('y', -4)), 'Hand_R': rots(('x', 2)),
    'Arm_L': rots(('x', -34), ('y', 26)), 'Hand_L': rots(('x', 20)),
}), tool=rots(('x', -6)), root=(0, 0.14, -0.105))

# biped/combat/staff_bolt3 は廃止(杖の通常攻撃は Epic Fight の長剣の動き、強攻撃は瞑想。下の EF_MOTIONS と staff_meditate)

# ------------------------------------------------------------------ 杖の強攻撃: 両手で腰だめに引いて溜め、大きく突き出して撃つ
sc_charge = P({
    'Torso': rots(('z', -16)), 'Chest': rots(('z', -30), ('x', 4)), 'Head': rots(('z', 28)),
    'Arm_R': rots(('x', -8), ('y', -24)), 'Hand_R': rots(('x', 84)),
    'Arm_L': rots(('x', 58), ('z', -28)), 'Hand_L': rots(('x', 30), ('z', -20)),
    'Thigh_L': rots(('x', 24)), 'Leg_L': rots(('x', -32)), 'Thigh_R': rots(('x', -18)), 'Leg_R': rots(('x', -20)),
}, tool=rots(('x', 22)), root=(0, -0.05, -0.12))
sc_charge2 = P({
    'Torso': rots(('z', -18)), 'Chest': rots(('z', -33), ('x', 5)), 'Head': rots(('z', 30)),
    'Arm_R': rots(('x', -12), ('y', -26)), 'Hand_R': rots(('x', 86)),
    'Arm_L': rots(('x', 56), ('z', -30)), 'Hand_L': rots(('x', 30), ('z', -20)),
    'Thigh_L': rots(('x', 26)), 'Leg_L': rots(('x', -35)), 'Thigh_R': rots(('x', -19)), 'Leg_R': rots(('x', -22)),
}, tool=rots(('x', 26)), root=(0, -0.06, -0.14))
sh_thrust = P({
    'Torso': rots(('z', 12), ('x', -8)), 'Chest': rots(('z', 24), ('x', -14)), 'Head': rots(('z', -18), ('x', 8)),
    'Arm_R': rots(('x', 88), ('z', 8)), 'Hand_R': rots(('x', 2)),
    'Arm_L': rots(('x', 80), ('z', -14)), 'Hand_L': rots(('x', 6)),
    'Thigh_L': rots(('x', 44)), 'Leg_L': rots(('x', -48)), 'Thigh_R': rots(('x', -30)), 'Leg_R': rots(('x', -12)),
}, tool=rots(('x', 2)), root=(0, 0.22, -0.16))
sh_hold = P({
    'Torso': rots(('z', 13), ('x', -6)), 'Chest': rots(('z', 26), ('x', -10)), 'Head': rots(('z', -19), ('x', 6)),
    'Arm_R': rots(('x', 96), ('z', 9)), 'Hand_R': rots(('x', 10)),
    'Arm_L': rots(('x', 86), ('z', -14)), 'Hand_L': rots(('x', 10)),
    'Thigh_L': rots(('x', 44)), 'Leg_L': rots(('x', -49)), 'Thigh_R': rots(('x', -30)), 'Leg_R': rots(('x', -12)),
}, tool=rots(('x', 18)), root=(0, 0.18, -0.16))

# biped/combat/staff_charge は廃止(杖の通常攻撃は Epic Fight の長剣の動き、強攻撃は瞑想。下の EF_MOTIONS と staff_meditate)
# biped/combat/staff_heavy は廃止(杖の通常攻撃は Epic Fight の長剣の動き、強攻撃は瞑想。下の EF_MOTIONS と staff_meditate)

# ------------------------------------------------------------------ 杖の強攻撃 = 瞑想(微調整)。片膝をつき、杖を立てて目を伏せる。長押しの間この姿勢、離すと立ち上がる
# 当たりは無い(放つ動きも action)。離した時に溜めた長さでマナの回復が上がる(combat/weapon/HeavyAttack、data/mmmo/rpg/weapons/staff.json)
KNEEL = {'Thigh_L': rots(('x', 85)), 'Leg_L': rots(('x', -85)), 'Thigh_R': rots(('x', -5)), 'Leg_R': rots(('x', -85))}
m_kneel = P(J(KNEEL, {
    'Chest': rots(('x', -6)), 'Head': rots(('x', 18)),
    'Arm_R': rots(('x', 28), ('y', -8)), 'Hand_R': rots(('x', 40)),
    'Arm_L': rots(('x', 60), ('z', -50)), 'Hand_L': rots(('x', 30)),
}), tool=rots(('x', 90)), root=(0, 0, -0.36))
m_breath = P(J(KNEEL, {
    'Chest': rots(('x', -3)), 'Head': rots(('x', 15)),
    'Arm_R': rots(('x', 28), ('y', -8)), 'Hand_R': rots(('x', 40)),
    'Arm_L': rots(('x', 62), ('z', -50)), 'Hand_L': rots(('x', 30)),
}), tool=rots(('x', 90)), root=(0, 0, -0.35))

# 瞑想の構え(長押しの間。最後まで行くと自動で立ち上がる = 最大の瞑想 2.0 秒)
MOTIONS['biped/combat/staff_meditate'] = dict(
    kind='action', grade='heavy', transition=0.25,
    frames=[(0.00, m_kneel), (1.00, m_breath), (2.00, m_kneel)],
)
MOTIONS['biped/combat/staff_meditate_end'] = dict(
    kind='action', grade='heavy', transition=0.05,
    frames=[(0.00, m_kneel), (0.30, m_breath), (0.70, s_ready)],
)

# ------------------------------------------------------------------ 戦闘不能(P2b): 片膝をつき、うなだれて両手を下げる。蘇生で立ち上がる
# 構えは action(動けない・攻撃できない)。長さは蘇生を待てる時間(party/Downed.DOWNED_TICKS = 30 秒)より少し長く、途中で終わらないようにする
d_down = P(J(KNEEL, {
    'Torso': rots(('x', -10)), 'Chest': rots(('x', -16)), 'Head': rots(('x', 30)),
    'Arm_R': rots(('x', 6), ('z', 8)), 'Hand_R': rots(('x', 10)),
    'Arm_L': rots(('x', 6), ('z', -8)), 'Hand_L': rots(('x', 10)),
}), root=(0, 0, -0.38))
d_down2 = P(J(KNEEL, {
    'Torso': rots(('x', -9)), 'Chest': rots(('x', -14)), 'Head': rots(('x', 28)),
    'Arm_R': rots(('x', 7), ('z', 8)), 'Hand_R': rots(('x', 10)),
    'Arm_L': rots(('x', 7), ('z', -8)), 'Hand_L': rots(('x', 10)),
}), root=(0, 0, -0.37))
MOTIONS['biped/living/downed'] = dict(
    kind='action', grade='heavy', transition=0.3,
    frames=[(float(t), d_down if t % 4 == 0 else d_down2) for t in range(0, 33, 2)],
)
MOTIONS['biped/living/downed_end'] = dict(
    kind='action', grade='heavy', transition=0.1,
    frames=[(0.00, d_down), (0.35, m_breath), (0.80, s_ready)],
)
# 蘇生(スキルブック): 片膝をついて左手をかざし、3 秒の後に持ち上げる。当たりの始まり(3.0 秒)に効果(skill/SkillEffects の revive)。怯むと途切れて効果は出ない
r_reach = P(J(KNEEL, {
    'Chest': rots(('x', -10)), 'Head': rots(('x', 22)),
    'Arm_R': rots(('x', 24), ('y', -8)), 'Hand_R': rots(('x', 40)),
    'Arm_L': rots(('x', 52), ('z', -12)), 'Hand_L': rots(('x', 18)),
}), tool=rots(('x', 90)), root=(0, 0, -0.36))
r_reach2 = P(J(KNEEL, {
    'Chest': rots(('x', -13)), 'Head': rots(('x', 25)),
    'Arm_R': rots(('x', 24), ('y', -8)), 'Hand_R': rots(('x', 40)),
    'Arm_L': rots(('x', 58), ('z', -10)), 'Hand_L': rots(('x', 24)),
}), tool=rots(('x', 90)), root=(0, 0, -0.37))
r_lift = P(J(KNEEL, {
    'Chest': rots(('x', 4)), 'Head': rots(('x', -6)),
    'Arm_R': rots(('x', 28), ('y', -8)), 'Hand_R': rots(('x', 40)),
    'Arm_L': rots(('x', 120), ('z', -14)), 'Hand_L': rots(('x', 10)),
}), tool=rots(('x', 90)), root=(0, 0, -0.33))
MOTIONS['biped/skill/revive'] = dict(
    kind='skill', grade='light', transition=0.15, antic=0.4, pre_delay=3.0, contact=3.1, recovery=3.4,
    frames=[(0.00, s_ready), (0.40, r_reach), (1.20, r_reach2), (2.00, r_reach), (2.80, r_reach2), (3.00, r_lift), (3.40, r_lift), (3.80, s_ready)],
)

# ================================================================== Epic Fight の動きを土台にした本作の動き(スキル・ドッジ・ガード・パリィ)
# 硬直の見直し(依頼者の指摘 2026-11-11): 頭の止めは 1 tick まで、溜めは元の速さ以下、見得は短く、戻りは 0.7 倍、動けるまで(free)を短く。
# ------------------------------------------------------------------ スキルと奥義(kind 'skill')。当たりの始まりの tick に、スキルの効果(SkillRunner)が出る


# ------------------------------------------------------------------ ドッジ・ガード・パリィ(Epic Fight の step・guard_* を土台に)
# ドッジ: 踏み出しを 1 tick に縮めて鋭く、着地の戻りを長く。全体の長さ(= 無敵の長さ)は元と同じ 0.35 秒。動けない時間も全体(元と同じ)
# ガード: 構えは腰を落として息をする。受けは押される瞬間を速く、止めを足す。パリィは弾く瞬間を速く・見得を足す。動けない時間は元と同じ 0.2 秒

# ------------------------------------------------------------------ 弓(依頼者の指示 2026-11-14: 弓のつくりと射の流れを調べて手作り。時刻は前と同じ)
# 調べた射の流れ: 構え(弓手を握りに、弦に指を掛ける)→ 打ち起こし(弓を上げて的へ押し出す)→ 引き分け(背中の筋で肘を後ろへ回し、
# 弦を顔へ)→ 会(引き手が頬・あごの角に付く「アンカー」。押す手と引く手の釣り合い)→ 離れ(指の力を抜いて弦が転がり出る)→
# 残心(引き手は首・耳の後ろへ流れ、弓手は的へ残る。握りがゆるいので弓は前へ傾く)。弓手の肘は弦が当たらないよう外へ回す。
# 体は的に対して横向き(弓手の肩が的の側)。頭だけを的へ向ける。
# 持つ手: 弓は利き手の道具(Tool_R)なので、右手が弓手・左手が引き手(左利きの射手の形)。引き手の着く所は左の頬。
# 弦と矢の見た目は tools/gen_bow.py の段(引き尺 = 握りからノック)。動きの側で、引き手を「握り − 引き尺 × 矢の向き」に置き、
# その引き尺から段の値(表の draw)を書く。弓の向き(Tool_R の世界での向き)は、上の腕 = 元の前、矢の向き = 元の下(バニラの弓の向き)。
import numpy as np
import gen_bow as BOW


def _nrm(v):
    return v / np.linalg.norm(v)


def _between(a, b):
    """a を b へ回す最小の回転(3×3)。"""
    a, b = _nrm(a), _nrm(b)
    v, c = np.cross(a, b), float(np.dot(a, b))
    if np.linalg.norm(v) < 1e-9:
        if c > 0:
            return np.eye(3)
        p = _nrm(np.cross(a, [1, 0, 0] if abs(a[0]) < 0.9 else [0, 1, 0]))
        return 2 * np.outer(p, p) - np.eye(3)
    vx = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
    return np.eye(3) + vx + vx @ vx / (1 + c)


def _ik(spins, root, side, target, pole):
    """腕(Arm_ = 上腕、Hand_ = 前腕)を、手(Tool_)が target に来るように回す。pole: 肘の出る向き(世界)。届かなければ伸ばし切る。"""
    mv = {'Root': root} if root else None
    _, w = rig.pose(spins, None, mv)
    S, H, T = w['Arm_' + side][:3, 3], w['Hand_' + side][:3, 3], w['Tool_' + side][:3, 3]
    l1, l2 = np.linalg.norm(H - S), np.linalg.norm(T - H)
    d = target - S
    dist = min(np.linalg.norm(d), l1 + l2 - 1e-4)
    dn = _nrm(d)
    a = (l1 * l1 - l2 * l2 + dist * dist) / (2 * dist)
    h = math.sqrt(max(l1 * l1 - a * a, 0.0))
    p = np.asarray(pole, float)
    p = _nrm(p - np.dot(p, dn) * dn)
    spins['Arm_' + side] = _between(H - S, S + dn * a + p * h - S)
    _, w = rig.pose(spins, None, mv)
    H, T = w['Hand_' + side][:3, 3], w['Tool_' + side][:3, 3]
    spins['Hand_' + side] = _between(T - H, S + dn * dist - H)
    _, w = rig.pose(spins, None, mv)
    return float(np.linalg.norm(w['Tool_' + side][:3, 3] - target))


def _dir(yaw, pitch):
    y, p = math.radians(yaw), math.radians(pitch)
    return np.array([math.sin(y) * math.cos(p), math.cos(y) * math.cos(p), math.sin(p)])


ANCHOR = np.array([-0.10, 0.20, -0.03])  # 引き手の着く所(頭の骨から: あごの下の左寄り。四角い頭にめり込まない所)
FINGERS = 0.02                           # 引き手の中心はノックより少し下(人差し指が矢の上、中指と薬指が下)
BOW_ELBOW = (0.7, 0.1, -0.7)             # 弓手の肘は外へ(弦が当たらない)
DRAW_ELBOW = (-0.35, -1.0, 0.25)         # 引き手の肘は後ろへ、矢の線の高さ
LIMIT_REACH = 0.03                       # 手が届かない量の上限(超えたら止める)


def draw_value(nock, arrow=True):
    """引き尺 → 段の値(性質 mmmo:draw)。"""
    if not arrow:
        return 0.0
    return round(0.1 + 0.9 * max(0.0, min(1.0, (nock - BOW.BRACE) / (BOW.DRAW - BOW.BRACE))), 4)


def archer(nock=BOW.BRACE, raise_=1.0, twist=70.0, lean=8.0, yaw=8.0, pitch=0.0, cant=-12.0, tip=0.0, push=0.0,
           hand=None, crouch=0.0, back=0.0, legs=None, head=(0.0, 0.0), extra=None, name='', flip=0.0):
    """弓を射る 1 コマ。nock: 握りからノック(引き尺)、raise_: 打ち起こし(0 = 胸の前に低く、1 = 的へ押し出した所)、
    twist: 的に対して横を向く角度(腰・胸・頭で分ける)、yaw・pitch: 矢の向き、cant: 弓を倒す角度(上を左へ)、tip: 残心で弓が前へ傾く角度、
    push: 弓手を的へ押す量、hand: 引き手の置き場所を会の位置からずらす(残心。世界の向き)、crouch: 腰を落とす、back: 後ろへ下がる。"""
    root = (0.0, -back, -crouch)
    mv = {'Root': root}
    a = _dir(yaw, pitch)
    tool = rots(('x', 90), ('y', cant), ('x', pitch - tip), ('z', -yaw))
    up = tool @ np.array([0, 1.0, 0])
    drop = np.array([0.0, 0.0, -0.22 * (1 - raise_)])
    best = None
    # 引き手の置き場所: 会の位置(頬)から矢の線を前へ k × 残りの引き尺。k = 1 は弓手を伸ばし切った形。届かなければ k を下げる
    # (弓手の肘を曲げて弓を手前に寄せる)。体の向き: 届く範囲で一番横を向く(引き分けの途中は胸が開き、会で横を向き切る)
    for k in [1.0 - 0.1 * i for i in range(11)]:
        for tw in [twist - 2 * i for i in range(int(twist / 2) + 1)]:
            spins = {
                'Root': rots(('x', flip), ('z', tw * 0.30)),   # flip = 体ごとの後ろ宙返り(度。2026-11-20 宙返り撃ち)
                'Torso': rots(('z', tw * 0.25)),
                'Chest': rots(('y', lean), ('z', tw * 0.45)),
                'Head': rots(('z', -tw), ('x', head[0]), ('y', head[1])),
                'Thigh_R': rots(('x', 10), ('y', -6)), 'Leg_R': rots(('x', -4)),
                'Thigh_L': rots(('x', -12), ('y', 8)), 'Leg_L': rots(('x', -10)),
            }
            if legs:
                spins.update(legs)
            if extra:
                spins.update(extra)
            _, w = rig.pose(spins, None, mv)
            hw = w['Head']
            anchor = hw[:3, 3] + hw[:3, :3] @ np.linalg.inv(rig.world['Head'][:3, :3]) @ ANCHOR
            if hand is None:
                target = anchor + k * (BOW.DRAW - nock) * a + drop
                grip = target + nock * a + up * FINGERS
            else:
                target = anchor + np.asarray(hand, float)
                grip = anchor + BOW.DRAW * a + up * FINGERS + a * push + drop
            r1 = _ik(spins, root, 'R', grip, BOW_ELBOW)
            r2 = _ik(spins, root, 'L', target, DRAW_ELBOW)
            if best is None or max(r1, r2) < best[0] - 1e-4:
                best = (max(r1, r2), r1, r2, dict(spins))
            if r1 < 0.005 and r2 < 0.005:
                break
        if r1 < 0.005 and r2 < 0.005:
            break
    _, r1, r2, spins = best
    assert r1 < LIMIT_REACH and r2 < LIMIT_REACH, '%s: 手が届かない(弓手 %.3f・引き手 %.3f)' % (name, r1, r2)
    return rig.pose(spins, {'Tool_R': tool}, mv)[0]


def bow_motion(name, kind, grade, marks, keys, draw, transition=0.05):
    """keys: [(時刻, archer の引数)]、draw: [(時刻, 引き尺 or None = 矢なし or 'snap')]。"""
    frames = [(t, archer(name='%s@%.2f' % (name, t), **kw)) for t, kw in keys]
    curve = []
    for t, d in draw:
        curve.append([t, 0.05 if d == 'snap' else draw_value(d, d is not None) if d is not None else 0.0])
    MOTIONS[name] = dict(kind=kind, grade=grade, transition=transition, frames=frames, draw=curve, **marks)


B = BOW.BRACE
# 通常の 1 射(0.45 秒、放つのは 0.25): 構え → 打ち起こしと引き分けを一息に → 会 → 離れ → 残心 → 次の矢を番える
FOLLOW = (-0.06, -0.17, 0.03)  # 残心: 引き手は首に沿って後ろへ
bow_motion('biped/combat/bow_shot1', 'shot', 'light', dict(antic=0.05, pre_delay=0.25, contact=0.3, recovery=0.4), [
    (0.00, dict(nock=B, raise_=0.55)),
    (0.05, dict(nock=0.24, raise_=0.85)),
    (0.10, dict(nock=0.44)),
    (0.15, dict(nock=0.58)),
    (0.20, dict(nock=BOW.DRAW)),
    (0.25, dict(nock=BOW.DRAW, hand=(-0.01, -0.01, 0.0))),
    (0.30, dict(hand=FOLLOW, push=0.03, tip=18)),
    (0.35, dict(hand=(-0.07, -0.19, 0.03), push=0.03, tip=22)),
    (0.40, dict(raise_=0.9, tip=8)),
    (0.45, dict(nock=B, raise_=0.7)),
], [(0.0, B), (0.05, 0.24), (0.10, 0.44), (0.15, 0.58), (0.20, BOW.DRAW), (0.25, 'snap'), (0.30, None), (0.40, B)])
# 2 射目: 弓を大きく倒した速射(口の角へ引き、肘を高く)。体の開きは浅い
bow_motion('biped/combat/bow_shot2', 'shot', 'light', dict(antic=0.05, pre_delay=0.25, contact=0.3, recovery=0.4), [
    (0.00, dict(nock=B, raise_=0.6, cant=-30, twist=62)),
    (0.05, dict(nock=0.30, raise_=0.9, cant=-32, twist=62)),
    (0.10, dict(nock=0.52, cant=-34, twist=64)),
    (0.15, dict(nock=BOW.DRAW, cant=-34, twist=64, head=(0, -6))),
    (0.20, dict(nock=BOW.DRAW, cant=-34, twist=64, head=(0, -6), hand=(-0.01, -0.01, 0.0))),
    (0.25, dict(nock=BOW.DRAW, cant=-34, twist=64, head=(0, -6), hand=(-0.015, -0.015, 0.0))),
    (0.30, dict(hand=(-0.05, -0.16, 0.06), push=0.03, tip=16, cant=-34, twist=64)),
    (0.35, dict(hand=(-0.06, -0.18, 0.07), push=0.03, tip=20, cant=-30, twist=64)),
    (0.40, dict(raise_=0.9, tip=6, cant=-20)),
    (0.45, dict(nock=B, raise_=0.7, cant=-14)),
], [(0.0, B), (0.05, 0.30), (0.10, 0.52), (0.15, BOW.DRAW), (0.25, 'snap'), (0.30, None), (0.40, B)])
# 3 射目(0.6 秒、放つのは 0.35): 腰を落として深く引き、会で溜める(押し引きの釣り合いで小さく伸びる)。離れの後、引き手は耳の後ろまで流れ、半歩下がる
HEAVY_LEGS = {'Thigh_R': rots(('x', 16), ('y', -10)), 'Leg_R': rots(('x', -14)), 'Thigh_L': rots(('x', -18), ('y', 12)), 'Leg_L': rots(('x', -18))}
bow_motion('biped/combat/bow_shot3', 'shot', 'light', dict(antic=0.05, pre_delay=0.35, contact=0.4, recovery=0.55), [
    (0.00, dict(nock=B, raise_=0.6)),
    (0.05, dict(nock=0.22, raise_=0.9, crouch=0.03, legs=HEAVY_LEGS)),
    (0.10, dict(nock=0.40, crouch=0.05, twist=75, legs=HEAVY_LEGS)),
    (0.15, dict(nock=0.54, crouch=0.06, twist=76, legs=HEAVY_LEGS)),
    (0.20, dict(nock=BOW.DRAW, crouch=0.06, twist=76, legs=HEAVY_LEGS)),
    (0.25, dict(nock=BOW.DRAW, crouch=0.06, twist=77, legs=HEAVY_LEGS, hand=(-0.005, -0.008, 0.0))),
    (0.30, dict(nock=BOW.DRAW, crouch=0.065, twist=77, legs=HEAVY_LEGS, hand=(-0.01, -0.014, 0.0), push=0.005)),
    (0.35, dict(nock=BOW.DRAW, crouch=0.065, twist=77, legs=HEAVY_LEGS, hand=(-0.012, -0.018, 0.0), push=0.008)),
    (0.40, dict(hand=(-0.08, -0.24, 0.07), push=0.05, tip=26, crouch=0.05, back=0.03, twist=78, legs=HEAVY_LEGS)),
    (0.45, dict(hand=(-0.10, -0.27, 0.09), push=0.05, tip=30, crouch=0.04, back=0.05, twist=78, legs=HEAVY_LEGS)),
    (0.55, dict(raise_=0.85, tip=10, crouch=0.02, back=0.05)),
    (0.60, dict(nock=B, raise_=0.7, back=0.05)),
], [(0.0, B), (0.05, 0.22), (0.10, 0.40), (0.15, 0.54), (0.20, BOW.DRAW), (0.35, 'snap'), (0.40, None), (0.55, B)])
# ダッシュ: 前へ倒れ込みながら低く、弓を倒して走り撃ち
RUN = {'Torso': rots(('x', -12), ('z', 70 * 0.25)), 'Thigh_R': rots(('x', 34)), 'Leg_R': rots(('x', -30)), 'Thigh_L': rots(('x', -28)), 'Leg_L': rots(('x', -40))}
bow_motion('biped/combat/bow_dash', 'shot', 'light', dict(antic=0.05, pre_delay=0.25, contact=0.3, recovery=0.4), [
    (0.00, dict(nock=B, raise_=0.5, cant=-30, crouch=0.08, extra=RUN)),
    (0.05, dict(nock=0.28, raise_=0.85, cant=-36, crouch=0.10, extra=RUN)),
    (0.10, dict(nock=0.48, cant=-38, crouch=0.10, extra=RUN)),
    (0.15, dict(nock=BOW.DRAW, cant=-40, crouch=0.10, extra=RUN)),
    (0.25, dict(nock=BOW.DRAW, cant=-40, crouch=0.09, extra=RUN, hand=(-0.01, -0.01, 0.0))),
    (0.30, dict(hand=FOLLOW, push=0.03, tip=16, cant=-40, crouch=0.07, extra=RUN)),
    (0.40, dict(raise_=0.8, cant=-24, crouch=0.04)),
    (0.45, dict(nock=B, raise_=0.6, cant=-16, crouch=0.02)),
], [(0.0, B), (0.05, 0.28), (0.10, 0.48), (0.15, BOW.DRAW), (0.25, 'snap'), (0.30, None), (0.40, B)])
# 空中: 膝を抱えて下へ向けて撃つ
TUCK = {'Thigh_R': rots(('x', 52)), 'Leg_R': rots(('x', -76)), 'Thigh_L': rots(('x', 30)), 'Leg_L': rots(('x', -64))}
bow_motion('biped/combat/bow_air', 'shot', 'light', dict(antic=0.05, pre_delay=0.25, contact=0.3, recovery=0.4), [
    (0.00, dict(nock=B, raise_=0.55, pitch=-12, head=(-12, 0), legs=TUCK)),
    (0.05, dict(nock=0.26, raise_=0.85, pitch=-18, head=(-18, 0), legs=TUCK)),
    (0.10, dict(nock=0.46, pitch=-22, head=(-20, 0), legs=TUCK)),
    (0.15, dict(nock=BOW.DRAW, pitch=-24, head=(-22, 0), legs=TUCK)),
    (0.25, dict(nock=BOW.DRAW, pitch=-24, head=(-22, 0), legs=TUCK, hand=(-0.01, -0.01, 0.0))),
    (0.30, dict(hand=FOLLOW, push=0.03, tip=14, pitch=-24, head=(-20, 0), legs=TUCK)),
    (0.40, dict(raise_=0.8, pitch=-14, head=(-10, 0))),
    (0.45, dict(nock=B, raise_=0.6, pitch=-6)),
], [(0.0, B), (0.05, 0.26), (0.10, 0.46), (0.15, BOW.DRAW), (0.25, 'snap'), (0.30, None), (0.40, B)])
# 溜め射ち(依頼者の指示 2026-11-17: 弓の通常攻撃は押している間引き絞り、最大まで溜めても勝手に放たない。離すと放ち、溜めた分だけ威力と飛ぶ距離が伸びる)
# 引き絞り(0.8 秒で引き切る = 最大の溜め)→ 引き切ったまま保つ(0.6 秒を繰り返す。押し引きで小さく震える)→ 離れ(すぐ放つ)
# 2026-11-20 作り直し(依頼者の文書「マイクラ戦闘モーション設計理論」G・B9): 引き始めは 1 tick で弓手を的へ伸ばして T 字に、
# 会は胸を開いて引き手の肘を後ろへ張る、離れは引き手を後ろへ飛ばし弓手は的へ残す(両腕が逆へ開く = B7)、残心は短く次の入力で打ち切れる。
# 2026-12-08: 引き切るまで 0.8 → 1.2 秒(依頼者「弓は最大溜めまでの時間を増やして」)
bow_motion('biped/combat/bow_draw', 'action', 'light', dict(antic=0.0, pre_delay=1.2, contact=1.2, recovery=1.2), [
    (0.00, dict(nock=B, raise_=0.55)),
    (0.05, dict(nock=B, raise_=1.0, twist=74)),
    (0.45, dict(nock=0.32, twist=76)),
    (0.85, dict(nock=0.50, twist=78, lean=10)),
    (1.20, dict(nock=BOW.DRAW, twist=80, lean=10)),
], [(0.0, B), (0.05, B), (0.45, 0.32), (0.85, 0.50), (1.20, BOW.DRAW)], transition=0.05)
bow_motion('biped/combat/bow_draw_hold', 'action', 'light', dict(antic=0.0, pre_delay=0.6, contact=0.6, recovery=0.6), [
    (0.00, dict(nock=BOW.DRAW, twist=80, lean=10)),
    (0.15, dict(nock=BOW.DRAW, twist=80, lean=10, hand=(-0.004, -0.004, 0.0))),
    (0.30, dict(nock=BOW.DRAW, twist=80, lean=10)),
    (0.45, dict(nock=BOW.DRAW, twist=80, lean=10, hand=(-0.004, -0.004, 0.0))),
    (0.60, dict(nock=BOW.DRAW, twist=80, lean=10)),
], [(0.0, BOW.DRAW), (0.6, BOW.DRAW)], transition=0.05)   # 0 だと繋ぎ直すたびに繋ぎの動きの長さが 0 になり、体が一瞬消えた(依頼者の指摘 2026-11-25「弓溜めるとプレイヤーが点滅する」)
FLING = (-0.13, -0.31, 0.08)   # 離れで引き手が後ろへ飛ぶ所(会の位置から)
bow_motion('biped/combat/bow_loose', 'shot', 'heavy', dict(antic=0.0, pre_delay=0.05, contact=0.1, recovery=0.15), [
    (0.00, dict(nock=BOW.DRAW, twist=80, lean=10)),
    (0.05, dict(nock=BOW.DRAW, twist=80, lean=10, hand=(-0.01, -0.01, 0.0))),
    (0.10, dict(hand=FLING, push=0.05, tip=20, twist=82, lean=10)),
    (0.20, dict(hand=(-0.14, -0.33, 0.09), push=0.05, tip=24, twist=82, lean=10)),
    (0.35, dict(nock=B, raise_=0.8, tip=6)),
], [(0.0, BOW.DRAW), (0.05, 'snap'), (0.10, None), (0.25, B)], transition=0.05)
# 三連矢(0.55 秒、放つのは 0.3): 弓をほぼ横に寝かせ、扇に 3 本(矢の段の見た目は 1 本)
FLAT = dict(cant=-72, twist=66, crouch=0.05, legs=HEAVY_LEGS)
bow_motion('biped/skill/triple_shot', 'skill', 'heavy', dict(antic=0.05, pre_delay=0.3, contact=0.35, recovery=0.55), [
    (0.00, dict(nock=B, raise_=0.5, cant=-30)),
    (0.05, dict(nock=B, raise_=0.8, **dict(FLAT, cant=-60))),
    (0.10, dict(nock=0.32, **FLAT)),
    (0.15, dict(nock=0.50, **FLAT)),
    (0.20, dict(nock=BOW.DRAW, **FLAT)),
    (0.30, dict(nock=BOW.DRAW, hand=(-0.012, -0.012, 0.0), **FLAT)),
    (0.35, dict(hand=(-0.09, -0.20, 0.0), push=0.04, tip=10, **FLAT)),
    (0.45, dict(hand=(-0.10, -0.22, 0.0), push=0.04, tip=12, **FLAT)),
    (0.55, dict(raise_=0.6, cant=-24)),
], [(0.0, B), (0.05, B), (0.10, 0.32), (0.15, 0.50), (0.20, BOW.DRAW), (0.30, 'snap'), (0.35, None)], transition=0.1)
# 矢の雨(0.7 秒、放つのは 0.4): 胸を反らして空へ向け、高く射上げる
SKY = dict(pitch=30, head=(8, 0), extra={'Torso': rots(('x', 34), ('z', 70 * 0.25))}, cant=-8)
bow_motion('biped/skill/arrow_rain', 'skill', 'heavy', dict(antic=0.1, pre_delay=0.4, contact=0.45, recovery=0.7), [
    (0.00, dict(nock=B, raise_=0.5)),
    (0.10, dict(nock=B, raise_=0.9, pitch=24, head=(6, 0), cant=-10, extra={'Torso': rots(('x', 20), ('z', 70 * 0.25))})),
    (0.20, dict(nock=0.36, **SKY)),
    (0.30, dict(nock=BOW.DRAW, **SKY)),
    (0.40, dict(nock=BOW.DRAW, hand=(-0.012, -0.012, -0.004), **SKY)),
    (0.45, dict(hand=(-0.07, -0.16, -0.04), tip=14, **SKY)),
    (0.55, dict(hand=(-0.08, -0.18, -0.05), tip=16, **SKY)),
    (0.70, dict(raise_=0.6, pitch=10, head=(6, 0))),
], [(0.0, B), (0.10, B), (0.20, 0.36), (0.30, BOW.DRAW), (0.40, 'snap'), (0.45, None)], transition=0.1)
# 流星矢(0.95 秒、放つのは 0.6): 深く沈んで弓を低く構え、伸び上がりながら引き絞る。会で長く溜めて震え、離れで後ろへ跳ね退く
DEEP = {'Thigh_R': rots(('x', 40), ('y', -12)), 'Leg_R': rots(('x', -52)), 'Thigh_L': rots(('x', -6), ('y', 14)), 'Leg_L': rots(('x', -60))}
bow_motion('biped/skill/archer_ultimate', 'skill', 'ultimate', dict(antic=0.1, pre_delay=0.6, contact=0.65, recovery=0.95), [
    (0.00, dict(nock=B, raise_=0.4)),
    (0.10, dict(nock=B, raise_=0.3, crouch=0.20, twist=80, pitch=-6, legs=DEEP, head=(-6, 0))),
    (0.20, dict(nock=0.30, raise_=0.8, crouch=0.14, twist=80, pitch=2, legs=DEEP)),
    (0.30, dict(nock=0.50, crouch=0.08, twist=80, pitch=4, legs=HEAVY_LEGS)),
    (0.40, dict(nock=BOW.DRAW, crouch=0.07, twist=82, pitch=4, legs=HEAVY_LEGS)),
    (0.45, dict(nock=BOW.DRAW, crouch=0.07, twist=82, pitch=4, legs=HEAVY_LEGS, hand=(-0.006, -0.008, 0.003))),
    (0.50, dict(nock=BOW.DRAW, crouch=0.072, twist=82, pitch=4, legs=HEAVY_LEGS, hand=(-0.004, -0.012, -0.003))),
    (0.55, dict(nock=BOW.DRAW, crouch=0.07, twist=82, pitch=4, legs=HEAVY_LEGS, hand=(-0.008, -0.016, 0.003))),
    (0.60, dict(nock=BOW.DRAW, crouch=0.072, twist=82, pitch=4, legs=HEAVY_LEGS, hand=(-0.01, -0.02, 0.0))),
    (0.65, dict(hand=(-0.10, -0.28, 0.10), push=0.06, tip=30, crouch=0.06, back=0.08, twist=82, pitch=8, legs=HEAVY_LEGS)),
    (0.75, dict(hand=(-0.12, -0.30, 0.12), push=0.06, tip=34, crouch=0.05, back=0.14, twist=82, pitch=10, legs=HEAVY_LEGS)),
    (0.95, dict(raise_=0.6, tip=8, back=0.14)),
], [(0.0, B), (0.10, B), (0.20, 0.30), (0.30, 0.50), (0.40, BOW.DRAW), (0.60, 'snap'), (0.65, None)], transition=0.15)
# ------------------------------------------------------------------ 弓のスキル(2026-11-20。依頼者の文書 G のスキル 6 つのうち 5 つ。前の triple_shot・arrow_rain の動きは借りている技のために残す)
# 扇撃ち(三連矢): 弓を寝かせて低く構え、至近で短く引いて 3 本同時に放つ。離れで上体を大きく開く(決めポーズ。A3)
FAN = dict(cant=-70, twist=60, crouch=0.10, legs=HEAVY_LEGS)
bow_motion('biped/skill/bow_fan', 'skill', 'heavy', dict(antic=0.05, pre_delay=0.25, contact=0.3, recovery=0.45), [
    (0.00, dict(nock=B, raise_=0.5)),
    (0.05, dict(nock=B, raise_=0.85, **dict(FAN, cant=-50))),
    (0.10, dict(nock=0.40, **FAN)),
    (0.20, dict(nock=BOW.DRAW, **FAN)),
    (0.25, dict(nock=BOW.DRAW, hand=(-0.012, -0.012, 0.0), **FAN)),
    (0.30, dict(hand=(-0.13, -0.29, 0.12), push=0.0, tip=12, **dict(FAN, twist=56, crouch=0.12))),
    (0.45, dict(hand=(-0.14, -0.31, 0.13), push=0.0, tip=14, **dict(FAN, twist=55, crouch=0.12))),
    (0.60, dict(raise_=0.6, cant=-24)),
], [(0.0, B), (0.05, B), (0.10, 0.40), (0.20, BOW.DRAW), (0.25, 'snap'), (0.30, None), (0.50, B)], transition=0.1)
# ステップ撃ち(矢の雨): 沈んで後ろへ跳び(体は SkillRunner の後ろ跳び)、空中で引き、着地と同時に空へ射上げる(B4: 着地 = 離れ)
SKY2 = SKY
bow_motion('biped/skill/bow_step', 'skill', 'heavy', dict(antic=0.05, pre_delay=0.55, contact=0.6, recovery=0.75), [
    (0.00, dict(nock=B, raise_=0.5)),
    (0.05, dict(nock=B, raise_=0.8, crouch=0.10, legs=HEAVY_LEGS)),
    (0.15, dict(nock=0.30, pitch=15, legs=TUCK)),
    (0.30, dict(nock=0.55, pitch=30, head=(6, 0), legs=TUCK)),
    (0.45, dict(nock=BOW.DRAW, **SKY2)),
    (0.55, dict(nock=BOW.DRAW, hand=(-0.012, -0.012, -0.004), crouch=0.10, legs=HEAVY_LEGS, **SKY2)),
    (0.60, dict(hand=(-0.08, -0.22, -0.05), tip=16, crouch=0.12, legs=HEAVY_LEGS, **SKY2)),
    (0.75, dict(hand=(-0.09, -0.24, -0.06), tip=18, crouch=0.10, legs=HEAVY_LEGS, **SKY2)),
    (0.95, dict(raise_=0.6, pitch=10, head=(6, 0))),
], [(0.0, B), (0.05, B), (0.15, 0.30), (0.30, 0.55), (0.45, BOW.DRAW), (0.55, 'snap'), (0.60, None), (0.80, B)], transition=0.1)
# 宙返り撃ち(散らし射ち): 沈んで後ろへ宙返り(体ごと 1 回転)、回転の終わりに引き終え、着地と同時に 3 本広く放つ
bow_motion('biped/skill/bow_flip', 'skill', 'heavy', dict(antic=0.05, pre_delay=0.55, contact=0.6, recovery=0.75), [
    (0.00, dict(nock=B, raise_=0.5)),
    (0.05, dict(nock=B, raise_=0.6, crouch=0.12, legs=HEAVY_LEGS)),
    (0.15, dict(nock=B, raise_=0.4, flip=100, legs=TUCK)),
    (0.25, dict(nock=B, raise_=0.4, flip=200, legs=TUCK)),
    (0.35, dict(nock=0.30, raise_=0.7, flip=290, legs=TUCK)),
    (0.45, dict(nock=BOW.DRAW, flip=360, cant=-40, legs=TUCK)),
    (0.55, dict(nock=BOW.DRAW, hand=(-0.012, -0.012, 0.0), flip=360, cant=-40, crouch=0.12, legs=HEAVY_LEGS)),
    (0.60, dict(hand=(-0.12, -0.28, 0.10), push=0.0, tip=14, flip=360, cant=-40, twist=60, crouch=0.12, legs=HEAVY_LEGS)),
    (0.75, dict(hand=(-0.13, -0.30, 0.11), push=0.0, tip=16, flip=360, cant=-40, twist=60, crouch=0.10, legs=HEAVY_LEGS)),
    (0.95, dict(raise_=0.6, flip=360, cant=-20)),
], [(0.0, B), (0.15, B), (0.35, 0.30), (0.45, BOW.DRAW), (0.55, 'snap'), (0.60, None), (0.80, B)], transition=0.1)
# 溜め撃ち(狙撃): 深く沈んで弓を低く構え、伸び上がりながら引き、長い会で震える。離れで両腕を大きく開き、反動で体が後ろへ滑る(誇張)
bow_motion('biped/skill/bow_power', 'skill', 'heavy', dict(antic=0.1, pre_delay=0.9, contact=0.95, recovery=1.15), [
    (0.00, dict(nock=B, raise_=0.4)),
    (0.10, dict(nock=B, raise_=0.3, crouch=0.20, twist=80, pitch=-6, legs=DEEP, head=(-6, 0))),
    (0.30, dict(nock=0.30, raise_=0.85, crouch=0.14, twist=80, legs=DEEP)),
    (0.50, dict(nock=BOW.DRAW, crouch=0.10, twist=82, legs=HEAVY_LEGS)),
    (0.60, dict(nock=BOW.DRAW, crouch=0.10, twist=82, legs=HEAVY_LEGS, hand=(-0.006, -0.008, 0.003))),
    (0.70, dict(nock=BOW.DRAW, crouch=0.102, twist=82, legs=HEAVY_LEGS, hand=(-0.004, -0.012, -0.003))),
    (0.80, dict(nock=BOW.DRAW, crouch=0.10, twist=82, legs=HEAVY_LEGS, hand=(-0.008, -0.016, 0.003))),
    (0.90, dict(nock=BOW.DRAW, crouch=0.10, twist=82, legs=HEAVY_LEGS, hand=(-0.01, -0.02, 0.0))),
    (0.95, dict(hand=(-0.13, -0.31, 0.12), push=0.08, tip=30, crouch=0.10, back=0.20, twist=84, legs=HEAVY_LEGS)),
    (1.10, dict(hand=(-0.14, -0.33, 0.13), push=0.08, tip=34, crouch=0.09, back=0.30, twist=84, legs=HEAVY_LEGS)),
    (1.40, dict(raise_=0.6, tip=8, back=0.0)),
], [(0.0, B), (0.10, B), (0.30, 0.30), (0.50, BOW.DRAW), (0.90, 'snap'), (0.95, None), (1.20, B)], transition=0.15)
# 速射(連射): 引き手に予備の矢を持ち、短い引きで 3 本。各射は会を省き、離れの手をそのまま次の引きの始まりに(C1)。最後の一射だけ深く引き、長い残心(C5)
bow_motion('biped/skill/bow_rapid', 'skill', 'heavy', dict(antic=0.05, pre_delay=0.2, contact=0.6, recovery=0.75), [
    (0.00, dict(nock=B, raise_=0.6)),
    (0.05, dict(nock=B, raise_=1.0, twist=70)),
    (0.10, dict(nock=0.35, twist=70)),
    (0.15, dict(nock=0.50, twist=72)),
    (0.20, dict(nock=0.50, twist=72, hand=(-0.01, -0.01, 0.0))),
    (0.25, dict(nock=0.30, twist=70)),
    (0.30, dict(nock=0.50, twist=72)),
    (0.35, dict(nock=0.50, twist=72, hand=(-0.01, -0.01, 0.0))),
    (0.40, dict(nock=0.30, twist=72)),
    (0.50, dict(nock=BOW.DRAW, twist=78, crouch=0.04)),
    (0.55, dict(nock=BOW.DRAW, twist=78, crouch=0.04, hand=(-0.012, -0.012, 0.0))),
    (0.60, dict(hand=(-0.13, -0.30, 0.10), push=0.05, tip=22, twist=80, crouch=0.05)),
    (0.75, dict(hand=(-0.14, -0.32, 0.11), push=0.05, tip=24, twist=80, crouch=0.05)),
    (0.90, dict(raise_=0.7, tip=6)),
], [(0.0, B), (0.05, B), (0.10, 0.35), (0.15, 0.50), (0.20, 'snap'), (0.25, 0.30), (0.30, 0.50), (0.35, 'snap'), (0.40, 0.30), (0.50, BOW.DRAW), (0.55, 'snap'),
    (0.60, None), (0.80, B)], transition=0.1)
MOTIONS['biped/skill/bow_rapid']['hits'] = [0.2, 0.35, 0.55]   # 放つ動きのたびに 1 本(SkillEffects の PROJECTILE)
# 跳躍撃ち(店売りの弓専用スキル leap_shot。2026-11-20): 沈んで真上へ跳び(体は SkillRunner の跳び上がり)、昇りながら引き、
# 頂点で体をひねって下へ射る(頂点で一瞬止まる: Tricks)。着地は深く沈んで受ける
DOWN = dict(pitch=-32, lean=18, head=(-14, 0))
bow_motion('biped/skill/bow_leap', 'skill', 'heavy', dict(antic=0.05, pre_delay=0.45, contact=0.5, recovery=0.9), [
    (0.00, dict(nock=B, raise_=0.5)),
    (0.05, dict(nock=B, raise_=0.6, crouch=0.14, legs=HEAVY_LEGS)),
    (0.15, dict(nock=0.25, raise_=0.8, legs=TUCK)),
    (0.30, dict(nock=0.50, twist=76, pitch=-16, legs=TUCK)),
    (0.40, dict(nock=BOW.DRAW, twist=82, legs=TUCK, **DOWN)),
    (0.45, dict(nock=BOW.DRAW, twist=82, legs=TUCK, hand=(-0.012, -0.012, 0.0), **DOWN)),
    (0.50, dict(hand=(-0.10, -0.24, 0.08), push=0.03, tip=16, twist=82, legs=TUCK, **DOWN)),
    (0.65, dict(hand=(-0.11, -0.26, 0.09), push=0.03, tip=18, twist=80, pitch=-20, lean=12)),
    (0.85, dict(raise_=0.5, crouch=0.20, legs=DEEP)),
    (1.05, dict(nock=B, raise_=0.6, crouch=0.04)),
], [(0.0, B), (0.05, B), (0.15, 0.25), (0.30, 0.50), (0.40, BOW.DRAW), (0.45, 'snap'), (0.50, None), (0.95, B)], transition=0.1)

# 騎士(P2b): 盾打ち = 左手の突き(拳の 1 段目。左手の盾で殴る)、挑発 = 武器を掲げて呼ぶ
# デザリアの進化で覚えるスキル(P2c)。どの武器でも使える、片手を掲げる動き
# 傀儡子の奥義(傀儡爆破。2026-11-17): どの武器でも使える、片手を掲げる動き(必殺の段階)
# 短剣(P2b): 影走り = ダッシュ斬り、毒刃 = Eviscerate の 2 撃目(溜めを足す)、絶影 = 抜刀の踏み込み斬り
# 槍(P2b): スキルは槍の動きを土台にする。貫き突き = ダッシュ突き、薙ぎ払い = 両手槍の 1 段目(横薙ぎ)を大きく、流星槍 = 3 連の突き(最後の突きに効果)
# 槍のガード: Epic Fight の槍には受けの動きしか無いので、パリィ 2 種は受けの動きを速く・大きくして作る

# Epic Fight の動きをそのまま使う物(骨のキーと軌跡の補助ファイルは Epic Fight の jar から読む。mmmo には写さない: Epic Fight の素材は All Rights Reserved)。
# 登録は mmmo の名前で行い(命中の音・粒子・ヒットストップは mmmo の物)、動きのファイルの場所だけを source に向ける(MmmoAttackAnimation)。
# 時刻は Epic Fight 21.17.3.1 の gameasset/Animations の値。total は動きのファイルの最後のキー。
# 剣のダッシュは recovery 0.65 が動きの長さ 0.6 を超えるので total に揃える(動きは 0.6 で終わるので同じ)。
# 空中斬りの contact 0.26・total 0.6167 は 0.05 の倍数でない(Epic Fight の値のまま。当たりは tick に丸める)。
# 通常攻撃の出を速く(依頼者の指示 2026-11-16「攻撃に爽快感がない」→ 攻撃速度・つながり): 当たりの始まりまでを SNAP 倍で流す。数値は私の判断の初期値
SNAP = 1.35
# 槍は一巡の速さが「遅い」の境目に近いので少しだけ(段階が変わらない所まで。GameTest attackSpeedTiers)
SNAP_SPEAR = 1.08
# 二刀流(双剣士。2026-11-17。手作り: tools/gen_dual_motions.py)
import gen_dual_motions  # noqa: E402
gen_dual_motions.build(rig, MOTIONS)

# 剣・二刀・槍・短剣のスキルと二刀の通常攻撃(2026-11-20。文書「マイクラ戦闘モーション設計理論」に従って作り直し: tools/gen_theory_motions.py)。
# 同じ名前の前の動き(上の ef(...) と gen_dual_motions)は置き換わる
import gen_theory_motions  # noqa: E402
for _n in ('sword_lunge', 'sword_whirl', 'sword_rising', 'sword_wave', 'sword_ultimate', 'shield_bash', 'knight_taunt', 'spear_sweep', 'spear_ultimate'):
    MOTIONS.pop('biped/skill/' + _n, None)
gen_theory_motions.build(rig, MOTIONS)

# 二刀の通常攻撃の新しい 4 連(依頼者の指示書 2026-12-02: tools/gen_dual_anime.py)。前の 4 連(dual_combo1〜4)は消さずに残す
import gen_dual_anime  # noqa: E402
gen_dual_anime.build(rig, MOTIONS)

# 上級職 5 職のスキルの専用の動き(依頼者の指示 2026-11-25「スキルも流用しないで」: tools/gen_job_motions.py)
import gen_job_motions  # noqa: E402
gen_job_motions.build(rig, MOTIONS)

# ================================================================== Epic Fight の動きを読まない自作に作り直した 25 本(依頼者の指示 2026-12-15「作り直す」)
# 公開に向けて、Epic Fight の動きのデータを本作の jar から無くす(docs/notes/p4-release.md)。時刻(当たり・硬直・無敵)と体の進む距離は前と同じ。
# 姿勢は骨ごとに一から決めた。向きの正負は tools/preview/motion_*.png で確かめる。


def spec(spins, tool, root=(0, 0, 0)):
    return (spins, tool, root)


def at(sp, root=None, **over):
    """spec の姿勢を、体の位置 root と骨の上書き over で 1 コマにする。"""
    spins = dict(sp[0])
    spins.update(over)
    return P(spins, tool=sp[1], root=root if root is not None else sp[2])


DEEP = {'Thigh_L': rots(('x', 46)), 'Leg_L': rots(('x', -62)), 'Thigh_R': rots(('x', -12)), 'Leg_R': rots(('x', -52))}
STRIDE = {'Thigh_L': rots(('x', 52)), 'Leg_L': rots(('x', -48)), 'Thigh_R': rots(('x', -42)), 'Leg_R': rots(('x', -30))}
BACKSTEP = {'Thigh_L': rots(('x', 34)), 'Leg_L': rots(('x', -26)), 'Thigh_R': rots(('x', -28)), 'Leg_R': rots(('x', -40))}

# ---- ドッジ(0.35 秒、全体が無敵。動けないのも全体)。踏み出しは 1 tick で距離のほとんどを進み、残りで起き上がる
DG_END = spec(J(CROUCH, {'Torso': rots(('x', -4)), 'Arm_R': rots(('x', 24), ('y', -8)), 'Hand_R': rots(('x', 30)),
                         'Arm_L': rots(('x', 20), ('y', 10)), 'Hand_L': rots(('x', 24))}), rots(('x', 30)))
DG_FWD = spec(J(STRIDE, {'Torso': rots(('x', -26)), 'Chest': rots(('x', -12)), 'Head': rots(('x', 24)),
                         'Arm_R': rots(('x', -34), ('y', -14)), 'Hand_R': rots(('x', 20)),
                         'Arm_L': rots(('x', -30), ('y', 14)), 'Hand_L': rots(('x', 20))}), rots(('x', -20)))
DG_BACK = spec(J(BACKSTEP, {'Torso': rots(('x', 14)), 'Chest': rots(('x', 8)), 'Head': rots(('x', -10)),
                            'Arm_R': rots(('x', 46), ('y', -10)), 'Hand_R': rots(('x', 30)),
                            'Arm_L': rots(('x', 40), ('y', 12)), 'Hand_L': rots(('x', 30))}), rots(('x', 50)))
for d, sp, s in (('forward', DG_FWD, 1), ('backward', DG_BACK, -1)):
    MOTIONS['biped/skill/step_' + d] = dict(kind='dodge', grade='light', transition=0.05, lock=0.35, frames=[
        (0.00, at(DG_END, (0, 0, -0.04))),
        (0.05, at(sp, (0, s * 1.43, -0.20))),
        (0.10, at(sp, (0, s * 1.51, -0.18))),
        (0.15, at(sp, (0, s * 1.56, -0.12))),
        (0.20, at(DG_END, (0, s * 1.61, -0.08))),
        (0.35, at(DG_END, (0, s * 1.61, -0.03))),
    ])

# ---- ガード(構え 2 秒で一巡の息)・受け(0.5 秒、動けない 0.5)・パリィ 2 種(動けない 0.2)
G_SWORD = spec(J(CROUCH, {'Torso': rots(('z', -14)), 'Chest': rots(('z', -10), ('x', 4)), 'Head': rots(('z', 12)),
                          'Arm_R': rots(('x', 62), ('y', 18)), 'Hand_R': rots(('x', 40)),
                          'Arm_L': rots(('x', 40), ('y', 4)), 'Hand_L': rots(('x', 50))}), rots(('x', 72), ('z', 30)), (0, 0, -0.06))
G_SWORD_HIT = spec(J(CROUCH, {'Torso': rots(('z', -14), ('x', 10)), 'Chest': rots(('z', -10), ('x', 12)), 'Head': rots(('x', -6), ('z', 10)),
                              'Arm_R': rots(('x', 50), ('y', 22)), 'Hand_R': rots(('x', 52)),
                              'Arm_L': rots(('x', 30), ('y', 6)), 'Hand_L': rots(('x', 54))}), rots(('x', 64), ('z', 34)), (0, -0.06, -0.10))
G_SWORD_P1 = spec(J(CROUCH, {'Torso': rots(('z', -30)), 'Chest': rots(('z', -24), ('x', -4)), 'Head': rots(('z', 24)),
                             'Arm_R': rots(('x', 110), ('y', -40)), 'Hand_R': rots(('x', 30)),
                             'Arm_L': rots(('x', -10), ('y', 20)), 'Hand_L': rots(('x', 20))}), rots(('x', 110), ('z', -50)), (0, 0.03, -0.07))
G_SWORD_P2 = spec(J(LUNGE, {'Torso': rots(('z', 26)), 'Chest': rots(('z', 30), ('x', -6)), 'Head': rots(('z', -22)),
                            'Arm_R': rots(('x', 70), ('z', 50)), 'Hand_R': rots(('z', 20)),
                            'Arm_L': rots(('x', -20), ('y', 30)), 'Hand_L': rots(('x', 20))}), rots(('x', 20), ('z', 80)), (0, 0.02, -0.10))
G_STAFF = spec(J(CROUCH, {'Torso': rots(('z', -4)), 'Chest': rots(('x', 2)),
                          'Arm_R': rots(('x', 70), ('y', 14)), 'Hand_R': rots(('x', 30)),
                          'Arm_L': rots(('x', 70), ('y', -14)), 'Hand_L': rots(('x', 30))}), rots(('z', 90), ('x', 15)), (0, 0, -0.05))
G_STAFF_HIT = spec(J(CROUCH, {'Torso': rots(('z', -4), ('x', 10)), 'Chest': rots(('x', 10)), 'Head': rots(('x', -6)),
                              'Arm_R': rots(('x', 58), ('y', 16)), 'Hand_R': rots(('x', 44)),
                              'Arm_L': rots(('x', 58), ('y', -16)), 'Hand_L': rots(('x', 44))}), rots(('z', 90), ('x', 20)), (0, -0.06, -0.10))
G_STAFF_P1 = spec(J(CROUCH, {'Torso': rots(('z', -18), ('x', -4)), 'Chest': rots(('z', -14)), 'Head': rots(('z', 14)),
                             'Arm_R': rots(('x', 120), ('y', -20)), 'Hand_R': rots(('x', 20)),
                             'Arm_L': rots(('x', 90), ('y', -10)), 'Hand_L': rots(('x', 20))}), rots(('z', 60), ('x', 45)), (0, 0.03, -0.07))
G_STAFF_P2 = spec(J(LUNGE, {'Torso': rots(('z', 24)), 'Chest': rots(('z', 20), ('x', -6)), 'Head': rots(('z', -20)),
                            'Arm_R': rots(('x', 50), ('z', 40)), 'Hand_R': rots(('z', 16)),
                            'Arm_L': rots(('x', 40), ('y', 30)), 'Hand_L': rots(('x', 30))}), rots(('z', 120), ('x', -20)), (0, 0.02, -0.10))
G_SPEAR = spec(J(CROUCH, {'Torso': rots(('z', -20)), 'Chest': rots(('z', -10)), 'Head': rots(('z', 16)),
                          'Arm_R': rots(('x', 20), ('y', -10)), 'Hand_R': rots(('x', 50)),
                          'Arm_L': rots(('x', 64), ('y', 20)), 'Hand_L': rots(('x', 30))}), rots(('x', 50)), (0, 0, -0.07))
G_SPEAR_HIT = spec(J(CROUCH, {'Torso': rots(('z', -20), ('x', 10)), 'Chest': rots(('z', -10), ('x', 10)), 'Head': rots(('x', -6), ('z', 14)),
                              'Arm_R': rots(('x', 14), ('y', -12)), 'Hand_R': rots(('x', 56)),
                              'Arm_L': rots(('x', 52), ('y', 22)), 'Hand_L': rots(('x', 36))}), rots(('x', 58)), (0, -0.06, -0.10))
G_SPEAR_P1 = spec(J(CROUCH, {'Torso': rots(('z', -34)), 'Chest': rots(('z', -20)), 'Head': rots(('z', 28)),
                             'Arm_R': rots(('x', 40), ('y', -40)), 'Hand_R': rots(('x', 40)),
                             'Arm_L': rots(('x', 80), ('y', -10)), 'Hand_L': rots(('x', 20))}), rots(('x', 40), ('z', -50)), (0, 0.02, -0.08))
G_SPEAR_P2 = spec(J(LUNGE, {'Torso': rots(('z', 18)), 'Chest': rots(('z', 14), ('x', -8)), 'Head': rots(('z', -16)),
                            'Arm_R': rots(('x', 10), ('y', -6)), 'Hand_R': rots(('x', 40)),
                            'Arm_L': rots(('x', 50), ('y', 30)), 'Hand_L': rots(('x', 30))}), rots(('x', -10), ('z', 50)), (0, 0.02, -0.12))


def _sink(sp, dz):
    r = sp[2]
    return (r[0], r[1], r[2] + dz)


for w, g, hit, p1, p2, plen in (('sword', G_SWORD, G_SWORD_HIT, G_SWORD_P1, G_SWORD_P2, 0.6),
                                ('staff', G_STAFF, G_STAFF_HIT, G_STAFF_P1, G_STAFF_P2, 0.6),
                                ('spear', G_SPEAR, G_SPEAR_HIT, G_SPEAR_P1, G_SPEAR_P2, 0.5)):
    MOTIONS['biped/skill/guard_' + w] = dict(kind='loop', grade='light', transition=0.15, frames=[
        (0.00, at(g)), (1.00, at(g, _sink(g, -0.012), Chest=g[0].get('Chest', rots()) @ rots(('x', 3)))), (2.00, at(g))])
    MOTIONS['biped/skill/guard_%s_hit' % w] = dict(kind='guard', grade='light', transition=0.05, lock=0.5, frames=[
        (0.00, at(g)), (0.05, at(hit)), (0.15, at(hit, _sink(hit, -0.01))), (0.35, at(g, _sink(g, -0.02))), (0.50, at(g))])
    tail = ((0.25, 0.45) if plen == 0.6 else (0.20, 0.35))
    for i, p in ((1, p1), (2, p2)):
        MOTIONS['biped/skill/parry_%s%d' % (w, i)] = dict(kind='guard', grade='light', transition=0.05, lock=0.2, frames=[
            (0.00, at(g)), (0.05, at(p)), (0.10, at(p, _sink(p, -0.015))), (tail[0], at(p, _sink(p, -0.01))),
            (tail[1], at(g, _sink(g, -0.01))), (plen, at(g))])

# ---- 杖のスキル(Tool_R の向き = 杖の先)
S_READY = spec({
    'Torso': rots(('z', -6)), 'Chest': rots(('z', -4)),
    'Arm_R': rots(('x', 34), ('y', -10)), 'Hand_R': rots(('x', 46)),
    'Arm_L': rots(('x', 10), ('y', 10)), 'Hand_L': rots(('x', 20)),
    'Thigh_L': rots(('x', 10)), 'Leg_L': rots(('x', -12)), 'Thigh_R': rots(('x', -6)), 'Leg_R': rots(('x', -6)),
}, rots(('x', 78)), (0, 0, -0.02))
SC_PULL = spec(J(CROUCH, {'Torso': rots(('z', -24)), 'Chest': rots(('z', -20)), 'Head': rots(('z', 22)),
                          'Arm_R': rots(('x', 10), ('y', -30)), 'Hand_R': rots(('x', 60)),
                          'Arm_L': rots(('x', 40), ('y', -10)), 'Hand_L': rots(('x', 30))}), rots(('x', 10)))
SC_THRUST = spec(J(LUNGE, {'Torso': rots(('z', 10), ('x', -8)), 'Chest': rots(('z', 14), ('x', -10)), 'Head': rots(('z', -10)),
                           'Arm_R': rots(('x', 92), ('y', -4)), 'Hand_R': rots(('x', 10)),
                           'Arm_L': rots(('x', 84), ('y', -8)), 'Hand_L': rots(('x', 10))}), rots(('x', 4)))
MOTIONS['biped/skill/staff_cast'] = dict(kind='skill', grade='heavy', transition=0.1, antic=0.15, pre_delay=0.15, contact=0.25, recovery=0.45, frames=[
    (0.00, at(S_READY, (0, 0, -0.02))), (0.10, at(SC_PULL, (0, 0.17, -0.10))), (0.15, at(SC_PULL, (0, 0.45, -0.08))),
    (0.25, at(SC_THRUST, (0, 1.20, -0.17))), (0.45, at(SC_THRUST, (0, 1.20, -0.16))),
    (0.60, at(SC_PULL, (0, 1.00, -0.07))), (0.70, at(S_READY, (0, 1.40, -0.02)))])

SR_GATHER = spec(J(CROUCH, {'Torso': rots(('x', -8)), 'Chest': rots(('x', -6)),
                            'Arm_R': rots(('x', 50), ('y', -10)), 'Hand_R': rots(('x', 50)),
                            'Arm_L': rots(('x', 50), ('y', 10)), 'Hand_L': rots(('x', 40))}), rots(('x', 70)))
SR_RAISE = spec(J(CROUCH, {'Torso': rots(('x', 6)), 'Chest': rots(('x', 10)), 'Head': rots(('x', -20)),
                           'Arm_R': rots(('x', 165), ('y', -10)), 'Hand_R': rots(('x', 10)),
                           'Arm_L': rots(('x', 60), ('y', 50)), 'Hand_L': rots(('x', 10))}), rots(('x', 95)))
DC_CROSS = spec(J(CROUCH, {'Torso': rots(('z', -10)), 'Chest': rots(('x', -4)),
                           'Arm_R': rots(('x', 70), ('y', 30)), 'Hand_R': rots(('x', 40)),
                           'Arm_L': rots(('x', 70), ('y', -30)), 'Hand_L': rots(('x', 40))}), rots(('x', 70), ('z', 20)))
DC_PALM = spec(J(LUNGE, {'Torso': rots(('z', 20)), 'Chest': rots(('z', 14), ('x', -4)), 'Head': rots(('z', -16)),
                         'Arm_R': rots(('x', 130), ('y', -30)), 'Hand_R': rots(('x', 20)),
                         'Arm_L': rots(('x', 90)), 'Hand_L': rots(('x', -10))}), rots(('x', 110)))
PB_CROSS = spec(J(DEEP, {'Torso': rots(('x', -14)), 'Chest': rots(('x', -10)), 'Head': rots(('x', 10)),
                         'Arm_R': rots(('x', 60), ('y', 40)), 'Hand_R': rots(('x', 60)),
                         'Arm_L': rots(('x', 60), ('y', -40)), 'Hand_L': rots(('x', 60))}), rots(('x', 60), ('z', 30)))
PB_OPEN = spec(J(CROUCH, {'Torso': rots(('x', 8)), 'Chest': rots(('x', 14)), 'Head': rots(('x', -14)),
                          'Arm_R': rots(('x', 100), ('y', -80)), 'Hand_R': rots(('x', 10)),
                          'Arm_L': rots(('x', 100), ('y', 80)), 'Hand_L': rots(('x', 10))}), rots(('x', 60), ('z', -60)))
for name, grade, a, b in (('staff_raise', 'heavy', SR_GATHER, SR_RAISE), ('desaria_cast', 'heavy', DC_CROSS, DC_PALM),
                          ('puppet_burst', 'ultimate', PB_CROSS, PB_OPEN)):
    MOTIONS['biped/skill/' + name] = dict(kind='skill', grade=grade, transition=0.1, antic=0.1, pre_delay=0.25, contact=0.35, recovery=0.55, frames=[
        (0.00, at(S_READY, (0, 0, -0.02))), (0.10, at(a, (0, 0, -0.05))), (0.25, at(b, (0, 0, -0.06))),
        (0.35, at(b, (0, 0, -0.08))), (0.45, at(b, (0, 0, -0.07))), (0.55, at(S_READY, (0, 0, -0.02)))])

SU_HIGH = spec({'Torso': rots(('x', 10)), 'Chest': rots(('x', 12)), 'Head': rots(('x', -14)),
                'Arm_R': rots(('x', 170), ('y', -6)), 'Hand_R': rots(('x', 20)),
                'Arm_L': rots(('x', 170), ('y', 6)), 'Hand_L': rots(('x', 20)),
                'Thigh_L': rots(('x', 8)), 'Leg_L': rots(('x', -6)), 'Thigh_R': rots(('x', -4)), 'Leg_R': rots(('x', -4))}, rots(('x', 150)))
SU_SLAM = spec(J(DEEP, {'Torso': rots(('x', -30)), 'Chest': rots(('x', -16)), 'Head': rots(('x', 10)),
                        'Arm_R': rots(('x', 60)), 'Hand_R': rots(('x', -10)),
                        'Arm_L': rots(('x', 60)), 'Hand_L': rots(('x', -10))}), rots(('x', -55)))
SU_RISE = spec(J(CROUCH, {'Torso': rots(('x', -10)), 'Arm_R': rots(('x', 50)), 'Hand_R': rots(('x', 20)),
                          'Arm_L': rots(('x', 50)), 'Hand_L': rots(('x', 20))}), rots(('x', 20)))
MOTIONS['biped/skill/staff_ultimate'] = dict(kind='skill', grade='ultimate', transition=0.15, antic=0.0, pre_delay=0.4, contact=0.45, recovery=0.95, frames=[
    (0.00, at(S_READY, (0, 0, -0.02))), (0.20, at(SU_HIGH, (0, 0.26, -0.02))), (0.40, at(SU_SLAM, (0, 0.42, -0.32))),
    (0.45, at(SU_SLAM, (0, 0.42, -0.33))), (0.80, at(SU_SLAM, (0, 0.42, -0.36))), (1.00, at(SU_RISE, (0, 0.42, -0.20))),
    (1.25, at(S_READY, (0, 0.42, -0.02)))])

# ---- 短剣のスキル(Tool_R の向き = 刃の先)
D_READY = spec(J(CROUCH, {'Torso': rots(('z', -10)), 'Arm_R': rots(('x', 30), ('y', -10)), 'Hand_R': rots(('x', 40)),
                          'Arm_L': rots(('x', 30), ('y', 14)), 'Hand_L': rots(('x', 30))}), rots(('x', 20)))
SS_LOW = spec(J(DEEP, {'Torso': rots(('x', -28)), 'Chest': rots(('x', -10)), 'Head': rots(('x', 24)),
                       'Arm_R': rots(('x', -10), ('y', -20)), 'Hand_R': rots(('x', 30)),
                       'Arm_L': rots(('x', 50), ('y', 10)), 'Hand_L': rots(('x', 30))}), rots(('x', -10)))
SS_STAB = spec(J(LUNGE, {'Torso': rots(('x', -16), ('z', 10)), 'Chest': rots(('x', -10), ('z', 12)), 'Head': rots(('x', 10), ('z', -10)),
                         'Arm_R': rots(('x', 100), ('y', 6)), 'Hand_R': rots(('x', 0)),
                         'Arm_L': rots(('x', -30), ('y', 20)), 'Hand_L': rots(('x', 20))}), rots(('x', 14)))
SS_BACK = spec(J(CROUCH, {'Torso': rots(('x', -8)), 'Arm_R': rots(('x', 50), ('y', -10)), 'Hand_R': rots(('x', 30)),
                          'Arm_L': rots(('x', 30), ('y', 14)), 'Hand_L': rots(('x', 30))}), rots(('x', 20)))
MOTIONS['biped/skill/shadow_step'] = dict(kind='skill', grade='heavy', transition=0.1, antic=0.1, pre_delay=0.2, contact=0.25, recovery=0.6, frames=[
    (0.00, at(D_READY, (0, 0, -0.04))), (0.10, at(SS_LOW, (0, 0.0, -0.14))), (0.20, at(SS_LOW, (0, 0.04, -0.12), Arm_R=rots(('x', 40), ('y', -10)))),
    (0.25, at(SS_STAB, (0, 0.08, -0.10))), (0.40, at(SS_STAB, (0, 0.08, -0.10))), (0.60, at(SS_BACK, (0, 0.10, -0.06))),
    (0.75, at(SS_BACK, (0, 0.11, -0.18), **DEEP)), (0.90, at(D_READY, (0, 0.12, -0.03)))])

VE_UP = spec(J(CROUCH, {'Torso': rots(('z', -24), ('x', 4)), 'Chest': rots(('z', -26)), 'Head': rots(('z', 20)),
                        'Arm_R': rots(('x', 150), ('y', -40)), 'Hand_R': rots(('x', 30)),
                        'Arm_L': rots(('x', 50), ('y', 20)), 'Hand_L': rots(('x', 30))}), rots(('x', 70), ('z', -40)))
VE_CUT = spec(J(LUNGE, {'Torso': rots(('z', 20), ('x', -12)), 'Chest': rots(('z', 26), ('x', -10)), 'Head': rots(('z', -16)),
                        'Arm_R': rots(('x', 50), ('z', 50)), 'Hand_R': rots(('z', 20)),
                        'Arm_L': rots(('x', -20), ('y', 30)), 'Hand_L': rots(('x', 20))}), rots(('x', -30), ('z', 70)))
MOTIONS['biped/skill/venom_edge'] = dict(kind='skill', grade='heavy', transition=0.1, antic=0.25, pre_delay=0.25, contact=0.3, recovery=0.65, frames=[
    (0.00, at(D_READY, (0, 0, -0.04))), (0.15, at(VE_UP, (0, 0, -0.05))), (0.25, at(VE_UP, (0, 0, -0.06), Arm_R=rots(('x', 156), ('y', -42)))),
    (0.30, at(VE_CUT, (0, 0.06, -0.12))), (0.45, at(VE_CUT, (0, 0.06, -0.12))), (0.65, at(SS_BACK, (0, 0.08, -0.08))),
    (0.75, at(SS_BACK, (0, 0.10, -0.18), **DEEP)), (0.95, at(D_READY, (0, 0.12, -0.03)))])

AU_IAI = spec(J(DEEP, {'Torso': rots(('x', -16), ('z', 20)), 'Chest': rots(('x', -10), ('z', 16)), 'Head': rots(('z', -16)),
                       'Arm_R': rots(('x', 40), ('y', 30), ('z', 30)), 'Hand_R': rots(('x', 20)),
                       'Arm_L': rots(('x', 20), ('y', 20)), 'Hand_L': rots(('x', 30))}), rots(('z', 160), ('x', -10)))
AU_CUT = spec(J(STRIDE, {'Torso': rots(('z', -30), ('x', -14)), 'Chest': rots(('z', -36)), 'Head': rots(('z', 24)),
                         'Arm_R': rots(('x', 80), ('y', -70)), 'Hand_R': rots(('z', -20)),
                         'Arm_L': rots(('x', -30), ('y', 30)), 'Hand_L': rots(('x', 20))}), rots(('z', -110), ('x', 6)))
MOTIONS['biped/skill/assassin_ultimate'] = dict(kind='skill', grade='ultimate', transition=0.15, antic=0.45, pre_delay=0.7, contact=0.8, recovery=1.3, frames=[
    (0.00, at(D_READY, (0, 0, -0.03))), (0.20, at(AU_IAI, (0, 0, -0.12))), (0.45, at(AU_IAI, (0, 0, -0.14))),
    (0.65, at(AU_IAI, (0, 0.03, -0.15), Torso=rots(('x', -18), ('z', 26)))), (0.70, at(AU_IAI, (0, 0.05, -0.15), Torso=rots(('x', -20), ('z', 28)))),
    (0.75, at(AU_CUT, (0, 4.50, -0.13))), (0.80, at(AU_CUT, (0, 7.82, -0.13))), (1.10, at(AU_CUT, (0, 7.82, -0.12))),
    (1.30, at(AU_IAI, (0, 7.82, -0.08), **CROUCH)), (1.40, at(D_READY, (0, 7.82, -0.03)))])

# ---- 槍のスキル(Tool_R の向き = 穂先)
SP_READY = spec(J(CROUCH, {'Torso': rots(('z', -16)), 'Arm_R': rots(('x', 20), ('y', -10)), 'Hand_R': rots(('x', 50)),
                           'Arm_L': rots(('x', 56), ('y', 16)), 'Hand_L': rots(('x', 30))}), rots(('x', 30)))
SP_PULL = spec(J(DEEP, {'Torso': rots(('z', -30), ('x', 6)), 'Chest': rots(('z', -24)), 'Head': rots(('z', 26)),
                        'Arm_R': rots(('x', -20), ('y', -20)), 'Hand_R': rots(('x', 70)),
                        'Arm_L': rots(('x', 40), ('y', 10)), 'Hand_L': rots(('x', 30))}), rots(('x', 8)))
SP_THRUST = spec(J(STRIDE, {'Torso': rots(('z', 6), ('x', -16)), 'Chest': rots(('z', 10), ('x', -12)), 'Head': rots(('x', 10), ('z', -6)),
                            'Arm_R': rots(('x', 88), ('y', -2)), 'Hand_R': rots(('x', 0)),
                            'Arm_L': rots(('x', 82), ('y', -4)), 'Hand_L': rots(('x', 0))}), rots(('x', 2)))
MOTIONS['biped/skill/spear_pierce'] = dict(kind='skill', grade='heavy', transition=0.1, antic=0.25, pre_delay=0.3, contact=0.4, recovery=0.75, frames=[
    (0.00, at(SP_READY, (0, 0, -0.04))), (0.15, at(SP_PULL, (0, 0.06, -0.12))), (0.25, at(SP_PULL, (0, 0.06, -0.13))),
    (0.30, at(SP_PULL, (0, 0.60, -0.10))), (0.35, at(SP_THRUST, (0, 1.32, -0.06))), (0.40, at(SP_THRUST, (0, 1.75, -0.08))),
    (0.55, at(SP_THRUST, (0, 2.30, -0.07))), (0.75, at(SP_THRUST, (0, 2.72, -0.06))), (0.90, at(SP_READY, (0, 2.83, -0.04))),
    (1.05, at(SP_READY, (0, 2.87, -0.03)))])

# ---- 弓: 溜めの構え(引き切って震える)・強射(大きく放つ)。archer の形
MOTIONS['biped/combat/bow_charge'] = dict(kind='action', grade='heavy', transition=0.15, frames=[
    (t, archer(name='bow_charge@%.2f' % t, nock=B if t == 0 else BOW.DRAW, raise_=0.55 if t == 0 else 1.0, twist=80, lean=10, crouch=0.0 if t < 0.3 else 0.02,
               hand=None if t < 0.3 or round(t / 0.1) % 2 == 0 else (-0.004, -0.004, 0.0)))
    for t in [0.0, 0.3] + [round(0.4 + 0.1 * i, 2) for i in range(12)]])
MOTIONS['biped/combat/bow_heavy'] = dict(kind='shot', grade='heavy', transition=0.05, antic=0.0, pre_delay=0.05, contact=0.1, recovery=0.35, frames=[
    (0.00, archer(name='bow_heavy@0', nock=BOW.DRAW, twist=80, lean=10, crouch=0.03, legs=HEAVY_LEGS)),
    (0.05, archer(name='bow_heavy@1', nock=BOW.DRAW, twist=80, lean=10, crouch=0.03, legs=HEAVY_LEGS, hand=(-0.012, -0.012, 0.0))),
    (0.10, archer(name='bow_heavy@2', hand=(-0.16, -0.36, 0.10), push=0.06, tip=26, twist=84, lean=10, crouch=0.03, back=0.04, legs=HEAVY_LEGS)),
    (0.20, archer(name='bow_heavy@3', hand=(-0.17, -0.38, 0.11), push=0.06, tip=30, twist=84, lean=10, crouch=0.02, back=0.06, legs=HEAVY_LEGS)),
    (0.35, archer(name='bow_heavy@4', nock=B, raise_=0.8, tip=8, back=0.06))])


EF_MOTIONS = {
    'biped/combat/sword_combo1': dict(source='epicfight:biped/combat/sword_auto1', kind='attack', grade='light', transition=0.1,
                                      antic=0.0, pre_delay=0.0, contact=0.1, recovery=0.4, total=0.6, windup_speed=SNAP),
    'biped/combat/sword_combo2': dict(source='epicfight:biped/combat/sword_auto2', kind='attack', grade='light', transition=0.1,
                                      antic=0.05, pre_delay=0.05, contact=0.15, recovery=0.4, total=0.6, windup_speed=SNAP),
    'biped/combat/sword_combo3': dict(source='epicfight:biped/combat/sword_auto3', kind='attack', grade='light', transition=0.1,
                                      antic=0.05, pre_delay=0.05, contact=0.15, recovery=0.6, total=0.6, windup_speed=SNAP),
    'biped/combat/sword_dash': dict(source='epicfight:biped/combat/sword_dash', kind='attack', grade='light', transition=0.1,
                                    antic=0.1, pre_delay=0.15, contact=0.25, recovery=0.6, total=0.6, windup_speed=SNAP),
    'biped/combat/sword_air': dict(source='epicfight:biped/combat/sword_airslash', kind='attack', grade='light', transition=0.1,
                                   antic=0.15, pre_delay=0.15, contact=0.26, recovery=0.5, total=0.6167, windup_speed=SNAP),
    # 剣の強攻撃: 剣の固有技 Sweeping Edge(溜めの構え sword_charge は自作のまま)
    'biped/combat/sword_heavy': dict(source='epicfight:biped/skill/sweeping_edge', kind='attack', grade='heavy', transition=0.1,
                                     antic=0.0, pre_delay=0.15, contact=0.3, recovery=0.8, total=1.0),
    # 槍(P2b)。時刻は Epic Fight 21.17.3.1 の gameasset/Animations(javap で確認)。3 段目は片手槍の突き、強攻撃は Grasping Spire の 2 撃目(突いて跳ね上げる)
    'biped/combat/spear_combo1': dict(source='epicfight:biped/combat/spear_twohand_auto1', kind='attack', grade='light', transition=0.1,
                                      antic=0.2, pre_delay=0.2, contact=0.3, recovery=0.45, total=1.0667, windup_speed=SNAP_SPEAR),
    'biped/combat/spear_combo2': dict(source='epicfight:biped/combat/spear_twohand_auto2', kind='attack', grade='light', transition=0.1,
                                      antic=0.2, pre_delay=0.2, contact=0.3, recovery=0.7, total=1.05, windup_speed=SNAP_SPEAR),
    # 3 段目の突きは、構えから突くまで(当たりの始まりまで)を 2 倍の速さで流す(依頼者の指示 2026-11-13: 突きが遅い)。時刻は動きの時間のまま
    'biped/combat/spear_combo3': dict(source='epicfight:biped/combat/spear_onehand_auto', kind='attack', grade='light', transition=0.1,
                                      antic=0.35, pre_delay=0.35, contact=0.45, recovery=0.75, total=1.1667, windup_speed=2.0),
    'biped/combat/spear_dash': dict(source='epicfight:biped/combat/spear_dash', kind='attack', grade='light', transition=0.1,
                                    antic=0.25, pre_delay=0.3, contact=0.4, recovery=0.8, total=1.25, windup_speed=SNAP_SPEAR),
    'biped/combat/spear_air': dict(source='epicfight:biped/combat/spear_twohand_airslash', kind='attack', grade='light', transition=0.1,
                                   antic=0.25, pre_delay=0.25, contact=0.36, recovery=0.6, total=0.7, windup_speed=SNAP_SPEAR),
    'biped/combat/spear_heavy': dict(source='epicfight:biped/skill/grasping_spire_second', kind='attack', grade='heavy', transition=0.1,
                                     antic=0.0, pre_delay=0.5, contact=0.6, recovery=0.95, total=1.35),
    # 短剣(P2b)。時刻は Epic Fight の gameasset/Animations。強攻撃は Eviscerate の 1 撃目(踏み込み斬り)
    'biped/combat/dagger_combo1': dict(source='epicfight:biped/combat/dagger_auto1', kind='attack', grade='light', transition=0.05,
                                       antic=0.05, pre_delay=0.05, contact=0.15, recovery=0.25, total=0.65, windup_speed=SNAP),
    'biped/combat/dagger_combo2': dict(source='epicfight:biped/combat/dagger_auto2', kind='attack', grade='light', transition=0.05,
                                       antic=0.0, pre_delay=0.0, contact=0.1, recovery=0.25, total=0.65, windup_speed=SNAP),
    'biped/combat/dagger_combo3': dict(source='epicfight:biped/combat/dagger_auto3', kind='attack', grade='light', transition=0.05,
                                       antic=0.2, pre_delay=0.2, contact=0.25, recovery=0.4, total=1.1, windup_speed=SNAP),
    'biped/combat/dagger_dash': dict(source='epicfight:biped/combat/dagger_dash', kind='attack', grade='light', transition=0.05,
                                     antic=0.1, pre_delay=0.2, contact=0.25, recovery=0.6, total=1.1, windup_speed=SNAP),
    'biped/combat/dagger_air': dict(source='epicfight:biped/combat/dagger_airslash', kind='attack', grade='light', transition=0.1,
                                    antic=0.15, pre_delay=0.15, contact=0.26, recovery=0.45, total=0.5667, windup_speed=SNAP),
    'biped/combat/dagger_heavy': dict(source='epicfight:biped/skill/eviscerate_first', kind='attack', grade='heavy', transition=0.08,
                                      antic=0.0, pre_delay=0.05, contact=0.15, recovery=0.45, total=0.45),
    # 杖の通常攻撃(打撃): 三叉の棒術の 3 段(依頼者の指示 2026-11-13)・長剣のダッシュ・空中
    'biped/combat/staff_combo1': dict(source='epicfight:biped/combat/trident_auto1', kind='attack', grade='light', transition=0.3,
                                      antic=0.05, pre_delay=0.05, contact=0.16, recovery=0.45, total=0.9, windup_speed=SNAP),
    'biped/combat/staff_combo2': dict(source='epicfight:biped/combat/trident_auto2', kind='attack', grade='light', transition=0.05,
                                      antic=0.25, pre_delay=0.25, contact=0.36, recovery=0.55, total=0.9, windup_speed=SNAP),
    'biped/combat/staff_combo3': dict(source='epicfight:biped/combat/trident_auto3', kind='attack', grade='light', transition=0.2,
                                      antic=0.3, pre_delay=0.3, contact=0.46, recovery=0.9, total=0.9, windup_speed=SNAP),
    'biped/combat/staff_dash': dict(source='epicfight:biped/combat/longsword_dash', kind='attack', grade='light', transition=0.1,
                                    antic=0.1, pre_delay=0.25, contact=0.4, recovery=0.75, total=1.35, windup_speed=SNAP),
    'biped/combat/staff_air': dict(source='epicfight:biped/combat/longsword_airslash', kind='attack', grade='light', transition=0.1,
                                   antic=0.3, pre_delay=0.3, contact=0.41, recovery=0.5, total=0.7, windup_speed=SNAP),
}

# 武器軌跡(Epic Fight の swing_trail)。動きの補助ファイル animations/<場所>/data/<名前>.json に、帯を出す時刻だけを書く。
# 帯の色・根元と先端・長さは、持っている武器の見た目の設定(assets/mmmo/item_skins/<アイテム>.json、tools/gen_items.py)が決める。
# 見た目の設定に trail が無い武器(杖など)では出ない。時刻は「当たりの始まりの 1 コマ前 〜 当たりの終わり」(振りの速い所だけに帯を出す)。
TRAIL_LEAD = 0.05


def write_trail(name, m):
    d, base = os.path.split(name)
    start = round(max(0.0, m['pre_delay'] - TRAIL_LEAD), 2)
    path = os.path.join(ASSETS, 'animations', d, 'data', base + '.json')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        # 帯を出す手(既定は右手。二刀の新しい 4 連は振る手: trail_hands。2026-12-02)
        hands = m.get('trail_hands', ['R'])
        json.dump({'trail_effects': [{'start_time': start, 'end_time': m['contact'], 'joint': 'Tool_' + s, 'item_skin_hand': 'main_hand' if s == 'R' else 'off_hand'}
                                     for s in hands]}, f, indent=2)
        f.write('\n')


def copy_skill_icon(path):
    """本作のドッジスキル(mmmo:step)の印。Epic Fight の同じ技の印をそのまま使う(許諾: README の権利表記)。"""
    import zipfile
    from ef_rig import find_ef_jar
    out = os.path.join(ROOT, 'src/main/resources/assets/mmmo/textures/gui/skills', path + '.png')
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with zipfile.ZipFile(find_ef_jar()) as z, open(out, 'wb') as f:
        f.write(z.read('assets/epicfight/textures/gui/skills/%s.png' % path))


# 動いて進む距離の倍率(Root の水平の移り変わりを、最初のコマからの差で伸ばす)。ドッジは 1.2 倍(依頼者の指示 2026-11-17「移動距離少し上げて」。私の判断の初期値)
ROOT_STRETCH = {'biped/skill/step_forward': 1.2, 'biped/skill/step_backward': 1.2}


def stretch_root(path, k):
    with open(path, encoding='utf-8') as f:
        d = json.load(f)
    for j in d['animation']:
        if j['name'] != 'Root':
            continue
        x0, y0 = j['transform'][0][3], j['transform'][0][7]
        for t in j['transform']:
            t[3] = round(x0 + (t[3] - x0) * k, 6)
            t[7] = round(y0 + (t[7] - y0) * k, 6)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(d, f, separators=(',', ':'))


def main():
    table = []
    for name, m in MOTIONS.items():
        frames = m['frames']
        total = frames[-1][0]
        assert abs(total / 0.05 - round(total / 0.05)) < 1e-6, '%s: 長さ %s は 0.05 の倍数にする' % (name, total)
        if 'order' in m:
            R.write(frames, m['order'], os.path.join(ASSETS, 'animations', name + '.json'))
            if name in ROOT_STRETCH:
                stretch_root(os.path.join(ASSETS, 'animations', name + '.json'), ROOT_STRETCH[name])
        else:
            for t, _ in frames:
                assert abs(t / 0.05 - round(t / 0.05)) < 1e-6, '%s: キーの時刻 %s は 0.05 の倍数にする' % (name, t)
            write_anim(rig, frames, os.path.join(ASSETS, 'animations', name + '.json'))
        row = {'name': name, 'kind': m['kind'], 'grade': m['grade'], 'transition': m['transition'], 'total': total}
        if 'hand' in m:
            row['hand'] = m['hand']   # 二刀流の当てる手(2026-11-17)
        if 'hits' in m:
            row['hits'] = m['hits']   # 連撃の当たりの時刻(2026-11-20。剣の頂点)
        if 'knock' in m:
            row['knock'] = m['knock']   # 当てた相手の吹き飛ばしの強さ(2026-12-02。二刀の新しい 4 連の締め)
        marks = {}
        if m['kind'] in ('attack', 'shot', 'skill'):
            assert 0 <= m['antic'] <= m['pre_delay'] < m['contact'] <= m['recovery'] <= total, name + ': 時刻の順が崩れている'
            for k in ('antic', 'pre_delay', 'contact', 'recovery'):
                row[k] = m[k]
        if 'draw' in m:
            row['draw'] = m['draw']
            marks = {m['pre_delay']: 'HIT>', m['contact']: '>END', m['recovery']: 'FREE'}
        if m['kind'] in ('dodge', 'guard'):
            row['recovery'] = m['lock']
            marks = {m['lock']: 'FREE'}
        if m['kind'] in ('attack', 'skill'):
            write_trail(name, m)
        table.append(row)
        # プレビューは印の時刻と、その間を 0.1 秒ごとのコマ
        if 'order' not in m:
            out = preview(rig, frames, os.path.join(PREVIEW, 'motion_' + name.replace('/', '_') + '.png'), marks=marks, title=name)
            print(name, 'total', total, '(手作り)', out)
            continue
        pf = R.for_preview(frames)
        keep = sorted({round(t, 4) for t in list(marks) + [0.0, total]} | {round(i * 0.1, 4) for i in range(int(total / 0.1) + 1)})
        sel = [f for f in pf if any(abs(f[0] - k) < 1e-6 for k in keep)]
        out = preview(rig, sel, os.path.join(PREVIEW, 'motion_' + name.replace('/', '_') + '.png'), marks=marks, title=name + ' <- epicfight:' + m['base'])
        print(name, 'total', total, 'marks', {k: m.get(k) for k in ('antic', 'pre_delay', 'contact', 'recovery') if k in m}, out)
    for name, m in EF_MOTIONS.items():
        assert name not in MOTIONS, name + ': 自作と Epic Fight の両方にある'
        assert 0 <= m['antic'] <= m['pre_delay'] < m['contact'] <= m['recovery'] <= m['total'], name + ': 時刻の順が崩れている'
        for stale in (os.path.join(ASSETS, 'animations', name + '.json'),
                      os.path.join(ASSETS, 'animations', os.path.dirname(name), 'data', os.path.basename(name) + '.json')):
            if os.path.exists(stale):
                os.remove(stale)
        table.append({'name': name, 'source': m['source'], 'kind': m['kind'], 'grade': m['grade'], 'transition': m['transition'], 'total': m['total'],
                      'antic': m['antic'], 'pre_delay': m['pre_delay'], 'contact': m['contact'], 'recovery': m['recovery']})
        if m.get('windup_speed', 1.0) != 1.0:
            table[-1]['windup_speed'] = m['windup_speed']
        print(name, '<-', m['source'])
    copy_skill_icon('dodge/step')
    with open(os.path.join(ASSETS, 'motions.json'), 'w', encoding='utf-8') as f:
        json.dump({'motions': table}, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('motions.json', len(table))


if __name__ == '__main__':
    main()
