"""敵の技のエフェクトの絵(光の粒・煙・破片・しずく・炎・風の筋・きらめき・胞子・光条・衝撃の輪・ひび・飛沫・蜘蛛の網・薙ぎの弧・根の棘)と
particles/*.json を作る。python3 tools/gen_mob_fx.py

光る物(粒・炎・輪など)は白で描き、色は client/fx/FxParticle が掛ける。破片と根は陰影つきの灰色で描き、色を掛けて土・岩・木にする。
コマは絵の番号順に寿命へ割り当てられる(形の違いだけの物は、出す時に 1 枚を選ぶ)。
出力: assets/mmmo/textures/particle/fx_*.png、assets/mmmo/particles/fx_*.json、tools/preview/mob_fx.png
"""
import json
import math
import os

import numpy as np
from PIL import Image, ImageDraw
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo')


def grid(n, m=None):
    m = m or n
    y, x = np.mgrid[0:m, 0:n]
    dx, dy = (x - (n - 1) / 2) / ((n - 1) / 2), (y - (m - 1) / 2) / ((m - 1) / 2)
    return dx, dy, np.hypot(dx, dy), np.arctan2(dy, dx)


def vnoise(n, cells, seed, m=None):
    """なめらかな雑音(0〜1)。cells = 粗さ。"""
    m = m or n
    rs = np.random.RandomState(seed)
    small = (rs.rand(cells + 1, cells + 1) * 255).astype(np.uint8)
    return np.asarray(Image.fromarray(small, 'L').resize((n, m), Image.BICUBIC), np.float64) / 255


def white(a):
    """a: 0〜1 の明るさ → 白の RGBA(不透明度 = 明るさ)。"""
    a = np.clip(a, 0, 1)
    px = np.zeros(a.shape + (4,), np.uint8)
    px[..., :3] = 255
    px[..., 3] = (a * 255).astype(np.uint8)
    return Image.fromarray(px, 'RGBA')


def shaded(shade, alpha):
    """陰影つきの灰色(shade 0〜1)と不透明度。色を掛けて使う。"""
    px = np.zeros(shade.shape + (4,), np.uint8)
    v = (np.clip(shade, 0, 1) * 255).astype(np.uint8)
    px[..., 0] = px[..., 1] = px[..., 2] = v
    px[..., 3] = (np.clip(alpha, 0, 1) * 255).astype(np.uint8)
    return Image.fromarray(px, 'RGBA')


# ------------------------------------------------------------------ 小さい粒(32 画素)
def mote(v):
    """光の粒: 芯と柔らかい光の輪。v = 大きさの違い。"""
    dx, dy, r, th = grid(32)
    core = np.clip(1 - r / (0.30 + 0.08 * v), 0, 1) ** 1.3
    halo = np.exp(-(r / (0.5 + 0.08 * v)) ** 2) * 0.45 * np.clip((1 - r) * 4, 0, 1)
    return white(core * 1.3 + halo)


def puff(k, v=0):
    """煙・土煙: こぶのある塊が、広がりながら虫食いに薄れる。k = 0(出始め)〜1(消え際)。"""
    dx, dy, r, th = grid(32)
    rs = np.random.RandomState(40 + v)
    a = np.zeros_like(r)
    for i in range(7):
        ang, rad = rs.rand() * 2 * math.pi, 0.12 + 0.34 * rs.rand()
        bx, by = math.cos(ang) * rad * (0.6 + 0.6 * k), math.sin(ang) * rad * (0.6 + 0.6 * k)
        a = np.maximum(a, np.clip(1 - np.hypot(dx - bx, dy - by) / (0.34 + 0.14 * rs.rand() + 0.12 * k), 0, 1) ** 0.7)
    a = np.maximum(a, np.clip(1 - r / (0.42 + 0.2 * k), 0, 1) ** 0.6)
    hole = vnoise(32, 6, 77 + v)
    a = a * np.clip((hole - (k * 0.85 - 0.25)) * 3.5, 0, 1)
    light = 0.82 + 0.18 * np.clip(-dy * 0.9 - dx * 0.4 + 0.3, 0, 1)      # 上が少し明るい
    return white(a * light * (1 - 0.35 * k))


def chunk(v):
    """破片: 角ばった石くれ。左上から光が当たる。"""
    n = 32
    rs = np.random.RandomState(300 + v)
    k = 6 + v % 2
    angs = np.sort(rs.rand(k) * 2 * math.pi)
    pts = [(15.5 + math.cos(a) * (8 + 5 * rs.rand()), 15.5 + math.sin(a) * (8 + 5 * rs.rand())) for a in angs]
    mask = Image.new('L', (n, n), 0)
    ImageDraw.Draw(mask).polygon(pts, fill=255)
    al = np.asarray(mask, np.float64) / 255
    dx, dy, r, th = grid(n)
    facet = np.where(dx * math.cos(1.0 + v) + dy * math.sin(1.0 + v) > 0.05, 0.55, 0.9)   # 面の割れ目
    shade = facet * (0.75 + 0.25 * np.clip(-dx * 0.6 - dy * 0.8 + 0.4, 0, 1)) + 0.12 * (vnoise(n, 8, 310 + v) - 0.5)
    edge = np.asarray(mask.filter(__import__('PIL.ImageFilter', fromlist=['x']).MinFilter(5)), np.float64) / 255
    shade = shade * (0.62 + 0.38 * edge)                                                  # 縁は暗い
    return shaded(shade, al)


def drop():
    """しずく: 下が丸く、上へ細い尾。"""
    dx, dy, r, th = grid(32)
    head = np.clip(1 - np.hypot(dx / 0.2, (dy - 0.52) / 0.24), 0, 1) ** 0.6
    tail = np.exp(-(dx / (0.05 + 0.1 * np.clip((dy + 0.9) / 1.5, 0, 1))) ** 2) * np.clip((dy + 0.95) / 1.4, 0, 1) * (dy < 0.55)
    return white(head * 1.2 + tail * 0.8)


def flame(k):
    """炎の舌: 下が太く、上へ揺れながら細る。k が進むと持ち上がって千切れる。"""
    dx, dy, r, th = grid(32)
    y = (dy + 1) / 2                                 # 0 = 上、1 = 下
    rise = 0.25 * k
    yy = np.clip(y + rise, 0, 1.3)
    sway = 0.16 * np.sin(yy * 7.0 + k * 5.0) * (1 - yy)
    w = 0.08 + 0.42 * np.clip(yy - 0.12, 0, 1) ** 0.8 * (1 - 0.5 * k)
    body = np.clip(1 - np.abs(dx - sway) / w, 0, 1) * (yy > 0.12) * np.clip((1.02 - y) / 0.12, 0, 1)
    core = np.clip(1 - np.abs(dx - sway) / (w * 0.45), 0, 1) * np.clip((yy - 0.35) / 0.4, 0, 1)
    tear = vnoise(32, 5, 500 + int(k * 10))
    body = body * np.clip((tear - (k - 0.45) * 1.2) * 4, 0, 1)
    return white((body ** 0.8 * 0.75 + core * 0.6) * (1 - 0.3 * k))


def wind(k):
    """風の筋: 弧に沿って走る細い帯。k = 0〜1 で頭が弧を進み、尾が薄れる。"""
    dx, dy, r, th = grid(32)
    rad = 0.78
    ang = np.mod(th + math.pi / 2, 2 * math.pi)            # 上から時計回りに 0〜2π
    head = 0.6 + 2.6 * k
    span = 1.9 - 0.7 * k
    along = np.clip((head - ang) / span, 0, 1) * (ang < head)
    w = 0.02 + 0.075 * along ** 0.8
    band = np.exp(-((r - rad) / w) ** 2) * along ** 0.7
    return white(band * 1.25 * (1 - 0.5 * k ** 2))


def glint(k):
    """きらめき: 四つの光条。ふくらんで、しぼむ。"""
    dx, dy, r, th = grid(32)
    s = math.sin(math.pi * min(1.0, k * 1.1 + 0.08)) ** 0.7
    length, width = 0.25 + 0.7 * s, 0.03 + 0.07 * s
    a = np.exp(-(r / (0.16 + 0.1 * s)) ** 2) * 1.1
    for ang, gain in ((0.0, 1.0), (math.pi / 2, 1.0), (math.pi / 4, 0.35), (-math.pi / 4, 0.35)):
        c, sn = math.cos(ang), math.sin(ang)
        al, ac = dx * c + dy * sn, -dx * sn + dy * c
        a = a + gain * np.exp(-(ac / width) ** 2) * np.clip(1 - np.abs(al) / length, 0, 1) ** 1.6
    return white(a * (0.35 + 0.65 * s))


def spore(v):
    """胞子: 小さな粒のかたまり。"""
    dx, dy, r, th = grid(32)
    rs = np.random.RandomState(700 + v)
    a = np.zeros_like(r)
    for i in range(4 + v):
        bx, by, br = (rs.rand() - 0.5) * 1.3, (rs.rand() - 0.5) * 1.3, 0.10 + 0.10 * rs.rand()
        d = np.hypot(dx - bx, dy - by)
        a = np.maximum(a, np.clip(1 - d / br, 0, 1) ** 0.8 + 0.25 * np.exp(-(d / (br * 2.4)) ** 2))
    return white(a * np.clip((1 - r) * 5, 0, 1))


def streak():
    """光条: 進む向き(上)へ長い尾。"""
    dx, dy, r, th = grid(32)
    w = 0.035 + 0.05 * np.clip((0.9 - dy) / 1.8, 0, 1) ** 2
    line = np.exp(-(dx / w) ** 2) * np.clip((dy + 0.95) / 0.5, 0, 1) * np.clip((0.98 - dy) / 1.6, 0, 1) ** 0.6
    head = np.exp(-((dx / 0.09) ** 2 + ((dy + 0.72) / 0.12) ** 2))
    return white(line + head * 0.9)


# ------------------------------------------------------------------ 地面に寝かせる絵(64 画素)
def ring(k):
    """衝撃の輪: 太い波頭が外へ走り、後ろにもやを引く。縁は雑音でちぎれる。"""
    n = 64
    dx, dy, r, th = grid(n)
    rad = 0.10 + 0.84 * (1 - (1 - k) ** 1.8)
    rough = 0.05 * (vnoise(n, 9, 900) - 0.5) + 0.03 * np.sin(th * 9 + 1.0)
    d = r - rad + rough * (0.4 + k)
    crest = np.exp(-(d / (0.05 + 0.04 * (1 - k))) ** 2)
    wake = np.clip(1 + d / (0.2 + 0.25 * k), 0, 1) ** 1.5 * (d < 0) * 0.7
    tear = np.clip((vnoise(n, 12, 905) - (k - 0.55) * 1.6) * 3, 0, 1)
    return white((crest * 1.25 + wake * (1 - k)) * tear * (1 - k ** 3))


