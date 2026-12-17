package com.mmmo.craft;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.GearData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * 生産盤の決まり(Wynncraft 式。依頼者の指示 2026-11-15「製作をほとんどウィンクラフトと同じ仕様に」。前の 3×3 の盤は置き換え)。
 * 盤は 3×3 の 9 マス(依頼者の指示 2026-11-23。前の「素材 1 + 材料 縦 3 × 横 2 + 2 つ目の素材」は置き換え): メインの素材 1・サブの素材 1・補助と触媒 7 まで、置く場所は自由。
 * <ul>
 *   <li>メイン = レシピの種類の主の素材を count 個。サブ = 2 つ目の種類の主の素材を 1 個。★1〜3 は素材の段: 強さと経験が上がる</li>
 *   <li>残りのマス = 材料。補助 = 追加効果の行(装備)か効き目(薬・料理)を 1 つ足す。
 *       触媒 = 決まった向き(pos)の材料の効き目を (mult − 1) だけ増減する(触媒どうしには掛からない)</li>
 *   <li>材料を足すほど、装備は耐久の減りが速く、薬と料理は効く時間が短くなる(cost の合計)</li>
 *   <li>値は作るたびにばらつく(材料の行は ±ING_ROLL、主の個体差は★の中心 ±MAIN_SPREAD)。見込みは真ん中の値</li>
 * </ul>
 */
public final class CraftPlan {

    public static final int SIZE = 9, ROWS = 3, COLS = 3, MAX_ING = 7;
    /** 前の盤の形(枠 0 = 素材、1〜6 = 材料 縦 3 × 横 2)。テストと legacyGrid だけで使う。 */
    public static final int LEGACY_SIZE = 7, MAIN = 0;

    /** 材料の行の個体差(±20%。落とし物の基準表と同じ幅)。 */
    public static final double ING_ROLL = 0.2;
    /** 主の個体差の幅(±20%)と、作るたびのばらつき(★で決まる中心から ±10%)。 */
    public static final double QUALITY_SPREAD = 0.2, MAIN_SPREAD = 0.1;
    /** 作った装備の追加効果の行の倍率の上限(×2)と下限(×0.5)。 */
    public static final double LINE_MAX = 1 + Baseline.AFFIX_ROLL_MAX, LINE_MIN = 1 + Baseline.AFFIX_ROLL_MIN;
    /** 材料が削る量(耐久・効く時間の割合): 補助 1 つ、触媒は COST_CATALYST + 強める分 × COST_PER_MULT − 品質。合計の上限 COST_MAX。私の判断の初期値。 */
    public static final double COST_SUPPLEMENT = 0.08, COST_CATALYST = 0.05, COST_PER_MULT = 0.25, COST_MAX = 0.9;
    /** ★ごとの品質(上がり幅・主の個体差・薬の回復量に効く)と、熟練の経験の倍率(品質は私の判断の初期値。経験は Wynncraft と同じ)。 */
    public static final double[] TIER_QUALITY = {0.5, 0.75, 1.0}, TIER_EXP = {1.0, 2.0, 4.0};   // 熟練の経験は Wynncraft と同じ ★1:★2:★3 = 1:2:4(依頼者の決定 2026-11-15)
    /** 熟練の経験: 材料 1 つごとに +EXP_PER_ING 倍(Wynncraft は材料で大きく増える)。 */
    public static final double EXP_PER_ING = 0.5;
    /** 回復薬・マナ薬の回復量(最大の割合)と、品質による幅(0.8〜1.2 倍)。私の判断の初期値。 */
    public static final double POTION_POWER = 0.30, POTION_SPREAD = 0.2;
    /** 薬・料理の効き目の大きさ = カードの行の値(A の時)× 倍率 × レベルの伸び。料理は長く強い。私の判断の初期値。 */
    public static final double MEAL_SCALE = 2.0, POTION_SCALE = 1.0;
    /** 効き目の長さ: 料理 30 分、薬 1 分、霊薬 5 分(材料が削った分だけ短い。下限 MIN_DURATION)。 */
    public static final int MEAL_TICKS = 20 * 1800, POTION_TICKS = 20 * 60, ELIXIR_TICKS = 20 * 300;
    /** 霊薬(能力を上げる薬)の効き目の大きさ。私の判断の初期値。 */
    public static final double ELIXIR_SCALE = 1.5;
    public static final double MIN_DURATION = 0.2;
    /** 嗜好品の料理の効き目(食事の MEAL_SCALE の代わり。小さめ。私の判断の初期値)。 */
    public static final double TREAT_SCALE = 1.0;
    /** 効き目のレベルの伸び = BASE + STEP × レベル(Lv10 で 1 倍)。上限 LEVEL_MAX 倍。 */
    public static final double LEVEL_BASE = 0.6, LEVEL_STEP = 0.04, LEVEL_MAX = 2.0;

