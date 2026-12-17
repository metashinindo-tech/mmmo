package com.mmmo.client;

import com.mmmo.Mmmo;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;
import org.joml.Matrix4f;

/**
 * 頭上の称号(依頼者の決定 2026-11-25「頭上の名札」)。名前の 1 行上に【称号】を金色で書く。
 * 名札が出る時だけ(自分の視点の本人・名札を隠す設定・見えない人・名札の届かない遠さでは出さない)。描き方はバニラの名札と同じ(後ろが透けて見える薄い字 + 普通の字)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class TitleNameTag {

    /** 名前の行からの高さ(名札の字の単位。バニラの 1 行 = 10)と字の色。 */
    public static final int LINE_UP = -10, COLOR = 0xF0C850;

    private TitleNameTag() {}

    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (!(event.getEntity() instanceof Player pl) || event.canRender() == TriState.FALSE) return;
        String id = ClientTitles.of(pl.getUUID());
        if (id.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || pl == mc.getCameraEntity() || !Minecraft.renderNames() || pl.isInvisibleTo(mc.player)) return;
        var dispatcher = mc.getEntityRenderDispatcher();
        if (!net.neoforged.neoforge.client.ClientHooks.isNameplateInRenderDistance(pl, dispatcher.distanceToSqr(pl))) return;
        Vec3 at = pl.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, pl.getViewYRot(event.getPartialTick()));
        if (at == null) return;
        Component text = Component.literal("【").append(Component.translatable(com.mmmo.title.Titles.nameKey(id))).append("】");
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(at.x, at.y + 0.5, at.z);
        pose.mulPose(dispatcher.cameraOrientation());
        pose.scale(0.025F, -0.025F, 0.025F);
        Matrix4f m = pose.last().pose();
        Font font = mc.font;
        float x = -font.width(text) / 2F;
        int y = LINE_UP + ("deadmau5".equals(event.getContent().getString()) ? -10 : 0);
        int bg = (int) (mc.options.getBackgroundOpacity(0.25F) * 255F) << 24;
        boolean discrete = pl.isDiscrete();
        font.drawInBatch(text, x, y, 0x20000000 | COLOR, false, m, event.getMultiBufferSource(), discrete ? Font.DisplayMode.NORMAL : Font.DisplayMode.SEE_THROUGH, bg, event.getPackedLight());
        if (!discrete) font.drawInBatch(text, x, y, 0xFF000000 | COLOR, false, m, event.getMultiBufferSource(), Font.DisplayMode.NORMAL, 0, event.getPackedLight());
        pose.popPose();
    }
}
