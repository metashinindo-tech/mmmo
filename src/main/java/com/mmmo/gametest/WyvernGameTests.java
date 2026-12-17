package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModItems;
import com.mmmo.mount.Mounts;
import com.mmmo.mount.WyvernEntity;
import com.mmmo.mount.WyvernRules;
import com.mmmo.mount.Wyverns;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 騎乗用のワイバーン(飛び方とスタミナの決まり・角笛で呼ぶと帰す・持ち主でなければ乗れない・傷を受けない・空ではしゃがんで降りられない・叩かれたら落ちる・乗り手が居なければ落ちる)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class WyvernGameTests {

    @GameTest(template = "empty", batch = "moth_swarm")
    public static void wyvernFlightRules(GameTestHelper helper) {
        double max = WyvernRules.STAMINA_MAX;
        // 羽ばたく(昇る・下を向かずに前へ)と減り、ダッシュで 2 倍。下を向いて前へ・無入力は滑空で減らない。地上で戻る
        T.check(WyvernRules.flapping(true, 0, 0F, false) && WyvernRules.flapping(false, 1, 0F, false), "羽ばたかない");
        T.check(!WyvernRules.flapping(false, 1, 40F, false) && !WyvernRules.flapping(false, 0, 0F, false), "滑空で羽ばたいた");
        T.near(WyvernRules.staminaStep(max, true, true, false, false), max - WyvernRules.FLAP_COST, 1e-9, "羽ばたきの減り");
        T.near(WyvernRules.staminaStep(max, true, true, true, false), max - 2 * WyvernRules.FLAP_COST, 1e-9, "ダッシュの減り");
        T.near(WyvernRules.staminaStep(300, true, false, false, false), 300, 1e-9, "滑空で減った");
        T.near(WyvernRules.staminaStep(300, false, false, false, true), 300 + WyvernRules.RECOVER, 1e-9, "地上で戻らない");
        T.near(WyvernRules.staminaStep(300, false, false, false, false), 300, 1e-9, "落ちている間に戻った");
        // 尽きたら疲れ、3 割まで戻ると治る。疲れている間は羽ばたけず、飛び立てない
        T.check(WyvernRules.tired(false, 0) && WyvernRules.tired(true, max * 0.2) && !WyvernRules.tired(true, max * 0.3), "疲れの決まり");
        T.check(!WyvernRules.flapping(true, 1, 0F, true), "疲れて羽ばたいた");
        T.check(WyvernRules.takesOff(true, true, false) && !WyvernRules.takesOff(true, false, false) && !WyvernRules.takesOff(true, true, true), "飛び立ちの決まり");
        // 空の速さ: 昇るキーで上へ、前で見ている向きへ、疲れたら昇るキーでも降りる、無入力は滑空で降りる
        Vec3 flat = new Vec3(0, 0, 1);
        T.check(WyvernRules.airTarget(flat, 0, true, false, false, 0F).y >= WyvernRules.ASCEND - 1e-9, "昇らない");
        Vec3 fwd = WyvernRules.airTarget(flat, 1, false, false, false, 0F);
        T.near(fwd.z, WyvernRules.FLY_SPEED, 1e-9, "前へ飛ぶ速さ");
        T.near(WyvernRules.airTarget(flat, 1, false, true, false, 0F).z, WyvernRules.DASH_SPEED, 1e-9, "ダッシュの速さ");
        T.check(WyvernRules.airTarget(flat, 1, true, false, true, 0F).y < 0, "疲れて昇った");
        T.near(WyvernRules.airTarget(flat, 0, false, false, false, 0F).y, -WyvernRules.GLIDE_FALL, 1e-9, "無入力で滑空しない");
        Vec3 down = Vec3.directionFromRotation(45F, 0F);
        T.check(WyvernRules.airTarget(down, 1, false, false, false, 45F).y < -WyvernRules.GLIDE_FALL, "下を向いても降りない");
        helper.succeed();
    }

    private static EntityMountEvent dismount(ServerPlayer p, WyvernEntity w) {
        EntityMountEvent e = new EntityMountEvent(p, w, w.level(), false);
        Wyverns.onDismount(e);
        return e;
    }

    @GameTest(template = "empty", batch = "moth_swarm", timeoutTicks = 200)
    public static void wyvernRideAndThrow(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "wyvern_owner");
        ServerPlayer other = T.fakePlayer(helper, "wyvern_other");
        p.getInventory().clearContent();
        p.getInventory().items.set(0, new ItemStack(ModItems.WYVERN_WHISTLE.get()));
        Mounts.TEST_OWNERS.put(p.getUUID(), p);
        BlockPos at = helper.absolutePos(new BlockPos(7, 9, 7));
        p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        WyvernEntity w = Wyverns.summon(p, at);
        T.check(w != null && w.isAlive() && Wyverns.active(p) == w && w.isNoGravity(), "ワイバーンを呼べない");
        // 傷を受けない(移動専用)。持ち主でなければ乗れない。持ち主は乗れる(乗っている間はスキルも攻撃も止まる)
        T.check(!w.hurt(helper.getLevel().damageSources().generic(), 5F) && w.getHealth() == w.getMaxHealth(), "ワイバーンが傷を受けた");
        w.interact(other, InteractionHand.MAIN_HAND);
        T.check(!w.hasPassenger(other), "他の人が乗れた");
        // 空(足の下に地面が無い)では、しゃがんで降りられない(テストの偽のプレイヤーは乗れないので、降りる時の合図を直に渡す)
        T.check(!w.nearGround(), "空に置けていない");
        p.setShiftKeyDown(true);
        T.check(dismount(p, w).isCanceled(), "空でしゃがんで降りた");
        p.setShiftKeyDown(false);
        T.check(!dismount(p, w).isCanceled(), "しゃがまずに降ろせない(帰す・落ちる時)");
        T.check(Mounts.shouldThrow(p, other, 1F), "叩かれても落ちない");
        double y0 = w.getY();
        helper.runAfterDelay(20, () -> {
            // 乗り手が居なければ(重力を切っていても)自分で落ちる。落ちても傷を受けない
            T.check(w.isAlive() && w.getY() < y0 - 1, "乗り手の居ないワイバーンが落ちない: " + (y0 - w.getY()));
            // もう一度吹くと帰る(テストの世界は本作の世界でないので、帰すだけ)
            Wyverns.whistle(p);
            T.check(Wyverns.active(p) == null && !w.isAlive(), "角笛で帰らない");
            // 角笛を手放すと帰る
            WyvernEntity w2 = Wyverns.summon(p, at);
            p.getInventory().clearContent();
            helper.runAfterDelay(25, () -> {
                T.check(w2 != null && !w2.isAlive() && Wyverns.active(p) == null, "角笛を手放しても帰らない");
                Mounts.TEST_OWNERS.remove(p.getUUID());
                helper.succeed();
            });
        });
    }

    /** 入手と強化(2026-11-22): 飛竜のレイドの報酬で角笛は 1 回だけ。カジノの景品に角笛。強化の品は段を上げ、上限で止まり、呼んだワイバーンに効く。 */
    @GameTest(template = "empty", batch = "moth_swarm", timeoutTicks = 100)
    public static void wyvernGetAndBoost(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "wyvern_boost");
        p.getInventory().clearContent();
        p.setData(com.mmmo.core.registry.ModAttachments.WYVERN, com.mmmo.mount.WyvernLog.NEW);
        // 決まり: 段で最大と速さが上がり、上限より上は無い
        T.near(WyvernRules.staminaMax(0), WyvernRules.STAMINA_MAX, 1e-9, "強化なしのスタミナ");
        T.check(WyvernRules.staminaMax(WyvernRules.MAX_LV) > WyvernRules.staminaMax(1) && WyvernRules.staminaMax(WyvernRules.MAX_LV + 3) == WyvernRules.staminaMax(WyvernRules.MAX_LV), "スタミナの段");
        Vec3 flat = new Vec3(0, 0, 1);
        T.near(WyvernRules.airTarget(flat, 1, false, false, false, 0F, WyvernRules.speedMul(2)).z, WyvernRules.FLY_SPEED * (1 + 2 * WyvernRules.SPEED_STEP), 1e-9, "強化の速さ");
        T.check(WyvernRules.staminaStep(WyvernRules.staminaMax(5) - 1, false, false, false, true, WyvernRules.staminaMax(5)) == WyvernRules.staminaMax(5), "強化した最大まで戻らない");
        // レイドの報酬: 1 回目は角笛、2 回目は無し
        T.check(Wyverns.raidWhistle(p) && Wyverns.hasWhistle(p), "レイドで角笛をもらえない");
        p.getInventory().clearContent();
        T.check(!Wyverns.raidWhistle(p) && !Wyverns.hasWhistle(p), "レイドの角笛を 2 回もらえた");
        // カジノの景品に角笛
        T.check(com.mmmo.casino.Casino.def().prizes().stream().anyMatch(z -> z.goods().item().equals(ModItems.WYVERN_WHISTLE.getId())), "カジノの景品に角笛が無い");
        // エイナルの店に強化の品(値段あり)
        var shop = com.mmmo.economy.Shops.LOADER.get(Mmmo.id("sky_rider"));
        T.check(shop != null && shop.items().stream().allMatch(e -> com.mmmo.economy.Shops.price(com.mmmo.core.balance.Baseline.data(), e) > 0) && shop.items().size() == 2, "竜乗りの店");
        // 強化の品: 使うと段が上がり、品が減る。呼んだワイバーンに効く。上限で止まり、品は減らない
        p.getInventory().clearContent();
        p.getInventory().items.set(0, new ItemStack(ModItems.WYVERN_STAMINA_FEED.get(), WyvernRules.MAX_LV + 1));
        p.getInventory().selected = 0;
        Mounts.TEST_OWNERS.put(p.getUUID(), p);
        BlockPos at = helper.absolutePos(new BlockPos(3, 2, 3));
        p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        WyvernEntity w = Wyverns.summon(p, at);
        T.check(w != null && w.staminaLv() == 0, "呼んだワイバーンの段");
        ModItems.WYVERN_STAMINA_FEED.get().use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
        T.check(Wyverns.log(p).staminaLv() == 1 && w.staminaLv() == 1 && w.staminaMax() == WyvernRules.staminaMax(1) && p.getMainHandItem().getCount() == WyvernRules.MAX_LV, "強化の品が効かない");
        for (int i = 1; i < WyvernRules.MAX_LV; i++) ModItems.WYVERN_STAMINA_FEED.get().use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
        ModItems.WYVERN_STAMINA_FEED.get().use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
        T.check(Wyverns.log(p).staminaLv() == WyvernRules.MAX_LV && p.getMainHandItem().getCount() == 1 && Wyverns.log(p).speedLv() == 0, "上限を超えた: " + Wyverns.log(p));
        Wyverns.recall(p);
        // 呼び直しても段は残る(人に付く)
        WyvernEntity again = Wyverns.summon(p, at);
        T.check(again != null && again.staminaLv() == WyvernRules.MAX_LV, "呼び直すと段が消える");
        Wyverns.recall(p);
        Mounts.TEST_OWNERS.remove(p.getUUID());
        helper.succeed();
    }
}
