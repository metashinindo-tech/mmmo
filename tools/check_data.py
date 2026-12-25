"""データと素材の検査。python3 tools/check_data.py(問題があれば一覧を出して終了コード 1)

ビルドでは見つからない「登録漏れ・参照切れ」を機械で見つける(KNOWHOW §5.3)。変更ごとに build と一緒に実行する。
検査を足す時は check_ で始まる関数を書く(自動で呼ばれる)。data/mmmo/rpg/ に新しい種類を足したら、その参照の検査もここに足す。
"""
import glob
import json
import os
import re
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RES = os.path.join(ROOT, 'src/main/resources')
ASSETS = os.path.join(RES, 'assets/mmmo')
RPG = os.path.join(RES, 'data/mmmo/rpg')
JAVA = os.path.join(ROOT, 'src/main/java/com/mmmo')

HIT_GRADES = ('light', 'heavy', 'ultimate')


def rel(p):
    return os.path.relpath(p, ROOT).replace(os.sep, '/')


def load(p):
    with open(p, encoding='utf-8') as f:
        return json.load(f)


def java(path):
    with open(os.path.join(JAVA, path), encoding='utf-8') as f:
        src = f.read()
    if path.endswith('ModItems.java'):
        # ダンジョンの鍵と主の証はダンジョンの名前で回して登録する(world/DungeonKeys.IDS)。検査のために名前を展開する
        ids = re.findall(r'"(\w+)"', re.search(r'IDS = List\.of\(([^)]*)\)', java('world/DungeonKeys.java')).group(1))
        for pre in ('key_', 'token_'):
            src = src.replace('ITEMS.register("%s" + d,' % pre, ' '.join('ITEMS.register("%s%s",' % (pre, d) for d in ids))
        # 製作の地域の装備・料理・薬は地域と種類で回して登録する(craft/CraftedGear)。検査のために名前を展開する
        cg = java('craft/CraftedGear.java')
        lists = {k: re.findall(r'"(\w+)"', re.search(r'%s = List\.of\(([^)]*)\)' % k, cg).group(1)) for k in ('REGIONS', 'WEAPONS', 'ARMORS', 'ACCESSORIES', 'MEALS', 'POTIONS')}
        kinds = lists['WEAPONS'] + lists['ARMORS'] + lists['ACCESSORIES'] + lists['MEALS'] + lists['POTIONS']
        src += ' '.join('ITEMS.register("%s_%s",' % (r, k) for r in lists['REGIONS'] for k in kinds)
        # 記念品は達成の名前で回して登録する(trophy/Trophies の定数)。検査のために名前を展開する
        tids = re.findall(r'[A-Z_]+ = "(\w+)"', re.search(r'public static final String (CARD_MASTER[^;]*);', java('trophy/Trophies.java')).group(1))
        src = src.replace('ITEMS.register("trophy_" + id,', ' '.join('ITEMS.register("trophy_%s",' % t for t in tids))
        # 草の種は採集ポイントの名前で回して登録する(house/Seeds.NODES)
        nodes = re.findall(r'"(\w+)"', re.search(r'NODES = List\.of\(([^)]*)\)', java('house/Seeds.java')).group(1))
        src = src.replace('ITEMS.register("seed_" + node,', ' '.join('ITEMS.register("seed_%s",' % n for n in nodes))
    return src


def check_json_syntax():
    """全部の JSON が読めること、同じキーを2回書いていないこと。"""
    errs = []

    def no_dup(pairs):
        keys = [k for k, _ in pairs]
        dup = {k for k in keys if keys.count(k) > 1}
        if dup:
            raise ValueError('同じキーが2回ある: %s' % ', '.join(sorted(dup)))
        return dict(pairs)
    for p in glob.glob(os.path.join(RES, '**/*.json'), recursive=True) + glob.glob(os.path.join(RES, '**/*.mcmeta'), recursive=True):
        try:
            with open(p, encoding='utf-8') as f:
                json.load(f, object_pairs_hook=no_dup)
        except ValueError as e:
            errs.append('%s: %s' % (rel(p), e))
    return errs


def check_lang():
    """言語は ja_jp.json だけ。字幕・設定のキーが揃っていること。"""
    errs = []
    langs = sorted(os.path.basename(p) for p in glob.glob(os.path.join(ASSETS, 'lang/*.json')))
    if langs != ['ja_jp.json']:
        errs.append('lang は ja_jp.json だけにする: %s' % langs)
        return errs
    lang = load(os.path.join(ASSETS, 'lang/ja_jp.json'))
    for ev, entry in load(os.path.join(ASSETS, 'sounds.json')).items():
        sub = entry.get('subtitle')
        if sub and sub not in lang:
            errs.append('lang: 字幕 %s(音 %s)が無い' % (sub, ev))
    for key in re.findall(r'define(?:InRange)?\("(\w+)"', java('core/config/ClientConfig.java')):
        if 'mmmo.configuration.' + key not in lang:
            errs.append('lang: 設定 mmmo.configuration.%s が無い' % key)
    if 'itemGroup.mmmo.main' not in lang:
        errs.append('lang: itemGroup.mmmo.main が無い')
    for kind, cls in (('item', 'ModItems'), ('block', 'ModBlocks'), ('entity', 'ModEntityTypes')):
        for name in re.findall(r'\.register(?:Item|Block|SimpleItem|SimpleBlock)?\(\s*"([a-z0-9_/.]+)"', java('core/registry/%s.java' % cls)):
            if '%s.mmmo.%s' % (kind, name) not in lang:
                errs.append('lang: %s.mmmo.%s が無い' % (kind, name))
    return errs


def check_sounds():
    """sounds.json・音のファイル・ModSounds の名前が一致すること。"""
    errs = []
    sounds = load(os.path.join(ASSETS, 'sounds.json'))
    for ev, entry in sounds.items():
        for s in entry.get('sounds', []):
            name = s['name'] if isinstance(s, dict) else s
            ns, path = name.split(':') if ':' in name else ('minecraft', name)
            if ns == 'mmmo' and not os.path.exists(os.path.join(ASSETS, 'sounds', path + '.ogg')):
                errs.append('sounds.json: %s の音 %s.ogg が無い' % (ev, path))
    registered = set(re.findall(r'sound\("([a-z0-9_.]+)"\)', java('core/registry/ModSounds.java')))
    for ev in sorted(registered - set(sounds)):
        errs.append('ModSounds: %s が sounds.json に無い(tools/gen_sounds.py に足す)' % ev)
    for ev in sorted(set(sounds) - registered):
        errs.append('sounds.json: %s が ModSounds に無い' % ev)
    return errs


def check_particles():
    """粒子: 登録・絵の一覧・絵・見た目の登録が揃っていること。"""
    errs = []
    registered = set(re.findall(r'PARTICLES\.register\("([a-z0-9_]+)"', java('core/registry/ModParticles.java')))
    setup = java('client/ClientSetup.java')
    for name in sorted(registered):
        p = os.path.join(ASSETS, 'particles', name + '.json')
        if not os.path.exists(p):
            errs.append('particles/%s.json が無い' % name)
            continue
        for tex in load(p).get('textures', []):
            ns, path = tex.split(':')
            if ns == 'mmmo' and not os.path.exists(os.path.join(ASSETS, 'textures/particle', path + '.png')):
                errs.append('particles/%s.json: 絵 %s.png が無い' % (name, path))
        if 'ModParticles.%s.get()' % name.upper() not in setup:
            errs.append('ClientSetup.onParticles に %s の見た目の登録が無い(出した時に落ちる)' % name.upper())
    return errs


