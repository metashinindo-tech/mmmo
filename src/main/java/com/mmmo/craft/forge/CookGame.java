package com.mmmo.craft.forge;

/**
 * 料理のミニゲーム(依頼者の指示 2026-12-12「他のミニゲーム追加するか」→ 料理)。ForgeGame と同じ決まり: 純関数の状態機械で、
 * 同じ種と同じ入力の並びならクライアントでもサーバーでも同じ点になる(サーバーは記録をやり直して判定する)。
 * <ul>
 *   <li>焼く(PAN。肉・魚・串・焼き菓子など): フライパンの具の両面を焼き色(金の帯)に。下の面は見えない(煙と音で読む)。
 *       火加減(↑↓)、具を左クリックで裏返す・右クリックで皿へ上げる、Space であおる(全部が舞うが、返らない具もある)。F で残りを全部盛る</li>
 *   <li>煮る(POT。茶・汁・粥・煮込み・薬湯): 鍋を「ことこと」の帯に保ち、浮いた灰汁をクリックで取る。煮立つと吹きこぼれる</li>
 *   <li>味付け(SEASON。両方の後): 縮む輪が的に重なった時に Space(3 回。Just・Good・OK・Miss)。余計に振ると味が濃くなる</li>
 * </ul>
 * 時刻は tick。入力はその tick の進む前(input → tick)。数値は私の判断の初期値(docs/notes/p4-craft.md)。
 */
public final class CookGame {

    public static final int PAN = 2, POT = 3;
    public static final int COOK = 0, SEASON = 1, DONE = 2;

    /** 入力の種類(arg は具・灰汁の番号)。 */
    public static final int IN_FLAME_UP = 1, IN_FLAME_DOWN = 2, IN_FLIP = 3, IN_TOSS = 4, IN_PLATE = 5, IN_SKIM = 6, IN_SEASON = 7, IN_LIFT = 8;

    // ---- 火(0 消し・1 弱火・2 中火・3 強火)
    public static final int FLAME_MAX = 3, FLAME_START = 2;

    // ---- 焼く
    /** 鍋の熱の目当て(火の段ごと)と、熱が目当てへ寄る速さ(1 tick の割合)。 */
    public static final double[] PAN_HEAT = {0, 0.45, 0.85, 1.35};
    public static final double PAN_FOLLOW = 0.06, PAN_PREHEAT = 0.3;
    /** 焼き色の真ん中・焦げ(この上は 0 点)。具の焼ける速さのぶれ(種)・鍋の真ん中の熱さ。 */
    public static final double SEAR_IDEAL = 70, SEAR_BURN = 100, SPEED_SPREAD = 0.25, CENTER_HOT = 0.18;
    /** 帯の半分の幅(★1・2・3)と熟練 1 ごとの広がり。 */
    public static final double[] BAND = {12, 9, 7};
    public static final double BAND_PER_SKILL = 0.1;
    /** 裏返しの宙の長さ・あおりの宙の長さ・あおりで返る確率。 */
    public static final int FLIP_AIR = 6, TOSS_AIR = 10;
    public static final double TOSS_TURN = 0.8;

    // ---- 煮る
    /** 鍋の温度の目当て(火の段ごと)・寄る速さ・始まり。ことことの帯・煮立ち(吹きこぼれが溜まる)・吹きこぼれまでの長さ。 */
    public static final double[] POT_TEMP = {20, 72, 93, 112};
    public static final double POT_FOLLOW = 0.035, POT_START = 40, SIMMER_LO = 86, SIMMER_HI = 97, BOIL = 100;
    public static final int SPILL_TICKS = 30, POT_TICKS = 320;
    /** 灰汁: 数・出る間(この温度より下では出ない)・沈むまで。 */
    public static final int SCUM = 12, SCUM_LIFE = 40;
    /** 火の機嫌(風): 目当ての温度がこの幅で揺れる。揺れの目当てを替える間・寄る速さ。具を入れる時刻(冷める)と冷める量。 */
    public static final double DRIFT = 9, DRIFT_FOLLOW = 0.05, ADD_COOL = 14;
    public static final int DRIFT_EVERY = 20;
    public static final int[] ADD_AT = {90, 170, 250};
    /**
     * お題の形(依頼者の指示 2026-12-18「製作の難易度とパターンの追加」。易しい順)。
     * 焼く: 揃い・ばらばら(初めの形)・一つだけ早い・大小交互。煮る: 具を入れる時刻と冷める量(3 回・4 回・2 回で大きく冷める・早くに続けて)。
     */
    public static final int PAN_PATTERNS = 4, POT_PATTERNS = 4;
    public static final int[][] POT_ADD = {{90, 170, 250}, {70, 140, 210, 280}, {110, 230}, {60, 100, 140, 260}};
    public static final double[] POT_COOL = {14, 12, 22, 14};
    /** 難しさ 1 ごとに火の機嫌の揺れが増える割合。 */
    public static final double DIFF_DRIFT = 0.15;
    public static final double SCUM_TEMP = 80;
    /** 吹きこぼれ 1 回の減点(上限)。 */
    public static final double SPILL_COST = 0.15, SPILL_MAX = 0.45;

