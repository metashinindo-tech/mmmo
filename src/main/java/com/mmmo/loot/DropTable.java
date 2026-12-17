package com.mmmo.loot;

import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.data.RpgJsonLoader;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/**
 * 場所ごとの装備の落とし物の表(data/mmmo/rpg/drops/&lt;場所&gt;.json)。依頼者の決定 2026-11-14: 地域の場所ごとに、落とす武器種と付与内容は
 * 決まっていて、変わるのは値だけ。場所は円(中心と半径)。表の選び方は at: 円の中の表 → 無ければ同じ地域の一番近い地上の表(狩場から
 * 引き離して倒しても、その地域の決まりのまま。装飾品を落とす洞窟の表は地下で倒した時だけ)→ 地域に表が 1 つも無ければ今までどおり。
 *
 * @param x       中心
 * @param z       中心
 * @param radius  半径
 * @param underground 地下だけの表(洞窟)。地面より下で倒した時だけ使う
 * @param entries 落とす装備(アイテム・レア度・追加効果の種類はどれも決まっている。値だけが乱数)
 */
public record DropTable(int x, int z, int radius, boolean underground, List<Entry> entries) {

    /** 地下と見なす深さ(地面の一番上からの差)。 */
    public static final int UNDER = 2;

    /**
     * 落とす装備 1 つ。
     *
     * @param item     装備のアイテム
     * @param rarity   レア度
     * @param affixes  追加効果の種類(並び順のまま付く)
     * @param negative その中でマイナス(短所)になる種類
     */
    public record Entry(ResourceLocation item, GearRarity rarity, List<AffixType> affixes, List<AffixType> negative) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("item").forGetter(Entry::item),
                GearRarity.CODEC.fieldOf("rarity").forGetter(Entry::rarity),
                AffixType.CODEC.listOf().optionalFieldOf("affixes", List.of()).forGetter(Entry::affixes),
                AffixType.CODEC.listOf().optionalFieldOf("negative", List.of()).forGetter(Entry::negative)
        ).apply(i, Entry::new));
    }

    public static final Codec<DropTable> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("x").forGetter(DropTable::x),
            Codec.INT.fieldOf("z").forGetter(DropTable::z),
            Codec.intRange(1, 1000).fieldOf("radius").forGetter(DropTable::radius),
            Codec.BOOL.optionalFieldOf("underground", false).forGetter(DropTable::underground),
            Entry.CODEC.listOf().fieldOf("entries").forGetter(DropTable::entries)
    ).apply(i, DropTable::new));

    public static final RpgJsonLoader<DropTable> LOADER = new RpgJsonLoader<>("drops", CODEC, Map.of());

    /** 表の名前(rpg/drops のファイル名。装備の見た目と名前 GearLooks に使う)。見つからなければ null。 */
    @Nullable
    public static String idOf(DropTable table) {
        for (Map.Entry<ResourceLocation, DropTable> e : LOADER.all().entrySet()) if (e.getValue() == table) return e.getKey().getPath();
        return null;
    }

    public boolean covers(double px, double pz) {
        double dx = px - x, dz = pz - z;
        return dx * dx + dz * dz <= (double) radius * radius;
    }

    /**
     * (px, py, pz) で倒した時の表。円の中の表(重なる時は半径の小さい方。地下だけの表は地面より UNDER 以上下の時だけ)。
     * 円の中に無ければ、同じ地域の地上の表のうち、円の縁が一番近い物。その地域に地上の表が無ければ null。
     */
    /** 高さを問わない(地上扱い)。 */
    @Nullable
    public static DropTable at(double px, double pz) {
        return at(px, 1.0E9, pz);
    }

    @Nullable
    public static DropTable at(double px, double py, double pz) {
        int bx = (int) Math.floor(px), bz = (int) Math.floor(pz);
        boolean under = py < com.mmmo.world.WorldShape.height(bx, bz) - UNDER;
        DropTable best = null;
        for (DropTable t : LOADER.all().values())
            if (t.covers(px, pz) && (!t.underground || under) && (best == null || t.radius < best.radius)) best = t;
        if (best != null) return best;
        com.mmmo.world.Continent.Region region = com.mmmo.world.Continent.regionAt(px, pz);
        double bd = Double.MAX_VALUE;
        for (DropTable t : LOADER.all().values()) {
            if (t.underground || com.mmmo.world.Continent.regionAt(t.x, t.z) != region) continue;
            double d = Math.hypot(px - t.x, pz - t.z) - t.radius;
            if (d < bd) {
                bd = d;
                best = t;
            }
        }
        return best;
    }
}
