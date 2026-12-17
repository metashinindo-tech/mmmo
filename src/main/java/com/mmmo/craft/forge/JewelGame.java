package com.mmmo.craft.forge;

/**
 * 細工のミニゲーム(依頼者の指示 2026-12-12「次は」→ 細工)。ForgeGame・CookGame・AlchGame と同じ決まり: 純関数の状態機械で、
 * 同じ種と同じ入力の並びならクライアントでもサーバーでも同じ点になる(サーバーは記録をやり直して判定する)。計算は StrictMath。
 * <ul>
 *   <li>削り(CUT): でこぼこの原石を回し(A・D 長押し、ホイールで 1° ずつ)、上の研磨盤に当てて(Space 長押し)平らな面を削り出す。
 *       金の線(狙いの形。指輪 8 面・腕輪 6 面・首飾り 10 面)まで削る。削り過ぎは欠け。続けて削ると石が熱を持ち、熱すぎるとひびが入る</li>
 *   <li>磨き(POLISH): Space を押している間、艶が加速して上がる。帯の中で離す(Just・Good・OK・曇り)</li>
 * </ul>
 * 石の形は中心からの距離を 3° ごとに持つ(星形)。面を削ると、研磨盤の向きに平らな切り口ができる。数値は私の判断の初期値(docs/notes/p4-craft.md)。
 */
public final class JewelGame {

    public static final int JEWEL = 5;
    public static final int CUT = 0, POLISH = 1, DONE = 2;
    public static final int IN_LEFT = 1, IN_LEFT_STOP = 2, IN_RIGHT = 3, IN_RIGHT_STOP = 4, IN_GRIND = 5, IN_GRIND_STOP = 6,
            IN_FINISH = 7, IN_POLISH = 8, IN_POLISH_STOP = 9, IN_NUDGE = 10;

    /** 石の形の刻み(3° ごと 120 点)。 */
    public static final int SAMPLES = 120;
    public static final double STEP_DEG = 360.0 / SAMPLES;
    /** 原石の大きさ(でこぼこ)・狙いの形の外の半径。 */
    public static final double ROUGH_R = 41, ROUGH_BUMP = 4, TARGET_R = 31;
    /** 研磨盤は真上(画面の -90°)。 */
    public static final double WHEEL_DEG = -90;
    /** 回る速さ(度/tick)・ホイール 1 目盛り・削る速さ(1 tick)。 */
    public static final double ROT = 3.0, NUDGE = 1.0, GRIND = 0.7;
    /** 熱: 削る間 1 tick に増え、離すと冷める。これを超えるとひび(熱は半分に下がる)。 */
    public static final double HEAT_UP = 1.0, HEAT_DOWN = 1.0, HEAT_CRACK = 60;
    /** 形の帯(★1・2・3。外の線からの許し)と熟練 1 ごとの広がり。欠け = 帯の倍より深く削った所。 */
    public static final double[] BAND = {1.8, 1.4, 1.1};
    /**
     * お題の形(依頼者の指示 2026-12-18「製作の難易度とパターンの追加」。易しい順): 0 正多角形・1 長い形(楕円に沿う)・2 面の幅が交互・3 不揃い(面の向きも距離もずれる)。
     * どれも面ごとの平らな切り口の交わり(凸)で、面の数は物で決まる。
     */
    public static final int PATTERNS = 4;
    public static final double LONG = 0.1, ALTERNATE = 0.06, SKEW_DEG = 0.2, SKEW_R = 0.04;
    /** 難しさ 1 ごとに削る間の熱の上がりが増える割合。 */
    public static final double DIFF_HEAT = 0.1;
    public static final double BAND_PER_SKILL = 0.012;
    // 磨き
    public static final double POLISH_START = 0.6, POLISH_ACCEL = 0.06, POLISH_IDEAL = 70, POLISH_MAX = 100;
    public static final double[] POLISH_W = {3, 7, 12};   // Just・Good・OK の幅
    public static final double[] HIT_SCORE = {0, 0.35, 0.7, 1.0};
    /** 点の重み・ひび 1 つの減点。 */
    public static final double W_CUT = 0.8, W_POLISH = 0.2, CRACK_COST = 0.1;
    public static final int MAX_TICKS = 20 * 600;

    public final ForgeGame.Setup setup;
    public final int facets;
    public final double[] r = new double[SAMPLES];
    public final double targetPhase;
    /** 選ばれたお題の形・面ごとの外向きの向き(石の中の度)と中心からの距離。 */
    public final int pattern;
    private final double[] faceDeg, faceR;
    public int stage, time;
    public double angle, heat;
    public boolean left, right, grinding;
    public int grindTicks, cracks, polishTicks = -1, polishHit = -1;
    public double polish;
    /** ひびの入った時刻(画面の演出)・ひびの向き(石の中の度)。 */
    public int lastCrackTime = -100;
    public final double[] crackDeg = new double[8];

