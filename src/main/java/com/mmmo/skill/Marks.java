package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.skill.fx.SkillFx;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * 敵・味方に付けるメモリだけの印(スキルの効き目の記録)。2026-11-19 にデザリアのスキル(DesariaSkills)を消した時、
 * 職のスキル(skill/Tricks)が使っていた部分だけをここへ移した。印の中身(身代わり・反撃・魔力の盾・吸血)は Tricks が見る。
 * ここで効かせるのは「正面からの攻撃を返す」(REFLECT_FRONT)だけ。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Marks {

    /** 正面から受けた傷の一部を返す(鉄の構えなど)。 */
    public static final String REFLECT_FRONT = "reflect_front";

    public static final class Tag {
        public final String kind;
        public final UUID owner;
        public final long until;
        public final float value;
        public float stored;

        Tag(String kind, UUID owner, long until, float value) {
            this.kind = kind;
            this.owner = owner;
            this.until = until;
            this.value = value;
        }
    }

    private static final Map<UUID, List<Tag>> TAGS = new HashMap<>();
    private static boolean inner;

    private Marks() {}

    public static Tag tag(LivingEntity e, String kind, UUID owner, int ticks, float value) {
        List<Tag> list = TAGS.computeIfAbsent(e.getUUID(), k -> new ArrayList<>());
        list.removeIf(t -> t.kind.equals(kind) && t.owner.equals(owner));
        Tag t = new Tag(kind, owner, e.level().getGameTime() + ticks, value);
        list.add(t);
        return t;
    }

    @Nullable
    public static Tag get(LivingEntity e, String kind) {
        List<Tag> list = TAGS.get(e.getUUID());
        if (list == null) return null;
        long now = e.level().getGameTime();
        list.removeIf(t -> t.until <= now);
        if (list.isEmpty()) TAGS.remove(e.getUUID());
        for (Tag t : list) if (t.kind.equals(kind)) return t;
        return null;
    }

    public static void untag(LivingEntity e, String kind) {
        List<Tag> list = TAGS.get(e.getUUID());
        if (list != null) list.removeIf(t -> t.kind.equals(kind));
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)   // 補正(DamageSum)の後の傷で返す(2026-11-25)
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (TAGS.isEmpty() || inner) return;
        LivingEntity hurt = event.getEntity();
        if (hurt.level().isClientSide) return;
        float dmg = event.getNewDamage();
        if (dmg <= 0) return;
        Entity src = event.getSource().getEntity();
        if (src instanceof LivingEntity a && a != hurt && !(a instanceof Player)) {
            Tag rff = get(hurt, REFLECT_FRONT);
            if (rff != null && front(hurt, a)) {
                float back = dmg * rff.value;
                dmg -= back;
                reflectTo(hurt, a, back + (float) hurt.getAttributeValue(Attributes.ATTACK_DAMAGE) * rff.value);
                com.mmmo.skill.fx.Wards.reflect(hurt, a);   // 鏡から相手へ光が飛ぶ(2026-12-08)
            }
        }
        event.setNewDamage(Math.max(0F, dmg));
    }

    private static boolean front(LivingEntity me, LivingEntity from) {
        Vec3 to = from.position().subtract(me.position()).multiply(1, 0, 1);
        return to.lengthSqr() < 0.01 || SkillEffects.facing(me).dot(to.normalize()) > 0.3;
    }

    private static void reflectTo(LivingEntity me, LivingEntity attacker, float amount) {
        if (amount <= 0 || !(me.level() instanceof ServerLevel level)) return;
        inner = true;
        try {
            attacker.invulnerableTime = 0;
            attacker.hurt(me instanceof Player p ? me.damageSources().playerAttack(p) : me.damageSources().mobAttack(me), amount);
        } finally {
            inner = false;
        }
        SkillFx.send(level, SkillFx.Kind.IMPACT, attacker.position().add(0, attacker.getBbHeight() * 0.6, 0), 0F, 1F, 0, 0xE8D9A0, false);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        TAGS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        TAGS.clear();
    }
}
