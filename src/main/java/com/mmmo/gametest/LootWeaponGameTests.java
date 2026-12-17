package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.GearGen;
import com.mmmo.playerclass.ClassDefs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 敵の落とし物の武器: 自分のクラス 70%・他 30%(依頼者の決定 2026-11-23)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LootWeaponGameTests {
    private LootWeaponGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void dropWeaponsMostlyOwnClass(GameTestHelper helper) {
        RandomSource rnd = RandomSource.create(7);
        Item own = BuiltInRegistries.ITEM.get(ClassDefs.of(ClassDefs.WARRIOR).weapon());
        int mine = 0, other = 0;
        for (int i = 0; i < 20000; i++) {
            Item it = GearGen.randomItem(ClassDefs.WARRIOR, rnd, false);
            if (it == own) mine++;
            else if (GearGen.otherWeapons(ClassDefs.WARRIOR).contains(it)) other++;
            else T.check(it == ModItems.HELM.get() || it == ModItems.ARMOR.get() || it == ModItems.GREAVES.get() || it == ModItems.BOOTS.get(), "防具でも武器でもない: " + it);
        }
        double share = mine / (double) (mine + other);
        T.check(other > 0 && Math.abs(share - GearGen.OWN_WEAPON_CHANCE) < 0.04, "自分の武器の割合: " + share);
        T.check(!GearGen.otherWeapons(ClassDefs.WARRIOR).contains(own), "他の武器に自分の武器が入る");
        helper.succeed();
    }

    /** 自分の落とし物: 本人だけが拾え、本人へ光らせる合図を送る(依頼者の指示 2026-11-23)。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void ownDropOnlyOwner(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer owner = T.fakePlayer(helper, "drop_owner"), other = T.fakePlayer(helper, "drop_other");
        owner.getInventory().clearContent();
        other.getInventory().clearContent();
        net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5));
        net.minecraft.world.entity.item.ItemEntity item = new net.minecraft.world.entity.item.ItemEntity(helper.getLevel(), at.x, at.y, at.z, new net.minecraft.world.item.ItemStack(ModItems.ENHANCE_STONE.get()));
        helper.getLevel().addFreshEntity(item);
        com.mmmo.loot.OwnDrops.mark(null, owner);
        com.mmmo.loot.OwnDrops.mark(item, owner);
        item.setNoPickUpDelay();
        item.playerTouch(other);
        T.check(item.isAlive() && other.getInventory().countItem(ModItems.ENHANCE_STONE.get()) == 0, "他の人が拾えた");
        item.playerTouch(owner);
        T.check(owner.getInventory().countItem(ModItems.ENHANCE_STONE.get()) == 1, "本人が拾えない");
        helper.succeed();
    }
}
