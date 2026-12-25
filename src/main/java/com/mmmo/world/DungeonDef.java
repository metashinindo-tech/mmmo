package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * ダンジョンの進み方(data/mmmo/rpg/dungeons/&lt;名前&gt;.json)。間取りは各ダンジョンの Layout、ここは封印・波・報酬・再使用時間。
 * 段(stage)ごとに: 部屋に入ると入口の通路を封じ、波を順に出す。全部倒すと入口と出口の通路を開け、次の段へ。
 * 最後の段の後、宝の間の金の床で報酬(初回だけ、クラスの武器の強い品)を受け取り、町へ帰る。
 *
 * @param cooldownTicks    再挑戦までの時間(主を倒した時から)
 * @param rewardLevel      報酬の武器のレベル(レア度はレア。上がり幅・個体差・追加効果は受け取った時に決まる)
 * @param stages           段の並び
 */
public record DungeonDef(int cooldownTicks, int rewardLevel, List<Stage> stages, int levelCap) {

    /** levelCap = 0(入った人のレベルに合わせない)。 */
    public DungeonDef(int cooldownTicks, int rewardLevel, List<Stage> stages) {
        this(cooldownTicks, rewardLevel, stages, 0);
    }

    /**
     * 敵と報酬のレベルに足す数(依頼者の指示 2026-12-09「死都のレベル上限を 60 までにして」)。
     * levelCap > rewardLevel のダンジョンは、中に居る人の一番高いレベル top に合わせて上がる: min(top, levelCap) − rewardLevel(0 より下にはならない)。
     * 例: 死都(報酬 50・上限 60)は、Lv50 までの人には今までどおり(敵 47〜50)、Lv60 の人には +10(敵 57〜60)。
     */
    public int boost(int top) {
        if (levelCap <= rewardLevel) return 0;
        return Math.max(0, Math.min(top, levelCap) - rewardLevel);
    }

    /** 段(trick = 部屋の仕掛け。無くてもよい。cave/DungeonTricks): 部屋、入口の通路(戦いの間は封じる)、出口の通路(倒すまで封じる)、波の並び。 */
    public record Stage(String room, String enter, String exit, List<List<Group>> waves, java.util.Optional<com.mmmo.world.cave.TrickDef> trick) {
        public Stage(String room, String enter, String exit, List<List<Group>> waves) {
            this(room, enter, exit, waves, java.util.Optional.empty());
        }

