#!/usr/bin/env python3
"""スキルボード(依頼者の決定 2026-12-06。docs/notes/p4-skill-board.md)の盤の JSON と文を 1 か所から書く。

盤: 全員で共通の六角の盤(軸座標 q, r。中心から 12 マスまで = 469 マス)。
  - 輪: 中心からの距離 1〜5 = 内(リーフェ・エルダ)、6〜9 = 中(カルム・グラシエ)、10〜12 = 外(ノクト・灰都)。
    内 90・中 180・外 198 マス。点は Lv20 で約 38、Lv40 で約 78、Lv60 で約 118。
  - 区画: 6 つ。上から時計回りに 騎士・戦士・弓手・暗殺者・魔導士・召喚士。職の出発点は自分の区画の距離 2。
  - マス: ステータス(レベルの点 1 で 1 点。今の振り分けの 1 点と同じ)・パッシブ(強化石。内 1・中 3・外 6 個)・
          ゲームチェンジャー(強化石。中 10・外 20 個。私の判断の仮の値)・通り道(中心と出発点。0)。
  - 区画ごとのステータス: 主 6 割・副 4 割(私の判断)。パッシブは効き目の種類で区画を、覚えるレベルで輪を決める。
書く物: data/mmmo/rpg/skill_board/board.json、ja_jp.json の board.mmmo.*。
"""
import glob
import json
import math
import os
import random

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ROOT, 'src/main/resources/assets/mmmo/lang/ja_jp.json')
OUT = os.path.join(RPG, 'skill_board', 'board.json')

RADIUS = 16   # 12 → 16(依頼者 2026-12-07「もっと大きくていい」: 固有の筋の場所を作る)
RING_OF = lambda d: 0 if d == 0 else 1 if d <= 6 else 2 if d <= 11 else 3
RING_RANGE = {1: (3, 6), 2: (7, 11), 3: (12, 16)}
CLASSES = ['knight', 'warrior', 'archer', 'assassin', 'mage', 'summoner']   # 上から時計回り
STATS = {'knight': ('def', 'str'), 'warrior': ('str', 'agi'), 'archer': ('dex', 'agi'),
         'assassin': ('agi', 'dex'), 'mage': ('int', 'dex'), 'summoner': ('int', 'def')}
PRIMARY = 0.6
PASSIVE_COST = {1: 3, 2: 5, 3: 7}       # 依頼者 2026-12-07(もとは強化石 1・3・6)
KEYSTONE_COST = {2: 15, 3: 25}          # 依頼者 2026-12-07(もとは強化石 10・20 → 20・40 → 15・25)
# 固有の筋(依頼者 2026-12-07「全部ゲームチェンジャーと同じ扱い、内側は 10」「取れるけど効果はない」「上級職も入れる」)
UNIQUE_COST = {1: 10, 2: 15, 3: 25}
# パッシブとゲームチェンジャーは、その輪の地域のレイドボスの魂石でしか取れない(依頼者 2026-12-07)。
# 輪ごとに 2 体: [弱いボス, 強いボス]。同じ輪の中で強いと思う効果(私の判断)を強いボスの石にする(依頼者「主観で強いと思う効果の方を強いボスの石に」)。
RING_LORDS = {1: ['star_ram', 'mask_owl'], 2: ['vessel_colossus', 'frost_wyvern'], 3: ['grudge_whale', 'crater_dragon']}
STRONG = {
    # 内の輪(仮面の大梟): 条件付きで大きい物・守りの要・クリティカルの伸び
    'normal_14', 'normal_80', 'normal_83', 'normal_24', 'normal_81', 'normal_84', 'normal_64', 'normal_13', 'normal_06', 'normal_16', 'normal_10', 'normal_82', 'normal_79',
    # 中の輪(氷晶の飛竜)
    'normal_100', 'normal_90', 'normal_88', 'normal_89', 'normal_91', 'normal_85', 'normal_29', 'normal_63', 'normal_87', 'normal_48', 'normal_93', 'normal_26',
    'normal_46', 'normal_92', 'normal_61', 'normal_44', 'normal_25', 'ks_torrent', 'ks_berserk', 'ks_shadow',
    # 外の輪(火口の竜)
    'normal_58', 'normal_95', 'normal_99', 'normal_96', 'normal_62', 'normal_97', 'normal_50', 'normal_98', 'normal_57', 'normal_94', 'ks_sure', 'ks_gamble', 'ks_lone',
    'ks_beast',
}
START_DIST, MID_KS_DIST, OUTER_KS_DIST = 2, 9, 14
# 後から足したゲームチェンジャー(区画, id, 名前, 文)。外の輪の距離 OUTER_KS_DIST、区画の真ん中のステータスのマスを置き換える(ほかのマスの並びは変えない)
# 獣の血(依頼者の決定 2026-12-08「変身はスキルにして」「ゲームチェンジャースキル」「外の輪に 1 つ足す」「覚える時に獣を選ぶ」。区画と石は私の判断)
KEYSTONES_EXTRA = [
    ('warrior', 'ks_beast', '獣の血', 'スキル「獣化」を覚える(取る時に獣を 1 つ選ぶ: 狼・大猿・大蜘蛛・猛獣)\n獣化の枠で変身・解除。変身の間はほかの枠が獣の技、左クリックは獣の攻撃\n代償: 変身の間 マナを毎秒 最大の 3% 使う'),
]

