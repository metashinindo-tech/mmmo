#!/usr/bin/env python3
"""建物の型(stamp)を Python で組むための道具(P4 リーフェ。依頼者の参考画像 docs/ref/leafe/ を写すため)。

座標: x = 東(+)、y = 上、z = 南(+)。型は「正面が北(z = 0 の側)」で組み、Java(world/Stamps)が向きへ回す。
書き出し: src/main/resources/mmmo_stamps/<名前>.stamp(テキスト。1 行目 = 幅 高さ 奥行き、続いて色の表、最後に y・z・x の順の連長)。
  色の番号 0 = 触らない(地形のまま)、それ以外はブロックの状態の文字列(例 minecraft:oak_stairs[facing=north,half=bottom])。
  minecraft:air は「掘る」(建物の中の空き)。
プレビュー: render() が等角の絵を描く(色はバニラの絵の平均。クライアントの jar から読む)。
"""
import glob
import json
import math
import os
import zipfile

from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
OUT = os.path.join(ROOT, 'src/main/resources/mmmo_stamps')
PREVIEW = os.path.join(ROOT, 'tools/preview')

AIR = 'minecraft:air'


def S(block, **props):
    """ブロックの状態の文字列。S('oak_stairs', facing='north', half='bottom')。"""
    b = block if ':' in block else 'minecraft:' + block
    if not props:
        return b
    return b + '[' + ','.join(f'{k}={str(v).lower()}' for k, v in sorted(props.items())) + ']'


def stairs(block, facing, half='bottom'):
    return S(block, facing=facing, half=half, shape='straight', waterlogged='false')


def slab(block, typ='bottom'):
    return S(block, type=typ, waterlogged='false')


def axis(block, ax):
    return S(block, axis=ax)


