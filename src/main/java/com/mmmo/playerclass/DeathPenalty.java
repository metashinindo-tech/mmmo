package com.mmmo.playerclass;

import com.mmmo.economy.Money;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldLayout;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * 死んだ時の罰(依頼者の決定 2026-11-13: Wynncraft に合わせる)。所持金の 1 割を失う(経験値は失わない: 依頼者の指示 2026-11-17。基準表の death_exp_loss = 0)。未鑑定の装備の一部を落とす(DeathDrops。依頼者の決定 2026-11-28。魂の点は廃止。素材の半分を落とすのは 2026-11-15 にやめた)。
 * 復活は、訪れた中で一番近い大都市か最初の町(最初の町はいつでも)。衰弱と耐久の減りは無い。
 */
public final class DeathPenalty {
    /** 失う所持金の割合。 */
    public static final double MONEY_LOSS = 0.1;

    private DeathPenalty() {}

    /** 失う所持金(切り捨て)。 */
    public static long moneyLoss(long vel) {
        return (long) Math.floor(Math.max(0L, vel) * MONEY_LOSS);
    }

    /** 所持金を減らす。減った量を返す。 */
    public static long takeMoney(ServerPlayer p) {
        long lost = Math.round(moneyLoss(Money.get(p)) * com.mmmo.party.Clans.deathVelScale(p));   // クランの特典 Lv8(2026-11-23)
        if (lost > 0) Money.set(p, Money.get(p) - lost);
        return lost;
    }

    /** 死んだ時の罰を掛ける(所持金と復活の場所。経験値は Progression.applyDeathPenalty、未鑑定の装備は DeathDrops)。 */
    public static void apply(ServerPlayer p, long[] lostMoney) {
        if (ModDimensions.isRuins(p.level())) {   // 変遷する遺跡: 所持金は減らず、袋の中身が半分になる(2026-12-24)
            lostMoney[0] = 0;
            com.mmmo.world.ruins.Ruins.fell(p);
            return;
        }
        lostMoney[0] = takeMoney(p);
        if (p.level().dimension() == ModDimensions.WORLD) setRespawn(p);
        else if (ModDimensions.isMemory(p.level())) com.mmmo.world.Memory.onDeath(p);   // 燃える前の都: 鐘の所で目を覚ます(2026-12-24)
    }

    /** 復活の場所に選べる転移地点(最初の町と大都市)。 */
    public static boolean canRespawnAt(String id) {
        if (WorldLayout.TOWN.id().equals(id)) return true;
        for (WorldLayout.City c : WorldLayout.CITIES) if (c.id().equals(id)) return true;
        return false;
    }

    /** (x, z) から一番近い、訪れた大都市か最初の町。最初の町は訪れていなくても選べる。 */
    @Nullable
    public static TravelPoints.Point respawnPoint(double x, double z, Predicate<String> visited) {
        TravelPoints.Point best = null;
        double bestD = Double.MAX_VALUE;
        for (TravelPoints.Point pt : TravelPoints.ALL) {
            if (!canRespawnAt(pt.id())) continue;
            if (!WorldLayout.TOWN.id().equals(pt.id()) && !visited.test(pt.id())) continue;
            double d = pt.dist(x, z);
            if (d < bestD) {
                best = pt;
                bestD = d;
            }
        }
        return best;
    }

    /** 復活する足元(転移で着く場所と同じ、ロードストーンの南隣)。 */
    public static BlockPos standPos(TravelPoints.Point pt) {
        return new BlockPos(pt.x(), pt.y(), pt.z() + 1);
    }

    private static void setRespawn(ServerPlayer p) {
        // 宿屋で休んだら、その宿で復活する(依頼者の指示 2026-11-15)
        BlockPos inn = com.mmmo.economy.Inn.respawnPos(p);
        if (inn != null) {
            p.setRespawnPosition(ModDimensions.WORLD, inn, com.mmmo.economy.Inn.respawnYaw(p), true, false);
            return;
        }
        var log = com.mmmo.world.Travel.log(p);
        TravelPoints.Point pt = respawnPoint(p.getX(), p.getZ(), log::has);
        // クランの砦の方が近ければ、砦の中庭で復活する(2026-11-23)
        BlockPos fort = com.mmmo.world.Sieges.respawnHome(p);
        if (fort != null && (pt == null || Math.hypot(fort.getX() - p.getX(), fort.getZ() - p.getZ()) < pt.dist(p.getX(), p.getZ()))) {
            p.setRespawnPosition(ModDimensions.WORLD, fort, 180F, true, false);
            return;
        }
        if (pt != null) p.setRespawnPosition(ModDimensions.WORLD, standPos(pt), 180F, true, false);
    }
}
