"""装備の説明の枠の色(Simply Tooltips の theme)をレア度ごとに書く(依頼者の指示 2026-11-15「レアリティごとに武器のアイテム UI の色を変えて」)。
色は loot/Gear.color(レア度)・Gear.CRAFTED_COLOR(製作品)・GearTooltip.DESARIA_COLOR(デザリアの武器)と揃える。
置き場所は Simply Tooltips の名前空間(assets/simplytooltips/themes/mmmo_<名前>.json)。使う所は client/EpicFightTooltipOff(themeKey)。
"""
import json
import os

OUT = os.path.join(os.path.dirname(__file__), '..', 'src/main/resources/assets/simplytooltips/themes')
COLORS = {'normal': 0xFFFFFF, 'uncommon': 0x5FD35F, 'rare': 0x4A9CFF, 'epic': 0xB36BFF, 'legend': 0xFFA030, 'mythic': 0xFF3B6B,
          'crafted': 0x5ADCDC, 'desaria': 0xFF6AD5, 'unknown': 0xA8A8A8}   # unknown = 未鑑定(2026-11-17)


def mix(c, to, t):
    out = 0
    for sh in (16, 8, 0):
        a, b = (c >> sh) & 0xFF, (to >> sh) & 0xFF
        out |= int(round(a + (b - a) * t)) << sh
    return out


def dark(c, t, alpha=0xFF):
    return '0x%08X' % (alpha << 24 | mix(c, 0, t))


def light(c, t):
    return '0x%08X' % (0xFF000000 | mix(c, 0xFFFFFF, t))


def full(c):
    return '0x%08X' % (0xFF000000 | c)


def main():
    os.makedirs(OUT, exist_ok=True)
    for name, c in COLORS.items():
        theme = {
            'border': full(c), 'borderInner': dark(c, 0.55), 'bgTop': dark(c, 0.88, 0xE8), 'bgBottom': dark(c, 0.94, 0xEE),
            'name': light(c, 0.2), 'badgeBg': dark(c, 0.7), 'badgeCutout': light(c, 0.5), 'sectionHeader': light(c, 0.25), 'body': light(c, 0.75),
            'separator': dark(c, 0.45), 'diamondFrame': full(c), 'diamondFrameInner': dark(c, 0.85), 'footerDot': dark(c, 0.3),
            'stringColor': full(c), 'frameColor': dark(c, 0.4), 'runeColor': light(c, 0.3), 'slotFilled': full(c), 'slotEmpty': dark(c, 0.8),
            'hint': light(c, 0.65), 'motif': 'none', 'itemAnimStyle': 'breathe_spin_bob', 'titleAnimStyle': 'wave', 'itemBorderShape': 'diamond',
            'customTextKeys': [],
        }
        with open(os.path.join(OUT, 'mmmo_%s.json' % name), 'w') as f:
            json.dump(theme, f, indent=2)
            f.write('\n')
    print('themes', len(COLORS))


if __name__ == '__main__':
    main()
