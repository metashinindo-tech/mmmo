package com.mmmo.combat.hit;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;

/**
 * 打撃演出の入口。攻撃が当たったら、必ずここを通す(武器・スキル・敵の技で演出の出し方を分けない)。
 * 段階(HitGrade)の定義を引き、サーバー側のヒットストップを掛け、近くの人へ演出の合図を送る。
 */
public final class HitFeel {

    /** 属性なしの粒子の色(暖かい白)。 */
    public static final int NEUTRAL_COLOR = 0xFFF2D0;

    private HitFeel() {}

    /** デザリアが宿った武器の一撃の止まりの足し(tick。私の判断)。 */
    public static final int DESARIA_STOP = 2;

    /**
     * 打撃演出を出す。
     *
     * @param attacker 攻撃した実体(飛び道具の持ち主が不明な時などは null)
     * @param pos      当たった位置
     * @param color    粒子の色(0xRRGGBB)
     * @return 使った定義(テスト用)
     */
    public static HitFeelDef play(ServerLevel level, @Nullable Entity attacker, Entity target, Vec3 pos, HitGrade grade, int color) {
        return play(level, attacker, target, pos, grade, color, false);
    }

    /** combo = プレイヤーの近接の通常攻撃(ヒットストップなし: 依頼者の指示 2026-12-23。前は半分の速さ)。 */
    public static HitFeelDef play(ServerLevel level, @Nullable Entity attacker, Entity target, Vec3 pos, HitGrade grade, int color, boolean combo) {
        return play(level, attacker, target, pos, grade, color, combo, !combo);
    }

    /** hitStop = false なら止めない(通常攻撃。弓と杖の弾は combo を立てずにこちらで止めを抜く)。 */
    public static HitFeelDef play(ServerLevel level, @Nullable Entity attacker, Entity target, Vec3 pos, HitGrade grade, int color, boolean combo, boolean hitStop) {
        HitFeelDef def = HitFeelDefs.of(grade);
        // デザリアが宿った武器の一撃: 願いの色の強い打撃(依頼者の指示 2026-11-25)。光の裂け目(斬撃の弧)と破片、止まりを少し長く
        boolean desaria = attacker instanceof net.minecraft.world.entity.player.Player dp && com.mmmo.desaria.Desarias.armsBoon(dp);
        com.mmmo.desaria.Wish wish = null;
        if (desaria) {
            wish = com.mmmo.desaria.Wish.of(com.mmmo.desaria.Desarias.get((net.minecraft.world.entity.player.Player) attacker).wish());
            if (wish != null) color = wish.color();
        }
        int stop = hitStop ? def.stopTicks() + (desaria ? DESARIA_STOP : 0) : 0;
        HitStop.start(attacker, stop);
        HitStop.start(target, stop);
        if (desaria) {
            float size = Math.max(1F, target.getBbWidth() * 1.2F);
            com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.SLASH, pos, attacker.getYRot() + 90F, size * 1.4F, 50, color, true);
            com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.IMPACT, pos, attacker.getYRot(), size, 0, color, true);
            // 願いごとに形の違う打撃(2026-11-25。前はどの願いも同じ色つきの粒)。願いが決まっていない時だけ前の粒
            if (wish != null) com.mmmo.mob.fx.MobFx.play(level, com.mmmo.mob.fx.MobFx.Kind.WISH_HIT, pos, attacker.getYRot(), wishHitSize(grade, target.getBbWidth()), wish.ordinal());
            else level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(Vec3.fromRGB24(color).toVector3f(), 1.6F), pos.x, pos.y, pos.z, 10, 0.25, 0.25, 0.25, 0.15);
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(target,
                new HitFxPayload(pos.x, pos.y, pos.z, attacker != null ? attacker.getId() : -1, target.getId(), grade, color, hitStop ? def : def.withoutStop(), combo));
        // 倒した一撃は弾けさせる(依頼者の指示 2026-11-16「当たりの見た目」。プレイヤーが倒した敵だけ)
        if (attacker instanceof net.minecraft.world.entity.player.Player && target instanceof net.minecraft.world.entity.LivingEntity l && l.isDeadOrDying() && !(target instanceof net.minecraft.world.entity.player.Player)) {
            Vec3 at = target.position().add(0, target.getBbHeight() * 0.5, 0);
            float size = Math.max(1F, target.getBbWidth() * 1.4F);
            com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.IMPACT, at, attacker.getYRot(), size * 1.3F, 0, color, true);
            com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.NOVA, target.position(), attacker.getYRot(), size * 1.6F, 360, color, false);
        }
        return def;
    }

    /** 願いの一撃の大きさ(純関数): 相手の体の幅に合わせ、段階が上がるほど大きい(軽 0.85・重 1.15・必殺 1.5 倍)。 */
    public static float wishHitSize(HitGrade grade, float width) {
        float k = grade == HitGrade.ULTIMATE ? 1.5F : grade == HitGrade.HEAVY ? 1.15F : 0.85F;
        return Math.max(1F, Math.min(3F, width * 1.2F)) * k;
    }

    /** 当たった位置の目安: 受けた側の体の、攻撃した側を向いた面(高さは体の 6 割)。 */
    public static Vec3 hitPos(@Nullable Entity attacker, Entity target) {
        Vec3 center = target.position().add(0, target.getBbHeight() * 0.6, 0);
        if (attacker == null) return center;
        Vec3 to = attacker.position().subtract(target.position());
        Vec3 flat = new Vec3(to.x, 0, to.z);
        if (flat.lengthSqr() < 1.0E-6) return center;
        return center.add(flat.normalize().scale(target.getBbWidth() * 0.5));
    }
}