    // ---- 味付け
    /** 拍の数・最初の拍までの間・拍の間・ぶれ・輪が縮む長さ。判定の幅(Just・Good・OK)と熟練の広がり。 */
    public static final int BEATS = 3, BEAT_FIRST = 26, BEAT_GAP = 20, BEAT_JITTER = 4, RING_TICKS = 24;
    public static final int JUST = 1, GOOD = 3, OK = 5;
    public static final double OK_PER_SKILL = 0.05, EXTRA_COST = 0.2;
    public static final double[] HIT_SCORE = {0, 0.35, 0.7, 1.0};   // Miss・OK・Good・Just

    // ---- 点
    public static final double W_COOK = 0.75, W_SEASON = 0.25;
    public static final int MAX_TICKS = 20 * 600;

    public final ForgeGame.Setup setup;
    public final int n;
    public int stage, time, flame = FLAME_START;
    // 焼く
    public final double[][] side;          // [具][面]
    public final int[] down, air;          // 下の面・宙にいる残り
    public final boolean[] lifted;         // 皿へ上げた(もう焼けない)
    public final double[] speed;
    /** 選ばれたお題の形・具を入れる時刻(煮る)・入れた時に冷める量。 */
    public final int pattern;
    public final int[] addAt;
    public final double addCool;
    public double panHeat = PAN_PREHEAT;
    public int flips, tosses;
    // 煮る
    public double temp = POT_START, spill, drift, driftTo;
    public int spills, simmerTicks, potTicks, skimmed, sunk;
    public final int[] scumAt;             // 出る時刻(-1 = まだ出ていない)
    public final double[] scumX, scumY;
    public int scumNext;                   // 次に出る灰汁
    public final int[] scumDue;            // 出る予定の時刻(stage 始まりから)
    public final boolean[] scumGone;
    // 味付け
    public int seasonStart = -1, extra;
    public final int[] beatAt, beatHit;    // 拍の時刻・判定(-1 = まだ、0 Miss・1 OK・2 Good・3 Just)
    /** 最後の味付けの判定と時刻(画面の演出)。 */
    public int lastHit = -1, lastHitTime = -100;

    private final Rng rng;

    public CookGame(ForgeGame.Setup setup) {
        this.setup = setup;
        this.n = Math.max(1, Math.min(6, setup.cells()));
        Rng r = new Rng(setup.seed() ^ 0x5DEECE66DL);
        side = new double[n][2];
        down = new int[n];
        air = new int[n];
        lifted = new boolean[n];
        speed = new double[n];
        pattern = setup.pattern(pan() ? PAN_PATTERNS : POT_PATTERNS, ForgeGame.PATTERN_SALT);
        int odd = (int) Math.floorMod(setup.seed() >>> 9, (long) n);
        for (int i = 0; i < n; i++) {
            double v = r.next() * 2 - 1;
            speed[i] = !pan() || pattern == 1 ? 1 + v * SPEED_SPREAD
                    : pattern == 0 ? 1 + v * 0.06
                    : pattern == 2 ? (i == odd ? 1.5 : 1 + v * 0.1)
                    : (i % 2 == 0 ? 0.75 : 1.25) + v * 0.05;
        }
        addAt = pan() ? ADD_AT.clone() : POT_ADD[pattern].clone();
        addCool = pan() ? ADD_COOL : POT_COOL[pattern];
        scumAt = new int[SCUM];
        scumX = new double[SCUM];
        scumY = new double[SCUM];
        scumDue = new int[SCUM];
        scumGone = new boolean[SCUM];
        for (int k = 0; k < SCUM; k++) {
            scumAt[k] = -1;
            scumX[k] = 0.15 + 0.7 * r.next();
            scumY[k] = 0.2 + 0.6 * r.next();
            scumDue[k] = 30 + (int) Math.round((POT_TICKS - 80) * (k + r.next() * 0.8) / SCUM);
        }
        beatAt = new int[BEATS];
        beatHit = new int[BEATS];
        for (int k = 0; k < BEATS; k++) {
            beatAt[k] = BEAT_FIRST + k * BEAT_GAP + (int) Math.round((r.next() * 2 - 1) * BEAT_JITTER);
            beatHit[k] = -1;
        }
        rng = new Rng(setup.seed() ^ 0x2545F4914F6CDD1DL);
    }

