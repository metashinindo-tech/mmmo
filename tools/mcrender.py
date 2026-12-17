#!/usr/bin/env python3
"""ブロックのモデルと絵でそのまま描く等角の絵(建物の見た目の確認用。2026-11-18)。

voxel_lib.render は 1 マスを色の箱で描くので、階段・板ガラス・柵・家具の形が分からない。こちらはブロックの状態 → モデル(要素の箱)→
面の絵を、ゲームと同じ形で描く(バニラのクライアントの jar と Handcrafted の jar から読む)。光は上 1.0・横 0.8 / 0.6 の固定。
使い方: render(voxels, out, yaw=0, scale=16)。voxels = {(x, y, z): 状態の文字列}(voxel_lib.Stamp.v)。
yaw = 見る向き(0 = 南東から、1 = 南西、2 = 北西、3 = 北東)。正面が北の型は yaw 2 か 3 で正面が見える。
"""
import functools
import glob
import io
import json
import math
import os
import zipfile

from PIL import Image, ImageDraw

import voxel_lib

_JARS = None


def jars():
    global _JARS
    if _JARS is None:
        out = []
        v = voxel_lib._jar()
        if v:
            out.append(v)
        for pat in ('~/.gradle/caches/modules-2/files-2.1/maven.modrinth/handcrafted/*/*/handcrafted-*.jar',):
            for f in glob.glob(os.path.expanduser(pat)):
                if 'sources' not in f:
                    out.append(zipfile.ZipFile(f))
        _JARS = out
    return _JARS


RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources')


@functools.lru_cache(maxsize=None)
def read(path):
    for j in jars():
        try:
            return j.read(path)
        except KeyError:
            continue
    f = os.path.join(RES, path)       # 本作の素材(mmmo)
    if os.path.exists(f):
        with open(f, 'rb') as fh:
            return fh.read()
    return None


@functools.lru_cache(maxsize=None)
def read_json(path):
    b = read(path)
    return json.loads(b) if b else None


def ns(name):
    return name.split(':', 1) if ':' in name else ('minecraft', name)


@functools.lru_cache(maxsize=None)
def texture(name):
    n, p = ns(name)
    b = read(f'assets/{n}/textures/{p}.png')
    if b is None:
        return None
    im = Image.open(io.BytesIO(b)).convert('RGBA')
    if im.height > im.width:          # 動く絵は最初の 1 枚
        im = im.crop((0, 0, im.width, im.width))
    if im.width != 16:
        im = im.resize((16, 16), Image.NEAREST)
    return im


@functools.lru_cache(maxsize=None)
def model(name):
    """モデル(親をたどって textures と elements を合わせる)。"""
    n, p = ns(name)
    j = read_json(f'assets/{n}/models/{p}.json')
    if j is None:
        return {'textures': {}, 'elements': None}
    tex, elems = {}, None
    if 'parent' in j and not j['parent'].startswith('builtin/'):
        par = model(j['parent'] if ':' in j['parent'] or n == 'minecraft' else n + ':' + j['parent'])
        tex.update(par['textures'])
        elems = par['elements']
    tex.update(j.get('textures', {}))
    if 'elements' in j:
        elems = j['elements']
    return {'textures': tex, 'elements': elems}


def resolve(tex, key):
    v = key
    for _ in range(8):
        if v is None:
            return None
        if v.startswith('#'):
            v = tex.get(v[1:])
        else:
            return v
    return None


def parse_state(s):
    if '[' not in s:
        return s, {}
    head, props = s[:-1].split('[', 1)
    return head, dict(kv.split('=') for kv in props.split(',') if kv)


def _match(when, props):
    if 'OR' in when:
        return any(_match(w, props) for w in when['OR'])
    if 'AND' in when:
        return all(_match(w, props) for w in when['AND'])
    for k, v in when.items():
        if str(props.get(k, '')).lower() not in str(v).lower().split('|'):
            return False
    return True


