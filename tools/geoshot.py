"""geo.json を GeckoLib と同じ組み立て方で、テクスチャ(透明の抜き込み)と面の向きの陰で描く確認用の描画器。
使い方: python3 tools/geoshot.py <geo> <tex> <out.png> [yaw] [pitch] [anim.json 名前 時刻] [--size N] [--glow glowmask]
yaw: 見る向き(度)、pitch: 見下ろす角度(度)。動きを指定すると、その時刻の姿勢で描く。
"""
import json, math, sys
import numpy as np
from PIL import Image


def rz(a): c, s = math.cos(a), math.sin(a); return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])
def ry(a): c, s = math.cos(a), math.sin(a); return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
def rx(a): c, s = math.cos(a), math.sin(a); return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def anim_pose(anim_path, name, t, with_scale=False):
    """動きの json から時刻 t の骨ごとの (回転, 位置)。キーの間は線形。"""
    a = json.load(open(anim_path))['animations'][name]
    rot, pos, scl = {}, {}, {}
    for b, chs in a['bones'].items():
        for ch, keys in chs.items():
            if isinstance(keys, list): v = keys
            else:
                ks = sorted((float(k), v) for k, v in keys.items())
                v = ks[-1][1]
                for (t0, v0), (t1, v1) in zip(ks, ks[1:]):
                    if t0 <= t <= t1:
                        f = (t - t0) / (t1 - t0) if t1 > t0 else 0
                        v = [p + (q - p) * f for p, q in zip(v0, v1)]
                        break
                if t < ks[0][0]: v = ks[0][1]
            (rot if ch == 'rotation' else pos if ch == 'position' else scl if ch == 'scale' else {})[b] = v
    if with_scale: return rot, pos, scl
    return rot, pos


