package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.combat.motion.MotionTiming;
import com.mmmo.combat.motion.Motions;
import com.mmmo.core.Scheduler;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.damage.SpellDamageSource;
import io.redspace.ironsspellbooks.network.SyncManaPacket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import yesman.epicfight.registry.entries.EpicFightSkillDataKeys;
import yesman.epicfight.registry.entries.EpicFightSkills;
import yesman.epicfight.skill.SkillContainer;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/**
 * スキルと必殺技の使用(判定は全部サーバー)。枠は JobDef.skills(4 つ。固有スキルと覚えたスキルを付け外しで入れる)と ultimate。
 * 流れ: 合図 → 使えるか(クラス・武器・動ける状態・クールタイム・マナ / ゲージ)→ 消費 → 動きを再生 → 動きの「当たりの始まり」で効果(SkillEffects)。
 * Epic Fight の体が無い相手と、tick されない FakePlayer(テスト用)は、動きの表の時刻に予約表で効果を出す。
 * 必殺ゲージ: 傷を与える・受ける・パリィで溜まる。必殺技の傷では溜まらない。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class SkillRunner {

    /** 枠の数(スキル 4 + 必殺技 1)。 */
    public static final int SLOTS = 5;
    /** 待ちの短縮の合計の上限(カード・デザリア・パッシブ・超加速・武具型の宿りを足した物。依頼者の決定 2026-11-25)。 */
    public static final double COOLDOWN_CUT_MAX = 0.6;
    public static final int ULTIMATE_SLOT = 4;
    /** スキル 1 の枠: 必殺のゲージが満ちると、ジョブの必殺技に変わる(依頼者の決定 2026-11-18。必殺の枠 = Q はデザリア専用)。 */
    public static final int JOB_ULTIMATE_SLOT = 0;
    /** 必殺ゲージの最大。 */
    public static final float GAUGE_MAX = 100F;
    /** 必殺ゲージの増え方(私の判断。満タンまで、当てて 30 回ほど)。 */
    public static final float GAUGE_PER_HIT = 3F, GAUGE_PER_HURT = 4F, GAUGE_PER_PARRY = 12F;
    /** 効果を待つ記録の期限(動きの長さ + この tick)。怯みで動きが途切れた記録を捨てる。 */
    private static final int PENDING_GRACE = 20;

    /** 後ろへ跳ぶスキル(lunge が負)の上向きの速さ(私の判断の初期値: 約 0.5 秒の滞空)。 */
    public static final double BACK_HOP_UP = 0.45;
    /** 跳躍撃ちの跳び上がる速さ(約 0.45 秒で頂点・高さ約 3 ブロック。私の判断の初期値)。 */
    public static final double LEAP_SHOT_UP = 0.75;

    public enum Result { OK, NO_CLASS, NO_SKILL, WRONG_WEAPON, BUSY, COOLDOWN, NO_MANA, NO_GAUGE, NO_TARGET, NO_ULTIMATE, CONDITION, NO_ARMS, MOUNTED, NO_ARROWS }

    /** 効果を待つ記録。 */
    private record Pending(SkillDef def, MotionTiming timing, long expires, Vec3 from) {}

    private static final Map<LivingEntity, Pending> PENDING = new WeakHashMap<>();
    /** クールタイムの終わる時刻(gameTime)。プレイヤーごと・枠ごと。保存しない(サーバーが止まると消える)。 */
    private static final Map<UUID, long[]> COOLDOWN_END = new HashMap<>();
    private static final Map<UUID, int[]> COOLDOWN_TOTAL = new HashMap<>();

    // ---- 溜めのあるスキル(狩人の罠。依頼者の決定 2026-11-25: 待ちごとに 1 つ溜まり最大 3、溜まっていれば続けて使える。マナは 1 回ごと)

    /** 溜めのあるスキルと溜まる最大の数。 */
    public static final Map<String, Integer> CHARGED = Map.of("hunter_trap", 3, "hunter_blast", 3);
    /** 溜まっている時に続けて使う間(tick)。 */
    public static final int CHARGE_GAP = 10;

    private static final class Charge {
        int n = -1;
        long refillAt;
        int cd;
    }

    private static final Map<UUID, Map<String, Charge>> CHARGES = new HashMap<>();

    private static Charge charge(ServerPlayer p, String id, int max) {
        Charge c = CHARGES.computeIfAbsent(p.getUUID(), k -> new HashMap<>()).computeIfAbsent(id, k -> new Charge());
        if (c.n < 0) c.n = max;
        long now = p.serverLevel().getGameTime();
        while (c.n < max && c.cd > 0 && now >= c.refillAt) {
            c.n++;
            c.refillAt += c.cd;
        }
        return c;
    }

    /** 溜まっている数(溜めの無いスキルは −1)。 */
    public static int charges(ServerPlayer p, String id) {
        Integer max = CHARGED.get(id);
        return max == null ? -1 : charge(p, id, max).n;
    }

    /** 1 つ使う。次に使えるまでの待ち(tick)を返す: 残っていれば CHARGE_GAP、無ければ次が溜まるまで。cd = 1 つ溜まる長さ。 */
    public static int useCharge(ServerPlayer p, String id, int cd) {
        int max = CHARGED.get(id);
        Charge c = charge(p, id, max);
        long now = p.serverLevel().getGameTime();
        if (c.n >= max) c.refillAt = now + cd;
        c.cd = cd;
        c.n = Math.max(0, c.n - 1);
        return c.n > 0 ? CHARGE_GAP : (int) Math.max(CHARGE_GAP, c.refillAt - now);
    }
    /** 直前に見たパリィの回数(Epic Fight のパリィの動きの数え)。 */
    private static final Map<UUID, Integer> PARRY_SEEN = new HashMap<>();

    private SkillRunner() {}

    // ---- 枠

    /** 枠のスキルの ID。無ければ ""。 */
    public static String skillIdAt(PlayerRpg rpg, int slot) {
        ClassDef c = ClassDefs.of(rpg.classId());
        com.mmmo.playerclass.JobDef job = com.mmmo.playerclass.JobDefs.of(rpg.job());
        if (slot == ULTIMATE_SLOT) return com.mmmo.playerclass.JobDef.ultimate(c, job);
        java.util.List<String> skills = com.mmmo.playerclass.JobDef.skills(c, job, rpg.equipped(), rpg.learned());
        return slot >= 0 && slot < skills.size() ? skills.get(slot) : "";
    }

    /**
     * そのプレイヤーの枠のスキルの ID(無ければ "")。必殺技の枠はデザリアの必殺スキル(第 4 形態から。クラスの必殺技は使わない: 依頼者の決定 2026-11-13)。
     */
    public static String slotSkill(ServerPlayer player, PlayerRpg rpg, int slot) {
        // デザリアを止めている間(依頼者の決定 2026-12-08「必殺を B に変更」): 必殺の枠(B)は職の奥義。スキル 1 の枠は変わらない
        if (!com.mmmo.desaria.Desarias.on(player)) return skillIdAt(rpg, slot);
        if (slot == ULTIMATE_SLOT) return com.mmmo.desaria.Desarias.ultimate(player);
        if (slot == JOB_ULTIMATE_SLOT && gauge(player) >= GAUGE_MAX) {
            String ult = skillIdAt(rpg, ULTIMATE_SLOT);
            if (!ult.isEmpty() && SkillDefs.of(ult) != null) return ult;
        }
        return skillIdAt(rpg, slot);
    }

    /** スキルの「使える時」の条件(SkillDef.Extra.only)を満たすか。 */
    public static boolean conditionMet(ServerPlayer player, SkillDef def) {
        return switch (def.extra().only()) {
            case SkillDef.Extra.ONLY_LOW_HP -> com.mmmo.desaria.Desarias.lowHp(com.mmmo.core.balance.Baseline.data(), player.getHealth(), player.getMaxHealth());
            case SkillDef.Extra.ONLY_FULL_HP -> com.mmmo.desaria.Desarias.fullHp(com.mmmo.core.balance.Baseline.data(), player.getHealth(), player.getMaxHealth());
            case SkillDef.Extra.ONLY_NIGHT -> player.level().isNight();
            default -> true;
        };
    }

    /** クラスの武器のタグ(mmmo:class_weapon/&lt;クラス&gt;)。 */
    public static TagKey<Item> classWeaponTag(String classId) {
        return TagKey.create(Registries.ITEM, Mmmo.id("class_weapon/" + classId));
    }

    // ---- 使う

    public static Result use(ServerPlayer player, int slot) {
        PlayerRpg rpg = Progression.get(player);
        // 馬の上では戦えない(移動専用。依頼者の決定 2026-11-15)
        if (com.mmmo.mount.Mounts.riding(player)) return Result.MOUNTED;
        if (!rpg.hasClass()) return Result.NO_CLASS;
        if (slot < 0 || slot >= SLOTS) return Result.NO_SKILL;
        // 一点集中(代償スキル): 枠 1〜N だけ使える
        int focus = com.mmmo.passive.Passives.focusSlots(player);
        if (focus > 0 && slot >= focus && slot < ULTIMATE_SLOT) return Result.CONDITION;
        // 変身型デザリア: 変身の間、枠 1〜4 は獣の技
        if (slot < ULTIMATE_SLOT && com.mmmo.desaria.morph.Morphs.active(player)) {
            // 獣化(スキルボードの獣の血。2026-12-08): 獣化の枠 = 解く。ほかの枠は前から順に獣の技(獣化の枠の分を詰める)
            int beastSlot = -1;
            for (int i = 0; i < ULTIMATE_SLOT; i++) if (com.mmmo.skillboard.Keystones.BEAST_SKILL.equals(skillIdAt(rpg, i))) beastSlot = i;
            if (com.mmmo.desaria.morph.Morphs.skillActive(player) && slot == beastSlot) {
                com.mmmo.desaria.morph.Morphs.clear(player);
                return Result.OK;
            }
            return com.mmmo.desaria.morph.Morphs.move(player, beastSlot >= 0 && slot > beastSlot ? slot - 1 : slot);
        }
        // デザリアの最後の形態: 必殺の枠は最終スキル
        if (slot == ULTIMATE_SLOT && com.mmmo.desaria.FinalSkill.has(player)) return com.mmmo.desaria.FinalSkill.use(player);
        String id = slotSkill(player, rpg, slot);
        if (slot == ULTIMATE_SLOT && id.isEmpty()) return Result.NO_ULTIMATE;
        SkillDef def = com.mmmo.skillboard.UniqueLines.apply(player, id, SkillDefs.of(id));   // スキルボードの固有の筋(2026-12-07)
        MotionTiming timing = def != null ? MotionTiming.get(def.motion()) : null;
        if (def == null || timing == null) return Result.NO_SKILL;
        if (!player.getMainHandItem().is(classWeaponTag(rpg.classId()))) return Result.WRONG_WEAPON;
        if (com.mmmo.combat.shot.Arrows.BOW_ONLY.contains(id) && !com.mmmo.combat.shot.MagicBolt.isBow(player)) return Result.WRONG_WEAPON;   // 弓専用(2026-11-20)
        // 弓の矢: 撃つ本数だけ持っていないと使えない(依頼者の決定 2026-11-20)
        int arrows = com.mmmo.combat.shot.Arrows.need(player, id, def, MotionTiming.hits(def.motion()).length);
        if (!com.mmmo.combat.shot.Arrows.has(player, arrows)) {
            com.mmmo.combat.shot.Arrows.warn(player);
            return Result.NO_ARROWS;
        }
        if (!SkillOwners.allowed(Progression.get(player).classId(), id)) return Result.CONDITION;   // 召喚士だけのスキル(2026-11-24)
        if (!SkillOwners.allowedJob(Progression.get(player).job(), id)) return Result.CONDITION;   // 双剣士だけのスキル(2026-11-25)
        if (!conditionMet(player, def) || !Flaws.ready(player, def, id)) return Result.CONDITION;
        if (!player.isAlive() || player.isSpectator() || player.hasEffect(ModEffects.STUN) || com.mmmo.party.Downed.is(player) || isBusy(player)) return Result.BUSY;
        if (RareSkills.devouring(player)) return Result.BUSY;   // 悪食の盾(レアスキル)の間は攻撃できない
        long now = player.serverLevel().getGameTime();
        // 召喚士: 呼んだ物が出ている時の呼ぶスキルは、見ている先の敵へ狙いを変える(待ち中でも。マナもクールタイムも使わない。2026-11-23)
        if (com.mmmo.skill.summon.Summons.EFFECT.equals(def.effect()) && com.mmmo.skill.summon.Summons.retarget(player, def)) return Result.OK;
        if (com.mmmo.skill.puppet.Puppets.EFFECT.equals(def.effect()) && com.mmmo.skill.puppet.Puppets.retarget(player, def)) return Result.OK;   // 傀儡子も同じ(2026-11-23)
        if (JobSkills.EFFECT.equals(def.effect()) && JobSkills.armUp(player, def)) return Result.OK;   // 魔装士: 魔装の間の魔装化は段を上げる(クールタイムを見ない。2026-12-08)
        if (!def.ultimate() && cooldownLeft(player, slot) > 0) return Result.COOLDOWN;   // スキル 1 が必殺技に変わっている時は待ちを見ない
        // 蘇生は、相手(近くの戦闘不能の仲間)が居る時だけ使える(居なければマナもクールタイムも使わない)
        if (SkillDef.REVIVE.equals(def.effect()) && com.mmmo.party.Downed.target(player, def.radius()) == null) return Result.NO_TARGET;
        // 傀儡子: 傀儡が残っている間は出し直せない・切替は傀儡が居る時だけ(使えない時はマナもクールタイムも使わない)
        if (com.mmmo.skill.puppet.Puppets.EFFECT.equals(def.effect())) {
            Result no = com.mmmo.skill.puppet.Puppets.check(player, def);
            if (no != null) return no;
        }
        // 召喚士・死霊術師: 一斉突撃・爆ぜは呼んだ物が居る時だけ、亡骸起こしは亡骸がある時だけ(2026-11-22)
        if (com.mmmo.skill.summon.Summons.EFFECT.equals(def.effect()) || com.mmmo.skill.summon.Necromancy.EFFECT.equals(def.effect())) {
            Result no = com.mmmo.skill.summon.Summons.EFFECT.equals(def.effect()) ? com.mmmo.skill.summon.Summons.check(player, def) : com.mmmo.skill.summon.Necromancy.check(player, def);
            if (no != null) return no;
        }
        // 職のスキル: 聖別は戦闘不能の仲間が居る時だけ(2026-11-27)
        if (JobSkills.EFFECT.equals(def.effect())) {
            Result no = JobSkills.check(player, def);
            if (no != null) return no;
        }
        MagicData magic = MagicData.getPlayerMagicData(player);
        if (def.ultimate()) {
            if (gauge(player) < GAUGE_MAX) return Result.NO_GAUGE;
            setGauge(player, 0F);
            com.mmmo.loot.Cards.onUltimate(player);
        } else {
            // 装備の補正値: 枠ごとのマナの消費(Wynncraft 式。必殺の枠は数えない)
            // 減らす量は足し合わせ、合計 GearIds.SPELL_COST_CUT_MAX まで(依頼者の決定 2026-11-25)
            float cost = com.mmmo.loot.GearIds.spellCost(player, slot, def.mana(),
                    com.mmmo.passive.Passives.special(player, "skill_mana")   // 器用貧乏(パッシブ)
                    + (com.mmmo.desaria.Desarias.armsBoon(player) ? 1 - com.mmmo.desaria.Desarias.ARMS_SKILL_SCALE : 0));   // 武具型のデザリアが宿っている間
            // 血の詠唱(代償スキル): 足りない分を体力で払う
            // 大魔導: マナが満タンの時の最初のスキルは 1.5 倍(払う前に見る)
            com.mmmo.playerclass.JobTraits.beforeSkill(player, magic.getMana() >= player.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA) - 0.5);
            // 血の契約(スキルボード): マナの代わりに体力を払う(マナの最大に対する割合を体力の最大に掛ける)
            float pact = com.mmmo.skillboard.Keystones.bloodCost(player, cost, player.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA));
            if (pact < 0) return Result.NO_MANA;
            if (pact > 0) {
                player.setHealth(player.getHealth() - pact);
                cost = 0;
            }
            float blood = com.mmmo.passive.Passives.bloodHp(player, cost - magic.getMana());
            if (blood < 0) blood = JobSkills.pactHp(player, cost - magic.getMana());   // 魔剣士の血魔の契り: 足りない分を体力で払う(2026-11-28)
            if (blood < 0) return Result.NO_MANA;
            if (blood > 0) player.setHealth(player.getHealth() - blood);
            if (cost > 0) {
                magic.setMana(Math.max(0, magic.getMana() - cost) + cost * (float) Math.min(1, com.mmmo.passive.Passives.special(player, "skill_refund")));   // 魔力還流(パッシブ): 払った後に戻る
                if (player.connection != null) PacketDistributor.sendToPlayer(player, new SyncManaPacket(magic));
            }
            // カード(P2c): クールタイムの短縮と、フルハウスの「確率でクールタイムなし」
            // 短縮は足し合わせ、合計 COOLDOWN_CUT_MAX まで(依頼者の決定 2026-11-25)。待ちが無くなる物(フルハウスの確率・重槍兵の必殺)は決まり
            double cut = com.mmmo.loot.Cards.cooldownCut(player)   // カード
                    + com.mmmo.desaria.Desarias.cooldownCut(player)   // デザリア
                    + com.mmmo.passive.Passives.special(player, "cooldown")   // 早詠み(パッシブ)
                    + (1 - RareSkills.cooldownScale(player))   // 超加速(レアスキル)
                    + com.mmmo.world.ruins.BoonEffects.cooldownCut(player)   // 遺跡の主の加護
                    + (com.mmmo.desaria.Desarias.armsBoon(player) ? 1 - com.mmmo.desaria.Desarias.ARMS_SKILL_SCALE : 0);   // 武具型のデザリアが宿っている間
            int cooldown = com.mmmo.loot.Cards.freeCooldown(player) ? 0 : (int) Math.round(def.cooldown() * (1 - Math.min(COOLDOWN_CUT_MAX, cut))
                    * com.mmmo.playerclass.JobTraits.cooldownScale(player, id));   // 重槍兵の必殺: 突進と貫きの待ちが無い
            if (CHARGED.containsKey(id)) cooldown = useCharge(player, id, cooldown);   // 溜めのあるスキル(狩人の罠)
            COOLDOWN_END.computeIfAbsent(player.getUUID(), k -> new long[SLOTS])[slot] = now + cooldown;
            COOLDOWN_TOTAL.computeIfAbsent(player.getUUID(), k -> new int[SLOTS])[slot] = cooldown;
        }
        // 欠点(Flaws): 払う物を払い、その時の倍率を掛ける
        def = Flaws.pay(player, def, id);
        // 専用スキル: ほかのクラス・上級職が使うと威力と効果が半分(SkillOwners)
        def = SkillOwners.apply(player, def, id);
        // 欠点: 体力を払う(1 より減らさない)
        if (def.extra().hpCost() > 0F) player.setHealth(Math.max(1F, player.getHealth() - player.getMaxHealth() * def.extra().hpCost()));
        if (com.mmmo.combat.shot.Arrows.SKY_SHOT.contains(id)) com.mmmo.combat.shot.Arrows.take(player, 1);   // 空へ射上げる 1 本
        start(player, def);
        com.mmmo.desaria.Desarias.onSkill(player, def.ultimate());
        if (!def.ultimate()) com.mmmo.playerclass.JobTraits.onSkill(player);
        com.mmmo.playerclass.ClassTraits.onSkill(player);   // 魔導士: マナの回復 2 倍
        sync(player);
        return Result.OK;
    }

    /** 使う(判定なし)。動きを再生し、当たりの始まりに効果を出す。テストではモブにも使う。 */
    public static void start(LivingEntity caster, SkillDef def) {
        MotionTiming timing = MotionTiming.get(def.motion());
        if (timing == null || !(caster.level() instanceof ServerLevel level)) return;
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(caster, LivingEntityPatch.class);
        if ("leap_shot".equals(def.spell())) {
            // 跳躍撃ち: 真上へ跳ぶ(2026-11-20)
            Vec3 v = caster.getDeltaMovement();
            caster.setDeltaMovement(v.x * 0.5, LEAP_SHOT_UP, v.z * 0.5);
            caster.hurtMarked = true;
        }
        if (def.lunge() > 0) {
            Vec3 f = SkillEffects.facing(caster).scale(def.lunge());
            caster.setDeltaMovement(caster.getDeltaMovement().add(f.x, 0.05, f.z));
            caster.hurtMarked = true;
        } else if (def.lunge() < 0) {
            // 後ろへ跳ぶ(弓のステップ撃ち・宙返り撃ち。2026-11-20)
            Vec3 f = SkillEffects.facing(caster).scale(def.lunge());
            caster.setDeltaMovement(f.x, BACK_HOP_UP, f.z);
            caster.hurtMarked = true;
        }
        long expires = level.getGameTime() + timing.totalTicks() + PENDING_GRACE;
        Pending p = new Pending(def, timing, expires, caster.position());   // 踏み込みの始まり(通った線の敵にも当てる。2026-11-24)
        PENDING.put(caster, p);
        // スキルごとの演出は動きの始まりから(構えの光。2026-11-20)
        boolean waits = SkillDef.REVIVE.equals(def.effect()) || CHARGE_WAIT.contains(def.spell());
        boolean instant = noMotion(caster) && !waits;
        com.mmmo.skill.fx.SkillFx.prelude(level, caster, def, instant ? 0 : timing.hitStartTick());
        if (noMotion(caster)) {
            // 杖を持っている時は動きなしで、すぐに出す(依頼者の指示 2026-11-13)。蘇生と、溜めが中身のスキル(CHARGE_WAIT)は構えの時間を待つ
            if (waits) Scheduler.later(level, timing.hitStartTick(), () -> {
                if (caster.isAlive() && PENDING.get(caster) == p) release(caster);
            });
            else release(caster);
        } else if (patch != null && !(caster instanceof FakePlayer) && Motions.get(def.motion()) != null) {
            patch.playAnimationSynchronized(Motions.get(def.motion()), 0F);
        } else {
            Scheduler.later(level, timing.hitStartTick(), () -> {
                if (caster.isAlive() && PENDING.get(caster) == p) release(caster);
            });
        }
    }

    /** 杖を持っていても(動きを出さなくても)当たりの時刻まで待って出すスキル(溜めが中身の物)。
     *  魔力の全放出(7 秒溜め): 依頼者の指摘 2026-12-10「溜めスキルにため時間が反映されてない」(杖ではすぐに出ていた)。 */
    public static final java.util.Set<String> CHARGE_WAIT = java.util.Set.of("mana_release");

    /** スキルの動きを出さない(杖を持っている)か。 */
    public static boolean noMotion(LivingEntity caster) {
        return com.mmmo.combat.weapon.WeaponItem.is(caster.getMainHandItem(), com.mmmo.combat.weapon.WeaponItem.Kind.STAFF);
    }

    /** 効果を待っているか(テスト用)。 */
    public static boolean pending(LivingEntity caster) {
        return PENDING.containsKey(caster);
    }

    /** 動きの「当たりの始まり」に呼ばれる(MmmoSkillAnimation)。待っている効果があれば1回だけ出す。 */
    public static void release(LivingEntity caster) {
        Pending p = PENDING.remove(caster);
        if (p == null || caster.level().getGameTime() > p.expires()) return;
        // 多重詠唱(レアのパッシブ): 威力 6 割で 2 回(マナと待ち時間は 1 回分。2026-11-16)
        // 踏み込むスキルは、踏み込みの始まりから今の所までの線の上の敵にも当てる(依頼者の指示 2026-11-24)
        SkillEffects.pathFrom = p.def().lunge() > 0 ? p.from() : null;
        try {
            if (!com.mmmo.passive.Passives.multicast(caster, p.def(), p.timing().grade())) SkillEffects.apply(caster, p.def(), p.timing().grade());
        } finally {
            SkillEffects.pathFrom = null;
        }
    }

    /** スキルの効果を待っている間は、次のスキルを使えない。 */
    private static boolean isBusy(LivingEntity caster) {
        Pending p = PENDING.get(caster);
        if (p != null && caster.level().getGameTime() <= p.expires()) {
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(caster, LivingEntityPatch.class);
            if (patch == null || caster instanceof FakePlayer) return true;
        }
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(caster, LivingEntityPatch.class);
        if (patch == null || caster instanceof FakePlayer || patch.getEntityState().canUseSkill()) return false;
        // 通常攻撃が当たった後(当たりの終わりから)は、スキルで繋げられる(依頼者の指示 2026-11-16「攻撃のつながり」)
        return !afterHit(patch);
    }

    /** 今の動きが通常攻撃で、当たりの終わりを過ぎているか。 */
    public static boolean afterHit(LivingEntityPatch<?> patch) {
        var player = patch.getAnimator().getPlayerFor(null);
        if (player == null || player.getRealAnimation() == null) return false;
        return player.getRealAnimation().get() instanceof com.mmmo.combat.motion.MmmoAttackAnimation a && player.getElapsedTime() >= a.timing().contact();
    }

    /** 枠に入っているスキルのうち、名前が skills にある物の待ちを終わらせる(重槍兵の必殺)。 */
    public static void clearCooldowns(ServerPlayer player, java.util.Set<String> skills) {
        long[] ends = COOLDOWN_END.get(player.getUUID());
        if (ends == null) return;
        PlayerRpg rpg = Progression.get(player);
        long now = player.serverLevel().getGameTime();
        for (int i = 0; i < ends.length; i++) if (skills.contains(slotSkill(player, rpg, i))) ends[i] = Math.min(ends[i], now);
        sync(player);
    }

    /** クールタイムを ticks 早める(領域型の絆の陣)。どれかが縮んだら true。 */
    public static boolean hasten(ServerPlayer player, int ticks) {
        long[] ends = COOLDOWN_END.get(player.getUUID());
        if (ends == null || ticks <= 0) return false;
        long now = player.serverLevel().getGameTime();
        boolean any = false;
        for (int i = 0; i < ends.length; i++) {
            if (ends[i] > now) {
                ends[i] = Math.max(now, ends[i] - ticks);
                any = true;
            }
        }
        return any;
    }

    /** 残りのクールタイム(tick)。 */
    public static int cooldownLeft(ServerPlayer player, int slot) {
        long[] ends = COOLDOWN_END.get(player.getUUID());
        if (ends == null || slot < 0 || slot >= SLOTS) return 0;
        return (int) Math.max(0L, ends[slot] - player.serverLevel().getGameTime());
    }

    // ---- 必殺ゲージ

    public static float gauge(ServerPlayer player) {
        return player.getData(ModAttachments.SKILL_STATE).gauge();
    }

    public static void setGauge(ServerPlayer player, float value) {
        float v = Math.max(0F, Math.min(GAUGE_MAX, value));
        if (v == gauge(player)) return;
        player.setData(ModAttachments.SKILL_STATE, new SkillState(SkillState.VERSION, v));
        sync(player);
    }

    public static void addGauge(ServerPlayer player, float amount) {
        // カード(P2c): スリーカードとストレートフラッシュ以上で、増える量が変わる
        if (amount > 0 && player.isAlive()) setGauge(player, gauge(player) + amount * (float) com.mmmo.loot.Cards.gaugeScale(com.mmmo.core.balance.Baseline.data(), com.mmmo.loot.Cards.of(player)) * com.mmmo.desaria.Desarias.gaugeScale(player)
                * (float) (1 + com.mmmo.passive.Passives.special(player, "gauge"))   // 奥義の心得(パッシブ)
                * com.mmmo.skill.puppet.Puppets.gaugeScale(player)   // 傀儡子: 必殺のゲージがとても溜まりやすい
                * JobSkills.gaugeScale(player));   // 聖騎士: 溜まりにくい(70%)
    }

    /** 攻めた側のゲージを最後に足した時刻(人ごと。同じ tick の 2 体目から先は足さない)。 */
    private static final java.util.Map<java.util.UUID, Long> GAUGE_HIT_AT = new java.util.HashMap<>();

    /** この tick に、この人が敵へ与えた最初の傷か(呼ぶと「与えた」と記す。2 回目から先は false)。 */
    public static boolean firstHitThisTick(ServerPlayer attacker) {
        long now = attacker.level().getGameTime();
        Long last = GAUGE_HIT_AT.put(attacker.getUUID(), now);
        return last == null || last != now;
    }

    /** 傷を与えた・受けた時のゲージ(イベントから。テストから直接も呼ぶ)。 */
    public static void onDamage(@Nullable ServerPlayer attacker, LivingEntity victim, float amount) {
        if (amount <= 0F) return;
        if (attacker != null && victim != attacker && !(victim instanceof ServerPlayer) && !SkillEffects.applyingUltimate()) addGauge(attacker, GAUGE_PER_HIT);
        if (victim instanceof ServerPlayer hurt && hurt != attacker) addGauge(hurt, GAUGE_PER_HURT);
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        ServerPlayer attacker = event.getSource().getEntity() instanceof ServerPlayer p ? p : null;
        // 1 回の攻撃で溜まるのは 1 体分まで(依頼者の決定 2026-12-09。範囲攻撃で巻き込んだ数だけ溜まり、群れ相手に奥義が 5〜7 秒ごとに撃てた):
        // 同じ tick に 2 体目から先へ与えた傷では、攻めた側のゲージを足さない(受けた側のゲージはそのまま)
        ServerPlayer gain = attacker;
        if (attacker != null && event.getNewDamage() > 0 && event.getEntity() != attacker && !(event.getEntity() instanceof ServerPlayer)
                && !firstHitThisTick(attacker)) gain = null;
        onDamage(gain, event.getEntity(), event.getNewDamage());
        // 呪文のスキルの状態異常: 当たった呪文と同じ呪文のスキルを、使った人の枠から探す
        if (attacker != null && event.getNewDamage() > 0 && event.getSource() instanceof SpellDamageSource sds && sds.spell() != null) {
            String spell = sds.spell().getSpellResource().toString();
            PlayerRpg rpg = Progression.get(attacker);
            for (int i = 0; i < ULTIMATE_SLOT; i++) {
                SkillDef def = SkillDefs.of(skillIdAt(rpg, i));
                if (def != null && spell.equals(def.spell())) {
                    SkillEffects.applyStatus(event.getEntity(), def, attacker);
                    break;
                }
            }
        }
    }

    /** Epic Fight のパリィの動きの数え(パリィの度に1つ進む)。パリィ付きガードが無ければ -1。 */
    public static int parryCount(ServerPlayer player) {
        ServerPlayerPatch patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch == null) return -1;
        SkillContainer guard = patch.getPlayerSkills().getSkillContainerFor(SkillSlots.GUARD);
        if (guard == null || guard.getSkill() != EpicFightSkills.PARRYING.get() || !guard.getDataManager().hasData(EpicFightSkillDataKeys.PARRY_MOTION_COUNTER)) return -1;
        return guard.getDataManager().<Integer>getDataValue(EpicFightSkillDataKeys.PARRY_MOTION_COUNTER);
    }

    /** パリィの回数の数えが増えたらゲージを足す(Epic Fight はパリィの度にパリィの動きの数えを1つ進める)。 */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 10 == 0) syncCharges(player);   // 溜まった数が変わったら知らせる
        int count = parryCount(player);
        if (count < 0) return;
        Integer seen = PARRY_SEEN.put(player.getUUID(), count);
        if (seen != null && count > seen) {
            addGauge(player, (GAUGE_PER_PARRY + com.mmmo.loot.BossCards.parryGauge(player)) * (count - seen));
            com.mmmo.desaria.Desarias.onParry(player, count - seen);
            com.mmmo.title.Titles.add(player, com.mmmo.title.Titles.PARRY, count - seen);   // 称号(2026-11-25)
        }
    }

    // ---- 同期・後始末

    private static final Map<UUID, List<Integer>> SENT_CHARGES = new HashMap<>();

    /** 枠の溜まった数が送った時から変わっていれば送り直す。 */
    private static void syncCharges(ServerPlayer player) {
        List<Integer> now = chargeList(player, Progression.get(player));
        List<Integer> was = SENT_CHARGES.get(player.getUUID());
        if (was != null && !was.equals(now)) sync(player);
    }

    private static List<Integer> chargeList(ServerPlayer player, PlayerRpg rpg) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < SLOTS; i++) out.add(i == ULTIMATE_SLOT ? -1 : charges(player, slotSkill(player, rpg, i)));
        return out;
    }

    public static void sync(ServerPlayer player) {
        if (player.connection == null) return;
        PlayerRpg rpg = Progression.get(player);
        List<Integer> charges = chargeList(player, rpg);
        SENT_CHARGES.put(player.getUUID(), charges);
        List<String> ids = new ArrayList<>();
        List<Integer> left = new ArrayList<>(), total = new ArrayList<>();
        int[] totals = COOLDOWN_TOTAL.get(player.getUUID());
        for (int i = 0; i < SLOTS; i++) {
            String id = i == ULTIMATE_SLOT && com.mmmo.desaria.Desarias.on(player) ? com.mmmo.desaria.Breaks.icon(player) : slotSkill(player, rpg, i);   // Q の枠 = デザリアの決まり破り(止めている間は B の奥義)
            ids.add(id);
            SkillDef sd = SkillDefs.of(id);
            left.add(sd != null && sd.ultimate() ? 0 : cooldownLeft(player, i));
            total.add(totals != null ? totals[i] : 0);
        }
        PacketDistributor.sendToPlayer(player, new SkillStatePayload(ids, left, total, gauge(player), com.mmmo.desaria.Breaks.gauge(player), charges));
    }

    /** 使えなかった理由を、画面の下に短く出す。 */
    public static void tell(ServerPlayer player, Result r) {
        if (r != Result.OK && r != Result.BUSY) player.displayClientMessage(Component.translatable("mmmo.skill.fail." + r.name().toLowerCase(java.util.Locale.ROOT)), true);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING.remove(event.getEntity());
        PARRY_SEEN.remove(event.getEntity().getUUID());
        GAUGE_HIT_AT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PENDING.clear();
        COOLDOWN_END.clear();
        COOLDOWN_TOTAL.clear();
        PARRY_SEEN.clear();
    }

    /**
     * 権能「借用」(デザリア。2026-11-20): from の枠 1〜4 の残りの待ちを to が肩代わりする(from はすぐ使え、to の同じ枠の待ちが延びる)。肩代わりした tick の合計。
     */
    public static long borrow(ServerPlayer from, ServerPlayer to) {
        long[] a = COOLDOWN_END.get(from.getUUID());
        if (a == null) return 0;
        long now = from.serverLevel().getGameTime(), sum = 0;
        long[] b = COOLDOWN_END.computeIfAbsent(to.getUUID(), k -> new long[a.length]);
        for (int i = 0; i < Math.min(a.length, b.length) && i < ULTIMATE_SLOT; i++) {
            long left = Math.max(0, a[i] - now);
            if (left <= 0) continue;
            a[i] = now;
            b[i] = Math.max(b[i], now) + left;
            sum += left;
        }
        sync(from);
        sync(to);
        return sum;
    }

    /** 枠 1〜4 の待ちを ticks だけ早める(デザリアの単純な権能「借用」。2026-11-23)。 */
    public static void hasten(ServerPlayer player, long ticks) {
        long[] a = COOLDOWN_END.get(player.getUUID());
        if (a == null || ticks <= 0) return;
        long now = player.serverLevel().getGameTime();
        boolean any = false;
        for (int i = 0; i < a.length && i < ULTIMATE_SLOT; i++) {
            if (a[i] <= now) continue;
            a[i] = Math.max(now, a[i] - ticks);
            any = true;
        }
        if (any) sync(player);
    }

    /** テスト用: クールタイムを消す。 */
    public static void clearCooldowns(ServerPlayer player) {
        COOLDOWN_END.remove(player.getUUID());
    }
}
