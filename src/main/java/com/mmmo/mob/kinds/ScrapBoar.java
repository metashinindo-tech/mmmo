package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 鉄くず猪(鉄くずの尾根・ゴブリンの野営地。角猪の変種。依頼者の決定 2026-12-24)。捨てられた剣・槍・板金が肉に食い込み、食い込んだ所が炉の色に焼けている。
 * 技: 突き上げ・突進・逆立て(角猪と同じ)/ 鉄くず飛ばし(パリィ不可。体を振って、前の扇へ錆びた鉄を飛ばす。出血)。
 * 群れ: ゴブリンの前に立ちはだかる。そばのゴブリンの受ける傷が下がる(GUARD_CUT)。倒れている間は守れない。
 * 攻略の答え: 猪を先に倒すか、突進を壁へ誘ってダウンさせた間にゴブリンを打つ。数値は私の判断の初期値。
 */
public class ScrapBoar extends HornedBoar {

    public static final String ID = "scrap_boar";
    public static final int COLOR = 0xFF9A48;
    /** 鉄くずの扇の届く距離と半角・ゴブリンを守る範囲・前に立つ距離・守られたゴブリンの受ける傷を下げる割合。 */
    public static final double SCRAP_R = 4.2, SCRAP_HALF = 38, GUARD_RANGE = 5, FRONT = 2.2;
    public static final float GUARD_CUT = 0.3F;
    private Area area;
    private Vec3 spot;

    public ScrapBoar(EntityType<? extends ScrapBoar> type, Level level) {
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
    public com.mmmo.combat.hit.HitMaterial hitMaterial() {
        return com.mmmo.combat.hit.HitMaterial.HARD;
    }

    /** そばに、守っている鉄くず猪が居るか。 */
    public static boolean guards(MmmoMob goblin) {
        return !goblin.level().getEntitiesOfClass(ScrapBoar.class, goblin.getBoundingBox().inflate(GUARD_RANGE), b -> b.isAlive() && !b.incapacitated()).isEmpty();
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || tickCount % 10 != 0) return;
        spot = null;
        LivingEntity t = getTarget();
        if (t == null) return;
        Goblin g = level().getEntitiesOfClass(Goblin.class, getBoundingBox().inflate(GUARD_RANGE * 2), x -> x.isAlive() && x.getTarget() == t).stream()
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (g != null && g.distanceTo(t) > FRONT + 1) spot = g.position().add(Moves.flat(g.position(), t.position()).scale(FRONT));
    }

    @Override
    @Nullable
    public Vec3 holdSpot() {
        return spot;
    }

    @Override
    protected List<Move> buildMoves() {
        List<Move> l = new ArrayList<>(super.buildMoves());
        Move scatter = Move.of("scatter").range(0, 4).cooldown(130).weight(3).timing(16, 6, 20).grade(HitGrade.HEAVY).unparryable().sign(COLOR).noAim();
        scatter.onStart((m, t) -> {
            area = Area.fan(m.position(), m.getYRot(), SCRAP_R, SCRAP_HALF);
            Telegraphs.show(m, area, scatter.timing(m).windup());
            Moves.sound(m, SoundEvents.CHAIN_PLACE, 1.4F, 0.7F);
        }).onFire((m, t) -> {
            for (LivingEntity e : Moves.foesIn(m, area)) Moves.hit(m, scatter, e, Moves.atk(m, 1.2F), Moves.flat(m.position(), e.position()).scale(0.5), 0.2, ModEffects.BLEED, 80);
            Moves.fx(m, MobFx.Kind.SWEEP, m.position().add(0, 0.8, 0), SCRAP_R * 0.7);
            Moves.sound(m, SoundEvents.ANVIL_LAND, 0.7F, 1.5F);
            Moves.sound(m, SoundEvents.CHAIN_BREAK, 1.4F, 0.8F);
            if (m.level() instanceof ServerLevel sl) for (int i = 0; i < 26; i++) {
                Vec3 v = Vec3.directionFromRotation(-8 - m.getRandom().nextFloat() * 14, m.getYRot() + (m.getRandom().nextFloat() * 2 - 1) * (float) SCRAP_HALF);
                double s = 0.35 + m.getRandom().nextDouble() * 0.35;
                sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(i % 3 == 0 ? Items.IRON_SWORD : i % 3 == 1 ? Items.IRON_NUGGET : Items.COPPER_INGOT)), m.getX(), m.getY() + 1.0, m.getZ(), 0, v.x, v.y, v.z, s);
            }
        });
        l.add(scatter);
        return l;
    }
}
