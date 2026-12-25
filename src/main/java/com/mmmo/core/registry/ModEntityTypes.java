package com.mmmo.core.registry;

import com.mmmo.Mmmo;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.kinds.BlightedSpirit;
import com.mmmo.mob.kinds.BeetleQueen;
import com.mmmo.mob.kinds.CoinSerpent;
import com.mmmo.mob.kinds.PuppetQueen;
import com.mmmo.mob.kinds.EndlessProcession;
import com.mmmo.mob.kinds.BellHermit;
import com.mmmo.mob.kinds.GrudgeWhale;
import com.mmmo.mob.kinds.HollowKnight;
import com.mmmo.mob.kinds.HornBeetle;
import com.mmmo.mob.kinds.MossWolfKing;
import com.mmmo.mob.kinds.WalkingAncient;
import com.mmmo.mob.kinds.GaleWarden;
import com.mmmo.mob.kinds.Goblin;
import com.mmmo.mob.kinds.HornedBoar;
import com.mmmo.mob.kinds.MeadowSlime;
import com.mmmo.mob.kinds.PlainsWolf;
import com.mmmo.mob.kinds.MossWolf;
import com.mmmo.mob.kinds.HornedDeer;
import com.mmmo.mob.kinds.SandSwimmer;
import com.mmmo.mob.kinds.BanditLord;
import com.mmmo.mob.kinds.GoldLion;
import com.mmmo.mob.kinds.MirageQueen;
import com.mmmo.mob.kinds.SandSerpent;
import com.mmmo.mob.kinds.VesselColossus;
import com.mmmo.mob.kinds.CoinScarab;
import com.mmmo.mob.kinds.MirageFox;
import com.mmmo.mob.kinds.FireVulture;
import com.mmmo.mob.kinds.SaltScorpion;
import com.mmmo.mob.kinds.CoinJackal;
import com.mmmo.mob.kinds.Bandit;
import com.mmmo.mob.kinds.DustWraith;
import com.mmmo.mob.kinds.UrnGuard;
import com.mmmo.mob.kinds.BanditChief;
import com.mmmo.mob.kinds.GreatSaltScorpion;
import com.mmmo.mob.kinds.ThornSpider;
import com.mmmo.mob.kinds.SporeFungus;
import com.mmmo.mob.kinds.CoffinTurtle;
import com.mmmo.mob.kinds.LanternHeron;
import com.mmmo.mob.kinds.CoinLoach;
import com.mmmo.mob.kinds.EyeToad;
import com.mmmo.mob.kinds.WeedEmbracer;
import com.mmmo.mob.kinds.RottenBoatman;
import com.mmmo.mob.kinds.PeatWalker;
import com.mmmo.mob.kinds.PuppetSpider;
import com.mmmo.mob.kinds.Wisp;
import com.mmmo.mob.kinds.HollowMan;
import com.mmmo.mob.kinds.SaplingSentinel;
import com.mmmo.mob.kinds.QueenSpider;
import com.mmmo.mob.kinds.Scarecrow;
import com.mmmo.mob.kinds.GoblinWarlord;
import com.mmmo.mob.kinds.FlowerBee;
import com.mmmo.mob.kinds.GoldenChicken;
import com.mmmo.mob.kinds.CrystalBison;
import com.mmmo.npc.NpcEntity;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** モブ・飛び道具の登録簿。足す時は KNOWHOW §5.3「モブ」を全部埋める(能力値と描画の登録漏れは落ちる)。 */
public final class ModEntityTypes {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Mmmo.MOD_ID);

    /** 魔力弾(杖の通常攻撃と強攻撃)。描画は client/ClientSetup の onRenderers(模型なし、粒子の尾)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<MagicBolt>> MAGIC_BOLT = ENTITY_TYPES.register("magic_bolt",
            () -> EntityType.Builder.<MagicBolt>of(MagicBolt::new, MobCategory.MISC).sized(0.3F, 0.3F).clientTrackingRange(6).updateInterval(1).noSave().build("magic_bolt"));

    /** 地面や壁に落ちている投刃士の刃(skill/BladeMarker。見た目だけ。保存しない。2026-11-27)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.skill.BladeMarker>> THROWN_BLADE = ENTITY_TYPES.register("thrown_blade",
            () -> EntityType.Builder.<com.mmmo.skill.BladeMarker>of(com.mmmo.skill.BladeMarker::new, MobCategory.MISC).sized(0.3F, 0.3F).clientTrackingRange(6).updateInterval(2).noSave().build("thrown_blade"));

    /** 投げた薬(craft/ThrownBrew。依頼者の指示 2026-11-17)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.craft.ThrownBrew>> THROWN_BREW = ENTITY_TYPES.register("thrown_brew",
            () -> EntityType.Builder.<com.mmmo.craft.ThrownBrew>of(com.mmmo.craft.ThrownBrew::new, MobCategory.MISC).sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(10).build("thrown_brew"));

    // ---- 敵(mob/kinds)。足したら: 能力値(onAttributes)、描画(ClientSetup)、定義(rpg/mobs)、技の時刻と動き(tools/gen_mobs.py)、卵(ModItems)、名前
    public static final DeferredHolder<EntityType<?>, EntityType<MeadowSlime>> MEADOW_SLIME = mob("meadow_slime", MeadowSlime::new, 0.9F, 0.8F);
    public static final DeferredHolder<EntityType<?>, EntityType<PlainsWolf>> PLAINS_WOLF = mob("plains_wolf", PlainsWolf::new, 0.8F, 0.9F);
    public static final DeferredHolder<EntityType<?>, EntityType<HornedBoar>> HORNED_BOAR = mob("horned_boar", HornedBoar::new, 1.1F, 1.1F);
    public static final DeferredHolder<EntityType<?>, EntityType<Goblin>> GOBLIN = mob("goblin", Goblin::new, 0.6F, 1.4F);
    /** ボス(古の風穴の主)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<GaleWarden>> GALE_WARDEN = mob("gale_warden", GaleWarden::new, boss(2.2F), boss(3.4F));

    // エルダ大森林(P4)。雑魚 6 と精鋭 2
    public static final DeferredHolder<EntityType<?>, EntityType<MossWolf>> MOSS_WOLF = mob("moss_wolf", MossWolf::new, 0.8F, 0.9F);
    public static final DeferredHolder<EntityType<?>, EntityType<HornedDeer>> HORNED_DEER = mob("horned_deer", HornedDeer::new, 0.9F, 1.6F);
    public static final DeferredHolder<EntityType<?>, EntityType<ThornSpider>> THORN_SPIDER = mob("thorn_spider", ThornSpider::new, 1.1F, 0.7F);
    public static final DeferredHolder<EntityType<?>, EntityType<SporeFungus>> SPORE_FUNGUS = mob("spore_fungus", SporeFungus::new, 0.8F, 1.3F);
    public static final DeferredHolder<EntityType<?>, EntityType<Wisp>> WISP = mob("wisp", Wisp::new, 0.7F, 1.6F);
    public static final DeferredHolder<EntityType<?>, EntityType<HollowMan>> HOLLOW_MAN = mob("hollow_man", HollowMan::new, 0.7F, 2.2F);
    public static final DeferredHolder<EntityType<?>, EntityType<SaplingSentinel>> SAPLING_SENTINEL = mob("sapling_sentinel", SaplingSentinel::new, 1.4F, 3.0F);
    public static final DeferredHolder<EntityType<?>, EntityType<QueenSpider>> QUEEN_SPIDER = mob("queen_spider", QueenSpider::new, 1.9F, 1.2F);
    public static final DeferredHolder<EntityType<?>, EntityType<BlightedSpirit>> BLIGHTED_SPIRIT = mob("blighted_spirit", BlightedSpirit::new, boss(2.4F), boss(3.6F));
    public static final DeferredHolder<EntityType<?>, EntityType<MossWolfKing>> MOSS_WOLF_KING = mob("moss_wolf_king", MossWolfKing::new, boss(1.75F), boss(2.0F));
    public static final DeferredHolder<EntityType<?>, EntityType<WalkingAncient>> WALKING_ANCIENT = mob("walking_ancient", WalkingAncient::new, boss(2.4F), boss(5.1F));
    public static final DeferredHolder<EntityType<?>, EntityType<HollowKnight>> HOLLOW_KNIGHT = mob("hollow_knight", HollowKnight::new, boss(0.9F), boss(2.75F));
    public static final DeferredHolder<EntityType<?>, EntityType<HornBeetle>> HORN_BEETLE = mob("horn_beetle", HornBeetle::new, 0.8F, 0.6F);
    public static final DeferredHolder<EntityType<?>, EntityType<BeetleQueen>> BEETLE_QUEEN = mob("beetle_queen", BeetleQueen::new, boss(2.2F), boss(1.5F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.FrostWolf>> FROST_WOLF = mob("frost_wolf", com.mmmo.mob.kinds.FrostWolf::new, 0.8F, 0.9F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.IceIbex>> ICE_IBEX = mob("ice_ibex", com.mmmo.mob.kinds.IceIbex::new, 0.9F, 1.6F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.SnowLeopard>> SNOW_LEOPARD = mob("snow_leopard", com.mmmo.mob.kinds.SnowLeopard::new, 0.8F, 0.9F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.FrostSprite>> FROST_SPRITE = mob("frost_sprite", com.mmmo.mob.kinds.FrostSprite::new, 0.6F, 1.4F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.FrozenKeeper>> FROZEN_KEEPER = mob("frozen_keeper", com.mmmo.mob.kinds.FrozenKeeper::new, 1.4F, 3.0F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.KeyHunter>> KEY_HUNTER = mob("key_hunter", com.mmmo.mob.kinds.KeyHunter::new, 0.6F, 1.9F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.IceApe>> ICE_APE = mob("ice_ape", com.mmmo.mob.kinds.IceApe::new, 1.5F, 2.9F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.HunterCaptain>> HUNTER_CAPTAIN = mob("hunter_captain", com.mmmo.mob.kinds.HunterCaptain::new, 0.7F, 2.2F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.SnowLeopardQueen>> SNOW_LEOPARD_QUEEN = mob("snow_leopard_queen", com.mmmo.mob.kinds.SnowLeopardQueen::new, boss(1.4F), boss(1.5F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.IceApeKing>> ICE_APE_KING = mob("ice_ape_king", com.mmmo.mob.kinds.IceApeKing::new, boss(1.9F), boss(3.6F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.CoinAgent>> COIN_AGENT = mob("coin_agent", com.mmmo.mob.kinds.CoinAgent::new, boss(0.8F), boss(2.5F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.GlacierWorm>> GLACIER_WORM = mob("glacier_worm", com.mmmo.mob.kinds.GlacierWorm::new, boss(2.4F), boss(2.4F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.FrostWyvern>> FROST_WYVERN = mob("frost_wyvern", com.mmmo.mob.kinds.FrostWyvern::new, boss(2.0F), boss(1.6F));
    public static final DeferredHolder<EntityType<?>, EntityType<CoinSerpent>> COIN_SERPENT = mob("coin_serpent", CoinSerpent::new, boss(2.0F), boss(2.0F));
    public static final DeferredHolder<EntityType<?>, EntityType<PuppetQueen>> PUPPET_QUEEN = mob("puppet_queen", PuppetQueen::new, boss(2.2F), boss(2.2F));
    // ノクト湿地(P4)の祭壇の主 3。鯨は当たり判定を地面から立つ柱にし、見た目だけ浮かせる
    public static final DeferredHolder<EntityType<?>, EntityType<EndlessProcession>> ENDLESS_PROCESSION = mob("endless_procession", EndlessProcession::new, boss(2.2F), boss(1.7F));
    public static final DeferredHolder<EntityType<?>, EntityType<BellHermit>> BELL_HERMIT = mob("bell_hermit", BellHermit::new, boss(2.4F), boss(3.6F));
    public static final DeferredHolder<EntityType<?>, EntityType<GrudgeWhale>> GRUDGE_WHALE = mob("grudge_whale", GrudgeWhale::new, boss(3.0F), boss(4.6F));
    // ノクト湿地(P4)。雑魚と精鋭 8(願いの裏返し 8 つ)
    public static final DeferredHolder<EntityType<?>, EntityType<CoffinTurtle>> COFFIN_TURTLE = mob("coffin_turtle", CoffinTurtle::new, 1.5F, 1.1F);
    public static final DeferredHolder<EntityType<?>, EntityType<LanternHeron>> LANTERN_HERON = mob("lantern_heron", LanternHeron::new, 0.8F, 2.0F);
    public static final DeferredHolder<EntityType<?>, EntityType<CoinLoach>> COIN_LOACH = mob("coin_loach", CoinLoach::new, 1.5F, 0.8F);
    public static final DeferredHolder<EntityType<?>, EntityType<EyeToad>> EYE_TOAD = mob("eye_toad", EyeToad::new, 1.3F, 1.2F);
    public static final DeferredHolder<EntityType<?>, EntityType<WeedEmbracer>> WEED_EMBRACER = mob("weed_embracer", WeedEmbracer::new, 0.9F, 2.0F);
    public static final DeferredHolder<EntityType<?>, EntityType<RottenBoatman>> ROTTEN_BOATMAN = mob("rotten_boatman", RottenBoatman::new, 0.8F, 2.2F);
    public static final DeferredHolder<EntityType<?>, EntityType<PeatWalker>> PEAT_WALKER = mob("peat_walker", PeatWalker::new, 0.8F, 2.1F);
    public static final DeferredHolder<EntityType<?>, EntityType<PuppetSpider>> PUPPET_SPIDER = mob("puppet_spider", PuppetSpider::new, 1.5F, 1.0F);
    // 場所ごとの変種 10(mob/Variants。依頼者の決定 2026-12-24)。大きさは元の種類と同じ
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.WindWolf>> WIND_WOLF = mob("wind_wolf", com.mmmo.mob.kinds.WindWolf::new, 0.8F, 0.9F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.WheatWolf>> WHEAT_WOLF = mob("wheat_wolf", com.mmmo.mob.kinds.WheatWolf::new, 0.8F, 0.9F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.ScrapBoar>> SCRAP_BOAR = mob("scrap_boar", com.mmmo.mob.kinds.ScrapBoar::new, 1.1F, 1.1F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.HiveBoar>> HIVE_BOAR = mob("hive_boar", com.mmmo.mob.kinds.HiveBoar::new, 1.1F, 1.1F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.LakeWolf>> LAKE_WOLF = mob("lake_wolf", com.mmmo.mob.kinds.LakeWolf::new, 0.8F, 0.9F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.MineWolf>> MINE_WOLF = mob("mine_wolf", com.mmmo.mob.kinds.MineWolf::new, 0.8F, 0.9F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.JarBandit>> JAR_BANDIT = mob("jar_bandit", com.mmmo.mob.kinds.JarBandit::new, 0.7F, 2.1F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.HourglassBandit>> HOURGLASS_BANDIT = mob("hourglass_bandit", com.mmmo.mob.kinds.HourglassBandit::new, 0.7F, 2.1F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.MesaJackal>> MESA_JACKAL = mob("mesa_jackal", com.mmmo.mob.kinds.MesaJackal::new, calm(0.8F), calm(0.9F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.BoltJackal>> BOLT_JACKAL = mob("bolt_jackal", com.mmmo.mob.kinds.BoltJackal::new, calm(0.8F), calm(0.9F));
    // リーフェ P4 の新しい敵
    public static final DeferredHolder<EntityType<?>, EntityType<Scarecrow>> SCARECROW = mob("scarecrow", Scarecrow::new, 0.6F, 1.7F);
    public static final DeferredHolder<EntityType<?>, EntityType<GoblinWarlord>> GOBLIN_WARLORD = mob("goblin_warlord", GoblinWarlord::new, 0.9F, 2.0F);
    public static final DeferredHolder<EntityType<?>, EntityType<FlowerBee>> FLOWER_BEE = mob("flower_bee", FlowerBee::new, 0.6F, 1.3F);
    // 金の鶏(全地域でまれに。経験値の宝)
    public static final DeferredHolder<EntityType<?>, EntityType<GoldenChicken>> GOLDEN_CHICKEN = mob("golden_chicken", GoldenChicken::new, 0.6F, 1.0F);
    public static final DeferredHolder<EntityType<?>, EntityType<CrystalBison>> CRYSTAL_BISON = mob("crystal_bison", CrystalBison::new, 1.5F, 1.6F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.PlainsWolfLord>> PLAINS_WOLF_LORD = mob("plains_wolf_lord", com.mmmo.mob.kinds.PlainsWolfLord::new, boss(1.6F), boss(1.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.HornedBoarLord>> HORNED_BOAR_LORD = mob("horned_boar_lord", com.mmmo.mob.kinds.HornedBoarLord::new, boss(2.4F), boss(2.6F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.MeadowSlimeLord>> MEADOW_SLIME_LORD = mob("meadow_slime_lord", com.mmmo.mob.kinds.MeadowSlimeLord::new, boss(2.3F), boss(2.1F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.GoblinChief>> GOBLIN_CHIEF = mob("goblin_chief", com.mmmo.mob.kinds.GoblinChief::new, boss(1.0F), boss(2.2F));

    // カルム荒野(P4)。雑魚 6 と精鋭 2。人型以外は雑魚も精鋭も 2 倍の大きさ
    public static final DeferredHolder<EntityType<?>, EntityType<SandSwimmer>> SAND_SWIMMER = mob("sand_swimmer", SandSwimmer::new, calm(1.0F), calm(0.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<SaltScorpion>> SALT_SCORPION = mob("salt_scorpion", SaltScorpion::new, calm(1.1F), calm(0.7F));
    public static final DeferredHolder<EntityType<?>, EntityType<CoinJackal>> COIN_JACKAL = mob("coin_jackal", CoinJackal::new, calm(0.8F), calm(0.9F));
    public static final DeferredHolder<EntityType<?>, EntityType<Bandit>> BANDIT = mob("bandit", Bandit::new, 0.7F, 2.1F);
    public static final DeferredHolder<EntityType<?>, EntityType<DustWraith>> DUST_WRAITH = mob("dust_wraith", DustWraith::new, calm(0.7F), calm(1.6F));
    public static final DeferredHolder<EntityType<?>, EntityType<UrnGuard>> URN_GUARD = mob("urn_guard", UrnGuard::new, calm(1.4F), calm(3.0F));
    public static final DeferredHolder<EntityType<?>, EntityType<BanditChief>> BANDIT_CHIEF = mob("bandit_chief", BanditChief::new, 0.9F, 2.7F);
    public static final DeferredHolder<EntityType<?>, EntityType<GreatSaltScorpion>> GREAT_SALT_SCORPION = mob("great_salt_scorpion", GreatSaltScorpion::new, calm(1.9F), calm(1.2F));
    // 双つの巨き拳(カルム・グラシエ・ノクトのダンジョンの中ボス。2 体で 1 組。2026-11-26)
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.FistTwin>> FIST_TWIN = mob("fist_twin", com.mmmo.mob.kinds.FistTwin::new, 1.6F, 1.6F);
    // 願いの大祭殿の主(器の番人の 2 倍の体 × ボスの 1.5 倍)
    public static final DeferredHolder<EntityType<?>, EntityType<VesselColossus>> VESSEL_COLOSSUS = mob("vessel_colossus", VesselColossus::new, boss(calm(1.4F)), boss(calm(3.0F)));
    // 盗賊の砦の主(盗賊の 1.2 倍の体 × ボスの 1.5 倍)
    public static final DeferredHolder<EntityType<?>, EntityType<BanditLord>> BANDIT_LORD = mob("bandit_lord", BanditLord::new, boss(0.84F), boss(2.52F));
    public static final DeferredHolder<EntityType<?>, EntityType<CoinScarab>> COIN_SCARAB = mob("coin_scarab", CoinScarab::new, calm(1.0F), calm(0.6F));
    public static final DeferredHolder<EntityType<?>, EntityType<MirageFox>> MIRAGE_FOX = mob("mirage_fox", MirageFox::new, calm(0.7F), calm(0.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<FireVulture>> FIRE_VULTURE = mob("fire_vulture", FireVulture::new, calm(0.8F), calm(1.0F));
    // カルムの祭壇の主(依頼者の決定 2026-11-14)
    public static final DeferredHolder<EntityType<?>, EntityType<SandSerpent>> SAND_SERPENT = mob("sand_serpent", SandSerpent::new, boss(2.2F), boss(1.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<GoldLion>> GOLD_LION = mob("gold_lion", GoldLion::new, boss(1.9F), boss(2.2F));
    public static final DeferredHolder<EntityType<?>, EntityType<MirageQueen>> MIRAGE_QUEEN = mob("mirage_queen", MirageQueen::new, boss(1.8F), boss(2.0F));
    /** カルムの塩原の夜の主「灯蛾の群れ」(依頼者の指示 2026-11-19)。大きさは剣の形(形ごとの当たり判定は MothSwarm が変える)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.MothSwarm>> MOTH_SWARM = mob("moth_swarm", com.mmmo.mob.kinds.MothSwarm::new, boss(1.75F), boss(4.4F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.AshPhoenix>> ASH_PHOENIX = mob("ash_phoenix", com.mmmo.mob.kinds.AshPhoenix::new, boss(1.8F), boss(2.8F));
    /** 火口の竜(灰都の火山の主)。体は部位(mob/parts)。本体の箱は胸(地面から胸の上まで)。高さ 6.8 なので大きさの倍率は 1 のまま(描画で 2.8 倍)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.CraterDragon>> CRATER_DRAGON = mob("crater_dragon", com.mmmo.mob.kinds.CraterDragon::new, 3.4F, 6.8F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.AshPage>> ASH_PAGE = mob("ash_page", com.mmmo.mob.kinds.AshPage::new, 1.0F, 1.6F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.MaskOwl>> MASK_OWL = mob("mask_owl", com.mmmo.mob.kinds.MaskOwl::new, boss(1.6F), boss(2.6F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.StarRam>> STAR_RAM = mob("star_ram", com.mmmo.mob.kinds.StarRam::new, boss(2.0F), boss(2.8F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.OrchestraConductor>> ORCHESTRA_CONDUCTOR = mob("orchestra_conductor", com.mmmo.mob.kinds.OrchestraConductor::new, boss(1.1F), boss(3.4F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.OrchestraMusician>> ORCHESTRA_VIOLIN = mob("orchestra_violin", com.mmmo.mob.kinds.OrchestraMusician::new, 0.9F, 2.75F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.OrchestraMusician>> ORCHESTRA_HORN = mob("orchestra_horn", com.mmmo.mob.kinds.OrchestraMusician::new, 0.9F, 2.75F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.OrchestraMusician>> ORCHESTRA_HARP = mob("orchestra_harp", com.mmmo.mob.kinds.OrchestraMusician::new, 0.9F, 2.75F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.TaxCollector>> TAX_COLLECTOR = mob("tax_collector", com.mmmo.mob.kinds.TaxCollector::new, boss(1.2F), boss(3.8F));
    // ダンジョンの中ボス(地域ごとに 1 体。2026-11-27)
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.CrystalMole>> CRYSTAL_MOLE = mob("crystal_mole", com.mmmo.mob.kinds.CrystalMole::new, boss(1.5F), boss(1.1F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.RootboundBear>> ROOTBOUND_BEAR = mob("rootbound_bear", com.mmmo.mob.kinds.RootboundBear::new, boss(1.7F), boss(1.9F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.TilePangolin>> TILE_PANGOLIN = mob("tile_pangolin", com.mmmo.mob.kinds.TilePangolin::new, boss(1.6F), boss(1.6F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.SoulCrocodile>> SOUL_CROCODILE = mob("soul_crocodile", com.mmmo.mob.kinds.SoulCrocodile::new, boss(1.8F), boss(1.4F));
    /** カルムの倒れかけた巨像の主(緑青浴びの大髭鷲。2026-11-29)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.BronzeVulture>> BRONZE_VULTURE = mob("bronze_vulture", com.mmmo.mob.kinds.BronzeVulture::new, boss(1.8F), boss(2.6F));
    /** グラシエの凍った大滝の主(凍て鯉の登り竜。2026-11-29)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.FrostKoi>> FROST_KOI = mob("frost_koi", com.mmmo.mob.kinds.FrostKoi::new, boss(2.4F), boss(1.8F));
    /** ノクトの巨獣の骸の主(骨纏いの鬼火。2026-11-29)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.WispShroud>> WISP_SHROUD = mob("wisp_shroud", com.mmmo.mob.kinds.WispShroud::new, boss(2.0F), boss(2.6F));
    /** エルダの千年樹の洞の主(樹冠の織り主。2026-11-29)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.CanopyWeaver>> CANOPY_WEAVER = mob("canopy_weaver", com.mmmo.mob.kinds.CanopyWeaver::new, boss(2.6F), boss(1.6F));
    /** 灰都の浮き島の連なりの主(灰都の空守り。2026-11-29)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.SkyWarden>> SKY_WARDEN = mob("sky_warden", com.mmmo.mob.kinds.SkyWarden::new, boss(2.0F), boss(2.6F));
    // 灰都の骨の雑魚と裏ボス(2026-11-29)。衛兵 = 人型の 1.15 倍、猟犬 = 狼の 1.4 倍、王 = 灰に埋まった上半身(描画 2.5 倍)
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.AshBoneGuard>> ASH_BONE_GUARD = mob("ash_bone_guard", com.mmmo.mob.kinds.AshBoneGuard::new, 0.7F, 2.2F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.PageScribe>> PAGE_SCRIBE = mob("page_scribe", com.mmmo.mob.kinds.PageScribe::new, 0.6F, 1.9F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.CoinBoneHound>> COIN_BONE_HOUND = mob("coin_bone_hound", com.mmmo.mob.kinds.CoinBoneHound::new, 1.0F, 1.3F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.SunkenAshKing>> SUNKEN_ASH_KING = mob("sunken_ash_king", com.mmmo.mob.kinds.SunkenAshKing::new, 6.0F, 10.0F);

    // ファンタジーの敵 22 体(2026-12-10。tools/gen_fantasy_mobs.py)
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.RollingStone>> ROLLING_STONE = mob("rolling_stone", com.mmmo.mob.kinds.RollingStone::new, 0.8F, 1.04F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.FlowerPixie>> FLOWER_PIXIE = mob("flower_pixie", com.mmmo.mob.kinds.FlowerPixie::new, 0.39F, 0.91F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.Mandragora>> MANDRAGORA = mob("mandragora", com.mmmo.mob.kinds.Mandragora::new, 0.42F, 0.96F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.ChestMimic>> CHEST_MIMIC = mob("chest_mimic", com.mmmo.mob.kinds.ChestMimic::new, 0.9F, 0.9F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.Dryad>> DRYAD = mob("dryad", com.mmmo.mob.kinds.Dryad::new, 0.59F, 1.87F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.CentaurArcher>> CENTAUR_ARCHER = mob("centaur_archer", com.mmmo.mob.kinds.CentaurArcher::new, 1.32F, 2.64F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.BlackUnicorn>> BLACK_UNICORN = mob("black_unicorn", com.mmmo.mob.kinds.BlackUnicorn::new, 1.02F, 1.7F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.LampDjinn>> LAMP_DJINN = mob("lamp_djinn", com.mmmo.mob.kinds.LampDjinn::new, 0.95F, 2.28F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.GlassGolem>> GLASS_GOLEM = mob("glass_golem", com.mmmo.mob.kinds.GlassGolem::new, 1.44F, 3.0F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.Lamia>> LAMIA = mob("lamia", com.mmmo.mob.kinds.Lamia::new, 1.15F, 2.18F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.Manticore>> MANTICORE = mob("manticore", com.mmmo.mob.kinds.Manticore::new, 1.89F, 2.43F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.RimeElemental>> RIME_ELEMENTAL = mob("rime_elemental", com.mmmo.mob.kinds.RimeElemental::new, 1.2F, 2.64F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.BlizzardHarpy>> BLIZZARD_HARPY = mob("blizzard_harpy", com.mmmo.mob.kinds.BlizzardHarpy::new, 0.81F, 1.53F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.Griffon>> GRIFFON = mob("griffon", com.mmmo.mob.kinds.Griffon::new, 2.1F, 2.52F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.FrostGiant>> FROST_GIANT = mob("frost_giant", com.mmmo.mob.kinds.FrostGiant::new, 2.32F, 4.93F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.MireTroll>> MIRE_TROLL = mob("mire_troll", com.mmmo.mob.kinds.MireTroll::new, 2.03F, 3.48F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.Banshee>> BANSHEE = mob("banshee", com.mmmo.mob.kinds.Banshee::new, 1.36F, 3.57F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.MireLich>> MIRE_LICH = mob("mire_lich", com.mmmo.mob.kinds.MireLich::new, 0.95F, 2.62F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.MireHydra>> MIRE_HYDRA = mob("mire_hydra", com.mmmo.mob.kinds.MireHydra::new, 2.7F, 3.3F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.AshIfrit>> ASH_IFRIT = mob("ash_ifrit", com.mmmo.mob.kinds.AshIfrit::new, 1.1F, 2.5F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.ObsidianGargoyle>> OBSIDIAN_GARGOYLE = mob("obsidian_gargoyle", com.mmmo.mob.kinds.ObsidianGargoyle::new, 0.85F, 1.44F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.Chimera>> CHIMERA = mob("chimera", com.mmmo.mob.kinds.Chimera::new, 2.16F, 2.7F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.GlacierMammoth>> GLACIER_MAMMOTH = mob("glacier_mammoth", com.mmmo.mob.kinds.GlacierMammoth::new, boss(2.0F), boss(2.4F));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.ShadowPuppet>> SHADOW_PUPPET = mob("shadow_puppet", com.mmmo.mob.kinds.ShadowPuppet::new, boss(0.9F), boss(3.0F));
    /** 影の間の燭台(影絵の光の源)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.world.Candlestand>> CANDLESTAND = ENTITY_TYPES.register("candlestand",
            () -> EntityType.Builder.<com.mmmo.world.Candlestand>of(com.mmmo.world.Candlestand::new, MobCategory.MISC).sized(0.6F, 1.6F).clientTrackingRange(8).noSave()
                    .build("candlestand"));

    /** 星の水晶(星降りの大角羊が落とした星。world/StarCrystal)。保存しない。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.world.StarCrystal>> STAR_CRYSTAL = ENTITY_TYPES.register("star_crystal",
            () -> EntityType.Builder.<com.mmmo.world.StarCrystal>of(com.mmmo.world.StarCrystal::new, MobCategory.MISC).sized(1.2F, 2.0F).clientTrackingRange(8).noSave()
                    .build("star_crystal"));

    /** 大隕石(火口の竜のレイドの技。mob/prop/Meteor。大きさ・見える距離・更新の間隔は元の Modular Staves と同じ)。保存しない。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.prop.Meteor>> METEOR = ENTITY_TYPES.register("meteor",
            () -> EntityType.Builder.<com.mmmo.mob.prop.Meteor>of(com.mmmo.mob.prop.Meteor::new, MobCategory.MISC).sized(8.0F, 8.0F).noSave().fireImmune()
                    .clientTrackingRange(24).updateInterval(1).build("meteor"));
    /** 灰の王の手(場の外の王が場へ伸ばす手。傷は王へ回る。mob/prop/KingHand。2026-12-08)。保存しない。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.prop.KingHand>> ASH_KING_HAND = ENTITY_TYPES.register("ash_king_hand",
            () -> EntityType.Builder.<com.mmmo.mob.prop.KingHand>of(com.mmmo.mob.prop.KingHand::new, MobCategory.MISC).sized(com.mmmo.mob.prop.KingHand.WIDTH, com.mmmo.mob.prop.KingHand.HEIGHT)
                    .clientTrackingRange(10).noSave().build("ash_king_hand"));
    /** 壊せる氷の物(氷晶の飛竜の檻と星。mob/prop/IceProp)。保存しない。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.prop.IceProp>> ICE_PROP = ENTITY_TYPES.register("ice_prop",
            () -> EntityType.Builder.<com.mmmo.mob.prop.IceProp>of(com.mmmo.mob.prop.IceProp::new, MobCategory.MISC).sized(1.9F, 2.7F).clientTrackingRange(10).noSave()
                    .build("ice_prop"));

    /** NPC(npc/NpcEntity)。描画は client/npc/NpcRenderer。 */
    /** 朽ち舟の小舟(ミオクリの舟大工)。大きさはバニラの舟と同じ。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.world.NoctSkiff>> NOCT_SKIFF = ENTITY_TYPES.register("noct_skiff",
            () -> EntityType.Builder.<com.mmmo.world.NoctSkiff>of(com.mmmo.world.NoctSkiff::new, MobCategory.MISC).sized(1.375F, 0.5625F).eyeHeight(0.5625F).clientTrackingRange(10).build("noct_skiff"));
    public static final DeferredHolder<EntityType<?>, EntityType<NpcEntity>> NPC = ENTITY_TYPES.register("npc",
            () -> EntityType.Builder.<NpcEntity>of(NpcEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).clientTrackingRange(10).build("npc"));

    /** ギルドの護衛の依頼人(guild/EscortEntity)。描画は NPC と同じ。保存しない。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.guild.EscortEntity>> ESCORT = ENTITY_TYPES.register("escort",
            () -> EntityType.Builder.<com.mmmo.guild.EscortEntity>of(com.mmmo.guild.EscortEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).clientTrackingRange(10).noSave().build("escort"));

    /** 露天商(economy/PeddlerEntity)。描画は NPC と同じ。保存しない。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.economy.PeddlerEntity>> PEDDLER = ENTITY_TYPES.register("peddler",
            () -> EntityType.Builder.<com.mmmo.economy.PeddlerEntity>of(com.mmmo.economy.PeddlerEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).clientTrackingRange(10).noSave().build("peddler"));

    /** 酒場のカードの相手(tavern/CardDealerEntity)。描画は NPC と同じ。保存しない。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.tavern.CardDealerEntity>> CARD_DEALER = ENTITY_TYPES.register("card_dealer",
            () -> EntityType.Builder.<com.mmmo.tavern.CardDealerEntity>of(com.mmmo.tavern.CardDealerEntity::new, MobCategory.MISC).sized(0.6F, 1.95F).clientTrackingRange(10).noSave().build("card_dealer"));

    /** 灰都の湖の主「灰呑み」(world/LakeMaw。依頼者の指示 2026-11-19)。体は約 80 ブロック(当たり判定は小さく、描画の範囲だけ広い)。遠くから見え、毎 tick 送る。保存しない。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.world.LakeMaw>> LAKE_MAW = ENTITY_TYPES.register("lake_maw",
            () -> EntityType.Builder.<com.mmmo.world.LakeMaw>of(com.mmmo.world.LakeMaw::new, MobCategory.MISC).sized(4F, 4F).clientTrackingRange(20).updateInterval(1).fireImmune().noSave()
                    .build("lake_maw"));

    /** 渡し守の舟(world/FerryBoat。灰の湖を渡るミニゲーム。2026-11-30)。毎 tick 送る。保存しない。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.world.FerryBoat>> FERRY_BOAT = ENTITY_TYPES.register("ferry_boat",
            () -> EntityType.Builder.<com.mmmo.world.FerryBoat>of(com.mmmo.world.FerryBoat::new, MobCategory.MISC).sized(1.6F, 0.6F).clientTrackingRange(10).updateInterval(1).fireImmune().noSave()
                    .build("ferry_boat"));


    /** 傀儡子の傀儡(skill/puppet。盾と術)。保存しない。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.skill.puppet.Puppet>> PUPPET_GUARD = ENTITY_TYPES.register("puppet_guard",
            () -> EntityType.Builder.<com.mmmo.skill.puppet.Puppet>of(com.mmmo.skill.puppet.Puppet::new, MobCategory.MISC).sized(0.6F, 1.5F).clientTrackingRange(10).noSave().build("puppet_guard"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.skill.puppet.Puppet>> PUPPET_MAGE = ENTITY_TYPES.register("puppet_mage",
            () -> EntityType.Builder.<com.mmmo.skill.puppet.Puppet>of(com.mmmo.skill.puppet.Puppet::new, MobCategory.MISC).sized(0.6F, 1.5F).clientTrackingRange(10).noSave().build("puppet_mage"));

    /** 自分の馬(mount/MountEntity)。描画は client/mount/MountRenderer。保存しない(笛で呼ぶたびに作る)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mount.MountEntity>> MOUNT_HORSE = ENTITY_TYPES.register("mount_horse",
            () -> EntityType.Builder.<com.mmmo.mount.MountEntity>of(com.mmmo.mount.MountEntity::new, MobCategory.CREATURE).sized(1.5F, 2.0F).passengerAttachments(2.05F)
                    .clientTrackingRange(10).noSave().build("mount_horse"));

    /** 騎乗用のワイバーン(mount/WyvernEntity)。描画は client/mount/WyvernRenderer。保存しない(飛竜の角笛で呼ぶたびに作る)。乗り手は背の肩の間(tools/dragon/gen_mount_wyvern.py の SEAT)。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mount.WyvernEntity>> MOUNT_WYVERN = ENTITY_TYPES.register(com.mmmo.mount.WyvernEntity.ID,
            () -> EntityType.Builder.<com.mmmo.mount.WyvernEntity>of(com.mmmo.mount.WyvernEntity::new, MobCategory.CREATURE).sized(2.2F, 2.9F).passengerAttachments(2.6F)
                    .clientTrackingRange(10).noSave().build(com.mmmo.mount.WyvernEntity.ID));
    /** 召喚士が呼ぶ獣と浮かぶ物(skill/summon。前のデザリアの召喚を戻した。2026-11-22)。保存しない。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.skill.summon.SummonWolf>> SUMMON_WOLF = ENTITY_TYPES.register("summon_wolf",
            () -> EntityType.Builder.<com.mmmo.skill.summon.SummonWolf>of(com.mmmo.skill.summon.SummonWolf::new, MobCategory.MISC).sized(0.6F, 0.85F).clientTrackingRange(10).noSave().build("summon_wolf"));
    /** 変身型デザリアの獣の見た目(クライアントだけで作る。世界には出さない。2026-11-23)。 */
    // 首なしの槍騎士 3 体と、その馬(描くだけ・冥馬の霊。2026-11-25)。当たりは馬ごとの大きさ
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.WanderKnight>> WANDER_KNIGHT = mob("wander_knight", com.mmmo.mob.kinds.WanderKnight::new, 1.4F, 3.1F);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.MistRider>> MIST_RIDER = mob("mist_rider", com.mmmo.mob.kinds.MistRider::new,
            boss(1.4F * (float) com.mmmo.mob.kinds.Lancers.RIDER_K), boss(3.1F * (float) com.mmmo.mob.kinds.Lancers.RIDER_K));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.AshLancer>> ASH_LANCER = mob("ash_lancer", com.mmmo.mob.kinds.AshLancer::new,
            boss(1.4F * (float) com.mmmo.mob.kinds.Lancers.RIDER_K), boss(3.1F * (float) com.mmmo.mob.kinds.Lancers.RIDER_K));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.mob.kinds.KnightSteed>> KNIGHT_STEED = ENTITY_TYPES.register("knight_steed",
            () -> EntityType.Builder.<com.mmmo.mob.kinds.KnightSteed>of(com.mmmo.mob.kinds.KnightSteed::new, MobCategory.MISC).sized(1.4F, 1.6F).clientTrackingRange(10).updateInterval(1).noSave()
                    .build("knight_steed"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.desaria.morph.MorphBeast>> MORPH_WOLF = ENTITY_TYPES.register("morph_wolf",
            () -> EntityType.Builder.<com.mmmo.desaria.morph.MorphBeast>of(com.mmmo.desaria.morph.MorphBeast::new, MobCategory.MISC).sized(0.8F, 1.2F).clientTrackingRange(1).noSave().noSummon().build("morph_wolf"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.desaria.morph.MorphBeast>> MORPH_APE = ENTITY_TYPES.register("morph_ape",
            () -> EntityType.Builder.<com.mmmo.desaria.morph.MorphBeast>of(com.mmmo.desaria.morph.MorphBeast::new, MobCategory.MISC).sized(1.2F, 1.4F).clientTrackingRange(1).noSave().noSummon().build("morph_ape"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.desaria.morph.MorphBeast>> MORPH_SPIDER = ENTITY_TYPES.register("morph_spider",
            () -> EntityType.Builder.<com.mmmo.desaria.morph.MorphBeast>of(com.mmmo.desaria.morph.MorphBeast::new, MobCategory.MISC).sized(1.6F, 0.9F).clientTrackingRange(1).noSave().noSummon().build("morph_spider"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.desaria.morph.MorphBeast>> MORPH_RAVAGER = ENTITY_TYPES.register("morph_ravager",
            () -> EntityType.Builder.<com.mmmo.desaria.morph.MorphBeast>of(com.mmmo.desaria.morph.MorphBeast::new, MobCategory.MISC).sized(1.4F, 1.6F).clientTrackingRange(1).noSave().noSummon().build("morph_ravager"));
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.skill.summon.FloatingSummon>> FLOATING_SUMMON = ENTITY_TYPES.register("floating_summon",
            () -> EntityType.Builder.<com.mmmo.skill.summon.FloatingSummon>of(com.mmmo.skill.summon.FloatingSummon::new, MobCategory.MISC).sized(0.8F, 0.8F).clientTrackingRange(10).noSave().build("floating_summon"));

    /** 召喚士の巨き拳の拳(skill/summon/GiantFist)。保存しない。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.skill.summon.GiantFist>> GIANT_FIST = ENTITY_TYPES.register("giant_fist",
            () -> EntityType.Builder.<com.mmmo.skill.summon.GiantFist>of(com.mmmo.skill.summon.GiantFist::new, MobCategory.MISC).sized(1.2F, 1.2F).clientTrackingRange(10).updateInterval(1).noSave().fireImmune()
                    .build("giant_fist"));

    /** 騎乗型デザリアの騎獣(desaria/mount)。保存しない。 */

    private static <T extends MmmoMob> DeferredHolder<EntityType<?>, EntityType<T>> mob(String name, EntityType.EntityFactory<T> factory, float w, float h) {
        return ENTITY_TYPES.register(name, () -> EntityType.Builder.of(factory, MobCategory.MONSTER).sized(w, h).clientTrackingRange(10).build(name));
    }

    /** 主の魚(釣り。依頼者の決定 2026-12-13「五体自作」。fishing/LordFish)。アイテムと同じ ID(Hands-On Fishing が魚の実体を ID で探す)。保存しない。 */
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.fishing.LordFish>> LORD_MOON_EYE = lordFish("lord_moon_eye", com.mmmo.fishing.LordFish.Kind.MOON_EYE);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.fishing.LordFish>> LORD_MOSS_ANCIENT = lordFish("lord_moss_ancient", com.mmmo.fishing.LordFish.Kind.MOSS_ANCIENT);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.fishing.LordFish>> LORD_GLASS_SPRING = lordFish("lord_glass_spring", com.mmmo.fishing.LordFish.Kind.GLASS_SPRING);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.fishing.LordFish>> LORD_STAR_ICE = lordFish("lord_star_ice", com.mmmo.fishing.LordFish.Kind.STAR_ICE);
    public static final DeferredHolder<EntityType<?>, EntityType<com.mmmo.fishing.LordFish>> LORD_SILT_ANCIENT = lordFish("lord_silt_ancient", com.mmmo.fishing.LordFish.Kind.SILT_ANCIENT);

    private static DeferredHolder<EntityType<?>, EntityType<com.mmmo.fishing.LordFish>> lordFish(String name, com.mmmo.fishing.LordFish.Kind k) {
        return ENTITY_TYPES.register(name, () -> com.mmmo.fishing.LordFish.builder(k).build(name));
    }

    /** 型の主の魚の実体の型。 */
    public static EntityType<com.mmmo.fishing.LordFish> lordFish(com.mmmo.fishing.LordFish.Kind k) {
        return switch (k) {
            case MOON_EYE -> LORD_MOON_EYE.get();
            case MOSS_ANCIENT -> LORD_MOSS_ANCIENT.get();
            case GLASS_SPRING -> LORD_GLASS_SPRING.get();
            case STAR_ICE -> LORD_STAR_ICE.get();
            case SILT_ANCIENT -> LORD_SILT_ANCIENT.get();
        };
    }

    /** 敵の能力値(MOD のイベントバス。Mmmo で繋ぐ)。 */
    public static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(ICE_PROP.get(), com.mmmo.mob.prop.IceProp.attributes().build());
        event.put(ASH_KING_HAND.get(), com.mmmo.mob.prop.KingHand.attributes().build());
        for (var k : com.mmmo.fishing.LordFish.Kind.values()) event.put(lordFish(k), net.minecraft.world.entity.animal.AbstractFish.createAttributes().build());
        for (var t : java.util.List.of(MEADOW_SLIME, PLAINS_WOLF, HORNED_BOAR, GOBLIN, GALE_WARDEN,
                MOSS_WOLF, HORNED_DEER, THORN_SPIDER, SPORE_FUNGUS, WISP, HOLLOW_MAN, SAPLING_SENTINEL, QUEEN_SPIDER, BLIGHTED_SPIRIT,
                FROST_WYVERN, FROST_WOLF, ICE_IBEX, SNOW_LEOPARD, FROST_SPRITE, FROZEN_KEEPER, KEY_HUNTER, ICE_APE, HUNTER_CAPTAIN, GLACIER_WORM, SNOW_LEOPARD_QUEEN, ICE_APE_KING, COIN_AGENT,
                MOSS_WOLF_KING, WALKING_ANCIENT, HOLLOW_KNIGHT, HORN_BEETLE, BEETLE_QUEEN, COIN_SERPENT,
                COFFIN_TURTLE, LANTERN_HERON, COIN_LOACH, EYE_TOAD, WEED_EMBRACER, ROTTEN_BOATMAN, PEAT_WALKER, PUPPET_SPIDER, PUPPET_QUEEN,
                ENDLESS_PROCESSION, BELL_HERMIT, GRUDGE_WHALE,
                SAND_SWIMMER, SALT_SCORPION, COIN_JACKAL, BANDIT, DUST_WRAITH, URN_GUARD, BANDIT_CHIEF, GREAT_SALT_SCORPION, FIST_TWIN,
                COIN_SCARAB, MIRAGE_FOX, FIRE_VULTURE, VESSEL_COLOSSUS, BANDIT_LORD, SAND_SERPENT, GOLD_LION, MIRAGE_QUEEN, MOTH_SWARM, SHADOW_PUPPET, TAX_COLLECTOR,
                ORCHESTRA_CONDUCTOR, ORCHESTRA_VIOLIN, ORCHESTRA_HORN, ORCHESTRA_HARP, STAR_RAM, MASK_OWL, ASH_PHOENIX, ASH_PAGE, CRATER_DRAGON,
                WANDER_KNIGHT, MIST_RIDER, ASH_LANCER,
                SCARECROW, GOBLIN_WARLORD, FLOWER_BEE, CRYSTAL_BISON, GOBLIN_CHIEF, PLAINS_WOLF_LORD, HORNED_BOAR_LORD, MEADOW_SLIME_LORD, CRYSTAL_MOLE, ROOTBOUND_BEAR, TILE_PANGOLIN, SOUL_CROCODILE, GLACIER_MAMMOTH, BRONZE_VULTURE, FROST_KOI, WISP_SHROUD, CANOPY_WEAVER, SKY_WARDEN,
                ASH_BONE_GUARD, PAGE_SCRIBE, COIN_BONE_HOUND, SUNKEN_ASH_KING,
                ROLLING_STONE, FLOWER_PIXIE, MANDRAGORA, CHEST_MIMIC, WIND_WOLF, WHEAT_WOLF, SCRAP_BOAR, HIVE_BOAR, LAKE_WOLF, MINE_WOLF, JAR_BANDIT, HOURGLASS_BANDIT, MESA_JACKAL, BOLT_JACKAL, DRYAD, CENTAUR_ARCHER, BLACK_UNICORN, LAMP_DJINN, GLASS_GOLEM, LAMIA, MANTICORE, RIME_ELEMENTAL, BLIZZARD_HARPY, GRIFFON, FROST_GIANT, MIRE_TROLL, BANSHEE, MIRE_LICH, MIRE_HYDRA, ASH_IFRIT, OBSIDIAN_GARGOYLE, CHIMERA, GOLDEN_CHICKEN)) event.put(t.get(), MmmoMob.baseAttributes().build());
        event.put(NPC.get(), NpcEntity.attributes().build());
        event.put(ESCORT.get(), com.mmmo.guild.EscortEntity.attributes().build());
        event.put(PEDDLER.get(), NpcEntity.attributes().build());
        event.put(CARD_DEALER.get(), NpcEntity.attributes().build());
        event.put(PUPPET_GUARD.get(), com.mmmo.skill.puppet.Puppet.attributes().build());
        event.put(PUPPET_MAGE.get(), com.mmmo.skill.puppet.Puppet.attributes().build());
        event.put(MOUNT_HORSE.get(), com.mmmo.mount.MountEntity.attributes().build());
        event.put(MOUNT_WYVERN.get(), com.mmmo.mount.WyvernEntity.attributes().build());
        event.put(SUMMON_WOLF.get(), net.minecraft.world.entity.animal.Wolf.createAttributes().build());
        event.put(MORPH_WOLF.get(), net.minecraft.world.entity.LivingEntity.createLivingAttributes().build());
        event.put(MORPH_APE.get(), net.minecraft.world.entity.LivingEntity.createLivingAttributes().build());
        event.put(MORPH_SPIDER.get(), net.minecraft.world.entity.LivingEntity.createLivingAttributes().build());
        event.put(MORPH_RAVAGER.get(), net.minecraft.world.entity.LivingEntity.createLivingAttributes().build());
        event.put(FLOATING_SUMMON.get(), com.mmmo.skill.summon.FloatingSummon.attributes().build());
    }

    private ModEntityTypes() {}

    /** カルムの雑魚(人型を除く)の当たり判定の大きさ(MmmoMob.CALM_GROW 倍)。 */
    private static float calm(float v) {
        return (float) (v * com.mmmo.mob.MmmoMob.CALM_GROW);
    }

    /** ボスの当たり判定の大きさ(MmmoMob.BOSS_GROW 倍)。 */
    private static float boss(float v) {
        return (float) (v * com.mmmo.mob.MmmoMob.BOSS_GROW);
    }

}
