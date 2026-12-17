package com.mmmo.client.mount;

import com.mmmo.Mmmo;
import com.mmmo.mount.MountEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * 自分の馬の描画(GeckoLib)。形と動きは SWEM の馬(tools/gen_mount.py)。
 * 馬の形には馬具・鎧・翼の骨も入っていて、馬具の骨は体と同じ UV を使う(体より少し大きい殻):
 * 毛の絵では馬具・鎧・翼の骨を隠す。馬具の着せ替えと滑空の翼は無くした(依頼者の指示 2026-12-08)。
 * 骨を隠すのはその骨の箱だけで、子の骨は隠さない(GeoBone.setHidden の後に setChildrenHidden(false))。形は馬どうしで共有なので、描く前に毎回決め直す。
 */
public class MountRenderer extends GeoEntityRenderer<MountEntity> {

    private static final ResourceLocation GEO = Mmmo.id("geo/entity/mount_horse.geo.json"), ANIM = Mmmo.id("animations/entity/mount_horse.animation.json");
    private static final float SHADOW = 0.9F;
    /** 毛の絵で描かない骨(馬具・鎧・翼)の名前の頭。 */
    public static final List<String> GEAR_BONES = List.of("WesternSaddle", "EnglishSaddle", "AdventureSaddle", "WesternBridle", "EnglishBridle", "GirthStrap", "BreastCollar",
            "Blanket", "LegWraps", "SaddleBag", "BedRoll", "Halter", "Armor", "Wings");

    public MountRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(MountEntity m) {
                return GEO;
            }

            @Override
            public ResourceLocation getTextureResource(MountEntity m) {
                return Mmmo.id("textures/entity/mount/coat_" + m.coat() + ".png");
            }

            @Override
            public ResourceLocation getAnimationResource(MountEntity m) {
                return ANIM;
            }

            @Override
            public RenderType getRenderType(MountEntity m, ResourceLocation tex) {
                return RenderType.entityCutoutNoCull(tex);
            }
        });
        this.shadowRadius = SHADOW;
    }

    /** 毛の絵: 馬具・鎧・翼の骨を隠す。 */
    @Override
    public void preRender(PoseStack pose, MountEntity m, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer buffer, boolean reRender, float partialTick,
                          int light, int overlay, int color) {
        if (!reRender) show(model, name -> !starts(name, GEAR_BONES));
        super.preRender(pose, m, model, buffers, buffer, reRender, partialTick, light, overlay, color);
    }

    /** 骨ごとに、その骨の箱を出すかを決める(子は隠さない)。 */
    static void show(BakedGeoModel model, Predicate<String> visible) {
        for (GeoBone b : model.topLevelBones()) show(b, visible);
    }

    private static void show(GeoBone b, Predicate<String> visible) {
        b.setHidden(!visible.test(b.getName()));
        b.setChildrenHidden(false);
        for (GeoBone c : b.getChildBones()) show(c, visible);
    }

    static boolean starts(String name, List<String> prefixes) {
        for (String p : prefixes) if (name.startsWith(p)) return true;
        return false;
    }
}
