package com.mmmo.mount;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.world.ModDimensions;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 自分の馬(依頼者の決定 2026-11-15)。笛 1 本 = 馬 1 頭(記録は笛のデータ mmmo:mount。MountRecord)。リーフェの貸し馬屋(トビン)で笛を買い、吹くとその馬が来て、もう一度吹くと帰る。
 * 乗った距離・毛並みの世話(ブラシ。1 日 1 回)・餌(馬の画面の餌の枠。現実の時間で食べる)で育ち、レベルで速度・加速・ジャンプ力・スタミナが上がる。
 * ★(1〜3)で最大レベルが決まり、トビンで笛 2 本を合成すると★が上がる(MountRules)。移動専用: 乗っている間は攻撃もスキルもできず(攻撃ボタンはダッシュ)、叩かれたら落ちる。
 * 馬は保存しない(持ち主が抜ける・離れる・世界を移る・笛を手放すと帰る)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Mounts {

    /** 持ち主から離れすぎたら帰る距離(ブロック)。呼んだ時に置く、持ち主からの距離。画面を開ける距離。 */
    public static final double LEAVE_RANGE = 96, CALL_GAP = 2, MENU_RANGE = 8;

    /** 今居る馬(持ち主 → 馬)。保存しない。 */
    private static final Map<UUID, MountEntity> ACTIVE = new HashMap<>();
    /** テスト用: プレイヤーの一覧に居ない偽のプレイヤーを持ち主として扱う。テスト用の現実の時刻(0 なら本物)。 */
    public static final Map<UUID, ServerPlayer> TEST_OWNERS = new HashMap<>();
    public static long testNow;

    private Mounts() {}

    public static long now() {
        return testNow > 0 ? testNow : System.currentTimeMillis();
    }

    @Nullable
    public static MountRecord record(ItemStack s) {
        return s.is(ModItems.MOUNT_WHISTLE.get()) ? s.get(ModDataComponents.MOUNT.get()) : null;
    }

    /** 持ち物(手・利き手でない手を含む)から、その馬の笛を探す。無ければ空。 */
    public static ItemStack findWhistle(Player p, UUID id) {
        for (ItemStack s : p.getInventory().items) if (matches(s, id)) return s;
        for (ItemStack s : p.getInventory().offhand) if (matches(s, id)) return s;
        return ItemStack.EMPTY;
    }

    private static boolean matches(ItemStack s, UUID id) {
        MountRecord r = record(s);
        return r != null && r.id().equals(id);
    }

    @Nullable
    public static MountEntity active(Player p) {
        MountEntity m = ACTIVE.get(p.getUUID());
        return m != null && m.isAlive() ? m : null;
    }

    /** 自分の馬か騎乗用のワイバーン(WyvernEntity)に乗っているか。 */
    public static boolean riding(Player p) {
        return p.getVehicle() instanceof MountEntity || p.getVehicle() instanceof WyvernEntity;
    }

    /** 生産素材のレベル(素材でなければ -1)。 */
    public static int materialLevel(ItemStack s) {
        if (s.isEmpty()) return -1;
        for (com.mmmo.craft.MaterialDef m : com.mmmo.craft.Crafting.MATERIALS.all().values()) if (m.matches(s)) return m.levelMin();
        return -1;
    }

    // ---- 記録

    /**
     * 笛の記録を確かめる: 無ければ馬を作る(前の版の記録 mmmo:mount の馬が居ればそれを移す。無ければ毛色を選んで新しい馬)。餌も食べ進める。
     */
    public static MountRecord ensure(ServerPlayer p, ItemStack whistle) {
        MountRecord r = record(whistle);
        if (r == null) {
            MountData old = p.getData(ModAttachments.MOUNT);
            if (old.owned()) {
                r = MountRecord.fresh(MountRules.COATS.contains(old.coat()) ? old.coat() : MountRules.COATS.get(0)).withPoints(old.points(), old.distance());
                p.setData(ModAttachments.MOUNT, MountData.NEW);
            } else {
                r = MountRecord.fresh(MountRules.COATS.get(p.getRandom().nextInt(MountRules.COATS.size())));
            }
            whistle.set(ModDataComponents.MOUNT.get(), r);
            p.sendSystemMessage(Component.translatable("mmmo.mount.got", Component.translatable("mmmo.mount.coat." + r.coat())));
        }
        return settle(p, whistle, r, r.fedUntil(now(), Mounts::materialLevel));
    }

    /** 記録を書き換える(笛を探して)。笛が無ければ null。 */
    @Nullable
    public static MountRecord edit(ServerPlayer p, UUID id, UnaryOperator<MountRecord> fn) {
        ItemStack s = findWhistle(p, id);
        MountRecord r = record(s);
        return r == null ? null : settle(p, s, r, fn.apply(r));
    }

    /** 新しい記録を笛へ書き、レベルが上がったら知らせ、居る馬と開いている画面へ写す。 */
    private static MountRecord settle(ServerPlayer p, ItemStack s, MountRecord before, MountRecord after) {
        if (after.equals(before)) return before;
        s.set(ModDataComponents.MOUNT.get(), after);
        int lb = before.level(), la = after.level();
        if (la > lb) {
            p.sendSystemMessage(Component.translatable("mmmo.mount.level_up", name(after), la));
            com.mmmo.quest.Secrets.onMountLevel(p, la);   // 隠し依頼(馬の育ち)
            com.mmmo.trophy.Trophies.onMountLevel(p, la);   // 記念品(最大のレベル)
        }
        MountEntity m = active(p);
        if (m != null && m.mountId().equals(after.id())) m.setup(p, after);
        if (p.containerMenu instanceof MountMenu menu && menu.mountId().equals(after.id())) menu.reload(after);
        return after;
    }

    /** 表示する名前(名前が無ければ毛色)。 */
    public static Component name(MountRecord r) {
        return r.name().isEmpty() ? Component.translatable("mmmo.mount.coat." + r.coat()) : Component.literal(r.name());
    }

    // ---- 笛

    /** 笛を吹く: その馬が居れば帰し、居なければ呼ぶ(別の馬が居たら入れ替える)。本作の世界でだけ呼べる。 */
    public static void whistle(ServerPlayer p, ItemStack stack) {
        MountRecord r = ensure(p, stack);
        MountEntity m = active(p);
        if (m != null && m.mountId().equals(r.id())) {
            recall(p);
            p.displayClientMessage(Component.translatable("mmmo.mount.away"), true);
            return;
        }
        if (!ModDimensions.isWorld(p.level())) {
            p.displayClientMessage(Component.translatable("mmmo.mount.not_here"), true);
            return;
        }
        if (summon(p, r, callSpot(p)) != null)
            p.displayClientMessage(Component.translatable("mmmo.mount.come", name(r)), true);
    }

    /** 呼ぶ所: 見ている方の CALL_GAP 先(依頼者の指示 2026-11-23。前は後ろ)。体が埋まる時は後ろ、それも埋まる時は足元。 */
    public static BlockPos callSpot(ServerPlayer p) {
        Vec3 fwd = p.getLookAngle().multiply(1, 0, 1);
        fwd = fwd.lengthSqr() < 1.0E-6 ? Vec3.directionFromRotation(0, p.getYRot()) : fwd.normalize();
        EntityType<?> t = ModEntityTypes.MOUNT_HORSE.get();
        for (double s : new double[] {CALL_GAP, -CALL_GAP}) {
            BlockPos pos = BlockPos.containing(p.position().add(fwd.scale(s)));
            if (p.level().noCollision(t.getDimensions().makeBoundingBox(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5))) return pos;
        }
        return p.blockPosition();
    }

    /** 馬を pos に呼ぶ(前の馬は帰す)。 */
    @Nullable
    public static MountEntity summon(ServerPlayer p, MountRecord r, BlockPos pos) {
        recall(p);
        MountEntity m = ModEntityTypes.MOUNT_HORSE.get().create(p.serverLevel());
        if (m == null) return null;
        m.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot(), 0F);
        m.setup(p, r);
        p.serverLevel().addFreshEntity(m);
        ACTIVE.put(p.getUUID(), m);
        p.serverLevel().playSound(null, m.blockPosition(), SoundEvents.HORSE_AMBIENT, SoundSource.NEUTRAL, 1F, 1F);
        return m;
    }

    /** 馬を帰す。 */
    public static void recall(Player p) {
        MountEntity m = ACTIVE.remove(p.getUUID());
        if (m != null && m.isAlive()) {
            m.ejectPassengers();
            m.discard();
        }
    }

    /** 笛を持ち物に持っている間(MountWhistleItem): 餌を食べ進める。 */
    public static void tickWhistle(ServerPlayer p, ItemStack stack) {
        MountRecord r = record(stack);
        if (r != null) settle(p, stack, r, r.fedUntil(now(), Mounts::materialLevel));
    }

    // ---- 乗る・世話・画面

    /** 馬を右クリックした(サーバー)。何かしたら true。 */
    public static boolean interact(ServerPlayer p, MountEntity m, ItemStack held) {
        if (!m.ownedBy(p)) {
            p.displayClientMessage(Component.translatable(m.leader() != null ? "mmmo.mount.runaway.touch" : "mmmo.mount.not_yours"), true);
            return true;
        }
        if (held.is(Items.BRUSH)) return brush(p, m);
        if (p.isSecondaryUseActive()) return MountMenu.open(p, m);
        m.ride(p);
        return true;
    }

    /** 毛並みを整える。1 日 1 回育つ。 */
    public static boolean brush(ServerPlayer p, MountEntity m) {
        long day = com.mmmo.npc.Affinity.today(p);
        MountRecord r = edit(p, m.mountId(), x -> x);
        if (r == null) return false;
        if (r.brushedDay() == day) {
            p.displayClientMessage(Component.translatable("mmmo.mount.cared_today"), true);
            return true;
        }
        edit(p, m.mountId(), x -> x.withBrushed(day).withPoints(x.points() + MountRules.BRUSH_POINTS, x.distance()));
        p.displayClientMessage(Component.translatable("mmmo.mount.brushed"), true);
        p.serverLevel().playSound(null, m.blockPosition(), SoundEvents.BRUSH_GENERIC, SoundSource.NEUTRAL, 1F, 1F);
        return true;
    }

    /** 乗って進んだ距離(MountEntity が少しずつまとめて送る)。距離を点に換える。 */
    public static void ridden(ServerPlayer p, UUID id, double meters) {
        if (meters <= 0) return;
        edit(p, id, r -> {
            double dist = r.distance() + meters;
            int gain = (int) Math.floor(dist / MountRules.METERS_PER_POINT);
            return r.withPoints(r.points() + gain, dist - gain * MountRules.METERS_PER_POINT);
        });
    }

    /** 名前を付ける(馬の画面から)。 */
    public static void rename(ServerPlayer p, String name) {
        if (!(p.containerMenu instanceof MountMenu menu)) return;
        String n = name.strip();
        if (n.length() > MountRules.NAME_MAX) n = n.substring(0, MountRules.NAME_MAX);
        String fin = n;
        edit(p, menu.mountId(), r -> r.withName(fin));
    }

    // ---- 合成(トビンの会話の行い mount_fuse)

    public enum FuseResult { OK, NEED_TWO, LOW_LEVEL, MAX_STAR, NOT_EMPTY, FAILED }

    /** 合成が失敗する割合。失敗すると 2 頭とも残り、どちらもレベルが 1 下がる(Lv1 より下がらない。依頼者の決定 2026-11-15)。 */
    public static final double FUSE_FAIL = 0.5;

    /** 利き手と利き手でない手の笛を合わせて、★が 1 つ上の馬の笛にする(親 2 頭は消える。子は低い方の親のレベル、毛色は珍しい毛色か親のどちらか、名前は利き手の馬)。 */
    public static FuseResult fuse(ServerPlayer p) {
        return fuse(p, p.getRandom().nextDouble());
    }

    /** roll(0 以上 1 未満)が FUSE_FAIL より小さければ失敗。 */
    public static FuseResult fuse(ServerPlayer p, double roll) {
        ItemStack a = p.getMainHandItem(), b = p.getOffhandItem();
        // まだ吹いていない笛(馬の記録が無い)も 1 頭として数える: 吹いた時と同じく馬を作ってから合わせる(依頼者の指摘 2026-11-17「できない」)
        if (a.is(ModItems.MOUNT_WHISTLE.get()) && b.is(ModItems.MOUNT_WHISTLE.get())) {
            if (record(a) == null) ensure(p, a);
            if (record(b) == null) ensure(p, b);
        }
        MountRecord ra = record(a), rb = record(b);
        FuseResult res = ra == null || rb == null ? FuseResult.NEED_TWO
                : !MountRules.canFuse(ra.level(), rb.level()) ? FuseResult.LOW_LEVEL
                : Math.max(ra.star(), rb.star()) >= MountRules.MAX_STAR ? FuseResult.MAX_STAR
                : !ra.bagEmpty() || !rb.bagEmpty() || ra.feedStart() > 0 || rb.feedStart() > 0 ? FuseResult.NOT_EMPTY : FuseResult.OK;
        if (res != FuseResult.OK) {
            p.displayClientMessage(Component.translatable("mmmo.mount.fuse." + res.name().toLowerCase(java.util.Locale.ROOT)), false);
            return res;
        }
        recall(p);
        if (roll < FUSE_FAIL) {
            a.set(ModDataComponents.MOUNT.get(), ra.withPoints(MountRules.need(Math.max(1, ra.level() - 1)), ra.distance()));
            b.set(ModDataComponents.MOUNT.get(), rb.withPoints(MountRules.need(Math.max(1, rb.level() - 1)), rb.distance()));
            p.sendSystemMessage(Component.translatable("mmmo.mount.fuse.failed", name(ra), name(rb)));
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1F, 0.8F);
            return FuseResult.FAILED;
        }
        int star = MountRules.fusedStar(ra.star(), rb.star());
        int level = Math.min(Math.min(ra.level(), rb.level()), MountRules.maxLevel(star));
        // 子の毛色は親のどちらか(珍しい毛色は合成では出ない。カジノの景品だけ: 依頼者の決定 2026-11-21)
        String coat = p.getRandom().nextBoolean() ? ra.coat() : rb.coat();
        MountRecord child = ra.fused(coat, star, MountRules.need(level));
        a.set(ModDataComponents.MOUNT.get(), child);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        p.sendSystemMessage(Component.translatable("mmmo.mount.fused", name(child), star, level));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1F, 1.2F);
        return res;
    }

    // ---- 移動専用

    /** 乗り手が叩かれたら落ちる(落ちた・溺れた等の、相手の居ない傷では落ちない)。 */
    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && riding(p) && shouldThrow(p, event.getSource().getEntity(), event.getNewDamage())) throwOff(p);
    }

    /** 落ちる傷か: 相手(自分以外)から受けた傷。 */
    public static boolean shouldThrow(Player victim, @Nullable Entity by, float damage) {
        return by != null && by != victim && damage > 0;
    }

    public static void throwOff(ServerPlayer p) {
        boolean wyvern = p.getVehicle() instanceof WyvernEntity;
        if (wyvern) Wyverns.throwOff(p);
        else p.stopRiding();
        p.displayClientMessage(Component.translatable(wyvern ? "mmmo.wyvern.thrown" : "mmmo.mount.thrown"), true);
    }

    /** 乗っている間は攻撃できない(攻撃ボタンはダッシュ。client/mount/MountInput。スキルは SkillRunner が止める)。 */
    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (riding(event.getEntity())) event.setCanceled(true);
    }

    // ---- 帰す

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        Iterator<Map.Entry<UUID, MountEntity>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, MountEntity> e = it.next();
            MountEntity m = e.getValue();
            if (!m.isAlive()) {
                it.remove();
                continue;
            }
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(e.getKey());
            if (p == null) p = TEST_OWNERS.get(e.getKey());
            boolean gone = p == null || p.isRemoved() || p.level() != m.level() || (!m.hasPassenger(p) && p.distanceToSqr(m) > LEAVE_RANGE * LEAVE_RANGE)
                    || (m.tickCount % 20 == 0 && findWhistle(p, m.mountId()).isEmpty());
            if (gone) {
                m.ejectPassengers();
                m.discard();
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        recall(event.getEntity());
    }

    @SubscribeEvent
    public static void onChangeWorld(PlayerEvent.PlayerChangedDimensionEvent event) {
        recall(event.getEntity());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
        TEST_OWNERS.clear();
        testNow = 0;
    }
}
