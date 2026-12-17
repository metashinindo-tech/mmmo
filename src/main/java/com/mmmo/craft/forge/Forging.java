package com.mmmo.craft.forge;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.craft.CraftLine;
import com.mmmo.craft.CraftPlan;
import com.mmmo.craft.Crafting;
import com.mmmo.craft.RecipeDef;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.GearData;
import com.mmmo.loot.GearGen;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 鍛冶のミニゲームの回(サーバー。依頼者の指示 2026-12-11「今の置き方でミニゲーム付けて」)。
 * <ol>
 *   <li>生産盤で「作る」→ start: 作れるかを確かめて素材を減らし、種と条件を送る(ForgeStartPayload)</li>
 *   <li>クライアントで遊ぶ(client/ui/ForgeScreen)。終えたら入力の記録を送る(ForgeActionPayload)</li>
 *   <li>act: 記録をやり直して点を出し(ForgeGame.replay)、出来を掛けた物を渡す(Crafting.finishForged)</li>
 * </ol>
 * 依頼者の決定(2026-12-11): 鍛冶だけ先に・作るたびのばらつきは残して出来を上乗せ・おまかせは並・途中でやめたら素材は失う。
 * 数値は私の判断の初期値(docs/notes/p4-craft.md)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Forging {

    /** 出来(並・良・優・極)ごとの主の数値の倍率と、熟練の経験の倍率。 */
    public static final double[] STAT = {0.85, 1.0, 1.1, 1.2}, EXP = {1.0, 1.15, 1.3, 1.5};
    /** 極で追加効果の行が 1 つ増える確率(盾には付けない)。ひび 1 つごとに耐久の減りが速くなる割合。 */
    public static final double EXTRA_LINE_CHANCE = 0.5, WEAR_PER_CRACK = 0.08;
    /** おまかせの点(並)。 */
    public static final int AUTO_SCORE = 30;
    /** 手で遊んだ時の速さの確かめ: 送られた時刻の長さに対して、実際に経った時間がこの割合より短いと並にする(早送り・自動の備え)。 */
    public static final double MIN_REAL = 0.6;
    /** 回の寿命(15 分。過ぎた回は捨てる)。 */
    public static final long SESSION_MS = 15 * 60 * 1000L;

    private record Session(int id, ResourceLocation recipe, Crafting.Board board, int level, CraftLine line, BlockPos pos,
                           ForgeGame.Setup setup, long startMs) {}

    private record Station(CraftLine line, BlockPos pos) {}

    /** Diegesis(任意。料理の台の 3D の場面)が入っているか。 */
    private static final boolean DIEGESIS = net.neoforged.fml.ModList.get().isLoaded("diegesis");

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    /** 終えた回の生産台(結果を見終えたら開き直す)。 */
    private static final Map<UUID, Station> LAST = new HashMap<>();
    private static int nextId = 1;

    private Forging() {}

    /** このレシピはミニゲームを通すか(鍛冶と細工の装備・料理・調合。修練の装備は除く)。 */
    public static boolean uses(RecipeDef r) {
        if (r != null && r.line() == CraftLine.COOKING && r.kind() == RecipeDef.Kind.MEAL) return true;   // 料理(2026-12-12)
        if (r != null && r.line() == CraftLine.ALCHEMY && r.kind() != RecipeDef.Kind.GEAR && r.kind() != RecipeDef.Kind.MEAL) return true;   // 調合(2026-12-12)
        if (r == null || (r.line() != CraftLine.SMITH && r.line() != CraftLine.JEWEL) || r.kind() != RecipeDef.Kind.GEAR) return false;   // 細工(2026-12-12)
        ItemStack out = new ItemStack(BuiltInRegistries.ITEM.get(r.result()));
        return !out.isEmpty() && !com.mmmo.loot.TrainingGear.is(out);
    }

    /** 木の物(弓・杖)か。 */
    public static boolean wood(ResourceLocation result) {
        String path = result.getPath();
        return path.endsWith("bow") || path.endsWith("staff");
    }

    /** 料理で鍋で煮る物(茶・汁・煮込み・粥・薬湯・乳の固め)。ほかはフライパンで焼く。 */
    public static boolean pot(ResourceLocation result) {
        String path = result.getPath();
        return path.endsWith("tea") || path.endsWith("soup") || path.endsWith("stew") || path.endsWith("porridge") || path.endsWith("tonic") || path.endsWith("cheese");
    }

    /** 細工の狙いの面の数(指輪 8・腕輪 6・首飾り 10)。 */
    public static int facets(ResourceLocation result) {
        String path = result.getPath();
        if (path.endsWith("bracelet")) return 6;
        if (path.endsWith("necklace")) return 10;
        return 8;
    }

    /** 調合の薬の種類(AlchGame の HEAL〜ELIXIR。狙いの紋の色が変わる)。 */
    public static int potion(RecipeDef r) {
        return switch (r.kind()) {
            case MANA -> AlchGame.MANA;
            case CURE -> AlchGame.CURE;
            case ELIXIR -> AlchGame.ELIXIR;
            default -> AlchGame.HEAL;
        };
    }

    /** フライパンの具の数(串 5・焼き菓子 6・ほか 4)。 */
    public static int pieces(ResourceLocation result) {
        String path = result.getPath();
        if (path.endsWith("skewer")) return 5;
        if (path.endsWith("cookie") || path.endsWith("cake")) return 6;
        return 4;
    }

    /** 地金(木)のマスの数。物の形で決まる。 */
    public static int cells(ResourceLocation result) {
        String path = result.getPath();
        if (path.endsWith("dagger")) return 3;
        if (path.endsWith("boots")) return 4;
        if (path.endsWith("spear") || path.endsWith("armor")) return 6;
        if (path.endsWith("bow")) return 7;
        if (path.endsWith("staff")) return 6;
        return 5;   // 剣・盾・兜・脛当て
    }

    /** 始める。作れなければその理由(素材は減らさない)。前の回が残っていれば捨てる(素材は戻らない)。 */
    public static CraftPlan.Problem start(ServerPlayer p, ResourceLocation recipe, Crafting.Board board, int level, CraftLine line, BlockPos pos) {
        SESSIONS.remove(p.getUUID());
        Crafting.Outcome o = Crafting.begin(p, recipe, board, level);
        if (o.problem() != CraftPlan.Problem.OK) return o.problem();
        RecipeDef r = Crafting.recipe(recipe);
        ResourceLocation result = r == null ? recipe : r.result();
        boolean cook = r != null && r.line() == CraftLine.COOKING;
        boolean alch = r != null && r.line() == CraftLine.ALCHEMY;
        boolean jewel = r != null && r.line() == CraftLine.JEWEL;
        int kind = jewel ? JewelGame.JEWEL : alch ? AlchGame.ALCH : cook ? (pot(result) ? CookGame.POT : CookGame.PAN) : wood(result) ? ForgeGame.WOOD : ForgeGame.METAL;
        ForgeGame.Setup setup = new ForgeGame.Setup(p.getRandom().nextLong(), kind, jewel ? facets(result) : alch ? potion(r) : cook ? pieces(result) : cells(result),
                Crafting.mainTier(recipe, board), Crafting.levelOf(p, r == null ? CraftLine.SMITH : r.line()), difficulty(Crafting.mainLevel(recipe, board)));
        Session s = new Session(nextId++, recipe, board, level, line, pos.immutable(), setup, System.currentTimeMillis());
        SESSIONS.put(p.getUUID(), s);
        LAST.put(p.getUUID(), new Station(line, pos.immutable()));
        PacketDistributor.sendToPlayer(p, new ForgeStartPayload(s.id(), setup.seed(), setup.kind(), setup.cells(), setup.star(), setup.skill(), setup.diff(), o.result()));
        p.level().playSound(null, pos, jewel ? SoundEvents.GRINDSTONE_USE : alch ? SoundEvents.BREWING_STAND_BREW : cook ? SoundEvents.CAMPFIRE_CRACKLE : SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.5F, 0.7F);
        return CraftPlan.Problem.OK;
    }

    /** 今の回があるか(テスト用)。 */
    /** 難しさ(0〜4): 作る物の主の素材のレベル(1・10・20・30・40)を 10 ごとに 1 段(依頼者の指示 2026-12-18「作る物で自動」)。 */
    public static int difficulty(int mainLevel) {
        return Math.max(0, Math.min(ForgeGame.MAX_DIFF, mainLevel / DIFF_LEVELS));
    }

    /** 難しさが 1 段上がる主の素材のレベルの幅。 */
    public static final int DIFF_LEVELS = 10;

    public static boolean active(ServerPlayer p) {
        return SESSIONS.containsKey(p.getUUID());
    }

    /** 今の回の条件(テスト用。無ければ null)。 */
    public static ForgeGame.Setup setupOf(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s == null ? null : s.setup();
    }

    /** 今の回の番号(テスト用。無ければ 0)。 */
    public static int sessionOf(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s == null ? 0 : s.id();
    }

    /** 合図を受ける。終えた時はできた物を返す(テスト用。それ以外は空)。 */
    public static ItemStack act(ServerPlayer p, ForgeActionPayload a) {
        if (a.kind() == ForgeActionPayload.BACK) {
            if (DIEGESIS) com.mmmo.craft.diegesis.CookStations.close(p);
            Station st = LAST.get(p.getUUID());
            if (st != null && !SESSIONS.containsKey(p.getUUID())) Crafting.open(p, st.line(), st.pos());
            return ItemStack.EMPTY;
        }
        Session s = SESSIONS.get(p.getUUID());
        if (s == null || s.id() != a.session()) return ItemStack.EMPTY;
        if (a.kind() == ForgeActionPayload.QUIT || System.currentTimeMillis() - s.startMs() > SESSION_MS) {
            SESSIONS.remove(p.getUUID());
            if (DIEGESIS) com.mmmo.craft.diegesis.CookStations.close(p);
            p.displayClientMessage(Component.translatable("mmmo.forge.quit"), true);
            return ItemStack.EMPTY;
        }
        int score, cracks;
        if (a.kind() == ForgeActionPayload.AUTO) {
            score = AUTO_SCORE;
            cracks = 0;
        } else if (a.kind() == ForgeActionPayload.FINISH && s.setup().kind() == JewelGame.JEWEL) {
            int[] log = a.log().stream().mapToInt(Integer::intValue).toArray();
            JewelGame g = JewelGame.replay(s.setup(), log, a.end());
            boolean fast = System.currentTimeMillis() - s.startMs() < a.end() * 50L * MIN_REAL;
            score = g.stage == JewelGame.DONE && !fast ? g.score() : Math.min(g.score(), AUTO_SCORE);
            cracks = g.flaws();
        } else if (a.kind() == ForgeActionPayload.FINISH && s.setup().kind() == AlchGame.ALCH) {
            int[] log = a.log().stream().mapToInt(Integer::intValue).toArray();
            AlchGame g = AlchGame.replay(s.setup(), log, a.end());
            boolean fast = System.currentTimeMillis() - s.startMs() < a.end() * 50L * MIN_REAL;
            score = g.stage == AlchGame.DONE && !fast ? g.score() : Math.min(g.score(), AUTO_SCORE);
            cracks = 0;
        } else if (a.kind() == ForgeActionPayload.FINISH && cook(s.setup())) {
            int[] log = a.log().stream().mapToInt(Integer::intValue).toArray();
            CookGame g = CookGame.replay(s.setup(), log, a.end());
            boolean fast = System.currentTimeMillis() - s.startMs() < a.end() * 50L * MIN_REAL;
            score = g.stage == CookGame.DONE && !fast ? g.score() : Math.min(g.score(), AUTO_SCORE);
            cracks = 0;
        } else if (a.kind() == ForgeActionPayload.FINISH) {
            int[] log = a.log().stream().mapToInt(Integer::intValue).toArray();
            ForgeGame g = ForgeGame.replay(s.setup(), log, a.end());
            boolean fast = System.currentTimeMillis() - s.startMs() < a.end() * 50L * MIN_REAL;
            score = g.stage == ForgeGame.DONE && !fast ? g.score() : Math.min(g.score(), AUTO_SCORE);
            cracks = g.cracks();
        } else {
            return ItemStack.EMPTY;
        }
        SESSIONS.remove(p.getUUID());
        int grade = ForgeGame.grade(score);
        Crafting.Outcome o = Crafting.finishForged(p, s.recipe(), s.board(), s.level(), grade, cracks);
        if (o.problem() != CraftPlan.Problem.OK) {
            PacketDistributor.sendToPlayer(p, new ForgeResultPayload(s.id(), -1, score, ItemStack.EMPTY));
            return ItemStack.EMPTY;
        }
        PacketDistributor.sendToPlayer(p, new ForgeResultPayload(s.id(), grade, score, o.result()));
        p.displayClientMessage(Component.translatable("mmmo.forge.made", o.result().getHoverName(), Component.translatable(gradeKey(grade))), true);
        p.level().playSound(null, s.pos(), s.setup().kind() == JewelGame.JEWEL ? SoundEvents.AMETHYST_BLOCK_CHIME : s.setup().kind() == AlchGame.ALCH ? SoundEvents.BOTTLE_FILL : cook(s.setup()) ? SoundEvents.GENERIC_EAT : s.setup().kind() == ForgeGame.WOOD ? SoundEvents.AXE_STRIP : SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.7F, 1.0F);
        return o.result();
    }

    /** 料理の回の最中か(Diegesis の料理の台の場面へ入れるのはこの間だけ: craft/diegesis/CookStations)。 */
    public static boolean cooking(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s != null && cook(s.setup());
    }

    /** 調合の回の最中か(Diegesis の調合の台の場面へ入れるのはこの間だけ: craft/diegesis/AlchStations)。 */
    public static boolean alchemizing(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s != null && s.setup().kind() == AlchGame.ALCH;
    }

    /** 鍛冶(鉄・弓の木)の回の最中か(Diegesis の鍛冶の台の場面へ入れるのはこの間だけ: craft/diegesis/ForgeStations)。 */
    public static boolean forging(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s != null && (s.setup().kind() == ForgeGame.METAL || s.setup().kind() == ForgeGame.WOOD);
    }

    /** 細工の回の最中か(Diegesis の細工の台の場面へ入れるのはこの間だけ: craft/diegesis/JewelStations)。 */
    public static boolean jeweling(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        return s != null && s.setup().kind() == JewelGame.JEWEL;
    }

    /** 料理の回か。 */
    public static boolean cook(ForgeGame.Setup s) {
        return s.kind() == CookGame.PAN || s.kind() == CookGame.POT;
    }

    // ---- できた物への出来

    /** 出来の名前の言語キー(並・良・優・極)。 */
    public static String gradeKey(int grade) {
        return "mmmo.forge.grade." + Math.max(0, Math.min(3, grade));
    }

    /** 主の数値の倍率(出来の無い物は 1)。 */
    public static double statMult(ItemStack stack) {
        Integer g = stack.get(ModDataComponents.FORGE_GRADE.get());
        return g == null ? 1.0 : STAT[Math.max(0, Math.min(3, g))];
    }

    /** 熟練の経験の倍率。 */
    public static double expMult(int grade) {
        return EXP[Math.max(0, Math.min(3, grade))];
    }

    /** できた物に出来を付ける: 印・追加効果の行(良い行は伸び、マイナスの行は縮む)・極の行の上乗せ・ひびの耐久の減り。 */
    public static ItemStack applyGrade(ItemStack out, int grade, int cracks, RandomSource rnd) {
        int g = Math.max(0, Math.min(3, grade));
        out.set(ModDataComponents.FORGE_GRADE.get(), g);
        GearData d = out.get(ModDataComponents.GEAR.get());
        if (d != null) {
            double m = STAT[g];
            List<GearData.Affix> lines = new ArrayList<>();
            for (GearData.Affix a : d.affixes()) {
                double mult = a.negative() ? (1 + a.roll()) / m : (1 + a.roll()) * m;
                double roll = Math.max(CraftPlan.LINE_MIN - 1, Math.min(CraftPlan.LINE_MAX - 1, mult - 1));
                lines.add(new GearData.Affix(a.type(), (float) roll, a.negative()));
            }
            if (g == 3 && out.getItem() != Items.SHIELD && rnd.nextDouble() < EXTRA_LINE_CHANCE) {
                AffixType extra = extraLine(lines, GearGen.group(com.mmmo.loot.Gear.slotOf(out)), rnd);
                if (extra != null) lines.add(new GearData.Affix(extra, 0F));
            }
            out.set(ModDataComponents.GEAR.get(), GearData.of(d.level(), d.rarity(), d.bonus(), d.rolls(), lines, d.durability(), d.enhance(), d.fails(), d.card()));
        }
        com.mmmo.craft.BrewData b = out.get(ModDataComponents.BREW.get());
        if (b != null) {   // 料理・薬: 効き目と回復量 ×出来の倍率
            List<com.mmmo.craft.BrewData.Boon> boons = new ArrayList<>();
            for (com.mmmo.craft.BrewData.Boon x : b.boons()) boons.add(new com.mmmo.craft.BrewData.Boon(x.stat(), Math.max(1, Math.min(255, (int) Math.round(x.pct() * STAT[g])))));
            out.set(ModDataComponents.BREW.get(), new com.mmmo.craft.BrewData(b.level(), (float) (b.power() * STAT[g]), List.copyOf(boons), b.duration(), b.quality()));
        }
        if (cracks > 0) {
            Float rate = out.get(ModDataComponents.WEAR_RATE.get());
            float r = (float) Math.min(10.0, (rate == null ? 1.0 : rate) * (1 + WEAR_PER_CRACK * cracks));
            out.set(ModDataComponents.WEAR_RATE.get(), r);
        }
        return out;
    }

    /** 極の上乗せの行: その部位に付く良い行のうち、まだ無い物を重みで 1 つ。 */
    private static AffixType extraLine(List<GearData.Affix> have, int group, RandomSource rnd) {
        BaselineData.Affix a = Baseline.data().growth().affix();
        List<AffixType> pool = new ArrayList<>();
        double total = 0;
        for (AffixType t : AffixType.values()) {
            if (!GearGen.allowed(t, group) || a.id(t.id()).weight(group) <= 0) continue;
            if (have.stream().anyMatch(h -> h.type() == t)) continue;
            pool.add(t);
            total += a.id(t.id()).weight(group);
        }
        if (pool.isEmpty()) return null;
        double pick = rnd.nextDouble() * total;
        for (AffixType t : pool) {
            pick -= a.id(t.id()).weight(group);
            if (pick < 0) return t;
        }
        return pool.get(pool.size() - 1);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.getEntity().getUUID());   // 途中で抜けた: 素材は戻らない
        LAST.remove(event.getEntity().getUUID());
    }
}
