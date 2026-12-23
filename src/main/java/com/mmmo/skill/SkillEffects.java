package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.Crit;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import com.mmmo.mob.status.Statuses;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** スキルの効果(サーバー)。SkillRunner が、動きの「当たりの始まり」の tick に呼ぶ。 */
public final class SkillEffects {

    /** 範囲の上下の広さ(足元から下・上へ)。 */
    private static final double AREA_BELOW = 1.0, AREA_ABOVE = 3.0;
    /** 踏み込むスキルの通った線の幅(線から横に。ブロック。私の判断: 突進の技 Tricks.LINE_WIDTH と同じ)。 */
    public static final double PATH_WIDTH = 1.3;
    /** 今出している踏み込むスキルの踏み込みの始まり(SkillRunner.release が出す間だけ。無ければ null)。範囲の技は、ここから今の所までの線の上の敵にも当てる。 */
    @javax.annotation.Nullable
    public static Vec3 pathFrom;

    /** 今、スキルの傷を与えている最中か(クリティカルと必殺ゲージの判定用)。0 = いいえ、1 = スキル、2 = 必殺技。 */
    private static int applying;
    /** 与えている最中のスキルの段階。 */
    private static HitGrade applyingGrade = HitGrade.LIGHT;
    /** 与えている最中のスキル(skill/MagicSkills が、魔法スキルかを見る)。 */
    @javax.annotation.Nullable
    private static SkillDef applyingDef;

    private SkillEffects() {}

    /** スキル(必殺技を含む)の傷を与えている最中か。 */
    public static boolean applying() {
        return applying != 0;
    }

    /** 与えている最中のスキルの段階(applying の時だけ意味がある)。 */
    public static HitGrade currentGrade() {
        return applyingGrade;
    }

    /** 与えている最中のスキル(applying の時だけ意味がある。無ければ null)。 */
    @javax.annotation.Nullable
    public static SkillDef currentDef() {
        return applyingDef;
    }

    /** 必殺技の傷を与えている最中か(必殺技でゲージを溜めない)。 */
    public static boolean applyingUltimate() {
        return applying == 2;
    }

