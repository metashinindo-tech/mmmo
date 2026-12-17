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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import yesman.epicfight.api.animation.AnimationManager;
import yesman.epicfight.api.animation.AnimationPlayer;
import yesman.epicfight.api.animation.Animator;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;
import yesman.epicfight.world.damagesource.EpicFightDamageSource;

/**
 * 強攻撃(長押しで溜めて、離すと放つ)。判定は全部サーバー。クライアントは「押した」「離した」の合図だけ送る。
 * 流れ: 押す → 溜めの構え(動ける状態の時だけ)→ 離す or 構えの動きが終わる → 放つ動き。威力は溜めた割合で伸びる(WeaponDef)。
 * 入る経路(begin)と解く経路(release / 中断)は対: 溜め中に怯みなどで構えの動きが途切れたら、溜めを捨てる。
 * 武器の定義に mana_regen がある時(杖)は瞑想: 放つ動きは当たりの無い立ち上がりで、溜めた割合の長さだけマナの回復が上がる(効果 mmmo:meditation)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class HeavyAttack {

    /** 溜めている間の記録。 */
    private record Charging(WeaponDef def, long startTick, boolean released) {}

    /** 放った強攻撃の倍率(近接)。放つ動きの名前と対で持ち、その動きの傷にだけ掛ける。 */
    private record Pending(String motion, float scale) {}

    private static final Map<ServerPlayer, Charging> CHARGING = new WeakHashMap<>();
    private static final Map<LivingEntity, Pending> PENDING = new WeakHashMap<>();

    /** 溜め始めてから、構えの動きが途切れたかを見始めるまでの tick。 */
    private static final int INTERRUPT_GRACE = 2;

    private HeavyAttack() {}

    /** 押した合図。溜めを始められたら true。 */
    public static boolean begin(ServerPlayer player) {
        if (CHARGING.containsKey(player) || player.isSpectator() || !player.isAlive() || player.hasEffect(ModEffects.STUN) || com.mmmo.party.Downed.is(player)) return false;
        WeaponDef def = WeaponDefs.of(player.getMainHandItem());
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (def == null || patch == null || !patch.getEntityState().canBasicAttack()) return false;
        AnimationManager.AnimationAccessor<? extends StaticAnimation> charge = Motions.get(def.charge());
        if (charge == null || (def.manaRegen().isPresent() ? Motions.get(def.heavy()) == null : Motions.attack(def.heavy()) == null)) return false;
        patch.playAnimationSynchronized(charge, 0F);
        CHARGING.put(player, new Charging(def, player.serverLevel().getGameTime(), false));
        return true;
    }

    /** 離した合図。最低の溜め時間に届いていなければ、届いた時に放つ。 */
    public static void release(ServerPlayer player) {
        Charging c = CHARGING.get(player);
        if (c != null && !c.released()) CHARGING.put(player, new Charging(c.def(), c.startTick(), true));
    }

    /** 溜めているか(テスト・HUD 用)。 */
    public static boolean isCharging(ServerPlayer player) {
        return CHARGING.containsKey(player);
    }

    /** 溜められる最大の時間(tick)= 溜めの構えの動きの長さ。 */
    public static int maxChargeTicks(WeaponDef def) {
        MotionTiming m = MotionTiming.get(def.charge());
        return m != null ? Math.max(1, m.totalTicks()) : 20;
    }

    /** 溜めた tick から割合(0〜1)。最低の溜め時間までは 0。 */
    public static float chargeRatio(WeaponDef def, long heldTicks) {
        int max = maxChargeTicks(def);
        if (max <= def.minChargeTicks()) return 1F;
        return Math.max(0F, Math.min(1F, (heldTicks - def.minChargeTicks()) / (float) (max - def.minChargeTicks())));
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Charging c = CHARGING.get(player);
        if (c == null) return;
        long held = player.serverLevel().getGameTime() - c.startTick();
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        boolean sameWeapon = WeaponDefs.of(player.getMainHandItem()) == c.def();
        // 持ち替え・死亡 → 溜めを捨てる
        if (patch == null || !player.isAlive() || !sameWeapon) {
            CHARGING.remove(player);
            return;
        }
        // 離した(最低の溜め時間は待つ)か、最大まで溜まった → 放つ
        if (held >= maxChargeTicks(c.def()) || (c.released() && held >= c.def().minChargeTicks())) {
            fire(player, patch, c, held);
            return;
        }
        // 構えの動きが途切れた(怯みなど)→ 溜めを捨てる。始めた直後の INTERRUPT_GRACE tick は繋ぎの途中なので見ない
        if (held > INTERRUPT_GRACE && !isPlaying(patch, c.def().charge())) CHARGING.remove(player);
    }

    private static void fire(ServerPlayer player, ServerPlayerPatch patch, Charging c, long held) {
        CHARGING.remove(player);
        if (c.def().manaRegen().isPresent()) {
            meditate(player, c.def(), held);
            patch.playAnimationSynchronized(Motions.get(c.def().heavy()), 0F);
            return;
        }
        float scale = c.def().scale(chargeRatio(c.def(), held));
        MotionTiming heavy = MotionTiming.get(c.def().heavy());
        if (heavy == null) return;
        if (heavy.kind() == MotionTiming.Kind.SHOT) MagicBolt.setChargeScale(player, scale);
        else PENDING.put(player, new Pending(heavy.name(), scale));
        patch.playAnimationSynchronized(Motions.get(c.def().heavy()), 0F);
    }

    /** 瞑想の効果を付ける(溜めた tick から続く長さ)。付けた長さ(tick)を返す。付けなければ 0。 */
    public static int meditate(LivingEntity entity, WeaponDef def, long heldTicks) {
        WeaponDef.ManaRegen regen = def.manaRegen().orElse(null);
        if (regen == null) return 0;
        int amplifier = ModEffects.meditationAmplifier(regen.multiplier());
        if (amplifier < 0) return 0;
        int ticks = regen.ticks(chargeRatio(def, heldTicks));
        entity.addEffect(new MobEffectInstance(ModEffects.MEDITATION, ticks, amplifier, false, false, true));
        return ticks;
    }

    private static boolean isPlaying(LivingEntityPatch<?> patch, String motion) {
        Animator animator = patch.getAnimator();
        if (animator == null) return false;
        AnimationPlayer player = animator.getPlayerFor(null);
        if (player == null || player.getAnimation() == null || player.getAnimation().get() == null) return false;
        ResourceLocation id = player.getAnimation().get().getRealAnimation().registryName();
        return Mmmo.id(motion).equals(id);
    }

    /** 放った強攻撃の傷に、溜めの倍率を掛ける(近接。弾は撃つ時に掛けてある)。倍率はその動きが終わるまで有効。 */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (!(attacker instanceof LivingEntity living)) return;
        Pending p = PENDING.get(living);
        if (p == null) return;
        if (!(event.getSource() instanceof EpicFightDamageSource ef) || ef.getAnimation() == null
                || !Mmmo.id(p.motion()).equals(ef.getAnimation().registryName())) {
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(living, LivingEntityPatch.class);
            if (patch == null || !isPlaying(patch, p.motion())) PENDING.remove(living);
            return;
        }
        event.setAmount(event.getAmount() * p.scale());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CHARGING.remove(player);
            PENDING.remove(player);
        }
    }

    /** テスト用: 放った強攻撃の倍率を直接入れる(プレイヤーの模擬には Epic Fight の体が付かないため)。 */
    public static void setPendingScale(LivingEntity attacker, String motion, float scale) {
        PENDING.put(attacker, new Pending(motion, scale));
    }
}
