package com.mmmo.craft.forge;

import java.util.Arrays;

/**
 * 鍛冶のミニゲーム(依頼者の指示 2026-12-11「今の置き方でミニゲーム付けて」「やって楽しいものを、かつクオリティ高くて面白そうなもの」)。
 * 純関数の状態機械: 同じ種(seed)と同じ入力の並びなら、クライアントでもサーバーでも同じ点になる(サーバーは入力の記録をやり直して判定する)。
 * <ul>
 *   <li>金属(刃物・防具): ふいごの火起こし(BELLOWS)→ 色で読む熱と鎚(HAMMER。炉へ戻せる)→ 焼き入れの一瞬(QUENCH)</li>
 *   <li>木(弓・杖): 木の削り出し(CARVE)</li>
 * </ul>
 * 時刻は tick(1/20 秒)。入力はその tick の進む前に入れる(input → tick の順)。数値は私の判断の初期値(docs/notes/p4-craft.md)。
 */
public final class ForgeGame {

    public static final int METAL = 0, WOOD = 1;
    public static final int BELLOWS = 0, HAMMER = 1, QUENCH = 2, CARVE = 3, DONE = 4;

    /** 入力の種類(arg はマス)。 */
    public static final int IN_PUMP = 1, IN_TAKE = 2, IN_PRESS = 3, IN_RELEASE = 4, IN_REHEAT = 5, IN_FINISH = 6, IN_WATER = 7, IN_OIL = 8, IN_DIP = 9, IN_TEST = 10;

    // ---- 熱(0〜1000。色: 300 暗い赤・450 赤・550 桜色・650 橙・780 黄・880 明るい黄・940 から白 = 焼け)
    public static final double HEAT_RED = 450, HEAT_FORGE_LO = 650, HEAT_FORGE_HI = 880, HEAT_BURN = 940, HEAT_IDEAL = 800, HEAT_MAX = 1000;
    /** 炉の火の始まり(熾火)・ふいご 1 押しの風・ふいごが膨らむまで・火の冷め方(1 tick の割合)・地金が火に寄る速さ。 */
    public static final double FIRE_START = 380, AIR = 150, FIRE_DECAY = 0.012, METAL_FOLLOW = 0.07;
    public static final int REFILL_TICKS = 14;
    /** 金床で冷める速さ(1 tick)・1 打ちで冷める量。 */
    public static final double COOL_IDLE = 1.2, COOL_STRIKE = 34;
    /** 溜め: CHARGE_TICKS で満ち、FULL_HOLD まで保ち、TIRED_TICKS かけて TIRED_MIN まで落ちる(腕が疲れる)。 */
    public static final int CHARGE_TICKS = 12, FULL_HOLD = 26, TIRED_TICKS = 20;
    public static final double TIRED_MIN = 0.35;
    /** 1 打ちの伸び = (STRIKE_BASE + STRIKE_CHARGE × 溜め)× 熱の効き。強い打ち(溜め STRONG 以上)は両隣へ SPREAD の割合も伸ばす。 */
    public static final double STRIKE_BASE = 3, STRIKE_CHARGE = 15, STRONG = 0.9, SPREAD = 0.3;
    /** 鉄の機嫌: 1 打ちごとの伸びのぶれ(±。種で決まる)。 */
    public static final double JITTER = 0.25;
    /** 冷えた(赤より下)地金を強く(溜め COLD_CRACK 以上)叩くと割れる。 */
    public static final double COLD_CRACK = 0.5;
    /** 狙いの帯の半分の幅(★1・2・3)と、熟練 1 ごとの広がり。 */
    public static final double[] BAND = {10, 7.5, 5.5};
    public static final double BAND_PER_SKILL = 0.12;

    // ---- 焼き入れ
    /** 刃が熱くなる速さ(1 tick)・始まり・ちょうど良い所。窓の半分の幅(水・油)と熟練 1 ごとの広がり。水で窓に入れた時の倍率。 */
    public static final double QUENCH_RISE = 8, QUENCH_START = 250, QUENCH_IDEAL = 650, QUENCH_WATER = 35, QUENCH_OIL = 60, QUENCH_PER_SKILL = 0.4, WATER_BONUS = 1.12;

    // ---- 木(弓・杖)
    /** 削る速さ(押した 1 tick ごと)・1 度に削れる長さの上限・節の硬さ。 */
    public static final double SHAVE = 0.9, KNOT = 0.5;
    public static final int SHAVE_MAX_TICKS = 30;

