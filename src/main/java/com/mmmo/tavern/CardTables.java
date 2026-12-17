package com.mmmo.tavern;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.world.ModDimensions;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 酒場のカードの卓(依頼者の決定 2026-11-14: 宿屋の 1 階を酒場にして置く。ブロックの上で遊ぶ)。
 * 卓は横 COLS × 奥 ROWS のブロック(CardTableBlock の PART)。FACING = 先手の側から後手の側への向き、横の向き = FACING の反時計回り。
 * 置くのは町の地形(TownLayout.overlay・SilvaraLayout)。周りに敷物を敷き、家具が卓の周りを塞がないようにする。
 * 相手の NPC(CardDealerEntity)は後手の側の端に立ち、見張りがいなければ置き直す。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class CardTables {

    public static final int COLS = 3, ROWS = 2, KEEP_EVERY = 100;
    public static final RpgJsonLoader<CardTableDef> LOADER = new RpgJsonLoader<>("card_tables", CardTableDef.CODEC, Map.of());

    /** 卓の場所(先手の左手前のブロック = PART 0)。 */
    public record Table(String id, int x, int y, int z, Direction facing) {
        public BlockPos pos() {
            return new BlockPos(x, y, z);
        }
    }

    /**
     * 卓の全部。リーフェの宿(最初の町の型の一覧の card。宿の型の中では南向き)と、シルヴァラの宿((u, v) = (−14, −18)、東向き)。
     * 町の地形を変えたら座標も合わせる(GameTest cardTablesStand)。
     */
    public static final List<Table> ALL = List.of(riefe(), new Table("silvara", -1464, 74, -1018, Direction.EAST));

    /** リーフェの宿の卓(最初の町の型の一覧 world/Town1 の宿の card。作り直し 2026-11-18)。 */
    private static Table riefe() {
        com.mmmo.world.Town1.B inn = com.mmmo.world.Town1.byId("inn");
        int[] c = inn == null || inn.card() == null ? new int[] {0, 0} : inn.card();
        return new Table("riefe", com.mmmo.world.Town1.CX + c[0], com.mmmo.world.Town1.G + 1, com.mmmo.world.Town1.CZ + c[1],
                inn == null ? Direction.SOUTH : com.mmmo.world.TownLayout.cardFacing(inn));
    }

    private CardTables() {}

    @Nullable
    public static Table byId(String id) {
        for (Table t : ALL) if (t.id().equals(id)) return t;
        return null;
    }

    /** 卓の (列, 行) のブロックの場所。 */
    public static BlockPos cell(Table t, int col, int row) {
        Direction c = t.facing().getCounterClockWise();
        return t.pos().relative(c, col).relative(t.facing(), row);
    }

    /** 地形の列の卓と敷物(施設の座標 (a, b) で、卓の始まり (a0, b0)・向き facing。違えば null)。 */
    @Nullable
    public static BlockState layout(int a, int b, int a0, int b0, Direction facing) {
        Direction c = facing.getCounterClockWise();
        // (a, b) を卓の (列, 行) へ
        int da = a - a0, db = b - b0;
        int col = da * c.getStepX() + db * c.getStepZ(), row = da * facing.getStepX() + db * facing.getStepZ();
        if (col >= 0 && col < COLS && row >= 0 && row < ROWS)
            return ModBlocks.CARD_TABLE.get().defaultBlockState().setValue(CardTableBlock.FACING, facing).setValue(CardTableBlock.PART, col + row * COLS);
        // 敷物: 横は 1、席の側は 2(座る人の後ろの通り道を家具が塞がない)
        if (col >= -1 && col <= COLS && row >= -2 && row <= ROWS + 1) return Blocks.RED_CARPET.defaultBlockState();
        return null;
    }

    /** 地形の作り直しで置き換えてよいブロック(WorldShape.PALETTE)。 */
    public static List<Block> blocks() {
        return List.of(Blocks.RED_CARPET);
    }

    // ---- 見張り(ブロックエンティティと相手の NPC)

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ModDimensions.isWorld(level) || level.getGameTime() % KEEP_EVERY != 0) return;
        keep(level);
    }

    /** 読み込まれている卓に、ブロックエンティティと相手の NPC を置く。 */
    public static void keep(ServerLevel level) {
        for (Table t : ALL) {
            BlockPos p = t.pos();
            if (!level.hasChunkAt(p) || !(level.getBlockState(p).getBlock() instanceof CardTableBlock)) continue;
            // 地形の生成で置いた卓は、ブロックエンティティがまだ無いことがある
            if (level.getBlockEntity(p) == null) level.getChunkAt(p).getBlockEntity(p, LevelChunk.EntityCreationType.IMMEDIATE);
            if (level.getBlockEntity(p) instanceof CardTableEntity be && be.tableId().isEmpty()) be.setTable(t.id());
            CardTableDef def = LOADER.get(Mmmo.id(t.id()));
            if (def == null) continue;
            BlockPos spot = dealerSpot(t);
            List<CardDealerEntity> here = level.getEntitiesOfClass(CardDealerEntity.class, new AABB(spot).inflate(4), e -> e.table().equals(t.id()));
            for (int i = 1; i < here.size(); i++) here.get(i).discard();
            if (!here.isEmpty()) continue;
            CardDealerEntity d = CardDealerEntity.create(level, t.id(), def.skin());
            d.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, t.facing().getOpposite().toYRot(), 0F);
            d.setYHeadRot(t.facing().getOpposite().toYRot());
            d.setYBodyRot(t.facing().getOpposite().toYRot());
            level.addFreshEntity(d);
        }
    }

    /** 抜ける人の札を返す(抜けた後だと手元へ返せず、卓の上に落ちるため)。 */
    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer p)) return;
        for (Table t : ALL) {
            if (p.serverLevel().hasChunkAt(t.pos()) && p.serverLevel().getBlockEntity(t.pos()) instanceof CardTableEntity be) be.onLogout(p);
        }
    }

    /** 相手の NPC の立つ所(後手の側の、横の端)。 */
    public static BlockPos dealerSpot(Table t) {
        return cell(t, COLS - 1, ROWS);
    }
}
