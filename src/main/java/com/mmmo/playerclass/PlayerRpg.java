package com.mmmo.playerclass;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * プレイヤーの RPG の記録(保存する物)。変えない値の入れ物で、変える時は新しい物を作って付け直す(Progression)。
 * 形を変える時は VERSION を上げ、古い版からの読み替えを CODEC に足す。
 * 版 2: 振り分けた点(stats)と振り直しの回数(respecs)を追加。版 1 の記録は 0 点・0 回として読む(点は全部未振りで残る)。
 * 版 3(P2b): 上級職(job)と、スキルブックで覚えたスキル(learned)を追加。古い記録は上級職なし・覚えたスキルなしとして読む。クラス swordsman(剣士)は knight(騎士)へ読み替える(依頼者の決定 2026-11-12: 剣の実装は騎士が引き継ぐ)。
 *
 * @param version 保存した時の形の版
 * @param classId クラス(data/mmmo/rpg/classes/ の名前)。未選択は ""
 * @param level   レベル(1〜上限)
 * @param exp     今のレベルで貯めた経験値(次のレベルに必要な量より小さい)
 * @param stats   振り分けた点(Stat の並び。長さは Stat の数)
 * @param respecs 振り直した回数(初回は無料)
 * @param job     上級職(data/mmmo/rpg/jobs/ の名前)。なしは ""。クラスを変えると消える
 * @param learned スキルブックで覚えたスキル(data/mmmo/rpg/skills/ の名前。覚えた順)。クラスを変えても残る
 * @param equipped 枠のスキルの並び(スキル編集の頁で選ぶ。"" = 空き)。前から JobDef.SLOTS 個が枠 1〜4、後ろは枠に入っていない物(覚えた順)
 * 版 4(P4。依頼者の指示 2026-11-13: スキル編集): equipped を追加。版 3 までの記録は、覚えた順をそのまま入れる(今までの枠と同じ)。
 * 版 5(依頼者の指示 2026-11-22: 固有スキルも付け外しできる): equipped は 4 つの枠すべて。版 4 までは固有スキルを前に足して読み替える(今までの枠と同じ並び)。
 */
public record PlayerRpg(int version, String classId, int level, long exp, List<Integer> stats, int respecs, String job, List<String> learned, List<String> equipped) {

    /** 今の形の版。 */
    public static final int VERSION = 5;

    /** 覚えた順をそのまま枠へ入れる記録(版 3 までの形)。 */
    public PlayerRpg(int version, String classId, int level, long exp, List<Integer> stats, int respecs, String job, List<String> learned) {
        this(version, classId, level, exp, stats, respecs, job, learned, learned);
    }
    /** 振り分けなし。 */
    public static final List<Integer> NO_STATS = Collections.nCopies(Stat.values().length, 0);
    /** 新規プレイヤー。 */
    public static final PlayerRpg NEW = new PlayerRpg(VERSION, "", 1, 0L, NO_STATS, 0, "", List.of(), List.of());

