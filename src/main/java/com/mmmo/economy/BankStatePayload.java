package com.mmmo.economy;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 銀行の今の状態(サーバー → クライアント)。届くと銀行の画面(client/ui/BankScreen)を開く(開いていれば中身を更新)。値段は全部サーバーが計算して送る。
 *
 * @param pages     使える倉庫の頁の数(1〜1 + StoragePages.MAX)
 * @param pagePrice 次の頁の値段(-1 = もう買えない)
 * @param matOwned  素材倉庫を買ったか
 * @param matPrice  素材倉庫の値段
 * @param mats      素材倉庫に預けた物
 */
public record BankStatePayload(int pages, long pagePrice, boolean matOwned, long matPrice, List<Mat> mats) implements CustomPacketPayload {

    /**
     * 預けた素材 1 種類。
     *
     * @param item   アイテムの ID
     * @param tier   ★(1〜3)
     * @param count  数
     * @param role   素材の役目(MaterialDef.Role の名前: main・supplement・catalyst)
     * @param effect 効き目("affix:<追加効果の ID>" か "buff:<薬と料理の効き目の ID>"。無ければ "")
     */
    public record Mat(String item, int tier, long count, String role, String effect) {}

    public static final Type<BankStatePayload> TYPE = new Type<>(Mmmo.id("bank_state"));

    public static final StreamCodec<FriendlyByteBuf, BankStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public BankStatePayload decode(FriendlyByteBuf buf) {
            int pages = buf.readVarInt();
            long pagePrice = buf.readVarLong();
            boolean owned = buf.readBoolean();
            long matPrice = buf.readVarLong();
            int n = Math.min(buf.readVarInt(), 4096);
            List<Mat> mats = new ArrayList<>(n);
            for (int k = 0; k < n; k++) mats.add(new Mat(buf.readUtf(), buf.readVarInt(), buf.readVarLong(), buf.readUtf(), buf.readUtf()));
            return new BankStatePayload(pages, pagePrice, owned, matPrice, mats);
        }

        @Override
        public void encode(FriendlyByteBuf buf, BankStatePayload p) {
            buf.writeVarInt(p.pages());
            buf.writeVarLong(p.pagePrice());
            buf.writeBoolean(p.matOwned());
            buf.writeVarLong(p.matPrice());
            buf.writeVarInt(p.mats().size());
            for (Mat m : p.mats()) {
                buf.writeUtf(m.item());
                buf.writeVarInt(m.tier());
                buf.writeVarLong(m.count());
                buf.writeUtf(m.role());
                buf.writeUtf(m.effect());
            }
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
