package com.mmmo.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * ダンジョン 1 か所の、進行(DungeonRun)が要る物。間取りは各ダンジョンの Layout(純関数)、波と報酬は DungeonDef(JSON)。
 * 一覧は Dungeons。
 */
public interface DungeonSite {

    /** 記録と文の鍵(rpg/dungeons/<id>.json、dungeon.mmmo.<id>、reward.mmmo.<id>.<武器>)。 */
    String id();

    DungeonDef def();

    DungeonLayout.Plan plan();

    /** 床のブロックの高さと、通路の空き(封印の高さ)。 */
    int floorY();

    int corridorAir();

    /** 封印のブロック。 */
    BlockState seal();

    /** ダンジョンの中か(入口より下)。 */
    boolean inside(int x, double y, int z);

    /** 入口の外(待ち時間の中の人を戻す所)。 */
    BlockPos entranceTop();

    /** 報酬の後に帰る所。 */
    BlockPos returnPos();

    /** 部屋の床の高さ(階のあるダンジョンは部屋ごと。既定は floorY)。 */
    default int roomFloor(String room) {
        return floorY();
    }

    /** 通路の床の高さ(封印の高さ。既定は floorY)。 */
    default int corridorFloor(String corridor) {
        return floorY();
    }

    /** 部屋が上下に重なる(部屋に入ったかを高さでも見る)。 */
    default boolean levels() {
        return false;
    }

    /**
     * 上へ登るダンジョンの降り道(2026-11-29。ClimbDescent): {向き(度。0 = 東、90 = 南), 台の先, 滑空して降り始める所}(主の間の真ん中からの距離)。
     * 無いダンジョンは null(宝を受け取ると returnPos へ帰す)。
     */
    default int[] descent() {
        return null;
    }
}