    private CraftPlan() {}

    public enum Problem {
        OK, NO_MAIN, WRONG_MAIN, WRONG_SLOT, LACKING, NO_STATION, LEVEL, NO_SECOND, WRONG_SECOND, WRONG_CRAFT, SKILL;

        public String key() {
            return "mmmo.craft.problem." + name().toLowerCase();
        }
    }

    /**
     * 行 1 つ(kind = AffixType か CardStat、mult = 効き目の倍率。同じ種類の材料が複数なら足し合わせる)。
     * level = 材料のレベル(装備の行の値はこのレベルで頭打ち。0 = 頭打ちなし)。
     */
    public record Line<T>(T kind, double mult, int level) {
        public Line(T kind, double mult) {
            this(kind, mult, 0);
        }
    }

    /** 行の値の下限(これより小さい行は付けない。材料のレベルで小さくなった行を床で持ち上げない)。 */
    public static final double LINE_FLOOR = 0.05;

    /**
     * 割合の行の、材料のレベルでの伸び(Wynncraft の材料の割合の行の真ん中 ≈ 2% + 0.2% × レベル を、並の 1 行 8% で割った物。
     * Wynncraft の Crafting Ingredients の表から私が当てはめた。2026-11-16)。本作の装備の割合の行はレベルで伸びないので、材料だけ伸ばす。
     */
    public static final double PCT_LEVEL_BASE = 2.0, PCT_LEVEL_STEP = 0.2, PCT_REF = 8.0;

    public static double pctLevel(int level) {
        return (PCT_LEVEL_BASE + PCT_LEVEL_STEP * level) / PCT_REF;
    }

    /** 割合の行で、材料のレベルの伸びを掛ける種類(会心倍率は倍率なので掛けない)。 */
    public static boolean pctGrows(AffixType type) {
        return type.scale() == AffixType.Scale.PCT && type != AffixType.CRIT_DAMAGE;
    }

    /** 材料のレベルの行を、装備のレベルの並の 1 行で数えた倍率(割合は材料のレベルだけで決まる。ほかは装備の方が高いと 1 未満)。 */
    public static double levelRatio(BaselineData d, AffixType type, int lineLevel, int gearLevel) {
        if (lineLevel <= 0) return 1;
        if (pctGrows(type)) return pctLevel(lineLevel);
        if (lineLevel >= gearLevel) return 1;
        return unit(d, type, lineLevel) / unit(d, type, gearLevel);
    }

    /** 材料の 1 行の値の幅(材料のレベルの装備に入れた時。符号つき。画面の表示用)。 */
    public static double[] lineRange(BaselineData d, AffixType type, double weight, int level) {
        double w = Math.abs(weight) * levelRatio(d, type, level, level), sign = weight < 0 ? -1 : 1;
        double lo = com.mmmo.loot.Gear.affixValue(d, type, level, w * (1 - ING_ROLL) - 1), hi = com.mmmo.loot.Gear.affixValue(d, type, level, Math.min(LINE_MAX, w * (1 + ING_ROLL)) - 1);
        return new double[] {sign * lo, sign * hi};
    }

