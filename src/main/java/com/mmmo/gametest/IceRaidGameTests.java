package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.FrostWyvern;
import com.mmmo.mob.prop.IceProp;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 氷晶の飛竜のレイドの大技(2026-11-25。依頼者の選択: 氷結の檻 = 仲間が檻を壊して救出、凍てつく星 = 星を壊す)。
 * 檻: 閉じ込める人数・檻の体力・中の人は檻が守る・プレイヤーが壊すと出られる・時間切れで消える。
 * 星: 体力・敵の技では減らない・壊すと飛竜が崩れる・時間切れで消える(絶対零度)。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IceRaidGameTests {

    private IceRaidGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void frostWyvernCageAndStar(GameTestHelper helper) {
        T.check(FrostWyvern.cageCount(0) == 0 && FrostWyvern.cageCount(1) == 1 && FrostWyvern.cageCount(2) == 1 && FrostWyvern.cageCount(3) == 1
                && FrostWyvern.cageCount(6) == 2 && FrostWyvern.cageCount(9) == 3 && FrostWyvern.cageCount(12) == 4, "檻に閉じ込める人数");
        ServerLevel level = helper.getLevel();
        FrostWyvern w = helper.spawnWithNoFreeWill(ModEntityTypes.FROST_WYVERN.get(), 3.5F, 2F, 3.5F);
        w.startRaid(3);
        T.check(w.moveGoal().moves().stream().anyMatch(m -> m.id.equals("raid_cage")) && w.moveGoal().moves().stream().anyMatch(m -> m.id.equals("raid_star")), "レイドの大技が無い");
        ServerPlayer a = T.fakePlayer(helper, "ice_raid_a"), b = T.fakePlayer(helper, "ice_raid_b");
        a.moveTo(w.getX() + 4, w.getY(), w.getZ(), 0F, 0F);
        b.moveTo(w.getX() + 6, w.getY(), w.getZ(), 0F, 0F);
        var ds = level.damageSources();
        // 檻: 閉じる → 中の人は檻が守る → 仲間が壊すと出られる
        IceProp cage = w.closeCage(level, a);
        T.check(cage != null && cage.isAlive() && cage.kind() == IceProp.CAGE && a.getUUID().equals(cage.held()) && w.cageCountNow() == 1, "檻が閉じない");
        T.near(cage.getMaxHealth(), w.getMaxHealth() * FrostWyvern.CAGE_HP / 3, w.getMaxHealth() * 1e-4, "檻の体力");
        T.check(IceProp.cageOf(a) == cage && IceProp.cageOf(b) == null, "閉じ込められた人");
        var hit = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(a, new net.neoforged.neoforge.common.damagesource.DamageContainer(ds.mobAttack(w), 5F));
        IceProp.onIncoming(hit);
        var free = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(b, new net.neoforged.neoforge.common.damagesource.DamageContainer(ds.mobAttack(w), 5F));
        IceProp.onIncoming(free);
        T.check(hit.isCanceled() && !free.isCanceled(), "檻の中の人が他の技の傷を受ける");
        T.check(!cage.hurt(ds.mobAttack(w), 5F) && cage.getHealth() == cage.getMaxHealth(), "敵の技で檻が減る");
        cage.hurt(ds.playerAttack(b), 1.0E6F);
        T.check(!cage.isAlive() && w.cageCountNow() == 0 && IceProp.cageOf(a) == null, "檻を壊しても出られない");
        // 檻: 時間切れで砕けて消える
        IceProp late = w.closeCage(level, a);
        late.tickCount = FrostWyvern.CAGE_LIFE;
        w.tickRaidIce(level);
        T.check(late.isRemoved() && w.cageCountNow() == 0, "時間切れの檻が残る");
        // 星: 敵の技では減らず、プレイヤーが壊すと飛竜が崩れる
        w.setStarSpot(w.position().add(6, 0, 0));
        IceProp star = w.raiseStar(level);
        T.check(star != null && w.starUp() && star.kind() == IceProp.STAR && star.life() == FrostWyvern.STAR_LIFE, "星が昇らない");
        T.near(star.getMaxHealth(), w.getMaxHealth() * FrostWyvern.STAR_HP, w.getMaxHealth() * 1e-4, "星の体力");
        // 星は空高くに現れて降ってくる(2026-11-26)
        net.minecraft.world.phys.Vec3 spot = w.position().add(6, 0, 0);
        T.near(star.getY(), spot.y + FrostWyvern.STAR_HIGH, 1e-6, "星の出る高さ");
        T.near(FrostWyvern.starHeight(Math.round(FrostWyvern.STAR_LIFE * FrostWyvern.STAR_DROP_AT)), FrostWyvern.STAR_FLOAT, 1e-6, "届く高さまで降りる時");
        T.near(FrostWyvern.starHeight(FrostWyvern.STAR_LIFE), 0, 1e-6, "着く時");
        for (int age = 1; age <= FrostWyvern.STAR_LIFE; age++) T.check(FrostWyvern.starHeight(age) < FrostWyvern.starHeight(age - 1), "星が降りない: " + age);
        star.tickCount = 150;
        w.tickRaidIce(level);
        T.near(star.getY(), spot.y + FrostWyvern.starHeight(150), 1e-6, "星の高さ(150)");
        T.check(!star.hurt(ds.mobAttack(w), 5F), "敵の技で星が減る");
        star.hurt(ds.playerAttack(b), 1.0E6F);
        T.check(!w.starUp() && w.isBroken(), "星を壊しても飛竜が崩れない");
        // 星: 時間切れで絶対零度(星は消える)
        IceProp second = w.raiseStar(level);
        second.tickCount = FrostWyvern.STAR_LIFE;
        w.tickRaidIce(level);
        T.check(!w.starUp() && second.isRemoved(), "時間切れの星が残る");
        w.discard();
        helper.succeed();
    }
}
