"""装飾品(指輪・首飾り・腕輪)の見た目と名前(依頼者の指示 2026-11-17: 依頼者の絵 10 枚を元に、落とし物と製作それぞれの差分を作り名前も付ける)。

形: tools/acc_shapes.py の 10 形(16×16。2026-12-18 に ISB の絵の塗り直しから置き換えた。依頼者と試行して決めた)。
  首飾り = 鉄の鎖と菱形の石・金の鎖と護符・銀の鎖と雫、指輪 = 金の台の石・脇石・光る符文、腕輪 = 太い鎖・鎖と石 3 つ・太い鎖と石・太い鎖と斜めの石。
差分: 形は場所(または地域)と種類ごとに決まった 1 つ、色は場所の見た目(gen_gear3d の Look: 地域の作り + 主題)の金具・宝石・布で、部位ごとに 7 段で描く。
  落とし物: 装飾品を落とす場所(洞窟 40)ごと。名前は場所ごとのカタカナの造語 1 つ(「シェリアーナの指輪」)。
  製作: 地域ごと(5)。名前は今のまま(玻璃の指輪など)。
  基本(店・印の無い物): 形ごとの既定の色(acc_shapes.DEFAULT。指輪 = 金の台の石・首飾り = 鉄の鎖と菱形の石・腕輪 = 太い鎖)。
書く物: textures/item/acc/<見た目>_<種類>.png、models/item/acc/…、models/item/ring・necklace・bracelet.json の overrides(性質 mmmo:look)、
製作の品の模型、文 look.mmmo.<場所>.acc、確認の絵 tools/preview/acc_looks.png。gen_gear3d.apply_models の最後から呼ばれる。
"""
import json
import os
import random
import sys

from PIL import Image, ImageDraw
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gear3d as G          # noqa: E402
import item_art3 as IA       # noqa: E402
import acc_shapes as SH      # noqa: E402

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
DATA = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
LANG = os.path.join(ASSETS, 'lang/ja_jp.json')
PREVIEW = os.path.join(ROOT, 'tools/preview')
KINDS = ('ring', 'necklace', 'bracelet')

# 形(acc_shapes の名前)。並びの数は前の元絵と同じ(首飾り 3・指輪 3・腕輪 4)
SHAPES = SH.SHAPES
BASE_SHAPE = {'ring': 0, 'necklace': 0, 'bracelet': 0}

# 落とし物の装飾品の名前(場所ごとに 1 つ。地域ごとの音: エルダ = 柔らかい、カルム = 砂の国、グラシエ = 北の国、ノクト = 古い言葉)
ACC_NAMES = {
    'amethyst_geode': 'シェリアーナ', 'drip_cavern': 'ステラティア', 'falls_cave': 'リヴィエッタ', 'glow_grotto': 'リュミナーデ',
    'moss_lake': 'ミュリエラ', 'old_mine': 'ドワリエン', 'root_shaft': 'リゾーネ', 'spirit_grotto': 'アニマリエ',
    'web_hollow': 'アラクネッタ', 'wolf_den': 'ルピナーレ',
    'bandit_hideout': 'ラッスール', 'bone_cave': 'イズラーフ', 'ember_cave': 'ナージュム', 'glass_cave': 'ザジャーラ',
    'gold_mine': 'ザハリーン', 'magma_rift': 'ハリーカ', 'qanat': 'サーキヤ', 'salt_grotto': 'サリーフ',
    'sand_tomb': 'ラムサーラ', 'scorpion_nest': 'アクラーナ',
    'crevasse': 'ギャプヴァ', 'frozen_lake': 'スヴェリン', 'frozen_mine': 'ヨルヴァイン', 'hunter_hideout': 'ヴェイズラ',
    'ice_tomb': 'ドラウグル', 'icicle_grotto': 'イースティラ', 'leopard_den': 'フレクナ', 'seal_shrine': 'ハーヴェリン',
    'catacomb': 'モルティエ', 'coffin_vault': 'フネラリス', 'coin_pool': 'アウレリス', 'firefly_cave': 'ファヴィラ',
    'flooded_mine': 'アクアリス', 'frost_geode': 'プルイナ', 'hot_spring_cave': 'カリディア', 'mud_roots': 'ラムヌス',
    'ossuary_cave': 'オステリカ', 'peat_pit': 'パルディナ', 'sludge_pool': 'リモサリア', 'sunken_chapel': 'サンクトラ',
}

METALS = ('gold', 'silver', 'bronze', 'copper', 'steel', 'steel_dark', 'iron_black', 'ice_steel', 'sun_steel', 'forest_iron', 'swamp_iron', 'rust', 'porcelain', 'bone', 'shell')


def hexramp(rgb):
    """色 1 つから 7 段(item_art3.ramp と同じ作り)。"""
    key = '_acc_%02x%02x%02x' % rgb
    if key not in IA.MAT:
        IA.MAT[key] = ('%02x%02x%02x' % rgb, 0.0, 'gloss')
    return IA.ramp(key)


def mat_rgb(mat):
    return tuple(G.MATS[mat][0])


def render(shape, mats):
    """形を、部位 → gear3d の素材の名前で描く。"""
    return SH.draw(shape, {p: hexramp(mat_rgb(m)) for p, m in mats.items()})