    private static double unit(BaselineData d, AffixType type, int level) {
        double v = type.scale() == AffixType.Scale.STAT ? Baseline.affixStat(d, level, 0) : com.mmmo.loot.Gear.affixValue(d, type, level, 0);
        return v > 0 ? v : 1;
    }

    /**
     * 盤を読んだ結果。
     *
     * @param tier    素材の★(1〜3)
     * @param affixes 装備の行(材料ごと。まとめる前)
     * @param buffs   薬・料理の効き目(材料ごと。料理のレシピの効き目は倍率 1 で先頭)
     * @param cost    材料が削る耐久・効く時間の割合(0〜COST_MAX)
     * @param uses    素材と材料の使う数(素材は★を問わず数える。★は tier)
     */
    public record Plan(Problem problem, int levelMin, int levelMax, int tier, List<Line<AffixType>> affixes, List<Line<CardStat>> buffs, double cost,
                       int ingredients, Map<ResourceLocation, Integer> uses, double bonus,
                       @Nullable ResourceLocation main, @Nullable ResourceLocation second, int tier2) {
        static Plan fail(Problem p) {
            return new Plan(p, 1, 1, 1, List.of(), List.of(), 0, 0, Map.of(), 0, null, null, 1);
        }

        public boolean ok() {
            return problem == Problem.OK;
        }

        /** 装備の行の種類の数。 */
        public int lineKinds() {
            return merge(affixes, null).size();
        }
    }

    /** 枠の役目(枠 0 = 素材、他 = 材料。材料の枠には補助も触媒も置ける)。 */
    public static boolean mainSlot(int slot) {
        return slot == MAIN;
    }

    /**
     * 2 つ目の素材(Wynncraft と同じく、どの生産も素材 2 種類。依頼者の指示 2026-11-16)。系統と 1 つ目の素材の種類 → 2 つ目の種類。
     * Wynncraft の組み合わせ(武器 = 延べ棒 + 木、防具 = 延べ棒 + 紙、木工 = 木 + 糸、細工 = 宝石 + 油、料理 = 穀物 + 油)を本作の素材の種類へ当てた
     * (紙 → 木、糸 → 草、油 → 魚。私の判断の初期値)。レシピの JSON の group2 があればそちら。
     */
    public static String secondGroup(RecipeDef r) {
        if (r.group2().isPresent()) return r.group2().get();
        return switch (r.group()) {
            case "metal" -> "wood";
            case "wood" -> "herb";
            case "fish" -> "herb";
            case "meat" -> "herb";   // 肉 + 香草(依頼者の指摘 2026-11-27「肉の副素材に魚が要るのはおかしい」)
            default -> "fish";
        };
    }

    /** 2 つ目の素材を使う数。 */
    public static final int SECOND_COUNT = 1;

    /** 素材の★の倍率を、使う数で重みを付けて平均した上がり幅(Wynncraft: (段1 × 数1 + 段2 × 数2) / 数の合計)。 */
    public static double mainBonus(int tier, int count, int tier2, int count2) {
        double total = count + count2;
        return ((1 + mainBonus(tier)) * count + (1 + mainBonus(tier2)) * count2) / total - 1;
    }

    static int row(int slot) {
        return slot / COLS;
    }

    static int col(int slot) {
        return slot % COLS;
    }

    /** 前の盤(枠 0 = 素材、1〜6 = 材料 縦 3 × 横 2)+ 2 つ目の素材を 3×3 へ並べる: 材料は左 2 列にそのまま、メインは右上、サブは右の真ん中。 */
    public static List<ResourceLocation> legacyGrid(List<ResourceLocation> old, @Nullable ResourceLocation second) {
        List<ResourceLocation> out = new ArrayList<>(Collections.nCopies(SIZE, (ResourceLocation) null));
        out.set(2, at(old, MAIN));
        out.set(5, second);
        for (int k = 1; k < LEGACY_SIZE; k++) out.set(((k - 1) / 2) * COLS + (k - 1) % 2, at(old, k));
        return out;
    }

