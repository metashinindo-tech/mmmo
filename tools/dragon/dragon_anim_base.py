"""Modular Staves(依頼者の別の MOD)の tools/gen_anims.py の前半(道具)の写し。竜の動き(gen_frost_wyvern.py)で使う。パスだけ本作向けに直した。
"""
"""迷宮のモブとヘルの融合体の GeckoLib アニメーション(.animation.json)を作る。
回転は度・Java の ModelPart と同じ向き(x 正=前へ傾く/脚を後ろへ、腕の x 負=前へ振り上げる、右腕の z 正=外へ開く)。
位置は 1/16 ブロック、y 正が上、z 負が前。キーフレームはすべて定数(molang は使わない)で、関数を細かく標本化して書き出す。
骨の名前は gen_geo.py の出力(scratchpad/geo_info.json)に合わせる。
"""
import json, math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import anim_post

PI = math.pi
RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'mmmo') + '/'
OUT = RES + 'animations/entity/'
GEO = RES + 'geo/entity/'
INFO = {}
os.makedirs(OUT, exist_ok=True)


# ------------------------------------------------------------------ 道具
def sm(x):
    x = min(1.0, max(0.0, x))
    return x * x * (3 - 2 * x)


def kp(t, keys):
    """キーポーズの補間(滑らか)。keys: [(時刻, 値)], 値は数かタプル。"""
    if t <= keys[0][0]: return keys[0][1]
    for (t0, v0), (t1, v1) in zip(keys, keys[1:]):
        if t <= t1:
            a = sm((t - t0) / (t1 - t0)) if t1 > t0 else 1.0
            if isinstance(v0, tuple): return tuple(p + (q - p) * a for p, q in zip(v0, v1))
            return v0 + (v1 - v0) * a
    return keys[-1][1]


def S(t, L, k=1, ph=0.0):
    return math.sin(2 * PI * (t / L * k + ph))


def C(t, L, k=1, ph=0.0):
    return math.cos(2 * PI * (t / L * k + ph))


class Pose(dict):
    def r(self, bone, x=0, y=0, z=0):
        e = self.setdefault(bone, {})
        o = e.get('rotation', (0, 0, 0))
        e['rotation'] = (o[0] + x, o[1] + y, o[2] + z)
        return self

    def p(self, bone, x=0, y=0, z=0):
        e = self.setdefault(bone, {})
        o = e.get('position', (0, 0, 0))
        e['position'] = (o[0] + x, o[1] + y, o[2] + z)
        return self

    def s(self, bone, k):
        e = self.setdefault(bone, {})
        k = k if isinstance(k, tuple) else (k, k, k)
        o = e.get('scale', (1, 1, 1))
        e['scale'] = (o[0] * k[0], o[1] * k[1], o[2] * k[2])
        return self


def compact(seq, tol):
    """キーフレームを減らす: 変わらない値は1つに、前後を直線で結べる途中のフレームは省く(GeckoLib は直線で補間するので見た目は同じ)。"""
    if all(v == seq[0][1] for _, v in seq): return [seq[0]]
    out = [seq[0]]
    i = 0
    while i < len(seq) - 1:
        j = i + 1
        # i から先へ、途中が全部 i→k の直線の上に乗る一番遠い k を探す
        while j + 1 < len(seq):
            k = j + 1
            (t0, v0), (t1, v1) = seq[i], seq[k]
            ok = True
            for m in range(i + 1, k):
                tm, vm = seq[m]
                a = (tm - t0) / (t1 - t0)
                if any(abs(p + (q - p) * a - r) > tol for p, q, r in zip(v0, v1, vm)):
                    ok = False
                    break
            if not ok: break
            j = k
        out.append(seq[j])
        i = j
    return out


def sample(L, fn, step=0.05, loop=True, hold=False):
    n = max(2, int(round(L / step)))
    times = [L * i / n for i in range(n + 1)]
    frames = [fn(t) for t in times]
    chans = {}
    for fr in frames:
        for b, e in fr.items():
            for ch in e: chans.setdefault(b, set()).add(ch)
    bones = {}
    for b, cs in chans.items():
        bo = {}
        for ch in sorted(cs):
            dflt = (1, 1, 1) if ch == 'scale' else (0, 0, 0)
            seq = [(t, [round(float(x), 3) for x in fr.get(b, {}).get(ch, dflt)]) for t, fr in zip(times, frames)]
            # 回転0.5度・位置0.03(1/16ブロック単位)以内のずれは省く(仕上げの後に anim_post が間引き直す)
            bo[ch] = {'%.4g' % t: v for t, v in compact(seq, 0.5 if ch == 'rotation' else 0.03)}
        bones[b] = bo
    a = {'animation_length': round(L, 4), 'bones': bones}
    if loop: a['loop'] = True
    elif hold: a['loop'] = 'hold_on_last_frame'
    return a


