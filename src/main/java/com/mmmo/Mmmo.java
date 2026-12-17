package com.mmmo;

import com.mmmo.combat.motion.Motions;
import com.mmmo.combat.weapon.MmmoCombatSkills;
import com.mmmo.combat.weapon.WeaponTypes;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.core.registry.ModArmorMaterials;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.core.registry.ModCreativeTabs;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.world.ModDimensions;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.core.registry.ModParticles;
import com.mmmo.core.registry.ModSounds;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

/**
 * MODの入口。全部の登録簿(DeferredRegister)を、ここで MOD のイベントバスへ繋ぐ。
 * 新しい種類の登録簿を作ったら、ここに1行足す(足し忘れると登録されず、何も起きない)。
 */
@Mod(Mmmo.MOD_ID)
public class Mmmo {

    /** gradle.properties の mod_id と同じにする。 */
    public static final String MOD_ID = "mmmo";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Mmmo(IEventBus modBus, ModContainer container) {
        ModBlocks.BLOCKS.register(modBus);
        ModBlocks.BLOCK_ENTITIES.register(modBus);
        ModArmorMaterials.MATERIALS.register(modBus);
        ModItems.ITEMS.register(modBus);
        com.mmmo.fishing.LordBait.SERIALIZERS.register(modBus);   // 主の餌(釣りの落とし物の差し替え。2026-12-13)
        ModDataComponents.COMPONENTS.register(modBus);
        ModAttributes.ATTRIBUTES.register(modBus);
        ModEntityTypes.ENTITY_TYPES.register(modBus);
        ModParticles.PARTICLES.register(modBus);
        ModSounds.SOUNDS.register(modBus);
        ModCreativeTabs.TABS.register(modBus);
        ModAttachments.ATTACHMENTS.register(modBus);
        ModEffects.EFFECTS.register(modBus);
        com.mmmo.core.registry.ModMenus.MENUS.register(modBus);
        ModDimensions.GENERATORS.register(modBus);
        ModDimensions.BIOME_SOURCES.register(modBus);
        modBus.addListener(ModAttributes::onModify);
        // 料理の台の 3D の場面(Diegesis。任意。2026-12-12): 入っている時だけ繋ぐ
        if (net.neoforged.fml.ModList.get().isLoaded("diegesis")) com.mmmo.craft.diegesis.CookStations.register();
        if (net.neoforged.fml.ModList.get().isLoaded("diegesis")) com.mmmo.craft.diegesis.AlchStations.register();   // 調合の台も(2026-12-12)
        if (net.neoforged.fml.ModList.get().isLoaded("diegesis")) com.mmmo.craft.diegesis.ForgeStations.register();   // 鍛冶の台も(2026-12-12)
        if (net.neoforged.fml.ModList.get().isLoaded("diegesis")) com.mmmo.craft.diegesis.JewelStations.register();   // 細工の台も(2026-12-12)
        ModAttributes.raiseHealthCap();
        modBus.addListener(ModEntityTypes::onAttributes);
        WeaponTypes.MOVESETS.register(modBus);
        WeaponTypes.PRESETS.register(modBus);
        MmmoCombatSkills.SKILLS.register(modBus);
        modBus.addListener(Motions::onAnimations);
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
    }

    /** mmmo:path の ID。 */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
