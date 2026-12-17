package com.mmmo.craft;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModEffects;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * 食事と健康(指示書「食事」、依頼者の決定 2026-11-14)。料理は 30 分の食事効果(同時に 1 つだけ: 次の料理を食べると前の効き目は消える)。
 * 栄養は 4 群(穀物・肉と魚・野菜と果物・嗜好品。レシピの nutrition)で直近 RECENT 食を記録し、
 * 穀物・肉と魚・野菜と果物をそれぞれ NEED 食以上、嗜好品は TREAT_MAX 食までなら「健康」(経験値 +5%・最大 HP +5%)。偏ると消える。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Meals {

    public static final int RECENT = 10, NEED = 2, TREAT_MAX = 3;
    public static final double EXP_BONUS = 0.05, HP_BONUS = 0.05;
    public static final ResourceLocation HP_ID = Mmmo.id("healthy_hp");

    private Meals() {}

    public static MealLog log(Player p) {
        return p.getData(ModAttachments.MEALS);
    }

    public static boolean healthy(MealLog l) {
        return l.count(RecipeDef.GRAIN) >= NEED && l.count(RecipeDef.PROTEIN) >= NEED && l.count(RecipeDef.PRODUCE) >= NEED && l.count(RecipeDef.TREAT) <= TREAT_MAX;
    }

    public static boolean healthy(Player p) {
        return healthy(log(p));
    }

    /** 経験値の倍率(健康なら +5%)。 */
    public static double expScale(Player p) {
        return healthy(p) ? 1 + EXP_BONUS : 1;
    }

    /** 料理の栄養の群(レシピから。分からなければ "")。 */
    public static String group(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        for (RecipeDef r : Crafting.RECIPES.all().values()) if (r.kind() == RecipeDef.Kind.MEAL && r.result().equals(id)) return r.nutrition();
        return "";
    }

    /** 料理を食べた(BrewItem から。効き目を付ける前に呼ぶ)。前の料理の効き目を外し、群を記録し、健康を付け直す。 */
    public static void eat(ServerPlayer p, ItemStack stack, BrewData d) {
        MealLog before = log(p);
        for (String s : before.active()) {
            for (com.mmmo.core.balance.CardStat stat : com.mmmo.core.balance.CardStat.values()) {
                if (!stat.getSerializedName().equals(s)) continue;
                var effect = ModEffects.BOONS.get(stat);
                if (effect != null) p.removeEffect(effect);
            }
        }
        List<String> boons = new ArrayList<>();
        for (BrewData.Boon b : d.boons()) boons.add(b.stat().getSerializedName());
        com.mmmo.quirk.Quirks.add(p, com.mmmo.quirk.Quirks.GLUTTON, 1);
        com.mmmo.title.Titles.add(p, com.mmmo.title.Titles.MEAL, 1);   // 称号(2026-11-25)
        boolean was = healthy(before);
        p.setData(ModAttachments.MEALS, before.eaten(group(stack), boons, RECENT));
        boolean now = healthy(p);
        refresh(p);
        if (now != was) p.sendSystemMessage(Component.translatable(now ? "mmmo.meal.healthy" : "mmmo.meal.unhealthy"));
    }

    /** 健康の最大 HP を付け直す。 */
    public static void refresh(ServerPlayer p) {
        AttributeInstance hp = p.getAttribute(Attributes.MAX_HEALTH);
        if (hp == null) return;
        boolean on = healthy(p);
        if (on && !hp.hasModifier(HP_ID)) hp.addPermanentModifier(new AttributeModifier(HP_ID, HP_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        if (!on && hp.hasModifier(HP_ID)) hp.removeModifier(HP_ID);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) refresh(p);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) refresh(p);
    }
}
