package com.mmmo.desaria;

import com.mmmo.playerclass.Stat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * デザリアの孵化と進化の中身を作る(純関数。実行時に AI は使わず、部品の JSON をリソースの中で組み合わせる)。
 * 種 = プレイヤーの ID と形態と行動の集計なので、同じ記録なら何度開いても同じ候補になる。
 * リソースで買う物: 補正のランク(ステータスごと G〜S)、武器の性能、部品(固有スキルとパッシブ。欠点のある物は安い)。
 * 能力が少なく単純なほど補正に回る量が増える(依頼者の資料「単純さ」)。
 */
public final class DesariaGen {

    /** 候補の数。節目(形態 → 能力値の上げ幅 %。依頼者の決定 2026-11-20)。 */
    public static final int CANDIDATES = 3;
    public static final Map<Integer, Integer> MILESTONES = Map.of(3, 10, 5, 15, 7, 20);
    /** 候補の向き: 補正のランク・今の願いのスキル・型を強めるパッシブ・傾向の願いの能力(願いが変わる)・性能。 */
    public static final String RANKS = "ranks", SKILL = "skill", PASSIVE = "passive", ABILITY = "ability", POWER = "power", RULE = "rule", GROW = "grow", BOOST = "boost";
    /** 武器の性能 1 点のリソース。 */
    public static final int POWER_COST = 1;
    /** 行動の集計 → 補正を上げやすいステータス(集計 1 回ぶんの重み)。 */
    private static final Map<String, Map<Stat, Double>> RECORD_STATS = Map.of(
            "hit.sword", Map.of(Stat.STRENGTH, 0.02), "hit.spear", Map.of(Stat.STRENGTH, 0.02), "hit.dagger", Map.of(Stat.DEXTERITY, 0.02),
            "hit.bow", Map.of(Stat.DEXTERITY, 0.02), "hit.staff", Map.of(Stat.INTELLECT, 0.02), "parry", Map.of(Stat.DEFENSE, 0.2),
            "hurt", Map.of(Stat.DEFENSE, 0.03), "dodge", Map.of(Stat.AGILITY, 0.1), "skill", Map.of(Stat.INTELLECT, 0.05), "kill", Map.of(Stat.STRENGTH, 0.01));
    /** 武器の形 → 一撃の型の必殺スキル(元のクラスの必殺技の定義を、デザリアの必殺スキルとして使う)。 */
    private static final Map<String, String> STRIKE = Map.of("sword", "sword_ultimate", "spear", "spear_ultimate", "dagger", "assassin_ultimate",
            "bow", "archer_ultimate", "staff", "starburst");
    private static final Map<String, String> TEMPLATE = Map.of("state", "ult_state", "field", "ult_field", "summon", "ult_summon");

    /**
     * 孵化か進化 1 回の中身。
     *
     * @param wish  選ぶとなる願い
     * @param focus 向き(RANKS・ABILITY・POWER)
     * @param parts 得る部品
     * @param ranks 上がるランク(ステータス → 上がった後のランク)
     * @param power 足す武器の性能の点
     * @param cost  使うリソース
     */
    public record Candidate(String wish, String focus, List<String> parts, Map<String, Integer> ranks, int power, int cost) {}

    /** 孵化の結果。 */
    public record Hatch(String title, String motif, String hidden, Candidate first) {}

    private DesariaGen() {}

    private static Random random(UUID player, long salt) {
        return new Random(player.getMostSignificantBits() ^ Long.rotateLeft(player.getLeastSignificantBits(), 17) ^ salt * 0x9E3779B97F4A7C15L);
    }

    /** 閾値の個体差(1 ± jitter。プレイヤーの ID と何番目の閾値かで決まる)。 */
    public static double factor(UUID player, int index, double jitter) {
        return 1 + jitter * (random(player, 1000 + index).nextDouble() * 2 - 1);
    }

    /** 行動の傾向が一番強い、今の願いと別の願い(どれも 0 点なら種で決める)。 */
    public static String tendency(DesariaData data, Map<String, WishDef> wishes, Random rnd) {
        String best = "";
        double top = 0;
        List<String> others = new ArrayList<>();
        for (Wish w : Wish.values()) {
            WishDef def = wishes.get(w.id());
            if (def == null || w.id().equals(data.wish())) continue;
            others.add(w.id());
            double s = def.score(data.records());
            if (s > top) {
                top = s;
                best = w.id();
            }
        }
        if (!best.isEmpty() || others.isEmpty()) return best;
        return others.get(rnd.nextInt(others.size()));
    }