    public boolean pan() {
        return setup.kind() == PAN;
    }

    public double band() {
        return (BAND[Math.max(1, Math.min(3, setup.star())) - 1] + BAND_PER_SKILL * Math.max(0, setup.skill())) * setup.tight();
    }

    /** 鍋の真ん中ほど熱い(具の並びの位置で)。 */
    public double hot(int i) {
        if (n == 1) return 1 + CENTER_HOT;
        double x = (i - (n - 1) / 2.0) / ((n - 1) / 2.0);
        return 1 + CENTER_HOT * (1 - 2 * x * x);
    }

    public void input(int type, int arg) {
        if (stage == DONE || time >= MAX_TICKS) return;
        if (stage == COOK) {
            switch (type) {
                case IN_FLAME_UP -> flame = Math.min(FLAME_MAX, flame + 1);
                case IN_FLAME_DOWN -> flame = Math.max(0, flame - 1);
                case IN_LIFT -> {
                    if (pan() && arg >= 0 && arg < n && air[arg] == 0 && !lifted[arg]) {
                        lifted[arg] = true;
                        boolean all = true;
                        for (boolean l : lifted) all &= l;
                        if (all) startSeason();
                    }
                }
                case IN_FLIP -> {
                    if (pan() && arg >= 0 && arg < n && air[arg] == 0 && !lifted[arg]) {
                        down[arg] ^= 1;
                        air[arg] = FLIP_AIR;
                        flips++;
                    }
                }
                case IN_TOSS -> {
                    if (pan()) {
                        tosses++;
                        for (int i = 0; i < n; i++) {
                            boolean turn = rng.next() < TOSS_TURN;
                            if (air[i] > 0 || lifted[i]) continue;
                            if (turn) down[i] ^= 1;
                            air[i] = TOSS_AIR;
                        }
                    }
                }
                case IN_PLATE -> {
                    if (pan()) startSeason();
                }
                case IN_SKIM -> {
                    if (!pan() && arg >= 0 && arg < SCUM && scumAt[arg] >= 0 && !scumGone[arg]) {
                        scumGone[arg] = true;
                        skimmed++;
                    }
                }
                default -> {}
            }
        } else if (stage == SEASON && type == IN_SEASON) {
            int t = time - seasonStart;
            int best = -1, bestD = Integer.MAX_VALUE;
            for (int k = 0; k < BEATS; k++) {
                if (beatHit[k] >= 0) continue;
                int d = Math.abs(t - beatAt[k]);
                if (d < bestD) {
                    bestD = d;
                    best = k;
                }
            }
            int okW = okWindow();
            if (best >= 0 && bestD <= okW) {
                beatHit[best] = bestD <= JUST ? 3 : bestD <= GOOD ? 2 : 1;
                lastHit = beatHit[best];
            } else {
                extra++;   // 余計に振った: 味が濃くなる
                lastHit = 0;
            }
            lastHitTime = time;
        }
    }

    public int okWindow() {
        return OK + (int) Math.floor(OK_PER_SKILL * Math.max(0, setup.skill()));
    }

    private void startSeason() {
        stage = SEASON;
        seasonStart = time;
    }

    public void tick() {
        if (stage == DONE || time >= MAX_TICKS) return;
        if (stage == COOK) {
            if (pan()) tickPan();
            else tickPot();
        } else if (stage == SEASON) {
            int t = time - seasonStart;
            for (int k = 0; k < BEATS; k++) {
                if (beatHit[k] < 0 && t > beatAt[k] + okWindow()) {
                    beatHit[k] = 0;   // 過ぎた: Miss
                    lastHit = 0;
                    lastHitTime = time;
                }
            }
            if (t > beatAt[BEATS - 1] + okWindow() + 10) stage = DONE;
        }
        time++;
    }