def crack(v):
    """地面のひび: 真ん中から枝分かれして走る。"""
    n = 64
    im = Image.new('L', (n, n), 0)
    d = ImageDraw.Draw(im)
    rs = np.random.RandomState(1100 + v)

    def walk(x, y, ang, length, w):
        for _ in range(int(length)):
            ang += (rs.rand() - 0.5) * 0.9
            nx, ny = x + math.cos(ang) * 3.0, y + math.sin(ang) * 3.0
            d.line((x, y, nx, ny), fill=255, width=w)
            x, y = nx, ny
            if rs.rand() < 0.16 and length > 4: walk(x, y, ang + (0.6 if rs.rand() < 0.5 else -0.6), length * 0.5, 1)
            if math.hypot(x - 31.5, y - 31.5) > 30: break

    k = 6 + v
    for i in range(k): walk(31.5, 31.5, 2 * math.pi * i / k + rs.rand() * 0.5, 7 + rs.rand() * 4, 2 if i % 2 == 0 else 1)
    a = np.asarray(im, np.float64) / 255
    dx, dy, r, th = grid(n)
    pit = np.clip(1 - r / 0.16, 0, 1) ** 0.7
    return white(np.maximum(a, pit) * np.clip(1.15 - r, 0, 1) ** 0.5)


def splat(k):
    """飛沫: 星形に広がる液だまり。後のコマは穴が開いて乾く。"""
    n = 64
    dx, dy, r, th = grid(n)
    lobes = 0.14 * np.sin(th * 5 + 0.6) + 0.09 * np.sin(th * 9 + 2.1) + 0.06 * np.sin(th * 14 + 4.0)
    edge = (0.30 + 0.50 * min(1.0, k * 2.2) ** 0.6) * (1 + lobes)
    body = np.clip((edge - r) / 0.07, 0, 1)
    rim = np.exp(-((r - edge + 0.05) / 0.035) ** 2) * 0.45
    spots = 0
    rs = np.random.RandomState(1300)
    for i in range(9):
        ang, rad = rs.rand() * 2 * math.pi, 0.62 + 0.3 * rs.rand()
        spots = spots + np.clip(1 - np.hypot(dx - math.cos(ang) * rad, dy - math.sin(ang) * rad) / (0.035 + 0.03 * rs.rand()), 0, 1) ** 0.6
    dry = np.clip((vnoise(n, 10, 1310) - (k - 0.5) * 1.5) * 3, 0, 1)
    return white((body * 0.78 + rim + spots * min(1.0, k * 3)) * dry)


def web(k):
    """蜘蛛の網: 放射の糸と、たるんだ横糸。k で外へ張る。"""
    n = 64
    im = Image.new('L', (n, n), 0)
    d = ImageDraw.Draw(im)
    rs = np.random.RandomState(1500)
    spokes = 10
    angs = [2 * math.pi * i / spokes + (rs.rand() - 0.5) * 0.25 for i in range(spokes)]
    reach = 30.5 * (0.35 + 0.65 * min(1.0, k * 1.6) ** 0.5)
    for a in angs: d.line((31.5, 31.5, 31.5 + math.cos(a) * reach, 31.5 + math.sin(a) * reach), fill=255, width=1)
    for ringi in range(1, 6):
        rr = reach * ringi / 5.5
        for i in range(spokes):
            a0, a1 = angs[i], angs[(i + 1) % spokes] + (2 * math.pi if i == spokes - 1 else 0)
            p0 = (31.5 + math.cos(a0) * rr, 31.5 + math.sin(a0) * rr)
            p1 = (31.5 + math.cos(a1) * rr, 31.5 + math.sin(a1) * rr)
            am = (a0 + a1) / 2
            pm = (31.5 + math.cos(am) * rr * 0.86, 31.5 + math.sin(am) * rr * 0.86)      # 内へたるむ
            d.line((p0, pm, p1), fill=200, width=1)
    a = np.asarray(im, np.float64) / 255
    dx, dy, r, th = grid(n)
    a = np.maximum(a, np.clip(1 - r / 0.1, 0, 1))
    return white(a * (1 - 0.6 * max(0.0, k - 0.6) / 0.4))


def arc(k):
    """薙ぎの弧: 前(上)へ張り出した三日月。k で外へ走りながら細る。"""
    n = 64
    dx, dy, r, th = grid(n)
    ang = np.arctan2(dx, -dy)                              # 前(上)= 0、左右へ ±
    rad = 0.50 + 0.40 * (1 - (1 - k) ** 2)
    half = 1.25
    taper = np.clip(1 - (np.abs(ang) / half) ** 2.2, 0, 1)
    w = (0.10 * (1 - 0.7 * k) + 0.015) * (0.3 + 0.7 * taper)
    d = r - rad
    blade = np.exp(-(d / w) ** 2) * taper ** 0.6
    wake = np.clip(1 + d / 0.22, 0, 1) ** 2.5 * (d < 0) * taper * 0.55 * (1 - k)
    return white((blade * 1.3 + wake) * (1 - k ** 2.5))


# ------------------------------------------------------------------ 根の棘(32×64。下が根元)
def spike(v):
    """地面から突き出る根: うねりながら先へ細る幹と、横へ出る細根。左から光。"""
    n, m = 32, 64
    rs = np.random.RandomState(1700 + v)
    y, x = np.mgrid[0:m, 0:n]
    t = 1 - y / (m - 1.0)                                  # 0 = 根元、1 = 先
    bend = (3.5 + 2.5 * rs.rand()) * np.sin(t * (3.4 + 2 * rs.rand()) + rs.rand() * 6) * (0.2 + 0.8 * t) + (rs.rand() - 0.5) * 7 * t
    cx = 15.5 + bend
    w = 0.7 + 9.0 * (1 - t) ** 0.8
    d = (x - cx) / w
    al = (np.abs(d) < 1) * 1.0
    shade = 0.50 + 0.38 * np.clip(-d, -1, 1) + 0.10 * np.sin(x * 2.1 + y * 0.9 + bend) + 0.08 * (vnoise(n, 10, 1710 + v, m) - 0.5)
    shade = np.where(np.sin(y * 0.55 + d * 2.0 + v) > 0.93, shade * 0.6, shade)       # 節
    im = shaded(shade, al)
    dr = ImageDraw.Draw(im)
    for i in range(4 + v % 2):                             # 細根
        yy = int(m * (0.25 + 0.6 * rs.rand()))
        tt = 1 - yy / (m - 1.0)
        bx = 15.5 + (3.0) * math.sin(tt * 2.4) * (0.3 + 0.7 * tt)
        side = 1 if rs.rand() < 0.5 else -1
        ln = 4 + 5 * rs.rand()
        g = int(255 * (0.42 if side > 0 else 0.7))
        dr.line((bx, yy, bx + side * ln, yy - ln * (0.5 + 0.6 * rs.rand())), fill=(g, g, g, 255), width=1)
    return im


# ------------------------------------------------------------------ 氷(2026-11-25。レイドのボスの技。色は絵に焼き込む: 影は藍、体は水色、縁は白、反射に薄紫)
# 下調べ(作る前に読んだ物の要点):
#   - 桜井政博「ゲーム作るには」エフェクトの回: 加算のもやに頼らず、はっきり描いた形を主体にして暗い色も混ぜる(白い雪の床でも読める)。
#     爆発は 閃光 → 本体 → 煙 → 収束。早く消す所と、役目を全うする長さを取る所を分ける。画面の揺れと閃光は明暗を交互に。
#   - League of Legends VFX Style Guide / 80.lv「Shape, Color and Motion」: 予兆 → 頂点(要素・コントラスト・彩度が最大)→ 消散(低コントラストで素早く)。
#     時間は一定の速さにしない。技の重さと見た目の大きさを揃える。主・副・背景の 3 段で目の行き先を決める。
#   - 氷の表現(80.lv の Ice Spikes、Frost Bloom の作例): 氷を「青い魔法」と分けるのは結晶の構造。長さと角度の揃わない尖った破片、明るい芯、
#     羽毛のような霜が種から伸びて先が光る、咲いてから静止する(動 → 静の間)。窓の霜の模様。
#   - 実物: 氷は薄い先ほど明るく、根元と厚い所が暗い。雪の結晶は六方。細氷(ダイヤモンドダスト)は遅く降り、長く残る。
ICE_DEEP, ICE_SHADE, ICE_BODY, ICE_LIGHT, ICE_WHITE, ICE_LILAC = (22, 32, 88), (44, 92, 168), (104, 190, 232), (190, 238, 255), (255, 255, 255), (200, 184, 255)


def _prism(d, rs, bx, by, ang, length, width, lit=1.0):
    """氷の六角柱を横から見た形: 3 つの面(影・体・光)が肩で折れて先へ集まる。ang = 真上から右へ傾く角。"""
    ax, ay = math.sin(ang), -math.cos(ang)             # 軸(上が負の y)
    cx, cy = math.cos(ang), math.sin(ang)              # 幅の向き
    sh = length * (0.62 + 0.14 * rs.rand())            # 肩の高さ
    tipx, tipy = bx + ax * length + cx * width * (rs.rand() - 0.5) * 0.5, by + ay * length + cy * width * (rs.rand() - 0.5) * 0.5
    cuts = [-0.5, -0.5 + 0.26 + 0.1 * rs.rand(), 0.5 - 0.26 - 0.1 * rs.rand(), 0.5]
    cols = [ICE_SHADE, ICE_BODY, ICE_LIGHT]
    if rs.rand() < 0.35: cols[1] = ICE_LILAC if lit > 0.8 else ICE_BODY
    for i in range(3):
        b0 = (bx + cx * width * cuts[i], by + cy * width * cuts[i])
        b1 = (bx + cx * width * cuts[i + 1], by + cy * width * cuts[i + 1])
        s0 = (b0[0] + ax * sh, b0[1] + ay * sh)
        s1 = (b1[0] + ax * sh, b1[1] + ay * sh)
        d.polygon([b0, s0, (tipx, tipy), s1, b1], fill=cols[i] + (255,))
    # 根元は暗く(厚い氷)、影の側に藍の縁、光の側の稜線に白
    l0 = (bx + cx * width * -0.5, by + cy * width * -0.5)
    d.line([l0, (l0[0] + ax * sh, l0[1] + ay * sh), (tipx, tipy)], fill=ICE_DEEP + (255,), width=1)
    r1 = (bx + cx * width * cuts[2], by + cy * width * cuts[2])
    d.line([(r1[0] + ax * sh * 0.15, r1[1] + ay * sh * 0.15), (r1[0] + ax * sh, r1[1] + ay * sh), (tipx, tipy)], fill=ICE_WHITE + (255,), width=1)
    if length > 18:                                    # 中のひび(薄い線)
        f = 0.25 + 0.3 * rs.rand()
        m0 = (bx + ax * length * f + cx * width * -0.2, by + ay * length * f + cy * width * -0.2)
        d.line([m0, (m0[0] + ax * 5 + cx * 3, m0[1] + ay * 5 + cy * 3)], fill=ICE_LIGHT + (255,), width=1)


