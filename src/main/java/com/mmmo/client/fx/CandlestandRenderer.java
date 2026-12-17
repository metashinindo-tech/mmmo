package com.mmmo.client.fx;

import com.mmmo.world.Candlestand;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;

/** 燭台の描画: 鎖の柱の上に蝋燭 4 本(灯っていれば明るく)。炎の粒は Candlestand が出す。 */
public class CandlestandRenderer extends EntityRenderer<Candlestand> {

    private static final int FULL_BRIGHT = 0xF000F0;

    public CandlestandRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(Candlestand e, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        var blocks = Minecraft.getInstance().getBlockRenderer();
        pose.pushPose();
        pose.translate(-0.5, 0, -0.5);
        blocks.renderSingleBlock(Blocks.CHAIN.defaultBlockState(), pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.translate(0, 1, 0);
        BlockState candle = Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4).setValue(CandleBlock.LIT, e.lit());
        blocks.renderSingleBlock(candle, pose, buffers, e.lit() ? FULL_BRIGHT : light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(e, yaw, pt, pose, buffers, light);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ResourceLocation getTextureLocation(Candlestand e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
