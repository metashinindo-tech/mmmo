"""領域型デザリアの結界の専用エフェクトの絵(依頼者の指示 2026-11-14: バニラの粒でなく自作。2026-11-20: 魔法陣をやめ、結界のドームに作り直し)。
python3 tools/gen_domain_fx.py

白で描き、色(願いの色)は client/fx/DomainRender が掛ける。
- domain_dome.png(128×128。縦横につながる): 結界の膜。うすい地・六角の格子・流れる帯(半透明で描き、中から見ると空と景色が願いの色に染まる)。
- domain_floor_<願い>.png(128×128。縦横につながる): 結界の中の地面を覆う「別の世界」の模様(斬 = 刃の傷のひび、不屈 = 燠火、守 = 石の目地、
  自由 = 風の筋、絆 = 花びら、探求 = 回路の線、富 = 金の鉱脈、支配 = 闇の蔓)。紋様や輪は描かない。
- domain_seam.png(64×32): 膜が地面と接する所の光の帯(下が明るく上へ消える)。
- domain_mote_<願い>.png(32×32): 結界の中を動く物(刃・炎・光の柱・羽・心・歯車・金貨・闇の靄)。
膜・地面・帯は不透明度つきの白(半透明で重ねる)、動く物は足し合わせの光(透ける所は黒)。
出力: assets/mmmo/textures/fx/domain_*.png、確認は tools/preview/domain_fx.png
"""
import math
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo/textures/fx')
PREVIEW = os.path.join(HERE, 'preview')
SS = 4  # 描く時の拡大(なめらかにする)
WISHES = ['strike', 'tenacity', 'guard', 'freedom', 'bond', 'inquiry', 'wealth', 'dominion']


def canvas(w, h=None):
    h = h or w
    im = Image.new('L', (w * SS, h * SS), 0)
    return im, ImageDraw.Draw(im)


def finish(im, w, h=None, glow=2.0):
    """縮めて、ぼかした光を足して白の RGBA にする。"""
    h = h or w
    small = im.resize((w, h), Image.LANCZOS)
    blur = small.filter(ImageFilter.GaussianBlur(glow))
    a = np.clip(np.asarray(small, np.float64) / 255 + np.asarray(blur, np.float64) / 255 * 0.8, 0, 1)
    return lit(a)


def lit(a):
    """明るさ 0〜1 → 色に不透明度を掛けた RGBA(足し合わせで描くので、透ける所は黒)。"""
    px = np.zeros(a.shape + (4,), np.uint8)
    px[..., :3] = (a * 255).astype(np.uint8)[..., None]
    px[..., 3] = (a * 255).astype(np.uint8)
    return Image.fromarray(px, 'RGBA')


def alpha_white(a):
    """不透明度 0〜1 → 白の RGBA(半透明で重ねる絵)。"""
    px = np.zeros(a.shape + (4,), np.uint8)
    px[..., :3] = 255
    px[..., 3] = (np.clip(a, 0, 1) * 255).astype(np.uint8)
    return Image.fromarray(px, 'RGBA')


def noise(n, scale, seed):
    """縦横につながるなめらかな雑音(周波数の帯を絞った乱数)。0〜1。"""
    rs = np.random.RandomState(seed)
    f = np.fft.fft2(rs.rand(n, n))
    ky, kx = np.meshgrid(np.fft.fftfreq(n) * n, np.fft.fftfreq(n) * n, indexing='ij')
    k = np.sqrt(kx * kx + ky * ky)
    g = np.real(np.fft.ifft2(f * np.exp(-(k / scale) ** 2) * (k > 0)))
    return (g - g.min()) / (g.max() - g.min() + 1e-9)


def ridge(v, width):
    """雑音の 0.5 の等高線を細い線にする(ひび・脈)。"""
    return np.clip(1 - np.abs(v - 0.5) / width, 0, 1)


