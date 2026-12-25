package com.mmmo.desaria;

import com.mmmo.Mmmo;
import com.mmmo.core.Scheduler;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.loot.GearGen;
import com.mmmo.mob.status.StatusEffect;
import com.mmmo.party.Parties;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.playerclass.Stat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * デザリア(作り直し 2026-11-13。依頼者の資料「<エンブリオ>設定まとめとMinecraft再現案」を本作の言葉で。型は武具型の武器だけ)。
 * 流れ: 願いを選ぶ(種。行動を観察)→ 経験値か初めての瀕死で孵化(形態 1。銘・モチーフ名・武器の形・補正・固有スキル)→ 個体ごとの経験の閾値で形態 2〜6(候補 3 つから選ぶ)
 * → 最後の形態は孵化の時に決まる隠し条件。上級(形態 4)で必殺スキルが決まり、必殺の枠はそれだけになる(クラスの必殺技は使わない)。
 * 強さ: 補正のランク(振り分けた点の効き × (1 + 補正))・武器の性能(攻撃力の上乗せ)・部品(固有スキルとパッシブ)。どれもデザリアの武器を手に持っている時だけ効く。
 * 武器は落とせない・死んでも消えない。持ち主が倒れると壊れ、時間で再生する。キー(既定 B)で紋章との出し入れ。
 * 今効いている条件つきのパッシブはメモリだけに持ち、10 tick ごとに見直す。行動の集計はメモリに貯めて、200 tick ごと・候補を作る前・ログアウトで保存する。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Desarias {

    public static final RpgJsonLoader<WishDef> WISHES = new RpgJsonLoader<>("desaria/wishes", WishDef.CODEC, Map.of());
    public static final RpgJsonLoader<PartDef> PARTS = new RpgJsonLoader<>("desaria/parts", PartDef.CODEC, Map.of());

    /** 見直しの間隔、集計を保存する間隔、領域が切れるまで、印の粒を出す間隔、持ち物を確かめる間隔(tick)。 */
    public static final int UPDATE_INTERVAL = 10, FLUSH_INTERVAL = 200, AURA_TICKS = 25, AURA_PARTICLE_INTERVAL = 20, ARMS_CHECK_INTERVAL = 20;
    /** クールタイムの下限(元の長さに対する割合。カードと同じ)。 */
    public static final double MIN_COOLDOWN = 0.4;
    /** 上級(必殺スキルが決まる形態)。 */
    public static final int UPPER_TIER = 4;
    /** 武具型の呼び出しで剣が手に渡るまで(tick。裂け目の演出 client/fx/ArmsRiftRender と同じ時刻。剣は持ち手からゆっくり出る)、演出を送る範囲(ブロック)。 */
    public static final int SUMMON_TICKS = 26;
    /** 武器に宿っている長さ(tick)。依頼者の指示 2026-11-20: 1 分。権能の効き目はそれより短く、その間だけ武器がきらめく(Breaks.glint)。 */
    public static final int INHABIT_TICKS = 1200;
    public static final double RIFT_RANGE = 48;
    /** 呼び出し中の人(UUID → 押した時刻)。 */
    private static final Map<UUID, Long> SUMMONING = new HashMap<>();
    /** 仲間の領域から受けている効果の印(今効いている物の名前の頭)。 */
    private static final String AURA_KEY = "aura:";
    /** ランクの表示(0 = G 〜 7 = S)。 */
    public static final String RANK_LETTERS = "GFEDCBAS";

    public enum Result { OK, NO_CLASS, HAS_WISH, UNKNOWN, BAD_NAME, NOT_READY, BAD_INDEX, NOT_HATCHED, BROKEN, FULL, STOWED, HAS_FORM, NOT_BUILT, NO_WEAPON, NO_CHEST, NOT_TOWN, NO_SEAT, TAKEN }

    /** 「初めて瀕死になった」の集計の名前(孵化の条件の 1 つ)。 */
    public static final String LOW_HP_RECORD = "low_hp";

    /** 今効いている合計(DesariaStat の並び)。 */
    public record Active(double[] stats) {
        public static final Active NONE = new Active(new double[DesariaStat.values().length]);

        public double stat(DesariaStat s) {
            return stats[s.ordinal()];
        }
    }

    /** プレイヤーごとの、保存しない状態。 */
    private static final class Runtime {
        /** 今効いている条件つきの部品(部品の名前か、AURA_KEY + 部品)→ 終わりの時刻(状態で効いている物は Long.MAX_VALUE)。 */
        final Map<String, Long> until = new HashMap<>();
        Set<String> keys = Set.of();
        /** まだ保存していない集計。 */
        final Map<String, Long> pending = new HashMap<>();
        Active active = Active.NONE;
        boolean toldWish, toldHatch;
        int toldTier = -1;
        /** 前に見た時に顕現していたか(武具 = 武器を手に持つ、鎧装 = 纏う)。 */
        boolean holding;
    }

    private static final Map<UUID, Runtime> RUNTIME = new HashMap<>();

    private Desarias() {}

    /** 「種が目覚めた」をこの人へもう知らせたか(確かめ用)。 */
    public static boolean toldSeed(Player p) {
        return runtime(p).toldWish;
    }

    private static Runtime runtime(Player p) {
        return RUNTIME.computeIfAbsent(p.getUUID(), k -> new Runtime());
    }

    @Nullable
    public static WishDef wish(String id) {
        return id.isEmpty() ? null : WISHES.get(Mmmo.id(id));
    }

    /** デザリアのアクティブスキルを使うか(依頼者の指示 2026-11-14 に一旦無し → 2026-11-16 にデザリア限定のスキルとして作り直して戻した。desaria/DesariaSkills)。 */
    public static final boolean ACTIVE_SKILLS = false;   // デザリアのスキルは消した(2026-11-19)

    /** 部品のうちアクティブスキルの物(頁で「アクティブスキル」と「パッシブスキル」に分けて出す)。 */
    public static List<String> actives(java.util.Collection<String> parts) {
        List<String> out = new java.util.ArrayList<>();
        if (!ACTIVE_SKILLS) return List.of();
        for (String id : parts) {
            PartDef d = part(id);
            if (d != null && !d.skill().isEmpty()) out.add(id);
        }
        return List.copyOf(out);
    }

    @Nullable
    public static PartDef part(String id) {
        return id.isEmpty() || !ResourceLocation.isValidPath(id) ? null : PARTS.get(Mmmo.id(id));
    }

    public static Map<String, WishDef> wishes() {
        Map<String, WishDef> out = new TreeMap<>();
        WISHES.all().forEach((k, v) -> out.put(k.getPath(), v));
        return out;
    }

    public static Map<String, PartDef> parts() {
        Map<String, PartDef> out = new TreeMap<>();
        PARTS.all().forEach((k, v) -> out.put(k.getPath(), v));
        return out;
    }

    /**
     * デザリアを使うか(依頼者の決定 2026-12-08「やっぱ無しにしよう」「あとは残しといて」: 止める。コードと保存の記録は残し、効き目だけ止める)。
     * 止めている間は get が空のデザリアを返し、set は記録を書き換えない(誰も孵化していない扱い)。戻すなら true。
     */
    public static final boolean ON = false;
    /** 止めている間も動かす人(試験用)。 */
    private static final Set<UUID> TEST_ON = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** この人にデザリアが効くか。 */
    public static boolean on(Player p) {
        return ON || TEST_ON.contains(p.getUUID());
    }

    /** 止めている間も、この人だけデザリアを動かす(試験用)。 */
    public static void testOn(Player p) {
        TEST_ON.add(p.getUUID());
    }

    /** 今効いているデザリア(止めている間は空)。 */
    public static DesariaData get(Player p) {
        return on(p) ? stored(p) : DesariaData.NEW;
    }

    /** 保存の記録そのもの(止めている間も消さない。キャラの入れ替えが読む)。 */
    public static DesariaData stored(Player p) {
        return p.getData(ModAttachments.DESARIA);
    }

    public static void set(ServerPlayer p, DesariaData data) {
        if (on(p)) p.setData(ModAttachments.DESARIA, data);
    }

    // ---- 宿る(依頼者の決定 2026-11-19: デザリアは物として出さず、落とし物や製作の装備に宿る)

    /** デザリアが宿っている印の付いた物か(持ち主や世代は問わない。売る・取引・溶かしを断る所が見る)。 */
    public static boolean isArms(ItemStack stack) {
        return !stack.isEmpty() && stack.has(ModDataComponents.DESARIA_ARMS.get());
    }

    /** その人のデザリアが今そこに宿っているか(持ち主・世代・型・時刻)。 */
    public static boolean seatValid(Player p, ItemStack stack) {
        ArmsTag tag = stack.isEmpty() ? null : stack.get(ModDataComponents.DESARIA_ARMS.get());
        DesariaData data = get(p);
        if (tag == null || tag.legacy() || !data.hatched() || !tag.owner().equals(p.getUUID()) || tag.gen() != data.arms().gen()) return false;
        Form f = Form.effective(data.form());
        // 防具も権能の間だけ宿る(2026-11-25。前の「ずっと宿る」STAY の印は効かない)
        return tag.until() != ArmsTag.STAY && (f == Form.ARMOR || f == Form.ARMS) && tag.until() > p.level().getGameTime();
    }

    /** 武器のデザリア: 利き手の武器に宿っている間か(Q を押してから INHABIT_TICKS)。 */
    public static boolean inhabiting(Player p) {
        return seatValid(p, p.getMainHandItem());
    }

    /** 防具のデザリア: 着ている胸の防具に宿っているか。 */
    public static boolean seated(Player p) {
        return seatValid(p, p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST));
    }

    /** その人の型(まだ選んでいない人は武具)。 */
    public static Form form(Player p) {
        return Form.effective(get(p).form());
    }

    /**
     * 顕現しているか(補正・性能・パッシブ・デザリアのスキルはこの時だけ)。武具 = デザリアの武器を利き手に持つ、
     * ほかの型 = 出し入れの状態が on で、壊れていない。
     */
    public static boolean manifested(Player p) {
        DesariaData data = get(p);
        if (!data.hatched()) return false;
        Form f = Form.effective(data.form());
        if (data.arms().broken() > p.level().getGameTime()) return false;
        if (f == Form.ARMS) return inhabiting(p);
        if (f == Form.ARMOR) return seated(p);
        // 領域は実体が無いので、壊れていない間はいつも顕現の扱い(陣は Q で張る: Domain)
        return f == Form.FIELD || data.arms().on();
    }

    /** 顕現の印(同期する能力値 mmmo:desaria_manifest の値。0 = していない。見ている他人のクライアントが見た目に使う)。 */
    public static int manifestCode(Player p) {
        if (!manifested(p)) return 0;
        Wish w = Wish.of(get(p).wish());
        return (form(p).ordinal() + 1) * 16 + (w == null ? 0 : w.ordinal());
    }

    /** 印から型(していなければ null)。クライアントでも使う。 */
    @Nullable
    public static Form manifestForm(net.minecraft.world.entity.LivingEntity e) {
        var a = e.getAttribute(com.mmmo.core.registry.ModAttributes.DESARIA_MANIFEST);
        int code = a == null ? 0 : (int) Math.round(a.getValue());
        int f = code / 16 - 1;
        return code <= 0 || f < 0 || f >= Form.values().length ? null : Form.values()[f];
    }

    /** 印から願い(していなければ null)。 */
    @Nullable
    public static Wish manifestWish(net.minecraft.world.entity.LivingEntity e) {
        var a = e.getAttribute(com.mmmo.core.registry.ModAttributes.DESARIA_MANIFEST);
        int code = a == null ? 0 : (int) Math.round(a.getValue());
        return code <= 0 ? null : Wish.values()[Math.min(code % 16, Wish.values().length - 1)];
    }

    /** 必殺の枠(Q)のスキル。2026-11-19: Q はデザリアの決まり破り専用で、スキルは入らない(記録の ultimate は残す)。 */
    public static String ultimate(Player p) {
        return "";
    }

    /** 名前(付けていなければ【銘 モチーフ】)。 */
    public static MutableComponent displayName(DesariaData data) {
        MutableComponent full = Component.literal("【").append(Component.translatable("desaria.mmmo.title." + data.title()))
                .append(Component.translatable("desaria.mmmo.kind." + kindKey(data))).append(" ").append(Component.translatable("desaria.mmmo.motif." + data.motif())).append("】");
        return data.name().isEmpty() ? full : Component.literal(data.name() + " ").append(full);
    }

    /** 名前に入る種類の字の鍵(武具 = 武器の種類、ほかの型 = 型: 鎧・域・従・騎・化)。 */
    public static String kindKey(DesariaData data) {
        Form f = Form.effective(data.form());
        return f == Form.ARMS ? data.kind() : "form_" + f.id();
    }

    /** 必殺スキルの名前(《言葉、モチーフ》)。 */
    public static MutableComponent ultimateName(DesariaData data) {
        return Component.literal("《").append(Component.translatable("desaria.mmmo.ult_word." + data.ultimate())).append("、")
                .append(Component.translatable("desaria.mmmo.motif." + data.motif())).append("》");
    }

    /** 変身型の出し入れ(変身する/解く。壊れている間はできない)。武器・防具・領域は使わない。 */
    public static Result toggleOn(ServerPlayer p) {
        DesariaData data = get(p);
        if (!data.hatched()) return Result.NOT_HATCHED;
        long now = p.serverLevel().getGameTime();
        if (data.arms().broken() > now) return Result.BROKEN;
        boolean on = !data.arms().on();
        set(p, data.withArms(data.arms().with(data.arms().gen(), 0L, on)));
        if (!on) {
            Domain.clear(p);
            com.mmmo.desaria.morph.Morphs.clear(p);
        }
        p.displayClientMessage(Component.translatable("mmmo.desaria." + form(p).id() + (on ? ".on" : ".off")), true);
        if (on) fx(p, SoundEvents.ARMOR_EQUIP_NETHERITE.value());
        update(p);
        Progression.applyStats(p, false);
        return on ? Result.OK : Result.STOWED;
    }

    static void fx(ServerPlayer p, net.minecraft.sounds.SoundEvent sound) {
        Wish w = Wish.of(get(p).wish());
        p.serverLevel().sendParticles(new DustParticleOptions(Vec3.fromRGB24(w == null ? 0xFFFFFF : w.color()).toVector3f(), 1.2F), p.getX(), p.getY() + 1.0, p.getZ(), 30, 0.4, 0.6, 0.4, 0);
        p.serverLevel().playSound(null, p.blockPosition(), sound, SoundSource.PLAYERS, 0.9F, 0.9F);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 0.8F);
    }

    /**
     * 武器のデザリア(Q): 持っている武器へ、異次元の裂け目から宿る(依頼者の決定 2026-11-19)。裂け目が開き、SUMMON_TICKS 後に宿る(その間にもう一度押しても何もしない)。
     * 宿っている間(INHABIT_TICKS)はデザリアの姿になり、終わると抜ける(leave)。見た目は client/fx/ArmsRiftRender。
     */
    public static Result inhabit(ServerPlayer p) {
        return inhabit(p, INHABIT_TICKS, null);
    }

    /** ticks = 宿っている長さ、after = 宿り終えた時(true)か宿れなかった時(false)に呼ぶ(決まり破りの始まり: Breaks.fire)。 */
    public static Result inhabit(ServerPlayer p, int ticks, @Nullable java.util.function.Consumer<Boolean> after) {
        Result ready = canInhabit(p);
        if (ready != Result.OK) return ready;
        UUID id = p.getUUID();
        if (SUMMONING.containsKey(id) || inhabiting(p)) return Result.OK;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        DesariaData data = get(p);
        Wish w = Wish.of(data.wish());
        float yaw = p.getYRot();
        Vec3 fwd = Vec3.directionFromRotation(0, yaw), right = new Vec3(-fwd.z, 0, fwd.x);
        ItemStack preview = p.getMainHandItem().copy();
        preview.set(ModDataComponents.DESARIA_ARMS.get(), new ArmsTag(id, data.arms().gen() + 1, data.wish(), now + SUMMON_TICKS + ticks, DesariaArmsLooks.assign(p, preview)));
        Vec3 at = p.getEyePosition().add(fwd.scale(1.3)).add(right.scale(0.6)).add(0, 0.4, 0);
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, RIFT_RANGE, new ArmsRiftPayload(p.getId(), true, preview, w == null ? 0xFFFFFF : w.color(), yaw, at.x, at.y, at.z));
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6F, 0.55F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 0.7F);
        SUMMONING.put(id, now);
        Scheduler.later(level, SUMMON_TICKS, () -> {
            Long token = SUMMONING.get(id);
            if (token == null || token != now) return;
            SUMMONING.remove(id);
            boolean ok = p.isAlive() && !p.isRemoved() && inhabitNow(p, ticks) == Result.OK && inhabiting(p);
            if (after != null) after.accept(ok);
            sync(p);
        });
        return Result.OK;
    }

    static Result canInhabit(ServerPlayer p) {
        DesariaData data = get(p);
        if (!data.hatched()) return Result.NOT_HATCHED;
        if (form(p) != Form.ARMS) return Result.NOT_READY;
        if (data.arms().broken() > p.serverLevel().getGameTime()) return Result.BROKEN;
        ItemStack hand = p.getMainHandItem();
        if (com.mmmo.loot.Gear.slotOf(hand) != com.mmmo.core.balance.GearSlot.WEAPON) return Result.NO_WEAPON;
        return Result.OK;
    }

    /** 演出なしで今すぐ、持っている武器に宿る(裂け目の後と、テストから)。世代を 1 つ進める(前の印は外れる)。 */
    public static Result inhabitNow(ServerPlayer p) {
        return inhabitNow(p, INHABIT_TICKS);
    }

    public static Result inhabitNow(ServerPlayer p, int ticks) {
        Result ready = canInhabit(p);
        if (ready != Result.OK) return ready;
        if (inhabiting(p)) return Result.OK;
        ServerLevel level = p.serverLevel();
        DesariaData next = get(p).withArms(get(p).arms().with(get(p).arms().gen() + 1, 0L, false));
        set(p, next);
        int gen = next.arms().gen();
        p.getMainHandItem().set(ModDataComponents.DESARIA_ARMS.get(), new ArmsTag(p.getUUID(), gen, next.wish(), level.getGameTime() + ticks, DesariaArmsLooks.assign(p, p.getMainHandItem())));
        Scheduler.later(level, ticks, () -> leaveIfDue(p, gen));
        update(p);
        Progression.applyStats(p, false);
        return Result.OK;
    }

    /** 宿っている武器の残りを ticks に戻す(宿っている間に権能を放った時。2026-11-25: 前は INHABIT_TICKS)。抜ける予約は世代で見るので、同じ世代のまま時刻だけ延ばす。 */
    public static void inhabitAgain(ServerPlayer p, int ticks) {
        ItemStack hand = p.getMainHandItem();
        ArmsTag tag = hand.get(ModDataComponents.DESARIA_ARMS.get());
        if (tag == null || !inhabiting(p)) return;
        long until = p.serverLevel().getGameTime() + ticks;
        if (tag.until() >= until) return;
        hand.set(ModDataComponents.DESARIA_ARMS.get(), new ArmsTag(tag.owner(), tag.gen(), tag.wish(), until, tag.look()));
        int gen = tag.gen();
        Scheduler.later(p.serverLevel(), ticks, () -> leaveIfDue(p, gen));
    }

    /** 予約した時刻に抜ける(その世代の印の時刻がまだ先なら、延ばした後の予約に任せる)。 */
    static void leaveIfDue(ServerPlayer p, int gen) {
        if (p.isRemoved()) return;
        long now = p.serverLevel().getGameTime();
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ArmsTag t = inv.getItem(i).isEmpty() ? null : inv.getItem(i).get(ModDataComponents.DESARIA_ARMS.get());
            if (t != null && !t.legacy() && t.owner().equals(p.getUUID()) && t.gen() == gen && t.until() > now + 1) return;
        }
        leave(p, gen);
    }

    /** 武器から抜ける(その世代の印を外す。装備は残る)。抜けた時は手の脇の裂け目へ戻る演出を送る。 */
    public static void leave(ServerPlayer p, int gen) {
        if (p.isRemoved()) return;
        Inventory inv = p.getInventory();
        ItemStack was = ItemStack.EMPTY;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            ArmsTag tag = s.isEmpty() ? null : s.get(ModDataComponents.DESARIA_ARMS.get());
            if (tag == null || tag.legacy() || tag.until() == ArmsTag.STAY || !tag.owner().equals(p.getUUID()) || tag.gen() != gen) continue;
            was = s.copy();
            s.remove(ModDataComponents.DESARIA_ARMS.get());
        }
        if (was.isEmpty()) return;
        ServerLevel level = p.serverLevel();
        Wish w = Wish.of(get(p).wish());
        float yaw = p.getYRot();
        Vec3 fwd = Vec3.directionFromRotation(0, yaw), right = new Vec3(-fwd.z, 0, fwd.x);
        Vec3 at = p.position().add(fwd.scale(0.55)).add(right.scale(0.75)).add(0, 1.0, 0);
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, RIFT_RANGE, new ArmsRiftPayload(p.getId(), false, was, w == null ? 0xFFFFFF : w.color(), yaw, at.x, at.y, at.z));
        level.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.5F, 1.5F);
        update(p);
        Progression.applyStats(p, false);
        sync(p);
    }

    /** 宿る演出の間(裂け目が開いてから宿るまで)か。 */
    public static boolean summoning(Player p) {
        return SUMMONING.containsKey(p.getUUID());
    }

    /**
     * 防具のデザリア: 今着ている胸の防具に ticks の間だけ宿る(依頼者の指示 2026-11-25: 権能を放った時に、今着ている胸へ勝手に宿る。町で移すのは無し。
     * 前は町で宿して着ている間ずっと)。世代を 1 つ進めるので、前に宿っていた防具の印は外れる(持ち物の中はすぐ、しまってある物は次に持った時)。
     */
    public static Result seat(ServerPlayer p, int ticks) {
        DesariaData data = get(p);
        if (!data.hatched()) return Result.NOT_HATCHED;
        if (form(p) != Form.ARMOR) return Result.NOT_READY;
        ItemStack chest = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        if (com.mmmo.loot.Gear.slotOf(chest) != com.mmmo.core.balance.GearSlot.CHEST) return Result.NO_CHEST;
        DesariaData next = data.withArms(data.arms().with(data.arms().gen() + 1, data.arms().broken(), false));
        set(p, next);
        int gen = next.arms().gen();
        chest.set(ModDataComponents.DESARIA_ARMS.get(), new ArmsTag(p.getUUID(), gen, next.wish(), p.serverLevel().getGameTime() + ticks));
        Scheduler.later(p.serverLevel(), ticks, () -> unseatIfDue(p, gen));
        checkInventory(p);
        fx(p, SoundEvents.ARMOR_EQUIP_NETHERITE.value());
        p.displayClientMessage(Component.translatable("mmmo.desaria.armor.on", chest.getHoverName()), true);
        update(p);
        Progression.applyStats(p, false);
        return Result.OK;
    }

    /** 防具の宿りが切れた: その世代の印を外して、姿と能力値を戻す(演出なし)。 */
    static void unseatIfDue(ServerPlayer p, int gen) {
        if (p.isRemoved()) return;
        long now = p.serverLevel().getGameTime();
        boolean changed = false;
        for (ItemStack s : java.util.List.of(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST))) {
            ArmsTag t = s.isEmpty() ? null : s.get(ModDataComponents.DESARIA_ARMS.get());
            if (t == null || t.legacy() || !t.owner().equals(p.getUUID()) || t.gen() != gen || t.until() > now + 1) continue;
            s.remove(ModDataComponents.DESARIA_ARMS.get());
            changed = true;
        }
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            ArmsTag t = s.isEmpty() ? null : s.get(ModDataComponents.DESARIA_ARMS.get());
            if (t == null || t.legacy() || !t.owner().equals(p.getUUID()) || t.gen() != gen || t.until() > now + 1 || t.until() == ArmsTag.STAY) continue;
            if (Form.effective(get(p).form()) != Form.ARMOR) continue;
            s.remove(ModDataComponents.DESARIA_ARMS.get());
            changed = true;
        }
        if (!changed) return;
        update(p);
        Progression.applyStats(p, false);
        sync(p);
    }

    /** Q(必殺の枠のキー。hold = 押した長さ tick): 最後の形態で必殺のゲージが満ちていれば最終スキル、ほかは型ごとの働き。 */
    public static void onKey(ServerPlayer p, int hold) {
        if (FinalSkill.has(p) && com.mmmo.skill.SkillRunner.gauge(p) >= com.mmmo.skill.SkillRunner.GAUGE_MAX && FinalSkill.cooldownLeft(p) <= 0 && manifested(p)) {
            com.mmmo.skill.SkillRunner.use(p, com.mmmo.skill.SkillRunner.ULTIMATE_SLOT);
            return;
        }
        Result r = Result.OK;
        switch (form(p)) {
            case FIELD -> {
                if (Breaks.has(p)) {
                    r = Breaks.fire(p, hold);   // 権能の陣(2026-11-20)
                    break;
                }
                // 領域: 押した長さで陣を張る
                Domain.Result d = Domain.plant(p, hold);
                switch (d) {
                    case COOLDOWN -> p.displayClientMessage(Component.translatable("mmmo.desaria.field.cooldown", (Domain.cooldownLeft(p) + 19) / 20), true);
                    case BROKEN -> r = Result.BROKEN;
                    case NO_VEL -> p.displayClientMessage(Component.translatable("mmmo.desaria.field.no_vel", Domain.wealthFee(p)), true);
                    case NOT_HATCHED -> r = Result.NOT_HATCHED;
                    default -> { }
                }
            }
            // 武器と防具: 決まり破りを放つ(Breaks。決まり破りの無い願いは、武器は宿るだけ・防具は何もしない)
            case ARMS -> r = Breaks.has(p) ? Breaks.fire(p) : inhabit(p);
            case MORPH -> r = Breaks.has(p) ? Breaks.fire(p, hold) : toggleOn(p);
            case ARMOR -> r = !get(p).hatched() ? Result.NOT_HATCHED : Breaks.has(p) ? Breaks.fire(p) : Result.OK;   // 宿るのは権能を放った時(2026-11-25)
        }
        tell(p, r);
    }

    private static void tell(ServerPlayer p, Result r) {
        switch (r) {
            case BROKEN -> p.displayClientMessage(Component.translatable("mmmo.desaria.broken", (get(p).arms().broken() - p.serverLevel().getGameTime() + 19) / 20), true);
            case NOT_HATCHED, NO_WEAPON, NO_CHEST, NOT_TOWN, NO_SEAT -> p.displayClientMessage(Component.translatable("mmmo.desaria.arms." + r.name().toLowerCase(java.util.Locale.ROOT)), true);
            default -> { }
        }
    }

    /**
     * 持ち物の印を確かめる(1 秒ごと): 作り直しの前の「デザリアの武器」は消す。宿っている印は、持ち主・世代・型・時刻が合わない物から印だけ外す(装備は残る)。
     */
    public static void checkInventory(ServerPlayer p) {
        Inventory inv = p.getInventory();
        boolean changed = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            ArmsTag tag = s.isEmpty() ? null : s.get(ModDataComponents.DESARIA_ARMS.get());
            if (tag == null) continue;
            if (tag.legacy()) {
                inv.setItem(i, ItemStack.EMPTY);
                changed = true;
            } else if (!seatValid(p, s)) {
                s.remove(ModDataComponents.DESARIA_ARMS.get());
                changed = true;
            }
        }
        if (changed) Progression.applyStats(p, false);
    }

    // ---- 補正(振り分けた点の効きに掛ける)

    /** そのステータスの補正の倍率(顕現している時だけ。補正なしは 1)。 */
    /**
     * 振った点に掛ける倍率。補正(ランク)は消した(2026-11-19)。節目の能力値(依頼者の決定 2026-11-20): 顕現している間 +上げ幅
     * (武器 = 宿っている間、防具 = 宿った胸を着ている間、変身 = 変身の間)。領域は陣の中の味方(Breaks.fieldBoost)。
     */
    public static double rankScale(Player p, Stat stat) {
        DesariaData d = get(p);
        double b = Breaks.boost(d, stat);
        double own = b <= 0 || Form.effective(d.form()) == Form.FIELD || !manifested(p) ? 0 : b;
        return 1 + own + Breaks.fieldBoost(p, stat) + Breaks.simpleBoost(p);   // 単純な権能「投資」(2026-11-23)   // 領域: 陣の中の味方(陣の持ち主の能力値)
    }

    /** 使ったリソース(部品 + ランク + 武器の性能)。 */
    public static int spent(BaselineData d, DesariaData data) {
        int sum = data.power() * DesariaGen.POWER_COST;
        for (String id : data.parts()) {
            PartDef p = part(id);
            if (p != null) sum += p.cost();
        }
        List<Integer> cost = d.desaria().rankCost();
        for (int r : data.ranks().values()) if (r >= 0) sum += cost.get(Math.min(r, cost.size() - 1));
        return sum;
    }

    // ---- 合計(今の定義で引く。keys = 今効いている条件つきの部品)

    public static Active compute(DesariaData data, boolean holding, double powerStep, Set<String> keys) {
        double[] s = new double[DesariaStat.values().length];
        // 領域(本人の物も仲間の物も、同じ印で入る。同じ部品は重ならない)
        for (String k : keys) if (k.startsWith(AURA_KEY)) add(s, part(k.substring(AURA_KEY.length())));
        // 領域型の領域(中に居る間。持ち主の物も仲間の物も)
        Domain.addKeys(s, keys);
        if (!data.hatched() || !holding) return new Active(s);
        for (String id : data.parts()) {
            PartDef p = part(id);
            if (p == null || !p.skill().isEmpty() || PartDef.AURA.equals(p.trigger())) continue;
            if (PartDef.ALWAYS.equals(p.trigger()) || keys.contains(id)) add(s, p);
        }
        // ハイエンド(上級の道)と性能の点は消した(2026-11-19)
        return new Active(s);
    }

    private static void add(double[] s, @Nullable PartDef part) {
        if (part != null) part.stats().forEach((stat, v) -> s[stat.ordinal()] += v);
    }

    /** 決め直す(Progression.applyStats から)。願いをまだ選んでいない時と、進化できる時は、本人へ 1回知らせる。 */
    public static Active refresh(ServerPlayer p) {
        Runtime rt = runtime(p);
        DesariaData data = get(p);
        rt.active = compute(data, manifested(p), Baseline.data().desaria().powerStep(), rt.keys);
        var manifest = p.getAttribute(com.mmmo.core.registry.ModAttributes.DESARIA_MANIFEST);
        int code = manifestCode(p);
        if (manifest != null && manifest.getBaseValue() != code) manifest.setBaseValue(code);
        if (hatchReady(p)) {
            if (!rt.toldHatch) {
                rt.toldHatch = true;
                p.sendSystemMessage(Component.translatable("mmmo.desaria.can_hatch"));
            }
        } else if (data.hatched() && !data.formChosen() && !rt.toldHatch) {
            rt.toldHatch = true;
            p.sendSystemMessage(Component.translatable("mmmo.desaria.can_form"));
        }
        if (!data.hasWish()) {
            // 止めている間は知らせない(2026-12-09。get が空を返すので「願いを選んでいない人」になり、入るたびに「種が目覚めた」が出ていた。頁は無い)
            if (on(p) && !rt.toldWish && Progression.get(p).hasClass()) {
                rt.toldWish = true;
                p.sendSystemMessage(Component.translatable("mmmo.desaria.seed"));
            }
        } else if (canEvolve(p) && rt.toldTier != data.tier()) {
            rt.toldTier = data.tier();
            p.sendSystemMessage(Component.translatable("mmmo.desaria.can_evolve"));
        }
        return rt.active;
    }

    public static Active of(Player p) {
        Runtime rt = RUNTIME.get(p.getUUID());
        return rt == null ? Active.NONE : rt.active;
    }

    // ---- 掛ける所から呼ぶ関数

    public static int cooldown(ServerPlayer p, int base) {
        return (int) Math.round(base * Math.max(MIN_COOLDOWN, 1 - of(p).stat(DesariaStat.COOLDOWN)));
    }

    /** 待ちの短縮(足し算の補正。SkillRunner がほかの短縮と足す。2026-11-25)。 */
    public static double cooldownCut(ServerPlayer p) {
        return of(p).stat(DesariaStat.COOLDOWN);
    }

    public static float ultimateScale(LivingEntity caster) {
        return caster instanceof Player p ? (float) (1 + of(p).stat(DesariaStat.ULTIMATE)) : 1F;
    }

    public static float gaugeScale(Player p) {
        return (float) (1 + of(p).stat(DesariaStat.GAUGE)) * (armsBoon(p) ? ARMS_GAUGE_SCALE : 1F);   // 武具型の宿っている間は 2 倍
    }

    /** 武具型: 武器に宿っている間は、スキル(1〜4)のマナと待ちが半分、必殺のゲージが 2 倍(依頼者の指示 2026-11-23)。 */
    public static final float ARMS_SKILL_SCALE = 0.5F, ARMS_GAUGE_SCALE = 2F;

    public static boolean armsBoon(Player p) {
        return form(p) == Form.ARMS && inhabiting(p);
    }

    /** 鎧装型: 宿った胸を着ている間は、回避とガードのマナ(スタミナ)を使わない(依頼者の指示 2026-11-26「ゼロ」。2026-11-25 の半分を置き換え)。 */
    public static final float ARMOR_DEFENSE_SCALE = 0F;

    public static boolean freeDefense(Player p) {
        return form(p) == Form.ARMOR && seated(p);
    }

    /** ガードの最中のマナの消費に掛ける倍率(回避にも掛かる: 鎧装型の宿った胸を着ている間は ARMOR_DEFENSE_SCALE。性能のガードの軽減の方が小さければそちら)。 */
    public static float guardScale(Player p, boolean guarding) {
        float base = guarding ? (float) Math.max(0, 1 - of(p).stat(DesariaStat.GUARD_COST)) : 1F;
        return freeDefense(p) ? Math.min(base, ARMOR_DEFENSE_SCALE) : base;
    }

    public static double velScale(Player p) {
        return 1 + of(p).stat(DesariaStat.VEL);
    }

    public static double dropScale(Player p) {
        return 1 + of(p).stat(DesariaStat.DROP);
    }

    /** スキルが付ける状態異常の持続。 */
    public static int statusTicks(@Nullable LivingEntity caster, int ticks) {
        return caster instanceof Player p ? (int) Math.round(ticks * (1 + of(p).stat(DesariaStat.STATUS_DURATION))) : ticks;
    }

    /** 瀕死か(受ける傷の軽減が効く体力)。 */
    public static boolean lowHp(BaselineData d, float health, float max) {
        return max > 0 && health <= (float) (max * d.desaria().lowHp());
    }

    /** 万全か(体力が基準表の full_hp 以上)。 */
    public static boolean fullHp(BaselineData d, float health, float max) {
        return max > 0 && health >= (float) (max * d.desaria().fullHp());
    }

    // ---- 願い・名前・孵化・進化

    public static Result chooseWish(ServerPlayer p, String wishId) {
        if (!Progression.get(p).hasClass()) return Result.NO_CLASS;
        DesariaData data = get(p);
        if (data.hasWish()) return Result.HAS_WISH;
        if (Wish.of(wishId) == null || !Wish.of(wishId).choosable() || wish(wishId) == null) return Result.UNKNOWN;
        set(p, data.withWish(wishId));
        p.sendSystemMessage(Component.translatable("mmmo.desaria.wished", Component.translatable(Wish.of(wishId).nameKey())));
        Progression.applyStats(p, false);
        Progression.sync(p);
        return Result.OK;
    }

    public static Result rename(ServerPlayer p, String name) {
        String n = name.strip();
        if (n.isEmpty() || n.length() > Baseline.data().desaria().nameMax() || n.chars().anyMatch(Character::isISOControl)) return Result.BAD_NAME;
        set(p, get(p).withName(n));
        sync(p);
        return Result.OK;
    }

    /** index 番目の閾値(個体差つき。0 = 孵化)。 */
    public static long threshold(BaselineData d, UUID player, int index) {
        long base = Baseline.desariaThreshold(d, index);
        return base <= 0 ? 0 : Math.max(1, Math.round(base * DesariaGen.factor(player, index, d.desaria().jitter())));
    }

    /** 今の形態から次へ要る経験値の合計(願いを選んでからの合計で比べる。経験では進まない形態は 0)。 */
    public static long need(BaselineData d, UUID player, int tier) {
        long sum = 0;
        for (int i = 0; i <= tier; i++) {
            long t = threshold(d, player, i);
            if (t <= 0) return 0;
            sum += t;
        }
        return sum;
    }

    /** 最後の形態の隠し条件を満たしたか("集計:数:数え始めの値")。 */
    public static boolean hiddenMet(DesariaData data, long pendingAdd) {
        String[] f = data.hidden().split(":");
        if (f.length < 3) return false;
        try {
            return data.record(f[0]) + pendingAdd - Long.parseLong(f[2]) >= Long.parseLong(f[1]);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** 次の形態へ進めるか。 */
    /** 確認用のコマンドの間だけ true: 進化・孵化の数の条件を見ない(依頼者の指示 2026-11-16)。 */
    private static boolean forced;

    /** run を「条件を見ない」で動かす(確認用のコマンド)。 */
    public interface Run {
        Result get() throws com.mojang.brigadier.exceptions.CommandSyntaxException;
    }

    public static Result forced(Run run) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        boolean before = forced;
        forced = true;
        try {
            return run.get();
        } finally {
            forced = before;
        }
    }

    public static boolean canEvolve(ServerPlayer p) {
        BaselineData d = Baseline.data();
        DesariaData data = get(p);
        int max = d.desaria().maxTier();
        if (!data.hatched() || data.tier() >= max) return false;
        if (forced) return true;
        if (data.tier() == max - 1) {
            String key = data.hidden().split(":")[0];
            Runtime rt = RUNTIME.get(p.getUUID());
            return hiddenMet(data, rt == null ? 0 : rt.pending.getOrDefault(key, 0L));
        }
        long n = need(d, p.getUUID(), data.tier());
        return n > 0 && data.exp() >= n;
    }

    /** 得た経験値(Progression.addExp から。能力値の付け直しの前に呼ぶ)。種のうちに閾値へ届くと孵化できる(型を選ぶと孵化: hatchReady)。 */
    public static void onExp(ServerPlayer p, long amount) {
        DesariaData data = get(p);
        if (!data.hasWish() || amount <= 0) return;
        set(p, data.withExp(data.exp() + amount));
        checkInventory(p);
    }

    /**
     * 孵化できるか: 願いを選んだ種で、経験値が個体の閾値に届いたか、初めて瀕死になった(集計 low_hp)。
     * 孵化は本人が型を選んだ時(chooseForm)。
     */
    public static boolean hatchReady(ServerPlayer p) {
        DesariaData data = get(p);
        if (!data.hasWish() || data.hatched()) return false;
        if (forced) return true;
        long n = threshold(Baseline.data(), p.getUUID(), 0);
        if (n > 0 && data.exp() >= n) return true;
        Runtime rt = RUNTIME.get(p.getUUID());
        return data.record(LOW_HP_RECORD) > 0 || rt != null && rt.pending.getOrDefault(LOW_HP_RECORD, 0L) > 0;
    }

    /**
     * 型を選ぶ(依頼者の決定 2026-11-13: 孵化の時だけ。後から変えられない)。孵化できる種は、選んだ型で孵化する。
     * 前の版で孵化して型をまだ選んでいない人は、1回だけ選べる。
     */
    public static Result chooseForm(ServerPlayer p, String formId) {
        // 続けて選ぶ物は "<型>:<物>"(召喚 = 種類、領域 = 陣の中身、騎乗 = 騎獣)。上級の道は道の名前だけ(確認用のコマンドと画面の合図から)
        if (!formId.contains(":") && Form.of(formId) == null) return chooseBranch(p, formId);
        String variant = "";
        if (formId.contains(":")) {
            variant = formId.substring(formId.indexOf(':') + 1);
            formId = formId.substring(0, formId.indexOf(':'));
        }
        Form sub = Form.of(formId);
        if (sub != null && !sub.subOptions().isEmpty()) {
            if (variant.isEmpty()) variant = sub.subOptions().get(0);
            if (!sub.subOptions().contains(variant)) return Result.UNKNOWN;
        }
        Form f = Form.of(formId);
        if (f == null) return Result.UNKNOWN;
        if (!f.ready()) return Result.NOT_BUILT;
        DesariaData data = get(p);
        if (!data.hatched()) return hatchReady(p) ? hatch(p, f, variant) : Result.NOT_READY;
        if (data.formChosen()) return Result.HAS_FORM;
        set(p, data.withForm(f.id()).withArms(data.arms().with(data.arms().gen(), data.arms().broken(), false).withVariant(variant)));
        p.sendSystemMessage(Component.translatable("mmmo.desaria.formed", Component.translatable(f.nameKey())));
        if (f == Form.MORPH) toggleOn(p);   // 防具は権能を放った時に宿る(2026-11-25。前はここで胸に宿った)
        Breaks.ensure(p);
        update(p);
        Progression.applyStats(p, false);
        Progression.sync(p);
        return Result.OK;
    }

    /** 孵化する(確認用のコマンドとテスト: 型は武具)。 */
    public static Result hatch(ServerPlayer p) {
        return hatch(p, Form.ARMS);
    }

    /** 上級の道(ハイエンド)を選ぶ(形態 4 から 1 回だけ)。 */
    public static Result chooseBranch(ServerPlayer p, String branch) {
        boolean known = false;
        for (Form any : Form.values()) known |= any.branchOptions().contains(branch);
        if (!known) return Result.UNKNOWN;
        DesariaData data = get(p);
        Form f = form(p);
        if (!data.hatched() || f.branchOptions().isEmpty()) return Result.NOT_READY;
        if (!f.branchOptions().contains(branch)) return Result.UNKNOWN;
        if (data.tier() < UPPER_TIER) return Result.NOT_READY;
        String variant = data.arms().variant();
        if (variant.contains("/")) return Result.HAS_FORM;
        String base = variant.isEmpty() && !f.subOptions().isEmpty() ? f.subOptions().get(0) : variant;
        set(p, data.withArms(data.arms().withVariant(base + "/" + branch)));
        p.sendSystemMessage(Component.translatable("mmmo.desaria.branched", Component.translatable(f.branchKey(branch))));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1F, 1.2F);
        Progression.applyStats(p, false);
        sync(p);
        return Result.OK;
    }

    /** 選んだ上級の道 = ハイエンド(variant の "/" の後ろ。無ければ "")。 */
    public static String branch(DesariaData data) {
        String v = data.arms().variant();
        int i = v.indexOf('/');
        return i < 0 ? "" : v.substring(i + 1);
    }

    /** 孵化の時に選んだ物(variant の "/" の前)。 */
    public static String sub(DesariaData data) {
        String v = data.arms().variant();
        int i = v.indexOf('/');
        return i < 0 ? v : v.substring(0, i);
    }

    /** 上級の道(ハイエンド)のある型で、道をまだ選んでいないか。 */
    public static boolean needsBranch(DesariaData data) {
        return false;   // 上級の道(ハイエンド)は消した(2026-11-19。進化は化ける向きと契約の付け替え)
    }

    /** 孵化する(形態 1)。型はこの時に決まる。 */
    public static Result hatch(ServerPlayer p, Form form) {
        return hatch(p, form, form.subOptions().isEmpty() ? "" : form.subOptions().get(0));
    }

    /** 孵化する(形態 1。variant = 召喚型の種類)。 */
    public static Result hatch(ServerPlayer p, Form form, String variant) {
        flush(p);
        DesariaData data = get(p);
        if (!data.hasWish()) return Result.NOT_READY;
        if (data.hatched()) return Result.HAS_WISH;
        BaselineData d = Baseline.data();
        DesariaGen.Hatch h = DesariaGen.hatch(data, p.getUUID(), d.desaria().budgetAt(1), d.desaria().rankCost(), wishes(), parts());
        String kind = ClassDefs.of(Progression.get(p).classId()).weapon().getPath();
        String hidden = h.hidden().isEmpty() ? "" : h.hidden() + ":0";
        DesariaGen.Candidate c = h.first();
        set(p, data.hatch(h.title(), h.motif(), kind, form.id(), hidden, new DesariaData.Pick(1, data.wish(), c.parts(), c.ranks(), c.power())));
        if (!variant.isEmpty()) set(p, get(p).withArms(get(p).arms().withVariant(variant)));
        learnSkills(p, c.parts());
        DesariaData now = get(p);
        p.sendSystemMessage(Component.translatable("mmmo.desaria.hatched." + form.id(), displayName(now)));
        p.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1.0, p.getZ(), 40, 0.4, 0.6, 0.4, 0.3);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1F, 1F);
        // 変身はすぐ変身。武器と防具は Q で権能を放った時に宿る(2026-11-25)
        if (form == Form.MORPH) toggleOn(p);
        Breaks.ensure(p);
        update(p);
        Progression.applyStats(p, false);
        Progression.sync(p);
        return Result.OK;
    }

    private static void learnSkills(ServerPlayer p, List<String> partIds) {
        if (!ACTIVE_SKILLS) return;
        for (String id : partIds) {
            PartDef part = part(id);
            if (part != null && !part.skill().isEmpty()) Progression.learn(p, part.skill());
        }
    }

    /** 今の進化の候補(進化できなければ空)。 */
    public static List<DesariaGen.Candidate> candidates(ServerPlayer p) {
        flush(p);
        if (!canEvolve(p)) return List.of();
        BaselineData d = Baseline.data();
        DesariaData data = get(p);
        int budget = d.desaria().budgetAt(data.tier() + 1) - d.desaria().budgetAt(data.tier());
        // 親交: 仲の良い NPC が多いほど進化のリソースが増える(依頼者の決定 2026-11-14)
        budget += com.mmmo.npc.Affinity.desariaBonus(p);
        List<DesariaGen.Candidate> list = DesariaGen.candidates(data, p.getUUID(), budget, d.desaria().rankCost(), wishes(), parts());
        // 職の極めの組み替え(形態 2・4・6 になる進化。候補ごとに別の組み替えが 1 つ付く。依頼者の決定 2026-11-16)
        return DesariaGen.withParts(list, com.mmmo.playerclass.Mastery.options(p, data, list.size()));
    }

    public static Result evolve(ServerPlayer p, int index) {
        return evolve(p, index, "");
    }

    /**
     * 進化。trigger = 新しい溜まる条件(空 = そのまま。依頼者の指示 2026-11-24「進化の時に変えられるようにして」)。
     * 同じ型・権能・溜まる条件の組み合わせを他の人が持っていれば、進化しない(TAKEN)。
     */
    public static Result evolve(ServerPlayer p, int index, String trigger) {
        if (!canEvolve(p)) return Result.NOT_READY;
        List<DesariaGen.Candidate> list = candidates(p);
        if (index < 0 || index >= list.size()) return Result.BAD_INDEX;
        DesariaGen.Candidate c = list.get(index);
        DesariaData data = get(p);
        List<String> parts = c.parts();
        boolean newTrigger = !trigger.isEmpty() && !trigger.equals(Breaks.trigger(data));
        if (newTrigger) {
            Breaks.Kind k = Breaks.kind(data);
            if (k == null || !Breaks.TRIGGERS.containsKey(trigger)) return Result.BAD_INDEX;
            if (!BreakBook.get(p.server).free(Breaks.key(Form.effective(data.form()), k, trigger), p.getUUID())) {
                p.sendSystemMessage(Component.translatable("mmmo.desaria.trigger_taken"));
                return Result.TAKEN;
            }
            parts = new ArrayList<>(parts);
            parts.add(Breaks.TRIGGER + trigger);
        }
        int tier = data.tier() + 1;
        String ult = tier == UPPER_TIER ? DesariaGen.ultimateFor(wish(c.wish()), data.kind()) : "";
        DesariaData next = data.evolved(new DesariaData.Pick(tier, c.wish(), List.copyOf(parts), c.ranks(), c.power()), ult);
        // 願いが変わると銘も変わる(モチーフ名は変わらない)
        if (!c.wish().equals(data.wish())) next = next.withTitle(DesariaGen.retitle(p.getUUID(), tier, wish(c.wish()), data.title()));
        // 最後の 1 つ手前で、隠し条件を数え始める
        if (tier == Baseline.data().desaria().maxTier() - 1 && !next.hidden().isEmpty()) {
            String[] f = next.hidden().split(":");
            if (f.length >= 2) next = next.withHidden(f[0] + ":" + f[1] + ":" + next.record(f[0]));
        }
        set(p, next);
        Breaks.ensure(p);   // 契約を付け替えた時は台帳を取り直す。決まり破りがまだ無ければ生む
        learnSkills(p, c.parts());
        p.sendSystemMessage(Component.translatable("mmmo.desaria.evolved", displayName(next), tier));
        if (newTrigger) p.sendSystemMessage(Component.translatable("mmmo.desaria.trigger_changed", Breaks.name(get(p))));
        if (!ult.isEmpty()) p.sendSystemMessage(Component.translatable("mmmo.desaria.ultimate", ultimateName(next)));
        if (tier >= Baseline.data().desaria().maxTier()) p.sendSystemMessage(Component.translatable("mmmo.desaria.final.learned", FinalSkill.name(next)));
        update(p);
        Progression.applyStats(p, false);
        Progression.sync(p);
        return Result.OK;
    }

    /** 画面とキーからの合図。 */
    public static void act(ServerPlayer p, int kind, int index, String text) {
        // 止めている間は合図を受けない。獣の攻撃だけは受ける(変身はゲームチェンジャーのスキルにした: 2026-12-08)
        if (!on(p) && kind != DesariaActionPayload.MORPH_ATTACK) return;
        switch (kind) {
            case DesariaActionPayload.WISH -> {
                if (index >= 0 && index < Wish.values().length) chooseWish(p, Wish.values()[index].id());
            }
            case DesariaActionPayload.NAME -> rename(p, text);
            case DesariaActionPayload.EVOLVE -> {
                // index = 候補の番号 + TRIGGER_STEP × (溜まる条件の番号 + 1)。0 = そのまま
                List<String> order = new ArrayList<>(Breaks.TRIGGERS.keySet());
                int t = index / DesariaActionPayload.TRIGGER_STEP - 1;
                evolve(p, index % DesariaActionPayload.TRIGGER_STEP, t >= 0 && t < order.size() ? order.get(t) : "");
            }
            case DesariaActionPayload.FORM -> {
                // index = 型の番号 + 16 × (続けて選ぶ物の番号 + 1)、上級の道は BRANCH_BASE + 道の番号
                if (index >= DesariaActionPayload.BRANCH_BASE) {
                    List<String> opts = form(p).branchOptions();
                    int b = index - DesariaActionPayload.BRANCH_BASE;
                    if (b < opts.size()) chooseBranch(p, opts.get(b));
                } else {
                    int f = index % 16, k = index / 16 - 1;
                    if (f >= 0 && f < Form.values().length) {
                        Form form = Form.values()[f];
                        String id = form.id();
                        if (k >= 0 && k < form.subOptions().size()) id += ":" + form.subOptions().get(k);
                        chooseForm(p, id);
                    }
                }
            }
            case DesariaActionPayload.MORPH_ATTACK -> com.mmmo.desaria.morph.Morphs.attack(p);
            case DesariaActionPayload.ARMS -> onKey(p, index);
            case DesariaActionPayload.SEAT -> { }   // 町で胸へ移すのは無し(2026-11-25。防具は権能を放った時に今の胸へ宿る)
            default -> { }
        }
        sync(p);
    }

    public static void sync(ServerPlayer p) {
        if (p.connection == null) return;
        BaselineData d = Baseline.data();
        DesariaData data = get(p);
        Active base = compute(data, true, d.desaria().powerStep(), Set.of());
        List<DesariaPayload.Effect> effects = new ArrayList<>();
        for (DesariaStat s : DesariaStat.values()) if (base.stat(s) != 0) effects.add(new DesariaPayload.Effect(s.getSerializedName(), (float) base.stat(s)));
        List<Integer> ranks = new ArrayList<>();
        for (Stat s : Stat.values()) ranks.add(data.rank(s.id()));
        List<DesariaPayload.Candidate> cands = new ArrayList<>();
        for (DesariaGen.Candidate c : candidates(p)) {
            List<Integer> up = new ArrayList<>();
            for (Stat s : Stat.values()) up.add(c.ranks().getOrDefault(s.id(), -1));
            cands.add(new DesariaPayload.Candidate(c.wish(), c.focus(), c.parts(), up, c.power(), c.cost()));
        }
        long now = p.serverLevel().getGameTime();
        boolean last = data.tier() == d.desaria().maxTier() - 1;
        long need = data.hatched() ? (last ? 0 : need(d, p.getUUID(), data.tier())) : threshold(d, p.getUUID(), 0);
        PacketDistributor.sendToPlayer(p, new DesariaPayload(Progression.get(p).hasClass(), data.name(), data.wish(), data.tier(), data.title(), data.motif(),
                data.kind(), data.form(), data.arms().variant(), needsBranch(data), hatchReady(p), manifested(p), data.exp(), need, canEvolve(p), (int) Math.max(0, data.arms().broken() - now), ranks, data.power(), spent(d, data),
                d.desaria().budgetAt(data.tier()), List.copyOf(data.parts()), actives(data.parts()), data.tier() >= UPPER_TIER ? data.ultimate() : "", effects, cands));
    }

    // ---- 行動の集計ときっかけ

    /** 集計を足す(メモリに貯める)。 */
    public static void record(ServerPlayer p, String key, long n) {
        if (n > 0) runtime(p).pending.merge(key, n, Long::sum);
    }

    /** 貯めた集計を保存する。 */
    public static void flush(ServerPlayer p) {
        Runtime rt = RUNTIME.get(p.getUUID());
        if (rt == null || rt.pending.isEmpty()) return;
        set(p, get(p).withRecords(rt.pending));
        rt.pending.clear();
    }

    /** きっかけ(PartDef.ON_*)が起きた。得た部品のうち、そのきっかけの物がしばらく効く。 */
    public static void trigger(ServerPlayer p, String trigger) {
        DesariaData data = get(p);
        if (!data.hatched()) return;
        long now = p.serverLevel().getGameTime();
        boolean any = false;
        for (String id : data.parts()) {
            PartDef part = part(id);
            if (part == null || !part.trigger().equals(trigger) || !part.timed()) continue;
            runtime(p).until.put(id, now + part.duration());
            any = true;
        }
        if (any) update(p);
    }

    public static void onSkill(ServerPlayer p, boolean ultimate) {
        record(p, ultimate ? "ultimate" : "skill", 1);
        com.mmmo.passive.Passives.onSkill(p);
        trigger(p, ultimate ? PartDef.ON_ULTIMATE : PartDef.ON_SKILL);
        if (!ultimate) Breaks.charge(p, "skill");
        if (!ultimate) FormPassives.onSkill(p);
        com.mmmo.world.ruins.BoonEffects.onSkill(p);   // 遺跡の技の加護
    }

    public static void onParry(ServerPlayer p, int count) {
        record(p, "parry", count);
        com.mmmo.passive.Passives.onParry(p, count);
        com.mmmo.playerclass.ClassTraits.onGuard(p, true);   // 騎士: パリィの後の攻撃
        com.mmmo.world.ruins.BoonEffects.onGuard(p);
        trigger(p, PartDef.ON_PARRY);
        Breaks.charge(p, "parry");
    }

    public static void onDodge(ServerPlayer p) {
        com.mmmo.passive.Passives.onDodge(p);
        com.mmmo.world.ruins.BoonEffects.onDodge(p);
        record(p, "dodge", 1);
        trigger(p, PartDef.ON_DODGE);
        Breaks.charge(p, "dodge");
        BreakWishes.onDodge(p);
    }

    public static void onKill(ServerPlayer p) {
        record(p, "kill", 1);
        if (lowHp(Baseline.data(), p.getHealth(), p.getMaxHealth())) record(p, "kill_low", 1);
        trigger(p, PartDef.ON_KILL);
        Breaks.charge(p, "kill");
    }

    /** 今効いている物を見直す(10 tick ごと・きっかけの時)。変わっていたら能力値を付け直す。 */
    public static void update(ServerPlayer p) {
        Runtime rt = runtime(p);
        DesariaData data = get(p);
        BaselineData d = Baseline.data();
        long now = p.serverLevel().getGameTime();
        boolean holding = manifested(p);
        for (String id : data.parts()) {
            PartDef part = part(id);
            if (part == null || !holding) continue;
            switch (part.trigger()) {
                case PartDef.LOW_HP -> state(rt, id, lowHp(d, p.getHealth(), p.getMaxHealth()));
                case PartDef.FULL_HP -> state(rt, id, fullHp(d, p.getHealth(), p.getMaxHealth()));
                case PartDef.AURA -> {
                    for (ServerPlayer m : Parties.sharing(p)) {
                        if (m.distanceToSqr(p) <= part.radius() * part.radius()) runtime(m).until.put(AURA_KEY + id, now + AURA_TICKS);
                    }
                }
                default -> { }
            }
        }
        rt.until.values().removeIf(t -> t <= now);
        Set<String> keys = Set.copyOf(rt.until.keySet());
        boolean switched = rt.holding != holding;
        rt.holding = holding;
        if (!keys.equals(rt.keys) || switched) {
            rt.keys = keys;
            Progression.applyStats(p, false);
        }
    }

    private static void state(Runtime rt, String key, boolean on) {
        if (on) rt.until.put(key, Long.MAX_VALUE);
        else rt.until.remove(key);
    }

    /** 条件つきの印を until まで効かせる(領域型の領域から。次の update で能力値に入る)。 */
    public static void mark(ServerPlayer p, String key, long until) {
        runtime(p).until.merge(key, until, Math::max);
    }

    /** 今その条件つきの部品が効いているか(テスト用)。 */
    public static boolean activeNow(Player p, String part) {
        Runtime rt = RUNTIME.get(p.getUUID());
        return rt != null && (rt.keys.contains(part) || rt.keys.contains(AURA_KEY + part));
    }

    /** キャラの枠を替えた時(playerclass/Characters): 保存しない状態を消して、その枠の記録を出す。 */
    public static void load(ServerPlayer p, DesariaData data) {
        Breaks.reset(p);
        Domain.reset(p);
        FinalSkill.reset(p);
        RUNTIME.remove(p.getUUID());
        p.setData(ModAttachments.DESARIA, data);   // 止めている間もキャラの記録は入れ替える
        checkInventory(p);   // 前のキャラのデザリアが宿っていた印を外す
    }

    /** 記録と保存しない状態を消す(確認用のコマンドとテスト)。 */
    public static void reset(ServerPlayer p) {
        Breaks.reset(p);
        Domain.reset(p);
        FinalSkill.reset(p);
        RUNTIME.remove(p.getUUID());
        set(p, DesariaData.NEW);
        checkInventory(p);   // 宿っていた印を外す
        Progression.applyStats(p, false);
        Progression.sync(p);
    }

    // ---- イベント

    /** 与える傷(状態異常の敵)と受ける傷(瀕死の軽減)。 */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || event.getNewDamage() <= 0F) return;
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && victim != attacker) {
            double k = of(attacker).stat(DesariaStat.STATUS_DAMAGE);
            if (k > 0 && afflicted(victim)) com.mmmo.combat.DamageSum.out(victim, event.getSource(), k);   // 足し算(2026-11-25)
        }
        if (victim instanceof ServerPlayer hurt) {
            double cut = of(hurt).stat(DesariaStat.LOW_HP_REDUCTION);
            if (cut > 0 && lowHp(Baseline.data(), hurt.getHealth(), hurt.getMaxHealth())) com.mmmo.combat.DamageSum.cut(hurt, event.getSource(), cut);
        }
    }

    /** 本作の状態異常が付いているか。 */
    public static boolean afflicted(LivingEntity e) {
        for (var inst : e.getActiveEffects()) if (inst.getEffect().value() instanceof StatusEffect) return true;
        return false;
    }

    /** 集計(当てた・受けた)と、受けた時のきっかけ。種のうちに初めて瀕死になると孵化できる(型を選ぶと孵化)。 */
    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0F) return;
        LivingEntity victim = event.getEntity();
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && victim != attacker && !(victim instanceof Player)) {
            ResourceLocation item = BuiltInRegistries.ITEM.getKey(attacker.getMainHandItem().getItem());
            if (Mmmo.MOD_ID.equals(item.getNamespace())) record(attacker, "hit." + item.getPath(), 1);
        }
        if (victim instanceof ServerPlayer hurt && event.getSource().getEntity() != hurt) {
            record(hurt, "hurt", 1);
            trigger(hurt, PartDef.ON_HURT);
            DesariaData data = get(hurt);
            if (data.hasWish() && !data.hatched() && hurt.isAlive() && lowHp(Baseline.data(), hurt.getHealth(), hurt.getMaxHealth()) && !hatchReady(hurt)) {
                record(hurt, LOW_HP_RECORD, 1);
                flush(hurt);
                Progression.applyStats(hurt, false);
                sync(hurt);
            }
        }
    }

    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        double k = of(p).stat(DesariaStat.HEAL);
        if (k != 0) com.mmmo.combat.DamageSum.heal(p, k);   // 足し算(2026-11-25)
    }

    /** 持ち主が倒れると武器が壊れ、時間で再生する。 */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.isCanceled()) return;
        DesariaData data = get(p);
        if (!data.hatched()) return;
        long until = p.serverLevel().getGameTime() + 20L * Baseline.data().desaria().regenSeconds();
        // 武器は世代を進めて抜ける。防具は宿ったまま(壊れている間は働かない)
        int gen = data.arms().gen();
        set(p, data.withArms(data.arms().with(Form.effective(data.form()) == Form.ARMS ? gen + 1 : gen, until, false)));
        checkInventory(p);
        Domain.clear(p);
        com.mmmo.desaria.morph.Morphs.clear(p);
        p.sendSystemMessage(Component.translatable("mmmo.desaria.broke", Baseline.data().desaria().regenSeconds()));
    }

    /** 捨てた物からは印が外れる(デザリアは持ち主へ戻る。装備は落ちる)。作り直しの前の「デザリアの武器」は消える。 */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof ItemEntity item) || !isArms(item.getItem())) return;
        if (item.getItem().get(ModDataComponents.DESARIA_ARMS.get()).legacy()) {
            event.setCanceled(true);
            return;
        }
        ItemStack s = item.getItem().copy();
        s.remove(ModDataComponents.DESARIA_ARMS.get());
        item.setItem(s);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (p.tickCount % UPDATE_INTERVAL == 0) update(p);
        if (p.tickCount % FLUSH_INTERVAL == 0) flush(p);
        if (p.tickCount % ARMS_CHECK_INTERVAL == 0) {
            checkInventory(p);
            DesariaData data = get(p);
            if (data.arms().broken() > 0 && data.arms().broken() <= p.serverLevel().getGameTime()) {
                set(p, data.withArms(data.arms().with(data.arms().gen(), 0L, false)));
                p.sendSystemMessage(Component.translatable("mmmo.desaria.regenerated"));
                sync(p);
            }
            if (canEvolve(p) && runtime(p).toldTier != data.tier()) {
                runtime(p).toldTier = data.tier();
                p.sendSystemMessage(Component.translatable("mmmo.desaria.can_evolve"));
                sync(p);
            }
        }
        if (p.tickCount % AURA_PARTICLE_INTERVAL == 0) {
            // 見た目: 顕現している間、願いの色の粒(形態が上がるほど多い)
            DesariaData data = get(p);
            Wish w = Wish.of(data.wish());
            if (w != null && manifested(p) && !p.isSpectator()) {
                p.serverLevel().sendParticles(new DustParticleOptions(Vec3.fromRGB24(w.color()).toVector3f(), 0.8F), p.getX(), p.getY() + 1.0, p.getZ(), data.tier() * 2, 0.35, 0.5, 0.35, 0);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) flush(p);
        RUNTIME.remove(event.getEntity().getUUID());
        SUMMONING.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        RUNTIME.clear();
        SUMMONING.clear();
    }

    /** ランクの表示(G〜S。-1 = "-")。 */
    public static String rankLetter(int rank) {
        return rank < 0 || rank >= RANK_LETTERS.length() ? "-" : String.valueOf(RANK_LETTERS.charAt(rank));
    }
}
