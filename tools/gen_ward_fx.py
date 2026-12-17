"""防壁系のスキルの専用エフェクトの絵(依頼者の指示 2026-12-08「魔装の盾と防壁系のスキルは専用のエフェクト」)。
python3 tools/gen_ward_fx.py

白で描き、色は client/fx/WardRender が掛ける。どれも 2 枚 1 組:
  *_a.png = 不透明度つきの白(半透明の膜。暗めの色を掛けて明るい景色の前でも見えるように)
  *_g.png = 足し合わせの光(透ける所は黒。被弾の波紋・張る時の光・縁の光)
- ward_hex(128。縦横につながる): 多重障壁の六角の膜。
- ward_flow(128。縦横につながる): 魔力の盾の流れる魔力の筋。
- ward_facet(64): 魔装の盾の結晶の面(三角。縁が光り、中に刻印)。uv は (0,1)(1,1)(0.5,0)。
- ward_ray(128。縦横につながる): 護りの祈りの光の幕(縦の光の筋)。
- ward_rune(256×32。横につながる): 護りの祈りの文字の輪。
- ward_mirror(128): 反射の盾の鏡(同心の輪と刻みの輪)。
- ward_maw(128): 悪食の盾の渦(中ほど暗く濃い)。
- ward_tooth(32): 悪食の盾の牙(下が先)。
- ward_shard(32): 割れた欠片。
出力: assets/mmmo/textures/fx/ward_*.png、確認は tools/preview/ward_fx.png(絵の一覧と、球に貼って明るい地・暗い地に重ねた見本)
"""
import math
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from gen_domain_fx import SS, alpha_white, blur_wrap, canvas, lit, noise  # noqa: E402

OUT = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo/textures/fx')
PREVIEW = os.path.join(HERE, 'preview')


def small(im, w, h=None):
    h = h or w
    return np.asarray(im.resize((w, h), Image.LANCZOS), np.float64) / 255


def pair(a, g):
    return alpha_white(np.clip(a, 0, 1)), lit(np.clip(g, 0, 1))


# ---------------------------------------------------------------- 膜(縦横につながる)

def hexes():
    n = 128
    im, d = canvas(n)
    hw = n * SS / 6
    hh = hw
    for row in range(-1, 8):
        for col in range(-1, 8):
            cx = col * hw + (hw / 2 if row % 2 else 0)
            cy = row * hh
            rx, ry = hw / math.sqrt(3), hh / 1.5
            pts = [(cx + math.cos(math.pi / 6 + k * math.pi / 3) * rx, cy + math.sin(math.pi / 6 + k * math.pi / 3) * ry) for k in range(6)]
            d.line(pts + [pts[0]], fill=255, width=max(1, SS))
    line = small(im, n)
    glow = blur_wrap(line, 1.6)
    cloud = noise(n, 4.0, 21)
    a = 0.16 + 0.10 * cloud + 0.62 * line + 0.30 * glow
    g = 0.04 + 1.0 * line + 0.55 * glow
    return pair(a, g)


def flow():
    n = 128
    y, x = np.mgrid[0:n, 0:n].astype(np.float64)
    warp = noise(n, 3.0, 31)
    s = 0.5 + 0.5 * np.sin(2 * math.pi * (5 * x / n + 1.2 * warp + 0.6 * np.sin(2 * math.pi * y / n)))
    streak = s ** 14
    fine = (0.5 + 0.5 * np.sin(2 * math.pi * (11 * x / n + 0.9 * noise(n, 5.0, 37)))) ** 30
    cloud = noise(n, 3.0, 41)
    a = 0.14 + 0.16 * cloud + 0.55 * streak + 0.25 * fine
    g = 0.03 + 0.95 * streak + 0.45 * fine + 0.12 * cloud ** 3
    return pair(a, blur_wrap(g, 0.6) * 0.4 + g * 0.8)