def warp(segs):
    """緩急のための時間の付け替え。segs: [(新しい区間の始め, 終わり, 元の時刻の始め, 終わり)]。元の始め=終わりなら静止。
    溜めは長く(遅く)、振りは 0.1 秒(2コマ)、振り切った姿勢で止めて(見得)から戻す。"""
    def f(t):
        for a, b, o0, o1 in segs:
            if t <= b: return o0 + (o1 - o0) * ((t - a) / (b - a) if b > a else 1.0)
        return segs[-1][3]
    return f


def snap(L, fn, segs, step=0.05):
    """warp で付け替えた一度きりの動き。"""
    w = warp(segs)
    return sample(L, lambda t: fn(w(t)), step=step, loop=False)


def flash(a, bone, t0, t1, on, off=(0, 0, 0)):
    """骨の大きさを t0〜t1 の1コマだけ on にする(残像の板・刃の引き伸ばし)。"""
    L = a['animation_length']
    kf = {}
    for t, v in ((0, off), (t0 - 0.001, off), (t0, on), (t1 - 0.001, on), (t1, off), (L, off)):
        kf['%.4g' % t] = [float(x) for x in v]
    a['bones'].setdefault(bone, {})['scale'] = kf
    return a


def swing_fx(a, t0, t1, k=''):
    """武器を振る1コマ: 刃を伸ばし、残像の板を出す。"""
    flash(a, 'smear' + k, t0, t1, (1, 1, 1))
    flash(a, 'blade' + k, t0, t1, (1, 1.7, 1), (1, 1, 1))
    return a


def flinch(quad, frm='f'):
    """怯み(短い・長い共通): 被弾の骨で大きくのけぞり、押し戻されてから構え直す。
    frm: 打たれた向き(f=正面・b=背後・l=左・r=右)。体は打たれた側から離れる向きへ傾き、押し出される。"""
    def f(t):
        p = Pose()
        k = kp(t, [(0, 0), (0.08, 1), (0.35, 0.8), (0.6, 0)])
        wob = (4 if quad else 6) * k * S(t, 0.3)
        if frm == 'f':
            p.r('hurt', x=-16 * k, z=wob).p('root', z=2.2 * k)
            p.r('head', x=-20 * k)
        elif frm == 'b':
            p.r('hurt', x=14 * k, z=wob).p('root', z=-2.2 * k)
            p.r('head', x=-14 * k)
        else:
            sg = 1 if frm == 'l' else -1      # 左から打たれたら右(x 負)へ
            p.r('hurt', z=-sg * 5 * k, x=-3 * k + 0.5 * wob).p('root', x=-sg * 1.2 * k)   # 脚は踏ん張り、上体が大きく流れる
            p.r('body', z=-sg * 12 * k).r('head', z=sg * 10 * k, y=sg * 14 * k)
        return p
    return sample(0.6, f, loop=False)


def knockdown(quad):
    """ダウン: 倒れて(二足は仰向け、四足は横倒し)しばらく伏せ、起き上がる。"""
    def f(t):
        p = Pose()
        down = kp(t, [(0, 0), (0.35, 1), (1.6, 1), (2.2, 0)])
        bounce = kp(t, [(0.3, 0), (0.38, 1), (0.5, 0)])
        if quad:
            p.r('root', z=82 * down).p('root', y=-1.5 * down + 1.2 * bounce)
        else:
            p.r('root', x=-84 * down).p('root', z=3.5 * down, y=1.0 * bounce)
        p.r('head', x=-12 * down + 4 * S(t, 0.8) * down)
        return p
    return sample(2.2, f, loop=False)


