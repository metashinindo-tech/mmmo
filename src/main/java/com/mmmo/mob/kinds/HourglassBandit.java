package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 砂時計の盗賊(遊牧の砂丘・隊商の轍。盗賊の変種。依頼者の決定 2026-12-24)。腹が無く、胸と腰の間が大きな砂時計。
 * 技: 切り付け・目潰しの砂(盗賊と同じ)/ 砂返し(体力が半分を切ると一度だけ。砂時計を返し、BACK_TICKS 前の場所と体力へ戻る)。
 * 群れ: 砂返しは、そばの盗賊の傷も同じだけ前へ戻す。
 * 攻略の答え: 両手を上げて砂時計が光ったら、怯ませれば止まる(一度きりなので、もう使えない)。数値は私の判断の初期値。
 */
public class HourglassBandit extends Bandit {

    public static final String ID = "hourglass_bandit";
    public static final int COLOR = 0xFFD070;
    /** 戻る長さ(tick)・覚える間隔・仲間の範囲・使い始める体力の割合。 */
    public static final int BACK_TICKS = 100, NOTE_EVERY = 10;
    public static final double MATE_RANGE = 8;
    public static final float REWIND_BELOW = 0.5F;

    private record Past(Vec3 at, float hp) {}

    /** 自分とそばの仲間の、少し前の場所と体力(古い順)。 */
    private final Map<UUID, Deque<Past>> past = new HashMap<>();

    public HourglassBandit(EntityType<? extends HourglassBandit> type, Level level) {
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

    private void note(LivingEntity e) {
        Deque<Past> q = past.computeIfAbsent(e.getUUID(), k -> new ArrayDeque<>());
        q.addLast(new Past(e.position(), e.getHealth()));
        while (q.size() > BACK_TICKS / NOTE_EVERY) q.removeFirst();
    }

    private List<Bandit> mates() {
        return level().getEntitiesOfClass(Bandit.class, getBoundingBox().inflate(MATE_RANGE), b -> b != this && b.isAlive());
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || tickCount % NOTE_EVERY != 0) return;
        List<Bandit> near = mates();
        past.keySet().removeIf(id -> !id.equals(getUUID()) && near.stream().noneMatch(b -> b.getUUID().equals(id)));
        note(this);
        near.forEach(this::note);
    }

    /** 前の体力へ戻す(今より低くはしない)。 */
    private static void restore(LivingEntity e, Past p) {
        e.setHealth(Math.min(e.getMaxHealth(), Math.max(e.getHealth(), p.hp)));
    }

    @Override
    protected List<Move> buildMoves() {
        List<Move> l = new ArrayList<>(super.buildMoves());
        Move rewind = Move.of("rewind").range(0, 24).cooldown(20).weight(30).timing(24, 6, 12).grade(HitGrade.LIGHT).hpBelow(REWIND_BELOW).once().blind().sign(COLOR).noAim();
        rewind.onStart((m, t) -> {
            Moves.sound(m, SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.2F, 1.4F);
            MobFx.play((ServerLevel) m.level(), MobFx.Kind.MAGIC_CIRCLE, m.position(), rewind.timing(m).windup(), 1.6, COLOR);
        }).onFire((m, t) -> {
            Moves.fx(m, MobFx.Kind.BURST, m.position().add(0, 1, 0), 1.2);
            Moves.sound(m, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 1.2F, 1.5F);
            for (Bandit b : mates()) {
                Deque<Past> q = past.get(b.getUUID());
                if (q == null || q.isEmpty()) continue;
                restore(b, q.peekFirst());
                Moves.fx(m, MobFx.Kind.GATHER, b.position().add(0, 1, 0), 0.8);
            }
            Deque<Past> q = past.get(m.getUUID());
            if (q == null || q.isEmpty()) return;
            Past p = q.peekFirst();
            restore(m, p);
            if (m.level().noCollision(m, m.getDimensions(m.getPose()).makeBoundingBox(p.at))) m.teleportTo(p.at.x, p.at.y, p.at.z);
            Moves.fx(m, MobFx.Kind.BURST, m.position().add(0, 1, 0), 1.2);
        });
        l.add(rewind);
        return l;
    }
}
