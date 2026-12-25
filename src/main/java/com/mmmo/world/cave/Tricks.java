package com.mmmo.world.cave;

import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import com.mmmo.quest.SceneViewPayload;
import com.mmmo.quest.Scenes;
import com.mmmo.world.EldaCaves;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 洞窟の仕掛けの中身(始まりと報酬は CaveTricks)。どれも「急ぐ・立ち止まる・よける」のどれかを迫り、倒すだけでは解けない。
 * <ul>
 *   <li>満ちる水: 水が増え続ける。3 つの弁のそばに立って閉めると、そのたびに少し引く。深いと足が鈍る。</li>
 *   <li>運ぶ灯り: 火を持って 3 つの灯り台へ。火は減り続け、打たれると大きく減る。ともした台で足せる。消えると闇から敵が来る。</li>
 *   <li>崩れる洞: 奥の物を取ると洞が崩れ始める。落ちる岩をよけて外まで走る。</li>
 *   <li>取り戻す荷: 荷を担いで外まで。足が鈍り、追っ手が来る。</li>
 *   <li>水晶の調べ: 4 つの水晶が光った順に触れる。3・4・5 つの 3 回。間違うと打たれて敵が来る。</li>
 *   <li>巣ふさぎ: 4 つの巣から敵がかえり続ける。そばに立ってふさぐ。</li>
 *   <li>噴き出しの栓: 床の穴が交互に噴く。合間をぬって 3 つの栓を閉める。</li>
 * </ul>
 */
public final class Tricks {

    private static final int STEP = CaveTricks.STEP;
    /** 物に手の届く距離・打たれてから手が止まる長さ(tick)・傷で残る体力(仕掛けでは倒れない)。 */
    public static final double REACH = 2.3;
    public static final int FLINCH = 20;
    public static final float FLOOR = 0.1F;

    private Tricks() {}

    /** 仕掛けの置かれた所(洞窟・ダンジョンの部屋): 敵の呼び方と、終わりの扱い。 */
    public interface Host {
        List<MmmoMob> call(ServerLevel level, Vec3 near, int n, double min, double max, @Nullable ServerPlayer who);

        void ended(Run r, boolean win, List<ServerPlayer> near);
    }

    public static Run create(ServerLevel level, String id, @Nullable EldaCaves.Cave cave, TrickDef t, CaveTricks.Layout at, Host host) {
        Run r = switch (t.kind()) {
            case TrickDef.FLOOD -> new Flood();
            case TrickDef.FLAME -> new Flame();
            case TrickDef.COLLAPSE -> new Escape(false);
            case TrickDef.PLUNDER -> new Escape(true);
            case TrickDef.ECHO -> new Echo();
            case TrickDef.NEST -> new Nest();
            case TrickDef.SOULS -> new Souls();
            case TrickDef.BEAM -> new Beam();
            default -> new Vent();
        };
        r.level = level;
        r.id = id;
        r.cave = cave;
        r.host = host;
        r.t = t;
        r.at = at;
        r.ready();
        return r;
    }

    // ================================================================ 共通

    public abstract static class Run {
        ServerLevel level;
        String id;
        @Nullable
        EldaCaves.Cave cave;
        Host host;
        TrickDef t;
        CaveTricks.Layout at;
        boolean over, won;
        private boolean running;
        private int hold;
        private long emptySince = -1;
        /** 終わりの時刻と全体の長さ(tick)。limit = 0 なら時間は無い。 */
        long until;
        int limit;
        final Set<UUID> present = new HashSet<>();
        final Map<UUID, Long> flinched = new HashMap<>();
        final List<Entity> props = new ArrayList<>();
        final List<MmmoMob> foes = new ArrayList<>();
        private final Set<UUID> viewers = new HashSet<>();
        private SceneViewPayload sent;
        long now;

        public boolean running() {
            return running;
        }

        public boolean over() {
            return over;
        }

        public boolean won() {
            return won;
        }

        public List<MmmoMob> foes() {
            return foes;
        }

        /** 今の棒(テスト用)。 */
        public SceneViewPayload.Bar gauge() {
            return bar();
        }

        /** 次に触れる水晶の番号(水晶の調べだけ。光っている間は −1。テスト用)。 */
        public int hint() {
            return -1;
        }

        /** 用意(始まる前から見えている物)。 */
        void ready() {}

        /** 始まり。who = 始めた人。 */
        abstract void start(ServerPlayer who, List<ServerPlayer> near);

        /** 毎 tick(動く物)。 */
        void move(List<ServerPlayer> near) {}

        /** STEP ごと。 */
        abstract void step(List<ServerPlayer> near);

        /** 時間切れ。 */
        void timeout(List<ServerPlayer> near) {
            end(false, near);
        }

        abstract List<SceneViewPayload.Mark> marks();

        SceneViewPayload.Bar bar() {
            return limit <= 0 ? SceneViewPayload.Bar.OFF : new SceneViewPayload.Bar(SceneViewPayload.TIME, 0F, until, limit);
        }

        void hurt(ServerPlayer p) {
            flinched.put(p.getUUID(), now);
        }

        String key() {
            return "cave_" + t.kind();
        }

