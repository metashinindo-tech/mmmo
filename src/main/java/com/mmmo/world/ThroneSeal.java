package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.mob.MmmoMob;
import com.mmmo.title.Titles;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 灰に沈む玉座の封印(依頼者の決定 2026-11-30: ラスボス「灰に沈む王」は、序章〜第4章の各地域のボスを全部倒した人だけに出る)。
 * 各地域のボス = 地域ごとに 1 体のレイドのボス(world/Raids の SITES。火口の竜は灰都なので除く): リーフェ = 星降りの大角羊、エルダ = 仮面の大梟、
 * カルム = 願いの大器の巨像、グラシエ = 氷晶の飛竜、ノクト = 恨みの鯨。レイドでも、ふだんの戦いでも数える。
 * 倒した記録: そのボスが倒れた時、近く(CREDIT_R)に居た人全員の称号の数え(TitleLog)に {@code lord:<ボス>} を 1 足す(保存の形は変えない)。
 * 封印が解けていない人が玉座の窪地に入ると、残りの数を知らせる(入るたびに 1 回)。玉座の主は、封印の解けた人が居る時だけ出る(Altars.tick)。
 * 解けていない人も、出た王との戦いには加われる(私の判断)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class ThroneSeal {

    /** 各地域のボス(並びは章の順)。 */
    public static final List<String> LORDS = List.of("star_ram", "mask_owl", "vessel_colossus", "frost_wyvern", "grudge_whale");
    /** 倒した記録を付ける距離(ボスから。ブロック)と、知らせを見る間(tick)。 */
    public static final double CREDIT_R = 48;
    public static final int CHECK = 40;
    public static final String PREFIX = "lord:";

    /** 窪地の中で、もう知らせた人(出ると忘れる。メモリだけ)。 */
    private static final Set<UUID> TOLD = new HashSet<>();

    private ThroneSeal() {}

    public static String counter(String boss) {
        return PREFIX + boss;
    }

    /** 倒した地域のボスの数。 */
    public static int defeated(ServerPlayer p) {
        int n = 0;
        for (String b : LORDS) if (Titles.log(p).count(counter(b)) > 0) n++;
        return n;
    }

    /** 封印が解けているか(各地域のボスを全部倒した)。 */
    public static boolean unsealed(ServerPlayer p) {
        return defeated(p) >= LORDS.size();
    }

    /** 倒したボスの記録を付ける(テストからも呼ぶ)。 */
    public static void credit(ServerPlayer p, String boss) {
        Titles.add(p, counter(boss), 1);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof MmmoMob mob) || mob.summoned() || !(mob.level() instanceof ServerLevel sl)) return;
        String id = mob.kindId();
        if (!LORDS.contains(id) && !id.equals(com.mmmo.mob.kinds.SunkenAshKing.ID)) return;
        creditNear(mob, sl.players());
    }

    /** 倒れたボスの近く(CREDIT_R)の人に記録を付ける(テストからも呼ぶ)。 */
    public static void creditNear(MmmoMob mob, List<? extends ServerPlayer> players) {
        for (ServerPlayer p : players)
            if (!p.isSpectator() && p.distanceTo(mob) <= CREDIT_R) credit(p, mob.kindId());
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % CHECK != 0) return;
        EldaAltars.Altar a = EldaAltars.THRONE_PIT;
        for (ServerPlayer p : level.players()) {
            boolean in = !p.isSpectator() && Altars.inArea(a, p.getX(), p.getY(), p.getZ());
            if (!in) {
                TOLD.remove(p.getUUID());
                continue;
            }
            if (unsealed(p) || !TOLD.add(p.getUUID())) continue;
            p.displayClientMessage(Component.translatable("mmmo.throne.sealed", defeated(p), LORDS.size()), true);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        TOLD.clear();
    }
}
