package com.mmmo.casino.pachinko;

/**
 * ピンボールの盤面と玉の動き(依頼者の指示 2026-11-26「パチンコはピンボールに変えて」「もっと凝って操作気持ちよくして」。純関数。Minecraft に頼らない)。
 * 盤面の座標は (x, y): 左下が原点、単位は模型の 1 画素(1/16 ブロック)。幅 W × 高さ H(パチンコの盤面と同じ場所)。
 * 1 tick を SUB に刻んで進める(step)。入力は「左のフリッパー LEFT・右のフリッパー RIGHT・台を揺らす NUDGE」のビット。同じ種と同じ入力の並びなら、
 * サーバーとクライアントで全く同じに動く(足し算・掛け算・割り算・平方根と StrictMath だけを使う)。
 * <ul>
 *   <li>玉は右の発射の通路から出る。通路で右を長押しすると溜まり、離すと溜まった強さで飛ぶ(LAUNCH_WAIT_SUB 待つと自動で出る)。出てから BALL_SAVE_SUB の間に落ちた玉は戻る(ボールセーブ)</li>
 *   <li>バンパー 3 つは魔物(体力 MONSTER_HP)。当てるたびに BUMPER 点、倒すと MONSTER 点。3 体とも倒すとボスが出て、当たりの穴が光る</li>
 *   <li>左の的 3 つ(TARGET 点): 3 つ揃うと倍率 +1(最大 MAX_MULT)と当たりの穴が光る</li>
 *   <li>上のレーン 3 本(LANE 点): 玉が上から通ると灯る。フリッパーを押すと灯りが左右へずれる(空いたレーンへ寄せる)。3 本とも灯るとキックバックが点き、ボールセーブも点く</li>
 *   <li>光った当たりの穴に入るとジャックポット(JACKPOT 点。マルチボール中は 2 倍)。1 つ目のジャックポットで、もう 1 つ玉が出てマルチボールになる。魔物は生き返る</li>
 *   <li>キックバック: 点いていれば、左の外の通り道に落ちた玉を 1 回だけ打ち返す</li>
 *   <li>台を揺らす: 玉が少し跳ねる。続けて揺らすと警告、もっと揺らすと TILT(その玉が落ちるまでフリッパーが効かない)</li>
 *   <li>下へ落ちると玉を 1 つ失う(マルチボール中は 1 つ落ちても続く)。BALLS 個を失うと終わり。点数はいつも倍率を掛ける</li>
 * </ul>
 * 起きた事は出来事の輪(ev*)に書く(クライアントの光・火花・浮かぶ点数・音・字)。形・点数・物の強さは私の判断の初期値(GameTest の自動の打ち手で払い戻しの割合を確かめる)。
 */
public final class PinballBoard {

