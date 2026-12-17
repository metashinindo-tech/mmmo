package com.mmmo.loot;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mmmo.core.registry.ModDataComponents;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * 装備の立体の見た目と名前(依頼者の指示 2026-11-17)。見た目はレア度で変えず、落とし物の場所ごとに 1 組・製作の地域ごとに 1 組・
 * 印の無い装備(店など)は「基本」の 1 組。落とし物の装備の名前はカタカナの造語(場所ごとに武器で 1 つ・防具で 1 つ。例「クシャナーンの剣」)。
 * 並びと絵・モデルは tools/gen_gear3d.py が書く(assets/mmmo/gear_looks.json。番号 = モデルの性質 mmmo:look)。
 */
public final class GearLooks {

    public static final String BASE = "base";
    public static final String CRAFT_PREFIX = "craft_";
    /** レイドの固有武器(loot/RaidGear。見た目は tools/gen_raid_gear.py。名前は武器の種類ごとの固有名)。 */
    public static final String RAID_PREFIX = "raid_";
    private static final String FILE = "/assets/mmmo/gear_looks.json";
    /** 名前の付く種類(基礎の装備のアイテムの名前 → 名前の組: weapon・armor・acc)。装飾品は 2026-11-17(tools/gen_acc_looks.py)。 */
    private static final Map<String, String> KINDS = Map.ofEntries(Map.entry("sword", "weapon"), Map.entry("spear", "weapon"), Map.entry("dagger", "weapon"),
            Map.entry("bow", "weapon"), Map.entry("staff", "weapon"), Map.entry("helm", "armor"), Map.entry("armor", "armor"), Map.entry("greaves", "armor"),
            Map.entry("boots", "armor"), Map.entry("ring", "acc"), Map.entry("necklace", "acc"), Map.entry("bracelet", "acc"));

    private static List<String> ids;
    private static Map<String, Integer> index;
    /** 1 部位だけの見た目(カジノの帽子・外套)の着せられる品(gear_looks.json の slots)。無い見た目はどの品にも着せられる。 */
    private static Map<String, java.util.Set<String>> slots;
    /** 防具の型(品 helm・armor・greaves・boots → 型。gear_looks.json の armor)。形は型ごとに共通(geo/gear_shape/<品>_<型>)、絵だけ見た目ごと(依頼者の指示 2026-12-08)。 */
    private static Map<String, Map<String, String>> armor;

    private GearLooks() {}

