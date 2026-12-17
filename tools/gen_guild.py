#!/usr/bin/env python3
"""冒険者ギルドの掲示板(依頼者の決定 2026-11-14)を 1 か所から書く。何度書いても同じ形。

書く物:
  data/mmmo/rpg/guild/<掲示板>.json   依頼の型(討伐・納品・護衛・採集・探索)と、貢献点の交換の品
  dialogues/<受付>.json              受付の idle に「依頼の掲示板」(行い board:<掲示板>)を足す
  lang/ja_jp.json                     掲示板の名前と画面の文

ランク: 0 = 木・1 = 石・2 = 銅・3 = 鉄・4 = 金・5 = ダイヤ・6 = ネザライト(guild/GuildRank)。
序章・エルダ・カルム・グラシエ・ノクト(カルム以降は依頼者の指示 2026-11-21 で足した)。数は私の判断の初期値。
home = 掲示板のある町の広場(護衛の報酬の道のりの起点。guild/Escorts.rewardKills)。
gen_story.py は受付の会話を書き直すので、gen_story.py の後にこれを走らせる。
"""
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RES = os.path.join(ROOT, 'src/main/resources')
RPG = os.path.join(RES, 'data/mmmo/rpg')
LANG = os.path.join(RES, 'assets/mmmo/lang/ja_jp.json')


def kill(mob, lo, hi, level, rank):
    return dict(type='kill', target='mmmo:' + mob, count_min=lo, count_max=hi, level=level, rank=rank)


def deliver(item, lo, hi, level, rank):
    return dict(type='deliver', target='mmmo:' + item, count_min=lo, count_max=hi, level=level, rank=rank)


def fish(f, lo, hi, level, rank):
    """釣りの魚の納品(Tide の魚。任意の MOD なので、無ければ掲示板に並ばない = guild/Guild.board。2026-11-17)。"""
    return dict(type='deliver', target='tide:' + f, count_min=lo, count_max=hi, level=level, rank=rank)


def escort(dest, mob, level, rank):
    """護衛: 行き先の転移地点と、道中で襲ってくる敵。"""
    return dict(type='escort', target='mmmo:' + dest, count_min=1, count_max=1, level=level, rank=rank, mob='mmmo:' + mob)


def gather(node, lo, hi, level, rank):
    """採集: 採集の場所(ブロック)から取る回数(依頼者の指示 2026-11-24「討伐以外も増やす」)。"""
    return dict(type='gather', target='mmmo:' + node, count_min=lo, count_max=hi, level=level, rank=rank)


def explore(zone, level, rank):
    """探索: 狩場(WorldLayout.ZONES)の中まで行って見て回る(数は 1。2026-11-24)。"""
    return dict(type='explore', target='mmmo:' + zone, count_min=1, count_max=1, level=level, rank=rank)


def zone_level(zone):
    """狩場の強さ = 出現表の一番低いレベル。"""
    with open(os.path.join(RPG, 'spawns', zone + '.json'), encoding='utf-8') as f:
        d = json.load(f)
    return min(e['level_min'] for e in d['entries'])


# 討伐以外の依頼(2026-11-24): 掲示板ごとに 採集 3・探索 4(数・回数は私の判断)
GATHERS = {
    'riefe': [('meadow_herbs', 3, 5), ('oak_stump', 3, 5), ('iron_vein', 2, 4)],
    'elda': [('forest_herbs', 3, 5), ('elder_stump', 3, 5), ('sylvan_vein', 2, 4)],
    'calm': [('desert_herbs', 3, 5), ('palm_stump', 3, 5), ('sunsteel_vein', 2, 4)],
    'glacie': [('snow_herbs', 3, 5), ('fir_stump', 3, 5), ('frost_vein', 2, 4)],
    'noct': [('marsh_herbs', 3, 5), ('cypress_stump', 3, 5), ('bog_iron_vein', 2, 4)],
}
EXPLORES = {
    'riefe': ['riefe_cape_meadow', 'riefe_flower_slope', 'riefe_goblin_ridge', 'riefe_lakeshore'],
    'elda': ['elda_blossom_bank', 'elda_spore_hollow', 'elda_fen_lights', 'elda_hollow_wood'],
    'calm': ['calm_border_dunes', 'calm_red_mesa', 'calm_salt_flats', 'calm_sunken_court'],
    'glacie': ['glacie_lake_hills', 'glacie_pass_fields', 'glacie_frost_plateau', 'glacie_north_cols'],
    'noct': ['noct_toad_pond', 'noct_reed_flats', 'noct_boat_graves', 'noct_puppet_wood'],
}


