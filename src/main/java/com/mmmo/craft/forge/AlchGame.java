package com.mmmo.craft.forge;

/**
 * 調合のミニゲーム「層を積む」(依頼者の指示 2026-12-13「調合のミニゲーム考え直さないか」→「色合わせとパズル」→「層を積む」。
 * 初見でも分かりやすく)。ForgeGame・CookGame と同じ決まり: 純関数の状態機械で、同じ種と同じ入力の並びなら
 * クライアントでもサーバーでも同じ点になる(サーバーは記録をやり直して判定する)。
 * <ul>
 *   <li>調合(MIX): 赤・青・黄の小瓶をフラスコへ注ぐ(長押し。長く押すほど速く流れる)。液には重さがある(赤 > 青 > 黄)。
 *       一番上の層より軽い液は上に新しい層として乗り、同じか重い液はその層に沈んで混ざる(赤 + 青 = 紫、赤 + 黄 = 橙、青 + 黄 = 緑)。
 *       見本の瓶と同じ色・同じ厚みの層を作る。注いだ物は戻せない(捨てて最初からやり直せるが減点)。瓶に詰める(F)で次へ</li>
 *   <li>仕上げ(FIRE): 薬の光が 3 回脈打つ。一番明るい時に Space(Just・Good・OK・Miss。料理の味付けと同じ幅)</li>
 * </ul>
 * 見本は薬ごとの「注ぐ順の型」(下の RECIPE)に、種で量を決めて同じ決まりで注いで作るので、必ず作れる。
 * 時刻は tick。入力はその tick の進む前(input → tick)。数値は私の判断の初期値(docs/notes/p4-craft.md)。
 */
public final class AlchGame {

    /** Setup.kind の値。Setup.cells は薬の種類(下の HEAL〜ELIXIR)。 */
    public static final int ALCH = 4;
    public static final int HEAL = 0, MANA = 1, CURE = 2, ELIXIR = 3;
    public static final int MIX = 0, FIRE = 1, DONE = 2;

    public static final int IN_POUR = 1, IN_POUR_STOP = 2, IN_DUMP = 3, IN_BOTTLE = 7, IN_FIRE = 8;

    // ---- 液(0 = 赤、1 = 青、2 = 黄)
    public static final int RED = 0, BLUE = 1, YELLOW = 2, COLORS = 3;
    /** 重さ(大きいほど重い)。 */
    public static final int[] WEIGHT = {3, 2, 1};
    /** フラスコの量(この量で満ちる)。 */
    public static final double CAPACITY = 100;
    /** 注ぐ速さ(1 tick の量): 始め・押し続けた 1 tick ごとの増え・上限。 */
    public static final double POUR_START = 0.7, POUR_ACCEL = 0.04, POUR_MAX = 1.8;
    public static final int MAX_LAYERS = 8;

    /** 薬ごとの注ぐ順の型(見本の作り方)。回復 = 紫と黄、魔力 = 赤と緑、治療 = 緑と黄、霊薬 = 紫と青と黄。 */
    public static final int[][] RECIPE = {
            {BLUE, RED, YELLOW},
            {RED, YELLOW, BLUE},
            {YELLOW, BLUE, YELLOW},
            {BLUE, RED, BLUE, YELLOW},
    };
    /**
     * お題の形(依頼者の指示 2026-12-18「製作の難易度とパターンの追加」): 薬ごとに 3 つ(易しい順。注ぐ数と層が増える)。初めの型(RECIPE)は易しい形。
     * 回復: 紫・黄 → 赤寄りの紫・黄 → 赤・紫・黄。魔力: 赤・緑 → 赤・黄寄りの緑 → 赤・青・緑。治療: 緑・黄 → 青・緑・黄 → 赤・青・緑・黄。霊薬: 紫・黄 → 赤・紫・黄 → 紫・緑・黄。
     */
    public static final int[][][] PATTERNS = {
            {RECIPE[0], {BLUE, RED, RED, YELLOW}, {RED, BLUE, RED, YELLOW}},
            {RECIPE[1], {RED, YELLOW, BLUE, YELLOW}, {RED, BLUE, YELLOW, BLUE}},
            {RECIPE[2], {BLUE, YELLOW, BLUE, YELLOW}, {RED, BLUE, YELLOW, BLUE, YELLOW}},
            {RECIPE[3], {RED, BLUE, RED, BLUE, YELLOW}, {BLUE, RED, BLUE, YELLOW, BLUE, YELLOW}},
    };
    /** 見本の注ぐ量の合計の上限(フラスコに入り切る量)。 */
    public static final double SAMPLE_FILL = 95;

