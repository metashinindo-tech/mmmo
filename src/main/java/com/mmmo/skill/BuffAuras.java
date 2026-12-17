package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.skill.fx.SkillFx;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * スキルの自己強化が効いている間の演出(依頼者の指示 2026-11-25「効いている間の演出」)。
 * 強化の色の粒が体の周りを螺旋に昇り続け、1 秒ごとに体を巻く光(SkillFx.AURA)が立つ。サーバーから粒を送るので周りの人にも見える。
 * 付けるのは強化のスキル(SkillEffects.buff)と珍しい技の自己強化(RareSkills: 過駆動・千里眼・狂気)。数値は私の判断。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class BuffAuras {
    /** 粒を出す間隔(tick)・巻く光の間隔・螺旋の粒の数・半径(体の幅に対して)。 */
    public static final int EVERY = 3, AURA_EVERY = 20, SPIRAL = 2;
    public static final double RADIUS = 0.9;

    private record Aura(ServerLevel level, LivingEntity who, int color, long until) {}

    private static final Map<UUID, Aura> AURAS = new HashMap<>();

    private BuffAuras() {}

    /** who に color の強化の演出を ticks の間付ける(長い方を残す)。 */
    public static void mark(LivingEntity who, int color, int ticks) {
        if (!(who.level() instanceof ServerLevel level) || ticks <= 0) return;
        long until = level.getGameTime() + ticks;
        Aura old = AURAS.get(who.getUUID());
        if (old != null && old.until > until && old.color == color) return;
        AURAS.put(who.getUUID(), new Aura(level, who, color, until));
    }

    /** 効いている(テスト用)。 */
    public static boolean active(LivingEntity who) {
        Aura a = AURAS.get(who.getUUID());
        return a != null && a.who.isAlive() && who.level().getGameTime() < a.until;
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || AURAS.isEmpty()) return;
        long now = level.getGameTime();
        for (Iterator<Aura> it = AURAS.values().iterator(); it.hasNext(); ) {
            Aura a = it.next();
            if (a.level != level) continue;
            if (!a.who.isAlive() || a.who.isRemoved() || now >= a.until || a.who.level() != level) {
                it.remove();
                continue;
            }
            if (now % EVERY != 0) continue;
            LivingEntity e = a.who;
            Vec3 c = Vec3.fromRGB24(a.color);
            DustParticleOptions dust = new DustParticleOptions(c.toVector3f(), 1.1F);
            double r = RADIUS * Math.max(0.6, e.getBbWidth()), h = e.getBbHeight();
            for (int i = 0; i < SPIRAL; i++) {
                double phase = now * 0.35 + i * Math.PI, y = ((now * 0.06 + i * 0.5) % 1.0) * h;
                level.sendParticles(dust, e.getX() + Math.cos(phase) * r, e.getY() + y, e.getZ() + Math.sin(phase) * r, 1, 0, 0.02, 0, 0);
            }
            if (now % (EVERY * 3) == 0) level.sendParticles(ParticleTypes.END_ROD, e.getX(), e.getY() + h * 0.5, e.getZ(), 1, r * 0.5, h * 0.3, r * 0.5, 0.01);
            if (now % AURA_EVERY == 0) SkillFx.send(level, SkillFx.Kind.AURA, e.position(), e.getYRot(), 0.9F, 0, a.color, false, e);
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        AURAS.clear();
    }
}