def shot(geo_path, tex_path, out, yaw=200, pitch=20, size=900, pose=None, pos=None, glow_path=None, bg=(52, 52, 56), scl=None):
    g = json.load(open(geo_path))['minecraft:geometry'][0]
    T = np.asarray(Image.open(tex_path).convert('RGBA')).astype(float)
    Gl = np.asarray(Image.open(glow_path).convert('RGBA')).astype(float) if glow_path else None
    TH, TW = T.shape[:2]
    bones = {b['name']: b for b in g['bones']}
    pose, pos, scl = pose or {}, pos or {}, scl or {}
    mats = {}

    def M(name):
        if name in mats: return mats[name]
        b = bones[name]
        px, py, pz = b['pivot']; piv = np.array([-px, py, pz])
        r = b.get('rotation', [0, 0, 0]); add = pose.get(name, (0, 0, 0))
        Rm = rz(math.radians(r[2] + add[2])) @ ry(-math.radians(r[1] + add[1])) @ rx(-math.radians(r[0] + add[0]))
        pp = pos.get(name, (0, 0, 0))
        if name in scl: Rm = Rm @ np.diag(scl[name])        # 骨の伸び縮み(支点まわり)
        A = np.eye(4); A[:3, :3] = Rm; A[:3, 3] = piv - Rm @ piv + np.array([-pp[0], pp[1], pp[2]])
        if b.get('parent'): A = M(b['parent']) @ A
        mats[name] = A; return A

    # 面: 4 隅(単位立方体の座標)と UV の向き
    F = {'north': ([(1, 1, 0), (0, 1, 0), (0, 0, 0), (1, 0, 0)], (0, 0, -1)),
         'south': ([(0, 1, 1), (1, 1, 1), (1, 0, 1), (0, 0, 1)], (0, 0, 1)),
         'east': ([(0, 1, 0), (0, 1, 1), (0, 0, 1), (0, 0, 0)], (-1, 0, 0)),
         'west': ([(1, 1, 1), (1, 1, 0), (1, 0, 0), (1, 0, 1)], (1, 0, 0)),
         'up': ([(1, 1, 1), (0, 1, 1), (0, 1, 0), (1, 1, 0)], (0, 1, 0)),
         'down': ([(1, 0, 0), (0, 0, 0), (0, 0, 1), (1, 0, 1)], (0, -1, 0))}
    quads = []
    for b in g['bones']:
        A = M(b['name'])
        for c in b.get('cubes', []):
            ox, oy, oz = c['origin']; w, h, d = c['size']
            x0 = -(ox + w)
            Rc = None
            if 'rotation' in c:
                cr = c['rotation']; cpv = np.array([-c['pivot'][0], c['pivot'][1], c['pivot'][2]])
                Rc = rz(math.radians(cr[2])) @ ry(-math.radians(cr[1])) @ rx(-math.radians(cr[0]))
            for fn, (cs, nrm) in F.items():
                if fn not in c['uv']: continue
                u = c['uv'][fn]; (ux, uy), (uw, uh) = u['uv'], u['uv_size']
                P = []
                for (a, bb, cc) in cs:
                    q = np.array([x0 + a * w, oy + bb * h, oz + cc * d])
                    if Rc is not None: q = cpv + Rc @ (q - cpv)
                    P.append((A @ np.append(q, 1))[:3])
                uvs = [(ux, uy), (ux + uw, uy), (ux + uw, uy + uh), (ux, uy + uh)]
                quads.append((np.array(P), uvs))
    # 視点
    cyw, syw = math.cos(math.radians(yaw)), math.sin(math.radians(yaw))
    cp, sp = math.cos(math.radians(pitch)), math.sin(math.radians(pitch))

    def view(p):
        X, Y, Z = p[..., 0], p[..., 1], p[..., 2]
        X, Z = X * cyw + Z * syw, -X * syw + Z * cyw
        Y, Z = Y * cp - Z * sp, Y * sp + Z * cp
        return np.stack([X, Y, Z], -1)
    allp = view(np.concatenate([q[0] for q in quads]))
    lo, hi = allp.min(0), allp.max(0)
    span = max(hi[0] - lo[0], hi[1] - lo[1]) * 1.08
    sc = size / span
    cx, cy = (lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2
    img = np.zeros((size, size, 3)); img[:] = bg
    zb = np.full((size, size), -1e9)
    L = np.array([0.4, 0.8, -0.45]); L /= np.linalg.norm(L)
    for P, uvs in quads:
        V = view(P)
        S = np.stack([(V[:, 0] - cx) * sc + size / 2, size / 2 - (V[:, 1] - cy) * sc, V[:, 2]], -1)
        n = np.cross(P[1] - P[0], P[3] - P[0]); nl = np.linalg.norm(n)
        shade = 1.0 if nl < 1e-9 else 0.55 + 0.45 * abs(np.dot(n / nl, L))
        for tri in ((0, 1, 2), (0, 2, 3)):
            s = S[list(tri)]; uv = np.array([uvs[i] for i in tri], float)
            xmin, xmax = int(max(0, math.floor(s[:, 0].min()))), int(min(size - 1, math.ceil(s[:, 0].max())))
            ymin, ymax = int(max(0, math.floor(s[:, 1].min()))), int(min(size - 1, math.ceil(s[:, 1].max())))
            if xmax < xmin or ymax < ymin: continue
            (x1, y1), (x2, y2), (x3, y3) = s[:, :2]
            den = (y2 - y3) * (x1 - x3) + (x3 - x2) * (y1 - y3)
            if abs(den) < 1e-9: continue
            xs, ys = np.meshgrid(np.arange(xmin, xmax + 1) + 0.5, np.arange(ymin, ymax + 1) + 0.5)
            l1 = ((y2 - y3) * (xs - x3) + (x3 - x2) * (ys - y3)) / den
            l2 = ((y3 - y1) * (xs - x3) + (x1 - x3) * (ys - y3)) / den
            l3 = 1 - l1 - l2
            m = (l1 >= -1e-4) & (l2 >= -1e-4) & (l3 >= -1e-4)
            if not m.any(): continue
            z = l1 * s[0, 2] + l2 * s[1, 2] + l3 * s[2, 2]
            u = l1 * uv[0, 0] + l2 * uv[1, 0] + l3 * uv[2, 0]
            v = l1 * uv[0, 1] + l2 * uv[1, 1] + l3 * uv[2, 1]
            ui = np.clip(np.floor(u).astype(int), 0, TW - 1); vi = np.clip(np.floor(v).astype(int), 0, TH - 1)
            texel = T[vi, ui]
            sub = zb[ymin:ymax + 1, xmin:xmax + 1]
            ok = m & (texel[..., 3] > 127) & (z > sub)
            if not ok.any(): continue
            col = texel[..., :3] * shade
            if Gl is not None:
                gt = Gl[vi, ui]
                col = np.where((gt[..., 3] > 127)[..., None], gt[..., :3], col)
            region = img[ymin:ymax + 1, xmin:xmax + 1]
            region[ok] = col[ok]
            sub[ok] = z[ok]
    Image.fromarray(np.clip(img, 0, 255).astype(np.uint8)).save(out)


if __name__ == '__main__':
    args = [a for a in sys.argv[1:]]
    size = 900
    glow = None
    if '--size' in args: i = args.index('--size'); size = int(args[i + 1]); del args[i:i + 2]
    if '--glow' in args: i = args.index('--glow'); glow = args[i + 1]; del args[i:i + 2]
    geo, tex, out = args[:3]
    yaw = float(args[3]) if len(args) > 3 else 200
    pitch = float(args[4]) if len(args) > 4 else 20
    pose = pos = None
    if len(args) > 7: pose, pos = anim_pose(args[5], args[6], float(args[7]))
    shot(geo, tex, out, yaw, pitch, size, pose, pos, glow)
