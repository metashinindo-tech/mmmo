package com.mmmo.world.cave;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.MobRole;
import com.mmmo.party.Parties;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.SceneViewPayload;
import com.mmmo.world.CaveDef;
import com.mmmo.world.EldaCaves;
import com.mmmo.world.Explore;
import com.mmmo.world.ModDimensions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 洞窟の仕掛け(依頼者の決定 2026-12-24「全部」)。洞窟ごとに 1 つ(rpg/caves の trick)。中に人が居る時だけ、始まりの所に光の輪が立ち、
 * 1.5 秒立つと始まる。解くと中に居る人みんなに経験値とヴェル、その洞窟は REST の間は仕掛けが休む。しくじっても、少し待てばやり直せる。
 * 中身は Tricks(7 種類)。地形は変えない(物はブロックの表示。Scenes.TAG 付きで、保存に残っても読み込まない)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class CaveTricks {

    /** 進める間(tick)・始めるのに立つ距離と長さ・解いた後に休む長さ(20 分)・しくじった後の間・誰も居なくなってから片付けるまで。 */
    public static final int STEP = 5, HOLD = 30, REST = 24000, RETRY = 160, EMPTY = 200;
    public static final double START_R = 1.9;
    /** 報酬: 経験値(次のレベルまでの必要量に対する割合。発見地点は 2 %)と、ヴェル(精鋭の何体分か)。 */
    public static final double EXP = 0.03, VEL = 3;

    private static final Map<String, Tricks.Run> RUNS = new HashMap<>();
    /** 休みの明ける時(洞窟 → ゲーム時刻)。メモリだけ。 */
    private static final Map<String, Long> RESTS = new HashMap<>();
    /** 今居る洞窟(入った時の知らせを 1 回にする)。 */
    private static final Map<UUID, String> TOLD = new HashMap<>();

    private CaveTricks() {}

    /** 仕掛けの物の置き場所。start = 始まり、spots = 物の場所(種類ごとに意味が違う)、route = 奥から外までの道、halls = 水の張る部屋(中心と半径)。 */
    public record Layout(BlockPos start, List<BlockPos> spots, List<BlockPos> route, List<SceneViewPayload.Mark> halls) {}

    /** その洞窟の仕掛けが動いている最中か(部屋の敵を足さない)。 */
    public static boolean busy(String cave) {
        Tricks.Run r = RUNS.get(cave);
        return r != null && r.running();
    }

    // ---- 置き場所

    /** (x, z) の近くの、立てる所(足の高さ)。floor = 床のブロックの y。無ければ null。 */
    @Nullable
    public static BlockPos stand(ServerLevel level, double x, double z, int feet, int reach) {
        return stand(blocks(level), x, z, feet, reach);
    }

    /** 読み込んだ所のブロック(まだの所は石 = 立てない)。 */
    static Function<BlockPos, BlockState> blocks(ServerLevel level) {
        return p -> level.hasChunkAt(p) ? level.getBlockState(p) : Blocks.STONE.defaultBlockState();
    }

    @Nullable
    static BlockPos stand(Function<BlockPos, BlockState> level, double x, double z, int feet, int reach) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        for (int r = 0; r <= reach; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            for (int dy : new int[] {0, 1, -1, 2, -2}) {
                BlockPos p = new BlockPos(bx + dx, feet + dy, bz + dz);
                if (open(level, p) && open(level, p.above()) && solid(level, p.below())) return p;
            }
        }
        return null;
    }

    private static boolean open(Function<BlockPos, BlockState> level, BlockPos p) {
        BlockState s = level.apply(p);
        return s.getFluidState().isEmpty() && s.getCollisionShape(EmptyBlockGetter.INSTANCE, p).isEmpty();
    }

    private static boolean solid(Function<BlockPos, BlockState> level, BlockPos p) {
        return level.apply(p).isFaceSturdy(EmptyBlockGetter.INSTANCE, p, net.minecraft.core.Direction.UP);
    }

    private static BlockPos spot(Function<BlockPos, BlockState> level, EldaCaves.Cave c, EldaCaves.Node n, double dx, double dz) {
        int feet = EldaCaves.floorY(c, n) + 1;
        BlockPos p = stand(level, n.x() + dx, n.z() + dz, feet, 3);
        return p != null ? p : BlockPos.containing(n.x() + dx, feet, n.z() + dz);
    }

    /** 洞窟の形から、種類ごとの置き場所を決める。 */
    public static Layout layout(ServerLevel level, EldaCaves.Cave c, TrickDef t) {
        return layout(blocks(level), c, t);
    }

    /** level = その場所のブロック(試験は地形の式から読む)。 */
    public static Layout layout(Function<BlockPos, BlockState> level, EldaCaves.Cave c, TrickDef t) {
        EldaCaves.Node hall = c.node(EldaCaves.Kind.HALL), side = c.node(EldaCaves.Kind.SIDE), back = c.node(EldaCaves.Kind.BACK), in = c.nodes().get(hall.parent());
        double len = Math.hypot(hall.x() - in.x(), hall.z() - in.z()), fx = (hall.x() - in.x()) / len, fz = (hall.z() - in.z()) / len;   // 入って来る向き
        double bl = Math.hypot(back.x() - hall.x(), back.z() - hall.z()), bx = (back.x() - hall.x()) / bl, bz = (back.z() - hall.z()) / bl;
        double r = hall.r();
        // 通り道(前・後ろ・脇)から外れた斜めの 4 か所
        List<BlockPos> corners = new ArrayList<>();
        for (int[] k : new int[][] {{-1, -1}, {-1, 1}, {1, 1}, {1, -1}}) corners.add(spot(level, c, hall, (fx * k[0] - fz * k[1]) * r * 0.45, (fz * k[0] + fx * k[1]) * r * 0.45));
        BlockPos gate = spot(level, c, hall, -fx * r * 0.62, -fz * r * 0.62), inSide = spot(level, c, side, 0, 0), inBack = spot(level, c, back, -bz * 3.6, bx * 3.6);
        // 奥から外への道(曲がりの節と、間の点)
        List<BlockPos> route = new ArrayList<>();
        for (EldaCaves.Node n = back; n != null; n = n.parent() < 0 ? null : c.nodes().get(n.parent())) {
            route.add(BlockPos.containing(n.x(), EldaCaves.floorY(c, n) + 1, n.z()));
            if (n.parent() < 0) break;
        }
        int[] out = EldaCaves.entrance(c);
        BlockPos exit = stand(level, out[0] + 0.5, out[2] + 0.5, out[1], 3);
        if (exit != null) route.set(route.size() - 1, exit);
        double[] pool = EldaCaves.pool(c);
        List<SceneViewPayload.Mark> halls = List.of(mark(SceneViewPayload.FLOOD, hall, c, hall.r() * 1.2), mark(SceneViewPayload.FLOOD, side, c, side.r() * 1.2 + 2), mark(SceneViewPayload.FLOOD, back, c, back.r() * 1.2));
        BlockPos across = pool == null ? corners.get(2) : spot(level, c, hall, (hall.x() - pool[0]) * 0.9, (hall.z() - pool[1]) * 0.9);
        return switch (t.kind()) {
            case TrickDef.FLOOD -> new Layout(gate, List.of(across, inSide, inBack), route, halls);
            case TrickDef.FLAME -> {
                EldaCaves.Node first = null;   // 入口から数えて、深さ 3 以上の最初の節(中に居ると見なす所)
                for (EldaCaves.Node n : c.nodes()) if (first == null && n.drop() >= 3) first = n;
                yield new Layout(spot(level, c, first, 0, 0), List.of(spot(level, c, hall, 0, 0), inSide, inBack), route, List.of());
            }
            case TrickDef.COLLAPSE, TrickDef.PLUNDER -> new Layout(inBack, List.of(), route, List.of());
            case TrickDef.ECHO -> new Layout(spot(level, c, hall, 0, 0), corners, route, List.of());
            case TrickDef.NEST -> new Layout(gate, List.of(corners.get(0), corners.get(2), inSide, inBack), route, List.of());
            default -> {
                // 噴き出し: 先の 3 つ = 栓、残り = 穴(大部屋の真ん中・斜め・脇と奥への道の途中)
                List<BlockPos> s = new ArrayList<>(List.of(spot(level, c, hall, fx * r * 0.62, fz * r * 0.62), inSide, inBack));
                s.add(spot(level, c, hall, 0, 0));
                s.addAll(corners);
                s.add(between(level, c, hall, side, 0.66));
                s.add(between(level, c, hall, back, 0.62));
                yield new Layout(gate, s, route, List.of());
            }
        };
    }

    private static BlockPos between(Function<BlockPos, BlockState> level, EldaCaves.Cave c, EldaCaves.Node a, EldaCaves.Node b, double k) {
        double x = a.x() + (b.x() - a.x()) * k, z = a.z() + (b.z() - a.z()) * k;
        int feet = (int) Math.round(EldaCaves.floorY(c, a) + (EldaCaves.floorY(c, b) - EldaCaves.floorY(c, a)) * k) + 1;
        BlockPos p = stand(level, x, z, feet, 2);
        return p != null ? p : BlockPos.containing(x, feet, z);
    }

    private static SceneViewPayload.Mark mark(int kind, EldaCaves.Node n, EldaCaves.Cave c, double r) {
        return new SceneViewPayload.Mark(kind, BlockPos.containing(n.x(), EldaCaves.floorY(c, n) + 1, n.z()), (float) r);
    }

    // ---- 進行

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level)) return;
        long now = level.getGameTime();
        if (now % 20 == 0) for (EldaCaves.Cave c : EldaCaves.EVERY) look(level, c);
        for (var it = RUNS.entrySet().iterator(); it.hasNext(); ) {
            Tricks.Run r = it.next().getValue();
            if (r.level != level) continue;
            r.tick(now, () -> inside(level, r));
            if (!r.over) continue;
            r.close();
            it.remove();
        }
    }

    /** 中に人が居れば、仕掛けを用意する(休みの間は用意しない)。 */
    private static void look(ServerLevel level, EldaCaves.Cave c) {
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || !EldaCaves.inside(c, p.getX(), p.getY(), p.getZ())) {
                if (c.id().equals(TOLD.get(p.getUUID())) && !c.covers(p.getBlockX(), p.getBlockZ())) TOLD.remove(p.getUUID());
                continue;
            }
            CaveDef def = Explore.LOADER.get(Mmmo.id(c.id()));
            if (def == null || def.trick().isEmpty() || resting(c.id(), level.getGameTime())) continue;
            if (!RUNS.containsKey(c.id())) {
                EldaCaves.Node back = c.node(EldaCaves.Kind.BACK);
                if (!level.hasChunkAt(BlockPos.containing(back.x(), 0, back.z()))) continue;
                RUNS.put(c.id(), Tricks.create(level, c.id(), c, def.trick().get(), layout(level, c, def.trick().get()), host(def)));
            }
            if (!c.id().equals(TOLD.put(p.getUUID(), c.id()))) {
                p.sendSystemMessage(Component.translatable("mmmo.trick.found", Component.translatable("trick.mmmo." + def.trick().get().kind())));
            }
        }
    }

    public static boolean resting(String cave, long now) {
        return RESTS.getOrDefault(cave, Long.MIN_VALUE) > now;
    }

    /** 仕掛けの中に居る人(始まった後は、入口の外の少し先まで数える: 走り抜ける仕掛けの終わり)。 */
    private static List<ServerPlayer> inside(ServerLevel level, Tricks.Run r) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            boolean in = r.cave == null || EldaCaves.inside(r.cave, p.getX(), p.getY(), p.getZ())
                    || r.running() && r.cave.covers(p.getBlockX(), p.getBlockZ()) && p.getY() < EldaCaves.ground(r.cave) + 6;
            if (in) out.add(p);
        }
        return out;
    }

    private static Tricks.Host host(CaveDef def) {
        return new Tricks.Host() {
            @Override
            public List<com.mmmo.mob.MmmoMob> call(ServerLevel level, net.minecraft.world.phys.Vec3 near, int n, double min, double max, @Nullable ServerPlayer who) {
                return Explore.call(level, def, near, n, min, max, who);
            }

            @Override
            public void ended(Tricks.Run r, boolean win, List<ServerPlayer> near) {
                end(r, def, win, near);
            }
        };
    }

    /** ダンジョンの部屋の仕掛け(DungeonTricks)。打たれた・倒れたの知らせだけ、ここから渡す。 */
    static final java.util.Set<Tricks.Run> GUESTS = new java.util.HashSet<>();

    @SubscribeEvent
    public static void onDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) return;
        for (Tricks.Run r : GUESTS) if (r.level == event.getEntity().level()) r.died(event.getEntity());
    }

    /** 終わり。解いたら、中に居た人みんなに報酬。 */
    private static void end(Tricks.Run r, CaveDef def, boolean win, List<ServerPlayer> near) {
        String kind = r.t.kind();
        for (ServerPlayer p : near) p.sendSystemMessage(Component.translatable("mmmo.trick." + kind + (win ? ".win" : ".lose")));
        if (!win) return;
        RESTS.put(r.id, r.level.getGameTime() + REST);
        for (ServerPlayer p : near) {
            if (!r.present.contains(p.getUUID())) continue;
            int lv = Math.max(1, def.eliteLevel());
            long exp = Math.round(Baseline.expBase(Baseline.data(), Math.min(lv, Math.max(lv - 5, Progression.get(p).level()))) * EXP);
            long vel = Math.round(Baseline.mobVel(Baseline.data(), MobRole.ELITE, lv) * VEL);
            Progression.addExp(p, exp);
            com.mmmo.economy.Money.add(p, vel);
            p.sendSystemMessage(Component.translatable("mmmo.trick.reward", exp, vel));
            r.level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.4F);
        }
    }

    static void send(ServerPlayer p, SceneViewPayload v) {
        if (!(p instanceof FakePlayer) && !Parties.TEST_PLAYERS.containsKey(p.getUUID())) PacketDistributor.sendToPlayer(p, v);
    }

    // ---- 邪魔と片付け

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getNewDamage() > 0F) {
            for (Tricks.Run r : RUNS.values()) if (r.present.contains(p.getUUID())) r.hurt(p);
            for (Tricks.Run r : GUESTS) if (r.present.contains(p.getUUID())) r.hurt(p);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        TOLD.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStop(ServerStoppingEvent event) {
        reset();
        RESTS.clear();
    }

    /** 動いている仕掛けを片付け、休みを無くす(コマンド・テスト)。 */
    public static void reset() {
        for (Tricks.Run r : RUNS.values()) r.close();
        RUNS.clear();
        RESTS.clear();
        TOLD.clear();
    }

    /** 試し: 仕掛けの始まりの所へ移り、休みを無くす(コマンド)。 */
    public static boolean go(ServerPlayer p, String cave) {
        EldaCaves.Cave c = EldaCaves.byId(cave);
        CaveDef def = c == null ? null : Explore.LOADER.get(Mmmo.id(cave));
        if (def == null || def.trick().isEmpty() || !ModDimensions.isWorld(p.serverLevel())) return false;
        ServerLevel level = p.serverLevel();
        for (int x = c.x0() >> 4; x <= c.x1() >> 4; x++) for (int z = c.z0() >> 4; z <= c.z1() >> 4; z++) level.getChunk(x, z);
        reset();
        Layout l = layout(level, c, def.trick().get());
        BlockPos at = l.start(), to = l.spots().isEmpty() ? l.route().get(Math.min(1, l.route().size() - 1)) : l.spots().getFirst();
        p.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, (float) Math.toDegrees(Math.atan2(at.getX() - to.getX(), to.getZ() - at.getZ())), 8F);
        return true;
    }

    /** 試し: 今動いている仕掛けを、解いた事にする(コマンド)。 */
    public static boolean win(ServerPlayer p) {
        for (Tricks.Run r : RUNS.values()) if (r.running() && r.present.contains(p.getUUID())) {
            r.end(true, List.of(p));
            return true;
        }
        return false;
    }

    // ---- テスト用

    /** 決めた置き場所で仕掛けを作る(洞窟に結び付けない)。 */
    public static Tricks.Run forTest(ServerLevel level, String id, CaveDef def, Layout at) {
        return Tricks.create(level, id, null, def.trick().orElseThrow(), at, host(def));
    }

    /** n tick 進める(居る人は who)。終わったらその時の tick を返す。 */
    public static int runForTest(Tricks.Run r, long from, int n, List<ServerPlayer> who) {
        for (int i = 0; i < n; i++) {
            r.tick(from + i, () -> who);
            if (r.over) return i;
        }
        return n;
    }

    public static void closeForTest(Tricks.Run r) {
        r.close();
    }

    public static void hurtForTest(Tricks.Run r, ServerPlayer p) {
        r.hurt(p);
    }

    public static int marksForTest(Tricks.Run r) {
        return r.marks().size();
    }
}
