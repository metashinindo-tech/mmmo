package com.mmmo.world.ruins;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttributes;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * 遺跡の加護: 潜っている間だけの強化。同じ加護は max まで重なる。数値は私の判断の初期値。
 * BASE = 能力が上がる / ART = 技が変わる(効き目は BoonEffects)/ DUO = 合わせ加護(決まった技の加護 2 つを持つ人にだけ出る)/ LORD = 主の加護(主を倒した時の 3 択だけ)。
 */
public enum Boon {
    POWER(Tier.BASE, 0xFF7A5C, 5, Items.IRON_SWORD), EDGE(Tier.BASE, 0xF6CB57, 5, Items.FLINT), LIFE(Tier.BASE, 0x8BE07A, 5, Items.APPLE), GUARD(Tier.BASE, 0x7FB4FF, 5, Items.BRICK),
    WIND(Tier.BASE, 0x9FF0E0, 4, Items.RABBIT_FOOT), SPRING(Tier.BASE, 0x7F8CFF, 4, Items.LAPIS_LAZULI), DRAIN(Tier.BASE, 0xE58FB0, 4, Items.GHAST_TEAR), RETURN(Tier.BASE, 0xE9E3FF, 1, Items.TOTEM_OF_UNDYING),
    EMBER(Tier.ART, 0xFF8A3A, 3, Items.BLAZE_POWDER), BOLT(Tier.ART, 0xFFE45C, 3, Items.LIGHTNING_ROD), RIME(Tier.ART, 0x9FE0FF, 3, Items.SNOWBALL), THORN(Tier.ART, 0x7FC05A, 3, Items.ROSE_BUSH),
    BLOOM(Tier.ART, 0xFF9AC0, 3, Items.TORCHFLOWER), SHADE(Tier.ART, 0xB08CFF, 3, Items.ENDER_PEARL), GALE(Tier.ART, 0xB8F5E0, 3, Items.WIND_CHARGE), HUNTER(Tier.ART, 0xE8C080, 3, Items.SPYGLASS),
    BRINK(Tier.ART, 0xE05050, 3, Items.REDSTONE), ECHO(Tier.ART, 0x5CC8D0, 3, Items.ECHO_SHARD), SHELL(Tier.ART, 0xC8B8A0, 3, Items.TURTLE_SCUTE), TIDE(Tier.ART, 0x5C9CFF, 3, Items.HEART_OF_THE_SEA),
    FIRESTORM(Tier.DUO, 0xFF6A2A, 1, Items.FIRE_CHARGE), FROSTBOLT(Tier.DUO, 0xC0ECFF, 1, Items.BLUE_ICE), CRAG(Tier.DUO, 0xB0A080, 1, Items.POINTED_DRIPSTONE), MOONFLOWER(Tier.DUO, 0xFFC0E8, 1, Items.PINK_PETALS),
    CHORUS(Tier.DUO, 0x9A7CFF, 1, Items.CHORUS_FLOWER), PREDATOR(Tier.DUO, 0xF0604A, 1, Items.TARGET),
    CROWN(Tier.LORD, 0xF6CB57, 1, Items.GOLDEN_HELMET), HEART(Tier.LORD, 0xE84C5C, 1, Items.GOLDEN_APPLE), HOURGLASS(Tier.LORD, 0xE0D0A0, 1, Items.CLOCK), PLUME(Tier.LORD, 0xFFB05C, 1, Items.FEATHER),
    PURSE(Tier.LORD, 0xFFD75E, 1, Items.BUNDLE), SCALE(Tier.LORD, 0x7FA8D8, 1, Items.PRISMARINE_SHARD), PRISM(Tier.LORD, 0xD0B0FF, 1, Items.AMETHYST_SHARD);

    public enum Tier { BASE, ART, DUO, LORD }

