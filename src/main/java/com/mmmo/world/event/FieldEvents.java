package com.mmmo.world.event;

import com.mmmo.guild.EscortEntity;
import com.mmmo.guild.Escorts;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.quest.SceneViewPayload;
import com.mmmo.quest.Scenes;
import com.mmmo.world.WorldShape;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 倒すだけではない出来事 3 種(依頼者の決定 2026-12-24「全部」: 後半の地域に出来事を足す)。始まりと終わり・報酬は WorldEvents、ここは中身。
 * <ul>
 *   <li>隊商(カルム): 商人と駱駝 2 頭が道(def.path)を歩く。途中で 3 回襲われ、敵が近い間は止まる。着いた数で報酬が変わる。</li>
 *   <li>吹雪(グラシエ): 焚き火 4 つ。火は弱り続け、そばに立つと薪をくべられる。火から離れると凍える。敵は火を消しに来る。終わりまでに残った火の数で報酬が変わる。全部消えたら負け。</li>
 *   <li>百鬼夜行(ノクト。夜だけ): 妖の列が道を歩く。後ろを静かについて歩けば、最後に礼がもらえる。前を横切る事 2 回か、打つと、列が怒って襲って来る。</li>
 * </ul>
 * 数値は私の判断の初期値。出した物には Scenes.TAG を付け、保存に残っても読み込まない。
 */
public final class FieldEvents {

    /** 進める間(tick)。歩きだけは毎 tick。 */
    public static final int STEP = 10;
    /** 印を見せる範囲(出来事の広さの外側)。 */
    private static final double SEE = 40;

    private FieldEvents() {}

    /** 出来事の中身。 */
    abstract static class Field {
        final WorldEvents.Running r;
        /** 終わったか(勝ち負けは score > 0)。 */
        boolean done;
        /** 今の時刻(tick。move の中で使う)。 */
        long clock;
        /** 今見せている物(人ごと)。 */
        private final Map<UUID, SceneViewPayload> sent = new HashMap<>();

        Field(WorldEvents.Running r) {
            this.r = r;
        }

        abstract void begin(ServerLevel level);

        /** 毎 tick(滑らかに歩く物だけ)。 */
        void move(ServerLevel level) {}

        abstract void step(ServerLevel level, long now, List<ServerPlayer> near);

        /** 出来の割合(0〜1。0 = 負け)。人ごとに違う出来事は shareOf。 */
        abstract double score();

        double shareOf(UUID player) {
            return score();
        }

        abstract void clear(ServerLevel level);

        abstract Component bar(Component title);

        abstract SceneViewPayload view(String key);

        /** 人ごとに違う物を見せる出来事だけ書き換える。 */
        SceneViewPayload view(String key, ServerPlayer p) {
            return view(key);
        }

        /** 時間切れの時の扱い(true = そこまでの出来で終わる)。 */
        boolean survivesTimeout() {
            return false;
        }

        void show(List<ServerPlayer> near) {
            String key = "event_" + r.def.type();
            Set<UUID> now = new HashSet<>();
            for (ServerPlayer p : near) {
                now.add(p.getUUID());
                SceneViewPayload v = view(key, p);
                if (!v.equals(sent.put(p.getUUID(), v))) PacketDistributor.sendToPlayer(p, v);
            }
            if (!near.isEmpty()) for (UUID u : sent.keySet()) if (!now.contains(u) && near.getFirst().server.getPlayerList().getPlayer(u) instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, SceneViewPayload.none(key));
            sent.keySet().retainAll(now);
        }

        void hide(ServerLevel level) {
            for (UUID u : sent.keySet()) if (level.getServer().getPlayerList().getPlayer(u) instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, SceneViewPayload.none("event_" + r.def.type()));
            sent.clear();
        }
    }

    static Field create(WorldEvents.Running r) {
        return switch (r.def.type()) {
            case EventDef.CARAVAN -> new Caravan(r);
            case EventDef.BLIZZARD -> new Blizzard(r);
            case EventDef.PARADE -> new Parade(r);
            default -> FieldFairs.create(r);
        };
    }

    // ---- 共通

