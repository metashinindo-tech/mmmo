package com.mmmo.client;

import com.mmmo.Mmmo;
import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.skill.JobSkills;
import javax.annotation.Nullable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * 魔剣士の魔法の刃の見た目(2026-11-25)。杖を右手に持つ魔剣士(能力値 mmmo:magic_blade が 1〜3)にだけ、属性の色の刃を重ねる。
 * 描くのは client/mixin/RenderItemBaseMixin。刃の絵は tools/gen_jobs.py(白い刃を色で染める)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class MagicBladeLook {

    public static final int FULL_BRIGHT = 0xF000F0;
    private static final ItemStack[] BLADES = new ItemStack[4];

    private MagicBladeLook() {}

    /** 重ねる刃(無ければ null)。stack = 今描いた手の物。 */
    @Nullable
    public static ItemStack bladeFor(LivingEntity holder, ItemStack stack, InteractionHand hand) {
        if (holder == null || hand != InteractionHand.MAIN_HAND || !WeaponItem.is(stack, WeaponItem.Kind.STAFF)) return null;
        var a = holder.getAttribute(ModAttributes.MAGIC_BLADE);
        int element = a == null ? 0 : (int) Math.round(a.getValue()) % 10;
        if (element < 1 || element > 3) return null;
        if (BLADES[element] == null) {
            ItemStack s = new ItemStack(ModItems.MAGIC_BLADE.get());
            s.set(DataComponents.DYED_COLOR, new DyedItemColor(JobSkills.ELEMENT_COLORS[element], false));
            BLADES[element] = s;
        }
        return BLADES[element];
    }

    /** 魔装の段(0〜3。能力値の十の位)。 */
    public static int armStage(@Nullable LivingEntity holder) {
        var a = holder == null ? null : holder.getAttribute(ModAttributes.MAGIC_BLADE);
        return a == null ? 0 : (int) Math.round(a.getValue()) / 10;
    }

    /** 魔装の刃(段ごとに紫から白へ明るく)。 */
    private static final ItemStack[] ARMED = new ItemStack[4];
    public static final int[] ARM_COLORS = {0, 0x9A5CFF, 0xC28CFF, 0xF0DCFF};

    /** 段ごとの結晶の立体の刃(2026-12-09。custom_model_data = 段 → models/item/magi_blade_<段>。tools/gen_magi_blade.py)。色は絵に入っているので染めない。 */
    public static ItemStack armedBlade(int stage) {
        if (ARMED[stage] == null) ARMED[stage] = armedStack(stage);
        return ARMED[stage];
    }

    public static ItemStack armedStack(int stage) {
        ItemStack s = new ItemStack(ModItems.MAGIC_BLADE.get());
        s.set(DataComponents.CUSTOM_MODEL_DATA, new net.minecraft.world.item.component.CustomModelData(Math.max(1, Math.min(3, stage))));
        return s;
    }

    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> 0xFF000000 | DyedItemColor.getOrDefault(stack, 0xFFFFFF), ModItems.MAGIC_BLADE.get());
    }
}
