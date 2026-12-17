package com.mmmo.world;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** ダンジョンの一覧(P1 の古の風穴、エルダの泉の底の根の洞・森に呑まれた神殿、リーフェのゴブリンの地下砦、ノクトの死者の都・人形師の館、グラシエの氷の砦・坑の町の奥の廃坑)。足す時はここへ(定義は DungeonDef、間取りは Layout)。 */
public final class Dungeons {

    /** 古の風穴(リーフェ平原)。封印は鉄格子、帰りは町の広場。 */
    public static final DungeonSite GALE_CAVE = new DungeonSite() {
        @Override
        public String id() {
            return DungeonDef.GALE_CAVE.getPath();
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.galeCave();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return DungeonLayout.PLAN;
        }

        @Override
        public int floorY() {
            return DungeonLayout.FLOOR_Y;
        }

        @Override
        public int corridorAir() {
            return DungeonLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.IRON_BARS.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return DungeonLayout.under(x, z) && y < WorldLayout.DUNGEON.y() - 2;
        }

        @Override
        public BlockPos entranceTop() {
            int x = WorldLayout.DUNGEON.x(), z = WorldLayout.DUNGEON.z() + 3;
            int y = WorldShape.standY(x, z);
            return new BlockPos(x, y < 0 ? WorldLayout.DUNGEON.y() + 1 : y, z);
        }

        @Override
        public BlockPos returnPos() {
            return WorldLayout.spawn();
        }
    };

    /** 泉の底の根の洞(エルダ大森林)。封印は根の格子、帰りは廃村シズクの野営(転移地点の南隣)。 */
    public static final DungeonSite ROOT_HOLLOW = new DungeonSite() {
        @Override
        public String id() {
            return RootHollowLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.rootHollow();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return RootHollowLayout.PLAN;
        }

        @Override
        public int floorY() {
            return RootHollowLayout.FLOOR_Y;
        }

        @Override
        public int corridorAir() {
            return RootHollowLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.MANGROVE_ROOTS.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return RootHollowLayout.under(x, z) && y < RootHollowLayout.INSIDE_Y;
        }

        @Override
        public BlockPos entranceTop() {
            return new BlockPos(RootHollowLayout.SHAFT_X, RootHollowLayout.MOUTH_Y + 1, RootHollowLayout.FACE_Z + 2);
        }

        @Override
        public BlockPos returnPos() {
            return new BlockPos(ShizukuLayout.CX + ShizukuLayout.LODE_U, ShizukuLayout.G + 1, ShizukuLayout.CZ + ShizukuLayout.LODE_V + 1);
        }
    };

    /** 森に呑まれた神殿(エルダ大森林の 2 つ目)。封印は苔むした石の壁、帰りは前庭。 */
    public static final DungeonSite OVERGROWN_TEMPLE = new DungeonSite() {
        @Override
        public String id() {
            return TempleLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.overgrownTemple();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return TempleLayout.PLAN;
        }

        @Override
        public int floorY() {
            return TempleLayout.floorY();
        }

        @Override
        public int corridorAir() {
            return TempleLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return TempleLayout.inside(x, y, z);
        }

        @Override
        public BlockPos entranceTop() {
            int[] e = TempleLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }

        @Override
        public BlockPos returnPos() {
            int[] e = TempleLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }
    };

    public static final DungeonSite WISH_SHRINE = new DungeonSite() {
        @Override
        public String id() {
            return WishShrineLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.wishShrine();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return WishShrineLayout.PLAN;
        }

        @Override
        public int floorY() {
            return WishShrineLayout.FLOOR;
        }

        @Override
        public int corridorAir() {
            return WishShrineLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.CHISELED_RED_SANDSTONE.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return WishShrineLayout.inside(x, y, z);
        }

        @Override
        public BlockPos entranceTop() {
            int[] e = WishShrineLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }

        @Override
        public BlockPos returnPos() {
            int[] e = WishShrineLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }
    };

