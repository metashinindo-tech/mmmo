package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 全体地図に出す、データパック由来の情報(サーバー → 本人。入った時と /reload の時)。
 * クライアントはデータパックを読まないので、地域の推奨レベル・狩場のレベル・施設(NPC の役目と場所)をここで受け取る。
 *
 * @param regions 地域(名前は region.mmmo.<id>)
 * @param pois    地図の印(狩場と施設)
 */
public record MapInfoPayload(List<Region> regions, List<Poi> pois) implements CustomPacketPayload {

    public static final MapInfoPayload EMPTY = new MapInfoPayload(List.of(), List.of());
    /** 印の種類: 狩場。それ以外の種類は NPC の役目(NpcDef.role)。 */
    public static final String ZONE = "zone";

    public record Region(String id, int levelMin, int levelMax) {}

    /** @param levelMin 狩場の敵のレベル(施設は 0) */
    public record Poi(String kind, String id, int x, int z, int levelMin, int levelMax) {}

    public static final Type<MapInfoPayload> TYPE = new Type<>(Mmmo.id("map_info"));

    public static final StreamCodec<FriendlyByteBuf, MapInfoPayload> CODEC = new StreamCodec<>() {
        @Override
        public MapInfoPayload decode(FriendlyByteBuf buf) {
            int n = Math.min(buf.readVarInt(), 64);
            List<Region> regions = new ArrayList<>(n);
            for (int k = 0; k < n; k++) regions.add(new Region(buf.readUtf(), buf.readVarInt(), buf.readVarInt()));
            int m = Math.min(buf.readVarInt(), 1024);
            List<Poi> pois = new ArrayList<>(m);
            for (int k = 0; k < m; k++) pois.add(new Poi(buf.readUtf(), buf.readUtf(), buf.readInt(), buf.readInt(), buf.readVarInt(), buf.readVarInt()));
            return new MapInfoPayload(List.copyOf(regions), List.copyOf(pois));
        }

        @Override
        public void encode(FriendlyByteBuf buf, MapInfoPayload p) {
            buf.writeVarInt(p.regions().size());
            for (Region r : p.regions()) {
                buf.writeUtf(r.id());
                buf.writeVarInt(r.levelMin());
                buf.writeVarInt(r.levelMax());
            }
            buf.writeVarInt(p.pois().size());
            for (Poi poi : p.pois()) {
                buf.writeUtf(poi.kind());
                buf.writeUtf(poi.id());
                buf.writeInt(poi.x());
                buf.writeInt(poi.z());
                buf.writeVarInt(poi.levelMin());
                buf.writeVarInt(poi.levelMax());
            }
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
