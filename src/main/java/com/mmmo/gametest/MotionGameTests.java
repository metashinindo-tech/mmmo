package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeelDefs;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitStop;
import com.mmmo.combat.motion.MmmoAttackAnimation;
import com.mmmo.combat.motion.MotionTiming;
import com.mmmo.combat.motion.Motions;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import yesman.epicfight.api.animation.AnimationManager;
import yesman.epicfight.api.animation.AnimationPlayer;
import yesman.epicfight.api.animation.Animator;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * モーション導入の検証: tools/ で作った動きが Epic Fight に登録され、サーバーで再生でき、動きの表の時刻に当たる。
 * プレイヤーの模擬(mock)には Epic Fight の体が付かない(KNOWHOW §8)ので、同じ人型の骨組みを持つハスクで確かめる。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MotionGameTests {

    private static final String SWORD_COMBO1 = "biped/combat/sword_combo1";
    /** 当たりの時刻とヒットストップを見る攻撃。自作の攻撃の動きは無くなったので、繋ぎの後に当たる Epic Fight の剣の強攻撃(Sweeping Edge)で見る。 */
    private static final String OWN_ATTACK = "biped/combat/sword_heavy";
    /** 攻撃する側と的の間(ブロック)。剣先が届き、体は重ならない距離。 */
    private static final float DISTANCE = 1.3F;
    private static final float EPS = 1.0E-3F;

    /** 動きの表が読めて、時刻が tick に揃っている。 */
    @GameTest(template = "empty")
    public static void motionTableLoads(GameTestHelper helper) {
        T.check(!MotionTiming.table().isEmpty(), "動きの表が空(tools/gen_player_motions.py を実行)");
        MotionTiming m = MotionTiming.get(SWORD_COMBO1);
        T.check(m != null, SWORD_COMBO1 + " が動きの表に無い");
        T.check(m.kind() == MotionTiming.Kind.ATTACK && m.grade() == HitGrade.LIGHT, "種類と段階: " + m);
        for (MotionTiming t : MotionTiming.table().values()) {
            // 借りた動き(source)は元の時刻のまま(0.05 の倍数とは限らない)
            if (t.source() == null) for (float v : new float[] {t.transition(), t.antic(), t.preDelay(), t.contact(), t.recovery(), t.total()})
                T.near(v / MotionTiming.TICK, Math.round(v / MotionTiming.TICK), 1e-3, t.name() + " の時刻 " + v + " は 0.05 の倍数");
            if (t.kind() == MotionTiming.Kind.ATTACK)
                T.check(t.hitStartTick() < t.hitEndTick() && t.hitEndTick() <= t.recoveryTick() && t.recoveryTick() <= t.totalTicks(), t.name() + " の tick の順");
        }
        helper.succeed();
    }

    /** 壊れた表は、その行だけ読み飛ばす(起動を止めない)。 */
    @GameTest(template = "empty")
    public static void brokenMotionRowIsSkipped(GameTestHelper helper) {
        var root = com.google.gson.JsonParser.parseString("""
                {"motions": [
                  {"name": "ok", "kind": "attack", "grade": "heavy", "transition": 0.05, "antic": 0.1, "pre_delay": 0.2, "contact": 0.3, "recovery": 0.4, "total": 0.6},
                  {"name": "bad_order", "kind": "attack", "grade": "light", "transition": 0.05, "antic": 0.1, "pre_delay": 0.5, "contact": 0.3, "recovery": 0.4, "total": 0.6},
                  {"name": "no_total", "kind": "static", "grade": "light", "transition": 0.05},
                  "行ではない",
                  {"name": "pose", "kind": "static", "grade": "light", "transition": 0.1, "total": 1.0}
                ]}""");
        var table = MotionTiming.parse(root);
        T.check(table.size() == 2 && table.containsKey("ok") && table.containsKey("pose"), "読めた行: " + table.keySet());
        T.check(table.get("ok").grade() == HitGrade.HEAVY && table.get("ok").hitStartTick() == 4 && table.get("ok").hitEndTick() == 6, "ok の中身: " + table.get("ok"));
        T.check(MotionTiming.parse(com.google.gson.JsonParser.parseString("[]")).isEmpty(), "形の違う表は空として扱う");
        helper.succeed();
    }

    /** 剣(通常の段・ダッシュ・空中・強攻撃)と杖(通常の段・ダッシュ・空中)は Epic Fight の動きをそのまま読み、命中の音と粒子は自作の物(Epic Fight の物を出さない)。 */
    @GameTest(template = "empty")
    public static void swordUsesEpicFightMotions(GameTestHelper helper) {
        String[][] pairs = {
                {"biped/combat/sword_combo1", "epicfight:biped/combat/sword_auto1"}, {"biped/combat/sword_combo2", "epicfight:biped/combat/sword_auto2"},
                {"biped/combat/sword_combo3", "epicfight:biped/combat/sword_auto3"}, {"biped/combat/sword_dash", "epicfight:biped/combat/sword_dash"},
                {"biped/combat/sword_air", "epicfight:biped/combat/sword_airslash"}, {"biped/combat/sword_heavy", "epicfight:biped/skill/sweeping_edge"},
                {"biped/combat/staff_combo1", "epicfight:biped/combat/trident_auto1"}, {"biped/combat/staff_combo2", "epicfight:biped/combat/trident_auto2"},
                {"biped/combat/staff_combo3", "epicfight:biped/combat/trident_auto3"}, {"biped/combat/staff_dash", "epicfight:biped/combat/longsword_dash"},
                {"biped/combat/staff_air", "epicfight:biped/combat/longsword_airslash"}};
        for (String[] p : pairs) {
            MotionTiming m = MotionTiming.get(p[0]);
            T.check(m != null && p[1].equals(m.source()), p[0] + " の source: " + (m == null ? null : m.source()));
            StaticAnimation anim = Motions.get(p[0]).get();
            T.check(anim instanceof MmmoAttackAnimation, p[0] + " が自作の攻撃の型で登録されていない");
            net.minecraft.resources.ResourceLocation src = net.minecraft.resources.ResourceLocation.parse(p[1]);
            T.check(anim.getLocation().equals(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(src.getNamespace(), "animmodels/animations/" + src.getPath() + ".json")),
                    p[0] + " の動きのファイルの場所: " + anim.getLocation());
            T.check(T.class.getResourceAsStream("/assets/mmmo/animmodels/animations/" + p[0] + ".json") == null, p[0] + " の自作の動きのファイルが残っている");
            T.check(anim.getAnimationClip().hasJointTransform("Tool_R"), p[0] + " の Epic Fight の動きのデータが読めない");
        }
        helper.succeed();
    }

    /** 表に載っている動きは全部 Epic Fight に登録され、サーバーで動きのデータ(骨ごとのキー)が読める。 */
    @GameTest(template = "empty")
    public static void motionsAreRegisteredInEpicFight(GameTestHelper helper) {
        for (MotionTiming m : MotionTiming.table().values()) {
            AnimationManager.AnimationAccessor<? extends StaticAnimation> acc = Motions.get(m.name());
            T.check(acc != null, m.name() + " が登録されていない");
            T.check(AnimationManager.byKey(Mmmo.id(m.name())) == acc, m.name() + " を Epic Fight の一覧から引けない");
            StaticAnimation anim = acc.get();
            T.check(anim != null, m.name() + " の実体が無い");
            T.check((m.kind() == MotionTiming.Kind.ATTACK) == (anim instanceof MmmoAttackAnimation), m.name() + " の種類が表と違う: " + anim.getClass().getSimpleName());
            T.check(Motions.timingOf(acc.registryName()) == m, m.name() + " から時刻の表を引けない");
            // 専用サーバーの Epic Fight は、攻撃以外の動きの骨のデータを読まない(攻撃は全部、行動は Root だけ)。骨と長さは攻撃で確かめる。
            // 攻撃以外の長さは tools/check_data.py が動きのファイルと表を突き合わせる
            if (m.kind() != MotionTiming.Kind.ATTACK) continue;
            // 当てる手の骨(双剣士の左手の段は Tool_L。2026-11-17)
            String tool = "left".equals(MotionTiming.hand(m.name())) ? "Tool_L" : "Tool_R";
            T.check(anim.getAnimationClip().hasJointTransform(tool) && anim.getAnimationClip().hasJointTransform("Root"), m.name() + " の動きのデータに骨が無い");
            T.near(anim.getTotalTime(), m.total(), 1e-3, m.name() + " の長さ(動きのファイルと表)");
        }
        helper.succeed();
    }

    /**
     * 自作の攻撃の動きをサーバーで再生すると、動きの表の「当たりの始まり〜終わり」の間に的へ当たる。
     * 当たった瞬間に共通の打撃演出が走り、段階の定義どおりの長さだけ動きが止まって、その後に再開する。
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "motion")
    public static void attackMotionHitsAtTableTime(GameTestHelper helper) {
        MotionTiming m = MotionTiming.get(OWN_ATTACK);
        int stop = HitFeelDefs.of(m.grade()).stopTicks();

        Husk attacker = helper.spawnWithNoFreeWill(EntityType.HUSK, 6.5F, 2F, 5.5F);
        Husk target = helper.spawnWithNoFreeWill(EntityType.HUSK, 6.5F, 2F, 5.5F + DISTANCE);
        attacker.setNoGravity(true);
        target.setNoGravity(true);
        attacker.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        attacker.lookAt(EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        attacker.setYBodyRot(attacker.getYRot());
        attacker.setYHeadRot(attacker.getYRot());
        // 同じ陣営(不死)同士は、狙っている相手にだけ当たる(Epic Fight の MobPatch.isTargetInvulnerable)
        attacker.setTarget(target);

        float full = target.getHealth();
        float[] hitAt = {-1F}, heldAt = {-1F};
        long[] hitTick = {-1L};

        // 装備の反映(Epic Fight の武器の当たり判定の切り替え)を待ってから再生する
        helper.runAfterDelay(5, () -> {
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(attacker, LivingEntityPatch.class);
            T.check(patch != null, "ハスクに Epic Fight の体が付いていない");
            patch.playAnimationSynchronized(Motions.get(OWN_ATTACK), 0F);
        });
        helper.onEachTick(() -> {
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(attacker, LivingEntityPatch.class);
            if (patch == null) return;
            AnimationPlayer player = patch.<Animator>getAnimator().getPlayerFor(null);
            boolean playing = player.getAnimation() != null && player.getAnimation().get() instanceof MmmoAttackAnimation;
            if (hitTick[0] < 0) {
                if (target.getHealth() < full) {
                    T.check(playing, "当たった時に自作の動きを再生していない");
                    hitTick[0] = helper.getTick();
                    hitAt[0] = player.getElapsedTime();
                    T.check(HitStop.isStopped(attacker) && HitStop.isStopped(target), "当たったのにヒットストップが掛かっていない");
                }
            } else if (helper.getTick() == hitTick[0] + stop && playing) {
                heldAt[0] = player.getElapsedTime();
            }
        });
        helper.succeedWhen(() -> {
            if (hitTick[0] < 0) throw new GameTestAssertException("まだ当たっていない");
            T.between(hitAt[0], m.preDelay() - EPS, m.contact() + MotionTiming.TICK + EPS, "当たった時の動きの時刻(表: " + m.preDelay() + "〜" + m.contact() + ")");
            if (helper.getTick() < hitTick[0] + stop + 3) throw new GameTestAssertException("ヒットストップの後を待っている");
            T.near(heldAt[0], hitAt[0], EPS, "ヒットストップの間(" + stop + " tick)は動きが進まない");
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(attacker, LivingEntityPatch.class);
            AnimationPlayer player = patch.<Animator>getAnimator().getPlayerFor(null);
            boolean moved = !(player.getAnimation().get() instanceof MmmoAttackAnimation) || player.getElapsedTime() > hitAt[0] + EPS;
            T.check(moved, "ヒットストップの後に動きが再開していない");
            T.check(!HitStop.isStopped(attacker) && !HitStop.isStopped(target), "ヒットストップが解けていない");
            Mmmo.LOGGER.info("モーション導入検証: {} は動きの時刻 {} 秒で命中(表 {}〜{} 秒)、ヒットストップ {} tick", m.name(), hitAt[0], m.preDelay(), m.contact(), stop);
        });
    }
}
