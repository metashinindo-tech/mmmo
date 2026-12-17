#!/usr/bin/env python3
"""灰の王の手(場の床の灰から突き出て叩きつけ、しばらく残る手。mob/prop/KingHand。依頼者の指示 2026-12-08)。

灰に沈む王はレイドの場の外(北の灰の中)に居て、HP 半分までは場へ手だけを伸ばしてくる。叩きつけた手は数秒場に残り、
近接はその手(手首)を打って王に傷を入れる(弱点の倍率)。形は王の前腕と手(tools/gen_mobs.py の sunken_ash_king の arm_*)と同じ作り:
骨の前腕(橈骨と尺骨)・溶けた枷・巻き付いた燃える鎖・掌の骨・指 4 本(3 節と黒い爪)・親指。前腕は後ろの灰の中から斜めに出て、
掌を前の床へ叩きつけた姿。根元に盛り上がった灰と、指の掻いた跡の燃える灰。
描画は王と同じ 2.5 倍(client/fx/KingHandRenderer)。

骨: root > mound(根元の灰)・arm > forearm(枷・鎖 chain*)・hand > f<i>a > f<i>b > f<i>c・thumb。
動き: emerge(灰の下から突き出て叩きつける。0.5 秒・最後で止まる)・idle(指が灰を掻き、鎖が揺れる)・sink(指を緩めて灰へ沈む。0.75 秒)・
      shadow(影の手: 腕は灰の下で爪の先だけが床を掻いて這う)。
出力: assets/mmmo/geo/entity/ash_king_hand.geo.json・textures/entity/ash_king_hand.png(+ _glowmask)・animations/entity/ash_king_hand.animation.json。
確認: tools/preview/mob_ash_king_hand.png
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

from anim_lib import Pose, S, kp, sample, write
from geoshot import anim_pose, shot
from model_dsl import Model
import vanilla_geo
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

ROOT = os.path.join(HERE, '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
PREVIEW = os.path.join(HERE, 'preview')
NAME = 'ash_king_hand'
# 動きの長さ(秒)。Java の KingHand.EMERGE_TICKS・SINK_TICKS と同じ
EMERGE, SINK = 0.5, 0.75


def rad(d):
    return d * math.pi / 180


def hand():
    m = Model()
    BONE, BONE_DK, CART, SOOT, ASH, ASH_DK, EMBER, EMBER2, IRON, IRON_HOT = range(10)
    mats = {BONE: ('bone', (198, 188, 166)), BONE_DK: ('bone', (146, 134, 116)), CART: ('bone', (104, 92, 82)), SOOT: ('flat', (18, 14, 14)),
            ASH: ('stone', (112, 106, 102)), ASH_DK: ('stone', (70, 66, 64)), EMBER: ('glow', (255, 150, 60)), EMBER2: ('glow', (255, 86, 34)),
            IRON: ('metal', (58, 54, 60)), IRON_HOT: ('glow', (255, 120, 50))}
    dec = []
    # 根元の灰(前腕が出てくる所。後ろ +z)と、指の掻いた灰の筋
    mound = m.part(m.root, (0, 24, 0), name='mound')
    for (x, z, w, d, h) in ((-6, 3, 12, 10, 2.5), (-4.5, 1, 9, 4, 1.5), (-8, 6, 5, 6, 1.6), (3, 6, 5, 6, 1.8), (-3, 10, 7, 4, 1.4), (-10, -2, 4, 5, 1.0), (6, -1, 4, 4, 1.1)):
        m.box(mound, ASH if (x + z) % 2 else ASH_DK, x, -h, z, w, h, d)
    for x in (-5.5, -2.0, 1.5, 5.0):
        m.box(mound, ASH_DK, x - 0.6, -0.6, -16.0, 1.2, 0.6, 6.0)                 # 指の掻いた筋
        dec.append((EMBER2, mound, x - 0.3, -0.62, -15.5, 0.6, 0.1, 5.0))
    dec.append((EMBER, mound, -4.0, -2.52, 4.0, 8.0, 0.1, 6.0))
    # 前腕: 手首を高さ 10 に置き、後ろ下の灰へ斜めに刺さる(下向きの骨を後ろへ倒す)
    arm = m.part(m.root, (0, 14, -2.0), (0, 0, 0), name='arm')
    fa = m.part(arm, (0, 0, 0), (rad(42), 0, 0), name='forearm')
    m.box(fa, BONE, -2.8, 0.0, -1.6, 2.2, 18.0, 2.2)                                # 橈骨
    m.box(fa, BONE_DK, 0.6, -1.0, -1.0, 2.0, 19.0, 2.0)                             # 尺骨
    m.box(fa, BONE_DK, -3.2, -1.6, -2.4, 6.4, 3.0, 4.8)                             # 手根
    m.box(fa, IRON, -3.9, 1.6, -3.0, 7.8, 2.8, 6.0)                                 # 溶けた枷
    dec += [(IRON_HOT, fa, -3.95, 1.7, -3.05, 7.9, 0.3, 6.1), (EMBER, fa, -0.2, 6.0, -1.65, 0.2, 9.0, 0.1)]
    for j, y in enumerate((5.5, 9.5, 13.5)):                                        # 巻き付いた鎖(斜めの帯)
        m.box(fa, IRON, -3.4, -0.6, -2.4, 6.8, 1.2, 4.8, off=(0, y, 0), rot=(0, 0, rad(18 if j % 2 else -18)))
        dec.append((IRON_HOT, fa, -0.4, y - 0.2, -2.45, 0.8, 0.4, 0.1))
    prev, pos = fa, (1.0, 3.0, 3.0)
    for i in range(4):                                                              # 枷から垂れる鎖
        ln = m.part(prev, pos, (rad(10), rad(90 if i % 2 else 0), 0), name='chain%d' % i)
        m.box(ln, IRON, -0.8, 0, -0.3, 0.6, 2.6, 0.6)
        m.box(ln, IRON, 0.2, 0, -0.3, 0.6, 2.6, 0.6)
        m.box(ln, IRON, -0.8, -0.2, -0.3, 1.6, 0.5, 0.6)
        if i % 2: dec.append((IRON_HOT, ln, -0.85, 0.4, -0.35, 0.2, 1.6, 0.7))
        prev, pos = ln, (0, 2.4, 0)
    # 手: 手首から前下へ(下向きの骨を前へ倒す)。掌を床へ、指は灰を掴む
    hnd = m.part(arm, (0, -0.4, -0.6), (rad(-58), 0, 0), name='hand')
    m.box(hnd, BONE_DK, -3.8, 0.0, -1.6, 7.6, 5.4, 3.2)                             # 掌の骨
    for i, x in enumerate((-2.85, -0.95, 0.95, 2.85)):
        L1 = (6.0, 7.2, 7.0, 5.6)[i]
        f1 = m.part(hnd, (x, 5.2, 0), (rad(-6), 0, rad((i - 1.5) * -6)), name='f%da' % i)
        m.box(f1, BONE, -0.8, 0, -0.8, 1.6, L1, 1.6)
        m.box(f1, BONE_DK, -0.95, L1 - 0.6, -0.95, 1.9, 1.2, 1.9)
        f2 = m.part(f1, (0, L1, 0), (rad(28), 0, 0), name='f%db' % i)
        m.box(f2, BONE, -0.7, 0, -0.7, 1.4, L1 * 0.7, 1.4)
        f3 = m.part(f2, (0, L1 * 0.7, 0), (rad(34), 0, 0), name='f%dc' % i)
        m.box(f3, BONE, -0.6, 0, -0.6, 1.2, L1 * 0.45, 1.2)
        m.box(f3, CART, -0.45, L1 * 0.45, -0.75, 0.9, 1.6, 0.9)                     # 黒い爪
        dec.append((EMBER2, f1, -0.82, 1.0, -0.82, 0.1, L1 * 0.6, 0.1))
    th = m.part(hnd, (3.8, 3.0, -0.6), (rad(-20), 0, rad(-40)), name='thumb')
    m.box(th, BONE, -0.8, 0, -0.8, 1.6, 5.0, 1.6)
    t2 = m.part(th, (0, 5.0, 0), (rad(30), 0, 0))
    m.box(t2, BONE, -0.7, 0, -0.7, 1.4, 3.6, 1.4)
    m.box(t2, CART, -0.45, 3.6, -0.75, 0.9, 1.4, 0.9)
    return m, mats, 14.0, dec


def anims():
    out = {}

    def emerge(t):
        p = Pose()
        # 灰の下(-34)から跳ね上がり(+5)、叩きつける(0)。指は開いてから掴む
        y = kp(t, [(0.0, -34.0), (0.2, 5.0), (0.3, 6.0), (0.38, -0.6), (0.44, 0.0)])
        p.p('arm', 0, y, 0)
        p.p('mound', 0, kp(t, [(0.0, -2.5), (0.34, -2.5), (0.4, 0.6), (0.5, 0.0)]), 0)
        lift = kp(t, [(0.0, 0.0), (0.2, -26.0), (0.32, -30.0), (0.4, 4.0), (0.5, 0.0)])
        p.r('hand', lift, 0, 0)
        p.r('forearm', kp(t, [(0.0, -20.0), (0.25, -6.0), (0.4, 2.0), (0.5, 0.0)]), 0, 0)
        spread = kp(t, [(0.0, 0.0), (0.25, -28.0), (0.38, 12.0), (0.5, 0.0)])
        for i in range(4):
            p.r('f%da' % i, spread, 0, 0).r('f%db' % i, spread * 0.6, 0, 0)
        p.r('thumb', spread * 0.5, 0, 0)
        return p

    def idle(t):
        L = 2.0
        p = Pose()
        p.r('forearm', 1.2 * S(t, L), 0, 0.8 * S(t, L, 1, 0.3))
        p.r('hand', -1.5 * S(t, L, 1, 0.2), 0, 0)
        for i in range(4):
            k = 5.0 * max(0.0, S(t, L, 2, i * 0.13))                               # 灰を掻く
            p.r('f%da' % i, -k, 0, 0).r('f%db' % i, k * 0.8, 0, 0)
        for i in range(4):
            p.r('chain%d' % i, 6 * S(t, L, 1, i * 0.2), 0, 4 * S(t, L, 1, 0.5 + i * 0.2))
        p.p('arm', 0, 0.3 * S(t, L, 2), 0)
        return p

    def sink(t):
        p = Pose()
        p.p('arm', 0, kp(t, [(0.0, 0.0), (0.2, 1.5), (0.75, -36.0)]), 0)
        p.r('hand', kp(t, [(0.0, 0.0), (0.25, -14.0), (0.75, -20.0)]), 0, 0)
        for i in range(4):
            p.r('f%da' % i, kp(t, [(0.0, 0.0), (0.3, -18.0)]), 0, 0)
        p.p('mound', 0, kp(t, [(0.0, 0.0), (0.5, 0.0), (0.75, -2.5)]), 0)
        return p

    def shadow(t):
        # 影の手(床下を這う): 腕は灰の下、爪の先だけが床を掻いて進む。根元の灰が盛り上がって揺れる
        L = 1.0
        p = Pose()
        p.p('arm', 0, -27.5 + 0.8 * S(t, L, 2), 0)
        p.r('hand', -12, 0, 0)
        for i in range(4):
            k = 30.0 * max(0.0, S(t, L, 1, i * 0.18))
            p.r('f%da' % i, -10 - k, 0, 0).r('f%db' % i, k * 0.6, 0, 0)
        p.p('mound', 0, -1.2 + 0.5 * S(t, L, 2, 0.3), 0)
        p.s('mound', (1.0 + 0.08 * S(t, L, 2), 1.0, 1.0 + 0.08 * S(t, L, 2, 0.25)))
        return p

    out['shadow'] = sample(1.0, shadow)
    out['emerge'] = sample(EMERGE, emerge, loop=False, hold=True)
    out['idle'] = sample(2.0, idle)
    out['sink'] = sample(SINK, sink, loop=False, hold=True)
    return out


def main():
    from PIL import Image
    for sub in ('geo/entity', 'textures/entity', 'animations/entity'):
        os.makedirs(os.path.join(ASSETS, sub), exist_ok=True)
    os.makedirs(PREVIEW, exist_ok=True)
    m, mats, hurt_y, decals = hand()
    geo = os.path.join(ASSETS, 'geo/entity', NAME + '.geo.json')
    tex = os.path.join(ASSETS, 'textures/entity', NAME + '.png')
    glow = os.path.join(ASSETS, 'textures/entity', NAME + '_glowmask.png')
    seed = sum(ord(c) * (i + 1) for i, c in enumerate(NAME)) & 0xFFFF
    info = vanilla_geo.export(m, NAME, mats, geo, tex, glow, decals=decals, seed=seed, hurt_y=hurt_y, bounds=(3, 3))
    anim = os.path.join(ASSETS, 'animations/entity', NAME + '.animation.json')
    an = anims()
    write(anim, NAME, an)
    shots = []
    for (yaw, pitch) in ((200, 15), (270, 8), (20, 20), (150, 45)):
        p = os.path.join(PREVIEW, '_%s_%d.png' % (NAME, len(shots)))
        shot(geo, tex, p, yaw, pitch, 360, glow_path=glow)
        shots.append(p)
    for name, tt in (('emerge', 0.22), ('emerge', 0.38), ('sink', 0.5), ('shadow', 0.3)):
        pose, pos = anim_pose(anim, 'animation.%s.%s' % (NAME, name), tt)
        p = os.path.join(PREVIEW, '_%s_%d.png' % (NAME, len(shots)))
        shot(geo, tex, p, 250, 12, 360, pose, pos, glow)
        shots.append(p)
    sheet = Image.new('RGB', (360 * len(shots), 360))
    for i, p in enumerate(shots):
        sheet.paste(Image.open(p).convert('RGB'), (360 * i, 0))
        os.remove(p)
    sheet.save(os.path.join(PREVIEW, 'mob_%s.png' % NAME))
    print(NAME, info['bones'], info['size'], 'faces', info['faces'])


if __name__ == '__main__':
    main()
