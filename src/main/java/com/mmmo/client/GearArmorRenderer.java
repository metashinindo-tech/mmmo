package com.mmmo.client;

import com.mmmo.Mmmo;
import com.mmmo.loot.GearArmorItem;
import com.mmmo.loot.GearLooks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 防具の立体の見た目(依頼者の指示 2026-11-17)。形と絵は着ている品の見た目(GearLooks.lookFor)の geo と絵(tools/gen_gear3d.py)。
 * 光る所は同じ名前の _glowmask の絵。デザリアの鎧装を纏っている間は DesariaArmorRenderer が描く。
 * 外套(見た目の書。GearLooks.overlay)は鎧の上に重ねて描き、その間は下の鎧を肩の飾りの無い形(<見た目>_under。tools/gen_gear3d.py)で描く(依頼者の決定 2026-11-26)。
 * Epic Fight が描く人(プレイヤー)の外套は mixin/client/WearableItemLayerMixin が別の網で描く。
 */
public final class GearArmorRenderer extends GeoArmorRenderer<GearArmorItem> {

    private static final ResourceLocation NO_ANIMATION = Mmmo.id("animations/desaria_armor.animation.json");
    private boolean cloakPass;
    /** Epic Fight が網を作る時に描かせる高さ(WearableItemLayer・GeoModelTransformer は y + 10000 で描かせる)。これより上なら網作り。 */
    private static final float BAKE_Y = 5000F;

    public GearArmorRenderer() {
        super(new Model());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    /** 本作の防具は「染められる防具」なので、革の色が掛からないよう白にする。 */
    @Override
    public software.bernie.geckolib.util.Color getRenderColor(GearArmorItem animatable, float partialTick, int packedLight) {
        return software.bernie.geckolib.util.Color.WHITE;
    }

    /** 次元の狭間がくぐる間は切って描く(client/fx/ArmorRiftFx)。 */
    @Override
    public void actuallyRender(com.mojang.blaze3d.vertex.PoseStack poseStack, GearArmorItem animatable, software.bernie.geckolib.cache.object.BakedGeoModel model,
                               net.minecraft.client.renderer.RenderType renderType, net.minecraft.client.renderer.MultiBufferSource bufferSource,
                               com.mojang.blaze3d.vertex.VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        ItemStack stack = getCurrentStack();
        String over = stack != null && getCurrentSlot() == net.minecraft.world.entity.EquipmentSlot.CHEST ? GearLooks.overlay(stack) : null;
        super.actuallyRender(poseStack, animatable, model, renderType, bufferSource, com.mmmo.client.fx.ArmorRiftFx.wrap(buffer), isReRender, partialTick, packedLight, packedOverlay, colour);
        // 外套を上に重ねる(一度だけ。光る絵の重ね描きの時は描かない)。Epic Fight が網を作るために遠く(y + 10000)で描かせる時は描かない
        // (重ねると骨の覚え直しで外套の骨が網になってしまう)
        if (over != null && !isReRender && !cloakPass && poseStack.last().pose().m31() < BAKE_Y) {
            software.bernie.geckolib.cache.object.BakedGeoModel cloak = software.bernie.geckolib.cache.GeckoLibCache.getBakedModels().get(geo(over));
            if (cloak != null) {
                net.minecraft.client.renderer.RenderType rt = getRenderType(animatable, texture(over), bufferSource, partialTick);
                cloakPass = true;
                try {
                    reRender(cloak, poseStack, bufferSource, animatable, rt, bufferSource.getBuffer(rt), partialTick, packedLight, packedOverlay, colour);
                } finally {
                    cloakPass = false;
                }
            }
        }
    }

    static ResourceLocation geo(String look) {
        return Mmmo.id("geo/gear/" + look + ".geo.json");
    }

    static ResourceLocation texture(String look) {
        return Mmmo.id("textures/item/gear/" + look + ".png");
    }

    /** 型ごとに共通の防具の形(tools/gen_armor_shared.py)。 */
    static ResourceLocation shapeGeo(String shape) {
        return Mmmo.id("geo/gear_shape/" + shape + ".geo.json");
    }

    /** 型ごとの形に合わせて塗った見た目の防具の絵(光る絵は _arm_glowmask)。 */
    static ResourceLocation armorTexture(String look) {
        return Mmmo.id("textures/item/gear/" + look + "_arm.png");
    }

    private static final class Model extends GeoModel<GearArmorItem> {
        private static String current(GeoRenderer<GearArmorItem> renderer) {
            ItemStack stack = renderer instanceof GeoArmorRenderer<?> r ? r.getCurrentStack() : null;
            return stack == null ? GearLooks.BASE : GearLooks.lookFor(stack);
        }

        /** 着ている部位の品の名前(防具の型の形を引く。GearLooks.armorShape)。 */
        @org.jetbrains.annotations.Nullable
        private static String shape(GeoRenderer<GearArmorItem> renderer) {
            if (!(renderer instanceof GeoArmorRenderer<?> r) || r.getCurrentSlot() == null) return null;
            String item = GearLooks.armorItem(r.getCurrentSlot());
            return item == null ? null : GearLooks.armorShape(current(renderer), item);
        }

        @Override
        public ResourceLocation getModelResource(GearArmorItem animatable, GeoRenderer<GearArmorItem> renderer) {
            // 外套を羽織っている鎧は肩の飾りの無い形(2026-11-26)
            boolean under = renderer instanceof GeoArmorRenderer<?> r && r.getCurrentStack() != null
                    && r.getCurrentSlot() == net.minecraft.world.entity.EquipmentSlot.CHEST && GearLooks.overlay(r.getCurrentStack()) != null;
            String shape = shape(renderer);
            if (shape != null) {    // 型ごとに共通の形(2026-12-08)
                ResourceLocation u = Mmmo.id("geo/gear_shape/" + shape + "_under.geo.json");
                if (under && software.bernie.geckolib.cache.GeckoLibCache.getBakedModels().containsKey(u)) return u;
                return shapeGeo(shape);
            }
            if (under) {
                ResourceLocation u = Mmmo.id("geo/gear/" + current(renderer) + "_under.geo.json");
                if (software.bernie.geckolib.cache.GeckoLibCache.getBakedModels().containsKey(u)) return u;
            }
            return geo(current(renderer));
        }

        @Override
        public ResourceLocation getTextureResource(GearArmorItem animatable, GeoRenderer<GearArmorItem> renderer) {
            return shape(renderer) != null ? armorTexture(current(renderer)) : texture(current(renderer));
        }

        @Override
        public ResourceLocation getModelResource(GearArmorItem animatable) {
            String s = GearLooks.armorShape(GearLooks.BASE, "armor");
            return s != null ? shapeGeo(s) : geo(GearLooks.BASE);
        }

        @Override
        public ResourceLocation getTextureResource(GearArmorItem animatable) {
            return GearLooks.armorShape(GearLooks.BASE, "armor") != null ? armorTexture(GearLooks.BASE) : texture(GearLooks.BASE);
        }

        @Override
        public ResourceLocation getAnimationResource(GearArmorItem animatable) {
            return NO_ANIMATION;
        }
    }
}