    /** 1 回に注ぐ量の幅(見本)。 */
    public static final int AMOUNT_MIN = 14, AMOUNT_MAX = 28;

    /** 厚みの許し(★1・2・3)と熟練 1 ごとの広がり。色(割合のずれ。0〜1)の許し。 */
    public static final double[] THICK_TOL = {7, 5.5, 4.5};
    public static final double THICK_PER_SKILL = 0.05, COLOR_TOL = 0.1;
    /** 余計な層 1 つ・捨てる 1 回の減点。 */
    public static final double EXTRA_LAYER_COST = 0.15, DUMP_COST = 0.1;

    // ---- 仕上げ(料理の味付けと同じ判定)
    public static final int BEATS = 3, BEAT_FIRST = 26, BEAT_GAP = 22, BEAT_JITTER = 4, PULSE_TICKS = 18;
    public static final int JUST = 1, GOOD = 3, OK = 5;
    public static final double OK_PER_SKILL = 0.05, EXTRA_COST = 0.2;
    public static final double[] HIT_SCORE = {0, 0.35, 0.7, 1.0};

    public static final double W_MIX = 0.75, W_FIRE = 0.25;
    public static final int MAX_TICKS = 20 * 600;

    public final ForgeGame.Setup setup;
    public final int potion;
    /** 選ばれたお題の形(PATTERNS[potion] の番号)。 */
    public final int pattern;
    public int stage, time;
    /** 今注いでいる色(-1 = 注いでいない)と、押し続けた tick。 */
    public int pour = -1, pourTicks;
    /** フラスコの層(下から)。amt[k][色] = その層の色ごとの量。 */
    public final double[][] amt = new double[MAX_LAYERS][COLORS];
    public int layers;
    /** 見本の層(下から)と、見本の注ぐ順(色・量)。 */
    public final double[][] target = new double[MAX_LAYERS][COLORS];
    public int targetLayers;
    public final int[] stepColor;
    public final double[] stepAmount;
    public int dumps;
    public int fireStart = -1, extra;
    public final int[] beatAt = new int[BEATS], beatHit = new int[BEATS];
    public int lastHit = -1, lastHitTime = -100;

    public AlchGame(ForgeGame.Setup setup) {
        this.setup = setup;
        this.potion = Math.max(0, Math.min(3, setup.cells()));
        Rng r = new Rng(setup.seed() ^ 0x7F4A7C15DEECE66DL);
        pattern = setup.pattern(PATTERNS[potion].length, ForgeGame.PATTERN_SALT);
        int[] rec = PATTERNS[potion][pattern];
        stepColor = rec.clone();
        stepAmount = new double[rec.length];
        double[][] tmp = new double[MAX_LAYERS][COLORS];
        int[] n = {0};
        // 注ぐ数が多い時は 1 回の量を減らして、フラスコに入り切るようにする
        int hiAmt = Math.min(AMOUNT_MAX, (int) Math.floor(SAMPLE_FILL / rec.length)), loAmt = Math.min(AMOUNT_MIN, hiAmt - 6);
        for (int k = 0; k < rec.length; k++) {
            stepAmount[k] = loAmt + Math.floor(r.next() * (hiAmt - loAmt + 1));
            add(tmp, n, rec[k], stepAmount[k]);
        }
        for (int k = 0; k < n[0]; k++) System.arraycopy(tmp[k], 0, target[k], 0, COLORS);
        targetLayers = n[0];
        for (int k = 0; k < BEATS; k++) {
            beatAt[k] = BEAT_FIRST + k * BEAT_GAP + (int) Math.round((r.next() * 2 - 1) * BEAT_JITTER);
            beatHit[k] = -1;
        }
    }

