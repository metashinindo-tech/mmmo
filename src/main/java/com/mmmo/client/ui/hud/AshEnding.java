package com.mmmo.client.ui.hud;

import com.mmmo.Mmmo;
import com.mmmo.ui.AshEndingTimeline;
import com.mmmo.world.AshEndingPayload;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;

/**
 * 灰に沈む王を倒した後の終わりの演出(依頼者の指示 2026-11-30「視点が段々遠くなって世界を一望できる画角まで広がって終わり」)。
 * 合図は world/AshEndingPayload、時間割とカメラの道筋は ui/AshEndingTimeline。
 * 画面だけのカメラ(防具立て。世界には出さない)を道筋に沿って動かし、上下の黒帯・語り・暗転・題名を一番上の層(LAYER)へ描く。
 * 演出の間は HUD・手・他の層を消し、歩く・攻撃する入力を止める。終わり・世界を離れた時・死んだ時に元へ戻す(RaidIntroHud と同じ戻し方)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class AshEnding {

    public static final ResourceLocation LAYER = Mmmo.id("ash_ending");
    /** 上下の黒帯の高さ(画面の高さの割合)、出入りの tick。 */
    private static final float BAR = 0.11F;
    private static final int BAR_IN = 30;
    /** 語りと題名の文字の倍率。 */
    private static final float LINE_SCALE = 1.25F, TITLE_SCALE = 2.6F, SUB_SCALE = 1.2F;
    /** 語りの後ろの暗がりの濃さ(0〜255)。 */
    private static final int SHADE = 110;

    private static long start = Long.MIN_VALUE;
    private static Vec3 king, eye;
    private static float kingYaw, eyeYaw, eyePitch;
    private static ArmorStand cam;
    private static CameraType savedType;
    private static boolean savedHide;

    private AshEnding() {}

    public static void start(AshEndingPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        restore(mc);
        king = new Vec3(p.x(), p.y(), p.z());
        kingYaw = p.yaw();
        eye = mc.player.getEyePosition();
        eyeYaw = mc.player.getYRot();
        eyePitch = mc.player.getXRot();
        start = mc.level.getGameTime();
        cam = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
        cam.setInvisible(true);
        cam.setNoGravity(true);
        savedType = mc.options.getCameraType();
        savedHide = mc.options.hideGui;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.hideGui = true;
        place(0F, true);
        mc.setCameraEntity(cam);
        com.mmmo.client.ui.menu.MapTexture.get();   // 終わりの地図の絵を今から作り始める(まだ地図を開いていない人の分。別の糸)
        // 地図の外は、地図の隅(沖の海)と同じ色(章の霧も同じに掛ける)
        sea = 0xFF000000 | com.mmmo.world.WorldMap.fogged(com.mmmo.world.WorldMap.rgb(0, 0),
                com.mmmo.world.Continent.regionAt(com.mmmo.world.WorldMap.MIN_X, com.mmmo.world.WorldMap.MIN_Z).ordinal(), com.mmmo.client.ClientQuests.get().chapter());
    }

    /** 地図の外を塗る色(地図の隅の海の色)。 */
    private static int sea = 0xFF000000;

    /** 演出の中か。 */
    public static boolean active() {
        return cam != null;
    }

    private static float age(Minecraft mc, float partial) {
        return mc.level == null ? 0F : (mc.level.getGameTime() - start) + partial;
    }

    private static double view(Minecraft mc) {
        return mc.options.getEffectiveRenderDistance() * 16.0;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (cam == null) return;
        if (mc.level == null || mc.player == null || cam.level() != mc.level) {
            cam = null;
            start = Long.MIN_VALUE;
            return;
        }
        float age = age(mc, 0F);
        if (AshEndingTimeline.done(age) || !mc.player.isAlive()) {
            restore(mc);
            return;
        }
        if (mc.getCameraEntity() != cam) mc.setCameraEntity(cam);
        mc.options.hideGui = true;
        place(age + 1F, false);
    }

    /** カメラを時間割の所へ(次の tick の所へ置き、前の所との間を描画が補う)。 */
    private static void place(float age, boolean first) {
        Minecraft mc = Minecraft.getInstance();
        double view = view(mc);
        Vec3 at = AshEndingTimeline.position(age, eye, king, kingYaw, view);
        Vec3 look = AshEndingTimeline.target(age, king, kingYaw, view).subtract(at);
        float cy = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90F;
        float cp = (float) (-(Mth.atan2(look.y, Math.sqrt(look.x * look.x + look.z * look.z)) * Mth.RAD_TO_DEG));
        if (age < AshEndingTimeline.LOOK) {
            // 初めは自分の向きから王の胸へ、ゆっくり振り向く
            float k = AshEndingTimeline.ease(age / AshEndingTimeline.LOOK);
            cy = Mth.rotLerp(k, eyeYaw, cy);
            cp = Mth.lerp(k, eyePitch, cp);
        }
        double y = at.y - cam.getEyeHeight();
        if (first) {
            cam.moveTo(at.x, y, at.z, cy, cp);
            cam.xo = at.x;
            cam.yo = y;
            cam.zo = at.z;
            cam.yRotO = cy;
            cam.xRotO = cp;
        } else {
            cam.xo = cam.getX();
            cam.yo = cam.getY();
            cam.zo = cam.getZ();
            cam.yRotO = cam.getYRot();
            cam.xRotO = cam.getXRot();
            cam.setPos(at.x, y, at.z);
            // 角度の補間が 360 を跨いで回らないように、前の値の近くへ寄せる
            cam.setYRot(cam.yRotO + Mth.wrapDegrees(cy - cam.yRotO));
            cam.setXRot(cp);
        }
        cam.setYHeadRot(cam.getYRot());
    }

    private static void restore(Minecraft mc) {
        if (cam != null) {
            if (mc.player != null) mc.setCameraEntity(mc.player);
            if (savedType != null) mc.options.setCameraType(savedType);
            mc.options.hideGui = savedHide;
        }
        cam = null;
        savedType = null;
        start = Long.MIN_VALUE;
    }

    /** 演出の間は、この層の他は描かない(HUD・チャット・ボスの帯・他MODの層)。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (cam != null && !LAYER.equals(event.getName())) event.setCanceled(true);
    }

    /** 演出の間は自分の体を描かない(初めはカメラが自分の目の所に居る)。 */
    @SubscribeEvent
    public static void onRenderPlayer(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre event) {
        if (cam != null && event.getEntity() == Minecraft.getInstance().player) event.setCanceled(true);
    }

    /** 演出の間は歩かない・跳ばない。 */
    @SubscribeEvent
    public static void onMove(MovementInputUpdateEvent event) {
        if (cam == null) return;
        var in = event.getInput();
        in.forwardImpulse = 0F;
        in.leftImpulse = 0F;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    /** 演出の間は攻撃・使う・拾うを止める。 */
    @SubscribeEvent
    public static void onInteract(InputEvent.InteractionKeyMappingTriggered event) {
        if (cam == null) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    /** 黒帯・語り・暗転・題名。 */
    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (cam == null || mc.level == null) return;
        float age = age(mc, delta.getGameTimeDeltaPartialTick(false));
        int w = g.guiWidth(), h = g.guiHeight();
        if (AshEndingTimeline.mapShown(age)) map(g, age, w, h);
        float barK = AshEndingTimeline.ease(Math.min(age, AshEndingTimeline.END - age) / BAR_IN);
        int bar = Math.round(h * BAR * barK);
        if (bar > 0) {
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
        }
        Font font = mc.font;
        for (int i = 0; i < AshEndingTimeline.LINES.length; i++) {
            float a = AshEndingTimeline.line(i, age);
            if (a <= 0.02F) continue;
            float y = h - bar - 18F * LINE_SCALE;
            // 明るい地面の上でも読めるように、文の後ろへ薄い暗がり
            g.fill(0, Math.round(y - 5), w, Math.round(y + font.lineHeight * LINE_SCALE + 4), ((int) (a * SHADE) << 24));
            centered(g, font, Component.translatable("mmmo.ash_king.end" + (i + 1)), w / 2F, y, LINE_SCALE, 0xE8E2D4, a);
        }
        float black = AshEndingTimeline.black(age);
        if (black > 0F) g.fill(0, 0, w, h, ((int) (black * 255) << 24));
        float t = AshEndingTimeline.title(age);
        if (t > 0.02F) {
            centered(g, font, Component.translatable("mmmo.ash_king.end_title"), w / 2F, h / 2F - 26F, TITLE_SCALE, 0xF2E6C8, t);
            centered(g, font, Component.translatable("mmmo.ash_king.end_sub"), w / 2F, h / 2F + 14F, SUB_SCALE, 0xA9B4C8, t);
        }
    }

    /**
     * 全体地図の絵を画面いっぱいに(王の所から大陸全体まで引いていく。ui/AshEndingTimeline.mapSpan・mapCenter)。
     * 絵がまだ出来ていなければ描かない(暗いまま題名が出る)。拡大は描く時の倍率で掛ける(なめらかに引くため)。
     */
    private static void map(GuiGraphics g, float age, int w, int h) {
        ResourceLocation tex = com.mmmo.client.ui.menu.MapTexture.get();
        if (tex == null) {
            g.fill(0, 0, w, h, 0xFF000000);
            return;
        }
        int size = com.mmmo.client.ui.menu.MapTexture.FLAT_SIZE;
        double full = com.mmmo.world.WorldMap.HALF * 2.0;
        double span = AshEndingTimeline.mapSpan(age, full);
        double[] c = AshEndingTimeline.mapCenter(age, king.x, king.z, com.mmmo.world.Continent.CX, com.mmmo.world.Continent.CZ);
        float scale = (float) (h * (1F - 2F * BAR) / (span / com.mmmo.client.ui.menu.MapTexture.FLAT_STEP));   // 画面の 1 単位あたりの絵の画素(上下の黒帯の間に収める)
        float u = (float) (com.mmmo.world.WorldMap.u(c[0]) * size), v = (float) (com.mmmo.world.WorldMap.v(c[1]) * size);
        g.fill(0, 0, w, h, sea);
        g.pose().pushPose();
        g.pose().translate(w / 2F, h / 2F, 0F);
        g.pose().scale(scale, scale, 1F);
        g.pose().translate(-u, -v, 0F);
        g.blit(tex, 0, 0, 0F, 0F, size, size, size, size);
        g.pose().popPose();
        float dim = AshEndingTimeline.mapDim(age);
        if (dim > 0F) g.fill(0, 0, w, h, ((int) (dim * 255) << 24));
    }

    /** 文を倍率 scale で真ん中に(濃さ alpha)。画面の幅に収まらない時は縮める。 */
    private static void centered(GuiGraphics g, Font font, Component text, float cx, float y, float scale, int rgb, float alpha) {
        int tw = font.width(text);
        float s = Math.min(scale, (g.guiWidth() - 16F) / Math.max(1, tw));
        int a = Mth.clamp((int) (alpha * 255), 4, 255);
        g.pose().pushPose();
        g.pose().translate(cx, y, 0F);
        g.pose().scale(s, s, 1F);
        g.drawString(font, text, -tw / 2, 0, (a << 24) | rgb, true);
        g.pose().popPose();
    }
}
