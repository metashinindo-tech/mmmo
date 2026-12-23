package com.mmmo.client.fx;

import com.mmmo.core.registry.ModParticles;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.MobFxPayload;
import com.mmmo.skill.fx.SkillFxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * スキルのエフェクトの組み立て(クライアントだけ。依頼者の指示 2026-11-16: アクティブスキルのエフェクトを自作で作り込む)。
 * 粒の絵は敵の技と同じ(tools/gen_mob_fx.py)。地面の衝撃・炎などは敵の技の部品(MobFxClient)を下地に使い、その上にスキルの形(扇の弧・紋・纏い・落雷など)を重ねる。
 * 色はスキルの色(デザリアは願いの色)。heavy(必殺・大技)は大きく濃く、画面が揺れる。
 */
public final class SkillFxClient {

    private static final int WHITE = 0xFFFFFF, SOOT = 0x17130F;

    private SkillFxClient() {}

    /** 設定で粒が間引かれた時の、どこにも出ない空の粒の絵(MobFxClient と同じ)。 */
    private static final net.minecraft.client.particle.SpriteSet DUMMY = new net.minecraft.client.particle.SpriteSet() {
        @Override
        public net.minecraft.client.renderer.texture.TextureAtlasSprite get(int age, int lifetime) {
            return missing();
        }

        @Override
        public net.minecraft.client.renderer.texture.TextureAtlasSprite get(RandomSource random) {
            return missing();
        }

        private net.minecraft.client.renderer.texture.TextureAtlasSprite missing() {
            return Minecraft.getInstance().getTextureAtlas(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS)   // 粒の絵の帳は ModelManager に無い(落ちる: 2026-11-20)。描かない空の粒なので塊の帳の欠け絵で足りる
                    .apply(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation());
        }
    };

    private record Ctx(Minecraft mc, ClientLevel level, RandomSource rand, double x, double y, double z, float yaw, float size, float angle, int color, boolean heavy) {
        FxParticle add(SimpleParticleType type, double px, double py, double pz, double dx, double dy, double dz) {
            Particle p = mc.particleEngine.createParticle(type, px, py, pz, dx, dy, dz);
            return p instanceof FxParticle f ? f : new FxParticle(level, px, py, pz, 0, 0, 0, FxParticle.Kind.MOTE, DUMMY);
        }

        double r(double lo, double hi) {
            return lo + rand.nextDouble() * (hi - lo);
        }

        float rf(double lo, double hi) {
            return (float) r(lo, hi);
        }

        int ri(int lo, int hi) {
            return lo + rand.nextInt(Math.max(1, hi - lo + 1));
        }

        double ang() {
            return rand.nextDouble() * Math.PI * 2;
        }

        /** 向き yaw の前(水平の単位)。 */
        double fx() {
            return -Math.sin(Math.toRadians(yaw));
        }

        double fz() {
            return Math.cos(Math.toRadians(yaw));
        }
    }

    public static void play(SkillFxPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (com.mmmo.client.fx.book.BookShows.signal(p)) return;   // 見本帳の案(angle が案の番号。2026-12-23)
        Ctx c = new Ctx(mc, mc.level, mc.level.random, p.x(), p.y(), p.z(), p.yaw(), Math.max(0.3F, p.size()), p.angle(), p.color(), p.heavy());
        switch (p.kind()) {
            case SLASH -> slash(c);
            case NOVA -> nova(c);
            case DASH -> dash(c);
            case CIRCLE -> circle(c);
            case HEAL -> heal(c);
            case AURA -> aura(c);
            case TAUNT -> taunt(c);
            case MUZZLE -> muzzle(c);
            case IMPACT -> impact(c);
            case STARFALL -> starfall(c);
            case LIGHTNING -> lightning(c);
            case FROST -> frost(c);
            case FLAME -> mob(c, MobFx.Kind.FLAME, c.x, c.y, c.z, c.size * 1.2F);
            case REVIVE -> revive(c);
            case BARRIER -> barrier(c);
            case SONG -> song(c);
            case MIX -> MixFx.signal(mc, new Vec3(c.x, c.y, c.z), c.yaw, p.size(), Math.round(c.angle), c.color, c.heavy);
            // 炎の爆発は Iron's Spells のファイアーボールの爆発と同じ演出(依頼者の指示 2026-11-24)。魂の火など炎でない色は client/fx/Blaze
            case EXPLOSION -> {
                if (Blaze.Palette.of(c.color) == Blaze.Palette.FIRE)
                    io.redspace.ironsspellbooks.player.ClientSpellCastHelper.handleClientboundFieryExplosion(new Vec3(c.x, c.y + 0.5, c.z), c.size);
                else Blaze.explode(new Vec3(c.x, c.y, c.z), c.size, Blaze.Palette.of(c.color), c.heavy, own(p));
            }
            case METEOR -> Blaze.meteor(new Vec3(c.x, c.y, c.z), c.size, Math.round(c.angle), own(p));
            case FIRE_TRAIL -> Blaze.fireTrail(new Vec3(c.x, c.y, c.z), new Vec3(c.x + c.fx() * c.size, c.y, c.z + c.fz() * c.size), Blaze.Palette.of(c.color), own(p));
        }
    }

