package com.mmmo.casino.table;

import net.minecraft.util.RandomSource;

/**
 * 魔物レースの机(6 体が机の上の走路を走る。1 着を当てる)。調子(power 25〜100)が良いほど勝ちやすく、倍率は低い。
 * 進み方(script)= 着順の枠 6 つ + 揺れの種。1 着は WIN_TICKS でゴールし、後ろは GAP_TICKS ずつ遅れる(走り方の揺れは client/casino/TableRender が種から作る)。
 */
public class RaceTable extends PoolTable {

    /** 1 着がゴールするまで(12 秒)・着順ごとの遅れ・全員がゴールした後の間(tick)。私の判断の初期値。 */
    public static final int WIN_TICKS = 240, GAP_TICKS = 12, AFTER_TICKS = 20;

    private double[] weight;

    public RaceTable(TableSpot spot) {
        this(spot, RandomSource.create());
    }

    public RaceTable(TableSpot spot, RandomSource random) {
        super(spot, random);
    }

    @Override
    protected void draw() {
        int n = PoolZones.RUNNERS;
        entrants = pick(n);
        weight = new double[n];
        power = new int[n];
        chance = new double[n];
        double sum = 0;
        for (int i = 0; i < n; i++) {
            double r = random.nextDouble();
            weight[i] = 1 + 3 * r * r;
            power[i] = (int) Math.round(weight[i] * 25);
            sum += weight[i];
        }
        for (int i = 0; i < n; i++) chance[i] = weight[i] / sum;
    }

    @Override
    protected void stage() {
        // 2 着から後は、残りの中から調子の重みで順に選ぶ
        int n = PoolZones.RUNNERS;
        script = new int[n + 1];
        boolean[] used = new boolean[n];
        script[0] = winner;
        used[winner] = true;
        for (int k = 1; k < n; k++) {
            double sum = 0;
            for (int i = 0; i < n; i++) if (!used[i]) sum += weight[i];
            double roll = random.nextDouble() * sum;
            int chosen = -1;
            for (int i = 0; i < n; i++) {
                if (used[i]) continue;
                chosen = i;
                roll -= weight[i];
                if (roll < 0) break;
            }
            script[k] = chosen;
            used[chosen] = true;
        }
        script[n] = random.nextInt(10000);
    }

    @Override
    protected int runTicks() {
        return WIN_TICKS + GAP_TICKS * (PoolZones.RUNNERS - 1) + AFTER_TICKS;
    }

    @Override
    protected int[] oddsRange() {
        return new int[] {13, 150};
    }
}
