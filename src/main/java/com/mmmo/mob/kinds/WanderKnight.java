package com.mmmo.mob.kinds;

import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.fx.Area;
import java.util.List;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * 荒野の遍歴騎士(カルム荒野を巡回する精鋭。依頼者の指示 2026-11-25)。錆びた鎧の中は砂の、首なしの槍騎士。砂の馬に乗る。
 * 技: 突き / 払い / 突撃(遠くから。予告の線をまっすぐ駆け抜ける。パリィ不可。壁に当たるとダウン)/ 竿立ち(前を踏む。パリィ不可)。
 * 攻略の答え: 突撃は線の横へ避け、走り抜けた後の隙に打つ。壁を背に誘うとぶつかってダウンする。
 * 出し方(荒野に 1 体だけ居て巡回する)は world/WanderKnightPatrol。数値は私の判断の初期値。形と動きは tools/gen_mobs.py の wander_knight。
 */
public class WanderKnight extends MmmoMob implements Lancers.Rider {

    public static final String ID = "wander_knight";
    public static final int COLOR = 0xFFD482;
    /** 突撃を使う間合い(ブロック)。 */
    public static final double CHARGE_NEAR = 7, CHARGE_FAR = 26;

    private final List<Area> areas = Lancers.newAreas();

    public WanderKnight(EntityType<? extends WanderKnight> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return COLOR;
    }

    @Override
    public double preferredMin() {
        return 3.0;
    }

    @Override
    public double preferredMax() {
        return 9.0;
    }

    @Override
    public int steedLook() {
        return KnightSteed.SAND;
    }

    @Override
    public double riderScale() {
        return 1.0;
    }

    @Override
    public List<Area> lanceAreas() {
        return areas;
    }

    @Override
    public boolean removeWhenFarAway(double dist) {
        return false;
    }

    /** 巡回の騎士か(world/WanderKnightPatrol が出した物。保存しない: 場所は巡回の側が覚える)。 */
    private boolean patrol;

    public void setPatrol(boolean value) {
        patrol = value;
    }

    public boolean patrol() {
        return patrol;
    }

    @Override
    public boolean shouldBeSaved() {
        return !patrol && super.shouldBeSaved();
    }

    @Override
    public void die(net.minecraft.world.damagesource.DamageSource source) {
        super.die(source);
        if (!patrol || !(level() instanceof net.minecraft.server.level.ServerLevel sl)) return;
        com.mmmo.world.WanderKnightPatrol.onDefeated(sl);
        var by = source.getEntity() instanceof net.minecraft.server.level.ServerPlayer p ? p : getKillCredit();
        if (by instanceof net.minecraft.server.level.ServerPlayer p) com.mmmo.world.WanderKnightPatrol.giveSpears(this, p);
    }

    @Override
    protected List<Move> buildMoves() {
        return List.of(Lancers.thrust("thrust", 1.0, COLOR, 1.1F), Lancers.sweep("sweep", 1.0, COLOR, 1.0F),
                Lancers.charge("charge", 1.0, COLOR, 1.6F, CHARGE_NEAR, CHARGE_FAR), Lancers.rear("rear", 1.0, COLOR, 1.4F));
    }
}
