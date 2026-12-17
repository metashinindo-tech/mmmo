"""首なしの槍騎士 3 体の馬(依頼者の決定 2026-12-08: 形と動きは dark_horse、絵は 4 種の毛色)。python3 tools/gen_knight_steed.py
元: tools/knight_steed/dark_horse.{geo.json,animation.json,png}(Blockbench で作った馬)。
灰色の所(毛・鎧)を明るさの順で各毛色の段階へ置き換え、青緑に光る所(目・宝石)は毛色ごとの光の色にする。鞍・手綱・布はそのまま。
  ash    = 冥馬(灰の槍騎士): 黒い体、青く光る目
  mist   = 霧の馬(霧の葬送騎士): 骨の白の体、青緑に光る目
  sand   = 砂の馬(荒野の遍歴騎士): 砂の体、光らない琥珀の目
  spirit = 冥馬の霊(灰の槍騎士の第二形態): 青い体が全部光る
動きの名前は KnightSteed の StandIdle・Walk・Trot(歩きと同じ)・Gallop に付け替える。
書く物: assets/mmmo/geo/entity/knight_steed.geo.json、animations/entity/knight_steed.animation.json、
        textures/entity/knight_steed/<名前>.png と <名前>_glowmask.png。
"""
import colorsys
import json
import os

import numpy as np
from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
SRC = os.path.join(ROOT, 'tools/knight_steed')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
OUT = os.path.join(ASSETS, 'textures/entity/knight_steed')

# 毛色の段階(暗い → 明るい。2026-11-25 版の馬の絵から取った色)
GRAD = {
    'ash': [(14, 14, 21), (19, 19, 28), (24, 24, 34), (27, 27, 38), (29, 30, 41), (32, 33, 44), (34, 35, 47), (36, 37, 49), (38, 39, 52), (39, 40, 54), (39, 41, 54), (40, 41, 55), (40, 42, 55), (41, 42, 56), (41, 43, 57), (42, 43, 57), (42, 44, 58), (43, 44, 59), (43, 45, 59), (44, 45, 60), (44, 46, 60), (47, 48, 64), (50, 52, 68), (54, 56, 73)],
    'mist': [(73, 91, 53), (136, 148, 138), (150, 161, 150), (159, 170, 159), (166, 176, 164), (171, 180, 169), (177, 186, 174), (181, 190, 178), (184, 193, 181), (189, 197, 185), (190, 198, 186), (191, 199, 186), (192, 200, 187), (192, 201, 188), (193, 201, 189), (194, 202, 190), (195, 203, 190), (196, 204, 191), (197, 205, 192), (198, 206, 193), (199, 207, 194), (203, 211, 198), (209, 216, 203), (217, 224, 210)],
    'sand': [(152, 114, 70), (164, 127, 80), (174, 137, 88), (180, 144, 94), (169, 154, 117), (190, 155, 103), (194, 159, 106), (197, 162, 108), (200, 166, 111), (202, 168, 113), (203, 169, 114), (204, 170, 115), (205, 171, 115), (206, 172, 116), (207, 173, 117), (208, 174, 118), (209, 175, 119), (210, 176, 119), (211, 177, 120), (212, 178, 121), (216, 183, 125), (222, 189, 130), (230, 198, 137), (255, 232, 170)],
    'spirit': [(51, 103, 178), (63, 116, 187), (74, 129, 196), (81, 137, 202), (88, 145, 207), (95, 152, 212), (99, 157, 216), (104, 163, 219), (107, 166, 222), (108, 168, 223), (109, 169, 223), (110, 170, 224), (112, 172, 225), (113, 173, 226), (114, 174, 227), (115, 176, 228), (117, 177, 229), (118, 178, 230), (119, 180, 231), (151, 178, 193), (128, 190, 238), (135, 198, 243), (143, 207, 250), (255, 255, 255)],
}
GLOW = {'ash': (90, 165, 240), 'mist': (110, 220, 190), 'sand': None, 'spirit': (140, 200, 245)}
AMBER = (170, 130, 70)
ANIMS = {'StandIdle': 'idle', 'Walk': 'walk', 'Trot': 'walk', 'Gallop': 'gallop'}


def textures():
    # 今の絵が有る時は書き直さない(--force で作り直す)。同じ明るさの画素の順(下の argsort)が環境ごとに変わり、
    # 走らせるたびに毛並みの細かい模様が入っている絵と変わっていた(2026-12-09: 生成元のずれ)
    import sys
    if '--force' not in sys.argv and all(os.path.exists(os.path.join(OUT, n + s + '.png')) for n in GRAD for s in ('', '_glowmask')):
        print('knight_steed: 絵は今の物のまま(作り直すなら --force)')
        return
    src = np.asarray(Image.open(os.path.join(SRC, 'dark_horse.png')).convert('RGBA')).astype(float)
    rgb = src[..., :3] / 255
    hsv = np.array([[colorsys.rgb_to_hsv(*p) for p in row] for row in rgb])
    H, S, V = hsv[..., 0], hsv[..., 1], hsv[..., 2]
    op = src[..., 3] > 0
    glowsrc = op & (H > 0.42) & (H < 0.6) & (S > 0.35) & (V > 0.5)
    grey = op & (S < 0.28) & ~glowsrc
    lum = rgb @ [0.3, 0.59, 0.11]
    rank = np.zeros_like(lum)
    order = np.argsort(np.argsort(lum[grey], kind='stable'), kind='stable')   # 同じ明るさは画素の順(環境で変わらないように)
    rank[grey] = order / max(len(order) - 1, 1)
    os.makedirs(OUT, exist_ok=True)
    for name, G in GRAD.items():
        G = np.array(G, float)
        out, glow = src.copy(), np.zeros_like(src)
        out[grey, :3] = G[(rank[grey] * (len(G) - 1)).round().astype(int)]
        if GLOW[name]:
            k = (V[glowsrc] / V[glowsrc].max())[:, None]
            out[glowsrc, :3] = np.array(GLOW[name], float) * (0.6 + 0.4 * k)
            glow[glowsrc] = out[glowsrc]
        else:
            out[glowsrc, :3] = AMBER
        if name == 'spirit':
            glow[grey] = out[grey]
        Image.fromarray(out.clip(0, 255).astype(np.uint8)).save(os.path.join(OUT, name + '.png'))
        Image.fromarray(glow.clip(0, 255).astype(np.uint8)).save(os.path.join(OUT, name + '_glowmask.png'))
        print('knight_steed', name)


def model():
    g = json.load(open(os.path.join(SRC, 'dark_horse.geo.json'), encoding='utf-8'))
    g['minecraft:geometry'][0]['description']['identifier'] = 'geometry.knight_steed'
    json.dump(g, open(os.path.join(ASSETS, 'geo/entity/knight_steed.geo.json'), 'w', encoding='utf-8'), indent=1)
    a = json.load(open(os.path.join(SRC, 'dark_horse.animation.json'), encoding='utf-8'))
    src = a['animations']
    a['animations'] = {k: src['animation.dark_horse.' + v] for k, v in ANIMS.items()}
    json.dump(a, open(os.path.join(ASSETS, 'animations/entity/knight_steed.animation.json'), 'w', encoding='utf-8'), indent=1)


if __name__ == '__main__':
    textures()
    model()
