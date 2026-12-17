package com.mmmo.core.registry;

import com.mmmo.Mmmo;
import com.mmmo.loot.GearData;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** アイテムに持たせるデータの登録簿。保存するなら persistent、見た目に使うなら networkSynchronized も付ける(KNOWHOW §5.3)。 */
public final class ModDataComponents {

    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Mmmo.MOD_ID);

    /** 装備の個体の記録(レベル・レア度・個体差・追加効果・耐久)。ツールチップと名前の色に使うので同期する。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GearData>> GEAR = COMPONENTS.registerComponentType("gear",
            b -> b.persistent(GearData.CODEC).networkSynchronized(GearData.STREAM_CODEC).cacheEncoding());

    /** 作った薬・料理の中身(P4 の生産)。ツールチップに使うので同期する。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.mmmo.craft.BrewData>> BREW = COMPONENTS.registerComponentType("brew",
            b -> b.persistent(com.mmmo.craft.BrewData.CODEC).networkSynchronized(com.mmmo.craft.BrewData.STREAM_CODEC).cacheEncoding());

    /** 生産の素材の★(2〜3。無ければ★1。採集で確率で付く。Wynncraft の素材の段。依頼者の指示 2026-11-15)。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> TIER = COMPONENTS.registerComponentType("tier",
            b -> b.persistent(com.mojang.serialization.Codec.intRange(1, 3)).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT));

    /** 製作のレシピ書の中のレシピ(rpg/recipes の名前)。名前の表示に使うので同期する。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> RECIPE_BOOK = COMPONENTS.registerComponentType("recipe_book",
            b -> b.persistent(com.mojang.serialization.Codec.STRING).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8));

    /** 武器の属性(属性の名前 → 傷のうちその属性の割合。残りは無属性。依頼者の決定 2026-11-16: Wynncraft と同じ。combat/element/Elements)。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<java.util.Map<String, Float>>> ELEMENTS = COMPONENTS.registerComponentType("elements",
            b -> b.persistent(com.mojang.serialization.Codec.unboundedMap(com.mojang.serialization.Codec.STRING, com.mojang.serialization.Codec.floatRange(0F, 1F)))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.map(java.util.HashMap::new, net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8, net.minecraft.network.codec.ByteBufCodecs.FLOAT)));

    /** 防具の素の属性の守り(属性の名前 → 量。マイナスあり。Wynncraft の防具の属性の守り。combat/element/Elements)。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<java.util.Map<String, Float>>> ELEMENT_DEFENSE = COMPONENTS.registerComponentType("element_defense",
            b -> b.persistent(com.mojang.serialization.Codec.unboundedMap(com.mojang.serialization.Codec.STRING, com.mojang.serialization.Codec.FLOAT))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.map(java.util.HashMap::new, net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8, net.minecraft.network.codec.ByteBufCodecs.FLOAT)));

    /** 記念品の持ち主の名前(trophy/Trophies)。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> TROPHY_OWNER = COMPONENTS.registerComponentType("trophy_owner",
            b -> b.persistent(com.mojang.serialization.Codec.STRING).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8));

    /** 装備に付いた属性のジェム(「属性:段」の並び)。ジェムは 2026-11-28 に無くした(依頼者の指示)。前の世界の装備を読めるように登録だけ残す(使わない)。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<java.util.List<String>>> GEMS = COMPONENTS.registerComponentType("gems",
            b -> b.persistent(com.mojang.serialization.Codec.STRING.listOf())
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8.apply(net.minecraft.network.codec.ByteBufCodecs.list())));

    /** 銘: 作った装備に刻む作り手の名前(依頼者の指示 2026-11-23。名前だけ・効果の行は無し)。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> MAKER = COMPONENTS.registerComponentType("maker",
            b -> b.persistent(com.mojang.serialization.Codec.STRING).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8));

    /** 鍛冶のミニゲームの出来(0 並・1 良・2 優・3 極。依頼者の指示 2026-12-11。craft/forge/Forging)。主の数値に倍率が掛かる。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> FORGE_GRADE = COMPONENTS.registerComponentType("forge_grade",
            b -> b.persistent(com.mojang.serialization.Codec.intRange(0, 3)).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT));

    /** 製作品の印(依頼者の指示 2026-11-15: 作った装備にレア度は無い。追加効果は材料で自由に付ける)。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> CRAFTED = COMPONENTS.registerComponentType("crafted",
            b -> b.persistent(com.mojang.serialization.Codec.BOOL).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL));

    /** 装備に要るステータス(str・dex・int・def・agi → 振った点。足りないと効かない。製作品の材料の合計。Wynncraft。loot/Gear.totals。2026-11-16)。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<java.util.Map<String, Integer>>> GEAR_REQ = COMPONENTS.registerComponentType("gear_req",
            b -> b.persistent(com.mojang.serialization.Codec.unboundedMap(com.mojang.serialization.Codec.STRING, com.mojang.serialization.Codec.intRange(0, 1000)))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.map(java.util.HashMap::new, net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8, net.minecraft.network.codec.ByteBufCodecs.VAR_INT)));

    /** 作った武器の攻撃速度の段(−1 遅い・+1 速い。0 は付けない。Wynncraft の製作品の武器。combat/weapon/AttackSpeed。2026-11-16)。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CRAFT_SPEED = COMPONENTS.registerComponentType("craft_speed",
            b -> b.persistent(com.mojang.serialization.Codec.intRange(-1, 1)).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT));

    /** 作った装備の耐久の減りの速さ(1〜10。材料で耐久を削った分だけ速い。Wynncraft の材料の耐久の減り)。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Float>> WEAR_RATE = COMPONENTS.registerComponentType("wear_rate",
            b -> b.persistent(com.mojang.serialization.Codec.floatRange(1F, 10F)).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.FLOAT));

    /** スキルブックの中のスキル(data/mmmo/rpg/skills/ の名前)。名前とツールチップに使うので同期する。 */
    /** パッシブの書の中のパッシブ(passive/PassiveBookItem。2026-11-16)。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> PASSIVE_BOOK = COMPONENTS.registerComponentType("passive_book",
            b -> b.persistent(com.mojang.serialization.Codec.STRING).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> SKILL_BOOK = COMPONENTS.registerComponentType("skill_book",
            b -> b.persistent(com.mojang.serialization.Codec.STRING).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8));

    /** 傭兵の札の中の敵(data/mmmo/rpg/mobs の名前。world/UnitSealItem。2026-12-09)。名前に使うので同期する。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> UNIT = COMPONENTS.registerComponentType("unit",
            b -> b.persistent(com.mojang.serialization.Codec.STRING).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8));

    /** カードの中身(スート・数字・効果の行)。名前とツールチップと絵に使うので同期する。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.mmmo.loot.CardData>> CARD = COMPONENTS.registerComponentType("card",
            b -> b.persistent(com.mmmo.loot.CardData.CODEC).networkSynchronized(com.mmmo.loot.CardData.STREAM_CODEC).cacheEncoding());

    /** デザリアの武器の印(持ち主と世代)。ツールチップに使うので同期する。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.mmmo.desaria.ArmsTag>> DESARIA_ARMS = COMPONENTS.registerComponentType("desaria_arms",
            b -> b.persistent(com.mmmo.desaria.ArmsTag.CODEC).networkSynchronized(com.mmmo.desaria.ArmsTag.STREAM_CODEC));

    /** 未鑑定の印(Wynncraft の鑑定。依頼者の指示 2026-11-13)。付いている装備は効かず、補正値が見えない。鑑定士で外す。ツールチップに使うので同期する。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> UNIDENTIFIED = COMPONENTS.registerComponentType("unidentified",
            b -> b.persistent(com.mojang.serialization.Codec.BOOL).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL));

    /** 転移の巻物の行き先(world/TravelPoints の名前)。名前とツールチップに使うので同期する。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> SCROLL_TARGET = COMPONENTS.registerComponentType("scroll_target",
            b -> b.persistent(com.mojang.serialization.Codec.STRING).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8));

    /** ハナミヤの社で再鑑定した回数(再鑑定の料金が 1 回ごとに 3 倍。economy/TownServices.reidentify)。ツールチップに使うので同期する。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> REIDENTIFIED = COMPONENTS.registerComponentType("reidentified",
            b -> b.persistent(com.mojang.serialization.Codec.INT).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT));
    /** ミシックの固有の能力(loot/Mythic。ツールチップに出すので同期する)。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.mmmo.loot.Mythic.Power>> MYTHIC_POWER = COMPONENTS.registerComponentType("mythic_power",
            b -> b.persistent(com.mmmo.loot.Mythic.Power.CODEC).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.fromCodec(com.mmmo.loot.Mythic.Power.CODEC)));
    /** 装備の見た目(落とし物の場所の名前 = rpg/drops のファイル名。loot/GearLooks。依頼者の指示 2026-11-17)。名前と見た目に使うので同期する。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> LOOK = COMPONENTS.registerComponentType("look",
            b -> b.persistent(com.mojang.serialization.Codec.STRING).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8));
    /**
     * 見た目の書で着せた見た目(カジノの見た目だけの装備。依頼者の決定 2026-11-26「1」= 見た目の書)。装備に付くと形と絵だけがこの見た目になり、
     * 名前と性能は元のまま(loot/GearLooks.lookFor)。見た目の書そのものにも付けて、どの見た目の書かを持つ。描くので同期する。
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> SKIN = COMPONENTS.registerComponentType("skin",
            b -> b.persistent(com.mojang.serialization.Codec.STRING).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8));
    /** 笛の中の馬(依頼者の決定 2026-11-15: 笛 1 本 = 馬 1 頭)。名前とツールチップに使うので同期する。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.mmmo.mount.MountRecord>> MOUNT = COMPONENTS.registerComponentType("mount",
            b -> b.persistent(com.mmmo.mount.MountRecord.CODEC).networkSynchronized(com.mmmo.mount.MountRecord.STREAM_CODEC).cacheEncoding());

    private ModDataComponents() {}
}
