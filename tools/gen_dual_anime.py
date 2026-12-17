"""二刀の通常攻撃の新しい 4 連(依頼者の指示書「二刀流 通常コンボ(4連)モーション指示」2026-12-02)。
前の 4 連(biped/combat/dual_combo1〜4、tools/gen_theory_motions.py)は消さずに残す(依頼者の指示)。新しい方は biped/combat/dual_slash1〜4。

方針(指示書): アニメ調の誇張。「溜め → 一瞬で振り抜く → 決めポーズで止める」の緩急。振る途中は速く、ポーズは止める。毎撃で足と腰から動かす。発光・色替えなし。
  1 撃目: 右の袈裟斬り(右上 → 左下)。左足で踏み込む。左剣は遅れて右腰の後ろへ引き、2 撃目の予備にする
  2 撃目: 左の逆袈裟(左下 → 右上)。右腰の後ろの左剣を体の前で小さく回して左下へ落とし(依頼者の選択 2026-12-02)、
          右足で踏み込みながら右肩の上まで斬り上げる。1 撃目より高く終える。右剣は下段へ
  3 撃目: 両手の X 字斬り。両腕を左右斜め上へ開いて反り、一瞬止めて溜め → 大きく踏み込んで外の上から内の下へ同時に振り下ろし、体の前で交差 → 前傾の低い姿勢で交差のまま止める
  4 撃目: 傾き軸の空中回転斬り。両腕を胸の前へまっすぐ伸ばして 2 本を前へ平行に突き出し、沈む → 跳びながら体の縦軸を左へ 50° 倒す →
          倒した軸のまわりに体ごと 1 回転(上から見て左回り。腕は固定。初めと終わりは遅く中盤が最速)→ 軸を直立へ戻しながら降り、膝を深く曲げて着地 → 低い決めポーズを長めに保つ
時刻(1 tick = 0.05 秒。指示書の表の範囲): 予備・打撃・余韻・硬直。
手と剣の向きは体の向き(足の向き。aim・laim)で書く(胸の向きで書くと、手の遅れの間に胸だけ先に回って剣が暴れる)。止め(ヒットストップ)は当たった時だけ HitStop が入れる(空振りでは止めない: 文書 A2)。
  部位の遅れ(指示書): 胸 +1、上腕 +1〜2、手首・剣 +2〜3 tick(motion_theory の LEAD。振らない手はさらに遅れる)。4 撃目の回転は腕を固定するので遅れなし。
次の段へつなげられる時刻(recovery)は余韻の終わり。被弾側: 3・4 撃目は重い段階(のけぞりが大きい)、4 撃目は吹き飛ばし(表の knock)。
数値(角度・距離)は私の判断の初期値。誇張の上限は gen_theory_motions.LIM(全部の動きで共有。文書 D5)。
跳びは見た目だけ(体は地面に残る。Epic Fight の MOVE_VERTICAL を使わない)。
"""
import motion_theory as M
from gen_theory_motions import LIM

KNOCK_FINISH = 1.2   # 4 撃目の吹き飛ばしの強さ(バニラの knockback の強さ。私の判断の初期値)