    public static final double W = 28, H = 23;
    /** 1 tick を刻む数と、1 刻みの秒。 */
    public static final int SUB = 16;
    public static final double DT = 1.0 / (20.0 * SUB);
    /** 入力のビット。 */
    public static final int LEFT = 1, RIGHT = 2, NUDGE = 4;
    /** 玉の半径、盤面の傾きの重さ(画素 / 秒²)、速さの上限(画素 / 秒)、同時の玉の数。 */
    public static final double BALL = 0.5, GRAVITY = 34, MAX_SPEED = 108;
    public static final int MAX_BALLS = 2;
    /** 壁の跳ね返り・擦れ、フリッパーの跳ね返り、玉どうしの跳ね返り。 */
    public static final double WALL_E = 0.5, WALL_F = 0.985, FLIP_E = 0.3, BALL_E = 0.9;
    /** 遊ぶ所の真ん中の x、発射の通路(内の壁の x・外の壁の x・内の壁の上の端)。 */
    public static final double CX = 12.8, LANE_IN = 25.3, LANE_OUT = 27.7, LANE_TOP = 16.5, PLUNGER_Y = 0.5;
    /** 外の通り道(左の壁から内の導きの頭まで。右は折り返し)と、導きの頭の柱の半径。 */
    public static final double OUTLANE = 1.7, POST_R = 0.35;
    /** フリッパー: 支点(左。右は CX で折り返す)、長さ、太さ、休みと上げた角度(度。水平から上が正)、振る速さ(ラジアン / 秒)。 */
    public static final double FLIP_PX = CX - 5.0, FLIP_PY = 3.6, FLIP_LEN = 4.3, FLIP_R = 0.42, FLIP_REST = -26, FLIP_UP = 30, FLIP_SPEED = 28;
    /** 発射の強さ(画素 / 秒。溜め 0〜1 の間)と溜め切るまで・自動で出るまで(刻み)。 */
    public static final double LAUNCH_MIN = 36, LAUNCH_MAX = 52;
    public static final int CHARGE_SUB = 20 * SUB, LAUNCH_WAIT_SUB = 12 * 20 * SUB;
    /** バンパーとスリングショットの弾く速さ(画素 / 秒)。 */
    public static final double BUMPER_KICK = 40, SLING_KICK = 34;
    /** 当たりの穴: 中心・吸い寄せる半径と強さ・入る半径と速さ・吐き出す速さ。止まる長さと吐き出した後に吸わない長さ(刻み)。 */
    public static final double SAUCER_X = CX, SAUCER_Y = 19.4, SAUCER_PULL_R = 1.4, SAUCER_PULL = 70, SAUCER_R = 0.6, SAUCER_SPEED = 38, EJECT = 30;
    public static final int SAUCER_HOLD_SUB = 24 * SUB, SAUCER_COOL_SUB = 30 * SUB;
    /** 上のレーン: 真ん中の x 3 つ、柱の高さ、通ったと数える高さ。 */
    public static final double[] LANE_XS = {5.0, 7.5, 10.0};
    public static final double LANE_POST_Y = 21.0, LANE_LINE_Y = 20.6;
    /** キックバックの打ち返す速さ、ボールセーブの長さ(刻み。発射の後・レーンが揃った後)。 */
    public static final double KICKBACK = 58;
    public static final int BALL_SAVE_SUB = 6 * 20 * SUB, LANES_SAVE_SUB = 8 * 20 * SUB;
    /** 揺らす: 玉が跳ねる速さ、1 回の揺れの重さ、警告と TILT の境、重さが 1 減る刻み。 */
    public static final double NUDGE_UP = 10, NUDGE_SIDE = 6;
    public static final int NUDGE_COST = 100, TILT_WARN = 140, TILT_LIMIT = 260, TILT_DECAY_SUB = 8;
    /** 玉の数、玉を失ってから次が出るまで(刻み)、倍率の上限、魔物の体力。 */
    public static final int BALLS = 3, DRAIN_WAIT_SUB = 20 * SUB, MAX_MULT = 5, MONSTER_HP = 6;
    /** 点数(倍率を掛ける前)。 */
    public static final int BUMPER = 100, DEAD_BUMPER = 10, MONSTER = 3000, SLING = 10, TARGET = 500, TARGETS_DONE = 2000, LANE = 300, LANES_DONE = 3000,
            SAUCER = 1000, JACKPOT = 20000;
    /** 動かない玉を揺らすまで(刻み)。 */
    public static final int STUCK_SUB = 8 * 20 * SUB;

    /** 出来事の種類(ev*)。 */
    public static final int EV_BUMPER = 1, EV_SLING = 2, EV_TARGET = 3, EV_TARGETS_DONE = 4, EV_LANE = 5, EV_LANES_DONE = 6, EV_MONSTER = 7, EV_BOSS = 8,
            EV_SAUCER = 9, EV_JACKPOT = 10, EV_MULTIBALL = 11, EV_SAVE = 12, EV_KICKBACK = 13, EV_NUDGE = 14, EV_TILT_WARN = 15, EV_TILT = 16, EV_DRAIN = 17,
            EV_LAUNCH = 18, EV_FLIP = 19, EV_POST = 20;
    public static final int EV_MAX = 64;

