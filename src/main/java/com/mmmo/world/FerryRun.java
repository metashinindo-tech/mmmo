package com.mmmo.world;

import java.util.ArrayList;
import java.util.List;

/**
 * 灰の湖を渡る舟のミニゲームの中身(純関数の状態。tick ごとに step。世界・実体・演出は AshFerry)。
 * 依頼者の決定 2026-11-30: 舟は自動で本島へ進む。A/D の舵で灰呑みの突き上げ(水面の赤い輪)を避け、後ろから追って来たら右クリックの灯で退ける(灯の油は限りあり)。
 * 失敗したら渡し場へ戻る(罰なし)。依頼者の指示「ミニゲームの演出を凝って、ハラハラドキドキさせるように」。
 * <p>
 * 座標: along = 渡し場からの進んだ距離(0〜length)、side = 線からの横のずれ(−LANE〜LANE。正 = 舟の左)。
 * 流れ(tick): 出る → 遠くで背が浮く(見せるだけ)→ 舟の下を通る(見せるだけ)→ 突き上げ 1 → 追いかけて来る突き上げ 3 → 追跡 1(灯の練習)
 * → 真下 → 突き上げの列 → 追跡 2 と突き上げ → 真下 → 最後の追い込み(舟が速く漕ぐ。灯で間を保つ)→ 着く(最後の大口は舟の後ろで閉じる)。
 */
public final class FerryRun {

    // ---- 数値(私の判断の初期値)

    /** 進む速さ(ブロック/tick)、出る時の加速の tick、最後の追い込みの速さの倍率と始まる所(長さの割合)。 */
    public static final double SPEED = 0.28, SURGE = 1.55, FINAL_AT = 0.86;
    public static final int DEPART = 40;
    /** 横の幅、舵の加速・最高・減り。 */
    public static final double LANE = 13, STEER_ACC = 0.09, STEER_MAX = 0.5, STEER_DRAG = 0.8;
    /** 灯の油: 掲げている間に減る量・下ろした時に戻る量(1 tick)・掲げられる最低。 */
    public static final double OIL_DRAIN = 1 / 55.0, OIL_FILL = 1 / 200.0, OIL_MIN = 0.06;
    /** 突き上げの輪の半径・当たりの余白、真下の輪の半径(灰呑みの口の大きさ: 描画 9 倍の頭は半径 6 ほど)。 */
    public static final double ERUPT_R = 6.5, UNDER_R = 7.5, HIT_PAD = 0.8;
    /** 追跡: 始めの距離・詰める速さ・灯で押し返す速さ・灯が届く距離・退けるのに要る照らす tick・捕まる距離。 */
    public static final double CHASE_FROM = 34, CHASE_CLOSE = 0.2, CHASE_PUSH = 0.35, LIGHT_REACH = 26, CAUGHT = 5;
    public static final int REPEL_TICKS = 24;
    /** 最後の追い込み: 始めの距離・詰める速さ・灯で押し返す速さ。 */
    public static final double FINAL_FROM = 17, FINAL_CLOSE = 0.12, FINAL_PUSH = 0.16;

    /** 突き上げ(at = 予兆を出す tick、ticks = 予兆の長さ、off = 舟からの横のずれ、under = 真下)。 */
    public record Erupt(int at, int ticks, double off, boolean under) {}

    /** 追跡(at = 始まる tick、len = 退けなくても潜って去るまでの tick)。 */
    public record Chase(int at, int len) {}

    public static final List<Erupt> ERUPTS = List.of(
            new Erupt(220, 40, 0, false),
            new Erupt(300, 38, 0, false), new Erupt(342, 36, 0, false), new Erupt(382, 34, 0, false),
            new Erupt(640, 32, 0, true),
            // 二つ並びの輪(片側だけ空く): 右 → 左と縫って抜ける
            new Erupt(700, 36, 0, false), new Erupt(700, 36, -13, false), new Erupt(744, 34, 0, false), new Erupt(744, 34, 13, false),
            new Erupt(845, 36, 0, false), new Erupt(892, 34, 0, false),
            new Erupt(960, 30, 0, true));
    public static final List<Chase> CHASES = List.of(new Chase(440, 170), new Chase(800, 150));
    /** 見せるだけの出来事: 遠くで背が浮く・舟の下を通る(tick)。 */
    public static final int BREACH_AT = 70, PASS_AT = 140;

