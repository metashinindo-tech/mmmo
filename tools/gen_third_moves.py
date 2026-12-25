#!/usr/bin/env python3
"""狩場の敵 32 種(と、その変種 4 種)の 3 つ目の技の動き(依頼者の決定 2026-12-24「全部」)。

今ある動き(assets/mmmo/animations/entity)の姿を素材にして、溜め → 発動 → 硬直を組み直す(左右の写し・ひねり・かがみ・すぼみを足す)。
動きの考え方: 構えは体を縮めて止め、打つ所は 1〜2 tick で抜き、打った形を残す。何度も打つ技は、打つたびに左右か高さを変える。
技の型は Java の mob/ai/ThirdMoves、時刻はここの表 = rpg/mob_moves(Java の timing と同じ)。
gen_mobs.py・gen_fantasy_mobs.py・mob_variants.py が動きの JSON を書き直した後は、これも実行する。
使い方: python3 tools/gen_third_moves.py [名前...]   --view = tools/preview/third_<名前>.png も出す
"""
import json, math, os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
A = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
MOVES = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg/mob_moves')

# 名前: (技, 型, (溜め, 発動, 硬直), 回数, 間)
TABLE = {
    'ash_ifrit': ('firerun', 'line', (20, 23, 20), 5, 3),
    'bandit': ('feint', 'lure', (8, 24, 18), 0, 0),
    'banshee': ('haunt', 'vanish', (14, 18, 20), 0, 0),
    'blizzard_harpy': ('gale', 'gust', (18, 6, 18), 0, 0),
    'centaur_archer': ('volley', 'rain', (18, 37, 16), 3, 10),
    'chest_mimic': ('coins', 'rain', (20, 41, 22), 4, 8),
    'coin_jackal': ('cry', 'cry', (14, 10, 12), 0, 0),
    'dryad': ('bramble', 'puddle', (18, 4, 14), 0, 0),
    'dust_wraith': ('sandrun', 'line', (16, 23, 20), 5, 3),
    'flower_bee': ('cry', 'cry', (16, 10, 10), 0, 0),
    'flower_pixie': ('mend', 'mend', (26, 6, 14), 0, 0),
    'frost_giant': ('avalanche', 'line', (26, 31, 26), 5, 5),
    'frost_sprite': ('petals', 'nova', (22, 5, 20), 0, 0),
    'frozen_keeper': ('locked', 'guard', (10, 44, 22), 0, 0),
    'glass_golem': ('shards', 'nova', (24, 5, 22), 0, 0),
    'hollow_man': ('cry', 'cry', (20, 10, 16), 0, 0),
    'lamia': ('flurry', 'lanes', (12, 32, 18), 3, 10),
    'lamp_djinn': ('smoke', 'vanish', (12, 18, 20), 0, 0),
    'mandragora': ('dig', 'vanish', (16, 18, 20), 0, 0),
    'meadow_slime': ('hops', 'hops', (12, 27, 18), 3, 9),
    'mire_lich': ('gravefire', 'rain', (22, 44, 20), 4, 9),
    'mire_troll': ('mud', 'puddle', (20, 4, 20), 0, 0),
    'moss_wolf': ('cry', 'cry', (14, 10, 10), 0, 0),
    'obsidian_gargoyle': ('statue', 'guard', (10, 50, 20), 0, 0),
    'peat_walker': ('bog', 'puddle', (18, 4, 20), 0, 0),
    'rime_elemental': ('icerun', 'line', (18, 26, 20), 6, 3),
    'rolling_stone': ('bounce', 'hops', (14, 18, 22), 2, 9),
    'salt_scorpion': ('burrow', 'vanish', (16, 18, 20), 0, 0),
    'sapling_sentinel': ('sweep', 'twice', (16, 17, 22), 2, 14),
    'spore_fungus': ('bonk', 'hops', (10, 18, 16), 2, 9),
    'thorn_spider': ('webbing', 'puddle', (16, 4, 14), 0, 0),
    'wisp': ('flicker', 'vanish', (10, 18, 18), 0, 0),
    'jar_bandit': ('feint', 'lure', (8, 24, 18), 0, 0),
    'hourglass_bandit': ('feint', 'lure', (8, 24, 18), 0, 0),
    'mesa_jackal': ('cry', 'cry', (14, 10, 12), 0, 0),
    'bolt_jackal': ('cry', 'cry', (14, 10, 12), 0, 0),
}


