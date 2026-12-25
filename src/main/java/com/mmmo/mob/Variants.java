package com.mmmo.mob;

import com.mmmo.Mmmo;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * 場所ごとの変種(依頼者の決定 2026-12-24)。狩場 6 か所以上に出ていた 5 種に 2 つずつ。体の一部・技・群れの動きが違う別の種類で、
 * 依頼・ギルド・好感度・傭兵の「倒した数」では元の種類として数える(元の種類を倒す依頼が、変種の出る狩場を指していても終わる)。
 */
public final class Variants {

    /** 変種 → 元の種類。 */
    public static final Map<String, String> BASE = Map.ofEntries(
            Map.entry("wind_wolf", "plains_wolf"),
            Map.entry("wheat_wolf", "plains_wolf"),
            Map.entry("scrap_boar", "horned_boar"),
            Map.entry("hive_boar", "horned_boar"),
            Map.entry("lake_wolf", "frost_wolf"),
            Map.entry("mine_wolf", "frost_wolf"),
            Map.entry("jar_bandit", "bandit"),
            Map.entry("hourglass_bandit", "bandit"),
            Map.entry("mesa_jackal", "coin_jackal"),
            Map.entry("bolt_jackal", "coin_jackal"));

    private Variants() {}

    /** 倒した数を数える時の種類(変種は元の種類)。 */
    public static ResourceLocation countsAs(ResourceLocation id) {
        String base = id.getNamespace().equals(Mmmo.MOD_ID) ? BASE.get(id.getPath()) : null;
        return base == null ? id : Mmmo.id(base);
    }

    public static ResourceLocation countsAs(LivingEntity e) {
        return countsAs(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()));
    }
}
