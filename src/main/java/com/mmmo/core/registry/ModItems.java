package com.mmmo.core.registry;

import com.mmmo.core.balance.GearSlot;
import com.mmmo.loot.AccessoryItem;
import com.mmmo.loot.GearArmorItem;
import net.minecraft.world.entity.EquipmentSlot;
import com.mmmo.Mmmo;
import com.mmmo.combat.weapon.WeaponItem;
import com.mmmo.npc.GuideBookItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** アイテムの登録簿。足す時は KNOWHOW §5.3「アイテム」を全部埋める。クリエイティブタブには自動で載る(ModCreativeTabs)。 */
public final class ModItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Mmmo.MOD_ID);

    /**
     * 初期の剣の攻撃力(素手 1 に足す値)。Lv1 の想定の秒間ダメージ 14(基準表)を、剣のコンボ3段の一巡(動ける時刻の合計 1.45 秒で3回)で出す値。
     * 14 × 1.45 ÷ 3 ≒ 6.8 → 素手 1 + 6。レベルでの伸びは P1 手順2(プレイヤーデータ)で足す。
     * 履歴: 6.0(一巡 1.45 秒)→ 8.0(Epic Fight の動きへ作り直して一巡 1.95 秒)→ 5.0(硬直を縮めて一巡 1.25 秒)→ 6.0(手作りの動きへ戻して一巡 1.45 秒、いずれも 2026-11-11)
     */
    public static final double SWORD_ATTACK_DAMAGE = 5.5;

    /** 剣(剣士の武器)。 */
    public static final DeferredItem<WeaponItem> SWORD = ITEMS.register("sword", () -> new WeaponItem(new Item.Properties(), SWORD_ATTACK_DAMAGE, false, WeaponItem.Kind.SWORD));

    /**
     * 初期の杖の攻撃力(素手 1 に足す値)。魔力弾1発の威力になる。Lv1 の想定の秒間ダメージ 14 を、魔力弾3段の一巡(動ける時刻の合計 1.2 秒で3発)で出す値。
     * 14 × 1.2 ÷ 3 ≒ 5.6 → 素手 1 + 4.5(新要素は弱めに出す)。
     * 履歴: 4.5(一巡 1.2 秒)→ 7.0(Epic Fight の動きへ作り直して一巡 1.95 秒)→ 4.5(硬直を縮めて一巡 1.25 秒)→ 4.5(手作りの動きへ戻して一巡 1.2 秒、いずれも 2026-11-11)
     */
    public static final double STAFF_ATTACK_DAMAGE = 4.5;

    /** 杖(魔導士の武器)。 */
    public static final DeferredItem<WeaponItem> STAFF = ITEMS.register("staff", () -> new WeaponItem(new Item.Properties(), STAFF_ATTACK_DAMAGE, true, WeaponItem.Kind.STAFF));

    /**
     * 初期の槍の攻撃力(素手 1 に足す値。P2b)。Lv1 の想定の秒間ダメージ 14(基準表)を、槍のコンボ 3 段の一巡(次の段が出せる時刻の合計
     * 0.45 + 0.7 + 0.75 = 1.9 秒で 3 回)で出す値。14 × 1.9 ÷ 3 ≒ 8.9 → 素手 1 + 8。手数は少なく、1 発が重く、届く距離が長い。
     */
    public static final double SPEAR_ATTACK_DAMAGE = 7.05;

    /** 槍(戦士の武器。両手)。 */
    public static final DeferredItem<WeaponItem> SPEAR = ITEMS.register("spear", () -> new WeaponItem(new Item.Properties(), SPEAR_ATTACK_DAMAGE, false, WeaponItem.Kind.SPEAR));

    /**
     * 初期の短剣の攻撃力(素手 1 に足す値。P2b)。Lv1 の想定の秒間ダメージ 14 を、短剣のコンボ 3 段の一巡(0.25 + 0.25 + 0.4 = 0.9 秒で 3 回)で出す値。
     * 14 × 0.9 ÷ 3 = 4.2 → 素手 1 + 3.2。手数が多く、1 発は軽く、届く距離が短い。
     */
    public static final double DAGGER_ATTACK_DAMAGE = 3.2;

    /** 短剣(暗殺者の武器。片手・一刀)。 */
    public static final DeferredItem<WeaponItem> DAGGER = ITEMS.register("dagger", () -> new WeaponItem(new Item.Properties(), DAGGER_ATTACK_DAMAGE, false, WeaponItem.Kind.DAGGER));

    /**
     * 初期の弓の攻撃力(素手 1 に足す値。P2b)。矢 1 本の威力になる。Lv1 の想定の秒間ダメージ 14 を、弓の 3 射の一巡(0.4 + 0.4 + 0.55 = 1.35 秒で 3 本)で
     * 出す値は 14 × 1.35 ÷ 3 = 6.3 → 素手 1 + 5.3。離れて撃てるぶん少し弱めの 5.0(秒間 13.3)にする(GameTest が ±15% の中にあることを確かめる)。
     */
    public static final double BOW_ATTACK_DAMAGE = 5.3;

    /** 弓(弓手の武器。両手。矢は消費しない)。 */
    public static final DeferredItem<WeaponItem> BOW = ITEMS.register("bow", () -> new WeaponItem(new Item.Properties(), BOW_ATTACK_DAMAGE, false, WeaponItem.Kind.BOW));

    /** 盾(騎士。利き手でない手に持つ。性能の記録は無く、効き目は combat/weapon/Shield)。 */
    public static final DeferredItem<Item> SHIELD = ITEMS.register("shield", () -> new Item(new Item.Properties().stacksTo(1)));

    // ---- 防具と装飾品(全クラス共通の基礎アイテム。性能はデータコンポーネント mmmo:gear と基準表)
    public static final DeferredItem<GearArmorItem> HELM = ITEMS.register("helm", () -> new GearArmorItem(GearSlot.HEAD, EquipmentSlot.HEAD, new Item.Properties()));
    public static final DeferredItem<GearArmorItem> ARMOR = ITEMS.register("armor", () -> new GearArmorItem(GearSlot.CHEST, EquipmentSlot.CHEST, new Item.Properties()));
    public static final DeferredItem<GearArmorItem> GREAVES = ITEMS.register("greaves", () -> new GearArmorItem(GearSlot.LEGS, EquipmentSlot.LEGS, new Item.Properties()));
    public static final DeferredItem<GearArmorItem> BOOTS = ITEMS.register("boots", () -> new GearArmorItem(GearSlot.FEET, EquipmentSlot.FEET, new Item.Properties()));
    public static final DeferredItem<AccessoryItem> RING = ITEMS.register("ring", () -> new AccessoryItem(GearSlot.RING, new Item.Properties()));
    public static final DeferredItem<AccessoryItem> NECKLACE = ITEMS.register("necklace", () -> new AccessoryItem(GearSlot.NECKLACE, new Item.Properties()));
    public static final DeferredItem<AccessoryItem> BRACELET = ITEMS.register("bracelet", () -> new AccessoryItem(GearSlot.BRACELET, new Item.Properties()));
    /** 修練の装身具(経験値だけが上がる。生産で作る。loot/TrainingGear。2026-12-01)。 */
    public static final DeferredItem<AccessoryItem> TRAINING_RING = ITEMS.register("training_ring", () -> new com.mmmo.loot.TrainingGear.Accessory(GearSlot.RING, new Item.Properties()));
    public static final DeferredItem<AccessoryItem> TRAINING_NECKLACE = ITEMS.register("training_necklace", () -> new com.mmmo.loot.TrainingGear.Accessory(GearSlot.NECKLACE, new Item.Properties()));
    public static final DeferredItem<AccessoryItem> TRAINING_BRACELET = ITEMS.register("training_bracelet", () -> new com.mmmo.loot.TrainingGear.Accessory(GearSlot.BRACELET, new Item.Properties()));

    // ---- 素材・道具
    /** 狼の牙(平原狼が落とす。依頼「牙の群れ」で渡す)。 */
    public static final DeferredItem<Item> WOLF_FANG = ITEMS.register("wolf_fang", () -> new Item(new Item.Properties()));
    /** 強化石(装備強化の素材。敵が落とす・鍛冶場で買う。P2c)。 */
    public static final DeferredItem<Item> ENHANCE_STONE = ITEMS.register("enhance_stone", () -> new Item(new Item.Properties()));
    // カジノ限定の薬(2026-11-21。景品交換所でだけ手に入る。casino/BoostTonicItem。絵は tools/gen_casino.py)
    public static final DeferredItem<com.mmmo.casino.BoostTonicItem> WISDOM_TONIC = ITEMS.register("wisdom_tonic", () -> new com.mmmo.casino.BoostTonicItem(new Item.Properties().stacksTo(16), true));
    public static final DeferredItem<com.mmmo.casino.BoostTonicItem> FORTUNE_TONIC = ITEMS.register("fortune_tonic", () -> new com.mmmo.casino.BoostTonicItem(new Item.Properties().stacksTo(16), false));
    /** 祝祭の秘薬(経験値 2 倍を 10 分。カジノで 200 コイン。依頼者の指示 2026-12-02: 経験値の催しの代わり)。 */
    public static final DeferredItem<com.mmmo.casino.BoostTonicItem> FEST_TONIC = ITEMS.register("fest_tonic", () -> new com.mmmo.casino.BoostTonicItem(new Item.Properties().stacksTo(16),
            com.mmmo.core.registry.ModEffects.CASINO_FEST, com.mmmo.casino.Casino.FEST_SCALE));
    // ポーチ(依頼者の決定 2026-12-07: 9/18/27 枠、雑貨屋で売る。pouch/Pouches)
    public static final DeferredItem<com.mmmo.pouch.PouchItem> POUCH_SMALL = ITEMS.register("pouch_small", () -> new com.mmmo.pouch.PouchItem(new Item.Properties(), 0));
    public static final DeferredItem<com.mmmo.pouch.PouchItem> POUCH = ITEMS.register("pouch", () -> new com.mmmo.pouch.PouchItem(new Item.Properties(), 1));
    public static final DeferredItem<com.mmmo.pouch.PouchItem> BACKPACK = ITEMS.register("backpack", () -> new com.mmmo.pouch.PouchItem(new Item.Properties(), 2));
    // レイドボスの魂石(依頼者 2026-12-07: スキルボードのパッシブとゲームチェンジャーは、その輪の地域のレイドボスが落とす石でしか取れない。skillboard/LordStones)
    public static final DeferredItem<Item> SOUL_STONE_STAR_RAM = ITEMS.register("soul_stone_star_ram", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SOUL_STONE_MASK_OWL = ITEMS.register("soul_stone_mask_owl", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SOUL_STONE_VESSEL_COLOSSUS = ITEMS.register("soul_stone_vessel_colossus", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SOUL_STONE_FROST_WYVERN = ITEMS.register("soul_stone_frost_wyvern", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SOUL_STONE_GRUDGE_WHALE = ITEMS.register("soul_stone_grudge_whale", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SOUL_STONE_CRATER_DRAGON = ITEMS.register("soul_stone_crater_dragon", () -> new Item(new Item.Properties()));
    // 見た目の書(カジノの景品。どの見た目かはデータコンポーネント mmmo:skin。依頼者の決定 2026-11-26。絵は tools/gen_casino.py)
    public static final DeferredItem<com.mmmo.casino.LookBookItem> LOOK_BOOK = ITEMS.register("look_book", () -> new com.mmmo.casino.LookBookItem(new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE)));
    // 転移の巻物(巻物屋。行き先はデータコンポーネント mmmo:scroll_target)
    public static final DeferredItem<com.mmmo.world.TravelScrollItem> TRAVEL_SCROLL = ITEMS.register("travel_scroll", () -> new com.mmmo.world.TravelScrollItem(new Item.Properties().stacksTo(16)));
    // 転職の巻物(レイドのボスの報酬で 1%。依頼者の決定 2026-11-24)
    public static final DeferredItem<com.mmmo.playerclass.ClassScrollItem> CLASS_SCROLL = ITEMS.register("class_scroll", () -> new com.mmmo.playerclass.ClassScrollItem(new Item.Properties().stacksTo(16).rarity(net.minecraft.world.item.Rarity.EPIC)));
    /** 馬の笛(リーフェの貸し馬屋。mount/MountWhistleItem)。 */
    public static final DeferredItem<com.mmmo.mount.WyvernWhistleItem> WYVERN_WHISTLE = ITEMS.register("wyvern_whistle", () -> new com.mmmo.mount.WyvernWhistleItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<com.mmmo.mount.WyvernBoostItem> WYVERN_STAMINA_FEED = ITEMS.register("wyvern_stamina_feed", () -> new com.mmmo.mount.WyvernBoostItem(com.mmmo.mount.WyvernBoostItem.STAMINA, new Item.Properties()));
    public static final DeferredItem<com.mmmo.mount.WyvernBoostItem> WYVERN_SPEED_CHARM = ITEMS.register("wyvern_speed_charm", () -> new com.mmmo.mount.WyvernBoostItem(com.mmmo.mount.WyvernBoostItem.SPEED, new Item.Properties()));
    public static final DeferredItem<com.mmmo.mount.MountWhistleItem> MOUNT_WHISTLE = ITEMS.register("mount_whistle", () -> new com.mmmo.mount.MountWhistleItem(new Item.Properties().stacksTo(1)));
    /** カード(中身はデータコンポーネント mmmo:card。P2c)。 */
    public static final DeferredItem<com.mmmo.loot.CardItem> CARD = ITEMS.register("card", () -> new com.mmmo.loot.CardItem(new Item.Properties().stacksTo(1)));
    /** カードパック(使うとカードを得る。店で買う。P2c)。 */
    /** 闘技場の印(試合の報酬。受付でカードパックと交換)。 */
    public static final DeferredItem<Item> ARENA_MARK = ITEMS.register("arena_mark", () -> new Item(new Item.Properties()));
    /** ダンジョンの鍵と主の証(依頼者の指示 2026-11-15: 入るには鍵が要り、周りの敵が落とす。主の証は入口の交換屋で特別な品と換える)。world/DungeonKeys。 */
    public static final java.util.Map<String, DeferredItem<Item>> DUNGEON_KEYS = new java.util.LinkedHashMap<>(), DUNGEON_TOKENS = new java.util.LinkedHashMap<>();

    static {
        for (String d : com.mmmo.world.DungeonKeys.IDS) {
            DUNGEON_KEYS.put(d, ITEMS.register("key_" + d, () -> new com.mmmo.world.DungeonKeys.KeyItem(d, new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON))));
            DUNGEON_TOKENS.put(d, ITEMS.register("token_" + d, () -> new com.mmmo.world.DungeonKeys.TokenItem(d, new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE))));
        }
    }

    /** 製作の地域の装備・料理・薬(craft/CraftedGear。名前は「地域_種類」)。 */
    public static final java.util.Map<String, DeferredItem<? extends Item>> CRAFTED = new java.util.LinkedHashMap<>();

    static {
        for (String r : com.mmmo.craft.CraftedGear.REGIONS) {
            for (WeaponItem.Kind k : WeaponItem.Kind.values()) {
                double atk = switch (k) {
                    case SWORD -> SWORD_ATTACK_DAMAGE;
                    case DAGGER -> DAGGER_ATTACK_DAMAGE;
                    case SPEAR -> SPEAR_ATTACK_DAMAGE;
                    case BOW -> BOW_ATTACK_DAMAGE;
                    case STAFF -> STAFF_ATTACK_DAMAGE;
                };
                CRAFTED.put(r + "_" + k.id(), ITEMS.register(com.mmmo.craft.CraftedGear.id(r, k.id()), () -> new WeaponItem(new Item.Properties(), atk, k == WeaponItem.Kind.STAFF, k)));
            }
            String look = com.mmmo.craft.CraftedGear.armorLook(r);
            CRAFTED.put(r + "_helm", ITEMS.register(com.mmmo.craft.CraftedGear.id(r, "helm"), () -> new GearArmorItem(GearSlot.HEAD, EquipmentSlot.HEAD, new Item.Properties(), look)));
            CRAFTED.put(r + "_armor", ITEMS.register(com.mmmo.craft.CraftedGear.id(r, "armor"), () -> new GearArmorItem(GearSlot.CHEST, EquipmentSlot.CHEST, new Item.Properties(), look)));
            CRAFTED.put(r + "_greaves", ITEMS.register(com.mmmo.craft.CraftedGear.id(r, "greaves"), () -> new GearArmorItem(GearSlot.LEGS, EquipmentSlot.LEGS, new Item.Properties(), look)));
            CRAFTED.put(r + "_boots", ITEMS.register(com.mmmo.craft.CraftedGear.id(r, "boots"), () -> new GearArmorItem(GearSlot.FEET, EquipmentSlot.FEET, new Item.Properties(), look)));
            CRAFTED.put(r + "_ring", ITEMS.register(com.mmmo.craft.CraftedGear.id(r, "ring"), () -> new AccessoryItem(GearSlot.RING, new Item.Properties())));
            CRAFTED.put(r + "_bracelet", ITEMS.register(com.mmmo.craft.CraftedGear.id(r, "bracelet"), () -> new AccessoryItem(GearSlot.BRACELET, new Item.Properties())));
            CRAFTED.put(r + "_necklace", ITEMS.register(com.mmmo.craft.CraftedGear.id(r, "necklace"), () -> new AccessoryItem(GearSlot.NECKLACE, new Item.Properties())));
            for (String m : com.mmmo.craft.CraftedGear.MEALS) CRAFTED.put(r + "_" + m, brew(com.mmmo.craft.CraftedGear.id(r, m), com.mmmo.craft.RecipeDef.Kind.MEAL));
            CRAFTED.put(r + "_heal", brew(com.mmmo.craft.CraftedGear.id(r, "heal"), com.mmmo.craft.RecipeDef.Kind.HEAL));
            CRAFTED.put(r + "_mana", brew(com.mmmo.craft.CraftedGear.id(r, "mana"), com.mmmo.craft.RecipeDef.Kind.MANA));
            CRAFTED.put(r + "_elixir", brew(com.mmmo.craft.CraftedGear.id(r, "elixir"), com.mmmo.craft.RecipeDef.Kind.ELIXIR));
        }
    }


    /** 製作のレシピ書(中身はデータ部品 mmmo:recipe_book = レシピの名前)。 */
    public static final DeferredItem<com.mmmo.craft.RecipeBookItem> RECIPE_BOOK = ITEMS.register("recipe_book", () -> new com.mmmo.craft.RecipeBookItem(new Item.Properties()));

    /** 釣りの木箱(2026-11-17。fishing/Fishing)。 */
    public static final DeferredItem<com.mmmo.fishing.FishingCrateItem> FISHING_CRATE = ITEMS.register("fishing_crate", () -> new com.mmmo.fishing.FishingCrateItem(new Item.Properties()));
    /** 本作の浮き(依頼者の決定 2026-12-13。Hands-On Fishing の竿の浮きの枠に付ける。効き目は fishing/Tackle.CHARMS)。 */
    public static final DeferredItem<com.mmmo.fishing.CharmFloatItem> STRAW_FLOAT = charmFloat("straw_float");
    public static final DeferredItem<com.mmmo.fishing.CharmFloatItem> MOSS_FLOAT = charmFloat("moss_float");
    public static final DeferredItem<com.mmmo.fishing.CharmFloatItem> GOLD_DUST_FLOAT = charmFloat("gold_dust_float");
    public static final DeferredItem<com.mmmo.fishing.CharmFloatItem> ICE_FLOAT = charmFloat("ice_float");
    public static final DeferredItem<com.mmmo.fishing.CharmFloatItem> WISP_FLOAT = charmFloat("wisp_float");
    public static final DeferredItem<com.mmmo.fishing.CharmFloatItem> COIN_FLOAT = charmFloat("coin_float");

    /** 主の餌(依頼者の決定 2026-12-13。地域の主の池で付けると、条件の時に主が必ず掛かる: fishing/LordBait)。 */
    public static final DeferredItem<com.mmmo.fishing.LordBaitItem> LORD_BAIT_RIEFE = lordBait("lord_bait_riefe", "riefe");
    public static final DeferredItem<com.mmmo.fishing.LordBaitItem> LORD_BAIT_ELDA = lordBait("lord_bait_elda", "elda");
    public static final DeferredItem<com.mmmo.fishing.LordBaitItem> LORD_BAIT_CALM = lordBait("lord_bait_calm", "calm");
    public static final DeferredItem<com.mmmo.fishing.LordBaitItem> LORD_BAIT_GLACIE = lordBait("lord_bait_glacie", "glacie");
    public static final DeferredItem<com.mmmo.fishing.LordBaitItem> LORD_BAIT_NOCTE = lordBait("lord_bait_nocte", "nocte");
    /** 主の魚(依頼者の決定 2026-12-13「五体自作」。実体 fishing/LordFish と同じ ID。重さは data/mmmo/handson_fishing/fish)。 */
    public static final DeferredItem<com.mmmo.fishing.LordFishItem> LORD_MOON_EYE = ITEMS.register("lord_moon_eye", () -> lordFish("lord_moon_eye"));
    public static final DeferredItem<com.mmmo.fishing.LordFishItem> LORD_MOSS_ANCIENT = ITEMS.register("lord_moss_ancient", () -> lordFish("lord_moss_ancient"));
    public static final DeferredItem<com.mmmo.fishing.LordFishItem> LORD_GLASS_SPRING = ITEMS.register("lord_glass_spring", () -> lordFish("lord_glass_spring"));
    public static final DeferredItem<com.mmmo.fishing.LordFishItem> LORD_STAR_ICE = ITEMS.register("lord_star_ice", () -> lordFish("lord_star_ice"));
    public static final DeferredItem<com.mmmo.fishing.LordFishItem> LORD_SILT_ANCIENT = ITEMS.register("lord_silt_ancient", () -> lordFish("lord_silt_ancient"));

    private static com.mmmo.fishing.LordFishItem lordFish(String name) {
        return new com.mmmo.fishing.LordFishItem(new Item.Properties().stacksTo(16).rarity(net.minecraft.world.item.Rarity.EPIC), name);
    }

    private static DeferredItem<com.mmmo.fishing.LordBaitItem> lordBait(String name, String region) {
        return ITEMS.register(name, () -> new com.mmmo.fishing.LordBaitItem(new Item.Properties(), region));
    }

    private static DeferredItem<com.mmmo.fishing.CharmFloatItem> charmFloat(String name) {
        return ITEMS.register(name, () -> new com.mmmo.fishing.CharmFloatItem(new Item.Properties()));
    }
    public static final DeferredItem<com.mmmo.loot.CardPackItem> CARD_PACK = ITEMS.register("card_pack", () -> new com.mmmo.loot.CardPackItem(new Item.Properties()));
    /** 傭兵の札(攻城戦のユニット。2026-12-09。world/SiegeUnits)。 */
    public static final DeferredItem<com.mmmo.world.UnitSealItem> UNIT_SEAL = ITEMS.register("unit_seal", () -> new com.mmmo.world.UnitSealItem(new Item.Properties()));
    /** 風穴の番人の核(依頼の証)。 */
    public static final DeferredItem<Item> GALE_CORE = ITEMS.register("gale_core", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    /** 精霊の種(蝕まれた森の精霊が残す。依頼の証)。 */
    /** 石英の牙(角猪がまれに落とす素材。クエスト「石英の牙」で納める。祭壇の捧げ物は 2026-11-28 に廃止)。 */
    public static final DeferredItem<Item> QUARTZ_TUSK = ITEMS.register("quartz_tusk", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
    public static final DeferredItem<Item> SPIRIT_SEED = ITEMS.register("spirit_seed", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    // エルダ大森林の素材(P4。敵が落とし、依頼で渡す。落とし物は loot_table/entities/<敵>.json)
    public static final DeferredItem<Item> MOSS_PELT = ITEMS.register("moss_pelt", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> DEER_ANTLER = ITEMS.register("deer_antler", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SPIDER_SILK = ITEMS.register("spider_silk", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SPORE_SAC = ITEMS.register("spore_sac", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> WISP_EMBER = ITEMS.register("wisp_ember", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> COFFIN_PLANK = ITEMS.register("coffin_plank", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> LANTERN_GLASS = ITEMS.register("lantern_glass", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> FERRY_COIN = ITEMS.register("ferry_coin", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> TOAD_EYE = ITEMS.register("toad_eye", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> DROWNED_WEED = ITEMS.register("drowned_weed", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> BOAT_SPLINTER = ITEMS.register("boat_splinter", () -> new Item(new Item.Properties()));
    // 澱薬(ニガヨモの調薬所。依頼者の決定 2026-11-15)
    public static final DeferredItem<com.mmmo.craft.WardBrewItem> WARD_POISON = ITEMS.register("ward_poison", () -> new com.mmmo.craft.WardBrewItem(() -> ModEffects.WARD_POISON, "poison", new Item.Properties().stacksTo(16)));
    public static final DeferredItem<com.mmmo.craft.WardBrewItem> WARD_BLEED = ITEMS.register("ward_bleed", () -> new com.mmmo.craft.WardBrewItem(() -> ModEffects.WARD_BLEED, "bleed", new Item.Properties().stacksTo(16)));
    public static final DeferredItem<com.mmmo.craft.WardBrewItem> WARD_STUN = ITEMS.register("ward_stun", () -> new com.mmmo.craft.WardBrewItem(() -> ModEffects.WARD_STUN, "stun", new Item.Properties().stacksTo(16)));
    public static final DeferredItem<com.mmmo.world.NoctSkiffItem> NOCT_SKIFF = ITEMS.register("noct_skiff", () -> new com.mmmo.world.NoctSkiffItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> PEAT_LUMP = ITEMS.register("peat_lump", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> PUPPET_STRING = ITEMS.register("puppet_string", () -> new Item(new Item.Properties()));
    // リーフェ P4 の新しい敵の素材
    public static final DeferredItem<Item> CURSED_STRAW = ITEMS.register("cursed_straw", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> BEE_STINGER = ITEMS.register("bee_stinger", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> WARLORD_BADGE = ITEMS.register("warlord_badge", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> CHIEF_SHARD = ITEMS.register("chief_shard", () -> new Item(new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final DeferredItem<Item> BISON_CRYSTAL = ITEMS.register("bison_crystal", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> WISH_SHARD = ITEMS.register("wish_shard", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> HEARTWOOD = ITEMS.register("heartwood", () -> new Item(new Item.Properties()));
    // カルム荒野の敵の素材(P4)
    public static final DeferredItem<Item> GLASS_FIN = ITEMS.register("glass_fin", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SALT_CRYSTAL = ITEMS.register("salt_crystal", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> MIRAGE_FUR = ITEMS.register("mirage_fur", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> FIRE_PLUME = ITEMS.register("fire_plume", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> OLD_COIN = ITEMS.register("old_coin", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> VESSEL_SHARD = ITEMS.register("vessel_shard", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> COIN_MOLD = ITEMS.register("coin_mold", () -> new Item(new Item.Properties()));
    // 採集と生産の素材(P4。採集ポイント・敵の落とし物。生産盤での役目は rpg/materials。見た目と名前は tools/gen_craft.py)
    public static final DeferredItem<Item> IRON_ORE = ITEMS.register("iron_ore", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SYLVAN_ORE = ITEMS.register("sylvan_ore", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> QUARTZ_GEM = ITEMS.register("quartz_gem", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> MOSS_CRYSTAL = ITEMS.register("moss_crystal", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> OAK_TIMBER = ITEMS.register("oak_timber", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> ELDER_TIMBER = ITEMS.register("elder_timber", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> MEADOW_HERB = ITEMS.register("meadow_herb", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> FOREST_HERB = ITEMS.register("forest_herb", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> WILD_MUSHROOM = ITEMS.register("wild_mushroom", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> GAME_MEAT = ITEMS.register("game_meat", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> VENISON = ITEMS.register("venison", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SUN_PETAL = ITEMS.register("sun_petal", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> BITTER_ROOT = ITEMS.register("bitter_root", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> TREE_SAP = ITEMS.register("tree_sap", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SLIME_GEL = ITEMS.register("slime_gel", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> GLOW_MOSS = ITEMS.register("glow_moss", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SUNSTEEL_ORE = ITEMS.register("sunsteel_ore", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> PALM_TIMBER = ITEMS.register("palm_timber", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> DESERT_GLASS = ITEMS.register("desert_glass", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> DESERT_HERB = ITEMS.register("desert_herb", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> DUNE_MEAT = ITEMS.register("dune_meat", () -> new Item(new Item.Properties()));
    // 作った薬と料理(中身はデータコンポーネント mmmo:brew)
    public static final DeferredItem<com.mmmo.craft.BrewItem> HEAL_TONIC = brew("heal_tonic", com.mmmo.craft.RecipeDef.Kind.HEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> MANA_TONIC = brew("mana_tonic", com.mmmo.craft.RecipeDef.Kind.MANA);
    public static final DeferredItem<com.mmmo.craft.BrewItem> CURE_TONIC = brew("cure_tonic", com.mmmo.craft.RecipeDef.Kind.CURE);
    public static final DeferredItem<com.mmmo.craft.BrewItem> GRILLED_MEAT = brew("grilled_meat", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> GRILLED_FISH = brew("grilled_fish", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> MUSHROOM_SOUP = brew("mushroom_soup", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> HERB_PORRIDGE = brew("herb_porridge", com.mmmo.craft.RecipeDef.Kind.MEAL);
    // グラシエの村の限定のレシピの料理(2026-11-15)
    public static final DeferredItem<com.mmmo.craft.BrewItem> SERAK_TEA = brew("serak_tea", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> FINDEL_STEW = brew("findel_stew", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> ISHOLT_SMOKED = brew("isholt_smoked", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> TARUN_CHEESE = brew("tarun_cheese", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> KALDRA_JERKY = brew("kaldra_jerky", com.mmmo.craft.RecipeDef.Kind.MEAL);
    // ザハラの店の限定の薬と食事(中身は economy/TownServices.specialBrew)
    public static final DeferredItem<com.mmmo.craft.BrewItem> CARAVAN_STEW = brew("caravan_stew", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> SANDWARD_TEA = brew("sandward_tea", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> SPRING_ELIXIR = brew("spring_elixir", com.mmmo.craft.RecipeDef.Kind.HEAL);
    // カルムの村の限定のレシピで作る料理(レシピは村の依頼で覚える。rpg/recipes の unlock)
    public static final DeferredItem<com.mmmo.craft.BrewItem> HUFRA_ROAST = brew("hufra_roast", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> GARFA_CAKE = brew("garfa_cake", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> AZAL_JERKY = brew("azal_jerky", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> HAWA_TEA = brew("hawa_tea", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> SELKA_TONIC = brew("selka_tonic", com.mmmo.craft.RecipeDef.Kind.MEAL);
    // エルダの村の限定のレシピで作る料理
    public static final DeferredItem<com.mmmo.craft.BrewItem> CANOPIA_GLAZE = brew("canopia_glaze", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> NOLL_STEW = brew("noll_stew", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> ASHIBE_SMOKED = brew("ashibe_smoked", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> SUMIKA_SKEWER = brew("sumika_skewer", com.mmmo.craft.RecipeDef.Kind.MEAL);
    /** 嗜好品(依頼者の決定 2026-11-14)。 */
    public static final DeferredItem<com.mmmo.craft.BrewItem> HERB_TEA = brew("herb_tea", com.mmmo.craft.RecipeDef.Kind.MEAL);
    public static final DeferredItem<com.mmmo.craft.BrewItem> MUSHROOM_COOKIE = brew("mushroom_cookie", com.mmmo.craft.RecipeDef.Kind.MEAL);
    // 採集ポイントと生産台のブロックのアイテム(創造モードで置く用)
    /** 記念品の飾り台と記念品(trophy/Trophies)。 */
    public static final DeferredItem<net.minecraft.world.item.BlockItem> TROPHY_SHELF = ITEMS.registerSimpleBlockItem("trophy_shelf", ModBlocks.TROPHY_SHELF);
    public static final java.util.Map<String, DeferredItem<com.mmmo.trophy.TrophyItem>> TROPHIES = new java.util.LinkedHashMap<>();
    /** 家の設備(house/)と家の鍵・草の種。 */
    public static final DeferredItem<net.minecraft.world.item.BlockItem> HOME_SMITH_STATION = ITEMS.registerSimpleBlockItem("home_smith_station", ModBlocks.HOME_SMITH_STATION);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> HOME_ALCHEMY_STATION = ITEMS.registerSimpleBlockItem("home_alchemy_station", ModBlocks.HOME_ALCHEMY_STATION);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> HOME_COOKING_STATION = ITEMS.registerSimpleBlockItem("home_cooking_station", ModBlocks.HOME_COOKING_STATION);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> HOME_JEWEL_STATION = ITEMS.registerSimpleBlockItem("home_jewel_station", ModBlocks.HOME_JEWEL_STATION);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> HERB_PLANTER = ITEMS.registerSimpleBlockItem("herb_planter", ModBlocks.HERB_PLANTER);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> MAILBOX = ITEMS.registerSimpleBlockItem("mailbox", ModBlocks.MAILBOX);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> LOADOUT_STAND = ITEMS.registerSimpleBlockItem("loadout_stand", ModBlocks.LOADOUT_STAND);
    public static final DeferredItem<com.mmmo.house.HouseKeyItem> HOUSE_KEY = ITEMS.register("house_key", com.mmmo.house.HouseKeyItem::new);
    public static final java.util.Map<String, DeferredItem<com.mmmo.house.SeedItem>> SEEDS = new java.util.LinkedHashMap<>();

    static {
        for (String node : com.mmmo.house.Seeds.NODES) SEEDS.put(node, ITEMS.register("seed_" + node, () -> new com.mmmo.house.SeedItem(node)));
    }

    static {
        for (String id : com.mmmo.trophy.Trophies.ALL) TROPHIES.put(id, ITEMS.register("trophy_" + id, () -> new com.mmmo.trophy.TrophyItem(id)));
    }

    public static final DeferredItem<net.minecraft.world.item.BlockItem> IRON_VEIN = ITEMS.registerSimpleBlockItem("iron_vein", ModBlocks.IRON_VEIN);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> SYLVAN_VEIN = ITEMS.registerSimpleBlockItem("sylvan_vein", ModBlocks.SYLVAN_VEIN);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> CRYSTAL_CLUSTER = ITEMS.registerSimpleBlockItem("crystal_cluster", ModBlocks.CRYSTAL_CLUSTER);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> OAK_STUMP = ITEMS.registerSimpleBlockItem("oak_stump", ModBlocks.OAK_STUMP);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> ELDER_STUMP = ITEMS.registerSimpleBlockItem("elder_stump", ModBlocks.ELDER_STUMP);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> MEADOW_HERBS = ITEMS.registerSimpleBlockItem("meadow_herbs", ModBlocks.MEADOW_HERBS);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> FOREST_HERBS = ITEMS.registerSimpleBlockItem("forest_herbs", ModBlocks.FOREST_HERBS);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> MUSHROOM_PATCH = ITEMS.registerSimpleBlockItem("mushroom_patch", ModBlocks.MUSHROOM_PATCH);
    // グラシエ山脈の素材(P4)
    public static final DeferredItem<Item> FROST_ORE = ITEMS.register("frost_ore", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> FIR_TIMBER = ITEMS.register("fir_timber", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> FROST_CRYSTAL = ITEMS.register("frost_crystal", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SNOW_HERB = ITEMS.register("snow_herb", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> MOUNTAIN_MEAT = ITEMS.register("mountain_meat", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> FROST_FANG = ITEMS.register("frost_fang", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> IBEX_HORN = ITEMS.register("ibex_horn", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> LEOPARD_PELT = ITEMS.register("leopard_pelt", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> FROST_PETAL = ITEMS.register("frost_petal", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> APE_ICE = ITEMS.register("ape_ice", () -> new Item(new Item.Properties()));
    // ファンタジーの敵の素材(2026-12-10。tools/gen_craft.py の MATERIALS)
    public static final DeferredItem<Item> ROCK_CORE = ITEMS.register("rock_core", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> PIXIE_WING = ITEMS.register("pixie_wing", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> MANDRAKE_ROOT = ITEMS.register("mandrake_root", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> MIMIC_TOOTH = ITEMS.register("mimic_tooth", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> DRYAD_BARK = ITEMS.register("dryad_bark", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> CENTAUR_FLETCHING = ITEMS.register("centaur_fletching", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> UNICORN_HORN = ITEMS.register("unicorn_horn", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> DJINN_ORB = ITEMS.register("djinn_orb", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> GOLEM_GLASS = ITEMS.register("golem_glass", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> LAMIA_SCALE = ITEMS.register("lamia_scale", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> MANTICORE_STINGER = ITEMS.register("manticore_stinger", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> IFRIT_EMBER = ITEMS.register("ifrit_ember", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> RIME_CORE = ITEMS.register("rime_core", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> HARPY_QUILL = ITEMS.register("harpy_quill", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> GRIFFON_FEATHER = ITEMS.register("griffon_feather", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> GARGOYLE_OBSIDIAN = ITEMS.register("gargoyle_obsidian", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> GIANT_BEARD = ITEMS.register("giant_beard", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> CHIMERA_MANE = ITEMS.register("chimera_mane", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> TROLL_HIDE = ITEMS.register("troll_hide", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> BANSHEE_VEIL = ITEMS.register("banshee_veil", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> LICH_PHYLACTERY = ITEMS.register("lich_phylactery", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> HYDRA_FANG = ITEMS.register("hydra_fang", () -> new Item(new Item.Properties()));
    // 素材を落とさなかった 13 体の素材(2026-12-14)
    public static final DeferredItem<Item> GOBLIN_TOOTH = ITEMS.register("goblin_tooth", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> GOLDEN_FEATHER = ITEMS.register("golden_feather", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> BEETLE_HORN = ITEMS.register("beetle_horn", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> QUEEN_SILK = ITEMS.register("queen_silk", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> KNIGHT_PLUME = ITEMS.register("knight_plume", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> FIST_CORE = ITEMS.register("fist_core", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> VIOLIN_STRING = ITEMS.register("violin_string", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> HORN_REED = ITEMS.register("horn_reed", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> HARP_CHIME = ITEMS.register("harp_chime", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> EMBER_PAGE = ITEMS.register("ember_page", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> BONE_QUILL = ITEMS.register("bone_quill", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> COIN_BONE = ITEMS.register("coin_bone", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> ASH_BONE = ITEMS.register("ash_bone", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> SEAL_KEY_SHARD = ITEMS.register("seal_key_shard", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> BUYER_COIN = ITEMS.register("buyer_coin", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> WYVERN_SCALE = ITEMS.register("wyvern_scale", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> WORM_FANG = ITEMS.register("worm_fang", () -> new Item(new Item.Properties()));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> FROST_VEIN = ITEMS.registerSimpleBlockItem("frost_vein", ModBlocks.FROST_VEIN);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> ICE_CRYSTAL = ITEMS.registerSimpleBlockItem("ice_crystal", ModBlocks.ICE_CRYSTAL);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> FIR_STUMP = ITEMS.registerSimpleBlockItem("fir_stump", ModBlocks.FIR_STUMP);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> SNOW_HERBS = ITEMS.registerSimpleBlockItem("snow_herbs", ModBlocks.SNOW_HERBS);
    // ノクト湿地の素材と採集ポイント(P4)
    public static final DeferredItem<Item> BOG_IRON_ORE = ITEMS.register("bog_iron_ore", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> CYPRESS_TIMBER = ITEMS.register("cypress_timber", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> MOURNING_JET = ITEMS.register("mourning_jet", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> MARSH_HERB = ITEMS.register("marsh_herb", () -> new Item(new Item.Properties()));
    public static final DeferredItem<Item> MARSH_MEAT = ITEMS.register("marsh_meat", () -> new Item(new Item.Properties()));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> BOG_IRON_VEIN = ITEMS.registerSimpleBlockItem("bog_iron_vein", ModBlocks.BOG_IRON_VEIN);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> JET_CLUSTER = ITEMS.registerSimpleBlockItem("jet_cluster", ModBlocks.JET_CLUSTER);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> CYPRESS_STUMP = ITEMS.registerSimpleBlockItem("cypress_stump", ModBlocks.CYPRESS_STUMP);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> MARSH_HERBS = ITEMS.registerSimpleBlockItem("marsh_herbs", ModBlocks.MARSH_HERBS);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> SUNSTEEL_VEIN = ITEMS.registerSimpleBlockItem("sunsteel_vein", ModBlocks.SUNSTEEL_VEIN);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> PALM_STUMP = ITEMS.registerSimpleBlockItem("palm_stump", ModBlocks.PALM_STUMP);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> GLASS_CLUSTER = ITEMS.registerSimpleBlockItem("glass_cluster", ModBlocks.GLASS_CLUSTER);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> DESERT_HERBS = ITEMS.registerSimpleBlockItem("desert_herbs", ModBlocks.DESERT_HERBS);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> SALT_CRUST = ITEMS.registerSimpleBlockItem("salt_crust", ModBlocks.SALT_CRUST);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> SMITH_STATION = ITEMS.registerSimpleBlockItem("smith_station", ModBlocks.SMITH_STATION);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> ALCHEMY_STATION = ITEMS.registerSimpleBlockItem("alchemy_station", ModBlocks.ALCHEMY_STATION);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> COOKING_STATION = ITEMS.registerSimpleBlockItem("cooking_station", ModBlocks.COOKING_STATION);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> JEWEL_STATION = ITEMS.registerSimpleBlockItem("jewel_station", ModBlocks.JEWEL_STATION);
    /** 案内本。 */
    /** スキルブック(中のスキルはデータコンポーネント mmmo:skill_book)。 */
    /** 魔剣士の魔法の刃(見た目だけ。杖に重ねて描く: client/MagicBladeLook。手に入らない。2026-11-25)。 */
    public static final DeferredItem<Item> MAGIC_BLADE = ITEMS.register("magic_blade", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<com.mmmo.skill.SkillBookItem> SKILL_BOOK = ITEMS.register("skill_book", () -> new com.mmmo.skill.SkillBookItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<com.mmmo.passive.PassiveBookItem> PASSIVE_BOOK = ITEMS.register("passive_book", () -> new com.mmmo.passive.PassiveBookItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<GuideBookItem> GUIDE_BOOK = ITEMS.register("guide_book", () -> new GuideBookItem(new Item.Properties()));

    // ---- 敵の卵(確認用)
    public static final DeferredItem<DeferredSpawnEggItem> MEADOW_SLIME_SPAWN_EGG = ITEMS.register("meadow_slime_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MEADOW_SLIME, 0x6EBE5A, 0xE8F5D0, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> PLAINS_WOLF_SPAWN_EGG = ITEMS.register("plains_wolf_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.PLAINS_WOLF, 0x968C76, 0xD6CCB6, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> HORNED_BOAR_SPAWN_EGG = ITEMS.register("horned_boar_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.HORNED_BOAR, 0x785640, 0xE8DEC4, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GALE_WARDEN_SPAWN_EGG = ITEMS.register("gale_warden_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.GALE_WARDEN, 0x5E6E7E, 0x9FF0FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GOBLIN_SPAWN_EGG = ITEMS.register("goblin_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.GOBLIN, 0x709648, 0x6E5238, new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> MOSS_WOLF_SPAWN_EGG = ITEMS.register("moss_wolf_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MOSS_WOLF, 0x4E5C40, 0x7EA040, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> HORNED_DEER_SPAWN_EGG = ITEMS.register("horned_deer_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.HORNED_DEER, 0x926640, 0xD6C09A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> THORN_SPIDER_SPAWN_EGG = ITEMS.register("thorn_spider_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.THORN_SPIDER, 0x464E2E, 0xB0A870, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SPORE_FUNGUS_SPAWN_EGG = ITEMS.register("spore_fungus_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.SPORE_FUNGUS, 0xA64232, 0xD6CCB0, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> WISP_SPAWN_EGG = ITEMS.register("wisp_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.WISP, 0x4696E8, 0xE8FCFF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> HOLLOW_MAN_SPAWN_EGG = ITEMS.register("hollow_man_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.HOLLOW_MAN, 0x8A887E, 0x2A2830, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SAPLING_SENTINEL_SPAWN_EGG = ITEMS.register("sapling_sentinel_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.SAPLING_SENTINEL, 0x6A5036, 0x4C8832, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> QUEEN_SPIDER_SPAWN_EGG = ITEMS.register("queen_spider_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.QUEEN_SPIDER, 0x342C3A, 0xD26EFF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> BLIGHTED_SPIRIT_SPAWN_EGG = ITEMS.register("blighted_spirit_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.BLIGHTED_SPIRIT, 0x4A583E, 0xB8E06A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MOSS_WOLF_KING_SPAWN_EGG = ITEMS.register("moss_wolf_king_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MOSS_WOLF_KING, 0x3E4A34, 0xE8E4D0, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> WALKING_ANCIENT_SPAWN_EGG = ITEMS.register("walking_ancient_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.WALKING_ANCIENT, 0x5A4430, 0x8AC24A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> HORN_BEETLE_SPAWN_EGG = ITEMS.register("horn_beetle_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.HORN_BEETLE, 0x2C3428, 0x78603A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SCARECROW_SPAWN_EGG = ITEMS.register("scarecrow_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.SCARECROW, 0xD4B45C, 0xDE8028, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GOBLIN_WARLORD_SPAWN_EGG = ITEMS.register("goblin_warlord_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.GOBLIN_WARLORD, 0x6C9246, 0x785A48, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> FLOWER_BEE_SPAWN_EGG = ITEMS.register("flower_bee_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.FLOWER_BEE, 0xECC440, 0xEE78A4, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> CRYSTAL_BISON_SPAWN_EGG = ITEMS.register("crystal_bison_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.CRYSTAL_BISON, 0x5C4636, 0xE4DEEE, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> PLAINS_WOLF_LORD_SPAWN_EGG = ITEMS.register("plains_wolf_lord_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.PLAINS_WOLF_LORD, 0x8A8070, 0xC8F0E0, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> HORNED_BOAR_LORD_SPAWN_EGG = ITEMS.register("horned_boar_lord_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.HORNED_BOAR_LORD, 0x5A4030, 0xF0D8FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MEADOW_SLIME_LORD_SPAWN_EGG = ITEMS.register("meadow_slime_lord_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MEADOW_SLIME_LORD, 0x68BE5C, 0xFFD860, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GOBLIN_CHIEF_SPAWN_EGG = ITEMS.register("goblin_chief_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.GOBLIN_CHIEF, 0x6C9246, 0xBFF2FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> BEETLE_QUEEN_SPAWN_EGG = ITEMS.register("beetle_queen_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.BEETLE_QUEEN, 0x282034, 0x964E28, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> FROST_WOLF_SPAWN_EGG = ITEMS.register("frost_wolf_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.FROST_WOLF, 0xD6DCE4, 0x8CE6FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ICE_IBEX_SPAWN_EGG = ITEMS.register("ice_ibex_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ICE_IBEX, 0x928470, 0xB0E2FA, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SNOW_LEOPARD_SPAWN_EGG = ITEMS.register("snow_leopard_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.SNOW_LEOPARD, 0xD0CEC8, 0xB8E8F8, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> FROST_SPRITE_SPAWN_EGG = ITEMS.register("frost_sprite_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.FROST_SPRITE, 0xE2F8FF, 0x68A4DE, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> FROZEN_KEEPER_SPAWN_EGG = ITEMS.register("frozen_keeper_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.FROZEN_KEEPER, 0x808692, 0x9ADCFF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> KEY_HUNTER_SPAWN_EGG = ITEMS.register("key_hunter_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.KEY_HUNTER, 0x5C4636, 0xCCA84C, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ICE_APE_SPAWN_EGG = ITEMS.register("ice_ape_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ICE_APE, 0xE2E4E8, 0x9ADCFF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> HUNTER_CAPTAIN_SPAWN_EGG = ITEMS.register("hunter_captain_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.HUNTER_CAPTAIN, 0x5C1E24, 0xCCA84C, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SNOW_LEOPARD_QUEEN_SPAWN_EGG = ITEMS.register("snow_leopard_queen_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.SNOW_LEOPARD_QUEEN, 0xD0CEC8, 0x8CE6FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ICE_APE_KING_SPAWN_EGG = ITEMS.register("ice_ape_king_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ICE_APE_KING, 0xE2E4E8, 0x5C9CDC, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> COIN_AGENT_SPAWN_EGG = ITEMS.register("coin_agent_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.COIN_AGENT, 0x5C1E24, 0xFFCE60, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GLACIER_WORM_SPAWN_EGG = ITEMS.register("glacier_worm_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.GLACIER_WORM, 0x465470, 0xB0E2FC, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> FROST_WYVERN_SPAWN_EGG = ITEMS.register("frost_wyvern_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.FROST_WYVERN, 0xB8C6D6, 0x8CE6FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> COIN_SERPENT_SPAWN_EGG = ITEMS.register("coin_serpent_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.COIN_SERPENT, 0x3A2E3C, 0xD4A842, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> PUPPET_QUEEN_SPAWN_EGG = ITEMS.register("puppet_queen_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.PUPPET_QUEEN, 0x2C2234, 0xA02838, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ENDLESS_PROCESSION_SPAWN_EGG = ITEMS.register("endless_procession_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ENDLESS_PROCESSION, 0x24202C, 0xFFC870, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> BELL_HERMIT_SPAWN_EGG = ITEMS.register("bell_hermit_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.BELL_HERMIT, 0x8A4A3A, 0x80807A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GRUDGE_WHALE_SPAWN_EGG = ITEMS.register("grudge_whale_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.GRUDGE_WHALE, 0x36404E, 0x8A78E6, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GOLDEN_CHICKEN_SPAWN_EGG = ITEMS.register("golden_chicken_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.GOLDEN_CHICKEN, 0xE2B03A, 0xCC2C24, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> COFFIN_TURTLE_SPAWN_EGG = ITEMS.register("coffin_turtle_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.COFFIN_TURTLE, 0x3A3A40, 0x9A8B6A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> LANTERN_HERON_SPAWN_EGG = ITEMS.register("lantern_heron_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.LANTERN_HERON, 0xB8BCC8, 0xF0D880, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> COIN_LOACH_SPAWN_EGG = ITEMS.register("coin_loach_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.COIN_LOACH, 0x5A4E38, 0xD4A842, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> EYE_TOAD_SPAWN_EGG = ITEMS.register("eye_toad_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.EYE_TOAD, 0x4A6A3A, 0xC8E060, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> WEED_EMBRACER_SPAWN_EGG = ITEMS.register("weed_embracer_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.WEED_EMBRACER, 0x3A5232, 0x8CB070, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ROTTEN_BOATMAN_SPAWN_EGG = ITEMS.register("rotten_boatman_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ROTTEN_BOATMAN, 0x48524E, 0x8CA0A0, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> PEAT_WALKER_SPAWN_EGG = ITEMS.register("peat_walker_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.PEAT_WALKER, 0x3E2E1C, 0x7A6244, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> PUPPET_SPIDER_SPAWN_EGG = ITEMS.register("puppet_spider_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.PUPPET_SPIDER, 0x2E2A30, 0xD8C8B0, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> HOLLOW_KNIGHT_SPAWN_EGG = ITEMS.register("hollow_knight_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.HOLLOW_KNIGHT, 0x50545E, 0xB8C8E8, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SAND_SWIMMER_SPAWN_EGG = ITEMS.register("sand_swimmer_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.SAND_SWIMMER, 0xC8A468, 0x8AD0E0, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SALT_SCORPION_SPAWN_EGG = ITEMS.register("salt_scorpion_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.SALT_SCORPION, 0x8A7458, 0xF4F0EC, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> COIN_JACKAL_SPAWN_EGG = ITEMS.register("coin_jackal_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.COIN_JACKAL, 0xC89A5A, 0xE8C050, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> WIND_WOLF_SPAWN_EGG = ITEMS.register("wind_wolf_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.WIND_WOLF, 0x685C54, 0xB4F4E8, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> WHEAT_WOLF_SPAWN_EGG = ITEMS.register("wheat_wolf_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.WHEAT_WOLF, 0xBE9C5C, 0xF0C860, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SCRAP_BOAR_SPAWN_EGG = ITEMS.register("scrap_boar_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.SCRAP_BOAR, 0x5C483E, 0xFF8028, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> HIVE_BOAR_SPAWN_EGG = ITEMS.register("hive_boar_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.HIVE_BOAR, 0xCEAC74, 0xFFBA28, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> LAKE_WOLF_SPAWN_EGG = ITEMS.register("lake_wolf_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.LAKE_WOLF, 0xB8E4F8, 0x46AAFF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MINE_WOLF_SPAWN_EGG = ITEMS.register("mine_wolf_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MINE_WOLF, 0x5C606C, 0xFFAA3C, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> JAR_BANDIT_SPAWN_EGG = ITEMS.register("jar_bandit_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.JAR_BANDIT, 0xBE6C42, 0xFFCE5A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> HOURGLASS_BANDIT_SPAWN_EGG = ITEMS.register("hourglass_bandit_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.HOURGLASS_BANDIT, 0x967CA8, 0xFFC860, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MESA_JACKAL_SPAWN_EGG = ITEMS.register("mesa_jackal_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MESA_JACKAL, 0xB25236, 0xFFDE78, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> BOLT_JACKAL_SPAWN_EGG = ITEMS.register("bolt_jackal_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.BOLT_JACKAL, 0xD6BA86, 0xBEECFF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> BANDIT_SPAWN_EGG = ITEMS.register("bandit_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.BANDIT, 0x6A5440, 0xD8BC84, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> DUST_WRAITH_SPAWN_EGG = ITEMS.register("dust_wraith_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.DUST_WRAITH, 0xC8AE7A, 0xFFD680, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> FIST_TWIN_SPAWN_EGG = ITEMS.register("fist_twin_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.FIST_TWIN, 0x22142A, 0xE89ED2, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> URN_GUARD_SPAWN_EGG = ITEMS.register("urn_guard_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.URN_GUARD, 0xD4BC8A, 0xFF9E3A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> BANDIT_CHIEF_SPAWN_EGG = ITEMS.register("bandit_chief_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.BANDIT_CHIEF, 0x4A3A2C, 0xFFC860, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GREAT_SALT_SCORPION_SPAWN_EGG = ITEMS.register("great_salt_scorpion_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.GREAT_SALT_SCORPION, 0x6A5A44, 0xFFFFFF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SAND_SERPENT_SPAWN_EGG = ITEMS.register("sand_serpent_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.SAND_SERPENT, 0xBA9662, 0xACD8D2, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GOLD_LION_SPAWN_EGG = ITEMS.register("gold_lion_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.GOLD_LION, 0xCEA256, 0xE8BE46, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MIRAGE_QUEEN_SPAWN_EGG = ITEMS.register("mirage_queen_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MIRAGE_QUEEN, 0xE8CE9C, 0xCFF0FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> WANDER_KNIGHT_SPAWN_EGG = ITEMS.register("wander_knight_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.WANDER_KNIGHT, 0x88563A, 0xFFD482, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MIST_RIDER_SPAWN_EGG = ITEMS.register("mist_rider_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MIST_RIDER, 0x6C7E7C, 0x78E8CC, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ASH_LANCER_SPAWN_EGG = ITEMS.register("ash_lancer_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ASH_LANCER, 0x2C2C36, 0x6EBEFF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> TAX_COLLECTOR_SPAWN_EGG = ITEMS.register("tax_collector_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.TAX_COLLECTOR, 0x3A2E4C, 0xF2C94C, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> CRYSTAL_MOLE_SPAWN_EGG = ITEMS.register("crystal_mole_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.CRYSTAL_MOLE, 0x403A46, 0xA8E8FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ROOTBOUND_BEAR_SPAWN_EGG = ITEMS.register("rootbound_bear_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ROOTBOUND_BEAR, 0x8A5A30, 0xC8F08C, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> TILE_PANGOLIN_SPAWN_EGG = ITEMS.register("tile_pangolin_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.TILE_PANGOLIN, 0x7C5C3E, 0x3AA8A8, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SOUL_CROCODILE_SPAWN_EGG = ITEMS.register("soul_crocodile_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.SOUL_CROCODILE, 0x3E4834, 0x78E8F0, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> BRONZE_VULTURE_SPAWN_EGG = ITEMS.register("bronze_vulture_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.BRONZE_VULTURE, 0x3A3E46, 0x54A082, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> FROST_KOI_SPAWN_EGG = ITEMS.register("frost_koi_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.FROST_KOI, 0xECE8DE, 0x96E6FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> WISP_SHROUD_SPAWN_EGG = ITEMS.register("wisp_shroud_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.WISP_SHROUD, 0xE2DCC8, 0x78E6FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> CANOPY_WEAVER_SPAWN_EGG = ITEMS.register("canopy_weaver_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.CANOPY_WEAVER, 0x48362A, 0xE8C060, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SKY_WARDEN_SPAWN_EGG = ITEMS.register("sky_warden_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.SKY_WARDEN, 0x807C78, 0xB070FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ASH_BONE_GUARD_SPAWN_EGG = ITEMS.register("ash_bone_guard_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ASH_BONE_GUARD, 0xC8BEA8, 0xFF8A3C, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> PAGE_SCRIBE_SPAWN_EGG = ITEMS.register("page_scribe_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.PAGE_SCRIBE, 0x3A464E, 0x96D6FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> COIN_BONE_HOUND_SPAWN_EGG = ITEMS.register("coin_bone_hound_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.COIN_BONE_HOUND, 0xC8BEA8, 0xD6AA46, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SUNKEN_ASH_KING_SPAWN_EGG = ITEMS.register("sunken_ash_king_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.SUNKEN_ASH_KING, 0x6E6A66, 0xD2A646, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ROLLING_STONE_SPAWN_EGG = ITEMS.register("rolling_stone_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ROLLING_STONE, 0x7E7C74, 0x5E9A3C, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> FLOWER_PIXIE_SPAWN_EGG = ITEMS.register("flower_pixie_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.FLOWER_PIXIE, 0xEC78A0, 0xBEECDC, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MANDRAGORA_SPAWN_EGG = ITEMS.register("mandragora_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MANDRAGORA, 0xC4A876, 0x56963A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> CHEST_MIMIC_SPAWN_EGG = ITEMS.register("chest_mimic_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.CHEST_MIMIC, 0x5C4030, 0xC49C40, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> DRYAD_SPAWN_EGG = ITEMS.register("dryad_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.DRYAD, 0x785C40, 0x5AA042, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> CENTAUR_ARCHER_SPAWN_EGG = ITEMS.register("centaur_archer_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.CENTAUR_ARCHER, 0x966E46, 0x3C683E, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> BLACK_UNICORN_SPAWN_EGG = ITEMS.register("black_unicorn_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.BLACK_UNICORN, 0x28242C, 0xDC46FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> LAMP_DJINN_SPAWN_EGG = ITEMS.register("lamp_djinn_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.LAMP_DJINN, 0x547CC8, 0xD6AA46, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GLASS_GOLEM_SPAWN_EGG = ITEMS.register("glass_golem_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.GLASS_GOLEM, 0xE2CE96, 0xFF9632, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> LAMIA_SPAWN_EGG = ITEMS.register("lamia_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.LAMIA, 0x4A8660, 0xD6AC46, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MANTICORE_SPAWN_EGG = ITEMS.register("manticore_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MANTICORE, 0x463A36, 0xE6E0D0, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> RIME_ELEMENTAL_SPAWN_EGG = ITEMS.register("rime_elemental_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.RIME_ELEMENTAL, 0xAAD6F0, 0x96F0FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> BLIZZARD_HARPY_SPAWN_EGG = ITEMS.register("blizzard_harpy_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.BLIZZARD_HARPY, 0xE6ECF4, 0x5A6E96, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GRIFFON_SPAWN_EGG = ITEMS.register("griffon_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.GRIFFON, 0xC4965A, 0xECE8DC, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> FROST_GIANT_SPAWN_EGG = ITEMS.register("frost_giant_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.FROST_GIANT, 0x7C96AA, 0xC8E2F0, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MIRE_TROLL_SPAWN_EGG = ITEMS.register("mire_troll_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MIRE_TROLL, 0x586650, 0x465C32, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> BANSHEE_SPAWN_EGG = ITEMS.register("banshee_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.BANSHEE, 0x96A8A0, 0x222428, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MIRE_LICH_SPAWN_EGG = ITEMS.register("mire_lich_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MIRE_LICH, 0x262428, 0xFF8C3C, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MIRE_HYDRA_SPAWN_EGG = ITEMS.register("mire_hydra_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MIRE_HYDRA, 0x344636, 0x96FF50, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ASH_IFRIT_SPAWN_EGG = ITEMS.register("ash_ifrit_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ASH_IFRIT, 0x363032, 0xFF7820, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> OBSIDIAN_GARGOYLE_SPAWN_EGG = ITEMS.register("obsidian_gargoyle_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.OBSIDIAN_GARGOYLE, 0x2C2638, 0xBE5AFF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> CHIMERA_SPAWN_EGG = ITEMS.register("chimera_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.CHIMERA, 0x6E3C2C, 0x222222, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> GLACIER_MAMMOTH_SPAWN_EGG = ITEMS.register("glacier_mammoth_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.GLACIER_MAMMOTH, 0x60402A, 0xA8DCF8, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> SHADOW_PUPPET_SPAWN_EGG = ITEMS.register("shadow_puppet_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.SHADOW_PUPPET, 0x1C1424, 0xB0EC96, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ASH_PHOENIX_SPAWN_EGG = ITEMS.register("ash_phoenix_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ASH_PHOENIX, 0xE2CEA0, 0xFF8828, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> CRATER_DRAGON_SPAWN_EGG = ITEMS.register("crater_dragon_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.CRATER_DRAGON, 0xAC1E22, 0x221418, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ASH_PAGE_SPAWN_EGG = ITEMS.register("ash_page_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ASH_PAGE, 0xE2CEA0, 0x2E2420, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MASK_OWL_SPAWN_EGG = ITEMS.register("mask_owl_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MASK_OWL, 0x765A44, 0xFFC45A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> STAR_RAM_SPAWN_EGG = ITEMS.register("star_ram_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.STAR_RAM, 0x242A5C, 0xB4C8FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ORCHESTRA_CONDUCTOR_SPAWN_EGG = ITEMS.register("orchestra_conductor_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ORCHESTRA_CONDUCTOR, 0x1E1C24, 0x96EEC8, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ORCHESTRA_VIOLIN_SPAWN_EGG = ITEMS.register("orchestra_violin_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ORCHESTRA_VIOLIN, 0x1E1C24, 0xFF7A7A, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ORCHESTRA_HORN_SPAWN_EGG = ITEMS.register("orchestra_horn_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ORCHESTRA_HORN, 0x1E1C24, 0x7AB8FF, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> ORCHESTRA_HARP_SPAWN_EGG = ITEMS.register("orchestra_harp_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.ORCHESTRA_HARP, 0x1E1C24, 0x8CF0B0, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MOTH_SWARM_SPAWN_EGG = ITEMS.register("moth_swarm_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MOTH_SWARM, 0x3A3026, 0xFFD890, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> BANDIT_LORD_SPAWN_EGG = ITEMS.register("bandit_lord_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.BANDIT_LORD, 0x6E1C1E, 0xE8C456, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> VESSEL_COLOSSUS_SPAWN_EGG = ITEMS.register("vessel_colossus_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.VESSEL_COLOSSUS, 0xD6BE8C, 0xBA6A40, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> COIN_SCARAB_SPAWN_EGG = ITEMS.register("coin_scarab_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.COIN_SCARAB, 0x3A3228, 0xE2B848, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> MIRAGE_FOX_SPAWN_EGG = ITEMS.register("mirage_fox_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.MIRAGE_FOX, 0xDABA82, 0xFFE8AA, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> FIRE_VULTURE_SPAWN_EGG = ITEMS.register("fire_vulture_spawn_egg", () -> new DeferredSpawnEggItem(ModEntityTypes.FIRE_VULTURE, 0x40322A, 0xFFA83C, new Item.Properties()));

    private static DeferredItem<com.mmmo.craft.BrewItem> brew(String name, com.mmmo.craft.RecipeDef.Kind kind) {
        return ITEMS.register(name, () -> new com.mmmo.craft.BrewItem(kind, new Item.Properties().stacksTo(16)));
    }

    private ModItems() {}
}
