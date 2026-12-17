"""レイドの大技の動きを、今ある動きの時刻を伸び縮みさせて足す(tools/gen_mobs.py が動きを書き出すボス用)。python3 tools/gen_raid_anims.py

技の時刻(溜め・発動・硬直)は、動きの名前で表(data/mmmo/rpg/mob_moves/<モブ>.json)から引かれる(mob/ai/Move.timing)。
今ある動きの名前を借りると時刻もその動きの物になるので、レイドの大技は自分の名前の動きと時刻を持たせる。
ここでは、元の動き(src)のキーフレームの時刻を、元の 溜め・発動・硬直 → 新しい 溜め・発動・硬直 へ区間ごとに写して新しい動きを作り、表にも足す。
元の動きの長さが表の合計と違う時(延ばしてある物)は、割合で合わせる。何度実行しても同じ結果になる。
gen_mobs.py で動き・表を書き直した後は、これも実行する(書き直しでレイドの動きが消えるため)。火口の竜と氷晶の飛竜は自分の生成器が持つ。
仮面の大梟(2026-11-25)は、借りられる動きが無い(翼で顔を覆う・羽ばたきを 3 回)ので、ここで姿を時刻ごとに書いて作る(CUSTOM)。
向きの決まり(tools/geoshot.py で確かめた): 左の翼 z− = 上げる・y+ = 前へ(右は逆)、頭と胴の x+ = 前へ倒す、位置 y+ = 上。
"""
import json
import slim_anim
import math
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ANI = os.path.join(ROOT, 'src/main/resources/assets/mmmo/animations/entity')
MOVES = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg/mob_moves')

# モブ → {新しい動き: (元の動き, (溜め, 発動, 硬直) tick)}
RAID = {
    # 恨みの鯨(2026-11-25): 渦潮 = 鯨の歌の姿で渦を保つ / 銛の綱 = 背の銛を撃つ姿
    'grudge_whale': {'raid_vortex': ('song', (36, 110, 30)), 'raid_rope': ('harpoons', (30, 8, 26))},
    # 願いの大器の巨像(2026-11-25): 器の封印 = 番人を呼ぶ姿(両腕を開く)/ 井戸の渦 = 地割れの姿(拳を地へ)
    'vessel_colossus': {'raid_seal': ('call', (30, 6, 22)), 'raid_well': ('fissure', (40, 6, 26))},
    # 星降りの大角羊(2026-11-25): 流星群 = 天を仰いで星を呼ぶ姿(流れ星)を保つ / 星座の鎖 = 頭を上げて角を光らせる姿(星座の線)
    'star_ram': {'raid_shower': ('meteor', (40, 216, 30)), 'raid_chain': ('lines', (30, 28, 22))},
}


# ------------------------------------------------------------------ 仮面の大梟: 姿を時刻ごとに書く
OWL_K = 3.0          # 位置の倍率(tools/gen_mobs.py の OWL_K × BOSS_GROW。回転は倍にしない)
OWL_REST = {'body': (0, 0, 0), 'body_p': (0, 0, 0), 'head': (0, 0, 0), 'wing_l': (0, 0, -10), 'wing_r': (0, 0, 10), 'wing2_l': (0, 0, 8.7), 'wing2_r': (0, 0, -8.7),
            'tail': (3.8, 0, 0), 'leg_l': (0, 0, 0), 'leg_r': (3.5, 0, 0)}


def owl(**kw):
    """静止の姿に、書いた骨だけを差し替えた姿。翼は左だけ書けば右は鏡写し(wing=・wing2=)。"""
    p = dict(OWL_REST)
    for k, v in kw.items():
        if k in ('wing', 'wing2'):
            p[k + '_l'] = v
            p[k + '_r'] = (v[0], -v[1], -v[2])
        else: p[k] = v
    return p


def blend(keys, t):
    """keys = [(時刻, 姿, 入り方)]。入り方: 's' = なめらか、'hit' = 一気に入って止まる(振り抜き)、'slow' = ゆっくり入る。"""
    if t <= keys[0][0]: return keys[0][1]
    for (t0, p0, _), (t1, p1, how) in zip(keys, keys[1:]):
        if t <= t1:
            u = (t - t0) / (t1 - t0) if t1 > t0 else 1.0
            if how == 'hit': u = 1 - (1 - u) ** 3
            elif how == 'slow': u = u * u
            else: u = u * u * (3 - 2 * u)
            return {b: tuple(a + (c - a) * u for a, c in zip(p0[b], p1[b])) for b in p0}
    return keys[-1][1]


def bake(length, fn, step=0.05):
    """fn(t) → 姿。step ごとに全部の骨を書く(下で流れる待機の動きは止まる)。"""
    bones = {}
    n = int(round(length / step))
    for i in range(n + 1):
        tt = min(length, i * step)
        for b, v in fn(tt).items():
            if b.endswith('_p'): bones.setdefault(b[:-2], {}).setdefault('position', {})['%.5g' % tt] = [round(x * OWL_K, 3) for x in v]
            else: bones.setdefault(b, {}).setdefault('rotation', {})['%.5g' % tt] = [round(x, 3) for x in v]
    return {'animation_length': num(length), 'bones': bones}


