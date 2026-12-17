package com.mmmo.desaria;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * デザリアの状態(サーバー → 本人)。メニューの「デザリア」の頁と HUD が読む。部品の名前と説明は言語ファイル(desaria.mmmo.part.<名前>)。
 *
 * @param hasClass   クラスを選んでいるか(選ぶまでデザリアは目覚めない)
 * @param name       付けた名前
 * @param wish       願い("" = まだ選んでいない)
 * @param tier       形態(0 = 種)
 * @param title      銘
 * @param motif      モチーフ名
 * @param kind       武器の形
 * @param form       型(Form の名前。"" = まだ選んでいない)
 * @param hatchReady 孵化できるか(型を選ぶと孵化する)
 * @param manifested 顕現しているか
 * @param exp        願いを選んでからの経験値
 * @param need       孵化か次の形態に要る経験値の合計(0 = 経験では進まない)
 * @param canEvolve  次の形態へ進めるか
 * @param broken     再生まで残りの tick(0 = 壊れていない)
 * @param ranks      補正のランク(Stat の並び。-1 = 補正なし)
 * @param power      武器の性能の点
 * @param spent      使ったリソース
 * @param budget     今の形態のリソースの総量
 * @param parts      得た部品
 * @param actives    得た部品のうちアクティブスキルの物(残りはパッシブ)
 * @param ultimate   必殺スキル(上級になるまで "")
 * @param effects    持っている時に常に効いている量(パッシブ + 武器の性能)
 * @param candidates 進化の候補(進める時だけ)
 * @param variant    召喚型の種類と道("種類" か "種類/道")
 * @param needsBranch 召喚型で上級の道をまだ選んでいない
 */
public record DesariaPayload(boolean hasClass, String name, String wish, int tier, String title, String motif, String kind, String form, String variant, boolean needsBranch,
                             boolean hatchReady, boolean manifested, long exp, long need,
                             boolean canEvolve, int broken, List<Integer> ranks, int power, int spent, int budget, List<String> parts, List<String> actives, String ultimate,
                             List<Effect> effects, List<Candidate> candidates) implements CustomPacketPayload {

    public static final DesariaPayload EMPTY = new DesariaPayload(false, "", "", 0, "", "", "", "", "", false, false, false, 0L, 0L, false, 0, List.of(), 0, 0, 0, List.of(), List.of(), "", List.of(), List.of());

    public record Effect(String stat, float value) {}

    /** 候補(ranks = Stat の並びで上がった後のランク、-1 = 変わらない)。 */
    public record Candidate(String wish, String focus, List<String> parts, List<Integer> ranks, int power, int cost) {}

    public static final Type<DesariaPayload> TYPE = new Type<>(Mmmo.id("desaria"));

    private static List<String> readStrings(FriendlyByteBuf buf, int max) {
        int n = Math.min(buf.readVarInt(), max);
        List<String> out = new ArrayList<>(n);
        for (int k = 0; k < n; k++) out.add(buf.readUtf());
        return List.copyOf(out);
    }

    private static void writeStrings(FriendlyByteBuf buf, List<String> list) {
        buf.writeVarInt(list.size());
        for (String s : list) buf.writeUtf(s);
    }

    private static List<Integer> readInts(FriendlyByteBuf buf, int max) {
        int n = Math.min(buf.readVarInt(), max);
        List<Integer> out = new ArrayList<>(n);
        for (int k = 0; k < n; k++) out.add(buf.readVarInt());
        return List.copyOf(out);
    }

    private static void writeInts(FriendlyByteBuf buf, List<Integer> list) {
        buf.writeVarInt(list.size());
        for (int v : list) buf.writeVarInt(v);
    }

    public static final StreamCodec<FriendlyByteBuf, DesariaPayload> CODEC = new StreamCodec<>() {
        @Override
        public DesariaPayload decode(FriendlyByteBuf buf) {
            boolean hasClass = buf.readBoolean();
            String name = buf.readUtf(), wish = buf.readUtf();
            int tier = buf.readVarInt();
            String title = buf.readUtf(), motif = buf.readUtf(), kind = buf.readUtf(), form = buf.readUtf(), variant = buf.readUtf();
            boolean needsBranch = buf.readBoolean();
            boolean hatchReady = buf.readBoolean(), manifested = buf.readBoolean();
            long exp = buf.readVarLong(), need = buf.readVarLong();
            boolean canEvolve = buf.readBoolean();
            int broken = buf.readVarInt();
            List<Integer> ranks = readInts(buf, 16);
            int power = buf.readVarInt(), spent = buf.readVarInt(), budget = buf.readVarInt();
            List<String> parts = readStrings(buf, 64);
            List<String> actives = readStrings(buf, 64);
            String ultimate = buf.readUtf();
            int n = Math.min(buf.readVarInt(), 64);
            List<Effect> effects = new ArrayList<>(n);
            for (int k = 0; k < n; k++) effects.add(new Effect(buf.readUtf(), buf.readFloat()));
            int m = Math.min(buf.readVarInt(), 8);
            List<Candidate> cands = new ArrayList<>(m);
            for (int k = 0; k < m; k++) cands.add(new Candidate(buf.readUtf(), buf.readUtf(), readStrings(buf, 8), readInts(buf, 16), buf.readVarInt(), buf.readVarInt()));
            return new DesariaPayload(hasClass, name, wish, tier, title, motif, kind, form, variant, needsBranch, hatchReady, manifested, exp, need, canEvolve, broken, ranks, power, spent, budget, parts, actives, ultimate,
                    List.copyOf(effects), List.copyOf(cands));
        }

        @Override
        public void encode(FriendlyByteBuf buf, DesariaPayload p) {
            buf.writeBoolean(p.hasClass());
            buf.writeUtf(p.name());
            buf.writeUtf(p.wish());
            buf.writeVarInt(p.tier());
            buf.writeUtf(p.title());
            buf.writeUtf(p.motif());
            buf.writeUtf(p.kind());
            buf.writeUtf(p.form());
            buf.writeUtf(p.variant());
            buf.writeBoolean(p.needsBranch());
            buf.writeBoolean(p.hatchReady());
            buf.writeBoolean(p.manifested());
            buf.writeVarLong(p.exp());
            buf.writeVarLong(p.need());
            buf.writeBoolean(p.canEvolve());
            buf.writeVarInt(p.broken());
            writeInts(buf, p.ranks());
            buf.writeVarInt(p.power());
            buf.writeVarInt(p.spent());
            buf.writeVarInt(p.budget());
            writeStrings(buf, p.parts());
            writeStrings(buf, p.actives());
            buf.writeUtf(p.ultimate());
            buf.writeVarInt(p.effects().size());
            for (Effect e : p.effects()) {
                buf.writeUtf(e.stat());
                buf.writeFloat(e.value());
            }
            buf.writeVarInt(p.candidates().size());
            for (Candidate c : p.candidates()) {
                buf.writeUtf(c.wish());
                buf.writeUtf(c.focus());
                writeStrings(buf, c.parts());
                writeInts(buf, c.ranks());
                buf.writeVarInt(c.power());
                buf.writeVarInt(c.cost());
            }
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
