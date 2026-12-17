package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.Scheduler;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 頁骨の書記(灰都の雑魚 Lv54〜58。2026-11-29)。焼けた記録庫で燃える願いの文を書き続ける書記の骨。頭蓋の代わりに燃えるインク壺、
 * 背骨の代わりに綴じた紙の束。
 * 技: 火の文字(相手の足元と周りの床に文字を書き、SCRIPT_DELAY tick 後に燃え上がる。パリィ不可)/ インク(遠くへ飛ぶ弾)/ 引っかき(ペン先の指。パリィ可)。
 * 攻略の答え: 書いた文字は赤い円で見える。円から出れば当たらない。近寄れば弱い(体力が低い)。数値は私の判断の初期値。
 */
public class PageScribe extends MmmoMob {

    public static final String ID = "page_scribe";
    public static final int SCRIPT_DELAY = 30, SCRIPT_SPOTS = 3, BURN_SECONDS = 3;
    public static final double SCRIPT_R = 1.6, SCRIPT_SPREAD = 3.0, SCRATCH_R = 2.6;

    public PageScribe(EntityType<? extends PageScribe> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return 0xFFA850;
    }

    @Override
    public HitMaterial hitMaterial() {
        return HitMaterial.HARD;
    }

    @Override
    public double preferredMin() {
        return 6.0;
    }

    @Override
    public double preferredMax() {
        return 11.0;
    }

    /** 火の文字の場所: 相手の足元と、その周りに散らした所。 */
    public static List<Vec3> scriptSpots(Vec3 target, int count, double spread, double turn) {
        List<Vec3> out = new ArrayList<>();
        out.add(target);
        for (int i = 1; i < count; i++) {
            double a = turn + i * Math.PI * 2 / (count - 1);
            out.add(target.add(Math.cos(a) * spread, 0, Math.sin(a) * spread));
        }
        return out;
    }

    @Override
    protected List<Move> buildMoves() {
        Move script = Move.of("script").range(3, 14).cooldown(110).weight(4).timing(16, 6, 14).grade(HitGrade.LIGHT).unparryable().sign(0xFFA850);
        script.onFire((m, t) -> {
            if (t == null || !(m.level() instanceof ServerLevel sl)) return;
            for (Vec3 s : scriptSpots(new Vec3(t.getX(), t.getY(), t.getZ()), SCRIPT_SPOTS, SCRIPT_SPREAD, m.getRandom().nextDouble() * Math.PI)) {
                Area a = Area.circle(s, SCRIPT_R);
                Telegraphs.show(m, a, SCRIPT_DELAY);
                Moves.fx(m, MobFx.Kind.FIRE_GATHER, s, SCRIPT_R * 0.6, 0xFFA850);
                Scheduler.later(sl, SCRIPT_DELAY, () -> ignite(m, script, a));
            }
            Moves.sound(m, SoundEvents.BOOK_PAGE_TURN, 1.2F, 0.6F);
        });
        Move ink = Move.of("ink").range(4, 16).cooldown(60).weight(3).timing(12, 4, 12).grade(HitGrade.LIGHT);
        ink.onFire((m, t) -> {
            Moves.shoot(m, HitGrade.LIGHT, 0.9F);
            Moves.sound(m, SoundEvents.SLIME_SQUISH, 1F, 0.6F);
        });
        Move scratch = Move.of("scratch").range(0, SCRATCH_R).cooldown(30).weight(4).timing(8, 4, 10).grade(HitGrade.LIGHT);
        scratch.onFire((m, t) -> {
            Moves.cone(m, Moves.facing(m), SCRATCH_R, 60, e -> Moves.hit(m, scratch, e, Moves.atk(m, 0.8F), Moves.facing(m).scale(0.3), 0.1));
            Moves.sound(m, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8F, 1.3F);
        });
        return List.of(script, ink, scratch);
    }

    /** 書いた文字が燃え上がる(予約の中で書いた者がまだ居るかを確かめる)。 */
    private static void ignite(MmmoMob m, Move script, Area a) {
        if (!m.isAlive() || m.isRemoved()) return;
        for (LivingEntity e : Moves.foesIn(m, a))
            if (Moves.hit(m, script, e, Moves.atk(m, 1.0F), Vec3.ZERO, 0.4)) e.igniteForSeconds(BURN_SECONDS);
        Moves.fx(m, MobFx.Kind.FIRE_ERUPT, a.origin(), SCRIPT_R, 0xFFA850);
        Moves.sound(m, SoundEvents.FIRECHARGE_USE, 1F, 0.7F);
    }
}
