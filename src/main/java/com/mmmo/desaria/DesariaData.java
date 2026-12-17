package com.mmmo.desaria;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * デザリアの記録(添付データ mmmo:desaria。死んでも残る。譲渡できず失わない)。
 * 版 2(作り直し 2026-11-13): 種(願いを選んだ所)→ 孵化(形態 1)→ 形態 7 まで。形を変える時は VERSION を上げ、古い版からの読み替えを CODEC に足す。
 * 版 1 からは、名前・願い・行動の集計だけを引き継ぎ、種へ戻す(依頼者の了承 2026-11-13: 今の状態は消える)。
 * 版 3: 型 form(Form の名前。"" = まだ選んでいない。版 2 で孵化した人は "" のまま武具として動き、1回だけ選べる)と、出し入れの on。
 * 版 5(2026-11-20): 契約を消したので、得た物から rule_ の部品を外す。
 * 版 4(2026-11-19 デザリアの作り直し ②): 補正のランクと性能の点を消す(0 に)。召喚型は消したので型を空へ(武具として動く)。上級の道(variant の "/" の後ろ)も消す。
 *
 * @param version 保存した時の形の版
 * @param name    プレイヤーが付けた名前("" = 付けていない。銘とモチーフ名で呼ぶ)
 * @param wish    今の願い(Wish の名前。"" = まだ選んでいない)
 * @param tier    形態(0 = 種。孵化で 1、上級は 4〜6、最後の形態は個体別の隠し条件で進む)
 * @param exp     願いを選んでから得た経験値の合計(形態の閾値に使う)
 * @param title   銘(言語ファイルの desaria.mmmo.title.<title>。孵化で決まり、進化の方向で変わることがある)
 * @param motif   モチーフ名(言語ファイルの desaria.mmmo.motif.<motif>。孵化で決まり、変わらない)
 * @param kind    武具の形(クラスの武器のアイテムの名前。sword・staff・spear・dagger・bow。孵化で決まる)
 * @param form    型(Form の名前。孵化の時に本人が選ぶ。"" = まだ選んでいない)
 * @param ranks   補正のランク(ステータスの名前 → 0 = G 〜 7 = S。無い物は補正なし)
 * @param power   武器の性能の点
 * @param picks   孵化と進化で得た物(形態の順)
 * @param ultimate 必殺スキル(data/mmmo/rpg/skills/ の名前。上級(形態 4)で決まる。"" = まだ無い)
 * @param hidden  最後の形態の隠し条件("集計:数:数え始めの値"。孵化で決まり、形態 6 で数え始める)
 * @param arms    武器の出し入れの状態
 * @param records 行動の集計(集計値だけ)
 */
