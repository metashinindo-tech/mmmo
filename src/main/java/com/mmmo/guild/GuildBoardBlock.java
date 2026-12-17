package com.mmmo.guild;

import com.mmmo.Mmmo;
import com.mmmo.mount.StableDecorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * ギルドの掲示板(依頼者の指示 2026-12-08「ギルドボードも作成して」。決定: ギルドの壁の掲示板を右クリックで依頼を開く)。
 * 壁に掛ける板(厚さ 2/16)。FACING = 板の表の向き(客の側)。SHEET = 貼り紙の絵の違い 0〜3。形と絵は tools/gen_guild_board.py。壊せない。町の地形が置く。
 * 押すとその場所の地域の掲示板を開く(boardAt)。
 */
public class GuildBoardBlock extends StableDecorBlock {

    public static final IntegerProperty SHEET = IntegerProperty.create("sheet", 0, 3);

    public GuildBoardBlock(Properties props) {
        super(props, 0, 0, 14, 16, 16, 16);
        registerDefaultState(defaultBlockState().setValue(SHEET, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, SHEET);
    }

    /** その場所の掲示板(地域の名前が掲示板の名前で始まる物)。無ければ null。 */
    public static String boardAt(BlockPos pos) {
        com.mmmo.world.Continent.Region region = com.mmmo.world.Continent.regionAt(pos.getX() + 0.5, pos.getZ() + 0.5);
        if (region == null) return null;
        for (var id : Guild.LOADER.all().keySet())
            if (id.getNamespace().equals(Mmmo.MOD_ID) && region.id.startsWith(id.getPath())) return id.getPath();
        return null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide || !(player instanceof ServerPlayer sp)) return InteractionResult.sidedSuccess(level.isClientSide);
        String board = boardAt(pos);
        if (board == null || !Guild.open(sp, board)) {
            sp.displayClientMessage(Component.translatable("mmmo.guild.board_none"), true);
            return InteractionResult.CONSUME;
        }
        level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8F, 1.0F);
        return InteractionResult.CONSUME;
    }
}
