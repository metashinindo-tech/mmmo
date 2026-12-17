"""上級職 5 職(狂戦士・投刃士・吟遊詩人・魔装士・狩人)のスキルの専用の動き(依頼者の指示 2026-11-25「スキルも流用しないで」:
前は騎士・暗殺者・魔導士・弓手の動きを借りていた)。作り方は tools/gen_theory_motions.py と同じ(Epic Fight の姿勢を部品にし、
並べ方と時刻を文書「マイクラ戦闘モーション設計理論」に従って組む: tools/pose_remix.py)。gen_player_motions.py が最後に読み込む。

効果が出る時刻(pre_delay)は skill/JobSkills の出し方に合わせる:
  狂乱(berserk_frenzy)= 効果の後 3 tick ごとに 4 連(FRENZY_STEP)、霧切り(knife_rain)= 3 tick ごとに 8 回跳んで 25 tick 後に回収(ThrownBlades)。
  入れ替え(blade_swap)は払った瞬間、爆ぜ刃(blade_burst)は握った瞬間、歌は掲げる瞬間、罠は置く瞬間。投刃士の通常攻撃(knife_throw)は放つ瞬間。
"""
import pose_remix as X


def build(rig, MOTIONS):

    def add(name, keys, hits, grade='heavy', marks=None, transition=0.1, kind='skill'):
        frames = X.sequence(keys)
        total = frames[-1][0]
        if marks is None:
            marks = (keys[1][0], hits[0], round(hits[-1] + 0.1, 2), round(hits[-1] + 0.25, 2))
        m = dict(kind=kind, grade=grade, transition=transition, frames=frames, antic=marks[0], pre_delay=marks[1], contact=marks[2], recovery=marks[3])
        if len(hits) > 1:
            m['hits'] = [round(h, 2) for h in hits]
        assert m['recovery'] <= total, name
        MOTIONS[name] = m

    K = X.kp
    P = X.place
    IDLE = K('living/idle', 0.0)
    SPI = K('living/hold_spear', 0.0)

    # ================================================================== 狂戦士(槍)
    # 吼える: 槍を脇へ下げて胸を張り、深く沈んで溜め → 上体を反らして天へ吼える(長い保持)
    DLC = lambda t: K('skill/demolition_leap_charge', t)   # noqa: E731
    # Epic Fight の身振り(emote)は別の形式で読めないので、構えの姿勢から組む
    ROAR = X.mix(K('skill/steel_whirlwind_charging', 0.50), right=SPI, legs=DLC(0.10))
    add('biped/skill/berserk_roar', [(0.00, SPI), (0.20, P(DLC(0.30), (0, 0, -0.12))), (0.35, P(ROAR, (0, 0.05, 0.02)), 'in'),
                                     (0.85, P(ROAR, (0, 0.05, 0.03)), 'over'), (1.15, SPI)],
        [0.35], grade='light', marks=(0.20, 0.35, 0.45, 0.85))
    # 狂乱: 前のめりに踏み込み、右・左・右と振り回して、最後に頭上から叩き付ける(4 連。効果の後 0.15 秒ごと)
    T1 = lambda t: K('combat/trident_auto1', t)   # noqa: E731
    T2 = lambda t: K('combat/trident_auto2', t)   # noqa: E731
    T3 = lambda t: K('combat/trident_auto3', t)   # noqa: E731
    add('biped/skill/berserk_frenzy', [(0.00, SPI), (0.15, P(T1(0.05), (0, 0, -0.05))), (0.25, P(T1(0.20), (0, 0.20, 0)), 'in'),
                                       (0.40, P(T2(0.30), (0, 0.30, 0)), 'in'), (0.55, P(T1(0.25), (0, 0.40, 0)), 'in'),
                                       (0.70, P(T3(0.50), (0, 0.55, -0.05)), 'in'), (0.95, P(T3(0.55), (0, 0.56, -0.06)), 'over'), (1.30, SPI)],
        [0.25, 0.40, 0.55, 0.70], marks=(0.15, 0.25, 0.80, 0.95))
    # 怒り(奥義): 槍を担いで深く沈み(長い溜め)→ 跳び上がって → 落ちながら地面へ突き立てる → 長い余韻
    DL = lambda t: K('skill/demolition_leap', t)   # noqa: E731
    add('biped/skill/berserk_rage', [(0.00, SPI), (0.30, P(DLC(0.30), (0, 0, -0.15))), (0.60, P(DLC(0.60), (0, 0, -0.18))),
                                     (0.80, P(DL(0.20), (0, 0.2, 0.40)), 'out'), (1.00, P(DL(0.45), (0, 0.4, 0.0)), 'in'),
                                     (1.40, P(DL(0.55), (0, 0.4, -0.05)), 'over'), (1.85, SPI)],
        [1.00], grade='ultimate', marks=(0.60, 1.00, 1.10, 1.45), transition=0.15)
    # 骨の咆哮(依頼者の指示 2026-11-27): 低く構えて → 槍を頭上へ突き上げて吼える(突き上げた瞬間に効果)→ 槍を回して下ろす
    SWC = lambda t: K('skill/steel_whirlwind_charging', t)   # noqa: E731
    BONE = X.mix(SWC(0.20), legs=SPI)
    add('biped/skill/bone_roar', [(0.00, SPI), (0.20, P(DLC(0.20), (0, 0, -0.10))), (0.35, P(BONE, (0, 0.05, 0.03)), 'in'),
                                  (0.80, P(BONE, (0, 0.05, 0.04)), 'over'), (1.05, SPI, 'io', 0)],
        [0.35], grade='light', marks=(0.20, 0.35, 0.45, 0.80))

    # ================================================================== 竜槍士の奥義(作り直し。依頼者の指示 2026-11-27)
    # 天墜の竜槍: Epic Fight の「デモリッションリープ」(溜め → 跳ぶ)で前の敵へ跳び込み、着いたら「メテオスラム」(greatsword_slam)で叩きつける
    # 効果: 0.60 に跳び立ち(JobSkills が敵へ飛ばす)、1.45 に着いた所を打ち、1.80 に叩きつけ(JobSkills.DRAGOON_LAND・DRAGOON_SLAM と同じ間)
    GSL = lambda t: K('skill/greatsword_slam', t)   # noqa: E731
    # 依頼者の指示 2026-12-10「もっと高く飛んで」「攻撃が当たった後に武器振ってる」: 宙を長く(槍を掲げたまま)、着地は槍を突き下ろした瞬間(DL 0.27 で刃が地面)、
    # 叩きつけは大剣の振り上げ(GSL 0.18)から振り下ろしの当たり(GSL 0.25)に当たりを合わせる。当たりの時刻 = 効果の時刻(JobSkills.DRAGOON_LAND・DRAGOON_SLAM)
    add('biped/skill/dragoon_ultimate', [(0.00, SPI), (0.25, P(DLC(0.25), (0, 0, -0.10))), (0.50, P(DLC(0.50), (0, 0, -0.16)), 'io'),
                                         (0.60, P(DL(0.07), (0, 0.2, 0.30)), 'out'), (1.20, P(DL(0.10), (0, 0.3, 0.15)), 'io'),
                                         (1.45, P(DL(0.27), (0, 0.3, -0.05)), 'in'), (1.60, P(GSL(0.18), (0, 0.3, 0.05)), 'io'),
                                         (1.80, P(GSL(0.25), (0, 0.35, -0.05)), 'in'), (2.20, P(GSL(0.45), (0, 0.35, -0.06)), 'over'), (2.60, SPI)],
        [0.60, 1.45, 1.80], grade='ultimate', marks=(0.50, 0.60, 1.90, 2.20), transition=0.15)

    # ================================================================== 投刃士(短剣)
    JT = lambda t: K('combat/javelin_throw_mid', t)   # noqa: E731
    JA = K('combat/javelin_aim_mid', 0.0)
    # 通常攻撃の刃投げ(依頼者の指示 2026-11-27「通常攻撃で刃飛ばす」): 1 段ごとに刃を 1 本投げる(動きの kind は shot。放つ瞬間に刃が出る)
    DD = lambda t: K('combat/dagger_dash', t)   # noqa: E731
    DA2 = lambda t: K('combat/dagger_auto2', t)   # noqa: E731
    # 1 段目: 肩の上に構えて、上手でまっすぐ投げる
    add('biped/combat/knife_throw1', [(0.00, IDLE), (0.10, P(JA, (0, 0, -0.04)), 'io', 10), (0.20, P(JT(0.10), (0, 0.08, 0)), 'in', -10),
                                      (0.40, P(JT(0.25), (0, 0.08, 0)), 'over', -5), (0.55, IDLE)],
        [0.20], grade='light', marks=(0.10, 0.20, 0.25, 0.40), kind='shot')
    # 2 段目: 腰の高さから横手で払うように投げる
    add('biped/combat/knife_throw2', [(0.00, IDLE), (0.10, P(DA2(0.05), (0, 0, -0.03)), 'io', -15), (0.20, P(DA2(0.25), (0, 0.08, 0)), 'in', 15),
                                      (0.40, P(DA2(0.40), (0, 0.08, 0)), 'over', 5), (0.55, IDLE)],
        [0.20], grade='light', marks=(0.10, 0.20, 0.25, 0.40), kind='shot')
    # 3 段目: 深く引いて、体ごと乗せて強く投げる
    add('biped/combat/knife_throw3', [(0.00, IDLE), (0.15, P(JA, (0, 0, -0.08)), 'io', 20), (0.30, P(JT(0.15), (0, 0.15, 0)), 'in', -20),
                                      (0.50, P(JT(0.30), (0, 0.15, 0)), 'over', -10), (0.70, IDLE)],
        [0.30], grade='light', marks=(0.15, 0.30, 0.35, 0.50), kind='shot')
    # 走りながら: 滑り込んで投げる / 空中: 宙で投げる
    add('biped/combat/knife_throw_dash', [(0.00, IDLE), (0.10, P(X.regrip(DD(0.30)), (0, 0.3, 0)), 'in'), (0.20, P(JT(0.10), (0, 0.35, 0)), 'in', -10),
                                          (0.40, P(JT(0.25), (0, 0.35, 0)), 'over'), (0.55, IDLE)],
        [0.20], grade='light', marks=(0.10, 0.20, 0.25, 0.40), kind='shot')
    add('biped/combat/knife_throw_air', [(0.00, IDLE), (0.10, P(JA, (0, 0, 0)), 'io'), (0.20, P(JT(0.10), (0, 0, 0)), 'in', -10), (0.40, IDLE)],
        [0.20], grade='light', marks=(0.10, 0.20, 0.25, 0.35), kind='shot')
    # 入れ替え(依頼者の指示 2026-11-27): 手を前へ払って指を鳴らす(払った瞬間に入れ替わる。クールタイムなしで続けて使うので短く)
    add('biped/skill/blade_swap', [(0.00, IDLE), (0.10, P(JA, (0, 0, -0.03)), 'io', 10), (0.20, P(DA2(0.20), (0, 0.05, 0)), 'in', -10), (0.40, IDLE)],
        [0.20], grade='light', marks=(0.10, 0.20, 0.25, 0.35))
    DA3 = lambda t: K('combat/dagger_auto3', t)   # noqa: E731
    # 霧切り(奥義。作り直し 2026-11-27): 刃を円にばら撒いて → 0.15 秒ごとに刃から刃へ跳んで 8 回斬る(ThrownBlades.STORM_STEP)
    # → 真ん中へ戻って全部の刃を引き寄せて斬る(1.75。ThrownBlades.STORM_FINAL)
    PA = lambda t: K('skill/phantom_ascent_forward', t)   # noqa: E731
    DA1 = lambda t: K('combat/dagger_auto1', t)   # noqa: E731
    cuts = [DA1(0.15), DA2(0.25), X.mirrored(DA1(0.15)), DA3(0.20), DA2(0.25), X.mirrored(DA2(0.25)), DA1(0.20), DA3(0.25)]
    keys = [(0.00, IDLE), (0.20, P(PA(0.10), (0, 0, -0.05))), (0.40, P(PA(0.30), (0, 0.1, 0.40)), 'out')]
    hits = []
    for i in range(8):
        t = round(0.50 + i * 0.15, 2)
        hits.append(t)
        keys.append((t, P(cuts[i], (0, 0.1, 0.15 if i < 4 else 0.0)), 'in', -45 * (i + 1)))
    hits.append(1.75)
    keys += [(1.75, P(JA, (0, 0, -0.08)), 'in', -360), (1.95, P(X.regrip(DD(0.45)), (0, 0.1, 0)), 'over', -360), (2.30, IDLE, 'io', -360)]
    add('biped/skill/knife_rain', keys, hits, grade='ultimate', marks=(0.40, 0.50, 1.80, 1.95), transition=0.15)

    # ================================================================== 吟遊詩人(弓を楽器のように抱える)
    UP = K('combat/bow_aim_up', 0.40)
    MID = K('combat/bow_aim_mid', 0.40)
    LOW = K('combat/bow_aim_down', 0.40)
    KN = K('living/kneel', 0.0)
    # 勇の歌: 弓を天へ高く掲げ(掲げた瞬間に効果)、拍子を取るように二度突き上げる
    add('biped/skill/bard_valor', [(0.00, IDLE), (0.20, MID), (0.30, P(UP, (0, 0, 0.04)), 'in'), (0.45, P(UP, (0, 0, -0.02)), 'io'),
                                   (0.60, P(UP, (0, 0, 0.04)), 'in'), (0.75, P(UP, (0, 0, -0.02)), 'io'), (0.90, P(UP, (0, 0, 0.04)), 'in'), (1.25, IDLE)],
        [0.30], grade='light', marks=(0.20, 0.30, 0.40, 0.90))
    # 龍の歌(2026-11-28): 弓を低く構えて息を溜め → 天へ大きく振り上げて咆えるように歌う(振り上げた瞬間に仲間が起きる)→ ゆっくり下ろす
    add('biped/skill/dragon_song', [(0.00, IDLE), (0.25, P(LOW, (0, -0.05, -0.06)), 'io', 10), (0.50, P(UP, (0, 0.06, 0.08)), 'out', -10),
                                    (0.80, P(UP, (0, 0.04, 0.02)), 'over'), (1.30, IDLE)],
        [0.50], grade='heavy', marks=(0.25, 0.50, 0.60, 0.80))
    # 早撃ち(狙撃手。2026-11-28): 弓を目の高さへ素早く上げて狙いを定め、一瞬止めて息を整える(止めた瞬間に効果)→ 下ろす
    add('biped/skill/sniper_quick', [(0.00, IDLE), (0.15, P(MID, (0, 0, 0.03)), 'out'), (0.30, P(MID, (0, 0.02, -0.02)), 'in'),
                                     (0.60, P(MID, (0, 0.02, -0.03)), 'over'), (0.85, IDLE)],
        [0.30], grade='light', marks=(0.15, 0.30, 0.40, 0.60))
    # 安らぎの歌: 片膝をつき、弓を低く前へ下げて目を伏せ、静かに左右へ揺れる
    CALM = X.mix(KN, right=LOW, left=LOW, body=X.blend(KN, LOW, 0.5))
    add('biped/skill/bard_calm', [(0.00, IDLE), (0.30, P(KN, (0, 0, -0.05))), (0.45, CALM, 'in'), (0.75, P(CALM, (0.03, 0, 0)), 'io', 6),
                                  (1.05, P(CALM, (-0.03, 0, 0)), 'io', -6), (1.40, IDLE)],
        [0.45], grade='light', marks=(0.30, 0.45, 0.55, 1.05))
    # 終幕(奥義): 低く沈んで → 弓を構えたまま跳んで一回り → 着地して弓を天へ突き上げて止まる(長い保持)
    add('biped/skill/bard_finale', [(0.00, IDLE), (0.25, P(KN, (0, 0, -0.05)), 'io', 0), (0.45, P(MID, (0, 0, 0.35)), 'out', 180),
                                    (0.65, P(MID, (0, 0, 0.10)), 'in', 360), (0.80, P(UP, (0, 0, 0.06)), 'in', 360), (1.35, P(UP, (0, 0, 0.07)), 'over', 360),
                                    (1.75, IDLE, 'io', 360)],
        [0.80], grade='ultimate', marks=(0.65, 0.80, 0.90, 1.35), transition=0.15)

    # ================================================================== 魔装士(杖を剣のように両手で持つ)
    LG = K('skill/guard_longsword', 0.0)
    LH = K('living/hold_longsword', 0.0)
    L1 = lambda t: K('combat/longsword_liechtenauer_auto1', t)   # noqa: E731
    L2 = lambda t: K('combat/longsword_liechtenauer_auto2', t)   # noqa: E731
    TS = lambda t: K('skill/tsunami', t)   # noqa: E731
    TR = lambda t: K('skill/tsunami_reinforced', t)   # noqa: E731
    # 刃の属性: 杖を顔の前に立てて構え、刃をなぞるように引き上げる(切り替えの瞬間に効果)
    add('biped/skill/blade_element', [(0.00, LH), (0.15, LG), (0.25, P(L1(0.0), (0, 0, 0.03)), 'in'), (0.45, P(L1(0.0), (0, 0, 0.04)), 'over'), (0.65, LH)],
        [0.25], grade='light', marks=(0.15, 0.25, 0.30, 0.45))
    # 魔刃: 頭上へ大きく振りかぶり、踏み込んで袈裟に斬り下ろして衝撃波を放つ
    add('biped/skill/blade_wave', [(0.00, LH), (0.20, L2(0.10)), (0.30, P(L2(0.35), (0, 0.30, 0)), 'in'), (0.50, P(L2(0.40), (0, 0.32, -0.02)), 'over'), (0.85, LH)],
        [0.30], marks=(0.20, 0.30, 0.40, 0.55))
    # 魔装化(2026-12-08): 杖を顔の前に立てて構え、マナを刃へ流し込むように引き上げて保つ(込めた瞬間に効果)
    add('biped/skill/magi_arm', [(0.00, LH), (0.15, LG), (0.30, P(L1(0.0), (0, 0.05, 0.03)), 'in'), (0.55, P(L1(0.0), (0, 0.06, 0.04)), 'over'), (0.75, LH)],
        [0.30], grade='light', marks=(0.15, 0.30, 0.35, 0.55))
    # 魔装開放(2026-12-08): 大きく振りかぶり、深く踏み込んで前へ叩きつけて魔力を放つ
    add('biped/skill/magi_release', [(0.00, LH), (0.25, L2(0.10)), (0.35, P(L2(0.38), (0, 0.30, 0.10)), 'in'), (0.60, P(L2(0.42), (0, 0.32, 0.06)), 'over'), (0.95, LH)],
        [0.35], grade='heavy', marks=(0.25, 0.35, 0.45, 0.65))
    # 魔装の盾(2026-12-08): 杖を横に構えて前へ押し出し、刃の魔力を壁にする
    add('biped/skill/magi_guard', [(0.00, LH), (0.15, LG), (0.30, P(LG, (0, 0, 0.05)), 'in'), (0.55, P(LG, (0, 0, 0.04)), 'over'), (0.75, LH)],
        [0.30], grade='light', marks=(0.15, 0.30, 0.35, 0.55))
    # 魔剣解放(奥義): 杖を後ろへ引いて溜め(長い保持)→ 体ごと一回転して周りを薙ぎ払う → 長い余韻
    add('biped/skill/blade_release', [(0.00, LH), (0.30, TS(0.10)), (0.60, P(TS(0.20), (0, 0, -0.06))), (0.75, P(TR(0.30), (0, 0.1, 0)), 'in', -180),
                                      (0.90, P(TR(0.45), (0, 0.15, 0)), 'lin', -360), (1.30, P(TR(0.55), (0, 0.16, -0.02)), 'over', -360), (1.75, LH, 'io', -360)],
        [0.90], grade='ultimate', marks=(0.60, 0.90, 1.00, 1.35), transition=0.15)

    # ================================================================== 狩人(弓。罠を仕掛ける)
    DIG = lambda t: K('living/dig_offhand', t)   # noqa: E731
    KN = K('living/kneel', 0.0)
    SET = X.mix(KN, left=DIG(0.25))
    # 縛り罠: しゃがんで左手で罠を足元の前へ置き、押さえて止める
    add('biped/skill/hunter_trap', [(0.00, IDLE), (0.20, P(KN, (0, 0.1, -0.05))), (0.35, P(SET, (0, 0.15, -0.05)), 'in'),
                                    (0.65, P(SET, (0, 0.15, -0.06)), 'over'), (0.95, IDLE)],
        [0.35], grade='light', marks=(0.20, 0.35, 0.45, 0.65))
    # 炸裂罠: 罠を下手で前へ放り、身をかがめて構える
    TOSS = X.mix(IDLE, left=X.mirrored(JT(0.20)))
    add('biped/skill/hunter_blast', [(0.00, IDLE), (0.15, P(X.mix(KN, left=X.mirrored(JA)), (0, 0, -0.03))), (0.30, P(TOSS, (0, 0.1, 0)), 'in'),
                                     (0.55, P(X.mix(KN, left=X.mirrored(JT(0.25))), (0, 0.1, -0.02)), 'over'), (0.85, IDLE)],
        [0.30], marks=(0.15, 0.30, 0.40, 0.55))
    # 罠の嵐(奥義): 跳び退いて宙で回り、罠を周りへばら撒いて → 着地して低く構える
    PB = lambda t: K('skill/phantom_ascent_backward', t)   # noqa: E731
    add('biped/skill/hunter_ultimate', [(0.00, IDLE), (0.20, P(KN, (0, 0, -0.05))), (0.40, P(PB(0.25), (0, -0.4, 0.40)), 'out', 0),
                                        (0.65, P(X.mix(PB(0.45), left=X.mirrored(JT(0.20))), (0, -0.6, 0.30)), 'in', -180),
                                        (0.85, P(KN, (0, -0.7, -0.05)), 'in', -360), (1.25, P(KN, (0, -0.7, -0.06)), 'over', -360), (1.65, IDLE, 'io', -360)],
        [0.65], grade='ultimate', marks=(0.40, 0.65, 0.75, 1.25), transition=0.15)
    # 猟犬(依頼者の指示 2026-11-27): 片膝をついて弓を前へ低く構え、左手で合図を送る(合図の瞬間に効果)
    HOUND = X.mix(KN, right=MID, left=X.mirrored(JA))
    add('biped/skill/hunter_hound', [(0.00, IDLE), (0.20, P(KN, (0, 0, -0.05))), (0.35, P(HOUND, (0, 0, -0.04)), 'in'),
                                     (0.75, P(HOUND, (0, 0, -0.05)), 'over'), (1.05, IDLE)],
        [0.35], grade='light', marks=(0.20, 0.35, 0.45, 0.75))

    # ================================================================== 2026-11-27 の 3 つ目のスキル(聖騎士・毒術師・賢者・精霊使い・傀儡子)
    # 聖別(聖騎士): 片膝をつき、剣を天へ掲げて祈る(掲げた瞬間に効果)
    PRAY = X.mix(KN, right=UP)
    add('biped/skill/paladin_consecrate', [(0.00, IDLE), (0.30, P(KN, (0, 0, -0.05))), (0.50, P(PRAY, (0, 0, -0.04)), 'in'),
                                           (1.00, P(PRAY, (0, 0, -0.05)), 'over'), (1.40, IDLE)],
        [0.50], grade='ultimate', marks=(0.30, 0.50, 0.60, 1.00))   # 2026-12-12: 聖騎士の奥義になった
    # 毒霧(毒術師): 左手で毒の瓶を前へ下手で放り、短剣を構えて下がる
    FLASK = X.mix(IDLE, left=X.mirrored(JT(0.20)))
    add('biped/skill/venom_fog', [(0.00, IDLE), (0.15, P(X.mix(IDLE, left=X.mirrored(JA)), (0, 0, -0.04)), 'io', 15), (0.30, P(FLASK, (0, 0.05, 0)), 'in', -5),
                                  (0.55, P(FLASK, (0, -0.10, 0)), 'over', 0), (0.80, IDLE)],
        [0.30], grade='light', marks=(0.15, 0.30, 0.40, 0.55))
    # 時の祈り(賢者): 両手で杖を胸の前に立て、天へ差し上げる(差し上げた瞬間に効果)
    add('biped/skill/time_prayer', [(0.00, IDLE), (0.25, P(MID, (0, 0, -0.03))), (0.45, P(X.mix(IDLE, right=UP, left=UP), (0, 0, 0.03)), 'in'),
                                    (0.90, P(X.mix(IDLE, right=UP, left=UP), (0, 0, 0.04)), 'over'), (1.25, IDLE)],
        [0.45], grade='light', marks=(0.25, 0.45, 0.55, 0.90))
    # 精霊の盾(精霊使い): 杖を前へ突き出して精霊を砕き、胸へ引き寄せる(砕いた瞬間に効果)
    add('biped/skill/spirit_shield', [(0.00, IDLE), (0.20, P(MID, (0, 0, -0.03))), (0.35, P(MID, (0, 0.10, 0.08)), 'in'),
                                      (0.60, P(LOW, (0, 0.05, -0.04)), 'io'), (0.95, IDLE)],
        [0.35], grade='light', marks=(0.20, 0.35, 0.45, 0.60))
    # 即席修理(傀儡子): 両手で糸を手繰るように二度引き寄せる(一度目で効果)
    add('biped/skill/puppet_repair', [(0.00, IDLE), (0.20, P(LOW, (0, 0, 0.03))), (0.35, P(MID, (0, 0, -0.04)), 'in'),
                                      (0.55, P(LOW, (0, 0, 0.03)), 'io'), (0.75, P(MID, (0, 0, -0.04)), 'in'), (1.05, IDLE)],
        [0.35], grade='light', marks=(0.20, 0.35, 0.45, 0.75))

    # ================================================================== 2026-11-28 の 3 つ目のスキル(大魔導・城塞騎士・竜槍士)と、投刃士の爆ぜ刃(全回収と置き換え)
    # 魔力の全放出(大魔導。依頼者の指示「溜め時間長く」→ 2026-11-28「7 秒溜めて」): 杖を両手で頭上へ差し上げ、7 秒の長い溜め(小さく震える)→ 前へ突き出して放つ(突き出した瞬間に効果)
    RAISE = X.mix(IDLE, right=UP, left=UP)
    keys = [(0.00, IDLE), (0.40, P(RAISE, (0, 0, -0.04)), 'out')]
    for i, t in enumerate([round(0.80 + 0.40 * k, 2) for k in range(16)]):   # 0.80 〜 6.80
        keys.append((t, P(RAISE, (0.01 * (-1) ** i, 0, -0.05 - 0.01 * i)), 'io'))
    keys += [(7.00, P(MID, (0, 0.06, 0.12)), 'in'), (7.40, P(MID, (0, 0.06, 0.13)), 'over'), (7.90, IDLE)]
    add('biped/skill/mana_release', keys, [7.00], grade='heavy', marks=(0.40, 7.00, 7.10, 7.40), transition=0.15)
    # 駆けつけ(城塞騎士): 低く沈んで踏み切り(跳んだ瞬間に味方の隣へ)→ 着いて盾を構えて止まる
    add('biped/skill/bastion_cover', [(0.00, IDLE), (0.15, P(DLC(0.30), (0, 0, -0.10)), 'io'), (0.30, P(DL(0.25), (0, 0.15, 0.30)), 'out'),
                                      (0.50, P(DLC(0.20), (0, 0, -0.04)), 'over'), (0.85, IDLE)],
        [0.30], grade='light', marks=(0.15, 0.30, 0.40, 0.50))
    # 爆ぜ刃(投刃士): 手を前へ突き出して → 握り込む(握った瞬間に刃が爆ぜる)
    add('biped/skill/blade_burst', [(0.00, IDLE), (0.10, P(JT(0.20), (0, 0.05, 0)), 'io', 10), (0.25, P(DA2(0.20), (0, 0.05, 0)), 'in', -10),
                                    (0.45, P(DA2(0.25), (0, 0.05, 0)), 'over'), (0.70, IDLE)],
        [0.25], marks=(0.10, 0.25, 0.35, 0.45))
    # 竜翼(竜槍士。依頼者の指示 2026-12-17。投げ槍と置き換え): 槍を脇に寝かせて深く沈み → 跳ねるように伸び上がって槍を高く掲げる(掲げた瞬間に二段ジャンプが付く)→ 構えへ
    add('biped/skill/dragoon_wing', [(0.00, SPI), (0.20, P(DLC(0.30), (0, 0, -0.12))), (0.35, P(DL(0.15), (0, 0.05, 0.10)), 'out'),
                                     (0.60, P(DL(0.20), (0, 0.05, 0.06)), 'over'), (0.90, SPI)],
        [0.35], grade='light', marks=(0.20, 0.35, 0.45, 0.60))
    # 竜翼の叩きつけ(依頼者の指示 2026-12-17「2段ジャンプの後に攻撃すると叩きつけ」。通常攻撃が変わる): 空中で槍を頭上へ振りかぶり(大剣の叩きつけの溜め)→
    # 穂先を真下へ向けて突き立てる(怒りの突き立てと同じ骨の使い方)→ 低く構えたまま重みを残す → 構えへ。体の位置は動かさない(急降下と当たりは skill/DragoonWing。当たりは着地の時)
    # 2026-12-17 直し(依頼者の指示「直して」): 大剣の叩きつけの姿勢では穂先が上を向いたままだった
    add('biped/combat/spear_air_slam', [(0.00, P(GSL(0.05), (0, 0, 0))), (0.15, P(GSL(0.15), (0, 0, 0)), 'out'), (0.25, P(DL(0.45), (0, 0, 0)), 'in'),
                                        (0.45, P(DL(0.55), (0, 0, 0)), 'over'), (0.60, SPI)],
        [0.25], grade='heavy', marks=(0.0, 0.15, 0.25, 0.45), transition=0.05, kind='action')
    # 杭打ち(重槍兵。2026-11-28): 槍を頭上へ振り上げて深く沈み → 地面へ真っすぐ突き立てる(突き立てた瞬間に敵を引き寄せる)→ 柄を握って踏ん張る
    add('biped/skill/lancer_stake', [(0.00, SPI), (0.25, P(DLC(0.30), (0, 0, -0.10)), 'io'), (0.40, P(DL(0.45), (0, 0, 0.05)), 'in'),
                                     (0.90, P(DL(0.55), (0, 0, 0.04)), 'over'), (1.20, SPI)],
        [0.40], marks=(0.25, 0.40, 0.50, 0.90))
    # 影の帳(影刃。2026-11-28): 両の刃を胸の前で交差させて低く沈む(沈み切った瞬間に姿が消える)→ 静かに立つ
    add('biped/skill/shadow_veil', [(0.00, IDLE), (0.20, P(DA2(0.10), (0, -0.10, 0)), 'io'), (0.35, P(DA3(0.15), (0, -0.25, 0)), 'in'),
                                    (0.65, P(DA3(0.15), (0, -0.20, 0)), 'over'), (0.90, IDLE)],
        [0.35], grade='light', marks=(0.20, 0.35, 0.45, 0.65))
    # 血魔の契り(魔装士。2026-11-28): 杖を胸の前へ引き寄せ、刃を立てて誓う(立てた瞬間に入・切)
    add('biped/skill/spell_pact', [(0.00, IDLE), (0.20, P(MID, (0, 0, -0.05)), 'io'), (0.35, P(MID, (0, 0.05, 0.02)), 'in'),
                                   (0.60, P(MID, (0, 0.05, 0.02)), 'over'), (0.85, IDLE)],
        [0.35], grade='light', marks=(0.20, 0.35, 0.45, 0.60))
    # 刃渡り(投刃士。2026-11-28): 身を低く構えて → 刃へ跳び込みざまに斬る(斬った瞬間に跳ぶ)→ 刃を抜いて立つ
    add('biped/skill/blade_walk', [(0.00, IDLE), (0.10, P(JA, (0, 0, -0.05)), 'io'), (0.25, P(DA3(0.25), (0, 0, 0.20)), 'in'),
                                   (0.50, P(DA3(0.30), (0, 0, 0.10)), 'over'), (0.75, IDLE)],
        [0.25], marks=(0.10, 0.25, 0.35, 0.50))
