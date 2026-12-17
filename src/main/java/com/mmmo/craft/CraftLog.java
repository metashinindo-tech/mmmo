package com.mmmo.craft;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;

/**
 * 生産の熟練(添付データ mmmo:craft。死んでも残る)。系統ごとの経験の合計だけを持ち、レベルは式で出す。形を変える時は VERSION を上げる。
 * サブジョブ(依頼者の決定 2026-11-14): 選んだ系統(sub)だけ MAX_LEVEL まで伸び、他の系統は OTHER_CAP まで(作れるが熟練は伸びない)。
 * 系統を変えても経験は残る(戻せば元のレベル)。調教は後で。
 *
 * @param exp     系統(CraftLine.id)ごとの経験の合計
 * @param sub     サブジョブの系統(CraftLine.id。"" = まだ選んでいない)
 * @param changes サブジョブを変えた回数(初めて選ぶのは数えない。費用に使う)
 * @param recipes レシピ書で覚えたレシピ(名前。依頼者の指示 2026-11-15)
 */
public record CraftLog(int version, Map<String, Integer> exp, String sub, int changes, java.util.Set<String> recipes) {

    public CraftLog(int version, Map<String, Integer> exp, String sub, int changes) {
        this(version, exp, sub, changes, java.util.Set.of());
    }

    public static final int VERSION = 2;
    public static final CraftLog NEW = new CraftLog(VERSION, Map.of(), "", 0, java.util.Set.of());
    /** サブジョブでない系統のレベルの上限。 */
    public static final int OTHER_CAP = 10;

    /** 熟練のレベルの上限。 */
    public static final int MAX_LEVEL = 50;
    /** レベル L から L+1 への必要な経験 = NEED_BASE + NEED_STEP × L(私の判断の初期値)。 */
    public static final int NEED_BASE = 20, NEED_STEP = 10;
    /** 序盤の上がりやすさ(依頼者の指示 2026-11-23「製作の序盤のレベルの上がりやすさ 3 倍」)。序盤 = Lv10 まで(サブジョブでない系統の上限と同じ。私の判断)。 */
    public static final int EARLY_UNTIL = 10, EARLY_SPEED = 3;
    /** Lv10 からの上がりやすさ(依頼者の指示 2026-11-23「それ以降も上がりやすさ 2 倍」)。 */
    public static final int LATE_SPEED = 2;
    /** 熟練 1 の品質と、1 レベルごとの上がり(Lv50 で 0.984。私の判断の初期値)。 */
    public static final double QUALITY_BASE = 0.2, QUALITY_STEP = 0.016;

    public static final Codec<CraftLog> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(CraftLog::version),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("exp", Map.of()).forGetter(CraftLog::exp),
            Codec.STRING.optionalFieldOf("sub", "").forGetter(CraftLog::sub),
            Codec.INT.optionalFieldOf("changes", 0).forGetter(CraftLog::changes),
            Codec.STRING.listOf().xmap(l -> (java.util.Set<String>) java.util.Set.copyOf(l), s -> java.util.List.copyOf(new java.util.TreeSet<>(s)))
                    .optionalFieldOf("recipes", java.util.Set.of()).forGetter(CraftLog::recipes)
    ).apply(i, (v, exp, sub, ch, rec) -> new CraftLog(VERSION, Map.copyOf(exp), sub, ch, rec)));

    /** レシピ書で覚えたか。 */
    public boolean knows(String recipe) {
        return recipes.contains(recipe);
    }

    /** レシピを覚える。 */
    public CraftLog learn(String recipe) {
        java.util.Set<String> next = new java.util.HashSet<>(recipes);
        next.add(recipe);
        return new CraftLog(VERSION, exp, sub, changes, java.util.Set.copyOf(next));
    }

    public int expOf(CraftLine line) {
        return exp.getOrDefault(line.id(), 0);
    }

    /** その系統のレベルの上限(サブジョブなら MAX_LEVEL)。 */
    public int capOf(CraftLine line) {
        return line.id().equals(sub) ? MAX_LEVEL : OTHER_CAP;
    }

    /** 効いているレベル(上限で切る。上限より先の経験は残っていても効かない)。 */
    public int levelOf(CraftLine line) {
        return Math.min(level(expOf(line)), capOf(line));
    }

    /** 経験を足す(上限のレベルに届いた所で止まる)。 */
    public CraftLog plus(CraftLine line, int amount) {
        long now = expOf(line), top = Math.max(now, total(capOf(line)));
        Map<String, Integer> next = new HashMap<>(exp);
        next.put(line.id(), (int) Math.max(0, Math.min(Math.min(Integer.MAX_VALUE, top), now + Math.max(0, amount))));
        return new CraftLog(VERSION, Map.copyOf(next), sub, changes, recipes);
    }

    /** サブジョブを決める(前に選んでいれば変えた回数を数える)。 */
    public CraftLog withSub(CraftLine line) {
        return new CraftLog(VERSION, exp, line.id(), sub.isEmpty() || sub.equals(line.id()) ? changes : changes + 1, recipes);
    }

    /** レベル L に届く経験の合計。 */
    public static long total(int level) {
        long t = 0;
        for (int l = 1; l < Math.min(level, MAX_LEVEL); l++) t += need(l);
        return t;
    }

    // ---- 純関数

    /** L から L+1 への必要な経験。 */
    public static int need(int level) {
        int base = NEED_BASE + NEED_STEP * level;
        // 上がりやすさ: 序盤(Lv1〜EARLY_UNTIL)は EARLY_SPEED 倍、それ以降は LATE_SPEED 倍 = 必要な経験を 1/倍率(切り上げ)
        int speed = level < EARLY_UNTIL ? EARLY_SPEED : LATE_SPEED;
        return (base + speed - 1) / speed;
    }

    /** 経験の合計からレベル(1〜MAX_LEVEL)。 */
    public static int level(int total) {
        int level = 1;
        long left = total;
        while (level < MAX_LEVEL && left >= need(level)) {
            left -= need(level);
            level++;
        }
        return level;
    }

    /** 今のレベルの中で貯めた経験(上限なら 0)。 */
    public static int into(int total) {
        int level = 1;
        long left = total;
        while (level < MAX_LEVEL && left >= need(level)) {
            left -= need(level);
            level++;
        }
        return level >= MAX_LEVEL ? 0 : (int) left;
    }

    /** 熟練のレベルから、自分で作る時の品質(0〜1)。 */
    public static double quality(int level) {
        return Math.min(1.0, QUALITY_BASE + QUALITY_STEP * (Math.max(1, level) - 1));
    }
}
