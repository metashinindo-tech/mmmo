package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.FistTwin;
import com.mmmo.party.Parties;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 双つの巨き拳の出る所(依頼者の決定 2026-11-28「拳と祭壇のボスは、その地域の昼か夜限定でその場所に出るボスに」。場所と時間は私の判断)。
 * カルムの神秘の場所「剣を持つ巨人の峡谷」(MysticPlaces sword_gorge)に、夜だけ 2 体 1 組で現れる。巨人の像の、剣を持たない両の拳が夜に抜け出す、という見立て。
 * 夜の間に峡谷に人が居ると、巨人の正面の西の岸(立てなければその人から少し離れた峡谷の底)に現れる。両方を倒した夜はもう出ない。
 * 夜が明けても、近く(LEAVE_RANGE)に人が居る間は残る。誰も居なければ去る。状態はメモリだけ(サーバーを止めると忘れる)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class FistNight {

    public static final String PLACE = "sword_gorge";
    /** 見回りの間(tick)、現れる所の人からの距離(ブロック)、2 つの拳の間、去るまでの距離。 */
    public static final int CHECK_TICKS = 100;
    public static final double SPAWN_MIN = 12, SPAWN_MAX = 18, GAP = 3, LEAVE_RANGE = 48;

    private static final Set<UUID> ALIVE = new HashSet<>();
    private static long defeatedDay = -1;

    private FistNight() {}

    @Nullable
    public static MysticPlaces.Place place() {
        return MysticPlaces.byId(PLACE);
    }

    public static boolean inPlace(double x, double z) {
        MysticPlaces.Place p = place();
        return p != null && p.inside(x, z);
    }

    /** 現れてよいか(純関数): 夜・その夜はまだ倒していない・今居ない。 */
    public static boolean canAppear(boolean night, long day, long defeatedDay, boolean present) {
        return night && day != defeatedDay && !present;
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % CHECK_TICKS != 0) return;
        tick(level, level.isNight(), level.getDayTime() / 24000L, level.players());
    }

    /** 見回り(試験からも呼ぶ。時間と人を渡す)。 */
    public static void tick(ServerLevel level, boolean night, long day, List<? extends ServerPlayer> players) {
        List<FistTwin> cur = current(level);
        if (!cur.isEmpty() && !night) {
            boolean someone = false;
            for (FistTwin f : cur) for (ServerPlayer p : players) if (!p.isSpectator() && p.distanceTo(f) <= LEAVE_RANGE) someone = true;
            if (!someone) {
                // 夜明けに誰も居ない: 拳は去る
                for (FistTwin f : cur) {
                    com.mmmo.mob.ai.Moves.fx(f, com.mmmo.mob.fx.MobFx.Kind.BURST, f.position().add(0, 1.0, 0), 3.0, FistTwin.PINK);
                    f.discard();
                }
                ALIVE.clear();
            }
            return;
        }
        if (!canAppear(night, day, defeatedDay, !cur.isEmpty())) return;
        for (ServerPlayer p : players) {
            if (!p.isAlive() || p.isSpectator() || !inPlace(p.getX(), p.getZ())) continue;
            List<FistTwin> pair = spawn(level, p);
            if (!pair.isEmpty()) {
                Component name = Component.translatable("entity.mmmo." + FistTwin.ID);
                for (ServerPlayer q : Parties.near(p, 64)) q.displayClientMessage(Component.translatable("mmmo.altar.awake", name), true);
            }
            return;
        }
    }

    /** 今居る拳(読み直された区画の外へ離れた物は忘れる)。 */
    public static List<FistTwin> current(ServerLevel level) {
        List<FistTwin> out = new ArrayList<>();
        ALIVE.removeIf(id -> {
            Entity e = level.getEntity(id);
            if (e instanceof FistTwin f && f.isAlive()) {
                out.add(f);
                return false;
            }
            return true;
        });
        return out;
    }

    /** 拳が倒れた時(FistTwin.die から)。2 つとも倒れたら、その夜はもう出ない。 */
    public static void onDied(ServerLevel level, UUID id) {
        if (!ALIVE.remove(id)) return;
        boolean any = false;
        for (UUID o : ALIVE) if (level.getEntity(o) instanceof FistTwin f && f.isAlive()) any = true;
        if (!any) {
            defeatedDay = level.getDayTime() / 24000L;
            ALIVE.clear();
        }
    }

    /** 拳が出る所(峡谷の真ん中から {東, 南})。川を挟んで巨人と向き合う西の岸の、巨人の正面の左右。 */
    public static final int[][] FEET = {{-6, -3}, {-6, 3}};

    /** 巨人の正面(FEET)に拳を 2 つ出す。立てなければ、p から少し離れた峡谷の底を探す。 */
    public static List<FistTwin> spawn(ServerLevel level, ServerPlayer p) {
        MysticPlaces.Place pl = place();
        if (pl == null) return List.of();
        for (int i = 0; i < 17; i++) {
            int[][] at;
            if (i == 0) at = new int[][] {{pl.x() + FEET[0][0], pl.z() + FEET[0][1]}, {pl.x() + FEET[1][0], pl.z() + FEET[1][1]}};
            else {
                double a = level.getRandom().nextDouble() * Math.PI * 2, d = SPAWN_MIN + level.getRandom().nextDouble() * (SPAWN_MAX - SPAWN_MIN);
                double cx = p.getX() + Math.cos(a) * d, cz = p.getZ() + Math.sin(a) * d;
                double sx = -Math.sin(a) * GAP / 2, sz = Math.cos(a) * GAP / 2;
                at = new int[][] {{(int) Math.floor(cx + sx), (int) Math.floor(cz + sz)}, {(int) Math.floor(cx - sx), (int) Math.floor(cz - sz)}};
            }
            boolean ok = true;
            int[] ys = new int[2];
            for (int k = 0; k < 2; k++) {
                int x = at[k][0], z = at[k][1];
                ys[k] = WorldShape.standY(x, z);
                if (!inPlace(x, z) || !WorldShape.open(x, ys[k], z) || !level.hasChunkAt(new BlockPos(x, ys[k], z))
                        || i > 0 && Math.abs(ys[k] - p.getY()) > 6) ok = false;
            }
            if (!ok) continue;
            List<FistTwin> out = new ArrayList<>();
            for (int k = 0; k < 2; k++) {
                FistTwin f = ModEntityTypes.FIST_TWIN.get().create(level);
                if (f == null) break;
                float yaw = (float) Math.toDegrees(Math.atan2(-(p.getX() - at[k][0]), p.getZ() - at[k][1]));
                f.moveTo(at[k][0] + 0.5, ys[k], at[k][1] + 0.5, yaw, 0F);
                f.finalizeSpawn(level, level.getCurrentDifficultyAt(f.blockPosition()), MobSpawnType.EVENT, null);
                f.setPartySize(Parties.sizeOf(List.of(p)));
                f.setTarget(p);
                if (!level.addFreshEntity(f)) break;
                f.onDungeonSpawn();
                ALIVE.add(f.getUUID());
                out.add(f);
            }
            return out;
        }
        return List.of();
    }

    /** 保存から読み込まれた拳: 峡谷の中なら今の拳として覚える(3 つ以上にしない)。 */
    @SubscribeEvent
    public static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() || event.getLevel().isClientSide() || !ModDimensions.isWorld(event.getLevel()) || !(event.getEntity() instanceof FistTwin f)) return;
        if (!inPlace(f.getX(), f.getZ()) || ALIVE.contains(f.getUUID())) return;
        if (ALIVE.size() >= 2) event.setCanceled(true);
        else ALIVE.add(f.getUUID());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        reset();
    }

    /** テスト用: 覚えている事を消す。 */
    public static void reset() {
        ALIVE.clear();
        defeatedDay = -1;
    }
}
