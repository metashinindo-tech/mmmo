package com.mmmo.mob;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.MobRole;
import com.mmmo.party.Downed;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobTraits;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.Raids;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 敵視(依頼者の決定 2026-11-26「ボスと精鋭にも適応して」): ボスと精鋭は、敵視の一番高い人を狙う(叩かれた相手へ勝手に移らない)。
 * 決まりはレイド(world/Raids)と同じ: 敵視 = 与えた傷 + 回復 × HEAL_THREAT。THREAT_EVERY ごとに THREAT_DECAY で薄れ、今の相手の SWITCH 倍を超えた人へ移る。
 * 挑発(Taunt)の間は挑発した人を狙い、その人の敵視を一番上の TAUNT_LEAD 倍まで上げる。
 * 盾役(騎士・守護騎士・聖騎士)は与えた傷を TANK_THREAT 倍に数える(依頼者の決定 2026-11-26。レイドも同じ)。
 * 狙いを自分の決まりで決める敵(MmmoMob.targetsByOwnRules: 仮面の梟)は使わない。
 * 表に人が居ない間(まだ誰も当てていない・全員が離れた)は、今までの狙い方(近くのプレイヤー・叩いた相手)のまま。レイドの戦いの最中のボスは Raids が決める。
 * 状態はメモリだけ(サーバーを止めると消える)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Aggro {

    /** 盾役の敵視の倍率(依頼者の決定 2026-11-26「3 倍」)。 */
    public static final double TANK_THREAT = 3.0;
    /** この敵からこれより離れた人は表から外す(ブロック)。 */
    public static final double DROP_RANGE = 48;

    private static final class Table {
        final Map<UUID, Double> threat = new HashMap<>();
        UUID aggro;
    }

    private static final Map<MmmoMob, Table> TABLES = new WeakHashMap<>();

    private Aggro() {}

    /** 敵視で狙う敵か(ボスと精鋭。レイドの最中のボスは除く)。 */
    public static boolean governs(LivingEntity e) {
        return e instanceof MmmoMob m && m.def().role() != MobRole.MINION && !m.targetsByOwnRules() && !Raids.governs(m);
    }

    /** 盾役か(騎士のまま・守護騎士・聖騎士。双剣は除く)。 */
    public static boolean tank(ServerPlayer p) {
        var prog = Progression.get(p);
        if (!ClassDefs.KNIGHT.equals(prog.classId())) return false;
        String job = prog.job();
        return job.isEmpty() || JobTraits.BASTION.equals(job) || JobTraits.PALADIN.equals(job);
    }

    /** 与えた傷を敵視に数える倍率。 */
    public static double tankFactor(ServerPlayer p) {
        return tank(p) ? TANK_THREAT : 1.0;
    }

    /** その敵の今の敵視(テスト・表示用)。 */
    public static double threatOf(MmmoMob mob, UUID player) {
        Table t = TABLES.get(mob);
        return t == null ? 0 : t.threat.getOrDefault(player, 0.0);
    }

    /** 敵視で決まった今の相手(居なければ null)。 */
    @Nullable
    public static UUID aggroOf(MmmoMob mob) {
        Table t = TABLES.get(mob);
        return t == null ? null : t.aggro;
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0 || !(event.getSource().getEntity() instanceof ServerPlayer p) || !(event.getEntity() instanceof MmmoMob mob) || !governs(mob)) return;
        if (p.isSpectator() || Downed.is(p)) return;
        TABLES.computeIfAbsent(mob, k -> new Table()).threat.merge(p.getUUID(), event.getNewDamage() * tankFactor(p), Double::sum);
    }

    /** 仲間を回復した(skill/SkillEffects の回復から): 回復した人が近くの戦っている敵の敵視に入る。 */
    public static void onHeal(ServerPlayer healer, float amount) {
        if (amount <= 0 || TABLES.isEmpty()) return;
        for (var e : TABLES.entrySet()) {
            MmmoMob mob = e.getKey();
            if (mob.isAlive() && mob.level() == healer.level() && !e.getValue().threat.isEmpty() && mob.distanceToSqr(healer) <= DROP_RANGE * DROP_RANGE)
                e.getValue().threat.merge(healer.getUUID(), amount * Raids.HEAL_THREAT, Double::sum);
        }
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (TABLES.isEmpty() || event.getServer().getTickCount() % Raids.THREAT_EVERY != 0) return;
        double keep = Math.pow(Raids.THREAT_DECAY, Raids.THREAT_EVERY / 20.0);
        for (var e : new ArrayList<>(TABLES.entrySet())) {
            MmmoMob mob = e.getKey();
            if (!mob.isAlive() || mob.isRemoved() || !(mob.level() instanceof ServerLevel level) || !governs(mob)) {
                TABLES.remove(mob);
                continue;
            }
            Table t = e.getValue();
            t.threat.replaceAll((k, v) -> v * keep);
            List<ServerPlayer> ups = new ArrayList<>();
            t.threat.keySet().removeIf(id -> {
                ServerPlayer p = com.mmmo.party.Parties.find(level.getServer(), id);
                boolean ok = p != null && p.level() == level && p.isAlive() && !p.isSpectator() && !Downed.is(p) && p.distanceToSqr(mob) <= DROP_RANGE * DROP_RANGE;
                if (ok) ups.add(p);
                return !ok;
            });
            if (t.threat.isEmpty()) {
                TABLES.remove(mob);
                continue;
            }
            tick(mob, t, ups);
        }
    }

    /** 狙いを決めて渡す(テストからも呼ぶ)。 */
    static void tick(MmmoMob mob, Table t, List<ServerPlayer> ups) {
        ups.sort(Comparator.comparingDouble(p -> p.distanceToSqr(mob)));
        List<UUID> ids = new ArrayList<>();
        for (ServerPlayer p : ups) ids.add(p.getUUID());
        if (Taunt.holder(mob) instanceof ServerPlayer holder && ids.contains(holder.getUUID())) {
            double top = 0;
            for (UUID id : ids) top = Math.max(top, t.threat.getOrDefault(id, 0.0));
            t.threat.merge(holder.getUUID(), top * Raids.TAUNT_LEAD, Math::max);
            t.aggro = holder.getUUID();
            return;      // 狙いは挑発が持つ
        }
        t.aggro = Raids.pickAggro(ids, t.threat, t.aggro);
        for (ServerPlayer p : ups) if (p.getUUID().equals(t.aggro) && mob.getTarget() != p) mob.setTarget(p);
    }

    /** テスト用: 今の表で狙いを見直す(onTick の中と同じ。離れた人を外すのは除く)。 */
    public static void retarget(MmmoMob mob) {
        Table t = TABLES.get(mob);
        if (t == null || !(mob.level() instanceof ServerLevel level)) return;
        List<ServerPlayer> ups = new ArrayList<>();
        for (UUID id : t.threat.keySet()) {
            ServerPlayer p = com.mmmo.party.Parties.find(level.getServer(), id);
            if (p != null) ups.add(p);
        }
        tick(mob, t, ups);
    }

    /** 敵視で狙う敵は、叩かれた相手へ勝手に移らない(挑発の間は挑発が決める)。 */
    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof MmmoMob mob)) return;
        Table t = TABLES.get(mob);
        if (t == null || t.aggro == null || Taunt.holder(mob) != null || !governs(mob)) return;
        LivingEntity next = event.getNewAboutToBeSetTarget();
        if (next != null && next.getUUID().equals(t.aggro)) return;
        LivingEntity cur = mob.getTarget();
        if (cur instanceof ServerPlayer p && p.getUUID().equals(t.aggro) && p.isAlive() && !Downed.is(p)) event.setNewAboutToBeSetTarget(cur);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        TABLES.clear();
    }
}
