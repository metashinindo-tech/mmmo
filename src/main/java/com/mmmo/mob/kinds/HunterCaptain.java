package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * 傭兵の隊長(グラシエ山脈の精鋭 Lv40。依頼者の決定 2026-11-14: 案 A「氷と封印」、敵役 = 硬貨の買い手)。鍵狩りの傭兵を率いる頭。
 * 技: 傭兵と同じ 3 つ(斬り・突き・鎖の鉤)に、大振り(前の線に赤いエリア → 叩き斬る。パリィ可)/ 指笛(近くの傭兵を呼んで相手へ向かわせる)。
 * 攻略の答え: 大振りは長い溜めを見てパリィ(崩しの好機)。笛を吹いたら仲間が来る前に隊長を叩くか、離れて数を減らす。
 */
public class HunterCaptain extends KeyHunter {

    public static final String ID = "hunter_captain";
    /** 大振りの長さ・半幅、笛の届く範囲。 */
    public static final double CLEAVE_LEN = 4.2, CLEAVE_HALF = 1.0, CALL_RANGE = 20;

    private Area cleaveArea;

    public HunterCaptain(EntityType<? extends HunterCaptain> type, Level level) {
        super(type, level);
    }

    @Override
    public String kindId() {
        return ID;
    }

    /** 笛: 範囲の中の、相手を持たない傭兵(隊長を含む)を t へ向かわせる。呼んだ数を返す。 */
    public int callHunters(LivingEntity t) {
        int n = 0;
        for (KeyHunter h : level().getEntitiesOfClass(KeyHunter.class, getBoundingBox().inflate(CALL_RANGE), h -> h != this && h.isAlive()))
            if (h.getTarget() == null) {
                h.setTarget(t);
                n++;
            }
        return n;
    }

    @Override
    protected List<Move> buildMoves() {
        List<Move> out = new ArrayList<>(super.buildMoves());
        Move cleave = Move.of("cleave").range(0, CLEAVE_LEN).cooldown(110).weight(3).timing(22, 4, 24).grade(HitGrade.HEAVY).sign(COLOR);
        cleave.onStart((m, t) -> {
            HunterCaptain c = (HunterCaptain) m;
            c.cleaveArea = Area.line(m.position(), m.getYRot(), CLEAVE_LEN, CLEAVE_HALF);
            Telegraphs.show(m, c.cleaveArea, cleave.timing(m).windup());
        }).onFire((m, t) -> {
            HunterCaptain c = (HunterCaptain) m;
            if (c.cleaveArea == null) return;
            for (var e : Moves.foesIn(m, c.cleaveArea)) Moves.hit(m, cleave, e, Moves.atk(m, 1.9F), Moves.facing(m).scale(0.6), 0.3);
            Moves.fx(m, MobFx.Kind.SHOCKWAVE, m.position().add(Moves.facing(m).scale(2.6)), 1.8, COLOR);
            Moves.sound(m, SoundEvents.ANVIL_LAND, 0.7F, 0.6F);
            c.cleaveArea = null;
        });
        Move call = Move.of("call").range(0, 16).cooldown(400).weight(2).timing(12, 16, 8).grade(HitGrade.LIGHT).noAim();
        call.onFire((m, t) -> {
            if (t != null) ((HunterCaptain) m).callHunters(t);
            Moves.sound(m, SoundEvents.NOTE_BLOCK_FLUTE.value(), 2F, 1.8F);
        });
        out.add(cleave);
        out.add(call);
        return out;
    }
}
