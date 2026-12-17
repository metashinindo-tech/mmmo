"""剣・二刀・槍・短剣のスキルと二刀の通常攻撃の動き。依頼者の文書「マイクラ戦闘モーション設計理論」(2026-11-19)に従って作り直した
(依頼者の指示 2026-11-20)。道具は tools/motion_theory.py(体幹から末端への時刻のずれ・4 相の補間・脚の逆運動学・刃の向き)。
gen_player_motions.py が最後に読み込み、同じ表(motions.json)へ書く(同じ名前の前の動きは置き換わる)。

数値はすべて文書の【初期値】からの出発点(節8): 打撃 1〜2 tick、余韻(保持)2〜3 tick、収めは次の入力で打ち切る。大技ほど予備と余韻を長く。
誇張の上限(規則 D5。全部の動きで共有。私の判断の初期値): 胸のひねり ±40°、腰 ±35°、前傾 30°、踏み込み 0.55(体の移動)、沈み 0.28、跳び 0.45、保持 0.35 秒。

当てる時刻(hits)は剣が頂点に来る時刻(規則 A・節10「判定が出る tick とアニメの頂点が一致」)。スキルの効果は 1 つ目、連撃の残りは
skill/SkillEffects(範囲の技)と skill/DualBlade(双剣士)が、この時刻の差で当てる。

文書 F(槍と短剣の小技。依頼者の決定 2026-11-20)の当て方:
  貫き突き = 踏み込み長突き(spear_thrust)、薙ぎ払い = 打ち下ろしから跳ね上げ(spear_sweep、2 連)、流星槍 = 連続突き(spear_ultimate、傷は三度目だけ)、
  影走り = すれ違い斬り(dagger_pass)、毒刃 = 逆手の連撃(dagger_reverse、2 連)、影の乱れ斬り = 連続刺突(dagger_stabs、4 連)。
  前の動き spear_pierce・shadow_step・venom_edge は消さずに残す(依頼者の指示 2026-11-20。借りている技はそのまま)。絶影は大技保留で今のまま。
"""
import motion_theory as M

LIM = dict(chest=40, hip=35, lean=30, step=0.55, sink=0.28, jump=0.45, hold=0.35)