def write(name, anims):
    have = set(pivots(name))  # モデルに無い骨の動きは書かない
    prefix = next(iter(anims)).rsplit('.', 1)[0] + '.'
    quad = name.startswith('fused_') or name == 'labyrinth_hound'
    if prefix + 'stagger' not in anims: anims[prefix + 'stagger'] = flinch(quad)   # 怯み・ダウンは全員に足す(CombatAI)
    for d in 'blr':  # 打たれた向き(背後・左・右)の怯み
        if prefix + 'stagger_' + d not in anims: anims[prefix + 'stagger_' + d] = flinch(quad, d)
    if prefix + 'down' not in anims: anims[prefix + 'down'] = knockdown(quad)
    for a in anims.values():  # 頭の向き(視線)は MobGeoModel が毎フレーム足すので、どの動きも頭の回転を必ず書く(書かないと積み重なって回り続ける)
        if 'head' in have and 'rotation' not in a['bones'].get('head', {}):
            a['bones'].setdefault('head', {})['rotation'] = {'0': [0.0, 0.0, 0.0]}
    for a in anims.values():  # 残像の板は普段は隠す(振りの1コマだけ action の動きが上書きする)
        for sm in ('smear', 'smear2'):
            if sm in have and 'scale' not in a['bones'].get(sm, {}):
                a['bones'].setdefault(sm, {})['scale'] = {'0': [0.0, 0.0, 0.0]}
    for a in anims.values():
        a['bones'] = {b: v for b, v in a['bones'].items() if b in have}
    if name in LOCO: locomotion(name, prefix, anims, quad)
    if name in MOCAP: apply_mocap(name, prefix, anims)
    rig = anim_post.Rig(json.load(open(GEO + name + '.geo.json')))
    tim = timing_for(name, anims, prefix)
    for key, a in anims.items():
        anim_post.finish(name, key, a, rig, tim, compact)
    save_timing(name, tim, prefix, anims)
    json.dump({'format_version': '1.8.0', 'animations': anims}, open(OUT + name + '.animation.json', 'w'), separators=(',', ':'))
    print(name, len(anims), 'anims', os.path.getsize(OUT + name + '.animation.json') // 1024, 'KB')


# ------------------------------------------------------------------ 時間の表(当たりの時刻と前進量)
# Java(AnimTiming)は anim_timing.json を読んで溜めの tick と技の最中の前進(ルートモーション)を決める。
# hits: 当たり(着地・放つ)の時刻(秒)。root: [(秒, その時までに前へ進んだブロック)](足の運びと合わせる)。
TIMING = {
    'labyrinth_swordsman': {'attack': {'hits': [0.42], 'root': [(0.3, 0), (0.45, 0.4)]}, 'heavy_slam': {'hits': [0.95], 'root': [(0.85, 0), (0.97, 0.5)]},
                            'shield_bash': {'hits': [0.45], 'root': [(0.3, 0), (0.47, 0.6)]},
                            'heavy_spin': {'hits': [0.75]}, 'block': {'hits': [0.3]}},
    'labyrinth_spearman': {'attack': {'hits': [0.42], 'root': [(0.35, 0), (0.45, 0.5)]}},
    'labyrinth_assassin': {'attack': {'hits': [0.26, 0.36], 'root': [(0.15, 0), (0.4, 0.5)]}},
    'labyrinth_archer': {'attack': {'hits': [0.62]}, 'cast': {'hits': [0.68]}},
    'labyrinth_mage': {'attack': {'hits': [0.68]}, 'cast': {'hits': [0.68]}},
    'labyrinth_master': {'cast': {'hits': [0.75]}, 'cast2': {'hits': [0.75]}, 'roar': {'hits': [0.5]}},
    'labyrinth_saint': {'bless': {'hits': [0.7]}, 'summon': {'hits': [1.05]}, 'roar': {'hits': [0.4]},
                        'staff_swing': {'hits': [0.45], 'root': [(0.25, 0), (0.45, 0.4)]}, 'staff_thrust': {'hits': [0.4], 'root': [(0.3, 0), (0.42, 0.8)]},
                        'holy_slam': {'hits': [0.85], 'root': [(0.75, 0), (0.87, 0.4)]}, 'judgement': {'hits': [0.9]}},
    'labyrinth_merchant': {'attack': {'hits': [0.45], 'root': [(0.35, 0), (0.47, 0.3)]}},
    'labyrinth_lord': {'attack': {'hits': [0.6], 'root': [(0.45, 0), (0.6, 0.5)]}, 'throw': {'hits': [0.5]},
                       'combo': {'hits': [0.5, 0.9], 'root': [(0.4, 0), (0.5, 0.4), (0.8, 0.4), (0.9, 0.8)]}, 'release': {'hits': [0.25]},
                       'slam': {'hits': [0.72]}, 'pull': {'hits': [1.35]}, 'quake': {'hits': [1.05]}},
    'labyrinth_warden': {'sweep': {'hits': [0.75], 'root': [(0.65, 0), (0.8, 0.3)]}, 'stomp': {'hits': [0.67]},
                         'ticktock': {'hits': [0.57, 1.07], 'root': [(0.45, 0), (0.57, 0.25), (0.95, 0.25), (1.07, 0.5)]},
                         'lunge': {'hits': [0.85]}, 'command': {'hits': [0.4]}, 'timestop': {'hits': [0.7]}, 'impale': {'hits': [1.35]}, 'roar': {'hits': [0.5]}},
    'labyrinth_twin_blade': {'auto1': {'hits': [0.6], 'root': [(0.4, 0), (0.62, 0.5)]}, 'auto2': {'hits': [0.65], 'root': [(0.45, 0), (0.68, 0.45)]},
                             'heavy': {'hits': [1.32], 'root': [(1.1, 0), (1.32, 0.6)]}, 'dash': {'hits': [1.25]}, 'whirl': {'hits': [0.3, 0.6, 0.9]},
                             'leap': {'hits': [1.1]}, 'roar': {'hits': [0.5]}},
    'labyrinth_twin_mage': {'fire': {'hits': [0.6]}, 'ice': {'hits': [0.6]}, 'frost_ring': {'hits': [1.1]}, 'flame_road': {'hits': [1.0]},
                            'swap': {'hits': [1.0]}, 'roar': {'hits': [0.4]}},
    'labyrinth_hound': {'attack': {'hits': [0.42], 'root': [(0.25, 0), (0.45, 0.7)]}, 'attack2': {'hits': [0.27, 0.57], 'root': [(0.1, 0), (0.6, 0.3)]},
                        'pounce': {'hits': [1.1]}, 'maul': {'hits': [0.4, 0.65, 0.9], 'root': [(0.2, 0), (0.95, 0.9)]}, 'rush': {'hits': [0.5]},
                        'tail': {'hits': [0.45]}, 'cast_l': {'hits': [0.5]}, 'cast': {'hits': [0.5]}, 'cast_r': {'hits': [0.5]}, 'roar': {'hits': [0.4]}},
}
for _f in ('fused_arachnid', 'fused_beast', 'fused_brute', 'fused_ossuary', 'fused_wraith'):
    TIMING[_f] = {'attack': {'hits': [0.45]}, 'attack2': {'hits': [0.45]}}
FAST = 0.75  # 猛り狂った剣士の動きの速さ(twin_blade(FAST, '_fast'))
# 武器の骨で当てる技(刃の通り道を表に書き、サーバーはその線が通った所だけに当てる)。速い版は自動で足す
BLADE = {'labyrinth_twin_blade': {'auto1': 'weapon', 'auto2': 'weapon', 'heavy': 'weapon'},
         'labyrinth_saint': {'staff_swing': 'weapon', 'staff_thrust': 'weapon', 'holy_slam': 'weapon'},
         'labyrinth_warden': {'sweep': 'weapon'}}


def timing_for(name, anims, prefix):
    src = dict(TIMING.get(name, {}))
    if name == 'labyrinth_twin_blade':  # 速い版は時刻を縮める
        for k, v in list(src.items()):
            if prefix + k + '_fast' in anims:
                src[k + '_fast'] = {'hits': [h * FAST for h in v['hits']], 'root': [(t * FAST, d) for t, d in v.get('root', [])]}
    return {prefix + k: v for k, v in src.items() if prefix + k in anims}


def save_timing(name, tim, prefix, anims):
    path = RES + 'anim_timing.json'
    data = json.load(open(path)) if os.path.exists(path) else {}
    data = {k: v for k, v in data.items() if not k.startswith(name + '/')}
    blades = BLADE.get(name, {})
    rig = anim_post.Rig(json.load(open(GEO + name + '.geo.json')))
    for key, v in tim.items():
        short = key[len(prefix):]
        e = {'len': anims[key]['animation_length'], 'hits': [round(h, 3) for h in v['hits']],
             'root': [[round(t, 3), round(d, 3)] for t, d in v.get('root', [])]}
        bone = blades.get(short) or blades.get(short[:-5] if short.endswith('_fast') else None)
        if bone and v['hits']:  # 当たりの0.25秒前から最後の当たりの0.1秒後までの刃の通り道
            e['blade'] = anim_post.blade_frames(rig, anims[key], bone, max(0.0, v['hits'][0] - 0.25), v['hits'][-1] + 0.1)
        data[name + '/' + short] = e
    json.dump(dict(sorted(data.items())), open(path, 'w'), separators=(',', ':'), ensure_ascii=False)


# ------------------------------------------------------------------ モーションキャプチャ(歩き・走り・後ずさりの脚と腰)
# CMU Graphics Lab Motion Capture Database(mocap.cs.cmu.edu、BVH 変換 B. Hahne)。脚・腰・胴の揺れを人の動きに置き換え、腕の振り・布はその脚に合わせて付け直す
MOCAP = {'labyrinth_swordsman', 'labyrinth_spearman', 'labyrinth_assassin', 'labyrinth_archer', 'labyrinth_mage', 'labyrinth_saint',
         'labyrinth_merchant', 'labyrinth_warden', 'labyrinth_twin_blade', 'labyrinth_twin_mage'}
MOCAP_CLIPS = {'walk': ('008/08_01.bvh', 79, 199), 'run': ('009/09_02.bvh', 29, 117), 'walk_back': ('009/09_12.bvh', 1550, 1682)}
_MOCAP_CACHE = {}
MOCAP_SPEED = {}


MOCAP_JSON = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'mocap_cycles.json')


