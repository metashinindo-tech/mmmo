package com.mmmo.client;

import com.mmmo.Mmmo;
import com.mmmo.desaria.DesariaLooks;
import com.mmmo.desaria.Desarias;
import com.mmmo.desaria.Form;
import com.mmmo.desaria.Wish;
import com.mmmo.loot.GearArmorItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;

/**
 * 鎧装型を纏っている人の防具の形(依頼者の決定 2026-11-14): Fantasy Armor の組の geo を GeckoLib で描く。
 * どの組かは持ち主ごと(`DesariaLooks.set`)。下地と染めの絵は `GearArmorItem.getArmorTexture` と `GearModels` の色。
 */
public final class DesariaArmorRenderer extends GeoArmorRenderer<GearArmorItem> {

    /** 動きは持たない(空の動きの表)。 */
    private static final ResourceLocation NO_ANIMATION = Mmmo.id("animations/desaria_armor.animation.json");

    public DesariaArmorRenderer() {
        super(new Model());
    }

    /** 本作の防具は革と同じ「染められる防具」なので、GeckoLib が革の色を掛けないよう白にする(染めは 2 枚目の層の絵で付ける)。 */
    @Override
    public software.bernie.geckolib.util.Color getRenderColor(GearArmorItem animatable, float partialTick, int packedLight) {
        return software.bernie.geckolib.util.Color.WHITE;
    }

    /** 次元の狭間がくぐる間は切って描く(client/fx/ArmorRiftFx)。 */
    @Override
    public void actuallyRender(com.mojang.blaze3d.vertex.PoseStack poseStack, GearArmorItem animatable, software.bernie.geckolib.cache.object.BakedGeoModel model,
                               net.minecraft.client.renderer.RenderType renderType, net.minecraft.client.renderer.MultiBufferSource bufferSource,
                               com.mojang.blaze3d.vertex.VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        super.actuallyRender(poseStack, animatable, model, renderType, bufferSource, com.mmmo.client.fx.ArmorRiftFx.wrap(buffer), isReRender, partialTick, packedLight, packedOverlay, colour);
    }

    /** 狭間がくぐる間に、狭間より下を描く元の防具の形(ClientHooks.desariaArmorProvider が渡す)。 */
    public GearArmorRenderer under;
    private net.minecraft.world.item.ItemStack lastStack = net.minecraft.world.item.ItemStack.EMPTY;
    private net.minecraft.world.entity.EquipmentSlot lastSlot;
    private net.minecraft.client.model.HumanoidModel<?> lastBase;

    @Override
    public void prepForRender(Entity entity, net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.EquipmentSlot slot, net.minecraft.client.model.HumanoidModel<?> baseModel) {
        super.prepForRender(entity, stack, slot, baseModel);
        lastStack = stack;
        lastSlot = slot;
        lastBase = baseModel;
    }

    /** 狭間がくぐる間: 下は元の防具、上はデザリアの鎧(依頼者の指示 2026-11-25)。 */
    @Override
    public void renderToBuffer(com.mojang.blaze3d.vertex.PoseStack poseStack, com.mojang.blaze3d.vertex.VertexConsumer buffer, int packedLight, int packedOverlay, int colour) {
        Entity e = getCurrentEntity();
        float partial = net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        double y = e == null ? Double.NaN : com.mmmo.client.fx.ArmorRiftFx.cut(e, partial);
        if (Double.isNaN(y)) {
            super.renderToBuffer(poseStack, buffer, packedLight, packedOverlay, colour);
            return;
        }
        if (under != null && !lastStack.isEmpty() && lastSlot != null && lastBase != null) {
            under.prepForRender(e, lastStack, lastSlot, lastBase);
            com.mmmo.client.fx.ArmorRiftFx.begin(y, false);
            try {
                under.renderToBuffer(poseStack, buffer, packedLight, packedOverlay, colour);
            } finally {
                com.mmmo.client.fx.ArmorRiftFx.end();
            }
        }
        com.mmmo.client.fx.ArmorRiftFx.begin(y, true);
        try {
            super.renderToBuffer(poseStack, buffer, packedLight, packedOverlay, colour);
        } finally {
            com.mmmo.client.fx.ArmorRiftFx.end();
        }
    }

    /** 纏っている人の組。纏っていなければ null。 */
    public static String setOf(Entity entity) {
        if (!(entity instanceof LivingEntity wearer) || Desarias.manifestForm(wearer) != Form.ARMOR) return null;
        Wish w = Desarias.manifestWish(wearer);
        return w == null ? null : DesariaLooks.set(wearer.getUUID(), w);
    }

    private static final class Model extends GeoModel<GearArmorItem> {
        private static final String FALLBACK = DesariaLooks.POOLS.get(Wish.STRIKE).get(0);

        private static String current(GeoRenderer<GearArmorItem> renderer) {
            String set = renderer instanceof GeoArmorRenderer<?> r ? setOf(r.getCurrentEntity()) : null;
            return set == null ? FALLBACK : set;
        }

        @Override
        public ResourceLocation getModelResource(GearArmorItem animatable, GeoRenderer<GearArmorItem> renderer) {
            return DesariaLooks.geo(current(renderer));
        }

        @Override
        public ResourceLocation getTextureResource(GearArmorItem animatable, GeoRenderer<GearArmorItem> renderer) {
            Entity e = renderer instanceof GeoArmorRenderer<?> r ? r.getCurrentEntity() : null;
            return e == null ? DesariaLooks.texture(current(renderer)) : DesariaArmorDye.texture(current(renderer), DesariaLooks.color(e.getUUID()));
        }

        @Override
        public ResourceLocation getModelResource(GearArmorItem animatable) {
            return DesariaLooks.geo(FALLBACK);
        }

        @Override
        public ResourceLocation getTextureResource(GearArmorItem animatable) {
            return DesariaLooks.texture(FALLBACK);
        }

        @Override
        public ResourceLocation getAnimationResource(GearArmorItem animatable) {
            return NO_ANIMATION;
        }
    }
}
