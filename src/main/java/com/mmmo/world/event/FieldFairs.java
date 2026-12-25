package com.mmmo.world.event;

import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.quest.SceneViewPayload;
import com.mmmo.quest.Scenes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 前半の地域の、倒すだけではない出来事 4 種(依頼者の決定 2026-12-24「1234」の 3)。始まりと終わり・報酬は WorldEvents、進め方は FieldEvents。
 * <ul>
 *   <li>刈り入れ(リーフェ): 野に散った麦束を 2 つまで担ぎ、荷車へ積む。猪が麦束を食べに来る。</li>
 *   <li>早駆け(リーフェ): 光の門を順にくぐる。人ごとに時間を計り、何度でも走れる。馬は基準が速い。</li>
 *   <li>木霊のかくれんぼ(エルダ): 笑い声と葉を頼りに、隠れた木霊を見つける。走って近づくと逃げる。</li>
 *   <li>茸狩り(エルダ): 見本と同じ色・同じ高さの茸だけを採る。違う物を採ると胞子を浴び、数が減る。</li>
 * </ul>
 * 数値は私の判断の初期値。場所(def.path)は歩いて行ける所だけ(GameTest fairPlacesCanBeReached)。
 */
public final class FieldFairs {

    private static final int STEP = FieldEvents.STEP;

    private FieldFairs() {}

    @Nullable
    static FieldEvents.Field create(WorldEvents.Running r) {
        return switch (r.def.type()) {
            case EventDef.HARVEST -> new Harvest(r);
            case EventDef.DASH -> new Dash(r);
            case EventDef.SEEK -> new Seek(r);
            case EventDef.MUSHROOM -> new Mushroom(r);
            default -> null;
        };
    }

    // ---- 共通

    private static Vec3 mid(BlockPos p) {
        return Vec3.atBottomCenterOf(p);
    }

    static double flat(Entity e, BlockPos at) {
        return Math.hypot(e.getX() - at.getX() - 0.5, e.getZ() - at.getZ() - 0.5);
    }

    private static boolean by(ServerPlayer p, BlockPos at, double r) {
        return p.isAlive() && flat(p, at) < r && Math.abs(p.getY() - at.getY()) < 3;
    }

    private static ListTag floats(float... v) {
        ListTag l = new ListTag();
        for (float f : v) l.add(FloatTag.valueOf(f));
        return l;
    }

    /** 物を 1 つ(足元の中心 at からのずれ off、大きさ size、向き yaw)。 */
    @Nullable
    private static Display.BlockDisplay prop(ServerLevel level, BlockState s, Vec3 at, Vec3 off, float w, float h, float d, float yaw, boolean bright) {
        Display.BlockDisplay e = EntityType.BLOCK_DISPLAY.create(level);
        if (e == null) return null;
        CompoundTag tag = new CompoundTag(), tr = new CompoundTag();
        tag.put("block_state", NbtUtils.writeBlockState(s));
        tr.put("translation", floats((float) off.x - w / 2, (float) off.y, (float) off.z - d / 2));
        tr.put("scale", floats(w, h, d));
        tr.put("left_rotation", floats(0, 0, 0, 1));
        tr.put("right_rotation", floats(0, 0, 0, 1));
        tag.put("transformation", tr);
        tag.putInt("teleport_duration", 2);
        if (bright) {
            CompoundTag light = new CompoundTag();
            light.putInt("sky", 15);
            light.putInt("block", 15);
            tag.put("brightness", light);
        }
        e.load(tag);
        e.moveTo(at.x, at.y, at.z, yaw, 0F);
        e.addTag(Scenes.TAG);
        return level.addFreshEntity(e) ? e : null;
    }

    private static void drop(List<Display.BlockDisplay> all) {
        for (Display.BlockDisplay d : all) if (d != null) d.discard();
        all.clear();
    }

