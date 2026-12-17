package com.mmmo.core.registry;

import com.mmmo.Mmmo;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 独自の能力値の登録簿。足したら EntityAttributeModificationEvent で持たせる相手にも足す。 */
public final class ModAttributes {

    public static final DeferredRegister<Attribute> ATTRIBUTES = DeferredRegister.create(Registries.ATTRIBUTE, Mmmo.MOD_ID);

    /** 軽減の上限(私の判断: 傷が 0 にならないよう 9 割で止める)。 */
    public static final double MAX_REDUCTION = 0.9;

    /** クリティカルの確率(0〜1)。値はクラスの定義から付ける(playerclass/Progression)。 */
    public static final DeferredHolder<Attribute, Attribute> CRIT_CHANCE = ATTRIBUTES.register("crit_chance",
            () -> new RangedAttribute("attribute.mmmo.crit_chance", 0.0, 0.0, 1.0).setSyncable(true));
    /** クリティカルの倍率。 */
    public static final DeferredHolder<Attribute, Attribute> CRIT_DAMAGE = ATTRIBUTES.register("crit_damage",
            () -> new RangedAttribute("attribute.mmmo.crit_damage", 1.5, 1.0, 10.0).setSyncable(true));

    /** 受ける傷の軽減(0〜MAX_REDUCTION)。値は防御のステータスから付ける(playerclass/Progression)。掛けるのは playerclass/StatDefense。 */
    public static final DeferredHolder<Attribute, Attribute> DAMAGE_REDUCTION = ATTRIBUTES.register("damage_reduction",
            () -> new RangedAttribute("attribute.mmmo.damage_reduction", 0.0, 0.0, MAX_REDUCTION).setSyncable(true));
    /** 回避率(0〜1)。受ける攻撃を確率でかわす。値は敏捷のステータスから付ける。 */
    /** 攻撃速度の段(装備の補正値の合計。combat/weapon/AttackSpeed。動きの速さは見ている他人のクライアントでも要るので同期する)。 */
    public static final DeferredHolder<Attribute, Attribute> ATTACK_SPEED_TIER = ATTRIBUTES.register("attack_speed_tier",
            () -> new RangedAttribute("attribute.mmmo.attack_speed_tier", 0.0, -6.0, 6.0).setSyncable(true));

    /** デザリアの顕現の印(0 = していない。(型の番号 + 1) × 16 + 願いの番号。desaria/Desarias.manifestCode。見た目は他人のクライアントでも要るので同期する)。 */
    public static final DeferredHolder<Attribute, Attribute> DESARIA_MANIFEST = ATTRIBUTES.register("desaria_manifest",
            () -> new RangedAttribute("attribute.mmmo.desaria_manifest", 0.0, 0.0, 255.0).setSyncable(true));

    /** 二刀流ができるか(1 = 双剣士。左手に短剣を持つと二刀の型になる。武器の型はクライアントでも決めるので同期する。2026-11-17)。 */
    public static final DeferredHolder<Attribute, Attribute> DUAL_WIELD = ATTRIBUTES.register("dual_wield",
            () -> new RangedAttribute("attribute.mmmo.dual_wield", 0.0, 0.0, 1.0).setSyncable(true));

    /** 通常攻撃で刃を投げるか(1 = 投刃士。短剣を持つと投げの型になる。武器の型はクライアントでも決めるので同期する。2026-11-27)。 */
    public static final DeferredHolder<Attribute, Attribute> BLADE_THROW = ATTRIBUTES.register("blade_throw",
            () -> new RangedAttribute("attribute.mmmo.blade_throw", 0.0, 0.0, 1.0).setSyncable(true));

    /** 魔剣士の魔法の刃(0 = 無し、1 = 火・2 = 氷・3 = 雷。skill/JobSkills。武器の型と刃の見た目はクライアントでも決めるので同期する。2026-11-25)。 */
    public static final DeferredHolder<Attribute, Attribute> MAGIC_BLADE = ATTRIBUTES.register("magic_blade",
            () -> new RangedAttribute("attribute.mmmo.magic_blade", 0.0, 0.0, 40.0).setSyncable(true));   // 一の位 = 属性、十の位 = 魔装の段(2026-12-08)

    public static final DeferredHolder<Attribute, Attribute> EVASION = ATTRIBUTES.register("evasion",
            () -> new RangedAttribute("attribute.mmmo.evasion", 0.0, 0.0, 1.0).setSyncable(true));

    /** 最大体力の上限(バニラは 1024。ボスと高レベルの敵は基準表でこれを超える)。 */
    public static final double MAX_HEALTH_CAP = 1_000_000.0;

    private ModAttributes() {}

    /** バニラの最大体力の上限を上げる(入口 Mmmo から1回。両側で呼ぶ)。 */
    public static void raiseHealthCap() {
        try {
            java.lang.reflect.Field f = RangedAttribute.class.getDeclaredField("maxValue");
            f.setAccessible(true);
            if (Attributes.MAX_HEALTH.value() instanceof RangedAttribute r && f.getDouble(r) < MAX_HEALTH_CAP) f.setDouble(r, MAX_HEALTH_CAP);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Mmmo.LOGGER.error("最大体力の上限を上げられない", e);
        }
    }

    /** 独自の能力値を持たせる相手(MOD のイベントバス。Mmmo で繋ぐ)。 */
    public static void onModify(EntityAttributeModificationEvent event) {
        event.add(EntityType.PLAYER, CRIT_CHANCE);
        event.add(EntityType.PLAYER, DUAL_WIELD);
        event.add(EntityType.PLAYER, BLADE_THROW);
        event.add(EntityType.PLAYER, MAGIC_BLADE);
        event.add(EntityType.PLAYER, CRIT_DAMAGE);
        event.add(EntityType.PLAYER, DAMAGE_REDUCTION);
        event.add(EntityType.PLAYER, EVASION);
        event.add(EntityType.PLAYER, ATTACK_SPEED_TIER);
        event.add(EntityType.PLAYER, DESARIA_MANIFEST);
    }
}
