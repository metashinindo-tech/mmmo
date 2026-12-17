"""アイテムの絵 第 3 版(32×32。依頼者の指示 2026-11-17: 参考画像の色・影・形・塗りを読み取って作り直す)。
決まりは docs/notes/p4-art-manual.md(参考画像の実測と、そこから決めた描き方)。要点:
  - 32×32。物は 26〜30 画素。斜め上から見た立体(上の面・左の面・右の面)。細長い物は左下 → 右上へ傾ける。
  - 縁取りは 1 画素、黒でなく素材の色相の暗い色(明度 0.1〜0.26)。別の部品が重なる所にも縁。ガラス・宝石は光の側の縁が色付き。
  - 光は左上の手前。面ごとに段の違う平らな塗り(上 5・左 3・右 2・正面 4)。丸い物は法線から段を決める。なめらかなぼかしは無し。
  - 色は素材ごとに 7 段(0 縁・1〜5・6 光の点)。暗い段ほど彩度が高く青紫へ、明るい段ほど彩度が低く黄へ。
  - ざらつく素材(石・木・布・毛・有機物)は、角ばった小さな塊で ±1 段の斑。つやのある素材は斑なしで光の点。
部品: plane(面)・box(箱)・blob(縁の丸い板〜塊)・tube(太さの変わる管: 牙・柄・輪)・sphere・cyl(円柱)・blade(刃)・prism(結晶)・gem(カット)。
  python3 tools/item_art3.py            全部書く(item_paint.py が最後に呼ぶ)
  python3 tools/item_art3.py sword      指定だけ
確認: tools/preview/item_art3.png(4 倍の一覧)。前の版(16×16)は tools/item_art.py と tools/item_keep/v2/。
"""
import colorsys
import math
import os
import sys
import zlib

import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
TEX = os.path.join(ROOT, 'src/main/resources/assets/mmmo/textures/item')
PREVIEW = os.path.join(ROOT, 'tools/preview')
N = 32
LIGHT = np.array([-0.30, -0.70, 0.65])
LIGHT = LIGHT / np.linalg.norm(LIGHT)
YY, XX = np.mgrid[0:N, 0:N]
PX, PY = XX + 0.5, YY + 0.5

