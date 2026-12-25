package com.mmmo.quest;

import com.mmmo.Mmmo;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 依頼の場面の見せ方(サーバー → 本人と近くの仲間。Scenes が変わった時に送る): 地面の印・足跡の道・画面の上の棒。印も棒も無ければ消す。
 *
 * @param foot  足跡の形
 * @param trail 今たどる足跡の道(点の並び)
 * @param gauge 棒: kind = NONE・TIME(残りの時間)・HEALTH(相手の体力)・WORK(調べている)、ratio = 割合(TIME は使わない)、until = TIME の終わりのゲーム時刻、total = その長さ(tick)
 */
public record SceneViewPayload(String quest, List<Mark> marks, String foot, List<BlockPos> trail, Bar gauge) implements CustomPacketPayload {

    public static final int NONE = 0, TIME = 1, HEALTH = 2, WORK = 3;
    /** 印の種類: 輪(居る所)・光る点(調べる・跡)・通る輪(光の柱つき)・罠・着く所(光の柱つき)。 */
    public static final int ZONE = 0, POINT = 1, GATE = 2, TRAP = 3, GOAL = 4;
    /** 満ちる水の面(洞窟の仕掛け。at = 部屋の床の上、radius = 広さ、色は kind の 16 倍の位。深さは棒の残り時間から: cave/Tricks.depth)。 */
    public static final int FLOOD = 5;

    /** 水の面の印なら色、そうでなければ −1。 */
    public static int floodColor(int kind) {
        return (kind & 15) == FLOOD ? kind >> 4 & 0xFFFFFF : -1;
    }

    public record Mark(int kind, BlockPos at, float radius) {
        public static final StreamCodec<FriendlyByteBuf, Mark> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Mark::kind, BlockPos.STREAM_CODEC, Mark::at,
                ByteBufCodecs.FLOAT, Mark::radius, Mark::new);
    }

    /** 画面の上の棒。 */
    public record Bar(int kind, float ratio, long until, int total) {
        public static final Bar OFF = new Bar(NONE, 0F, 0L, 0);
        public static final StreamCodec<FriendlyByteBuf, Bar> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Bar::kind, ByteBufCodecs.FLOAT, Bar::ratio,
                ByteBufCodecs.VAR_LONG, Bar::until, ByteBufCodecs.VAR_INT, Bar::total, Bar::new);
    }

    public SceneViewPayload(String quest, List<Mark> marks, String foot, List<BlockPos> trail, int bar, float ratio, long until, int total) {
        this(quest, marks, foot, trail, new Bar(bar, ratio, until, total));
    }

    public int bar() {
        return gauge.kind();
    }

    public float ratio() {
        return gauge.ratio();
    }

    public long until() {
        return gauge.until();
    }

    public int total() {
        return gauge.total();
    }

    public static final Type<SceneViewPayload> TYPE = new Type<>(Mmmo.id("scene_view"));
    public static final StreamCodec<FriendlyByteBuf, SceneViewPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, SceneViewPayload::quest, Mark.CODEC.apply(ByteBufCodecs.list(16)), SceneViewPayload::marks, ByteBufCodecs.STRING_UTF8, SceneViewPayload::foot,
            BlockPos.STREAM_CODEC.<FriendlyByteBuf>cast().apply(ByteBufCodecs.list(256)), SceneViewPayload::trail, Bar.CODEC, SceneViewPayload::gauge, SceneViewPayload::new);

    public static SceneViewPayload none(String quest) {
        return new SceneViewPayload(quest, List.of(), "", List.of(), Bar.OFF);
    }

    public boolean empty() {
        return marks.isEmpty() && trail.isEmpty() && bar() == NONE;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
