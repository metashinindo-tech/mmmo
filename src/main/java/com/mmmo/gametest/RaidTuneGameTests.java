package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.CraterDragon;
import com.mmmo.mob.kinds.FrostWyvern;
import com.mmmo.mob.kinds.MaskOwl;
import com.mmmo.mob.kinds.StarRam;
import com.mmmo.mob.prop.Meteor;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * レイドボスの調整(2026-11-26。依頼者の指示): 梟と羊の構え(予兆の赤が満ちるまで)を 6 割に、耳の仮面のまま何もしなくなる不具合、火口の竜の大隕石。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RaidTuneGameTests {

    private RaidTuneGameTests() {}

    private static void windups(MmmoMob m, float scale, String who) {
        int seen = 0;
        for (Move mv : m.moveGoal().moves()) {
            var row = MoveTimings.of(m.kindId(), mv.anim(), null);
            T.check(row != null, who + " " + mv.id + " が時刻の表に無い");
            int table = row.windup();
            int want = table == 0 || scale == 1F ? table : Math.max(1, Math.round(table * scale));
            T.check(mv.timing(m).windup() == want, who + " " + mv.id + " の構え: " + mv.timing(m).windup() + " / 表 " + table);
            T.check(mv.timing(m).active() == row.active() && mv.timing(m).recover() == row.recover(), who + " " + mv.id + " の発動・硬直の長さが変わった");
            if (table > 0) seen++;
        }
        T.check(seen >= 5, who + " の技が少ない: " + seen);
    }

    /** 梟と羊: レイドの間だけ構えが表の 6 割(0 の物は 0 のまま。発動の長さは変えない)。レイドでない時と、他のボス(飛竜)は表のまま。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void raidWindupOfOwlAndRam(GameTestHelper helper) {
        MaskOwl owl = helper.spawnWithNoFreeWill(ModEntityTypes.MASK_OWL.get(), 2.5F, 2F, 2.5F);
        StarRam ram = helper.spawnWithNoFreeWill(ModEntityTypes.STAR_RAM.get(), 6.5F, 2F, 2.5F);
        FrostWyvern wyv = helper.spawnWithNoFreeWill(ModEntityTypes.FROST_WYVERN.get(), 2.5F, 2F, 6.5F);
        windups(owl, 1F, "梟");
        windups(ram, 1F, "羊");
        owl.startRaid(4);
        ram.startRaid(4);
        wyv.startRaid(4);
        T.check(MaskOwl.RAID_WINDUP == 0.6F && StarRam.RAID_WINDUP == 0.6F, "倍率");
        windups(owl, MaskOwl.RAID_WINDUP, "梟(レイド)");
        windups(ram, StarRam.RAID_WINDUP, "羊(レイド)");
        windups(wyv, 1F, "飛竜(レイド)");
        for (MmmoMob m : helper.getLevel().getEntitiesOfClass(MmmoMob.class, new net.minecraft.world.phys.AABB(owl.blockPosition()).inflate(24))) m.discard();
        helper.succeed();
    }

    /**
     * 耳の仮面: 誰も音を立てないと見失う(動けない)。その間も 20 秒(MASK_TIME)で別の仮面へ替わる(前は替わらず、耳のまま何もしなくなった)。
     * 殴った人は音を立てた扱いになる。
     */
    @GameTest(template = "empty", timeoutTicks = MaskOwl.MASK_TIME + 60, batch = "owl_ear_lost")
    public static void earMaskSwapsWhileLost(GameTestHelper helper) {
        ServerPlayer pl = T.fakePlayer(helper, "owl_ear");
        MaskOwl o = helper.spawnWithNoFreeWill(ModEntityTypes.MASK_OWL.get(), 2.5F, 2F, 2.5F);
        helper.runAfterDelay(2, () -> {
            o.startRaid(1);
            o.wearForTest(MaskOwl.Mask.EAR);
        });
        helper.runAfterDelay(6, () -> {
            T.check(o.mask() == MaskOwl.Mask.EAR && !o.canAct(), "音が無いのに見失わない");
            T.check(!o.heard(pl.getUUID()), "殴る前から聞こえている");
            o.hurt(helper.getLevel().damageSources().playerAttack(pl), 1F);
            T.check(o.heard(pl.getUUID()), "殴った人の音を聞かない");
        });
        helper.runAfterDelay(MaskOwl.MASK_TIME + 12, () -> {
            T.check(o.mask() != null && o.mask() != MaskOwl.Mask.EAR, "見失ったまま仮面が替わらない: " + o.mask());
            o.discard();
            helper.succeed();
        });
    }

    /**
     * 火口の竜の大隕石(Modular Staves のレーヴァテインのメテオを移した物): 技と時刻の表がある。落ちる時間は式どおり。
     * 当たりの半径の中の相手は傷を受け、外は受けない。地形は壊れず、火も置かれない。隣の試験の生き物を巻き込まないよう、1 つだけの組で走らせる。
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "great_meteor")
    public static void greatMeteorFallsAndHits(GameTestHelper helper) {
        var level = helper.getLevel();
        CraterDragon d = helper.spawnWithNoFreeWill(ModEntityTypes.CRATER_DRAGON.get(), 2.5F, 2F, 2.5F);
        d.startRaid(2);
        Move great = d.moveGoal().moves().stream().filter(mv -> mv.id.equals("raid_great_meteor")).findFirst().orElse(null);
        T.check(great != null, "大隕石の技が無い");
        var tm = MoveTimings.of(CraterDragon.ID, "raid_great_meteor", null);
        T.check(tm.windup() == CraterDragon.GREAT_WINDUP && great.timing(d).windup() == CraterDragon.GREAT_WINDUP, "大隕石の時刻");
        T.near(CraterDragon.greatFalloff(0), 1.0, 1e-6, "真ん中");
        T.near(CraterDragon.greatFalloff(Meteor.RADIUS / 2), 0.75, 1e-6, "半分");
        T.near(CraterDragon.greatFalloff(Meteor.RADIUS), 0.5, 1e-6, "端");
        Vec3 at = helper.absoluteVec(new Vec3(12.5, 2, 2.5));
        BlockPos ground = BlockPos.containing(at).below();
        var groundWas = level.getBlockState(ground);
        Pig in = helper.spawnWithNoFreeWill(EntityType.PIG, 16.5F, 2F, 2.5F);                    // 4 ブロック
        Pig out = helper.spawnWithNoFreeWill(EntityType.PIG, 12.5F - 4F - Meteor.RADIUS - 4F, 2F, 2.5F);   // 着弾点から 30(途中で in に当たって爆発しても 34)
        Meteor me = d.dropMeteor(level, at);
        T.check(me != null && Math.abs(me.getY() - Meteor.startY(level, at, CraterDragon.GREAT_DROP)) < 1e-6, "大隕石が出ない");
        int fall = Meteor.fallTicks(me.getY() - at.y);
        T.check(fall > 20 && fall < CraterDragon.GREAT_WINDUP, "落ちる時間: " + fall);
        long t0 = level.getGameTime();
        helper.onEachTick(() -> {
            if (!me.isRemoved()) return;
            long took = level.getGameTime() - t0;
            T.check(took <= fall + 1 && took >= fall - 8, "落ちた時刻: " + took + " / " + fall);   // 途中で相手に当たると少し早い
            T.check(!in.isAlive() || in.getHealth() < in.getMaxHealth(), "半径の中の相手に当たらない");
            T.check(out.isAlive() && out.getHealth() == out.getMaxHealth(), "半径の外の相手に当たった");
            T.check(level.getBlockState(ground).equals(groundWas), "地形が壊れた");
            for (BlockPos p : BlockPos.betweenClosed(ground.offset(-8, 0, -8), ground.offset(8, 3, 8)))
                T.check(!level.getBlockState(p).is(Blocks.FIRE), "火が置かれた");
            in.discard();
            out.discard();
            d.discard();
            helper.succeed();
        });
    }
}
