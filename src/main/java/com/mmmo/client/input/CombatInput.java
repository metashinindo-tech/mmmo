package com.mmmo.client.input;

import com.mmmo.Mmmo;
import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.skill.UseSkillPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * スキル発動の入力(強攻撃は廃止: 依頼者の決定 2026-11-12)。武器を持っている間、スキル発動のキー(HEAVY。既定は右クリック = 「使う」と同じ)を押すと、
 * スキル変更のキーで選んでいる枠(SkillSelect)のスキルを使う合図を送る。押し続けても 1 回だけ(離すまで次は出ない)。
 * キーはバニラの操作設定(本作の欄「スキル発動」)で変えられる。キーの名前は前の強攻撃のまま(プレイヤーの設定を引き継ぐ)。
 * 「使う」と同じキーの時は「使う」を横取りし、別のキーの時は「使う」に触らない。使えるかどうかはサーバー(SkillRunner)が決める。
 * 話しかける・開けるを優先する相手(敵ではない実体、扉や箱など)を見ている時は、いつもの「使う」をそのまま通す。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class CombatInput {

    /** スキル発動より「使う」を優先するブロック(扉・ボタンなど)。箱などブロックエンティティを持つ物は、タグに無くても優先する。 */
    public static final TagKey<Block> USE_BEFORE_HEAVY = TagKey.create(Registries.BLOCK, Mmmo.id("use_before_heavy"));

    /** 「使う」と同じキーでも重なり扱いにしない(同じキーが既定のため)。他のキーとの重なりも出さない。 */
    private static final IKeyConflictContext NO_CONFLICT = new IKeyConflictContext() {
        @Override
        public boolean isActive() {
            return KeyConflictContext.IN_GAME.isActive();
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return false;
        }
    };

    /** スキル発動のキー(既定は右クリック。名前は前の強攻撃のキーのまま)。 */
    public static final KeyMapping HEAVY = new KeyMapping("key.mmmo.heavy", NO_CONFLICT, InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_RIGHT, SkillKeys.CATEGORY);

    private static boolean holding;
    /** 弓の溜め射ちで左クリックを押しているか(BowCharge。依頼者の指示 2026-11-17)。 */
    private static boolean drawing;
    /** 巨き拳の攻撃で左クリックを押していたか(押した時に 1 回だけ送る。2026-11-26)。 */
    private static boolean punching;
    /** 巨き拳の左を押し続けている tick。これだけ押し続けたら連打にし、その後は RAPID_EVERY tick ごとに 1 発(サーバーの間 RAPID_BUSY と同じ)。 */
    private static int punchHeld;
    public static final int RAPID_AFTER = 8, RAPID_EVERY = 3;

    private CombatInput() {}

    /** スキル発動のキーが「使う」と同じキーか。 */
    private static boolean sharesUseKey(Minecraft mc) {
        return HEAVY.getKey().equals(mc.options.keyUse.getKey());
    }

    private static boolean holdsWeapon(Minecraft mc) {
        return mc.player != null && mc.player.getMainHandItem().getItem() instanceof WeaponItem && !mc.player.isSpectator();
    }

    @SubscribeEvent
    public static void onUseKey(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        // 巨き拳が出ている間: バニラの左クリック(殴り・壊す)は出さない。拳の攻撃は onTick で送る
        if (event.isAttack() && event.getHand() == InteractionHand.MAIN_HAND && com.mmmo.skill.summon.GiantFists.owned(mc.player)) {
            event.setSwingHand(false);
            event.setCanceled(true);
            return;
        }
        if (!sharesUseKey(mc)) return;
        if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND || mc.player == null || mc.level == null) return;
        if (!holdsWeapon(mc)) return;
        if (usesFirst(mc)) return;
        event.setSwingHand(false);
        event.setCanceled(true);
        if (!holding) {
            holding = true;
            ThirdPersonAim.beforeSkill();
            PacketDistributor.sendToServer(new UseSkillPayload(SkillSelect.selected()));
        }
    }

    /** 見ている相手が「使う」を優先する物か。 */
    private static boolean usesFirst(Minecraft mc) {
        HitResult hit = mc.hitResult;
        if (hit instanceof EntityHitResult e) return !(e.getEntity() instanceof Enemy);
        if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
            BlockState state = mc.level.getBlockState(b.getBlockPos());
            return state.is(USE_BEFORE_HEAVY) || state.getBlock() instanceof BaseEntityBlock;
        }
        return false;
    }

    private static boolean attackHeld(Minecraft mc) {
        if (mc.options.keyAttack.isDown()) return true;
        var key = mc.options.keyAttack.getKey();
        long window = mc.getWindow().getWindow();
        return switch (key.getType()) {
            case MOUSE -> org.lwjgl.glfw.GLFW.glfwGetMouseButton(window, key.getValue()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            case KEYSYM -> com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, key.getValue());
            default -> false;
        };
    }

    /** 離した(または画面を開いた)ら、次の押下を受け付ける。 */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        // 巨き拳: 拳が出ている間の左クリックは拳の攻撃(押した時に 1 回。Epic Fight が攻撃のキーの状態を戻すので割り当てを直に読む)
        boolean fists = mc.player != null && !mc.player.isSpectator() && mc.getConnection() != null && com.mmmo.skill.summon.GiantFists.owned(mc.player);
        boolean punchDown = fists && mc.screen == null && attackHeld(mc);
        if (punchDown && !punching) PacketDistributor.sendToServer(new com.mmmo.skill.summon.FistAttackPayload(ThirdPersonAim.aimYaw(mc), false));
        // 押し続けると連打(依頼者の決定 2026-11-27「左長押し」): RAPID_AFTER tick を過ぎたら RAPID_EVERY tick ごとに送る
        punchHeld = punchDown ? punchHeld + 1 : 0;
        if (punchHeld >= RAPID_AFTER && (punchHeld - RAPID_AFTER) % RAPID_EVERY == 0)
            PacketDistributor.sendToServer(new com.mmmo.skill.summon.FistAttackPayload(ThirdPersonAim.aimYaw(mc), true));
        punching = punchDown;
        // 弓の溜め射ち: 左クリックを押したら引き絞り、離したら放つ(判定はサーバー)
        boolean bow = mc.player != null && !mc.player.isSpectator() && WeaponItem.is(mc.player.getMainHandItem(), WeaponItem.Kind.BOW) && mc.getConnection() != null && !fists;
        // Epic Fight が攻撃のキーの状態を戻すので、割り当て(マウスのボタンかキー)をウィンドウから直に読む(弓の通常攻撃が出ない: 2026-11-20)
        boolean attackDown = bow && mc.screen == null && attackHeld(mc);
        if (attackDown && !drawing) {
            drawing = true;
            ThirdPersonAim.beforeSkill();
            PacketDistributor.sendToServer(new com.mmmo.combat.weapon.BowDrawPayload(true));
        } else if (!attackDown && drawing) {
            drawing = false;
            if (mc.getConnection() != null) PacketDistributor.sendToServer(new com.mmmo.combat.weapon.BowDrawPayload(false));
        }
        boolean shared = sharesUseKey(mc);
        // 別のキーの時: 押した合図はここで送る(扉などを見ていてもスキル)
        if (!shared && !holding && HEAVY.isDown() && mc.screen == null && holdsWeapon(mc) && mc.getConnection() != null) {
            holding = true;
            ThirdPersonAim.beforeSkill();
            PacketDistributor.sendToServer(new UseSkillPayload(SkillSelect.selected()));
        }
        if (!holding) return;
        boolean down = shared ? mc.options.keyUse.isDown() : HEAVY.isDown();
        if (mc.player == null || !down || mc.screen != null) holding = false;
    }

    @EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {}

        @SubscribeEvent
        public static void onRegister(RegisterKeyMappingsEvent event) {
            event.register(HEAVY);
        }
    }
}
