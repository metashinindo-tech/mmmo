"""二刀流(双剣士)の動き。手作り(依頼者の指示 2026-11-17「二刀流のモーションは自作で、SAO の動きを参考にしながら有益な情報を調べて作り込む」)。
gen_player_motions.py が読み込み、同じ表(motions.json)へ書く。Tool_R = 右手の剣、Tool_L = 左手の剣。

調べた事(考え方だけを借りる。動きの写しはしない):
  - SAO の二刀流のソードスキルは連撃の数が売り(16 連撃・27 連撃)。左右を交互に、途切れずに振り続けるのが見せ場。
    → 通常攻撃は 4 段で左右を交互に、乱舞と奥義は 8 連・16 連の速い連撃にし、最後を左右同時の大きな一撃で締める。
  - 二刀の剣術(二天一流、ボローニャ派の二刀)は、片方で受け・押さえ、もう片方で斬るのが基本。両手を同時に大振りしない。
    → 片手で振る間、もう片手は前で構えて(受けの位置)、体の正面を守る。同時に振るのは交差の一撃と回転だけ。
  - 本作の決まり(KNOWHOW §10.4): 溜めはゆっくり → 振りは 2〜3 コマ → 振り切って一瞬止める(見得)→ ゆっくり戻す。時刻は 0.05 秒の倍数。

向き: yaw(度)= 体の正面からの左右(+ = 左)、pitch(度)= 上下(+ = 上)。reach = 腕の伸び(0〜1)。spin = 体ごとの回転(度、+ = 左回り)。
"""
from ef_rig import rots