    /** legacyGrid の★(メイン tier・サブ tier2、他は 0)。 */
    public static List<Integer> legacyTiers(int tier, int tier2) {
        List<Integer> out = new ArrayList<>(Collections.nCopies(SIZE, 0));
        out.set(2, tier);
        out.set(5, tier2);
        return out;
    }

    /** 触媒の向き(Wynncraft の位置の効き目): from の触媒が to の材料に掛かるか。 */
    public static boolean affects(String pos, int from, int to) {
        if (from == to || from < 0 || to < 0) return false;
        int dr = row(to) - row(from), dc = col(to) - col(from);
        return switch (pos) {
            case MaterialDef.LEFT -> dr == 0 && dc < 0;
            case MaterialDef.RIGHT -> dr == 0 && dc > 0;
            case MaterialDef.ABOVE -> dc == 0 && dr < 0;
            case MaterialDef.UNDER -> dc == 0 && dr > 0;
            case MaterialDef.NOT_TOUCHING -> Math.abs(dr) + Math.abs(dc) > 1;
            default -> Math.abs(dr) + Math.abs(dc) == 1;   // touching
        };
    }

    /** 材料 1 つが削る量。 */
    public static double cost(MaterialDef m) {
        if (m.role() == MaterialDef.Role.SUPPLEMENT) return m.wear() >= 0 ? m.wear() : COST_SUPPLEMENT;
        if (m.role() == MaterialDef.Role.CATALYST) return COST_CATALYST + Math.max(0, m.mult() - 1) * COST_PER_MULT - m.quality();
        return 0;
    }

    /** 前の盤の形で読む(テスト用。legacyGrid へ並べ替える)。 */
    public static Plan of(RecipeDef recipe, List<ResourceLocation> board, int tier, Function<ResourceLocation, MaterialDef> defs) {
        return of(recipe, board, tier, null, 1, defs);
    }

    /** 前の盤の形で読む(テスト用)。second = 2 つ目の素材、tier2 = その★。 */
    public static Plan of(RecipeDef recipe, List<ResourceLocation> board, int tier, @Nullable ResourceLocation second, int tier2, Function<ResourceLocation, MaterialDef> defs) {
        return grid(recipe, legacyGrid(board, second), legacyTiers(tier, tier2), defs);
    }

