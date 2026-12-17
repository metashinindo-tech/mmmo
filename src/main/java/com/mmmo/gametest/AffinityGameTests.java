package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.npc.Affinity;
import com.mmmo.npc.AffinityLog;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** NPC との親交(贈り物・会話は 1 日 1 回、段でお返し、頼まれ事、デザリアのリソース)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class AffinityGameTests {

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void affinityGiftsTalkFavor(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "affinity_a");
        p.setData(ModAttachments.AFFINITY, AffinityLog.NEW);
        p.getInventory().clearContent();
        // 好みは人ごと(鍛冶屋ドルグは鉱石が好き、大好きな物は 1 つ)
        T.check(Affinity.kind("dolg", ModItems.IRON_ORE.get()) == Affinity.Gift.LIKED, "ドルグの好み");
        // 贈り物は 1 日 1 回
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.IRON_ORE.get(), 3));
        T.check(Affinity.gift(p, "dolg") == Affinity.Gift.LIKED && Affinity.log(p).of("dolg").points() == Affinity.LIKED, "贈り物で上がらない");
        T.check(Affinity.gift(p, "dolg") == Affinity.Gift.ALREADY && p.getMainHandItem().getCount() == 2, "同じ日に 2 回贈れた");
        // 会話は 1 日 1 回
        Affinity.onTalk(p, "dolg");
        Affinity.onTalk(p, "dolg");
        T.check(Affinity.log(p).of("dolg").points() == Affinity.LIKED + Affinity.TALK, "会話の上がり方: " + Affinity.log(p).of("dolg").points());
        // 段が上がるとお返し
        int stones = p.getInventory().countItem(ModItems.ENHANCE_STONE.get());
        Affinity.add(p, "dolg", Affinity.STAGES[1]);
        T.check(Affinity.stage(p, "dolg") >= 1 && p.getInventory().countItem(ModItems.ENHANCE_STONE.get()) > stones, "段のお返しが無い");
        // 頼まれ事(納品)を出して、話しかけると報告
        Affinity.add(p, "dolg", Affinity.STAGES[Affinity.FRIEND]);
        boolean got = false;
        for (int k = 0; k < 20 && !got; k++) {
            p.setData(ModAttachments.AFFINITY, Affinity.log(p).with("dolg", Affinity.log(p).of("dolg").withFavor(java.util.Optional.empty())));
            got = Affinity.offerFavor(p, "dolg") && "deliver".equals(Affinity.log(p).of("dolg").favor().get().type());
        }
        T.check(got, "納品の頼まれ事が出ない");
        var f = Affinity.log(p).of("dolg").favor().get();
        p.getInventory().add(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(f.target()), f.count()));
        int before = Affinity.log(p).of("dolg").points();
        Affinity.onTalk(p, "dolg");
        T.check(Affinity.log(p).of("dolg").favor().isEmpty() && Affinity.log(p).of("dolg").points() >= before + Affinity.FAVOR, "頼まれ事を報告できない");
        // 仲の良い NPC の数でデザリアのリソース
        p.setData(ModAttachments.AFFINITY, AffinityLog.NEW);
        T.check(Affinity.desariaBonus(p) == 0, "仲の良い人が居ないのにリソース");
        String[] npcs = {"rina", "garou", "ord", "mira", "dolg"};
        for (String n : npcs) Affinity.add(p, n, Affinity.STAGES[Affinity.FRIEND]);
        T.check(Affinity.friends(p) == 5 && Affinity.desariaBonus(p) == 1, "デザリアのリソース: " + Affinity.friends(p));
        p.setData(ModAttachments.AFFINITY, AffinityLog.NEW);
        p.getInventory().clearContent();
        helper.succeed();
    }
}
