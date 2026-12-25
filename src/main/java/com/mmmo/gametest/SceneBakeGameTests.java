package com.mmmo.gametest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 依頼の場面の道筋を地形(純関数)から焼く道具。普段の試験には入らない(./gradlew runGameTestServer -PbakeScenes)。
 * 読む = tools/quest_scenes_plan.json(依頼・種類・報告する NPC の足元・狩場の真ん中)、書く = tools/quest_scenes_baked.json(立てる点の並び)。
 */
@GameTestHolder("mmmo_audit")
@PrefixGameTestTemplate(false)
public class SceneBakeGameTests {

    @GameTest(template = "empty", timeoutTicks = 100000)
    public static void bakeScenes(GameTestHelper helper) throws java.io.IOException {
        String dir = System.getProperty("mmmo.bakeScenes", "");
        if (dir.isEmpty()) {
            helper.succeed();
            return;
        }
        JsonObject plan = JsonParser.parseString(Files.readString(Path.of(dir, "quest_scenes_plan.json"))).getAsJsonObject(), out = new JsonObject();
        plan.entrySet().parallelStream().forEach(e -> {
            JsonObject r;
            try {
                r = one(e.getKey(), e.getValue().getAsJsonObject());
            } catch (RuntimeException ex) {
                r = new JsonObject();
                r.addProperty("error", ex.toString());
            }
            Mmmo.LOGGER.info("場面 {} {}", e.getKey(), r.has("error") ? r.get("error") : "ok");
            synchronized (out) {
                out.add(e.getKey(), r);
            }
        });
        Files.writeString(Path.of(dir, "quest_scenes_baked.json"), new GsonBuilder().create().toJson(out));
        helper.succeed();
    }

    private static JsonObject one(String id, JsonObject p) {
        JsonArray f = p.getAsJsonArray("from"), t = p.getAsJsonArray("to");
        int tx = t.get(0).getAsInt(), tz = t.get(1).getAsInt(), length = p.has("length") ? p.get("length").getAsInt() : 150, n = p.has("n") ? p.get("n").getAsInt() : 4;
        List<BlockPos> route = List.of();
        for (int tol : p.has("near") ? new int[] {p.get("near").getAsInt()} : new int[] {6, 16, 30}) {
            int fx = f.get(0).getAsInt(), fz = f.get(2).getAsInt();
            BlockPos start = f.get(1).getAsInt() < 0 ? open(fx, fz) : foot(fx, f.get(1).getAsInt(), fz);
            if (start != null) route = Paths.route(start, tx, tz, tol);
            if (!route.isEmpty()) break;
        }
        if (route.isEmpty()) throw new IllegalStateException("道が無い");
        int door = 0;
        while (door < route.size() - 1 && !(door >= 5 && clear(route.get(door)))) door++;
        JsonObject o = new JsonObject();
        o.addProperty("route", route.size());
        List<BlockPos> spots = new ArrayList<>(), trail = new ArrayList<>(), spawns = new ArrayList<>();
        switch (p.get("kind").getAsString()) {
            case "escort" -> {
                int far = Math.min(route.size() - 1, door + length);
                for (int k = 0; k <= 3; k++) spots.add(near(route, far - (far - door) * k / 3, door));
            }
            case "track" -> {
                int end = route.size() - 1, from = Math.max(door, end - length);
                for (int k = 0; k <= n; k++) spots.add(near(route, from + (end - from) * k / n, door));
                for (int k = from; k <= end; k += 2) trail.add(route.get(k));
            }
            case "rush" -> {
                boolean back = p.has("back") && p.get("back").getAsBoolean();
                int far = Math.min(route.size() - 1, door + length);
                for (int k = 0; k <= n; k++) spots.add(near(route, back ? far - (far - door) * k / n : door + (far - door) * k / n, door));
                o.addProperty("length", far - door);
            }
            case "guard" -> {
                BlockPos c = flat(route.get(Math.min(route.size() - 1, door + length)), 6, 27);
                spots.add(c);
                ring(spawns, c, 15, 21, 8);
            }
            case "lure" -> {
                BlockPos c = flat(route.get(Math.max(door, route.size() - 1 - length)), 5, 27);
                spots.add(c);
                ring(spawns, c, 15, 22, 8);
            }
            case "inspect" -> {
                BlockPos c = route.get(route.size() - 1);
                for (int k = 0; k < 600 && spots.size() < n; k++) {
                    double a = k * 2.39996, r = 8 + 30 * Math.sqrt((k % 150) / 150.0);
                    int x = (int) (c.getX() + Math.cos(a) * r), z = (int) (c.getZ() + Math.sin(a) * r), y = WorldShape.standY(x, z);
                    BlockPos q = new BlockPos(x, y, z);
                    if (y < 0 || !level(q, 1, 0) || Math.abs(y - c.getY()) > 8) continue;
                    if (spots.stream().anyMatch(s -> s.distSqr(q) < 15 * 15)) continue;
                    if (Paths.walk(c, x, y, z, 0) < 0) continue;
                    spots.add(q);
                }
                // 近い順に並べる
                List<BlockPos> rest = new ArrayList<>(spots);
                spots.clear();
                BlockPos at = route.get(Math.max(0, route.size() - 60));
                while (!rest.isEmpty()) {
                    BlockPos from = at;
                    at = rest.stream().min(java.util.Comparator.comparingDouble(s -> s.distSqr(from))).get();
                    rest.remove(at);
                    spots.add(at);
                }
                if (spots.size() < n) throw new IllegalStateException("点が足りない " + spots.size());
            }
            case "path" -> {   // 出来事の行列・隊商が歩く道(world/event/FieldEvents): 終わりから length 歩手前まで、6 歩ごと
                int end = route.size() - 1, from = Math.max(door, end - length);
                for (int k = from; k < end; k += 6) spots.add(route.get(k));
                spots.add(route.get(end));
            }
            case "fires" -> {   // 吹雪の焚き火: 平らな所を真ん中に、離れた n か所
                BlockPos c = flat(route.get(route.size() - 1), 6, 36);
                for (int k = 0; k < 720 && spots.size() < n; k++) {
                    double a = Math.PI * 2 * spots.size() / n + (k % 24 - 12) * 0.04, r = 11 + k / 48;
                    int x = (int) Math.round(c.getX() + Math.cos(a) * r), z = (int) Math.round(c.getZ() + Math.sin(a) * r), y = WorldShape.standY(x, z);
                    BlockPos q = new BlockPos(x, y, z);
                    if (y < 0 || !level(q, 1, 0) || Math.abs(y - c.getY()) > 5 || Paths.walk(c, x, y, z, 0) < 0) continue;
                    spots.add(q);
                }
                if (spots.size() < n) throw new IllegalStateException("点が足りない " + spots.size());
                spots.add(0, c);
                ring(spawns, c, 22, 30, 8);
            }
            default -> throw new IllegalStateException("種類");
        }
        o.add("spots", list(spots));
        if (!trail.isEmpty()) o.add("trail", list(trail));
        if (!spawns.isEmpty()) o.add("spawns", list(spawns));
        return o;
    }

