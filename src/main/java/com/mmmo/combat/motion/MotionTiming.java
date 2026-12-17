package com.mmmo.combat.motion;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * プレイヤーの動き(Epic Fight の人型)の時刻の表。当たりの時刻はここから引く(数字を二重に持たない)。
 * 表(assets/mmmo/animmodels/motions.json)と動きの json は tools/gen_player_motions.py が同時に書く。手で直さない。
 * Epic Fight への登録は起動時(データパックより前)なので、jar の中から直接読む。データパックでは変えられない。
 *
 * 時刻は秒。意味は Epic Fight の AttackAnimation.Phase と同じ。
 *
 * @param name       動きの名前(assets/mmmo/animmodels/animations/ からの相対。拡張子なし)
 * @param grade      攻撃の強さの段階(打撃演出の選択)
 * @param transition 前の動きからの繋ぎ
 * @param antic      ここから向きを変えられない
 * @param preDelay   当たりの始まり
 * @param contact    当たりの終わり
 * @param recovery   ここから動ける
 * @param total      動きの長さ
 * @param source     動きのファイルを Epic Fight などから借りる時の元の名前(例 epicfight:biped/combat/sword_auto1)。自作の動きは null
 * @param windupSpeed 当たりの始まりまでの再生の速さの倍率(1 = そのまま)。表の時刻は動きの時間のまま
 */
