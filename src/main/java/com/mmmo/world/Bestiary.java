package com.mmmo.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.balance.MobRole;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.DropTable;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearGen;
import com.mmmo.mob.MobDef;
import com.mmmo.mob.MobDefs;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 魔物の図録(依頼者の決定 2026-11-15: マイセラとワディアで、その地域の魔物と落とし物の全部が分かる)。
 * 魔物 = 狩場の出現表・ダンジョンの波・祭壇のボス。素材はその敵の戦利品の表(loot_table)、装備と強化石は基準表、ボスカードは BossCards。
 * 装備の落とし物 = 場所ごとの表(DropTable)。組み立てはここ、画面(client/ui/BestiaryScreen)は行を並べるだけ。
 */
public final class Bestiary {

    public static final int MOBS = 0, PLACES = 1, FISH = 2;   // FISH = 釣りの記録(fishing/Fishing.openLog)

    private Bestiary() {}

    /** 図録の地域(会話の行い town:bestiary:&lt;地域&gt;)。 */
    public static Continent.Region region(String id) {
        return switch (id) {
            case "elda" -> Continent.Region.ELDA;
            case "calm" -> Continent.Region.CALM;
            case "glacie" -> Continent.Region.GLACIE;
            case "riefe" -> Continent.Region.RIEFE;   // ミルフェンの記録係(2026-11-21)
            case "noct" -> Continent.Region.NOCTE;    // ノクティアの記録係(2026-11-21)
            default -> null;
        };
    }

    public static boolean open(ServerPlayer p, String id) {
        Continent.Region r = region(id);
        if (r == null) {
            Mmmo.LOGGER.error("図録の地域 {} は無い", id);
            return false;
        }
        PacketDistributor.sendToPlayer(p, new BestiaryPayload(Component.translatable("bestiary.mmmo.title", Component.translatable("region.mmmo." + r.id)), build(p.server, r)));
        return true;
    }

    /** 1 体の魔物の出る所とレベルの幅(組み立ての途中)。 */
    private static final class Mob {
        int min = Integer.MAX_VALUE, max = 0;
        final Set<String> where = new LinkedHashSet<>();

        void add(int lo, int hi, String place) {
            min = Math.min(min, lo);
            max = Math.max(max, hi);
            where.add(place);
        }
    }

    public static List<BestiaryPayload.Entry> build(MinecraftServer server, Continent.Region region) {
        Map<String, Mob> mobs = new LinkedHashMap<>();
        for (WorldLayout.Zone z : WorldLayout.ZONES) {
            if (Continent.regionAt(z.x(), z.z()) != region) continue;
            com.mmmo.world.SpawnTable t = Spawner.LOADER.get(Mmmo.id(z.id()));
            if (t == null) continue;
            for (SpawnTable.Entry e : t.entries()) mobs.computeIfAbsent(e.mob().getPath(), k -> new Mob()).add(e.levelMin(), e.levelMax(), "zone.mmmo." + z.id());
        }
        for (DungeonSite s : Dungeons.ALL) {
            if (Continent.regionAt(s.entranceTop().getX(), s.entranceTop().getZ()) != region) continue;
            for (DungeonDef.Stage st : s.def().stages())
                for (List<DungeonDef.Group> wave : st.waves())
                    for (DungeonDef.Group g : wave) mobs.computeIfAbsent(g.mob().getPath(), k -> new Mob()).add(g.level(), g.level(), "place.mmmo." + s.id());
        }
        for (EldaAltars.Altar a : EldaAltars.EVERY) {
            if (Continent.regionAt(a.x(), a.z()) != region) continue;
            int lv = MobDefs.of(a.boss()).level();
            mobs.computeIfAbsent(a.boss(), k -> new Mob()).add(lv, lv, "altar.mmmo." + a.id());
        }
        // レイドのボス(2026-11-22: ダンジョンの主から外したレイドのボスも図録に残す)
        for (Raids.Site s : Raids.SITES) {
            net.minecraft.core.BlockPos b = s.bell();
            if (Continent.regionAt(b.getX(), b.getZ()) != region) continue;
            mobs.computeIfAbsent(s.id, k -> new Mob()).add(s.level, s.level, "bestiary.mmmo.raid");
        }
        List<Map.Entry<String, Mob>> sorted = new ArrayList<>(mobs.entrySet());
        sorted.sort((x, y) -> x.getValue().min != y.getValue().min ? Integer.compare(x.getValue().min, y.getValue().min) : x.getKey().compareTo(y.getKey()));
        BaselineData d = Baseline.data();
        List<BestiaryPayload.Entry> out = new ArrayList<>();
        for (Map.Entry<String, Mob> e : sorted) out.add(mob(server, d, e.getKey(), e.getValue()));
        out.add(rules(d));
        List<Map.Entry<ResourceLocation, DropTable>> tables = new ArrayList<>();
        for (Map.Entry<ResourceLocation, DropTable> t : DropTable.LOADER.all().entrySet())
            if (Continent.regionAt(t.getValue().x(), t.getValue().z()) == region) tables.add(t);
        tables.sort((x, y) -> Integer.compare(order(x.getKey().getPath()), order(y.getKey().getPath())) != 0
                ? Integer.compare(order(x.getKey().getPath()), order(y.getKey().getPath())) : x.getKey().getPath().compareTo(y.getKey().getPath()));
        for (Map.Entry<ResourceLocation, DropTable> t : tables) out.add(place(t.getKey().getPath(), t.getValue()));
        return out;
    }

