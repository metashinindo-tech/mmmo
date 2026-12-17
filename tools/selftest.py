"""tools/ の道具が、この環境で動くかを確かめる。python3 tools/selftest.py
出力は tools/preview/selftest/ だけ(MOD の素材には書かない)。モデル → 絵 → 動き → プレビュー、アイコンの順に通す。
新しい環境で作業を始める時と、道具を直した時に実行する。
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
OUT = os.path.join(HERE, 'preview', 'selftest')


def main():
    os.makedirs(OUT, exist_ok=True)
    from anim_lib import Pose, S, sample, write
    from geo_export import export
    from geoshot import anim_pose, shot
    from model_dsl import Model
    import ipix
    import pixel_icon

    # モデル(箱 2 つと目)→ GeckoLib の geo と絵
    BODY, EYE = 0, 1
    mats = {BODY: ('flesh', (90, 150, 190)), EYE: ('glow', (255, 220, 90))}
    m = Model()
    body = m.part(m.root, (0, 24, 0), name='body')
    m.box(body, BODY, -5, -10, -5, 10, 10, 10)
    head = m.part(body, (0, -10, -1), name='head')
    m.box(head, BODY, -3, -5, -3, 6, 5, 6)
    m.box(head, EYE, -1, -3.5, -3.3, 2, 2, 0.4)
    geo, tex, glow = (os.path.join(OUT, n) for n in ('test.geo.json', 'test.png', 'test_glowmask.png'))
    export(m, 'selftest', mats, geo, tex, glow, R=8.0, seed=1, hurt_y=6.0, bounds=(2, 2))

    # 動き → GeckoLib の animation
    anim = os.path.join(OUT, 'test.animation.json')
    write(anim, 'selftest', {'idle': sample(1.0, lambda t: Pose().r('head', y=20 * S(t, 1.0)))})

    # プレビュー(休めの姿勢と、動きの途中)
    shot(geo, tex, os.path.join(OUT, 'model.png'), 200, 20, 400, glow_path=glow)
    pose, pos = anim_pose(anim, 'animation.selftest.idle', 0.25)
    shot(geo, tex, os.path.join(OUT, 'model_anim.png'), 200, 20, 400, pose, pos, glow)

    # アイコン 2 通り
    rows = ['................', '.......aa.......', '......abba......', '.....abbbba.....', '....abbbbbba....', '....abbbbbba....',
            '.....abbbba.....', '......abba......', '.......aa.......'] + ['................'] * 7
    pixel_icon.save(os.path.join(OUT, 'icon_plain.png'), rows, {'a': (60, 90, 140), 'b': (120, 180, 230)})
    img = ipix.sprite('\n'.join(rows), {'a': (ipix.ramp('466eaa'), 'flat'), 'b': (ipix.ramp('78b4e6'), 'glass')})
    img.save(os.path.join(OUT, 'icon_shaded.png'))
    print('selftest OK:', OUT)


if __name__ == '__main__':
    main()