class Stamp:
    """1 つの型。v[(x, y, z)] = 状態の文字列。"""

    def __init__(self, name):
        self.name = name
        self.v = {}

    # ---- 基本
    def set(self, x, y, z, s):
        if s is None:
            self.v.pop((x, y, z), None)
        else:
            self.v[(int(x), int(y), int(z))] = s

    def get(self, x, y, z):
        return self.v.get((int(x), int(y), int(z)))

    def setif(self, x, y, z, s):
        """空いている所だけ。"""
        if (int(x), int(y), int(z)) not in self.v:
            self.set(x, y, z, s)

    def box(self, x0, y0, z0, x1, y1, z1, s, hollow=False, only_empty=False):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    if hollow and min(x0, x1) < x < max(x0, x1) and min(z0, z1) < z < max(z0, z1):
                        continue
                    (self.setif if only_empty else self.set)(x, y, z, s)

    def disc(self, cx, cz, y, r, s, hollow=False, ring=1.0):
        """円(中心はブロックの中心 + 0.5 の位置でもよい)。s は状態の文字列か (x, y, z) → 状態 の関数。"""
        ri = int(math.ceil(r)) + 1
        for dx in range(-ri, ri + 1):
            for dz in range(-ri, ri + 1):
                x, z = math.floor(cx) + dx, math.floor(cz) + dz
                d = math.hypot(x + 0.5 - cx, z + 0.5 - cz)
                if d <= r and (not hollow or d > r - ring):
                    self.set(x, y, z, s(x, y, z) if callable(s) else s)

    def cyl(self, cx, cz, y0, y1, r, s, hollow=False, ring=1.0):
        for y in range(y0, y1 + 1):
            self.disc(cx, cz, y, r, s, hollow, ring)

    def cone(self, cx, cz, y0, h, r0, s, r1=0.0, curve=1.0):
        """下の半径 r0 から上の r1 へ細る(curve > 1 で上が急に細る)。"""
        for i in range(h):
            t = i / max(1, h - 1)
            r = r0 + (r1 - r0) * (t ** curve)
            self.disc(cx, cz, y0 + i, max(r, 0.45), s)

    def dome(self, cx, cz, y0, r, s, ribs=None, rib_s=None, squash=1.0, hollow=True):
        """半球(squash < 1 で平たく)。ribs = 金の筋の本数。"""
        top = int(round(r * squash))
        for i in range(top + 1):
            rr = math.sqrt(max(0.0, r * r - (i / squash) ** 2))
            ri = int(math.ceil(rr)) + 1
            for dx in range(-ri, ri + 1):
                for dz in range(-ri, ri + 1):
                    x, z = math.floor(cx) + dx, math.floor(cz) + dz
                    d = math.hypot(x + 0.5 - cx, z + 0.5 - cz)
                    if d > rr or (hollow and d < rr - 1.3):
                        continue
                    st = s
                    if ribs and rib_s:
                        ang = math.atan2(z + 0.5 - cz, x + 0.5 - cx)
                        k = ang / (2 * math.pi) * ribs
                        if abs(k - round(k)) * (2 * math.pi * max(d, 1) / ribs) < 0.6:
                            st = rib_s
                    self.set(x, y0 + i, z, st)

    # ---- 回して置く(型の中へ別の部品を写す)
    def paste(self, other, ox, oy, oz, rot=0):
        """rot = 時計回りの 90 度の回数(上から見て)。向きのある状態も回す。"""
        for (x, y, z), s in other.v.items():
            rx, rz = x, z
            for _ in range(rot % 4):
                rx, rz = -rz, rx
            self.set(ox + rx, oy + y, oz + rz, rotate_state(s, rot))

    def bounds(self):
        xs = [k[0] for k in self.v]
        ys = [k[1] for k in self.v]
        zs = [k[2] for k in self.v]
        return min(xs), min(ys), min(zs), max(xs), max(ys), max(zs)

    # ---- 書き出し
    def export(self, origin=(0, 0, 0)):
        """origin = 型の原点(Java で置く点。地面の高さ = y 0)。"""
        x0, y0, z0, x1, y1, z1 = self.bounds()
        ox, oy, oz = origin
        W, H, D = x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1
        bad = sorted({s.split('[')[0] for s in self.v.values() if s != AIR and _read_json('assets/minecraft/blockstates/' + s.split('[')[0].replace('minecraft:', '') + '.json') is None and s.startswith('minecraft:')})
        if bad:
            raise ValueError(f'{self.name}: 無いブロック {bad}')
        pal = ['']
        idx = {}
        runs = []
        last, n = -1, 0
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                for x in range(x0, x1 + 1):
                    s = self.v.get((x, y, z))
                    if s is None:
                        i = 0
                    else:
                        if s not in idx:
                            idx[s] = len(pal)
                            pal.append(s)
                        i = idx[s]
                    if i == last:
                        n += 1
                    else:
                        if n:
                            runs.append(f'{last}x{n}' if n > 1 else str(last))
                        last, n = i, 1
        runs.append(f'{last}x{n}' if n > 1 else str(last))
        os.makedirs(OUT, exist_ok=True)
        path = os.path.join(OUT, self.name + '.stamp')
        with open(path, 'w') as f:
            f.write(f'{W} {H} {D} {x0 - ox} {y0 - oy} {z0 - oz}\n')
            f.write(str(len(pal) - 1) + '\n')
            for p in pal[1:]:
                f.write(p + '\n')
            line = []
            for r in runs:
                line.append(r)
                if len(line) >= 40:
                    f.write(' '.join(line) + '\n')
                    line = []
            if line:
                f.write(' '.join(line) + '\n')
        return path


# ---- 向きの回転
_DIRS = ['north', 'east', 'south', 'west']


def rotate_state(s, rot):
    if rot % 4 == 0 or '[' not in s:
        return s
    head, props = s[:-1].split('[', 1)
    out = []
    for kv in props.split(','):
        k, v = kv.split('=')
        if k == 'facing' and v in _DIRS:
            v = _DIRS[(_DIRS.index(v) + rot) % 4]
        elif k == 'axis' and v in ('x', 'z') and rot % 2 == 1:
            v = 'z' if v == 'x' else 'x'
        elif k in _DIRS:   # 柵・壁・板ガラスのつながり
            k = _DIRS[(_DIRS.index(k) + rot) % 4]
        out.append(f'{k}={v}')
    return head + '[' + ','.join(sorted(out)) + ']'


# ---- 色(バニラの絵の平均)

_JAR = None
_COLORS = {}


def _jar():
    global _JAR
    if _JAR is None:
        cands = glob.glob(os.path.expanduser('~/.gradle/caches/neoformruntime/artifacts/minecraft_*_client.jar'))
        _JAR = zipfile.ZipFile(cands[0]) if cands else None
    return _JAR


def _read_json(path):
    j = _jar()
    try:
        return json.loads(j.read(path))
    except KeyError:
        return None


