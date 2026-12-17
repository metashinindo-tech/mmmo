"""宿屋の主人 22 人(最初の町の宿はハンナ。gen_story.py)(依頼者の指示 2026-11-15: 宿屋の働き = 泊まると体力・マナ全回復、復活の場所にする、寝不足のデバフ)。
NPC・会話・言語を書く(1 か所から書く)。絵の色は gen_mobs.py の NPC_SKINS(INNKEEPERS と同じ名前)。
立つ所は宿の中のカウンター(湯呑みか皿の乗った台)の隣。GameTest で町ごとの宿(BUILDINGS の inn)の中から探した。
"""
import json
import math
import os

ROOT = os.path.join(os.path.dirname(__file__), '..')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')

# 名前: (町, 表示名, x, y, z, カウンターへの向き dx, dz, あいさつ)
INNKEEPERS = {
    'lysa': ('milfen', '宿屋のリサ', 447, 71, 271, 1, 0, '港の都の宿へようこそ。潮の香りの部屋と、街道側の静かな部屋がありますよ。'),
    'elsa': ('silvara', '宿屋のエルサ', -1461, 74, -1013, 0, 1, '森の都の宿へようこそ。葉擦れの音でよく眠れますよ。'),
    'wendel': ('torva', '宿屋のヴェンデル', -1039, 66, -1571, 1, 0, '材木の町の宿だ。木の香りの部屋がある。'),
    'chiyo': ('hanamiya', '宿の女将ちよ', -1682, 84, -1268, 0, -1, 'ようお越しやす。社の鈴の音を聞きながら、ゆっくりお休みなさい。'),
    'bram': ('mycela', '宿屋のブラム', -1274, 73, -1421, -1, 0, '茸の町の宿だ。胞子は寝床まで入ってこないから安心しな。'),
    'hazel': ('canopia', '宿屋のヘーゼル', -1715, 71, -2050, -1, 0, '樹上の村の宿よ。揺れるけど、それがいいの。'),
    'fuki': ('ashibe', '宿の女将ふき', -1595, 67, -1685, 0, -1, '葦の村の宿です。川の音を子守唄にどうぞ。'),
    'hotaru': ('sumika', '宿のほたる', -1166, 71, -1739, -1, 0, '炭焼きの宿です。窯の火で部屋はいつも暖かいですよ。'),
    'zaynab': ('calmard', '隊商宿のザイナブ', -1295, 72, -3258, 0, -1, '砂の都の隊商宿へようこそ。冷たい水と柔らかな敷物があります。'),
    'jamila': ('zahra', '宿屋のジャミーラ', -1366, 71, -3634, 0, -1, 'ザハラの宿よ。砂嵐の夜も、ここなら静か。'),
    'nabil': ('milha', '宿屋のナビール', -1615, 69, -3765, -1, 0, '塩の町の宿だ。汗を流して、よく寝ていけ。'),
    'huda': ('wadia', '宿屋のフダ', -1955, 73, -3102, 0, 1, '谷の町の宿です。夜は冷えるから毛布を多めに置いてあります。'),
    'ragna': ('glacion', '宿屋のラグナ', 806, 89, -3366, 0, -1, '氷の都の宿だ。暖炉の火は朝まで絶やさない。'),
    'hedda': ('bergholm', '宿屋のヘッダ', 384, 88, -3358, 1, 0, '坑の町の宿さ。鉱夫と同じ寝床でよけりゃ、すぐ用意する。'),
    'tilda': ('seelinde', '宿屋のティルダ', 590, 84, -3083, 0, -1, '氷湖の宿です。窓から凍った湖が見えますよ。'),
    'gudrun': ('valme', '湯宿のグドルン', 1404, 87, -2780, -1, 0, '峠の湯宿だよ。湯に浸かって、ぐっすりお眠り。'),
    'bodil': ('frosvale', '宿屋のボディル', 1207, 151, -3527, 1, 0, '雪の都の宿へようこそ。羽毛の布団を用意してあります。'),
    'akane': ('noctia', '宿の女将あかね', 1530, 68, -1288, 0, 1, '夜の都の宿でございます。灯りは落としておきますね。'),
    'tsuyu': ('miokuri', '宿のつゆ', 1481, 69, -1887, 0, 1, '見送りの町の宿です。旅の疲れを置いていってください。'),
    'ume': ('yoshika', '宿のうめ', 1031, 66, -1872, 0, 1, '葦の宿です。蛙の声がうるさかったら言ってくださいね。'),
    'sawa': ('nigayomo', '宿のさわ', 1408, 67, -952, 0, 1, '薬草の町の宿です。枕に安眠の草を詰めてあります。'),
    'kazue': ('namori', '宿のかずえ', 1758, 67, -1940, 1, 0, '沼の村の宿です。湿っぽいけど、寝床は乾いてますよ。'),
}