# 盤に移さない(街で売る)通常パッシブ: 暮らしに効く物(依頼者「一旦それで」2026-12-06。Claude Sheets の表)
LIFE = {'special:wear', 'special:swim', 'special:shop_sell', 'special:shop_buy', 'special:rest_still', 'special:rest_mana', 'special:rest_hp',
        'special:rest', 'special:pickup', 'special:night_eye', 'special:meal_time', 'special:gather_star', 'special:gather', 'special:fall',
        'special:breath', 'affix:xp_bonus', 'affix:loot_bonus', 'stat:speed', 'special:gather_rare', 'special:gather_double', 'special:gather_sense', 'guard:low_self30'}

# 効き目の種類 → 区画(私の判断)
THEME = {
    'knight': ['guard:', 'stat:hp', 'special:guard_mana', 'special:guard_mana_back', 'special:guardian', 'special:revive_guard',
               'affix:elemental_defense', 'affix:earth_defense', 'affix:fire_defense', 'affix:water_defense', 'special:status_resist'],
    'warrior': ['hit:normal', 'hit:weapon_sword', 'hit:weapon_spear', 'hit:near', 'hit:full_target', 'hit:low_target', 'kill:hp',
                'special:streak_speed', 'hit:defense', 'special:heal_gauge'],
    'archer': ['hit:far', 'hit:weapon_bow', 'special:quick_draw', 'special:far_crit', 'hit:airborne', 'hit:falling', 'hit:night'],
    'assassin': ['stat:crit_chance', 'stat:crit_damage', 'hit:behind', 'hit:after_dodge', 'special:dodge_speed', 'special:dodge_mana',
                 'stat:evasion', 'special:prey_crit', 'hit:weapon_dagger', 'special:elite_crit_damage', 'special:dual_cap', 'special:parry_next'],
    'mage': ['hit:skill', 'stat:mana', 'stat:mana_regen', 'special:cooldown', 'special:skill_refund', 'affix:elemental_damage',
             'hit:weapon_staff', 'affix:spell_cost_1', 'special:empty_regen', 'special:gauge', 'kill:mana'],
    'summoner': ['special:heal_bonus', 'special:heal_mana', 'hit:status', 'special:status_kill_hp', 'special:status_damage', 'hit:undead',
                 'affix:life_steal', 'affix:hp_regen'],
}

