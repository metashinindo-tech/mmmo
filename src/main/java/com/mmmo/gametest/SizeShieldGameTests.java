package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearData;
import com.mmmo.mob.MmmoMob;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 依頼者の指示 2026-11-17: モンスターの大きさの統一、作った盾(騎士だけ・最大体力だけ)、魔法使いのマナの回復 +20%。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SizeShieldGameTests {

    @GameTest(template = "empty")
    public static void mobSizesUnified(GameTestHelper helper) {
        // 狼(0.8×0.9)は人くらいへ大きく、背の高い雑魚は少し縮む、ボスは 6.5 まで大きく(小さくはしない)
        T.near(MmmoMob.sizeScaleFor(0.8F, 0.9F, MobRole.MINION) * 1.0, 1.8, 1e-6, "狼");
        T.check(MmmoMob.sizeScaleFor(0.7F, 2.2F, MobRole.MINION) < 1, "背の高い雑魚が縮まない");
        T.near(MmmoMob.sizeScaleFor(1.5F, 1.6F, MobRole.ELITE) * Math.max(1.6, 1.5 * MmmoMob.SIZE_WIDTH), MmmoMob.ELITE_SIZE, 1e-6, "精鋭");
        T.check(MmmoMob.sizeScaleFor(2.4F, 7.6F, MobRole.BOSS) == 1.0 && MmmoMob.sizeScaleFor(1.75F, 2.0F, MobRole.BOSS) > 2, "ボス");
        // 出した時に大きさが付く
        var wolf = helper.spawnWithNoFreeWill(com.mmmo.core.registry.ModEntityTypes.PLAINS_WOLF.get(), 2, 2, 2);
        T.near(wolf.getScale(), MmmoMob.sizeScaleFor(0.8F, 0.9F, wolf.def().role()), 1e-3, "出した狼の大きさ");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void shieldAndMageRegen(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "shield_knight");
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Progression.setLevel(p, 20);
        ItemStack shield = new ItemStack(Items.SHIELD);
        shield.set(ModDataComponents.GEAR.get(), GearData.of(20, GearRarity.NORMAL, 0F, List.of(0F, 0F, 0F, 0F, 0F, 0F), List.of(), GearData.MAX_DURABILITY));
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        double without = Progression.gear(p).hp;
        p.setItemInHand(InteractionHand.OFF_HAND, shield);
        double with = Progression.gear(p).hp;
        T.check(Gear.isShield(shield) && with - without > 1 && Math.abs(with - without - Gear.shieldHp(com.mmmo.core.balance.Baseline.data(), shield)) < 1e-6, "盾の体力: " + (with - without));
        // 騎士でなければ効かない
        Progression.assignClass(p, ClassDefs.MAGE);
        T.check(Progression.gear(p).hp == without || Progression.gear(p).hp < with, "騎士でなくても盾が効いた");
        // 魔法使い: マナの回復 +20%
        Progression.applyStats(p, false);
        var regen = p.getAttribute(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MANA_REGEN).getModifier(Progression.CLASS_MANA_REGEN_ID);
        T.check(regen != null && Math.abs(regen.amount() - 0.2) < 1e-9, "魔法使いのマナの回復");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Progression.applyStats(p, false);
        var none = p.getAttribute(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MANA_REGEN).getModifier(Progression.CLASS_MANA_REGEN_ID);
        T.check(none == null || none.amount() == 0, "騎士にマナの回復が付いた");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        helper.succeed();
    }
}