    public static final Codec<PlayerRpg> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", VERSION).forGetter(PlayerRpg::version),
            Codec.STRING.optionalFieldOf("class", "").forGetter(PlayerRpg::classId),
            Codec.INT.optionalFieldOf("level", 1).forGetter(PlayerRpg::level),
            Codec.LONG.optionalFieldOf("exp", 0L).forGetter(PlayerRpg::exp),
            Codec.INT.listOf().optionalFieldOf("stats", NO_STATS).forGetter(PlayerRpg::stats),
            Codec.INT.optionalFieldOf("respecs", 0).forGetter(PlayerRpg::respecs),
            Codec.STRING.optionalFieldOf("job", "").forGetter(PlayerRpg::job),
            Codec.STRING.listOf().optionalFieldOf("learned", List.of()).forGetter(PlayerRpg::learned),
            // 枠の並びは空でも必ず書く(版の項目は既定値の時に書かれないので、版 3 までの記録は「枠の並びが無い」で見分ける)
            Codec.STRING.listOf().optionalFieldOf("equipped").forGetter(r -> java.util.Optional.of(r.equipped())),
            // 版 5 の印(必ず書く。版の項目は既定値の時に書かれないので、版 4 の記録は「この印が無い」で見分ける)
            Codec.BOOL.optionalFieldOf("all_slots").forGetter(r -> java.util.Optional.of(true))
    ).apply(i, (version, classId, level, exp, stats, respecs, job, learned, equipped, allSlots) -> {
        List<String> known = List.copyOf(new java.util.LinkedHashSet<>(learned.stream().map(PlayerRpg::renamedSkill).filter(s -> !s.isEmpty()).toList()));
        String cls = renamed(classId);
        List<String> eq = equipped.isEmpty() || version < 4 ? known : equipped.get().stream().map(PlayerRpg::renamedSkill).toList();
        if (allSlots.isEmpty()) {
            // 版 4 まで: 枠の並びは固有スキルの後ろの空いた枠だけ → 固有スキルを前に足す
            List<String> moved = new ArrayList<>(JobDef.fixed(ClassDefs.of(cls), JobDefs.of(job)));
            moved.addAll(eq);
            eq = moved;
        }
        // 読む時は重なりだけ直す(固有スキルはデータで決まるので、読む時には覚えていない物を消さない。使う時に JobDef.skills が見る)
        return new PlayerRpg(VERSION, cls, Math.max(1, level), Math.max(0L, exp), fix(stats), Math.max(0, respecs), job, known, dedupe(eq));
    }));

    /** 重なりを空きにする。 */
    static List<String> dedupe(List<String> equipped) {
        List<String> out = new ArrayList<>();
        for (String s : equipped) out.add(!s.isEmpty() && !out.contains(s) ? s : "");
        return List.copyOf(out);
    }

    /** 枠の並びから、使えない(覚えていない・固有でない)スキルと重なりを空きにする。 */
    static List<String> cleanEquipped(List<String> equipped, List<String> available) {
        List<String> out = new ArrayList<>();
        for (String s : equipped) out.add(!s.isEmpty() && available.contains(s) && !out.contains(s) ? s : "");
        return List.copyOf(out);
    }

    /** 枠に入れられるスキル: 覚えたスキルと固有スキル。 */
    public List<String> available() {
        List<String> out = new ArrayList<>(JobDef.fixed(ClassDefs.of(classId), JobDefs.of(job)));
        for (String s : learned) if (!out.contains(s)) out.add(s);
        return out;
    }

    /** 固有スキル。 */
    public List<String> uniques() {
        return JobDef.fixed(ClassDefs.of(classId), JobDefs.of(job));
    }

    /** 消したデザリアのスキルの頭(2026-11-19: デザリアの作り直しでデザリアのスキルは全部消した)。 */
    public static final String DESARIA_SKILL_PREFIX = "desaria_";

    /** 古いスキルの名前の読み替え("" = 消す)。2026-11-19: デザリアのスキルは全部消す。 */
    public static String renamedSkill(String id) {
        if (id.startsWith(DESARIA_SKILL_PREFIX)) return "";
        return id;
    }

    /** 古いクラスの名前の読み替え(版 3: swordsman → knight)。 */
    static String renamed(String classId) {
        return "swordsman".equals(classId) ? ClassDefs.KNIGHT : classId;
    }

    /** 長さを Stat の数に揃え、負の値を 0 にする。 */
    private static List<Integer> fix(List<Integer> stats) {
        int n = Stat.values().length;
        List<Integer> out = new ArrayList<>(n);
        for (int k = 0; k < n; k++) out.add(k < stats.size() ? Math.max(0, stats.get(k)) : 0);
        return List.copyOf(out);
    }

    public boolean hasClass() {
        return !classId.isEmpty();
    }

    /** そのステータスへ振り分けた点。 */
    public int stat(Stat s) {
        return s.ordinal() < stats.size() ? stats.get(s.ordinal()) : 0;
    }

    /** 振り分けた点の合計。 */
    public int spent() {
        int sum = 0;
        for (int v : stats) sum += v;
        return sum;
    }

    /** クラスを変えた記録。違うクラスへ変えると上級職は消える。 */
    public PlayerRpg withClass(String id) {
        String nextJob = id.equals(classId) ? job : "";
        List<String> eq = JobDef.swapUniques(equipped, uniques(), JobDef.fixed(ClassDefs.of(id), JobDefs.of(nextJob)));
        return new PlayerRpg(VERSION, id, level, exp, stats, respecs, nextJob, learned, eq);
    }

    /** 上級職を変えた記録("" = なし)。 */
    public PlayerRpg withJob(String jobId) {
        List<String> eq = JobDef.swapUniques(equipped, uniques(), JobDef.fixed(ClassDefs.of(classId), JobDefs.of(jobId)));
        return new PlayerRpg(VERSION, classId, level, exp, stats, respecs, jobId, learned, eq);
    }

    /** スキルを覚えた記録(もう覚えていれば同じ物)。枠の並びの最初の空きへ入れる(空きが無ければ後ろ。後ろは枠に入らない)。 */
    public PlayerRpg withLearned(String skillId) {
        if (learned.contains(skillId)) return this;
        List<String> next = new ArrayList<>(learned);
        next.add(skillId);
        List<String> eq = new ArrayList<>(equipped);
        int hole = eq.indexOf("");
        if (hole >= 0) eq.set(hole, skillId);
        else eq.add(skillId);
        return new PlayerRpg(VERSION, classId, level, exp, stats, respecs, job, List.copyOf(next), List.copyOf(eq));
    }

    /** 枠の並びを変えた記録(覚えていない物と重なりは空き)。 */
    public PlayerRpg withEquipped(List<String> next) {
        return new PlayerRpg(VERSION, classId, level, exp, stats, respecs, job, learned, cleanEquipped(next, available()));
    }

    /** スキルを忘れた記録(覚えた物と枠の並びから消す。枠は空きになる)。 */
    public PlayerRpg withoutLearned(String skillId) {
        if (!learned.contains(skillId)) return this;
        List<String> next = new ArrayList<>(learned);
        next.remove(skillId);
        List<String> eq = new ArrayList<>(equipped);
        eq.replaceAll(s -> s.equals(skillId) ? "" : s);
        return new PlayerRpg(VERSION, classId, level, exp, stats, respecs, job, List.copyOf(next), List.copyOf(eq));
    }

    public PlayerRpg with(int newLevel, long newExp) {
        return new PlayerRpg(VERSION, classId, newLevel, newExp, stats, respecs, job, learned, equipped);
    }

    /** ステータスへ amount 点を足した記録。 */
    public PlayerRpg withStat(Stat s, int amount) {
        List<Integer> next = new ArrayList<>(fix(stats));
        next.set(s.ordinal(), Math.max(0, next.get(s.ordinal()) + amount));
        return new PlayerRpg(VERSION, classId, level, exp, List.copyOf(next), respecs, job, learned, equipped);
    }

    /** 振り分けを全部戻した記録。counted なら振り直しの回数に数える。 */
    public PlayerRpg withoutStats(boolean counted) {
        return new PlayerRpg(VERSION, classId, level, exp, NO_STATS, respecs + (counted ? 1 : 0), job, learned, equipped);
    }
}
