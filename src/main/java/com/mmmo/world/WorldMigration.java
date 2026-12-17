package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 地形の作り直し(KNOWHOW §9.6、danmati の DungeonMigration を基準に移植)。区画を読み込んだ時、その区画を作った版が
 * WorldShape.VERSION と違えば、少しずつ(1 tick に CHUNKS_PER_TICK 区画)今の地形に直す。
 * 直すのは空気と、地形のブロック(WorldShape.PALETTE)の所だけ。ブロックエンティティ(箱など)の所は触らない(最初の町の中の空の物だけ直す)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class WorldMigration {

    public static final int CHUNKS_PER_TICK = 2;
    /** 明るさの計算を待って送り直すまでの tick。 */
    public static final int RESEND_LATER = 40;

    private static final Deque<ChunkPos> QUEUE = new ArrayDeque<>();
    private static final Set<Long> QUEUED = new HashSet<>();

    private WorldMigration() {}

    /** その版で作った区画を直すか(今の版と違えば。大きい版でも)。 */
    public static boolean needsMigration(int version) {
        return version != WorldShape.VERSION;
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel sl) || !ModDimensions.isWorld(sl) || !(event.getChunk() instanceof LevelChunk c)) return;
        // 版が今と違えば直す(依頼者の指示 2026-11-15: 古い区画との継ぎ目の段差)。前は「今より古い時だけ」だったので、別のブランチの jar
        // (版の番号が大きい)で作った区画が、版の小さい jar では直らずに残り、継ぎ目に段差ができていた
        if (!needsMigration(c.getData(ModAttachments.TERRAIN_VERSION))) return;
        if (event.isNewChunk()) {
            c.setData(ModAttachments.TERRAIN_VERSION, WorldShape.VERSION);
            return;
        }
        // 間の版の変更がこの区画に掛からなければ、作り直さずに版だけ進める(WorldShape.PARTIAL。2026-11-27)
        if (!WorldShape.changedSince(c.getData(ModAttachments.TERRAIN_VERSION), c.getPos().getMinBlockX(), c.getPos().getMinBlockZ())) {
            c.setData(ModAttachments.TERRAIN_VERSION, WorldShape.VERSION);
            c.setUnsaved(true);
            return;
        }
        synchronized (QUEUE) {
            if (QUEUED.add(c.getPos().toLong())) QUEUE.add(c.getPos());
        }
    }

    /**
     * 1 tick に直す量(2026-11-26: 依頼者の報告「区画の境目に崖や段差、どこでも」。起伏を大きくした版 103 で古い区画が全部直し直しになり、
     * 1 tick に 2 区画では動く速さに追い付かず、直っていない区画との継ぎ目が段差に見えた)。
     * 少なくとも CHUNKS_PER_TICK、時間が BUDGET_NANOS に収まる間は MAX_PER_TICK まで。人に近い区画から直す。
     */
    public static final long BUDGET_NANOS = 12_000_000L;
    public static final int MAX_PER_TICK = 24;

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        ServerLevel sl = event.getServer().getLevel(ModDimensions.WORLD);
        if (sl == null) return;
        java.util.List<ChunkPos> order;
        synchronized (QUEUE) {
            if (QUEUE.isEmpty()) return;
            order = new java.util.ArrayList<>(QUEUE);
        }
        // 人に近い順(見えている所から直す)
        java.util.List<ChunkPos> near = new java.util.ArrayList<>();
        for (var p : sl.players()) near.add(p.chunkPosition());
        if (!near.isEmpty()) order.sort(java.util.Comparator.comparingInt(cp -> {
            int best = Integer.MAX_VALUE;
            for (ChunkPos q : near) best = Math.min(best, Math.max(Math.abs(cp.x - q.x), Math.abs(cp.z - q.z)));
            return best;
        }));
        long start = System.nanoTime();
        int done = 0;
        for (ChunkPos cp : order) {
            if (done >= CHUNKS_PER_TICK && (done >= MAX_PER_TICK || System.nanoTime() - start > BUDGET_NANOS)) break;
            synchronized (QUEUE) {
                QUEUE.remove(cp);
                QUEUED.remove(cp.toLong());
            }
            if (sl.hasChunk(cp.x, cp.z)) migrate(sl, sl.getChunk(cp.x, cp.z));
            done++;
        }
    }

    /**
     * 直した区画を見ている人へ区画ごと送り直す。ブロックの変化は動いている区画(シミュレーション距離の内)しか送られないので、
     * 遠くで読み込まれて直った区画は、送り直さないと前の形のまま見える(依頼者の報告 2026-11-18: 作り直した町の建物が半分ない)。
     * 明るさの計算が済んでから、もう一度送る。
     */
    private static void resend(ServerLevel sl, LevelChunk c) {
        send(sl, c);
        com.mmmo.core.Scheduler.later(sl, RESEND_LATER, () -> {
            if (sl.hasChunk(c.getPos().x, c.getPos().z)) send(sl, sl.getChunk(c.getPos().x, c.getPos().z));
        });
    }

    private static void send(ServerLevel sl, LevelChunk c) {
        var players = sl.getChunkSource().chunkMap.getPlayers(c.getPos(), false);
        if (players.isEmpty()) return;
        var packet = new net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket(c, sl.getLightEngine(), null, null);
        for (var p : players) p.connection.send(packet);
    }

    /**
     * ブロックエンティティのある所を残すか。最初の町・ハルヴェン・グラニア・リーフェの村・トルヴァ・ハナミヤ・マイセラ・カノピア・ノル・アシベ・スミカ・シズク・カルマードの中で、地形のブロックの空の物(前の町の焚き火・棚・樽など)だけ直す
     * (依頼者の報告 2026-11-18: 作り直した町に前の建物の物が残る)。中身のある入れ物と、開けていない宝箱は残す。町の外は今まで通り触らない。
     */
    private static boolean keepEntity(@javax.annotation.Nullable net.minecraft.world.level.block.entity.BlockEntity be, BlockState cur, int x, int z) {
        if (be == null) return false;
        if (!(TownLayout.covers(x, z) || RanchLayout.covers(x, z) || QuarryLayout.covers(x, z) || LeafeVillages.covers(x, z) || TorvaLayout.covers(x, z) || HanamiyaLayout.covers(x, z) || MycelaLayout.covers(x, z) || CanopiaLayout.covers(x, z) || NollLayout.covers(x, z)
                || AshibeLayout.covers(x, z) || SumikaLayout.covers(x, z) || ShizukuLayout.covers(x, z) || CalmardLayout.covers(x, z) || ZahraLayout.covers(x, z) || MilhaLayout.covers(x, z) || WadiaLayout.covers(x, z) || CalmVillages.covers(x, z)) || !WorldShape.PALETTE.contains(cur.getBlock())) return true;
        if (be instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity r && r.getLootTable() != null) return true;
        return be instanceof net.minecraft.world.Container ct && !ct.isEmpty();
    }

    /** 持ち主の居る砦の列か(中庭・城壁・塔)。 */
    private static boolean ownedYard(Set<String> owned, int x, int z) {
        WorldLayout.Fort f = FortLayout.at(x, z);
        if (f == null || !owned.contains(f.id())) return false;
        int[] l = FortLayout.local(f, x, z);
        return FortLayout.yard(l[0], l[1]) || FortLayout.wall(l[0], l[1]);
    }

    /** 区画を今の地形に直す。直したブロックの数を返す。 */
    public static int migrate(ServerLevel sl, LevelChunk c) {
        int x0 = c.getPos().getMinBlockX(), z0 = c.getPos().getMinBlockZ(), n = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // 持ち主の居る砦(中庭・城壁・塔。クランの飾り)は直さない(2026-11-23)
        Set<String> owned = new HashSet<>();
        Forts forts = Forts.get(sl.getServer());
        com.mmmo.party.Clans clans = com.mmmo.party.Clans.get(sl.getServer());
        // 砦の形が変わる前の版の区画(FortLayout.SHAPE_SINCE より前)は、持ち主が居ても今の形に作り直す(2026-11-24: 砦を二回り大きく)
        Integer was = c.getData(ModAttachments.TERRAIN_VERSION);
        if (was != null && was >= FortLayout.SHAPE_SINCE)
            for (WorldLayout.Fort f : WorldLayout.FORTS) if (forts.owner(clans, f.id()) != null) owned.add(f.id());
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                if (!owned.isEmpty() && ownedYard(owned, x0 + dx, z0 + dz)) continue;
                BlockState[] col = WorldShape.column(x0 + dx, z0 + dz).clone();
                for (int i = 0; i < WorldShape.HEIGHT; i++) {
                    BlockState want = col[i];
                    p.set(x0 + dx, WorldShape.MIN_Y + i, z0 + dz);
                    BlockState cur = c.getBlockState(p);
                    if (cur == want || keepEntity(c.getBlockEntity(p), cur, x0 + dx, z0 + dz)) continue;
                    if (!cur.isAir() && !WorldShape.PALETTE.contains(cur.getBlock()) && !(cur.getBlock() instanceof com.mmmo.mount.StableDecorBlock)) continue;
                    sl.setBlock(p, want, Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE);   // 隣の形を直さない: 隣の草花・作物が支えを失って落とし物になる(2026-11-26: 依頼者の報告「花とか作物がドロップ」。落とし物を止める印は隣へは渡らない)   // 支えを失った草花を落とし物にしない(2026-11-24: 作り直した砦の床と城壁の上に花が転がる)
                    n++;
                }
            }
        }
        c.setData(ModAttachments.TERRAIN_VERSION, WorldShape.VERSION);
        c.setUnsaved(true);
        if (n > 0) resend(sl, c);
        return n;
    }
}
