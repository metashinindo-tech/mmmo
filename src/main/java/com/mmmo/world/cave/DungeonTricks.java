package com.mmmo.world.cave;

import com.mmmo.Mmmo;
import com.mmmo.mob.MmmoMob;
import com.mmmo.quest.SceneViewPayload;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.DungeonRun;
import com.mmmo.world.DungeonSite;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * ダンジョンの部屋の仕掛け(依頼者の決定 2026-12-24「1234」の 1)。段(rpg/dungeons の stages)に trick があると、部屋が閉じた時に仕掛けが始まり、
 * 敵の波を全部倒し、仕掛けも解くと扉が開く。しくじると、少し後に始めからやり直し(波は戻らない)。中身は洞窟と同じ Tricks。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class DungeonTricks {

    /** しくじってから、もう一度始まるまで(tick)。 */
    public static final int AGAIN = 100;

    private DungeonTricks() {}

    /** 部屋の中の置き場所。u・v は部屋の半分の幅・奥行きに対する割合。 */
    private static BlockPos spot(Function<BlockPos, BlockState> level, int cx, int cz, int feet, int hw, int hd, double u, double v) {
        double x = cx + 0.5 + u * hw, z = cz + 0.5 + v * hd;
        BlockPos p = CaveTricks.stand(level, x, z, feet, 4);
        return p != null ? p : BlockPos.containing(x, feet, z);
    }

    public static CaveTricks.Layout layout(ServerLevel level, DungeonSite site, DungeonLayout.Room r, TrickDef t) {
        return layout(CaveTricks.blocks(level), site, r, t);
    }

    /** level = その場所のブロック(試験は地形の式から読む)。 */
    public static CaveTricks.Layout layout(Function<BlockPos, BlockState> level, DungeonSite site, DungeonLayout.Room r, TrickDef t) {
        return layout(level, r.x(), r.z(), site.roomFloor(r.id()) + 1, r.hw(), r.hd(), t);
    }

    /** 真ん中・足の高さ・半分の広さから(変遷する遺跡も使う)。 */
    public static CaveTricks.Layout layout(ServerLevel level, int cx, int cz, int feet, int hw, int hd, TrickDef t) {
        return layout(CaveTricks.blocks(level), cx, cz, feet, hw, hd, t);
    }

    private static CaveTricks.Layout layout(Function<BlockPos, BlockState> level, int cx, int cz, int feet, int hw, int hd, TrickDef t) {
        BlockPos mid = spot(level, cx, cz, feet, hw, hd, 0, 0);
        double[][] at = switch (t.kind()) {
            case TrickDef.ECHO -> new double[][] {{-.55, -.55}, {.55, -.55}, {.55, .55}, {-.55, .55}};
            case TrickDef.NEST -> new double[][] {{-.66, -.6}, {.6, -.66}, {.66, .6}, {-.6, .66}};
            // 先の 3 つ = 栓、残り = 噴く穴
            case TrickDef.VENT -> new double[][] {{-.72, -.68}, {.74, 0}, {-.68, .72}, {0, 0}, {-.38, -.38}, {.38, -.38}, {.38, .38}, {-.38, .38}, {0, -.7}, {0, .7}};
            case TrickDef.SOULS -> new double[][] {{-.5, -.35}, {.5, -.35}, {0, .55}};
            default -> new double[][] {{-.68, -.62}, {.7, -.1}, {-.35, .7}};
        };
        List<BlockPos> spots = new ArrayList<>();
        for (double[] a : at) spots.add(spot(level, cx, cz, feet, hw, hd, a[0], a[1]));
        BlockPos start = TrickDef.FLAME.equals(t.kind()) ? spot(level, cx, cz, feet, hw, hd, .45, .6) : mid;
        float wide = (float) (t.kind().equals(TrickDef.BEAM) ? Math.min(hw, hd) * 0.98 : Math.hypot(hw, hd) + 0.5);
        List<SceneViewPayload.Mark> halls = List.of(new SceneViewPayload.Mark(SceneViewPayload.FLOOD, new BlockPos(cx, feet, cz), wide));
        return new CaveTricks.Layout(start, spots, List.of(mid), halls);
    }

    /** 部屋が閉じた時: 仕掛けがあれば始める。 */
    public static void begin(ServerLevel level, DungeonRun.Run run, DungeonSite site, DungeonDef.Stage st, DungeonLayout.Room room, List<ServerPlayer> in) {
        clear(run);
        run.solved = st.trick().isEmpty();
        if (run.solved || in.isEmpty()) return;
        TrickDef t = st.trick().get();
        // 覚える仕掛けは、敵を全部倒してから始まる
        if (t.kind().equals(TrickDef.ECHO) && run.wave < st.waves().size()) return;
        Tricks.Run r = Tricks.create(level, site.id() + "/" + st.room(), null, t, layout(level, site, room, t), new Tricks.Host() {
            @Override
            public List<MmmoMob> call(ServerLevel l, Vec3 near, int n, double min, double max, @Nullable ServerPlayer who) {
                return DungeonRun.call(l, run, st, near, n, min, max, who);
            }

            @Override
            public void ended(Tricks.Run r, boolean win, List<ServerPlayer> near) {
                run.solved = win;
                run.retryAt = win ? 0 : l(level) + AGAIN;
                for (ServerPlayer p : near) p.sendSystemMessage(Component.translatable(win ? run.wave < st.waves().size() || DungeonRun.aliveCount(level, run) > 0 ? "mmmo.trick.room.win" : "mmmo.trick.room.open" : "mmmo.trick.room.lose"));
            }
        });
        run.trick = r;
        CaveTricks.GUESTS.add(r);
        r.now = l(level);
        r.launch(in.get(level.random.nextInt(in.size())), in);
    }

    /** 仕掛けを始める・止める(変遷する遺跡から)。 */
    public static Tricks.Run start(ServerLevel level, String id, TrickDef t, CaveTricks.Layout at, Tricks.Host host, List<ServerPlayer> in) {
        Tricks.Run r = Tricks.create(level, id, null, t, at, host);
        CaveTricks.GUESTS.add(r);
        r.now = l(level);
        r.launch(in.get(level.random.nextInt(in.size())), in);
        return r;
    }

    public static void stop(Tricks.Run r) {
        CaveTricks.GUESTS.remove(r);
        r.close();
    }

    private static long l(ServerLevel level) {
        return level.getGameTime();
    }

    public static void clear(DungeonRun.Run run) {
        if (run.trick != null) {
            CaveTricks.GUESTS.remove(run.trick);
            run.trick.close();
        }
        run.trick = null;
        run.retryAt = 0;
    }

    /** 毎 tick。 */
    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !com.mmmo.world.ModDimensions.isWorld(level)) return;
        DungeonRun.active(level, (site, run) -> tick(level, site, run, level.players()));
    }

    public static void tick(ServerLevel level, DungeonSite site, DungeonRun.Run run, List<? extends ServerPlayer> players) {
        if (!run.fighting || run.solved || run.stage >= site.def().stages().size()) {
            if (run.trick != null) clear(run);
            return;
        }
        DungeonDef.Stage st = site.def().stages().get(run.stage);
        DungeonLayout.Room room = site.plan().room(st.room());
        if (room == null) return;
        List<ServerPlayer> in = new ArrayList<>();
        for (ServerPlayer p : players) if (p.isAlive() && !p.isSpectator() && room.contains(p.getBlockX(), p.getBlockZ()) && DungeonRun.inRoomHeight(p, site, room)) in.add(p);
        long now = level.getGameTime();
        if (run.trick != null && run.retryAt == 0) run.trick.tick(now, () -> in);
        if (run.solved) clear(run);
        else if (run.trick == null || run.trick.over && now >= run.retryAt) begin(level, run, site, st, room, in);
        else if (run.trick.over && !run.trick.props.isEmpty()) run.trick.close();
    }

    /** 確認用(コマンド): その部屋の段へ飛び、入った所から始める。 */
    public static boolean go(ServerPlayer p, String dungeon, String room) {
        ServerLevel level = p.serverLevel();
        for (DungeonSite site : com.mmmo.world.Dungeons.ALL) {
            if (!site.id().equals(dungeon)) continue;
            List<DungeonDef.Stage> all = site.def().stages();
            for (int i = 0; i < all.size(); i++) {
                if (!all.get(i).room().equals(room)) continue;
                DungeonLayout.Room r = site.plan().room(room);
                DungeonRun.reset(level, site);
                DungeonRun.Run run = DungeonRun.run(level, site);
                run.stage = i;
                run.allowed.add(p.getUUID());
                double z = r.z() + 0.5 + Math.min(r.hd() - 2, 4);
                p.teleportTo(level, r.x() + 0.5, site.roomFloor(room) + 1, z, 180F, 10F);
                return true;
            }
        }
        return false;
    }

    // ---- テスト用

    /** 部屋の形に頼らず、仕掛けだけを始める(呼ぶ敵は出さない)。 */
    public static Tricks.Run forTest(ServerLevel level, TrickDef t, CaveTricks.Layout at, ServerPlayer p) {
        Tricks.Run r = Tricks.create(level, "test_room_" + t.kind(), null, t, at, new Tricks.Host() {
            @Override
            public List<MmmoMob> call(ServerLevel l, Vec3 near, int n, double min, double max, @Nullable ServerPlayer who) {
                return List.of();
            }

            @Override
            public void ended(Tricks.Run r, boolean win, List<ServerPlayer> near) {}
        });
        CaveTricks.GUESTS.add(r);
        r.launch(p, List.of(p));
        return r;
    }

    public static void closeForTest(Tricks.Run r) {
        CaveTricks.GUESTS.remove(r);
        r.close();
    }
}
