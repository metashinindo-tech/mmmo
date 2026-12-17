package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobDef;
import com.mmmo.playerclass.JobDefs;
import com.mmmo.playerclass.JobTraits;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.JobSkills;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.DragoonWing;
import com.mmmo.skill.SkillEffects;
import com.mmmo.skill.summon.Necromancy;
import com.mmmo.skill.summon.Summons;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 職の調整(依頼者の指示 2026-11-27)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class JobTweaks1127GameTests {

    private static ServerPlayer player(GameTestHelper helper, String name, String cls, String job) {
        ServerPlayer p = T.fakePlayer(helper, name);
        p.getInventory().clearContent();
        Summons.clear(p);
        Necromancy.clear(p);
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, cls);
        Progression.setLevel(p, 30);
        T.check(Progression.setJob(p, job, true) == JobDef.Problem.NONE, job + " に就けない");
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        p.setHealth(p.getMaxHealth());
        return p;
    }

    /** 数値: 捨て身 10 秒・安らぎ 15 秒・罠 4 個・狙撃手の止まった会心 +10%・狩人と毒術師の回避 15%・影刃の体力 −20%・吟遊詩人の 3 つ目・術の傀儡の呪文 15 種。 */
    @GameTest(template = "empty", batch = "job1127")
    public static void jobNumbers1127(GameTestHelper helper) {
        T.check(JobSkills.FRENZY_OPEN_TICKS == 200, "捨て身の連撃の受ける傷の長さ");
        T.check(SkillDefs.of("bard_calm").extra().duration() == 300, "安らぎの歌の長さ");
        T.check(JobSkills.TRAP_MAX == 4, "狩人の罠の数");
        T.near(JobTraits.SNIPER_STILL_CRIT, 0.10, 1e-9, "狙撃手の止まった時の会心率");
        T.near(JobDefs.of("hunter").stat(JobDef.STAT_EVASION), 0.15, 1e-6, "狩人の回避");
        T.near(JobDefs.of("venomancer").stat(JobDef.STAT_EVASION), 0.15, 1e-6, "毒術師の回避");
        T.near(JobDefs.of("shadow_blade").stat(JobDef.STAT_HP), -0.20, 1e-6, "影刃の体力");
        T.near(JobDefs.of("shadow_blade").stat(JobDef.STAT_CRIT_CHANCE), 0.10, 1e-6, "影刃の会心率");   // 2026-12-08
        T.check(JobDefs.of("bard").skills().equals(java.util.List.of("bard_valor", "bard_calm", "dragon_song")), "吟遊詩人のスキル: " + JobDefs.of("bard").skills());   // 龍の歌(2026-11-28)
        var spells = com.mmmo.skill.puppet.Puppet.spells();
        T.check(spells.size() == 15 && spells.contains("irons_spellbooks:firebolt") && spells.contains("irons_spellbooks:icicle"), "術の傀儡の呪文: " + spells);
        helper.succeed();
    }

    /**
     * 龍の歌(2026-11-28。歌の一撃と置き換え): 戦闘不能の仲間が居ないと使えない。一番近い戦闘不能の仲間を起こし、5 秒は無敵で与える傷 +30%、
     * その後 10 秒は受ける傷 +50% で、近くの敵を引きつける。
     */
    @GameTest(template = "empty", batch = "job1127", timeoutTicks = 200)
    public static void dragonSongRevivesAndTaunts(GameTestHelper helper) {
        ServerPlayer bard = player(helper, "dragon_bard", ClassDefs.ARCHER, "bard");
        ServerPlayer ally = T.fakePlayer(helper, "dragon_ally");
        Progression.set(ally, PlayerRpg.NEW);
        Progression.assignClass(ally, ClassDefs.KNIGHT);
        Progression.setLevel(ally, 30);
        ally.moveTo(helper.absoluteVec(new Vec3(3.5, 2, 3.5)));
        ally.setHealth(ally.getMaxHealth());
        var hit = helper.getLevel().damageSources().generic();
        Runnable cleanup = () -> {
            for (ServerPlayer p : List.of(bard, ally)) {
                com.mmmo.party.Downed.revive(p, null, 1F);
                com.mmmo.party.Parties.BOOK.leave(p.getUUID());
                com.mmmo.party.Parties.TEST_PLAYERS.remove(p.getUUID());
            }
        };
        for (ServerPlayer p : List.of(bard, ally)) com.mmmo.party.Parties.TEST_PLAYERS.put(p.getUUID(), p);
        long now = helper.getLevel().getServer().overworld().getGameTime();
        T.check(com.mmmo.party.Parties.BOOK.invite(bard.getUUID(), ally.getUUID(), now) == com.mmmo.party.PartyBook.Result.OK
                && com.mmmo.party.Parties.BOOK.accept(ally.getUUID(), bard.getUUID(), now) == com.mmmo.party.PartyBook.Result.OK, "組めない");
        T.check(JobSkills.check(bard, SkillDefs.of("dragon_song")) == com.mmmo.skill.SkillRunner.Result.NO_TARGET, "戦闘不能の仲間が居ないのに使えた");
        com.mmmo.party.Downed.absorbLethal(ally, hit, 10000F);
        T.check(com.mmmo.party.Downed.is(ally), "仲間が戦闘不能にならない");
        T.check(JobSkills.check(bard, SkillDefs.of("dragon_song")) == null, "戦闘不能の仲間が居るのに使えない");
        var g = goblin(helper, 3.5, 6.5);
        T.check(SkillEffects.apply(bard, SkillDefs.of("dragon_song"), HitGrade.HEAVY) == 1, "龍の歌が出ない");
        T.check(!com.mmmo.party.Downed.is(ally), "起きない");
        T.check(com.mmmo.party.Downed.blocks(ally, hit), "無敵でない");
        T.near(JobSkills.outgoing(ally, g, helper.getLevel().damageSources().playerAttack(ally)) - 1, JobSkills.DRAGON_DEALT, 1e-6, "与える傷の上乗せ");
        T.check(JobSkills.takenBonus(ally) == 0, "無敵の間に受ける傷が増えている");
        helper.runAfterDelay(JobSkills.DRAGON_TICKS + 5, () -> {
            try {
                T.check(!com.mmmo.party.Downed.blocks(ally, hit), "5 秒を過ぎても無敵");
                T.near(JobSkills.takenBonus(ally), JobSkills.DRAGON_TAKEN, 1e-6, "受ける傷の増え");
                T.near(JobSkills.outgoing(ally, g, helper.getLevel().damageSources().playerAttack(ally)) - 1, 0, 1e-6, "5 秒を過ぎても与える傷が上がっている");
                T.check(com.mmmo.mob.Taunt.taunting(ally) && g.getTarget() == ally, "敵を引きつけない");
            } finally {
                cleanup.run();
                g.discard();
            }
            helper.succeed();
        });
    }

    /** 魔力の全放出(2026-11-28。大魔導の 3 つ目): 溜めが 7 秒(大魔導の特性の窓より長い)。残りのマナを全部使い、払ったマナが多いほど強い。満タンで使えば 1.5 倍。 */
    @GameTest(template = "empty", batch = "job1128")
    public static void manaReleaseDrainsAll(GameTestHelper helper) {
        ServerPlayer p = player(helper, "mana_release", ClassDefs.MAGE, "archmage");
        T.check(JobDefs.of("archmage").skills().equals(List.of("lightning", "arcane_burst", "mana_release")), "大魔導のスキル: " + JobDefs.of("archmage").skills());
        var def = SkillDefs.of("mana_release");
        var timing = com.mmmo.combat.motion.MotionTiming.get(def.motion());
        T.check(timing != null && timing.hitStartTick() == 140 && timing.hitStartTick() > JobTraits.ARCHMAGE_FULL_TICKS, "溜めが短い: " + (timing == null ? null : timing.hitStartTick()));
        var g = goblin(helper, 2.5, 8.5);
        var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
        float max = (float) p.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA);
        magic.setMana(max);
        T.check(JobSkills.check(p, def) == null, "使えない");
        float h0 = g.getHealth();
        T.check(SkillEffects.apply(p, def, HitGrade.HEAVY) >= 2, "前の敵に当たらない");
        float full = h0 - g.getHealth();
        T.check(magic.getMana() == 0F, "マナが残る: " + magic.getMana());
        // マナが空の時(払うのは消費の分だけ)は、ずっと弱い
        JobSkills.check(p, def);
        float h1 = g.getHealth();
        SkillEffects.apply(p, def, HitGrade.HEAVY);
        float low = h1 - g.getHealth();
        T.check(full > 0 && full > low * 3, "払ったマナで強さが変わらない: " + full + " / " + low);
        // 杖を持っていても溜めを待つ(依頼者の指摘 2026-12-10「ため時間が反映されてない」: 杖ではすぐに出ていた)
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.STAFF.get()));
        T.check(com.mmmo.skill.SkillRunner.noMotion(p) && com.mmmo.skill.SkillRunner.CHARGE_WAIT.contains(def.spell()), "杖の溜めの決まり");
        com.mmmo.skill.SkillRunner.start(p, def);
        T.check(com.mmmo.skill.SkillRunner.pending(p), "杖で使うと溜めずにすぐ出る");
        com.mmmo.skill.SkillRunner.release(p);   // 待ちを片づける
        g.discard();
        helper.succeed();
    }

    /** 駆けつけ(2026-11-28。城塞騎士の 3 つ目): 見ている仲間が居ないと使えない。仲間の隣へ跳び、5 秒の間 仲間の傷を全部受ける。 */
    @GameTest(template = "empty", batch = "job1128", timeoutTicks = 200)
    public static void bastionCoverTakesAll(GameTestHelper helper) {
        ServerPlayer b = player(helper, "cover_bastion", ClassDefs.KNIGHT, "bastion");
        ServerPlayer ally = player(helper, "cover_ally", ClassDefs.WARRIOR, "dragoon");
        ally.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 11.5)));
        T.check(JobDefs.of("bastion").skills().equals(List.of("bastion_wall", "bastion_quake", "bastion_cover")), "城塞騎士のスキル: " + JobDefs.of("bastion").skills());
        var def = SkillDefs.of("bastion_cover");
        T.check(JobSkills.check(b, def) == com.mmmo.skill.SkillRunner.Result.NO_TARGET, "仲間が居ないのに使えた");
        for (ServerPlayer p : List.of(b, ally)) com.mmmo.party.Parties.TEST_PLAYERS.put(p.getUUID(), p);
        Runnable cleanup = () -> {
            for (ServerPlayer p : List.of(b, ally)) {
                com.mmmo.party.Parties.BOOK.leave(p.getUUID());
                com.mmmo.party.Parties.TEST_PLAYERS.remove(p.getUUID());
            }
        };
        long now = helper.getLevel().getServer().overworld().getGameTime();
        T.check(com.mmmo.party.Parties.BOOK.invite(b.getUUID(), ally.getUUID(), now) == com.mmmo.party.PartyBook.Result.OK
                && com.mmmo.party.Parties.BOOK.accept(ally.getUUID(), b.getUUID(), now) == com.mmmo.party.PartyBook.Result.OK, "組めない");
        try {
            T.check(JobSkills.check(b, def) == null && JobSkills.coverTarget(b) == ally, "見ている仲間を選ばない");
            T.check(JobSkills.incoming(ally, 10F) == 10F, "使う前から肩代わりする");
            T.check(SkillEffects.apply(b, def, HitGrade.HEAVY) == 1, "駆けつけが出ない");
            T.check(b.distanceTo(ally) < 2.5F, "仲間の隣へ跳ばない: " + b.distanceTo(ally));
            T.check(JobSkills.coveredBy(ally) == b, "守っていない");
            T.near(JobSkills.incoming(ally, 10F), 0, 1e-6, "仲間に傷が残る");
        } catch (RuntimeException e) {
            cleanup.run();
            throw e;
        }
        helper.runAfterDelay(def.extra().duration() + 2, () -> {
            try {
                T.check(JobSkills.coveredBy(ally) == null && JobSkills.incoming(ally, 10F) == 10F, "5 秒を過ぎても肩代わりする");
            } finally {
                cleanup.run();
            }
            helper.succeed();
        });
    }

    /** 杭打ち(2026-11-28。重槍兵の 3 つ目): 周りの敵を引き寄せて 5 秒留める。周りの敵 1 体ごとに受ける傷 −10%(−40% まで)。 */
    @GameTest(template = "empty", batch = "job1128", timeoutTicks = 200)
    public static void lancerStakeHolds(GameTestHelper helper) {
        ServerPlayer p = player(helper, "lancer_stake", ClassDefs.WARRIOR, "heavy_lancer");
        T.check(JobDefs.of("heavy_lancer").skills().equals(List.of("lancer_charge", "lancer_brace", "lancer_stake")), "重槍兵のスキル: " + JobDefs.of("heavy_lancer").skills());
        var a = goblin(helper, 2.5, 7.5);
        var b = goblin(helper, 6.5, 2.5);
        var far = goblin(helper, 2.5, 12.5);
        T.check(SkillEffects.apply(p, SkillDefs.of("lancer_stake"), HitGrade.HEAVY) == 3, "杭打ちが出ない");
        T.check(a.distanceTo(p) < 3F && b.distanceTo(p) < 3F, "引き寄せない: " + a.distanceTo(p) + " / " + b.distanceTo(p));
        T.check(far.distanceTo(p) > 8F, "遠くの敵まで引き寄せた");
        T.near(JobSkills.stakeCut(p), 0.2, 1e-9, "受ける傷の軽減");
        T.near(JobSkills.takenBonus(p), -0.2, 1e-9, "受ける傷の補正");
        Vec3 held = a.position();
        a.setDeltaMovement(1.0, 0, 0);
        helper.runAfterDelay(20, () -> T.check(a.position().subtract(held).horizontalDistance() < 0.2, "留まらない"));
        helper.runAfterDelay(SkillDefs.of("lancer_stake").extra().duration() + 2, () -> {
            try {
                T.check(JobSkills.stakeCut(p) == 0, "5 秒を過ぎても傷が減る");
            } finally {
                a.discard();
                b.discard();
                far.discard();
            }
            helper.succeed();
        });
    }

    /** 影の帳(2026-11-28。影刃の 3 つ目): 10 秒の間、敵に狙われない(狙いを戻されても外れる)。過ぎたら狙われる。 */
    @GameTest(template = "empty", batch = "job1128", timeoutTicks = 260)
    public static void shadowVeilUnseen(GameTestHelper helper) {
        ServerPlayer p = player(helper, "shadow_veil", ClassDefs.ASSASSIN, "shadow_blade");
        T.check(JobDefs.of("shadow_blade").skills().equals(List.of("shade_flurry", "shade_mark", "shadow_veil")), "影刃のスキル: " + JobDefs.of("shadow_blade").skills());
        var g = goblin(helper, 2.5, 6.5);
        g.setTarget(p);
        T.check(g.getTarget() == p, "使う前から狙われない");
        var def = SkillDefs.of("shadow_veil");
        T.check(SkillEffects.apply(p, def, HitGrade.HEAVY) == 1 && JobSkills.shadowed(p), "影の帳が掛からない");
        helper.runAfterDelay(2, () -> {
            T.check(g.getTarget() == null, "狙いが外れない");
            g.hurt(p.damageSources().playerAttack(p), 1F);   // 攻撃しても解けない
            g.setTarget(p);
            T.check(g.getTarget() == null && JobSkills.shadowed(p), "攻撃したら狙われた");
        });
        helper.runAfterDelay(def.extra().duration() + 2, () -> {
            try {
                T.check(!JobSkills.shadowed(p), "10 秒を過ぎても消えている");
                g.setTarget(p);
                T.check(g.getTarget() == p, "10 秒を過ぎても狙われない");
            } finally {
                g.discard();
            }
            helper.succeed();
        });
    }

    /** 血魔の契り(2026-11-28。魔剣士の 3 つ目): 切り替え。入れている間、受ける傷をマナで払い、足りないマナは体力で払う。 */
    @GameTest(template = "empty", batch = "job1128")
    public static void spellPactShares(GameTestHelper helper) {
        ServerPlayer p = player(helper, "spell_pact", ClassDefs.MAGE, "spellblade");
        T.check(JobDefs.of("spellblade").skills().equals(List.of("magi_arm", "magi_release", "magi_guard")), "魔装士のスキル: " + JobDefs.of("spellblade").skills());
        var def = SkillDefs.of("spell_pact");
        var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
        float maxMana = (float) p.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA), maxHp = p.getMaxHealth();
        T.check(!JobSkills.pacted(p) && JobSkills.incoming(p, 4F) == 4F && JobSkills.pactHp(p, 10F) < 0, "入れる前から共有する");
        T.check(SkillEffects.apply(p, def, HitGrade.HEAVY) == 1 && JobSkills.pacted(p), "入らない");
        magic.setMana(maxMana);
        T.near(JobSkills.incoming(p, 4F), 0, 1e-4, "傷をマナで払わない");
        T.near(magic.getMana(), maxMana - 4F / maxHp * maxMana, 1e-3, "払ったマナ");
        T.near(JobSkills.pactHp(p, 10F), 10F / maxMana * maxHp, 1e-4, "足りないマナを体力で払わない");
        magic.setMana(0F);
        T.near(JobSkills.incoming(p, 4F), 4F, 1e-4, "マナが空でも傷が減る");
        T.check(SkillEffects.apply(p, def, HitGrade.HEAVY) == 1 && !JobSkills.pacted(p), "切れない");
        magic.setMana(maxMana);
        T.check(JobSkills.incoming(p, 4F) == 4F && JobSkills.pactHp(p, 10F) < 0, "切っても共有する");
        helper.succeed();
    }

    /**
     * 竜翼(2026-12-17。竜槍士の 3 つ目。投げ槍と置き換え): 20 秒・待ち 40 秒。Epic Fight の二段ジャンプが移動の枠に付き、時間切れで元へ戻る。
     * 二段ジャンプの後(次の落下を守る印)の空中だけ叩きつけになり、着いた所の半径 2.5 の敵へ通常攻撃の傷。打った後は印が消える(二段ジャンプのたびに何度でも)。
     */
    @GameTest(template = "empty", batch = "job1217", timeoutTicks = 120)
    public static void dragoonWingDoubleJumpSlam(GameTestHelper helper) {
        ServerPlayer p = player(helper, "dragoon_wing", ClassDefs.WARRIOR, "dragoon");
        T.check(JobDefs.of("dragoon").skills().equals(List.of("dragoon_leap", "dragoon_gale", "dragoon_wing")), "竜槍士のスキル: " + JobDefs.of("dragoon").skills());
        var def = SkillDefs.of("dragoon_wing");
        T.check(def.cooldown() == 800 && def.extra().duration() == 400, "長さ・待ち: " + def.cooldown() + " " + def.extra().duration());
        var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(p, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
        T.check(patch != null, "Epic Fight の体が無い");
        var mover = patch.getPlayerSkills().getSkillContainerFor(yesman.epicfight.skill.SkillSlots.MOVER);
        var ascent = yesman.epicfight.registry.entries.EpicFightSkills.PHANTOM_ASCENT.get();
        var before = mover.getSkill();
        T.check(SkillEffects.apply(p, def, HitGrade.HEAVY) == 1, "竜翼が出ない");
        T.check(DragoonWing.active(p) && mover.getSkill() == ascent, "二段ジャンプが付かない: " + mover.getSkill());
        p.setOnGround(false);
        T.check(!DragoonWing.slamReady(p), "跳ぶ前から叩きつけになる");
        mover.getDataManager().setData(yesman.epicfight.registry.entries.EpicFightSkillDataKeys.PROTECT_NEXT_FALL, true);   // 二段ジャンプの後
        T.check(DragoonWing.slamReady(p), "二段ジャンプの後に叩きつけにならない");
        // 手元の合図(落ちている間は Epic Fight が攻撃を送らない。2026-12-17 直し): 始まったら、もう一度押しても重ならない
        T.check(DragoonWing.requestSlam(p) && DragoonWing.slamming(p), "合図で叩きつけが始まらない");
        T.check(!DragoonWing.requestSlam(p), "叩きつけの最中に合図でもう一度始まる");
        var near = goblin(helper, 4.0, 2.5);
        var far = goblin(helper, 8.5, 2.5);
        float n0 = near.getHealth(), f0 = far.getHealth();
        try {
            T.check(DragoonWing.slamLand(p) == 1, "叩きつけの当たりの数");
            T.check(near.getHealth() < n0 && far.getHealth() == f0, "近くだけ当たる: " + near.getHealth() + "/" + n0 + " " + far.getHealth() + "/" + f0);
            T.check(!DragoonWing.slamReady(p), "打った後も印が残る");
            mover.getDataManager().setData(yesman.epicfight.registry.entries.EpicFightSkillDataKeys.PROTECT_NEXT_FALL, true);
            T.check(DragoonWing.slamReady(p), "次の二段ジャンプで叩きつけにならない");
        } finally {
            near.discard();
            far.discard();
        }
        // 時間切れで元へ戻る
        T.check(DragoonWing.grant(p, 1), "付け直せない");
        helper.runAfterDelay(3, () -> {
            DragoonWing.tick(p);
            T.check(!DragoonWing.active(p) && mover.getSkill() == before, "時間切れで外れない: " + mover.getSkill());
            helper.succeed();
        });
    }

    /** 早撃ち(2026-11-28): 狙撃手の 3 つ目。使うと duration の間、弓の溜めの時間が無い(引いてすぐでも引き切りの割合)。 */
    @GameTest(template = "empty", batch = "job1127", timeoutTicks = 260)
    public static void sniperQuickDrawNoCharge(GameTestHelper helper) {
        ServerPlayer p = player(helper, "sniper_quick", ClassDefs.ARCHER, "sniper");
        T.check(JobDefs.of("sniper").skills().size() == 3 && JobDefs.of("sniper").skills().get(2).equals("sniper_quick"), "狙撃手の 3 つ目: " + JobDefs.of("sniper").skills());
        var def = SkillDefs.of("sniper_quick");
        T.check(def != null && def.extra().duration() == 200, "早撃ちの長さが 10 秒でない");
        T.check(!JobSkills.quickDraw(p) && com.mmmo.combat.weapon.BowCharge.ratio(com.mmmo.combat.weapon.BowCharge.heldFor(p, 0)) < 1F, "使う前から溜めが要らない");
        T.check(SkillEffects.apply(p, def, HitGrade.HEAVY) == 1 && JobSkills.quickDraw(p), "早撃ちが掛からない");
        T.near(com.mmmo.combat.weapon.BowCharge.ratio(com.mmmo.combat.weapon.BowCharge.heldFor(p, 0)), 1, 1e-6, "引いてすぐの溜めの割合");
        helper.runAfterDelay(def.extra().duration() + 1, () -> {
            T.check(!JobSkills.quickDraw(p) && com.mmmo.combat.weapon.BowCharge.ratio(com.mmmo.combat.weapon.BowCharge.heldFor(p, 0)) < 1F, "10 秒を過ぎても溜めが要らない");
            helper.succeed();
        });
    }

    /** 永続化(2026-11-28): 起こした者が時間で崩れず、しまえず、傷 +20%。起こした者が居ないと使えない。 */
    @GameTest(template = "empty", batch = "summoner", timeoutTicks = 100)
    public static void necroEternalKeepsRaised(GameTestHelper helper) {
        ServerPlayer p = player(helper, "necro_eternal", ClassDefs.SUMMONER, Necromancy.JOB);
        T.check(JobDefs.of(Necromancy.JOB).skills().contains("necro_eternal"), "死霊術師に永続化が無い");
        T.check(Necromancy.check(p, SkillDefs.of("necro_eternal")) == com.mmmo.skill.SkillRunner.Result.NO_TARGET, "起こした者が居ないのに使えた");
        var foe = goblin(helper, 2.5, 6.5);
        foe.kill();
        T.check(Necromancy.raise(p, Necromancy.RANGE, Necromancy.MAX, 1.0, false) == 1, "起こせない");
        var raised = Necromancy.army(p).get(0);
        double before = raised.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        T.check(SkillEffects.apply(p, SkillDefs.of("necro_eternal"), HitGrade.HEAVY) == 1 && Necromancy.eternal(p, raised), "永続化できない");
        double after = raised.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        T.near(after / before, 1 + Necromancy.ETERNAL_DAMAGE, 1e-6, "傷の上がり幅");
        T.check(Necromancy.check(p, SkillDefs.of("necro_eternal")) == com.mmmo.skill.SkillRunner.Result.NO_TARGET, "永続化した者にもう一度使えた");
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, raised.getBoundingBox().getCenter());
        T.check(Necromancy.aimedOwn(p) == null && Necromancy.store(p) == 0 && Necromancy.army(p).size() == 1, "永続化した者をしまえた");
        Necromancy.clear(p);
        helper.succeed();
    }

    /** 死者の行軍: ボスの亡骸も起こせる(亡骸起こしでは起こせない)。行軍で起こした者はしまえない。 */
    @GameTest(template = "empty", batch = "summoner", timeoutTicks = 100)
    public static void necroMarchRaisesBossAndStays(GameTestHelper helper) {
        ServerPlayer p = player(helper, "necro_march", ClassDefs.SUMMONER, Necromancy.JOB);
        var boss = helper.spawnWithNoFreeWill(ModEntityTypes.BEETLE_QUEEN.get(), 2.5F, 2F, 6.5F);
        boss.kill();
        T.check(Necromancy.raise(p, Necromancy.RANGE, Necromancy.MAX, 1.0, false) == 0, "亡骸起こしでボスを起こせた");
        T.check(Necromancy.raise(p, Necromancy.MARCH_RANGE, Necromancy.MARCH_MAX, Necromancy.MARCH_DAMAGE, true) == 1 && Necromancy.army(p).size() == 1, "行軍でボスを起こせない");
        var raised = Necromancy.army(p).get(0);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, raised.getBoundingBox().getCenter());
        T.check(Necromancy.aimedOwn(p) == null, "行軍の者に向けてしまう扱いになった");
        T.check(Necromancy.store(p) == 0 && Necromancy.army(p).size() == 1 && Necromancy.stored(p) == 0, "行軍の者をしまえた");
        Necromancy.clear(p);
        helper.succeed();
    }

    private static com.mmmo.mob.kinds.Goblin goblin(GameTestHelper helper, double x, double z) {
        var g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), (float) x, 2F, (float) z);
        g.setMobLevel(30);
        g.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(5000);
        g.setHealth(g.getMaxHealth());
        return g;
    }

    /** 3 つ目のスキル(2026-11-27): 双剣士に払い返し・狂戦士に骨の咆哮ほか。聖別は戦闘不能の仲間が居ないと使えない。時の祈りは一人なら自分。 */
    @GameTest(template = "empty", batch = "job1127")
    public static void thirdSkills1127(GameTestHelper helper) {
        T.check(JobDefs.of("dual_blade").skills().contains("dual_parry"), "双剣士に払い返しが無い");
        for (String[] j : new String[][] {{"berserker", "bone_roar"}, {"paladin", "paladin_judge"}, {"hunter", "hunter_hound"}, {"venomancer", "venom_fog"},
                {"sage", "time_prayer"}, {"elementalist", "spirit_shield"}, {"puppeteer", "puppet_repair"}})
            T.check(JobDefs.of(j[0]).skills().size() == 3 && JobDefs.of(j[0]).skills().get(2).equals(j[1]) && SkillDefs.of(j[1]) != null, j[0] + " の 3 つ目: " + JobDefs.of(j[0]).skills());
        ServerPlayer pal = player(helper, "consecrate", ClassDefs.KNIGHT, "paladin");
        // 聖別は奥義(2026-12-12): 戦闘不能の仲間が居なくても使え、近くの仲間(自分)を最大HPの 30% 回復する。ゲージは 70%
        SkillDef cons = SkillDefs.of("paladin_consecrate");
        T.check(cons != null && cons.ultimate() && "paladin_consecrate".equals(JobDefs.of("paladin").ultimate()), "聖別が奥義でない");
        T.check(JobSkills.check(pal, cons) == null, "戦闘不能の仲間が居ないと聖別が使えない");
        pal.setHealth(pal.getMaxHealth() * 0.5F);
        float hp0 = pal.getHealth();
        T.check(SkillEffects.apply(pal, cons, HitGrade.LIGHT) >= 1, "聖別が何もしない");
        T.near(pal.getHealth() - hp0, pal.getMaxHealth() * 0.3F, 0.01F, "聖別の回復(最大HPの 30%)");
        T.check(JobSkills.gaugeScale(pal) == 0.7F, "聖騎士のゲージの倍率(70%)");
        // 裁きの輪: 裁きの陣の弱い版(4 秒・80%・半径 3)
        SkillDef judge = SkillDefs.of("paladin_judge");
        T.check(judge != null && !judge.ultimate() && judge.extra().duration() == 80 && Math.abs(judge.scale() - 0.8F) < 1e-4 && Math.abs(judge.radius() - 3F) < 1e-4, "裁きの輪の定義");
        ServerPlayer sage = player(helper, "prayer", ClassDefs.MAGE, "sage");
        T.check(JobSkills.prayerTarget(sage, 12) == sage, "一人の時の時の祈りの相手");
        // 骨の咆哮: 移動速度と攻撃の速さ +25%
        ServerPlayer ber = player(helper, "bone", ClassDefs.WARRIOR, "berserker");
        T.check(SkillEffects.apply(ber, SkillDefs.of("bone_roar"), HitGrade.LIGHT) == 1, "骨の咆哮が出ない");
        var sp = ber.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).getModifier(JobSkills.BONE_SPEED_ID);
        var as = ber.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED).getModifier(JobSkills.BONE_ATTACK_SPEED_ID);
        T.check(sp != null && Math.abs(sp.amount() - 0.25) < 1e-6 && as != null && Math.abs(as.amount() - 0.25) < 1e-6, "骨の咆哮の速さ");
        helper.succeed();
    }

    /** 天墜の竜槍(作り直し): 前の敵へ跳び込み、着いた所を打ち、叩きつける。 */
    @GameTest(template = "empty", batch = "job1127", timeoutTicks = 100)
    public static void dragoonUltimateLeapsToFoe(GameTestHelper helper) {
        ServerPlayer p = player(helper, "dragoon_ult", ClassDefs.WARRIOR, "dragoon");
        var g = goblin(helper, 2.5, 10.5);
        float h0 = g.getHealth();
        T.check(SkillEffects.apply(p, SkillDefs.of("dragoon_ultimate"), HitGrade.ULTIMATE) == 1, "天墜の竜槍が出ない");
        helper.runAfterDelay(JobSkills.DRAGOON_SLAM + 3, () -> {
            T.check(p.getZ() - helper.absoluteVec(new Vec3(2.5, 2, 2.5)).z > 5, "敵の所へ跳ばない: " + p.position() + " / " + g.position());
            T.check(g.getHealth() < h0, "傷が無い");
            helper.succeed();
        });
    }

    /** 猟犬: 罠にかかった敵へ追い撃ちの矢。毒霧: 中の敵に毒。 */
    @GameTest(template = "empty", batch = "job1127", timeoutTicks = 100)
    public static void houndAndFog(GameTestHelper helper) {
        ServerPlayer h = player(helper, "hound", ClassDefs.ARCHER, "hunter");
        var g = goblin(helper, 2.5, 7.5);
        com.mmmo.skill.Marks.tag(g, JobSkills.TRAPPED, h.getUUID(), 200, 0.2F);
        float h0 = g.getHealth();
        T.check(SkillEffects.apply(h, SkillDefs.of("hunter_hound"), HitGrade.LIGHT) == 1, "猟犬が出ない");
        ServerPlayer v = player(helper, "fog", ClassDefs.ASSASSIN, "venomancer");
        v.moveTo(helper.absoluteVec(new Vec3(6.5, 2, 2.5)));
        var f = goblin(helper, 6.5, 5.5);
        T.check(SkillEffects.apply(v, SkillDefs.of("venom_fog"), HitGrade.LIGHT) == 1 && f.hasEffect(com.mmmo.core.registry.ModEffects.POISON), "毒霧で毒にならない");
        helper.runAfterDelay(JobSkills.HOUND_EVERY + 15, () -> {
            T.check(g.getHealth() < h0, "罠にかかった敵へ矢が飛ばない");
            helper.succeed();
        });
    }

    /** 精霊の盾: 精霊を 1 つ砕いて体力を全部戻す。即席修理: 傀儡の体力を 3 割戻し、攻撃力 +10%(重ならない)。 */
    @GameTest(template = "empty", batch = "summoner", timeoutTicks = 100)
    public static void spiritShieldAndRepair(GameTestHelper helper) {
        ServerPlayer e = player(helper, "spirit_shield", ClassDefs.SUMMONER, "elementalist");
        T.check(Summons.check(e, SkillDefs.of("spirit_shield")) == com.mmmo.skill.SkillRunner.Result.NO_TARGET, "精霊が居ないのに使えた");
        Summons.cast(helper.getLevel(), e, SkillDefs.of("spirit_call"), HitGrade.LIGHT);
        int before = Summons.count(e, com.mmmo.skill.summon.SummonKind.SPIRIT);
        e.setHealth(2F);
        T.check(before > 0 && Summons.cast(helper.getLevel(), e, SkillDefs.of("spirit_shield"), HitGrade.LIGHT) == 1, "精霊の盾が出ない: " + before);
        T.check(e.getHealth() == e.getMaxHealth() && Summons.count(e, com.mmmo.skill.summon.SummonKind.SPIRIT) == before - 1, "体力が戻らない / 精霊が減らない");
        Summons.clear(e);
        ServerPlayer pp = player(helper, "repair", ClassDefs.SUMMONER, "puppeteer");
        var list = com.mmmo.skill.puppet.Puppets.call(helper.getLevel(), pp, 100F, 0xFFFFFF);
        T.check(!list.isEmpty(), "傀儡が出ない");
        var pu = list.get(0);
        pu.setHealth(1F);
        double atk0 = pu.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        T.check(com.mmmo.skill.puppet.Puppets.cast(helper.getLevel(), pp, SkillDefs.of("puppet_repair"), HitGrade.LIGHT) == list.size(), "即席修理が出ない");
        com.mmmo.skill.puppet.Puppets.cast(helper.getLevel(), pp, SkillDefs.of("puppet_repair"), HitGrade.LIGHT);
        T.near(pu.getHealth(), Math.min(pu.getMaxHealth(), 1F + pu.getMaxHealth() * 0.3F * 2), 1e-2, "傀儡の体力");
        T.near(pu.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE), atk0 * 1.1, 1e-4, "傀儡の攻撃力 +10%(重ならない)");
        com.mmmo.skill.puppet.Puppets.clear(pp);
        helper.succeed();
    }
}
