package com.mmmo.combat.motion;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * 弓の引き絞り(依頼者の指示 2026-11-14)。動きの表 motions.json の行の "draw" = [[時刻, 値], ...] を読み、動きの経過から弓の模型の段を決める。
 * 値は性質 mmmo:draw(models/item/bow.json の overrides): 0 = 矢なし、0.05 = 放した直後(弦が戻りきっていない)、0.1 + 0.9 × 引きの割合。
 * 間は、両側が 0.1 以上(矢を番えている間)なら直線で補い、それ以外は前のキーのまま(放した瞬間に段が飛ぶ)。
 * 表と動きは tools/gen_player_motions.py が同時に書く。手で直さない。
 */
public final class DrawCurve {
    public static final float NOCKED = 0.1F;

    private static volatile Map<String, float[][]> table;

    private DrawCurve() {}

    public static Map<String, float[][]> table() {
        Map<String, float[][]> t = table;
        if (t == null) {
            t = load();
            table = t;
        }
        return t;
    }

    /** 動き name の経過 time 秒の値。曲線の無い動きは 0。 */
    public static float value(String name, float time) {
        float[][] keys = table().get(name);
        return keys == null ? 0F : value(keys, time);
    }

    /** 純関数: キーの列の time 秒の値。 */
    public static float value(float[][] keys, float time) {
        if (keys.length == 0 || time < keys[0][0]) return 0F;
        for (int i = 0; i < keys.length - 1; i++) {
            float[] a = keys[i], b = keys[i + 1];
            if (time < b[0]) {
                if (a[1] < NOCKED || b[1] < NOCKED) return a[1];
                return a[1] + (b[1] - a[1]) * (time - a[0]) / (b[0] - a[0]);
            }
        }
        return keys[keys.length - 1][1];
    }

    private static Map<String, float[][]> load() {
        try (InputStream in = DrawCurve.class.getResourceAsStream(MotionTiming.RESOURCE)) {
            if (in == null) return Map.of();
            return parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (Exception e) {
            Mmmo.LOGGER.error("弓の引き絞りの表を読めない", e);
            return Map.of();
        }
    }

    /** 純関数: 表の json から "draw" のある行だけ。形の崩れた行は読み飛ばす。 */
    public static Map<String, float[][]> parse(JsonElement root) {
        Map<String, float[][]> out = new HashMap<>();
        if (!root.isJsonObject() || !root.getAsJsonObject().has("motions")) return out;
        for (JsonElement e : root.getAsJsonObject().getAsJsonArray("motions")) {
            try {
                JsonObject o = e.getAsJsonObject();
                if (!o.has("draw")) continue;
                JsonArray arr = o.getAsJsonArray("draw");
                float[][] keys = new float[arr.size()][];
                for (int i = 0; i < arr.size(); i++) {
                    JsonArray k = arr.get(i).getAsJsonArray();
                    keys[i] = new float[] {k.get(0).getAsFloat(), k.get(1).getAsFloat()};
                }
                out.put(o.get("name").getAsString(), keys);
            } catch (RuntimeException ignored) {
                // 形の崩れた行は読み飛ばす
            }
        }
        return out;
    }
}
