package com.mmmo.mob;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 歩容の表(足が地面を滑らないための、歩きの動きと歩幅の対応)。純関数。
 * 歩きの動きは「1 周期で stride ブロック進む」前提で足を地面に固定して作ってある(tools/gen_mobs.py と gait_lib.py)。
 * 実際の速さ v の時は、再生の速さを v ÷(stride ÷ length)にすれば、足は滑らない。速さの帯ごとに歩容を切り替える(常歩 → 速歩 → 襲歩)。
 * 表(assets/mmmo/gaits.json)は tools/gen_mobs.py が動きと同時に書く。手で直さない。jar の中から直接読む(サーバーの GameTest でも確かめられる)。
 */
public final class Gaits {

    /**
     * 1 つの歩容。
     *
     * @param anim     動きの名前(animation.&lt;モブ&gt;.&lt;anim&gt;)
     * @param length   1 周期の長さ(秒)
     * @param stride   1 周期で進む距離(ブロック)
     * @param minSpeed この歩容を使い始める速さ(ブロック/秒)
     */
    public record Gait(String anim, double length, double stride, double minSpeed) {
        /** 設計の速さ(再生の速さ 1.0 で足が滑らない速さ。ブロック/秒)。 */
        public double designSpeed() {
            return stride / length;
        }
    }

    /** 表の場所(jar の中)。 */
    public static final String RESOURCE = "/assets/mmmo/gaits.json";
    /** これより遅い時は立ち止まっている扱い(ブロック/秒)。 */
    public static final double STOP_SPEED = 0.25;
    /** 再生の速さの下限と上限(これを超える速さの差は、歩容の切り替えで吸収する)。 */
    public static final double MIN_RATE = 0.35, MAX_RATE = 2.5;
    /** 歩容を切り替える時の、行き戻りを防ぐ幅(速さの割合)。 */
    public static final double HYSTERESIS = 0.08;

    private static volatile Map<String, List<Gait>> table;

    private Gaits() {}

    public static Map<String, List<Gait>> table() {
        Map<String, List<Gait>> t = table;
        if (t == null) {
            t = load();
            table = t;
        }
        return t;
    }

    private static Map<String, List<Gait>> load() {
        try (InputStream in = Gaits.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                Mmmo.LOGGER.error("歩容の表 {} が無い。tools/gen_mobs.py を実行すること", RESOURCE);
                return Map.of();
            }
            return parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (Exception e) {
            Mmmo.LOGGER.error("歩容の表 {} を読めない", RESOURCE, e);
            return Map.of();
        }
    }

    /** 表の json を読む(純関数)。形の崩れた行は読み飛ばす。歩容は使い始める速さの遅い順に並べる。 */
    public static Map<String, List<Gait>> parse(JsonElement root) {
        Map<String, List<Gait>> out = new LinkedHashMap<>();
        if (!root.isJsonObject()) return Map.of();
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject().entrySet()) {
            List<Gait> list = new ArrayList<>();
            if (!e.getValue().isJsonArray()) continue;
            JsonArray arr = e.getValue().getAsJsonArray();
            for (JsonElement g : arr) {
                try {
                    JsonObject o = g.getAsJsonObject();
                    Gait gait = new Gait(o.get("anim").getAsString(), o.get("length").getAsDouble(), o.get("stride").getAsDouble(), o.get("min_speed").getAsDouble());
                    if (gait.length() > 0 && gait.stride() > 0 && gait.minSpeed() >= 0) list.add(gait);
                    else Mmmo.LOGGER.error("歩容の表: {} の {} の値が崩れている。読み飛ばした", e.getKey(), gait.anim());
                } catch (RuntimeException ex) {
                    Mmmo.LOGGER.error("歩容の表: {} の形の崩れた行を読み飛ばした: {}", e.getKey(), g);
                }
            }
            list.sort((a, b) -> Double.compare(a.minSpeed(), b.minSpeed()));
            if (!list.isEmpty()) out.put(e.getKey(), Collections.unmodifiableList(list));
        }
        return Collections.unmodifiableMap(out);
    }

    /** そのモブの歩容(遅い順)。無ければ空。 */
    public static List<Gait> of(String kind) {
        return table().getOrDefault(kind, List.of());
    }

    /**
     * 速さ(ブロック/秒)に合う歩容。current(今の歩容。無ければ null)から隣へ移る時は、境目を HYSTERESIS だけ越えるまで移らない。
     * 歩容が無ければ null。
     */
    public static Gait pick(List<Gait> gaits, double speed, Gait current) {
        if (gaits.isEmpty()) return null;
        Gait best = gaits.get(0);
        for (Gait g : gaits) if (speed >= g.minSpeed()) best = g;
        if (current == null || current == best || !gaits.contains(current)) return best;
        int ci = gaits.indexOf(current), bi = gaits.indexOf(best);
        if (bi > ci) {
            // 速い歩容へ: 次の歩容の境目を少し越えるまで今のまま
            Gait next = gaits.get(ci + 1);
            return speed >= next.minSpeed() * (1 + HYSTERESIS) ? best : current;
        }
        // 遅い歩容へ: 今の歩容の境目を少し下回るまで今のまま
        return speed < current.minSpeed() * (1 - HYSTERESIS) ? best : current;
    }

    /** その歩容を速さ speed(ブロック/秒)で使う時の再生の速さ(1.0 = 設計の速さ)。 */
    public static double rate(Gait gait, double speed) {
        return Math.max(MIN_RATE, Math.min(MAX_RATE, speed / gait.designSpeed()));
    }

    /**
     * 能力値「移動速度」× 移動の倍率 s のモブが、平らな地面(滑りやすさ 0.6)を歩く時に落ち着く速さ(ブロック/秒)。
     * バニラの式: 1 tick の加速 = s × s × 0.98(Mob.setSpeed が前進の入力にも s を入れるため 2 乗になる)、摩擦 = 0.6 × 0.91。
     */
    public static double groundSpeed(double s) {
        return s * s * 0.98 / (1 - 0.6 * 0.91) * 20;
    }
}
