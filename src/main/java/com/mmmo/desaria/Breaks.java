package com.mmmo.desaria;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.Scheduler;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.skill.SkillEffects;
import com.mmmo.skill.SkillRunner;
import com.mmmo.skill.fx.SkillFx;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/**
 * デザリアの決まり破り(依頼者の決定 2026-11-18・19。表は docs/notes/p4-desaria.md)。
 * 固有能力 = 決まり破り(願いの系統)× きっかけ(行動の集計から)× 契約。孵化で自動で生まれ、同じ組み合わせはサーバーに 1 人だけ(BreakBook)。
 * 記録はデザリアの得た物(DesariaData.Pick の部品)に入る: break_&lt;権能&gt;・trigger_&lt;きっかけ&gt;。進化の強める向き grow_&lt;向き&gt;・節目の能力値 boost_&lt;能力値&gt;_&lt;%&gt;。
 * 契約は消した(依頼者の決定 2026-11-20)。
 * Q のゲージ(必殺のゲージとは別。メモリだけ)はきっかけで溜まり、満ちると Q で放てる。武器 = 裂け目から宿った後に始まり、宿っている間が効果の長さ。防具 = すぐ始まる。
 * 今あるのは一撃(逆因果・死の継承・確定)と不屈(巻き戻し・遅延・時止め)の、武器と防具の形。領域と変身の形・ほかの願いはこれから。
 * 数値(長さ・溜まる量)は私の判断の初期値(依頼者の指定: 確定 3 秒・遅延 5 秒・時止め 3 秒)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Breaks {

    public static final String BREAK = "break_", TRIGGER = "trigger_";
    public static final float GAUGE_MAX = 100F;
    /** 契約: 回数の上限、連撃に要る回数、反動の長さ(tick)と受ける傷、血の体力、必殺のゲージ。 */
    /** 進化の強める向き(依頼者の決定 2026-11-20): 1 回につき長く = 効き目の長さ +20%、強く = 強さ +20%、溜まりやすく = ゲージ +20%。 */
    public static final String GROW = "grow_", BOOST = "boost_";
    public static final List<String> GROWTHS = List.of("long", "strong", "gauge");
    public static final float GROW_STEP = 0.2F;
    /** 死の継承(防具)で立ち上がった後、ゲージが溜まらない長さ(「長い待ち」)と、立ち上がる体力、ボスへ入る割合。 */
    public static final int LOCK_TICKS = 1200;
    public static final float RISE_HEALTH = 0.3F, BOSS_SHARE = 0.2F;
    /** 逆因果: 届く距離、先に入れた後その振りの当たりを消す長さ、防具の形で先に受けさせる割合。 */
    public static final double REVERSE_RANGE = 16;
    public static final int PRE_TICKS = 30;
    public static final float REVERSE_BACK = 0.5F;
    /** 巻き戻し: 武器 = さかのぼる長さ、防具 = 戻る先までの長さと写しを取る間隔。 */
    public static final int REWIND_HITS = 60, REWIND_BACK = 100, SNAP_EVERY = 10;
    /** 遅延: 防具 = 遅れて来るまで、武器 = 攻撃の速さの上乗せ(動き全体が 3 倍速)。 */
    public static final int LATE_TICKS = 60;
    public static final double DELAY_SPEED = 2.0;
    public static final ResourceLocation DELAY_ID = Mmmo.id("desaria_break_delay");
    /** 時止め(武器): 当てた敵が止まる長さ(ボスは半分)と、止められる数(依頼者の指示 2026-11-20: 時間でなく回数で区切る。使い切るか 30 秒で終わる)。 */
    public static final int STOP_TICKS = 60, STOP_COUNT = 3;

    /** 決まり破り。arms・armor = 効果の長さ(tick。契約の倍率を掛ける)。 */
    public enum Kind {
        REVERSE("reverse", Wish.STRIKE, 200, 200), INHERIT("inherit", Wish.STRIKE, 300, 0, false, true), CERTAIN("certain", Wish.STRIKE, 60, 60),
        REWIND("rewind", Wish.TENACITY, 60, 400), DELAY("delay", Wish.TENACITY, 100, 200), STOP("stop", Wish.TENACITY, 600, 60),
        // 2026-11-20: 残りの願い 6 つ(働きは desaria/BreakWishes)。反転と等価は武器の形が無い(依頼者の決定 2026-11-19)
        REVERT("revert", Wish.GUARD, 0, 200, true), SHIELD("shield", Wish.GUARD, 300, 300), EQUAL("equal", Wish.GUARD, 0, 200, true),
        BEHIND("behind", Wish.FREEDOM, 200, 300), WEIGHTLESS("weightless", Wish.FREEDOM, 200, 400), BLINK("blink", Wish.FREEDOM, 200, 300),
        SHARE("share", Wish.BOND, 200, 300), BORROW("borrow", Wish.BOND, 20, 300), OATH("oath", Wish.BOND, 600, 600),
        // 看破(探究)は消した(依頼者の決定 2026-11-20。探究の権能は無い)
        RANSOM("ransom", Wish.WEALTH, 200, 1200), INVEST("invest", Wish.WEALTH, 600, 200),
        TURN("turn", Wish.DOMINION, 200, 300), FORBID("forbid", Wish.DOMINION, 200, 400), THRALL("thrall", Wish.DOMINION, 200, 400);

        public final String id;
        public final Wish wish;
        final int arms, armor;
        /** 武器の形が無い(防具・領域・変身だけ)・防具の形が無い(死の継承。依頼者の決定 2026-11-20)。 */
        public final boolean noArms, noArmor;

        Kind(String id, Wish wish, int arms, int armor) {
            this(id, wish, arms, armor, false);
        }

        Kind(String id, Wish wish, int arms, int armor, boolean noArms) {
            this(id, wish, arms, armor, noArms, false);
        }

        Kind(String id, Wish wish, int arms, int armor, boolean noArms, boolean noArmor) {
            this.id = id;
            this.wish = wish;
            this.arms = arms;
            this.armor = armor;
            this.noArms = noArms;
            this.noArmor = noArmor;
        }

        /** その型に生まれるか(武器の無い物・防具の無い物がある)。 */
        public boolean fits(Form f) {
            return !(noArms && f == Form.ARMS) && !(noArmor && f == Form.ARMOR);
        }

        public String part() {
            return BREAK + id;
        }

        @Nullable
        public static Kind of(String id) {
            for (Kind k : values()) if (k.id.equals(id)) return k;
            return null;
        }

        public static List<Kind> of(@Nullable Wish wish) {
            List<Kind> out = new ArrayList<>();
            for (Kind k : values()) if (k.wish == wish) out.add(k);
            return out;
        }
    }

    /**
     * きっかけ → 1 回で溜まる量(依頼者の指示 2026-11-20: 達成しやすい物ほど少なく。同日: パリィ・スキル・魔力・回避を下げ、会心を上げた)。
     * vel = 雑魚 1 体ぶんのヴェルを得るごと(1 回で VEL_CAP まで)、mana = 最大マナぶんを使うごと(使った割合で溜まる)。
     */
    public static final Map<String, Float> TRIGGERS = new LinkedHashMap<>();
    public static final float VEL_CAP = 40F;
    /** 溜まる条件「瀬戸際」の体力の割合(依頼者の指示 2026-11-24: 3 割 → 4 割)。 */
    public static final float LOW_HEALTH = 0.4F;

    static {
        TRIGGERS.put("crit", 10F);
        TRIGGERS.put("guard", 8F);
        TRIGGERS.put("low", 10F);
        TRIGGERS.put("kill", 12F);
        TRIGGERS.put("skill", 8F);
        TRIGGERS.put("dodge", 10F);
        TRIGGERS.put("air", 15F);
        TRIGGERS.put("parry", 25F);
        TRIGGERS.put("vel", 8F);
        TRIGGERS.put("mana", 40F);
    }

    private record Hit(UUID target, float amount, long time, Vec3 pos) {}

    private record Snap(long time, Vec3 pos, float health, float mana, List<MobEffectInstance> effects) {}

    private record Late(float amount, UUID attacker, long due) {}

    private static final class State {
        boolean ensured;
        float gauge;
        long lockUntil;
        // 変身: 死の継承の命・巻き戻しの受けた傷
        int lives;
        float taken;
        // 今効いている決まり破り
        Kind active;
        Form form;
        long until;
        float scale = 1F;
        // 逆因果(武器)・時止め(武器)
        UUID preTarget;
        long preUntil;
        final Set<UUID> stopped = new HashSet<>();
        // 巻き戻し(武器 = 与えた傷、防具 = 自分の写し)・遅延(防具)
        final ArrayDeque<Hit> hits = new ArrayDeque<>();
        final ArrayDeque<Snap> snaps = new ArrayDeque<>();
        final List<Late> late = new ArrayList<>();
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static boolean inner;

    /** 権能の中から入れた傷か(SimpleBreaks から。重ねて効かないように)。 */
    static boolean inner() {
        return inner;
    }

    private Breaks() {}

    static State state(Player p) {
        return STATES.computeIfAbsent(p.getUUID(), k -> new State());
    }

    // ---- 記録を読む

    @Nullable
    public static Kind kind(DesariaData d) {
        Kind out = null;
        for (String id : d.parts()) if (id.startsWith(BREAK)) {
            Kind k = Kind.of(id.substring(BREAK.length()));
            if (k != null) out = k;
        }
        return out;
    }

    public static String trigger(DesariaData d) {
        String out = "";
        for (String id : d.parts()) if (id.startsWith(TRIGGER)) out = id.substring(TRIGGER.length());
        return out;
    }

    public static boolean has(Player p) {
        return kind(Desarias.get(p)) != null;
    }

    /** 台帳の鍵(型/決まり破り/きっかけ/契約)。決まり破りが無ければ ""。 */
    public static String key(DesariaData d) {
        Kind k = kind(d);
        return k == null ? "" : key(Form.effective(d.form()), k, trigger(d));
    }

    static String key(Form f, Kind k, String trigger) {
        return f.id() + "/" + k.id + "/" + trigger;
    }

    /** 強める向きを選んだ数。 */
    public static int grown(DesariaData d, String way) {
        int n = 0;
        for (String id : d.parts()) if (id.equals(GROW + way)) n++;
        return n;
    }

    /** 節目の能力値の上げ幅(0.1 = +10%)。部品 boost_<能力値>_<%>。 */
    public static double boost(DesariaData d, com.mmmo.playerclass.Stat stat) {
        double b = 0;
        String head = BOOST + stat.id() + "_";
        for (String id : d.parts()) if (id.startsWith(head)) {
            try {
                b += Integer.parseInt(id.substring(head.length())) / 100.0;
            } catch (NumberFormatException ignored) {
            }
        }
        return b;
    }

    /** 名前(《決まり破りの字 の きっかけの字》。例: 刻止めの残影)。 */
    public static MutableComponent name(DesariaData d) {
        Kind k = kind(d);
        if (k == null) return Component.empty();
        return Component.literal("《").append(Component.translatable("desaria.mmmo.break." + k.id + ".title")).append("の")
                .append(Component.translatable("desaria.mmmo.trigger." + trigger(d) + ".title")).append("》");
    }

    // ---- 生まれる

    /**
     * 決まり破りが無ければ生む(孵化・型を選んだ時・入った時)。武器と防具の型で、決まり破りのある願いだけ。
     * 決まり破りは願いの中から(並びは本人の ID)、きっかけは行動の集計の多い物から、契約は持っていればそれ・無ければ 6 つから。空いている最初の組み合わせを取る。
     */
    public static boolean ensure(ServerPlayer p) {
        DesariaData d = Desarias.get(p);
        if (!d.hatched()) return false;
        BreakBook book = BreakBook.get(p.server);
        UUID id = p.getUUID();
        Kind have = kind(d);
        if (have != null && have.fits(Form.effective(d.form()))) {
            if (book.free(key(d), id)) book.claim(key(d), id);
            return false;
        }
        // 型に合わない権能(後から形が無くなった物)は生み直す
        Form f = Form.effective(d.form());
        List<Kind> kinds = Kind.of(Wish.of(d.wish()));
        if (kinds.isEmpty()) return false;
        Random rnd = new Random(id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 23) ^ 0x5EEDL);
        Collections.shuffle(kinds, rnd);
        List<String> triggers = ranked(d, rnd);
        for (Kind k : kinds) for (String t : triggers) {
            if (!k.fits(f) || k == have) continue;
            String key = key(f, k, t);
            if (!book.free(key, id)) continue;
            List<String> parts = new ArrayList<>(List.of(k.part(), TRIGGER + t));
            Desarias.set(p, d.withPick(new DesariaData.Pick(d.tier(), d.wish(), parts, Map.of(), 0)));
            book.claim(key, id);
            p.sendSystemMessage(Component.translatable("mmmo.desaria.break.born", name(Desarias.get(p))));
            SkillRunner.sync(p);
            return true;   // デザリアの頁の同期は呼んだ側(孵化・進化の後、毎秒の確かめ)
        }
        return false;
    }

    /** きっかけの並び(行動の集計が多い物から。少しの揺らぎ = 本人の ID)。 */
    static List<String> ranked(DesariaData d, Random rnd) {
        long hits = 0;
        for (Map.Entry<String, Long> e : d.records().entrySet()) if (e.getKey().startsWith("hit.")) hits += e.getValue();
        Map<String, Double> score = new HashMap<>();
        score.put("dodge", d.record("dodge") * 1.0);
        score.put("parry", d.record("parry") * 2.0);
        score.put("skill", d.record("skill") * 0.5);
        score.put("kill", d.record("kill") * 0.1);
        score.put("low", d.record(Desarias.LOW_HP_RECORD) * 5.0);
        score.put("guard", d.record("hurt") * 0.05);
        score.put("crit", hits * 0.01);
        score.put("air", 0.0);
        score.put("vel", d.record("vel") * 0.05);
        score.put("mana", d.record("mana") * 0.05);
        List<String> out = new ArrayList<>(TRIGGERS.keySet());
        for (String t : out) score.merge(t, rnd.nextDouble() * 3, Double::sum);
        out.sort(Comparator.comparingDouble((String t) -> -score.get(t)));
        return out;
    }

    /** 確認用・テスト: 決まり破りときっかけを付け直す(契約は今のまま。台帳も取り直す)。 */
    public static void give(ServerPlayer p, Kind k, String trigger) {
        DesariaData d = Desarias.get(p);
        Desarias.set(p, d.withPick(new DesariaData.Pick(d.tier(), d.wish(), List.of(k.part(), TRIGGER + trigger), Map.of(), 0)));
        state(p).gauge = 0F;
        BreakBook.get(p.server).claim(key(Desarias.get(p)), p.getUUID());
        state(p).ensured = true;
        Desarias.sync(p);
        SkillRunner.sync(p);
    }

    public static void reset(ServerPlayer p) {
        end(p, STATES.get(p.getUUID()));
        clearField(p);
        BreakWishes.reset(p);
        STATES.remove(p.getUUID());
        BreakBook.get(p.server).release(p.getUUID());
    }

    // ---- ゲージ

    /** きっかけが起きた(本人のきっかけと同じ時だけ溜まる)。 */
    public static void charge(ServerPlayer p, String trigger) {
        charge(p, trigger, TRIGGERS.getOrDefault(trigger, 0F));
    }

    /** 溜まる量を決めて溜める(ヴェル・魔力)。 */
    public static void charge(ServerPlayer p, String trigger, float amount) {
        if (amount <= 0) return;
        DesariaData d = Desarias.get(p);
        if (kind(d) == null || !trigger.equals(trigger(d))) return;
        State st = state(p);
        if (st.gauge >= GAUGE_MAX || p.serverLevel().getGameTime() < st.lockUntil) return;
        st.gauge = Math.min(GAUGE_MAX, st.gauge + amount * (1 + GROW_STEP * grown(d, "gauge")));   // 溜まりやすく
        SkillRunner.sync(p);
    }

    /** ヴェルを得た(economy/Money.add から)。雑魚 1 体ぶんごとに溜まる(1 回で VEL_CAP まで)。 */
    public static void onVel(ServerPlayer p, long amount) {
        if (amount <= 0 || !p.isAlive() && p.getHealth() <= 0) return;
        double unit = Math.max(1, com.mmmo.core.balance.Baseline.mobVel(com.mmmo.core.balance.Baseline.data(), MobRole.MINION, com.mmmo.playerclass.Progression.get(p).level()));
        Desarias.record(p, "vel", Math.max(1, Math.round(amount / unit)));
        charge(p, "vel", (float) Math.min(VEL_CAP, TRIGGERS.get("vel") * amount / unit));
    }

    /** マナを使った(Iron's Spells の ChangeManaEvent。減った時だけ)。使った割合 × 最大マナぶんの量。 */
    @SubscribeEvent
    public static void onMana(io.redspace.ironsspellbooks.api.events.ChangeManaEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.isCanceled()) return;
        float spent = event.getOldMana() - event.getNewMana();
        double max = p.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA);
        if (spent <= 0 || max <= 0) return;
        Desarias.record(p, "mana", Math.max(1, Math.round(spent / max * 100)));
        charge(p, "mana", (float) (TRIGGERS.get("mana") * spent / max));
    }

    /** HUD に出すゲージ(0〜100。回数の契約は残りの回数)。 */
    public static float gauge(ServerPlayer p) {
        if (kind(Desarias.get(p)) == null) return 0F;
        return state(p).gauge;
    }

    public static void setGauge(ServerPlayer p, float value) {
        state(p).gauge = Math.max(0F, Math.min(GAUGE_MAX, value));
        SkillRunner.sync(p);
    }

    /** HUD の Q の枠の絵(決まり破りの部品の名前。無ければ "")。 */
    public static String icon(ServerPlayer p) {
        Kind k = kind(Desarias.get(p));
        return k == null ? "" : k.part();
    }

    // ---- 放つ(Q)

    /** 効き目の長さ(長くを選んだ数 n で +20% ずつ)。武器の巻き戻し(一度きり)と時止め(回数で区切る)は変わらない。 */
    public static int ticks(Kind k, Form f, int n) {
        int base = f == Form.ARMS ? k.arms : f == Form.FIELD ? FORM_TIME.get(k)[0] * 20 : f == Form.MORPH ? FORM_TIME.get(k)[2] * 20 : k.armor;
        if (f == Form.ARMS && (k == Kind.REWIND || k == Kind.STOP)) return base;
        return Math.max(20, Math.round(base * (1 + GROW_STEP * n)));
    }

    /** 強さの倍率(強くを選んだ数で +20% ずつ)。 */
    public static float power(DesariaData d) {
        return 1 + GROW_STEP * grown(d, "strong");
    }

    /** 時止め(武器)で止められる数(長くで +1 ずつ)。 */
    public static int stopCount(DesariaData d) {
        return STOP_COUNT + grown(d, "long");
    }

    public static Desarias.Result fire(ServerPlayer p) {
        return fire(p, 0);
    }

    /** Q(held = 押した長さ。領域の陣の溜め)。 */
    public static Desarias.Result fire(ServerPlayer p, int held) {
        DesariaData d = Desarias.get(p);
        Kind k = kind(d);
        if (k == null) return Desarias.Result.NOT_READY;
        Form f = Form.effective(d.form());
        State st = state(p);
        long now = p.serverLevel().getGameTime();
        if (f == Form.ARMS) {
            Desarias.Result r = Desarias.canInhabit(p);
            if (r != Desarias.Result.OK) return r;
            if (Desarias.summoning(p)) return Desarias.Result.OK;
        } else if (f == Form.ARMOR) {
            if (d.arms().broken() > now) return Desarias.Result.BROKEN;
            if (com.mmmo.loot.Gear.slotOf(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST)) != com.mmmo.core.balance.GearSlot.CHEST) return Desarias.Result.NO_CHEST;
        } else {
            if (d.arms().broken() > now) return Desarias.Result.BROKEN;
            // 変身の間にもう一度押すと解ける
            if (f == Form.MORPH && d.arms().on()) return Desarias.toggleOn(p);
        }
        if (st.active != null && now < st.until || SimpleBreaks.active(p)) return Desarias.Result.OK;
        if (now < st.lockUntil) {
            p.displayClientMessage(Component.translatable("mmmo.desaria.break.locked"), true);
            return Desarias.Result.OK;
        }
        if (st.gauge < GAUGE_MAX) {
            p.displayClientMessage(Component.translatable("mmmo.desaria.break.not_ready", (int) st.gauge), true);
            return Desarias.Result.OK;
        }
        st.gauge = 0F;
        float scale = power(d);
        // 防具: 今着ている胸の防具へ、権能の効き目の間だけ宿る(依頼者の指示 2026-11-25: 町で移さない・宿る長さ = 効き目の長さ)
        if (f == Form.ARMOR) Desarias.seat(p, SimpleBreaks.covers(p, k) ? SimpleBreaks.ticks(k, grown(d, "long")) : ticks(k, f, grown(d, "long")));
        if (SimpleBreaks.covers(p, k)) {   // 単純な権能(依頼者の決定 2026-11-23)。背後・縮地は前のまま
            SimpleBreaks.fire(p, k, f, scale, grown(d, "long"));
            SkillRunner.sync(p);
            return Desarias.Result.OK;
        }
        int ticks = ticks(k, f, grown(d, "long"));
        if (f == Form.FIELD) {
            plantField(p, k, held, scale, ticks(k, f, grown(d, "long")));
            lock(p, ticks(k, f, grown(d, "long")));
        } else if (f == Form.MORPH) {
            Desarias.toggleOn(p);
            if (!d.arms().on() && !Desarias.get(p).arms().on()) {
                st.gauge = GAUGE_MAX;   // 変身できなかった(マナ不足など)
                SkillRunner.sync(p);
                return Desarias.Result.OK;
            }
            start(p, k, f, scale, ticks(k, f, grown(d, "long")));   // 変身の長さは権能ごと(切れると変身も解ける)
            morphStart(p, st);
        } else if (f == Form.ARMS && !Desarias.inhabiting(p)) {
            // 武器: 裂け目から宿る(効き目の長さだけ。依頼者の指示 2026-11-25。権能はその後すぐ始まる)。宿っている間なら、そのまま始まる(依頼者の指示 2026-11-20)
            Desarias.inhabit(p, ticks, ok -> {
                if (ok) start(p, k, f, scale, ticks);
                else st.gauge = GAUGE_MAX;   // 宿れなかった(持ち替えた)時はゲージを戻す
                SkillRunner.sync(p);
            });
        } else {
            Desarias.fx(p, SoundEvents.BEACON_ACTIVATE);
            start(p, k, f, scale, ticks);
        }
        if (f == Form.ARMS) Desarias.inhabitAgain(p, ticks);   // 宿っている間に放った時は、宿る長さを効き目の長さに
        SkillRunner.sync(p);
        return Desarias.Result.OK;
    }

    /** 効き目が切れてから LOCK_TICKS の間はゲージが溜まらず放てない(依頼者の決定 2026-11-25。前は待ちが働かず、切れた直後にまた放てた)。 */
    public static void lock(ServerPlayer p, int effectTicks) {
        state(p).lockUntil = p.serverLevel().getGameTime() + effectTicks + LOCK_TICKS;
    }

    /** 待ちの残り(tick。テストと画面から)。 */
    public static long lockLeft(Player p) {
        State st = STATES.get(p.getUUID());
        return st == null ? 0 : Math.max(0, st.lockUntil - p.level().getGameTime());
    }

    /** 効果を始める(テストからも)。 */
    public static void start(ServerPlayer p, Kind k, Form f, float scale, int ticks) {
        State st = state(p);
        end(p, st);
        long now = p.serverLevel().getGameTime();
        st.active = k;
        st.form = f;
        st.until = now + ticks;
        lock(p, ticks);
        st.scale = scale;
        st.preTarget = null;
        st.stopped.clear();
        p.displayClientMessage(Component.translatable("mmmo.desaria.break.fire", name(Desarias.get(p))), true);
        if (f == Form.ARMS && k == Kind.REWIND) replay(p, st, scale);
        if (f == Form.ARMS) glint(p, true);   // 権能の間は宿った武器がきらめく(依頼者の指示 2026-11-20)
        BreakWishes.onStart(p, k, f, scale);
        long until = st.until;
        Scheduler.later(p.serverLevel(), ticks, () -> {
            State now2 = STATES.get(p.getUUID());
            if (now2 != null && now2.active == k && now2.until == until) end(p, now2);
        });
        if (f == Form.ARMS && k == Kind.DELAY) {
            AttributeInstance a = p.getAttribute(Attributes.ATTACK_SPEED);
            if (a != null) a.addOrUpdateTransientModifier(new AttributeModifier(DELAY_ID, DELAY_SPEED + 2 * (scale - 1), AttributeModifier.Operation.ADD_MULTIPLIED_BASE));   // 強く: 3 倍 → 3.4 倍
        }
    }

    static void end(ServerPlayer p, @Nullable State st) {
        if (st != null && st.active != null) BreakWishes.onEnd(p, st.active, st.form);
        AttributeInstance a = p.getAttribute(Attributes.ATTACK_SPEED);
        if (a != null) a.removeModifier(DELAY_ID);
        if (st != null) st.active = null;
        glint(p, false);
    }

    /** 宿った武器のきらめき(エンチャントの光)。権能の間だけ付ける。持ち物の中の本人の宿った物すべて。 */
    static void glint(ServerPlayer p, boolean on) {
        net.minecraft.world.entity.player.Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            net.minecraft.world.item.ItemStack s = inv.getItem(i);
            ArmsTag tag = s.isEmpty() ? null : s.get(com.mmmo.core.registry.ModDataComponents.DESARIA_ARMS.get());
            if (tag == null || tag.legacy() || tag.until() == ArmsTag.STAY || !tag.owner().equals(p.getUUID())) continue;
            if (on && s == p.getMainHandItem()) s.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            else if (!on) s.remove(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        }
    }

    /** 今の強さの倍率(強くの分)。 */
    public static float scale(Player p) {
        State st = STATES.get(p.getUUID());
        return st == null ? 1F : st.scale;
    }

    /** その決まり破りがその形で今効いているか。 */
    public static boolean on(Player p, Kind k, Form f) {
        State st = STATES.get(p.getUUID());
        return st != null && st.active == k && st.form == f && p.level().getGameTime() < st.until;
    }

    static boolean boss(LivingEntity e) {
        return e instanceof MmmoMob m && m.def().role() == MobRole.BOSS;
    }

    static void hurtInner(LivingEntity target, ServerPlayer by, float amount) {
        if (amount <= 0 || !target.isAlive()) return;
        inner = true;
        try {
            target.invulnerableTime = 0;
            target.hurt(by.damageSources().playerAttack(by), amount);
        } finally {
            inner = false;
        }
    }

    static int color(ServerPlayer p) {
        Wish w = Wish.of(Desarias.get(p).wish());
        return w == null ? 0xFFFFFF : w.color();
    }


    // ---- 領域(陣。依頼者の決定 2026-11-18: 陣の中の味方と敵に効く・弱い。長く押すほど狭く強い、最大まで溜めると自分に付く)

    /** 陣の長さ(長くで +20%)、溜めの段ごとの半径と強さ、自分に付く時の半径、確定の会心率、遅延の速さ、時止めの止まる長さ、巻き戻しの間隔。 */
    public static final int FIELD_TICKS = 400, FIELD_STOP = 20, FIELD_REWIND = 100;
    public static final double[] FIELD_RADIUS = {12.0, 8.0, 3.0};
    /**
     * 権能ごとの陣の長さ(秒)・陣の半径(溜めなし。中くらいの溜めは 2/3、最大は自分に付いて 3)・変身の長さ(秒)(依頼者の指示 2026-11-20: 効果によって個別に。強い物ほど短い。私の判断の初期値)。
     */
    public static final Map<Kind, int[]> FORM_TIME = new java.util.EnumMap<>(Kind.class);

    static {
        int[][] t = {
                {15, 10, 30}, {25, 12, 40}, {20, 10, 20}, {20, 12, 30}, {20, 12, 20}, {10, 8, 10},
                {15, 10, 30}, {30, 10, 30}, {25, 12, 40},
                {20, 14, 30}, {15, 10, 40}, {10, 12, 20},
                {20, 12, 30}, {30, 14, 40}, {30, 12, 40},
                {30, 12, 60}, {30, 14, 20},
                {10, 10, 20}, {15, 10, 20}, {15, 10, 15}};
        Kind[] ks = Kind.values();
        for (int i = 0; i < ks.length; i++) FORM_TIME.put(ks[i], t[i]);
    }

    /** 陣の半径(押した長さの段)。 */
    public static double fieldRadius(Kind k, int tier) {
        double r = FORM_TIME.get(k)[1];
        return tier >= FIELD_RADIUS.length - 1 ? FIELD_RADIUS[FIELD_RADIUS.length - 1] : tier == 1 ? r * 2 / 3 : r;
    }
    public static final float[] FIELD_SCALE = {1.0F, 1.5F, 2.0F};
    public static final double FIELD_CRIT = 0.2, FIELD_DELAY = 0.5;
    /** 墓標の体力(倒れた敵の最大体力に対して)。 */
    public static final float TOMB_HEALTH = 0.5F;
    public static final ResourceLocation FIELD_DELAY_ID = Mmmo.id("desaria_break_field_delay");

    public static final class Field {
        public final UUID owner;
        public final Kind kind;
        final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim;
        Vec3 center;
        public final double radius;
        public final float strength;
        final long until;
        final boolean worn;
        final Map<UUID, Vec3> seen = new HashMap<>();
        /** 身代金の陣: 置く時に払えた。 */
        public boolean paid;
        /** 単純な権能の陣(SimpleBreaks。前の陣の働きは効かない。2026-11-23)。 */
        public boolean simple;
        /** 結界の見た目の通し番号(Domain と同じ列)。 */
        final int serial = Domain.nextSerial();
        /** 張った人(サーバーの名簿に居ない時のため。テストの模擬プレイヤーなど)。 */
        java.lang.ref.WeakReference<ServerPlayer> ref = new java.lang.ref.WeakReference<>(null);

        Field(UUID owner, Kind kind, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, Vec3 center, double radius, float strength, long until, boolean worn) {
            this.owner = owner;
            this.kind = kind;
            this.dim = dim;
            this.center = center;
            this.radius = radius;
            this.strength = strength;
            this.until = until;
            this.worn = worn;
        }

        public boolean contains(Entity e) {
            if (e.level().dimension() != dim) return false;
            double dx = e.getX() - center.x, dz = e.getZ() - center.z;
            return dx * dx + dz * dz <= radius * radius && Math.abs(e.getY() - center.y) <= Math.max(4, radius);
        }
    }

    private static final Map<UUID, Field> FIELDS = new HashMap<>();
    /** 陣の中に居る味方 → 陣の持ち主(入った・出た時に速さと能力値を付け直す)。 */
    private static final Map<UUID, UUID> INSIDE = new HashMap<>();

    static java.util.Collection<Field> fields() {
        return FIELDS.values();
    }

    @Nullable
    public static Field field(ServerPlayer owner) {
        Field f = FIELDS.get(owner.getUUID());
        return f != null && f.until > owner.serverLevel().getGameTime() ? f : null;
    }

    static boolean ally(ServerPlayer p, UUID owner) {
        if (p.getUUID().equals(owner)) return true;
        ServerPlayer o = p.server.getPlayerList().getPlayer(owner);
        return o != null && com.mmmo.party.Parties.online(o).contains(p);
    }

    /** p が味方の陣(その権能)の中に居れば、その陣。 */
    @Nullable
    public static Field fieldAt(Player p, Kind kind) {
        if (!(p instanceof ServerPlayer sp) || FIELDS.isEmpty()) return null;
        long now = p.level().getGameTime();
        Field best = null;
        for (Field f : FIELDS.values())
            if (!f.simple && f.kind == kind && f.until > now && f.contains(p) && ally(sp, f.owner) && (best == null || f.strength > best.strength)) best = f;
        return best;
    }

    /** 敵が陣(その権能)の中に居れば、その陣。 */
    @Nullable
    static Field fieldOn(LivingEntity e, Kind kind) {
        if (FIELDS.isEmpty() || e instanceof Player) return null;
        long now = e.level().getGameTime();
        for (Field f : FIELDS.values()) if (!f.simple && f.kind == kind && f.until > now && f.contains(e)) return f;
        return null;
    }

    /** 陣の中の味方の能力値の上げ幅(陣の持ち主の節目の能力値。いちばん大きい陣)。Desarias.rankScale から。 */
    public static double fieldBoost(Player p, com.mmmo.playerclass.Stat stat) {
        UUID owner = INSIDE.get(p.getUUID());
        if (owner == null || !(p instanceof ServerPlayer sp)) return 0;
        ServerPlayer o = owner.equals(sp.getUUID()) ? sp : sp.server.getPlayerList().getPlayer(owner);
        return o == null ? 0 : boost(Desarias.get(o), stat);
    }

    /** 単純な権能「投資」の能力値の上げ下げ(Desarias.rankScale から)。 */
    public static double simpleBoost(Player p) {
        return p instanceof ServerPlayer sp ? SimpleBreaks.statBoost(sp) : 0;
    }

    /** 陣を張る(Q。held = 押した長さ)。 */
    static void plantField(ServerPlayer p, Kind k, int held, float power, int ticks) {
        int t = Domain.tier(held);
        boolean worn = t == FIELD_RADIUS.length - 1;
        long now = p.serverLevel().getGameTime();
        clearField(p);
        Field f = new Field(p.getUUID(), k, p.level().dimension(), p.position(), fieldRadius(k, t), FIELD_SCALE[t] * power, now + ticks, worn);
        f.ref = new java.lang.ref.WeakReference<>(p);
        if (k == Kind.RANSOM) f.paid = BreakWishes.payRansomField(p);
        FIELDS.put(p.getUUID(), f);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 0.8F + 0.25F * t);
        dome(p.serverLevel(), p, f, (int) (f.until - now));   // 結界のドーム(2026-11-20: 魔法陣の輪をやめた)
        tickField(p, f);
    }

    /** 単純な権能の陣(SimpleBreaks。半径は権能ごと・張った場所に留まる)。 */
    static Field plantSimpleField(ServerPlayer p, Kind k, double radius, float strength, int ticks) {
        long now = p.serverLevel().getGameTime();
        clearField(p);
        Field f = new Field(p.getUUID(), k, p.level().dimension(), p.position(), radius, strength, now + ticks, false);
        f.simple = true;
        f.ref = new java.lang.ref.WeakReference<>(p);
        FIELDS.put(p.getUUID(), f);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 0.9F);
        dome(p.serverLevel(), p, f, ticks);
        tickField(p, f);
        return f;
    }

    static void clearField(ServerPlayer owner) {
        Field f = FIELDS.remove(owner.getUUID());
        if (f == null) return;
        ServerLevel fl = owner.server.getLevel(f.dim);
        if (fl != null) dome(fl, owner, f, 0);   // 見た目を薄れて消す
        for (Iterator<Map.Entry<UUID, UUID>> it = INSIDE.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, UUID> e = it.next();
            if (!e.getValue().equals(owner.getUUID())) continue;
            it.remove();
            ServerPlayer m = e.getKey().equals(owner.getUUID()) ? owner : owner.server.getPlayerList().getPlayer(e.getKey());
            if (m != null) leftField(m);
        }
    }

    private static void enteredField(ServerPlayer m, Field f) {
        INSIDE.put(m.getUUID(), f.owner);
        AttributeInstance a = m.getAttribute(Attributes.ATTACK_SPEED);
        if (!f.simple && f.kind == Kind.DELAY && a != null) a.addOrUpdateTransientModifier(new AttributeModifier(FIELD_DELAY_ID, FIELD_DELAY * f.strength, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        com.mmmo.playerclass.Progression.applyStats(m, false);
    }

    private static void leftField(ServerPlayer m) {
        AttributeInstance a = m.getAttribute(Attributes.ATTACK_SPEED);
        if (a != null) a.removeModifier(FIELD_DELAY_ID);
        com.mmmo.playerclass.Progression.applyStats(m, false);
    }

    /** 陣の見直し(持ち主の 10 tick ごと): 味方の出入り、敵へ時止め・巻き戻し、粒。 */
    static void tickField(ServerPlayer owner, Field f) {
        ServerLevel level = owner.server.getLevel(f.dim);
        if (level == null) return;
        long now = level.getGameTime();
        if (f.worn && owner.level().dimension() == f.dim) f.center = owner.position();
        List<ServerPlayer> members = new ArrayList<>(com.mmmo.party.Parties.online(owner));
        if (!members.contains(owner)) members.add(owner);
        for (ServerPlayer m : members) {
            boolean in = !m.isSpectator() && f.contains(m);
            UUID was = INSIDE.get(m.getUUID());
            if (in && !owner.getUUID().equals(was)) {
                if (was != null) leftField(m);
                enteredField(m, f);
            } else if (!in && owner.getUUID().equals(was)) {
                INSIDE.remove(m.getUUID());
                leftField(m);
            }
        }
        if (!f.simple && (f.kind == Kind.STOP || f.kind == Kind.REWIND)) {
            var box = new net.minecraft.world.phys.AABB(f.center, f.center).inflate(f.radius, Math.max(4, f.radius), f.radius);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !(e instanceof Player) && f.contains(e) && SkillEffects.canHit(owner, e))) {
                boolean first = !f.seen.containsKey(e.getUUID());
                if (first) f.seen.put(e.getUUID(), e.position());
                if (f.kind == Kind.STOP && first) {
                    // 時止め: 陣に入った敵は 1 度だけ止まる
                    e.addEffect(new MobEffectInstance(ModEffects.STUN, Math.round(FIELD_STOP * f.strength * (boss(e) ? 0.5F : 1F)), 0, false, true, true));
                    e.setDeltaMovement(Vec3.ZERO);
                } else if (f.kind == Kind.REWIND && !first && boss(e) == false && (now - (f.until - FIELD_TICKS)) % FIELD_REWIND < 10) {
                    // 巻き戻し: 5 秒ごとに、陣に入った時の場所へ戻される(ボスは除く)
                    Vec3 back = f.seen.get(e.getUUID());
                    e.teleportTo(back.x, back.y, back.z);
                    e.setDeltaMovement(Vec3.ZERO);
                    SkillFx.send(level, SkillFx.Kind.CIRCLE, back, 0F, 1.2F, 0, color(owner), false);
                }
            }
        }
        if (now % Domain.FX_EVERY < 10) dome(level, owner, f, (int) (f.until - now));   // 後から来た人にも見えるよう送り直す
    }

    private static void dome(ServerLevel level, ServerPlayer owner, Field f, int ticksLeft) {
        Wish w = Wish.of(Desarias.get(owner).wish());
        Domain.sendDome(level, f.serial, owner, f.center, f.radius, w == null ? Wish.STRIKE : w, color(owner), ticksLeft, f.worn);
    }

    /** 領域の死の継承「墓標の陣」(依頼者の決定 2026-11-20): 陣の中で倒れた敵の場所に墓標が立ち、近くの敵の攻撃を引きつける(壊れるまで。BreakWishes)。 */
    private static void fieldDeath(LivingEntity dead) {
        Field f = fieldOn(dead, Kind.INHERIT);
        if (f == null || !(dead.level() instanceof ServerLevel level)) return;
        ServerPlayer owner = f.ref.get() != null ? f.ref.get() : level.getServer().getPlayerList().getPlayer(f.owner);
        if (owner != null) BreakWishes.tomb(owner, level, dead.position(), dead.getMaxHealth() * TOMB_HEALTH * f.strength);
    }

    // ---- 変身(依頼者の決定 2026-11-18: 変身の間だけ・強い。ゲージが満ちて Q で変身、もう一度 Q で解ける。変身はマナを使い続ける)

    /** 変身の確定の会心率、時止めで止める範囲と長さ、遅延で遅らせる範囲、死の継承の命の上限。 */
    public static final double MORPH_CRIT = 0.4, MORPH_STOP_RANGE = 24, MORPH_DELAY_RANGE = 16;
    public static final int MORPH_STOP = 40, MORPH_LIVES = 5;

    /** 変身が始まった。時止め: 自分以外が止まる(1 回)。 */
    static void morphStart(ServerPlayer p, State st) {
        st.lives = 0;
        st.taken = 0F;
        if (st.active == Kind.STOP) {
            for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(MORPH_STOP_RANGE), e -> e != p && e.isAlive() && !(e instanceof Player))) {
                e.addEffect(new MobEffectInstance(ModEffects.STUN, Math.round(MORPH_STOP * st.scale * (boss(e) ? 0.5F : 1F)), 0, false, true, true));
                e.setDeltaMovement(Vec3.ZERO);
            }
            SkillFx.send(p.serverLevel(), SkillFx.Kind.CIRCLE, p.position(), 0F, (float) MORPH_STOP_RANGE, 0, color(p), true);
        }
    }

    /** 変身が終わった。巻き戻し: 変身の間に受けた傷が無かった事になる。 */
    static void morphEnd(ServerPlayer p, State st) {
        if (st.active == Kind.REWIND && st.taken > 0 && p.isAlive()) {
            p.heal(st.taken * st.scale);
            Desarias.fx(p, SoundEvents.TOTEM_USE);
        }
        st.taken = 0F;
        st.lives = 0;
        end(p, st);
    }

    /** 変身の逆因果: 獣の攻撃が外れても、見ている敵(届く距離の 2 倍まで)に当たる(Morphs.attack から)。 */
    public static List<LivingEntity> morphMiss(ServerPlayer p, double reach) {
        if (!on(p, Kind.REVERSE, Form.MORPH)) return List.of();
        LivingEntity t = aimed(p, reach * 2);
        return t == null ? List.of() : List.of(t);
    }

    /** 変身の遅延(毎秒): 周りの敵の時間が遅くなる。 */
    private static void morphDelay(ServerPlayer p, State st) {
        int amp = st.scale > 1.3F ? 3 : 2;
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(MORPH_DELAY_RANGE), e -> e != p && e.isAlive() && !(e instanceof Player))) {
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, amp, false, false, true));
            e.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 30, amp, false, false, true));
        }
    }

    // ---- 逆因果

    /** 通常攻撃の動きが始まった(combat/motion/MmmoAttackAnimation から)。武器の逆因果: 振る前に、狙った敵へ傷が入る。その振りの当たりは、その敵には入らない。 */
    public static void onSwing(ServerPlayer p, HitGrade grade) {
        // 武器 = 攻撃力ぶん(強くで +20%)、領域 = 陣の中の味方は半分(陣の強さを掛ける)
        BreakWishes.onSwing(p);
        SimpleBreaks.onSwing(p, grade);
        float k = on(p, Kind.REVERSE, Form.ARMS) ? state(p).scale : 0F;
        Field fz = k > 0 ? null : fieldAt(p, Kind.REVERSE);
        if (fz != null) k = 0.5F * fz.strength;
        if (k <= 0) return;
        LivingEntity t = aimed(p, REVERSE_RANGE);
        if (t == null) return;
        State st = state(p);
        hurtInner(t, p, (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE) * k);
        HitFeel.play(p.serverLevel(), p, t, t.position().add(0, t.getBbHeight() * 0.6, 0), grade, color(p));
        st.preTarget = t.getUUID();
        st.preUntil = p.serverLevel().getGameTime() + PRE_TICKS;
    }

    /** 見ている向きの一番近い敵(見えている物だけ)。 */
    @Nullable
    public static LivingEntity aimed(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        LivingEntity best = null;
        double bestDot = 0.94;
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range), e -> e != p && e.isAlive() && SkillEffects.canHit(p, e))) {
            Vec3 to = e.position().add(0, e.getBbHeight() / 2, 0).subtract(eye);
            double dist = to.length();
            if (dist > range || dist < 0.01) continue;
            double dot = to.normalize().dot(look);
            if (dot > bestDot && p.hasLineOfSight(e)) {
                bestDot = dot;
                best = e;
            }
        }
        return best;
    }

    /** 敵が技を構えた(mob/ai/MoveGoal から)。防具の逆因果: 構えた瞬間に、その敵の攻撃力の半分を敵が先に受ける(技ごとの倍率は見ない)。 */
    public static void onMoveStart(LivingEntity mob, @Nullable LivingEntity target) {
        if (!(target instanceof ServerPlayer p) || !on(p, Kind.REVERSE, Form.ARMOR)) return;
        hurtInner(mob, p, (float) mob.getAttributeValue(Attributes.ATTACK_DAMAGE) * (REVERSE_BACK + 0.5F * (state(p).scale - 1)));   // 強く: 50% → 60%
        SkillFx.send(p.serverLevel(), SkillFx.Kind.IMPACT, mob.position().add(0, mob.getBbHeight() * 0.6, 0), 0F, 1F, 0, color(p), false);
    }

    // ---- 確定

    /** 武器の確定: 全ての攻撃が会心(combat/hit/Crit から)。 */
    public static double critBonus(LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer p)) return 0.0;
        if (on(p, Kind.CERTAIN, Form.ARMS)) return 1.0;
        double simple = SimpleBreaks.level(p, Kind.CERTAIN, true);   // 単純な確定
        if (simple > 0) return SimpleBreaks.CERTAIN_CRIT * simple;   // 依頼者の指示 2026-11-24「会心率を上げるだけに」: 武器・変身 +50%、陣 +25%
        Field fz = fieldAt(p, Kind.CERTAIN);
        return fz != null ? FIELD_CRIT * fz.strength : 0.0;   // 領域: 陣の中の味方 +20%
    }

    /** 変身の確定: 会心率をこの値に決める(-1 = 決めない)。強くで +20% ずつ足す。 */
    public static double fixedCrit(LivingEntity attacker) {
        return attacker instanceof ServerPlayer p && on(p, Kind.CERTAIN, Form.MORPH) ? MORPH_CRIT * state(p).scale : -1;
    }

    /** 武器の確定の強く: 会心の倍率 +20% ずつ。 */
    public static double critDamageBonus(LivingEntity attacker) {
        return attacker instanceof ServerPlayer p && on(p, Kind.CERTAIN, Form.ARMS) ? state(p).scale - 1 : 0.0;
    }

    /** 会心が出た(Crit から。きっかけ)。 */
    public static void onCrit(LivingEntity attacker) {
        if (attacker instanceof ServerPlayer p) charge(p, "crit");
    }

    /** 武器の確定: 防御(防具の値)を無視する。 */
    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer p && on(p, Kind.CERTAIN, Form.ARMS))
            event.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> 0F);
    }

    // ---- 傷の出入り

    /** 補正(足し算: DamageSum。2026-11-25): 時止め(防具)の強く = 無敵の間の攻撃の上乗せ。 */
    @SubscribeEvent
    public static void onDamageBonus(LivingDamageEvent.Pre event) {
        if (inner || event.getEntity().level().isClientSide || event.getNewDamage() <= 0) return;
        if (event.getSource().getEntity() instanceof ServerPlayer a && a != event.getEntity()) {
            State st = STATES.get(a.getUUID());
            if (st != null && on(a, Kind.STOP, Form.ARMOR)) com.mmmo.combat.DamageSum.outMult(event.getEntity(), event.getSource(), st.scale);
        }
    }

    /** 補正の後の傷で決まる物(逆因果・死の継承・巻き戻し・時止め・確定・遅延)。 */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (inner) return;
        LivingEntity hurt = event.getEntity();
        if (hurt.level().isClientSide) return;
        float dmg = event.getNewDamage();
        if (dmg <= 0) return;
        Entity src = event.getSource().getEntity();
        long now = hurt.level().getGameTime();
        if (src instanceof ServerPlayer a && a != hurt) {
            State st = STATES.get(a.getUUID());
            if (st != null) {
                // 逆因果(武器): 先に入れたので、その振りの当たりは入らない
                if (st.preTarget != null && st.preTarget.equals(hurt.getUUID()) && now < st.preUntil && event.getSource().getDirectEntity() == a && !SkillEffects.applying()) {
                    st.preTarget = null;
                    event.setNewDamage(0F);
                    return;
                }
            }
        }
        if (hurt instanceof ServerPlayer p) {
            ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(p, ServerPlayerPatch.class);
            if (patch != null && com.mmmo.combat.weapon.Shield.guarding(patch)) charge(p, "guard");
            State st = STATES.get(p.getUUID());
            if (st != null) {
                // 変身の死の継承: 倒れる傷を、命を 1 つ使って耐える
                if (st.active == Kind.INHERIT && st.form == Form.MORPH && now < st.until && dmg >= p.getHealth() && st.lives > 0) {
                    st.lives--;
                    dmg = 0F;
                    p.setHealth(Math.max(p.getHealth(), p.getMaxHealth() * RISE_HEALTH));
                    Desarias.fx(p, SoundEvents.TOTEM_USE);
                }
                if (st.active == Kind.REWIND && st.form == Form.MORPH && now < st.until) st.taken += Math.min(dmg, p.getHealth());
                if (st.active != null && now < st.until && st.form == Form.ARMOR) {
                    LivingEntity foe = src instanceof LivingEntity l && !(l instanceof Player) ? l : null;
                    switch (st.active) {
                        case STOP -> dmg = 0F;
                        case CERTAIN -> {
                            // 強く: 受けるはずだった傷の 20% ずつを、攻撃した敵へ返す
                            if (foe != null && st.scale > 1) hurtInner(foe, p, dmg * (st.scale - 1));
                            dmg = Math.min(dmg, 1F);
                        }
                        case DELAY -> {
                            if (foe != null) {
                                st.late.add(new Late(dmg * Math.max(0.2F, 1 - (st.scale - 1)), foe.getUUID(), now + LATE_TICKS));   // 強く: 遅れて来る傷 −20%
                                dmg = 0F;
                            }
                        }
                        case REWIND -> {
                            if (dmg >= p.getHealth()) {
                                dmg = 0F;
                                rewind(p, st, now);
                            }
                        }
                        default -> { }
                    }
                }
            }
        }
        event.setNewDamage(Math.max(0F, dmg));
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (inner) return;
        LivingEntity hurt = event.getEntity();
        float dmg = event.getNewDamage();
        if (dmg <= 0 || hurt.level().isClientSide) return;
        long now = hurt.level().getGameTime();
        if (event.getSource().getEntity() instanceof ServerPlayer a && a != hurt) {
            DesariaData d = Desarias.get(a);
            Kind k = kind(d);
            if (k != null) {
                State st = state(a);
                if (!a.onGround() && !a.isInWater() && !a.isPassenger()) charge(a, "air");
                if (a.getHealth() <= a.getMaxHealth() * LOW_HEALTH) charge(a, "low");
                Form f = Form.effective(d.form());
                // 巻き戻し(武器): 与えた傷を覚えておく
                if (k == Kind.REWIND && f == Form.ARMS) {
                    st.hits.addLast(new Hit(hurt.getUUID(), dmg, now, hurt.position()));
                    while (!st.hits.isEmpty() && st.hits.peekFirst().time < now - REWIND_HITS) st.hits.removeFirst();
                }
                // 時止め(武器): 当てた敵の時を止める(1 回の決まり破りで 1 体につき 1 度)
                if (on(a, Kind.STOP, Form.ARMS) && st.stopped.add(hurt.getUUID())) {
                    int ticks = Math.round(STOP_TICKS * st.scale * (boss(hurt) ? 0.5F : 1F));
                    hurt.addEffect(new MobEffectInstance(ModEffects.STUN, ticks, 0, false, true, true));
                    hurt.setDeltaMovement(Vec3.ZERO);
                    SkillFx.send(a.serverLevel(), SkillFx.Kind.CIRCLE, hurt.position(), 0F, 1.5F, 0, color(a), false);
                    if (st.stopped.size() >= stopCount(d)) end(a, st);   // 回数を使い切った(長くで +1)
                }
            }
        }
        if (hurt instanceof ServerPlayer p && has(p)) {
            if (p.getHealth() <= p.getMaxHealth() * LOW_HEALTH) charge(p, "low");
        }
    }

    @SubscribeEvent
    public static void onDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide || dead instanceof Player) return;
        fieldDeath(dead);
        if (event.getSource().getEntity() instanceof ServerPlayer a && on(a, Kind.INHERIT, Form.MORPH)) {
            State st = state(a);
            st.lives = Math.min(MORPH_LIVES, st.lives + 1);   // 変身の死の継承: 倒した数だけ命が増える
        }
    }

    // ---- 死の継承(武器 = 二度死ぬ)

    /**
     * 武器の死の継承「二度死ぬ」(依頼者の決定 2026-11-19): 効いている間に倒した敵は、もう一度倒された扱いになる。
     * 倒した本人の報酬(経験値・ヴェル・落とし物: mob/MmmoMob)と依頼の数(quest/QuestRunner)が 2 回分。ボスは除く(主の証などが 2 つ出ないように。私の判断)。
     */
    public static int kills(@Nullable Entity killer, LivingEntity dead) {
        if (killer instanceof ServerPlayer sp && !boss(dead) && SimpleBreaks.covers(sp, Kind.INHERIT) && !on(sp, Kind.INHERIT, Form.ARMS)) return SimpleBreaks.kills(sp);
        if (!(killer instanceof ServerPlayer p) || !on(p, Kind.INHERIT, Form.ARMS) || boss(dead)) return 1;
        return p.getRandom().nextFloat() < state(p).scale - 1 ? 3 : 2;   // 強く: 20% ずつ 3 回分
    }

    // ---- 死の継承(防具)・巻き戻し

    /** 倒れる傷を受けた: REWIND_BACK 前の自分(位置・体力・マナ・状態異常)に戻る。 */
    private static void rewind(ServerPlayer p, State st, long now) {
        Snap to = null;
        for (Snap s : st.snaps) {
            if (to == null || s.time <= now - REWIND_BACK) to = s;
            else break;
        }
        st.active = null;
        Desarias.fx(p, SoundEvents.TOTEM_USE);
        if (to == null) {
            p.setHealth(Math.max(p.getHealth(), p.getMaxHealth() * RISE_HEALTH));
            return;
        }
        p.teleportTo(to.pos.x, to.pos.y, to.pos.z);
        p.setHealth(Math.max(1F, Math.min(p.getMaxHealth(), to.health)));
        MagicData magic = MagicData.getPlayerMagicData(p);
        magic.setMana(to.mana);
        if (p.connection != null) PacketDistributor.sendToPlayer(p, new SyncManaPacket(magic));
        p.removeAllEffects();
        for (MobEffectInstance e : to.effects) p.addEffect(new MobEffectInstance(e));
        if (st.scale > 1) p.heal(p.getMaxHealth() * (st.scale - 1));   // 強く: 体力 2 割上乗せ
    }

    /** 武器の巻き戻し: 直前の自分の攻撃が、もう一度全部起きる(同じ敵へ。居なければその場の近くの敵へ)。 */
    private static void replay(ServerPlayer p, State st, float scale) {
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        List<Hit> hits = new ArrayList<>();
        for (Hit h : st.hits) if (h.time >= now - REWIND_HITS) hits.add(h);
        st.hits.clear();
        int i = 0;
        for (Hit h : hits) {
            Scheduler.later(level, 2 + 2 * i++, () -> {
                if (!p.isAlive() || p.isRemoved()) return;
                LivingEntity t = level.getEntity(h.target) instanceof LivingEntity l && l.isAlive() ? l : null;
                if (t == null) t = level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(h.pos, h.pos).inflate(3), e -> e != p && e.isAlive() && SkillEffects.canHit(p, e))
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(h.pos))).orElse(null);
                if (t == null) return;
                hurtInner(t, p, h.amount * scale);
                SkillFx.send(level, SkillFx.Kind.IMPACT, t.position().add(0, t.getBbHeight() * 0.6, 0), 0F, 1F, 0, color(p), false);
            });
        }
    }

    /** テスト: 覚えている与えた傷の数。 */
    public static int remembered(ServerPlayer p) {
        State st = STATES.get(p.getUUID());
        return st == null ? 0 : st.hits.size();
    }

    // ---- 毎 tick

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (p.tickCount % 20 == 0 && !state(p).ensured) {
            state(p).ensured = true;
            if (ensure(p)) Desarias.sync(p);
        }
        Field fz = FIELDS.get(p.getUUID());
        if (fz != null) {
            if (fz.until <= p.serverLevel().getGameTime()) clearField(p);
            else if (p.tickCount % 10 == 0) tickField(p, fz);
        }
        State st = STATES.get(p.getUUID());
        if (st == null) return;
        long now = p.serverLevel().getGameTime();
        if (st.active != null && st.form == Form.MORPH) {
            if (now >= st.until && Desarias.get(p).arms().on()) Desarias.toggleOn(p);   // 変身の長さが切れた
            if (!Desarias.get(p).arms().on() || !p.isAlive()) morphEnd(p, st);
            else if (st.active == Kind.DELAY && p.tickCount % 20 == 0) morphDelay(p, st);
        }
        if (st.active != null && now >= st.until) end(p, st);
        // 遅延(防具): 遅れて来る傷。攻撃した敵が倒れていれば消える
        if (!st.late.isEmpty()) {
            for (Iterator<Late> it = st.late.iterator(); it.hasNext(); ) {
                Late l = it.next();
                if (l.due > now) continue;
                it.remove();
                if (!p.isAlive() || !(p.serverLevel().getEntity(l.attacker) instanceof LivingEntity a) || !a.isAlive()) continue;
                inner = true;
                try {
                    p.invulnerableTime = 0;
                    p.hurt(p.damageSources().generic(), l.amount);
                } finally {
                    inner = false;
                }
            }
        }
        // 巻き戻し(防具): 自分の写しを取っておく
        if (p.tickCount % SNAP_EVERY == 0 && p.isAlive()) {
            DesariaData d = Desarias.get(p);
            if (kind(d) == Kind.REWIND && Form.effective(d.form()) == Form.ARMOR) {
                List<MobEffectInstance> effects = new ArrayList<>();
                for (MobEffectInstance e : p.getActiveEffects()) effects.add(new MobEffectInstance(e));
                st.snaps.addLast(new Snap(now, p.position(), p.getHealth(), MagicData.getPlayerMagicData(p).getMana(), effects));
                while (st.snaps.size() > REWIND_BACK / SNAP_EVERY + 2) st.snaps.removeFirst();
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            end(p, STATES.get(p.getUUID()));
            clearField(p);
            if (INSIDE.remove(p.getUUID()) != null) leftField(p);
        }
        STATES.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
        FIELDS.clear();
        INSIDE.clear();
    }
}
