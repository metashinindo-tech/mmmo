"""DSL のモデル(Part/Model)を GeckoLib(Bedrock 形式)の .geo.json と、高解像度の描き込みテクスチャ・発光マスクに書き出す。

座標: Java モデル空間(y 下向き、足元 y=24)→ Bedrock(y 上向き、足元 0)。x・z と回転角(度)は Java と同じ符号
(GeckoLib は読み込み時に x 位置と x・y 回転を反転するため、結果が Java の ModelPart と一致する)。
テクスチャ: 箱の面ごとに UV を割り当て、1単位(1/16ブロック)あたり R テクセルで塗る。塗りは面の各テクセルの 3D 位置で
材質ごとの手続き模様(3D ノイズで面をまたいでも途切れない)を作り、上からの光・縁の陰り・足元の陰りを焼き込む。
"""
import json, math, re
import numpy as np
from PIL import Image

AUTO = re.compile(r'^p\d+$')


# ------------------------------------------------------------------ 3D ノイズ
def _hash(ix, iy, iz, seed):
    h = (ix * 374761393 + iy * 668265263 + iz * 2147483647 + seed * 144665) & 0xFFFFFFFF
    h = (h ^ (h >> 13)) * 1274126177 & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0


def vnoise(p, seed=0):
    """値ノイズ(0..1)。p: (N,3)。"""
    f = np.floor(p)
    t = p - f
    t = t * t * (3 - 2 * t)
    i = f.astype(np.int64)
    out = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (t[:, 0] if dx else 1 - t[:, 0]) * (t[:, 1] if dy else 1 - t[:, 1]) * (t[:, 2] if dz else 1 - t[:, 2])
                out = out + w * _hash(i[:, 0] + dx, i[:, 1] + dy, i[:, 2] + dz, seed)
    return out


def fbm(p, oct=4, seed=0):
    s, a, tot = 0, 0.5, 0
    q = p.copy()
    for o in range(oct):
        s = s + a * vnoise(q, seed + o * 17)
        tot += a
        q = q * 2.03 + 3.7
        a *= 0.5
    return s / tot


def ridged(p, seed=0):
    return 1 - np.abs(2 * fbm(p, 3, seed) - 1)


# ------------------------------------------------------------------ 材質の塗り
def _mix(a, b, t):
    t = np.clip(t, 0, 1)[:, None]
    return a * (1 - t) + b * t