def owl_watch(ticks):
    """百眼の監視: 翼を前で交差させて顔を覆う(= 目は閉じている)→ 開く時刻に翼を跳ね上げて止まる(= 見ている)。開いている間、体は凍ったように動かず、首だけがゆっくり回る
    (梟の目は眼窩に固定されていて動かないので、首を回して見る)。閉じる時刻にまた顔を覆う。体の動きが、動いてよい・いけないの合図になる。"""
    w, a, r = (x / 20.0 for x in ticks)
    cover = owl(wing=(0, 42, -74), wing2=(0, 100, 32), head=(26, 0, 0), body=(12, 0, 0), body_p=(0, 6, 0), tail=(14, 0, 0))     # 肩を上げ、先の翼を内へ折って顔の前で交差させる
    hunch = owl(wing=(0, 24, -30), wing2=(0, 40, 16), head=(18, 0, 0), body=(9, 0, 0), body_p=(0, -3, 0))
    wins = [(0, 44), (70, 30), (114, 56)]                       # mob/fx/MobFx.WATCH_OPEN と同じ
    turns = [(-48, 44), (40, -26), (-58, 60)]                   # 開いている間の首の回し(度。始め → 終わり)

    def spread(yaw, over=0.0):
        return owl(wing=(0, -12, -42 - over), wing2=(0, 0, -16 - over * 0.5), head=(-12, yaw, 0), body=(-10, 0, 0), body_p=(0, 14, 0), tail=(-10, 0, 0), leg_l=(18, 0, 0), leg_r=(18, 0, 0))

    keys = [(0.0, owl(), 's'), (0.5, hunch, 's'), (w - 0.15, cover, 's'), (w, cover, 's')]
    for (s0, ln), (y0, y1) in zip(wins, turns):
        t0, t1 = w + s0 / 20.0, w + (s0 + ln) / 20.0
        keys += [(t0 + 0.3, spread(y0, 14), 'hit'), (t0 + 0.6, spread(y0), 's'), (t1, spread(y1), 's'), (t1 + 0.3, cover, 'hit')]
        keys.append((min(w + a, t1 + 0.3 + 0.05), cover, 's'))
    keys += [(w + a, cover, 's'), (w + a + r * 0.6, owl(wing=(0, 10, -30), body_p=(0, 3, 0)), 's'), (w + a + r, owl(), 's')]
    keys.sort(key=lambda k_: k_[0])
    return bake(w + a + r, lambda t: blend(keys, t))


def owl_storm(ticks):
    """羽根の嵐: 高く浮いて翼を背へ大きく引き(溜め)、3 回、一気に前へ打ち下ろす(STORM_BEAT = 40 tick おき。打ち下ろしは 0.2 秒、止めてから引き直す)。
    最後の壁が渡り切るまでは、翼を広げたまま大きくゆっくり羽ばたいて浮く。"""
    w, a, r = (x / 20.0 for x in ticks)
    coil = owl(wing=(0, -12, -74), wing2=(0, 0, -28), head=(10, 0, 0), body=(-16, 0, 0), body_p=(0, 16, 0), tail=(22, 0, 0), leg_l=(-20, 0, 0), leg_r=(-20, 0, 0))
    beat = owl(wing=(0, 58, 46), wing2=(0, 30, 24), head=(-12, 0, 0), body=(24, 0, 0), body_p=(0, 9, -3), tail=(-16, 0, 0), leg_l=(30, 0, 0), leg_r=(30, 0, 0))
    ease = owl(wing=(0, 44, 30), wing2=(0, 20, 14), head=(-8, 0, 0), body=(16, 0, 0), body_p=(0, 10, -2), tail=(-8, 0, 0), leg_l=(20, 0, 0), leg_r=(20, 0, 0))
    keys = [(0.0, owl(), 's'), (0.45, owl(wing=(0, 12, 10), body=(8, 0, 0), body_p=(0, -3, 0)), 's'), (w - 0.25, coil, 's'), (w, coil, 's')]
    for i in range(3):
        t0 = w + i * 2.0
        keys += [(t0 + 0.2, beat, 'hit'), (t0 + 0.7, ease, 's')]
        if i < 2: keys += [(t0 + 1.65, coil, 's'), (t0 + 2.0, coil, 's')]
    t_glide = w + 2 * 2.0 + 1.5
    keys.append((t_glide, owl(wing=(0, 0, -20), wing2=(0, 0, -6), body=(4, 0, 0), body_p=(0, 13, 0)), 's'))
    keys.append((w + a, owl(wing=(0, 0, -20), wing2=(0, 0, -6), body=(4, 0, 0), body_p=(0, 13, 0)), 's'))
    keys.append((w + a + r, owl(), 's'))

    def fn(t):
        p = dict(blend(keys, t))
        if t > t_glide - 0.4:                                   # 浮いたまま大きく羽ばたく(だんだん入り、硬直で抜ける)
            k = min(1.0, (t - t_glide + 0.4) / 0.8) * (1.0 if t < w + a else max(0.0, 1 - (t - w - a) / r))
            f = math.sin(2 * math.pi * (t - t_glide) / 1.2)
            f2 = math.sin(2 * math.pi * (t - t_glide) / 1.2 - 0.8)
            p['wing_l'] = (p['wing_l'][0], p['wing_l'][1], p['wing_l'][2] + 26 * f * k)
            p['wing_r'] = (p['wing_r'][0], p['wing_r'][1], p['wing_r'][2] - 26 * f * k)
            p['wing2_l'] = (p['wing2_l'][0], p['wing2_l'][1], p['wing2_l'][2] + 16 * f2 * k)
            p['wing2_r'] = (p['wing2_r'][0], p['wing2_r'][1], p['wing2_r'][2] - 16 * f2 * k)
            p['body_p'] = (p['body_p'][0], p['body_p'][1] - 1.6 * f2 * k, p['body_p'][2])
            p['tail'] = (p['tail'][0] + 6 * f2 * k, 0, 0)
        return p
    return bake(w + a + r, fn)


