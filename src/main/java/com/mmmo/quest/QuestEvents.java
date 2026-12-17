package com.mmmo.quest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.world.WorldShape;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 村の限定クエストの仕組み(依頼者の決定 2026-11-15)。
 * - その場で守る(目標 defend): 目標の円の中に居る間、1 秒ごとに数が 1 増える(円の外では止まる)。WAVE_EVERY 秒ごとに、円の外から敵が寄ってくる
 *   (目標の名前ごとの敵。依頼の目安のレベル。円の近くの敵は MAX_ALIVE まで)。霧の鐘の村ナリカネの鐘守の当番。
 *   寄せた敵は、守り終えた時・円から LEASH より離れた時・出て行った時に消す(村に残さない)。
 * - 時間内(TIME_LIMITS の依頼): 受けてから決まった tick の間に終えないと、受ける前に戻る(もう一度受け直す)。半ば沈んだ村オリベの屋根渡りの配達。
 *   締め切りはサーバーの覚え(入り直すと、受け直した時から数え直す)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class QuestEvents {

    public static final int INTERVAL = 20, WAVE_EVERY = 15, MAX_ALIVE = 4, SPAWN_R = 16, LEASH = 30;
    /** 守る目標の名前 → 寄ってくる敵。 */
    static final Map<String, List<Supplier<? extends EntityType<? extends MmmoMob>>>> WAVES = Map.of(
            "narikane_bell", List.of(ModEntityTypes.PEAT_WALKER, ModEntityTypes.LANTERN_HERON));
    /** 時間内に終える依頼 → 受けてからの tick。 */
    public static final Map<String, Integer> TIME_LIMITS = Map.of("oribe_roofs", 1200);

    private static final Map<UUID, Map<String, Long>> DEADLINES = new ConcurrentHashMap<>();
    /** 寄せた敵(プレイヤーごと)。 */
    private static final Map<UUID, List<MmmoMob>> WAVE_MOBS = new ConcurrentHashMap<>();

    private QuestEvents() {}

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % INTERVAL != 0) return;
        defend(p);
        timed(p);
    }

    /** 守る目標を 1 秒ぶん進める。寄ってくる敵を出す。 */
    public static void defend(ServerPlayer p) {
        QuestLog log = QuestRunner.log(p);
        boolean defending = false;
        for (var en : log.quests().entrySet()) {
            if (en.getValue().state() != QuestLog.ACTIVE) continue;
            QuestDef d = QuestDefs.of(en.getKey());
            if (d == null) continue;
            for (int i = 0; i < d.objectives().size(); i++) {
                QuestDef.Objective o = d.objectives().get(i);
                if (!"defend".equals(o.type())) continue;
                double dx = p.getX() - o.x(), dz = p.getZ() - o.z();
                int before = QuestRunner.progress(p, d, en.getValue(), i);
                if (before >= o.count()) continue;
                double far = o.radius() + LEASH;
                if (dx * dx + dz * dz <= far * far) defending = true;
                if (dx * dx + dz * dz > (double) o.radius() * o.radius()) continue;
                if (before % WAVE_EVERY == 0) wave(p, o, d.level());
                QuestRunner.count(p, "defend", o.target(), 1);
                if (before + 1 >= o.count()) defending = false;   // 守り終えた
            }
        }
        if (!defending) dismiss(p);
    }

    /** 寄せた敵を消す。 */
    public static void dismiss(ServerPlayer p) {
        List<MmmoMob> mobs = WAVE_MOBS.remove(p.getUUID());
        if (mobs == null) return;
        for (MmmoMob m : mobs) if (m.isAlive()) m.discard();
    }

    /** 寄せて、まだ生きている敵の数。 */
    public static int waveCount(ServerPlayer p) {
        List<MmmoMob> mobs = WAVE_MOBS.get(p.getUUID());
        return mobs == null ? 0 : (int) mobs.stream().filter(MmmoMob::isAlive).count();
    }

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            dismiss(p);
            DEADLINES.remove(p.getUUID());
        }
    }

    /** 円の外から敵を寄せる(円の近くに MAX_ALIVE より多くは出さない)。 */
    static void wave(ServerPlayer p, QuestDef.Objective o, int level) {
        var types = WAVES.get(o.target());
        if (types == null || !(p.level() instanceof ServerLevel sl)) return;
        AABB box = new AABB(o.x() - SPAWN_R - 8, p.getY() - 16, o.z() - SPAWN_R - 8, o.x() + SPAWN_R + 8, p.getY() + 16, o.z() + SPAWN_R + 8);
        int alive = sl.getEntitiesOfClass(MmmoMob.class, box).size();
        for (int k = 0; k < types.size() && alive < MAX_ALIVE; k++) {
            double a = p.getRandom().nextDouble() * Math.PI * 2;
            int x = (int) Math.floor(o.x() + Math.cos(a) * SPAWN_R), z = (int) Math.floor(o.z() + Math.sin(a) * SPAWN_R);
            int y = WorldShape.standY(x, z);
            if (y < 0 || !(types.get(k).get().create(sl) instanceof MmmoMob mob)) continue;
            mob.moveTo(x + 0.5, y, z + 0.5, p.getRandom().nextFloat() * 360F, 0F);
            mob.finalizeSpawn(sl, sl.getCurrentDifficultyAt(new BlockPos(x, y, z)), MobSpawnType.EVENT, null);
            mob.setMobLevel(level);
            mob.setTarget(p);
            if (sl.addFreshEntity(mob)) {
                alive++;
                WAVE_MOBS.computeIfAbsent(p.getUUID(), u -> new java.util.concurrent.CopyOnWriteArrayList<>()).add(mob);
            }
        }
    }

    /** 時間内の依頼: 受けた時から数え、過ぎたら受ける前に戻す。 */
    public static void timed(ServerPlayer p) {
        Map<String, Long> mine = DEADLINES.computeIfAbsent(p.getUUID(), k -> new ConcurrentHashMap<>());
        long now = p.serverLevel().getGameTime();
        QuestLog log = QuestRunner.log(p);
        for (var lim : TIME_LIMITS.entrySet()) {
            String id = lim.getKey();
            if (log.state(id) != QuestLog.ACTIVE) {
                mine.remove(id);
                continue;
            }
            Long end = mine.get(id);
            if (end == null) {
                mine.put(id, now + lim.getValue());
                p.sendSystemMessage(Component.translatable("mmmo.quest.time_limit", Component.translatable(QuestDef.nameKey(id)), lim.getValue() / 20));
                continue;
            }
            long left = end - now;
            if (left <= 0) {
                expire(p, id);
                mine.remove(id);
            } else if (left / 20 % 10 == 0) {
                p.displayClientMessage(Component.translatable("mmmo.quest.time_left", Component.translatable(QuestDef.nameKey(id)), left / 20), true);
            }
        }
    }

    /** 時間切れ: 受ける前に戻す。 */
    public static void expire(ServerPlayer p, String id) {
        QuestLog log = QuestRunner.log(p);
        Map<String, QuestLog.Entry> m = new HashMap<>(log.quests());
        m.remove(id);
        p.setData(ModAttachments.QUESTS, new QuestLog(log.version(), Map.copyOf(m), log.offered()));
        QuestRunner.sync(p);
        p.sendSystemMessage(Component.translatable("mmmo.quest.time_up", Component.translatable(QuestDef.nameKey(id))));
    }

}
