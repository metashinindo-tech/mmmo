package com.mmmo.client.npc;

import com.mmmo.Mmmo;
import com.mmmo.npc.NpcEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * NPC の描画。形はマインクラフトのプレイヤーと同じ(腕 4 画素の npc と、腕 3 画素の npc_slim。依頼者の指示 2026-11-17)、動きは 1 つ(npc)、
 * 絵は人ごとの 64×64 の皮(textures/entity/npc/&lt;skin&gt;.png)。細い腕の人の一覧は assets/mmmo/npc_slim.json。どれも tools/gen_npc_skins.py が書く。
 */
public class NpcRenderer extends GeoEntityRenderer<NpcEntity> {

    private static final ResourceLocation SLIM_GEO = Mmmo.id("geo/entity/npc_slim.geo.json");
    private static java.util.Set<String> slim;

    /** 細い腕の人の一覧(初めて使う時に読む)。 */
    private static java.util.Set<String> slim() {
        if (slim != null) return slim;
        java.util.Set<String> out = new java.util.HashSet<>();
        try {
            var res = net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(Mmmo.id("npc_slim.json"));
            if (res.isPresent()) try (var r = res.get().openAsReader()) {
                for (var e : com.google.gson.JsonParser.parseReader(r).getAsJsonArray()) out.add(e.getAsString());
            }
        } catch (Exception ex) {
            Mmmo.LOGGER.warn("npc_slim.json を読めない: {}", ex.toString());
        }
        slim = out;
        return out;
    }

    public NpcRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(Mmmo.id("npc"), true) {
            @Override
            public ResourceLocation getModelResource(NpcEntity e) {
                return slim().contains(e.skin()) ? SLIM_GEO : super.getModelResource(e);
            }

            @Override
            public ResourceLocation getTextureResource(NpcEntity e) {
                return Mmmo.id("textures/entity/npc/" + e.skin() + ".png");
            }
        });
        this.shadowRadius = 0.4F;
    }
}
