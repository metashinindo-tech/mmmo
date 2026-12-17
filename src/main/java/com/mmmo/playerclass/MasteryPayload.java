package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 本人の職の極め(状態の頁の表示用。サーバー → 本人)。source が空 = 極めの無い職。
 * flags: SPROUT・RESONANT・LOOSE・ARMOR(鎧装で欠点なし)・MORPH(変身で 100%)。
 */
public record MasteryPayload(String source, String cond, String effect, String drawback, float degree, float bonus, float penalty, int flags) implements CustomPacketPayload {

    public static final int SPROUT = 1, RESONANT = 2, LOOSE = 4, ARMOR = 8, MORPH = 16;
    public static final MasteryPayload EMPTY = new MasteryPayload("", "", "", "", 0F, 0F, 0F, 0);
    public static final Type<MasteryPayload> TYPE = new Type<>(Mmmo.id("mastery"));

    public static final StreamCodec<FriendlyByteBuf, MasteryPayload> CODEC = new StreamCodec<>() {
        @Override
        public MasteryPayload decode(FriendlyByteBuf buf) {
            return new MasteryPayload(buf.readUtf(64), buf.readUtf(64), buf.readUtf(64), buf.readUtf(64), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readVarInt());
        }

        @Override
        public void encode(FriendlyByteBuf buf, MasteryPayload p) {
            buf.writeUtf(p.source(), 64);
            buf.writeUtf(p.cond(), 64);
            buf.writeUtf(p.effect(), 64);
            buf.writeUtf(p.drawback(), 64);
            buf.writeFloat(p.degree());
            buf.writeFloat(p.bonus());
            buf.writeFloat(p.penalty());
            buf.writeVarInt(p.flags());
        }
    };

    public static MasteryPayload of(@Nullable Mastery.View v) {
        if (v == null) return EMPTY;
        int f = (v.sprout() ? SPROUT : 0) | (v.resonant() ? RESONANT : 0) | (v.loose() ? LOOSE : 0)
                | (v.form() == com.mmmo.desaria.Form.ARMOR ? ARMOR : 0) | (v.form() == com.mmmo.desaria.Form.MORPH ? MORPH : 0);
        Mastery.Spec s = v.spec();
        // 表示の丸め(1% 未満の揺れで送り直さない)
        return new MasteryPayload(s.source().id, s.effect().hit ? s.cond().id : "", s.effect().id, s.drawback().id,
                Math.round(v.degree() * 100) / 100F, Math.round(v.bonus() * 1000) / 1000F, Math.round(v.penalty() * 1000) / 1000F, f);
    }

    public boolean has(int flag) {
        return (flags & flag) != 0;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
