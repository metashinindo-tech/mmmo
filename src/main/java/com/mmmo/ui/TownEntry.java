package com.mmmo.ui;

import com.mmmo.world.WorldLayout;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * 町に入った判定(純関数。題名は client/ui/hud/TownTitleHud)。対象はリーフェの町・P4 の町と村・大都市。
 * 入った = 半径の中、出た = 半径 + LEAVE_MARGIN の外(境で何度も出ない)。
 */
public final class TownEntry {

    public static final double LEAVE_MARGIN = 12;

    private TownEntry() {}

    public static List<WorldLayout.Site> towns() {
        List<WorldLayout.Site> out = new ArrayList<>();
        out.add(WorldLayout.TOWN);
        out.addAll(WorldLayout.SETTLEMENTS);
        for (WorldLayout.City c : WorldLayout.CITIES) out.add(c.site());
        out.add(com.mmmo.world.SkyVillage.SITE);   // 天巣の隠れ里(整地の拠点ではないので SETTLEMENTS には入れない)
        for (com.mmmo.world.FishPonds.Pond p : com.mmmo.world.FishPonds.ALL) out.add(p.site());   // 主の池(2026-12-13。題名は site.mmmo.<池>)
        return out;
    }

    /** (x, z) が入っている町の名前(今居る町は余りの分まで居る扱い)。 */
    @Nullable
    public static String townAt(double x, double z, @Nullable String current) {
        for (WorldLayout.Site s : towns())
            if (s.id().equals(current) && Math.hypot(x - s.x(), z - s.z()) <= s.radius() + LEAVE_MARGIN) return s.id();
        for (WorldLayout.Site s : towns()) if (Math.hypot(x - s.x(), z - s.z()) <= s.radius()) return s.id();
        return null;
    }
}