# ゲームチェンジャー(依頼者の決定 2026-12-06。数値は仮)
KEYSTONES_MID = {   # 区画 → (id, 名前, 文)
    'knight': ('ks_bulwark', '不動', 'ガードで受けると体力 5% 回復(1 秒に 1 回)\n代償: ドッジのマナ +50%'),
    'warrior': ('ks_berserk', '狂戦の血', '体力が減るほど与える傷が増える(最大 +40%)\n代償: 受ける回復 −40%・クリティカル倍率 −20%'),
    'archer': ('ks_deadeye', '一射入魂', '溜め切った矢の傷 +50%\n代償: 溜めない矢の傷 −40%・クリティカル倍率 −25%'),
    'assassin': ('ks_shadow', '影の刃', '背後からのクリティカル率 +30%\n代償: 正面から与える傷 −20%・いつも 与える傷 −15%'),
    'mage': ('ks_torrent', '魔力の奔流', 'スキル 与える傷 +25%\n代償: スキルのマナ +40%・クリティカル倍率 −12.5%'),
    'summoner': ('ks_horde', '群れの主', '召喚の数 +1\n代償: 自分の与える傷 −50%'),
}
KEYSTONES_OUTER = [   # 区画の境目に 1 つずつ(騎士と戦士の間から時計回り)
    ('ks_gamble', 'クリティカルの賭け', 'クリティカル率 +30%\n代償: クリティカルでない傷 −50%・いつも 与える傷 −15%'),
    ('ks_sure', '確かな一撃', '与える傷 +40%\n代償: クリティカルしない・クリティカル倍率 −20%'),
    ('ks_blood', '血の契約', '最大HP +20%\n代償: スキルのマナの代わりに体力を払う'),
    ('ks_iron', '鉄の誓い', '受ける傷 −25%\n代償: ドッジが短いガードに変わる'),
    ('ks_instant', '刹那', 'パリィの受付の長さ +100%\n代償: ガードできない'),
    ('ks_lone', '孤高', '近くに仲間が居ない時 与える傷 +20%・受ける傷 −20%\n代償: 仲間が居ると効かない・クリティカル倍率 −10%'),
]


def dist(q, r):
    return (abs(q) + abs(r) + abs(q + r)) // 2


def pixel(q, r):
    return math.sqrt(3) * (q + r / 2), 1.5 * r


def angle(q, r):
    x, y = pixel(q, r)
    return math.degrees(math.atan2(y, x))


def sector(q, r):
    """区画の番号(0 = 上 = 騎士、時計回り)。中心は -1。"""
    if q == 0 and r == 0:
        return -1
    x = (angle(q, r) + 90) / 60
    f = math.floor(x)
    if abs(x - f - 0.5) < 1e-6:   # 区画の境の線の上のマスは、距離の偶奇で左右へ分ける(片側に寄らないように。ui/BoardView.sector と同じ)
        return int(f + dist(q, r) % 2) % 6
    return int(math.floor(x + 0.5)) % 6


def cell_near(d, ang, cells):
    """距離 d のマスのうち、角度 ang に一番近い物。"""
    cand = [c for c in cells if dist(*c) == d]
    return min(cand, key=lambda c: (abs((angle(*c) - ang + 180) % 360 - 180), c))


def nid(q, r):
    return 'n%d_%d' % (q, r)


def board_passives(lang):
    out = []
    for f in sorted(glob.glob(os.path.join(RPG, 'passives', 'normal_*.json'))):
        i = os.path.basename(f)[:-5]
        d = json.load(open(f, encoding='utf-8'))
        keys = {'%s:%s' % (e['type'], e.get('key', '')) for e in d['effects']}
        if keys <= LIFE:
            continue
        home = None
        for c in CLASSES:
            if any(k.startswith(t) if t.endswith(':') else k == t for t in THEME[c] for k in keys):
                home = c
                break
        if home is None:
            raise SystemExit('区画の決まらないパッシブ: %s %s' % (i, keys))
        lv = d.get('level', 1)
        ring = 1 if lv <= 20 else 2 if lv <= 40 else 3
        out.append((i, home, ring))
    return out


def hexd(a, b):
    return dist(a[0] - b[0], a[1] - b[1])


def jobs_of(base):
    """区画の職: 基本職と、その上級職(3 つ。名前の順)。"""
    adv = sorted(os.path.basename(f)[:-5] for f in glob.glob(os.path.join(RPG, 'jobs', '*.json'))
                 if json.load(open(f, encoding='utf-8')).get('base') == base)
    return [base] + adv


def job_skills(job):
    """固有の筋に並べるスキル: 基本職は固有スキル(classes の skills)、上級職は職のスキル(jobs の skills)。"""
    f = os.path.join(RPG, 'classes', job + '.json')
    if not os.path.exists(f):
        f = os.path.join(RPG, 'jobs', job + '.json')
    return list(json.load(open(f, encoding='utf-8'))['skills'])