    /** 壁(x0, y0, x1, y1)。玉は両側から当たる。 */
    public static final double[][] WALLS = {
            {0.3, -2, 0.3, 17.5}, {0.3, 17.5, 4.5, 22.5}, {4.5, 22.5, 23.5, 22.5}, {23.5, 22.5, LANE_OUT, 18.3}, {LANE_OUT, 18.3, LANE_OUT, PLUNGER_Y},
            {LANE_IN, PLUNGER_Y, LANE_OUT, PLUNGER_Y}, {LANE_IN, -2, LANE_IN, LANE_TOP},
            // 下の導き(内の通り道からフリッパーの支点へ)。壁との間は外の通り道(落ちると玉を失う)
            {OUTLANE, 8.4, FLIP_PX - 0.3, FLIP_PY + 0.3}, {2 * CX - OUTLANE, 8.4, 2 * CX - FLIP_PX + 0.3, FLIP_PY + 0.3},
            // スリングショットの後ろの壁(左・右)
            {2.4, 8.0, 2.4, 11.6}, {2.4, 8.0, 6.4, 6.4}, {2 * CX - 2.4, 8.0, 2 * CX - 2.4, 11.6}, {2 * CX - 2.4, 8.0, 2 * CX - 6.4, 6.4}};
    /** スリングショットの弾く面(左・右)。下の導きとの間は玉が通る(外の通り道からフリッパーへ)。 */
    public static final double[][] SLINGS = {{2.4, 11.6, 6.4, 6.4}, {2 * CX - 2.4, 11.6, 2 * CX - 6.4, 6.4}};
    /** 発射の通路の上の一方通行の扉(上へ出る玉は通し、上から落ちてくる玉は遊ぶ所へ返す)。 */
    public static final double[] GATE = {LANE_IN, LANE_TOP, LANE_OUT, LANE_TOP + 1.6};
    /** 柱(x, y, 半径): 導きの頭 2 つと、上のレーンの仕切り 4 つ。 */
    public static final double[][] POSTS = {{OUTLANE, 8.4, POST_R}, {2 * CX - OUTLANE, 8.4, POST_R},
            {LANE_XS[0] - 1.25, LANE_POST_Y, 0.3}, {LANE_XS[1] - 1.25, LANE_POST_Y, 0.3}, {LANE_XS[2] - 1.25, LANE_POST_Y, 0.3}, {LANE_XS[2] + 1.25, LANE_POST_Y, 0.3}};
    /** バンパー(x, y, 半径)。 */
    public static final double[][] BUMPERS = {{8.4, 15.4, 1.3}, {17.2, 15.4, 1.3}, {12.8, 12.2, 1.3}};
    /** 左の的(x0, y0, x1, y1。左の壁の前)。 */
    public static final double[][] TARGETS = {{0.9, 11.0, 0.9, 12.4}, {0.9, 13.0, 0.9, 14.4}, {0.9, 15.0, 0.9, 16.4}};

    private PinballBoard() {}

    /** 玉 1 つ。 */
    public static final class Ball {
        public double x, y, vx, vy, px, py;
        public boolean live, inPlay;
        /** 当たりの穴に止まっている残り・動かない長さ(刻み)。 */
        public int hold, still;
    }

    /** 1 回の遊び(玉 BALLS 個)の様子。 */
    public static final class Game {
        public final Ball[] balls = {new Ball(), new Ball()};
        /** フリッパーの角度(度。左右とも水平から上が正)と、今の角速度(ラジアン / 秒。上げる向きが正)、最後に強く打った刻み。 */
        public double angL = FLIP_REST, angR = FLIP_REST, wL, wR;
        public int flipAtL = -9999, flipAtR = -9999;
        public long score;
        public int mult = 1, ballsLeft = BALLS, ball = 1, targets, lanes, t, charge, lastInput;
        public final int[] hp = {MONSTER_HP, MONSTER_HP, MONSTER_HP};
        public boolean bossLit, kickback, multiball, tilted, over, saveArmed, pendingMulti;
        /** 刻み: 玉を失ってから次が出るまで・吐き出した後に吸わない・通路で待っている・ボールセーブの終わり・揺れの重さ。 */
        public int drainWait, saucerCool, laneWait, saveUntil, tilt;
        /** 当たった数と最後の刻み(クライアントの光)。 */
        public final int[] bumperHits = new int[BUMPERS.length], bumperAt = {-9999, -9999, -9999};
        public int slingHits, targetHits, saucerHits, jackpots, drains, launches, slingAt = -9999, targetAt = -9999, jackpotAt = -9999;
        /** 出来事の輪: 種類・刻み・場所・値(点数など)。evSeq = これまでの数(evSeq % EV_MAX が次に書く所)。 */
        public final int[] evKind = new int[EV_MAX], evT = new int[EV_MAX], evVal = new int[EV_MAX];
        public final float[] evX = new float[EV_MAX], evY = new float[EV_MAX];
        public int evSeq;
        private long rng;

        double rand() {
            rng = rng * 6364136223846793005L + 1442695040888963407L;
            return (rng >>> 11) * 0x1.0p-53;
        }