    public JewelGame(ForgeGame.Setup setup) {
        this.setup = setup;
        this.facets = Math.max(5, Math.min(12, setup.cells()));
        Rng rng = new Rng(setup.seed() ^ 0x1B873593CC9E2D51L);
        double[] amp = new double[5], ph = new double[5];
        for (int k = 0; k < 5; k++) {
            amp[k] = ROUGH_BUMP * (0.4 + rng.next()) / (k + 1);
            ph[k] = rng.next() * Math.PI * 2;
        }
        for (int i = 0; i < SAMPLES; i++) {
            double t = StrictMath.toRadians(i * STEP_DEG), v = ROUGH_R;
            for (int k = 0; k < 5; k++) v += amp[k] * StrictMath.sin(t * (k + 2) + ph[k]);
            r[i] = v + (rng.next() - 0.5) * 1.2;   // 細かなざらつき
        }
        targetPhase = rng.next() * 360.0 / facets;
        angle = rng.next() * 360;
        pattern = setup.pattern(PATTERNS, ForgeGame.PATTERN_SALT);
        faceDeg = new double[facets];
        faceR = new double[facets];
        Rng shape = new Rng(setup.seed() ^ 0x2F6B1D3A9C5E7F11L);
        double seg = 360.0 / facets, apo = TARGET_R * StrictMath.cos(StrictMath.PI / facets), axis = shape.next() * 180;
        for (int k = 0; k < facets; k++) {
            double deg = targetPhase + seg * (k + 0.5), rr = apo;
            switch (pattern) {
                case 1 -> rr = apo * (1 + LONG * StrictMath.cos(StrictMath.toRadians(2 * (deg - axis))));
                case 2 -> rr = apo * (k % 2 == 0 ? 1 + ALTERNATE : 1 - ALTERNATE);
                case 3 -> {
                    deg += (shape.next() * 2 - 1) * seg * SKEW_DEG;
                    rr = apo * (1 + (shape.next() * 2 - 1) * SKEW_R);
                }
                default -> { }
            }
            faceDeg[k] = deg;
            faceR[k] = rr;
        }
    }

    public double band() {
        return (BAND[Math.max(1, Math.min(3, setup.star())) - 1] + BAND_PER_SKILL * Math.max(0, setup.skill())) * setup.tight();
    }

    /** 狙いの形(面ごとの平らな切り口の交わり)の、石の中の向き deg(度)での中心からの距離。 */
    public double targetR(double deg) {
        double best = Double.MAX_VALUE;
        for (int k = 0; k < facets; k++) {
            double c = StrictMath.cos(StrictMath.toRadians(deg - faceDeg[k]));
            if (c > 1e-6) best = Math.min(best, faceR[k] / c);
        }
        return best;
    }

    /** 面 k の外向きの向き(石の中の度)。 */
    public double facetDeg(int k) {
        return faceDeg[k];
    }

    /** 面 k の中心からの距離(この距離まで削ると揃う)。 */
    public double apothem(int k) {
        return faceR[k];
    }

    /** 研磨盤の向き(真上)に向いている、石の中の度。 */
    public double upDeg() {
        return norm(WHEEL_DEG - angle);
    }

    public static double norm(double d) {
        d %= 360;
        return d < 0 ? d + 360 : d;
    }

    /** 研磨盤の向きへの石の張り出し(今の面の位置)。 */
    public double extent() {
        return extentAt(upDeg());
    }

    /** 石の中の向き deg への張り出し。 */
    public double extentAt(double up) {
        double best = 0;
        for (int i = 0; i < SAMPLES; i++) {
            double rel = StrictMath.toRadians(i * STEP_DEG - up);
            double c = StrictMath.cos(rel);
            if (c > 0) best = Math.max(best, r[i] * c);
        }
        return best;
    }

    public void input(int type, int arg) {
        if (stage == DONE || time >= MAX_TICKS) return;
        if (stage == CUT) {
            switch (type) {
                case IN_LEFT -> left = true;
                case IN_LEFT_STOP -> left = false;
                case IN_RIGHT -> right = true;
                case IN_RIGHT_STOP -> right = false;
                case IN_NUDGE -> angle = norm(angle + (arg == 0 ? -NUDGE : NUDGE));
                case IN_GRIND -> grinding = true;
                case IN_GRIND_STOP -> grinding = false;
                case IN_FINISH -> {
                    stage = POLISH;
                    left = right = grinding = false;
                }
                default -> {}
            }
        } else if (stage == POLISH) {
            if (type == IN_POLISH && polishTicks < 0) {
                polishTicks = 0;
            } else if (type == IN_POLISH_STOP && polishTicks >= 0) {
                judgePolish();
            }
        }
    }

