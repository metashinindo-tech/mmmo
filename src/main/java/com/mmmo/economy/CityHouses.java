package com.mmmo.economy;

import com.mmmo.world.WorldLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 大都市の売り家(依頼者の決定 2026-11-16: 今ある家を売り家にする。各大都市 3 軒)。
 * 各都市の家(Kind.HOUSE。ミルフェンは家の型)のうち、NPC の居ない家を広い順に 3 軒。名前は「&lt;都市&gt;_1〜3」(1 が一番広い)。
 * 家の範囲は世界の座標。床の高さは扉から探す(Estate.floorOf)。売るのはクララ(最初の町)。値段 = 地域の上のレベルの 1 レベル分の稼ぎ × 倍率。
 * 灰都アシュヴェルは町がまだ無いので入れない。
 */
public final class CityHouses {

    public static final List<String> CITIES = List.of("milfen", "silvara", "calmard", "glacion", "frosvale", "noctia");
    public static final int PER_CITY = 3;
    /** 広い順の値段の割合(Lv1 から都市のレベルまでの狩りの稼ぎの合計に掛ける。Estate.price。私の判断の初期値 2026-11-17)。 */
    public static final double[] PRICE = {0.5, 0.4, 0.3};

    private CityHouses() {}

    /** 都市の値段のレベル(地域の上のレベル)。 */
    public static int priceLevel(String city) {
        return switch (city) {
            case "milfen" -> 10;
            case "silvara" -> 20;
            case "calmard" -> 30;
            case "glacion", "frosvale" -> 40;
            default -> 50;
        };
    }

    private record Box(int x0, int z0, int x1, int z1) {
        int area() {
            return (x1 - x0 + 1) * (z1 - z0 + 1);
        }

        boolean contains(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }
    }

    private static List<Box> boxes(String city) {
        List<Box> out = new ArrayList<>();
        switch (city) {
            case "milfen" -> {
                for (var b : com.mmmo.world.MilfenLayout.houses())   // 作り直した家(2026-11-18)
                    out.add(rel(com.mmmo.world.MilfenLayout.CX, com.mmmo.world.MilfenLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1()));
            }
            case "silvara" -> {
                for (var b : com.mmmo.world.SilvaraLayout.PLAN.buildings) if (b.kind().equals("house"))   // 作り直した家(2026-11-18)
                    out.add(rel(com.mmmo.world.SilvaraLayout.CX, com.mmmo.world.SilvaraLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1()));
            }
            case "calmard" -> {
                for (var b : com.mmmo.world.CalmardLayout.PLAN.buildings) if (b.kind().equals("house"))   // 作り直した塔の家(2026-11-18)
                    out.add(rel(com.mmmo.world.CalmardLayout.CX, com.mmmo.world.CalmardLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1()));
            }
            case "glacion" -> {
                for (var b : com.mmmo.world.GlacionLayout.BUILDINGS) if (b.kind().name().equals("HOUSE"))
                    out.add(rel(com.mmmo.world.GlacionLayout.CX, com.mmmo.world.GlacionLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1()));
            }
            case "frosvale" -> {
                for (var b : com.mmmo.world.FrosvaleLayout.BUILDINGS) if (b.kind().name().equals("HOUSE"))
                    out.add(rel(com.mmmo.world.FrosvaleLayout.CX, com.mmmo.world.FrosvaleLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1()));
            }
            case "noctia" -> {
                for (var b : com.mmmo.world.NoctiaLayout.BUILDINGS) if (b.kind().name().equals("HOUSE"))
                    out.add(rel(com.mmmo.world.NoctiaLayout.CX, com.mmmo.world.NoctiaLayout.CZ, b.u0(), b.v0(), b.u1(), b.v1()));
            }
            default -> {
            }
        }
        return out;
    }

    private static Box rel(int cx, int cz, int u0, int v0, int u1, int v1) {
        return new Box(cx + Math.min(u0, u1), cz + Math.min(v0, v1), cx + Math.max(u0, u1), cz + Math.max(v0, v1));
    }

    /** 売り家(NPC の居る家は除く。npcs = NPC の足元の x, z)。 */
    public static List<Estate.House> build(List<int[]> npcs) {
        List<Estate.House> out = new ArrayList<>();
        for (String city : CITIES) {
            WorldLayout.City c = WorldLayout.city(city);
            List<Box> cand = new ArrayList<>(boxes(city));
            cand.removeIf(b -> b.area() < 20 || npcs.stream().anyMatch(n -> b.contains(n[0], n[1])));
            cand.sort(Comparator.comparingInt(Box::area).reversed().thenComparingInt(Box::x0).thenComparingInt(Box::z0));
            for (int k = 0; k < Math.min(PER_CITY, cand.size()); k++) {
                Box b = cand.get(k);
                out.add(new Estate.House(city + "_" + (k + 1), city, b.x0(), b.z0(), b.x1(), b.z1(), PRICE[k], c.y(), Estate.House.UNKNOWN, Estate.House.UNKNOWN));
            }
        }
        return out;
    }
}