def build(rig, MOTIONS):
    """gen_player_motions の骨組み(rig)と表(MOTIONS)を受け取り、二刀流の動きを足す。"""

    CROUCH = {'Thigh_L': rots(('x', 18)), 'Leg_L': rots(('x', -22)), 'Thigh_R': rots(('x', -14)), 'Leg_R': rots(('x', -12))}
    LUNGE = {'Thigh_L': rots(('x', 32)), 'Leg_L': rots(('x', -34)), 'Thigh_R': rots(('x', -24)), 'Leg_R': rots(('x', -8))}
    WIDE = {'Thigh_L': rots(('x', 14), ('y', 10)), 'Leg_L': rots(('x', -20)), 'Thigh_R': rots(('x', -8), ('y', -10)), 'Leg_R': rots(('x', -16))}
    STANCE = {'crouch': CROUCH, 'lunge': LUNGE, 'wide': WIDE}

    def arm(yaw, pitch, reach):
        return rots(('x', 18 + 66 * reach + pitch * 0.45), ('z', yaw * 0.55))

    def D(r, l, twist=0.0, lean=0.0, stance='crouch', root=(0, 0, -0.06), spin=0.0):
        """両手の剣の向きから姿勢を作る。r, l = (yaw, pitch, reach)。"""
        (ry, rp, rr), (ly, lp, lr) = r, l
        spins = {
            'Torso': rots(('z', twist * 0.5), ('x', lean * 0.5)), 'Chest': rots(('z', twist), ('x', lean)), 'Head': rots(('z', -twist * 0.8), ('x', -lean * 0.6)),
            'Arm_R': arm(ry, rp, rr), 'Hand_R': rots(('z', ry * 0.3)),
            'Arm_L': arm(ly, lp, lr), 'Hand_L': rots(('z', ly * 0.3)),
        }
        spins.update(STANCE[stance])
        if spin:
            spins['Root'] = rots(('z', spin))
        local, _w = rig.pose(spins, {'Tool_R': rots(('x', rp), ('z', ry + spin + twist)), 'Tool_L': rots(('x', lp), ('z', ly + spin + twist))},
                               {'Root': root} if root else None)
        return local

    def add(name, kind, grade, keys, marks, transition=0.1, hand=None):
        for t, _ in keys:
            assert abs(t / 0.05 - round(t / 0.05)) < 1e-6, name + ': キーの時刻は 0.05 の倍数'
        m = dict(kind=kind, grade=grade, transition=transition, frames=keys)
        if kind in ('attack', 'skill'):
            m.update(antic=marks[0], pre_delay=marks[1], contact=marks[2], recovery=marks[3])
        if hand:
            m['hand'] = hand
        MOTIONS[name] = m

    # 構え: 右は胸の前で切っ先を前に、左は腰の前で少し低く(受けの位置)。腰を落とす
    READY = D((-10, 10, 0.45), (15, -5, 0.4), twist=-6)

    # ---- 通常攻撃 4 段(左右を交互に。振らない手は前で受けの位置)
    add('biped/combat/dual_combo1', 'attack', 'light', [
        (0.00, READY),
        (0.15, D((-70, 45, 0.5), (20, 0, 0.55), twist=-22)),                       # 右を右上へ引く
        (0.20, D((-10, 10, 0.95), (20, -5, 0.5), twist=0, stance='lunge', root=(0, 0.10, -0.08))),
        (0.25, D((55, -30, 0.8), (25, -5, 0.45), twist=18, stance='lunge', root=(0, 0.16, -0.10))),   # 右の袈裟
        (0.35, D((60, -34, 0.75), (25, -5, 0.45), twist=20, stance='lunge', root=(0, 0.16, -0.10))),  # 見得
        (0.55, READY),
    ], (0.10, 0.20, 0.30, 0.45), hand='right')
    add('biped/combat/dual_combo2', 'attack', 'light', [
        (0.00, D((55, -30, 0.7), (25, -5, 0.45), twist=16, stance='lunge')),
        (0.15, D((-20, 0, 0.55), (75, 40, 0.5), twist=24)),                         # 左を左上へ引き、右は前で受け
        (0.20, D((-20, 0, 0.5), (10, 8, 0.95), twist=0, stance='lunge', root=(0, 0.10, -0.08))),
        (0.25, D((-25, -5, 0.45), (-55, -30, 0.8), twist=-18, stance='lunge', root=(0, 0.16, -0.10))),   # 左の逆袈裟
        (0.35, D((-25, -5, 0.45), (-60, -34, 0.75), twist=-20, stance='lunge', root=(0, 0.16, -0.10))),
        (0.55, READY),
    ], (0.10, 0.20, 0.30, 0.45), hand='left')
    add('biped/combat/dual_combo3', 'attack', 'heavy', [
        (0.00, READY),
        (0.20, D((25, 75, 0.7), (-25, 75, 0.7), lean=8, root=(0, -0.02, -0.02))),     # 両手を頭上で交差
        (0.30, D((0, 30, 0.95), (0, 30, 0.95), lean=-6, stance='lunge', root=(0, 0.14, -0.10))),
        (0.35, D((-35, -40, 0.85), (35, -40, 0.85), lean=-14, stance='lunge', root=(0, 0.22, -0.16))),   # 交差の斬り下ろし
        (0.45, D((-38, -44, 0.8), (38, -44, 0.8), lean=-15, stance='lunge', root=(0, 0.22, -0.17))),
        (0.70, READY),
    ], (0.15, 0.30, 0.40, 0.60), hand='both')
    # 締め: 両手を外へ開いて一回転(4 段の締め)
    spin_keys = [(0.00, READY), (0.20, D((40, 0, 0.5), (60, 0, 0.5), twist=26, stance='wide'))]
    for i, ang in enumerate((-90, -180, -270, -360)):
        spin_keys.append((0.30 + 0.05 * i, D((-90, 0, 1.0), (90, 0, 1.0), stance='wide', spin=ang, root=(0, 0.04 * (i + 1), -0.10))))
    spin_keys += [(0.55, D((-85, -10, 0.95), (85, -10, 0.95), stance='wide', root=(0, 0.18, -0.12))),
                  (0.85, READY)]
    add('biped/combat/dual_combo4', 'attack', 'heavy', spin_keys, (0.15, 0.30, 0.50, 0.70), hand='both')

    # ---- スキル
    # 交差斬り: 左の腰で両手を重ねて溜め、踏み込みながら外へ開いて X を描く
    add('biped/skill/dual_cross', 'skill', 'heavy', [
        (0.00, READY),
        (0.25, D((60, -20, 0.55), (75, -10, 0.55), twist=30, stance='crouch', root=(0, -0.04, -0.12))),
        (0.35, D((10, 10, 0.95), (20, 20, 0.95), twist=6, stance='lunge', root=(0, 0.35, -0.12))),
        (0.40, D((-70, 35, 0.9), (70, -35, 0.9), twist=-4, stance='lunge', root=(0, 0.55, -0.12))),
        (0.55, D((-75, 38, 0.85), (75, -38, 0.85), twist=-4, stance='lunge', root=(0, 0.55, -0.13))),
        (0.85, READY),
    ], (0.20, 0.35, 0.45, 0.70))

    def strokes(seq, t0, dt):
        """左右交互の連撃のキー。seq = [(手, (yaw, pitch) 始め, (yaw, pitch) 終わり)]。振らない手は前で受け。"""
        keys, t = [], t0
        rest_r, rest_l = (-15, 5, 0.55), (15, 0, 0.55)
        for i, (hand, a, b) in enumerate(seq):
            step = (0, 0.03 * i, -0.10)
            if hand == 'R':
                keys.append((round(t, 2), D((a[0], a[1], 0.6), rest_l, twist=a[0] * 0.3, stance='lunge', root=step)))
                keys.append((round(t + dt, 2), D((b[0], b[1], 0.9), rest_l, twist=b[0] * 0.3, stance='lunge', root=step)))
            else:
                keys.append((round(t, 2), D(rest_r, (a[0], a[1], 0.6), twist=a[0] * 0.3, stance='lunge', root=step)))
                keys.append((round(t + dt, 2), D(rest_r, (b[0], b[1], 0.9), twist=b[0] * 0.3, stance='lunge', root=step)))
            t += 2 * dt
        return keys, t

    # 乱舞: 8 連撃(左右交互・向きを毎回変える)
    seq8 = [('R', (-60, 40), (50, -30)), ('L', (60, 40), (-50, -30)), ('R', (-70, -10), (60, 10)), ('L', (70, -10), (-60, 10)),
            ('R', (40, -35), (-50, 45)), ('L', (-40, -35), (50, 45)), ('R', (-55, 30), (55, -30)), ('L', (55, 30), (-55, -30))]
    keys, t = strokes(seq8, 0.20, 0.05)
    add('biped/skill/dual_flurry', 'skill', 'heavy', [(0.00, READY), (0.15, D((-50, 30, 0.5), (50, 30, 0.5), twist=0))] + keys
        + [(round(t + 0.05, 2), D((-60, -35, 0.85), (60, -35, 0.85), stance='lunge', root=(0, 0.26, -0.12))), (round(t + 0.35, 2), READY)],
        (0.15, 0.20, round(t, 2), round(t + 0.25, 2)))

    # 円舞二連: 踏み込んで回転を 2 度(1 度目は水平、2 度目は斜めに下ろす)
    keys = [(0.00, READY), (0.15, D((40, 0, 0.5), (60, 0, 0.5), twist=26, stance='crouch', root=(0, -0.04, -0.10)))]
    for i, ang in enumerate((-90, -180, -270, -360, -450, -540, -630, -720)):
        pitch = 0 if i < 4 else -25
        keys.append((0.25 + 0.05 * i, D((-90, pitch, 1.0), (90, -pitch, 1.0), stance='wide', spin=ang, root=(0, 0.08 * (i + 1), -0.10))))
    keys += [(0.70, D((-80, -30, 0.95), (80, -30, 0.95), stance='lunge', root=(0, 0.70, -0.14))), (1.00, READY)]
    add('biped/skill/dual_circular', 'skill', 'heavy', keys, (0.10, 0.25, 0.65, 0.85))

    # 奥義「千刃」: 16 連撃(だんだん速く)→ 両手を引き絞って同時の突き
    seq16 = [(('R', 'L')[i % 2], ((-60 if i % 2 == 0 else 60) + (i % 3) * 10, 35 - (i % 4) * 20), ((55 if i % 2 == 0 else -55) - (i % 3) * 10, -30 + (i % 4) * 18))
             for i in range(16)]
    first, t = strokes(seq16[:8], 0.40, 0.05)
    second, t = strokes(seq16[8:], t, 0.05)
    finish = [
        (round(t + 0.10, 2), D((-20, 5, 0.3), (20, 5, 0.3), twist=0, stance='crouch', root=(0, 0.2, -0.14))),     # 引き絞る
        (round(t + 0.20, 2), D((-4, 0, 1.0), (4, 0, 1.0), lean=-10, stance='lunge', root=(0, 0.75, -0.16))),     # 同時の突き
        (round(t + 0.40, 2), D((-6, -2, 1.0), (6, -2, 1.0), lean=-11, stance='lunge', root=(0, 0.78, -0.17))),
        (round(t + 0.80, 2), READY),
    ]
    add('biped/skill/dual_ultimate', 'skill', 'ultimate',
        [(0.00, READY), (0.30, D((-80, 60, 0.4), (80, 60, 0.4), lean=10, root=(0, -0.05, -0.04)))] + first + second + finish,
        (0.30, 0.40, round(t + 0.25, 2), round(t + 0.60, 2)), transition=0.15)
