package com.mmmo.mob.parts;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;

/**
 * 部位の当たり判定の表(jar の中の assets/mmmo/parts/&lt;モブ&gt;.json。tools/gen_parts.py が動きから書く)。
 * 理論書「マイクラ風ファンタジーモンスター制作理論」7.4(依頼者の決定 2026-11-19)。サーバーとクライアントの両方で同じ表を読む(部位の数と番号を揃える)。
 * 部位の位置は、本体の足元から見た 前・右・上(ブロック。部位の箱の中心)を、動きごとに 1 tick ずつ。
 */
public final class PartTable {

    public static final String RESOURCE = "/assets/mmmo/parts/%s.json";

    /** 部位 1 つ: 名前・幅・高さ(ブロック)。 */
    public record Spec(String id, float width, float height) {}

    /** 動き 1 つ: 繰り返すか、tick ごと・部位ごとの 前・右・上。 */
    public record Anim(boolean loop, float[][][] frames) {
        public float[][] at(int tick) {
            int n = frames.length;
            int i = loop ? Math.floorMod(tick, Math.max(1, n - 1)) : Math.max(0, Math.min(n - 1, tick));
            return frames[i];
        }

        public int length() {
            return frames.length - 1;
        }
    }

    public record Table(List<Spec> parts, Map<String, Anim> anims, float[][] rest) {
        /** 動き anim の tick の位置。表に無い動きは休めの姿。 */
        public float[][] at(@Nullable String anim, int tick) {
            Anim a = anim == null ? null : anims.get(anim);
            return a == null ? rest : a.at(tick);
        }
    }

    private static final Map<String, Table> CACHE = new ConcurrentHashMap<>();
    private static final Table NONE = new Table(List.of(), Map.of(), new float[0][]);

    private PartTable() {}

    /** モブの表(無ければ null。読めない時も null で、部位を作らず本体の箱 1 つのまま)。 */
    @Nullable
    public static Table of(String kind) {
        Table t = CACHE.computeIfAbsent(kind, PartTable::load);
        return t == NONE ? null : t;
    }

    private static Table load(String kind) {
        try (InputStream in = PartTable.class.getResourceAsStream(RESOURCE.formatted(kind))) {
            if (in == null) return NONE;
            Table t = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
            return t == null ? NONE : t;
        } catch (Exception e) {
            Mmmo.LOGGER.error("部位の表 {} を読めない(部位なしで続ける)", kind, e);
            return NONE;
        }
    }

    /** 表の json を読む(純関数)。形が崩れていれば null。 */
    @Nullable
    public static Table parse(JsonElement root) {
        if (!root.isJsonObject()) return null;
        JsonObject o = root.getAsJsonObject();
        if (!o.has("parts") || !o.has("anims") || !o.has("rest")) return null;
        List<Spec> parts = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("parts")) {
            JsonObject p = e.getAsJsonObject();
            parts.add(new Spec(p.get("id").getAsString(), p.get("w").getAsFloat(), p.get("h").getAsFloat()));
        }
        int n = parts.size();
        float[][] rest = rows(o.getAsJsonArray("rest"), n);
        if (rest == null) return null;
        Map<String, Anim> anims = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("anims").entrySet()) {
            JsonObject a = e.getValue().getAsJsonObject();
            JsonArray fr = a.getAsJsonArray("frames");
            float[][][] frames = new float[fr.size()][][];
            boolean ok = fr.size() > 0;
            for (int i = 0; i < fr.size() && ok; i++) {
                frames[i] = rows(fr.get(i).getAsJsonArray(), n);
                ok = frames[i] != null;
            }
            if (ok) anims.put(e.getKey(), new Anim(a.get("loop").getAsBoolean(), frames));
        }
        return new Table(List.copyOf(parts), Map.copyOf(anims), rest);
    }

    @Nullable
    private static float[][] rows(JsonArray arr, int n) {
        if (arr.size() != n) return null;
        float[][] out = new float[n][3];
        for (int i = 0; i < n; i++) {
            JsonArray v = arr.get(i).getAsJsonArray();
            if (v.size() != 3) return null;
            for (int k = 0; k < 3; k++) out[i][k] = v.get(k).getAsFloat();
        }
        return out;
    }
}