def blur_wrap(a, r):
    """縦横につながるぼかし。"""
    n = a.shape[0]
    big = np.tile(a, (3, 3))
    im = Image.fromarray((np.clip(big, 0, 1) * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(r))
    return np.asarray(im, np.float64)[n:2 * n, n:2 * n] / 255


def dome():
    """結界の膜: うすい地 + 六角の格子 + 流れる帯。"""
    n = 128
    y, x = np.mgrid[0:n, 0:n].astype(np.float64)
    # 六角の格子(縦横につながる大きさ: 横 4 つ・縦 4 段 × 2)
    im, d = canvas(n)
    S = SS
    hw, hh = n * S / 4, n * S / 4
    for row in range(-1, 6):
        for col in range(-1, 6):
            # 縦横につながるよう、段の間を hh(= 横の間)に揃え、六角を縦に少しつぶす
            cx = col * hw + (hw / 2 if row % 2 else 0)
            cy = row * hh
            rx, ry = hw / math.sqrt(3), hh / 1.5
            pts = [(cx + math.cos(math.pi / 6 + k * math.pi / 3) * rx, cy + math.sin(math.pi / 6 + k * math.pi / 3) * ry) for k in range(6)]
            d.line(pts + [pts[0]], fill=255, width=max(1, S))
    hexa = np.asarray(im.resize((n, n), Image.LANCZOS), np.float64) / 255
    glow = blur_wrap(hexa, 1.5)
    flow = noise(n, 3.0, 11)
    bands = 0.5 + 0.5 * np.sin((y / n * 2 + flow * 1.5) * 2 * math.pi)
    a = 0.30 + 0.18 * bands ** 3 + 0.50 * hexa + 0.25 * glow
    return alpha_white(a)


# 地面の模様の乱数の種。前は hash(wish) で、Python は起動ごとに文字列の hash が変わるので、走らせるたびに絵が変わっていた。
# 今入っている絵を作った種を探して固定した(2026-12-09: 生成元のずれ。乱数を使うのはこの 3 つ)
FLOOR_SEEDS = {'bond': 7472, 'inquiry': 3366, 'wealth': 3782}


def floor(wish):
    """結界の中の地面の模様(願いごと)。"""
    n = 128
    rs = np.random.RandomState(FLOOR_SEEDS.get(wish, 0))
    base = 0.22 + 0.10 * noise(n, 4.0, 3)
    if wish == 'strike':      # 刃で裂いた地面のひび
        pat = ridge(noise(n, 5.0, 21), 0.035) + 0.6 * ridge(noise(n, 9.0, 22), 0.025)
    elif wish == 'tenacity':  # 燠火の点と灰
        pat = np.clip((noise(n, 14.0, 31) - 0.62) * 5, 0, 1) + 0.4 * ridge(noise(n, 4.0, 32), 0.05)
    elif wish == 'guard':     # 石畳の目地
        y, x = np.mgrid[0:n, 0:n]
        off = ((y // 32) % 2) * 16
        pat = (((x + off) % 32) < 2) | ((y % 32) < 2)
        pat = pat.astype(np.float64) * 0.9 + 0.2 * noise(n, 6.0, 41)
    elif wish == 'freedom':   # 風の筋
        y, x = np.mgrid[0:n, 0:n].astype(np.float64)
        w = noise(n, 3.0, 51)
        pat = np.clip(np.sin((x / n * 6 + w * 2.5) * 2 * math.pi) * 2 - 1.2, 0, 1)
    elif wish == 'bond':      # 散った花びら
        im, d = canvas(n)
        for _ in range(26):
            cx, cy, r, ang = rs.rand() * n * SS, rs.rand() * n * SS, (3 + rs.rand() * 3) * SS, rs.rand() * math.pi
            for ox in (-n * SS, 0, n * SS):
                for oy in (-n * SS, 0, n * SS):
                    pts = [(cx + ox + math.cos(ang + t) * r * (1.0 if k % 2 == 0 else 0.45), cy + oy + math.sin(ang + t) * r * (1.0 if k % 2 == 0 else 0.45))
                           for k, t in enumerate(np.linspace(0, 2 * math.pi, 9)[:-1])]
                    d.polygon(pts, fill=int(170 + rs.rand() * 85))
        pat = np.asarray(im.resize((n, n), Image.LANCZOS), np.float64) / 255
    elif wish == 'inquiry':   # 回路の線(縦横の線と節)
        a = np.zeros((n, n))
        for _ in range(18):
            x0, y0 = rs.randint(0, n // 8) * 8, rs.randint(0, n // 8) * 8
            L = rs.randint(2, 7) * 8
            if rs.rand() < 0.5:
                a[y0, [(x0 + i) % n for i in range(L)]] = 1
            else:
                a[[(y0 + i) % n for i in range(L)], x0] = 1
            a[y0 - 1:y0 + 2, x0 - 1:x0 + 2] = 1
        pat = np.maximum(a, blur_wrap(a, 1.2) * 0.8)
    elif wish == 'wealth':    # 金の鉱脈ときらめき
        pat = ridge(noise(n, 6.0, 71), 0.03) + np.clip((rs.rand(n, n) - 0.985) * 60, 0, 1)
    else:                     # 支配: 闇の蔓
        pat = ridge(noise(n, 4.0, 81), 0.05) * 0.9 + ridge(noise(n, 7.0, 82), 0.03) * 0.6
    pat = np.clip(pat, 0, 1)
    a = base + 0.7 * pat + 0.35 * blur_wrap(pat, 1.5)
    return alpha_white(a)


def seam():
    w, h = 64, 32
    y = np.linspace(1, 0, h)[:, None]
    x = np.arange(w)[None, :]
    a = (y ** 2.2) * (0.75 + 0.25 * np.sin(x / w * 2 * math.pi * 3))
    a[-3:, :] = 1.0
    return lit(np.clip(a, 0, 1))


def mote(wish):
    n = 32
    im, d = canvas(n)
    c, s, w = n * SS / 2, n * SS / 2 - 3 * SS, 2 * SS
    if wish == 'strike':  # 下を向く刃
        d.polygon([(c, c + s), (c - s * 0.18, c - s * 0.3), (c + s * 0.18, c - s * 0.3)], fill=255)
        d.line((c - s * 0.45, c - s * 0.35, c + s * 0.45, c - s * 0.35), fill=255, width=w)
        d.line((c, c - s * 0.35, c, c - s), fill=200, width=w)
    elif wish == 'tenacity':  # 炎
        d.polygon([(c, c - s), (c + s * 0.5, c + s * 0.2), (c + s * 0.3, c + s * 0.8), (c, c + s * 0.6), (c - s * 0.3, c + s * 0.8), (c - s * 0.5, c + s * 0.2)], fill=255)
    elif wish == 'guard':  # 光の柱(縦長)
        d.rectangle((c - s * 0.12, c - s, c + s * 0.12, c + s), fill=255)
        d.rectangle((c - s * 0.3, c - s, c + s * 0.3, c + s), fill=90)
    elif wish == 'freedom':  # 羽
        d.line((c - s * 0.6, c + s * 0.8, c + s * 0.6, c - s * 0.8), fill=255, width=w)
        for i in range(6):
            t = i / 6
            x, y = c - s * 0.5 + t * s, c + s * 0.7 - t * s * 1.4
            d.line((x, y, x - s * 0.35, y - s * 0.1), fill=230, width=max(1, SS))
            d.line((x, y, x + s * 0.1, y + s * 0.35), fill=230, width=max(1, SS))
    elif wish == 'bond':  # 心
        d.ellipse((c - s * 0.8, c - s * 0.6, c, c + s * 0.2), fill=255)
        d.ellipse((c, c - s * 0.6, c + s * 0.8, c + s * 0.2), fill=255)
        d.polygon([(c - s * 0.78, c - s * 0.05), (c + s * 0.78, c - s * 0.05), (c, c + s * 0.85)], fill=255)
    elif wish == 'inquiry':  # 歯車
        for i in range(8):
            a = i * math.pi / 4
            d.line((c, c, c + math.cos(a) * s * 0.95, c + math.sin(a) * s * 0.95), fill=255, width=w * 2)
        d.ellipse((c - s * 0.7, c - s * 0.7, c + s * 0.7, c + s * 0.7), fill=255)
        d.ellipse((c - s * 0.3, c - s * 0.3, c + s * 0.3, c + s * 0.3), fill=0)
    elif wish == 'wealth':  # 金貨
        d.ellipse((c - s * 0.8, c - s * 0.8, c + s * 0.8, c + s * 0.8), fill=255)
        d.ellipse((c - s * 0.55, c - s * 0.55, c + s * 0.55, c + s * 0.55), outline=120, width=w)
    elif wish == 'dominion':  # 闇の靄(輪郭の柔らかい塊)
        rs = np.random.RandomState(9)
        for _ in range(7):
            x, y, r = c + (rs.rand() - 0.5) * s, c + (rs.rand() - 0.5) * s, s * (0.3 + rs.rand() * 0.3)
            d.ellipse((x - r, y - r, x + r, y + r), fill=int(140 + rs.rand() * 80))
    return finish(im, n, glow=1.2)


def main():
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(PREVIEW, exist_ok=True)
    for old in ['domain_ring.png', 'domain_wall.png'] + ['domain_circle_%s.png' % w for w in WISHES]:   # 前の魔法陣の絵
        p = os.path.join(OUT, old)
        if os.path.exists(p):
            os.remove(p)
    dm = dome()
    dm.save(os.path.join(OUT, 'domain_dome.png'))
    seam().save(os.path.join(OUT, 'domain_seam.png'))
    floors = []
    for wish in WISHES:
        f = floor(wish)
        f.save(os.path.join(OUT, 'domain_floor_%s.png' % wish))
        floors.append(f)
        mote(wish).save(os.path.join(OUT, 'domain_mote_%s.png' % wish))
    # 確認の絵: 上段 = 膜(2×2 につないで継ぎ目を見る)と帯、下 2 段 = 地面の模様(2×2)と動く物。暗い地に願いの色で重ねる
    colors = {'strike': (224, 90, 58), 'tenacity': (200, 160, 80), 'guard': (232, 217, 160), 'freedom': (90, 208, 160),
              'bond': (245, 181, 214), 'inquiry': (154, 106, 224), 'wealth': (224, 192, 64), 'dominion': (122, 74, 176)}
    sheet = Image.new('RGB', (4 * 260, 3 * 260 + 270), (18, 18, 24))

    def tinted(im, rgb, size):
        t = Image.new('RGBA', im.size, rgb + (255,))
        t.putalpha(im.getchannel('A'))
        tile = Image.new('RGBA', (im.size[0] * 2, im.size[1] * 2))
        for ox in (0, 1):
            for oy in (0, 1):
                tile.paste(t, (ox * im.size[0], oy * im.size[1]))
        return tile.resize((size, size), Image.NEAREST)

    sheet.paste(tinted(dm, (150, 200, 255), 256), (2, 2), tinted(dm, (150, 200, 255), 256))
    sm = Image.open(os.path.join(OUT, 'domain_seam.png')).resize((256, 128))
    sheet.paste(sm, (262, 2), sm)
    for i, wish in enumerate(WISHES):
        t = tinted(floors[i], colors[wish], 256)
        sheet.paste(t, ((i % 4) * 260 + 2, 270 + (i // 4) * 260 + 2), t)
        m = Image.open(os.path.join(OUT, 'domain_mote_%s.png' % wish)).resize((64, 64), Image.NEAREST)
        mt = Image.new('RGBA', (64, 64), colors[wish] + (255,))
        mt.putalpha(m.getchannel('A'))
        sheet.paste(mt, (i * 66 + 2, 3 * 260 + 200), mt)
    sheet.save(os.path.join(PREVIEW, 'domain_fx.png'))
    print('domain fx', len(WISHES))


if __name__ == '__main__':
    main()