def ice_crystal(v):
    """氷の結晶の房(32×64。下が根元): 傾いた主柱と、長さの揃わない脇の柱、根元の雪。"""
    n, m = 32, 64
    rs = np.random.RandomState(2100 + v)
    im = Image.new('RGBA', (n, m), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    lean = (rs.rand() - 0.5) * 0.24
    side = 1 if v % 2 == 0 else -1
    _prism(d, rs, 15.5 - side * 7, 63, -side * (0.42 + 0.2 * rs.rand()), 20 + 8 * rs.rand(), 6.5, 0.6)       # 奥の脇の柱
    _prism(d, rs, 15.5 + side * 6.5, 63, side * (0.3 + 0.18 * rs.rand()), 30 + 9 * rs.rand(), 7.5, 0.7)
    _prism(d, rs, 15.5 - side * 1.0, 63, lean, 58 + 4 * rs.rand(), 11.5 + 2 * rs.rand())                       # 主柱
    _prism(d, rs, 15.5 + side * 9.5, 63, side * (0.62 + 0.2 * rs.rand()), 11 + 5 * rs.rand(), 5, 0.9)        # 手前の小さい柱
    px = np.asarray(im).copy()
    # 根元を暗く沈める(厚い氷)。一番下に雪のこぶ
    yy = np.arange(m)[:, None]
    k = np.clip((yy - 44) / 20.0, 0, 1)[..., None] * 0.45
    px[..., :3] = (px[..., :3] * (1 - k) + np.array(ICE_DEEP) * k).astype(np.uint8)
    im = Image.fromarray(px, 'RGBA')
    d = ImageDraw.Draw(im)
    for i in range(6):
        x0 = 2 + rs.rand() * 26
        d.ellipse((x0 - 4, 59 + rs.rand() * 2, x0 + 4, 66), fill=(ICE_WHITE if i % 3 else ICE_LIGHT) + (255,))
    return im


def ice_shard(v):
    """氷の破片(32 画素): 細長い尖った欠片。2 つの面と白い稜線。形は揃えない。"""
    rs = np.random.RandomState(2200 + v)
    im = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    L, W = 12.5 + 2.5 * rs.rand(), 2.8 + 3.4 * rs.rand() * (1 if v % 2 else 0.5)
    k = 0.15 + 0.5 * rs.rand()                          # 一番太い所の位置(先からの割合)
    top, bot = (15.5 + (rs.rand() - 0.5) * 2, 15.5 - L), (15.5 + (rs.rand() - 0.5) * 3, 15.5 + L * (0.7 + 0.3 * rs.rand()))
    my = top[1] + (bot[1] - top[1]) * k
    lft, rgt, mid = (15.5 - W, my + rs.rand() * 3), (15.5 + W * (0.6 + 0.4 * rs.rand()), my - rs.rand() * 3), (15.5 + (rs.rand() - 0.5) * W * 0.6, my)
    d.polygon([top, lft, bot, mid], fill=(ICE_SHADE if v % 3 else ICE_BODY) + (255,))
    d.polygon([top, mid, bot, rgt], fill=(ICE_LIGHT if v % 4 else ICE_LILAC) + (255,))
    d.line([top, lft, bot], fill=ICE_DEEP + (255,), width=1)
    d.line([top, mid, bot], fill=ICE_WHITE + (255,), width=1)
    return im


def frost(k, v=0):
    """地面を這う霜(64 画素): 種から羽毛のような枝が伸び、伸びる先が光る。k = 0〜1 で外へ育ち、終わりは少し薄れる。"""
    n = 64
    rs = np.random.RandomState(2300 + v)
    im = Image.new('L', (n, n), 0)
    d = ImageDraw.Draw(im)

    def feather(x, y, ang, length, depth):
        steps = max(2, int(length / 2.2))
        for i in range(steps):
            ang += (rs.rand() - 0.5) * 0.12
            nx, ny = x + math.cos(ang) * 2.2, y + math.sin(ang) * 2.2
            d.line((x, y, nx, ny), fill=255 if depth == 0 else 200 if depth == 1 else 150, width=2 if depth == 0 and i < steps * 0.4 else 1)
            x, y = nx, ny
            if depth < 2 and i > 0:
                for sgn in (1, -1):
                    if rs.rand() < (0.62 if depth == 0 else 0.3):
                        feather(x, y, ang + sgn * (0.95 + 0.15 * rs.rand()), length * (0.36 - 0.28 * i / steps) * (0.6 + 0.6 * rs.rand()), depth + 1)

    arms = 5 + v % 3
    for i in range(arms): feather(31.5, 31.5, 2 * math.pi * (i + 0.35 * (rs.rand() - 0.5)) / arms + v, 21 + 9 * rs.rand(), 0)
    a = np.asarray(im, np.float64) / 255
    dx, dy, r, th = grid(n)
    grow = min(1.0, k * 1.5)
    front = 0.08 + 0.95 * (1 - (1 - grow) ** 2.2)
    shown = np.clip((front - r) / 0.06, 0, 1)
    tip = np.exp(-((r - front + 0.05) / 0.07) ** 2) * (1 - grow) * 1.6
    fade = 1 - 0.55 * max(0.0, k - 0.7) / 0.3
    return white(a * shown * (0.8 + tip) * fade)


def flake(k):
    """雪華(64 画素): 六方の雪の結晶が、芯から枝を描いていく。凍てつく星の落とす印。"""
    n = 64
    im = Image.new('L', (n, n), 0)
    d = ImageDraw.Draw(im)
    c = 31.5
    grow = min(1.0, k * 1.35)
    arm = 29.0 * (0.12 + 0.88 * (1 - (1 - grow) ** 2))
    for i in range(6):
        a = math.pi / 6 + i * math.pi / 3
        ex, ey = c + math.cos(a) * arm, c + math.sin(a) * arm
        d.line((c, c, ex, ey), fill=255, width=2)
        for f, ln in ((0.36, 0.30), (0.58, 0.24), (0.78, 0.15)):
            if arm < 29.0 * f * 1.02: continue
            bx, by = c + math.cos(a) * 29.0 * f, c + math.sin(a) * 29.0 * f
            g = min(1.0, (arm / 29.0 - f) / 0.2) * 29.0 * ln
            for sgn in (1, -1):
                d.line((bx, by, bx + math.cos(a + sgn * math.pi / 3) * g, by + math.sin(a + sgn * math.pi / 3) * g), fill=230, width=1)
        if grow >= 0.98: d.polygon([(ex + math.cos(a + q) * 2.2, ey + math.sin(a + q) * 2.2) for q in (0, math.pi / 2, math.pi, -math.pi / 2)], fill=255)
    hexr = 6.5 * min(1.0, grow * 2.5)
    d.polygon([(c + math.cos(i * math.pi / 3) * hexr, c + math.sin(i * math.pi / 3) * hexr) for i in range(6)], outline=255)
    d.polygon([(c + math.cos(math.pi / 6 + i * math.pi / 3) * hexr * 0.5, c + math.sin(math.pi / 6 + i * math.pi / 3) * hexr * 0.5) for i in range(6)], fill=255)
    a_ = np.asarray(im, np.float64) / 255
    return white(a_ * (1 - 0.5 * max(0.0, k - 0.8) / 0.2))


def beam():
    """光柱(32×64): 芯と、両脇へ柔らかく落ちる光。上と下は薄れる。"""
    n, m = 32, 64
    y, x = np.mgrid[0:m, 0:n]
    dx = (x - 15.5) / 15.5
    t = y / (m - 1.0)
    core = np.exp(-(dx / 0.16) ** 2)
    glow = np.exp(-(dx / 0.55) ** 2) * 0.45
    streak = 0.25 * (vnoise(n, 10, 2500, m)[:, :] > 0.62) * np.exp(-(dx / 0.4) ** 2)
    ends = np.clip(t * 6, 0, 1) * np.clip((1 - t) * 14, 0, 1)
    return white((core + glow + streak) * ends)


def wave(k):
    """冷気の波(128 画素。地面): 霜の牙(長さの揃わない鋸の歯)を立てた鋭い波頭が外へ走り、内に薄い尾を引く。大きく広げても粗くならない細かさ。"""
    n = 128
    dx, dy, r, th = grid(n)
    rs = np.random.RandomState(2650)
    teeth = rs.rand(120) ** 2
    tooth = teeth[(np.floor((th + math.pi) / (2 * math.pi) * 120).astype(int)) % 120]
    rad = 0.08 + 0.80 * (1 - (1 - k) ** 2.0)
    d = r - rad
    crest = ((d < tooth * 0.07 * (0.4 + k)) & (d > -0.022)).astype(np.float64)
    tail = np.clip(1 + d / (0.10 + 0.10 * k), 0, 1) ** 2.2 * (d <= -0.022) * 0.5
    gap = np.clip((vnoise(n, 14, 2660) - (k - 0.6) * 1.7) * 4, 0, 1)
    return white((crest + tail * (1 - k * 0.6)) * gap * (1 - k ** 4))


def halo(k):
    """細い輪(128 画素。画面を向く): 鋭い縁が外へ走り、内に薄い尾。k で広がりながら切れる。"""
    n = 128
    dx, dy, r, th = grid(n)
    rad = 0.16 + 0.78 * (1 - (1 - k) ** 2.4)
    d = r - rad
    edge = np.exp(-(d / (0.016 + 0.012 * (1 - k))) ** 2)
    tail = np.clip(1 + d / 0.16, 0, 1) ** 3 * (d < 0) * 0.35 * (1 - k)
    gap = np.clip((vnoise(n, 9, 2600) - (k - 0.5) * 1.3) * 4, 0, 1)
    return white((edge * 1.3 + tail) * gap * (1 - k ** 3))


def snow(v):
    """細氷(32 画素): 六つの腕の小さな結晶・六角の粒・点。"""
    im = Image.new('L', (32, 32), 0)
    d = ImageDraw.Draw(im)
    c = 15.5
    if v == 0:
        for i in range(6):
            a = i * math.pi / 3
            d.line((c, c, c + math.cos(a) * 9, c + math.sin(a) * 9), fill=255, width=1)
            bx, by = c + math.cos(a) * 5.5, c + math.sin(a) * 5.5
            for sgn in (1, -1): d.line((bx, by, bx + math.cos(a + sgn * 1.05) * 3, by + math.sin(a + sgn * 1.05) * 3), fill=220, width=1)
    elif v == 1:
        d.polygon([(c + math.cos(i * math.pi / 3) * 5, c + math.sin(i * math.pi / 3) * 5) for i in range(6)], fill=235, outline=255)
    else:
        d.polygon([(c, c - 5), (c + 2, c), (c, c + 5), (c - 2, c)], fill=255)
        d.line((c - 6, c, c + 6, c), fill=230, width=1)
    return white(np.asarray(im, np.float64) / 255)


# ------------------------------------------------------------------ 炎と溶岩(2026-11-25。火口の竜の技。色は絵に焼き込む。色の段をはっきり分けたドット絵)
# 下調べ(氷と同じ出典に加えて): 爆発は 閃光 → 爆炎 → 黒煙 → 収束(桜井政博 #056)。炎は芯が白に近い黄、外へ橙 → 深い赤、消え際は煤。
# 炎の舌は高さも幅も揃えず、下が太く上で千切れる。溶岩は割れ目が先に光り、冷えると赤黒い殻になる。火の粉は遅れて昇り、長く残る(余韻)。
FIRE_CORE, FIRE_HOT, FIRE_MID, FIRE_DEEP, FIRE_SOOT = (255, 246, 200), (255, 196, 48), (255, 112, 20), (176, 34, 14), (46, 22, 18)


def _heat(h):
    """熱さ 0〜1 → 段のはっきりした炎の色。"""
    out = np.zeros(h.shape + (3,), np.uint8)
    for lo, col in ((0.0, FIRE_DEEP), (0.3, FIRE_MID), (0.56, FIRE_HOT), (0.8, FIRE_CORE)):
        out[h >= lo] = col
    return out


def fire_pillar(v, steps=None, seed=3100):
    """火柱(32×64。下が根元): 高さと幅の揃わない炎の舌が重なる。芯ほど明るい。steps = 色の段(無ければ炎)。"""
    n, m = 32, 64
    rs = np.random.RandomState(seed + v)
    y, x = np.mgrid[0:m, 0:n]
    up = (m - 1 - y) / (m - 1.0)                     # 0 = 根元、1 = 頂
    heat = np.zeros((m, n))
    for i in range(5):
        cx, w, hgt = 6 + 20 * rs.rand(), 4.5 + 5 * rs.rand(), (0.45 + 0.55 * rs.rand()) if i else 1.0
        if i == 0: cx, w = 15.5 + (rs.rand() - 0.5) * 4, 8.5
        sway = (2.5 + 2 * rs.rand()) * np.sin(up * (5 + 3 * rs.rand()) + rs.rand() * 6) * up
        k = np.clip(up / hgt, 0, 1)
        half = w * (1 - k ** 1.4)
        inside = np.clip(1 - np.abs(x - cx - sway) / np.maximum(half, 0.01), 0, 1) * (up <= hgt)
        heat = np.maximum(heat, inside * (1 - 0.75 * k) ** 0.8)
    tear = vnoise(n, 7, 3110 + v, m)
    heat = heat * np.clip((tear - (up - 0.55) * 1.1) * 4, 0, 1)
    px = np.zeros((m, n, 4), np.uint8)
    if steps is None: px[..., :3] = _heat(heat)
    else:
        for lo, col in steps: px[heat >= lo, :3] = col
    px[..., 3] = (heat > 0.08) * 255
    return Image.fromarray(px, 'RGBA')


# ------------------------------------------------------------------ 澱(2026-11-25。恨みの鯨の技。湿地の底に溜まった恨みの水: 黒に近い紫、泡は薄紫)
DREG_STEPS = ((0.0, (38, 24, 63)), (0.3, (94, 72, 150)), (0.56, (150, 130, 220)), (0.8, (226, 214, 255)))


def vortex():
    """渦(128 画素。地面。白で描いて色を掛け、回して使う): 太さと長さの揃わない腕が、芯へ巻き込む。外ほど細く切れ切れ。"""
    n = 128
    dx, dy, r, th = grid(n)
    arms = 4
    ph = arms * th + 17.0 * np.clip(r, 0, 1) ** 0.6
    s = np.sin(ph)
    wide = 0.16 + 0.14 * vnoise(n, 5, 3500)                       # 腕の太さ(場所で変わる)
    band = np.clip((s - (1 - 2 * wide)) / 0.1, 0, 1) * (0.55 + 0.45 * np.clip((s - 0.9) / 0.1, 0, 1))
    fine = np.clip((np.sin(ph * 2.0 + 1.3) - 0.86) / 0.08, 0, 1) * 0.5 * (r > 0.3)
    broken = np.clip((vnoise(n, 11, 3510) - 0.12 - 0.3 * r) * 6, 0, 1)
    edge = np.clip((0.97 - r) / 0.14, 0, 1) * np.clip((r - 0.04) / 0.06, 0, 1)
    return white(np.maximum(band, fine) * broken * edge)


# ------------------------------------------------------------------ 金と封印(2026-11-25。願いの大器の巨像の技)
GOLD_DK, GOLD_MID, GOLD_HI, GOLD_WH = (122, 84, 30), (214, 160, 56), (255, 214, 110), (255, 248, 214)


def coin(v):
    """渡し賃の硬貨(32 画素。色は焼き込み): 正面・斜め・縁・小さな欠け。縁は暗く、左上に光。"""
    im = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    c = 15.5
    rx = (9, 6, 2.2, 5)[v]
    ry = (9, 9, 9, 5)[v]
    d.ellipse((c - rx, c - ry, c + rx, c + ry), fill=GOLD_DK + (255,))
    if rx > 3:
        d.ellipse((c - rx + 1.5, c - ry + 1.5, c + rx - 1.5, c + ry - 1.5), fill=GOLD_MID + (255,))
        d.arc((c - rx + 1.5, c - ry + 1.5, c + rx - 1.5, c + ry - 1.5), 180, 290, fill=GOLD_HI + (255,), width=1)
        d.rectangle((c - 1, c - ry * 0.45, c + 0.5, c + ry * 0.45), fill=GOLD_DK + (255,))      # 刻印(器の印)
        d.point((c - rx * 0.45, c - ry * 0.5), fill=GOLD_WH + (255,))
    else:
        d.line((c, c - ry + 1, c, c + ry - 1), fill=GOLD_HI + (255,), width=1)
    return im


def seal(k):
    """封印の輪(128 画素。地面。白で描いて色を掛ける): 二重の輪と刻み、真ん中に器の形。外の輪が時計回りに満ちていく(k = 0〜1 が残り時間の目盛り)。"""
    n = 128
    im = Image.new('L', (n, n), 0)
    d = ImageDraw.Draw(im)
    c = 63.5
    d.ellipse((c - 60, c - 60, c + 60, c + 60), outline=110, width=1)
    d.ellipse((c - 50, c - 50, c + 50, c + 50), outline=150, width=1)
    for i in range(24):
        a = 2 * math.pi * i / 24
        r0 = 51 if i % 6 else 46
        d.line((c + math.cos(a) * r0, c + math.sin(a) * r0, c + math.cos(a) * 59, c + math.sin(a) * 59), fill=130, width=1)
    if k > 0: d.arc((c - 57, c - 57, c + 57, c + 57), -90, -90 + 360 * min(1.0, k), fill=255, width=6)
    # 器(甕)の形: 口・首・ふくらんだ胴・脚
    urn = [(-9, -30), (9, -30), (7, -24), (16, -12), (19, 4), (14, 20), (6, 28), (9, 34), (-9, 34), (-6, 28), (-14, 20), (-19, 4), (-16, -12), (-7, -24)]
    d.polygon([(c + x, c + y) for x, y in urn], outline=220)
    d.line((c - 12, c - 30, c + 12, c - 30), fill=255, width=2)
    lvl = 34 - 58 * min(1.0, k)                                  # 器に満ちていく願いの火(下から)
    for y in range(int(lvl), 33):
        t_ = (y + 30) / 64.0
        half = 6 + 13 * math.sin(math.pi * min(1.0, max(0.0, t_)) ** 0.8) - 1
        if half > 1: d.line((c - half, c + y, c + half, c + y), fill=120 if (y % 3) else 170)
    return white(np.asarray(im, np.float64) / 255)


def stepwell():
    """階段井戸(128 画素。地面。色は焼き込み): 四角い段が真ん中へ下りていく。内ほど暗く、段の縁だけ砂の色に光る。底は黒い穴の奥に願いの火。"""
    n = 128
    y, x = np.mgrid[0:n, 0:n]
    cheb = np.maximum(np.abs(x - 63.5), np.abs(y - 63.5)) / 63.5      # 四角い距離 0〜1
    step = np.floor(cheb * 9)
    frac = cheb * 9 - step
    px = np.zeros((n, n, 4), np.uint8)
    base = np.array((196, 168, 112), np.float64)
    dark = np.clip(step / 8.0, 0, 1) ** 1.3                             # 内ほど暗い
    col = base[None, None, :] * (0.16 + 0.84 * dark[..., None])
    edge = (frac > 0.82)[..., None]                                      # 段の縁(外側の辺)
    col = np.where(edge, np.minimum(255, col * 1.45 + 18), col)
    shade = ((frac < 0.14) & (step > 0))[..., None]                      # 段の立ち上がりの影
    col = np.where(shade, col * 0.55, col)
    pit = cheb < 1.5 / 9
    col[pit] = (20, 10, 8)
    glow = cheb < 0.9 / 9
    col[glow] = (255, 150, 40)
    core = cheb < 0.4 / 9
    col[core] = (255, 236, 170)
    px[..., :3] = np.clip(col, 0, 255).astype(np.uint8)
    px[..., 3] = (np.clip((1.0 - cheb) / 0.05, 0, 1) * 235).astype(np.uint8)
    return Image.fromarray(px, 'RGBA')


def ember(v):
    """火の粉(32 画素): 小さな菱と、短い尾のある物。"""
    im = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    c = 15.5
    if v == 0:
        d.polygon([(c, c - 5), (c + 4, c), (c, c + 5), (c - 4, c)], fill=FIRE_MID + (255,))
        d.polygon([(c, c - 3), (c + 2, c), (c, c + 3), (c - 2, c)], fill=FIRE_CORE + (255,))
    elif v == 1:
        d.polygon([(c, c - 9), (c + 2.5, c + 2), (c, c + 5), (c - 2.5, c + 2)], fill=FIRE_MID + (255,))
        d.polygon([(c, c - 4), (c + 1.5, c + 2), (c, c + 4), (c - 1.5, c + 2)], fill=FIRE_HOT + (255,))
    else:
        d.rectangle((c - 2, c - 2, c + 2, c + 2), fill=FIRE_DEEP + (255,))
        d.rectangle((c - 1, c - 1, c + 1, c + 1), fill=FIRE_HOT + (255,))
    return im


def lava_crack(k):
    """溶岩の割れ目(64 画素。地面): 芯から割れ目が走って光り、冷えて赤黒い殻になる。k = 0〜1。"""
    n = 64
    im = Image.new('L', (n, n), 0)
    d = ImageDraw.Draw(im)
    rs = np.random.RandomState(3200)

    def walk(x, y, ang, length, w):
        for _ in range(int(length)):
            ang += (rs.rand() - 0.5) * 1.0
            nx, ny = x + math.cos(ang) * 3.0, y + math.sin(ang) * 3.0
            d.line((x, y, nx, ny), fill=255, width=w)
            x, y = nx, ny
            if rs.rand() < 0.22 and length > 4: walk(x, y, ang + (0.7 if rs.rand() < 0.5 else -0.7), length * 0.55, 1)
            if math.hypot(x - 31.5, y - 31.5) > 30: break

    for i in range(7): walk(31.5, 31.5, 2 * math.pi * i / 7 + rs.rand() * 0.6, 7 + rs.rand() * 4, 2 if i % 2 == 0 else 1)
    line = np.asarray(im, np.float64) / 255
    glow = np.asarray(im.filter(__import__('PIL.ImageFilter', fromlist=['x']).GaussianBlur(2.2)), np.float64) / 255
    dx, dy, r, th = grid(n)
    grow = min(1.0, k * 3.2)
    shown = np.clip((0.1 + 1.0 * grow - r) / 0.08, 0, 1)
    cool = max(0.0, (k - 0.3) / 0.7)                     # 0 = 熱い、1 = 冷えた
    c1, c2, c3, c4 = (np.array(c, np.float64) for c in (FIRE_CORE, FIRE_HOT, FIRE_MID, FIRE_DEEP))
    core = c1 + (c2 - c1) * min(1, cool * 5) if cool < 0.2 else c2 + (c3 - c2) * (cool - 0.2) / 0.3 if cool < 0.5 else c3 + (c4 - c3) * (cool - 0.5) / 0.3 if cool < 0.8 \
        else c4 + (np.array(FIRE_SOOT) - c4) * (cool - 0.8) / 0.2
    halo = np.array(FIRE_MID) * (1 - cool) + np.array(FIRE_DEEP) * cool
    pit = np.clip(1 - r / 0.14, 0, 1) ** 0.6
    a_line = np.maximum(line, pit) * shown
    a_halo = np.clip(glow * 2.2, 0, 1) * shown * (1 - cool) * 0.7
    px = np.zeros((n, n, 4), np.uint8)
    w = a_line[..., None]
    px[..., :3] = (core * w + halo * (1 - w)).astype(np.uint8)
    px[..., 3] = (np.clip(np.maximum(a_line * (1 - 0.35 * cool), a_halo), 0, 1) * 255).astype(np.uint8)
    return Image.fromarray(px, 'RGBA')


def lava_blob(v):
    """溶岩弾(32 画素): 黒い岩に、光る割れ目と熱い芯。"""
    rs = np.random.RandomState(3300 + v)
    k = 6 + v % 2
    angs = np.sort(rs.rand(k) * 2 * math.pi)
    pts = [(15.5 + math.cos(a) * (7 + 5 * rs.rand()), 15.5 + math.sin(a) * (7 + 5 * rs.rand())) for a in angs]
    im = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.polygon(pts, fill=FIRE_SOOT + (255,), outline=FIRE_DEEP + (255,))
    for i in range(3):
        a = rs.rand() * 2 * math.pi
        d.line((15.5, 15.5, 15.5 + math.cos(a) * 7, 15.5 + math.sin(a) * 7), fill=FIRE_MID + (255,), width=1)
    d.ellipse((13, 13, 18, 18), fill=FIRE_HOT + (255,))
    d.point((15, 15), fill=FIRE_CORE + (255,))
    return im


def fireball(k):
    """爆炎(64 画素。画面を向く): 白い芯の火の玉がふくらみ、橙 → 赤 → 煤へ冷えながら虫食いに消える。k = 0〜1。"""
    n = 64
    dx, dy, r, th = grid(n)
    rs = np.random.RandomState(3400)
    body = np.zeros_like(r)
    for i in range(9):
        ang, rad = rs.rand() * 2 * math.pi, 0.1 + 0.4 * rs.rand()
        bx, by = math.cos(ang) * rad * (0.5 + 0.8 * k), math.sin(ang) * rad * (0.5 + 0.8 * k) - 0.12 * k
        body = np.maximum(body, np.clip(1 - np.hypot(dx - bx, dy - by) / (0.26 + 0.12 * rs.rand() + 0.16 * k), 0, 1))
    body = np.maximum(body, np.clip(1 - r / (0.34 + 0.22 * k), 0, 1))
    heat = body ** 0.8 * (1.25 - 1.15 * k) + 0.12 * (vnoise(n, 9, 3410) - 0.5)
    hole = np.clip((vnoise(n, 8, 3420) - (k - 0.45) * 1.5) * 4, 0, 1)
    px = np.zeros((n, n, 4), np.uint8)
    col = _heat(np.clip(heat, 0, 1))
    soot = (body > 0.05) & (heat < 0.16)
    col[soot] = FIRE_SOOT
    px[..., :3] = col
    px[..., 3] = ((body > 0.05) * hole * (1 - 0.5 * max(0.0, k - 0.6) / 0.4) * 255).astype(np.uint8)
    return Image.fromarray(px, 'RGBA')


# ------------------------------------------------------------------ 目と羽根(2026-11-25。仮面の大梟のレイドの大技)
def eye(k):
    """梟の目(64 画素。色は焼き込み。コマは出す側が範囲で選ぶ: client/fx/FxParticle.frames)。
    0 閉じた瞼 / 1 細く開く / 2 半分 / 3 見開く(行き過ぎ)/ 4 開く / 5 左を見る / 6 開く(瞳が締まる)/ 7 右を見る / 8 半分 / 9 閉じる
    10 睨む(赤い虹彩に縦の瞳)/ 11 撃つ(白く灼ける)/ 12 睨みの後(半分)。
    作り: 梟の目は白目が見えず、大きな金の虹彩が主役。瞼は濃い焦げ茶の太い線(明るい空でも形が残る)、上瞼に長さの揃わない羽根の睫毛。周りに暗い影を敷く。"""
    n = 64
    o = (0.0, 0.2, 0.55, 1.12, 1.0, 1.0, 1.0, 1.0, 0.5, 0.0, 1.05, 1.15, 0.5)[k]
    look = {5: -0.2, 7: 0.2}.get(k, 0.0)
    glare, shot = k in (10, 12), k == 11
    y, x = np.mgrid[0:n, 0:n]
    X, Y = (x - 31.5) / 31.5, (y - 33.5) / 31.5
    edge = np.clip(1 - (X / 0.9) ** 2, 0, 1)
    up = -0.6 * max(o, 0.04) * edge ** 0.75                # 上瞼(大きく開く)
    lo = 0.42 * max(o, 0.0) * edge ** 0.9 + 0.05 * edge     # 下瞼(少し下がった弧。閉じても弧が残る)
    inside = (Y > up) & (Y < lo) & (np.abs(X) < 0.9)
    px = np.zeros((n, n, 4), np.float64)
    # 周りの影(暗い藍。形の外へなだらかに消える)
    sh = np.clip(1 - np.hypot(X / 1.02, (Y - 0.0) / (0.5 + 0.35 * o)), 0, 1) ** 0.8
    px[..., :3] = (16, 10, 22)
    px[..., 3] = sh * 150
    # 眼球(白目は見せない: 暗い琥珀)
    r_ = np.hypot(X - look, Y + 0.06 * o)
    ball = np.array((46, 26, 12), np.float64)[None, None, :] * (1.0 - 0.35 * np.clip(np.abs(X), 0, 1))[..., None]
    ang = np.arctan2(Y + 0.06 * o, X - look)
    stri = 0.86 + 0.14 * np.sin(ang * 23 + 1.7) * np.sin(ang * 7 + 0.4)      # 虹彩の筋
    ir = 0.47
    tt = np.clip(r_ / ir, 0, 1)
    if shot: c0, c1, c2 = (255, 255, 236), (255, 236, 150), (236, 150, 40)
    elif glare: c0, c1, c2 = (255, 170, 96), (232, 62, 40), (120, 16, 20)
    else: c0, c1, c2 = (255, 236, 150), (238, 172, 48), (140, 78, 16)
    c0, c1, c2 = (np.array(c, np.float64) for c in (c0, c1, c2))
    iris = np.where((tt < 0.55)[..., None], c0 + (c1 - c0) * (tt / 0.55)[..., None], c1 + (c2 - c1) * ((tt - 0.55) / 0.45)[..., None]) * stri[..., None]
    iris = np.where((tt > 0.88)[..., None], iris * 0.45, iris)               # 縁の暗い輪
    col = np.where((r_ < ir)[..., None], iris, ball)
    if glare or shot: pup = (np.abs(X - look) / 0.07) ** 2 + ((Y + 0.06 * o) / 0.36) ** 2 < 1     # 縦に締まった瞳
    else: pup = r_ < (0.2 if k != 6 else 0.15) * (0.8 if k == 3 else 1.0)
    col = np.where(pup[..., None], np.array((8, 5, 6), np.float64)[None, None, :], col)
    col = np.where((Y < up + 0.16 * max(o, 0.2))[..., None], col * 0.55, col)   # 上瞼の落とす影
    px[inside, :3] = col[inside]
    px[inside, 3] = 255
    im = Image.fromarray(np.clip(px, 0, 255).astype(np.uint8), 'RGBA')
    d = ImageDraw.Draw(im)

    def pt(xx, yy): return (31.5 + xx * 31.5, 33.5 + yy * 31.5)
    xs = np.linspace(-0.9, 0.9, 41)
    e = np.clip(1 - (xs / 0.9) ** 2, 0, 1)
    upl = [pt(a, -0.6 * max(o, 0.04) * b ** 0.75) for a, b in zip(xs, e)]
    lol = [pt(a, 0.42 * max(o, 0.0) * b ** 0.9 + 0.05 * b) for a, b in zip(xs, e)]
    lid, rim = (22, 12, 14, 255), (96, 62, 34, 255)
    d.line(lol, fill=lid, width=2)
    d.line(upl, fill=lid, width=4 if o > 0.1 else 3)
    if o > 0.1: d.line([(a, b - 2.6) for a, b in upl[4:-4]], fill=rim, width=1)   # 瞼の上の縁の光
    # 羽根の睫毛(長さも向きも揃えない)。閉じている時は下へ垂れる
    for xa, ln, tilt in ((-0.84, 0.3, -1.3), (-0.62, 0.36, -0.8), (-0.34, 0.2, -0.35), (0.42, 0.26, 0.4), (0.66, 0.4, 0.85), (0.86, 0.26, 1.4)):
        b = max(0.0, 1 - (xa / 0.9) ** 2)
        if o > 0.1:
            y0 = -0.6 * o * b ** 0.75
            tip = (xa + tilt * ln * 0.7, y0 - ln * (0.45 + 0.35 * min(o, 1)))
        else:
            y0 = 0.05 * b
            tip = (xa + tilt * ln * 0.5, y0 + ln * 0.4)
        d.polygon((pt(xa - 0.07, y0), pt(xa + 0.07, y0), pt(*tip)), fill=lid)      # 根元が太く、先へ尖る房
    if o > 0.4:
        hx, hy = pt(look - 0.2, -0.2 * o)
        d.rectangle((hx - 1.5, hy - 1.5, hx + 1.5, hy + 1.5), fill=(255, 255, 255, 255))   # 映り込み(左上)
        d.point(pt(look + 0.17, 0.08), fill=(255, 244, 210, 255))
    elif o <= 0.05:
        d.line((pt(-0.25, 0.085), pt(0.25, 0.085)), fill=(150, 104, 40, 255), width=1)        # 閉じた瞼の隙間に鈍い金
    return im


def feather(v):
    """梟の羽根(48 画素。色は焼き込み。先が上)。0 焦げ茶に淡い横縞 / 1 黒褐色(先だけ淡い)/ 2 淡い胸の羽(短く丸い。茶の縞)/
    3 目の模様の羽(金の目。差し色)/ 4 綿羽(小さな房)/ 5 裂けた羽(羽弁の欠け)。
    左の羽弁は狭く明るく、右は広く暗い(光は左上から)。羽軸は淡い線。縁に濃い線を 1 画素入れて、明るい背景でも形を残す。"""
    n = 48
    rs = np.random.RandomState(4100 + v)
    y, x = np.mgrid[0:n, 0:n]
    px = np.zeros((n, n, 4), np.float64)
    if v == 4:
        for i in range(9):
            a = -math.pi / 2 + (i - 4) * 0.34 + rs.uniform(-0.08, 0.08)
            ln = rs.uniform(9, 15)
            for s_ in np.linspace(0, 1, 30):
                cx, cy = 23.5 + math.cos(a) * ln * s_ + 3 * math.sin(s_ * 3 + i) * s_, 36 + math.sin(a) * ln * s_
                xi, yi = int(round(cx)), int(round(cy))
                if 0 <= xi < n and 0 <= yi < n:
                    px[yi, xi, :3] = (226, 212, 186) if i % 3 else (168, 146, 116)
                    px[yi, xi, 3] = 235 * (1 - 0.6 * s_)
        return Image.fromarray(np.clip(px, 0, 255).astype(np.uint8), 'RGBA')
    L = {0: 42, 1: 43, 2: 30, 3: 42, 5: 40}[v]
    W = {0: 8.6, 1: 7.4, 2: 9.4, 3: 9.6, 5: 8.0}[v]
    bend = {0: 3.0, 1: -2.5, 2: 1.5, 3: 2.0, 5: -3.5}[v]
    base_y = 45.0
    t_ = np.clip((base_y - y) / L, 0, 1)                                   # 0 = 根元、1 = 先
    axis = 23.5 + bend * np.sin(t_ * math.pi * 0.5) ** 1.5                 # 羽軸の曲がり
    prof = np.where(t_ > 0.14, np.sin(math.pi * np.clip((t_ - 0.14) / 0.86, 0, 1) ** 0.62) ** 0.75, 0.0)
    off = x - axis
    wl, wr = W * 0.72 * prof, W * prof
    vane = ((off < 0) & (-off <= wl)) | ((off >= 0) & (off <= wr))
    vane &= (y <= base_y) & (y >= base_y - L)
    if v == 5:                                                              # 欠け(羽弁が裂けた V 字)
        for ty, side, dep in ((0.42, 1, 4.5), (0.66, -1, 3.2), (0.8, 1, 2.6)):
            yy = base_y - L * ty
            cut = (np.abs(y - yy - 0.6 * np.abs(off)) < 1.6) & (off * side > W * prof - dep) & (off * side > 0.8)
            vane &= ~cut
    else:
        yy = base_y - L * (0.5 if v != 2 else 0.6)
        cut = (np.abs(y - yy - 0.5 * np.abs(off)) < 1.0) & (off > wr - 2.6) & (off > 0.8)
        vane &= ~cut
    dark, mid, pale = {0: ((58, 40, 26), (112, 82, 52), (214, 190, 150)), 1: ((26, 18, 16), (56, 40, 30), (190, 170, 140)),
                       2: ((120, 92, 62), (222, 204, 172), (246, 236, 214)), 3: ((50, 34, 22), (104, 74, 44), (206, 180, 136)),
                       5: ((34, 24, 18), (78, 56, 38), (176, 152, 118))}[v]
    dark, mid, pale = (np.array(c, np.float64) for c in (dark, mid, pale))
    lit = np.where(off < 0, 1.12, 0.84) * (0.9 + 0.1 * np.sin((y + off * 1.6) * 1.9))      # 羽枝の細い筋(斜め)
    col = mid[None, None, :] * lit[..., None]
    bars = np.sin((t_ * {0: 5.2, 1: 0, 2: 6.0, 3: 3.2, 5: 4.0}[v] + np.abs(off) * 0.06) * math.pi) > 0.55     # 横縞(山形)
    if v in (0, 3, 5): col = np.where(bars[..., None] & (t_ > 0.2)[..., None], pale[None, None, :] * lit[..., None] * 0.92, col)
    if v == 2: col = np.where(bars[..., None] & (t_ > 0.25)[..., None], dark[None, None, :] * lit[..., None], col)
    if v == 1: col = np.where((t_ > 0.86)[..., None], pale[None, None, :] * 0.9, col)
    if v == 3:                                                              # 目の模様(先の近く): 濃い輪・金・黒い瞳・映り込み
        ey = base_y - L * 0.72
        ex = 23.5 + bend * math.sin(0.72 * math.pi * 0.5) ** 1.5 + 0.8
        rr = np.hypot((x - ex) / 1.0, (y - ey) / 1.15)
        col = np.where((rr < 6.2)[..., None], np.array((20, 12, 10), np.float64)[None, None, :], col)
        col = np.where((rr < 5.0)[..., None], np.array((236, 170, 46), np.float64)[None, None, :] * (1.1 - 0.06 * rr)[..., None], col)
        col = np.where((rr < 3.4)[..., None], np.array((255, 226, 130), np.float64)[None, None, :], col)
        col = np.where((rr < 2.0)[..., None], np.array((10, 6, 6), np.float64)[None, None, :], col)
        col = np.where((np.hypot(x - ex + 1.6, y - ey + 1.8) < 0.9)[..., None], np.array((255, 255, 240), np.float64)[None, None, :], col)
    # 縁の濃い線
    m = vane.astype(np.uint8)
    inner = m.copy()
    inner[1:, :] &= m[:-1, :]; inner[:-1, :] &= m[1:, :]; inner[:, 1:] &= m[:, :-1]; inner[:, :-1] &= m[:, 1:]
    rim = vane & ~inner.astype(bool)
    col = np.where(rim[..., None], dark[None, None, :] * 0.7, col)
    px[vane, :3] = col[vane]
    px[vane, 3] = 255
    # 羽軸(根元は羽柄だけが出る)
    for yy in range(int(base_y - L + 2), int(base_y) + 2):
        tt = min(1.0, max(0.0, (base_y - yy) / L))
        ax = int(round(23.5 + bend * math.sin(tt * math.pi * 0.5) ** 1.5))
        if 0 <= yy < n:
            px[yy, ax, :3] = pale * (1.0 if tt > 0.14 else 0.8)
            px[yy, ax, 3] = 255
    return Image.fromarray(np.clip(px, 0, 255).astype(np.uint8), 'RGBA')


# ------------------------------------------------------------------ 流星(2026-11-25。星降りの大角羊のレイドの大技)
def meteor(v):
    """流星(64 画素。色は焼き込み。絵の上が進む向き = 頭が上、尾が下)。0 = 青白い流星 / 1 = 金の火球(大きく、砕けた欠片を連れる)。
    下調べ(2026-11-25): 流星は高速で空気を灼いて光り、明るい物は通った後に光る筋(流星痕)を残す。火球は砕けて、欠片と火花を主な筋のそばへ散らす。
    作り: 頭は白く灼けた芯、その周りに淡い色、尾は根元が太く先へ細り、途中で途切れる(一定の太さの線にしない)。縁に濃い藍を置いて、明るい空でも形を残す。"""
    n = 64
    rs = np.random.RandomState(4300 + v)
    y, x = np.mgrid[0:n, 0:n]
    px = np.zeros((n, n, 4), np.float64)
    hx, hy = 31.5, 11.0 if v == 0 else 13.0
    head = 4.6 if v == 0 else 6.4
    t_ = np.clip((y - hy) / (n - 4 - hy), 0, 1)                         # 尾に沿った位置(0 = 頭、1 = 尾の先)
    wob = 1.2 * np.sin(t_ * 9 + v) * t_                                 # 尾のうねり
    half = head * 0.85 * (1 - t_) ** 0.95 * (0.9 + 0.25 * np.sin(t_ * 23 + 1.0))  # 尾の太さ(揺らぐ)
    off = np.abs(x - hx - wob)
    tail = (y >= hy) & (off <= half + 1.2)
    core = (y >= hy) & (off <= np.maximum(0.6, half * 0.42))
    r_ = np.hypot(x - hx, (y - hy) * 0.9)
    if v == 0: c_dark, c_out, c_mid, c_hot = (24, 20, 70), (92, 110, 232), (176, 212, 255), (255, 255, 255)
    else: c_dark, c_out, c_mid, c_hot = (70, 26, 12), (232, 120, 30), (255, 214, 110), (255, 252, 232)
    c_dark, c_out, c_mid, c_hot = (np.array(c, np.float64) for c in (c_dark, c_out, c_mid, c_hot))
    gaps = (np.sin(t_ * 31 + 2.0) > 0.86) & (t_ > 0.45)                  # 尾の途切れ
    a_tail = np.clip(1.15 - t_ * 1.05, 0, 1)
    col = np.where((off <= half)[..., None], c_out[None, None, :] + (c_mid - c_out) * np.clip(1 - off / np.maximum(half, 0.1), 0, 1)[..., None] * (1 - t_)[..., None], c_dark[None, None, :])
    m_t = tail & ~gaps
    px[m_t, :3] = col[m_t]
    px[m_t, 3] = (a_tail * 255)[m_t]
    px[core & ~gaps, :3] = (c_mid + (c_hot - c_mid) * 0.6)
    # 頭: 濃い縁 → 外の色 → 淡い色 → 白い芯
    for rad_, c_ in ((head + 1.4, c_dark), (head, c_out), (head * 0.72, c_mid), (head * 0.42, c_hot)):
        mk = r_ <= rad_
        px[mk, :3] = c_
        px[mk, 3] = 255
    # 頭の前の弓なりの光(空気を押す)
    bow = (np.abs(np.hypot(x - hx, (y - hy - 1.5) * 1.15) - head - 2.6) < 0.7) & (y < hy + 1.0)
    px[bow, :3] = c_mid
    px[bow, 3] = 200
    if v == 1:                                                          # 砕けた欠片と火花(主な筋のそば)
        for _ in range(7):
            fx_, fy_ = hx + rs.uniform(-11, 11), hy + rs.uniform(8, 40)
            s_ = rs.choice((1, 1, 2))
            px[int(fy_):int(fy_) + s_ + 2, int(fx_):int(fx_) + s_, :3] = c_mid
            px[int(fy_):int(fy_) + s_ + 2, int(fx_):int(fx_) + s_, 3] = 255
            px[int(fy_), int(fx_):int(fx_) + s_, :3] = c_hot
    return Image.fromarray(np.clip(px, 0, 255).astype(np.uint8), 'RGBA')


def starburst(k):
    """星の弾け(64 画素。白で描いて色を掛ける): 縦横に長い 4 本の光条と、斜めの短い 4 本。k = 0〜1 で、芯が大きく弾けてから光条が細く伸びて消える。
    光条の長さは揃えない(上が一番長い)。"""
    n = 64
    y, x = np.mgrid[0:n, 0:n]
    X, Y = (x - 31.5) / 31.5, (y - 31.5) / 31.5
    grow = min(1.0, k / 0.3)
    fade = 1.0 if k < 0.35 else max(0.0, 1 - (k - 0.35) / 0.65)
    a = np.zeros((n, n))
    for (dx_, dy_, ln) in ((0, -1, 1.0), (0, 1, 0.72), (1, 0, 0.86), (-1, 0, 0.8), (0.707, -0.707, 0.42), (-0.707, -0.707, 0.36), (0.707, 0.707, 0.3), (-0.707, 0.707, 0.38)):
        along = X * dx_ + Y * dy_
        across = np.abs(-X * dy_ + Y * dx_)
        L = ln * (0.35 + 0.65 * grow)
        w = (0.075 * fade + 0.012) * np.clip(1 - along / L, 0, 1)        # 根元が太く、先へ細る
        a = np.maximum(a, ((along > 0) & (along < L) & (across < w)).astype(float) * np.clip(1.2 - along / L, 0, 1))
    core = np.clip(1 - np.hypot(X, Y) / (0.2 * (1.3 - 0.6 * k)), 0, 1) ** 0.6
    return white(np.clip(np.maximum(a, core) * (0.25 + 0.75 * fade), 0, 1))


# ------------------------------------------------------------------ 盾板(2026-11-25。プレイヤーの強化「守り」)
def ward(v):
    """六角の盾板(48 画素。白で描いて色を掛ける)。0 = 欠けの無い板 / 1 = 縁が 2 辺欠けた板 / 2 = 小さな板。
    縁は明るい太い線、内は薄く(左上ほど明るい)、内側にもう 1 つ細い六角。色を掛けて半分透かして使うので、縁の線で形を読ませる。"""
    n = 48
    im = Image.new('L', (n, n), 0)
    d = ImageDraw.Draw(im)
    c = 23.5
    R = (20, 20, 14)[v]
    pts = [(c + R * math.cos(math.pi / 6 + i * math.pi / 3), c + R * math.sin(math.pi / 6 + i * math.pi / 3)) for i in range(6)]
    y, x = np.mgrid[0:n, 0:n]
    fill = Image.new('L', (n, n), 0)
    ImageDraw.Draw(fill).polygon(pts, fill=255)
    f = np.asarray(fill, np.float64) / 255
    shade = np.clip(0.42 - 0.012 * ((x - c) + (y - c)), 0.12, 0.6)       # 左上が明るい
    a = f * shade
    for i in range(6):
        if v == 1 and i in (1, 4): continue                               # 欠けた辺
        d.line((pts[i], pts[(i + 1) % 6]), fill=255, width=2)
    inner = [(c + R * 0.58 * math.cos(math.pi / 6 + i * math.pi / 3), c + R * 0.58 * math.sin(math.pi / 6 + i * math.pi / 3)) for i in range(6)]
    for i in range(6):
        if (i + v) % 3 == 0: continue                                     # 内の六角は所々途切れる
        d.line((inner[i], inner[(i + 1) % 6]), fill=150, width=1)
    d.line((pts[5], inner[5]), fill=170, width=1)
    d.line((pts[2], inner[2]), fill=120, width=1)
    d.point((c - R * 0.3, c - R * 0.45), fill=255)                        # 映り込み
    d.point((c - R * 0.3 + 1, c - R * 0.45), fill=255)
    return white(np.maximum(a, np.asarray(im, np.float64) / 255))


# ------------------------------------------------------------------ 花びらと紋(2026-11-25。デザリアの武具型の一撃: 絆・探求)
def moth(k):
    """灯蛾(32 画素。白で描いて色を掛ける。上から見た蛾。2026-12-08 灯蛾の群れの技)。k = 羽の開き(1 = 開き切り、小さいほど閉じて細い)。
    胴は細長く、前翅は先の尖った三角(前縁はまっすぐ、外縁は斜め)、後翅は丸い。翅の縁を明るく、内と目玉の模様を暗くして形を残す。羽毛のような触角。
    コマは 1.0 → 0.55 → 0.15 → 0.55 の順に繰り返して羽ばたく(Java の FxParticle.MOTH_FRAMES)。翅は開いた絵を横に縮めて作る。"""
    n, S = 32, 4                                  # 4 倍で描いて縮める(縁をなめらかに)
    N = n * S
    cx, cy = 15.5 * S, 15.0 * S
    def P(pts):
        return [(cx + u * S, cy + v * S) for u, v in pts]
    wl = Image.new('L', (N, N), 0)                # 翅の形
    sh = Image.new('L', (N, N), 0)                # 暗い模様
    d, e = ImageDraw.Draw(wl), ImageDraw.Draw(sh)
    for sx in (1, -1):
        fore = [(sx * 0.8, -4.5), (sx * 6.0, -9.0), (sx * 12.5, -12.0), (sx * 14.8, -10.6), (sx * 13.5, -6.0), (sx * 9.5, -0.5), (sx * 4.0, 2.5), (sx * 0.8, 2.0)]
        d.polygon(P(fore), fill=255)
        d.ellipse([cx + (sx * 6.2 - 5.6) * S, cy + (6.0 - 5.2) * S, cx + (sx * 6.2 + 5.6) * S, cy + (6.0 + 5.2) * S], fill=255)
        e.polygon(P([(sx * 2.0, -2.0), (sx * 7.0, -6.5), (sx * 10.5, -3.0), (sx * 4.5, 1.0)]), fill=110)     # 前翅の内の濃い帯
        for (u, v, r) in ((sx * 9.6, -6.8, 2.1), (sx * 6.6, 6.8, 1.8)):                                    # 目玉
            e.ellipse([cx + (u - r) * S, cy + (v - r) * S, cx + (u + r) * S, cy + (v + r) * S], fill=200)
    w = np.asarray(wl.resize((n, n), Image.LANCZOS), np.float64) / 255
    m = np.asarray(sh.resize((n, n), Image.LANCZOS), np.float64) / 255
    wing = w > 0.45
    edge = np.zeros_like(w, bool)
    for dx_, dy_ in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        edge |= wing & ~np.roll(np.roll(wing, dy_, 0), dx_, 1)
    lum = np.where(wing, 0.82 - 0.4 * m, 0.0)
    lum = np.where(edge, 1.0, lum)
    alpha = np.where(wing, 0.95, 0.0)
    # 横に縮める(閉じた羽)
    if k < 0.999:
        wn = max(2, int(round(n * k)))
        L = Image.fromarray((lum * 255).astype(np.uint8)).resize((wn, n), Image.NEAREST)
        A = Image.fromarray((alpha * 255).astype(np.uint8)).resize((wn, n), Image.NEAREST)
        lum2, al2 = np.zeros((n, n)), np.zeros((n, n))
        o = (n - wn) // 2
        lum2[:, o:o + wn] = np.asarray(L, np.float64) / 255
        al2[:, o:o + wn] = np.asarray(A, np.float64) / 255
        lum, alpha = lum2, al2
    y, x = np.mgrid[0:n, 0:n].astype(np.float64)
    bx, by = 15.5, 15.0
    body = np.hypot((x - bx) / 1.45, (y - (by + 2.0)) / 7.2) <= 1.0
    head = np.hypot(x - bx, y - (by - 6.0)) <= 1.7
    lum = np.where(body, 0.88 - 0.25 * ((np.round(y) % 2) == 0) * (y > by), lum)
    lum = np.where(head, 1.0, lum)
    alpha = np.where(body | head, 1.0, alpha)
    for sx in (1, -1):                            # 羽毛のような触角
        for t_ in np.linspace(0, 1, 16):
            ax_, ay_ = bx + sx * (0.8 + 4.6 * t_), by - 7.2 - 5.2 * t_ + 1.4 * t_ * t_
            xi, yi = int(round(ax_)), int(round(ay_))
            if 0 <= xi < n and 0 <= yi < n:
                lum[yi, xi], alpha[yi, xi] = 0.95, 1.0
    px = np.zeros((n, n, 4), np.float64)
    px[..., 0] = px[..., 1] = px[..., 2] = np.clip(lum, 0, 1) * 255
    px[..., 3] = np.clip(alpha, 0, 1) * 255
    return Image.fromarray(px.astype(np.uint8), 'RGBA')


def petal(v):
    """花びら(32 画素。白で描いて色を掛ける)。0 = 幅のある花びら / 1 = 細い花びら / 2 = 先の割れた花びら(桜の形)。
    根元が細く先が丸い。真ん中に薄い筋、片側を少し暗くして厚みを見せる。"""
    n = 32
    y, x = np.mgrid[0:n, 0:n]
    t_ = np.clip((28 - y) / 24.0, 0, 1)                                   # 0 = 根元、1 = 先
    W = (8.0, 5.0, 8.5)[v]
    half = W * np.sin(math.pi * t_ ** 0.75) ** 0.8
    off = x - 15.5 - 1.5 * np.sin(t_ * 2.2)
    m = (np.abs(off) <= half) & (y <= 28) & (y >= 4)
    if v == 2: m &= ~((np.abs(off) < 1.6 * (t_ - 0.82) / 0.18) & (t_ > 0.82))   # 先の切れ込み
    a = np.where(m, np.where(off < 0, 0.95, 0.72), 0.0)
    a = np.where(m & (np.abs(off) < 0.6) & (t_ < 0.8), 0.55, a)           # 真ん中の筋
    a = np.where(m & (t_ < 0.18), a * 0.8, a)
    return white(a)


def glyph(k):
    """探求の紋(64 画素。白で描いて色を掛ける): 二重の四角の照準と、角から直角に折れて伸びる回路の線、線の先の小さな四角。
    k = 0〜1 で、内の四角が締まり、線が外へ伸び切ってから途切れて消える。丸や光条を使わず、直角だけで組む(ほかの願いと形を被らせない)。"""
    n = 64
    im = Image.new('L', (n, n), 0)
    d = ImageDraw.Draw(im)
    c = 31.5
    grow = min(1.0, k / 0.45)
    fade = 1.0 if k < 0.5 else max(0.0, 1 - (k - 0.5) / 0.5)
    lit = int(255 * (0.3 + 0.7 * fade))
    r_in = 13 - 6 * grow                                                   # 内の四角は締まる
    d.rectangle((c - r_in, c - r_in, c + r_in, c + r_in), outline=lit, width=2)
    r_out = 15 + 4 * grow
    for sx, sy in ((-1, -1), (1, -1), (1, 1), (-1, 1)):                    # 外の四角は角だけ(照準)
        x0, y0 = c + sx * r_out, c + sy * r_out
        d.line((x0, y0, x0 - sx * 6, y0), fill=lit, width=2)
        d.line((x0, y0, x0, y0 - sy * 6), fill=lit, width=2)
    # 回路の線: 辺の途中から出て、1 回直角に折れる(4 本。長さを揃えない)
    for i, (dx_, dy_, start, l1, l2, turn) in enumerate(((1, 0, -6, 9, 7, 1), (-1, 0, 5, 12, 5, -1), (0, 1, 7, 8, 9, 1), (0, -1, -4, 11, 6, -1))):
        if k > 0.7 and i % 2 == 0: continue                                # 終わりは途切れる
        a1 = l1 * grow
        if dx_:
            x0, y0 = c + dx_ * r_out, c + start
            x1, y1 = x0 + dx_ * a1, y0
            x2, y2 = x1, y1 + turn * l2 * max(0.0, grow - 0.5) * 2
        else:
            x0, y0 = c + start, c + dy_ * r_out
            x1, y1 = x0, y0 + dy_ * a1
            x2, y2 = x1 + turn * l2 * max(0.0, grow - 0.5) * 2, y1
        d.line((x0, y0, x1, y1), fill=lit, width=1)
        d.line((x1, y1, x2, y2), fill=lit, width=1)
        if grow >= 1.0: d.rectangle((x2 - 1.5, y2 - 1.5, x2 + 1.5, y2 + 1.5), fill=lit)
    d.rectangle((c - 1.5, c - 1.5, c + 1.5, c + 1.5), fill=int(255 * fade))
    return white(np.asarray(im, np.float64) / 255)


SETS = {
    'fx_mote': [mote(v) for v in (0, 1, 2)],
    'fx_puff': [puff(k) for k in (0.0, 0.18, 0.36, 0.54, 0.72, 0.9)],
    'fx_chunk': [chunk(v) for v in (0, 1, 2, 3)],
    'fx_drop': [drop()],
    'fx_flame': [flame(k) for k in (0.0, 0.2, 0.4, 0.6, 0.8, 0.95)],
    'fx_wind': [wind(k) for k in (0.0, 0.2, 0.4, 0.6, 0.8, 0.95)],
    'fx_glint': [glint(k) for k in (0.0, 0.2, 0.4, 0.6, 0.8, 0.95)],
    'fx_spore': [spore(v) for v in (0, 1, 2)],
    'fx_streak': [streak()],
    'fx_ring': [ring(k) for k in (0.0, 0.12, 0.25, 0.38, 0.52, 0.66, 0.8, 0.93)],
    'fx_crack': [crack(v) for v in (0, 1, 2)],
    'fx_splat': [splat(k) for k in (0.0, 0.2, 0.45, 0.7, 0.9)],
    'fx_web': [web(k) for k in (0.0, 0.25, 0.5, 0.75, 1.0)],
    'fx_arc': [arc(k) for k in (0.0, 0.2, 0.4, 0.6, 0.8, 0.95)],
    'fx_spike': [spike(v) for v in (0, 1, 2)],
    'fx_crystal': [ice_crystal(v) for v in (0, 1, 2, 3)],
    'fx_shard': [ice_shard(v) for v in (0, 1, 2, 3, 4, 5)],
    'fx_frost': [frost(k) for k in (0.0, 0.15, 0.3, 0.45, 0.62, 0.8, 0.95)],
    'fx_flake': [flake(k) for k in (0.0, 0.15, 0.3, 0.45, 0.6, 0.78, 0.95)],
    'fx_beam': [beam()],
    'fx_halo': [halo(k) for k in (0.0, 0.14, 0.3, 0.46, 0.62, 0.78, 0.93)],
    'fx_snow': [snow(v) for v in (0, 1, 2)],
    'fx_wave': [wave(k) for k in (0.0, 0.1, 0.22, 0.34, 0.47, 0.6, 0.73, 0.85, 0.95)],
    'fx_fire': [fire_pillar(v) for v in (0, 1, 2, 3)],
    'fx_ember': [ember(v) for v in (0, 1, 2)],
    'fx_lava': [lava_crack(k) for k in (0.0, 0.1, 0.2, 0.32, 0.5, 0.7, 0.9, 1.0)],
    'fx_blob': [lava_blob(v) for v in (0, 1, 2, 3)],
    'fx_fireball': [fireball(k) for k in (0.0, 0.12, 0.26, 0.42, 0.58, 0.74, 0.9)],
    'fx_vortex': [vortex()],
    'fx_gout': [fire_pillar(v, DREG_STEPS, 3600) for v in (0, 1, 2)],
    'fx_coin': [coin(v) for v in (0, 1, 2, 3)],
    'fx_seal': [seal(k) for k in (0.0, 0.09, 0.18, 0.27, 0.36, 0.45, 0.55, 0.64, 0.73, 0.82, 0.91, 1.0)],
    'fx_stepwell': [stepwell()],
    'fx_eye': [eye(k) for k in range(13)],
    'fx_feather': [feather(v) for v in (0, 1, 2, 3, 4, 5)],
    'fx_meteor': [meteor(v) for v in (0, 1)],
    'fx_ward': [ward(v) for v in (0, 1, 2)],
    'fx_petal': [petal(v) for v in (0, 1, 2)],
    'fx_moth': [moth(k) for k in (1.0, 0.55, 0.15, 0.55)],
    'fx_glyph': [glyph(k) for k in (0.0, 0.15, 0.3, 0.45, 0.6, 0.75, 0.9)],
    'fx_starburst': [starburst(k) for k in (0.0, 0.15, 0.3, 0.45, 0.6, 0.75, 0.9)],
}


def main():
    os.makedirs(os.path.join(RES, 'textures/particle'), exist_ok=True)
    os.makedirs(os.path.join(RES, 'particles'), exist_ok=True)
    total = sum(len(v) for v in SETS.values())
    cell = 96
    sheet = Image.new('RGBA', (cell * 8 + 8, cell * len(SETS) + 8), (24, 26, 34, 255))
    for row, (name, frames) in enumerate(SETS.items()):
        for i, im in enumerate(frames):
            im.save(os.path.join(RES, 'textures/particle', '%s_%d.png' % (name, i)))
            sc = cell / max(im.size)
            big = im.resize((int(im.size[0] * sc), int(im.size[1] * sc)), Image.NEAREST)
            sheet.alpha_composite(big, (4 + i * cell + (cell - big.size[0]) // 2, 4 + row * cell))
        with open(os.path.join(RES, 'particles', name + '.json'), 'w') as f:
            json.dump({'textures': ['mmmo:%s_%d' % (name, i) for i in range(len(frames))]}, f, indent=2)
            f.write('\n')
    # 壊せる氷の物(client/fx/IcePropRenderer)の面の絵: 色は頂点で塗るので、白に薄い筋と稜線だけ
    rs = np.random.RandomState(2700)
    px = np.full((16, 16, 4), 255, np.uint8)
    for x in range(16):
        k = 255 - int(26 * rs.rand()) - (20 if x in (0, 15) else 0)
        px[:, x, :3] = k
    px[:, 7:9, :3] = np.minimum(255, px[:, 7:9, :3].astype(int) + 12).astype(np.uint8)
    for i in range(5):
        x0, y0 = rs.randint(1, 14), rs.randint(1, 13)
        px[y0:y0 + 3, x0, :3] = 210
    os.makedirs(os.path.join(RES, 'textures/entity'), exist_ok=True)
    Image.fromarray(px, 'RGBA').save(os.path.join(RES, 'textures/entity', 'ice_prop.png'))
    os.makedirs(os.path.join(HERE, 'preview'), exist_ok=True)
    sheet.convert('RGB').save(os.path.join(HERE, 'preview', 'mob_fx.png'))
    print(total, 'particle textures;', 'tools/preview/mob_fx.png')


if __name__ == '__main__':
    main()
