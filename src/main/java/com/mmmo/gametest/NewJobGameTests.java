package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.weapon.WeaponTypes;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.mob.MmmoMob;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobTraits;
import com.mmmo.skill.JobSkills;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillEffects;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 狩人の罠の作り直しと、狂戦士・投刃士・吟遊詩人・魔剣士(依頼者の決定 2026-11-25。skill/JobSkills)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NewJobGameTests {

    private static MmmoMob goblin(GameTestHelper helper, Vec3 at) {
        return helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), at);   // at = テストの枠の中の位置
    }

    /** 新しい上級職と狩人: スキル 2 つと必殺技が全部 effect = job で読める。散らし射ちは弓手の専用(弓だけ)。 */
    @GameTest(template = "empty")
    public static void newJobsHaveContent(GameTestHelper helper) {
        for (String id : new String[] {"hunter", "berserker", "blade_thrower", "bard", "spellblade"}) {
            var j = com.mmmo.playerclass.JobDefs.of(id);
            T.check(j.skills().size() == (java.util.Set.of("bard", "hunter", "berserker", "necromancer", "blade_thrower", "spellblade").contains(id) ? 3 : 2), id + " のスキル: " + j.skills());   // 3 つ目を足した職(2026-11-27)
            for (String sk : java.util.stream.Stream.concat(j.skills().stream(), java.util.stream.Stream.of(j.ultimate())).toList()) {
                SkillDef d = SkillDefs.of(sk);
                T.check(d != null && JobSkills.EFFECT.equals(d.effect()), id + " の " + sk);
                T.check(com.mmmo.combat.motion.MotionTiming.get(d.motion()) != null, sk + " の動き " + d.motion());
            }
        }
        T.check(com.mmmo.playerclass.ClassDefs.of(ClassDefs.ARCHER).exclusive().contains("hunter_volley") && com.mmmo.combat.shot.Arrows.BOW_ONLY.contains("hunter_volley"), "散らし射ちが弓の専用でない");
        T.near(SkillDefs.of("hunter_volley").scale(), 1.2, 1e-6, "散らし射ちの威力");
        helper.succeed();
    }

    /** 狩人: 罠は 3 個まで(4 個目で古い物が消える)。縛り罠は止め、かかった敵への傷 +20%。爆ぜ罠は止まっている敵に 1.5 倍。 */
    @GameTest(template = "empty")
    public static void hunterTraps(GameTestHelper helper) {
        ServerPlayer h = JobTraitGameTests.player(helper, "trap_hunter", ClassDefs.ARCHER, "hunter");
        h.setYRot(0);
        SkillDef bind = SkillDefs.of("hunter_trap"), blast = SkillDefs.of("hunter_blast");
        for (int i = 0; i < 4; i++) SkillEffects.apply(h, bind, HitGrade.LIGHT);
        T.check(JobSkills.traps(h) == JobSkills.TRAP_MAX, "罠の数: " + JobSkills.traps(h));
        Vec3 at = h.position().add(SkillEffects.facing(h).scale(bind.forward()));
        MmmoMob g = goblin(helper, helper.relativeVec(at));
        g.setHealth(g.getMaxHealth());
        helper.runAfterDelay(8, () -> {
            T.check(g.hasEffect(ModEffects.STUN) && g.getHealth() < g.getMaxHealth(), "縛り罠が働かない");
            T.near(JobSkills.outgoing(h, g, h.damageSources().playerAttack(h)), 1 + JobSkills.TRAPPED_BONUS, 1e-6, "罠にかかった敵への傷");
            T.check(JobSkills.traps(h) == 0, "同じ所の罠は 1 回で全部働く: " + JobSkills.traps(h));
            float before = g.getHealth();
            g.setPos(at);
            SkillEffects.apply(h, blast, HitGrade.LIGHT);
            helper.runAfterDelay(8, () -> {
                float atk = (float) h.getAttributeValue(Attributes.ATTACK_DAMAGE);
                T.check(before - g.getHealth() > atk * blast.scale() * 1.05F || !g.isAlive(), "爆ぜ罠が止まっている敵に強くない: " + (before - g.getHealth()) + " / " + atk * blast.scale()
                        + " 罠 " + JobSkills.traps(h) + " 気絶 " + g.hasEffect(ModEffects.STUN) + " 体力 " + g.getHealth() + "/" + g.getMaxHealth() + " 距離 " + g.position().distanceTo(at));
                g.discard();
                JobTraitGameTests.reset(h);
                helper.succeed();
            });
        });
    }

    /** 狂戦士: 体力が減るほど傷が増える。血の咆哮で +25%。狂乱の間は体力が 1 より減らない。受ける回復 −30%。 */
    @GameTest(template = "empty")
    public static void berserker(GameTestHelper helper) {
        ServerPlayer b = JobTraitGameTests.player(helper, "job_berserker", ClassDefs.WARRIOR, "berserker");
        MmmoMob g = goblin(helper, new Vec3(2.5, 2, 5.5));
        var src = b.damageSources().playerAttack(b);
        T.near(JobSkills.outgoing(b, g, src), 1, 1e-6, "万全の狂戦士");
        b.setHealth(b.getMaxHealth() * 0.5F);
        T.near(JobSkills.outgoing(b, g, src), 1 + Math.min(JobSkills.BERSERK_LOW_HP, 5 * JobSkills.BERSERK_STEP), 1e-3, "半分の狂戦士");   // 10% ごとに +10%(2026-12-08)
        T.check(SkillEffects.apply(b, SkillDefs.of("berserk_roar"), HitGrade.LIGHT) == 1 && JobSkills.roaring(b), "血の咆哮");
        T.near(JobSkills.outgoing(b, g, src), 1 + JobSkills.BERSERK_LOW_HP + JobSkills.ROAR_BONUS + JobSkills.ROAR_LOW_BONUS, 1e-3, "咆哮の上乗せ(半分以下)");
        T.near(SkillDefs.of("berserk_roar").extra().hpCost(), 0.15, 1e-6, "咆哮で払う体力");
        float hp = b.getHealth();
        b.heal(10F);
        T.near(b.getHealth() - hp, 10 * JobSkills.BERSERK_HEAL, 1e-3, "受ける回復");
        T.near(JobSkills.incoming(b, 9999F), 9999F, 1e-3, "狂乱の前");
        SkillEffects.apply(b, SkillDefs.of("berserk_rage"), HitGrade.HEAVY);
        T.check(JobSkills.undying(b), "狂乱にならない");
        T.near(JobSkills.incoming(b, 9999F), b.getHealth() - 1F, 1e-3, "狂乱の間は倒れない");
        float before = g.getHealth();
        g.setPos(b.position().add(SkillEffects.facing(b).scale(2)));
        int n = SkillEffects.apply(b, SkillDefs.of("berserk_frenzy"), HitGrade.LIGHT);
        T.check(n == JobSkills.FRENZY_HITS && g.getHealth() < before, "捨て身の連撃が当たらない");
        T.check(JobSkills.incoming(b, 1F) <= 1F * JobSkills.FRENZY_TAKEN + 1e-3, "捨て身の傷");
        g.discard();
        JobTraitGameTests.reset(b);
        helper.succeed();
    }

    /** 投刃士(作り直し 2026-11-27): 刺さった刃 1 本で入れ替えると、自分と敵の居場所が入れ替わる(詳しくは BladeThrowerGameTests)。 */
    @GameTest(template = "empty")
    public static void bladeThrower(GameTestHelper helper) {
        ServerPlayer t = JobTraitGameTests.player(helper, "job_thrower", ClassDefs.ASSASSIN, "blade_thrower");
        t.setYRot(0);
        MmmoMob g = goblin(helper, new Vec3(2.5, 2, 5.5));
        com.mmmo.skill.ThrownBlades.stick(t, g);
        T.check(com.mmmo.skill.ThrownBlades.stuck(t) == 1, "刃が刺さらない");
        Vec3 me = t.position(), foe = g.position();
        T.check(SkillEffects.apply(t, SkillDefs.of("blade_swap"), HitGrade.HEAVY) == 1, "入れ替えが出ない");
        T.check(t.position().distanceTo(foe) < 0.1 && g.position().distanceTo(me) < 0.1, "入れ替わらない: " + t.position() + " / " + g.position());
        com.mmmo.skill.ThrownBlades.clear(t);
        g.discard();
        JobTraitGameTests.reset(t);
        helper.succeed();
    }

    /** 吟遊詩人: 勇の歌で攻撃力 +15%、歌っている間は自分の傷 −20%。安らぎの歌で少しずつ回復。 */
    @GameTest(template = "empty")
    public static void bardSongs(GameTestHelper helper) {
        ServerPlayer b = JobTraitGameTests.player(helper, "job_bard", ClassDefs.ARCHER, "bard");
        MmmoMob g = goblin(helper, new Vec3(2.5, 2, 5.5));
        double atk = b.getAttributeValue(Attributes.ATTACK_DAMAGE);
        var src = b.damageSources().playerAttack(b);
        T.near(JobSkills.outgoing(b, g, src), 1, 1e-6, "歌う前");
        SkillEffects.apply(b, SkillDefs.of("bard_valor"), HitGrade.LIGHT);
        T.near(JobSkills.songScale(b), 1 + JobSkills.SONG_BOOST, 1e-6, "調べの倍率");
        // 補正は足し算(2026-11-25): 吟遊詩人の攻撃 −10% と歌の +18% を足す
        double j = com.mmmo.playerclass.JobDefs.of("bard").stat(com.mmmo.playerclass.JobDef.STAT_ATTACK);
        T.near(b.getAttributeValue(Attributes.ATTACK_DAMAGE), atk / (1 + j) * (1 + j + 0.15 * (1 + JobSkills.SONG_BOOST)), 1e-3, "勇の歌の攻撃力(調べで +20%)");
        T.check(JobSkills.singing(b), "歌っていない");
        T.near(JobSkills.outgoing(b, g, src), JobSkills.SONG_SELF, 1e-6, "歌っている間の自分の傷");
        // 誰でも覚えられる歌にも効く(加速の歌の足 +15% → +18%)
        double move = b.getAttributeValue(Attributes.MOVEMENT_SPEED);
        SkillEffects.apply(b, SkillDefs.of("song_haste"), HitGrade.LIGHT);
        T.near(b.getAttributeValue(Attributes.MOVEMENT_SPEED), move * (1 + com.mmmo.skill.SupportSkills.HASTE_MOVE * (1 + JobSkills.SONG_BOOST)), 1e-4, "加速の歌に調べが効かない");
        b.setHealth(b.getMaxHealth() * 0.5F);
        float hp = b.getHealth();
        SkillEffects.apply(b, SkillDefs.of("bard_calm"), HitGrade.LIGHT);
        helper.runAfterDelay(25, () -> {
            T.check(b.getHealth() > hp, "安らぎの歌で戻らない");
            g.discard();
            JobTraitGameTests.reset(b);
            helper.succeed();
        });
    }

    /** 魔剣士: 杖で魔法の刃の型になり、属性が切り替わる。斬撃に属性の状態異常が付き、同じ属性の敵へ上乗せ・3 つで共鳴。魔刃は呪文を放つ。 */
    @GameTest(template = "empty")
    public static void spellblade(GameTestHelper helper) {
        ServerPlayer m = JobTraitGameTests.player(helper, "job_spellblade", ClassDefs.MAGE, "spellblade");
        m.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.STAFF.get()));
        com.mmmo.playerclass.Progression.applyStats(m, false);
        T.near(m.getAttributeValue(ModAttributes.MAGIC_BLADE), JobSkills.element(m), 1e-6, "魔法の刃の印");
        T.check(WeaponTypes.blade(m), "魔法の刃の型にならない");
        int first = JobSkills.element(m);
        SkillEffects.apply(m, SkillDefs.of("blade_element"), HitGrade.LIGHT);
        T.check(JobSkills.element(m) == first % 3 + 1, "属性が切り替わらない");
        T.near(m.getAttributeValue(ModAttributes.MAGIC_BLADE), JobSkills.element(m), 1e-6, "切り替えた後の印");
        MmmoMob g = goblin(helper, new Vec3(2.5, 2, 5.5));
        {   // 魔装士(2026-12-08): 魔装化 3 段・段ごとの与える傷・魔装の盾で段が減る・開放で解ける
            var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(m);
            float max = (float) m.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA);
            magic.setMana(max);
            var src0 = m.damageSources().playerAttack(m);
            double base = JobSkills.outgoing(m, g, src0);
            T.check(SkillEffects.apply(m, SkillDefs.of("magi_arm"), HitGrade.LIGHT) == 1 && JobSkills.armStage(m) == 1, "魔装化 1 段");
            T.near(magic.getMana(), max * (1 - JobSkills.ARM_STEP_MANA), 0.5, "1 段目のマナ");
            T.check(JobSkills.armUp(m, SkillDefs.of("magi_arm")) && JobSkills.armStage(m) == 2, "魔装化 2 段");
            T.check(JobSkills.armUp(m, SkillDefs.of("magi_arm")) && JobSkills.armStage(m) == 3 && magic.getMana() < 0.5F, "魔装化 3 段(残りを全部)");
            T.near(JobSkills.outgoing(m, g, src0) - base, JobSkills.ARM_POWER * 3, 1e-6, "3 段の与える傷");
            T.check(m.getAttributeValue(ModAttributes.MAGIC_BLADE) >= 30, "魔装の段が見た目へ届かない");
            T.check(SkillEffects.apply(m, SkillDefs.of("magi_guard"), HitGrade.LIGHT) == 1 && JobSkills.armStage(m) == 2 && JobSkills.pacted(m), "魔装の盾");
            T.check(com.mmmo.skill.fx.Wards.active(m, com.mmmo.skill.fx.Wards.Style.MAGI), "魔装の盾の結晶の殻が張られない");
            T.check(JobSkills.pactHp(m, 10F) < 0, "魔装の盾の間にスキルのマナを体力で払える");
            // 魔装開放は前への光線(2026-12-10): 合図の大きさに段(この時 2)と光線の長さ(壁で止まる。forward × 段 = 8 まで)が入る
            java.util.List<com.mmmo.skill.fx.SkillFxPayload> sent = new java.util.ArrayList<>();
            com.mmmo.skill.fx.SkillFx.spy = sent::add;
            try {
                SkillEffects.apply(m, SkillDefs.of("magi_release"), HitGrade.HEAVY);
            } finally {
                com.mmmo.skill.fx.SkillFx.spy = null;
            }
            var torrent = sent.stream().filter(q -> q.kind() == com.mmmo.skill.fx.SkillFx.Kind.MIX && Math.round(q.angle()) == com.mmmo.skill.fx.SkillFx.Kind.MIX_TORRENT).findFirst().orElse(null);
            T.check(torrent != null && (int) (torrent.size() / com.mmmo.skill.fx.SkillFx.Kind.TORRENT_STAGE) == 2
                    && torrent.size() % com.mmmo.skill.fx.SkillFx.Kind.TORRENT_STAGE >= 1 - 1e-3
                    && torrent.size() % com.mmmo.skill.fx.SkillFx.Kind.TORRENT_STAGE <= SkillDefs.of("magi_release").forward() * 2 + 1e-3
                    && Math.abs(SkillDefs.of("magi_release").forward() - 4.0) < 1e-6, "魔装開放の光線の合図: " + torrent);
            T.check(!JobSkills.armed(m) && JobSkills.armStage(m) == 0, "魔装開放で解けない");
            magic.setMana(max);
            g.removeAllEffects();   // 開放の当たりで付いた状態異常を消す(この後の確かめのため)
            g.invulnerableTime = 0;   // 開放の当たりの無敵時間を消す
            g.setHealth(g.getMaxHealth());   // 開放の傷を戻す(2026-12-09: 残りが少ないと、この後の斬撃で共鳴の前に倒れて試験が落ちた)
        }
        var src = m.damageSources().playerAttack(m);
        // 呪文の強さは斬撃に掛けない。纏った属性と同じ状態異常の敵へ +ELEMENT_MATCH(2026-11-25)
        T.near(JobSkills.outgoing(m, g, src), 1, 1e-6, "状態異常の無い敵への斬撃");
        g.hurt(src, 1F);
        T.check(g.hasEffect(JobSkills.elementEffect(JobSkills.element(m))), "斬撃に属性の状態異常が付かない");
        T.near(JobSkills.outgoing(m, g, src), 1 + JobSkills.ELEMENT_MATCH, 1e-6, "同じ属性の状態異常の敵への斬撃");
        // 三属の共鳴: 3 つ付いた敵に斬撃が当たると、3 つが消えて爆発の傷
        g.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.mmmo.core.registry.ModEffects.BURN, 100));
        g.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.mmmo.core.registry.ModEffects.FREEZE, 100));
        g.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.mmmo.core.registry.ModEffects.SHOCK, 100));
        T.check(JobSkills.resonant(g), "3 つの状態異常が付かない");
        float hpBefore = g.getHealth();
        g.invulnerableTime = 0;
        g.hurt(src, 1F);
        T.check(!JobSkills.resonant(g) && !g.hasEffect(com.mmmo.core.registry.ModEffects.BURN), "共鳴で状態異常が消えない");
        T.check(hpBefore - g.getHealth() > 1F + 0.5F, "共鳴の爆発の傷が入らない: " + (hpBefore - g.getHealth()));
        g.setHealth(g.getMaxHealth());
        m.setYRot(0);
        int before = helper.getLevel().getEntitiesOfClass(com.mmmo.combat.shot.MagicBolt.class, m.getBoundingBox().inflate(4)).size();
        T.check(SkillEffects.apply(m, SkillDefs.of("blade_wave"), HitGrade.HEAVY) == 1, "魔刃の衝撃波が出ない");
        var waves = helper.getLevel().getEntitiesOfClass(com.mmmo.combat.shot.MagicBolt.class, m.getBoundingBox().inflate(4));
        T.check(waves.size() == before + 1 && waves.stream().anyMatch(w -> w.style() == com.mmmo.combat.shot.MagicBolt.STYLE_WAVE && w.pierce()
                && w.color() == JobSkills.ELEMENT_COLORS[JobSkills.element(m)]), "衝撃波の形と色");
        waves.forEach(net.minecraft.world.entity.Entity::discard);
        // 魔剣解放: 攻撃の速さの段と、通常攻撃の当たりごとの衝撃波
        double tier = m.getAttributeValue(ModAttributes.ATTACK_SPEED_TIER);
        JobSkills.onSwing(m, HitGrade.LIGHT);
        T.check(helper.getLevel().getEntitiesOfClass(com.mmmo.combat.shot.MagicBolt.class, m.getBoundingBox().inflate(4)).isEmpty(), "解放の前から衝撃波が出る");
        SkillEffects.apply(m, SkillDefs.of("blade_release"), HitGrade.HEAVY);
        T.check(JobSkills.released(m), "魔剣解放にならない");
        T.near(m.getAttributeValue(ModAttributes.ATTACK_SPEED_TIER), tier + JobSkills.RELEASE_ATTACK_TIER, 1e-6, "解放の攻撃の速さ");
        JobSkills.onSwing(m, HitGrade.LIGHT);
        var swing = helper.getLevel().getEntitiesOfClass(com.mmmo.combat.shot.MagicBolt.class, m.getBoundingBox().inflate(4));
        T.check(swing.size() == 1 && swing.get(0).style() == com.mmmo.combat.shot.MagicBolt.STYLE_WAVE, "解放の間の通常攻撃で衝撃波が出ない");
        swing.forEach(net.minecraft.world.entity.Entity::discard);
        // 魔剣士をやめると刃は消える
        JobTraitGameTests.reset(m);
        com.mmmo.playerclass.Progression.applyStats(m, false);
        T.check(m.getAttributeValue(ModAttributes.MAGIC_BLADE) == 0 && !WeaponTypes.blade(m), "やめても刃が残る");
        g.discard();
        helper.succeed();
    }

    /** 魔装の刃の脈打つ光(2026-12-09): 段ごとの光の模型があり、刃と同じ置き方で、刻印と樋の面を持つ。 */
    @GameTest(template = "empty")
    public static void magiGlowModels(GameTestHelper helper) {
        for (int s = 1; s <= 3; s++) {
            String json = read("/assets/mmmo/models/item/magi_glow_" + s + ".json"), blade = read("/assets/mmmo/models/item/magi_blade_" + s + ".json");
            T.check(json.contains("magi/glow_" + s + ".obj"), "光の模型 " + s + " の OBJ");
            T.check(json.substring(json.indexOf("\"display\"")).equals(blade.substring(blade.indexOf("\"display\""))), "光と刃の置き方が違う " + s);
            long faces = read("/assets/mmmo/models/item/magi/glow_" + s + ".obj").lines().filter(l -> l.startsWith("f ")).count();
            T.check(faces >= 2 * (1 + 3 * 2 + 1), "光の面が足りない " + s + ": " + faces);   // 表裏 × (芯 + 菱形と横線 3 組 + 樋)
        }
        helper.succeed();
    }

    private static String read(String path) {
        try (var in = NewJobGameTests.class.getResourceAsStream(path)) {
            T.check(in != null, path + " が無い");
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }
}
