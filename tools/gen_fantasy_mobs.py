"""ファンタジーの敵 22 体(2026-12-10。依頼者が絵を承認)の模型・絵・動き・技の時刻の表・スポーンエッグのモデルを書く。

形は tools/fantasy_models.py。動きは仮(待機・歩き・反応・死亡・技の大まかな振り)。作り込みは別の会話(依頼者の決定)。
技の時刻はここが正: data/mmmo/rpg/mob_moves/<id>.json と Java の Move.timing を同じ数にする(Java は mob/kinds/ の各クラス)。

使い方: python tools/gen_fantasy_mobs.py [id ...]   (プレビューは tools/preview/fantasy_<id>.png)
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import fantasy_models as F  # noqa: E402
import vanilla_geo  # noqa: E402
from anim_lib import Pose, S, kp, sample, write  # noqa: E402
import gen_mobs  # noqa: E402

ROOT = os.path.join(HERE, '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
PREVIEW = os.path.join(HERE, 'preview')

# 技の型ごとの時刻(溜め, 発動, 硬直 tick)
T_SWIPE, T_HEAVY, T_SLAM, T_BOLT, T_CHARGE = (12, 4, 14), (16, 4, 18), (24, 4, 26), (14, 2, 12), (18, 12, 22)
TIMES = {'swipe': T_SWIPE, 'heavy': T_HEAVY, 'slam': T_SLAM, 'bolt': T_BOLT, 'charge': T_CHARGE}

# id → (組み立て, 方向, 被弾の支点の高さ, 浮く/飛ぶ, [(技の名前, 型)])
SPEC = {
    'rolling_stone': (F.rolling_stone, 'base', 12.0, False, [('punch', 'swipe'), ('roll', 'charge')]),
    'flower_pixie': (F.flower_pixie, 'base', 14.0, True, [('pollen', 'bolt'), ('slap', 'swipe')]),
    'mandragora': (F.mandragora, 'base', 12.0, False, [('claw', 'swipe'), ('scream', 'slam')]),
    'chest_mimic': (F.chest_mimic, 'dark', 14.0, False, [('bite', 'heavy'), ('lunge', 'charge')]),
    'dryad': (F.dryad, 'base', 10.0, False, [('thorn', 'bolt'), ('roots', 'slam')]),
    'centaur_archer': (F.centaur_archer, 'base', 10.0, False, [('arrow', 'bolt'), ('trample', 'charge')]),
    'black_unicorn': (F.black_unicorn, 'dark', 10.0, False, [('kick', 'swipe'), ('gore', 'charge'), ('curse', 'slam')]),
    'lamp_djinn': (F.lamp_djinn, 'base', 10.0, True, [('heat', 'bolt'), ('punch', 'swipe')]),
    'glass_golem': (F.glass_golem, 'base', 12.0, False, [('smash', 'heavy'), ('shatter', 'slam')]),
    'lamia': (F.lamia, 'base', 12.0, False, [('thrust', 'swipe'), ('constrict', 'charge')]),
    'manticore': (F.manticore, 'dark', 10.0, False, [('claw', 'swipe'), ('sting', 'heavy'), ('spines', 'bolt')]),
    'rime_elemental': (F.rime_elemental, 'base', 12.0, True, [('icicle', 'bolt'), ('frost_ring', 'slam')]),
    'blizzard_harpy': (F.blizzard_harpy, 'base', 12.0, True, [('talon', 'swipe'), ('dive', 'charge')]),
    'griffon': (F.griffon, 'base', 10.0, True, [('rake', 'swipe'), ('pounce', 'charge'), ('gale', 'slam')]),
    'frost_giant': (F.frost_giant, 'dark', 2.0, False, [('club', 'heavy'), ('quake', 'slam')]),
    'mire_troll': (F.mire_troll, 'dark', 12.0, False, [('smash', 'heavy'), ('pound', 'slam')]),
    'banshee': (F.banshee, 'dark', 12.0, True, [('claw', 'swipe'), ('wail', 'slam')]),
    'mire_lich': (F.mire_lich, 'dark', 12.0, True, [('curse', 'bolt'), ('grave', 'slam')]),
    'mire_hydra': (F.mire_hydra, 'dark', 10.0, False, [('bite', 'swipe'), ('venom', 'bolt'), ('thrash', 'slam')]),
    'ash_ifrit': (F.ash_ifrit, 'dark', 10.0, False, [('punch', 'swipe'), ('pillar', 'slam')]),
    'obsidian_gargoyle': (F.obsidian_gargoyle, 'dark', 12.0, True, [('claw', 'swipe'), ('swoop', 'charge')]),
    'chimera': (F.chimera, 'dark', 10.0, False, [('maul', 'swipe'), ('fire', 'bolt'), ('ram', 'charge')]),
}


def build(ident):
    fn, st, hy, fly, moves = SPEC[ident]
    b = fn(st) if fn in (F.mandragora, F.manticore, F.lamp_djinn, F.mire_lich) else fn()
    return b, hy, fly, moves


# ------------------------------------------------------------------ 動き(仮)
def anims(ident, bones, hy, fly, moves):
    has = bones.__contains__
    tails = sorted(n for n in bones if n.startswith('tail'))
    wings = [n for n in ('wing_l', 'wing_r') if has(n)]
    quad = has('leg_fl')
    biped = has('thigh_l')
    legs_x = [n for n in bones if n.startswith('leg_') and n[4:] in ('l0', 'l1', 'l2', 'r0', 'r1', 'r2')]   # 宝箱の虫の脚
    arm = 'arm_r' if has('arm_r') else None
    flap = 14 if fly else 4

    def base(p, t, L, amp):
        p.p('body', y=(0.9 if fly else 0.25) * amp * S(t, L))
        if has('head'): p.r('head', x=2 * S(t, L, 1, 0.25))
        if has('torso'): p.r('torso', x=1.5 * S(t, L, 1, 0.1))
        for i, n in enumerate(tails): p.r(n, y=6 * S(t, L, 1, i * 0.12))
        for n in wings: p.r(n, z=(flap if n == 'wing_l' else -flap) * amp * S(t, L, 2 if fly else 1))
        for s in ('l', 'r'):
            if has('arm_' + s): p.r('arm_' + s, z=(2 if s == 'l' else -2) * S(t, L))
        return p

    def idle(t):
        return base(Pose(), t, 2.0, 1.0)

    def walk(t):
        L = 1.0
        a = 28 * S(t, L)
        p = base(Pose(), t, L / 2, 1.4)
        if biped:
            p.r('thigh_l', x=a).r('thigh_r', x=-a)
            if has('shin_l'): p.r('shin_l', x=max(0.0, -a) * 0.9).r('shin_r', x=max(0.0, a) * 0.9)
            for s, k in (('l', -1), ('r', 1)):
                if has('arm_' + s): p.r('arm_' + s, x=k * a * 0.6)
        if quad:
            p.r('leg_fl', x=a).r('leg_hr', x=a).r('leg_fr', x=-a).r('leg_hl', x=-a)
        for i, n in enumerate(sorted(legs_x)):
            p.r(n, y=18 * S(t, L, 1, i * 0.33))
        if not biped and not quad and not legs_x and has('arm_l'):
            p.r('arm_l', x=-8 * S(t, L)).r('arm_r', x=8 * S(t, L))
        return p

    def collapse(p, k, dead):
        drop = (24 - hy) * 0.35 if hy > 4 else 6.0
        p.p('root', y=-drop * k).r('hurt', x=14 * k)
        if has('torso'): p.r('torso', x=18 * k)
        if has('head'): p.r('head', x=(16 + 12 * dead) * k)
        if biped:
            p.r('thigh_l', x=-40 * k).r('thigh_r', x=-30 * k)
            if has('shin_l'): p.r('shin_l', x=70 * k).r('shin_r', x=60 * k)
        if quad:
            for n in ('leg_fl', 'leg_fr'): p.r(n, x=-50 * k)
            for n in ('leg_hl', 'leg_hr'): p.r(n, x=50 * k)
        for s, sx in (('l', 1), ('r', -1)):
            if has('arm_' + s): p.r('arm_' + s, x=25 * k, z=sx * -12 * k)
        for n in wings: p.r(n, z=(30 if n == 'wing_l' else -30) * k)
        return p

    out = {'idle': sample(2.0, idle), 'walk': sample(1.0, walk)}
    out.update(gen_mobs.reactions(collapse=collapse))

    for name, kind in moves:
        w, a, r = (x / 20.0 for x in TIMES[kind])
        L = w + a + r

        def fn(t, kind=kind, w=w, a=a, r=r, L=L):
            # 0 → 1 溜め、1 → 2 振り切り、2 → 0 戻り
            k = kp(t, [(0, 0.0), (w, 1.0), (w + min(a, 0.12), 2.0), (w + a + r * 0.4, 2.0), (L, 0.0)])
            wind = min(1.0, k)
            hit = max(0.0, k - 1.0)
            p = base(Pose(), t, 2.0, 0.5)
            if kind in ('swipe', 'heavy'):
                big = 1.3 if kind == 'heavy' else 1.0
                if arm:
                    p.r(arm, x=(-110 * wind + 140 * hit) * big, z=-15 * wind)
                    if has('forearm_r'): p.r('forearm_r', x=-30 * wind + 30 * hit)
                    if has('torso'): p.r('torso', y=-15 * wind + 30 * hit)
                elif has('head'):
                    p.r('head', x=(-20 * wind + 40 * hit) * big)
                    if has('jaw'): p.r('jaw', x=30 * wind - 25 * hit)
                    if has('lid'): p.r('lid', x=-25 * wind + 45 * hit)
                    if has('stinger'): p.r('stinger', x=-30 * wind + 60 * hit)
                    for n in ('head_l', 'head_c', 'head_r'):
                        if has(n): p.r(n, x=-25 * wind + 50 * hit)
                    p.p('body', z=-1.5 * hit)
                else:
                    p.r('body', x=-10 * wind + 20 * hit)
            elif kind == 'slam':
                for s in ('l', 'r'):
                    if has('arm_' + s): p.r('arm_' + s, x=-160 * wind + 170 * hit)
                if has('torso'): p.r('torso', x=-15 * wind + 35 * hit)
                p.p('body', y=2.5 * wind - 3.5 * hit)
                for n in wings: p.r(n, z=(-35 if n == 'wing_l' else 35) * wind + (50 if n == 'wing_l' else -50) * hit)
                if has('head'): p.r('head', x=-15 * wind + 20 * hit)
            elif kind == 'bolt':
                if arm:
                    p.r(arm, x=-60 * wind - 30 * hit)
                    if has('staff'): p.r('staff', x=-20 * wind)
                if has('head'): p.r('head', x=-12 * wind + 18 * hit)
                for n in ('head_l', 'head_c', 'head_r', 'snake_head'):
                    if has(n): p.r(n, x=-20 * wind + 30 * hit)
                if has('jaw'): p.r('jaw', x=25 * hit)
            elif kind == 'charge':
                lean = min(1.0, wind + hit)
                p.r('body', x=8 * lean).p('body', y=-1.0 * wind)
                if has('head'): p.r('head', x=15 * lean)
                act = 1.0 if w <= t <= w + a else 0.0
                g = 35 * S(t, 0.35) * act
                if biped: p.r('thigh_l', x=g).r('thigh_r', x=-g)
                if quad: p.r('leg_fl', x=g).r('leg_hr', x=g).r('leg_fr', x=-g).r('leg_hl', x=-g)
                for n in wings: p.r(n, z=(-40 if n == 'wing_l' else 40) * lean)
                if arm: p.r(arm, x=-70 * lean)
            return p
        out[name] = sample(L, fn, loop=False)
    return out


def main(only):
    os.makedirs(PREVIEW, exist_ok=True)
    for ident in SPEC:
        if only and ident not in only:
            continue
        b, hy, fly, moves = build(ident)
        geo = os.path.join(ASSETS, 'geo/entity', ident + '.geo.json')
        tex = os.path.join(ASSETS, 'textures/entity', ident + '.png')
        glow = os.path.join(ASSETS, 'textures/entity', ident + '_glowmask.png')
        vanilla_geo.export(b.m, ident, b.mats, geo, tex, glow, decals=b.dec, hurt_y=hy, bounds=(4, 4))
        bones = {bn['name'] for bn in json.load(open(geo))['minecraft:geometry'][0]['bones']}
        write(os.path.join(ASSETS, 'animations/entity', ident + '.animation.json'), ident, anims(ident, bones, hy, fly, moves))
        table = {n: dict(zip(('windup', 'active', 'recover'), TIMES[k])) for n, k in moves}
        json.dump(table, open(os.path.join(RPG, 'mob_moves', ident + '.json'), 'w', encoding='utf-8'), indent=2)
        egg = os.path.join(ASSETS, 'models/item', ident + '_spawn_egg.json')
        json.dump({'parent': 'minecraft:item/template_spawn_egg'}, open(egg, 'w'), indent=2)
        try:
            import geoshot
            geoshot.shot(geo, tex, os.path.join(PREVIEW, 'fantasy_%s.png' % ident), yaw=205, pitch=15, size=420, glow_path=glow)
        except Exception as e:  # プレビューの失敗は書き出しを止めない
            print('preview', ident, e)


if __name__ == '__main__':
    main(sys.argv[1:])