    /**
     * 盤を読む(3×3。メインとサブは種類で見分ける: レシピの種類の主の素材 = メイン、2 つ目の種類の主の素材 = サブ)。
     *
     * @param cells 9 マスの ID(左上から右へ、上から下へ。空き = null)
     * @param tiers 9 マスの★(主の素材の時だけ使う)
     */
    public static Plan grid(RecipeDef recipe, List<ResourceLocation> cells, List<Integer> tiers, Function<ResourceLocation, MaterialDef> defs) {
        if (cells.size() != SIZE) return Plan.fail(Problem.WRONG_SLOT);
        MaterialDef[] m = new MaterialDef[SIZE];
        int mainAt = -1, secondAt = -1, ingredients = 0;
        String g2 = secondGroup(recipe);
        for (int k = 0; k < SIZE; k++) {
            ResourceLocation id = cells.get(k);
            if (id == null) continue;
            MaterialDef d = defs.apply(id);
            if (d == null) return Plan.fail(Problem.WRONG_SLOT);
            m[k] = d;
            if (d.role() != MaterialDef.Role.MAIN) {
                ingredients++;
                continue;
            }
            if (mainAt < 0 && d.group().equals(recipe.group()) && (recipe.material().isEmpty() || recipe.material().get().equals(id))) mainAt = k;
            else if (secondAt < 0 && d.group().equals(g2)) secondAt = k;
            else return Plan.fail(mainAt < 0 ? Problem.WRONG_MAIN : secondAt < 0 ? Problem.WRONG_SECOND : Problem.WRONG_SLOT);
        }
        if (mainAt < 0) return Plan.fail(secondAt >= 0 ? Problem.WRONG_MAIN : Problem.NO_MAIN);
        MaterialDef main = m[mainAt];
        // 補助・触媒のレベルは問わない(依頼者の指示 2026-11-27。前は材料のレベルがレシピの上より高いと使えなかった)
        // 材料を使える生産(Wynncraft と同じく材料ごとに決まっている。空 = どれでも。2026-11-16)
        String cat = category(recipe);
        for (int k = 0; k < SIZE; k++) if (ing(m[k]) && !m[k].crafts().isEmpty() && !m[k].crafts().contains(cat)) return Plan.fail(Problem.WRONG_CRAFT);
        // 2 つ目の素材: 種類が合い、レシピのレベルより高くない(Wynncraft の素材も同じ)。
        // 低すぎてもいけない = 主の素材と同じレベルの帯か上(依頼者の指示 2026-12-13「製作は最初の地域で釣った魚でいい」→ 全部の副素材を同じ地域以上に)
        if (secondAt < 0) return Plan.fail(Problem.NO_SECOND);
        if (m[secondAt].levelMin() > main.levelMax() || m[secondAt].levelMax() <= main.levelMin()) return Plan.fail(Problem.WRONG_SECOND);
        if (ingredients > MAX_ING) return Plan.fail(Problem.WRONG_SLOT);
        Map<ResourceLocation, Integer> uses = new LinkedHashMap<>();
        uses.merge(cells.get(mainAt), recipe.count(), Integer::sum);
        for (int k = 0; k < SIZE; k++) if (ing(m[k])) uses.merge(cells.get(k), 1, Integer::sum);
        uses.merge(cells.get(secondAt), SECOND_COUNT, Integer::sum);
        // 効き目(触媒の向きの分を足す。触媒どうしには掛からない)
        double[] eff = new double[SIZE];
        java.util.Arrays.fill(eff, 1.0);
        double cost = 0;
        for (int c = 0; c < SIZE; c++) {
            if (!ing(m[c])) continue;
            cost += cost(m[c]);
            if (m[c].role() != MaterialDef.Role.CATALYST) continue;
            for (int k = 0; k < SIZE; k++) if (m[k] != null && m[k].role() == MaterialDef.Role.SUPPLEMENT && affects(m[c].pos(), c, k)) eff[k] += m[c].mult() - 1;
        }
        List<Line<AffixType>> affixes = new ArrayList<>();
        List<Line<CardStat>> buffs = new ArrayList<>();
        if ((recipe.kind() == RecipeDef.Kind.MEAL || recipe.kind() == RecipeDef.Kind.ELIXIR) && recipe.buff().isPresent()) buffs.add(new Line<>(recipe.buff().get(), 1.0));
        for (int k = 0; k < SIZE; k++) {
            if (!ing(m[k])) continue;
            // 装備: 補助の行は効き目を掛ける。触媒の行(小さい 1 行)は効き目が掛からない(Wynncraft 式。2026-11-16)
            if (recipe.kind() == RecipeDef.Kind.GEAR) {
                for (Map.Entry<AffixType, Double> e : m[k].lines().entrySet()) affixes.add(new Line<>(e.getKey(), e.getValue() * eff[k], m[k].level()));
                continue;
            }
            if (m[k].role() != MaterialDef.Role.SUPPLEMENT) continue;
            if (m[k].buff().isPresent() && boonable(m[k].buff().get())) {
                buffs.add(new Line<>(m[k].buff().get(), eff[k]));
            }
        }
        int tier = Mth.clamp(tierAt(tiers, mainAt), 1, 3), tier2 = Mth.clamp(tierAt(tiers, secondAt), 1, 3);
        return new Plan(Problem.OK, main.levelMin(), main.levelMax(), tier, Collections.unmodifiableList(affixes), Collections.unmodifiableList(buffs),
                Mth.clamp(cost, 0, COST_MAX), ingredients, Collections.unmodifiableMap(uses), mainBonus(tier, recipe.count(), tier2, SECOND_COUNT),
                cells.get(mainAt), cells.get(secondAt), tier2);
    }

    /** 材料(補助か触媒)のマスか。 */
    private static boolean ing(@Nullable MaterialDef d) {
        return d != null && d.role() != MaterialDef.Role.MAIN;
    }