@functools.lru_cache(maxsize=None)
def models_for(state):
    """状態 → [(モデル名, x 回転, y 回転, uvlock)]。"""
    block, props = parse_state(state)
    n, p = ns(block)
    bs = read_json(f'assets/{n}/blockstates/{p}.json')
    if bs is None:
        return []
    out = []
    if 'variants' in bs:
        best = None
        for key, v in bs['variants'].items():
            kv = dict(x.split('=') for x in key.split(',') if x)
            if all(str(props.get(k, '')).lower() == str(val).lower() for k, val in kv.items()):
                best = v
                break
        if best is None:
            best = next(iter(bs['variants'].values()))
        best = best[0] if isinstance(best, list) else best
        out.append((best['model'], best.get('x', 0), best.get('y', 0)))
    else:
        for part in bs.get('multipart', []):
            if 'when' in part and not _match(part['when'], props):
                continue
            a = part['apply']
            a = a[0] if isinstance(a, list) else a
            out.append((a['model'], a.get('x', 0), a.get('y', 0)))
    return out


# ---- 形(面のリスト)

FACES = ('down', 'up', 'north', 'south', 'west', 'east')
NORMAL = {'down': (0, -1, 0), 'up': (0, 1, 0), 'north': (0, 0, -1), 'south': (0, 0, 1), 'west': (-1, 0, 0), 'east': (1, 0, 0)}


def _rot_pt(p, axis, deg, origin=(8, 8, 8)):
    x, y, z = p[0] - origin[0], p[1] - origin[1], p[2] - origin[2]
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    if axis == 'x':
        y, z = y * c - z * s, y * s + z * c
    elif axis == 'y':
        x, z = x * c + z * s, -x * s + z * c
    else:
        x, y = x * c - y * s, x * s + y * c
    return (x + origin[0], y + origin[1], z + origin[2])


def _face_quad(f, t, face):
    """面の 4 隅(絵の左上・右上・右下・左下の順)。座標は 0〜16。"""
    x0, y0, z0 = f
    x1, y1, z1 = t
    return {
        'up': [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)],
        'down': [(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)],
        'north': [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)],
        'south': [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)],
        'west': [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)],
        'east': [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)],
    }[face]


def _default_uv(f, t, face):
    x0, y0, z0 = f
    x1, y1, z1 = t
    return {
        'up': (x0, z0, x1, z1), 'down': (x0, 16 - z1, x1, 16 - z0),
        'north': (16 - x1, 16 - y1, 16 - x0, 16 - y0), 'south': (x0, 16 - y1, x1, 16 - y0),
        'west': (z0, 16 - y1, z1, 16 - y0), 'east': (16 - z1, 16 - y1, 16 - z0, 16 - y0),
    }[face]


FOLIAGE = (106, 160, 64)
GRASS = (124, 176, 82)


def _tint(block):
    b = block.split(':')[-1]
    if 'leaves' in b and 'azalea' not in b and 'cherry' not in b:
        return (72, 120, 50) if ('spruce' in b or 'birch' in b) else FOLIAGE
    if b in ('grass_block', 'short_grass', 'tall_grass', 'fern', 'large_fern', 'vine', 'lily_pad', 'sugar_cane', 'potted_fern'):
        return GRASS
    if b in ('water', 'water_cauldron'):
        return (63, 118, 228)
    return None


