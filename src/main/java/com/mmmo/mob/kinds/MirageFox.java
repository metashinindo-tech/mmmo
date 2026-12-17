package com.mmmo.mob.kinds;

import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.Moves;
import com.mmmo.mob.fx.MobFx;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 蜃気楼の狐(カルム荒野 Lv20〜26)。大きな耳の砂色の狐。本物の尾の両脇に陽炎の幻の尾が揺れ、額の古い硬貨が鏡のように光る。
 * 技: 噛みつき(パリィ可)/ 跳びかかり(パリィ不可。相手の足元に印)/ 幻(額の硬貨を光らせ、自分と同じ姿の幻を 2 つ出す)。
 * 幻: 打たれると消える。幻の技は当たっても傷を負わせない。本物が打たれると、その狐の幻は全部消える。しばらくで消える。保存しない。報酬なし。
 * 攻略の答え: 幻を出したら、どれかを打てば数が減る。本物を打てば全部消える。
 */
public class MirageFox extends MmmoMob {

    public static final String ID = "mirage_fox";
    public static final double G = CALM_GROW;
    /** 幻の数・幻の続く長さ(tick)・幻の出る距離(ブロック)。 */
    public static final int CLONES = 2, CLONE_TICKS = 240;
    public static final double CLONE_SPREAD = 2.5 * CALM_GROW, LINK_RANGE = 24;
    public static final int HEAT_COLOR = 0xFFE8AA;

    /** 幻か(保存しない)と、幻の持ち主(本物)の id。 */
    private boolean illusion;
    private int ownerId = -1;

    public MirageFox(EntityType<? extends MirageFox> type, Level level) {
        super(type, level);
    }

    public boolean illusion() {
        return illusion;
    }

    public int ownerId() {
        return ownerId;
    }

    @Override
    public double fxScale() {
        return G;
    }

    @Override
    public String kindId() {
        return ID;
    }

    @Override
    public int hitColor() {
        return HEAT_COLOR;
    }

    @Override
    public double preferredMin() {
        return 2.5 * G;
    }

    @Override
    public double preferredMax() {
        return 5.5 * G;
    }

    @Override
    public boolean shouldBeSaved() {
        return !illusion && super.shouldBeSaved();
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && illusion) {
            Entity owner = level().getEntity(ownerId);
            if (tickCount > CLONE_TICKS || !(owner instanceof MirageFox f) || !f.isAlive()) vanish();
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide) return super.hurt(source, amount);
        if (illusion) {
            if (source.getEntity() != null) vanish();
            return false;
        }
        boolean ok = super.hurt(source, amount);
        if (ok && source.getEntity() instanceof LivingEntity) vanishIllusions();
        return ok;
    }

    /** 幻が消える(陽炎の粒)。 */
    public void vanish() {
        if (level() instanceof ServerLevel) Moves.fx(this, MobFx.Kind.GUST, position().add(0, 0.6, 0), 0.6, HEAT_COLOR);
        discard();
    }

    /** この狐の幻を全部消す。 */
    public void vanishIllusions() {
        for (MirageFox f : level().getEntitiesOfClass(MirageFox.class, getBoundingBox().inflate(LINK_RANGE), f -> f.illusion && f.ownerId == getId()))
            f.vanish();
    }

    /** 幻の技は当たっても傷を負わせない(見た目と音だけ)。 */
    private static boolean real(MmmoMob m) {
        return !((MirageFox) m).illusion;
    }

    @Override
    protected List<Move> buildMoves() {
        Move bite = Move.of("bite").range(0, 2.6 * G).cooldown(30).weight(4).timing(8, 3, 6).grade(HitGrade.LIGHT);
        bite.onFire((m, t) -> {
            if (real(m)) Moves.cone(m, Moves.facing(m), 2.6 * G, 50, e -> Moves.hit(m, bite, e, Moves.atk(m, 1.0F), Moves.facing(m).scale(0.3), 0.1));
            Moves.sound(m, SoundEvents.FOX_BITE, 1F, 0.8F);
        });
        Move lunge = Move.of("lunge").range(3 * G, 8 * G).cooldown(90).weight(3).timing(12, 6, 12).grade(HitGrade.HEAVY)
                .unparryable().marker(1.4 * G, true).sign(HEAT_COLOR);
        lunge.onStart((m, t) -> Moves.sound(m, SoundEvents.FOX_AGGRO, 1F, 1.0F))
                .onFire((m, t) -> Moves.leapAt(m, t.position(), Math.min(1.1, m.distanceTo(t) / (5.0 * G)), 0.35))
                .active((m, t, k) -> {
                    if (real(m) && Moves.touch(m, t, 0.5 * G) && m.markOnce("hit")) Moves.hit(m, lunge, t, Moves.atk(m, 1.4F), Moves.facing(m).scale(0.6), 0.2);
                });
        Move mirage = Move.of("mirage").range(0, 10 * G).cooldown(400).weight(3).timing(10, 6, 10)
                .when((m, t) -> real(m) && ((MirageFox) m).clonesAlive() == 0);
        mirage.onStart((m, t) -> Moves.sound(m, SoundEvents.ILLUSIONER_PREPARE_MIRROR, 1F, 1.4F))
                .active((m, t, k) -> {
                    if (k == 2) for (int i = 0; i < CLONES; i++) ((MirageFox) m).spawnClone(t, i);
                });
        return List.of(bite, lunge, mirage);
    }

    public int clonesAlive() {
        return level().getEntitiesOfClass(MirageFox.class, getBoundingBox().inflate(LINK_RANGE), f -> f.illusion && f.ownerId == getId()).size();
    }

    /** 幻を 1 つ、横に出す(同じレベル・同じ相手。打たれると消える)。 */
    private void spawnClone(LivingEntity t, int i) {
        if (!(level() instanceof ServerLevel sl)) return;
        MirageFox c = ModEntityTypes.MIRAGE_FOX.get().create(sl);
        if (c == null) return;
        Vec3 side = Moves.facing(this).yRot((float) Math.PI / 2).scale(i == 0 ? CLONE_SPREAD : -CLONE_SPREAD);
        c.moveTo(getX() + side.x, getY(), getZ() + side.z, getYRot(), 0F);
        c.finalizeSpawn(sl, sl.getCurrentDifficultyAt(blockPosition()), MobSpawnType.MOB_SUMMONED, null);
        c.setMobLevel(mobLevel());
        c.setPartySize(partySize());
        c.setSummoned(true);
        c.illusion = true;
        c.ownerId = getId();
        if (t != null && t.isAlive()) c.setTarget(t);
        sl.addFreshEntity(c);
        Moves.fx(this, MobFx.Kind.GUST, c.position().add(0, 0.6, 0), 0.8, HEAT_COLOR);
    }
}