# 同じ部品が重なっていた技の部品(依頼者 2026-12-08「別の部品案」→ 案のまま。並びは 1 = 威力の枠・2 = クールタイムの枠・3 = 形の枠。skillboard/UniqueLines)
PARTS = {
    'dragon_song': ('mana', 'cooldown', 'effect'), 'paladin_consecrate': ('mana', 'cooldown', 'effect'), 'puppet_repair': ('mana', 'cooldown', 'effect'),
    'paladin_judge': ('scale', 'cooldown', 'radius'),   # 裁きの輪(2026-12-12。聖別が奥義になって空いた枠)
    'necro_eternal': ('mana', 'cooldown', 'effect'), 'bone_roar': ('cooldown', 'effect', 'duration'), 'magi_arm': ('cooldown', 'effect', 'duration'),
    'berserk_roar': ('cooldown', 'hp_cost', 'duration'), 'magi_guard': ('cooldown', 'mana_cost', 'duration'), 'sage_ward': ('mana', 'cooldown', 'radius'),
    'spirit_call': ('mana', 'cooldown', 'duration'), 'summon_beast': ('mana', 'cooldown', 'duration'), 'summon_crystal': ('mana', 'cooldown', 'duration'),
    'necro_raise': ('mana', 'cooldown', 'count'), 'puppet_call': ('cooldown', 'puppet_hp', 'puppet_power'),
    'dual_flurry': ('scale', 'cooldown', 'radius'), 'necro_burst': ('scale', 'cooldown', 'radius'), 'dragoon_wing': ('mana', 'cooldown', 'duration'),
    'blade_walk': ('scale', 'cooldown', 'evade'), 'sniper_shot': ('scale', 'cooldown', 'crit'),
    # 切り替えだけの技は、職の固有パッシブの部品(1 マスごとに重なる)
    'spirit_shift': ('cooldown', 'weak', 'weak'), 'puppet_mode': ('cooldown', 'puppet_hp', 'puppet_hp'), 'blade_swap': ('mana', 'blade_time', 'blade_time'),
    'spirit_shield': ('cooldown', 'guard_after', 'guard_after'),
}


def part_of(skill, ring):
    """部品(skillboard/UniqueLines.STEP と揃える)。1 = 威力(魔法は マナ)、2 = クールタイム、3 = スキルの形に合う物。"""
    if skill in PARTS:
        return PARTS[skill][ring - 1]
    d = json.load(open(os.path.join(RPG, 'skills', skill + '.json'), encoding='utf-8'))
    spell = ':' in d.get('spell', '')   # Iron's Spells の魔法だけ(名前に : がある)。自作の技の spell は技の名前で、魔法のレベルが効かない(2026-12-07 に直した)
    has_scale = d.get('scale', 0) * (d.get('count', 1) if d.get('effect') == 'projectile' else 1) > 1 and not spell   # 威力(弾は 1 発 × 数)1 以下は攻撃の技でない(召喚・歌・構えなど。召喚は scale を読まない): 威力の部品は付けない(依頼者の指示 2026-12-07)
    has_mana, has_cd = d.get('mana', 0) > 0, d.get('cooldown', 0) > 0
    fallback = 'scale' if has_scale else 'mana' if has_mana else 'cooldown'   # 威力の無い技(駆けつけ・入れ替えなど)は効く物へ(2026-12-07)
    if ring == 1:
        return 'scale' if has_scale else 'mana' if has_mana else 'cooldown'
    if ring == 2:
        return 'cooldown' if has_cd else 'mana' if has_mana else fallback
    if spell:
        return 'spell'
    # 技の形ごとに、定義の値を読む物だけ(読まない形は威力にする。2026-12-07: 死霊術の爆ぜの範囲・職の技の状態異常は定数で、効かなかった)
    eff = d.get('effect', '')
    if d.get('status') and eff in ('area', 'trick'):
        return 'status'
    if d.get('duration', 0) > 0 and eff in ('job', 'trick', 'taunt'):
        return 'duration'
    if d.get('count', 1) > 1 and eff == 'projectile':
        return 'count'
    if d.get('radius', 0) > 0 and eff in ('area', 'trick', 'job'):
        return 'radius'
    return fallback