        /** 遊ぶ所にある玉の数。 */
        public int liveBalls() {
            int n = 0;
            for (Ball b : balls) if (b.live) n++;
            return n;
        }
    }

    public static Game start(long seed) {
        Game g = new Game();
        g.rng = seed ^ 0x5DEECE66DL;
        toLane(g, g.balls[0]);
        return g;
    }

    private static void event(Game g, int kind, double x, double y, long val) {
        int i = g.evSeq++ % EV_MAX;
        g.evKind[i] = kind;
        g.evT[i] = g.t;
        g.evX[i] = (float) x;
        g.evY[i] = (float) y;
        g.evVal[i] = (int) Math.min(Integer.MAX_VALUE, val);
    }

    private static long add(Game g, int points) {
        long p = (long) points * g.mult;
        g.score += p;
        return p;
    }

    private static void toLane(Game g, Ball b) {
        b.x = b.px = (LANE_IN + LANE_OUT) / 2;
        b.y = b.py = PLUNGER_Y + BALL;
        b.vx = b.vy = 0;
        b.live = true;
        b.inPlay = false;
        b.hold = b.still = 0;
        g.charge = 0;
        g.laneWait = 0;
        g.saveArmed = true;
    }

    /** 玉が発射の通路で待っているか(1 つ目の玉)。 */
    public static boolean ready(Game g) {
        Ball b = g.balls[0];
        return !g.over && g.drainWait == 0 && b.live && !b.inPlay && b.x > LANE_IN && b.y < PLUNGER_Y + BALL + 0.8;
    }

    /** 1 刻み進める。input = LEFT・RIGHT・NUDGE のビット。 */
    public static void step(Game g, int input) {
        if (g.over) return;
        g.t++;
        for (Ball b : g.balls) {
            b.px = b.x;
            b.py = b.y;
        }
        int pressed = input & ~g.lastInput;
        flippers(g, g.tilted ? 0 : input);
        // フリッパーを押すと、上のレーンの灯りがずれる(左 = 左へ、右 = 右へ)
        if (!g.tilted && (pressed & LEFT) != 0) g.lanes = (g.lanes >> 1 | (g.lanes & 1) << 2) & 7;
        if (!g.tilted && (pressed & RIGHT) != 0) g.lanes = (g.lanes << 1 | g.lanes >> 2) & 7;
        // 揺らす
        if (g.t % TILT_DECAY_SUB == 0 && g.tilt > 0) g.tilt--;
        if ((pressed & NUDGE) != 0 && !g.tilted && g.drainWait == 0) {
            g.tilt += NUDGE_COST;
            for (Ball b : g.balls) {
                if (!b.live || !b.inPlay || b.hold > 0) continue;
                b.vy += NUDGE_UP;
                b.vx += (g.rand() - 0.5) * 2 * NUDGE_SIDE;
            }
            event(g, EV_NUDGE, CX, H / 2, g.tilt);
            if (g.tilt > TILT_LIMIT) {
                g.tilted = true;
                event(g, EV_TILT, CX, H / 2, 0);
            } else if (g.tilt > TILT_WARN) {
                event(g, EV_TILT_WARN, CX, H / 2, 0);
            }
        }
        // 玉を失った後の待ち
        if (g.drainWait > 0) {
            if (--g.drainWait == 0) toLane(g, g.balls[0]);
            g.lastInput = input;
            return;
        }
        // 発射の通路: 右を押している間は溜め、離すと飛ぶ。待ちすぎると自動で出る
        Ball lane = g.balls[0];
        boolean waiting = ready(g) && Math.abs(lane.vy) < 3;
        if (waiting) {
            boolean right = (input & RIGHT) != 0, wasRight = (g.lastInput & RIGHT) != 0;
            if (right) g.charge = Math.min(CHARGE_SUB, g.charge + 1);
            g.laneWait++;
            if ((!right && wasRight && g.charge > 0) || g.laneWait > LAUNCH_WAIT_SUB) {
                double c = g.laneWait > LAUNCH_WAIT_SUB && g.charge == 0 ? 0.7 : g.charge / (double) CHARGE_SUB;
                lane.vy = LAUNCH_MIN + (LAUNCH_MAX - LAUNCH_MIN) * c;
                g.charge = 0;
                g.laneWait = 0;
                g.launches++;
                if (g.saveArmed) {
                    g.saveUntil = Math.max(g.saveUntil, g.t + BALL_SAVE_SUB);
                    g.saveArmed = false;
                }
                event(g, EV_LAUNCH, lane.x, lane.y, (long) (c * 100));
                waiting = false;
            } else {
                lane.vy = 0;
                lane.y = PLUNGER_Y + BALL;
                lane.px = lane.x;
                lane.py = lane.y;
            }
        }
        g.lastInput = input;
        if (g.saucerCool > 0) g.saucerCool--;
        for (Ball b : g.balls) {
            if (!b.live || (b == lane && waiting)) continue;
            move(g, b);
            if (g.over) return;
        }
        // 玉どうし
        Ball a = g.balls[0], c = g.balls[1];
        if (a.live && c.live && a.hold == 0 && c.hold == 0) {
            double dx = c.x - a.x, dy = c.y - a.y, d2 = dx * dx + dy * dy, min = 2 * BALL;
            if (d2 < min * min && d2 > 1e-12) {
                double d = Math.sqrt(d2), nx = dx / d, ny = dy / d, push = (min - d) / 2;
                a.x -= nx * push;
                a.y -= ny * push;
                c.x += nx * push;
                c.y += ny * push;
                double rel = (c.vx - a.vx) * nx + (c.vy - a.vy) * ny;
                if (rel < 0) {
                    double j = -(1 + BALL_E) * rel / 2;
                    a.vx -= j * nx;
                    a.vy -= j * ny;
                    c.vx += j * nx;
                    c.vy += j * ny;
                }
            }
        }
    }

