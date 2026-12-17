package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.GearData;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.kinds.BeetleQueen;
import com.mmmo.mob.kinds.BlightedSpirit;
import com.mmmo.mob.kinds.GaleWarden;
import com.mmmo.mob.kinds.HollowKnight;
import com.mmmo.mob.kinds.MossWolfKing;
import com.mmmo.mob.kinds.WalkingAncient;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ボスの大きさ(依頼者の決定 2026-11-13: 1.5 倍。当たり判定・技の範囲・エフェクト)と、装備の耐久のバニラのゲージ。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BossSizeGameTests {

    /** 当たり判定は元の大きさの 1.5 倍、技の範囲も 1.5 倍、エフェクトはボスだけ大きい。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void bossesAreBigger(GameTestHelper helper) {
        double k = MmmoMob.BOSS_GROW;
        T.near(k, 1.5, 1e-9, "倍率");
        Object[][] base = {{ModEntityTypes.GALE_WARDEN.get(), 2.2, 3.4}, {ModEntityTypes.BLIGHTED_SPIRIT.get(), 2.4, 3.6}, {ModEntityTypes.MOSS_WOLF_KING.get(), 1.75, 2.0},
                {ModEntityTypes.WALKING_ANCIENT.get(), 2.4, 5.1}, {ModEntityTypes.HOLLOW_KNIGHT.get(), 0.9, 2.75}, {ModEntityTypes.BEETLE_QUEEN.get(), 2.2, 1.5},
                {ModEntityTypes.FROST_WYVERN.get(), 2.0, 1.6}, {ModEntityTypes.GLACIER_WORM.get(), 2.4, 2.4},
                {ModEntityTypes.SNOW_LEOPARD_QUEEN.get(), 1.4, 1.5}, {ModEntityTypes.ICE_APE_KING.get(), 1.9, 3.6}, {ModEntityTypes.COIN_AGENT.get(), 0.8, 2.5},
                {ModEntityTypes.COIN_SERPENT.get(), 2.0, 2.0}};
        for (Object[] b : base) {
            EntityType<?> t = (EntityType<?>) b[0];
            T.near(t.getWidth(), (double) b[1] * k, 1e-4, t + " の幅");
            T.near(t.getHeight(), (double) b[2] * k, 1e-4, t + " の高さ");
        }
        T.near(MossWolfKing.BITE_R, 4.0 * k, 1e-9, "王の噛みつき");
        T.near(GaleWarden.STORM_R, 10 * k, 1e-9, "番人の嵐");
        T.near(BlightedSpirit.BLOOM_OUT, 13 * k, 1e-9, "精霊の開花");
        T.near(WalkingAncient.TOPPLE_LEN, 12 * k, 1e-9, "古樹の倒れ込み");
        T.near(HollowKnight.SLASH_R, 4.2 * k, 1e-9, "騎士の斬り払い");
        T.near(BeetleQueen.SLAM_R, 5.5 * k, 1e-9, "女王の叩きつけ");
        MmmoMob boss = (MmmoMob) helper.spawnWithNoFreeWill(ModEntityTypes.GALE_WARDEN.get(), 2.5F, 2F, 2.5F);
        MmmoMob wolf = (MmmoMob) helper.spawnWithNoFreeWill(ModEntityTypes.PLAINS_WOLF.get(), 1.5F, 2F, 1.5F);
        T.near(boss.fxScale(), k, 1e-9, "ボスのエフェクト");
        T.near(wolf.fxScale(), 1.0, 1e-9, "雑魚のエフェクト");
        boss.discard();
        wolf.discard();
        helper.succeed();
    }

    private static ItemStack crafted(ItemStack s) {
        s.set(ModDataComponents.CRAFTED.get(), true);
        return s;
    }

    /** 耐久が減った装備だけ、バニラの耐久ゲージが出て、残りに合わせて短くなる。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void durabilityBarFollowsGear(GameTestHelper helper) {
        // 耐久は作った装備だけ(依頼者の決定 2026-11-16)。落とし物は減っていてもゲージを出さない
        ItemStack drop = new ItemStack(ModItems.SWORD.get());
        drop.set(ModDataComponents.GEAR, GearData.of(1, GearRarity.NORMAL, 0F, List.of(), List.of(), GearData.MAX_DURABILITY / 2));
        T.check(!drop.isBarVisible(), "落とし物にゲージが出た");
        ItemStack sword = crafted(new ItemStack(ModItems.SWORD.get()));
        sword.set(ModDataComponents.GEAR, GearData.of(1, GearRarity.NORMAL, 0F, List.of(), List.of(), GearData.MAX_DURABILITY));
        T.check(!sword.isBarVisible(), "満タンでゲージが出た");
        sword.set(ModDataComponents.GEAR, GearData.of(1, GearRarity.NORMAL, 0F, List.of(), List.of(), GearData.MAX_DURABILITY / 2));
        T.check(sword.isBarVisible() && sword.getBarWidth() == 7, "半分のゲージ: " + sword.getBarWidth());
        ItemStack helm = crafted(new ItemStack(ModItems.HELM.get()));
        helm.set(ModDataComponents.GEAR, GearData.of(1, GearRarity.NORMAL, 0F, List.of(), List.of(), 0));
        T.check(helm.isBarVisible() && helm.getBarWidth() == 0, "0 のゲージ: " + helm.getBarWidth());
        ItemStack ring = crafted(new ItemStack(ModItems.RING.get()));
        ring.set(ModDataComponents.GEAR, GearData.of(1, GearRarity.NORMAL, 0F, List.of(), List.of(), 90));
        T.check(ring.isBarVisible(), "装飾品のゲージ");
        helper.succeed();
    }
    /** 使うと耐久が減る(依頼者の決定 2026-11-13): 敵を 5 体倒すと武器が −1、傷を 20 回受けると着けている防具が −1。 */
    @GameTest(template = "empty")
    public static void durabilityWearsWithUse(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "wearer");
        // 落とし物の装備は減らない(依頼者の決定 2026-11-16)。前の版で減った物は使うと満タンに戻る
        ItemStack drop = new ItemStack(ModItems.SWORD.get());
        drop.set(ModDataComponents.GEAR, GearData.of(1, GearRarity.NORMAL, 0F, List.of(), List.of(), 3));
        T.check(!com.mmmo.loot.Gear.wear(drop, 1) && com.mmmo.loot.Gear.data(drop).durability() == GearData.MAX_DURABILITY, "落とし物の耐久: " + com.mmmo.loot.Gear.data(drop));
        ItemStack sword = crafted(new ItemStack(ModItems.SWORD.get()));
        sword.set(ModDataComponents.GEAR, GearData.of(1, GearRarity.NORMAL, 0F, List.of(), List.of(), GearData.MAX_DURABILITY));
        ItemStack helm = crafted(new ItemStack(ModItems.HELM.get()));
        helm.set(ModDataComponents.GEAR, GearData.of(1, GearRarity.NORMAL, 0F, List.of(), List.of(), GearData.MAX_DURABILITY));
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword);
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, helm);
        for (int i = 1; i < com.mmmo.loot.GearWear.KILLS_PER_WEAR; i++) T.check(!com.mmmo.loot.GearWear.countKill(p), "早く減った: " + i);
        T.check(com.mmmo.loot.GearWear.countKill(p), "倒しても武器が減らない");
        T.check(com.mmmo.loot.Gear.data(p.getMainHandItem()).durability() == GearData.MAX_DURABILITY - com.mmmo.loot.GearWear.WEAR, "武器の耐久");
        T.check(com.mmmo.loot.Gear.data(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)).durability() == GearData.MAX_DURABILITY, "倒して防具が減った");
        for (int i = 1; i < com.mmmo.loot.GearWear.HITS_PER_WEAR; i++) T.check(!com.mmmo.loot.GearWear.countHit(p), "早く減った: " + i);
        T.check(com.mmmo.loot.GearWear.countHit(p), "傷を受けても防具が減らない");
        T.check(com.mmmo.loot.Gear.data(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)).durability() == GearData.MAX_DURABILITY - com.mmmo.loot.GearWear.WEAR, "防具の耐久");
        T.check(com.mmmo.loot.Gear.data(p.getMainHandItem()).durability() == GearData.MAX_DURABILITY - com.mmmo.loot.GearWear.WEAR, "傷で武器が減った");
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.succeed();
    }
}
