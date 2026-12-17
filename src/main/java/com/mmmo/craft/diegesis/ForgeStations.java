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
 * 鍛冶の台を Diegesis(任意)のワールドの中の 3D で遊ぶ(依頼者の指示 2026-12-12「次へ」→ 鍛冶。料理の台 {@link CookStations} と同じ作り)。
 * 「作る」の後だけ場面へ入る(手元が台を使い直す: client/ui/CookStage。サーバーは鍛冶の回がある人だけ通す)。台(鍛冶台の形)は場面の間だけ隠す。
 * 点の付け方は今まで通り {@code ForgeGame} の入力の記録をサーバーが再生する。Diegesis が入っている時だけ読む。
 */
public final class ForgeStations {

    public static final ResourceLocation ID = Mmmo.id("smithing");
    /** 焼き入れの桶の中身(見た目だけ。点に関わらない)。 */
    public static final ResourceLocation OIL = Mmmo.id("forge_oil");
    public static final int TUB_CAPACITY = 1000, TUB_FILL = 800;

    private ForgeStations() {}

    public static void register() {
        Diegesis.station(ID)
                .blocks(() -> List.of(ModBlocks.SMITH_STATION.get(), ModBlocks.HOME_SMITH_STATION.get()))
                .schema(StationSchema.builder()
                        .tank("water", TankSpec.of(TUB_CAPACITY).filledWith(ResourceLocation.withDefaultNamespace("water"), TUB_FILL))
                        .tank("oil", TankSpec.of(TUB_CAPACITY).filledWith(OIL, TUB_FILL))
                        .build())
                .orientation(StationType.Orientation.PLAYER)
                .hidesBlock()
                .openWhen((player, pos, state) -> player instanceof ServerPlayer sp ? Forging.forging(sp) : CookStations.clientWants)
                .register();
    }

    /** 台に場面が付いているか(テスト用)。 */
    public static boolean bound() {
        return Diegesis.stationFor(ModBlocks.SMITH_STATION.get().defaultBlockState()).isPresent()
                && Diegesis.stationFor(ModBlocks.HOME_SMITH_STATION.get().defaultBlockState()).isPresent();
    }
}
