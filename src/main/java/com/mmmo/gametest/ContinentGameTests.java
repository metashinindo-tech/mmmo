package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.FortLayout;
import com.mmmo.world.Gates;
import com.mmmo.world.Noise;
import com.mmmo.world.Paths;
import com.mmmo.world.RegionBiomeSource;
import com.mmmo.world.Regions;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** P3 の大陸: 地域の区分け、壁が無いこと、街道の到達性、地域ごとの地形と土地柄、川と群島、砦・生物群系・転移。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ContinentGameTests {

    private static Continent.Region region(String cityOrFort) {
        return switch (cityOrFort) {
            case "milfen", "fort_windmill", "fort_oldwatch", "ranch", "quarry", "fishing", "lighthouse", "ferry", "reeds", "apiary" -> Continent.Region.RIEFE;
            case "silvara", "torva", "hanamiya", "mycela", "canopia", "noll", "ashibe", "sumika", "shizuku", "fort_mossgate", "fort_deeproot", "fort_owlperch" -> Continent.Region.ELDA;
            case "calmard", "zahra", "milha", "wadia", "hufra", "garfa", "azal", "hawa", "selka", "fort_sunscar", "fort_redcliff", "fort_drywell" -> Continent.Region.CALM;
            case "glacion", "frosvale", "fort_icefang", "fort_whitepass", "fort_stonehorn", "bergholm", "seelinde", "valme", "serak", "findel", "isholt", "tarun", "kaldra" -> Continent.Region.GLACIE;
            case "noctia", "miokuri", "yoshika", "nigayomo", "minamo", "narikane", "hisoka", "oribe", "namori", "fort_mistlamp", "fort_reedwall", "fort_blackmire" -> Continent.Region.NOCTE;
            default -> Continent.Region.ASHVEL;
        };
    }

    /** 地域: 大都市 7 と砦 14 が決めた地域の中にあり、拠点の全体が境と海から離れている。P1 の物は全部リーフェ平原。地域の定義が 6 つある。 */
    @GameTest(template = "empty")
    public static void sitesSitInsideTheirRegions(GameTestHelper helper) {
        T.check(WorldLayout.CITIES.size() == 7 && WorldLayout.FORTS.size() == 14, "大都市 7・砦 14 でない");
        for (WorldLayout.Site s : WorldLayout.SITES) {
            Continent.Region want = s == WorldLayout.TOWN || s == WorldLayout.DUNGEON ? Continent.Region.RIEFE : region(s.id());
            int reach = s.radius() + Math.min(s.blend(), WorldLayout.CITY_BLEND);
            for (int[] d : new int[][] {{0, 0}, {reach, 0}, {-reach, 0}, {0, reach}, {0, -reach}}) {
                int x = s.x() + d[0], z = s.z() + d[1];
                T.check(Continent.regionAt(x, z) == want, s.id() + " が " + want + " の外: " + x + ", " + z + " → " + Continent.regionAt(x, z));
                if (WorldLayout.SEA_SITES.contains(s.id())) continue;   // 海に面する村(南は海)
                T.check(WorldShape.coast(x, z) > WorldShape.BEACH + 4, s.id() + " が海に近い: " + x + ", " + z);
                T.check(WorldShape.height(x, z) >= WorldShape.SEA || WorldLayout.RIVER_SITES.contains(s.id()) && Continent.riverDist(x, z, 80) < 30
                        || WorldLayout.SHORE_SITES.contains(s.id()) || WorldLayout.LAKE_SITES.contains(s.id()), s.id() + " の周りが水の中: " + x + ", " + z);
            }
        }
        for (WorldLayout.Zone zn : WorldLayout.RIEFE_ZONES) T.check(Continent.regionAt(zn.x(), zn.z()) == Continent.Region.RIEFE, zn.id() + " がリーフェ平原の外");
        for (Continent.Region r : Continent.Region.values()) T.check(Regions.of(r.id) != null, "地域の定義が無い: " + r.id);
        T.check(Regions.of("elda_forest").levelMin() == 10 && Regions.of("ashvel").levelMax() == 60 && Regions.of("glacie_mountains").chapter() == 3, "地域の推奨レベルと章");
        helper.succeed();
    }

    /**
     * 到達性: 街道と枝道の全部を、端から端まで歩いて行ける(1 段上り・3 段下り、水は歩けない)。
     * 街道は町の西門から 5 つの関所を通って灰都まで続くので、全地域・全大都市・全砦へ歩いて行ける。
     */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void highwaysAreWalkable(GameTestHelper helper) {
        int hops = 0;
        for (WorldLayout.Road r : WorldLayout.ROADS) {
            double len = Math.hypot(r.x1() - r.x0(), r.z1() - r.z0());
            int parts = Math.max(1, (int) Math.ceil(len / 48));
            int px = r.x0(), pz = r.z0();
            for (int k = 1; k <= parts; k++) {
                int x = (int) Math.round(r.x0() + (r.x1() - r.x0()) * (double) k / parts), z = (int) Math.round(r.z0() + (r.z1() - r.z0()) * (double) k / parts);
                int y = WorldShape.walkY(px, pz);
                T.check(y >= 0, "道の上に立てない: " + px + ", " + pz);
                T.check(Paths.walk(new BlockPos(px, y, pz), x, z, 0) >= 0, "道が途切れている: " + px + ", " + pz + " → " + x + ", " + z);
                px = x;
                pz = z;
                hops++;
            }
        }
        // 大都市の広場(転移地点の隣)と、砦の中庭に立てる
        for (WorldLayout.City c : WorldLayout.CITIES) {
            T.check(WorldShape.blockAt(c.x(), c.y() + 1, c.z()).is(Blocks.LODESTONE), c.id() + " の転移地点が無い");
            T.check(WorldShape.open(c.x() + 2, c.y() + 1, c.z()), c.id() + " の広場に立てない");
        }
        T.check(hops > 250, "確かめた区間が少ない: " + hops);
        helper.succeed();
    }

    /** 壁なし: 世界の中に見えない壁は無い(外周の輪だけ)。壁の手前は必ず海。関所は 0 件。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void noWallsInsideTheWorld(GameTestHelper helper) {
        int seen = 0;
        for (int x = Continent.CX - Continent.BARRIER + 1; x < Continent.CX + Continent.BARRIER; x += 37) {
            for (int z = Continent.CZ - Continent.BARRIER + 1; z < Continent.CZ + Continent.BARRIER; z += 37) {
                BlockState[] col = WorldShape.column(x, z);
                T.check(!col[WorldShape.HEIGHT - 1].is(Blocks.BARRIER) && !col[WorldShape.SEA + 3].is(Blocks.BARRIER) && !col[120].is(Blocks.BARRIER), "世界の中に見えない壁: " + x + ", " + z);
                seen++;
            }
        }
        T.check(seen > 15000, "確かめた列が少ない: " + seen);
        for (int k = -Continent.BARRIER + 5; k < Continent.BARRIER; k += 61) {
            for (int[] p : new int[][] {{Continent.CX + k, Continent.CZ - Continent.BARRIER + 12}, {Continent.CX + k, Continent.CZ + Continent.BARRIER - 12},
                    {Continent.CX - Continent.BARRIER + 12, Continent.CZ + k}, {Continent.CX + Continent.BARRIER - 12, Continent.CZ + k}}) {
                T.check(WorldShape.height(p[0], p[1]) < WorldShape.SEA, "壁の手前が海でない: " + p[0] + ", " + p[1]);
            }
        }
        T.check(WorldShape.blockAt(Continent.CX + Continent.BARRIER, 100, Continent.CZ).is(Blocks.BARRIER), "外周の壁が無い");
        T.check(Gates.LOADER.all().isEmpty(), "関所が残っている: " + Gates.LOADER.all().keySet());
        helper.succeed();
    }

    /** 一番上のブロック(空気を除く)。 */
    private static net.minecraft.world.level.block.Block topBlock(int x, int z) {
        BlockState[] col = WorldShape.column(x, z);
        for (int k = WorldShape.HEIGHT - 1; k > 0; k--) if (!col[k].isAir()) return col[k].getBlock();
        return Blocks.AIR;
    }

    /**
     * 地域ごとの地形と土地柄: リーフェは P1 の式のまま。雪山は限界近くまで高く、氷河の湖がある。湿地は水が多い。
     * 荒野に台地・塩の平原・赤い砂・オアシス。森に桜・大きな茸・大木。灰都は湖に囲まれ、小島と溶岩の火口がある。沖に群島。川は海までつながる。
     */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void regionsHaveTheirOwnTerrain(GameTestHelper helper) {
        // リーフェ平原: P1 の狩場の中と道のそばは、P1 の式と同じ高さ(丘は離れた所だけ)
        for (int[] p : new int[][] {{0, 300}, {-250, 80}, {260, -40}, {100, -320}, {6, 200}, {8, -150}, {-130, 96}}) {
            int x = p[0], z = p[1];
            double hills = WorldShape.LAND + 9 * (Noise.fbm(x / 95.0, z / 95.0, 4, WorldShape.SEED) - 0.5) + 4 * (Noise.fbm(x / 28.0, z / 28.0, 2, WorldShape.SEED + 3) - 0.5);
            double lake = Noise.fbm(x / 70.0 + 100, z / 70.0, 3, WorldShape.SEED + 11);
            if (lake > 0.68) hills -= (lake - 0.68) * 55;
            T.check(WorldLayout.flatten(x, z) != null || Continent.riverDist(x, z, 80) < 60 || WorldShape.height(x, z) == (int) Math.floor(hills), "リーフェ平原の地形が P1 と違う: " + x + ", " + z);
        }
        // リーフェにも土地柄: 丘(P1 の平原より高い所)、岩、白樺、花畑
        int knolls = 0, blooms = 0;
        for (int x = -700; x <= 700; x += 9) {
            for (int z = -900; z <= 650; z += 9) {
                if (Continent.regionAt(x, z) != Continent.Region.RIEFE || WorldShape.coast(x, z) < 20) continue;
                if (WorldShape.height(x, z) >= 84) knolls++;
                net.minecraft.world.level.block.Block b = topBlock(x, z);
                if (b == Blocks.RED_TULIP || b == Blocks.ORANGE_TULIP || b == Blocks.WHITE_TULIP || b == Blocks.PINK_TULIP || b == Blocks.OXEYE_DAISY || b == Blocks.AZURE_BLUET) blooms++;
            }
        }
        T.check(knolls > 40, "リーフェに丘が無い: " + knolls);
        T.check(blooms > 40, "リーフェに花畑が無い: " + blooms);
        // 細かい景色: 岩の塔、低木、かぼちゃ、葦、睡蓮、海の岩が、どこかにある。狩場の中には低木と岩を置かない
        java.util.Set<net.minecraft.world.level.block.Block> small = new java.util.HashSet<>();
        int towers = 0;
        for (int x = -640; x <= 640; x += 2) {
            for (int z = -880; z <= 600; z += 2) {
                if (Continent.regionAt(x, z) != Continent.Region.RIEFE) continue;
                int h = WorldShape.height(x, z);
                net.minecraft.world.level.block.Block above = WorldShape.blockAt(x, Math.max(h, WorldShape.SEA) + 1, z).getBlock();
                small.add(above);
                if (above == Blocks.STONE && WorldShape.blockAt(x, h + 5, z).blocksMotion() && WorldShape.coast(x, z) > 20) towers++;
                if (WorldLayout.zoneAt(x, z) != null) T.check(above != Blocks.COBBLESTONE && above != Blocks.AZALEA_LEAVES && above != Blocks.PUMPKIN, "狩場の中に障害物: " + x + ", " + z);
            }
        }
        for (net.minecraft.world.level.block.Block b : new net.minecraft.world.level.block.Block[] {Blocks.AZALEA_LEAVES, Blocks.COBBLESTONE, Blocks.PUMPKIN, Blocks.SUGAR_CANE, Blocks.LILY_PAD, Blocks.TALL_GRASS})
            T.check(small.contains(b), "リーフェに " + b + " が無い");
        T.check(towers > 30, "リーフェに岩の塔が無い: " + towers);
        // 世界を粗く見て、地域ごとに「一番上のブロック」の種類と、高さ・水・島を集める
        Map<Continent.Region, java.util.Set<net.minecraft.world.level.block.Block>> tops = new HashMap<>();
        for (Continent.Region r : Continent.Region.values()) tops.put(r, new java.util.HashSet<>());
        int peak = 0, water = 0, marsh = 0, islands = 0, land = 0, total = 0;
        for (int x = Continent.CX - Continent.BARRIER + 20; x < Continent.CX + Continent.BARRIER - 20; x += 11) {
            for (int z = Continent.CZ - Continent.BARRIER + 20; z < Continent.CZ + Continent.BARRIER - 20; z += 11) {
                Continent.Region reg = Continent.regionAt(x, z);
                int h = WorldShape.height(x, z);
                double c = WorldShape.coast(x, z);
                T.check(h <= WorldShape.PEAK, "山が上限を超えた: " + h);
                total++;
                if (c < -80 && h >= WorldShape.SEA) islands++;
                if (c < 0) continue;
                land++;
                tops.get(reg).add(topBlock(x, z));
                if (reg == Continent.Region.GLACIE) peak = Math.max(peak, h);
                if (reg == Continent.Region.NOCTE && c > 40) {
                    marsh++;
                    if (h < WorldShape.SEA) water++;
                }
            }
        }
        T.check(land * 100 > total * 40 && land * 100 < total * 75, "陸の割合: " + land + " / " + total);
        T.check(islands > 300, "沖の群島が少ない: " + islands);
        T.check(peak >= WorldShape.PEAK - 12, "雪山の一番高い所が低い: " + peak + "(上限 " + WorldShape.PEAK + ")");
        T.check(water * 100 > marsh * 10 && water * 100 < marsh * 60, "湿地の水の割合: " + water + " / " + marsh);
        Object[][] want = {
                {Continent.Region.RIEFE, Blocks.BIRCH_LEAVES, "白樺の林"}, {Continent.Region.ELDA, Blocks.CHERRY_LEAVES, "桜"}, {Continent.Region.ELDA, Blocks.RED_MUSHROOM_BLOCK, "大きな茸"}, {Continent.Region.ELDA, Blocks.DARK_OAK_LEAVES, "深い森"},
                {Continent.Region.CALM, Blocks.TERRACOTTA, "台地"}, {Continent.Region.CALM, Blocks.CALCITE, "塩の平原"}, {Continent.Region.CALM, Blocks.RED_SAND, "赤い砂"},
                {Continent.Region.CALM, Blocks.JUNGLE_LEAVES, "オアシスの椰子"},
                {Continent.Region.GLACIE, Blocks.SNOW_BLOCK, "雪"}, {Continent.Region.GLACIE, Blocks.SPRUCE_LEAVES, "針葉樹"}, {Continent.Region.GLACIE, Blocks.BLUE_ICE, "青い氷"},
                {Continent.Region.NOCTE, Blocks.MUD, "泥"}, {Continent.Region.NOCTE, Blocks.MANGROVE_LEAVES, "マングローブ"}, {Continent.Region.NOCTE, Blocks.MOSSY_COBBLESTONE, "廃都の台地"},
                {Continent.Region.ASHVEL, Blocks.WATER, "湖"}, {Continent.Region.ASHVEL, Blocks.SMOOTH_BASALT, "玄武岩"}};
        for (Object[] w : want) T.check(tops.get(w[0]).contains(w[1]), w[0] + " に " + w[2] + " が無い: " + tops.get(w[0]).size() + " 種類");
        for (Continent.Region r : Continent.Region.values()) T.check(tops.get(r).size() >= (r == Continent.Region.RIEFE ? 5 : 7), r + " の地面が単調: " + tops.get(r));
        // 灰都: 本島の周りは湖(小島を除く)。火口に溶岩。氷河の湖は青い氷
        int lake = 0, ring = 0, islets = 0;
        for (int a = 0; a < 360; a++) {
            double rad = Math.toRadians(a);
            for (int r = 480; r <= 600; r += 20) {
                int x = Continent.AX + (int) (Math.cos(rad) * r), z = Continent.AZ + (int) (Math.sin(rad) * r);
                ring++;
                if (WorldShape.height(x, z) < WorldShape.SEA) lake++;
                else if (!WorldLayout.onRoad(x, z)) islets++;
            }
        }
        T.check(lake * 100 > ring * 80, "灰都の周りが湖でない: " + lake + " / " + ring);
        T.check(islets > 20 && islets * 100 < ring * 15, "湖の小島の量: " + islets + " / " + ring);
        WorldLayout.City ashvel = WorldLayout.city("ashvel");
        T.check(WorldShape.height(ashvel.x() + 30, ashvel.z()) == ashvel.y(), "灰都の台地が平らでない");
        T.check(WorldShape.height(WorldShape.VOLCANO_X + WorldShape.CRATER_R + 3, WorldShape.VOLCANO_Z) > 150, "火山が低い: " + WorldShape.height(WorldShape.VOLCANO_X + WorldShape.CRATER_R + 3, WorldShape.VOLCANO_Z));
        T.check(WorldShape.blockAt(WorldShape.VOLCANO_X + (WorldShape.ARENA_R + WorldShape.MOAT_OUT) / 2, WorldShape.LAVA_Y, WorldShape.VOLCANO_Z).is(Blocks.LAVA), "火口に溶岩が無い");   // 足場の周りの堀
        for (int[] d : new int[][] {{WorldShape.CRATER_R + 3, 0}, {-WorldShape.CRATER_R - 3, 0}, {0, WorldShape.CRATER_R + 3}, {0, -WorldShape.CRATER_R - 3}})
            T.check(WorldShape.height(WorldShape.VOLCANO_X + d[0], WorldShape.VOLCANO_Z + d[1]) > WorldShape.LAVA_Y, "火口の縁が溶岩より低い(あふれる)");
        T.check(WorldShape.blockAt(WorldShape.GLACIER_X, WorldShape.SEA, WorldShape.GLACIER_Z).is(Blocks.BLUE_ICE), "氷河の湖が無い");
        // 川: 道筋の大半が水で、終わりは海か湖
        for (Continent.Line river : Continent.RIVERS) {
            int wet = 0, n = 0;
            for (int i = 0; i + 3 < river.pts.length; i += 2) {
                for (int k = 0; k < 20; k++) {
                    int cx = river.pts[i] + (river.pts[i + 2] - river.pts[i]) * k / 20, cz = river.pts[i + 1] + (river.pts[i + 3] - river.pts[i + 1]) * k / 20;
                    boolean found = false;
                    for (int dx = -40; dx <= 40 && !found; dx += 4) for (int dz = -40; dz <= 40 && !found; dz += 4) found = WorldShape.height(cx + dx, cz + dz) < WorldShape.SEA;
                    n++;
                    if (found) wet++;
                }
            }
            T.check(wet * 100 >= n * 85, river.id + ": 川が途切れている " + wet + " / " + n);
        }
        helper.succeed();
    }

    /** 砦の外形: 城壁が一周し、城門は枝道の側に開き、中庭に立てる。真ん中に石の台。 */
    @GameTest(template = "empty")
    public static void fortsHaveWallsAndAGate(GameTestHelper helper) {
        for (WorldLayout.Fort f : WorldLayout.FORTS) {
            int y = f.y(), half = FortLayout.HALF;
            int[] a = f.approach();
            int sx = Integer.signum(a[0] - f.x()), sz = Integer.signum(a[1] - f.z());
            T.check(Math.abs(sx) + Math.abs(sz) == 1, f.id() + ": 門の向き");
            // 門: 壁の厚みの分だけ空いていて、上は石
            int gx = f.x() + sx * half, gz = f.z() + sz * half;
            T.check(WorldShape.blockAt(gx, y + 1, gz).isAir() && WorldShape.blockAt(gx, y + FortLayout.GATE_H, gz).isAir(), f.id() + ": 城門が空いていない");
            T.check(!WorldShape.blockAt(gx, y + FortLayout.WALL_H, gz).isAir(), f.id() + ": 城門の上が無い");
            // 壁: 門の無い 3 辺の真ん中と、門の辺の端
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                if (d[0] == sx && d[1] == sz) continue;
                T.check(WorldShape.blockAt(f.x() + d[0] * half, y + 3, f.z() + d[1] * half).blocksMotion(), f.id() + ": 城壁が無い " + d[0] + ", " + d[1]);
            }
            T.check(WorldShape.blockAt(f.x() + sx * half + sz * 8, y + 3, f.z() + sz * half + sx * 8).blocksMotion(), f.id() + ": 門の横の壁が無い");
            T.check(WorldShape.blockAt(f.x() + half, y + FortLayout.TOWER_H, f.z() + half).blocksMotion(), f.id() + ": 塔が無い");
            T.check(WorldShape.open(f.x() + 16, y + 1, f.z() + 14) && WorldShape.open(f.x() - 14, y + 1, f.z() - 16), f.id() + ": 中庭に立てない");
            // 本丸は真ん中(大広間に立てる)、旗の台は地下 1 階(2026-11-24)
            int[] hall = FortLayout.world(f, 0, FortLayout.KEEP_Z0 + 2);
            T.check(WorldShape.open(hall[0], y + 1, hall[1]) && !WorldShape.blockAt(f.x(), y + FortLayout.KEEP_H + 1, f.z()).isAir(), f.id() + ": 真ん中に本丸が無い");
            int by = y - FortLayout.BASEMENT_DEPTH;
            T.check(WorldShape.blockAt(f.x(), by, f.z()) == FortLayout.daisStone(f) && WorldShape.open(f.x(), by + 1, f.z()), f.id() + ": 地下の旗の台が無い");
            T.check(com.mmmo.world.Forts.flagPos(f).getY() == by + 1, f.id() + ": 旗の位置");
            T.check(FortLayout.at(f.x(), f.z()) == f, f.id() + ": 砦の判定");
        }
        helper.succeed();
    }

    /** 生物群系: 場所の地域と同じ名前の物が選ばれる。次元の定義(world.json)の 6 つが全部登録されている。 */
    @GameTest(template = "empty")
    public static void biomesFollowRegions(GameTestHelper helper) {
        Registry<Biome> biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        Map<String, Holder<Biome>> map = new HashMap<>();
        for (Continent.Region r : Continent.Region.values()) {
            Holder<Biome> h = biomes.getHolder(ResourceKey.create(Registries.BIOME, Mmmo.id(r.id))).orElse(null);
            T.check(h != null, "生物群系が無い: " + r.id);
            T.check(h.value().getMobSettings().getMobs(net.minecraft.world.entity.MobCategory.MONSTER).isEmpty(), r.id + " に自然の出現がある");
            map.put(r.id, h);
        }
        RegionBiomeSource source = new RegionBiomeSource(map);
        for (WorldLayout.City c : WorldLayout.CITIES) {
            Holder<Biome> got = source.getNoiseBiome(c.x() >> 2, 16, c.z() >> 2, null);
            T.check(got.is(Mmmo.id(region(c.id()).id)), c.id() + " の生物群系: " + got);
        }
        T.check(source.getNoiseBiome(0, 16, WorldLayout.TOWN.z() >> 2, null).is(Mmmo.id("riefe_plains")), "町の生物群系");
        T.check(map.get("glacie_mountains").value().coldEnoughToSnow(new BlockPos(750, 100, -3350)), "雪山に雪が降らない");
        helper.succeed();
    }

    /**
     * 転移: 転移地点は 31 個(町 + 大都市 7 + P4 の町と村 8 + リーフェの町 2・村 5 + グラシエの町 3・村 5)で、どれもロードストーンが立ち、南隣に着ける。
     * そばに居て、出発点も行き先も訪れている時だけ転移できる。記録は保存の往復で変わらない。
     */
    @GameTest(template = "empty")
    public static void travelBetweenVisitedPoints(GameTestHelper helper) {
        T.check(com.mmmo.world.TravelPoints.PLAZAS.size() == 47, "広場の数: " + com.mmmo.world.TravelPoints.PLAZAS.size());
        // 転移できるのは最初の町と大都市だけ(依頼者の指示 2026-11-15)
        T.check(com.mmmo.world.TravelPoints.ALL.size() == 1 + WorldLayout.CITIES.size() && com.mmmo.world.TravelPoints.of("canopia") == null
                && com.mmmo.world.TravelPoints.of("town") != null && com.mmmo.world.TravelPoints.of("silvara") != null, "転移地点: " + com.mmmo.world.TravelPoints.ALL);
        for (com.mmmo.world.TravelPoints.Point pt : com.mmmo.world.TravelPoints.PLAZAS) {
            T.check(WorldShape.blockAt(pt.x(), pt.y(), pt.z()).is(Blocks.LODESTONE) == com.mmmo.world.TravelPoints.ALL.contains(pt), pt.id() + ": ロードストーン(都市と最初の町だけ)");
            T.check(WorldShape.open(pt.x(), pt.y(), pt.z() + 1), pt.id() + ": 着く場所に立てない");
            T.check(Continent.regionAt(pt.x(), pt.z()) == (pt.id().equals("town") ? Continent.Region.RIEFE : region(pt.id())), pt.id() + ": 地域");
        }
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "traveler");
        com.mmmo.world.TravelPoints.Point town = com.mmmo.world.TravelPoints.plaza("town"), silvara = com.mmmo.world.TravelPoints.plaza("silvara");
        p.moveTo(town.x() + 0.5, town.y(), town.z() + 1.5);
        // まだどこも訪れていない
        T.check(com.mmmo.world.Travel.travel(p, "silvara", true) == com.mmmo.world.Travel.Result.NOT_HERE, "訪れていない出発点から転移できた");
        T.check(com.mmmo.world.Travel.discover(p, "town") && !com.mmmo.world.Travel.discover(p, "town") && !com.mmmo.world.Travel.discover(p, "no_such"), "記録");
        T.check(com.mmmo.world.Travel.travel(p, "silvara", true) == com.mmmo.world.Travel.Result.NOT_VISITED, "訪れていない行き先へ転移できた");
        T.check(com.mmmo.world.Travel.travel(p, "town", true) == com.mmmo.world.Travel.Result.SAME, "同じ場所");
        T.check(com.mmmo.world.Travel.travel(p, "no_such", true) == com.mmmo.world.Travel.Result.UNKNOWN, "無い行き先");
        com.mmmo.world.Travel.discover(p, "silvara");
        // 転移地点から離れると使えない
        p.moveTo(town.x() + 40.5, town.y(), town.z());
        T.check(com.mmmo.world.Travel.travel(p, "silvara", true) == com.mmmo.world.Travel.Result.NOT_HERE, "離れた所から転移できた");
        p.moveTo(town.x() + 2.5, town.y(), town.z() + 1.5);
        // 代金が無いと転移できない(2026-11-15)。払うと減る
        com.mmmo.economy.Money.set(p, 0);
        T.check(com.mmmo.world.Travel.travel(p, "silvara", true) == com.mmmo.world.Travel.Result.POOR, "代金なしで転移できた");
        long fee = com.mmmo.world.Travel.fee(p);
        com.mmmo.economy.Money.add(p, fee + 7);
        T.check(com.mmmo.world.Travel.travel(p, "silvara", true) == com.mmmo.world.Travel.Result.OK, "転移できない");
        T.check(com.mmmo.economy.Money.get(p) == 7, "代金が減っていない: " + com.mmmo.economy.Money.get(p));
        T.near(p.getX(), silvara.x() + 0.5, 0.01, "着いた x");
        T.near(p.getZ(), silvara.z() + 1.5, 0.01, "着いた z");
        T.near(p.getY(), silvara.y(), 0.01, "着いた y");
        // 本作の世界の外では使えない(テストの世界は普段の世界)
        T.check(com.mmmo.world.Travel.travel(p, "town") == com.mmmo.world.Travel.Result.NOT_HERE, "本作の世界の外で転移できた");
        com.mmmo.world.TravelLog log = com.mmmo.world.Travel.log(p);
        T.check(log.visited().equals(java.util.List.of("town", "silvara")), "記録の中身: " + log.visited());
        var json = com.mmmo.world.TravelLog.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, log).getOrThrow();
        T.check(com.mmmo.world.TravelLog.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow().equals(log), "記録が保存の往復で変わった");
        p.discard();
        helper.succeed();
    }
}