    // ---- 起きた事(AshFerry が演出に変える)

    public enum Kind {
        /** 遠くで背が浮く(見せるだけ)。 */
        BREACH,
        /** 舟の真下を通る(見せるだけ。舟が揺れる)。 */
        PASS,
        /** 突き上げの予兆(輪)。 */
        WARN,
        /** 突き上げ(当たらなかった)。 */
        ERUPT,
        /** 追跡が始まる。 */
        CHASE,
        /** 灯で退けた。 */
        REPEL,
        /** 追跡を退けずに逃げ切った(潜って去る)。 */
        CHASE_END,
        /** 最後の追い込みが始まる。 */
        FINAL,
        /** 着いた(最後の大口は舟の後ろで閉じる)。 */
        ARRIVE,
        /** 呑まれた。 */
        FAIL
    }

    /** 起きた事。along・side = 場所(輪の真ん中など)、r = 半径、ticks = 予兆の長さ、under = 真下、cause = 失敗の理由(0 輪・1 追跡・2 最後)。 */
    public record Event(Kind kind, double along, double side, double r, int ticks, boolean under, int cause) {}

    /** 出ている予兆(発動を待つ輪)。 */
    public record Warn(double along, double side, double r, int fireAt, boolean under) {}

    // ---- 状態

    public final double length;
    public int tick;
    public double along, side, sideVel, oil = 1, roll;
    public boolean lantern;
    /** 追跡の距離(追っていなければ負)、照らした tick、最後の追い込み中か。 */
    public double chaseDist = -1;
    public int lit, chaseEnd;
    public boolean chasing, last;
    public final List<Warn> warns = new ArrayList<>();
    public boolean failed, arrived;

    public FerryRun(double length) {
        this.length = length;
    }

    /** 今の速さ。 */
    public double speed() {
        double k = Math.min(1, tick / (double) DEPART);
        return SPEED * k * (last ? SURGE : 1);
    }

    /** 進み具合(0〜1)。 */
    public double progress() {
        return Math.min(1, along / length);
    }

    /** 灯を掲げているか(油がある間)。 */
    public boolean lit() {
        return lantern && oil > 0;
    }

    /** 一番近い危険の度合い(0〜1。HUD の赤い縁と鼓動)。 */
    public double danger() {
        double d = 0;
        for (Warn w : warns) d = Math.max(d, 1 - Math.max(0, w.fireAt - tick) / 40.0);
        if (chaseDist >= 0) d = Math.max(d, 1 - Math.min(1, (chaseDist - CAUGHT) / (CHASE_FROM - CAUGHT)));
        return Math.min(1, d);
    }

