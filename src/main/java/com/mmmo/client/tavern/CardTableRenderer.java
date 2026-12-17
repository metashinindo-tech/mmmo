package com.mmmo.client.tavern;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.CardSuit;
import com.mmmo.loot.BossCards;
import com.mmmo.loot.CardData;
import com.mmmo.loot.CardItem;
import com.mmmo.tavern.CardDuel;
import com.mmmo.tavern.CardHandPayload;
import com.mmmo.tavern.CardTableBlock;
import com.mmmo.tavern.CardTableEntity;
import com.mmmo.tavern.CardTables;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * カードの卓の上を描く(本体のブロックから卓の全部)。座標は CardTableEntity と同じ(横 x・奥 z)。各席の札はその席から読める向きに描く。
 * <ul>
 *   <li>組む間: 帯の 6 枠に置いた札(表)と、合計の文字。</li>
 *   <li>勝負の間(星取り: 2026-11-26): 帯の 6 枠に手札(誰にでも表)と使い終えた札(暗く小さく)。
 *       卓の真ん中に出した札(めくるまで裏。自分の札は自分にだけ表)、取り合う星・残りの星の札・「大きい/小さい数字が勝つ」、めくった時はボスの効果の文字。</li>
 * </ul>
 */
public class CardTableRenderer implements BlockEntityRenderer<CardTableEntity> {

    private static final ResourceLocation FACE = Mmmo.id("textures/block/card_face.png"), BACK = Mmmo.id("textures/block/card_back.png");
    /** 並べた札・出した札・捨て札の大きさ(卓の上の長さ)。 */
    private static final float W = 0.36F, H = 0.56F, PW = 0.30F, PH = 0.44F, DW = 0.18F, DH = 0.27F;
    private final Font font;

    public CardTableRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    private static ResourceLocation suitTexture(CardSuit s) {
        return switch (s) {
            case SPADE -> Mmmo.id("textures/item/card.png");
            case CLUB -> Mmmo.id("textures/item/card_club.png");
            case HEART -> Mmmo.id("textures/item/card_heart.png");
            case DIAMOND -> Mmmo.id("textures/item/card_diamond.png");
            case JOKER -> Mmmo.id("textures/item/card_joker.png");
        };
    }

    /** 酒場の数字の見せ方(A・J・Q・K)。 */
    static String label(int v) {
        return switch (v) {
            case 1 -> "A";
            case 11 -> "J";
            case 12 -> "Q";
            case 13 -> "K";
            default -> Integer.toString(v);
        };
    }

    /** 席の帯の中の位置 a(席から見た横)と奥 d(手前の縁から)を卓の座標へ。 */
    private static float[] at(int side, float a, float d) {
        return side == 0 ? new float[] {a, d} : new float[] {CardTables.COLS - a, CardTables.ROWS - d};
    }

