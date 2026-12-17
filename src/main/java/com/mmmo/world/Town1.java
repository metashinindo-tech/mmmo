package com.mmmo.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 最初の町の城壁の内側(作り直し: 依頼者の指示 2026-11-18「ファンタジーライフを参考に区画整理し、建物を人が作った物と遜色なく」)。
 * 形は全部 tools/gen_town1.py が書く型(mmmo_stamps/town1_*.stamp)と一覧(mmmo_stamps/town1.json)。型は町の中心が原点で、向きは回し済み。
 * ここは読んで置くだけ(地形は純関数のまま)。座標は町の中心からの (u, v)。y は地面(TownLayout.G)からの高さ。
 */
public final class Town1 {

    /** 人の立つ所(地面からの高さ y、顔の向き yaw)。 */
    public record Spot(int u, int y, int v, float yaw) {}

    /** 戸口: 戸のマス (u, v) と、その外の 1 マス (ou, ov)。 */
    public record Door(int u, int v, int ou, int ov) {}

    /** 部屋(家具の数の検査用)。 */
    public record Room(String role, int u0, int v0, int u1, int v1, int y) {}

    /** 建物。box = 壁の範囲(u0, v0, u1, v1)。top = 型の一番上の高さ(地面から)。 */
    public record B(String id, String kind, int u0, int v0, int u1, int v1, int top, int wallTop, Direction facing, List<Door> doors, Map<String, Spot> spots,
            List<Room> rooms, boolean sale, @Nullable int[] card, int vaultY, Stamps.Placed stamp) {
        public boolean inside(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1;
        }
    }

    public static final int CX = WorldLayout.TOWN.x(), CZ = WorldLayout.TOWN.z(), G = WorldLayout.TOWN.y();
    public static final List<B> BUILDINGS;
    public static final Stamps.Placed GROUND;
    /** 型ごとの世界の箱(x0, z0, x1, z1)。地面が先。 */
    /** 型の足元の箱。型はブロックの登録の後に読む(登録の前に読むと Handcrafted と MMMO のブロックが空気になる)ので、初めて描く時に作る。 */
    private static volatile int[][] boxes;
    private static final List<Stamps.Placed> ORDER;

    static {
        List<B> out = new ArrayList<>();
        Stamps.Placed ground = new Stamps.Placed("town1_ground", CX, G, CZ, 0);
        try (InputStream in = Town1.class.getResourceAsStream("/mmmo_stamps/town1.json")) {
            if (in == null) throw new IllegalStateException("town1.json が無い");
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            ground = new Stamps.Placed(root.get("ground").getAsString(), CX, G, CZ, 0);
            for (JsonElement e : root.getAsJsonArray("buildings")) {
                JsonObject o = e.getAsJsonObject();
                JsonArray box = o.getAsJsonArray("box");
                List<Door> doors = new ArrayList<>();
                for (JsonElement d : o.getAsJsonArray("doors")) {
                    JsonArray a = d.getAsJsonArray();
                    doors.add(new Door(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt()));
                }
                Map<String, Spot> spots = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> s : o.getAsJsonObject("spots").entrySet()) {
                    JsonArray a = s.getValue().getAsJsonArray();
                    spots.put(s.getKey(), new Spot(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsFloat()));
                }
                List<Room> rooms = new ArrayList<>();
                for (JsonElement r : o.getAsJsonArray("rooms")) {
                    JsonArray a = r.getAsJsonArray();
                    rooms.add(new Room(a.get(0).getAsString(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt(), a.get(4).getAsInt(), a.get(5).getAsInt()));
                }
                int[] card = null;
                if (o.has("card")) card = new int[] {o.getAsJsonArray("card").get(0).getAsInt(), o.getAsJsonArray("card").get(1).getAsInt()};
                Direction facing = Direction.byName(o.get("facing").getAsString());
                out.add(new B(o.get("id").getAsString(), o.get("kind").getAsString(), box.get(0).getAsInt(), box.get(1).getAsInt(), box.get(2).getAsInt(),
                        box.get(3).getAsInt(), o.get("top").getAsInt(), o.has("wall_top") ? o.get("wall_top").getAsInt() : o.get("top").getAsInt(), facing == null ? Direction.NORTH : facing, List.copyOf(doors), Map.copyOf(spots),
                        List.copyOf(rooms), o.has("sale") && o.get("sale").getAsBoolean(), card, o.has("vault_y") ? o.get("vault_y").getAsInt() : 0,
                        new Stamps.Placed(o.get("stamp").getAsString(), CX, G, CZ, 0)));
            }
        } catch (Exception ex) {
            Mmmo.LOGGER.error("最初の町の一覧を読めない", ex);
        }
        BUILDINGS = List.copyOf(out);
        GROUND = ground;
        List<Stamps.Placed> order = new ArrayList<>();
        order.add(GROUND);
        for (B b : BUILDINGS) order.add(b.stamp());
        ORDER = List.copyOf(order);
    }

    private Town1() {}

