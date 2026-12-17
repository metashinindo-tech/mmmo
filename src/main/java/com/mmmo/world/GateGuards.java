package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.MobRole;
import com.mmmo.mob.MmmoMob;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * ダンジョンの入口の番(依頼者の指摘 2026-12-01「空の番人の鍵を手に入れる方法がない」と、その後の点検)。
 * 鍵は入口の近く(同じ地域・DungeonKeys.KEY_RANGE)の敵が落とすが、近くに狩場も洞窟も無いダンジョンがあった(浮き島の回廊・凍った大滝・獣の骸・千年樹の洞)。
 * その入口のまわりに番を COUNT 体置く。人が WATCH の内に来ると出て、全部倒すと RESPAWN tick 後にまた出る。番は鍵を精鋭と同じ割合(DungeonKeys.KEY_ELITE)で落とす。
 * 番の敵: 浮き島の回廊は灰都の手下(依頼者の決定: 灰都の手下はダンジョンの所に出してよい)、ほかはそのダンジョンの最初の部屋の敵(同じレベル)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class GateGuards {

    public static final String TAG = "mmmo_gate_guard";
    /** 番を置くダンジョン(入口の近くに鍵を落とす敵が居ない所。DungeonKeySourceGameTests が確かめる)。 */
    public static final List<String> GATES = List.of("sky_isles", "frozen_falls", "beast_bones", "elder_hollow");
    /** 人が来たと見る距離、番の立つ入口からの距離、また出るまで(tick)、見る間隔、番の数。 */
    public static final double WATCH = 48, AWAY = 9;
    public static final int RESPAWN = 1200, CHECK = 40, COUNT = 3;

    /** 番の敵(種類とレベル。レベル 0 = その敵の決まったレベル)。 */
    public record Kind(ResourceLocation mob, int level) {}

    private static final Map<String, Long> CLEARED = new HashMap<>();
    private static final Map<String, Integer> LAST = new HashMap<>();

    private GateGuards() {}

    public static boolean guard(MmmoMob m) {
        return m.getTags().contains(TAG);
    }

    /** 鍵の割合を決める役割(番は精鋭)。 */
    public static MobRole keyRole(MmmoMob m, MobRole role) {
        return guard(m) ? MobRole.ELITE : role;
    }

    public static BlockPos entrance(String gate) {
        return Dungeons.byId(gate).entranceTop();
    }

    /** その入口の番の敵。 */
    public static List<Kind> kinds(String gate) {
        if ("sky_isles".equals(gate)) return List.of(new Kind(Mmmo.id("ash_bone_guard"), 0), new Kind(Mmmo.id("page_scribe"), 0), new Kind(Mmmo.id("coin_bone_hound"), 0));
        List<Kind> out = new ArrayList<>();
        DungeonDef d = DungeonDef.LOADER.get(Mmmo.id(gate));
        if (d != null)
            for (DungeonDef.Stage s : d.stages())
                for (List<DungeonDef.Group> wave : s.waves())
                    for (DungeonDef.Group g : wave)
                        if (out.size() < COUNT && out.stream().noneMatch(k -> k.mob().equals(g.mob()))) out.add(new Kind(g.mob(), g.level()));
        return out;
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % CHECK != 0) return;
        for (String gate : GATES) {
            BlockPos e = entrance(gate);
            boolean near = level.players().stream().anyMatch(p -> !p.isSpectator() && p.distanceToSqr(e.getX(), e.getY(), e.getZ()) < WATCH * WATCH);
            if (!near) continue;
            int have = alive(level, gate).size();
            if (have == 0 && LAST.getOrDefault(gate, 0) > 0) CLEARED.put(gate, level.getGameTime());
            LAST.put(gate, have);
            if (have == 0 && level.getGameTime() - CLEARED.getOrDefault(gate, Long.MIN_VALUE / 2) >= RESPAWN) LAST.put(gate, spawn(level, gate).size());
        }
    }

    /** その入口の生きている番。 */
    public static List<MmmoMob> alive(ServerLevel level, String gate) {
        BlockPos e = entrance(gate);
        return level.getEntitiesOfClass(MmmoMob.class, new AABB(e).inflate(WATCH, 24, WATCH), m -> m.isAlive() && guard(m));
    }

    /** 番を出す(足りない分だけ)。出した番。 */
    public static List<MmmoMob> spawn(ServerLevel level, String gate) {
        BlockPos e = entrance(gate);
        List<Kind> kinds = kinds(gate);
        List<BlockPos> spots = spots(level, gate, e);
        List<MmmoMob> made = new ArrayList<>();
        int have = alive(level, gate).size();
        for (int i = have; i < kinds.size() && i < spots.size(); i++) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(kinds.get(i).mob());
            if (!(type.create(level) instanceof MmmoMob m)) continue;
            BlockPos at = spots.get(i);
            m.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360F, 0F);
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
            if (kinds.get(i).level() > 0) m.setMobLevel(kinds.get(i).level());
            m.addTag(TAG);
            m.setPersistenceRequired();
            if (level.addFreshEntity(m)) made.add(m);
        }
        return made;
    }

    /** 番の立つ所: 浮き島の回廊は入口の南の浜(並び)、ほかは入口のまわりの輪から、足元が固く水でない所。 */
    static List<BlockPos> spots(ServerLevel level, String gate, BlockPos e) {
        List<BlockPos> out = new ArrayList<>();
        if ("sky_isles".equals(gate)) {
            for (int i = 0; i < COUNT; i++) out.add(ground(level, e.getX() + (i - 1) * 4, (int) Math.round(e.getZ() + AWAY + (i == 1 ? 2 : 0))));
            return out;
        }
        for (int ring = 0; ring < 4 && out.size() < COUNT; ring++) {
            double r = AWAY + ring * 3;
            for (int k = 0; k < 12 && out.size() < COUNT; k++) {
                double a = (k * 30 + ring * 15) * Math.PI / 180;
                BlockPos p = ground(level, (int) Math.round(e.getX() + Math.cos(a) * r), (int) Math.round(e.getZ() + Math.sin(a) * r));
                BlockState below = level.getBlockState(p.below());
                if (below.isAir() || !below.getFluidState().isEmpty() || !level.getBlockState(p).getFluidState().isEmpty()) continue;
                if (out.stream().anyMatch(q -> q.distSqr(p) < 9)) continue;
                out.add(p);
            }
        }
        return out;
    }

    private static BlockPos ground(ServerLevel level, int x, int z) {
        int y = level.hasChunk(x >> 4, z >> 4) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) : WorldShape.height(x, z) + 1;
        if (y <= level.getMinBuildHeight() + 1) y = WorldShape.height(x, z) + 1;
        return new BlockPos(x, y, z);
    }
}
