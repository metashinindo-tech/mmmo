package com.mmmo.client.ui.hud;

import com.mmmo.ui.UiLayout;
import com.mmmo.Mmmo;
import com.mmmo.core.config.ClientConfig;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.List;
import java.util.Set;

/**
 * 専用HUD。部品(HudElement)を順に描く。部品を足す時は ELEMENTS に足し、それが置き換えるバニラ・他MODの表示を REPLACED に足す。
 * 置き換える表示は ID で止める(Epic Fight と Iron's Spells の HUD は、どちらも NeoForge の層として登録されている。jar で確認済み)。
 * 設定 customHud = false で、全部を元の表示へ戻せる。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class Hud {

    public static final ResourceLocation LAYER = Mmmo.id("hud");
    /** 本作の段の高さを確保する層(バニラの体力の層の直前)。 */
    public static final ResourceLocation ROWS_LAYER = Mmmo.id("hud_rows");

    private static final List<HudElement> ELEMENTS = List.of(new VitalsHud(), new StatusHud(), new SkillBarHud(), new QuestTrackerHud(), new MinimapHud(), new WalletHud(), new PartyHud(), new PuppetHud(), new DownedHud(), new BannerHud(), new TownTitleHud(), new BossGuideHud(), new BuildModeHud(), new MountHud(), new WyvernHud(), new SlotHud(), new TableHud(), new PachinkoHud(), new SlotFxHud(), new CasinoWinHud(), new SceneHud(), new ToastHud());

    /**
     * 専用HUDが置き換える表示: バニラの体力・効果の印・防具・空腹(空腹の仕組みは止めてある。playerclass/NoHunger)・経験値の帯と数字(本作のレベルに置き換え)、
     * Epic Fight のスタミナ、Iron's Spells のマナ。ボスの帯は BossBarHud。
     */
    private static final Set<ResourceLocation> REPLACED = Set.of(
            VanillaGuiLayers.PLAYER_HEALTH,
            VanillaGuiLayers.EFFECTS,
            VanillaGuiLayers.ARMOR_LEVEL,
            VanillaGuiLayers.FOOD_LEVEL,
            VanillaGuiLayers.EXPERIENCE_BAR,
            VanillaGuiLayers.EXPERIENCE_LEVEL,
            ResourceLocation.fromNamespaceAndPath("epicfight", "stamina_bar"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_overlay"));

    private Hud() {}

    private static boolean enabled() {
        return ClientConfig.CUSTOM_HUD.get();
    }

    /** 会話と店の間は、話す人と紙だけを見せる(依頼者の選び 2026-12-24)。 */
    public static boolean quiet() {
        var screen = Minecraft.getInstance().screen;
        return screen instanceof com.mmmo.client.ui.DialogueScreen || screen instanceof com.mmmo.client.ui.ShopScreen;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled() || mc.options.hideGui || mc.player == null || mc.player.isSpectator() || quiet()) return;
        for (HudElement element : ELEMENTS) element.render(g, mc, delta);
    }

    /** ホットバーの上の段の下から上までの高さ。バニラの空気の泡・乗り物の体力・持ち物の名前を、これより上へ押し上げる。 */
    public static final int ROW_HEIGHT = UiLayout.HOTBAR_H + UiLayout.VITALS_GAP + UiLayout.LEVEL_H + 2;

    /** バニラの体力の層の直前に呼ぶ(ClientSetup): 左右の高さを本作の段の上まで上げる。 */
    public static void reserveRows(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled() || mc.options.hideGui) return;
        mc.gui.leftHeight = Math.max(mc.gui.leftHeight, ROW_HEIGHT);
        mc.gui.rightHeight = Math.max(mc.gui.rightHeight, ROW_HEIGHT);
    }

    /** 会話と店の間に隠す層(持ち物の枠・照準など。知らせとチャットは残す)。 */
    private static final Set<ResourceLocation> QUIET = Set.of(VanillaGuiLayers.HOTBAR, VanillaGuiLayers.CROSSHAIR, VanillaGuiLayers.SELECTED_ITEM_NAME, VanillaGuiLayers.JUMP_METER,
            VanillaGuiLayers.VEHICLE_HEALTH, VanillaGuiLayers.AIR_LEVEL, HotbarFrameHud.LAYER, com.mmmo.client.input.ThirdPersonAim.LAYER);

    /** 自分の馬に乗っている間に MountHud が置き換える表示: バニラの跳ぶ力の帯と乗り物の体力(馬は傷を受けない)。 */
    private static final Set<ResourceLocation> REPLACED_ON_MOUNT = Set.of(VanillaGuiLayers.JUMP_METER, VanillaGuiLayers.VEHICLE_HEALTH);

    @SubscribeEvent
    public static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (!enabled()) return;
        if (REPLACED.contains(event.getName()) || quiet() && QUIET.contains(event.getName())) event.setCanceled(true);
        else if (REPLACED_ON_MOUNT.contains(event.getName()) && Minecraft.getInstance().player != null
                && (Minecraft.getInstance().player.getVehicle() instanceof com.mmmo.mount.MountEntity
                || Minecraft.getInstance().player.getVehicle() instanceof com.mmmo.mount.WyvernEntity)) event.setCanceled(true);
    }
}
