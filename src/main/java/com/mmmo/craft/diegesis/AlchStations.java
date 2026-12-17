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
 * 調合の台を Diegesis(任意)のワールドの中の 3D で遊ぶ(依頼者の指示 2026-12-12「次移そう」→ 調合。料理の台 {@link CookStations} と同じ作り)。
 * 「作る」の後だけ場面へ入る(手元が台を使い直す: client/ui/CookStage。サーバーは調合の回がある人だけ通す)。台(醸造台の形)は場面の間だけ隠す。
 * 点の付け方は今まで通り {@code AlchGame} の入力の記録をサーバーが再生する。Diegesis が入っている時だけ読む。
 */
public final class AlchStations {

    public static final ResourceLocation ID = Mmmo.id("alchemy");
    /** 水盤と小瓶 3 本の中身(見た目だけ。点に関わらない)。 */
    public static final String BREW = "brew";
    public static final List<String> FLASKS = List.of("red", "blue", "yellow");
    public static final List<ResourceLocation> LIQUIDS = List.of(Mmmo.id("alch_red"), Mmmo.id("alch_blue"), Mmmo.id("alch_yellow"));
    public static final int BREW_CAPACITY = 1000, BREW_FILL = 800, FLASK_CAPACITY = 250, FLASK_FILL = 210;

    private AlchStations() {}

    public static void register() {
        StationSchema.Builder schema = StationSchema.builder()
                .tank(BREW, TankSpec.of(BREW_CAPACITY).filledWith(ResourceLocation.withDefaultNamespace("water"), BREW_FILL));
        for (int k = 0; k < FLASKS.size(); k++) schema.tank(FLASKS.get(k), TankSpec.of(FLASK_CAPACITY).filledWith(LIQUIDS.get(k), FLASK_FILL));
        Diegesis.station(ID)
                .blocks(() -> List.of(ModBlocks.ALCHEMY_STATION.get(), ModBlocks.HOME_ALCHEMY_STATION.get()))
                .schema(schema.build())
                .orientation(StationType.Orientation.PLAYER)
                .hidesBlock()
                .openWhen((player, pos, state) -> player instanceof ServerPlayer sp ? Forging.alchemizing(sp) : CookStations.clientWants)
                .register();
    }

    /** 台に場面が付いているか(テスト用)。 */
    public static boolean bound() {
        return Diegesis.stationFor(ModBlocks.ALCHEMY_STATION.get().defaultBlockState()).isPresent()
                && Diegesis.stationFor(ModBlocks.HOME_ALCHEMY_STATION.get().defaultBlockState()).isPresent();
    }
}
