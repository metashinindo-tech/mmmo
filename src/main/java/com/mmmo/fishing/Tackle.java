package com.mmmo.fishing;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearSlot;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * 釣具(依頼者の決定 2026-12-13: 地域の漁師の店で売る・先の地域ほど強い・値段は 3 倍・説明は目録に)。
 * Hands-On Fishing と Tide 2 の部品(竿の素体・リール・糸・針・浮き・疑似餌・餌)と、本作の浮き({@link Charm})。
 * <ul>
 *   <li>値段 = その品のレベルの武器の値段 × 部位の倍率({@link Kind}。決まった時の案 × 3)</li>
 *   <li>竿の素体は Hands-On の竿(handson_fishing:rod)に材(rod_material)を付けた物。店の行の target が材</li>
 *   <li>本作の浮きは Hands-On の浮きの札(handson_fishing:floats)に入れて竿の浮きの枠に付く。Hands-On の数値は付かず、本作の効き目を持つ</li>
 * </ul>
 * 入っていない MOD の品は店に並ばない(値段 -1)。
 */
public final class Tackle {

    /** 部位と値段の倍率(武器の値段 × これ)。 */
    public enum Kind {
        ROD(1.5), REEL(0.9), LINE(0.45), HOOK(0.3), FLOAT(0.3), LURE(0.3), BAIT(0.06), CHARM(0.45), LORD_BAIT(0.6);

        public final double price;

        Kind(double price) {
            this.price = price;
        }
    }

    /**
     * 本作の浮きの効き目(依頼者の決定 2026-12-13。数は私の判断の初期値)。
     * @param luck  運(能力値。Tide はこの運で珍しい魚と主を選ぶ)
     * @param exp   釣りの経験の上乗せ(割合)
     * @param crate 釣るたびに地域の木箱がもう 1 つ出る確率
     * @param vel   この浮きで釣った木箱のヴェルの上乗せ(割合)
     * @param bossCut 主の魚の技で受ける傷を減らす割合
     */
    public record Charm(String id, int level, double luck, double exp, double crate, double vel, double bossCut) {}

    public static final List<Charm> CHARMS = List.of(
            new Charm("straw_float", 5, 0.5, 0.10, 0, 0, 0),
            new Charm("moss_float", 15, 1.0, 0.15, 0.03, 0, 0),
            new Charm("gold_dust_float", 25, 1.5, 0.20, 0.05, 0.20, 0),
            new Charm("ice_float", 35, 2.0, 0.25, 0.07, 0, 0.15),
            new Charm("wisp_float", 45, 2.5, 0.30, 0.10, 0, 0.25),
            new Charm("coin_float", 45, 3.0, 0.30, 0.15, 0.50, 0));   // カジノの景品
    private static final Map<String, Charm> CHARM_BY_ID = CHARMS.stream().collect(Collectors.toMap(c -> "mmmo:" + c.id(), Function.identity()));

    private Tackle() {}

    /** 本作の浮きの効き目(本作の浮きでなければ null)。 */
    @Nullable
    public static Charm charm(ItemStack s) {
        return s.isEmpty() ? null : CHARM_BY_ID.get(BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
    }

    /** 竿の浮きの枠の本作の浮きの効き目(無ければ null)。 */
    @Nullable
    public static Charm charmOn(ItemStack rod) {
        return HandsOn.isRod(rod) ? charm(HandsOn.tackle(rod, HandsOn.BOBBER)) : null;
    }

    /** 釣具の部位(釣具でなければ null)。名前の形で見る(Hands-On と Tide の部品の名前の付け方)。 */
    @Nullable
    public static Kind kind(ResourceLocation id) {
        String ns = id.getNamespace(), path = id.getPath();
        if (ns.equals("mmmo")) {
            if (CHARM_BY_ID.containsKey(id.toString())) return Kind.CHARM;
            return path.startsWith("lord_bait_") ? Kind.LORD_BAIT : null;
        }
        if (!ns.equals(HandsOn.MOD) && !ns.equals(Fishing.TIDE)) return null;
        if (path.equals("rod")) return ns.equals(HandsOn.MOD) ? Kind.ROD : null;
        if (path.endsWith("_reel")) return Kind.REEL;
        if (path.endsWith("_line")) return Kind.LINE;
        if (path.endsWith("_hook")) return Kind.HOOK;
        if (path.endsWith("_float") || path.endsWith("_bobber")) return Kind.FLOAT;
        if (path.endsWith("_spoon")) return Kind.LURE;
        if (path.equals("bait") || path.endsWith("_bait")) return Kind.BAIT;
        return null;
    }

    public static boolean is(ResourceLocation id) {
        return kind(id) != null;
    }

    /** 店とカジノで渡す品。竿は target を材にする(空なら木)。 */
    public static ItemStack stack(ResourceLocation id, String target) {
        Item item = BuiltInRegistries.ITEM.get(id);
        if (item == Items.AIR) return ItemStack.EMPTY;
        ItemStack s = new ItemStack(item);
        if (kind(id) == Kind.ROD && !target.isEmpty()) setMaterial(s, target);
        return s;
    }

    @SuppressWarnings("unchecked")
    private static void setMaterial(ItemStack rod, String material) {
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(HandsOn.MATERIAL);
        if (type != null) rod.set((DataComponentType<String>) type, material);
    }

    /** 店の値段(釣具でない・MOD が入っていない品は -1)。 */
    public static long price(BaselineData d, ResourceLocation id, int level) {
        Kind k = kind(id);
        if (k == null || BuiltInRegistries.ITEM.get(id) == Items.AIR) return -1L;
        return Math.max(1L, Math.round(Baseline.gearPrice(d, GearSlot.WEAPON, level) * k.price));
    }
}
