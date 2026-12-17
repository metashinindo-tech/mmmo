package com.mmmo.mount;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import com.mmmo.world.WorldShape;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * トビンの頼み「逃げた馬」(依頼者の指示 2026-11-15: 終えると馬の笛が買える)。依頼を受けている間に北の草原の SPOT へ近づくと逃げた馬が居て、そばを歩くとついてくる。
 * 貸し馬屋(HOME)まで連れ帰ると目標(lead / runaway_horse)が満ちる。離れすぎると見失い、また SPOT に戻る。馬は保存しない。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class RunawayHorse {

    public static final String QUEST = "runaway_horse";
    /** 逃げた馬の居る所(リーフェの北の草原)、貸し馬屋の放牧場の真ん中。 */
    // 貸し馬屋の戸口の前(最初の町の作り直し 2026-11-18 で、町の南の門の内へ移った。tools/gen_town1.py の stable)
    public static final int SPOT_X = 40, SPOT_Z = 290, HOME_X = 13, HOME_Z = 465;
    /** 見つける距離、連れ帰ったと見なす距離、見失う距離(ブロック)。 */
    public static final double NOTICE = 24, HOME_R = 10, LOSE = 48;
    /** これより離れたら、人のそばへ移る(引っかかった・草を食んだ・人が走った時。飼い慣らした狼と同じ。依頼者の報告 2026-11-16「まだついてこない」)。 */
    public static final double CATCH_UP = 12;
    /** 逃げた馬の毛色。 */
    public static final String COAT = "chestnut";
    private static final int STEP = 20;

    private static final Map<UUID, MountEntity> FOLLOWERS = new HashMap<>();

    private RunawayHorse() {}

    public static boolean active(ServerPlayer p) {
        QuestLog.Entry e = QuestRunner.log(p).quests().get(QUEST);
        return e != null && e.state() == QuestLog.ACTIVE;
    }

    /** ついてきている馬(居なければ null)。 */
    public static MountEntity follower(ServerPlayer p) {
        MountEntity m = FOLLOWERS.get(p.getUUID());
        return m != null && m.isAlive() ? m : null;
    }

    /** 1 回分の見回り(毎秒。テストからも呼ぶ)。 */
    public static void step(ServerPlayer p) {
        MountEntity m = follower(p);
        if (!active(p)) {
            if (m != null) m.discard();
            FOLLOWERS.remove(p.getUUID());
            return;
        }
        if (m == null) {
            if (Math.hypot(p.getX() - SPOT_X, p.getZ() - SPOT_Z) > NOTICE) return;
            m = ModEntityTypes.MOUNT_HORSE.get().create(p.serverLevel());
            if (m == null) return;
            m.moveTo(SPOT_X + 0.5, WorldShape.height(SPOT_X, SPOT_Z) + 1, SPOT_Z + 0.5, p.getRandom().nextFloat() * 360F, 0F);
            m.runaway(p, COAT);
            if (!p.serverLevel().addFreshEntity(m)) return;   // 出せなかった時は次の見回りでもう一度
            FOLLOWERS.put(p.getUUID(), m);
            p.sendSystemMessage(Component.translatable("mmmo.mount.runaway.found"));
            return;
        }
        if (Math.hypot(m.getX() - HOME_X, m.getZ() - HOME_Z) <= HOME_R) {
            m.discard();
            FOLLOWERS.remove(p.getUUID());
            p.sendSystemMessage(Component.translatable("mmmo.mount.runaway.home"));
            QuestRunner.count(p, "lead", QUEST, 1);
            return;
        }
        if (p.level() != m.level() || p.serverLevel().getEntity(m.getUUID()) != m || p.distanceTo(m) > LOSE) {
            m.discard();
            FOLLOWERS.remove(p.getUUID());
            p.sendSystemMessage(Component.translatable("mmmo.mount.runaway.lost"));
            return;
        }
        if (p.distanceTo(m) > CATCH_UP) catchUp(p, m);
    }

    /** 人のそば(2〜3 マス)の、立てる所へ移す。見つからなければそのまま。 */
    static boolean catchUp(ServerPlayer p, MountEntity m) {
        net.minecraft.server.level.ServerLevel level = p.serverLevel();
        for (int i = 0; i < 16; i++) {
            int dx = p.getRandom().nextIntBetweenInclusive(-3, 3), dz = p.getRandom().nextIntBetweenInclusive(-3, 3);
            if (Math.abs(dx) < 2 && Math.abs(dz) < 2) continue;
            int x = net.minecraft.util.Mth.floor(p.getX()) + dx, z = net.minecraft.util.Mth.floor(p.getZ()) + dz;
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            net.minecraft.core.BlockPos below = new net.minecraft.core.BlockPos(x, y - 1, z);
            if (!level.getFluidState(below).isEmpty() || Math.abs(y - p.getY()) > 4) continue;
            if (!level.noCollision(m, m.getBoundingBox().move(x + 0.5 - m.getX(), y - m.getY(), z + 0.5 - m.getZ()))) continue;
            m.moveTo(x + 0.5, y, z + 0.5, m.getYRot(), m.getXRot());
            m.getNavigation().stop();
            return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % STEP == 0) step(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        MountEntity m = FOLLOWERS.remove(event.getEntity().getUUID());
        if (m != null) m.discard();
    }
}