    public static final DungeonSite BANDIT_FORT = new DungeonSite() {
        @Override
        public String id() {
            return BanditFortLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.banditFort();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return BanditFortLayout.PLAN;
        }

        @Override
        public int floorY() {
            return BanditFortLayout.floorY();
        }

        @Override
        public int corridorAir() {
            return BanditFortLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.SPRUCE_PLANKS.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return BanditFortLayout.inside(x, y, z);
        }

        @Override
        public BlockPos entranceTop() {
            int[] e = BanditFortLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }

        @Override
        public BlockPos returnPos() {
            int[] e = BanditFortLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }
    };

    /** ゴブリンの地下砦(リーフェの 2 つ目)。封印は丸太の柵、帰りは門の前の広場。 */
    public static final DungeonSite GOBLIN_FORT = new DungeonSite() {
        @Override
        public String id() {
            return GoblinFortLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.goblinFort();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return GoblinFortLayout.PLAN;
        }

        @Override
        public int floorY() {
            return GoblinFortLayout.floorY();
        }

        @Override
        public int corridorAir() {
            return GoblinFortLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.DARK_OAK_FENCE.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return GoblinFortLayout.inside(x, y, z);
        }

        @Override
        public BlockPos entranceTop() {
            int[] e = GoblinFortLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }

        @Override
        public BlockPos returnPos() {
            int[] e = GoblinFortLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }
    };

    /** 死者の都(ノクト湿地の 1 つ目)。封印は凝灰岩のレンガ、帰りは門の前。 */
    public static final DungeonSite DEAD_CITY = new DungeonSite() {
        @Override
        public String id() {
            return DeadCityLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.deadCity();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return DeadCityLayout.PLAN;
        }

        @Override
        public int floorY() {
            return DeadCityLayout.floorY();
        }

        @Override
        public int corridorAir() {
            return DeadCityLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.TUFF_BRICKS.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return DeadCityLayout.inside(x, y, z);
        }

        @Override
        public BlockPos entranceTop() {
            int[] e = DeadCityLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }

        @Override
        public BlockPos returnPos() {
            int[] e = DeadCityLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }
    };

    /** 人形師の館(ノクト湿地の 2 つ目)。封印は深層岩のレンガ、帰りは門の前。 */
    public static final DungeonSite PUPPET_MANOR = new DungeonSite() {
        @Override
        public String id() {
            return PuppetManorLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.puppetManor();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return PuppetManorLayout.PLAN;
        }

        @Override
        public int floorY() {
            return PuppetManorLayout.floorY();
        }

        @Override
        public int corridorAir() {
            return PuppetManorLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return PuppetManorLayout.inside(x, y, z);
        }

        @Override
        public BlockPos entranceTop() {
            int[] e = PuppetManorLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }

        @Override
        public BlockPos returnPos() {
            int[] e = PuppetManorLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }
    };

    /** 氷の砦(グラシエ山脈の 1 つ目)。封印は固めた氷、帰りは前庭。 */
    public static final DungeonSite ICE_FORTRESS = new DungeonSite() {
        @Override
        public String id() {
            return FortressLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.iceFortress();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return FortressLayout.PLAN;
        }

        @Override
        public int floorY() {
            return FortressLayout.F;
        }

        @Override
        public int corridorAir() {
            return FortressLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.PACKED_ICE.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return FortressLayout.inside(x, y, z);
        }

        @Override
        public BlockPos entranceTop() {
            int[] e = FortressLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }

        @Override
        public BlockPos returnPos() {
            int[] e = FortressLayout.entrance();
            return new BlockPos(e[0], e[1], e[2]);
        }
    };