    /** 玉 1 つを 1 刻み動かす(当たり・レーン・キックバック・当たりの穴・落ちる)。 */
    private static void move(Game g, Ball b) {
        // 当たりの穴に止まっている
        if (b.hold > 0) {
            b.x = SAUCER_X;
            b.y = SAUCER_Y;
            if (--b.hold == 0) {
                g.saucerCool = SAUCER_COOL_SUB;
                double side = g.rand() < 0.5 ? -1 : 1, a = side * (0.35 + 0.5 * g.rand());
                eject(b, a);
                // マルチボール: もう 1 つの玉を反対へ吐き出す
                if (g.pendingMulti) {
                    g.pendingMulti = false;
                    Ball o = g.balls[b == g.balls[0] ? 1 : 0];
                    if (!o.live) {
                        o.live = true;
                        o.inPlay = true;
                        o.hold = o.still = 0;
                        o.x = o.px = SAUCER_X;
                        o.y = o.py = SAUCER_Y;
                        eject(o, -a);
                        g.multiball = true;
                    }
                }
            }
            return;
        }
        b.vy -= GRAVITY * DT;
        double dx = b.x - SAUCER_X, dy = b.y - SAUCER_Y, d2 = dx * dx + dy * dy;
        if (g.saucerCool == 0 && d2 < SAUCER_PULL_R * SAUCER_PULL_R && d2 > 1e-9) {
            double d = Math.sqrt(d2);
            b.vx -= dx / d * SAUCER_PULL * DT;
            b.vy -= dy / d * SAUCER_PULL * DT;
        }
        double sp = Math.sqrt(b.vx * b.vx + b.vy * b.vy);
        if (sp > MAX_SPEED) {
            b.vx *= MAX_SPEED / sp;
            b.vy *= MAX_SPEED / sp;
        }
        b.x += b.vx * DT;
        b.y += b.vy * DT;
        if (b.x < LANE_IN - BALL || b.y > LANE_TOP + BALL) b.inPlay = true;
        if (b.x > LANE_IN && b.y < LANE_TOP && b.inPlay && b.vy < 0) b.inPlay = false;   // 通路へ戻った玉はもう一度打てる
        collide(g, b);
        // 上のレーン: 上から通ると灯る
        if (b.py >= LANE_LINE_Y && b.y < LANE_LINE_Y) {
            for (int i = 0; i < LANE_XS.length; i++) {
                if (Math.abs(b.x - LANE_XS[i]) > 1.0 || (g.lanes & 1 << i) != 0) continue;
                g.lanes |= 1 << i;
                event(g, EV_LANE, LANE_XS[i], LANE_LINE_Y, add(g, LANE));
                if (g.lanes == 7) {
                    g.lanes = 0;
                    g.kickback = true;
                    g.saveUntil = Math.max(g.saveUntil, g.t + LANES_SAVE_SUB);
                    event(g, EV_LANES_DONE, CX, LANE_LINE_Y, add(g, LANES_DONE));
                }
            }
        }
        // キックバック(左の外の通り道)
        if (g.kickback && b.x < OUTLANE - 0.3 && b.y < 6.5 && b.y > 2.0 && b.vy < 0) {
            b.vy = KICKBACK;
            b.vx = 1.5;
            g.kickback = false;
            event(g, EV_KICKBACK, b.x, b.y, 0);
        }
        // 当たりの穴
        dx = b.x - SAUCER_X;
        dy = b.y - SAUCER_Y;
        if (g.saucerCool == 0 && dx * dx + dy * dy < SAUCER_R * SAUCER_R && b.vx * b.vx + b.vy * b.vy < SAUCER_SPEED * SAUCER_SPEED && !otherHeld(g, b)) {
            b.vx = b.vy = 0;
            b.hold = SAUCER_HOLD_SUB;
            g.saucerHits++;
            if (g.bossLit) {
                long p = add(g, g.multiball ? JACKPOT * 2 : JACKPOT);
                g.bossLit = false;
                g.jackpots++;
                g.jackpotAt = g.t;
                event(g, EV_JACKPOT, SAUCER_X, SAUCER_Y, p);
                for (int i = 0; i < g.hp.length; i++) g.hp[i] = MONSTER_HP;
                if (!g.multiball && g.liveBalls() < MAX_BALLS) {
                    g.pendingMulti = true;
                    event(g, EV_MULTIBALL, SAUCER_X, SAUCER_Y, 0);
                }
            } else {
                event(g, EV_SAUCER, SAUCER_X, SAUCER_Y, add(g, SAUCER));
            }
        }
        // 動かない玉を揺らす
        if (b.vx * b.vx + b.vy * b.vy < 0.5 && b.inPlay) {
            if (++b.still > STUCK_SUB) {
                b.vx = (g.rand() - 0.5) * 20;
                b.vy = 10;
                b.still = 0;
            }
        } else {
            b.still = 0;
        }
        // 落ちた
        if (b.y < -1.0) drain(g, b);
    }