    @Override
    public void render(CardTableEntity be, float partial, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        Direction f = be.getBlockState().getValue(CardTableBlock.FACING);
        pose.pushPose();
        pose.translate(0.5, CardTableBlock.TOP + 0.002, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-f.toYRot()));
        pose.translate(-0.5, 0, -0.5);
        int phase = be.phase();
        UUID me = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
        for (int s = 0; s < 2; s++) {
            if (phase == CardTableEntity.BUILD || phase == CardTableEntity.DONE && be.handCount(s) == 0 && be.discard(s).isEmpty()) {
                int[] built = be.values(s);
                for (int i = 0; i < CardDuel.DECK; i++) {
                    CardData c = CardItem.cardOf(be.slot(s, i));
                    if (c == null) continue;
                    float[] p = at(s, 0.25F + 0.5F * i, 0.375F);
                    card(pose, buf, light, p[0], p[1], W, H, s, c, true, false, built[i], 0);
                }
            } else {
                int[] vals = be.values(s);
                // 手札(誰にでも見える。自分の席は伏せて出した札を抜いた手札が届く)
                CardHandPayload mine = me != null && me.equals(be.owner(s)) ? ClientCardHands.get(be.getBlockPos()) : null;
                List<Integer> inHand = mine != null && phase == CardTableEntity.PLAY ? mine.slots() : be.hand(s);
                int ownPlayed = -1;
                if (mine != null && phase == CardTableEntity.PLAY) for (int i : be.hand(s)) if (!mine.slots().contains(i)) ownPlayed = i;
                for (int i = 0; i < CardDuel.DECK; i++) {
                    CardData c = CardItem.cardOf(be.slot(s, i));
                    if (c == null || phase == CardTableEntity.REVEAL && i == be.played(s)) continue;
                    boolean used = be.discard(s).contains(i);
                    if (!used && !inHand.contains(i)) continue;
                    float[] p = at(s, 0.25F + 0.5F * i, 0.375F);
                    // 使い終えた札は暗く小さく(誰でも数えられる)
                    card(pose, buf, light, p[0], p[1], used ? DW * 1.4F : W, used ? DH * 1.4F : H, s, c, true, used, vals[i], 0);
                }
                // 出した札(真ん中。めくるまで裏。自分の札は自分にだけ表)
                int pi = be.played(s);
                if (pi != -1 && (phase == CardTableEntity.PLAY || phase == CardTableEntity.REVEAL)) {
                    boolean open = phase == CardTableEntity.REVEAL && pi >= 0;
                    int idx = open ? pi : ownPlayed;
                    CardData c = idx >= 0 ? CardItem.cardOf(be.slot(s, idx)) : null;
                    float[] p = at(s, 1.25F, 1.0F);
                    card(pose, buf, light, p[0], p[1], PW, PH, s, c, c != null, false, idx >= 0 ? vals[idx] : 0, 0);
                }
            }
        }
        // 大小を決める間: 決める人から見て真ん中の左に「大」、右に「小」
        if (phase == CardTableEntity.DECLARE && be.declarer() >= 0) {
            int d = be.declarer();
            float[] big = at(d, 1.0F, 1.0F), small = at(d, 2.0F, 1.0F);
            flat(pose, buf, light, big[0], big[1], d, Component.translatable("mmmo.cards.token_high"), 0xFFFFE08A);
            flat(pose, buf, light, small[0], small[1], d, Component.translatable("mmmo.cards.token_low"), 0xFF9ED0FF);
            boolean mine = me != null && me.equals(be.owner(d));
            label(pose, buf, 1.5F, 1.0F, 1.2F, Component.translatable(mine ? "mmmo.cards.declare_you" : "mmmo.cards.declare_wait"), 0xFFFFE08A, f);
        }
        // 浮かぶ文字: 取り合う星(持ち越しを含む)と残りの星の札
        if (phase == CardTableEntity.PLAY || phase == CardTableEntity.REVEAL || phase == CardTableEntity.DECLARE) {
            Component pot = be.carry() > 0 ? Component.translatable("mmmo.cards.pot_carry", be.pot(), be.carry()) : Component.translatable("mmmo.cards.pot", be.pot());
            label(pose, buf, 1.5F, 1.0F, phase == CardTableEntity.DECLARE ? 1.45F : 1.05F, pot, 0xFFFFD54A, f);
            label(pose, buf, 1.5F, 1.0F, phase == CardTableEntity.DECLARE ? 1.3F : 0.92F, Component.translatable("mmmo.cards.stars_left", be.starsLeft()), 0xFFC8C8C8, f);
        }
        if (phase == CardTableEntity.PLAY || phase == CardTableEntity.REVEAL) {
            label(pose, buf, 1.5F, 1.0F, 0.8F, Component.translatable(be.high() ? "mmmo.cards.rule_high" : "mmmo.cards.rule_low"), 0xFFFFE08A, f);
            Component fx = effect(be);
            if (fx != null) label(pose, buf, 1.5F, 1.0F, 0.6F, fx, 0xFFFF8060, f);
        }
        for (int s = 0; s < 2; s++) {
            float z = s == 0 ? 0.15F : CardTables.ROWS - 0.15F;
            Component t = null;
            if (phase == CardTableEntity.BUILD && be.hasOwner(s)) {
                t = Component.translatable(be.ready(s) ? "mmmo.cards.ready" : "mmmo.cards.count", be.deck(s).size(), CardDuel.DECK);
            } else if (phase == CardTableEntity.PLAY || phase == CardTableEntity.REVEAL || phase == CardTableEntity.DECLARE) {
                t = Component.translatable("mmmo.cards.stars", be.stars(s), CardDuel.TARGET);
            } else if (phase == CardTableEntity.DONE) {
                t = Component.translatable(be.result() < 0 ? "mmmo.cards.result_draw" : be.result() == s ? "mmmo.cards.result_win" : "mmmo.cards.result_lose");
            }
            if (t != null) label(pose, buf, 1.5F, z, 0.45F, t, 0xFFFFFFFF, f);
        }
        pose.popPose();
    }

    /** 見せた時のボスの効果の文字(無ければ null)。 */
    @Nullable
    private static Component effect(CardTableEntity be) {
        if (be.phase() != CardTableEntity.REVEAL) return null;
        Component out = null;
        for (int s = 0; s < 2; s++) {
            int pi = be.played(s);
            CardData c = pi < 0 ? null : CardItem.cardOf(be.slot(s, pi));
            CardDuel.Effect e = CardDuel.effect(c);
            if (e == null) continue;
            Component t = Component.translatable(e.key());
            out = out == null ? t : out.copy().append(" ").append(t);
        }
        return out;
    }

    /**
     * 札 1 枚(真ん中 cx, cz、横 w・縦 h、side の席から読む向き)。c = null か open = false なら裏。dim = 捨て札。number = 見せる数字。lift = 重ねる高さ。
     */
    private void card(PoseStack pose, MultiBufferSource buf, int light, float cx, float cz, float w, float h, int side, @Nullable CardData c, boolean open, boolean dim,
                      int number, float lift) {
        pose.pushPose();
        pose.translate(cx, lift, cz);
        if (side == 0) pose.mulPose(Axis.YP.rotationDegrees(180));
        int shade = dim ? 0xB0 : 0xFF;
        boolean face = open && c != null;
        quad(pose, buf.getBuffer(RenderType.entityCutoutNoCull(face ? FACE : BACK)), light, -w / 2, -h / 2, w / 2, h / 2, 0F, shade);
        if (face) {
            // ボスカードは札の絵(白い札にボスの姿。依頼者の指示 2026-11-21。絵は tools/gen_boss_cards.py)を札いっぱいに。札の形は絵の幅の 3/4
            boolean art = com.mmmo.loot.BossCards.ART.contains(c.boss());
            if (art) {
                float s = w / 0.75F;
                quad(pose, buf.getBuffer(RenderType.entityCutoutNoCull(Mmmo.id("textures/item/card_boss_" + c.boss() + ".png"))), light, -s / 2, -s / 2, s / 2, s / 2, 0.001F, shade);
            } else if (c.boss().isEmpty()) {
                float s = w * 0.55F;
                quad(pose, buf.getBuffer(RenderType.entityCutoutNoCull(suitTexture(c.suit()))), light, -s / 2, -h / 2 + h * 0.08F, s / 2, -h / 2 + h * 0.08F + s, 0.001F, shade);
            }
            String n = label(number);
            pose.pushPose();
            pose.translate(0, 0.003, h * 0.22F);   // ボスカードは絵の上に数字(入れ替えた札の数字: 2026-11-26)
            pose.mulPose(Axis.XP.rotationDegrees(90));
            float k = h * 0.022F;
            pose.scale(k, k, k);
            Matrix4f m = pose.last().pose();
            int color = !c.boss().isEmpty() ? 0x8A5A00 : c.suit() == CardSuit.HEART || c.suit() == CardSuit.DIAMOND ? 0xC02020 : 0x202020;
            font.drawInBatch(n, -font.width(n) / 2F, -4, color | 0xFF000000, false, m, buf, Font.DisplayMode.POLYGON_OFFSET, 0, light);
            pose.popPose();
        }
        pose.popPose();
    }

    /** 卓の上に寝かせた大きな字(side の席から読む向き)。 */
    private void flat(PoseStack pose, MultiBufferSource buf, int light, float cx, float cz, int side, Component text, int color) {
        pose.pushPose();
        pose.translate(cx, 0.003, cz);
        if (side == 0) pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.scale(0.06F, 0.06F, 0.06F);
        Matrix4f m = pose.last().pose();
        font.drawInBatch(text, -font.width(text) / 2F, -4, color, true, m, buf, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.popPose();
    }

    private static void quad(PoseStack pose, VertexConsumer vc, int light, float x0, float z0, float x1, float z1, float y, int shade) {
        PoseStack.Pose p = pose.last();
        vc.addVertex(p, x0, y, z0).setColor(shade, shade, shade, 255).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
        vc.addVertex(p, x0, y, z1).setColor(shade, shade, shade, 255).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
        vc.addVertex(p, x1, y, z1).setColor(shade, shade, shade, 255).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
        vc.addVertex(p, x1, y, z0).setColor(shade, shade, shade, 255).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
    }

    /** 卓の上に浮かぶ文字(いつもカメラの方を向く)。 */
    private void label(PoseStack pose, MultiBufferSource buf, float x, float z, float y, Component text, int color, Direction f) {
        pose.pushPose();
        pose.translate(x, y, z);
        // 卓の向きの回転を戻してから、カメラの方へ向ける
        pose.mulPose(Axis.YP.rotationDegrees(f.toYRot()));
        pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        pose.scale(0.02F, -0.02F, 0.02F);
        Matrix4f m = pose.last().pose();
        font.drawInBatch(text, -font.width(text) / 2F, 0, color, false, m, buf, Font.DisplayMode.NORMAL, 0x60000000, 0xF000F0);
        pose.popPose();
    }

    public AABB getRenderBoundingBox(CardTableEntity be) {
        return new AABB(be.getBlockPos()).inflate(4);
    }

    @Override
    public boolean shouldRenderOffScreen(CardTableEntity be) {
        return true;
    }
}
