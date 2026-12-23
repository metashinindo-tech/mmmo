package com.mmmo.client.input;

import com.mmmo.Mmmo;
import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.core.config.ClientConfig;
import com.mojang.blaze3d.platform.InputConstants;
import io.redspace.ironsspellbooks.player.KeyMappings;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.glfw.GLFW;
import yesman.epicfight.client.input.EpicFightKeyMappings;

/**
 * 操作の初期の割り当て(指示書「視点・操作」)。バニラと Epic Fight のキーの初期値を、最初の1回だけ本作の配置へ書き換える。
 * 以後はプレイヤーのキー設定を尊重する(設定の controlsVersion に済みの版を残す)。配置を足す時は VERSION を上げ、その版の分だけ適用する。
 * 版1: ガード = R、回避 = 左Shift、スニーク = 左Alt、Epic Fight のモード切替 = 割り当てなし、視点 = 三人称。
 * 版2: スキル 1〜4 と必殺技 Q(SkillKeys)のため、バニラのホットバー 1〜4 と「捨てる」(Q)を割り当てなしにする。
 *     Iron's Spells の呪文の輪(R)・呪文書で唱える(V)・呪文の列の切替(左Alt)も割り当てなし(呪文はスキル枠で使うため。R はガードと重なる)。
 * 版3: 本作のメニュー(MenuKeys: 状態 C・依頼 J・地図 M)のため、バニラの「ホットバーを保存」(C)を割り当てなし。
 * 版4: 本作の武器(WeaponItem)を Epic Fight の「戦闘の道具」(ingame.combat_preferred_items)に入れる。
 *     入れないと、Epic Fight は照準がブロック(地面など)に当たっている時に攻撃の動きを出さない(LocalPlayerPatch.canPlayAttackAnimation)。
 * 版6: P2b で増えた武器(槍・短剣・弓)を Epic Fight の「戦闘の道具」に足す(武器を足した時は、版を上げてここを通す)。
 * 版5: 本作のメニューの仲間の頁(P)のため、バニラの「ソーシャル」(P)を割り当てなし。
 * 版7: Epic Fight の「武器の固有技」(既定は攻撃と同じ左クリック)を割り当てなし。同じキーだと Epic Fight は長押しと見分けるため、
 *     攻撃を釦を離した時に出し、長く押すと攻撃が出ない(ControlEngine.maybeAttack)。本作は固有技を使わない(2026-12-23)。別のキーへ変えてある人の設定には触らない。
 * 強攻撃は「使う」キー(右クリック)の長押し(CombatInput)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class ControlLayout {

    /** 今の配置の版。 */
    public static final int VERSION = 7;

    private static boolean done;

    private ControlLayout() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (done) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options == null) return;
        done = true;
        int applied = ClientConfig.CONTROLS_VERSION.get();
        if (applied >= VERSION) return;
        if (applied < 1) {
            set(EpicFightKeyMappings.GUARD, GLFW.GLFW_KEY_R);
            set(EpicFightKeyMappings.DODGE, GLFW.GLFW_KEY_LEFT_SHIFT);
            EpicFightKeyMappings.SWITCH_MODE.setKey(InputConstants.UNKNOWN);
            set(mc.options.keyShift, GLFW.GLFW_KEY_LEFT_ALT);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (applied < 2) {
            for (int i = 0; i < 4; i++) mc.options.keyHotbarSlots[i].setKey(InputConstants.UNKNOWN);
            mc.options.keyDrop.setKey(InputConstants.UNKNOWN);
            KeyMappings.SPELL_WHEEL_KEYMAP.setKey(InputConstants.UNKNOWN);
            KeyMappings.SPELLBOOK_CAST_ACTIVE_KEYMAP.setKey(InputConstants.UNKNOWN);
            KeyMappings.SPELLBAR_SCROLL_MODIFIER_KEYMAP.setKey(InputConstants.UNKNOWN);
        }
        if (applied < 3) mc.options.keySaveHotbarActivator.setKey(InputConstants.UNKNOWN);
        if (applied < 4) Mmmo.LOGGER.info("本作の武器を Epic Fight の戦闘の道具に {} 件足した", addCombatItems());
        // 版 5: 仲間の頁(P)と重なるバニラの「ソーシャル」を割り当てなしにする
        if (applied < 5) mc.options.keySocialInteractions.setKey(InputConstants.UNKNOWN);
        // 版 6: P2b で増えた武器(槍・短剣・弓)を、Epic Fight の「戦闘の道具」へ足す(版 4 を済ませた環境にも入れる)
        if (applied >= 4 && applied < 6) Mmmo.LOGGER.info("本作の武器を Epic Fight の戦闘の道具に {} 件足した", addCombatItems());
        // 版 7: 攻撃と同じキーの「武器の固有技」を外す(押した瞬間に攻撃を出す)
        if (applied < 7 && EpicFightKeyMappings.WEAPON_INNATE_SKILL.getKey().equals(EpicFightKeyMappings.ATTACK.getKey()))
            EpicFightKeyMappings.WEAPON_INNATE_SKILL.setKey(InputConstants.UNKNOWN);
        KeyMapping.resetMapping();
        mc.options.save();
        ClientConfig.CONTROLS_VERSION.set(VERSION);
        ClientConfig.SPEC.save();
        Mmmo.LOGGER.info("操作の初期配置を適用(版 {} → {})", applied, VERSION);
    }

    /** 本作の武器を Epic Fight の「戦闘の道具」に足す(設定に残す。プレイヤーが後で外せる)。足した数を返す。 */
    public static int addCombatItems() {
        List<String> list = new ArrayList<>(yesman.epicfight.config.ClientConfig.COMBAT_CATEGORIZED_ITEMS.get());
        int added = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (!(item instanceof WeaponItem) || !Mmmo.MOD_ID.equals(id.getNamespace())) continue;
            yesman.epicfight.config.ClientConfig.combatCategorizedItems.add(item);
            if (!list.contains(id.toString())) {
                list.add(id.toString());
                added++;
            }
        }
        yesman.epicfight.config.ClientConfig.COMBAT_CATEGORIZED_ITEMS.set(list);
        yesman.epicfight.config.ClientConfig.COMBAT_CATEGORIZED_ITEMS.save();
        return added;
    }

    private static void set(KeyMapping key, int glfwKey) {
        key.setKey(InputConstants.Type.KEYSYM.getOrCreate(glfwKey));
    }
}
