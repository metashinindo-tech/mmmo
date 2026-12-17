package com.mmmo.mob;

import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimationController;

/**
 * 再生の速さを途中で変えても、動きの位置(位相)が飛ばないコントローラ。歩きの再生を実際の移動の速さに合わせるために使う。
 * GeckoLib の標準は「始まってからの時間 × 速さ」で位置を出すので、速さを変えた瞬間に位置が飛ぶ。ここでは進んだ分を積み上げる。
 * 動きの切り替えの繋ぎ(transition)の間は、標準の時間で進める。
 */
public class GaitController<T extends GeoAnimatable> extends AnimationController<T> {

    private double rate = 1.0;
    private double lastTick = Double.NaN;
    private double played;

    public GaitController(T animatable, String name, int transitionTicks, AnimationStateHandler<T> handler) {
        super(animatable, name, transitionTicks, handler);
    }

    /** 再生の速さ(1.0 = そのまま)。毎フレーム変えてよい。 */
    public void rate(double rate) {
        this.rate = rate;
    }

    public double rate() {
        return rate;
    }

    @Override
    protected double adjustTick(double tick) {
        if (this.shouldResetTick || Double.isNaN(lastTick) || getAnimationState() == State.TRANSITIONING) {
            lastTick = tick;
            played = 0;
            if (this.shouldResetTick) {
                if (getAnimationState() != State.STOPPED) this.tickOffset = tick;
                this.shouldResetTick = false;
                return 0;
            }
            return Math.max(tick - this.tickOffset, 0);
        }
        played += Math.max(0, tick - lastTick) * rate;
        lastTick = tick;
        return played;
    }
}