def materials(look):
    metal = look.trim if look.trim in METALS else (look.metal if look.metal in METALS else 'gold')
    dark = look.metal2 if look.metal2 in METALS else 'steel_dark'
    return {'metal': metal, 'clasp': metal, 'cross': metal, 'gem': look.gem, 'cord': look.cloth if look.kind == 'drop' else look.leather, 'dark': dark}


def variant(look, kind):
    rng = random.Random(look.id + ':' + kind)
    shape = rng.choice(SHAPES[kind])
    m = materials(look)
    return render(shape, {'metal': m['metal'], 'clasp': m['clasp'], 'gem': m['gem'], 'dark': m['dark']})


def dump(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write('\n')


def drop_places():
    """装飾品を落とす場所(rpg/drops の表に装飾品がある物)。"""
    out = []
    for f in sorted(os.listdir(os.path.join(DATA, 'drops'))):
        d = json.load(open(os.path.join(DATA, 'drops', f), encoding='utf-8'))
        if any(e.get('item', '').split(':')[-1] in KINDS for e in d.get('entries', [])):
            out.append(f[:-5])
    return out


def write_png(img, name):
    path = os.path.join(ASSETS, 'textures/item/acc', name + '.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    dump(os.path.join(ASSETS, 'models/item/acc', name + '.json'), {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mmmo:item/acc/' + name}})


def apply_models():
    import gen_gear3d as GG
    table = json.load(open(os.path.join(ASSETS, 'gear_looks.json'), encoding='utf-8'))['looks']
    places = set(drop_places())
    mdir = os.path.join(ASSETS, 'models/item')
    for kind in KINDS:
        ov = [{'predicate': {'mmmo:look': GG.threshold(i)}, 'model': 'mmmo:item/acc/%s_%s' % (e['id'], kind)}
              for i, e in enumerate(table) if i > 0 and e['id'] in places]
        dump(os.path.join(mdir, kind + '.json'), {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mmmo:item/acc/base_' + kind}, 'overrides': ov})
    for r in GG.REGION:
        for kind in KINDS:
            dump(os.path.join(mdir, '%s_%s.json' % (r, kind)), {'parent': 'mmmo:item/acc/craft_%s_%s' % (r, kind)})


def main():
    import gen_gear3d as GG
    table = {e['id']: e for e in json.load(open(os.path.join(ASSETS, 'gear_looks.json'), encoding='utf-8'))['looks']}
    places = drop_places()
    rows = []
    # 基本: 元の絵の色のまま
    base = []
    for kind in KINDS:
        shape = SHAPES[kind][BASE_SHAPE[kind]]
        img = SH.draw(shape, SH.default_ramps(shape))
        write_png(img, 'base_' + kind)
        base.append(img)
    rows.append(('基本', base))
    for r in GG.REGION:
        L = GG.Look('craft_' + r, r, 'plain', kind='craft')
        imgs = [variant(L, k) for k in KINDS]
        for k, img in zip(KINDS, imgs):
            write_png(img, 'craft_%s_%s' % (r, k))
        rows.append(('製作 ' + r, imgs))
    for p in places:
        e = table.get(p)
        if e is None:
            print('見た目の一覧に無い場所:', p)
            continue
        L = GG.Look(p, e['region'], e['motif'])
        imgs = [variant(L, k) for k in KINDS]
        for k, img in zip(KINDS, imgs):
            write_png(img, '%s_%s' % (p, k))
        rows.append((p, imgs))
    missing = [p for p in places if p not in ACC_NAMES]
    assert not missing, missing
    lang = json.load(open(LANG, encoding='utf-8'))
    for p in places:
        lang['look.mmmo.%s.acc' % p] = ACC_NAMES[p]
    for k, v in (('ring', '指輪'), ('necklace', '首飾り'), ('bracelet', '腕輪')):
        lang['gear.mmmo.kind.' + k] = v
    dump(LANG, lang)
    apply_models()
    # 確認の絵(1 行 = 見た目、3 列 = 指輪・首飾り・腕輪)
    S, cols = 64, 4
    per = (len(rows) + cols - 1) // cols
    W, H = cols * (3 * S + 150), per * (S + 6) + 10
    sheet = Image.new('RGBA', (W, H), (120, 118, 124, 255))
    d = ImageDraw.Draw(sheet)
    for i, (name, imgs) in enumerate(rows):
        cx, cy = (i // per) * (3 * S + 150) + 6, (i % per) * (S + 6) + 6
        for j, img in enumerate(imgs):
            sheet.alpha_composite(img.resize((S, S), Image.NEAREST), (cx + j * S, cy))
        d.text((cx + 3 * S + 4, cy + S // 2 - 4), name.replace('製作 ', 'craft ').replace('基本', 'base')[:22], fill=(10, 10, 14, 255))
    os.makedirs(PREVIEW, exist_ok=True)
    sheet.save(os.path.join(PREVIEW, 'acc_looks.png'))
    print('acc_looks: 基本 3・製作 %d・落とし物 %d 場所' % (len(GG.REGION) * 3, len(places)))


if __name__ == '__main__':
    main()
