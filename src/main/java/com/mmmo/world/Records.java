package com.mmmo.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.loot.AffixType;
import com.mmmo.loot.DropTable;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearGen;
import com.mmmo.mob.MobDef;
import com.mmmo.mob.MobDefs;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 地域の記録(依頼者の決定 2026-11-15: 葦の町ヨシカでしかできないこと = ノクトの敵の情報と落とし物の情報が全部分かる)。
 * その地域の狩場・洞窟・ダンジョンに出る敵(レベル・役目・出る所・技・攻略・効きにくい状態・素材の落とし物)と、
 * 場所ごとの装備の落とし物の表(部位とレア度ごとの追加効果の種類)を、今のデータから作って画面へ送る。文は record.mmmo.* と各名前の鍵。
 */
public final class Records {

    private Records() {}

    /** 会話の行い record:<地域>(noct = ノクト湿地)。 */
    public static void open(ServerPlayer p, String id) {
        Continent.Region region = switch (id) {
            case "noct" -> Continent.Region.NOCTE;
            default -> null;
        };
        if (region == null) return;
        PacketDistributor.sendToPlayer(p, build(p.server, region));
    }

    /** 場所(狩場・洞窟・ダンジョン・祭壇)。kind = zone / cave / dungeon / altar。 */
    record Place(String id, String kind, Component name, List<ResourceLocation> mobs) {}

    static List<Place> places(Continent.Region region) {
        List<Place> out = new ArrayList<>();
        for (WorldLayout.Zone z : WorldLayout.ZONES) {
            if (Continent.regionAt(z.x(), z.z()) != region) continue;
            List<ResourceLocation> mobs = new ArrayList<>();
            SpawnTable t = Spawner.LOADER.get(Mmmo.id(z.id()));
            if (t != null) for (SpawnTable.Entry e : t.entries()) mobs.add(e.mob());
            out.add(new Place(z.id(), "zone", Component.translatable("zone.mmmo." + z.id()), mobs));
        }
        for (EldaCaves.Cave c : EldaCaves.EVERY) {
            if (Continent.regionAt(c.x(), c.z()) != region) continue;
            List<ResourceLocation> mobs = new ArrayList<>();
            CaveDef d = Explore.LOADER.get(Mmmo.id(c.id()));
            if (d != null) {
                for (SpawnTable.Entry e : d.entries()) mobs.add(e.mob());
                mobs.add(d.elite());
            }
            out.add(new Place(c.id(), "cave", Component.translatable("cave.mmmo." + c.id()), mobs));
        }
        for (DungeonSite s : Dungeons.ALL) {
            if (Continent.regionAt(s.entranceTop().getX(), s.entranceTop().getZ()) != region) continue;
            List<ResourceLocation> mobs = new ArrayList<>();
            for (DungeonDef.Stage st : s.def().stages()) for (var wave : st.waves()) for (DungeonDef.Group g : wave) mobs.add(g.mob());
            out.add(new Place(s.id(), "dungeon", Component.translatable("place.mmmo." + s.id()), mobs));
        }
        for (EldaAltars.Altar a : EldaAltars.EVERY) {
            if (Continent.regionAt(a.x(), a.z()) != region) continue;
            out.add(new Place(a.id(), "altar", Component.translatable("altar.mmmo." + a.id()), List.of(Mmmo.id(a.boss()))));
        }
        return out;
    }

    public static RecordPayload build(MinecraftServer server, Continent.Region region) {
        List<Place> places = places(region);
        // 敵 → 出る所
        Map<ResourceLocation, Set<Place>> where = new LinkedHashMap<>();
        for (Place pl : places) for (ResourceLocation m : pl.mobs()) where.computeIfAbsent(m, k -> new LinkedHashSet<>()).add(pl);
        List<ResourceLocation> mobs = new ArrayList<>(where.keySet());
        mobs.sort(Comparator.comparingInt((ResourceLocation m) -> MobDefs.of(m.getPath()).level()).thenComparing(ResourceLocation::getPath));
        List<RecordPayload.Page> pages = new ArrayList<>();
        for (ResourceLocation m : mobs) pages.add(enemyPage(server, m, where.get(m), region));
        for (Place pl : places) {
            DropTable t = DropTable.LOADER.get(Mmmo.id(pl.id()));
            if (t != null) pages.add(placePage(pl, t));
        }
        return new RecordPayload(Component.translatable("record.mmmo.title." + region.id), pages);
    }

