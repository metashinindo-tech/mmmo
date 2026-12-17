package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 地形の純関数(KNOWHOW §9.4)。blockAt(x, y, z) は座標のハッシュだけで決まり、生成・作り直し・テストが同じ関数を使う。
 * 歩けるか(open)も同じ関数から出す。
 * P3: 5,000×5,000 の大陸(Continent)。リーフェ平原は南の半島。町・ダンジョン・狩場・道の周りは P1 の式のまま、離れた所に丘と林と花畑。
 * 地域ごとに地形・地面・木が変わり、地域の中にも小さな土地柄がある。境に壁は無く、両側がなだらかに混ざる。
 * 川は海面の高さを流れ、高い土地では谷になる。沖には群島。外周だけ、海の先を見えない壁(バリア)で閉じる。
 * 列(x, z)ごとにまとめて作り、ThreadLocal に持つ(同じ列を何度も引くため)。
 */
public final class WorldShape {

    /** 地形の版(作り直しの判定。WorldMigration)。上げたら古い区画が作り直される。1: P1 の最初の地形。2: 町・ダンジョン・道。3: P3 の大陸。4: 境の壁なしの大陸。5: リーフェの半島の作り直し。6: 都シルヴァラの建築。40: 都グラシオン(グラシエ山脈。40 番台はグラシエの担当)。41: 坑の町ベルグホルム。42: 氷湖の町ゼーリンデとトンネル。43: 峠の湯ヴァルメ(街道を谷の真ん中へ)。44: グラシエの村 4 つ。45: 狼煙の村カルドラ、崖と尾根の村は周りの山を低くしない。46: 寒冷の都フロスヴェイル(城壁・氷の聖堂・湯の通り)。47: 氷の砦と登攀路。48: グラシオンの店の扉の上半分が窓で塞がっていたのを直した。49: グラシエの狩場 12(周りを陸に・木をまばらに)。50: グラシエの採集ポイント 4 種。51: 坑の町の奥の廃坑(ダンジョン)。52: グラシエの洞窟 10。53: グラシエの祭壇 3。(リーフェは 7〜29: gameplay-leafe。docs/notes/p4-leafe.md) */
    public static final int VERSION = 130;   // 130: カジノの格天井の灯りを升ごとに 5 つへ(城の区画だけ。依頼者の指示 2026-12-17)。129: 各地域の主の池(FishPonds。池の区画だけ。2026-12-13)。128: 灰に沈む玉座の祭壇を専用の玉座の間に(脇の砕けた大剣を外す。その区画だけ。2026-12-10)。127: 全部の町と村の施設の内装(ギルドの掲示板・卓と椅子・止まり木・品・鍛冶の燃料。2026-12-08)。126: 最初の町の施設の内装(ギルドの掲示板・大広間・談話室、宿の止まり木と台所、店の品と仕込み場、銀行の待合、鍛冶屋の鞴と燃料。町の区画だけ。2026-12-08)。125: 騎士の像を宙に浮く砕けた大剣に(建造物と祭壇の区画だけ)。124: 建造物を 2 倍に・祭壇の脇へ(建造物と祭壇の区画だけ)。123: 建造物の武器を写実寄りに(建造物と祭壇の区画だけ)。122: 各地の巨大な建造物(武器の形・石像。その区画だけ。2026-12-07)。121: 廃都ヴェル(灰都の大都市の跡・王の道。その区画だけ。2026-12-01)。120: 灰湖の渡し(湖の東の岸の渡し場と本島の浜の桟橋。堤の南。2 つの区画だけ。2026-11-30)。119: 灰都の本島の南に灰に沈む玉座の祭壇(灰に沈む王。祭壇の区画だけ。2026-11-29)。118: 上へ登るダンジョン 5 か所の闘技場の縁に降り口の台(5 つの区画だけ。2026-11-29)。117: 灰都の火山の島の北に浮き島の連なり(上へ登るダンジョン)、巨獣の骸と千年樹の洞の台の上の灯りを置き灯りに(3 つの区画だけ。2026-11-29)。116: エルダの西の森に千年樹の洞(上へ登るダンジョン。千年樹の区画だけ。2026-11-29)。115: ノクトの西の沼に立ち上がった巨獣の骸(上へ登るダンジョン。骸の区画だけ。2026-11-29)。114: グラシエの東の海辺に凍った大滝(上へ登るダンジョン。大滝の区画だけ。2026-11-29)。113: 巨像の宝の間と闘技場の口を 1 段高く(封印の高さに揃える。巨像の区画だけ。2026-11-29)。112: カルムの砂の海に倒れかけた巨像(上へ登るダンジョン。巨像の区画だけ。2026-11-29)。111: 氷の砦に滑る氷のアスレ(大広間を北へ 10)・廃坑に落石のアスレ(2 つのダンジョンの区画だけ。2026-11-28)。110: 死者の都に見えない足場のアスレ・操り人形の館に奈落の床のアスレ(劇場と宝の間を東へ 20。2 つのダンジョンの区画だけ。2026-11-28)。109: 願いの祭殿に沈む砂の柱のアスレ・盗賊の砦に火の罠のアスレ(回廊・主の間・宝の間/塔・宝の倉を北へ 24。2 つのダンジョンの区画だけ。2026-11-28)。108: 根の洞の淵の橋を跳ねる茸のアスレに・神殿に明滅する足場のアスレ(影の間・主の間・宝の間は北へ 10。2 つのダンジョンの区画だけ。2026-11-27)。107: ゴブリンの地下砦に崩れる板のアスレ(広間 2 と主の間の間。主の間と宝の間は西へ 26。砦の区画だけ。2026-11-27)。106: ミルフェンの城のカジノの 2 階に宝箱とミミックの机 2 つ(城の区画だけ。2026-11-27)。105: 木を枝ぶりのある形に(TreeShapes。幹・根の張り・枝・枝先の葉の塊。2026-11-27)。104: ゴブリンの地下砦の広間 1 の東の口を鉄くずの山で塞がない(2026-11-27)。103: 起伏を大きく(町・道・狩場・拠点から離れた所に尾根と谷と段。2026-11-25)。102: 施設の入口を広げて看板・置物・旗、生産台を施設の中へ(2026-11-25)。101: 砦の地下の吊り灯り。100: 砦の本丸を真ん中へ・地下 1 階に旗の台(2026-11-24)。 99: アスレの部屋を波の広間 2 と主の間の間へ(道中。主の間と宝の間は北へ 30 ずれた。2026-11-24)。 98: 古の風穴の波の広間 2 の東にアスレの部屋(2026-11-24)。 97: 砦を二回り大きく作り直した(城壁・塔・城門楼・本丸・兵舎・厩・訓練場・井戸。地域ごとの材。2026-11-24)。 96: リーフェの採集ポイントを増やす(P1 の物から離す度合いを緩め、狩場の中と草花の所にも置く。2026-11-22)。 95: カジノに 2 階(大階段・遊びの机 6)、1 階の右にスロットの島(2026-11-22)。 94: グラシエの東の高原に天巣の隠れ里スヴァルティンドの峰と里(ワイバーンでしか行けない。2026-11-22)。93: カジノの右の翼にパチンコ台 6(2026-11-21)。92: カジノの左右の翼を開けて、魔物レースと魔物の闘技の机(2026-11-21)。91: カジノの本館の右に遊びの机 3 つ(ルーレット・ブラックジャック・ポーカー。2026-11-21)。90: カジノのスロット台の横にレバー(2026-11-21)。89: ミルフェンの城の中をカジノに(赤い絨毯・両替所・スロット台 24・景品交換所。2026-11-21)。88: 火口の足場に岩陰 4 つ・橋のたもとにレイドの鐘(2026-11-20)。87: 灰都の火山の火口を広げて窪地に(竜の足場・溶岩の堀・橋・縁の切り通し・山腹の石段。火口の竜。2026-11-20)。86: 灰都の本島に焼けた記録庫の祭壇(灰の不死鳥。2026-11-20)。85: カルムに沈んだ徴税の中庭の祭壇(天秤の徴税人。2026-11-19)。84: エルダの神殿に影の間を足し、主の間と宝の間を北へ 24 ずらす(2026-11-19)。83: ノクト湿地の都と町と村の部屋の家具と灯り・看板・NPC を中へ(2026-11-19)。82: グラシエの村 5 つの小屋の家具と灯り・天幕の中・NPC を中へ(2026-11-19)。81: 寝室の寝台を手前へ(半分の寝台を直す)・ゼーリンデの小さな家の家具(2026-11-19)。80: グラシエの町ベルクホルム・ゼーリンデ・ヴァルメの全部の階に部屋と家具と灯り・看板(2026-11-19)。79: 寒冷の都フロスヴェイルの全部の階に部屋と家具と灯り・聖堂の身廊への口(2026-11-19)。78: 都グラシオンの全部の階に部屋と家具と灯り・小路を広げる(2026-11-19)。77: 闘技場の受付の小屋(2026-11-19)。76: カルムの村 5 つの建物を作り直す(2026-11-19)。75: カルムの町ザハラ・ミルハ・ワディアの建物を作り直す(2026-11-18)。74: 砂の都カルマードの建物を作り直す(2026-11-18)。73: エルダの村アシベ・スミカ・シズクの建物を作り直す(2026-11-18)。72: 丘の穴の村ノルの家を作り直す(2026-11-18)。71: 樹上の村カノピアの地上の建物を作り直す(2026-11-18)。70: 茸の町マイセラの建物を作り直す(2026-11-18)。69: 桜の社の町ハナミヤの建物を作り直す(2026-11-18)。68: 川港の町トルヴァの建物と道を作り直す(2026-11-18)。67: 交易都市ミルフェンの町を作り直す(2026-11-18)。66: シルヴァラの大樹を大きく神聖に(2026-11-18)。65: エルダの都シルヴァラの建物と道を作り直す(2026-11-18)。64: 渡し場・葦・養蜂の村の建物の中を作る(2026-11-18)。63: 灯台の村ルクセの建物の中を作る・目印は店と鍛冶屋だけに(2026-11-18)。62: 施設の看板・漁村シオサキの建物の中を作る(2026-11-18)。61: 石切りの段町グラニアの建物を作り直す(2026-11-18)。60: リーフェの牧場の町ハルヴェンを作り直す(2026-11-18)。59: 最初の町の城壁の内側を作り直す(区画整理・内装。2026-11-18)。58: 採集ポイントの確率 0.5 → 0.7(2026-11-17)。55: main(47: リーフェ・カルム・ノクト)と gameplay-glacier(54)を合わせて作り直す。56: gameplay(49: 洞窟の宝の金の板を外す・地図に書かない神秘の場所 6。石柱の谷はグラシエへ)を合わせる。57: 都市以外の広場のロードストーンを消す・作り直しは版が違えば(古い区画との継ぎ目)

