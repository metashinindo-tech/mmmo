package com.mmmo.world.ruins;

import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 変遷する遺跡の部屋(依頼者の決定 2026-12-24「1234」の 2)。何も無い空に浮かぶ、崩れた部屋。主題(地域)と形と乱数の種から決まる純データで、
 * 部屋を移るたびに、もう片方の場所(SIDE_GAP 離れた 2 か所を交互に使う)へ建て直す。
 */
public final class RuinRooms {

    /** 床の上の高さ・組の間・組の置き場所(z。世界の落とし物の表や洞窟の座標と重ならない遠く)・2 つの部屋の間・まわりの景色まで・壁の高さ・見えない壁の上。 */
    public static final int FEET = 96, SPACING = 512, Z0 = 12000, SIDE_GAP = 112, REACH = 33, WALL = 7, LID = 15, DEEP = 13;

    /** 主題: 床 2・壁 2・縁・灯り・飾り 2・色・敵・精鋭・主。 */
    public enum Theme {
        FOREST(Blocks.MOSSY_STONE_BRICKS, Blocks.MOSS_BLOCK, Blocks.STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.CHISELED_STONE_BRICKS, Blocks.SHROOMLIGHT, Blocks.OAK_LOG, Blocks.FLOWERING_AZALEA_LEAVES, 0x9BE07A, "spores", "",
                List.of(ModEntityTypes.MOSS_WOLF, ModEntityTypes.THORN_SPIDER, ModEntityTypes.HORNED_DEER, ModEntityTypes.SPORE_FUNGUS, ModEntityTypes.HOLLOW_MAN),
                List.of(ModEntityTypes.SAPLING_SENTINEL, ModEntityTypes.QUEEN_SPIDER), List.of(ModEntityTypes.MOSS_WOLF_KING, ModEntityTypes.HOLLOW_KNIGHT)),
        SAND(Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SANDSTONE, Blocks.CUT_RED_SANDSTONE, Blocks.CHISELED_SANDSTONE, Blocks.OCHRE_FROGLIGHT, Blocks.CHISELED_RED_SANDSTONE, Blocks.GOLD_BLOCK, 0xFF9A3A, "flame", "",
                List.of(ModEntityTypes.BANDIT, ModEntityTypes.COIN_JACKAL, ModEntityTypes.SALT_SCORPION, ModEntityTypes.URN_GUARD, ModEntityTypes.DUST_WRAITH),
                List.of(ModEntityTypes.BANDIT_CHIEF, ModEntityTypes.GREAT_SALT_SCORPION), List.of(ModEntityTypes.GOLD_LION, ModEntityTypes.MIRAGE_QUEEN, ModEntityTypes.TAX_COLLECTOR)),
        ICE(Blocks.POLISHED_DIORITE, Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.STONE_BRICKS, Blocks.BLUE_ICE, Blocks.SEA_LANTERN, Blocks.BLUE_ICE, Blocks.PACKED_ICE, 0x9FE0FF, "gust", "soul",
                List.of(ModEntityTypes.FROST_WOLF, ModEntityTypes.ICE_IBEX, ModEntityTypes.SNOW_LEOPARD, ModEntityTypes.KEY_HUNTER, ModEntityTypes.FROST_SPRITE),
                List.of(ModEntityTypes.ICE_APE, ModEntityTypes.FROZEN_KEEPER, ModEntityTypes.HUNTER_CAPTAIN), List.of(ModEntityTypes.SNOW_LEOPARD_QUEEN, ModEntityTypes.ICE_APE_KING, ModEntityTypes.COIN_AGENT)),
        MARSH(Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.DEEPSLATE_BRICKS, Blocks.MUD_BRICKS, Blocks.CHISELED_DEEPSLATE, Blocks.VERDANT_FROGLIGHT, Blocks.MANGROVE_ROOTS, Blocks.MUDDY_MANGROVE_ROOTS, 0xA68AD8, "spores", "soul",
                List.of(ModEntityTypes.PEAT_WALKER, ModEntityTypes.COIN_LOACH, ModEntityTypes.EYE_TOAD, ModEntityTypes.COFFIN_TURTLE, ModEntityTypes.LANTERN_HERON),
                List.of(ModEntityTypes.PUPPET_SPIDER), List.of(ModEntityTypes.ENDLESS_PROCESSION, ModEntityTypes.BELL_HERMIT)),
        ASH(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.GILDED_BLACKSTONE, Blocks.PEARLESCENT_FROGLIGHT, Blocks.POLISHED_BASALT, Blocks.GILDED_BLACKSTONE, 0xF6CB57, "flame", "soul",
                List.of(ModEntityTypes.ASH_BONE_GUARD, ModEntityTypes.COIN_BONE_HOUND, ModEntityTypes.PAGE_SCRIBE),
                List.of(ModEntityTypes.WANDER_KNIGHT), List.of(ModEntityTypes.ASH_LANCER));

        public final Block floor, floor2, wall, wall2, trim, light, deco, deco2;
        public final int color;
        public final String vent, flame;
        public final List<Supplier<? extends EntityType<? extends MmmoMob>>> mobs, elites, bosses;