    // ---- 点(0〜1)
    /** 金属の点の配分: 火起こし・鎚・焼き入れ。焼け 1 tick ごとの減点(上限)・炉へ戻すごとの減点(FREE_REHEATS 回まではなし)。 */
    public static final double W_HEAT = 0.15, W_HAMMER = 0.65, W_QUENCH = 0.20, BURN_PER_TICK = 0.01, BURN_MAX = 0.3, REHEAT_COST = 0.03;
    /** 炉へ戻すのが何回目まで減点なしか。 */
    public static final int FREE_REHEATS = 2;
    /** 出来の段の境(点 0〜100): 並・良・優・極。 */
    public static final int[] GRADE_AT = {0, 40, 70, 90};
    /** 時間の上限(10 分。超えた入力は捨てる)。 */
    public static final int MAX_TICKS = 20 * 600;

    /** 難しさの段の数(0〜MAX_DIFF)と、難しさ 1 ごとに許しの幅が狭まる割合。 */
    public static final int MAX_DIFF = 4;
    public static final double DIFF_TIGHT = 0.08;
    /** 難しさ 1 ごとに金床で冷める速さ・鉄の機嫌のぶれ・木の節の出やすさが増える割合。 */
    public static final double DIFF_COOL = 0.12, DIFF_JITTER = 0.2, DIFF_KNOT = 0.06;
    /** お題の形(鍛え): 平ら・先細り・中太り・ばらばら・段・波(易しい順)。木(削り出し): 弧・先細り・反り・二山。 */
    public static final int METAL_PATTERNS = 6, WOOD_PATTERNS = 4;
    public static final long PATTERN_SALT = 0x51ED270B27C4C1F5L;

    /**
     * 作る物の条件(サーバーが種と一緒に送る)。diff = 難しさ 0〜4(作る物の主の素材のレベル。Forging.difficulty。依頼者の指示 2026-12-18「製作の難易度とパターンの追加」→「作る物で自動」)。
     */
    public record Setup(long seed, int kind, int cells, int star, int skill, int diff) {
        public Setup(long seed, int kind, int cells, int star, int skill) {
            this(seed, kind, cells, star, skill, 0);
        }

        /** 難しさ(0〜4)。 */
        public int level() {
            return Math.max(0, Math.min(MAX_DIFF, diff));
        }

        /** 許しの幅に掛ける倍率(難しさ 1 ごとに DIFF_TIGHT 狭まる)。 */
        public double tight() {
            return 1 - DIFF_TIGHT * level();
        }

        /** 難しさで速く・強くなる物に掛ける倍率(難しさ 1 ごとに per 増える)。 */
        public double harder(double per) {
            return 1 + per * level();
        }

        /** お題の形(count 通り。易しい順)から 1 つ: 難しさの真ん中の前後 1 つの中から種で選ぶ。salt は遊びごとに変える。 */
        public int pattern(int count, long salt) {
            if (count <= 1) return 0;
            double c = level() * (count - 1) / (double) MAX_DIFF;
            int lo = Math.max(0, (int) Math.ceil(c - 1 - 1e-9)), hi = Math.min(count - 1, (int) Math.floor(c + 1 + 1e-9));
            long x = (seed ^ salt) * 0x9E3779B97F4A7C15L;
            x ^= x >>> 31;
            return lo + (int) Math.floorMod(x, (long) (hi - lo + 1));
        }

        public double band() {
            return (BAND[Math.max(1, Math.min(3, star)) - 1] + BAND_PER_SKILL * Math.max(0, skill)) * tight();
        }

        public double quenchWindow(boolean water) {
            return (water ? QUENCH_WATER : QUENCH_OIL) + QUENCH_PER_SKILL * Math.max(0, skill);
        }
    }

    public final Setup setup;
    public final double[] target, value, hardness;
    public final boolean[] cracked;
    private final Rng jitter;
    /** 選ばれたお題の形(METAL_PATTERNS / WOOD_PATTERNS の番号)。 */
    public final int pattern;
    public int stage, time, reheats, burnTicks, strikes, tests;
    public double fire, heat;
    /** ふいごを最後に押した時刻・溜めを始めた時刻とマス(-1 = 押していない)。 */
    public int lastPump = -REFILL_TICKS, pressTime = -1, pressCell = -1;
    /** 初めて取り出した時の熱(-1 = まだ)。 */
    public double firstTake = -1;
    /** 焼き入れ: 0 = 選ぶ前・1 = 水・2 = 油。刃の熱、入れた時の熱(-1 = まだ)。 */
    public int quenchMedium;
    public double quenchHeat = QUENCH_START, dippedAt = -1;
    public boolean quenchCrack;
    /** 最後の打ち(演出用): マス・伸び・時刻・割れたか。 */
    public int lastHitCell = -1, lastHitTime = -100;
    public double lastHitGain;
    public boolean lastHitCracked;

