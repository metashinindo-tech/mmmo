package com.mmmo.craft.diegesis;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.craft.forge.Forging;
import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.state.TankSpec;
import com.pockyl.diegesis.api.station.StationType;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * 料理の台を Diegesis(任意)のワールドの中の 3D で遊ぶ試作(依頼者の承認 2026-12-12「Hands-On の土台 Diegesis で料理を試す」案1)。
 * 台を使うと今まで通り生産盤が開き、「作る」の後だけ場面へ入る(手元が台を使い直す: client/ui/CookStage。サーバーは料理の回がある人だけ通す)。
 * 点の付け方は今まで通り {@code CookGame} の入力の記録をサーバーで再生する。Diegesis が入っている時だけ読む(Mmmo・Forging から)。
 */
public final class CookStations {

    public static final ResourceLocation ID = Mmmo.id("cooking");
    /** 煮込み鍋の汁(場面の pot の tank)。量は見た目だけ(点に関わらない)。 */
    public static final String SOUP = "soup";
    public static final int SOUP_CAPACITY = 1000, SOUP_FILL = 750;

    /** 手元: 料理の回を始めた直後の 1 回の使用だけ場面を開く(client/ui/CookStage が立てて、使用の後に下ろす)。 */
    public static volatile boolean clientWants;

    private CookStations() {}

    public static void register() {
        Diegesis.station(ID)
                .blocks(() -> List.of(ModBlocks.COOKING_STATION.get(), ModBlocks.HOME_COOKING_STATION.get()))
                .schema(StationSchema.builder()
                        .tank(SOUP, TankSpec.of(SOUP_CAPACITY).filledWith(ResourceLocation.withDefaultNamespace("water"), SOUP_FILL))
                        .build())
                .orientation(StationType.Orientation.PLAYER)
                .openWhen((player, pos, state) -> player instanceof ServerPlayer sp ? Forging.cooking(sp) : clientWants)
                .register();
    }

    /** 場面から出す(使っていなければ何もしない)。 */
    public static void close(ServerPlayer p) {
        Diegesis.close(p);
    }

    /** 台に場面が付いているか(テスト用)。 */
    public static boolean bound() {
        return Diegesis.stationFor(ModBlocks.COOKING_STATION.get().defaultBlockState()).isPresent()
                && Diegesis.stationFor(ModBlocks.HOME_COOKING_STATION.get().defaultBlockState()).isPresent();
    }
}