    /** 液を注ぐ決まり: 一番上の層より軽ければ上に新しい層、同じか重ければその層に混ざる。 */
    public static void add(double[][] stack, int[] count, int color, double amount) {
        if (amount <= 0) return;
        int n = count[0];
        if (n == 0 || (WEIGHT[color] < weight(stack[n - 1]) && n < MAX_LAYERS)) {
            stack[n][0] = stack[n][1] = stack[n][2] = 0;
            stack[n][color] = amount;
            count[0] = n + 1;
        } else {
            stack[n - 1][color] += amount;
        }
    }

    /** 層の重さ(入っている一番重い色)。 */
    public static int weight(double[] layer) {
        int w = 0;
        for (int c = 0; c < COLORS; c++) if (layer[c] > 1e-9) w = Math.max(w, WEIGHT[c]);
        return w;
    }

    public static double thickness(double[] layer) {
        return layer[0] + layer[1] + layer[2];
    }

    /** 注いだら上に乗るか(false = 一番上の層に混ざる)。 */
    public boolean wouldStack(int color) {
        return layers == 0 || WEIGHT[color] < weight(amt[layers - 1]);
    }

    public double total() {
        double s = 0;
        for (int k = 0; k < layers; k++) s += thickness(amt[k]);
        return s;
    }

    public double thickTol() {
        return (THICK_TOL[Math.max(1, Math.min(3, setup.star())) - 1] + THICK_PER_SKILL * Math.max(0, setup.skill())) * setup.tight();
    }

    /** 色の許し(難しさで狭まる)。 */
    public double colorTol() {
        return COLOR_TOL * setup.tight();
    }

    public int okWindow() {
        return OK + (int) Math.floor(OK_PER_SKILL * Math.max(0, setup.skill()));
    }

    /** 今の注ぐ速さ(1 tick の量)。 */
    public double rate() {
        return Math.min(POUR_MAX, POUR_START + POUR_ACCEL * pourTicks);
    }

    /** 色の割合のずれ(0 = 同じ、1 = まるで違う)。 */
    public static double colorDist(double[] a, double[] b) {
        double ta = thickness(a), tb = thickness(b);
        if (ta <= 1e-9 || tb <= 1e-9) return 1;
        double d = 0;
        for (int c = 0; c < COLORS; c++) d += Math.abs(a[c] / ta - b[c] / tb);
        return d / 2;
    }

    /** 層 k が見本の層 k と揃っているか(色と厚みが許しの中)。 */
    public boolean layerOk(int k) {
        if (k >= layers || k >= targetLayers) return false;
        return colorDist(amt[k], target[k]) <= colorTol() && Math.abs(thickness(amt[k]) - thickness(target[k])) <= thickTol();
    }

    // ---- 案内(画面の見せ方だけに使う。点には関わらない)

    /** まだ揃っていない一番下の見本の層(全部揃っていれば targetLayers)。 */
    public int openLayer() {
        for (int k = 0; k < targetLayers; k++) if (!layerOk(k)) return k;
        return targetLayers;
    }

    /** 見本の層 k の上の縁までの量(フラスコに引く「ここまで」の線)。 */
    public double lineFor(int k) {
        double s = 0;
        for (int j = 0; j <= Math.min(k, targetLayers - 1); j++) s += thickness(target[j]);
        return s;
    }

    /** もう見本に戻せないか(捨てるしかない): 層が多すぎる・下の層が違う・一番上の層が厚すぎるか、どの色を足しても見本の色にならない。 */
    public boolean stuck() {
        return stuck(amt, layers);
    }

    /** 次に注ぐとよい色(案内の矢印。0〜2、無ければ -1)。開いている層の手本の順と量に沿い、外れていたら少し足して一番見本に近づく色。 */
    public int suggest() {
        if (stage != MIX || stuck()) return -1;
        int k = openLayer();
        if (k >= targetLayers) return -1;
        // 手本の各手が入る層(見本を作る時と同じ決まりで積む)
        double[][] st = new double[MAX_LAYERS][COLORS];
        int[] n = {0};
        double[] need = new double[COLORS];
        double[] have = layers > k ? amt[k] : new double[COLORS];
        for (int i = 0; i < stepColor.length; i++) {
            add(st, n, stepColor[i], stepAmount[i]);
            if (n[0] - 1 != k) continue;
            int c = stepColor[i];
            need[c] += stepAmount[i];
            if (have[c] < need[c] - 0.5) {
                if (tryScore(c, k) >= 0) return c;
                break;
            }
        }
        int best = -1;
        double bestScore = Double.MAX_VALUE;
        for (int c = 0; c < COLORS; c++) {
            double sc = tryScore(c, k);
            if (sc >= 0 && sc < bestScore - 1e-9) {
                bestScore = sc;
                best = c;
            }
        }
        return best;
    }