    public ForgeGame(Setup setup) {
        this.setup = setup;
        int n = Math.max(1, Math.min(9, setup.cells()));
        target = new double[n];
        value = new double[n];
        hardness = new double[n];
        cracked = new boolean[n];
        Rng r = new Rng(setup.seed());
        jitter = new Rng(setup.seed() * 31 + 7);
        Arrays.fill(hardness, 1.0);
        if (setup.kind() == WOOD) {
            pattern = setup.pattern(WOOD_PATTERNS, PATTERN_SALT);
            boolean flip = ((setup.seed() >>> 7) & 1) == 0;
            // 理想の厚み(お題の形): 0 弧(真ん中が厚く両端が薄い。弓の腕のしなり)・1 先細り・2 反り(両端の手前が厚い)・3 二山。節はいくつかのマス
            for (int i = 0; i < n; i++) {
                if (pattern == 0) target[i] = 38 + 26 * Math.sin(Math.PI * (i + 0.5) / n) + (r.next() * 2 - 1) * 5;
                else {
                    double x = (i + 0.5) / n, xs = flip ? 1 - x : x;
                    double t = switch (pattern) {
                        case 1 -> 66 - 28 * xs;
                        case 2 -> 40 + 24 * StrictMath.abs(StrictMath.sin(StrictMath.PI * 1.6 * (x - 0.5))) + 10 * StrictMath.cos(StrictMath.PI * (x - 0.5));
                        default -> 44 + 20 * StrictMath.abs(StrictMath.sin(StrictMath.PI * 2 * x));
                    };
                    target[i] = t + (r.next() * 2 - 1) * 3;
                }
                value[i] = 92 + r.next() * 8;
                if (r.next() < 0.25 + DIFF_KNOT * setup.level()) hardness[i] = KNOT;
            }
            stage = CARVE;
        } else {
            pattern = setup.pattern(METAL_PATTERNS, PATTERN_SALT);
            boolean flip = ((setup.seed() >>> 7) & 1) == 0;
            double base = 60 + r.next() * 8;
            // 狙いの伸び(お題の形): 0 平ら・1 先細り・2 中太り・3 ばらばら(初めの形)・4 段・5 波(隣どうしが高い低い。強打の広がりが邪魔になる)
            for (int i = 0; i < n; i++) {
                double x = (i + 0.5) / n, xs = flip ? 1 - x : x;
                target[i] = switch (pattern) {
                    case 0 -> base + (r.next() * 2 - 1) * 4;
                    case 1 -> 80 - 30 * xs + (r.next() * 2 - 1) * 3;
                    case 2 -> 50 + 30 * StrictMath.sin(StrictMath.PI * x) + (r.next() * 2 - 1) * 3;
                    case 3 -> 48 + r.next() * 34;
                    case 4 -> (xs < 0.5 ? 52 : 78) + (r.next() * 2 - 1) * 3;
                    default -> ((i + (flip ? 1 : 0)) % 2 == 0 ? 78 : 52) + (r.next() * 2 - 1) * 3;
                };
                value[i] = r.next() * 10;
            }
            stage = BELLOWS;
            fire = FIRE_START;
            heat = 120;
        }
    }

    // ---- 入力と時間