def paint(kind, base, P, L, uvw, edge, rng_seed):
    """kind: 材質の種類, base: (r,g,b) 0..255, P: 3D位置(モデル空間・単位), L: 箱の中での位置, uvw: 面の中の(u,v)単位, edge: 縁までの距離(単位)。"""
    n = len(P)
    c = np.tile(np.array(base, dtype=np.float64) / 255.0, (n, 1))
    s = rng_seed
    if kind == 'flesh':
        c *= (0.9 + 0.2 * fbm(P * 0.45, 4, s))[:, None]
        pores = vnoise(P * 3.1, s + 5) > 0.82
        c[pores] *= 0.86
        vein = np.abs(fbm(P * 0.28 + 11, 4, s + 9) - 0.5) < 0.007
        c = np.where(vein[:, None], _mix(c, np.array([0.42, 0.12, 0.2]), np.full(n, 0.35)), c)
        c = _mix(c, c * np.array([1.08, 0.86, 0.86]), fbm(P * 0.2, 2, s + 3) * 0.6)
    elif kind == 'corpse':
        c *= (0.85 + 0.3 * fbm(P * 0.3, 4, s))[:, None]
        c = _mix(c, np.array([0.24, 0.3, 0.26]), np.clip(fbm(P * 0.18, 3, s + 7) - 0.55, 0, 1) * 1.6)
        crack = ridged(P * 0.55, s + 2) > 0.97
        c[crack] *= 0.68
        c[vnoise(P * 2.7, s + 1) > 0.9] *= 1.25
    elif kind == 'bone':
        c *= (0.9 + 0.15 * fbm(P * 0.6, 3, s))[:, None]
        c = _mix(c, np.array([0.55, 0.45, 0.32]), np.clip(fbm(P * 0.15, 3, s + 4) - 0.5, 0, 1) * 1.2)
        crack = ridged(P * 0.9, s + 6) > 0.95
        c[crack] *= 0.55
    elif kind == 'blood':
        c *= (0.75 + 0.45 * fbm(P * 0.7, 4, s))[:, None]
        hi = fbm(P * 1.3, 3, s + 1) > 0.66
        c[hi] = c[hi] * 1.5 + 0.06
    elif kind in ('glow', 'rune', 'star', 'eye', 'ender'):
        core = np.clip(edge / 0.6, 0, 1)
        c = c * (0.75 + 0.35 * core)[:, None] + (0.15 * core)[:, None]
    elif kind in ('iron', 'plate', 'blade'):
        st = P * np.array([0.35, 3.5, 0.35]) if kind != 'blade' else P * np.array([0.5, 4.0, 0.5])
        c *= (0.88 + 0.16 * fbm(st, 3, s))[:, None]
        scratch = np.abs(vnoise(P * np.array([0.5, 6.0, 0.5]) + 5, s + 3) - 0.5) < 0.012
        c[scratch] = c[scratch] * 1.35 + 0.05
        if kind == 'iron':
            rust = fbm(P * 0.4, 4, s + 8) > 0.68
            c = np.where(rust[:, None], _mix(c, np.array([0.45, 0.24, 0.12]), np.full(n, 0.6)), c)
        c = c * (1 + 0.35 * np.exp(-edge / 0.25))[:, None]
        if kind == 'blade':
            band = np.exp(-((uvw[:, 1] % 4.0) - 2.0) ** 2) * 0.15
            c = c + band[:, None]
    elif kind in ('gold', 'bronze'):
        c *= (0.85 + 0.3 * fbm(P * 0.8, 3, s))[:, None]
        engr = (np.floor(uvw[:, 0] * 2) + np.floor(uvw[:, 1] * 2)) % 2 == 0
        c[engr] *= 0.93
        c = c * (1 + 0.45 * np.exp(-edge / 0.3))[:, None]
        if kind == 'bronze':
            c = _mix(c, np.array([0.25, 0.45, 0.38]), np.clip(fbm(P * 0.5, 3, s + 2) - 0.62, 0, 1) * 2.0)
    elif kind == 'stitch':
        c *= (0.8 + 0.4 * (np.sin(uvw[:, 0] * 9 + uvw[:, 1] * 9) > 0.3))[:, None]
    elif kind == 'fur':
        strand = fbm(P * np.array([2.2, 0.22, 2.2]), 3, s)
        fine = vnoise(P * np.array([5.0, 0.6, 5.0]), s + 1)
        c *= (0.7 + 0.45 * strand + 0.15 * fine)[:, None]
        tip = (uvw[:, 1] % 1.6) / 1.6
        c *= (0.85 + 0.25 * tip)[:, None]
    elif kind in ('cloth', 'cloth_star'):
        weave = ((np.floor(uvw[:, 0] * 4) + np.floor(uvw[:, 1] * 4)) % 2) * 0.06
        fold = fbm(P * np.array([0.4, 0.08, 0.4]), 3, s)
        c *= (0.8 + 0.35 * fold - weave)[:, None]
        if kind == 'cloth_star':
            star = (vnoise(P * 1.6, s + 13) > 0.93) & (fbm(P * 0.3, 2, s + 2) > 0.45)
            c[star] = np.array([0.95, 0.82, 0.48])
        c = c * (1 - 0.12 * np.exp(-edge / 0.2))[:, None]
    elif kind in ('leather', 'hide'):
        wr = fbm(P * np.array([0.9, 0.3, 0.9]), 4, s)
        c *= (0.82 + 0.3 * wr)[:, None]
        if kind == 'hide':
            scar = np.abs(fbm(P * 0.25 + 3, 3, s + 5) - 0.5) < 0.005
            c[scar] *= 0.86
            c *= (0.94 + 0.12 * vnoise(P * 4.0, s + 8))[:, None]
        else:
            dash = (edge > 0.18) & (edge < 0.3) & (np.floor((uvw[:, 0] + uvw[:, 1]) * 2) % 2 == 0)
            c[dash] *= 0.6
    elif kind == 'scales':  # 竜の鱗: 面の上に重なり合う鱗(下の縁が影になり、上の縁が光る)、ところどころ色むら
        su, sv = uvw[:, 0] / 1.3, uvw[:, 1] / 1.0
        row = np.floor(sv)
        fu = (su + row * 0.5) % 1.0 - 0.5
        fv = sv % 1.0
        d = np.sqrt(fu * fu * 1.6 + (fv - 0.15) ** 2)
        c *= (0.78 + 0.3 * fbm(P * 0.35, 3, s))[:, None]
        c *= (1.12 - 0.42 * np.clip(d, 0, 1))[:, None]
        c[(d > 0.62) & (d < 0.72)] *= 0.62
        c = _mix(c, c * np.array([1.15, 1.1, 0.75]), np.clip(fbm(P * 0.22, 3, s + 5) - 0.6, 0, 1) * 2.0)
    elif kind.startswith('fade:'):  # 鱗の色の移り: 箱の中の y が y0 → y1 で base から (r,g,b) へ滑らかに変わる('fade:y0:y1:r:g:b'。火口の竜の腹)
        _, y0, y1, r2, g2, b2 = kind.split(':')
        y0, y1 = float(y0), float(y1)
        t = np.clip((L[:, 1] - y0) / (y1 - y0), 0, 1)
        t = t * t * (3 - 2 * t)
        c = _mix(c, np.tile(np.array([float(r2), float(g2), float(b2)]) / 255.0, (n, 1)), t)
        su, sv = uvw[:, 0] / 1.6, uvw[:, 1] / 1.2
        row = np.floor(sv)
        fu = (su + row * 0.5) % 1.0 - 0.5
        d = np.sqrt(fu * fu * 1.6 + (sv % 1.0 - 0.15) ** 2)
        c *= (0.82 + 0.26 * fbm(P * 0.3, 3, s))[:, None]
        c *= (1.06 - 0.2 * np.clip(d, 0, 1))[:, None]
    elif kind.startswith('wing:') or kind.startswith('wingq:'):  # 翼の膜を 1 枚の面に見せる: 箱の中の (y, z) で形を切り抜く(透明)。火口の竜
        y, z = L[:, 1], L[:, 2]
        if kind.startswith('wing:'):   # 'wing:g0:La:Lb:sag' = 要(手首)から扇に開く三角。隣の指(角度 g0)まで。後ろの縁は指先 La と Lb を結ぶ弧
            _, g0, La, Lb, sag = kind.split(':')
            g0, La, Lb, sag = math.radians(float(g0)), float(La), float(Lb), float(sag)
            rr = np.hypot(y, z)
            ph = np.arctan2(z, y)
            f = np.clip(ph / g0, 0, 1)
            rmax = La + (Lb - La) * f - sag * 0.5 * (La + Lb) * np.sin(np.pi * f)
            inside = (z >= -0.05) & (ph <= g0 + np.arctan2(0.45, np.maximum(rr, 0.5))) & (rr <= rmax)
            rim = rmax - rr
        else:                          # 'wingq:len:z0:z1:sag' = 骨に沿う帯(付け根の奥行き z0 → 先の奥行き z1)。後ろの縁は弧
            _, Ln, d0, d1, sag = kind.split(':')
            Ln, d0, d1, sag = float(Ln), float(d0), float(d1), float(sag)
            f = np.clip(y / Ln, 0, 1)
            dmax = d0 + (d1 - d0) * f - sag * 0.5 * (d0 + d1) * np.sin(np.pi * f)
            inside = (z >= -0.05) & (z <= dmax)
            rr, rim = np.hypot(y, z), dmax - z
        c *= (0.86 + 0.2 * fbm(P * 0.18, 3, s))[:, None]
        c *= (0.96 + 0.04 * np.sin(rr * 0.45))[:, None]                                  # 要からの淡い輪(面をまたいで繋がる)
        c *= (0.72 + 0.28 * np.clip(rim / 1.6, 0, 1))[:, None]                           # 後ろの縁は濃く
        c = np.concatenate([c, inside.astype(np.float64)[:, None]], axis=1)
    elif kind == 'shell':  # 甲羅: まだらの殻、小さな窪み、縁ほど明るい、錆色の斑
        c *= (0.8 + 0.3 * fbm(P * 0.4, 4, s))[:, None]
        c[vnoise(P * 2.4, s + 3) > 0.84] *= 0.72
        c = _mix(c, np.array([0.5, 0.24, 0.16]), np.clip(fbm(P * 0.25, 3, s + 6) - 0.6, 0, 1) * 1.8)
        c = c * (1 + 0.3 * np.exp(-edge / 0.3))[:, None]
    elif kind == 'membrane':
        c *= (0.75 + 0.4 * fbm(P * 0.5, 4, s))[:, None]
        vein = np.abs(fbm(P * 0.4 + 7, 3, s + 3) - 0.5) < 0.025
        c[vein] *= 0.6
    elif kind == 'horn':
        ring = 0.5 + 0.5 * np.sin(L[:, 1] * 2.6 + fbm(P * 0.8, 2, s) * 3)
        c *= (0.84 + 0.18 * ring + 0.08 * fbm(P * 1.5, 2, s + 1))[:, None]
    elif kind == 'hoof':
        c *= (0.8 + 0.35 * fbm(P * np.array([2.0, 0.3, 2.0]), 3, s))[:, None]
    elif kind == 'wood':
        g = np.sin(L[:, 0] * 6 + L[:, 2] * 6 + fbm(P * np.array([0.6, 0.1, 0.6]), 3, s) * 8)
        c *= (0.85 + 0.12 * g)[:, None]
    elif kind == 'chain':
        rx = (uvw[:, 0] * 2.5) % 1 - 0.5
        ry = ((uvw[:, 1] * 2.5) + np.floor(uvw[:, 0] * 2.5) * 0.5) % 1 - 0.5
        ringd = np.abs(np.sqrt(rx * rx + ry * ry) - 0.3)
        c *= np.where(ringd < 0.12, 1.15, 0.45)[:, None]
    elif kind == 'stone':
        c *= (0.78 + 0.35 * fbm(P * 0.5, 4, s))[:, None]
        c[ridged(P * 0.4, s + 3) > 0.95] *= 0.6
    elif kind == 'rope':
        c *= (0.75 + 0.3 * (np.sin((uvw[:, 0] + uvw[:, 1]) * 8) > 0))[:, None]
    elif kind == 'sac':
        c *= (0.75 + 0.4 * fbm(P * 0.6, 4, s))[:, None]
        vein = np.abs(fbm(P * 0.5 + 2, 3, s + 9) - 0.5) < 0.03
        c[vein] = np.array([0.95, 0.2, 0.25])
        hi = fbm(P * 1.1, 3, s + 4) > 0.7
        c[hi] = c[hi] * 1.4 + 0.08
    elif kind == 'void':
        c *= (0.8 + 0.4 * vnoise(P * 2.0, s))[:, None]
    elif kind == 'crystal':  # 水晶: 面ごとに明るさの違う切子、縁の光、内側の筋、ところどころのきらめき
        facet = vnoise(np.floor(P * 0.9 + fbm(P * 0.3, 2, s)[:, None] * 1.5) + 0.5, s + 2)
        c *= (0.78 + 0.42 * facet)[:, None]
        streak = np.abs(fbm(P * np.array([0.3, 1.6, 0.3]), 3, s + 4) - 0.5) < 0.03
        c[streak] = c[streak] * 1.25 + 0.05
        c = c * (1 + 0.45 * np.exp(-edge / 0.22))[:, None]
        c[vnoise(P * 3.3, s + 7) > 0.93] += 0.22
    else:
        c *= (0.9 + 0.2 * fbm(P * 0.5, 3, s))[:, None]
    return c


