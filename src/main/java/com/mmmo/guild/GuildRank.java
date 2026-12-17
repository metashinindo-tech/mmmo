package com.mmmo.guild;

/**
 * ギルドのランク(依頼者の決定 2026-11-14: 木・石・銅・鉄・金・ダイヤ・ネザライトの 7 段)。0 = 木 … 6 = ネザライト。
 * 上がるのは貢献点の累計で(使っても減らない)。数値は私の判断の初期値。
 */
public final class GuildRank {

    public static final int MAX = 6;
    public static final String[] IDS = {"wood", "stone", "copper", "iron", "gold", "diamond", "netherite"};
    /** 素材の色(依頼者の指示 2026-11-14: 名前の横の印は文字でなく素材の色)。木・石・銅・鉄・金・ダイヤ・ネザライト。 */
    public static final int[] RGB = {0xA0743C, 0x8E8E8E, 0xD9763F, 0xE4E4E4, 0xF5D23A, 0x4FE6DA, 0x6B5560};
    /** 名前の横の印: フォント mmmo:rank の U+E000 + 段(素材の色の小さな宝石。絵は tools/gen_rank_marks.py)。 */
    public static final net.minecraft.resources.ResourceLocation FONT = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mmmo", "rank");
    public static final int FIRST_CHAR = 0xE000;
    /** そのランクに上がる貢献点の累計(NEED[0] = 木 = 0)。 */
    public static final long[] NEED = {0, 20, 60, 130, 240, 400, 640};
    /** 依頼 1 件の貢献点 = POINT_BASE + POINT_STEP × 依頼のランク。 */
    public static final int POINT_BASE = 5, POINT_STEP = 4;
    /** 店の割引(1 段ごと)。ネザライトで 9%。 */
    public static final double DISCOUNT_STEP = 0.015;

    private GuildRank() {}

    public static int of(long merit) {
        int r = 0;
        for (int k = 0; k <= MAX; k++) if (merit >= NEED[k]) r = k;
        return r;
    }

    /** 次のランクまでの累計(上限なら -1)。 */
    public static long next(int rank) {
        return rank >= MAX ? -1 : NEED[rank + 1];
    }

    public static int points(int requestRank) {
        return POINT_BASE + POINT_STEP * requestRank;
    }

    public static double discount(int rank) {
        return Math.max(0, Math.min(MAX, rank)) * DISCOUNT_STEP;
    }

    public static int clamp(int rank) {
        return Math.max(0, Math.min(MAX, rank));
    }

    public static net.minecraft.network.chat.Style style(int rank) {
        return net.minecraft.network.chat.Style.EMPTY.withColor(net.minecraft.network.chat.TextColor.fromRgb(RGB[clamp(rank)]));
    }

    /** 印の 1 文字(色は絵に入っているので白で出す)。 */
    public static net.minecraft.network.chat.MutableComponent mark(int rank) {
        return net.minecraft.network.chat.Component.literal(String.valueOf((char) (FIRST_CHAR + clamp(rank))))
                .withStyle(net.minecraft.network.chat.Style.EMPTY.withFont(FONT).withColor(net.minecraft.ChatFormatting.WHITE));
    }

    public static String key(int rank) {
        return "mmmo.guild.rank." + IDS[Math.max(0, Math.min(MAX, rank))];
    }
}
