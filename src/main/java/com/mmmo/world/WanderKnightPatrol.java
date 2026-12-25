package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.WanderKnight;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 荒野の遍歴騎士の巡回(依頼者の決定 2026-11-25: カルム荒野に 1 体だけ居て巡回する)。
 * 騎士はカルムの狩場の中心を順に巡る(ROUTE: 近い順につないだ輪)。人の居ない所では実体を置かず、居る場所だけを覚えて進める(PATROL_SPEED)。
 * 人が NEAR 以内に来たら、その場所に実体を出す。出ている間に狙う相手が居なければ、次の狩場へ歩く。人が FAR より離れたら実体をしまい、場所だけを進める。
 * 倒されると RESPAWN の後、道のどこかにまた現れる。状態はメモリだけ(サーバーを止めると、道の初めから)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class WanderKnightPatrol {

    /** 見回りの間(tick)、実体を出す・しまう距離(ブロック)、巡る速さ(ブロック/秒)、狩場に着いたと見る距離、倒された後にまた現れるまで(tick = 20 分)。 */
    public static final int CHECK_TICKS = 40;
    public static final double NEAR = 56, FAR = 96, PATROL_SPEED = 3.0, ARRIVE = 8;
    public static final int RESPAWN = 24000;
    /** 巡る狩場(カルム荒野の狩場を、近い順につないだ輪)。 */
    public static final List<WorldLayout.Zone> ROUTE = route(WorldLayout.CALM_ZONES);

    @Nullable
    private static UUID alive;
    private static double x = Double.NaN, z;
    private static int next;
    private static long respawnAt;

    private WanderKnightPatrol() {}

    /** 狩場を近い順につないだ輪(純関数。初めの狩場から、まだ通っていない一番近い狩場へ)。 */
    public static List<WorldLayout.Zone> route(List<WorldLayout.Zone> zones) {
        List<WorldLayout.Zone> left = new ArrayList<>(zones), out = new ArrayList<>();
        if (left.isEmpty()) return out;
        WorldLayout.Zone cur = left.remove(0);
        out.add(cur);
        while (!left.isEmpty()) {
            WorldLayout.Zone here = cur, best = left.get(0);
            for (WorldLayout.Zone c : left) if (Math.hypot(c.x() - here.x(), c.z() - here.z()) < Math.hypot(best.x() - here.x(), best.z() - here.z())) best = c;
            left.remove(best);
            out.add(best);
            cur = best;
        }
        return List.copyOf(out);
    }

    /** 実体の無い間の 1 歩(純関数): (x, z) から (tx, tz) へ dist だけ進んだ所。届くなら (tx, tz)。 */
    public static double[] step(double x, double z, double tx, double tz, double dist) {
        double d = Math.hypot(tx - x, tz - z);
        if (d <= dist || d < 1e-6) return new double[] {tx, tz};
        return new double[] {x + (tx - x) / d * dist, z + (tz - z) / d * dist};
    }

    /** 今の場所(実体があればその場所)。まだ現れていなければ null。 */
    @Nullable
    public static Vec3 where(ServerLevel level) {
        WanderKnight k = current(level);
        if (k != null) return k.position();
        return Double.isNaN(x) ? null : new Vec3(x, 0, z);
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % CHECK_TICKS != 0 || ROUTE.isEmpty()) return;
        long now = level.getGameTime();
        if (now < respawnAt) return;
        if (Double.isNaN(x)) {
            // 現れる: 道のどこかの狩場から
            next = level.getRandom().nextInt(ROUTE.size());
            x = ROUTE.get(next).x();
            z = ROUTE.get(next).z();
            next = (next + 1) % ROUTE.size();
        }
        WorldLayout.Zone to = ROUTE.get(next);
        WanderKnight k = current(level);
        if (k != null) {
            x = k.getX();
            z = k.getZ();
            if (Math.hypot(to.x() - x, to.z() - z) <= ARRIVE) next = (next + 1) % ROUTE.size();
            if (k.getTarget() != null && k.getTarget().isAlive()) return;
            if (nearest(level, x, z) > FAR) {
                // 人が離れた: 実体をしまい、場所だけを進める
                alive = null;
                k.discard();
                return;
            }
            // 次の狩場へ歩く(道は 1 度に遠くまで引けないので、その向きの少し先へ)
            double[] s = step(x, z, to.x(), to.z(), 24);
            int sx = (int) Math.floor(s[0]), sz = (int) Math.floor(s[1]);
            int sy = WorldShape.standY(sx, sz);
            if (sy >= 0) k.getNavigation().moveTo(sx + 0.5, sy, sz + 0.5, 1.0);
            return;
        }
        if (alive != null) return;   // 読み込みの外へ出ただけ(onLeave が忘れる)
        if (nearest(level, x, z) <= NEAR) {
            WanderKnight made = spawn(level, x, z);
            if (made != null) alive = made.getUUID();
            return;
        }
        double[] s = step(x, z, to.x(), to.z(), PATROL_SPEED * CHECK_TICKS / 20.0);
        x = s[0];
        z = s[1];
        if (Math.hypot(to.x() - x, to.z() - z) <= ARRIVE) next = (next + 1) % ROUTE.size();
    }

    private static double nearest(ServerLevel level, double x, double z) {
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) if (p.isAlive() && !p.isSpectator()) best = Math.min(best, Math.hypot(p.getX() - x, p.getZ() - z));
        return best;
    }

    @Nullable
    private static WanderKnight current(ServerLevel level) {
        if (alive == null) return null;
        Entity e = level.getEntity(alive);
        return e instanceof WanderKnight k && k.isAlive() ? k : null;
    }

    /** (x, z) の近くの立てる所に出す(読み込まれている所だけ)。 */
    @Nullable
    public static WanderKnight spawn(ServerLevel level, double x, double z) {
        for (int i = 0; i < 12; i++) {
            int bx = (int) Math.floor(x) + (i == 0 ? 0 : level.getRandom().nextInt(13) - 6), bz = (int) Math.floor(z) + (i == 0 ? 0 : level.getRandom().nextInt(13) - 6);
            int y = WorldShape.standY(bx, bz);
            if (y < 0 || !WorldShape.open(bx, y, bz) || !level.hasChunkAt(new BlockPos(bx, y, bz))) continue;
            WanderKnight k = ModEntityTypes.WANDER_KNIGHT.get().create(level);
            if (k == null) return null;
            k.moveTo(bx + 0.5, y, bz + 0.5, level.getRandom().nextFloat() * 360F, 0F);
            k.finalizeSpawn(level, level.getCurrentDifficultyAt(k.blockPosition()), MobSpawnType.EVENT, null);
            k.setPatrol(true);
            if (!level.addFreshEntity(k)) return null;
            return k;
        }
        return null;
    }

    /** 倒した人と近くの仲間の 1 人に 1 本ずつ、良い槍(騎士の Lv、レア以上・未鑑定)。依頼者の決定「倒すと良い槍を落とす」(p4-lancers.md)。 */
    public static void giveSpears(WanderKnight k, ServerPlayer killer) {
        for (ServerPlayer p : com.mmmo.party.Parties.sharing(killer)) {
            com.mmmo.core.balance.GearRarity r = com.mmmo.loot.GearGen.rollRarity(com.mmmo.core.balance.Baseline.data(), p.getRandom());
            if (r.ordinal() < com.mmmo.core.balance.GearRarity.RARE.ordinal()) r = com.mmmo.core.balance.GearRarity.RARE;
            var spear = com.mmmo.loot.Gear.markUnidentified(com.mmmo.loot.GearGen.create(com.mmmo.core.balance.Baseline.data(), com.mmmo.core.registry.ModItems.SPEAR.get(), k.mobLevel(), r, p.getRandom()));
            p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("mmmo.quest.reward_item", spear.getHoverName()));
            com.mmmo.house.Mail.give(p, spear);
        }
    }

    /** 倒された時(WanderKnight.die から)。RESPAWN の後、道のどこかにまた現れる。 */
    public static void onDefeated(ServerLevel level) {
        alive = null;
        x = Double.NaN;
        respawnAt = level.getGameTime() + RESPAWN;
    }

    @SubscribeEvent
    public static void onLeave(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent event) {
        if (alive == null || event.getLevel().isClientSide() || !(event.getEntity() instanceof WanderKnight k) || !k.getUUID().equals(alive)) return;
        alive = null;   // 巡回の騎士は保存しない(WanderKnight.shouldBeSaved)。居た場所から、実体なしで巡回を続ける
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        reset();
    }

    /** テスト用: 覚えている事を消す。 */
    public static void reset() {
        alive = null;
        x = Double.NaN;
        next = 0;
        respawnAt = 0;
    }
}
