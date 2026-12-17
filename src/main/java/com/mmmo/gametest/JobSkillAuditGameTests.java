package com.mmmo.gametest;

import com.google.gson.JsonObject;
import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobDef;
import com.mmmo.playerclass.JobDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillEffects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * 職のスキルの総点検(依頼者の指示 2026-11-27「ジョブはスキルの効果まで書いて、実際に実装されているかもたしかめて」)。
 * 基本職 6 と上級職 18 の全スキル・専用スキル・必殺技を、その職の人が実際に出して確かめる:
 * 説明に「攻撃力の」がある技(と形が範囲・弾の技)は、前の的に傷が入ること。それ以外は効果を出せたこと(SkillEffects.apply が 0 でない)。
 * 前もって条件の要る技(呼んだ物・亡骸・毒・傀儡が要る、受けて返す、踏ませる罠)と、呼んだ物が自分で攻撃する技は、別の GameTest で確かめている物なので外す(NEEDS)。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class JobSkillAuditGameTests {

    static final List<String> NEEDS = List.of("summon_charge", "necro_raise", "necro_burst", "necro_march", "puppet_burst", "puppet_mode", "spirit_shift", "spirit_storm",
            "venom_needles", "riposte", "hunter_trap", "hunter_blast", "summon_fists", "blade_element",
            // 2026-12-08: 魔装士の 3 つはマナと魔装が要る(NewJobGameTests.spellblade が確かめる)
            "magi_arm", "magi_release", "magi_guard",
            // 2026-11-27: 仲間の戦闘不能・精霊・傀儡・罠にかかった敵が要る(JobTweaks1127GameTests が確かめる)
            "paladin_consecrate", "spirit_shield", "puppet_repair", "hunter_hound",
            // 2026-11-27: 出ている刃が要る(BladeThrowerGameTests が確かめる)
            "blade_swap", "blade_burst",
            // 2026-11-28: 見ている仲間が要る(JobTweaks1127GameTests が確かめる)
            "bastion_cover",
            // 2026-11-28: 周りの敵を引き寄せるので、隣のテストの敵まで引いてしまう(JobTweaks1127GameTests が確かめる)
            "lancer_stake",
            // 2026-11-28: 刃が要る(BladeThrowerGameTests が確かめる)
            "blade_walk",
            // 2026-11-28: 戦闘不能の仲間・起こした者が要る(JobTweaks1127GameTests が確かめる)
            "dragon_song", "necro_eternal",
            // 呼んだ物は持ち主をサーバーのプレイヤーの一覧から探して攻撃のマナを払うので、偽のプレイヤーでは攻撃しない(当たりは SummonerGameTests が確かめる)
            "summon_beast", "summon_crystal", "summon_blade", "spirit_call");

    record Case(String who, String cls, String job, String skill, boolean hit) {}

    @GameTest(template = "empty", timeoutTicks = 12000)
    public static void everyJobSkillWorks(GameTestHelper helper) {
        JsonObject lang = T.resourceJson("/assets/mmmo/lang/ja_jp.json").getAsJsonObject();
        List<Case> cases = new ArrayList<>();
        for (String c : List.of("warrior", "knight", "archer", "assassin", "mage", "summoner")) {
            ClassDef d = ClassDefs.of(c);
            List<String> all = new ArrayList<>(d.skills());
            all.addAll(d.exclusive());
            all.add(d.ultimate());
            for (String s : all) cases.add(make(lang, c, c, "", s));
        }
        for (var e : JobDefs.LOADER.all().entrySet()) {
            JobDef j = e.getValue();
            List<String> all = new ArrayList<>(j.skills());
            all.add(j.ultimate());
            for (String s : all) cases.add(make(lang, e.getKey().getPath(), j.base(), e.getKey().getPath(), s));
        }
        Run run = new Run(helper, cases);
        helper.onEachTick(run::tick);
    }

    static Case make(JsonObject lang, String who, String cls, String job, String skill) {
        SkillDef def = SkillDefs.of(skill);
        String desc = lang.has("skill.mmmo." + skill + ".desc") ? lang.get("skill.mmmo." + skill + ".desc").getAsString() : "";
        boolean hit = desc.contains("攻撃力の") || def != null && (SkillDef.AREA.equals(def.effect()) || SkillDef.PROJECTILE.equals(def.effect()));
        return new Case(who, cls, job, skill, hit);
    }

    /** 1 つずつ順に出す(GameTest の予約の中から予約を足すと、予約の表を回している途中で壊れるので、毎 tick の 1 か所で進める)。 */
    static final class Run {
        final GameTestHelper helper;
        final List<Case> cases;
        final List<String> bad = new ArrayList<>(), skipped = new ArrayList<>();
        int i = -1, wait, elapsed, applied;
        boolean done;
        ServerPlayer p;
        Husk h;

        Run(GameTestHelper helper, List<Case> cases) {
            this.helper = helper;
            this.cases = cases;
        }

        void tick() {
            if (done) return;
            if (p != null) {
                elapsed++;
                // 偽のプレイヤーは毎 tick の処理が動かないので、呼んだ物の見直しなど(PlayerTickEvent)を流す
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Pre(p));
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
                Case k = cases.get(i);
                if (elapsed < wait) return;
                boolean ok = k.hit() ? h.getHealth() < 2000 || !h.isAlive() : applied > 0;
                if (!ok) bad.add(k.who() + ":" + k.skill() + (k.hit() ? "(的に傷が入らない。apply=" + applied + ")" : "(apply=0)"));
                // 呼んだ物・置いた物・弾を片づける(残ると次の技の弾を遮る)
                com.mmmo.skill.summon.Summons.clear(p);
                for (var e : helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(10), e -> !(e instanceof net.minecraft.world.entity.player.Player)))
                    e.discard();
                p.discard();
                p = null;
            }
            while (++i < cases.size()) {
                Case k = cases.get(i);
                if (NEEDS.contains(k.skill())) {
                    skipped.add(k.who() + ":" + k.skill());
                    continue;
                }
                SkillDef def = SkillDefs.of(k.skill());
                if (def == null) {
                    bad.add(k.who() + ":" + k.skill() + "(定義が無い)");
                    continue;
                }
                start(k, def);
                return;
            }
            done = true;
            Mmmo.LOGGER.info("職のスキルの総点検: {} 件、外した {} 件 {}、だめ {} 件 {}", cases.size(), skipped.size(), skipped, bad.size(), bad);
            if (bad.isEmpty()) helper.succeed();
            else helper.fail("効かないスキル: " + bad);
        }

        void start(Case k, SkillDef def) {
            p = T.fakePlayer(helper, "audit" + i);
            Progression.assignClass(p, k.cls());
            Progression.setLevel(p, 30);
            if (!k.job().isEmpty()) Progression.setJob(p, k.job(), true);
            ClassDef cd = ClassDefs.of(k.cls());
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(cd.weapon())));
            p.setHealth(p.getMaxHealth());
            var pos = helper.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 2, 2.5));
            // 南(+z)を向く。見ている先に落とす技(隕石)は的の足元を見る
            p.moveTo(pos.x, pos.y, pos.z, 0F, "meteor".equals(k.skill()) ? 28F : 0F);
            h = helper.spawnWithNoFreeWill(EntityType.HUSK, 4.5F, 2F, 5.5F);
            h.getAttribute(Attributes.MAX_HEALTH).setBaseValue(2000);
            h.setHealth(2000);
            h.removeAllEffects();
            applied = SkillEffects.apply(p, def, def.ultimate() ? HitGrade.ULTIMATE : HitGrade.HEAVY);
            elapsed = 0;
            // 呼んだ物は出てから狙うまで、跳ぶ技は着くまでの間があるので長めに待つ
            wait = "familiar".equals(def.effect()) || "puppet".equals(def.effect()) || "necro".equals(def.effect()) ? 140
                    : "spear_vault".equals(k.skill()) || "dragoon_leap".equals(k.skill()) ? 80 : 60;
        }
    }
}