    /** 自分の演出か(使った人が分からない時は自分の物として扱う)。 */
    private static boolean own(SkillFxPayload p) {
        Minecraft mc = Minecraft.getInstance();
        return p.owner() < 0 || mc.player == null || p.owner() == mc.player.getId();
    }

    // ---- 部品

    private static void mob(Ctx c, MobFx.Kind kind, double x, double y, double z, float size) {
        MobFxClient.play(new MobFxPayload(kind, x, y, z, c.yaw, size, c.color));
    }

    private static int hot(Ctx c) {
        return MobFxClient.mix(c.color, WHITE, 0.6F);
    }

    private static void flash(Ctx c, double x, double y, double z, float size, int color) {
        Particle f = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), x, y, z, size, 0, 0);
        if (f != null) f.setColor((color >> 16 & 0xFF) / 255F, (color >> 8 & 0xFF) / 255F, (color & 0xFF) / 255F);
    }

    private static void ring(Ctx c, double x, double y, double z, float radius, int life, int color, float alpha, int delay) {
        float s = radius / MobFxClient.RING_REACH;
        c.add(ModParticles.FX_RING.get(), x, y + 0.05, z, 0, 0, 0).size(s * 0.2F, s).ease(0.5F).life(life).alpha(alpha, 0F, 0.55F).color(color).delay(delay).yaw(c.rf(0, 360));
    }

    private static void shake(Ctx c, float amp, int ticks) {
        if (c.mc.player == null) return;
        double d = Math.sqrt(c.mc.player.distanceToSqr(c.x, c.y, c.z));
        if (d > MobFxClient.SHAKE_RANGE) return;
        CameraShake.add(Math.min(MobFxClient.SHAKE_MAX, amp) * (float) (1.0 - d / MobFxClient.SHAKE_RANGE), ticks);
    }

    // ---- 形

    /** 斬撃: 扇の角度に合わせて弧を何枚か(角度が広いほど多く横へ並べる)、刃の通り道に光の粒、先端に風の筋。 */
    private static void slash(Ctx c) {
        float r = c.size;
        int hot = hot(c);
        int arcs = Mth.clamp(Math.round(c.angle / 45F), 1, 6);
        for (int i = 0; i < arcs; i++) {
            float off = arcs == 1 ? 0 : (i / (float) (arcs - 1) - 0.5F) * (c.angle - 40F);
            float yaw = c.yaw + off;
            double fx = -Math.sin(Math.toRadians(yaw)), fz = Math.cos(Math.toRadians(yaw));
            double d = r * 0.45;
            c.add(ModParticles.FX_ARC.get(), c.x + fx * d, c.y + 1.0 + (i % 2) * 0.15, c.z + fz * d, 0, 0, 0).size(r * 0.55F, r * 0.95F).ease(0.4F).life(10 + (c.heavy ? 4 : 0))
                    .alpha(1F, 0F, 0.45F).yaw(yaw).color(hot).delay(i);
            c.add(ModParticles.FX_ARC.get(), c.x + fx * d, c.y + 0.85, c.z + fz * d, 0, 0, 0).size(r * 0.45F, r * 0.85F).ease(0.4F).life(12).alpha(0.75F, 0F, 0.4F).yaw(yaw)
                    .color(c.color).delay(i + 1);
        }
        // 刃の通り道の粒
        int n = Mth.clamp(Math.round(10 + r * 4 + c.angle / 20F), 10, 46);
        double half = Math.toRadians(c.angle / 2F);
        for (int i = 0; i < n; i++) {
            double a = Math.toRadians(c.yaw) + c.r(-half, half), d = r * c.r(0.5, 1.0);
            double px = c.x - Math.sin(a) * d, pz = c.z + Math.cos(a) * d;
            c.add(ModParticles.FX_GLINT.get(), px, c.y + c.r(0.6, 1.5), pz, -Math.sin(a) * 0.05, c.r(0.0, 0.04), Math.cos(a) * 0.05)
                    .size(c.rf(0.08, 0.18), 0.02F).life(c.ri(8, 14)).alpha(1F, 0.1F, 0.6F).color(c.rand.nextInt(3) == 0 ? WHITE : hot);
        }
        // 先端から外へ抜ける風の筋
        for (int i = 0; i < Mth.clamp(Math.round(4 + r * 2), 4, 16); i++) {
            double a = Math.toRadians(c.yaw) + c.r(-half, half), v = 0.35 + r * 0.04;
            c.add(ModParticles.FX_STREAK.get(), c.x - Math.sin(a) * r * 0.7, c.y + c.r(0.5, 1.4), c.z + Math.cos(a) * r * 0.7, -Math.sin(a) * v, 0, Math.cos(a) * v)
                    .size(0.45F, 0.18F).life(c.ri(6, 10)).delay(c.ri(1, 4)).drag(0.9F).alpha(0.8F, 0.1F, 0.5F).align(false).color(hot);
        }
        if (c.heavy) {
            mob(c, MobFx.Kind.SWEEP, c.x + c.fx() * r * 0.3, c.y, c.z + c.fz() * r * 0.3, r);
            shake(c, 1.2F, 8);
        } else shake(c, 0.35F, 4);
    }

    /** 全周の衝撃: 地を打つ衝撃(敵の技の部品)に、色の二重の輪と立ちのぼる光の柱。 */
    private static void nova(Ctx c) {
        float r = c.size;
        int hot = hot(c);
        mob(c, c.heavy ? MobFx.Kind.BURST : MobFx.Kind.SHOCKWAVE, c.x, c.y, c.z, r);
        ring(c, c.x, c.y, c.z, r * 1.05F, 12, hot, 1F, 0);
        ring(c, c.x, c.y, c.z, r * 0.8F, 14, c.color, 0.8F, 3);
        int n = Mth.clamp(Math.round(8 + r * 4), 8, 36);
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = r * c.r(0.3, 1.0);
            c.add(ModParticles.FX_STREAK.get(), c.x + Math.cos(a) * d, c.y + 0.1, c.z + Math.sin(a) * d, 0, c.r(0.25, 0.5) * (c.heavy ? 1.4 : 1), 0)
                    .size(c.rf(0.35, 0.6), 0.14F).life(c.ri(8, 14)).delay(c.ri(0, 5)).drag(0.86F).alpha(0.9F, 0.1F, 0.5F).align(false).color(c.rand.nextBoolean() ? hot : c.color);
        }
    }

    /** 踏み込み: 通った線に残る光の帯と、足元の土煙。 */
    private static void dash(Ctx c) {
        float len = c.size;
        int hot = hot(c);
        int n = Mth.clamp(Math.round(len * 5), 6, 30);
        for (int i = 0; i < n; i++) {
            double t = i / (double) n, px = c.x + c.fx() * len * t, pz = c.z + c.fz() * len * t;
            c.add(ModParticles.FX_STREAK.get(), px + c.r(-0.3, 0.3), c.y + c.r(0.3, 1.6), pz + c.r(-0.3, 0.3), c.fx() * 0.25, 0, c.fz() * 0.25)
                    .size(0.6F, 0.15F).life(c.ri(6, 10)).delay((int) (t * 4)).drag(0.85F).alpha(0.85F, 0.05F, 0.5F).align(false).color(c.rand.nextBoolean() ? hot : c.color);
            if (i % 3 == 0) c.add(ModParticles.FX_PUFF.get(), px, c.y + 0.15, pz, c.r(-0.03, 0.03), 0.02, c.r(-0.03, 0.03))
                    .size(0.3F, 0.7F).life(c.ri(10, 16)).delay((int) (t * 4)).drag(0.9F).alpha(0.45F, 0.1F, 0.4F).dim().color(MobFxClient.DUST);
        }
    }

    /** 足元の紋: ゆっくり回る二重の輪と、縁から立ちのぼる粒(詠唱・場・召喚)。 */
    private static void circle(Ctx c) {
        float r = c.size;
        int hot = hot(c), life = c.heavy ? 40 : 24;
        c.add(ModParticles.FX_RING.get(), c.x, c.y + 0.06, c.z, 0, 0, 0).size(r / MobFxClient.RING_REACH, r / MobFxClient.RING_REACH).life(life)
                .alpha(0.9F, 0.15F, 0.6F).spin(0.04F, 0).color(hot);
        c.add(ModParticles.FX_RING.get(), c.x, c.y + 0.07, c.z, 0, 0, 0).size(r * 0.62F / MobFxClient.RING_REACH, r * 0.62F / MobFxClient.RING_REACH).life(life)
                .alpha(0.8F, 0.15F, 0.6F).spin(-0.06F, 1).color(c.color);
        int n = Mth.clamp(Math.round(10 + r * 5), 10, 48);
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * r, c.y + 0.1, c.z + Math.sin(a) * r, 0, c.r(0.03, 0.08), 0)
                    .size(c.rf(0.06, 0.12), 0.02F).life(c.ri(14, 24)).delay(c.ri(0, life / 2)).alpha(1F, 0.2F, 0.6F).color(c.rand.nextBoolean() ? hot : c.color);
        }
        if (c.heavy) {
            flash(c, c.x, c.y + 0.5, c.z, Math.min(6F, r), hot);
            shake(c, 0.8F, 8);
        }
    }

    /** 回復の音の大きさ(2026-12-06)。 */
    private static final float HEAL_VOLUME = 0.7F;
    /**
     * 続けて出る回復(安らぎの歌・聖騎士の癒し・傀儡の回復など)の音を鳴らし過ぎない(依頼者の指示 2026-12-10「持続回復系はずっと回復音なってるのうるさい」):
     * 大きな回復(heavy)でない回復の音は、前の回復の音から HEAL_QUIET tick の間は鳴らさない(光は出す)。
     */
    public static final int HEAL_QUIET = 160;
    private static long lastHealSound = Long.MIN_VALUE;

    /** 回復の音を鳴らすか(鳴らすなら時刻を覚える)。 */
    public static boolean healSound(long now, boolean heavy) {
        if (!heavy && now - lastHealSound < HEAL_QUIET && now >= lastHealSound) return false;
        lastHealSound = now;
        return true;
    }

    /** 癒やし: 範囲に柔らかな光の粒が湧いて立ちのぼる。 */
    private static void heal(Ctx c) {
        if (healSound(c.level.getGameTime(), c.heavy))
            c.level.playLocalSound(c.x, c.y, c.z, com.mmmo.core.registry.ModSounds.HEAL.get(), net.minecraft.sounds.SoundSource.PLAYERS, HEAL_VOLUME, 1F, false);
        float r = c.size;
        int pale = MobFxClient.mix(c.color, WHITE, 0.7F);
        int n = Mth.clamp(Math.round(14 + r * 6), 14, 60);
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_GLINT.get(), c.x + Math.cos(a) * d, c.y + c.r(0.0, 0.6), c.z + Math.sin(a) * d, 0, c.r(0.04, 0.09), 0)
                    .size(c.rf(0.08, 0.16), 0.03F).life(c.ri(18, 30)).delay(c.ri(0, 10)).drag(0.95F).alpha(0.9F, 0.2F, 0.6F).color(c.rand.nextInt(3) == 0 ? WHITE : pale);
        }
        ring(c, c.x, c.y, c.z, r, 20, pale, 0.6F, 0);
    }

    /** 纏い: 体の周りを螺旋に上る光と、頭の上で閉じる輪。 */
    private static void aura(Ctx c) {
        int hot = hot(c);
        for (int k = 0; k < 2; k++) {
            for (int i = 0; i < 14; i++) {
                double a = i * 0.45 + k * Math.PI;
                c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * 0.7, c.y + i * 0.14, c.z + Math.sin(a) * 0.7, 0, 0.03, 0)
                        .orbit(c.x, c.z, 0.25, 0).size(0.11F, 0.04F).life(16).delay(i).alpha(1F, 0.1F, 0.6F).color(k == 0 ? hot : c.color);
            }
        }
        ring(c, c.x, c.y + 2.1, c.z, 0.9F, 10, hot, 0.8F, 12);
        flash(c, c.x, c.y + 1, c.z, 1.5F, hot);
    }

    /** 挑発: 敵の技の咆哮に、赤い怒りの印(頭の上の閃き)。 */
    private static void taunt(Ctx c) {
        mob(c, MobFx.Kind.ROAR, c.x, c.y, c.z, c.size * 0.8F);
        flash(c, c.x, c.y + 2.2, c.z, 1.6F, c.color);
        for (int i = 0; i < 8; i++) {
            double a = c.ang();
            c.add(ModParticles.FX_STREAK.get(), c.x, c.y + 2.2, c.z, Math.cos(a) * 0.25, c.r(0.0, 0.2), Math.sin(a) * 0.25)
                    .size(0.4F, 0.15F).life(8).drag(0.85F).alpha(1F, 0F, 0.5F).align(false).color(c.color);
        }
    }

    /** 弾を放つ: 口元の閃きと、前へ開く光条。 */
    private static void muzzle(Ctx c) {
        int hot = hot(c);
        flash(c, c.x, c.y, c.z, c.heavy ? 2.2F : 1.2F, hot);
        for (int i = 0; i < (c.heavy ? 14 : 8); i++) {
            double a = Math.toRadians(c.yaw) + c.r(-0.5, 0.5), v = c.r(0.25, 0.5);
            c.add(ModParticles.FX_STREAK.get(), c.x, c.y, c.z, -Math.sin(a) * v, c.r(-0.08, 0.12), Math.cos(a) * v)
                    .size(0.35F, 0.12F).life(c.ri(4, 7)).drag(0.8F).alpha(1F, 0F, 0.5F).align(false).color(c.rand.nextBoolean() ? hot : c.color);
        }
    }

    /** 当たる: 弾ける光と小さな輪、外へ散る火花。 */
    private static void impact(Ctx c) {
        int hot = hot(c);
        flash(c, c.x, c.y, c.z, c.size * 1.3F, hot);
        c.add(ModParticles.HIT_RING.get(), c.x, c.y, c.z, c.size, 0, 0);
        for (int i = 0; i < Math.round(8 * c.size); i++) {
            double a = c.ang(), el = c.r(-0.6, 0.9), v = c.r(0.15, 0.35) * c.size;
            c.add(ModParticles.FX_GLINT.get(), c.x, c.y, c.z, Math.cos(a) * Math.cos(el) * v, Math.sin(el) * v, Math.sin(a) * Math.cos(el) * v)
                    .size(0.1F, 0.02F).life(c.ri(6, 11)).drag(0.85F).grav(0.3F).alpha(1F, 0F, 0.6F).color(c.rand.nextBoolean() ? WHITE : hot);
        }
    }

    /** 空から降る: 範囲の上から光の矢が斜めに降り、着いた所に小さな輪と火花。 */
    private static void starfall(Ctx c) {
        float r = c.size;
        int hot = hot(c);
        int n = Mth.clamp(Math.round(8 + r * 5), 8, 40);
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
            double gx = c.x + Math.cos(a) * d, gz = c.z + Math.sin(a) * d;
            int delay = c.ri(0, c.heavy ? 18 : 12), fall = 6;
            double h = 7.0;
            c.add(ModParticles.FX_STREAK.get(), gx + 1.2, c.y + h, gz, -1.2 / fall, -h / fall, 0)
                    .size(0.7F, 0.14F).life(fall).delay(delay).alpha(1F, 0F, 0.9F).align(false).color(c.rand.nextBoolean() ? hot : c.color);
            ring(c, gx, c.y, gz, 0.6F, 8, hot, 0.8F, delay + fall);
            for (int k = 0; k < 3; k++) {
                double b = c.ang();
                c.add(ModParticles.FX_GLINT.get(), gx, c.y + 0.1, gz, Math.cos(b) * 0.12, c.r(0.08, 0.18), Math.sin(b) * 0.12)
                        .size(0.08F, 0.02F).life(c.ri(6, 10)).delay(delay + fall).grav(0.6F).alpha(1F, 0F, 0.6F).color(WHITE);
            }
        }
        ring(c, c.x, c.y, c.z, r, 30, c.color, 0.5F, 0);
        if (c.heavy) shake(c, 1.0F, 20);
    }

    /** 落雷: 空から折れ曲がる光の筋、地面の閃光とひびと輪。 */
    private static void lightning(Ctx c) {
        int hot = MobFxClient.mix(c.color, WHITE, 0.4F);
        double x = c.x, z = c.z, top = c.y + 14;
        int seg = 9;
        for (int i = 0; i < seg; i++) {
            double y0 = top - (top - c.y) * i / seg, y1 = top - (top - c.y) * (i + 1) / seg;
            double nx = c.x + c.r(-0.9, 0.9) * (1 - (i + 1) / (double) seg), nz = c.z + c.r(-0.9, 0.9) * (1 - (i + 1) / (double) seg);
            int steps = 4;
            for (int k = 0; k < steps; k++) {
                double t = k / (double) steps;
                c.add(ModParticles.FX_GLINT.get(), Mth.lerp(t, x, nx), Mth.lerp(t, y0, y1), Mth.lerp(t, z, nz), 0, 0, 0)
                        .size(0.26F, 0.12F).life(9).delay(i / 3).alpha(1F, 0F, 0.4F).color(k % 2 == 0 ? WHITE : hot);
            }
            x = nx;
            z = nz;
        }
        flash(c, c.x, c.y + 0.5, c.z, 3F, WHITE);
        ring(c, c.x, c.y, c.z, 2.2F, 10, hot, 1F, 2);
        c.add(ModParticles.FX_CRACK.get(), c.x, c.y + 0.03, c.z, 0, 0, 0).size(0.8F, 1.6F).ease(0.3F).life(50).alpha(0.8F, 0F, 0.5F).color(SOOT).yaw(c.rf(0, 360)).dim();
        shake(c, 0.9F, 6);
    }

    /** 氷: 前に向けて砕けた氷の棘と、白い煙と光の粒。 */
    private static void frost(Ctx c) {
        int pale = MobFxClient.mix(c.color, WHITE, 0.6F);
        flash(c, c.x, c.y, c.z, 1.4F, pale);
        for (int i = 0; i < 10; i++) {
            double a = Math.toRadians(c.yaw) + c.r(-0.6, 0.6), v = c.r(0.2, 0.45);
            c.add(ModParticles.FX_CHUNK.get(), c.x, c.y, c.z, -Math.sin(a) * v, c.r(-0.05, 0.15), Math.cos(a) * v)
                    .size(c.rf(0.08, 0.16), 0.12F).life(c.ri(10, 16)).grav(0.5F).drag(0.95F).alpha(1F, 0F, 0.7F).spin(c.rf(-0.4, 0.4), c.rf(0, 6.28)).color(pale);
        }
        for (int i = 0; i < 8; i++) {
            double a = c.ang();
            c.add(ModParticles.FX_PUFF.get(), c.x, c.y, c.z, Math.cos(a) * 0.05, 0.01, Math.sin(a) * 0.05)
                    .size(0.2F, 0.5F).life(c.ri(10, 16)).drag(0.9F).alpha(0.5F, 0.1F, 0.4F).color(WHITE);
        }
    }

    /** 蘇り: 立つ光の柱と、降りてくる羽のような粒。 */
    /** 多重障壁: 体を包む六角の殻を枚数だけ重ねる(内から外へ)。割れた時は殻の欠片が外へ散り、閃く。 */
    private static void barrier(Ctx c) {
        int layers = Math.max(0, Math.round(c.size));
        int pale = MobFxClient.mix(c.color, WHITE, 0.55F);
        double cy = c.y + 1.0;
        for (int k = 0; k < layers; k++) {
            double r = 0.9 + k * 0.28;
            for (int i = 0; i < 6; i++) {
                for (int j = 0; j < 4; j++) {
                    double a = i * Math.PI / 3 + j * Math.PI / 12 + k * 0.3, h = -0.9 + j * 0.6;
                    double rr = r * Math.cos(h / 1.8);
                    c.add(ModParticles.FX_GLINT.get(), c.x + Math.cos(a) * rr, cy + h, c.z + Math.sin(a) * rr, 0, 0, 0)
                            .orbit(c.x, c.z, 0.06 * (k % 2 == 0 ? 1 : -1), 0).size(0.10F, 0.06F).life(c.ri(26, 34)).delay(k * 3).alpha(0.85F, 0.3F, 0.7F).color(j % 2 == 0 ? pale : c.color);
                }
            }
            ring(c, c.x, c.y + 0.05, c.z, (float) r, 24, pale, 0.5F, k * 3);
        }
        if (c.heavy) {
            for (int i = 0; i < 18; i++) {
                double a = c.ang(), h = c.r(-0.8, 0.9);
                c.add(ModParticles.FX_CHUNK.get(), c.x + Math.cos(a) * 1.0, cy + h, c.z + Math.sin(a) * 1.0, Math.cos(a) * 0.18, c.r(0.0, 0.12), Math.sin(a) * 0.18)
                        .size(c.rf(0.10, 0.18), 0.04F).life(c.ri(12, 18)).drag(0.88F).alpha(1F, 0.2F, 0.5F).color(pale);
            }
            flash(c, c.x, cy, c.z, 2.0F, pale);
        }
    }

    /** 歌: 足元から広がる輪と、渦を巻いて上る音の粒。 */
    private static void song(Ctx c) {
        int pale = MobFxClient.mix(c.color, WHITE, 0.6F);
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12;
            c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * 0.8, c.y + 0.3, c.z + Math.sin(a) * 0.8, Math.cos(a) * 0.08, 0.05, Math.sin(a) * 0.08)
                    .orbit(c.x, c.z, 0.12, 0).size(0.13F, 0.05F).life(c.ri(20, 30)).delay(i % 6).alpha(1F, 0.2F, 0.6F).color(i % 3 == 0 ? WHITE : pale);
        }
        ring(c, c.x, c.y, c.z, c.size, 22, pale, 0.55F, 0);
        ring(c, c.x, c.y, c.z, c.size * 0.6F, 18, c.color, 0.5F, 6);
    }

    private static void revive(Ctx c) {
        int pale = MobFxClient.mix(c.color, WHITE, 0.7F);
        for (int i = 0; i < 24; i++) {
            c.add(ModParticles.FX_STREAK.get(), c.x + c.r(-0.4, 0.4), c.y + c.r(0, 0.5), c.z + c.r(-0.4, 0.4), 0, c.r(0.3, 0.6), 0)
                    .size(0.8F, 0.18F).life(c.ri(10, 18)).delay(c.ri(0, 10)).drag(0.9F).alpha(1F, 0.1F, 0.6F).align(false).color(c.rand.nextBoolean() ? WHITE : pale);
        }
        for (int i = 0; i < 16; i++) {
            double a = c.ang(), d = c.r(0.3, 1.6);
            c.add(ModParticles.FX_GLINT.get(), c.x + Math.cos(a) * d, c.y + c.r(2.5, 4), c.z + Math.sin(a) * d, 0, -0.04, 0)
                    .size(0.12F, 0.04F).life(c.ri(24, 36)).delay(c.ri(0, 12)).alpha(1F, 0.2F, 0.6F).color(pale);
        }
        ring(c, c.x, c.y, c.z, 2.4F, 24, pale, 0.9F, 0);
        flash(c, c.x, c.y + 1, c.z, 3F, pale);
    }
}