def rays():
    n = 128
    y, x = np.mgrid[0:n, 0:n].astype(np.float64)
    r = np.zeros((n, n))
    rs = np.random.RandomState(51)
    for _ in range(9):
        cx, w, k = rs.rand() * n, 1.5 + rs.rand() * 5, 0.4 + rs.rand() * 0.6
        dx = np.minimum(np.abs(x - cx), n - np.abs(x - cx))
        r = np.maximum(r, k * np.exp(-(dx / w) ** 2))
    shimmer = noise(n, 4.0, 53)
    a = 0.08 + 0.32 * r * (0.7 + 0.3 * shimmer)
    g = 0.02 + 0.9 * r * (0.6 + 0.4 * shimmer)
    return pair(a, g)


def rune():
    """横につながる文字の輪: 上下の細い線と、間に並ぶ文字(線を組んだ自作の文字)。"""
    w, h = 256, 32
    im, d = canvas(w, h)
    S = SS
    d.line((0, 3 * S, w * S, 3 * S), fill=255, width=S)
    d.line((0, (h - 4) * S, w * S, (h - 4) * S), fill=255, width=S)
    rs = np.random.RandomState(61)
    cells = 16
    cw = w * S / cells
    for i in range(cells):
        x0, y0, y1 = i * cw + cw * 0.2, 8 * S, (h - 9) * S
        x1 = x0 + cw * 0.6
        xm, ym = (x0 + x1) / 2, (y0 + y1) / 2
        kind = rs.randint(4)
        if kind == 0:
            d.ellipse((xm - cw * 0.22, ym - cw * 0.22, xm + cw * 0.22, ym + cw * 0.22), outline=255, width=S)
            d.line((xm, y0, xm, y1), fill=255, width=S)
        elif kind == 1:
            d.line((x0, y1, xm, y0, x1, y1), fill=255, width=S)
            d.line((x0 + cw * 0.12, ym + 2 * S, x1 - cw * 0.12, ym + 2 * S), fill=255, width=S)
        elif kind == 2:
            d.line((x0, y0, x1, y0), fill=255, width=S)
            d.line((xm, y0, xm, y1), fill=255, width=S)
            d.line((x0, y1, x1, y1), fill=255, width=S)
        else:
            d.polygon([(xm, y0), (x1, ym), (xm, y1), (x0, ym)], outline=255)
            d.line((xm, y0 + 2 * S, xm, y1 - 2 * S), fill=255, width=S)
        d.ellipse((i * cw - S, ym - S, i * cw + S, ym + S), fill=255)
    line = small(im, w, h)
    glow = np.asarray(Image.fromarray((np.tile(line, (1, 3)) * 255).astype(np.uint8)).filter(__import__('PIL.ImageFilter', fromlist=['x']).GaussianBlur(1.4)),
                      np.float64)[:, w:2 * w] / 255
    band = np.zeros((h, w))
    band[2:h - 2, :] = 1
    a = 0.30 * band + 0.6 * line + 0.3 * glow
    g = 1.0 * line + 0.6 * glow + 0.05 * band
    return pair(a, g)


# ---------------------------------------------------------------- 円の絵

def disc_grid(n):
    y, x = np.mgrid[0:n, 0:n].astype(np.float64)
    u, v = (x + 0.5) / n * 2 - 1, (y + 0.5) / n * 2 - 1
    r = np.sqrt(u * u + v * v)
    th = np.arctan2(v, u)
    return r, th


def mirror():
    n = 128
    r, th = disc_grid(n)
    inside = r <= 1
    rings = np.exp(-((r - 0.97) / 0.025) ** 2) + 0.55 * np.exp(-((r - 0.82) / 0.015) ** 2) + 0.4 * np.exp(-((r - 0.45) / 0.012) ** 2)
    ticks = (np.abs(np.sin(th * 24)) > 0.92) * (r > 0.84) * (r < 0.93) * 0.8
    glyph = (np.abs(np.sin(th * 6)) > 0.97) * (r > 0.5) * (r < 0.78) * 0.5
    sheen = np.clip(1 - np.abs(np.cos(th - 2.3)) * 1.4, 0, 1) * (1 - r) * 0.35
    a = inside * (0.30 + 0.12 * (1 - r) + 0.6 * rings + 0.4 * ticks + 0.25 * glyph + sheen)
    g = inside * (0.02 + 1.0 * rings + 0.8 * ticks + 0.5 * glyph + 0.3 * sheen)
    g = g + (r > 1) * np.exp(-((r - 1) / 0.04) ** 2) * 0.6
    return pair(a, g)


