package com.mmmo.world;

import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * リーフェ T1 西の牧場の町ハルヴェン(純関数)。作り直し(依頼者の指示 2026-11-18「最初の町と同じ作り方: 区画整理・広い道・全部の建物の内装・照明・
 * NPC は建物の中。ファンタジーライフを参考」): 形は全部 tools/gen_ranch.py が書く型(mmmo_stamps/halven_*.stamp)と一覧(halven.json)。
 * 西の門(参考 0794)から東西の大通り(幅 7)が円い広場へ、南北の通り(幅 5)、東を南北に沈んだ水路と水車小屋(参考 0790)、家は白壁と若草色の銅の屋根(参考 0795)。
 * 座標は町の中心からの (u, v)。北 = −v。地面の高さは G。
 */
public final class RanchLayout {

    public static final WorldLayout.Site SITE = WorldLayout.settlement("ranch");
    public static final int CX = SITE.x(), CZ = SITE.z(), G = SITE.y();
    /** 描く範囲。 */
    public static final int R = 60;
    /** 型で組んだ町(tools/gen_ranch.py)。 */
    public static final TownPlan PLAN = new TownPlan("halven", CX, CZ, G);

    /** 前の町(版 59 まで)の型。作り直しで前の建物の残りを消すため、地形のブロックの一覧へ入れる。 */
    private static final List<String> LEGACY_STAMPS = List.of("ranch_gate", "ranch_cottage", "ranch_cottage_small", "ranch_mill", "ranch_barn", "ranch_wheel");

    private RanchLayout() {}

    public static boolean covers(int x, int z) {
        int u = x - CX, v = z - CZ;
        return u * u + v * v <= R * R;
    }

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState();

    /** 前の町の地面と飾りのブロック(作り直しで消すため)。 */
    public static final List<Block> BLOCKS = List.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.DIRT_PATH, Blocks.SAND, Blocks.COARSE_DIRT, Blocks.GRAVEL,
            Blocks.WATER, Blocks.STONE, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.OAK_FENCE,
            Blocks.LANTERN, Blocks.LODESTONE, Blocks.HAY_BLOCK, Blocks.SHORT_GRASS, Blocks.STONE_BRICKS, Blocks.WATER_CAULDRON, Blocks.STRIPPED_OAK_LOG,
            Blocks.OAK_SLAB, Blocks.CHAIN, Blocks.BARREL, Blocks.FARMLAND, Blocks.WHEAT, Blocks.DANDELION, Blocks.POPPY, Blocks.OXEYE_DAISY,
            Blocks.CORNFLOWER, Blocks.ROOTED_DIRT, Blocks.SPRUCE_SLAB, Blocks.VINE);

    /** 型を含めた全部のブロック(地形の作り直しの一覧へ)。 */
    public static java.util.Set<Block> allBlocks() {
        java.util.Set<Block> out = new java.util.HashSet<>(BLOCKS);
        out.addAll(Stamps.blocks(LEGACY_STAMPS));
        out.addAll(PLAN.blocks());
        return out;
    }

    /** 描く: 地面の上を空け、下を土にしてから、地面の型と建物の型を置く。 */
    public static void overlay(int x, int z, BlockState[] col) {
        int g = G - WorldShape.MIN_Y;
        for (int i = g + 1; i < Math.min(col.length, g + 50); i++) col[i] = AIR;
        for (int i = g - 4; i < g; i++) col[i] = DIRT;
        col[g] = GRASS;
        PLAN.apply(x, z, col);
    }
}
