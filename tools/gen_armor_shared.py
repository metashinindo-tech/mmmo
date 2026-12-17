"""防具の形を型ごとに 1 つにする(依頼者の指示 2026-12-08「型ごとに共通でやってみよう」)。

形(tools/gen_armor_hd.py の組み立て)は 部位 × 型 ごとに 1 つ:
  assets/mmmo/geo/gear_shape/<品>_<型>.geo.json         体の形(胴は外套の下の形 _under も)
  assets/mmmo/models/item/gear/bb_armor/<品>_<型>.obj    持ち物の欄の立体
見た目ごとには絵だけ:
  assets/mmmo/textures/item/gear/<見た目>_arm.png(と _glowmask)
絵の並びは型ごとに決まった場所(部位ごとの帯の中。どの見た目でも同じ)なので、形の UV はどの見た目の絵にも合う。
品: helm(兜)・armor(胴)・greaves(脚)・boots(靴)。client/GearArmorRenderer が gear_looks.json の armor を見て読む。
"""
import os

import gen_armor_hd as HD
import gen_armor_motif as MO

ITEMS = ('helm', 'armor', 'greaves', 'boots')
FIELD = {'helm': 'helm', 'armor': 'chest', 'greaves': 'legs', 'boots': 'boots'}
W = 256


class Mats:
    """組み立てに渡す素材(見た目の素材 + 地域の毛皮)。"""

    def __init__(self, L):
        self.L = L
        self.fur = 'fur_white' if L.region == 'glacie' else 'fur_grey'

    def __getattr__(self, k):
        return getattr(self.L, k)


def types_of(item):
    return [t for (i, t) in HD.BUILDERS if i == item]


def shape_of(L):
    return {item: getattr(L, FIELD[item]) for item in ITEMS}


def build(GG, L, item, typ):
    a = GG.Armor('%s_%s' % (item, typ))
    HD.BUILDERS[(item, typ)](HD.Kit(a, GG), Mats(L))
    for c in a.cubes:
        assert c.bone in GG.SLOT_BONES[item], (item, typ, c.bone)
    return a


def motif_key(L):
    """主題の飾りの名前(同じ飾りの主題は 1 つにまとめる: salt → crystal)。飾りの無い主題は None。"""
    f = MO.MOTIFS.get(L.motif)
    return f.__name__[2:] if f else None


def extras(GG, L, item, key=None):
    """主題の飾りの箱(tools/gen_armor_motif.py。無ければ空)。"""
    key = key or motif_key(L)
    fn = MO.builder(key, item) if key else None
    a = GG.Armor('%s__%s' % (item, key))
    if fn:
        fn(HD.Kit(a, GG), Mats(L))
        for c in a.cubes:
            assert c.bone in GG.SLOT_BONES[item], (item, key, c.bone)
    return a.cubes


def shape_names(L):
    """部位 → 形の名前の後ろ(<型> か <型>__<主題>)。gear_looks.json の armor(GearLooks.armorShape が <品>_ を前に付ける)。"""
    key = motif_key(L)
    return {item: typ + ('__' + key if key and MO.builder(key, item) else '') for item, typ in shape_of(L).items()}


def full(GG, L, item, typ, key):
    """型の形 + 主題の飾りの箱と、その面の場所。"""
    places, _ = layout(GG, L)
    a = build(GG, L, item, typ)
    place = dict(places[(item, typ)])
    if key and MO.builder(key, item):
        n = len(a.cubes)
        a.cubes += extras(GG, L, item, key)
        a.name = '%s_%s__%s' % (item, typ, key)
        place.update({(n + i, f): v for (i, f), v in places[('x', key, item)].items()})
    return a, place


_LAYOUT = None


def layout(GG, L):
    """(品, 型) → 面の場所(絵全体の座標)。形は素材で変わらないので、どの見た目で組んでも同じ。"""
    global _LAYOUT
    if _LAYOUT is None:
        out, y = {}, 0
        for item in ITEMS:
            band = 0
            for typ in types_of(item):
                place, _, _ = GG.pack(build(GG, L, item, typ).cubes, W)
                h = max(py + fh for (px, py, fw, fh) in place.values())
                out[(item, typ)] = {k: (px, py + y, fw, fh) for k, (px, py, fw, fh) in place.items()}
                band = max(band, h)
            y += band
        # 主題の飾りの帯(主題ごとに 4 部位の飾りをまとめて詰める。見た目の主題は 1 つなので、主題どうしは同じ場所を使い回す)
        band = 0
        for key in sorted({f.__name__[2:] for f in MO.MOTIFS.values()}):
            cubes, owner = [], []
            for item in ITEMS:
                ex = extras(GG, L, item, key)
                owner += [(item, j) for j in range(len(ex))]
                cubes += ex
            if not cubes:
                continue
            place, _, _ = GG.pack(cubes, W)
            for (i, f), (px, py, fw, fh) in place.items():
                item, j = owner[i]
                out.setdefault(('x', key, item), {})[(j, f)] = (px, py + y, fw, fh)
            band = max(band, max(py + fh for (px, py, fw, fh) in place.values()))
        y += band
        H = 16
        while H < y:
            H += 16
        _LAYOUT = (out, H)
    return _LAYOUT


