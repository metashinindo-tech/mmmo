package com.mmmo.client.mob;

import com.mmmo.Mmmo;
import com.mmmo.fishing.HandsOn;
import com.mmmo.fishing.LordFish;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.Color;

/**
 * 主の魚の描画(GeckoLib。形・絵・動きは tools/gen_mobs.py の lord_*)。
 * <ul>
 *   <li>姿を見せていない時(池を回る・偽の魚影・蜃気楼の間)は黒い影(半透明の黒。光る所も出さない)。</li>
 *   <li>暗がりの技の間は体をほぼ消し、光る所(_glowmask)だけを描く。</li>
 *   <li>Hands-On Fishing は掛かった魚を、生き物の描画の合図(RenderLivingEvent)で重さの大きさへ広げる。GeckoLib の描画はその合図を出さないので、
 *       Hands-On が入っている時はここで同じ合図を出す(相手のクラスは読まない)。</li>
 * </ul>
 */
public class LordFishRenderer extends GeoEntityRenderer<LordFish> {

    /** 影の色(ARGB)と、暗がりの体の透け具合。 */
    private static final int SHADOW_A = 150, DARK_A = 18;

    private final boolean handsOn = ModList.get().isLoaded(HandsOn.MOD);
    private final LivingEntityRenderer<LordFish, EntityModel<LordFish>> standIn;

    public LordFishRenderer(EntityRendererProvider.Context ctx, LordFish.Kind kind) {
        super(ctx, new DefaultedEntityGeoModel<>(Mmmo.id(kind.id), false));
        this.shadowRadius = 0F;
        addRenderLayer(new Glow(this));
        ResourceLocation tex = Mmmo.id("textures/entity/" + kind.id + ".png");
        this.standIn = new LivingEntityRenderer<LordFish, EntityModel<LordFish>>(ctx, new EntityModel<LordFish>() {
            @Override
            public void setupAnim(LordFish e, float a, float b, float c, float d, float f) {}

            @Override
            public void renderToBuffer(PoseStack p, VertexConsumer v, int light, int overlay, int color) {}
        }, 0F) {
            @Override
            public ResourceLocation getTextureLocation(LordFish e) {
                return tex;
            }
        };
    }

    @Override
    public void render(LordFish fish, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        if (handsOn && NeoForge.EVENT_BUS.post(new RenderLivingEvent.Pre<>(fish, standIn, partialTick, pose, buffers, light)).isCanceled()) return;
        super.render(fish, yaw, partialTick, pose, buffers, light);
        if (handsOn) NeoForge.EVENT_BUS.post(new RenderLivingEvent.Post<>(fish, standIn, partialTick, pose, buffers, light));
    }

    @Override
    public RenderType getRenderType(LordFish fish, ResourceLocation texture, @Nullable MultiBufferSource buffers, float partialTick) {
        return fish.showing() && !fish.dark() ? super.getRenderType(fish, texture, buffers, partialTick) : RenderType.entityTranslucent(texture);
    }

    @Override
    public Color getRenderColor(LordFish fish, float partialTick, int packedLight) {
        if (!fish.showing()) return Color.ofARGB(SHADOW_A, 6, 8, 14);
        if (fish.dark()) return Color.ofARGB(DARK_A, 0, 0, 0);
        return super.getRenderColor(fish, partialTick, packedLight);
    }

    /** 光る所: 影の間は出さず、暗がりの間も明るいまま。 */
    private static final class Glow extends AutoGlowingGeoLayer<LordFish> {
        Glow(GeoRenderer<LordFish> renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack pose, LordFish fish, BakedGeoModel model, @Nullable RenderType type, MultiBufferSource buffers, @Nullable VertexConsumer buffer,
                           float partialTick, int light, int overlay) {
            if (!fish.showing()) return;
            RenderType glow = getRenderType(fish, buffers);
            if (glow == null) return;
            getRenderer().reRender(model, pose, buffers, fish, glow, buffers.getBuffer(glow), partialTick, 0xF000F0, overlay, 0xFFFFFFFF);
        }
    }
}
