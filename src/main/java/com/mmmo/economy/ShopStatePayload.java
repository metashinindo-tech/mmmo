package com.mmmo.economy;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 店の今の状態(サーバー → クライアント)。届くと店の画面を開く(開いていれば中身を更新)。値段は全部サーバーが計算して送る。
 *
 * @param shop   店の名前(見出し shop.mmmo.&lt;名前&gt;)
 * @param buys   売り物
 * @param sells  買い取れる持ち物(slot は持ち物の枠の番号)
 * @param repair 持っている装備を全部直す費用(-1 = この店は修理をしない)
 * @param canSell 買い取りをするか
 * @param canEnhance 装備強化をするか
 * @param enhances 強化できる持ち物
 * @param cards   カードの枠が開いている持ち物(強化をする店だけ)
 * @param result  直前の強化の結果(RESULT_NONE・RESULT_SUCCESS・RESULT_FAIL)
 * @param canIdentify 鑑定をするか
 * @param identifies 鑑定できる持ち物(slot は持ち物の枠の番号、price は費用)
 */
public record ShopStatePayload(String shop, List<Buy> buys, List<Sell> sells, long repair, boolean canSell,
                               boolean canEnhance, List<Enhance> enhances, List<CardSlot> cards, int result,
                               boolean canIdentify, List<Sell> identifies) implements CustomPacketPayload {

    /** カードの枠が開いている持ち物 1つ(slot = 持ち物の入れ物の番号、fee = 外す手数料)。 */
    public record CardSlot(int slot, long fee) {}

    public static final int RESULT_NONE = 0, RESULT_SUCCESS = 1, RESULT_FAIL = 2;

    /**
     * 強化できる持ち物 1つ。
     *
     * @param slot   持ち物の入れ物の番号(Inventory.getItem。防具枠を含む)
     * @param rate   次の強化の成功率(0〜1。上限の物は -1)
     * @param stones 使う強化石の数
     * @param cost   費用
     */
    public record Enhance(int slot, float rate, int stones, long cost) {}

    /** @param skill スキルブックの時は覚えるスキル(装備は "")、target = 転移の巻物の行き先("" = 巻物でない) */
    public record Buy(String item, int level, long price, String skill, String target) {}

    public record Sell(int slot, long price) {}

    public static final Type<ShopStatePayload> TYPE = new Type<>(Mmmo.id("shop_state"));

    public static final StreamCodec<FriendlyByteBuf, ShopStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public ShopStatePayload decode(FriendlyByteBuf buf) {
            String shop = buf.readUtf();
            int n = Math.min(buf.readVarInt(), 512);
            List<Buy> buys = new ArrayList<>(n);
            for (int k = 0; k < n; k++) buys.add(new Buy(buf.readUtf(), buf.readVarInt(), buf.readVarLong(), buf.readUtf(), buf.readUtf()));
            int m = Math.min(buf.readVarInt(), 512);
            List<Sell> sells = new ArrayList<>(m);
            for (int k = 0; k < m; k++) sells.add(new Sell(buf.readVarInt(), buf.readVarLong()));
            long repair = buf.readLong();
            boolean canSell = buf.readBoolean();
            boolean canEnhance = buf.readBoolean();
            int e = Math.min(buf.readVarInt(), 64);
            List<Enhance> enhances = new ArrayList<>(e);
            for (int k = 0; k < e; k++) enhances.add(new Enhance(buf.readVarInt(), buf.readFloat(), buf.readVarInt(), buf.readVarLong()));
            int c = Math.min(buf.readVarInt(), 64);
            List<CardSlot> cards = new ArrayList<>(c);
            for (int k = 0; k < c; k++) cards.add(new CardSlot(buf.readVarInt(), buf.readVarLong()));
            int result = buf.readVarInt();
            boolean canIdentify = buf.readBoolean();
            int ids = Math.min(buf.readVarInt(), 512);
            List<Sell> identifies = new ArrayList<>(ids);
            for (int k = 0; k < ids; k++) identifies.add(new Sell(buf.readVarInt(), buf.readVarLong()));
            return new ShopStatePayload(shop, List.copyOf(buys), List.copyOf(sells), repair, canSell, canEnhance, List.copyOf(enhances), List.copyOf(cards), result,
                    canIdentify, List.copyOf(identifies));
        }

        @Override
        public void encode(FriendlyByteBuf buf, ShopStatePayload p) {
            buf.writeUtf(p.shop());
            buf.writeVarInt(p.buys().size());
            for (Buy b : p.buys()) {
                buf.writeUtf(b.item());
                buf.writeVarInt(b.level());
                buf.writeVarLong(b.price());
                buf.writeUtf(b.skill());
                buf.writeUtf(b.target());
            }
            buf.writeVarInt(p.sells().size());
            for (Sell s : p.sells()) {
                buf.writeVarInt(s.slot());
                buf.writeVarLong(s.price());
            }
            buf.writeLong(p.repair());
            buf.writeBoolean(p.canSell());
            buf.writeBoolean(p.canEnhance());
            buf.writeVarInt(p.enhances().size());
            for (Enhance e : p.enhances()) {
                buf.writeVarInt(e.slot());
                buf.writeFloat(e.rate());
                buf.writeVarInt(e.stones());
                buf.writeVarLong(e.cost());
            }
            buf.writeVarInt(p.cards().size());
            for (CardSlot c : p.cards()) {
                buf.writeVarInt(c.slot());
                buf.writeVarLong(c.fee());
            }
            buf.writeVarInt(p.result());
            buf.writeBoolean(p.canIdentify());
            buf.writeVarInt(p.identifies().size());
            for (Sell s : p.identifies()) {
                buf.writeVarInt(s.slot());
                buf.writeVarLong(s.price());
            }
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
