package com.mmmo.party;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 募集の掲示板の中身(サーバー → クライアント)。posts = 今の募集、places = 目的ごとに選べる場所(目的・場所の ID・名前の鍵)。
 * open = 画面を開く(OPEN への返事)。開いていない時の REFRESH の返事では開かない。
 */
public record RecruitStatePayload(boolean open, List<Post> posts, List<Place> places) implements CustomPacketPayload {

    public record Post(UUID owner, String name, int level, String kind, String place, String placeKey, int size) {}

    public record Place(String kind, String id, String key) {}

    public static final int MAX_POSTS = 64, MAX_PLACES = 128;
    public static final Type<RecruitStatePayload> TYPE = new Type<>(Mmmo.id("recruit_state"));

    public static final StreamCodec<FriendlyByteBuf, RecruitStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public RecruitStatePayload decode(FriendlyByteBuf buf) {
            boolean open = buf.readBoolean();
            int n = Math.min(buf.readVarInt(), MAX_POSTS);
            List<Post> posts = new ArrayList<>(n);
            for (int k = 0; k < n; k++) posts.add(new Post(buf.readUUID(), buf.readUtf(64), buf.readVarInt(), buf.readUtf(32), buf.readUtf(64), buf.readUtf(96), buf.readVarInt()));
            int m = Math.min(buf.readVarInt(), MAX_PLACES);
            List<Place> places = new ArrayList<>(m);
            for (int k = 0; k < m; k++) places.add(new Place(buf.readUtf(32), buf.readUtf(64), buf.readUtf(96)));
            return new RecruitStatePayload(open, List.copyOf(posts), List.copyOf(places));
        }

        @Override
        public void encode(FriendlyByteBuf buf, RecruitStatePayload p) {
            buf.writeBoolean(p.open());
            int n = Math.min(p.posts().size(), MAX_POSTS);
            buf.writeVarInt(n);
            for (int k = 0; k < n; k++) {
                Post e = p.posts().get(k);
                buf.writeUUID(e.owner());
                buf.writeUtf(e.name(), 64);
                buf.writeVarInt(e.level());
                buf.writeUtf(e.kind(), 32);
                buf.writeUtf(e.place(), 64);
                buf.writeUtf(e.placeKey(), 96);
                buf.writeVarInt(e.size());
            }
            int m = Math.min(p.places().size(), MAX_PLACES);
            buf.writeVarInt(m);
            for (int k = 0; k < m; k++) {
                Place e = p.places().get(k);
                buf.writeUtf(e.kind(), 32);
                buf.writeUtf(e.id(), 64);
                buf.writeUtf(e.key(), 96);
            }
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
