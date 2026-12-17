"""巨像の格子の等角の絵。python3 render.py grid.bin out.png [se|sw|ne|nw] [a] [cut_j]"""
import struct, sys
import numpy as np
from PIL import Image, ImageDraw

NAMES = None
COL = {
    'sandstone': (216, 200, 150), 'smooth_sandstone': (224, 212, 166), 'cut_sandstone': (208, 190, 138), 'chiseled_sandstone': (198, 178, 124),
    'sand': (232, 220, 172), 'smooth_sandstone_slab': (226, 214, 168), 'sandstone_stairs': (214, 198, 148),
    'oxidized_copper': (82, 162, 132), 'oxidized_cut_copper': (74, 150, 122), 'oxidized_chiseled_copper': (66, 132, 108),
    'waxed_weathered_copper': (104, 150, 112), 'waxed_weathered_cut_copper': (96, 140, 104), 'oxidized_copper_grate': (60, 120, 100),
    'red_terracotta': (150, 64, 48), 'orange_terracotta': (162, 84, 38), 'terracotta': (152, 94, 68), 'yellow_terracotta': (186, 132, 36),
    'shroomlight': (250, 170, 90), 'spruce_planks': (114, 84, 48), 'spruce_fence': (100, 74, 42), 'chain': (60, 64, 72), 'lantern': (250, 200, 100),
    'smooth_sandstone_stairs': (222, 210, 162), 'cut_sandstone_slab': (206, 188, 136), 'red_sand': (190, 102, 34), 'dead_bush': (120, 90, 40),
    'raw_gold_block': (222, 170, 50), 'cut_sandstone_slab_top': (206, 188, 136), 'brown_terracotta': (78, 52, 36),
    'smooth_sandstone_slab_top': (226, 214, 168), 'sandstone_wall': (214, 198, 148), 'decorated_pot': (150, 86, 60), 'bone_block': (230, 226, 210),
    'spruce_slab': (114, 84, 48), 'spruce_stairs': (114, 84, 48), 'ladder': (130, 100, 60), 'white_wool': (236, 236, 236), 'red_wool': (170, 40, 40),
    'gold_block': (246, 208, 60), 'smooth_red_sandstone': (186, 100, 40), 'cut_red_sandstone': (180, 96, 38), 'chiseled_red_sandstone': (170, 90, 36),
    'red_sandstone': (182, 98, 38), 'barrel': (120, 86, 50), 'hay_block': (190, 160, 40), 'oxidized_cut_copper_stairs': (74, 150, 122),
    'oxidized_cut_copper_slab': (74, 150, 122), 'polished_granite': (160, 104, 84), 'coarse_dirt': (110, 80, 56), 'packed_mud': (140, 106, 80),
    'mud_bricks': (136, 104, 76), 'mud_brick_stairs': (136, 104, 76), 'ground': (196, 150, 90),
    'stone': (125, 125, 125), 'andesite': (136, 136, 134), 'cobbled_deepslate': (77, 77, 80), 'tuff': (108, 109, 102), 'packed_ice': (141, 180, 250),
    'blue_ice': (116, 168, 253), 'ice': (160, 200, 255), 'snow_block': (248, 254, 254), 'snow': (248, 254, 254), 'stone_bricks': (122, 121, 122),
    'cracked_stone_bricks': (118, 117, 118), 'chiseled_stone_bricks': (119, 118, 119), 'stone_brick_stairs': (122, 121, 122), 'polished_andesite': (132, 134, 133),
    'polished_deepslate': (72, 72, 73), 'deepslate_tiles': (54, 54, 55), 'soul_lantern': (120, 220, 230), 'calcite': (223, 224, 220), 'diorite': (188, 188, 189),
    'polished_diorite': (192, 193, 194), 'gravel': (131, 127, 126), 'stone_brick_slab': (122, 121, 122), 'stone_brick_wall': (122, 121, 122),
    'deepslate_bricks': (70, 70, 71), 'light_blue_stained_glass': (102, 153, 216), 'sea_lantern': (172, 199, 190), 'cobblestone': (127, 127, 127),
    'mossy_stone_bricks': (115, 121, 105), 'polished_andesite_stairs': (132, 134, 133), 'deepslate_tile_stairs': (54, 54, 55), 'spruce_stairs': (114, 84, 48),
    'stone_brick_slab_top': (122, 121, 122),
    'mud': (60, 56, 60), 'packed_mud': (142, 106, 79), 'mud_bricks': (137, 104, 79), 'mud_brick_stairs': (137, 104, 79), 'mud_brick_slab': (137, 104, 79),
    'mud_brick_wall': (137, 104, 79), 'calcite': (223, 224, 220), 'dripstone_block': (134, 107, 92), 'water': (52, 82, 120), 'mangrove_roots': (75, 60, 40),
    'muddy_mangrove_roots': (70, 60, 50), 'mangrove_planks': (117, 54, 48), 'mangrove_stairs': (117, 54, 48), 'mangrove_slab': (117, 54, 48),
    'mangrove_fence': (117, 54, 48), 'moss_block': (89, 109, 45), 'moss_carpet': (89, 109, 45), 'chiseled_deepslate': (54, 54, 54), 'cobweb': (220, 220, 220),
    'barrier': (255, 60, 60), 'sculk': (12, 30, 36), 'soul_soil': (75, 57, 46), 'soul_fire': (80, 220, 230), 'end_rod': (240, 236, 230),
    'hanging_roots': (160, 115, 90), 'lily_pad': (50, 120, 40), 'gold_block': (246, 208, 61), 'mud_brick_slab_top': (137, 104, 79), 'mangrove_log': (84, 66, 36),
    'smooth_basalt': (72, 72, 78), 'cracked_deepslate_bricks': (64, 64, 65),
    'blackstone': (42, 36, 41), 'basalt': (80, 80, 84), 'smooth_basalt': (72, 72, 78), 'magma_block': (190, 80, 30), 'crying_obsidian': (60, 20, 110),
    'obsidian': (20, 18, 30), 'polished_blackstone': (53, 48, 56), 'polished_blackstone_bricks': (48, 42, 50), 'cracked_polished_blackstone_bricks': (44, 38, 46),
    'chiseled_polished_blackstone': (54, 49, 57), 'gilded_blackstone': (90, 70, 40), 'polished_blackstone_brick_stairs': (48, 42, 50),
    'polished_blackstone_brick_slab': (48, 42, 50), 'polished_blackstone_brick_wall': (48, 42, 50), 'blackstone_stairs': (42, 36, 41),
    'polished_tuff': (98, 104, 98), 'tuff_bricks': (98, 100, 92), 'chiseled_tuff': (90, 96, 88), 'polished_blackstone_brick_slab_top': (48, 42, 50),
    'polished_basalt': (90, 90, 92), 'tuff_brick_wall': (98, 100, 92), 'fire': (240, 150, 40), 'netherrack': (110, 50, 50), 'chiseled_tuff_bricks': (98, 100, 92),
    'polished_tuff_slab': (98, 104, 98), 'gray_wool': (62, 68, 71), 'dead_bush': (110, 80, 40),
    'grass_block': (110, 160, 70), 'dirt': (134, 96, 67), 'coarse_dirt': (119, 85, 59), 'podzol': (91, 63, 24), 'rooted_dirt': (144, 104, 77),
    'fern': (80, 130, 50), 'brown_mushroom': (150, 112, 82), 'dark_oak_log': (60, 46, 26), 'spruce_log': (58, 37, 16), 'oak_log': (109, 85, 50),
    'stripped_dark_oak_wood': (96, 76, 49), 'stripped_spruce_wood': (115, 89, 52), 'stripped_oak_log': (177, 144, 86), 'oak_wood': (109, 85, 50),
    'spruce_planks': (114, 84, 48), 'spruce_slab': (114, 84, 48), 'spruce_fence': (114, 84, 48), 'oak_planks': (162, 130, 78), 'dark_oak_planks': (66, 43, 20),
    'oak_leaves': (70, 120, 40), 'azalea_leaves': (90, 130, 45), 'flowering_azalea_leaves': (150, 110, 150), 'brown_mushroom_block': (149, 111, 81),
    'mushroom_stem': (203, 196, 185), 'shroomlight': (240, 146, 70), 'white_wool': (234, 236, 236), 'spruce_slab_top': (114, 84, 48),
    'mossy_cobblestone': (110, 118, 94), 'red_mushroom_block': (200, 46, 45), 'white_carpet': (234, 236, 236), 'dark_oak_stairs': (66, 43, 20),
    'stripped_spruce_log': (115, 89, 52), 'dark_oak_wood': (60, 46, 26),

}
SLABS = ('slab',)


