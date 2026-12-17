"""打撃の粒子の絵(閃光・衝撃の輪・火花・斬撃の筋)と、死に際の灰の絵、particles/*.json を作る。python3 tools/gen_hit_fx.py

絵は白で描く。色(属性)は client/fx/HitParticle が掛ける。コマは絵の番号順に寿命へ割り当てられる。
出力: assets/mmmo/textures/particle/hit_*.png・ash_*.png、assets/mmmo/particles/*.json、tools/preview/hit_fx.png
"""
import json
import math
import os

import numpy as np
from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src/main/resources/assets/mmmo')
N = 32  # 1 コマの大きさ(画素)


def grid():
    y, x = np.mgrid[0:N, 0:N]
    cx = (N - 1) / 2
    dx, dy = (x - cx) / cx, (y - cx) / cx
    return dx, dy, np.hypot(dx, dy), np.arctan2(dy, dx)


def to_img(a):
    """a: 0〜1 の明るさ → 白の RGBA(不透明度 = 明るさ)。"""
    a = np.clip(a, 0, 1)
    px = np.zeros((N, N, 4), np.uint8)
    px[..., :3] = 255
    px[..., 3] = (a * 255).astype(np.uint8)
    return Image.fromarray(px, 'RGBA')


def flash(k):
    """閃光: 芯の光と十字の光条。k = 0(出始め)〜1(消え際)。光条が先に伸び、芯が後から縮む。"""
    dx, dy, r, th = grid()
    core = np.exp(-(r / (0.34 * (1 - 0.55 * k))) ** 2)
    length = 0.55 + 0.45 * min(1.0, k * 2.2)
    width = 0.085 * (1 - 0.6 * k)
    ray = 0
    for ang in (0.0, math.pi / 2, math.pi / 4, -math.pi / 4):
        c, s = math.cos(ang), math.sin(ang)
        along, across = dx * c + dy * s, -dx * s + dy * c
        gain = 1.0 if ang in (0.0, math.pi / 2) else 0.45
        ray = ray + gain * np.exp(-(across / width) ** 2) * np.clip(1 - np.abs(along) / length, 0, 1) ** 1.5
    return to_img((core * 1.2 + ray) * (1 - 0.35 * k))


def ring(k):
    """衝撃の輪: 細い輪が広がりながら薄くなる。"""
    dx, dy, r, th = grid()
    rad = 0.22 + 0.7 * k ** 0.6
    w = 0.10 * (1 - 0.6 * k) + 0.02
    return to_img(np.exp(-((r - rad) / w) ** 2) * (1 - k) ** 0.8 * 1.15)


def spark(v):
    """火花: 進む向き(上)へ尾を引く細い筋。v = 形の違い。"""
    dx, dy, r, th = grid()
    w = 0.07 + 0.03 * v
    head = np.exp(-((dx / (w * 1.6)) ** 2 + ((dy + 0.55) / 0.16) ** 2))
    tail = np.exp(-(dx / w) ** 2) * np.clip((dy + 0.75) / 1.6, 0, 1) * np.clip((0.95 - dy) / 0.4, 0, 1)
    return to_img(head * 1.2 + tail * (0.75 - 0.2 * v))


def slash(k):
    """斬撃の筋: 横いっぱいの細い弧。k = 0(走った瞬間)〜1(消え際)。走った直後が一番太く明るく、端から細って消える。"""
    dx, dy, r, th = grid()
    center = 0.16 * dx ** 2 - 0.08
    w = 0.075 * (1 - 0.75 * k) + 0.012
    reach = 0.98 - 0.35 * k
    along = np.clip(1 - np.abs(dx) / reach, 0, 1) ** (0.6 + 0.8 * k)
    line = np.exp(-((dy - center) / w) ** 2) * along
    glow = np.exp(-((dy - center) / (w * 3.2)) ** 2) * along * 0.35
    return to_img((line * 1.25 + glow) * (1 - 0.55 * k))


def ash_smoke(v):
    """灰の煙: 縁がむらになった柔らかい塊(Modular Staves の煙の絵と同じ式)。v = むらの向きの違い。"""
    dx, dy, r, th = grid()
    return to_img(150 / 255 * np.clip(1 - r, 0, 1) ** 1.2 * (0.7 + 0.3 * np.sin(th * 5 + r * 6 + v * 2.1)) * 1.25)


def ash_mote():
    """舞う灰の粒: 芯のある小さな点。"""
    dx, dy, r, th = grid()
    return to_img(np.clip(1 - r * 2.2, 0, 1) ** 1.5 + 0.35 * np.exp(-(r / 0.5) ** 2))


def ash_stain():
    """地面に残る灰の跡: むらのある丸い染み。"""
    dx, dy, r, th = grid()
    edge = 0.82 + 0.1 * np.sin(th * 3 + 0.7) + 0.06 * np.sin(th * 7 + 2.0)
    return to_img(0.75 * np.clip((edge - r) / 0.3, 0, 1) ** 0.8 * (0.8 + 0.2 * np.sin(dx * 9) * np.sin(dy * 7)))


SETS = {
    'hit_flash': [flash(k) for k in (0.0, 0.3, 0.6, 0.9)],
    'hit_ring': [ring(k) for k in (0.0, 0.2, 0.4, 0.6, 0.8, 0.95)],
    'hit_spark': [spark(v) for v in (0, 1)],
    'hit_slash': [slash(k) for k in (0.0, 0.2, 0.45, 0.7, 0.9)],
    # 死に際の灰(client/fx/AshParticle。色は足元のブロックの色を掛ける)
    'ash_smoke': [ash_smoke(v) for v in (0, 1, 2)],
    'ash_mote': [ash_mote()],
    'ash_stain': [ash_stain()],
}


def main():
    os.makedirs(os.path.join(RES, 'textures/particle'), exist_ok=True)
    os.makedirs(os.path.join(RES, 'particles'), exist_ok=True)
    total = sum(len(v) for v in SETS.values())
    sheet = Image.new('RGBA', (N * 4 * 6 + 8, N * 4 * len(SETS) + 8), (24, 26, 34, 255))
    for row, (name, frames) in enumerate(SETS.items()):
        for i, im in enumerate(frames):
            im.save(os.path.join(RES, 'textures/particle', '%s_%d.png' % (name, i)))
            big = im.resize((N * 4, N * 4), Image.NEAREST)
            sheet.alpha_composite(big, (4 + i * N * 4, 4 + row * N * 4))
        with open(os.path.join(RES, 'particles', name + '.json'), 'w') as f:
            json.dump({'textures': ['mmmo:%s_%d' % (name, i) for i in range(len(frames))]}, f, indent=2)
            f.write('\n')
    os.makedirs(os.path.join(HERE, 'preview'), exist_ok=True)
    sheet.convert('RGB').save(os.path.join(HERE, 'preview', 'hit_fx.png'))
    print(total, 'particle textures;', 'tools/preview/hit_fx.png')


if __name__ == '__main__':
    main()