EMISSIVE_KINDS = {'glow', 'rune', 'star', 'eye', 'ender'}

TRIM_KINDS = {'gold', 'bronze', 'glow', 'rune', 'star', 'eye', 'stitch', 'chain', 'rope'}
MIN_T = 0.4      # 箱の最小の厚み(薄い板のちらつき防止)
TRIM_INF = 0.02  # 飾りの箱を下地より少し膨らませる(Z ファイト防止)


def _fix(kind, x, y, zz, w, h, d):
    lo, sz = [x, y, zz], [w, h, d]
    for i in range(3):
        if sz[i] < MIN_T:
            lo[i] -= (MIN_T - sz[i]) / 2; sz[i] = MIN_T
    if kind in TRIM_KINDS:
        lo = [v - TRIM_INF for v in lo]; sz = [v + 2 * TRIM_INF for v in sz]
    return lo[0], lo[1], lo[2], sz[0], sz[1], sz[2]


def _euler(Rm):
    """R = Rz·Ry·Rx を (x, y, z) 度に分解する。"""
    y = math.asin(max(-1.0, min(1.0, -Rm[2, 0])))
    if abs(Rm[2, 0]) < 0.9999:
        x = math.atan2(Rm[2, 1], Rm[2, 2]); z = math.atan2(Rm[1, 0], Rm[0, 0])
    else:
        x = math.atan2(-Rm[1, 2], Rm[1, 1]); z = 0.0
    return [math.degrees(x), math.degrees(y), math.degrees(z)]


