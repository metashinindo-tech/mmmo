package com.mmmo.economy;

import com.mmmo.craft.Crafting;
import com.mmmo.craft.MaterialDef;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 素材専用の倉庫(依頼者の指示 2026-11-15: 買うと使える。並べ替え・効き目ごとの絞り込み・名前で探せる)。
 * 生産の素材(Crafting.MATERIALS のどれかに当たる物)だけを、アイテムと★ごとの数で預かる(枠の数の限りは無い)。画面は client/ui/BankScreen。
 *
 * @param owned  買ったか
 * @param counts 預けた数(鍵 = アイテムの ID + "#" + ★)
 */
public record MaterialBank(boolean owned, Map<String, Long> counts) {

    public static final MaterialBank NEW = new MaterialBank(false, Map.of());

    public static final Codec<MaterialBank> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("owned", false).forGetter(MaterialBank::owned),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("counts", Map.of()).forGetter(MaterialBank::counts)
    ).apply(i, MaterialBank::new));

    /** 預けた 1 種類(item = アイテムの ID、tier = ★)。 */
    public record Entry(String item, int tier, long count) {}

    public static String key(String item, int tier) {
        return item + "#" + tier;
    }

    public MaterialBank withOwned() {
        return new MaterialBank(true, counts);
    }

    public long count(String item, int tier) {
        return counts.getOrDefault(key(item, tier), 0L);
    }

    public MaterialBank plus(String item, int tier, long n) {
        Map<String, Long> m = new HashMap<>(counts);
        long v = m.getOrDefault(key(item, tier), 0L) + n;
        if (v <= 0) m.remove(key(item, tier));
        else m.put(key(item, tier), v);
        return new MaterialBank(owned, m);
    }

    /** 預けた物の一覧(並びは決まらない。画面で並べ替える)。 */
    public List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        for (Map.Entry<String, Long> e : counts.entrySet()) {
            int at = e.getKey().lastIndexOf('#');
            if (at <= 0 || e.getValue() <= 0) continue;
            int tier;
            try {
                tier = Integer.parseInt(e.getKey().substring(at + 1));
            } catch (NumberFormatException ex) {
                continue;
            }
            out.add(new Entry(e.getKey().substring(0, at), tier, e.getValue()));
        }
        return out;
    }

    // ---- 素材の見分け

    /** そのアイテムに当たる素材の定義(無ければ null)。 */
    @javax.annotation.Nullable
    public static MaterialDef defOf(ItemStack s) {
        if (s.isEmpty()) return null;
        for (MaterialDef m : Crafting.MATERIALS.all().values()) if (m.matches(s)) return m;
        return null;
    }

    public static boolean isMaterial(ItemStack s) {
        return defOf(s) != null;
    }

    /** 持ち物の素材を全部預けた後の記録と、預けた数(持ち物は減らす)。手に持っている枠も預ける。 */
    public static MaterialBank depositAll(MaterialBank bank, Inventory inv) {
        MaterialBank out = bank;
        for (int k = 0; k < inv.items.size(); k++) {
            ItemStack s = inv.items.get(k);
            if (!isMaterial(s)) continue;
            String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
            out = out.plus(id, Crafting.tierOf(s), s.getCount());
            inv.items.set(k, ItemStack.EMPTY);
        }
        inv.setChanged();
        return out;
    }

    /** 取り出す物(数は預けた数と最大の重なりまで)。無ければ空。 */
    public static ItemStack stackOf(MaterialBank bank, String item, int tier, int want) {
        ResourceLocation id = ResourceLocation.tryParse(item);
        Item it = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        if (it == Items.AIR) return ItemStack.EMPTY;
        ItemStack s = new ItemStack(it);
        int n = (int) Math.min(Math.min(want, s.getMaxStackSize()), bank.count(item, tier));
        if (n <= 0) return ItemStack.EMPTY;
        s.setCount(n);
        return Crafting.withTier(s, tier);
    }
}
