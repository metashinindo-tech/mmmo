package com.mmmo.client;

import com.mmmo.Mmmo;
import com.mmmo.desaria.DesariaLooks;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import yesman.epicfight.api.client.event.EpicFightClientEventHooks;

/**
 * 鎧装型の染め(依頼者の決定 2026-11-14: 組も色も個体ごと)。Fantasy Armor の下地の絵に、染めの層の絵を持ち主の色で掛けて重ねた 1 枚を、
 * 実行中にメモリの中だけで作る(絵を jar に入れない・配らない)。Epic Fight は形を作った時の絵を全部の層に使うので、
 * 「鎧の絵の差し替え」の合図(AnimatedArmorTextureEvent)でこの 1 枚を渡す。
 */
public final class DesariaArmorDye {

    private static final Map<String, ResourceLocation> MADE = new HashMap<>();

    private DesariaArmorDye() {}

    /** 組と色の 1 枚(無ければ作る)。作れない時は下地の絵。描画の糸から呼ぶ。 */
    public static ResourceLocation texture(String set, int rgb) {
        String key = set + "_" + String.format("%06x", rgb & 0xFFFFFF);
        ResourceLocation done = MADE.get(key);
        if (done != null) return done;
        ResourceLocation id = Mmmo.id("desaria_dye/" + key);
        try {
            var rm = Minecraft.getInstance().getResourceManager();
            NativeImage base;
            try (InputStream in = rm.open(DesariaLooks.texture(set))) {
                base = NativeImage.read(in);
            }
            var overlayRes = rm.getResource(DesariaLooks.overlay(set));
            if (overlayRes.isPresent()) {
                try (InputStream in = overlayRes.get().open(); NativeImage over = NativeImage.read(in)) {
                    blend(base, over, rgb);
                }
            }
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(base));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("鎧装型の染めの絵を作れない: {}", key, e);
            id = DesariaLooks.texture(set);
        }
        MADE.put(key, id);
        return id;
    }

    /** 染めの層(色を掛けた物)を下地へ重ねる。NativeImage の画素は ABGR。 */
    static void blend(NativeImage base, NativeImage over, int rgb) {
        int w = Math.min(base.getWidth(), over.getWidth()), h = Math.min(base.getHeight(), over.getHeight());
        int cr = rgb >> 16 & 0xFF, cg = rgb >> 8 & 0xFF, cb = rgb & 0xFF;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int o = over.getPixelRGBA(x, y);
            int oa = o >>> 24 & 0xFF;
            if (oa == 0) continue;
            int ob = o >> 16 & 0xFF, og = o >> 8 & 0xFF, or = o & 0xFF;
            or = or * cr / 255; og = og * cg / 255; ob = ob * cb / 255;
            int b = base.getPixelRGBA(x, y);
            int ba = b >>> 24 & 0xFF, bb = b >> 16 & 0xFF, bg = b >> 8 & 0xFF, br = b & 0xFF;
            int r = (or * oa + br * (255 - oa)) / 255, g = (og * oa + bg * (255 - oa)) / 255, bl = (ob * oa + bb * (255 - oa)) / 255;
            int a = Math.max(ba, oa);
            base.setPixelRGBA(x, y, a << 24 | bl << 16 | g << 8 | r);
        }
    }

    /** 資源の読み直しで作り直す(作った絵の番号だけを捨てる。古い絵は TextureManager が持ったまま上書きされる)。 */
    public static void clear() {
        MADE.clear();
    }

    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> EpicFightClientEventHooks.Render.ANIMATED_ARMOR_TEXTURE.registerEvent(e -> {
                String set = DesariaArmorRenderer.setOf(e.getLivingEntity());
                if (set != null && e.getItemStack().getItem() instanceof com.mmmo.loot.GearArmorItem)
                    e.setResultLocation(texture(set, DesariaLooks.color(e.getLivingEntity().getUUID())));
            }));
        }
    }
}