def check_ui_sprites():
    """UI の素材: UiSprites の名前の絵があり、九分割の指定が絵の大きさと合うこと。"""
    errs = []
    from PIL import Image
    for name in re.findall(r'Mmmo\.id\("([a-z0-9_/]+)"\)', java('client/ui/UiSprites.java')):
        png = os.path.join(ASSETS, 'textures/gui/sprites', name + '.png')
        if not os.path.exists(png):
            errs.append('UiSprites: %s.png が無い(tools/gen_ui.py)' % name)
            continue
        meta = png + '.mcmeta'
        if os.path.exists(meta):
            sc = load(meta)['gui']['scaling']
            w, h = Image.open(png).size
            if sc.get('type') == 'nine_slice' and (sc['width'], sc['height']) != (w, h):
                errs.append('%s: 九分割の指定 %sx%s が絵 %sx%s と違う' % (rel(meta), sc['width'], sc['height'], w, h))
    return errs


def check_motions():
    """動きの表: 動きのファイルがあり、時刻が 0.05 の倍数で順が正しく、長さがファイルと合うこと。"""
    errs = []
    table = load(os.path.join(ASSETS, 'animmodels/motions.json'))['motions']
    names = [m['name'] for m in table]
    for n in sorted({n for n in names if names.count(n) > 1}):
        errs.append('motions.json: %s が2回ある' % n)
    for m in table:
        p = os.path.join(ASSETS, 'animmodels/animations', m['name'] + '.json')
        if 'source' in m:
            # Epic Fight などの動きをそのまま使う行: 動きのファイルは元の jar にある。時刻は元の値のまま(0.05 の倍数とは限らない)
            if os.path.exists(p):
                errs.append('motions.json: %s は source %s から読むのに、自作の動きのファイルが残っている' % (m['name'], m['source']))
            if m['kind'] != 'attack':
                errs.append('motions.json: %s の source は attack にだけ使える' % m['name'])
            if m['grade'] not in HIT_GRADES:
                errs.append('motions.json: %s の grade %s は無い' % (m['name'], m['grade']))
            if not (0 <= m['antic'] <= m['pre_delay'] < m['contact'] <= m['recovery'] <= m['total']):
                errs.append('motions.json: %s の時刻の順が崩れている' % m['name'])
            continue
        if not os.path.exists(p):
            errs.append('motions.json: %s の動きのファイルが無い' % m['name'])
            continue
        if m['grade'] not in HIT_GRADES:
            errs.append('motions.json: %s の grade %s は無い' % (m['name'], m['grade']))
        keys = ['transition', 'total'] + (['antic', 'pre_delay', 'contact', 'recovery'] if m['kind'] in ('attack', 'shot', 'skill') else [])
        for k in keys:
            if abs(m[k] / 0.05 - round(m[k] / 0.05)) > 1e-6:
                errs.append('motions.json: %s の %s = %s は 0.05 の倍数にする' % (m['name'], k, m[k]))
        if m['kind'] in ('attack', 'shot', 'skill') and not (0 <= m['antic'] <= m['pre_delay'] < m['contact'] <= m['recovery'] <= m['total']):
            errs.append('motions.json: %s の時刻の順が崩れている' % m['name'])
        last = max(max(e['time']) for e in load(p)['animation'])
        if abs(last - m['total']) > 1e-4:
            errs.append('motions.json: %s の total %s が動きのファイルの長さ %s と違う' % (m['name'], m['total'], last))
    on_disk = {os.path.relpath(p, os.path.join(ASSETS, 'animmodels/animations'))[:-5].replace(os.sep, '/')
               for p in glob.glob(os.path.join(ASSETS, 'animmodels/animations/**/*.json'), recursive=True)}
    # 補助ファイル(data/ の下。武器軌跡の時刻)は動きではない。対になる動きがあり、時刻がその長さに収まること
    by_name = {m['name']: m for m in table}
    for n in sorted(x for x in on_disk if '/data/' in x):
        owner = n.replace('/data/', '/')
        if owner not in by_name:
            errs.append('animmodels/animations/%s.json: 対になる動き %s が無い' % (n, owner))
            continue
        for t in load(os.path.join(ASSETS, 'animmodels/animations', n + '.json')).get('trail_effects', []):
            if not 0 <= t.get('start_time', -1) < t.get('end_time', -1) <= by_name[owner]['total']:
                errs.append('animmodels/animations/%s.json: 軌跡の時刻が動きの長さ %s に収まらない' % (n, by_name[owner]['total']))
    on_disk = {x for x in on_disk if '/data/' not in x}
    for n in sorted(on_disk - set(names)):
        errs.append('animmodels/animations/%s.json が motions.json に無い(登録されない)' % n)
    return errs


def check_items():
    """アイテム: 登録した物に、模型・絵・名前があること。武器(WeaponItem)には説明文と Epic Fight の武器型の割り当てがあり、型が登録されていること。"""
    errs = []
    lang = load(os.path.join(ASSETS, 'lang/ja_jp.json'))
    src = java('core/registry/ModItems.java')
    presets = set(re.findall(r'PRESETS\.registerWeapon\("(\w+)"', java('combat/weapon/WeaponTypes.java')))
    for cls, name in re.findall(r'DeferredItem<(\w+)> \w+ = ITEMS\.register\w*\("(\w+)"', src):
        model = os.path.join(ASSETS, 'models/item', name + '.json')
        if not os.path.exists(model):
            errs.append('アイテム %s: models/item/%s.json が無い' % (name, name))
        else:
            for tex in load(model).get('textures', {}).values():
                ns, path = tex.split(':') if ':' in tex else ('minecraft', tex)
                if ns == 'mmmo' and not os.path.exists(os.path.join(ASSETS, 'textures', path + '.png')):
                    errs.append('アイテム %s: 絵 %s が無い' % (name, tex))
        if 'item.mmmo.' + name not in lang:
            errs.append('アイテム %s: 名前 item.mmmo.%s が無い' % (name, name))
        if cls == 'WeaponItem':
            if 'item.mmmo.%s.desc' % name not in lang:
                errs.append('武器 %s: 説明文 item.mmmo.%s.desc が無い' % (name, name))
            cap = os.path.join(ROOT, 'src/main/resources/data/mmmo/capabilities/weapons', name + '.json')
            if not os.path.exists(cap):
                errs.append('武器 %s: data/mmmo/capabilities/weapons/%s.json が無い(動きが付かない)' % (name, name))
            else:
                t = load(cap).get('type', '')
                if t.startswith('mmmo:') and t[5:] not in presets:
                    errs.append('武器 %s: 武器型 %s が WeaponTypes に無い' % (name, t))
    table = {m['name']: m for m in load(os.path.join(ASSETS, 'animmodels/motions.json'))['motions']}
    for n in re.findall(r'"(biped/[\w/]+)"', java('combat/weapon/WeaponTypes.java')):
        if n not in table:
            errs.append('WeaponTypes: 動き %s が動きの表に無い' % n)
    return errs