def mocap_samples(clip, path, f0, f1):
    """一周期を0.05秒刻みに標本化した (長さ, [(骨の回転, 腰の上下)])。BVH が手元に無ければ、前に書き出した mocap_cycles.json を使う。"""
    import mocap
    saved = json.load(open(MOCAP_JSON)) if os.path.exists(MOCAP_JSON) else {}
    if not os.path.exists(mocap.DATA + path):
        L, smp = saved[clip]['len'], saved[clip]['samples']
        return L, [({k: tuple(v) for k, v in p.items()}, y) for p, y in smp]
    b = mocap.Bvh(mocap.DATA + path)
    L = (f1 - f0) * b.dt
    fn, dist = mocap.cycle(mocap.DATA + path, f0, f1, L)
    n = max(2, int(round(L / 0.05)))
    smp = [fn(L * i / n) for i in range(n + 1)]
    saved[clip] = {'len': L, 'dist': dist, 'samples': [[{k: [round(x, 2) for x in v] for k, v in p.items()}, round(y, 3)] for p, y in smp]}
    json.dump(saved, open(MOCAP_JSON, 'w'), separators=(',', ':'))
    return L, [({k: tuple(v) for k, v in p.items()}, y) for p, y in saved[clip]['samples']]   # 書き出した値と同じ丸めで使う


