"""DSL のモデル(model_dsl)を、バニラの Minecraft と同じ質感の GeckoLib モデルと絵に書き出す(敵用。依頼者の指定 2026-11-11)。

geo_export.export との違い:
- 絵の細かさはバニラと同じ 1 単位(1/16 ブロック)= 1 画素。箱の大きさは整数にする(端数は切り上げて塗る)。
- 塗りはドット絵: 材質ごとの 3〜4 段の色の階調を、画素ごとのばらつきで選ぶ(滑らかな陰影・汚れは描かない)。
  光の向きはゲームの描画が付けるので、焼き込みは上面を少し明るく・下面を少し暗くするだけ。
- 目・鼻・模様は「塗りの印」(decal)で描く: 部位の空間に箱を置き、その中に入った面の画素を指定の色にする。
骨と箱の組み立て方・座標は geo_export と同じ(Java の空間: 1/16 ブロック、y 下向き、足元 y=24、前が z 負、+x がモブの左)。
"""
import json
import math

import numpy as np
from PIL import Image

from geo_export import AUTO, FACES, AX, _rot, _euler

EMISSIVE = {'eye', 'glow'}
MIN_T = 1.0  # 箱の最小の厚み(1 画素)


def _hash(x, y, z, s):
    h = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791) ^ (s * 2654435761)
    h &= 0xFFFFFFFF
    h ^= h >> 13
    h = (h * 1274126177) & 0xFFFFFFFF
    return (h ^ (h >> 16)) / 0xFFFFFFFF


# 材質ごとの階調(明るさの倍率、暗い → 明るい)と、各段の出やすさ
RAMPS = {
    'fur': ((0.78, 0.9, 1.0, 1.1), (0.12, 0.3, 0.4, 0.18)),
    'hide': ((0.82, 0.92, 1.0, 1.07), (0.1, 0.3, 0.45, 0.15)),
    'gel': ((0.86, 0.95, 1.0, 1.12), (0.08, 0.3, 0.5, 0.12)),
    'stone': ((0.72, 0.86, 1.0, 1.1), (0.14, 0.3, 0.4, 0.16)),
    'moss': ((0.75, 0.9, 1.0, 1.15), (0.15, 0.3, 0.35, 0.2)),
    'skin': ((0.85, 0.94, 1.0, 1.06), (0.08, 0.3, 0.5, 0.12)),
    'cloth': ((0.8, 0.92, 1.0, 1.06), (0.15, 0.35, 0.4, 0.1)),
    'leather': ((0.78, 0.9, 1.0, 1.08), (0.15, 0.3, 0.4, 0.15)),
    'wood': ((0.78, 0.9, 1.0, 1.08), (0.15, 0.3, 0.4, 0.15)),
    'metal': ((0.8, 0.95, 1.05, 1.2), (0.1, 0.35, 0.4, 0.15)),
    'bone': ((0.88, 0.95, 1.0, 1.05), (0.08, 0.3, 0.5, 0.12)),
    'flat': ((1.0,), (1.0,)),
    'lace': ((0.78, 0.9, 1.0, 1.08), (0.15, 0.3, 0.4, 0.15)),
}
# 影絵の革(lace): 黒い革に透かし彫りの穴。穴は 1 画素で、面の縁を 1 画素残して、2 画素おきに互い違いに並べる。穴は光る(発光の絵へ)
LACE_LIGHT = (176, 236, 150)


