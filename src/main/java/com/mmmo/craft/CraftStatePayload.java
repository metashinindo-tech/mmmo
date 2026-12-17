package com.mmmo.craft;

import com.mmmo.Mmmo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 生産盤の状態(サーバー → クライアント)。届くと生産の画面を開く(開いていれば中身を更新)。持っている素材の数と熟練はサーバーが数えて送る。
 *
 * @param line    生産の系統
 * @param level   その系統の熟練のレベル
 * @param into    今のレベルの中で貯めた経験
 * @param need    次のレベルまでの必要な経験(上限なら 0)
 * @param player  作り手のレベル(作る物のレベルの既定)
 * @param recipes この系統のレシピ
 * @param mats    持っている素材
 * @param sub     サブジョブの系統(CraftLine.id。"" = まだ選んでいない)
 * @param cap     この系統のレベルの上限
 * @param subCost この系統をサブジョブにする費用(0 = 無料)
 */
public record CraftStatePayload(String line, int level, int into, int need, int player, List<Recipe> recipes, List<Mat> mats, String sub, int cap, long subCost)
        implements CustomPacketPayload {

    /** レシピ 1つ。kind は RecipeDef.Kind の名前。material = 決まった主の素材(無ければ "")。 */
    /** group2 = 2 つ目の素材の種類(2026-11-16)。 */
    public record Recipe(String id, String result, String group, int count, String kind, String material, String group2) {}

    /**
     * 持っている素材 1つ。
     *
     * @param id   素材の ID(rpg/materials の名前)
     * @param icon 画面に出すアイテム
     * @param role MaterialDef.Role の番号
     * @param cost 材料の時: 削る耐久・効く時間の割合(マイナスは戻す)
     * @param tier 主の素材の時: ★(id は「素材の ID@★」)
     * @param pos  触媒の時: 効き目を変える向き
     */
    /** crafts = 使える物(「,」区切り。空 = どれでも)、req = 作った装備の要求(「str:7,…」)。2026-11-16。 */
    public record Mat(String id, String icon, int count, int role, String group, int min, int max, String affix, String buff, float mult, float cost, int tier, String pos,
                      String crafts, String req) {}

    public static final Type<CraftStatePayload> TYPE = new Type<>(Mmmo.id("craft_state"));

    public static final StreamCodec<FriendlyByteBuf, CraftStatePayload> CODEC = new StreamCodec<>() {
        @Override
        public CraftStatePayload decode(FriendlyByteBuf buf) {
            String line = buf.readUtf();
            int level = buf.readVarInt(), into = buf.readVarInt(), need = buf.readVarInt();
            int player = buf.readVarInt();
            int n = Math.min(buf.readVarInt(), 256);
            List<Recipe> recipes = new ArrayList<>(n);
            for (int k = 0; k < n; k++) recipes.add(new Recipe(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readVarInt(), buf.readUtf(), buf.readUtf(), buf.readUtf()));
            int m = Math.min(buf.readVarInt(), 512);
            List<Mat> mats = new ArrayList<>(m);
            for (int k = 0; k < m; k++)
                mats.add(new Mat(buf.readUtf(), buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(), buf.readUtf(),
                        buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readUtf(), buf.readUtf(), buf.readUtf()));
            String sub = buf.readUtf();
            int cap = buf.readVarInt();
            long cost = buf.readVarLong();
            return new CraftStatePayload(line, level, into, need, player, List.copyOf(recipes), List.copyOf(mats), sub, cap, cost);
        }

        @Override
        public void encode(FriendlyByteBuf buf, CraftStatePayload p) {
            buf.writeUtf(p.line());
            buf.writeVarInt(p.level());
            buf.writeVarInt(p.into());
            buf.writeVarInt(p.need());
            buf.writeVarInt(p.player());
            buf.writeVarInt(p.recipes().size());
            for (Recipe r : p.recipes()) {
                buf.writeUtf(r.id());
                buf.writeUtf(r.result());
                buf.writeUtf(r.group());
                buf.writeVarInt(r.count());
                buf.writeUtf(r.kind());
                buf.writeUtf(r.material());
                buf.writeUtf(r.group2());
            }
            buf.writeVarInt(p.mats().size());
            for (Mat m : p.mats()) {
                buf.writeUtf(m.id());
                buf.writeUtf(m.icon());
                buf.writeVarInt(m.count());
                buf.writeVarInt(m.role());
                buf.writeUtf(m.group());
                buf.writeVarInt(m.min());
                buf.writeVarInt(m.max());
                buf.writeUtf(m.affix());
                buf.writeUtf(m.buff());
                buf.writeFloat(m.mult());
                buf.writeFloat(m.cost());
                buf.writeVarInt(m.tier());
                buf.writeUtf(m.pos());
                buf.writeUtf(m.crafts());
                buf.writeUtf(m.req());
            }
            buf.writeUtf(p.sub());
            buf.writeVarInt(p.cap());
            buf.writeVarLong(p.subCost());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