def load(path):
    with open(path, 'rb') as f:
        sx, sz, ny = struct.unpack('>iii', f.read(12))
        g = np.frombuffer(f.read(), dtype='>i2').astype(np.int32).reshape(ny, sz, sx)
    return g


def render(g, names, out, view='se', a=3, cut=None, ground=8):
    ny, sz, sx = g.shape
    mat = g & 0xFF
    if cut is not None:
        mat = mat.copy(); mat[cut:] = 0
    # 地面(j < ground は砂の地面で埋める。見やすく)
    solid = mat > 0
    solid[:ground] = True
    # 向き: 絵の右下が見る方
    if view == 'sw':
        mat = mat[:, :, ::-1]; solid = solid[:, :, ::-1]
    elif view == 'ne':
        mat = mat[:, ::-1, :]; solid = solid[:, ::-1, :]
    elif view == 'nw':
        mat = mat[:, ::-1, ::-1]; solid = solid[:, ::-1, ::-1]
    W = (sx + sz) * a + 4
    H = (sx + sz) * a // 2 + ny * a + 4
    img = Image.new('RGB', (W, H), (150, 186, 220))
    d = ImageDraw.Draw(img)
    ox = sz * a + 2
    oy = ny * a + 2
    # 見える面だけ(上・東・南のどれかが空き)
    pad = np.zeros((ny + 1, sz + 1, sx + 1), bool)
    pad[:ny, :sz, :sx] = solid
    top = solid & ~pad[1:, :sz, :sx]
    east = solid & ~pad[:ny, :sz, 1:]
    south = solid & ~pad[:ny, 1:, :sx]
    vis = top | east | south
    js, ks, is_ = np.nonzero(vis)
    order = np.argsort(js + ks + is_, kind='stable')
    for n in order:
        j, k, i = js[n], ks[n], is_[n]
        m = mat[j, k, i]
        name = names[m] if m > 0 else 'ground'
        c = COL.get(name, (255, 0, 255))
        if m == 0 and j < ground:
            c = (200, 160, 100)
        x = ox + (i - k) * a
        y = oy + (i + k) * a // 2 - j * a + (sx + sz) * 0  #
        y = oy + (i + k) * a / 2 - j * a
        h = a / 2 if 'slab' in name and 'top' not in name else a
        if top[j, k, i]:
            yt = y + (a - h)
            d.polygon([(x, yt), (x + a, yt + a / 2), (x, yt + a), (x - a, yt + a / 2)], fill=c)
        if east[j, k, i]:
            cc = tuple(int(v * 0.78) for v in c)
            d.polygon([(x + a, y + a / 2 + (a - h)), (x + a, y + a / 2 + a), (x, y + a + a), (x, y + a + (a - h))], fill=cc)
        if south[j, k, i]:
            cc = tuple(int(v * 0.62) for v in c)
            d.polygon([(x - a, y + a / 2 + (a - h)), (x - a, y + a / 2 + a), (x, y + a + a), (x, y + a + (a - h))], fill=cc)
    img.save(out)


if __name__ == '__main__':
    import re
    import os
    src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), os.environ.get('SHAPE_JAVA', '../../src/main/java/com/mmmo/world/ColossusShape.java'))).read()
    arr = re.search(r'M_NAMES = \{(.*?)\};', src, re.S).group(1)
    names = re.findall(r'"([a-z_]+)"', arr)
    g = load(sys.argv[1])
    view = sys.argv[3] if len(sys.argv) > 3 else 'se'
    a = int(sys.argv[4]) if len(sys.argv) > 4 else 3
    cut = int(sys.argv[5]) if len(sys.argv) > 5 else None
    render(g, names, sys.argv[2], view, a, cut)