# 素材: 名前 → (中間の色, ざらつき 0〜1, 種類 matte / gloss / glass)
MAT = {
    'steel': ('8f9db3', 0.0, 'gloss'), 'iron': ('747d8c', 0.25, 'gloss'), 'iron_dark': ('555b6b', 0.25, 'gloss'),
    'silver': ('b4bccb', 0.0, 'gloss'), 'gold': ('d49a2e', 0.0, 'gloss'), 'brass': ('b98a3c', 0.15, 'gloss'),
    'copper': ('b06a3c', 0.15, 'gloss'), 'rust': ('9a5a32', 0.6, 'matte'), 'bluesteel': ('6a8fb8', 0.1, 'gloss'),
    'wood': ('96673c', 0.6, 'matte'), 'darkwood': ('65432a', 0.6, 'matte'), 'bark': ('6f5234', 0.8, 'matte'),
    'leather': ('86542f', 0.5, 'matte'), 'paper': ('d8bd88', 0.45, 'matte'), 'parch': ('c9a56c', 0.5, 'matte'),
    'cloth_red': ('b03434', 0.4, 'matte'), 'cloth_blue': ('3a5cae', 0.4, 'matte'), 'cloth_purple': ('74449e', 0.4, 'matte'),
    'cloth_green': ('3f8a4a', 0.4, 'matte'), 'white': ('cfd3da', 0.3, 'matte'), 'black': ('3a3644', 0.3, 'matte'),
    'bone': ('d6c9a8', 0.3, 'matte'), 'ivory': ('e0d4b4', 0.15, 'gloss'), 'horn': ('a88e66', 0.4, 'matte'),
    'fur_tan': ('bb9058', 0.9, 'matte'), 'fur_gray': ('8e8a86', 0.9, 'matte'), 'fur_moss': ('71834a', 0.9, 'matte'),
    'mane': ('e0aa38', 0.7, 'matte'), 'mirage': ('e4b47c', 0.7, 'matte'), 'straw': ('cfae58', 0.7, 'matte'),
    'stone': ('84807a', 0.9, 'matte'), 'peat': ('5e4530', 0.9, 'matte'), 'clay': ('aa7050', 0.6, 'matte'),
    'salt': ('a9b8cc', 0.2, 'gloss'), 'quartz': ('cfc6e0', 0.2, 'gloss'), 'jet': ('3f3f52', 0.0, 'gloss'),
    'leaf': ('4f9438', 0.5, 'matte'), 'moss': ('6b8b34', 0.8, 'matte'), 'teal_weed': ('2f9a90', 0.5, 'matte'),
    'spore': ('ae9648', 0.7, 'matte'), 'toad': ('7d943a', 0.6, 'matte'), 'feather': ('d8482c', 0.5, 'matte'),
    'web': ('c9c9c2', 0.4, 'matte'), 'string': ('c9c0d6', 0.2, 'matte'), 'ferry': ('748068', 0.7, 'matte'),
    'ice': ('74c2e6', 0.0, 'glass'), 'petal_ice': ('aed6f2', 0.0, 'glass'), 'glass': ('9cc8dc', 0.0, 'glass'),
    'sand_glass': ('dcc88e', 0.0, 'glass'), 'ruby': ('cc2e3a', 0.0, 'glass'), 'emerald': ('34b058', 0.0, 'glass'),
    'sapphire': ('3470d6', 0.0, 'glass'), 'amethyst': ('8e52cc', 0.0, 'glass'), 'amber': ('dc8c26', 0.0, 'glass'),
    'wind': ('84d6c4', 0.0, 'glass'), 'topaz': ('e8c234', 0.0, 'glass'), 'teal': ('30a8a0', 0.0, 'glass'),
    'fire': ('e86424', 0.0, 'glass'), 'sun': ('f0bc38', 0.0, 'glass'), 'lantern': ('ecd07c', 0.0, 'glass'),
    'liq_green': ('58b840', 0.0, 'glass'), 'liq_red': ('c83434', 0.0, 'glass'), 'liq_yellow': ('dcc444', 0.0, 'glass'),
    'eye': ('dcc238', 0.0, 'gloss'), 'pink': ('dc7eae', 0.0, 'glass'), 'cork': ('a87a48', 0.5, 'matte'),
}
_RAMPS = {}


def _toward(h, target, amt):
    d = (target - h + 0.5) % 1 - 0.5
    return (h + math.copysign(min(abs(amt), abs(d)), d)) % 1


