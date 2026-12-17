package com.mmmo.craft;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.MobRole;
import com.mmmo.economy.ShopDef;
import com.mmmo.world.Continent;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * 製作のレシピ書の手に入れ方(依頼者の決定 2026-11-15: レシピ書を混ぜて手に入れる。数値は私の判断の初期値)。
 * <ul>
 *   <li>冒険者の装備・ふつうの薬と料理(前からのレシピ)は最初から作れる</li>
 *   <li>店: その地域の鍛冶屋 = 地域の武器 5・防具 4、雑貨屋 = 地域の料理 3・回復薬・マナ薬。値段 = スキルブック × PRICE</li>
 *   <li>敵と宝箱(珍しいレシピ = 地域の装飾品 3・霊薬): その地域の精鋭 ELITE_CHANCE、ボス BOSS_CHANCE、神秘の宝箱は必ず 1 冊</li>
 * </ul>
 * 地域の店の名前: 序章は smith・general、他は 地域_smith・地域_general(ノクトは noct_)。
 */
public final class RecipeBooks {

    public static final ResourceLocation BOOK = Mmmo.id("recipe_book");
    public static final double PRICE = 0.5, ELITE_CHANCE = 0.04, BOSS_CHANCE = 0.25;

    private RecipeBooks() {}

    /** 地域の名前(CraftedGear.REGIONS)。終章などは null。 */
    @Nullable
    public static String region(Continent.Region r) {
        return switch (r) {
            case RIEFE -> "riefe";
            case ELDA -> "elda";
            case CALM -> "calm";
            case GLACIE -> "glacie";
            case NOCTE -> "nocte";
            default -> null;
        };
    }

    @Nullable
    public static String regionAt(Vec3 pos) {
        return region(Continent.regionAt(pos.x, pos.z));
    }

    /** 店の地域と種類(鍛冶屋 = true)。地域の店でなければ null。 */
    @Nullable
    private static String shopRegion(String shop) {
        int town = shop.indexOf("__");   // 町の雑貨(<地域の雑貨>__<町>。tools/gen_town_general.py)は地域の雑貨と同じ
        if (town > 0) shop = shop.substring(0, town);
        return switch (shop) {
            case "smith", "general" -> "riefe";
            case "elda_smith", "elda_general" -> "elda";
            case "calm_smith", "calm_general" -> "calm";
            case "glacie_smith", "glacie_general" -> "glacie";
            case "noct_smith", "noct_general" -> "nocte";
            default -> null;
        };
    }

    /** 店で売るレシピ。 */
    public static List<String> shopRecipes(String shop) {
        String r = shopRegion(shop);
        List<String> out = new ArrayList<>();
        if (r == null) return out;
        if (shop.endsWith("smith")) {
            for (String k : CraftedGear.WEAPONS) out.add(recipe(r, k));
            for (String k : CraftedGear.ARMORS) out.add(recipe(r, k));
        } else {
            for (String k : CraftedGear.MEALS) out.add(recipe(r, k));
            out.add(recipe(r, "heal"));
            out.add(recipe(r, "mana"));
        }
        return out;
    }

    /** 敵と宝箱で落ちる珍しいレシピ(地域の装飾品 3・霊薬)。 */
    public static List<String> rareRecipes(String region) {
        List<String> out = new ArrayList<>();
        for (String k : CraftedGear.ACCESSORIES) out.add(recipe(region, k));
        out.add(recipe(region, "elixir"));
        return out;
    }

    public static String recipe(String region, String kind) {
        return Mmmo.id(CraftedGear.id(region, kind)).toString();
    }

    /** 店の品にレシピ書を足す(レシピ書は item = mmmo:recipe_book、target = レシピ、level = 素材のレベル)。 */
    public static ShopDef withBooks(ResourceLocation shop, ShopDef def) {
        List<String> add = shopRecipes(shop.getPath());
        if (add.isEmpty()) return def;
        List<ShopDef.Entry> items = new ArrayList<>(def.items());
        for (String r : add) {
            RecipeDef rd = Crafting.RECIPES.get(ResourceLocation.parse(r));
            if (rd == null) continue;
            int level = rd.material().map(m -> Crafting.MATERIALS.get(m)).map(MaterialDef::levelMin).orElse(1);
            items.add(new ShopDef.Entry(BOOK, level, "", r));
        }
        return new ShopDef(List.copyOf(items), def.sell(), def.repair(), def.enhance(), def.identify());
    }

    /** 倒した時(その地域の精鋭とボスがまれに珍しいレシピ書を落とす)。 */
    public static void onKill(ServerPlayer killer, MobRole role, Vec3 pos) {
        double chance = role == MobRole.BOSS ? BOSS_CHANCE : role == MobRole.ELITE ? ELITE_CHANCE : 0;
        if (chance <= 0 || killer.getRandom().nextDouble() >= chance) return;
        give(killer, pos);
    }

    /** 神秘の宝箱を開けた時(必ず 1 冊)。 */
    public static void onChest(ServerPlayer p, Vec3 pos) {
        give(p, pos);
    }

    private static void give(ServerPlayer p, Vec3 pos) {
        String region = regionAt(pos);
        if (region == null) return;
        List<String> pool = rareRecipes(region);
        String r = pool.get(p.getRandom().nextInt(pool.size()));
        if (Crafting.RECIPES.get(ResourceLocation.parse(r)) == null) return;
        ItemStack book = RecipeBookItem.of(r);
        com.mmmo.house.Mail.give(p, book);
        p.sendSystemMessage(Component.translatable("mmmo.recipe_book.found", book.getHoverName()));
    }
}
