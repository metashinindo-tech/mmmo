package com.mmmo.core.registry;

import com.mmmo.Mmmo;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 枠のある画面の中身の登録簿(画面は client/ の Screen。ClientSetup で繋ぐ)。 */
public final class ModMenus {

    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Mmmo.MOD_ID);

    /** 馬の画面(名付け・鞍袋・餌・能力。mount/MountMenu)。 */
    public static final DeferredHolder<MenuType<?>, MenuType<com.mmmo.mount.MountMenu>> MOUNT = MENUS.register("mount",
            () -> IMenuTypeExtension.create(com.mmmo.mount.MountMenu::new));

    /** プレイヤーどうしの取引(economy/trade/TradeMenu)。 */
    public static final DeferredHolder<MenuType<?>, MenuType<com.mmmo.economy.trade.TradeMenu>> TRADE = MENUS.register("trade",
            () -> IMenuTypeExtension.create(com.mmmo.economy.trade.TradeMenu::new));

    private ModMenus() {}
}
