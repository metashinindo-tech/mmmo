package com.mmmo.npc;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** NPC の定義の一覧。場所は町の間取り(TownLayout)の建物の中。壊れたファイルは読み飛ばし、下の既定値へ戻す。 */
public final class NpcDefs {

    public static final RpgJsonLoader<NpcDef> LOADER = new RpgJsonLoader<>("npcs", NpcDef.CODEC, defaults());

    private NpcDefs() {}

    private static Map<ResourceLocation, NpcDef> defaults() {
        Map<ResourceLocation, NpcDef> m = new LinkedHashMap<>();
        // ギルド(町の中心から -17, -16。戸は東)
        m.put(Mmmo.id("rina"), new NpcDef("rina", -14, 71, 404, -90F, "guild"));
        m.put(Mmmo.id("garou"), new NpcDef("garou", -21, 71, 402, -90F, "quest"));
        // 狩人の家(17, -16。戸は西)
        m.put(Mmmo.id("ord"), new NpcDef("ord", 15, 71, 404, 90F, "quest"));
        return m;
    }
}