    /**
     * 一部の場所だけを変えた版と、その場所(区画の左下の x, z を渡すと、その区画に変更が掛かるか)。ここに無い版は、全部の区画を作り直す。
     * 古い区画を読み込んだ時、間の版が全部ここにあって、どれもその区画に掛からなければ、作り直さずに版だけ進める
     * (依頼者の指示 2026-11-27「地形バグが起きないように」: 一部だけの変更で世界中の区画が作り直しになり、直るまでの間に区画の境が段差に見えていた)。
     */
    public static final java.util.Map<Integer, java.util.function.BiPredicate<Integer, Integer>> PARTIAL = java.util.Map.ofEntries(
            java.util.Map.entry(104, (x0, z0) -> touches(GoblinFortLayout::covers, x0, z0)),
            java.util.Map.entry(106, (x0, z0) -> touches((x, z) -> MilfenLayout.CASTLE.covers(x, z), x0, z0)),
            java.util.Map.entry(130, (x0, z0) -> touches((x, z) -> MilfenLayout.CASTLE.covers(x, z), x0, z0)),
            java.util.Map.entry(107, (x0, z0) -> touches(GoblinFortLayout::covers, x0, z0)),
            java.util.Map.entry(108, (x0, z0) -> touches((x, z) -> RootHollowLayout.under(x, z) || TempleLayout.covers(x, z), x0, z0)),
            java.util.Map.entry(109, (x0, z0) -> touches((x, z) -> WishShrineLayout.covers(x, z) || BanditFortLayout.covers(x, z), x0, z0)),
            java.util.Map.entry(110, (x0, z0) -> touches((x, z) -> DeadCityLayout.covers(x, z) || PuppetManorLayout.covers(x, z), x0, z0)),
            java.util.Map.entry(111, (x0, z0) -> touches((x, z) -> FortressLayout.covers(x, z) || OldMineLayout.under(x, z), x0, z0)),
            java.util.Map.entry(112, (x0, z0) -> touches(ColossusLayout::covers, x0, z0)),
            java.util.Map.entry(113, (x0, z0) -> touches(ColossusLayout::covers, x0, z0)),
            java.util.Map.entry(114, (x0, z0) -> touches(WaterfallLayout::covers, x0, z0)),
            java.util.Map.entry(115, (x0, z0) -> touches(BonesLayout::covers, x0, z0)),
            java.util.Map.entry(116, (x0, z0) -> touches(TreeLayout::covers, x0, z0)),
            java.util.Map.entry(117, (x0, z0) -> touches((x, z) -> AshLayout.covers(x, z) || BonesLayout.covers(x, z) || TreeLayout.covers(x, z), x0, z0)),
            java.util.Map.entry(118, (x0, z0) -> touches((x, z) -> ColossusLayout.covers(x, z) || WaterfallLayout.covers(x, z) || AshLayout.covers(x, z)
                    || BonesLayout.covers(x, z) || TreeLayout.covers(x, z), x0, z0)),
            java.util.Map.entry(119, (x0, z0) -> touches((x, z) -> EldaAltars.THRONE_PIT.covers(x, z), x0, z0)),
            java.util.Map.entry(120, (x0, z0) -> touches(AshFerryLayout::covers, x0, z0)),
            java.util.Map.entry(121, (x0, z0) -> touches(AshCapitalLayout::covers, x0, z0)),
            java.util.Map.entry(122, (x0, z0) -> touches(Monuments::near, x0, z0)),
            java.util.Map.entry(123, (x0, z0) -> touches(Monuments::near, x0, z0)),
            java.util.Map.entry(124, (x0, z0) -> touches(Monuments::near, x0, z0) || touches(Monuments::nearOld, x0, z0)),
            java.util.Map.entry(125, (x0, z0) -> touches(Monuments::near, x0, z0)),
            java.util.Map.entry(126, (x0, z0) -> touches((x, z) -> WorldLayout.TOWN.dist(x, z) <= WorldLayout.TOWN.radius(), x0, z0)),
            java.util.Map.entry(127, (x0, z0) -> touches(WorldShape::anyTown, x0, z0)),
            java.util.Map.entry(128, (x0, z0) -> touches((x, z) -> EldaAltars.THRONE_PIT.covers(x, z)
                    || Math.abs(x - Monuments.oldThrone().x()) <= Monuments.oldThrone().r() + 16 && Math.abs(z - Monuments.oldThrone().z()) <= Monuments.oldThrone().r() + 16, x0, z0)),
            java.util.Map.entry(129, (x0, z0) -> touches(FishPonds::covers, x0, z0)));

    /** 町と村のどれかの中(127 の作り直し)。 */
    private static boolean anyTown(int x, int z) {
        for (WorldLayout.Site s : WorldLayout.SITES) if (s != WorldLayout.DUNGEON && s.dist(x, z) <= s.radius()) return true;
        return LeafeVillages.covers(x, z) || CalmVillages.covers(x, z) || GlacierVillages.covers(x, z);
    }