    /** ステータスの重み(願いの好み + 行動の集計)。 */
    public static Map<Stat, Double> statWeights(Map<String, Long> records, WishDef wish) {
        Map<Stat, Double> w = new TreeMap<>();
        for (Stat s : Stat.values()) w.put(s, 0.05 + (wish == null ? 0 : wish.stats().getOrDefault(s.id(), 0.0)));
        double total = 0;
        Map<Stat, Double> rec = new TreeMap<>();
        for (Map.Entry<String, Map<Stat, Double>> e : RECORD_STATS.entrySet()) {
            long n = records.getOrDefault(e.getKey(), 0L);
            for (Map.Entry<Stat, Double> m : e.getValue().entrySet()) rec.merge(m.getKey(), n * m.getValue(), Double::sum);
        }
        for (double v : rec.values()) total += v;
        if (total > 0) for (Stat s : Stat.values()) w.merge(s, 2.0 * rec.getOrDefault(s, 0.0) / total, Double::sum);
        return w;
    }

    /** 重みの大きい順のステータス(同じなら並びの順)。 */
    private static List<Stat> ordered(Map<Stat, Double> w, Random rnd) {
        List<Stat> out = new ArrayList<>(List.of(Stat.values()));
        // 同じ重みの並びを個体ごとに変える
        Map<Stat, Double> jitter = new TreeMap<>();
        for (Stat s : out) jitter.put(s, w.get(s) * (1 + 0.15 * rnd.nextDouble()));
        out.sort(Comparator.comparingDouble((Stat s) -> -jitter.get(s)));
        return out;
    }

    /** そのランクまでのリソース(-1 = 0)。 */
    private static int rankTotal(List<Integer> rankCost, int rank) {
        return rank < 0 ? 0 : rankCost.get(Math.min(rank, rankCost.size() - 1));
    }

    /** まだ得ていない、その願いの部品(名前の順)。skill = true でスキル、false でパッシブ。 */
    /** その中で、リソースの内に収まる物(欠点のある形は安いので、少ない増え幅でも取れる)。 */
    private static List<String> affordable(List<String> ids, Map<String, PartDef> parts, int budget) {
        List<String> out = new ArrayList<>();
        for (String id : ids) if (parts.get(id) != null && parts.get(id).cost() <= budget) out.add(id);
        return out;
    }

