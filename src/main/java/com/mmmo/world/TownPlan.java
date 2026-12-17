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
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 型で組んだ町(最初の町と同じ作り方: 依頼者の指示 2026-11-18)。tools/gen_&lt;町&gt;.py が書く型(mmmo_stamps/&lt;名前&gt;_*.stamp)と一覧(&lt;名前&gt;.json。town1.json と同じ形)を読んで置くだけ。
 * 型は町の中心が原点で、向きは回し済み。座標は町の中心からの (u, v)、y は地面からの高さ。建物の記録は {@link Town1} と同じ物を使う。
 */
public final class TownPlan {

    public final String name;
    public final int cx, cz, g;
    public final List<Town1.B> buildings;
    public final Stamps.Placed ground;
    private final List<Stamps.Placed> order;
    /** 型の足元の箱(型はブロックの登録の後に読むので、初めて描く時に作る)。 */
    private volatile int[][] boxes;

    public TownPlan(String name, int cx, int cz, int g) {
        this.name = name;
        this.cx = cx;
        this.cz = cz;
        this.g = g;
        List<Town1.B> out = new ArrayList<>();
        Stamps.Placed gr = new Stamps.Placed(name + "_ground", cx, g, cz, 0);
        try (InputStream in = TownPlan.class.getResourceAsStream("/mmmo_stamps/" + name + ".json")) {
            if (in == null) throw new IllegalStateException(name + ".json が無い");
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            gr = new Stamps.Placed(root.get("ground").getAsString(), cx, g, cz, 0);
            for (JsonElement e : root.getAsJsonArray("buildings")) {
                JsonObject o = e.getAsJsonObject();
                JsonArray box = o.getAsJsonArray("box");
                List<Town1.Door> doors = new ArrayList<>();
                for (JsonElement d : o.getAsJsonArray("doors")) {
                    JsonArray a = d.getAsJsonArray();
                    doors.add(new Town1.Door(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt()));
                }
                Map<String, Town1.Spot> spots = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> s : o.getAsJsonObject("spots").entrySet()) {
                    JsonArray a = s.getValue().getAsJsonArray();
                    spots.put(s.getKey(), new Town1.Spot(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsFloat()));
                }
                List<Town1.Room> rooms = new ArrayList<>();
                for (JsonElement r : o.getAsJsonArray("rooms")) {
                    JsonArray a = r.getAsJsonArray();
                    rooms.add(new Town1.Room(a.get(0).getAsString(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt(), a.get(4).getAsInt(), a.get(5).getAsInt()));
                }
                Direction facing = Direction.byName(o.get("facing").getAsString());
                int top = o.get("top").getAsInt();
                out.add(new Town1.B(o.get("id").getAsString(), o.get("kind").getAsString(), box.get(0).getAsInt(), box.get(1).getAsInt(), box.get(2).getAsInt(),
                        box.get(3).getAsInt(), top, o.has("wall_top") ? o.get("wall_top").getAsInt() : top, facing == null ? Direction.NORTH : facing,
                        List.copyOf(doors), Map.copyOf(spots), List.copyOf(rooms), o.has("sale") && o.get("sale").getAsBoolean(), null, 0,
                        new Stamps.Placed(o.get("stamp").getAsString(), cx, g, cz, 0)));
            }
        } catch (Exception ex) {
            Mmmo.LOGGER.error("町の一覧を読めない: {}", name, ex);
        }
        buildings = List.copyOf(out);
        ground = gr;
        List<Stamps.Placed> o = new ArrayList<>();
        o.add(ground);
        for (Town1.B b : buildings) o.add(b.stamp());
        order = List.copyOf(o);
    }

    private int[][] boxes() {
        int[][] b = boxes;
        if (b == null) {
            b = new int[order.size()][];
            for (int i = 0; i < order.size(); i++) b[i] = order.get(i).box();
            boxes = b;
        }
        return b;
    }

    /** 列へ書く(地面 → 建物の順)。 */
    public void apply(int x, int z, BlockState[] col) {
        int[][] bx = boxes();
        for (int i = 0; i < order.size(); i++) {
            int[] b = bx[i];
            if (x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3]) order.get(i).apply(x, z, col);
        }
    }

    @Nullable
    public Town1.B byId(String id) {
        for (Town1.B b : buildings) if (b.id().equals(id)) return b;
        return null;
    }

    /** 人の立つ所(世界の座標の足元。無ければ null)。 */
    @Nullable
    public int[] spot(String npc) {
        for (Town1.B b : buildings) {
            Town1.Spot s = b.spots().get(npc);
            if (s != null) return new int[] {cx + s.u(), g + s.y(), cz + s.v()};
        }
        return null;
    }

    /** 型に使うブロック(地形の作り直しで置き換えてよい物。WorldShape.PALETTE へ)。 */
    public Set<Block> blocks() {
        Set<Block> out = new HashSet<>();
        for (Stamps.Placed p : order) for (BlockState s : p.stamp().palette()) out.add(s.getBlock());
        return out;
    }
}