    private static int tierAt(List<Integer> tiers, int k) {
        return k >= 0 && k < tiers.size() && tiers.get(k) != null ? tiers.get(k) : 1;
    }

    /** 薬・料理の効き目にできる能力値(状態効果で上げられる物。回復量とクールタイムは除く)。 */
    public static boolean boonable(CardStat s) {
        return s != CardStat.HEAL && s != CardStat.COOLDOWN;
    }

    /** できる物のレベル: 選んだレベル(0 = 作り手のレベル)を素材の幅へ丸めた値。 */
    public static int level(Plan p, int chosen, int crafterLevel) {
        return Mth.clamp(chosen > 0 ? chosen : crafterLevel, p.levelMin(), Math.max(p.levelMin(), p.levelMax()));
    }

    /**
     * 作るレベルの幅(Wynncraft のレシピと同じく 3 レベルほど: 10 レベルごとに x0〜x3・x3〜x5・x5〜x7・x7〜次の x0。依頼者の指示 2026-11-16)。
     * 素材の幅 [min, max] を分けた物。各要素は {下, 上}。
     */
    public static List<int[]> brackets(int min, int max) {
        int base = min <= 1 ? 0 : min;
        int[] cut = {base, base + 3, base + 5, base + 7, max};
        List<int[]> out = new ArrayList<>();
        for (int k = 0; k < 4; k++) {
            int lo = Math.max(min, Math.max(1, cut[k])), hi = Math.min(max, cut[k + 1]);
            if (hi >= lo && (out.isEmpty() || out.get(out.size() - 1)[0] != lo)) out.add(new int[] {lo, hi});
        }
        if (out.isEmpty()) out.add(new int[] {min, Math.max(min, max)});
        return out;
    }

    /** 選んだ幅(chosen = 幅の下。0 や合わない値は、作る人のレベルが入る一番上の幅)。 */
    public static int[] bracket(Plan p, int chosen, int crafterLevel) {
        List<int[]> all = brackets(p.levelMin(), p.levelMax());
        for (int[] b : all) if (b[0] == chosen) return b;
        int[] best = all.get(0);
        for (int[] b : all) if (b[0] <= crafterLevel) best = b;
        return best;
    }

    /** 作るレベル: 選んだ幅の中の乱数(Wynncraft と同じ)。作る人のレベルを超えない。rnd が null なら真ん中(見込み)。 */
    public static int rollLevel(Plan p, int chosen, int crafterLevel, @Nullable RandomSource rnd) {
        int[] b = bracket(p, chosen, crafterLevel);
        int hi = Math.max(b[0], Math.min(b[1], crafterLevel));
        return rnd == null ? (b[0] + hi) / 2 : b[0] + rnd.nextInt(hi - b[0] + 1);
    }

    /** 作る物の分類(材料を使える生産の分け方。Wynncraft の 武器・防具・装飾品・薬・料理)。 */
    public static String category(RecipeDef r) {
        if (r.kind() == RecipeDef.Kind.MEAL) return "food";
        if (r.kind() != RecipeDef.Kind.GEAR) return "potion";   // 回復・マナ・治し・霊薬
        net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(r.result());
        com.mmmo.core.balance.GearSlot slot = com.mmmo.loot.Gear.slotOf(new net.minecraft.world.item.ItemStack(item));
        if (slot == null || slot == com.mmmo.core.balance.GearSlot.WEAPON) return "weapon";
        return switch (slot) {
            case RING, NECKLACE, BRACELET -> "accessory";
            default -> "armor";
        };
    }

    /** 作った装備の要求ステータス(材料の要求の合計。Wynncraft と同じ)。 */
    public static Map<String, Integer> requirements(List<ResourceLocation> board, Function<ResourceLocation, MaterialDef> defs) {
        Map<String, Integer> out = new java.util.TreeMap<>();
        for (int k = 0; k < board.size(); k++) {
            MaterialDef m = board.get(k) == null ? null : defs.apply(board.get(k));
            if (ing(m)) for (Map.Entry<String, Integer> e : m.req().entrySet()) out.merge(e.getKey(), e.getValue(), Integer::sum);
        }
        return out;
    }