def lace_hole(i, j, pw, ph):
    if pw < 3 or ph < 3 or i == 0 or j == 0 or i == pw - 1 or j == ph - 1:
        return False
    return j % 2 == 1 and (i + (j // 2) % 2) % 2 == 1


def _shade(kind, base, ip, s):
    """ip: 画素の位置(モデルの空間の整数)。kind の階調から1段を選んだ色(0..1)。"""
    ramp, weights = RAMPS.get(kind, RAMPS['hide'])
    x, y, z = int(ip[0]), int(ip[1]), int(ip[2])
    if kind == 'fur':  # 毛: 縦に2画素ずつ揃う筋
        r = _hash(x, y // 2, z, s)
    elif kind in ('hide', 'stone', 'moss'):  # 皮・岩: 2×2 のまだら + 1 画素の粒
        r = 0.6 * _hash(x // 2, y // 2, z // 2, s) + 0.4 * _hash(x, y, z, s + 1)
    elif kind == 'wood':  # 木目: 縦の筋
        r = 0.7 * _hash(x, 0, z, s) + 0.3 * _hash(x, y, z, s + 1)
    elif kind == 'cloth':  # 布: 1画素おきの織り目
        r = 0.5 * _hash(x, y, z, s) + (0.3 if (x + y + z) % 2 else 0.0)
    else:
        r = _hash(x, y, z, s)
    acc = 0.0
    k = ramp[-1]
    for v, w in zip(ramp, weights):
        acc += w
        if r <= acc:
            k = v
            break
    c = np.array(base, dtype=np.float64) / 255.0 * k
    if kind == 'stone' and _hash(x, y, z, s + 7) > 0.93:  # 岩のひび(暗い点)
        c = c * 0.6
    return c


def export(model, ident, mats, out_geo, out_tex, out_glow, decals=(), seed=1, hurt_y=12.0, bounds=(2, 2)):
    """mats: 材質番号 → (kind, (r,g,b))。decals: [(材質番号, 部位, x, y, z, w, h, d)](部位の空間の箱。中に入った面の画素をその色にする)。"""
    bones, used, faces = [], set(), []

    def uname(n):
        k, i = n, 1
        while k in used:
            k = '%s_%d' % (n, i)
            i += 1
        used.add(k)
        return k

    root_bone = dict(name='root', parent=None, pivot=[0, 0, 0], rot=None, cubes=[])
    hurt_bone = dict(name='hurt', parent='root', pivot=[0, 24 - hurt_y, 0], rot=None, cubes=[])
    used.update(('root', 'hurt'))
    bones += [root_bone, hurt_bone]
    xforms = {}  # 部位 → (M, T)(休みの姿勢での、部位の空間 → モデルの空間)

    def has_named(p):
        return any((not AUTO.match(c.name)) or has_named(c) for c in p.children)

    def rec(part, parent_bone, abs_piv, Mf, M, T):
        for c in part.children:
            Rm = _rot(*c.rot)
            M2 = M @ Rm
            T2 = T + M @ np.array(c.off, dtype=np.float64)
            xforms[id(c)] = (M2, T2)
            piv = list(np.array(abs_piv) + Mf @ np.array(c.off, dtype=np.float64))
            is_bone = (not AUTO.match(c.name)) or has_named(c)
            if is_bone:
                bn = dict(name=uname(c.name if not AUTO.match(c.name) else 'b' + c.name), parent=parent_bone['name'],
                          pivot=[piv[0], 24 - piv[1], piv[2]], rot=[math.degrees(v) for v in c.rot] if any(abs(v) > 1e-6 for v in c.rot) else None, cubes=[])
                bones.append(bn)
                target, Mf2, cpiv, crot = bn, np.eye(3), None, None
            else:
                target, Mf2 = parent_bone, Mf @ Rm
                ang = _euler(Mf2)
                cpiv, crot = ([piv[0], 24 - piv[1], piv[2]], ang) if any(abs(a) > 1e-4 for a in ang) else (None, None)
            for (z, x, y, zz, w, h, d) in c.cubes:
                w, h, d = max(MIN_T, w), max(MIN_T, h), max(MIN_T, d)
                cube = dict(origin=[piv[0] + x, 24 - (piv[1] + y + h), piv[2] + zz], size=[w, h, d], uv={})
                if cpiv:
                    cube['pivot'] = cpiv
                    cube['rotation'] = crot
                target['cubes'].append(cube)
                for fname, (nrm, ua, va, fixed) in FACES.items():
                    dims = {'x': w, 'y': h, 'z': d}
                    faces.append(dict(cube=cube, face=fname, mat=z, box=(x, y, zz, w, h, d), M=M2, T=T2,
                                      wu=dims[ua], hv=dims[va], nrm=nrm, ua=ua, va=va, fixed=fixed))
            rec(c, target, piv, Mf2, M2, T2)

    rec(model.root, hurt_bone, [0, 0, 0], np.eye(3), np.eye(3), np.zeros(3))

    # 塗りの印: 部位の空間の箱 → モデルの空間で調べられる形(逆の変換)
    dec = []
    for (mat, part, x, y, zz, w, h, d) in decals:
        M, T = xforms[id(part)]
        dec.append((mat, np.linalg.inv(M), T, np.array([x, y, zz]) - 0.01, np.array([x + w, y + h, zz + d]) + 0.01))

    # UV: 1 単位 = 1 画素。棚に詰める
    def pack(W):
        x = y = rowh = 0
        out = []
        for f in faces:
            pw, ph = max(1, int(math.ceil(f['wu'] - 1e-6))), max(1, int(math.ceil(f['hv'] - 1e-6)))
            if x + pw > W:
                x, y, rowh = 0, y + rowh, 0
            out.append((x, y, pw, ph))
            x += pw
            rowh = max(rowh, ph)
        return out, y + rowh

    faces.sort(key=lambda f: -max(1, math.ceil(f['hv'])))
    W = 64
    while True:
        rects, H = pack(W)
        if H <= W or W >= 1024:
            break
        W *= 2
    Hh = 16
    while Hh < H:
        Hh *= 2
    tex = np.zeros((Hh, W, 4))
    glow = np.zeros((Hh, W, 4))
    for f, (rx, ry, pw, ph) in zip(faces, rects):
        f['cube']['uv'][f['face']] = {'uv': [rx, ry], 'uv_size': [pw, ph]}
        x, y, zz, w, h, d = f['box']
        lo, size = np.array([x, y, zz], float), np.array([w, h, d], float)
        ua, va = AX[f['ua']], AX[f['va']]
        fa, fv = f['fixed']
        nrm = f['M'] @ np.array(f['nrm'], float)
        face_k = 1.08 if nrm[1] < -0.6 else 0.8 if nrm[1] > 0.6 else 1.0  # 上面は明るく、下面は暗く
        for j in range(ph):
            for i in range(pw):
                loc = lo.copy()
                loc[ua] += (i + 0.5) / pw * size[ua]
                loc[va] += (j + 0.5) / ph * size[va]
                loc[AX[fa]] += fv * size[AX[fa]]
                P = f['M'] @ loc + f['T']
                mat = f['mat']
                for (dm, Minv, T, a, b) in dec:  # 後に書いた印が勝つ
                    q = Minv @ (P - T)
                    if np.all(q >= a) and np.all(q <= b):
                        mat = dm
                kind, base = mats[mat]
                # 画素の位置(整数): 面の外向きへ半画素ずらしてから丸める(隣の面と模様が揃う)
                ip = np.floor(P + nrm * 0.25)
                col = _shade(kind, base, ip, seed + mat * 31)
                hole = kind == 'lace' and lace_hole(i, j, pw, ph)
                if hole:
                    col = np.array(LACE_LIGHT, dtype=np.float64) / 255.0
                elif kind not in EMISSIVE:
                    col = col * face_k
                tex[ry + j, rx + i, :3] = np.clip(col, 0, 1)
                tex[ry + j, rx + i, 3] = 1
                if kind in EMISSIVE or hole:
                    glow[ry + j, rx + i, :3] = np.clip(col, 0, 1)
                    glow[ry + j, rx + i, 3] = 1
    if glow[..., 3].sum() == 0:  # GeckoLib は全部透明の発光の絵で落ちる(KNOWHOW §6.1)
        glow[Hh - 1, W - 1] = (0, 0, 0, 1)
    Image.fromarray((tex * 255).astype(np.uint8), 'RGBA').save(out_tex, optimize=True)
    Image.fromarray((glow * 255).astype(np.uint8), 'RGBA').save(out_glow, optimize=True)

    def clean(v):
        return [round(float(a), 4) for a in v]

    out_bones = []
    for bn in bones:
        o = {'name': bn['name'], 'pivot': clean(bn['pivot'])}
        if bn['parent']:
            o['parent'] = bn['parent']
        if bn['rot']:
            o['rotation'] = clean(bn['rot'])
        if bn['cubes']:
            cs = []
            for cu in bn['cubes']:
                cc = {'origin': clean(cu['origin']), 'size': clean(cu['size']), 'uv': cu['uv']}
                if 'pivot' in cu:
                    cc['pivot'] = clean(cu['pivot'])
                    cc['rotation'] = clean(cu['rotation'])
                cs.append(cc)
            o['cubes'] = cs
        out_bones.append(o)
    geo = {'format_version': '1.12.0', 'minecraft:geometry': [{
        'description': {'identifier': 'geometry.' + ident, 'texture_width': W, 'texture_height': Hh,
                        'visible_bounds_width': bounds[0], 'visible_bounds_height': bounds[1], 'visible_bounds_offset': [0, bounds[1] / 2, 0]},
        'bones': out_bones}]}
    json.dump(geo, open(out_geo, 'w'), separators=(',', ':'))
    import joint_caps
    joint_caps.apply(out_geo)
    return dict(bones=[b['name'] for b in bones], size=(W, Hh), faces=len(faces))
