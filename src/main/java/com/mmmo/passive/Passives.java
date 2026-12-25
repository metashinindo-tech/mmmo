package com.mmmo.passive;

import com.mmmo.Mmmo;
import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearIds;
import com.mmmo.mob.MmmoMob;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/**
 * パッシブスキル(依頼者の指示 2026-11-16)。通常 60・レア 20・隠れ 20。付ける枠は 通常 6・レア 2・隠れ 2(隠れの枠は奇行と同じ)。
 * 付けた物だけ効く。与える傷に上限は無い。受ける傷の軽減は全部足して CUT_CAP まで。数値は tools/gen_passives.py(私の判断の初期値)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Passives {

    public static final RpgJsonLoader<PassiveDef> DEFS = new RpgJsonLoader<>("passives", PassiveDef.CODEC, Map.of());
    /** 付ける枠の数の上限。通常 6 → 8(依頼者の指示 2026-11-23)→ 4(依頼者 2026-12-07「書で覚えるパッシブの上限 4」。初めから 4・依頼で増えない)。 */
    public static final Map<String, Integer> SLOTS = Map.of(PassiveDef.NORMAL, 4, PassiveDef.RARE, 2, PassiveDef.HIDDEN, 2);
    /** 初めから使える通常の枠。 */
    public static final int NORMAL_BASE = 4;
    /** 通常の枠を 1 つずつ開く依頼(2026-11-23 にミラの 2 件を足し、2026-12-07 に廃止: 依頼者)。 */
    public static final List<String> SLOT_QUESTS = List.of();

    /** 今使える枠の数(通常は初めの 6 + 終えた開放の依頼の数。他は SLOTS)。 */
    public static int slots(ServerPlayer p, String tier) {
        if (!PassiveDef.NORMAL.equals(tier)) return SLOTS.getOrDefault(tier, 0);
        var q = com.mmmo.quest.QuestRunner.log(p);
        int open = (int) SLOT_QUESTS.stream().filter(id -> q.state(id) == com.mmmo.quest.QuestLog.DONE).count();
        return Math.min(SLOTS.get(PassiveDef.NORMAL), NORMAL_BASE + open);
    }
    /** 受ける傷の軽減の上限(代償スキルも含めて全部足して。与える傷の上限は無し。依頼者の決定 2026-11-16)。40% → 30%(能力値の軽減と同じ枠になったので。2026-12-08 私の判断)。 */
    public static final double CUT_CAP = 0.30;
    /** レアの書の値段の倍率(通常の書の)。 */
    public static final double RARE_PRICE = 5.0;
    /** 付けた奇行の名前の頭。 */
    public static final String QUIRK = "quirk:";
    /** 条件の線。 */
    public static final double LOW_TARGET = 0.3, LOW_SELF_HIT = 0.3, LOW_SELF_GUARD = 0.2, FAR = 15, NEAR = 4, PARTY_RANGE = 8, LOW_MANA = 0.2,
            SURROUND_RANGE = 6, LOW_HURT = 0.1;
    /** 魔力の盾の 1 の傷あたりのマナ。 */
    public static final float SHIELD_MANA = 1F;
    public static final int SURROUND_MAX = 5, CHAIN_MAX = 5, CHAIN_TICKS = 40, DODGE_HIT_TICKS = 40, DODGE_GUARD_TICKS = 20, PARRY_TICKS = 60,
            MULTICAST_DELAY = 6, SURROUNDED_KILL = 5, FAR_KILL = 20;

    private static final class State {
        long dodgeAt = Long.MIN_VALUE / 2;
        /** 最後に傷を与えた時刻(剛体)。 */
        long attackAt = Long.MIN_VALUE / 2;
        // 剣舞(2026-11-17)
        int danceStacks;
        long danceUntil = Long.MIN_VALUE / 2;
        long parryUntil;
        UUID chainTarget;
        int chain;
        long chainAt;
        long undyingAt = Long.MIN_VALUE / 2;
        final Map<UUID, Boolean> oneShot = new HashMap<>();
        // きっかけで発動(2026-11-16)
        int streak;
        long streakAt = Long.MIN_VALUE / 2, emptyAt = Long.MIN_VALUE / 2, critResetAt = Long.MIN_VALUE / 2;
        final Map<ResourceLocation, Long> tempUntil = new HashMap<>();
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    /** 救いの手: 無敵の終わり(gameTime)。付けていない仲間にも掛かるので State とは別。 */
    private static final Map<UUID, Long> INVULN = new HashMap<>();
    /** きっかけで発動の長さ・間(tick)。 */
    public static final int STREAK_KILLS = 3, STREAK_TICKS = 80, STREAK_SPEED_TICKS = 400,   // 疾走の勢い 20 秒(依頼者 2026-12-07)
            EMPTY_TICKS = 100, EMPTY_COOLDOWN = 600;
    private static final ResourceLocation STREAK_SPEED_ID = Mmmo.id("passive_streak_speed"), EMPTY_REGEN_ID = Mmmo.id("passive_empty_regen");

    /** ジョブと相性のいい物(2026-11-17): 剛体の「攻撃している間」、天撃の最大の高さ、影走りの長さ、亡者の札。 */
    public static final int ATTACK_TICKS = 20, DODGE_SPEED_TICKS = 40;
    public static final double FALL_FULL = 8;
    public static final net.minecraft.tags.TagKey<net.minecraft.world.entity.EntityType<?>> UNDEAD =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, Mmmo.id("undead"));
    private static final ResourceLocation DODGE_SPEED_ID = Mmmo.id("passive_dodge_speed");

    private Passives() {}

    private static State state(ServerPlayer p) {
        return STATES.computeIfAbsent(p.getUUID(), k -> new State());
    }

    public static PassiveLog log(net.minecraft.world.entity.player.Player p) {
        return p.getData(ModAttachments.PASSIVES);
    }

    @Nullable
    public static PassiveDef def(String id) {
        return DEFS.get(Mmmo.id(id));
    }

    /** 枠の種類(奇行は隠れ)。 */
    public static String tierOf(String id) {
        if (id.startsWith(QUIRK)) return PassiveDef.HIDDEN;
        PassiveDef d = def(id);
        return d == null ? "" : d.tier();
    }

    // ---- 覚える・付ける

    public enum Result { OK, ALREADY, UNKNOWN, NOT_LEARNED, FULL }

    public static Result learn(ServerPlayer p, String id) {
        if (def(id) == null) return Result.UNKNOWN;
        PassiveLog l = log(p);
        if (l.has(id)) return Result.ALREADY;
        p.setData(ModAttachments.PASSIVES, l.learn(id));
        sync(p);
        return Result.OK;
    }

    /** 付ける・外す(付けた物なら外す)。奇行は「quirk:名前」(覚えた奇行だけ)。 */
    public static Result toggle(ServerPlayer p, String id) {
        return toggle(p, id, false);
    }

    /** force = 枠の数を見ない(確認用のコマンド。依頼者の指示 2026-11-16)。 */
    public static Result toggle(ServerPlayer p, String id, boolean force) {
        PassiveLog l = log(p);
        if (l.on(id)) {
            p.setData(ModAttachments.PASSIVES, l.unequip(id));
        } else {
            boolean learned = id.startsWith(QUIRK) ? com.mmmo.quirk.Quirks.log(p).has(id.substring(QUIRK.length())) : l.has(id);
            if (!learned) return Result.NOT_LEARNED;
            if (!force && com.mmmo.skillboard.SkillBoard.isBoardPassive(id)) return Result.NOT_LEARNED;   // 盤で取る物は枠に付けない(確認用のコマンドの force だけは付く)
            String tier = tierOf(id);
            long used = l.equipped().stream().filter(x -> tierOf(x).equals(tier)).count();
            if (!force && used >= slots(p, tier)) return Result.FULL;
            p.setData(ModAttachments.PASSIVES, l.equip(id));
        }
        com.mmmo.playerclass.Progression.applyStats(p, false);
        if (id.startsWith(QUIRK)) com.mmmo.quirk.Quirks.refresh(p);   // 放浪者の速さ
        sync(p);
        return Result.OK;
    }

    /** 奇行が付いているか(奇行は隠れの枠に付けた時だけ効く。2026-11-16)。 */
    public static boolean quirkOn(net.minecraft.world.entity.player.Player p, String quirk) {
        return log(p).on(QUIRK + quirk);
    }

    // ---- 効き目の合計

    private static List<PassiveDef.Effect> effects(net.minecraft.world.entity.player.Player p) {
        List<PassiveDef.Effect> out = new ArrayList<>();
        for (String id : log(p).equipped()) {
            if (id.startsWith(QUIRK)) continue;
            PassiveDef d = def(id);
            if (d != null) out.addAll(d.effects());
        }
        // スキルボードで取ったパッシブは常に効く(依頼者「A」2026-12-06)
        for (String id : com.mmmo.skillboard.SkillBoard.passives(p)) {
            PassiveDef d = def(id);
            if (d != null) out.addAll(d.effects());
        }
        out.addAll(com.mmmo.skillboard.Keystones.effects(p));   // ゲームチェンジャーの数だけで効く物
        return out;
    }

    /** 付けたパッシブか、スキルボードで取った物があるか(戦いの補正を見るか)。 */
    private static boolean active(ServerPlayer p) {
        return !log(p).equipped().isEmpty() || !com.mmmo.skillboard.SkillBoard.log(p).taken().isEmpty();
    }

    private static double sum(net.minecraft.world.entity.player.Player p, String type, String key) {
        double s = 0;
        for (PassiveDef.Effect e : effects(p)) if (e.type().equals(type) && e.key().equals(key)) s += e.value();
        return s;
    }

    /** 能力値(職の能力値の伸びと同じ名前)。 */
    public static double stat(net.minecraft.world.entity.player.Player p, String key) {
        return sum(p, "stat", key);
    }

    public static double special(net.minecraft.world.entity.player.Player p, String key) {
        return sum(p, "special", key);
    }

    /** 付与の合計へ足す(Progression.gear の後)。 */
    public static void addAffixes(net.minecraft.world.entity.player.Player p, Gear.Totals t) {
        for (PassiveDef.Effect e : effects(p)) {
            if (!e.type().equals("affix")) continue;
            for (AffixType a : AffixType.values()) if (a.id().equals(e.key())) t.ids[a.ordinal()] += e.value();
        }
    }

    // ---- 条件

    private static boolean weapon(ServerPlayer p, String kind) {
        WeaponItem.Kind k = WeaponItem.kindOf(p.getMainHandItem());
        return k != null && k.name().toLowerCase(Locale.ROOT).equals(kind);
    }

    private static boolean harmful(LivingEntity e) {
        for (MobEffectInstance i : e.getActiveEffects()) if (i.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) return true;
        return false;
    }

    private static boolean partyNear(ServerPlayer p) {
        for (ServerPlayer m : com.mmmo.party.Parties.online(p)) if (m != p && m.isAlive() && m.distanceTo(p) <= PARTY_RANGE) return true;
        return false;
    }

    private static boolean lowMana(ServerPlayer p) {
        float max = (float) p.getAttributeValue(AttributeRegistry.MAX_MANA);
        return max > 0 && MagicData.getPlayerMagicData(p).getMana() <= max * LOW_MANA;
    }

    @Nullable
    private static MobRole role(LivingEntity e) {
        return e instanceof MmmoMob m ? m.def().role() : null;
    }

    private static int enemiesNear(ServerPlayer p) {
        return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(SURROUND_RANGE), e -> e instanceof Enemy && e.isAlive()).size();
    }

    /** 与える傷の条件を満たすか(chain は段の割合)。 */
    static double hitFactor(String cond, ServerPlayer p, LivingEntity t, DamageSource src, State st, long now) {
        return switch (cond) {
            case "always" -> 1;
            case "normal" -> GearIds.isNormal(src) ? 1 : 0;
            case "skill" -> GearIds.isSkill(src) ? 1 : 0;
            case "status" -> harmful(t) ? 1 : 0;
            case "low_target" -> t.getHealth() <= t.getMaxHealth() * LOW_TARGET ? 1 : 0;
            case "full_target" -> t.getHealth() >= t.getMaxHealth() - 0.01F ? 1 : 0;
            case "far" -> p.distanceTo(t) >= FAR ? 1 : 0;
            case "near" -> p.distanceTo(t) <= NEAR ? 1 : 0;
            case "behind" -> com.mmmo.playerclass.Mastery.facing(p, t) < com.mmmo.playerclass.Mastery.BEHIND_DOT ? com.mmmo.mob.MobResist.keep(t, com.mmmo.mob.MobResist.BACK) : 0;   // 敵の背後の耐性の分だけ減る(2026-12-09)
            case "airborne" -> !p.onGround() ? 1 : 0;
            case "low_self" -> p.getHealth() <= p.getMaxHealth() * LOW_SELF_HIT ? 1 : 0;
            case "full_self" -> p.getHealth() >= p.getMaxHealth() - 0.01F ? 1 : 0;
            case "night" -> p.level().isNight() ? 1 : 0;
            case "underground" -> p.getY() < 0 ? 1 : 0;
            case "after_dodge" -> now - st.dodgeAt <= DODGE_HIT_TICKS ? 1 : 0;
            case "party" -> partyNear(p) ? 1 : 0;
            case "low_mana" -> lowMana(p) ? 1 : 0;
            case "boss" -> role(t) == MobRole.BOSS ? 1 : 0;
            case "elite" -> role(t) == MobRole.ELITE ? 1 : 0;
            case "chain" -> st.chain;
            case "missing_hp" -> Math.max(0, Math.min(1, 1 - p.getHealth() / p.getMaxHealth()));
            case "crafted" -> Gear.crafted(p.getMainHandItem()) ? 1 : 0;
            case "falling" -> Math.max(0, Math.min(1, p.fallDistance / FALL_FULL));
            case "defense" -> com.mmmo.playerclass.Progression.statBonus(com.mmmo.core.balance.Baseline.data(), com.mmmo.playerclass.Stat.STRENGTH,
                    com.mmmo.playerclass.Progression.get(p).stat(com.mmmo.playerclass.Stat.DEFENSE));
            case "undead" -> undead(t) ? 1 : 0;
            default -> cond.startsWith("weapon_") && weapon(p, cond.substring("weapon_".length())) ? 1 : 0;
        };
    }

    /** 受ける傷の条件(surrounded は近くの敵の数)。 */
    static double guardFactor(String cond, ServerPlayer p, @Nullable Entity by, State st, long now) {
        return switch (cond) {
            case "always" -> 1;
            case "guarding" -> {
                ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(p, ServerPlayerPatch.class);
                yield patch != null && com.mmmo.combat.weapon.Shield.guarding(patch) ? 1 : 0;
            }
            case "after_dodge" -> now - st.dodgeAt <= DODGE_GUARD_TICKS ? 1 : 0;
            case "low_self" -> p.getHealth() <= p.getMaxHealth() * LOW_SELF_GUARD ? 1 : 0;
            case "low_self30" -> p.getHealth() <= p.getMaxHealth() * LOW_SELF_HIT ? 1 : 0;   // 背水: 体力 3 割以下(2026-12-07)
            case "party" -> partyNear(p) ? 1 : 0;
            case "surrounded" -> Math.min(SURROUND_MAX, enemiesNear(p));
            case "boss" -> by instanceof LivingEntity l && role(l) == MobRole.BOSS ? 1 : 0;
            case "attacking" -> now - st.attackAt <= ATTACK_TICKS ? 1 : 0;
            case "taunting" -> com.mmmo.mob.Taunt.taunting(p) ? 1 : 0;
            default -> 0;
        };
    }

    // ---- 戦闘

    /** 与える傷・受ける傷の補正(足し算: DamageSum。依頼者の決定 2026-11-25)。傷の量で決まる物は onDamageLast。 */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (event.getNewDamage() <= 0) return;
        LivingEntity target = event.getEntity();
        DamageSource src = event.getSource();
        Entity by = src.getEntity();
        if (by instanceof ServerPlayer p && target != p && active(p)) {
            State st = state(p);
            long now = p.serverLevel().getGameTime();
            // 連鎖の段
            boolean same = target.getUUID().equals(st.chainTarget) && now - st.chainAt <= CHAIN_TICKS;
            st.chain = same ? Math.min(CHAIN_MAX, st.chain + 1) : 1;
            st.chainTarget = target.getUUID();
            st.chainAt = now;
            st.attackAt = now;
            if (target.getHealth() >= target.getMaxHealth() - 0.01F) st.oneShot.put(target.getUUID(), event.getNewDamage() >= target.getHealth());
            double k = 0;
            // 「スキル 与える傷」は ks へ(スキルの倍率に比例して効く: DamageSum.outSkill。2026-12-09)
            double ks = 0;
            for (PassiveDef.Effect e : effects(p)) if (e.type().equals("hit")) {
                double v = e.value() * hitFactor(e.key(), p, target, src, st, now);
                if (e.key().equals("skill")) ks += v; else k += v;
            }
            // 剣舞(レア): 回避の成功から 5 秒の間、続けた数 × 5%
            double dance = special(p, "sword_dance");
            if (dance > 0 && now <= st.danceUntil) k += dance * st.danceStacks;
            if (GearIds.isNormal(src)) {
                double sword = special(p, "magic_sword");
                if (sword > 0 && com.mmmo.combat.weapon.WeaponItem.is(p.getMainHandItem(), com.mmmo.combat.weapon.WeaponItem.Kind.STAFF)) k += sword;   // 杖での通常攻撃 +割合(2026-11-25。前は 魔力 × 割合)
                double parry = special(p, "parry_next");
                if (parry > 0 && now <= st.parryUntil) {
                    k += parry;
                    st.parryUntil = 0;
                }
            }
            // 代償スキルの上乗せ(与える傷に上限は無い。依頼者の決定 2026-11-16)
            for (PassiveDef.Effect e : effects(p)) if (e.type().equals("hit_free")) {
                double v = e.value() * hitFactor(e.key(), p, target, src, st, now);
                if (e.key().equals("skill")) ks += v; else k += v;
            }
            ks += com.mmmo.skillboard.Keystones.skillPower(p, GearIds.isSkill(src));
            if (ks != 0) com.mmmo.combat.DamageSum.outSkill(target, src, ks);
            // スキルボードのゲームチェンジャー(2026-12-06)
            k += com.mmmo.skillboard.Keystones.outgoing(p, target, GearIds.isSkill(src),
                    com.mmmo.playerclass.Mastery.facing(p, target) > com.mmmo.playerclass.Mastery.FRONT_DOT, true, partyNear(p));
            if (k != 0) com.mmmo.combat.DamageSum.out(target, src, k);   // 聖職者の誓いは負
        }
        if (target instanceof ServerPlayer p && active(p)) {
            double cut = incomingCut(p, by);
            if (cut != 0) com.mmmo.combat.DamageSum.cut(p, src, cut);
        }
    }

    /** 補正を掛けた後の傷で決まる物(無敵・魔力の盾・不屈の心・数え)。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamageLast(LivingDamageEvent.Pre event) {
        if (event.getNewDamage() <= 0) return;
        LivingEntity target = event.getEntity();
        Entity by = event.getSource().getEntity();
        // 救いの手の無敵(付けていない仲間にも)
        if (target instanceof ServerPlayer p && invulnerable(p)) {
            event.setNewDamage(0);
            return;
        }
        if (target instanceof ServerPlayer p && active(p)) event.setNewDamage(incomingAfter(p, event.getNewDamage()));
        if (target instanceof ServerPlayer p) event.setNewDamage(event.getNewDamage() * com.mmmo.skillboard.Keystones.ironGuard(p));   // 鉄の誓いの短いガード
        // 剣舞: 傷を受けると積みが半分
        if (target instanceof ServerPlayer p && event.getNewDamage() > 0) {
            State s = STATES.get(p.getUUID());
            if (s != null && s.danceStacks > 0) s.danceStacks /= 2;
        }
        // 隠れスキルの数(受けた側)
        if (target instanceof ServerPlayer p) {
            ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(p, ServerPlayerPatch.class);
            if (patch != null && com.mmmo.combat.weapon.Shield.guarding(patch)) {
                count(p, "guard_hit", 1);
                com.mmmo.skillboard.Keystones.onGuardHit(p);   // 不動
                com.mmmo.world.ruins.BoonEffects.onGuard(p);   // 遺跡の技の加護
                double back = special(p, "guard_mana_back");   // 盾の心得
                if (back > 0) GearIds.addMana(p, p.getAttributeValue(AttributeRegistry.MAX_MANA) * back);
            }
            if (p.getHealth() - event.getNewDamage() <= p.getMaxHealth() * LOW_HURT && p.getHealth() - event.getNewDamage() > 0) count(p, "hurt_low", 1);
        }
    }

    /** 受ける傷にパッシブを掛ける(軽減・代償・魔力の盾・不屈の心)。テストからも呼ぶ。 */
    public static float incoming(ServerPlayer p, @Nullable Entity by, float amount) {
        double cut = incomingCut(p, by);
        return incomingAfter(p, (float) Math.max(0, amount * (1 - Math.min(com.mmmo.combat.DamageSum.cutMax(p), cut))));
    }

    /** パッシブの軽減の合計(代償は負。パッシブの分は CUT_CAP まで。ほかの軽減と足すのは DamageSum)。 */
    public static double incomingCut(ServerPlayer p, @Nullable Entity by) {
        State st = state(p);
        long now = p.serverLevel().getGameTime();
        double cut = 0;
        for (PassiveDef.Effect e : effects(p)) if (e.type().equals("guard")) cut += e.value() * guardFactor(e.key(), p, by, st, now);
        // 代償スキル(負は受ける傷が増える)。軽減は全部足して CUT_CAP まで
        for (PassiveDef.Effect e : effects(p)) if (e.type().equals("guard_free")) cut += e.value() * guardFactor(e.key(), p, by, st, now);
        cut += guardianCut(p);   // 守護者(仲間の)
        cut += com.mmmo.skillboard.Keystones.incomingCut(p, partyNear(p));   // ゲームチェンジャー(鉄の誓い・孤高)
        return Math.min(CUT_CAP, cut);
    }

    /** 補正の後の傷に掛ける物(魔力の盾・不屈の心)。 */
    public static float incomingAfter(ServerPlayer p, float amount) {
        State st = state(p);
        long now = p.serverLevel().getGameTime();
        float dmg = amount;
        // 魔力の盾: 受ける傷の一部をマナで受ける(1 の傷 = SHIELD_MANA のマナ。足りない分は体力)
        double shield = special(p, "mana_shield");
        if (shield > 0) {
            MagicData m = MagicData.getPlayerMagicData(p);
            float take = Math.min((float) (dmg * shield), m.getMana() / SHIELD_MANA);
            if (take > 0) {
                m.setMana(m.getMana() - take * SHIELD_MANA);
                dmg -= take;
                if (p.connection != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new io.redspace.ironsspellbooks.network.SyncManaPacket(m));
            }
        }
        // 不屈の心: 倒れる傷を 1 度だけ体力 1 で耐える
        double undying = special(p, "undying");
        if (undying > 0 && dmg >= p.getHealth() && now - st.undyingAt >= undying * 20) {
            st.undyingAt = now;
            dmg = Math.max(0, p.getHealth() - 1);
        }
        return dmg;
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead instanceof ServerPlayer || !(event.getSource().getEntity() instanceof ServerPlayer p)) return;
        onKill(p, dead, event.getSource());
    }

    /** 敵を倒した(テストからも呼ぶ)。倒した時に戻る分と、隠れスキルの数。 */
    public static void onKill(ServerPlayer p, LivingEntity dead, DamageSource src) {
        double mana = sum(p, "kill", "mana"), hp = sum(p, "kill", "hp");
        if (mana > 0) {
            MagicData m = MagicData.getPlayerMagicData(p);
            float max = (float) p.getAttributeValue(AttributeRegistry.MAX_MANA);
            m.setMana(Math.min(max, m.getMana() + (float) (max * mana)));
        }
        if (hp > 0) p.heal((float) (p.getMaxHealth() * hp));
        double fed = special(p, "status_kill_hp");   // 呪いの糧
        if (fed > 0 && harmful(dead)) p.heal((float) (p.getMaxHealth() * fed));
        onKillTriggers(p, com.mmmo.combat.hit.Crit.wasCrit(dead));
        if (!(dead instanceof MmmoMob mob) || mob.summoned()) return;
        State st = state(p);
        MobRole r = mob.def().role();
        if (!p.onGround()) count(p, "kill_airborne", 1);
        if (p.getY() < 0) count(p, "kill_underground", 1);
        if (p.distanceTo(dead) >= FAR_KILL) count(p, "kill_far", 1);
        if (enemiesNear(p) >= SURROUNDED_KILL) count(p, "kill_surrounded", 1);
        if (com.mmmo.playerclass.Mastery.facing(p, dead) < com.mmmo.playerclass.Mastery.BEHIND_DOT) count(p, "kill_behind", 1);
        if (harmful(dead)) count(p, "kill_status", 1);
        if (p.getHealth() <= p.getMaxHealth() * LOW_SELF_HIT) count(p, "kill_lowself", 1);
        if (GearIds.isSkill(src)) count(p, "kill_skill", 1);
        if (r == MobRole.ELITE || r == MobRole.BOSS) count(p, "kill_elite", 1);
        if (r == MobRole.BOSS && p.getHealth() >= p.getMaxHealth() - 0.01F) count(p, "kill_boss_full", 1);
        if (r != MobRole.MINION && Boolean.TRUE.equals(st.oneShot.remove(dead.getUUID()))) count(p, "kill_oneshot", 1);
        WeaponItem.Kind k = WeaponItem.kindOf(p.getMainHandItem());
        if (k != null) count(p, "kill_weapon_" + k.name().toLowerCase(Locale.ROOT), 1);
    }

    /** 回避した(Desarias.onDodge から)。 */
    public static void onDodge(ServerPlayer p) {
        state(p).dodgeAt = p.serverLevel().getGameTime();
        count(p, "dodge", 1);
        double run = special(p, "dodge_speed");   // 影走り
        if (run > 0) temp(p, net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, DODGE_SPEED_ID, run, DODGE_SPEED_TICKS);
    }

    /** 剣舞: 続けられる時間(tick)と積みの上限。 */
    public static final int DANCE_TICKS = 100, DANCE_MAX = 8;

    /** 攻撃を回避で避けた(Epic Fight の ON_DODGE。剣舞)。5 秒以内にまた避けると続き、積みが増える。 */
    public static void onDodgeSuccess(ServerPlayer p) {
        if (special(p, "sword_dance") <= 0) return;
        State st = state(p);
        long now = p.serverLevel().getGameTime();
        st.danceStacks = now <= st.danceUntil ? Math.min(DANCE_MAX, st.danceStacks + 1) : 1;
        st.danceUntil = now + DANCE_TICKS;
    }

    /** 剣舞の今の積み(切れていれば 0)。 */
    public static int danceStacks(ServerPlayer p) {
        State st = STATES.get(p.getUUID());
        return st == null || p.serverLevel().getGameTime() > st.danceUntil ? 0 : st.danceStacks;
    }

    /** パリィした(Desarias.onParry から)。 */
    public static void onParry(ServerPlayer p, int n) {
        state(p).parryUntil = p.serverLevel().getGameTime() + PARRY_TICKS;
        count(p, "parry", n);
    }

    /** スキルを使った(Desarias.onSkill から)。 */
    public static void onSkill(ServerPlayer p) {
        if (lowMana(p)) count(p, "skill_lowmana", 1);
        // 魔力の反動: マナが空になると、しばらくマナ回復が何倍にも
        double empty = special(p, "empty_regen");
        long now = p.serverLevel().getGameTime();
        State st = state(p);
        if (empty > 0 && MagicData.getPlayerMagicData(p).getMana() < 1F && now - st.emptyAt >= EMPTY_COOLDOWN) {
            st.emptyAt = now;
            temp(p, AttributeRegistry.MANA_REGEN, EMPTY_REGEN_ID, empty - 1, EMPTY_TICKS);
        }
        if (p.getHealth() <= p.getMaxHealth() * LOW_SELF_HIT) count(p, "skill_lowhp", 1);
    }

    /** 作った(★3 の素材だけの時。Crafting から)。 */
    public static void onCraft(ServerPlayer p, boolean allStar3) {
        if (allStar3) count(p, "craft_star3", 1);
    }

    /**
     * 多重詠唱(依頼者の指示 2026-11-16): 付けていれば、1 回の威力を multicast の割合(6 割)にして 2 回出す(2 回目は MULTICAST_DELAY 後)。
     * 威力 = スキルの scale(攻撃・回復・場など)と、呪文のスキルの間だけ呪文の強さ。必殺技は対象外。出したら true(呼び手は普通の 1 回を出さない)。
     */
    public static boolean multicast(LivingEntity caster, com.mmmo.skill.SkillDef def, com.mmmo.combat.hit.HitGrade grade) {
        if (def.ultimate() || !(caster instanceof ServerPlayer p)) return false;
        double power = special(p, "multicast");
        if (power <= 0) return false;
        com.mmmo.skill.SkillDef weak = def.withScale((float) (def.scale() * power));
        castWeak(p, weak, grade, power);
        com.mmmo.core.Scheduler.later(p.serverLevel(), MULTICAST_DELAY, () -> {
            if (p.isAlive()) castWeak(p, weak, grade, power);
        });
        return true;
    }

    private static final ResourceLocation MULTICAST_SPELL_ID = Mmmo.id("multicast_spell");

    private static void castWeak(ServerPlayer p, com.mmmo.skill.SkillDef weak, com.mmmo.combat.hit.HitGrade grade, double power) {
        net.minecraft.world.entity.ai.attributes.AttributeInstance sp = p.getAttribute(AttributeRegistry.SPELL_POWER);
        if (sp != null) sp.addOrReplacePermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(MULTICAST_SPELL_ID, power - 1,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        try {
            com.mmmo.skill.SkillEffects.apply(p, weak, grade);
        } finally {
            if (sp != null) sp.removeModifier(MULTICAST_SPELL_ID);
        }
    }

    /** サブクエを終えた: その依頼に結んだレアのパッシブの書を渡す(覚えていても渡す。売れる)。 */
    public static void onQuest(ServerPlayer p, String quest) {
        for (Map.Entry<ResourceLocation, PassiveDef> e : DEFS.all().entrySet()) {
            if (!quest.equals(e.getValue().quest())) continue;
            net.minecraft.world.item.ItemStack book = PassiveBookItem.of(e.getKey().getPath());
            com.mmmo.house.Mail.give(p, book);
            p.sendSystemMessage(Component.translatable("mmmo.passive.quest_reward", Component.translatable(PassiveDef.nameKey(e.getKey().getPath()))));
        }
    }

    /**
     * 血の詠唱: マナが lack 足りない時に払う体力。払えない(付けていない・体力が足りない)時は -1。
     * 1 マナ = 最大体力の blood。体力が払う分以下なら使えない(自分では倒れない)。
     */
    public static float bloodHp(ServerPlayer p, float lack) {
        if (lack <= 0) return 0;
        double blood = special(p, "blood");
        if (blood <= 0) return -1;
        float hp = (float) (lack * blood * p.getMaxHealth());
        return p.getHealth() > hp ? hp : -1;
    }

    /** 一点集中: 使えるスキルの枠の数(0 = 制限なし)。 */
    public static int focusSlots(ServerPlayer p) {
        return (int) special(p, "focus");
    }

    /** 狂戦士: ガードできない(Epic Fight のガードを出させない)。 */
    @EventBusSubscriber(modid = Mmmo.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void onSetup(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) {
            event.enqueueWork(() -> {
                yesman.epicfight.api.event.EpicFightEventHooks.Player.CAST_SKILL.registerEvent(e -> {
                    if (e.getSkillContainer().getSlot() == yesman.epicfight.skill.SkillSlots.GUARD
                            && e.getPlayerPatch().getOriginal() instanceof ServerPlayer p && special(p, "no_guard") > 0) e.setSkillExecutable(false);
                });
                // 重槍兵: 怯まない(2026-11-17)
                yesman.epicfight.api.event.EpicFightEventHooks.Entity.APPLY_STUN.registerEvent(e -> {
                    if (com.mmmo.playerclass.JobTraits.noStun(e.getEntityPatch().getOriginal())) e.cancel();
                });
                // 剣舞: 回避で攻撃を避けた時
                yesman.epicfight.api.event.EpicFightEventHooks.Entity.ON_DODGE.registerEvent(e -> {
                    if (e.getEntityPatch().getOriginal() instanceof ServerPlayer p) onDodgeSuccess(p);
                });
            });
        }
    }

    // ---- きっかけで発動(依頼者の決定 2026-11-16)

    /** 倒した時: 死神の手(会心で倒すと待ち時間が全部終わる)・疾走の勢い(続けて倒すと速さ)。 */
    public static void onKillTriggers(ServerPlayer p, boolean crit) {
        State st = state(p);
        long now = p.serverLevel().getGameTime();
        double reset = special(p, "crit_kill_reset");
        if (reset > 0 && crit && now - st.critResetAt >= reset * 20) {
            st.critResetAt = now;
            com.mmmo.skill.SkillRunner.clearCooldowns(p);
            com.mmmo.skill.SkillRunner.sync(p);
        }
        st.streak = now - st.streakAt <= STREAK_TICKS ? st.streak + 1 : 1;
        st.streakAt = now;
        double speed = special(p, "streak_speed");
        if (speed > 0 && st.streak >= STREAK_KILLS) temp(p, net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, STREAK_SPEED_ID, speed, STREAK_SPEED_TICKS);
    }

    /** 回復のスキルで仲間(本人以外)を回復した: 癒し手の心得。 */
    public static void onHealAlly(ServerPlayer p) {
        double g = special(p, "heal_gauge");
        if (g > 0) com.mmmo.skill.SkillRunner.addGauge(p, (float) (com.mmmo.skill.SkillRunner.GAUGE_MAX * g));
        double m = special(p, "heal_mana");   // 癒し手の余裕
        if (m > 0) GearIds.addMana(p, p.getAttributeValue(AttributeRegistry.MAX_MANA) * m);
    }

    // ---- ジョブと相性のいい物(依頼者の指示 2026-11-17)

    /** 亡者か(本作の札 mmmo:undead。バニラの亡者も入る)。 */
    public static boolean undead(LivingEntity e) {
        return e.getType().is(UNDEAD);
    }

    /** 会心率の上乗せ: 鷹の目(15 マス以上)・獲物の弱み(印か状態異常)。Crit から。 */
    public static double critBonus(LivingEntity attacker, LivingEntity target) {
        if (!(attacker instanceof ServerPlayer p) || target == null) return 0;
        double b = 0;
        double far = special(p, "far_crit");
        if (far > 0 && p.distanceTo(target) >= FAR) b += far;
        double prey = special(p, "prey_crit");
        if (prey > 0 && (harmful(target) || target.getUUID().equals(com.mmmo.playerclass.JobTraits.mark(p)))) b += prey;
        b += com.mmmo.skillboard.Keystones.critBonus(p, com.mmmo.playerclass.Mastery.facing(p, target) < com.mmmo.playerclass.Mastery.BEHIND_DOT);   // 影の刃
        return b;
    }

    /** 会心倍率の上乗せ: 首狩の刃(強敵とボス)。Crit から。 */
    public static double critDamageBonus(LivingEntity attacker, LivingEntity target) {
        if (!(attacker instanceof ServerPlayer p) || target == null) return 0;
        MobRole r = role(target);
        return r == MobRole.ELITE || r == MobRole.BOSS ? special(p, "elite_crit_damage") : 0;
    }

    /** 守護者: 8 マス以内の仲間(本人以外)が付けていれば、受ける傷が減る(一番大きい 1 つ)。 */
    public static double guardianCut(ServerPlayer p) {
        double best = 0;
        for (ServerPlayer m : com.mmmo.party.Parties.online(p))
            if (m != p && m.isAlive() && m.distanceTo(p) <= PARTY_RANGE) best = Math.max(best, special(m, "guardian"));
        return best;
    }

    /** 慈愛: 回復の量の倍率。 */
    public static double healScale(LivingEntity caster) {
        return caster instanceof ServerPlayer p ? 1 + special(p, "heal_bonus") : 1;
    }

    /** 呪印: 状態異常の傷の倍率(最後に傷を与えたプレイヤーの)。 */
    public static float statusDamageScale(LivingEntity victim) {
        return victim.getLastHurtByMob() instanceof ServerPlayer p && p != victim ? (float) (1 + special(p, "status_damage")) : 1F;
    }

    /** 聖職者の誓い: 回復の量・バフの長さの倍率と、届く距離の倍率。 */
    public static double clericScale(LivingEntity caster) {
        return caster instanceof ServerPlayer p ? 1 + special(p, "cleric") : 1;
    }

    public static double clericRange(LivingEntity caster) {
        return caster instanceof ServerPlayer p && special(p, "cleric") > 0 ? 2 : 1;
    }

    /** 倒れた仲間を起こした: 救いの手(2 人とも無敵)。 */
    public static void onRevive(ServerPlayer by, ServerPlayer target) {
        double sec = special(by, "revive_guard");
        if (sec <= 0) return;
        long until = by.serverLevel().getGameTime() + (long) (sec * 20);
        INVULN.put(by.getUUID(), until);
        INVULN.put(target.getUUID(), until);
    }

    public static boolean invulnerable(ServerPlayer p) {
        Long until = INVULN.get(p.getUUID());
        return until != null && p.serverLevel().getGameTime() < until;
    }

    /** しばらくだけの能力値(同じ物を掛け直すと伸びる)。 */
    private static void temp(ServerPlayer p, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr, ResourceLocation id, double amount, int ticks) {
        net.minecraft.world.entity.ai.attributes.AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        inst.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(id, amount,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        State st = state(p);
        long until = p.serverLevel().getGameTime() + ticks;
        st.tempUntil.put(id, until);
        com.mmmo.core.Scheduler.later(p.serverLevel(), ticks, () -> {
            Long u = st.tempUntil.get(id);
            if (u != null && p.serverLevel().getGameTime() >= u) {
                st.tempUntil.remove(id);
                inst.removeModifier(id);
            }
        });
    }

    /** しばらくだけの能力値が掛かっているか(テストと確認用)。 */
    public static boolean tempOn(ServerPlayer p, String which) {
        ResourceLocation id = "streak_speed".equals(which) ? STREAK_SPEED_ID : EMPTY_REGEN_ID;
        var attr = "streak_speed".equals(which) ? net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED : AttributeRegistry.MANA_REGEN;
        net.minecraft.world.entity.ai.attributes.AttributeInstance inst = p.getAttribute(attr);
        return inst != null && inst.getModifier(id) != null;
    }

    /** 店の買値・売値の倍率。 */
    public static double buyScale(ServerPlayer p) {
        return Math.max(0, 1 - special(p, "shop_buy"));
    }

    public static double sellScale(ServerPlayer p) {
        return 1 + special(p, "shop_sell");
    }

    // ---- 隠れスキルの数

    public static void count(ServerPlayer p, String key, long n) {
        PassiveLog l = log(p).add(key, n);
        p.setData(ModAttachments.PASSIVES, l);
        for (Map.Entry<ResourceLocation, PassiveDef> e : DEFS.all().entrySet()) {
            PassiveDef d = e.getValue();
            String id = e.getKey().getPath();
            if (!PassiveDef.HIDDEN.equals(d.tier()) || !key.equals(d.counter()) || l.has(id) || l.count(key) < d.need()) continue;
            l = l.learn(id);
            p.setData(ModAttachments.PASSIVES, l);
            p.sendSystemMessage(Component.translatable("mmmo.passive.hidden_learned", Component.translatable(PassiveDef.nameKey(id))));
            sync(p);
        }
    }

    // ---- 同期

    public static void sync(ServerPlayer p) {
        if (p.connection == null) return;
        PassiveLog l = log(p);
        List<String> quirks = new ArrayList<>(com.mmmo.quirk.Quirks.log(p).learned());
        PacketDistributor.sendToPlayer(p, new PassivePayload(l.learned(), l.equipped(), List.copyOf(quirks), slots(p, PassiveDef.NORMAL)));
    }

    /** 開いていない通常の枠に付いている物を外す(開く前の版で 7・8 枠目に付けた物。後ろから)。外したら true。 */
    public static boolean trimToSlots(ServerPlayer p) {
        PassiveLog l = log(p);
        List<String> normal = l.equipped().stream().filter(x -> tierOf(x).equals(PassiveDef.NORMAL)).toList();
        int over = normal.size() - slots(p, PassiveDef.NORMAL);
        if (over <= 0) return false;
        for (int k = 0; k < over; k++) l = l.unequip(normal.get(normal.size() - 1 - k));
        p.setData(ModAttachments.PASSIVES, l);
        com.mmmo.playerclass.Progression.applyStats(p, false);
        return true;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            com.mmmo.quirk.Quirks.dropRemoved(p);   // 消した奇行スキル(不死身)を古い記録から外す(2026-12-08)
            trimToSlots(p);
            sync(p);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }

    /** 書の値段(通常は普通のスキルブック、レアは RARE_PRICE 倍)。 */
    public static long bookPrice(com.mmmo.core.balance.BaselineData d, String id, int level) {
        PassiveDef def = def(id);
        if (def == null) return -1;
        long base = com.mmmo.core.balance.Baseline.bookPrice(d, level);
        return PassiveDef.RARE.equals(def.tier()) ? Math.round(base * RARE_PRICE) : base;
    }

    /** 作った物に ★3 の素材だけを使ったか(テスト用にも)。 */
    public static boolean allStar3(@Nullable ResourceLocation main, int tier, @Nullable ResourceLocation second, int tier2) {
        return main != null && tier >= 3 && (second == null || tier2 >= 3);
    }

    static boolean crafted(ServerPlayer p) {
        return p.getMainHandItem().has(ModDataComponents.CRAFTED.get());
    }
}
