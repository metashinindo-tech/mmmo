package com.mmmo.fishing;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.world.FishPonds;
import com.mmmo.world.ModDimensions;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 主の池に主を 1 匹ずつ置く(依頼者の決定 2026-12-13: 池に 1 体いるようにする。池の外には出さない)。
 * 近くに人が居て池が動いている時だけ。最後に居たのを見てから RESPAWN 経つまでは置かない(釣り上げた直後に同じ所へ出ない)。多すぎる時は余りを消す。
 * 主は保存しない(池が止まると消え、人が来るとまた置く)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class LordFishes {

    /** 見回る間隔、人が居るとみなす距離、居なくなってから戻すまで(tick。私の判断)。 */
    public static final int EVERY = 100, RESPAWN = 1200;
    public static final double NEAR = 64;

    /** 池 → 最後に主が居たのを見た時刻。 */
    private static final Map<String, Long> LAST_SEEN = new HashMap<>();

    private LordFishes() {}

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel sl) || !sl.dimension().equals(ModDimensions.WORLD) || sl.getGameTime() % EVERY != 0) return;
        for (FishPonds.Pond p : FishPonds.ALL) ensure(sl, p, false);
    }

    /** 池の主を見回る(now = 待たずに置く)。置いた・居る主を返す。 */
    @Nullable
    public static LordFish ensure(ServerLevel sl, FishPonds.Pond p, boolean now) {
        LordFish.Kind k = LordFish.Kind.of(Fishing.key(p.region()));
        if (k == null) return null;
        int water = FishPonds.waterY(p);
        BlockPos center = new BlockPos(p.x(), water, p.z());
        if (!sl.isPositionEntityTicking(center) || sl.getNearestPlayer(p.x() + 0.5, water, p.z() + 0.5, NEAR, false) == null) return null;
        List<LordFish> in = sl.getEntitiesOfClass(LordFish.class, LordFish.pondBox(p), f -> !f.decoy() && f.kind() == k);
        LordFish keep = null;
        for (LordFish f : in) {
            if (f.held() || f.summoned()) continue;
            if (keep == null) keep = f;
            else f.discard();   // 池に 1 匹(逃げた呼ばれ魚などが残った時)
        }
        long t = sl.getGameTime();
        if (!in.isEmpty()) {
            LAST_SEEN.put(p.id(), t);
            return keep != null ? keep : in.get(0);
        }
        Long seen = LAST_SEEN.get(p.id());
        if (!now && seen != null && t - seen < RESPAWN && t >= seen) return null;
        return spawn(sl, p, k);
    }

    @Nullable
    private static LordFish spawn(ServerLevel sl, FishPonds.Pond p, LordFish.Kind k) {
        int water = FishPonds.waterY(p);
        for (int dy = 1; dy <= p.depth(); dy++) {
            Vec3 at = new Vec3(p.x() + 0.5, water + 0.9 - dy - k.height, p.z() + 0.5);
            if (!LordFish.water(sl, at) || !LordFish.water(sl, at.add(0, k.height, 0))) continue;
            LordFish f = new LordFish(ModEntityTypes.lordFish(k), sl);
            f.moveTo(at.x, at.y, at.z, sl.random.nextFloat() * 360F, 0);
            return sl.addFreshEntity(f) ? f : null;
        }
        return null;
    }
}