def main():
    lang = json.load(open(LANG, encoding='utf-8'))
    rnd = random.Random(20261206)
    cells = [(q, r) for q in range(-RADIUS, RADIUS + 1) for r in range(-RADIUS, RADIUS + 1) if dist(q, r) <= RADIUS]
    kind = {}
    value = {}
    owner = {}
    # 中心・出発点・ゲームチェンジャー
    kind[(0, 0)] = 'path'
    value[(0, 0)] = ''
    for k, c in enumerate(CLASSES):
        ang = -90 + 60 * k
        s = cell_near(START_DIST, ang, cells)
        kind[s], value[s] = 'start', c
        m = cell_near(MID_KS_DIST, ang, cells)
        kind[m], value[m] = 'keystone', KEYSTONES_MID[c][0]
        o = cell_near(OUTER_KS_DIST, ang + 30, cells)
        kind[o], value[o] = 'keystone', KEYSTONES_OUTER[k][0]
    # 固有の筋(2026-12-07): 職ごとに区画の中を外へ伸びる線。スキルごとに輪 1 つにつき部品 1 つ(UNIQUE_PARTS)
    for k, base in enumerate(CLASSES):
        c0 = -90 + 60 * k
        for job, ang in zip(jobs_of(base), (c0 - 8, c0 - 24, c0 + 8, c0 + 24)):
            skills = job_skills(job)
            # 部品の輪: 基本職は 内 = 部品 1・中 = 2・外 = 3。上級職(Lv30 から = 中の輪の地域から)は 中 = 1・外 = 2 と 3(私の判断: 内の輪をステータスの道に残す)
            parts = {1: [1], 2: [2], 3: [3]} if job == base else {1: [], 2: [1], 3: [2, 3]}
            for ring in (1, 2, 3):
                lo, hi = RING_RANGE[ring]
                todo = [(sk, part) for part in parts[ring] for sk in skills]
                n = len(todo)
                for i, (sk, part) in enumerate(todo):
                    d = int(round(lo + (i + 1) * (hi - lo) / (n + 1)))
                    free = [c for c in cells if c not in kind and RING_OF(dist(*c)) == ring and sector(*c) == k]
                    cell = min(free, key=lambda c: (abs(dist(*c) - d) * 2 + abs((angle(*c) - ang + 180) % 360 - 180) / 8, c))
                    kind[cell], value[cell] = 'unique', '%s|%s|%s' % (job, sk, part_of(sk, part))
                    owner[cell] = job
    # パッシブ: 各区画・各輪に均等に散らす(依頼者 2026-12-07「偏りすぎ」→「各区画・各輪に均等に。区画の主題は保ちつつ近すぎないように」)
    plist = board_passives(lang)
    count = {}
    for ring in (1, 2, 3):
        here = [x for x in plist if x[2] == ring]
        base, extra = divmod(len(here), 6)
        demand = {s2: sum(1 for _, h, _ in here if CLASSES.index(h) == s2) for s2 in range(6)}
        plus = set(sorted(range(6), key=lambda s2: (-demand[s2], s2))[:extra])   # 余りの 1 つは、主題のパッシブが多い区画へ
        quota = {s2: base + (1 if s2 in plus else 0) for s2 in range(6)}
        for i, home, rg in here:
            si = CLASSES.index(home)
            order = sorted(range(6), key=lambda s2: (min((s2 - si) % 6, (si - s2) % 6), s2))
            sec = next(s2 for s2 in order if count.get((s2, ring), 0) < quota[s2])
            count[(sec, ring)] = count.get((sec, ring), 0) + 1
            pool = [c for c in cells if c not in kind and RING_OF(dist(*c)) == ring and sector(*c) == sec]
            special = [c for c in kind if kind[c] in ('passive', 'keystone', 'start', 'unique')]

            def gap(c):
                return min((hexd(c, o) for o in special), default=99)
            best = max(gap(c) for c in pool)
            c = rnd.choice(sorted(x for x in pool if gap(x) == best))
            kind[c], value[c] = 'passive', i
    # 残りはステータス
    for c in cells:
        if c in kind:
            continue
        cls = CLASSES[sector(*c)]
        a, b = STATS[cls]
        kind[c], value[c] = 'stat', (a if rnd.random() < PRIMARY else b)
    for home, i, _, _ in KEYSTONES_EXTRA:
        ang = -90 + 60 * CLASSES.index(home)
        c = min((c for c in cells if dist(*c) == OUTER_KS_DIST and kind[c] == 'stat'), key=lambda c: (abs((angle(*c) - ang + 180) % 360 - 180), c))
        kind[c], value[c] = 'keystone', i
    nodes = []
    for c in sorted(cells, key=lambda c: (dist(*c), c)):
        ring = RING_OF(dist(*c))
        k = kind[c]
        cost = 1 if k == 'stat' else PASSIVE_COST[ring] if k == 'passive' else KEYSTONE_COST.get(ring, 0) if k == 'keystone' else UNIQUE_COST[ring] if k == 'unique' else 0
        node = dict(id=nid(*c), q=c[0], r=c[1], ring=ring, kind=k, value=value[c], cost=cost)
        if k in ('passive', 'keystone'):
            node['stone'] = RING_LORDS[ring][1 if value[c] in STRONG else 0]
        if k == 'unique':   # 基本職の筋 = 弱い方のボス、上級職の筋 = 強い方のボス(私の判断)
            node['stone'] = RING_LORDS[ring][0 if owner[c] in CLASSES else 1]
        nodes.append(node)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, 'w', encoding='utf-8') as f:
        json.dump(dict(radius=RADIUS, nodes=nodes), f, ensure_ascii=False, indent=1)
        f.write('\n')
    # 文
    # ゲームチェンジャーの文は元の場所で書き直す(消してから足すと最後へ回る。2026-12-08)。もう無い物だけ消す
    for k in [k for k in lang if k.startswith('board.mmmo.ks.') and k.split('.')[3] not in {i for i, *_ in list(KEYSTONES_MID.values()) + KEYSTONES_OUTER + [x[1:] for x in KEYSTONES_EXTRA]}]:   # 後から足した物も残す(2026-12-09: 獣の血の文が最後へ回っていた)
        del lang[k]
    for i, name, desc in list(KEYSTONES_MID.values()) + KEYSTONES_OUTER + [x[1:] for x in KEYSTONES_EXTRA]:
        lang['board.mmmo.ks.' + i] = name
        lang['board.mmmo.ks.%s.desc' % i] = desc
    lang.update({
        'board.mmmo.ring.1': '内の輪(リーフェ・エルダ)',
        'board.mmmo.ring.2': '中の輪(カルム・グラシエ)',
        'board.mmmo.ring.3': '外の輪(ノクト・灰都)',
        'board.mmmo.open': 'スキルボード',
        'board.mmmo.title': 'スキルボード',
        'board.mmmo.head': '残りの点 %s ・ 強化石 %s ・ %s まで',
        'board.mmmo.hint': '押す: 取る ・ ドラッグ: 動かす ・ ホイール: 大きさ',
        'board.mmmo.stat': '%s +1',
        'board.mmmo.keystone': 'ゲームチェンジャー「%s」',
        'board.mmmo.start': '%s の出発点',
        'board.mmmo.path': '盤の中心',
        'board.mmmo.cost_points': 'レベルの点 %s',
        'board.mmmo.cost_stones': '強化石 %s 個',
        'board.mmmo.look.taken': '取った',
        'board.mmmo.look.open': '押すと取れる',
        'board.mmmo.look.next_short': '点か石が足りない',
        'board.mmmo.look.far': '隣を取ると取れる',
        'board.mmmo.look.locked': '輪が閉じている',
        'board.mmmo.result.taken': 'もう取ったマス',
        'board.mmmo.result.unknown': '無いマス',
        'board.mmmo.result.locked': 'その輪はまだ開いていない',
        'board.mmmo.result.not_next': '取ったマスの隣だけ取れる',
        'board.mmmo.result.no_points': 'レベルの点が足りない',
        'board.mmmo.result.no_stones': '強化石が足りない',
        'board.mmmo.result.no_class': 'まだクラスが無い',
        'board.mmmo.migrated': 'スキルボードが入った: 振った点を全部戻した(メニューの状態の頁の「スキルボード」で振り直す)',
        'board.mmmo.book_to_stone': '盤へ移ったパッシブの書を、強化石 %s 個に替えた',
        # 見た目の作り直し(2026-12-07。docs/notes/p4-skill-board-look.md)
        'board.mmmo.center': '出発点へ',
        'board.mmmo.ring_head': '開いた輪',
        'board.mmmo.ring_short.1': '内の輪',
        'board.mmmo.ring_short.2': '中の輪',
        'board.mmmo.ring_short.3': '外の輪',
        'board.mmmo.lock': '%s は %s と %s を倒すと開く',
        'board.mmmo.points': 'レベルの点',
        'board.mmmo.stones': '強化石',
        'board.mmmo.none': 'マスに乗せるか押すと、中身がここに出る',
        'board.mmmo.kind.stat': 'ステータス',
        'board.mmmo.kind.passive': 'パッシブ',
        'board.mmmo.kind.keystone': 'ゲームチェンジャー',
        'board.mmmo.kind.start': '出発点',
        'board.mmmo.kind.path': '通り道',
        'board.mmmo.confirm': 'もう一度押すと取る',
        'board.mmmo.route': '%s マス・点 %s・石 %s',
        # レイドボスの魂石と区画の褒美(2026-12-07)
        # 固有の筋(2026-12-07)
        'board.mmmo.kind.unique': '専用強化',
        'board.mmmo.unique.name': '%s:%s',
        'board.mmmo.unique.desc': '%s(効くのは %s だけ)',
        'board.mmmo.part_name.scale': '威力',
        'board.mmmo.part_name.mana': 'マナ',
        'board.mmmo.part_name.cooldown': 'クールタイム',
        'board.mmmo.part_name.spell': '魔法のレベル',
        'board.mmmo.part_name.status': '状態異常',
        'board.mmmo.part_name.duration': '持続',
        'board.mmmo.part_name.count': '数',
        'board.mmmo.part_name.radius': '範囲',
        'board.mmmo.part_name.effect': '効き目',
        'board.mmmo.part_name.hp_cost': '払う体力',
        'board.mmmo.part_name.mana_cost': 'マナで受ける量',
        'board.mmmo.part_name.blade_time': '刃の残る時間',
        'board.mmmo.part_name.evade': '跳んだ後の回避',
        'board.mmmo.part_name.mark': '印の長さ',
        'board.mmmo.part_name.guard_after': '砕いた後の守り',
        'board.mmmo.part_name.weak': '弱点の傷',
        'board.mmmo.part_name.puppet_hp': '傀儡の体力',
        'board.mmmo.part_name.puppet_power': '傀儡の傷',
        'board.mmmo.part_name.crit': 'クリティカル率',
        'board.mmmo.part.scale': '威力 +%s%%',
        'board.mmmo.part.mana': 'マナ −%s%%',
        'board.mmmo.part.cooldown': 'クールタイム −%s%%',
        'board.mmmo.part.spell': '魔法のレベル +%s',
        'board.mmmo.part.status': '状態異常の長さ +%s%%',
        'board.mmmo.part.duration': '持続 +%s%%',
        'board.mmmo.part.count': '数 +%s',
        'board.mmmo.part.radius': '範囲 +%s%%',
        'board.mmmo.part.effect': '効き目 +%s%%',
        'board.mmmo.part.hp_cost': '払う体力 −%s%%',
        'board.mmmo.part.mana_cost': 'マナで受ける量 −%s%%',
        'board.mmmo.part.blade_time': '刃の残る時間 +%s%%',
        'board.mmmo.part.evade': '跳んだ後 2 秒 回避率 +%s%%',
        'board.mmmo.part.mark': '印の長さ +%s%%',
        'board.mmmo.part.guard_after': '砕いた後 5 秒 受ける傷 −%s%%',
        'board.mmmo.part.weak': '精霊と四大の嵐の弱点の傷 +%s%%',
        'board.mmmo.part.puppet_hp': '傀儡の体力 +%s%%',
        'board.mmmo.part.puppet_power': '傀儡の与える傷 +%s%%',
        'board.mmmo.part.crit': 'クリティカル率 +%s%%',
        'board.mmmo.rebuilt': 'スキルボードを作り直したので、盤を空にして、レベルの点・強化石・魂石を全部返した。',
        'board.mmmo.lord_stone_got': '%s を %s 個 手に入れた',
        'board.mmmo.cost_lord': '%1$s %3$s / %2$s 個',   # 魂石の名前・持っている数 / 要る数
        'board.mmmo.totals': '取ったマス',
        'board.mmmo.total_passive': 'パッシブ %s',
        'board.mmmo.total_keystone': 'ゲームチェンジャー %s',
    })
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    cnt = {}
    for n in nodes:
        cnt[(n['ring'], n['kind'])] = cnt.get((n['ring'], n['kind']), 0) + 1
    print('nodes', len(nodes), sorted(cnt.items()))


if __name__ == '__main__':
    main()