# ---------------------------------------------------------------- 姿(骨 → 種類 → 値)
def at(an, t):
    out = {}
    for b, chs in an['bones'].items():
        for ch, keys in chs.items():
            if not isinstance(keys, dict):
                out.setdefault(b, {})[ch] = [float(x) for x in keys]
                continue
            ks = sorted(keys, key=float)
            a = max([k for k in ks if float(k) <= t + 1e-9] or [ks[0]], key=float)
            c = min([k for k in ks if float(k) >= t - 1e-9] or [ks[-1]], key=float)
            va, vc = (x if isinstance(x, list) else x.get('vector') or x.get('post') for x in (keys[a], keys[c]))
            f = 0.0 if float(c) <= float(a) else (t - float(a)) / (float(c) - float(a))
            out.setdefault(b, {})[ch] = [x + (y - x) * f for x, y in zip(va, vc)]
    return out


ZERO = {'rotation': (0, 0, 0), 'position': (0, 0, 0), 'scale': (1, 1, 1)}


def mix(a, b, w):
    out = {}
    for bone in set(a) | set(b):
        for ch in set(a.get(bone, {})) | set(b.get(bone, {})):
            x, y = a.get(bone, {}).get(ch, ZERO[ch]), b.get(bone, {}).get(ch, ZERO[ch])
            out.setdefault(bone, {})[ch] = [p + (q - p) * w for p, q in zip(x, y)]
    return out


def add(a, *offs):
    out = {b: {c: list(v) for c, v in chs.items()} for b, chs in a.items()}
    for o in offs:
        for bone, chs in o.items():
            for ch, v in chs.items():
                cur = out.setdefault(bone, {}).get(ch, list(ZERO[ch]))
                out[bone][ch] = [x * y for x, y in zip(cur, v)] if ch == 'scale' else [x + y for x, y in zip(cur, v)]
    return out


def R(**k): return {b: {'rotation': v} for b, v in k.items()}
def T(**k): return {b: {'position': v} for b, v in k.items()}
def S(**k): return {b: {'scale': v if isinstance(v, tuple) else (v, v, v)} for b, v in k.items()}


def swap(n):
    for a, b in (('_l', '_r'), ('_fl', '_fr'), ('_hl', '_hr')):
        for x, y in ((a, b), (b, a)):
            i = n.rfind(x)
            if i >= 0 and (i + len(x) == len(n) or n[i + len(x):].isdigit()): return n[:i] + y + n[i + len(x):]
    return n


def mirror(p):
    out = {}
    for b, chs in p.items():
        for ch, v in chs.items():
            out.setdefault(swap(b), {})[ch] = [v[0], -v[1], -v[2]] if ch == 'rotation' else [-v[0], v[1], v[2]] if ch == 'position' else list(v)
    return out


def smooth(k): return k * k * (3 - 2 * k)