def build(rig, MOTIONS):

    def add(name, keys, hits, marks, hand, grade, lead, chain=True, knock=0.0, trail=('R',)):
        for k in keys:   # 誇張の上限(D5)
            v = k[1]
            assert abs(v.get('chest', 0)) <= LIM['chest'] and abs(v.get('hip', 0)) <= LIM['hip'] and abs(v.get('lean', 0)) <= LIM['lean'], name + ': 誇張の上限を超えた'
            assert -LIM['sink'] - 1e-9 <= v.get('z', 0) <= LIM['jump'] + 1e-9, name + ': 沈み・跳びの上限を超えた'
        if chain:
            M.check_chain(keys, hits, lead)
        frames = M.motion(rig, keys, lead)
        total = frames[-1][0]
        m = dict(kind='attack', grade=grade, transition=0.1, frames=frames, antic=marks[0], pre_delay=marks[1], contact=marks[2], recovery=marks[3],
                 hand=hand, trail_hands=list(trail))
        if knock:
            m['knock'] = knock
        assert m['recovery'] <= total, name
        MOTIONS[name] = m

    # 構え(前の 4 連と同じ二刀の構え): 右は前で切っ先を上げ、左は低く受けの位置。腰を落とす
    DU = dict(x=0, y=0, z=-0.06, spin=0, tilt=0, aim=1, laim=1, hip=0, lean=4, chest=0, clean=0, side=0, hy=0, hp=0,
              lf_x=-0.15, lf_y=0.12, rf_x=0.15, rf_y=-0.12, lf_z=0, rf_z=0,
              r_yaw=0, r_pit=-25, r_ext=0.8, r_elb=0, rs_yaw=10, rs_pit=25,
              l_yaw=0, l_pit=-45, l_ext=0.75, l_elb=0, ls_yaw=-20, ls_pit=5, l_shaft=0)

    def P(*parts, **kw):
        out = dict(DU)
        for p in parts:
            out.update(p)
        out.update(kw)
        return out

    def at(pose, **kw):
        out = dict(pose)
        out.update(kw)
        return out

    def carry(pose):
        """前の段の終わりの姿勢を、次の段の始まりへ(体は前の段の踏み込みのぶん進んでいるので、体の前後を 0 に戻し、足は体からの位置のまま)。"""
        dy = pose['y']
        return at(pose, y=0.0, lf_y=pose['lf_y'] - dy, rf_y=pose['rf_y'] - dy)

    def rest_at(y, **kw):
        """踏み込んだ先で構えに戻る(体を戻さない: 体の前後の移り変わりが体ごとの移動になるため)。"""
        return P(y=y, lf_y=DU['lf_y'] + y, rf_y=DU['rf_y'] + y, **kw)

    # ================================================================== 1〜3 撃目(2026-12-02 作り直し)
    # 依頼者「これなら前の方が良かったな、1 2 3 撃目をもっとアニメ風にして」: 姿勢は前の 4 連と同じく Epic Fight の姿勢を部品にし(tools/pose_remix.py)、
    # アニメ風の誇張は「溜めを姿勢の先まで引く(溜めの姿勢を振り切りから遠ざける向きへ外挿)→ 2 tick で振り抜き、振り切りの先まで行く → 決めの姿勢でほぼ止める」で出す。
    # 踏み込みは前の 4 連より大きい。数値は私の判断の初期値。
    import pose_remix as X
    PX = X.place
    REST = X.kp('living/hold_dual', 0.0)
    A1w, A1 = X.kp('combat/sword_dual_auto1', 0.05), X.kp('combat/sword_dual_auto1', 0.25)   # 右: 担いで → 左下へ振り切り
    M1 = X.mirrored(A1)                                                                       # 写し: 左剣が右下(右腰の後ろ)
    M1w = X.mirrored(A1w)
    U0, U1 = X.kp('combat/sword_auto3', 0.05, mirror=True), X.kp('combat/sword_auto3', 0.15, mirror=True)   # 写し: 左で左下 → 右上へ斬り上げ
    LOWR = X.kp('combat/dagger_dual_auto3', 0.9)                                              # 右剣を前の下段へ
    Xw = X.mix(A1w, right=A1w, left=M1w, body=X.blend(A1w, M1w, 0.5), legs=REST)              # 2 本を左右の肩の上へ(前の 3 段目と同じ作り)
    Xs = X.mix(A1, right=A1, left=M1, body=X.blend(A1, M1, 0.5), legs=REST)                    # 外の上から内の下へ交差
    WIND, OVER = 1.3, 1.12   # 溜めの外挿(振り切りから遠ざける)、振り切りの先
    # 部位の遅れ(指示書: 胸 +1、上腕 +1〜2、手首・剣 +2〜3 tick)。脚は腰より遅らせ、踏み込みの着地を剣の頂点に近づける(文書 B4)
    # 体の前への移り(踏み込み)は腰の向きと別に、剣の半 tick 前(move_lead)
    LEADX = {'Root': 0.10, 'Torso': 0.10, 'Thigh': 0.05, 'Leg': 0.05, 'Knee': 0.05, 'Chest': 0.05, 'Head': 0.05, 'Shoulder': 0.05,
             'Arm': 0.025, 'Hand': 0.0125, 'Elbow': 0.0125, 'Tool': 0.0}

    def addx(name, keys, marks, hand, grade, trail):
        frames = X.sequence(keys, lead=LEADX, move_lead=0.025)
        m = dict(kind='attack', grade=grade, transition=0.1, frames=frames, antic=marks[0], pre_delay=marks[1], contact=marks[2], recovery=marks[3],
                 hand=hand, trail_hands=list(trail))
        assert m['recovery'] <= frames[-1][0], name
        MOTIONS[name] = m

    # 1 撃目: 右・袈裟斬り(右上 → 左下)。予備 3・打撃 2・余韻 3・硬直 5 tick
    #   予備: 右剣を担いだ姿勢のさらに先まで引き(上体も右へ)、沈む。左剣は構えのまま前
    #   打撃: 左足で大きく踏み込み、振り切りの先まで。左剣は遅れて右腰の後ろへ(2 撃目の予備)
    W1 = PX(X.mix(X.blend(A1, A1w, WIND), left=REST), (0, -0.06, -0.06))
    S1 = PX(X.mix(X.blend(A1w, A1, 1.06), left=X.blend(REST, M1, 0.5)), (0, 0.40, -0.04))
    F1r = X.mix(X.blend(A1w, A1, 1.08), left=M1)
    F1 = PX(F1r, (0, 0.42, -0.05))
    addx('biped/combat/dual_slash1', [(0.00, REST), (0.15, W1), (0.25, S1, 'in'), (0.40, F1, 'out'), (0.65, PX(REST, (0, 0.42, 0)))],
         (0.05, 0.15, 0.30, 0.40), 'right', 'light', ('R',))

    # 2 撃目: 左・逆袈裟(左下 → 右上)。予備 1(右腰の後ろから体の前を回して左下へ)・打撃 2・余韻 3・硬直 5 tick
    #   右剣は下段へ下げる。1 撃目より高く終える。右足で踏み込む
    S2_0 = PX(F1r, (0, 0, -0.05))   # 次の段は踏み込んだ先から(体の前後は 0)
    W2 = PX(X.mix(X.blend(U1, U0, 1.15), right=LOWR), (0, 0.02, -0.10))
    S2 = PX(X.mix(X.blend(U0, U1, OVER), right=LOWR), (0, 0.38, 0.0))
    F2r = X.mix(X.blend(U0, U1, OVER + 0.04), right=LOWR)
    F2 = PX(F2r, (0, 0.40, 0.01))
    addx('biped/combat/dual_slash2', [(0.00, S2_0), (0.05, W2, 'lin'), (0.15, S2, 'in'), (0.30, F2, 'out'), (0.55, PX(REST, (0, 0.40, 0)))],
         (0.0, 0.05, 0.20, 0.30), 'left', 'light', ('L',))

    # 3 撃目: 両手・X 字斬り。予備 4(左右斜め上へ大きく開いて反る。最後の 1 tick は止めて溜め)・打撃 2・余韻 3・硬直 6 tick
    S3_0 = PX(F2r, (0, 0, 0.01))
    W3 = PX(X.blend(Xs, Xw, 1.15), (0, -0.06, 0.02))   # 3 撃目の溜めは浅め(深くすると 2 本が真後ろへ寝て、斜め上へ開いた形にならない)
    W3h = PX(X.blend(Xs, Xw, 1.2), (0, -0.07, 0.03))
    S3 = PX(X.blend(Xw, Xs, 1.0), (0, 0.48, -0.06))
    F3 = PX(X.blend(Xw, Xs, 1.03), (0, 0.50, -0.07))
    addx('biped/combat/dual_slash3', [(0.00, S3_0), (0.15, W3), (0.20, W3h), (0.30, S3, 'in'), (0.45, F3, 'out'), (0.75, PX(REST, (0, 0.50, 0)))],
         (0.15, 0.20, 0.35, 0.45), 'both', 'heavy', ('R', 'L'))

    # ------------------------------------------------------------------ 4 撃目: 傾き軸の空中回転斬り(フィニッシュ。系統 5 の例外使用)
    # 予備 5・跳躍と傾け 3・回転 6・着地 3・止め 5・硬直 9 tick。回転中は腕を固定(部位の遅れなし)
    S4_0 = P()   # 3 撃目は Epic Fight の姿勢で作るので、始まりは構え(つなぎは 0.1 秒の移り変わり)
    FRONT = dict(r_yaw=0, r_pit=-2, r_ext=1.0, r_elb=0, rs_yaw=0, rs_pit=0,
                 l_yaw=0, l_pit=-2, l_ext=1.0, l_elb=0, ls_yaw=0, ls_pit=0)        # 両腕を胸の前へまっすぐ、2 本を前へ平行に
    W4 = at(S4_0, **FRONT, z=-0.26, hip=0, chest=0, lean=6, clean=0, lf_x=-0.14, lf_y=0.06, rf_x=0.14, rf_y=-0.06)   # 腰を落として沈む
    TUCK = 0.20
    J4 = at(W4, z=0.45, tilt=50, lean=0, lf_z=0.45 + TUCK, rf_z=0.45 + TUCK)       # 跳びながら縦軸を左へ 50° 倒す
    R4 = at(J4, spin=360)                                                         # 倒した軸のまわりに 1 回転(上から見て左回り)
    LOW = dict(r_yaw=-65, r_pit=-35, r_ext=0.95, r_elb=0, rs_yaw=-115, rs_pit=-20,
               l_yaw=65, l_pit=-35, l_ext=0.95, l_elb=0, ls_yaw=115, ls_pit=-20)   # 決め: 2 本を低く左右後ろへ
    L4 = at(R4, **LOW, z=-0.26, tilt=0, lean=20, hp=12, lf_z=0, rf_z=0, lf_x=-0.26, lf_y=0.16, rf_x=0.26, rf_y=-0.16)   # 膝を深く曲げて着地
    H4 = at(L4, z=-0.27, lean=21, rs_pit=-22, ls_pit=-22)
    ZERO = {g: 0.0 for g in M.LEAD}
    add('biped/combat/dual_slash4', [(0.00, S4_0), (0.25, W4), (0.40, J4, 'out'), (0.70, R4, 'io'), (0.85, L4, 'in'), (1.10, H4, 'over'),
                                     (1.55, at(P(spin=360), lf_y=DU['lf_y'], rf_y=DU['rf_y']))],
        [0.55], marks=(0.25, 0.40, 0.75, 1.10), hand='both', grade='heavy', lead=ZERO, chain=False, knock=KNOCK_FINISH, trail=('R', 'L'))
