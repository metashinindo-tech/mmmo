package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 本人の RPG の記録(サーバー → クライアント)。HUD と画面の表示用。expToNext が 0 ならレベル上限。
 *
 * @param stats   振り分けた点(Stat の並び)
 * @param syncLevel 同行補正の後のレベル(補正が無ければ level と同じ)
 * @param unspent まだ振っていない点
 * @param effects 今の効果の量(StatEffect の並び。割合は 0〜1)。クライアントは基準表を持たないので、サーバーが計算して送る
 */
public record PlayerRpgPayload(String classId, String job, int level, int syncLevel, long exp, long expToNext, List<Integer> stats, int unspent, List<Float> effects) implements CustomPacketPayload {

    /** effects の並び。 */
    public enum StatEffect { ATTACK, SPELL, MANA, CRIT, REDUCE, EVADE }

    public static final Type<PlayerRpgPayload> TYPE = new Type<>(Mmmo.id("player_rpg"));

    public static final StreamCodec<FriendlyByteBuf, PlayerRpgPayload> CODEC = new StreamCodec<>() {
        @Override
        public PlayerRpgPayload decode(FriendlyByteBuf buf) {
            String classId = buf.readUtf();
            String job = buf.readUtf();
            int level = buf.readVarInt();
            int syncLevel = buf.readVarInt();
            long exp = buf.readVarLong(), expToNext = buf.readVarLong();
            int n = Math.min(buf.readVarInt(), 64);
            List<Integer> stats = new ArrayList<>(n);
            for (int k = 0; k < n; k++) stats.add(buf.readVarInt());
            int unspent = buf.readVarInt();
            int m = Math.min(buf.readVarInt(), 64);
            List<Float> effects = new ArrayList<>(m);
            for (int k = 0; k < m; k++) effects.add(buf.readFloat());
            return new PlayerRpgPayload(classId, job, level, syncLevel, exp, expToNext, List.copyOf(stats), unspent, List.copyOf(effects));
        }

        @Override
        public void encode(FriendlyByteBuf buf, PlayerRpgPayload p) {
            buf.writeUtf(p.classId());
            buf.writeUtf(p.job());
            buf.writeVarInt(p.level());
            buf.writeVarInt(p.syncLevel());
            buf.writeVarLong(p.exp());
            buf.writeVarLong(p.expToNext());
            buf.writeVarInt(p.stats().size());
            for (int v : p.stats()) buf.writeVarInt(v);
            buf.writeVarInt(p.unspent());
            buf.writeVarInt(p.effects().size());
            for (float v : p.effects()) buf.writeFloat(v);
        }
    };

    /** まだ届いていない時の値。 */
    public static final PlayerRpgPayload EMPTY = new PlayerRpgPayload("", "", 1, 1, 0L, 0L, PlayerRpg.NO_STATS, 0, List.of());

    public int stat(Stat s) {
        return s.ordinal() < stats.size() ? stats.get(s.ordinal()) : 0;
    }

    public float effect(StatEffect e) {
        return e.ordinal() < effects.size() ? effects.get(e.ordinal()) : 0F;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
