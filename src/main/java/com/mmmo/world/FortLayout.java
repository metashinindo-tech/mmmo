package com.mmmo.world;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 砦(クランハウス)の形(純関数)。依頼者の指示 2026-11-24「砦を二回り大きく、仮置きの砦をちゃんと作る(今は野原のまま)」で作り直した(地形の版 97)。
 * 門の向きを北に揃えた座標(lx, lz。門は lz = -HALF の側)で描く。門は枝道の側に開く(WorldLayout.Fort.side)。
 * - 城壁: 厚み 3・高さ WALL_H。上は歩ける(外側に狭間、内側に灯り)。外の面の下 2 段は基礎の石、上の縁は飾りの石。
 * - 四隅の塔: 8×8 の中が空いた塔(高さ TOWER_H)。中庭と城壁の上から入れ、はしごで中の床・屋上へ。外の面に矢狭間。
 * - 城門楼: 門の両脇の塔と、門の上の通り(城壁の上の道がここを抜ける)。門の通り道の外の 2 列が落とし格子(Sieges.setGate)。
 * - 本丸(城)は砦の真ん中(依頼者の指示 2026-11-24「砦の城を中心(旗の位置)に、旗は城の地下一階に」)。石の大広間と屋上の塔、地下 1 階に旗の台の広間(広間の東の段で下りる)。
 * - 中庭: 門から本丸へまっすぐの石畳、横の道。兵舎・厩と武具置き場・
 *   訓練場・井戸・城壁へ上る段・灯りの柱。地面と材は地域ごと(リーフェ = 石、エルダ = 苔の石、カルム = 砂岩、グラシエ = 深層岩、ノクト = 泥れんが)。
 */
public final class FortLayout {

