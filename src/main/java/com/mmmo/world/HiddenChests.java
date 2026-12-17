package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.Scheduler;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.loot.GearGen;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 神秘の宝箱(依頼者の指示 2026-11-15: 地域ごとに地図に書いてない場所へ最大 4 つ、ランダムに置く。レアな物が入っている見込みが高い。
 * 数日ごとに入れ替わり、1 人 1 回ずつ開けられる)。置ける所は MysticPlaces.SPOTS。入れ替わりの番号 = ゲーム内の日 / PERIOD_DAYS。
 * 番号と地域から決まった乱数で MIN〜MAX 個を選ぶ(全員同じ)。近くに人がいる時だけ、選ばれた所に箱を置き、外れた所の箱を消す。
 * 開けると中身を直に渡し(箱は空のまま残る)、開けた記録を本人に残す。まだ開けていない箱からは光の粒が出る(本人にだけ見える)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class HiddenChests {

    public static final int PERIOD_DAYS = 3, MIN = 2, MAX = 4, STONES_MIN = 2, STONES_MAX = 4;
    public static final long DAY = 24000L;
    /** 箱を直す間隔(tick)、箱を直す距離、光の粒の見える距離。 */
    public static final int TICK = 40, NEAR = 64, GLOW = 20;

    public enum Result { OPENED, ALREADY, INACTIVE }

    private static final Map<String, BlockPos> POS = new HashMap<>();
    private static final Map<UUID, String> WHERE = new HashMap<>();

    private HiddenChests() {}

    public static long period(long dayTime) {
        return Math.floorDiv(dayTime, DAY * PERIOD_DAYS);
    }

    /** 入れ替わり period で地域 region に置く箱(MIN〜MAX 個)。 */
    public static List<MysticPlaces.Spot> active(Continent.Region region, long period) {
        List<MysticPlaces.Spot> pool = new ArrayList<>(MysticPlaces.spotsIn(region));
        if (pool.isEmpty()) return List.of();
        Random rnd = new Random(period * 0x9E3779B97F4A7C15L + region.ordinal() * 1000003L + WorldShape.SEED);
        Collections.shuffle(pool, rnd);
        int n = Math.min(pool.size(), MIN + rnd.nextInt(MAX - MIN + 1));
        return List.copyOf(pool.subList(0, n));
    }

    public static boolean isActive(MysticPlaces.Spot s, long period) {
        return active(s.place().region(), period).contains(s);
    }

    public static BlockPos pos(MysticPlaces.Spot s) {
        return POS.computeIfAbsent(s.id(), k -> new BlockPos(s.x(), MysticPlaces.chestY(s), s.z()));
    }

    @org.jetbrains.annotations.Nullable
    public static MysticPlaces.Spot spotAt(BlockPos pos) {
        MysticPlaces.Place p = MysticPlaces.at(pos.getX(), pos.getZ());
        if (p == null) return null;
        for (MysticPlaces.Spot s : MysticPlaces.SPOTS) if (s.place() == p && s.x() == pos.getX() && s.z() == pos.getZ() && pos(s).equals(pos)) return s;
        return null;
    }

    private static String key(long period, MysticPlaces.Spot s) {
        return period + ":" + s.id();
    }

    public static boolean opened(ServerPlayer p, MysticPlaces.Spot s, long period) {
        return p.getData(ModAttachments.HIDDEN_CHESTS).contains(key(period, s));
    }

    /** 箱を開ける。中身を渡して記録する。 */
    public static Result open(ServerPlayer p, MysticPlaces.Spot s, long period) {
        if (!isActive(s, period)) return Result.INACTIVE;
        if (opened(p, s, period)) {
            p.displayClientMessage(Component.translatable("mmmo.hidden.already"), true);
            return Result.ALREADY;
        }
        String prefix = period + ":";
        List<String> log = new ArrayList<>();
        for (String k : p.getData(ModAttachments.HIDDEN_CHESTS)) if (k.startsWith(prefix)) log.add(k);   // 前の入れ替わりの記録は捨てる
        log.add(key(period, s));
        p.setData(ModAttachments.HIDDEN_CHESTS, List.copyOf(log));
        RegionDef def = Regions.of(s.place().region().id);
        int level = def == null ? Progression.get(p).level() : def.levelMax();
        List<ItemStack> items = loot(Baseline.data(), level, Progression.get(p).classId(), p.getRandom());
        Component first = items.get(0).getHoverName();
        for (ItemStack it : items) com.mmmo.house.Mail.give(p, it);
        p.displayClientMessage(Component.translatable("mmmo.hidden.found", first), false);
        com.mmmo.quest.Secrets.onChest(p);   // 隠し依頼(宝探し)
        com.mmmo.craft.RecipeBooks.onChest(p, new net.minecraft.world.phys.Vec3(s.x(), 0, s.z()));   // 製作のレシピ書(箱の地域の物を必ず 1 冊)
        return Result.OPENED;
    }

    /** 中身: 装備 1(レア以上。Mythic.MYTHIC_CHEST の割合でミシック。未鑑定)と強化石。 */
    public static List<ItemStack> loot(BaselineData d, int level, String classId, RandomSource rnd) {
        ItemStack gear;
        if (rnd.nextDouble() < com.mmmo.loot.Mythic.MYTHIC_CHEST) gear = com.mmmo.loot.Mythic.create(d, classId, level, rnd);
        else gear = com.mmmo.loot.Gear.markUnidentified(GearGen.create(d, GearGen.randomItem(classId, rnd), level, rollRare(d, rnd), rnd));
        int stones = STONES_MIN + rnd.nextInt(STONES_MAX - STONES_MIN + 1);
        return List.of(gear, new ItemStack(com.mmmo.core.registry.ModItems.ENHANCE_STONE.get(), stones));
    }

    /** 落とし物の重みのうち、レア以上だけで引く。 */
    public static GearRarity rollRare(BaselineData d, RandomSource rnd) {
        BaselineData.Drops drops = d.growth().drops();
        double total = 0;
        for (GearRarity r : GearRarity.values()) if (r.ordinal() >= GearRarity.RARE.ordinal() && r != GearRarity.MYTHIC) total += drops.weight(r);
        if (total <= 0) return GearRarity.RARE;
        double x = rnd.nextDouble() * total;
        for (GearRarity r : GearRarity.values()) {
            if (r.ordinal() < GearRarity.RARE.ordinal() || r == GearRarity.MYTHIC) continue;
            x -= drops.weight(r);
            if (x < 0) return r;
        }
        return GearRarity.RARE;
    }

    private static BlockState chest(MysticPlaces.Spot s) {
        Direction[] dirs = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        return Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, dirs[Math.floorMod(s.id().hashCode(), 4)]);
    }

    /** 近くの箱を、今の入れ替わりに合わせて置く・消す。置いた・消した数。 */
    public static int settle(ServerLevel level, ServerPlayer p, long period) {
        int n = 0;
        for (MysticPlaces.Place pl : MysticPlaces.ALL) {
            if (Math.hypot(p.getX() - pl.x(), p.getZ() - pl.z()) > pl.r() + NEAR) continue;
            List<MysticPlaces.Spot> on = active(pl.region(), period);
            for (MysticPlaces.Spot s : MysticPlaces.SPOTS) {
                if (s.place() != pl) continue;
                BlockPos at = pos(s);
                if (!level.isLoaded(at)) continue;
                BlockState st = level.getBlockState(at);
                if (on.contains(s)) {
                    if (!st.is(Blocks.CHEST)) {
                        level.setBlock(at, chest(s), 3);
                        n++;
                    }
                    if (!opened(p, s, period) && p.distanceToSqr(at.getCenter()) < GLOW * GLOW)
                        level.sendParticles(p, ParticleTypes.END_ROD, false, at.getX() + 0.5, at.getY() + 1.1, at.getZ() + 0.5, 2, 0.25, 0.3, 0.25, 0.01);
                } else if (st.is(Blocks.CHEST)) {
                    level.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
                    n++;
                }
            }
        }
        return n;
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % TICK != 0) return;
        long period = period(level.getDayTime());
        for (ServerPlayer p : level.players()) {
            settle(level, p, period);
            MysticPlaces.Place here = MysticPlaces.at(p.getX(), p.getZ());
            String id = here == null ? "" : here.id();
            if (!id.equals(WHERE.getOrDefault(p.getUUID(), ""))) {
                WHERE.put(p.getUUID(), id);
                if (here != null) p.displayClientMessage(Component.translatable("mmmo.hidden.enter", Component.translatable("mmmo.hidden.place." + id)), true);
            }
        }
    }

    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!ModDimensions.isWorld(event.getLevel()) || !event.getLevel().getBlockState(event.getPos()).is(Blocks.CHEST)) return;
        MysticPlaces.Spot s = spotAt(event.getPos());
        if (s == null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!(event.getEntity() instanceof ServerPlayer p) || !(event.getLevel() instanceof ServerLevel level)) return;
        if (open(p, s, period(level.getDayTime())) != Result.OPENED) return;
        BlockPos at = event.getPos();
        level.blockEvent(at, Blocks.CHEST, 1, 1);   // 蓋を開ける
        Scheduler.later(level, 30, () -> {
            if (level.getBlockState(at).is(Blocks.CHEST)) level.blockEvent(at, Blocks.CHEST, 1, 0);
        });
    }

    /** サーバーが止まったら忘れる(シングルで別のワールドへ入り直した時に、前のワールドの状態を持ち越さない。2026-12-09 の点検)。 */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        WHERE.clear();
    }
}