def check_item_skins():
    """武器の見た目の設定(Epic Fight の item_skins): 登録したアイテムの名前で、軌跡には根元・先端・粒子があること。"""
    errs = []
    items = set(re.findall(r'ITEMS\.register\w*\("(\w+)"', java('core/registry/ModItems.java')))
    for p in glob.glob(os.path.join(ASSETS, 'item_skins/*.json')):
        name, s = os.path.basename(p)[:-5], load(p)
        if name not in items:
            errs.append('%s: アイテム mmmo:%s が登録されていない' % (rel(p), name))
        t = s.get('trail')
        if t is not None and not all(k in t for k in ('begin_pos', 'end_pos', 'particle_type', 'texture_path')):
            errs.append('%s: trail に begin_pos / end_pos / particle_type / texture_path が揃っていない' % rel(p))
    return errs


def check_rpg_data():
    """data/mmmo/rpg/: 基準表と打撃演出の定義の形。"""
    errs = []
    base = load(os.path.join(RPG, 'balance/baseline.json'))
    for role in ('minion', 'elite', 'boss'):
        if role not in base.get('roles', {}):
            errs.append('balance/baseline.json: roles.%s が無い' % role)
    for g in HIT_GRADES:
        p = os.path.join(RPG, 'hit_feel', g + '.json')
        if not os.path.exists(p):
            errs.append('hit_feel/%s.json が無い' % g)
    # 店の品のレベルは数(前に ["nearest", 24] が入って、カルムの巻物屋が読み飛ばされていた)
    for p in glob.glob(os.path.join(RPG, 'shops/*.json')):
        for it in load(p).get('items', []):
            if 'level' in it and not isinstance(it['level'], int):
                errs.append('%s: 品 %s のレベルが数でない: %s' % (rel(p), it.get('item'), it['level']))
    # 武器の定義: アイテムが登録されていて、溜めと放つ動きが動きの表にあること
    table = {m['name']: m for m in load(os.path.join(ASSETS, 'animmodels/motions.json'))['motions']}
    items = set(re.findall(r'ITEMS\.register\w*\("(\w+)"', java('core/registry/ModItems.java')))
    for p in glob.glob(os.path.join(RPG, 'weapons/*.json')):
        name, w = os.path.basename(p)[:-5], load(p)
        if name not in items:
            errs.append('%s: アイテム mmmo:%s が登録されていない' % (rel(p), name))
        if table.get(w.get('charge'), {}).get('kind') != 'action':
            errs.append('%s: charge %s が動きの表の action に無い' % (rel(p), w.get('charge')))
        # mana_regen がある時は瞑想: 放つ動きは当たりの無い action
        heavy_kinds = ('action',) if 'mana_regen' in w else ('attack', 'shot')
        if table.get(w.get('heavy'), {}).get('kind') not in heavy_kinds:
            errs.append('%s: heavy %s が動きの表の %s に無い' % (rel(p), w.get('heavy'), ' / '.join(heavy_kinds)))
        if not w.get('heavy_scale_min', 0) <= w.get('heavy_scale_max', 0):
            errs.append('%s: heavy_scale_min が heavy_scale_max より大きい' % rel(p))
    # クラス: 初期の武器が登録されていて、名前があること
    lang = load(os.path.join(ASSETS, 'lang/ja_jp.json'))
    for p in glob.glob(os.path.join(RPG, 'classes/*.json')):
        name, c = os.path.basename(p)[:-5], load(p)
        if c.get('weapon', '').split(':')[-1] not in items:
            errs.append('%s: weapon %s が登録されていない' % (rel(p), c.get('weapon')))
        if 'class.mmmo.' + name not in lang:
            errs.append('%s: 名前 class.mmmo.%s が無い' % (rel(p), name))
    # 関所: 範囲に厚み(3 ブロック以上)があり、戻す場所が範囲の外にあること
    for p in glob.glob(os.path.join(RPG, 'gates/*.json')):
        gt = load(p)
        xs, zs = sorted((gt.get('x1', 0), gt.get('x2', 0))), sorted((gt.get('z1', 0), gt.get('z2', 0)))
        if min(xs[1] - xs[0], zs[1] - zs[0]) + 1 < 3:
            errs.append('%s: 範囲の厚みが 3 ブロック未満' % rel(p))
        if xs[0] <= gt.get('back_x', 0) <= xs[1] and zs[0] <= gt.get('back_z', 0) <= zs[1]:
            errs.append('%s: 戻す場所が範囲の中にある' % rel(p))
    # 地域: 推奨レベルの下限 ≤ 上限
    for p in glob.glob(os.path.join(RPG, 'regions/*.json')):
        r = load(p)
        if not 1 <= r.get('level_min', 0) <= r.get('level_max', 0):
            errs.append('%s: level_min・level_max がおかしい' % rel(p))
        if 'region.mmmo.' + os.path.basename(p)[:-5] not in lang:
            errs.append('%s: 名前 region.mmmo.%s が無い' % (rel(p), os.path.basename(p)[:-5]))
    # 大都市・砦(WorldLayout)と町: 名前 site.mmmo.<id> があること
    layout = open(os.path.join(ROOT, 'src/main/java/com/mmmo/world/WorldLayout.java'), encoding='utf-8').read()
    for sid in ['town'] + re.findall(r'new (?:City|Fort)\("([a-z0-9_]+)"', layout):
        if 'site.mmmo.' + sid not in lang:
            errs.append('WorldLayout: 名前 site.mmmo.%s が無い' % sid)
    # 上級職: 基本職があり、名前があること(スキル・奥義・転職試練は下の skills / quests の検査の後)
    class_names = {os.path.basename(p)[:-5] for p in glob.glob(os.path.join(RPG, 'classes/*.json'))}
    for p in glob.glob(os.path.join(RPG, 'jobs/*.json')):
        name, j = os.path.basename(p)[:-5], load(p)
        if j.get('base') not in class_names and j.get('base') != 'any':   # any = どの基本職からでも(レアジョブ。playerclass/JobDef.ANY_BASE)
            errs.append('%s: base %s が classes/ に無い' % (rel(p), j.get('base')))
        if 'job.mmmo.' + name not in lang:
            errs.append('%s: 名前 job.mmmo.%s が無い' % (rel(p), name))
        if len(j.get('skills', [])) > 4:
            errs.append('%s: skills が 4 つを超える' % rel(p))
        if j.get('trial') and not os.path.exists(os.path.join(RPG, 'quests', j['trial'] + '.json')):
            errs.append('%s: trial %s が quests/ に無い' % (rel(p), j.get('trial')))
    # スキル: 動きが動きの表の skill にあり、効果の種類が正しく、名前と説明があること。クラスの枠のスキルが全部あること
    skills = {}
    for p in glob.glob(os.path.join(RPG, 'skills/*.json')):
        name, sk = os.path.basename(p)[:-5], load(p)
        skills[name] = sk
        if table.get(sk.get('motion'), {}).get('kind') != 'skill':
            errs.append('%s: motion %s が動きの表の skill に無い' % (rel(p), sk.get('motion')))
        if sk.get('effect') not in ('area', 'projectile', 'spell', 'revive', 'taunt', 'heal', 'buff', 'field', 'summon', 'desaria', 'trick', 'rare', 'support', 'dual', 'puppet', 'familiar', 'necro', 'job'):   # desaria = デザリアのスキル(2026-11-16)、rare = レアのアクティブスキル(2026-11-17)
            errs.append('%s: effect %s は無い' % (rel(p), sk.get('effect')))
        if sk.get('effect') == 'spell' and not sk.get('spell', '').startswith('irons_spellbooks:'):
            errs.append('%s: spell が無い' % rel(p))
        st = sk.get('status')
        if st and st.get('effect', '').split(':')[-1] not in re.findall(r'EFFECTS\.register\("(\w+)"', java('core/registry/ModEffects.java')):
            errs.append('%s: status の効果 %s が ModEffects に無い' % (rel(p), st.get('effect')))
        if sk.get('ultimate') and table.get(sk.get('motion'), {}).get('grade') != 'ultimate':
            errs.append('%s: 奥義の動きの段階が ultimate ではない' % rel(p))
        for key in ('skill.mmmo.' + name, 'skill.mmmo.%s.desc' % name):
            if key not in lang:
                errs.append('%s: 言語 %s が無い' % (rel(p), key))
    # デザリア: 願いは Wish.java の 8 つで、名前と注釈があること。部品の願い・スキル・名前と説明があること。伸ばす物は DesariaStat.java にあること
    wish_ids = re.findall(r'^    [A-Z_]+\("(\w+)", 0x', java('desaria/Wish.java'), re.M)
    stat_ids = set(re.findall(r'^    [A-Z_]+\("(\w+)"\)', java('desaria/DesariaStat.java'), re.M))
    wish_files = {os.path.basename(p)[:-5]: load(p) for p in glob.glob(os.path.join(RPG, 'desaria/wishes/*.json'))}
    if sorted(wish_files) != sorted(wish_ids):
        errs.append('desaria/wishes: Wish.java の願い %s と揃っていない' % sorted(wish_ids))
    for name, w in wish_files.items():
        for key in ('desaria.mmmo.wish.' + name, 'desaria.mmmo.wish.%s.desc' % name):
            if key not in lang:
                errs.append('desaria/wishes/%s: 言語 %s が無い' % (name, key))
        for st in w.get('growth', {}):
            if st not in stat_ids:
                errs.append('desaria/wishes/%s: 伸ばす物 %s が無い' % (name, st))
        for kind, ids in (('title', w.get('titles', [])), ('motif', w.get('motifs', []))):
            if not ids:
                errs.append('desaria/wishes/%s: %ss が空' % (name, kind))
            for i in ids:
                if 'desaria.mmmo.%s.%s' % (kind, i) not in lang:
                    errs.append('desaria/wishes/%s: 言語 desaria.mmmo.%s.%s が無い' % (name, kind, i))
    for st in stat_ids:
        if 'desaria.mmmo.stat.' + st not in lang:
            errs.append('言語 desaria.mmmo.stat.%s が無い' % st)
    for p in glob.glob(os.path.join(RPG, 'desaria/parts/*.json')):
        name, part = os.path.basename(p)[:-5], load(p)
        # 型を強めるパッシブ(2026-11-14)は願いを問わない(wish = '')
        if part.get('wish') not in wish_files and not (part.get('wish') == '' and not part.get('skill')):
            errs.append('%s: 願い %s が無い' % (rel(p), part.get('wish')))
        if part.get('slot') not in ('main', 'sub', 'mastery', 'rule', 'break', 'trigger', 'grow', 'boost'):   # rule = 契約(2026-11-16)、break・trigger = 決まり破りときっかけ(2026-11-19)
            errs.append('%s: slot %s は無い' % (rel(p), part.get('slot')))
        if part.get('slot') == 'main' and not part.get('skill') and part.get('form') not in ('arms', 'armor', 'field', 'morph'):
            errs.append('%s: form %s は無い' % (rel(p), part.get('form')))
        if part.get('skill') and part['skill'] not in skills:
            errs.append('%s: skill %s が skills/ に無い' % (rel(p), part.get('skill')))
        for st in part.get('stats', {}):
            if st not in stat_ids:
                errs.append('%s: 伸ばす物 %s が無い' % (rel(p), st))
        for key in ('desaria.mmmo.part.' + name, 'desaria.mmmo.part.%s.desc' % name):
            if key not in lang:
                errs.append('%s: 言語 %s が無い' % (rel(p), key))
    for p in glob.glob(os.path.join(RPG, 'classes/*.json')):
        name, c = os.path.basename(p)[:-5], load(p)
        for s in c.get('skills', []) + [c.get('ultimate', '')]:
            if s not in skills:
                errs.append('%s: スキル %s が skills/ に無い' % (rel(p), s))
            elif (s == c.get('ultimate')) != bool(skills[s].get('ultimate')):
                errs.append('%s: %s の ultimate の指定が枠と合わない' % (rel(p), s))
        if not 2 <= len(c.get('skills', [])) <= 4:
            errs.append('%s: 固有のスキルは 2〜4 個(今 %d)' % (rel(p), len(c.get('skills', []))))
        tag = os.path.join(ROOT, 'src/main/resources/data/mmmo/tags/item/class_weapon', name + '.json')
        if not os.path.exists(tag) or c.get('weapon') not in load(tag).get('values', []):
            errs.append('%s: tags/item/class_weapon/%s.json に初期の武器が無い' % (rel(p), name))
    for p in glob.glob(os.path.join(RPG, 'jobs/*.json')):
        j = load(p)
        for s in j.get('skills', []) + ([j['ultimate']] if j.get('ultimate') else []):
            if s not in skills:
                errs.append('%s: スキル %s が skills/ に無い' % (rel(p), s))
            elif (s == j.get('ultimate')) != bool(skills[s].get('ultimate')):
                errs.append('%s: %s の ultimate の指定が枠と合わない' % (rel(p), s))
    # 出現表: 狩場が WorldLayout にあり、敵が登録されていて、レベル・群れの幅が正しいこと
    zones = set(re.findall(r'new Zone\("(\w+)"', java('world/WorldLayout.java')))
    mobs = set(re.findall(r'mob\("(\w+)"', java('core/registry/ModEntityTypes.java')))
    for p in glob.glob(os.path.join(RPG, 'spawns/*.json')):
        name, t = os.path.basename(p)[:-5], load(p)
        if name not in zones:
            errs.append('%s: 狩場 %s が WorldLayout に無い' % (rel(p), name))
        for e in t.get('entries', []):
            if e.get('mob', '').split(':')[-1] not in mobs:
                errs.append('%s: 敵 %s が登録されていない' % (rel(p), e.get('mob')))
            if e.get('level_min', 1) > e.get('level_max', 1) or e.get('group_min', 1) > e.get('group_max', 1):
                errs.append('%s: %s の幅が逆' % (rel(p), e.get('mob')))
    for z in zones:
        if not os.path.exists(os.path.join(RPG, 'spawns', z + '.json')):
            errs.append('狩場 %s の出現表 rpg/spawns/%s.json が無い' % (z, z))
    # ギルドの掲示板(P4): 依頼の敵・品と、交換の品が登録されていること
    tp = java('world/TravelPoints.java')
    points = set(re.findall(r'new Point\("(\w+)"', tp)) | {'town'} | set(re.findall(r'new City\("(\w+)"', java('world/WorldLayout.java')))
    # カルムの村(TravelPoints は CalmVillages.ALL から広場を足す。護衛の行き先に使う: 2026-11-21)
    points |= set(re.findall(r'new Village\("(\w+)"', java('world/CalmVillages.java')))
    # 釣り(2026-11-17): 地域の魚(Tide の魚。任意の MOD なので登録は見ない)
    fish_ids = set()
    for p in glob.glob(os.path.join(RPG, 'fishing', '*.json')):
        fr = load(p)
        fish_ids |= set(fr.get('fish', [])) | {fr.get('lord', '')}
        if not set(fr.get('rare', [])) <= set(fr.get('fish', [])): errs.append('%s: rare が fish に無い' % rel(p))
        for m in fr.get('materials', []):
            if m.split(':')[-1] not in set(re.findall(r'ITEMS\.register\w*\("(\w+)"', java('core/registry/ModItems.java'))) | set(re.findall(r'= brew\("(\w+)"', java('core/registry/ModItems.java'))):
                errs.append('%s: 素材 %s が登録されていない' % (rel(p), m))
    for p in sorted(glob.glob(os.path.join(RPG, 'guild', '*.json'))):
        g = load(p)
        for t in g.get('requests', []):
            name = t.get('target', '').split(':')[-1]
            if t.get('type') in ('kill', 'urgent') and name not in mobs:   # 緊急の依頼 = 地域のボス(2026-12-08)
                errs.append('%s: 敵 %s が登録されていない' % (rel(p), t.get('target')))
            elif t.get('type') == 'deliver' and (t.get('target', '').startswith('tide:') or t.get('target') in fish_ids):   # 主の納品(漁師の掲示板。2026-12-14)
                if t['target'] not in fish_ids: errs.append('%s: 魚 %s が釣りの地域に無い' % (rel(p), t['target']))   # 釣りの魚(rpg/fishing)
            elif t.get('type') == 'deliver' and not os.path.exists(os.path.join(RPG, 'materials', name + '.json')):
                errs.append('%s: 品 %s が素材に無い' % (rel(p), t.get('target')))
            elif t.get('type') == 'escort':
                if name not in points:
                    errs.append('%s: 行き先 %s が転移地点に無い' % (rel(p), t.get('target')))
                if t.get('mob', '').split(':')[-1] not in mobs:
                    errs.append('%s: 護衛の敵 %s が登録されていない' % (rel(p), t.get('mob')))
            elif t.get('type') == 'gather' and not os.path.exists(os.path.join(RPG, 'gathering', name + '.json')):
                errs.append('%s: 採集の場所 %s が無い' % (rel(p), t.get('target')))   # 採集(2026-11-24)
            elif t.get('type') == 'explore' and ('new Zone("%s"' % name) not in java('world/WorldLayout.java'):
                errs.append('%s: 狩場 %s が無い' % (rel(p), t.get('target')))   # 探索(2026-11-24)
            elif t.get('type') not in ('kill', 'deliver', 'escort', 'gather', 'explore', 'urgent'):
                errs.append('%s: 種類 %s が不明' % (rel(p), t.get('type')))
            if t.get('count_min', 1) > t.get('count_max', 1):
                errs.append('%s: %s の数の幅が逆' % (rel(p), t.get('target')))
    # 露天商(P4): 品が登録されていること(スキル・素材・アイテム)
    skills = set(os.path.basename(x)[:-5] for x in glob.glob(os.path.join(RPG, 'skills', '*.json')))
    passives = set(os.path.basename(x)[:-5] for x in glob.glob(os.path.join(RPG, 'passives', '*.json')))   # パッシブの書(2026-11-16)
    for p in sorted(glob.glob(os.path.join(RPG, 'peddlers', '*.json'))):
        pd = load(p)
        if not pd.get('spots'):
            errs.append('%s: 場所の候補が無い' % rel(p))
        for it in pd.get('items', []):
            g = it.get('goods', {})
            n = g.get('item', '').split(':')[-1]
            if g.get('skill') and g['skill'] not in (passives if n == 'passive_book' else skills):
                errs.append('%s: スキル %s が無い' % (rel(p), g['skill']))
            if n not in ('skill_book', 'passive_book', 'card_pack', 'enhance_stone', 'ring', 'necklace', 'bracelet') and not os.path.exists(os.path.join(RPG, 'materials', n + '.json')):
                errs.append('%s: 品 %s を売れない(素材・本・パック・石・装飾品だけ)' % (rel(p), g.get('item')))
    # 奇行スキル(P4): 名前と説明の文
    qsrc = java('quirk/Quirks.java')
    qline = re.search(r'public static final String POISON = [^;]+;', qsrc, re.S)
    lang_all = load(os.path.join(ASSETS, 'lang/ja_jp.json'))
    for q in re.findall(r'"(\w+)"', qline.group(0) if qline else ''):
        for k in ('quirk.mmmo.' + q, 'quirk.mmmo.' + q + '.desc'):
            if k not in lang_all:
                errs.append('奇行スキル %s の文 %s が無い' % (q, k))
    # 親交(P4): 好みの品とお返しが登録されていること、名前のある NPC の全員にあること
    item_names = set(re.findall(r'ITEMS\.register\w*\("(\w+)"', java('core/registry/ModItems.java')) + re.findall(r'= brew\("(\w+)"', java('core/registry/ModItems.java')))
    for n in sorted(os.path.basename(x)[:-5] for x in glob.glob(os.path.join(RPG, 'npcs', '*.json'))):
        ap = os.path.join(RPG, 'affinity', n + '.json')
        if not os.path.exists(ap):
            errs.append('NPC %s の好み rpg/affinity/%s.json が無い' % (n, n))
            continue
        a = load(ap)
        for k in ('loved', 'liked', 'disliked'):
            for it in a.get(k, []):
                if it.split(':')[-1] not in item_names:
                    errs.append('%s: 品 %s が登録されていない' % (rel(ap), it))
        for g in a.get('returns', []):
            if g.get('item', '').split(':')[-1] not in item_names:
                errs.append('%s: お返し %s が登録されていない' % (rel(ap), g.get('item')))
    # 情勢イベント(P4): 種類・敵の登録・名前の文
    for p in sorted(glob.glob(os.path.join(RPG, 'events', '*.json'))):
        name, ev = os.path.basename(p)[:-5], load(p)
        if ev.get('type') not in ('raid', 'anomaly', 'blessing', 'caravan', 'blizzard', 'parade', 'harvest', 'dash', 'seek', 'mushroom'):
            errs.append('%s: 種類 %s が不明' % (rel(p), ev.get('type')))
        if ev.get('type') in ('raid', 'anomaly', 'caravan', 'blizzard', 'parade', 'harvest') and not ev.get('waves'):
            errs.append('%s: 敵の波が無い' % rel(p))
        for wave in ev.get('waves', []):
            for e in wave:
                if e.get('mob', '').split(':')[-1] not in mobs:
                    errs.append('%s: 敵 %s が登録されていない' % (rel(p), e.get('mob')))
        if 'event.mmmo.' + name not in load(os.path.join(ASSETS, 'lang/ja_jp.json')):
            errs.append('%s: 名前の文 event.mmmo.%s が無い' % (rel(p), name))
    # 洞窟(P4): EldaCaves の洞窟ごとに表があり、敵が登録されていて、名前の文があること。名所の名前の文も
    caves = re.findall(r'(?:template|shaft)\("(\w+)"', java('world/EldaCaves.java')) + re.findall(r'make\("(\w+)"', java('world/EldaCaves.java'))
    lang_keys = set(load(os.path.join(ASSETS, 'lang/ja_jp.json')).keys())
    for c in caves:
        cp = os.path.join(RPG, 'caves', c + '.json')
        if not os.path.exists(cp):
            errs.append('洞窟 %s の表 rpg/caves/%s.json が無い' % (c, c))
            continue
        t = load(cp)
        for m in [e.get('mob', '') for e in t.get('entries', [])] + [t.get('elite', '')]:
            if m.split(':')[-1] not in mobs:
                errs.append('%s: 敵 %s が登録されていない' % (rel(cp), m))
        if t.get('trick', {}).get('kind') not in ('flood', 'flame', 'collapse', 'plunder', 'echo', 'nest', 'vent'):
            errs.append('%s: 仕掛け(trick)が無いか、種類が不明' % rel(cp))
        if lang_keys and 'cave.mmmo.' + c not in lang_keys:
            errs.append('洞窟 %s の名前の文が無い' % c)
    for p in glob.glob(os.path.join(RPG, 'caves/*.json')):
        if os.path.basename(p)[:-5] not in caves:
            errs.append('%s: 洞窟が EldaCaves に無い' % rel(p))
    if lang_keys:
        for l in re.findall(r'new Landmark\("(\w+)"', java('world/EldaLandmarks.java')):
            if 'landmark.mmmo.' + l not in lang_keys:
                errs.append('名所 %s の名前の文が無い' % l)
    # NPC・会話・依頼: 文が言語にあり、条件と行いが指す依頼・クラスがあり、目標の対象(敵・物・NPC)があること
    npcs = {os.path.basename(p)[:-5] for p in glob.glob(os.path.join(RPG, 'npcs/*.json'))}
    quests = {os.path.basename(p)[:-5]: load(p) for p in glob.glob(os.path.join(RPG, 'quests/*.json'))}
    classes = {os.path.basename(p)[:-5] for p in glob.glob(os.path.join(RPG, 'classes/*.json'))}
    entities = set(re.findall(r'register\("(\w+)"', java('core/registry/ModEntityTypes.java'))) | set(re.findall(r'mob\("(\w+)"', java('core/registry/ModEntityTypes.java')))
    for n in npcs:
        if 'npc.mmmo.' + n not in lang:
            errs.append('NPC %s: 名前 npc.mmmo.%s が無い' % (n, n))
        if not os.path.exists(os.path.join(RPG, 'dialogues', n + '.json')):
            errs.append('NPC %s: 会話 dialogues/%s.json が無い' % (n, n))
        skin = load(os.path.join(RPG, 'npcs', n + '.json')).get('skin')
        role = load(os.path.join(RPG, 'npcs', n + '.json')).get('role', '')
        if role and ('mmmo.map.role.' + role) not in lang: errs.append('NPC %s: 役目 %s の名前 mmmo.map.role.%s が無い' % (n, role, role))
        if not os.path.exists(os.path.join(ASSETS, 'textures/entity/npc', '%s.png' % skin)):
            errs.append('NPC %s: 絵 textures/entity/npc/%s.png が無い' % (n, skin))
    def ref_ok(s):
        if s in ('no_class', 'has_class', 'guide', 'bank', 'market', 'respec', 'respec_quote', 'has_job', 'job_quote', 'mount_fuse', 'fishlog'): return True
        if s in ('chara_open', 'chara:unlock', 'chara:swap', 'chara:menu'): return True   # キャラの枠(playerclass/Characters。2026-11-29)
        if s in ('arena:queue', 'arena:leave', 'arena:rank', 'arena:pack', 'arena:shop'): return True      # 闘技場の受付(arena/Arena.act。shop = 村人の取引の画面)
        if s in ('ruins:enter', 'ruins:best'): return True   # 変遷する遺跡(world/ruins/Ruins.act。2026-12-24)
        if s in ('town:bless', 'town:reidentify', 'town:bestiary:elda', 'town:bestiary:calm', 'town:bestiary:riefe', 'town:bestiary:noct', 'casino:exchange', 'casino:prize'): return True   # 町の限定の機能(economy/TownServices.act)
        if s in ('glacie_town:spa', 'glacie_town:smelt', 'glacie_town:bestiary'): return True   # グラシエの町の限定の機能(economy/GlacieTownServices.act)
        if ':' not in s: return False
        k, v = s.split(':', 1)
        if k in ('class', 'class_is'): return v in classes
        if k in ('job', 'job_not'): return os.path.exists(os.path.join(RPG, 'jobs', v + '.json'))
        if k == 'level_at_least': return v.isdigit()
        if k in ('accept', 'complete', 'quest_none', 'quest_can', 'quest_locked', 'quest_active', 'quest_ready', 'quest_done', 'heard'): return v in quests
        if k in ('can_give', 'give', 'answer'):   # 選んで渡す・嘘を当てる依頼(quest/QuestRunner)
            q, _, n = v.partition(':')
            return q in quests and n.isdigit() and int(n) < 3
        if k == 'shop': return os.path.exists(os.path.join(RPG, 'shops', v + '.json'))
        if k == 'record': return v in ('noct',)   # 地域の記録(world/Records.open)
        if k == 'ferry': return v in ('quote', 'ride')   # 迎え舟(world/Ferry.act)
        if k == 'ashferry': return v == 'ride'   # 灰の湖を渡る舟(world/AshFerry.act。2026-11-30)
        if k == 'skiff': return v in ('quote', 'build')   # 舟大工(world/Shipwright.act)
        if k == 'ward': return v in ('quote', 'poison', 'bleed', 'stun')   # 調薬所(craft/Apothecary.act)
        if k == 'board': return os.path.exists(os.path.join(RPG, 'guild', v + '.json'))
        cities = ('milfen', 'silvara', 'calmard', 'glacion', 'frosvale', 'noctia')   # economy/CityHouses.CITIES
        if k == 'house' and (v in ('quote:' + c for c in cities) or v in ('buy:%s_%d' % (c, n) for c in cities for n in (1, 2, 3))): return True
        if k == 'house': return v in ('quote', 'sell', 'key', 'invite_near', 'guests', 'uninvite_all') or v in ('buy:' + h for h in ('manor', 'merchant', 'villa', 'brick', 'rectory'))   # 不動産屋(economy/Estate.act)
        if k == 'home': return v == 'rest'   # わが家(economy/Inn.restHome)
        if k == 'exchange':   # ダンジョンの交換屋(world/DungeonKeys.act)
            d, _, o = v.rpartition(':')
            return o in ('weapon', 'armor', 'mythic', 'cards', 'stones', 'open') and os.path.exists(os.path.join(RPG, 'dungeons', d + '.json')) or (d == 'gale_cave' and o in ('weapon', 'armor', 'mythic', 'cards', 'stones', 'open'))
        if k == 'inn': return os.path.exists(os.path.join(RPG, 'npcs', v + '.json')) and load(os.path.join(RPG, 'npcs', v + '.json')).get('role') == 'inn'   # 宿屋(economy/Inn.rest)
        return False
    for p in glob.glob(os.path.join(RPG, 'dialogues/*.json')):
        d = load(p)
        nodes = d.get('nodes', {})
        for e in d.get('entries', []):
            if e.get('node') not in nodes:
                errs.append('%s: 入口の節 %s が無い' % (rel(p), e.get('node')))
            for c in e.get('when', []):
                if not ref_ok(c): errs.append('%s: 条件 %s が正しくない' % (rel(p), c))
        for nid, n in nodes.items():
            if n.get('text') not in lang: errs.append('%s: 節 %s の文 %s が言語に無い' % (rel(p), nid, n.get('text')))
            for a in n.get('do', []):
                if not ref_ok(a): errs.append('%s: 行い %s が正しくない' % (rel(p), a))
            # 一度に見える選択肢は 8 まで(npc/DialoguePayload)。クラスで分かれる物は、一番多いクラスの分だけ数える
            # 同じ依頼の「受けられる」と「終えた」は同時に見えないので 1 つに数える(上級職の「試練を受ける」と「就く」)
            groups = {}
            for i, c in enumerate(n.get('choices', [])):
                cls = next((w for w in c.get('when', []) if w.startswith('class_is:')), '')
                quest = next((w.split(':', 1)[1] for w in c.get('when', []) if w.startswith(('quest_can:', 'quest_done:'))), i)
                groups.setdefault(cls, set()).add(quest)
            shown = len(groups.get('', ())) + max([len(v) for k, v in groups.items() if k] or [0])
            if shown > 8: errs.append('%s: 節 %s の一度に見える選択肢が %d(8 まで。npc/DialoguePayload)' % (rel(p), nid, shown))
            for c in n.get('choices', []):
                if c.get('text') not in lang: errs.append('%s: 選択肢の文 %s が言語に無い' % (rel(p), c.get('text')))
                if c.get('next') and c['next'] not in nodes: errs.append('%s: 次の節 %s が無い' % (rel(p), c['next']))
                for a in c.get('when', []) + c.get('do', []):
                    if not ref_ok(a): errs.append('%s: %s が正しくない' % (rel(p), a))
    for q, d in quests.items():
        for key in ('quest.mmmo.' + q, 'quest.mmmo.%s.desc' % q):
            if key not in lang: errs.append('依頼 %s: 言語 %s が無い' % (q, key))
        if d.get('turn_in') not in npcs: errs.append('依頼 %s: 報告先 %s が NPC に無い' % (q, d.get('turn_in')))
        for r in d.get('requires', []):
            if r not in quests: errs.append('依頼 %s: 先の依頼 %s が無い' % (q, r))
        for o in d.get('objectives', []):
            t, tg = o.get('type'), o.get('target', '')
            if t in ('kill', 'riddle') and tg.split(':')[-1] not in entities: errs.append('依頼 %s: 倒す相手 %s が登録されていない' % (q, tg))
            elif t == 'deliver' and tg.startswith('tide:'): pass   # 釣りの魚(任意の MOD。check_guild で地域の魚か見る)
            elif t == 'deliver' and tg.split(':')[-1] not in items: errs.append('依頼 %s: 渡す物 %s が登録されていない' % (q, tg))
            elif t == 'talk' and tg not in npcs: errs.append('依頼 %s: 話す相手 %s が NPC に無い' % (q, tg))
            if t in ('escort', 'guard', 'track', 'inspect', 'lure', 'rush', 'haul'):   # 依頼の場面(quest/Scenes)
                sp = os.path.join(RPG, 'quest_scenes', q + '.json')
                if tg != q or not os.path.exists(sp):
                    errs.append('依頼 %s: 場面 quest_scenes/%s.json が無い' % (q, q))
                    continue
                sc = load(sp)
                keys = ['goal', 'done'] + (['begin', 'goods'] if t == 'haul' else ['begin'] if t in ('escort', 'guard', 'lure', 'rush') else ['clue.%d' % (k + 1) for k in range(len(sc['spots']) - (t == 'track'))]) + (['who'] if t in ('escort', 'guard') else [])
                for k in keys:
                    if 'quest.mmmo.%s.%s' % (q, k) not in lang: errs.append('依頼 %s: 言語 quest.mmmo.%s.%s が無い' % (q, q, k))
                for m in sc['mobs']:
                    if m.split(':')[-1] not in entities: errs.append('依頼 %s: 場面の敵 %s が登録されていない' % (q, m))
            elif t not in ('kill', 'deliver', 'talk', 'reach', 'defend', 'lead', 'card_win', 'inn_rest', 'hidden_chest', 'elite_kill', 'ferry', 'escort', 'guard', 'track', 'inspect', 'lure', 'rush', 'haul', 'choose', 'answer', 'riddle'): errs.append('依頼 %s: 目標の種類 %s は無い' % (q, t))
    for name in re.findall(r'EFFECTS\.register\("(\w+)"', java('core/registry/ModEffects.java')):
        if 'effect.mmmo.' + name not in lang:
            errs.append('状態効果 %s: 名前 effect.mmmo.%s が無い' % (name, name))
        if not os.path.exists(os.path.join(ASSETS, 'textures/mob_effect', name + '.png')):
            errs.append('状態効果 %s: 絵 textures/mob_effect/%s.png が無い' % (name, name))
    for p in glob.glob(os.path.join(RPG, 'hit_feel/*.json')):
        if os.path.basename(p)[:-5] not in HIT_GRADES:
            errs.append('%s: 段階(HitGrade)に無い名前' % rel(p))
    return errs


