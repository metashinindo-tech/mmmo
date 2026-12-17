package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.casino.Casino;
import com.mmmo.casino.LookBookItem;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.GearLooks;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 見た目の書(カジノの見た目だけの装備。依頼者の決定 2026-11-26)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LookBookGameTests {

    private LookBookGameTests() {}

    /**
     * 書を使うと、身に着けた防具ともう片方の手の武器の見た目だけが替わる(印・名前はそのまま)。装飾品は替わらない。
     * 帽子の書は兜だけ。しゃがんで使うと元に戻る。景品に 1 組の書と帽子・外套の書が並ぶ。
     */
    @GameTest(template = "empty", batch = "look_book")
    public static void lookBookDresses(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "look_book");
        p.getInventory().clearContent();
        ItemStack helm = new ItemStack(ModItems.HELM.get()), chest = new ItemStack(ModItems.ARMOR.get()), sword = new ItemStack(ModItems.SWORD.get());
        GearLooks.mark(helm, "bone_cave");
        GearLooks.mark(sword, "bone_cave");
        String helmName = GearLooks.name(helm).getString();
        p.setItemSlot(EquipmentSlot.HEAD, helm);
        p.setItemSlot(EquipmentSlot.CHEST, chest);
        p.setItemSlot(EquipmentSlot.OFFHAND, sword);
        ItemStack book = LookBookItem.of("sample_ember");      // 1 組の書は景品には無い(ダンジョンの交換屋へ回した)が、書としては使える
        p.setItemSlot(EquipmentSlot.MAINHAND, book);
        T.check(book.getHoverName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc && tc.getKey().equals("item.mmmo.look_book.named")
                && tc.getArgs()[0] instanceof net.minecraft.network.chat.Component c && c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc2
                && tc2.getKey().equals("look.mmmo.sample_ember.armor"), "書の名前");
        // ダンジョンの交換屋の武器と防具に見た目が付く(2026-11-26)
        for (var e : com.mmmo.world.DungeonTrade.LOOKS.entrySet())
            T.check(GearLooks.known(e.getValue()) && com.mmmo.world.Dungeons.byId(e.getKey()) != null, "交換屋の見た目: " + e);
        book.use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
        helm = p.getItemBySlot(EquipmentSlot.HEAD);
        sword = p.getItemBySlot(EquipmentSlot.OFFHAND);
        T.check("sample_ember".equals(GearLooks.lookFor(helm)) && "sample_ember".equals(GearLooks.lookFor(p.getItemBySlot(EquipmentSlot.CHEST)))
                && "sample_ember".equals(GearLooks.lookFor(sword)), "見た目が替わらない");
        T.check("bone_cave".equals(GearLooks.of(helm)) && GearLooks.name(helm).getString().equals(helmName), "印か名前が変わった");
        T.check("sample_ember".equals(GearLooks.shown(helm)), "モデルの見た目");
        // 帽子の書は兜だけ
        T.check(GearLooks.dress(p, InteractionHand.MAIN_HAND, "sample_hat_top", false) == 1, "帽子の書が兜のほかにも着せた");
        T.check("sample_hat_top".equals(GearLooks.lookFor(p.getItemBySlot(EquipmentSlot.HEAD)))
                && "sample_ember".equals(GearLooks.lookFor(p.getItemBySlot(EquipmentSlot.CHEST))), "帽子の書");
        T.check(!GearLooks.fits("sample_ember", new ItemStack(ModItems.RING.get())), "装飾品に着せられる");
        // しゃがんで使うと元に戻る(書は減らない)
        p.setShiftKeyDown(true);
        book.use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
        p.setShiftKeyDown(false);
        T.check(GearLooks.skin(p.getItemBySlot(EquipmentSlot.HEAD)) == null && GearLooks.skin(p.getItemBySlot(EquipmentSlot.OFFHAND)) == null
                && "bone_cave".equals(GearLooks.lookFor(p.getItemBySlot(EquipmentSlot.HEAD))), "元に戻らない");
        T.check(p.getItemBySlot(EquipmentSlot.MAINHAND).is(ModItems.LOOK_BOOK.get()), "書が減った");
        // 景品
        int books = 0;
        for (var z : Casino.def().prizes()) if (z.goods().item().toString().equals("mmmo:look_book")) books++;
        T.check(books == 35, "見た目の書の景品の数(帽子 9・外套 7 と 2026-12-08 に足した 19): " + books);
        T.check(GearLooks.slotsOf("sample_cloak_casino").equals(java.util.Set.of("armor")) && GearLooks.slotsOf("sample_ember").isEmpty(), "着せられる所");
        // 外套は鎧の上から(鎧の見た目はそのままで、上に重ねる。2026-11-26)
        ItemStack coat = new ItemStack(ModItems.ARMOR.get());
        GearLooks.mark(coat, "bone_cave");
        p.setItemSlot(EquipmentSlot.CHEST, coat);
        T.check(GearLooks.dress(p, InteractionHand.MAIN_HAND, "sample_cloak_half", false) == 1, "外套の書が鎧のほかにも着せた");
        coat = p.getItemBySlot(EquipmentSlot.CHEST);
        T.check("bone_cave".equals(GearLooks.lookFor(coat)) && "sample_cloak_half".equals(GearLooks.overlay(coat)) && GearLooks.overlay(p.getItemBySlot(EquipmentSlot.HEAD)) == null,
                "外套が鎧の上に重ならない");
        helper.succeed();
    }
}