    /** 色 c を少し注いだ時の見本の層 k との色のずれ(層 k を作れなくなるなら -1)。 */
    private double tryScore(int c, int k) {
        double[][] st = new double[MAX_LAYERS][COLORS];
        for (int j = 0; j < layers; j++) st[j] = amt[j].clone();
        int[] n = {layers};
        add(st, n, c, POUR_START);
        if (n[0] != k + 1 || stuck(st, n[0])) return -1;
        return colorDist(st[k], target[k]);
    }

    private boolean stuck(double[][] st, int n) {
        if (n > targetLayers) return true;
        for (int k = 0; k + 1 < n; k++) {
            if (colorDist(st[k], target[k]) > colorTol() || Math.abs(thickness(st[k]) - thickness(target[k])) > thickTol()) return true;
        }
        if (n == 0) return false;
        int t = n - 1;
        double[] top = st[t], want = target[t];
        if (thickness(top) > thickness(want) + thickTol()) return true;
        if (colorDist(top, want) <= colorTol()) return false;
        for (int c = 0; c < COLORS; c++) {   // 混ざる色(同じか重い)を足して見本の色に届くか
            if (WEIGHT[c] < weight(top)) continue;
            double[] l = top.clone();
            for (int x = 0; x <= 60; x++) {
                if (colorDist(l, want) <= colorTol() && thickness(l) <= thickness(want) + thickTol()) return false;
                l[c] += 0.5;
            }
        }
        return true;
    }

    public void input(int type, int arg) {
        if (stage == DONE || time >= MAX_TICKS) return;
        if (stage == MIX) {
            switch (type) {
                case IN_POUR -> {
                    if (arg >= 0 && arg < COLORS && total() < CAPACITY - 1e-9 && pour != arg) {
                        pour = arg;
                        pourTicks = 0;
                    }
                }
                case IN_POUR_STOP -> pour = -1;
                case IN_DUMP -> {
                    if (layers > 0) {
                        layers = 0;
                        dumps++;
                    }
                    pour = -1;
                }
                case IN_BOTTLE -> {
                    stage = FIRE;
                    fireStart = time;
                    pour = -1;
                }
                default -> {}
            }
        } else if (stage == FIRE && type == IN_FIRE) {
            int t = time - fireStart;
            int best = -1, bestD = Integer.MAX_VALUE;
            for (int k = 0; k < BEATS; k++) {
                if (beatHit[k] >= 0) continue;
                int d = Math.abs(t - beatAt[k]);
                if (d < bestD) {
                    bestD = d;
                    best = k;
                }
            }
            if (best >= 0 && bestD <= okWindow()) {
                beatHit[best] = bestD <= JUST ? 3 : bestD <= GOOD ? 2 : 1;
                lastHit = beatHit[best];
            } else {
                extra++;
                lastHit = 0;
            }
            lastHitTime = time;
        }
    }

    public void tick() {
        if (stage == DONE || time >= MAX_TICKS) return;
        if (stage == MIX) {
            if (pour >= 0) {
                double a = Math.min(rate(), CAPACITY - total());
                if (a <= 1e-9) {
                    pour = -1;
                } else {
                    int[] n = {layers};
                    add(amt, n, pour, a);
                    layers = n[0];
                    pourTicks++;
                }
            }
        } else if (stage == FIRE) {
            int t = time - fireStart;
            for (int k = 0; k < BEATS; k++) {
                if (beatHit[k] < 0 && t > beatAt[k] + okWindow()) {
                    beatHit[k] = 0;
                    lastHit = 0;
                    lastHitTime = time;
                }
            }
            if (t > beatAt[BEATS - 1] + okWindow() + 10) stage = DONE;
        }
        time++;
    }

