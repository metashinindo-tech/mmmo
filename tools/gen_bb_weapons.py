"""Blockbench で組んだ武器の見た目(依頼者の指示 2026-12-07)。

草原(リーフェ平原)には落とし物の表(rpg/drops)が無いので、そこで落ちる武器は印の無い「基本」の見た目(gear_looks の base)。
その剣・槍・短剣・杖・弓を、箱の組み合わせ(tools/gen_gear3d.py)から Blockbench の立体へ置き換える。落ち着いた写実に、マイクラの画素らしさを少し残す。

流れ(手で直さない):
  1. python3 tools/gen_bb_weapons.py tex      … 素材の絵 tools/blockbench/weapons.png・bow.png と、弓の段の形 tools/blockbench/bow_stages.json
  2. Blockbench で tools/blockbench/weapons.js を流し(MW.make)、tools/blockbench/<武器>.obj・bow_<段>.obj と .bbmodel を書き出す
  3. python3 tools/gen_gear3d.py base          … build_look の最後で apply() が OBJ を手持ちの座標へ移し、base の模型を差し替える
     (杖の割り振りと models/item の overrides は gen_gear3d.apply_models。全部を流す時もここを通る)
"""
import json
import math
import os
import random
import sys

import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
BB = os.path.join(HERE, 'blockbench')
PREVIEW = os.path.join(HERE, 'preview')

# Blockbench の武器に置き換える見た目
LOOKS = ('base',)
# 見た目ごとに形を変える落とし物(エルダ大森林、依頼者の指示 2026-12-07「じゃあエルダからで」)。形は gen_gear3d の L.w のまま、
# Blockbench の MW.swordL / spearL / daggerL(tools/blockbench/weapons_look.js)で組む。杖は今の割り振り(Modular Staves など)のまま
LOOK_REGIONS = ('elda', 'calm', 'glacie', 'nocte')
# 弓の系統(依頼者 2026-12-08「弓の形もっとバリエーションないの」)。gen_gear3d.BOW_FAMILIES(long / recurve / composite)に足す作りの系統。
# 数値は gen_bow の LIMB・EAR・EAR_BEND(弦の長さを一定に解く)、作り(腕の幅・板・縛り・刃)は Blockbench の MW.BOW_STYLES
BB_BOW_NEW = {
    'flat': dict(LIMB=0.98, EAR=0.05, EAR_BEND=6.0),       # 平弓: 幅広で薄い一本木
    'reflex': dict(LIMB=0.62, EAR=0.40, EAR_BEND=70.0),    # 騎馬弓: 短い腕と大きく反る耳
    'war': dict(LIMB=0.90, EAR=0.18, EAR_BEND=24.0),       # 戦弓: 背に鋼の板、耳に刃
    'bone': dict(LIMB=0.82, EAR=0.20, EAR_BEND=30.0),      # 骨弓: 骨の腕を革紐で縛る
    # レイドの固有の弓(作りは MW.BOW_STYLES の raid_<ボス>)
    'raid_crater_dragon': dict(LIMB=0.90, EAR=0.18, EAR_BEND=24.0),
    'raid_star_ram': dict(LIMB=0.62, EAR=0.36, EAR_BEND=66.0),
    'raid_mask_owl': dict(LIMB=1.0, EAR=0.08, EAR_BEND=12.0),
    'raid_vessel_colossus': dict(LIMB=0.78, EAR=0.32, EAR_BEND=62.0),
    'raid_frost_wyvern': dict(LIMB=0.86, EAR=0.24, EAR_BEND=38.0),
    'raid_grudge_whale': dict(LIMB=0.82, EAR=0.20, EAR_BEND=30.0),
}
# 専用の形(依頼者の指示 2026-12-08「レイドと生産品は専用の形作ってみて」): 剣・槍・短剣は見た目ごとに 1 つ
# (tools/blockbench/weapons_unique.js の MW.unique → tools/blockbench/unique/<見た目>_<武器>.obj)。弓はレイドは固有の系統、生産品は L.bow
UNIQUE_KINDS = ('raid', 'craft')
# レイドの色の差し替え(素材の列 → gear3d の素材)と刃の芯の模様。ほかの列は gen_raid_gear.RAID の素材から
UNIQUE_RAID = {
    'crater_dragon': dict(bone='dragon_horn', core='ember_gold', accent='membrane_red', pattern='fire'),
    'star_ram': dict(bone='horn_gold', core='gem_star', accent='wool', linen='wool', pattern='glow'),
    'mask_owl': dict(bone='owl_cream', core='owl_cream', accent='owl_cream', crystal='gem_gold', pattern='feather'),
    'vessel_colossus': dict(bone='sandstone', core='gold', accent='jar_pale', pattern='gold'),
    'frost_wyvern': dict(bone='wyvern_white', core='gem_cyan', accent='gem_cyan', crystal='gem_cyan', pattern='ice'),
    'grudge_whale': dict(bone='whale_bone', core='gem_purple', accent='whale_hide', linen='rope', pattern='chitin'),
}
# 地域ごとに選ぶ系統(見た目の id から決める。gen_gear3d の L.bow の乱数の並びは変えない = 鎧の割り振りが動かない)
REGION_BOWS = {'elda': ['long', 'recurve', 'flat'], 'calm': ['composite', 'recurve', 'reflex'],
               'glacie': ['long', 'composite', 'war', 'bone'], 'nocte': ['recurve', 'long', 'reflex', 'bone']}
MOTIF_BOWS = {'bone': 'bone', 'soldier': 'war'}


def look_bow(L):
    """落とし物の見た目の弓の系統。"""
    if L.kind == 'raid':
        return 'raid_' + L.boss
    if L.kind == 'craft':
        return L.bow
    if L.motif in MOTIF_BOWS:
        return MOTIF_BOWS[L.motif]
    opts = REGION_BOWS.get(L.region)
    return random.Random(L.id + ':bow').choice(opts) if opts else L.bow


