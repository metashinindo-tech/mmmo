package com.mmmo.client.input;

import com.mmmo.Mmmo;
import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.core.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import yesman.epicfight.api.client.camera.EpicFightCameraAPI;

/**
 * 三人称の狙い(依頼者の指示 2026-11-15「弓とか魔法が三人称だと狙いづらい」)。
 * <ul>
 *   <li>三人称(後ろから)で武器を持つ間、画面の真ん中に照準を描く(白い十字と黒い縁。敵に重なると赤)。バニラと Epic Fight の照準はその間消す</li>
 *   <li>弓と杖は三人称で肩越しの視点になる(WeaponTypes の zoomInType。Epic Fight の視点の設定が「狙う時」(既定)か「いつも」の時)</li>
 *   <li>弓と杖を持つ間は毎 tick、それ以外の武器はスキルを撃つ時に、体の向きを照準の先(ロックオン中はその敵)へ合わせる。
 *       肩越しの視点では体と視点の向きが別で、攻撃の動きの間は体が回らないため、撃つ向きが照準とずれていた</li>
 *   <li>撃つ側の補助はサーバーの MagicBolt.assist(照準から 5 度の内の敵へ寄せる)</li>
 * </ul>
 * Epic Fight は必須なので直に参照する。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class ThirdPersonAim {

    public static final ResourceLocation LAYER = Mmmo.id("third_person_crosshair");
    /** 照準の先がこれより近い(視点と体の間の壁など)時は合わせない。 */
    private static final double MIN_AIM_DIST = 2.0;

    private ThirdPersonAim() {}

    static boolean thirdPerson(Minecraft mc) {
        return mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK;
    }

    static boolean ranged(ItemStack stack) {
        return WeaponItem.is(stack, WeaponItem.Kind.BOW) || WeaponItem.is(stack, WeaponItem.Kind.STAFF);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.isPaused() || !thirdPerson(mc) || !ranged(mc.player.getMainHandItem())) return;
        align(mc, false);
    }

    /** スキルを撃つ直前(三人称なら、体の向きを照準へ合わせてすぐサーバーへ送る)。 */
    public static void beforeSkill() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && thirdPerson(mc)) align(mc, true);
    }

    /**
     * 狙う向き(度)。三人称は照準の先(ロックオン中はその敵)、近すぎる・無い時は視点の向き、一人称は見ている向き。体は回さない(巨き拳。2026-11-26)。
     */
    public static float aimYaw(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) return 0F;
        if (!thirdPerson(mc)) return p.getYRot();
        EpicFightCameraAPI cam = EpicFightCameraAPI.getInstance();
        LivingEntity lock = cam.isLockingOnTarget() ? cam.getFocusingEntity() : null;
        HitResult hit = cam.getCrosshairHitResult();
        Vec3 target = lock != null && lock.isAlive() ? lock.getBoundingBox().getCenter() : hit != null ? hit.getLocation() : null;
        float camYaw = cam.isTPSMode() ? cam.getCameraYRot() : p.getYRot();
        if (target == null) return camYaw;
        Vec3 to = target.subtract(p.getEyePosition());
        if (to.x * to.x + to.z * to.z < MIN_AIM_DIST * MIN_AIM_DIST) return camYaw;
        return (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90F;
    }

    private static void align(Minecraft mc, boolean send) {
        LocalPlayer p = mc.player;
        EpicFightCameraAPI cam = EpicFightCameraAPI.getInstance();
        Vec3 eye = p.getEyePosition();
        Vec3 target;
        LivingEntity lock = cam.isLockingOnTarget() ? cam.getFocusingEntity() : null;
        if (lock != null && lock.isAlive()) target = lock.getBoundingBox().getCenter();
        else {
            HitResult hit = cam.getCrosshairHitResult();
            if (hit == null) return;
            target = hit.getLocation();
        }
        Vec3 to = target.subtract(eye);
        if (to.lengthSqr() < MIN_AIM_DIST * MIN_AIM_DIST) return;
        float yRot = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90F;
        float xRot = (float) -(Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)) * Mth.RAD_TO_DEG);
        // 角度の巻き(−180〜180)で yRotO との差が跳ねないよう、今の向きからの差で足す
        yRot = p.getYRot() + Mth.wrapDegrees(yRot - p.getYRot());
        p.setYRot(yRot);
        p.setXRot(Mth.clamp(xRot, -90F, 90F));
        p.setYHeadRot(yRot);
        if (send && mc.getConnection() != null) mc.getConnection().send(new ServerboundMovePlayerPacket.Rot(p.getYRot(), p.getXRot(), p.onGround()));
    }

    /** 三人称で武器を持つ間は、バニラ(と Epic Fight の肩越しの視点)の照準を消して、ここで描く(色を反転する照準は灰色の石の上で見えなかった)。 */
    @SubscribeEvent
    public static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.CROSSHAIR) && shows(Minecraft.getInstance())) event.setCanceled(true);
    }

    static boolean shows(Minecraft mc) {
        return mc.player != null && !mc.options.hideGui && mc.screen == null && thirdPerson(mc) && !mc.player.isSpectator()
                && mc.player.getMainHandItem().getItem() instanceof WeaponItem;
    }

    /** 三人称の照準: 白い十字に黒い縁、真ん中の点。照準の先が敵なら赤。 */
    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!shows(mc)) return;
        HitResult hit = EpicFightCameraAPI.getInstance().getCrosshairHitResult();
        boolean enemy = hit instanceof EntityHitResult e && e.getEntity() instanceof Enemy;
        int color = enemy ? 0xFFFF5050 : 0xFFFFFFFF, edge = 0xC0000000;
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        // 縁(黒)→ 線(白)。腕は真ん中から GAP 空けて LEN の長さ
        for (int pass = 0; pass < 2; pass++) {
            int o = pass == 0 ? 1 : 0, c = pass == 0 ? edge : color;
            g.fill(cx - GAP - LEN - o, cy - o, cx - GAP + o, cy + 1 + o, c);
            g.fill(cx + 1 + GAP - o, cy - o, cx + 1 + GAP + LEN + o, cy + 1 + o, c);
            g.fill(cx - o, cy - GAP - LEN - o, cx + 1 + o, cy - GAP + o, c);
            g.fill(cx - o, cy + 1 + GAP - o, cx + 1 + o, cy + 1 + GAP + LEN + o, c);
            g.fill(cx - o, cy - o, cx + 1 + o, cy + 1 + o, c);
        }
    }

    private static final int GAP = 2, LEN = 4;
}