    private static int[][] boxes() {
        int[][] b = boxes;
        if (b == null) {
            b = new int[ORDER.size()][];
            for (int i = 0; i < ORDER.size(); i++) b[i] = ORDER.get(i).box();
            boxes = b;
        }
        return b;
    }

    /** 列 (x, z) に地面と建物を描く(地面 → 建物の順)。 */
    public static void apply(int x, int z, BlockState[] col) {
        for (int i = 0; i < ORDER.size(); i++) {
            int[] b = boxes()[i];
            if (x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3]) ORDER.get(i).apply(x, z, col);
        }
    }

    @Nullable
    public static B byId(String id) {
        for (B b : BUILDINGS) if (b.id().equals(id)) return b;
        return null;
    }

    /** 人の立つ所(世界の座標の足元。無ければ null)。 */
    @Nullable
    public static int[] spot(String npc) {
        for (B b : BUILDINGS) {
            Spot s = b.spots().get(npc);
            if (s != null) return new int[] {CX + s.u(), G + s.y(), CZ + s.v()};
        }
        return null;
    }

    /** 作り直す前の町(TownFacilities、地形の版 58 まで)のブロック。作り直しで前の建物の残りを消すため、PALETTE へ足す。 */
    public static final List<Block> LEGACY = List.of(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS,
            Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.POLISHED_ANDESITE, Blocks.SMOOTH_STONE, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.OAK_PLANKS,
            Blocks.CALCITE, Blocks.GLASS, Blocks.PURPLE_STAINED_GLASS, Blocks.BRICKS, Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.GOLD_BLOCK,
            Blocks.IRON_BLOCK, Blocks.POLISHED_BLACKSTONE, Blocks.LANTERN, Blocks.SOUL_LANTERN, Blocks.HAY_BLOCK, Blocks.COARSE_DIRT, Blocks.GRASS_BLOCK,
            Blocks.LIGHTNING_ROD, Blocks.CHAIN, Blocks.RED_WOOL, Blocks.WHITE_WOOL, Blocks.BIRCH_PLANKS, Blocks.SPRUCE_FENCE, Blocks.DARK_OAK_FENCE,
            Blocks.MAGMA_BLOCK, Blocks.LAVA_CAULDRON, Blocks.WATER_CAULDRON, Blocks.ANVIL, Blocks.GRINDSTONE, Blocks.SMITHING_TABLE, Blocks.CAMPFIRE,
            Blocks.AMETHYST_BLOCK, Blocks.AMETHYST_CLUSTER, Blocks.END_ROD, Blocks.QUARTZ_PILLAR, Blocks.WHITE_TERRACOTTA, Blocks.COMPOSTER, Blocks.PUMPKIN,
            Blocks.MELON, Blocks.POPPY, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.DANDELION, Blocks.GREEN_TERRACOTTA, Blocks.LIME_TERRACOTTA,
            Blocks.BROWN_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.BLACK_TERRACOTTA, Blocks.GRAVEL, Blocks.DIRT_PATH, Blocks.SPRUCE_SLAB, Blocks.DARK_OAK_SLAB,
            Blocks.DARK_OAK_LOG, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_LOG, Blocks.STONE_BRICK_STAIRS, Blocks.DARK_OAK_STAIRS,
            Blocks.SPRUCE_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.BRICK_STAIRS, Blocks.POLISHED_ANDESITE_STAIRS, Blocks.DARK_OAK_DOOR, Blocks.SPRUCE_DOOR,
            Blocks.LADDER, Blocks.SPRUCE_FENCE_GATE, Blocks.AIR, Blocks.WHITE_STAINED_GLASS, Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.YELLOW_STAINED_GLASS,
            Blocks.RED_STAINED_GLASS, Blocks.RED_CARPET, Blocks.OAK_STAIRS, Blocks.CANDLE, Blocks.QUARTZ_BLOCK, Blocks.CHISELED_QUARTZ_BLOCK, Blocks.QUARTZ_SLAB,
            Blocks.COBBLESTONE_WALL, Blocks.MOSSY_COBBLESTONE_WALL, Blocks.STONE_BRICK_WALL, Blocks.PODZOL, Blocks.SPRUCE_LEAVES, Blocks.STONE_BRICK_SLAB,
            Blocks.YELLOW_TERRACOTTA, Blocks.IRON_BARS, Blocks.OAK_LEAVES, Blocks.BRICK_SLAB,
            Blocks.CHISELED_STONE_BRICKS, Blocks.LIME_WOOL, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.MOSS_CARPET, Blocks.BIRCH_STAIRS,
            Blocks.STRIPPED_BIRCH_LOG, Blocks.DARK_OAK_TRAPDOOR, Blocks.SPRUCE_TRAPDOOR, Blocks.COAL_BLOCK, Blocks.RED_TERRACOTTA, Blocks.BIRCH_DOOR, Blocks.BIRCH_PLANKS,
            Blocks.QUARTZ_PILLAR);

    /** 型に使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ)。 */
    public static Set<Block> blocks() {
        Set<Block> out = new HashSet<>();
        for (Stamps.Placed p : ORDER) for (BlockState s : p.stamp().palette()) out.add(s.getBlock());
        return out;
    }
}