def check_client_separation():
    """サーバーで落ちないこと: client 以外のコードは、描画・画面のクラスを直接読まない(ClientHooks だけを通す)。"""
    errs = []
    for p in glob.glob(os.path.join(JAVA, '**/*.java'), recursive=True):
        r = os.path.relpath(p, JAVA).replace(os.sep, '/')
        if r.startswith('client/'):
            continue
        with open(p, encoding='utf-8') as f:
            src = f.read()
        for imp in re.findall(r'^import (?:static )?([\w.]+);', src, re.M):
            if imp.startswith(('net.minecraft.client', 'net.neoforged.neoforge.client', 'com.mojang.blaze3d')):
                errs.append('%s: クライアントのクラス %s を読んでいる' % (r, imp))
            if imp.startswith('com.mmmo.client.') and imp != 'com.mmmo.client.ClientHooks':
                errs.append('%s: %s を直接読んでいる(ClientHooks を通す)' % (r, imp))
    for p in glob.glob(os.path.join(JAVA, 'client/**/*.java'), recursive=True):
        with open(p, encoding='utf-8') as f:
            src = f.read()
        if '@EventBusSubscriber' in src and 'Dist.CLIENT' not in src:
            errs.append('%s: @EventBusSubscriber に value = Dist.CLIENT が無い' % os.path.relpath(p, JAVA))
    return errs


