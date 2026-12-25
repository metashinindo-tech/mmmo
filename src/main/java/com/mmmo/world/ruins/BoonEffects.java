package com.mmmo.world.ruins;

import com.mmmo.Mmmo;
import com.mmmo.combat.DamageSum;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.Scheduler;
import com.mmmo.loot.GearIds;
import com.mmmo.mob.HitGrades;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.Telegraphs;
import com.mmmo.skill.SkillEffects;
import com.mmmo.skill.SkillRunner;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.joml.Vector3f;

/**
 * 技が変わる加護と合わせ加護の効き目(依頼者の決定 2026-12-24「123で」の 1)。遺跡に潜っている人だけに効く。
 * 傷は攻撃力 × 割合 × 段で、いつもの当たり(HitFeel)を通す。ここから出た傷では、ほかの加護は起きない(striking)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class BoonEffects {

    /** 燃え足: 跡の数・跡を置く間・残る長さ・傷の間・半径・割合。 */
    public static final int EMBER_N = 4, EMBER_GAP = 3, EMBER_LIFE = 60, EMBER_BEAT = 10;
    public static final double EMBER_R = 1.5, EMBER_HIT = 0.20;
    /** 雷の牙: 間・飛ぶ数・届く距離・割合。 */
    public static final int BOLT_WAIT = 10, BOLT_N = 2;
    public static final double BOLT_R = 7, BOLT_HIT = 0.30;
    /** 霜の刃: 何度目で割れるか・鈍る長さ・半径・割合。 */
    public static final int RIME_EVERY = 5, RIME_SLOW = 40;
    public static final double RIME_R = 3.5, RIME_HIT = 0.60;
    /** 茨の盾: 間・半径・割合。 */
    public static final int THORN_WAIT = 15;
    public static final double THORN_R = 4, THORN_HIT = 0.70;
    /** 咲く命: 残る長さ・触れる距離・戻る体力。 */
    public static final int BLOOM_LIFE = 160;
    public static final double BLOOM_R = 1.6, BLOOM_HEAL = 0.04;
    /** 影写し: 待ち・半径・割合。 */
    public static final int SHADE_WAIT = 20;
    public static final double SHADE_R = 3, SHADE_HIT = 0.90;
    /** 風切り: 届く距離・幅・割合・1 tick に進む距離。 */
    public static final double GALE_RANGE = 10, GALE_W = 1.4, GALE_HIT = 0.50, GALE_SPEED = 2;
    /** 狩人の目・背水: 線と上乗せ。 */
    public static final double HUNTER_LINE = 0.8, HUNTER_UP = 0.15, BRINK_LINE = 0.4, BRINK_UP = 0.18;
    /** 木霊: 確率・割合・遅れ。 */
    public static final double ECHO_CHANCE = 0.25, ECHO_HIT = 0.40;
    public static final int ECHO_WAIT = 6;
    /** 石の衣: 盾の割合。満ち潮: 縮む待ち(tick)・戻るマナ。 */
    public static final double SHELL_SHARE = 0.10, TIDE_MANA = 0.04;
    public static final int TIDE_CUT = 10;
    /** 合わせ加護: 霜雷の割合・岩の茨の上乗せと盾の戻り・月の花で縮む待ち・影の合奏の回数と間。 */
    public static final double FROSTBOLT_HIT = 0.80, CRAG_UP = 1.0, CRAG_SHIELD = 0.04;
    public static final int MOON_CUT = 40, CHORUS_N = 3, CHORUS_GAP = 8;
    /** 主の加護: 砂時計の待ちの短縮・羽の体力の戻り・財布の袋の上乗せ・結晶の技の加護の上乗せ。 */
    public static final double HOURGLASS_CUT = 0.20, PLUME_HEAL = 0.20, PURSE_GAIN = 0.30, PRISM_UP = 0.40;

    private static final ResourceLocation SHELL_ID = Mmmo.id("ruins_shell");

    /** 置いた炎か花。 */
    private static final class Patch {
        final UUID owner;
        final Vec3 at;
        final long until;
        final boolean flower;
        final Entity look;

        Patch(UUID owner, Vec3 at, long until, boolean flower, Entity look) {
            this.owner = owner;
            this.at = at;
            this.until = until;
            this.flower = flower;
            this.look = look;
        }
    }

    /** 1 組の分(Ruins.Run が持つ)。 */
    static final class Field {
        private final List<Patch> patches = new ArrayList<>();
        private final Map<Integer, Integer> rime = new HashMap<>();
        private final Map<UUID, Long> bolt = new HashMap<>(), thorn = new HashMap<>();

        void clear() {
            for (Patch p : patches) if (p.look != null) p.look.discard();
            patches.clear();
            rime.clear();
        }

        int size() {
            return patches.size();
        }
    }

    /** このクラスが出す傷の最中。 */
    private static boolean striking;

    private BoonEffects() {}

    /** 持っている数(遺跡に居なければ 0)。 */
    public static int n(Entity e, Boon b) {
        if (!(e instanceof ServerPlayer p)) return 0;
        Ruins.Run r = Ruins.of(p);
        return r == null ? 0 : r.boon(p.getUUID(), b);
    }

    private static boolean foe(ServerPlayer p, LivingEntity e) {
        return e instanceof Enemy && SkillEffects.canHit(p, e);
    }

    private static List<LivingEntity> foes(ServerPlayer p, Vec3 at, double r) {
        List<LivingEntity> out = new ArrayList<>(p.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r + 3), e -> foe(p, e) && near(e, at) <= r));
        out.sort(Comparator.comparingDouble(e -> near(e, at)));
        return out;
    }

    /** 体の縁までの横の距離。 */
    private static double near(LivingEntity e, Vec3 at) {
        return Math.max(0, Math.hypot(e.getX() - at.x, e.getZ() - at.z) - e.getBbWidth() / 2);
    }

    private static void strike(ServerPlayer p, LivingEntity e, double share, HitGrade grade, int color) {
        if (!foe(p, e) || share <= 0) return;
        striking = true;
        try {
            e.invulnerableTime = 0;
            float dmg = (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * share * (1 + PRISM_UP * n(p, Boon.PRISM)));
            if (e.hurt(p.damageSources().playerAttack(p), dmg)) HitFeel.play(p.serverLevel(), p, e, HitFeel.hitPos(p, e), grade, color, false, false);
        } finally {
            striking = false;
        }
    }

    private static void later(ServerPlayer p, int ticks, Runnable run) {
        Ruins.Run r = Ruins.of(p);
        ServerLevel level = p.serverLevel();
        Scheduler.later(level, ticks, () -> {
            if (r != null && Ruins.of(p) == r && p.isAlive() && p.level() == level) run.run();
        });
    }

    private static void sound(ServerPlayer p, Vec3 at, SoundEvent s, float volume, float pitch) {
        p.serverLevel().playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, volume, pitch);
    }

    private static ParticleOptions dust(int rgb, float size) {
        return new DustParticleOptions(new Vector3f((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F), size);
    }

    // ---- 回避

    /** 回避した(Desarias.onDodge から)。燃え足・影写し。 */
    public static void onDodge(ServerPlayer p) {
        if (n(p, Boon.EMBER) > 0) for (int i = 0; i < EMBER_N; i++) {
            if (i == 0) flame(p, p.position());
            else later(p, i * EMBER_GAP, () -> flame(p, p.position()));
        }
        int shade = n(p, Boon.SHADE);
        if (shade > 0) {
            Vec3 at = p.position();
            ServerLevel level = p.serverLevel();
            for (int k = 0; k < 14; k++) level.sendParticles(dust(Boon.SHADE.color, 1.6F), at.x, at.y + k * 0.14, at.z, 2, 0.18, 0.04, 0.18, 0);
            sound(p, at, SoundEvents.ENDERMAN_TELEPORT, 0.35F, 1.7F);
            int times = n(p, Boon.CHORUS) > 0 ? CHORUS_N : 1;
            for (int k = 0; k < times; k++) later(p, SHADE_WAIT + k * CHORUS_GAP, () -> {
                MobFx.play(level, MobFx.Kind.GHOST_CLEAVE, at, SHADE_R, Boon.SHADE.color);
                sound(p, at, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.8F);
                for (LivingEntity e : foes(p, at, SHADE_R)) strike(p, e, SHADE_HIT * n(p, Boon.SHADE), HitGrade.LIGHT, Boon.SHADE.color);
            });
        }
    }

    private static void flame(ServerPlayer p, Vec3 at) {
        Ruins.Run r = Ruins.of(p);
        if (r == null) return;
        long until = p.serverLevel().getGameTime() + EMBER_LIFE;
        r.field.patches.add(new Patch(p.getUUID(), at, until, false, Ruins.prop(p.serverLevel(), Blocks.FIRE.defaultBlockState(), at, 0, 0, 0, 1.3F, 0.6F, 1.3F)));
    }

    // ---- 守り

    /** 攻撃を受け止めた・パリィした(Passives・Desarias から)。茨の盾・岩の茨。 */
    public static void onGuard(ServerPlayer p) {
        int n = n(p, Boon.THORN);
        if (n <= 0) return;
        Ruins.Run r = Ruins.of(p);
        long now = p.serverLevel().getGameTime();
        if (now - r.field.thorn.getOrDefault(p.getUUID(), -1000L) < THORN_WAIT) return;
        r.field.thorn.put(p.getUUID(), now);
        boolean crag = n(p, Boon.CRAG) > 0, shield = p.getAbsorptionAmount() > 0;
        if (crag) shell(p, CRAG_SHIELD, false);
        later(p, 1, () -> {   // 受けている最中の傷と混ぜない
            MobFx.play(p.serverLevel(), MobFx.Kind.ROOTS, p.position(), THORN_R, Boon.THORN.color);
            sound(p, p.position(), SoundEvents.ROOTED_DIRT_BREAK, 1.4F, 0.7F);
            for (LivingEntity e : foes(p, p.position(), THORN_R)) strike(p, e, THORN_HIT * n * (crag && shield ? 1 + CRAG_UP : 1), HitGrade.LIGHT, Boon.THORN.color);
        });
    }

    /** 部屋に着いた(Ruins.arrive から)。石の衣。 */
    static void onRoom(ServerPlayer p) {
        int n = n(p, Boon.SHELL);
        if (n > 0) shell(p, SHELL_SHARE * n, true);
    }

    /** 盾を足す(上限は石の衣の分。full = 上限まで)。 */
    private static void shell(ServerPlayer p, double share, boolean full) {
        AttributeInstance a = p.getAttribute(Attributes.MAX_ABSORPTION);
        if (a == null) return;
        double cap = p.getMaxHealth() * SHELL_SHARE * n(p, Boon.SHELL);
        a.addOrUpdateTransientModifier(new AttributeModifier(SHELL_ID, cap, AttributeModifier.Operation.ADD_VALUE));
        float want = (float) (p.getMaxHealth() * share);
        p.setAbsorptionAmount(full ? Math.max(p.getAbsorptionAmount(), want) : (float) Math.min(Math.max(cap, p.getAbsorptionAmount()), p.getAbsorptionAmount() + want));
    }

    /** 石の衣を脱ぐ(Boon.apply から)。 */
    static void unshell(LivingEntity e) {
        AttributeInstance a = e.getAttribute(Attributes.MAX_ABSORPTION);
        if (a == null || a.getModifier(SHELL_ID) == null) return;
        a.removeModifier(SHELL_ID);
        e.setAbsorptionAmount((float) Math.min(e.getAbsorptionAmount(), a.getValue()));
    }

    // ---- 攻め

    /** スキルを使った(Desarias.onSkill から)。風切り・炎の旋風。 */
    public static void onSkill(ServerPlayer p) {
        int n = n(p, Boon.GALE);
        if (n <= 0) return;
        Vec3 look = p.getLookAngle();
        Vec3 dir = Math.hypot(look.x, look.z) < 1e-3 ? Vec3.directionFromRotation(0, p.getYRot()) : new Vec3(look.x, 0, look.z).normalize();
        Vec3 from = p.position();
        float yaw = p.getYRot();
        boolean fire = n(p, Boon.FIRESTORM) > 0;
        Set<Integer> hit = new HashSet<>();
        sound(p, from, SoundEvents.BREEZE_SHOOT, 0.9F, 1.2F);
        MobFx.play(p.serverLevel(), MobFx.Kind.WIND_BLADE, from.add(dir), yaw, GALE_RANGE, fire ? Boon.FIRESTORM.color : Boon.GALE.color);
        for (int i = 1; i * GALE_SPEED <= GALE_RANGE; i++) {
            Vec3 at = from.add(dir.scale(i * GALE_SPEED));
            later(p, i, () -> {
                for (LivingEntity e : foes(p, at, GALE_W)) if (hit.add(e.getId())) strike(p, e, GALE_HIT * n, HitGrade.LIGHT, Boon.GALE.color);
                if (fire) flame(p, at);
            });
        }
    }

    /** クリティカルが出た(Crit から)。雷の牙。 */
    public static void onCrit(LivingEntity attacker, LivingEntity target) {
        if (striking || !(attacker instanceof ServerPlayer p)) return;
        int n = n(p, Boon.BOLT);
        if (n <= 0) return;
        Ruins.Run r = Ruins.of(p);
        long now = p.serverLevel().getGameTime();
        if (now - r.field.bolt.getOrDefault(p.getUUID(), -1000L) < BOLT_WAIT) return;
        r.field.bolt.put(p.getUUID(), now);
        later(p, 1, () -> {
            List<LivingEntity> near = foes(p, target.position(), BOLT_R);
            near.remove(target);
            if (near.isEmpty() && target.isAlive()) near.add(target);   // 1 体だけなら、その敵へ落ちる
            for (LivingEntity e : near.subList(0, Math.min(BOLT_N, near.size()))) lightning(p, middle(target), e, BOLT_HIT * n);
        });
    }

    private static Vec3 middle(LivingEntity e) {
        return e.position().add(0, e.getBbHeight() * 0.6, 0);
    }

    /** from から e へ、折れ曲がる稲妻。 */
    private static void lightning(ServerPlayer p, Vec3 from, LivingEntity e, double share) {
        ServerLevel level = p.serverLevel();
        Vec3 to = middle(e), a = from.distanceTo(to) < 0.5 ? to.add(0, 5, 0) : from;
        int bends = Math.max(3, (int) (a.distanceTo(to) / 1.2));
        Vec3 last = a;
        for (int i = 1; i <= bends; i++) {
            Vec3 q = a.lerp(to, i / (double) bends);
            if (i < bends) q = q.add((level.random.nextDouble() - 0.5) * 0.9, (level.random.nextDouble() - 0.5) * 0.9, (level.random.nextDouble() - 0.5) * 0.9);
            int dots = Math.max(2, (int) (last.distanceTo(q) / 0.14));
            for (int k = 0; k <= dots; k++) {
                Vec3 d = last.lerp(q, k / (double) dots);
                level.sendParticles(dust(k % 3 == 0 ? 0xFFFFFF : Boon.BOLT.color, 0.9F), d.x, d.y, d.z, 1, 0, 0, 0, 0);
            }
            last = q;
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, to.x, to.y, to.z, 12, 0.3, 0.4, 0.3, 0.4);
        sound(p, to, SoundEvents.TRIDENT_THUNDER.value(), 0.25F, 1.9F);
        strike(p, e, share, HitGrade.LIGHT, Boon.BOLT.color);
    }


    /** 与える傷の上乗せ: 狩人の目・背水。 */
    @SubscribeEvent
    public static void onOutgoing(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getEntity() == p || event.getAmount() <= 0) return;
        int hunter = n(p, Boon.HUNTER), brink = n(p, Boon.BRINK);
        LivingEntity t = event.getEntity();
        if (hunter > 0 && t.getHealth() >= t.getMaxHealth() * HUNTER_LINE) DamageSum.out(t, event.getSource(), HUNTER_UP * hunter);
        if (brink > 0 && p.getHealth() <= p.getMaxHealth() * BRINK_LINE) DamageSum.out(t, event.getSource(), BRINK_UP * brink);
    }

    /** 傷を与えた後: 霜の刃・霜雷・木霊。 */
    @SubscribeEvent
    public static void onDealt(LivingDamageEvent.Post event) {
        if (striking || event.getNewDamage() <= 0 || !(event.getSource().getEntity() instanceof ServerPlayer p) || !(event.getEntity() instanceof Enemy)) return;
        Ruins.Run r = Ruins.of(p);
        if (r == null) return;
        LivingEntity t = event.getEntity();
        int rime = n(p, Boon.RIME), echo = n(p, Boon.ECHO);
        if (rime > 0) {
            int c = r.field.rime.merge(t.getId(), 1, Integer::sum);
            p.serverLevel().sendParticles(ParticleTypes.SNOWFLAKE, t.getX(), t.getY(0.6), t.getZ(), 2 + c, 0.3, 0.4, 0.3, 0.02);
            if (c >= RIME_EVERY) {
                r.field.rime.remove(t.getId());
                later(p, 1, () -> shatter(p, t.position(), rime));
            }
        }
        boolean skill = HitGrades.isSkill(event.getSource()) || event.getSource().getDirectEntity() instanceof MagicBolt b && b.skill() != null;
        if (echo > 0 && skill && p.getRandom().nextDouble() < ECHO_CHANCE) later(p, ECHO_WAIT, () -> {
            if (!t.isAlive()) return;
            MobFx.play(p.serverLevel(), MobFx.Kind.BURST, middle(t), 0.9, Boon.ECHO.color);
            sound(p, t.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1F, 1.5F);
            strike(p, t, ECHO_HIT * echo, HitGrade.LIGHT, Boon.ECHO.color);
        });
    }

    private static void shatter(ServerPlayer p, Vec3 at, int n) {
        MobFx.play(p.serverLevel(), MobFx.Kind.ICE_SHATTER, at, RIME_R, Boon.RIME.color);
        sound(p, at, SoundEvents.GLASS_BREAK, 0.9F, 1.3F);
        for (LivingEntity e : foes(p, at, RIME_R)) {
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, RIME_SLOW, 1, false, false));
            strike(p, e, RIME_HIT * n, HitGrade.LIGHT, Boon.RIME.color);
        }
        if (n(p, Boon.FROSTBOLT) > 0) for (LivingEntity e : foes(p, at, BOLT_R)) lightning(p, at.add(0, 1, 0), e, FROSTBOLT_HIT);
    }

    /** 待ちの短縮(砂時計。SkillRunner から)。 */
    public static double cooldownCut(ServerPlayer p) {
        return HOURGLASS_CUT * n(p, Boon.HOURGLASS);
    }

    // ---- 倒した時・時間

    /** 敵を倒した(Ruins.onDeath から)。咲く命・満ち潮。 */
    static void onKill(ServerPlayer p, MmmoMob m) {
        Ruins.Run r = Ruins.of(p);
        int tide = n(p, Boon.TIDE);
        if (n(p, Boon.BLOOM) > 0) {
            Vec3 at = new Vec3(m.getX(), Mth.floor(m.getY() + 0.3), m.getZ());
            r.field.patches.add(new Patch(p.getUUID(), at, p.serverLevel().getGameTime() + BLOOM_LIFE, true, Ruins.prop(p.serverLevel(), Blocks.TORCHFLOWER.defaultBlockState(), at, 0, 0, 0, 1.4F, 1.4F, 1.4F)));
        }
        if (tide > 0) {
            SkillRunner.hasten(p, (long) TIDE_CUT * tide);
            GearIds.addMana(p, p.getAttributeValue(AttributeRegistry.MAX_MANA) * TIDE_MANA * tide);
            p.serverLevel().sendParticles(dust(Boon.TIDE.color, 1.1F), p.getX(), p.getY() + 1, p.getZ(), 10, 0.4, 0.6, 0.4, 0);
        }
    }

    /** 置いた炎と花を進める(Ruins.tick から、毎 tick)。 */
    static void tick(ServerLevel level, Ruins.Run r, List<ServerPlayer> ps, long now) {
        if (r.field.patches.isEmpty()) return;
        for (Patch f : List.copyOf(r.field.patches)) {
            boolean over = now >= f.until;
            if (f.flower && !over) for (ServerPlayer q : ps) {
                if (Math.hypot(q.getX() - f.at.x, q.getZ() - f.at.z) > BLOOM_R || Math.abs(q.getY() - f.at.y) > 2) continue;
                ServerPlayer own = ps.stream().filter(o -> o.getUUID().equals(f.owner)).findFirst().orElse(null);
                q.heal((float) (q.getMaxHealth() * BLOOM_HEAL * Math.max(1, n(own, Boon.BLOOM))));
                if (n(own, Boon.MOONFLOWER) > 0) SkillRunner.hasten(q, (long) MOON_CUT);
                level.sendParticles(ParticleTypes.HEART, q.getX(), q.getY() + 1.6, q.getZ(), 4, 0.4, 0.3, 0.4, 0);
                level.playSound(null, q.blockPosition(), SoundEvents.FLOWERING_AZALEA_BREAK, SoundSource.PLAYERS, 1F, 1.3F);
                over = true;
                break;
            }
            if (over) {
                if (f.look != null) f.look.discard();
                r.field.patches.remove(f);
            } else if (now % 5 == 0) level.sendParticles(f.flower ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.FLAME, f.at.x, f.at.y + 0.4, f.at.z, 2, 0.35, 0.25, 0.35, 0.01);
        }
        if (now % EMBER_BEAT != 0) return;
        for (ServerPlayer p : ps) {
            Set<LivingEntity> burn = new HashSet<>();
            for (Patch f : r.field.patches) if (!f.flower && f.owner.equals(p.getUUID())) burn.addAll(foes(p, f.at, EMBER_R));
            for (LivingEntity e : burn) strike(p, e, EMBER_HIT * Math.max(1, n(p, Boon.EMBER)), HitGrade.LIGHT, Boon.EMBER.color);
        }
    }

    // ---- 呪い

    /** 枯れた泉: 体力の戻りが減る。 */
    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Ruins.Run r = Ruins.of(p);
        if (r != null && r.curses.contains(Curse.WITHER)) DamageSum.heal(p, -Curse.HEAL);
    }

    /** 爆ぜる骸: 倒れた所が、少し後に爆ぜる(赤い輪が出る)。 */
    static void burst(ServerLevel level, Ruins.Run r, MmmoMob m) {
        Vec3 at = new Vec3(m.getX(), Mth.floor(m.getY() + 0.3), m.getZ());
        Entity coal = Ruins.prop(level, Blocks.MAGMA_BLOCK.defaultBlockState(), at, 0, 0, 0, 0.7F, 0.7F, 0.7F);
        if (coal == null) return;
        r.props.add(coal);
        Telegraphs.mark(coal, Area.circle(at, Curse.BURST_R), Curse.BURST_WAIT, -1, false);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.CREEPER_PRIMED, SoundSource.HOSTILE, 0.8F, 0.7F);
        Scheduler.later(level, Curse.BURST_WAIT, () -> {
            if (coal.isRemoved()) return;   // 部屋を移った
            coal.discard();
            r.props.remove(coal);
            MobFx.play(level, MobFx.Kind.FIRE_BLAST, at, Curse.BURST_R, 0xFF6A3A);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.6F, 1.3F);
            for (ServerPlayer p : level.players()) if (r.crew.contains(p.getUUID()) && !p.isCreative() && Math.hypot(p.getX() - at.x, p.getZ() - at.z) <= Curse.BURST_R && Math.abs(p.getY() - at.y) < 2.5)
                p.hurt(level.damageSources().magic(), (float) (p.getMaxHealth() * Curse.BURST_HIT));
        });
    }
}