    private static boolean otherHeld(Game g, Ball b) {
        for (Ball o : g.balls) if (o != b && o.live && o.hold > 0) return true;
        return false;
    }

    private static void eject(Ball b, double a) {
        b.vx = EJECT * StrictMath.sin(a);
        b.vy = -EJECT * StrictMath.cos(a);
        b.x += b.vx * DT * 4;
        b.y += b.vy * DT * 4;
    }

    private static void drain(Game g, Ball b) {
        // ボールセーブ(マルチボールの間は効かない)
        if (g.t < g.saveUntil && !g.multiball) {
            event(g, EV_SAVE, CX, 1.0, 0);
            g.saveUntil = 0;
            b.live = false;
            toLane(g, g.balls[0]);
            g.saveArmed = false;
            return;
        }
        b.live = false;
        event(g, EV_DRAIN, b.x, 0, 0);
        if (g.liveBalls() > 0) {
            // マルチボールの終わり。残った玉を 1 つ目にする(発射の通路の玉は 1 つ目)
            g.multiball = false;
            if (!g.balls[0].live) {
                copy(g.balls[1], g.balls[0]);
                g.balls[1].live = false;
            }
            return;
        }
        g.drains++;
        g.ballsLeft--;
        g.tilted = false;
        g.tilt = 0;
        g.multiball = false;
        g.pendingMulti = false;
        if (g.ballsLeft <= 0) {
            g.over = true;
            return;
        }
        g.ball++;
        g.drainWait = DRAIN_WAIT_SUB;
        Ball first = g.balls[0];
        first.x = first.px = (LANE_IN + LANE_OUT) / 2;
        first.y = first.py = -5;
        first.vx = first.vy = 0;
    }

    private static void copy(Ball from, Ball to) {
        to.x = from.x;
        to.y = from.y;
        to.vx = from.vx;
        to.vy = from.vy;
        to.px = from.px;
        to.py = from.py;
        to.live = from.live;
        to.inPlay = from.inPlay;
        to.hold = from.hold;
        to.still = from.still;
    }

    private static void flippers(Game g, int input) {
        double maxStep = FLIP_SPEED * DT * 180 / Math.PI;
        double[] l = swing(g.angL, (input & LEFT) != 0, maxStep), r = swing(g.angR, (input & RIGHT) != 0, maxStep);
        g.angL = l[0];
        g.wL = l[1];
        g.angR = r[0];
        g.wR = r[1];
    }

