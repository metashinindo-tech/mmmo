package com.mmmo.casino.table;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.RandomSource;

/**
 * 魔物の闘技の机(2 体が机の上の闘技場で自動で戦う。勝つ方を当てる。依頼者の決定: 倍率は強さで変わり、試合の前に強さと倍率を見せる)。
 * 強さ(power 60〜140)の 2 乗の比が勝つ見込み。進み方(script)= 当たり 1 回ごとに「攻める側 × 1000 + 傷」。体力は両方 HP から始まり、負ける側が先に 0 になる。
 */
public class ArenaTable extends PoolTable {

    /** 体力・最初の当たりまで・当たりの間隔・倒れた後の間(tick)。私の判断の初期値。 */
    public static final int HP = 100, FIRST_TICKS = 24, HIT_TICKS = 16, AFTER_TICKS = 30;

    public ArenaTable(TableSpot spot) {
        this(spot, RandomSource.create());
    }

    public ArenaTable(TableSpot spot, RandomSource random) {
        super(spot, random);
    }

    @Override
    protected void draw() {
        entrants = pick(PoolZones.FIGHTERS);
        power = new int[] {60 + random.nextInt(81), 60 + random.nextInt(81)};
        double a = (double) power[0] * power[0], b = (double) power[1] * power[1];
        chance = new double[] {a / (a + b), b / (a + b)};
    }

    /** 逆転の筋になる割合(2026-11-27「逆転まくり」)と、追い込まれる体力の幅。 */
    public static final double COMEBACK = 0.6;
    public static final int PINCH_LOW = 8, PINCH_HIGH = 25;

    @Override
    protected void stage() {
        if (random.nextDouble() < COMEBACK) {
            comeback();
            return;
        }
        // 交互に殴り合う。勝つ側は体力 5 を割らないように、負ける側が 0 になるまで
        List<Integer> hits = new ArrayList<>();
        int[] hp = {HP, HP};
        int attacker = random.nextInt(2), loser = 1 - winner;
        while (hp[loser] > 0 && hits.size() < 24) {
            int damage;
            if (attacker == winner) {
                damage = Math.min(hp[loser], 14 + random.nextInt(17));
                hp[loser] -= damage;
            } else {
                damage = Math.max(0, Math.min(8 + random.nextInt(17), hp[winner] - 5));
                hp[winner] -= damage;
            }
            hits.add(attacker * 1000 + damage);
            attacker = 1 - attacker;
        }
        if (hp[loser] > 0) hits.add(winner * 1000 + hp[loser]);
        script = hits.stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * 逆転の筋: 前半は負ける側が押し、勝つ側は体力 PINCH_LOW〜PINCH_HIGH まで追い込まれる。そこから勝つ側の大振りの連打(負ける側は空振りか小さい当たり)で逆転して倒す。
     * 勝ち負けはサーバーの抽選(winner)のまま。
     */
    private void comeback() {
        List<Integer> hits = new ArrayList<>();
        int[] hp = {HP, HP};
        int loser = 1 - winner, attacker = loser;
        int pinch = PINCH_LOW + random.nextInt(PINCH_HIGH - PINCH_LOW + 1);
        // 押される
        while (hp[winner] > pinch && hits.size() < 12) {
            int damage;
            if (attacker == loser) {
                damage = Math.min(16 + random.nextInt(15), hp[winner] - pinch);
                hp[winner] -= damage;
            } else {
                damage = Math.min(random.nextInt(9), hp[loser] - 40);
                damage = Math.max(0, damage);
                hp[loser] -= damage;
            }
            hits.add(attacker * 1000 + damage);
            attacker = 1 - attacker;
        }
        // 逆転の連打: 勝つ側が 2 回続けて殴る事もある
        while (hp[loser] > 0 && hits.size() < 23) {
            int damage = Math.min(hp[loser], 20 + random.nextInt(16));
            hp[loser] -= damage;
            hits.add(winner * 1000 + damage);
            if (hp[loser] <= 0) break;
            if (random.nextInt(3) > 0) {
                int scratch = Math.max(0, Math.min(random.nextInt(6), hp[winner] - 5));
                hp[winner] -= scratch;
                hits.add(loser * 1000 + scratch);
            }
        }
        if (hp[loser] > 0) hits.add(winner * 1000 + hp[loser]);
        script = hits.stream().mapToInt(Integer::intValue).toArray();
    }

    @Override
    protected int runTicks() {
        return FIRST_TICKS + HIT_TICKS * script.length + AFTER_TICKS;
    }

    @Override
    protected int[] oddsRange() {
        return new int[] {11, 80};
    }
}
