package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * ダンジョンのアスレの部屋(道中。報酬は無い: 依頼者の指示 2026-11-24「アスレは道中であって報酬はいらない」)。
 * 全ダンジョンの道中に 1 つずつ、地域ごとに仕掛けを変える(依頼者の指示 2026-11-27「ダンジョンにアスレチックを入れて」→ 選択「全ダンジョンの道中に 1 つずつ」)。
 * 落ちた(足場の床より下へ)ら入口の足場へ戻す(落ちる傷は無し)。
 * 仕掛け: GUST = 突風(予兆の後、横へ押す。しゃがむと弱い)、CRUMBLE = 崩れる板(乗ると少し後に崩れ、しばらくで戻る)、
 * BOUNCE = 跳ねる茸(乗ると高く跳ね上がる)、BLINK = 明滅する足場(2 組が交互に現れて消える。消える前にひびが入る)、
 * SINK = 沈む砂の柱(乗っている間は少しずつ沈み、降りると戻る)、FLAME = 火の罠(2 組の噴き口が交互に火柱を上げる。予兆の煙の後)、
 * GHOST = 見えない足場(透明な壁。時々魂の火が上に灯って場所が分かる)、TRAP = 奈落の床(板の列が波のように順に開いて閉じる。開く前の列は赤い板)、
 * SLIP = 滑る氷(足場が青い氷。仕掛けの処理は無く、滑るのはバニラの氷)、ROCKS = 落石(天井から砂埃の予兆の後、足場の 1 つに岩が落ちて弾き飛ばす)。
 * 数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class DungeonParkour {

    /** 見た結果: なし・落ちて戻した。 */
    public static final int NONE = 0, FELL = 1;

    public enum Gimmick { NONE, GUST, CRUMBLE, BOUNCE, BLINK, SINK, FLAME, GHOST, TRAP, SLIP, ROCKS }

    /**
     * アスレ 1 つ。room = 部屋、floorY = 落ちたとみなす高さ(この 0.5 下)、start = 戻す所、yaw = 戻した時の向き、gust = 突風の吹く向き(左右)、
     * crumble = 仕掛けのブロックの場所(崩れる板・跳ねる茸・明滅の 1 組目)、blink2 = 明滅の 2 組目、crumbleBlock = そのブロック。
     */
    public record Course(String id, Supplier<DungeonLayout.Room> room, IntSupplier floorY, Supplier<BlockPos> start, float yaw, Gimmick gimmick,
            Direction gust, Supplier<List<BlockPos>> crumble, Supplier<List<BlockPos>> blink2, BlockState crumbleBlock) {
        public Course(String id, Supplier<DungeonLayout.Room> room, IntSupplier floorY, Supplier<BlockPos> start, float yaw, Gimmick gimmick,
                Direction gust, Supplier<List<BlockPos>> crumble, BlockState crumbleBlock) {
            this(id, room, floorY, start, yaw, gimmick, gust, crumble, List::of, crumbleBlock);
        }
    }

    public static final List<Course> COURSES = List.of(
            // 古の風穴(リーフェ): 突風。進むのは北、風は東西
            new Course("gale_cave", () -> DungeonLayout.PLAN.room("parkour"), () -> DungeonLayout.FLOOR_Y, DungeonLayout::parkourStart, 180F, Gimmick.GUST,
                    Direction.EAST, List::of, Blocks.AIR.defaultBlockState()),
            // ゴブリンの地下砦(リーフェ): 崩れる板。進むのは西
            new Course("goblin_fort", () -> GoblinFortLayout.PLAN.room("parkour"), GoblinFortLayout::floorY, GoblinFortLayout::parkourStart, 90F, Gimmick.CRUMBLE,
                    Direction.NORTH, GoblinFortLayout::crumbleBlocks, Blocks.SPRUCE_PLANKS.defaultBlockState()),
            // 泉の底の根の洞(エルダ): 淵の跳ねる茸。進むのは南
            new Course("root_hollow", () -> RootHollowLayout.PLAN.room("parkour"), () -> RootHollowLayout.FLOOR_Y, RootHollowLayout::parkourStart, 0F, Gimmick.BOUNCE,
                    Direction.EAST, RootHollowLayout::pads, Blocks.RED_MUSHROOM_BLOCK.defaultBlockState()),
            // 森に呑まれた神殿(エルダ): 明滅する古い足場。進むのは北
            new Course("overgrown_temple", () -> TempleLayout.PLAN.room("parkour"), TempleLayout::floorY, TempleLayout::parkourStart, 180F, Gimmick.BLINK,
                    Direction.EAST, () -> TempleLayout.blinkBlocks(0), () -> TempleLayout.blinkBlocks(1), Blocks.CHISELED_STONE_BRICKS.defaultBlockState()),
            // 願いの祭殿(カルム): 沈む砂の柱。進むのは北
            new Course("wish_shrine", () -> WishShrineLayout.PLAN.room("parkour"), () -> WishShrineLayout.FLOOR, WishShrineLayout::parkourStart, 180F, Gimmick.SINK,
                    Direction.EAST, WishShrineLayout::pillars, Blocks.SAND.defaultBlockState()),
            // 盗賊の砦(カルム): 台地の裂け目の火の罠。進むのは北
            new Course("bandit_fort", () -> BanditFortLayout.PLAN.room("parkour"), BanditFortLayout::floorY, BanditFortLayout::parkourStart, 180F, Gimmick.FLAME,
                    Direction.EAST, () -> BanditFortLayout.jets(0), () -> BanditFortLayout.jets(1), Blocks.AIR.defaultBlockState()),
            // 死者の都(ノクト): 見えない足場。進むのは北
            new Course("dead_city", () -> DeadCityLayout.PLAN.room("parkour"), DeadCityLayout::floorY, DeadCityLayout::parkourStart, 180F, Gimmick.GHOST,
                    Direction.EAST, DeadCityLayout::ghosts, Blocks.BARRIER.defaultBlockState()),
            // 操り人形の館(ノクト): 奈落の床。進むのは東
            new Course("puppet_manor", () -> PuppetManorLayout.PLAN.room("parkour"), PuppetManorLayout::floorY, PuppetManorLayout::parkourStart, -90F, Gimmick.TRAP,
                    Direction.NORTH, PuppetManorLayout::trapTiles, Blocks.SPRUCE_PLANKS.defaultBlockState()),
            // 氷の砦(グラシエ): 滑る氷。進むのは北
            new Course("ice_fortress", () -> FortressLayout.PLAN.room("parkour"), () -> FortressLayout.F, FortressLayout::parkourStart, 180F, Gimmick.SLIP,
                    Direction.EAST, FortressLayout::iceSteps, Blocks.BLUE_ICE.defaultBlockState()),
            // 坑の町の奥の廃坑(グラシエ): 落石。進むのは南
            new Course("bergholm_mine", () -> OldMineLayout.PLAN.room("parkour"), () -> OldMineLayout.FLOOR_Y, OldMineLayout::parkourStart, 0F, Gimmick.ROCKS,
                    Direction.EAST, OldMineLayout::rockTargets, Blocks.SPRUCE_PLANKS.defaultBlockState()));

    /** 突風: 周期・予兆の長さ・吹く長さ(tick)、1 tick に足す速さ、しゃがんだ時の割合。 */
    public static final int GUST_PERIOD = 120, GUST_WARN = 30, GUST_BLOW = 14;
    public static final double GUST_PUSH = 0.05, GUST_CROUCH = 0.35;
    /** 崩れる板: 乗ってから崩れるまで・崩れてから戻るまで(tick)。 */
    public static final int CRUMBLE_DELAY = 14, CRUMBLE_BACK = 100;
    /** 跳ねる茸: 上への速さ・前への速さ。 */
    public static final double BOUNCE_UP = 0.95, BOUNCE_FWD = 0.35;
    /** 明滅: 周期(1 組が出ている長さはこの半分)・消える前にひびが入る長さ(tick)。 */
    public static final int BLINK_PERIOD = 80, BLINK_WARN = 14;
    /** 沈む柱: 乗っている間に 1 段沈む間隔・降りてから 1 段戻る間隔(tick)・沈む深さの限り。 */
    public static final int SINK_EVERY = 10, RISE_EVERY = 12, SINK_MAX = 4;
    /** 火の罠: 周期(2 組目は半分ずらす)・予兆の長さ・火の長さ(tick)、火柱の高さ(噴き口から)、燃える長さ(tick)・傷。 */
    public static final int FLAME_PERIOD = 60, FLAME_WARN = 15, FLAME_FIRE = 18, FLAME_HEIGHT = 12, FLAME_BURN = 60;
    public static final float FLAME_DAMAGE = 3F;

    /** 見えない足場: 魂の火が灯る周期・灯る長さ(tick)。 */
    public static final int GHOST_PERIOD = 50, GHOST_SHOW = 18;
    /** 奈落の床: 波が 1 列進む間(tick)・波の周期(列)・開いている列の数。 */
    public static final int TRAP_STEP = 5, TRAP_CYCLE = 10, TRAP_OPEN = 4;

    /** 落石: 1 つの岩の周期・予兆の長さ(tick)・傷・弾く強さ・当たる横の距離。 */
    public static final int ROCK_EVERY = 30, ROCK_WARN = 20;
    public static final float ROCK_DAMAGE = 4F;
    public static final double ROCK_PUSH = 0.6, ROCK_REACH = 1.4;

    /** 沈む柱の今(上面の元の場所 → {沈んだ深さ, 最後に動いた時刻})。 */
    private static final Map<BlockPos, long[]> SINKING = new HashMap<>();

    /** 崩れる板の今(場所 → {崩れる時刻, 戻る時刻(崩れる前は 0)})。 */
    private static final Map<BlockPos, long[]> CRUMBLING = new HashMap<>();

    private DungeonParkour() {}

    @Nullable
    public static Course at(int x, int z) {
        for (Course c : COURSES) {
            DungeonLayout.Room r = c.room().get();
            if (r != null && r.contains(x, z)) return c;
        }
        return null;
    }

    @Nullable
    public static Course course(String id) {
        for (Course c : COURSES) if (c.id().equals(id)) return c;
        return null;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.level().dimension() != ModDimensions.WORLD || p.isSpectator()) return;
        if (p.tickCount % 4 == 0) check(p);
        step(p);
    }

    /** 落ちたかを見る(試験からも呼ぶ)。 */
    public static int check(ServerPlayer p) {
        Course c = at(p.getBlockX(), p.getBlockZ());
        if (c == null || p.isSpectator()) return NONE;
        if (p.getY() >= c.floorY().getAsInt() - 0.5) return NONE;
        BlockPos s = c.start().get();
        p.teleportTo(p.serverLevel(), s.getX() + 0.5, s.getY(), s.getZ() + 0.5, c.yaw(), 0F);
        p.fallDistance = 0;
        p.displayClientMessage(Component.translatable("mmmo.parkour.fell"), true);
        return FELL;
    }

    /** 崩れる板に乗ったら、少し後に崩れる予約(試験からも呼ぶ)。乗った板の場所を返す(無ければ null)。 */
    @Nullable
    public static BlockPos step(ServerPlayer p) {
        if (!p.onGround()) return null;
        Course c = at(p.getBlockX(), p.getBlockZ());
        if (c == null) return null;
        BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ());
        if (c.gimmick() == Gimmick.BOUNCE) return bounce(p, c, under);
        if (c.gimmick() != Gimmick.CRUMBLE) return null;
        if (!c.crumble().get().contains(under) || CRUMBLING.containsKey(under)) return null;
        ServerLevel level = p.serverLevel();
        if (!level.getBlockState(under).is(c.crumbleBlock().getBlock())) return null;
        CRUMBLING.put(under.immutable(), new long[] {level.getGameTime() + CRUMBLE_DELAY, 0});
        level.playSound(null, under, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.8F, 0.6F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, c.crumbleBlock()), under.getX() + 0.5, under.getY() + 1.0, under.getZ() + 0.5, 6, 0.3, 0.05, 0.3, 0.02);
        return under.immutable();
    }

    /** 跳ねる茸に乗ったら、上と見ている向きへ跳ね上げる。 */
    @Nullable
    private static BlockPos bounce(ServerPlayer p, Course c, BlockPos under) {
        if (!c.crumble().get().contains(under)) return null;
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        flat = flat.lengthSqr() < 1e-6 ? Vec3.ZERO : flat.normalize().scale(BOUNCE_FWD);
        p.setDeltaMovement(flat.x, BOUNCE_UP, flat.z);
        p.hurtMarked = true;
        p.fallDistance = 0;
        ServerLevel level = p.serverLevel();
        level.playSound(null, under, SoundEvents.SLIME_JUMP, SoundSource.BLOCKS, 1F, 0.8F);
        level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, under.getX() + 0.5, under.getY() + 1.1, under.getZ() + 0.5, 12, 0.4, 0.1, 0.4, 0.02);
        return under.immutable();
    }

    /** 明滅の今: 組 g(0・1)が出ているか。 */
    public static boolean blinkShown(int g, long now) {
        return (now % BLINK_PERIOD < BLINK_PERIOD / 2) == (g == 0);
    }

    /** 明滅の今: 組 g が消える前のひびの間か。 */
    public static boolean blinkWarn(int g, long now) {
        if (!blinkShown(g, now)) return false;
        long t = now % BLINK_PERIOD, left = (g == 0 ? BLINK_PERIOD / 2 : BLINK_PERIOD) - t;
        return left <= BLINK_WARN;
    }

    /** 明滅の足場を今の時刻に合わせる(変わる tick だけ置き換える。試験からも呼ぶ)。 */
    public static void tickBlink(ServerLevel level, Course c, long now) {
        long t = now % BLINK_PERIOD;
        boolean edge = t == 0 || t == BLINK_PERIOD / 2 || t == BLINK_PERIOD / 2 - BLINK_WARN || t == BLINK_PERIOD - BLINK_WARN || now % 100 == 0;
        if (!edge) return;
        for (int g = 0; g < 2; g++) {
            BlockState want = !blinkShown(g, now) ? Blocks.AIR.defaultBlockState() : blinkWarn(g, now) ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : c.crumbleBlock();
            for (BlockPos pos : (g == 0 ? c.crumble() : c.blink2()).get()) {
                if (!level.isLoaded(pos) || level.getBlockState(pos) == want) continue;
                level.setBlock(pos, want, Block.UPDATE_CLIENTS);
                if (want.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, c.crumbleBlock()), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.02);
                else if (!blinkWarn(g, now)) level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 3, 0.3, 0.1, 0.3, 0.02);
            }
            BlockPos first = (g == 0 ? c.crumble() : c.blink2()).get().isEmpty() ? null : (g == 0 ? c.crumble() : c.blink2()).get().get(0);
            if (first != null && level.isLoaded(first) && (t == 0 || t == BLINK_PERIOD / 2))
                level.playSound(null, first, want.isAir() ? SoundEvents.STONE_BREAK : SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.7F, 0.8F);
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level)) return;
        long now = level.getGameTime();
        tickCrumble(level, now);
        for (Course c : COURSES) {
            if (c.gimmick() == Gimmick.GUST) gust(level, c, now);
            if (c.gimmick() == Gimmick.CRUMBLE && now % 100 == 0) restoreAll(level, c);
            if (c.gimmick() == Gimmick.BLINK) tickBlink(level, c, now);
            if (c.gimmick() == Gimmick.SINK) tickSink(level, c, now);
            if (c.gimmick() == Gimmick.FLAME) tickFlame(level, c, now);
            if (c.gimmick() == Gimmick.GHOST) tickGhost(level, c, now);
            if (c.gimmick() == Gimmick.TRAP) tickTrap(level, c, now);
            if (c.gimmick() == Gimmick.ROCKS) tickRocks(level, c, now);
        }
    }

    /** 崩れる板の進み: 予約の時刻で崩し、戻る時刻で戻す。 */
    public static void tickCrumble(ServerLevel level, long now) {
        if (CRUMBLING.isEmpty()) return;
        List<BlockPos> done = new ArrayList<>();
        for (Map.Entry<BlockPos, long[]> e : CRUMBLING.entrySet()) {
            BlockPos pos = e.getKey();
            long[] t = e.getValue();
            if (!level.isLoaded(pos)) continue;
            Course c = at(pos.getX(), pos.getZ());
            if (c == null) {
                done.add(pos);
                continue;
            }
            if (t[1] == 0) {
                if (now < t[0]) {
                    // 崩れる前の軋み(木屑)
                    if ((t[0] - now) % 4 == 0)
                        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, c.crumbleBlock()), pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, 3, 0.3, 0.05, 0.3, 0.02);
                    continue;
                }
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, c.crumbleBlock()), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 20, 0.35, 0.3, 0.35, 0.05);
                level.playSound(null, pos, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 1F, 0.7F);
                t[1] = now + CRUMBLE_BACK;
            } else if (now >= t[1]) {
                if (level.getBlockState(pos).isAir()) level.setBlock(pos, c.crumbleBlock(), Block.UPDATE_CLIENTS);
                level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6F, 1.0F);
                done.add(pos);
            }
        }
        for (BlockPos pos : done) CRUMBLING.remove(pos);
    }

    /** 崩れたまま残った板を戻す(止めて入り直した時など。予約の無い所だけ)。 */
    private static void restoreAll(ServerLevel level, Course c) {
        for (BlockPos pos : c.crumble().get())
            if (!CRUMBLING.containsKey(pos) && level.isLoaded(pos) && level.getBlockState(pos).isAir()) level.setBlock(pos, c.crumbleBlock(), Block.UPDATE_CLIENTS);
    }

    /** 突風の今: 0 = 静か、1 = 予兆、2 = 吹いている。 */
    public static int gustPhase(long now) {
        long t = now % GUST_PERIOD;
        return t < GUST_WARN ? 1 : t < GUST_WARN + GUST_BLOW ? 2 : 0;
    }

    /** 突風の向き(周期ごとに左右が入れ替わる)。 */
    public static Direction gustDir(Course c, long now) {
        return (now / GUST_PERIOD) % 2 == 0 ? c.gust() : c.gust().getOpposite();
    }

    /** 突風で 1 tick に足す速さ(しゃがむと弱い)。 */
    public static Vec3 gustPush(Course c, long now, boolean crouch) {
        Direction d = gustDir(c, now);
        double s = GUST_PUSH * (crouch ? GUST_CROUCH : 1);
        return new Vec3(d.getStepX() * s, 0, d.getStepZ() * s);
    }

    private static void gust(ServerLevel level, Course c, long now) {
        DungeonLayout.Room r = c.room().get();
        if (r == null) return;
        List<ServerPlayer> in = new ArrayList<>();
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && r.contains(p.getBlockX(), p.getBlockZ())) in.add(p);
        if (in.isEmpty()) return;
        int phase = gustPhase(now);
        long t = now % GUST_PERIOD;
        Direction d = gustDir(c, now);
        double y = c.floorY().getAsInt() + 2;
        // 風上の壁(吹いてくる側)
        double wx = r.x() - d.getStepX() * (r.hw() - 0.5), wz = r.z() - d.getStepZ() * (r.hd() - 0.5);
        if (phase == 1) {
            if (t == 0) level.playSound(null, BlockPos.containing(wx, y, wz), SoundEvents.BREEZE_INHALE, SoundSource.BLOCKS, 1.4F, 0.6F);
            if (t % 3 == 0)
                level.sendParticles(ParticleTypes.CLOUD, wx, y, wz, 6, d.getAxis() == Direction.Axis.X ? 0.2 : r.hw() * 0.6, 1.5, d.getAxis() == Direction.Axis.Z ? 0.2 : r.hd() * 0.6, 0.01);
            return;
        }
        if (phase != 2) return;
        if (t == GUST_WARN) level.playSound(null, BlockPos.containing(r.x(), y, r.z()), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.BLOCKS, 1.4F, 0.7F);
        for (int k = 0; k < 4; k++) {
            double px = r.x() + (level.random.nextDouble() * 2 - 1) * r.hw(), pz = r.z() + (level.random.nextDouble() * 2 - 1) * r.hd();
            level.sendParticles(ParticleTypes.CLOUD, px, y + level.random.nextDouble() * 3 - 1, pz, 0, d.getStepX(), 0, d.getStepZ(), 0.6);
        }
        for (ServerPlayer p : in) {
            p.push(gustPush(c, now, p.isCrouching()));
            p.hurtMarked = true;
        }
    }

    /** 柱の今の上面の深さ(上面の元の場所から、砂のある所を探す。無ければ 0)。 */
    private static int depthOf(ServerLevel level, BlockPos top, BlockState sand) {
        for (int d = 0; d <= SINK_MAX; d++) if (level.getBlockState(top.below(d)).is(sand.getBlock())) return d;
        return 0;
    }

    /** 沈む柱の進み: 乗っている柱は SINK_EVERY ごとに 1 段沈み、空いた柱は RISE_EVERY ごとに 1 段戻る(試験からも呼ぶ)。 */
    public static void tickSink(ServerLevel level, Course c, long now) {
        tickSink(level, c, now, level.players());
    }

    public static void tickSink(ServerLevel level, Course c, long now, List<? extends ServerPlayer> players) {
        DungeonLayout.Room r = c.room().get();
        if (r == null) return;
        List<ServerPlayer> in = new ArrayList<>();
        for (ServerPlayer p : players) if (!p.isSpectator() && r.contains(p.getBlockX(), p.getBlockZ())) in.add(p);
        if (in.isEmpty() && SINKING.isEmpty()) return;
        BlockState sand = c.crumbleBlock();
        for (BlockPos top : c.crumble().get()) {
            if (!level.isLoaded(top)) continue;
            long[] st = SINKING.computeIfAbsent(top, k -> new long[] {depthOf(level, k, sand), now});
            BlockPos cur = top.below((int) st[0]);
            boolean on = false;
            for (ServerPlayer p : in) if (p.onGround() && BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ()).equals(cur)) on = true;
            if (on && st[0] < SINK_MAX && now - st[1] >= SINK_EVERY) {
                level.setBlock(cur, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(cur.below(), sand, Block.UPDATE_CLIENTS);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, sand), cur.getX() + 0.5, cur.getY() + 0.6, cur.getZ() + 0.5, 10, 0.4, 0.1, 0.4, 0.02);
                level.playSound(null, cur, SoundEvents.SAND_BREAK, SoundSource.BLOCKS, 0.9F, 0.7F);
                st[0]++;
                st[1] = now;
            } else if (on) {
                if ((now - st[1]) % 4 == 0) level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, sand), cur.getX() + 0.5, cur.getY() + 1.0, cur.getZ() + 0.5, 3, 0.3, 0, 0.3, 0);
            } else if (st[0] > 0 && now - st[1] >= RISE_EVERY) {
                BlockPos up = cur.above();
                boolean blocked = false;
                for (ServerPlayer p : in) if (p.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(up))) blocked = true;
                if (!blocked) {
                    level.setBlock(cur, Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    level.setBlock(up, sand, Block.UPDATE_CLIENTS);
                    st[0]--;
                    st[1] = now;
                }
            } else if (!on && st[0] == 0) st[1] = now;
        }
    }

    /** 火の罠の今: 組 g が 0 = 静か・1 = 予兆・2 = 火。 */
    public static int flamePhase(int g, long now) {
        long t = Math.floorMod(now + (g == 0 ? 0 : FLAME_PERIOD / 2), FLAME_PERIOD);
        return t < FLAME_WARN ? 1 : t < FLAME_WARN + FLAME_FIRE ? 2 : 0;
    }

    /** 火の罠の 1 tick(試験からも呼ぶ): 予兆は噴き口の煙、火は火柱と、その列に居る人を燃やして打ち上げる。燃やした人の数を返す。 */
    public static int tickFlame(ServerLevel level, Course c, long now) {
        return tickFlame(level, c, now, level.players());
    }

    public static int tickFlame(ServerLevel level, Course c, long now, List<? extends ServerPlayer> players) {
        DungeonLayout.Room r = c.room().get();
        if (r == null) return 0;
        List<ServerPlayer> in = new ArrayList<>();
        for (ServerPlayer p : players) if (!p.isSpectator() && r.contains(p.getBlockX(), p.getBlockZ())) in.add(p);
        if (in.isEmpty()) return 0;
        int burned = 0;
        for (int g = 0; g < 2; g++) {
            int phase = flamePhase(g, now);
            if (phase == 0) continue;
            for (BlockPos jet : (g == 0 ? c.crumble() : c.blink2()).get()) {
                double x = jet.getX() + 0.5, z = jet.getZ() + 0.5;
                if (phase == 1) {
                    if (now % 3 == 0) level.sendParticles(ParticleTypes.LARGE_SMOKE, x, jet.getY() + 1.2, z, 2, 0.2, 0.2, 0.2, 0.01);
                    if (Math.floorMod(now + (g == 0 ? 0 : FLAME_PERIOD / 2), FLAME_PERIOD) == 0) level.playSound(null, jet, SoundEvents.BLAZE_SHOOT, SoundSource.BLOCKS, 0.6F, 0.6F);
                    continue;
                }
                for (int k = 0; k < 3; k++)
                    level.sendParticles(ParticleTypes.FLAME, x, jet.getY() + 1 + level.random.nextDouble() * FLAME_HEIGHT, z, 1, 0.25, 0.3, 0.25, 0.02);
                if (now % 6 == 0) level.playSound(null, jet, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.5F, 0.8F);
                for (ServerPlayer p : in) {
                    if (p.getBlockX() != jet.getX() || p.getBlockZ() != jet.getZ() || p.getY() > jet.getY() + FLAME_HEIGHT || p.isOnFire()) continue;
                    p.igniteForTicks(FLAME_BURN);
                    com.mmmo.combat.EnvHurt.own(p, level.damageSources().inFire(), FLAME_DAMAGE);
                    p.setDeltaMovement(p.getDeltaMovement().x * 0.3, 0.5, p.getDeltaMovement().z * 0.3);
                    p.hurtMarked = true;
                    burned++;
                }
            }
        }
        return burned;
    }

    /** 見えない足場の進み: 周期の初めの GHOST_SHOW の間だけ、足場の上に魂の火が灯る。乗っている足場の下にも灯る。 */
    public static void tickGhost(ServerLevel level, Course c, long now) {
        DungeonLayout.Room r = c.room().get();
        if (r == null) return;
        List<ServerPlayer> in = new ArrayList<>();
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && r.contains(p.getBlockX(), p.getBlockZ())) in.add(p);
        if (in.isEmpty()) return;
        boolean show = now % GHOST_PERIOD < GHOST_SHOW;
        for (BlockPos g : c.crumble().get()) {
            if (show && now % 3 == 0) level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, g.getX() + 0.5, g.getY() + 1.05, g.getZ() + 0.5, 2, 0.3, 0.02, 0.3, 0.0);
            if (now % GHOST_PERIOD == 0) level.playSound(null, g, SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, 0.6F, 0.9F);
            for (ServerPlayer p : in)
                if (p.onGround() && now % 4 == 0 && BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ()).equals(g))
                    level.sendParticles(ParticleTypes.SOUL, g.getX() + 0.5, g.getY() + 1.0, g.getZ() + 0.5, 2, 0.3, 0.02, 0.3, 0.01);
        }
    }

    /** 落石の的(今の周期に落ちる足場)。周期ごとに決まった乱れ方で選ぶ。 */
    public static BlockPos rockTarget(Course c, long now) {
        List<BlockPos> t = c.crumble().get();
        long cycle = Math.floorDiv(now, ROCK_EVERY);
        int i = (int) Math.floorMod((cycle * 0x9E3779B97F4A7C15L) >>> 33, (long) t.size());
        return t.get(i);
    }

    public static int tickRocks(ServerLevel level, Course c, long now) {
        return tickRocks(level, c, now, level.players());
    }

    /** 落石の進み: 周期の初めから ROCK_WARN の間は天井から砂埃(終わり際は落ちる岩の欠片)、ROCK_WARN で岩が落ちて足場の上の人を弾く。当たった数を返す。 */
    public static int tickRocks(ServerLevel level, Course c, long now, List<? extends ServerPlayer> players) {
        DungeonLayout.Room r = c.room().get();
        if (r == null) return 0;
        List<ServerPlayer> in = new ArrayList<>();
        for (ServerPlayer p : players) if (!p.isSpectator() && r.contains(p.getBlockX(), p.getBlockZ())) in.add(p);
        if (in.isEmpty()) return 0;
        BlockPos t = rockTarget(c, now);
        long k = Math.floorMod(now, ROCK_EVERY);
        double x = t.getX() + 0.5, z = t.getZ() + 0.5, top = t.getY() + 1.0, ceil = t.getY() + 7.0;
        BlockParticleOption rock = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLED_DEEPSLATE.defaultBlockState());
        if (k < ROCK_WARN) {
            if (k % 3 == 0) level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.GRAVEL.defaultBlockState()), x, ceil, z, 4, 0.5, 0.1, 0.5, 0.0);
            if (k == 0) level.playSound(null, t.above(6), SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 0.8F, 0.6F);
            if (k >= ROCK_WARN - 6) level.sendParticles(rock, x, ceil - (k - (ROCK_WARN - 6)) * 1.0, z, 6, 0.3, 0.3, 0.3, 0.0);
            return 0;
        }
        if (k != ROCK_WARN) return 0;
        level.sendParticles(rock, x, top + 0.2, z, 30, 0.6, 0.3, 0.6, 0.1);
        level.sendParticles(ParticleTypes.POOF, x, top + 0.3, z, 6, 0.5, 0.2, 0.5, 0.02);
        level.playSound(null, t.above(), SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.2F, 0.5F);
        level.playSound(null, t.above(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 0.4F, 1.4F);
        int hits = 0;
        for (ServerPlayer p : in) {
            double dx = p.getX() - x, dz = p.getZ() - z;
            if (Math.hypot(dx, dz) > ROCK_REACH || p.getY() < top - 0.5 || p.getY() > top + 4) continue;
            Vec3 away = Math.hypot(dx, dz) < 0.05 ? new Vec3(1, 0, 0) : new Vec3(dx, 0, dz).normalize();
            p.hurt(level.damageSources().generic(), ROCK_DAMAGE);
            p.setDeltaMovement(away.x * ROCK_PUSH, 0.3, away.z * ROCK_PUSH);
            p.hurtMarked = true;
            hits++;
        }
        return hits;
    }

    /** 奈落の床の列 a が今開いているか。 */
    public static boolean trapOpen(int a, long now) {
        return Math.floorMod(now / TRAP_STEP - a, TRAP_CYCLE) < TRAP_OPEN;
    }

    /** 奈落の床の列 a が次に開く(赤い板)か。 */
    public static boolean trapWarn(int a, long now) {
        return Math.floorMod(now / TRAP_STEP - a, TRAP_CYCLE) == TRAP_CYCLE - 1;
    }

    /** 奈落の床の進み: 列ごとに板・赤い板・空気へ置き換える(変わった所だけ。試験からも呼ぶ)。 */
    public static void tickTrap(ServerLevel level, Course c, long now) {
        tickTrap(level, c, now, level.players());
    }

    public static void tickTrap(ServerLevel level, Course c, long now, List<? extends ServerPlayer> players) {
        DungeonLayout.Room r = c.room().get();
        if (r == null) return;
        boolean any = false;
        for (ServerPlayer p : players) if (!p.isSpectator() && r.contains(p.getBlockX(), p.getBlockZ())) any = true;
        if (!any && now % 100 != 0) return;
        BlockState warn = Blocks.CRIMSON_PLANKS.defaultBlockState();
        for (BlockPos pos : c.crumble().get()) {
            if (!level.isLoaded(pos)) continue;
            int a = PuppetManorLayout.pkA(pos.getX());
            BlockState want = !any ? c.crumbleBlock() : trapOpen(a, now) ? Blocks.AIR.defaultBlockState() : trapWarn(a, now) ? warn : c.crumbleBlock();
            BlockState cur = level.getBlockState(pos);
            if (cur == want) continue;
            level.setBlock(pos, want, Block.UPDATE_CLIENTS);
            if (want.isAir() && pos.getZ() == r.z())
                level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.7F, 0.7F);
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        CRUMBLING.clear();
        SINKING.clear();
    }
}