    /** 入力を 1 つ入れる(その時の時刻で)。できない入力は何もしない。 */
    public void input(int type, int arg) {
        if (stage == DONE) return;
        switch (stage) {
            case BELLOWS -> {
                if (type == IN_PUMP) {
                    fire = Math.min(HEAT_MAX + 60, fire + AIR * Math.pow(fill(), 1.5));
                    lastPump = time;
                } else if (type == IN_TAKE) {
                    if (firstTake < 0) firstTake = heat;
                    stage = HAMMER;
                }
            }
            case HAMMER -> {
                if (type == IN_PRESS && arg >= 0 && arg < value.length && !cracked[arg]) {
                    pressTime = time;
                    pressCell = arg;
                } else if (type == IN_RELEASE && pressTime >= 0) {
                    strike(pressCell, charge(time - pressTime));
                    pressTime = -1;
                    pressCell = -1;
                } else if (type == IN_REHEAT) {
                    pressTime = -1;
                    reheats++;
                    stage = BELLOWS;
                } else if (type == IN_FINISH && strikes > 0) {
                    pressTime = -1;
                    stage = QUENCH;
                }
            }
            case QUENCH -> {
                if (quenchMedium == 0 && (type == IN_WATER || type == IN_OIL)) quenchMedium = type == IN_WATER ? 1 : 2;
                else if (quenchMedium != 0 && type == IN_DIP) dip();
            }
            case CARVE -> {
                if (type == IN_PRESS && arg >= 0 && arg < value.length && !cracked[arg]) {
                    pressTime = time;
                    pressCell = arg;
                } else if (type == IN_RELEASE && pressTime >= 0) {
                    shave(pressCell, Math.min(SHAVE_MAX_TICKS, time - pressTime));
                    pressTime = -1;
                    pressCell = -1;
                } else if (type == IN_TEST) {
                    tests++;
                } else if (type == IN_FINISH) {
                    pressTime = -1;
                    stage = DONE;
                }
            }
            default -> {}
        }
    }

    /** 1 tick 進める。 */
    public void tick() {
        if (stage == DONE) return;
        switch (stage) {
            case BELLOWS -> {
                fire = Math.max(FIRE_START * 0.6, fire - fire * FIRE_DECAY);
                heat += (fire - heat) * METAL_FOLLOW;
                if (heat >= HEAT_BURN) burnTicks++;
            }
            case HAMMER -> heat = Math.max(0, heat - COOL_IDLE * setup.harder(DIFF_COOL));
            case QUENCH -> {
                if (quenchMedium != 0 && dippedAt < 0) {
                    quenchHeat += QUENCH_RISE;
                    if (quenchHeat >= HEAT_MAX) dip();   // 入れ遅れ
                }
            }
            default -> {}
        }
        time++;
    }

    /** ふいごの膨らみ(0〜1)。 */
    public double fill() {
        return Math.min(1.0, (time - lastPump) / (double) REFILL_TICKS);
    }

    /** 押していた長さ(tick)から溜め(0〜1)。 */
    public static double charge(int held) {
        if (held <= CHARGE_TICKS) return Math.max(0, held) / (double) CHARGE_TICKS;
        if (held <= FULL_HOLD) return 1.0;
        return Math.max(TIRED_MIN, 1.0 - (1.0 - TIRED_MIN) * (held - FULL_HOLD) / (double) TIRED_TICKS);
    }

    /** 熱の効き(黄〜橙で 1、赤で 0.45、それより冷たいと 0.2)。 */
    public static double heatFactor(double heat) {
        if (heat >= HEAT_FORGE_LO) return 1.0;
        if (heat >= HEAT_RED) return 0.45 + 0.55 * (heat - HEAT_RED) / (HEAT_FORGE_LO - HEAT_RED);
        return 0.2;
    }

    private void strike(int cell, double charge) {
        if (cell < 0 || cell >= value.length || cracked[cell]) return;
        strikes++;
        lastHitCell = cell;
        lastHitTime = time;
        lastHitCracked = false;
        if (heat < HEAT_RED && charge >= COLD_CRACK) {
            // 冷えた鉄を強く叩いた: 割れ
            cracked[cell] = true;
            lastHitCracked = true;
            lastHitGain = 0;
            heat = Math.max(0, heat - COOL_STRIKE);
            return;
        }
        double gain = (STRIKE_BASE + STRIKE_CHARGE * charge) * heatFactor(heat) * (1 + (jitter.next() * 2 - 1) * JITTER * setup.harder(DIFF_JITTER));
        lastHitGain = gain;
        grow(cell, gain);
        if (charge >= STRONG) {
            if (cell > 0) grow(cell - 1, gain * SPREAD);
            if (cell < value.length - 1) grow(cell + 1, gain * SPREAD);
        }
        if (cracked[cell]) lastHitCracked = true;
        heat = Math.max(0, heat - COOL_STRIKE);
    }

    private void grow(int cell, double by) {
        if (cracked[cell]) return;
        value[cell] += by;
        if (value[cell] > target[cell] + setup.band()) cracked[cell] = true;   // 叩き過ぎ: ひび
    }