    private static synchronized void load() {
        if (ids != null) return;
        List<String> out = new ArrayList<>();
        Map<String, java.util.Set<String>> sl = new HashMap<>();
        Map<String, Map<String, String>> ar = new HashMap<>();
        try (InputStream in = GearLooks.class.getResourceAsStream(FILE)) {
            if (in != null) {
                JsonArray arr = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("looks");
                for (JsonElement e : arr) {
                    String id = e.getAsJsonObject().get("id").getAsString();
                    out.add(id);
                    if (e.getAsJsonObject().has("slots")) {
                        java.util.Set<String> s = new java.util.HashSet<>();
                        for (JsonElement k : e.getAsJsonObject().getAsJsonArray("slots")) s.add(k.getAsString());
                        sl.put(id, java.util.Set.copyOf(s));
                    }
                    if (e.getAsJsonObject().has("armor")) {
                        Map<String, String> m = new HashMap<>();
                        for (var k : e.getAsJsonObject().getAsJsonObject("armor").entrySet()) m.put(k.getKey(), k.getValue().getAsString());
                        ar.put(id, Map.copyOf(m));
                    }
                }
            }
        } catch (Exception e) {
            com.mmmo.Mmmo.LOGGER.warn("gear_looks.json を読めない: {}", e.toString());
        }
        if (out.isEmpty()) out.add(BASE);
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < out.size(); i++) idx.put(out.get(i), i);
        ids = List.copyOf(out);
        index = idx;
        slots = Map.copyOf(sl);
        armor = Map.copyOf(ar);
    }

    /** 部位の品の名前(防具の型を引く鍵)。 */
    @Nullable
    public static String armorItem(net.minecraft.world.entity.EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> "helm";
            case CHEST -> "armor";
            case LEGS -> "greaves";
            case FEET -> "boots";
            default -> null;
        };
    }

    /** 着ている品の防具の型の形の名前(型の無い見た目は null)。 */
    @Nullable
    public static String armorShape(ItemStack stack, net.minecraft.world.entity.EquipmentSlot slot) {
        String item = armorItem(slot);
        return item == null ? null : armorShape(lookFor(stack), item);
    }

    /** 見た目の防具の型の形の名前(<品>_<型>)。型の無い見た目(見本)は null(見た目ごとの形を使う)。 */
    @Nullable
    public static String armorShape(String look, String item) {
        load();
        Map<String, String> m = armor.get(look);
        String t = m == null ? null : m.get(item);
        return t == null ? null : item + "_" + t;
    }

    public static List<String> all() {
        load();
        return ids;
    }

    /** 見た目の番号(無ければ 0 = 基本)。 */
    public static int index(@Nullable String id) {
        load();
        return id == null ? 0 : index.getOrDefault(id, 0);
    }

    public static boolean known(String id) {
        load();
        return index.containsKey(id);
    }

    /** 落とし物に場所の見た目を付ける(場所が分からない・一覧に無い時は付けない)。 */
    public static void mark(ItemStack stack, @Nullable String place) {
        if (place == null || stack.isEmpty() || !known(place) || !KINDS.containsKey(kindOf(stack))) return;
        stack.set(ModDataComponents.LOOK.get(), place);
    }

    @Nullable
    public static String of(ItemStack stack) {
        return stack.get(ModDataComponents.LOOK.get());
    }

    /** 見た目の書で着せた見た目(無ければ null)。 */
    @Nullable
    public static String skin(ItemStack stack) {
        String s = stack.get(ModDataComponents.SKIN.get());
        return s != null && known(s) ? s : null;
    }

    /** モデルの性質 mmmo:look に使う見た目: 着せた見た目 → 印。 */
    @Nullable
    public static String shown(ItemStack stack) {
        String s = skin(stack);
        return s != null ? s : of(stack);
    }

    /** その見た目を、その品(兜・剣など)に着せられるか。装飾品と、見た目の一覧に無い品には着せない。 */
    public static boolean fits(String look, ItemStack stack) {
        load();
        String kind = kindOf(stack);
        String group = KINDS.get(kind);
        if (group == null || group.equals("acc") || !known(look) || look.equals(BASE)) return false;
        java.util.Set<String> only = slots.get(look);
        return only == null || only.contains(kind);
    }

    /** 1 部位だけの見た目なら、その品の名前(helm・armor)。どの品にも着せられる見た目は空。 */
    public static java.util.Set<String> slotsOf(String look) {
        load();
        return slots.getOrDefault(look, java.util.Set.of());
    }

    /**
     * 見た目の書を使う: 身に着けた防具 4 つと、もう片方の手の品(武器)に、着せられる物だけ見た目を着せる(性能と名前は変えない)。
     * clear = true なら、同じ所から着せた見た目を外す。変えた品の数。
     */
    public static int dress(net.minecraft.world.entity.player.Player p, net.minecraft.world.InteractionHand bookHand, String look, boolean clear) {
        List<ItemStack> targets = new ArrayList<>();
        for (net.minecraft.world.entity.EquipmentSlot s : new net.minecraft.world.entity.EquipmentSlot[] {net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET})
            targets.add(p.getItemBySlot(s));
        targets.add(p.getItemInHand(bookHand == net.minecraft.world.InteractionHand.MAIN_HAND ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND));
        int n = 0;
        for (ItemStack s : targets) {
            if (s.isEmpty()) continue;
            if (clear) {
                if (s.has(ModDataComponents.SKIN.get())) {
                    s.remove(ModDataComponents.SKIN.get());
                    n++;
                }
            } else if (fits(look, s) && !look.equals(s.get(ModDataComponents.SKIN.get()))) {
                s.set(ModDataComponents.SKIN.get(), look);
                n++;
            }
        }
        return n;
    }

    /** 防具の上から羽織る見た目か(鎧だけの 1 部位の見た目 = 外套。依頼者の決定 2026-11-26「防具の上から」)。 */
    public static boolean isOverlay(String look) {
        java.util.Set<String> only = slotsOf(look);
        return only.size() == 1 && only.contains("armor");
    }

    /** 着ている鎧の上に重ねて描く外套(無ければ null。client/GearArmorRenderer)。 */
    @Nullable
    public static String overlay(ItemStack stack) {
        String sk = skin(stack);
        return sk != null && isOverlay(sk) ? sk : null;
    }

    /** 描く見た目: 見た目の書で着せた見た目(外套は除く。外套は上に重ねる)→ 印 → 製作の地域の品なら地域 → 基本。 */
    public static String lookFor(ItemStack stack) {
        String sk = skin(stack);
        if (sk != null && !isOverlay(sk)) return sk;
        String l = of(stack);
        if (l != null && known(l)) return l;
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        int cut = path.indexOf('_');
        if (cut > 0 && known(CRAFT_PREFIX + path.substring(0, cut))) return CRAFT_PREFIX + path.substring(0, cut);
        return BASE;
    }

    private static String kindOf(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    /** 落とし物の名前(「クシャナーンの剣」)。印の無い装備・製作の品は null(元の名前のまま)。 */
    @Nullable
    public static Component name(ItemStack stack) {
        String l = of(stack);
        if (l == null || l.equals(BASE) || l.startsWith(CRAFT_PREFIX)) return null;
        String kind = kindOf(stack);
        String group = KINDS.get(kind);
        if (group == null) return null;
        if (l.startsWith(RAID_PREFIX)) return "weapon".equals(group) ? Component.translatable("gear.mmmo.raid_name." + l.substring(RAID_PREFIX.length()) + "." + kind) : null;
        return Component.translatable("gear.mmmo.look_name", Component.translatable("look.mmmo." + l + "." + group),
                Component.translatable("gear.mmmo.kind." + kind));
    }
}
