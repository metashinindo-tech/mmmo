package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.CardStat;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModItems;
import com.mmmo.craft.BrewData;
import com.mmmo.craft.BrewItem;
import com.mmmo.craft.Brews;
import com.mmmo.craft.CraftLine;
import com.mmmo.craft.CraftLog;
import com.mmmo.craft.CraftPlan;
import com.mmmo.craft.Crafting;
import com.mmmo.craft.GatherNodeBlock;
import com.mmmo.craft.Gathering;
import com.mmmo.craft.MaterialDef;
import com.mmmo.craft.RecipeDef;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.GearData;
import com.mmmo.npc.NpcDef;
import com.mmmo.npc.NpcDefs;
import com.mmmo.party.PartyBook.Result;
import com.mmmo.party.Parties;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.Continent;
import com.mmmo.world.CraftSites;
import com.mmmo.world.GatherSpots;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 採集と生産(P4): 生産盤の決まり(Wynncraft 式)、作った装備・薬・料理、素材の★と耐久、採集ポイント、生産台と採集ポイントの置き場所。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CraftGameTests {

    private static ResourceLocation id(String path) {
        return Mmmo.id(path);
    }

    private static List<ResourceLocation> board(String... slots) {
        List<ResourceLocation> out = new ArrayList<>();
        for (String s : slots) out.add(s == null ? null : id(s));
        return out;
    }

    private static void reset(ServerPlayer p, int level) {
        p.getInventory().clearContent();
        p.setData(ModAttachments.CRAFT, skilled());
        Progression.setLevel(p, level);
        giveSeconds(p);
    }

    /** 熟練の高い記録(鍛冶がサブジョブで熟練 40 = まだ経験が入る、ほかは上限 10。素材の段を開ける。2026-11-22)。 */
    static CraftLog skilled() {
        CraftLog log = CraftLog.NEW.withSub(CraftLine.SMITH);
        for (CraftLine l : CraftLine.values()) log = log.plus(l, (int) CraftLog.total(l == CraftLine.SMITH ? 40 : CraftLog.MAX_LEVEL));
        return log;
    }

    /** 2 つ目の素材(テスト用: 1 つ目の種類の決まり CraftPlan.secondGroup の種類で、一番レベルの低い素材。2026-11-16)。 */
    static ResourceLocation second(String main) {
        MaterialDef m = Crafting.MATERIALS.get(Mmmo.id(main));
        if (m == null) return null;
        String g = switch (m.group()) {
            case "metal" -> "wood";
            case "wood", "fish", "meat" -> "herb";
            default -> "fish";
        };
        ResourceLocation best = null;
        int lv = Integer.MAX_VALUE;
        // 主と同じレベルの帯か上(2026-12-13 の決まり)で一番低い物。主の魚は除く
        for (var e : Crafting.MATERIALS.all().entrySet()) {
            MaterialDef d = e.getValue();
            boolean vanilla = e.getKey().getPath().equals("fish");   // 同じレベルならバニラの魚(テストの持ち物は鱈)
            if (d.role() != MaterialDef.Role.MAIN || !d.group().equals(g) || d.levelMin() > lv || d.levelMin() == lv && !vanilla) continue;
            if (d.item().startsWith("tide:") || com.mmmo.fishing.LordFish.Kind.byId(d.item()) != null) continue;   // 主の魚(Tide の魚・本作の主の魚。2026-12-13)
            if (d.levelMin() > m.levelMax() || d.levelMax() <= m.levelMin()) continue;
            lv = d.levelMin();
            best = e.getKey();
        }
        return best;
    }

    /** 2 つ目の素材(★1)つきの見込み。 */
    static CraftPlan.Plan plan(RecipeDef r, List<ResourceLocation> slots, int tier) {
        if (slots.size() == CraftPlan.SIZE) return CraftPlan.grid(r, slots, CraftPlan.legacyTiers(tier, 1), Crafting.MATERIALS::get);   // wb の盤(3×3)
        return CraftPlan.of(r, slots, tier, slots.get(0) == null ? null : second(slots.get(0).getPath()), 1, Crafting.MATERIALS::get);
    }

    /** 2 つ目の素材を持ち物へ(どの種類も 16 ずつ)。 */
    static void giveSeconds(ServerPlayer p) {
        for (String id : new String[] {"oak_timber", "meadow_herb", "elder_timber", "forest_herb", "palm_timber", "desert_herb", "fir_timber", "snow_herb", "cypress_timber", "marsh_herb"})   // 2 つ目は主と同じ地域の物(2026-12-13)
            p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Mmmo.id(id)), 16));
        p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COD, 16));   // 魚(バニラの魚 #mmmo:fish_misc)
        for (String f : new String[] {"tide:brook_trout", "tide:catfish"})   // 森・荒野の魚(釣りの MOD が入っている時)
            if (net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(f)))
                p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.parse(f)), 16));
    }


    private static Crafting.Board wb(int tier, String main, String... ings) {
        List<ResourceLocation> out = new ArrayList<>();
        out.add(main == null ? null : id(main));
        for (int k = 0; k < CraftPlan.LEGACY_SIZE - 1; k++) out.add(k < ings.length && ings[k] != null ? id(ings[k]) : null);
        return new Crafting.Board(out, tier, main == null ? null : second(main), 1, 0);
    }

    private static ItemStack tiered(net.minecraft.world.item.Item item, int n, int tier) {
        return Crafting.withTier(new ItemStack(item, n), tier);
    }

    /**
     * 盤の決まり(Wynncraft 式。依頼者の指示 2026-11-15): 枠 0 = 素材、1〜6 = 材料(縦 3 × 横 2)。触媒は向きの先の補助の効き目を (mult − 1) 増減する。
     * 同じ種類の行は 1 行にまとまる。材料ごとに耐久・効く時間を削る(触媒の quality は戻す)。素材が無い・種類が違う・枠が違うと作れない。経験と作るレベル。
     */
    /** 材料の行の重み。 */
    private static double w(String material, AffixType type) {
        return Crafting.MATERIALS.get(id(material)).lines().get(type);
    }

    /** 補助の削る耐久。 */
    private static double wear(String material) {
        return CraftPlan.cost(Crafting.MATERIALS.get(id(material)));
    }

    /**
     * 素材 2 種類と武器の攻撃速度(Wynncraft 式。2026-11-16): ★の倍率は使う数で重みを付けた平均。2 つ目が無い・種類が違うと作れない。
     * 作った武器の速さは段をずらし、通常攻撃の 1 撃を再生の速さで割る。
     */
    /** Wynncraft 式(2026-11-16): 作るレベルは 3 レベルほどの幅の中の乱数、材料を使える物が決まっている、材料の要求ステータスが装備に付き、足りないと効かない。 */
    @GameTest(template = "empty")
    public static void craftBracketsCraftsAndReq(GameTestHelper helper) {
        T.check(java.util.Arrays.deepToString(CraftPlan.brackets(1, 10).toArray()).equals("[[1, 3], [3, 5], [5, 7], [7, 10]]"), "Lv1〜10 の幅: " + java.util.Arrays.deepToString(CraftPlan.brackets(1, 10).toArray()));
        T.check(java.util.Arrays.deepToString(CraftPlan.brackets(10, 20).toArray()).equals("[[10, 13], [13, 15], [15, 17], [17, 20]]"), "Lv10〜20 の幅");
        RecipeDef sword = Crafting.RECIPES.get(id("smith_sword"));
        CraftPlan.Plan p = plan(sword, wb(1, "sylvan_ore").slots(), 1);
        net.minecraft.util.RandomSource rnd = net.minecraft.util.RandomSource.create(5);
        boolean lo = false, hi = false;
        for (int k = 0; k < 200; k++) {
            int lv = CraftPlan.rollLevel(p, 13, 30, rnd);
            T.check(lv >= 13 && lv <= 15, "幅の外: " + lv);
            lo |= lv == 13;
            hi |= lv == 15;
        }
        T.check(lo && hi, "幅の中で散らない");
        T.check(CraftPlan.rollLevel(p, 13, 30, null) == 14 && CraftPlan.rollLevel(p, 17, 18, null) == 17, "見込みは真ん中・作る人のレベルまで");
        T.check(CraftPlan.rollLevel(p, 0, 16, null) == 15, "選んでいなければ入る一番上の幅");
        // 使える物: 呪いの藁(装飾品だけ)は剣に使えない
        T.check(plan(sword, wb(1, "iron_ore", "cursed_straw").slots(), 1).problem() == CraftPlan.Problem.WRONG_CRAFT, "装飾品の材料が剣に使えた");
        T.check(CraftPlan.category(sword).equals("weapon") && CraftPlan.category(Crafting.RECIPES.get(id("smith_armor"))).equals("armor")
                && CraftPlan.category(Crafting.RECIPES.get(id("cooking_meat"))).equals("food"), "分類");
        // 要求: 霜の牙(Lv31・★1)は技量 8 を足す。振っていないと剣が効かない
        ServerPlayer pl = T.fakePlayer(helper, "craft_req");
        reset(pl, 35);
        pl.getInventory().add(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id("frost_ore")), 3));
        pl.getInventory().add(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id("frost_fang")), 1));
        Crafting.Outcome o = Crafting.craft(pl, id("smith_sword"), wb(1, "frost_ore", "frost_fang"), 0);
        T.check(o.problem() == CraftPlan.Problem.OK, "作れない: " + o.problem());
        Map<String, Integer> req = o.result().get(ModDataComponents.GEAR_REQ.get());
        T.check(req != null && req.equals(Crafting.MATERIALS.get(id("frost_fang")).req()) && req.getOrDefault("dex", 0) > 0, "要求: " + req);
        T.check(!com.mmmo.loot.Gear.meets(o.result(), Map.of("dex", req.get("dex") - 1)) && com.mmmo.loot.Gear.meets(o.result(), Map.of("dex", req.get("dex"))), "要求の判定");
        com.mmmo.loot.Gear.Totals none = com.mmmo.loot.Gear.totals(Baseline.data(), 40, 40, o.result(), List.of(), Map.of());
        com.mmmo.loot.Gear.Totals met = com.mmmo.loot.Gear.totals(Baseline.data(), 40, 40, o.result(), List.of(), Map.of("dex", 99));
        T.check(none.attackAdd < met.attackAdd, "要求が足りない剣が効いた: " + none.attackAdd + " / " + met.attackAdd);
        // 銀行の素材倉庫の素材も生産台でそのまま使える(依頼者の指示 2026-11-26)。持ち物が先、足りない分は倉庫から
        reset(pl, 35);
        ItemStack ore = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id("frost_ore")));
        int oreTier = Crafting.tierOf(ore);
        pl.setData(com.mmmo.core.registry.ModAttachments.MATERIAL_BANK, com.mmmo.economy.MaterialBank.NEW.withOwned().plus("mmmo:frost_ore", oreTier, 5));
        pl.getInventory().add(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id("frost_ore")), 1));
        pl.getInventory().add(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id("frost_fang")), 1));
        T.check(Crafting.owned(pl, Crafting.MATERIALS.get(id("frost_ore"))) == 6, "倉庫の素材が数に入らない: " + Crafting.owned(pl, Crafting.MATERIALS.get(id("frost_ore"))));
        Crafting.Outcome ob = Crafting.craft(pl, id("smith_sword"), wb(oreTier, "frost_ore", "frost_fang"), 0);
        long left = pl.getData(com.mmmo.core.registry.ModAttachments.MATERIAL_BANK).count("mmmo:frost_ore", oreTier);
        T.check(ob.problem() == CraftPlan.Problem.OK && pl.getInventory().countItem(ore.getItem()) == 0 && left < 5, "倉庫の素材で作れない: " + ob.problem() + " 倉庫の残り " + left);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void craftSecondAndSpeed(GameTestHelper helper) {
        RecipeDef sword = Crafting.RECIPES.get(id("smith_sword"));
        T.near(CraftPlan.mainBonus(3, 3, 1, 1), (1.4 * 3 + 1.0) / 4 - 1, 1e-9, "重み付きの平均");
        T.near(CraftPlan.mainBonus(2, 3, 2, 1), CraftPlan.mainBonus(2), 1e-9, "同じ★");
        List<ResourceLocation> slots = new ArrayList<>(java.util.Collections.nCopies(CraftPlan.LEGACY_SIZE, (ResourceLocation) null));
        slots.set(CraftPlan.MAIN, id("iron_ore"));
        T.check(CraftPlan.of(sword, slots, 3, null, 1, Crafting.MATERIALS::get).problem() == CraftPlan.Problem.NO_SECOND, "2 つ目なし");
        T.check(CraftPlan.of(sword, slots, 3, id("fish"), 1, Crafting.MATERIALS::get).problem() == CraftPlan.Problem.WRONG_SECOND, "2 つ目の種類違い");
        T.check(Crafting.RECIPES.all().values().stream().filter(r -> r.group().equals("meat")).allMatch(r -> CraftPlan.secondGroup(r).equals("herb")), "肉の料理のサブが香草でない");
        T.check(CraftPlan.of(sword, slots, 3, id("cypress_timber"), 1, Crafting.MATERIALS::get).problem() == CraftPlan.Problem.WRONG_SECOND, "2 つ目のレベルがレシピより高い");
        // 2 つ目は主と同じレベルの帯か上(2026-12-13。前は低い地域の素材でもよかった)
        List<ResourceLocation> elda = new ArrayList<>(slots);
        elda.set(CraftPlan.MAIN, id("sylvan_ore"));
        T.check(CraftPlan.of(sword, elda, 3, id("oak_timber"), 1, Crafting.MATERIALS::get).problem() == CraftPlan.Problem.WRONG_SECOND, "2 つ目のレベルが低すぎるのに作れる");
        T.check(CraftPlan.of(sword, elda, 3, id("elder_timber"), 1, Crafting.MATERIALS::get).ok(), "同じ帯の 2 つ目で作れない");
        CraftPlan.Plan p = CraftPlan.of(sword, slots, 3, id("oak_timber"), 1, Crafting.MATERIALS::get);
        T.check(p.ok() && p.uses().get(id("oak_timber")) == CraftPlan.SECOND_COUNT, "2 つ目を使う: " + p.problem() + " " + p.uses());
        T.near(p.bonus(), CraftPlan.mainBonus(3, sword.count(), 1, CraftPlan.SECOND_COUNT), 1e-9, "上がり幅");
        T.near(CraftPlan.gear(Baseline.data(), p, 5, null).bonus(), p.bonus(), 1e-6, "装備の上がり幅");
        // 速さ: 速い剣は 1 段速く、1 撃は 1 / 再生の速さ
        ServerPlayer pl = T.fakePlayer(helper, "craft_speed");
        reset(pl, 10);
        pl.getInventory().add(new ItemStack(ModItems.IRON_ORE.get(), 3));
        // 速さは乱数(Wynncraft。2026-11-16): 3 つとも出る
        net.minecraft.util.RandomSource sr = net.minecraft.util.RandomSource.create(3);
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int k = 0; k < 60; k++) seen.add(Crafting.rollSpeed(sr));
        T.check(seen.equals(java.util.Set.of(-1, 0, 1)), "速さの乱数: " + seen);
        Crafting.Outcome o = Crafting.craft(pl, id("smith_sword"), new Crafting.Board(slots, 1, id("oak_timber"), 1, 0), 0);
        T.check(o.problem() == CraftPlan.Problem.OK, "作れない: " + o.problem());
        ItemStack w = o.result();
        w.set(ModDataComponents.CRAFT_SPEED.get(), 1);   // 速い剣として確かめる
        T.check(com.mmmo.combat.weapon.AttackSpeed.base(w) == com.mmmo.combat.weapon.AttackSpeed.FAST, "速い剣: " + com.mmmo.combat.weapon.AttackSpeed.base(w));
        T.near(com.mmmo.combat.weapon.AttackSpeed.craftHitScale(w), 1 / com.mmmo.combat.weapon.AttackSpeed.PLAY[4], 1e-6, "1 撃の倍率");
        T.near(com.mmmo.combat.weapon.AttackSpeed.play(w, 0.0) * com.mmmo.combat.weapon.AttackSpeed.craftHitScale(w), 1, 1e-6, "秒間の火力は同じ");
        ItemStack plain = new ItemStack(ModItems.SWORD.get());
        T.check(com.mmmo.combat.weapon.AttackSpeed.craftHitScale(plain) == 1F && com.mmmo.combat.weapon.AttackSpeed.base(plain) == com.mmmo.combat.weapon.AttackSpeed.NORMAL, "落とし物の剣");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void craftPlanRules(GameTestHelper helper) {
        RecipeDef sword = Crafting.RECIPES.get(id("smith_sword"));
        T.check(sword != null && sword.count() == 3 && sword.group().equals("metal"), "剣のレシピ");
        T.check(Crafting.MATERIALS.get(id("tree_sap")).pos().equals(MaterialDef.TOUCHING), "樹液の向き");
        // 樹液(+40%、触れている材料)を左上(1)に: 右(2)と下(3)が強まり、斜め(4)は 1 倍。筋力の 2 つは 1 行にまとまる
        // 素材は Lv10〜20 の森の鉱石(苔むした毛皮が Lv11 なので、Lv1〜10 の鉄では使えない。2026-11-16)
        Crafting.Board b = wb(1, "sylvan_ore", "tree_sap", "moss_pelt", "wolf_fang", "wolf_fang");
        CraftPlan.Plan p = CraftPlan.grid(sword, b.slots(), b.tiers(), Crafting.MATERIALS::get);
        T.check(p.ok(), "作れない: " + p.problem());
        T.check(p.levelMin() == 10 && p.levelMax() == 20 && p.ingredients() == 4 && p.lineKinds() == 4, "段・材料の数・行の種類: " + p.lineKinds());
        Map<AffixType, Double> lines = new HashMap<>();
        for (CraftPlan.Line<AffixType> l : p.affixes()) lines.merge(l.kind(), l.mult(), Double::sum);
        // 材料の行は Wynncraft 式に複数(2026-11-16): 狼の牙 = 筋力・固定の傷、苔むした毛皮 = 敏捷、樹液 = 最大体力(触媒の行は効き目が掛からない)
        T.near(lines.get(AffixType.AGILITY), w("moss_pelt", AffixType.AGILITY) * 1.4, 1e-9, "右の行(樹液に触れる)");
        T.near(lines.get(AffixType.STRENGTH), w("wolf_fang", AffixType.STRENGTH) * (1.4 + 1), 1e-9, "下と斜めの行(まとまる)");
        T.near(lines.get(AffixType.MELEE_RAW), w("wolf_fang", AffixType.MELEE_RAW) * (1.4 + 1), 1e-9, "2 つ目の行");
        T.near(lines.get(AffixType.MAX_HP), w("tree_sap", AffixType.MAX_HP), 1e-9, "触媒の行");
        T.near(p.cost(), 2 * wear("wolf_fang") + wear("moss_pelt") + CraftPlan.COST_CATALYST + 0.4 * CraftPlan.COST_PER_MULT, 1e-9, "削る量(材料ごと)");
        // 弱くなる行: 大猿の背氷(Lv39)= 最大体力・防御・移動速度 − → 作った装備に負の行。補助・触媒のレベルは問わない(2026-11-27): Lv1〜10 の素材にも使える
        RecipeDef armor = Crafting.RECIPES.get(id("smith_armor"));   // 大猿の背氷は防具だけ(2026-11-16)
        T.check(plan(armor, wb(1, "iron_ore", "ape_ice").slots(), 1).problem() == CraftPlan.Problem.OK, "材料のレベルがレシピより高いと使えない");
        CraftPlan.Plan ice = plan(armor, wb(1, "frost_ore", "ape_ice").slots(), 1);
        com.mmmo.loot.GearData g = CraftPlan.gear(com.mmmo.core.balance.Baseline.data(), ice, 40, null);
        T.check(g.affixes().size() == 3 && g.affixes().stream().anyMatch(a -> a.type() == AffixType.WALK_SPEED && a.negative())
                && g.affixes().stream().filter(a -> a.type() != AffixType.WALK_SPEED).noneMatch(com.mmmo.loot.GearData.Affix::negative), "弱くなる行: " + g.affixes());
        T.near(ice.cost(), wear("ape_ice"), 1e-9, "大猿の背氷の削る量");
        // 行の値は材料のレベルの物: 狼の牙(Lv3)を Lv40 の剣に入れても Lv3 の値(並の 1 行で数えると小さい)
        CraftPlan.Plan low = plan(sword, wb(1, "frost_ore", "wolf_fang").slots(), 1);
        com.mmmo.loot.GearData lg = CraftPlan.gear(Baseline.data(), low, 40, null);
        double ratio = CraftPlan.levelRatio(Baseline.data(), AffixType.STRENGTH, 3, 40);
        T.check(ratio < 0.5, "レベルの比: " + ratio);
        T.near(lg.affixes().stream().filter(a -> a.type() == AffixType.STRENGTH).findFirst().orElseThrow().roll(), w("wolf_fang", AffixType.STRENGTH) * ratio - 1, 1e-5, "低い材料の行");
        // ★: 高い★ほど行の重みと削る耐久が大きい(ボスの風の核 ★3 > 採集の樹液 ★0)
        T.check(Crafting.MATERIALS.get(id("gale_core")).stars() == 3 && Crafting.MATERIALS.get(id("tree_sap")).stars() == 0, "★");
        // 割合の行は材料のレベルで伸びる(Wynncraft の材料の割合 ≈ 2% + 0.2% × レベル)。装備のレベルには依らない
        T.near(CraftPlan.levelRatio(Baseline.data(), AffixType.SPELL_PCT, 22, 25), CraftPlan.pctLevel(22), 1e-9, "割合の伸び");
        T.near(CraftPlan.levelRatio(Baseline.data(), AffixType.SPELL_PCT, 22, 50), CraftPlan.pctLevel(22), 1e-9, "割合は装備のレベルに依らない");
        double[] r = CraftPlan.lineRange(Baseline.data(), AffixType.SPELL_PCT, w("mirage_fur", AffixType.SPELL_PCT), 22);
        double mid = (r[0] + r[1]) / 2, wynn = (CraftPlan.PCT_LEVEL_BASE + CraftPlan.PCT_LEVEL_STEP * 22) / 100 * w("mirage_fur", AffixType.SPELL_PCT) / 0.5 * 0.5;
        T.check(r[0] > 0 && r[0] < r[1], "幅: " + r[0] + " " + r[1]);
        T.near(mid, Baseline.data().growth().affix().id("spell_pct").base() * w("mirage_fur", AffixType.SPELL_PCT) * CraftPlan.pctLevel(22), 1e-6, "割合の行の真ん中");
        T.check(Math.abs(mid - wynn) < 1e-6, "Wynncraft の当てはめ: " + mid + " " + wynn);
        // 小さい行が持ち上がらない(倍率 0.2 の行は 0.3 の行より小さい)
        T.check(com.mmmo.loot.Gear.affixValue(Baseline.data(), AffixType.STRENGTH, 40, -0.8) < com.mmmo.loot.Gear.affixValue(Baseline.data(), AffixType.STRENGTH, 40, -0.7), "小さい行");
        T.check(p.uses().get(id("sylvan_ore")) == 3 && p.uses().get(id("wolf_fang")) == 2 && p.uses().get(id("tree_sap")) == 1, "使う数: " + p.uses());
        // 向き(3×3 のマス 0〜8。左上から右へ、上から下へ。2026-11-23)
        T.check(CraftPlan.affects(MaterialDef.LEFT, 1, 0) && !CraftPlan.affects(MaterialDef.LEFT, 0, 1), "左");
        T.check(CraftPlan.affects(MaterialDef.UNDER, 0, 6) && !CraftPlan.affects(MaterialDef.UNDER, 0, 4) && CraftPlan.affects(MaterialDef.ABOVE, 7, 1), "上下");
        T.check(CraftPlan.affects(MaterialDef.NOT_TOUCHING, 0, 4) && !CraftPlan.affects(MaterialDef.NOT_TOUCHING, 0, 1) && !CraftPlan.affects(MaterialDef.TOUCHING, 0, 0), "触れる・触れない");
        // 触媒の quality は削る量を戻す(合計は 0 より下がらない)
        Crafting.Board gel = wb(1, "iron_ore", "slime_gel");
        T.near(plan(sword, gel.slots(), 1).cost(), 0, 1e-9, "粘液だけなら削らない");
        // 作れない盤
        T.check(plan(sword, wb(1, null).slots(), 1).problem() == CraftPlan.Problem.NO_MAIN, "素材なし");
        T.check(plan(sword, wb(1, "oak_timber").slots(), 1).problem() == CraftPlan.Problem.WRONG_MAIN, "素材の種類");
        CraftPlan.Problem onlyIng = plan(sword, wb(1, "wolf_fang").slots(), 1).problem();
        T.check(onlyIng == CraftPlan.Problem.NO_MAIN || onlyIng == CraftPlan.Problem.WRONG_MAIN, "補助だけ(メインなし): " + onlyIng);   // 置く場所は自由(2026-11-23)
        CraftPlan.Problem twoMain = plan(sword, wb(1, "iron_ore", "iron_ore").slots(), 1).problem();
        T.check(twoMain == CraftPlan.Problem.WRONG_SLOT || twoMain == CraftPlan.Problem.WRONG_SECOND, "メインの素材が 2 つ: " + twoMain);
        // 作るレベル(素材の幅へ丸める。0 = 作り手のレベル)・経験(材料と★で増える)
        T.check(CraftPlan.level(p, 0, 25) == 20 && CraftPlan.level(p, 15, 25) == 15 && CraftPlan.level(p, 5, 25) == 10 && CraftPlan.level(p, 40, 3) == 20, "作るレベル");
        CraftPlan.Plan p3 = plan(sword, b.slots(), 3);
        T.check(CraftPlan.exp(sword, p) == Math.round(sword.exp() * (1 + 4 * CraftPlan.EXP_PER_ING)) && CraftPlan.exp(sword, p3) > CraftPlan.exp(sword, p), "経験");
        // 熟練
        T.check(CraftLog.level(0) == 1 && CraftLog.level(CraftLog.need(1)) == 2 && CraftLog.level(CraftLog.need(1) - 1) == 1, "熟練のレベル");
        // 序盤(Lv10 まで)は必要な経験が 1/3、Lv10 からは 1/2(上がりやすさ 3 倍・2 倍: 依頼者の指示 2026-11-23)
        T.check(CraftLog.need(1) == 10 && CraftLog.need(9) == 37 && CraftLog.need(10) == 60 && CraftLog.need(49) == 255, "必要な経験: " + CraftLog.need(1) + "・" + CraftLog.need(9) + "・" + CraftLog.need(10) + "・" + CraftLog.need(49));
        T.check(CraftLog.level((int) CraftLog.total(10)) == 10 && CraftLog.total(10) == 213, "Lv10 までの合計: " + CraftLog.total(10));
        T.check(CraftLog.level(Integer.MAX_VALUE) == CraftLog.MAX_LEVEL, "熟練の上限");
        helper.succeed();
    }

    /**
     * 作った装備: レベル = 選んだレベル(0 なら作り手)を素材の段へ丸めた値、行の種類の数でレア度、上がり幅 = レア度の上限 × ★の品質。
     * 値は作るたびにばらつく(見込みは真ん中)。材料で耐久を削った分だけ減りが速い。素材は盤の★の物だけを使う。足りない時は何も減らない。
     */
    @GameTest(template = "empty")
    public static void craftedGearFollowsBoard(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "craft_gear");
        reset(p, 25);
        p.getInventory().add(tiered(ModItems.SYLVAN_ORE.get(), 5, 2));
        p.getInventory().add(new ItemStack(ModItems.SYLVAN_ORE.get(), 3));
        p.getInventory().add(new ItemStack(ModItems.MOSS_PELT.get(), 1));
        p.getInventory().add(new ItemStack(ModItems.SPIDER_SILK.get(), 1));
        p.getInventory().add(new ItemStack(ModItems.TREE_SAP.get(), 1));
        Crafting.Board b = wb(2, "sylvan_ore", "tree_sap", "moss_pelt", "spider_silk");
        // 見込み(真ん中の値)
        Crafting.Outcome mid = Crafting.evaluate(p, id("smith_sword"), b, 0, null);
        T.check(mid.problem() == CraftPlan.Problem.OK, "作れない: " + mid.problem());
        GearData g = mid.result().get(ModDataComponents.GEAR.get());
        double q = CraftPlan.quality(2), range = Math.min(CraftPlan.QUALITY_SPREAD, Baseline.data().growth().rollRange());
        T.check(g.level() == (17 + 20) / 2 && g.rarity() == GearRarity.NORMAL && com.mmmo.loot.Gear.crafted(mid.result()), "Lv17〜20 の幅の真ん中の製作品(レア度なし): " + g.level() + " " + g.rarity() + " " + g.affixes());
        // 行(2026-11-16 Wynncraft 式): 苔むした毛皮・棘蜘蛛の糸は 1.4 倍、樹液の行は効き目なし。値は材料のレベル(Lv1・11・15)で頭打ち
        Map<AffixType, Double> want = new HashMap<>();
        want.put(AffixType.AGILITY, w("moss_pelt", AffixType.AGILITY) * 1.4 * CraftPlan.levelRatio(Baseline.data(), AffixType.AGILITY, 11, g.level()));
        want.put(AffixType.DEXTERITY, w("spider_silk", AffixType.DEXTERITY) * 1.4 * CraftPlan.levelRatio(Baseline.data(), AffixType.DEXTERITY, 15, g.level()));
        want.put(AffixType.POISON, w("spider_silk", AffixType.POISON) * 1.4 * CraftPlan.levelRatio(Baseline.data(), AffixType.POISON, 15, g.level()));
        // 最大体力(樹液)の行は武器に付かない(依頼者の指示 2026-11-24)
        Map<AffixType, Integer> mats = Map.of(AffixType.AGILITY, 11, AffixType.DEXTERITY, 15, AffixType.POISON, 15, AffixType.MAX_HP, 1);
        long kinds = want.values().stream().filter(v -> v >= CraftPlan.LINE_FLOOR).count();
        T.check(g.affixes().size() == kinds, "行の数: " + g.affixes() + " / " + want);
        for (GearData.Affix a : g.affixes()) T.near(a.roll(), want.get(a.type()) - 1, 1e-5, "行の値 " + a.type());
        T.near(g.bonus(), CraftPlan.mainBonus(2, 3, 1, CraftPlan.SECOND_COUNT) + CraftPlan.skillBonus(Crafting.levelOf(p, CraftLine.SMITH)), 1e-5, "上がり幅(★2 の森鉄 3 と★1 の木 1 の重み付き平均 + 熟練の上乗せ)");
        ItemStack plain = mid.result().copy();
        plain.remove(ModDataComponents.CRAFTED.get());
        T.near(com.mmmo.loot.Gear.attack(Baseline.data(), mid.result()) / com.mmmo.loot.Gear.attack(Baseline.data(), plain), 1 + CraftPlan.mainBonus(2, 3, 1, CraftPlan.SECOND_COUNT) + CraftPlan.skillBonus(Crafting.levelOf(p, CraftLine.SMITH)), 1e-4, "★の上がり幅がレア度で切られる");
        T.check(com.mmmo.loot.Gear.labelKey(mid.result()).equals(com.mmmo.loot.Gear.CRAFTED_KEY) && !com.mmmo.loot.Gear.unidentified(mid.result()), "札は製作品・鑑定は要らない");
        T.near(g.roll(GearData.Main.ATTACK), 0, 1e-5, "主の個体差(見込みは真ん中)");
        double cost = CraftPlan.COST_CATALYST + 0.4 * CraftPlan.COST_PER_MULT + wear("moss_pelt") + wear("spider_silk");
        T.near(mid.result().get(ModDataComponents.WEAR_RATE.get()), 1 / (1 - cost), 1e-4, "耐久の減りの速さ");
        // 作る(ばらつく)
        Crafting.Outcome o = Crafting.craft(p, id("smith_sword"), b, 0);
        T.check(o.problem() == CraftPlan.Problem.OK && o.result().is(ModItems.SWORD.get()), "作れない: " + o.problem());
        T.check(p.getGameProfile().getName().equals(o.result().get(ModDataComponents.MAKER.get())), "銘が無い");
        T.check(!mid.result().has(ModDataComponents.MAKER.get()), "見込みに銘");
        int made = o.result().get(ModDataComponents.GEAR.get()).level();
        T.check(made >= 17 && made <= 20, "作ったレベルが幅の外: " + made);
        for (GearData.Affix a : o.result().get(ModDataComponents.GEAR.get()).affixes()) {
            // 材料のレベルの比は作ったレベルで変わる(幅の中の乱数。2026-11-16)
            double w = want.get(a.type()) / CraftPlan.levelRatio(Baseline.data(), a.type(), mats.get(a.type()), g.level()) * CraftPlan.levelRatio(Baseline.data(), a.type(), mats.get(a.type()), made), lo = w * (1 - CraftPlan.ING_ROLL), hi = Math.min(CraftPlan.LINE_MAX, w * (1 + CraftPlan.ING_ROLL));
            T.check(a.roll() >= lo - 1 - 1e-5 && a.roll() <= hi - 1 + 1e-5, "行の値の幅: " + a.type() + " " + a.roll());
        }
        int star2 = 0, star1 = 0;
        for (ItemStack s : p.getInventory().items) if (s.is(ModItems.SYLVAN_ORE.get())) {
            if (Crafting.tierOf(s) == 2) star2 += s.getCount();
            else star1 += s.getCount();
        }
        T.check(star2 == 2 && star1 == 3 && p.getInventory().countItem(ModItems.TREE_SAP.get()) == 0 && p.getInventory().countItem(ModItems.MOSS_PELT.get()) == 0, "素材の減り方: ★2 " + star2 + " ★1 " + star1);
        T.check(Crafting.log(p).expOf(CraftLine.SMITH) == skilled().expOf(CraftLine.SMITH) + CraftPlan.exp(Crafting.RECIPES.get(id("smith_sword")), plan(Crafting.RECIPES.get(id("smith_sword")), b.slots(), 2)), "熟練の経験");
        // ★2 が 2 つしか無い: ★1 は使わず、何も減らない
        Crafting.Outcome lack = Crafting.craft(p, id("smith_sword"), wb(2, "sylvan_ore"), 0);
        T.check(lack.problem() == CraftPlan.Problem.LACKING && p.getInventory().countItem(ModItems.SYLVAN_ORE.get()) == 5, "足りないのに作れた: " + lack.problem());
        // ★1 で、レベルを選んで作る(行なしでノーマル)
        reset(p, 3);
        p.getInventory().add(new ItemStack(ModItems.SYLVAN_ORE.get(), 3));
        Crafting.Outcome low = Crafting.craft(p, id("smith_sword"), wb(1, "sylvan_ore"), 15);
        T.check(low.problem() == CraftPlan.Problem.OK && low.result().get(ModDataComponents.GEAR.get()).level() == 15
                && low.result().get(ModDataComponents.GEAR.get()).rarity() == GearRarity.NORMAL && !low.result().has(ModDataComponents.WEAR_RATE.get()), "選んだレベル・行なしでノーマル");
        p.getInventory().clearContent();
        helper.succeed();
    }

    /** 素材の★: 採集の抽選の割合(★1 89%・★2 10%・★3 1%)、印の付け外し、主の素材の見分け。作った装備の耐久は速さの分だけ減る。 */
    @GameTest(template = "empty")
    public static void craftTierAndWear(GameTestHelper helper) {
        net.minecraft.util.RandomSource rnd = net.minecraft.util.RandomSource.create(7);
        int[] n = new int[4];
        for (int k = 0; k < 20000; k++) n[Crafting.rollTier(rnd)]++;
        T.check(Math.abs(n[1] / 20000.0 - 0.89) < 0.02 && Math.abs(n[2] / 20000.0 - 0.10) < 0.02 && n[3] > 100 && n[3] < 320, "★の割合: " + Arrays.toString(n));
        ItemStack ore = new ItemStack(ModItems.IRON_ORE.get());
        T.check(Crafting.tierOf(ore) == 1 && Crafting.tierOf(Crafting.withTier(ore.copy(), 3)) == 3 && !Crafting.withTier(ore.copy(), 1).has(ModDataComponents.TIER.get()), "★の印");
        T.check(Crafting.isMain(ore) && !Crafting.isMain(new ItemStack(ModItems.WOLF_FANG.get())), "主の素材の見分け");
        ItemStack sword = new ItemStack(ModItems.SWORD.get());
        sword.set(ModDataComponents.GEAR.get(), GearData.of(5, GearRarity.NORMAL, 0F, List.of(), List.of(), GearData.MAX_DURABILITY));
        sword.set(ModDataComponents.WEAR_RATE.get(), 2F);
        sword.set(ModDataComponents.CRAFTED.get(), true);
        com.mmmo.loot.Gear.wear(sword, 1);
        T.check(sword.get(ModDataComponents.GEAR.get()).durability() == GearData.MAX_DURABILITY - 2, "減りが 2 倍にならない");
        helper.succeed();
    }

    /**
     * 薬と料理: 料理はレシピの効き目 + 補助の効き目(%の整数)、効く時間は材料が削った分だけ短い。回復薬は最大体力 × power を回復。
     * 食べる・飲むと効き目が状態効果で付き、能力値が上がる。治療薬は状態異常を消す。
     */
    @GameTest(template = "empty")
    public static void brewsGiveBoons(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "craft_brew");
        reset(p, 10);
        p.removeAllEffects();
        p.getInventory().add(new ItemStack(ModItems.GAME_MEAT.get(), 1));
        p.getInventory().add(new ItemStack(ModItems.WOLF_FANG.get(), 1));
        Crafting.Board b = wb(1, "game_meat", "wolf_fang");
        Crafting.Outcome mid = Crafting.evaluate(p, id("cooking_meat"), b, 0, null);
        T.check(mid.problem() == CraftPlan.Problem.OK && mid.result().is(ModItems.GRILLED_MEAT.get()), "焼き肉ができない: " + mid.problem());
        BrewData d = BrewItem.data(mid.result());
        T.check(d.duration() == Math.round(CraftPlan.MEAL_TICKS * (1 - Crafting.MATERIALS.get(id("wolf_fang")).wear())) && d.boons().size() == 1 && d.boons().get(0).stat() == CardStat.ATTACK, "焼き肉の効き目: " + d);
        int mealLv = CraftPlan.rollLevel(CraftPlan.grid(Crafting.RECIPES.get(id("cooking_meat")), b.slots(), b.tiers(), Crafting.MATERIALS::get), 0, 10, null);   // 幅の真ん中(2026-11-16)
        long expect = Math.round(Baseline.data().cards().value(CardStat.ATTACK) * CraftPlan.MEAL_SCALE * CraftPlan.levelScale(mealLv) * 2.0 * 100);
        T.check(d.boons().get(0).pct() == Math.max(1, expect), "攻撃力の % : " + d.boons().get(0).pct() + " / " + expect);
        Crafting.Outcome o = Crafting.craft(p, id("cooking_meat"), b, 0);
        T.check(o.problem() == CraftPlan.Problem.OK, "作れない: " + o.problem());
        d = BrewItem.data(o.result());
        double atk = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        Brews.apply(p, RecipeDef.Kind.MEAL, d);
        MobEffectInstance e = p.getEffect(ModEffects.BOONS.get(CardStat.ATTACK));
        T.check(e != null && e.getAmplifier() == d.boons().get(0).pct() - 1 && e.getDuration() == d.duration(), "効き目の状態効果");
        T.near(p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE), atk * (1 + d.boons().get(0).pct() / 100.0), 1e-6, "攻撃力が上がる");
        // 回復薬
        BrewData heal = new BrewData(10, 0.3F, List.of(), 0, 0.5F);
        p.setHealth(1F);
        Brews.apply(p, RecipeDef.Kind.HEAL, heal);
        T.near(p.getHealth(), Math.min(p.getMaxHealth(), 1F + p.getMaxHealth() * 0.3F), 1e-3, "回復量");
        // 治療薬
        p.addEffect(new MobEffectInstance(ModEffects.POISON, 200));
        Brews.apply(p, RecipeDef.Kind.CURE, BrewData.EMPTY);
        T.check(!p.hasEffect(ModEffects.POISON), "毒が消えない");
        p.removeAllEffects();
        p.getInventory().clearContent();
        helper.succeed();
    }

    /** 採集ポイント: 採ると素材が入り、採り尽くした姿になって戻る予約が入る。採り尽くしは他の人にも効く。戻ると、また採れる。 */
    @GameTest(template = "empty")
    public static void gatherNodeYieldsAndRespawns(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "gather_a"), q = T.fakePlayer(helper, "gather_b");
        p.getInventory().clearContent();
        q.getInventory().clearContent();
        BlockPos rel = new BlockPos(2, 2, 2), pos = helper.absolutePos(rel);
        helper.setBlock(rel, ModBlocks.IRON_VEIN.get());
        for (ServerPlayer pl : List.of(p, q)) pl.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 4.5)));
        com.mmmo.playerclass.Progression.setLevel(p, 1);
        long exp0 = com.mmmo.playerclass.Progression.get(p).exp();
        T.check(Gathering.gather(p, pos) == Gathering.Result.OK, "採れない");
        T.check(p.getInventory().countItem(ModItems.IRON_ORE.get()) >= 1, "鉄鉱石が入らない");
        T.check(com.mmmo.playerclass.Progression.get(p).exp() > exp0 || com.mmmo.playerclass.Progression.get(p).level() > 1, "採集で経験値が入らない");
        T.check(com.mmmo.playerclass.LifeExp.amount(10, 10, com.mmmo.playerclass.LifeExp.CRAFT) > com.mmmo.playerclass.LifeExp.amount(10, 10, com.mmmo.playerclass.LifeExp.GATHER), "生産は採集より多い");
        BlockState s = helper.getLevel().getBlockState(pos);
        T.check(s.getValue(GatherNodeBlock.DEPLETED), "採り尽くした姿にならない");
        T.check(helper.getLevel().getBlockTicks().hasScheduledTick(pos, ModBlocks.IRON_VEIN.get()), "戻る予約が無い");
        T.check(Gathering.gather(q, pos) == Gathering.Result.DEPLETED && q.getInventory().countItem(ModItems.IRON_ORE.get()) == 0, "採り尽くしが共有されない");
        // 戻る(予約の tick を待たずに直接)
        s.tick(helper.getLevel(), pos, helper.getLevel().getRandom());
        T.check(!helper.getLevel().getBlockState(pos).getValue(GatherNodeBlock.DEPLETED), "戻らない");
        helper.runAfterDelay(Gathering.COOLDOWN + 1, () -> {
            T.check(Gathering.gather(q, pos) == Gathering.Result.OK && q.getInventory().countItem(ModItems.IRON_ORE.get()) >= 1, "戻った後に採れない");
            // 遠いと採れない
            helper.setBlock(rel, ModBlocks.IRON_VEIN.get());
            p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)).add(Gathering.REACH + 3, 0, 0));
            T.check(Gathering.gather(p, pos) == Gathering.Result.FAR, "遠くから採れた");
            p.getInventory().clearContent();
            q.getInventory().clearContent();
            helper.succeed();
        });
    }

    /**
     * 生産台: 全部の転移地点に 4 台ずつ。ロードストーンの南の着く所から、全部の台の隣へ歩いて行ける。NPC の立つ所に重ならない。
     * 台を開くと、離れるまで開いた系統を覚える。
     */
    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void stationsAtEveryTravelPoint(GameTestHelper helper) {
        List<CraftSites.Station> all = CraftSites.all();
        Map<String, Integer> per = new HashMap<>();
        for (CraftSites.Station s : all) per.merge(s.point(), 1, Integer::sum);
        T.check(all.size() == TravelPoints.PLAZAS.size() * CraftLine.values().length, "台の数: " + per);
        List<NpcDef> npcs = new ArrayList<>(NpcDefs.LOADER.all().values());
        for (CraftSites.Station s : all) {
            TravelPoints.Point pt = TravelPoints.plaza(s.point());
            Block want = ModBlocks.STATIONS.get(s.line().ordinal()).get();
            T.check(WorldShape.blockAt(s.x(), s.y(), s.z()).is(want), s + ": 台が無い");
            T.check(WorldShape.solid(WorldShape.blockAt(s.x(), s.y() - 1, s.z())), s + ": 床が無い");
            T.check(Paths.walk(new BlockPos(pt.x(), pt.y(), pt.z() + 1), s.x(), s.z(), 1) >= 0, s + ": 歩いて行けない");
            for (NpcDef n : npcs) T.check(Math.max(Math.abs(n.x() - s.x()), Math.abs(n.z() - s.z())) > 0 || Math.abs(n.y() - s.y()) > 2, s + ": NPC の立つ所");
        }
        // 開いた系統と、離れた時
        ServerPlayer p = T.fakePlayer(helper, "craft_open");
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
        p.moveTo(Vec3.atCenterOf(at).add(1, 0, 0));
        Crafting.open(p, CraftLine.JEWEL, at);
        T.check(Crafting.openLine(p) == CraftLine.JEWEL, "開いた系統");
        T.check(Crafting.state(p, CraftLine.JEWEL).recipes().size() == 6, "装飾のレシピ(基本 3・修練の装身具 3。2026-12-01)");
        p.moveTo(Vec3.atCenterOf(at).add(Crafting.USE_RANGE + 2, 0, 0));
        T.check(Crafting.openLine(p) == null, "離れても開いたまま");
        helper.succeed();
    }

    /** 採集ポイントの置き場所: リーフェとエルダの陸に置かれ、拠点・道の近くには無い。ほかの地域には無い。 */
    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void gatherSpotsInRiefeAndElda(GameTestHelper helper) {
        Map<Continent.Region, Integer> count = new HashMap<>();
        Map<String, Integer> kinds = new HashMap<>();
        for (int cx = -100; cx <= 40; cx++) {
            for (int cz = -110; cz <= 30; cz++) {
                int[] c = GatherSpots.candidate(cx, cz);
                if (c == null || !WorldShape.inside(c[0], c[1])) continue;
                int h = WorldShape.height(c[0], c[1]);
                BlockState b = WorldShape.blockAt(c[0], h + 1, c[1]);
                if (!(b.getBlock() instanceof GatherNodeBlock)) continue;
                Continent.Region r = Continent.regionAt(c[0], c[1]);
                count.merge(r, 1, Integer::sum);
                kinds.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath(), 1, Integer::sum);
                T.check(!WorldLayout.onRoad(c[0], c[1]), "道の上: " + c[0] + "," + c[1]);
                for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(c[0], c[1]) > s.radius(), "拠点 " + s.id() + " の中: " + c[0] + "," + c[1]);
            }
        }
        // リーフェもエルダと同じくらい(依頼者の指摘 2026-11-22「少なすぎ」。前は 257、エルダは 2664)
        T.check(count.getOrDefault(Continent.Region.RIEFE, 0) >= 1500 && count.getOrDefault(Continent.Region.ELDA, 0) >= 60, "数: " + count);
        T.check(count.keySet().stream().allMatch(r -> r == Continent.Region.RIEFE || r == Continent.Region.ELDA || r == Continent.Region.CALM || r == Continent.Region.NOCTE || r == Continent.Region.GLACIE), "ほかの地域にある: " + count);
        T.check(kinds.size() >= 8, "種類が揃わない: " + kinds);   // リーフェとエルダの 8 種(カルムは calmGatherSpots、グラシエは glacieGatherSpots)
        T.check(Arrays.stream(new String[] {"iron_vein", "oak_stump", "meadow_herbs"}).allMatch(kinds::containsKey), "リーフェの種類: " + kinds);
        helper.succeed();
    }

    /** カルムの採集ポイント: カルムの陸に 5 種が揃って置かれ、拠点・道の上には無い。荒野の素材は Lv20〜30 の主の素材。 */
    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void calmGatherSpots(GameTestHelper helper) {
        Map<String, Integer> kinds = new HashMap<>();
        int n = 0;
        for (int cx = -95; cx <= -15; cx++) {
            for (int cz = -160; cz <= -110; cz++) {
                int[] c = GatherSpots.candidate(cx, cz);
                if (c == null || !WorldShape.inside(c[0], c[1]) || Continent.regionAt(c[0], c[1]) != Continent.Region.CALM) continue;
                int h = WorldShape.height(c[0], c[1]);
                BlockState b = WorldShape.blockAt(c[0], h + 1, c[1]);
                if (!(b.getBlock() instanceof GatherNodeBlock)) continue;
                n++;
                kinds.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath(), 1, Integer::sum);
                T.check(!WorldLayout.onRoad(c[0], c[1]), "道の上: " + c[0] + "," + c[1]);
                for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(c[0], c[1]) > s.radius(), "拠点 " + s.id() + " の中: " + c[0] + "," + c[1]);
            }
        }
        T.check(n >= 60, "カルムの数: " + n);
        T.check(Arrays.stream(new String[] {"sunsteel_vein", "palm_stump", "glass_cluster", "desert_herbs", "salt_crust"}).allMatch(kinds::containsKey), "カルムの種類: " + kinds);
        for (String m : new String[] {"sunsteel_ore", "palm_timber", "desert_glass", "desert_herb", "dune_meat"}) {
            String json = T.resourceJson("/data/mmmo/rpg/materials/" + m + ".json").toString();
            T.check(json.contains("\"level_min\":20") && json.contains("\"level_max\":30"), m + " のレベルの幅: " + json);
        }
        helper.succeed();
    }

    /** ノクトの採集ポイント: ノクトの陸に 4 種が揃って置かれ、拠点・道の上には無い。泥炭の荒野は沼鉄、舟の墓場は糸杉。湿地の素材は Lv40〜50 の主の素材。肉は蛙と亀が落とす。 */
    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void noctGatherSpots(GameTestHelper helper) {
        Map<String, Integer> kinds = new HashMap<>();
        int n = 0;
        for (int cx = 28; cx <= 84; cx++) {
            for (int cz = -102; cz <= -32; cz++) {
                int[] c = GatherSpots.candidate(cx, cz);
                if (c == null || !WorldShape.inside(c[0], c[1]) || Continent.regionAt(c[0], c[1]) != Continent.Region.NOCTE) continue;
                int h = WorldShape.height(c[0], c[1]);
                BlockState b = WorldShape.blockAt(c[0], h + 1, c[1]);
                if (!(b.getBlock() instanceof GatherNodeBlock)) continue;
                n++;
                String kind = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
                kinds.merge(kind, 1, Integer::sum);
                T.check(!WorldLayout.onRoad(c[0], c[1]), "道の上: " + c[0] + "," + c[1]);
                for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(c[0], c[1]) > s.radius(), "拠点 " + s.id() + " の中: " + c[0] + "," + c[1]);
                for (WorldLayout.Zone zone : WorldLayout.NOCT_ZONES) {
                    if (!zone.contains(c[0], c[1])) continue;
                    if (zone.id().equals("noct_peat_moor")) T.check(kind.equals("bog_iron_vein"), "泥炭の荒野に " + kind);
                    if (zone.id().equals("noct_boat_graves")) T.check(kind.equals("cypress_stump"), "舟の墓場に " + kind);
                }
            }
        }
        T.check(n >= 60, "ノクトの数: " + n);
        T.check(Arrays.stream(new String[] {"bog_iron_vein", "jet_cluster", "cypress_stump", "marsh_herbs"}).allMatch(kinds::containsKey), "ノクトの種類: " + kinds);
        for (String m : new String[] {"bog_iron_ore", "cypress_timber", "mourning_jet", "marsh_herb", "marsh_meat"}) {
            String json = T.resourceJson("/data/mmmo/rpg/materials/" + m + ".json").toString();
            T.check(json.contains("\"level_min\":40") && json.contains("\"level_max\":50"), m + " のレベルの幅: " + json);
        }
        for (String mob : new String[] {"eye_toad", "coffin_turtle"}) {
            String json = T.resourceJson("/data/mmmo/loot_table/entities/" + mob + ".json").toString();
            T.check(json.contains("mmmo:marsh_meat"), mob + " の落とし物に沼獣の肉が無い");
        }
        helper.succeed();
    }

    /** グラシエの採集ポイント: グラシエの陸に 4 種が揃って置かれ、拠点・道の上には無い。山の素材は Lv30〜40 の主の素材。敵の素材の行がある。 */
    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void glacieGatherSpots(GameTestHelper helper) {
        Map<String, Integer> kinds = new HashMap<>();
        int n = 0;
        for (int cx = 4; cx <= 90; cx++) {
            for (int cz = -160; cz <= -100; cz++) {
                int[] c = GatherSpots.candidate(cx, cz);
                if (c == null || !WorldShape.inside(c[0], c[1]) || Continent.regionAt(c[0], c[1]) != Continent.Region.GLACIE) continue;
                int h = WorldShape.height(c[0], c[1]);
                BlockState b = WorldShape.blockAt(c[0], h + 1, c[1]);
                if (!(b.getBlock() instanceof GatherNodeBlock)) continue;
                n++;
                kinds.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath(), 1, Integer::sum);
                T.check(!WorldLayout.onRoad(c[0], c[1]), "道の上: " + c[0] + "," + c[1]);
                for (WorldLayout.Site s : WorldLayout.SITES) T.check(s.dist(c[0], c[1]) > s.radius(), "拠点 " + s.id() + " の中: " + c[0] + "," + c[1]);
            }
        }
        T.check(n >= 60, "グラシエの数: " + n);
        T.check(Arrays.stream(new String[] {"frost_vein", "ice_crystal", "fir_stump", "snow_herbs"}).allMatch(kinds::containsKey), "グラシエの種類: " + kinds);
        for (String m : new String[] {"frost_ore", "fir_timber", "frost_crystal", "snow_herb", "mountain_meat"}) {
            String json = T.resourceJson("/data/mmmo/rpg/materials/" + m + ".json").toString();
            T.check(json.contains("\"level_min\":30") && json.contains("\"level_max\":40"), m + " のレベルの幅: " + json);
        }
        for (String[] e : new String[][] {{"frost_wolf", "mmmo:frost_fang"}, {"ice_ibex", "mmmo:mountain_meat"}, {"snow_leopard", "mmmo:leopard_pelt"},
                {"frost_sprite", "mmmo:frost_petal"}, {"frozen_keeper", "mmmo:seal_key_shard"}, {"key_hunter", "mmmo:buyer_coin"},
                {"hunter_captain", "mmmo:buyer_coin"}, {"ice_ape", "mmmo:ape_ice"}, {"frost_wyvern", "mmmo:wyvern_scale"}, {"glacier_worm", "mmmo:worm_fang"}}) {
            String json = T.resourceJson("/data/mmmo/loot_table/entities/" + e[0] + ".json").toString();
            T.check(json.contains(e[1]), e[0] + " の落とし物に " + e[1] + " が無い");
        }
        helper.succeed();
    }

    /** 落とし物: 素材の敵の行(肉・粘液)が落とし物の表に入っている。 */
    @GameTest(template = "empty")
    public static void mobsDropCookingMaterials(GameTestHelper helper) {
        for (String[] e : new String[][] {{"plains_wolf", "mmmo:game_meat"}, {"horned_boar", "mmmo:game_meat"}, {"meadow_slime", "mmmo:slime_gel"}, {"horned_deer", "mmmo:venison"}}) {
            String json = T.resourceJson("/data/mmmo/loot_table/entities/" + e[0] + ".json").toString();
            T.check(json.contains(e[1]), e[0] + " の落とし物に " + e[1] + " が無い");
        }
        T.check(Optional.ofNullable(Crafting.MATERIALS.get(id("fish"))).map(m -> m.matches(new ItemStack(net.minecraft.world.item.Items.SALMON))).orElse(false), "釣りの魚が素材にならない");
        // 素材を落とさなかった 13 体に新しい素材(依頼者の指示 2026-12-14「無かったモンスターには新しいドロップアイテムつくってつけて」): 落とし物の表と素材の登録
        for (String[] e : new String[][] {{"goblin", "goblin_tooth"}, {"golden_chicken", "golden_feather"}, {"horn_beetle", "beetle_horn"}, {"queen_spider", "queen_silk"}, {"wander_knight", "knight_plume"}, {"fist_twin", "fist_core"}, {"orchestra_violin", "violin_string"}, {"orchestra_horn", "horn_reed"}, {"orchestra_harp", "harp_chime"}, {"ash_page", "ember_page"}, {"page_scribe", "bone_quill"}, {"coin_bone_hound", "coin_bone"}, {"ash_bone_guard", "ash_bone"}}) {
            T.check(T.resourceJson("/data/mmmo/loot_table/entities/" + e[0] + ".json").toString().contains("mmmo:" + e[1]), e[0] + " の落とし物に " + e[1] + " が無い");
            T.check(Crafting.MATERIALS.get(id(e[1])) != null, e[1] + " が素材でない");
        }
        // 雑魚・精鋭は全部、何かの素材を落とす(2026-12-14。依頼者の選択「13体全部に足す」)。ボスは報酬が別にあるので見ない
        for (var en : com.mmmo.mob.MobDefs.LOADER.defaults().entrySet()) {
            var role = en.getValue().role();
            if (role != com.mmmo.core.balance.MobRole.MINION && role != com.mmmo.core.balance.MobRole.ELITE) continue;
            String path = "/data/mmmo/loot_table/entities/" + en.getKey().getPath() + ".json";
            T.check(ProgressionGameTests.class.getResource(path) != null && T.resourceJson(path).toString().contains("\"mmmo:"), en.getKey().getPath() + " が素材を落とさない");
        }
        helper.succeed();
    }

    /** 薬は投げて使う(依頼者の指示 2026-11-17: ダンまちの MOD と同じ方式)。1 本減り、割れると投げた本人だけに効く。料理は食べる。 */
    @GameTest(template = "empty")
    public static void potionsAreThrown(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "throwpot");
        ServerPlayer other = T.fakePlayer(helper, "throwpot2");
        ItemStack pot = new ItemStack(ModItems.HEAL_TONIC.get(), 2);
        pot.set(com.mmmo.core.registry.ModDataComponents.BREW.get(), new com.mmmo.craft.BrewData(1, 0.5F, java.util.List.of(), 0, 1F));
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pot);
        p.getCooldowns().removeCooldown(ModItems.HEAL_TONIC.get());
        int before = helper.getLevel().getEntitiesOfClass(com.mmmo.craft.ThrownBrew.class, p.getBoundingBox().inflate(8)).size();
        pot.use(helper.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        T.check(p.getMainHandItem().getCount() == 1, "投げても減らない");
        var thrown = helper.getLevel().getEntitiesOfClass(com.mmmo.craft.ThrownBrew.class, p.getBoundingBox().inflate(8));
        T.check(thrown.size() == before + 1, "投げた薬が出ない");
        T.check(p.getCooldowns().isOnCooldown(ModItems.HEAL_TONIC.get()), "投げた後の待ちが無い");
        p.setHealth(p.getMaxHealth() * 0.2F);
        other.setHealth(other.getMaxHealth() * 0.2F);
        float hp = p.getHealth(), otherHp = other.getHealth();
        com.mmmo.craft.ThrownBrew t = thrown.get(thrown.size() - 1);
        t.setPos(other.position());
        t.breakOn();
        T.check(p.getHealth() > hp, "割れても投げた本人に効かない");
        T.check(other.getHealth() == otherHp, "投げた本人以外に効いた");
        T.check(t.isRemoved(), "割れた薬が残る");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.succeed();
    }

    /** 生産盤は 3×3: メイン 1・サブ 1・材料 7 まで、置く場所は自由(依頼者の指示 2026-11-23)。触媒の向きは 3×3 で数える。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void craftGridFreePlacement(GameTestHelper helper) {
        RecipeDef sword = Crafting.RECIPES.get(id("smith_sword"));
        List<ResourceLocation> cells = new ArrayList<>(java.util.Collections.nCopies(CraftPlan.SIZE, (ResourceLocation) null));
        List<Integer> tiers = new ArrayList<>(java.util.Collections.nCopies(CraftPlan.SIZE, 1));
        cells.set(8, id("sylvan_ore"));          // メインは右下
        cells.set(0, second("sylvan_ore"));      // サブは左上
        cells.set(4, id("tree_sap"));            // 触媒(触れている材料 +40%)は真ん中
        for (int k : new int[] {1, 2, 3, 5, 6, 7}) cells.set(k, id("wolf_fang"));
        CraftPlan.Plan p = CraftPlan.grid(sword, cells, tiers, Crafting.MATERIALS::get);
        T.check(p.ok() && p.ingredients() == 7 && id("sylvan_ore").equals(p.main()) && second("sylvan_ore").equals(p.second()), "置けない: " + p.problem());
        T.check(p.uses().get(id("wolf_fang")) == 6 && p.uses().get(id("sylvan_ore")) == sword.count(), "使う数");
        T.check(CraftPlan.affects(MaterialDef.TOUCHING, 4, 1) && CraftPlan.affects(MaterialDef.TOUCHING, 4, 7) && !CraftPlan.affects(MaterialDef.TOUCHING, 4, 2), "触れている = 上下左右");
        T.check(CraftPlan.affects(MaterialDef.RIGHT, 3, 5) && !CraftPlan.affects(MaterialDef.RIGHT, 3, 2), "右 = 同じ段の右");
        // 素材 3 つ目は置けない
        List<ResourceLocation> three = new ArrayList<>(cells);
        three.set(2, id("sylvan_ore"));
        T.check(CraftPlan.grid(sword, three, tiers, Crafting.MATERIALS::get).problem() == CraftPlan.Problem.WRONG_SLOT, "メインが 2 つ置けた");
        // サブなし
        List<ResourceLocation> noSecond = new ArrayList<>(cells);
        noSecond.set(0, id("wolf_fang"));
        T.check(CraftPlan.grid(sword, noSecond, tiers, Crafting.MATERIALS::get).problem() == CraftPlan.Problem.NO_SECOND, "サブなしで作れた");
        // 盤の合図(9 マス、主の素材は ★)
        Crafting.Board b = Crafting.parse(java.util.Arrays.asList("", "", "mmmo:sylvan_ore@3", "", "", "", "", "", "mmmo:oak_timber@2"));
        T.check(b.slots().size() == 9 && b.tiers().get(2) == 3 && b.tiers().get(8) == 2 && id("sylvan_ore").equals(b.slots().get(2)), "合図の読み方");
        helper.succeed();
    }
}
