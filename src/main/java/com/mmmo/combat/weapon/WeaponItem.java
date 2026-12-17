package com.mmmo.combat.weapon;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 武器の基礎アイテム。種類は絞り、レア度と性能は後でデータコンポーネントで表す(P2)。
 * 耐久度は持たせない(修理は P2 の経済で入れる)。動きは武器型(WeaponTypes)が決める。
 */
public class WeaponItem extends Item {

    /** 武器の種類(基礎アイテムと、製作の地域の武器で同じ。動き・攻撃の速さ・撃ち方はこれで決まる)。 */
    public enum Kind {
        SWORD, DAGGER, SPEAR, BOW, STAFF;

        /** 基礎アイテムの名前(mmmo:sword など。Epic Fight の武器の型と武器の定義の名前)。 */
        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private final double baseAttack;
    private final boolean spell;
    private final Kind kind;

    /**
     * @param attackDamage Lv1・ノーマルの攻撃力(アイテム自体の補正。レベル・レア度・個体差の分は playerclass/Progression が装備の記録から足す)
     * @param spell        呪文の武器か(呪文の強さを持つ)
     */
    public WeaponItem(Properties properties, double attackDamage, boolean spell) {
        this(properties, attackDamage, spell, spell ? Kind.STAFF : Kind.SWORD);
    }

    public WeaponItem(Properties properties, double attackDamage, boolean spell, Kind kind) {
        super(properties.stacksTo(1).attributes(ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_ID, attackDamage, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .build().withTooltip(false)));
        this.baseAttack = attackDamage;
        this.spell = spell;
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    /** 持っている物の武器の種類(武器でなければ null)。 */
    @javax.annotation.Nullable
    public static Kind kindOf(ItemStack stack) {
        return stack.getItem() instanceof WeaponItem w ? w.kind : null;
    }

    public static boolean is(ItemStack stack, Kind kind) {
        return kindOf(stack) == kind;
    }

    /** Lv1・ノーマルの攻撃力。 */
    public double baseAttack() {
        return baseAttack;
    }

    /** 呪文の武器か。 */
    public boolean spell() {
        return spell;
    }

    @Override
    public Component getName(ItemStack stack) {
        return com.mmmo.loot.Gear.styledName(stack, super.getName(stack));
    }


    /** 掘る道具ではない(世界のブロックは壊さない)。 */
    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return false;
    }

    @Override
    public boolean isBarVisible(net.minecraft.world.item.ItemStack stack) {
        return com.mmmo.loot.Gear.barVisible(stack);
    }

    @Override
    public int getBarWidth(net.minecraft.world.item.ItemStack stack) {
        return com.mmmo.loot.Gear.barWidth(stack);
    }

    @Override
    public int getBarColor(net.minecraft.world.item.ItemStack stack) {
        return com.mmmo.loot.Gear.barColor(stack);
    }

}
