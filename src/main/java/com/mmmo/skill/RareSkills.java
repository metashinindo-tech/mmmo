package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.core.Scheduler;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.skill.fx.SkillFx;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * レアのアクティブスキル(依頼者の指示 2026-11-17)。定義は data/mmmo/rpg/skills/&lt;名前&gt;.json(effect = "rare"、spell = 名前)。
 * tools/gen_rare_skills.py が JSON・文・露天商の品を書く。数値で依頼者が決めていない所は私の判断の初期値(docs/notes/p4-rare-skill.md)。
 *
 * 超加速(overdrive): 15 秒、移動 +50%・攻撃速度 +20%・回避のマナ −50%・スキルの待ち時間 −50%。その間は酸素が通常の 3 倍で減り、尽きると溺れの傷。
 * 千里眼(clairvoyance): 15 秒、会心率 +30%・近くの敵が光って輪郭が見える。その間は視界が暗い(暗闇)。
 * 時借(time_debt): 周りの敵の動き −70% を 6 秒。終わると同じ 6 秒、自分の動きが −50%。
 * 狂気(madness): 体力が 1 になり、次に与える 1 撃が 15 倍(2026-11-24 に 5 → 15)。
 * 爆炎(blaze_rush): 爆発の勢いで狙った敵へ跳び、斬ってそのまま爆破する。体力の 2 割を払う(JSON の hp_cost)。
 * 爆裂(burst_orb): 遅い玉を撃つ。敵か地面に当たると爆発する。
 * 神託(oracle): 15 秒、自分の弾(弓の矢・魔力弾・スキルの弾)が、狙いに一番近い敵へ曲がって当たる。
 * 悪食の盾(devour_shield): 8 秒、ガードで受けた攻撃を消してマナに変える(10 回まで)。その間は攻撃できない(傷が 0・スキルも使えない)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class RareSkills {

    public static final String EFFECT = "rare";
    public static final List<String> ALL = List.of("overdrive", "clairvoyance", "time_debt", "madness", "blaze_rush", "burst_orb", "oracle", "devour_shield");

    /** 超加速: 移動・攻撃速度の段・回避のマナ・待ち時間の倍率、酸素の減り(通常の何倍か)、溺れの傷。 */
    public static final double OVERDRIVE_MOVE = 0.5, OVERDRIVE_ATTACK_TIER = 1.6;
    public static final float OVERDRIVE_DODGE = 0.5F, OVERDRIVE_COOLDOWN = 0.5F, DROWN_DAMAGE = 2F;
    public static final int AIR_RATE = 3;
    /** 千里眼: 会心率、光らせる範囲。 */
    public static final double CLAIR_CRIT = 0.3, CLAIR_RANGE = 32;
    /** 時借: 敵の動き、自分の動き。 */
    public static final double DEBT_FOE = -0.7, DEBT_SELF = -0.5;
    /** 狂気の倍率。 */
    public static final float MADNESS_SCALE = 15F;   // 依頼者の指示 2026-11-24: 5 → 15 倍
    /** 爆炎: 狙う距離と角度、跳ねた先で敵の手前に止まる距離、斬る扇、爆発の倍率。 */
    public static final double RUSH_RANGE = 10, RUSH_ANGLE = 70, RUSH_STOP = 1.2, RUSH_FALLBACK = 6;
    /** 爆炎で跳ぶ線の高さ(足から。段差と坂を越える)。 */
    public static final double RUSH_CLEAR = 1.0;
    public static final float RUSH_BLAST = 0.8F;
    /** 爆裂: 玉の速さ(普通の弾に対する倍率)、寿命、直撃の倍率(爆発の傷は scale)。 */
    public static final double ORB_SPEED = 0.35;
    public static final int ORB_LIFE = 80;
    public static final float ORB_DIRECT = 0.4F;
    /** 神託: 狙いから何度まで・何ブロックまでの敵を追うか。 */
    public static final double ORACLE_ANGLE = 60, ORACLE_RANGE = 48;
    /** 悪食の盾: 飲み込める回数、傷 1 あたりのマナ。 */
    public static final int DEVOUR_COUNT = 10;
    public static final float DEVOUR_MANA = 2F;

    private static final ResourceLocation MOVE_ID = Mmmo.id("rare_overdrive_move"), TIER_ID = Mmmo.id("rare_overdrive_attack"),
            CRIT_ID = Mmmo.id("rare_clairvoyance_crit"), DEBT_ID = Mmmo.id("rare_time_debt"), DEBT_SELF_ID = Mmmo.id("rare_time_debt_self");

    /** 状態(サーバー)。終わる時刻(ゲームの tick)。 */
    private static final class State {
        long overdrive, clair, oracle, devour;
        int devourLeft;
        int air = -1, drowned;
        boolean madness;
    }

    private static final Map<UUID, State> STATE = new HashMap<>();

    private RareSkills() {}

    private static State state(Entity e) {
        return STATE.computeIfAbsent(e.getUUID(), k -> new State());
    }

    @Nullable
    private static State peek(Entity e) {
        return STATE.get(e.getUUID());
    }

    private static long now(Entity e) {
        return e.level().getGameTime();
    }

    public static boolean overdrive(Entity e) {
        State s = peek(e);
        return s != null && s.overdrive > now(e);
    }

    public static boolean clairvoyance(Entity e) {
        State s = peek(e);
        return s != null && s.clair > now(e);
    }

    public static boolean oracle(@Nullable Entity e) {
        State s = e == null ? null : peek(e);
        return s != null && s.oracle > now(e);
    }

    public static boolean madness(Entity e) {
        State s = peek(e);
        return s != null && s.madness;
    }

    /** 悪食の盾の間か(攻撃できない)。 */
    public static boolean devouring(Entity e) {
        State s = peek(e);
        return s != null && s.devour > now(e) && s.devourLeft > 0;
    }

    /** 超加速で溺れの傷を受けた回数(GameTest 用)。 */
    public static int drowned(Entity e) {
        State s = peek(e);
        return s == null ? 0 : s.drowned;
    }

    /** スキルの待ち時間に掛ける倍率(SkillRunner)。 */
    public static float cooldownScale(Entity e) {
        return overdrive(e) ? OVERDRIVE_COOLDOWN : 1F;
    }

    /** Epic Fight のスタミナの消費(回避。ガードの間は除く)に掛ける倍率(ManaBridgeEvents)。 */
    public static float dodgeScale(Entity e, boolean guarding) {
        return !guarding && overdrive(e) ? OVERDRIVE_DODGE : 1F;
    }

    // ---- 使う

    public static int cast(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade) {
        int d = Math.max(20, def.extra().duration());
        Vec3 feet = caster.position();
        float yaw = caster.getYRot();
        return switch (def.spell()) {
            case "overdrive" -> {
                State s = state(caster);
                s.overdrive = now(caster) + d;
                if (s.air < 0) s.air = caster.getAirSupply();
                modifier(caster, Attributes.MOVEMENT_SPEED, MOVE_ID, OVERDRIVE_MOVE, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                modifier(caster, ModAttributes.ATTACK_SPEED_TIER, TIER_ID, OVERDRIVE_ATTACK_TIER, AttributeModifier.Operation.ADD_VALUE);
                BuffAuras.mark(caster, def.color(), d);   // 効いている間の演出(2026-11-25)
                yield 1;
            }
            case "clairvoyance" -> {
                state(caster).clair = now(caster) + d;
                modifier(caster, ModAttributes.CRIT_CHANCE, CRIT_ID, CLAIR_CRIT, AttributeModifier.Operation.ADD_VALUE);
                BuffAuras.mark(caster, def.color(), d);
                caster.addEffect(new MobEffectInstance(MobEffects.DARKNESS, d, 0, false, false));
                glow(level, caster);
                yield 1;
            }
            case "time_debt" -> {
                List<LivingEntity> foes = foes(level, caster, feet, def.radius());
                for (LivingEntity f : foes) {
                    modifier(f, Attributes.MOVEMENT_SPEED, DEBT_ID, DEBT_FOE, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                    // 別の人が掛け直した時は新しい方を残す(前の予約が新しい遅さを早く外さないように。2026-11-26 の点検で直した)
                    AttributeModifier mine = f.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(DEBT_ID);
                    Scheduler.later(level, d, () -> {
                        if (f.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(DEBT_ID) == mine) unmodifier(f, Attributes.MOVEMENT_SPEED, DEBT_ID);
                    });
                }
                // 借りた時を返す: 終わると同じ長さ、自分が遅くなる
                Scheduler.later(level, d, () -> {
                    if (!caster.isAlive()) return;
                    modifier(caster, Attributes.MOVEMENT_SPEED, DEBT_SELF_ID, DEBT_SELF, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                    Scheduler.later(level, d, () -> unmodifier(caster, Attributes.MOVEMENT_SPEED, DEBT_SELF_ID));
                });
                yield foes.size();
            }
            case "madness" -> {
                caster.setHealth(1F);
                state(caster).madness = true;
                yield 1;
            }
            case "blaze_rush" -> rush(level, caster, def, grade);
            case "burst_orb" -> {
                MagicBolt orb = MagicBolt.shoot(caster, grade, (float) (def.scale() * ORB_DIRECT));
                if (orb == null) yield 0;
                orb.setArrow(false);
                orb.setStyle(MagicBolt.STYLE_FIREBALL);   // 燃え盛る火の玉(2026-11-23)
                orb.setColor(def.color());
                orb.setSkill(def);
                orb.setLife(ORB_LIFE);
                orb.setDeltaMovement(orb.getDeltaMovement().normalize().scale(MagicBolt.SPEED * ORB_SPEED));
                // 口元の閃きは出さない(手の先で膨らんだ火の玉がそのまま飛ぶ。2026-11-23)
                yield 1;
            }
            case "oracle" -> {
                state(caster).oracle = now(caster) + d;
                yield 1;
            }
            case "devour_shield" -> {
                State s = state(caster);
                s.devour = now(caster) + d;
                s.devourLeft = DEVOUR_COUNT;
                com.mmmo.skill.fx.Wards.raise(caster, com.mmmo.skill.fx.Wards.Style.MAW, def.color(), d, DEVOUR_COUNT, RareSkills::devouring);   // 前の渦と牙(2026-12-08)
                yield 1;
            }
            default -> {
                // カジノの景品だけのレアスキル(2026-11-27)
                int n = CasinoSkills.cast(level, caster, def, grade);
                if (n >= 0) yield n;
                Mmmo.LOGGER.error("レアスキル {} は無い", def.spell());
                yield 0;
            }
        };
    }

    /** 爆炎: 後ろで爆ぜて跳び、狙った敵を斬って爆破する。 */
    private static int rush(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade) {
        Vec3 from = caster.position();
        Vec3 look = SkillEffects.facing(caster);
        LivingEntity t = aimed(level, caster, RUSH_RANGE, RUSH_ANGLE);
        Vec3 to;
        if (t != null) {
            Vec3 dir = new Vec3(t.getX() - from.x, 0, t.getZ() - from.z);
            double len = dir.length();
            // 敵の足元の高さへ跳ぶ(依頼者の指摘 2026-11-24「爆炎 敵に飛んでなくない？」: 前は自分の足の高さのまま地面すれすれを線で調べ、坂や段差で手前に止まっていた)
            to = len > RUSH_STOP ? from.add(dir.normalize().scale(len - RUSH_STOP)) : from;
            to = new Vec3(to.x, t.getY(), to.z);
            caster.setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
            look = dir.lengthSqr() > 1.0E-6 ? dir.normalize() : look;
        } else {
            to = from.add(look.scale(RUSH_FALLBACK));
        }
        Vec3 end = leapTo(caster, to);
        float yaw = caster.getYRot();
        boom(level, caster, from.subtract(look.scale(0.6)), 1.2F, def.color(), false);
        SkillFx.send(level, SkillFx.Kind.FIRE_TRAIL, from, yaw, (float) from.distanceTo(end), 0, def.color(), false, caster);   // 炎の道
        float atk = (float) caster.getAttributeValue(Attributes.ATTACK_DAMAGE);
        List<LivingEntity> cut = new ArrayList<>();
        for (LivingEntity f : foes(level, caster, end, def.radius())) {
            Vec3 d = f.position().subtract(end);
            Vec3 flat = new Vec3(d.x, 0, d.z);
            if (flat.lengthSqr() < 1.0 || flat.normalize().dot(look) > Math.cos(Math.toRadians(70))) cut.add(f);
        }
        if (t != null && !cut.contains(t)) cut.add(t);
        // 跳んだ線の上の敵も斬る(依頼者の指示 2026-11-24: 移動して攻撃するスキルは移動中の敵にも当てる)
        for (LivingEntity f : foes(level, caster, from.add(end).scale(0.5), from.distanceTo(end) / 2 + SkillEffects.PATH_WIDTH))
            if (!cut.contains(f) && SkillEffects.flatDistToSegment(f.position(), from, end) <= SkillEffects.PATH_WIDTH + f.getBbWidth() / 2) cut.add(f);
        int hits = SkillEffects.strikeAll(level, caster, def, grade, cut, atk * def.scale());
        Vec3 at = t != null ? t.position() : end.add(look.scale(1.5));
        hits += SkillEffects.strikeAll(level, caster, def, grade, foes(level, caster, at, def.radius()), atk * def.scale() * RUSH_BLAST);
        boom(level, caster, at, (float) def.radius(), def.color(), true);
        return hits;
    }

    /** 爆裂の玉が敵か地面に当たった所(MagicBolt.onHit)。 */
    public static void burst(ServerLevel level, LivingEntity owner, SkillDef def, Vec3 at) {
        float atk = (float) owner.getAttributeValue(Attributes.ATTACK_DAMAGE);
        SkillEffects.strikeAll(level, owner, def, HitGrade.HEAVY, foes(level, owner, at, def.radius()), atk * def.scale());
        boom(level, owner, at, (float) def.radius(), def.color(), true, com.mmmo.skill.fx.BookFx.angle(def, 360));
    }

    /** 炎の爆発(client/fx/Blaze: 火の玉が膨らみ、衝撃の輪が当たりの半径まで、煙・火の粉・焦げ跡。2026-11-23)。地形は壊さない。 */
    private static void boom(ServerLevel level, LivingEntity owner, Vec3 at, float size, int color, boolean heavy) {
        boom(level, owner, at, size, color, heavy, 360);
    }

    private static void boom(ServerLevel level, LivingEntity owner, Vec3 at, float size, int color, boolean heavy, float angle) {
        SkillFx.send(level, SkillFx.Kind.EXPLOSION, at, 0F, size, angle, color, heavy, owner);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, heavy ? 1.0F : 0.6F, 1.1F);
    }

    // ---- 神託(MagicBolt.tick から)

    /** 弾の向きを、狙いに一番近い敵へ向け直した速さ。追わない時は null。相手は最初に 1 度だけ選ぶ。 */
    @Nullable
    public static Vec3 steer(MagicBolt bolt, LivingEntity owner) {
        if (!(bolt.level() instanceof ServerLevel level)) return null;
        int id = bolt.homingId();
        if (id == MagicBolt.NO_HOMING) {
            if (!oracle(owner)) {
                bolt.setHomingId(MagicBolt.NOT_HOMING);
                return null;
            }
            LivingEntity t = aimed(level, owner, ORACLE_RANGE, ORACLE_ANGLE);
            bolt.setHomingId(t == null ? MagicBolt.NOT_HOMING : t.getId());
            id = bolt.homingId();
        }
        if (id == MagicBolt.NOT_HOMING) return null;
        Entity e = level.getEntity(id);
        if (!(e instanceof LivingEntity t) || !t.isAlive()) return null;
        Vec3 to = t.getBoundingBox().getCenter().subtract(bolt.position());
        double speed = Math.max(bolt.getDeltaMovement().length(), 0.3);
        return to.lengthSqr() < 1.0E-6 ? null : to.normalize().scale(speed);
    }

    // ---- 時の流れ

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        State s = peek(p);
        if (s == null) return;
        long now = now(p);
        if (!p.isAlive()) {
            end(p);
            return;
        }
        if (s.overdrive > 0) {
            if (s.overdrive > now) {
                // 酸素: 自分の数で通常の 3 倍(1 tick に 3)減らし、毎 tick 上書きする(陸の回復も止まる)。尽きると溺れの傷
                s.air = (s.air < 0 ? p.getAirSupply() : s.air) - AIR_RATE;
                if (s.air <= -20) {
                    s.air = 0;
                    s.drowned++;
                    com.mmmo.combat.EnvHurt.own(p, p.damageSources().drown(), DROWN_DAMAGE);
                }
                p.setAirSupply(s.air);
            } else {
                s.overdrive = 0;
                s.air = -1;
                unmodifier(p, Attributes.MOVEMENT_SPEED, MOVE_ID);
                unmodifier(p, ModAttributes.ATTACK_SPEED_TIER, TIER_ID);
            }
        }
        if (s.clair > 0) {
            if (s.clair > now) {
                if (p.tickCount % 10 == 0) glow(p.serverLevel(), p);
            } else {
                s.clair = 0;
                unmodifier(p, ModAttributes.CRIT_CHANCE, CRIT_ID);
            }
        }
        if (s.oracle > 0 && s.oracle <= now) s.oracle = 0;
    }

    /** 狂気: 次に与える 1 撃を 5 倍にして解く。 */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getEntity() == p) return;
        State s = peek(p);
        if (s == null || !s.madness) return;
        s.madness = false;
        com.mmmo.combat.DamageSum.outMult(event.getEntity(), event.getSource(), MADNESS_SCALE);   // 足し算(2026-11-25)
        if (p.level() instanceof ServerLevel level) SkillFx.send(level, SkillFx.Kind.IMPACT, event.getEntity().position().add(0, 1, 0), 0F, 2F, 0, 0xB0102A, true);
    }

    /** 悪食の盾: ガードで受けた攻撃を消してマナへ(Epic Fight のガードより先に見る)。その間は自分の攻撃が通らない。 */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void onIncoming(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer atk && atk != event.getEntity() && devouring(atk)) {
            event.setCanceled(true);
            return;
        }
        if (event.getEntity() instanceof ServerPlayer p && event.getSource().getEntity() != null && absorb(p, event.getAmount())) event.setCanceled(true);
    }

    /** 悪食の盾で飲み込めたら、マナにして true。 */
    public static boolean absorb(ServerPlayer p, float amount) {
        if (!devouring(p) || !guarding(p)) return false;
        State s = state(p);
        var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
        float max = (float) p.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA);
        magic.setMana(Math.min(max, magic.getMana() + amount * DEVOUR_MANA));
        if (p.connection != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new io.redspace.ironsspellbooks.network.SyncManaPacket(magic));
        if (--s.devourLeft <= 0) s.devour = 0;
        com.mmmo.skill.fx.Wards.count(p, com.mmmo.skill.fx.Wards.Style.MAW, s.devourLeft, com.mmmo.skill.fx.Wards.BITE);   // 牙が噛み合う(2026-12-08)
        return true;
    }

    /** ガードしているか(テストでは強制できる)。 */
    public static java.util.function.Predicate<ServerPlayer> guardTest = null;

    private static boolean guarding(ServerPlayer p) {
        if (guardTest != null) return guardTest.test(p);
        var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(p, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
        return patch != null && com.mmmo.combat.weapon.Shield.guarding(patch);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        end(event.getEntity());
        STATE.remove(event.getEntity().getUUID());
    }

    /** 全部の状態を解く(死んだ・抜けた)。 */
    public static void end(LivingEntity e) {
        CasinoSkills.end(e);
        State s = peek(e);
        if (s == null) return;
        s.overdrive = s.clair = s.oracle = s.devour = 0;
        s.devourLeft = 0;
        s.air = -1;
        s.madness = false;
        unmodifier(e, Attributes.MOVEMENT_SPEED, MOVE_ID);
        unmodifier(e, ModAttributes.ATTACK_SPEED_TIER, TIER_ID);
        unmodifier(e, ModAttributes.CRIT_CHANCE, CRIT_ID);
        unmodifier(e, Attributes.MOVEMENT_SPEED, DEBT_SELF_ID);
    }

    // ---- 道具

    private static void glow(ServerLevel level, LivingEntity caster) {
        for (LivingEntity f : foes(level, caster, caster.position(), CLAIR_RANGE))
            f.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
    }

    private static void modifier(LivingEntity e, Holder<Attribute> attr, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        AttributeInstance a = e.getAttribute(attr);
        if (a == null) return;
        a.removeModifier(id);
        a.addTransientModifier(new AttributeModifier(id, amount, op));
    }

    private static void unmodifier(LivingEntity e, Holder<Attribute> attr, ResourceLocation id) {
        AttributeInstance a = e.getAttribute(attr);
        if (a != null) a.removeModifier(id);
    }

    private static List<LivingEntity> foes(ServerLevel level, LivingEntity caster, Vec3 center, double radius) {
        AABB box = new AABB(center, center).inflate(radius, 3, radius);
        return level.getEntitiesOfClass(LivingEntity.class, box, t -> SkillEffects.canHit(caster, t) && t.position().distanceToSqr(center) <= radius * radius + 4);
    }

    /** 狙い(見ている向き)に一番近い敵(角度 angle 度・距離 range の内、見えている物)。 */
    @Nullable
    public static LivingEntity aimed(ServerLevel level, LivingEntity caster, double range, double angle) {
        Vec3 eye = caster.getEyePosition();
        Vec3 dir = caster.getLookAngle();
        double best = Math.cos(Math.toRadians(angle));
        LivingEntity out = null;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(range),
                e -> e != caster && e.isAlive() && (e instanceof Enemy || SkillEffects.canHit(caster, e)) && !(e instanceof net.minecraft.world.entity.player.Player))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double len = to.length();
            if (len < 1.0E-3 || len > range) continue;
            double cos = to.dot(dir) / len;
            if (cos <= best || !caster.hasLineOfSight(e)) continue;
            best = cos;
            out = e;
        }
        return out;
    }

    /**
     * 跳んで動かす: 体の高さ(足 + RUSH_CLEAR)の線で壁を調べ、当たったら手前で止まる。着いた所の足元へ下ろす(爆炎。2026-11-24)。
     * 足元すれすれの線だと、坂や 1 段の段差で手前に止まってしまう。
     */
    private static Vec3 leapTo(LivingEntity e, Vec3 to) {
        Vec3 up = new Vec3(0, RUSH_CLEAR, 0);
        Vec3 from = e.position().add(up);
        var hit = e.level().clip(new net.minecraft.world.level.ClipContext(from, to.add(up), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, e));
        Vec3 end = hit.getLocation().subtract(up);
        Vec3 back = end.subtract(e.position());
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS && back.lengthSqr() > 0.36) end = end.subtract(back.normalize().scale(0.6));
        // 足元へ下ろす(下へ 3 ブロックまで)
        var ground = e.level().clip(new net.minecraft.world.level.ClipContext(end.add(up), end.subtract(0, 3, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, e));
        if (ground.getType() != net.minecraft.world.phys.HitResult.Type.MISS) end = new Vec3(end.x, ground.getLocation().y, end.z);
        e.teleportTo(end.x, end.y, end.z);
        if (e instanceof net.neoforged.neoforge.common.util.FakePlayer) e.setPos(end);
        e.hurtMarked = true;
        return end;
    }

    /** 壁に当たる手前まで動かす。着いた所を返す(skill/Tricks と同じ形)。 */
    private static Vec3 moveTo(LivingEntity e, Vec3 to) {
        Vec3 from = e.position().add(0, 0.5, 0);
        var hit = e.level().clip(new net.minecraft.world.level.ClipContext(from, to.add(0, 0.5, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, e));
        Vec3 end = hit.getLocation().subtract(0, 0.5, 0);
        Vec3 back = end.subtract(e.position());
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS && back.lengthSqr() > 0.36) end = end.subtract(back.normalize().scale(0.6));
        e.teleportTo(end.x, end.y, end.z);
        if (e instanceof net.neoforged.neoforge.common.util.FakePlayer) e.setPos(end);   // テスト用のプレイヤーは通信の移動が効かない
        e.hurtMarked = true;
        return end;
    }
}
