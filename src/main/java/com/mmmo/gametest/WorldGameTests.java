package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.mob.MmmoMob;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.SpawnTable;
import com.mmmo.world.Spawner;
import com.mmmo.world.Continent;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.RpgChunkGenerator;
import com.mmmo.world.TownLayout;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldMap;
import com.mmmo.world.WorldMigration;
import com.mmmo.world.WorldRules;
import com.mmmo.world.WorldShape;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 本作の世界: 地形の純関数、生成との一致、作り直し、世界の決まり、出現表、初回の転送。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class WorldGameTests {

    /** 地形: 同じ座標は同じブロック。町とダンジョンの入口は平らで立てる。外は海、さらに外は壁。 */
    @GameTest(template = "empty")
    public static void terrainIsPureAndShaped(GameTestHelper helper) {
        for (int i = 0; i < 50; i++) {
            int x = i * 37 - 900, z = i * 53 - 700, y = 40 + i;
            T.check(WorldShape.blockAt(x, y, z) == WorldShape.blockAt(x, y, z), "同じ座標で違うブロック");
        }
        for (WorldLayout.Site s : WorldLayout.SITES) {
            if (WorldLayout.SHORE_SITES.contains(s.id())) continue;   // 湖の岸の段々の町(GameTest は Layout ごと)
            for (int dx = -s.radius() + 2; dx < s.radius() - 2; dx += 7) {
                // 川が中を流れる拠点は、川の所を除く
                if (WorldLayout.RIVER_SITES.contains(s.id()) && com.mmmo.world.Continent.riverDist(s.x() + dx, s.z(), 80) < 30) continue;
                if (WorldLayout.SEA_SITES.contains(s.id())) continue;   // 海や湖に面する村は、地形の上に村が全部を描く
                T.check(WorldShape.height(s.x() + dx, s.z()) == s.y(), s.id() + " が平らでない: " + dx + " → " + WorldShape.height(s.x() + dx, s.z()));
            }
        }
        BlockPos spawn = WorldLayout.spawn();
        T.check(WorldShape.open(spawn.getX(), spawn.getY(), spawn.getZ()), "初めの場所に立てない");
        T.check(WorldShape.standY(spawn.getX(), spawn.getZ()) == spawn.getY(), "初めの場所の高さ: " + WorldShape.standY(spawn.getX(), spawn.getZ()));
        T.check(WorldShape.blockAt(0, WorldShape.SEA, Continent.CZ + Continent.BARRIER - 15).is(Blocks.WATER), "半島の南が海でない");
        T.check(WorldShape.blockAt(Continent.CX + Continent.BARRIER, WorldShape.SEA + 5, Continent.CZ).is(Blocks.BARRIER)
                && WorldShape.blockAt(0, WorldShape.SEA + 5, Continent.CZ + Continent.BARRIER).is(Blocks.BARRIER), "外周に壁が無い");
        T.check(!WorldShape.inside(Continent.CX + Continent.BARRIER + 1, Continent.CZ) && !WorldShape.inside(0, Continent.CZ - Continent.BARRIER - 1)
                && WorldShape.inside(0, 0) && WorldShape.inside(0, Continent.CZ - Continent.BARRIER + 1), "世界の内外の判定");
        for (WorldLayout.Zone z : WorldLayout.ZONES)
            T.check(WorldShape.standY(z.x(), z.z()) > WorldShape.SEA || WorldShape.standY(z.x() + 5, z.z() + 5) > WorldShape.SEA, z.id() + " の中心が陸でない");
        preview();
        helper.succeed();
    }

    /**
     * 到達性(KNOWHOW §9.5): 町の広場から、全部の建物の中、全部の狩場、ダンジョンの入口へ歩いて行ける。
     * ダンジョンの入口から、階段を下りて、前室・広間 1・広間 2・主の間・宝の間へ行ける。
     */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void everythingReachable(GameTestHelper helper) {
        BlockPos spawn = WorldLayout.spawn();
        int tx = WorldLayout.TOWN.x(), tz = WorldLayout.TOWN.z();
        for (TownLayout.Building b : TownLayout.BUILDINGS) {
            int[] c = b.center();
            T.check(Paths.walk(spawn, tx + c[0], tz + c[1], 1) >= 0, "町の広場から " + b.id() + " の中へ行けない");
        }
        for (WorldLayout.Zone z : WorldLayout.RIEFE_ZONES) T.check(Paths.walk(spawn, z.x(), z.z(), 4) >= 0, "町から狩場 " + z.id() + " へ行けない");
        int ex = WorldLayout.DUNGEON.x(), ez = WorldLayout.DUNGEON.z();
        int steps = Paths.walk(spawn, ex, ez, 2);
        T.check(steps >= 0, "町からダンジョンの入口へ行けない");
        BlockPos gate = new BlockPos(ex, WorldShape.standY(ex, ez), ez);
        // アスレ(道中。2026-11-24)は跳ばないと渡れない: 入口 → アスレの入口、アスレの出口 → 主の間・宝の間、主の間 → アスレの出口、アスレの入口 → 町
        BlockPos pkIn = DungeonLayout.parkourStart(), pkOut = DungeonLayout.parkourGoal().above();
        T.check(Paths.walk(gate, pkIn.getX(), pkIn.getZ(), 1) >= 0, "ダンジョンの入口からアスレの入口へ行けない");
        for (DungeonLayout.Room r : DungeonLayout.PLAN.rooms()) {
            if (r.kind() == DungeonLayout.Kind.PARKOUR) continue;
            BlockPos from = r.kind() == DungeonLayout.Kind.BOSS || r.kind() == DungeonLayout.Kind.REWARD ? pkOut : gate;
            T.check(Paths.walk(from, r.x(), r.z(), 1) >= 0, "ダンジョンの入口(アスレの後はアスレの出口)から " + r.id() + " へ行けない");
        }
        DungeonLayout.Room boss = DungeonLayout.PLAN.room("boss");
        T.check(WorldShape.open(boss.x(), DungeonLayout.FLOOR_Y + 1, boss.z()), "主の間の真ん中に立てない");
        T.check(Paths.walk(new BlockPos(boss.x(), DungeonLayout.FLOOR_Y + 1, boss.z()), pkOut.getX(), pkOut.getZ(), 1) >= 0, "主の間からアスレの出口へ戻れない");
        T.check(Paths.walk(pkIn, spawn.getX(), spawn.getZ(), 2) >= 0, "アスレの入口から町へ歩いて戻れない");
        helper.succeed();
    }

    /** 見取り図(mmmo.preview が決まっている時だけ書く。1 画素 = 4 ブロック)。町とダンジョンは 1 画素 = 1 ブロック。 */
    private static void preview() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        long t0 = System.currentTimeMillis();
        int n = WorldMap.SIZE, step = WorldMap.STEP;
        int[] px = WorldMap.all();
        Mmmo.LOGGER.info("全体地図 {}×{} を {} ms で作った", n, n, System.currentTimeMillis() - t0);
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                int x = WorldMap.MIN_X + i * step, z = WorldMap.MIN_Z + j * step;
                int rgb = px[j * n + i];
                for (WorldLayout.Site s : WorldLayout.SITES) if (Math.abs(s.dist(x, z) - s.radius()) < 3) rgb = 0xFFDC3C;
                for (WorldLayout.Zone zn : WorldLayout.ZONES) if (Math.abs(Math.hypot(x - zn.x(), z - zn.z()) - zn.radius()) < 3) rgb = 0xE63C32;
                img.setRGB(i, j, rgb);
            }
        }
        try {
            ImageIO.write(img, "png", new File(dir, "world_map.png"));
            ImageIO.write(slice(WorldLayout.TOWN.x(), WorldLayout.TOWN.z(), 56, -1), "png", new File(dir, "town_map.png"));
            DungeonLayout.Room reward = DungeonLayout.PLAN.room("reward");
            int cz = (WorldLayout.DUNGEON.z() + reward.z()) / 2, dh = (WorldLayout.DUNGEON.z() - reward.z()) / 2 + 10;
            ImageIO.write(slice(WorldLayout.DUNGEON.x(), cz, dh, DungeonLayout.FLOOR_Y + 1), "png", new File(dir, "dungeon_map.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("見取り図を書けない: {}", e.toString());
        }
    }

    /** 上から見た図(y < 0 なら一番上のブロック、それ以外はその高さの切り口。空気は下の床を暗く)。4 倍に拡大。 */
    private static BufferedImage slice(int cx, int cz, int half, int y) {
        int n = half * 2 + 1, s = 4;
        BufferedImage img = new BufferedImage(n * s, n * s, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                BlockState[] col = WorldShape.column(cx - half + i, cz - half + j);
                int rgb = 0;
                if (y < 0) {
                    for (int k = WorldShape.HEIGHT - 1; k >= 0; k--) if (!col[k].isAir()) { MapColor c = col[k].getMapColor(null, null); rgb = c == null ? 0 : c.col; break; }
                } else {
                    BlockState b = col[y - WorldShape.MIN_Y];
                    if (b.isAir()) { MapColor c = col[y - 1 - WorldShape.MIN_Y].getMapColor(null, null); rgb = c == null ? 0 : (c.col >> 1) & 0x7F7F7F; }
                    else { MapColor c = b.getMapColor(null, null); rgb = c == null ? 0xFFFFFF : c.col; }
                }
                for (int a = 0; a < s; a++) for (int b2 = 0; b2 < s; b2++) img.setRGB(i * s + a, j * s + b2, rgb);
            }
        }
        return img;
    }

    /*
     * GameTest のサーバーは、データパックの次元(本作の世界)を作らない(平らな世界の決まった次元だけ)。
     * そのため、生成は試しの区画で、作り直しと出現は普段の世界の同じ座標で確かめる。本作の世界そのものと初回の転送は client_smoke のログで確かめる。
     */

    /** 生成器は地形の純関数と同じブロックを置く。生物群系(リーフェ平原)には自然の出現が無い。 */
    @GameTest(template = "empty")
    public static void generatorMatchesShape(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        Registry<Biome> biomes = lv.registryAccess().registryOrThrow(Registries.BIOME);
        Holder<Biome> plains = biomes.getHolder(ResourceKey.create(Registries.BIOME, Mmmo.id("riefe_plains"))).orElse(null);
        T.check(plains != null, "生物群系 mmmo:riefe_plains が無い");
        T.check(plains.value().getMobSettings().getMobs(MobCategory.MONSTER).isEmpty() && plains.value().getMobSettings().getMobs(MobCategory.CREATURE).isEmpty(), "生物群系に自然の出現がある");
        RpgChunkGenerator gen = new RpgChunkGenerator(new FixedBiomeSource(plains));
        BlockPos s = WorldLayout.spawn();
        for (ChunkPos cp : List.of(new ChunkPos(s), new ChunkPos(WorldLayout.DUNGEON.x() >> 4, WorldLayout.DUNGEON.z() >> 4), new ChunkPos(-165 >> 4, 400 >> 4), new ChunkPos(300 >> 4, 600 >> 4),
                new ChunkPos(-1450 >> 4, -1000 >> 4), new ChunkPos(-1500 >> 4, Continent.NORTH >> 4), new ChunkPos(WorldShape.VOLCANO_X >> 4, WorldShape.VOLCANO_Z >> 4),
                new ChunkPos(WorldShape.GLACIER_X >> 4, WorldShape.GLACIER_Z >> 4), new ChunkPos(1350 >> 4, -3650 >> 4), new ChunkPos(1600 >> 4, -1300 >> 4))) {
            ProtoChunk c = new ProtoChunk(cp, UpgradeData.EMPTY, lv, biomes, null);
            gen.fillFromNoise(Blender.empty(), null, null, c).join();
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int[] d : new int[][] {{0, 0}, {7, 9}, {15, 15}, {3, 12}}) {
                int x = cp.getMinBlockX() + d[0], z = cp.getMinBlockZ() + d[1];
                BlockState[] col = WorldShape.column(x, z).clone();
                for (int i = 0; i < WorldShape.HEIGHT; i++)
                    T.check(c.getBlockState(p.set(x, WorldShape.MIN_Y + i, z)) == col[i], "生成と純関数が違う: " + p);
                int top = gen.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, lv, null);
                T.check(top > WorldShape.MIN_Y && !col[top - 1 - WorldShape.MIN_Y].isAir(), "地表の高さ: " + top);
            }
        }
        helper.succeed();
    }

    /** 作り直し: 版の古い区画は、空気と地形のブロックの所だけ今の地形に戻る。箱(ブロックエンティティ)と、地形に無いブロックは残る。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void migrationRestoresTerrain(GameTestHelper helper) {
        ServerLevel w = helper.getLevel();
        int bx = WorldLayout.TOWN.x() + 30, bz = WorldLayout.TOWN.z() - 8;
        LevelChunk c = w.getChunk(bx >> 4, bz >> 4);
        WorldMigration.migrate(w, c);
        int top = WorldShape.height(bx, bz);
        BlockPos ground = new BlockPos(bx, top, bz), chest = new BlockPos(bx + 1, top + 1, bz), wool = new BlockPos(bx + 2, top + 1, bz);
        BlockState want = WorldShape.blockAt(bx, top, bz);
        w.setBlock(ground, Blocks.AIR.defaultBlockState(), 3);
        w.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
        if (w.getBlockEntity(chest) instanceof net.minecraft.world.Container ct) ct.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE));   // 中身のある箱は残る
        w.setBlock(wool, Blocks.SPONGE.defaultBlockState(), 3);   // 地形に無いブロック(白い羊毛は前の町の分で地形のブロックになった)
        c.setData(ModAttachments.TERRAIN_VERSION, 0);
        T.check(WorldMigration.migrate(w, c) >= 1, "何も直らない");
        T.check(w.getBlockState(ground) == want, "地面が戻らない: " + w.getBlockState(ground));
        T.check(w.getBlockState(chest).is(Blocks.CHEST) && w.getBlockState(wool).is(Blocks.SPONGE), "地形でない物が消えた");
        T.check(c.getData(ModAttachments.TERRAIN_VERSION) == WorldShape.VERSION, "版が上がらない");
        helper.succeed();
    }

    /** 世界の決まり: 本作の世界ではブロックを変えられない(創造モードは変えられる)。作るレシピは外してある。 */
    @GameTest(template = "empty")
    public static void worldRules(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "rules");
        p.setGameMode(GameType.SURVIVAL);
        T.check(WorldRules.isProtected(ModDimensions.WORLD, p), "本作の世界で変えられる");
        T.check(!WorldRules.isProtected(helper.getLevel().dimension(), p), "普段の世界で変えられない");
        // 畑を踏み荒らさない(2026-11-26): 本作の世界では取り消す、普段の世界では取り消さない
        net.minecraft.server.level.ServerLevel wl = helper.getLevel().getServer().getLevel(ModDimensions.WORLD);
        if (wl != null) {
            var tw = new net.neoforged.neoforge.event.level.BlockEvent.FarmlandTrampleEvent(wl, net.minecraft.core.BlockPos.ZERO, net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState(), 2F, p);
            WorldRules.onTrample(tw);
            T.check(tw.isCanceled(), "本作の世界で畑が踏み荒らされる");
            // 捨てた物: 本作の世界では早く消え、保存から読み込まれた時は消す
            var tossed = new net.minecraft.world.entity.item.ItemEntity(wl, 0, 100, 0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT));
            com.mmmo.economy.trade.Trade.onToss(new net.neoforged.neoforge.event.entity.item.ItemTossEvent(tossed, p));
            T.check(tossed.lifespan == com.mmmo.economy.trade.Trade.TOSS_LIFE && tossed.getTags().contains(com.mmmo.economy.trade.Trade.TOSSED), "捨てた物の寿命が短くならない");
            var back = new net.neoforged.neoforge.event.entity.EntityJoinLevelEvent(tossed, wl, true);
            com.mmmo.economy.trade.Trade.onJoin(back);
            T.check(back.isCanceled(), "保存から読み込まれた捨てた物が残る");
            var fresh = new net.neoforged.neoforge.event.entity.EntityJoinLevelEvent(tossed, wl, false);
            com.mmmo.economy.trade.Trade.onJoin(fresh);
            T.check(!fresh.isCanceled(), "捨てた直後の物まで消す");
            var flower = new net.minecraft.world.entity.item.ItemEntity(wl, 0, 100, 0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WHITE_TULIP));
            var fl = new net.neoforged.neoforge.event.entity.EntityJoinLevelEvent(flower, wl, true);
            WorldRules.onItemLoad(fl);
            T.check(fl.isCanceled(), "保存から読み込まれた地形の落とし物(花)が残る");
            var gem = new net.minecraft.world.entity.item.ItemEntity(wl, 0, 100, 0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
            var gm = new net.neoforged.neoforge.event.entity.EntityJoinLevelEvent(gem, wl, true);
            WorldRules.onItemLoad(gm);
            T.check(!gm.isCanceled(), "地形でない落とし物まで消す");
        }
        var to = new net.neoforged.neoforge.event.level.BlockEvent.FarmlandTrampleEvent(helper.getLevel(), net.minecraft.core.BlockPos.ZERO, net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState(), 2F, p);
        WorldRules.onTrample(to);
        T.check(!to.isCanceled(), "普段の世界の畑まで守る");
        p.setGameMode(GameType.CREATIVE);
        T.check(!WorldRules.isProtected(ModDimensions.WORLD, p), "創造モードで変えられない");
        p.setGameMode(GameType.SURVIVAL);
        for (RecipeHolder<?> r : helper.getLevel().getServer().getRecipeManager().getRecipes())
            T.check(!WorldRules.REMOVED.contains(r.value().getType()), "作るレシピが残っている: " + r.id());
        helper.succeed();
    }

    /** 出現表: どの狩場にも表があり、群れを出すと狩場の中に、表のレベルの幅で出る。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void spawnerSpawnsInZone(GameTestHelper helper) {
        ServerLevel w = helper.getLevel();
        for (String id : Spawner.zoneIds()) T.check(Spawner.LOADER.get(Mmmo.id(id)) != null, "狩場 " + id + " の出現表が無い");
        WorldLayout.Zone zone = WorldLayout.zone("slime_meadow");
        SpawnTable table = Spawner.LOADER.get(Mmmo.id(zone.id()));
        for (int cx = (zone.x() - zone.radius()) >> 4; cx <= (zone.x() + zone.radius()) >> 4; cx++)
            for (int cz = (zone.z() - zone.radius()) >> 4; cz <= (zone.z() + zone.radius()) >> 4; cz++) w.getChunk(cx, cz);
        RandomSource rand = RandomSource.create(1234);
        int made = 0;
        for (int i = 0; i < 10 && made == 0; i++) made = Spawner.spawnGroup(w, zone, table, rand);
        T.check(made > 0, "群れが出ない");
        List<MmmoMob> mobs = w.getEntitiesOfClass(MmmoMob.class, Spawner.box(zone));
        T.check(mobs.size() >= made, "出た敵が見つからない");
        SpawnTable.Entry e = table.entries().get(0);
        for (MmmoMob m : mobs) {
            T.check(Math.hypot(m.getX() - zone.x(), m.getZ() - zone.z()) < zone.radius() + 3, "狩場の外に出た");
            T.between(m.mobLevel(), e.levelMin(), e.levelMax(), "出た敵のレベル");
            m.discard();
        }
        helper.succeed();
    }
}