def maw():
    n = 128
    r, th = disc_grid(n)
    inside = r <= 1
    arm = 0.5 + 0.5 * np.sin(th * 5 + np.log(np.maximum(r, 1e-3)) * 7)
    edge = np.exp(-((arm - 0.5) / 0.08) ** 2)
    rim = np.exp(-((r - 0.96) / 0.035) ** 2)
    core = np.clip(1 - r / 0.55, 0, 1)
    a = inside * (0.45 + 0.40 * core + 0.25 * arm * (1 - core) + 0.4 * rim)
    g = inside * (0.65 * edge * (r > 0.25) * r + 1.0 * rim) * (1 - core * 0.9)
    return pair(a, g)


def tooth():
    n = 32
    im, d = canvas(n)
    S = SS
    d.polygon([(n * S * 0.18, 0), (n * S * 0.82, 0), (n * S * 0.5, n * S * 0.96)], fill=255)
    solid = small(im, n)
    im2, d2 = canvas(n)
    d2.line([(n * S * 0.18, S), (n * S * 0.5, n * S * 0.96), (n * S * 0.82, S)], fill=255, width=2 * S)
    edge = small(im2, n)
    return pair(solid * 0.95, edge + 0.25 * solid)


def shard():
    n = 32
    im, d = canvas(n)
    S = SS
    pts = [(n * S * 0.5, S), (n * S * 0.92, n * S * 0.62), (n * S * 0.55, n * S * 0.95), (n * S * 0.12, n * S * 0.7)]
    d.polygon(pts, fill=150)
    d.line(pts + [pts[0]], fill=255, width=2 * S)
    d.line((n * S * 0.5, S, n * S * 0.55, n * S * 0.95), fill=220, width=S)
    a = small(im, n)
    return pair(np.clip(a * 1.1, 0, 1), a)


def facet():
    """結晶の面: 三角 (0,1)(1,1)(0.5,0)。縁が光り、中に刻印(円と縦の線)。"""
    n = 64
    S = SS
    tri = [(0, n * S), (n * S, n * S), (n * S / 2, 0)]
    im, d = canvas(n)
    d.polygon(tri, fill=255)
    solid = small(im, n)
    im2, d2 = canvas(n)
    d2.line(tri + [tri[0]], fill=255, width=3 * S)
    cx, cy, rr = n * S / 2, n * S * 0.66, n * S * 0.14
    d2.ellipse((cx - rr, cy - rr, cx + rr, cy + rr), outline=200, width=S)
    d2.line((cx, cy - rr * 1.8, cx, cy + rr * 1.3), fill=200, width=S)
    d2.line((cx - rr * 1.1, cy + rr * 0.2, cx + rr * 1.1, cy + rr * 0.2), fill=160, width=S)
    line = small(im2, n) * solid
    yy = np.linspace(0, 1, n)[:, None] * np.ones((1, n))
    a = solid * (0.22 + 0.18 * yy) + 0.7 * line
    g = line + 0.06 * solid
    return pair(a, g)


# ---------------------------------------------------------------- 確認の絵

def tint(im, rgb):
    arr = np.asarray(im, np.float64) / 255
    out = np.zeros_like(arr)
    out[..., :3] = arr[..., :3] * np.array(rgb)[None, None, :] / 255
    out[..., 3] = arr[..., 3]
    return Image.fromarray((out * 255).astype(np.uint8), 'RGBA')