def check_crafting():
    """採集と生産(P4): 素材・レシピ・取れ高が登録したアイテムを指し、主の種類にレシピがあり、補助は装備の行と効き目の両方を持つこと。"""
    errs = []
    src = java('core/registry/ModItems.java')
    items = set('mmmo:' + n for n in re.findall(r'ITEMS\.register\w*\("(\w+)"', src) + re.findall(r'= brew\("(\w+)"', src))
    blocks = set(re.findall(r'node\("(\w+)"|station\("(\w+)"|decor\("(\w+)"', java('core/registry/ModBlocks.java')))
    blocks = set(a or b or c for a, b, c in blocks)
    rpg = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
    lang = load(os.path.join(ASSETS, 'lang/ja_jp.json'))

    def item_ok(i):
        # tide: = 釣りの魚(任意の MOD。主と珍しい魚の素材。2026-12-13)
        return i.startswith('#') or i.startswith('minecraft:') or i.startswith('tide:') or i in items
    groups = set()
    for p in glob.glob(os.path.join(rpg, 'materials/*.json')):
        m = load(p)
        if not item_ok(m['item']):
            errs.append('%s: アイテム %s が登録されていない' % (rel(p), m['item']))
        if m['role'] == 'main':
            groups.add(m.get('group', ''))
            if m.get('level_min', 1) > m.get('level_max', 1):
                errs.append('%s: level_min が level_max より大きい' % rel(p))
        if m['role'] == 'supplement' and not ('affix' in m and 'buff' in m):
            errs.append('%s: 補助は affix と buff の両方を持つ' % rel(p))
        if m['item'].startswith('#') and 'craft.mmmo.material.' + os.path.basename(p)[:-5] not in lang:
            errs.append('%s: タグの素材の名前 craft.mmmo.material.%s が無い' % (rel(p), os.path.basename(p)[:-5]))
    for p in glob.glob(os.path.join(rpg, 'recipes/*.json')):
        r = load(p)
        if r['result'] not in items and r['result'] not in ('minecraft:shield',):   # 盾はバニラの盾(2026-11-17)
            errs.append('%s: できる物 %s が登録されていない' % (rel(p), r['result']))
        if r['group'] not in groups:
            errs.append('%s: 主の種類 %s の素材が無い' % (rel(p), r['group']))
    for p in glob.glob(os.path.join(rpg, 'gathering/*.json')):
        name = os.path.basename(p)[:-5]
        if name not in blocks:
            errs.append('%s: 採集ポイント mmmo:%s が登録されていない' % (rel(p), name))
        for d in load(p)['drops']:
            if not item_ok(d['item']):
                errs.append('%s: アイテム %s が登録されていない' % (rel(p), d['item']))
    # 馬の毛色(mount/MountRules の COATS と SPECIAL_COATS)の絵と名前
    rules = java('mount/MountRules.java')
    for key in ('COATS', 'SPECIAL_COATS'):
        m = re.search(r'List<String> ' + key + r' = List\.of\((.*?)\);', rules, re.S)
        for c in re.findall(r'"(\w+)"', m.group(1) if m else ''):
            if not os.path.exists(os.path.join(ASSETS, 'textures/entity/mount', 'coat_' + c + '.png')):
                errs.append('馬の毛色 %s: 絵 textures/entity/mount/coat_%s.png が無い' % (c, c))
            if 'mmmo.mount.coat.' + c not in lang:
                errs.append('馬の毛色 %s: 名前が無い' % c)
    for b in blocks:
        if not os.path.exists(os.path.join(ASSETS, 'blockstates', b + '.json')):
            errs.append('ブロック %s: blockstates が無い' % b)
        if 'block.mmmo.' + b not in lang:
            errs.append('ブロック %s: 名前 block.mmmo.%s が無い' % (b, b))
    return errs


