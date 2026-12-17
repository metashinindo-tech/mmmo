package com.mmmo.skillboard;

import com.mmmo.Mmmo;
import com.mmmo.passive.PassiveDef;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import yesman.epicfight.registry.entries.EpicFightSkillDataKeys;
import yesman.epicfight.skill.SkillContainer;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/**
 * スキルボードのゲームチェンジャー(依頼者の決定 2026-12-06。docs/notes/p4-skill-board.md。数値は仮)。
 * 効き目は戦いの各所(Passives・Crit・SkillRunner・Summons・BowCharge・回避)から、ここの名前と数を見て掛ける。
 * 補正は足し算(DamageSum)。受ける傷の軽減はパッシブの上限(Passives.CUT_CAP)に入れる。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Keystones {

    public static final String BULWARK = "ks_bulwark", BERSERK = "ks_berserk", DEADEYE = "ks_deadeye", SHADOW = "ks_shadow", TORRENT = "ks_torrent",
            HORDE = "ks_horde", GAMBLE = "ks_gamble", SURE = "ks_sure", BLOOD = "ks_blood", IRON = "ks_iron", INSTANT = "ks_instant", LONE = "ks_lone";

    // 不動
    public static final double BULWARK_HEAL = 0.05, BULWARK_DODGE_MANA = 0.5;
    public static final int BULWARK_COOLDOWN = 20;
    // 狂戦の血
    public static final double BERSERK_MAX = 0.40, BERSERK_HEAL = 0.40;   // 受ける回復 −30% → −40%(依頼者 2026-12-08)
    // 一射入魂
    public static final float DEADEYE_FULL = 1.5F, DEADEYE_LOOSE = 0.6F;
    // 影の刃
    public static final double SHADOW_CRIT = 0.30, SHADOW_FRONT = 0.20;
    // 魔力の奔流
    public static final double TORRENT_POWER = 0.25, TORRENT_MANA = 0.40;
    // 群れの主
    public static final int HORDE_EXTRA = 1;
    public static final double HORDE_SELF = 0.50;
    // 会心の賭け
    public static final double GAMBLE_CRIT = 0.30, GAMBLE_NON_CRIT = 0.50;
    // 確かな一撃
    public static final double SURE_DAMAGE = 0.40;
    // 血の契約
    public static final double BLOOD_HP = 0.20;
    // 鉄の誓い: 回避の代わりの短いガード(私の判断: 0.5 秒、受ける傷 −80%)
    public static final double IRON_CUT = 0.25, IRON_GUARD_CUT = 0.80;
    public static final int IRON_GUARD_TICKS = 10;
    // 刹那: パリィの受付の長さ +100%(ガードを押してからの tick を半分に数える)。ガードは受付が過ぎると解ける
    public static final int INSTANT_SCALE = 2;
    // 孤高
    public static final double LONE_DAMAGE = 0.20, LONE_CUT = 0.20;
    /**
     * 大きな上がりの代償(依頼者の指示 2026-12-08「大幅なダメージup系には会心ダメージマイナス、大幅な会心率up系には基本ダメージが下がる効果」):
     * 与える傷 +20% 以上は会心倍率を上がりの半分下げ、会心率 +15% 以上は与える傷を上がりの半分下げる。
     */
    public static final double BERSERK_CRIT_DAMAGE = BERSERK_MAX / 2, DEADEYE_CRIT_DAMAGE = (DEADEYE_FULL - 1) / 2, TORRENT_CRIT_DAMAGE = TORRENT_POWER / 2,
            SURE_CRIT_DAMAGE = SURE_DAMAGE / 2, LONE_CRIT_DAMAGE = LONE_DAMAGE / 2, SHADOW_POWER = SHADOW_CRIT / 2, GAMBLE_POWER = GAMBLE_CRIT / 2;

    private static final Map<UUID, Long> BULWARK_AT = new HashMap<>(), IRON_UNTIL = new HashMap<>();
    /** 刹那: ガードを押した本当の tick(Epic Fight の LAST_ACTIVE は半分に数えて書き換える)。 */
    private static final Map<UUID, int[]> INSTANT_PRESS = new HashMap<>();

    private Keystones() {}

    public static boolean has(Player p, String id) {
        return SkillBoard.has(p, id);
    }

    // ---- 獣の血(依頼者の決定 2026-12-08「変身はスキルにして」「ゲームチェンジャースキル」「外の輪に 1 つ足す」「覚える時に獣を選ぶ」「スキルの枠において」)
    // 取る時に獣(desaria/morph/MorphKind)を 1 つ選び、スキル「獣化」(BEAST_SKILL)を覚える。枠に置いて使うと変身し、変身の間はほかの枠が獣の技になる。
    // 同じ枠をもう一度使うと解ける。代償はマナを使い続けること(desaria/morph/Morphs.DRAIN)。振り直すと獣化を忘れる

    public static final String BEAST = "ks_beast", BEAST_SKILL = "beast_form";

    /** 選んだ獣(取っていなければ null)。 */
    @org.jetbrains.annotations.Nullable
    public static com.mmmo.desaria.morph.MorphKind beast(Player p) {
        if (!has(p, BEAST)) return null;
        return com.mmmo.desaria.morph.MorphKind.of(SkillBoard.log(p).beast());
    }

    /** 数だけで効く物(会心率・最大体力・回避とスキルのマナ)を、パッシブの効き目の形で返す(Passives.effects が足す)。 */
    public static List<PassiveDef.Effect> effects(Player p) {
        if (SkillBoard.log(p).taken().isEmpty()) return List.of();
        List<PassiveDef.Effect> out = new ArrayList<>();
        if (has(p, GAMBLE)) out.add(new PassiveDef.Effect("stat", "crit_chance", GAMBLE_CRIT));
        if (has(p, BLOOD)) out.add(new PassiveDef.Effect("stat", "hp", BLOOD_HP));
        if (has(p, BULWARK)) out.add(new PassiveDef.Effect("special", "dodge_mana", -BULWARK_DODGE_MANA));
        if (has(p, TORRENT)) out.add(new PassiveDef.Effect("special", "skill_mana", -TORRENT_MANA));
        return out;
    }

    /** スキルの傷だけに掛かる補正(魔力の奔流。スキルの倍率に比例して効く: DamageSum.outSkill。2026-12-09)。 */
    public static double skillPower(ServerPlayer p, boolean skill) {
        return skill && !SkillBoard.log(p).taken().isEmpty() && has(p, TORRENT) ? TORRENT_POWER : 0;
    }

    /** 与える傷の補正(足し算)。skill = スキルの傷、front = 相手の正面から、direct = 本人が当てた(召喚でない)、party = 近くに仲間。 */
    public static double outgoing(ServerPlayer p, LivingEntity target, boolean skill, boolean front, boolean direct, boolean party) {
        if (SkillBoard.log(p).taken().isEmpty()) return 0;
        double k = 0;
        if (has(p, BERSERK)) k += BERSERK_MAX * (1 - p.getHealth() / Math.max(1F, p.getMaxHealth()));
        if (has(p, SHADOW) && front) k -= SHADOW_FRONT;
        if (has(p, HORDE) && direct) k -= HORDE_SELF;
        if (has(p, SURE)) k += SURE_DAMAGE;
        if (has(p, LONE) && !party) k += LONE_DAMAGE;
        if (has(p, SHADOW)) k -= SHADOW_POWER;   // 会心率 +30% の代償
        if (has(p, GAMBLE)) k -= GAMBLE_POWER;
        return k;
    }

    /** 会心倍率の代償(負の値。大きな上がりのゲームチェンジャー)。Crit から。 */
    public static double critDamage(LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer p) || SkillBoard.log(p).taken().isEmpty()) return 0;
        double k = 0;
        if (has(p, BERSERK)) k -= BERSERK_CRIT_DAMAGE;
        if (has(p, DEADEYE)) k -= DEADEYE_CRIT_DAMAGE;
        if (has(p, TORRENT)) k -= TORRENT_CRIT_DAMAGE;
        if (has(p, SURE)) k -= SURE_CRIT_DAMAGE;
        if (has(p, LONE)) k -= LONE_CRIT_DAMAGE;
        return k;
    }

    /** 受ける傷の軽減(パッシブの上限に入る)。 */
    public static double incomingCut(ServerPlayer p, boolean party) {
        if (SkillBoard.log(p).taken().isEmpty()) return 0;
        double cut = 0;
        if (has(p, IRON)) cut += IRON_CUT;
        if (has(p, LONE) && !party) cut += LONE_CUT;
        return cut;
    }

    /** 会心しない(確かな一撃)。Crit から。 */
    public static boolean noCrit(LivingEntity attacker) {
        return attacker instanceof ServerPlayer p && has(p, SURE);
    }

    /** 会心でなかった時の補正(会心の賭け)。Crit から。 */
    public static double nonCrit(LivingEntity attacker) {
        return attacker instanceof ServerPlayer p && has(p, GAMBLE) ? -GAMBLE_NON_CRIT : 0;
    }

    /** 会心率の上乗せ(影の刃: 背後から)。 */
    public static double critBonus(ServerPlayer p, boolean behind) {
        return behind && has(p, SHADOW) ? SHADOW_CRIT : 0;
    }

    /** 召喚の数の上乗せ(群れの主)。 */
    public static int extraSummons(ServerPlayer p) {
        return has(p, HORDE) ? HORDE_EXTRA : 0;
    }

    /** 矢の倍率(一射入魂)。 */
    public static float arrowScale(ServerPlayer p, boolean full) {
        return has(p, DEADEYE) ? (full ? DEADEYE_FULL : DEADEYE_LOOSE) : 1F;
    }

    /** 血の契約: スキルのマナの代わりに払う体力(マナの最大に対する割合を、体力の最大に掛ける)。払えなければ -1。契約が無ければ 0。 */
    public static float bloodCost(ServerPlayer p, float mana, double maxMana) {
        if (!has(p, BLOOD) || mana <= 0) return 0;
        float hp = (float) (mana / Math.max(1, maxMana) * p.getMaxHealth());
        return p.getHealth() > hp ? hp : -1;
    }

    /** ガードで受けた(不動: 体力 5% を 1 秒に 1 回)。 */
    public static void onGuardHit(ServerPlayer p) {
        if (!has(p, BULWARK)) return;
        long now = p.serverLevel().getGameTime();
        Long at = BULWARK_AT.get(p.getUUID());
        if (at != null && now - at < BULWARK_COOLDOWN) return;
        BULWARK_AT.put(p.getUUID(), now);
        p.heal((float) (p.getMaxHealth() * BULWARK_HEAL));
    }

    /** 回避を押した(鉄の誓い: 回避の代わりに短いガード)。回避を止めるなら true。 */
    public static boolean replaceDodge(ServerPlayer p) {
        if (!has(p, IRON)) return false;
        IRON_UNTIL.put(p.getUUID(), p.serverLevel().getGameTime() + IRON_GUARD_TICKS);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.6F, 1.3F);
        return true;
    }

    /** 鉄の誓いの短いガードの最中の傷の倍(最中でなければ 1)。 */
    public static float ironGuard(ServerPlayer p) {
        Long until = IRON_UNTIL.get(p.getUUID());
        return until != null && p.serverLevel().getGameTime() <= until ? (float) (1 - IRON_GUARD_CUT) : 1F;
    }

    /** 狂戦の血: 受ける回復 −30%。 */
    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getAmount() > 0 && has(p, BERSERK)) event.setAmount((float) (event.getAmount() * (1 - BERSERK_HEAL)));
    }

    /** 刹那: パリィの受付を長く、受付が過ぎたらガードを解く。 */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (!has(p, INSTANT)) {
            INSTANT_PRESS.remove(p.getUUID());
            return;
        }
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(p, ServerPlayerPatch.class);
        if (patch == null) return;
        SkillContainer guard = patch.getPlayerSkills().getSkillContainerFor(SkillSlots.GUARD);
        if (guard == null || !guard.getDataManager().hasData(EpicFightSkillDataKeys.LAST_ACTIVE)) return;
        int last = guard.getDataManager().<Integer>getDataValue(EpicFightSkillDataKeys.LAST_ACTIVE);
        int[] s = INSTANT_PRESS.computeIfAbsent(p.getUUID(), k -> new int[] {Integer.MIN_VALUE, Integer.MIN_VALUE});
        // s[0] = 本当に押した tick、s[1] = こちらが書いた値(書いた値と違えば、新しく押された)
        if (last != s[1]) s[0] = last;
        if (!com.mmmo.combat.weapon.Shield.guarding(patch)) return;
        int elapsed = p.tickCount - s[0];
        int window = PARRY_WINDOW * INSTANT_SCALE;
        if (elapsed < window) {
            int fake = p.tickCount - elapsed / INSTANT_SCALE;
            guard.getDataManager().setDataSync(EpicFightSkillDataKeys.LAST_ACTIVE, fake);
            s[1] = fake;
        } else if (guard.getSkill() != null) {
            guard.getSkill().cancelOnServer(guard, new net.minecraft.nbt.CompoundTag());   // ガードできない
        }
    }

    /** Epic Fight のパリィの受付(skill_parameters の parrying。既定 8 tick)。 */
    public static final int PARRY_WINDOW = 8;

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) forget(p);
    }

    public static void forget(ServerPlayer p) {
        BULWARK_AT.remove(p.getUUID());
        IRON_UNTIL.remove(p.getUUID());
        INSTANT_PRESS.remove(p.getUUID());
    }
}
