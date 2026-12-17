#!/usr/bin/env python3
"""騎獣(馬)の文と毛色の名前を書き、形・動き・毛色の絵を tools/gen_mount_horse.py で一から作る。

使い方: python3 tools/gen_mount.py
2026-12-15: SWEM の素材(形・動き・絵)を取り込むのをやめ、全部自作に作り直した(依頼者の指示「馬作り直していいよ」。docs/notes/p4-release.md)。
毛色の名前と並びは mount/MountRules.COATS・SPECIAL_COATS と同じ。
"""
import json
import os
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
LANG = os.path.join(ASSETS, 'lang/ja_jp.json')

# 毛色: 本作の名前 → 表示名(基本の 9 種)
COATS = {
    'white': '白毛', 'gray': '芦毛', 'black': '青毛', 'chestnut': '栗毛', 'bay': '鹿毛', 'roan': '粕毛',
    'buckskin': '河原毛', 'paint': 'ぶち', 'palomino': '月毛',
}
# 珍しい毛色(合成で出る。並びは mount/MountRules.SPECIAL_COATS と同じ)
SPECIAL = {
    'gray_tobiano': '灰ぶち', 'chestnut_socks': '白靴の栗毛', 'dark_bay': '青鹿毛', 'mist': '霞毛', 'blanket_spots': '腰白斑', 'golden': '金毛',
    'leopard': '豹紋', 'galaxy': '星空', 'opal': '虹彩', 'abyss': '深淵', 'slate': '灰黒', 'angel': '純白',
    'chestnut_overo': '栗ぶち', 'antique': '古金', 'tricolor': '三毛', 'snow': '雪白', 'star_dapple': '星斑', 'avalanche': '雪崩',
    'bandit': '白脚の栗毛', 'speckled_brown': '散り白', 'blue_roan': '青粕毛', 'piebald': '白黒ぶち', 'dark_cocoa': '焦茶', 'dark_zorse': '縞の焦茶',
    'carnelian': '紅玉', 'sand': '砂色', 'dun_paint': '河原ぶち', 'cream': 'クリーム', 'calico': '三色', 'dahlia': '淡ぶち',
    'ash': '灰被り', 'chocolate': '栃栗毛', 'domino': 'ドミノ', 'dust': '砂斑', 'hunter': '灰斑', 'red_mane': '白鬣の栗毛',
    'striped_chestnut': '縞栗毛', 'striped_tan': '縞の赤茶', 'charcoal': '炭毛', 'brown_paint': '茶ぶち', 'soot_bay': '煤鹿毛', 'pale_moon': '淡月毛',
    'iron': '鉄灰', 'bay_gray': '鹿芦毛', 'honey': '蜂蜜毛', 'sun_dun': '陽鹿毛', 'ivory': '象牙', 'storm': '嵐の白',
    'gold_mane': '金鬣の白', 'flame_paint': '炎ぶち', 'night_paint': '夜ぶち', 'smoke': '煙毛', 'copper': '銅毛', 'cream_dun': '淡河原毛',
    'stardust_black': '星屑の青毛', 'rust_paint': '錆ぶち', 'deep_bay': '黒鹿毛', 'moon_shadow': '月影', 'red_chestnut': '紅栗毛', 'maple': '楓粕毛',
    'blush_paint': '薄紅ぶち', 'masque': '仮面', 'striped_legs': '縞脚', 'cinnamon': 'シナモン', 'walnut': '胡桃毛', 'gold_palomino': '黄金月毛',
    'ink': '墨染', 'pearl': '真珠', 'black_legs': '白黒脚', 'haze_paint': '霞ぶち', 'bright_chestnut': '明栗毛', 'chestnut_flecks': '散り栗',
    'ghost_dapple': '幽霊斑', 'red_bay': '赤鹿毛', 'starry_night': '星夜', 'yellow_bay': '黄鹿毛', 'blossom_paint': '桜ぶち', 'ripple': '漣芦毛',
    'whirl': '渦芦毛', 'snow_flecks': '雪散り栗毛', 'auburn': '赤栗毛', 'ink_flow': '墨流し', 'lilac': '藤色', 'brindle': '虎斑',
    'thunder_roan': '雷粕毛', 'spotted_chestnut': '斑栗毛', 'zebra_paint': '縞ぶち', 'blaze_chestnut': '流星栗毛', 'sorrel': '赤栗の流星', 'nightmare': '冥馬',
    'dusk_gray': '薄墨', 'fawn': '淡鹿毛', 'doe': '小鹿', 'umber': '黒鹿', 'tan_paint': '砂ぶち', 'frost': '霜毛',
    'flaxen': '尾花栗毛', 'rose_bay': '薔薇鹿毛', 'bronze': '青銅', 'midnight_bay': '夜鹿毛', 'ember_bay': '熾火鹿毛', 'earth': '土色',
}