def bow_params(GG, fam):
    return dict(GG.BOW_FAMILIES.get(fam) or BB_BOW_NEW[fam])
STAFF_MODEL = 'mmmo:item/gear/%s_staff'   # gear_looks の杖(Iron's Spells の杖の代わり)

# ------------------------------------------------------------------ 素材の絵(128×128、16 幅の列が 1 素材)
# 落ち着いた写実(依頼者の決定 2026-12-07)。各素材 (暗, 基, 明, 際)。
MATERIALS = [
    ('steel', (88, 95, 104), (146, 153, 160), (192, 198, 203), (232, 235, 236)),       # 0 磨いた鋼(刃)
    ('darksteel', (30, 33, 39), (58, 63, 72), (98, 105, 116), (150, 156, 164)),        # 1 黒染めの鋼(鍔・柄頭)
    ('brass', (84, 62, 32), (146, 112, 58), (190, 156, 92), (228, 204, 146)),          # 2 古びた真鍮
    ('leather', (40, 24, 16), (78, 48, 30), (112, 76, 48), (140, 100, 66)),             # 3 焦茶の革巻き
    ('walnut', (54, 36, 22), (94, 64, 40), (128, 92, 60), (156, 118, 80)),              # 4 胡桃材
    ('ash', (112, 88, 60), (160, 132, 94), (190, 164, 124), (214, 194, 156)),           # 5 白木(梣)
    ('linen', (128, 114, 88), (180, 166, 134), (206, 194, 164), (226, 216, 190)),       # 6 麻紐
    ('crystal', (30, 52, 58), (70, 112, 116), (138, 184, 182), (206, 234, 230)),        # 7 煙水晶
]
COL = 16
SIZE = 128


def _mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def _ramp(m, x):
    """x: -1 暗 … 0 基 … 1 明 … 2 際。"""
    dark, base, light, edge = m[1:5]
    if x < 0:
        return _mix(base, dark, -x)
    if x < 1:
        return _mix(base, light, x)
    return _mix(light, edge, x - 1)


def _core_pattern(m, u, v, n, cloud):
    """刃の芯の模様(主題の意匠)。地はなめらか、模様は芯の真ん中の細い筋(u 7〜8)にだけ、刃の長さの向き(v)の律動で描く。
    10 以上 = 差し色(m[6])。m[5] が None(無地の芯)なら模様なし。"""
    motif = m[5]
    c = 1 - abs(u - 7.5) / 7.5
    base = 0.05 + c * 0.35 + cloud * 0.06 + n * 0.02
    if motif is None or u not in (7, 8):
        return base
    k = v % 10
    if motif == 'root':
        return 10.2 if k == 3 else (-0.5 if k in (0, 6) else base)
    if motif == 'web':
        return 1.3 if (v + u) % 4 == 0 else base
    if motif == 'water':
        return base + 0.6 * math.sin(v * 0.6)
    if motif == 'flower':
        return 10.4 if k == 5 else base
    if motif == 'fungus':
        return 10.3 if v % 7 == 0 else base
    if motif in ('crystal', 'salt'):
        return 1.3 if k in (0, 5) else base
    if motif in ('glow', 'spirit', 'fire', 'holy'):
        return 0.2 + v / SIZE * 1.6
    if motif == 'feather':
        return 1.0 if (u + v) % 3 == 0 else base
    if motif == 'fur':
        return base + (0.5 if v % 4 == 0 else 0)
    if motif == 'sand':            # 砂紋: ゆるい明暗の帯
        return base + 0.45 * math.sin(v * 0.35)
    if motif == 'chitin':          # 甲殻: 節ごとの暗い継ぎ目
        return -0.6 if v % 6 == 0 else base + 0.2
    if motif == 'gold':            # 金: 間をあけて光る粒
        return 1.6 if v % 8 == 4 else base
    if motif in ('bone', 'tomb'):  # 骨・墓: 差し色の細い節
        return 10.2 if v % 9 == 0 else base
    if motif == 'ice':             # 霜: 差し色の細い結晶が間をあけて
        return 10.3 if v % 11 in (0, 1) and (u + v) % 2 == 0 else base + 0.15
    if motif == 'miner':           # 鉱夫: 鋲の暗い点
        return -0.7 if v % 8 == 2 else base
    if motif == 'soldier':         # 兵: 打刻の明るい 2 本
        return 1.4 if v % 14 in (0, 2) else base
    if motif == 'caravan':         # 隊商: 撚り紐の斜め
        return base + (0.5 if (u + v) % 4 < 2 else 0)
    if motif == 'coffin':          # 棺: 暗い帯が 2 本ずつ
        return -0.5 if v % 12 in (0, 1) else base
    if motif == 'puppet':          # 人形: 差し色の縫い目
        return 10.2 if v % 5 == 0 and u == 7 else base
    if motif == 'ruin':            # 遺跡: 斜めのひび
        return -0.6 if (v * 3 + u) % 13 == 0 else base
    if motif == 'boat':            # 舟: 縄目
        return base + (0.45 if (v + u * 2) % 5 < 2 else 0)
    return 1.1 if k in (0, 2) else base   # 刻み


