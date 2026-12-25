"""スキルの絵を書き出す(依頼者の承認 2026-12-24)。

元絵 = frosty_rabbid(Wildan R)「RPG Ability Icons Collection」v1.2.1(https://frosty-rabbid.itch.io/rpg-ability-icons、CC0)。100 枚を tools/item_src/ability_icons に置いた(1.png〜100.png)。
MAP = スキル: 元絵の番号、または '番号 色'(色 = 塗り替え)、'番号 -'(左右を逆に)。同じ職業の中では同じ番号を使わない。
外の黒い縁と明るい枠は、暗い枠へ替える。4 倍に広げて書き、なめらかに縮めて描く(24 は 16 の倍数でないので、そのままだとドットの幅が揃わない)。
"""
import colorsys
import os

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, 'item_src', 'ability_icons')
OUT = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'mmmo', 'textures', 'gui', 'skill')
SCALE = 4
HUE = {'R': .01, 'O': .07, 'Y': .125, 'G': .36, 'T': .47, 'B': .57, 'P': .77}   # S = 鋼(色を抜く)
MAP = """
sword_lunge 56|sword_rising 100|sword_wave 59|sword_whirl 65 S|sword_ultimate 6 Y|aerial_slash 11 B|dual_rise 65 B
spear_pierce 14|spear_sweep 50|spear_vault 24 Y|spear_ultimate 8 Y|war_cry 72 O
knight_taunt 91 O|shield_bash 57|shield_charge 58 B|riposte 20 S
lancer_charge 58|lancer_brace 80 S|lancer_stake 49|lancer_ultimate 81 Y
bastion_wall 61 S|bastion_quake 55|bastion_cover 21 S|bastion_ultimate 40 S
paladin_smite 96 Y|paladin_mend 38 Y|paladin_judge 16 Y|paladin_consecrate 27
dual_cross 20|dual_flurry 11|dual_parry 97|dual_ultimate 83
shadow_step 31|venom_edge 1|assassin_ultimate 50 P|smoke_bomb 3 S|execute 15|rift_strike 48|shadow_run 74
shade_flurry 11 P|shade_mark 12 P|shadow_veil 35|shadow_ultimate 83 P
venom_cloud 2|venom_needles 79|venom_fog 3|venom_ultimate 4
blade_swap 25 S|blade_burst 97 O|blade_walk 31 S|knife_rain 22 S
dragoon_leap 24 S|dragoon_gale 65 T|dragoon_wing 99|dragoon_ultimate 62
triple_shot 30|arrow_rain 22|archer_ultimate 8|explosive_arrow 84|backstep_shot 21 -|leap_shot 24 T|hunter_volley 25
sniper_shot 23|sniper_volley 30 B|sniper_quick 14 Y|sniper_ultimate 28 B
hunter_trap 5|hunter_blast 41|hunter_hound 46|hunter_ultimate 78|hunter_instinct 60
firebolt 44|thunderstorm 17 B|chain_lightning 45 Y|lightning 28 Y|starburst 81|meteor 42|mana_shield 57 B|ray_of_frost 67|magic_missile 85
firecracker 79 O|ball_lightning 82 Y|shockwave 53|blizzard 10|ice_spikes 36|sunbeam 26|frostwave 40|gust 78 T|gravity_fissure 18|icicle 37
arcane_burst 16|mana_release 6|archmage_ultimate 47 B
bard_valor 71 O|bard_calm 75|dragon_song 64|bard_finale 72|song_war 71 R|song_haste 71 G|song_mana 71 B|song_rest 75 B
berserk_roar 93|berserk_frenzy 13|bone_roar 39 S|berserk_rage 63
summon_beast 46 P|summon_crystal 36 P|summon_charge 30 P|summon_blade 56 P|summon_shield 7|summon_fists 54
blade_element 62 P|blade_wave 59 P|blade_release 27 P|magi_arm 86 P|magi_release 19|magi_guard 66 P
spirit_call 86|spirit_shift 68|spirit_shield 66|spirit_storm 69
necro_raise 32|necro_burst 39|necro_eternal 88 P|necro_march 33
puppet_call 95|puppet_mode 87|puppet_repair 90|puppet_burst 92
sage_light 38|sage_ward 9|time_prayer 34 Y|sage_ultimate 26 G|heal 38 G|revive 63 Y
time_slow 34|time_debt 34 R|thunder_mark 12 Y|charged_cannon 52|overdrive 24|clairvoyance 4 B|madness 91|blaze_rush 45|burst_orb 43|oracle 98 Y
devour_shield 94|gamble_strike 48 Y|chip_scatter 25 Y|seven_roll 90 Y|double_up 24 R|poker_face 74 S|fever_time 41 Y|ace_card 73|golden_storm 69 Y
ground_fissure 51|substitution 77|multi_barrier 61 B|mind_focus 98|vampiric_blade 1 R|paralyze_roar 72 Y|reflect_shield 70|chain_pull 29|gale_charge 76 T
beast_form 46 R|spell_pact 88 R|ult_field 16 B|ult_state 19 O|ult_summon 9 Y
"""


def table():
    out = {}
    for t in MAP.replace('\n', '|').split('|'):
        if t.strip():
            name, num, *opt = t.split()
            assert name not in out, name
            out[name] = (int(num), opt[0] if opt else '')
    return out


def icon(num, opt):
    src = Image.open(os.path.join(SRC, '%d.png' % num)).convert('RGBA').crop((2, 2, 22, 22))
    if opt == '-':
        src = src.transpose(Image.FLIP_LEFT_RIGHT)
    im = Image.new('RGBA', (24, 24), (0, 0, 0, 0))
    for i in range(24):   # 暗い枠(角は落とす)
        for p in ((i, 0), (i, 23), (0, i), (23, i)):
            if 0 < i < 23:
                im.putpixel(p, (14, 13, 20, 255))
        for p in ((i, 1), (i, 22), (1, i), (22, i)):
            if 0 < i < 23:
                im.putpixel(p, (52, 54, 74, 255))
    for y in range(20):
        for x in range(20):
            r, g, b, a = src.getpixel((x, y))
            if opt and opt != '-':
                h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
                back = .6 < h < .75 and v < .34   # 紺の地はそのまま
                if not back:
                    if opt == 'S':
                        h, s = .6, s * .22
                    else:
                        h, s = HUE[opt], max(s, .62 * (1 - v ** 3))
                    r, g, b = (int(c * 255) for c in colorsys.hsv_to_rgb(h, s, v))
            im.putpixel((x + 2, y + 2), (r, g, b, 255))
    return im


def main():
    for name, (num, opt) in table().items():
        path = os.path.join(OUT, name + '.png')
        icon(num, opt).resize((24 * SCALE, 24 * SCALE), Image.NEAREST).save(path)
        with open(path + '.mcmeta', 'w') as f:
            f.write('{"texture": {"blur": true, "clamp": true}}\n')
    print('human skills', len(table()))


if __name__ == '__main__':
    main()
