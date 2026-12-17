package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 採集ポイントの置き場所(P4。純関数)。リーフェとエルダの自然の地面に、格子(CELL)ごとに確率 PROB で 1 つ。
 * 拠点・道・名所・洞窟・祭壇の近く(WorldLayout.clearOfTrees)と、(2026-11-22 まで: リーフェの P1 の物の近く・狩場の中。今は置く)、地域の境の混ざった所(地面の地域と区分けが違う所)には置かない。
 * 種類は地域と土地柄で決める: リーフェ = 野の薬草・樫の切り株・鉄の鉱脈(丘の岩の上は鉄)、エルダ = 森の薬草・古樫の切り株・森鉄の鉱脈・苔水晶(茸の森は茸)、
 * グラシエ = 樅の切り株・雪割草・氷鋼の鉱脈・氷晶の塊(岩の上は鉱脈と氷晶)。
 * ノクト = 狩場ごと(泥炭の荒野 = 沼鉄、沼・池・浅瀬 = 薬草と黒玉、舟の墓場・人形の枯れ林 = 糸杉、墓所の原 = 黒玉と薬草、葦原 = 薬草)、狩場の外は 4 種を混ぜる。
 * カルム = 荒野の薬草・椰子の切り株・陽鋼の鉱脈・玻璃の塊(塩の平原は塩の塊と玻璃、オアシスの草地は椰子)。
 */
public final class GatherSpots {

    /** 格子の大きさと、1つの格子に置く確率(私の判断の初期値)。 */
    public static final int CELL = 26;
    public static final double PROB = 0.7;   // 0.5 → 0.7(依頼者の指示 2026-11-17: 区画はそのまま確率だけ上げる)
    private static final int SEED = WorldShape.SEED + 811;
    /** リーフェで P1 の物から離す度合いの下限(0.6 → 無し。2026-11-22。P1 の物のすぐ近くは clearOfTrees が避ける)。 */
    public static final double RIEFE_FAR = -1;

    private GatherSpots() {}

    /** 置くブロック(登録の後に名前で引く)。 */
    private static final class Nodes {
        static final Block IRON = get("iron_vein"), SYLVAN = get("sylvan_vein"), CRYSTAL = get("crystal_cluster"), OAK = get("oak_stump"),
                ELDER = get("elder_stump"), MEADOW = get("meadow_herbs"), FOREST = get("forest_herbs"), MUSHROOM = get("mushroom_patch"),
                FROST = get("frost_vein"), ICE = get("ice_crystal"), FIR = get("fir_stump"), SNOW = get("snow_herbs"),
                BOG_IRON = get("bog_iron_vein"), JET = get("jet_cluster"), CYPRESS = get("cypress_stump"), MARSH = get("marsh_herbs"),
                SUNSTEEL = get("sunsteel_vein"), PALM = get("palm_stump"), GLASS = get("glass_cluster"), DESERT = get("desert_herbs"), SALT = get("salt_crust");

        private static Block get(String name) {
            return BuiltInRegistries.BLOCK.get(Mmmo.id(name));
        }
    }

    /** 地形の作り直しで置き換えてよいブロック(WorldShape.PALETTE へ)。 */
    public static List<Block> blocks() {
        return List.of(Nodes.IRON, Nodes.SYLVAN, Nodes.CRYSTAL, Nodes.OAK, Nodes.ELDER, Nodes.MEADOW, Nodes.FOREST, Nodes.MUSHROOM,
                Nodes.FROST, Nodes.ICE, Nodes.FIR, Nodes.SNOW,
                Nodes.BOG_IRON, Nodes.JET, Nodes.CYPRESS, Nodes.MARSH,
                Nodes.SUNSTEEL, Nodes.PALM, Nodes.GLASS, Nodes.DESERT, Nodes.SALT);
    }

    /** 格子 (cx, cz) の候補の場所(無ければ null)。 */
    public static int[] candidate(int cx, int cz) {
        if (Noise.rand01(cx, cz, SEED) >= PROB) return null;
        int x = cx * CELL + 3 + (int) (Noise.rand01(cx, cz, SEED + 1) * (CELL - 6));
        int z = cz * CELL + 3 + (int) (Noise.rand01(cx, cz, SEED + 2) * (CELL - 6));
        return new int[] {x, z};
    }

