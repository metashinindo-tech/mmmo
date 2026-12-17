"""ダンジョンの鍵・主の証・入口の交換屋(依頼者の指示 2026-11-15)。交換屋の NPC・会話・言語、鍵と証の名前と説明を 1 か所から書く。
交換の中身は world/DungeonKeys.Offer(証の数)と goods。絵は gen_items.py(鍵と証)、人の色は gen_mobs.py の NPC_SKINS。
立つ所は入口(DungeonSite.entranceTop)の近くの立てる所(GameTest で探した)。
"""
import json
import math
import os

ROOT = os.path.join(os.path.dirname(__file__), '..')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')

# ダンジョン: (表示の短い名前, 交換屋の名前, 表示名, x, y, z, 入口への向き dx, dz, あいさつ)
DUNGEONS = {
    'gale_cave': ('風穴', 'ansel', '風穴の番屋アンセル', -3, 75, -480, 3, 3, '風穴の番人の証を持ってきたか。ここでしか手に入らん品と換えてやろう。'),
    'root_hollow': ('根の洞', 'fennel', '根の洞の番人フェンネル', -1304, 72, -2511, 4, -10, '根の洞の主の証……精霊さまの森を守った印ですね。'),
    'overgrown_temple': ('神殿', 'ivo', '神殿跡の番屋イーヴォ', -1847, 75, -1633, 3, 3, '女王の証か!神殿の宝物庫の品と換えられるぞ。'),
    'wish_shrine': ('大祭殿', 'zafir', '大祭殿の番人ザフィル', -1503, 63, -3933, 3, 3, '願いの大器を鎮めた者よ。証と引き換えに、祭殿の宝を授けよう。'),
    'bandit_fort': ('盗賊の砦', 'hamid', '砦の見張りハミド', -1853, 90, -3217, 3, 3, '頭目の証を持ってきたら、砦から取り返した品をやるよ。'),
    'goblin_fort': ('地下砦', 'gregor', '砦の番屋グレゴール', -289, 71, -703, 3, 3, '首領の証だな。地下砦の鉄くずの中から、まともな品を選り分けておいた。'),
    'dead_city': ('死者の街', 'shion', '死者の街の番人しおん', 1717, 74, -2059, 3, 3, '弔いの証を。……死者たちの遺した品を、生きる人に渡しましょう。'),
    'puppet_manor': ('人形館', 'oriha', '人形館の番人おりは', 1697, 67, -2493, 3, 3, '館の主の証ですね。館に残された品と換えましょう。'),
    'ice_fortress': ('氷の砦', 'eyvind', '氷砦の番人エイヴィンド', 702, 216, -3709, 3, 3, '氷の砦の証か。凍った武具庫の品と換えてやる。'),
    'bergholm_mine': ('廃坑', 'jorund', '坑口の番人ヨールンド', 337, 118, -3277, 3, 3, '廃坑の主の証だな。坑の奥で眠っていた品と換えよう。'),
    'frozen_falls': ('大滝', 'hakon', '大滝の番人ハーコン', 2312, 91, -3504, -3, 0, '頂の泉まで登りきったのか。凍った滝の底から掘り出した品と換えよう。'),
    'sky_isles': ('浮き島', 'ember', '浮き島の番人エンバー', -39, 64, -2024, 0, -1, '一番上の島まで渡りきったのか。島から落ちてきた品と換えよう。'),
    'elder_hollow': ('千年樹', 'sorrel', '千年樹の番人ソレル', -2392, 61, -2183, 0, -1, '樹冠まで登りきったのですね。千年樹が落とした品と換えましょう。'),
    'beast_bones': ('骸', 'kagari', '骸の番人かがり', 828, 65, -945, 0, -1, '骸の頭まで登りきったのですね。沼の底から拾い上げた品と換えましょう。'),
    'colossus': ('巨像', 'kasim', '巨像の番人カシム', -1978, 71, -3671, -3, 0, '王の冠まで登りきった者か。像の足元に埋まっていた品と換えよう。'),
}
# 品(world/DungeonKeys.Offer の順と証の数)
OFFERS = [('weapon', 15, 'ダンジョンの名を冠したエピックの武器'), ('armor', 12, 'ダンジョンのエピックの防具 1 つ'),
          ('cards', 3, 'カードパック 3 つ'), ('stones', 2, '強化石 5 つ')]   # 証の数は 2026-11-15 に増やした


def yaw(dx, dz):
    return float(round(math.degrees(math.atan2(-dx, dz))))


def main():
    lang = json.load(open(LANG, encoding='utf-8'))
    for d, (short, npc, name, x, y, z, dx, dz, hello) in DUNGEONS.items():
        json.dump(dict(skin=npc, x=x, y=y, z=z, yaw=yaw(dx, dz), role='exchange'), open(os.path.join(RPG, 'npcs', npc + '.json'), 'w'), indent=2)
        # 品は村人の取引画面で選ぶ(依頼者の指示 2026-11-23。world/DungeonTrade)
        choices = [dict(text='dialogue.mmmo.%s.idle.c0' % npc, do=['exchange:%s:open' % d]), dict(text='dialogue.mmmo.%s.idle.c1' % npc)]
        json.dump(dict(entries=[dict(when=[], node='idle')], nodes=dict(idle=dict(text='dialogue.mmmo.%s.idle' % npc, choices=choices))),
                  open(os.path.join(RPG, 'dialogues', npc + '.json'), 'w'), indent=2, ensure_ascii=False)
        lang['npc.mmmo.' + npc] = name
        lang['dialogue.mmmo.%s.idle' % npc] = hello + '鍵はこの辺りの魔物が落とす。鍵 1 本で、仲間と一緒に入れるぞ。'
        for i in range(2, len(OFFERS) + 1):
            lang.pop('dialogue.mmmo.%s.idle.c%d' % (npc, i), None)
        lang['dialogue.mmmo.%s.idle.c0' % npc] = '品を見る'
        lang['dialogue.mmmo.%s.idle.c1' % npc] = 'やめておく'
        lang['item.mmmo.key_' + d] = short + 'の鍵'
        lang['item.mmmo.token_' + d] = short + 'の主の証'
    lang.update({
        'mmmo.map.role.exchange': '交換屋',
        'mmmo.dungeon_key.tip': '%s に入る鍵。入ると 1 本使い、仲間も一緒に入れる',
        'mmmo.dungeon_key.need': '%s に入るには鍵が要る(この辺りの魔物が落とす)',
        'mmmo.dungeon_key.used': '鍵を使って %s の扉を開けた(仲間も入れる)',
        'mmmo.dungeon_token.tip': '%s の主を倒した証。入口の交換屋で特別な品と換えられる',
        'mmmo.exchange.short': '%s が足りない(%s 要る。今 %s)',
        'mmmo.exchange.done': '%s を受け取った',
        'mmmo.exchange.title': '%s の交換所',
        'reward.mmmo.gale_cave.spear': '風穴の槍', 'reward.mmmo.gale_cave.dagger': '風穴の短剣', 'reward.mmmo.gale_cave.bow': '風穴の弓',
    })
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('dungeon traders', len(DUNGEONS))


if __name__ == '__main__':
    main()