class Mob:
    def __init__(self, name):
        self.name = name
        self.path = os.path.join(A, 'animations/entity', name + '.animation.json')
        self.raw = open(self.path, encoding='utf-8').read()
        self.file = json.loads(self.raw)
        self.anims = self.file['animations']
        self.times = json.load(open(os.path.join(MOVES, name + '.json'), encoding='utf-8'))
        geo = json.load(open(os.path.join(A, 'geo/entity', name + '.geo.json'), encoding='utf-8'))['minecraft:geometry'][0]
        self.bones = {b['name']: b for b in geo['bones']}
        self.rest = at(self.clip('idle'), 0)
        own = [m for m in self.times if m != TABLE[name][0]]
        self.s, self.g = own[0], own[1]   # 1 つ目 = 小さい技、2 つ目 = 大きい技
        if name in ('lamp_djinn', 'flower_pixie'): self.s, self.g = own[1], own[0]

    def clip(self, n): return self.anims['animation.%s.%s' % (self.name, n)]
    def W(self, c): return at(self.clip(c), self.times[c]['windup'] / 20 - 0.04)
    def H(self, c): return at(self.clip(c), (self.times[c]['windup'] + self.times[c]['active']) / 20)
    def has(self, *b): return all(x in self.bones for x in b)

    def crouch(self, deg):
        # 足を地面に付けたまま、腰を落とす
        o = {}
        for s in 'lr':
            if not self.has('thigh_' + s, 'shin_' + s): return T(body=(0, -deg / 25, 0)) if self.has('body') else {}
            o.update(R(**{'thigh_' + s: (-deg, 0, 0), 'shin_' + s: (2 * deg, 0, 0)}))
            if self.has('foot_' + s): o.update(R(**{'foot_' + s: (-deg, 0, 0)}))
        foot = self.bones['foot_l']['pivot'][1] if self.has('foot_l') else 0
        o.update(T(body=(0, -(self.bones['thigh_l']['pivot'][1] - foot) * (1 - math.cos(math.radians(deg))), 0)))
        return o

    def only(self, *offs):
        # その敵にある骨だけの足し
        out = {}
        for o in offs:
            for b, chs in o.items():
                if b in self.bones: out.setdefault(b, {}).update(chs)
        return out


