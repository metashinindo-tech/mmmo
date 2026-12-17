package com.mmmo.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * 街の細部(依頼者の指示 2026-11-13: 街と町の密度と情報量)。純関数。拠点の Layout から呼ぶ。
 * <ul>
 *   <li>地面のばらつき: 草地・土の道・石畳に、所々別のブロックを混ぜる(単調にしない)。</li>
 *   <li>家の中の家具: 部屋の役目(家・宿・店・銀行・鍛冶場・ギルド)ごと。扉から真ん中までの通り道は空ける。</li>
 *   <li>通りと裏庭の物: 街灯・腰掛け・木箱・荷車・井戸・屋台・花壇・薪の山・干し物・物置・干し草・畑・掲示板・鍛冶の道具・外の卓。</li>
 * </ul>
 * 家具と飾りは Handcrafted(E12。必須: 依頼者の承認 2026-11-13)のブロック。ブロックエンティティを持つ物(箱・棚・寝台・看板・旗)は
 * 置かない(作り直し WorldMigration が触らない物を作らないため)。Handcrafted のブロックは使う時に初めて引く(登録の後)。
 * 向きの番号は 0 北・1 東・2 南・3 西(物の正面が向く側)。
 */
public final class TownDetail {

    private TownDetail() {}

    // ---- ブロック

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    /** Handcrafted のブロック(性質は名前で付ける)。無ければ空気。 */
    static BlockState hc(String id, String... kv) {
        Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("handcrafted", id));
        BlockState s = b.defaultBlockState();
        for (int i = 0; i + 1 < kv.length; i += 2) s = set(s, kv[i], kv[i + 1]);
        return s;
    }

    private static BlockState set(BlockState s, String name, String value) {
        Property<?> p = s.getBlock().getStateDefinition().getProperty(name);
        return p == null ? s : with(s, p, value);
    }

    private static <T extends Comparable<T>> BlockState with(BlockState s, Property<T> p, String value) {
        Optional<T> v = p.getValue(value);
        return v.isPresent() ? s.setValue(p, v.get()) : s;
    }

    /** 使う Handcrafted のブロックの名前(作り直しで置き換えてよい物の一覧にも使う)。 */
    private static final String[] HC_IDS = {"oak_table", "spruce_table", "dark_oak_table", "oak_chair", "spruce_chair", "dark_oak_chair", "oak_bench",
            "spruce_bench", "oak_couch", "spruce_couch", "oak_dining_bench", "stackable_book", "terracotta_thick_pot", "terracotta_wide_pot",
            "terracotta_medium_pot", "white_glazed_thick_pot", "blue_glazed_medium_pot", "white_cup", "wood_cup", "wood_plate", "white_plate",
            "berry_jam_jar", "red_cushion", "white_cushion", "kitchen_hood"};

    /** このファイルが使うブロック(WorldShape.PALETTE へ足す)。Handcrafted は登録の後に引く。 */
    public static List<Block> blocks() {
        List<Block> out = new ArrayList<>(List.of(Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT, Blocks.PODZOL, Blocks.MOSS_BLOCK, Blocks.GRAVEL, Blocks.PACKED_MUD,
                Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.ANDESITE, Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS,
                Blocks.CRACKED_STONE_BRICKS, Blocks.DIRT_PATH, Blocks.FARMLAND, Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS,
                Blocks.COMPOSTER, Blocks.HAY_BLOCK, Blocks.PUMPKIN, Blocks.MELON, Blocks.SPRUCE_SLAB, Blocks.OAK_SLAB, Blocks.SPRUCE_FENCE,
                Blocks.DARK_OAK_FENCE, Blocks.LANTERN, Blocks.WATER, Blocks.SPRUCE_LOG, Blocks.OAK_LOG, Blocks.BIRCH_PLANKS, Blocks.SPRUCE_PLANKS,
                Blocks.ANVIL, Blocks.GRINDSTONE, Blocks.SMITHING_TABLE, Blocks.LAVA_CAULDRON, Blocks.STONECUTTER, Blocks.BOOKSHELF, Blocks.IRON_BARS,
                Blocks.GOLD_BLOCK, Blocks.STRIPPED_SPRUCE_WOOD, Blocks.WHITE_WOOL, Blocks.RED_WOOL, Blocks.BLUE_WOOL, Blocks.YELLOW_WOOL,
                Blocks.GREEN_WOOL, Blocks.WHITE_STAINED_GLASS_PANE, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, Blocks.YELLOW_STAINED_GLASS_PANE,
                Blocks.PINK_STAINED_GLASS_PANE, Blocks.POPPY, Blocks.ALLIUM, Blocks.AZURE_BLUET, Blocks.BLUE_ORCHID, Blocks.PINK_TULIP,
                Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.SHORT_GRASS, Blocks.FERN, Blocks.COBBLESTONE_WALL, Blocks.CHAIN, Blocks.RED_CARPET,
                Blocks.GREEN_CARPET, Blocks.BROWN_CARPET, Blocks.CARVED_PUMPKIN, Blocks.COBWEB, Blocks.DRIED_KELP_BLOCK, Blocks.STONE_BRICK_WALL,
                Blocks.STONE_BRICK_SLAB, Blocks.STRIPPED_OAK_LOG, Blocks.RED_BED, Blocks.LADDER, Blocks.BARREL, Blocks.IRON_BLOCK, Blocks.CANDLE, Blocks.OCHRE_FROGLIGHT, Blocks.BLACK_WOOL, Blocks.GRAY_WOOL, Blocks.COAL_BLOCK, Blocks.TRIPWIRE_HOOK,
                Blocks.CAMPFIRE));
        for (String id : HC_IDS) {
            Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("handcrafted", id));
            if (b != Blocks.AIR) out.add(b);
        }
        return out;
    }

    // ---- 地面

    /** 草地: 大きなまだら(粗い土・根の張った土・苔・ポドゾル)と、ぽつぽつの砂利と粗い土。 */
    public static BlockState grass(int x, int z, int seed) {
        double n = Noise.fbm(x * 0.09, z * 0.09, 2, seed), m = Noise.fbm(x * 0.13 + 50, z * 0.13, 2, seed + 1), q = Noise.rand01(x, z, seed + 2);
        if (n > 0.70) return q < 0.5 ? S.COARSE : S.ROOTED;
        if (n < 0.28) return q < 0.7 ? S.MOSS : S.GRASS;
        if (m > 0.72) return q < 0.6 ? S.PODZOL : S.GRASS;
        if (q < 0.025) return S.COARSE;
        if (q < 0.035) return S.GRAVEL;
        return S.GRASS;
    }

    /** 土の道: 踏み固めた土に、粗い土・砂利・固めた泥が混ざる。 */
    public static BlockState path(int x, int z, int seed) {
        double n = Noise.fbm(x * 0.2, z * 0.2, 2, seed + 3), q = Noise.rand01(x, z, seed + 4);
        if (n > 0.68) return q < 0.6 ? S.COARSE : S.GRAVEL;
        if (q < 0.08) return S.COARSE;
        if (q < 0.12) return S.GRAVEL;
        if (q < 0.15) return S.PACKED_MUD;
        return S.PATH;
    }

    /** 石畳: 丸石を主に、苔むした丸石・安山岩・石レンガ・ひびの入った石レンガ・砂利を混ぜる。 */
    public static BlockState cobble(int x, int z, int seed) {
        double n = Noise.fbm(x * 0.15, z * 0.15, 2, seed + 5), q = Noise.rand01(x, z, seed + 6);
        if (n > 0.66) return q < 0.7 ? S.MOSSY_COBBLE : S.MOSS;
        if (q < 0.12) return S.MOSSY_COBBLE;
        if (q < 0.20) return S.ANDESITE;
        if (q < 0.26) return S.STONE_BRICKS;
        if (q < 0.30) return S.CRACKED_BRICKS;
        if (q < 0.32) return S.GRAVEL;
        return S.COBBLE;
    }

    /** 敷石の道(石レンガが主)。 */
    public static BlockState bricks(int x, int z, int seed) {
        double q = Noise.rand01(x, z, seed + 7);
        if (q < 0.18) return S.MOSSY_BRICKS;
        if (q < 0.30) return S.CRACKED_BRICKS;
        if (q < 0.36) return S.POLISHED_ANDESITE;
        if (q < 0.40) return S.MOSSY_COBBLE;
        return S.STONE_BRICKS;
    }

    // ---- 家の中

    /** 部屋の役目。 */
    public enum Role { HOUSE, INN, SHOP, BANK, SMITH, GUILD, BEDROOM }

    /**
     * 四角い部屋の家具(壁の範囲 u0〜u1・v0〜v1、扉の向き door)。中の列 (u, v) の床の上(g + 1 から)に置く。
     * 置くのは空気の所だけ。扉の真ん中の列(扉から奥まで)は空け、建物の真ん中の列も空ける。
     */
    public static void furnish(int u0, int v0, int u1, int v1, int door, Role role, int seed, int u, int v, BlockState[] col, int g) {
        if (u <= u0 || u >= u1 || v <= v0 || v >= v1) return;
        int width = door % 2 == 0 ? u1 - u0 - 1 : v1 - v0 - 1, depth = door % 2 == 0 ? v1 - v0 - 1 : u1 - u0 - 1;
        if (width < 3 || depth < 3) return;
        int a, b;
        switch (door) {
            case 0 -> { a = u1 - 1 - u; b = v - v0 - 1; }
            case 1 -> { a = v - v0 - 1; b = u1 - 1 - u; }
            case 2 -> { a = u - u0 - 1; b = v1 - 1 - v; }
            default -> { a = v1 - 1 - v; b = u - u0 - 1; }
        }
        int mid = door % 2 == 0 ? (door == 0 ? u1 - 1 - (u0 + u1) / 2 : (u0 + u1) / 2 - u0 - 1) : (door == 1 ? (v0 + v1) / 2 - v0 - 1 : v1 - 1 - (v0 + v1) / 2);
        if (a == mid) return;
        Direction front = dir(door), back = front.getOpposite(), left = door == 0 ? Direction.EAST : door == 1 ? Direction.NORTH : door == 2 ? Direction.WEST : Direction.SOUTH;
        // left = 正面から見て a が小さい側へ向く向き
        Direction toLow = left, toHigh = left.getOpposite();
        BlockState[] put = new BlockState[3];
        int salt = Noise.hash(u0 * 31 + v0, u1 * 17 + v1, seed);
        int last = width - 1, backRow = depth - 1;
        switch (role) {
            case HOUSE -> {
                if (a == 0 && b == backRow) { put[0] = S.BOOKSHELF; put[1] = S.BOOKSHELF; }
                else if (a == last && b == backRow) put[0] = couch(salt, front);
                else if (a == last - 1 && b == backRow && last - 1 != mid && last - 1 > 0) put[0] = couch(salt, front);
                else if (b == Math.max(1, backRow - 1) && a == pickSide(mid, width, salt)) { put[0] = table(salt); put[1] = Math.floorMod(salt, 3) == 0 ? S.BOOK : S.LANTERN; }
                else if (b == Math.max(0, backRow - 2) && a == pickSide(mid, width, salt)) put[0] = chair(salt, back);
                else if (a == 0 && b == 0) put[0] = Math.floorMod(salt >> 3, 2) == 0 ? S.POT_THICK : S.COMPOSTER;
                else if (a == last && b == 0 && width > 4) put[0] = S.POT_WIDE;
                else if (a == 0 && b == backRow / 2 && depth > 4) { put[0] = S.TABLE_SPRUCE; put[1] = S.JAM; }
            }
            case BEDROOM -> {
                // 寝室(作り直し 2026-11-19: 上の階の部屋): 手前の横の壁沿いに寝台(頭は奥。奥の角の梯子・煙突とぶつからない)、頭の脇に卓と灯り、
                // 奥の壁に卓と灯り・本棚、手前の隅に鉢。奥行き 3 の部屋は寝台なし
                int bed = mid > 0 ? 0 : last;
                boolean hasBed = backRow >= 3;
                if (hasBed && a == bed && b == 1) put[0] = Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, back)
                        .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD);
                else if (hasBed && a == bed && b == 0) put[0] = Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, back)
                        .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT);
                else if (hasBed && a == bed && b == 2) { put[0] = S.TABLE_SPRUCE; put[1] = S.LANTERN; }
                else if (b == backRow && a == (bed == 0 ? 1 : last - 1) && a != mid) { put[0] = S.TABLE_SPRUCE; put[1] = S.BOOK; }
                else if (b == backRow && a == (bed == 0 ? last : 0)) { put[0] = S.BOOKSHELF; put[1] = S.BOOKSHELF; }
                else if (b == 0 && a == (bed == 0 ? last : 0)) put[0] = S.POT_WIDE;
                else if (b == Math.max(1, backRow / 2) && a == (bed == 0 ? last : 0) && depth > 3) { put[0] = S.TABLE_SPRUCE; put[1] = S.BOOK; }
            }
            case INN -> {
                if (b == backRow && a != 0 && a != last) { put[0] = S.COUNTER; put[1] = Math.floorMod(a, 2) == 0 ? S.CUP : S.PLATE; }
                else if (b == backRow && (a == 0 || a == last)) { put[0] = S.BOOKSHELF; }
                else if (b >= 1 && b <= backRow - 2 && Math.floorMod(b - 1, 3) == 0 && Math.abs(a - mid) >= 3 && Math.floorMod(Math.abs(a - mid) - 3, 4) == 0) {
                    put[0] = table(salt + a);
                    put[1] = Math.floorMod(a + b, 2) == 0 ? S.CUP : S.LANTERN;
                } else if (b >= 1 && b <= backRow - 2 && Math.floorMod(b - 1, 3) == 0 && Math.abs(a - mid) >= 2 && Math.floorMod(Math.abs(a - mid) - 2, 4) == 0) {
                    put[0] = chair(salt, a < mid ? toLow : toHigh);
                } else if (b >= 1 && b <= backRow - 2 && Math.floorMod(b - 1, 3) == 0 && Math.abs(a - mid) >= 4 && Math.floorMod(Math.abs(a - mid) - 4, 4) == 0) {
                    put[0] = chair(salt, a < mid ? toHigh : toLow);
                } else if (b == 0 && (a == 0 || a == last)) put[0] = S.POT_THICK;
            }
            case SHOP -> {
                int counter = Math.max(1, backRow - 2);
                if (b == counter && a != 0 && a != last) { put[0] = S.COUNTER; put[1] = goods(salt + a * 7); }
                else if (b == backRow) { put[0] = S.BOOKSHELF; put[1] = a % 2 == 0 ? S.BOOKSHELF : S.POT_GLAZED; }
                else if (b < counter && (a == 0 || a == last)) put[0] = goodsFloor(salt + b * 5 + a);
            }
            case BANK -> {
                int counter = Math.max(1, backRow - 2);
                if (b == counter) { put[0] = S.COUNTER; put[1] = S.BARS; }
                else if (b == backRow && (a == 0 || a == last)) put[0] = S.GOLD;
                else if (b == backRow && a == 1) { put[0] = S.TABLE_DARK; put[1] = S.BOOK; }
                else if (b == 0 && (a == 0 || a == last)) put[0] = S.POT_GLAZED;
            }
            case SMITH -> {
                if (b == backRow && a == 0) put[0] = S.LAVA;
                else if (b == backRow && a == 1) put[0] = S.GRINDSTONE;
                else if (b == backRow && a == last) put[0] = S.SMITHING;
                else if (b == backRow && a == last - 1) put[0] = S.STONECUTTER;
                else if (b == backRow - 1 && a == 0) put[0] = S.ANVIL;
                else if (b == 0 && a == last) { put[0] = S.HAY; }
                else if (b == backRow - 1 && a == last) { put[0] = Blocks.COAL_BLOCK.defaultBlockState(); put[1] = Blocks.COAL_BLOCK.defaultBlockState(); }   // 燃料(2026-12-08)
                else if (b == backRow - 2 && a == last && backRow >= 3) put[0] = Blocks.RAW_IRON_BLOCK.defaultBlockState();   // 鉄の置き場
                else if (b == 0 && a == 0) put[0] = Blocks.CRAFTING_TABLE.defaultBlockState();   // 作業台
            }
            case GUILD -> {
                if (b == backRow) {   // 奥の壁にギルドの掲示板 2 段(依頼者の指示 2026-12-08「他の地域にも作ろう」。前は白樺の板。押すと依頼が開く)
                    BlockState board = com.mmmo.core.registry.ModBlocks.GUILD_BOARD.get().defaultBlockState()
                            .setValue(com.mmmo.guild.GuildBoardBlock.FACING, front).setValue(com.mmmo.guild.GuildBoardBlock.SHEET, Math.floorMod(a + salt, 4));
                    put[1] = board;
                    put[2] = board.setValue(com.mmmo.guild.GuildBoardBlock.SHEET, Math.floorMod(a + salt + 1, 4));
                    if (a == 0 || a == last) put[0] = S.BOOKSHELF;
                }
                else if ((a == 0 || a == last) && b >= 1 && b < backRow) { put[0] = S.BOOKSHELF; put[1] = b % 2 == 0 ? S.BOOKSHELF : null; }
                else if (b >= 1 && b <= backRow - 1 && Math.abs(a - mid) == 2) { put[0] = S.TABLE_DARK; put[1] = Math.floorMod(b, 3) == 0 ? S.BOOK : Math.floorMod(b, 3) == 1 ? S.LANTERN : null; }
                else if (b >= 1 && b <= backRow - 1 && Math.abs(a - mid) == 3) put[0] = chair(salt, a < mid ? toHigh : toLow);
            }
        }
        for (int i = 0; i < put.length; i++) {
            if (put[i] == null || g + 1 + i >= col.length) continue;
            if (!col[g + 1 + i].isAir()) continue;
            col[g + 1 + i] = put[i];
        }
    }

    /**
     * 上の階への梯子の列(作り直し 2026-11-19): 扉の反対の奥の角 2 つのうち、(avoidU, avoidV)(煙突など)でない方。両方使えるなら前の方。
     * 梯子の向きは {@link #ladderFacing}。
     */
    public static int[] backCorner(int u0, int v0, int u1, int v1, int door, int avoidU, int avoidV) {
        int[][] c = switch (door) {
            case 0 -> new int[][] {{u0 + 1, v1 - 1}, {u1 - 1, v1 - 1}};
            case 1 -> new int[][] {{u0 + 1, v0 + 1}, {u0 + 1, v1 - 1}};
            case 2 -> new int[][] {{u0 + 1, v0 + 1}, {u1 - 1, v0 + 1}};
            default -> new int[][] {{u1 - 1, v0 + 1}, {u1 - 1, v1 - 1}};
        };
        return c[0][0] == avoidU && c[0][1] == avoidV ? c[1] : c[0];
    }

    /** 四角い建物の扉の列(扉の向きの壁の真ん中)。 */
    public static int[] doorCell(int u0, int v0, int u1, int v1, int door) {
        int mu = (u0 + u1) / 2, mv = (v0 + v1) / 2;
        return switch (door) {
            case 0 -> new int[] {mu, v0};
            case 1 -> new int[] {u1, mv};
            case 2 -> new int[] {mu, v1};
            default -> new int[] {u0, mv};
        };
    }

    /** 施設の吊り看板(作り直し 2026-11-19): 扉の 1 外・横へ 2 の列に、4 段目の腕木・3 段目の鎖・2 段目の印。描いたら true。 */
    public static boolean sign(int[] doorCell, int door, int u, int v, BlockState symbol, BlockState[] col, int g) {
        Direction out = dir(door);
        int su = doorCell[0] + out.getStepX() + (door % 2 == 0 ? 2 : 0), sv = doorCell[1] + out.getStepZ() + (door % 2 == 1 ? 2 : 0);
        if (u != su || v != sv) return false;
        col[g + 4] = Blocks.SPRUCE_FENCE.defaultBlockState();
        col[g + 3] = Blocks.CHAIN.defaultBlockState();
        col[g + 2] = symbol;
        return true;
    }

    /**
     * 家具の少ない部屋(大広間でない部屋)の足し(作り直し 2026-11-19): {@link #furnish} の後に、空いた所へ奥の壁沿いの本棚と樽、
     * 横の壁の卓と蝋燭、手前の隅の樽。扉の真ん中の列・梯子とその脇は空ける。
     */
    public static void furnishSmall(int u0, int v0, int u1, int v1, int door, @javax.annotation.Nullable int[] ladder, int u, int v, BlockState[] col, int g) {
        if (u <= u0 || u >= u1 || v <= v0 || v >= v1) return;
        int width = door % 2 == 0 ? u1 - u0 - 1 : v1 - v0 - 1, depth = door % 2 == 0 ? v1 - v0 - 1 : u1 - u0 - 1;
        if (width < 2 || depth < 2 || width > 8 && depth > 8) return;
        if (ladder != null && Math.abs(u - ladder[0]) + Math.abs(v - ladder[1]) <= 1) return;
        int a = switch (door) {
            case 0 -> u1 - 1 - u;
            case 1 -> v - v0 - 1;
            case 2 -> u - u0 - 1;
            default -> v1 - 1 - v;
        };
        int b = switch (door) {
            case 0 -> v - v0 - 1;
            case 1 -> u1 - 1 - u;
            case 2 -> v1 - 1 - v;
            default -> u - u0 - 1;
        };
        int mid = (width - 1) / 2, last = width - 1, backRow = depth - 1;
        if (a == mid || !col[g + 1].isAir()) return;
        if (b == 0 && (a == 0 || a == last)) col[g + 1] = BARREL_UP;
        else if (b == backRow) col[g + 1] = a == 0 ? S.BOOKSHELF : BARREL_UP;
        else if (b == backRow - 1 && (a == 0 || a == last) && backRow >= 2) {
            col[g + 1] = S.TABLE_SPRUCE;
            if (col[g + 2].isAir()) col[g + 2] = Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true);
        }
    }

    private static final BlockState BARREL_UP = Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP);

    /** 奥の壁に付く梯子の向き(扉の向きと同じ)。 */
    public static Direction ladderFacing(int door) {
        return dir(door);
    }

    /** 梯子の列なら全部の階を通す梯子を描いて true。floors = 床の高さ(地面から、昇順)。 */
    public static boolean ladder(int[] floors, int[] cell, int door, int u, int v, BlockState[] col, int g) {
        if (floors.length < 2 || u != cell[0] || v != cell[1]) return false;
        for (int y = 1; y <= floors[floors.length - 1]; y++) col[g + y] = Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, dir(door));
        return true;
    }

    /** 梯子の脇(家具を置かない)か。 */
    public static boolean besideLadder(int[] floors, int[] cell, int u, int v) {
        return floors.length > 1 && Math.abs(u - cell[0]) + Math.abs(v - cell[1]) == 1;
    }

    /** 階ごとの吊るした灯り(部屋の広さに合わせて 5 マスおき。天井から鎖で下ろす)。skip = 梯子の列(無ければ null)。 */
    public static void hangLights(int u0, int v0, int u1, int v1, int[] floors, @javax.annotation.Nullable int[] skip, int u, int v, BlockState[] col, int g) {
        if (u <= u0 || u >= u1 || v <= v0 || v >= v1 || !lightAt(u0, u1, u) || !lightAt(v0, v1, v)) return;
        if (skip != null && u == skip[0] && v == skip[1]) return;
        for (int f : floors) {
            int y0 = g + f + 3;
            if (y0 + 1 >= col.length) continue;
            if (!col[y0].isAir()) {
                // 天井の低い部屋(床から 3 段目が天井): 天井に蛙の灯りを埋める
                if (col[g + f + 1].isAir() && col[g + f + 2].isAir() && !col[y0].is(Blocks.LADDER)) col[y0] = Blocks.OCHRE_FROGLIGHT.defaultBlockState();
                continue;
            }
            int ceil = -1;
            for (int y = y0 + 1; y <= Math.min(col.length - 1, g + f + 16); y++) if (!col[y].isAir()) { ceil = y; break; }
            if (ceil < 0) continue;
            int lamp = Math.min(ceil - 1, g + f + 4);
            if (lamp < y0) continue;
            for (int y = lamp + 1; y < ceil; y++) col[y] = Blocks.CHAIN.defaultBlockState();
            col[lamp] = S.HANGING;
        }
    }

    private static boolean lightAt(int a0, int a1, int a) {
        int in = a1 - a0 - 1, n = Math.max(1, (in + 4) / 5);
        for (int i = 0; i < n; i++) if (a == a0 + 1 + (int) (in / (double) n * (i + 0.5))) return true;
        return false;
    }

    /** 円い部屋(塔・切り株)の家具: 扉の向きと直角の側に机と椅子、奥に本棚。真ん中の列は空ける。 */
    public static void furnishRound(int cu, int cv, int radius, int door, int seed, int u, int v, BlockState[] col, int g) {
        if (radius < 3) return;
        int du = u - cu, dv = v - cv;
        Direction front = dir(door);
        int fu = front.getStepX(), fv = front.getStepZ();
        int along = -(du * fu + dv * fv); // 奥へ正
        int across = du * fv - dv * fu;
        if (across == 0) return;
        BlockState[] put = new BlockState[2];
        int salt = Noise.hash(cu, cv, seed);
        if (across == 2 && along == 0) { put[0] = table(salt); put[1] = S.LANTERN; }
        else if (across == 2 && along == -1) put[0] = chair(salt, front.getOpposite());
        else if (across == -(radius - 1) && along == 1) { put[0] = S.BOOKSHELF; put[1] = S.BOOKSHELF; }
        else if (across == -(radius - 1) && along == -1) put[0] = S.POT_THICK;
        for (int i = 0; i < put.length; i++) if (put[i] != null && col[g + 1 + i].isAir()) col[g + 1 + i] = put[i];
    }

    private static int pickSide(int mid, int width, int salt) {
        int s = Math.floorMod(salt >> 5, 2) == 0 ? mid - 2 : mid + 2;
        if (s < 0) s = mid + 2;
        if (s >= width) s = mid - 2;
        if (s < 0 || s >= width) s = mid > 0 ? mid - 1 : mid + 1;
        return s;
    }

    private static Direction dir(int door) {
        return switch (door) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    private static final String[] SHEETS = {"none", "red", "white", "green", "blue", "yellow", "brown", "light_gray"};
    private static final String[] WOODS = {"oak", "spruce", "dark_oak"};

    private static BlockState table(int salt) {
        return hc(WOODS[Math.floorMod(salt, 3)] + "_table", "shape", "single", "color", SHEETS[Math.floorMod(salt >> 4, SHEETS.length)]);
    }

    private static BlockState chair(int salt, Direction facing) {
        return hc(WOODS[Math.floorMod(salt, 3)] + "_chair", "facing", facing.getSerializedName(), "color", SHEETS[Math.floorMod(salt >> 7, SHEETS.length)]);
    }

    private static BlockState couch(int salt, Direction facing) {
        String[] colors = {"red", "green", "blue", "brown", "gray", "yellow"};
        return hc(Math.floorMod(salt, 2) == 0 ? "oak_couch" : "spruce_couch", "facing", facing.getSerializedName(), "shape", "single",
                "color", colors[Math.floorMod(salt >> 9, colors.length)]);
    }

    private static BlockState goods(int salt) {
        return switch (Math.floorMod(salt, 6)) {
            case 0 -> S.CUP;
            case 1 -> S.JAM;
            case 2 -> S.BOOK;
            case 3 -> S.PLATE;
            case 4 -> S.POT_MEDIUM;
            default -> null;
        };
    }

    private static BlockState goodsFloor(int salt) {
        return switch (Math.floorMod(salt, 4)) {
            case 0 -> S.PUMPKIN;
            case 1 -> S.MELON;
            case 2 -> S.HAY;
            default -> S.POT_WIDE;
        };
    }

    // ---- 通りと裏庭の物

    /** 物の種類。 */
    public enum Type { LAMP, POST_LAMP, BENCH, CRATES, CART, WELL, STALL, PLANTER, WOODPILE, LAUNDRY, SHED, HAYSTACK, GARDEN, NOTICE, SMITHY, TERRACE, FLOWERS,
        // 村の暮らしの物(P4 の村の作り込み): 案山子・網の干し場・魚の干し棚・石の灯籠・薪割り台・炭の袋・斧掛け・見張りの焚き火
        SCARECROW, NET_RACK, FISH_RACK, STONE_LANTERN, CHOP_BLOCK, CHARCOAL, AXE_RACK, WATCH_FIRE }

    /** 物: 種類・場所(拠点の中心からの u, v)・正面の向き(0 北〜3 西)・違いの乱数。 */
    public record Prop(Type type, int u, int v, int facing, int seed) {}

    /** 物の並びを、列ごとの置き方(高さ −1〜6)にまとめた物。 */
    public static final class Props {
        private final Map<Long, BlockState[]> cells = new HashMap<>();

        public Props(List<Prop> props) {
            for (Prop p : props) {
                for (Cell c : shape(p)) {
                    int[] r = rotate(c.du, c.dv, p.facing());
                    long key = key(p.u() + r[0], p.v() + r[1]);
                    BlockState[] arr = cells.computeIfAbsent(key, k -> new BlockState[8]);
                    arr[c.dy + 1] = turn(c.state, p.facing());
                }
            }
        }

        public boolean has(int u, int v) {
            return cells.containsKey(key(u, v));
        }

        /** 列 (u, v) に物を描く。地面の上が空いている列だけ(建物の中には置かない)。 */
        public void draw(int u, int v, BlockState[] col, int g) {
            BlockState[] arr = cells.get(key(u, v));
            if (arr == null || g + 1 >= col.length || !(col[g + 1].isAir() || col[g + 1].canBeReplaced())) return;
            for (int dy = -1; dy <= 6; dy++) {
                BlockState s = arr[dy + 1];
                if (s == null || g + dy < 0 || g + dy >= col.length) continue;
                col[g + dy] = s;
            }
        }

        private static long key(int u, int v) {
            return ((long) u << 32) ^ (v & 0xFFFFFFFFL);
        }
    }

    private record Cell(int du, int dv, int dy, BlockState state) {}

    /** 北向き(正面 = −v)の形を、向き f へ回した位置。 */
    private static int[] rotate(int du, int dv, int f) {
        int a = du, b = dv;
        for (int i = 0; i < Math.floorMod(f, 4); i++) {
            int t = a;
            a = -b;
            b = t;
        }
        return new int[] {a, b};
    }

    private static BlockState turn(BlockState s, int f) {
        return switch (Math.floorMod(f, 4)) {
            case 1 -> s.rotate(Rotation.CLOCKWISE_90);
            case 2 -> s.rotate(Rotation.CLOCKWISE_180);
            case 3 -> s.rotate(Rotation.COUNTERCLOCKWISE_90);
            default -> s;
        };
    }

    private static BlockState fence(Block f, boolean n, boolean e, boolean s, boolean w) {
        return f.defaultBlockState().setValue(BlockStateProperties.NORTH, n).setValue(BlockStateProperties.EAST, e).setValue(BlockStateProperties.SOUTH, s)
                .setValue(BlockStateProperties.WEST, w);
    }

    private static BlockState pane(Block p) {
        return p.defaultBlockState().setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true);
    }

    private static BlockState logX(Block b) {
        return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
    }

    private static BlockState crop(Block b) {
        return b instanceof CropBlock c ? c.getStateForAge(c.getMaxAge()) : b.defaultBlockState();
    }

    private static List<Cell> shape(Prop p) {
        List<Cell> c = new ArrayList<>();
        int s = p.seed();
        switch (p.type()) {
            case LAMP -> {
                c.add(new Cell(0, 0, 1, S.FENCE));
                c.add(new Cell(0, 0, 2, S.FENCE));
                c.add(new Cell(0, 0, 3, S.LANTERN));
            }
            case POST_LAMP -> {
                c.add(new Cell(0, 0, 1, S.FENCE));
                c.add(new Cell(0, 0, 2, S.FENCE));
                c.add(new Cell(0, 0, 3, fence(Blocks.DARK_OAK_FENCE, true, false, false, false)));
                c.add(new Cell(0, -1, 3, fence(Blocks.DARK_OAK_FENCE, false, false, true, false)));
                c.add(new Cell(0, -1, 2, S.HANGING));
            }
            case BENCH -> {
                BlockState bench = hc(Math.floorMod(s, 2) == 0 ? "oak_bench" : "spruce_bench", "facing", "north", "shape", "single");
                c.add(new Cell(0, 0, 1, bench));
                c.add(new Cell(1, 0, 1, bench));
            }
            case CRATES -> {
                c.add(new Cell(0, 0, 1, S.COMPOSTER));
                c.add(new Cell(0, 0, 2, S.COMPOSTER));
                c.add(new Cell(1, 0, 1, Math.floorMod(s, 2) == 0 ? S.COMPOSTER : S.HAY));
                c.add(new Cell(0, 1, 1, Math.floorMod(s, 3) == 0 ? S.PUMPKIN : S.COMPOSTER));
            }
            case CART -> {
                c.add(new Cell(0, 0, 1, S.SLAB_TOP));
                c.add(new Cell(1, 0, 1, S.SLAB_TOP));
                c.add(new Cell(0, 0, 2, Math.floorMod(s, 2) == 0 ? S.HAY : S.PUMPKIN));
                c.add(new Cell(1, 0, 2, Math.floorMod(s, 3) == 0 ? S.MELON : S.COMPOSTER));
                c.add(new Cell(-1, 0, 1, S.SPRUCE_FENCE));
            }
            case WELL -> {
                for (int du = -1; du <= 1; du++) for (int dv = -1; dv <= 1; dv++) {
                    if (du == 0 && dv == 0) {
                        c.add(new Cell(0, 0, -1, S.WATER));
                        c.add(new Cell(0, 0, 0, S.WATER));
                        c.add(new Cell(0, 0, 3, S.HANGING));
                    } else c.add(new Cell(du, dv, 1, Noise.rand01(du, dv, s) < 0.35 ? S.MOSSY_COBBLE : S.STONE_BRICKS));
                    c.add(new Cell(du, dv, 4, S.SLAB));
                }
                for (int du : new int[] {-1, 1}) {
                    c.add(new Cell(du, 0, 2, S.FENCE));
                    c.add(new Cell(du, 0, 3, S.FENCE));
                }
            }
            case STALL -> {
                BlockState[] stripe = {S.RED_WOOL, S.WHITE_WOOL, S.BLUE_WOOL, S.YELLOW_WOOL, S.GREEN_WOOL};
                BlockState cloth = stripe[Math.floorMod(s, stripe.length)];
                for (int du = -1; du <= 1; du++) {
                    c.add(new Cell(du, 0, 1, S.SLAB_TOP));
                    BlockState g = goods(s + du * 13);
                    if (g != null) c.add(new Cell(du, 0, 2, g));
                    for (int dv = -1; dv <= 1; dv++) c.add(new Cell(du, dv, 3, du == 0 ? S.WHITE_WOOL : cloth));
                }
                for (int du : new int[] {-1, 1}) {
                    c.add(new Cell(du, 1, 1, S.FENCE));
                    c.add(new Cell(du, 1, 2, S.FENCE));
                }
            }
            case PLANTER -> {
                BlockState[] flowers = {S.POPPY, S.ALLIUM, S.AZURE, S.ORCHID, S.TULIP, S.OXEYE};
                for (int du = 0; du <= 1; du++) {
                    c.add(new Cell(du, 0, 1, S.MOSS));
                    c.add(new Cell(du, 0, 2, flowers[Math.floorMod(s + du, flowers.length)]));
                }
            }
            case WOODPILE -> {
                Block log = Math.floorMod(s, 2) == 0 ? Blocks.SPRUCE_LOG : Blocks.OAK_LOG;
                for (int du = -1; du <= 1; du++) {
                    c.add(new Cell(du, 0, 1, logX(log)));
                    c.add(new Cell(du, 0, 2, logX(log)));
                }
                c.add(new Cell(0, 0, 3, logX(log)));
            }
            case LAUNDRY -> {
                BlockState[] cloth = {pane(Blocks.WHITE_STAINED_GLASS_PANE), pane(Blocks.LIGHT_BLUE_STAINED_GLASS_PANE), pane(Blocks.YELLOW_STAINED_GLASS_PANE),
                        pane(Blocks.PINK_STAINED_GLASS_PANE)};
                for (int du = -2; du <= 2; du += 4) {
                    c.add(new Cell(du, 0, 1, S.SPRUCE_FENCE));
                    c.add(new Cell(du, 0, 2, S.SPRUCE_FENCE));
                    c.add(new Cell(du, 0, 3, fence(Blocks.SPRUCE_FENCE, false, du < 0, false, du > 0)));
                }
                for (int du = -1; du <= 1; du++) {
                    c.add(new Cell(du, 0, 3, fence(Blocks.SPRUCE_FENCE, false, true, false, true)));
                    if (Noise.rand01(du, 3, s) < 0.8) c.add(new Cell(du, 0, 2, cloth[Math.floorMod(s + du, cloth.length)]));
                }
            }
            case SHED -> {
                for (int du = -1; du <= 1; du++) {
                    c.add(new Cell(du, 1, 1, S.SPRUCE_PLANKS));
                    c.add(new Cell(du, 1, 2, S.SPRUCE_PLANKS));
                    for (int dv = -1; dv <= 1; dv++) c.add(new Cell(du, dv, 3, S.SLAB));
                }
                for (int du : new int[] {-1, 1}) {
                    c.add(new Cell(du, 0, 1, S.SPRUCE_FENCE));
                    c.add(new Cell(du, 0, 2, S.SPRUCE_FENCE));
                }
                c.add(new Cell(0, 0, 1, Math.floorMod(s, 2) == 0 ? S.HAY : S.COMPOSTER));
            }
            case HAYSTACK -> {
                c.add(new Cell(0, 0, 1, S.HAY));
                c.add(new Cell(1, 0, 1, S.HAY));
                c.add(new Cell(0, 1, 1, S.HAY));
                c.add(new Cell(0, 0, 2, S.HAY));
            }
            case GARDEN -> {
                Block[] crops = {Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS};
                for (int du = -2; du <= 2; du++) for (int dv = -1; dv <= 1; dv++) {
                    c.add(new Cell(du, dv, 0, S.FARMLAND));
                    c.add(new Cell(du, dv, 1, crop(crops[Math.floorMod(s + dv, crops.length)])));
                }
                c.add(new Cell(3, 0, 1, S.COMPOSTER));
            }
            case NOTICE -> {
                for (int du = -2; du <= 2; du++) {
                    c.add(new Cell(du, 0, 4, S.SLAB));
                    if (Math.abs(du) == 2) for (int dy = 1; dy <= 3; dy++) c.add(new Cell(du, 0, dy, S.SPRUCE_LOG));
                    else {
                        c.add(new Cell(du, 0, 2, S.BIRCH));
                        c.add(new Cell(du, 0, 3, S.BIRCH));
                    }
                }
                c.add(new Cell(-1, -1, 1, S.LANTERN));
            }
            case SMITHY -> {
                c.add(new Cell(0, 0, 1, S.ANVIL));
                c.add(new Cell(1, 0, 1, S.GRINDSTONE));
                c.add(new Cell(-1, 0, 1, S.SMITHING));
                c.add(new Cell(0, 1, 1, S.LAVA));
                c.add(new Cell(1, 1, 1, S.STONECUTTER));
            }
            case TERRACE -> {
                c.add(new Cell(0, 0, 1, table(s)));
                c.add(new Cell(0, 0, 2, Math.floorMod(s, 2) == 0 ? S.CUP : S.LANTERN));
                c.add(new Cell(-1, 0, 1, chair(s, Direction.EAST)));
                c.add(new Cell(1, 0, 1, chair(s, Direction.WEST)));
            }
            case FLOWERS -> {
                BlockState[] f = {S.POPPY, S.ALLIUM, S.AZURE, S.OXEYE, S.CORNFLOWER, S.TULIP};
                for (int du = -1; du <= 1; du++) for (int dv = 0; dv <= 1; dv++) {
                    if (Noise.rand01(du, dv, s) < 0.75) c.add(new Cell(du, dv, 1, f[Math.floorMod(s + du * 3 + dv, f.length)]));
                }
            }
            case SCARECROW -> {
                c.add(new Cell(0, 0, 1, S.FENCE));
                c.add(new Cell(0, 0, 2, S.FENCE));
                c.add(new Cell(0, 0, 3, S.HAY));
                c.add(new Cell(-1, 0, 3, fence(Blocks.DARK_OAK_FENCE, false, true, false, false)));
                c.add(new Cell(1, 0, 3, fence(Blocks.DARK_OAK_FENCE, false, false, false, true)));
                c.add(new Cell(0, 0, 4, S.SCARE_HEAD));
            }
            case NET_RACK -> {
                for (int du = -2; du <= 2; du += 4) {
                    c.add(new Cell(du, 0, 1, S.SPRUCE_FENCE));
                    c.add(new Cell(du, 0, 2, S.SPRUCE_FENCE));
                    c.add(new Cell(du, 0, 3, fence(Blocks.SPRUCE_FENCE, false, du < 0, false, du > 0)));
                }
                for (int du = -1; du <= 1; du++) {
                    c.add(new Cell(du, 0, 3, fence(Blocks.SPRUCE_FENCE, false, true, false, true)));
                    if (Noise.rand01(du, 5, s) < 0.85) c.add(new Cell(du, 0, 2, S.NET));
                }
            }
            case FISH_RACK -> {
                for (int du = -1; du <= 1; du += 2) {
                    c.add(new Cell(du, 0, 1, S.SPRUCE_FENCE));
                    c.add(new Cell(du, 0, 2, S.SPRUCE_FENCE));
                }
                for (int du = -1; du <= 1; du++) c.add(new Cell(du, 0, 3, S.SLAB));
                c.add(new Cell(0, 0, 2, S.KELP));
                c.add(new Cell(0, 0, 1, Math.floorMod(s, 2) == 0 ? S.COMPOSTER : S.KELP));
            }
            case STONE_LANTERN -> {
                c.add(new Cell(0, 0, 1, S.STONE_WALL));
                c.add(new Cell(0, 0, 2, S.STONE_WALL));
                c.add(new Cell(0, 0, 3, S.LANTERN));
                c.add(new Cell(0, 0, 4, S.STONE_SLAB));
            }
            case CHOP_BLOCK -> {
                c.add(new Cell(0, 0, 1, S.OAK_STUMP));
                c.add(new Cell(1, 0, 1, logX(Blocks.OAK_LOG)));
                c.add(new Cell(1, 1, 1, logX(Blocks.SPRUCE_LOG)));
                c.add(new Cell(-1, 0, 1, S.STRIPPED_OAK));
            }
            case CHARCOAL -> {
                c.add(new Cell(0, 0, 1, S.BLACK_WOOL));
                c.add(new Cell(1, 0, 1, Math.floorMod(s, 2) == 0 ? S.GRAY_WOOL : S.BLACK_WOOL));
                c.add(new Cell(0, 1, 1, S.COAL));
                c.add(new Cell(0, 0, 2, S.BLACK_WOOL));
            }
            case AXE_RACK -> {
                for (int du = -1; du <= 1; du++) {
                    c.add(new Cell(du, 0, 1, S.SPRUCE_PLANKS));
                    c.add(new Cell(du, 0, 2, S.SPRUCE_PLANKS));
                    c.add(new Cell(du, -1, 2, S.HOOK));
                    c.add(new Cell(du, 0, 3, S.SLAB));
                }
                c.add(new Cell(2, 0, 1, S.GRINDSTONE));
            }
            case WATCH_FIRE -> {
                for (int du = -1; du <= 1; du++) for (int dv = -1; dv <= 1; dv++) {
                    if (du == 0 && dv == 0) c.add(new Cell(0, 0, 1, S.FIRE));
                    else c.add(new Cell(du, dv, 0, Noise.rand01(du, dv, s) < 0.5 ? S.COBBLE : S.MOSSY_COBBLE));
                }
                c.add(new Cell(-2, 0, 1, S.SPRUCE_LOG_Z));
                c.add(new Cell(2, 0, 1, S.SPRUCE_LOG_Z));
            }
        }
        return c;
    }

    /** 物の並びの手伝い: 裏庭の範囲 (u0, v0)〜(u1, v1) に、step ごとに裏庭の物を置く(正面の向き facing)。 */
    public static void yard(List<Prop> out, int u0, int v0, int u1, int v1, int step, int facing, int seed) {
        Type[] kinds = {Type.GARDEN, Type.WOODPILE, Type.LAUNDRY, Type.SHED, Type.HAYSTACK, Type.FLOWERS, Type.CRATES};
        boolean alongU = Math.abs(u1 - u0) >= Math.abs(v1 - v0);
        int from = alongU ? Math.min(u0, u1) : Math.min(v0, v1), to = alongU ? Math.max(u0, u1) : Math.max(v0, v1);
        int mu = (u0 + u1) / 2, mv = (v0 + v1) / 2;
        for (int p = from; p <= to; p += step) {
            int h = Noise.hash(p, mu * 7 + mv, seed);
            Type t = kinds[Math.floorMod(h, kinds.length)];
            out.add(new Prop(t, alongU ? p : mu, alongU ? mv : p, facing, h >> 4));
        }
    }

    /**
     * 空き地を埋める: 半径 r の中を step ごとの格子(少しずらす)で見て、物の形と周り 1 マスが全部 free の所に kinds の物を置く。
     * 物どうしは重ねない。向きは乱数(spin が false なら facing の向き)。
     */
    public static void fill(List<Prop> out, int r, int step, int seed, java.util.function.BiPredicate<Integer, Integer> free, Type[] kinds) {
        fill(out, r, step, seed, free, kinds, 1);
    }

    /** margin = 物の周りに空ける幅(0 なら物の列だけを見る。狭い脇道用)。 */
    public static void fill(List<Prop> out, int r, int step, int seed, java.util.function.BiPredicate<Integer, Integer> free, Type[] kinds, int margin) {
        java.util.Set<Long> used = new java.util.HashSet<>();
        for (Prop p : out) for (Cell c : shapeCells(p)) used.add(cellKey(c.du, c.dv));
        for (int gu = -r; gu <= r; gu += step) for (int gv = -r; gv <= r; gv += step) {
            int h = Noise.hash(gu, gv, seed);
            int u = gu + Math.floorMod(h, 3) - 1, v = gv + Math.floorMod(h >> 2, 3) - 1;
            if (u * u + v * v > r * r) continue;
            Prop p = new Prop(kinds[Math.floorMod(h >> 4, kinds.length)], u, v, Math.floorMod(h >> 8, 4), h >> 10);
            List<Cell> cells = shapeCells(p);
            boolean ok = true;
            for (Cell c : cells) {
                for (int du = -margin; du <= margin && ok; du++) for (int dv = -margin; dv <= margin && ok; dv++) {
                    if (!free.test(c.du + du, c.dv + dv) || used.contains(cellKey(c.du + du, c.dv + dv))) ok = false;
                }
                if (!ok) break;
            }
            if (!ok) continue;
            for (Cell c : cells) used.add(cellKey(c.du, c.dv));
            out.add(p);
        }
    }

    /** 物の形の、拠点の座標での列(du, dv に u, v を入れて返す)。 */
    private static List<Cell> shapeCells(Prop p) {
        List<Cell> out = new ArrayList<>();
        for (Cell c : shape(p)) {
            int[] rr = rotate(c.du, c.dv, p.facing());
            out.add(new Cell(p.u() + rr[0], p.v() + rr[1], c.dy, c.state));
        }
        return out;
    }

    private static long cellKey(int u, int v) {
        return ((long) u << 32) ^ (v & 0xFFFFFFFFL);
    }

    /** ブロックの置き場(登録の後に初めて作る)。 */
    private static final class S {
        static final BlockState GRASS = of(Blocks.GRASS_BLOCK), COARSE = of(Blocks.COARSE_DIRT), ROOTED = of(Blocks.ROOTED_DIRT), PODZOL = of(Blocks.PODZOL),
                MOSS = of(Blocks.MOSS_BLOCK), GRAVEL = of(Blocks.GRAVEL), PACKED_MUD = of(Blocks.PACKED_MUD), PATH = of(Blocks.DIRT_PATH),
                COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), ANDESITE = of(Blocks.ANDESITE),
                POLISHED_ANDESITE = of(Blocks.POLISHED_ANDESITE), STONE_BRICKS = of(Blocks.STONE_BRICKS), MOSSY_BRICKS = of(Blocks.MOSSY_STONE_BRICKS),
                CRACKED_BRICKS = of(Blocks.CRACKED_STONE_BRICKS), FARMLAND = of(Blocks.FARMLAND), COMPOSTER = of(Blocks.COMPOSTER),
                HAY = of(Blocks.HAY_BLOCK), PUMPKIN = of(Blocks.PUMPKIN), MELON = of(Blocks.MELON),
                SLAB = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
                SLAB_TOP = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
                COUNTER = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
                FENCE = of(Blocks.DARK_OAK_FENCE), SPRUCE_FENCE = of(Blocks.SPRUCE_FENCE), LANTERN = of(Blocks.LANTERN),
                HANGING = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), WATER = of(Blocks.WATER),
                SPRUCE_LOG = of(Blocks.SPRUCE_LOG), BIRCH = of(Blocks.BIRCH_PLANKS), SPRUCE_PLANKS = of(Blocks.SPRUCE_PLANKS),
                ANVIL = of(Blocks.ANVIL), GRINDSTONE = Blocks.GRINDSTONE.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR),
                SMITHING = of(Blocks.SMITHING_TABLE), LAVA = of(Blocks.LAVA_CAULDRON), STONECUTTER = of(Blocks.STONECUTTER),
                BOOKSHELF = of(Blocks.BOOKSHELF), BARS = Blocks.IRON_BARS.defaultBlockState().setValue(BlockStateProperties.EAST, true)
                        .setValue(BlockStateProperties.WEST, true),
                GOLD = of(Blocks.GOLD_BLOCK), BOARD = of(Blocks.BIRCH_PLANKS), WHITE_WOOL = of(Blocks.WHITE_WOOL), RED_WOOL = of(Blocks.RED_WOOL),
                BLUE_WOOL = of(Blocks.BLUE_WOOL), YELLOW_WOOL = of(Blocks.YELLOW_WOOL), GREEN_WOOL = of(Blocks.GREEN_WOOL),
                POPPY = of(Blocks.POPPY), ALLIUM = of(Blocks.ALLIUM), AZURE = of(Blocks.AZURE_BLUET), ORCHID = of(Blocks.BLUE_ORCHID),
                TULIP = of(Blocks.PINK_TULIP), OXEYE = of(Blocks.OXEYE_DAISY), CORNFLOWER = of(Blocks.CORNFLOWER),
                // Handcrafted
                TABLE_SPRUCE = hc("spruce_table", "shape", "single"), TABLE_DARK = hc("dark_oak_table", "shape", "single", "color", "green"),
                BOOK = hc("stackable_book", "books", "3"), POT_THICK = hc("terracotta_thick_pot"), POT_WIDE = hc("terracotta_wide_pot"),
                POT_MEDIUM = hc("terracotta_medium_pot"), POT_GLAZED = hc("blue_glazed_medium_pot"), CUP = hc("white_cup", "pieces", "2"),
                PLATE = hc("wood_plate", "pieces", "2"), JAM = hc("berry_jam_jar", "jars", "2"),
                // 村の暮らしの物
                SCARE_HEAD = Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH),
                NET = of(Blocks.COBWEB), KELP = of(Blocks.DRIED_KELP_BLOCK), STONE_WALL = of(Blocks.STONE_BRICK_WALL),
                STONE_SLAB = Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
                OAK_STUMP = of(Blocks.OAK_LOG), STRIPPED_OAK = logX(Blocks.STRIPPED_OAK_LOG), BLACK_WOOL = of(Blocks.BLACK_WOOL),
                GRAY_WOOL = of(Blocks.GRAY_WOOL), COAL = of(Blocks.COAL_BLOCK),
                HOOK = Blocks.TRIPWIRE_HOOK.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH),
                FIRE = of(Blocks.CAMPFIRE), SPRUCE_LOG_Z = Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
    }
}