    private void tickPan() {
        panHeat += (PAN_HEAT[flame] - panHeat) * PAN_FOLLOW;
        for (int i = 0; i < n; i++) {
            if (lifted[i]) continue;
            if (air[i] > 0) {
                air[i]--;
                continue;
            }
            side[i][down[i]] += panHeat * speed[i] * hot(i);
        }
    }

    private void tickPot() {
        if (potTicks % DRIFT_EVERY == 0) driftTo = (rng.next() * 2 - 1) * DRIFT * setup.harder(DIFF_DRIFT);
        drift += (driftTo - drift) * DRIFT_FOLLOW;
        temp += (POT_TEMP[flame] + (flame == 0 ? 0 : drift) - temp) * POT_FOLLOW;
        potTicks++;
        for (int a : addAt) if (potTicks == a) temp -= addCool;   // 具を入れた
        if (temp >= SIMMER_LO && temp <= SIMMER_HI) simmerTicks++;
        if (temp >= BOIL) {
            spill += 1;
            if (spill >= SPILL_TICKS) {   // 吹きこぼれ: 火が弱まり温度が落ちる
                spills++;
                spill = 0;
                temp -= 12;
            }
        } else {
            spill = Math.max(0, spill - 0.5);
        }
        // 灰汁: 予定の時刻を過ぎ、熱い間だけ出る(冷めていると遅れる)
        while (scumNext < SCUM && scumDue[scumNext] <= potTicks && temp >= SCUM_TEMP) {
            scumAt[scumNext] = time;
            scumNext++;
        }
        for (int k = 0; k < scumNext; k++) {
            if (!scumGone[k] && time - scumAt[k] >= SCUM_LIFE) {
                scumGone[k] = true;   // 沈んだ
                sunk++;
            }
        }
        if (potTicks >= POT_TICKS) startSeason();
    }

    /** 浮いている灰汁か。 */
    public boolean scumUp(int k) {
        return k < scumNext && !scumGone[k];
    }

    // ---- 点

    /** 1 面の点: 真ん中 1、帯の端 0.4、帯の倍の外で 0。焦げは 0。 */
    public double sideScore(double v) {
        if (v >= SEAR_BURN) return 0;
        double w = band(), d = Math.abs(v - SEAR_IDEAL);
        if (d <= w) return 1 - 0.6 * d / w;
        return Math.max(0, 0.4 * (1 - (d - w) / w));
    }

    public boolean burnt(int i) {
        return side[i][0] >= SEAR_BURN || side[i][1] >= SEAR_BURN;
    }

    public int burntCount() {
        int c = 0;
        for (int i = 0; i < n; i++) if (burnt(i)) c++;
        return c;
    }

    public double panScore() {
        double s = 0;
        for (int i = 0; i < n; i++) s += (sideScore(side[i][0]) + sideScore(side[i][1])) / 2;
        return s / n;
    }

    public double simmerScore() {
        return potTicks == 0 ? 0 : (double) simmerTicks / potTicks;
    }

    public double skimScore() {
        return scumNext == 0 ? 1 : (double) skimmed / scumNext;
    }

    public double potScore() {
        return Math.max(0, 0.5 * simmerScore() + 0.5 * skimScore() - Math.min(SPILL_MAX, spills * SPILL_COST));
    }

    public double cookScore() {
        return pan() ? panScore() : potScore();
    }

    public double seasonScore() {
        double s = 0;
        for (int k = 0; k < BEATS; k++) s += HIT_SCORE[Math.max(0, beatHit[k])];
        return Math.max(0, s / BEATS - extra * EXTRA_COST);
    }

    public int score() {
        double s = W_COOK * cookScore() + W_SEASON * seasonScore();
        return (int) Math.round(Math.max(0, Math.min(1, s)) * 100);
    }

    /** 記録をやり直す(ForgeGame.replay と同じ決まり)。 */
    public static CookGame replay(ForgeGame.Setup setup, int[] log, int end) {
        CookGame g = new CookGame(setup);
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

    /** 小さな決まった乱数(ForgeGame と同じ xorshift)。 */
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