# ---------------------------------------------------------------- 型ごとの組み立て: [(tick, 姿, 速さ)]。速さ = その姿へ入る形(s なめらか・f 抜く)
def keys(m, arch, w, a, r, n, gap):
    rest, name, o = m.rest, m.name, m.only
    W, H, s, g = m.W, m.H, m.s, m.g
    end = w + a + r
    BACK = o(R(torso=(-14, 0, 0), head=(-8, 0, 0)))
    LEAN = o(R(torso=(20, 0, 0), head=(-14, 0, 0)))
    WIDE = o(R(arm_l=(-20, 0, -95), arm_r=(-20, 0, 95), forearm_l=(-15, 0, 0), forearm_r=(-15, 0, 0), torso=(-14, 0, 0), head=(-16, 0, 0), jaw=(26, 0, 0), wing_l=(0, 0, -30), wing_r=(0, 0, 30)))
    HUG = o(R(arm_l=(-70, 35, 20), arm_r=(-70, -35, -20), forearm_l=(-65, 0, 0), forearm_r=(-65, 0, 0), torso=(26, 0, 0), head=(16, 0, 0), wing_l=(0, 45, 20), wing_r=(0, -45, -20)))
    k = [(0, rest, 's')]
    if arch == 'twice':   # 右から大きく薙ぎ、体を返して左から
        c = add(rest, o(R(torso=(4, -38, -6), head=(0, 26, 0), arm_l=(-55, 0, -40), arm_r=(-70, 0, 55), forearm_l=(-20, 0, 0), forearm_r=(-20, 0, 0))), m.crouch(14))
        h = add(rest, o(R(torso=(14, 40, 6), head=(-6, -22, 0), arm_l=(-75, 0, -20), arm_r=(-75, 0, 15), forearm_l=(-8, 0, 0), forearm_r=(-8, 0, 0))), m.crouch(20))
        k += [(w * .75, c, 's'), (w, add(c, o(R(torso=(0, -6, 0)))), 's'), (w + 2, h, 'f'), (w + gap - 5, add(h, o(R(torso=(0, 8, 0)))), 's'), (w + gap + 1, mirror(h), 'f'), (w + a + 3, mirror(h), 's')]
    elif arch == 'line':
        up, hit = add(W(g), BACK), add(H(g), LEAN, m.crouch(26))
        k += [(w * .6, W(g), 's'), (w, up, 's'), (w + 2, hit, 'f'), (w + a * .6, add(hit, o(R(torso=(4, 0, 0)))), 's'), (w + a, hit, 's')]
    elif arch == 'rain':
        if name == 'chest_mimic':   # 体を縮めては蓋を跳ね上げ、硬貨を噴く
            shut = add(rest, o(T(body=(0, -1.2, 0)), S(body=(1.12, .84, 1.12))))
            k += [(w * .7, shut, 's'), (w, shut, 's')]
            for i in range(n):
                b = w + i * gap
                k += [(b + 2, add(rest, o(R(body=(-16, 14 * (-1) ** i, 0), lid=(-58, 0, 0), tongue=(-24, 0, 0)))), 'f'),
                      (b + gap - 1, add(rest, o(R(lid=(-20, 0, 0)), T(body=(0, -.8, 0)), S(body=(1.06, .92, 1.06)))), 's')]
        else:
            bow = name == 'centaur_archer'
            up = add(H('arrow'), o(R(torso=(-26, 0, 0), head=(-12, 0, 0), arm_l=(-96, 0, 0)))) if bow else add(W(g), BACK)
            k += [(w * .7, up, 's'), (w, add(up, o(R(torso=(-5, 0, 0)))), 's')]
            for i in range(n):
                b, d = w + i * gap, (-1) ** i
                k += [(b + 2, add(up, o(R(torso=(16, 12 * d, 0), head=(-8, -8 * d, 0), arm_r=(25 if bow else 40, 0, 0)))), 'f'), (b + gap - 1, add(up, o(R(torso=(0, -8 * d, 0)))), 's')]
        k += [(w + a, k[-1][1], 's')]
    elif arch == 'puddle':
        if name == 'thorn_spider':
            c, h = add(W('web'), o(R(abdomen=(-18, 0, 0), body=(6, 0, 0)))), add(H('web'), o(R(abdomen=(-40, 0, 0))))
            k += [(w * .5, W('web'), 's'), (w * .75, add(c, o(R(abdomen=(12, 0, 0)))), 's'), (w, c, 's'), (w + 2, h, 'f'), (w + a + 3, h, 's')]
        else:   # 地面からすくい上げて、放る
            scoop = add(rest, o(R(torso=(44, -14, 0), head=(-20, 8, 0), arm_r=(-20, 0, 6), arm_l=(-30, 0, -8), forearm_r=(-18, 0, 0))), m.crouch(34))
            c = W(s) if name != 'dryad' else add(W(g), {})
            h = H(s) if name != 'dryad' else H(g)
            k += [(w * .45, scoop, 's'), (w * .8, add(c, BACK), 's'), (w, add(c, BACK, o(R(torso=(-6, -8, 0)))), 's'), (w + 2, add(h, LEAN), 'f'), (w + a + 4, add(h, LEAN), 's')]
    elif arch == 'gust':
        c = add(rest, o(R(body=(-18, 0, 0), wing_l=(0, -24, -72), wing_r=(0, 24, 72), wingtip_l=(0, 0, -22), wingtip_r=(0, 0, 22), head=(10, 0, 0), tail=(18, 0, 0)), T(body=(0, 3, 2))))
        h = add(rest, o(R(body=(20, 0, 0), wing_l=(0, 62, 24), wing_r=(0, -62, -24), wingtip_l=(0, 26, 14), wingtip_r=(0, -26, -14), head=(-16, 0, 0), thigh_l=(-20, 0, 0), thigh_r=(-20, 0, 0)), T(body=(0, 1, -2))))
        k += [(w * .4, mix(rest, h, .4), 's'), (w * .85, c, 's'), (w, add(c, o(T(body=(0, .8, .5)))), 's'), (w + 2, h, 'f'), (w + a + 4, add(h, o(R(wing_l=(0, 6, 0), wing_r=(0, -6, 0)))), 's')]
    elif arch == 'nova':
        if m.has('arm_l'):
            c, h = add(rest, HUG, m.crouch(30)), add(rest, WIDE)
        else:   # 浮く精: 芯を絞ってから、花びらを外へ飛ばす
            c = add(rest, o(S(body=.62, orbit=.5), T(body=(0, 1.5, 0))))
            h = add(rest, o(S(body=(1.35, .9, 1.35), orbit=1.9, orbit2=1.9), R(orbit=(0, 160, 0), orbit2=(0, -160, 0), lick_l=(0, 0, 50), lick_r=(0, 0, -50))))
        k += [(w * .8, c, 's'), (w, add(c, o(R(torso=(4, 0, 0)))), 's'), (w + 2, h, 'f'), (w + a + 6, h, 's')]
    elif arch == 'guard':
        c, deep = add(rest, HUG, m.crouch(28)), add(rest, HUG, m.crouch(38), o(R(torso=(10, 0, 0))))
        k += [(w, c, 's')] + [(w + (a - 14) * i / 4, add(c, o(R(torso=(1.5 * (-1) ** i, 0, 0)))), 's') for i in range(1, 4)]
        k += [(w + a - 6, deep, 's'), (w + a - 1, add(rest, WIDE), 'f'), (w + a + 6, add(rest, WIDE), 's')]
    elif arch == 'cry':
        if m.has('neck'):   # 四つ足: 沈んでから、喉を空へ
            low = add(rest, o(R(neck=(22, 0, 0), head=(10, 0, 0), chest=(4, 0, 0), tail1=(-18, 0, 0))))
            up = add(rest, o(R(neck=(-46, 0, 0), head=(-26, 0, 0), jaw=(24, 0, 0), chest=(-7, 0, 0), ear_l=(-34, 0, 0), ear_r=(-34, 0, 0), tail1=(-16, 0, 0), tail2=(-12, 0, 0))))
            sway = o(R(neck=(-4, 6, 0), jaw=(8, 0, 0)))
        elif name == 'flower_bee':   # 8 の字の踊り
            low = add(rest, o(R(body=(0, -34, 14), abdomen=(-18, 0, 0)), T(body=(-3, 1, 0))))
            up = add(rest, o(R(body=(0, 34, -14), abdomen=(-30, 0, 0)), T(body=(3, 3, 0))))
            sway = o(R(body=(0, -68, 28)), T(body=(-6, -1, 0)))
        else:
            low = add(rest, HUG, m.crouch(16))
            up = add(rest, o(R(torso=(-20, 0, 0), head=(-32, 0, 0), jaw=(34, 0, 0), arm_l=(12, 0, -34), arm_r=(12, 0, 34), forearm_l=(-12, 0, 0), forearm_r=(-12, 0, 0))))
            sway = o(R(torso=(-3, 8, 0), head=(0, 8, 0)))
        if name == 'flower_bee': k += [(w * .3, low, 's'), (w * .55, up, 's'), (w * .8, low, 's')]
        else: k += [(w * .65, low, 's')]
        k += [(w + 1, up, 'f'), (w + a * .5, add(up, {b: {c: v for c, v in chs.items()} for b, chs in sway.items()}), 's'), (w + a, up, 's')]
    elif arch == 'mend':
        c = add(rest, o(R(arm_l=(-70, 25, 0), arm_r=(-70, -25, 0), torso=(10, 0, 0), head=(14, 0, 0)), T(body=(0, 1.5, 0))))
        h = add(rest, o(R(arm_l=(-140, 0, -40), arm_r=(-140, 0, 40), torso=(-10, 0, 0), head=(-18, 0, 0)), T(body=(0, 5, 0))))
        k += [(w * .35, c, 's'), (w * .6, add(c, {'body': {'rotation': (0, 14, 0), 'position': (0, 1, 0)}}), 's'), (w * .88, add(c, R(body=(0, -14, 0))), 's'), (w + 2, h, 'f'), (w + a + 4, h, 's')]
    elif arch == 'vanish':
        dig = name in ('salt_scorpion', 'mandragora')   # 地面へ潜る(ほかは、体をすぼめて消える)
        gone = add(rest, {'body': {'position': (0, -26, 0), 'scale': (.6, .6, .6)}} if dig else {'body': {'position': (0, -3, 0), 'scale': (.05, .05, .05)}})
        dip = add(rest, o(R(torso=(18, 0, 0), head=(12, 0, 0)), S(body=(1.1, .88, 1.1))))
        coil, hit = (W(g), H(g)) if name in ('salt_scorpion', 'wisp') else (add(W(s), BACK), add(H(s), LEAN))
        k += [(w * .5, dip, 's'), (w - 1, gone, 'f'), (w + 3, gone, 's'), (w + 8, coil, 'f'), (w + 13, add(coil, o(R(torso=(-5, 0, 0)))), 's'), (w + 16, hit, 'f'), (w + a + 4, hit, 's')]
    elif arch == 'lanes':
        k += [(w, add(W(s), BACK), 's')]
        for i in range(n):
            b, d = w + i * gap, (-1) ** i
            side = o({'torso': {'rotation': (0, 10 * d, 6 * d)}, 'head': {'rotation': (0, -8 * d, 0)}, 'body': {'position': (1.2 * d, 0, 0)}})
            k += [(b + gap - 4, add(W(s), side), 's'), (b + gap, add(H(s), side, o({'torso': {'rotation': (16, 0, 0)}, 'arm_r': {'rotation': (-82, 0, 0)}, 'body': {'position': (0, 0, -3)}})), 'f')]
        k += [(w + a + 3, k[-1][1], 's')]
    elif arch == 'lure':
        c = add(rest, o(R(torso=(16, 0, 0), head=(-8, 0, 0))), m.crouch(26))
        hop = add(rest, o(R(torso=(-16, 0, 0), head=(8, 0, 0), arm_l=(-30, 0, -35), arm_r=(-20, 0, 30), thigh_l=(-34, 0, 0), shin_l=(46, 0, 0), thigh_r=(-12, 0, 0), shin_r=(40, 0, 0))))
        low = add(W(s), o(R(torso=(20, 0, 0), head=(-14, 0, 0))), m.crouch(36))
        dash = add(W(s), o(R(torso=(34, 0, 0), head=(-26, 0, 0), thigh_l=(-46, 0, 0), shin_l=(30, 0, 0), thigh_r=(38, 0, 0), shin_r=(26, 0, 0))))
        cut = add(H(s), LEAN, m.crouch(20))
        k += [(w, c, 's'), (w + 3, hop, 'f'), (w + 8, low, 's'), (w + 15, add(low, o(R(torso=(4, -8, 0)))), 's'), (w + 17, dash, 'f'), (w + 21, dash, 's'), (w + 23, cut, 'f'), (w + a + 4, cut, 's')]
    elif arch == 'hops':
        soft = name == 'meadow_slime'
        flat = add(rest, o(S(body=(1.22, .7, 1.22) if soft else (1.07, .9, 1.07))), {} if soft else LEAN, {} if soft or not m.has('thigh_l') else m.crouch(30))
        tall = add(rest, o(S(body=(.84, 1.26, .84) if soft else (.97, 1.05, .97))), {} if soft else o(R(arm_l=(-60, 0, -40), arm_r=(-60, 0, 40), torso=(-10, 0, 0), thigh_l=(-40, 0, 0), thigh_r=(-40, 0, 0), shin_l=(50, 0, 0), shin_r=(50, 0, 0), lid=(-14, 0, 0))))
        k += [(w * .7, flat, 's'), (w, flat, 's')]
        for i in range(n):
            b, turn = w + i * gap, R(body=(0, 0, 9 * (-1) ** i))
            k += [(b + 3, add(tall, turn), 'f'), (b + 6, add(tall, turn), 's'), (b + 8, flat, 'f')]
        k += [(w + a + 5, flat, 's')]
    k.append((end, rest, 's'))
    return k