    private static double[] swing(double ang, boolean up, double maxStep) {
        double target = up ? FLIP_UP : FLIP_REST, d = target - ang;
        if (Math.abs(d) <= maxStep) return new double[] {target, d / DT * Math.PI / 180};
        double s = d > 0 ? maxStep : -maxStep;
        return new double[] {ang + s, s / DT * Math.PI / 180};
    }

    /** フリッパーの先(左 = side 0、右 = 1)。 */
    public static double[] tip(Game g, int side) {
        double a = (side == 0 ? g.angL : g.angR) * Math.PI / 180, c = StrictMath.cos(a) * FLIP_LEN, s = StrictMath.sin(a) * FLIP_LEN;
        return side == 0 ? new double[] {FLIP_PX + c, FLIP_PY + s} : new double[] {2 * CX - FLIP_PX - c, FLIP_PY + s};
    }

    private static void collide(Game g, Ball b) {
        for (double[] w : WALLS) segment(b, w, WALL_E, false);
        // 一方通行の扉: 扉の上にいて下りている玉だけ当たる
        double gx = GATE[2] - GATE[0], gy = GATE[3] - GATE[1], side = gx * (b.y - GATE[1]) - gy * (b.x - GATE[0]);
        if (side > 0 && b.vy < 0) segment(b, GATE, WALL_E, false);
        for (double[] s : SLINGS) {
            if (!segment(b, s, WALL_E, true)) continue;
            g.slingHits++;
            g.slingAt = g.t;
            event(g, EV_SLING, b.x, b.y, add(g, SLING));
        }
        for (int i = 0; i < TARGETS.length; i++) {
            if (!segment(b, TARGETS[i], WALL_E, false)) continue;
            g.targetHits++;
            g.targetAt = g.t;
            if ((g.targets & 1 << i) != 0) continue;
            g.targets |= 1 << i;
            event(g, EV_TARGET, TARGETS[i][0], (TARGETS[i][1] + TARGETS[i][3]) / 2, add(g, TARGET));
            if (g.targets == (1 << TARGETS.length) - 1) {
                long p = add(g, TARGETS_DONE);
                g.mult = Math.min(MAX_MULT, g.mult + 1);
                g.bossLit = true;
                g.targets = 0;
                event(g, EV_TARGETS_DONE, 2.5, 13.7, p);
            }
        }
        for (int i = 0; i < BUMPERS.length; i++) {
            double[] c = BUMPERS[i];
            if (!circle(b, c, -1, BUMPER_KICK)) continue;
            g.bumperHits[i]++;
            g.bumperAt[i] = g.t;
            if (g.hp[i] > 0) {
                g.hp[i]--;
                event(g, EV_BUMPER, c[0], c[1], add(g, BUMPER));
                if (g.hp[i] == 0) {
                    event(g, EV_MONSTER, c[0], c[1], add(g, MONSTER));
                    if (g.hp[0] == 0 && g.hp[1] == 0 && g.hp[2] == 0) {
                        g.bossLit = true;
                        event(g, EV_BOSS, SAUCER_X, SAUCER_Y, 0);
                    }
                }
            } else {
                event(g, EV_BUMPER, c[0], c[1], add(g, DEAD_BUMPER));
            }
        }
        for (double[] p : POSTS) if (circle(b, p, 0.7, 0)) event(g, EV_POST, b.x, b.y, 0);
        flipper(g, b, 0);
        flipper(g, b, 1);
    }

    /** 玉と円(e = 跳ね返り。負ならバンパー: 外向きの速さを kick まで上げる)。当たったら true(跳ね返りは強く当たった時だけ)。 */
    private static boolean circle(Ball b, double[] c, double e, double kick) {
        double dx = b.x - c[0], dy = b.y - c[1], d2 = dx * dx + dy * dy, min = c[2] + BALL;
        if (d2 >= min * min || d2 < 1e-12) return false;
        double d = Math.sqrt(d2), nx = dx / d, ny = dy / d, vn = b.vx * nx + b.vy * ny;
        b.x = c[0] + nx * min;
        b.y = c[1] + ny * min;
        if (e < 0) {
            if (vn < kick) {
                b.vx += (kick - vn) * nx;
                b.vy += (kick - vn) * ny;
            }
            return true;
        }
        if (vn >= 0) return false;
        b.vx -= (1 + e) * vn * nx;
        b.vy -= (1 + e) * vn * ny;
        return vn < -8;
    }

