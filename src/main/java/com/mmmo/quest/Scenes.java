package com.mmmo.quest;

import com.mmmo.Mmmo;
import com.mmmo.guild.EscortEntity;
import com.mmmo.guild.Escorts;
import com.mmmo.mob.MmmoMob;
import com.mmmo.party.Parties;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.WorldShape;
import java.util.ArrayList;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 依頼の場面を進める(依頼者の選択 2026-12-24)。「倒す」だけでない 6 種類:
 * 護衛 = 待っている人に近づくとついて来る。道中 2 か所で待ち伏せ。着けば達成、倒れるか離れすぎるとやり直し。
 * 守り = 輪の中に居る間だけ秒が進み、寄って来る敵が守る相手を狙う。全員倒れると 0 から。
 * 追跡 = 足跡をたどって跡を見つけ、最後の隠れ家の群れを倒す。
 * 調べ物 = 光る所に少し立ち止まる。2 か所目と最後で襲われ、敵が居る間は調べられない。
 * 誘い込み = 敵を罠まで引き寄せる(倒しても数えない)。
 * 時間 = 出る所の輪に入ると始まり、順に通る。間に合わないと出る所から。
 * 荷運び(2026-12-24)= 荷を受け取って着く所まで運ぶ。打たれるたびに荷が 1 つ割れ、全部割れるとやり直し。割らずに着くと礼が増える。
 * 1 つの場面は 1 人が持つ(持ち主)。近くの仲間が同じ依頼を受けていれば、同じ場面を見て、同じだけ進む。出した物は保存しない。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Scenes {

    /** 進める間(tick)・場面を出す距離・消す距離。 */
    public static final int STEP = 5;
    public static final double SHOW = 48, HIDE = 72;
    /** 護衛: 話しかける距離・離れすぎ・引き寄せる距離・待ち伏せの起きる距離・着いたと見なす距離。 */
    public static final double MEET = 4, LOST = 56, CATCH_UP = 22, AMBUSH = 14, ARRIVE = 7;
    /** 守り: 居る輪の半径・波の間(秒)。 */
    public static final double GUARD_R = 14;
    public static final int WAVE = 15, WAVE_MAX = 6;
    /** 追跡: 跡を見つける距離・隠れ家の群れが出る距離。 */
    public static final double FIND = 3.5, DEN = 20;
    /** 調べ物: 立ち止まる距離と長さ(tick)・襲われている間の距離。 */
    public static final double LOOK = 2.8, BUSY = 20;
    public static final int LOOK_TICKS = 30;
    /** 誘い込み: 罠の半径・引き寄せの始まる半径・そばに居る距離・罠を仕掛け直す間(tick)。 */
    public static final double TRAP = 2.8, PULL = 6.5, NEAR_TRAP = 26;
    public static final int RESET = 30;
    /** 時間: 通ったと見なす距離・邪魔の出る番。 */
    public static final double GATE = 4.5;
    private static final Set<Integer> BLOCKED = Set.of(2, 4);
    /** 荷運び: 荷の数・割れてから次に割れるまで(tick)・割らずに着いた時の礼(依頼のヴェルに対する割合)。 */
    public static final int GOODS = 5, CHIP = 30;
    public static final double INTACT = 0.5;
    /** 失敗してから次に始められるまで(tick)。 */
    public static final int COOL = 60;

    /** 場面の物の印(保存から戻った物を消す・プレイヤーに打たせない)。 */
    public static final String TAG = "mmmo_scene", WARD = "mmmo_scene_ward";

    private static final Map<UUID, Map<String, Run>> RUNS = new HashMap<>();
    /** テスト用: どの次元でも進める。 */
    public static boolean anyLevel;

    /** 動いている場面。 */
    static final class Run {
        final UUID owner;
        final String quest;
        final QuestScene s;
        final List<MmmoMob> mobs = new ArrayList<>();
        final List<LivingEntity> wards = new ArrayList<>();
        final List<Entity> props = new ArrayList<>();
        final Set<Integer> sprung = new HashSet<>();
        final Set<UUID> viewers = new HashSet<>();
        boolean started;
        int stage, work;
        long until, readyAt, lastWave = Long.MIN_VALUE;
        SceneViewPayload sent;
        /** 荷運び: 残りの荷・最後に割れた時・担いでいる荷の見た目。 */
        int goods;
        long chipped;
        @Nullable
        Display.BlockDisplay load;

        Run(UUID owner, String quest, QuestScene s) {
            this.owner = owner;
            this.quest = quest;
            this.s = s;
        }

        void clearMobs() {
            for (MmmoMob m : mobs) if (m.isAlive()) m.discard();
            mobs.clear();
        }

        void clear() {
            clearMobs();
            for (LivingEntity w : wards) w.discard();
            wards.clear();
            for (Entity e : props) e.discard();
            props.clear();
            unload();
        }

        void unload() {
            if (load != null) load.discard();
            load = null;
        }

        int alive() {
            mobs.removeIf(m -> !m.isAlive() || m.isRemoved());
            return mobs.size();
        }
    }

    private Scenes() {}

    // ---- 進める

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Map<String, Run> mine = RUNS.get(p.getUUID());
        if (mine != null) for (Run r : mine.values()) if (r.load != null) r.load.setPos(p.getX(), p.getY() + p.getBbHeight() + 0.12, p.getZ());
        if (p.tickCount % STEP == 0) step(p);
    }

    /** 1 人の場面を全部進める(テストからも呼ぶ)。 */
    public static void step(ServerPlayer p) {
        Map<String, Run> mine = RUNS.get(p.getUUID());
        boolean here = p.isAlive() && !p.isSpectator() && (anyLevel || p.level().dimension() == ModDimensions.WORLD);
        Set<String> live = new HashSet<>();
        if (here) for (var en : QuestRunner.log(p).quests().entrySet()) {
            if (en.getValue().state() != QuestLog.ACTIVE) continue;
            QuestDef d = QuestDefs.of(en.getKey());
            int i = d == null ? -1 : QuestScene.objective(d);
            QuestScene s = i < 0 ? null : QuestScene.of(en.getKey());
            if (s == null || QuestRunner.progress(p, d, en.getValue(), i) >= d.objectives().get(i).count()) continue;
            live.add(en.getKey());
            Run r = mine == null ? null : mine.get(en.getKey());
            if (r == null) {
                if (hosted(p, en.getKey()) != null) continue;   // 近くの仲間の場面に加わっている
                r = new Run(p.getUUID(), en.getKey(), s);
                RUNS.computeIfAbsent(p.getUUID(), u -> new HashMap<>()).put(en.getKey(), r);
                mine = RUNS.get(p.getUUID());
            }
        }
        if (mine == null) return;
        for (Run r : List.copyOf(mine.values())) {
            if (!live.contains(r.quest)) {
                drop(p, r);
                continue;
            }
            QuestDef d = QuestDefs.of(r.quest);
            int i = QuestScene.objective(d), have = QuestRunner.progress(p, d, QuestRunner.log(p).quests().get(r.quest), i);
            advance(p, r, d, i, have);
            if (mine.get(r.quest) == r) show(p, r, d, i);
        }
    }

    /** 近くの仲間が持っている、同じ依頼の場面(出ている物だけ)。 */
    @Nullable
    private static Run hosted(ServerPlayer p, String quest) {
        for (ServerPlayer m : Parties.sharing(p)) {
            if (m == p) continue;
            Map<String, Run> theirs = RUNS.get(m.getUUID());
            Run r = theirs == null ? null : theirs.get(quest);
            if (r != null && (r.started || !r.wards.isEmpty() || !r.mobs.isEmpty())) return r;
        }
        return null;
    }

    private static void advance(ServerPlayer p, Run r, QuestDef d, int i, int have) {
        ServerLevel level = p.serverLevel();
        props(level, p, r);
        r.mobs.removeIf(m -> {
            if (!m.isAlive() || m.isRemoved()) return true;
            if (m.distanceTo(p) <= HIDE) return false;
            m.discard();
            return true;
        });
        switch (d.objectives().get(i).type()) {
            case QuestScene.ESCORT -> escort(level, p, r, d, i);
            case QuestScene.GUARD -> guard(level, p, r, d, i, have);
            case QuestScene.TRACK -> track(level, p, r, d, i, have);
            case QuestScene.INSPECT -> inspect(level, p, r, d, i, have);
            case QuestScene.LURE -> lure(level, p, r, d, i, have);
            case QuestScene.RUSH -> rush(level, p, r, d, i, have);
            case QuestScene.HAUL -> haul(level, p, r, d, i);
            default -> {}
        }
    }

    private static void escort(ServerLevel level, ServerPlayer p, Run r, QuestDef d, int i) {
        BlockPos from = r.s.spots().getFirst(), to = r.s.spots().getLast();
        long now = level.getGameTime();
        if (!r.started) {
            if (near(p, from) > HIDE) dropWards(r);
            else if (near(p, from) <= SHOW && now >= r.readyAt) wards(level, p, r, d.level(), from, 1.2F);
            if (r.wards.isEmpty() || near(p, from) > MEET || !(r.wards.getFirst() instanceof EscortEntity e)) return;
            e.follow(p);
            r.started = true;
            r.stage = 0;
            say(p, r, "begin");
            QuestRunner.sync(p);
            return;
        }
        LivingEntity w = r.wards.isEmpty() ? null : r.wards.getFirst();
        if (w == null || !w.isAlive() || w.isRemoved() || w.distanceTo(p) > LOST) {
            fail(p, r, w != null && w.isAlive() && !w.isRemoved() ? "mmmo.scene.escort_lost" : "mmmo.scene.escort_fail");
            return;
        }
        int foes = r.alive();
        aim(r, p);
        if (foes == 0) {
            if (now % 20 < STEP) w.heal(w.getMaxHealth() * 0.05F);
            if (w.distanceTo(p) > CATCH_UP) beside(level, p, w);
        }
        for (int k = 1; k <= 2; k++) if (r.stage < k && near(w, r.s.spots().get(k)) <= AMBUSH) {
            r.stage = k;
            around(level, p, r, d.level(), w.blockPosition(), 11, 16, r.s.pack(), w);
            tell(p, r, Component.translatable("mmmo.scene.ambush"));
        }
        if (near(w, to) > ARRIVE) return;
        if (foes > 0) {
            if (now % 40 < STEP) bar(p, r, Component.translatable("mmmo.scene.clear_first"));
            return;
        }
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, w.getX(), w.getY() + 1, w.getZ(), 14, 0.5, 0.7, 0.5, 0);
        done(p, r, d, i);
    }

    private static void haul(ServerLevel level, ServerPlayer p, Run r, QuestDef d, int i) {
        BlockPos from = r.s.spots().getFirst(), to = r.s.spots().getLast();
        long now = level.getGameTime();
        if (!r.started) {
            if (near(p, from) > FIND || now < r.readyAt) return;
            if (p.isPassenger()) p.stopRiding();
            r.started = true;
            r.stage = 0;
            r.goods = GOODS;
            r.chipped = now;
            load(level, p, r);
            say(p, r, "begin");
            QuestRunner.sync(p);
            return;
        }
        if (r.goods <= 0) {
            fail(p, r, "mmmo.scene.haul_fail");
            return;
        }
        if (p.isPassenger()) {
            p.stopRiding();
            bar(p, r, Component.translatable("mmmo.scene.haul_ride"));
        }
        r.alive();
        aim(r, p);
        for (int k = 1; k <= 2; k++) if (r.stage < k && near(p, r.s.spots().get(k)) <= AMBUSH) {
            r.stage = k;
            around(level, p, r, d.level(), p.blockPosition(), 9, 15, r.s.pack(), p);
            tell(p, r, Component.translatable("mmmo.scene.haul_ambush"));
        }
        if (near(p, to) > ARRIVE) return;
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 1, p.getZ(), 14, 0.5, 0.7, 0.5, 0);
        if (r.goods == GOODS) {
            long extra = Math.round(QuestRunner.rewardVel(d) * INTACT);
            com.mmmo.economy.Money.add(p, extra);
            p.sendSystemMessage(Component.translatable("mmmo.scene.haul_intact", extra));
        }
        done(p, r, d, i);
    }

    /** 担いだ荷(頭の上)。 */
    private static void load(ServerLevel level, ServerPlayer p, Run r) {
        r.unload();
        Display.BlockDisplay e = EntityType.BLOCK_DISPLAY.create(level);
        if (e == null) return;
        var state = goodsBlock(r);
        CompoundTag tag = new CompoundTag(), tr = new CompoundTag();
        tag.put("block_state", NbtUtils.writeBlockState(state));
        float w = 0.55F;
        tr.put("translation", floats(-w / 2, 0, -w / 2));
        tr.put("scale", floats(w, w, w));
        tr.put("left_rotation", floats(0, 0, 0, 1));
        tr.put("right_rotation", floats(0, 0, 0, 1));
        tag.put("transformation", tr);
        tag.putInt("teleport_duration", 2);
        e.load(tag);
        e.moveTo(p.getX(), p.getY() + p.getBbHeight() + 0.12, p.getZ(), 0F, 0F);
        e.addTag(TAG);
        if (level.addFreshEntity(e)) r.load = e;
    }

    private static net.minecraft.world.level.block.state.BlockState goodsBlock(Run r) {
        return BuiltInRegistries.BLOCK.get(r.s.props().isEmpty() ? ResourceLocation.withDefaultNamespace("barrel") : r.s.props().getFirst().block()).defaultBlockState();
    }

    private static net.minecraft.nbt.ListTag floats(float... v) {
        net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag();
        for (float f : v) l.add(net.minecraft.nbt.FloatTag.valueOf(f));
        return l;
    }

    /** 荷を担いだ人が打たれた: 荷が 1 つ割れる。 */
    @SubscribeEvent
    public static void onBearerHurt(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getNewDamage() > 0F) chip(p);
    }

    static void chip(ServerPlayer p) {
        Map<String, Run> mine = RUNS.get(p.getUUID());
        if (mine == null) return;
        long now = p.serverLevel().getGameTime();
        for (Run r : mine.values()) {
            if (r.goods <= 0 || !r.started || now - r.chipped < CHIP) continue;
            r.goods--;
            r.chipped = now;
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.DECORATED_POT_SHATTER, SoundSource.PLAYERS, 1.2F, 0.9F);
            if (r.load != null) p.serverLevel().sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, goodsBlock(r)), p.getX(), p.getY() + 2.1, p.getZ(), 18, 0.25, 0.2, 0.25, 0.1);
            bar(p, r, Component.translatable("mmmo.scene.haul_chip", r.goods));
        }
    }

    private static void guard(ServerLevel level, ServerPlayer p, Run r, QuestDef d, int i, int have) {
        BlockPos c = r.s.spots().getFirst();
        long now = level.getGameTime();
        double at = near(p, c);
        if (at > HIDE) {
            dropWards(r);
            r.clearMobs();
            r.started = false;
            return;
        }
        if (at <= SHOW && now >= r.readyAt && r.wards.isEmpty()) wards(level, p, r, d.level(), c, 1.5F);
        if (r.wards.isEmpty()) return;
        boolean any = false;
        for (LivingEntity w : r.wards) {
            any |= w.isAlive() && !w.isRemoved();
            if (w instanceof Mob m && w.isAlive() && near(w, c) > 5 && m.getNavigation().isDone()) m.getNavigation().moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 1.0);
        }
        if (!any) {
            set(p, r, i, 0);
            fail(p, r, "mmmo.scene.guard_fail");
            return;
        }
        r.alive();
        if (at > GUARD_R) {
            if (r.started && now % 40 < STEP) bar(p, r, Component.translatable("mmmo.scene.guard_back"));
            aim(r, null);
            return;
        }
        if (!r.started) {
            r.started = true;
            r.lastWave = Long.MIN_VALUE;
            say(p, r, "begin");
        }
        aim(r, null);
        int need = d.objectives().get(i).count();
        if ((r.lastWave == Long.MIN_VALUE || now - r.lastWave >= WAVE * 20L) && need - have > 5) {
            r.lastWave = now;
            for (int k = 0; k < r.s.pack() && r.mobs.size() < WAVE_MAX; k++) {
                BlockPos from = r.s.spawns().get(p.getRandom().nextInt(r.s.spawns().size()));
                spawn(level, r, d.level(), from, target(r, from));
            }
        }
        if (++r.work * STEP < 20) return;
        r.work = 0;
        if (have + 1 >= need) done(p, r, d, i);
        else set(p, r, i, have + 1);
    }

    private static void track(ServerLevel level, ServerPlayer p, Run r, QuestDef d, int i, int have) {
        int last = r.s.spots().size() - 1;
        if (have < last) {
            if (near(p, r.s.spots().get(have)) > FIND) return;
            clue(level, p, r, have + 1, r.s.spots().get(have));
            set(p, r, i, have + 1);
            r.started = true;
            return;
        }
        BlockPos den = r.s.spots().get(last);
        if (!r.started || r.stage == 0) {
            r.started = true;
            if (near(p, den) > DEN) return;
            r.stage = 1;
            around(level, p, r, d.level(), den, 0, 5, r.s.pack(), p);
            if (r.mobs.isEmpty()) r.stage = 0;
            else tell(p, r, Component.translatable("mmmo.scene.den"));
            return;
        }
        if (r.alive() > 0) return;
        // 離れて消えた時は、戻った時にもう一度出す
        if (near(p, den) > HIDE * 0.75) {
            r.stage = 0;
            return;
        }
        done(p, r, d, i);
    }

    private static void inspect(ServerLevel level, ServerPlayer p, Run r, QuestDef d, int i, int have) {
        BlockPos at = r.s.spots().get(Math.min(have, r.s.spots().size() - 1));
        int last = r.s.spots().size() - 1;
        if (near(p, at) <= LOOK * 2.5 && (have == 1 || have == last) && r.sprung.add(have)) {
            around(level, p, r, d.level(), at, 7, 12, r.s.pack(), p);
            if (!r.mobs.isEmpty()) tell(p, r, Component.translatable("mmmo.scene.ambush_you"));
        }
        if (near(p, at) > LOOK) {
            r.work = 0;
            return;
        }
        if (r.alive() > 0 && r.mobs.stream().anyMatch(m -> m.distanceTo(p) <= BUSY)) {
            r.work = 0;
            if (level.getGameTime() % 40 < STEP) bar(p, r, Component.translatable("mmmo.scene.busy"));
            return;
        }
        r.started = true;
        r.work += STEP;
        if (r.work < LOOK_TICKS) return;
        r.work = 0;
        clue(level, p, r, have + 1, at);
        if (have + 1 >= d.objectives().get(i).count()) done(p, r, d, i);
        else set(p, r, i, have + 1);
    }

    private static void lure(ServerLevel level, ServerPlayer p, Run r, QuestDef d, int i, int have) {
        BlockPos c = r.s.spots().getFirst();
        long now = level.getGameTime();
        if (near(p, c) > SHOW) return;
        if (!r.started) {
            r.started = true;
            say(p, r, "begin");
        }
        if (r.alive() < r.s.pack() && now >= r.readyAt) {
            r.readyAt = now + 50;
            BlockPos from = r.s.spawns().get(p.getRandom().nextInt(r.s.spawns().size()));
            spawn(level, r, d.level(), from, p);
        }
        Vec3 mid = Vec3.atBottomCenterOf(c);
        // 狩場に元から居る同じ敵も、罠に入れば数える
        for (MmmoMob m : level.getEntitiesOfClass(MmmoMob.class, new AABB(mid, mid).inflate(PULL, 4, PULL), x -> x.isAlive() && r.s.mobs().contains(com.mmmo.mob.Variants.countsAs(x)))) {
            double dist = near(m, c);
            if (dist <= TRAP && now >= r.until && near(p, c) <= NEAR_TRAP) {
                r.until = now + RESET;
                level.sendParticles(ParticleTypes.CLOUD, m.getX(), m.getY() + 0.5, m.getZ(), 18, 0.5, 0.4, 0.5, 0.03);
                level.playSound(null, c, SoundEvents.LEASH_KNOT_PLACE, SoundSource.NEUTRAL, 1.4F, 0.8F);
                m.discard();
                if (have + 1 >= d.objectives().get(i).count()) done(p, r, d, i);
                else set(p, r, i, have + 1);
                return;
            }
            if (dist <= PULL && r.mobs.contains(m)) {   // 罠の匂いに寄る
                Vec3 to = mid.subtract(m.position()).multiply(1, 0, 1).normalize().scale(0.09);
                m.setDeltaMovement(m.getDeltaMovement().add(to));
                m.hurtMarked = true;
            }
        }
        // 離れて撃つ敵も、人について寄って来るように
        if (now % 20 < STEP) for (MmmoMob m : r.mobs) if (m.distanceTo(p) > 4 && m.canAct()) m.getNavigation().moveTo(p, 1.1);
    }

    private static void rush(ServerLevel level, ServerPlayer p, Run r, QuestDef d, int i, int have) {
        long now = level.getGameTime();
        if (!r.started) {
            if (have > 0) set(p, r, i, 0);   // 抜けて戻った時は始めから
            if (now < r.readyAt || near(p, r.s.spots().getFirst()) > FIND) return;
            r.started = true;
            r.until = now + r.s.seconds() * 20L;
            r.sprung.clear();
            say(p, r, "begin");
            level.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1F, 1.2F);
            QuestRunner.sync(p);
            return;
        }
        if (now >= r.until) {
            set(p, r, i, 0);
            fail(p, r, "mmmo.scene.rush_fail");
            return;
        }
        r.alive();
        BlockPos next = r.s.spots().get(have + 1);
        if (BLOCKED.contains(have + 1) && near(p, next) <= AMBUSH + 4 && r.sprung.add(have + 1)) around(level, p, r, d.level(), next, 2, 6, r.s.pack(), p);
        if (near(p, next) > GATE) return;
        level.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1F, 1.2F + 0.12F * have);
        if (have + 1 >= d.objectives().get(i).count()) done(p, r, d, i);
        else set(p, r, i, have + 1);
    }

    // ---- 部品

    private static double near(Entity e, BlockPos at) {
        double dx = e.getX() - at.getX() - 0.5, dz = e.getZ() - at.getZ() - 0.5, dy = Math.max(0, Math.abs(e.getY() - at.getY()) - 6);
        return Math.sqrt(dx * dx + dz * dz + dy * dy);
    }

    /** 守る相手・連れて行く相手を出す。 */
    private static void wards(ServerLevel level, ServerPlayer p, Run r, int lv, BlockPos at, float scale) {
        r.wards.removeIf(Entity::isRemoved);
        if (!r.wards.isEmpty() || !level.isLoaded(at)) return;
        for (int k = 0; k < r.s.wards(); k++) {
            double a = Math.PI * 2 * k / r.s.wards(), off = r.s.wards() == 1 ? 0 : 2;
            Mob e = switch (r.s.who()) {
                case "sheep" -> EntityType.SHEEP.create(level);
                case "goat" -> EntityType.GOAT.create(level);
                case "camel" -> EntityType.CAMEL.create(level);
                default -> EscortEntity.still(level, r.s.who());
            };
            if (e == null) return;
            e.setCustomName(Component.translatable("quest.mmmo." + r.quest + ".who"));
            e.setCustomNameVisible(true);
            var hp = e.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) hp.setBaseValue(Escorts.health(lv) * scale);
            e.setHealth(e.getMaxHealth());
            e.addTag(TAG);
            e.addTag(WARD);
            e.setPersistenceRequired();
            double x = at.getX() + 0.5 + Math.cos(a) * off, z = at.getZ() + 0.5 + Math.sin(a) * off;
            int y = WorldShape.standY((int) Math.floor(x), (int) Math.floor(z));
            e.moveTo(x, y > 0 && Math.abs(y - at.getY()) <= 2 && !anyLevel ? y : at.getY(), z, p.getRandom().nextFloat() * 360F, 0F);
            if (level.addFreshEntity(e)) r.wards.add(e);
        }
    }

    private static void dropWards(Run r) {
        for (LivingEntity w : r.wards) w.discard();
        r.wards.clear();
    }

    /** 敵を 1 体出す。 */
    @Nullable
    private static MmmoMob spawn(ServerLevel level, Run r, int lv, BlockPos at, @Nullable LivingEntity target) {
        ResourceLocation id = r.s.mobs().get(r.mobs.size() % r.s.mobs().size());
        if (!level.isLoaded(at) || !(BuiltInRegistries.ENTITY_TYPE.get(id).create(level) instanceof MmmoMob m)) return null;
        m.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360F, 0F);
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
        m.setMobLevel(lv);
        m.addTag(TAG);
        if (target != null) m.setTarget(target);
        if (!level.addFreshEntity(m)) return null;
        level.sendParticles(ParticleTypes.POOF, m.getX(), m.getY() + 0.5, m.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
        r.mobs.add(m);
        return m;
    }

    /** まわり(near〜far)の、立てて見通しの近い高さの所に n 体。 */
    private static void around(ServerLevel level, ServerPlayer p, Run r, int lv, BlockPos c, double near, double far, int n, LivingEntity target) {
        double a0 = level.random.nextDouble() * Math.PI * 2;
        for (int k = 0; k < n; k++) for (int tries = 0; tries < 24; tries++) {
            double a = a0 + k * 0.7 + tries * 0.9, dist = near + level.random.nextDouble() * (far - near);
            int x = (int) Math.floor(c.getX() + 0.5 + Math.cos(a) * dist), z = (int) Math.floor(c.getZ() + 0.5 + Math.sin(a) * dist);
            int y = anyLevel ? c.getY() : WorldShape.standY(x, z);
            if (!anyLevel && y < 0 || Math.abs(y - c.getY()) > 5) continue;
            if (spawn(level, r, lv, new BlockPos(x, y, z), target) != null) break;
        }
    }

    /** 一番近い、生きている守る相手。 */
    @Nullable
    private static LivingEntity target(Run r, BlockPos from) {
        return r.wards.stream().filter(LivingEntity::isAlive).min(java.util.Comparator.comparingDouble(w -> w.blockPosition().distSqr(from))).orElse(null);
    }

    /** 狙う相手の居ない敵を、守る相手へ向け直す(人に打たれて人を追っている敵はそのまま)。 */
    private static void aim(Run r, @Nullable LivingEntity other) {
        for (MmmoMob m : r.mobs) {
            if (m.getTarget() != null && m.getTarget().isAlive()) continue;
            LivingEntity w = target(r, m.blockPosition());
            m.setTarget(w != null ? w : other);
        }
    }

    /** 引っかかった相手を、人のそばの立てる所へ移す。 */
    private static void beside(ServerLevel level, ServerPlayer p, LivingEntity w) {
        for (int k = 0; k < 16; k++) {
            int x = p.getBlockX() + p.getRandom().nextIntBetweenInclusive(-3, 3), z = p.getBlockZ() + p.getRandom().nextIntBetweenInclusive(-3, 3), y = WorldShape.standY(x, z);
            if (y < 0 || Math.abs(y - p.getY()) > 3) continue;
            w.moveTo(x + 0.5, y, z + 0.5, w.getYRot(), 0F);
            return;
        }
    }

    /** 飾りを出し入れする。 */
    private static void props(ServerLevel level, ServerPlayer p, Run r) {
        if (r.s.props().isEmpty()) return;
        double at = r.s.props().stream().mapToDouble(x -> near(p, x.at())).min().orElse(1.0E9);
        if (!r.props.isEmpty()) {
            if (at > HIDE + 24) {
                for (Entity e : r.props) e.discard();
                r.props.clear();
            }
            return;
        }
        if (at > SHOW + 24) return;
        for (QuestScene.Prop x : r.s.props()) {
            var state = BuiltInRegistries.BLOCK.get(x.block()).defaultBlockState();
            Display.BlockDisplay e = EntityType.BLOCK_DISPLAY.create(level);
            if (e == null || !level.isLoaded(x.at())) continue;
            CompoundTag tag = new CompoundTag();
            tag.put("block_state", NbtUtils.writeBlockState(state));
            e.load(tag);
            // 模型の角が原点なので、向きを変えても真ん中がずれないように戻す
            double a = Math.toRadians(x.yaw()), cos = Math.cos(a), sin = Math.sin(a);
            e.moveTo(x.at().getX() + 0.5 - (0.5 * cos - 0.5 * sin), x.at().getY(), x.at().getZ() + 0.5 - (0.5 * sin + 0.5 * cos), x.yaw(), 0F);
            e.addTag(TAG);
            if (level.addFreshEntity(e)) r.props.add(e);
        }
    }

    // ---- 知らせ・数・終わり

    /** 同じ依頼を受けている、近くの仲間(本人も)。 */
    private static List<ServerPlayer> crew(ServerPlayer p, Run r) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer m : Parties.sharing(p)) if (m == p || m.level() == p.level() && QuestRunner.log(m).state(r.quest) == QuestLog.ACTIVE) out.add(m);
        if (!out.contains(p)) out.add(p);
        return out;
    }

    private static void tell(ServerPlayer p, Run r, Component c) {
        for (ServerPlayer m : crew(p, r)) m.sendSystemMessage(c);
    }

    private static void bar(ServerPlayer p, Run r, Component c) {
        for (ServerPlayer m : crew(p, r)) m.displayClientMessage(c, true);
    }

    /** 依頼ごとの文(quest.mmmo.&lt;依頼&gt;.&lt;鍵&gt;)。 */
    private static void say(ServerPlayer p, Run r, String key) {
        tell(p, r, Component.translatable("quest.mmmo." + r.quest + "." + key));
    }

    private static void clue(ServerLevel level, ServerPlayer p, Run r, int n, BlockPos at) {
        say(p, r, "clue." + n);
        level.sendParticles(ParticleTypes.WAX_ON, at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5, 12, 0.4, 0.4, 0.4, 0);
        level.playSound(null, at, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.2F, 1F);
    }

    private static void set(ServerPlayer p, Run r, int i, int n) {
        for (ServerPlayer m : crew(p, r)) QuestRunner.set(m, r.quest, i, n);
    }

    private static void done(ServerPlayer p, Run r, QuestDef d, int i) {
        List<ServerPlayer> all = crew(p, r);
        r.clearMobs();
        drop(p, r);
        for (ServerPlayer m : all) {
            m.sendSystemMessage(Component.translatable("quest.mmmo." + r.quest + ".done"));
            QuestRunner.set(m, r.quest, i, d.objectives().get(i).count());
        }
    }

    /** 失敗: 出した物を片付けて、少し後に始めの所からやり直せる(依頼は受けたまま)。 */
    private static void fail(ServerPlayer p, Run r, String key) {
        tell(p, r, Component.translatable(key));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 1F, 0.7F);
        r.clearMobs();
        dropWards(r);
        r.started = false;
        r.stage = r.work = 0;
        r.goods = 0;
        r.unload();
        r.sprung.clear();
        r.lastWave = Long.MIN_VALUE;
        r.readyAt = p.serverLevel().getGameTime() + COOL;
        QuestRunner.sync(p);
    }

    private static void drop(ServerPlayer p, Run r) {
        r.clear();
        Map<String, Run> mine = RUNS.get(r.owner);
        if (mine != null) {
            mine.remove(r.quest);
            if (mine.isEmpty()) RUNS.remove(r.owner);
        }
        for (UUID u : r.viewers) if (p.server.getPlayerList().getPlayer(u) instanceof ServerPlayer v) send(v, SceneViewPayload.none(r.quest));
        r.viewers.clear();
    }

    // ---- 見せる

    private static void send(ServerPlayer p, SceneViewPayload v) {
        if (p.connection != null) PacketDistributor.sendToPlayer(p, v);
    }

    private static void show(ServerPlayer p, Run r, QuestDef d, int i) {
        SceneViewPayload v = view(p, r, d, i);
        Set<UUID> now = new HashSet<>();
        for (ServerPlayer m : crew(p, r)) {
            now.add(m.getUUID());
            if (!v.equals(r.sent) || !r.viewers.contains(m.getUUID())) send(m, v);
        }
        for (UUID u : r.viewers) if (!now.contains(u) && p.server.getPlayerList().getPlayer(u) instanceof ServerPlayer old) send(old, SceneViewPayload.none(r.quest));
        r.viewers.clear();
        r.viewers.addAll(now);
        r.sent = v;
    }

    static SceneViewPayload view(ServerPlayer p, Run r, QuestDef d, int i) {
        List<SceneViewPayload.Mark> marks = new ArrayList<>();
        List<BlockPos> trail = List.of();
        int bar = SceneViewPayload.NONE, total = 0;
        float ratio = 0F;
        long until = 0;
        List<BlockPos> at = r.s.spots();
        int have = QuestRunner.progress(p, d, QuestRunner.log(p).quests().get(r.quest), i);
        switch (d.objectives().get(i).type()) {
            case QuestScene.ESCORT -> {
                if (r.started) {
                    marks.add(new SceneViewPayload.Mark(SceneViewPayload.GOAL, at.getLast(), (float) ARRIVE));
                    bar = SceneViewPayload.HEALTH;
                } else marks.add(new SceneViewPayload.Mark(SceneViewPayload.POINT, at.getFirst(), 2F));
            }
            case QuestScene.HAUL -> {
                if (r.started) marks.add(new SceneViewPayload.Mark(SceneViewPayload.GOAL, at.getLast(), (float) ARRIVE));
                else marks.add(new SceneViewPayload.Mark(SceneViewPayload.GATE, at.getFirst(), (float) FIND));
                if (r.started) return new SceneViewPayload(r.quest, marks, r.s.foot(), trail, SceneViewPayload.HEALTH, r.goods / (float) GOODS, 0L, 0);
            }
            case QuestScene.GUARD -> {
                marks.add(new SceneViewPayload.Mark(SceneViewPayload.ZONE, at.getFirst(), (float) GUARD_R));
                if (r.started) bar = SceneViewPayload.HEALTH;
            }
            case QuestScene.TRACK -> {
                if (have < at.size() - 1) marks.add(new SceneViewPayload.Mark(SceneViewPayload.POINT, at.get(have), have == 0 ? 2F : 0F));
                if (have > 0) trail = part(r.s.trail(), at.get(have - 1), at.get(Math.min(have, at.size() - 1)));
            }
            case QuestScene.INSPECT -> {
                marks.add(new SceneViewPayload.Mark(SceneViewPayload.POINT, at.get(Math.min(have, at.size() - 1)), 1.6F));
                if (r.work > 0) {
                    bar = SceneViewPayload.WORK;
                    ratio = Math.min(1F, r.work / (float) LOOK_TICKS);
                }
            }
            case QuestScene.LURE -> marks.add(new SceneViewPayload.Mark(SceneViewPayload.TRAP, at.getFirst(), (float) TRAP));
            case QuestScene.RUSH -> {
                if (!r.started) marks.add(new SceneViewPayload.Mark(SceneViewPayload.GATE, at.getFirst(), (float) FIND));
                else {
                    marks.add(new SceneViewPayload.Mark(have + 2 == at.size() ? SceneViewPayload.GOAL : SceneViewPayload.GATE, at.get(have + 1), (float) GATE));
                    bar = SceneViewPayload.TIME;
                    until = r.until;
                    total = r.s.seconds() * 20;
                }
            }
            default -> {}
        }
        if (bar == SceneViewPayload.HEALTH) {
            float hp = 0F, max = 0F;
            for (LivingEntity w : r.wards) {
                hp += w.isAlive() ? w.getHealth() : 0F;
                max += w.getMaxHealth();
            }
            ratio = max <= 0F ? 0F : Math.round(hp / max * 50F) / 50F;
        }
        return new SceneViewPayload(r.quest, marks, r.s.foot(), trail, bar, ratio, until, total);
    }

    /** 足跡の道のうち、2 つの跡の間。 */
    static List<BlockPos> part(List<BlockPos> trail, BlockPos a, BlockPos b) {
        int i = nearest(trail, a), j = nearest(trail, b);
        return i < 0 || j < 0 ? List.of() : List.copyOf(trail.subList(Math.min(i, j), Math.max(i, j) + 1));
    }

    private static int nearest(List<BlockPos> trail, BlockPos p) {
        int best = -1;
        for (int k = 0; k < trail.size(); k++) if (best < 0 || trail.get(k).distSqr(p) < trail.get(best).distSqr(p)) best = k;
        return best;
    }

    /** 地図と道しるべの行き先(場面の今の所)。場面の無い依頼は null。 */
    @Nullable
    public static BlockPos place(ServerPlayer p, String quest, int have) {
        QuestScene s = QuestScene.of(quest);
        QuestDef d = QuestDefs.of(quest);
        int i = d == null ? -1 : QuestScene.objective(d);
        if (s == null || i < 0) return null;
        Map<String, Run> mine = RUNS.get(p.getUUID());
        Run r = mine != null && mine.get(quest) != null ? mine.get(quest) : hosted(p, quest);
        boolean on = r != null && r.started;
        int last = s.spots().size() - 1;
        return switch (d.objectives().get(i).type()) {
            case QuestScene.ESCORT, QuestScene.HAUL -> on ? s.spots().get(last) : s.spots().getFirst();
            case QuestScene.TRACK -> s.spots().get(Math.clamp(have - 1, 0, last));   // 最後に見つけた跡(先は足跡をたどる)
            case QuestScene.INSPECT -> s.spots().get(Math.min(have, last));
            case QuestScene.RUSH -> on ? s.spots().get(Math.min(have + 1, last)) : s.spots().getFirst();
            default -> s.spots().getFirst();
        };
    }

    // ---- 片付けと守り

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) dropAll(p);
    }

    public static void dropAll(ServerPlayer p) {
        Map<String, Run> mine = RUNS.get(p.getUUID());
        if (mine != null) for (Run r : List.copyOf(mine.values())) drop(p, r);
    }

    @SubscribeEvent
    public static void onStop(ServerStoppingEvent event) {
        for (Map<String, Run> m : RUNS.values()) for (Run r : m.values()) r.clear();
        RUNS.clear();
    }

    /** 落ちた時などに保存に残った物は、読み込まない。 */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getTags().contains(TAG)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (event.getEntity().getTags().contains(WARD) && event.getSource().getEntity() instanceof Player) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (event.getEntity().getTags().contains(WARD)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget().getTags().contains(WARD)) event.setCanceled(true);
    }

    // ---- テスト用

    /** 荷を n 個割る(間を空けたことにして)。 */
    public static void chipForTest(ServerPlayer p, int n) {
        for (int k = 0; k < n; k++) {
            for (Run r : RUNS.getOrDefault(p.getUUID(), Map.of()).values()) r.chipped = p.serverLevel().getGameTime() - CHIP;
            chip(p);
        }
    }

    static Run runOf(ServerPlayer p, String quest) {
        Map<String, Run> mine = RUNS.get(p.getUUID());
        return mine == null ? null : mine.get(quest);
    }

    public static boolean started(ServerPlayer p, String quest) {
        Run r = runOf(p, quest);
        return r != null && r.started;
    }

    public static List<LivingEntity> wardsOf(ServerPlayer p, String quest) {
        Run r = runOf(p, quest);
        return r == null ? List.of() : List.copyOf(r.wards);
    }

    public static List<MmmoMob> mobsOf(ServerPlayer p, String quest) {
        Run r = runOf(p, quest);
        return r == null ? List.of() : List.copyOf(r.mobs);
    }

    @Nullable
    public static SceneViewPayload viewOf(ServerPlayer p, String quest) {
        Run r = runOf(p, quest);
        return r == null ? null : r.sent;
    }
}
