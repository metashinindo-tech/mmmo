package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.economy.Money;
import com.mmmo.guild.EscortEntity;
import com.mmmo.guild.Escorts;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.kinds.AltarBoss;
import com.mmmo.party.Parties;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.SceneViewPayload;
import com.mmmo.quest.Scenes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 「燃える前の都」(依頼者の選択 2026-12-24「1 は A」): 廃都ヴェルの広場の鐘を鳴らすと、都が滅んだ夜の記憶へ入る(別の次元。今の廃都は静かなまま)。
 * 出来事 6 つのうち 3 つがくじで順に起き、最後に広場へ主が出る。何度でも。出来事は、しくじっても先へ進む(評価と報酬が下がるだけ)。
 * 倒れた人は鐘の所で目を覚まし、もう一度鳴らせば同じ記憶へ戻れる。誰も居なくなると終わる。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Memory {

    /** 入れるレベル・人数・敵のレベルの幅。 */
    public static final int MIN_LEVEL = 50, MAX_PLAYERS = 6, LEVEL_CAP = 60, TILES = 16;
    public static final int STEPS = 3, LAST = STEPS + 1;
    /** 進める間・始まりの間・出来事の間・勝った後に居られる間・誰も居ない時に終わるまで(tick)。 */
    public static final int STEP = 5, INTRO = 120, REST = 120, LEAVE = 300, EMPTY = 200;
    /** 鐘の近くの人(一緒に入る)。 */
    public static final double GATHER = 12;
    /** 出来事ごとの数: 避難の人数・門を守る秒・火と鐘と本の時間(秒)・隊長の時間。 */
    public static final int CITIZENS = 3, GATE_SECONDS = 50, FIRE_LIMIT = 80, BELL_LIMIT = 150, BOOK_LIMIT = 42, CAPTAIN_LIMIT = 130, WAVE = 14;
    public static final double TOUCH = 2.8, GATE_R = 11, BOOK_R = 4.5, HAVEN_R = 7, AMBUSH = 13;
    public static final int HOLD = 20;
    /** 記憶の中の鐘(u, v)。 */
    public static final int[] EXIT = {5, -5};
    /** 報酬: 次のレベルまでの経験値に対する割合(評価 0 と、星 1 つごと)、ヴェルの割合。主を倒した経験値は別に入る。 */
    public static final double EXP = 0.10, EXP_STAR = 0.08, VEL = 0.25, VEL_STAR = 0.15;
    /** 主を早く倒した星の時間(tick)。 */
    public static final int FAST = 3000;

    /** 出来事。 */
    public enum Scene {
        FLEE, GATE, FIRES, BOOKS, BELLS, CAPTAINS;

        public String key() {
            return "mmmo.memory." + name().toLowerCase(java.util.Locale.ROOT);
        }

        int need() {
            return switch (this) {
                case FLEE -> CITIZENS;
                case GATE -> GATE_SECONDS;
                case FIRES -> MemoryCity.FIRES.size();
                case BOOKS -> MemoryCity.BOOKS.size() - 1;
                case BELLS -> MemoryCity.BELLS.size();
                case CAPTAINS -> MemoryCity.CAPTAINS.size();
            };
        }

        int limit() {
            return switch (this) {
                case FIRES -> FIRE_LIMIT;
                case BELLS -> BELL_LIMIT;
                case BOOKS -> BOOK_LIMIT;
                case CAPTAINS -> CAPTAIN_LIMIT;
                default -> 0;
            } * 20;
        }
    }

    private static final List<Supplier<? extends EntityType<? extends MmmoMob>>> FOES = List.of(ModEntityTypes.ASH_BONE_GUARD, ModEntityTypes.COIN_BONE_HOUND, ModEntityTypes.PAGE_SCRIBE, ModEntityTypes.DUST_WRAITH);
    private static final List<Supplier<? extends EntityType<? extends AltarBoss>>> BOSSES = List.of(ModEntityTypes.ASH_LANCER, ModEntityTypes.ASH_PHOENIX);

    /** 1 組の記憶。 */
    public static final class Run {
        public final int tile, level;
        public final List<Scene> scenes;
        public final Set<UUID> roster = new HashSet<>(), fallen = new HashSet<>();
        public final List<MmmoMob> mobs = new ArrayList<>(), captains = new ArrayList<>();
        public final List<LivingEntity> wards = new ArrayList<>();
        final Set<Integer> done = new HashSet<>(), sprung = new HashSet<>();
        public int step, stars, have, work, empty;
        public long stateAt, until, lastWave;
        public boolean on, over;
        public AltarBoss boss;
        MemoryStatePayload sent;
        SceneViewPayload view;
        final Set<UUID> told = new HashSet<>();

        Run(int tile, int level, List<Scene> scenes, long now) {
            this.tile = tile;
            this.level = level;
            this.scenes = scenes;
            this.stateAt = now;
        }

        @Nullable
        public Scene scene() {
            return step >= 1 && step <= STEPS ? scenes.get(step - 1) : null;
        }

        BlockPos at(int[] uv) {
            return MemoryCity.at(tile, uv);
        }

        int alive() {
            mobs.removeIf(m -> !m.isAlive() || m.isRemoved());
            return mobs.size();
        }

        void clear() {
            for (MmmoMob m : mobs) if (m.isAlive()) m.discard();
            mobs.clear();
            captains.clear();
            for (LivingEntity w : wards) w.discard();
            wards.clear();
        }
    }

    private static final Map<Integer, Run> RUNS = new TreeMap<>();

    private Memory() {}

    // ---- 鐘

    /** 鐘(廃都の広場の北東。転移地点と水盤をよける)と、鐘の前の立つ所。 */
    public static BlockPos bell() {
        return new BlockPos(AshCapitalLayout.CX + 5, AshCapitalLayout.G + 2, AshCapitalLayout.CZ - 5);
    }

    public static Vec3 bellSpot() {
        BlockPos b = bell();
        return new Vec3(b.getX() - 0.5, b.getY() - 1, b.getZ() + 2.5);
    }

    @SubscribeEvent
    public static void onBell(PlayerInteractEvent.RightClickBlock event) {
        boolean out = ModDimensions.isMemory(event.getLevel()) && event.getLevel().getBlockState(event.getPos()).is(Blocks.BELL);
        if (!out && (!ModDimensions.isWorld(event.getLevel()) || !event.getPos().equals(bell()))) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (out) {   // 記憶の中の鐘: 途中で帰る(名簿には残るので、終わるまではもう一度入れる)
            if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer p) home(p);
            return;
        }
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer p) ring(p);
    }

    /** 鐘を置く(無い時)・近くに来た人へ知らせる。 */
    @SubscribeEvent
    public static void onWorldTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % 60 != 0) return;
        BlockPos b = bell();
        if (!level.hasChunkAt(b)) return;
        place(level, b);
        for (ServerPlayer p : level.players()) if (p.position().distanceToSqr(Vec3.atCenterOf(b)) < 36) p.displayClientMessage(Component.translatable("mmmo.memory.hint", MIN_LEVEL), true);
    }

    private static void place(ServerLevel level, BlockPos b) {
        if (level.getBlockState(b).is(Blocks.BELL) && level.getChunkAt(b).getBlockEntity(b, LevelChunk.EntityCreationType.CHECK) != null && level.getBlockState(b.below()).is(Blocks.CHISELED_POLISHED_BLACKSTONE)) return;
        level.setBlock(b.below(), Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState(), 3);
        level.setBlock(b, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(b, Blocks.BELL.defaultBlockState(), 3);
    }

    /** 鐘を鳴らした: 仲間の記憶があれば戻り、無ければ近くの仲間と新しく入る。 */
    public static boolean ring(ServerPlayer p) {
        ServerLevel memory = p.server.getLevel(ModDimensions.MEMORY);
        if (memory == null) return false;
        if (p.level() instanceof ServerLevel here && !((BellBlock) Blocks.BELL).attemptToRing(p, here, bell(), null)) here.playSound(null, bell(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2F, 0.7F);
        Run back = mine(p);
        if (back != null && !back.over) {
            enter(memory, back, p);
            return true;
        }
        if (Progression.get(p).level() < MIN_LEVEL) {
            p.displayClientMessage(Component.translatable("mmmo.memory.low", MIN_LEVEL), true);
            return false;
        }
        int tile = 0;
        while (tile < TILES && RUNS.containsKey(tile)) tile++;
        if (tile >= TILES) {
            p.displayClientMessage(Component.translatable("mmmo.memory.full"), true);
            return false;
        }
        List<ServerPlayer> crew = new ArrayList<>();
        crew.add(p);
        for (ServerPlayer m : Parties.sharing(p)) if (m != p && crew.size() < MAX_PLAYERS && m.level() == p.level() && m.distanceTo(p) <= GATHER && Progression.get(m).level() >= MIN_LEVEL && mine(m) == null) crew.add(m);
        Run r = open(memory, tile, crew);
        for (ServerPlayer m : crew) enter(memory, r, m);
        return true;
    }

    private static Run open(ServerLevel memory, int tile, List<ServerPlayer> crew) {
        int top = crew.stream().mapToInt(m -> Progression.get(m).level()).max().orElse(MIN_LEVEL);
        List<Scene> all = new ArrayList<>(List.of(Scene.values()));
        Collections.shuffle(all, new java.util.Random(memory.random.nextLong()));
        Run r = new Run(tile, Math.clamp(top, MIN_LEVEL, LEVEL_CAP), List.copyOf(all.subList(0, STEPS)), memory.getGameTime());
        for (ServerPlayer m : crew) r.roster.add(m.getUUID());
        RUNS.put(tile, r);
        return r;
    }

    /** 加われる記憶: 自分が名簿に居るか、仲間が居る物(まだ空きがある時)。 */
    @Nullable
    private static Run mine(ServerPlayer p) {
        for (Run r : RUNS.values()) if (r.roster.contains(p.getUUID())) return r;
        if (Progression.get(p).level() < MIN_LEVEL) return null;
        for (ServerPlayer m : Parties.online(p)) for (Run r : RUNS.values()) if (m != p && r.roster.contains(m.getUUID()) && r.roster.size() < MAX_PLAYERS) return r;
        return null;
    }

    private static void enter(ServerLevel memory, Run r, ServerPlayer p) {
        r.roster.add(p.getUUID());
        BlockPos at = r.at(MemoryCity.ARRIVE);
        double off = (p.getRandom().nextDouble() - 0.5) * 3;
        p.stopRiding();
        p.setDeltaMovement(Vec3.ZERO);
        p.teleportTo(memory, at.getX() + 0.5 + off, at.getY(), at.getZ() + 0.5, 180F, 0F);
        memory.playSound(null, at, SoundEvents.BELL_RESONATE, SoundSource.AMBIENT, 2F, 0.6F);
    }

    private static void home(ServerPlayer p) {
        ServerLevel world = p.server.getLevel(ModDimensions.WORLD);
        if (world == null) return;
        PacketDistributor.sendToPlayer(p, MemoryStatePayload.OUT);
        PacketDistributor.sendToPlayer(p, SceneViewPayload.none("memory"));
        Vec3 at = bellSpot();
        p.setDeltaMovement(Vec3.ZERO);
        p.teleportTo(world, at.x, at.y, at.z, -153F, 0F);   // 鐘の方を向く
    }

    // ---- 進める

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isMemory(level) || level.getGameTime() % STEP != 0) return;
        for (Run r : List.copyOf(RUNS.values())) step(level, r);
        if (level.getGameTime() % 40 != 0) return;
        for (ServerPlayer p : List.copyOf(level.players())) if (!p.isCreative() && !p.isSpectator() && RUNS.values().stream().noneMatch(r -> r.roster.contains(p.getUUID()))) home(p);
    }

    private static List<ServerPlayer> inside(ServerLevel level, Run r) {
        List<ServerPlayer> all = new ArrayList<>(level.players());
        for (ServerPlayer t : Parties.TEST_PLAYERS.values()) if (t.level() == level && !all.contains(t)) all.add(t);
        return all.stream().filter(p -> r.roster.contains(p.getUUID()) && p.isAlive() && !p.isSpectator() && MemoryCity.tileAt(p.getX()) == r.tile).toList();
    }

    public static void step(ServerLevel level, Run r) {
        List<ServerPlayer> ps = inside(level, r);
        long now = level.getGameTime();
        if (ps.isEmpty()) {
            r.empty += STEP;
            if (r.empty >= EMPTY) close(level, r);
            return;
        }
        r.empty = 0;
        if (r.over) {
            if (now - r.stateAt >= LEAVE) close(level, r);
            return;
        }
        r.alive();
        if (now % 40 < STEP) for (ServerPlayer p : ps) if (near(p, r.at(EXIT)) < 5) p.displayClientMessage(Component.translatable("mmmo.memory.exit"), true);
        if (r.step == 0) {
            if (ModDimensions.isMemory(level)) place(level, r.at(EXIT).above());   // 途中で帰る鐘(廃都の鐘と同じ所)
            if (now - r.stateAt < INTRO) {
                show(level, r, ps);
                return;
            }
            next(level, r, ps);
        } else if (r.step == LAST) boss(level, r, ps, now);
        else if (!r.on) {
            if (now - r.stateAt >= REST) next(level, r, ps);
        } else event(level, r, ps, now);
        show(level, r, ps);
    }

    /** 次の出来事か主へ。 */
    private static void next(ServerLevel level, Run r, List<ServerPlayer> ps) {
        r.step++;
        r.clear();
        r.done.clear();
        r.sprung.clear();
        r.have = r.work = 0;
        r.on = true;
        r.stateAt = level.getGameTime();
        r.lastWave = Long.MIN_VALUE;
        Scene s = r.scene();
        if (s == null) {
            title(ps, Component.translatable("mmmo.memory.boss.title"), Component.translatable("mmmo.memory.boss.begin"));
            return;
        }
        r.until = s.limit() > 0 ? level.getGameTime() + s.limit() : 0;
        title(ps, Component.translatable(s.key()), Component.translatable(s.key() + ".begin"));
        for (ServerPlayer p : ps) p.sendSystemMessage(Component.translatable(s.key() + ".how"));
        level.playSound(null, ps.getFirst().blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.AMBIENT, 2F, 0.6F);
        switch (s) {
            case FLEE -> citizens(level, r, MemoryCity.CITIZENS, CITIZENS, 1.4);
            case GATE -> citizens(level, r, MemoryCity.GATE, 2, 1.8);
            case CAPTAINS -> {
                for (int[] c : MemoryCity.CAPTAINS) {
                    MmmoMob m = foe(level, r, ModEntityTypes.WANDER_KNIGHT.get(), r.at(c), null, ps.size());
                    if (m != null) {
                        m.setCustomName(Component.translatable("mmmo.memory.captain"));
                        r.captains.add(m);
                    }
                    pack(level, r, ps, r.at(c), 2, 5, 1, null);
                }
            }
            default -> {}
        }
    }

    private static void event(ServerLevel level, Run r, List<ServerPlayer> ps, long now) {
        Scene s = r.scene();
        if (r.until > 0 && now >= r.until) {
            finish(level, r, ps, false);
            return;
        }
        switch (s) {
            case FLEE -> flee(level, r, ps);
            case GATE -> gate(level, r, ps, now);
            case FIRES, BELLS -> touch(level, r, ps, s == Scene.FIRES ? MemoryCity.FIRES : MemoryCity.BELLS, s == Scene.BELLS);
            case BOOKS -> books(level, r, ps);
            case CAPTAINS -> {
                r.have = (int) r.captains.stream().filter(m -> !m.isAlive() || m.isRemoved()).count();
                if (r.have >= s.need()) finish(level, r, ps, true);
            }
        }
    }

    /** 民を、東の門の外まで連れて行く。1 人でも着けば守れた。 */
    private static void flee(ServerLevel level, Run r, List<ServerPlayer> ps) {
        r.wards.removeIf(w -> !w.isAlive() || w.isRemoved());
        BlockPos haven = r.at(MemoryCity.HAVEN);
        for (LivingEntity w : List.copyOf(r.wards)) {
            ServerPlayer lead = nearest(ps, w);
            if (w instanceof EscortEntity e && lead != null && (e.owner() == null ? lead.distanceTo(w) < 5 : level.getPlayerByUUID(e.owner()) == null)) e.follow(lead);
            if (near(w, haven) <= HAVEN_R) {
                r.have++;
                r.wards.remove(w);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, w.getX(), w.getY() + 1, w.getZ(), 10, 0.4, 0.6, 0.4, 0);
                w.discard();
            }
        }
        for (int k = 0; k < MemoryCity.ESCORT_AMBUSH.size(); k++) {
            BlockPos at = r.at(MemoryCity.ESCORT_AMBUSH.get(k));
            LivingEntity w = r.wards.stream().filter(x -> near(x, at) <= AMBUSH).findFirst().orElse(null);
            if (w != null && r.sprung.add(k)) pack(level, r, ps, at, 5, 9, 2, w);
        }
        aim(r, ps);
        if (r.wards.isEmpty()) finish(level, r, ps, r.have > 0);
    }

    private static void gate(ServerLevel level, Run r, List<ServerPlayer> ps, long now) {
        BlockPos c = r.at(MemoryCity.GATE);
        r.wards.removeIf(w -> !w.isAlive() || w.isRemoved());
        if (r.wards.isEmpty()) {
            finish(level, r, ps, false);
            return;
        }
        aim(r, ps);
        if (ps.stream().noneMatch(p -> near(p, c) <= GATE_R)) return;
        if (r.lastWave == Long.MIN_VALUE || now - r.lastWave >= WAVE * 20L) {
            r.lastWave = now;
            for (int k = 0; k < 2 + ps.size() && r.mobs.size() < 8 + ps.size(); k++) {
                BlockPos from = r.at(MemoryCity.GATE_FOES.get(level.random.nextInt(MemoryCity.GATE_FOES.size())));
                foe(level, r, FOES.get(level.random.nextInt(FOES.size())).get(), from, r.wards.get(level.random.nextInt(r.wards.size())), ps.size());
            }
        }
        r.work += STEP;
        if (r.work < 20) return;
        r.work = 0;
        if (++r.have >= Scene.GATE.need()) finish(level, r, ps, true);
    }

    /** 火と鐘: 立ち止まって触れる(順は自由)。鐘は番を倒すまで鳴らせない。 */
    private static void touch(ServerLevel level, Run r, List<ServerPlayer> ps, List<int[]> spots, boolean bells) {
        boolean busy = false;
        for (int k = 0; k < spots.size(); k++) {
            if (r.done.contains(k)) continue;
            BlockPos at = r.at(spots.get(k));
            ServerPlayer by = ps.stream().filter(p -> near(p, at) <= (bells ? 14 : 12)).findFirst().orElse(null);
            if (by != null && r.sprung.add(k) && (bells || k % 2 == 0)) pack(level, r, ps, at, 3, 7, bells ? 2 : 1, by);
            if (!bells && level.getGameTime() % 10 == 0) level.sendParticles(ParticleTypes.FLAME, at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5, 14, 0.7, 0.6, 0.7, 0.02);
            if (busy || ps.stream().noneMatch(p -> near(p, at) <= TOUCH)) continue;
            busy = true;
            if (bells && r.mobs.stream().anyMatch(m -> near(m, at) <= 16)) {
                r.work = 0;
                if (level.getGameTime() % 40 < STEP) for (ServerPlayer p : ps) p.displayClientMessage(Component.translatable("mmmo.memory.bells.busy"), true);
                continue;
            }
            r.work += STEP;
            if (r.work < HOLD) continue;
            r.work = 0;
            r.done.add(k);
            r.have = r.done.size();
            level.sendParticles(bells ? ParticleTypes.NOTE : ParticleTypes.CLOUD, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 20, 0.7, 0.5, 0.7, 0.03);
            level.playSound(null, at, bells ? SoundEvents.BELL_BLOCK : SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 3F, bells ? 0.8F + 0.1F * r.have : 1F);
        }
        if (!busy) r.work = 0;
        if (r.have >= spots.size()) finish(level, r, ps, true);
    }

    /** 記録を抱えて、順に通る。誰か 1 人が通ればよい。 */
    private static void books(ServerLevel level, Run r, List<ServerPlayer> ps) {
        if (r.sprung.isEmpty()) {   // 始めの所に着くまで、時間は数えない
            r.until = level.getGameTime() + Scene.BOOKS.limit();
            if (ps.stream().noneMatch(p -> near(p, r.at(MemoryCity.BOOKS.getFirst())) <= BOOK_R)) return;
            r.sprung.add(0);
            for (ServerPlayer p : ps) p.sendSystemMessage(Component.translatable("mmmo.memory.books.go"));
        }
        BlockPos next = r.at(MemoryCity.BOOKS.get(r.have + 1));
        ServerPlayer by = ps.stream().filter(p -> near(p, next) <= 16).findFirst().orElse(null);
        if (by != null && r.have % 2 == 1 && r.sprung.add(r.have + 1)) pack(level, r, ps, next, 2, 5, 1, by);
        if (ps.stream().noneMatch(p -> near(p, next) <= BOOK_R)) return;
        r.have++;
        level.playSound(null, next, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 2F, 1F);
        if (r.have >= Scene.BOOKS.need()) finish(level, r, ps, true);
    }

    private static void finish(ServerLevel level, Run r, List<ServerPlayer> ps, boolean won) {
        Scene s = r.scene();
        if (won) r.stars++;
        r.clear();
        r.on = false;
        r.stateAt = level.getGameTime();
        title(ps, Component.translatable(won ? "mmmo.memory.kept" : "mmmo.memory.lost"), Component.translatable(s.key() + (won ? ".won" : ".fail")));
        level.playSound(null, ps.getFirst().blockPosition(), won ? SoundEvents.PLAYER_LEVELUP : SoundEvents.FIRE_AMBIENT, SoundSource.AMBIENT, 1.5F, won ? 0.8F : 0.6F);
        for (ServerPlayer p : ps) p.heal(p.getMaxHealth() * 0.3F);
    }

    private static void boss(ServerLevel level, Run r, List<ServerPlayer> ps, long now) {
        if (r.boss == null) {
            if (now - r.stateAt < 80) return;
            AltarBoss b = BOSSES.get(level.random.nextInt(BOSSES.size())).get().create(level);
            if (b == null) return;
            BlockPos at = r.at(MemoryCity.BOSS);
            b.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
            b.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
            b.setMobLevel(r.level);
            b.setPartySize(ps.size());
            b.addTag(Scenes.TAG);
            b.setTarget(nearest(ps, b));
            if (!level.addFreshEntity(b)) return;
            b.onDungeonSpawn();
            r.boss = b;
            r.stateAt = now;
            return;
        }
        if (r.boss.isDeadOrDying()) {
            win(level, r, ps, now);
            return;
        }
        if (r.boss.isRemoved()) {   // 何かで消えた: もう一度出す
            r.boss = null;
            r.stateAt = now;
        }
    }

    /** 評価(0〜5): 守れた出来事 + 誰も倒れていない + 主を早く倒した。 */
    public static int score(int stars, boolean fallen, long bossTicks) {
        return stars + (fallen ? 0 : 1) + (bossTicks <= FAST ? 1 : 0);
    }

    public static String grade(int score) {
        return score >= 5 ? "S" : score == 4 ? "A" : score >= 2 ? "B" : "C";
    }

    private static void win(ServerLevel level, Run r, List<ServerPlayer> ps, long now) {
        int score = score(r.stars, !r.fallen.isEmpty(), now - r.stateAt);
        r.over = true;
        r.stateAt = now;
        for (MmmoMob m : r.mobs) if (m.isAlive()) m.discard();
        r.mobs.clear();
        title(ps, Component.translatable("mmmo.memory.won", grade(score)), Component.translatable("mmmo.memory.won.line"));
        long exp = Math.round(Baseline.expBase(Math.min(r.level, Baseline.data().levelCap() - 1)) * (EXP + EXP_STAR * score)), vel = Baseline.questVel(Baseline.data(), r.level, VEL + VEL_STAR * score);
        for (ServerPlayer p : ps) {
            p.sendSystemMessage(Component.translatable("mmmo.memory.result", grade(score), r.stars, STEPS));
            p.sendSystemMessage(Component.translatable("mmmo.memory.reward", exp, vel));
            Progression.addExp(p, exp);
            Money.add(p, vel);
            p.sendSystemMessage(Component.translatable("mmmo.memory.leave", LEAVE / 20));
            PacketDistributor.sendToPlayer(p, SceneViewPayload.none("memory"));
        }
    }

    private static void close(ServerLevel level, Run r) {
        RUNS.remove(r.tile);
        r.clear();
        if (r.boss != null && r.boss.isAlive()) r.boss.discard();
        // 落とし物は拾えないまま残さない
        for (Entity e : level.getAllEntities()) if (e instanceof net.minecraft.world.entity.item.ItemEntity && MemoryCity.tileAt(e.getX()) == r.tile) e.discard();
        for (ServerPlayer p : List.copyOf(level.players())) if (r.roster.contains(p.getUUID())) home(p);
    }

    // ---- 部品

    private static double near(Entity e, BlockPos at) {
        return Math.hypot(e.getX() - at.getX() - 0.5, e.getZ() - at.getZ() - 0.5) + Math.max(0, Math.abs(e.getY() - at.getY()) - 4);
    }

    @Nullable
    private static ServerPlayer nearest(List<ServerPlayer> ps, Entity e) {
        return ps.stream().min(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(e))).orElse(null);
    }

    private static void title(List<ServerPlayer> ps, Component title, Component line) {
        for (ServerPlayer p : ps) {
            if (p.connection == null) continue;
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(8, 60, 16));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(line));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(title));
        }
    }

    private static void citizens(ServerLevel level, Run r, int[] uv, int n, double scale) {
        List<String> skins = Escorts.SKINS;
        BlockPos at = r.at(uv);
        for (int k = 0; k < n; k++) {
            EscortEntity e = EscortEntity.still(level, skins.get(level.random.nextInt(skins.size())));
            e.setCustomName(Component.translatable("quest.mmmo.memory.who"));
            e.setCustomNameVisible(true);
            var hp = e.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) hp.setBaseValue(Escorts.health(r.level) * scale);
            e.setHealth(e.getMaxHealth());
            e.addTag(Scenes.TAG);
            e.addTag(Scenes.WARD);
            double a = Math.PI * 2 * k / n;
            e.moveTo(at.getX() + 0.5 + Math.cos(a) * 1.2, at.getY(), at.getZ() + 0.5 + Math.sin(a) * 1.2, level.random.nextFloat() * 360F, 0F);
            if (level.addFreshEntity(e)) r.wards.add(e);
        }
    }

    @Nullable
    private static MmmoMob foe(ServerLevel level, Run r, EntityType<? extends MmmoMob> type, BlockPos at, @Nullable LivingEntity target, int size) {
        MmmoMob m = type.create(level);
        if (m == null) return null;
        m.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360F, 0F);
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
        m.setMobLevel(r.level);
        m.setPartySize(size);
        m.addTag(Scenes.TAG);
        if (target != null) m.setTarget(target);
        if (!level.addFreshEntity(m)) return null;
        level.sendParticles(ParticleTypes.LARGE_SMOKE, m.getX(), m.getY() + 0.8, m.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
        r.mobs.add(m);
        return m;
    }

    /** まわりの開けた所に、基の数 + 人数 − 1 体。 */
    private static void pack(ServerLevel level, Run r, List<ServerPlayer> ps, BlockPos c, double from, double to, int base, @Nullable LivingEntity target) {
        double a0 = level.random.nextDouble() * Math.PI * 2;
        for (int k = 0; k < base + ps.size() - 1; k++) for (int t = 0; t < 20; t++) {
            double a = a0 + k * 1.1 + t * 0.8, d = from + level.random.nextDouble() * (to - from);
            int x = (int) Math.floor(c.getX() + 0.5 + Math.cos(a) * d), z = (int) Math.floor(c.getZ() + 0.5 + Math.sin(a) * d);
            if (!MemoryCity.open(x, z)) continue;
            foe(level, r, FOES.get(level.random.nextInt(FOES.size())).get(), new BlockPos(x, MemoryCity.G + 1, z), target, ps.size());
            break;
        }
    }

    private static void aim(Run r, List<ServerPlayer> ps) {
        for (MmmoMob m : r.mobs) {
            if (m.getTarget() != null && m.getTarget().isAlive()) continue;
            LivingEntity w = r.wards.stream().filter(LivingEntity::isAlive).min(java.util.Comparator.comparingDouble(x -> x.distanceToSqr(m))).orElse(null);
            m.setTarget(w != null ? w : nearest(ps, m));
        }
    }

    // ---- 見せる

    private static void show(ServerLevel level, Run r, List<ServerPlayer> ps) {
        Scene s = r.scene();
        String goal = r.step == 0 || s != null && !r.on ? "mmmo.memory.wait" : s != null ? s.key() + ".goal" : "mmmo.memory.boss.goal";
        MemoryStatePayload st = new MemoryStatePayload(r.step, goal, r.on ? r.have : 0, s != null && r.on ? s.need() : 0, r.stars);
        SceneViewPayload v = view(r);
        Set<UUID> now = new HashSet<>();
        for (ServerPlayer p : ps) {
            now.add(p.getUUID());
            boolean fresh = !r.told.contains(p.getUUID());
            if (fresh || !st.equals(r.sent)) PacketDistributor.sendToPlayer(p, st);
            if (fresh || !v.equals(r.view)) PacketDistributor.sendToPlayer(p, v);
        }
        r.told.clear();
        r.told.addAll(now);
        r.sent = st;
        r.view = v;
    }

    private static SceneViewPayload view(Run r) {
        List<SceneViewPayload.Mark> marks = new ArrayList<>();
        SceneViewPayload.Bar bar = SceneViewPayload.Bar.OFF;
        Scene s = r.on ? r.scene() : null;
        if (s != null) {
            if (s.limit() > 0) bar = new SceneViewPayload.Bar(SceneViewPayload.TIME, 0F, r.until, s.limit());
            switch (s) {
                case FLEE -> {
                    if (r.wards.stream().anyMatch(w -> w instanceof EscortEntity e && e.owner() == null)) marks.add(new SceneViewPayload.Mark(SceneViewPayload.POINT, r.at(MemoryCity.CITIZENS), 3F));
                    marks.add(new SceneViewPayload.Mark(SceneViewPayload.GOAL, r.at(MemoryCity.HAVEN), (float) HAVEN_R));
                    bar = health(r);
                }
                case GATE -> {
                    marks.add(new SceneViewPayload.Mark(SceneViewPayload.ZONE, r.at(MemoryCity.GATE), (float) GATE_R));
                    bar = health(r);
                }
                case FIRES -> spots(marks, r, MemoryCity.FIRES);
                case BELLS -> spots(marks, r, MemoryCity.BELLS);
                case BOOKS -> {
                    int k = r.sprung.isEmpty() ? 0 : Math.min(r.have + 1, MemoryCity.BOOKS.size() - 1);
                    marks.add(new SceneViewPayload.Mark(k == MemoryCity.BOOKS.size() - 1 ? SceneViewPayload.GOAL : SceneViewPayload.GATE, r.at(MemoryCity.BOOKS.get(k)), (float) BOOK_R));
                    if (r.sprung.isEmpty()) bar = SceneViewPayload.Bar.OFF;
                }
                case CAPTAINS -> {
                    for (MmmoMob m : r.captains) if (m.isAlive() && !m.isRemoved()) marks.add(new SceneViewPayload.Mark(SceneViewPayload.POINT, BlockPos.containing(m.getX(), MemoryCity.G + 2, m.getZ()), 0F));
                }
            }
        }
        return new SceneViewPayload("memory", marks, "", List.of(), bar);
    }

    private static void spots(List<SceneViewPayload.Mark> out, Run r, List<int[]> at) {
        for (int k = 0; k < at.size(); k++) if (!r.done.contains(k)) out.add(new SceneViewPayload.Mark(SceneViewPayload.POINT, r.at(at.get(k)), 1.6F));
    }

    private static SceneViewPayload.Bar health(Run r) {
        float hp = 0F, max = 0F;
        for (LivingEntity w : r.wards) {
            hp += w.getHealth();
            max += w.getMaxHealth();
        }
        return new SceneViewPayload.Bar(SceneViewPayload.HEALTH, max <= 0F ? 0F : Math.round(hp / max * 50F) / 50F, 0L, 0);
    }

    // ---- 出入り

    /** 倒れた人: 評価に数える。鐘の所で目を覚ます(DeathPenalty から)。 */
    public static void onDeath(ServerPlayer p) {
        for (Run r : RUNS.values()) if (r.roster.contains(p.getUUID())) r.fallen.add(p.getUUID());
        Vec3 at = bellSpot();
        p.setRespawnPosition(ModDimensions.WORLD, BlockPos.containing(at), 180F, true, false);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getFrom() == ModDimensions.MEMORY && event.getEntity() instanceof ServerPlayer p) out(p);
    }

    @SubscribeEvent
    public static void onRespawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !ModDimensions.isMemory(p.level())) out(p);
    }

    private static void out(ServerPlayer p) {
        if (p.connection == null) return;
        PacketDistributor.sendToPlayer(p, MemoryStatePayload.OUT);
        PacketDistributor.sendToPlayer(p, SceneViewPayload.none("memory"));
    }

    /** 保存から戻った、前の記憶の敵と主は消す。 */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && ModDimensions.isMemory(event.getLevel()) && event.getEntity() instanceof MmmoMob) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        RUNS.clear();
    }

    // ---- 確認とテスト

    /** 確認用: 出来事と主を選んで入る(/mmmo memory <出来事>)。 */
    public static void enterForTest(ServerPlayer p, List<Scene> scenes, boolean bossNow) {
        ServerLevel memory = p.server.getLevel(ModDimensions.MEMORY);
        if (memory == null) return;
        for (Run r : List.copyOf(RUNS.values())) if (r.roster.contains(p.getUUID())) close(memory, r);
        int tile = 0;
        while (RUNS.containsKey(tile)) tile++;
        Run r = new Run(tile, Math.clamp(Progression.get(p).level(), MIN_LEVEL, LEVEL_CAP), scenes, memory.getGameTime());
        if (bossNow) r.step = STEPS;
        r.roster.add(p.getUUID());
        RUNS.put(tile, r);
        enter(memory, r, p);
    }

    /** テスト用: 次元を使わずに 1 組を作る(街の番号 tile の位置に居る人で進める)。 */
    public static Run forTest(int tile, List<Scene> scenes, long now) {
        return new Run(tile, MIN_LEVEL, scenes, now);
    }
}