    private static double flat(LivingEntity e, BlockPos at) {
        return Math.hypot(e.getX() - at.getX() - 0.5, e.getZ() - at.getZ() - 0.5);
    }

    /** 敵を出す(c のまわり from〜to)。prey を狙う。 */
    static void foes(ServerLevel level, WorldEvents.Running r, List<EventDef.Spawn> wave, Vec3 c, double from, double to, @Nullable LivingEntity prey) {
        for (EventDef.Spawn s : wave) for (int i = 0; i < s.count(); i++) {
            double a = level.random.nextDouble() * Math.PI * 2;
            for (int t = 0; t < 16; t++) {
                double b = a + t * 0.7, d = from + level.random.nextDouble() * (to - from);
                int x = Mth.floor(c.x + Math.cos(b) * d), z = Mth.floor(c.z + Math.sin(b) * d);
                if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;
                int y = WorldShape.standY(x, z);
                if (y < 0 || Math.abs(y - c.y) > 8) continue;
                MmmoMob m = mob(level, s, new Vec3(x + 0.5, y, z + 0.5));
                if (m == null) break;
                if (prey != null) m.setTarget(prey);
                r.mobs.add(m.getUUID());
                break;
            }
        }
    }

    @Nullable
    private static MmmoMob mob(ServerLevel level, EventDef.Spawn s, Vec3 at) {
        if (!(BuiltInRegistries.ENTITY_TYPE.get(s.mob()).create(level) instanceof MmmoMob m)) return null;
        m.moveTo(at.x, at.y, at.z, level.random.nextFloat() * 360F, 0F);
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.EVENT, null);
        m.setMobLevel(s.level());
        m.setPersistenceRequired();
        m.addTag(Scenes.TAG);
        return level.addFreshEntity(m) ? m : null;
    }

    static List<MmmoMob> alive(ServerLevel level, WorldEvents.Running r) {
        List<MmmoMob> out = new ArrayList<>();
        for (UUID u : r.mobs) if (level.getEntity(u) instanceof MmmoMob m && m.isAlive()) out.add(m);
        return out;
    }

    /** 道の上を並んで歩く列(毎 tick 位置を決めて動かす。実体の AI は使わないので、つかえない)。 */
    static final class Line {
        final List<BlockPos> path;
        final double[] at;
        double head;

        Line(List<BlockPos> path) {
            this.path = path;
            at = new double[path.size()];
            for (int i = 1; i < at.length; i++) at[i] = at[i - 1] + Math.hypot(path.get(i).getX() - path.get(i - 1).getX(), path.get(i).getZ() - path.get(i - 1).getZ());
        }

        double length() {
            return at[at.length - 1];
        }

        /** 始めから s ブロックの所(x, z)と向き。 */
        double[] point(double s) {
            s = Mth.clamp(s, 0, length() - 1.0E-3);
            int i = 1;
            while (i < at.length - 1 && at[i] < s) i++;
            double k = (s - at[i - 1]) / Math.max(1.0E-6, at[i] - at[i - 1]);
            BlockPos a = path.get(i - 1), b = path.get(i);
            double dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ(), len = Math.max(1.0E-6, Math.hypot(dx, dz));
            return new double[] {a.getX() + 0.5 + dx * k, a.getZ() + 0.5 + dz * k, dx / len, dz / len, a.getY() + (b.getY() - a.getY()) * k};
        }

        /** その人が、道のどこに一番近いか(始めからのブロック)と、道からの離れ。 */
        double[] nearest(double x, double z) {
            double best = Double.MAX_VALUE, s = 0;
            for (double t = 0; t <= length(); t += 1.5) {
                double[] p = point(t);
                double d = Math.hypot(p[0] - x, p[1] - z);
                if (d < best) {
                    best = d;
                    s = t;
                }
            }
            return new double[] {s, best};
        }

        /** e を始めから s の所へ動かす。 */
        void put(ServerLevel level, LivingEntity e, double s) {
            double[] p = point(s), ahead = point(Math.min(length(), s + 1.2));
            int bx = Mth.floor(p[0]), bz = Mth.floor(p[1]);
            if (!level.hasChunkAt(new BlockPos(bx, 64, bz))) return;
            double ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz), y = e.getY();
            if (Math.abs(ground - p[4]) > 2.5) ground = p[4];   // 屋根や門の下を通る所は、道の高さ
            y = Math.abs(ground - y) > 3 ? ground : y + Mth.clamp(ground - y, -0.35, 0.35);
            double dx = ahead[0] - p[0], dz = ahead[1] - p[1];
            float yaw = Math.hypot(dx, dz) < 0.05 ? e.getYRot() : (float) Math.toDegrees(Math.atan2(-dx, dz));
            float turn = e.getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - e.getYRot()), -9F, 9F);
            e.setPos(p[0], y, p[1]);
            e.setYRot(turn);
            e.yBodyRot = turn;
            e.yHeadRot = turn;
        }
    }

    // ---------------------------------------------------------------- 隊商

    /** 隊商の長さ・歩く速さ(1 tick)・間・敵が近いと止まる距離・襲われる所(道の割合)・体力の倍率。 */
    public static final double CARAVAN_SPEED = 0.09, CARAVAN_GAP = 3.6, CARAVAN_STOP = 18;
    public static final double[] CARAVAN_AMBUSH = {0.16, 0.46, 0.76};
    public static final float CARAVAN_HP = 2.0F;
    public static final int CARAVAN_SIZE = 3;

    static final class Caravan extends Field {
        final Line line;
        final List<Mob> wards = new ArrayList<>();
        boolean halted;

        Caravan(WorldEvents.Running r) {
            super(r);
            line = new Line(r.def.path());
            line.head = CARAVAN_GAP * (CARAVAN_SIZE - 1);
        }

        @Override
        void begin(ServerLevel level) {
            int lv = WorldEvents.maxLevel(r);
            for (int i = 0; i < CARAVAN_SIZE; i++) {
                Mob e = i == 0 ? EscortEntity.still(level, "hugo") : EntityType.CAMEL.create(level);
                if (e == null) continue;
                e.setCustomName(Component.translatable(i == 0 ? "quest.mmmo.event_caravan.lead" : "quest.mmmo.event_caravan.who"));
                e.setCustomNameVisible(true);
                var hp = e.getAttribute(Attributes.MAX_HEALTH);
                if (hp != null) hp.setBaseValue(Escorts.health(lv) * CARAVAN_HP);
                e.setHealth(e.getMaxHealth());
                e.addTag(Scenes.TAG);
                e.addTag(Scenes.WARD);
                e.setPersistenceRequired();
                e.setNoAi(true);
                double[] p = line.point(line.head - i * CARAVAN_GAP);
                e.moveTo(p[0], WorldShape.standY(Mth.floor(p[0]), Mth.floor(p[1])), p[1], (float) Math.toDegrees(Math.atan2(-p[2], p[3])), 0F);
                if (level.addFreshEntity(e)) wards.add(e);
            }
        }

        List<Mob> left() {
            return wards.stream().filter(w -> w.isAlive() && !w.isRemoved()).toList();
        }

        @Override
        void move(ServerLevel level) {
            if (halted || done) return;
            line.head = Math.min(line.length(), line.head + CARAVAN_SPEED);
            for (int i = 0; i < wards.size(); i++) if (wards.get(i).isAlive()) line.put(level, wards.get(i), line.head - i * CARAVAN_GAP);
        }

        @Override
        void step(ServerLevel level, long now, List<ServerPlayer> near) {
            List<Mob> left = left();
            if (left.isEmpty() || line.head >= line.length() - 0.5) {
                done = true;
                return;
            }
            Vec3 c = left.getFirst().position();
            int next = r.wave + 1;
            if (next < CARAVAN_AMBUSH.length && next < r.def.waves().size() && line.head >= line.length() * CARAVAN_AMBUSH[next]) {
                r.wave = next;
                foes(level, r, r.def.waves().get(next), c, 13, 18, left.get(level.random.nextInt(left.size())));
                level.playSound(null, c.x, c.y, c.z, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 2F, 1.2F);
                for (ServerPlayer p : near) p.displayClientMessage(Component.translatable("mmmo.event.caravan.ambush", next + 1, r.def.waves().size()), true);
            }
            boolean danger = false;
            for (MmmoMob m : alive(level, r)) {
                if (m.getTarget() == null || !m.getTarget().isAlive()) m.setTarget(left.stream().min(Comparator.comparingDouble(m::distanceToSqr)).orElse(null));
                danger |= left.stream().anyMatch(w -> w.distanceTo(m) < CARAVAN_STOP);
            }
            halted = danger;
            for (ServerPlayer p : near) if (left.stream().anyMatch(w -> w.distanceTo(p) < 24)) r.joined.add(p.getUUID());
        }

        @Override
        double score() {
            return line.head < line.length() - 0.5 ? 0 : left().size() / (double) CARAVAN_SIZE;
        }

        @Override
        void clear(ServerLevel level) {
            for (Mob w : wards) {
                if (w.isAlive()) level.sendParticles(ParticleTypes.CLOUD, w.getX(), w.getY() + 1, w.getZ(), 14, 0.5, 0.6, 0.5, 0.02);
                w.discard();
            }
        }

        @Override
        Component bar(Component title) {
            return Component.translatable("mmmo.event.bar.caravan", title, left().size(), CARAVAN_SIZE, (int) Math.round(100 * line.head / line.length()));
        }

        @Override
        SceneViewPayload view(String key) {
            float hp = 0, max = 0;
            for (Mob w : wards) {
                hp += w.isAlive() ? w.getHealth() : 0;
                max += w.getMaxHealth();
            }
            return new SceneViewPayload(key, List.of(new SceneViewPayload.Mark(SceneViewPayload.GOAL, line.path.getLast(), 4F)), "", List.of(),
                    new SceneViewPayload.Bar(SceneViewPayload.HEALTH, max <= 0 ? 0 : Math.round(hp / max * 50F) / 50F, 0L, 0));
        }
    }

    // ---------------------------------------------------------------- 吹雪

    /** 焚き火: くべる距離・暖かい距離・燃え尽きるまで・いっぱいになるまで・敵 1 体が消すまで(tick)・弱い印・つけ直しに要る量。 */
    public static final double TEND = 2.8, WARM = 9, SNUFF = 3;
    public static final int BURN_OUT = 1100, FILL = 80, SNUFF_TICKS = 260;
    public static final float LOW = 0.35F, RELIGHT = 0.3F;
    /** 敵の来る間・寒さの傷(最大体力の割合。1 秒ごと。COLD_FLOOR より下へは減らさない)。 */
    public static final int GUST_WAVE = 700;
    public static final float COLD = 0.03F, COLD_FLOOR = 0.25F;

    static final class Blizzard extends Field {
        final BlockPos center;
        final List<BlockPos> fires;
        final float[] fuel;
        final boolean[] lit;
        final Display.BlockDisplay[] shown;
        long started;

        Blizzard(WorldEvents.Running r) {
            super(r);
            center = r.def.path().getFirst();
            fires = r.def.path().subList(1, r.def.path().size());
            fuel = new float[fires.size()];
            lit = new boolean[fires.size()];
            shown = new Display.BlockDisplay[fires.size()];
            Arrays.fill(fuel, 0.8F);
            Arrays.fill(lit, true);
        }

        @Override
        void begin(ServerLevel level) {
            started = level.getGameTime();
            for (int i = 0; i < fires.size(); i++) build(level, i);
        }

        private void build(ServerLevel level, int i) {
            if (shown[i] != null) shown[i].discard();
            Display.BlockDisplay e = EntityType.BLOCK_DISPLAY.create(level);
            if (e == null) return;
            CompoundTag tag = new CompoundTag();
            tag.put("block_state", NbtUtils.writeBlockState(Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, lit[i])));
            e.load(tag);
            e.moveTo(fires.get(i).getX(), fires.get(i).getY(), fires.get(i).getZ(), 0F, 0F);
            e.addTag(Scenes.TAG);
            if (level.addFreshEntity(e)) shown[i] = e;
        }

        int burning() {
            int n = 0;
            for (boolean b : lit) if (b) n++;
            return n;
        }

        @Override
        void step(ServerLevel level, long now, List<ServerPlayer> near) {
            int wave = (int) ((now - started) / GUST_WAVE);
            if (wave > r.wave && wave < r.def.waves().size()) {
                r.wave = wave;
                foes(level, r, r.def.waves().get(wave), Vec3.atBottomCenterOf(center), 22, 30, null);
                for (ServerPlayer p : near) p.displayClientMessage(Component.translatable("mmmo.event.blizzard.wave"), true);
            }
            List<MmmoMob> mobs = alive(level, r);
            for (int i = 0; i < fires.size(); i++) {
                BlockPos at = fires.get(i);
                boolean tended = false;
                for (ServerPlayer p : near) if (p.isAlive() && flat(p, at) < TEND && Math.abs(p.getY() - at.getY()) < 3) {
                    tended = true;
                    r.joined.add(p.getUUID());
                }
                long foes = mobs.stream().filter(m -> flat(m, at) < SNUFF).count();
                float f = fuel[i] - (lit[i] ? STEP / (float) BURN_OUT : 0) - foes * STEP / (float) SNUFF_TICKS + (tended ? STEP / (float) FILL : 0);
                fuel[i] = Mth.clamp(f, 0F, 1F);
                if (lit[i] && fuel[i] <= 0F) {
                    lit[i] = false;
                    build(level, i);
                    level.playSound(null, at, SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 1.6F, 0.8F);
                    for (ServerPlayer p : near) p.displayClientMessage(Component.translatable("mmmo.event.blizzard.out", burning()), true);
                } else if (!lit[i] && fuel[i] >= RELIGHT) {
                    lit[i] = true;
                    build(level, i);
                    level.playSound(null, at, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.2F, 1F);
                }
                if (tended) level.sendParticles(ParticleTypes.LAVA, at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5, 1, 0.1, 0.1, 0.1, 0);
                if (lit[i]) level.sendParticles(ParticleTypes.FLAME, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 2 + Math.round(fuel[i] * 8), 0.2, 0.15 + fuel[i] * 0.3, 0.2, 0.01);
                if (lit[i] && now % 40 < STEP) level.playSound(null, at, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 1.4F, 1F);
            }
            // 狙う人の居ない敵は、燃えている火へ向かう
            for (MmmoMob m : mobs) {
                if (m.getTarget() != null && m.getTarget().isAlive() && m.distanceTo(m.getTarget()) < 8) continue;
                BlockPos to = null;
                for (int i = 0; i < fires.size(); i++) if (lit[i] && (to == null || flat(m, fires.get(i)) < flat(m, to))) to = fires.get(i);
                if (to == null || flat(m, to) < SNUFF - 0.8) continue;
                m.setTarget(null);
                if (m.getNavigation().isDone()) m.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 1.0);
            }
            // 吹雪と寒さ
            for (ServerPlayer p : near) {
                if (flat(p, center) > r.def.radius()) continue;
                level.sendParticles(p, ParticleTypes.SNOWFLAKE, true, p.getX(), p.getY() + 3, p.getZ(), 150, 8, 3, 8, 0.15);
                level.sendParticles(p, ParticleTypes.WHITE_ASH, true, p.getX(), p.getY() + 2, p.getZ(), 200, 10, 3, 10, 0.2);
                if (now % 20 >= STEP || !p.isAlive() || p.isCreative()) continue;
                boolean warm = false;
                for (int i = 0; i < fires.size(); i++) warm |= lit[i] && flat(p, fires.get(i)) < WARM;
                if (warm) continue;
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1, false, false));
                p.displayClientMessage(Component.translatable("mmmo.event.blizzard.cold"), true);
                if (p.getHealth() > p.getMaxHealth() * COLD_FLOOR) p.hurt(level.damageSources().freeze(), p.getMaxHealth() * COLD);
            }
            if (now % 60 < STEP) {
                MobFx.play(level, MobFx.Kind.FROST_GUST, Vec3.atBottomCenterOf(center).add(level.random.nextGaussian() * 9, 1, level.random.nextGaussian() * 9), level.random.nextFloat() * 40 - 110, 7, 0xBFE8FF);
                level.playSound(null, center, SoundEvents.ELYTRA_FLYING, SoundSource.WEATHER, 0.5F, 0.6F);
            }
            if (burning() == 0) done = true;
        }

        @Override
        boolean survivesTimeout() {
            return true;
        }

        @Override
        double score() {
            return burning() / (double) fires.size();
        }

        @Override
        void clear(ServerLevel level) {
            for (Display.BlockDisplay d : shown) if (d != null) d.discard();
        }

        @Override
        Component bar(Component title) {
            return Component.translatable("mmmo.event.bar.blizzard", title, burning(), fires.size());
        }

        @Override
        SceneViewPayload view(String key) {
            List<SceneViewPayload.Mark> marks = new ArrayList<>();
            for (int i = 0; i < fires.size(); i++) marks.add(new SceneViewPayload.Mark(fuel[i] < LOW ? SceneViewPayload.POINT : SceneViewPayload.ZONE, fires.get(i), (float) TEND));
            return new SceneViewPayload(key, marks, "", List.of(), SceneViewPayload.Bar.OFF);
        }
    }

    // ---------------------------------------------------------------- 百鬼夜行

    /** 列の速さ・間・ついて歩く距離・前を横切ったとみなす広さ(先頭からの長さと、道からの離れ)・許される回数・礼がもらえる割合。 */
    public static final double PARADE_SPEED = 0.075, PARADE_GAP = 3.2, FOLLOW_R = 13, FRONT_LEN = 9, FRONT_SIDE = 4;
    public static final int PARADE_CROSS = 2, CROSS_REST = 80;
    public static final double FOLLOW_ENOUGH = 0.5, ANGRY_SHARE = 0.7;
    /** 夜とみなす時刻(1 日の中の tick)。 */
    public static final int NIGHT_FROM = 13000, NIGHT_TO = 21500;

    static final class Parade extends Field {
        final Line line;
        final List<MmmoMob> crew = new ArrayList<>();
        final Map<UUID, Integer> followed = new HashMap<>(), crossed = new HashMap<>();
        final Map<UUID, Long> crossAt = new HashMap<>();
        int walked, stare;
        boolean angry;

        Parade(WorldEvents.Running r) {
            super(r);
            line = new Line(r.def.path());
        }

        @Override
        void begin(ServerLevel level) {
            int n = 0;
            for (List<EventDef.Spawn> w : r.def.waves()) for (EventDef.Spawn s : w) n += s.count();
            line.head = Math.min(PARADE_GAP * (n - 1), line.length() * 0.35);
            int i = 0;
            for (List<EventDef.Spawn> w : r.def.waves()) for (EventDef.Spawn s : w) for (int k = 0; k < s.count(); k++, i++) {
                double[] p = line.point(line.head - i * PARADE_GAP);
                MmmoMob m = mob(level, s, new Vec3(p[0], WorldShape.standY(Mth.floor(p[0]), Mth.floor(p[1])), p[1]));
                if (m == null) continue;
                m.setNoAi(true);
                m.setYRot((float) Math.toDegrees(Math.atan2(-p[2], p[3])));
                crew.add(m);
                r.mobs.add(m.getUUID());
                level.sendParticles(ParticleTypes.SOUL, m.getX(), m.getY() + 1, m.getZ(), 12, 0.5, 0.6, 0.5, 0.03);
            }
        }

        /** 怒る: 列が解けて、近くの人へ襲いかかる。 */
        void rage(ServerLevel level, @Nullable ServerPlayer by) {
            if (angry) return;
            angry = true;
            for (MmmoMob m : crew) {
                if (!m.isAlive()) continue;
                m.setNoAi(false);
                if (by != null) m.setTarget(by);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, m.getX(), m.getY() + 1, m.getZ(), 24, 0.5, 0.8, 0.5, 0.05);
            }
            BlockPos c = crew.isEmpty() ? line.path.getFirst() : crew.getFirst().blockPosition();
            level.playSound(null, c, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.8F, 1.4F);
            for (ServerPlayer p : WorldEvents.near(level, r.def, SEE)) p.sendSystemMessage(Component.translatable("mmmo.event.parade.angry"));
        }

        @Override
        void move(ServerLevel level) {
            if (angry || done) return;
            if (stare > 0) {
                stare--;
                return;
            }
            line.head = Math.min(line.length(), line.head + PARADE_SPEED);
            for (int i = 0; i < crew.size(); i++) if (crew.get(i).isAlive()) line.put(level, crew.get(i), line.head - i * PARADE_GAP);
        }

        @Override
        void step(ServerLevel level, long now, List<ServerPlayer> near) {
            crew.removeIf(m -> !m.isAlive() || m.isRemoved());
            if (crew.isEmpty()) {
                done = true;
                return;
            }
            if (angry) {
                for (MmmoMob m : crew) {
                    if (m.getTarget() != null && m.getTarget().isAlive()) continue;
                    near.stream().filter(p -> p.isAlive() && !p.isCreative()).min(Comparator.comparingDouble(m::distanceToSqr)).ifPresent(m::setTarget);
                }
                return;
            }
            if (now % 40 < STEP) {
                Vec3 at = crew.getFirst().position();
                level.playSound(null, at.x, at.y, at.z, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 1.6F, 0.6F);
                for (MmmoMob m : crew) level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, m.getX(), m.getY() + m.getBbHeight() + 0.4, m.getZ(), 2, 0.2, 0.1, 0.2, 0.005);
            }
            walked++;
            for (ServerPlayer p : near) {
                if (!p.isAlive()) continue;
                double[] on = line.nearest(p.getX(), p.getZ());
                boolean front = on[1] < FRONT_SIDE && on[0] > line.head + 1.5 && on[0] < line.head + FRONT_LEN;
                if (front && now >= crossAt.getOrDefault(p.getUUID(), 0L)) {
                    crossAt.put(p.getUUID(), now + CROSS_REST);
                    int n = crossed.merge(p.getUUID(), 1, Integer::sum);
                    if (n >= PARADE_CROSS) {
                        rage(level, p);
                        return;
                    }
                    stare = 50;
                    level.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 0.7F, 0.6F);
                    p.displayClientMessage(Component.translatable("mmmo.event.parade.cross"), true);
                    continue;
                }
                boolean with = !front && crew.stream().anyMatch(m -> m.distanceTo(p) < FOLLOW_R);
                if (with) {
                    r.joined.add(p.getUUID());
                    followed.merge(p.getUUID(), 1, Integer::sum);
                }
                if (now % 20 < STEP && now >= crossAt.getOrDefault(p.getUUID(), 0L) && (with || followed.containsKey(p.getUUID())))
                    p.displayClientMessage(Component.translatable(with ? "mmmo.event.parade.follow" : "mmmo.event.parade.far", (int) Math.round(100 * share(p.getUUID()))), true);
            }
            if (line.head >= line.length() - 0.5) done = true;
        }

        /** 道のり全体のうち、ついて歩いた割合(0〜1)。 */
        double share(UUID u) {
            double total = Math.max(1, line.length() / PARADE_SPEED / STEP - (PARADE_GAP * 2 / PARADE_SPEED / STEP));
            return Math.min(1, followed.getOrDefault(u, 0) / total);
        }

        @Override
        double score() {
            if (angry) return crew.isEmpty() ? ANGRY_SHARE : 0;
            if (line.head < line.length() - 0.5) return 0;
            return followed.keySet().stream().mapToDouble(this::shareOf).max().orElse(0);
        }

        @Override
        double shareOf(UUID u) {
            if (angry) return score();
            double s = share(u);
            return s < FOLLOW_ENOUGH ? 0 : s;
        }

        @Override
        void clear(ServerLevel level) {
            for (MmmoMob m : crew) if (m.isAlive()) {
                level.sendParticles(ParticleTypes.SOUL, m.getX(), m.getY() + 1, m.getZ(), 20, 0.5, 0.8, 0.5, 0.04);
                m.discard();
            }
        }

        @Override
        Component bar(Component title) {
            return angry ? Component.translatable("mmmo.event.bar.parade.angry", title, crew.size()) : Component.translatable("mmmo.event.bar.parade", title, (int) Math.round(100 * line.head / line.length()));
        }

        @Override
        SceneViewPayload view(String key) {
            return angry ? SceneViewPayload.none(key) : new SceneViewPayload(key, List.of(new SceneViewPayload.Mark(SceneViewPayload.GOAL, line.path.getLast(), 4F)), "", List.of(), SceneViewPayload.Bar.OFF);
        }
    }

    // ---- WorldEvents から

    /** 毎 tick: 歩きを進め、STEP ごとに中身を進めて印を見せる。 */
    static void tick(ServerLevel level, WorldEvents.Running r, long now) {
        Field f = r.field;
        if (f == null || f.done) return;
        f.clock = now;
        f.move(level);
        if (now % STEP != 0) return;
        List<ServerPlayer> near = WorldEvents.near(level, r.def, SEE);
        f.step(level, now, near);
        f.show(near);
    }

    // ---- 試験用(world に出さずに、中身だけを動かす)

    public static WorldEvents.Running forTest(ServerLevel level, EventDef d) {
        WorldEvents.Running r = new WorldEvents.Running("test", d, level.getGameTime());
        r.field = create(r);
        r.field.begin(level);
        return r;
    }

    /** n tick 進める(時刻は now から数える)。終わった所で止まり、進めた tick を返す。 */
    public static int runForTest(ServerLevel level, WorldEvents.Running r, long now, int n) {
        for (int i = 0; i < n; i++) {
            if (r.field.done) return i;
            tick(level, r, now + i);
        }
        return n;
    }

    public static void joinForTest(WorldEvents.Running r, ServerPlayer p) {
        r.joined.add(p.getUUID());
    }

    /** 終わりまで通す(片付けと礼)。 */
    public static void finishForTest(ServerLevel level, WorldEvents.Running r) {
        r.announced = true;
        WorldEvents.close(level, r, true);
    }

    public static double scoreForTest(WorldEvents.Running r, @Nullable UUID player) {
        return player == null ? r.field.score() : r.field.shareOf(player);
    }

    public static List<LivingEntity> bodiesForTest(WorldEvents.Running r) {
        return switch (r.field) {
            case Caravan c -> List.copyOf(c.wards);
            case Parade p -> List.copyOf(p.crew);
            default -> List.of();
        };
    }

    /** 木霊の隠れている所・見本と同じ(違う)茸の生えている所。 */
    public static List<BlockPos> hiddenForTest(WorldEvents.Running r, boolean same) {
        return switch (r.field) {
            case FieldFairs.Seek s -> s.all.stream().map(k -> s.places.get(k.at)).toList();
            case FieldFairs.Mushroom m -> m.look.entrySet().stream().filter(e -> e.getValue() == m.want == same).map(e -> m.beds.get(e.getKey())).toList();
            default -> List.of();
        };
    }

    public static boolean doneForTest(WorldEvents.Running r) {
        return r.field.done;
    }

    public static boolean angryForTest(WorldEvents.Running r) {
        return r.field instanceof Parade p && p.angry;
    }

    public static void hitForTest(ServerLevel level, WorldEvents.Running r, ServerPlayer p) {
        onHit(level, r, p);
    }

    public static void addFoeForTest(WorldEvents.Running r, MmmoMob m) {
        r.mobs.add(m.getUUID());
    }

    public static void clearForTest(ServerLevel level, WorldEvents.Running r) {
        r.field.clear(level);
    }

    /** プレイヤーが出来事の敵を打った。 */
    static void onHit(ServerLevel level, WorldEvents.Running r, ServerPlayer p) {
        if (r.field instanceof Parade f) f.rage(level, p);
    }

    /** 今、起こしてよい時か(百鬼夜行は夜だけ)。 */
    static boolean allowed(ServerLevel level, EventDef d) {
        if (!EventDef.PARADE.equals(d.type())) return true;
        long t = level.getDayTime() % WorldEvents.DAY;
        return t >= NIGHT_FROM && t <= NIGHT_TO;
    }
}