    /**
     * 熟練で良い物を作る(依頼者の決定 2026-11-22: 案 1 と 2)。
     * 1: 素材のレベル(主は幅の下、補助・触媒は材料のレベル)が熟練のレベルを超える素材は使えない(skillNeed)。
     * 2: 熟練で上乗せ(skillBonus): 装備の主の数値の上がり幅 +、薬と料理の効き目 ×(1 + 上乗せ)。熟練 1 で 0、熟練 50 で SKILL_BONUS_MAX(私の判断)。
     */
    public static final double SKILL_BONUS_MAX = 0.2;

    public static double skillBonus(int craftLevel) {
        return SKILL_BONUS_MAX * (Mth.clamp(craftLevel, 1, CraftLog.MAX_LEVEL) - 1) / (double) (CraftLog.MAX_LEVEL - 1);
    }

    /** 素材を使うのに要る熟練のレベル。 */
    public static int skillNeed(MaterialDef m) {
        return Math.max(1, m.role() == MaterialDef.Role.MAIN ? m.levelMin() : m.level());
    }

    /** ★の品質(0.5〜1)。 */
    public static double quality(int tier) {
        return TIER_QUALITY[Mth.clamp(tier, 1, 3) - 1];
    }

    /** 品質を倍率へ(0.5 で 1 倍、1 で 1 + spread 倍、0 で 1 - spread 倍)。 */
    public static double spread(double q, double spread) {
        return 1.0 + (2 * q - 1) * spread;
    }

    /** 材料の行 1 つの個体差(rnd が null なら真ん中)。 */
    private static double roll(@Nullable RandomSource rnd) {
        return rnd == null ? 0 : (rnd.nextDouble() * 2 - 1) * ING_ROLL;
    }

    /** 同じ種類の行を 1 行にまとめる(値 = Σ (1 + 個体差) × 効き目)。 */
    static <T> Map<T, Double> merge(List<Line<T>> lines, @Nullable RandomSource rnd) {
        Map<T, Double> out = new LinkedHashMap<>();
        for (Line<T> l : lines) out.merge(l.kind(), (1 + roll(rnd)) * l.mult(), Double::sum);
        return out;
    }

    /** 耐久の減りの速さ(材料が削った分だけ速い。1 = 普通)。 */
    public static float wearRate(Plan p) {
        return (float) (1.0 / Math.max(1 - COST_MAX, 1 - p.cost()));
    }

    /**
     * 素材の★ごとの主の数値の上がり幅。Wynncraft の作った装備の素材の段の倍率 T1 1・T2 1.25・T3 1.4(wynnbuilder の Damage calculation 8.1。
     * 依頼者の指示 2026-11-16「そこも Wynncraft に合わせて」。前の 1.25・1.55・1.75 は誤りだった)。
     */
    public static final double[] TIER_MAIN = {0.0, 0.25, 0.4};

    public static double mainBonus(int tier) {
        return TIER_MAIN[Math.max(1, Math.min(TIER_MAIN.length, tier)) - 1];
    }

