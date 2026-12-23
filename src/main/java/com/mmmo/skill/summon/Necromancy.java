package com.mmmo.skill.summon;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.core.balance.MobRole;
import com.mmmo.mob.MmmoMob;
import com.mmmo.party.Parties;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillRunner;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 死霊術師(召喚士の上級職。依頼者の決定 2026-11-22): 近くで倒れた敵を、少しの間だけ起こして戦わせる。数値は私の判断。
 * <ul>
 *   <li>亡骸: 本作の敵(呼ばれた子・起こした者を除く)が倒れると、その場に CORPSE_TIME の間、亡骸が残る(見えない記録)。</li>
 *   <li>亡骸起こし(raise): 自分の RANGE の内の亡骸から、同じ敵を起こす(同時に MAX まで)。LIFE で崩れる。攻撃力 = 持ち主の攻撃力 × ATTACK、体力 = 持ち主の最大体力 × HEALTH。</li>
 *   <li>死霊の爆ぜ(burst): 起こした者が全部その場で爆ぜる。1 体につき周り BURST_RADIUS の敵へ攻撃力 × 倍率。</li>
 *   <li>死者の行軍(march。必殺技): MARCH_RANGE の内の亡骸を数の上限なしで(MARCH_MAX まで)起こし、その者たちは傷 ×MARCH_DAMAGE。
 *       ボスの亡骸も起こせる。行軍で起こした者はしまえない(依頼者の指示 2026-11-27)。</li>
 *   <li>永続化(eternal。依頼者の指示 2026-11-28): 今起こしている者が時間で崩れなくなり(体力が尽きるまで残る)、しまえなくなる代わりに、傷 +ETERNAL_DAMAGE(足し算)。</li>
 *   <li>特性「死の収穫」: 近く(HARVEST_RANGE)で敵が倒れるたび、最大マナの HARVEST を戻す。</li>
 * </ul>
 * 起こした者は呼ばれた子の扱い(倒されても報酬・落とし物なし)。プレイヤーを傷つけない。傷は持ち主の手柄。状態はメモリだけ(保存された物は読み込みで消す)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Necromancy {

    public static final String EFFECT = "necro", RAISE = "raise", BURST = "burst", MARCH = "march", ETERNAL = "eternal", TAG = "mmmo_raised";
    /** 永続化した者の傷の上がり幅(起こした者の倍率に足す。依頼者の指示 2026-11-28「20% ダメージ上がる」)。 */
    public static final double ETERNAL_DAMAGE = 0.2;
    // 依頼者の指示 2026-11-24: 起こした者は 1 分もつ(30 秒 → 1 分)。死霊の爆ぜの範囲を広く(3 → 5。私の判断)
    public static final int CORPSE_TIME = 30 * 20, LIFE = 60 * 20, MAX = 4, MARCH_MAX = 8, TICK = 10;
    public static final double RANGE = 12, MARCH_RANGE = 20, ATTACK = 0.6, HEALTH = 0.5, MARCH_DAMAGE = 1.5, BURST_RADIUS = 5, HARVEST_RANGE = 16, HARVEST = 0.02;
    /** 起こした者に「向けて」使ったと見る、見ている向きとの角度(度)。 */
    public static final double STORE_ANGLE = 20;
    public static final String JOB = "necromancer";

    /** boss = ボスの亡骸(死者の行軍だけが起こせる。依頼者の指示 2026-11-27)。 */
    private record Corpse(EntityType<?> type, Vec3 pos, int level, long at, ResourceKey<Level> dim, boolean boss) {}

    private static final class Raised {
        final UUID id;
        /** 崩れる時刻(永続化で Long.MAX_VALUE)・傷の倍率(永続化で +ETERNAL_DAMAGE)。 */
        long until;
        double scale;
        /** 死者の行軍で起こした者(しまえない)。 */
        final boolean march;
        /** 永続化した者(時間で崩れない・しまえない)。 */
        boolean eternal;

        Raised(UUID id, long until, double scale, boolean march) {
            this.id = id;
            this.until = until;
            this.scale = scale;
            this.march = march;
        }
    }

    /** しまった者(依頼者の指示 2026-11-24: 起こした者に向けて使うと全部しまい、次に使った時に先に出る)。残りの時間と体力の割合を覚える。 */
    private record Stored(EntityType<?> type, int level, double scale, long life, float health) {}

    private static final List<Corpse> CORPSES = new ArrayList<>();
    private static final Map<UUID, List<Stored>> STORED = new HashMap<>();
    private static final Map<UUID, List<Raised>> ARMY = new HashMap<>();
    /** 起こした者 → 持ち主。 */
    private static final Map<UUID, UUID> OWNER = new HashMap<>();

    private Necromancy() {}

    /** 起こした者の持ち主(起こした者でなければ null)。 */
    @Nullable
    public static UUID ownerOf(@Nullable Entity e) {
        return e == null ? null : OWNER.get(e.getUUID());
    }

    /**
     * 起こした者の技が当たる相手か(mob/ai/Moves.foe から。2026-12-09 の修正: 敵どうしは打たない決まりで、起こした者の範囲の技が敵に当たっていなかった)。
     * 召喚と同じ決まり(敵。人・召喚・起こした者・攻城戦の傭兵は打たない)。
     */
    public static boolean strikes(@Nullable LivingEntity e) {
        return Summons.foe(e);
    }

    /** 起こした者か。 */
    public static boolean raised(@Nullable Entity e) {
        return e != null && e.getTags().contains(TAG);
    }

    public static boolean necromancer(Player p) {
        return p instanceof ServerPlayer sp && JOB.equals(com.mmmo.playerclass.Progression.get(sp).job());
    }

    /** 今起きている者。 */
    public static List<LivingEntity> army(ServerPlayer p) {
        List<LivingEntity> out = new ArrayList<>();
        List<Raised> list = ARMY.get(p.getUUID());
        if (list == null) return out;
        for (Raised r : list) if (p.serverLevel().getEntity(r.id) instanceof LivingEntity e && e.isAlive()) out.add(e);
        return out;
    }

    /** 自分の近くの亡骸の数(試験・表示用)。 */
    public static int corpsesNear(ServerPlayer p, double range) {
        long now = p.serverLevel().getGameTime();
        int n = 0;
        boolean boss = range >= MARCH_RANGE;   // ボスの亡骸は行軍だけが起こせる
        for (Corpse c : CORPSES) if (c.dim == p.level().dimension() && now - c.at <= CORPSE_TIME && c.pos.distanceToSqr(p.position()) <= range * range && (boss || !c.boss)) n++;
        return n;
    }

    // ---- スキル

    @Nullable
    public static SkillRunner.Result check(ServerPlayer p, SkillDef def) {
        if (BURST.equals(def.spell())) return army(p).isEmpty() ? SkillRunner.Result.NO_TARGET : null;
        if (RAISE.equals(def.spell())) {
            if (aimedOwn(p) != null) return null;   // しまう
            return (corpsesNear(p, RANGE) == 0 && stored(p) == 0) || army(p).size() >= max(p) ? SkillRunner.Result.NO_TARGET : null;
        }
        if (MARCH.equals(def.spell())) return corpsesNear(p, MARCH_RANGE) == 0 ? SkillRunner.Result.NO_TARGET : null;
        if (ETERNAL.equals(def.spell())) return eternalizable(p) == 0 ? SkillRunner.Result.NO_TARGET : null;   // 永続化していない起こした者が居ない
        return SkillRunner.Result.CONDITION;
    }

    public static int cast(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade) {
        if (!(caster instanceof ServerPlayer p)) return 0;
        return switch (def.spell()) {
            case RAISE -> {
                if (aimedOwn(p) != null) yield store(p);
                int out = recall(p, max(p) - army(p).size());   // しまった者が先に出る
                yield out + raise(p, RANGE, max(p) - army(p).size(), 1.0, false);
            }
            case MARCH -> raise(p, MARCH_RANGE, MARCH_MAX, MARCH_DAMAGE, true);
            case BURST -> burst(p, def);
            case ETERNAL -> eternalize(p);
            default -> 0;
        };
    }

    /** 永続化できる(まだしていない・生きている)起こした者の数。 */
    public static int eternalizable(ServerPlayer p) {
        List<Raised> list = ARMY.get(p.getUUID());
        if (list == null) return 0;
        int n = 0;
        for (Raised r : list) if (!r.eternal && p.serverLevel().getEntity(r.id) instanceof MmmoMob mob && mob.isAlive()) n++;
        return n;
    }

    /** 同時に起こせる数(MAX + 亡骸起こしの専用強化の数。2026-12-08)。 */
    public static int max(ServerPlayer p) {
        return MAX + com.mmmo.skillboard.UniqueLines.COUNT * com.mmmo.skillboard.UniqueLines.count(p, "necro_raise", "count");
    }

    /** 永続化(依頼者の指示 2026-11-28): 今起こしている者を、時間で崩れない・しまえない・傷 +ETERNAL_DAMAGE にする。した数。 */
    public static int eternalize(ServerPlayer p) {
        List<Raised> list = ARMY.get(p.getUUID());
        if (list == null) return 0;
        ServerLevel level = p.serverLevel();
        int n = 0;
        for (Raised r : list) {
            if (r.eternal || !(level.getEntity(r.id) instanceof MmmoMob mob) || !mob.isAlive()) continue;
            r.eternal = true;
            r.until = Long.MAX_VALUE;
            r.scale += ETERNAL_DAMAGE * com.mmmo.skillboard.UniqueLines.step(p, "necro_eternal", "effect", com.mmmo.skillboard.UniqueLines.EFFECT);
            var atk = mob.getAttribute(Attributes.ATTACK_DAMAGE);
            if (atk != null) atk.setBaseValue(attack(p, r.scale));
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, mob.getX(), mob.getY() + mob.getBbHeight() * 0.5, mob.getZ(), 16, 0.3, 0.5, 0.3, 0.02);
            n++;
        }
        if (n > 0) level.playSound(null, p.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 0.5F, 1.4F);
        return n;
    }

    /** 永続化した者か(テスト用)。 */
    public static boolean eternal(ServerPlayer p, Entity e) {
        List<Raised> list = ARMY.get(p.getUUID());
        return list != null && list.stream().anyMatch(r -> r.eternal && r.id.equals(e.getUUID()));
    }

    /** 近い亡骸から n 体まで起こす(起こした数)。march = 死者の行軍(ボスの亡骸も起こし、起こした者はしまえない)。 */
    public static int raise(ServerPlayer p, double range, int n, double scale, boolean march) {
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        CORPSES.removeIf(c -> now - c.at > CORPSE_TIME);
        List<Corpse> near = new ArrayList<>();
        for (Corpse c : CORPSES) if (c.dim == level.dimension() && c.pos.distanceToSqr(p.position()) <= range * range && (march || !c.boss)) near.add(c);
        near.sort((a, b) -> Double.compare(a.pos.distanceToSqr(p.position()), b.pos.distanceToSqr(p.position())));
        int made = 0;
        for (Corpse c : near) {
            if (made >= n) break;
            CORPSES.remove(c);
            if (spawn(p, c.type, c.level, c.pos, scale, now + LIFE, march) == null) continue;
            made++;
        }
        if (made > 0) level.playSound(null, p.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CONVERTED, SoundSource.PLAYERS, 0.6F, 0.7F);
        return made;
    }

    /** 見ている先(RANGE の内、STORE_ANGLE の内)の自分の起こした者(無ければ null)。 */
    @Nullable
    public static LivingEntity aimedOwn(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), dir = p.getLookAngle();
        double best = Math.cos(Math.toRadians(STORE_ANGLE));
        LivingEntity out = null;
        List<Raised> mine = ARMY.getOrDefault(p.getUUID(), List.of());
        for (LivingEntity e : army(p)) {
            if (mine.stream().anyMatch(r -> (r.march || r.eternal) && r.id.equals(e.getUUID()))) continue;   // 行軍の者・永続化した者はしまえない
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double len = to.length();
            if (len < 1.0E-3 || len > RANGE) continue;
            double cos = to.dot(dir) / len;
            if (cos > best) {
                best = cos;
                out = e;
            }
        }
        return out;
    }

    /** しまっている数。 */
    public static int stored(ServerPlayer p) {
        List<Stored> l = STORED.get(p.getUUID());
        return l == null ? 0 : l.size();
    }

    /** 起こした者を全部しまう(しまった数)。しまえるのは合わせて MAX まで。 */
    public static int store(ServerPlayer p) {
        List<Raised> list = ARMY.remove(p.getUUID());
        if (list == null) return 0;
        // 死者の行軍で起こした者・永続化した者はしまえない(そのまま残す)
        List<Raised> stay = new ArrayList<>();
        for (Raised r : list) if (r.march || r.eternal) stay.add(r);
        list.removeAll(stay);
        if (!stay.isEmpty()) ARMY.put(p.getUUID(), stay);
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        List<Stored> box = STORED.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
        int n = 0;
        for (Raised r : list) {
            OWNER.remove(r.id);
            if (!(level.getEntity(r.id) instanceof MmmoMob mob) || !mob.isAlive()) continue;
            if (box.size() < max(p)) {
                box.add(new Stored(mob.getType(), mob.mobLevel(), r.scale, Math.max(20, r.until - now), mob.getHealth() / Math.max(1F, mob.getMaxHealth())));
                n++;
            }
            level.sendParticles(ParticleTypes.SOUL, mob.getX(), mob.getY() + 0.5, mob.getZ(), 12, 0.3, 0.5, 0.3, 0.03);
            mob.discard();
        }
        if (n > 0) level.playSound(null, p.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1F, 0.8F);
        return n;
    }

    /** しまった者を n 体まで自分の前に出す(出した数)。残りの時間と体力はしまった時のまま。 */
    public static int recall(ServerPlayer p, int n) {
        List<Stored> box = STORED.get(p.getUUID());
        if (box == null || n <= 0) return 0;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        Vec3 front = p.position().add(com.mmmo.skill.SkillEffects.facing(p).scale(2));
        int made = 0;
        for (Iterator<Stored> it = box.iterator(); it.hasNext() && made < n; ) {
            Stored st = it.next();
            it.remove();
            Vec3 at = front.add((level.random.nextDouble() - 0.5) * 2, 0, (level.random.nextDouble() - 0.5) * 2);
            MmmoMob mob = spawn(p, st.type, st.level, at, st.scale, now + st.life, false);
            if (mob == null) continue;
            mob.setHealth(Math.max(1F, mob.getMaxHealth() * st.health));
            made++;
        }
        if (box.isEmpty()) STORED.remove(p.getUUID());
        if (made > 0) level.playSound(null, p.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CONVERTED, SoundSource.PLAYERS, 0.6F, 0.9F);
        return made;
    }

    /** 起こした者を 1 体出す(raise・recall)。until = 崩れる時刻。 */
    @Nullable
    private static MmmoMob spawn(ServerPlayer p, EntityType<?> type, int mobLevel, Vec3 at, double scale, long until, boolean march) {
        ServerLevel level = p.serverLevel();
        if (!(type.create(level) instanceof MmmoMob mob)) return null;
        mob.setMobLevel(mobLevel);
        mob.setSummoned(true);
        mob.addTag(TAG);
        mob.clearTargetGoals();
        mob.moveTo(at.x, at.y, at.z, level.random.nextFloat() * 360F, 0);
        var hp = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(Math.max(4, p.getMaxHealth() * HEALTH));
        var atk = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) atk.setBaseValue(attack(p, scale));
        mob.setHealth(mob.getMaxHealth());
        mob.setGlowingTag(true);
        OWNER.put(mob.getUUID(), p.getUUID());
        level.addFreshEntity(mob);
        level.sendParticles(ParticleTypes.SOUL, at.x, at.y + 0.5, at.z, 20, 0.4, 0.6, 0.4, 0.03);
        ARMY.computeIfAbsent(p.getUUID(), k -> new ArrayList<>()).add(new Raised(mob.getUUID(), until, scale, march));
        return mob;
    }

    /** 起こした者の攻撃力。 */
    public static double attack(ServerPlayer p, double scale) {
        return p.getAttributeValue(Attributes.ATTACK_DAMAGE) * ATTACK * scale * Summons.TRAIT;
    }

    /** 死霊の爆ぜ: 起こした者が全部その場で爆ぜる。 */
    public static int burst(ServerPlayer p, SkillDef def) {
        ServerLevel level = p.serverLevel();
        float dmg = (float) (p.getAttributeValue(Attributes.ATTACK_DAMAGE) * def.scale() * Summons.TRAIT);
        int n = 0;
        for (LivingEntity e : army(p)) {
            Vec3 at = e.position();
            // 魂の火の爆発(青緑の炎。client/fx/Blaze。2026-11-23)
            com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.EXPLOSION, at, 0F, (float) def.radius(), com.mmmo.skill.fx.BookFx.angle(def, 360), def.color(), false, p);
            for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(def.radius()), Summons::foe)) {
                if (v.distanceToSqr(at) > def.radius() * def.radius()) continue;
                HitFeel.play(level, p, v, HitFeel.hitPos(e, v), HitGrade.HEAVY, 0x8CE0C8);
                v.invulnerableTime = 0;
                v.hurt(p.damageSources().source(DamageTypes.MOB_ATTACK, e, p), dmg);
            }
            e.discard();
            n++;
        }
        ARMY.remove(p.getUUID());
        if (n > 0) level.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.7F, 0.8F);
        return n;
    }

    /** 見直し: 時間切れを崩し、狙いを持ち主の召喚の狙いに合わせる。 */
    private static void tick(ServerPlayer p) {
        List<Raised> list = ARMY.get(p.getUUID());
        if (list == null) return;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        LivingEntity target = Summons.orderTarget(p);
        if (target == null) {
            LivingEntity hit = p.getLastHurtMob();
            if (Summons.foe(hit) && p.tickCount - p.getLastHurtMobTimestamp() <= Summons.RECENT) target = hit;
        }
        for (Iterator<Raised> it = list.iterator(); it.hasNext(); ) {
            Raised r = it.next();
            Entity e = level.getEntity(r.id);
            if (!(e instanceof MmmoMob mob) || !mob.isAlive() || now > r.until || !necromancer(p)) {
                if (e != null && e.isAlive()) {
                    level.sendParticles(ParticleTypes.SOUL, e.getX(), e.getY() + 0.5, e.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
                    e.discard();
                }
                OWNER.remove(r.id);
                it.remove();
                continue;
            }
            if (mob.distanceToSqr(p) > Summons.LEASH * Summons.LEASH) mob.teleportTo(p.getX(), p.getY(), p.getZ());
            LivingEntity t = target;
            if (t == null) t = nearestFoe(mob, Summons.SEEK);
            mob.setTarget(t);
            var atk = mob.getAttribute(Attributes.ATTACK_DAMAGE);
            if (atk != null) atk.setBaseValue(attack(p, r.scale));
            if (now % 20 == 0) level.sendParticles(ParticleTypes.SOUL, mob.getX(), mob.getY() + mob.getBbHeight() * 0.6, mob.getZ(), 2, 0.2, 0.3, 0.2, 0.01);
        }
        if (list.isEmpty()) ARMY.remove(p.getUUID());
    }

    @Nullable
    private static LivingEntity nearestFoe(LivingEntity from, double range) {
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : from.level().getEntitiesOfClass(LivingEntity.class, from.getBoundingBox().inflate(range), Summons::foe)) {
            double d = e.distanceToSqr(from);
            if (d < bestD) {
                best = e;
                bestD = d;
            }
        }
        return best;
    }

    public static void clear(ServerPlayer p) {
        List<Raised> list = ARMY.remove(p.getUUID());
        if (list == null) return;
        for (ServerLevel level : p.server.getAllLevels()) for (Raised r : list) {
            Entity e = level.getEntity(r.id);
            if (e != null) e.discard();
            OWNER.remove(r.id);
        }
    }

    // ---- 出来事

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % TICK == 0) tick(p);
    }

    /** 敵が倒れた: 亡骸を残す。近くの死霊術師にマナを戻す(死の収穫)。 */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            clear(p);
            return;
        }
        if (!(event.getEntity() instanceof MmmoMob mob) || !(mob.level() instanceof ServerLevel level)) return;
        if (raised(mob) || mob.summoned()) return;   // 主(AltarBoss)の亡骸も残す: 死者の行軍だけが起こせる(2026-11-27)
        CORPSES.add(new Corpse(mob.getType(), mob.position(), mob.mobLevel(), level.getGameTime(), level.dimension(), mob.def().role() == MobRole.BOSS));
        if (CORPSES.size() > 256) CORPSES.remove(0);
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, mob.getBoundingBox().inflate(HARVEST_RANGE), Necromancy::necromancer)) {
            var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
            float max = (float) p.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA);
            magic.setMana(Math.min(max, magic.getMana() + (float) (max * HARVEST)));
            if (p.connection != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new io.redspace.ironsspellbooks.network.SyncManaPacket(magic));
        }
    }

    /** 起こした者はプレイヤーを傷つけず、プレイヤーから傷つけられない。起こした者の傷は持ち主の手柄。 */
    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        Entity src = event.getSource().getEntity();
        if (raised(event.getEntity()) && (src instanceof Player || src instanceof Summoned || raised(src))) {
            event.setCanceled(true);
            return;
        }
        if (!raised(src)) return;
        if (event.getEntity() instanceof Player || event.getEntity() instanceof Summoned) {
            event.setCanceled(true);
            return;
        }
        UUID owner = OWNER.get(src.getUUID());
        ServerPlayer p = owner == null || !(event.getEntity().level() instanceof ServerLevel sl) ? null : Parties.find(sl.getServer(), owner);
        if (p != null) event.getEntity().setLastHurtByPlayer(p);
    }

    /** 保存されていた起こした者(サーバーを止めた時など)は、読み込みで消す。 */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && raised(event.getEntity()) && !OWNER.containsKey(event.getEntity().getUUID())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            clear(p);
            STORED.remove(p.getUUID());
        }
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) clear(p);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        CORPSES.clear();
        ARMY.clear();
        OWNER.clear();
        STORED.clear();
    }
}