# モブ → {新しい動き: ((溜め, 発動, 硬直) tick, 作る関数)}
CUSTOM = {
    'mask_owl': {'raid_watch': ((34, 176, 24), owl_watch), 'raid_storm': ((40, 192, 30), owl_storm)},
}


def num(x):
    v = round(float(x), 4)
    return int(v) if v == int(v) else v


def derive(anim, src_t, dst_t):
    """anim のキーフレームを、区間ごとに時刻を写した新しい動き。src_t・dst_t = (溜め, 発動, 硬直) 秒。"""
    total = sum(src_t)
    k = anim['animation_length'] / total if total > 0 else 1.0      # 延ばしてある動きは割合で合わせる
    s0, s1, s2 = (x * k for x in src_t)
    cuts = [(0.0, 0.0), (s0, dst_t[0]), (s0 + s1, dst_t[0] + dst_t[1]), (s0 + s1 + s2, sum(dst_t))]

    def warp(t):
        for (a0, b0), (a1, b1) in zip(cuts, cuts[1:]):
            if t <= a1 + 1e-9: return b0 + (b1 - b0) * ((t - a0) / (a1 - a0) if a1 > a0 else 1.0)
        return cuts[-1][1]

    bones = {}
    for bone, chans in anim['bones'].items():
        bones[bone] = {}
        for ch, keys in chans.items():
            if not isinstance(keys, dict):
                bones[bone][ch] = keys
                continue
            out = {}
            for t, v in sorted(keys.items(), key=lambda kv: float(kv[0])): out['%.5g' % warp(float(t))] = v
            bones[bone][ch] = out
    return {'animation_length': num(sum(dst_t)), 'bones': bones}


def main():
    for mob, moves in RAID.items():
        ap, mp = os.path.join(ANI, mob + '.animation.json'), os.path.join(MOVES, mob + '.json')
        anims, table = json.load(open(ap, encoding='utf-8')), json.load(open(mp, encoding='utf-8'))
        for name, (src, ticks) in moves.items():
            s = table[src]
            a = derive(anims['animations']['animation.%s.%s' % (mob, src)], tuple(s[x] / 20.0 for x in ('windup', 'active', 'recover')), tuple(x / 20.0 for x in ticks))
            anims['animations']['animation.%s.%s' % (mob, name)] = a
            table[name] = {'windup': ticks[0], 'active': ticks[1], 'recover': ticks[2]}
        json.dump(slim_anim.slim(anims)[0], open(ap, 'w', encoding='utf-8'), separators=(',', ':'))   # キーを間引く(2026-11-27)
        with open(mp, 'w', encoding='utf-8') as f:
            json.dump(table, f, indent=2)
            f.write('\n')
        print(mob, sorted(moves))
    for mob, moves in CUSTOM.items():
        ap, mp = os.path.join(ANI, mob + '.animation.json'), os.path.join(MOVES, mob + '.json')
        anims, table = json.load(open(ap, encoding='utf-8')), json.load(open(mp, encoding='utf-8'))
        for name, (ticks, build) in moves.items():
            anims['animations']['animation.%s.%s' % (mob, name)] = build(ticks)
            table[name] = {'windup': ticks[0], 'active': ticks[1], 'recover': ticks[2]}
        json.dump(slim_anim.slim(anims)[0], open(ap, 'w', encoding='utf-8'), separators=(',', ':'))   # キーを間引く(2026-11-27)
        with open(mp, 'w', encoding='utf-8') as f:
            json.dump(table, f, indent=2)
            f.write('\n')
        print(mob, sorted(moves))


if __name__ == '__main__':
    main()