def armor_for(GG, L):
    """見た目の 4 部位を 1 つにした組(確認の絵用)。"""
    a = GG.Armor(L.id)
    for item, typ in shape_of(L).items():
        a.cubes += full(GG, L, item, typ, motif_key(L))[0].cubes
    return a


def write_look(GG, L):
    """見た目の絵(4 部位の型の場所だけ塗る)とアイテムのモデル。古い見た目ごとの形は消す。"""
    from PIL import Image
    places, H = layout(GG, L)
    img = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    glow = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    used = set()
    for item, typ in shape_of(L).items():
        fa, fplace = full(GG, L, item, typ, motif_key(L))
        cubes = fa.cubes
        for (i, f), (px, py, fw, fh) in fplace.items():
            GG.G.paint_face(img, glow, px, py, fw, fh, cubes[i], f, i * 7 + GG.G.FACES.index(f))
            used.update((x, y) for x in range(px, px + fw) for y in range(py, py + fh))
    # GeckoLib は光る絵が空だと落ちる: 使っていない隅に 1 画素
    corner = next((x, y) for y in range(H - 1, -1, -1) for x in range(W - 1, -1, -1) if (x, y) not in used)
    glow.putpixel(corner, (255, 255, 255, 255))
    tex = os.path.join(GG.ASSETS, 'textures/item/gear')
    img.save(os.path.join(tex, L.id + '_arm.png'))
    glow.save(os.path.join(tex, L.id + '_arm_glowmask.png'))
    mdir = os.path.join(GG.ASSETS, 'models/item/gear')
    for item, typ in shape_names(L).items():
        m = GG.obj_model(L.id, item, GG.DISPLAY['armor'])
        m['model'] = 'mmmo:models/item/gear/bb_armor/%s_%s.obj' % (item, typ)
        m['textures'] = {'gear': 'mmmo:item/gear/%s_arm' % L.id, 'particle': 'mmmo:item/gear/%s_arm' % L.id}
        GG.dump(os.path.join(mdir, '%s_%s.json' % (L.id, item)), m)
        old = os.path.join(mdir, L.id, item + '.obj')
        if os.path.exists(old):
            os.remove(old)
    for suffix in ('', '_under'):
        old = os.path.join(GG.ASSETS, 'geo/gear', L.id + suffix + '.geo.json')
        if os.path.exists(old):
            os.remove(old)


def write_shapes(GG, looks):
    """型(と主題)ごとの体の形と持ち物の欄の立体(looks の先頭は並びを決めるための見た目。形は素材で変わらない)。
    主題の飾り付きの形は looks の中で使われている組み合わせだけ書く。"""
    L = looks[0]
    places, H = layout(GG, L)
    folder = os.path.join(GG.ASSETS, 'models/item/gear/bb_armor')
    os.makedirs(folder, exist_ok=True)
    with open(os.path.join(folder, 'gear.mtl'), 'w') as f:
        f.write('# tools/gen_armor_shared.py が書く\nnewmtl gear\nKd 1.0 1.0 1.0\nmap_Kd #gear\n')
    combos = [(item, typ, None) for (item, typ) in HD.BUILDERS]
    for LL in looks:
        key = motif_key(LL) if LL.kind != 'sample' else None
        for item, typ in (shape_of(LL).items() if key else ()):
            if MO.builder(key, item) and (item, typ, key) not in combos:
                combos.append((item, typ, key))
    for item, typ, key in combos:
        a, place = full(GG, L, item, typ, key)
        name = a.name
        GG.write_geo(os.path.join(GG.ASSETS, 'geo/gear_shape', name + '.geo.json'), a, place, W, H)
        if item == 'armor':     # 外套の下: 肩の飾り(tag = shoulder)を除く
            keep = [j for j, c in enumerate(a.cubes) if c.tag != 'shoulder']
            u = GG.Armor(name + '_under')
            u.cubes = [a.cubes[j] for j in keep]
            GG.write_geo(os.path.join(GG.ASSETS, 'geo/gear_shape', name + '_under.geo.json'), u,
                         {(k, f): place[(j, f)] for k, j in enumerate(keep) for f in GG.G.FACES}, W, H)
        idx = list(range(len(a.cubes)))
        GG.write_obj(os.path.join(folder, name + '.obj'), a.cubes, idx, place, W, H, GG.armor_transform(a.cubes), 'gear.mtl')
    return H