def build(rig, MOTIONS):

    def add(name, keys, hits, kind='skill', grade='heavy', marks=None, lead=M.LEAD, hand=None, transition=0.1, chain=True):
        for k in keys:   # 誇張の上限(D5)
            v = k[1]
            assert abs(v.get('chest', 0)) <= LIM['chest'] and abs(v.get('hip', 0)) <= LIM['hip'] and abs(v.get('lean', 0)) <= LIM['lean'], name + ': 誇張の上限を超えた'
            assert v.get('z', 0) >= -LIM['sink'] - 1e-9 and v.get('z', 0) <= LIM['jump'] + 1e-9, name + ': 沈み・跳びの上限を超えた'
        if chain and hits:
            M.check_chain(keys, hits, lead)
        frames = M.motion(rig, keys, lead)
        total = frames[-1][0]
        if marks is None:
            last = hits[-1] if hits else keys[1][0]
            marks = (round(keys[1][0], 2), hits[0] if hits else last, round(last + 0.1, 2), round(last + 0.25, 2))
        m = dict(kind=kind, grade=grade, transition=transition, frames=frames, antic=marks[0], pre_delay=marks[1], contact=marks[2], recovery=marks[3])
        if hits and len(hits) > 1:
            m['hits'] = [round(h, 2) for h in hits]
        if hand:
            m['hand'] = hand
        assert m['recovery'] <= total, name
        MOTIONS[name] = m

    def at(pose, **kw):
        out = dict(pose)
        out.update(kw)
        return out

    def ahead(pose, dy):
        """前へ dy 進んだ所の同じ姿勢(体と両足)。"""
        return at(pose, y=pose.get('y', 0) + dy, lf_y=pose.get('lf_y', M.BASE['lf_y']) + dy, rf_y=pose.get('rf_y', M.BASE['rf_y']) + dy)

    # ================================================================== 剣(騎士。左手は盾)
    # 2026-11-20 作り直し: 姿勢は Epic Fight のプロの姿勢を部品にし(tools/pose_remix.py)、時刻を文書に従って組む(二刀と同じやり方)
    import pose_remix as X

    def addk(name, keys, hits, grade='heavy', marks=None, transition=0.1, hand=None, kind='skill'):
        frames = X.sequence(keys)
        total = frames[-1][0]
        if marks is None:
            marks = (keys[1][0], hits[0], round(hits[-1] + 0.1, 2), round(hits[-1] + 0.25, 2))
        m = dict(kind=kind, grade=grade, transition=transition, frames=frames, antic=marks[0], pre_delay=marks[1], contact=marks[2], recovery=marks[3])
        if len(hits) > 1:
            m['hits'] = [round(h, 2) for h in hits]
        if hand:
            m['hand'] = hand
        assert m['recovery'] <= total, name
        MOTIONS[name] = m

    Q = X.place
    IDLE = X.kp('living/idle', 0.0)
    # 疾風突き(聖撃・癒しの祈り): 引いて、踏み込みながら深く突く(B8: 切っ先が先、体が続く)
    ST0, ST1 = X.kp('skill/sharp_stab', 0.05), X.kp('skill/sharp_stab', 0.30)
    addk('biped/skill/sword_lunge', [(0.00, IDLE), (0.20, ST0), (0.30, Q(ST1, (0, 0.30, 0)), 'in'), (0.45, Q(ST1, (0, 0.32, 0)), 'over'), (0.80, IDLE)],
         [0.30], marks=(0.20, 0.30, 0.40, 0.55))
    # 旋風斬(黄金の嵐): 腕を伸ばして構え、体ごと一回転して薙ぐ
    W0, W1 = X.kp('skill/steel_whirlwind', 0.10), X.kp('skill/steel_whirlwind', 0.35)
    addk('biped/skill/sword_whirl', [(0.00, IDLE), (0.20, Q(W0, (0, 0, -0.06)), 'io', 40), (0.30, W1, 'in', -100), (0.40, W1, 'lin', -240),
                                     (0.50, Q(W1, (0, 0.05, -0.04)), 'out', -360), (0.65, Q(W1, (0, 0.06, -0.05)), 'over', -360), (0.95, IDLE, 'io', -360)],
         [0.40], marks=(0.20, 0.40, 0.50, 0.70))
    # 昇龍斬: 深く沈んで溜め、跳び上がりながら斬り上げる
    G = lambda t: X.kp('skill/the_guillotine', t)   # noqa: E731
    addk('biped/skill/sword_rising', [(0.00, IDLE), (0.20, Q(G(0.10), (0, 0, -0.05))), (0.30, Q(G(0.45), (0, 0.15, 0.40)), 'in'),
                                      (0.45, Q(G(0.50), (0, 0.15, 0.45)), 'over'), (0.65, Q(G(0.70), (0, 0.15, 0.0)), 'in'), (0.95, IDLE)],
         [0.30], marks=(0.20, 0.30, 0.40, 0.65))
    # 烈風剣: 頭の後ろへ大きく引き、深く踏み込んで低く斬り抜ける(剣気を飛ばす)
    A0, A1_ = X.kp('combat/sword_auto2', 0.05), X.kp('combat/sword_auto2', 0.30)
    addk('biped/skill/sword_wave', [(0.00, IDLE), (0.25, A0), (0.35, Q(A1_, (0, 0.30, 0)), 'in'), (0.55, Q(A1_, (0, 0.32, -0.02)), 'over'), (0.90, IDLE)],
         [0.35], marks=(0.25, 0.35, 0.45, 0.60))
    # 天翔烈斬(奥義): 剣を天へ掲げて構え(長い保持)→ 沈んで跳ぶ → 落ちながら大地ごと斬り伏せる → 長い余韻
    addk('biped/skill/sword_ultimate', [(0.00, IDLE), (0.30, G(0.40)), (0.60, G(0.55)), (0.75, Q(G(0.10), (0, 0.05, -0.05))),
                                        (0.90, Q(G(0.70), (0, 0.35, 0.45)), 'out'), (1.05, Q(G(0.90), (0, 0.6, 0)), 'in'), (1.35, Q(G(1.0), (0, 0.6, 0)), 'over'),
                                        (1.80, IDLE)],
         [1.05], grade='ultimate', marks=(0.75, 1.05, 1.15, 1.45), transition=0.15)
    # 盾打ち(地揺らし・盾突進): 左の盾を胴へ引き、踏み込んで突き出す。剣は後ろへ引く
    D0, D1 = X.kp('combat/dagger_auto1', 0.0), X.kp('combat/dagger_auto1', 0.15)
    B0 = X.mix(X.mirrored(D0), right=IDLE)
    B1 = X.mix(X.mirrored(D1), right=X.kp('combat/sword_auto4', 0.0))
    addk('biped/skill/shield_bash', [(0.00, IDLE), (0.15, B0), (0.25, Q(B1, (0, 0.30, 0)), 'in'), (0.40, Q(B1, (0, 0.32, 0)), 'over'), (0.70, IDLE)],
         [0.25], marks=(0.15, 0.25, 0.35, 0.45))
    # 挑発(城壁の構え・受け流し・痺れの咆哮・悪食の盾): 剣を敵へまっすぐ突きつけて止める(当たりは無い)
    E = lambda t: X.kp('skill/everlasting_allegiance_call', t)   # noqa: E731
    addk('biped/skill/knight_taunt', [(0.00, IDLE), (0.15, E(0.10)), (0.25, E(0.30), 'in'), (0.65, E(0.40), 'over'), (1.00, IDLE)],
         [0.25], grade='light', marks=(0.15, 0.25, 0.30, 0.60))

    # ================================================================== 二刀(双剣士。剣 2 本)
    # 2026-11-20 作り直し(依頼者「動きがダサい」): 姿勢は Epic Fight のプロの姿勢を部品にし(tools/pose_remix.py)、並べ方と時刻を文書に従って組む。
    import pose_remix as X

    def addf(name, keys, hits, kind='skill', grade='heavy', marks=None, hand=None, transition=0.1):
        frames = X.sequence(keys)
        total = frames[-1][0]
        if marks is None:
            marks = (keys[1][0], hits[0], round(hits[-1] + 0.1, 2), round(hits[-1] + 0.25, 2))
        m = dict(kind=kind, grade=grade, transition=transition, frames=frames, antic=marks[0], pre_delay=marks[1], contact=marks[2], recovery=marks[3])
        if len(hits) > 1:
            m['hits'] = [round(h, 2) for h in hits]
        if hand:
            m['hand'] = hand
        assert m['recovery'] <= total, name
        MOTIONS[name] = m

    REST = X.kp('living/hold_dual', 0.0)
    A1w, A1 = X.kp('combat/sword_dual_auto1', 0.05), X.kp('combat/sword_dual_auto1', 0.25)     # 右: 担いで → 左下へ振り切り
    A2w, A2 = X.kp('combat/sword_dual_auto2', 0.10), X.kp('combat/sword_dual_auto2', 0.25)     # 左: 引いて → 右下へ振り切り
    M1w, M1 = X.mirrored(A1w), X.mirrored(A1)                                                   # 写し: 左で担いで → 右下へ
    M2w, M2 = X.mirrored(A2w), X.mirrored(A2)                                                   # 写し: 右で引いて → 左下へ
    SP = X.kp('combat/sword_dual_auto3', 0.40)                                                  # 両手を開いた回転
    SPw = X.kp('combat/sword_dual_auto3', 0.25)
    HI = X.kp('combat/dagger_dual_auto4', 0.40)                                                 # 右を高く後ろ、左を前(構え)
    OPEN = X.kp('combat/dagger_dual_auto4', 0.20)                                               # 2 本を斜めに開く
    WIDE = X.kp('combat/dagger_dual_auto3', 0.15)                                               # 2 本を横へ開く(横薙ぎ)
    UPR = X.kp('skill/rushing_tempo3', 0.15)                                                    # 剣を真上へ
    LUNGE = X.kp('skill/eviscerate_first', 0.20)                                                # 右で深く突く
    DANCE = X.kp('skill/dancing_edge', 0.75)                                                    # 大きく振り抜いた決め
    # 鏡写しの X(系統 4): 右腕は A1 の、左腕はその写し。胴は両方の間
    Xw = X.mix(A1w, right=A1w, left=M1w, body=X.blend(A1w, M1w, 0.5), legs=X.blend(A1w, M1w, 0.5))
    Xs = X.mix(A1, right=A1, left=M1, body=X.blend(A1, M1, 0.5), legs=X.blend(A1, M1, 0.5))
    P = X.place
    # 通常攻撃 3 段目の X: 脚は構えの立ち方(左右の写しと混ぜた脚は膝が内へ入ってガニ股になる。依頼者の指摘 2026-11-23)。腕と胴は X のまま
    X3w = X.mix(Xw, legs=REST)
    X3s = X.mix(Xs, legs=REST)
    # 通常攻撃 4 段目: 2 本をそろえて右肩から左下へ斜めに振り下ろしながら一回転(依頼者の案 2026-11-23。長剣の両手の袈裟斬りの姿勢)
    LSw, LS = X.kp('combat/longsword_auto1', 0.10), X.kp('combat/longsword_auto1', 0.35)

    # 通常攻撃 4 段(交互 → 交互 → 鏡写し → 回転。文書 E「単調」の対策)。踏み込みの着地 = 剣の頂点(B4)
    # 1・2 段目の当たりは振りの間(担いだ所 0.10 〜 振り切った少し後 0.25)。振り切った後の止めの姿勢だけでは、剣が相手から外れて当たらなかった
    # (依頼者の指摘 2026-11-24「一撃目と二撃目の判定がおかしい(当たっていない)」。前は 0.20〜0.30 で、振りは 0.10〜0.20 に終わっていた)
    addf('biped/combat/dual_combo1', [(0.00, REST), (0.10, A1w), (0.20, P(A1, (0, 0.25, 0)), 'in'), (0.35, P(A1, (0, 0.27, 0)), 'over'), (0.55, REST)],
         [0.20], kind='attack', grade='light', marks=(0.05, 0.1, 0.25, 0.45), hand='right')
    addf('biped/combat/dual_combo2', [(0.00, P(A1, (0, 0.0, 0))), (0.10, A2w), (0.20, P(A2, (0, 0.25, 0)), 'in'), (0.35, P(A2, (0, 0.27, 0)), 'over'), (0.55, REST)],
         [0.20], kind='attack', grade='light', marks=(0.05, 0.1, 0.25, 0.45), hand='left')
    addf('biped/combat/dual_combo3', [(0.00, A2), (0.15, P(X3w, (0, 0, 0.05))), (0.30, P(X3s, (0, 0.35, 0)), 'in'), (0.45, P(X3s, (0, 0.37, -0.02)), 'over'), (0.75, REST)],
         [0.30], kind='attack', grade='heavy', marks=(0.15, 0.30, 0.40, 0.60), hand='both')
    addf('biped/combat/dual_combo4', [(0.00, X3s), (0.15, LSw, 'io', 0), (0.30, X.blend(LSw, LS, 0.6), 'in', 180), (0.40, LS, 'lin', 300), (0.50, P(LS, (0, 0.1, 0)), 'out', 360),
                                     (0.65, P(LS, (0, 0.1, 0)), 'over', 360), (0.90, REST, 'io', 360)],
         [0.40], kind='attack', grade='heavy', marks=(0.15, 0.30, 0.50, 0.70), hand='both')

    # 交差斬り(2 連): 低く構えて溜め → 右で斬り抜け → 左で返して X を描く
    addf('biped/skill/dual_cross', [(0.00, REST), (0.20, P(HI, (0, -0.05, -0.08))), (0.30, A1w), (0.40, P(A1, (0, 0.35, 0)), 'in'),
                                    (0.45, P(A2w, (0, 0.40, 0))), (0.55, P(A2, (0, 0.60, 0)), 'in'), (0.75, P(A2, (0, 0.62, 0)), 'over'), (1.05, REST)],
         [0.40, 0.55], marks=(0.30, 0.40, 0.65, 0.80))
    # 払い返し(3 連。受けて斬る): 左で突いて払う → 右の袈裟 → 2 本を開く横薙ぎ
    addf('biped/skill/dual_parry', [(0.00, REST), (0.15, HI), (0.25, P(X.mirrored(LUNGE), (0, 0.2, 0)), 'in'), (0.30, P(A1w, (0, 0.2, 0))),
                                    (0.40, P(A1, (0, 0.4, 0)), 'in'), (0.45, P(M2w, (0, 0.4, 0))), (0.55, P(WIDE, (0, 0.5, 0)), 'in'),
                                    (0.75, P(WIDE, (0, 0.52, 0)), 'over'), (1.05, REST)],
         [0.25, 0.40, 0.55], marks=(0.15, 0.25, 0.65, 0.80))
    # 旋昇(4 連): 左で低く・右で中・2 本を開いて上へ、最後に跳んで真上へ斬り上げる
    addf('biped/skill/dual_rise', [(0.00, REST), (0.15, P(A2w, (0, 0, -0.10))), (0.25, P(A2, (0, 0.15, -0.05)), 'in'), (0.35, P(A1, (0, 0.25, 0)), 'in'),
                                   (0.45, P(OPEN, (0, 0.3, 0.05)), 'in'), (0.60, P(UPR, (0, 0.35, 0.45)), 'in'), (0.75, P(UPR, (0, 0.35, 0.50)), 'over'),
                                   (0.95, P(Xs, (0, 0.35, 0)), 'in'), (1.25, REST)],
         [0.25, 0.35, 0.45, 0.60], marks=(0.15, 0.25, 0.70, 0.85))
    # 乱舞(5 連): 右・左・右・左で向きと高さを変え、一拍おいて大きく振り抜く(C5)
    addf('biped/skill/dual_flurry', [(0.00, REST), (0.15, A1w), (0.25, P(A1, (0, 0.1, 0)), 'in'), (0.35, P(A2, (0, 0.2, 0)), 'in'),
                                     (0.45, P(M2, (0, 0.3, 0)), 'in'), (0.55, P(M1, (0, 0.4, 0)), 'in'), (0.65, P(HI, (0, 0.4, -0.05)), 'out'),
                                     (0.75, P(DANCE, (0, 0.6, 0)), 'in'), (0.95, P(DANCE, (0, 0.62, 0)), 'over'), (1.30, REST)],
         [0.25, 0.35, 0.45, 0.55, 0.75], marks=(0.15, 0.25, 0.85, 1.00))
    # 千刃(奥義): 右を高く後ろ・左を前の構えを長く保持 → 16 連(左右・高さ・向きを替え、間が詰まる)→ 2 本を開いて跳び → X に閉じる → 長い余韻
    strokes = [A1, A2, M2, M1, X.kp('skill/relentless_combo', 0.25), X.mirrored(X.kp('skill/relentless_combo', 0.25)), WIDE, X.mirrored(WIDE)]
    keys = [(0.00, REST), (0.35, HI), (0.55, P(HI, (0, 0, -0.05)))]
    t, hits, gaps = 0.55, [], [0.10] * 6 + [0.05] * 10
    for i in range(16):
        t = round(t + gaps[i], 2)
        hits.append(t)
        keys.append((t, P(strokes[i % 8], (0, 0.04 * (i + 1), 0)), 'in'))
    T = hits[-1]
    keys += [(round(T + 0.20, 2), P(OPEN, (0, 0.7, 0.35)), 'out'), (round(T + 0.30, 2), P(Xs, (0, 1.0, 0)), 'in'),
             (round(T + 0.60, 2), P(Xs, (0, 1.02, -0.03)), 'over'), (round(T + 1.10, 2), REST)]
    addf('biped/skill/dual_ultimate', keys, hits + [round(T + 0.30, 2)], grade='ultimate', marks=(0.35, hits[0], round(T + 0.40, 2), round(T + 0.75, 2)), transition=0.15)

    # ================================================================== 槍(両手持ち)
    SPI = X.kp('living/hold_spear', 0.0)
    SD = lambda t: X.kp('combat/spear_dash', t)   # noqa: E731
    # 貫き突き = 踏み込み長突き: 短く引き、踏み込みながら押し通す。頂点で後ろ足から穂先まで一直線、長く保持(D1・D3)
    addk('biped/skill/spear_thrust', [(0.00, SPI), (0.15, SD(0.20)), (0.25, Q(SD(0.45), (0, 0.35, 0)), 'in'), (0.45, Q(SD(0.55), (0, 0.37, 0)), 'over'), (0.80, SPI)],
         [0.25], marks=(0.15, 0.25, 0.35, 0.55))
    # 薙ぎ払い = 打ち下ろしから跳ね上げ(2 連): 頭上から叩き下ろして沈み、そこからすくい上げて伸び上がる
    T2 = lambda t: X.kp('combat/spear_twohand_auto2', t)   # noqa: E731
    T1 = lambda t: X.kp('combat/spear_twohand_auto1', t)   # noqa: E731
    addk('biped/skill/spear_sweep', [(0.00, SPI), (0.20, T2(0.10)), (0.30, Q(T2(0.30), (0, 0.2, -0.05)), 'in'), (0.35, Q(T2(0.35), (0, 0.2, -0.06)), 'over'),
                                     (0.50, Q(T1(0.45), (0, 0.25, 0.05)), 'in'), (0.65, Q(T1(0.50), (0, 0.25, 0.05)), 'over'), (1.00, SPI)],
         [0.30, 0.50], marks=(0.20, 0.30, 0.60, 0.75))
    # 流星槍 = 連続突き: 体は前傾のまま二度突いて狙いを定め、深く引いて構え、三度目で大きく踏み込んで貫く(傷は三度目だけ)
    addk('biped/skill/spear_ultimate', [(0.00, SPI), (0.15, SD(0.25)), (0.25, Q(SD(0.45), (0, 0.10, 0)), 'in'), (0.35, SD(0.25), 'out'),
                                        (0.45, Q(SD(0.45), (0.05, 0.12, -0.05)), 'in'), (0.55, SD(0.25), 'out'), (0.85, Q(SD(0.10), (0, -0.05, -0.05))),
                                        (1.00, Q(SD(0.45), (0, 0.55, 0)), 'in'), (1.35, Q(SD(0.55), (0, 0.57, 0)), 'over'), (1.80, SPI)],
         [1.00], grade='ultimate', marks=(0.85, 1.00, 1.10, 1.45), transition=0.15)

    # 竜跳び(依頼者の指示 2026-11-20「ちゃんと空を飛んで」): 沈んで溜め → 槍を頭上に掲げて跳ぶ(効果 = 跳ぶ瞬間)→ 空で構えて止まる → 槍ごと急降下 → 着地の余韻
    addk('biped/skill/dragoon_leap', [(0.00, SPI), (0.15, Q(SD(0.10), (0, 0, -0.10))), (0.25, T2(0.10), 'out'), (0.75, T2(0.15), 'io'),
                                      (0.90, Q(T2(0.30), (0, 0.1, 0)), 'in'), (1.20, Q(T2(0.35), (0, 0.1, -0.05)), 'over'), (1.60, SPI)],
         [0.20], marks=(0.15, 0.20, 0.25, 1.35))
    # 鉄の構え(依頼者の指示 2026-11-20: 専用の動き): 腰を落として槍を前に立てて守りを固め(構えを保持)→ そのまま押し出すように突進して止まる
    BR = X.kp('skill/guard_spear', 0.0)
    addk('biped/skill/lancer_brace', [(0.00, SPI), (0.25, Q(BR, (0, 0, -0.10))), (0.45, Q(BR, (0, 0, -0.12))), (0.55, Q(SD(0.45), (0, 0.35, 0)), 'in'),
                                      (0.75, Q(SD(0.55), (0, 0.37, 0)), 'over'), (1.10, SPI)],
         [0.55], marks=(0.45, 0.55, 0.65, 0.80))

    # ================================================================== 短剣
    DA1 = lambda t: X.kp('combat/dagger_auto1', t)   # noqa: E731
    DA2 = lambda t: X.kp('combat/dagger_auto2', t)   # noqa: E731
    DA3 = lambda t: X.kp('combat/dagger_auto3', t)   # noqa: E731
    DD = lambda t: X.kp('combat/dagger_dash', t)   # noqa: E731
    # 影走り = すれ違い斬り: 低く沈み、相手の横を抜けながら一閃し、振り返らずに止まる
    addk('biped/skill/dagger_pass', [(0.00, IDLE), (0.15, Q(DA3(0.10), (0, 0, -0.08))), (0.25, Q(DD(0.30), (0, 0.6, 0), ), 'in', -20),
                                     (0.45, Q(DD(0.45), (0, 0.65, 0)), 'over', -35), (0.80, IDLE, 'io', 0)],
         [0.25], marks=(0.15, 0.25, 0.35, 0.50))
    # 毒刃 = 逆手の連撃(2 連): 逆手に握り替え(構えの見せ場)→ 下から斬り上げ → 半歩詰めて振り下ろす → 順手へ戻す
    R_ = X.regrip
    addk('biped/skill/dagger_reverse', [(0.00, IDLE), (0.15, R_(DA3(0.10))), (0.20, R_(Q(DA3(0.10), (0, 0, -0.05)))), (0.30, R_(Q(DA2(0.05), (0, 0.15, 0.03))), 'in'),
                                        (0.45, R_(Q(DA2(0.25), (0, 0.30, 0))), 'in'), (0.60, R_(Q(DA2(0.30), (0, 0.31, 0))), 'over'), (0.95, IDLE)],
         [0.30, 0.45], marks=(0.20, 0.30, 0.55, 0.70))
    # 影の乱れ斬り = 連続刺突(4 連): 小さく速い突きを高さと左右を変えて 3 つ、深く引いて最後の一突きだけ体ごと踏み込む(B8・C5)
    s1, s0 = DA1(0.15), DA1(0.05)
    addk('biped/skill/dagger_stabs', [(0.00, IDLE), (0.10, s0), (0.15, Q(s1, (0, 0.05, 0)), 'in'), (0.20, Q(s0, (0, 0.05, 0)), 'out'),
                                      (0.25, Q(s1, (0.05, 0.10, -0.05), ), 'in', 8), (0.30, Q(s0, (0, 0.10, 0)), 'out'),
                                      (0.35, Q(s1, (-0.05, 0.15, 0.03)), 'in', -8), (0.45, Q(DA3(0.10), (0, 0.10, -0.05))),
                                      (0.60, Q(DD(0.30), (0, 0.45, 0)), 'in'), (0.80, Q(DD(0.40), (0, 0.47, 0)), 'over'), (1.10, IDLE)],
         [0.15, 0.25, 0.35, 0.60], marks=(0.10, 0.15, 0.70, 0.85))
