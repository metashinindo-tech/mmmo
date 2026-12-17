package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.CardStat;
import com.mmmo.desaria.DesariaStat;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearArmorItem;
import com.mmmo.loot.GearEvents;
import com.mmmo.loot.GearGen;
import java.util.List;
import net.minecraft.world.entity.EquipmentSlot;
import com.mmmo.skill.SkillRunner;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * クラス・レベル・経験値・振り分けの出し入れと、能力値への反映。数値は基準表(Baseline)・クラスの定義(ClassDef)・装備(loot/Gear)から式で出す。
 * 能力値は ID 付きの補正で付ける(保存しない補正。入った時・復活した時・値や装備が変わった時に付け直す)。
 * レベルアップで能力値は上がらない(依頼者の決定 2026-11-12)。伸びるのは装備と振り分け。
 * - 最大体力 = (素の体 + 装備の体力)× クラスの倍率
 * - 攻撃力   = (素手 + 武器の攻撃力)× (1 + 筋力)
 * - 最大マナ = (クラスのマナ + 装備のマナ)× (1 + 知力)(Iron's Spells の最大マナが正)
 * - 呪文の強さ(Iron's Spells)= (1 + 杖の呪文の強さ)× (1 + 知力)
 * ステータスの点 = 振り分け + 装備の追加効果。装備のレベルがプレイヤーより高い物は効かない。
 */
public final class Progression {

    public static final ResourceLocation HP_ID = Mmmo.id("rpg_max_health");
    /** 上級職の能力値の伸び方。 */
    public static final ResourceLocation JOB_ATTACK_ID = Mmmo.id("job_attack"), JOB_SPELL_ID = Mmmo.id("job_spell"), JOB_HP_ID = Mmmo.id("job_hp"),
            JOB_MANA_ID = Mmmo.id("job_mana"), JOB_CRIT_ID = Mmmo.id("job_crit"), JOB_CRIT_DAMAGE_ID = Mmmo.id("job_crit_damage"), JOB_REDUCE_ID = Mmmo.id("job_reduce"),
            JOB_EVADE_ID = Mmmo.id("job_evade"), JOB_SPEED_ID = Mmmo.id("job_speed"), JOB_MANA_REGEN_ID = Mmmo.id("job_mana_regen");
    /** パッシブの能力値の補正の ID(2026-11-16)。 */
    private static final ResourceLocation PASSIVE_ATTACK_ID = Mmmo.id("passive_attack"), PASSIVE_SPELL_ID = Mmmo.id("passive_spell"), PASSIVE_HP_ID = Mmmo.id("passive_hp"),
            PASSIVE_MANA_ID = Mmmo.id("passive_mana"), PASSIVE_CRIT_ID = Mmmo.id("passive_crit"), PASSIVE_CRIT_DAMAGE_ID = Mmmo.id("passive_crit_damage"),
            PASSIVE_REDUCE_ID = Mmmo.id("passive_reduce"), PASSIVE_EVADE_ID = Mmmo.id("passive_evade"), PASSIVE_SPEED_ID = Mmmo.id("passive_speed"),
            PASSIVE_MANA_REGEN_ID = Mmmo.id("passive_mana_regen");
    public static final ResourceLocation ATTACK_ID = Mmmo.id("rpg_attack");
    public static final ResourceLocation MANA_ID = Mmmo.id("rpg_max_mana");
    public static final ResourceLocation SPELL_POWER_ID = Mmmo.id("rpg_spell_power");
    public static final ResourceLocation CRIT_CHANCE_ID = Mmmo.id("rpg_crit_chance");
    public static final ResourceLocation DUAL_WIELD_ID = Mmmo.id("rpg_dual_wield");
    public static final ResourceLocation BLADE_THROW_ID = Mmmo.id("rpg_blade_throw");
    public static final ResourceLocation CRIT_DAMAGE_ID = Mmmo.id("rpg_crit_damage");
    // ステータス(振り分け)の補正
    public static final ResourceLocation STAT_ATTACK_ID = Mmmo.id("rpg_stat_attack");
    public static final ResourceLocation STAT_SPELL_ID = Mmmo.id("rpg_stat_spell");
    public static final ResourceLocation STAT_MANA_ID = Mmmo.id("rpg_stat_mana");
    public static final ResourceLocation STAT_CRIT_ID = Mmmo.id("rpg_stat_crit");
    public static final ResourceLocation STAT_REDUCE_ID = Mmmo.id("rpg_stat_reduce");
    public static final ResourceLocation STAT_EVADE_ID = Mmmo.id("rpg_stat_evade");
    // カードの補正(P2c)
    public static final ResourceLocation CARD_ATTACK_ID = Mmmo.id("rpg_card_attack");
    public static final ResourceLocation CARD_SPELL_ID = Mmmo.id("rpg_card_spell");
    public static final ResourceLocation CARD_HP_ID = Mmmo.id("rpg_card_hp");
    public static final ResourceLocation CARD_MANA_ID = Mmmo.id("rpg_card_mana");
    public static final ResourceLocation CARD_CRIT_ID = Mmmo.id("rpg_card_crit");
    public static final ResourceLocation CARD_CRIT_DAMAGE_ID = Mmmo.id("rpg_card_crit_damage");
    public static final ResourceLocation CARD_REDUCE_ID = Mmmo.id("rpg_card_reduce");
    public static final ResourceLocation CARD_EVADE_ID = Mmmo.id("rpg_card_evade");
    public static final ResourceLocation CARD_MANA_REGEN_ID = Mmmo.id("rpg_card_mana_regen");
    public static final ResourceLocation CARD_SPEED_ID = Mmmo.id("rpg_card_speed");
    // デザリアの補正(P2c)
    public static final ResourceLocation DESARIA_ATTACK_ID = Mmmo.id("rpg_desaria_attack");
    public static final ResourceLocation DESARIA_SPELL_ID = Mmmo.id("rpg_desaria_spell");
    public static final ResourceLocation DESARIA_HP_ID = Mmmo.id("rpg_desaria_hp");
    public static final ResourceLocation DESARIA_MANA_ID = Mmmo.id("rpg_desaria_mana");
    public static final ResourceLocation DESARIA_CRIT_ID = Mmmo.id("rpg_desaria_crit");
    public static final ResourceLocation DESARIA_CRIT_DAMAGE_ID = Mmmo.id("rpg_desaria_crit_damage");
    public static final ResourceLocation DESARIA_REDUCE_ID = Mmmo.id("rpg_desaria_reduce");
    public static final ResourceLocation DESARIA_EVADE_ID = Mmmo.id("rpg_desaria_evade");
    public static final ResourceLocation DESARIA_MANA_REGEN_ID = Mmmo.id("rpg_desaria_mana_regen");
    /** 魔法使いの固有のマナの回復(+20%。依頼者の決定 2026-11-17)。 */
    public static final ResourceLocation CLASS_MANA_REGEN_ID = Mmmo.id("rpg_class_mana_regen");
    public static final double MAGE_MANA_REGEN = 0.2;
    public static final ResourceLocation DESARIA_SPEED_ID = Mmmo.id("rpg_desaria_speed");
    public static final ResourceLocation GEAR_SPEED_ID = Mmmo.id("rpg_gear_speed");
    public static final ResourceLocation GEAR_ATTACK_SPEED_ID = Mmmo.id("rpg_gear_attack_speed");

    /** 死亡の後の衰弱の長さ(tick)。私の判断: 2 分。 */
    public static final int DEATH_FATIGUE_TICKS = 20 * 120;

    private Progression() {}

    public static PlayerRpg get(Player player) {
        return player.getData(ModAttachments.PLAYER_RPG);
    }

    /** 記録を入れ替え、能力値とクライアントへ反映する。 */
    public static void set(ServerPlayer player, PlayerRpg data) {
        player.setData(ModAttachments.PLAYER_RPG, data);
        applyStats(player, false);
        sync(player);
    }

    // ---- 純関数(テストから直接確かめる)

    /** 経験値を足した後の記録。必要量に届くたびにレベルが上がり、上限で止まる(上限では経験値は 0 のまま)。 */
    public static PlayerRpg gain(BaselineData d, PlayerRpg r, long amount) {
        int level = Baseline.clampLevel(d, r.level());
        long exp = r.exp() + Math.max(0L, amount);
        while (true) {
            long need = Baseline.expToNext(d, level);
            if (need <= 0) return r.with(level, 0L);
            if (exp < need) return r.with(level, exp);
            exp -= need;
            level++;
        }
    }

    /** 死亡の後の記録。次のレベルに必要な経験値の 1 割(基準表)を失う。レベルは下がらない。 */
    public static PlayerRpg afterDeath(BaselineData d, PlayerRpg r) {
        return r.with(r.level(), Math.max(0L, r.exp() - Baseline.deathExpLoss(d, r.level())));
    }

    /** 最大体力(gearHp は装備が足す量)。 */
    public static double maxHealth(BaselineData d, ClassDef c, double gearHp) {
        return (d.growth().bodyHp() + gearHp) * c.hpScale();
    }

    /** 最大マナ(知力を掛ける前。gearMana は装備が足す量)。 */
    public static double maxMana(ClassDef c, double gearMana) {
        return c.mana() + gearMana;
    }

    /** まだ振っていない点(レベルを下げた直後などで足りない時は負)。 */
    public static int unspent(BaselineData d, PlayerRpg r) {
        return Baseline.statPoints(d, r.level()) - r.spent();
    }

    /** ステータスへ amount 点を振った後の記録。点が足りない・amount が 1 より小さい時は元のまま。 */
    public static PlayerRpg allocated(BaselineData d, PlayerRpg r, Stat stat, int amount) {
        if (stat == null || amount < 1 || amount > unspent(d, r)) return r;
        return r.withStat(stat, amount);
    }

    /** ステータスの主の効果の量(points は振り分け + 装備の合計。積んだ点ほど効きが落ちる)。 */
    public static double statBonus(BaselineData d, Stat stat, double points) {
        return stat.rate(d.growth().stats()) * Baseline.statEffect(d, points, stat == Stat.DEFENSE ? Baseline.DEF_TAIL : 0.25);
    }

    /** 知力による最大マナの伸び。 */
    public static double manaBonus(BaselineData d, double intellect) {
        return d.growth().stats().intMana() * Baseline.statEffect(d, intellect);
    }

    // ---- 出し入れ

    /** 着けている装備の合計(レベルが足りない装備は効かない)。 */
    public static Gear.Totals gear(ServerPlayer player) {
        PlayerRpg r = get(player);
        java.util.Map<String, Integer> points = new java.util.HashMap<>();
        for (Stat s : Stat.values()) points.put(s.id(), s.ordinal() < r.stats().size() ? r.stats().get(s.ordinal()) : 0);
        // 権能「投資」で上げている間は、そのレベルまでの装備も効く(依頼者の指示 2026-11-19「つけられる」)
        int wearable = r.level() + Math.max(0, com.mmmo.desaria.BreakWishes.levelOffset(player));
        Gear.Totals t = Gear.totals(Baseline.data(), wearable, com.mmmo.party.LevelSync.levelOf(player), player.getMainHandItem(), GearEvents.worn(player), points);
        // 作った盾: 騎士だけ、レベルが足りれば最大体力(依頼者の決定 2026-11-17)
        ItemStack off = player.getOffhandItem();
        if (ClassDefs.KNIGHT.equals(r.classId()) && Gear.isShield(off) && Gear.data(off).level() <= r.level()) t.hp += Gear.shieldHp(Baseline.data(), off);
        return t;
    }

    /** 振り分けた点に掛ける同行補正の倍率(補正が無ければ 1)。 */
    public static double allocScale(ServerPlayer player) {
        return com.mmmo.party.LevelSync.statScale(Baseline.data(), get(player).level(), com.mmmo.party.LevelSync.levelOf(player));
    }

    /** そのステータスの点の合計(振り分け + 装備の追加効果)。 */
    public static double statTotal(ServerPlayer player, Stat stat) {
        return alloc(player, get(player), stat, allocScale(player)) + gear(player).stat(stat);
    }

    /** 振り分けた点の効く量(同行補正 k × デザリアの補正のランク × 点)。 */
    public static double alloc(ServerPlayer player, PlayerRpg r, Stat stat, double k) {
        return k * com.mmmo.desaria.Desarias.rankScale(player, stat) * r.stat(stat);
    }

    /** ステータスへ点を振る(合図 AllocateStatPayload とコマンドから)。振れたら true。 */
    public static boolean allocate(ServerPlayer player, Stat stat, int amount) {
        return allocate(player, stat, amount, false);
    }

    /** force = 残りの点を見ない(確認用のコマンド。依頼者の指示 2026-11-16)。 */
    public static boolean allocate(ServerPlayer player, Stat stat, int amount, boolean force) {
        PlayerRpg before = get(player);
        PlayerRpg after = force && stat != null && amount > 0 ? before.withStat(stat, amount) : allocated(Baseline.data(), before, stat, amount);
        if (after.equals(before)) return false;
        player.setData(ModAttachments.PLAYER_RPG, after);
        applyStats(player, false);
        sync(player);
        return true;
    }

    /** 振り分けを全部戻す。counted なら振り直しの回数に数える(町での振り直し。費用は呼ぶ側)。 */
    public static void resetStats(ServerPlayer player, boolean counted) {
        player.setData(ModAttachments.PLAYER_RPG, get(player).withoutStats(counted));
        applyStats(player, false);
        sync(player);
        com.mmmo.skillboard.SkillBoard.reconcile(player);   // スキルボードも空にし、強化石を返す(2026-12-06)
    }

    /** 経験値を足す。上がったレベルの数を返す。上がったら全回復して知らせる。 */
    public static int addExp(ServerPlayer player, long amount) {
        return addExp(player, amount, true);
    }

    /** meal = 食事の +5% をここで掛けるか(敵を倒した経験値は、ほかの補正と足し算でもう入れてある。2026-11-25)。 */
    public static int addExp(ServerPlayer player, long amount, boolean meal) {
        // 食事で健康なら +5%(craft/Meals)
        if (meal && amount > 0) amount = Math.round(amount * com.mmmo.craft.Meals.expScale(player));
        PlayerRpg before = get(player);
        PlayerRpg after = gain(Baseline.data(), before, amount);
        if (after.equals(before)) return 0;
        player.setData(ModAttachments.PLAYER_RPG, after);
        // デザリア: 願いを選んでからの経験値(孵化と形態の閾値)。能力値の付け直しの前に
        com.mmmo.desaria.Desarias.onExp(player, amount);
        int ups = after.level() - before.level();
        if (ups > 0) {
            applyStats(player, true);
            player.sendSystemMessage(Component.translatable("mmmo.level_up", after.level()));
        }
        sync(player);
        return ups;
    }

    /** レベルを直接決める(コマンド・テスト用)。経験値は 0 に戻す。 */
    public static void setLevel(ServerPlayer player, int level) {
        PlayerRpg r = get(player).with(Baseline.clampLevel(Baseline.data(), level), 0L);
        // レベルを下げて点が足りなくなったら、振り分けを戻す(回数には数えない)
        if (unspent(Baseline.data(), r) < 0) r = r.withoutStats(false);
        player.setData(ModAttachments.PLAYER_RPG, r);
        applyStats(player, true);
        sync(player);
        com.mmmo.skillboard.SkillBoard.reconcile(player);
    }

    /**
     * クラスを決める。初期の武器を持っていなければ渡す。無いクラスなら false。
     * 変えた時は体力とマナの上限が変わるので、全回復する。
     */
    public static boolean assignClass(ServerPlayer player, String classId) {
        if (!ClassDefs.exists(classId)) return false;
        player.setData(ModAttachments.PLAYER_RPG, get(player).withClass(classId));
        applyStats(player, true);
        Item weapon = BuiltInRegistries.ITEM.get(ClassDefs.of(classId).weapon());
        if (weapon != net.minecraft.world.item.Items.AIR && !player.getInventory().hasAnyMatching(s -> s.is(weapon))) {
            ItemStack stack = new ItemStack(weapon);
            if (!player.getInventory().add(stack)) player.drop(stack, false);
        }
        giveStarterArmor(player);
        giveOffhand(player);
        applyStats(player, true);
        sync(player);
        com.mmmo.skillboard.SkillBoard.ensure(player);   // スキルボードの出発点
        return true;
    }

    /** クラスの「利き手でない手の物」(騎士の盾)を、持っていなければ渡す(性能の無い物なので、無くした時も渡し直す)。渡したら true。 */
    public static boolean giveOffhand(ServerPlayer player) {
        Item item = ClassDefs.of(get(player).classId()).offhand().map(BuiltInRegistries.ITEM::get).orElse(net.minecraft.world.item.Items.AIR);
        // 前の盾 mmmo:shield(2026-11-13 にバニラの盾へ替えた)は手から外して捨てる
        if (player.getOffhandItem().is(com.mmmo.core.registry.ModItems.SHIELD.get())) player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
        if (item == net.minecraft.world.item.Items.AIR || player.getOffhandItem().is(item) || player.getInventory().hasAnyMatching(s -> s.is(item))) return false;
        ItemStack stack = new ItemStack(item);
        if (player.getOffhandItem().isEmpty()) player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, stack);
        else if (!player.getInventory().add(stack)) player.drop(stack, false);
        return true;
    }

    /** スキルブックの結果。 */
    public enum Learn { OK, UNKNOWN, KNOWN, LOCKED, CLASS_ONLY, JOB_ONLY }

    /** スキルブックのスキルを覚える。枠(固有スキルの後ろ)へすぐ入る。 */
    public static Learn learn(ServerPlayer player, String skillId) {
        if (skillId.isEmpty() || com.mmmo.skill.SkillDefs.of(skillId) == null) return Learn.UNKNOWN;
        PlayerRpg r = get(player);
        ClassDef c = ClassDefs.of(r.classId());
        if (r.learned().contains(skillId) || c.skills().contains(skillId)) return Learn.KNOWN;
        if (!com.mmmo.skill.SkillOwners.allowed(r.classId(), skillId)) return Learn.CLASS_ONLY;   // 召喚士だけのスキル(2026-11-24)
        if (!com.mmmo.skill.SkillOwners.allowedJob(r.job(), skillId)) return Learn.JOB_ONLY;   // 双剣士だけのスキル(2026-11-25)
        // 取得条件(前提のスキル・系統の数)。持っているスキル = クラス・上級職・覚えた物
        java.util.Set<String> known = new java.util.LinkedHashSet<>(c.skills());
        com.mmmo.playerclass.JobDef job = r.job().isEmpty() ? null : com.mmmo.playerclass.JobDefs.of(r.job());
        if (job != null) known.addAll(job.skills());
        known.addAll(r.learned());
        if (!com.mmmo.skill.SkillDefs.of(skillId).unlocked(known, com.mmmo.skill.SkillDefs::of)) return Learn.LOCKED;
        player.setData(ModAttachments.PLAYER_RPG, r.withLearned(skillId));
        sync(player);
        com.mmmo.skill.SkillRunner.sync(player);
        return Learn.OK;
    }

    /**
     * 上級職に就く(jobId が "" なら外す)。就けない時は理由を返し、何も変えない。
     * 条件(JobDef.problem): 基本職が合う・レベルが足りる・転職試練の依頼を終えている。
     */
    public static JobDef.Problem setJob(ServerPlayer player, String jobId) {
        return setJob(player, jobId, false);
    }

    /**
     * 上級職の基本職が変わった時(双剣士: 暗殺者 → 騎士。依頼者の指示 2026-11-20)、前のクラスのままの人を新しい基本職へ移す。移したら true。
     */
    public static boolean fixJobBase(ServerPlayer player) {
        PlayerRpg r = get(player);
        if (r.job().isEmpty() || !JobDefs.exists(r.job())) return false;
        JobDef job = JobDefs.of(r.job());
        if (job.fits(r.classId()) || JobDef.ANY_BASE.equals(job.base())) return false;
        if (!assignClass(player, job.base())) return false;
        player.setData(ModAttachments.PLAYER_RPG, get(player).withJob(r.job()));   // クラスを変えると上級職が消えるので戻す
        applyStats(player, false);
        sync(player);
        return true;
    }

    /** force = 条件を見ない(確認用のコマンド。依頼者の指示 2026-11-16)。基本職が違う時は、その上級職の基本職に変えてから就く。 */
    public static JobDef.Problem setJob(ServerPlayer player, String jobId, boolean force) {
        if (force && !jobId.isEmpty() && JobDefs.exists(jobId)) {
            JobDef job = JobDefs.of(jobId);
            if (!job.fits(get(player).classId()) && (JobDef.ANY_BASE.equals(job.base()) || !assignClass(player, job.base()))) return JobDef.Problem.WRONG_CLASS;
            player.setData(ModAttachments.PLAYER_RPG, get(player).withJob(jobId));
            applyStats(player, false);
            sync(player);
            return JobDef.Problem.NONE;
        }
        PlayerRpg r = get(player);
        if (!jobId.isEmpty()) {
            if (!JobDefs.exists(jobId)) return JobDef.Problem.UNKNOWN;
            JobDef job = JobDefs.of(jobId);
            boolean trialDone = job.trial().isEmpty() || com.mmmo.quest.QuestRunner.log(player).state(job.trial()) == com.mmmo.quest.QuestLog.DONE;
            JobDef.Problem problem = JobDef.problem(r, job, trialDone);
            if (problem != JobDef.Problem.NONE) return problem;
        }
        player.setData(ModAttachments.PLAYER_RPG, r.withJob(jobId));
        applyStats(player, false);
        sync(player);
        return JobDef.Problem.NONE;
    }

    /** 初期の防具を渡したかの印(死んでも残るプレイヤーの情報 PERSISTED_NBT_TAG の下)。 */
    public static final String STARTER_ARMOR = "mmmo_starter_armor";

    /**
     * 初期の防具(Lv1・ノーマル・個体差なしの 4 部位)を 1回だけ渡す。持っていない部位だけ渡し、枠が空なら着ける。
     * クラスを選んだ時と、P1 から続けているプレイヤー(クラスあり・印なし)が入った時。渡したら true。
     */
    public static boolean giveStarterArmor(ServerPlayer player) {
        net.minecraft.nbt.CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new net.minecraft.nbt.CompoundTag());
        net.minecraft.nbt.CompoundTag kept = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (kept.getBoolean(STARTER_ARMOR)) return false;
        kept.putBoolean(STARTER_ARMOR, true);
        for (GearArmorItem item : List.of(ModItems.HELM.get(), ModItems.ARMOR.get(), ModItems.GREAVES.get(), ModItems.BOOTS.get())) {
            EquipmentSlot slot = item.getEquipmentSlot();
            if (player.getItemBySlot(slot).is(item) || player.getInventory().hasAnyMatching(s -> s.is(item))) continue;
            ItemStack stack = GearGen.plain(item, 1);
            if (player.getItemBySlot(slot).isEmpty()) player.setItemSlot(slot, stack);
            else if (!player.getInventory().add(stack)) player.drop(stack, false);
        }
        return true;
    }

    /** 着けている装備(利き手の武器・防具・装飾品)の耐久を、基準表の量だけ減らす。減った装備の数を返す。 */
    public static int wearEquipped(ServerPlayer player) {
        int loss = Baseline.data().economy().durabilityLoss(), n = 0;
        if (Gear.slotOf(player.getMainHandItem()) == com.mmmo.core.balance.GearSlot.WEAPON && Gear.wear(player.getMainHandItem(), loss)) n++;
        for (ItemStack s : GearEvents.worn(player)) if (Gear.wear(s, loss)) n++;
        return n;
    }

    /** 死亡の罰(経験値)。失った量を返す。 */
    public static long applyDeathPenalty(ServerPlayer player) {
        PlayerRpg before = get(player);
        PlayerRpg after = afterDeath(Baseline.data(), before);
        player.setData(ModAttachments.PLAYER_RPG, after);
        return before.exp() - after.exp();
    }

    /**
     * 記録を能力値へ反映する。
     *
     * @param heal true なら体力を全回復する(レベルアップ・クラス変更)。false でも、新しく上限が付いて満タンだった時は満タンのままにする
     */
    public static void applyStats(ServerPlayer player, boolean heal) {
        BaselineData d = Baseline.data();
        PlayerRpg r = get(player);
        ClassDef c = ClassDefs.of(r.classId());
        AttributeInstance hp = player.getAttribute(Attributes.MAX_HEALTH);
        boolean wasFull = hp != null && player.getHealth() >= player.getMaxHealth() - 1.0E-3F;
        boolean first = hp != null && !hp.hasModifier(HP_ID);
        Gear.Totals gear = gear(player);
        // 同行補正: 振り分けた点を、補正後のレベルで持てる点の割合へ寄せる
        double k = allocScale(player);
        // 装備(武器の攻撃力は、アイテム自体の補正 = Lv1 の値に、残りを足す)
        if (hp != null) put(hp, HP_ID, maxHealth(d, c, gear.hp) - hp.getBaseValue(), AttributeModifier.Operation.ADD_VALUE);
        AttributeInstance attack = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack != null) put(attack, ATTACK_ID, gear.attackAdd, AttributeModifier.Operation.ADD_VALUE);
        AttributeInstance spellPower = player.getAttribute(AttributeRegistry.SPELL_POWER);
        if (spellPower != null) put(spellPower, SPELL_POWER_ID, gear.spell, AttributeModifier.Operation.ADD_VALUE);   // 杖の呪文の強さは土台(武器の攻撃力と同じ)。補正は ADD_MULTIPLIED_BASE で足し算(2026-11-25)
        AttributeInstance mana = player.getAttribute(AttributeRegistry.MAX_MANA);
        if (mana != null) put(mana, MANA_ID, maxMana(c, gear.mana) * (ClassDefs.SUMMONER.equals(r.classId()) ? com.mmmo.skill.summon.Summons.PASSIVE_MANA : 1F) - mana.getBaseValue(), AttributeModifier.Operation.ADD_VALUE);   // 召喚士のパッシブ(2026-11-23)
        putBase(player, ModAttributes.CRIT_CHANCE, CRIT_CHANCE_ID, c.critChance());
        putBase(player, ModAttributes.DUAL_WIELD, DUAL_WIELD_ID, JobTraits.DUAL_BLADE.equals(r.job()) ? 1 : 0);   // 双剣士だけ二刀流
        putBase(player, ModAttributes.BLADE_THROW, BLADE_THROW_ID, JobTraits.BLADE_THROWER.equals(r.job()) ? 1 : 0);   // 投刃士だけ通常攻撃で刃を投げる(2026-11-27)
        com.mmmo.skill.JobSkills.syncElement(player);   // 魔剣士だけ魔法の刃(2026-11-25)
        putBase(player, ModAttributes.CRIT_DAMAGE, CRIT_DAMAGE_ID, c.critDamage() + gear.critDamage);
        // ステータス(振り分け + 装備の追加効果)
        double intellect = alloc(player, r, Stat.INTELLECT, k) + gear.stat(Stat.INTELLECT);
        if (attack != null) put(attack, STAT_ATTACK_ID, statBonus(d, Stat.STRENGTH, alloc(player, r, Stat.STRENGTH, k) + gear.stat(Stat.STRENGTH)), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        if (spellPower != null) put(spellPower, STAT_SPELL_ID, statBonus(d, Stat.INTELLECT, intellect), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        if (mana != null) put(mana, STAT_MANA_ID, manaBonus(d, intellect), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        putAdd(player, ModAttributes.CRIT_CHANCE, STAT_CRIT_ID, statBonus(d, Stat.DEXTERITY, alloc(player, r, Stat.DEXTERITY, k) + gear.stat(Stat.DEXTERITY)));
        putAdd(player, ModAttributes.DAMAGE_REDUCTION, STAT_REDUCE_ID, statBonus(d, Stat.DEFENSE, alloc(player, r, Stat.DEFENSE, k) + gear.stat(Stat.DEFENSE)));
        putAdd(player, ModAttributes.EVASION, STAT_EVADE_ID, statBonus(d, Stat.AGILITY, alloc(player, r, Stat.AGILITY, k) + gear.stat(Stat.AGILITY)));
        // 属性: 能力値の点が結び付いた属性の傷を上げる(combat/element/Elements。2026-11-16)
        double[] pts = new double[Stat.values().length];
        for (Stat s : Stat.values()) pts[s.ordinal()] = alloc(player, r, s, k) + gear.stat(s);
        com.mmmo.combat.element.Elements.refresh(player, pts);
        // カード(P2c): 武器と防具のカードの効果の合計(割合)。回復量・クールタイム・役の固有効果は loot/Cards が持つ
        com.mmmo.loot.Cards.Active cards = com.mmmo.loot.Cards.refresh(player);
        if (attack != null) put(attack, CARD_ATTACK_ID, cards.stat(CardStat.ATTACK), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (spellPower != null) put(spellPower, CARD_SPELL_ID, cards.stat(CardStat.SPELL), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (hp != null) put(hp, CARD_HP_ID, cards.stat(CardStat.HP), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (mana != null) put(mana, CARD_MANA_ID, cards.stat(CardStat.MANA), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        putAdd(player, ModAttributes.CRIT_CHANCE, CARD_CRIT_ID, cards.stat(CardStat.CRIT_CHANCE));
        putAdd(player, ModAttributes.CRIT_DAMAGE, CARD_CRIT_DAMAGE_ID, cards.stat(CardStat.CRIT_DAMAGE));
        putAdd(player, ModAttributes.DAMAGE_REDUCTION, CARD_REDUCE_ID, cards.stat(CardStat.REDUCTION));
        putAdd(player, ModAttributes.EVASION, CARD_EVADE_ID, cards.stat(CardStat.EVASION));
        AttributeInstance manaRegen = player.getAttribute(AttributeRegistry.MANA_REGEN);
        if (manaRegen != null) put(manaRegen, CARD_MANA_REGEN_ID, cards.stat(CardStat.MANA_REGEN), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        // デザリア(P2c): 願いの成長 + 進化で選んだ効果。残りの種類(回復量・クールタイムなど)は desaria/Desarias が掛ける
        com.mmmo.desaria.Desarias.Active des = com.mmmo.desaria.Desarias.refresh(player);
        if (attack != null) put(attack, DESARIA_ATTACK_ID, des.stat(DesariaStat.ATTACK), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (spellPower != null) put(spellPower, DESARIA_SPELL_ID, des.stat(DesariaStat.SPELL), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (hp != null) put(hp, DESARIA_HP_ID, des.stat(DesariaStat.HP), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (mana != null) put(mana, DESARIA_MANA_ID, des.stat(DesariaStat.MANA), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        putAdd(player, ModAttributes.CRIT_CHANCE, DESARIA_CRIT_ID, des.stat(DesariaStat.CRIT_CHANCE));
        putAdd(player, ModAttributes.CRIT_DAMAGE, DESARIA_CRIT_DAMAGE_ID, des.stat(DesariaStat.CRIT_DAMAGE));
        putAdd(player, ModAttributes.DAMAGE_REDUCTION, DESARIA_REDUCE_ID, des.stat(DesariaStat.REDUCTION));
        putAdd(player, ModAttributes.EVASION, DESARIA_EVADE_ID, des.stat(DesariaStat.EVASION));
        if (manaRegen != null) put(manaRegen, DESARIA_MANA_REGEN_ID, des.stat(DesariaStat.MANA_REGEN), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (speed != null) put(speed, CARD_SPEED_ID, cards.stat(CardStat.SPEED), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (speed != null) put(speed, DESARIA_SPEED_ID, des.stat(DesariaStat.SPEED), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        // 装備の補正値(Wynncraft 式): 移動速度は能力値、残り(傷・回復・盗みなど)は loot/GearIds が持つ
        if (speed != null) put(speed, GEAR_SPEED_ID, Math.max(-0.9, gear.id(com.mmmo.loot.AffixType.WALK_SPEED)), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        var tier = player.getAttribute(com.mmmo.core.registry.ModAttributes.ATTACK_SPEED_TIER);
        if (tier != null) put(tier, GEAR_ATTACK_SPEED_ID, gear.id(com.mmmo.loot.AffixType.ATTACK_SPEED), AttributeModifier.Operation.ADD_VALUE);   // 端数の段も持つ(2026-11-15)
        // 上級職の能力値の伸び方(依頼者の決定 2026-11-14。JobDef.stats)
        JobDef job = r.job().isEmpty() ? JobDef.NONE : JobDefs.of(r.job());
        if (attack != null) put(attack, JOB_ATTACK_ID, job.stat(JobDef.STAT_ATTACK), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (spellPower != null) put(spellPower, JOB_SPELL_ID, job.stat(JobDef.STAT_SPELL), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (hp != null) put(hp, JOB_HP_ID, job.stat(JobDef.STAT_HP), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (mana != null) put(mana, JOB_MANA_ID, job.stat(JobDef.STAT_MANA), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        putAdd(player, ModAttributes.CRIT_CHANCE, JOB_CRIT_ID, job.stat(JobDef.STAT_CRIT_CHANCE));
        putAdd(player, ModAttributes.CRIT_DAMAGE, JOB_CRIT_DAMAGE_ID, job.stat(JobDef.STAT_CRIT_DAMAGE));
        putAdd(player, ModAttributes.DAMAGE_REDUCTION, JOB_REDUCE_ID, job.stat(JobDef.STAT_REDUCTION));
        putAdd(player, ModAttributes.EVASION, JOB_EVADE_ID, job.stat(JobDef.STAT_EVASION));
        if (speed != null) put(speed, JOB_SPEED_ID, job.stat(JobDef.STAT_SPEED), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (manaRegen != null) put(manaRegen, JOB_MANA_REGEN_ID, job.stat(JobDef.STAT_MANA_REGEN), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        // 魔法使いの固有: マナの回復 +20%(依頼者の決定 2026-11-17。上級職でも続く)
        if (manaRegen != null) put(manaRegen, CLASS_MANA_REGEN_ID, ClassDefs.MAGE.equals(r.classId()) ? MAGE_MANA_REGEN : 0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        // パッシブの能力値(職の能力値の伸びと同じ名前。2026-11-16)
        if (attack != null) put(attack, PASSIVE_ATTACK_ID, com.mmmo.passive.Passives.stat(player, JobDef.STAT_ATTACK), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (spellPower != null) put(spellPower, PASSIVE_SPELL_ID, com.mmmo.passive.Passives.stat(player, JobDef.STAT_SPELL), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (hp != null) put(hp, PASSIVE_HP_ID, com.mmmo.passive.Passives.stat(player, JobDef.STAT_HP), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (mana != null) put(mana, PASSIVE_MANA_ID, com.mmmo.passive.Passives.stat(player, JobDef.STAT_MANA), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        putAdd(player, ModAttributes.CRIT_CHANCE, PASSIVE_CRIT_ID, com.mmmo.passive.Passives.stat(player, JobDef.STAT_CRIT_CHANCE));
        putAdd(player, ModAttributes.CRIT_DAMAGE, PASSIVE_CRIT_DAMAGE_ID, com.mmmo.passive.Passives.stat(player, JobDef.STAT_CRIT_DAMAGE));
        putAdd(player, ModAttributes.DAMAGE_REDUCTION, PASSIVE_REDUCE_ID, com.mmmo.passive.Passives.stat(player, JobDef.STAT_REDUCTION));
        putAdd(player, ModAttributes.EVASION, PASSIVE_EVADE_ID, com.mmmo.passive.Passives.stat(player, JobDef.STAT_EVASION));
        if (speed != null) put(speed, PASSIVE_SPEED_ID, com.mmmo.passive.Passives.stat(player, JobDef.STAT_SPEED), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (manaRegen != null) put(manaRegen, PASSIVE_MANA_REGEN_ID, com.mmmo.passive.Passives.stat(player, JobDef.STAT_MANA_REGEN), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        com.mmmo.passive.Passives.addAffixes(player, gear);
        com.mmmo.loot.GearIds.refresh(player, gear);
        if (heal || (first && wasFull) || player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    /** 能力値を「基本値 + 補正 = want」にする。 */
    private static void putBase(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, double want) {
        AttributeInstance inst = player.getAttribute(attribute);
        if (inst != null) put(inst, id, want - inst.getBaseValue(), AttributeModifier.Operation.ADD_VALUE);
    }

    /** 能力値へ足す補正を付ける。 */
    private static void putAdd(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, double amount) {
        AttributeInstance inst = player.getAttribute(attribute);
        if (inst != null) put(inst, id, amount, AttributeModifier.Operation.ADD_VALUE);
    }

    private static void put(AttributeInstance inst, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        AttributeModifier old = inst.getModifier(id);
        if (old != null && old.amount() == amount && old.operation() == op) return;
        inst.addOrUpdateTransientModifier(new AttributeModifier(id, amount, op));
    }

    /** 本人のクライアントへ送る(HUD と画面用)。 */
    public static void sync(ServerPlayer player) {
        if (player.connection == null) return;
        PlayerRpg r = get(player);
        BaselineData d = Baseline.data();
        Gear.Totals gear = gear(player);
        double k = allocScale(player);
        double intellect = alloc(player, r, Stat.INTELLECT, k) + gear.stat(Stat.INTELLECT);
        // PlayerRpgPayload.StatEffect の並び
        java.util.List<Float> effects = java.util.List.of(
                (float) statBonus(d, Stat.STRENGTH, alloc(player, r, Stat.STRENGTH, k) + gear.stat(Stat.STRENGTH)),
                (float) statBonus(d, Stat.INTELLECT, intellect),
                (float) manaBonus(d, intellect),
                (float) statBonus(d, Stat.DEXTERITY, alloc(player, r, Stat.DEXTERITY, k) + gear.stat(Stat.DEXTERITY)),
                (float) statBonus(d, Stat.DEFENSE, alloc(player, r, Stat.DEFENSE, k) + gear.stat(Stat.DEFENSE)),
                (float) statBonus(d, Stat.AGILITY, alloc(player, r, Stat.AGILITY, k) + gear.stat(Stat.AGILITY)));
        PacketDistributor.sendToPlayer(player, new PlayerRpgPayload(r.classId(), r.job(), r.level(), com.mmmo.party.LevelSync.levelOf(player), r.exp(), Baseline.expToNext(r.level()), r.stats(),
                Math.max(0, unspent(d, r) - com.mmmo.skillboard.SkillBoard.log(player).points()), effects));   // 魂石のマスに払った点を引く(2026-12-08)
        SkillRunner.sync(player);
        com.mmmo.skill.SkillLoadout.sync(player);
        com.mmmo.economy.Money.sync(player);
        com.mmmo.desaria.Desarias.sync(player);
    }
}