def ramp(mat):
    """7 段(0 縁・1〜5・6 光の点)。暗い段は彩度を上げて青紫へ、明るい段は彩度を下げて黄へ(参考画像の実測: 暗 0.58・中 0.46・明 0.34)。"""
    if mat in _RAMPS:
        return _RAMPS[mat]
    hx = MAT[mat][0]
    r, g, b = [int(hx[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    h, s, v = colorsys.rgb_to_hsv(r, g, b)
    gray = s < 0.10
    out = []
    #        0縁    1     2     3     4     5     6
    vm = [0.30, 0.46, 0.68, 0.88, 1.06, 1.26, 1.55]
    sm = [1.25, 1.32, 1.18, 1.04, 0.90, 0.68, 0.30]
    cool = [0.070, 0.050, 0.025, 0.008, 0.0, 0.0, 0.0]
    warm = [0.0, 0.0, 0.0, 0.0, 0.010, 0.026, 0.040]
    for i in range(7):
        hh = _toward(_toward(h, 0.72, cool[i]), 0.13, warm[i])
        ss = s * sm[i]
        if gray:
            hh = 0.66 if i < 3 else 0.12
            ss = [0.22, 0.18, 0.12, 0.06, 0.04, 0.05, 0.03][i]
        vv = v * vm[i]
        if i == 0:
            vv = min(max(vv, 0.10), 0.26)
            ss = min(ss, 0.55)
        if vv > 1:
            ss = max(0.0, ss - (vv - 1) * 0.9)
            vv = 1.0
        ss = min(1.0, ss)
        out.append(tuple(int(round(c * 255)) for c in colorsys.hsv_to_rgb(hh, ss, vv)))
    _RAMPS[mat] = out
    return out


def _poly_mask(pts):
    inside = np.zeros((N, N), bool)
    j = len(pts) - 1
    for i in range(len(pts)):
        xi, yi = pts[i]
        xj, yj = pts[j]
        cond = ((yi > PY) != (yj > PY)) & (PX < (xj - xi) * (PY - yi) / (yj - yi + 1e-9) + xi)
        inside ^= cond
        j = i
    return inside


def _ellipse_mask(cx, cy, rx, ry, rot=0.0):
    u, v = _local(cx, cy, rot)
    return (u / rx) ** 2 + (v / ry) ** 2 < 1.0


def _local(cx, cy, rot):
    """(cx,cy) を原点に、rot 度だけ回した座標(u = 軸の向き、v = 軸の右手)。"""
    a = math.radians(rot)
    dx, dy = PX - cx, PY - cy
    return dx * math.cos(a) + dy * math.sin(a), -dx * math.sin(a) + dy * math.cos(a)


def _rot_n(nu, nv, nz, rot):
    a = math.radians(rot)
    return np.stack([nu * math.cos(a) - nv * math.sin(a), nu * math.sin(a) + nv * math.cos(a), nz], -1)


def _catmull(pts, radii, step=0.4):
    """点の列をなめらかに繋いだ標本(位置と太さ)。"""
    if len(pts) == 1:
        return np.array(pts, float), np.array(radii, float)
    P = [pts[0]] + list(pts) + [pts[-1]]
    R = [radii[0]] + list(radii) + [radii[-1]]
    out, rr = [], []
    for i in range(1, len(P) - 2):
        p0, p1, p2, p3 = (np.array(P[k], float) for k in (i - 1, i, i + 1, i + 2))
        n = max(2, int(np.linalg.norm(p2 - p1) / step))
        for k in range(n):
            t = k / n
            if len(pts) == 2:
                q = p1 + (p2 - p1) * t
            else:
                q = 0.5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (-p0 + 3 * p1 - 3 * p2 + p3) * t ** 3)
            out.append(q)
            rr.append(R[i] + (R[i + 1] - R[i]) * t)
    out.append(np.array(P[-2], float))
    rr.append(R[-2])
    return np.array(out), np.array(rr)


class Canvas:
    def __init__(self, seed=0):
        self.mat = np.full((N, N), '', dtype=object)
        self.tone = np.zeros((N, N), int)
        self.fixed = np.zeros((N, N), bool)     # 手で打った点(掃除で消さない)
        self.noout = np.zeros((N, N), bool)     # 縁を付けない点(きらめき・泡)
        rnd = np.random.RandomState(seed)
        # 斑: 5 画素ごとの種(ずらす)に ±1 を割り当て、一番近い種の値を取る(角ばった塊)
        seeds = [(x + rnd.uniform(-2, 2), y + rnd.uniform(-2, 2), rnd.choice([-1, -1, 0, 0, 1]), rnd.uniform(0, 1))
                 for y in range(-2, N + 4, 5) for x in range(-2, N + 4, 5)]
        d = np.stack([(PX - sx) ** 2 + ((PY - sy) * 1.35) ** 2 for sx, sy, _, _ in seeds], 0)
        idx = d.argmin(0)
        self.noise = np.array([s[2] for s in seeds])[idx]
        self.noise_u = np.array([s[3] for s in seeds])[idx]

    # ---- 置く
    def add(self, mask, mat, shade, outline=True, rough=None):
        """shade: 段(整数)か、法線の配列 (N,N,3)。outline: 他の部品に重なる所へ、この部品の縁を引く。"""
        mask = mask & (XX >= 0)
        if not mask.any():
            return self
        if isinstance(shade, (int, np.integer)):
            tone = np.full((N, N), int(shade))
        else:
            d = shade @ LIGHT
            tone = np.rint(1 + (d + 0.2) / 1.2 * 4).astype(int)
        r = MAT[mat][1] if rough is None else rough
        if r > 0:
            tone = tone + np.where(self.noise_u < r, self.noise, 0)
        tone = np.clip(tone, 1, 5)
        if outline:
            ring = np.zeros((N, N), bool)
            ring[1:, :] |= mask[:-1, :]
            ring[:-1, :] |= mask[1:, :]
            ring[:, 1:] |= mask[:, :-1]
            ring[:, :-1] |= mask[:, 1:]
            ring &= ~mask & (self.mat != '')
            self.mat[ring] = mat
            self.tone[ring] = 0
            self.fixed[ring] = True
        self.mat[mask] = mat
        self.tone[mask] = tone[mask]
        self.fixed[mask] = False
        return self

    # ---- 部品
    def plane(self, pts, mat, tone, outline=False, rough=None):
        return self.add(_poly_mask(pts), mat, tone, outline, rough)

    def disc(self, cx, cy, rx, ry, mat, tone, rot=0.0, outline=False, rough=None):
        return self.add(_ellipse_mask(cx, cy, rx, ry, rot), mat, tone, outline, rough)

    def box(self, fx, fy, a, b, h, mat, tones=(5, 3, 2), outline=True, ridge=True):
        """斜めから見た箱。(fx,fy) = 手前の下の角、a = 左奥への長さ、b = 右奥への長さ、h = 高さ。面 = 上・左・右。"""
        F = np.array([fx, fy], float)
        la, rb, up = np.array([-1.0, -0.5]) * a, np.array([1.0, -0.5]) * b, np.array([0.0, -float(h)])
        L, R = F + la, F + rb
        whole = _poly_mask([F, L, L + up, L + up + rb, R + up, R])
        self.add(whole, mat, tones[1], outline)
        self.add(_poly_mask([F, R, R + up, F + up]), mat, tones[2], False)
        self.add(_poly_mask([F + up, L + up, L + up + rb, R + up]), mat, tones[0], False)
        if ridge:   # 上の面の手前の稜に明るい線
            self.line([F + up + (-0.5, -0.5), L + up + (0.5, 0)], mat, min(5, tones[0] + 1), over=True)
        return self

    def blob(self, pts, mat, bevel=3.0, depth=1.0, outline=True, rough=None, mask=None):
        """縁の丸い板(bevel が小さい)〜丸い塊(bevel が大きい)。高さを縁からの距離で作り、その法線で塗る。"""
        m = _poly_mask(pts) if mask is None else mask
        if not m.any():
            return self
        oy, ox = np.nonzero(~m)
        dist = np.full((N, N), 0.0)
        iy, ix = np.nonzero(m)
        # 画面の外も「外」
        d2 = np.minimum.reduce([ix + 0.5, iy + 0.5, N - ix - 0.5, N - iy - 0.5])
        if len(oy):
            dd = np.sqrt(((ix[:, None] - ox[None, :]) ** 2 + (iy[:, None] - oy[None, :]) ** 2).min(1)) - 0.5
            d2 = np.minimum(d2, dd)
        dist[iy, ix] = d2
        t = np.clip(dist / bevel, 0, 1)
        z = bevel * depth * np.sqrt(np.clip(1 - (1 - t) ** 2, 0, 1))
        gy, gx = np.gradient(z)
        n = np.stack([-gx, -gy, np.ones_like(z)], -1)
        n /= np.linalg.norm(n, axis=-1, keepdims=True)
        return self.add(m, mat, n, outline, rough)

    def ellipse(self, cx, cy, rx, ry, mat, bevel=3.0, depth=1.0, rot=0.0, outline=True, rough=None):
        return self.blob(None, mat, bevel, depth, outline, rough, mask=_ellipse_mask(cx, cy, rx, ry, rot))

    def tube(self, pts, r, mat, r1=None, radii=None, outline=True, rough=None, flat=0.0):
        """太さの変わる管(牙・角・柄・紐・輪)。pts を通るなめらかな線に沿う。flat > 0 で平たい(法線を手前へ寄せる)。"""
        if radii is None:
            r1 = r if r1 is None else r1
            radii = [r + (r1 - r) * k / max(1, len(pts) - 1) for k in range(len(pts))]
        S, R = _catmull(pts, radii)
        dx = PX[None] - S[:, 0, None, None]
        dy = PY[None] - S[:, 1, None, None]
        q = np.sqrt(dx * dx + dy * dy) / np.maximum(R[:, None, None], 0.35)
        k = q.argmin(0)
        qm = np.take_along_axis(q, k[None], 0)[0]
        m = qm < 1.0
        nx = np.take_along_axis(dx, k[None], 0)[0] / np.maximum(R[k], 0.35)
        ny = np.take_along_axis(dy, k[None], 0)[0] / np.maximum(R[k], 0.35)
        nz = np.sqrt(np.clip(1 - qm * qm, 0, 1)) + flat
        n = np.stack([nx, ny, nz], -1)
        n /= np.maximum(np.linalg.norm(n, axis=-1, keepdims=True), 1e-6)
        return self.add(m, mat, n, outline, rough)

    def sphere(self, cx, cy, r, mat, ry=None, outline=True, rough=None):
        ry = r if ry is None else ry
        u, v = (PX - cx) / r, (PY - cy) / ry
        q = u * u + v * v
        n = np.stack([u, v, np.sqrt(np.clip(1 - q, 0, 1))], -1)
        return self.add(q < 1.0, mat, n, outline, rough)

    def ring(self, cx, cy, rx, ry, t, mat, rot=0.0, outline=True, a0=0, a1=360):
        """斜めから見た輪(管を楕円に沿わせる)。"""
        a = math.radians(rot)
        pts = []
        for k in range(int(a0), int(a1) + 1, 12):
            th = math.radians(k)
            x, y = rx * math.cos(th), ry * math.sin(th)
            pts.append((cx + x * math.cos(a) - y * math.sin(a), cy + x * math.sin(a) + y * math.cos(a)))
        return self.tube(pts, t, mat, outline=outline)

    def cyl(self, cx, cy, rx, ry, h, mat, rot=0.0, top=5, outline=True, top_mat=None, rough=None):
        """円柱。(cx,cy) = 上の面の中心、rx・ry = 上の面の楕円、h = 軸の長さ(rot 0 で下へ)。"""
        u, v = _local(cx, cy, rot)
        body = (np.abs(u) <= rx) & (v >= 0) & (v <= h) | ((u / rx) ** 2 + ((v - h) / ry) ** 2 <= 1.0) & (v >= h)
        topm = (u / rx) ** 2 + (v / ry) ** 2 <= 1.0
        nu = np.clip(u / rx, -1, 1)
        n = _rot_n(nu, np.full_like(nu, 0.25), np.sqrt(np.clip(1 - nu * nu, 0, 1)), rot)
        n /= np.linalg.norm(n, axis=-1, keepdims=True)
        self.add(body | topm, mat, n, outline, rough)
        return self.add(topm, top_mat or mat, top, False, rough)

    def blade(self, x0, y0, x1, y1, w, mat, tip=0.3, w1=None, outline=True):
        """刃(真ん中に稜のある二つの面)。(x0,y0) 根元 → (x1,y1) 切っ先。w = 半分の幅、tip = 尖り始める所(長さの割合)。"""
        L = math.hypot(x1 - x0, y1 - y0)
        rot = math.degrees(math.atan2(y1 - y0, x1 - x0))
        u, v = _local(x0, y0, rot)
        w1 = w if w1 is None else w1
        ts = L * (1 - tip)
        half = np.where(u < ts, w + (w1 - w) * u / max(ts, 1e-6), w1 * (L - u) / max(L - ts, 1e-6))
        m = (u >= 0) & (u <= L) & (np.abs(v) <= half)
        n = _rot_n(np.zeros_like(u), np.sign(v) * 0.55, np.full_like(u, 0.83), rot)
        self.add(m, mat, n, outline, rough=0)
        ridge = m & (np.abs(v) < 0.5)
        lit = (_rot_n(np.zeros(1), -np.ones(1) * 0.55, np.ones(1) * 0.83, rot)[0] @ LIGHT) > (_rot_n(np.zeros(1), np.ones(1) * 0.55, np.ones(1) * 0.83, rot)[0] @ LIGHT)
        self.tone[ridge] = np.clip(self.tone[ridge] + 1, 1, 5)
        edge = m & (np.abs(v) > half - 1.0) & ((v < 0) == lit)
        self.tone[edge] = 5
        return self

    def prism(self, bx, by, rot, length, half, mat, outline=True, tip=None):
        """六角の柱の結晶。(bx,by) 根元の中心、rot = 伸びる向き(度。-90 で真上)。左の面が明るく、右の面が暗く、稜に光の線。"""
        u, v = _local(bx, by, rot)
        tip = half * 1.5 if tip is None else tip
        ts = length - tip
        hw = np.where(u < ts, half, half * (length - u) / tip)
        m = (u >= 0) & (u <= length) & (np.abs(v) <= hw)
        # 3 枚の面: 左の端・真ん中・右の端(v は軸の右手)
        nv = np.where(v < -half * 0.35, -0.75, np.where(v > half * 0.35, 0.75, 0.0))
        nu = np.where(u > ts, 0.35, 0.0)
        n = _rot_n(nu, nv, np.full_like(u, 0.66), rot)
        n /= np.linalg.norm(n, axis=-1, keepdims=True)
        self.add(m, mat, n, outline, rough=0)
        return self

    def gem(self, cx, cy, outer, table, mat, outline=True):
        """カットした宝石: 上の平らな面(table)と、そこから外形(outer)へ下る面を、面ごとに段を変えて塗る。"""
        outer = [np.array(p, float) for p in outer]
        table = [np.array(p, float) for p in table]
        self.add(_poly_mask(outer), mat, 3, outline, rough=0)
        no, nt = len(outer), len(table)
        for i in range(no):
            a, b = outer[i], outer[(i + 1) % no]
            ta = table[int(round(i * nt / no)) % nt]
            tb = table[int(round((i + 1) * nt / no)) % nt]
            mid = (a + b) / 2 - np.array([cx, cy])
            n = np.array([mid[0], mid[1], 0.0])
            n = n / max(np.linalg.norm(n), 1e-6) * 0.72
            n[2] = 0.69
            tone = int(np.clip(round(1 + (n @ LIGHT + 0.2) / 1.2 * 4), 1, 5))
            self.add(_poly_mask([a, b, tb, ta]), mat, tone, False, rough=0)
        self.add(_poly_mask(table), mat, 5, False, rough=0)
        return self

    # ---- 細部
    def line(self, pts, mat, tone, over=False):
        """1 画素の線。over = 今ある画素の上だけ(素材はそのまま、段だけ変える。mat が None)。"""
        pts = [(float(x), float(y)) for x, y in pts]
        for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
            n = int(max(abs(x1 - x0), abs(y1 - y0), 1) * 2)
            for k in range(n + 1):
                x, y = int(math.floor(x0 + (x1 - x0) * k / n)), int(math.floor(y0 + (y1 - y0) * k / n))
                if 0 <= x < N and 0 <= y < N:
                    if over:
                        if self.mat[y, x] != '':
                            self.tone[y, x] = tone
                            self.fixed[y, x] = True
                    else:
                        self.mat[y, x] = mat
                        self.tone[y, x] = tone
                        self.fixed[y, x] = True
        return self

    def px(self, x, y, mat, tone):
        if 0 <= x < N and 0 <= y < N:
            self.mat[y, x] = mat
            self.tone[y, x] = tone
            self.fixed[y, x] = True
        return self

    def spec(self, x, y, n=1):
        """光の点(n = 2 で 2 画素の筋)。"""
        for k in range(n):
            xx, yy = x + k, y
            if 0 <= xx < N and 0 <= yy < N and self.mat[yy, xx] != '':
                self.tone[yy, xx] = 6
                self.fixed[yy, xx] = True
        return self

    def glow(self, x, y, mat, tone=6):
        """縁の付かない点(きらめき・泡・火の粉)。"""
        if 0 <= x < N and 0 <= y < N and self.mat[y, x] == '':
            self.mat[y, x] = mat
            self.tone[y, x] = tone
            self.fixed[y, x] = True
            self.noout[y, x] = True
        return self

    def shade(self, mask, delta):
        m = mask & (self.mat != '') & (self.tone > 0)
        self.tone[m] = np.clip(self.tone[m] + delta, 1, 5)
        return self

    def hole(self, mask):
        self.mat[mask] = ''
        self.tone[mask] = 0
        self.fixed[mask] = False
        return self

    # ---- 仕上げ
    def render(self):
        filled = self.mat != ''
        tone = self.tone.copy()
        # 掃除: 周りと 1 画素だけ段の違う孤立した点は、周りに合わせる(手で打った点と縁は残す)
        for _ in range(2):
            for y in range(N):
                for x in range(N):
                    if not filled[y, x] or self.fixed[y, x] or tone[y, x] == 0:
                        continue
                    nb = [tone[yy, xx] for xx, yy in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1))
                          if 0 <= xx < N and 0 <= yy < N and filled[yy, xx] and self.mat[yy, xx] == self.mat[y, x] and tone[yy, xx] > 0]
                    if len(nb) >= 3 and tone[y, x] not in nb:
                        tone[y, x] = max(set(nb), key=nb.count)
        out = np.zeros((N, N, 4), np.uint8)
        for y in range(N):
            for x in range(N):
                if filled[y, x]:
                    out[y, x] = ramp(self.mat[y, x])[tone[y, x]] + (255,)
        # 外の縁: 透明で、塗った画素に接する所。色は接する素材の縁の色。ガラス・宝石は光の側(左・上)の縁が色付き
        for y in range(N):
            for x in range(N):
                if filled[y, x]:
                    continue
                cnt, lit = {}, False
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    xx, yy = x + dx, y + dy
                    if 0 <= xx < N and 0 <= yy < N and filled[yy, xx] and not self.noout[yy, xx]:
                        cnt[self.mat[yy, xx]] = cnt.get(self.mat[yy, xx], 0) + 1
                        if dx == 1 or dy == 1:
                            lit = True
                if cnt:
                    m = max(cnt, key=cnt.get)
                    if MAT[m][2] == 'glass' and lit:
                        r1, r0 = ramp(m)[1], ramp(m)[0]
                        out[y, x] = tuple((a * 2 + b) // 3 for a, b in zip(r1, r0)) + (255,)
                    else:
                        out[y, x] = ramp(m)[0] + (255,)
        return Image.fromarray(out, 'RGBA')


ART = {}


def art(name):
    def deco(fn):
        ART[name] = fn
        return fn
    return deco


def ellipse_m(cx, cy, rx, ry, rot=0.0):
    return _ellipse_mask(cx, cy, rx, ry, rot)


def poly_m(pts):
    return _poly_mask(pts)


def draw(name):
    c = Canvas(zlib.crc32(name.encode()) & 0xffff)
    ART[name](c)
    return c.render()


def main(names):
    import item_art3_items   # noqa: F401  絵の定義(ART へ登録する)
    os.makedirs(PREVIEW, exist_ok=True)
    todo = names or list(ART)
    done = []
    for name in todo:
        im = draw(name)
        im.save(os.path.join(TEX, name + '.png'))
        done.append((name, im))
    cols = 10
    rows = (len(done) + cols - 1) // cols
    S = 136
    sheet = Image.new('RGBA', (cols * S, rows * S), (157, 157, 157, 255))
    for i, (name, im) in enumerate(done):
        sheet.alpha_composite(im.resize((128, 128), Image.NEAREST), ((i % cols) * S + 4, (i // cols) * S + 4))
    sheet.save(os.path.join(PREVIEW, 'item_art3.png'))
    print('art3', len(done))


if __name__ == '__main__':
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import item_art3 as _self   # 絵の定義が同じ ART を見るように、モジュールとして読み直す
    _self.main(sys.argv[1:])
