package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.craft.Crafting;
import com.mmmo.economy.Money;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.DeathPenalty;
import com.mmmo.playerclass.DeathDrops;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 死んだ時の罰(Wynncraft に合わせた形)と、メインでない依頼が満たしたその場で終わること。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class DeathAndSubQuestGameTests {

    /** 所持金の 1 割を失い(素材は落とさない)、未鑑定の装備の一部を落とす(魂の点は 2026-11-28 に廃止)。復活は訪れた一番近い大都市か最初の町。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void deathPenaltyLikeWynncraft(GameTestHelper helper) {
        T.check(DeathPenalty.moneyLoss(105) == 10 && DeathPenalty.moneyLoss(9) == 0, "所持金の 1 割");
        ServerPlayer p = T.fakePlayer(helper, "dier");
        BlockPos here = helper.absolutePos(new BlockPos(2, 2, 2));
        p.moveTo(here.getX() + 0.5, here.getY(), here.getZ() + 0.5);
        Money.set(p, 1000);
        p.getInventory().clearContent();
        p.getInventory().add(new ItemStack(ModItems.WOLF_FANG.get(), 3));
        long[] money = new long[1];
        DeathPenalty.apply(p, money);
        T.check(money[0] == 100 && Money.get(p) == 900, "所持金: " + money[0] + " → " + Money.get(p));
        T.check(p.getInventory().countItem(ModItems.WOLF_FANG.get()) == 3, "素材を落とした");
        // 未鑑定の装備だけを落とす(2026-11-28。魂の点は廃止)。鑑定した装備・装備でない物は落とさない
        T.check(DeathDrops.CHANCE == 0.5, "未鑑定を落とす割合");
        ItemStack unid = new ItemStack(ModItems.SWORD.get());
        unid.set(com.mmmo.core.registry.ModDataComponents.UNIDENTIFIED.get(), true);
        p.getInventory().add(unid);
        p.getInventory().add(new ItemStack(ModItems.SWORD.get()));
        p.getInventory().add(new ItemStack(ModItems.GUIDE_BOOK.get()));
        T.check(DeathDrops.takeUnidentified(p.getInventory(), 0, p.getRandom()).isEmpty() && p.getInventory().countItem(ModItems.SWORD.get()) == 2, "割合 0 で落とした");
        List<ItemStack> lost = DeathDrops.takeUnidentified(p.getInventory(), 1.0, p.getRandom());
        T.check(lost.size() == 1 && com.mmmo.loot.Gear.unidentified(lost.get(0)) && p.getInventory().countItem(ModItems.SWORD.get()) == 1
                && p.getInventory().countItem(ModItems.GUIDE_BOOK.get()) == 1 && p.getInventory().countItem(ModItems.WOLF_FANG.get()) == 3, "未鑑定の装備だけを落とす: " + lost);
        // 復活の場所: 最初の町と大都市だけ。訪れていない大都市は選ばない(最初の町は訪れていなくても選ぶ)
        WorldLayout.City silvara = WorldLayout.CITIES.stream().filter(c -> c.id().equals("silvara")).findFirst().orElseThrow();
        T.check(WorldLayout.TOWN.id().equals(DeathPenalty.respawnPoint(silvara.x(), silvara.z(), id -> false).id()), "訪れていない都で復活する");
        T.check("silvara".equals(DeathPenalty.respawnPoint(silvara.x() + 30, silvara.z(), id -> true).id()), "訪れた都で復活しない");
        TravelPoints.Point canopia = TravelPoints.plaza("canopia");
        TravelPoints.Point near = DeathPenalty.respawnPoint(canopia.x(), canopia.z(), id -> true);
        T.check(near != null && DeathPenalty.canRespawnAt(near.id()) && !near.id().equals("canopia"), "村で復活する: " + near);
        // 復活の足元が立てる場所(生産台などで塞がっていない)
        for (TravelPoints.Point pt : TravelPoints.PLAZAS) {
            if (!DeathPenalty.canRespawnAt(pt.id())) continue;
            BlockPos at = DeathPenalty.standPos(pt);
            T.check(WorldShape.open(at.getX(), at.getY(), at.getZ()), pt.id() + " の復活の足元に立てない: " + at);
        }
        helper.succeed();
    }

    /** メインでない依頼は、満たしたその場で終わり報酬が入る(討伐・納品・届け)。メインは報告まで待つ。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void subQuestsFinishOnTheSpot(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "subber");
        com.mmmo.playerclass.Progression.setLevel(p, 99);   // 依頼の最低レベルを外す(話の流れを見るテスト。2026-11-17)
        Progression.assignClass(p, ClassDefs.KNIGHT);
        long vel0 = Money.get(p);
        // 討伐
        T.check(QuestRunner.accept(p, "calm_dig_raid", true), "掘り場の盗賊を受けられない");
        QuestRunner.count(p, "kill", "mmmo:bandit", 6);
        T.check(QuestRunner.log(p).state("calm_dig_raid") == QuestLog.ACTIVE, "頭を残して終わった");
        QuestRunner.count(p, "kill", "mmmo:bandit_chief", 1);
        T.check(QuestRunner.log(p).state("calm_dig_raid") == QuestLog.DONE, "満たしても終わらない");
        T.check(Money.get(p) > vel0, "報酬のヴェルが入らない");
        // 納品: 受けた時に揃っていればその場で納めて終わる
        p.getInventory().add(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(com.mmmo.Mmmo.id("lantern_glass")), 5));
        T.check(QuestRunner.accept(p, "heron_glass", true), "灯りの硝子を受けられない");
        T.check(QuestRunner.log(p).state("heron_glass") == QuestLog.DONE && p.getInventory().countItem(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(com.mmmo.Mmmo.id("lantern_glass"))) == 1, "受けた時に揃っていても終わらない");
        // 納品: 受けた後に揃えると、見回りでその場で終わる
        T.check(QuestRunner.accept(p, "hermit_strings", true), "隠者の糸巻きを受けられない");
        p.getInventory().add(new ItemStack(ModItems.PUPPET_STRING.get(), 4));
        p.tickCount = QuestRunner.REACH_INTERVAL * 7;
        QuestRunner.onTick(new PlayerTickEvent.Post(p));
        T.check(QuestRunner.log(p).state("hermit_strings") == QuestLog.DONE && p.getInventory().countItem(ModItems.PUPPET_STRING.get()) == 0, "揃えても終わらない");
        // 届け: 届け先と話した時に終わる
        T.check(QuestRunner.accept(p, "noll_letter"), "丘への便りを受けられない");
        QuestRunner.count(p, "talk", "kuro", 1);
        T.check(QuestRunner.log(p).state("noll_letter") == QuestLog.DONE, "届けても終わらない");
        // メインは満たしても報告まで終わらない
        p.setData(ModAttachments.QUESTS, QuestRunner.log(p).with("guild_register", new QuestLog.Entry(QuestLog.DONE, List.of())));
        T.check(QuestRunner.accept(p, "slime_trouble"), "草原の異変を受けられない");
        QuestRunner.count(p, "kill", "mmmo:meadow_slime", 3);
        T.check(QuestRunner.ready(p, "slime_trouble") && QuestRunner.log(p).state("slime_trouble") == QuestLog.ACTIVE, "メインが報告の前に終わった");
        helper.succeed();
    }
}