    private void shave(int cell, int ticks) {
        if (cell < 0 || cell >= value.length || cracked[cell]) return;
        strikes++;
        lastHitCell = cell;
        lastHitTime = time;
        double by = SHAVE * ticks * hardness[cell];
        lastHitGain = by;
        value[cell] = Math.max(0, value[cell] - by);
        lastHitCracked = value[cell] < target[cell] - setup.band();
        if (lastHitCracked) cracked[cell] = true;   // 削り過ぎ: 弱い所
    }

    private void dip() {
        dippedAt = quenchHeat;
        double w = setup.quenchWindow(quenchMedium == 1);
        quenchCrack = quenchMedium == 1 && dippedAt > QUENCH_IDEAL + w;   // 水で熱すぎると焼き割れ
        stage = DONE;
    }

    // ---- 点

    /** 1 マスの点(帯の真ん中で 1、帯の端で 0.4、外は 2 幅で 0。割れは 0)。 */
    public double cellScore(int i) {
        if (cracked[i]) return 0;
        double w = setup.band(), d = Math.abs(value[i] - target[i]);
        if (d <= w) return 1 - 0.6 * d / w;
        return Math.max(0, 0.4 * (1 - (d - w) / (2 * w)));
    }

    /** 鎚(または削り)の点。 */
    public double hammerScore() {
        double s = 0;
        for (int i = 0; i < value.length; i++) s += cellScore(i);
        return s / value.length;
    }

    /** 火起こしの点(初めて取り出した熱が理想に近いほど高い)。 */
    public double heatScore() {
        if (firstTake < 0) return 0;
        return Math.max(0, 1 - Math.abs(firstTake - HEAT_IDEAL) / 300.0);
    }

    /** 焼き入れの点。 */
    public double quenchScore() {
        if (dippedAt < 0) return 0;
        double w = setup.quenchWindow(quenchMedium == 1), d = Math.abs(dippedAt - QUENCH_IDEAL);
        if (d <= w) return 1 - 0.5 * d / w;
        return dippedAt > QUENCH_IDEAL ? (quenchCrack ? 0.2 : 0.45) : 0.4;   // 遅れ(油は割れない)・早い(甘い焼き)
    }

    /** 水で窓に入れたか。 */
    public boolean waterBonus() {
        return quenchMedium == 1 && dippedAt >= 0 && Math.abs(dippedAt - QUENCH_IDEAL) <= setup.quenchWindow(true);
    }

    /** 全体の点(0〜100)。終わっていなくても今の点を返す。 */
    public int score() {
        double s;
        if (setup.kind() == WOOD) {
            s = hammerScore();
        } else {
            s = W_HEAT * heatScore() + W_HAMMER * hammerScore() + W_QUENCH * quenchScore();
            if (waterBonus()) s *= WATER_BONUS;
            s -= Math.min(BURN_MAX, burnTicks * BURN_PER_TICK);
            s -= Math.max(0, reheats - FREE_REHEATS) * REHEAT_COST;
        }
        return (int) Math.round(Math.max(0, Math.min(1, s)) * 100);
    }

    /** ひびの数(耐久の減りを速める)。 */
    public int cracks() {
        int n = quenchCrack ? 1 : 0;
        for (boolean c : cracked) if (c) n++;
        return n;
    }

    /** 点から出来の段(0 並・1 良・2 優・3 極)。 */
    public static int grade(int score) {
        int g = 0;
        for (int k = 0; k < GRADE_AT.length; k++) if (score >= GRADE_AT[k]) g = k;
        return g;
    }

    // ---- 入力の記録(int 1 つ = tick << 12 | 種類 << 8 | マス)

    public static int pack(int tick, int type, int arg) {
        return (tick << 12) | ((type & 0xF) << 8) | (arg & 0xFF);
    }

    public static int tickOf(int packed) {
        return packed >>> 12;
    }

    /** 記録をやり直す(end = 終えた時の時刻。時刻が戻る入力・上限を超える入力は捨てる)。 */
    public static ForgeGame replay(Setup setup, int[] log, int end) {
        ForgeGame g = new ForgeGame(setup);
        int last = Math.max(0, Math.min(end, MAX_TICKS));
        int k = 0;
        for (int t = 0; t <= last && g.stage != DONE; t++) {
            while (k < log.length && tickOf(log[k]) <= t) {
                if (tickOf(log[k]) == t) g.input((log[k] >>> 8) & 0xF, log[k] & 0xFF);
                k++;
            }
            if (t < last) g.tick();
        }
        return g;
    }

    /** 小さな決まった乱数(xorshift。JVM が違っても同じ並び)。 */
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