    /** 坑の町の奥の廃坑(グラシエ山脈の 2 つ目)。封印は板で塞いだ坑道、帰りは町の 4 段目の坑口の前。 */
    public static final DungeonSite OLD_MINE = new DungeonSite() {
        @Override
        public String id() {
            return OldMineLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.oldMine();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return OldMineLayout.PLAN;
        }

        @Override
        public int floorY() {
            return OldMineLayout.FLOOR_Y;
        }

        @Override
        public int corridorAir() {
            return OldMineLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.SPRUCE_PLANKS.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return OldMineLayout.under(x, z) && y < OldMineLayout.INSIDE_Y;
        }

        @Override
        public BlockPos entranceTop() {
            return new BlockPos(OldMineLayout.SHAFT_X, OldMineLayout.MOUTH_Y + 1, BergholmLayout.CZ + BergholmLayout.CLIFF_V - 3);
        }

        @Override
        public BlockPos returnPos() {
            return new BlockPos(OldMineLayout.SHAFT_X, OldMineLayout.MOUTH_Y + 1, BergholmLayout.CZ + BergholmLayout.CLIFF_V - 3);
        }
    };

    /** カルムの倒れかけた巨像(上へ登るダンジョンの 1 つ目。部屋が上下に重なる)。封印は赤い砂岩、帰りは南の柱廊の前。 */
    public static final DungeonSite COLOSSUS = new DungeonSite() {
        @Override
        public String id() {
            return ColossusLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.colossus();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return ColossusLayout.plan();
        }

        @Override
        public int floorY() {
            return ColossusLayout.G;
        }

        @Override
        public int corridorAir() {
            return ColossusLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.CUT_RED_SANDSTONE.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return ColossusLayout.inside(x, y, z);
        }

        @Override
        public BlockPos entranceTop() {
            return ColossusLayout.entrance();
        }

        @Override
        public int[] descent() {
            return new int[] {Architecture.DESCENT_DEG, Architecture.DESCENT_LEDGE, Architecture.DESCENT_OUT};
        }

        @Override
        public BlockPos returnPos() {
            return ColossusLayout.entrance();
        }

        @Override
        public int roomFloor(String room) {
            return ColossusLayout.roomFloor(room);
        }

        @Override
        public int corridorFloor(String corridor) {
            return ColossusLayout.doorFloor(corridor);
        }

        @Override
        public boolean levels() {
            return true;
        }
    };

    /** グラシエの凍った大滝(上へ登るダンジョンの 2 つ目。部屋が上下に重なる)。封印は固い氷、帰りは凍った滝壺の東の敷石。 */
    public static final DungeonSite FROZEN_FALLS = new DungeonSite() {
        @Override
        public String id() {
            return WaterfallLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.frozenFalls();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return WaterfallLayout.plan();
        }

        @Override
        public int floorY() {
            return WaterfallLayout.G();
        }

        @Override
        public int corridorAir() {
            return WaterfallLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.PACKED_ICE.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return WaterfallLayout.inside(x, y, z);
        }

        @Override
        public BlockPos entranceTop() {
            return WaterfallLayout.entrance();
        }

        @Override
        public int[] descent() {
            return new int[] {WaterfallShape.DESCENT_DEG, WaterfallShape.DESCENT_LEDGE, WaterfallShape.DESCENT_OUT};
        }

        @Override
        public BlockPos returnPos() {
            return WaterfallLayout.entrance();
        }

        @Override
        public int roomFloor(String room) {
            return WaterfallLayout.roomFloor(room);
        }

        @Override
        public int corridorFloor(String corridor) {
            return WaterfallLayout.doorFloor(corridor);
        }

        @Override
        public boolean levels() {
            return true;
        }
    };

    /** ノクトの立ち上がった巨獣の骸(上へ登るダンジョンの 3 つ目。部屋が上下に重なる)。封印は泥煉瓦、帰りは沼の上の板の道。 */
    public static final DungeonSite BEAST_BONES = new DungeonSite() {
        @Override
        public String id() {
            return BonesLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.beastBones();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return BonesLayout.plan();
        }

        @Override
        public int floorY() {
            return BonesLayout.G();
        }

        @Override
        public int corridorAir() {
            return BonesLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.MUD_BRICKS.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return BonesLayout.inside(x, y, z);
        }

        @Override
        public BlockPos entranceTop() {
            return BonesLayout.entrance();
        }

        @Override
        public int[] descent() {
            return new int[] {BonesShape.DESCENT_DEG, BonesShape.DESCENT_LEDGE, BonesShape.DESCENT_OUT};
        }

        @Override
        public BlockPos returnPos() {
            return BonesLayout.entrance();
        }

        @Override
        public int roomFloor(String room) {
            return BonesLayout.roomFloor(room);
        }

        @Override
        public int corridorFloor(String corridor) {
            return BonesLayout.doorFloor(corridor);
        }

        @Override
        public boolean levels() {
            return true;
        }
    };