    /** 区画(左下 x0, z0)のどれかの列が covers に入るか。 */
    public static boolean touches(java.util.function.BiPredicate<Integer, Integer> covers, int x0, int z0) {
        for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) if (covers.test(x0 + dx, z0 + dz)) return true;
        return false;
    }

    /** 版 from で作った区画(左下 x0, z0)を、今の版へ作り直す要るか(間の版のどれかが全部の変更か、その区画に掛かる)。 */
    public static boolean changedSince(int from, int x0, int z0) {
        if (from <= 0 || from > VERSION) return true;
        for (int v = from + 1; v <= VERSION; v++) {
            var part = PARTIAL.get(v);
            if (part == null || part.test(x0, z0)) return true;
        }
        return false;
    }

    public static final int MIN_Y = 0, HEIGHT = 256, SEA = 62, LAND = 69;
    /** リーフェの半島の海岸の目安、砂浜の幅、壁の位置(世界の中心からの距離)。 */
    public static final int EDGE = Continent.LOBE, BEACH = 14, BARRIER = Continent.BARRIER;
    /** 地面の一番高い所(山頂。この上に頭 2 ブロックと余白)。 */
    public static final int PEAK = MIN_Y + HEIGHT - 6;
    /** 地形の雑音の種(世界の種には依らない)。 */
    public static final int SEED = 0x4D4D4D4F;
    /** 木の格子の大きさ。 */
    private static final int TREE_CELL = 9;
    /** 灰都の火山(中心・裾の半径・火口の縁の半径・溶岩の面の高さ)、湖の小島の格子、氷河の湖(中心と半径)。 */
    public static final int VOLCANO_X = -40, VOLCANO_Z = Continent.AZ - 170, VOLCANO_R = 185, CRATER_R = 64, LAVA_Y = 153;
    /**
     * 火口(2026-11-20: 火口の竜の戦う場所。火口を広げて窪地にした): 真ん中に岩の足場(半径 ARENA_R、高さ ARENA_Y)、その周りを溶岩の堀(MOAT_OUT まで)が囲み、
     * 内壁が縁(CRATER_R)へ上がる。南に、堀を渡る岩の橋と縁の切り通し(幅 PASS_HALF × 2 + 1)。縁の外は、山腹を南へ下りる石段(PATH_END まで。1 歩で 1 段まで)。
     */
    public static final int ARENA_R = 46, MOAT_OUT = 57, ARENA_Y = LAVA_Y + 1, PASS_HALF = 2, PATH_END = VOLCANO_R - 2;
    /** 足場の岩陰(竜の業火を遮る。真ん中からのずれ x, z)と高さ、岩の半分の幅。橋のたもと(縁の側)のレイドの鐘の位置(真ん中からのずれ)。 */
    public static final int[][] ARENA_ROCKS = {{22, -14}, {-22, -14}, {16, 22}, {-16, 22}};
    public static final int ROCK_H = 4, ROCK_HALF = 1, BELL_DX = PASS_HALF, BELL_DZ = CRATER_R - 3;
    private static final int ISLET_CELL = 150;
    public static final int GLACIER_X = 520, GLACIER_Z = -2960, GLACIER_R = 110;

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private static BlockState leaves(Block b) {
        return b.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
    }

    private static final BlockState AIR = of(Blocks.AIR), STONE = of(Blocks.STONE), DIRT = of(Blocks.DIRT),
            GRASS = of(Blocks.GRASS_BLOCK), SAND = of(Blocks.SAND), GRAVEL = of(Blocks.GRAVEL),
            WATER = of(Blocks.WATER), BEDROCK = of(Blocks.BEDROCK), BARRIER_BLOCK = of(Blocks.BARRIER),
            LOG = of(Blocks.OAK_LOG), LEAVES = leaves(Blocks.OAK_LEAVES),
            SHORT_GRASS = of(Blocks.SHORT_GRASS), DANDELION = of(Blocks.DANDELION), POPPY = of(Blocks.POPPY),
            CORNFLOWER = of(Blocks.CORNFLOWER), CLAY = of(Blocks.CLAY), PATH = of(Blocks.DIRT_PATH),
            BRIDGE = of(Blocks.OAK_PLANKS),
            // P3
            PODZOL = of(Blocks.PODZOL), MOSS = of(Blocks.MOSS_BLOCK), FERN = of(Blocks.FERN), MYCELIUM = of(Blocks.MYCELIUM),
            BUSH = leaves(Blocks.OAK_LEAVES), AZALEA = leaves(Blocks.AZALEA_LEAVES), BLOOM_AZALEA = leaves(Blocks.FLOWERING_AZALEA_LEAVES),
            PUMPKIN = of(Blocks.PUMPKIN), REED = of(Blocks.SUGAR_CANE), LILY_PAD = of(Blocks.LILY_PAD),
            RED_TULIP = of(Blocks.RED_TULIP), ORANGE_TULIP = of(Blocks.ORANGE_TULIP), WHITE_TULIP = of(Blocks.WHITE_TULIP), PINK_TULIP = of(Blocks.PINK_TULIP),
            OXEYE = of(Blocks.OXEYE_DAISY), BLUET = of(Blocks.AZURE_BLUET),
            COARSE = of(Blocks.COARSE_DIRT), ALLIUM = of(Blocks.ALLIUM), BLUE_ORCHID = of(Blocks.BLUE_ORCHID), PETALS = of(Blocks.PINK_PETALS),
            DARK_LOG = of(Blocks.DARK_OAK_LOG), DARK_LEAVES = leaves(Blocks.DARK_OAK_LEAVES),
            BIRCH_LOG = of(Blocks.BIRCH_LOG), BIRCH_LEAVES = leaves(Blocks.BIRCH_LEAVES),
            SPRUCE_LOG = of(Blocks.SPRUCE_LOG), SPRUCE_LEAVES = leaves(Blocks.SPRUCE_LEAVES),
            CHERRY_LOG = of(Blocks.CHERRY_LOG), CHERRY_LEAVES = leaves(Blocks.CHERRY_LEAVES),
            JUNGLE_LOG = of(Blocks.JUNGLE_LOG), JUNGLE_LEAVES = leaves(Blocks.JUNGLE_LEAVES),
            MANGROVE_LOG = of(Blocks.MANGROVE_LOG), MANGROVE_LEAVES = leaves(Blocks.MANGROVE_LEAVES),
            STEM = of(Blocks.MUSHROOM_STEM), RED_CAP = of(Blocks.RED_MUSHROOM_BLOCK), BROWN_CAP = of(Blocks.BROWN_MUSHROOM_BLOCK),
            SHROOMLIGHT = of(Blocks.SHROOMLIGHT),
            SANDSTONE = of(Blocks.SANDSTONE), RED_SAND = of(Blocks.RED_SAND), RED_SANDSTONE = of(Blocks.RED_SANDSTONE), DEAD_BUSH = of(Blocks.DEAD_BUSH),
            CALCITE = of(Blocks.CALCITE), DIORITE = of(Blocks.DIORITE),
            TERRACOTTA = of(Blocks.TERRACOTTA), WHITE_T = of(Blocks.WHITE_TERRACOTTA), ORANGE_T = of(Blocks.ORANGE_TERRACOTTA),
            RED_T = of(Blocks.RED_TERRACOTTA), YELLOW_T = of(Blocks.YELLOW_TERRACOTTA),
            SNOW = of(Blocks.SNOW_BLOCK), PACKED_ICE = of(Blocks.PACKED_ICE), ICE = of(Blocks.ICE), BLUE_ICE = of(Blocks.BLUE_ICE),
            COBBLE = of(Blocks.COBBLESTONE), MOSSY_COBBLE = of(Blocks.MOSSY_COBBLESTONE), ANDESITE_ROCK = of(Blocks.ANDESITE),
            MUD = of(Blocks.MUD),
            TUFF = of(Blocks.TUFF), BASALT = of(Blocks.SMOOTH_BASALT), PILLAR = of(Blocks.BASALT), BLACKSTONE = of(Blocks.BLACKSTONE),
            CRATER_STAIRS = Blocks.BLACKSTONE_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.NORTH),
            OBSIDIAN = of(Blocks.OBSIDIAN), MAGMA = of(Blocks.MAGMA_BLOCK), LAVA = of(Blocks.LAVA), ASH = of(Blocks.LIGHT_GRAY_CONCRETE_POWDER),
            BLACK_BRICKS = of(Blocks.POLISHED_BLACKSTONE_BRICKS),
            STONE_BRICKS = of(Blocks.STONE_BRICKS), ANDESITE = of(Blocks.POLISHED_ANDESITE), LODESTONE = of(Blocks.LODESTONE);

    /** 地形に使うブロック(作り直しで置き換えてよい物)。足したらここにも足す。 */
    private static final Set<Block> BASE_PALETTE = Set.of(Blocks.STONE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.GRAVEL, Blocks.WATER, Blocks.BEDROCK,
            Blocks.BARRIER, Blocks.OAK_LOG, Blocks.OAK_LEAVES, Blocks.SHORT_GRASS, Blocks.DANDELION, Blocks.POPPY, Blocks.CORNFLOWER, Blocks.CLAY,
            // 道と橋
            Blocks.DIRT_PATH, Blocks.OAK_PLANKS, Blocks.STRIPPED_SPRUCE_LOG,
            // 町(TownLayout)
            Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS,
            Blocks.GLASS_PANE, Blocks.LANTERN, Blocks.OAK_FENCE,
            // ダンジョン(DungeonLayout)
            Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.GLOWSTONE,
            Blocks.CHISELED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.GOLD_BLOCK, Blocks.EMERALD_BLOCK,   // エメラルド: 版 98 のアスレのゴールの印(作り直しで消す)
            // P3: 地域の地面・木・道、砦、転移地点
            Blocks.RED_TULIP, Blocks.ORANGE_TULIP, Blocks.WHITE_TULIP, Blocks.PINK_TULIP, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET,
            Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES, Blocks.PUMPKIN, Blocks.SUGAR_CANE, Blocks.LILY_PAD, Blocks.TALL_GRASS,
            Blocks.LILAC, Blocks.PEONY, Blocks.ROSE_BUSH,
            Blocks.PODZOL, Blocks.MOSS_BLOCK, Blocks.FERN, Blocks.MYCELIUM, Blocks.COARSE_DIRT, Blocks.ALLIUM, Blocks.BLUE_ORCHID, Blocks.PINK_PETALS,
            Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, Blocks.SPRUCE_LEAVES,
            Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES, Blocks.MANGROVE_LOG, Blocks.MANGROVE_LEAVES,
            Blocks.MUSHROOM_STEM, Blocks.RED_MUSHROOM_BLOCK, Blocks.BROWN_MUSHROOM_BLOCK, Blocks.SHROOMLIGHT,
            Blocks.SANDSTONE, Blocks.RED_SAND, Blocks.RED_SANDSTONE, Blocks.DEAD_BUSH, Blocks.CALCITE, Blocks.DIORITE,
            Blocks.TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.YELLOW_TERRACOTTA,
            Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.ICE, Blocks.BLUE_ICE, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.ANDESITE, Blocks.MUD,
            Blocks.TUFF, Blocks.SMOOTH_BASALT, Blocks.BASALT, Blocks.BLACKSTONE, Blocks.OBSIDIAN, Blocks.MAGMA_BLOCK, Blocks.LAVA,
            Blocks.LIGHT_GRAY_CONCRETE_POWDER, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.LODESTONE, Blocks.STONE_BRICK_WALL);

    public static final Set<Block> PALETTE = palette();

    /** 地面の上の背の低い草と花(採集ポイントが代わりに立てる物)。 */
    private static boolean lowPlant(BlockState s) {
        return s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.FERN) || s.is(net.minecraft.tags.BlockTags.SMALL_FLOWERS) || s.is(net.minecraft.tags.BlockTags.TALL_FLOWERS);
    }

    private static Set<Block> palette() {
        java.util.Set<Block> all = new java.util.HashSet<>(BASE_PALETTE);
        all.addAll(TownLayout.BLOCKS);
        all.addAll(Town1.blocks());
        all.addAll(Town1.LEGACY);
        all.addAll(SilvaraLayout.BLOCKS);
        all.addAll(NoctiaLayout.BLOCKS);
        all.addAll(MiokuriLayout.BLOCKS);
        all.addAll(YoshikaLayout.BLOCKS);
        all.addAll(NigayomoLayout.BLOCKS);
        all.addAll(MinamoLayout.BLOCKS);
        all.addAll(NarikaneLayout.BLOCKS);
        all.addAll(HisokaLayout.BLOCKS);
        all.addAll(OribeLayout.BLOCKS);
        all.addAll(NamoriLayout.BLOCKS);
        all.addAll(CalmardLayout.allBlocks());
        all.addAll(ZahraLayout.allBlocks());
        all.addAll(MilhaLayout.allBlocks());
        all.addAll(WadiaLayout.allBlocks());
        all.addAll(CalmVillages.allBlocks());
        all.addAll(MilfenLayout.allBlocks());
        all.addAll(RanchLayout.allBlocks());
        all.addAll(QuarryLayout.allBlocks());
        all.addAll(LeafeVillages.allBlocks());
        all.addAll(GlacionLayout.BLOCKS);
        all.addAll(BergholmLayout.BLOCKS);
        all.addAll(SeelindeLayout.BLOCKS);
        all.addAll(ValmeLayout.BLOCKS);
        all.addAll(GlacierVillages.BLOCKS);
        all.addAll(FrosvaleLayout.BLOCKS);
        all.addAll(FortressLayout.BLOCKS);
        all.addAll(FortLayout.BLOCKS);
        all.addAll(TorvaLayout.allBlocks());
        all.addAll(HanamiyaLayout.allBlocks());
        all.addAll(MycelaLayout.allBlocks());
        all.addAll(CanopiaLayout.allBlocks());
        all.addAll(NollLayout.allBlocks());
        all.addAll(AshibeLayout.allBlocks());
        all.addAll(SumikaLayout.allBlocks());
        all.addAll(ShizukuLayout.allBlocks());
        all.addAll(RootHollowLayout.BLOCKS);
        all.addAll(OldMineLayout.BLOCKS);
        all.addAll(EldaLandmarks.BLOCKS);
        all.addAll(CalmLandmarks.BLOCKS);
        all.addAll(EldaCaves.BLOCKS);
        all.addAll(EldaAltars.BLOCKS);
        all.addAll(NoctAltarShapes.BLOCKS);
        all.addAll(NoctLandmarks.BLOCKS);
        all.addAll(TempleLayout.BLOCKS);
        all.addAll(DeadCityLayout.BLOCKS);
        all.addAll(PuppetManorLayout.BLOCKS);
        all.addAll(WishShrineLayout.BLOCKS);
        all.addAll(BanditFortLayout.BLOCKS);
        all.addAll(CalmArenaLayout.BLOCKS);
        all.addAll(ColossusLayout.blocks());
        all.addAll(WaterfallLayout.blocks());
        all.addAll(BonesLayout.blocks());
        all.addAll(TreeLayout.blocks());
        all.addAll(AshLayout.blocks());
        all.addAll(AshFerryLayout.BLOCKS);
        all.addAll(AshCapitalLayout.BLOCKS);
        all.addAll(GoblinFortLayout.BLOCKS);
        all.addAll(LeafeAltars.BLOCKS);
        all.addAll(LeafeLandmarks.BLOCKS);
        all.addAll(MysticPlaces.BLOCKS);
        all.addAll(FishPonds.BLOCKS);
        all.addAll(Monuments.BLOCKS);
        all.addAll(TownDetail.blocks());
        all.addAll(GatherSpots.blocks());
        all.addAll(CraftSites.blocks());
        all.addAll(FacilityFronts.blocks());
        all.addAll(com.mmmo.tavern.CardTables.blocks());
        return Set.copyOf(all);
    }


    private WorldShape() {}

    // ---- 高さ

    /**
     * 海岸までの距離(正 = 陸の内側)。リーフェの半島と本土を合わせた形。
     * 拠点と狩場の周りは必ず陸にする。外周の壁の手前は必ず海にする。
     */
    public static double coast(double x, double z) {
        double c = Math.max(Continent.lobe(x, z), Continent.mainland(x, z));
        for (WorldLayout.Site s : COAST_SITES) {
            // 見る範囲は blob が必ず −60 以下になる所まで(四角く切ると、まっすぐな岸ができる)
            double m = s.radius() + 60 + 470;
            if (Math.abs(x - s.x()) > m || Math.abs(z - s.z()) > m) continue;
            // 縁から 60 ブロックまでは必ず陸。その外は雑音で出入りを付ける(丸い岸にしない)
            double out = s.dist(x, z) - s.radius() - 60;
            double blob = 200 - Math.max(0, out);
            if (out > 0 && blob > c) blob += 420 * (Noise.fbm(x / 100.0, z / 100.0, 3, SEED + 365) - 0.5) * smooth(out / 80);
            // 深い海(−60 より下は深さが同じ)は変えない: 沖の群島はそのまま
            if (blob > -60) c = Math.max(c, blob);
        }
        // 南の端は外周の壁が近い: 壁に沿ったまっすぐな岸にならないように、手前から陸を削る
        c -= Math.max(0, z - 560) * 1.6;
        return Math.min(c, BARRIER - 40 - Math.max(Math.abs(x - Continent.CX), Math.abs(z - Continent.CZ)));
    }

    /** 周りを必ず陸にする場所(拠点の全部と、狩場)。 */
    private static final java.util.List<WorldLayout.Site> COAST_SITES = coastSites();

    private static java.util.List<WorldLayout.Site> coastSites() {
        java.util.List<WorldLayout.Site> out = new java.util.ArrayList<>(WorldLayout.SITES);
        out.removeIf(s -> WorldLayout.SEA_SITES.contains(s.id()));
        for (WorldLayout.Zone zn : WorldLayout.ZONES) out.add(new WorldLayout.Site(zn.id(), zn.x(), zn.z(), zn.radius(), 0, 0));
        return java.util.List.copyOf(out);
    }

    private static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** 列の地形の中身(高さと、地面の材質を決めるための値)。ThreadLocal の使い回しなので、次の sample で書き換わる。 */
    static final class Sample {
        int h;
        /** 地形の地域と、地面・木の地域(境の近くで両側が混ざるように、列ごとに少しずらして決める)。 */
        Continent.Region region, cover, shore;
        /** 土地柄を決めるゆっくりした雑音 2 つ(0〜1)。 */
        double var, var2;
        /** カルムの台地・灰都の火山・山脈・リーフェの丘の持ち上げ。川の度合い(0〜1)。 */
        double mesa, cone, range, river, knoll, far;
        /** 崖の海岸か(砂浜にならず、切り立つ)。 */
        boolean cliff;
        /** 灰都の陸か(0 = 湖、1 = 本島、2 = 小島)。沖の島か。氷河の湖か。カルムのオアシスか。 */
        int isle;
        boolean island, glacier, oasis;
        double coast;
        /** 道と拠点からの離れ具合(まだ出していない時は負)。 */
        double clear;
    }

    private static final ThreadLocal<Sample> SAMPLE = ThreadLocal.withInitial(Sample::new);
    private static final ThreadLocal<double[]> TMP = ThreadLocal.withInitial(() -> new double[2]);
    /** 山・台地・火山を抑える範囲の上限(これより遠い所は一律)。 */
    private static final double CLEAR_LIMIT = 220;

    private static double clear(int x, int z, Sample s) {
        if (s.clear < 0) s.clear = WorldLayout.clearance(x, z, CLEAR_LIMIT);
        return s.clear;
    }

    /** 地域ごとの素の地形の高さ。primary = その列の地域として呼んだ時(材質用の値を s に残す)。 */
    private static double base(Continent.Region reg, int x, int z, double u, double w, Sample s, boolean primary) {
        switch (reg) {
            case RIEFE: {
                // P1 の島と同じ式
                double hills = LAND + 9 * (Noise.fbm(x / 95.0, z / 95.0, 4, SEED) - 0.5) + 4 * (Noise.fbm(x / 28.0, z / 28.0, 2, SEED + 3) - 0.5);
                double lake = Noise.fbm(x / 70.0 + 100, z / 70.0, 3, SEED + 11);
                if (lake > 0.68 && !DungeonLayout.under(x, z)) hills -= (lake - 0.68) * 55;
                // 丘: P1 の町・狩場・道から離れた所だけ(近くは P1 の平原のまま)
                double far = smooth((WorldLayout.riefeClear(x, z, clear(x, z, s)) - 50) / 170);
                if (far > 0) {
                    double knoll = Math.max(0, Noise.fbm(x / 170.0, z / 170.0, 3, SEED + 371) - 0.42) * 95;
                    // 段丘: 所どころ、丘が 6 ブロックごとの段になる(段の縁は小さな崖)
                    if (Noise.fbm(x / 260.0, z / 260.0, 2, SEED + 373) > 0.52) {
                        double step = Math.floor(knoll / 6), frac = knoll / 6 - step;
                        knoll = (step + smooth(Math.min(1, frac * 3))) * 6;
                    }
                    knoll *= far;
                    // くぼ地(深い所は池になる)と、小さなこぶ
                    double dell = Math.max(0, Noise.fbm(x / 120.0, z / 120.0, 3, SEED + 375) - 0.60) * 95 * far;
                    hills += knoll - dell + 6 * (Noise.fbm(x / 45.0, z / 45.0, 2, SEED + 377) - 0.5) * far;
                    if (primary) {
                        s.knoll = knoll;
                        s.far = far;
                    }
                }
                return hills;
            }
            case ELDA: {
                double h = 72 + 16 * (Noise.fbm(x / 140.0, z / 140.0, 4, SEED + 201) - 0.5) + 5 * (Noise.fbm(x / 30.0, z / 30.0, 2, SEED + 203) - 0.5);
                // 桜の高台
                h += 16 * smooth((s.var - 0.55) / 0.12);
                double pond = Noise.fbm(x / 80.0, z / 80.0, 3, SEED + 205);
                if (pond > 0.70) h -= (pond - 0.70) * 55;
                return h;
            }
            case CALM: {
                double h = 70 + 10 * (Noise.fbm(x / 110.0, z / 110.0, 3, SEED + 211) - 0.5) + 2.5 * (Noise.fbm(x / 18.0, z / 18.0, 2, SEED + 213) - 0.5);
                // 塩の平原(真っ平ら)
                double salt = smooth((0.37 - s.var) / 0.05);
                h += (68.4 - h) * salt;
                double m = Noise.fbm(x / 170.0, z / 170.0, 3, SEED + 215);
                if (m > 0.58 && salt < 1) {
                    double cf = smooth((clear(x, z, s) - 10) / 90) * (1 - salt);
                    if (cf > 0) {
                        // 台地: 8 ブロックごとの段(段の縁は急)
                        double lift = Math.min((m - 0.58) * 260, 40);
                        double step = Math.floor(lift / 8), frac = (lift - step * 8) / 8;
                        lift = (step + smooth(Math.min(1, frac * 4))) * 8 * cf;
                        if (primary) s.mesa = lift;
                        h += lift;
                    }
                } else if (salt <= 0) {
                    // オアシス(台地の無い低い所の泉)
                    double oasis = Noise.fbm(x / 85.0, z / 85.0, 3, SEED + 217);
                    if (oasis > 0.69) {
                        h -= (oasis - 0.69) * 110;
                        if (primary) s.oasis = true;
                    }
                }
                return h;
            }
            case GLACIE: {
                double h = 86 + 6 * (Noise.fbm(x / 120.0, z / 120.0, 3, SEED + 221) - 0.5);
                double cf = smooth((clear(x, z, s) - 14) / 200);
                if (cf > 0) {
                    double rn = 1 - Math.abs(2 * Noise.fbm(x / 300.0, z / 300.0, 4, SEED + 223) - 1);
                    double big = Noise.fbm(x / 700.0, z / 700.0, 2, SEED + 225);
                    double m = Math.pow(rn, 1.6) * (0.45 + 0.75 * big) * 200 + 18 * (Noise.fbm(x / 55.0, z / 55.0, 3, SEED + 227) - 0.5);
                    h += Math.max(0, m) * cf;
                }
                if (h > 215) h = 215 + (h - 215) * 0.5;
                // 氷河の湖(山に囲まれた盆地)
                double gd = Math.hypot(x - GLACIER_X, z - GLACIER_Z);
                if (gd < GLACIER_R + 70) {
                    h += (SEA - 5 - h) * smooth(1 - (gd - GLACIER_R) / 70);
                    if (primary && gd < GLACIER_R + 6) s.glacier = true;
                }
                return Math.min(h, PEAK);
            }
            case NOCTE: {
                double h = Math.max(59, 63.7 + 12 * (Noise.fbm(x / 60.0, z / 60.0, 3, SEED + 231) - 0.5) + 2 * (Noise.fbm(x / 14.0, z / 14.0, 2, SEED + 233) - 0.5));
                // 廃都の台地(沼より一段高い、石の多い土地)
                double plateau = smooth((0.38 - s.var) / 0.05);
                return h + (71 + 3 * (Noise.fbm(x / 40.0, z / 40.0, 2, SEED + 235) - 0.5) - h) * plateau;
            }
            default: {
                // 灰都: 大きな湖の真ん中に本島(南に都の台地、北に火山)。湖には小島
                double r = Math.hypot(u - Continent.AX, w - Continent.AZ);
                double shore = ashvelShore(u, w);
                double e = shore - r;
                if (e > 0) {
                    double h = SEA + 1.5 + Math.min(e, 18) / 18 * 5.5 + 7 * (Noise.fbm(x / 70.0, z / 70.0, 3, SEED + 243) - 0.5) * Math.min(1, e / 40);
                    double dv = Math.hypot(x - VOLCANO_X, z - VOLCANO_Z);
                    if (dv < VOLCANO_R) {
                        double cone = Math.pow(1 - Math.max(dv, CRATER_R) / (double) VOLCANO_R, 1.35) * 172;
                        cone *= smooth(Math.min(1, e / 50)) * smooth((clear(x, z, s) - 8) / 60);
                        if (primary) s.cone = cone;
                        h += cone;
                        h = dv < CRATER_R ? craterInside(x, z, dv, h) : craterPath(x, z, h);
                    }
                    if (primary) s.isle = 1;
                    return h;
                }
                double floor = SEA - 3 + Math.max(-16, e * 0.3);
                double islet = islet(u, w);
                if (islet > floor) {
                    if (primary && islet > SEA) s.isle = 2;
                    return islet;
                }
                return floor;
            }
        }
    }

    /** 湖の小島の高さ(無い所は大きな負の値)。格子ごとに 1 つまで、本島と岸から離す。 */
    private static double islet(double u, double w) {
        int cx = Math.floorDiv((int) Math.floor(u), ISLET_CELL), cz = Math.floorDiv((int) Math.floor(w), ISLET_CELL);
        double best = -1.0e9;
        for (int gx = cx - 1; gx <= cx + 1; gx++) {
            for (int gz = cz - 1; gz <= cz + 1; gz++) {
                if (Noise.rand01(gx, gz, SEED + 261) >= 0.55) continue;
                double ix = gx * ISLET_CELL + 30 + Noise.rand01(gx, gz, SEED + 263) * (ISLET_CELL - 60);
                double iz = gz * ISLET_CELL + 30 + Noise.rand01(gx, gz, SEED + 265) * (ISLET_CELL - 60);
                double rr = Math.hypot(ix - Continent.AX, iz - Continent.AZ);
                if (rr < 460 || rr > Continent.LAKE_R - 110) continue;
                double rad = 12 + Noise.rand01(gx, gz, SEED + 267) * 24;
                double d = Math.hypot(u - ix, w - iz);
                if (d >= rad + 8) continue;
                double top = SEA + 2 + Noise.rand01(gx, gz, SEED + 269) * 9;
                double h = d < rad ? SEA + 1 + (top - SEA - 1) * Math.pow(1 - d / rad, 0.7) : SEA + 1 - (d - rad) * 1.5;
                best = Math.max(best, h);
            }
        }
        return best;
    }

    /** 沖の群島の高さ(無い所は大きな負の値)。海岸から 70〜560 ブロックの海に、雑音の高い所だけ顔を出す。 */
    private static double island(int x, int z, double c) {
        if (c > -70 || c < -700) return -1.0e9;
        double t = Noise.fbm(x / 230.0, z / 230.0, 3, SEED + 301) - 0.57;
        if (t <= 0) return -1.0e9;
        // 外周の壁の手前は必ず海
        double wall = BARRIER - 40 - Continent.ring(x, z);
        double fade = smooth((-70 - c) / 60) * smooth((c + 700) / 120) * smooth((wall - 30) / 90);
        return SEA - 6 + Math.min(34, t * 300) * fade + 3 * (Noise.fbm(x / 26.0, z / 26.0, 2, SEED + 303) - 0.5);
    }

    /** 起伏: 拠点・道からこの距離までは足さず、そこから RELIEF_FADE かけて全部にする。 */
    public static final double RELIEF_CLEAR = 18, RELIEF_FADE = 110;

    /** 地域ごとの起伏の大きさ(ブロック)。灰都は湖と火山なので足さない。沼は低く。 */
    static double reliefAmp(Continent.Region r) {
        return switch (r) {
            case RIEFE -> 16;
            case ELDA -> 18;
            case CALM -> 14;
            case GLACIE -> 10;
            default -> 0;      // 沼地(水の多い低地)と灰都(湖と火山)は足さない
        };
    }

    /** 起伏を足さない物(拠点・道のほかに、高さの決まった物): 洞窟・祭壇・名所・神秘の場所・ダンジョンの部屋と通路・人(役目の無い人も)。{x, z, 半径}。 */
    private static volatile double[][] keep;

    private static double[][] keepList() {
        double[][] k = keep;
        if (k != null) return k;
        List<double[]> out = new ArrayList<>();
        for (EldaCaves.Cave c : EldaCaves.EVERY) out.add(new double[] {(c.x0() + c.x1()) / 2.0, (c.z0() + c.z1()) / 2.0, Math.hypot(c.x1() - c.x0(), c.z1() - c.z0()) / 2 + 12});
        for (List<EldaAltars.Altar> l : List.of(EldaAltars.ALL, EldaAltars.NOCT, EldaAltars.CALM, EldaAltars.GLACIE))
            for (EldaAltars.Altar a : l) out.add(new double[] {a.x(), a.z(), a.r() + 16});
        for (EldaAltars.Altar a : LeafeAltars.ALL) out.add(new double[] {a.x(), a.z(), a.r() + 16});
        for (LeafeLandmarks.Landmark l : LeafeLandmarks.ALL) out.add(new double[] {l.x(), l.z(), l.r() + 16});
        for (EldaLandmarks.Landmark l : EldaLandmarks.ALL) out.add(new double[] {l.x(), l.z(), l.r() + 16});
        for (CalmLandmarks.Landmark l : CalmLandmarks.ALL) out.add(new double[] {l.x(), l.z(), l.r() + 16});
        for (NoctLandmarks.Landmark l : NoctLandmarks.ALL) out.add(new double[] {l.x(), l.z(), l.r() + 16});
        for (MysticPlaces.Place pl : MysticPlaces.ALL) out.add(new double[] {pl.x(), pl.z(), pl.r() + 16});
        for (FishPonds.Pond pd : FishPonds.ALL) out.add(new double[] {pd.x(), pd.z(), pd.reach() + 16});   // 主の池(2026-12-13)
        for (DungeonSite d : Dungeons.ALL) {      // 部屋の上(入口の高さは地形から決めるので、ここでは間取りだけを見る)
            for (DungeonLayout.Room r : d.plan().rooms()) out.add(new double[] {r.x(), r.z(), Math.hypot(r.hw(), r.hd()) + 16});
            for (DungeonLayout.Corridor c : d.plan().corridors()) {
                out.add(new double[] {c.x0(), c.z0(), 16});
                out.add(new double[] {c.x1(), c.z1(), 16});
            }
        }
        var npcs = com.mmmo.npc.NpcDefs.LOADER.all();
        for (com.mmmo.npc.NpcDef n : npcs.values()) out.add(new double[] {n.x(), n.z(), 12});
        k = out.toArray(new double[0][]);
        if (!npcs.isEmpty()) keep = k;      // 人の定義が読み込まれる前は覚えない
        return k;
    }

    /** keepClear と同じ。ただし中心が (ex, ez) の物は除く(Monuments の置き場所探し。NaN なら除かない)。 */
    static double keepClearExcept(int x, int z, double ex, double ez) {
        double best = CLEAR_LIMIT;
        for (double[] k : keepList()) {
            if (k[0] == ex && k[1] == ez) continue;
            double m = best + k[2];
            if (Math.abs(x - k[0]) > m || Math.abs(z - k[1]) > m) continue;
            best = Math.min(best, Math.max(0, Math.hypot(x - k[0], z - k[1]) - k[2]));
        }
        return best;
    }

    /** 起伏を足さない物からの距離(縁から)。 */
    static double keepClear(int x, int z) {
        double best = CLEAR_LIMIT;
        for (double[] k : keepList()) {
            double m = best + k[2];
            if (Math.abs(x - k[0]) > m || Math.abs(z - k[1]) > m) continue;
            best = Math.min(best, Math.max(0, Math.hypot(x - k[0], z - k[1]) - k[2]));
        }
        return best;
    }

    /** 起伏の高さ(純関数): 尾根(細く高い)と、ゆるいうねり。谷は浅め。所どころ 5 ブロックごとの段(段の縁は小さな崖)。 */
    static double relief(int x, int z, double amp) {
        double ridge = 1 - Math.abs(2 * Noise.fbm(x / 230.0, z / 230.0, 4, SEED + 391) - 1);
        double swell = Noise.fbm(x / 95.0, z / 95.0, 3, SEED + 393) - 0.5;
        double r = Math.max(-0.6, 0.75 * (ridge - 0.5) * 2 + 0.9 * swell) * amp;
        if (Noise.fbm(x / 320.0, z / 320.0, 2, SEED + 395) > 0.55) {
            double step = Math.floor(r / 5), frac = r / 5 - step;
            r = (step + smooth(Math.min(1, frac * 3))) * 5;
        }
        return r;
    }

    /** 列 (x, z) の地形を出す。 */
    static Sample sample(int x, int z) {
        Sample s = SAMPLE.get();
        double[] t = TMP.get();
        Continent.warp(x, z, t);
        double u = t[0], w = t[1];
        Continent.Region reg = Continent.regionW(u, w);
        s.region = reg;
        // 地面と木の地域: 境の近くで両側がまだらに混ざる
        s.cover = Continent.regionW(u + 150 * (Noise.rand01(x, z, SEED + 351) - 0.5), w + 150 * (Noise.rand01(x, z, SEED + 353) - 0.5));
        s.shore = Continent.shore(u, w);
        s.var = Noise.fbm(x / 420.0, z / 420.0, 2, SEED + 311);
        s.var2 = Noise.fbm(x / 260.0, z / 260.0, 2, SEED + 313);
        s.mesa = 0;
        s.knoll = 0;
        s.far = 0;
        s.cliff = false;
        s.cone = 0;
        s.range = 0;
        s.river = 0;
        s.isle = 0;
        s.island = false;
        s.glacier = false;
        s.oasis = false;
        s.clear = -1;
        double h = base(reg, x, z, u, w, s, true);
        double amp = reliefAmp(reg);
        // 地域の境: 両側の地形をなだらかに混ぜる(壁は無い)
        Continent.border(u, w, Continent.BLEND, t);
        if (t[0] < Continent.BLEND) {
            double bd = t[0];
            Continent.Region[] sides = Continent.sides((int) t[1], u, w);
            Continent.Region other = sides[0] == reg ? sides[1] : sides[0];
            double ho = base(other, x, z, u, w, s, false);
            double k = 0.5 * (1 - smooth(bd / Continent.BLEND));
            h += (ho - h) * k;
            amp += (reliefAmp(other) - amp) * k;
        }
        // 起伏(依頼者の指示 2026-11-25「世界の高低差」→ 起伏を大きく): 町・道・狩場・拠点から離れた所だけ、尾根と谷を足す。所どころ段になって小さな崖
        if (amp > 0) {
            double cf = smooth((Math.min(clear(x, z, s), keepClear(x, z)) - RELIEF_CLEAR) / RELIEF_FADE);
            if (cf > 0) h += relief(x, z, amp) * cf;
        }
        // 山脈(道と拠点の近くは峠になる)
        double lift = Continent.rangeLift(x, z);
        if (lift > 0) {
            lift *= smooth((clear(x, z, s) - 14) / 160);
            h += lift;
            s.range = lift;
        }
        // 川(海面の高さ。高い土地では谷になる。拠点は避ける)
        double rd = Continent.riverDist(x, z, 80);
        if (rd < 80) {
            double bank = 8 + Math.max(0, Math.min(26, (h - SEA) * 0.5));
            // 道の近くは岸をなだらかにする(橋へ歩いて下りられるように)
            double near = 1 - smooth((clear(x, z, s) - 10) / 30);
            if (near > 0) bank += Math.max(0, (h - SEA + 4) * 2.4 - bank) * near;
            if (rd < bank) {
                double k = (rd <= 0 ? 1 : 1 - smooth(rd / bank)) * smooth(WorldLayout.siteDist(x, z, 40) / 40);
                double bed = SEA - 4 - 2 * Noise.fbm(x / 20.0, z / 20.0, 2, SEED + 335);
                if (bed < h) h += (bed - h) * k;
                s.river = k;
            }
        }
        double[] flat = WorldLayout.flatten(x, z);
        // 川が中を流れる拠点は、川の所を埋めない。湖に面した拠点は、自然の湖の所を埋めない
        if (flat != null) h += (flat[1] - h) * flat[0] * (flat[2] == 1 ? 1 - s.river : flat[2] == 2 && h < SEA ? 0 : 1);
        h = SkyVillage.raise(x, z, h);   // 天巣の隠れ里の峰(素の高さより下げない)
        double c = coast(x, z);
        s.coast = c;
        if (c < 0) {
            h = SEA - 2 + Math.max(-24, c * 0.4);
            double isl = island(x, z, c);
            if (isl > h) {
                h = isl;
                s.island = isl >= SEA;
            }
        } else if (c < BEACH) {
            // 所どころ、砂浜ではなく崖の海岸(高い土地が海へ切り立つ)
            s.cliff = h > SEA + 6 && Noise.fbm(x / 200.0, z / 200.0, 2, SEED + 381) > 0.54;
            double width = s.cliff ? 4 : BEACH;
            if (c < width) h = SEA + 1 + (h - SEA - 1) * (c / width);
        }
        s.h = (int) Math.floor(Math.min(h, PEAK));
        return s;
    }

    // ---- 灰都の火口(足場・堀・橋・石段)

    /** 火口の縁の内側の高さ。rim = その向きの縁の高さ(素の山の高さ)。 */
    private static double craterInside(int x, int z, double dv, double rim) {
        if (onCraterPass(x, z) && dv >= ARENA_R - 1) return ARENA_Y;      // 堀を渡る橋と、縁の切り通し
        if (arenaRock(x, z)) return ARENA_Y + ROCK_H;
        if (dv < ARENA_R) return ARENA_Y;
        double moat = LAVA_Y - 5;
        if (dv < MOAT_OUT) return moat;
        return moat + (rim - moat) * smooth((dv - MOAT_OUT) / (double) (CRATER_R - MOAT_OUT));
    }

    /** 足場の岩陰の列か。 */
    public static boolean arenaRock(int x, int z) {
        for (int[] r : ARENA_ROCKS)
            if (Math.abs(x - VOLCANO_X - r[0]) <= ROCK_HALF && Math.abs(z - VOLCANO_Z - r[1]) <= ROCK_HALF) return true;
        return false;
    }

    /** 火口の南の道筋(橋・切り通し・石段)の幅の中か。 */
    public static boolean onCraterPass(int x, int z) {
        return Math.abs(x - VOLCANO_X) <= PASS_HALF && z > VOLCANO_Z && z - VOLCANO_Z < PATH_END;
    }

    private static final ThreadLocal<boolean[]> PATH_BUSY = ThreadLocal.withInitial(() -> new boolean[1]);
    private static volatile int[] craterPathY;

    /** 縁の外の石段の高さ(南へ dz = z − VOLCANO_Z。縁の CRATER_R から PATH_END の手前まで)。縁の切り通しは足場の高さで始まり、外へ 1 歩で 1 段まで下りる。 */
    public static int[] craterPathY() {
        int[] p = craterPathY;
        if (p != null) return p;
        synchronized (WorldShape.class) {
            if (craterPathY != null) return craterPathY;
            p = new int[PATH_END - CRATER_R];
            boolean[] busy = PATH_BUSY.get();
            busy[0] = true;
            try {
                Sample tmp = new Sample();
                double[] t = new double[2];
                int prev = ARENA_Y;
                for (int i = 0; i < p.length; i++) {
                    int z = VOLCANO_Z + CRATER_R + i;
                    Continent.warp(VOLCANO_X, z, t);
                    tmp.clear = -1;
                    int nat = (int) Math.floor(base(Continent.Region.ASHVEL, VOLCANO_X, z, t[0], t[1], tmp, false));
                    prev = Math.min(prev, Math.max(nat, prev - 1));
                    p[i] = prev;
                }
            } finally {
                busy[0] = false;
            }
            craterPathY = p;
            return p;
        }
    }

    /** 縁の外: 道筋の列は石段の高さにする。 */
    private static double craterPath(int x, int z, double h) {
        if (!onCraterPass(x, z) || z - VOLCANO_Z < CRATER_R || PATH_BUSY.get()[0]) return h;
        return craterPathY()[z - VOLCANO_Z - CRATER_R];
    }

    /** 石段の段の列か(外側の隣が 1 段低い)。 */
    public static boolean craterStair(int x, int z) {
        int i = z - VOLCANO_Z - CRATER_R;
        if (!onCraterPass(x, z) || i < 0) return false;
        int[] p = craterPathY();
        return i + 1 < p.length && p[i + 1] == p[i] - 1;
    }

    /** 地面の一番上のブロックの高さ。 */
    /** 灰都の本島の岸の半径(ゆらした後の座標 u, w で、湖の真ん中から)。湖の主の見張り(AshvelLake)も使う。 */
    public static double ashvelShore(double u, double w) {
        return 350 + 110 * (Noise.fbm(u / 130.0, w / 130.0, 2, SEED + 241) - 0.5);
    }

    public static int height(int x, int z) {
        return sample(x, z).h;
    }

    /** 壁の所か(世界を囲む四角の輪)。 */
    public static boolean barrier(int x, int z) {
        return Continent.ring(x, z) == BARRIER;
    }

    /** 世界の中(壁の内側)か。 */
    public static boolean inside(int x, int z) {
        return Continent.ring(x, z) < BARRIER;
    }

    // ---- 列

    private static final ThreadLocal<long[]> COL_KEY = ThreadLocal.withInitial(() -> new long[] {Long.MIN_VALUE});
    private static final ThreadLocal<BlockState[]> COL = ThreadLocal.withInitial(() -> new BlockState[HEIGHT]);

    /** 列 (x, z) の全部のブロック(添字 = y - MIN_Y)。返す配列は使い回すので、書き換えない・持ち続けない。 */
    public static BlockState[] column(int x, int z) {
        long key = ((long) x << 32) ^ (z & 0xFFFFFFFFL);
        long[] k = COL_KEY.get();
        BlockState[] col = COL.get();
        if (k[0] == key) return col;
        fill(x, z, col);
        k[0] = key;
        return col;
    }

    public static BlockState blockAt(int x, int y, int z) {
        if (y < MIN_Y || y >= MIN_Y + HEIGHT) return AIR;
        return column(x, z)[y - MIN_Y];
    }

    /** カルムの台地の縞(高さで色が変わる)。 */
    private static BlockState band(int y) {
        return switch (Math.floorMod(y, 9)) {
            case 0 -> WHITE_T;
            case 3, 8 -> ORANGE_T;
            case 6 -> RED_T;
            case 7 -> YELLOW_T;
            default -> TERRACOTTA;
        };
    }

    private static void fill(int x, int z, BlockState[] col) {
        FacilityFronts.ensure();    // 施設の戸口(広げる・看板・置物)を先に決める
        CraftSites.ensure();        // 生産台の場所を先に決める(この列を作る途中で、別の列の計算を走らせない)
        fillBase(x, z, col);
        FacilityFronts.stamp(x, z, col);
        CraftSites.stamp(x, z, col);
        TravelPoints.removeLodestone(x, z, col);
    }

    /** 生産台を置く前の列(CraftSites が場所を決める時に使う。新しい配列を返す)。 */
    static BlockState[] baseColumn(int x, int z) {
        BlockState[] col = new BlockState[HEIGHT];
        fillBase(x, z, col);
        return col;
    }

    private static void fillBase(int x, int z, BlockState[] col) {
        java.util.Arrays.fill(col, AIR);
        if (barrier(x, z)) {
            java.util.Arrays.fill(col, BARRIER_BLOCK);
            return;
        }
        Sample smp = sample(x, z);
        // sample は使い回しなので、使う値を先に写す(木の計算で書き換わる)
        Continent.Region reg = smp.cover == Continent.Region.ASHVEL && smp.isle == 0 ? smp.shore : smp.cover;
        double mesa = smp.mesa, cone = smp.cone, c = smp.coast, var = smp.var, var2 = smp.var2, range = smp.range, river = smp.river, knoll = smp.knoll;
        int isle = smp.isle;
        boolean island = smp.island, glacier = smp.glacier, oasis = smp.oasis, lake = smp.region == Continent.Region.ASHVEL;
        int h = Math.max(MIN_Y + 2, Math.min(PEAK, smp.h));
        boolean sea = c < 0 && !island;
        boolean cliff = smp.cliff;
        double far = smp.far;
        boolean beach = c < (cliff ? 2 : BEACH + 2) && c >= 0 || island && h <= SEA + 1;
        boolean underwater = h < SEA;
        double r = Noise.rand01(x, z, SEED + 21);
        // 地面の材質(地域と土地柄)
        BlockState top = GRASS, sub = DIRT, bed = r < 0.3 ? CLAY : GRAVEL, shore = SAND;
        switch (reg) {
            case RIEFE -> {
                // 丘の上は岩が顔を出す。白樺の林と雑木林の下は、腐葉土と苔がまじる
                if (knoll > 9 && r < (knoll - 9) / 14) top = r < 0.08 ? ANDESITE_ROCK : r < 0.2 ? STONE : COARSE;
                else if (far > 0.5 && (var < 0.43 || var2 > 0.60) && r < 0.16) top = r < 0.1 ? PODZOL : MOSS;
            }
            case ELDA -> {
                if (var2 > 0.70) top = r < 0.7 ? MYCELIUM : PODZOL;          // 茸の森
                else if (var > 0.56) top = GRASS;                             // 桜の高台
                else if (var < 0.44) top = r < 0.4 ? PODZOL : r < 0.5 ? MOSS : GRASS;   // 深い森
                else top = r < 0.1 ? PODZOL : r < 0.14 ? MOSS : GRASS;
            }
            case CALM -> {
                boolean red = var > 0.6;
                top = var < 0.36 ? (r < 0.12 ? DIORITE : CALCITE) : red ? RED_SAND : SAND;
                sub = red ? RED_SANDSTONE : SAND;
                bed = SAND;
                if (oasis && h <= SEA + 3 && h >= SEA) top = GRASS;
            }
            case GLACIE -> {
                top = h > 205 ? (r < 0.3 ? BLUE_ICE : PACKED_ICE) : h > 135 && Noise.fbm(x / 22.0, z / 22.0, 2, SEED + 229) > 0.6 ? (r < 0.3 ? ANDESITE_ROCK : STONE) : SNOW;
                sub = STONE;
                shore = GRAVEL;
            }
            case NOCTE -> {
                if (var < 0.36) top = r < 0.3 ? MOSSY_COBBLE : r < 0.5 ? COBBLE : GRASS;          // 廃都の台地
                else if (var > 0.6) top = r < 0.25 ? MYCELIUM : r < 0.6 ? COARSE : MUD;           // 枯れ木の沼
                else top = h <= SEA || r < 0.3 ? MUD : GRASS;
                bed = MUD;
                shore = MUD;
            }
            default -> {
                boolean hot = cone > 6 && Math.hypot(x - VOLCANO_X, z - VOLCANO_Z) < CRATER_R + 14;
                top = hot ? (r < 0.45 ? MAGMA : BLACKSTONE) : cone > 6 ? (r < 0.6 ? BASALT : BLACKSTONE)
                        : r < 0.35 ? ASH : r < 0.6 ? TUFF : r < 0.85 ? BASALT : BLACKSTONE;
                if (cone > 6 && Math.hypot(x - VOLCANO_X, z - VOLCANO_Z) < CRATER_R) top = OBSIDIAN;
                if (cone > 6 && Math.hypot(x - VOLCANO_X, z - VOLCANO_Z) < ARENA_R) top = r < 0.35 ? BLACKSTONE : r < 0.5 ? BASALT : OBSIDIAN;   // 竜の足場
                if (arenaRock(x, z)) top = PILLAR;
                if (onCraterPass(x, z) && Math.hypot(x - VOLCANO_X, z - VOLCANO_Z) >= ARENA_R - 1) top = BLACKSTONE;                                                                          // 橋と石段(溶岩石にしない)
                sub = BLACKSTONE;
                bed = r < 0.5 ? GRAVEL : TUFF;
                shore = r < 0.5 ? GRAVEL : BLACKSTONE;
            }
        }
        if (range > 30 && (range > 55 || r < (range - 30) / 25)) {
            top = h > 150 ? SNOW : r < 0.25 ? ANDESITE_ROCK : STONE;
            sub = STONE;
        }
        if (island) {
            switch (reg) {
                case CALM -> top = SAND;
                case GLACIE -> top = r < 0.5 ? PACKED_ICE : SNOW;
                case NOCTE -> top = r < 0.4 ? MUD : GRASS;
                case ASHVEL -> top = BASALT;
                default -> top = GRASS;
            }
        }
        if (river > 0.5 && !underwater && reg != Continent.Region.GLACIE && reg != Continent.Region.ASHVEL) top = r < 0.5 ? GRAVEL : shore;
        boolean natural = !underwater && !beach && range <= 30 && river <= 0.5;
        col[0] = BEDROCK;
        int mesaFrom = mesa > 2 ? h - (int) mesa - 1 : Integer.MAX_VALUE;
        boolean calm = reg == Continent.Region.CALM;
        for (int y = 1; y <= h; y++) {
            BlockState s;
            if (y >= mesaFrom) s = band(y);
            else if (y < h - 3) s = calm && y >= h - 10 ? SANDSTONE : STONE;
            else if (y < h) s = beach ? shore : sub;
            else if (underwater) s = beach || sea && c > -30 ? shore : bed;
            else s = beach ? shore : top;
            col[y - MIN_Y] = s;
        }
        if (lake && isle == 1 && craterStair(x, z)) col[h - MIN_Y] = CRATER_STAIRS;      // 火口への石段(北へ上る)
        if (lake && isle == 1 && x == VOLCANO_X + BELL_DX && z == VOLCANO_Z + BELL_DZ) {   // レイドの鐘(world/CraterRaid)
            col[h + 1 - MIN_Y] = of(Blocks.POLISHED_BLACKSTONE);
            col[h + 2 - MIN_Y] = of(Blocks.BELL);
        }
        BlockState placedTop = col[h - MIN_Y];
        for (int y = h + 1; y <= SEA; y++) col[y - MIN_Y] = WATER;
        // 灰都の火口: 溶岩の湖
        if (lake && isle == 1 && h < LAVA_Y && Math.hypot(x - VOLCANO_X, z - VOLCANO_Z) < CRATER_R) {
            for (int y = h + 1; y <= LAVA_Y; y++) col[y - MIN_Y] = LAVA;
            return;
        }
        // 雪山の水は凍る(内陸は一面の氷、海は岸の近くに流氷)。氷河の湖は青い氷
        if (underwater && reg == Continent.Region.GLACIE && !lake) {
            if (glacier) col[SEA - MIN_Y] = BLUE_ICE;
            else if (c >= 0) col[SEA - MIN_Y] = ICE;
            else if (c > -150 && Noise.fbm(x / 24.0, z / 24.0, 2, SEED + 305) > 0.5 + (-c) / 600.0) col[SEA - MIN_Y] = r < 0.2 ? PACKED_ICE : ICE;
        }
        // 灰湖の渡し(終章。外の岸の渡し場と本島の浜の桟橋。2026-11-30)
        if (AshFerryLayout.overlay(x, z, col, h)) return;
        // 灰都の浮き島の連なり(上へ登るダンジョン)。火山の島の北の灰の海の上
        if (lake && AshLayout.overlay(x, z, col, h)) return;
        // 海の岩(岸のすぐ沖に立つ岩。全部の海岸)
        if (sea && c > -55 && c < -6 && !WorldLayout.onRoad(x, z)) {
            int stack = spire(x, z, SEED + 391, 60, 0.3);
            if (stack > 0) {
                for (int y = h + 1; y <= Math.min(SEA + stack / 2, PEAK); y++) col[y - MIN_Y] = Noise.rand01(x * 31 + y, z, SEED + 393) < 0.25 ? ANDESITE_ROCK : STONE;
                return;
            }
        }
        if (TownLayout.covers(x, z)) {
            TownLayout.overlay(x, z, col);
            return;
        }
        if (ShizukuLayout.covers(x, z)) {
            ShizukuLayout.overlay(x, z, col);
            RootHollowLayout.overlay(x, z, col);      // 村の真下の深い所(主の間・宝の間)
            return;
        }
        if (SumikaLayout.covers(x, z)) {
            SumikaLayout.overlay(x, z, col);
            return;
        }
        if (AshibeLayout.covers(x, z)) {
            AshibeLayout.overlay(x, z, col);
            return;
        }
        if (NollLayout.covers(x, z)) {
            NollLayout.overlay(x, z, col);
            return;
        }
        if (CanopiaLayout.covers(x, z)) {
            CanopiaLayout.overlay(x, z, col);
            return;
        }
        if (MycelaLayout.covers(x, z)) {
            MycelaLayout.overlay(x, z, col);
            return;
        }
        if (HanamiyaLayout.covers(x, z)) {
            HanamiyaLayout.overlay(x, z, col);
            return;
        }
        if (TorvaLayout.covers(x, z)) {
            TorvaLayout.overlay(x, z, col);
            return;
        }
        if (LeafeVillages.covers(x, z)) {
            LeafeVillages.overlay(x, z, col);
            return;
        }
        if (QuarryLayout.covers(x, z)) {
            QuarryLayout.overlay(x, z, col);
            return;
        }
        if (RanchLayout.covers(x, z)) {
            RanchLayout.overlay(x, z, col);
            return;
        }
        if (MilfenLayout.covers(x, z)) {
            MilfenLayout.overlay(x, z, col);
            plaza(x, z, col);
            return;
        }
        if (SilvaraLayout.covers(x, z)) {
            SilvaraLayout.overlay(x, z, col);
            plaza(x, z, col);
            return;
        }
        if (SilvaraLayout.crownReach(x, z)) SilvaraLayout.crownOnly(x, z, col);   // 大樹の樹冠が都の外へ張り出す所(2026-11-18)
        if (NamoriLayout.covers(x, z)) {
            NamoriLayout.overlay(x, z, col);
            return;
        }
        if (OribeLayout.covers(x, z)) {
            OribeLayout.overlay(x, z, col);
            return;
        }
        if (HisokaLayout.covers(x, z)) {
            HisokaLayout.overlay(x, z, col);
            return;
        }
        if (NarikaneLayout.covers(x, z)) {
            NarikaneLayout.overlay(x, z, col);
            return;
        }
        if (MinamoLayout.covers(x, z)) {
            MinamoLayout.overlay(x, z, col);
            return;
        }
        if (NigayomoLayout.covers(x, z)) {
            NigayomoLayout.overlay(x, z, col);
            return;
        }
        if (YoshikaLayout.covers(x, z)) {
            YoshikaLayout.overlay(x, z, col);
            return;
        }
        if (MiokuriLayout.covers(x, z)) {
            MiokuriLayout.overlay(x, z, col);
            return;
        }
        if (NoctiaLayout.covers(x, z)) {
            NoctiaLayout.overlay(x, z, col);
            plaza(x, z, col);
            return;
        }
        // ノクトの立ち上がった巨獣の骸(上へ登るダンジョン)。西の沼
        if (x > 700 && BonesLayout.overlay(x, z, col, h)) return;
        // ノクトのダンジョン(P4)。道・木・草花を足さない
        if (x > 700 && DeadCityLayout.overlay(x, z, col, h)) return;
        if (x > 700 && PuppetManorLayout.overlay(x, z, col, h)) return;
        // ノクトの洞窟(P4)。岩山の所は、道・木・草花を足さない
        if (x > 700 && EldaCaves.overlay(x, z, col, h)) return;
        // ノクトのボス祭壇(P4)
        if (x > 700 && EldaAltars.overlay(x, z, col, h)) return;
        // ノクトの名所と、水の上の名所へ渡す板の道(P4)
        if (x > 700 && NoctLandmarks.overlay(x, z, col, h)) return;
        // 主の池(2026-12-13)。道・木・草花を足さない
        if (FishPonds.overlay(x, z, col, h)) return;
        // 地図に書かない神秘の場所(P4)。道・木・草花を足さない
        if (MysticPlaces.overlay(x, z, col, h)) return;
        // 各地の巨大な建造物(武器の形・石像。P4)。道・木・草花を足さない
        if (Monuments.overlay(x, z, col, h)) return;
        // カルムの倒れかけた巨像(上へ登るダンジョン)。砂の海の真ん中
        if (ColossusLayout.overlay(x, z, col, h)) return;
        // エルダの千年樹の洞(上へ登るダンジョン)。西の森
        if (TreeLayout.overlay(x, z, col, h)) return;
        // カルムのダンジョン 1 つ目(願いの大祭殿)。セルカの掘り場の北の門の奥
        if (WishShrineLayout.overlay(x, z, col, h)) return;
        // カルムのダンジョン 2 つ目(盗賊の砦)。赤い卓状台地の上
        if (BanditFortLayout.overlay(x, z, col, h)) return;
        if (CalmArenaLayout.overlay(x, z, col, h)) return;
        if (CalmVillages.covers(x, z)) {
            CalmVillages.overlay(x, z, col);
            return;
        }
        if (WadiaLayout.covers(x, z)) {
            WadiaLayout.overlay(x, z, col);
            return;
        }
        if (MilhaLayout.covers(x, z)) {
            MilhaLayout.overlay(x, z, col);
            return;
        }
        if (ZahraLayout.covers(x, z)) {
            ZahraLayout.overlay(x, z, col);
            return;
        }
        if (CalmardLayout.covers(x, z)) {
            CalmardLayout.overlay(x, z, col);
            plaza(x, z, col);
            return;
        }
        // グラシエの凍った大滝(上へ登るダンジョン)。東の海辺の雪原
        if (WaterfallLayout.overlay(x, z, col, h)) return;
        if (FortressLayout.covers(x, z) && FortressLayout.overlay(x, z, col)) return;
        if (FrosvaleLayout.covers(x, z)) {
            FrosvaleLayout.overlay(x, z, col);
            plaza(x, z, col);
            return;
        }
        if (SkyVillage.covers(x, z)) {
            SkyVillage.overlay(x, z, col);
            return;
        }
        if (GlacierVillages.covers(x, z)) {
            GlacierVillages.overlay(x, z, col);
            return;
        }
        if (ValmeLayout.covers(x, z)) {
            ValmeLayout.overlay(x, z, col);
            return;
        }
        if (SeelindeLayout.covers(x, z)) {
            SeelindeLayout.overlay(x, z, col);
            return;
        }
        if (SeelindeLayout.tunnel(x, z, col)) return;
        if (BergholmLayout.covers(x, z)) {
            BergholmLayout.overlay(x, z, col);
            OldMineLayout.overlay(x, z, col);         // 真ん中の坑口の奥の竪坑(町の崖の中)
            return;
        }
        if (GlacionLayout.covers(x, z)) {
            GlacionLayout.overlay(x, z, col);
            plaza(x, z, col);
            return;
        }
        // グラシエの洞窟(P4)。岩山の所は、道・木・草花を足さない
        if (x > 0 && reg == Continent.Region.GLACIE) {
            boolean cave = EldaCaves.overlay(x, z, col, h);
            boolean altar = EldaAltars.overlay(x, z, col, h);       // グラシエの祭壇(P4)
            if (cave || altar) return;
        }
        // 廃都ヴェル(灰都の大都市の跡と、沈んだ玉座への王の道。2026-12-01)
        if (reg == Continent.Region.ASHVEL && AshCapitalLayout.covers(x, z)) {
            AshCapitalLayout.overlay(x, z, col, h);
            plaza(x, z, col);
            return;
        }
        // 灰都の本島の祭壇(P4。灰の不死鳥)
        if (reg == Continent.Region.ASHVEL && EldaAltars.overlay(x, z, col, h)) return;
        // エルダとカルムの名所と洞窟(P4)。岩山・縦穴の口・名所の所は、道・木・草花を足さない
        if (x < -400) {
            boolean mark = EldaLandmarks.overlay(x, z, col, h) || CalmLandmarks.overlay(x, z, col, h);
            boolean cave = EldaCaves.overlay(x, z, col, h);
            boolean altar = EldaAltars.overlay(x, z, col, h);
            boolean temple = TempleLayout.overlay(x, z, col, h);
            if (mark || cave || altar || temple) return;
        }
        // リーフェのゴブリンの地下砦(P4)。岩山と門の前の広場は、道・木・草花を足さない
        if (GoblinFortLayout.overlay(x, z, col, h)) return;
        // リーフェのボス祭壇 3・洞窟 10(P4)
        if (LeafeAltars.overlay(x, z, col, h)) return;
        if (LeafeLandmarks.overlay(x, z, col, h)) return;
        if (x >= -700 && EldaCaves.overlay(x, z, col, h)) return;
        DungeonLayout.overlay(x, z, col);
        RootHollowLayout.overlay(x, z, col);
        OldMineLayout.overlay(x, z, col);
        int fort = FortLayout.overlay(x, z, col);
        if (fort == FortLayout.STRUCTURE || plaza(x, z, col)) return;
        if (WorldLayout.onRoad(x, z)) {
            // リーフェとエルダの間の海を渡る橋(依頼者の指示 2026-11-15: 道の土のままにしない)。海面の 1 つ上の板の床、縁に丸太と手すり、
            // 6 マスごとに石の柱(海底から)と床の下の梁、12 マスごとに灯り。浅瀬(海面の高さの土地)も橋にする
            if ((c < 0 || h <= SEA) && c < BEACH && !lake && h <= SEA + 1 && (reg == Continent.Region.RIEFE || reg == Continent.Region.ELDA)) {
                seaBridge(x, z, h, col, c < 0);
                return;
            }
            if (underwater) {
                col[SEA - MIN_Y] = lake ? BLACK_BRICKS : BRIDGE;
                return;
            }
            if (col[h - MIN_Y] == placedTop) {
                col[h - MIN_Y] = switch (smp.region) {
                    case CALM -> SANDSTONE;
                    case GLACIE -> COBBLE;
                    case ASHVEL -> BLACK_BRICKS;
                    default -> PATH;
                };
                col[h + 1 - MIN_Y] = AIR;
            }
            return;
        }
        if (fort != FortLayout.NONE || col[h - MIN_Y] != placedTop) return;
        boolean riefe = reg == Continent.Region.RIEFE, zoned = riefe && WorldLayout.zoneAt(x, z) != null;
        // リーフェの岩の塔(P1 の物から離れた所だけ)
        if (riefe && far > 0.6 && natural) {
            int tower = spire(x, z, SEED + 395, 64, 0.3);
            if (tower > 0) {
                for (int y = h; y <= Math.min(h + tower, PEAK); y++) {
                    double q = Noise.rand01(x * 31 + y, z, SEED + 397);
                    col[y - MIN_Y] = q < 0.2 ? MOSSY_COBBLE : q < 0.4 ? ANDESITE_ROCK : STONE;
                }
                return;
            }
        }
        // リーフェの水辺: 岸の葦、水面の睡蓮
        if (riefe && !lake && !sea) {
            if (underwater && h >= SEA - 3 && Noise.rand01(x, z, SEED + 37) < 0.06) {
                col[SEA + 1 - MIN_Y] = LILY_PAD;
                return;
            }
            if (h == SEA && !beach && Noise.rand01(x, z, SEED + 39) < 0.45
                    && (height(x + 1, z) < SEA || height(x - 1, z) < SEA || height(x, z + 1) < SEA || height(x, z - 1) < SEA)) {
                int n = 1 + (int) (Noise.rand01(x, z, SEED + 38) * 3);
                col[h - MIN_Y] = GRASS;
                for (int i = 1; i <= n; i++) col[h + i - MIN_Y] = REED;
                return;
            }
        }
        if (!WorldLayout.clearOfTrees(x, z)) trees(x, z, col);
        if (!natural) return;
        if (col[h + 1 - MIN_Y] != AIR) {
            // リーフェは草と花が多く、採集ポイントがほとんど置けなかった(依頼者の指摘 2026-11-22「少なすぎ」)。リーフェだけ、草と花の所にも置く(草は除く)
            if (reg != Continent.Region.RIEFE || !lowPlant(col[h + 1 - MIN_Y])) return;
            BlockState[] trial = col.clone();
            trial[h + 1 - MIN_Y] = AIR;
            if (h + 2 - MIN_Y < HEIGHT && lowPlant(trial[h + 2 - MIN_Y])) trial[h + 2 - MIN_Y] = AIR;
            if (GatherSpots.place(x, z, h, reg, placedTop == STONE || placedTop == ANDESITE_ROCK || placedTop == COARSE, placedTop == MYCELIUM, var, far, zoned, trial)) {
                System.arraycopy(trial, 0, col, 0, col.length);
            }
            return;
        }
        // 採集ポイント(P4)
        if (GatherSpots.place(x, z, h, reg, placedTop == STONE || placedTop == ANDESITE_ROCK || placedTop == COARSE, placedTop == MYCELIUM, var, far, zoned, col)) return;
        double d = Noise.rand01(x, z, SEED + 31);
        switch (reg) {
            case RIEFE -> {
                if (placedTop != GRASS) break;
                if (!zoned) {
                    // 狩場の外: 低木、転がった岩、かぼちゃの群れ
                    double m = Noise.rand01(x, z, SEED + 36);
                    if (m < 0.012) {
                        col[h + 1 - MIN_Y] = m < 0.006 ? BUSH : m < 0.009 ? AZALEA : BLOOM_AZALEA;
                        break;
                    }
                    if (m < 0.016) {
                        col[h + 1 - MIN_Y] = m < 0.014 ? COBBLE : MOSSY_COBBLE;
                        break;
                    }
                    if (m < 0.10 && Noise.fbm(x / 26.0, z / 26.0, 2, SEED + 383) > 0.74) {
                        col[h + 1 - MIN_Y] = PUMPKIN;
                        break;
                    }
                }
                if (var > 0.56) {
                    // 花畑(色とりどり)
                    BlockState[] bloom = {DANDELION, POPPY, CORNFLOWER, ALLIUM, RED_TULIP, ORANGE_TULIP, WHITE_TULIP, PINK_TULIP, OXEYE, BLUET};
                    if (d < 0.30) col[h + 1 - MIN_Y] = bloom[(int) (Noise.rand01(x / 6, z / 6, SEED + 35) * bloom.length) % bloom.length];
                    else if (d < 0.33) tall(col, h, d < 0.31 ? Blocks.LILAC : d < 0.32 ? Blocks.PEONY : Blocks.ROSE_BUSH);
                    else if (d < 0.5) col[h + 1 - MIN_Y] = SHORT_GRASS;
                } else if (d > 0.955 && !zoned) {
                    tall(col, h, Blocks.TALL_GRASS);
                } else if (d < 0.010) col[h + 1 - MIN_Y] = DANDELION;
                else if (d < 0.016) col[h + 1 - MIN_Y] = POPPY;
                else if (d < 0.020) col[h + 1 - MIN_Y] = CORNFLOWER;
                else if (d < 0.14) col[h + 1 - MIN_Y] = SHORT_GRASS;
            }
            case ELDA -> {
                if (placedTop == MYCELIUM) break;
                if (var > 0.56 && d < 0.22) col[h + 1 - MIN_Y] = placedTop == GRASS ? PETALS : AIR;
                else if (d < 0.03) col[h + 1 - MIN_Y] = ALLIUM;
                else if (d < 0.11) col[h + 1 - MIN_Y] = FERN;
                else if (d < 0.28) col[h + 1 - MIN_Y] = SHORT_GRASS;
            }
            case CALM -> {
                if (placedTop == GRASS) {
                    if (d < 0.3) col[h + 1 - MIN_Y] = SHORT_GRASS;
                } else if (d < 0.006 && mesa <= 0 && (placedTop == SAND || placedTop == RED_SAND)) col[h + 1 - MIN_Y] = DEAD_BUSH;
            }
            case NOCTE -> {
                if (placedTop != GRASS) break;
                if (d < 0.012) col[h + 1 - MIN_Y] = BLUE_ORCHID;
                else if (d < 0.16) col[h + 1 - MIN_Y] = SHORT_GRASS;
            }
            case ASHVEL -> {
                // 玄武岩の柱
                if (isle == 1 && cone < 40 && d < 0.012 && !onCraterPass(x, z)) {      // 火口への石段の上には立てない
                    int n = 2 + (int) (Noise.rand01(x, z, SEED + 33) * 6);
                    for (int i = 1; i <= n; i++) col[h + i - MIN_Y] = PILLAR;
                }
            }
            default -> {
            }
        }
    }

    /** 背の高い草花(2 ブロック)を地面の上に置く。 */
    private static void tall(BlockState[] col, int h, Block plant) {
        if (col[h + 2 - MIN_Y] != AIR) return;
        col[h + 1 - MIN_Y] = plant.defaultBlockState().setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER);
        col[h + 2 - MIN_Y] = plant.defaultBlockState().setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
    }

    /**
     * 岩の塔の高さ(その列に無ければ 0)。格子ごとに、確率 prob で 1 本。太さ 2〜4.5、高さ 7〜19、上へ行くほど細い。
     */
    private static int spire(int x, int z, int seed, int cell, double prob) {
        int cx = Math.floorDiv(x, cell), cz = Math.floorDiv(z, cell), best = 0;
        for (int gx = cx - 1; gx <= cx + 1; gx++) {
            for (int gz = cz - 1; gz <= cz + 1; gz++) {
                if (Noise.rand01(gx, gz, seed) >= prob) continue;
                double px = gx * cell + 6 + Noise.rand01(gx, gz, seed + 1) * (cell - 12), pz = gz * cell + 6 + Noise.rand01(gx, gz, seed + 2) * (cell - 12);
                double rad = 2 + Noise.rand01(gx, gz, seed + 3) * 2.5, d = Math.hypot(x + 0.5 - px, z + 0.5 - pz);
                if (d > rad) continue;
                double top = 7 + Noise.rand01(gx, gz, seed + 4) * 12;
                best = Math.max(best, (int) Math.round(top * (1 - 0.75 * (d / rad) * (d / rad))));
            }
        }
        return best;
    }

    /** 大都市の広場(半径 7 の石畳)と、真ん中の転移地点(ロードストーン)。描いたら true。 */
    private static boolean plaza(int x, int z, BlockState[] col) {
        for (WorldLayout.City city : WorldLayout.CITIES) {
            int dx = x - city.x(), dz = z - city.z();
            if (Math.abs(dx) > PLAZA_R || Math.abs(dz) > PLAZA_R || dx * dx + dz * dz > PLAZA_R * PLAZA_R + 2) continue;
            int g = city.y() - MIN_Y;
            col[g] = dx * dx + dz * dz >= (PLAZA_R - 1) * (PLAZA_R - 1) ? ANDESITE : STONE_BRICKS;
            for (int i = g + 1; i < g + 6; i++) col[i] = AIR;
            if (dx == 0 && dz == 0) col[g + 1] = LODESTONE;
            return true;
        }
        return false;
    }

    /** 大都市の広場の半径。 */
    public static final int PLAZA_R = 7;

    /** 木の種類(幹・葉・幹の高さの下限と幅・形。形は TreeShapes: 枝ぶりのある木。2026-11-27)。 */
    private record Tree(BlockState log, BlockState leaves, int min, int span, TreeShapes.Style style) {}

    private static final Tree OAK = new Tree(LOG, LEAVES, 4, 3, TreeShapes.Style.OAK), TALL_OAK = new Tree(LOG, LEAVES, 6, 4, TreeShapes.Style.TALL_OAK),
            DARK_OAK = new Tree(DARK_LOG, DARK_LEAVES, 6, 4, TreeShapes.Style.DARK_OAK), GIANT = new Tree(DARK_LOG, DARK_LEAVES, 12, 6, TreeShapes.Style.GIANT),
            GREAT_OAK = new Tree(LOG, LEAVES, 8, 4, TreeShapes.Style.GREAT_OAK), BLOSSOM = new Tree(LOG, leaves(Blocks.FLOWERING_AZALEA_LEAVES), 4, 3, TreeShapes.Style.BLOSSOM),
            BIRCH = new Tree(BIRCH_LOG, BIRCH_LEAVES, 5, 3, TreeShapes.Style.BIRCH), CHERRY = new Tree(CHERRY_LOG, CHERRY_LEAVES, 5, 3, TreeShapes.Style.CHERRY),
            SPRUCE = new Tree(SPRUCE_LOG, SPRUCE_LEAVES, 6, 4, TreeShapes.Style.SPRUCE), MANGROVE = new Tree(MANGROVE_LOG, MANGROVE_LEAVES, 5, 3, TreeShapes.Style.MANGROVE),
            DEAD = new Tree(DARK_LOG, SHROOMLIGHT, 4, 5, TreeShapes.Style.DEAD), RED_MUSHROOM = new Tree(STEM, RED_CAP, 5, 4, TreeShapes.Style.MUSHROOM),
            BROWN_MUSHROOM = new Tree(STEM, BROWN_CAP, 4, 3, TreeShapes.Style.MUSHROOM), PALM = new Tree(JUNGLE_LOG, JUNGLE_LEAVES, 5, 4, TreeShapes.Style.PALM);

    /** 丸太の向き(TreeShapes の値)の付いた幹の状態。軸の無いブロック(茸の柄)はそのまま。 */
    private static BlockState logAxis(BlockState log, byte v) {
        if (!log.hasProperty(net.minecraft.world.level.block.RotatedPillarBlock.AXIS)) return log;
        return log.setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,
                v == TreeShapes.LOG_X ? net.minecraft.core.Direction.Axis.X : v == TreeShapes.LOG_Z ? net.minecraft.core.Direction.Axis.Z : net.minecraft.core.Direction.Axis.Y);
    }

    /** 木: 格子ごとに1本まで。幹は格子の中のハッシュの位置。周りの格子の木の葉もこの列に描く。地域と土地柄で、種類と多さが違う。 */
    private static void trees(int x, int z, BlockState[] col) {
        int cx = Math.floorDiv(x, TREE_CELL), cz = Math.floorDiv(z, TREE_CELL);
        for (int gx = cx - 1; gx <= cx + 1; gx++) {
            for (int gz = cz - 1; gz <= cz + 1; gz++) {
                int tx = gx * TREE_CELL + 2 + Math.floorMod(Noise.hash(gx, gz, SEED + 41), TREE_CELL - 4);
                int tz = gz * TREE_CELL + 2 + Math.floorMod(Noise.hash(gx, gz, SEED + 43), TREE_CELL - 4);
                int dx = x - tx, dz = z - tz;
                if (Math.abs(dx) > TreeShapes.R || Math.abs(dz) > TreeShapes.R) continue;
                if (Math.abs(tx - VOLCANO_X) <= PASS_HALF + 4 && tz > VOLCANO_Z && tz - VOLCANO_Z < PATH_END + 4) continue;   // 火口への石段の上に木を生やさない
                Sample ts = sample(tx, tz);
                if (ts.h < SEA + 1 || ts.range > 30 || ts.river > 0.5 || (ts.island ? ts.h < SEA + 2 : ts.coast < BEACH + 2)) continue;
                int base = ts.h;
                double density;
                Tree kind;
                int pick = Math.floorMod(Noise.hash(gx, gz, SEED + 49), 10);
                switch (ts.cover == Continent.Region.ASHVEL && ts.isle == 0 ? ts.shore : ts.cover) {
                    case RIEFE -> {
                        // 狩場は P1 の多さ。それ以外は、白樺の林(土地柄)とまばらな樫
                        double zoned = WorldLayout.zoneAt(tx, tz) != null ? WorldLayout.treeDensity(tx, tz) : -1;
                        boolean grove = zoned < 0 && ts.var < 0.43 && ts.knoll <= 9, copse = zoned < 0 && !grove && ts.var2 > 0.60;
                        density = ts.island ? 0.25 : zoned >= 0 ? zoned : grove ? 0.3 : copse ? 0.38 : ts.knoll > 12 ? 0.02 : 0.045;
                        // 白樺の林、雑木林(背の高い樫と樫)、丘の上の一本の大樫、草原に花の咲く木
                        kind = zoned >= 0 ? OAK : grove ? (pick < 7 ? BIRCH : OAK) : copse ? (pick < 5 ? TALL_OAK : pick < 9 ? OAK : BIRCH)
                                : ts.knoll > 12 ? GREAT_OAK : pick < 3 ? BLOSSOM : OAK;
                    }
                    case ELDA -> {
                        if (ts.var2 > 0.70) {
                            density = 0.5;
                            kind = pick < 6 ? RED_MUSHROOM : BROWN_MUSHROOM;
                        } else if (ts.var > 0.56) {
                            density = 0.6;
                            kind = pick < 8 ? CHERRY : BIRCH;
                        } else if (ts.var < 0.44) {
                            density = 0.62;
                            kind = pick < 3 ? GIANT : DARK_OAK;
                        } else {
                            density = 0.45;
                            kind = pick < 5 ? TALL_OAK : pick < 8 ? BIRCH : DARK_OAK;
                        }
                        // 狩場の中は木を減らす(戦える広さ。P4)
                        WorldLayout.Zone zn = WorldLayout.zoneAt(tx, tz);
                        if (zn != null) density = Math.min(density, zn.trees());
                    }
                    case CALM -> {
                        density = ts.island ? 0.3 : ts.oasis && base <= SEA + 4 ? 0.55 : 0;
                        kind = PALM;
                    }
                    case GLACIE -> {
                        density = ts.island || base >= 118 ? 0 : 0.16;
                        kind = SPRUCE;
                    }
                    case NOCTE -> {
                        if (ts.var > 0.6) {
                            density = 0.3;
                            kind = DEAD;
                        } else if (ts.var < 0.36) {
                            density = 0.06;
                            kind = OAK;
                        } else {
                            density = 0.2;
                            kind = MANGROVE;
                        }
                    }
                    default -> {
                        density = ts.isle == 1 && ts.cone < 12 ? 0.05 : 0;
                        kind = DEAD;
                    }
                }
                if (Noise.rand01(gx, gz, SEED + 45) >= density || WorldLayout.clearOfTrees(tx, tz) || FortLayout.at(tx, tz) != null) continue;
                int th = kind.min() + Math.floorMod(Noise.hash(gx, gz, SEED + 47), kind.span());
                // 枝ぶりのある形(幹・根の張り・枝・枝先の葉の塊。TreeShapes。2026-11-27「木をリアルな造形に」)
                byte[] g = TreeShapes.get(kind.style(), Noise.hash(gx, gz, SEED + 51), th);
                if (base + 1 + TreeShapes.H >= MIN_Y + HEIGHT) continue;
                // 枯れ木: 3 本に 1 本、てっぺんに灯り(沼の鬼火)
                boolean light = pick < 3 && ts.cover == Continent.Region.NOCTE;
                for (int ly = 0; ly < TreeShapes.H; ly++) {
                    byte v = TreeShapes.at(g, dx, ly, dz);
                    if (v == TreeShapes.NONE || v == TreeShapes.LIGHT && !light) continue;
                    int y = base + 1 + ly;
                    BlockState at = col[y - MIN_Y];
                    boolean open = at == AIR || at == SHORT_GRASS || at == FERN || at == PETALS;
                    if (v == TreeShapes.LEAF) {
                        if (open) col[y - MIN_Y] = kind.leaves();
                    } else if (v == TreeShapes.LIGHT) {
                        if (open) col[y - MIN_Y] = kind.leaves();
                    } else if (open || at == kind.leaves() || dx == 0 && dz == 0 && ly > 0) {
                        col[y - MIN_Y] = logAxis(kind.log(), v);
                    }
                }
            }
        }
    }

    // ---- 歩けるか

    /** 体が通れるブロックか(空気・草花・扉)。水は通れない扱い(道の判定では避ける)。 */
    public static boolean passable(BlockState s) {
        // 扉は開けて通れる
        return s.isAir() || (!s.blocksMotion() && s.getFluidState().isEmpty()) || s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock;
    }

    /** 海を渡る橋の 1 列(WorldLayout.roadAt で、縁と柱の並びを決める)。岸の浅瀬(railed = false)は手すりと柱なしで、横の浜から上がれる。 */
    private static void seaBridge(int x, int z, int h, BlockState[] col, boolean railed) {
        double[] r = WorldLayout.roadAt(x, z);
        if (r == null) return;
        int deck = SEA + 1 - MIN_Y;
        boolean edge = r[0] > r[1] - 1, post = railed && Math.floorMod((int) Math.round(r[2]), BRIDGE_POST) == 0;
        for (int y = deck + 1; y < Math.min(col.length, deck + 6); y++) col[y] = AIR;
        col[deck] = edge ? BRIDGE_CURB : BRIDGE_DECK;
        if (edge && railed) {
            col[deck + 1] = post ? BRIDGE_PILLAR_TOP : BRIDGE_RAIL;
            if (post && Math.floorMod((int) Math.round(r[2]), BRIDGE_POST * 2) == 0) col[deck + 2] = BRIDGE_LAMP;
        }
        if (post) {
            // 柱(縁)は海底から、床の下の梁(真ん中)は 1 段
            if (edge) for (int y = h + 1 - MIN_Y; y < deck; y++) col[y] = Noise.rand01(x * 7 + y, z, SEED + 461) < 0.3 ? BRIDGE_MOSSY : BRIDGE_STONE;
            else col[deck - 1] = BRIDGE_BEAM;
        }
    }

    /** 海の橋の柱の間隔と材。 */
    public static final int BRIDGE_POST = 6;
    private static final BlockState BRIDGE_DECK = of(Blocks.SPRUCE_PLANKS), BRIDGE_CURB = of(Blocks.STRIPPED_SPRUCE_LOG), BRIDGE_RAIL = of(Blocks.SPRUCE_FENCE),
            BRIDGE_PILLAR_TOP = of(Blocks.STONE_BRICK_WALL), BRIDGE_LAMP = of(Blocks.LANTERN), BRIDGE_STONE = of(Blocks.STONE_BRICKS),
            BRIDGE_MOSSY = of(Blocks.MOSSY_STONE_BRICKS), BRIDGE_BEAM = of(Blocks.STRIPPED_SPRUCE_LOG);

    /** 立てる床か。 */
    public static boolean solid(BlockState s) {
        return s.blocksMotion() && !s.is(Blocks.BARRIER);
    }

    /** (x, y, z) に立てるか: 足と頭が通れて、下が床。 */
    public static boolean open(int x, int y, int z) {
        if (!inside(x, z)) return false;
        BlockState[] col = column(x, z);
        int i = y - MIN_Y;
        if (i < 1 || i + 1 >= HEIGHT) return false;
        return passable(col[i]) && passable(col[i + 1]) && solid(col[i - 1]);
    }

    /** 列の一番低い立てる高さ(海面より上。門や梁の下をくぐる道の高さ)。立てる所が無ければ -1。 */
    public static int walkY(int x, int z) {
        if (!inside(x, z)) return -1;
        BlockState[] col = column(x, z);
        for (int i = SEA - MIN_Y; i + 1 < HEIGHT; i++) {
            if (passable(col[i]) && passable(col[i + 1]) && solid(col[i - 1])) return i + MIN_Y;
        }
        return -1;
    }

    /** 列の立てる高さ(上から見て最初の床の上)。最初に当たるのが水・壁なら -1。 */
    public static int standY(int x, int z) {
        if (!inside(x, z)) return -1;
        BlockState[] col = column(x, z);
        for (int i = HEIGHT - 2; i >= 1; i--) {
            BlockState below = col[i - 1];
            if (passable(below)) continue;
            if (!solid(below)) return -1;
            return passable(col[i]) && passable(col[i + 1]) ? i + MIN_Y : -1;
        }
        return -1;
    }
}
