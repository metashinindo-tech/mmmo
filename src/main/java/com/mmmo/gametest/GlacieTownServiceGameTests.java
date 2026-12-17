package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModItems;
import com.mmmo.craft.Crafting;
import com.mmmo.craft.RecipeDef;
import com.mmmo.economy.GlacieTownServices;
import com.mmmo.loot.GearGen;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import com.mmmo.world.Bestiary;
import com.mmmo.world.BestiaryPayload;
import com.mmmo.world.Continent;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** グラシエの町でしかできないこと(2026-11-15): ヴァルメの湯治・ベルグホルムの溶かし直し・ゼーリンデの図録・村の限定のレシピ。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GlacieTownServiceGameTests {

    /** 湯治: 効果が付き、凍えにかからず、体力が戻る。1 時間は浸かれない(死んでも残る所に時刻)。 */
    @GameTest(template = "empty")
    public static void glacieHotSpring(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "glaciespa");
        p.getPersistentData().remove(ServerPlayer.PERSISTED_NBT_TAG);
        p.removeAllEffects();
        long now = p.serverLevel().getGameTime();
        p.addEffect(new MobEffectInstance(ModEffects.FREEZE, 100, 0));
        T.check(GlacieTownServices.spa(p, now) == GlacieTownServices.Result.OK, "湯に浸かれない");
        T.check(p.hasEffect(ModEffects.HOT_SPRING) && p.getEffect(ModEffects.HOT_SPRING).getDuration() == GlacieTownServices.SPA_TICKS, "湯治の効果が付かない");
        T.check(!p.hasEffect(ModEffects.FREEZE), "浸かっても凍えが残る");
        p.addEffect(new MobEffectInstance(ModEffects.FREEZE, 100, 0));
        T.check(!p.hasEffect(ModEffects.FREEZE), "湯治の間に凍えた");
        p.setHealth(p.getMaxHealth() * 0.5F);
        float hp = p.getHealth();
        ModEffects.HOT_SPRING.value().applyEffectTick(p, 0);
        T.near(p.getHealth() - hp, p.getMaxHealth() * GlacieTownServices.SPA_HEAL, 1e-3, "戻る体力");
        T.check(ModEffects.HOT_SPRING.value().shouldApplyEffectTickThisTick(GlacieTownServices.SPA_HEAL_INTERVAL * 3, 0)
                && !ModEffects.HOT_SPRING.value().shouldApplyEffectTickThisTick(GlacieTownServices.SPA_HEAL_INTERVAL * 3 + 1, 0), "戻る間隔");
        T.check(GlacieTownServices.spa(p, now + 100) == GlacieTownServices.Result.COOLDOWN, "続けて浸かれた");
        T.check(p.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG).getLong(GlacieTownServices.SPA_KEY) == now, "浸かった時刻が死んでも残る所に無い");
        T.check(GlacieTownServices.spa(p, now + GlacieTownServices.SPA_COOLDOWN) == GlacieTownServices.Result.OK, "1 時間たっても浸かれない");
        p.removeAllEffects();
        helper.succeed();
    }

    /** 溶かし直し: 1 回目は確かめ、2 回目で溶かして強化石と氷鋼鉱石。数はレア度で決まる。装備でない物とデザリアの武器は溶かせない。 */
    @GameTest(template = "empty")
    public static void glacieSmelt(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "glaciesmelt");
        p.getInventory().clearContent();
        p.getInventory().selected = 0;
        T.check(GlacieTownServices.smelt(p, false) == GlacieTownServices.Result.NO_GEAR, "素手で溶かせた");
        for (GearRarity r : GearRarity.values()) {
            p.getInventory().clearContent();
            ItemStack sword = GearGen.plain(ModItems.SWORD.get(), 33);
            sword.set(ModDataComponents.GEAR, GearGen.roll(Baseline.data(), 33, r, p.getRandom()));
            p.getInventory().setItem(0, sword);
            T.check(GlacieTownServices.smelt(p, false) == GlacieTownServices.Result.CONFIRM && !p.getMainHandItem().isEmpty(), r + " を確かめずに溶かした");
            T.check(GlacieTownServices.smelt(p, true) == GlacieTownServices.Result.OK && p.getInventory().countItem(ModItems.SWORD.get()) == 0, r + " を溶かせない");
            T.check(p.getInventory().countItem(ModItems.ENHANCE_STONE.get()) == GlacieTownServices.SMELT_STONES[r.ordinal()], r + " の強化石: " + p.getInventory().countItem(ModItems.ENHANCE_STONE.get()));
            T.check(p.getInventory().countItem(ModItems.FROST_ORE.get()) == GlacieTownServices.SMELT_ORE[r.ordinal()], r + " の氷鋼鉱石");
        }
        p.getInventory().clearContent();
        p.getInventory().setItem(0, new ItemStack(ModItems.FROST_ORE.get()));
        T.check(GlacieTownServices.smelt(p, true) == GlacieTownServices.Result.NO_GEAR, "装備でない物を溶かせた");
        p.getInventory().clearContent();
        helper.succeed();
    }

    /** 図録: グラシエの魔物(狩場・ダンジョン・祭壇)と、落とし物の表 24 か所が並ぶ。 */
    @GameTest(template = "empty")
    public static void glacieBestiary(GameTestHelper helper) {
        T.check(Bestiary.region("glacie") == Continent.Region.GLACIE, "図録の地域");
        List<BestiaryPayload.Entry> all = Bestiary.build(helper.getLevel().getServer(), Continent.Region.GLACIE);
        long mobs = all.stream().filter(e -> e.tab() == Bestiary.MOBS).count(), places = all.stream().filter(e -> e.tab() == Bestiary.PLACES).count();
        String text = all.stream().map(e -> e.name().getString()).reduce("", (a, b) -> a + "/" + b);
        for (String m : List.of("frost_wolf", "hunter_captain", "frost_wyvern", "glacier_worm", "snow_leopard_queen", "ice_ape_king", "coin_agent"))
            T.check(text.contains(net.minecraft.network.chat.Component.translatable("entity.mmmo." + m).getString()), "図録に " + m + " が無い: " + text);
        T.check(mobs >= 12, "魔物の数: " + mobs);
        T.check(places >= 24, "落とし物の場所の数: " + places);
        helper.succeed();
    }

    /** 村の限定のレシピ: 依頼を終えるまで作れない、終えると作れる。 */
    @GameTest(template = "empty")
    public static void glacieVillageRecipes(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "glaciechef");
        p.setData(ModAttachments.QUESTS, QuestLog.NEW);
        Map<String, String> unlock = Map.of("cooking_serak_tea", "recipe_serak", "cooking_findel_stew", "recipe_findel", "cooking_isholt_smoked", "recipe_isholt",
                "cooking_tarun_cheese", "recipe_tarun", "cooking_kaldra_jerky", "recipe_kaldra");
        for (var e : unlock.entrySet()) {
            RecipeDef r = Crafting.RECIPES.get(Mmmo.id(e.getKey()));
            T.check(r != null && r.unlock().equals(java.util.Optional.of(e.getValue())), e.getKey() + " の依頼");
            T.check(com.mmmo.quest.QuestDefs.of(e.getValue()) != null, e.getValue() + " が無い");
            T.check(!Crafting.known(p, r), e.getKey() + " を依頼の前に作れる");
            p.setData(ModAttachments.QUESTS, QuestRunner.log(p).with(e.getValue(), new QuestLog.Entry(QuestLog.DONE, List.of())));
            T.check(Crafting.known(p, r), e.getKey() + " を依頼の後に作れない");
        }
        helper.succeed();
    }
}