    /** エルダの千年樹の洞(上へ登るダンジョンの 4 つ目。部屋が上下に重なる)。封印は濃い木の板、帰りは根の門の先の飛び石。 */
    public static final DungeonSite ELDER_HOLLOW = new DungeonSite() {
        @Override
        public String id() {
            return TreeLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.elderHollow();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return TreeLayout.plan();
        }

        @Override
        public int floorY() {
            return TreeLayout.G();
        }

        @Override
        public int corridorAir() {
            return TreeLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.DARK_OAK_PLANKS.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return TreeLayout.inside(x, y, z);
        }

        @Override
        public BlockPos entranceTop() {
            return TreeLayout.entrance();
        }

        @Override
        public int[] descent() {
            return new int[] {TreeShape.DESCENT_DEG, TreeShape.DESCENT_LEDGE, TreeShape.DESCENT_OUT};
        }

        @Override
        public BlockPos returnPos() {
            return TreeLayout.entrance();
        }

        @Override
        public int roomFloor(String room) {
            return TreeLayout.roomFloor(room);
        }

        @Override
        public int corridorFloor(String corridor) {
            return TreeLayout.doorFloor(corridor);
        }

        @Override
        public boolean levels() {
            return true;
        }
    };

    /** 灰都の浮き島の連なり(上へ登るダンジョンの 5 つ目。部屋が上下に重なる)。封印は黒石の煉瓦、帰りは土手道の岸の端。 */
    public static final DungeonSite SKY_ISLES = new DungeonSite() {
        @Override
        public String id() {
            return AshLayout.ID;
        }

        @Override
        public DungeonDef def() {
            return DungeonDef.skyIsles();
        }

        @Override
        public DungeonLayout.Plan plan() {
            return AshLayout.plan();
        }

        @Override
        public int floorY() {
            return AshLayout.G();
        }

        @Override
        public int corridorAir() {
            return AshLayout.CORRIDOR_AIR;
        }

        @Override
        public BlockState seal() {
            return Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        }

        @Override
        public boolean inside(int x, double y, int z) {
            return AshLayout.inside(x, y, z);
        }

        @Override
        public BlockPos entranceTop() {
            return AshLayout.entrance();
        }

        @Override
        public int[] descent() {
            return new int[] {AshShape.DESCENT_DEG, AshShape.DESCENT_LEDGE, AshShape.DESCENT_OUT};
        }

        @Override
        public BlockPos returnPos() {
            return AshLayout.entrance();
        }

        @Override
        public int roomFloor(String room) {
            return AshLayout.roomFloor(room);
        }

        @Override
        public int corridorFloor(String corridor) {
            return AshLayout.doorFloor(corridor);
        }

        @Override
        public boolean levels() {
            return true;
        }
    };

    public static final List<DungeonSite> ALL = List.of(GALE_CAVE, ROOT_HOLLOW, OVERGROWN_TEMPLE, WISH_SHRINE, BANDIT_FORT, GOBLIN_FORT, DEAD_CITY, PUPPET_MANOR, ICE_FORTRESS, OLD_MINE,
            COLOSSUS, FROZEN_FALLS, BEAST_BONES, ELDER_HOLLOW, SKY_ISLES);

    private Dungeons() {}

    @Nullable
    public static DungeonSite byId(String id) {
        for (DungeonSite s : ALL) if (s.id().equals(id)) return s;
        return null;
    }
}