    /** 城壁の外側までの半分の幅、壁の高さ、塔の高さ、城門の半分の幅と高さ。 */
    public static final int HALF = 32, WALL_H = 8, TOWER_H = 15, GATE_HALF = 2, GATE_H = 5;
    /** 城壁の厚み(輪 HALF-2 〜 HALF)。塔は TOWER_IN 〜 HALF+1 の四角。 */
    public static final int WALL_T = 3, TOWER_IN = HALF - 6;
    /** 城門楼(門の両脇の塔と門の上): 横の半分の幅・中庭への出っ張り・高さ。 */
    public static final int GATEHOUSE_HALF = 8, GATEHOUSE_IN = HALF - 6, GATEHOUSE_H = 13;
    /** 本丸: 横の半分の幅・奥行き(lz。真ん中が旗の位置)・壁の高さ。屋上の塔の半分の幅・奥行き・高さ。 */
    public static final int KEEP_HALF = 11, KEEP_Z0 = -8, KEEP_Z1 = 8, KEEP_H = 11,
            KEEP_TOWER_HALF = 4, KEEP_TOWER_Z0 = -2, KEEP_TOWER_Z1 = 5, KEEP_TOWER_H = 18;
    /** 地下 1 階: 床の深さ(地面から下へ。床の上に立つ)・天井までの高さ。下りる段は東(lx = STAIR_X0〜STAIR_X0+1)の rel = STAIR_R0〜STAIR_R0+DEPTH-1。 */
    public static final int BASEMENT_DEPTH = 5, STAIR_X0 = 7, STAIR_R0 = 3;
    /** この形になった地形の版(前の版の区画は、持ち主の居る砦でも作り直す)。 */
    public static final int SHAPE_SINCE = 101;
    /** overlay の結果: 砦の外、砦の列(ここで終わり)。YARD は前の版の名残(今は返さない)。 */
    public static final int NONE = 0, STRUCTURE = 1, YARD = 2;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(),
            LANTERN = Blocks.LANTERN.defaultBlockState(), HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true),
            HAY = Blocks.HAY_BLOCK.defaultBlockState(), TARGET = Blocks.TARGET.defaultBlockState(), ANVIL = Blocks.ANVIL.defaultBlockState(),
            CARPET = Blocks.RED_CARPET.defaultBlockState();

    /** 地域ごとの材。share = 混ぜる石の割合。 */
    record Theme(BlockState main, BlockState alt, double share, BlockState crack, BlockState base, BlockState trim, BlockState pave, BlockState path,
                 BlockState ground1, BlockState ground2, BlockState ground3, BlockState plank, BlockState log, BlockState roof, BlockState roofSlab,
                 BlockState fence, BlockState post) {
        void addTo(Set<Block> out) {
            for (BlockState s : new BlockState[] {main, alt, crack, base, trim, pave, path, ground1, ground2, ground3, plank, log, roof, roofSlab, fence, post})
                out.add(s.getBlock());
        }
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private static final Theme RIEFE = new Theme(s(Blocks.STONE_BRICKS), s(Blocks.MOSSY_STONE_BRICKS), 0.12, s(Blocks.CRACKED_STONE_BRICKS), s(Blocks.COBBLESTONE),
            s(Blocks.CHISELED_STONE_BRICKS), s(Blocks.POLISHED_ANDESITE), s(Blocks.GRAVEL), s(Blocks.GRASS_BLOCK), s(Blocks.COARSE_DIRT), s(Blocks.DIRT_PATH),
            s(Blocks.OAK_PLANKS), s(Blocks.OAK_LOG), s(Blocks.DARK_OAK_PLANKS), s(Blocks.DARK_OAK_SLAB), s(Blocks.OAK_FENCE), s(Blocks.STONE_BRICK_WALL));
    private static final Theme ELDA = new Theme(s(Blocks.MOSSY_STONE_BRICKS), s(Blocks.STONE_BRICKS), 0.35, s(Blocks.CRACKED_STONE_BRICKS), s(Blocks.MOSSY_COBBLESTONE),
            s(Blocks.CHISELED_STONE_BRICKS), s(Blocks.STONE_BRICKS), s(Blocks.DIRT_PATH), s(Blocks.MOSS_BLOCK), s(Blocks.PODZOL), s(Blocks.GRASS_BLOCK),
            s(Blocks.SPRUCE_PLANKS), s(Blocks.SPRUCE_LOG), s(Blocks.DARK_OAK_PLANKS), s(Blocks.DARK_OAK_SLAB), s(Blocks.SPRUCE_FENCE), s(Blocks.MOSSY_STONE_BRICK_WALL));
    private static final Theme CALM = new Theme(s(Blocks.CUT_SANDSTONE), s(Blocks.SANDSTONE), 0.3, s(Blocks.SMOOTH_SANDSTONE), s(Blocks.SMOOTH_SANDSTONE),
            s(Blocks.CHISELED_SANDSTONE), s(Blocks.SMOOTH_SANDSTONE), s(Blocks.SANDSTONE), s(Blocks.SAND), s(Blocks.RED_SAND), s(Blocks.COARSE_DIRT),
            s(Blocks.ACACIA_PLANKS), s(Blocks.ACACIA_LOG), s(Blocks.ORANGE_TERRACOTTA), s(Blocks.SANDSTONE_SLAB), s(Blocks.ACACIA_FENCE), s(Blocks.SANDSTONE_WALL));
    private static final Theme GLACIE = new Theme(s(Blocks.DEEPSLATE_BRICKS), s(Blocks.POLISHED_DEEPSLATE), 0.25, s(Blocks.CRACKED_DEEPSLATE_BRICKS), s(Blocks.COBBLED_DEEPSLATE),
            s(Blocks.CHISELED_DEEPSLATE), s(Blocks.POLISHED_DEEPSLATE), s(Blocks.GRAVEL), s(Blocks.SNOW_BLOCK), s(Blocks.GRAVEL), s(Blocks.COARSE_DIRT),
            s(Blocks.SPRUCE_PLANKS), s(Blocks.SPRUCE_LOG), s(Blocks.DEEPSLATE_TILES), s(Blocks.DEEPSLATE_TILE_SLAB), s(Blocks.SPRUCE_FENCE), s(Blocks.DEEPSLATE_BRICK_WALL));
    private static final Theme NOCTE = new Theme(s(Blocks.MUD_BRICKS), s(Blocks.PACKED_MUD), 0.25, s(Blocks.MUD_BRICKS), s(Blocks.POLISHED_BLACKSTONE_BRICKS),
            s(Blocks.CHISELED_POLISHED_BLACKSTONE), s(Blocks.PACKED_MUD), s(Blocks.DIRT_PATH), s(Blocks.MUD), s(Blocks.COARSE_DIRT), s(Blocks.MOSS_BLOCK),
            s(Blocks.MANGROVE_PLANKS), s(Blocks.MANGROVE_LOG), s(Blocks.DARK_OAK_PLANKS), s(Blocks.MANGROVE_SLAB), s(Blocks.MANGROVE_FENCE), s(Blocks.MUD_BRICK_WALL));

    private static final Map<String, Theme> THEMES = new HashMap<>();

    /** 地形の作り直しで置き換えてよいブロック(WorldShape.PALETTE に足す)。 */
    public static final Set<Block> BLOCKS;

    static {
        for (WorldLayout.Fort f : WorldLayout.FORTS) {
            THEMES.put(f.id(), switch (Continent.regionAt(f.x(), f.z())) {
                case ELDA -> ELDA;
                case CALM -> CALM;
                case GLACIE -> GLACIE;
                case NOCTE -> NOCTE;
                default -> RIEFE;
            });
        }
        Set<Block> all = new HashSet<>();
        for (Theme t : new Theme[] {RIEFE, ELDA, CALM, GLACIE, NOCTE}) t.addTo(all);
        all.addAll(java.util.List.of(Blocks.LANTERN, Blocks.LADDER, Blocks.WATER, Blocks.HAY_BLOCK, Blocks.TARGET, Blocks.ANVIL, Blocks.RED_CARPET));
        BLOCKS = Set.copyOf(all);
    }

    private FortLayout() {}

    static Theme theme(WorldLayout.Fort f) {
        Theme t = THEMES.get(f.id());
        return t == null ? RIEFE : t;
    }

    /** 真ん中の台のまん中の石(地域の飾りの石)。 */
    public static BlockState daisStone(WorldLayout.Fort f) {
        return theme(f).trim();
    }

    /** その列を含む砦(塔のはみ出しまで)。無ければ null。 */
    @Nullable
    public static WorldLayout.Fort at(int x, int z) {
        for (WorldLayout.Fort f : WorldLayout.FORTS) {
            if (Math.abs(x - f.x()) <= HALF + 1 && Math.abs(z - f.z()) <= HALF + 1) return f;
        }
        return null;
    }

    /** 門の向きを北に揃えた座標(lx = 門に沿った横、lz = 門が -HALF の側)。 */
    public static int[] local(WorldLayout.Fort f, int x, int z) {
        int dx = x - f.x(), dz = z - f.z();
        return switch (f.side()) {
            case 0 -> new int[] {dx, dz};
            case 1 -> new int[] {dz, -dx};
            case 2 -> new int[] {-dx, -dz};
            default -> new int[] {-dz, dx};
        };
    }

    /** local の逆: 門の向きを北に揃えた座標 (lx, lz) → 世界の (x, z)(攻城戦: 門・旗・復活の場所)。 */
    public static int[] world(WorldLayout.Fort f, int lx, int lz) {
        return switch (f.side()) {
            case 0 -> new int[] {f.x() + lx, f.z() + lz};
            case 1 -> new int[] {f.x() - lz, f.z() + lx};
            case 2 -> new int[] {f.x() - lx, f.z() - lz};
            default -> new int[] {f.x() + lz, f.z() - lx};
        };
    }

    /** 門の向きを北に揃えた向き → 世界の向き。 */
    public static Direction world(WorldLayout.Fort f, Direction local) {
        Direction d = local;
        for (int i = 0; i < f.side(); i++) d = d.getClockWise();
        return d;
    }

    /** 城門の落とし格子の所(通り道の外の 2 列)か。 */
    public static boolean gate(int lx, int lz) {
        return lz <= -(HALF - 1) && lz >= -HALF && Math.abs(lx) <= GATE_HALF;
    }

    /** 四隅の塔か。 */
    public static boolean tower(int lx, int lz) {
        int ax = Math.abs(lx), az = Math.abs(lz);
        return ax >= TOWER_IN && az >= TOWER_IN && ax <= HALF + 1 && az <= HALF + 1;
    }

    /** 城門楼(門の両脇の塔と門の上・門の通り道)か。 */
    public static boolean gatehouse(int lx, int lz) {
        return Math.abs(lx) <= GATEHOUSE_HALF && lz <= -GATEHOUSE_IN && lz >= -(HALF + 1);
    }

    /** 中庭(城壁の内側。本丸・兵舎などの建物と真ん中の台を含む)か。 */
    public static boolean yard(int lx, int lz) {
        return Math.max(Math.abs(lx), Math.abs(lz)) <= HALF - WALL_T && !tower(lx, lz) && !gatehouse(lx, lz);
    }

    /** 城壁・塔・城門楼か。 */
    public static boolean wall(int lx, int lz) {
        int ring = Math.max(Math.abs(lx), Math.abs(lz));
        return tower(lx, lz) || gatehouse(lx, lz) || (ring >= HALF - WALL_T + 1 && ring <= HALF);
    }

    /** 中庭の真ん中(砦の旗を立てる台)か。 */
    public static boolean dais(int lx, int lz) {
        return Math.abs(lx) <= 2 && Math.abs(lz) <= 2;
    }

    /** 本丸か。 */
    public static boolean keep(int lx, int lz) {
        return Math.abs(lx) <= KEEP_HALF && lz >= KEEP_Z0 && lz <= KEEP_Z1;
    }

    /** 混ぜた石(苔・ひびを少し)。 */
    private static BlockState stone(Theme t, int x, int y, int z) {
        double r = Noise.rand01(x * 3 + y * 101, z * 5 - y * 37, WorldShape.SEED + 71);
        if (r < t.share()) return t.alt();
        if (r < t.share() + 0.06) return t.crack();
        return t.main();
    }

    public static int overlay(int x, int z, BlockState[] col) {
        WorldLayout.Fort f = at(x, z);
        if (f == null) return NONE;
        int[] l = local(f, x, z);
        int lx = l[0], lz = l[1], ring = Math.max(Math.abs(lx), Math.abs(lz));
        boolean tower = tower(lx, lz), gh = gatehouse(lx, lz);
        if (!tower && !gh && ring > HALF) return NONE;
        Theme t = theme(f);
        int g = f.y() - WorldShape.MIN_Y;
        for (int i = g + 1; i <= g + Forts.DECOR_H && i < col.length; i++) col[i] = AIR;
        for (int i = g - 3; i < g; i++) if (col[i].isAir() || col[i].is(Blocks.WATER)) col[i] = t.base();
        col[g] = t.base();
        if (tower) towerCol(f, t, x, z, lx, lz, g, col);
        else if (gh) gatehouseCol(t, x, z, lx, lz, g, col);
        else if (ring >= HALF - WALL_T + 1) curtainCol(t, x, z, lx, lz, g, col);
        else inner(f, t, x, z, lx, lz, g, col);
        return STRUCTURE;
    }

    // ---- 城壁

    private static void curtainCol(Theme t, int x, int z, int lx, int lz, int g, BlockState[] col) {
        int ax = Math.abs(lx), az = Math.abs(lz), ring = Math.max(ax, az);
        int along = az >= ax ? lx : lz;
        boolean outer = ring == HALF, inner = ring == HALF - WALL_T + 1;
        for (int y = 1; y <= WALL_H; y++) col[g + y] = outer && y <= 2 ? t.base() : stone(t, x, y, z);
        if (outer) {
            col[g + WALL_H] = t.trim();
            col[g + WALL_H + 1] = stone(t, x, WALL_H + 1, z);
            if (Math.floorMod(along, 3) != 1) col[g + WALL_H + 2] = stone(t, x, WALL_H + 2, z);
            // 外の面のくぼみ(矢狭間)
            if (Math.floorMod(along, 8) == 4) col[g + WALL_H - 3] = col[g + WALL_H - 2] = AIR;
        }
        // 城壁の上の道の灯り
        if (inner && Math.floorMod(along, 10) == 5) col[g + WALL_H + 1] = LANTERN;
    }

    // ---- 四隅の塔(中が空いた塔。はしごで中の床と屋上へ)

    private static void towerCol(WorldLayout.Fort f, Theme t, int x, int z, int lx, int lz, int g, BlockState[] col) {
        int ax = Math.abs(lx), az = Math.abs(lz), sx = lx > 0 ? 1 : -1;
        boolean shell = ax == TOWER_IN || ax == HALF + 1 || az == TOWER_IN || az == HALF + 1;
        if (shell) {
            for (int y = 1; y <= TOWER_H; y++) col[g + y] = y <= 2 ? t.base() : stone(t, x, y, z);
            col[g + TOWER_H] = t.trim();
            col[g + TOWER_H + 1] = stone(t, x, TOWER_H + 1, z);
            int along = ax == TOWER_IN || ax == HALF + 1 ? az : ax;
            if (Math.floorMod(along, 2) == 0 || (along == TOWER_IN || along == HALF + 1)) col[g + TOWER_H + 2] = stone(t, x, TOWER_H + 2, z);
            // 中庭からの戸口と、城壁の上の道からの戸口
            if (ax == TOWER_IN && (az == TOWER_IN + 1 || az == TOWER_IN + 2) || az == TOWER_IN && (ax == TOWER_IN + 1 || ax == TOWER_IN + 2))
                for (int y = 1; y <= 3; y++) col[g + y] = AIR;
            if (ax == TOWER_IN && (az == HALF - 2 || az == HALF - 1) || az == TOWER_IN && (ax == HALF - 2 || ax == HALF - 1))
                for (int y = WALL_H + 1; y <= WALL_H + 2; y++) col[g + y] = AIR;
            // 外の面の矢狭間
            if ((ax == HALF + 1 && (az == HALF - 3 || az == HALF - 2)) || (az == HALF + 1 && (ax == HALF - 3 || ax == HALF - 2))) {
                col[g + 5] = col[g + 6] = AIR;
                col[g + WALL_H + 3] = col[g + WALL_H + 4] = AIR;
            }
            return;
        }
        col[g] = t.pave();
        boolean ladder = ax == HALF && az == TOWER_IN + 2;
        if (ladder) {
            BlockState l = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, world(f, sx > 0 ? Direction.WEST : Direction.EAST));
            for (int y = 1; y <= TOWER_H; y++) col[g + y] = l;
            return;
        }
        col[g + WALL_H] = t.plank();
        col[g + TOWER_H] = t.pave();
        if (ax == TOWER_IN + 3 && az == TOWER_IN + 3) {
            col[g + WALL_H - 1] = HANGING;
            col[g + TOWER_H + 1] = LANTERN;
        }
    }

    // ---- 城門楼

    private static void gatehouseCol(Theme t, int x, int z, int lx, int lz, int g, BlockState[] col) {
        int ax = Math.abs(lx);
        boolean front = lz == -(HALF + 1), back = lz == -GATEHOUSE_IN, walk = lz == -(HALF - 1) || lz == -(HALF - 2);
        if (ax <= GATE_HALF) {
            int top = GATEHOUSE_H - 2;
            col[g] = ax == GATE_HALF ? t.main() : t.pave();
            for (int y = GATE_H + 1; y <= top; y++) col[g + y] = stone(t, x, y, z);
            if (front || back) {
                col[g + GATE_H + 1] = t.trim();
                col[g + top + 1] = stone(t, x, top + 1, z);
                if (Math.floorMod(lx, 2) == 0) col[g + top + 2] = stone(t, x, top + 2, z);
            }
            if (ax == 0 && lz == -(GATEHOUSE_IN + 2)) col[g + GATE_H] = HANGING;
        } else {
            boolean shell = ax == GATEHOUSE_HALF || ax == GATE_HALF + 1 || front || back;
            for (int y = 1; y <= GATEHOUSE_H; y++) col[g + y] = y <= 2 ? t.base() : stone(t, x, y, z);
            if (front) col[g + GATEHOUSE_H] = t.trim();
            if (shell) {
                col[g + GATEHOUSE_H + 1] = stone(t, x, GATEHOUSE_H + 1, z);
                if (Math.floorMod(lx + lz, 2) == 0) col[g + GATEHOUSE_H + 2] = stone(t, x, GATEHOUSE_H + 2, z);
            }
            if (front && (ax == 5 || ax == 6)) col[g + 9] = col[g + 10] = AIR;
        }
        // 城壁の上の道が門の上を抜ける
        if (walk) for (int y = WALL_H + 1; y <= WALL_H + 2; y++) col[g + y] = AIR;
    }

    // ---- 中庭

    private static void inner(WorldLayout.Fort f, Theme t, int x, int z, int lx, int lz, int g, BlockState[] col) {
        int ax = Math.abs(lx), az = Math.abs(lz), ring = Math.max(ax, az);
        if (keep(lx, lz)) {
            keepCol(t, x, z, lx, lz, g, col);
            return;
        }
        if (lx >= -28 && lx <= -19 && lz >= -22 && lz <= 2) {
            barracksCol(t, lx, lz, g, col);
            return;
        }
        if (lx >= 19 && lx <= 28 && lz >= -22 && lz <= -8) {
            stableCol(t, lx, lz, g, col);
            return;
        }
        if (lx >= 15 && lx <= 27 && lz >= -2 && lz <= 9) {
            trainingCol(t, lx, lz, g, col);
            return;
        }
        int wx = lx + 14, wz = lz - 7, wd = Math.max(Math.abs(wx), Math.abs(wz));
        if (wd <= 2) {
            wellCol(t, wx, wz, wd, g, col);
            return;
        }
        // 城壁へ上る段(東西の壁の内側と、門の両脇)
        int step = 0;
        if (ax >= HALF - WALL_T - 1 && lz >= 12 && lz <= 11 + WALL_H) step = lz - 11;
        if (az >= HALF - WALL_T - 1 && lz < 0 && ax >= 10 && ax <= 9 + WALL_H) step = 10 + WALL_H - ax;
        if (step > 0) {
            for (int y = 1; y <= step; y++) col[g + y] = y == step ? t.main() : stone(t, x, y, z);
            return;
        }
        // 地面: 門から本丸への石畳・真ん中の広場・横の道。ほかは地域の土
        boolean road = ax <= 2 && lz < KEEP_Z0, plaza = lz < KEEP_Z0 && lz >= KEEP_Z0 - 6 && ax <= 6, lane = az <= 1 && ax <= 18, toStable = lx >= 3 && lx <= 18 && (lz == -15 || lz == -14);
        if (road || plaza) col[g] = ax == 2 && !plaza ? t.main() : t.pave();
        else if (lane || toStable) col[g] = t.path();
        else {
            double r = Noise.rand01(x, z, WorldShape.SEED + 72);
            col[g] = r < 0.55 ? t.ground1() : r < 0.8 ? t.ground2() : t.ground3();
        }
        // 灯りの柱: 石畳の両脇・広場の四隅・本丸の戸口の両脇
        if ((ax == 4 && (lz == -24 || lz == -16)) || (ax == 6 && lz == KEEP_Z0 - 6) || (ax == 3 && lz == KEEP_Z0 - 1)) {
            col[g + 1] = col[g + 2] = t.post();
            col[g + 3] = LANTERN;
        }
    }

    /**
     * 本丸: 石の大広間(赤い敷物・柱・吊り灯り・奥の高座)と、屋上の狭間と塔。地下 1 階に旗の台の広間(石の床と壁、四隅の灯り、段から台への赤い敷物)。
     * rel = 戸口(KEEP_Z0)からの奥行き。大広間の東の段(STAIR_X0)で地下へ下りる(柵で囲う)。
     */
    private static void keepCol(Theme t, int x, int z, int lx, int lz, int g, BlockState[] col) {
        int ax = Math.abs(lx), rel = lz - KEEP_Z0, last = KEEP_Z1 - KEEP_Z0;
        boolean edge = ax == KEEP_HALF || lz == KEEP_Z0 || lz == KEEP_Z1, corner = ax == KEEP_HALF && (lz == KEEP_Z0 || lz == KEEP_Z1);
        int b = g - BASEMENT_DEPTH;   // 地下の床
        col[b - 1] = t.base();
        if (edge) {
            for (int y = b; y < g; y++) col[y] = t.base();
            col[g] = t.base();
            for (int y = 1; y <= KEEP_H; y++) col[g + y] = y <= 1 ? t.base() : corner ? t.trim() : stone(t, x, y, z);
            int along = lz == KEEP_Z0 || lz == KEEP_Z1 ? lx : lz;
            if (lz == KEEP_Z0 && ax <= 1) for (int y = 1; y <= 4; y++) col[g + y] = AIR;
            if (lz == KEEP_Z0 && ax <= 2) col[g + 5] = t.trim();
            if (!corner && Math.floorMod(along, 4) == 2 && !(lz == KEEP_Z0 && ax <= 3)) {
                col[g + 3] = col[g + 4] = AIR;
                col[g + 7] = col[g + 8] = AIR;
            }
            col[g + KEEP_H + 1] = stone(t, x, KEEP_H + 1, z);
            if (Math.floorMod(along, 2) == 0 || corner) col[g + KEEP_H + 2] = stone(t, x, KEEP_H + 2, z);
        } else {
            // 地下 1 階: 床・空き・天井(= 大広間の床)
            col[b] = t.pave();
            for (int y = b + 1; y < g; y++) col[y] = AIR;
            if (dais(lx, lz)) col[b] = ax == 2 || Math.abs(lz) == 2 ? t.main() : t.trim();   // 旗の台
            else if (ax <= 1 && lz < -2) col[b + 1] = CARPET;                               // 段から台への敷物
            if (ax == KEEP_HALF - 1 && (rel == 1 || rel == last - 1)) {                     // 四隅の灯り
                col[b + 1] = t.post();
                col[b + 2] = LANTERN;
            }
            if (ax == 5 && (rel == 4 || rel == 12)) for (int y = b + 1; y < g; y++) col[y] = t.log();   // 柱
            if (ax == 3 && (rel == 4 || rel == 8 || rel == 12)) col[g - 1] = HANGING;                     // 吊り灯り
            col[g] = t.plank();
            col[g + KEEP_H] = t.pave();
            if (ax <= 1 && rel <= 12) col[g + 1] = CARPET;
            if (ax == 6 && (rel == 4 || rel == 8 || rel == 12)) for (int y = 1; y < KEEP_H; y++) col[g + y] = t.log();
            if (ax == 3 && (rel == 4 || rel == 8 || rel == 12)) col[g + KEEP_H - 1] = HANGING;
            if (rel >= 13 && ax <= 3) col[g + 1] = t.trim();
            if (rel == last - 1 && ax == 0) col[g + 2] = col[g + 3] = t.trim();
            if (rel == last - 1 && ax == 2) {
                col[g + 2] = t.post();
                col[g + 3] = LANTERN;
            }
            // 地下へ下りる段(大広間の東。上から 1 段ずつ下がる)と、その周りの柵
            int step = rel - STAIR_R0;
            if ((lx == STAIR_X0 || lx == STAIR_X0 + 1) && step >= 0 && step < BASEMENT_DEPTH) {
                for (int y = g - step; y <= g + 2; y++) col[y] = AIR;
                col[g - step - 1] = t.main();
                for (int y = b + 1; y < g - step - 1; y++) col[y] = t.base();
            } else if ((lx == STAIR_X0 - 1 || lx == STAIR_X0 + 2) && step >= 0 && step < BASEMENT_DEPTH || (lx == STAIR_X0 || lx == STAIR_X0 + 1) && step == BASEMENT_DEPTH) {
                if (col[g + 1] == AIR || col[g + 1] == CARPET) col[g + 1] = t.fence();
            }
        }
        // 屋上の塔
        if (ax <= KEEP_TOWER_HALF && lz >= KEEP_TOWER_Z0 && lz <= KEEP_TOWER_Z1) {
            boolean te = ax == KEEP_TOWER_HALF || lz == KEEP_TOWER_Z0 || lz == KEEP_TOWER_Z1;
            for (int y = KEEP_H + 1; y <= KEEP_TOWER_H; y++) col[g + y] = stone(t, x, y, z);
            if (te) {
                col[g + KEEP_TOWER_H] = t.trim();
                col[g + KEEP_TOWER_H + 1] = stone(t, x, KEEP_TOWER_H + 1, z);
                if (Math.floorMod(lx + lz, 2) == 0) col[g + KEEP_TOWER_H + 2] = stone(t, x, KEEP_TOWER_H + 2, z);
                int along = lz == KEEP_TOWER_Z0 || lz == KEEP_TOWER_Z1 ? lx : lz;
                if (Math.floorMod(along, 3) == 1) col[g + KEEP_H + 4] = col[g + KEEP_H + 5] = AIR;
            } else if (ax == 0 && lz == (KEEP_TOWER_Z0 + KEEP_TOWER_Z1) / 2) {
                col[g + KEEP_TOWER_H + 1] = LANTERN;
            }
        }
    }

    /** 兵舎: 石の腰壁と板壁、切妻の屋根(段)、東の戸口、中に武具の柵と吊り灯り。 */
    private static void barracksCol(Theme t, int lx, int lz, int g, BlockState[] col) {
        boolean edgeX = lx == -28 || lx == -19, edgeZ = lz == -22 || lz == 2, edge = edgeX || edgeZ, corner = edgeX && edgeZ;
        int e = Math.min(lx + 28, -19 - lx), roofY = 6 + e;
        if (edge) {
            col[g] = t.base();
            for (int y = 1; y <= 5; y++) col[g + y] = corner ? t.log() : y <= 2 ? t.base() : t.plank();
            if (edgeZ) for (int y = 6; y < roofY; y++) col[g + y] = t.plank();
            if (edgeX && !corner && Math.floorMod(lz, 4) == 2) col[g + 3] = col[g + 4] = AIR;
            if (lx == -19 && (lz == 0 || lz == -1)) col[g + 1] = col[g + 2] = AIR;
        } else {
            col[g] = t.plank();
            if (lx == -27 && Math.floorMod(lz, 3) == 0) col[g + 1] = t.fence();
            if ((lx == -24 || lx == -23) && (lz == -16 || lz == -6)) col[g + roofY - 1] = HANGING;
        }
        col[g + roofY] = t.roof();
        if (e == 4) col[g + roofY + 1] = t.roofSlab();
    }

    /** 厩と武具置き場: 板の三方の壁、前は柱だけ、平らな屋根。干し草・仕切りの柵・金床。 */
    private static void stableCol(Theme t, int lx, int lz, int g, BlockState[] col) {
        boolean back = lx == 28, front = lx == 19, side = lz == -22 || lz == -8;
        col[g] = t.ground2();
        if ((back || front) && side) {
            for (int y = 1; y <= 4; y++) col[g + y] = t.log();
        } else if (back || side) {
            col[g] = t.base();
            for (int y = 1; y <= 4; y++) col[g + y] = y == 1 ? t.base() : t.plank();
        } else if (front) {
            if (Math.floorMod(lz, 4) == 0) for (int y = 1; y <= 4; y++) col[g + y] = t.log();
        } else {
            if (lx >= 24 && (lz == -18 || lz == -13)) col[g + 1] = t.fence();
            if (lx >= 26 && (lz == -21 || lz == -20 || lz == -16 || lz == -11 || lz == -10)) col[g + 1] = HAY;
            if (lx == 21 && lz == -9) col[g + 1] = ANVIL;
            if (lx == 23 && lz == -15) col[g + 4] = HANGING;
        }
        col[g + 5] = front || side ? t.roofSlab() : t.roof();
        if (lx >= 24 && !side) col[g + 6] = t.roofSlab();
    }

    /** 訓練場: 柵で囲んだ砂地(西の真ん中が入口)、干し草の上に的。 */
    private static void trainingCol(Theme t, int lx, int lz, int g, BlockState[] col) {
        boolean edge = lx == 15 || lx == 27 || lz == -2 || lz == 9, corner = (lx == 15 || lx == 27) && (lz == -2 || lz == 9);
        col[g] = t.path();
        if (corner) {
            col[g + 1] = t.post();
            col[g + 2] = LANTERN;
        } else if (edge) {
            if (!(lx == 15 && (lz == 0 || lz == 1))) col[g + 1] = t.fence();
        } else if ((lx == 21 && (lz == 1 || lz == 6)) || (lx == 25 && lz == 3)) {
            col[g + 1] = HAY;
            col[g + 2] = TARGET;
        } else if (lx == 25 && (lz == 7 || lz == 8)) {
            col[g + 1] = HAY;
        }
    }

    /** 井戸: 石の縁・四隅の柵の柱・板の屋根。 */
    private static void wellCol(Theme t, int wx, int wz, int wd, int g, BlockState[] col) {
        if (wd <= 1) {
            col[g] = col[g - 1] = WATER;
            col[g - 2] = t.base();
        } else {
            col[g] = t.base();
            col[g + 1] = t.main();
            if (Math.abs(wx) == 2 && Math.abs(wz) == 2) col[g + 2] = col[g + 3] = t.fence();
        }
        col[g + 4] = t.roofSlab();
    }
}