    /** 合わせ加護 → 要る 2 つ。 */
    public static final Map<Boon, List<Boon>> PARTS = Map.of(FIRESTORM, List.of(EMBER, GALE), FROSTBOLT, List.of(BOLT, RIME), CRAG, List.of(THORN, SHELL),
            MOONFLOWER, List.of(BLOOM, TIDE), CHORUS, List.of(SHADE, ECHO), PREDATOR, List.of(HUNTER, BRINK));

    public static final double DRAIN_HEAL = 0.03;

    private record Line(Holder<Attribute> attribute, double value, AttributeModifier.Operation op) {}

    public final Tier tier;
    public final int color, max;
    public final Item icon;

    Boon(Tier tier, int color, int max, Item icon) {
        this.tier = tier;
        this.color = color;
        this.max = max;
        this.icon = icon;
    }

    /** 合わせ加護の 2 つを持ち、まだ合わせていないか。 */
    public static boolean ready(Boon duo, Map<Boon, Integer> have) {
        return PARTS.containsKey(duo) && have.getOrDefault(duo, 0) == 0 && PARTS.get(duo).stream().allMatch(b -> have.getOrDefault(b, 0) > 0);
    }

    /** その段の加護の一覧。 */
    public static List<Boon> of(Tier t) {
        return java.util.Arrays.stream(values()).filter(b -> b.tier == t).toList();
    }

    private String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public Component title() {
        return Component.translatable("mmmo.ruins.boon." + id());
    }

    public Component desc() {
        return Component.translatable("mmmo.ruins.boon." + id() + ".desc");
    }

    private List<Line> lines() {
        AttributeModifier.Operation mul = AttributeModifier.Operation.ADD_MULTIPLIED_BASE, add = AttributeModifier.Operation.ADD_VALUE;
        return switch (this) {
            case POWER -> List.of(new Line(Attributes.ATTACK_DAMAGE, 0.08, mul), new Line(AttributeRegistry.SPELL_POWER, 0.08, mul));
            case EDGE -> List.of(new Line(ModAttributes.CRIT_CHANCE, 0.04, add), new Line(ModAttributes.CRIT_DAMAGE, 0.10, add));
            case LIFE -> List.of(new Line(Attributes.MAX_HEALTH, 0.10, mul));
            case GUARD -> List.of(new Line(ModAttributes.DAMAGE_REDUCTION, 0.04, add));
            case WIND -> List.of(new Line(Attributes.MOVEMENT_SPEED, 0.05, mul), new Line(ModAttributes.EVASION, 0.03, add));
            case SPRING -> List.of(new Line(AttributeRegistry.MANA_REGEN, 0.20, mul), new Line(AttributeRegistry.MAX_MANA, 0.10, mul));
            case PREDATOR -> List.of(new Line(ModAttributes.CRIT_CHANCE, 0.15, add), new Line(ModAttributes.CRIT_DAMAGE, 0.30, add));
            case CROWN -> List.of(new Line(Attributes.ATTACK_DAMAGE, 0.20, mul), new Line(AttributeRegistry.SPELL_POWER, 0.20, mul));
            case HEART -> List.of(new Line(Attributes.MAX_HEALTH, 0.25, mul));
            case SCALE -> List.of(new Line(ModAttributes.DAMAGE_REDUCTION, 0.10, add));
            default -> List.of();
        };
    }

    /** 持っている加護の分だけ付け直す(空なら全部外れる)。 */
    public static void apply(LivingEntity e, Map<Boon, Integer> have) {
        for (Boon b : values()) for (Line l : b.lines()) {
            AttributeInstance a = e.getAttribute(l.attribute());
            if (a == null) continue;
            ResourceLocation id = Mmmo.id("ruins_" + b.id());
            a.removeModifier(id);
            int n = have.getOrDefault(b, 0);
            if (n > 0) a.addTransientModifier(new AttributeModifier(id, l.value() * n, l.op()));
        }
        if (have.getOrDefault(SHELL, 0) == 0) BoonEffects.unshell(e);
        if (e.getHealth() > e.getMaxHealth()) e.setHealth(e.getMaxHealth());
    }

    public static Map<Boon, Integer> none() {
        return new EnumMap<>(Boon.class);
    }
}
