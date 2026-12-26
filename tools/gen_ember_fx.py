"""焼けて散るドットのエフェクトの絵(textures/fx/ember)。

依頼者の指示 2026-12-26「スキルエフェクトが安っぽいな、動画のように」。動画から借りた考え方だけ(絵は写していない):
  - 斬り筋は先端が白く、通った所から 白 → 明 → 主 → 濃 → 暗 と冷める。消える時は薄くならず、ドットの塊に崩れる
  - 太い帯のほかに、ずれた細い筋が何本か先と尾へほつれる
  - 16 ドット = 1 ブロック。縁はドットの階段のまま
使い方: python tools/gen_ember_fx.py  (確認の絵は tools/preview/ember_*.png)
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/mmmo/textures/fx/ember"
PRE = ROOT / "tools/preview"
# 冷めていく 6 段(client/fx/PixelParticle の順)。Ember.RAMP と同じ
RAMP = {
    "phys": (0xFFFFFF, 0xE6F3FF, 0xAECFF2, 0x6E94CE, 0x46589C, 0x272B58),
    "fire": (0xFFFFFF, 0xFFF2A8, 0xFFC63A, 0xFF8426, 0xE0402A, 0x7A1C22),
    "ice": (0xFFFFFF, 0xDAFBFF, 0x8CE8FF, 0x46AFF6, 0x3A66D6, 0x282E80),
    "thunder": (0xFFFFFF, 0xFFFBB4, 0xFFE648, 0xFFB02A, 0xC8661E, 0x5C2C1C),
    "wind": (0xFFFFFF, 0xF1FFC4, 0xBFF55C, 0x62D24C, 0x2C9050, 0x18483C),
    "dark": (0xFFFFFF, 0xF2DCFF, 0xC795FF, 0x8F50F4, 0x5628B4, 0x2A1160),
    "holy": (0xFFFFFF, 0xFFFCDC, 0xFFEC92, 0xF8C84C, 0xCC8A2C, 0x74451E),
}
# 絵のコマの時刻(当たりからの tick)。Ember.TIMES と同じ
TIMES = [0, 0.5, 1, 1.5, 2, 2.5, 3, 3.5, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 16]


def rgb(c):
    return (c >> 16 & 255, c >> 8 & 255, c & 255)


def noise(rng, h, w, sy, sx):
    """粗い乱数を滑らかに伸ばした物(0〜1)。"""
    g = rng.random((h // sy + 3, w // sx + 3))
    y, x = np.arange(h) / sy, np.arange(w) / sx
    yi, xi = y.astype(int), x.astype(int)
    fy, fx = (y - yi)[:, None], (x - xi)[None]
    fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
    a, b = g[yi][:, xi], g[yi][:, xi + 1]
    c, d = g[yi + 1][:, xi], g[yi + 1][:, xi + 1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def trail(seed, w, h, wide, sweep, life, start, hairs, tail):
    """広げた斬り筋。横 = 尾(0)→ 頭(1)、縦 = 外(0)→ 内。値 0 = 無し、1〜6 = 冷めた段。
    wide = 帯の半分の太さ(ドット)、sweep = 振り切るまでの tick、start = 当たりの瞬間に進んでいる割合、tail = 尾の細さ。"""
    rng = np.random.default_rng(seed)
    u = np.arange(w)[None] / (w - 1)
    v = np.arange(h)[:, None] - (h - 1) / 2
    fine, streak = noise(rng, h, w, 2, 3), noise(rng, h, w, 1, 14)
    lumps = noise(rng, h, w, 3, 9)
    rag = noise(rng, 1, w, 1, 4)[0][None] - 0.5
    out = []
    shape = np.clip(u, 0, 1) ** tail * np.clip((1 - u) / 0.05, 0, 1) ** 0.6   # 頭が一番太く、先はとがる
    hair = []
    for i in range(hairs):
        o = rng.uniform(-1, 1) * (wide + 5.5)
        a = rng.uniform(-0.05, 0.7)
        hair.append((o, a, a + rng.uniform(0.2, 0.5), rng.uniform(-3.5, 3.5), rng.uniform(4, 11), rng.random()))
    for t in TIMES:
        head = start + (1 - start) * min(1, t / sweep) if sweep > 0 else 1.0
        born = np.maximum(0, (u - start) / max(1e-6, 1 - start) * sweep)
        age = t - born
        live = life * (0.55 + 0.45 * u)
        k = np.clip(age / live, 0, 1.2)
        half = wide * shape * np.clip(1.08 - k, 0, 1) ** 0.75 + rag * 1.4 * (shape > 0.15)
        # 帯は、外の縁(v < 0)を保って内から細る
        c = -(wide * shape - half) * 0.55
        d = np.abs(v - c)
        heat = 1.02 - k * 1.42 - 0.36 * (d / np.maximum(half, 0.8)) ** 1.6 + (streak - 0.5) * 0.26
        on = (d <= half) & (u <= head) & (age >= 0)
        # 崩れ: 時間とともに、筋に沿った塊が抜ける
        gone = (0.55 * streak + 0.45 * lumps) < (k - 0.42) * 1.5
        gone |= fine < (k - 0.7) * 2.2
        on &= ~gone
        lv = np.where(heat > 0.80, 1, np.where(heat > 0.64, 2, np.where(heat > 0.45, 3, np.where(heat > 0.25, 4, np.where(heat > 0.04, 5, 6)))))
        img = np.where(on, lv, 0).astype(np.uint8)
        # ほつれた細い筋
        for o, a, b, bend, hl, r in hair:
            ha = t - max(0, (b - start) / max(1e-6, 1 - start)) * sweep * 0.8 - r
            if ha < 0 or ha > hl:
                continue
            q = ha / hl
            lo, hi = a + (b - a) * q * 0.75, min(b + 0.1 * q, head)
            xs = np.arange(int(max(0, lo) * (w - 1)), int(min(1, hi) * (w - 1)))
            if len(xs) == 0:
                continue
            tt = (xs / (w - 1) - a) / (b - a)
            ys = np.round((h - 1) / 2 + o * (0.35 + 0.65 * np.abs(1 - tt * 1.2)) + bend * tt * tt).astype(int)
            ok = (ys >= 0) & (ys < h)
            if q > 0.45:
                ok &= rng.random(len(xs)) > (q - 0.45) * 1.3
            col = 1 if q < 0.18 else 2 if q < 0.36 else 3 if q < 0.58 else 4 if q < 0.8 else 5
            cur = img[ys[ok], xs[ok]]
            img[ys[ok], xs[ok]] = np.where((cur == 0) | (cur > col), col, cur)
        out.append(img)
    return out


def burst(seed, size, spikes, long):
    """当たりの星: 細い光の筋が十字と斜めに伸び、輪が開いて崩れる。"""
    rng = np.random.default_rng(seed)
    n = size
    y, x = np.mgrid[0:n, 0:n] - (n - 1) / 2
    r, a = np.hypot(x, y), np.arctan2(y, x)
    fine = noise(rng, n, n, 2, 2)
    dirs = [(i / spikes * 2 * np.pi + rng.uniform(-0.3, 0.3), 1.0 if i % 4 == 0 else rng.uniform(0.3, 0.75)) for i in range(spikes)]
    out = []
    for t in TIMES[:14]:
        img = np.zeros((n, n), np.uint8)
        k = t / 7.0
        ring = n * 0.5 * long * (1 - np.exp(-t * 0.75)) * 0.8 + 1
        th = max(0.55, 2.4 * (1 - k))
        dd = np.abs(r - ring)
        arc = np.sin(a * 2 + 0.7) * 0.5 + 0.5                              # 輪は欠けのある弧
        on = (dd <= th * (0.35 + arc)) & (fine > (k - 0.2) * 1.25) & (t >= 2) & (arc > 0.12 + k * 0.4)
        img[on] = np.clip(1 + (k * 5.2 + dd[on] / th * 0.9), 1, 6).astype(int)
        for d, l in dirs:
            c, s = np.cos(d), np.sin(d)
            al, ac = x * c + y * s, np.abs(-x * s + y * c)
            hi = n * 0.5 * l * long * min(1, 0.55 + t * 0.45)
            lo = hi * min(1, max(0, t - 0.8) / 2.9)
            wd = 2.6 * max(0, 1 - t / 4.6) * np.clip(1 - al / max(hi, 1), 0, 1) ** 0.6 + 0.2
            on = (al >= lo) & (al <= hi) & (ac <= wd) & (t < 3.6)
            lv = 1 if t < 1.5 else 2 if t < 2.6 else 3 if t < 3.6 else 4
            img[on] = np.where(img[on] == 0, lv, np.minimum(img[on], lv))
        if t < 2.2:
            on = r <= (4.6 - 1.7 * t) * n / 64
            img[on] = 1
        out.append(img)
    return out


def ground(seed, n):
    """地面を走る輪(上から見た絵): 白い縁が広がり、内へほつれて崩れる。"""
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:n, 0:n] - (n - 1) / 2
    r, a = np.hypot(x, y) / (n / 2), np.arctan2(y, x)
    ang = noise(rng, 1, 720, 1, 16)[0][((a + np.pi) / (2 * np.pi) * 719).astype(int)]
    ray = noise(rng, 1, 720, 1, 5)[0][((a + np.pi) / (2 * np.pi) * 719).astype(int)]
    fine = noise(rng, n, n, 2, 2)
    out = []
    for t in TIMES:
        k = t / 13.0
        R = 0.96 * (1 - np.exp(-(t + 0.7) * 0.5))
        inner = 0.05 + 0.30 * (1 - k) * (0.35 + 0.9 * ray)
        q = (R - r) / np.maximum(inner, 0.02)
        on = (q >= 0) & (q <= 1) & (fine * 0.6 + ang * 0.4 > (k - 0.15) * 1.05)
        heat = 1 - k * 1.1 - q * 0.62
        lv = np.where(heat > 0.78, 1, np.where(heat > 0.6, 2, np.where(heat > 0.42, 3, np.where(heat > 0.22, 4, np.where(heat > 0, 5, 6)))))
        out.append(np.where(on, lv, 0).astype(np.uint8))
    return out


GL = 9


def glyphs(seed, n):
    """自作の記号(格子の角をつなぐ線。輪に並べる)。"""
    rng = np.random.default_rng(seed)
    out = []
    while len(out) < n:
        g = np.zeros((GL, GL), np.uint8)
        pts = [(0, 0), (0, 4), (0, 8), (4, 0), (4, 4), (4, 8), (8, 0), (8, 4), (8, 8)]
        cur = pts[rng.integers(9)]
        for _ in range(rng.integers(4, 6)):
            near = [p for p in pts if p != cur and (p[0] == cur[0] or p[1] == cur[1] or abs(p[0] - cur[0]) == abs(p[1] - cur[1])) and max(abs(p[0] - cur[0]), abs(p[1] - cur[1])) <= 4]
            nx = near[rng.integers(len(near))]
            for q in range(5):
                g[round(cur[0] + (nx[0] - cur[0]) * q / 4), round(cur[1] + (nx[1] - cur[1]) * q / 4)] = 1
            cur = nx
        if 14 <= g.sum() <= 27 and all((g != o).any() for o in out):
            out.append(g)
    return out


def circle(seed, n):
    """魔法の輪(自作): 二重の輪と、内側の角ばった星。コマ = 描かれていく 5 段 + 保つ 2 段 + 崩れる 5 段。"""
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:n, 0:n] - (n - 1) / 2
    r, a = np.hypot(x, y), (np.arctan2(y, x) + np.pi) / (2 * np.pi)
    fine = noise(rng, n, n, 3, 3)
    R = n / 2 - 1.5
    base = np.zeros((n, n), np.uint8)
    base[np.abs(r - R) <= 1.0] = 2
    base[np.abs(r - R * 0.86) <= 0.6] = 3
    tick = (np.floor(a * 48) % 4 == 0) & (r > R * 0.87) & (r < R - 1)
    base[tick] = 3
    star = np.zeros((n, n), bool)
    for m, off in ((4, 0.0), (4, 0.5)):                                 # 四角を 2 つ重ねる
        p = [(np.cos((i + off) / m * 2 * np.pi) * R * 0.84, np.sin((i + off) / m * 2 * np.pi) * R * 0.84) for i in range(m)]
        for i in range(m):
            (x0, y0), (x1, y1) = p[i], p[(i + 1) % m]
            l = np.hypot(x1 - x0, y1 - y0)
            star |= np.abs((x - x0) * (y1 - y0) - (y - y0) * (x1 - x0)) / l <= 0.55
    base[star & (r < R * 0.85)] = 3
    base[np.abs(r - R * 0.42) <= 0.6] = 3
    base[(r < R * 0.40)] = 0
    out = []
    for i in range(12):
        img = base.copy()
        if i < 5:
            img[(a * 3 % 1) > (i + 1) / 5] = 0                           # 3 か所から描かれる
            img[img > 0] = np.where(np.abs((a[img > 0] * 3 % 1) - (i + 1) / 5) < 0.12, 1, img[img > 0])
        elif i == 5:
            img[img > 0] = np.maximum(1, img[img > 0] - 1)
        elif i >= 7:
            q = (i - 6) / 5.2
            img[fine < q] = 0
            img[img > 0] = np.minimum(6, img[img > 0] + (i - 6) // 2 + 1)
        out.append(img)
    return out


def puff(seed, n, frames):
    """土けむり(白黒。色は地面から): かたまり → 穴が開いて粒へ。明るさ 3 段。"""
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:n, 0:n] - (n - 1) / 2
    lobes = [(rng.uniform(-0.22, 0.22) * n, rng.uniform(-0.2, 0.2) * n, rng.uniform(0.18, 0.3) * n) for _ in range(6)]
    fine, big = noise(rng, n, n, 2, 2), noise(rng, n, n, 4, 4)
    out = []
    for i in range(frames):
        k = i / (frames - 1)
        g = 0.72 + 0.5 * (1 - (1 - k) ** 2)
        f = np.max([1 - np.hypot(x - a * g, y - b * g) / (c * g) for a, b, c in lobes], axis=0)
        on = (f > 0) & (fine * 0.55 + big * 0.45 > k * 0.92 - 0.12)
        sh = np.where(f + (fine - 0.5) * 0.3 - (y / n) * 0.7 > 0.55, 255, np.where(f - (y / n) * 0.7 > 0.12, 226, 188))
        out.append((np.where(on, sh, 0).astype(np.uint8), on))
    return out


def save_index(name, frames):
    s = np.vstack(frames)
    for e, ramp in RAMP.items():
        lut = np.zeros((7, 4), np.uint8)
        for i, c in enumerate(ramp):
            lut[i + 1] = (*rgb(c), 255)
        Image.fromarray(lut[s], "RGBA").quantize(8).save(OUT / f"{name}_{e}.png") if False else Image.fromarray(lut[s], "RGBA").save(OUT / f"{name}_{e}.png", optimize=True)
    return s


def soft(name, frames, step):
    """熱い所のにじみ(加算で重ねる白黒。小さく焼いて滑らかに伸ばす)。"""
    rows = []
    for f in frames:
        hot = np.select([f == 1, f == 2, f == 3, f == 4], [1.0, 0.62, 0.30, 0.10], 0.0)
        h, w = hot.shape
        m = hot[:h // step * step, :w // step * step].reshape(h // step, step, w // step, step).mean((1, 3))
        for _ in range(2):
            p = np.pad(m, 1)
            m = (p[1:-1, 1:-1] * 2 + p[:-2, 1:-1] + p[2:, 1:-1] + p[1:-1, :-2] + p[1:-1, 2:]) / 6
        m[0] = m[-1] = 0
        rows.append(m)
    s = np.clip(np.vstack(rows) * 255 * 1.2, 0, 255).astype(np.uint8)
    Image.fromarray(np.dstack([s, s, s, np.full_like(s, 255)]), "RGBA").save(OUT / f"{name}_soft.png", optimize=True)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    PRE.mkdir(parents=True, exist_ok=True)
    sheets = {
        "cut0": trail(11, 160, 40, 6.0, 1.6, 10.5, 0.40, 14, 0.8), "cut1": trail(12, 160, 40, 6.0, 1.6, 10.5, 0.40, 14, 0.8),
        "heavy": trail(21, 176, 56, 10.5, 1.8, 11.5, 0.40, 18, 0.9), "lap": trail(31, 320, 48, 5.6, 3.6, 10.5, 0.10, 34, 0.55),
        "line": trail(41, 160, 28, 2.4, 1.0, 7.5, 0.55, 9, 0.7),
    }
    for k, f in sheets.items():
        save_index(k, f)
        soft(k, f, 4)
    for k, f in {"hit": burst(5, 64, 10, 1.0), "ring": ground(6, 96), "circle": circle(7, 96)}.items():
        save_index(k, f)
        soft(k, f, 4)
    g = glyphs(8, 16)
    save_index("glyph", [np.hstack([np.pad(q, 1) * 2 for q in g])])
    rows = [puff(50 + i, 20, 8) for i in range(4)]
    sheet = np.vstack([np.hstack([np.dstack([c, c, c, np.where(on, 255, 0).astype(np.uint8)]) for c, on in r]) for r in rows])
    Image.fromarray(sheet.astype(np.uint8), "RGBA").save(OUT / "puff.png", optimize=True)
    # 確認の絵
    for k in ("cut0", "heavy", "lap"):
        im = Image.open(OUT / f"{k}_fire.png")
        bg = Image.new("RGBA", im.size, (38, 58, 44, 255))
        bg.alpha_composite(im)
        bg.resize((im.width * 3, im.height * 3), 0).save(PRE / f"ember_{k}.png")
    strip = Image.new("RGBA", (96 * 14, 64 + 96 * 2 + 20 * 4), (38, 58, 44, 255))
    for n, (k, h, y0) in enumerate((("hit", 64, 0), ("ring", 96, 64), ("circle", 96, 160))):
        im = Image.open(OUT / f"{k}_{'fire' if k != 'circle' else 'ice'}.png")
        for i in range(min(14, im.height // h)):
            strip.alpha_composite(im.crop((0, i * h, im.width, i * h + h)), (i * 96, y0))
    strip.alpha_composite(Image.open(OUT / "puff.png"), (0, 256))
    strip.alpha_composite(Image.open(OUT / "glyph_ice.png"), (200, 266))
    strip.resize((strip.width * 2, strip.height * 2), 0).save(PRE / "ember_parts.png")
    print("ok", sum(f.stat().st_size for f in OUT.glob("*.png")) // 1024, "KB")


if __name__ == "__main__":
    sys.exit(main())