def more_requests(board, reqs):
    """採集と探索の依頼。強さは狩場の出現表、ランクはレベルの近い今の依頼に揃える。"""
    def rank_near(level):
        return min(reqs, key=lambda r: (abs(r['level'] - level), r['rank']))['rank']
    lvs = sorted(r['level'] for r in reqs)
    out = []
    for k, (node, lo, hi) in enumerate(GATHERS[board]):
        level = lvs[min(len(lvs) - 1, k * len(lvs) // 3)]
        out.append(gather(node, lo, hi, level, rank_near(level)))
    for zone in EXPLORES[board]:
        level = max(lvs[0], min(lvs[-1], zone_level(zone)))
        out.append(explore(zone, level, rank_near(level)))
    return out


def ex(item, level, points, rank=0, **kw):
    g = dict(item='mmmo:' + item, level=level)
    g.update(kw)
    return dict(goods=g, points=points, rank=rank)


# 掲示板 → (受付, 名前, 依頼, 交換)。受付は 1 人か、複数ならタプル
HOME = {'riefe': 'town', 'elda': 'silvara', 'calm': 'calmard', 'glacie': 'glacion', 'noct': 'noctia'}
BOARDS = {
    'riefe': ('rina', 'リーフェの村の掲示板', [
        kill('meadow_slime', 6, 10, 2, 0),
        kill('plains_wolf', 4, 7, 4, 0),
        deliver('slime_gel', 3, 5, 2, 0),
        deliver('wolf_fang', 2, 4, 4, 0),
        deliver('meadow_herb', 4, 6, 2, 0),
        deliver('oak_timber', 4, 6, 3, 0),
        kill('horned_boar', 3, 5, 6, 1),
        kill('goblin', 4, 6, 8, 1),
        deliver('game_meat', 3, 5, 6, 1),
        deliver('iron_ore', 3, 5, 5, 1),
        escort('milfen', 'plains_wolf', 5, 1),
        fish('bluegill', 2, 4, 3, 0),
        fish('carp', 1, 3, 5, 1),
        fish('largemouth_bass', 1, 2, 7, 1),
    ], [
        ex('heal_tonic', 4, 4),
        ex('mana_tonic', 4, 4),
        ex('enhance_stone', 5, 10),
        ex('card_pack', 5, 25, 1),
        ex('heal_tonic', 10, 8, 1),
    ]),
    'elda': ('yunis', 'シルヴァラの掲示板', [
        kill('moss_wolf', 5, 8, 11, 2),
        kill('horned_deer', 4, 6, 11, 2),
        kill('spore_fungus', 4, 6, 12, 2),
        kill('wisp', 3, 5, 13, 2),
        deliver('moss_pelt', 3, 5, 11, 2),
        deliver('deer_antler', 2, 4, 11, 2),
        deliver('spore_sac', 3, 5, 12, 2),
        deliver('venison', 3, 5, 12, 2),
        deliver('forest_herb', 4, 6, 11, 2),
        kill('thorn_spider', 4, 6, 16, 3),
        deliver('spider_silk', 3, 5, 16, 3),
        deliver('wisp_ember', 2, 4, 13, 3),
        deliver('sylvan_ore', 3, 5, 14, 3),
        kill('queen_spider', 1, 2, 17, 4),
        kill('hollow_man', 3, 5, 19, 4),
        kill('hollow_knight', 1, 1, 20, 4),
        escort('mycela', 'moss_wolf', 12, 2),
        escort('noll', 'moss_wolf', 12, 2),
        escort('hanamiya', 'spore_fungus', 13, 2),
        escort('torva', 'thorn_spider', 15, 3),
        escort('ashibe', 'thorn_spider', 16, 3),
        escort('canopia', 'hollow_man', 18, 4),
        fish('brook_trout', 2, 4, 12, 2),
        fish('walleye', 1, 3, 14, 3),
        fish('blossom_bass', 1, 1, 18, 4),
    ], [
        ex('heal_tonic', 13, 8, 2),
        ex('mana_tonic', 13, 8, 2),
        ex('enhance_stone', 15, 15, 2),
        ex('card_pack', 15, 35, 3),
        ex('heal_tonic', 19, 14, 4),
        ex('card_pack', 20, 50, 4),
    ]),
    # カルム(Lv20〜30。依頼者の指示 2026-11-21)
    'calm': ('laila', 'カルマードの掲示板', [
        kill('sand_swimmer', 6, 9, 21, 3),
        kill('coin_jackal', 5, 8, 21, 3),
        kill('mirage_fox', 4, 6, 22, 3),
        kill('coin_scarab', 5, 8, 23, 3),
        deliver('glass_fin', 3, 5, 21, 3),
        deliver('dune_meat', 3, 5, 21, 3),
        deliver('old_coin', 4, 6, 22, 3),
        deliver('mirage_fur', 3, 5, 22, 3),
        kill('bandit', 4, 6, 25, 4),
        kill('fire_vulture', 4, 6, 25, 4),
        kill('salt_scorpion', 4, 6, 26, 4),
        deliver('fire_plume', 3, 5, 25, 4),
        deliver('salt_crystal', 3, 5, 26, 4),
        kill('dust_wraith', 3, 5, 27, 5),
        kill('urn_guard', 3, 5, 29, 5),
        kill('bandit_chief', 1, 2, 28, 5),
        kill('great_salt_scorpion', 1, 1, 29, 5),
        deliver('vessel_shard', 2, 4, 28, 5),
        escort('zahra', 'coin_jackal', 22, 3),
        escort('hufra', 'sand_swimmer', 22, 3),
        escort('milha', 'salt_scorpion', 25, 4),
        escort('wadia', 'bandit', 26, 4),
        escort('azal', 'dust_wraith', 28, 5),
        escort('selka', 'urn_guard', 29, 5),
    ], [
        ex('heal_tonic', 23, 12, 3),
        ex('mana_tonic', 23, 12, 3),
        ex('card_pack', 25, 60, 4),
        ex('heal_tonic', 29, 18, 5),
        ex('mana_tonic', 29, 18, 5),
    ]),
    # グラシエ(Lv30〜40)。受付はグラシオンのアストリッドとフロスヴェイルのマーレン
    'glacie': (('astrid', 'maren'), 'グラシエの掲示板', [
        kill('frost_sprite', 6, 9, 31, 4),
        kill('frost_wolf', 5, 8, 31, 4),
        kill('ice_ibex', 5, 7, 32, 4),
        deliver('frost_petal', 3, 5, 31, 4),
        deliver('frost_fang', 3, 5, 32, 4),
        deliver('ibex_horn', 2, 4, 32, 4),
        deliver('mountain_meat', 3, 5, 33, 4),
        kill('snow_leopard', 4, 6, 34, 5),
        kill('key_hunter', 4, 6, 35, 5),
        kill('ice_ape', 1, 2, 36, 5),
        deliver('leopard_pelt', 2, 4, 35, 5),
        deliver('buyer_coin', 2, 4, 36, 5),
        kill('hunter_captain', 1, 2, 37, 6),
        kill('frozen_keeper', 1, 1, 38, 6),
        deliver('seal_key_shard', 1, 2, 38, 6),
        escort('bergholm', 'frost_wolf', 32, 4),
        escort('seelinde', 'frost_sprite', 32, 4),
        escort('valme', 'snow_leopard', 35, 5),
        escort('tarun', 'key_hunter', 35, 5),
        escort('kaldra', 'key_hunter', 38, 6),
        escort('isholt', 'snow_leopard', 38, 6),
    ], [
        ex('heal_tonic', 33, 16, 4),
        ex('mana_tonic', 33, 16, 4),
        ex('card_pack', 35, 70, 5),
        ex('heal_tonic', 39, 22, 6),
        ex('mana_tonic', 39, 22, 6),
    ]),
    # ノクト(Lv40〜50)
    'noct': ('kanae', 'ノクティアの掲示板', [
        kill('lantern_heron', 6, 9, 41, 5),
        kill('coffin_turtle', 5, 8, 42, 5),
        kill('coin_loach', 5, 8, 42, 5),
        deliver('marsh_meat', 3, 5, 42, 5),
        deliver('coffin_plank', 3, 5, 43, 5),
        deliver('bog_iron_ore', 3, 5, 44, 5),
        kill('eye_toad', 4, 6, 44, 6),
        kill('peat_walker', 4, 6, 45, 6),
        kill('weed_embracer', 4, 6, 46, 6),
        deliver('boat_splinter', 3, 5, 46, 6),
        kill('rotten_boatman', 3, 5, 47, 6),
        kill('puppet_spider', 1, 2, 48, 6),
        escort('shizuku', 'coin_loach', 42, 5),
        escort('miokuri', 'lantern_heron', 42, 5),
        escort('yoshika', 'eye_toad', 45, 6),
        escort('minamo', 'peat_walker', 45, 6),
        escort('narikane', 'weed_embracer', 48, 6),
        escort('oribe', 'rotten_boatman', 48, 6),
    ], [
        ex('heal_tonic', 43, 20, 5),
        ex('mana_tonic', 43, 20, 5),
        ex('card_pack', 45, 80, 6),
        ex('heal_tonic', 49, 26, 6),
        ex('mana_tonic', 49, 26, 6),
    ]),
}

# 灰都の依頼(依頼者の指示 2026-12-09「依頼入れる」: Lv56〜60 の繰り返せる討伐)。灰都には掲示板が無いので、ノクティアの掲示板に並べる。
# 相手は灰都にしか居ない敵(倒した数は種類で数えるので、他の地域にも居る敵は使わない。浮き島の回廊に出る)。
# 採集と探索の依頼の強さ(more_requests は地域の依頼のレベルから決める)を動かさないように、地域の依頼の後ろへ足す
EXTRA = {
    'noct': [kill('ash_page', 6, 9, 56, 6), kill('coin_bone_hound', 5, 8, 58, 6), kill('page_scribe', 5, 8, 60, 6)],
}

# ---- 緊急の依頼とボス討伐のサブ依頼(依頼者の指示 2026-12-08「ギルドクエストに緊急クエスト的な立ち位置でその地域のボス討伐クエを、サブクエでボス討伐をするクエストを作って報酬は美味しく」)
# 掲示板 → [(ボス, レベル, x, z, 数える半径, 居場所の名前の言語キー)]。祭壇の主と夜の主(灰都は掲示板が無いので入れない)
BOSSES = {
    'riefe': [('meadow_slime_lord', 4, -300, 380, 80, 'altar.mmmo.sun_pond_altar'), ('plains_wolf_lord', 6, -650, 70, 80, 'altar.mmmo.wind_hill_altar'),
              ('horned_boar_lord', 7, 520, -250, 80, 'altar.mmmo.quartz_grove_altar'), ('star_ram', 8, 520, -120, 110, 'zone.mmmo.riefe_east_pasture')],
    'elda': [('moss_wolf_king', 14, -2240, -1220, 80, 'altar.mmmo.wolf_den_altar'), ('walking_ancient', 17, -1380, -1830, 80, 'altar.mmmo.stump_altar'),
             ('mask_owl', 18, -1200, -2360, 110, 'zone.mmmo.elda_hollow_wood'), ('hollow_knight', 20, -1700, -2440, 80, 'altar.mmmo.duel_altar')],
    'calm': [('sand_serpent', 24, -2260, -3030, 80, 'altar.mmmo.dry_well_altar'), ('gold_lion', 27, -925, -3440, 80, 'altar.mmmo.lion_gate_altar'),
             ('moth_swarm', 27, -1825, -3700, 110, 'zone.mmmo.calm_salt_flats'), ('mirage_queen', 30, -1380, -4060, 80, 'altar.mmmo.mirror_basin_altar'),
             ('tax_collector', 32, -840, -3880, 80, 'altar.mmmo.tax_court_altar')],
    'glacie': [('snow_leopard_queen', 34, 1220, -2690, 80, 'altar.mmmo.snow_crag_altar'), ('ice_ape_king', 37, 1503, -2876, 80, 'altar.mmmo.glacier_altar'),
               ('coin_agent', 40, 1100, -2930, 80, 'altar.mmmo.coin_altar')],
    'noct': [('endless_procession', 43, 1150, -1750, 80, 'altar.mmmo.procession_altar'), ('bell_hermit', 46, 1390, -2246, 80, 'altar.mmmo.sunken_bell_altar'),
             ('orchestra_conductor', 46, 1000, -1750, 110, 'zone.mmmo.noct_grave_flats'), ('grudge_whale', 49, 1900, -2096, 80, 'altar.mmmo.whale_bones_altar')],
}
# サブ依頼の報酬(普通のサブ依頼の 0.04〜0.05 の 8 倍ほど)と、渡す品(カードパック 1・強化石 3)
BOSS_QUEST_RATIO = 0.35
BOSS_QUEST_ITEMS = ['mmmo:card_pack', 'mmmo:enhance_stone', 'mmmo:enhance_stone', 'mmmo:enhance_stone']


def urgent(boss, level, rank):
    return dict(type='urgent', target='mmmo:' + boss, count_min=1, count_max=1, level=level, rank=rank)


def boss_quests(board, clerk, lang):
    """ボス討伐のサブ依頼(倒したその場で完了。受けるのは受付の「討伐の依頼」)。依頼の ID = boss_<ボス>。"""
    out = []
    for boss, level, x, z, r, where in BOSSES[board]:
        q = 'boss_' + boss
        name = lang['entity.mmmo.' + boss]
        place = lang.get(where, '')
        night = where.startswith('zone.')
        lang['quest.mmmo.' + q] = name + 'の討伐'
        lang['quest.mmmo.%s.desc' % q] = '%sに%s現れる%sを倒そう。倒したその場で完了。\n報酬はたっぷり: 経験値とヴェルに、カードパックと強化石 3 つ。' % (
            place, '夜だけ' if night else '決まった時刻に', name)
        write(os.path.join(RPG, 'quests', q + '.json'), dict(level=level, requires=[], objectives=[dict(type='kill', target='mmmo:' + boss, count=1, x=x, z=z, radius=r)],
                                                          exp_ratio=BOSS_QUEST_RATIO, turn_in=clerk, chapter=-1, items=BOSS_QUEST_ITEMS))
        out.append((q, name, place))
    return out


def boss_dialogue(npc, quests, lang):
    """受付の idle に「討伐の依頼」→ 受けられるボスの依頼を並べる(条件 quest_can)。"""
    path = os.path.join(RPG, 'dialogues', npc + '.json')
    with open(path, encoding='utf-8') as f:
        d = json.load(f)
    idle = d['nodes']['idle']
    idle['choices'] = [c for c in idle['choices'] if c.get('next') != 'boss_list']
    key = 'dialogue.mmmo.%s.idle.boss' % npc
    idle['choices'].insert(1, {'text': key, 'next': 'boss_list'})
    lang[key] = 'ボス討伐の依頼を見る'
    lk = 'dialogue.mmmo.%s.boss_list' % npc
    lang[lk] = '地域の主の討伐は、ギルドの大事な仕事です。腕に覚えがあるなら、どうか。報酬は弾みますよ。'
    choices = []
    for i, (q, name, place) in enumerate(quests):
        ck = '%s.c%d' % (lk, i)
        lang[ck] = name + 'の討伐'
        choices.append({'text': ck, 'when': ['quest_can:' + q], 'next': q + '_brief'})
        bk = 'dialogue.mmmo.%s.%s_brief' % (npc, q)
        lang[bk] = '%sの%sを討ってください。倒せば、その場でギルドから報酬を送ります。' % (place, name)
        lang[bk + '.c0'] = '引き受ける'
        lang[bk + '.c1'] = 'やめておく'
        d['nodes'][q + '_brief'] = {'text': bk, 'choices': [{'text': bk + '.c0', 'do': ['accept:' + q]}, {'text': bk + '.c1'}]}
    ck = '%s.c%d' % (lk, len(quests))
    lang[ck] = '今はやめておく'
    choices.append({'text': ck})
    d['nodes']['boss_list'] = {'text': lk, 'choices': choices}
    write(path, d)


TEXT = {
    'mmmo.guild.rank.wood': '木',
    'mmmo.guild.rank.stone': '石',
    'mmmo.guild.rank.copper': '銅',
    'mmmo.guild.rank.iron': '鉄',
    'mmmo.guild.rank.gold': '金',
    'mmmo.guild.rank.diamond': 'ダイヤ',
    'mmmo.guild.rank.netherite': 'ネザライト',
    'mmmo.guild.tab.board': '依頼',
    'mmmo.guild.tab.mine': '受けた依頼 %s/%s',
    'mmmo.guild.tab.exchange': '交換',
    'mmmo.guild.head': 'ランク %s  貢献 %s / %s',
    'mmmo.guild.head_max': 'ランク %s  貢献 %s',
    'mmmo.guild.points': '交換に使える貢献点 %s',
    'mmmo.guild.type.kill': '討伐: %s ×%s',
    'mmmo.guild.type.deliver': '納品: %s ×%s',
    'mmmo.guild.type.escort': '護衛: %s まで',
    'mmmo.guild.type.gather': '採集: %s ×%s',
    'mmmo.guild.type.explore': '探索: %s を見て回る',
    'mmmo.guild.explored': '%s を見て回った。ギルドへ報告しよう',
    'mmmo.guild.row_escort': '%s(%s)',
    'mmmo.guild.escort_going': '道中',
    'mmmo.guild.escort_arrived': '送り届けた',
    'mmmo.guild.escort_name': '依頼人',
    'entity.mmmo.escort': '依頼人',
    'mmmo.guild.escort_one': '護衛は一度に 1 件まで',
    'mmmo.guild.escort_begin': '依頼人がついて来る。%s まで送り届けよう(離れすぎると待つ)',
    'mmmo.guild.escort_talk': '%s まで、あと %s ブロックほど',
    'mmmo.guild.escort_ambush': '依頼人が襲われている!',
    'mmmo.guild.escort_fail': '依頼人を守れなかった。護衛の依頼は失敗した',
    'mmmo.guild.escort_done': '%s へ送り届けた。掲示板で報告しよう',
    'mmmo.guild.row_progress': '%s(%s/%s)',
    'mmmo.guild.row_reward': '経験値 %s・%s ヴェル・貢献 %s',
    'mmmo.guild.row_reward_escort': '経験値 %s・%s ヴェル・貢献 %s・薬 ×%s',
    'mmmo.guild.escort_items': 'お礼の品: 回復薬 ×%s・魔力薬 ×%s',
    'mmmo.guild.state.0': '受ける',
    'mmmo.guild.state.1': '受けた',
    'mmmo.guild.state.2': '報告できる',
    'mmmo.guild.state.3': '済み',
    'mmmo.guild.state.report': '報告する',
    'mmmo.guild.state.abandon': 'やめる',
    'mmmo.guild.state.abandon_confirm': 'もう一度でやめる',
    'mmmo.guild.need_rank': '%s から',
    'mmmo.guild.cost': '%s 点',
    'mmmo.guild.empty.board': '今日の依頼は無い',
    'mmmo.guild.empty.mine': '受けている依頼は無い',
    'mmmo.guild.empty.exchange': '交換の品は無い',
    'mmmo.guild.hint.board': '依頼は毎日入れ替わる',
    'mmmo.guild.hint.mine': '報告はどの掲示板でもできる',
    'mmmo.guild.hint.exchange': '貢献点で品と交換',
    'mmmo.guild.too_many': '依頼は %s 件までしか受けられない',
    'mmmo.guild.ready': '依頼の条件を満たした。ギルドへ報告しよう',
    'mmmo.guild.progress': '依頼: %s/%s',
    'mmmo.guild.reward': '依頼の報酬: 経験値 %s・%s ヴェル・貢献 %s',
    'mmmo.guild.rank_up': 'ギルドのランクが %s に上がった',
    'mmmo.guild.cannot_exchange': '貢献点かランクが足りない',
    'mmmo.guild.type.urgent': '【緊急】%s の討伐',
    'mmmo.guild.row_reward_urgent': '経験値 %s・%s ヴェル・貢献 %s・お礼の品',
    'mmmo.guild.urgent_items': '緊急の依頼のお礼: カードパック ×%s・強化石 ×%s',
}


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')


def dialogue(npc, board, lang):
    """受付の idle の選択肢に「依頼の掲示板」(閉じる選択肢の前)。"""
    path = os.path.join(RPG, 'dialogues', npc + '.json')
    with open(path, encoding='utf-8') as f:
        d = json.load(f)
    idle = d['nodes']['idle']
    idle['choices'] = [c for c in idle['choices'] if not any(x.startswith('board:') for x in c.get('do', []))]
    key = 'dialogue.mmmo.%s.idle.board' % npc
    idle['choices'].insert(0, {'text': key, 'do': ['board:' + board]})
    lang[key] = '依頼の掲示板を見る'
    write(path, d)


def main():
    with open(LANG, encoding='utf-8') as f:
        lang = json.load(f)
    lang.update(TEXT)
    for board, (npc, name, reqs, exchange) in BOARDS.items():
        low = min(r['rank'] for r in reqs)
        urgents = [urgent(b, lv, low) for b, lv, *_ in BOSSES[board]]
        write(os.path.join(RPG, 'guild', board + '.json'), dict(requests=reqs + more_requests(board, reqs) + EXTRA.get(board, []) + urgents, exchange=exchange, home=HOME[board]))
        lang['board.mmmo.' + board] = name
        clerks = npc if isinstance(npc, tuple) else (npc,)
        quests = boss_quests(board, clerks[0], lang)
        for one in clerks:
            dialogue(one, board, lang)
            boss_dialogue(one, quests, lang)
    write(LANG, lang)
    print('guild: %d boards' % len(BOARDS))


if __name__ == '__main__':
    main()