def _noise_rows(rng, n, smooth):
    """なめらかな 1 次元の揺らぎ(-1..1)。"""
    pts = [rng.uniform(-1, 1) for _ in range(n // smooth + 3)]
    out = []
    for i in range(n):
        f = i / smooth
        j = int(f)
        t = f - j
        t = t * t * (3 - 2 * t)
        out.append(pts[j] * (1 - t) + pts[j + 1] * t)
    return out


def paint(materials=None, seed=7):
    """素材の列を並べた絵(高さ SIZE、幅 = 16 × 素材の数)。tools/gen_bow.py も使う。"""
    materials = materials or MATERIALS
    rng = random.Random(seed)
    img = Image.new('RGBA', (COL * len(materials), SIZE), (0, 0, 0, 255))
    for k, m in enumerate(materials):
        name = m[0]
        x0 = k * COL
        cloud = _noise_rows(rng, SIZE, 9)
        streak = [rng.uniform(-1, 1) for _ in range(COL)]
        for v in range(SIZE):
            for u in range(COL):
                n = rng.uniform(-1, 1)
                if name == 'steel':
                    # u: 0-2 研いだ刃先(際)、3-6 刃の斜面(明)、7-12 平地(基)、13-15 樋(暗)
                    if u <= 2:
                        x = 1.55 - u * 0.25
                    elif u <= 6:
                        x = 0.75 - (u - 3) * 0.08
                    elif u <= 12:
                        x = 0.12
                    else:
                        x = -0.45
                    x += streak[u] * 0.08 + cloud[v] * 0.10 + n * 0.04 + (v / SIZE) * 0.15
                elif name == 'core':
                    x = _core_pattern(m, u, v, n, cloud[v])
                elif name in ('darksteel', 'brass', 'bone', 'accent', 'accent2'):
                    # u 方向は丸みの陰影(中央が明るい)。真鍮は窪みに緑青寄りの暗さ
                    c = 1 - abs(u - 7.5) / 7.5
                    x = -0.55 + c * 1.15 + cloud[v] * 0.12 + n * 0.06
                    if name == 'brass' and rng.random() < 0.05:
                        x -= 0.5
                elif name == 'leather':
                    # 斜めに巻いた革紐: 帯の継ぎ目が溝(暗)、帯の中央がふくらみ(明)
                    w = ((v + u // 2) % 3) / 3.0
                    x = (-1.0 if w < 0.3 else (0.5 if w > 0.6 else 0.0)) + n * 0.10
                elif name in ('walnut', 'ash'):
                    # 木目: 縦の筋を u ごとに揺らす
                    g = math.sin((u + cloud[v] * 2.2) * 1.7 + streak[u] * 1.5)
                    x = g * 0.32 + n * 0.08 + streak[u] * 0.12 - 0.05
                elif name == 'horn':
                    # 角(腹): 縦の淡い縞と半透明のむら
                    x = 0.2 + streak[u] * 0.25 + cloud[v] * 0.25 + n * 0.05
                elif name == 'lacquer':
                    # 漆(背): 深い色に柔らかな艶の帯
                    c = 1 - abs(u - 7.5) / 7.5
                    x = -0.35 + c * 0.9 + cloud[v] * 0.10 + n * 0.03
                elif name == 'feather':
                    # 矢羽: 斜めの羽枝と暗い横縞
                    x = 0.3 + 0.2 * math.sin((u * 1.5 - v * 1.0)) + (-0.9 if (v // 2) % 3 == 0 else 0) + n * 0.08
                elif name == 'linen':
                    # 撚った紐: 細い斜めの筋
                    x = 0.25 * math.sin((v * 2.0 + u) * 1.6) + n * 0.12
                else:  # crystal: v が上へ行くほど明るく、内側に筋
                    x = -0.6 + (v / SIZE) * 1.7 + math.sin(u * 0.9 + v * 0.15) * 0.18 + n * 0.06
                # マイクラの画素らしさ(依頼者の指示 2026-12-07): 色を半段ごとの段に丸め、1 画素ずつのむらを残す
                x = round((x + rng.uniform(-1, 1) * 0.16) * 2) / 2
                if name == 'core' and x >= 9:   # 意匠の差し色(主題の色)
                    img.putpixel((x0 + u, v), _ramp(m[6], x - 10) + (255,))
                    continue
                img.putpixel((x0 + u, v), _ramp(m, x) + (255,))
    return img


def material_uv(name):
    """weapons.js が使う: 素材ごとの u の範囲。"""
    k = [m[0] for m in MATERIALS].index(name)
    return k * COL, k * COL + COL


def _load_obj(path):
    vs, vts, tris = [], [], []
    with open(path, encoding='utf-8') as f:
        for line in f:
            t = line.split()
            if not t:
                continue
            if t[0] == 'v':
                vs.append([float(a) for a in t[1:4]])
            elif t[0] == 'vt':
                vts.append([float(a) for a in t[1:3]])
            elif t[0] == 'f':
                idx = [(int(a.split('/')[0]) - 1, int(a.split('/')[1]) - 1) for a in t[1:]]
                for k in range(1, len(idx) - 1):
                    tris.append((idx[0], idx[k], idx[k + 1]))
    return vs, vts, tris


def render(path, view, size=480, frame=(0, 0, 1, 1), materials=None, seed=7):
    """OBJ(手持ちの座標)を正射影で描く。view: 3×3 の回転(行 = 画面の右・上・手前)。frame: 写す範囲(ブロック)。"""
    import numpy as np
    vs, vts, tris = _load_obj(path)
    tex = np.asarray(paint(materials, seed).convert('RGB'), dtype=np.float32)
    TW = tex.shape[1]
    V = np.array(vs) - 0.5
    R = np.array(view, dtype=np.float64)
    P = V @ R.T
    x0, y0, x1, y1 = frame
    sc = size / max(x1 - x0, y1 - y0)
    sx = (P[:, 0] - x0) * sc
    sy = (y1 - P[:, 1]) * sc
    img = np.zeros((size, size, 3), dtype=np.float32)
    img[:] = (34, 36, 44)
    zb = np.full((size, size), -1e9)
    light = np.array([0.35, 0.75, 0.55])
    light /= np.linalg.norm(light)
    T = np.array(vts)
    for tri in tris:
        a, b, c = [i for i, _ in tri]
        ta, tb, tc = [j for _, j in tri]
        n = np.cross(P[b] - P[a], P[c] - P[a])
        ln = np.linalg.norm(n)
        if ln < 1e-12:
            continue
        n /= ln
        if n[2] < 0:
            n = -n
        shade = 0.45 + 0.65 * max(0.0, float(n @ light))
        xs, ys = np.array([sx[a], sx[b], sx[c]]), np.array([sy[a], sy[b], sy[c]])
        bx0, bx1 = max(int(xs.min()), 0), min(int(xs.max()) + 1, size - 1)
        by0, by1 = max(int(ys.min()), 0), min(int(ys.max()) + 1, size - 1)
        if bx1 < bx0 or by1 < by0:
            continue
        gx, gy = np.meshgrid(np.arange(bx0, bx1 + 1) + 0.5, np.arange(by0, by1 + 1) + 0.5)
        d = (ys[1] - ys[2]) * (xs[0] - xs[2]) + (xs[2] - xs[1]) * (ys[0] - ys[2])
        if abs(d) < 1e-9:
            continue
        w0 = ((ys[1] - ys[2]) * (gx - xs[2]) + (xs[2] - xs[1]) * (gy - ys[2])) / d
        w1 = ((ys[2] - ys[0]) * (gx - xs[2]) + (xs[0] - xs[2]) * (gy - ys[2])) / d
        w2 = 1 - w0 - w1
        m = (w0 >= -1e-6) & (w1 >= -1e-6) & (w2 >= -1e-6)
        if not m.any():
            continue
        z = w0 * P[a, 2] + w1 * P[b, 2] + w2 * P[c, 2]
        sub = zb[by0:by1 + 1, bx0:bx1 + 1]
        m &= z > sub
        if not m.any():
            continue
        u = w0 * T[ta, 0] + w1 * T[tb, 0] + w2 * T[tc, 0]
        v = w0 * T[ta, 1] + w1 * T[tb, 1] + w2 * T[tc, 1]
        px = np.clip((u * TW).astype(int), 0, TW - 1)
        py = np.clip(((1 - v) * SIZE).astype(int), 0, SIZE - 1)
        col = tex[py, px] * shade
        sub[m] = z[m]
        img[by0:by1 + 1, bx0:bx1 + 1][m] = col[m]
    return Image.fromarray(np.clip(img, 0, 255).astype('uint8'))


_MATS = {m[0]: m for m in MATERIALS}
BOW_MATERIALS = [
    _MATS['walnut'],                                                          # 握りの台・腕の横
    _MATS['leather'],                                                         # 握り革
    ('horn', (112, 76, 38), (178, 134, 78), (210, 172, 112), (234, 208, 160)),       # 腕の腹: 角
    ('lacquer', (36, 16, 14), (72, 32, 26), (112, 54, 42), (152, 92, 70)),           # 腕の背: 漆
    ('bone', (148, 134, 108), (204, 192, 166), (226, 218, 196), (242, 238, 224)),    # 耳・弦受け
    _MATS['linen'],                                                           # 弦
    _MATS['brass'],                                                           # 金具
    _MATS['steel'],                                                           # 矢じり
    _MATS['ash'],                                                             # 矢の柄
    ('feather', (58, 50, 44), (146, 136, 124), (192, 184, 172), (224, 218, 208)),    # 矢羽
    _MATS['darksteel'],                                                       # 筈・弦の巻き
]


_MATS_BONE = ('bone', (148, 134, 108), (204, 192, 166), (226, 218, 196), (242, 238, 224))
LOOK_MATERIALS_NEUTRAL = MATERIALS + [_MATS_BONE, ('accent', (60, 40, 30), (150, 70, 60), (190, 110, 90), (220, 160, 140)),
                                      ('accent2', (40, 60, 30), (90, 130, 60), (130, 170, 90), (180, 210, 140))]
LOOK_MATERIALS_NEUTRAL = LOOK_MATERIALS_NEUTRAL[:9] + [MATERIALS[1] + ('plain', MATERIALS[2]), LOOK_MATERIALS_NEUTRAL[9]]


# ------------------------------------------------------------------ 見た目ごとの色(tools/blockbench/weapons_look.js の素材の列)
LOOK_COLS = ['steel', 'darksteel', 'brass', 'leather', 'walnut', 'ash', 'linen', 'crystal', 'bone', 'core', 'accent']
MOTIF_ACCENT = {'root': ('bark', 'leaf'), 'fungus': ('cap_red', 'porcelain'), 'water': ('shell', 'coral'), 'flower': ('petal', 'gem_gold'),
                'feather': ('feather', 'rope'), 'fur': ('fur_grey', 'porcelain'), 'web': ('web', 'web'), 'miner': ('iron_black', 'iron_black')}


def _hls_ramp(name, rgb, sat=0.8, lift=0.0):
    """1 色 → (暗, 基, 明, 際)。彩度を少し落とす(落ち着いた写実)。"""
    import colorsys
    h, l, s = colorsys.rgb_to_hls(*[c / 255 for c in rgb])
    s *= sat
    l = min(0.85, l + lift)
    f = lambda ll, ss=s: tuple(int(round(c * 255)) for c in colorsys.hls_to_rgb(h, max(0.0, min(0.97, ll)), min(1.0, ss)))  # noqa: E731
    return (name, f(l * 0.42, s * 1.1), f(l), f(l * 1.22 + 0.06, s * 0.85), f(l * 1.45 + 0.16, s * 0.6))


def _blend(a, b, t):
    return (a[0],) + tuple(_mix(a[i], b[i], t) for i in range(1, 5))


GRIP_MAT = {'leather': 'leather', 'cloth': 'cloth', 'wood': 'wood', 'bone': 'porcelain', 'wire': 'metal2'}
CORE_MAT = {'plain': 'blade', 'fuller': 'metal2', 'twotone': 'trim', 'inlay': 'trim', 'glow': 'gem'}


def look_materials(GG, L):
    """見た目 L の素材の列(LOOK_COLS の並び)。形は共通(刃の型ごと)なので、見た目の違いはここ: 金属・飾り・握り・布・宝石の色と、刃の芯の色と模様。"""
    rgb = lambda m: GG.G.MATS[m][0]  # noqa: E731
    steel = _blend(_MATS['steel'], _hls_ramp('steel', rgb(L.blade), 0.6), 0.0 if L.blade == 'steel' else 0.35)
    acc = MOTIF_ACCENT.get(L.motif, (L.gem, L.trim))
    g = GRIP_MAT[L.w['sgrip']]
    grip = _hls_ramp('leather', rgb(getattr(L, g) if g != 'porcelain' else g), 0.8)
    c = CORE_MAT[L.w['score']]
    core = steel if c == 'blade' else _hls_ramp('core', rgb(getattr(L, c)), 0.75 if c != 'gem' else 0.85)
    core = ('core',) + tuple(core[1:5]) + (None if L.w['score'] == 'plain' else L.motif, _hls_ramp('accent', rgb(acc[0] if L.motif in MOTIF_ACCENT else L.gem), 0.85))
    return [steel, _hls_ramp('darksteel', rgb(L.metal2), 0.55, -0.12), _hls_ramp('brass', rgb(L.trim), 0.75),
            grip, _hls_ramp('walnut', rgb(L.wood), 0.75, -0.2), _hls_ramp('ash', rgb(L.wood), 0.75),
            _hls_ramp('linen', rgb(L.cloth), 0.8), _hls_ramp('crystal', rgb(L.gem), 0.75), _MATS_BONE,
            core, _hls_ramp('accent', rgb(acc[0]), 0.8)]


def look_bow_materials(GG, L):
    rgb = lambda m: GG.G.MATS[m][0]  # noqa: E731
    out = []
    for m in BOW_MATERIALS:
        n = m[0]
        if n == 'walnut':
            m = _hls_ramp(n, rgb(L.wood), 0.75, -0.2)
        elif n == 'leather':
            m = _hls_ramp(n, rgb(L.leather), 0.8)
        elif n == 'lacquer':
            m = _hls_ramp(n, rgb(L.leather2), 0.7, -0.08)
        elif n == 'brass':
            m = _hls_ramp(n, rgb(L.trim), 0.75)
        elif n == 'steel':
            m = _blend(_MATS['steel'], _hls_ramp(n, rgb(L.blade), 0.6), 0.0 if L.blade == 'steel' else 0.35)
        elif n == 'feather':
            m = _hls_ramp(n, rgb(L.cloth), 0.6)
        out.append(m)
    return out


def look_ids(GG):
    return [L.id for L in GG.looks() if L.kind == 'drop' and L.region in LOOK_REGIONS]


def unique_ids(GG):
    return [L.id for L in GG.looks() if L.kind in UNIQUE_KINDS]


def unique_materials(GG, L):
    """レイド・生産品の素材の列。生産品は look_materials のまま、レイドは UNIQUE_RAID で差し替える。"""
    cols = look_materials(GG, L)
    if L.kind != 'raid':
        return cols
    rgb = lambda m: GG.G.MATS[m][0]  # noqa: E731
    U = UNIQUE_RAID[L.boss]
    acc = _hls_ramp('accent', rgb(U['accent']), 0.85)
    out = []
    for c in cols:
        n = c[0]
        if n == 'core':
            r = _hls_ramp('core', rgb(U['core']), 0.85)
            c = ('core',) + tuple(r[1:5]) + (U['pattern'], acc)
        elif n in U:
            c = _hls_ramp(n, rgb(U[n]), 0.8)
        out.append(c)
    return out


def shape_of(L, kind):
    """見た目 L の武器の形: (Blockbench の OBJ, 資産のフォルダ, 名前)。"""
    if L.kind in UNIQUE_KINDS:
        name = '%s_%s' % (L.id, kind)
        return 'unique/%s.obj' % name, 'bb_unique', name
    name = '%s_%s' % (kind, L.w[kind])
    return 'shapes/%s.obj' % name, 'bb_shape', name


def write_look_params(GG):
    """tools/blockbench/looks.json: 見た目ごとの形(MW.swordL などへ渡す)と弓の系統。tools/blockbench/weapons_look.png(Blockbench の下絵)。"""
    out = {}
    for L in GG.looks():
        if L.kind == 'drop' and L.region in LOOK_REGIONS:
            w = dict(L.w)
            w['motif'] = L.motif
            out[L.id] = {'w': w, 'bow': look_bow(L)}
    with open(os.path.join(BB, 'looks.json'), 'w', encoding='utf-8', newline='\n') as f:
        json.dump(out, f, indent=1, ensure_ascii=False)
        f.write('\n')
    uniq = {}
    for L in GG.looks():
        if L.kind in UNIQUE_KINDS:
            uniq[L.id] = {'w': dict(L.w), 'bow': look_bow(L)}
    with open(os.path.join(BB, 'looks_unique.json'), 'w', encoding='utf-8', newline='\n') as f:
        json.dump(uniq, f, indent=1, ensure_ascii=False)
        f.write('\n')
    out = dict(out, **uniq)
    paint(LOOK_MATERIALS_NEUTRAL).save(os.path.join(BB, 'weapons_look.png'))
    import gen_bow
    keep = {k: getattr(gen_bow, k) for k in ('LIMB', 'EAR', 'EAR_BEND')}
    for fam in sorted({v['bow'] for v in out.values()}):
        for k, v in bow_params(GG, fam).items():
            setattr(gen_bow, k, v)
        with open(os.path.join(BB, 'bow_stages_%s.json' % fam), 'w', encoding='utf-8', newline='\n') as f:
            json.dump(stage_data(gen_bow, fam if fam in BB_BOW_NEW else 'base'), f, indent=1)
            f.write('\n')
    for k, v in keep.items():
        setattr(gen_bow, k, v)
    return out


def write_textures():
    os.makedirs(BB, exist_ok=True)
    paint().save(os.path.join(BB, 'weapons.png'))
    paint(BOW_MATERIALS, seed=11).save(os.path.join(BB, 'bow.png'))
    import gen_bow
    with open(os.path.join(BB, 'bow_stages.json'), 'w', encoding='utf-8', newline='\n') as f:
        json.dump(stage_data(gen_bow), f, indent=1)
        f.write('\n')


def stage_data(gb, style='base'):
    """段ごとの形(弓の平面、ブロック)。Blockbench の MW.bow が読む。style: 作りの系統(MW.BOW_STYLES)。"""
    k0, length = gb.solve_brace()
    r = lambda p: [round(float(x), 5) for x in p]
    out = {'style': style, 'grip': gb.GRIP, 'draw': gb.DRAW, 'arrow_over': gb.ARROW_OVER, 'arrow_side': gb.ARROW_SIDE,
           'mats': [m[0] for m in BOW_MATERIALS], 'w': 16 * len(BOW_MATERIALS), 'stages': {}}
    for name, (nock, arrow) in gb.STAGES.items():
        k = gb.solve(nock, length)
        pts, tans = gb.limb_curve(k)
        ear, d = gb.ear_line(k)
        out['stages'][name] = {'nock': nock, 'arrow': arrow, 'k': round(k, 5), 'limb': [r(p) for p in pts], 'tan': [r(t) for t in tans],
                               'ear': [r(p) for p in ear], 'ear_dir': r(d), 'string': [r(p) for p in gb.string_path(k, nock)]}
    return out


# ------------------------------------------------------------------ 手持ちの座標へ(tools/gen_gear3d.py の決まりと同じ)
def _read_obj(path):
    vs, vns, rest = [], [], []
    with open(path, encoding='utf-8') as f:
        for line in f:
            t = line.split()
            if not t or t[0] in ('#', 'mtllib'):
                continue
            if t[0] == 'v':
                vs.append([float(a) * 16 for a in t[1:4]])     # Blockbench は 1 ブロック = 1 → 画素へ
            elif t[0] == 'vn':
                vns.append([float(a) for a in t[1:4]])
            elif t[0] == 'vt':     # 5 桁(絵は 2048 画素まで。1 画素の 1/100 より細かい桁は要らない。2026-12-08 容量の削減)
                rest.append('vt %.5f %.5f' % (float(t[1]), float(t[2])))
            elif t[0] in ('f', 'o'):
                rest.append(line.strip())
    return vs, vns, rest


def _write_obj(path, vs, vns, rest, mtl, src):
    out = ['# tools/gen_bb_weapons.py が tools/blockbench/%s(Blockbench)から書く。手で直さない' % src, 'mtllib ' + mtl, 'usemtl weapon']
    out += ['v %.5f %.5f %.5f' % tuple(p) for p in vs]
    out += ['vn %.4f %.4f %.4f' % tuple(n) for n in vns]
    out += [r for r in rest]
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(out) + '\n')
    return sum(1 for r in rest if r.startswith('f '))


def weapon_obj(GG, kind, src, dst):
    """剣・槍・短剣: gen_gear3d.weapon_transform と同じ置き方(全長を WEAPON_SPAN の対角へ縮める。幅は対角に直交、厚みは Z)。
    杖: staff_transform と同じ(縦、y -15〜30、真ん中 x = z = 8)。"""
    vs, vns, rest = _read_obj(os.path.join(BB, src))
    ys = [p[1] for p in vs]
    y0, y1 = min(ys), max(ys)
    if kind == 'staff':
        s = 45.0 / (y1 - y0)
        P = [np.array([8.0 + p[0] * s, -15.0 + (p[1] - y0) * s, 8.0 + p[2] * s]) / 16.0 for p in vs]
        N = vns
    else:
        (sx, sy), (ex, ey) = GG.WEAPON_SPAN[kind]
        length = math.hypot(ex - sx, ey - sy)
        s = length / (y1 - y0)
        ax = np.array([ex - sx, ey - sy, 0.0]) / length
        wx = np.array([ax[1], -ax[0], 0.0])
        zz = np.array([0, 0, 1.0])
        P = [(np.array([sx, sy, 8.0]) + ax * (p[1] - y0) * s + wx * p[0] * s + zz * p[2] * s) / 16.0 for p in vs]
        N = [wx * n[0] + ax * n[1] + zz * n[2] for n in vns]
        # 曲がった刃(コペシュなど)が 1 ブロックの枠からはみ出す時だけ、縮めて枠の真ん中へ寄せる
        A = np.array(P)
        lo, hi = A[:, :2].min(0), A[:, :2].max(0)
        if lo.min() < 0.01 or hi.max() > 0.99:
            f = min(1.0, 0.98 / float((hi - lo).max()))
            c = (lo + hi) / 2
            A[:, :2] = (A[:, :2] - c) * f + 0.5
            P = list(A)
    return _write_obj(dst, P, N, rest, 'bb_weapon.mtl', src)


def bow_obj(gb, stage, dst):
    """弓: Blockbench の (X, Y, Z) = 16 × (f, u, -s) → tools/gen_bow.py の to_model。"""
    vs, vns, rest = _read_obj(os.path.join(BB, 'bow_%s.obj' % stage))
    P = [gb.to_model(np.array([p[1] / 16, p[0] / 16, -p[2] / 16])) for p in vs]
    N = [n[1] * gb.U + n[0] * gb.F - n[2] * gb.S for n in vns]
    return _write_obj(dst, P, N, rest, 'bb_bow.mtl', 'bow_%s.obj' % stage)


# 装備の OBJ の読み込み手(描く時に初めて焼く。src/main/java/com/mmmo/client/model/LazyObj。書き方は neoforge:obj と同じ)
LOADER = 'mmmo:lazy_obj'


def _obj_json(GG, model, tex, display):
    return {'loader': LOADER, 'model': model, 'flip_v': True, 'automatic_culling': False, 'shade_quads': True, 'gui_light': 'front',
            'textures': {'weapon': tex, 'particle': tex}, 'display': display}


def apply(GG, L):
    """gen_gear3d.build_look の最後: 見た目 L の剣・槍・短剣・杖・弓の模型を Blockbench の物へ差し替える。"""
    if (L.kind == 'drop' and L.region in LOOK_REGIONS) or L.kind in UNIQUE_KINDS:
        return apply_look(GG, L)
    if L.id not in LOOKS:
        return
    import gen_bow
    tex_dir = os.path.join(ASSETS, 'textures/item/gear')
    os.makedirs(tex_dir, exist_ok=True)
    paint().save(os.path.join(tex_dir, L.id + '_bbw.png'))
    paint(BOW_MATERIALS, seed=11).save(os.path.join(tex_dir, L.id + '_bbw_bow.png'))
    folder = os.path.join(ASSETS, 'models/item/gear', L.id)
    for name in ('bb_weapon.mtl', 'bb_bow.mtl'):
        with open(os.path.join(folder, name), 'w', encoding='utf-8', newline='\n') as f:
            f.write('# tools/gen_bb_weapons.py が書く\nnewmtl weapon\nKd 1.0 1.0 1.0\nmap_Kd #weapon\n')
    mdir = os.path.join(ASSETS, 'models/item/gear')
    tex = 'mmmo:item/gear/%s_bbw' % L.id
    for kind in ('sword', 'spear', 'dagger', 'staff'):
        faces = weapon_obj(GG, kind, kind + '.obj', os.path.join(folder, 'bb_%s.obj' % kind))
        GG.dump(os.path.join(mdir, '%s_%s.json' % (L.id, kind)),
                _obj_json(GG, 'mmmo:models/item/gear/%s/bb_%s.obj' % (L.id, kind), tex, GG.DISPLAY[kind]))
        print('bb', L.id, kind, faces)
    # 弓: 段ごと(持ち物の欄などの縮め方は gen_gear3d.bow_models と同じ)
    import gen_items
    display = dict(gen_items.DISPLAYS['bow'])
    display.update({'gui': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [0.5, 0.5, 0.5]},
                    'ground': {'translation': [0, 2, 0], 'scale': [0.3, 0.3, 0.3]},
                    'fixed': {'rotation': [0, 0, 0], 'scale': [0.6, 0.6, 0.6]}})
    for stage in gen_bow.STAGES:
        faces = bow_obj(gen_bow, stage, os.path.join(folder, 'bb_bow_%s.obj' % stage))
        GG.dump(os.path.join(mdir, '%s_bow_%s.json' % (L.id, stage)),
                _obj_json(GG, 'mmmo:models/item/gear/%s/bb_bow_%s.obj' % (L.id, stage), 'mmmo:item/gear/%s_bbw_bow' % L.id, display))
    print('bb', L.id, 'bow', len(gen_bow.STAGES))
    print(preview(L.id))


def _hand(GG, path, obj):
    """今のモデルが separate_transforms(アイテム欄だけ別の立体、tools/gen_gear_icons.py)なら手持ちの側だけを替える。"""
    try:
        with open(path, encoding='utf-8') as f:
            cur = json.load(f)
    except (OSError, ValueError):
        cur = None
    if cur and cur.get('loader') == 'neoforge:separate_transforms':
        cur['base'] = obj
        return cur
    return obj


def apply_look(GG, L):
    """落とし物の見た目 L: 剣・槍・短剣は見た目ごとの立体(tools/blockbench/looks/<見た目>_<武器>.obj)、弓は系統ごとの立体を色だけ替えて使う。"""
    import gen_bow
    import gen_items
    tex_dir = os.path.join(ASSETS, 'textures/item/gear')
    paint(unique_materials(GG, L), seed=7).save(os.path.join(tex_dir, L.id + '_bbw.png'))
    paint(look_bow_materials(GG, L), seed=11).save(os.path.join(tex_dir, L.id + '_bbw_bow.png'))
    mdir = os.path.join(ASSETS, 'models/item/gear')
    tex = 'mmmo:item/gear/%s_bbw' % L.id
    for kind in ('sword', 'spear', 'dagger'):
        src, folder, shape = shape_of(L, kind)
        sdir = os.path.join(mdir, folder)
        os.makedirs(sdir, exist_ok=True)
        with open(os.path.join(sdir, 'bb_weapon.mtl'), 'w', encoding='utf-8', newline='\n') as f:
            f.write('# tools/gen_bb_weapons.py が書く\nnewmtl weapon\nKd 1.0 1.0 1.0\nmap_Kd #weapon\n')
        weapon_obj(GG, kind, src, os.path.join(sdir, shape + '.obj'))
        path = os.path.join(mdir, '%s_%s.json' % (L.id, kind))
        GG.dump(path, _hand(GG, path, _obj_json(GG, 'mmmo:models/item/gear/%s/%s.obj' % (folder, shape), tex, GG.DISPLAY[kind])))
        print('bb', L.id, kind, shape)
    # 弓: 系統(long / recurve …)ごとの立体を 1 つだけ書き、見た目は絵だけ替える
    fam = look_bow(L)
    bfolder = os.path.join(mdir, 'bb_bow', fam)
    os.makedirs(bfolder, exist_ok=True)
    with open(os.path.join(bfolder, 'bb_bow.mtl'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('# tools/gen_bb_weapons.py が書く\nnewmtl weapon\nKd 1.0 1.0 1.0\nmap_Kd #weapon\n')
    keep = {k: getattr(gen_bow, k) for k in ('LIMB', 'EAR', 'EAR_BEND')}
    for k, v in bow_params(GG, fam).items():
        setattr(gen_bow, k, v)
    display = dict(gen_items.DISPLAYS['bow'])
    display.update({'gui': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [0.5, 0.5, 0.5]},
                    'ground': {'translation': [0, 2, 0], 'scale': [0.3, 0.3, 0.3]},
                    'fixed': {'rotation': [0, 0, 0], 'scale': [0.6, 0.6, 0.6]}})
    for stage in gen_bow.STAGES:
        dst = os.path.join(bfolder, '%s.obj' % stage)
        _bow_obj_src(gen_bow, 'bow_%s_%s.obj' % (fam, stage), dst)
        path = os.path.join(mdir, '%s_bow_%s.json' % (L.id, stage))
        GG.dump(path, _hand(GG, path, _obj_json(GG, 'mmmo:models/item/gear/bb_bow/%s/%s.obj' % (fam, stage), 'mmmo:item/gear/%s_bbw_bow' % L.id, display)))
    for k, v in keep.items():
        setattr(gen_bow, k, v)
    print('bb', L.id, 'bow', fam)


def _bow_obj_src(gb, src, dst):
    vs, vns, rest = _read_obj(os.path.join(BB, src))
    P = [gb.to_model(np.array([p[1] / 16, p[0] / 16, -p[2] / 16])) for p in vs]
    N = [n[1] * gb.U + n[0] * gb.F - n[2] * gb.S for n in vns]
    return _write_obj(dst, P, N, rest, 'bb_bow.mtl', src)


def preview(look):
    """tools/preview/bb_weapons_<見た目>.png: 上 = 持ち物の欄の向き(剣・槍・短剣)・杖・弓(張った時と引き切った時)。"""
    folder = os.path.join(ASSETS, 'models/item/gear', look)
    cells = []
    for kind in ('sword', 'spear', 'dagger'):
        cells.append(render(os.path.join(folder, 'bb_%s.obj' % kind), np.eye(3), 300, (-0.5, -0.5, 0.5, 0.5)))
    cells.append(render(os.path.join(folder, 'bb_staff.obj'), np.eye(3), 300, (-1.5, -1.5, 1.5, 1.5)))
    for st in ('rest', 'pull_4'):
        cells.append(render(os.path.join(folder, 'bb_bow_%s.obj' % st), np.eye(3), 300, (-1.05, -1.05, 1.05, 1.05), BOW_MATERIALS, 11))
    sheet = Image.new('RGB', (300 * len(cells), 300))
    for i, c in enumerate(cells):
        sheet.paste(c, (300 * i, 0))
    os.makedirs(PREVIEW, exist_ok=True)
    out = os.path.join(PREVIEW, 'bb_weapons_%s.png' % look)
    sheet.save(out)
    return out


if __name__ == '__main__':
    if sys.argv[1:] == ['looks']:
        sys.path.insert(0, HERE)
        import gen_gear3d
        print(len(write_look_params(gen_gear3d)), 'looks')
    if sys.argv[1:] == ['tex']:
        sys.path.insert(0, HERE)
        write_textures()
        print('tex')


def preview_looks(GG, ids=None, name='bb_weapons_elda'):
    """tools/preview/<name>.png: 見た目ごとの 1 行(剣・槍・短剣・弓の張った時)。変換は一時の場所へ(資産は書かない)。"""
    import tempfile
    import gen_bow
    looks = {L.id: L for L in GG.looks()}
    ids = ids or look_ids(GG)
    tmp = tempfile.mkdtemp()
    rows = []
    for i in ids:
        L = looks[i]
        mats = unique_materials(GG, L)
        cells = []
        for kind in ('sword', 'spear', 'dagger'):
            dst = os.path.join(tmp, '%s_%s.obj' % (i, kind))
            weapon_obj(GG, kind, shape_of(L, kind)[0], dst)
            cells.append(render(dst, np.eye(3), 240, (-0.5, -0.5, 0.5, 0.5), mats, 7))
        keep = {k: getattr(gen_bow, k) for k in ('LIMB', 'EAR', 'EAR_BEND')}
        fam = look_bow(L)
        for k, v in bow_params(GG, fam).items():
            setattr(gen_bow, k, v)
        dst = os.path.join(tmp, '%s_bow.obj' % i)
        _bow_obj_src(gen_bow, 'bow_%s_rest.obj' % fam, dst) if os.path.exists(os.path.join(BB, 'bow_%s_rest.obj' % fam)) else None
        for k, v in keep.items():
            setattr(gen_bow, k, v)
        if os.path.exists(dst):
            cells.append(render(dst, np.eye(3), 240, (-1.05, -1.05, 1.05, 1.05), look_bow_materials(GG, L), 11))
        row = Image.new('RGB', (240 * 4 + 200, 240), (34, 36, 44))
        for k, c in enumerate(cells):
            row.paste(c, (200 + 240 * k, 0))
        ImageDraw.Draw(row).text((8, 110), i, fill=(220, 220, 220))
        rows.append(row)
    sheet = Image.new('RGB', (rows[0].width, 240 * len(rows)))
    for k, r in enumerate(rows):
        sheet.paste(r, (0, 240 * k))
    os.makedirs(PREVIEW, exist_ok=True)
    out = os.path.join(PREVIEW, name + '.png')
    sheet.save(out)
    return out