    private static MutableComponent joined(List<Component> parts) {
        MutableComponent out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) out.append("・");
            out.append(parts.get(i));
        }
        return out;
    }

    static RecordPayload.Page enemyPage(MinecraftServer server, ResourceLocation mob, Set<Place> at, Continent.Region home) {
        String id = mob.getPath();
        MobDef d = MobDefs.of(id);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("record.mmmo.level", d.level(), Component.translatable("record.mmmo.role." + d.role().getSerializedName())));
        List<Component> names = new ArrayList<>();
        for (Place pl : at) names.add(pl.name());
        lines.add(Component.translatable("record.mmmo.places", joined(names)));
        lines.add(Component.translatable("record.mmmo.moves." + id));
        lines.add(Component.translatable("record.mmmo.tip." + id));
        if (!d.resist().isEmpty()) {
            List<Component> rs = new ArrayList<>();
            d.resist().entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(e -> rs.add(Component.translatable("effect.mmmo." + e.getKey()).append(" " + Math.round(e.getValue() * 100) + "%")));
            lines.add(Component.translatable("record.mmmo.resist", joined(rs)));
        }
        // 属性(2026-11-16): 攻撃の属性と弱点・耐性(定義が無ければ棲む地域の既定)
        {
            com.mmmo.combat.element.Element el = com.mmmo.combat.element.Element.byId(d.attackElement());
            if (el == null) el = com.mmmo.combat.element.Elements.regionElement(home);
            List<Component> weak = new ArrayList<>(), strong = new ArrayList<>();
            for (com.mmmo.combat.element.Element e : com.mmmo.combat.element.Element.values()) {
                // 属性の守り(+ = 耐性、− = 弱点。Wynncraft の Def と Weak)
                double m = d.elements().isEmpty() ? (e == com.mmmo.combat.element.Elements.regionElement(home) ? com.mmmo.combat.element.Elements.RESIST
                        : e == com.mmmo.combat.element.Elements.regionElement(home).weakTo() ? -com.mmmo.combat.element.Elements.WEAK : 0) : d.elements().getOrDefault(e.id(), 0F);
                if (m < 0) weak.add(Component.translatable(e.nameKey()));
                else if (m > 0) strong.add(Component.translatable(e.nameKey()));
            }
            lines.add(Component.translatable("record.mmmo.elements", Component.translatable(el.nameKey()),
                    weak.isEmpty() ? Component.literal("-") : joined(weak), strong.isEmpty() ? Component.literal("-") : joined(strong)));
        }
        Drop drop = materialDrop(server, id);
        if (drop != null) lines.add(Component.translatable("record.mmmo.drop", drop.item().getDescription(), Math.round(drop.chance() * 100)));
        lines.add(Component.translatable("record.mmmo.gear_note"));
        return new RecordPayload.Page(Component.translatable("entity.mmmo." + id), lines);
    }

    record Drop(Item item, float chance) {}

    /** 敵の素材の落とし物(loot_table/entities/<敵>.json の最初の品と確率)。読めなければ null。 */
    @Nullable
    static Drop materialDrop(@Nullable MinecraftServer server, String mob) {
        if (server == null) return null;
        var res = server.getResourceManager().getResource(Mmmo.id("loot_table/entities/" + mob + ".json"));
        if (res.isEmpty()) return null;
        try (Reader r = res.get().openAsReader()) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            for (JsonElement pool : root.getAsJsonArray("pools")) {
                JsonObject po = pool.getAsJsonObject();
                String name = po.getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString();
                float chance = 1F;
                if (po.has("conditions"))
                    for (JsonElement c : po.getAsJsonArray("conditions"))
                        if (c.getAsJsonObject().has("chance")) chance = c.getAsJsonObject().get("chance").getAsFloat();
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(name));
                return new Drop(item, chance);
            }
        } catch (Exception e) {
            Mmmo.LOGGER.warn("落とし物の表を読めない: {} {}", mob, e.toString());
        }
        return null;
    }

    static RecordPayload.Page placePage(Place pl, DropTable t) {
        List<Component> lines = new ArrayList<>();
        List<Component> mobNames = new ArrayList<>();
        for (ResourceLocation m : new LinkedHashSet<>(pl.mobs())) mobNames.add(Component.translatable("entity.mmmo." + m.getPath()));
        lines.add(Component.translatable("record.mmmo.enemies", joined(mobNames)));
        // 部位(武器・防具・装飾品)の数
        Set<Item>[] parts = new Set[] {new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>()};
        for (DropTable.Entry e : t.entries()) {
            Item item = BuiltInRegistries.ITEM.get(e.item());
            parts[GearGen.group(Gear.slotOf(new ItemStack(item)))].add(item);
        }
        List<Component> kinds = new ArrayList<>();
        for (int g = 0; g < 3; g++) if (!parts[g].isEmpty()) kinds.add(Component.translatable("record.mmmo.part." + g, parts[g].size()));
        lines.add(Component.translatable("record.mmmo.gear", joined(kinds)));
        for (GearRarity r : GearRarity.values()) {
            Map<Integer, String> seen = new LinkedHashMap<>();
            for (int g = 0; g < 3; g++) {
                for (DropTable.Entry e : t.entries()) {
                    if (e.rarity() != r || GearGen.group(Gear.slotOf(new ItemStack(BuiltInRegistries.ITEM.get(e.item())))) != g || seen.containsKey(g)) continue;
                    seen.put(g, "");
                    MutableComponent affixes = Component.empty();
                    if (e.affixes().isEmpty()) affixes.append(Component.translatable("record.mmmo.no_affix"));
                    for (int i = 0; i < e.affixes().size(); i++) {
                        AffixType a = e.affixes().get(i);
                        if (i > 0) affixes.append("・");
                        if (e.negative().contains(a)) affixes.append("−");
                        affixes.append(Component.translatable("record.mmmo.affix." + a.id()));
                    }
                    lines.add(Component.translatable("record.mmmo.rarity_line", Component.translatable("rarity.mmmo." + r.getSerializedName()),
                            Component.translatable("record.mmmo.part_name." + g), affixes));
                }
            }
        }
        return new RecordPayload.Page(pl.name(), lines);
    }
}
