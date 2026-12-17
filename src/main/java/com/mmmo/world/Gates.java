package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.party.Parties;
import com.mmmo.quest.QuestRunner;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 関所(指示書「関所: 地域境界の封鎖方式」。P2b は仕組みだけ)。定義は data/mmmo/rpg/gates/(JSON だけが正。P2b は 0 件)。
 * 通れる人 = その章までのメインクエストを自分で全部終えた人と、その人が ESCORT_RANGE ブロック以内に居る同じパーティの仲間。
 * 通れない人が門の範囲に入ると、乗り物ごと手前へ戻す。通過の記録は持たない(依頼の記録から毎回決める)。
 * 連れて通った仲間は、先の地域のメインクエストを受けられない(QuestRunner.canAccept が章で止める)。
 * 「門以外に抜け道が無い」ことは、門を置く P3 の地形と到達性テストで確かめる。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Gates {

    public static final RpgJsonLoader<GateDef> LOADER = new RpgJsonLoader<>("gates", GateDef.CODEC, Map.of());

    /** 通過済みの仲間と一緒に通れる距離(ブロック)。 */
    public static final double ESCORT_RANGE = 8;

    private Gates() {}

    /** 自分の力で通れるか(その章までのメインクエストを全部終えている)。 */
    public static boolean qualified(ServerPlayer p, GateDef gate) {
        return QuestRunner.mainDone(QuestRunner.log(p), gate.chapter());
    }

    /** 通れるか(自分で通れる、または通れる仲間がすぐ近くに居る)。 */
    public static boolean canPass(ServerPlayer p, GateDef gate) {
        if (qualified(p, gate)) return true;
        for (ServerPlayer m : Parties.near(p, ESCORT_RANGE)) if (m != p && qualified(m, gate)) return true;
        return false;
    }

    /** 門の範囲に居て通れない時、乗り物ごと手前へ戻す。戻したら true。創造モードと観戦は止めない。 */
    public static boolean enforce(ServerPlayer p, GateDef gate) {
        if (!gate.contains(p.getBlockX(), p.getBlockZ()) || p.isCreative() || p.isSpectator() || canPass(p, gate)) return false;
        ServerLevel level = p.serverLevel();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gate.backX(), gate.backZ());
        Entity root = p.getRootVehicle();
        root.setDeltaMovement(0, 0, 0);
        root.teleportTo(gate.backX() + 0.5, y, gate.backZ() + 0.5);
        // テスト用のプレイヤーは通信が捨てられ、転送で位置が変わらないので、直接置く
        if (p instanceof net.neoforged.neoforge.common.util.FakePlayer) p.moveTo(gate.backX() + 0.5, y, gate.backZ() + 0.5);
        p.displayClientMessage(Component.translatable("mmmo.gate.blocked"), true);
        return true;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.level().dimension() != ModDimensions.WORLD) return;
        Map<?, GateDef> gates = LOADER.all();
        if (gates.isEmpty()) return;
        for (GateDef gate : gates.values()) if (enforce(p, gate)) return;
    }
}