def apply_mocap(name, prefix, anims):
    import mocap
    for clip, (path, f0, f1) in MOCAP_CLIPS.items():
        key = prefix + clip
        if key not in anims: continue
        if clip not in _MOCAP_CACHE:
            _MOCAP_CACHE[clip] = mocap_samples(clip, path, f0, f1)
        L, samples = _MOCAP_CACHE[clip]
        n = len(samples) - 1
        T, ch = anim_post.decode(anims[key])
        La = T[-1]
        mean = lambda b, c, k: (sum(v[k] for v in ch[(b, c)]) / len(ch[(b, c)])) if (b, c) in ch else 0.0
        amp = lambda b, c, k: (max(v[k] for v in ch[(b, c)]) - min(v[k] for v in ch[(b, c)])) / 2 if (b, c) in ch else 0.0
        # 元の構え(平均)と腕の振りの大きさは残す
        keep = {b: [mean(b, 'rotation', k) for k in range(3)] for b in ('right_arm', 'left_arm', 'right_forearm', 'left_forearm', 'body', 'hips', 'right_leg', 'left_leg')}
        arm_amp = {b: amp(b, 'rotation', 0) for b in ('right_arm', 'left_arm')}
        T2 = [L * i / n for i in range(n + 1)]
        legamp = max(1.0, (max(p['left_leg'][0] for p, _ in samples) - min(p['left_leg'][0] for p, _ in samples)) / 2)
        roll0 = {s: sum(p[s + '_leg'][2] for p, _ in samples) / len(samples) for s in ('left', 'right')}
        lean0 = sum(p['body'][0] for p, _ in samples) / len(samples)
        ch2 = {}
        for (b, c), seq in ch.items():  # 脚と腰と布以外は、元の動きを新しい長さに伸び縮みさせる
            ch2[(b, c)] = [anim_post.at(seq, T, t / L * La) for t in T2]
        for i, (p, bob) in enumerate(samples):
            for s in ('left', 'right'):
                lx, ly, lz = p[s + '_leg']
                ch2[(s + '_leg', 'rotation')] = ch2.get((s + '_leg', 'rotation'), [[0, 0, 0] for _ in T2])
                ch2[(s + '_leg', 'rotation')][i] = [lx, keep[s + '_leg'][1], keep[s + '_leg'][2] + (lz - roll0[s])]
                ch2.setdefault((s + '_shin', 'rotation'), [[0, 0, 0] for _ in T2])[i] = [max(0.0, p[s + '_shin'][0]), 0, 0]
                ch2.setdefault((s + '_foot', 'rotation'), [[0, 0, 0] for _ in T2])[i] = [p[s + '_foot'][0], 0, 0]
                # 腕の振り: 反対の脚に合わせる(元の振りの大きさで)
                arm = s + '_arm'
                other = ('right' if s == 'left' else 'left') + '_leg'
                k = arm_amp[arm] / legamp
                ch2.setdefault((arm, 'rotation'), [[0, 0, 0] for _ in T2])[i] = [keep[arm][0] + k * p[other][0], keep[arm][1], keep[arm][2]]
                ch2.setdefault((s + '_forearm', 'rotation'), [[0, 0, 0] for _ in T2])[i] = list(keep[s + '_forearm'])
            hb = keep['hips']
            ch2.setdefault(('hips', 'rotation'), [[0, 0, 0] for _ in T2])[i] = [hb[0], hb[1] + p['hips'][1], hb[2]]
            bb = keep['body']
            ch2.setdefault(('body', 'rotation'), [[0, 0, 0] for _ in T2])[i] = [bb[0] + (p['body'][0] - lean0), bb[1] + p['body'][1] * 0.8, bb[2] + p['body'][2] * 0.6]
            rp = ch2.setdefault(('root', 'position'), [[0, 0, 0] for _ in T2])
            rp[i] = [rp[i][0], bob, rp[i][2]]
            # 前後の垂れ・裾は脚に沿う(cloth() と同じ決まり)
            th = {'right': p['right_leg'][0], 'left': p['left_leg'][0]}
            sp = 1.0 if clip == 'run' else 0.5
            for cb in CLOTH_F:
                if (cb, 'rotation') in ch2: ch2[(cb, 'rotation')][i] = [min(th.values()) * 0.8 - 2 * sp, 0, 0]
            for cb in CLOTH_B:
                if (cb, 'rotation') in ch2: ch2[(cb, 'rotation')][i] = [max(th.values()) * 0.8 + 3 * sp, 0, 0]
            if ('robe_r', 'rotation') in ch2: ch2[('robe_r', 'rotation')][i] = [th['right'] * 0.5, 0, 2 * sp]
            if ('robe_l', 'rotation') in ch2: ch2[('robe_l', 'rotation')][i] = [th['left'] * 0.5, 0, -2 * sp]
        a = anims[key]
        a['animation_length'] = round(L, 4)
        anim_post.encode(a, T2, ch2, compact)