@functools.lru_cache(maxsize=None)
def shape(state):
    """状態 → 面のリスト [(4 隅の座標 0〜1, 法線, 絵, uv, tint)]。"""
    block, props = parse_state(state)
    if block.endswith(':air') or block == 'air':
        return ()
    out = []
    if block.split(':')[-1] == 'water':
        q = [(0, 14 / 16, 0), (1, 14 / 16, 0), (1, 14 / 16, 1), (0, 14 / 16, 1)]
        return ((tuple(q), (0, 1, 0), 'minecraft:block/water_still', (0, 0, 16, 16), (63, 118, 228), None, 0),)
    tint = _tint(block)
    for (mname, rx, ry) in models_for(state):
        m = model(mname if ':' in mname else 'minecraft:' + mname)
        if not m['elements']:
            continue
        tex = m['textures']
        for el in m['elements']:
            f, t = el['from'], el['to']
            for face, fd in el.get('faces', {}).items():
                q = _face_quad(f, t, face)
                nrm = NORMAL[face]
                if 'rotation' in el:
                    r = el['rotation']
                    o = r.get('origin', (8, 8, 8))
                    q = [_rot_pt(p, r['axis'], r['angle'], o) for p in q]
                    nrm = _rot_pt((nrm[0] + 8, nrm[1] + 8, nrm[2] + 8), r['axis'], r['angle'])
                    nrm = (nrm[0] - 8, nrm[1] - 8, nrm[2] - 8)
                # モデルの回転(x の後に y。マイクラは時計回りが正)
                if rx:
                    q = [_rot_pt(p, 'x', -rx) for p in q]
                    nrm = tuple(v - 8 for v in _rot_pt((nrm[0] + 8, nrm[1] + 8, nrm[2] + 8), 'x', -rx))
                if ry:
                    q = [_rot_pt(p, 'y', -ry) for p in q]
                    nrm = tuple(v - 8 for v in _rot_pt((nrm[0] + 8, nrm[1] + 8, nrm[2] + 8), 'y', -ry))
                tx = resolve(tex, fd.get('texture'))
                if tx is None:
                    continue
                if ':' not in tx:
                    tx = 'minecraft:' + tx
                uv = fd.get('uv') or _default_uv(f, t, face)
                cull = fd.get('cullface')
                if cull and ry:
                    i = ['north', 'east', 'south', 'west'].index(cull) if cull in ('north', 'east', 'south', 'west') else -1
                    if i >= 0:
                        cull = ['north', 'east', 'south', 'west'][(i + ry // 90) % 4]
                qq = tuple((p[0] / 16, p[1] / 16, p[2] / 16) for p in q)
                out.append((qq, tuple(nrm), tx, tuple(uv), tint if 'tintindex' in fd else None, cull, fd.get('rotation', 0)))
    return tuple(out)


@functools.lru_cache(maxsize=None)
def opaque(state):
    """隣を隠す箱か(1 マスいっぱいの不透明な形)。"""
    block = state.split('[')[0].split(':')[-1]
    if any(k in block for k in ('glass', 'leaves', 'ice', 'slime', 'honey_block', 'water', 'lava', 'spawner')):
        return False
    sh = shape(state)
    if not sh:
        return False
    mins = [min(p[i] for q in sh for p in q[0]) for i in range(3)]
    maxs = [max(p[i] for q in sh for p in q[0]) for i in range(3)]
    return all(abs(v) < 1e-6 for v in mins) and all(abs(v - 1) < 1e-6 for v in maxs) and len(sh) <= 6


@functools.lru_cache(maxsize=None)
def face_image(tx, uv, tint, rot):
    im = texture(tx)
    if im is None:
        im = Image.new('RGBA', (16, 16), (255, 0, 255, 255))
    u0, v0, u1, v1 = uv
    fx, fy = u0 > u1, v0 > v1
    a, b = sorted((u0, u1)), sorted((v0, v1))
    box = (int(math.floor(a[0])), int(math.floor(b[0])), max(int(math.ceil(a[1])), int(math.floor(a[0])) + 1), max(int(math.ceil(b[1])), int(math.floor(b[0])) + 1))
    c = im.crop(box)
    if fx:
        c = c.transpose(Image.FLIP_LEFT_RIGHT)
    if fy:
        c = c.transpose(Image.FLIP_TOP_BOTTOM)
    if rot:
        c = c.rotate(-rot, expand=True)
    if tint:
        r, g, bb, al = c.split()
        r = r.point(lambda v: v * tint[0] // 255)
        g = g.point(lambda v: v * tint[1] // 255)
        bb = bb.point(lambda v: v * tint[2] // 255)
        c = Image.merge('RGBA', (r, g, bb, al))
    return c


def _shade(im, k):
    if k >= 0.999:
        return im
    r, g, b, a = im.split()
    f = lambda v: int(v * k)
    return Image.merge('RGBA', (r.point(f), g.point(f), b.point(f), a))


# ---- 描く

def _rotate_view(vox, yaw):
    """見る向きへ回す(上から見て、yaw 回 反時計回り = カメラを時計回り)。状態の向きも回す。"""
    if yaw % 4 == 0:
        return dict(vox)
    out = {}
    k = (4 - yaw % 4) % 4      # 型を時計回りに k 回
    for (x, y, z), s in vox.items():
        rx, rz = x, z
        for _ in range(k):
            rx, rz = -rz, rx
        out[(rx, y, rz)] = voxel_lib.rotate_state(s, k)
    return out


def render(vox, out, yaw=0, scale=16, bg=(46, 48, 54), cut_y=None, size=None):
    """vox = {(x, y, z): 状態}。cut_y を与えると、それより上を描かない(階の中を見る)。"""
    vox = {k: v for k, v in vox.items() if v != voxel_lib.AIR and not v.endswith(':air') and (cut_y is None or k[1] <= cut_y)}
    vox = _rotate_view(vox, yaw)
    if not vox:
        return None
    s = scale
    cx, cy = 0.866 * s, 0.5 * s

    def proj(x, y, z):
        return ((x - z) * cx, (x + z) * cy - y * s)

    xs = [k[0] for k in vox]
    ys = [k[1] for k in vox]
    zs = [k[2] for k in vox]
    corners = [proj(a, b, c) for a in (min(xs), max(xs) + 1) for b in (min(ys), max(ys) + 1) for c in (min(zs), max(zs) + 1)]
    mx = min(p[0] for p in corners) - 8
    my = min(p[1] for p in corners) - 8
    W = int(max(p[0] for p in corners) - mx + 8)
    H = int(max(p[1] for p in corners) - my + 8)
    img = Image.new('RGBA', (W, H), bg + (255,))
    faces = []
    view = (1, 1, 1)      # カメラへの向き(南東の上)
    for (x, y, z), st in vox.items():
        for (q, nrm, tx, uv, tint, cull, rot) in shape(st):
            if nrm[0] * view[0] + nrm[1] * view[1] + nrm[2] * view[2] <= 1e-6:
                continue
            if cull:
                d = {'north': (0, 0, -1), 'south': (0, 0, 1), 'west': (-1, 0, 0), 'east': (1, 0, 0), 'up': (0, 1, 0), 'down': (0, -1, 0)}[cull]
                nb = vox.get((x + d[0], y + d[1], z + d[2]))
                if nb and opaque(nb):
                    continue
            pts = [(x + p[0], y + p[1], z + p[2]) for p in q]
            depth = sum(p[0] + p[2] + p[1] for p in pts) / 4
            faces.append((depth, pts, nrm, tx, uv, tint, rot))
    faces.sort(key=lambda f: f[0])
    for (_, pts, nrm, tx, uv, tint, rot) in faces:
        im = face_image(tx, uv, tint, rot)
        k = 1.0 if nrm[1] > 0.5 else (0.8 if abs(nrm[0]) > abs(nrm[2]) else 0.62)
        if nrm[1] < -0.5:
            k = 0.5
        im = _shade(im, k)
        P = [proj(*p) for p in pts]
        P = [(a - mx, b - my) for a, b in P]
        # 絵の (0,0) → P0、(w,0) → P1、(0,h) → P3 のアフィン
        w, h = im.size
        x0, y0 = P[0]
        ax, ay = (P[1][0] - x0) / w, (P[1][1] - y0) / w
        bx, by = (P[3][0] - x0) / h, (P[3][1] - y0) / h
        det = ax * by - ay * bx
        if abs(det) < 1e-9:
            continue
        bx0, by0 = int(math.floor(min(p[0] for p in P))), int(math.floor(min(p[1] for p in P)))
        bx1, by1 = int(math.ceil(max(p[0] for p in P))), int(math.ceil(max(p[1] for p in P)))
        if bx1 <= bx0 or by1 <= by0:
            continue
        # 出力 (X, Y) → 絵 (u, v): [u v] = M^-1 ([X Y] - P0)
        ia, ib, ic, idd = by / det, -bx / det, -ay / det, ax / det
        ox, oy = bx0 - x0, by0 - y0
        data = (ia, ib, ia * ox + ib * oy, ic, idd, ic * ox + idd * oy)
        patch = im.transform((bx1 - bx0, by1 - by0), Image.AFFINE, data, resample=Image.NEAREST)
        mask = Image.new('L', patch.size, 0)
        ImageDraw.Draw(mask).polygon([(p[0] - bx0, p[1] - by0) for p in P], fill=255)
        alpha = Image.composite(patch.split()[3], Image.new('L', patch.size, 0), mask)
        img.paste(patch, (bx0, by0), alpha)
    img = img.convert('RGB')
    if size:
        img.thumbnail(size)
    if out:
        os.makedirs(os.path.dirname(out) or '.', exist_ok=True)
        img.save(out)
    return img


def sheet(images, out, cols=2, bg=(46, 48, 54)):
    """絵を並べて 1 枚に。"""
    images = [i for i in images if i is not None]
    if not images:
        return
    cw = max(i.width for i in images)
    ch = max(i.height for i in images)
    rows = (len(images) + cols - 1) // cols
    im = Image.new('RGB', (cw * cols, ch * rows), bg)
    for k, i in enumerate(images):
        im.paste(i, ((k % cols) * cw + (cw - i.width) // 2, (k // cols) * ch + (ch - i.height) // 2))
    im.save(out)