public record DesariaData(int version, String name, String wish, int tier, long exp, String title, String motif, String kind, String form,
                          Map<String, Integer> ranks, int power, List<Pick> picks, String ultimate, String hidden, Arms arms, Map<String, Long> records) {

    public static final int VERSION = 5;
    public static final DesariaData NEW = new DesariaData(VERSION, "", "", 0, 0L, "", "", "", "", Map.of(), 0, List.of(), "", "", Arms.NONE, Map.of());
    /** 集計の種類の上限(壊れたデータへの備え)。 */
    private static final int MAX_RECORDS = 256;

    /**
     * 孵化か進化 1回で得た物。
     *
     * @param tier  その時になった形態
     * @param wish  その時の願い
     * @param parts 得た部品(data/mmmo/rpg/desaria/parts/ の名前)
     * @param ranks その時に上がったランク(ステータス → 上がった後のランク)
     * @param power その時に足した武器の性能の点
     */
    public record Pick(int tier, String wish, List<String> parts, Map<String, Integer> ranks, int power) {
        public static final Codec<Pick> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("tier", 0).forGetter(Pick::tier),
                Codec.STRING.optionalFieldOf("wish", "").forGetter(Pick::wish),
                Codec.STRING.listOf().optionalFieldOf("parts", List.of()).forGetter(Pick::parts),
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("ranks", Map.of()).forGetter(Pick::ranks),
                Codec.INT.optionalFieldOf("power", 0).forGetter(Pick::power)
        ).apply(i, (tier, wish, parts, ranks, power) -> new Pick(tier, wish, parts.stream().map(Pick::renamedPart).toList(), Map.copyOf(ranks), power)));

        /** 古い部品の名前の読み替え(2026-11-14: デザリアの欠点の作り直し。夜だけ → 蓄積、瀕死だけ → 反動)。 */
        public static String renamedPart(String id) {
            if (id.endsWith("_skill_dusk")) return id.substring(0, id.length() - 5) + "_store";
            if (id.endsWith("_skill_last")) return id.substring(0, id.length() - 5) + "_recoil";
            return id;
        }
    }

    /**
     * 武器の出し入れ。
     *
     * @param gen    今の武器の世代(出すたびに 1 つ進む。古い世代の物は持ち物から消える)
     * @param broken 壊れて再生を待つ終わりの時刻(gameTime。0 = 壊れていない)
     * @param on      顕現しているか(武器を使わない型: 鎧装など。武具型は手の武器で決まるので使わない)
     * @param variant 型の中の選んだ物(召喚型: "種類" か "種類/道"。summon/SummonKind.Spec。ほかの型は "")
     */
    public record Arms(int gen, long broken, boolean on, String variant) {
        public static final Arms NONE = new Arms(0, 0L, false, "");
        public static final Codec<Arms> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("gen", 0).forGetter(Arms::gen),
                Codec.LONG.optionalFieldOf("broken", 0L).forGetter(Arms::broken),
                Codec.BOOL.optionalFieldOf("on", false).forGetter(Arms::on),
                Codec.STRING.optionalFieldOf("variant", "").forGetter(Arms::variant)
        ).apply(i, Arms::new));

        public Arms(int gen, long broken) {
            this(gen, broken, false, "");
        }

        public Arms(int gen, long broken, boolean on) {
            this(gen, broken, on, "");
        }

        /** 出し入れの状態だけを変えた写し(選んだ物は残す)。 */
        public Arms with(int gen, long broken, boolean on) {
            return new Arms(gen, broken, on, variant);
        }

        public Arms withVariant(String value) {
            return new Arms(gen, broken, on, value);
        }
    }

    public static final Codec<DesariaData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", 1).forGetter(DesariaData::version),
            Codec.STRING.optionalFieldOf("name", "").forGetter(DesariaData::name),
            Codec.STRING.optionalFieldOf("wish", "").forGetter(DesariaData::wish),
            Codec.INT.optionalFieldOf("tier", 0).forGetter(DesariaData::tier),
            Codec.LONG.optionalFieldOf("exp", 0L).forGetter(DesariaData::exp),
            Codec.STRING.optionalFieldOf("title", "").forGetter(DesariaData::title),
            Codec.STRING.optionalFieldOf("motif", "").forGetter(DesariaData::motif),
            Codec.STRING.optionalFieldOf("kind", "").forGetter(DesariaData::kind),
            Codec.STRING.optionalFieldOf("form", "").forGetter(DesariaData::form),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("ranks", Map.of()).forGetter(DesariaData::ranks),
            Codec.INT.optionalFieldOf("power", 0).forGetter(DesariaData::power),
            Pick.CODEC.listOf().optionalFieldOf("picks", List.of()).forGetter(DesariaData::picks),
            Codec.STRING.optionalFieldOf("ultimate", "").forGetter(DesariaData::ultimate),
            Codec.STRING.optionalFieldOf("hidden", "").forGetter(DesariaData::hidden),
            Arms.CODEC.optionalFieldOf("arms", Arms.NONE).forGetter(DesariaData::arms),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("records", Map.of()).forGetter(DesariaData::records)
    ).apply(i, DesariaData::read));

    private static DesariaData read(int version, String name, String wish, int tier, long exp, String title, String motif, String kind, String form,
                                    Map<String, Integer> ranks, int power, List<Pick> picks, String ultimate, String hidden, Arms arms, Map<String, Long> records) {
        String w = Wish.of(wish) == null ? "" : wish;
        // 版 1(P2c)からは、名前・願い・集計だけを引き継いで種へ戻す
        if (version < 2) return new DesariaData(VERSION, name, w, 0, 0L, "", "", "", "", Map.of(), 0, List.of(), "", "", Arms.NONE, trim(records));
        // 版 5: 契約(rule_)を外す
        List<Pick> pk = picks;
        if (version < 5) {
            List<Pick> kept = new ArrayList<>();
            for (Pick x : picks) kept.add(new Pick(x.tier(), x.wish(), x.parts().stream().filter(id -> !id.startsWith("rule_")).toList(), x.ranks(), x.power()));
            pk = kept;
        }
        // 版 4: 補正と性能を消す・召喚型と上級の道を消す
        boolean old = version < 4;
        Form f = Form.of(form);
        String keepForm = f == null ? "" : form;
        Arms a = arms;
        if (old) {
            String v = arms.variant();
            int slash = v.indexOf('/');
            a = arms.withVariant(f == null ? "" : slash >= 0 ? v.substring(0, slash) : v);
        }
        return new DesariaData(VERSION, name, w, Math.max(0, tier), Math.max(0L, exp), title, motif, kind, keepForm, old ? Map.of() : Map.copyOf(ranks), old ? 0 : Math.max(0, power),
                List.copyOf(pk), ultimate, hidden, a, trim(records));
    }

    private static Map<String, Long> trim(Map<String, Long> records) {
        TreeMap<String, Long> out = new TreeMap<>();
        for (Map.Entry<String, Long> e : records.entrySet()) {
            if (out.size() >= MAX_RECORDS) break;
            if (e.getValue() > 0) out.put(e.getKey(), e.getValue());
        }
        return Map.copyOf(out);
    }

    public boolean hasWish() {
        return !wish.isEmpty();
    }

    /** 孵化したか。 */
    public boolean hatched() {
        return tier > 0;
    }

    public long record(String key) {
        return records.getOrDefault(key, 0L);
    }

    /** そのステータスのランク(-1 = 補正なし)。 */
    public int rank(String stat) {
        return ranks.getOrDefault(stat, -1);
    }

    /** 得た部品の全部(得た順)。 */
    public Set<String> parts() {
        Set<String> out = new LinkedHashSet<>();
        for (Pick p : picks) out.addAll(p.parts());
        return out;
    }

    public boolean picked(String part) {
        return parts().contains(part);
    }

    public DesariaData withName(String value) {
        return new DesariaData(VERSION, value, wish, tier, exp, title, motif, kind, form, ranks, power, picks, ultimate, hidden, arms, records);
    }

    /** 願いを選ぶ(種になる)。 */
    public DesariaData withWish(String value) {
        return new DesariaData(VERSION, name, value, tier, exp, title, motif, kind, form, ranks, power, picks, ultimate, hidden, arms, records);
    }

    public DesariaData withExp(long value) {
        return new DesariaData(VERSION, name, wish, tier, value, title, motif, kind, form, ranks, power, picks, ultimate, hidden, arms, records);
    }

    public DesariaData withArms(Arms value) {
        return new DesariaData(VERSION, name, wish, tier, exp, title, motif, kind, form, ranks, power, picks, ultimate, hidden, value, records);
    }

    public DesariaData withHidden(String value) {
        return new DesariaData(VERSION, name, wish, tier, exp, title, motif, kind, form, ranks, power, picks, ultimate, value, arms, records);
    }

    public DesariaData withTitle(String value) {
        return new DesariaData(VERSION, name, wish, tier, exp, value, motif, kind, form, ranks, power, picks, ultimate, hidden, arms, records);
    }

    /** 型を決める(孵化の時。前の版で孵化した人は 1回だけ)。 */
    public DesariaData withForm(String value) {
        return new DesariaData(VERSION, name, wish, tier, exp, title, motif, kind, value, ranks, power, picks, ultimate, hidden, arms, records);
    }

    /** 型を本人が選んだか。 */
    public boolean formChosen() {
        return Form.of(form) != null;
    }

    /** 孵化する(形態 1。銘・モチーフ・武具の形・型・隠し条件が決まる)。 */
    public DesariaData hatch(String newTitle, String newMotif, String newKind, String newForm, String newHidden, Pick first) {
        DesariaData d = new DesariaData(VERSION, name, wish, 0, exp, newTitle, newMotif, newKind, newForm, Map.of(), 0, List.of(), "", newHidden, arms, records);
        return d.evolved(first, "");
    }

    /** 1 つ上の形態へ(pick の願い・ランク・性能・部品を足す。newUltimate が空でなければ必殺スキルを決める)。 */
    public DesariaData evolved(Pick pick, String newUltimate) {
        List<Pick> next = new ArrayList<>(picks);
        next.add(pick);
        TreeMap<String, Integer> r = new TreeMap<>(ranks);
        pick.ranks().forEach((k, v) -> r.merge(k, v, Math::max));
        String w = pick.wish().isEmpty() ? wish : pick.wish();
        return new DesariaData(VERSION, name, w, pick.tier(), exp, title, motif, kind, form, Map.copyOf(r), power + pick.power(), List.copyOf(next),
                newUltimate.isEmpty() ? ultimate : newUltimate, hidden, arms, records);
    }

    /** 形態を変えずに、得た物を 1 つ足す(決まり破りが生まれた時。2026-11-19)。 */
    public DesariaData withPick(Pick pick) {
        List<Pick> next = new ArrayList<>(picks);
        next.add(pick);
        return new DesariaData(VERSION, name, wish, tier, exp, title, motif, kind, form, ranks, power, List.copyOf(next), ultimate, hidden, arms, records);
    }

    /** 集計を足した写し。 */
    public DesariaData withRecords(Map<String, Long> add) {
        if (add.isEmpty()) return this;
        TreeMap<String, Long> out = new TreeMap<>(records);
        add.forEach((k, v) -> out.merge(k, v, Long::sum));
        return new DesariaData(VERSION, name, wish, tier, exp, title, motif, kind, form, ranks, power, picks, ultimate, hidden, arms, trim(out));
    }
}