    /**
     * 列 (x, z) に採集ポイントを置く(地面 h の 1 つ上)。置いたら true。
     *
     * @param rock     地面が岩(丘の上)
     * @param mycelium 地面が菌糸(茸の森)
     * @param var      土地柄の雑音(エルダ: 0.44 未満 = 深い森。カルム: 0.36 未満 = 塩の平原、0.6 より上 = 赤い砂)
     * @param far      リーフェで P1 の物から離れている度合い
     * @param zoned    狩場の中(リーフェ)
     */
    public static boolean place(int x, int z, int h, Continent.Region reg, boolean rock, boolean mycelium, double var, double far, boolean zoned, BlockState[] col) {
        if (reg != Continent.Region.RIEFE && reg != Continent.Region.ELDA && reg != Continent.Region.GLACIE && reg != Continent.Region.NOCTE && reg != Continent.Region.CALM) return false;
        // リーフェ: P1 の物のすぐ近くだけ避ける(依頼者の指摘 2026-11-22「少なすぎ」: 前は far ≤ 0.6 と狩場の中も避けていて、ほかの地域の 1 割ほどしか無かった。
        // 狩場の中にも置く。エルダ以降も狩場の中に置いている)
        if (reg == Continent.Region.RIEFE && far <= RIEFE_FAR) return false;
        int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
        int[] c = candidate(cx, cz);
        if (c == null || c[0] != x || c[1] != z || Continent.regionAt(x, z) != reg || WorldLayout.clearOfTrees(x, z)) return false;
        double r = Noise.rand01(cx, cz, SEED + 3);
        Block b;
        if (reg == Continent.Region.NOCTE) b = nocte(x, z, r);
        else if (reg == Continent.Region.CALM) {
            if (col[h - WorldShape.MIN_Y].is(Blocks.GRASS_BLOCK)) b = r < 0.7 ? Nodes.PALM : Nodes.DESERT;                     // オアシスの草地
            else if (var < 0.36) b = r < 0.6 ? Nodes.SALT : Nodes.GLASS;                                                     // 塩の平原
            else if (var > 0.6) b = r < 0.5 ? Nodes.SUNSTEEL : r < 0.75 ? Nodes.DESERT : Nodes.GLASS;                        // 赤い砂
            else b = r < 0.35 ? Nodes.DESERT : r < 0.55 ? Nodes.PALM : r < 0.8 ? Nodes.SUNSTEEL : Nodes.GLASS;
        } else if (reg == Continent.Region.GLACIE) {
            if (rock) b = r < 0.6 ? Nodes.FROST : Nodes.ICE;                                                                  // 岩の上
            else b = r < 0.35 ? Nodes.FIR : r < 0.65 ? Nodes.SNOW : r < 0.85 ? Nodes.FROST : Nodes.ICE;
        } else if (reg == Continent.Region.RIEFE) b = rock ? Nodes.IRON : r < 0.4 ? Nodes.MEADOW : r < 0.7 ? Nodes.OAK : Nodes.IRON;
        else if (mycelium) b = r < 0.7 ? Nodes.MUSHROOM : Nodes.FOREST;
        else if (var < 0.44) b = r < 0.4 ? Nodes.ELDER : r < 0.7 ? Nodes.FOREST : r < 0.88 ? Nodes.SYLVAN : Nodes.CRYSTAL;
        else b = r < 0.4 ? Nodes.FOREST : r < 0.65 ? Nodes.SYLVAN : r < 0.85 ? Nodes.ELDER : Nodes.CRYSTAL;
        col[h + 1 - WorldShape.MIN_Y] = b.defaultBlockState();
        return true;
    }

    /** ノクトの狩場の縁から足す幅(この内は狩場の種類。私の判断の初期値)。 */
    private static final int NOCTE_MARGIN = 25;

    /** ノクトの種類: 近い狩場の種類、狩場の外は 4 種を混ぜる。 */
    private static Block nocte(int x, int z, double r) {
        for (WorldLayout.Zone zone : WorldLayout.NOCT_ZONES) {
            if (Math.hypot(x - zone.x(), z - zone.z()) > zone.radius() + NOCTE_MARGIN) continue;
            return switch (zone.id()) {
                case "noct_peat_moor" -> Nodes.BOG_IRON;
                case "noct_coffin_marsh", "noct_toad_pond", "noct_weed_shallows" -> r < 0.6 ? Nodes.MARSH : Nodes.JET;
                case "noct_boat_graves", "noct_puppet_wood" -> Nodes.CYPRESS;
                case "noct_grave_flats" -> r < 0.6 ? Nodes.JET : Nodes.MARSH;
                default -> Nodes.MARSH;   // 葦原
            };
        }
        return r < 0.3 ? Nodes.MARSH : r < 0.55 ? Nodes.CYPRESS : r < 0.8 ? Nodes.BOG_IRON : Nodes.JET;
    }
}