STAY = '泊まる(体力とマナが戻り、ここが復活の場所になる)'
LEAVE = 'やめておく'


def yaw(dx, dz):
    """カウンターの方を向く(0 = 南、90 = 西、180 = 北、-90 = 東)。"""
    return float(round(math.degrees(math.atan2(-dx, dz))))


def main():
    lang = json.load(open(LANG, encoding='utf-8'))
    for npc, (town, name, x, y, z, dx, dz, hello) in INNKEEPERS.items():
        json.dump(dict(skin=npc, x=x, y=y, z=z, yaw=yaw(dx, dz), role='inn'), open(os.path.join(RPG, 'npcs', npc + '.json'), 'w'), indent=2)
        d = dict(entries=[dict(when=[], node='idle')],
                 nodes=dict(idle=dict(text='dialogue.mmmo.%s.idle' % npc, choices=[
                     dict(text='dialogue.mmmo.%s.idle.c0' % npc, do=['inn:' + npc]),
                     dict(text='dialogue.mmmo.%s.idle.c2' % npc, when=['quest_done:secret_inn_regular'], do=['shop:secret_inn']),
                     dict(text='dialogue.mmmo.%s.idle.c1' % npc)])))
        json.dump(d, open(os.path.join(RPG, 'dialogues', npc + '.json'), 'w'), indent=2, ensure_ascii=False)
        lang['npc.mmmo.' + npc] = name
        lang['dialogue.mmmo.%s.idle' % npc] = hello + '部屋代は、あんたの稼ぎに見合った額をいただくよ。'
        lang['dialogue.mmmo.%s.idle.c0' % npc] = STAY
        lang['dialogue.mmmo.%s.idle.c1' % npc] = LEAVE
        lang['dialogue.mmmo.%s.idle.c2' % npc] = '宿の秘蔵の品を見る'   # 隠し依頼「宿の常連」の後(quest/Secrets)
    for stale in ('martha',):   # 最初の町の宿の主人はハンナ(gen_story.py)にした
        for k in ('npc.mmmo.%s', 'dialogue.mmmo.%s.idle', 'dialogue.mmmo.%s.idle.c0', 'dialogue.mmmo.%s.idle.c1'):
            lang.pop(k % stale, None)
        for sub in ('npcs', 'dialogues', 'affinity'):
            f = os.path.join(RPG, sub, stale + '.json')
            if os.path.exists(f): os.remove(f)
    lang.update({
        'npc.mmmo.home': 'わが家',
        'mmmo.map.role.inn': '宿屋',
        'effect.mmmo.sleepy': '寝不足',
        'mmmo.inn.rested': '宿で休んだ(%s ヴェル)。体力とマナが戻り、ここが復活の場所になった',
        'mmmo.inn.poor': '部屋代が足りない(%s ヴェル)',
        'mmmo.inn.sleepy': '寝不足だ。宿屋で休もう(移動の速さと攻撃が 1 割下がる)',
    })
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('innkeepers', len(INNKEEPERS))


if __name__ == '__main__':
    main()
