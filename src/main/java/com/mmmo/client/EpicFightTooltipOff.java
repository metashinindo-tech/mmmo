package com.mmmo.client;

import com.mmmo.Mmmo;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Epic Fight の武器の説明(武器の型・技・能力値)をツールチップに出さない(依頼者の指示 2026-11-14)。
 * 1. Epic Fight 自身の設定「ツールチップに Epic Fight の能力値を表示」を切る(毎回の起動で)。
 * 2. Simply Tooltips が入っている時は、Epic Fight がそこへ登録した説明の提供元を外す(相手のクラスは読み込まず、名前で探す)。
 * 3. 本作の装備は Simply Tooltips の枠で出し、分類の札(Epic Fight は「ITEM」)の代わりにレア度を出す(依頼者の指示 2026-11-14)。
 *    相手の型は読み込まないので、提供元は Proxy、絵の中身は反射で作る。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class EpicFightTooltipOff {
    static final String PROVIDER = "yesman.epicfight.compat.simplytooltips.EpicFightTooltipProvider";
    private static boolean done;
    /** Simply Tooltips の提供元の順位(大きいほど先。Simply Swords などより先に本作の装備を取る)。 */
    static final int PRIORITY = 1000;

    private EpicFightTooltipOff() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTooltip(ItemTooltipEvent event) {
        yesman.epicfight.config.ClientConfig.showEpicFightAttributesInTooltip = false;
        if (done) return;
        done = true;
        if (Boolean.TRUE.equals(yesman.epicfight.config.ClientConfig.SHOW_EPICFIGHT_ATTRIBUTES_IN_TOOLTIP.get())) {
            yesman.epicfight.config.ClientConfig.SHOW_EPICFIGHT_ATTRIBUTES_IN_TOOLTIP.set(false);
        }
        if (ModList.get().isLoaded("simplytooltips")) removeProvider();
    }

    private static void removeProvider() {
        try {
            Class<?> registry = Class.forName("net.sweenus.simplytooltips.api.TooltipProviderRegistry");
            Field f = registry.getDeclaredField("PROVIDERS");
            f.setAccessible(true);
            List<?> providers = (List<?>) f.get(null);
            int before = providers.size();
            providers.removeIf(entry -> {
                try {
                    Method m = entry.getClass().getDeclaredMethod("provider");
                    m.setAccessible(true);
                    return m.invoke(entry).getClass().getName().equals(PROVIDER);
                } catch (ReflectiveOperationException e) {
                    return false;
                }
            });
            Mmmo.LOGGER.info("Simply Tooltips から Epic Fight の説明を外した({} → {})", before, providers.size());
            Class<?> providerType = Class.forName("net.sweenus.simplytooltips.api.TooltipProvider");
            Object ours = java.lang.reflect.Proxy.newProxyInstance(providerType.getClassLoader(), new Class<?>[] {providerType}, (proxy, method, args) -> switch (method.getName()) {
                case "supports" -> supports((net.minecraft.world.item.ItemStack) args[0]);
                case "build" -> build((net.minecraft.world.item.ItemStack) args[0], (List<?>) args[1]);
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString" -> "mmmo gear tooltip";
                default -> null;
            });
            registry.getMethod("register", providerType, int.class).invoke(null, ours, PRIORITY);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Mmmo.LOGGER.warn("Simply Tooltips の Epic Fight の説明を外せない", e);
        }
    }

    private static java.util.Map<Object, Object> badges;

    /** Simply Tooltips の ItemThemeRegistry.ITEM_BADGES(アイテム → 札)。 */
    @SuppressWarnings("unchecked")
    private static java.util.Map<Object, Object> itemBadges() throws ReflectiveOperationException {
        if (badges == null) {
            Field f = Class.forName("net.sweenus.simplytooltips.client.render.ItemThemeRegistry").getDeclaredField("ITEM_BADGES");
            f.setAccessible(true);
            badges = (java.util.Map<Object, Object>) f.get(null);
        }
        return badges;
    }

    /** 本作の装備(武器・防具・装飾品)。 */
    static boolean supports(net.minecraft.world.item.ItemStack stack) {
        return !stack.isEmpty() && com.mmmo.loot.Gear.isGear(stack);
    }

    /** 題 = アイテムの名前、札 = レア度、本文 = 本作のツールチップの残りの行。 */
    private static Object build(net.minecraft.world.item.ItemStack stack, List<?> lines) throws ReflectiveOperationException {
        com.mmmo.loot.GearData g = com.mmmo.loot.Gear.data(stack);
        boolean desaria = stack.has(com.mmmo.core.registry.ModDataComponents.DESARIA_ARMS.get());
        String rarity = net.minecraft.network.chat.Component.translatable(desaria ? GearTooltip.DESARIA_RARITY : com.mmmo.loot.Gear.labelKey(stack)).getString();
        List<net.minecraft.network.chat.Component> extra = new java.util.ArrayList<>();
        for (int i = 1; i < lines.size(); i++) extra.add((net.minecraft.network.chat.Component) lines.get(i));
        Class<?> model = Class.forName("net.sweenus.simplytooltips.api.ModernTooltipModel");
        Class<?> theme = Class.forName("net.sweenus.simplytooltips.api.TooltipTheme");
        Class<?> upgrade = Class.forName("net.sweenus.simplytooltips.api.UpgradeSection");
        // 枠の色はレア度の色(依頼者の指示 2026-11-15「レアリティごとに武器のアイテム UI の色を変えて」)。Simply Tooltips は themeKey の theme を使う
        // (assets/simplytooltips/themes/mmmo_<レア度>.json。tools/gen_tooltip_themes.py)。製作品・デザリアの武器はその色
        String themeKey = "mmmo_" + (desaria ? "desaria" : com.mmmo.loot.Gear.unidentified(stack) ? "unknown" : com.mmmo.loot.Gear.crafted(stack) ? "crafted" : g.rarity().getSerializedName());
        // 札: Simply Tooltips はアイテムの札の表(タグ minecraft:swords → 「SWORD」)を model の札より先に使うので、
        // 本作の装備はその表に今のレア度を入れておく(model を作った直後に札を引くので、その時のレア度になる)
        // 作った装備は札の横に作り手の名前(銘。依頼者の指示 2026-11-23)
        String maker = GearTooltip.makerText(stack);
        List<String> badges = maker == null || maker.isEmpty() ? List.of(rarity) : List.of(rarity, maker);
        itemBadges().put(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()), badges);
        Object defaultTheme = theme.getMethod("defaultTheme").invoke(null);
        return model.getConstructor(String.class, List.class, int.class, List.class, List.class, List.class, theme, upgrade, String.class, String.class,
                        net.minecraft.network.chat.Component.class, List.class)
                .newInstance(stack.getHoverName().getString(), badges, 0, new java.util.ArrayList<String>(), new java.util.ArrayList<String>(), extra,
                        defaultTheme, null, null, themeKey, null, null);
    }
}