    private static List<String> pool(Map<String, PartDef> parts, String wish, boolean skill, Set<String> have) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, PartDef> e : parts.entrySet()) {
            PartDef p = e.getValue();
            if (p.wish().equals(wish) && p.skill().isEmpty() != skill && !have.contains(e.getKey()) && !sameSkill(parts, have, p)) out.add(e.getKey());
        }
        out.sort(Comparator.naturalOrder());
        return out;
    }

    /** まだ得ていない、その型を強めるパッシブ(名前の順。願いを問わない)。 */
    private static List<String> passivePool(Map<String, PartDef> parts, String form, Set<String> have) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, PartDef> e : parts.entrySet()) {
            PartDef p = e.getValue();
            if (p.skill().isEmpty() && !PartDef.RULE.equals(p.slot()) && form.equals(p.form()) && !have.contains(e.getKey())) out.add(e.getKey());
        }
        out.sort(Comparator.naturalOrder());
        return out;
    }

    /** 同じスキルの別の形(欠点違い)をもう持っているか。 */
    private static boolean sameSkill(Map<String, PartDef> parts, Set<String> have, PartDef p) {
        if (p.skill().isEmpty()) return false;
        String base = baseSkill(p.skill());
        for (String h : have) {
            PartDef q = parts.get(h);
            if (q != null && !q.skill().isEmpty() && baseSkill(q.skill()).equals(base)) return true;
        }
        return false;
    }

    /** スキルの名前から欠点の印を外した物(2026-11-14: _blood・_store・_combo・_range・_recoil・_charges・_gauge。古い _dusk・_last も)。 */
    public static String baseSkill(String skill) {
        for (String tail : List.of("_blood", "_store", "_combo", "_range", "_recoil", "_charges", "_gauge", "_dusk", "_last")) if (skill.endsWith(tail)) return skill.substring(0, skill.length() - tail.length());
        return skill;
    }

    /**
     * リソースを使い切る。required の部品を先に入れ、残りを向きに合わせて補正のランク・武器の性能へ回す。
     *
     * @param ranks 今のランク(ステータス → ランク)
     */
    private static Candidate spend(String wish, String focus, int budget, List<String> required, Map<String, PartDef> parts, Map<String, Integer> ranks,
                                   Map<Stat, Double> weights, List<Integer> rankCost, Random rnd) {
        int left = budget;
        List<String> got = new ArrayList<>();
        for (String id : required) {
            PartDef p = parts.get(id);
            if (p == null || p.cost() > left) continue;
            left -= p.cost();
            got.add(id);
        }
        List<Stat> order = ordered(weights, rnd);
        // 向きごとの重み: ランクの 1 番手・2 番手・武器の性能
        double[] w = switch (focus) {
            case POWER -> new double[] {0.3, 0.1, 1.0};
            case ABILITY, SKILL, PASSIVE, RULE -> new double[] {0.6, 0.4, 0.3};
            default -> new double[] {1.0, 0.45, 0.15};
        };
        Map<String, Integer> now = new TreeMap<>(ranks);
        Map<String, Integer> up = new TreeMap<>();
        int power = 0, maxRank = rankCost.size() - 1;
        while (left > 0) {
            double r = rnd.nextDouble() * (w[0] + w[1] + w[2]);
            int pick = r < w[0] ? 0 : r < w[0] + w[1] ? 1 : 2;
            boolean done = false;
            for (int tries = 0; tries < 3 && !done; tries++, pick = (pick + 1) % 3) {
                if (pick == 2) {
                    if (left >= POWER_COST) {
                        left -= POWER_COST;
                        power++;
                        done = true;
                    }
                    continue;
                }
                Stat s = order.get(pick);
                int cur = now.getOrDefault(s.id(), -1);
                if (cur >= maxRank) continue;
                int delta = rankTotal(rankCost, cur + 1) - rankTotal(rankCost, cur);
                if (delta > left) continue;
                left -= delta;
                now.put(s.id(), cur + 1);
                up.put(s.id(), cur + 1);
                done = true;
            }
            if (!done) break;
        }
        return new Candidate(wish, focus, List.copyOf(got), Map.copyOf(up), power, budget - left);
    }

    /** 孵化(形態 1)。銘・モチーフ名・隠し条件を決める。中身(補正・性能・スキル)は無い(2026-11-19: デザリアの作り直し。主役は Q の決まり破り)。 */
    public static Hatch hatch(DesariaData data, UUID player, int budget, List<Integer> rankCost, Map<String, WishDef> wishes, Map<String, PartDef> parts) {
        Random rnd = random(player, 1);
        WishDef w = wishes.get(data.wish());
        String title = w == null || w.titles().isEmpty() ? "" : w.titles().get(rnd.nextInt(w.titles().size()));
        String motif = w == null || w.motifs().isEmpty() ? "" : w.motifs().get(rnd.nextInt(w.motifs().size()));
        String hidden = w == null || w.hidden().isEmpty() ? "" : w.hidden().get(rnd.nextInt(w.hidden().size()));
        return new Hatch(title, motif, hidden, new Candidate(data.wish(), "", List.of(), Map.of(), 0, 0));
    }

    /**
     * 次の形態の候補(依頼者の決定 2026-11-20)。形態 3・5・7(節目)= 上げる能力値を 5 つから 3 つ(部品 boost_<能力値>_<%>。+10%・15%・20%)、
     * ほかの形態(2・4・6)= 権能を強める向き 3 つ(部品 grow_long・grow_strong・grow_gauge)。契約は消した。
     */
    public static List<Candidate> candidates(DesariaData data, UUID player, int budget, List<Integer> rankCost, Map<String, WishDef> wishes, Map<String, PartDef> parts) {
        List<Candidate> out = new ArrayList<>();
        if (!data.hatched()) return out;
        int next = data.tier() + 1;
        Integer pct = MILESTONES.get(next);
        if (pct != null) {
            List<com.mmmo.playerclass.Stat> stats = new ArrayList<>(List.of(com.mmmo.playerclass.Stat.values()));
            java.util.Collections.shuffle(stats, random(player, 100 + data.tier()));
            for (int i = 0; i < CANDIDATES && i < stats.size(); i++)
                out.add(new Candidate(data.wish(), BOOST, List.of(Breaks.BOOST + stats.get(i).id() + "_" + pct), Map.of(), 0, 0));
        } else {
            for (String way : Breaks.GROWTHS) out.add(new Candidate(data.wish(), GROW, List.of(Breaks.GROW + way), Map.of(), 0, 0));
        }
        return out;
    }

    /** 候補 i に extra の i 番目の部品を足す(足りない候補はそのまま。部品のリソースは数えない: 組み替えの部品は 0)。 */
    public static List<Candidate> withParts(List<Candidate> list, List<String> extra) {
        List<Candidate> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            Candidate c = list.get(i);
            if (i >= extra.size()) {
                out.add(c);
                continue;
            }
            List<String> parts = new ArrayList<>(c.parts());
            parts.add(extra.get(i));
            out.add(new Candidate(c.wish(), c.focus(), List.copyOf(parts), c.ranks(), c.power(), c.cost()));
        }
        return out;
    }

    /** 上級(形態 4)で決まる必殺スキル(願いの型と武器の形から)。 */
    public static String ultimateFor(WishDef wish, String kind) {
        String type = wish == null ? "strike" : wish.ultimate();
        if ("strike".equals(type)) return STRIKE.getOrDefault(kind, "sword_ultimate");
        return TEMPLATE.getOrDefault(type, "ult_state");
    }

    /** 願いが変わった時の新しい銘(新しい願いの候補から。種 = ID と形態)。 */
    public static String retitle(UUID player, int tier, WishDef wish, String current) {
        if (wish == null || wish.titles().isEmpty()) return current;
        return wish.titles().get(random(player, 500 + tier).nextInt(wish.titles().size()));
    }
}
