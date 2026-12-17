package com.mmmo.craft;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 生産(P4。作る物はレシピで選ぶ。盤は Wynncraft 式: 素材 1 枠 + 材料 6 枠。依頼者の指示 2026-11-15)。生産台を「使う」と開き(open)、
 * 盤の見込み(PREVIEW)と作る(CRAFT)はここが判定する。強さは素材の★と材料で決まり、作るたびにばらつく(仲間の加勢は廃止)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Crafting {

    public static final RpgJsonLoader<MaterialDef> MATERIALS = new RpgJsonLoader<>("materials", MaterialDef.CODEC, Map.of());
    public static final RpgJsonLoader<RecipeDef> RECIPES = new RpgJsonLoader<>("recipes", RecipeDef.CODEC, Map.of());

    /** 生産台から離れてよい距離。 */
    public static final double USE_RANGE = 6.0;
    /** 採集で取れる主の素材の★の割合(★1・★2・★3。Wynncraft の 89%・10%・1%)。 */
    public static final double[] TIER_ODDS = {0.89, 0.10, 0.01};

    private record Open(CraftLine line, BlockPos pos, ResourceKey<Level> dim) {}

    private static final Map<UUID, Open> OPEN = new HashMap<>();

    /** 作った結果(cost = 材料が削る耐久・効く時間の割合)。 */
    public record Outcome(CraftPlan.Problem problem, ItemStack result, double cost) {}

    private Crafting() {}

    // ---- 熟練

    public static CraftLog log(Player p) {
        return p.getData(ModAttachments.CRAFT);
    }

    public static int levelOf(Player p, CraftLine line) {
        return log(p).levelOf(line);
    }

    public static void addExp(Player p, CraftLine line, int amount) {
        p.setData(ModAttachments.CRAFT, log(p).plus(line, amount));
    }

    // ---- 素材

    /** 素材の★(1〜3。印が無ければ★1)。 */
    public static int tierOf(ItemStack s) {
        Integer t = s.get(ModDataComponents.TIER.get());
        return t == null ? 1 : Math.max(1, Math.min(3, t));
    }

    /** ★を付ける(★1 は印を付けない = 落とし物の素材と重なる)。 */
    public static ItemStack withTier(ItemStack s, int tier) {
        if (tier > 1) s.set(ModDataComponents.TIER.get(), Math.min(3, tier));
        else s.remove(ModDataComponents.TIER.get());
        return s;
    }

    /** 採集の★の抽選。 */
    public static int rollTier(net.minecraft.util.RandomSource rnd) {
        double r = rnd.nextDouble();
        return r < TIER_ODDS[2] ? 3 : r < TIER_ODDS[2] + TIER_ODDS[1] ? 2 : 1;
    }

    /** そのアイテムが主の素材か。 */
    public static boolean isMain(ItemStack s) {
        for (MaterialDef m : MATERIALS.all().values()) if (m.role() == MaterialDef.Role.MAIN && m.matches(s)) return true;
        return false;
    }

    /** 持ち物と銀行の素材倉庫の、その素材の数(tier = 0 なら★を問わない。倉庫も生産台から使える: 依頼者の指示 2026-11-26)。 */
    public static int owned(Player p, MaterialDef m, int tier) {
        long n = carried(p, m, tier) + banked(p, m, tier);
        return (int) Math.min(Integer.MAX_VALUE, n);
    }

    /** 持ち物の中の数。 */
    public static int carried(Player p, MaterialDef m, int tier) {
        int n = 0;
        Inventory inv = p.getInventory();
        for (int k = 0; k < inv.items.size(); k++) {
            ItemStack s = inv.items.get(k);
            if (m.matches(s) && (tier == 0 || tierOf(s) == tier)) n += s.getCount();
        }
        return n;
    }

    /** 素材倉庫の中の数。 */
    public static long banked(Player p, MaterialDef m, int tier) {
        long n = 0;
        for (com.mmmo.economy.MaterialBank.Entry e : p.getData(ModAttachments.MATERIAL_BANK).entries())
            if ((tier == 0 || e.tier() == tier) && bankMatches(m, e)) n += e.count();
        return n;
    }

    private static boolean bankMatches(MaterialDef m, com.mmmo.economy.MaterialBank.Entry e) {
        ItemStack probe = com.mmmo.economy.MaterialBank.stackOf(com.mmmo.economy.MaterialBank.NEW.plus(e.item(), e.tier(), 1), e.item(), e.tier(), 1);
        return !probe.isEmpty() && m.matches(probe);
    }

    public static int owned(Player p, MaterialDef m) {
        return owned(p, m, 0);
    }

    /** 持ち物から素材を n 個減らす(足りない分は素材倉庫から。合わせて足りなければ減らさず false)。 */
    private static boolean take(Player p, MaterialDef m, int n, int tier) {
        if (owned(p, m, tier) < n) return false;
        Inventory inv = p.getInventory();
        int left = n;
        for (int k = 0; k < inv.items.size() && left > 0; k++) {
            ItemStack s = inv.items.get(k);
            if (!m.matches(s) || tier != 0 && tierOf(s) != tier) continue;
            int t = Math.min(left, s.getCount());
            s.shrink(t);
            left -= t;
        }
        inv.setChanged();
        // 持ち物で足りない分は素材倉庫から(2026-11-26)
        if (left > 0) {
            com.mmmo.economy.MaterialBank bank = p.getData(ModAttachments.MATERIAL_BANK);
            for (com.mmmo.economy.MaterialBank.Entry e : bank.entries()) {
                if (left <= 0) break;
                if (tier != 0 && e.tier() != tier || !bankMatches(m, e)) continue;
                long t = Math.min(left, e.count());
                bank = bank.plus(e.item(), e.tier(), -t);
                left -= (int) t;
            }
            p.setData(ModAttachments.MATERIAL_BANK, bank);
        }
        return true;
    }

    /**
     * 盤(3×3 の 9 マス。依頼者の指示 2026-11-23: メイン 1・サブ 1・補助 7 まで、置く場所は自由)。tiers = マスごとの★(主の素材だけ使う)。
     * speed = 作る武器の攻撃速度(−1 遅い・0 普通・+1 速い。今は使わず、作る時に乱数)。
     */
    public record Board(List<ResourceLocation> slots, List<Integer> tiers, int speed) {
        /** 前の盤の形(枠 0 = 素材、1〜6 = 材料)から(テスト用)。 */
        public Board(List<ResourceLocation> slots, int tier) {
            this(slots, tier, null, 1, 0);
        }

        /** 前の盤の形 + 2 つ目の素材から(テスト用。CraftPlan.legacyGrid)。 */
        public Board(List<ResourceLocation> slots, int tier, @javax.annotation.Nullable ResourceLocation second, int tier2, int speed) {
            this(CraftPlan.legacyGrid(slots, second), CraftPlan.legacyTiers(tier, tier2), speed);
        }
    }

    /** 「ID@★」を読む(★は 1〜3)。 */
    private static int tierOf(String s) {
        if (!s.contains("@")) return 1;
        try {
            return Math.max(1, Math.min(3, Integer.parseInt(s.substring(s.indexOf('@') + 1))));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    /** 盤の合図を読む(9 マス。主の素材は「ID@★」)。 */
    public static Board parse(List<String> board) {
        List<ResourceLocation> out = new ArrayList<>(CraftPlan.SIZE);
        List<Integer> tiers = new ArrayList<>(CraftPlan.SIZE);
        for (int k = 0; k < CraftPlan.SIZE; k++) {
            String s = k < board.size() && board.get(k) != null ? board.get(k) : "";
            int tier = 1;
            if (s.contains("@")) {
                tier = tierOf(s);
                s = s.substring(0, s.indexOf('@'));
            }
            out.add(s.isEmpty() ? null : ResourceLocation.tryParse(s));
            tiers.add(tier);
        }
        return new Board(out, tiers, 0);
    }

    /** 素材の枠の合図(「素材の ID@★」)。 */
    public static String mainKey(ResourceLocation id, int tier) {
        return id + "@" + tier;
    }

    /** そのレシピを作れる人か(限定のレシピは決まった依頼を終えた人だけ、レシピ書のレシピは読んで覚えた人だけ)。 */
    public static boolean known(ServerPlayer p, ResourceLocation id, RecipeDef r) {
        if (r.book() && !log(p).knows(id.toString())) return false;
        return r.unlock().isEmpty() || com.mmmo.quest.QuestRunner.log(p).state(r.unlock().get()) == com.mmmo.quest.QuestLog.DONE;
    }

    public static boolean known(ServerPlayer p, RecipeDef r) {
        for (Map.Entry<ResourceLocation, RecipeDef> e : RECIPES.all().entrySet()) if (e.getValue() == r) return known(p, e.getKey(), r);
        return false;
    }

    /** レシピ書を読む。結果: OK・UNKNOWN(無いレシピ)・KNOWN(もう覚えている)。 */
    public enum Learn { OK, UNKNOWN, KNOWN }

    public static Learn learn(ServerPlayer p, String recipe) {
        ResourceLocation id = ResourceLocation.tryParse(recipe);
        if (id == null || RECIPES.get(id) == null) return Learn.UNKNOWN;
        if (log(p).knows(id.toString())) return Learn.KNOWN;
        p.setData(ModAttachments.CRAFT, log(p).learn(id.toString()));
        return Learn.OK;
    }

    // ---- 見込みと作る

    /** 盤から、できる物を決める(素材は減らさない)。rnd が null なら真ん中の値(見込み)。level = 選んだレベル(0 = 自分のレベル)。 */
    public static Outcome evaluate(ServerPlayer p, ResourceLocation recipeId, Board board, int level, @javax.annotation.Nullable net.minecraft.util.RandomSource rnd) {
        return evaluate(p, recipeId, board, level, rnd, true);
    }

    /** needOwned = 素材の数を確かめるか(鍛冶のミニゲームの終わりは、始めに減らした後なので確かめない。2026-12-11)。 */
    public static Outcome evaluate(ServerPlayer p, ResourceLocation recipeId, Board board, int level, @javax.annotation.Nullable net.minecraft.util.RandomSource rnd, boolean needOwned) {
        RecipeDef r = RECIPES.get(recipeId);
        Item item = r == null ? Items.AIR : BuiltInRegistries.ITEM.get(r.result());
        if (r == null || item == Items.AIR || !known(p, recipeId, r)) return new Outcome(CraftPlan.Problem.WRONG_MAIN, ItemStack.EMPTY, 0);
        CraftPlan.Plan plan = CraftPlan.grid(r, board.slots(), board.tiers(), MATERIALS::get);
        if (!plan.ok()) return new Outcome(plan.problem(), ItemStack.EMPTY, 0);
        // 熟練で素材の段を開ける(2026-11-22)
        int skill = levelOf(p, r.line());
        for (ResourceLocation used : plan.uses().keySet()) {
            MaterialDef m = MATERIALS.get(used);
            if (m != null && CraftPlan.skillNeed(m) > skill) return new Outcome(CraftPlan.Problem.SKILL, ItemStack.EMPTY, 0);
        }
        double skillBonus = CraftPlan.skillBonus(skill);
        int lv = CraftPlan.rollLevel(plan, level, Progression.get(p).level(), rnd);   // 選んだ幅の中の乱数(Wynncraft。2026-11-16)
        ItemStack out = new ItemStack(item);
        if (com.mmmo.loot.TrainingGear.is(out)) {
            // 修練の装身具: レベルの要求・主の数値・行の無い物(経験値だけ。loot/TrainingGear。2026-12-01)
            out.set(ModDataComponents.GEAR.get(), com.mmmo.loot.GearData.of(1, com.mmmo.core.balance.GearRarity.NORMAL, 0F, List.of(), List.of(), com.mmmo.loot.GearData.MAX_DURABILITY));
            out.set(ModDataComponents.CRAFTED.get(), true);
            if (rnd != null) out.set(ModDataComponents.MAKER.get(), p.getGameProfile().getName());
        } else if (r.kind() == RecipeDef.Kind.GEAR) {
            com.mmmo.loot.GearData made = CraftPlan.gear(Baseline.data(), plan, lv, rnd);
            // 熟練の上乗せ: 主の数値の上がり幅(2026-11-22)
            made = com.mmmo.loot.GearData.of(made.level(), made.rarity(), (float) (made.bonus() + skillBonus), made.rolls(), made.affixes(), made.durability());
            // 武器に付かない追加効果(最大体力)は除く(依頼者の指示 2026-11-24)
            int group = com.mmmo.loot.GearGen.group(com.mmmo.loot.Gear.slotOf(out));
            made = com.mmmo.loot.GearData.of(made.level(), made.rarity(), made.bonus(), made.rolls(), com.mmmo.loot.GearGen.allowedLines(made.affixes(), group), made.durability());
            // 盾は最大体力だけ(材料の追加効果の行は付けない。依頼者の決定 2026-11-17)
            if (item == Items.SHIELD) made = com.mmmo.loot.GearData.of(made.level(), made.rarity(), made.bonus(), made.rolls(), java.util.List.of(), made.durability());
            out.set(ModDataComponents.GEAR.get(), made);
            out.set(ModDataComponents.CRAFTED.get(), true);   // 製作品(レア度は無い)
            if (rnd != null) out.set(ModDataComponents.MAKER.get(), p.getGameProfile().getName());   // 銘(作り手の名前。2026-11-23)
            if (rnd != null) com.mmmo.passive.Passives.onCraft(p, com.mmmo.passive.Passives.allStar3(plan.main(), plan.tier(), plan.second(), plan.tier2()));
            Map<String, Integer> req = CraftPlan.requirements(board.slots(), MATERIALS::get);
            if (!req.isEmpty()) out.set(ModDataComponents.GEAR_REQ.get(), req);   // 要求ステータス(Wynncraft。2026-11-16)
            // 製作の地域の武器は地域の属性(combat/element/Elements)
            com.mmmo.combat.element.Element el = com.mmmo.combat.element.Elements.craftedRegion(r.result().getPath());
            if (el != null && item instanceof com.mmmo.combat.weapon.WeaponItem) com.mmmo.combat.element.Elements.set(out, el, com.mmmo.combat.element.Elements.CRAFTED_SHARE);
            if (el != null && item instanceof com.mmmo.loot.GearArmorItem) com.mmmo.combat.element.Elements.craftedArmor(out, el);
            // 武器の攻撃速度: Wynncraft の製作品の武器と同じく 遅い・普通・速い の乱数(選べない。依頼者の指示 2026-11-16)。1 撃の数値で揃える。見込みは普通
            int speed = rnd == null ? 0 : rollSpeed(rnd);
            if (item instanceof com.mmmo.combat.weapon.WeaponItem && speed != 0) out.set(ModDataComponents.CRAFT_SPEED.get(), speed);
            float rate = CraftPlan.wearRate(plan);
            if (rate > 1.0001F) out.set(ModDataComponents.WEAR_RATE.get(), rate);
        } else {
            // 熟練の上乗せ: 効き目 ×(1 + 上乗せ)(2026-11-22)
            BrewData b = CraftPlan.brew(Baseline.data(), r, plan, lv, rnd);
            List<BrewData.Boon> boons = new ArrayList<>();
            for (BrewData.Boon x : b.boons()) boons.add(new BrewData.Boon(x.stat(), net.minecraft.util.Mth.clamp((int) Math.round(x.pct() * (1 + skillBonus)), 1, 255)));
            out.set(ModDataComponents.BREW.get(), new BrewData(b.level(), (float) (b.power() * (1 + skillBonus)), List.copyOf(boons), b.duration(), b.quality()));
        }
        if (needOwned) for (Map.Entry<ResourceLocation, Integer> e : plan.uses().entrySet()) {
            MaterialDef m = MATERIALS.get(e.getKey());
            if (m == null || owned(p, m, tierFor(plan, e.getKey())) < e.getValue()) return new Outcome(CraftPlan.Problem.LACKING, out, plan.cost());
        }
        return new Outcome(CraftPlan.Problem.OK, out, plan.cost());
    }

    /** 作る武器の攻撃速度の段(−1 遅い・0 普通・+1 速い を同じ確率で)。 */
    public static int rollSpeed(net.minecraft.util.RandomSource rnd) {
        return rnd.nextInt(3) - 1;
    }

    /** 要求ステータスの文字(「str:7,def:3」)。 */
    public static String reqText(Map<String, Integer> req) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, Integer> e : new java.util.TreeMap<>(req).entrySet()) {
            if (b.length() > 0) b.append(',');
            b.append(e.getKey()).append(':').append(e.getValue());
        }
        return b.toString();
    }

    /** 盤の素材の★(1 つ目・2 つ目)。材料は 0。 */
    private static int tierFor(CraftPlan.Plan plan, ResourceLocation id) {
        if (id.equals(plan.main())) return plan.tier();
        if (id.equals(plan.second())) return plan.tier2();
        return 0;
    }

    /** 作る(素材を減らし、できた物を持ち物へ。熟練の経験を足す)。生産台の近さは確かめない(act が確かめる)。 */
    public static Outcome craft(ServerPlayer p, ResourceLocation recipeId, Board board, int level) {
        Outcome o = evaluate(p, recipeId, board, level, p.getRandom());
        if (o.problem() != CraftPlan.Problem.OK) return o;
        RecipeDef r = RECIPES.get(recipeId);
        CraftPlan.Plan plan = CraftPlan.grid(r, board.slots(), board.tiers(), MATERIALS::get);
        ResourceLocation main = plan.main();
        for (Map.Entry<ResourceLocation, Integer> e : plan.uses().entrySet())
            take(p, MATERIALS.get(e.getKey()), e.getValue(), tierFor(plan, e.getKey()));
        ItemStack give = o.result().copy();
        if (!p.getInventory().add(give) && !give.isEmpty()) p.drop(give, false);
        addExp(p, r.line(), CraftPlan.exp(r, plan));
        com.mmmo.title.Titles.add(p, com.mmmo.title.Titles.CRAFT, 1);   // 称号(2026-11-25)
        MaterialDef mm = main == null ? null : MATERIALS.get(main);
        if (mm != null) com.mmmo.playerclass.LifeExp.grant(p, mm.levelMin(), com.mmmo.playerclass.LifeExp.CRAFT);   // 戦闘以外の経験値(2026-11-23)
        p.level().playSound(null, p.blockPosition(), r.line() == CraftLine.SMITH ? SoundEvents.ANVIL_USE : SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.PLAYERS, 0.7F, 1.0F);
        return o;
    }

    /** 鍛冶のミニゲームの始め: 作れるかを確かめて素材を減らす(できた物は渡さない。途中でやめたら素材は戻らない: 依頼者の決定 2026-12-11)。 */
    public static Outcome begin(ServerPlayer p, ResourceLocation recipeId, Board board, int level) {
        Outcome o = evaluate(p, recipeId, board, level, null);
        if (o.problem() != CraftPlan.Problem.OK) return o;
        RecipeDef r = RECIPES.get(recipeId);
        CraftPlan.Plan plan = CraftPlan.grid(r, board.slots(), board.tiers(), MATERIALS::get);
        for (Map.Entry<ResourceLocation, Integer> e : plan.uses().entrySet())
            take(p, MATERIALS.get(e.getKey()), e.getValue(), tierFor(plan, e.getKey()));
        return o;
    }

    /** レシピ(無ければ null)。 */
    public static RecipeDef recipe(ResourceLocation id) {
        return RECIPES.get(id);
    }

    /** 主の素材の★(盤の 1 つ目。鍛冶のミニゲームの難しさ)。 */
    public static int mainTier(ResourceLocation recipeId, Board board) {
        RecipeDef r = RECIPES.get(recipeId);
        if (r == null) return 1;
        CraftPlan.Plan plan = CraftPlan.grid(r, board.slots(), board.tiers(), MATERIALS::get);
        return plan.ok() ? Math.max(1, plan.tier()) : 1;
    }

    /** 主の素材のレベルの下(製作のミニゲームの難しさ。2026-12-18)。盤が揃っていなければ 1。 */
    public static int mainLevel(ResourceLocation recipeId, Board board) {
        RecipeDef r = RECIPES.get(recipeId);
        if (r == null) return 1;
        CraftPlan.Plan plan = CraftPlan.grid(r, board.slots(), board.tiers(), MATERIALS::get);
        return plan.ok() ? Math.max(1, plan.levelMin()) : 1;
    }

    /** 鍛冶のミニゲームの終わり: 素材は begin で減らしてある。出来(grade)とひびを掛けて渡し、熟練の経験を足す。 */
    public static Outcome finishForged(ServerPlayer p, ResourceLocation recipeId, Board board, int level, int grade, int cracks) {
        Outcome o = evaluate(p, recipeId, board, level, p.getRandom(), false);
        if (o.problem() != CraftPlan.Problem.OK) return o;
        RecipeDef r = RECIPES.get(recipeId);
        CraftPlan.Plan plan = CraftPlan.grid(r, board.slots(), board.tiers(), MATERIALS::get);
        ItemStack give = com.mmmo.craft.forge.Forging.applyGrade(o.result().copy(), grade, cracks, p.getRandom());
        ItemStack shown = give.copy();
        if (!p.getInventory().add(give) && !give.isEmpty()) p.drop(give, false);
        addExp(p, r.line(), (int) Math.round(CraftPlan.exp(r, plan) * com.mmmo.craft.forge.Forging.expMult(grade)));
        com.mmmo.title.Titles.add(p, com.mmmo.title.Titles.CRAFT, 1);
        MaterialDef mm = plan.main() == null ? null : MATERIALS.get(plan.main());
        if (mm != null) com.mmmo.playerclass.LifeExp.grant(p, mm.levelMin(), com.mmmo.playerclass.LifeExp.CRAFT);
        return new Outcome(CraftPlan.Problem.OK, shown, o.cost());
    }

    // ---- 画面

    /** 生産台を開く。 */
    public static void open(ServerPlayer p, CraftLine line, BlockPos pos) {
        OPEN.put(p.getUUID(), new Open(line, pos.immutable(), p.level().dimension()));
        PacketDistributor.sendToPlayer(p, state(p, line));
    }

    /** 開いている生産台の系統(開いていない・離れたら null)。 */
    public static CraftLine openLine(ServerPlayer p) {
        Open o = OPEN.get(p.getUUID());
        if (o == null || o.dim() != p.level().dimension() || p.position().distanceToSqr(o.pos().getCenter()) > USE_RANGE * USE_RANGE) return null;
        return o.line();
    }

    /** 全部の素材の説明(製作台の外の説明用。MaterialInfoPayload)。 */
    public static MaterialInfoPayload materialInfo() {
        List<MaterialInfoPayload.Entry> out = new ArrayList<>();
        MATERIALS.all().forEach((id, m) -> {
            String icon = BuiltInRegistries.ITEM.getKey(m.iconItem()).toString();
            String affix = m.linesText(com.mmmo.core.balance.Baseline.data()), buff = m.buff().map(b -> b.getSerializedName()).orElse("");
            CraftStatePayload.Mat mat = m.role() == MaterialDef.Role.MAIN
                    ? new CraftStatePayload.Mat(id.toString(), icon, 0, m.role().ordinal(), m.group(), m.levelMin(), m.levelMax(), affix, buff, (float) m.mult(), 0F, 1, m.pos(), "", "")
                    : new CraftStatePayload.Mat(id.toString(), icon, 0, m.role().ordinal(), m.group(), m.level(), m.levelMax(), affix, buff,
                            (float) m.mult(), (float) CraftPlan.cost(m), m.stars(), m.pos(), String.join(",", m.crafts()), reqText(m.req()));
            out.add(new MaterialInfoPayload.Entry(m.item(), mat));
        });
        return new MaterialInfoPayload(List.copyOf(out));
    }

    /** 入った時(player あり)と /reload の時(全員)に、素材の説明を送る。 */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onDatapackSync(net.neoforged.neoforge.event.OnDatapackSyncEvent event) {
        MaterialInfoPayload payload = materialInfo();
        if (event.getPlayer() != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(event.getPlayer(), payload);
        else for (ServerPlayer p : event.getPlayerList().getPlayers()) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, payload);
    }

    public static CraftStatePayload state(ServerPlayer p, CraftLine line) {
        CraftLog log = log(p);
        int exp = log.expOf(line), level = log.levelOf(line);
        boolean capped = level >= log.capOf(line);
        List<CraftStatePayload.Recipe> recipes = new ArrayList<>();
        RECIPES.all().forEach((id, r) -> {
            if (r.line() == line && known(p, id, r)) recipes.add(new CraftStatePayload.Recipe(id.toString(), r.result().toString(), r.group(), r.count(), r.kind().getSerializedName(), r.material().map(ResourceLocation::toString).orElse(""), CraftPlan.secondGroup(r)));
        });
        recipes.sort((a, b) -> a.id().compareTo(b.id()));
        List<CraftStatePayload.Mat> mats = new ArrayList<>();
        MATERIALS.all().forEach((id, m) -> {
            String icon = BuiltInRegistries.ITEM.getKey(m.iconItem()).toString();
            String affix = m.linesText(com.mmmo.core.balance.Baseline.data()), buff = m.buff().map(b -> b.getSerializedName()).orElse("");
            if (m.role() == MaterialDef.Role.MAIN) {
                // 主の素材は★ごとに分けて出す
                for (int t = 1; t <= 3; t++) {
                    int n = owned(p, m, t);
                    if (n > 0) mats.add(new CraftStatePayload.Mat(mainKey(id, t), icon, n, m.role().ordinal(), m.group(), m.levelMin(), m.levelMax(), affix, buff,
                            (float) m.mult(), 0F, t, m.pos(), "", ""));
                }
                return;
            }
            int n = owned(p, m);
            // 補助・触媒: min = 材料のレベル、tier = ★(2026-11-16)
            if (n > 0) mats.add(new CraftStatePayload.Mat(id.toString(), icon, n, m.role().ordinal(), m.group(), m.level(), m.levelMax(), affix, buff,
                    (float) m.mult(), (float) CraftPlan.cost(m), m.stars(), m.pos(), String.join(",", m.crafts()), reqText(m.req())));
        });
        mats.sort((a, b) -> a.role() != b.role() ? Integer.compare(a.role(), b.role()) : a.id().compareTo(b.id()));
        return new CraftStatePayload(line.id(), level, capped ? 0 : CraftLog.into(exp), capped ? 0 : CraftLog.need(level), Progression.get(p).level(),
                List.copyOf(recipes), List.copyOf(mats), log.sub(), log.capOf(line), subCost(p, line));
    }

    /** その系統をサブジョブにする費用(初めて選ぶのは無料、変えるのは振り直しと同じ式。今のサブジョブなら 0)。 */
    public static long subCost(ServerPlayer p, CraftLine line) {
        CraftLog log = log(p);
        if (log.sub().isEmpty() || log.sub().equals(line.id())) return 0;
        return com.mmmo.core.balance.Baseline.respecCost(com.mmmo.core.balance.Baseline.data(), Progression.get(p).level(), log.changes() + 1);
    }

    /** サブジョブにする(生産台で。依頼者の決定 2026-11-14)。できたら true。 */
    public static boolean setSub(ServerPlayer p, CraftLine line) {
        CraftLog log = log(p);
        if (line.id().equals(log.sub())) return false;
        long cost = subCost(p, line);
        if (!com.mmmo.economy.Money.spend(p, cost)) {
            p.displayClientMessage(Component.translatable("mmmo.shop.poor"), true);
            return false;
        }
        p.setData(ModAttachments.CRAFT, log.withSub(line));
        p.sendSystemMessage(Component.translatable("mmmo.craft.sub_set", Component.translatable("craft.mmmo.line." + line.id())));
        return true;
    }

    /** 合図の受け口。 */
    public static void act(ServerPlayer p, int kind, String recipe, List<String> board, int level) {
        if (kind == CraftActionPayload.CLOSE) {
            OPEN.remove(p.getUUID());
            return;
        }
        CraftLine line = openLine(p);
        if (kind == CraftActionPayload.SUBJOB) {
            if (line != null && setSub(p, line)) PacketDistributor.sendToPlayer(p, state(p, line));
            return;
        }
        ResourceLocation id = ResourceLocation.tryParse(recipe);
        RecipeDef r = id == null ? null : RECIPES.get(id);
        if (line == null || r == null || r.line() != line) {
            PacketDistributor.sendToPlayer(p, new CraftPreviewPayload(recipe, CraftPlan.Problem.NO_STATION.ordinal(), ItemStack.EMPTY, 0F, false));
            return;
        }
        Board b = parse(board);
        if (kind == CraftActionPayload.CRAFT && com.mmmo.craft.forge.Forging.uses(r)) {
            // 鍛冶: 盤はそのまま、作る前にミニゲーム(依頼者の指示 2026-12-11)
            Open at = OPEN.get(p.getUUID());
            CraftPlan.Problem problem = com.mmmo.craft.forge.Forging.start(p, id, b, level, line, at == null ? p.blockPosition() : at.pos());
            if (problem != CraftPlan.Problem.OK) {
                Outcome next = evaluate(p, id, b, level, null);
                PacketDistributor.sendToPlayer(p, new CraftPreviewPayload(recipe, next.problem().ordinal(), next.result(), (float) next.cost(), false));
            }
            return;
        }
        if (kind == CraftActionPayload.CRAFT) {
            Outcome o = craft(p, id, b, level);
            if (o.problem() == CraftPlan.Problem.OK) {
                p.displayClientMessage(Component.translatable("mmmo.craft.made", o.result().getHoverName()), true);
                PacketDistributor.sendToPlayer(p, state(p, line));
            }
            Outcome next = evaluate(p, id, b, level, null);
            PacketDistributor.sendToPlayer(p, new CraftPreviewPayload(recipe, next.problem().ordinal(), next.result(), (float) next.cost(), o.problem() == CraftPlan.Problem.OK));
            return;
        }
        Outcome o = evaluate(p, id, b, level, null);
        PacketDistributor.sendToPlayer(p, new CraftPreviewPayload(recipe, o.problem().ordinal(), o.result(), (float) o.cost(), false));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        OPEN.remove(event.getEntity().getUUID());
    }
}
