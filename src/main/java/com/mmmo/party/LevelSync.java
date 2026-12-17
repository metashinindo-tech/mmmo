package com.mmmo.party;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.RegionDef;
import com.mmmo.world.Regions;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 同行補正(指示書「パーティとクラン」。P2b)。仲間と一緒に居る間だけ、プレイヤーの強さを地域の推奨レベルの幅へ寄せる。
 * 高いレベルは地域の上限へ下げ、低いレベルは下限(目安)まで上げる。経験値・ヴェル・落とし物・装備できるレベルは本人のレベルのまま。
 * 寄せ方: 着けている装備のレベルと、振り分けた点の量を、補正後のレベルで読み替える(loot/Gear.syncedLevel、statScale)。
 * 補正後のレベルはメモリだけ(INTERVAL tick ごとに見直し、変わった時に能力値を付け直す)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class LevelSync {

    /** 見直す間隔(tick)。 */
    public static final int INTERVAL = 20;

    private static final Map<UUID, Integer> LEVEL = new HashMap<>();
    /** 決まったレベルへ揃える間(闘技場の試合。入る経路 = force、解く経路 = release)。同行補正より優先。 */
    private static final Map<UUID, Integer> FORCED = new HashMap<>();

    private LevelSync() {}

    /** 補正後のレベル(純関数)。region が無い(本作の世界の外)か、近くに仲間が居ない時は、本人のレベル。 */
    public static int effective(int level, @Nullable RegionDef region, int nearbyMembers) {
        if (region == null || nearbyMembers < 2) return level;
        return Mth.clamp(level, region.levelMin(), region.levelMax());
    }

    /** 振り分けた点に掛ける倍率(純関数): 補正後のレベルで持てる点 ÷ 本人のレベルで持てる点。 */
    public static double statScale(BaselineData d, int level, int syncLevel) {
        if (syncLevel == level) return 1.0;
        int own = Baseline.statPoints(d, level);
        return own <= 0 ? 1.0 : (double) Baseline.statPoints(d, syncLevel) / own;
    }

    /** 今の補正後のレベル(補正が無ければ本人のレベル)。 */
    public static int levelOf(ServerPlayer p) {
        return LEVEL.getOrDefault(p.getUUID(), Progression.get(p).level());
    }

    /** 補正後のレベルを決め直す。変わったら能力値を付け直して本人へ送る。 */
    public static void update(ServerPlayer p) {
        Integer forced = FORCED.get(p.getUUID());
        if (forced != null) {
            set(p, forced);
            return;
        }
        // デザリアの権能「投資」のレベルの上げ下げを足す(2026-11-20)
        set(p, Math.max(1, Math.min(Baseline.data().levelCap(), effective(Progression.get(p).level(), Regions.at(p), Parties.sharing(p).size()) + com.mmmo.desaria.BreakWishes.levelOffset(p))));
    }

    /** 決まったレベルへ揃える(闘技場)。 */
    public static void force(ServerPlayer p, int level) {
        FORCED.put(p.getUUID(), level);
        set(p, level);
    }

    /** 揃えるのをやめて、ふだんの決め方へ戻す。 */
    public static void release(ServerPlayer p) {
        if (FORCED.remove(p.getUUID()) != null) update(p);
    }

    /** 補正後のレベルを置く(update の中身。テストからも呼ぶ)。 */
    public static void set(ServerPlayer p, int syncLevel) {
        int own = Progression.get(p).level();
        int before = levelOf(p);
        if (syncLevel == own) LEVEL.remove(p.getUUID());
        else LEVEL.put(p.getUUID(), syncLevel);
        if (before == syncLevel) return;
        Progression.applyStats(p, false);
        Progression.sync(p);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % INTERVAL != 0) return;
        for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) update(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LEVEL.remove(event.getEntity().getUUID());
        FORCED.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LEVEL.clear();
        FORCED.clear();
    }
}