        /** 始める(洞窟は輪に立った時、ダンジョンは部屋が閉じた時)。 */
        public final void launch(ServerPlayer by, List<ServerPlayer> near) {
            running = true;
            foes.clear();
            start(by, near);
            level.playSound(null, at.start(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1F, 1.3F);
            for (ServerPlayer p : near) p.sendSystemMessage(Component.translatable("mmmo.trick.begin", Component.translatable("trick.mmmo." + t.kind()), Component.translatable("mmmo.trick." + t.kind() + ".how")));
        }

        /** 近くで敵が倒れた。 */
        void died(net.minecraft.world.entity.LivingEntity e) {}

        public final void tick(long now, Supplier<List<ServerPlayer>> who) {
            this.now = now;
            if (over) return;
            boolean beat = now % STEP == 0;
            if (!running && !beat) return;
            List<ServerPlayer> near = who.get().stream().filter(p -> p.isAlive() && !p.isRemoved()).toList();
            if (running) move(near);
            if (!beat || over) return;
            if (near.isEmpty()) {
                if (emptySince < 0) emptySince = now;
                if (now - emptySince >= CaveTricks.EMPTY) over = true;
            } else emptySince = -1;
            if (!running && props.stream().anyMatch(Entity::isRemoved)) {   // 区画の読み直しで物が消えた: 作り直す(CaveTricks.look)
                over = true;
                return;
            }
            if (!running) {
                ServerPlayer by = null;
                for (ServerPlayer p : near) if (by == null && flat(p, at.start()) < CaveTricks.START_R && Math.abs(p.getY() - at.start().getY()) < 2) by = p;
                hold = by == null ? 0 : hold + STEP;
                if (hold >= CaveTricks.HOLD) launch(by, near);
            } else {
                for (ServerPlayer p : near) present.add(p.getUUID());
                foes.removeIf(m -> !m.isAlive() || m.isRemoved());
                if (limit > 0 && now >= until) timeout(near);
                else step(near);
            }
            if (!over) show(near);
        }

        final void end(boolean win, List<ServerPlayer> near) {
            if (over) return;
            over = true;
            won = win;
            host.ended(this, win, near);
        }

        private void show(List<ServerPlayer> near) {
            SceneViewPayload v = running ? new SceneViewPayload(key(), marks(), "", List.of(), bar())
                    : new SceneViewPayload(key(), List.of(new SceneViewPayload.Mark(SceneViewPayload.GATE, at.start(), (float) CaveTricks.START_R)), "", List.of(),
                    hold == 0 ? SceneViewPayload.Bar.OFF : new SceneViewPayload.Bar(SceneViewPayload.WORK, hold / (float) CaveTricks.HOLD, 0L, 0));
            Set<UUID> in = new HashSet<>();
            for (ServerPlayer p : near) {
                in.add(p.getUUID());
                if (!viewers.contains(p.getUUID()) || !v.equals(sent)) CaveTricks.send(p, v);
            }
            for (UUID u : viewers) if (!in.contains(u) && level.getServer().getPlayerList().getPlayer(u) instanceof ServerPlayer p) CaveTricks.send(p, SceneViewPayload.none(key()));
            viewers.clear();
            viewers.addAll(in);
            sent = v;
        }

        public final void close() {
            for (UUID u : viewers) if (level.getServer().getPlayerList().getPlayer(u) instanceof ServerPlayer p) CaveTricks.send(p, SceneViewPayload.none(key()));
            viewers.clear();
            props.forEach(Entity::discard);
            props.clear();
        }

        // ---- 手伝い

        /** そばに立っていて、手の動く人。 */
        @Nullable
        ServerPlayer worker(List<ServerPlayer> near, BlockPos p) {
            for (ServerPlayer w : near) if (flat(w, p) < REACH && Math.abs(w.getY() - p.getY()) < 3 && now - flinched.getOrDefault(w.getUUID(), -99L) >= FLINCH) return w;
            return null;
        }

        void tell(List<ServerPlayer> near, String key, Object... args) {
            for (ServerPlayer p : near) p.displayClientMessage(Component.translatable("mmmo.trick." + t.kind() + "." + key, args), true);
        }

        void sound(BlockPos p, SoundEvent s, float vol, float pitch) {
            level.playSound(null, p, s, SoundSource.BLOCKS, vol, pitch);
        }

        void call(Vec3 near, int n, double min, double max, @Nullable ServerPlayer who) {
            if (foes.size() < 8) foes.addAll(host.call(level, near, n, min, max, who));
        }

        void deadline(int ticks) {
            limit = ticks;
            until = now + ticks;
        }

        /** 物を 1 つ出す(足元の中心 at、幅・高さ)。 */
        @Nullable
        Display.BlockDisplay prop(BlockState s, Vec3 at, float w, float h, float yaw, int glide, boolean bright) {
            Display.BlockDisplay e = EntityType.BLOCK_DISPLAY.create(level);
            if (e == null) return null;
            CompoundTag tag = new CompoundTag(), tr = new CompoundTag();
            tag.put("block_state", NbtUtils.writeBlockState(s));
            tr.put("translation", floats(-w / 2, 0, -w / 2));
            tr.put("scale", floats(w, h, w));
            tr.put("left_rotation", floats(0, 0, 0, 1));
            tr.put("right_rotation", floats(0, 0, 0, 1));
            tag.put("transformation", tr);
            if (glide > 0) tag.putInt("teleport_duration", glide);
            if (bright) {
                CompoundTag light = new CompoundTag();
                light.putInt("sky", 15);
                light.putInt("block", 15);
                tag.put("brightness", light);
            }
            e.load(tag);
            e.moveTo(at.x, at.y, at.z, yaw, 0F);
            e.addTag(Scenes.TAG);
            if (!level.addFreshEntity(e)) return null;
            props.add(e);
            return e;
        }

        void chips(Block b, Vec3 p, int n, double spread) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, b.defaultBlockState()), p.x, p.y, p.z, n, spread, spread, spread, 0.1);
        }
    }

    private static ListTag floats(float... v) {
        ListTag l = new ListTag();
        for (float f : v) l.add(FloatTag.valueOf(f));
        return l;
    }

    static double flat(Entity e, BlockPos p) {
        return Math.hypot(e.getX() - p.getX() - 0.5, e.getZ() - p.getZ() - 0.5);
    }

    private static Vec3 mid(BlockPos p) {
        return Vec3.atBottomCenterOf(p);
    }

    /** 仕掛けの傷: 最大体力の割合。FLOOR より下へは減らさない(仕掛けだけでは倒れない)。 */
    static void sting(ServerPlayer p, float share, @Nullable Vec3 from, double push, double up) {
        float dmg = Math.min(p.getMaxHealth() * share, p.getHealth() - p.getMaxHealth() * FLOOR);
        if (dmg > 0F && !p.isCreative()) p.hurt(p.damageSources().magic(), dmg);
        if (from == null) return;
        double dx = p.getX() - from.x, dz = p.getZ() - from.z, len = Math.max(0.2, Math.hypot(dx, dz));
        p.push(dx / len * push, up, dz / len * push);
        p.hurtMarked = true;
    }

    private static DustParticleOptions dust(int color, float size) {
        return new DustParticleOptions(new Vector3f((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F), size);
    }

    /** そばに立って進める物の列(弁・栓・巣)。 */
    private abstract static class Works extends Run {
        int[] work;
        boolean[] closed;

        abstract int need();

        abstract void close(int i, List<ServerPlayer> near);

        void works(List<ServerPlayer> near, int n) {
            for (int i = 0; i < n; i++) {
                if (closed[i]) continue;
                BlockPos p = at.spots().get(i);
                ServerPlayer w = worker(near, p);
                if (w == null) {
                    work[i] = Math.max(0, work[i] - 2);
                    continue;
                }
                work[i] += STEP;
                w.displayClientMessage(Component.translatable("mmmo.trick." + t.kind() + ".work", Math.min(100, work[i] * 100 / need())), true);
                chips(t.block(), mid(p).add(0, 1, 0), 3, 0.25);
                if (now % 10 == 0) sound(p, SoundEvents.CHAIN_STEP, 0.9F, 0.7F + 0.6F * work[i] / need());
                if (work[i] < need()) continue;
                closed[i] = true;
                close(i, near);
            }
        }

        int left() {
            int k = 0;
            for (boolean b : closed) if (!b) k++;
            return k;
        }

        void open(int n) {
            work = new int[n];
            closed = new boolean[n];
        }

        @Override
        List<SceneViewPayload.Mark> marks() {
            List<SceneViewPayload.Mark> out = new ArrayList<>();
            for (int i = 0; i < closed.length; i++) if (!closed[i]) out.add(new SceneViewPayload.Mark(SceneViewPayload.POINT, at.spots().get(i), (float) REACH));
            return out;
        }
    }

    // ================================================================ 満ちる水

    /** 満ちるまで・弁を閉めた時に戻る長さ(tick)・満ちた時の深さ・閉める長さ・流された時の傷。 */
    public static final int FLOOD_TIME = 1700, FLOOD_BACK = 320, VALVE = 50;
    public static final double FLOOD_DEEP = 3.2;
    public static final float FLOOD_HIT = 0.25F;

    /** 今の水の深さ(部屋の床から)。クライアントの水面も同じ式(SceneFx)。 */
    public static double depth(long until, int limit, double now) {
        return limit <= 0 ? 0 : FLOOD_DEEP * Math.max(0, Math.min(1, 1 - (until - now) / limit));
    }

    private static final class Flood extends Works {
        @Override
        int need() {
            return VALVE;
        }

        @Override
        void ready() {
            for (BlockPos p : at.spots()) {
                prop(t.block().defaultBlockState(), mid(p).add(1.0, 0, 0), 0.8F, 1.1F, 0F, 0, false);
                prop(Blocks.WAXED_EXPOSED_COPPER_TRAPDOOR.defaultBlockState().setValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN, true), mid(p).add(1.0, 1.1, 0), 0.7F, 0.7F, 45F, 0, false);
            }
        }

        @Override
        void start(ServerPlayer who, List<ServerPlayer> near) {
            open(at.spots().size());
            deadline(FLOOD_TIME);
            sound(at.start(), SoundEvents.AMBIENT_UNDERWATER_ENTER, 1.4F, 0.7F);
        }

        @Override
        void close(int i, List<ServerPlayer> near) {
            until = Math.min(now + limit, until + FLOOD_BACK);
            sound(at.spots().get(i), SoundEvents.IRON_TRAPDOOR_CLOSE, 1.6F, 0.6F);
            sound(at.spots().get(i), SoundEvents.AMBIENT_UNDERWATER_EXIT, 1.4F, 0.8F);
            tell(near, "closed", left());
        }

        @Override
        void step(List<ServerPlayer> near) {
            works(near, closed.length);
            if (left() == 0) {
                end(true, near);
                return;
            }
            double deep = depth(until, limit, now);
            for (ServerPlayer p : near) for (SceneViewPayload.Mark m : at.halls()) {
                if (flat(p, m.at()) > m.radius()) continue;
                double d = m.at().getY() + deep - p.getY();
                if (d < 0.6 || d > FLOOD_DEEP + 0.5) continue;
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, d > 1.4 ? 2 : 1, false, false));
                level.sendParticles(ParticleTypes.SPLASH, p.getX(), p.getY() + d, p.getZ(), 6, 0.4, 0, 0.4, 0);
                break;
            }
            if (now % 40 == 0) for (SceneViewPayload.Mark m : at.halls()) sound(m.at(), SoundEvents.WATER_AMBIENT, 1.2F, 0.8F);
        }

        @Override
        void timeout(List<ServerPlayer> near) {
            for (ServerPlayer p : near) sting(p, FLOOD_HIT, mid(at.halls().isEmpty() ? at.start() : at.halls().getFirst().at()), 1.0, 0.4);
            end(false, near);
        }

        @Override
        List<SceneViewPayload.Mark> marks() {
            List<SceneViewPayload.Mark> out = super.marks();
            for (SceneViewPayload.Mark m : at.halls()) out.add(new SceneViewPayload.Mark(SceneViewPayload.FLOOD + (t.color() & 0xFFFFFF) * 16, m.at(), m.radius()));
            return out;
        }
    }

    // ================================================================ 運ぶ灯り

    /** 火の持つ長さ(tick)・打たれて減る割合・足す速さ(STEP ごと)・灯すまで・全体の時間。 */
    public static final int FLAME_LIFE = 520, FLAME_TIME = 3600, KINDLE = 25;
    public static final float FLAME_HIT = 0.22F, FLAME_FILL = 0.12F;

    private static final class Flame extends Run {
        final List<Display.BlockDisplay> tops = new ArrayList<>();
        boolean[] lit;
        int[] kindle;
        @Nullable
        ServerPlayer bearer;
        float fuel;
        @Nullable
        Display.BlockDisplay torch;

        private boolean soul() {
            return "soul".equals(t.fx());
        }

        private ParticleOptions spark() {
            return soul() ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME;
        }

        private BlockState fire(boolean on) {
            return (soul() ? Blocks.SOUL_CAMPFIRE : Blocks.CAMPFIRE).defaultBlockState().setValue(net.minecraft.world.level.block.CampfireBlock.LIT, on);
        }

        @Override
        void ready() {
            // 始まりの火は、進む向きの横(前に置くと通路と視界をふさぐ)
            Vec3 d = com.mmmo.mob.ai.Moves.flat(mid(at.start()), mid(at.spots().getFirst())).yRot((float) Math.PI / 2).scale(1.4);
            prop(t.block().defaultBlockState(), mid(at.start()).add(d), 0.9F, 0.7F, 0F, 0, false);
            prop(fire(true), mid(at.start()).add(d.x, 0.7, d.z), 0.9F, 0.9F, 0F, 0, false);
            for (BlockPos p : at.spots()) {
                prop(t.block().defaultBlockState(), mid(p), 0.7F, 1.0F, 0F, 0, false);
                tops.add(prop(fire(false), mid(p).add(0, 1.0, 0), 0.8F, 0.8F, 0F, 0, false));
            }
        }

        @Override
        void start(ServerPlayer who, List<ServerPlayer> near) {
            lit = new boolean[at.spots().size()];
            kindle = new int[lit.length];
            deadline(FLAME_TIME);
            take(who);
        }

        private void take(ServerPlayer p) {
            bearer = p;
            fuel = 1F;
            if (torch != null) torch.discard();
            torch = prop((soul() ? Blocks.SOUL_TORCH : Blocks.TORCH).defaultBlockState(), hand(p), 0.6F, 0.6F, 0F, 2, false);
            sound(p.blockPosition(), SoundEvents.FIRECHARGE_USE, 1F, 1.2F);
        }

        private static Vec3 hand(ServerPlayer p) {
            double a = Math.toRadians(p.getYRot()), fx = -Math.sin(a), fz = Math.cos(a);
            return p.position().add(fx * 0.8 - fz * 0.55, 0.95, fz * 0.8 + fx * 0.55);
        }

        @Override
        void move(List<ServerPlayer> near) {
            if (bearer == null || torch == null) return;
            Vec3 h = hand(bearer);
            torch.setPos(h.x, h.y, h.z);
            if (now % 2 == 0) level.sendParticles(spark(), h.x, h.y + 0.45, h.z, 1, 0.03, 0.03, 0.03, 0.004);
        }

        @Override
        void hurt(ServerPlayer p) {
            super.hurt(p);
            if (p == bearer) fuel -= FLAME_HIT;
        }

        private void out(List<ServerPlayer> near) {
            BlockPos p = bearer.blockPosition();
            sound(p, SoundEvents.FIRE_EXTINGUISH, 1.4F, 0.8F);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX() + 0.5, p.getY() + 1.4, p.getZ() + 0.5, 14, 0.2, 0.2, 0.2, 0.02);
            for (ServerPlayer x : near) x.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 70, 0, false, false));
            call(bearer.position(), 2, 5, 9, bearer);
            tell(near, "out");
            if (torch != null) torch.discard();
            torch = null;
            bearer = null;
        }

        @Override
        void step(List<ServerPlayer> near) {
            if (bearer != null && (!near.contains(bearer) || fuel <= 0F)) out(near);
            // 燃えている所: 始まりの火と、ともした台
            List<BlockPos> fires = new ArrayList<>(List.of(at.start()));
            for (int i = 0; i < lit.length; i++) if (lit[i]) fires.add(at.spots().get(i));
            if (bearer == null) {
                for (ServerPlayer p : near) if (bearer == null) for (BlockPos f : fires) if (flat(p, f) < REACH && bearer == null) take(p);
                return;
            }
            boolean warm = false;
            for (BlockPos f : fires) warm |= flat(bearer, f) < REACH + 0.4;
            fuel = Math.min(1F, warm ? fuel + FLAME_FILL : fuel - STEP / (float) FLAME_LIFE);
            for (int i = 0; i < lit.length; i++) {
                BlockPos p = at.spots().get(i);
                if (lit[i]) {
                    if (now % 10 == 0) level.sendParticles(spark(), p.getX() + 0.5, p.getY() + 1.5, p.getZ() + 0.5, 3, 0.12, 0.15, 0.12, 0.01);
                    continue;
                }
                kindle[i] = worker(List.of(bearer), p) == null ? 0 : kindle[i] + STEP;
                if (kindle[i] < KINDLE) continue;
                lit[i] = true;
                if (tops.get(i) != null) tops.get(i).discard();
                prop(fire(true), mid(p).add(0, 1.0, 0), 0.8F, 0.8F, 0F, 0, false);
                MobFx.play(level, MobFx.Kind.BURST, mid(p).add(0, 1.2, 0), 2.2, t.color());
                sound(p, SoundEvents.FIRECHARGE_USE, 1.4F, 0.7F);
                int left = 0;
                for (boolean b : lit) if (!b) left++;
                if (left == 0) {
                    end(true, near);
                    return;
                }
                tell(near, "lit", left);
            }
        }

        @Override
        SceneViewPayload.Bar bar() {
            return bearer == null ? super.bar() : new SceneViewPayload.Bar(SceneViewPayload.HEALTH, Math.round(Math.max(0F, fuel) * 40F) / 40F, 0L, 0);
        }

        @Override
        List<SceneViewPayload.Mark> marks() {
            List<SceneViewPayload.Mark> out = new ArrayList<>();
            if (bearer == null) out.add(new SceneViewPayload.Mark(SceneViewPayload.GATE, at.start(), (float) REACH));
            for (int i = 0; i < lit.length; i++) {
                if (!lit[i]) out.add(new SceneViewPayload.Mark(SceneViewPayload.POINT, at.spots().get(i), (float) REACH));
                else if (bearer == null) out.add(new SceneViewPayload.Mark(SceneViewPayload.GATE, at.spots().get(i), (float) REACH));
            }
            return out;
        }
    }

    // ================================================================ 崩れる洞・取り戻す荷

    /** 岩: 落とす間・見えてから落ちるまで・落ち始め・広さ・傷。時間 = 前置き + 道のり ÷ 速さ。 */
    public static final int ROCK_GAP = 11, ROCK_WARN = 22, ROCK_FALL = 7;
    public static final double ROCK_R = 1.7, RUN_SPEED = 3.4, HAUL_SPEED = 2.3, EXIT_R = 4.5;
    public static final float ROCK_HIT = 0.14F;
    public static final int RUN_LEAD = 160, HAUL_LEAD = 280, CHASE = 160;

    private static final class Escape extends Run {
        final boolean plunder;
        @Nullable
        ServerPlayer bearer;
        @Nullable
        Display.BlockDisplay load;
        long lostAt = -1;
        final Map<UUID, Vec3> last = new HashMap<>();
        final Map<UUID, Vec3> speed = new HashMap<>();
        final List<Rock> rocks = new ArrayList<>();
        private long started;

        Escape(boolean plunder) {
            this.plunder = plunder;
        }

        private static final class Rock {
            Vec3 at;
            long hit;
            boolean down, done;
            Display.BlockDisplay body;
        }

        @Override
        void ready() {
            prop(Blocks.POLISHED_ANDESITE.defaultBlockState(), mid(at.start()).add(1.4, 0, 0), 0.9F, 0.6F, 0F, 0, false);
            load = prop(t.prize().defaultBlockState(), mid(at.start()).add(1.4, 0.6, 0), 0.7F, 0.7F, 20F, 2, false);
        }

        double length() {
            double len = 0;
            for (int i = 1; i < at.route().size(); i++) len += Math.sqrt(at.route().get(i).distSqr(at.route().get(i - 1)));
            return len;
        }

        @Override
        void start(ServerPlayer who, List<ServerPlayer> near) {
            bearer = who;
            started = now;
            deadline((plunder ? HAUL_LEAD : RUN_LEAD) + (int) (20 * length() / (plunder ? HAUL_SPEED : RUN_SPEED)));
            sound(at.start(), plunder ? SoundEvents.RAID_HORN.value() : SoundEvents.GENERIC_EXPLODE.value(), plunder ? 6F : 1.2F, plunder ? 1.2F : 0.5F);
            if (plunder && at.route().size() > 1) call(mid(at.route().get(1)), 3, 1, 5, who);
        }

        @Override
        void move(List<ServerPlayer> near) {
            if (bearer != null && load != null) load.setPos(bearer.getX(), bearer.getY() + bearer.getBbHeight() + 0.15, bearer.getZ());
            for (Rock r : rocks) {
                if (!r.down && now >= r.hit - ROCK_FALL) {
                    r.down = true;
                    if (r.body != null) r.body.setPos(r.at.x, r.at.y - 0.15, r.at.z);
                }
                if (r.done || now < r.hit) {
                    if (r.done && now >= r.hit + 50 && r.body != null) {
                        chips(t.block(), r.at.add(0, 0.5, 0), 10, 0.4);
                        r.body.discard();
                        r.body = null;
                    }
                    continue;
                }
                r.done = true;
                chips(t.block(), r.at.add(0, 0.4, 0), 24, 0.7);
                MobFx.play(level, MobFx.Kind.DUST, r.at, ROCK_R, 0x8A8078);
                level.playSound(null, r.at.x, r.at.y, r.at.z, SoundEvents.DEEPSLATE_BREAK, SoundSource.BLOCKS, 1.6F, 0.6F);
                for (ServerPlayer p : near) if (Math.hypot(p.getX() - r.at.x, p.getZ() - r.at.z) < ROCK_R && Math.abs(p.getY() - r.at.y) < 2.5) sting(p, ROCK_HIT, r.at, 0.5, 0.2);
            }
            rocks.removeIf(r -> r.done && r.body == null);
        }

        @Override
        void step(List<ServerPlayer> near) {
            if (bearer == null || !near.contains(bearer)) {
                if (lostAt < 0) lostAt = now;
                if (now - lostAt >= 40) end(false, near);
                return;
            }
            lostAt = -1;
            if (flat(bearer, at.route().getLast()) < EXIT_R && Math.abs(bearer.getY() - at.route().getLast().getY()) < 5) {
                end(true, near);
                return;
            }
            for (ServerPlayer p : near) {
                Vec3 was = last.put(p.getUUID(), p.position());
                speed.put(p.getUUID(), was == null ? Vec3.ZERO : p.position().subtract(was).scale(1.0 / STEP));
            }
            if (plunder) {
                bearer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, 0, false, false));
                if ((now - started) / STEP % (CHASE / STEP) == CHASE / STEP - 1) {
                    call(bearer.position(), 2, 7, 13, bearer);
                    tell(near, "chase");
                }
                return;
            }
            if ((now - started) / STEP % Math.max(1, ROCK_GAP / STEP) == 0) for (ServerPlayer p : near) drop(p);
            if (now % 20 == 0) for (ServerPlayer p : near) {
                level.sendParticles(ParticleTypes.WHITE_ASH, p.getX(), p.getY() + 3, p.getZ(), 40, 4, 1, 4, 0);
                level.playSound(null, p.blockPosition(), SoundEvents.WARDEN_STEP, SoundSource.AMBIENT, 1.5F, 0.5F);
            }
        }

        /** その人の少し先へ岩を落とす。 */
        private void drop(ServerPlayer p) {
            Vec3 v = speed.getOrDefault(p.getUUID(), Vec3.ZERO).scale(ROCK_WARN * (0.45 + level.random.nextDouble() * 0.6));
            BlockPos g = CaveTricks.stand(level, p.getX() + v.x + level.random.nextGaussian() * 1.1, p.getZ() + v.z + level.random.nextGaussian() * 1.1, (int) Math.floor(p.getY() + v.y), 0);
            if (g == null) return;
            int up = 2;
            while (up < 9 && level.getBlockState(g.above(up)).getCollisionShape(level, g.above(up)).isEmpty()) up++;
            Rock r = new Rock();
            r.at = mid(g);
            r.hit = now + ROCK_WARN;
            float w = 1.2F + level.random.nextFloat() * 0.5F;
            r.body = prop(t.block().defaultBlockState(), r.at.add(0, up - 0.6, 0), w, w * 0.9F, level.random.nextFloat() * 90F, ROCK_FALL, false);
            rocks.add(r);
            if (r.body != null) Telegraphs.mark(r.body, Area.circle(r.at, ROCK_R), ROCK_WARN, -1, false);
            chips(t.block(), r.at.add(0, up - 0.8, 0), 8, 0.3);
        }

        @Override
        void timeout(List<ServerPlayer> near) {
            if (!plunder) for (ServerPlayer p : near) sting(p, 0.3F, null, 0, 0);
            end(false, near);
        }

        @Override
        List<SceneViewPayload.Mark> marks() {
            return List.of(new SceneViewPayload.Mark(SceneViewPayload.GOAL, at.route().getLast(), (float) EXIT_R));
        }
    }

    // ================================================================ 水晶の調べ

    /** 光る順の長さ(回ごと)・1 つ光る間(tick)・答える時間・触れる距離・間違いの数・間違いの傷。 */
    public static final int[] ECHO_LEN = {3, 4, 5};
    public static final int ECHO_BEAT = 15, ECHO_TIME = 420, ECHO_MISS = 3;
    public static final double TOUCH = 2.0;
    public static final float ECHO_HIT = 0.1F;
    private static final Block[] ECHO_BLOCK = {Blocks.RED_CONCRETE, Blocks.YELLOW_CONCRETE, Blocks.CYAN_CONCRETE, Blocks.BLUE_CONCRETE};
    private static final int[] ECHO_COLOR = {0xFF6B5E, 0xF6CB57, 0x5FD0BC, 0x7F8CFF};
    private static final float[] ECHO_PITCH = {0.707F, 0.891F, 1.059F, 1.414F};

    static final class Echo extends Run {
        final long[] dark = new long[4];
        /** 光っている間だけ重ねる、色つきの明るい柱。 */
        final Display.BlockDisplay[] glow = new Display.BlockDisplay[4];
        List<Integer> song = List.of();
        int round, next, miss;
        long showFrom;
        boolean showing;
        /** 触れたままの水晶(離れるまで数えない)。 */
        final Map<UUID, Integer> on = new HashMap<>();

        @Override
        void ready() {
            for (int i = 0; i < 4; i++) {
                Vec3 p = mid(at.spots().get(i));
                prop(t.block().defaultBlockState(), p, 0.95F, 2.1F, 20F * i, 0, false);
                prop(ECHO_BLOCK[i].defaultBlockState(), p, 1.9F, 0.06F, 20F * i, 0, false);   // 台の色(光る色と同じ)
                prop(t.block().defaultBlockState(), p.add(0.45, 0, 0.3), 0.55F, 1.1F, 50F, 0, false);
                prop(t.block().defaultBlockState(), p.add(-0.4, 0, -0.35), 0.5F, 0.8F, 15F, 0, false);
            }
        }

        @Override
        void start(ServerPlayer who, List<ServerPlayer> near) {
            compose(near);
        }

        private void compose(List<ServerPlayer> near) {
            List<Integer> s = new ArrayList<>();
            while (s.size() < ECHO_LEN[round]) {
                int k = level.random.nextInt(4);
                if (s.isEmpty() || s.getLast() != k) s.add(k);
            }
            song = s;
            replay(near);
        }

        private void replay(List<ServerPlayer> near) {
            showing = true;
            showFrom = now + 25;
            next = 0;
            limit = 0;
            tell(near, "watch", round + 1, ECHO_LEN.length);
        }

        private void unlight(int i) {
            if (glow[i] != null) glow[i].discard();
            glow[i] = null;
        }

        private void shine(int i, int ticks, float vol) {
            dark[i] = now + ticks;
            unlight(i);
            glow[i] = prop(ECHO_BLOCK[i].defaultBlockState(), mid(at.spots().get(i)), 1.05F, 2.25F, 20F * i, 0, true);
            Vec3 p = mid(at.spots().get(i)).add(0, 1.4, 0);
            level.playSound(null, p.x, p.y, p.z, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, vol, ECHO_PITCH[i]);
            level.sendParticles(dust(ECHO_COLOR[i], 1.8F), p.x, p.y, p.z, 26, 0.5, 0.8, 0.5, 0);
            MobFx.play(level, MobFx.Kind.BURST, p, 2.4, ECHO_COLOR[i]);
        }

        @Override
        void move(List<ServerPlayer> near) {
            for (int i = 0; i < 4; i++) if (dark[i] > 0 && now >= dark[i]) {
                dark[i] = 0;
                unlight(i);
            }
            if (!showing || now < showFrom) return;
            long k = now - showFrom;
            if (k % ECHO_BEAT == 0 && k / ECHO_BEAT < song.size()) shine(song.get((int) (k / ECHO_BEAT)), ECHO_BEAT - 4, 2.2F);
            if (k >= (long) song.size() * ECHO_BEAT + 5) {
                showing = false;
                deadline(ECHO_TIME);
                on.clear();
                for (ServerPlayer p : near) for (int i = 0; i < 4; i++) if (flat(p, at.spots().get(i)) < TOUCH) on.put(p.getUUID(), i);   // 立っていた所は、一度離れてから
                tell(near, "go", song.size());
            }
        }

        @Override
        void step(List<ServerPlayer> near) {
            if (showing) return;
            for (ServerPlayer p : near) {
                int here = -1;
                for (int i = 0; i < 4; i++) if (flat(p, at.spots().get(i)) < TOUCH && Math.abs(p.getY() - at.spots().get(i).getY()) < 3) here = i;
                Integer was = here < 0 ? on.remove(p.getUUID()) : on.put(p.getUUID(), here);
                if (here < 0 || was != null && was == here) continue;
                if (here != song.get(next)) {
                    wrong(near, p, here);
                    return;
                }
                shine(here, 10, 1.6F);
                if (++next < song.size()) {
                    tell(near, "next", next, song.size());
                    continue;
                }
                if (++round >= ECHO_LEN.length) {
                    end(true, near);
                    return;
                }
                sound(at.start(), SoundEvents.AMETHYST_BLOCK_RESONATE, 2F, 1.2F);
                compose(near);
                return;
            }
        }

        /** 光っている間は「光る順を覚えよう」(割合 = 何回目か)。 */
        @Override
        SceneViewPayload.Bar bar() {
            return showing ? new SceneViewPayload.Bar(SceneViewPayload.HEALTH, Math.max(0.36F, (round + 1F) / ECHO_LEN.length), 0L, 0) : super.bar();
        }

        @Override
        public int hint() {
            return showing || song.isEmpty() ? -1 : song.get(next);
        }

        private void wrong(List<ServerPlayer> near, @Nullable ServerPlayer by, int here) {
            miss++;
            BlockPos c = here < 0 ? at.start() : at.spots().get(here);
            sound(c, SoundEvents.GLASS_BREAK, 1.6F, 0.6F);
            if (by != null) sting(by, ECHO_HIT, mid(c), 0.9, 0.25);
            MobFx.play(level, MobFx.Kind.BURST, mid(c).add(0, 1, 0), 2.5, t.color());
            if (miss >= ECHO_MISS) {
                end(false, near);
                return;
            }
            call(mid(at.start()), 2, 3, 7, by);
            tell(near, "miss", ECHO_MISS - miss);
            replay(near);
        }

        @Override
        void timeout(List<ServerPlayer> near) {
            wrong(near, null, -1);
        }

        @Override
        List<SceneViewPayload.Mark> marks() {
            List<SceneViewPayload.Mark> out = new ArrayList<>();
            for (BlockPos p : at.spots()) out.add(new SceneViewPayload.Mark(SceneViewPayload.ZONE, p, (float) TOUCH));
            return out;
        }
    }

    // ================================================================ 巣ふさぎ

    /** かえる間(tick)・最初のずれ・ふさぐ長さ・全体の時間・1 回にかえる数。 */
    public static final int HATCH = 420, HATCH_LAG = 90, PLUG = 50, NEST_TIME = 2400, BROOD = 2;

    private static final class Nest extends Works {
        final List<Display.BlockDisplay> nests = new ArrayList<>();
        long started;

        @Override
        int need() {
            return PLUG;
        }

        @Override
        void ready() {
            for (BlockPos p : at.spots()) {
                nests.add(prop(t.block().defaultBlockState(), mid(p).add(0.9, 0, 0), 1.3F, 1.2F, level.random.nextFloat() * 90F, 0, false));
                nests.add(prop(t.block().defaultBlockState(), mid(p).add(0.5, 0, 0.8), 0.7F, 0.7F, level.random.nextFloat() * 90F, 0, false));
            }
        }

        @Override
        void start(ServerPlayer who, List<ServerPlayer> near) {
            open(at.spots().size());
            started = now;
            deadline(NEST_TIME);
        }

        @Override
        void close(int i, List<ServerPlayer> near) {
            for (int k = 0; k < 2; k++) if (nests.get(i * 2 + k) != null) nests.get(i * 2 + k).discard();
            chips(t.block(), mid(at.spots().get(i)).add(0.8, 0.6, 0.2), 50, 0.5);
            sound(at.spots().get(i), SoundEvents.TURTLE_EGG_BREAK, 1.8F, 0.6F);
            tell(near, "closed", left());
        }

        @Override
        void step(List<ServerPlayer> near) {
            works(near, closed.length);
            if (left() == 0) {
                end(true, near);
                return;
            }
            for (int i = 0; i < closed.length; i++) {
                if (closed[i]) continue;
                long k = (now - started + (long) (closed.length - i) * HATCH_LAG) % HATCH;
                BlockPos p = at.spots().get(i);
                if (k > HATCH - 60) {   // かえる前ぶれ
                    chips(t.block(), mid(p).add(0.8, 0.8, 0.2), 6, 0.4);
                    if (k % 20 < STEP) sound(p, SoundEvents.TURTLE_EGG_CRACK, 1.5F, 0.8F);
                }
                if (k >= STEP) continue;
                ServerPlayer who = near.stream().min(java.util.Comparator.comparingDouble(x -> flat(x, p))).orElse(null);
                call(mid(p), BROOD, 0.5, 2.5, who);
                MobFx.play(level, MobFx.Kind.DUST, mid(p).add(0.8, 0, 0.2), 1.6, t.color());
            }
        }
    }

    // ================================================================ 噴き出しの栓

    /** 噴く間(組ごと。予兆 = その長さ)・広さ・傷・栓を閉める長さ・全体の時間。 */
    public static final int VENT_BEAT = 30, STOPPER = 45, VENT_TIME = 2200;
    public static final double VENT_R = 2.1;
    public static final float VENT_HIT = 0.12F;

    private static final class Vent extends Works {
        final List<Display.BlockDisplay> mouths = new ArrayList<>();
        long started;

        @Override
        int need() {
            return STOPPER;
        }

        @Override
        void ready() {
            for (int i = 0; i < at.spots().size(); i++) {
                Vec3 p = mid(at.spots().get(i));
                if (i < 3) prop(t.block().defaultBlockState(), p.add(1.0, 0, 0), 0.8F, 1.0F, 0F, 0, false);
                else mouths.add(prop(Blocks.BLACK_CONCRETE.defaultBlockState(), p.add(0, 0.01, 0), 1.1F, 0.02F, 45F * i, 0, false));
            }
        }

        @Override
        void start(ServerPlayer who, List<ServerPlayer> near) {
            open(3);
            started = now;
            deadline(VENT_TIME);
        }

        @Override
        void close(int i, List<ServerPlayer> near) {
            for (int j = 3; j < at.spots().size(); j++) if (j % 3 == i && mouths.get(j - 3) != null) mouths.get(j - 3).discard();
            sound(at.spots().get(i), SoundEvents.IRON_TRAPDOOR_CLOSE, 1.6F, 0.6F);
            tell(near, "closed", left());
        }

        /** 穴 j の属する栓が開いていて、今が噴く組か。 */
        private boolean live(int j, long beat) {
            return !closed[j % 3] && j % 2 == beat % 2;
        }

        @Override
        void move(List<ServerPlayer> near) {
            long k = now - started, beat = k / VENT_BEAT;
            if (k % VENT_BEAT == 0) {
                for (int j = 3; j < at.spots().size(); j++) {
                    if (beat > 0 && live(j, beat - 1)) burst(near, at.spots().get(j));
                    if (live(j, beat) && mouths.get(j - 3) != null) Telegraphs.mark(mouths.get(j - 3), Area.circle(mid(at.spots().get(j)), VENT_R), VENT_BEAT, -1, false);
                }
            }
        }

        private void burst(List<ServerPlayer> near, BlockPos at) {
            Vec3 p = mid(at);
            MobFx.Kind fx = switch (t.fx()) {
                case "flame" -> MobFx.Kind.FIRE_ERUPT;
                case "spores" -> MobFx.Kind.SPORES;
                default -> MobFx.Kind.GUST;
            };
            MobFx.play(level, fx, p, VENT_R, t.color());
            level.sendParticles("flame".equals(t.fx()) ? ParticleTypes.FLAME : ParticleTypes.CLOUD, p.x, p.y + 1.2, p.z, 22, 0.35, 1.2, 0.35, 0.05);
            level.playSound(null, at, "flame".equals(t.fx()) ? SoundEvents.FIRECHARGE_USE : SoundEvents.BREEZE_SHOOT, SoundSource.BLOCKS, 1.1F, 0.7F);
            for (ServerPlayer x : near) if (flat(x, at) < VENT_R && Math.abs(x.getY() - at.getY()) < 3) {
                sting(x, VENT_HIT, p, 0.45, 0.65);
                if ("spores".equals(t.fx())) x.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
            }
        }

        @Override
        void step(List<ServerPlayer> near) {
            works(near, 3);
            if (left() == 0) end(true, near);
        }
    }

    // ================================================================ 魂の壺(ダンジョン)

    /** 壺の輪の広さ・1 つに要る魂・敵が居なくなってから次を呼ぶまで(tick)。 */
    public static final double JAR_R = 3.2;
    public static final int JAR_NEED = 2, JAR_CALL = 60;

    private static final class Souls extends Run {
        int[] filled;
        long quiet = -1;

        @Override
        void ready() {
            for (BlockPos p : at.spots()) {
                prop(t.block().defaultBlockState(), mid(p), 0.95F, 0.95F, 25F, 0, false);
                prop(Blocks.DARK_OAK_TRAPDOOR.defaultBlockState(), mid(p).add(0, 0.95, 0), 0.8F, 0.6F, 25F, 0, false);
            }
        }

        @Override
        void start(ServerPlayer who, List<ServerPlayer> near) {
            filled = new int[at.spots().size()];
        }

        @Override
        void died(net.minecraft.world.entity.LivingEntity e) {
            if (filled == null || !(e instanceof MmmoMob)) return;
            int best = -1;
            for (int i = 0; i < filled.length; i++) if (filled[i] < JAR_NEED && flat(e, at.spots().get(i)) <= JAR_R && Math.abs(e.getY() - at.spots().get(i).getY()) < 4 && (best < 0 || flat(e, at.spots().get(i)) < flat(e, at.spots().get(best)))) best = i;
            if (best < 0) return;
            filled[best]++;
            Vec3 a = e.position().add(0, e.getBbHeight() * 0.6, 0), b = mid(at.spots().get(best)).add(0, 1.2, 0);
            for (int k = 0; k <= 12; k++) {
                Vec3 p = a.lerp(b, k / 12.0);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y + Math.sin(k / 12.0 * Math.PI) * 0.8, p.z, 1, 0.03, 0.03, 0.03, 0);
            }
            sound(at.spots().get(best), SoundEvents.SOUL_ESCAPE.value(), 2F, 0.8F + 0.3F * filled[best]);
            if (filled[best] >= JAR_NEED) {
                prop(Blocks.SOUL_CAMPFIRE.defaultBlockState(), mid(at.spots().get(best)).add(0, 1.0, 0), 0.7F, 0.7F, 0F, 0, false);
                MobFx.play(level, MobFx.Kind.BURST, b, 2.2, t.color());
            }
        }

        int left() {
            int k = 0;
            for (int f : filled) k += JAR_NEED - f;
            return k;
        }

        @Override
        void step(List<ServerPlayer> near) {
            if (left() == 0) {
                end(true, near);
                return;
            }
            for (int i = 0; i < filled.length; i++) if (filled[i] >= JAR_NEED && now % 10 == 0) {
                BlockPos p = at.spots().get(i);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX() + 0.5, p.getY() + 1.4, p.getZ() + 0.5, 2, 0.12, 0.12, 0.12, 0.01);
            }
            // 魂が足りないのに敵が居ない: 少し待って次を呼ぶ
            boolean any = !level.getEntitiesOfClass(MmmoMob.class, new net.minecraft.world.phys.AABB(at.start()).inflate(24, 8, 24), net.minecraft.world.entity.LivingEntity::isAlive).isEmpty();
            if (any) quiet = -1;
            else if (quiet < 0) quiet = now;
            else if (now - quiet >= JAR_CALL && !near.isEmpty()) {
                quiet = -1;
                call(mid(at.start()), 2, 2, 6, near.get(level.random.nextInt(near.size())));
            }
        }

        /** 棒は、満ちた割合。 */
        @Override
        SceneViewPayload.Bar bar() {
            int all = filled.length * JAR_NEED;
            return new SceneViewPayload.Bar(SceneViewPayload.WORK, (all - left()) / (float) all, 0L, 0);
        }

        @Override
        List<SceneViewPayload.Mark> marks() {
            List<SceneViewPayload.Mark> out = new ArrayList<>();
            for (int i = 0; i < filled.length; i++) if (filled[i] < JAR_NEED) out.add(new SceneViewPayload.Mark(SceneViewPayload.ZONE, at.spots().get(i), (float) JAR_R));
            return out;
        }
    }

    // ================================================================ 回る光(ダンジョン)

    /** 光の本数・1 tick に回る角度(度)・太さ(当たりの半分)・跳んで越えられる高さ・傷・次に当たるまで(tick)・動き出すまで・止める長さ・止めた数ごとに速くなる割合。 */
    public static final int ARMS = 2, BEAM_GRACE = 20, BEAM_LEAD = 40, SWITCH = 40;
    public static final double BEAM_TURN = 1.3, BEAM_HALF = 0.45, BEAM_TOP = 0.75, BEAM_FASTER = 0.25;
    public static final float BEAM_HIT = 0.14F;

    private static final class Beam extends Works {
        final List<Display.BlockDisplay> arms = new ArrayList<>();
        final Map<UUID, Long> burnt = new HashMap<>();
        double angle;
        long from;

        @Override
        int need() {
            return SWITCH;
        }

        /** 光の長さ = 部屋の角まで(layout の halls の 1 つ目の広さ)。 */
        double reach() {
            return at.halls().isEmpty() ? 10 : at.halls().getFirst().radius();
        }

        @Override
        void ready() {
            Vec3 c = mid(at.start());
            prop(t.block().defaultBlockState(), c, 1.2F, 0.5F, 0F, 0, false);
            prop(t.prize().defaultBlockState(), c.add(0, 0.5, 0), 0.7F, 0.7F, 45F, 0, true);
            for (BlockPos p : at.spots()) prop(t.block().defaultBlockState(), mid(p).add(0.9, 0, 0), 0.7F, 1.0F, 0F, 0, false);
        }

        @Override
        void start(ServerPlayer who, List<ServerPlayer> near) {
            open(at.spots().size());
            from = now + BEAM_LEAD;
            // 始めの向き: 人の居ない方
            Vec3 d = com.mmmo.mob.ai.Moves.flat(mid(at.start()), who.position());
            angle = Math.toDegrees(Math.atan2(-d.x, d.z)) + 90;
            for (int i = 0; i < ARMS; i++) arms.add(arm());
            turn();
        }

        @Nullable
        private Display.BlockDisplay arm() {
            Display.BlockDisplay e = EntityType.BLOCK_DISPLAY.create(level);
            if (e == null) return null;
            CompoundTag tag = new CompoundTag(), tr = new CompoundTag(), light = new CompoundTag();
            tag.put("block_state", NbtUtils.writeBlockState(t.prize().defaultBlockState()));
            tr.put("translation", floats(-0.14F, 0.22F, 0.6F));
            tr.put("scale", floats(0.28F, 0.28F, (float) reach()));
            tr.put("left_rotation", floats(0, 0, 0, 1));
            tr.put("right_rotation", floats(0, 0, 0, 1));
            tag.put("transformation", tr);
            tag.putInt("teleport_duration", 2);
            light.putInt("sky", 15);
            light.putInt("block", 15);
            tag.put("brightness", light);
            e.load(tag);
            Vec3 c = mid(at.start());
            e.moveTo(c.x, c.y, c.z, 0F, 0F);
            e.addTag(Scenes.TAG);
            if (!level.addFreshEntity(e)) return null;
            props.add(e);
            return e;
        }

        private void turn() {
            for (int i = 0; i < arms.size(); i++) if (arms.get(i) != null) arms.get(i).setYRot((float) net.minecraft.util.Mth.wrapDegrees(angle + 360.0 * i / ARMS));
        }

        @Override
        void close(int i, List<ServerPlayer> near) {
            sound(at.spots().get(i), SoundEvents.LEVER_CLICK, 2F, 0.6F);
            sound(at.start(), SoundEvents.BEACON_POWER_SELECT, 1F, 1.4F);
            tell(near, "closed", left());
        }

        @Override
        void move(List<ServerPlayer> near) {
            if (now < from) return;
            angle += BEAM_TURN * (1 + BEAM_FASTER * (closed.length - left()));
            turn();
            Vec3 c = mid(at.start());
            for (ServerPlayer p : near) {
                if (p.getY() - c.y > BEAM_TOP || p.getY() - c.y < -1.5 || now - burnt.getOrDefault(p.getUUID(), -99L) < BEAM_GRACE) continue;
                double dx = p.getX() - c.x, dz = p.getZ() - c.z;
                for (int i = 0; i < ARMS; i++) {
                    double a = Math.toRadians(angle + 360.0 * i / ARMS), fx = -Math.sin(a), fz = Math.cos(a), along = dx * fx + dz * fz, side = Math.abs(dx * fz - dz * fx);
                    if (along < 0.4 || along > reach() + 0.6 || side > BEAM_HALF) continue;
                    burnt.put(p.getUUID(), now);
                    sting(p, BEAM_HIT, c, 0.5, 0.25);
                    level.playSound(null, p.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.8F, 1.5F);
                    level.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 0.5, p.getZ(), 10, 0.2, 0.3, 0.2, 0.05);
                    break;
                }
            }
        }

        @Override
        void step(List<ServerPlayer> near) {
            works(near, closed.length);
            if (left() == 0) end(true, near);
        }
    }
}