    /** 効果を出す。当たった数(呪文は 1 = 唱えた、0 = 唱えられない)を返す。 */
    public static int apply(LivingEntity caster, SkillDef def, HitGrade grade) {
        if (!(caster.level() instanceof ServerLevel level) || !caster.isAlive()) return 0;
        com.mmmo.skill.fx.SkillFx.play(level, caster, def);   // 自作のエフェクト(依頼者の指示 2026-11-16)
        return switch (def.effect()) {
            case SkillDef.AREA -> areaHits(level, caster, def, grade);
            case SkillDef.PROJECTILE -> {
                String sid = com.mmmo.skill.SkillDefs.idOf(def);
                boolean freeArrows = sid != null && com.mmmo.combat.shot.Arrows.ARROWLESS.contains(sid);
                // 動きが連撃(hits が 2 つ以上: 速射)なら、離れの時刻ごとに 1 本ずつ(2026-11-20)
                int[] at = com.mmmo.combat.motion.MotionTiming.hitTicks(com.mmmo.combat.motion.MotionTiming.hits(def.motion()));
                if (at.length > 1) {
                    for (int i = 0; i < at.length; i++) {
                        int k = i;
                        Runnable fire = () -> {
                            if (!caster.isAlive()) return;
                            MagicBolt bolt = MagicBolt.shoot(caster, k == at.length - 1 ? HitGrade.HEAVY : HitGrade.LIGHT, def.scale(), 0F);
                            if (bolt == null) return;
                            bolt.setColor(def.color());
                            bolt.setSkill(def);
                            if (def.extra().pierce()) bolt.setPierce(true);
                            if (def.color() == MagicBolt.ARROW_COLOR || MagicBolt.isBow(caster))
                                level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), net.minecraft.sounds.SoundEvents.ARROW_SHOOT, net.minecraft.sounds.SoundSource.PLAYERS, 1F, 1.1F + 0.1F * k);
                        };
                        if (at[i] == 0) fire.run();
                        else com.mmmo.core.Scheduler.later(level, at[i], fire);
                    }
                    yield at.length;
                }
                if (freeArrows) com.mmmo.combat.shot.Arrows.FREE.set(true);
                // 弾の数が 2 つ以上なら、狙いを中心に spread 度ずつ開いた扇の形に撃つ
                int shot = 0, n = def.extra().count();
                for (int k = 0; k < n; k++) {
                    MagicBolt bolt = MagicBolt.shoot(caster, grade, def.scale() * (def.ultimate() ? com.mmmo.loot.Cards.ultimateScale(caster) * com.mmmo.desaria.Desarias.ultimateScale(caster) : 1F), (k - (n - 1) / 2F) * def.extra().spread());
                    if (bolt == null) continue;
                    bolt.setColor(def.color());
                    bolt.setSkill(def);
                    if ("ace_card".equals(com.mmmo.skill.SkillDefs.idOf(def))) bolt.setStyle(MagicBolt.STYLE_CARD);   // 回りながら飛ぶ光る札(2026-11-24)
                    bolt.setPierce(def.extra().pierce());
                    shot++;
                }
                com.mmmo.combat.shot.Arrows.FREE.set(false);
                // 弓の矢のスキルはバニラの弓の音(依頼者の指示 2026-11-16)
                if (shot > 0 && def.color() == MagicBolt.ARROW_COLOR)
                    level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), net.minecraft.sounds.SoundEvents.ARROW_SHOOT, net.minecraft.sounds.SoundSource.PLAYERS, 1F, 1F / (level.getRandom().nextFloat() * 0.4F + 1.2F) + 0.5F);
                yield shot;
            }
            case SkillDef.SPELL -> spell(level, caster, def);
            case SkillDef.TAUNT -> com.mmmo.mob.Taunt.apply(level, caster, def.radius(), def.extra().duration(), def.scale());
            case SkillDef.HEAL -> heal(caster, def);
            case SkillDef.BUFF -> buff(caster, def);
            case SkillDef.FIELD -> {
                Vec3 center = caster.position().add(facing(caster).scale(def.forward()));
                repeat(level, caster, def, grade, SkillDef.FIELD_INTERVAL, () -> center, false);
                yield 1;
            }
            case SkillDef.SUMMON -> {
                repeat(level, caster, def, grade, SkillDef.SUMMON_INTERVAL, caster::position, true);
                yield 1;
            }
            case Tricks.EFFECT -> Tricks.cast(level, caster, def, grade);
            case RareSkills.EFFECT -> RareSkills.cast(level, caster, def, grade);   // レアのアクティブスキル(2026-11-17)
            case SupportSkills.EFFECT -> SupportSkills.cast(level, caster, def, grade);   // 補助のアクティブスキル(2026-11-17)
            case DualBlade.EFFECT -> DualBlade.cast(level, caster, def, grade);   // 双剣士の連撃(2026-11-17)
            case JobSkills.EFFECT -> JobSkills.cast(level, caster, def, grade);   // 狩人の罠・狂戦士・投刃士・吟遊詩人・魔剣士(2026-11-25)
            case com.mmmo.skill.summon.Summons.EFFECT -> com.mmmo.skill.summon.Summons.cast(level, caster, def, grade);   // 召喚士(2026-11-22)
            case com.mmmo.skill.summon.Necromancy.EFFECT -> com.mmmo.skill.summon.Necromancy.cast(level, caster, def, grade);   // 死霊術師(2026-11-22)
            case com.mmmo.skill.puppet.Puppets.EFFECT -> com.mmmo.skill.puppet.Puppets.cast(level, caster, def, grade);   // 傀儡子(2026-11-17)   // 新しいスキル(2026-11-16。skill/Tricks)
            case SkillDef.REVIVE -> {
                // 構えの間に相手が離れた・帰還した時は何も起きない
                ServerPlayer target = caster instanceof ServerPlayer p ? com.mmmo.party.Downed.target(p, def.radius()) : null;
                yield target != null && com.mmmo.party.Downed.revive(target, (ServerPlayer) caster, def.scale()) ? 1 : 0;
            }
            default -> {
                Mmmo.LOGGER.error("スキルの効果 {} は無い", def.effect());
                yield 0;
            }
        };
    }

    /** 体の向き(水平)。 */
    public static Vec3 facing(LivingEntity e) {
        return Vec3.directionFromRotation(0F, e.getYRot());
    }

    /** 背後からの攻撃として扱う最中の深さ(裂け目刺し。依頼者の指示 2026-11-19: 背後攻撃が確定)。 */
    private static int forcedBehind;

    /** 背後からの攻撃が確定している最中か(背後の判定は全部これを先に見る: ここ・playerclass/Mastery.facing)。 */
    public static boolean forcedBehind() {
        return forcedBehind != 0;
    }

    /** run の間に与える傷を、向きに関係なく背後からの攻撃として扱う(パッシブ・熟練・倒した数の背後も)。 */
    public static <T> T asBehind(java.util.function.Supplier<T> run) {
        forcedBehind++;
        try {
            return run.get();
        } finally {
            forcedBehind--;
        }
    }

    /** caster が target の背後に居るか(target の体の向きと、caster から target への向きが 60 度以内で揃う)。背後が確定している最中は常に真。 */
    public static boolean behind(LivingEntity caster, LivingEntity target) {
        if (forcedBehind()) return true;
        Vec3 to = new Vec3(target.getX() - caster.getX(), 0, target.getZ() - caster.getZ());
        if (to.lengthSqr() < 1.0e-6) return false;
        Vec3 face = Vec3.directionFromRotation(0F, target.yBodyRot);
        return face.dot(to.normalize()) > 0.5;
    }

    /**
     * 範囲の技。動きが連撃(動きの表の hits が 2 つ以上)なら、傷の合計を変えずに等分し、振りの頂点ごとに当てる(2026-11-20。最後の一撃だけ強い演出)。
     */
    private static int areaHits(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade) {
        int[] at = com.mmmo.combat.motion.MotionTiming.hitTicks(com.mmmo.combat.motion.MotionTiming.hits(def.motion()));
        Aim aim = areaAim(level, caster, def);   // 連撃で写した def は名前で引けないので、中心は元の def で決める
        Vec3 path = pathFrom;
        if (at.length <= 1) return area(level, caster, def, grade, aim, path);
        SkillDef each = def.withScale(def.scale() / at.length);
        for (int i = 1; i < at.length; i++) {
            HitGrade g = i == at.length - 1 ? grade : HitGrade.LIGHT;
            com.mmmo.core.Scheduler.later(level, at[i], () -> {
                if (caster.isAlive()) area(level, caster, each, g, aim, path);
            });
        }
        return area(level, caster, each, HitGrade.LIGHT, aim, path);
    }

    /** 空へ射上げる技(矢の雨。Arrows.SKY_SHOT)が落ちる所を探す遠さ(ブロック。依頼者の指摘 2026-11-22「遠くの敵に当たらない」。私の判断)。 */
    public static final double SKY_RANGE = 24.0;
    /** 狙った敵を追うのは、術者からこの距離まで(後ろへ跳んだ分の余裕を足す。瞬間移動した敵は追わない)。 */
    private static final double SKY_FOLLOW = SKY_RANGE + 8;
    /** 狙いを覚えておく間(tick)。構え(演出)で決めた所へ、効果の時にも落とす。 */
    private static final long SKY_KEEP = 60;
    /** 術者 → 狙った敵(-1 = 居ない)、落ちる所、決めた時刻。場所で覚える(後ろへ跳んでから当てるので、前への距離で覚えると手前にずれる。2026-12-23)。 */
    private record SkyAim(int target, Vec3 at, long time) {}

    /** 範囲の技の中心: at があればその場所、無ければ術者の前 forward ブロック(高さは y)。 */
    private record Aim(double forward, double y, @javax.annotation.Nullable Vec3 at) {}

    private static final java.util.Map<Integer, SkyAim> SKY_AIM = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 空へ射上げる技の落ちる所までの前の距離を決めて覚える(SkillFx の構えから)。見ている向きの線から横に半径の 8 割以内で、SKY_RANGE までの敵のうち、
     * 狙いの向きに一番近い敵の所。敵がいなければ見ている先の地面、それも無ければ技の決まった距離。空へ射上げる技でなければ def.forward。
     */
    public static float skyForward(LivingEntity caster, SkillDef def) {
        String id = com.mmmo.skill.SkillDefs.idOf(def);
        if (id == null || !com.mmmo.combat.shot.Arrows.SKY_SHOT.contains(id) || !(caster.level() instanceof ServerLevel level)) return def.forward();
        Vec3 flat = facing(caster), eye = caster.getEyePosition(), look = caster.getLookAngle();
        double dist = -1, y = caster.getY(), bestDot = -2;
        LivingEntity best = null;
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(SKY_RANGE), t -> canHit(caster, t))) {
            Vec3 d = t.position().subtract(caster.position());
            double along = d.x * flat.x + d.z * flat.z, side = Math.abs(d.x * flat.z - d.z * flat.x);
            if (along <= 0 || along > SKY_RANGE || side > def.radius() * 0.8) continue;
            double dot = t.getBoundingBox().getCenter().subtract(eye).normalize().dot(look);
            if (dot > bestDot) {
                bestDot = dot;
                best = t;
                dist = along;
                y = t.getY();
            }
        }
        if (dist < 0) {
            var hit = level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(look.scale(SKY_RANGE)), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, caster));
            if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
                Vec3 d = hit.getLocation().subtract(caster.position());
                dist = Math.max(2.0, d.x * flat.x + d.z * flat.z);
                y = hit.getLocation().y;
            } else {
                dist = def.forward();
            }
        }
        Vec3 at = best != null ? best.position() : new Vec3(caster.getX() + flat.x * dist, y, caster.getZ() + flat.z * dist);
        SKY_AIM.put(caster.getId(), new SkyAim(best == null ? -1 : best.getId(), at, level.getGameTime()));
        return (float) dist;
    }

    /** 空へ射上げる技が落ちる所: 狙った敵の今の足元(依頼者の決定 2026-12-23「目の前の敵を中心に」)。敵が居なければ決めた所。覚えが無いか古ければ今決める。 */
    public static Vec3 skyCenter(ServerLevel level, LivingEntity caster, SkillDef def) {
        SkyAim a = SKY_AIM.get(caster.getId());
        if (a == null || level.getGameTime() - a.time() > SKY_KEEP) {
            skyForward(caster, def);
            a = SKY_AIM.get(caster.getId());
        }
        return a.target() >= 0 && level.getEntity(a.target()) instanceof LivingEntity t && t.isAlive() && t.distanceToSqr(caster) <= SKY_FOLLOW * SKY_FOLLOW ? t.position() : a.at();
    }

    /** 範囲の技の中心(空へ射上げる技は skyCenter)。 */
    private static Aim areaAim(ServerLevel level, LivingEntity caster, SkillDef def) {
        String id = com.mmmo.skill.SkillDefs.idOf(def);
        if (id == null || !com.mmmo.combat.shot.Arrows.SKY_SHOT.contains(id)) return new Aim(def.forward(), caster.getY(), null);
        Vec3 at = skyCenter(level, caster, def);
        return new Aim(0, at.y, at);
    }

    private static int area(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade, Aim aim, @javax.annotation.Nullable Vec3 path) {
        Vec3 look = facing(caster);
        Vec3 center = aim.at() != null ? aim.at() : caster.position().add(look.scale(aim.forward()));
        AABB box = new AABB(center.x - def.radius(), aim.y() - AREA_BELOW, center.z - def.radius(),
                center.x + def.radius(), aim.y() + AREA_ABOVE, center.z + def.radius()).inflate(1.0);
        Vec3 pathTo = caster.position();
        if (path != null && path.distanceToSqr(pathTo) < 0.25) path = null;
        if (path != null) box = box.minmax(new AABB(path, pathTo).inflate(PATH_WIDTH + 1, AREA_ABOVE, PATH_WIDTH + 1));
        float damage = (float) (caster.getAttributeValue(Attributes.ATTACK_DAMAGE) * def.scale()) * (def.ultimate() ? com.mmmo.loot.Cards.ultimateScale(caster) * com.mmmo.desaria.Desarias.ultimateScale(caster) : 1F);
        DamageSource source = caster instanceof Player p ? caster.damageSources().playerAttack(p) : caster.damageSources().mobAttack(caster);
        double halfAngle = Math.toRadians(def.angle() / 2.0);
        int hits = 0;
        int before = applying;
        HitGrade beforeGrade = applyingGrade;
        SkillDef beforeDef = applyingDef;
        applying = def.ultimate() ? 2 : 1;
        applyingGrade = grade;
        applyingDef = def;
        try {
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, t -> canHit(caster, t))) {
                Vec3 d = target.position().subtract(center);
                double dist = Math.sqrt(d.x * d.x + d.z * d.z);
                // 踏み込みの通った線の上の敵(範囲の外でも当てる)
                boolean onPath = path != null && flatDistToSegment(target.position(), path, pathTo) <= PATH_WIDTH + target.getBbWidth() / 2
                        && target.getY() >= Math.min(path.y, pathTo.y) - AREA_BELOW && target.getY() <= Math.max(path.y, pathTo.y) + AREA_ABOVE;
                if (!onPath && dist > def.radius() + target.getBbWidth() / 2) continue;
                if (!onPath && def.angle() < 360F) {
                    Vec3 fromCaster = target.position().subtract(caster.position());
                    Vec3 flat = new Vec3(fromCaster.x, 0, fromCaster.z);
                    if (flat.lengthSqr() > 1.0 && Math.acos(Math.max(-1, Math.min(1, flat.normalize().dot(look)))) > halfAngle) continue;
                }
                target.invulnerableTime = 0;
                if (behind(caster, target)) com.mmmo.combat.DamageSum.outSkill(target, source, (def.extra().backScale() - 1) * com.mmmo.mob.MobResist.keep(target, com.mmmo.mob.MobResist.BACK));   // 背後は技の倍率に比例(文のとおり 150%。依頼者の決定 2026-12-09)   // 背後は補正(足し算。2026-11-25)
                if (!target.hurt(source, damage)) continue;
                hits++;
                if (def.knockback() > 0) target.knockback(def.knockback(), -look.x, -look.z);
                if (def.launch() > 0) {
                    Vec3 v = target.getDeltaMovement();
                    target.setDeltaMovement(v.x, Math.max(v.y, def.launch()), v.z);
                }
                target.hurtMarked = true;
                boolean crit = Crit.consume(target);
                HitFeel.play(level, caster, target, HitFeel.hitPos(caster, target), crit ? Crit.grade(grade) : grade, crit ? Crit.COLOR : def.color());
                applyStatus(target, def, caster);
            }
        } finally {
            applying = before;
            applyingGrade = beforeGrade;
            applyingDef = beforeDef;
        }
        return hits;
    }

    /** a から b へ動いて、b の時点で後ろに置いてきた(通り抜けた)相手か。線からの横の幅は踏み込みの当たりと同じ PATH_WIDTH。 */
    public static boolean passed(Vec3 a, Vec3 b, Vec3 target, double targetWidth) {
        double mx = b.x - a.x, mz = b.z - a.z;
        if (mx * mx + mz * mz < 1 || (target.x - b.x) * mx + (target.z - b.z) * mz >= 0) return false;
        return flatDistToSegment(target, a, b) <= PATH_WIDTH + targetWidth / 2 && target.y >= Math.min(a.y, b.y) - AREA_BELOW && target.y <= Math.max(a.y, b.y) + AREA_ABOVE;
    }

    /** 横の距離で、点から線分 a-b までの距離。 */
    public static double flatDistToSegment(Vec3 pt, Vec3 a, Vec3 b) {
        double ax = a.x, az = a.z, bx = b.x - ax, bz = b.z - az, px = pt.x - ax, pz = pt.z - az;
        double len2 = bx * bx + bz * bz;
        double t = len2 < 1.0E-9 ? 0 : Math.max(0, Math.min(1, (px * bx + pz * bz) / len2));
        double dx = px - bx * t, dz = pz - bz * t;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** 定義の状態異常を付ける(無ければ何もしない)。 */
    public static void applyStatus(LivingEntity target, SkillDef def) {
        applyStatus(target, def, null);
    }

    /** 使った人つき(デザリアの「状態異常の持続」が掛かる)。 */
    public static void applyStatus(LivingEntity target, SkillDef def, @javax.annotation.Nullable LivingEntity caster) {
        def.status().ifPresent(s -> BuiltInRegistries.MOB_EFFECT.getHolder(s.effect()).ifPresent(h -> Statuses.apply(target, h, com.mmmo.desaria.Desarias.statusTicks(caster, s.ticks()),
                com.mmmo.playerclass.JobTraits.poisonAmp(caster, target, h), caster)));   // 毒術師: 毒が重なる。かけた人を覚える(2026-11-25)
    }

    /** 強化状態: status の効果を、本人(radius > 0 なら半径の中の同じパーティの仲間も)に付ける。段階 = count。付けた人数を返す。 */
    private static int buff(LivingEntity caster, SkillDef def) {
        if (def.status().isEmpty()) return 0;
        var holder = BuiltInRegistries.MOB_EFFECT.getHolder(def.status().get().effect());
        if (holder.isEmpty()) return 0;
        java.util.List<LivingEntity> targets = new java.util.ArrayList<>();
        targets.add(caster);
        if (def.radius() > 0 && caster instanceof ServerPlayer player) {
            double range = def.radius() * com.mmmo.passive.Passives.clericRange(caster);   // 聖職者の誓い: 距離 2 倍
            for (ServerPlayer m : com.mmmo.party.Parties.sharing(player)) if (m != player && m.distanceToSqr(player) <= range * range) targets.add(m);
        }
        int ticks = (int) Math.round(def.status().get().ticks() * com.mmmo.passive.Passives.clericScale(caster)   // 聖職者の誓い: 長さ +50%
                * (holder.get().value().isBeneficial() ? com.mmmo.playerclass.JobTraits.healScale(caster) : 1));   // 賢者: 守りの長さ +50%
        for (LivingEntity t : targets) {
            t.addEffect(new net.minecraft.world.effect.MobEffectInstance(holder.get(), ticks, Math.max(0, def.extra().count() - 1)));
            if ("sage_ward".equals(SkillDefs.idOf(def))) {   // 護りの祈り: 光の幕と文字の輪(2026-12-08)
                var effect = holder.get();
                com.mmmo.skill.fx.Wards.raise(t, com.mmmo.skill.fx.Wards.Style.HOLY, def.color(), ticks, 0, e -> e.hasEffect(effect));
            } else if (holder.get().value().isBeneficial()) BuffAuras.mark(t, def.color(), ticks);   // 効いている間の演出(2026-11-25)
        }
        return targets.size();
    }

    /** 設置と召喚: duration の間、interval ごとに打つ。single = 一番近い敵 1 体だけ(召喚)。使った人が倒れたら止まる。 */
    private static void repeat(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade, int interval, java.util.function.Supplier<Vec3> center, boolean single) {
        int pulses = Math.max(1, def.extra().duration() / interval);
        for (int k = 0; k < pulses; k++) {
            com.mmmo.core.Scheduler.later(level, k * interval, () -> {
                if (caster.isAlive() && caster.level() == level) pulse(level, caster, def, grade, center.get(), single);
            });
        }
    }

    /** 場の 1 打: center の半径の中の敵へ 攻撃力 × scale。当たった数を返す。 */
    public static int pulse(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade, Vec3 center, boolean single) {
        float damage = (float) (caster.getAttributeValue(Attributes.ATTACK_DAMAGE) * def.scale());
        DamageSource source = caster instanceof Player p ? caster.damageSources().playerAttack(p) : caster.damageSources().mobAttack(caster);
        AABB box = new AABB(center.x - def.radius(), center.y - AREA_BELOW, center.z - def.radius(), center.x + def.radius(), center.y + AREA_ABOVE, center.z + def.radius());
        java.util.List<LivingEntity> targets = new java.util.ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, box, t -> canHit(caster, t) && t.position().subtract(center).horizontalDistance() <= def.radius() + t.getBbWidth() / 2));
        if (single && targets.size() > 1) {
            targets.sort(java.util.Comparator.comparingDouble(t -> t.distanceToSqr(center)));
            targets = targets.subList(0, 1);
        }
        // 場の縁の印(色だけ。見た目は後)
        for (int i = 0; i < 16 && !single; i++) {
            double a = Math.PI * 2 * i / 16;
            level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(Vec3.fromRGB24(def.color()).toVector3f(), 1F), center.x + Math.cos(a) * def.radius(), center.y + 0.2, center.z + Math.sin(a) * def.radius(), 1, 0, 0, 0, 0);
        }
        int hits = 0;
        int before = applying;
        HitGrade beforeGrade = applyingGrade;
        SkillDef beforeDef = applyingDef;
        applying = def.ultimate() ? 2 : 1;
        applyingGrade = grade;
        applyingDef = def;
        try {
            for (LivingEntity target : targets) {
                target.invulnerableTime = 0;
                if (!target.hurt(source, damage)) continue;
                hits++;
                boolean crit = Crit.consume(target);
                HitFeel.play(level, caster, target, HitFeel.hitPos(caster, target), crit ? Crit.grade(grade) : grade, crit ? Crit.COLOR : def.color());
                applyStatus(target, def, caster);
            }
        } finally {
            applying = before;
            applyingGrade = beforeGrade;
            applyingDef = beforeDef;
        }
        return hits;
    }

    /** 決めた相手へ、決めた量の傷を当てる(デザリアのスキル。打撃演出・状態異常・スキルの傷の扱いは pulse と同じ)。当てた数を返す。 */
    public static int strikeAll(ServerLevel level, LivingEntity caster, SkillDef def, HitGrade grade, java.util.Collection<LivingEntity> targets, float damage) {
        DamageSource source = caster instanceof Player p ? caster.damageSources().playerAttack(p) : caster.damageSources().mobAttack(caster);
        int hits = 0;
        int before = applying;
        HitGrade beforeGrade = applyingGrade;
        SkillDef beforeDef = applyingDef;
        applying = def.ultimate() ? 2 : 1;
        applyingGrade = grade;
        applyingDef = def;
        try {
            for (LivingEntity target : targets) {
                if (!target.isAlive()) continue;
                target.invulnerableTime = 0;
                if (behind(caster, target)) com.mmmo.combat.DamageSum.outSkill(target, source, (def.extra().backScale() - 1) * com.mmmo.mob.MobResist.keep(target, com.mmmo.mob.MobResist.BACK));   // 背後は技の倍率に比例(文のとおり 150%。依頼者の決定 2026-12-09)   // 背後は補正(足し算。2026-11-25)
                if (!target.hurt(source, damage)) continue;
                hits++;
                if (def.knockback() > 0) {
                    Vec3 away = target.position().subtract(caster.position());
                    if (away.horizontalDistanceSqr() > 1e-4) target.knockback(def.knockback(), -away.x, -away.z);
                }
                target.hurtMarked = true;
                boolean crit = Crit.consume(target);
                HitFeel.play(level, caster, target, HitFeel.hitPos(caster, target), crit ? Crit.grade(grade) : grade, crit ? Crit.COLOR : def.color());
                applyStatus(target, def, caster);
            }
        } finally {
            applying = before;
            applyingGrade = beforeGrade;
            applyingDef = beforeDef;
        }
        return hits;
    }

    /** 回復のスキル: 本人と、半径の中の同じパーティの仲間の体力を、最大体力 × scale だけ戻す。戻した人数を返す。 */
    private static int heal(LivingEntity caster, SkillDef def) {
        if (!(caster instanceof ServerPlayer player)) return 0;
        int n = 0;
        for (ServerPlayer m : com.mmmo.party.Parties.sharing(player)) {
            // 聖職者の誓い(パッシブ): 量 +50%・距離 2 倍
            double range = def.radius() * com.mmmo.passive.Passives.clericRange(player);
            if (!m.isAlive() || com.mmmo.party.Downed.is(m) || m.distanceToSqr(player) > range * range) continue;
            float before = m.getHealth();
            m.heal((float) (m.getMaxHealth() * def.scale() * com.mmmo.combat.DamageSum.sum(com.mmmo.passive.Passives.clericScale(player), com.mmmo.playerclass.JobTraits.healScale(player), com.mmmo.passive.Passives.healScale(player))));   // 賢者 +50%・慈愛(パッシブ)
            if (m != player) com.mmmo.playerclass.JobTraits.onHealed(player, m);
            if (m != player) com.mmmo.world.Raids.onHeal(player, m, m.getHealth() - before);   // レイドの貢献と敵視
            if (m != player) com.mmmo.mob.Aggro.onHeal(player, m.getHealth() - before);   // ボスと精鋭の敵視(2026-11-26)
            if (m != player && m.getHealth() > before) com.mmmo.passive.Passives.onHealAlly(player);   // 癒し手の心得
            n++;
        }
        return n;
    }

    /** 範囲の打撃が当たる相手か。本人・プレイヤー同士・味方・飾り台には当てない。敵どうしも当てない。 */
    public static boolean canHit(LivingEntity caster, LivingEntity t) {
        if (t == caster || !t.isAlive() || t instanceof ArmorStand || t.isAlliedTo(caster) || t.isInvulnerable()) return false;
        if (caster instanceof Player) return !(t instanceof Player) || com.mmmo.arena.Arena.allows(caster, t);   // 対人は闘技場の試合の相手だけ
        return !(caster instanceof Enemy && t instanceof Enemy);
    }

    static int spell(ServerLevel level, LivingEntity caster, SkillDef def) {
        if (!(caster instanceof ServerPlayer player)) {
            Mmmo.LOGGER.warn("呪文のスキルはプレイヤーだけが使える: {}", caster);
            return 0;
        }
        AbstractSpell spell = spellOf(def);
        if (spell == null) {
            Mmmo.LOGGER.error("呪文 {} が Iron's Spells に無い", def.spell());
            return 0;
        }
        // マナとクールタイムは SkillRunner が受け持つので、Iron's Spells 側では使わない(COMMAND はマナを使わず、triggerCooldown = false)
        int before = applying;
        SkillDef beforeDef = applyingDef;
        applying = 1;
        applyingDef = def;
        try {
            // 狙いの要る呪文(連鎖雷など)は、唱える前の確かめで狙いを決める(COMMAND では Iron's Spells が呼ばないので。2026-11-22)。狙いが無ければ唱えない
            var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(player);
            if (!spell.checkPreCastConditions(level, def.spellLevel(), player, magic)) return 0;
            SpellFlat.cast(level, spell, def.spellLevel(), player, () -> spell.castSpell(level, def.spellLevel(), player, CastSource.COMMAND, false));   // 呪文の強さは傷にだけ(2026-12-14)
            magic.resetAdditionalCastData();
        } finally {
            applying = before;
            applyingDef = beforeDef;
        }
        return 1;
    }

    /** 呪文の本体。無ければ null。 */
    public static AbstractSpell spellOf(SkillDef def) {
        ResourceLocation id = ResourceLocation.tryParse(def.spell());
        if (id == null) return null;
        AbstractSpell spell = SpellRegistry.getSpell(id);
        return spell == null || spell == SpellRegistry.none() ? null : spell;
    }
}
