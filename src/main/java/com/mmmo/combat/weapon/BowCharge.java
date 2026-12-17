package com.mmmo.combat.weapon;

import com.mmmo.Mmmo;
import com.mmmo.combat.motion.MotionTiming;
import com.mmmo.combat.motion.Motions;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEffects;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import yesman.epicfight.api.animation.AnimationPlayer;
import yesman.epicfight.api.animation.Animator;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/**
 * 弓の通常攻撃 = 溜め射ち(依頼者の指示 2026-11-17)。左クリックを押している間は引き絞り(bow_draw)、引き切ったら引いたまま保つ(bow_draw_hold を繰り返す)。
 * 最大まで溜めても勝手に放たない。離すと放ち(bow_loose)、溜めた割合で威力(WeaponDef の倍率。rpg/weapons/bow.json)と矢の速さ(= 飛ぶ距離)が伸びる。引き切って放った矢は貫く。
 * 判定は全部サーバー。クライアントは「押した」「離した」の合図だけ送る(BowDrawPayload。client/input/CombatInput)。弓を持っている間は Epic Fight の通常攻撃の連撃を止める。
 * 入る経路(begin)と解く経路(release・持ち替え・怯みで引きの動きが途切れた・ログアウト)は対。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class BowCharge {

    public static final String DRAW = "biped/combat/bow_draw";
    public static final String HOLD = "biped/combat/bow_draw_hold";
    public static final String LOOSE = "biped/combat/bow_loose";
    /** 矢の速さの倍率(溜めなし 〜 引き切り)。届く距離はおよそ速さに比例する。私の判断の初期値。 */
    public static final float SPEED_MIN = 0.6F, SPEED_MAX = 1.45F;
    /** 始めてから、引きの動きが途切れたかを見始めるまでの tick(繋ぎの途中)。 */
    private static final int INTERRUPT_GRACE = 3;

    private record Drawing(long startTick, boolean holding) {}

    private static final Map<ServerPlayer, Drawing> DRAWING = new WeakHashMap<>();
    /** 押しているが、まだ引き始められない人(攻撃の動きの途中など)。引けるようになったら始める。 */
    /** 引き絞りの音を鳴らした段(0 = 引き始め、1 = 半分、2 = 引き切り)。 */
    private static final Map<ServerPlayer, Integer> STAGE = new WeakHashMap<>();
    /** 引き絞りの音(依頼者の決定 2026-11-26: マイクラのクロスボウの装填の音を段に合わせて)。段の境の溜めの割合と、音量・高さ。 */
    public static final float DRAW_MID = 0.5F, DRAW_VOLUME = 0.8F, DRAW_PITCH = 1.1F;

    /** 溜めの割合から引き絞りの段。 */
    public static int drawStage(float ratio) {
        return ratio >= 1F ? 2 : ratio >= DRAW_MID ? 1 : 0;
    }

    private static void drawSound(ServerPlayer player, int stage) {
        net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> s = switch (stage) {
            case 0 -> net.minecraft.sounds.SoundEvents.CROSSBOW_LOADING_START;
            case 1 -> net.minecraft.sounds.SoundEvents.CROSSBOW_LOADING_MIDDLE;
            default -> net.minecraft.sounds.SoundEvents.CROSSBOW_LOADING_END;
        };
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), s, net.minecraft.sounds.SoundSource.PLAYERS, DRAW_VOLUME, DRAW_PITCH);
    }

    private static final java.util.Set<ServerPlayer> WANT = java.util.Collections.newSetFromMap(new WeakHashMap<>());

    private BowCharge() {}

    public static boolean holdsBow(net.minecraft.world.entity.LivingEntity e) {
        return WeaponItem.is(e.getMainHandItem(), WeaponItem.Kind.BOW);
    }

    /** 引き切るまでの tick(引き絞りの動きの長さ)。 */
    public static int fullTicks() {
        MotionTiming m = MotionTiming.get(DRAW);
        return m != null ? Math.max(1, m.totalTicks()) : 16;
    }

    /** 引いた tick から溜めの割合(0〜1)。 */
    public static float ratio(long heldTicks) {
        return Math.max(0F, Math.min(1F, heldTicks / (float) fullTicks()));
    }

    /** 速射(パッシブ): 溜めが満ちるまでの時間を縮める(引いた tick を多く数える)。早撃ち(狙撃手のスキル)の間は溜めの時間が無い(2026-11-28)。 */
    public static long heldFor(ServerPlayer player, long held) {
        if (com.mmmo.skill.JobSkills.quickDraw(player)) return Math.max(held, fullTicks());
        double quick = Math.min(0.8, com.mmmo.passive.Passives.special(player, "quick_draw"));
        return quick <= 0 ? held : (long) Math.ceil(held / (1 - quick));
    }

    public static float speedOf(float ratio) {
        return SPEED_MIN + (SPEED_MAX - SPEED_MIN) * ratio;
    }

    public static boolean isDrawing(ServerPlayer player) {
        return DRAWING.containsKey(player);
    }

    /** 押した合図(引けなければ、押している間は引ける時を待つ)。 */
    public static void press(ServerPlayer player) {
        if (!begin(player)) WANT.add(player);
    }

    public static boolean begin(ServerPlayer player) {
        if (DRAWING.containsKey(player) || player.isSpectator() || !player.isAlive() || !holdsBow(player)
                || player.hasEffect(ModEffects.STUN) || com.mmmo.party.Downed.is(player)) return false;
        if (!com.mmmo.combat.shot.Arrows.has(player, 1)) {   // 矢が無いと引けない(2026-11-20)
            com.mmmo.combat.shot.Arrows.warn(player);
            return false;
        }
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch == null || !patch.getEntityState().canBasicAttack() || Motions.get(DRAW) == null) return false;
        boolean quick = com.mmmo.skill.JobSkills.quickDraw(player);   // 早撃ち: 引き絞りを飛ばして、引き切った姿勢から(2026-11-28)
        patch.playAnimationSynchronized(Motions.get(quick ? HOLD : DRAW), 0F);
        DRAWING.put(player, new Drawing(player.serverLevel().getGameTime(), quick));
        STAGE.put(player, 0);
        drawSound(player, 0);
        return true;
    }

    /** 離した合図: 溜めた割合で放つ。 */
    public static void release(ServerPlayer player) {
        WANT.remove(player);
        Drawing d = DRAWING.remove(player);
        if (d == null) return;
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch == null || !holdsBow(player) || !player.isAlive()) return;
        float r = ratio(heldFor(player, player.serverLevel().getGameTime() - d.startTick()));
        loose(player, r);
        patch.playAnimationSynchronized(Motions.get(LOOSE), 0F);
    }

    /** 放つ矢の倍率を預ける(撃つのは放つ動きの当たりの tick。MmmoShotAnimation)。 */
    public static void loose(ServerPlayer player, float r) {
        WeaponDef def = WeaponDefs.of(player.getMainHandItem());
        float scale = (def != null ? def.scale(r) : 1F) * com.mmmo.skillboard.Keystones.arrowScale(player, r >= 1F);   // 一射入魂
        MagicBolt.setChargeScale(player, scale);
        MagicBolt.setChargeShot(player, speedOf(r), r >= 1F);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (WANT.contains(player) && begin(player)) WANT.remove(player);
        Drawing d = DRAWING.get(player);
        if (d == null) return;
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch == null || !player.isAlive() || !holdsBow(player)) {
            DRAWING.remove(player);
            return;
        }
        long held = player.serverLevel().getGameTime() - d.startTick();
        // 引き絞りの音: 半分まで引いた・引き切った(2026-11-26)
        int stage = drawStage(ratio(heldFor(player, held)));
        if (stage > STAGE.getOrDefault(player, 0)) {
            STAGE.put(player, stage);
            drawSound(player, stage);
        }
        if (held <= INTERRUPT_GRACE) return;
        String now = playing(patch);
        // 引き切った(または保つ動きが一巡した)→ 引いたまま保つ。勝手に放たない
        if (DRAW.equals(now) || HOLD.equals(now)) {
            // 保つ動きは終わる少し前に繋ぎ直す(終わってから繋ぐと、クライアントで 1〜2 tick だけ素の姿勢が出て点滅する: 依頼者の指摘 2026-11-22)
            if (finished(patch, HOLD.equals(now) ? HOLD_LEAD : END_LEAD)) {
                patch.playAnimationSynchronized(Motions.get(HOLD), 0F);
                DRAWING.put(player, new Drawing(d.startTick(), true));
            }
            return;
        }
        // ほかの動き(怯み・回避など)に切り替わった → 溜めを捨てる
        DRAWING.remove(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DRAWING.remove(player);
            WANT.remove(player);
        }
    }

    /** Epic Fight の通常攻撃の連撃を、弓を持っている間は止める(左クリックは溜め射ちに使う)。 */
    @EventBusSubscriber(modid = Mmmo.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void onSetup(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) {
            event.enqueueWork(() -> yesman.epicfight.api.event.EpicFightEventHooks.Player.COMBO_ATTACK.registerEvent(e -> {
                if (holdsBow(e.getPlayerPatch().getOriginal())) e.cancel();
            }));
        }
    }

    private static String playing(LivingEntityPatch<?> patch) {
        Animator animator = patch.getAnimator();
        if (animator == null) return null;
        AnimationPlayer p = animator.getPlayerFor(null);
        if (p == null || p.getAnimation() == null || p.getAnimation().get() == null) return null;
        ResourceLocation id = p.getAnimation().get().getRealAnimation().registryName();
        return id != null && id.getNamespace().equals(Mmmo.MOD_ID) ? id.getPath() : null;
    }

    /** 終わったと見なす残り(秒): 引き絞りは引き切る直前、保つ動きは通信の遅れを見込んで早めに(同じ姿勢なので早く繋いでも見た目は変わらない)。 */
    private static final float END_LEAD = 0.05F, HOLD_LEAD = 0.3F;

    private static boolean finished(LivingEntityPatch<?> patch, float lead) {
        AnimationPlayer p = patch.getAnimator().getPlayerFor(null);
        return p != null && (p.isEnd() || p.getElapsedTime() >= p.getAnimation().get().getTotalTime() - lead);
    }
}