TEXT = {
    'entity.mmmo.mount_horse': '馬',
    'item.mmmo.mount_whistle': '馬の笛',
    'item.mmmo.mount_whistle.new': '初めて吹くと、この笛の馬が決まる',
    'item.mmmo.mount_whistle.level': 'Lv%s / %s',
    'item.mmmo.mount_whistle.desc': '吹くとこの馬が来る。もう一度吹くと帰る',
    'mmmo.mount.got': '%s の馬があなたの馬になった。笛を吹くと来る',
    'mmmo.mount.come': '%s が来た',
    'mmmo.mount.away': '馬を帰した',
    'mmmo.mount.not_here': 'ここには馬を呼べない',
    'mmmo.mount.not_yours': '自分の馬ではない',
    'mmmo.mount.level_up': '%s が育った(レベル %s)',
    'mmmo.mount.learn_climb': '馬が崖を登れるようになった(崖に向かって走る)',
    'mmmo.mount.learn_glide': '馬が滑空できるようになった(高い所から跳ぶと翼を広げる)',
    'mmmo.mount.brushed': '馬の毛並みを整えた',
    'mmmo.mount.cared_today': '今日はもう毛並みを整えた',
    'mmmo.mount.thrown': '叩かれて馬から落ちた',
    'mmmo.mount.runaway.found': '逃げた栗毛の馬を見つけた。そばを歩けばついてくる。貸し馬屋の放牧場まで連れ帰ろう',
    'mmmo.mount.runaway.home': '栗毛の馬を貸し馬屋まで連れ帰った',
    'mmmo.mount.runaway.lost': '栗毛の馬を見失った。北の草原へ戻ったようだ',
    'mmmo.mount.runaway.touch': 'トビンの馬だ。乗らずに連れて帰ろう',
    'mmmo.mount.fuse.need_two': '合わせる笛を、両手に 1 本ずつ持ってきな',
    'mmmo.mount.fuse.low_level': 'どちらかの馬が Lv7 以上でないと合わせられないよ',
    'mmmo.mount.fuse.max_star': 'これより上の位(★3)にはできないよ',
    'mmmo.mount.fuse.not_empty': '鞍袋と餌の枠を空にしてから持ってきな',
    'mmmo.mount.fused': '%s が ★%s の馬になった(Lv%s)',
    'mmmo.mount.menu.title': '馬',
    'mmmo.mount.menu.name_hint': '名前',
    'mmmo.mount.menu.rename': '名付け',
    'mmmo.mount.menu.level': 'Lv%s / %s',
    'mmmo.mount.menu.stat.speed': '速度',
    'mmmo.mount.menu.stat.accel': '加速',
    'mmmo.mount.menu.stat.jump': 'ジャンプ',
    'mmmo.mount.menu.stat.stamina': 'スタミナ',
    'mmmo.mount.menu.climb': '崖登り Lv%s',
    'mmmo.mount.menu.glide': '滑空 Lv%s',
    'mmmo.mount.menu.feed': '餌',
    'mmmo.mount.menu.feed_left': '残り %s',
    'mmmo.mount.menu.feed_none': '素材を置く',
    'mmmo.mount.menu.bag': '鞍袋',
    'mmmo.skill.fail.mounted': '馬の上では戦えない',
    'mmmo.hud.mount_level': 'Lv%s',
    'mmmo.hud.mount_tired': '疲れている',
}
# 前の版で書いた文のうち、使わなくなった物
STALE = ['mmmo.mount.fed', 'mmmo.mount.no_fight', 'mmmo.hud.mount']
for _k, _n in COATS.items():
    TEXT['mmmo.mount.coat.' + _k] = _n
for _k, _n in SPECIAL.items():
    TEXT['mmmo.mount.coat.' + _k] = _n


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')


def main():
    with open(LANG, encoding='utf-8') as fh:
        lang = json.load(fh)
    lang.update(TEXT)
    for k in STALE:
        lang.pop(k, None)
    write(LANG, lang)
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import gen_mount_horse
    gen_mount_horse.main()


if __name__ == '__main__':
    main()
