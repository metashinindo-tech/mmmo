package com.mmmo.craft.diegesis;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.craft.forge.Forging;
import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.station.StationType;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 細工の台を Diegesis(任意)のワールドの中の 3D で遊ぶ(依頼者の指示 2026-12-12「次へ」→ 細工。料理の台 {@link CookStations} と同じ作り)。
 * 「作る」の後だけ場面へ入る(手元が台を使い直す: client/ui/CookStage。サーバーは細工の回がある人だけ通す)。台は場面の間だけ隠す。
 * 点の付け方は今まで通り {@code JewelGame} の入力の記録をサーバーが再生する。Diegesis が入っている時だけ読む。
 */
public final class JewelStations {

    public static final ResourceLocation ID = Mmmo.id("jeweling");

    private JewelStations() {}

    public static void register() {
        Diegesis.station(ID)
                .blocks(() -> List.of(ModBlocks.JEWEL_STATION.get(), ModBlocks.HOME_JEWEL_STATION.get()))
                .orientation(StationType.Orientation.PLAYER)
                .hidesBlock()
                .openWhen((player, pos, state) -> player instanceof ServerPlayer sp ? Forging.jeweling(sp) : CookStations.clientWants)
                .register();
    }

    /** 台に場面が付いているか(テスト用)。 */
    public static boolean bound() {
        return Diegesis.stationFor(ModBlocks.JEWEL_STATION.get().defaultBlockState()).isPresent()
                && Diegesis.stationFor(ModBlocks.HOME_JEWEL_STATION.get().defaultBlockState()).isPresent();
    }
}