    private void judgePolish() {
        double d = Math.abs(polish - POLISH_IDEAL);
        polishHit = polish >= POLISH_MAX ? 0 : d <= POLISH_W[0] ? 3 : d <= POLISH_W[1] ? 2 : d <= POLISH_W[2] ? 1 : 0;
        stage = DONE;
    }

    public void tick() {
        if (stage == DONE || time >= MAX_TICKS) return;
        if (stage == CUT) {
            if (left != right) angle = norm(angle + (left ? -ROT : ROT));
            if (grinding) {
                double d = extent() - GRIND;
                double up = upDeg();
                for (int i = 0; i < SAMPLES; i++) {
                    double rel = StrictMath.toRadians(i * STEP_DEG - up);
                    double c = StrictMath.cos(rel);
                    if (c > 1e-6) r[i] = Math.min(r[i], d / c);
                }
                grindTicks++;
                heat += HEAT_UP * setup.harder(DIFF_HEAT);
                if (heat > HEAT_CRACK) {   // ひび: 熱が半分に下がる
                    if (cracks < crackDeg.length) crackDeg[cracks] = up;
                    cracks++;
                    heat *= 0.5;
                    lastCrackTime = time;
                }
            } else {
                heat = Math.max(0, heat - HEAT_DOWN);
            }
        } else if (stage == POLISH && polishTicks >= 0) {
            polish += POLISH_START + POLISH_ACCEL * polishTicks;
            polishTicks++;
            if (polish >= POLISH_MAX) {
                polish = POLISH_MAX;
                judgePolish();
            }
        }
        time++;
    }

    // ---- 点

    /** 1 点の出来: 帯の中 1〜0.4、残り(外)は帯の 3 倍で 0、削り過ぎ(内)は帯の倍で 0。 */
    public double sampleScore(int i) {
        double t = targetR(i * STEP_DEG), d = r[i] - t, w = band();
        if (Math.abs(d) <= w) return 1 - 0.6 * Math.abs(d) / w;
        if (d > 0) return Math.max(0, 0.4 * (1 - (d - w) / (2 * w)));
        return Math.max(0, 0.4 * (1 - (-d - w) / w));
    }

    /** 欠け(帯の倍より深く削った所)の数。続いた所は 1 つ。 */
    public int chips() {
        int c = 0;
        boolean in = false, first = false;
        for (int i = 0; i < SAMPLES; i++) {
            boolean deep = r[i] < targetR(i * STEP_DEG) - 2 * band();
            if (deep && !in) c++;
            if (i == 0) first = deep;
            in = deep;
        }
        if (first && in && c > 1) c--;   // 輪のつなぎ目
        return c;
    }

    public double cutScore() {
        double s = 0;
        for (int i = 0; i < SAMPLES; i++) s += sampleScore(i);
        return s / SAMPLES;
    }

    public double polishScore() {
        return HIT_SCORE[Math.max(0, polishHit)];
    }

    public int score() {
        double s = W_CUT * cutScore() + W_POLISH * polishScore() - CRACK_COST * cracks;
        return (int) Math.round(Math.max(0, Math.min(1, s)) * 100);
    }

    /** 装備に残す傷(ひび + 欠け。Forging.applyGrade の耐久の減りに使う)。 */
    public int flaws() {
        return cracks + chips();
    }

    public static JewelGame replay(ForgeGame.Setup setup, int[] log, int end) {
        JewelGame g = new JewelGame(setup);
        int last = Math.max(0, Math.min(end, MAX_TICKS));
        int k = 0;
        for (int t = 0; t <= last && g.stage != DONE; t++) {
            while (k < log.length && ForgeGame.tickOf(log[k]) <= t) {
                if (ForgeGame.tickOf(log[k]) == t) g.input((log[k] >>> 8) & 0xF, log[k] & 0xFF);
                k++;
            }
            if (t < last) g.tick();
        }
        return g;
    }

    private static final class Rng {
        private long s;

        Rng(long seed) {
            s = seed == 0 ? 0x9E3779B97F4A7C15L : seed;
        }

        double next() {
            s ^= s << 13;
            s ^= s >>> 7;
            s ^= s << 17;
            return (s >>> 11) * 0x1.0p-53;
        }
    }
}