FACES = {  # 面: (法線(Java 空間), u の軸, v の軸, 面の位置) — 箱の中の座標 (x0..x1, y0..y1, z0..z1)
    'north': ((0, 0, -1), 'x', 'y', ('z', 0)), 'south': ((0, 0, 1), 'x', 'y', ('z', 1)),
    'west': ((-1, 0, 0), 'z', 'y', ('x', 0)), 'east': ((1, 0, 0), 'z', 'y', ('x', 1)),
    'up': ((0, -1, 0), 'x', 'z', ('y', 0)), 'down': ((0, 1, 0), 'x', 'z', ('y', 1)),
}
AX = {'x': 0, 'y': 1, 'z': 2}


def _rot(xr, yr, zr):
    cx, sx, cy, sy, cz, sz = math.cos(xr), math.sin(xr), math.cos(yr), math.sin(yr), math.cos(zr), math.sin(zr)
    Rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]]); Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]); Rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Rz @ Ry @ Rx


def export(model, ident, mats, out_geo, out_tex, out_glow, R=4.0, max_size=2048, seed=1, hurt_y=12.0, bounds=(4, 4), merge=True):
    """mats: 材質番号 → (kind, (r,g,b))。hurt_y: 被弾の揺れの支点(Java の y)。最上位の部位はすべて root → hurt の下に付く。"""
    # 1) 骨の決定と、各箱の位置・姿勢
    bones = []                     # dict(name, parent, pivot, rot, cubes)
    used = set()
    def uname(n):
        k, i = n, 1
        while k in used:
            k = '%s_%d' % (n, i); i += 1
        used.add(k)
        return k
    root_bone = dict(name='root', parent=None, pivot=[0, 0, 0], rot=None, cubes=[])
    used.add('root')
    bones.append(root_bone)
    hurt_bone = dict(name='hurt', parent='root', pivot=[0, 24 - hurt_y, 0], rot=None, cubes=[])
    used.add('hurt')
    bones.append(hurt_bone)
    faces = []                     # (cube_ref, face, wu, hv, ...)

    def has_named(p):
        return any((not AUTO.match(c.name)) or has_named(c) for c in p.children)

    def rec(part, parent_bone, abs_piv, Mf, M, T):
        """abs_piv: 今の枠の原点(骨の回転前の絶対座標)、Mf: 骨に対する今の枠の回転。"""
        for c in part.children:
            Rm = _rot(*c.rot)
            M2 = M @ Rm
            T2 = T + M @ np.array(c.off, dtype=np.float64)
            piv = list(np.array(abs_piv) + Mf @ np.array(c.off, dtype=np.float64))
            # 名前付きの部位と、名前付きの部位を子に持つ部位だけを骨にする。名前の無い部位(傾きも含む)は親の骨の箱にまとめる
            is_bone = (not AUTO.match(c.name)) or has_named(c) or (not merge and (bool(c.children) or any(abs(v) > 1e-6 for v in c.rot)))
            if is_bone:
                bn = dict(name=uname(c.name if not AUTO.match(c.name) else 'b' + c.name), parent=parent_bone['name'],
                          pivot=[piv[0], 24 - piv[1], piv[2]], rot=[math.degrees(v) for v in c.rot] if any(abs(v) > 1e-6 for v in c.rot) else None, cubes=[])
                bones.append(bn)
                target, Mf2 = bn, np.eye(3)
                cpiv = crot = None
            else:
                target, Mf2 = parent_bone, Mf @ Rm
                ang = _euler(Mf2)
                cpiv, crot = ([piv[0], 24 - piv[1], piv[2]], ang) if any(abs(a) > 1e-4 for a in ang) else (None, None)
            for (z, x, y, zz, w, h, d) in c.cubes:
                x, y, zz, w, h, d = _fix(mats[z][0], x, y, zz, w, h, d)
                cube = dict(origin=[piv[0] + x, 24 - (piv[1] + y + h), piv[2] + zz], size=[w, h, d], uv={})
                if cpiv: cube['pivot'] = cpiv; cube['rotation'] = crot
                target['cubes'].append(cube)
                for fname, (nrm, ua, va, fixed) in FACES.items():
                    dims = {'x': w, 'y': h, 'z': d}
                    faces.append(dict(cube=cube, face=fname, mat=z, box=(x, y, zz, w, h, d), M=M2, T=T2,
                                      wu=dims[ua], hv=dims[va], nrm=nrm, ua=ua, va=va, fixed=fixed))
            rec(c, target, piv, Mf2, M2, T2)

    rec(model.root, hurt_bone, [0, 0, 0], np.eye(3), np.eye(3), np.zeros(3))

    # 2) UV の割り当て(棚詰め)。入らなければ解像度を下げる
    def pack(Rr, W):
        x = y = rowh = 0
        out = []
        for f in faces:
            pw, ph = max(1, int(math.ceil(f['wu'] * Rr))), max(1, int(math.ceil(f['hv'] * Rr)))
            if x + pw > W:
                x, y, rowh = 0, y + rowh, 0
            out.append((x, y, pw, ph))
            x += pw
            rowh = max(rowh, ph)
        return out, y + rowh
    order = sorted(range(len(faces)), key=lambda i: -max(1, math.ceil(faces[i]['hv'] * R)))
    faces[:] = [faces[i] for i in order]
    Rr = R
    while True:
        W = 512
        while W <= max_size:
            rects, H = pack(Rr, W)
            if H <= W: break
            W *= 2
        if W <= max_size and H <= W: break
        Rr *= 0.85
    Hh = -(-H // 16) * 16     # 高さは 16 の倍数まで(2 の冪にすると下が空く。2026-12-08 容量の削減。tools/tex_repack.trim と同じ)
    tex = np.zeros((Hh, W, 4), dtype=np.float64)
    glow = np.zeros((Hh, W, 4), dtype=np.float64)
    light_dir = np.array([0.15, -1.0, -0.45]); light_dir /= np.linalg.norm(light_dir)  # 光の来る向き(Java 空間、y 下向き)

    # 3) 面ごとに塗る(先に全体の高さの範囲を出す)
    ys = []
    for f in faces:
        x, y, zz, w, h, d = f['box']
        for cx in (x, x + w):
            for cy in (y, y + h):
                for cz in (zz, zz + d):
                    ys.append(float((f['M'] @ np.array([cx, cy, cz]))[1] + f['T'][1]))
    ymin, ymax = min(ys), max(ys)
    rng_grime = seed + 997
    for f, (rx, ry, pw, ph) in zip(faces, rects):
        f['cube']['uv'][f['face']] = {'uv': [rx, ry], 'uv_size': [pw, ph]}
        kind, base = mats[f['mat']]
        x, y, zz, w, h, d = f['box']
        lo = np.array([x, y, zz]); size = np.array([w, h, d])
        iu, iv = np.meshgrid((np.arange(pw) + 0.5) / pw, (np.arange(ph) + 0.5) / ph)
        iu = iu.ravel(); iv = iv.ravel()
        loc = np.tile(lo.astype(np.float64), (len(iu), 1))
        ua, va = AX[f['ua']], AX[f['va']]
        loc[:, ua] += iu * size[ua]
        loc[:, va] += iv * size[va]
        fa, fv = f['fixed']
        loc[:, AX[fa]] += fv * size[AX[fa]]
        P = (f['M'] @ loc.T).T + f['T']
        nrm = f['M'] @ np.array(f['nrm'], dtype=np.float64)
        uvw = np.stack([iu * size[ua], iv * size[va]], axis=1)
        edge = np.minimum(np.minimum(uvw[:, 0], size[ua] - uvw[:, 0]), np.minimum(uvw[:, 1], size[va] - uvw[:, 1]))
        col = paint(kind, base, P, loc, uvw, edge, seed + f['mat'] * 31)
        alpha = None
        if col.shape[1] == 4: alpha, col = col[:, 3], col[:, :3]      # 形を切り抜く材質(翼の膜)
        emissive = kind in EMISSIVE_KINDS
        if alpha is not None:
            col = col * (0.62 + 0.38 * max(0.0, float((f['M'] @ np.array(f['nrm'], dtype=np.float64)) @ light_dir)))   # 箱の縁の陰は付けない
        elif not emissive:
            lit = 0.58 + 0.42 * max(0.0, float(nrm @ light_dir))
            ao = 0.8 + 0.2 * np.clip(edge / 0.45, 0, 1)
            # 縁ごとの外向き(世界の向き)。上を向く縁は明るく、下を向く縁と下面は暗く
            ea, eb = np.zeros(3), np.zeros(3); ea[ua] = 1; eb[va] = 1
            ea, eb = f['M'] @ ea, f['M'] @ eb
            sides = ((uvw[:, 0], -ea), (size[ua] - uvw[:, 0], ea), (uvw[:, 1], -eb), (size[va] - uvw[:, 1], eb))
            hl = sum(np.exp(-dd / 0.22) * max(0.0, -float(dv[1])) for dd, dv in sides)
            dk = sum(np.exp(-dd / 0.35) * max(0.0, float(dv[1])) for dd, dv in sides)
            if nrm[1] < -0.6: hl = hl + 0.6 * np.exp(-edge / 0.22)
            soft = kind in ('cloth', 'cloth_star', 'fur', 'flesh', 'membrane', 'sac')
            col = col * (1 + (0.14 if soft else 0.3) * np.clip(hl, 0, 1.5))[:, None]
            col = col * (1 - 0.28 * np.clip(dk, 0, 1))[:, None]
            if nrm[1] > 0.6: col = col * 0.82
            # 継ぎ目の汚れ(縁と下側に、まだらに)
            gm = np.clip(fbm(P * 0.35, 3, rng_grime) - 0.42, 0, 1) * 2.2 * (0.45 * np.clip(dk, 0, 1) + 0.55 * np.exp(-edge / 0.5))
            col = _mix(col, col * np.array([0.55, 0.5, 0.45]), gm * (0.25 if kind in ('gold', 'bronze', 'blade') else 0.45))
            # 明度の三段: 胸から上は明るく、下半身は暗く
            t = np.clip((P[:, 1] - ymin) / max(1e-6, ymax - ymin), 0, 1)
            val = 1.07 - 0.07 * np.clip((t - 0.35) / 0.1, 0, 1) - 0.14 * np.clip((t - 0.62) / 0.1, 0, 1)
            col = col * (lit * ao * val)[:, None]
        col = np.clip(col, 0, 1)
        block = np.concatenate([col, np.ones((len(col), 1)) if alpha is None else alpha[:, None]], axis=1).reshape(ph, pw, 4)
        tex[ry:ry + ph, rx:rx + pw] = block
        if emissive: glow[ry:ry + ph, rx:rx + pw] = block
    Image.fromarray((tex * 255).astype(np.uint8), 'RGBA').save(out_tex, optimize=True)
    Image.fromarray((glow * 255).astype(np.uint8), 'RGBA').save(out_glow, optimize=True)

    # 4) geo.json
    def clean(v): return [round(float(a), 4) for a in v]
    out_bones = []
    for bn in bones:
        o = {'name': bn['name'], 'pivot': clean(bn['pivot'])}
        if bn['parent']: o['parent'] = bn['parent']
        if bn['rot']: o['rotation'] = clean(bn['rot'])
        if bn['cubes']:
            cs = []
            for cu in bn['cubes']:
                cc = {'origin': clean(cu['origin']), 'size': clean(cu['size']), 'uv': cu['uv']}
                if 'pivot' in cu: cc['pivot'] = clean(cu['pivot']); cc['rotation'] = clean(cu['rotation'])
                cs.append(cc)
            o['cubes'] = cs
        out_bones.append(o)
    geo = {'format_version': '1.12.0', 'minecraft:geometry': [{
        'description': {'identifier': 'geometry.' + ident, 'texture_width': W, 'texture_height': Hh,
                        'visible_bounds_width': bounds[0], 'visible_bounds_height': bounds[1], 'visible_bounds_offset': [0, bounds[1] / 2, 0]},
        'bones': out_bones}]}
    json.dump(geo, open(out_geo, 'w'), separators=(',', ':'))
    import joint_caps  # 肘・膝の継ぎ目隠し(テクスチャは本体の箱の面を借りるので、ここで足しても絵は変わらない)
    joint_caps.apply(out_geo)
    return dict(bones=[b['name'] for b in bones], size=(W, Hh), R=Rr, faces=len(faces))