        Theme(Block floor, Block floor2, Block wall, Block wall2, Block trim, Block light, Block deco, Block deco2, int color, String vent, String flame,
              List<Supplier<? extends EntityType<? extends MmmoMob>>> mobs, List<Supplier<? extends EntityType<? extends MmmoMob>>> elites, List<Supplier<? extends EntityType<? extends MmmoMob>>> bosses) {
            this.floor = floor;
            this.floor2 = floor2;
            this.wall = wall;
            this.wall2 = wall2;
            this.trim = trim;
            this.light = light;
            this.deco = deco;
            this.deco2 = deco2;
            this.color = color;
            this.vent = vent;
            this.flame = flame;
            this.mobs = mobs;
            this.elites = elites;
            this.bosses = bosses;
        }

        public String key() {
            return "mmmo.ruins.theme." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 形: 半分の幅(x)と奥行き(z)。 */
    public enum Shape {
        SQUARE(13, 13), HALL(10, 17), ROUND(14, 14), CROSS(16, 16), ARENA(19, 19);

        public final int hw, hd;

        Shape(int hw, int hd) {
            this.hw = hw;
            this.hd = hd;
        }

        /** 床のある所か(真ん中からのずれ)。 */
        public boolean floor(int x, int z) {
            return switch (this) {
                case SQUARE, HALL -> Math.abs(x) <= hw && Math.abs(z) <= hd;
                case ROUND, ARENA -> x * x + z * z <= hw * hw + hw / 2;
                case CROSS -> Math.abs(x) <= hw && Math.abs(z) <= hd && (Math.abs(x) <= 9 || Math.abs(z) <= 9);
            };
        }

        /** 壁: 床でなく、隣(斜めも)が床。 */
        boolean wall(int x, int z) {
            if (floor(x, z)) return false;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (floor(x + dx, z + dz)) return true;
            return false;
        }
    }

    /** 建てる 1 部屋。cx・cz = 真ん中。 */
    public static final class Room {
        public final int cx, cz;
        public final Theme theme;
        public final Shape shape;
        public final long seed;
        private final Map<BlockPos, BlockState> extra = new HashMap<>();
        private int row = -REACH;

        public Room(int cx, int cz, Theme theme, Shape shape, long seed) {
            this.cx = cx;
            this.cz = cz;
            this.theme = theme;
            this.shape = shape;
            this.seed = seed;
            plan();
        }

        double h(int a, int b, int c) {
            long v = seed + a * 0x9E3779B97F4A7C15L + b * 0xC2B2AE3D27D4EB4FL + c * 0x165667B19E3779F9L;
            v = (v ^ v >>> 30) * 0xBF58476D1CE4E5B9L;
            v = (v ^ v >>> 27) * 0x94D049BB133111EBL;
            return ((v ^ v >>> 31) >>> 11) / (double) (1L << 53);
        }

        private void put(int x, int y, int z, Block b) {
            extra.put(new BlockPos(x, y, z), b.defaultBlockState());
        }

        /** 柱・瓦礫・まわりの浮島(真ん中からのずれ。y は足の高さが 0)。 */
        private void plan() {
            List<int[]> pillars = new ArrayList<>();
            switch (shape) {
                case SQUARE -> pillars.addAll(List.of(new int[] {-8, -7}, new int[] {7, -7}, new int[] {-8, 6}, new int[] {7, 6}));
                case HALL -> pillars.addAll(List.of(new int[] {-7, -8}, new int[] {6, -8}, new int[] {-7, 7}, new int[] {6, 7}));
                case ROUND -> pillars.addAll(List.of(new int[] {-9, -7}, new int[] {8, -7}, new int[] {-9, 6}, new int[] {8, 6}));
                case ARENA -> {
                    for (int k = 0; k < 8; k++) {
                        double a = Math.PI * (k + 0.5) / 4;
                        pillars.add(new int[] {(int) Math.round(Math.cos(a) * 16.5), (int) Math.round(Math.sin(a) * 16.5)});
                    }
                }
                default -> {}
            }
            for (int i = 0; i < pillars.size(); i++) {
                int[] p = pillars.get(i);
                int top = h(i, 1, 1) < 0.3 ? 2 + (int) (h(i, 2, 1) * 3) : 7;   // 折れた柱もある
                for (int ox = 0; ox <= 1; ox++) for (int oz = 0; oz <= 1; oz++) for (int y = 0; y <= top; y++)
                    put(p[0] + ox, y, p[1] + oz, y == 0 || y == 7 ? theme.trim : theme.deco);
                if (top == 7) for (int ox = 0; ox <= 1; ox++) for (int oz = 0; oz <= 1; oz++) put(p[0] + ox, 5, p[1] + oz, theme.light);
            }
            // 壁ぎわの瓦礫(扉と着く所の前は空ける)
            for (int x = -shape.hw; x <= shape.hw; x++) for (int z = -shape.hd; z <= shape.hd; z++) {
                if (!shape.floor(x, z) || !shape.wall(x + 1, z) && !shape.wall(x - 1, z) && !shape.wall(x, z + 1) && !shape.wall(x, z - 1) || h(x, 21, z) > 0.34) continue;
                if (clear(x, z, arrive(), 4) || clear(x, z, exit(), 4) || clear(x, z, curse(), 4) || clear(x, z, door(0), 3) || clear(x, z, door(1), 3) || clear(x, z, door(2), 3)) continue;
                put(x, 0, z, h(x, 22, z) < 0.5 ? theme.wall2 : theme.deco2);
                if (h(x, 23, z) < 0.3) put(x, 1, z, theme.deco2);
            }
            // まわりに浮かぶ、崩れた欠片
            for (int k = 0; k < 9; k++) {
                double a = Math.PI * 2 * k / 9 + h(k, 3, 2) * 0.5, d = Math.max(shape.hw, shape.hd) + 7 + h(k, 4, 2) * 5;
                int bx = (int) Math.round(Math.cos(a) * d), bz = (int) Math.round(Math.sin(a) * d), by = -5 + (int) (h(k, 5, 2) * 12), r = 1 + (int) (h(k, 6, 2) * 3);
                for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = -r - 1; y <= 0; y++) {
                    if (x * x + z * z + y * y * 0.7 > r * r + 0.8 || Math.abs(bx + x) > REACH || Math.abs(bz + z) > REACH) continue;
                    put(bx + x, by + y, bz + z, y == 0 ? theme.floor2 : h(x, y, z + k) < 0.5 ? theme.wall : theme.wall2);
                }
                if (h(k, 7, 2) < 0.5) for (int y = 1; y <= 2 + r; y++) put(bx, by + y, bz, y == 2 + r ? theme.light : theme.deco);
            }
        }

        private boolean clear(int x, int z, BlockPos p, int r) {
            return Math.max(Math.abs(p.getX() - cx - x), Math.abs(p.getZ() - cz - z)) < r;
        }

        /** (真ん中からのずれ)のブロック。y = 0 が足の高さ。 */
        public BlockState at(int x, int y, int z) {
            BlockState e = extra.get(new BlockPos(x, y, z));
            boolean in = shape.floor(x, z);
            if (in) {
                int ring = (int) Math.round(Math.hypot(x, z));   // 真ん中の輪の模様
                if (y == -1 && (ring == 5 || ring == 2)) return theme.trim.defaultBlockState();
                if (y == -1) return (Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0 ? theme.trim : h(x, 0, z) < 0.28 ? theme.floor2 : theme.floor).defaultBlockState();
                if (y < -1) return y >= -3 - (int) (h(x / 2, 9, z / 2) * 8 * (1 - Math.hypot(x, z) / 28)) ? (h(x, y, z) < 0.5 ? theme.wall : theme.wall2).defaultBlockState() : Blocks.AIR.defaultBlockState();
                if (y == LID) return Blocks.BARRIER.defaultBlockState();
                return e != null ? e : Blocks.AIR.defaultBlockState();
            }
            if (shape.wall(x, z)) {
                int top = 4 + (int) (h(x / 3, 11, z / 3) * 4);   // 崩れて高さの違う壁
                if (y > top) return y <= LID ? Blocks.BARRIER.defaultBlockState() : Blocks.AIR.defaultBlockState();
                if (y < -3) return Blocks.AIR.defaultBlockState();
                if (y == 3 && Math.floorMod(x * 2 + z * 3, 11) == 0) return theme.light.defaultBlockState();
                return (y == 0 || y == top && top == 7 ? theme.trim : h(x, y, z) < 0.35 ? theme.wall2 : theme.wall).defaultBlockState();
            }
            return e != null ? e : Blocks.AIR.defaultBlockState();
        }

        /** rows 列ずつ建てる(前の部屋の跡も消す)。終わったら true。 */
        public boolean build(ServerLevel level, int rows) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int n = 0; n < rows && row <= REACH; n++, row++)
                for (int z = -REACH; z <= REACH; z++) for (int y = -DEEP; y <= LID; y++) {
                    p.set(cx + row, FEET + y, cz + z);
                    BlockState s = at(row, y, z);
                    if (level.getBlockState(p) != s) level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            return row > REACH;
        }

        public BlockPos pos(int x, int z) {
            return new BlockPos(cx + x, FEET, cz + z);
        }

        public BlockPos arrive() {
            return pos(0, shape.hd - 4);
        }

        /** 奥の扉 i(0〜2)と、脇の帰りの扉。 */
        public BlockPos door(int i) {
            return pos((i - 1) * 6, -(shape.hd - 3));
        }

        public BlockPos exit() {
            return pos(shape.hw - 3, 0);
        }

        /** 帰りの扉の向かい(呪いの扉)。 */
        public BlockPos curse() {
            return pos(-(shape.hw - 3), 0);
        }

        public boolean inside(double x, double z) {
            return shape.floor((int) Math.floor(x) - cx, (int) Math.floor(z) - cz);
        }

        /** その足元に立てるか(床の上で、柱に当たらない)。 */
        public boolean open(int x, int z) {
            for (int y = 0; y <= 2; y++) if (extra.containsKey(new BlockPos(x, y, z))) return false;
            return shape.floor(x, z);
        }
    }

    private RuinRooms() {}
}
