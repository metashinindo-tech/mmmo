package com.mmmo.world.ruins;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.Money;
import com.mmmo.house.Mail;
import com.mmmo.loot.Gear;
import com.mmmo.loot.GearGen;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.party.Parties;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.SceneViewPayload;
import com.mmmo.quest.Scenes;
import com.mmmo.title.Titles;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.cave.DungeonTricks;
import com.mmmo.world.cave.TrickDef;
import com.mmmo.world.cave.Tricks;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 変遷する遺跡(依頼者の決定 2026-12-24「1234」の 2。グラシオンの遺跡守から入る、何度でも潜れる場)。
 * 部屋を 1 つ片付けるたびに扉が 3 枚現れ、扉には「次の部屋」と「片付けた時にもらえる物」が書いてある。選ぶたびに部屋が組み上がるので、並びは毎回違う。
 * 5 部屋ごとに主が居て、倒した後だけ、袋の中身を全部持って帰る扉が出る。途中で帰るか倒れると、袋の中身は半分になる。
 * 敵のレベルは入った人の一番高いレベル − BASE_UNDER から始まり、2 部屋ごとに 1 上がる(60 まで)。それとは別に、深さ 1 つごとに体力と攻撃力が POWER ずつ増える。
 * 4 枚目の黒い扉は呪いの扉(Curse): 帰るまで敵が強くなる代わりに、その後に袋へ入る品が増える。泉と主の後は、真ん中の台で 1 人ずつ 1 つ選ぶ(offer・picked)。
 * 部屋は RuinRooms、加護は Boon(技の加護の効き目は BoonEffects)、部屋の仕掛けはダンジョンと同じ cave/Tricks。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Ruins {

    /** 入れるレベル・人数・組の数・主の間・敵のレベル。 */
    public static final int MIN_LEVEL = 30, MAX_PLAYERS = 6, SLOTS = 24, BAND = 5, BASE_UNDER = 4;
    public static final double POWER = 0.04, GATHER = 12;
    /** 進める間・始まるまで・波の間・扉の前に立つ長さ・誰も居ない時に終わるまで・仕掛けのやり直し(tick)・1 tick に建てる列。 */
    public static final int STEP = 5, GRACE = 40, GAP = 30, HOLD = 20, EMPTY = 200, AGAIN = 100, ROWS = 12;
    /** 途中で帰った時と倒れた時に残る割合・泉で戻る体力・片付けた時に戻る体力・扉の輪。 */
    public static final double KEEP = 0.5, SPRING_HEAL = 0.6, CLEAR_HEAL = 0.1, DOOR_R = 1.5;
    /** 選ぶ台の輪・台が出てから使えるまで・組で待つ長さ(過ぎたら一番目を選んだ事にする)・泉で並ぶ加護の数・主の褒美の数。 */
    public static final double PICK_R = 1.8;
    public static final int PICK_WAIT = 30, PICK_LIMIT = 600, SPRING_BOONS = 5, BOSS_PICKS = 3;
    /** 加護の扉の中身: 合わせ加護がそろっている時に出る割合・技の加護の割合。 */
    public static final double DUO_CHANCE = 0.4, ART_CHANCE = 0.55;
    /** 遺跡の敵の経験値(狩場の敵に対する割合。依頼者の決定 2026-12-25: 「半分で」→ レベリング用の場所として 75%)。ヴェルと品は袋からだけ。 */
    public static final double EXP_SHARE = 0.75;
    /** ヴェルの袋 1 つ = 精鋭何体分か。 */
    public static final int VEL_KILLS = 5;
    private static final String BEST = "mmmo_ruins_best";
    private static final net.minecraft.resources.ResourceLocation DEPTH_HP = Mmmo.id("ruins_depth_hp"), DEPTH_ATTACK = Mmmo.id("ruins_depth_attack"),
            CURSE_HP = Mmmo.id("ruins_curse_hp"), CURSE_ATTACK = Mmmo.id("ruins_curse_attack"), CURSE_SPEED = Mmmo.id("ruins_curse_speed");

    public enum Kind {
        FIGHT(Blocks.LIGHT_GRAY_STAINED_GLASS), HARD(Blocks.ORANGE_STAINED_GLASS), TRICK(Blocks.PURPLE_STAINED_GLASS), SPRING(Blocks.LIGHT_BLUE_STAINED_GLASS), BOSS(Blocks.RED_STAINED_GLASS), EXIT(Blocks.WHITE_STAINED_GLASS);

        final Block glass;

        Kind(Block glass) {
            this.glass = glass;
        }

        public String key() {
            return "mmmo.ruins.kind." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public enum Prize { BOON, VEL, GEAR, STONE, NONE }

    /** 扉: 次の部屋と、もらえる物。curse = 黒い扉で受ける呪い。 */
    public record Door(Kind kind, Prize prize, @Nullable Boon boon, @Nullable Curse curse) {
        public Door(Kind kind, Prize prize, @Nullable Boon boon) {
            this(kind, prize, boon, null);
        }
    }

    private enum State { MOVE, FIGHT, CHOOSE }

    /** 1 組。 */
    public static final class Run {
        final int slot, base;
        final Set<UUID> crew = new LinkedHashSet<>();
        final Map<UUID, Map<Boon, Integer>> boons = new HashMap<>();
        final Set<Curse> curses = java.util.EnumSet.noneOf(Curse.class);
        /** まだ選んでいない人 → 選べる物。 */
        final Map<UUID, RuinsPickPayload> picks = new HashMap<>();
        /** 台の輪に居て、もう画面を開いた人。 */
        final Set<UUID> asked = new java.util.HashSet<>();
        final BoonEffects.Field field = new BoonEffects.Field();
        final List<RuinRooms.Theme> themes = new ArrayList<>(List.of(RuinRooms.Theme.values()));
        final List<MmmoMob> mobs = new ArrayList<>();
        final List<Entity> props = new ArrayList<>();
        final List<Door> doors = new ArrayList<>();
        final ServerBossEvent bar = new ServerBossEvent(Component.translatable("mmmo.ruins.title"), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        final Map<UUID, SceneViewPayload> sent = new HashMap<>();
        final Map<UUID, RuinsStatePayload> card = new HashMap<>();
        State state = State.MOVE;
        Door door = new Door(Kind.FIGHT, Prize.BOON, Boon.POWER);
        RuinRooms.Room room, next;
        int depth = 0, side, wave, waves, gap, hold, chosen = -1, empty, spawned;
        long stateAt;
        long vel;
        double gear, stones, packs;   // 呪いと財布の上乗せの端数も貯める
        boolean over, solved = true;
        Tricks.Run trick;
        String kind = "";
        long retryAt;

        Run(int slot, int base) {
            this.slot = slot;
            this.base = base;
        }

        public int depth() {
            return depth;
        }

        public Door door() {
            return door;
        }

        public List<Door> doors() {
            return List.copyOf(doors);
        }

        public boolean choosing() {
            return state == State.CHOOSE;
        }

        public RuinRooms.Room room() {
            return room;
        }

        public List<MmmoMob> mobs() {
            mobs.removeIf(m -> !m.isAlive() || m.isRemoved());
            return mobs;
        }

        public long[] bag() {
            return new long[] {vel, whole(gear), whole(stones), whole(packs)};
        }

        public Set<Curse> curses() {
            return Set.copyOf(curses);
        }

        /** その人が今選べる物(無ければ null)。 */
        @Nullable
        public RuinsPickPayload pick(UUID u) {
            return picks.get(u);
        }

        /** 袋に入る品の割合(1 = そのまま)。 */
        public double gain() {
            return 1 + Curse.GAIN * curses.size() + (boons.values().stream().anyMatch(m -> m.getOrDefault(Boon.PURSE, 0) > 0) ? BoonEffects.PURSE_GAIN : 0);
        }

        public int boon(UUID u, Boon b) {
            return boons.getOrDefault(u, Map.of()).getOrDefault(b, 0);
        }

        int cz(int side) {
            return RuinRooms.Z0 + side * RuinRooms.SIDE_GAP;
        }

        int cx() {
            return (slot + 1) * RuinRooms.SPACING;
        }
    }

    private static final Map<Integer, Run> RUNS = new TreeMap<>();
    /** 倒れた人が、目を覚ました時に受け取る分。 */
    private static final Map<UUID, Runnable> OWED = new HashMap<>();

    private Ruins() {}

    // ---- 数

    /** その深さの敵のレベル。 */
    public static int level(int base, int depth) {
        return Math.min(Baseline.data().levelCap(), base + (depth - 1) / 2);
    }

    /** その深さの体力と攻撃力の上乗せ(割合)。 */
    public static double power(int depth) {
        return POWER * (depth - 1);
    }

    public static boolean bossDepth(int depth) {
        return depth % BAND == 0;
    }

    public static int best(Player p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt(BEST);
    }

    private static void reached(ServerPlayer p, int depth) {
        CompoundTag root = p.getPersistentData(), keep = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (depth <= keep.getInt(BEST)) return;
        keep.putInt(BEST, depth);
        root.put(Player.PERSISTED_NBT_TAG, keep);
        if (depth >= 10) Titles.add(p, Titles.RUINS_10, 1);
        if (depth >= 25) Titles.add(p, Titles.RUINS_25, 1);
    }

    // ---- 出入り

    /** 遺跡守の前(帰る所と、目を覚ます所)。 */
    public static Vec3 home() {
        var n = com.mmmo.npc.NpcDefs.LOADER.get(Mmmo.id("orm"));
        return n == null ? new Vec3(758.5, 89, -3364.5) : new Vec3(n.x(), n.y(), n.z() + 3.5);
    }

    /** 会話の行い(ruins:enter・ruins:best)。 */
    public static void act(ServerPlayer p, String id) {
        if ("best".equals(id)) {
            int b = best(p);
            p.sendSystemMessage(b == 0 ? Component.translatable("mmmo.ruins.best.none") : Component.translatable("mmmo.ruins.best", b));
        } else if ("enter".equals(id)) enter(p);
    }

    public static boolean enter(ServerPlayer p) {
        ServerLevel level = p.server.getLevel(ModDimensions.RUINS);
        if (level == null) return false;
        if (Progression.get(p).level() < MIN_LEVEL) {
            p.displayClientMessage(Component.translatable("mmmo.ruins.low", MIN_LEVEL), true);
            return false;
        }
        int slot = 0;
        while (RUNS.containsKey(slot)) slot++;
        if (slot >= SLOTS) {
            p.displayClientMessage(Component.translatable("mmmo.ruins.full"), true);
            return false;
        }
        List<ServerPlayer> crew = new ArrayList<>(List.of(p));
        for (ServerPlayer m : Parties.sharing(p)) if (m != p && crew.size() < MAX_PLAYERS && m.level() == p.level() && m.distanceTo(p) <= GATHER && Progression.get(m).level() >= MIN_LEVEL) crew.add(m);
        Run r = open(level, slot, crew);
        r.next.build(level, Integer.MAX_VALUE);
        arrive(level, r, crew);
        for (ServerPlayer m : crew) m.sendSystemMessage(Component.translatable("mmmo.ruins.how"));
        return true;
    }

    private static Run open(ServerLevel level, int slot, List<ServerPlayer> crew) {
        int top = crew.stream().mapToInt(m -> Progression.get(m).level()).max().orElse(MIN_LEVEL);
        Run r = new Run(slot, Math.max(MIN_LEVEL - BASE_UNDER, top - BASE_UNDER));
        for (ServerPlayer m : crew) {
            r.crew.add(m.getUUID());
            r.boons.put(m.getUUID(), Boon.none());
        }
        Collections.shuffle(r.themes, new java.util.Random(level.random.nextLong()));
        RUNS.put(slot, r);
        r.door = new Door(Kind.FIGHT, Prize.BOON, Boon.values()[level.random.nextInt(6)]);
        prepare(level, r);
        return r;
    }

    /** 次の部屋の形を決める(建てるのは build)。 */
    private static void prepare(ServerLevel level, Run r) {
        int d = r.depth + 1;
        r.side ^= 1;
        RuinRooms.Theme t = r.themes.get((d - 1) / BAND % r.themes.size());
        RuinRooms.Shape[] any = {RuinRooms.Shape.SQUARE, RuinRooms.Shape.HALL, RuinRooms.Shape.ROUND, RuinRooms.Shape.CROSS};
        RuinRooms.Shape s = r.door.kind() == Kind.BOSS ? RuinRooms.Shape.ARENA : r.door.kind() == Kind.TRICK ? any[level.random.nextInt(3)] : any[level.random.nextInt(any.length)];
        r.next = new RuinRooms.Room(r.cx(), r.cz(r.side), t, s, level.random.nextLong());
        r.state = State.MOVE;
    }

    /** 建て終わった部屋へ移す。 */
    private static void arrive(ServerLevel level, Run r, List<ServerPlayer> ps) {
        RuinRooms.Room old = r.room;
        r.room = r.next;
        r.next = null;
        r.depth++;
        r.state = State.FIGHT;
        r.stateAt = level.getGameTime();
        r.wave = -1;
        r.gap = 0;
        r.picks.clear();
        r.asked.clear();
        r.field.clear();
        r.spawned = 0;
        r.solved = r.door.kind() != Kind.TRICK;
        r.retryAt = 0;
        r.waves = switch (r.door.kind()) {
            case FIGHT, HARD -> 2;
            case TRICK, BOSS -> 1;
            default -> 0;
        };
        BlockPos at = r.room.arrive();
        int i = 0;
        for (ServerPlayer p : ps) {
            p.stopRiding();
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0;
            double off = ps.size() == 1 ? 0 : (i++ - (ps.size() - 1) / 2.0) * 1.3;
            p.teleportTo(level, at.getX() + 0.5 + off, at.getY(), at.getZ() + 0.5, 180F, 0F);
            BoonEffects.onRoom(p);
        }
        // 前の部屋に残した落とし物は、足元へ寄せる
        if (old != null) for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(old.pos(0, 0)).inflate(RuinRooms.REACH, 24, RuinRooms.REACH))) e.teleportTo(at.getX() + 0.5, at.getY() + 0.2, at.getZ() - 1.5);
        title(ps, Component.translatable("mmmo.ruins.depth", r.depth), Component.translatable("mmmo.ruins.enter", Component.translatable(r.room.theme.key()), Component.translatable(r.door.kind().key())));
        level.playSound(null, at, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.AMBIENT, 1.6F, 0.6F);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 60, 1.2, 1, 1.2, 0.05);
    }

    private static void sendHome(ServerPlayer p) {
        ServerLevel world = p.server.getLevel(ModDimensions.WORLD);
        if (world == null) return;
        Vec3 at = home();
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
        p.teleportTo(world, at.x, at.y, at.z, 0F, 0F);
    }

    /** 遺跡守の後ろの門(見た目だけ。無ければ出す)。 */
    @SubscribeEvent
    public static void onWorldTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % 60 != 0) return;
        var n = com.mmmo.npc.NpcDefs.LOADER.get(Mmmo.id("orm"));
        if (n == null || !level.hasChunkAt(BlockPos.containing(n.x(), n.y(), n.z())) || level.players().stream().noneMatch(p -> p.distanceToSqr(n.x(), n.y(), n.z()) < 96 * 96)) return;
        Vec3 c = new Vec3(n.x(), n.y(), n.z() - 1.8);
        boolean there = !level.getEntitiesOfClass(Display.BlockDisplay.class, new net.minecraft.world.phys.AABB(c, c).inflate(1), e -> e.getTags().contains(GATE)).isEmpty();
        if (!there) {
            List<Entity> all = new ArrayList<>();
            BlockState post = Blocks.CHISELED_DEEPSLATE.defaultBlockState();
            for (int s = -1; s <= 1; s += 2) all.add(prop(level, post, c, s * 1.4F, 0, 0, 0.6F, 3.4F, 0.6F));
            all.add(prop(level, post, c, 0, 3.4F, 0, 3.8F, 0.5F, 0.8F));
            all.add(prop(level, Blocks.PURPLE_STAINED_GLASS.defaultBlockState(), c, 0, 0, 0, 2.2F, 3.4F, 0.1F));
            for (Entity e : all) if (e != null) e.addTag(GATE);
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y + 1.6, c.z, 14, 0.7, 1, 0.3, 0.02);
    }

    private static final String GATE = "mmmo_ruins_gate";

    // ---- 進める

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isRuins(level)) return;
        for (Run r : List.copyOf(RUNS.values())) tick(level, r);
        if (level.getGameTime() % 40 != 0) return;
        for (ServerPlayer p : List.copyOf(level.players())) if (!p.isCreative() && !p.isSpectator() && of(p) == null) sendHome(p);
    }

    @Nullable
    public static Run of(Player p) {
        for (Run r : RUNS.values()) if (r.crew.contains(p.getUUID())) return r;
        return null;
    }

    private static List<ServerPlayer> inside(ServerLevel level, Run r) {
        List<ServerPlayer> all = new ArrayList<>(level.players());
        for (ServerPlayer t : Parties.TEST_PLAYERS.values()) if (t.level() == level && !all.contains(t)) all.add(t);
        return all.stream().filter(p -> r.crew.contains(p.getUUID()) && p.isAlive() && !p.isSpectator()).toList();
    }

    public static void tick(ServerLevel level, Run r) {
        long now = level.getGameTime();
        List<ServerPlayer> ps = inside(level, r);
        if (ps.isEmpty()) {
            if (++r.empty >= EMPTY || r.crew.isEmpty()) close(level, r);
            return;
        }
        r.empty = 0;
        if (r.state == State.MOVE) {
            if (r.next.build(level, ROWS)) arrive(level, r, ps);
            return;
        }
        // 落ちた・外へ出た人を戻す
        for (ServerPlayer p : ps) if (p.getY() < RuinRooms.FEET - 6 || Math.hypot(p.getX() - r.room.cx, p.getZ() - r.room.cz) > 40) {
            BlockPos at = r.room.arrive();
            p.fallDistance = 0;
            p.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180F, 0F);
        }
        if (r.trick != null && r.retryAt == 0) r.trick.tick(now, () -> ps);
        BoonEffects.tick(level, r, ps, now);
        if (now % STEP != 0) return;
        if (r.state == State.FIGHT) fight(level, r, ps, now);
        else choose(level, r, ps);
        if (!r.over) show(r, ps);   // 帰った後に見せ直さない
    }

    private static void fight(ServerLevel level, Run r, List<ServerPlayer> ps, long now) {
        if (now - r.stateAt < GRACE) return;
        for (MmmoMob m : r.mobs()) if (m.getY() < RuinRooms.FEET - 5 || !r.room.inside(m.getX(), m.getZ()) && Math.hypot(m.getX() - r.room.cx, m.getZ() - r.room.cz) > r.room.shape.hw + 4) m.teleportTo(r.room.cx + 0.5, RuinRooms.FEET, r.room.cz + 0.5);
        for (MmmoMob m : r.mobs()) if (m.getTarget() == null || !m.getTarget().isAlive()) ps.stream().filter(p -> !p.isCreative()).min(java.util.Comparator.comparingDouble(m::distanceToSqr)).ifPresent(m::setTarget);
        if (r.wave < 0) {
            r.wave = 0;
            if (r.waves > 0) wave(level, r, ps);
            if (r.door.kind() == Kind.TRICK) trick(level, r, ps);
            if (r.door.kind() == Kind.SPRING) spring(level, r, ps);
            return;
        }
        if (!r.solved) {
            if (r.trick == null || r.trick.over() && now >= r.retryAt) trick(level, r, ps);
            else if (r.trick.over()) r.trick.close();
        }
        if (!r.mobs().isEmpty()) return;
        if (r.gap > 0) {   // 波の間
            r.gap -= STEP;
            if (r.gap <= 0) wave(level, r, ps);
            return;
        }
        if (r.wave < r.waves) r.wave++;
        if (r.wave < r.waves) {
            r.gap = GAP;
            return;
        }
        if (r.solved) clear(level, r, ps);
    }

    /** 今の波。 */
    private static void wave(ServerLevel level, Run r, List<ServerPlayer> ps) {
        RandomSource rand = level.random;
        RuinRooms.Theme t = r.room.theme;
        int more = Math.min(3, r.depth / BAND) + ps.size() - 1, swarm = r.curses.contains(Curse.SWARM) ? Curse.MORE : 0;
        switch (r.door.kind()) {
            case BOSS -> {
                spawn(level, r, t.bosses.get(rand.nextInt(t.bosses.size())).get(), ps, true);
                for (int i = 0; i < swarm; i++) spawn(level, r, t.mobs.get(rand.nextInt(t.mobs.size())).get(), ps, false);
            }
            case HARD -> {
                spawn(level, r, t.elites.get(rand.nextInt(t.elites.size())).get(), ps, false);
                for (int i = 0; i < 1 + r.wave + more / 2 + swarm; i++) spawn(level, r, t.mobs.get(rand.nextInt(t.mobs.size())).get(), ps, false);
            }
            default -> {
                // 1 つの波は 2 種類まで
                var a = t.mobs.get(rand.nextInt(t.mobs.size()));
                var b = t.mobs.get(rand.nextInt(t.mobs.size()));
                for (int i = 0; i < 3 + more + swarm; i++) spawn(level, r, (i % 3 == 2 ? b : a).get(), ps, false);
            }
        }
    }

    @Nullable
    private static MmmoMob spawn(ServerLevel level, Run r, EntityType<? extends MmmoMob> type, List<ServerPlayer> ps, boolean boss) {
        MmmoMob m = type.create(level);
        if (m == null) return null;
        RuinRooms.Room room = r.room;
        m.fitTo(boss ? Double.MAX_VALUE : 5, boss ? Double.MAX_VALUE : 7);
        BlockPos at = room.pos(0, boss ? -room.shape.hd / 3 : 0);
        for (int t = 0; t < 40 && !boss; t++) {
            int x = level.random.nextInt(room.shape.hw * 2 - 3) - room.shape.hw + 2, z = level.random.nextInt(room.shape.hd * 2 - 3) - room.shape.hd + 2;
            BlockPos p = room.pos(x, z);
            if (!room.open(x, z) || !room.open(x + 1, z) || !room.open(x - 1, z) || !room.open(x, z + 1) || !room.open(x, z - 1)) continue;
            if (t < 30 && ps.stream().anyMatch(q -> q.distanceToSqr(Vec3.atBottomCenterOf(p)) < 36)) continue;
            at = p;
            break;
        }
        m.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
        m.setMobLevel(level(r.base, r.depth));
        m.setPartySize(ps.size());
        double up = power(r.depth);
        boost(m, Attributes.MAX_HEALTH, DEPTH_HP, up);
        boost(m, Attributes.ATTACK_DAMAGE, DEPTH_ATTACK, up);
        if (r.curses.contains(Curse.HIDE)) boost(m, Attributes.MAX_HEALTH, CURSE_HP, Curse.HP);
        if (r.curses.contains(Curse.FANG)) boost(m, Attributes.ATTACK_DAMAGE, CURSE_ATTACK, Curse.ATTACK);
        if (r.curses.contains(Curse.SWIFT)) boost(m, Attributes.MOVEMENT_SPEED, CURSE_SPEED, Curse.SPEED);
        m.setHealth(m.getMaxHealth());
        m.setPersistenceRequired();
        m.addTag(Scenes.TAG);
        m.setBagOnly(EXP_SHARE);
        if (!level.addFreshEntity(m)) return null;
        r.mobs.add(m);
        r.spawned++;
        MobFx.play(level, MobFx.Kind.APPEAR, m.position(), m.getBbWidth() + 0.6, m.hitColor());
        if (boss) m.onDungeonSpawn();
        return m;
    }

    private static void boost(MmmoMob m, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> a, net.minecraft.resources.ResourceLocation id, double up) {
        AttributeInstance i = m.getAttribute(a);
        if (i != null && up > 0) i.addOrReplacePermanentModifier(new AttributeModifier(id, up, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static final List<String> TRICKS = List.of(TrickDef.VENT, TrickDef.SOULS, TrickDef.BEAM, TrickDef.NEST, TrickDef.ECHO, TrickDef.FLAME);

    /** 部屋の仕掛け(ダンジョンと同じ物。覚える仕掛けは敵を倒してから)。 */
    private static void trick(ServerLevel level, Run r, List<ServerPlayer> ps) {
        RuinRooms.Theme t = r.room.theme;
        String kind = r.trick != null ? r.kind : (r.kind = TRICKS.get((int) Math.floorMod(r.room.seed, TRICKS.size())));
        if (TrickDef.ECHO.equals(kind) && !r.mobs().isEmpty()) return;
        stopTrick(r);
        TrickDef d = new TrickDef(kind, t.trim, t.light, t.color, TrickDef.VENT.equals(kind) ? t.vent : TrickDef.FLAME.equals(kind) ? t.flame : "");
        RuinRooms.Room m = r.room;
        r.trick = DungeonTricks.start(level, "ruins" + r.slot, d, DungeonTricks.layout(level, m.cx, m.cz, RuinRooms.FEET, m.shape.hw, m.shape.hd, d), new Tricks.Host() {
            @Override
            public List<MmmoMob> call(ServerLevel l, Vec3 near, int n, double min, double max, @Nullable ServerPlayer who) {
                List<MmmoMob> out = new ArrayList<>();
                for (int i = 0; i < n && r.mobs().size() < 10; i++) {
                    MmmoMob x = spawn(l, r, t.mobs.get(l.random.nextInt(t.mobs.size())).get(), ps, false);
                    if (x != null) out.add(x);
                }
                return out;
            }

            @Override
            public void ended(Tricks.Run x, boolean win, List<ServerPlayer> near) {
                r.solved = win;
                r.retryAt = win ? 0 : level.getGameTime() + AGAIN;
                for (ServerPlayer p : near) p.sendSystemMessage(Component.translatable(win ? r.mobs().isEmpty() ? "mmmo.trick.room.open" : "mmmo.trick.room.win" : "mmmo.trick.room.lose"));
            }
        }, ps);
    }

    private static void stopTrick(Run r) {
        if (r.trick != null) DungeonTricks.stop(r.trick);
        r.trick = null;
        r.retryAt = 0;
    }

    private static void spring(ServerLevel level, Run r, List<ServerPlayer> ps) {
        BlockPos c = r.room.pos(0, 0);
        r.props.add(prop(level, Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), Vec3.atBottomCenterOf(c), 0, 0, 0, 3, 0.35F, 3));
        r.props.add(prop(level, r.room.theme.light.defaultBlockState(), Vec3.atBottomCenterOf(c), 0, 0.35F, 0, 0.9F, 0.9F, 0.9F));
        level.playSound(null, c, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 2F, 0.8F);
        for (ServerPlayer p : ps) p.sendSystemMessage(Component.translatable("mmmo.ruins.spring.there"));
    }

    // ---- 片付けた後

    private static void clear(ServerLevel level, Run r, List<ServerPlayer> ps) {
        stopTrick(r);
        prize(level, r, ps);
        for (ServerPlayer p : ps) {
            p.heal((float) (p.getMaxHealth() * (CLEAR_HEAL + BoonEffects.PLUME_HEAL * r.boon(p.getUUID(), Boon.PLUME))));
            reached(p, r.depth);
        }
        r.state = State.CHOOSE;
        r.stateAt = level.getGameTime();
        r.hold = 0;
        r.chosen = -1;
        r.doors.clear();
        r.doors.addAll(roll(level.random, r.depth + 1, r.door.kind(), r.curses, r.boons.values()));
        r.doors.add(new Door(Kind.EXIT, Prize.NONE, null));
        for (int i = 0; i < r.doors.size(); i++) gate(level, r, i);
        boolean boss = r.door.kind() == Kind.BOSS;
        if (boss || r.door.kind() == Kind.SPRING) {
            for (ServerPlayer p : ps) r.picks.put(p.getUUID(), offer(level.random, boss, r.boons.get(p.getUUID())));
            stand(level, r, boss);
        }
        level.playSound(null, r.room.pos(0, 0), SoundEvents.END_PORTAL_SPAWN, SoundSource.AMBIENT, 0.5F, 1.6F);
        for (ServerPlayer p : ps) p.sendSystemMessage(Component.translatable(bossDepth(r.depth) ? "mmmo.ruins.choose.boss" : "mmmo.ruins.choose"));
    }

    // ---- 真ん中の台で選ぶ

    /** 選べる物。主 = 強い加護 3 つ(主の加護と、そろっていれば合わせ加護。尽きたら技の加護)、泉 = 体力の回復か、持っている加護を 1 段上げる。 */
    public static RuinsPickPayload offer(RandomSource rand, boolean boss, Map<Boon, Integer> have) {
        List<Boon> out = new ArrayList<>(), more = new ArrayList<>();
        java.util.Random shuffle = new java.util.Random(rand.nextLong());
        if (boss) {
            for (Boon b : Boon.of(Boon.Tier.LORD)) if (have.getOrDefault(b, 0) == 0) more.add(b);
            Collections.shuffle(more, shuffle);
            List<Boon> duo = new ArrayList<>(Boon.of(Boon.Tier.DUO).stream().filter(b -> Boon.ready(b, have)).toList());
            Collections.shuffle(duo, shuffle);
            if (!duo.isEmpty()) out.add(duo.getFirst());
            out.addAll(more);
            more = new ArrayList<>(Boon.of(Boon.Tier.ART).stream().filter(b -> have.getOrDefault(b, 0) < b.max).toList());
            Collections.shuffle(more, shuffle);
            out.addAll(more);
            for (Boon b : Boon.of(Boon.Tier.BASE)) if (have.getOrDefault(b, 0) < b.max) out.add(b);
            out = new ArrayList<>(out.subList(0, Math.min(BOSS_PICKS, out.size())));
            Collections.shuffle(out, shuffle);
        } else {
            for (Boon b : Boon.values()) if (have.getOrDefault(b, 0) > 0 && have.get(b) < b.max) more.add(b);
            Collections.shuffle(more, shuffle);
            out.addAll(more.subList(0, Math.min(SPRING_BOONS, more.size())));
            Collections.sort(out);
        }
        List<Integer> options = new ArrayList<>(), to = new ArrayList<>();
        if (!boss || out.isEmpty()) {
            options.add(RuinsPickPayload.HEAL);
            to.add(0);
        }
        for (Boon b : out) {
            options.add(b.ordinal() + 1);
            to.add(have.getOrDefault(b, 0) + 1);
        }
        return new RuinsPickPayload(boss, options, to);
    }

    /** 選ぶ台(泉の部屋は、泉がそのまま台)。 */
    private static void stand(ServerLevel level, Run r, boolean boss) {
        Vec3 c = Vec3.atBottomCenterOf(r.room.pos(0, 0));
        if (boss) {
            r.props.add(prop(level, r.room.theme.trim.defaultBlockState(), c, 0, 0, 0, 1.4F, 0.35F, 1.4F));
            r.props.add(prop(level, r.room.theme.light.defaultBlockState(), c, 0, 0.35F, 0, 0.8F, 0.55F, 0.8F));
            r.props.add(icon(level, c.add(0, 1.5, 0), net.minecraft.world.item.Items.NETHER_STAR, 0.9F));
        }
        r.props.add(label(level, c.add(0, boss ? 2.2 : 1.9, 0), Component.translatable(boss ? "mmmo.ruins.pick.boss.sign" : "mmmo.ruins.pick.spring.sign")));
    }

    /** 台の輪に入った人へ、選ぶ画面を開く(閉じた人は、輪を出て入り直すとまた開く)。 */
    private static void ask(ServerLevel level, Run r, List<ServerPlayer> ps) {
        if (r.picks.isEmpty() || level.getGameTime() - r.stateAt < PICK_WAIT) return;
        BlockPos c = r.room.pos(0, 0);
        for (ServerPlayer p : ps) {
            double d = Math.hypot(p.getX() - c.getX() - 0.5, p.getZ() - c.getZ() - 0.5);
            if (d > PICK_R) r.asked.remove(p.getUUID());
            else if (r.picks.containsKey(p.getUUID()) && r.asked.add(p.getUUID()) && p.connection != null) PacketDistributor.sendToPlayer(p, r.picks.get(p.getUUID()));
        }
    }

    /** 選んだ(画面から)。 */
    public static boolean picked(ServerPlayer p, int index) {
        Run r = of(p);
        RuinsPickPayload o = r == null ? null : r.picks.get(p.getUUID());
        if (o == null || r.state != State.CHOOSE || index < 0 || index >= o.options().size()) return false;
        r.picks.remove(p.getUUID());
        Boon b = RuinsPickPayload.boon(o.options().get(index));
        if (b == null) {
            p.heal((float) (p.getMaxHealth() * SPRING_HEAL));
            p.serverLevel().sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 1.4, p.getZ(), 8, 0.5, 0.4, 0.5, 0);
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.5F, 1.2F);
            p.sendSystemMessage(Component.translatable("mmmo.ruins.spring"));
        } else {
            give(p.serverLevel(), r, p, b, 1);
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1F, 1.4F);
        }
        return true;
    }

    /** 加護を渡す。 */
    private static void give(ServerLevel level, Run r, ServerPlayer p, Boon b, int times) {
        Map<Boon, Integer> have = r.boons.get(p.getUUID());
        if (have == null) return;
        have.put(b, Math.min(b.max, have.getOrDefault(b, 0) + times));
        Boon.apply(p, have);
        if (b == Boon.LIFE || b == Boon.HEART) p.heal(p.getMaxHealth() * (b == Boon.HEART ? 0.2F : 0.1F * times));
        if (b == Boon.SHELL) BoonEffects.onRoom(p);
        level.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 24, 0.5, 0.8, 0.5, 0.05);
        p.sendSystemMessage(b.max == 1 ? Component.translatable("mmmo.ruins.got.boon.one", b.title(), b.desc()) : Component.translatable("mmmo.ruins.got.boon", b.title(), have.get(b), b.max, b.desc()));
    }

    /** まだ選んでいない人が居て、扉を開けられないか。組なら PICK_LIMIT の後は、一番目を選んだ事にして進める。 */
    private static boolean waiting(ServerLevel level, Run r, List<ServerPlayer> ps) {
        List<ServerPlayer> left = ps.stream().filter(p -> r.picks.containsKey(p.getUUID())).toList();
        if (left.isEmpty()) return false;
        if (ps.size() > 1 && level.getGameTime() - r.stateAt >= PICK_LIMIT) {
            for (ServerPlayer p : left) picked(p, 0);
            return false;
        }
        for (ServerPlayer p : ps) p.displayClientMessage(Component.translatable(left.contains(p) ? "mmmo.ruins.pick.you" : "mmmo.ruins.pick.others"), true);
        return true;
    }

    // ---- 扉

    /** 加護の扉の中身: 合わせ加護がそろっていれば出やすく、残りは技と能力。上限の物は出ない。 */
    private static Boon boon(RandomSource rand, List<Door> out, java.util.Collection<Map<Boon, Integer>> have) {
        List<Boon> duo = Boon.of(Boon.Tier.DUO).stream().filter(b -> have.stream().anyMatch(m -> Boon.ready(b, m)) && out.stream().noneMatch(d -> d.boon() == b)).toList();
        if (!duo.isEmpty() && rand.nextDouble() < DUO_CHANCE) return duo.get(rand.nextInt(duo.size()));
        for (int t = 0; t < 40; t++) {
            List<Boon> from = Boon.of(rand.nextDouble() < ART_CHANCE ? Boon.Tier.ART : Boon.Tier.BASE);
            Boon pick = from.get(rand.nextInt(from.size()));
            if (pick == Boon.RETURN && rand.nextInt(3) != 0) continue;   // 巻き戻しは出にくい
            if (!have.isEmpty() && have.stream().allMatch(m -> m.getOrDefault(pick, 0) >= pick.max) || out.stream().anyMatch(d -> d.boon() == pick)) continue;
            return pick;
        }
        return Boon.POWER;
    }

    /** 次の深さの扉。主の手前は 1 枚だけ。3 枚のうち 1 枚は必ず加護。泉は続けて出ない。4 枚目に、まだ受けていない呪いの扉が出る事がある。 */
    public static List<Door> roll(RandomSource rand, int next, Kind last, Set<Curse> cursed, java.util.Collection<Map<Boon, Integer>> have) {
        if (bossDepth(next)) return new ArrayList<>(List.of(new Door(Kind.BOSS, Prize.NONE, null)));
        List<Door> out = new ArrayList<>();
        boolean spring = false;
        for (int i = 0; i < 3; i++) {
            double k = rand.nextDouble();
            Kind kind = k < 0.40 ? Kind.FIGHT : k < 0.64 ? Kind.HARD : k < 0.90 ? Kind.TRICK : Kind.SPRING;
            if (kind == Kind.SPRING && (spring || last == Kind.SPRING || i == 0)) kind = Kind.FIGHT;
            spring |= kind == Kind.SPRING;
            if (kind == Kind.SPRING) {
                out.add(new Door(kind, Prize.NONE, null));
                continue;
            }
            double q = rand.nextDouble();
            Prize prize = i == 0 || q < 0.45 ? Prize.BOON : q < 0.65 ? Prize.VEL : q < 0.83 ? Prize.GEAR : Prize.STONE;
            Boon b = prize == Prize.BOON ? boon(rand, out, have) : null;
            if (b != null && b.max == 1 && kind == Kind.HARD) kind = Kind.FIGHT;   // 重ならない加護は、二つ分にならない
            out.add(new Door(kind, prize, b));
        }
        Collections.shuffle(out, new java.util.Random(rand.nextLong()));
        List<Curse> left = java.util.Arrays.stream(Curse.values()).filter(c -> !cursed.contains(c)).toList();
        if (!left.isEmpty() && rand.nextDouble() < Curse.CHANCE) {
            double k = rand.nextDouble(), q = rand.nextDouble();
            out.add(new Door(k < 0.45 ? Kind.FIGHT : k < 0.8 ? Kind.HARD : Kind.TRICK, q < 0.4 ? Prize.VEL : q < 0.75 ? Prize.GEAR : Prize.STONE, null, left.get(rand.nextInt(left.size()))));
        }
        return out;
    }

    /** もらえる物(強敵は 2 倍、主はまとめて)。 */
    private static void prize(ServerLevel level, Run r, List<ServerPlayer> ps) {
        int times = r.door.kind() == Kind.HARD ? 2 : 1, lv = level(r.base, r.depth);
        long bagOfVel = Math.round(Baseline.mobVel(Baseline.data(), MobRole.ELITE, lv) * VEL_KILLS);
        if (r.door.kind() == Kind.BOSS) {
            long[] was = r.bag();
            r.vel += Math.round(bagOfVel * 2 * r.gain());
            r.gear += r.gain();
            r.stones += 2 * r.gain();
            r.packs += r.gain();
            long[] is = r.bag();
            tell(ps, Component.translatable("mmmo.ruins.got.boss", num(is[0] - was[0]), is[1] - was[1], is[2] - was[2], is[3] - was[3]));
            return;
        }
        long[] was = r.bag();
        switch (r.door.prize()) {
            case VEL -> {
                r.vel += Math.round(bagOfVel * times * r.gain());
                tell(ps, Component.translatable("mmmo.ruins.got.vel", num(r.bag()[0] - was[0])));
            }
            case GEAR -> {
                r.gear += times * r.gain();
                tell(ps, Component.translatable("mmmo.ruins.got.gear", r.bag()[1] - was[1]));
            }
            case STONE -> {
                r.stones += times * (1 + r.depth / 10) * r.gain();
                tell(ps, Component.translatable("mmmo.ruins.got.stone", r.bag()[2] - was[2]));
            }
            case BOON -> {
                Boon b = r.door.boon();
                for (ServerPlayer p : ps) {
                    Map<Boon, Integer> have = r.boons.get(p.getUUID());
                    // 合わせ加護: 2 つがそろっていない人は、足りない方をもらう
                    Boon mine = b.tier != Boon.Tier.DUO || Boon.ready(b, have) || have.getOrDefault(b, 0) > 0 ? b : Boon.PARTS.get(b).stream().filter(x -> have.getOrDefault(x, 0) == 0).findFirst().orElse(b);
                    give(level, r, p, mine, times);
                }
                level.playSound(null, r.room.pos(0, 0), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.2F, 1.4F);
            }
            default -> {}
        }
    }

    /** 扉の見た目: 2 本の柱と梁、色の付いた膜、上に札。 */
    private static void gate(ServerLevel level, Run r, int i) {
        Door d = r.doors.get(i);
        boolean black = d.curse() != null, exit = d.kind() == Kind.EXIT || black;   // 横向きに立つ扉
        BlockPos at = place(r, i);
        Vec3 c = Vec3.atBottomCenterOf(at).add(black ? -1.4 : exit ? 1.4 : 0, 0, exit ? 0 : -1.4);
        BlockState post = black ? Blocks.CRYING_OBSIDIAN.defaultBlockState() : r.room.theme.trim.defaultBlockState(), glass = black ? Blocks.BLACK_STAINED_GLASS.defaultBlockState() : d.kind().glass.defaultBlockState();
        for (int s = -1; s <= 1; s += 2) r.props.add(exit ? prop(level, post, c, 0, 0, s * 1.2F, 0.45F, 3, 0.45F) : prop(level, post, c, s * 1.2F, 0, 0, 0.45F, 3, 0.45F));
        r.props.add(exit ? prop(level, post, c, 0, 3, 0, 0.6F, 0.4F, 3) : prop(level, post, c, 0, 3, 0, 3, 0.4F, 0.6F));
        r.props.add(exit ? prop(level, glass, c, 0, 0, 0, 0.08F, 3, 2) : prop(level, glass, c, 0, 0, 0, 2, 3, 0.08F));
        r.props.add(label(level, c.add(0, 3.8, 0), sign(r, d)));
        if (d.boon() != null) r.props.add(icon(level, c.add(0, 1.7, 0.35), d.boon().icon, 1F));
        if (black) r.props.add(icon(level, c.add(0.35, 1.7, 0), net.minecraft.world.item.Items.FERMENTED_SPIDER_EYE, 1F));
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y + 1.5, c.z, 30, 0.6, 1, 0.6, 0.02);
    }

    private static BlockPos place(Run r, int i) {
        if (r.doors.get(i).kind() == Kind.EXIT) return r.room.exit();
        if (r.doors.get(i).curse() != null) return r.room.curse();
        return r.doors.size() == 2 ? r.room.door(1) : r.room.door(i);
    }

    /** 札の文: 部屋の種類と、もらえる物。 */
    private static Component sign(Run r, Door d) {
        Component head = Component.translatable(d.kind().key());
        if (d.kind() == Kind.EXIT) return head.copy().append("\n").append(Component.translatable(bossDepth(r.depth) ? "mmmo.ruins.sign.exit.all" : "mmmo.ruins.sign.exit.half"));
        Component line = switch (d.prize()) {
            case BOON -> Component.translatable(d.boon().tier == Boon.Tier.DUO ? "mmmo.ruins.sign.duo" : "mmmo.ruins.sign.boon", d.boon().title()).withColor(d.boon().color);
            case VEL -> Component.translatable("mmmo.ruins.sign.vel");
            case GEAR -> Component.translatable("mmmo.ruins.sign.gear");
            case STONE -> Component.translatable("mmmo.ruins.sign.stone");
            default -> Component.translatable(d.kind() == Kind.SPRING ? "mmmo.ruins.sign.spring" : "mmmo.ruins.sign.boss");
        };
        if (d.kind() == Kind.HARD) line = Component.translatable("mmmo.ruins.sign.double", line);
        if (d.curse() != null) return Component.translatable("mmmo.ruins.sign.curse", d.curse().title()).withColor(0xFF7A6A).append("\n").append(d.curse().desc().copy().withColor(0xE8E2D0))
                .append("\n").append(Component.translatable("mmmo.ruins.sign.curse.prize", head, line).withColor(0xE8E2D0)).append("\n").append(Component.translatable("mmmo.ruins.sign.curse.gain", Math.round(Curse.GAIN * 100)).withColor(0xF6CB57));
        return head.copy().append("\n").append(line);
    }

    private static void choose(ServerLevel level, Run r, List<ServerPlayer> ps) {
        ask(level, r, ps);
        int at = -1;
        for (int i = 0; i < r.doors.size() && at < 0; i++) {
            BlockPos d = place(r, i);
            for (ServerPlayer p : ps) if (Math.hypot(p.getX() - d.getX() - 0.5, p.getZ() - d.getZ() - 0.5) < DOOR_R) at = i;
        }
        r.hold = at >= 0 && at == r.chosen ? r.hold + STEP : 0;
        r.chosen = at;
        if (at < 0 || r.hold < HOLD) return;
        Door d = r.doors.get(at);
        if (d.kind() == Kind.EXIT) {
            double keep = bossDepth(r.depth) ? 1 : KEEP;
            for (ServerPlayer p : ps) leave(level, r, p, keep, true);
            close(level, r);
            return;
        }
        if (waiting(level, r, ps)) {
            r.hold = 0;
            return;
        }
        wipe(r);
        r.doors.clear();
        r.hold = 0;
        r.chosen = -1;
        r.door = d;
        if (d.curse() != null) {
            r.curses.add(d.curse());
            for (ServerPlayer p : ps) p.sendSystemMessage(Component.translatable("mmmo.ruins.cursed", d.curse().title(), d.curse().desc(), Math.round(r.gain() * 100)));
            level.playSound(null, ps.getFirst().blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.AMBIENT, 0.35F, 1.4F);
        }
        for (ServerPlayer p : ps) p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
        level.playSound(null, ps.getFirst().blockPosition(), SoundEvents.PORTAL_TRIGGER, SoundSource.AMBIENT, 0.4F, 1.6F);
        prepare(level, r);
    }

    private static void wipe(Run r) {
        for (Entity e : r.props) if (e != null) e.discard();
        r.props.clear();
    }

    // ---- 袋

    /** 抜ける: 加護を外し、袋の中身の keep の割合を受け取って、遺跡守の前へ帰る。 */
    private static void leave(ServerLevel level, Run r, ServerPlayer p, double keep, boolean go) {
        r.crew.remove(p.getUUID());
        r.boons.remove(p.getUUID());
        r.picks.remove(p.getUUID());
        Boon.apply(p, Map.of());
        r.bar.removePlayer(p);
        if (r.sent.remove(p.getUUID()) != null && p.connection != null) out(p);
        if (go) sendHome(p);
        pay(p, bag(r, keep), r.depth, level(r.base, Math.max(1, r.depth)));
    }

    private static void out(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, SceneViewPayload.none("ruins"));
        PacketDistributor.sendToPlayer(p, RuinsStatePayload.OUT);
    }

    /** 袋の keep の割合(端数は切り捨て)。 */
    public static long[] bag(Run r, double keep) {
        long[] b = r.bag();
        return new long[] {(long) (b[0] * keep), (long) (b[1] * keep), (long) (b[2] * keep), (long) (b[3] * keep)};
    }

    /** 端数を切り捨てる(足し算の誤差で 1 つ減らないように)。 */
    private static long whole(double v) {
        return (long) Math.floor(v + 1e-6);
    }

    private static void pay(ServerPlayer p, long[] bag, int depth, int lv) {
        if (bag[0] > 0) Money.add(p, bag[0]);
        for (int i = 0; i < bag[1]; i++) Mail.give(p, Gear.markUnidentified(GearGen.create(Baseline.data(), GearGen.randomItem(Progression.get(p).classId(), p.getRandom(), false), lv, GearGen.rollRarity(Baseline.data(), p.getRandom()), p.getRandom())));
        if (bag[2] > 0) Mail.give(p, new ItemStack(ModItems.ENHANCE_STONE.get(), (int) bag[2]));
        if (bag[3] > 0) Mail.give(p, new ItemStack(ModItems.CARD_PACK.get(), (int) bag[3]));
        p.sendSystemMessage(Component.translatable("mmmo.ruins.result", depth, best(p)));
        p.sendSystemMessage(Component.translatable("mmmo.ruins.result.bag", num(bag[0]), bag[1], bag[2], bag[3]));
    }

    private static void close(ServerLevel level, Run r) {
        RUNS.remove(r.slot);
        r.over = true;
        stopTrick(r);
        wipe(r);
        r.field.clear();
        for (MmmoMob m : r.mobs) if (m.isAlive()) m.discard();
        r.mobs.clear();
        r.bar.removeAllPlayers();
        if (r.room != null) for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(r.room.pos(0, 0)).inflate(RuinRooms.REACH, 24, RuinRooms.REACH))) e.discard();
        for (ServerPlayer p : List.copyOf(level.players())) if (r.crew.contains(p.getUUID())) leave(level, r, p, KEEP, true);
    }

    // ---- 見せる

    private static void show(Run r, List<ServerPlayer> ps) {
        boolean choose = r.state == State.CHOOSE;
        r.bar.setName(choose ? Component.translatable("mmmo.ruins.bar.choose", r.depth)
                : r.mobs().isEmpty() ? Component.translatable("mmmo.ruins.bar.quiet", r.depth) : Component.translatable("mmmo.ruins.bar", r.depth, r.mobs().size()));
        r.bar.setProgress(choose || r.spawned == 0 ? 1F : Math.clamp(r.mobs().size() / (float) r.spawned, 0F, 1F));
        List<SceneViewPayload.Mark> marks = new ArrayList<>();
        if (choose) for (int i = 0; i < r.doors.size(); i++) marks.add(new SceneViewPayload.Mark(SceneViewPayload.ZONE, place(r, i), (float) DOOR_R));
        for (ServerPlayer p : ps) {
            r.bar.addPlayer(p);
            if (p.connection == null) continue;
            List<SceneViewPayload.Mark> mine = new ArrayList<>(marks);
            if (r.picks.containsKey(p.getUUID())) mine.add(new SceneViewPayload.Mark(SceneViewPayload.ZONE, r.room.pos(0, 0), (float) PICK_R));
            SceneViewPayload v = new SceneViewPayload("ruins", mine, "", List.of(), r.hold > 0 ? new SceneViewPayload.Bar(SceneViewPayload.WORK, r.hold / (float) HOLD, 0L, 0) : SceneViewPayload.Bar.OFF);
            if (!v.equals(r.sent.put(p.getUUID(), v))) PacketDistributor.sendToPlayer(p, v);
            List<Integer> have = new ArrayList<>();
            for (Boon b : Boon.values()) have.add(r.boon(p.getUUID(), b));
            RuinsStatePayload c = new RuinsStatePayload(r.depth, r.door.kind().ordinal(), List.of((int) Math.min(Integer.MAX_VALUE, r.vel), (int) r.bag()[1], (int) r.bag()[2], (int) r.bag()[3]), have,
                    r.curses.stream().map(Curse::ordinal).toList(), (int) Math.round(r.gain() * 100));
            if (!c.equals(r.card.put(p.getUUID(), c))) PacketDistributor.sendToPlayer(p, c);
        }
    }

    private static String num(long v) {
        return String.format("%,d", v);
    }

    private static void tell(List<ServerPlayer> ps, Component c) {
        for (ServerPlayer p : ps) p.sendSystemMessage(c);
    }

    private static void title(List<ServerPlayer> ps, Component title, Component line) {
        for (ServerPlayer p : ps) {
            if (p.connection == null) continue;
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(6, 40, 12));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(line));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(title));
        }
    }

    private static ListTag floats(float... v) {
        ListTag l = new ListTag();
        for (float f : v) l.add(FloatTag.valueOf(f));
        return l;
    }

    /** 浮かぶ品(扉の加護・台)。 */
    @Nullable
    private static Entity icon(ServerLevel level, Vec3 at, net.minecraft.world.item.Item item, float size) {
        Display.ItemDisplay e = EntityType.ITEM_DISPLAY.create(level);
        if (e == null) return null;
        CompoundTag tag = new CompoundTag(), tr = new CompoundTag(), light = new CompoundTag();
        tag.put("item", new ItemStack(item).save(level.registryAccess()));
        tag.putString("item_display", "gui");
        tag.putString("billboard", "center");
        tr.put("translation", floats(0, 0, 0));
        tr.put("scale", floats(size, size, 0.05F));
        tr.put("left_rotation", floats(0, 0, 0, 1));
        tr.put("right_rotation", floats(0, 0, 0, 1));
        tag.put("transformation", tr);
        light.putInt("sky", 15);
        light.putInt("block", 15);
        tag.put("brightness", light);
        e.load(tag);
        e.moveTo(at.x, at.y, at.z, 0F, 0F);
        e.addTag(Scenes.TAG);
        return level.addFreshEntity(e) ? e : null;
    }

    @Nullable
    static Entity prop(ServerLevel level, BlockState s, Vec3 at, float x, float y, float z, float w, float h, float d) {
        Display.BlockDisplay e = EntityType.BLOCK_DISPLAY.create(level);
        if (e == null) return null;
        CompoundTag tag = new CompoundTag(), tr = new CompoundTag(), light = new CompoundTag();
        tag.put("block_state", NbtUtils.writeBlockState(s));
        tr.put("translation", floats(x - w / 2, y, z - d / 2));
        tr.put("scale", floats(w, h, d));
        tr.put("left_rotation", floats(0, 0, 0, 1));
        tr.put("right_rotation", floats(0, 0, 0, 1));
        tag.put("transformation", tr);
        light.putInt("sky", 15);
        light.putInt("block", 15);
        tag.put("brightness", light);
        e.load(tag);
        e.moveTo(at.x, at.y, at.z, 0F, 0F);
        e.addTag(Scenes.TAG);
        return level.addFreshEntity(e) ? e : null;
    }

    @Nullable
    private static Entity label(ServerLevel level, Vec3 at, Component text) {
        Display.TextDisplay e = EntityType.TEXT_DISPLAY.create(level);
        if (e == null) return null;
        CompoundTag tag = new CompoundTag(), light = new CompoundTag();
        tag.putString("text", Component.Serializer.toJson(text, level.registryAccess()));
        tag.putString("billboard", "center");
        tag.putInt("background", 0xC0201828);
        CompoundTag tr = new CompoundTag();
        tr.put("translation", floats(0, 0, 0));
        tr.put("scale", floats(2.1F, 2.1F, 2.1F));   // 入口からも読める大きさ
        tr.put("left_rotation", floats(0, 0, 0, 1));
        tr.put("right_rotation", floats(0, 0, 0, 1));
        tag.put("transformation", tr);
        light.putInt("sky", 15);
        light.putInt("block", 15);
        tag.put("brightness", light);
        e.load(tag);
        e.moveTo(at.x, at.y, at.z, 0F, 0F);
        e.addTag(Scenes.TAG);
        return level.addFreshEntity(e) ? e : null;
    }

    // ---- 倒れる・切れる

    /** 巻き戻しの加護: 1 度だけ、倒れずに体力の半分で立ち上がる。吸命の加護: 敵を倒すと体力が戻る。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && ModDimensions.isRuins(p.level())) {
            if (revive(p)) event.setCanceled(true);
            return;
        }
        if (event.getEntity() instanceof MmmoMob m && ModDimensions.isRuins(m.level())) {
            ServerPlayer p = event.getSource().getEntity() instanceof ServerPlayer s ? s : m.getKillCredit() instanceof ServerPlayer k ? k : null;
            Run r = p == null ? null : of(p);
            int n = r == null ? 0 : r.boon(p.getUUID(), Boon.DRAIN);
            if (n > 0) p.heal((float) (p.getMaxHealth() * Boon.DRAIN_HEAL * n));
            if (r != null) BoonEffects.onKill(p, m);
            if (m.level() instanceof ServerLevel level) for (Run x : RUNS.values()) if (x.mobs.contains(m) && x.curses.contains(Curse.BURST)) BoonEffects.burst(level, x, m);
        }
    }

    /** 遺跡の敵は、素材も落とさない(報酬は袋だけ)。 */
    @SubscribeEvent
    public static void onDrops(net.neoforged.neoforge.event.entity.living.LivingDropsEvent event) {
        if (event.getEntity() instanceof MmmoMob m && m.bagOnly()) event.setCanceled(true);
    }

    public static boolean revive(ServerPlayer p) {
        Run r = of(p);
        if (r == null || r.boon(p.getUUID(), Boon.RETURN) <= 0) return false;
        r.boons.get(p.getUUID()).remove(Boon.RETURN);
        p.setHealth(p.getMaxHealth() * 0.5F);
        p.removeAllEffects();
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 4, false, false));
        p.serverLevel().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1, p.getZ(), 60, 0.6, 1, 0.6, 0.3);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1F, 1.1F);
        p.sendSystemMessage(Component.translatable("mmmo.ruins.revive"));
        return true;
    }

    /** 倒れた(DeathPenalty から): 遺跡守の前で目を覚まし、その時に袋の半分を受け取る。所持金は減らない。 */
    public static void fell(ServerPlayer p) {
        Vec3 at = home();
        p.setRespawnPosition(ModDimensions.WORLD, BlockPos.containing(at), 180F, true, false);
        Run r = of(p);
        if (r == null) return;
        long[] bag = bag(r, KEEP);
        int depth = r.depth, lv = level(r.base, Math.max(1, r.depth));
        r.crew.remove(p.getUUID());
        r.boons.remove(p.getUUID());
        r.picks.remove(p.getUUID());
        r.bar.removePlayer(p);
        r.sent.remove(p.getUUID());
        UUID u = p.getUUID();
        OWED.put(u, () -> {
            ServerPlayer now = Parties.find(p.server, u);
            if (now != null) pay(now, bag, depth, lv);
        });
    }

    private static void settle(ServerPlayer p) {
        Runnable r = OWED.remove(p.getUUID());
        if (r != null) r.run();
    }

    @SubscribeEvent
    public static void onRespawned(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !OWED.containsKey(p.getUUID())) return;
        Boon.apply(p, Map.of());
        if (p.connection != null) out(p);
        settle(p);
    }

    /** 接続が切れた: 途中で帰ったのと同じ(袋の半分)。次に入った時は遺跡守の前。 */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Run r = of(p);
        if (r != null) {
            r.crew.remove(p.getUUID());
            r.boons.remove(p.getUUID());
            r.picks.remove(p.getUUID());
            Boon.apply(p, Map.of());
            pay(p, bag(r, KEEP), r.depth, level(r.base, Math.max(1, r.depth)));
        }
        settle(p);
    }

    /** 保存から戻った、前の敵と扉は消す。 */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && ModDimensions.isRuins(event.getLevel()) && !(event.getEntity() instanceof Player)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        RUNS.clear();
        OWED.clear();
    }

    // ---- 確認とテスト

    /** 確認用(コマンド): 深さと部屋の種類を選んで入る。 */
    public static boolean go(ServerPlayer p, int depth, String kind, String theme) {
        ServerLevel level = p.server.getLevel(ModDimensions.RUINS);
        if (level == null) return false;
        Run old = of(p);
        if (old != null) close(level, old);
        int slot = 0;
        while (RUNS.containsKey(slot)) slot++;
        Run r = open(level, slot, List.of(p));
        jump(level, r, depth, kind, theme);
        r.next.build(level, Integer.MAX_VALUE);
        arrive(level, r, List.of(p));
        return true;
    }

    /** 確認用(コマンド): 加護を 1 段もらうか、呪いを受ける。 */
    public static boolean hand(ServerPlayer p, String name) {
        Run r = of(p);
        if (r == null) return false;
        for (Boon b : Boon.values()) if (b.name().equalsIgnoreCase(name)) {
            give(p.serverLevel(), r, p, b, 1);
            return true;
        }
        for (Curse c : Curse.values()) if (c.name().equalsIgnoreCase(name)) return r.curses.add(c);
        return false;
    }

    private static void jump(ServerLevel level, Run r, int depth, String kind, String theme) {
        r.depth = depth - 1;
        for (RuinRooms.Theme t : RuinRooms.Theme.values()) if (t.name().equalsIgnoreCase(theme)) Collections.swap(r.themes, r.themes.indexOf(t), (depth - 1) / BAND % r.themes.size());
        for (Kind k : Kind.values()) if (k.name().equalsIgnoreCase(kind)) r.door = new Door(k, k == Kind.SPRING || k == Kind.BOSS ? Prize.NONE : Prize.BOON, k == Kind.SPRING || k == Kind.BOSS ? null : Boon.POWER);
        r.side ^= 1;
        prepare(level, r);
    }

    /** テスト用: 今の次元で 1 組を始める(人は居る所のまま、部屋は建てる)。 */
    public static Run forTest(ServerLevel level, int slot, ServerPlayer p, int depth, String kind, String theme) {
        Run r = open(level, slot, List.of(p));
        jump(level, r, depth, kind, theme);
        r.next.build(level, Integer.MAX_VALUE);
        arrive(level, r, List.of(p));
        return r;
    }

    public static void stepForTest(ServerLevel level, Run r, List<ServerPlayer> ps, long now) {
        if (r.state == State.MOVE) {
            if (r.next.build(level, Integer.MAX_VALUE)) arrive(level, r, ps);
        } else if (r.state == State.FIGHT) {
            r.stateAt = now - GRACE;
            fight(level, r, ps, now);
        } else choose(level, r, ps);
    }

    public static BlockPos doorForTest(Run r, int i) {
        return place(r, i);
    }

    /** テスト用: 加護を渡す・呪いを受ける・部屋を片付けた事にする。 */
    public static void giveForTest(Run r, ServerPlayer p, Boon b, int n) {
        give(p.serverLevel(), r, p, b, n);
    }

    public static void curseForTest(Run r, Curse c) {
        r.curses.add(c);
    }

    public static int patchesForTest(Run r) {
        return r.field.size();
    }

    public static void tickFieldForTest(ServerLevel level, Run r, List<ServerPlayer> ps, long now) {
        BoonEffects.tick(level, r, ps, now);
    }

    public static void solveForTest(Run r) {
        r.solved = true;
        stopTrick(r);
    }

    public static void closeForTest(ServerLevel level, Run r) {
        close(level, r);
    }
}
