package com.mmmo.world;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 砦と攻城戦の状態(サーバー → 本人。攻城戦)。入った時・見つけた時・持ち主や攻城戦が変わった時と、砦の画面を開く時に送る。
 *
 * @param open    砦の画面を開くか(砦のボタンの返事)
 * @param home    自分のクランの砦(無ければ "")
 * @param staff   攻城戦を申し込める(クランのリーダーか副リーダー)
 * @param forts   見つけた砦と自分のクランの砦
 * @param hires   雇える傭兵(倒した事のある敵。レベルの低い順。world/SiegeUnits。2026-12-09)
 */
public record FortStatePayload(boolean open, String home, boolean staff, List<Entry> forts, List<Hire> hires) implements CustomPacketPayload {

    /** 雇える傭兵 1 種(敵の名前・レベル・値段・攻城戦での役割 = world/SiegeRoles.Role の id)。 */
    public record Hire(String mob, int level, long price, String role) {}

    /**
     * @param owner     持ち主のクランの名前(無ければ "")
     * @param protectMs 取り返されない期間の残り(ミリ秒)
     * @param state     IDLE / SIEGE(攻城戦の最中)/ DEFENSE(防衛戦の最中。2026-11-25)
     * @param attacker  攻城戦の最中なら攻めているクランの名前
     */
    public record Entry(String id, String owner, int shape, int color, long protectMs, int state, String attacker) {}

    public static final int IDLE = 0, SIEGE = 1, DEFENSE = 2;
    public static final int MAX_FORTS = 32, MAX_HIRES = SiegeUnits.MAX_LIST;

    public static final FortStatePayload EMPTY = new FortStatePayload(false, "", false, List.of(), List.of());

    public static final Type<FortStatePayload> TYPE = new Type<>(Mmmo.id("fort_state"));

    public static final StreamCodec<FriendlyByteBuf, FortStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public FortStatePayload decode(FriendlyByteBuf buf) {
            boolean open = buf.readBoolean();
            String home = buf.readUtf(64);
            boolean staff = buf.readBoolean();
            int n = Math.min(buf.readVarInt(), MAX_FORTS);
            List<Entry> forts = new ArrayList<>(n);
            for (int k = 0; k < n; k++)
                forts.add(new Entry(buf.readUtf(64), buf.readUtf(64), buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarInt(), buf.readUtf(64)));
            int h = Math.min(buf.readVarInt(), MAX_HIRES);
            List<Hire> hires = new ArrayList<>(h);
            for (int k = 0; k < h; k++) hires.add(new Hire(buf.readUtf(64), buf.readVarInt(), buf.readVarLong(), buf.readUtf(32)));
            return new FortStatePayload(open, home, staff, List.copyOf(forts), List.copyOf(hires));
        }

        @Override
        public void encode(FriendlyByteBuf buf, FortStatePayload p) {
            buf.writeBoolean(p.open());
            buf.writeUtf(p.home(), 64);
            buf.writeBoolean(p.staff());
            int n = Math.min(p.forts().size(), MAX_FORTS);
            buf.writeVarInt(n);
            for (int k = 0; k < n; k++) {
                Entry e = p.forts().get(k);
                buf.writeUtf(e.id(), 64);
                buf.writeUtf(e.owner(), 64);
                buf.writeVarInt(e.shape());
                buf.writeVarInt(e.color());
                buf.writeVarLong(e.protectMs());
                buf.writeVarInt(e.state());
                buf.writeUtf(e.attacker(), 64);
            }
            int h = Math.min(p.hires().size(), MAX_HIRES);
            buf.writeVarInt(h);
            for (int k = 0; k < h; k++) {
                Hire e = p.hires().get(k);
                buf.writeUtf(e.mob(), 64);
                buf.writeVarInt(e.level());
                buf.writeVarLong(e.price());
                buf.writeUtf(e.role(), 32);
            }
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
