package com.mmmo.mount;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.ToIntFunction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * 馬 1 頭の記録(笛のデータ mmmo:mount。依頼者の決定 2026-11-15: 笛 1 本 = 馬 1 頭)。名前の表示とツールチップに使うので同期する。
 *
 * @param id         馬の印(呼んだ馬と笛を結ぶ)
 * @param name       名前(空なら毛色の名前)
 * @param coat       毛色(MountRules.COATS)
 * @param star       ★(1〜MountRules.MAX_STAR。最大レベルが決まる)
 * @param points     育ちの点(レベルは MountRules.levelOf)
 * @param distance   点に換えていない乗った距離(ブロック)
 * @param brushedDay 最後に毛並みを整えて育った日(ゲーム内の日。1 日 1 回)
 * @param bag        鞍袋(MountRules.BAG_SLOTS 枠)
 * @param feed       餌の枠(MountRules.FEED_SLOTS 枠。1 枠に 1 つ。前から食べる)
 * @param feedStart  今の餌を食べ始めた現実の時刻(ミリ秒。餌が無ければ 0)
 */
public record MountRecord(UUID id, String name, String coat, int star, int points, double distance, long brushedDay,
                          ItemContainerContents bag, ItemContainerContents feed, long feedStart) {

    public static final Codec<MountRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(MountRecord::id),
            Codec.STRING.optionalFieldOf("name", "").forGetter(MountRecord::name),
            Codec.STRING.optionalFieldOf("coat", "bay").forGetter(MountRecord::coat),
            Codec.INT.optionalFieldOf("star", 1).forGetter(MountRecord::star),
            Codec.INT.optionalFieldOf("points", 0).forGetter(MountRecord::points),
            Codec.DOUBLE.optionalFieldOf("distance", 0.0).forGetter(MountRecord::distance),
            Codec.LONG.optionalFieldOf("brushed_day", -1L).forGetter(MountRecord::brushedDay),
            ItemContainerContents.CODEC.optionalFieldOf("bag", ItemContainerContents.EMPTY).forGetter(MountRecord::bag),
            ItemContainerContents.CODEC.optionalFieldOf("feed", ItemContainerContents.EMPTY).forGetter(MountRecord::feed),
            Codec.LONG.optionalFieldOf("feed_start", 0L).forGetter(MountRecord::feedStart)
    ).apply(i, MountRecord::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, MountRecord> STREAM_CODEC = StreamCodec.of((buf, r) -> {
        UUIDUtil.STREAM_CODEC.encode(buf, r.id);
        ByteBufCodecs.STRING_UTF8.encode(buf, r.name);
        ByteBufCodecs.STRING_UTF8.encode(buf, r.coat);
        buf.writeVarInt(r.star);
        buf.writeVarInt(r.points);
        buf.writeDouble(r.distance);
        buf.writeLong(r.brushedDay);
        ItemContainerContents.STREAM_CODEC.encode(buf, r.bag);
        ItemContainerContents.STREAM_CODEC.encode(buf, r.feed);
        buf.writeLong(r.feedStart);
    }, buf -> new MountRecord(UUIDUtil.STREAM_CODEC.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
            buf.readVarInt(), buf.readVarInt(), buf.readDouble(), buf.readLong(), ItemContainerContents.STREAM_CODEC.decode(buf),
            ItemContainerContents.STREAM_CODEC.decode(buf), buf.readLong()));

    /** 新しい馬(★1・Lv1)。 */
    public static MountRecord fresh(String coat) {
        return new MountRecord(UUID.randomUUID(), "", coat, 1, 0, 0, -1, ItemContainerContents.EMPTY, ItemContainerContents.EMPTY, 0);
    }

    public int level() {
        return MountRules.levelOf(points, star);
    }

    public MountRecord withName(String n) {
        return new MountRecord(id, n, coat, star, points, distance, brushedDay, bag, feed, feedStart);
    }

    public MountRecord withStar(int s) {
        return new MountRecord(id, name, coat, MountRules.clampStar(s), points, distance, brushedDay, bag, feed, feedStart);
    }

    public MountRecord withPoints(int p, double d) {
        return new MountRecord(id, name, coat, star, p, d, brushedDay, bag, feed, feedStart);
    }

    public MountRecord withBrushed(long day) {
        return new MountRecord(id, name, coat, star, points, distance, day, bag, feed, feedStart);
    }

    public MountRecord withBag(List<ItemStack> items) {
        return new MountRecord(id, name, coat, star, points, distance, brushedDay, ItemContainerContents.fromItems(items), feed, feedStart);
    }

    public MountRecord withFeed(List<ItemStack> items, long start) {
        return new MountRecord(id, name, coat, star, points, distance, brushedDay, bag, ItemContainerContents.fromItems(items), start);
    }

    /** 合成した子(新しい印・★・点)。 */
    public MountRecord fused(String c, int s, int p) {
        return new MountRecord(UUID.randomUUID(), name, c, s, p, 0, -1, ItemContainerContents.EMPTY, ItemContainerContents.EMPTY, 0);
    }

    public List<ItemStack> bagItems() {
        return items(bag, MountRules.BAG_SLOTS);
    }

    public List<ItemStack> feedItems() {
        return items(feed, MountRules.FEED_SLOTS);
    }

    public boolean bagEmpty() {
        return bag.nonEmptyItems().iterator().hasNext() == false;
    }

    private static List<ItemStack> items(ItemContainerContents c, int n) {
        NonNullList<ItemStack> out = NonNullList.withSize(n, ItemStack.EMPTY);
        c.copyInto(out);
        return new ArrayList<>(out);
    }

    /**
     * 現実の時刻 now まで餌を食べ進めた記録(純関数)。前の枠から 1 つずつ、馬のそのときのレベルの時間(MountRules.feedMillis)で食べ終え、点が入る。
     * 餌の素材のレベルは matLevel で引く。食べ始めていなければ now から食べ始める。
     */
    public MountRecord fedUntil(long now, ToIntFunction<ItemStack> matLevel) {
        List<ItemStack> f = feedItems();
        int p = points;
        long start = feedStart;
        while (true) {
            int head = -1;
            for (int k = 0; k < f.size(); k++) if (!f.get(k).isEmpty()) { head = k; break; }
            if (head < 0) { start = 0; break; }
            if (start <= 0) { start = now; break; }
            long dur = MountRules.feedMillis(MountRules.levelOf(p, star));
            if (now - start < dur) break;
            p += MountRules.feedPoints(matLevel.applyAsInt(f.get(head)));
            f.set(head, ItemStack.EMPTY);
            start += dur;
        }
        if (p == points && start == feedStart) return this;
        return new MountRecord(id, name, coat, star, p, distance, brushedDay, bag, ItemContainerContents.fromItems(f), start);
    }

    /** 今の餌を食べ終えるまでの残り(ミリ秒。餌が無ければ -1)。 */
    public long feedLeft(long now) {
        if (feedStart <= 0) return -1;
        return Math.max(0, feedStart + MountRules.feedMillis(level()) - now);
    }
}