def build(m):
    move, arch, (w, a, r), n, gap = TABLE[m.name]
    ks, end = keys(m, arch, w, a, r, n, gap), w + a + r
    for i in range(1, len(ks)): assert ks[i][0] > ks[i - 1][0] - 1e-6, (m.name, [x[0] for x in ks])

    def pose(t):
        for (t0, p0, _), (t1, p1, kind) in zip(ks, ks[1:]):
            if t <= t1 + 1e-9:
                f = 1.0 if t1 <= t0 else (t - t0) / (t1 - t0)
                return mix(p0, p1, smooth(f) if kind == 's' else 1 - (1 - f) ** 2)
        return ks[-1][1]
    bones = {}
    for t in range(end + 1):
        for b, chs in pose(t).items():
            for ch, v in chs.items(): bones.setdefault(b, {}).setdefault(ch, {})['%.4g' % (t / 20)] = [round(x, 2) for x in v]
    for b in list(bones):
        for ch in list(bones[b]):
            d = bones[b][ch]
            ts = list(d)
            if all(max(abs(x - y) for x, y in zip(v, ZERO[ch])) < .02 for v in d.values()):
                del bones[b][ch]
                continue
            slack = .01 if ch == 'scale' else .15
            keep = [ts[0]] + [ts[i] for i in range(1, len(ts) - 1) if any(abs(2 * d[ts[i]][j] - d[ts[i - 1]][j] - d[ts[i + 1]][j]) > slack for j in range(3))] + [ts[-1]]   # まっすぐ動く間のキーは省く
            bones[b][ch] = {x: d[x] for x in keep}
        if not bones[b]: del bones[b]
    return move, {'animation_length': end / 20, 'bones': bones}