    /** 仕上げの光の明るさ(0〜1。拍の時に 1)。 */
    public double pulse(double t) {
        double best = 0;
        for (int k = 0; k < BEATS; k++) {
            double d = Math.abs(t - beatAt[k]);
            if (d < PULSE_TICKS) best = Math.max(best, StrictMath.cos(d / PULSE_TICKS * Math.PI / 2));
        }
        return best;
    }

    // ---- 点

    /** 層 k の点(色 半分・厚み 半分)。 */
    public double layerScore(int k) {
        if (k >= layers || k >= targetLayers) return 0;
        double tol = thickTol();
        double d = Math.abs(thickness(amt[k]) - thickness(target[k]));
        double thick = d <= tol ? 1 - 0.3 * d / tol : Math.max(0, 0.7 * (1 - (d - tol) / (2 * tol)));
        double cd = colorDist(amt[k], target[k]);
        double color = cd <= colorTol() ? 1 - 0.3 * cd / colorTol() : Math.max(0, 0.7 * (1 - (cd - colorTol()) / 0.4));
        return 0.5 * thick + 0.5 * color;
    }

    public double mixScore() {
        double s = 0;
        for (int k = 0; k < targetLayers; k++) s += layerScore(k);
        s /= Math.max(1, targetLayers);
        s -= Math.max(0, layers - targetLayers) * EXTRA_LAYER_COST + dumps * DUMP_COST;
        return Math.max(0, Math.min(1, s));
    }

    public double fireScore() {
        double s = 0;
        for (int k = 0; k < BEATS; k++) s += HIT_SCORE[Math.max(0, beatHit[k])];
        return Math.max(0, s / BEATS - extra * EXTRA_COST);
    }

    public int score() {
        double s = W_MIX * mixScore() + W_FIRE * fireScore();
        return (int) Math.round(Math.max(0, Math.min(1, s)) * 100);
    }

    // ---- 色(絵の具の混ざり方: RYB → RGB。2D・3D の絵で同じ色を使う)

    /** 層の色(0xRRGGBB)。 */
    public static int rgb(double[] layer) {
        double r = layer[RED], b = layer[BLUE], y = layer[YELLOW];
        double m = Math.max(r, Math.max(b, y));
        if (m <= 1e-9) return 0xFFFFFF;
        return ryb(r / m, y / m, b / m);
    }

    /** 単色の色。 */
    public static int pure(int color) {
        double[] l = new double[COLORS];
        l[color] = 1;
        return rgb(l);
    }

    /** RYB(0〜1)→ RGB(Gosset と Chen の立方体の補間)。 */
    public static int ryb(double r, double y, double b) {
        double[][] corner = {
                {1, 1, 1}, {1, 0, 0}, {1, 1, 0}, {1, 0.5, 0},             // 000 白・r・y・ry
                {0.163, 0.373, 0.6}, {0.5, 0, 0.5}, {0, 0.66, 0.2}, {0.2, 0.094, 0}   // b・rb・yb・ryb
        };
        int out = 0;
        for (int ch = 0; ch < 3; ch++) {
            double c000 = corner[0][ch], c100 = corner[1][ch], c010 = corner[2][ch], c110 = corner[3][ch];
            double c001 = corner[4][ch], c101 = corner[5][ch], c011 = corner[6][ch], c111 = corner[7][ch];
            double x00 = c000 * (1 - r) + c100 * r, x10 = c010 * (1 - r) + c110 * r;
            double x01 = c001 * (1 - r) + c101 * r, x11 = c011 * (1 - r) + c111 * r;
            double y0 = x00 * (1 - y) + x10 * y, y1 = x01 * (1 - y) + x11 * y;
            double v = y0 * (1 - b) + y1 * b;
            out |= (int) Math.round(Math.max(0, Math.min(1, v)) * 255) << (16 - 8 * ch);
        }
        return out;
    }

    public static AlchGame replay(ForgeGame.Setup setup, int[] log, int end) {
        AlchGame g = new AlchGame(setup);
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
