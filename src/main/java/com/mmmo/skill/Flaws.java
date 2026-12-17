package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.Crit;
import com.mmmo.combat.shot.MagicBolt;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * デザリアのスキルの欠点つきの形(依頼者の決定 2026-11-14: 蓄積・連撃・間合い・反動・回数制・必殺を削る + 前からの「体力を払う」)。
 * 形は SkillDef.Extra.only に書く(tools/gen_desaria.py が書く)。威力の倍率のうち決まった物(間合い 1.4・反動 1.7・必殺を削る 1.5)は JSON の scale に入れてあり、
 * ここでは使える時の判定・払う物・その時その時で変わる倍率(蓄積・連撃)を受け持つ。状態はメモリだけ(保存しない)。
 * <ul>
 *   <li>store(蓄積): 前に使ってから受けた傷の合計が最大体力に届くほど強い。0.5 倍(溜めなし)〜 2.5 倍。使うと溜めが空になる。</li>
 *   <li>combo(連撃): 同じ敵に通常攻撃を 3 回(5 秒の内に続けて)当てると使える。その敵にだけ 1.8 倍。</li>
 *   <li>near / far(間合い): 一番近い敵が 3 ブロック以内 / 8 ブロックより遠い(16 ブロックの内に居る)時だけ使える。</li>
 *   <li>recoil(反動): 使った後 4 秒、受ける傷 +30% と鈍り。</li>
 *   <li>charges(回数制): クールタイム無しで 3 回まで。敵を倒すごとに 1 回分戻る。</li>
 *   <li>gauge(必殺を削る): マナの代わりに必殺ゲージを 15 使う。</li>
 * </ul>
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Flaws {

    public static final String STORE = "store", COMBO = "combo", NEAR = "near", FAR = "far", RECOIL = "recoil", CHARGES = "charges", GAUGE = "gauge";
    /** 蓄積: 溜めなしの倍率と、最大体力ぶん溜めた時の倍率。 */
    public static final float STORE_MIN = 0.5F, STORE_MAX = 2.5F;
    /** 連撃: 要る当てた数・続けて当てる間(tick)・その敵への倍率・使ってから効く間(tick)。 */
    public static final int COMBO_HITS = 3, COMBO_WINDOW = 100, COMBO_ARMED = 100;
    public static final float COMBO_SCALE = 1.8F;
    /** 間合い: 近い・遠いの境(ブロック)と、敵を探す範囲。 */
    public static final double NEAR_RANGE = 3.0, FAR_RANGE = 8.0, SCAN = 16.0;
    /** 反動: 長さ(tick)と受ける傷の倍率。 */
    public static final int RECOIL_TICKS = 80;
    public static final float RECOIL_TAKEN = 1.3F;
    /** 回数制: 最大の回数。必殺を削る: 使うゲージ。 */
    public static final int CHARGES_MAX = 3;
    public static final float GAUGE_COST = 15F;

    private record Combo(int target, int count, long last) {}

    private record Armed(int target, long until) {}

    private static final Map<UUID, Float> STORED = new HashMap<>();
    private static final Map<UUID, Combo> COMBOS = new HashMap<>();
    private static final Map<UUID, Armed> ARMED = new HashMap<>();
    private static final Map<UUID, Long> RECOILING = new HashMap<>();
    private static final Map<UUID, Map<String, Integer>> CHARGE = new HashMap<>();

    private Flaws() {}

    /** 蓄積の倍率(純関数): 受けた傷 ÷ 最大体力で、溜めなし 0.5 倍 〜 最大体力ぶんで 2.5 倍。 */
    public static float storeScale(float taken, float maxHp) {
        float f = maxHp <= 0F ? 0F : Math.min(1F, Math.max(0F, taken / maxHp));
        return STORE_MIN + (STORE_MAX - STORE_MIN) * f;
    }

    // ---- 使える時

    /** 使える時の条件を満たすか(SkillRunner.conditionMet から)。id = スキルの名前(回数制の数え)。 */
    public static boolean ready(ServerPlayer player, SkillDef def, String id) {
        return switch (def.extra().only()) {
            case COMBO -> {
                Combo c = COMBOS.get(player.getUUID());
                yield c != null && c.count() >= COMBO_HITS && player.serverLevel().getGameTime() - c.last() <= COMBO_WINDOW
                        && player.level().getEntity(c.target()) instanceof LivingEntity t && t.isAlive();
            }
            case NEAR, FAR -> {
                double d = nearestFoe(player);
                yield NEAR.equals(def.extra().only()) ? d <= NEAR_RANGE : d > FAR_RANGE && d <= SCAN;
            }
            case CHARGES -> charges(player, id) > 0;
            case GAUGE -> SkillRunner.gauge(player) >= GAUGE_COST;
            default -> true;
        };
    }

    /** 一番近い敵までの距離(SCAN の内に居なければ無限)。 */
    public static double nearestFoe(ServerPlayer player) {
        double best = Double.POSITIVE_INFINITY;
        for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(SCAN),
                e -> e != player && e.isAlive() && !(e instanceof Player) && e instanceof net.minecraft.world.entity.Mob)) {
            best = Math.min(best, Math.sqrt(e.distanceToSqr(player)));
        }
        return best;
    }

    /** 残りの回数(回数制)。初めは最大。 */
    public static int charges(ServerPlayer player, String id) {
        return CHARGE.getOrDefault(player.getUUID(), Map.of()).getOrDefault(id, CHARGES_MAX);
    }

    // ---- 使った時

    /** 使う時: 払う物を払い、その時の倍率を掛けた定義を返す(SkillRunner.use から。条件は確かめ済み)。 */
    public static SkillDef pay(ServerPlayer player, SkillDef def, String id) {
        UUID me = player.getUUID();
        long now = player.serverLevel().getGameTime();
        switch (def.extra().only()) {
            case STORE -> {
                float s = storeScale(STORED.getOrDefault(me, 0F), player.getMaxHealth());
                STORED.put(me, 0F);
                return def.withScale(def.scale() * s);
            }
            case COMBO -> {
                Combo c = COMBOS.remove(me);
                if (c != null) ARMED.put(me, new Armed(c.target(), now + COMBO_ARMED));
            }
            case RECOIL -> {
                RECOILING.put(me, now + RECOIL_TICKS);
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, RECOIL_TICKS, 1, false, true, true));
            }
            case CHARGES -> CHARGE.computeIfAbsent(me, k -> new HashMap<>()).put(id, charges(player, id) - 1);
            case GAUGE -> SkillRunner.setGauge(player, SkillRunner.gauge(player) - GAUGE_COST);
            default -> { }
        }
        return def;
    }

    /** 受けた傷を溜める(蓄積。テストからも呼ぶ)。 */
    public static void store(ServerPlayer player, float amount) {
        if (amount > 0F) STORED.merge(player.getUUID(), amount, Float::sum);
    }

    /** 通常攻撃を当てた(連撃の数え。テストからも呼ぶ)。 */
    public static void comboHit(ServerPlayer player, LivingEntity target) {
        long now = player.serverLevel().getGameTime();
        Combo c = COMBOS.get(player.getUUID());
        int n = c != null && c.target() == target.getId() && now - c.last() <= COMBO_WINDOW ? c.count() + 1 : 1;
        COMBOS.put(player.getUUID(), new Combo(target.getId(), n, now));
    }

    /** 敵を倒した(回数制の回復。テストからも呼ぶ)。 */
    public static void refill(ServerPlayer player) {
        Map<String, Integer> m = CHARGE.get(player.getUUID());
        if (m != null) m.replaceAll((k, v) -> Math.min(CHARGES_MAX, v + 1));
    }

    /** 反動の最中か。 */
    public static boolean recoiling(ServerPlayer player) {
        Long until = RECOILING.get(player.getUUID());
        return until != null && player.serverLevel().getGameTime() < until;
    }

    /** テスト用: 状態を消す。 */
    public static void reset(ServerPlayer player) {
        UUID me = player.getUUID();
        STORED.remove(me);
        COMBOS.remove(me);
        ARMED.remove(me);
        RECOILING.remove(me);
        CHARGE.remove(me);
    }

    // ---- 傷のイベント

    /** スキルの傷か(範囲のスキルの最中か、スキルの弾)。 */
    private static boolean skillDamage(net.minecraft.world.damagesource.DamageSource source) {
        return SkillEffects.applying() || source.getDirectEntity() instanceof MagicBolt b && b.skill() != null;
    }

    @SubscribeEvent
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        // 足し算の補正(依頼者の決定 2026-11-25。DamageSum)
        // 反動: 受ける傷 +30%
        if (event.getEntity() instanceof ServerPlayer hurt && recoiling(hurt)) com.mmmo.combat.DamageSum.cut(hurt, event.getSource(), 1 - RECOIL_TAKEN);
        // 連撃: 印を付けた敵へのスキルの傷 1.8 倍(+80%)
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && skillDamage(event.getSource())) {
            Armed a = ARMED.get(attacker.getUUID());
            if (a != null && a.target() == event.getEntity().getId() && attacker.serverLevel().getGameTime() <= a.until()) com.mmmo.combat.DamageSum.outMult(event.getEntity(), event.getSource(), COMBO_SCALE);
        }
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0F) return;
        if (event.getEntity() instanceof ServerPlayer hurt && event.getSource().getEntity() != hurt) store(hurt, event.getNewDamage());
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && event.getEntity() != attacker && !(event.getEntity() instanceof Player)
                && Crit.isOurAttack(event.getSource()) && !skillDamage(event.getSource())) comboHit(attacker, event.getEntity());
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer killer && !(event.getEntity() instanceof Player)) refill(killer);
    }

    /** サーバーが止まったら忘れる(シングルで別のワールドへ入り直した時に、前のワールドの状態を持ち越さない。2026-12-09 の点検)。 */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        STORED.clear();
        COMBOS.clear();
        ARMED.clear();
        RECOILING.clear();
        CHARGE.clear();
    }
}