def view(m, move):
    from PIL import Image
    from geoshot import shot, anim_pose
    w, a, r = TABLE[m.name][2]
    ts = [0, w * .6, w - 1, w + 2, w + a * .35, w + a * .7, w + a, w + a + r * .5]
    p = lambda k, e: os.path.join(A, k, m.name + e)
    glow = p('textures/entity', '_glowmask.png')
    row = Image.new('RGB', (260 * len(ts), 260))
    for i, t in enumerate(ts):
        pose = anim_pose(m.path, 'animation.%s.%s' % (m.name, move), t / 20, True)
        q = '/tmp/third.png'
        shot(p('geo/entity', '.geo.json'), p('textures/entity', '.png'), q, 235, 12, 260, pose[0], pose[1], glow if os.path.exists(glow) else None, scl=pose[2])
        row.paste(Image.open(q).convert('RGB').resize((260, 260)), (260 * i, 0))
    row.save(os.path.join(ROOT, 'tools/preview', 'third_%s.png' % m.name))


if __name__ == '__main__':
    names = [x for x in sys.argv[1:] if not x.startswith('-')] or list(TABLE)
    for n in names:
        m = Mob(n)
        move, an = build(m)
        m.anims['animation.%s.%s' % (n, move)] = an
        with open(m.path, 'w', encoding='utf-8') as f: json.dump(m.file, f, ensure_ascii=False, separators=(',', ':') if '": ' not in m.raw[:200] else None)
        m.times[move] = dict(zip(('windup', 'active', 'recover'), TABLE[n][2]))
        with open(os.path.join(MOVES, n + '.json'), 'w', encoding='utf-8') as f: f.write(json.dumps(m.times, ensure_ascii=False, indent=2) + '\n')
        if '--view' in sys.argv: view(m, move)
        print(n, move, an['animation_length'], len(an['bones']))