def sphere_sample(tex, size, around=4.0, up=2.0, shade=0.55, ripple=None, base=0.10, edge=0.75):
    """正面から見た球に膜を貼った見本(縁ほど濃い・暗い色の膜 + 足し合わせの光)。tex = (a, g) の RGBA。"""
    ta = np.asarray(tex[0], np.float64) / 255
    tg = np.asarray(tex[1], np.float64) / 255
    h, w = ta.shape[:2]
    yy, xx = np.mgrid[0:size, 0:size].astype(np.float64)
    nx, ny = (xx + 0.5) / size * 2 - 1, -((yy + 0.5) / size * 2 - 1)
    rr = nx * nx + ny * ny
    inside = rr < 1
    nz = np.sqrt(np.clip(1 - rr, 0, 1))
    lon = np.arctan2(nz, nx)
    lat = np.arcsin(np.clip(ny, -1, 1))
    u = ((lon / (2 * math.pi)) * around % 1 * w).astype(int) % w
    v = (((0.5 - lat / math.pi) * up) % 1 * h).astype(int) % h
    rim = (1 - nz) ** 1.5
    alpha = np.clip(base + edge * rim, 0, 1) * ta[v, u, 3] * inside
    glow = tg[v, u, 0] * inside * (0.25 + 0.6 * rim)
    if ripple is not None:
        d = np.arccos(np.clip(nx * ripple[0] + ny * ripple[1] + nz * ripple[2], -1, 1))
        glow = glow + tg[v, u, 0] * inside * 1.6 * np.exp(-((d - ripple[3]) / 0.18) ** 2)
    return alpha, glow


def composite(bg, alpha, glow, rgb, shade=0.55):
    c = np.array(rgb, np.float64) / 255
    out = bg * (1 - alpha[..., None]) + (c * shade)[None, None, :] * alpha[..., None]
    out = out + glow[..., None] * c[None, None, :]
    return np.clip(out, 0, 1)


def main():
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(PREVIEW, exist_ok=True)
    made = {'hex': hexes(), 'flow': flow(), 'ray': rays(), 'rune': rune(), 'mirror': mirror(), 'maw': maw(),
            'tooth': tooth(), 'shard': shard(), 'facet': facet()}
    for name, (a, g) in made.items():
        a.save(os.path.join(OUT, 'ward_%s_a.png' % name))
        g.save(os.path.join(OUT, 'ward_%s_g.png' % name))
    # 確認の絵: 上 = 絵の一覧(暗い地に色を掛けて、_a と _g)、下 = 球の見本(暗い地と明るい地。右は被弾の波紋つき)
    colors = {'hex': (159, 216, 255), 'flow': (90, 150, 255), 'ray': (255, 214, 110), 'rune': (255, 214, 110), 'mirror': (190, 235, 255),
              'maw': (170, 60, 190), 'tooth': (230, 70, 120), 'shard': (159, 216, 255), 'facet': (154, 92, 255)}
    sheet = Image.new('RGB', (9 * 132 + 4, 2 * 132 + 4 + 4 * 200), (18, 18, 24))
    for i, (name, (a, g)) in enumerate(made.items()):
        for k, im in enumerate((a, g)):
            t = tint(im, colors[name]).resize((128, 128) if name != 'rune' else (128, 16), Image.NEAREST)
            sheet.paste(t, (i * 132 + 4, k * 132 + 4), t)
    samples = [('hex', 'LAYERS'), ('flow', 'MANA'), ('ray', 'HOLY'), ('facet', 'MAGI')]
    for j, (name, _) in enumerate(samples):
        for k, bgc in enumerate(((0.07, 0.07, 0.10), (0.80, 0.86, 0.92))):
            for rip in (None, (0.3, 0.2, 0.93, 0.55)):
                al, gl = sphere_sample(made[name], 190, ripple=rip)
                bg = np.ones((190, 190, 3)) * np.array(bgc)[None, None, :]
                img = composite(bg, al, gl, colors[name])
                x = 4 + (k * 2 + (rip is not None)) * 196
                sheet.paste(Image.fromarray((img * 255).astype(np.uint8)), (x, 2 * 132 + 8 + j * 200))
    sheet.save(os.path.join(PREVIEW, 'ward_fx.png'))
    print('ward fx', len(made))


if __name__ == '__main__':
    main()