    /** 場所の並び: 狩場・ダンジョン・洞窟。 */
    private static int order(String id) {
        if (Spawner.LOADER.get(Mmmo.id(id)) != null) return 0;
        return EldaCaves.byId(id) != null ? 2 : 1;
    }

    /** 場所の名前の鍵。 */
    public static String placeKey(String id) {
        if (Spawner.LOADER.get(Mmmo.id(id)) != null) return "zone.mmmo." + id;
        if (EldaCaves.byId(id) != null) return "cave.mmmo." + id;
        return "place.mmmo." + id;
    }

    private static String pct(double v) {
        double p = v * 100;
        return p >= 10 || p == Math.rint(p) ? String.valueOf(Math.round(p)) : p >= 1 ? String.format("%.1f", p) : String.format("%.2f", p);
    }

    private static MutableComponent head(String key, Object... args) {
        return Component.translatable(key, args).withStyle(ChatFormatting.GOLD);
    }

    private static BestiaryPayload.Entry mob(MinecraftServer server, BaselineData d, String id, Mob m) {
        MobDef def = MobDefs.of(id);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(m.min == m.max ? "bestiary.mmmo.level_one" : "bestiary.mmmo.level", m.min, m.max,
                Component.translatable("bestiary.mmmo.role." + def.role().getSerializedName())));
        MutableComponent where = Component.empty();
        int k = 0;
        for (String w : m.where) {
            if (k++ > 0) where.append(Component.translatable("bestiary.mmmo.sep"));
            where.append(Component.translatable(w));
        }
        lines.add(Component.translatable("bestiary.mmmo.where", where));
        lines.add(head("bestiary.mmmo.drops"));
        List<Component> mats = materials(server, id);
        if (mats.isEmpty()) lines.add(Component.translatable("bestiary.mmmo.none"));
        lines.addAll(mats);
        lines.add(Component.translatable("bestiary.mmmo.gear", pct(d.growth().drops().chanceOf(def.role()))));
        if (d.enhance().stoneDropOf(def.role()) > 0) lines.add(Component.translatable("bestiary.mmmo.stone", pct(d.enhance().stoneDropOf(def.role()))));
        if (com.mmmo.loot.BossCards.LINES.containsKey(id)) lines.add(Component.translatable("bestiary.mmmo.card", pct(com.mmmo.loot.BossCards.DROP_CHANCE)));
        return new BestiaryPayload.Entry(MOBS, Component.translatable("entity.mmmo." + id), lines);
    }

    /** 戦利品の表(data/mmmo/loot_table/entities/&lt;敵&gt;.json)から、素材と確率の行。 */
    public static List<Component> materials(MinecraftServer server, String id) {
        List<Component> out = new ArrayList<>();
        Optional<Resource> res = server.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(Mmmo.MOD_ID, "loot_table/entities/" + id + ".json"));
        if (res.isEmpty()) return out;
        try (Reader r = res.get().openAsReader()) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            for (JsonElement pe : root.has("pools") ? root.getAsJsonArray("pools") : new JsonArray()) {
                JsonObject pool = pe.getAsJsonObject();
                double chance = 1;
                if (pool.has("conditions"))
                    for (JsonElement c : pool.getAsJsonArray("conditions"))
                        if (c.getAsJsonObject().get("condition").getAsString().equals("minecraft:random_chance")) chance *= c.getAsJsonObject().get("chance").getAsDouble();
                for (JsonElement ee : pool.getAsJsonArray("entries")) {
                    JsonObject e = ee.getAsJsonObject();
                    if (!e.has("name")) continue;
                    var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(e.get("name").getAsString()));
                    String count = "1";
                    if (e.has("functions"))
                        for (JsonElement f : e.getAsJsonArray("functions")) {
                            JsonObject fo = f.getAsJsonObject();
                            if (!fo.get("function").getAsString().equals("minecraft:set_count")) continue;
                            JsonElement c = fo.get("count");
                            count = c.isJsonPrimitive() ? c.getAsString() : c.getAsJsonObject().get("min").getAsInt() + "〜" + c.getAsJsonObject().get("max").getAsInt();
                        }
                    out.add(Component.translatable("bestiary.mmmo.material", item.getDescription(), count, pct(chance)));
                }
            }
        } catch (Exception ex) {
            Mmmo.LOGGER.error("図録: {} の戦利品の表が読めない", id, ex);
        }
        return out;
    }

    /** 装備の落とし物の決まり(基準表のまま)。 */
    private static BestiaryPayload.Entry rules(BaselineData d) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("bestiary.mmmo.rules.body"));
        lines.add(head("bestiary.mmmo.rules.chance"));
        for (MobRole r : MobRole.values())
            lines.add(Component.translatable("bestiary.mmmo.rules.role", Component.translatable("bestiary.mmmo.role." + r.getSerializedName()), pct(d.growth().drops().chanceOf(r))));
        lines.add(head("bestiary.mmmo.rules.rarity"));
        double total = 0;
        for (GearRarity r : GearRarity.values()) total += d.growth().drops().weight(r);
        for (GearRarity r : GearRarity.values())
            lines.add(Component.translatable("bestiary.mmmo.rules.rarity_row", Component.translatable(Gear.rarityKey(r)), pct(total <= 0 ? 0 : d.growth().drops().weight(r) / total)));
        return new BestiaryPayload.Entry(PLACES, Component.translatable("bestiary.mmmo.rules"), lines);
    }

    private static Component names(List<AffixType> types) {
        if (types.isEmpty()) return Component.translatable("bestiary.mmmo.no_affix");
        MutableComponent c = Component.empty();
        for (int i = 0; i < types.size(); i++) {
            if (i > 0) c.append(Component.translatable("bestiary.mmmo.sep"));
            c.append(Component.translatable("affixname.mmmo." + types.get(i).id()));
        }
        return c;
    }

    /** 1 か所の表: レア度ごとに、武器・防具・装飾品の追加効果とマイナスになる種類。 */
    private static BestiaryPayload.Entry place(String id, DropTable t) {
        List<Component> lines = new ArrayList<>();
        boolean accessories = false;
        for (DropTable.Entry e : t.entries()) accessories |= GearGen.group(Gear.slotOf(new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(e.item())))) == 2;
        lines.add(Component.translatable(accessories ? "bestiary.mmmo.place.all_acc" : "bestiary.mmmo.place.all"));
        for (GearRarity r : GearRarity.values()) {
            List<AffixType>[] groups = new List[3];
            Set<AffixType> neg = new LinkedHashSet<>();
            for (DropTable.Entry e : t.entries()) {
                if (e.rarity() != r) continue;
                int g = GearGen.group(Gear.slotOf(new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(e.item()))));
                if (groups[g] == null) groups[g] = e.affixes();
                neg.addAll(e.negative());
            }
            if (groups[0] == null && groups[1] == null && groups[2] == null) continue;
            lines.add(head(Gear.rarityKey(r)));
            String[] keys = {"bestiary.mmmo.place.weapon", "bestiary.mmmo.place.armor", "bestiary.mmmo.place.accessory"};
            for (int g = 0; g < 3; g++) if (groups[g] != null) lines.add(Component.translatable(keys[g], names(groups[g])));
            if (!neg.isEmpty()) lines.add(Component.translatable("bestiary.mmmo.place.negative", names(List.copyOf(neg))).withStyle(ChatFormatting.RED));
        }
        return new BestiaryPayload.Entry(PLACES, Component.translatable(placeKey(id)), lines);
    }
}