public record MotionTiming(String name, Kind kind, HitGrade grade, float transition, float antic, float preDelay, float contact, float recovery, float total,
                           String source, float windupSpeed) {

    /** 当てる手(二刀流。"left" = 左手の武器、"both" = 両手。無ければ右手)。動きの表の hand。 */
    private static final java.util.Map<String, String> HANDS = new java.util.concurrent.ConcurrentHashMap<>();

    public static String hand(String name) {
        return HANDS.getOrDefault(name, "right");
    }

    /** 当てた相手の吹き飛ばしの強さ(動きの表の knock。無ければ 0。2026-12-02 二刀の新しい 4 連の締め)。 */
    private static final java.util.Map<String, Float> KNOCKS = new java.util.concurrent.ConcurrentHashMap<>();

    public static float knock(String name) {
        table();
        return KNOCKS.getOrDefault(name, 0F);
    }

    /** 連撃の当たりの時刻(秒。動きの表の hits。1 つ目 = 当たりの始まり)。連撃でない動きは空。2026-11-20: 傷を動きの振りの頂点に合わせる。 */
    private static final java.util.Map<String, float[]> HITS = new java.util.concurrent.ConcurrentHashMap<>();

    public static float[] hits(String name) {
        table();
        float[] h = HITS.get(name);
        return h == null ? new float[0] : h.clone();
    }

    /** 連撃の当たりの、1 つ目からの tick(純関数)。 */
    public static int[] hitTicks(float[] hits) {
        int[] out = new int[hits.length];
        for (int i = 0; i < hits.length; i++) out[i] = Math.max(0, Math.round((hits[i] - hits[0]) / TICK));
        return out;
    }

    /** 動きの種類。 */
    public enum Kind {
        /** 当たり判定を持つ攻撃。 */
        ATTACK,
        /** 弾を撃つ動き。時刻の意味は攻撃と同じで、「当たりの始まり」に撃つ。 */
        SHOT,
        /** スキルと必殺技の動き。時刻の意味は攻撃と同じで、「当たりの始まり」にスキルの効果が出る。 */
        SKILL,
        /** 当たり判定を持たない行動(溜めの構えなど)。再生中は移動と他の行動を止める。 */
        ACTION,
        /** 当たり判定を持たない動き。 */
        STATIC,
        /** 回避(Epic Fight の DodgeAnimation)。再生中はずっと攻撃を避ける。recovery = 動けない時間の終わり。 */
        DODGE,
        /** ガードの受けとパリィ(Epic Fight の GuardAnimation)。recovery = 動けない時間の終わり。 */
        GUARD,
        /** 繰り返す動き(ガードの構えなど)。 */
        LOOP
    }

    /** 表の場所(jar の中)。 */
    public static final String RESOURCE = "/assets/mmmo/animmodels/motions.json";
    /** 1 tick の秒。 */
    public static final float TICK = 0.05F;

    private static volatile Map<String, MotionTiming> table;

    /** 表の全部(名前 → 時刻)。読めなければ空(動きが登録されないだけで、落とさない)。 */
    public static Map<String, MotionTiming> table() {
        Map<String, MotionTiming> t = table;
        if (t == null) {
            t = load();
            table = t;
        }
        return t;
    }

    public static MotionTiming get(String name) {
        return table().get(name);
    }

    private static Map<String, MotionTiming> load() {
        try (InputStream in = MotionTiming.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                Mmmo.LOGGER.error("動きの表 {} が無い。tools/gen_player_motions.py を実行すること", RESOURCE);
                return Map.of();
            }
            return parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (Exception e) {
            Mmmo.LOGGER.error("動きの表 {} を読めない", RESOURCE, e);
            return Map.of();
        }
    }

    /** 表の json を読む(純関数)。形の崩れた行は読み飛ばす。 */
    public static Map<String, MotionTiming> parse(JsonElement root) {
        Map<String, MotionTiming> out = new LinkedHashMap<>();
        if (!root.isJsonObject() || !root.getAsJsonObject().has("motions") || !root.getAsJsonObject().get("motions").isJsonArray()) return Map.of();
        for (JsonElement e : root.getAsJsonObject().getAsJsonArray("motions")) {
            try {
                JsonObject o = e.getAsJsonObject();
                String name = o.get("name").getAsString();
                String kindId = o.get("kind").getAsString();
                Kind kind = "attack".equals(kindId) ? Kind.ATTACK : "shot".equals(kindId) ? Kind.SHOT : "skill".equals(kindId) ? Kind.SKILL : "action".equals(kindId) ? Kind.ACTION
                        : "dodge".equals(kindId) ? Kind.DODGE : "guard".equals(kindId) ? Kind.GUARD : "loop".equals(kindId) ? Kind.LOOP : Kind.STATIC;
                float total = o.get("total").getAsFloat();
                MotionTiming m = new MotionTiming(name, kind, HitGrade.byId(o.get("grade").getAsString()), o.get("transition").getAsFloat(),
                        f(o, "antic"), f(o, "pre_delay"), f(o, "contact"), f(o, "recovery"), total,
                        o.has("source") ? o.get("source").getAsString() : null, o.has("windup_speed") ? Math.max(0.1F, o.get("windup_speed").getAsFloat()) : 1F);
                if ((kind == Kind.ATTACK || kind == Kind.SHOT || kind == Kind.SKILL) && !(0 <= m.antic && m.antic <= m.preDelay && m.preDelay < m.contact && m.contact <= m.recovery && m.recovery <= total)) {
                    Mmmo.LOGGER.error("動きの表: {} の時刻の順が崩れている。読み飛ばした", name);
                    continue;
                }
                out.put(name, m);
                if (o.has("hand")) HANDS.put(name, o.get("hand").getAsString());
                if (o.has("knock")) KNOCKS.put(name, Math.max(0F, o.get("knock").getAsFloat()));
                if (o.has("hits") && o.get("hits").isJsonArray()) {
                    var arr = o.getAsJsonArray("hits");
                    float[] h = new float[arr.size()];
                    for (int i = 0; i < h.length; i++) h[i] = arr.get(i).getAsFloat();
                    HITS.put(name, h);
                }
            } catch (RuntimeException ex) {
                Mmmo.LOGGER.error("動きの表: 形の崩れた行を読み飛ばした: {}", e);
            }
        }
        return Collections.unmodifiableMap(out);
    }

    private static float f(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsFloat() : 0F;
    }

    /** 動ける時刻の、実際の時間(秒。当たりの始まりまでを windupSpeed 倍で流す分だけ早い)。 */
    public float realRecovery() {
        return recovery - preDelay * (1F - 1F / windupSpeed);
    }

    /** 再生の速さの倍率(動きの時間 elapsed の所)。 */
    public float speedAt(float elapsed) {
        return elapsed < preDelay ? windupSpeed : 1F;
    }

    /** 当たりの始まり(動きの頭からの tick)。 */
    public int hitStartTick() {
        return Math.round(preDelay / TICK);
    }

    /** 当たりの終わり(動きの頭からの tick)。 */
    public int hitEndTick() {
        return Math.round(contact / TICK);
    }

    /** 動ける時刻(動きの頭からの tick)。 */
    public int recoveryTick() {
        return Math.round(recovery / TICK);
    }

    /** 動きの長さ(tick)。 */
    public int totalTicks() {
        return Math.round(total / TICK);
    }
}
