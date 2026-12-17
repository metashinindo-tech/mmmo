package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.MobRole;
import com.mmmo.mob.MmmoMob;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/**
 * 基本クラスの固有パッシブ(依頼者の決定 2026-11-17。上級職になっても残り、上級職の固有パッシブと重ねて効く)。
 * <ul>
 *   <li>戦士: 与える傷 +15%</li>
 *   <li>騎士: ガードのマナ −30%・ガードで受けてから 2 秒の攻撃 +30%(パリィなら +60%)・受ける傷 −10%</li>
 *   <li>魔導士: スキルを使ってから 3 秒、マナの回復 2 倍(重なる: 2 回なら 3 倍)。装備の「スキルの傷 %」がどのスキルでも 2 倍(依頼者の決定 2026-11-22。loot/GearIds)</li>
 *   <li>弓手: 最大まで溜めた矢はクリティカル率 +20%(2026-11-25 に +40% から)(基礎のクリティカル率は他より 5% 高い: クラスの JSON)</li>
 *   <li>暗殺者: 雑魚へ 0.8 倍・精鋭とボスへ 1.3 倍(基礎のクリティカル率は他より 5% 高い)。身軽: 短剣を持つ間 移動速度 +15%・回避のマナ −30%(2026-11-25)</li>
 * </ul>
 * 数値の一部(秒数・ガードのマナ・パリィ)は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class ClassTraits {

    public static final double WARRIOR_BONUS = 0.15;
    public static final double KNIGHT_GUARD_MANA = 0.7, KNIGHT_GUARD_BONUS = 0.3, KNIGHT_PARRY_BONUS = 0.6, KNIGHT_CUT = 0.1;
    public static final int KNIGHT_TICKS = 40;
    public static final double MAGE_REGEN_STEP = 1.0;
    public static final int MAGE_TICKS = 60;
    /** 弓手(と上級職)の与える傷 ×0.8(依頼者の指示 2026-12-08「弓系は基本のダメージを下げて」: 矢の威力 −20%。足し算の補正の前に掛ける)。 */
    public static final double ARCHER_POWER = 0.8;
    /** 騎士(と上級職 3 つ)の与える傷 ×0.8(依頼者の指示 2026-12-08「騎士のダメージマイナス20パー」。双剣士も。代わりに双剣士の連撃に与える傷の重ね)。 */
    public static final double KNIGHT_POWER = 0.8;
    public static final double ARCHER_FULL_CRIT = 0.2;   // 0.4 → 0.2(依頼者の指示 2026-11-25「弓の最大溜めの会心率 50 は高すぎる、30 に」: 基礎 10% と合わせて 30%)
    public static final double ASSASSIN_MINION = 0.8, ASSASSIN_STRONG = 1.3;
    /** 暗殺者の「身軽」: 短剣を持つ間 移動速度 +LIGHT_SPEED、回避のマナ −LIGHT_DODGE(依頼者の決定 2026-11-25。前の案「急所」は置き換え。数値は私の判断の初期値)。 */
    public static final double LIGHT_SPEED = 0.15, LIGHT_DODGE = 0.3;
    public static final ResourceLocation LIGHT_SPEED_ID = Mmmo.id("class_trait_assassin_light");
    public static final ResourceLocation MAGE_REGEN_ID = Mmmo.id("class_trait_mage_regen");

    private static final class State {
        long counterUntil;
        double counter;
        final List<Long> regen = new ArrayList<>();
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private ClassTraits() {}

    public static boolean is(ServerPlayer p, String classId) {
        return classId.equals(Progression.get(p).classId());
    }

    private static State state(ServerPlayer p) {
        return STATES.computeIfAbsent(p.getUUID(), k -> new State());
    }

    /** 敵の役(雑魚・精鋭・ボス)。本作の敵でなければ null。 */
    public static MobRole role(LivingEntity e) {
        return e instanceof MmmoMob m ? m.def().role() : null;
    }

    public static boolean strong(LivingEntity e) {
        MobRole r = role(e);
        return r == MobRole.ELITE || r == MobRole.BOSS;
    }

    /** 与える傷の倍率。 */
    public static double outgoing(ServerPlayer p, LivingEntity target) {
        double k = 1;
        if (is(p, ClassDefs.WARRIOR)) k += WARRIOR_BONUS;
        if (is(p, ClassDefs.KNIGHT)) {
            State s = STATES.get(p.getUUID());
            if (s != null && p.serverLevel().getGameTime() < s.counterUntil) k += s.counter;
        }
        if (is(p, ClassDefs.ASSASSIN)) {
            MobRole r = role(target);
            if (r == MobRole.MINION) k += ASSASSIN_MINION - 1;   // 足し算(2026-11-25)
            else if (r == MobRole.ELITE || r == MobRole.BOSS) k += ASSASSIN_STRONG - 1;
        }
        return k;
    }

    /** 受ける傷(騎士 −10%)。 */
    public static float incoming(ServerPlayer p, float amount) {
        return is(p, ClassDefs.KNIGHT) ? (float) (amount * (1 - KNIGHT_CUT)) : amount;
    }

    /** クリティカル率の上乗せ(Crit から)。 */
    public static double critBonus(LivingEntity attacker, net.minecraft.world.damagesource.DamageSource source) {
        return critBonus(attacker, source, null);
    }

    public static double critBonus(LivingEntity attacker, net.minecraft.world.damagesource.DamageSource source, @javax.annotation.Nullable LivingEntity target) {
        if (attacker instanceof ServerPlayer p && is(p, ClassDefs.ARCHER) && source.getDirectEntity() instanceof com.mmmo.combat.shot.MagicBolt b && b.fullCharge())
            return ARCHER_FULL_CRIT;
        return 0;
    }

    /** 身軽が効くか: 暗殺者(と上級職)が短剣を持っている。 */
    public static boolean light(ServerPlayer p) {
        return is(p, ClassDefs.ASSASSIN) && com.mmmo.combat.weapon.WeaponItem.is(p.getMainHandItem(), com.mmmo.combat.weapon.WeaponItem.Kind.DAGGER);
    }

    /** 回避のマナの倍率(身軽。ガードの間は 1)。 */
    public static float dodgeScale(ServerPlayer p, boolean guarding) {
        return !guarding && light(p) ? (float) (1 - LIGHT_DODGE) : 1F;
    }

    /** 身軽の移動速度を付け外しする(テストからも呼ぶ)。 */
    public static void applyLight(ServerPlayer p) {
        AttributeInstance a = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (a == null) return;
        boolean on = light(p);
        if (on && !a.hasModifier(LIGHT_SPEED_ID)) a.addTransientModifier(new AttributeModifier(LIGHT_SPEED_ID, LIGHT_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        else if (!on && a.hasModifier(LIGHT_SPEED_ID)) a.removeModifier(LIGHT_SPEED_ID);
    }


    /** ガードのマナの倍率(ManaBridgeEvents から)。 */
    public static float guardScale(ServerPlayer p, boolean guarding) {
        return guarding && is(p, ClassDefs.KNIGHT) ? (float) KNIGHT_GUARD_MANA : 1F;
    }

    /** 騎士: ガードで受けた・パリィした。 */
    public static void onGuard(ServerPlayer p, boolean parry) {
        if (!is(p, ClassDefs.KNIGHT)) return;
        State s = state(p);
        long now = p.serverLevel().getGameTime();
        double bonus = parry ? KNIGHT_PARRY_BONUS : KNIGHT_GUARD_BONUS;
        s.counter = now < s.counterUntil ? Math.max(s.counter, bonus) : bonus;
        s.counterUntil = now + KNIGHT_TICKS;
    }

    /** 今の騎士の反撃の上乗せ(テスト用)。 */
    public static double counter(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s == null || p.serverLevel().getGameTime() >= s.counterUntil ? 0 : s.counter;
    }

    /** スキルを使った(SkillRunner から)。魔導士: マナの回復 2 倍を 3 秒(重なる)。 */
    public static void onSkill(ServerPlayer p) {
        if (!is(p, ClassDefs.MAGE)) return;
        State s = state(p);
        s.regen.add(p.serverLevel().getGameTime() + MAGE_TICKS);
        applyRegen(p, s);
    }

    private static void applyRegen(ServerPlayer p, State s) {
        AttributeInstance a = p.getAttribute(AttributeRegistry.MANA_REGEN);
        if (a == null) return;
        a.removeModifier(MAGE_REGEN_ID);
        if (!s.regen.isEmpty()) a.addTransientModifier(new AttributeModifier(MAGE_REGEN_ID, MAGE_REGEN_STEP * s.regen.size(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    /** 魔導士の今の重なり(テスト用)。 */
    public static int regenStacks(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s == null ? 0 : s.regen.size();
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % 5 == 0) {
            expire(p);
            applyLight(p);   // 暗殺者の身軽(短剣を持ち替えたら外れる)
        }
    }

    /** 切れた魔導士の重なりを外す(テストからも呼ぶ)。 */
    public static void expire(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s == null || s.regen.isEmpty()) return;
        long now = p.serverLevel().getGameTime();
        if (s.regen.removeIf(t -> t <= now)) applyRegen(p, s);
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer g && is(g, ClassDefs.KNIGHT)) {
            ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(g, ServerPlayerPatch.class);
            if (patch != null && com.mmmo.combat.weapon.Shield.guarding(patch)) onGuard(g, false);
        }
        if (event.getNewDamage() <= 0) return;
        if (event.getSource().getEntity() instanceof ServerPlayer p && event.getEntity() != p) {
            if (is(p, ClassDefs.ARCHER)) event.setNewDamage((float) (event.getNewDamage() * ARCHER_POWER));
            if (is(p, ClassDefs.KNIGHT)) event.setNewDamage((float) (event.getNewDamage() * KNIGHT_POWER));
            double k = outgoing(p, event.getEntity());
            if (k != 1) com.mmmo.combat.DamageSum.outMult(event.getEntity(), event.getSource(), k);   // 足し算(2026-11-25)
        }
        if (event.getEntity() instanceof ServerPlayer p && is(p, ClassDefs.KNIGHT)) com.mmmo.combat.DamageSum.cut(p, event.getSource(), KNIGHT_CUT);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
    }
}