    private static void chips(ServerLevel level, Block b, Vec3 p, int n, double spread) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, b.defaultBlockState()), p.x, p.y, p.z, n, spread, spread, spread, 0.1);
    }

    private static void sound(ServerLevel level, BlockPos at, net.minecraft.sounds.SoundEvent s, float vol, float pitch) {
        level.playSound(null, at, s, SoundSource.NEUTRAL, vol, pitch);
    }

    // ---------------------------------------------------------------- 刈り入れ

    /** 担げる数・拾う距離・積む距離・食べられるまで(tick)・猪の来る間(tick)・満点の割合。 */
    public static final int CARRY = 2, EAT = 80, BOARS = 900;
    public static final double PICK_R = 1.7, CART_R = 3.6, EAT_R = 2.2, HARVEST_FULL = 0.8;

    /** path の 1 つ目 = 荷車、残り = 麦束。 */
    static final class Harvest extends FieldEvents.Field {
        final BlockPos cart;
        final List<BlockPos> at;
        final List<List<Display.BlockDisplay>> sheaves = new ArrayList<>();
        final List<Display.BlockDisplay> wagon = new ArrayList<>();
        final Map<UUID, List<Display.BlockDisplay>> load = new HashMap<>();
        final int[] bitten;
        int stored, eaten;
        long started;

        Harvest(WorldEvents.Running r) {
            super(r);
            cart = r.def.path().getFirst();
            at = r.def.path().subList(1, r.def.path().size());
            bitten = new int[at.size()];
        }

        private List<Display.BlockDisplay> sheaf(ServerLevel level, Vec3 p, float yaw) {
            List<Display.BlockDisplay> out = new ArrayList<>();
            BlockState hay = Blocks.HAY_BLOCK.defaultBlockState();
            out.add(prop(level, hay, p, Vec3.ZERO, 0.55F, 0.8F, 0.55F, yaw, false));
            out.add(prop(level, hay, p, new Vec3(0, 0.8, 0), 0.8F, 0.35F, 0.8F, yaw, false));
            return out;
        }

        @Override
        void begin(ServerLevel level) {
            started = level.getGameTime();
            for (BlockPos p : at) sheaves.add(sheaf(level, mid(p), level.random.nextInt(4) * 22F));
            Vec3 c = mid(cart);
            BlockState plank = Blocks.SPRUCE_PLANKS.defaultBlockState(), log = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
            wagon.add(prop(level, plank, c, new Vec3(0, 0.7, 0), 1.8F, 0.15F, 3F, 20F, false));
            for (int s = -1; s <= 1; s += 2) {
                wagon.add(prop(level, plank, c, new Vec3(s * 0.9, 0.8, 0), 0.12F, 0.5F, 3F, 20F, false));
                for (int f = -1; f <= 1; f += 2) wagon.add(prop(level, log.setValue(RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.X), c, new Vec3(s * 1.05, 0, f * 0.95), 0.18F, 0.9F, 0.9F, 20F, false));
            }
            wagon.add(prop(level, log.setValue(RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.Z), c, new Vec3(0, 0.7, 2.3), 0.15F, 0.15F, 1.8F, 20F, false));
        }

        int lying() {
            int n = 0;
            for (List<Display.BlockDisplay> s : sheaves) if (!s.isEmpty()) n++;
            return n;
        }

        /** 担いだ麦束は、背中に付いて動く。 */
        @Override
        void move(ServerLevel level) {
            for (Map.Entry<UUID, List<Display.BlockDisplay>> e : load.entrySet()) {
                ServerPlayer p = com.mmmo.party.Parties.find(level.getServer(), e.getKey());
                if (p == null) continue;
                double a = Math.toRadians(p.yBodyRot), bx = Math.sin(a) * 0.5, bz = -Math.cos(a) * 0.5;
                for (int i = 0; i < e.getValue().size(); i++) {
                    Display.BlockDisplay d = e.getValue().get(i);
                    if (d != null) d.moveTo(p.getX() + bx, p.getY() + 0.75 + (i / 2) * 0.55, p.getZ() + bz, p.yBodyRot, 0F);
                }
            }
        }

        private int carried(UUID u) {
            return load.getOrDefault(u, List.of()).size() / 2;
        }

        @Override
        void step(ServerLevel level, long now, List<ServerPlayer> near) {
            int wave = (int) ((now - started) / BOARS);
            if (wave > r.wave && !r.def.waves().isEmpty() && lying() > 0) {
                r.wave = wave;
                FieldEvents.foes(level, r, r.def.waves().get(Math.min(wave, r.def.waves().size() - 1)), mid(cart), 24, 34, null);
                for (ServerPlayer p : near) p.displayClientMessage(Component.translatable("mmmo.event.harvest.boars"), true);
            }
            load.entrySet().removeIf(e -> {   // 居なくなった人・倒れた人の麦束は、荷車のそばでなく失われる
                ServerPlayer p = com.mmmo.party.Parties.find(level.getServer(), e.getKey());
                if (p != null && p.isAlive() && near.contains(p)) return false;
                eaten += e.getValue().size() / 2;
                drop(e.getValue());
                return true;
            });
            if (now % 40 < STEP) for (int i = 0; i < at.size(); i++) if (!sheaves.get(i).isEmpty()) level.sendParticles(ParticleTypes.WAX_ON, at.get(i).getX() + 0.5, at.get(i).getY() + 1.4, at.get(i).getZ() + 0.5, 3, 0.25, 0.3, 0.25, 0);   // 草に埋もれないように光る
            for (ServerPlayer p : near) {
                int have = carried(p.getUUID());
                if (have > 0 && by(p, cart, CART_R)) {
                    stored += have;
                    r.joined.add(p.getUUID());
                    drop(load.remove(p.getUUID()));
                    for (int i = 0; i < have; i++) {
                        int n = stored - have + i;   // 荷車の上に積む(4 つで 1 段)
                        wagon.add(prop(level, Blocks.HAY_BLOCK.defaultBlockState(), mid(cart), new Vec3(n % 2 * 0.8 - 0.4, 0.85 + n / 6 * 0.42, n / 2 % 3 * 0.9 - 0.9), 0.75F, 0.42F, 0.85F, 20F, false));
                    }
                    sound(level, cart, SoundEvents.GRASS_PLACE, 1.4F, 0.8F);
                    sound(level, cart, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 0.8F + 0.02F * stored);
                    chips(level, Blocks.HAY_BLOCK, mid(cart).add(0, 1.3, 0), 18, 0.5);
                    continue;
                }
                if (have > 0) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, STEP + 5, have - 1, false, false));
                for (int i = 0; i < at.size() && have < CARRY; i++) {
                    if (sheaves.get(i).isEmpty() || !by(p, at.get(i), PICK_R)) continue;
                    drop(sheaves.get(i));
                    load.computeIfAbsent(p.getUUID(), k -> new ArrayList<>()).addAll(sheaf(level, p.position(), p.yBodyRot));
                    r.joined.add(p.getUUID());
                    have++;
                    sound(level, at.get(i), SoundEvents.CROP_BREAK, 1.2F, 0.8F);
                    p.displayClientMessage(Component.translatable("mmmo.event.harvest.carry", have, CARRY), true);
                }
            }
            // 狙う人の居ない猪は、近い麦束へ向かい、食べる
            for (MmmoMob m : FieldEvents.alive(level, r)) {
                if (m.getTarget() != null && m.getTarget().isAlive() && m.distanceTo(m.getTarget()) < 7) continue;
                int to = -1;
                for (int i = 0; i < at.size(); i++) if (!sheaves.get(i).isEmpty() && (to < 0 || flat(m, at.get(i)) < flat(m, at.get(to)))) to = i;
                if (to < 0) continue;
                BlockPos p = at.get(to);
                m.setTarget(null);
                if (flat(m, p) > EAT_R) {
                    if (m.getNavigation().isDone()) m.getNavigation().moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 1.0);
                    continue;
                }
                m.getLookControl().setLookAt(mid(p));
                chips(level, Blocks.HAY_BLOCK, mid(p).add(0, 0.5, 0), 5, 0.3);
                if (now % 20 < STEP) sound(level, p, SoundEvents.GENERIC_EAT, 1F, 0.7F);
                bitten[to] += STEP;
                if (bitten[to] < EAT) continue;
                drop(sheaves.get(to));
                eaten++;
            }
            if (lying() == 0 && load.isEmpty()) done = true;
        }

        @Override
        boolean survivesTimeout() {
            return true;
        }

        @Override
        double score() {
            return Math.min(1, stored / (at.size() * HARVEST_FULL));
        }

        @Override
        void clear(ServerLevel level) {
            sheaves.forEach(FieldFairs::drop);
            load.values().forEach(FieldFairs::drop);
            load.clear();
            drop(wagon);
        }

        @Override
        Component bar(Component title) {
            return Component.translatable("mmmo.event.bar.harvest", title, stored, at.size());
        }

        @Override
        SceneViewPayload view(String key) {
            return new SceneViewPayload(key, List.of(new SceneViewPayload.Mark(SceneViewPayload.GOAL, cart, (float) CART_R)), "", List.of(), SceneViewPayload.Bar.OFF);
        }
    }

    // ---------------------------------------------------------------- 早駆け

    /** 門の広さ・基準の速さ(1 tick のブロック。歩いて走る・馬)・基準の何倍までで満点・7 割・4 割。 */
    public static final double GATE_R = 3.6, ON_FOOT = 0.25, ON_HORSE = 0.40, FAST = 1.0, FAIR = 1.35;
    public static final double SHARE_FAIR = 0.7, SHARE_SLOW = 0.4;

    /** path = 門(1 つ目が始まり、順にくぐって最後が終わり)。 */
    static final class Dash extends FieldEvents.Field {
        static final class Go {
            int next;
            long from;
            boolean mounted;
        }

        final List<BlockPos> gates;
        final List<Display.BlockDisplay> posts = new ArrayList<>();
        final Map<UUID, Go> going = new HashMap<>();
        final Map<UUID, Double> best = new HashMap<>();
        double length;

        Dash(WorldEvents.Running r) {
            super(r);
            gates = r.def.path();
            for (int i = 1; i < gates.size(); i++) length += Math.sqrt(gates.get(i).distSqr(gates.get(i - 1)));
        }

        @Override
        void begin(ServerLevel level) {
            for (int i = 0; i < gates.size(); i++) {
                BlockPos a = gates.get(Math.max(0, i - 1)), b = gates.get(Math.min(gates.size() - 1, i + 1));
                float yaw = (float) Math.toDegrees(Math.atan2(-(b.getX() - a.getX()), b.getZ() - a.getZ()));
                BlockState flag = (i == 0 ? Blocks.LIME_WOOL : i == gates.size() - 1 ? Blocks.RED_WOOL : i % 2 == 0 ? Blocks.YELLOW_WOOL : Blocks.LIGHT_BLUE_WOOL).defaultBlockState();
                for (int s = -1; s <= 1; s += 2) {
                    posts.add(prop(level, Blocks.STRIPPED_OAK_LOG.defaultBlockState(), mid(gates.get(i)), new Vec3(s * GATE_R, 0, 0), 0.18F, 3.2F, 0.18F, yaw, false));
                    posts.add(prop(level, flag, mid(gates.get(i)), new Vec3(s * (GATE_R - 0.65), 2.3, 0), 1.1F, 0.75F, 0.06F, yaw, false));
                }
            }
        }

        /** 満点の時間(tick)。 */
        double par(boolean mounted) {
            return length / (mounted ? ON_HORSE : ON_FOOT);
        }

        static double rate(double ticks, double par) {
            return ticks <= par * FAST ? 1 : ticks <= par * FAIR ? SHARE_FAIR : SHARE_SLOW;
        }

        @Override
        void move(ServerLevel level) {
            for (ServerPlayer p : WorldEvents.near(level, r.def, 40)) pass(level, p, clock);
        }

        void pass(ServerLevel level, ServerPlayer p, long now) {
            Go g = going.get(p.getUUID());
            // 始まりの門は、いつでも走り直せる(2 つ目より先へ進んだ後)
            if ((g == null || g.next != 1) && by(p, gates.getFirst(), GATE_R) && !(g != null && g.next == gates.size() - 1 && gates.getFirst().closerThan(gates.getLast(), GATE_R * 2))) {
                g = new Go();
                going.put(p.getUUID(), g);
                r.joined.add(p.getUUID());
                sound(level, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), 1F, 1F);
                p.displayClientMessage(Component.translatable("mmmo.event.dash.go"), true);
                g.next = 1;
                g.from = now;
                return;
            }
            if (g == null) return;
            if (g.next == 1 && by(p, gates.getFirst(), GATE_R)) g.from = now;   // 門の中に居る間は始まらない
            g.mounted |= p.isPassenger();
            if (!by(p, gates.get(g.next), GATE_R)) return;
            sound(level, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), 1F, 1F + g.next / (float) gates.size());
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 1, p.getZ(), 12, 0.6, 0.6, 0.6, 0);
            if (++g.next < gates.size()) return;
            going.remove(p.getUUID());
            long t = now - g.from;
            double share = rate(t, par(g.mounted));
            best.merge(p.getUUID(), share, Math::max);
            sound(level, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, 1F, 1.2F);
            p.sendSystemMessage(Component.translatable("mmmo.event.dash.time", String.format("%.1f", t / 20.0), (int) Math.round(share * 100), String.format("%.1f", par(g.mounted) * FAST / 20)));
        }

        @Override
        void step(ServerLevel level, long now, List<ServerPlayer> near) {
            going.keySet().removeIf(u -> near.stream().noneMatch(p -> p.getUUID().equals(u)));
        }

        @Override
        boolean survivesTimeout() {
            return true;
        }

        @Override
        double score() {
            return best.values().stream().mapToDouble(d -> d).max().orElse(0);
        }

        @Override
        double shareOf(UUID u) {
            return best.getOrDefault(u, 0.0);
        }

        @Override
        void clear(ServerLevel level) {
            drop(posts);
        }

        @Override
        Component bar(Component title) {
            return Component.translatable("mmmo.event.bar.dash", title, best.size());
        }

        @Override
        SceneViewPayload view(String key) {
            return new SceneViewPayload(key, List.of(new SceneViewPayload.Mark(SceneViewPayload.GATE, gates.getFirst(), (float) GATE_R)), "", List.of(), SceneViewPayload.Bar.OFF);
        }

        @Override
        SceneViewPayload view(String key, ServerPlayer p) {
            Go g = going.get(p.getUUID());
            if (g == null) return view(key);
            List<SceneViewPayload.Mark> marks = new ArrayList<>();
            marks.add(new SceneViewPayload.Mark(g.next == gates.size() - 1 ? SceneViewPayload.GOAL : SceneViewPayload.GATE, gates.get(g.next), (float) GATE_R));
            if (g.next + 1 < gates.size()) marks.add(new SceneViewPayload.Mark(SceneViewPayload.ZONE, gates.get(g.next + 1), (float) GATE_R));
            int par = (int) (par(g.mounted) * FAIR);
            return new SceneViewPayload(key, marks, "", List.of(), new SceneViewPayload.Bar(SceneViewPayload.TIME, 0F, g.from + par, par));
        }
    }

    // ---------------------------------------------------------------- 木霊のかくれんぼ

    /** 一度に隠れる数・見つける数・見つける距離・走ると逃げる距離・声の間(tick)・手がかりの距離。 */
    public static final int HIDE = 5, FINDS = 12, GIGGLE = 70, FLEE_REST = 100;
    public static final double FIND_R = 2.4, FLEE_R = 7.5, HOT = 12, WARM = 24;

    /** path = 隠れ場所。 */
    static final class Seek extends FieldEvents.Field {
        static final class Kodama {
            int at;
            long fled = -FLEE_REST;
            final List<Display.BlockDisplay> body = new ArrayList<>();
        }

        final List<BlockPos> places;
        final List<Kodama> all = new ArrayList<>();
        int found;

        Seek(WorldEvents.Running r) {
            super(r);
            places = r.def.path();
        }

        private int free(RandomSource rand, int from, double away) {
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < places.size(); i++) order.add(i);
            Collections.shuffle(order, new java.util.Random(rand.nextLong()));
            for (int i : order) if (all.stream().noneMatch(k -> k.at == i) && (from < 0 || !places.get(i).closerThan(places.get(from), away))) return i;
            return -1;
        }

        /** 切り株の体に、葉の帽子と黒い目。 */
        private void build(ServerLevel level, Kodama k) {
            drop(k.body);
            Vec3 p = mid(places.get(k.at));
            float yaw = level.random.nextFloat() * 360F;
            k.body.add(prop(level, Blocks.STRIPPED_BIRCH_LOG.defaultBlockState(), p, Vec3.ZERO, 0.34F, 0.42F, 0.34F, yaw, false));
            k.body.add(prop(level, Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(), p, new Vec3(0, 0.4, 0), 0.56F, 0.3F, 0.56F, yaw, false));
            for (int s = -1; s <= 1; s += 2) {
                k.body.add(prop(level, Blocks.BLACK_CONCRETE.defaultBlockState(), p, new Vec3(s * 0.08, 0.2, 0.165), 0.07F, 0.11F, 0.03F, yaw, false));
                k.body.add(prop(level, Blocks.STRIPPED_BIRCH_LOG.defaultBlockState(), p, new Vec3(s * 0.22, 0.1, 0), 0.08F, 0.18F, 0.08F, yaw, false));
            }
        }

        private void leaves(ServerLevel level, BlockPos at, int n) {
            chips(level, Blocks.FLOWERING_AZALEA_LEAVES, mid(at).add(0, 0.5, 0), n, 0.3);
        }

        @Override
        void begin(ServerLevel level) {
            for (int i = 0; i < Math.min(HIDE, places.size()); i++) {
                Kodama k = new Kodama();
                k.at = free(level.random, -1, 0);
                all.add(k);
                build(level, k);
            }
        }

        @Override
        void step(ServerLevel level, long now, List<ServerPlayer> near) {
            for (Kodama k : List.copyOf(all)) {
                BlockPos at = places.get(k.at);
                if ((now + k.at * 17L) % GIGGLE < STEP) {
                    sound(level, at, SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM, 1.1F, 1.7F);
                    level.sendParticles(ParticleTypes.CHERRY_LEAVES, at.getX() + 0.5, at.getY() + 1.4, at.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0);
                }
                ServerPlayer by = null;
                boolean run = false;
                for (ServerPlayer p : near) {
                    if (by(p, at, FIND_R)) by = p;
                    else if (p.isSprinting() && by(p, at, FLEE_R)) run = true;
                }
                if (by != null) {
                    found++;
                    r.joined.add(by.getUUID());
                    leaves(level, at, 30);
                    MobFx.play(level, MobFx.Kind.BURST, mid(at).add(0, 0.5, 0), 1.4, 0xB6E48A);
                    sound(level, at, SoundEvents.ALLAY_ITEM_TAKEN, 1.4F, 1.4F);
                    by.displayClientMessage(Component.translatable("mmmo.event.seek.found", found, FINDS), true);
                    int to = found + all.size() <= FINDS ? free(level.random, k.at, 14) : -1;
                    if (to < 0) {
                        drop(k.body);
                        all.remove(k);
                    } else {
                        k.at = to;
                        k.fled = now;
                        build(level, k);
                    }
                } else if (run && now - k.fled >= FLEE_REST) {
                    int to = free(level.random, k.at, 14);
                    if (to < 0) continue;
                    leaves(level, at, 24);
                    sound(level, at, SoundEvents.ALLAY_HURT, 1.2F, 1.6F);
                    k.at = to;
                    k.fled = now;
                    build(level, k);
                    for (ServerPlayer p : near) if (by(p, at, FLEE_R)) p.displayClientMessage(Component.translatable("mmmo.event.seek.fled"), true);
                }
            }
            if (now % 40 < STEP) for (ServerPlayer p : near) {   // 近さの手がかり
                double d = all.stream().mapToDouble(k -> flat(p, places.get(k.at))).min().orElse(99);
                if (d < WARM) p.displayClientMessage(Component.translatable(d < HOT ? "mmmo.event.seek.hot" : "mmmo.event.seek.warm"), true);
            }
            if (found >= FINDS || all.isEmpty()) done = true;
        }

        @Override
        boolean survivesTimeout() {
            return true;
        }

        @Override
        double score() {
            return Math.min(1, found / (double) FINDS);
        }

        @Override
        void clear(ServerLevel level) {
            for (Kodama k : all) drop(k.body);
            all.clear();
        }

        @Override
        Component bar(Component title) {
            return Component.translatable("mmmo.event.bar.seek", title, found, FINDS);
        }

        @Override
        SceneViewPayload view(String key) {
            return SceneViewPayload.none(key);
        }
    }

    // ---------------------------------------------------------------- 茸狩り

    /** 回の数・1 回の長さ(tick)・1 回に生える数・そのうち見本と同じ数・採る距離・満点の割合・毒の長さ(tick)。 */
    public static final int ROUNDS = 5, ROUND = 480, GROW = 18, SAME = 7, POISON = 80;
    public static final double TAKE_R = 1.3, MUSHROOM_FULL = 0.8;
    private static final Block[] CAPS = {Blocks.RED_MUSHROOM_BLOCK, Blocks.BROWN_MUSHROOM_BLOCK, Blocks.WARPED_WART_BLOCK};
    public static final String[] CAP_NAMES = {"red", "brown", "blue"};

    /** path の 1 つ目 = 見本、残り = 生える所。見た目 look = 傘の色(0〜2)+ 高い(3 を足す)。 */
    static final class Mushroom extends FieldEvents.Field {
        final BlockPos sample;
        final List<BlockPos> beds;
        final List<Display.BlockDisplay> shown = new ArrayList<>();
        final Map<Integer, List<Display.BlockDisplay>> grown = new HashMap<>();
        final Map<Integer, Integer> look = new HashMap<>();
        int round = -1, want, picked;
        long next;

        Mushroom(WorldEvents.Running r) {
            super(r);
            sample = r.def.path().getFirst();
            beds = r.def.path().subList(1, r.def.path().size());
        }

        @Override
        void begin(ServerLevel level) {
            next = level.getGameTime();
        }

        private static List<Display.BlockDisplay> build(ServerLevel level, Vec3 p, int look, float k, float yaw, boolean bright) {
            List<Display.BlockDisplay> out = new ArrayList<>();
            float tall = look >= 3 ? 1.0F : 0.32F;
            out.add(prop(level, Blocks.MUSHROOM_STEM.defaultBlockState(), p, Vec3.ZERO, 0.22F * k, tall * k, 0.22F * k, yaw, bright));
            BlockState cap = CAPS[look % 3].defaultBlockState();
            out.add(prop(level, cap, p, new Vec3(0, tall * k, 0), 0.72F * k, 0.24F * k, 0.72F * k, yaw, bright));
            out.add(prop(level, cap, p, new Vec3(0, (tall + 0.24F) * k, 0), 0.44F * k, 0.14F * k, 0.44F * k, yaw, bright));
            return out;
        }

        private void wipe() {
            grown.values().forEach(FieldFairs::drop);
            grown.clear();
            look.clear();
            drop(shown);
        }

        private Component name() {
            return Component.translatable("mmmo.event.mushroom." + (want >= 3 ? "tall" : "short"), Component.translatable("mmmo.event.mushroom." + CAP_NAMES[want % 3]));
        }

        void sprout(ServerLevel level, List<ServerPlayer> near, long now) {
            wipe();
            round++;
            next = now + ROUND;
            int old = want;
            do want = level.random.nextInt(6); while (round > 0 && want == old);
            List<Integer> at = new ArrayList<>();
            for (int i = 0; i < beds.size(); i++) at.add(i);
            Collections.shuffle(at, new java.util.Random(level.random.nextLong()));
            for (int n = 0; n < Math.min(GROW, at.size()); n++) {
                int l = want;
                // 違う物は、色か高さの片方だけが同じ物から多く選ぶ
                if (n >= SAME) l = n % 3 == 0 ? (want + 3) % 6 : n % 3 == 1 ? want / 3 * 3 + (want + 1) % 3 : want / 3 * 3 + (want + 2) % 3;
                BlockPos p = beds.get(at.get(n));
                look.put(at.get(n), l);
                grown.put(at.get(n), build(level, mid(p), l, 1F, level.random.nextFloat() * 360F, false));
                level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, p.getX() + 0.5, p.getY() + 0.6, p.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0);
            }
            shown.add(prop(level, Blocks.MOSS_BLOCK.defaultBlockState(), mid(sample), Vec3.ZERO, 1.6F, 0.35F, 1.6F, 0F, false));
            shown.addAll(build(level, mid(sample).add(0, 0.35, 0), want, 2.2F, 45F, true));
            sound(level, sample, SoundEvents.NOTE_BLOCK_CHIME.value(), 2.5F, 0.8F + round * 0.1F);
            for (ServerPlayer p : near) p.sendSystemMessage(Component.translatable("mmmo.event.mushroom.round", round + 1, ROUNDS, name()));
        }

        int left() {
            return (int) look.values().stream().filter(l -> l == want).count();
        }

        @Override
        void step(ServerLevel level, long now, List<ServerPlayer> near) {
            if (now >= next || round >= 0 && left() == 0) {
                if (round + 1 >= ROUNDS) {
                    done = true;
                    return;
                }
                sprout(level, near, now);
                return;
            }
            for (ServerPlayer p : near) for (int i : List.copyOf(look.keySet())) {
                BlockPos at = beds.get(i);
                if (!by(p, at, TAKE_R)) continue;
                r.joined.add(p.getUUID());
                int l = look.remove(i);
                drop(grown.remove(i));
                chips(level, CAPS[l % 3], mid(at).add(0, 0.6, 0), 14, 0.25);
                if (l == want) {
                    picked++;
                    sound(level, at, SoundEvents.CAVE_VINES_PICK_BERRIES, 1.4F, 1F);
                    sound(level, at, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5F, 1.2F);
                    p.displayClientMessage(Component.translatable("mmmo.event.mushroom.good", left()), true);
                } else {
                    picked = Math.max(0, picked - 1);
                    MobFx.play(level, MobFx.Kind.SPORES, mid(at), 1.8, 0xA6D86A);
                    sound(level, at, SoundEvents.PUFFER_FISH_BLOW_UP, 1.2F, 0.8F);
                    p.addEffect(new MobEffectInstance(MobEffects.POISON, POISON, 0));
                    p.displayClientMessage(Component.translatable("mmmo.event.mushroom.bad", name()), true);
                }
            }
        }

        @Override
        boolean survivesTimeout() {
            return true;
        }

        @Override
        double score() {
            return Mth.clamp(picked / (ROUNDS * SAME * MUSHROOM_FULL), 0, 1);
        }

        @Override
        void clear(ServerLevel level) {
            wipe();
        }

        @Override
        Component bar(Component title) {
            return round < 0 ? title : Component.translatable("mmmo.event.bar.mushroom", title, name(), picked);
        }

        @Override
        SceneViewPayload view(String key) {
            return new SceneViewPayload(key, List.of(new SceneViewPayload.Mark(SceneViewPayload.ZONE, sample, 1.6F)), "", List.of(), new SceneViewPayload.Bar(SceneViewPayload.TIME, 0F, next, ROUND));
        }
    }
}
