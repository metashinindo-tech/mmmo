#!/usr/bin/env python3
"""
煙の絵を Ink Studio で焼く(依頼者の指示 2026-11-25「煙それで試して見て」)。

- Ink Studio(siliconjungle/shapeshift-labs-ink-studio。MIT)は別に取っておく。場所は環境変数 INK_STUDIO(無ければ下の DEFAULT)。
  repo にも配布 jar にも Ink Studio は入れない。入るのは焼いた絵だけ。
- 場面は tools/ink/smoke_puff.js(1 回の破裂)。ゲームの密度の 32×32 で FRAMES コマを焼き、赤の段(光の当たる側 → 影)を
  属性の色(gen_pixel_fx.RAMPS)へ塗り替え、背景を透明にする。
- 出す物: textures/particle/mix_smoke_<色>_<コマ>.png、particles/mix_smoke.json、確認用 tools/preview/ink_smoke.png。
"""
import json
import os
import shutil
import subprocess
import sys

import numpy as np
from PIL import Image

from gen_mix_fx import ORDER, paint, ramp6

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'mmmo')
DEFAULT = os.path.join(HERE, '..', '..', 'siliconjungle', 'shapeshift-labs-ink-studio')
SIZE, FRAMES, T0, T1 = 32, 8, 0.05, 1.6
# 焼いた赤の段(1 = 光の当たる側 … 5 = 影)→ 属性の 6 段(0 = 暗い … 5 = 明るい)
LEVELS = {0xff: 5, 0xcc: 4, 0x99: 3, 0x66: 2, 0x33: 1}


def main():
    ink = os.environ.get('INK_STUDIO', DEFAULT)
    cli = os.path.join(ink, 'cli', 'ink-studio.js')
    if not os.path.exists(cli):
        sys.exit('Ink Studio が無い: ' + ink + '(INK_STUDIO で場所を渡す)')
    scene = os.path.join(ink, 'lab', 'mmmo-smoke-puff.js')
    shutil.copyfile(os.path.join(HERE, 'ink', 'smoke_puff.js'), scene)
    tmp = os.path.join(HERE, 'preview', 'ink_tmp')
    os.makedirs(tmp, exist_ok=True)
    idxs = []
    try:
        for k in range(FRAMES):
            t = T0 + (T1 - T0) * k / (FRAMES - 1)
            out = os.path.join(tmp, 'f%d.png' % k)
            subprocess.run(['node', cli, 'render', 'lab/mmmo-smoke-puff.js', '--t', '%.3f' % t, '--w', str(SIZE), '--h', str(SIZE), '--out', out],
                           cwd=ink, check=True, stdout=subprocess.DEVNULL)
            px = np.asarray(Image.open(out).convert('RGB')).astype(int)
            assert px.shape[:2] == (SIZE, SIZE), px.shape
            idx = np.full((SIZE, SIZE), -1)
            red = px[..., 0]
            for level, tone in LEVELS.items():
                idx[np.abs(red - level) <= 0x19] = tone
            idxs.append(idx)
    finally:
        os.remove(scene)
        shutil.rmtree(tmp, ignore_errors=True)
    tex = os.path.join(RES, 'textures', 'particle')
    names, shown = [], []
    for pname in ORDER:
        for k, idx in enumerate(idxs):
            im = Image.fromarray(paint(idx, ramp6(pname)), 'RGBA')
            name = 'mix_smoke_%s_%d' % (pname, k)
            im.save(os.path.join(tex, name + '.png'))
            names.append('mmmo:' + name)
            if pname in ('phys', 'fire'):
                shown.append(im.resize((SIZE * 4, SIZE * 4), Image.NEAREST))
    json.dump({'textures': names}, open(os.path.join(RES, 'particles', 'mix_smoke.json'), 'w'), indent=2)
    sheet = Image.new('RGBA', (SIZE * 4 * FRAMES, SIZE * 4 * 2), (0x30, 0x34, 0x3a, 255))
    for i, im in enumerate(shown):
        sheet.paste(im, ((i % FRAMES) * SIZE * 4, (i // FRAMES) * SIZE * 4), im)
    os.makedirs(os.path.join(HERE, 'preview'), exist_ok=True)
    sheet.save(os.path.join(HERE, 'preview', 'ink_smoke.png'))
    print('ink smoke:', len(names), 'textures;', [int((i >= 0).sum()) for i in idxs], 'pixels per frame')


if __name__ == '__main__':
    main()
