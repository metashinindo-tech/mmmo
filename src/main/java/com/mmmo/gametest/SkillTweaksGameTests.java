package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.Goblin;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobDef;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.RareSkills;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.SkillEffects;
import com.mmmo.skill.summon.Necromancy;
import com.mmmo.skill.summon.Summons;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * スキルの直し(依頼者の指示 2026-11-24): 踏み込むスキルの通った線の敵、爆炎の通った線の敵、亡骸起こしのしまう・出す(合わせて 4 体)と 1 分、
 * 死霊の爆ぜの範囲、狂気 15 倍、雷の印 = ISB のライトニングボルト、魔法使いの初期 = 火炎弾・雷雨、ISB の呪文スキル、切り札の札。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SkillTweaksGameTests {

    private static ServerPlayer player(GameTestHelper helper, String name, String cls) {
        ServerPlayer p = T.fakePlayer(helper, name);
        p.getInventory().clearContent();
        Summons.clear(p);
        Necromancy.clear(p);
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, cls);
        Progression.setLevel(p, 30);
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        p.setHealth(p.getMaxHealth());
        return p;
    }

    private static Goblin goblin(GameTestHelper helper, double x, double z) {
        Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), (float) x, 2F, (float) z);
        g.setMobLevel(30);
        g.setHealth(g.getMaxHealth());
        return g;
    }

    @GameTest(template = "empty")
    public static void skillDefsTweaked(GameTestHelper helper) {
        SkillDef mark = SkillDefs.of("thunder_mark");
        T.check(SkillDef.SPELL.equals(mark.effect()) && "irons_spellbooks:lightning_bolt".equals(mark.spell()) && mark.spellLevel() == 8 && SkillEffects.spellOf(mark) != null, "雷の印がライトニングボルトでない");
        var mage = ClassDefs.of(ClassDefs.MAGE);
        T.check(mage.skills().equals(java.util.List.of("firebolt", "thunderstorm")), "魔法使いの初期: " + mage.skills());
        for (String id : new String[] {"thunderstorm", "shockwave", "blizzard", "ice_spikes", "sunbeam", "frostwave", "gust", "gravity_fissure"}) {
            SkillDef d = SkillDefs.of(id);
            T.check(d != null && SkillDef.SPELL.equals(d.effect()) && SkillEffects.spellOf(d) != null, "ISB の呪文のスキルが無い: " + id);
            if (!id.equals("thunderstorm")) T.check(mage.exclusive().contains(id), "魔法使いの専用に無い: " + id);
        }
        T.check(SkillDefs.of("gust").spellLevel() == 10 && SkillDefs.of("gravity_fissure").spellLevel() == 5 && SkillDefs.of("blizzard").spellLevel() == 8, "呪文のレベル");
        T.check(mage.exclusive().contains("icicle"), "氷柱が覚えられなくなった");
        T.check(RareSkills.MADNESS_SCALE == 15F, "狂気の倍率");
        T.check(Necromancy.LIFE == 60 * 20 && Necromancy.BURST_RADIUS >= 5 && SkillDefs.of("necro_burst").radius() >= 5F, "死霊の持続と爆ぜの範囲");
        // 呪文の強さは傷にだけ 1 回(2026-12-14): 雷雨は Iron's の効果(半径 20・強さで伸びる長さ)を使わず、10 秒・半径 8 マス・1 撃 = 段階 × P + 7
        T.check(com.mmmo.skill.SpellFlat.STORM_TICKS == 200 && com.mmmo.skill.SpellFlat.STORM_RADIUS == 8.0 && com.mmmo.skill.SpellFlat.stormAmplifier(8) == 15, "雷雨の長さ・半径・段階");
        T.near(com.mmmo.skill.SpellFlat.mult(30, 100, 100), 30, 1e-9, "傷の倍率(期限の内)");
        T.near(com.mmmo.skill.SpellFlat.mult(30, 100, 101), 1, 1e-9, "傷の倍率(期限の後)");
        T.check(com.mmmo.skill.SpellFlat.handles("irons_spellbooks:chain_lightning") && !com.mmmo.skill.SpellFlat.handles("irons_spellbooks:firebolt"), "P = 1 で唱える呪文");
        ServerPlayer storm = player(helper, "storm_mage", ClassDefs.MAGE);
        var power = storm.getAttribute(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.SPELL_POWER);
        power.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(com.mmmo.Mmmo.id("test_storm_power"), 20.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        double before = power.getValue();
        Goblin near = goblin(helper, 2.5, 6.5), far = goblin(helper, 12.5, 2.5);   // 4 マス・10 マス
        for (Goblin g : new Goblin[] {near, far}) {
            g.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000000);
            g.setHealth(g.getMaxHealth());
        }
        SkillDef stormDef = SkillDefs.of("thunderstorm");
        T.check(SkillEffects.apply(storm, stormDef, com.mmmo.combat.hit.HitGrade.HEAVY) == 1, "雷雨を唱えられない");
        T.check(!storm.hasEffect(io.redspace.ironsspellbooks.registries.MobEffectRegistry.THUNDERSTORM), "Iron's の雷雨の効果が残った");
        T.near(power.getValue(), before, 1e-9, "唱えた後の呪文の強さが戻らない");
        float strike = io.redspace.ironsspellbooks.effect.ThunderstormEffect.getDamageFromAmplifier(15, storm);
        T.near(strike, 8 * SkillEffects.spellOf(stormDef).getEntityPowerMultiplier(storm) + 7, 1e-3, "雷雨の 1 撃(段階 × P + 7)");
        // 唱えた中で当たる呪文(冷気光線)も傷は本当の P(倍率は唱える前に置く。2026-12-14 の総点検で見つけた不具合)
        ServerPlayer frost = player(helper, "frost_mage", ClassDefs.MAGE);
        frost.moveTo(helper.absoluteVec(new Vec3(8.5, 2, 2.5)));
        frost.getAttribute(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.SPELL_POWER).addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(com.mmmo.Mmmo.id("test_frost_power"), 20.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        Goblin iced = goblin(helper, 8.5, 6.5);
        frost.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, iced.position().add(0, 0.8, 0));
        float icedHp = iced.getHealth();
        T.check(SkillEffects.apply(frost, SkillDefs.of("ray_of_frost"), com.mmmo.combat.hit.HitGrade.HEAVY) == 1, "冷気光線を唱えられない");
        float iceHit = icedHp - iced.getHealth();
        T.check(!iced.isAlive() || iceHit > 5 * 18, "冷気光線の傷が P = 1 のまま: " + iceHit);
        helper.runAfterDelay(com.mmmo.skill.SpellFlat.STORM_GAP + 30, () -> {   // 稲妻は落ちてから 20 tick で当たる(Iron's の LightningStrike)
            float hit = near.getMaxHealth() - near.getHealth();
            T.check(hit > 0 && hit <= strike * 1.5F, "半径の内の敵への雷雨の傷 " + hit + "(1 撃 " + strike + ")");
            T.check(far.getHealth() >= far.getMaxHealth(), "半径 8 マスの外の敵に雷雨が当たった");
            helper.succeed();
        });
    }

    /** 踏み込む範囲の技(交差斬り): 踏み込みの始まりから今の所までの線の上の敵にも当たる(後ろになった敵も)。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void lungeHitsAlongPath(GameTestHelper helper) {
        ServerPlayer p = player(helper, "lunge_path", ClassDefs.KNIGHT);
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 7.5)));
        p.setYRot(0F);   // +z を向く
        Goblin behind = goblin(helper, 2.5, 4.5);   // 通った線の上(今は後ろ 3 ブロック)
        Goblin aside = goblin(helper, 6.5, 4.5);   // 線から 4 ブロック横
        SkillDef cross = SkillDefs.of("dual_cross");
        float hb = behind.getHealth(), ha = aside.getHealth();
        SkillEffects.apply(p, cross, HitGrade.HEAVY);
        T.check(behind.getHealth() == hb, "線を通っていないのに後ろの敵に当たった");
        SkillEffects.pathFrom = helper.absoluteVec(new Vec3(2.5, 2, 1.5));
        try {
            SkillEffects.apply(p, cross, HitGrade.HEAVY);
        } finally {
            SkillEffects.pathFrom = null;
        }
        T.check(behind.getHealth() < hb, "通った線の上の敵に当たらない");
        T.check(aside.getHealth() == ha, "線から離れた敵に当たった");
        helper.succeed();
    }

    /** 爆炎: 狙った敵へ跳び、跳んだ線の上の敵も斬る。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void blazeRushHitsPath(GameTestHelper helper) {
        ServerPlayer p = player(helper, "rush_path", ClassDefs.KNIGHT);
        Goblin target = goblin(helper, 2.5, 11.5);
        Goblin mid = goblin(helper, 2.9, 5.5);
        float hm = mid.getHealth();
        Vec3 start = p.position();
        RareSkills.cast(helper.getLevel(), p, SkillDefs.of("blaze_rush"), HitGrade.HEAVY);
        T.check(p.position().distanceTo(start) > 6, "敵へ跳ばない: " + start + " → " + p.position());
        T.check(mid.getHealth() < hm, "跳んだ線の上の敵を斬らない");
        helper.succeed();
    }

    /** 亡骸起こし: 起こした者に向けて使うと全部しまい、次に使うと先に出る(起こす分と合わせて 4 体まで)。 */
    @GameTest(template = "empty", batch = "summoner", timeoutTicks = 100)
    public static void necroStoreAndRecall(GameTestHelper helper) {
        ServerPlayer p = player(helper, "necro_store", ClassDefs.SUMMONER);
        T.check(Progression.setJob(p, Necromancy.JOB, true) == JobDef.Problem.NONE, "死霊術師に就けない");
        for (int i = 0; i < 3; i++) goblin(helper, 4.5 + i, 4.5).hurt(p.damageSources().playerAttack(p), 100000F);
        T.check(Necromancy.raise(p, Necromancy.RANGE, Necromancy.MAX, 1.0, false) == 3 && Necromancy.army(p).size() == 3, "起こせない");
        // 起こした者に向けて使える(しまう)
        var first = Necromancy.army(p).get(0);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, first.getBoundingBox().getCenter());
        T.check(Necromancy.aimedOwn(p) != null && Necromancy.check(p, SkillDefs.of("necro_raise")) == null, "起こした者に向けて使えない");
        T.check(Necromancy.cast(helper.getLevel(), p, SkillDefs.of("necro_raise"), HitGrade.HEAVY) == 3 && Necromancy.army(p).isEmpty() && Necromancy.stored(p) == 3, "しまえない");
        // 亡骸が 2 つあっても、しまった 3 体が先に出て、合わせて 4 体まで
        p.setXRot(-80F);
        for (int i = 0; i < 2; i++) goblin(helper, 4.5 + i, 6.5).hurt(p.damageSources().playerAttack(p), 100000F);
        T.check(Necromancy.check(p, SkillDefs.of("necro_raise")) == null, "しまった者を出せない");
        T.check(Necromancy.cast(helper.getLevel(), p, SkillDefs.of("necro_raise"), HitGrade.HEAVY) == 4 && Necromancy.army(p).size() == Necromancy.MAX && Necromancy.stored(p) == 0, "合わせて 4 体にならない: " + Necromancy.army(p).size());
        T.check(Necromancy.corpsesNear(p, Necromancy.RANGE) == 1, "亡骸を使いすぎた");
        Necromancy.clear(p);
        helper.succeed();
    }

    /** 切り札の一閃: 光る札(弾の見た目)。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aceCardThrowsCards(GameTestHelper helper) {
        ServerPlayer p = player(helper, "ace_card", ClassDefs.ARCHER);
        SkillEffects.apply(p, SkillDefs.of("ace_card"), HitGrade.HEAVY);
        var bolts = helper.getLevel().getEntitiesOfClass(MagicBolt.class, p.getBoundingBox().inflate(4));
        T.check(bolts.size() == 3 && bolts.stream().allMatch(b -> b.style() == MagicBolt.STYLE_CARD), "札が 3 枚飛ばない: " + bolts.size());
        bolts.forEach(MagicBolt::discard);
        helper.succeed();
    }
}
