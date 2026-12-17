package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.DropTable;
import com.mmmo.loot.GearData;
import com.mmmo.loot.GearGen;
import com.mmmo.loot.Mythic;
import com.mmmo.loot.RaidGear;
import com.mmmo.mob.kinds.Goblin;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.Sieges;
import com.mmmo.world.WorldLayout;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 依頼者の指示 2026-11-24: 武器に最大体力の行が付かない、
 * 攻城戦の後に散らばったブロックを消す、大きな傷が途中で止まらない。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class TweakGameTests1124 {

    /** 武器: 乱数・落とし物の表・神話・レイドの並びのどれでも最大体力の行が付かない。防具には付く。 */
    @GameTest(template = "empty")
    public static void weaponsNeverGetMaxHp(GameTestHelper helper) {
        var d = Baseline.data();
        RandomSource rnd = RandomSource.create(7);
        boolean armorHp = false;
        for (int i = 0; i < 400; i++) {
            for (GearData.Affix a : GearGen.roll(d, 40, GearRarity.LEGEND, 0, rnd).affixes()) T.check(a.type() != AffixType.MAX_HP, "乱数の武器に最大体力");
            for (GearData.Affix a : Mythic.roll(d, 40, rnd).affixes()) T.check(a.type() != AffixType.MAX_HP, "神話の武器に最大体力");
            for (GearData.Affix a : GearGen.roll(d, 40, GearRarity.LEGEND, 1, rnd).affixes()) armorHp |= a.type() == AffixType.MAX_HP;
        }
        T.check(armorHp, "防具に最大体力が付かなくなった");
        int weapons = 0;
        for (DropTable t : DropTable.LOADER.all().values()) {
            for (DropTable.Entry e : t.entries()) {
                ItemStack s = new ItemStack(BuiltInRegistries.ITEM.get(e.item()));
                if (GearGen.group(com.mmmo.loot.Gear.slotOf(s)) != 0) continue;
                weapons++;
                DropTable.Entry c = GearGen.complete(d, t, e);
                T.check(!c.affixes().contains(AffixType.MAX_HP) && !c.negative().contains(AffixType.MAX_HP), "表の武器に最大体力: " + DropTable.idOf(t) + " " + e.item());
            }
        }
        T.check(weapons > 100, "表の武器が少ない: " + weapons);
        for (String boss : RaidGear.LINEUP.keySet())
            for (GearRarity r : GearRarity.values()) T.check(!RaidGear.lineup(d, boss, r).contains(AffixType.MAX_HP), "レイドの武器に最大体力: " + boss);
        helper.succeed();
    }

    /** 攻城戦の後: 範囲の中の飛んでいるブロックと落ちているブロックの品を消す(ブロックでない品は残す)。 */
    @GameTest(template = "empty")
    public static void siegeDebrisCleared(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5));
        double x = at.x, y = at.y, z = at.z;
        FallingBlockEntity fb = FallingBlockEntity.fall(level, net.minecraft.core.BlockPos.containing(x, y + 5, z), Blocks.STONE_BRICKS.defaultBlockState());
        fb.setNoGravity(true);
        ItemEntity block = new ItemEntity(level, x, y, z, new ItemStack(Items.STONE_BRICKS)), apple = new ItemEntity(level, x, y, z, new ItemStack(Items.APPLE));
        level.addFreshEntity(block);
        level.addFreshEntity(apple);
        T.check(Sieges.clearDebris(level, new net.minecraft.world.phys.AABB(at, at).inflate(8)) >= 2 && fb.isRemoved() && block.isRemoved() && !apple.isRemoved(), "散らばった物を消さない");
        apple.discard();
        helper.succeed();
    }

    /** 大きな傷は途中で止まらない(1000 の傷が 399 などで止まらない)。 */
    @GameTest(template = "empty")
    public static void bigDamageNotCapped(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "big_hit");
        Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 2F, 2F, 2F);
        g.setMobLevel(60);
        g.setHealth(g.getMaxHealth());
        float before = g.getHealth();
        T.check(before > 1200, "敵の体力が少ない: " + before);
        g.invulnerableTime = 0;
        g.hurt(p.damageSources().playerAttack(p), 1000F);
        T.check(before - g.getHealth() > 800F, "傷が止まった: " + (before - g.getHealth()));
        g.discard();
        helper.succeed();
    }
}
