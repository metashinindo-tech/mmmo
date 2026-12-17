package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** 地域の定義の一覧(data/mmmo/rpg/regions/)。壊れたファイルは読み飛ばし、下の既定値へ戻す。P2b はリーフェ平原だけ。 */
public final class Regions {

    public static final String RIEFE_PLAINS = "riefe_plains";

    public static final RpgJsonLoader<RegionDef> LOADER = new RpgJsonLoader<>("regions", RegionDef.CODEC, defaults());

    private Regions() {}

    private static Map<ResourceLocation, RegionDef> defaults() {
        Map<ResourceLocation, RegionDef> m = new LinkedHashMap<>();
        m.put(Mmmo.id(RIEFE_PLAINS), new RegionDef(1, 10, 0));
        m.put(Mmmo.id(Continent.Region.ELDA.id), new RegionDef(10, 20, 1));
        m.put(Mmmo.id(Continent.Region.CALM.id), new RegionDef(20, 30, 2));
        m.put(Mmmo.id(Continent.Region.GLACIE.id), new RegionDef(30, 40, 3));
        m.put(Mmmo.id(Continent.Region.NOCTE.id), new RegionDef(40, 50, 4));
        m.put(Mmmo.id(Continent.Region.ASHVEL.id), new RegionDef(50, 60, 5));
        return m;
    }

    /** 地域の定義。無ければ null。 */
    @Nullable
    public static RegionDef of(String id) {
        return ResourceLocation.isValidPath(id) ? LOADER.all().get(Mmmo.id(id)) : null;
    }

    /** その実体が居る地域の名前。本作の世界の外は ""。場所で決まる(Continent.regionAt)。 */
    public static String idAt(Entity e) {
        return e.level().dimension() == ModDimensions.WORLD ? Continent.regionAt(e.getX(), e.getZ()).id : "";
    }

    /** その実体が居る地域。本作の世界の外は null。 */
    @Nullable
    public static RegionDef at(Entity e) {
        String id = idAt(e);
        return id.isEmpty() ? null : of(id);
    }
}
