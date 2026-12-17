#!/usr/bin/env python3
"""アイテムの絵 第 4 版(依頼者の決定 2026-11-17): 武器・防具・装飾品を除く 130 品を、ゼロから作った形(item_shape_zero の 3+5。
薬と鍵だけはその前の形 item_shape_all)と 4 の塗り(厚塗りを縮める)で書く。武器・防具・装飾品は第 3 版(item_art3)のまま。
item_paint.py の ART_SET = 'item_art4' から呼ばれる。下絵を選ぶのに時間がかかるので、道具の中身が同じ間は控え(tools/item_src/art4/)を使う。

  python3 tools/item_art4.py [名前…]
"""
import hashlib
import os
import sys

import numpy as np
from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(じかに流すと 130 枚が圧縮の違いだけで変わっていた: 2026-12-09)

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import item_art3 as A3                   # noqa: E402
import item_art3_items                   # noqa: E402,F401

ART = dict(A3.ART)                        # item_paint が「形から描き直した絵」と見なす名前(第 3 版と同じ顔ぶれ)
# 後から足した品も第 4 版で描く(依頼者の指示 2026-11-26)。元の道具(gen_fishing・gen_trophies・gen_casino)が書く 16×16 の絵は、item_paint の最後でこれに上書きされる
NEW = ['fishing_crate'] + ['trophy_fish_' + r for r in ('riefe', 'elda', 'calm', 'glacie', 'nocte')] + ['trophy_fish_count_%d' % n for n in (50, 200, 500)] \
    + ['wisdom_tonic', 'fortune_tonic', 'fest_tonic', 'look_book'] + ['pouch_small', 'pouch', 'backpack'] \
    + ['soul_stone_' + b for b in ('star_ram', 'mask_owl', 'vessel_colossus', 'frost_wyvern', 'grudge_whale', 'crater_dragon')] \
    + ['class_scroll', 'card_pack', 'wyvern_whistle', 'wyvern_speed_charm', 'wyvern_stamina_feed'] \
    + ['rock_core', 'pixie_wing', 'mandrake_root', 'mimic_tooth', 'dryad_bark', 'centaur_fletching', 'unicorn_horn', 'djinn_orb', 'golem_glass',
       'lamia_scale', 'manticore_stinger', 'ifrit_ember', 'rime_core', 'harpy_quill', 'griffon_feather', 'gargoyle_obsidian', 'giant_beard',
       'chimera_mane', 'troll_hide', 'banshee_veil', 'lich_phylactery', 'hydra_fang'] \
    + ['goblin_tooth', 'golden_feather', 'beetle_horn', 'queen_silk', 'knight_plume', 'fist_core', 'violin_string', 'horn_reed', 'harp_chime', 'ember_page', 'bone_quill', 'coin_bone', 'ash_bone'] \
    + ['trophy_ash_king'] + ['unit_seal']   # 16×16 のまま残っていた 5 品(2026-12-09)。ポーチ・魂石(2026-12-07)。灰の王冠(da131ed2 で第 4 版の絵にした物。ここに無いと gen_trophies の下絵へ戻る: 2026-12-09)
ART.update({n: None for n in NEW})
GEAR = {'sword', 'dagger', 'spear', 'staff', 'shield', 'armor', 'helm', 'greaves', 'boots', 'ring', 'necklace', 'bracelet'}
TOOLS = ['item_art3.py', 'item_style_demo.py', 'item_shape_demo.py', 'item_shape_demo2.py', 'item_shape_demo3.py', 'item_shape_all.py',
         'item_shape_zero.py', 'item_art4.py']
CACHE = os.path.join(A3.ROOT, 'tools/item_src/art4')


def _key():
    h = hashlib.sha1()
    here = os.path.dirname(os.path.abspath(__file__))
    for t in TOOLS:
        h.update(open(os.path.join(here, t), 'rb').read())
    return h.hexdigest()


def main(names):
    os.makedirs(CACHE, exist_ok=True)
    todo = names or sorted(ART)
    key = _key()
    stamp = os.path.join(CACHE, 'key.txt')
    fresh = os.path.exists(stamp) and open(stamp).read().strip() == key
    zero = None
    made = 0
    for name in todo:
        out = os.path.join(A3.TEX, name + '.png')
        if not os.path.exists(os.path.join(A3.ROOT, 'src/main/resources/assets/mmmo/models/item', name + '.json')):
            continue   # 無くした品(ジェム・素材の入れ替え)の絵は書かない(2026-12-08: 生成元のずれ)
        if name in GEAR:
            A3.draw(name).save(out)
            continue
        c = os.path.join(CACHE, name + '.png')
        if not (fresh and os.path.exists(c)):
            if zero is None:
                import item_shape_zero as zero
            Image.fromarray(np.asarray(zero.three_five(name), np.uint8), 'RGBA').save(c)
            made += 1
        Image.open(c).save(out)
    if not names:
        open(stamp, 'w').write(key)
    print('art4', len(todo), 'new', made)


def redraw(names):
    """ほかの道具(gen_fishing・gen_trophies・gen_casino)が 16×16 の下絵を書いた後に呼ぶ: そのうち第 4 版の品だけを描き直す(2026-11-26)。"""
    todo = [n for n in names if n in ART]
    if todo:
        main(todo)


if __name__ == '__main__':
    main(sys.argv[1:])