def _avg(tex):
    j = _jar()
    try:
        with j.open(f'assets/minecraft/textures/{tex}.png') as f:
            im = Image.open(f).convert('RGBA')
    except KeyError:
        return None
    im = im.crop((0, 0, im.width, im.width))
    px = [p for p in im.getdata() if p[3] > 20]
    if not px:
        return None
    n = len(px)
    return tuple(sum(p[i] for p in px) // n for i in range(3)) + (int(255 * n / (im.width * im.height)),)


def _model_tex(model, depth=0):
    if depth > 6 or model is None:
        return {}
    tex = dict(model.get('textures', {}))
    if 'parent' in model:
        p = model['parent'].replace('minecraft:', '')
        base = _model_tex(_read_json(f'assets/minecraft/models/{p}.json'), depth + 1)
        base.update(tex)
        tex = base
    return tex


def _resolve(tex, key):
    v = tex.get(key)
    for _ in range(5):
        if v and v.startswith('#'):
            v = tex.get(v[1:])
    return v.replace('minecraft:', '') if v else None


def colors(state):
    """(上の色, 横の色, 透け 0〜255)。"""
    block = state.split('[')[0].replace('minecraft:', '')
    if block in _COLORS:
        return _COLORS[block]
    res = None
    for suf in ('_stairs', '_slab', '_wall', '_fence_gate', '_fence', '_pressure_plate', '_button', '_trapdoor'):
        if block.endswith(suf) and not block.endswith('_planks' + suf):
            base = block[: -len(suf)]
            for cand in (base, base + 's', base.replace('_brick', '_bricks'), base + '_planks', base + '_block'):
                if _read_json(f'assets/minecraft/blockstates/{cand}.json') and cand != block:
                    _COLORS[block] = colors(cand)
                    return _COLORS[block]
    bs = _read_json(f'assets/minecraft/blockstates/{block}.json')
    model = None
    if bs:
        if 'variants' in bs:
            v = next(iter(bs['variants'].values()))
            v = v[0] if isinstance(v, list) else v
            model = v['model']
        elif 'multipart' in bs:
            a = bs['multipart'][0]['apply']
            model = (a[0] if isinstance(a, list) else a)['model']
    if model:
        tex = _model_tex(_read_json('assets/minecraft/models/' + model.replace('minecraft:', '') + '.json'))
        top = next((_resolve(tex, k) for k in ('top', 'end', 'all', 'texture', 'up', 'cross', 'side', 'particle') if _resolve(tex, k)), None)
        side = next((_resolve(tex, k) for k in ('side', 'all', 'texture', 'north', 'cross', 'particle', 'top') if _resolve(tex, k)), None)
        ct = _avg(top) if top else None
        cs = _avg(side) if side else None
        if ct or cs:
            ct = ct or cs
            cs = cs or ct
            res = (ct[:3], cs[:3], min(ct[3], cs[3]))
    if block in ('water',):
        res = ((50, 90, 200), (40, 70, 180), 200)
    if res is None:
        res = ((255, 0, 255), (200, 0, 200), 255)
    # 草・葉の色(色付けの絵は灰色)
    if any(k in block for k in ('leaves', 'grass_block', 'vine', 'lily_pad', 'fern', 'short_grass', 'tall_grass')):
        g = (90, 150, 60) if 'spruce' not in block and 'birch' not in block else (70, 110, 70)
        res = (g, res[1] if block == 'grass_block' else g, res[2])
    _COLORS[block] = res
    return res


# ---- 等角の絵

def render(stamp, out, yaw=0, scale=4, bg=(40, 42, 48), size=None):
    """yaw = 見る向き(0 = 南東から、1 = 南西、2 = 北西、3 = 北東)。正面は北なので、正面を見るには yaw 2 か 3。"""
    v = stamp.v
    keys = list(v)
    # 見る向きへ回す(上から見て)
    def rot(x, z):
        for _ in range(yaw % 4):
            x, z = z, -x
        return x, z
    pts = {}
    for (x, y, z), s in v.items():
        if s == AIR:
            continue
        rx, rz = rot(x, z)
        pts[(rx, y, rz)] = s
    if not pts:
        return

    def solid(k):
        s = pts.get(k)
        if s is None:
            return False
        b = s.split('[')[0]
        return not any(t in b for t in ('glass', 'fence', 'bars', 'lantern', 'chain', 'torch', 'rod', 'flower', 'grass', 'leaves', 'slab', 'stairs', 'wall', 'button', 'trapdoor', 'door', 'carpet', 'candle', 'banner', 'sign', 'water'))

    xs = [k[0] for k in pts]
    zs = [k[2] for k in pts]
    ys = [k[1] for k in pts]
    def proj(x, y, z):
        return ((x - z) * scale * 0.866, (x + z) * scale * 0.5 - y * scale)
    corners = [proj(a, b, c) for a in (min(xs), max(xs) + 1) for b in (min(ys), max(ys) + 1) for c in (min(zs), max(zs) + 1)]
    minx = min(p[0] for p in corners) - 10
    miny = min(p[1] for p in corners) - 10
    W = int(max(p[0] for p in corners) - minx + 10)
    H = int(max(p[1] for p in corners) - miny + 10)
    img = Image.new('RGB', (W, H), bg)
    d = ImageDraw.Draw(img, 'RGBA')
    order = sorted(pts, key=lambda k: (k[0] + k[2], k[1]))
    for (x, y, z) in order:
        s = pts[(x, y, z)]
        ct, cs, a = colors(s)
        b = s.split('[')[0]
        h = 0.5 if ('slab' in b and 'type=top' not in s and 'type=double' not in s) else 1.0
        if 'carpet' in b:
            h = 0.08
        def P(px, py, pz):
            q = proj(px, py, pz)
            return (q[0] - minx, q[1] - miny)
        top = [P(x, y + h, z), P(x + 1, y + h, z), P(x + 1, y + h, z + 1), P(x, y + h, z + 1)]
        right = [P(x + 1, y + h, z), P(x + 1, y + h, z + 1), P(x + 1, y, z + 1), P(x + 1, y, z)]
        left = [P(x, y + h, z + 1), P(x + 1, y + h, z + 1), P(x + 1, y, z + 1), P(x, y, z + 1)]
        al = max(a, 90)
        if not solid((x, y + 1, z)):
            d.polygon(top, fill=ct + (al,))
        if not solid((x + 1, y, z)):
            d.polygon(right, fill=tuple(int(c * 0.78) for c in cs) + (al,))
        if not solid((x, y, z + 1)):
            d.polygon(left, fill=tuple(int(c * 0.62) for c in cs) + (al,))
    if size:
        img.thumbnail(size)
    os.makedirs(PREVIEW, exist_ok=True)
    img.save(out if os.path.isabs(out) else os.path.join(PREVIEW, out))


# ---- 丸い形(像・木のため)

def ellipsoid(st, cx, cy, cz, rx, ry, rz, s, only_empty=False):
    """楕円体(中心はブロックの中心の座標で、0.5 刻みでもよい)。s は状態の文字列か (x, y, z) → 状態 の関数。"""
    for x in range(math.floor(cx - rx) - 1, math.ceil(cx + rx) + 2):
        for y in range(math.floor(cy - ry) - 1, math.ceil(cy + ry) + 2):
            for z in range(math.floor(cz - rz) - 1, math.ceil(cz + rz) + 2):
                if ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 + ((z - cz) / rz) ** 2 <= 1.0:
                    v = s(x, y, z) if callable(s) else s
                    (st.setif if only_empty else st.set)(x, y, z, v)


def capsule(st, p0, p1, r0, s, r1=None, only_empty=False):
    """2 点を結ぶ太い線(半径は r0 から r1 へ)。"""
    r1 = r0 if r1 is None else r1
    L = math.dist(p0, p1)
    n = max(1, int(L * 3))
    for i in range(n + 1):
        t = i / n
        c = [p0[k] + (p1[k] - p0[k]) * t for k in range(3)]
        r = r0 + (r1 - r0) * t
        ellipsoid(st, c[0], c[1], c[2], max(r, 0.5), max(r, 0.5), max(r, 0.5), s, only_empty)


def tri(st, a, b, c, s, only_empty=False):
    """3 点の三角の面(厚さ 1)。"""
    n = int(max(math.dist(a, b), math.dist(a, c), math.dist(b, c)) * 3) + 1
    for i in range(n + 1):
        for j in range(n + 1 - i):
            u, v = i / n, j / n
            p = [a[k] + (b[k] - a[k]) * u + (c[k] - a[k]) * v for k in range(3)]
            x, y, z = math.floor(p[0]), math.floor(p[1]), math.floor(p[2])
            vv = s(x, y, z) if callable(s) else s
            (st.setif if only_empty else st.set)(x, y, z, vv)
