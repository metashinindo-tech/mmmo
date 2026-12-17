package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.loot.BossCards;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.MaskOwl;
import com.mmmo.world.MaskOwlNight;
import com.mmmo.world.WorldLayout;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 仮面の大梟(エルダ大森林の夜の主)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MaskOwlGameTests {

    /** 技 12 種(耳の背後へを足した: 2026-11-26)+ 咆哮の時刻が表にある。カードの能力。夜の出現と虚ろの森の内外。 */
    @GameTest(template = "empty", batch = "moth_swarm")
    public static void maskOwlRules(GameTestHelper helper) {
        MaskOwl o = helper.spawnWithNoFreeWill(ModEntityTypes.MASK_OWL.get(), 4.5F, 2F, 4.5F);
        T.check(o.moveGoal().moves().size() == 13, "技の数: " + o.moveGoal().moves().size());
        for (Move mv : o.moveGoal().moves()) T.check(MoveTimings.of(MaskOwl.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        T.check(BossCards.LINES.get(BossCards.OWL) != null && BossCards.LINES.get(BossCards.OWL).size() == 2, "カードの能力が無い");
        T.check(BossCards.owlMult(true) > 1F && BossCards.owlMult(false) == 1F, "しゃがみの上乗せ");
        T.check(MaskOwlNight.canAppear(true, 5, -1, false) && !MaskOwlNight.canAppear(false, 5, -1, false), "夜だけ");
        WorldLayout.Zone z = MaskOwlNight.zone();
        T.check(z != null, "虚ろの森の狩場が無い");
        T.check(MaskOwlNight.inZone(z.x(), z.z()) && !MaskOwlNight.inZone(z.x() + z.radius() + 5, z.z()), "虚ろの森の内外");
        o.discard();
        helper.succeed();
    }

    /** 仮面を付けている間の傷は仮面が受け、体は減らない。割れると素顔になり体に傷が入る。5 枚とも割れると第二形態(空洞の顔)。 */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "moth_swarm")
    public static void maskOwlMasksBreakToHollow(GameTestHelper helper) {
        ServerPlayer pl = T.fakePlayer(helper, "owl_hit");
        DamageSource src = helper.getLevel().damageSources().playerAttack(pl);
        MaskOwl o = helper.spawnWithNoFreeWill(ModEntityTypes.MASK_OWL.get(), 4.5F, 2F, 4.5F);
        helper.runAfterDelay(2, () -> {
            MaskOwl.Mask first = o.mask();
            T.check(first != null, "仮面を付けていない");
            float body = o.getHealth(), hp = o.maskHp(first);
            o.invulnerableTime = 0;
            T.check(o.hurt(src, 5F), "傷が入らない");
            T.check(o.getHealth() == body, "仮面を付けているのに体が減った");
            T.check(o.maskHp(first) < hp, "仮面の体力が減らない");
            o.damageMask(o.maskHp(first) + 1F);
            T.check(o.maskBroken(first) && o.mask() == null, "仮面が割れて素顔にならない");
            o.invulnerableTime = 0;
            o.hurt(src, 5F);
            T.check(o.getHealth() < body, "素顔なのに体に傷が入らない");
            T.check(o.phase() == 1, "1 枚で第二形態になった");
        });
        // 付け替えの技が出せなくても(動かない敵 = 技を出さない)、素顔の時間の後に次の仮面を付ける(2026-11-27: 帯が止まった)
        helper.runAfterDelay(2 + MaskOwl.BARE_TICKS + MaskOwl.SWAP_WAIT + 20, () -> {
            T.check(o.mask() != null, "素顔のまま次の仮面を付けない");
            for (MaskOwl.Mask m : MaskOwl.Mask.values()) {
                if (o.maskBroken(m)) continue;
                o.wearForTest(m);
                o.damageMask(o.maskHp(m) + 1F);
            }
            T.check(o.allBroken(), "全部割れない");
            T.check(o.phase() == 2 && o.mask() == null, "第二形態の空洞の顔にならない");
            o.discard();
            helper.succeed();
        });
    }

    /** 嘘の仮面で分身が 2 体出て、体力(CLONE_HP)が尽きると消える。仮面を替えると残りも消える。 */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "moth_swarm")
    public static void maskOwlLieClones(GameTestHelper helper) {
        ServerPlayer pl = T.fakePlayer(helper, "owl_lie");
        DamageSource src = helper.getLevel().damageSources().playerAttack(pl);
        MaskOwl o = helper.spawnWithNoFreeWill(ModEntityTypes.MASK_OWL.get(), 4.5F, 2F, 4.5F);
        helper.runAfterDelay(2, () -> {
            o.wearForTest(MaskOwl.Mask.LIE);
            T.check(o.clones().size() == MaskOwl.CLONES, "分身の数: " + o.clones().size());
            MaskOwl c = o.clones().get(0);
            T.check(c.isClone(), "分身の印が無い");
            T.near(c.getMaxHealth(), MaskOwl.CLONE_HP, 1e-3, "分身の体力");
            c.hurt(src, 1F);
            T.check(!c.isRemoved() && Math.abs(c.getHealth() - (MaskOwl.CLONE_HP - 1F)) < 1e-3, "分身が一撃で消える: " + c.getHealth());
            c.hurt(src, MaskOwl.CLONE_HP);
            T.check(c.isRemoved(), "体力が尽きても分身が消えない");
            MaskOwl other = o.clones().get(0);
            o.wearForTest(MaskOwl.Mask.EAR);
            T.check(other.isRemoved(), "仮面を替えても分身が残る");
            o.discard();
            helper.succeed();
        });
    }
}