    /** NPC の足元(値は四捨五入なので、まわりから立てる所を探す)。 */
    private static BlockPos foot(int x, int y, int z) {
        for (int r = 0; r <= 2; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) for (int dy : new int[] {0, 1, -1, 2, -2})
            if (!Paths.route(new BlockPos(x + dx, y + dy, z + dz), x + dx, z + dz, 0).isEmpty()) return new BlockPos(x + dx, y + dy, z + dz);
        return null;
    }

    /** まわりの、開けた立てる所。 */
    private static BlockPos open(int x, int z) {
        for (int r = 0; r <= 12; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            int y = WorldShape.standY(x + dx, z + dz);
            if (y >= 0 && clear(new BlockPos(x + dx, y, z + dz))) return new BlockPos(x + dx, y, z + dz);
        }
        return null;
    }

    /** 空の下で、まわり 1 マスも平らか。 */
    private static boolean clear(BlockPos p) {
        return WorldShape.standY(p.getX(), p.getZ()) == p.getY() && level(p, 1, 1);
    }

    private static boolean level(BlockPos p, int r, int slope) {
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            int y = WorldShape.standY(p.getX() + dx, p.getZ() + dz);
            if (y < 0 || Math.abs(y - p.getY()) > slope) return false;
        }
        return true;
    }

    /** 道筋の i 番に一番近い、開けた点。 */
    private static BlockPos near(List<BlockPos> route, int i, int door) {
        for (int d = 0; d < route.size(); d++) for (int s : new int[] {i + d, i - d}) if (s >= door && s < route.size() && clear(route.get(s))) return route.get(s);
        throw new IllegalStateException("開けた点が無い");
    }

    /** まわり reach の中で、半径 r が一番平らで、歩いて来られる所。 */
    private static BlockPos flat(BlockPos c, int r, int reach) {
        List<int[]> all = new ArrayList<>();
        for (int dx = -reach; dx <= reach; dx += 3) for (int dz = -reach; dz <= reach; dz += 3) {
            int x = c.getX() + dx, z = c.getZ() + dz, y = WorldShape.standY(x, z);
            if (y < 0) continue;
            int bad = 0;
            for (int ax = -r; ax <= r; ax++) for (int az = -r; az <= r; az++) {
                if (ax * ax + az * az > r * r) continue;
                int q = WorldShape.standY(x + ax, z + az);
                bad += q < 0 ? 6 : Math.max(0, Math.abs(q - y) - (Math.hypot(ax, az) > 3 ? 1 : 0)) * 2;
            }
            all.add(new int[] {bad * 4 + (int) Math.hypot(dx, dz) / 3, x, y, z});
        }
        all.sort(java.util.Comparator.comparingInt(v -> v[0]));
        for (int[] v : all.subList(0, Math.min(25, all.size()))) if (Paths.walk(c, v[1], v[2], v[3], 0) >= 0) return new BlockPos(v[1], v[2], v[3]);
        throw new IllegalStateException("平らな所が無い");
    }

    private static void ring(List<BlockPos> out, BlockPos c, int near, int far, int n) {
        for (int k = 0; k < n; k++) for (int r = near; r <= far; r++) {
            double a = Math.PI * 2 * k / n;
            int x = (int) Math.round(c.getX() + Math.cos(a) * r), z = (int) Math.round(c.getZ() + Math.sin(a) * r), y = WorldShape.standY(x, z);
            if (y < 0 || Math.abs(y - c.getY()) > 7) continue;
            int w = Paths.walk(new BlockPos(x, y, z), c.getX(), c.getY(), c.getZ(), 1);
            if (w < 0 || w > r * 3) continue;
            out.add(new BlockPos(x, y, z));
            break;
        }
        if (out.size() < 3) throw new IllegalStateException("寄って来る所が足りない " + out.size());
    }

    private static JsonElement list(List<BlockPos> ps) {
        JsonArray a = new JsonArray();
        for (BlockPos p : ps) {
            JsonArray q = new JsonArray();
            q.add(p.getX());
            q.add(p.getY());
            q.add(p.getZ());
            a.add(q);
        }
        return a;
    }
}