def check_registries_wired():
    """登録簿: core/registry の DeferredRegister が、入口 Mmmo で全部繋がれていること。"""
    errs = []
    entry = java('Mmmo.java')
    for p in glob.glob(os.path.join(JAVA, 'core/registry/*.java')):
        cls = os.path.basename(p)[:-5]
        with open(p, encoding='utf-8') as f:
            src = f.read()
        for field in re.findall(r'public static final DeferredRegister(?:\.\w+)?(?:<[^=]*>)? (\w+) =', src):
            if '%s.%s.register(modBus)' % (cls, field) not in entry:
                errs.append('Mmmo: %s.%s.register(modBus) が無い(登録されない)' % (cls, field))
    return errs


def check_siege_roles():
    """攻城戦の傭兵の役割(data/mmmo/rpg/siege/roles.json): 役割の名前が在る・敵が在る・雑魚か精鋭・1 つの敵は 1 つの役割・文が在る。"""
    errs = []
    p = os.path.join(RPG, 'siege/roles.json')
    if not os.path.exists(p):
        return ['siege/roles.json が無い']
    src = java('world/SiegeRoles.java')
    roles = [r.lower() for r in re.findall(r'^        ([A-Z]+)[,;]$', src, re.M)]
    lang = load(os.path.join(RES, 'assets/mmmo/lang/ja_jp.json'))
    for r in roles:
        for k in ('mmmo.siege_role.%s' % r, 'mmmo.siege_role.%s.mark' % r, 'mmmo.siege_role.%s.desc' % r):
            if k not in lang:
                errs.append('ja_jp.json: %s が無い' % k)
    seen = {}
    for role, mobs in load(p).items():
        if role not in roles:
            errs.append('siege/roles.json: 無い役割 %s' % role)
        for m in mobs:
            mp = os.path.join(RPG, 'mobs', m + '.json')
            if not os.path.exists(mp):
                errs.append('siege/roles.json: 無い敵 %s(%s)' % (m, role))
            elif load(mp).get('role') == 'boss':
                errs.append('siege/roles.json: ボスは雇えない %s(%s)' % (m, role))
            if m in seen:
                errs.append('siege/roles.json: %s が %s と %s の両方に居る' % (m, seen[m], role))
            seen[m] = role
    return errs


def main():
    errs = []
    checks = [(n, f) for n, f in sorted(globals().items()) if n.startswith('check_') and callable(f)]
    for name, fn in checks:
        try:
            errs += fn()
        except Exception as e:  # 検査自体の失敗も問題として出す
            errs.append('%s: 検査に失敗: %r' % (name, e))
    for e in errs:
        print('NG', e)
    print('check_data: %d checks, %d problems' % (len(checks), len(errs)))
    sys.exit(1 if errs else 0)


if __name__ == '__main__':
    main()