    /**
     * 作った装備の記録。レア度は無い(依頼者の指示 2026-11-15: 追加効果は材料で自由に付けるので。記録はノーマル、札は「製作品」= データ部品 mmmo:crafted)。
     * 行は材料の種類の数だけ(最大 6)。上がり幅は★の値(mainBonus。レア度の幅で切らない: loot/Gear.statRarity)、★は主の個体差の中心も決める。
     */
    public static GearData gear(BaselineData d, Plan p, int level, @Nullable RandomSource rnd) {
        double q = quality(p.tier());
        // 行の値は材料のレベルの物(高い装備に入れても増えない。Wynncraft の固定の数値と同じ。2026-11-16)
        int gearLevel = Baseline.clampLevel(d, level);
        List<Line<AffixType>> scaled = new ArrayList<>();
        for (Line<AffixType> l : p.affixes()) scaled.add(new Line<>(l.kind(), l.mult() * levelRatio(d, l.kind(), l.level(), gearLevel), l.level()));
        Map<AffixType, Double> lines = merge(scaled, rnd);
        int n = lines.size();
        GearRarity rarity = GearRarity.NORMAL;
        double range = Math.min(QUALITY_SPREAD, d.growth().rollRange());
        List<Float> rolls = new ArrayList<>();
        for (int k = 0; k < GearData.Main.values().length; k++) {
            // Wynncraft と同じく、基礎は幅の中の乱数(★は倍率で別に掛かる。2026-11-16)。見込みは真ん中
            double r = rnd == null ? 0 : (rnd.nextDouble() * 2 - 1) * range;
            rolls.add((float) (range == 0 ? 0.0 : Mth.clamp(r, -range, range)));   // 個体差なしの時に -0.0 を作らない
        }
        List<GearData.Affix> affixes = new ArrayList<>();
        int k = 0;
        for (Map.Entry<AffixType, Double> e : lines.entrySet()) {
            if (k++ >= n) break;
            double v = e.getValue();
            if (Math.abs(v) < LINE_FLOOR) continue;   // 打ち消し合った・小さすぎる行
            // 負の重み = 弱くなる行(Wynncraft の材料のマイナス。2026-11-16)
            affixes.add(new GearData.Affix(e.getKey(), (float) (Math.min(Math.abs(v), LINE_MAX) - 1.0), v < 0));
        }
        return GearData.of(Baseline.clampLevel(d, level), rarity, (float) p.bonus(), rolls, affixes, GearData.MAX_DURABILITY);
    }

    /** 効き目のレベルの伸び。 */
    public static double levelScale(int level) {
        return Math.min(LEVEL_MAX, LEVEL_BASE + LEVEL_STEP * level);
    }

    /** 作った薬・料理の中身(効く時間は材料が削った分だけ短い)。 */
    public static BrewData brew(BaselineData d, RecipeDef r, Plan p, int level, @Nullable RandomSource rnd) {
        double q = quality(p.tier());
        boolean meal = r.kind() == RecipeDef.Kind.MEAL;
        float power = r.kind() == RecipeDef.Kind.HEAL || r.kind() == RecipeDef.Kind.MANA ? (float) (r.power().orElse(POTION_POWER) * spread(q, POTION_SPREAD)) : 0F;
        List<BrewData.Boon> boons = new ArrayList<>();
        boolean elixir = r.kind() == RecipeDef.Kind.ELIXIR;
        double scale = meal ? (RecipeDef.TREAT.equals(r.nutrition()) ? TREAT_SCALE : MEAL_SCALE) : elixir ? ELIXIR_SCALE : POTION_SCALE;
        if (meal) scale *= r.power().orElse(1.0);   // 地域の主の料理(power。2026-12-13)
        for (Map.Entry<CardStat, Double> e : merge(p.buffs(), rnd).entrySet()) {
            double v = d.cards().value(e.getKey()) * scale * levelScale(level) * e.getValue() * spread(q, QUALITY_SPREAD);
            boons.add(new BrewData.Boon(e.getKey(), Mth.clamp((int) Math.round(v * 100), 1, 255)));
        }
        int ticks = boons.isEmpty() ? 0 : (int) Math.round((meal ? MEAL_TICKS : elixir ? ELIXIR_TICKS : POTION_TICKS) * Math.max(MIN_DURATION, 1 - p.cost()));
        return new BrewData(level, power, List.copyOf(boons), ticks, (float) q);
    }

    /** 熟練の経験: レシピの経験 × (1 + 材料の数 × EXP_PER_ING) × ★の倍率。 */
    public static int exp(RecipeDef r, Plan p) {
        return (int) Math.round(r.exp() * (1 + EXP_PER_ING * p.ingredients()) * TIER_EXP[Mth.clamp(p.tier(), 1, 3) - 1]);
    }

    /** 盤の枠 k の素材(空なら null)。 */
    @Nullable
    public static ResourceLocation at(List<ResourceLocation> board, int k) {
        return k >= 0 && k < board.size() ? board.get(k) : null;
    }
}