    /**
     * 1 tick 進める。steer = 舵(−1 右 〜 1 左)、lantern = 灯を掲げる。起きた事を返す。
     */
    public List<Event> step(double steer, boolean lantern) {
        List<Event> out = new ArrayList<>();
        if (failed || arrived) return out;
        tick++;
        // 舵: 横の速さに加速を足し、減らし、幅の中に止める
        steer = Math.max(-1, Math.min(1, steer));
        sideVel = Math.max(-STEER_MAX, Math.min(STEER_MAX, sideVel * STEER_DRAG + steer * STEER_ACC));
        side += sideVel;
        if (Math.abs(side) > LANE) {
            side = Math.signum(side) * LANE;
            sideVel = 0;
        }
        roll = roll * 0.8 + sideVel * 28 * 0.2;
        // 灯
        this.lantern = lantern && (oil > OIL_MIN || this.lantern && oil > 0);
        oil = this.lantern ? Math.max(0, oil - OIL_DRAIN) : Math.min(1, oil + OIL_FILL);
        along = Math.min(length, along + speed());

        if (tick == BREACH_AT) out.add(new Event(Kind.BREACH, along + 30, side > 0 ? -LANE - 30 : LANE + 30, 0, 0, false, 0));
        if (tick == PASS_AT) out.add(new Event(Kind.PASS, along, side, 0, 0, false, 0));
        // 突き上げの予兆: 進む先(予兆の長さで舟がそのままなら着く所)に輪
        for (Erupt e : ERUPTS) {
            if (e.at() != tick || last) continue;
            double r = e.under() ? UNDER_R : ERUPT_R;
            double a = along + speed() * e.ticks(), s = Math.max(-LANE, Math.min(LANE, side + e.off()));
            warns.add(new Warn(a, s, r, tick + e.ticks(), e.under()));
            out.add(new Event(Kind.WARN, a, s, r, e.ticks(), e.under(), 0));
        }
        for (int i = warns.size() - 1; i >= 0; i--) {
            Warn w = warns.get(i);
            if (tick < w.fireAt()) continue;
            warns.remove(i);
            if (Math.hypot(along - w.along(), side - w.side()) < w.r() + HIT_PAD) {
                fail(out, w.along(), w.side(), 0);
                return out;
            }
            out.add(new Event(Kind.ERUPT, w.along(), w.side(), w.r(), 0, w.under(), 0));
        }
        // 追跡
        for (Chase c : CHASES) {
            if (c.at() != tick || last) continue;
            chasing = true;
            chaseDist = CHASE_FROM;
            lit = 0;
            chaseEnd = tick + c.len();
            out.add(new Event(Kind.CHASE, along - CHASE_FROM, side, 0, 0, false, 0));
        }
        if (chasing && !last) {
            boolean shine = lit() && chaseDist <= LIGHT_REACH;
            chaseDist += shine ? CHASE_PUSH : -CHASE_CLOSE;
            if (shine) lit++;
            if (chaseDist <= CAUGHT) {
                fail(out, along - 2, side, 1);
                return out;
            }
            if (lit >= REPEL_TICKS || tick >= chaseEnd) {
                out.add(new Event(lit >= REPEL_TICKS ? Kind.REPEL : Kind.CHASE_END, along - chaseDist, side, 0, 0, false, 0));
                chasing = false;
                chaseDist = -1;
            }
        }
        // 最後の追い込み
        if (!last && along >= length * FINAL_AT) {
            last = true;
            chasing = false;
            warns.clear();
            chaseDist = FINAL_FROM;
            out.add(new Event(Kind.FINAL, along - FINAL_FROM, side, 0, 0, false, 0));
        }
        if (last) {
            chaseDist += lit() && chaseDist <= LIGHT_REACH ? FINAL_PUSH : -FINAL_CLOSE;
            chaseDist = Math.min(chaseDist, FINAL_FROM + 4);
            if (chaseDist <= CAUGHT) {
                fail(out, along - 2, side, 2);
                return out;
            }
        }
        if (along >= length) {
            arrived = true;
            out.add(new Event(Kind.ARRIVE, along - Math.max(3, chaseDist * 0.6), side, ERUPT_R * 1.6, 0, false, 0));
        }
        return out;
    }

    private void fail(List<Event> out, double a, double s, int cause) {
        failed = true;
        warns.clear();
        out.add(new Event(Kind.FAIL, a, s, 0, 0, false, cause));
    }

    /**
     * 上手な漕ぎ手(テスト用): 迫る輪から横へ逃げ、追われている間は灯を掲げる。返すのは {舵, 灯(0/1)}。
     */
    public double[] autopilot() {
        double steer = 0;
        Warn w = null;
        for (Warn x : warns) if (w == null || x.fireAt() < w.fireAt()) w = x;
        if (w != null) {
            double away = side - w.side();
            double dir = Math.abs(away) < 0.3 ? (w.side() > 0 ? -1 : 1) : Math.signum(away);
            if (!clear(w, dir)) dir = -dir;   // その向きでは幅の中で輪の外へ出られない・隣の輪に入る: 反対へ抜ける
            boolean inside = false;
            for (Warn x : warns) if (x.fireAt() - w.fireAt() < 12 && Math.abs(side - x.side()) < x.r() + HIT_PAD + 1.2) inside = true;
            steer = inside ? dir : 0;
        } else steer = -side * 0.15;
        boolean light = chaseDist >= 0 && chaseDist <= LIGHT_REACH;
        return new double[] {steer, light ? 1 : 0};
    }

    /** 輪 w から向き dir へ逃げた先が、幅の中で、同じ頃に弾ける他の輪の外か。 */
    private boolean clear(Warn w, double dir) {
        double to = w.side() + dir * (w.r() + HIT_PAD + 1.2);
        if (Math.abs(to) > LANE) return false;
        for (Warn x : warns) if (x != w && Math.abs(x.fireAt() - w.fireAt()) < 12 && Math.abs(to - x.side()) < x.r() + HIT_PAD) return false;
        return true;
    }
}
