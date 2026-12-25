package com.mmmo.world;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.loot.GearGen;
import com.mmmo.Mmmo;
import com.mmmo.mob.MmmoMob;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * ダンジョンの進行(一覧は Dungeons。どのダンジョンも同じ流れ)。状態は世界とダンジョンごとにメモリだけに持つ(サーバーの起動時と、中に誰も居なくなって RESET_TICKS 経った時に作り直す)。
 * 流れ: 段の部屋に入る → 入口の通路を封じて波を順に出す → 全滅で封印を解いて次の段 → 主を倒すと再挑戦の待ち時間を記録 →
 * 宝の間の報酬の床(真ん中の 3×3)で初回の報酬と帰還。待ち時間の中の人は、誰も挑んでいない時に入口の外へ戻される。
 * 出した敵には TAG を付ける。保存から読み込まれた TAG 付きの敵は捨てる(状態と食い違うため)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class DungeonRun {

    public static final String TAG = "mmmo_dungeon";
    public static final int INTERVAL = 10;
    /** 中に誰も居ない時、作り直すまでの tick(倒れて戻る間は待つ)。 */
    public static final int RESET_TICKS = 600;
    /** 部屋に入ってから通路を封じるまでの tick(10 秒。依頼者の指示 2026-11-22: 猶予。私の判断の初期値)。 */
    public static final int SEAL_DELAY = 200;
    /** 波と波の間の tick。 */
    public static final int WAVE_GAP = 40;
    private static final int SPOT_TRIES = 16;

    /** 1 つの世界の進み具合。 */
    public static final class Run {
        public int stage, wave, gap, idle;
        /** 部屋に入ってから封じるまでの残り(tick。0 = 数えていない)。 */
        public int grace;
        /** 人数の補正に使う人数(中に居る組の人数。波を出す時に敵へ渡す)。 */
        public int party = 1;
        /** 敵と報酬のレベルに足す数(DungeonDef.boost。最初の段を封じる時に、中に居る人の一番高いレベルで決める。作り直すまで)。 */
        public int boost;
        public boolean fighting, cleared, primed;
        public final List<UUID> alive = new ArrayList<>();
        /** 部屋の仕掛け(cave/DungeonTricks): 解いたか(仕掛けの無い段は true)・動いている物・やり直しの時刻。 */
        public boolean solved = true;
        @Nullable
        public com.mmmo.world.cave.Tricks.Run trick;
        public long retryAt;
        /** 鍵で入ることを許された人(鍵を使った人と組の仲間。作り直すまで。DungeonKeys)。 */
        public final java.util.Set<UUID> allowed = new java.util.HashSet<>();
        /** 最初の段を封じた時刻(地上の世界のゲーム時刻。-1 = まだ)と、踏破にかかった tick(-1 = まだ)。 */
        public long startedAt = -1, clearTicks = -1;
        /** 速さの報酬を受け取った人(作り直すまで)。 */
        public final java.util.Set<UUID> paid = new java.util.HashSet<>();
        /** 宝の間で宝を受け取った人(降り道のあるダンジョン。作り直すまで。ClimbDescent)。 */
        public final java.util.Set<UUID> claimed = new java.util.HashSet<>();
    }

    /** 速さの段(依頼者の指示 2026-11-23「速さで報酬 up、金なら 3 倍」)。銀・銅の倍率と時間は私の判断。 */
    public enum Pace {
        GOLD(3), SILVER(2), BRONZE(1);

        public final int mult;

        Pace(int mult) {
            this.mult = mult;
        }
    }

    /** 速さの目安: 波 1 つにつき PACE_WAVE_TICKS。金 = 目安以内、銀 = 目安 × PACE_SILVER 以内、それより遅いと銅(私の判断)。 */
    public static final int PACE_WAVE_TICKS = 600;
    public static final double PACE_SILVER = 1.5;

    public static int parTicks(DungeonDef def) {
        int waves = 0;
        for (DungeonDef.Stage st : def.stages()) waves += st.waves().size();
        return Math.max(1, waves) * PACE_WAVE_TICKS;
    }

    public static Pace pace(DungeonDef def, long ticks) {
        int par = parTicks(def);
        if (ticks <= par) return Pace.GOLD;
        if (ticks <= par * PACE_SILVER) return Pace.SILVER;
        return Pace.BRONZE;
    }

    /** 1 回の踏破で落ちる主の証の数(波の中のボスの数)。 */
    public static int bossTokens(DungeonDef def) {
        int n = 0;
        for (DungeonDef.Stage st : def.stages())
            for (List<DungeonDef.Group> wave : st.waves())
                for (DungeonDef.Group g : wave)
                    if (com.mmmo.mob.MobDefs.of(g.mob().getPath()).role() == com.mmmo.core.balance.MobRole.BOSS) n += g.count();
        return Math.max(1, n);
    }

    private static final Map<ResourceKey<Level>, Map<String, Run>> RUNS = new HashMap<>();

    private DungeonRun() {}

    public static Run run(ServerLevel level, DungeonSite site) {
        return RUNS.computeIfAbsent(level.dimension(), k -> new HashMap<>()).computeIfAbsent(site.id(), k -> new Run());
    }

    /** 古の風穴の進み具合(P1 のテスト用の近道)。 */
    public static Run run(ServerLevel level) {
        return run(level, Dungeons.GALE_CAVE);
    }

    public static String id() {
        return Dungeons.GALE_CAVE.id();
    }

    // ---- イベント

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % INTERVAL != 0) return;
        tick(level, level.players());
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getTags().contains(TAG)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        RUNS.clear();
    }

    // ---- 進行

    /** INTERVAL tick ごとの処理(テストからも呼ぶ)。全部のダンジョンを進める。 */
    public static void tick(ServerLevel level, List<? extends ServerPlayer> players) {
        for (DungeonSite site : Dungeons.ALL) tick(level, players, site);
    }

    public static void tick(ServerLevel level, List<? extends ServerPlayer> players, DungeonSite site) {
        Run run = run(level, site);
        DungeonDef def = site.def();
        if (!run.primed) reset(level, site);
        List<ServerPlayer> inside = new ArrayList<>();
        for (ServerPlayer p : players) if (!p.isSpectator() && p.isAlive() && inside(p, site)) inside.add(p);   // レイドは専用の場で戦う(2026-11-25。前は主の間を閉じた)
        if (inside.isEmpty()) {
            if (run.stage > 0 || run.fighting || run.cleared) {
                run.idle += INTERVAL;
                if (run.idle >= RESET_TICKS) reset(level, site);
            }
            return;
        }
        run.idle = 0;
        // 鍵(依頼者の指示 2026-11-15): 許されていない人は、鍵を 1 本使って入る。鍵が無ければ入口の外へ
        for (ServerPlayer p : List.copyOf(inside)) {
            // 再挑戦の待ち時間の中の人は、鍵を使わせずに入口で止める(2026-11-22: 前は鍵を 1 本使ってから止めていた)
            if (!run.allowed.contains(p.getUUID()) && run.stage == 0 && !run.fighting && !p.isCreative()) {
                long left = readyAt(level, p, site) - now(level);
                if (left > 0) {
                    inside.remove(p);
                    BlockPos top = site.entranceTop();
                    p.teleportTo(level, top.getX() + 0.5, top.getY(), top.getZ() + 0.5, 0F, 0F);
                    p.displayClientMessage(Component.translatable("dungeon.mmmo." + site.id() + ".cooldown", (left + 1199) / 1200), true);
                    continue;
                }
            }
            if (DungeonKeys.admit(p, site, run.allowed)) continue;
            inside.remove(p);
            BlockPos top = site.entranceTop();
            p.teleportTo(level, top.getX() + 0.5, top.getY(), top.getZ() + 0.5, 0F, 0F);
            p.displayClientMessage(Component.translatable("mmmo.dungeon_key.need", Component.translatable(DungeonKeys.nameKey(site.id()))), true);
        }
        if (inside.isEmpty()) return;
        applySeals(level, run, site);
        if (run.cleared) {
            for (ServerPlayer p : inside) if (onRewardFloor(p, site)) claim(level, p, site);
            return;
        }
        // 待ち時間の中の人は、まだ誰も挑んでいない時だけ入口で止める
        if (run.stage == 0 && !run.fighting) {
            for (ServerPlayer p : List.copyOf(inside)) {
                long left = readyAt(level, p, site) - now(level);
                if (left > 0) {
                    inside.remove(p);
                    BlockPos top = site.entranceTop();
                    p.teleportTo(level, top.getX() + 0.5, top.getY(), top.getZ() + 0.5, 0F, 0F);
                    p.displayClientMessage(Component.translatable("dungeon.mmmo." + site.id() + ".cooldown", (left + 1199) / 1200), true);
                }
            }
        }
        if (run.stage >= def.stages().size()) return;
        DungeonDef.Stage st = def.stages().get(run.stage);
        DungeonLayout.Room room = site.plan().room(st.room());
        if (room == null) return;
        if (!run.fighting) {
            boolean entered = false;
            for (ServerPlayer p : inside) entered |= room.contains(p.getBlockX(), p.getBlockZ()) && inRoomHeight(p, site, room);
            // 猶予(依頼者の指示 2026-11-22「柵が降りるのが早すぎる」): 部屋に入ってから SEAL_DELAY の後に封じる。その間に仲間が追い付ける。
            // 待つ間は秒読みを出す。部屋から全員が出たら数え直す
            if (!entered) {
                run.grace = 0;
                return;
            }
            if (run.grace == 0) run.grace = SEAL_DELAY;
            int before = (run.grace + 19) / 20;
            run.grace -= INTERVAL;
            if (run.grace > 0) {
                int left = (run.grace + 19) / 20;
                if (left != before || run.grace + INTERVAL == SEAL_DELAY)
                    for (ServerPlayer p : inside) p.displayClientMessage(Component.translatable("dungeon.mmmo.seal_soon", left), true);
                return;
            }
            run.grace = 0;
            run.party = com.mmmo.party.Parties.sizeOf(inside);
            startStage(level, run, site, st, room, inside);
            return;
        }
        run.party = com.mmmo.party.Parties.sizeOf(inside);
        if (run.gap > 0) {
            run.gap -= INTERVAL;
            if (run.gap <= 0) spawnWave(level, run, site, st, room);
            return;
        }
        if (aliveCount(level, run) > 0) return;
        if (run.wave < st.waves().size()) run.wave++;
        if (run.wave < st.waves().size()) {
            run.gap = WAVE_GAP;
            tell(inside, Component.translatable("dungeon.mmmo.wave", run.wave + 1, st.waves().size()));
            return;
        }
        if (!run.solved) return;   // 仕掛けが残っている
        // 段の終わり: 封印を解いて次へ
        run.fighting = false;
        run.stage++;
        applySeals(level, run, site);
        sound(level, inside, SoundEvents.BEACON_DEACTIVATE);
        if (run.stage >= def.stages().size()) {
            run.cleared = true;
            if (run.startedAt >= 0) run.clearTicks = now(level) - run.startedAt;
            for (ServerPlayer p : inside) DungeonRecords.get(level.getServer()).setReadyAt(site.id(), p.getUUID(), now(level) + def.cooldownTicks());
            for (ServerPlayer p : inside) com.mmmo.title.Titles.add(p, com.mmmo.title.Titles.DUNGEON, 1);   // 称号(2026-11-25)
            tell(inside, Component.translatable("dungeon.mmmo." + site.id() + ".cleared"));
        } else {
            tell(inside, Component.translatable("dungeon.mmmo.stage_clear"));
        }
    }

    private static void startStage(ServerLevel level, Run run, DungeonSite site, DungeonDef.Stage st, DungeonLayout.Room room, List<ServerPlayer> inside) {
        if (run.stage == 0 && run.startedAt < 0) {
            run.startedAt = now(level);
            // 敵と報酬のレベル: 中に居る人の一番高いレベルに合わせる(上限つきのダンジョンだけ。DungeonDef.boost)
            int top = 0;
            for (ServerPlayer p : inside) top = Math.max(top, Progression.get(p).level());
            run.boost = site.def().boost(top);
        }
        run.fighting = true;
        run.wave = 0;
        run.gap = 0;
        applySeals(level, run, site);
        sound(level, inside, SoundEvents.IRON_DOOR_CLOSE);
        tell(inside, Component.translatable("dungeon.mmmo.sealed"));
        spawnWave(level, run, site, st, room);
        com.mmmo.world.cave.DungeonTricks.begin(level, run, site, st, room, inside);
    }

    /** 動いているダンジョン(仕掛けを毎 tick 進める)。 */
    public static void active(ServerLevel level, java.util.function.BiConsumer<DungeonSite, Run> each) {
        Map<String, Run> here = RUNS.get(level.dimension());
        if (here == null) return;
        for (DungeonSite site : Dungeons.ALL) {
            Run r = here.get(site.id());
            if (r != null && (r.fighting || r.trick != null)) each.accept(site, r);
        }
    }

    /** 仕掛けの呼ぶ敵: その段の波に出る種類から。倒すまで扉は開かない。 */
    public static List<MmmoMob> call(ServerLevel level, Run run, DungeonDef.Stage st, net.minecraft.world.phys.Vec3 near, int n, double min, double max, @Nullable ServerPlayer who) {
        List<DungeonDef.Group> all = new ArrayList<>();
        for (List<DungeonDef.Group> w : st.waves()) for (DungeonDef.Group g : w) if (g.count() > 1) all.add(g);   // 1 体だけの群れは中ボスなので呼ばない
        if (all.isEmpty()) for (List<DungeonDef.Group> w : st.waves()) all.addAll(w);
        List<MmmoMob> out = new ArrayList<>();
        RandomSource rand = level.getRandom();
        for (int i = 0; i < n && !all.isEmpty(); i++) {
            DungeonDef.Group g = all.get(rand.nextInt(all.size()));
            for (int t = 0; t < 16; t++) {
                double a = rand.nextDouble() * Math.PI * 2, d = min + rand.nextDouble() * (max - min);
                BlockPos at = com.mmmo.world.cave.CaveTricks.stand(level, near.x + Math.cos(a) * d, near.z + Math.sin(a) * d, (int) Math.floor(near.y), 1);
                if (at == null || !(BuiltInRegistries.ENTITY_TYPE.get(g.mob()).create(level) instanceof MmmoMob mob)) continue;
                mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, rand.nextFloat() * 360F, 0F);
                mob.setMobLevel(g.level() + run.boost);
                mob.setPartySize(run.party);
                mob.addTag(TAG);
                mob.setPersistenceRequired();
                if (!level.addFreshEntity(mob)) break;
                if (who != null) mob.setTarget(who);
                run.alive.add(mob.getUUID());
                com.mmmo.mob.fx.MobFx.play(level, com.mmmo.mob.fx.MobFx.Kind.APPEAR, mob.position(), mob.getBbWidth() + 0.6, mob.hitColor());
                out.add(mob);
                break;
            }
        }
        return out;
    }

    /** 階のあるダンジョンでは、部屋の床から天井までの高さにいるか(無いダンジョンはいつも true)。 */
    public static boolean inRoomHeight(ServerPlayer p, DungeonSite site, DungeonLayout.Room room) {
        if (!site.levels()) return true;
        int floor = site.roomFloor(room.id());
        return p.getY() > floor && p.getY() < floor + room.air() + 2;
    }

    /** 今の波を出す。 */
    static void spawnWave(ServerLevel level, Run run, DungeonSite site, DungeonDef.Stage st, DungeonLayout.Room room) {
        run.alive.removeIf(u -> !(level.getEntity(u) instanceof MmmoMob m) || !m.isAlive());   // 仕掛けが呼んだ敵は残す
        RandomSource rand = level.getRandom();
        for (DungeonDef.Group g : st.waves().get(run.wave)) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(g.mob());
            for (int i = 0; i < g.count(); i++) {
                if (!(type.create(level) instanceof MmmoMob mob)) continue;
                // 大きな敵(中ボスなど)は部屋に収まる大きさにして、体が壁や柱に埋まらない所に出す(2026-11-29: 中ボスが部屋で詰まっていた)
                // 主の間の主は今までの大きさのまま(広い間で出る)
                boolean bossRoom = room.kind() == DungeonLayout.Kind.BOSS;
                double[] size = bossRoom ? mob.fitTo(Double.MAX_VALUE, Double.MAX_VALUE) : mob.fitTo(roomWidth(room), roomHeight(room));
                BlockPos at = spot(level, site, room, rand, size[0], size[1]);
                // 柱や飾りで体の収まる所が無い時は、収まるまで少しずつ小さくする
                for (int k = 0; at == null && !bossRoom && size[0] > 1.5 && k < SHRINK_TRIES; k++) {
                    size = mob.fitTo(size[0] * SHRINK, size[1] * SHRINK);
                    at = spot(level, site, room, rand, size[0], size[1]);
                }
                if (at == null && size[0] > 1.5) at = new BlockPos(room.x(), site.roomFloor(room.id()) + 1, room.z());
                if (at == null) continue;
                mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, rand.nextFloat() * 360F, 0F);
                mob.setMobLevel(g.level() + run.boost);
                mob.setPartySize(run.party);
                mob.addTag(TAG);
                mob.setPersistenceRequired();
                if (level.addFreshEntity(mob)) {
                    run.alive.add(mob.getUUID());
                    if (mob instanceof com.mmmo.mob.kinds.FistTwin f) f.confine(room);
                    com.mmmo.mob.fx.MobFx.play(level, com.mmmo.mob.fx.MobFx.Kind.APPEAR, mob.position(), mob.getBbWidth() + 0.6, mob.hitColor());
                    // ボスは咆哮で登場する(相手を見つけた時)
                    mob.onDungeonSpawn();
                }
            }
        }
    }

    /** 収まる所が無い時に小さくする割合と回数。 */
    public static final double SHRINK = 0.88;
    public static final int SHRINK_TRIES = 6;

    /** 部屋に収める敵の幅の上限(狭い向きの 0.9 倍。柱の間を通って向きを変えられるように)。 */
    public static double roomWidth(DungeonLayout.Room room) {
        return Math.min(room.hw(), room.hd()) * 0.9;
    }

    /** 部屋に収める敵の高さの上限(天井まで 1 空ける)。 */
    public static double roomHeight(DungeonLayout.Room room) {
        return Math.max(1.5, room.air() - 1.0);
    }

    /** 部屋の中の立てる所(主の間は奥の半分。足元が床で、体の分が空いている所)。 */
    @Nullable
    static BlockPos spot(ServerLevel level, DungeonSite site, DungeonLayout.Room room, RandomSource rand) {
        return spot(level, site, room, rand, 0.6, 1.8);
    }

    /**
     * 部屋の中の、幅 w・高さ h の体が収まる所(足元が床で、体の箱がどこにも当たらない所)。大きな体は部屋の真ん中(主の間は奥の半分)から探す。
     * 大きな体で見つからない時は null(呼ぶ側で小さくして探し直す)。
     */
    @Nullable
    static BlockPos spot(ServerLevel level, DungeonSite site, DungeonLayout.Room room, RandomSource rand, double w, double h) {
        int floor = site.roomFloor(room.id()) + 1;
        if (w > 1.5) {
            int oz = room.kind() == DungeonLayout.Kind.BOSS ? room.z() - room.hw() / 2 : room.z();
            for (int r = 0; r <= Math.max(room.hw(), room.hd()) * 2; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != r || Math.abs(dx) > room.hw() || Math.abs(oz + dz - room.z()) > room.hd()) continue;
                BlockPos p = new BlockPos(room.x() + dx, floor, oz + dz);
                if (fits(level, p, w, h)) return p;
            }
            return null;
        }
        for (int i = 0; i < SPOT_TRIES; i++) {
            int x, z;
            if (room.kind() == DungeonLayout.Kind.BOSS) {
                x = room.x() + rand.nextInt(5) - 2;
                z = room.z() - room.hw() / 2 + rand.nextInt(3) - 1;
            } else {
                x = room.x() + rand.nextInt(room.hw() * 2 - 3) - (room.hw() - 2);
                z = room.z() + rand.nextInt(room.hd() * 2 - 3) - (room.hd() - 2);
            }
            BlockPos p = new BlockPos(x, site.roomFloor(room.id()) + 1, z);
            if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir() && level.getBlockState(p.above(2)).isAir()
                    && level.getBlockState(p.below()).blocksMotion()) return p;
        }
        return null;
    }

    /** 幅 w・高さ h の体を p(足元の真ん中)に置いて、どこにも当たらず、足元が床か。 */
    static boolean fits(ServerLevel level, BlockPos p, double w, double h) {
        if (!level.getBlockState(p.below()).blocksMotion()) return false;
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(p.getX() + 0.5 - w / 2, p.getY() + 0.01, p.getZ() + 0.5 - w / 2,
                p.getX() + 0.5 + w / 2, p.getY() + h, p.getZ() + 0.5 + w / 2);
        return level.noCollision(box);
    }

    public static int aliveCount(ServerLevel level, Run run) {
        int n = 0;
        for (UUID u : run.alive) {
            Entity e = level.getEntity(u);
            if (e != null && e.isAlive()) n++;
        }
        return n;
    }

    /** 作り直す: 出した敵を消し、封印を初めの形(各段の出口だけ閉じる)に戻す。 */
    public static void reset(ServerLevel level) {
        reset(level, Dungeons.GALE_CAVE);
    }

    public static void reset(ServerLevel level, DungeonSite site) {
        Run run = run(level, site);
        for (UUID u : run.alive) {
            Entity e = level.getEntity(u);
            if (e != null) e.discard();
        }
        run.alive.clear();
        com.mmmo.world.cave.DungeonTricks.clear(run);
        run.solved = true;
        run.allowed.clear();
        run.paid.clear();
        run.startedAt = -1;
        run.boost = 0;
        run.clearTicks = -1;
        run.grace = 0;
        run.stage = 0;
        run.wave = 0;
        run.gap = 0;
        run.idle = 0;
        run.fighting = false;
        run.cleared = false;
        run.primed = true;
        applySeals(level, run, site);
    }

    // ---- 封印

    /**
     * 封印を今の進み具合に合わせる(読み込まれている所だけ。毎回呼んで、後から読み込まれた所も直す)。
     * 段 i の出口は倒すまで閉じ、入口は戦いの間だけ閉じる。
     */
    public static void applySeals(ServerLevel level, Run run, DungeonSite site) {
        DungeonDef def = site.def();
        for (int i = 0; i < def.stages().size(); i++) {
            DungeonDef.Stage st = def.stages().get(i);
            boolean enterClosed = run.stage == i && run.fighting;
            boolean exitOfPrevClosed = i > 0 && run.stage <= i - 1;
            setSeal(level, site, st.enter(), enterClosed || exitOfPrevClosed);
        }
        DungeonDef.Stage last = def.stages().isEmpty() ? null : def.stages().get(def.stages().size() - 1);
        if (last != null) setSeal(level, site, last.exit(), run.stage < def.stages().size());
    }

    /** 通路の真ん中を封じる・開ける(幅 3、高さは通路の空き)。 */
    public static void setSeal(ServerLevel level, DungeonSite site, String corridor, boolean closed) {
        BlockState seal = site.seal();
        for (BlockPos p : sealBlocks(site, corridor)) {
            if (!level.isLoaded(p)) continue;
            BlockState now = level.getBlockState(p);
            if (closed && now.isAir()) level.setBlock(p, seal, 3);
            else if (!closed && now.is(seal.getBlock())) level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    public static List<BlockPos> sealBlocks(String corridor) {
        return sealBlocks(Dungeons.GALE_CAVE, corridor);
    }

    public static List<BlockPos> sealBlocks(DungeonSite site, String corridor) {
        List<BlockPos> out = new ArrayList<>();
        DungeonLayout.Corridor c = site.plan().corridor(corridor);
        if (c == null) return out;
        int[] m = c.middle();
        boolean alongZ = c.x0() == c.x1();
        for (int k = -1; k <= 1; k++) {
            int floor = site.corridorFloor(corridor);
            for (int y = floor + 1; y <= floor + site.corridorAir(); y++)
                out.add(alongZ ? new BlockPos(m[0] + k, y, m[1]) : new BlockPos(m[0], y, m[1] + k));
        }
        return out;
    }

    public static boolean sealed(ServerLevel level, String corridor) {
        return sealed(level, Dungeons.GALE_CAVE, corridor);
    }

    public static boolean sealed(ServerLevel level, DungeonSite site, String corridor) {
        for (BlockPos p : sealBlocks(site, corridor)) if (!level.getBlockState(p).is(site.seal().getBlock())) return false;
        return true;
    }

    // ---- 報酬と帰還

    /** 宝の間の報酬の床(真ん中の 3×3)に立っているか。 */
    public static boolean onRewardFloor(ServerPlayer p, DungeonSite site) {
        DungeonLayout.Room r = site.plan().room("reward");
        int floor = site.roomFloor("reward");
        return r != null && Math.abs(p.getBlockX() - r.x()) <= 1 && Math.abs(p.getBlockZ() - r.z()) <= 1 && p.getY() < floor + 3 && (!site.levels() || p.getY() > floor - 1);
    }

    /** 初回なら報酬の武器を渡し、帰す。 */
    public static void claim(ServerLevel level, ServerPlayer p, DungeonSite site) {
        DungeonRecords rec = DungeonRecords.get(level.getServer());
        if (!rec.rewarded(site.id(), p.getUUID())) {
            ItemStack w = rewardWeapon(p, site, run(level, site).boost);
            if (!w.isEmpty()) {
                rec.markRewarded(site.id(), p.getUUID());
                com.mmmo.trophy.Trophies.onDungeon(p);   // 記念品(全部の制覇)
                com.mmmo.house.Mail.give(p, w);
                p.sendSystemMessage(Component.translatable("dungeon.mmmo.reward", w.getHoverName()));
            }
        }
        payPace(level, p, site);
        // 降り道のあるダンジョン(上へ登る 5 か所。2026-11-29): 帰さず、闘技場の縁の降り口から降りてもらう
        if (site.descent() != null) {
            if (run(level, site).claimed.add(p.getUUID())) ClimbDescent.announce(level, p, site);
            return;
        }
        BlockPos at = site.returnPos();
        p.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
        p.displayClientMessage(Component.translatable("dungeon.mmmo." + site.id() + ".return"), true);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.2F);
    }

    /** 速さの報酬: 金なら主の証を 3 倍(落ちた分に足す)・銀 2 倍・銅はそのまま。1 回の踏破に 1 人 1 回。渡した数。 */
    public static int payPace(ServerLevel level, ServerPlayer p, DungeonSite site) {
        Run run = run(level, site);
        if (!run.cleared || run.clearTicks < 0 || !com.mmmo.core.registry.ModItems.DUNGEON_TOKENS.containsKey(site.id()) || !run.paid.add(p.getUUID())) return 0;
        com.mmmo.party.Clans.onDungeon(p);   // クランの経験値と週の依頼(1 回の踏破に 1 人 1 回。2026-11-23)
        Pace pace = pace(site.def(), run.clearTicks);
        int extra = bossTokens(site.def()) * (pace.mult - 1);
        if (extra > 0) com.mmmo.house.Mail.give(p, new ItemStack(DungeonKeys.token(site.id()), extra));
        p.sendSystemMessage(Component.translatable("dungeon.mmmo.pace." + pace.name().toLowerCase(java.util.Locale.ROOT),
                String.format(java.util.Locale.ROOT, "%d:%02d", run.clearTicks / 1200, run.clearTicks / 20 % 60), extra));
        return extra;
    }

    /** 報酬の武器: クラスの基礎の武器の、定義のレベル・レアの個体に名前を付けた物。クラスなしなら空。 */
    public static ItemStack rewardWeapon(ServerPlayer p, DungeonSite site) {
        return rewardWeapon(p, site, 0);
    }

    /** boost = 定義のレベルに足す数(Run.boost)。 */
    public static ItemStack rewardWeapon(ServerPlayer p, DungeonSite site, int boost) {
        DungeonDef def = site.def();
        ClassDef c = ClassDefs.of(Progression.get(p).classId());
        if (c == ClassDef.NONE) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.get(c.weapon());
        if (item == Items.AIR) return ItemStack.EMPTY;
        ItemStack s = GearGen.create(Baseline.data(), item, def.rewardLevel() + boost, GearRarity.RARE, p.getRandom());
        s.set(DataComponents.ITEM_NAME, Component.translatable("reward.mmmo." + site.id() + "." + c.weapon().getPath()));
        return s;
    }

    // ---- 補助

    /** ダンジョンの中(入口より下)か。 */
    public static boolean inside(ServerPlayer p, DungeonSite site) {
        return site.inside(p.getBlockX(), p.getY(), p.getBlockZ());
    }

    private static long now(ServerLevel level) {
        return level.getServer().overworld().getGameTime();
    }

    private static long readyAt(ServerLevel level, ServerPlayer p, DungeonSite site) {
        return DungeonRecords.get(level.getServer()).readyAt(site.id(), p.getUUID());
    }

    private static void tell(List<ServerPlayer> ps, Component c) {
        for (ServerPlayer p : ps) p.displayClientMessage(c, true);
    }

    private static void sound(ServerLevel level, List<ServerPlayer> ps, net.minecraft.sounds.SoundEvent s) {
        for (ServerPlayer p : ps) level.playSound(null, p.getX(), p.getY(), p.getZ(), s, SoundSource.HOSTILE, 0.8F, 1F);
    }
}