    /** 玉と線の当たり。kick = スリングショット(当たると面の向きへ弾く)。当たったら true。 */
    private static boolean segment(Ball b, double[] s, double e, boolean kick) {
        double ax = s[0], ay = s[1], bx = s[2], by = s[3], ex = bx - ax, ey = by - ay, len2 = ex * ex + ey * ey;
        double u = len2 < 1e-12 ? 0 : ((b.x - ax) * ex + (b.y - ay) * ey) / len2;
        u = u < 0 ? 0 : u > 1 ? 1 : u;
        double cx = ax + ex * u, cy = ay + ey * u, dx = b.x - cx, dy = b.y - cy, d2 = dx * dx + dy * dy;
        if (d2 >= BALL * BALL || d2 < 1e-12) return false;
        double d = Math.sqrt(d2), nx = dx / d, ny = dy / d;
        b.x = cx + nx * BALL;
        b.y = cy + ny * BALL;
        double vn = b.vx * nx + b.vy * ny, tx = -ny, ty = nx, vt = b.vx * tx + b.vy * ty;
        if (kick) {
            if (vn >= -4) return false;
            double out = Math.max(-vn * e, SLING_KICK);
            b.vx = tx * vt * WALL_F + nx * out;
            b.vy = ty * vt * WALL_F + ny * out;
            return true;
        }
        if (vn >= 0) return false;
        b.vx = tx * vt * WALL_F - nx * vn * e;
        b.vy = ty * vt * WALL_F - ny * vn * e;
        return true;
    }

    /** 玉とフリッパー(支点から先までの太さ FLIP_R の棒。動いている面の速さを足して跳ね返す)。 */
    private static void flipper(Game g, Ball b, int side) {
        double pxv = side == 0 ? FLIP_PX : 2 * CX - FLIP_PX, pyv = FLIP_PY;
        double[] t = tip(g, side);
        double ex = t[0] - pxv, ey = t[1] - pyv, len2 = ex * ex + ey * ey;
        double u = ((b.x - pxv) * ex + (b.y - pyv) * ey) / len2;
        u = u < 0 ? 0 : u > 1 ? 1 : u;
        double cx = pxv + ex * u, cy = pyv + ey * u, dx = b.x - cx, dy = b.y - cy, d2 = dx * dx + dy * dy, min = BALL + FLIP_R;
        if (d2 >= min * min || d2 < 1e-12) return;
        double d = Math.sqrt(d2), nx = dx / d, ny = dy / d;
        b.x = cx + nx * min;
        b.y = cy + ny * min;
        // 面の速さ = 角速度 × 支点からの腕(左は反時計回りが上げ、右は時計回りが上げ)
        double w = side == 0 ? g.wL : -g.wR, rx = cx - pxv, ry = cy - pyv;
        double fvx = -w * ry, fvy = w * rx;
        double rvx = b.vx - fvx, rvy = b.vy - fvy, vn = rvx * nx + rvy * ny;
        if (vn >= 0) return;
        rvx -= (1 + FLIP_E) * vn * nx;
        rvy -= (1 + FLIP_E) * vn * ny;
        b.vx = fvx + rvx;
        b.vy = fvy + rvy;
        // 振っている面で強く打った時だけ、光と音の出来事
        double hit = Math.abs(w) * Math.sqrt(rx * rx + ry * ry);
        if (hit > 20) {
            if (side == 0) g.flipAtL = g.t;
            else g.flipAtR = g.t;
            event(g, EV_FLIP, cx, cy, (long) hit);
        }
    }

    /** 1 回の遊びのコインと、点数からの払い戻し。 */
    public static final int GAME_COINS = 10, SCORE_PER_COIN = 5700;   // 2026-11-27: 6000 → 5700(払い戻し約 5 % 増し。「全体的にもう少し勝ちやすく」)
    /** 1 回の払い戻しの上限(コイン。2026-11-26 の総点検: 先の動きを試すずるで稼げる量を抑える。人に近い打ち手ではまず届かない)。 */
    public static final long MAX_PAYOUT = 300;

    public static long payout(long score) {
        return Math.min(MAX_PAYOUT, score / SCORE_PER_COIN);
    }
}
