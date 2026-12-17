package com.mmmo.core.registry;

import com.mmmo.Mmmo;
import com.mmmo.craft.CraftLine;
import com.mmmo.craft.CraftStationBlock;
import com.mmmo.craft.GatherNodeBlock;
import java.util.List;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** ブロックの登録簿。足す時は KNOWHOW §5.3「ブロック」を全部埋める。 */
public final class ModBlocks {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Mmmo.MOD_ID);
    public static final DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE, Mmmo.MOD_ID);

    // ---- 酒場のカードの卓(P4。壊せない。町の地形が置く。tavern/CardTables)
    public static final DeferredBlock<com.mmmo.tavern.CardTableBlock> CARD_TABLE = BLOCKS.register("card_table",
            () -> new com.mmmo.tavern.CardTableBlock(BlockBehaviour.Properties.of().strength(-1F, 3600000F).noLootTable().sound(SoundType.WOOD).mapColor(MapColor.COLOR_GREEN).noOcclusion()));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<com.mmmo.tavern.CardTableEntity>> CARD_TABLE_ENTITY =
            BLOCK_ENTITIES.register("card_table", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(com.mmmo.tavern.CardTableEntity::new, CARD_TABLE.get()).build(null));

    // ---- カジノのスロット台(2026-11-21。壊せない。町の地形が置く。押すと画面が開く。形と絵は tools/gen_casino.py。少し光る)
    public static final DeferredBlock<com.mmmo.casino.SlotMachineBlock> SLOT_MACHINE = BLOCKS.register("slot_machine",
            () -> new com.mmmo.casino.SlotMachineBlock(BlockBehaviour.Properties.of().strength(-1F, 3600000F).noLootTable().sound(SoundType.METAL).mapColor(MapColor.COLOR_RED).noOcclusion().lightLevel(s -> 9)));

    // スロット台のレバー(2026-11-21: 台とは別に置く。押すと隣の台が回る)
    public static final DeferredBlock<com.mmmo.casino.SlotLeverBlock> SLOT_LEVER = BLOCKS.register("slot_lever",
            () -> new com.mmmo.casino.SlotLeverBlock(BlockBehaviour.Properties.of().strength(-1F, 3600000F).noLootTable().sound(SoundType.METAL).mapColor(MapColor.GOLD).noOcclusion()));

    // ギルドの掲示板(2026-12-08。壁に掛ける。押すとその地域の依頼の掲示板が開く。壊せない。町の地形が置く。形と絵は tools/gen_guild_board.py)
    public static final DeferredBlock<com.mmmo.guild.GuildBoardBlock> GUILD_BOARD = BLOCKS.register("guild_board",
            () -> new com.mmmo.guild.GuildBoardBlock(BlockBehaviour.Properties.of().strength(-1F, 3600000F).noLootTable().sound(SoundType.WOOD).mapColor(MapColor.WOOD).noOcclusion()));

    // カジノの遊びの机(2026-11-21。ルーレット・ブラックジャック・ポーカー。緑の羅紗の天板。壊せない。押した場所で遊ぶ: casino/table)
    public static final DeferredBlock<com.mmmo.casino.table.CasinoTableBlock> CASINO_TABLE = BLOCKS.register("casino_table",
            () -> new com.mmmo.casino.table.CasinoTableBlock(BlockBehaviour.Properties.of().strength(-1F, 3600000F).noLootTable().sound(SoundType.WOOD).mapColor(MapColor.COLOR_GREEN).noOcclusion()));

    // パチンコ台(2026-11-21。横 2 × 縦 2 の 4 ブロックで 1 台。盤面の釘と玉は client/casino/PachinkoRender。少し光る)
    public static final DeferredBlock<com.mmmo.casino.pachinko.PachinkoBlock> PACHINKO = BLOCKS.register("pachinko_machine",
            () -> new com.mmmo.casino.pachinko.PachinkoBlock(BlockBehaviour.Properties.of().strength(-1F, 3600000F).noLootTable().sound(SoundType.METAL).mapColor(MapColor.COLOR_BLUE).noOcclusion().lightLevel(s -> 9)));

    // ---- 灰の王冠(灰に沈む王のレイドを呼ぶ物。鐘の代わり。2026-12-10。形と絵は tools/gen_ash_crown.py)
    public static final DeferredBlock<com.mmmo.world.AshCrownBlock> ASH_CROWN = BLOCKS.register("ash_crown",
            () -> new com.mmmo.world.AshCrownBlock(BlockBehaviour.Properties.of().strength(-1F, 3600000F).noLootTable().sound(SoundType.METAL).mapColor(MapColor.GOLD).noOcclusion().lightLevel(s -> 10)));

    // ---- 記念品の飾り台(家に置く。trophy/TrophyShelfBlock。形と絵は tools/gen_trophies.py)
    public static final DeferredBlock<com.mmmo.trophy.TrophyShelfBlock> TROPHY_SHELF = BLOCKS.register("trophy_shelf",
            () -> new com.mmmo.trophy.TrophyShelfBlock(BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.WOOD).mapColor(MapColor.WOOD).noOcclusion()));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<com.mmmo.trophy.TrophyShelfEntity>> TROPHY_SHELF_ENTITY =
            BLOCK_ENTITIES.register("trophy_shelf", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(com.mmmo.trophy.TrophyShelfEntity::new, TROPHY_SHELF.get()).build(null));

    // ---- 家の設備(依頼者の決定 2026-11-16。house/。家の部屋の中に置く。壊すと自分が落ちる。形と絵は tools/gen_house_gear.py)
    public static final DeferredBlock<CraftStationBlock> HOME_SMITH_STATION = homeStation("home_smith_station", CraftLine.SMITH, SoundType.ANVIL);
    public static final DeferredBlock<CraftStationBlock> HOME_ALCHEMY_STATION = homeStation("home_alchemy_station", CraftLine.ALCHEMY, SoundType.METAL);
    public static final DeferredBlock<CraftStationBlock> HOME_COOKING_STATION = homeStation("home_cooking_station", CraftLine.COOKING, SoundType.STONE);
    public static final DeferredBlock<CraftStationBlock> HOME_JEWEL_STATION = homeStation("home_jewel_station", CraftLine.JEWEL, SoundType.WOOD);
    public static final DeferredBlock<com.mmmo.house.HerbPlanterBlock> HERB_PLANTER = BLOCKS.register("herb_planter",
            () -> new com.mmmo.house.HerbPlanterBlock(BlockBehaviour.Properties.of().strength(1F).sound(SoundType.DECORATED_POT).mapColor(MapColor.TERRACOTTA_ORANGE).noOcclusion()));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<com.mmmo.house.HerbPlanterEntity>> HERB_PLANTER_ENTITY =
            BLOCK_ENTITIES.register("herb_planter", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(com.mmmo.house.HerbPlanterEntity::new, HERB_PLANTER.get()).build(null));
    public static final DeferredBlock<com.mmmo.house.MailboxBlock> MAILBOX = BLOCKS.register("mailbox",
            () -> new com.mmmo.house.MailboxBlock(BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.WOOD).mapColor(MapColor.WOOD).noOcclusion()));
    public static final DeferredBlock<com.mmmo.house.LoadoutStandBlock> LOADOUT_STAND = BLOCKS.register("loadout_stand",
            () -> new com.mmmo.house.LoadoutStandBlock(BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.WOOD).mapColor(MapColor.WOOD).noOcclusion()));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<com.mmmo.house.LoadoutStandEntity>> LOADOUT_STAND_ENTITY =
            BLOCK_ENTITIES.register("loadout_stand", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(com.mmmo.house.LoadoutStandEntity::new, LOADOUT_STAND.get()).build(null));

    // ---- 採集ポイント(P4。壊せない。取れ高は rpg/gathering/<名前>.json。見た目と名前は tools/gen_craft.py)
    public static final DeferredBlock<GatherNodeBlock> IRON_VEIN = node("iron_vein", false, SoundType.STONE, MapColor.STONE);
    public static final DeferredBlock<GatherNodeBlock> SYLVAN_VEIN = node("sylvan_vein", false, SoundType.DEEPSLATE, MapColor.DEEPSLATE);
    public static final DeferredBlock<GatherNodeBlock> CRYSTAL_CLUSTER = node("crystal_cluster", true, SoundType.AMETHYST_CLUSTER, MapColor.COLOR_GREEN);
    public static final DeferredBlock<GatherNodeBlock> OAK_STUMP = node("oak_stump", false, SoundType.WOOD, MapColor.WOOD);
    public static final DeferredBlock<GatherNodeBlock> ELDER_STUMP = node("elder_stump", false, SoundType.WOOD, MapColor.COLOR_BROWN);
    public static final DeferredBlock<GatherNodeBlock> MEADOW_HERBS = node("meadow_herbs", true, SoundType.SWEET_BERRY_BUSH, MapColor.PLANT);
    public static final DeferredBlock<GatherNodeBlock> FOREST_HERBS = node("forest_herbs", true, SoundType.GRASS, MapColor.PLANT);
    public static final DeferredBlock<GatherNodeBlock> MUSHROOM_PATCH = node("mushroom_patch", true, SoundType.FUNGUS, MapColor.COLOR_RED);
    // グラシエ山脈
    public static final DeferredBlock<GatherNodeBlock> FROST_VEIN = node("frost_vein", false, SoundType.DEEPSLATE, MapColor.DEEPSLATE);
    public static final DeferredBlock<GatherNodeBlock> ICE_CRYSTAL = node("ice_crystal", false, SoundType.GLASS, MapColor.ICE);
    public static final DeferredBlock<GatherNodeBlock> FIR_STUMP = node("fir_stump", false, SoundType.WOOD, MapColor.PODZOL);
    public static final DeferredBlock<GatherNodeBlock> SNOW_HERBS = node("snow_herbs", true, SoundType.GRASS, MapColor.PLANT);
    // ノクト湿地
    public static final DeferredBlock<GatherNodeBlock> BOG_IRON_VEIN = node("bog_iron_vein", false, SoundType.MUD_BRICKS, MapColor.TERRACOTTA_BROWN);
    public static final DeferredBlock<GatherNodeBlock> JET_CLUSTER = node("jet_cluster", false, SoundType.STONE, MapColor.COLOR_BLACK);
    public static final DeferredBlock<GatherNodeBlock> CYPRESS_STUMP = node("cypress_stump", false, SoundType.WOOD, MapColor.COLOR_RED);
    public static final DeferredBlock<GatherNodeBlock> MARSH_HERBS = node("marsh_herbs", true, SoundType.GRASS, MapColor.PLANT);
    // カルム荒野
    public static final DeferredBlock<GatherNodeBlock> SUNSTEEL_VEIN = node("sunsteel_vein", false, SoundType.STONE, MapColor.GOLD);
    public static final DeferredBlock<GatherNodeBlock> PALM_STUMP = node("palm_stump", false, SoundType.WOOD, MapColor.WOOD);
    public static final DeferredBlock<GatherNodeBlock> GLASS_CLUSTER = node("glass_cluster", false, SoundType.GLASS, MapColor.COLOR_LIGHT_BLUE);
    public static final DeferredBlock<GatherNodeBlock> DESERT_HERBS = node("desert_herbs", true, SoundType.GRASS, MapColor.PLANT);
    public static final DeferredBlock<GatherNodeBlock> SALT_CRUST = node("salt_crust", false, SoundType.CALCITE, MapColor.SNOW);

    // ---- 生産台(P4。壊せない)
    public static final DeferredBlock<CraftStationBlock> SMITH_STATION = station("smith_station", CraftLine.SMITH, SoundType.ANVIL);
    public static final DeferredBlock<CraftStationBlock> ALCHEMY_STATION = station("alchemy_station", CraftLine.ALCHEMY, SoundType.METAL);
    public static final DeferredBlock<CraftStationBlock> COOKING_STATION = station("cooking_station", CraftLine.COOKING, SoundType.STONE);
    public static final DeferredBlock<CraftStationBlock> JEWEL_STATION = station("jewel_station", CraftLine.JEWEL, SoundType.WOOD);

    /** 採集ポイントの全部(並びは tools/gen_craft.py と同じ)。 */
    public static final List<DeferredBlock<GatherNodeBlock>> NODES = List.of(IRON_VEIN, SYLVAN_VEIN, CRYSTAL_CLUSTER, OAK_STUMP, ELDER_STUMP, MEADOW_HERBS, FOREST_HERBS, MUSHROOM_PATCH,
            FROST_VEIN, ICE_CRYSTAL, FIR_STUMP, SNOW_HERBS,
            BOG_IRON_VEIN, JET_CLUSTER, CYPRESS_STUMP, MARSH_HERBS,
            SUNSTEEL_VEIN, PALM_STUMP, GLASS_CLUSTER, DESERT_HERBS, SALT_CRUST);
    /** 生産台の全部(CraftLine の並び)。 */
    public static final List<DeferredBlock<CraftStationBlock>> STATIONS = List.of(SMITH_STATION, ALCHEMY_STATION, COOKING_STATION, JEWEL_STATION);

    private static DeferredBlock<GatherNodeBlock> node(String name, boolean plant, SoundType sound, MapColor color) {
        return BLOCKS.register(name, () -> {
            BlockBehaviour.Properties p = BlockBehaviour.Properties.of().strength(-1F, 3600000F).noLootTable().sound(sound).mapColor(color);
            if (plant) p = p.noCollission().noOcclusion();
            return new GatherNodeBlock(p, plant);
        });
    }

    private static DeferredBlock<CraftStationBlock> homeStation(String name, CraftLine line, SoundType sound) {
        return BLOCKS.register(name, () -> new CraftStationBlock(BlockBehaviour.Properties.of().strength(2F).sound(sound).noOcclusion(), line));
    }

    private static DeferredBlock<CraftStationBlock> station(String name, CraftLine line, SoundType sound) {
        return BLOCKS.register(name, () -> new CraftStationBlock(BlockBehaviour.Properties.of().strength(-1F, 3600000F).noLootTable().sound(sound).noOcclusion(), line));
    }

    private ModBlocks() {}
}