# ------------------------------------------------------------------ 横歩き・後退・振り向き(戦う相手の周りを回る時の足運び)
LOCO = {'labyrinth_swordsman', 'labyrinth_spearman', 'labyrinth_assassin', 'labyrinth_archer', 'labyrinth_mage', 'labyrinth_saint',
        'labyrinth_merchant', 'labyrinth_lord', 'labyrinth_warden', 'labyrinth_twin_blade', 'labyrinth_twin_mage', 'labyrinth_hound', 'labyrinth_master'}


def locomotion(name, prefix, anims, quad):
    """待機の最初の姿勢を土台に、横歩き(左右)・後ずさり・その場での振り向き(左右)を作る。浮いているマスターは滑る動きを流用する。"""
    if prefix + 'idle' not in anims or prefix + 'walk' not in anims: return
    T0, ch0 = anim_post.decode(anims[prefix + 'idle'])
    base = {(b, c): v[0] for (b, c), v in ch0.items()}

    def pose0():
        p = Pose()
        for (b, c), v in base.items():
            if c == 'rotation': p.r(b, *v)
            elif c == 'position': p.p(b, *v)
        return p
    walk = anims[prefix + 'walk']
    # 後ずさり: 歩きを逆に流し、少しゆっくり
    back = json.loads(json.dumps(walk))
    L = back['animation_length']
    for b in back['bones'].values():
        for c, kf in b.items():
            b[c] = {'%.4g' % (L - float(t)): v for t, v in sorted(kf.items(), key=lambda kv: -float(kv[0]))}
    back['animation_length'] = L
    anims[prefix + 'walk_back'] = back
    if name == 'labyrinth_master':
        for k in ('strafe_l', 'strafe_r'): anims[prefix + k] = json.loads(json.dumps(walk))
        for k in ('turn_l', 'turn_r'): anims[prefix + k] = json.loads(json.dumps(anims[prefix + 'idle']))
        return
    hk = 'leg_' if quad else ''

    def side(sg, turn):
        Lc = 0.8 if not quad else 0.7

        def f(t):
            p = pose0()
            ph = 2 * PI * t / Lc
            if quad:  # 対角の脚を組にして横へ踏み出す
                for nm, off in (('fl', 0.0), ('hr', 0.0), ('fr', PI), ('hl', PI)):
                    g = ph + off
                    lift = max(0.0, math.sin(g))
                    side_x = (1 if nm[1] == 'l' else -1)
                    p.r('leg_' + nm, z=(sg * 10 * math.cos(g)) if not turn else 0, x=(-10 * lift if nm[0] == 'f' else 8 * lift) + (sg * side_x * 10 * math.cos(g) if turn else 0))
                    p.r('shin_' + nm, x=(14 if nm[0] == 'f' else -10) * lift)
                p.r('body', z=-sg * 3 * math.sin(2 * ph), y=sg * 4 if turn else 0)
                for k, s2 in (('_l', 1), ('', 0), ('_r', -1)):
                    p.r('neck' + k, y=sg * 10 if turn else 0)
                p.p('root', y=0.5 * abs(math.sin(ph)) - 0.25)
            else:
                for nm, s2 in LR:  # s2: 右=-1, 左=+1
                    g = ph + (0 if s2 < 0 else PI)
                    lift = max(0.0, math.sin(g))
                    if turn:  # その場で足を踏み替えて向きを変える
                        p.r(nm + '_leg', x=-14 * lift, y=sg * 10 * math.cos(g)).r(nm + '_shin', x=22 * lift)
                    else:     # 進む側の脚を開いて踏み出し、もう一方を寄せる
                        p.r(nm + '_leg', z=-sg * 9 * math.cos(g) - s2 * 2, x=-10 * lift).r(nm + '_shin', x=20 * lift)
                    p.r(nm + '_foot', x=-6 * lift)
                p.r('hips', z=sg * 2 * math.sin(ph), y=sg * 6 if turn else 0).r('body', z=-sg * 1.5 * math.sin(ph), y=sg * 4 if turn else 0)
                p.p('root', y=0.6 * abs(math.sin(ph)) - 0.4, x=-sg * 0.3 * math.sin(ph))
                p.r('cape', x=6 + 3 * S(t, Lc, 2), z=-sg * 8).r('cape2', x=4 + 4 * S(t, Lc, 2, -0.2), z=-sg * 5)
            return p
        return sample(Lc, f)
    anims[prefix + 'strafe_l'] = side(1, False)
    anims[prefix + 'strafe_r'] = side(-1, False)
    anims[prefix + 'turn_l'] = side(1, True)
    anims[prefix + 'turn_r'] = side(-1, True)


def pivots(ident):
    g = json.load(open(GEO + ident + '.geo.json'))['minecraft:geometry'][0]
    return {b['name']: b['pivot'] for b in g['bones']}