        public static final Codec<Stage> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("room").forGetter(Stage::room),
                Codec.STRING.fieldOf("enter").forGetter(Stage::enter),
                Codec.STRING.fieldOf("exit").forGetter(Stage::exit),
                Group.CODEC.listOf().listOf().fieldOf("waves").forGetter(Stage::waves),
                com.mmmo.world.cave.TrickDef.CODEC.optionalFieldOf("trick").forGetter(Stage::trick)
        ).apply(i, Stage::new));
    }

    /** 波の中の群れ: 敵の種類・数・レベル。 */
    public record Group(ResourceLocation mob, int count, int level) {
        public static final Codec<Group> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("mob").forGetter(Group::mob),
                Codec.intRange(1, 20).optionalFieldOf("count", 1).forGetter(Group::count),
                Codec.intRange(1, 100).fieldOf("level").forGetter(Group::level)
        ).apply(i, Group::new));
    }

    public static final Codec<DungeonDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 10_000_000).fieldOf("cooldown_ticks").forGetter(DungeonDef::cooldownTicks),
            Codec.intRange(1, 1000).optionalFieldOf("reward_level", 1).forGetter(DungeonDef::rewardLevel),
            Stage.CODEC.listOf().fieldOf("stages").forGetter(DungeonDef::stages),
            Codec.intRange(0, 100).optionalFieldOf("level_cap", 0).forGetter(DungeonDef::levelCap)
    ).apply(i, DungeonDef::new));

    /** P1 のダンジョン(古の風穴)。 */
    public static final ResourceLocation GALE_CAVE = Mmmo.id("gale_cave");

    /** エルダ大森林のダンジョン(泉の底の根の洞)。 */
    public static final ResourceLocation ROOT_HOLLOW = Mmmo.id("root_hollow");

    /** エルダ大森林のダンジョン 2 つ目(森に呑まれた神殿)。 */
    public static final ResourceLocation OVERGROWN_TEMPLE = Mmmo.id("overgrown_temple");

    /** ノクト湿地のダンジョン(死者の都・人形師の館)。主は硬貨の大蛇・糸繰りの女王。波の敵は仮。 */
    public static final ResourceLocation DEAD_CITY = Mmmo.id("dead_city");
    public static final ResourceLocation PUPPET_MANOR = Mmmo.id("puppet_manor");
    /** カルム荒野のダンジョン 1 つ目(願いの大祭殿)。 */
    public static final ResourceLocation WISH_SHRINE = Mmmo.id("wish_shrine");

    /** カルム荒野のダンジョン 2 つ目(盗賊の砦)。 */
    public static final ResourceLocation BANDIT_FORT = Mmmo.id("bandit_fort");

    /** リーフェのダンジョン 2 つ目(ゴブリンの地下砦)。 */
    public static final ResourceLocation GOBLIN_FORT = Mmmo.id("goblin_fort");
    /** グラシエ山脈のダンジョン 1 つ目(氷の砦)・2 つ目(坑の町の奥の廃坑)。 */
    public static final ResourceLocation ICE_FORTRESS = Mmmo.id("ice_fortress");
    public static final ResourceLocation OLD_MINE = Mmmo.id("bergholm_mine");
    /** カルム荒野の上へ登るダンジョン(倒れかけた巨像)。 */
    public static final ResourceLocation COLOSSUS = Mmmo.id("colossus");
    /** グラシエ山脈の上へ登るダンジョン(凍った大滝)。 */
    public static final ResourceLocation FROZEN_FALLS = Mmmo.id("frozen_falls");
    /** ノクト湿地の上へ登るダンジョン(立ち上がった巨獣の骸)。 */
    public static final ResourceLocation BEAST_BONES = Mmmo.id("beast_bones");
    /** エルダ大森林の上へ登るダンジョン(千年樹の洞)。 */
    public static final ResourceLocation ELDER_HOLLOW = Mmmo.id("elder_hollow");
    /** 灰都アシュヴェルの上へ登るダンジョン(浮き島の連なり)。 */
    public static final ResourceLocation SKY_ISLES = Mmmo.id("sky_isles");

    public static final RpgJsonLoader<DungeonDef> LOADER = new RpgJsonLoader<>("dungeons", CODEC,
            Map.ofEntries(Map.entry(GALE_CAVE, defaultGaleCave()), Map.entry(ROOT_HOLLOW, defaultRootHollow()), Map.entry(OVERGROWN_TEMPLE, defaultOvergrownTemple()),
                    Map.entry(WISH_SHRINE, defaultWishShrine()), Map.entry(BANDIT_FORT, defaultBanditFort()), Map.entry(GOBLIN_FORT, defaultGoblinFort()),
                    Map.entry(DEAD_CITY, defaultDeadCity()), Map.entry(PUPPET_MANOR, defaultPuppetManor()), Map.entry(ICE_FORTRESS, defaultIceFortress()),
                    Map.entry(OLD_MINE, defaultOldMine()), Map.entry(COLOSSUS, defaultColossus()), Map.entry(FROZEN_FALLS, defaultFrozenFalls()),
                    Map.entry(BEAST_BONES, defaultBeastBones()),
                    Map.entry(ELDER_HOLLOW, defaultElderHollow()),
                    Map.entry(SKY_ISLES, defaultSkyIsles())));

    private static Group g(String mob, int count, int level) {
        return new Group(Mmmo.id(mob), count, level);
    }

    /** JSON が読めない時の値(JSON と同じ)。 */
    static DungeonDef defaultGaleCave() {
        return new DungeonDef(12000, 9, List.of(
                new Stage("hall1", "to_hall1", "to_hall2", List.of(
                        List.of(g("plains_wolf", 3, 6)),
                        List.of(g("goblin", 2, 7), g("horned_boar", 1, 7)))),
                new Stage("hall2", "to_hall2", "to_boss", List.of(
                        List.of(g("goblin", 3, 8)),
                        List.of(g("horned_boar", 2, 8), g("plains_wolf", 2, 8)),
                        List.of(g("goblin", 2, 9), g("horned_boar", 1, 9)),
                        List.of(g("crystal_mole", 1, 9)))),   // 中ボス 晶掘りの大土竜(2026-11-27)
                new Stage("boss", "to_boss", "to_reward", List.of(
                        List.of(g("gale_warden", 1, 9))))));
    }

    /** JSON が読めない時の値(JSON と同じ)。 */
    static DungeonDef defaultRootHollow() {
        return new DungeonDef(12000, 20, List.of(
                new Stage("hall1", "to_hall1", "to_hall2", List.of(
                        List.of(g("thorn_spider", 3, 17), g("spore_fungus", 2, 17)),
                        List.of(g("hollow_man", 3, 18), g("wisp", 2, 18)))),
                new Stage("hall2", "to_hall2", "to_boss", List.of(
                        List.of(g("spore_fungus", 3, 18), g("wisp", 2, 18)),
                        List.of(g("hollow_man", 3, 19), g("thorn_spider", 2, 19)),
                        List.of(g("sapling_sentinel", 1, 19), g("spore_fungus", 2, 19)),
                        List.of(g("rootbound_bear", 1, 19)))),   // 中ボス 根纏いの大熊(2026-11-27)
                new Stage("boss", "to_boss", "to_reward", List.of(
                        List.of(g("blighted_spirit", 1, 20))))));
    }

    /** JSON が読めない時の値(JSON と同じ)。 */
    static DungeonDef defaultOvergrownTemple() {
        return new DungeonDef(12000, 15, List.of(
                new Stage("colonnade", "to_colonnade", "to_court", List.of(
                        List.of(g("horn_beetle", 3, 13), g("moss_wolf", 2, 13)),
                        List.of(g("horn_beetle", 2, 14), g("spore_fungus", 2, 14)))),
                new Stage("court", "to_court", "to_vault", List.of(
                        List.of(g("thorn_spider", 3, 14), g("horn_beetle", 2, 14)),
                        List.of(g("spore_fungus", 2, 14), g("wisp", 2, 14)),
                        List.of(g("sapling_sentinel", 1, 15), g("horn_beetle", 2, 15)))),
                new Stage("vault", "to_vault", "to_shadow", List.of(
                        List.of(g("horn_beetle", 3, 15), g("thorn_spider", 2, 15)),
                        List.of(g("wisp", 3, 15), g("horn_beetle", 2, 15)),
                        List.of(g("rootbound_bear", 1, 15)))),   // 中ボス 根纏いの大熊(2026-11-27)
                new Stage("shadow", "to_shadow", "to_boss", List.of(
                        List.of(g("shadow_puppet", 1, 17)))),
                new Stage("boss", "to_boss", "to_reward", List.of(
                        List.of(g("beetle_queen", 1, 15))))));
    }

    /** JSON が読めない時の値(JSON と同じ)。 */
    static DungeonDef defaultDeadCity() {
        return new DungeonDef(0, 50, List.of(
                new Stage("street", "to_street", "to_forum", List.of(
                        List.of(g("peat_walker", 4, 47), g("rotten_boatman", 2, 47)),
                        List.of(g("peat_walker", 3, 48), g("rotten_boatman", 3, 48)))),
                new Stage("forum", "to_forum", "to_atrium", List.of(
                        List.of(g("peat_walker", 4, 48), g("rotten_boatman", 2, 48)),
                        List.of(g("rotten_boatman", 4, 48), g("peat_walker", 2, 48)),
                        List.of(g("peat_walker", 4, 49), g("rotten_boatman", 2, 49)))),
                new Stage("atrium", "to_atrium", "to_boss", List.of(
                        List.of(g("peat_walker", 4, 49), g("rotten_boatman", 3, 49)),
                        List.of(g("peat_walker", 3, 49), g("rotten_boatman", 3, 49)),
                        List.of(g("soul_crocodile", 1, 49)))),   // 中ボス 灯骸の大鰐(2026-11-28。双つの巨き拳を置き換え)
                new Stage("boss", "to_boss", "to_reward", List.of(
                        List.of(g("coin_serpent", 1, 50))))), 60);
    }

    /** JSON が読めない時の値(JSON と同じ)。 */
    static DungeonDef defaultPuppetManor() {
        return new DungeonDef(12000, 45, List.of(
                new Stage("garden", "to_garden", "to_hall", List.of(
                        List.of(g("lantern_heron", 3, 43), g("coffin_turtle", 2, 43)),
                        List.of(g("lantern_heron", 2, 44), g("puppet_spider", 1, 44)))),
                new Stage("hall", "to_hall", "to_gallery", List.of(
                        List.of(g("peat_walker", 3, 44), g("weed_embracer", 2, 44)),
                        List.of(g("weed_embracer", 3, 44), g("puppet_spider", 1, 44)))),
                new Stage("gallery", "to_gallery", "to_boss", List.of(
                        List.of(g("peat_walker", 3, 45), g("rotten_boatman", 2, 45)),
                        List.of(g("puppet_spider", 2, 45), g("peat_walker", 2, 45)),
                        List.of(g("soul_crocodile", 1, 45)))),   // 中ボス 灯骸の大鰐(2026-11-28。双つの巨き拳を置き換え)
                new Stage("boss", "to_boss", "to_reward", List.of(
                        List.of(g("puppet_queen", 1, 45))))));
    }

    public static DungeonDef puppetManor() {
        return LOADER.getOr(PUPPET_MANOR, LOADER.defaults().get(PUPPET_MANOR));
    }

    public static DungeonDef deadCity() {
        return LOADER.getOr(DEAD_CITY, LOADER.defaults().get(DEAD_CITY));
    }

    static DungeonDef defaultWishShrine() {
        return new DungeonDef(12000, 30, List.of(
                new Stage("hall", "to_hall", "to_gallery", List.of(
                        List.of(g("dust_wraith", 3, 28), g("coin_scarab", 2, 28)),
                        List.of(g("urn_guard", 1, 29), g("dust_wraith", 2, 29)))),
                new Stage("gallery", "to_gallery", "to_boss", List.of(
                        List.of(g("coin_jackal", 3, 29), g("dust_wraith", 2, 29)),
                        List.of(g("urn_guard", 1, 29), g("coin_scarab", 2, 29)),
                        List.of(g("urn_guard", 2, 30)),
                        List.of(g("tile_pangolin", 1, 30)))),   // 中ボス 瓦鱗の大穿山甲(2026-11-28。双つの巨き拳を置き換え)
                new Stage("boss", "to_boss", "to_reward", List.of(
                        List.of(g("gold_lion", 1, 30))))));
    }

    /** JSON が読めない時の値(JSON と同じ)。 */
    static DungeonDef defaultBanditFort() {
        return new DungeonDef(12000, 26, List.of(
                new Stage("alleys", "to_alleys", "to_yard", List.of(
                        List.of(g("bandit", 4, 24), g("coin_jackal", 2, 24)),
                        List.of(g("bandit", 3, 25), g("fire_vulture", 1, 25)))),
                new Stage("yard", "to_yard", "to_boss", List.of(
                        List.of(g("bandit", 3, 25), g("coin_scarab", 1, 25)),
                        List.of(g("bandit_chief", 1, 25), g("bandit", 2, 25)),
                        List.of(g("bandit", 4, 26), g("mirage_fox", 2, 26)),
                        List.of(g("tile_pangolin", 1, 26)))),   // 中ボス 瓦鱗の大穿山甲(2026-11-28。双つの巨き拳を置き換え)
                new Stage("boss", "to_boss", "to_reward", List.of(
                        List.of(g("bandit_lord", 1, 26))))));
    }

    public static DungeonDef banditFort() {
        return LOADER.getOr(BANDIT_FORT, LOADER.defaults().get(BANDIT_FORT));
    }

    public static DungeonDef wishShrine() {
        return LOADER.getOr(WISH_SHRINE, LOADER.defaults().get(WISH_SHRINE));
    }

    /** JSON が読めない時の値(JSON と同じ)。 */
    static DungeonDef defaultGoblinFort() {
        return new DungeonDef(12000, 7, List.of(
                new Stage("hall1", "to_hall1", "to_hall2", List.of(
                        List.of(g("goblin", 3, 5)),
                        List.of(g("goblin", 2, 6), g("scarecrow", 1, 6)))),
                new Stage("hall2", "to_hall2", "to_boss", List.of(
                        List.of(g("goblin", 3, 6)),
                        List.of(g("plains_wolf", 2, 6), g("goblin", 1, 6)),
                        List.of(g("goblin_warlord", 1, 7), g("goblin", 2, 6)),
                        List.of(g("crystal_mole", 1, 7)))),   // 中ボス 晶掘りの大土竜(2026-11-27)
                new Stage("boss", "to_boss", "to_reward", List.of(
                        List.of(g("goblin_chief", 1, 7))))));
    }

    public static DungeonDef goblinFort() {
        return LOADER.getOr(GOBLIN_FORT, LOADER.defaults().get(GOBLIN_FORT));
    }

    /** JSON が読めない時の値(JSON と同じ)。波はグラシエの敵(鍵狩りの傭兵・霜の精・凍った鍵守りなど)、主は氷晶の飛竜。 */
    static DungeonDef defaultIceFortress() {
        return new DungeonDef(12000, 40, List.of(
                new Stage("court", "to_court", "to_cloister", List.of(
                        List.of(g("key_hunter", 3, 36), g("frost_wolf", 2, 36)),
                        List.of(g("key_hunter", 2, 37), g("hunter_captain", 1, 37)))),
                new Stage("cloister", "to_cloister", "to_hall", List.of(
                        List.of(g("frost_sprite", 3, 37), g("snow_leopard", 2, 37)),
                        List.of(g("frozen_keeper", 2, 38), g("frost_sprite", 2, 38)))),
                new Stage("great_hall", "to_hall", "to_boss", List.of(
                        List.of(g("frozen_keeper", 2, 38), g("key_hunter", 2, 38)),
                        List.of(g("snow_leopard", 2, 39), g("frost_sprite", 3, 39)),
                        List.of(g("ice_ape", 1, 39), g("frozen_keeper", 2, 39)),
                        List.of(g("glacier_mammoth", 1, 39)))),   // 中ボス 氷河担ぎの古象(2026-11-28。双つの巨き拳を置き換え)
                new Stage("boss", "to_boss", "to_reward", List.of(
                        List.of(g("ice_ape_king", 1, 40))))));
    }

    /** JSON が読めない時の値(JSON と同じ)。波は買い手の傭兵と坑道の獣、主は氷河喰らい(掘り起こされた古い獣)。 */
    static DungeonDef defaultOldMine() {
        return new DungeonDef(12000, 35, List.of(
                new Stage("hall1", "to_hall1", "to_hall2", List.of(
                        List.of(g("key_hunter", 3, 33), g("frost_wolf", 2, 33)),
                        List.of(g("key_hunter", 2, 34), g("snow_leopard", 1, 34)))),
                new Stage("hall2", "to_hall2", "to_boss", List.of(
                        List.of(g("frost_sprite", 3, 34), g("key_hunter", 2, 34)),
                        List.of(g("hunter_captain", 1, 35), g("key_hunter", 2, 35)),
                        List.of(g("ice_ape", 1, 35), g("frost_sprite", 2, 35)),
                        List.of(g("glacier_mammoth", 1, 35)))),   // 中ボス 氷河担ぎの古象(2026-11-28。双つの巨き拳を置き換え)
                new Stage("boss", "to_boss", "to_reward", List.of(
                        List.of(g("glacier_worm", 1, 36))))));
    }

    /**
     * JSON が読めない時の値(JSON と同じ)。波はカルムの敵(砂塵の亡霊・壺の番兵・硬貨の甲虫・蜃気楼の狐・火の禿鷲)、胸の間の最後に中ボス 瓦鱗の大穿山甲。
     * 冠の闘技場の主は緑青浴びの大髭鷲。
     */
    static DungeonDef defaultColossus() {
        return new DungeonDef(12000, 30, List.of(
                new Stage("hall", "hall_in", "hall_out", List.of(
                        List.of(g("dust_wraith", 3, 29), g("urn_guard", 1, 29)),
                        List.of(g("coin_jackal", 3, 29), g("coin_scarab", 2, 29)))),
                new Stage("pelvis", "pelvis_in", "pelvis_out", List.of(
                        List.of(g("dust_wraith", 3, 30), g("mirage_fox", 2, 30)),
                        List.of(g("urn_guard", 2, 30), g("coin_scarab", 2, 30)))),
                new Stage("chest", "chest_in", "chest_out", List.of(
                        List.of(g("fire_vulture", 2, 30), g("dust_wraith", 3, 30)),
                        List.of(g("urn_guard", 2, 30), g("mirage_fox", 2, 30)),
                        List.of(g("tile_pangolin", 1, 30)))),
                new Stage("head", "head_in", "head_out", List.of(
                        List.of(g("dust_wraith", 2, 30), g("coin_scarab", 2, 30)))),
                new Stage("boss", "boss_in", "reward_in", List.of(
                        List.of(g("bronze_vulture", 1, 30))))));
    }

    /**
     * JSON が読めない時の値(JSON と同じ)。波はグラシエの獣(霜の狼・霜の精・雪豹・凍った鍵守り・氷の猿)、広間 3 の最後に中ボス 氷河担ぎの古象。
     * 頂の泉の主は凍て鯉の登り竜。
     */
    static DungeonDef defaultFrozenFalls() {
        return new DungeonDef(12000, 40, List.of(
                new Stage("hall0", "hall0_in", "hall0_out", List.of(
                        List.of(g("frost_wolf", 3, 38), g("frost_sprite", 2, 38)),
                        List.of(g("snow_leopard", 2, 38), g("frost_wolf", 2, 38)))),
                new Stage("hall1", "hall1_in", "hall1_out", List.of(
                        List.of(g("frost_sprite", 3, 39), g("snow_leopard", 1, 39)),
                        List.of(g("frozen_keeper", 2, 39), g("frost_wolf", 2, 39)))),
                new Stage("hall2", "hall2_in", "hall2_out", List.of(
                        List.of(g("frozen_keeper", 2, 39), g("frost_sprite", 2, 39)),
                        List.of(g("ice_ape", 1, 39), g("snow_leopard", 2, 39)))),
                new Stage("hall3", "hall3_in", "hall3_out", List.of(
                        List.of(g("snow_leopard", 2, 40), g("frost_sprite", 3, 40)),
                        List.of(g("glacier_mammoth", 1, 40)))),
                new Stage("boss", "boss_in", "reward_in", List.of(
                        List.of(g("frost_koi", 1, 40))))));
    }

    /**
     * JSON が読めない時の値(JSON と同じ)。波はノクトの沼の者(泥炭の屍人・朽ちた舟の亡霊・灯り鷺・棺の亀・水草の抱き手)、広間 3 の最後に中ボス 灯骸の大鰐。
     * 頭骨の上の主は骨纏いの鬼火。
     */
    static DungeonDef defaultBeastBones() {
        return new DungeonDef(12000, 48, List.of(
                new Stage("hall0", "hall0_in", "hall0_out", List.of(
                        List.of(g("peat_walker", 3, 46), g("lantern_heron", 2, 46)),
                        List.of(g("rotten_boatman", 2, 46), g("peat_walker", 2, 46)))),
                new Stage("hall1", "hall1_in", "hall1_out", List.of(
                        List.of(g("lantern_heron", 3, 47), g("coffin_turtle", 1, 47)),
                        List.of(g("weed_embracer", 2, 47), g("peat_walker", 2, 47)))),
                new Stage("hall2", "hall2_in", "hall2_out", List.of(
                        List.of(g("rotten_boatman", 3, 47), g("lantern_heron", 2, 47)),
                        List.of(g("coffin_turtle", 2, 47), g("weed_embracer", 2, 47)))),
                new Stage("hall3", "hall3_in", "hall3_out", List.of(
                        List.of(g("weed_embracer", 2, 48), g("rotten_boatman", 3, 48)),
                        List.of(g("soul_crocodile", 1, 48)))),
                new Stage("boss", "boss_in", "reward_in", List.of(
                        List.of(g("wisp_shroud", 1, 48))))));
    }

    /**
     * JSON が読めない時の値(JSON と同じ)。波はエルダの森の者(棘蜘蛛・胞子の茸人・虚ろ人・迷い火・若木の番兵・苔狼)、洞の間 3 の最後に中ボス 根纏いの大熊。
     * 頂の受け皿の主は樹冠の織り主。
     */
    static DungeonDef defaultElderHollow() {
        return new DungeonDef(12000, 22, List.of(
                new Stage("hall0", "hall0_in", "hall0_out", List.of(
                        List.of(g("moss_wolf", 3, 20), g("spore_fungus", 2, 20)),
                        List.of(g("thorn_spider", 3, 20), g("wisp", 2, 20)))),
                new Stage("hall1", "hall1_in", "hall1_out", List.of(
                        List.of(g("thorn_spider", 3, 21), g("hollow_man", 2, 21)),
                        List.of(g("sapling_sentinel", 1, 21), g("spore_fungus", 2, 21)))),
                new Stage("hall2", "hall2_in", "hall2_out", List.of(
                        List.of(g("hollow_man", 3, 21), g("wisp", 2, 21)),
                        List.of(g("moss_wolf", 3, 21), g("thorn_spider", 2, 21)))),
                new Stage("hall3", "hall3_in", "hall3_out", List.of(
                        List.of(g("sapling_sentinel", 2, 22), g("thorn_spider", 2, 22)),
                        List.of(g("rootbound_bear", 1, 22)))),
                new Stage("boss", "boss_in", "reward_in", List.of(
                        List.of(g("canopy_weaver", 1, 22))))));
    }

    /**
     * JSON が読めない時の値(JSON と同じ)。灰都の残り火の者(燃えさしの頁・荒野の遍歴騎士・塵の亡霊・甕の番兵・火の禿鷲)、広間 3 の最後に遍歴騎士の組。
     * 一番上の島の主は灰都の空守り。
     */
    static DungeonDef defaultSkyIsles() {
        return new DungeonDef(0, 57, List.of(
                new Stage("hall0", "hall0_in", "hall0_out", List.of(
                        List.of(g("ash_page", 4, 55), g("dust_wraith", 2, 55)),
                        List.of(g("urn_guard", 2, 55), g("ash_page", 3, 55)))),
                new Stage("hall1", "hall1_in", "hall1_out", List.of(
                        List.of(g("fire_vulture", 2, 56), g("ash_page", 3, 56)),
                        List.of(g("dust_wraith", 3, 56), g("urn_guard", 1, 56)))),
                new Stage("hall2", "hall2_in", "hall2_out", List.of(
                        List.of(g("urn_guard", 2, 56), g("fire_vulture", 2, 56)),
                        List.of(g("ash_page", 4, 56), g("dust_wraith", 2, 56)))),
                new Stage("hall3", "hall3_in", "hall3_out", List.of(
                        List.of(g("fire_vulture", 2, 57), g("dust_wraith", 3, 57)),
                        List.of(g("wander_knight", 2, 57), g("ash_page", 2, 57)))),
                new Stage("boss", "boss_in", "reward_in", List.of(
                        List.of(g("sky_warden", 1, 57))))));
    }

    public static DungeonDef skyIsles() {
        return LOADER.getOr(SKY_ISLES, LOADER.defaults().get(SKY_ISLES));
    }

    public static DungeonDef elderHollow() {
        return LOADER.getOr(ELDER_HOLLOW, LOADER.defaults().get(ELDER_HOLLOW));
    }

    public static DungeonDef beastBones() {
        return LOADER.getOr(BEAST_BONES, LOADER.defaults().get(BEAST_BONES));
    }

    public static DungeonDef frozenFalls() {
        return LOADER.getOr(FROZEN_FALLS, LOADER.defaults().get(FROZEN_FALLS));
    }

    public static DungeonDef colossus() {
        return LOADER.getOr(COLOSSUS, LOADER.defaults().get(COLOSSUS));
    }

    public static DungeonDef oldMine() {
        return LOADER.getOr(OLD_MINE, LOADER.defaults().get(OLD_MINE));
    }

    public static DungeonDef iceFortress() {
        return LOADER.getOr(ICE_FORTRESS, LOADER.defaults().get(ICE_FORTRESS));
    }

    public static DungeonDef overgrownTemple() {
        return LOADER.getOr(OVERGROWN_TEMPLE, LOADER.defaults().get(OVERGROWN_TEMPLE));
    }

    public static DungeonDef rootHollow() {
        return LOADER.getOr(ROOT_HOLLOW, LOADER.defaults().get(ROOT_HOLLOW));
    }

    public static DungeonDef galeCave() {
        return LOADER.getOr(GALE_CAVE, LOADER.defaults().get(GALE_CAVE));
    }
}
