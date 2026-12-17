package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.guild.GuildBoardBlock;
import com.mmmo.world.Stamps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ギルドの掲示板のブロックと、最初の町の施設の内装(依頼者の指示 2026-12-08)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GuildBoardBlockGameTests {

    /** 最初の町のギルドの掲示板はリーフェの掲示板。押すと開く(押した人の開いた掲示板が残る)。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void boardOpensRegionBoard(GameTestHelper helper) {
        int cx = com.mmmo.world.WorldLayout.TOWN.x(), cz = com.mmmo.world.WorldLayout.TOWN.z();
        T.check("riefe".equals(GuildBoardBlock.boardAt(new BlockPos(cx + 9, 71, cz - 32))), "最初の町のギルドの掲示板がリーフェでない: "
                + GuildBoardBlock.boardAt(new BlockPos(cx + 9, 71, cz - 32)));
        BlockPos rel = new BlockPos(1, 2, 1);
        helper.setBlock(rel, ModBlocks.GUILD_BOARD.get().facing(Direction.NORTH));
        BlockPos at = helper.absolutePos(rel);
        ServerPlayer p = T.fakePlayer(helper, "guild_board");
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() - 1.5);
        BlockState s = helper.getLevel().getBlockState(at);
        InteractionResult r = s.useWithoutItem(helper.getLevel(), p, new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false));
        T.check(r == InteractionResult.CONSUME, "掲示板を押しても受け付けない: " + r);
        helper.succeed();
    }

    /** 町のギルドの型: 掲示板があり(最初の町は 16 枚、他は 4 枚以上)、どれも背に壁があり、前(押す側)が空いている(2026-12-08「他の地域にも作ろう」)。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void guildStampHasBoards(GameTestHelper helper) {
        for (String id : java.util.List.of("town1_guild", "calmard_guild", "hanamiya_guild", "milfen_m_guild", "milha_guild", "silvara_guild", "torva_guild",
                "wadia_guild", "zahra_guild")) {
            int n = boards(id);
            T.check(id.equals("town1_guild") ? n == 16 : n >= 4, id + " の掲示板の数: " + n);
        }
        helper.succeed();
    }

    private static int boards(String id) {
        Stamps.Stamp st = Stamps.get(id);
        T.check(st != null, "型が無い: " + id);
        int n = 0;
        for (int y = st.oy(); y < st.oy() + st.h(); y++)
            for (int z = st.oz(); z < st.oz() + st.d(); z++)
                for (int x = st.ox(); x < st.ox() + st.w(); x++) {
                    BlockState b = st.at(x, y, z);
                    if (b == null || !b.is(ModBlocks.GUILD_BOARD.get())) continue;
                    n++;
                    Direction f = b.getValue(GuildBoardBlock.FACING);
                    BlockState back = st.at(x - f.getStepX(), y, z - f.getStepZ());
                    BlockState front = st.at(x + f.getStepX(), y, z + f.getStepZ());
                    T.check(back != null && !back.isAir(), id + ": 掲示板の背に壁が無い: " + x + "," + y + "," + z);
                    T.check(front == null || front.isAir() || !front.canOcclude(), id + ": 掲示板の前が塞がる: " + x + "," + y + "," + z + " " + front);
                }
        return n;
    }

    /** 雪原・湿地・灰都の町(Java が描く)のギルドの部屋: 奥の壁に掲示板 2 段、表は扉の側。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void townDetailGuildBoards(GameTestHelper helper) {
        int found = 0;
        for (int door = 0; door < 4; door++) {
            for (int u = 0; u <= 10; u++)
                for (int v = 0; v <= 10; v++) {
                    BlockState[] col = new BlockState[8];
                    java.util.Arrays.fill(col, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                    com.mmmo.world.TownDetail.furnish(0, 0, 10, 10, door, com.mmmo.world.TownDetail.Role.GUILD, 7, u, v, col, 0);
                    for (int y = 2; y <= 3; y++) {
                        if (!col[y].is(ModBlocks.GUILD_BOARD.get())) continue;
                        found++;
                        Direction f = col[y].getValue(GuildBoardBlock.FACING);
                        Direction toDoor = switch (door) { case 0 -> Direction.NORTH; case 1 -> Direction.EAST; case 2 -> Direction.SOUTH; default -> Direction.WEST; };
                        T.check(f == toDoor, "掲示板の表が扉の側でない: door " + door + " " + f);
                    }
                }
        }
        T.check(found > 0, "Java の町のギルドに掲示板が無い");
        helper.succeed();
    }
}
