package com.mmmo.casino.table;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * カジノの遊びの机 1 つ(依頼者の決定 2026-11-21: ② も画面なしで、机の上の枠を押して遊ぶ)。机は横 cols × 奥 rows のブロック(CasinoTableBlock)。
 * origin = 客から見て左手前のブロック、facing = 客の側から配り手の側への向き。机の上の座標は (u, v): u = 客から見て右へ(0〜cols)、v = 奥へ(0〜rows)。
 * 番号 index は CasinoTables.ALL の並び(通信で机を指す)。
 */
public record TableSpot(int index, Kind kind, BlockPos origin, Direction facing, int cols, int rows) {

    public enum Kind { ROULETTE, BLACKJACK, POKER, RACE, ARENA, MIMIC }

    /** 天板の高さ(ブロックの中。tools/gen_casino.py の TABLE_PARTS)。 */
    public static final double TOP = 14.0 / 16.0;

    public Direction right() {
        return facing.getClockWise();
    }

    public boolean contains(BlockPos p) {
        if (p.getY() != origin.getY()) return false;
        int dx = p.getX() - origin.getX(), dz = p.getZ() - origin.getZ();
        int i = dx * right().getStepX() + dz * right().getStepZ(), j = dx * facing.getStepX() + dz * facing.getStepZ();
        return i >= 0 && i < cols && j >= 0 && j < rows;
    }

    /** 世界の点の、机の上の座標 (u, v)。 */
    public double[] local(Vec3 at) {
        double dx = at.x - (origin.getX() + 0.5), dz = at.z - (origin.getZ() + 0.5);
        return new double[] {dx * right().getStepX() + dz * right().getStepZ() + 0.5, dx * facing.getStepX() + dz * facing.getStepZ() + 0.5};
    }

    /** 机の上の (u, v) の世界の点(天板の高さ)。 */
    public Vec3 world(double u, double v) {
        double a = u - 0.5, b = v - 0.5;
        return new Vec3(origin.getX() + 0.5 + a * right().getStepX() + b * facing.getStepX(), origin.getY() + TOP,
                origin.getZ() + 0.5 + a * right().getStepZ() + b * facing.getStepZ());
    }

    public Vec3 center() {
        return world(cols / 2.0, rows / 2.0);
    }
}
