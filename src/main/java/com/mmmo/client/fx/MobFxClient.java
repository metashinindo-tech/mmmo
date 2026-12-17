package com.mmmo.client.fx;

import com.mmmo.core.registry.ModParticles;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.MobFxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * 敵の技のエフェクトの組み立て(クライアントだけ)。サーバーからは種類・場所・大きさ・色だけが届き、ここで粒を重ねて 1 つの演出にする。
 * 粒の数は大きさに合わせて増やすが、上限を付ける(数値は下の定数)。画面の揺れは近い時だけ。
 */
public final class MobFxClient {

    /** 土・岩・土煙・影・白の色。 */
    public static final int EARTH = 0x6E5B47, ROCK = 0x8C857B, DUST = 0xB9AD98, SOOT = 0x17130F, WHITE = 0xFFFFFF, RED = 0xFF3B30, BARK = 0x5A4230;
    /** 画面が揺れる距離(ブロック)と、揺れの上限(度)。 */
    public static final double SHAKE_RANGE = 24.0;
    public static final float SHAKE_MAX = 2.4F;
    /** 輪の絵は、板の半分の幅のこの割合まで広がる(tools/gen_mob_fx.py の ring)。 */
    public static final float RING_REACH = 0.94F;
    /** 雨のしずくの落ちる速さ(ブロック/tick)。出てから 3〜9 tick で地面に着く。 */
    public static final double RAIN_SPEED = 0.9;

    private MobFxClient() {}

    /** 今組み立てている演出の組(0 = 無し。FxParticle.group: 途中で止められる大技だけが使う)。 */
    private static int group;
    private static final int GROUP_WATCH = 1, GROUP_STORM = 2, GROUP_SKY = 3, GROUP_EYES = 4;

    /** 1 回の再生に使う物。 */
    private record Ctx(Minecraft mc, ClientLevel level, RandomSource rand, double x, double y, double z, float yaw, float size, int color) {

        FxParticle add(SimpleParticleType type, double px, double py, double pz, double dx, double dy, double dz) {
            Particle p = mc.particleEngine.createParticle(type, px, py, pz, dx, dy, dz);
            // 設定で粒が間引かれた時は、どこにも出ない空の粒を返す(呼ぶ側は続けて設定を書ける)
            if (p instanceof FxParticle f) return group != 0 ? f.group(group) : f;
            return new FxParticle(level, px, py, pz, 0, 0, 0, FxParticle.Kind.MOTE, DUMMY);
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
    }

    /** 空の粒に持たせる絵(使われない)。 */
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

    public static void play(MobFxPayload p) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Ctx c = new Ctx(mc, level, level.random, p.x(), p.y(), p.z(), p.yaw(), Math.max(0.2F, p.size()), p.color());
        switch (p.kind()) {
            case SIGN -> sign(c, false);
            case DANGER -> sign(c, true);
            case GATHER -> gather(c);
            case SHOCKWAVE -> shockwave(c);
            case DUST -> dust(c);
            case BURST -> burst(c);
            case SPORES -> spores(c);
            case RAIN -> rain(c);
            case WEB -> web(c);
            case ROOTS -> roots(c);
            case GUST -> gust(c);
            case FLAME -> flame(c);
            case STARS -> stars(c);
            case SLIME -> slime(c);
            case SWEEP -> sweep(c);
            case ROAR -> roar(c);
            case APPEAR -> appear(c);
            case ICE_GATHER -> iceGather(c);
            case ICE_ERUPT -> iceErupt(c);
            case ICE_SHATTER -> iceShatter(c);
            case FROST_BREATH -> frostBreath(c);
            case FROST_NOVA -> frostNova(c);
            case STAR_FORM -> starForm(c);
            case WHITEOUT -> whiteout(c);
            case FROST_TRAIL -> frostTrail(c);
            case FROST_GUST -> frostGust(c);
            case FIRE_GATHER -> fireGather(c);
            case FIRE_ERUPT -> fireErupt(c);
            case FIRE_BLAST -> fireBlast(c);
            case FLAME_BREATH -> flameBreath(c);
            case FLAME_SEA -> flameSea(c);
            case VORTEX -> vortex(c);
            case DREG_GEYSER -> dregGeyser(c);
            case DREG_BLAST -> dregBlast(c);
            case SEAL_TOWER -> sealTower(c);
            case COIN_BURST -> coinBurst(c);
            case STEPWELL -> stepwell(c);
            case EYES_WATCH -> {
                group = GROUP_WATCH;
                eyesWatch(c);
                group = 0;
            }
            case EYES_SHUT -> eyesShut(c);
            case GAZE_SHOT -> gazeShot(c);
            case FEATHER_WALL -> {
                group = GROUP_STORM;
                featherWall(c);
                group = 0;
            }
            case STAR_SKY -> {
                group = GROUP_SKY;
                starSky(c);
                group = 0;
            }
            case SKY_CLEAR -> {
                FxParticle.cancelGroup(GROUP_SKY);
                if (dist(c) < c.size + SCREEN_RANGE) ScreenFx.release();
            }
            case METEOR_FALL -> meteorFall(c, false);
            case FIREBALL_FALL -> meteorFall(c, true);
            case STAR_CHAIN -> starChain(c);
            case WISH_HIT -> wishHit(c);
            case EYE_DRONE -> {
                group = GROUP_EYES;
                eyeDrone(c);
                group = 0;
            }
            case EYE_DRONE_SHUT -> eyeDroneShut(c);
            case EYE_RAY -> eyeRay(c);
            case DROWSE -> drowse(c);
            case SLEEP -> sleepFx(c);
            case WAKE -> wakeFx(c);
            case BOSS_TELL -> bossTell(c);
            case BOSS_RELEASE -> bossRelease(c);
            case BOSS_IMPACT -> bossImpact(c);
            case BOSS_SLASH -> bossSlash(c);
            case BOSS_ROAR -> bossRoar(c);
            case BOSS_DASH -> bossDash(c);
            case WIND_STORM -> windStorm(c);
            case WIND_BLADE -> windBlade(c);
            case ROCKFALL -> rockfall(c);
            case RADIANT_BURST -> radiantBurst(c);
            case CRYSTAL_ERUPT -> crystalErupt(c);
            case MOONLIGHT -> moonlight(c);
            case ROOT_LINE -> rootLine(c);
            case PETAL_RAIN -> petalRain(c);
            case MAGIC_CIRCLE -> magicCircle(c);
            case GHOST_CLEAVE -> ghostCleave(c);
            case SWORD_RAIN -> swordRain(c);
            case GROUND_RUPTURE -> groundRupture(c);
            case SAND_VORTEX -> sandVortex(c);
            case LIGHT_RAY -> lightRay(c);
            case BELL_TOLL -> bellToll(c);
            case SOUL_PILLAR -> soulPillar(c);
            case KING_BEAM -> kingBeam(c);
            case KING_CROWN -> kingCrown(c);
            case KING_DOOM -> kingDoom(c);
            case KING_DOOM_BLAST -> kingDoomBlast(c);
            case WISH_LANTERN -> wishLantern(c);
            case FLOOR_CRACK -> floorCrack(c);
            case FLOOR_FALL -> floorFall(c);
            case KING_REQUIEM -> kingRequiem(c);
            case MAW_SHADOW -> mawShadow(c);
            case MAW_ERUPT -> mawErupt(c);
            case MAW_WAKE -> mawWake(c);
            case FERRY_LANTERN -> ferryLantern(c);
            case MOTH_ARC -> mothArc(c);
            case MOTH_LANCE -> mothLance(c);
            case MOTH_CYCLONE -> mothCyclone(c);
            case MOTH_IMPACT -> mothImpact(c);
            case MOTH_STREAM -> mothStream(c);
            case MOTH_DIVE -> mothDive(c);
            case MOTH_BURST -> mothBurst(c);
            case MOTH_GATHER -> mothGather(c);
            case MOTH_BREATH -> mothBreath(c);
            case MOTH_NIGHT -> mothNight(c);
            case MOTH_SKYFALL -> mothSkyfall(c);
            case MOTH_CRATER -> mothCrater(c);
            case FEATHER_STILL -> {
                FxParticle.cancelGroup(GROUP_STORM);
                featherFall(c);
            }
            case FEATHER_BURST -> featherBurst(c);
            case FEATHER_FALL -> featherFall(c);
        }
    }

    // ---- 色

    public static int mix(int a, int b, float t) {
        int r = Math.round(Mth.lerp(t, a >> 16 & 0xFF, b >> 16 & 0xFF)), g = Math.round(Mth.lerp(t, a >> 8 & 0xFF, b >> 8 & 0xFF)), bl = Math.round(Mth.lerp(t, a & 0xFF, b & 0xFF));
        return r << 16 | g << 8 | bl;
    }

    private static void shake(Ctx c, float amp, int ticks) {
        if (c.mc.player == null) return;
        double d = Math.sqrt(c.mc.player.distanceToSqr(c.x, c.y, c.z));
        if (d > SHAKE_RANGE) return;
        CameraShake.add(Math.min(SHAKE_MAX, amp) * (float) (1.0 - d / SHAKE_RANGE), ticks);
    }

    // ---- 部品

    /** 地面を走る輪(半径 radius まで)。 */
    private static FxParticle ring(Ctx c, double x, double y, double z, float radius, int life, int color, float alpha, int delay) {
        float s = radius / RING_REACH;
        return c.add(ModParticles.FX_RING.get(), x, y, z, 0, 0, 0).size(s, s).life(life).alpha(alpha, 0F, 0.55F).color(color).delay(delay).yaw(c.rf(0, 360));
    }

    /** 跳ねる破片(外へ・上へ)。 */
    private static void chunks(Ctx c, double x, double y, double z, int n, double from, double to, double out, double up, int color, float size) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = c.r(from, to), v = out * c.r(0.5, 1.2);
            c.add(ModParticles.FX_CHUNK.get(), x + Math.cos(a) * d, y + 0.1, z + Math.sin(a) * d, Math.cos(a) * v, up * c.r(0.6, 1.25), Math.sin(a) * v)
                    .size(size * c.rf(0.6, 1.4), size * 0.8F).life(c.ri(16, 30)).grav(1.3F).drag(0.98F).alpha(1F, 0F, 0.75F)
                    .spin(c.rf(-0.5, 0.5), c.rf(0, 6.28)).solid(false).dim().color(mix(color, c.rand.nextBoolean() ? ROCK : EARTH, 0.35F));
        }
    }

    /** 土煙(外へ這う)。 */
    private static void puffs(Ctx c, double x, double y, double z, int n, double from, double to, double out, double up, int color, float size, float alpha) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = c.r(from, to), v = out * c.r(0.5, 1.2);
            c.add(ModParticles.FX_PUFF.get(), x + Math.cos(a) * d, y + c.r(0.1, 0.4), z + Math.sin(a) * d, Math.cos(a) * v, up * c.r(0.3, 1.2), Math.sin(a) * v)
                    .size(size * c.rf(0.55, 0.8), size * c.rf(1.2, 1.7)).ease(0.6F).life(c.ri(14, 26)).drag(0.88F).alpha(alpha, 0.1F, 0.4F)
                    .spin(c.rf(-0.04, 0.04), c.rf(0, 6.28)).dim().color(color);
        }
    }

    /** 光の粒(ゆっくり漂う)。 */
    private static void motes(Ctx c, double x, double y, double z, int n, double spread, double speed, double up, int color, float size, int life) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = spread * Math.sqrt(c.rand.nextDouble()), v = speed * c.r(0.3, 1.0);
            c.add(ModParticles.FX_MOTE.get(), x + Math.cos(a) * d, y + c.r(0.0, 0.8), z + Math.sin(a) * d, Math.cos(a) * v, up * c.r(0.4, 1.2), Math.sin(a) * v)
                    .size(size * c.rf(0.6, 1.3), size * 0.3F).life(life + c.ri(0, life / 2)).drag(0.94F).alpha(0.95F, 0.1F, 0.5F).color(color);
        }
    }

    /** 外へ飛ぶ光条。 */
    private static void streaks(Ctx c, double x, double y, double z, int n, double speed, double upBias, int color, float size) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), v = speed * c.r(0.6, 1.3), vy = v * (upBias + c.r(-0.25, 0.45));
            c.add(ModParticles.FX_STREAK.get(), x, y, z, Math.cos(a) * v, vy, Math.sin(a) * v)
                    .size(size * c.rf(0.7, 1.3), size * 0.4F).life(c.ri(6, 11)).drag(0.86F).alpha(1F, 0F, 0.5F).align(false).color(color);
        }
    }

    private static void glints(Ctx c, double x, double y, double z, int n, double spread, int color, float size) {
        for (int i = 0; i < n; i++) {
            c.add(ModParticles.FX_GLINT.get(), x + c.r(-spread, spread), y + c.r(-spread * 0.6, spread * 0.6), z + c.r(-spread, spread), 0, 0, 0)
                    .size(size * c.rf(0.7, 1.3), size).life(c.ri(6, 10)).delay(c.ri(0, 3)).spin(c.rf(-0.1, 0.1), c.rf(0, 1.5)).alpha(1F, 0F, 0.7F).color(color);
        }
    }

    private static void crack(Ctx c, float size, int life) {
        c.add(ModParticles.FX_CRACK.get(), c.x, c.y, c.z, 0, 0, 0).size(size * 0.6F, size).ease(0.3F).life(life).alpha(0.8F, 0F, 0.5F).color(SOOT).yaw(c.rf(0, 360)).dim();
    }

    // ---- 演出

    private static void sign(Ctx c, boolean danger) {
        int col = danger ? RED : mix(c.color, WHITE, 0.5F);
        glints(c, c.x, c.y, c.z, danger ? 5 : 2, c.size * 0.7, col, danger ? 0.5F : 0.28F);
        if (danger) {
            motes(c, c.x, c.y - c.size * 0.4, c.z, 10, c.size * 0.9, 0.01, 0.08, mix(RED, WHITE, 0.2F), 0.13F, 12);
        }
    }

    private static void gather(Ctx c) {
        // 光の粒が周りから体へ吸い込まれる
        int n = Math.min(18, 6 + Math.round(c.size * 5));
        for (int i = 0; i < n; i++) {
            double a = c.ang(), el = c.r(-0.5, 0.9), d = c.size * c.r(1.6, 2.6);
            double ox = Math.cos(a) * Math.cos(el) * d, oy = Math.sin(el) * d, oz = Math.sin(a) * Math.cos(el) * d;
            int life = c.ri(7, 11);
            c.add(ModParticles.FX_MOTE.get(), c.x + ox, c.y + oy, c.z + oz, -ox / life, -oy / life, -oz / life)
                    .size(0.11F * c.rf(0.7, 1.4), 0.04F).life(life).alpha(1F, 0.3F, 0.85F).color(mix(c.color, WHITE, c.rf(0.0, 0.5)));
        }
        for (int i = 0; i < 3; i++) {
            double a = c.ang(), d = c.size * 1.8;
            c.add(ModParticles.FX_STREAK.get(), c.x + Math.cos(a) * d, c.y + c.r(-0.3, 0.6), c.z + Math.sin(a) * d, -Math.cos(a) * d / 7, 0, -Math.sin(a) * d / 7)
                    .size(0.28F, 0.1F).life(7).alpha(0.8F, 0.2F, 0.7F).align(false).color(c.color);
        }
    }

    private static void shockwave(Ctx c) {
        float r = c.size;
        int hot = mix(c.color, WHITE, 0.55F);
        ring(c, c.x, c.y, c.z, r, Math.round(9 + r * 0.8F), hot, 0.95F, 0);
        ring(c, c.x, c.y, c.z, r * 0.72F, Math.round(9 + r * 0.6F), c.color, 0.7F, 3);
        crack(c, Math.min(4.5F, 0.8F + r * 0.55F), 60);
        chunks(c, c.x, c.y, c.z, Mth.clamp(Math.round(8 + r * 5), 8, 48), r * 0.1, r * 0.7, 0.10 + r * 0.012, 0.42, c.color, 0.13F + Math.min(0.1F, r * 0.012F));
        puffs(c, c.x, c.y, c.z, Mth.clamp(Math.round(10 + r * 4), 10, 40), r * 0.35, r * 0.9, 0.09 + r * 0.01, 0.03, DUST, 0.55F + Math.min(0.5F, r * 0.05F), 0.6F);
        motes(c, c.x, c.y, c.z, Mth.clamp(Math.round(4 + r * 2), 4, 20), r * 0.8, 0.03, 0.09, hot, 0.1F, 14);
        shake(c, 0.6F + r * 0.22F, 6);
    }

    private static void dust(Ctx c) {
        float r = c.size;
        ring(c, c.x, c.y, c.z, r * 1.1F, 8, mix(c.color, WHITE, 0.6F), 0.6F, 0);
        chunks(c, c.x, c.y, c.z, Mth.clamp(Math.round(5 + r * 4), 5, 24), 0, r * 0.5, 0.09, 0.36, c.color, 0.12F);
        puffs(c, c.x, c.y, c.z, Mth.clamp(Math.round(6 + r * 4), 6, 22), 0, r * 0.6, 0.08, 0.05, DUST, 0.5F + r * 0.06F, 0.6F);
        shake(c, 0.3F + r * 0.15F, 4);
    }

    private static void burst(Ctx c) {
        float r = c.size;
        int hot = mix(c.color, WHITE, 0.6F);
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, c.y + 1.0, c.z, Math.min(8F, r * 0.9F), 0, 0);
        if (flash != null) flash.setColor(1F, 1F, 1F);
        ring(c, c.x, c.y, c.z, r, Math.round(10 + r), hot, 1F, 0);
        ring(c, c.x, c.y, c.z, r * 0.8F, Math.round(10 + r), c.color, 0.8F, 2);
        ring(c, c.x, c.y, c.z, r * 0.55F, Math.round(9 + r), hot, 0.6F, 5);
        streaks(c, c.x, c.y + 1.0, c.z, Mth.clamp(Math.round(12 + r * 3), 12, 40), 0.35 + r * 0.05, 0.25, hot, 0.5F + r * 0.03F);
        crack(c, Math.min(5F, 1F + r * 0.5F), 70);
        chunks(c, c.x, c.y, c.z, Mth.clamp(Math.round(10 + r * 4), 10, 48), r * 0.1, r * 0.8, 0.12 + r * 0.015, 0.5, c.color, 0.15F);
        puffs(c, c.x, c.y, c.z, Mth.clamp(Math.round(12 + r * 3), 12, 40), r * 0.3, r * 0.95, 0.1 + r * 0.012, 0.04, mix(DUST, c.color, 0.25F), 0.7F + Math.min(0.6F, r * 0.05F), 0.6F);
        motes(c, c.x, c.y + 0.5, c.z, Mth.clamp(Math.round(10 + r * 3), 10, 40), r * 0.9, 0.05, 0.12, hot, 0.12F, 18);
        shake(c, 1.0F + r * 0.2F, 9);
    }

    private static void spores(Ctx c) {
        float r = c.size;
        int pale = mix(c.color, WHITE, 0.35F), deep = mix(c.color, 0x3A3A20, 0.35F);
        ring(c, c.x, c.y, c.z, r, Math.round(10 + r), pale, 0.6F, 0);
        // ふくらむ雲: 真ん中から外へ押し出される煙
        int n = Mth.clamp(Math.round(10 + r * 5), 10, 40);
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = r * 0.15 * c.rand.nextDouble(), v = r * c.r(0.03, 0.085);
            c.add(ModParticles.FX_PUFF.get(), c.x + Math.cos(a) * d, c.y + c.r(0.2, 1.4), c.z + Math.sin(a) * d, Math.cos(a) * v, c.r(0.0, 0.03), Math.sin(a) * v)
                    .size(0.5F, 1.1F + r * 0.12F).ease(0.5F).life(c.ri(22, 36)).drag(0.9F).alpha(0.5F, 0.15F, 0.35F)
                    .spin(c.rf(-0.03, 0.03), c.rf(0, 6.28)).color(c.rand.nextBoolean() ? c.color : deep);
        }
        // 長く漂う胞子
        int m = Mth.clamp(Math.round(14 + r * 7), 14, 60);
        for (int i = 0; i < m; i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble()) * 0.9;
            c.add(ModParticles.FX_SPORE.get(), c.x + Math.cos(a) * d * 0.3, c.y + c.r(0.2, 1.6), c.z + Math.sin(a) * d * 0.3, Math.cos(a) * d / 14, c.r(-0.005, 0.03), Math.sin(a) * d / 14)
                    .size(0.16F * c.rf(0.7, 1.4), 0.12F).life(c.ri(30, 55)).drag(0.9F).grav(0.02F).alpha(0.95F, 0.1F, 0.6F).spin(c.rf(-0.06, 0.06), c.rf(0, 6.28)).color(pale);
        }
    }

    private static void rain(Ctx c) {
        float r = c.size;
        int pale = mix(c.color, WHITE, 0.4F);
        int n = Mth.clamp(Math.round(14 + r * 8), 14, 60);
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble()), h = c.r(3.0, 4.5);
            int wait = c.ri(0, 4);
            double px = c.x + Math.cos(a) * d, pz = c.z + Math.sin(a) * d;
            c.add(ModParticles.FX_DROP.get(), px, c.y + h, pz, 0, -RAIN_SPEED, 0).size(0.22F, 0.22F).life(12).delay(wait).alpha(0.95F, 0F, 0.9F).align(true).solid(true).color(pale);
            // 着いた所の小さな飛沫
            int land = wait + (int) (h / RAIN_SPEED) + 1;
            c.add(ModParticles.FX_SPLAT.get(), px, c.y, pz, 0, 0, 0).size(0.18F, 0.42F).ease(0.4F).life(c.ri(14, 22)).delay(land).alpha(0.8F, 0F, 0.5F).yaw(c.rf(0, 360)).color(c.color);
        }
        c.add(ModParticles.FX_SPLAT.get(), c.x, c.y, c.z, 0, 0, 0).size(r * 0.5F, r * 1.02F).ease(0.4F).life(34).delay(5).alpha(0.5F, 0.15F, 0.45F).yaw(c.rf(0, 360)).color(mix(c.color, SOOT, 0.25F));
        motes(c, c.x, c.y + 0.1, c.z, Mth.clamp(Math.round(6 + r * 3), 6, 24), r * 0.9, 0.02, 0.1, pale, 0.08F, 16);
    }

    private static void web(Ctx c) {
        float r = c.size;
        c.add(ModParticles.FX_WEB.get(), c.x, c.y, c.z, 0, 0, 0).size(r * 0.5F, r * 1.05F).ease(0.35F).life(44).alpha(0.9F, 0F, 0.6F).yaw(c.rf(0, 360)).color(c.color);
        c.add(ModParticles.FX_WEB.get(), c.x, c.y, c.z, 0, 0, 0).size(r * 0.3F, r * 0.7F).ease(0.35F).life(30).alpha(0.5F, 0F, 0.5F).yaw(c.rf(0, 360)).color(mix(c.color, WHITE, 0.5F)).delay(2);
        // 外へ飛ぶ糸
        streaks(c, c.x, c.y + 0.3, c.z, Mth.clamp(Math.round(8 + r * 4), 8, 28), 0.16 + r * 0.05, 0.1, mix(c.color, WHITE, 0.6F), 0.42F);
        glints(c, c.x, c.y + 0.4, c.z, 4, r * 0.7, WHITE, 0.2F);
        puffs(c, c.x, c.y, c.z, 6, 0, r * 0.5, 0.05, 0.02, mix(c.color, DUST, 0.3F), 0.4F, 0.35F);
    }

    private static void roots(Ctx c) {
        float r = c.size;
        int wood = mix(c.color, BARK, 0.6F);
        crack(c, Math.min(4.5F, 0.9F + r * 0.6F), 60);
        int n = Mth.clamp(Math.round(3 + r * 2.6F), 3, 22);
        for (int i = 0; i < n; i++) {
            // 真ん中ほど高く、早く出る
            double a = c.ang(), k = i == 0 ? 0 : Math.sqrt(c.rand.nextDouble()), d = r * 0.85 * k;
            float h = (float) ((1.3 + r * 0.55) * (1.15 - 0.55 * k) * c.r(0.8, 1.2));
            c.add(ModParticles.FX_SPIKE.get(), c.x + Math.cos(a) * d, c.y, c.z + Math.sin(a) * d, 0, 0, 0)
                    .spike(h, h * 0.24F).life(c.ri(16, 22)).delay((int) (k * 4)).alpha(1F, 0F, 0.85F).dim().color(mix(wood, WHITE, c.rf(0.0, 0.25)));
        }
        chunks(c, c.x, c.y, c.z, Mth.clamp(Math.round(8 + r * 6), 8, 40), 0, r * 0.85, 0.07, 0.5, EARTH, 0.13F);
        puffs(c, c.x, c.y, c.z, Mth.clamp(Math.round(6 + r * 4), 6, 28), 0, r * 0.9, 0.05, 0.06, mix(DUST, EARTH, 0.4F), 0.6F, 0.6F);
        ring(c, c.x, c.y, c.z, r, 9, mix(c.color, WHITE, 0.4F), 0.6F, 0);
        shake(c, 0.5F + r * 0.25F, 6);
    }

    private static void gust(Ctx c) {
        float r = c.size;
        int pale = mix(c.color, WHITE, 0.5F);
        // 軸の周りを回りながら昇る風の筋
        int n = Mth.clamp(Math.round(18 + r * 8), 18, 60);
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = r * c.r(0.25, 0.95), h = c.r(0.0, 2.0);
            c.add(ModParticles.FX_WIND.get(), c.x + Math.cos(a) * d, c.y + h, c.z + Math.sin(a) * d, 0, c.r(0.12, 0.3), 0)
                    .size(0.5F * c.rf(0.7, 1.3) + r * 0.08F, 0.8F + r * 0.1F).life(c.ri(10, 16)).delay(c.ri(0, 10)).alpha(0.85F, 0.2F, 0.6F)
                    .spin(0.35F, c.rf(0, 6.28)).orbit(c.x, c.z, 0.42, -0.01).color(c.rand.nextInt(3) == 0 ? c.color : pale);
        }
        ring(c, c.x, c.y, c.z, r, 10, pale, 0.7F, 0);
        ring(c, c.x, c.y, c.z, r * 0.7F, 10, pale, 0.5F, 6);
        for (int i = 0; i < Mth.clamp(Math.round(8 + r * 4), 8, 26); i++) {
            double a = c.ang(), d = r * c.r(0.3, 0.9);
            c.add(ModParticles.FX_PUFF.get(), c.x + Math.cos(a) * d, c.y + 0.2, c.z + Math.sin(a) * d, 0, c.r(0.08, 0.22), 0)
                    .size(0.4F, 0.9F).life(c.ri(12, 20)).delay(c.ri(0, 8)).alpha(0.45F, 0.2F, 0.4F).orbit(c.x, c.z, 0.3, 0.0).dim().color(DUST);
        }
        chunks(c, c.x, c.y, c.z, Mth.clamp(Math.round(4 + r * 3), 4, 18), 0, r * 0.8, 0.05, 0.6, c.color, 0.1F);
        shake(c, 0.4F + r * 0.15F, 6);
    }

    private static void flame(Ctx c) {
        float r = c.size;
        int hot = mix(c.color, WHITE, 0.6F);
        ring(c, c.x, c.y - 0.9, c.z, r, 9, hot, 0.8F, 0);
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, c.y, c.z, Math.min(6F, r * 0.8F), 0, 0);
        if (flash != null) flash.setColor((hot >> 16 & 0xFF) / 255F, (hot >> 8 & 0xFF) / 255F, (hot & 0xFF) / 255F);
        int n = Mth.clamp(Math.round(14 + r * 7), 14, 56);
        for (int i = 0; i < n; i++) {
            double a = c.ang(), v = r * c.r(0.04, 0.11), d = r * 0.1;
            c.add(ModParticles.FX_FLAME.get(), c.x + Math.cos(a) * d, c.y + c.r(-0.7, 0.3), c.z + Math.sin(a) * d, Math.cos(a) * v, c.r(0.02, 0.1), Math.sin(a) * v)
                    .size(0.3F + r * 0.05F, 0.55F + r * 0.08F).life(c.ri(9, 16)).drag(0.88F).alpha(0.95F, 0F, 0.5F).color(c.rand.nextInt(3) == 0 ? hot : c.color);
        }
        motes(c, c.x, c.y - 0.3, c.z, Mth.clamp(Math.round(10 + r * 5), 10, 40), r * 0.7, 0.06, 0.14, hot, 0.09F, 18);
        streaks(c, c.x, c.y, c.z, Mth.clamp(Math.round(6 + r * 2), 6, 20), 0.25 + r * 0.04, 0.2, hot, 0.36F);
        shake(c, 0.4F + r * 0.15F, 5);
    }

    private static void stars(Ctx c) {
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, c.y, c.z, 1.6F + c.size, 0, 0);
        if (flash != null) flash.setColor(1F, 1F, 1F);
        // 頭の周りを回る星
        for (int i = 0; i < 5; i++) {
            double a = Math.PI * 2 * i / 5, d = 0.5 + c.size * 0.3;
            c.add(ModParticles.FX_GLINT.get(), c.x + Math.cos(a) * d, c.y + 0.4, c.z + Math.sin(a) * d, 0, 0.01, 0)
                    .size(0.26F, 0.26F).life(22).alpha(1F, 0.1F, 0.7F).orbit(c.x, c.z, 0.3, 0.0).color(0xFFE680);
        }
        chunks(c, c.x, c.y, c.z, 10, 0, 0.4, 0.14, 0.3, ROCK, 0.11F);
        streaks(c, c.x, c.y, c.z, 10, 0.3, 0.1, WHITE, 0.4F);
        puffs(c, c.x, c.y - 0.4, c.z, 6, 0, 0.5, 0.08, 0.04, DUST, 0.5F, 0.55F);
        shake(c, 1.2F, 7);
    }

    private static void slime(Ctx c) {
        float r = c.size;
        int pale = mix(c.color, WHITE, 0.35F);
        c.add(ModParticles.FX_SPLAT.get(), c.x, c.y, c.z, 0, 0, 0).size(r * 0.4F, r * 1.05F).ease(0.35F).life(40).alpha(0.75F, 0F, 0.5F).yaw(c.rf(0, 360)).color(c.color);
        ring(c, c.x, c.y, c.z, r, 9, pale, 0.7F, 0);
        // 跳ねる粘液のしずく
        int n = Mth.clamp(Math.round(10 + r * 6), 10, 40);
        for (int i = 0; i < n; i++) {
            double a = c.ang(), v = c.r(0.06, 0.2) + r * 0.012;
            c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * r * 0.2, c.y + 0.2, c.z + Math.sin(a) * r * 0.2, Math.cos(a) * v, c.r(0.2, 0.5), Math.sin(a) * v)
                    .size(0.12F * c.rf(0.7, 1.5), 0.08F).life(c.ri(14, 24)).grav(1.2F).drag(0.98F).alpha(0.95F, 0F, 0.8F).solid(true).color(c.rand.nextBoolean() ? pale : c.color);
        }
        shake(c, 0.3F + r * 0.15F, 4);
    }

    private static void sweep(Ctx c) {
        float r = c.size;
        int hot = mix(c.color, WHITE, 0.65F);
        // 前へ走る三日月(腰の高さと地面の 2 枚)
        c.add(ModParticles.FX_ARC.get(), c.x, c.y + 1.0, c.z, 0, 0, 0).size(r * 0.75F, r * 1.05F).ease(0.5F).life(7).alpha(1F, 0F, 0.5F).yaw(c.yaw).color(hot);
        c.add(ModParticles.FX_ARC.get(), c.x, c.y + 0.6, c.z, 0, 0, 0).size(r * 0.6F, r * 0.95F).ease(0.5F).life(9).alpha(0.7F, 0F, 0.4F).yaw(c.yaw).color(c.color).delay(1);
        c.add(ModParticles.FX_ARC.get(), c.x, c.y, c.z, 0, 0, 0).size(r * 0.7F, r * 1.0F).ease(0.5F).life(10).alpha(0.45F, 0F, 0.4F).yaw(c.yaw).color(SOOT).dim();
        double fx = -Math.sin(Math.toRadians(c.yaw)), fz = Math.cos(Math.toRadians(c.yaw));
        for (int i = 0; i < Mth.clamp(Math.round(6 + r * 2), 6, 18); i++) {
            double off = c.r(-1.1, 1.1), dx = fx * Math.cos(off) - fz * Math.sin(off), dz = fz * Math.cos(off) + fx * Math.sin(off);
            c.add(ModParticles.FX_PUFF.get(), c.x + dx * r * 0.8, c.y + 0.2, c.z + dz * r * 0.8, dx * 0.1, 0.02, dz * 0.1)
                    .size(0.4F, 0.9F).life(c.ri(10, 16)).drag(0.88F).alpha(0.5F, 0.1F, 0.4F).dim().color(DUST);
        }
    }

    private static void roar(Ctx c) {
        float r = c.size;
        int pale = mix(c.color, WHITE, 0.6F);
        for (int i = 0; i < 4; i++) ring(c, c.x, c.y, c.z, r * (0.55F + 0.15F * i), 12, i % 2 == 0 ? pale : c.color, 0.85F - 0.12F * i, i * 4);
        // 外へ流れる風の筋(低く)
        int n = Mth.clamp(Math.round(16 + r * 3), 16, 44);
        for (int i = 0; i < n; i++) {
            double a = c.ang(), v = 0.3 + r * 0.05;
            c.add(ModParticles.FX_STREAK.get(), c.x + Math.cos(a) * 1.2, c.y + c.r(0.3, 2.6), c.z + Math.sin(a) * 1.2, Math.cos(a) * v, 0, Math.sin(a) * v)
                    .size(0.55F, 0.25F).life(c.ri(8, 13)).delay(c.ri(0, 12)).drag(0.92F).alpha(0.8F, 0.1F, 0.5F).align(false).color(pale);
        }
        puffs(c, c.x, c.y, c.z, Mth.clamp(Math.round(10 + r * 2), 10, 30), r * 0.2, r * 0.5, 0.14 + r * 0.01, 0.02, DUST, 0.7F, 0.5F);
        shake(c, 1.6F, 18);
    }

    private static void appear(Ctx c) {
        float r = c.size;
        puffs(c, c.x, c.y, c.z, 8, 0, r * 0.4, 0.04, 0.09, mix(SOOT, c.color, 0.2F), 0.55F, 0.7F);
        motes(c, c.x, c.y, c.z, 8, r * 0.5, 0.01, 0.12, mix(c.color, WHITE, 0.4F), 0.09F, 14);
        ring(c, c.x, c.y, c.z, r, 8, c.color, 0.6F, 0);
    }

    // ---- ボスの飾り(2026-11-29。依頼者の指示「レイドを除いた全てのボスの攻撃エフェクトを豪華にして戦っててワクワクするように」)
    // 決めた事(桜井氏の動画の考え方を借りた): 構えの 1 tick 目に頭の上で大きく光らせて受け付けを見せる(色で分ける: 白金 = パリィできる、赤 = できない)。
    // 技の出は閃光と光条で「パッ」と。一撃は 閃光 → 光柱と重なる輪 → 黒煙 → 残り火 の段を踏み、暗い色(煤の輪・黒煙)を必ず混ぜて明るい床でも読めるようにする。
    // 大きい物は少なく、小さい物を多く。体を隠さない(光柱は細く、すぐ消える)。遠い時は粒を半分に。画面の揺れと閃光は近い時だけ・距離で弱める。

    public static final int BOSS_GOLD = 0xFFD98A;

    /** 遠い時に粒を減らす割合。 */
    private static int lod(Ctx c, int n) {
        return dist(c) > 36 ? Math.max(1, n / 2) : n;
    }

    /** 構えの 1 tick 目(場所 = 足元、size = 体の高さ、yaw = 構えの長さ。パリィできない技は負)。 */
    private static void bossTell(Ctx c) {
        boolean danger = c.yaw < 0;
        int wind = Math.max(2, Math.abs(Math.round(c.yaw)));
        boolean big = danger || wind >= 24;
        float h = c.size;
        int col = danger ? RED : BOSS_GOLD, hot = mix(col, WHITE, 0.55F);
        double hy = c.y + h * 1.02 + 0.3;
        float s = Mth.clamp(h * 0.32F, 0.6F, 3.2F);
        // 頭の上の「キラーン」: 白い星形 → 色の星形(回る) → 細い輪
        c.add(ModParticles.FX_STARBURST.get(), c.x, hy, c.z, 0, 0, 0).size(s * 0.5F, s * 1.4F).ease(0.25F).life(8).alpha(1F, 0F, 0.6F).spin(0F, c.rf(-0.3, 0.3)).color(WHITE);
        c.add(ModParticles.FX_STARBURST.get(), c.x, hy, c.z, 0, 0, 0).size(s * 0.8F, s * 2.1F).ease(0.3F).life(11).alpha(0.75F, 0F, 0.5F).spin(0.06F, c.rf(0, 1)).color(col).glow();
        halo(c, c.x, hy, c.z, s * 1.6F, 9, hot, 0.85F, 0);
        glints(c, c.x, hy, c.z, danger ? 6 : 3, s * 0.6, hot, 0.3F);
        // 足元: 外から足元へ走って集まる光の筋と、暗い輪(床に敷く)
        float rr = Mth.clamp(h * 0.7F, 1.6F, 7F);
        int n = lod(c, Mth.clamp(Math.round(8 + rr * 2), 8, 22));
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = rr * c.r(0.85, 1.25);
            int life = c.ri(7, 11);
            c.add(ModParticles.FX_STREAK.get(), c.x + Math.cos(a) * d, c.y + c.r(0.05, 0.6), c.z + Math.sin(a) * d, -Math.cos(a) * d / life, 0, -Math.sin(a) * d / life)
                    .size(0.42F, 0.12F).life(life).delay(c.ri(0, 3)).alpha(0.9F, 0.2F, 0.7F).align(false).color(c.rand.nextInt(3) == 0 ? WHITE : hot);
        }
        ring(c, c.x, c.y + 0.02, c.z, rr * 0.9F, 10, SOOT, 0.45F, 0).dim();
        if (!big) return;
        // 大技: 足元から体へ昇る光の粒の柱と、周りに立つ細い光柱(構えの間)
        int life = Mth.clamp(wind, 12, 50);
        for (int k = 0; k < 4; k++) {
            double a = Math.PI / 2 * k + c.r(0, 0.6), d = rr * 0.95;
            beam(c, c.x + Math.cos(a) * d, c.y, c.z + Math.sin(a) * d, 1.2F + h * 0.4F, 0.14F, 0.03F, Math.max(8, life / 3), hot, 0.6F, k * 3);
        }
        int m = lod(c, Mth.clamp(Math.round(life * 0.6F), 8, 30));
        for (int i = 0; i < m; i++) {
            double a = c.ang(), d = rr * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * d, c.y + 0.1, c.z + Math.sin(a) * d, -Math.cos(a) * d * 0.03, c.r(0.06, 0.14), -Math.sin(a) * d * 0.03)
                    .size(0.1F * c.rf(0.7, 1.5), 0.04F).life(c.ri(12, 20)).delay(c.ri(0, Math.max(1, life - 10))).drag(0.96F).alpha(1F, 0.1F, 0.6F).color(c.rand.nextBoolean() ? col : hot);
        }
        if (danger && dist(c) < 18) ScreenFx.dim(0.16F, life, true);
    }

    /** 技が出た瞬間(場所 = 体の真ん中、size = 体の幅、yaw = 向き + 大技は BIG)。 */
    private static void bossRelease(Ctx c) {
        boolean big = c.yaw >= com.mmmo.mob.fx.MobFx.BIG - 1;
        float w = Mth.clamp(c.size, 0.6F, 6F);
        int hot = mix(c.color, WHITE, 0.6F);
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, c.y, c.z, Math.min(7F, w * (big ? 1.4F : 0.9F)), 0, 0);
        if (flash != null) flash.setColor(1F, 1F, 1F);
        c.add(ModParticles.FX_STARBURST.get(), c.x, c.y, c.z, 0, 0, 0).size(w * 0.6F, w * (big ? 2.2F : 1.4F)).ease(0.3F).life(big ? 9 : 6).alpha(0.8F, 0F, 0.5F).spin(0F, c.rf(0, 1)).color(c.color).glow();
        streaks(c, c.x, c.y, c.z, lod(c, big ? 18 : 9), 0.35 + w * 0.06, 0.15, hot, 0.45F + w * 0.05F);
        if (dist(c) < SCREEN_RANGE) ScreenFx.release();
        if (big) {
            halo(c, c.x, c.y, c.z, w * 1.8F, 8, hot, 0.9F, 0);
            halo(c, c.x, c.y, c.z, w * 1.2F, 7, SOOT, 0.5F, 1).dim();
            if (dist(c) < 16) ScreenFx.flash(hot, 0.12F, 4);
            shake(c, 0.7F + w * 0.12F, 6);
        }
    }

    /** 地面への一撃に重ねる(size = 範囲の半径)。閃光 → 光柱と重なる輪 → 黒煙 → 残り火。 */
    private static void bossImpact(Ctx c) {
        float r = Mth.clamp(c.size, 0.8F, 14F);
        int hot = mix(c.color, WHITE, 0.6F), deep = mix(c.color, SOOT, 0.55F);
        // 閃光(真ん中の白と、色の星形)
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, c.y + 0.6, c.z, Math.min(9F, 1.2F + r * 0.7F), 0, 0);
        if (flash != null) flash.setColor(1F, 1F, 1F);
        c.add(ModParticles.FX_STARBURST.get(), c.x, c.y + 0.5, c.z, 0, 0, 0).size(r * 0.45F, r * 1.15F).ease(0.35F).life(8).alpha(0.9F, 0F, 0.6F).spin(0F, c.rf(0, 1)).color(WHITE);
        c.add(ModParticles.FX_STARBURST.get(), c.x, c.y + 0.5, c.z, 0, 0, 0).size(r * 0.6F, r * 1.5F).ease(0.35F).life(11).alpha(0.6F, 0F, 0.5F).spin(0.04F, c.rf(0, 1)).color(c.color).glow();
        // 光柱(細く、すぐ消える。体を隠さない)
        beam(c, c.x, c.y, c.z, 2.5F + r * 0.9F, Math.min(1.6F, 0.25F + r * 0.12F), 0.04F, 9, hot, 0.85F, 0);
        // 重なる輪: 白 → 色 → 暗い色(床で読める)、少しずつ遅れて
        ring(c, c.x, c.y + 0.03, c.z, r * 1.25F, Math.round(10 + r * 0.8F), deep, 0.55F, 1).dim();
        ring(c, c.x, c.y + 0.04, c.z, r * 1.1F, Math.round(9 + r * 0.7F), WHITE, 0.8F, 0);
        ring(c, c.x, c.y + 0.05, c.z, r * 0.85F, Math.round(10 + r * 0.7F), c.color, 0.75F, 3);
        // 外へ飛ぶ光条と、大きめの破片(暗い色を混ぜる)
        streaks(c, c.x, c.y + 0.4, c.z, lod(c, Mth.clamp(Math.round(10 + r * 2.5F), 10, 36)), 0.3 + r * 0.05, 0.45, hot, 0.5F + Math.min(0.4F, r * 0.03F));
        chunks(c, c.x, c.y, c.z, lod(c, Mth.clamp(Math.round(6 + r * 2), 6, 26)), r * 0.1, r * 0.6, 0.1 + r * 0.012, 0.55, deep, 0.2F);
        // 黒煙(少し遅れて昇り、長く残る)と残り火
        smoke(c, c.x, c.y, c.z, lod(c, Mth.clamp(Math.round(2 + r * 0.6F), 2, 9)), r * 0.6, 0.5F + Math.min(0.6F, r * 0.05F), 22, 4);
        embers(c, c.x, c.y, c.z, lod(c, Mth.clamp(Math.round(6 + r * 2), 6, 28)), r * 0.8, 0.05, 26, 6);
        motes(c, c.x, c.y + 0.2, c.z, lod(c, Mth.clamp(Math.round(4 + r), 4, 14)), r * 0.7, 0.02, 0.06, hot, 0.1F, 30);
        double d = dist(c);
        if (d < r + 8) ScreenFx.flash(hot, 0.16F * (float) Math.max(0.3, 1.0 - d / (r + 8)), 5);
        shake(c, 0.5F + r * 0.2F, 8);
    }

    /** 薙ぎ払いに重ねる(yaw = 向き、size = 長さ)。光る三日月の重ね・残像・刃先の火花。 */
    private static void bossSlash(Ctx c) {
        float r = Mth.clamp(c.size, 1F, 12F);
        int hot = mix(c.color, WHITE, 0.7F);
        c.add(ModParticles.FX_ARC.get(), c.x, c.y + 1.05, c.z, 0, 0, 0).size(r * 0.8F, r * 1.15F).ease(0.45F).life(6).alpha(1F, 0F, 0.5F).yaw(c.yaw).color(WHITE).glow();
        c.add(ModParticles.FX_ARC.get(), c.x, c.y + 1.0, c.z, 0, 0, 0).size(r * 0.7F, r * 1.25F).ease(0.5F).life(9).alpha(0.8F, 0F, 0.45F).yaw(c.yaw).color(c.color).glow();
        // 残像(遅れて薄く)
        for (int k = 1; k <= 2; k++)
            c.add(ModParticles.FX_ARC.get(), c.x, c.y + 1.0 - 0.15 * k, c.z, 0, 0, 0).size(r * 0.65F, r * 1.1F).ease(0.5F).life(8).delay(k * 2).alpha(0.45F / k, 0F, 0.4F)
                    .yaw(c.yaw + (k % 2 == 0 ? 6 : -6)).color(mix(c.color, SOOT, 0.3F * k)).dim();
        // 刃先の火花: 三日月の縁に沿って外へ飛ぶ
        double base = Math.toRadians(c.yaw + 90);
        int n = lod(c, Mth.clamp(Math.round(8 + r * 2.5F), 8, 30));
        for (int i = 0; i < n; i++) {
            double a = base + c.r(-1.05, 1.05), d = r * c.r(0.85, 1.1), v = c.r(0.15, 0.4);
            c.add(ModParticles.FX_STREAK.get(), c.x + Math.cos(a) * d, c.y + c.r(0.6, 1.4), c.z + Math.sin(a) * d, Math.cos(a) * v, c.r(-0.02, 0.12), Math.sin(a) * v)
                    .size(0.36F, 0.1F).life(c.ri(5, 9)).delay(c.ri(0, 2)).drag(0.85F).alpha(1F, 0F, 0.5F).align(false).color(c.rand.nextInt(3) == 0 ? WHITE : hot);
        }
        glints(c, c.x + Math.cos(base) * r * 0.9, c.y + 1.0, c.z + Math.sin(base) * r * 0.9, 3, r * 0.4, WHITE, 0.3F);
        // 立った斬撃の筋(床の三日月は低い視点で細く見えるので、画面を向く大きな筋を前に 2 本。白 → 色)
        double fx = Math.cos(base) * r * 0.55, fz = Math.sin(base) * r * 0.55;
        float tilt = c.rf(-0.5F, 0.5F);
        for (int k = 0; k < 2; k++) {
            Particle sl = c.mc.particleEngine.createParticle(ModParticles.HIT_SLASH.get(), c.x + fx, c.y + 1.1, c.z + fz, Math.min(8F, r * (k == 0 ? 0.75F : 1.0F)), tilt + k * 0.35F, 0);
            if (sl != null) sl.setColor(k == 0 ? 1F : (hot >> 16 & 0xFF) / 255F, k == 0 ? 1F : (hot >> 8 & 0xFF) / 255F, k == 0 ? 1F : (hot & 0xFF) / 255F);
        }
        shake(c, 0.4F + r * 0.08F, 5);
    }

    /** 咆哮に重ねる: 走る衝撃の輪(白と暗い色)・閃光・巻き上がる土煙。 */
    private static void bossRoar(Ctx c) {
        float r = Mth.clamp(c.size, 2F, 16F);
        int pale = mix(c.color, WHITE, 0.6F);
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, c.y + 1.5, c.z, Math.min(8F, 2F + r * 0.4F), 0, 0);
        if (flash != null) flash.setColor(1F, 1F, 1F);
        for (int k = 0; k < 3; k++) {
            halo(c, c.x, c.y + 1.5, c.z, 2F + r * (0.5F + 0.35F * k), 10, k == 1 ? SOOT : pale, k == 1 ? 0.5F : 0.8F, k * 3);
            ring(c, c.x, c.y + 0.04, c.z, r * (1.0F + 0.25F * k), 14, k == 1 ? SOOT : WHITE, k == 1 ? 0.5F : 0.7F, k * 3).dim();
        }
        puffs(c, c.x, c.y, c.z, lod(c, Mth.clamp(Math.round(12 + r * 2), 12, 36)), r * 0.3, r * 0.9, 0.2 + r * 0.01, 0.06, mix(DUST, c.color, 0.15F), 0.9F, 0.55F);
        chunks(c, c.x, c.y, c.z, lod(c, Mth.clamp(Math.round(8 + r), 8, 24)), r * 0.2, r * 0.8, 0.12, 0.7, EARTH, 0.16F);
        double d = dist(c);
        if (d < r * 2 + 8) ScreenFx.flash(pale, 0.2F * (float) Math.max(0.3, 1.0 - d / (r * 2 + 8)), 7);
    }

    /** 突進の足跡(yaw = 向き、size = 体の大きさ): 体の後ろへ流れる速さの筋と、蹴り上げる土。 */
    private static void bossDash(Ctx c) {
        float s = Mth.clamp(c.size, 0.8F, 6F);
        double fx = -Math.sin(Math.toRadians(c.yaw)), fz = Math.cos(Math.toRadians(c.yaw)), sx = -fz, sz = fx;
        int hot = mix(c.color, WHITE, 0.6F);
        for (int i = 0; i < lod(c, 7); i++) {
            double side = c.r(-1, 1) * s * 0.9, up = c.r(0.2, 1.8) * s * 0.7, v = c.r(0.5, 0.9);
            c.add(ModParticles.FX_STREAK.get(), c.x + sx * side, c.y + up, c.z + sz * side, -fx * v, 0, -fz * v)
                    .size(0.9F + s * 0.25F, 0.12F).life(c.ri(4, 7)).drag(0.8F).alpha(0.85F, 0F, 0.5F).align(false).color(c.rand.nextInt(3) == 0 ? WHITE : hot);
        }
        for (int i = 0; i < lod(c, 4); i++) {
            double side = c.r(-1, 1) * s * 0.6, v = c.r(0.1, 0.25);
            c.add(ModParticles.FX_PUFF.get(), c.x + sx * side, c.y + 0.15, c.z + sz * side, -fx * v, c.r(0.03, 0.08), -fz * v)
                    .size(0.4F, 0.9F + s * 0.15F).life(c.ri(12, 20)).drag(0.9F).alpha(0.5F, 0.1F, 0.4F).dim().color(DUST);
        }
        chunks(c, c.x, c.y, c.z, lod(c, 3), 0, s * 0.4, 0.06, 0.4, EARTH, 0.12F);
    }

    // ---- ボスの大技(2026-11-29。地域ごとに作り込む。考え方は「ボスの飾り」と同じ)

    /** 大竜巻(size = 半径、yaw = 続く長さ)。 */
    private static void windStorm(Ctx c) {
        float r = Mth.clamp(c.size, 2F, 16F);
        int dur = Mth.clamp(Math.round(c.yaw), 10, 60);
        int pale = mix(c.color, WHITE, 0.55F), deep = mix(c.color, SOOT, 0.5F);
        float height = 3F + r * 1.4F;
        // ねじれて昇る風の筋(柱の外側ほど高く広がる漏斗の形)
        int n = lod(c, Mth.clamp(Math.round(45 + r * 9), 45, 160));
        for (int i = 0; i < n; i++) {
            double k = c.rand.nextDouble(), a = c.ang(), d = r * (0.25 + 0.7 * k) * c.r(0.85, 1.1);
            c.add(ModParticles.FX_WIND.get(), c.x + Math.cos(a) * d, c.y + height * k * c.r(0.7, 1.0), c.z + Math.sin(a) * d, 0, c.r(0.15, 0.35), 0)
                    .size(0.6F + r * 0.1F, 1.0F + r * 0.12F).life(c.ri(10, 18)).delay(c.ri(0, dur)).alpha(0.85F, 0.15F, 0.6F)
                    .spin(0.4F, c.rf(0, 6.28)).orbit(c.x, c.z, 0.38 + 0.15 * (1 - k), -0.004).color(c.rand.nextInt(4) == 0 ? c.color : c.rand.nextInt(3) == 0 ? deep : pale);
        }
        // 巻き込まれる葉と破片(回りながら昇る)
        for (int i = 0; i < lod(c, Mth.clamp(Math.round(10 + r * 3), 10, 40)); i++) {
            double a = c.ang(), d = r * c.r(0.3, 0.9);
            c.add(ModParticles.FX_PETAL.get(), c.x + Math.cos(a) * d, c.y + c.r(0.2, 1.5), c.z + Math.sin(a) * d, 0, c.r(0.12, 0.3), 0)
                    .size(0.16F * c.rf(0.8, 1.6), 0.12F).life(c.ri(20, 34)).delay(c.ri(0, dur)).alpha(1F, 0.1F, 0.7F).spin(c.rf(-0.3, 0.3), c.rf(0, 6.28))
                    .orbit(c.x, c.z, 0.3, -0.002).color(c.rand.nextBoolean() ? 0x6FA848 : mix(c.color, 0x6FA848, 0.4F));
            c.add(ModParticles.FX_CHUNK.get(), c.x + Math.cos(a) * d * 0.8, c.y + 0.3, c.z + Math.sin(a) * d * 0.8, 0, c.r(0.15, 0.32), 0)
                    .size(0.14F * c.rf(0.7, 1.4), 0.1F).life(c.ri(18, 28)).delay(c.ri(0, dur)).alpha(1F, 0F, 0.8F).spin(c.rf(-0.4, 0.4), c.rf(0, 6.28))
                    .orbit(c.x, c.z, 0.33, -0.003).dim().color(mix(EARTH, c.color, 0.2F));
        }
        // 足元の圧の輪(続く間、繰り返し外へ走る。暗い輪を下に敷く)
        for (int t = 0; t < dur; t += 6) {
            ring(c, c.x, c.y + 0.03, c.z, r * 1.15F, 10, deep, 0.45F, t).dim();
            ring(c, c.x, c.y + 0.04, c.z, r, 9, pale, 0.6F, t);
        }
        puffs(c, c.x, c.y, c.z, lod(c, Mth.clamp(Math.round(10 + r * 3), 10, 36)), r * 0.4, r * 1.0, 0.1 + r * 0.01, 0.05, DUST, 0.8F, 0.5F);
        // 終わりに弾ける(閃光・輪・外へ走る筋)
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, c.y + 1.5, c.z, Math.min(9F, 2F + r * 0.5F), 0, 0);
        if (flash != null) flash.setColor(1F, 1F, 1F);
        ring(c, c.x, c.y + 0.05, c.z, r * 1.5F, 14, WHITE, 0.85F, dur);
        halo(c, c.x, c.y + height * 0.4, c.z, r * 1.4F, 10, pale, 0.7F, dur);
        for (int i = 0; i < lod(c, 24); i++) {
            double a = c.ang(), v = 0.5 + r * 0.05;
            c.add(ModParticles.FX_STREAK.get(), c.x + Math.cos(a) * r * 0.5, c.y + c.r(0.3, height * 0.6), c.z + Math.sin(a) * r * 0.5, Math.cos(a) * v, 0, Math.sin(a) * v)
                    .size(0.8F, 0.18F).life(c.ri(7, 11)).delay(dur + c.ri(0, 2)).drag(0.9F).alpha(0.9F, 0F, 0.5F).align(false).color(pale);
        }
        double d = dist(c);
        if (d < r * 2 + 10) ScreenFx.flash(pale, 0.18F * (float) Math.max(0.3, 1.0 - d / (r * 2 + 10)), 6);
        shake(c, 0.8F + r * 0.15F, Math.min(40, dur));
    }

    /** 風の刃(場所 = 出る所、yaw = 向き、size = 長さ): 立った三日月が走り、草と土を巻き上げる。 */
    private static void windBlade(Ctx c) {
        float len = Mth.clamp(c.size, 3F, 40F);
        double fx = -Math.sin(Math.toRadians(c.yaw)), fz = Math.cos(Math.toRadians(c.yaw)), sx = -fz, sz = fx;
        int pale = mix(c.color, WHITE, 0.6F);
        double step = 1.4, speed = 1.4;   // 1 tick に 1 歩
        int steps = (int) (len / step);
        for (int s = 0; s <= steps; s++) {
            double bx = c.x + fx * s * step, bz = c.z + fz * s * step;
            // 立った三日月(横に開いた弧の形に筋を並べ、前へ流す)
            for (int k = -4; k <= 4; k++) {
                double a = k * 0.32, lat = Math.sin(a) * 1.5, up = 1.0 + Math.cos(a) * 1.3 - 0.6;
                c.add(ModParticles.FX_STREAK.get(), bx + sx * lat, c.y + up, bz + sz * lat, fx * speed * 0.6, 0, fz * speed * 0.6)
                        .size(0.7F, 0.16F).life(3).delay(s).alpha(1F, 0F, 0.5F).align(false).color(Math.abs(k) <= 1 ? WHITE : pale);
            }
            if (s % 2 == 0) {
                c.add(ModParticles.FX_PETAL.get(), bx + sx * c.r(-1, 1), c.y + 0.2, bz + sz * c.r(-1, 1), fx * 0.15 + c.r(-0.05, 0.05), c.r(0.15, 0.3), fz * 0.15 + c.r(-0.05, 0.05))
                        .size(0.14F, 0.1F).life(c.ri(18, 28)).delay(s).grav(0.3F).drag(0.94F).alpha(1F, 0.1F, 0.7F).spin(c.rf(-0.4, 0.4), c.rf(0, 6.28)).color(0x7AB050);
                c.add(ModParticles.FX_PUFF.get(), bx, c.y + 0.15, bz, fx * 0.1, 0.03, fz * 0.1).size(0.4F, 0.9F).life(c.ri(12, 18)).delay(s).drag(0.9F).alpha(0.45F, 0.1F, 0.4F).dim().color(DUST);
            }
        }
        // 走った跡に残る暗い筋
        for (int s = 0; s <= steps; s += 2)
            c.add(ModParticles.FX_ARC.get(), c.x + fx * s * step, c.y + 0.03, c.z + fz * s * step, 0, 0, 0).size(0.6F, 1.6F).ease(0.4F).life(16).delay(s)
                    .alpha(0.4F, 0F, 0.5F).yaw(c.yaw).color(SOOT).dim();
        shake(c, 0.5F, 6);
    }

    /** 落石(場所 = 着く所、size = 円の半径、yaw = 着くまでの tick)。着いた後の土煙は別に出る。 */
    private static void rockfall(Ctx c) {
        float r = Mth.clamp(c.size, 1F, 8F);
        int t = Mth.clamp(Math.round(c.yaw), 6, 60);
        double h = 9 + r * 2;
        // 足元に濃くなる影(着く時に一番濃い)
        c.add(ModParticles.FX_SPLAT.get(), c.x, c.y + 0.02, c.z, 0, 0, 0).size(r * 0.3F, r * 0.95F).ease(0.9F).life(t + 2).alpha(0.75F, 0.9F, 0.97F).yaw(c.rf(0, 360)).color(SOOT).dim();
        // 大岩(大 1 つ・小 2 つ)。落ちる途中は土煙の尾
        int fall = Math.max(4, Math.min(t, 14));
        for (int k = 0; k < 3; k++) {
            double ox = k == 0 ? 0 : c.r(-r * 0.5, r * 0.5), oz = k == 0 ? 0 : c.r(-r * 0.5, r * 0.5);
            float size = k == 0 ? 1.0F + r * 0.25F : 0.45F + r * 0.08F;
            int start = t - fall - (k == 0 ? 0 : c.ri(-2, 2));
            c.add(ModParticles.FX_CHUNK.get(), c.x + ox, c.y + h, c.z + oz, 0, -h / fall, 0).size(size, size * 0.85F).life(fall).delay(Math.max(0, start))
                    .alpha(1F, 0.05F, 0.95F).spin(c.rf(-0.3, 0.3), c.rf(0, 6.28)).dim().color(mix(ROCK, c.color, 0.25F));
            for (int j = 0; j < fall; j += 2)
                c.add(ModParticles.FX_PUFF.get(), c.x + ox, c.y + h - h * j / fall, c.z + oz, 0, 0.02, 0).size(size * 0.6F, size * 1.4F).life(c.ri(8, 14))
                        .delay(Math.max(0, start + j)).alpha(0.4F, 0.1F, 0.4F).dim().color(DUST);
        }
    }

    /** 結晶の突き上げ(size = 半径): 地面が割れ → 結晶の房が弾み出て静止 → 砕けて破片ときらめきが残る(霜は無し)。 */
    private static void crystalErupt(Ctx c) {
        float r = Mth.clamp(c.size, 0.8F, 8F);
        int hot = mix(c.color, WHITE, 0.6F), deep = mix(c.color, SOOT, 0.55F);
        crack(c, Math.min(5F, 1F + r * 0.6F), 60);
        ring(c, c.x, c.y + 0.03, c.z, r * 1.2F, 10, deep, 0.5F, 0).dim();
        beam(c, c.x, c.y, c.z, 3F + r * 1.4F, r * 0.45F, 0.05F, 6, hot, 0.75F, 0);
        cluster(c, c.x, c.y, c.z, r, Mth.clamp(Math.round(6 + r * 3F), 7, 18), Math.min(7F, 1.8F + r * 1.0F), 16, 0, true);
        chunks(c, c.x, c.y, c.z, lod(c, Mth.clamp(Math.round(8 + r * 3), 8, 26)), 0, r * 0.8, 0.08, 0.5, EARTH, 0.14F);
        puffs(c, c.x, c.y, c.z, lod(c, Mth.clamp(Math.round(6 + r * 2), 6, 18)), 0, r * 0.8, 0.06, 0.05, DUST, 0.6F, 0.5F);
        glints(c, c.x, c.y + r * 0.6, c.z, lod(c, 8), r * 0.8, WHITE, 0.3F);
        motes(c, c.x, c.y + 0.3, c.z, lod(c, Mth.clamp(Math.round(6 + r * 2), 6, 20)), r * 0.9, 0.02, 0.06, hot, 0.1F, 30);
        shake(c, 0.5F + r * 0.2F, 6);
    }

    /** 陽の閃光(size = 半径): 大きな白い閃光・放射に走る光の筋・重なる光の輪・舞い散る花びら・漂う金の粒。 */
    private static void radiantBurst(Ctx c) {
        float r = Mth.clamp(c.size, 2F, 18F);
        int gold = mix(c.color, BOSS_GOLD, 0.5F), pale = mix(c.color, WHITE, 0.7F);
        double cy = c.y + 1.2;
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, cy, c.z, Math.min(12F, 3F + r * 0.7F), 0, 0);
        if (flash != null) flash.setColor(1F, 1F, 0.92F);
        c.add(ModParticles.FX_STARBURST.get(), c.x, cy, c.z, 0, 0, 0).size(r * 0.5F, r * 1.6F).ease(0.3F).life(12).alpha(1F, 0F, 0.6F).spin(0F, c.rf(0, 1)).color(WHITE);
        c.add(ModParticles.FX_STARBURST.get(), c.x, cy, c.z, 0, 0, 0).size(r * 0.8F, r * 2.2F).ease(0.3F).life(16).alpha(0.7F, 0F, 0.5F).spin(0.05F, c.rf(0, 1)).color(gold).glow();
        beam(c, c.x, c.y, c.z, 6F + r * 1.2F, Math.min(2.4F, 0.6F + r * 0.15F), 0.1F, 14, pale, 0.9F, 0);
        // 放射に走る光の筋(地面すれすれと腰の高さ)
        for (int i = 0; i < lod(c, Mth.clamp(Math.round(24 + r * 3), 24, 64)); i++) {
            double a = c.ang(), v = 0.6 + r * 0.06;
            c.add(ModParticles.FX_STREAK.get(), c.x, c.y + c.r(0.2, 2.2), c.z, Math.cos(a) * v, c.r(-0.02, 0.06), Math.sin(a) * v)
                    .size(1.0F + r * 0.05F, 0.2F).life(c.ri(7, 12)).drag(0.88F).alpha(1F, 0F, 0.5F).align(false).color(c.rand.nextInt(3) == 0 ? WHITE : gold);
        }
        for (int k = 0; k < 3; k++) {
            ring(c, c.x, c.y + 0.03 + k * 0.01, c.z, r * (1.0F + 0.2F * k), 12 + k * 2, k == 1 ? mix(gold, SOOT, 0.5F) : k == 0 ? WHITE : gold, k == 1 ? 0.5F : 0.85F, k * 3);
            halo(c, c.x, cy, c.z, r * (0.7F + 0.35F * k), 10 + k * 2, k == 0 ? WHITE : gold, 0.75F, k * 2);
        }
        // 舞い散る花びら(外へ飛んで、ゆっくり舞い落ちる)と金の粒
        for (int i = 0; i < lod(c, Mth.clamp(Math.round(14 + r * 3), 14, 50)); i++) {
            double a = c.ang(), v = c.r(0.15, 0.4) + r * 0.01;
            c.add(ModParticles.FX_PETAL.get(), c.x, cy, c.z, Math.cos(a) * v, c.r(0.1, 0.35), Math.sin(a) * v)
                    .size(0.18F * c.rf(0.8, 1.4), 0.14F).life(c.ri(30, 50)).grav(0.12F).drag(0.93F).alpha(1F, 0.1F, 0.7F).spin(c.rf(-0.3, 0.3), c.rf(0, 6.28))
                    .color(c.rand.nextBoolean() ? 0xFFF3B0 : c.rand.nextBoolean() ? 0xFFB8D0 : pale);
        }
        motes(c, c.x, c.y + 0.3, c.z, lod(c, Mth.clamp(Math.round(10 + r * 2), 10, 40)), r * 0.9, 0.03, 0.08, gold, 0.12F, 36);
        double d = dist(c);
        if (d < r * 2 + 12) ScreenFx.flash(0xFFF6D8, 0.38F * (float) Math.max(0.35, 1.0 - d / (r * 2 + 12)), 12);
        shake(c, 1.0F + r * 0.12F, 10);
    }

    /** 月の光(場所 = 足元、size = 外の半径、yaw = 内の半径)。 */
    private static void moonlight(Ctx c) {
        float rOut = Mth.clamp(c.size, 3F, 20F), rIn = Mth.clamp(c.yaw, 0.5F, rOut - 1F);
        int moon = 0xE6F0FF, blue = mix(c.color, 0x9FC4FF, 0.6F), deep = 0x1A2448;
        double my = c.y + 5 + rOut * 0.6;
        // 頭上の月(白い円盤の光と、ぼんやりした輪)
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, my, c.z, Math.min(8F, 2.5F + rOut * 0.25F), 0, 0);
        if (flash != null) flash.setColor(0.9F, 0.95F, 1F);
        c.add(ModParticles.FX_STARBURST.get(), c.x, my, c.z, 0, 0, 0).size(rOut * 0.3F, rOut * 0.55F).ease(0.4F).life(24).alpha(0.9F, 0.1F, 0.6F).spin(0.01F, c.rf(0, 1)).color(moon).glow();
        for (int k = 0; k < 3; k++) halo(c, c.x, my, c.z, 1.5F + rOut * (0.12F + 0.1F * k), 22, k == 1 ? deep : moon, k == 1 ? 0.35F : 0.6F, k * 2);
        // 輪の帯に降る月光の柱
        for (int i = 0; i < lod(c, 10); i++) {
            double a = c.ang(), d = rIn + (rOut - rIn) * c.r(0.15, 0.95);
            beam(c, c.x + Math.cos(a) * d, c.y, c.z + Math.sin(a) * d, (float) (my - c.y), c.rf(0.25F, 0.6F), 0.08F, c.ri(8, 14), moon, 0.55F, c.ri(0, 4));
        }
        // 内の安全な輪(暗く敷く)と、外へ走る白い輪
        ring(c, c.x, c.y + 0.03, c.z, rIn, 20, deep, 0.6F, 0).dim();
        ring(c, c.x, c.y + 0.04, c.z, rOut * 1.05F, 12, WHITE, 0.9F, 0);
        ring(c, c.x, c.y + 0.05, c.z, rOut * 0.85F, 12, blue, 0.7F, 3);
        // 帯から昇る銀の粒と、外へ走る光の筋
        for (int i = 0; i < lod(c, Mth.clamp(Math.round(20 + rOut * 3), 20, 70)); i++) {
            double a = c.ang(), d = rIn + (rOut - rIn) * c.rand.nextDouble();
            c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * d, c.y + 0.1, c.z + Math.sin(a) * d, 0, c.r(0.05, 0.15), 0)
                    .size(0.12F * c.rf(0.7, 1.4), 0.04F).life(c.ri(20, 36)).delay(c.ri(0, 6)).drag(0.97F).alpha(1F, 0.1F, 0.6F).color(c.rand.nextBoolean() ? moon : blue);
        }
        streaks(c, c.x, c.y + 0.6, c.z, lod(c, 20), 0.5 + rOut * 0.04, 0.05, moon, 0.7F);
        double d = dist(c);
        if (d < rOut + 14) {
            ScreenFx.flash(0xD8E6FF, 0.22F * (float) Math.max(0.35, 1.0 - d / (rOut + 14)), 9);
            ScreenFx.release();
        }
        shake(c, 0.9F + rOut * 0.08F, 9);
    }

    /** 根の走り(場所 = 出る所、yaw = 向き、size = 長さ)。1 tick に約 1.2 ブロック進む。 */
    private static void rootLine(Ctx c) {
        float len = Mth.clamp(c.size, 2F, 40F);
        double fx = -Math.sin(Math.toRadians(c.yaw)), fz = Math.cos(Math.toRadians(c.yaw)), sx = -fz, sz = fx;
        int wood = mix(c.color, BARK, 0.5F);
        double step = 1.2;
        int steps = (int) (len / step);
        for (int s = 1; s <= steps; s++) {
            double bx = c.x + fx * s * step, bz = c.z + fz * s * step;
            boolean last = s == steps;
            for (int k = 0; k < (last ? 4 : 2); k++) {
                double side = c.r(-0.9, 0.9);
                float h = (float) ((last ? 2.6 : 1.4) * c.r(0.7, 1.2));
                c.add(ModParticles.FX_SPIKE.get(), bx + sx * side, c.y, bz + sz * side, 0, 0, 0).spike(h, h * 0.22F).lean((float) (sx * side * 0.25 + fx * 0.15), (float) (sz * side * 0.25 + fz * 0.15))
                        .life(c.ri(16, 22)).delay(s).alpha(1F, 0F, 0.85F).dim().color(mix(wood, WHITE, c.rf(0.0, 0.2)));
            }
            if (s % 2 == 0) {
                c.add(ModParticles.FX_CRACK.get(), bx, c.y + 0.02, bz, 0, 0, 0).size(0.6F, 1.2F).ease(0.3F).life(40).delay(s).alpha(0.7F, 0F, 0.5F).color(SOOT).yaw(c.rf(0, 360)).dim();
                for (int j = 0; j < 3; j++)
                    c.add(ModParticles.FX_CHUNK.get(), bx, c.y + 0.1, bz, c.r(-0.1, 0.1), c.r(0.25, 0.45), c.r(-0.1, 0.1)).size(0.14F, 0.11F).life(c.ri(14, 22)).delay(s)
                            .grav(1.3F).drag(0.98F).alpha(1F, 0F, 0.75F).spin(c.rf(-0.5, 0.5), c.rf(0, 6.28)).dim().color(EARTH);
                c.add(ModParticles.FX_PUFF.get(), bx, c.y + 0.2, bz, 0, 0.04, 0).size(0.5F, 1.1F).life(c.ri(14, 20)).delay(s).drag(0.9F).alpha(0.5F, 0.1F, 0.4F).dim().color(mix(DUST, EARTH, 0.4F));
            }
        }
        shake(c, 0.6F, 8);
    }

    /** 花嵐(size = 半径、yaw = 着くまでの tick)。 */
    private static void petalRain(Ctx c) {
        float r = Mth.clamp(c.size, 1.5F, 10F);
        int t = Mth.clamp(Math.round(c.yaw), 0, 40);
        int pink = 0xFFB0D0, white = 0xFFF4F0, leaf = mix(c.color, 0x6FA848, 0.5F);
        if (t > 0) {
            // 空から降り注ぐ(着く時刻に揃える)
            for (int i = 0; i < lod(c, Mth.clamp(Math.round(20 + r * 8), 20, 80)); i++) {
                double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble()), h = c.r(4, 7);
                int fall = c.ri(Math.max(3, t - 6), Math.max(4, t));
                c.add(ModParticles.FX_PETAL.get(), c.x + Math.cos(a) * d + c.r(-1.5, 1.5), c.y + h, c.z + Math.sin(a) * d + c.r(-1.5, 1.5), c.r(-0.03, 0.03), -h / fall, c.r(-0.03, 0.03))
                        .size(0.17F * c.rf(0.8, 1.5), 0.14F).life(fall + 6).delay(Math.max(0, t - fall)).drag(1F).alpha(1F, 0.1F, 0.85F).spin(c.rf(-0.4, 0.4), c.rf(0, 6.28))
                        .color(c.rand.nextInt(3) == 0 ? leaf : c.rand.nextBoolean() ? pink : white);
            }
        }
        // 着くと渦を巻いて弾ける
        for (int i = 0; i < lod(c, Mth.clamp(Math.round(16 + r * 6), 16, 60)); i++) {
            double a = c.ang(), d = r * c.r(0.2, 1.0);
            c.add(ModParticles.FX_PETAL.get(), c.x + Math.cos(a) * d, c.y + c.r(0.1, 1.2), c.z + Math.sin(a) * d, 0, c.r(0.08, 0.22), 0)
                    .size(0.16F * c.rf(0.8, 1.5), 0.13F).life(c.ri(18, 30)).delay(t + c.ri(0, 4)).drag(0.95F).grav(0.05F).alpha(1F, 0.1F, 0.7F).spin(c.rf(-0.4, 0.4), c.rf(0, 6.28))
                    .orbit(c.x, c.z, 0.25, 0.04).color(c.rand.nextInt(3) == 0 ? leaf : c.rand.nextBoolean() ? pink : white);
        }
        for (int i = 0; i < lod(c, Mth.clamp(Math.round(8 + r * 3), 8, 30)); i++) {
            double a = c.ang(), d = r * c.r(0.3, 0.9);
            c.add(ModParticles.FX_WIND.get(), c.x + Math.cos(a) * d, c.y + c.r(0.0, 1.0), c.z + Math.sin(a) * d, 0, c.r(0.05, 0.15), 0)
                    .size(0.5F + r * 0.05F, 0.8F + r * 0.06F).life(c.ri(8, 14)).delay(t + c.ri(0, 4)).alpha(0.7F, 0.2F, 0.6F).spin(0.35F, c.rf(0, 6.28)).orbit(c.x, c.z, 0.4, 0.02).color(pink);
        }
        ring(c, c.x, c.y + 0.04, c.z, r * 1.1F, 10, pink, 0.7F, t);
        ring(c, c.x, c.y + 0.03, c.z, r * 1.25F, 12, mix(leaf, SOOT, 0.5F), 0.45F, t).dim();
    }

    /** 花の魔法陣(size = 半径、yaw = 続く長さ)。 */
    private static void magicCircle(Ctx c) {
        float r = Mth.clamp(c.size, 1.5F, 12F);
        int dur = Mth.clamp(Math.round(c.yaw), 10, 120);
        int hot = mix(c.color, WHITE, 0.55F), deep = mix(c.color, SOOT, 0.6F);
        float s0 = c.rf(0, 6.28F);
        c.add(ModParticles.FX_VORTEX.get(), c.x, c.y + 0.02, c.z, 0, 0, 0).size(r * 0.9F, r * 1.05F).ease(0.25F).life(dur).alpha(0.55F, 0.1F, 0.9F).spin(-0.03F, s0).color(deep).dim();
        c.add(ModParticles.FX_VORTEX.get(), c.x, c.y + 0.035, c.z, 0, 0, 0).size(r * 0.85F, r).ease(0.25F).life(dur).alpha(0.8F, 0.1F, 0.9F).spin(0.05F, s0 + 1.1F).color(hot).glow();
        // 縁を回る花びらときらめき
        for (int i = 0; i < lod(c, Mth.clamp(Math.round(10 + r * 3), 10, 36)); i++) {
            double a = c.ang();
            c.add(ModParticles.FX_PETAL.get(), c.x + Math.cos(a) * r, c.y + c.r(0.1, 0.6), c.z + Math.sin(a) * r, 0, 0.01, 0)
                    .size(0.15F * c.rf(0.8, 1.4), 0.13F).life(c.ri(20, 36)).delay(c.ri(0, Math.max(1, dur - 20))).alpha(1F, 0.2F, 0.7F).spin(c.rf(-0.2, 0.2), c.rf(0, 6.28))
                    .orbit(c.x, c.z, 0.06, 0).color(c.rand.nextBoolean() ? hot : 0xFFB0D0);
        }
        for (int t = 0; t < dur; t += 15) ring(c, c.x, c.y + 0.05, c.z, r, 10, hot, 0.65F, t);
        motes(c, c.x, c.y + 0.1, c.z, lod(c, Mth.clamp(Math.round(8 + r * 2), 8, 24)), r * 0.9, 0.01, 0.06, hot, 0.1F, Math.min(40, dur));
    }

    /** 亡霊の兜割り(yaw = 向き、size = 半径): 振り下ろす巨大な剣筋・前へ走る割れ目・鬼火。 */
    private static void ghostCleave(Ctx c) {
        float r = Mth.clamp(c.size, 1.5F, 10F);
        int pale = mix(c.color, WHITE, 0.6F), deep = mix(c.color, SOOT, 0.6F);
        double fx = -Math.sin(Math.toRadians(c.yaw)), fz = Math.cos(Math.toRadians(c.yaw));
        // 縦の剣筋(画面を向く大きな筋 3 本。白 → 色 → 薄い残り)
        for (int k = 0; k < 3; k++) {
            Particle sl = c.mc.particleEngine.createParticle(ModParticles.HIT_SLASH.get(), c.x, c.y + 1.5 + r * 0.3, c.z, Math.min(10F, 2F + r * (1.0F - 0.15F * k)), (float) (Math.PI / 2) + c.rf(-0.15F, 0.15F), 0);
            int col = k == 0 ? WHITE : k == 1 ? pale : c.color;
            if (sl != null) sl.setColor((col >> 16 & 0xFF) / 255F, (col >> 8 & 0xFF) / 255F, (col & 0xFF) / 255F);
        }
        beam(c, c.x, c.y, c.z, 4F + r * 1.2F, 0.35F + r * 0.06F, 0.03F, 7, pale, 0.9F, 0);
        // 前と後ろへ走る割れ目
        for (int s = -2; s <= 6; s++) {
            double bx = c.x + fx * s * r * 0.35, bz = c.z + fz * s * r * 0.35;
            c.add(ModParticles.FX_CRACK.get(), bx, c.y + 0.02, bz, 0, 0, 0).size(0.5F, 1.0F + r * 0.12F).ease(0.3F).life(60).delay(Math.abs(s)).alpha(0.8F, 0F, 0.5F).color(SOOT).yaw(c.yaw + c.rf(-20, 20)).dim();
            c.add(ModParticles.FX_MOTE.get(), bx, c.y + 0.1, bz, 0, c.r(0.04, 0.1), 0).size(0.14F, 0.05F).life(c.ri(16, 28)).delay(Math.abs(s) + 2).alpha(1F, 0.1F, 0.6F).color(pale);
        }
        ring(c, c.x, c.y + 0.03, c.z, r * 1.2F, 11, deep, 0.55F, 0).dim();
        ring(c, c.x, c.y + 0.04, c.z, r, 10, pale, 0.9F, 0);
        // 立ちのぼる鬼火
        for (int i = 0; i < lod(c, Mth.clamp(Math.round(8 + r * 2), 8, 24)); i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_FLAME.get(), c.x + Math.cos(a) * d, c.y + 0.1, c.z + Math.sin(a) * d, 0, c.r(0.03, 0.08), 0)
                    .size(0.25F, 0.5F).life(c.ri(14, 24)).delay(c.ri(2, 8)).drag(0.95F).alpha(0.85F, 0.1F, 0.5F).color(c.rand.nextBoolean() ? pale : c.color);
        }
        double d = dist(c);
        if (d < r + 12) ScreenFx.flash(pale, 0.2F * (float) Math.max(0.35, 1.0 - d / (r + 12)), 6);
        shake(c, 1.1F + r * 0.1F, 9);
    }

    /** 剣の雨(size = 半径、yaw = 着くまでの tick): 光の剣が落ちて突き刺さり、少し残って消える。 */
    private static void swordRain(Ctx c) {
        float r = Mth.clamp(c.size, 1F, 6F);
        int t = Mth.clamp(Math.round(c.yaw), 4, 80);
        int pale = mix(c.color, WHITE, 0.6F);
        int n = 1 + Math.round(r * 0.6F);
        for (int k = 0; k < n; k++) {
            double ox = k == 0 ? 0 : c.r(-r * 0.6, r * 0.6), oz = k == 0 ? 0 : c.r(-r * 0.6, r * 0.6);
            float h = k == 0 ? 2.6F + r * 0.3F : 1.6F + r * 0.15F;
            int at = t + (k == 0 ? 0 : c.ri(-1, 1));
            // 落ちてくる光の筋(着く 4 tick 前から)
            beam(c, c.x + ox, c.y + 0.5, c.z + oz, 10F, 0.12F, 0.02F, 4, pale, 0.8F, Math.max(0, at - 4));
            // 刺さった剣(光る細い刃。少し傾く)
            c.add(ModParticles.FX_SPIKE.get(), c.x + ox, c.y, c.z + oz, 0, 0, 0).spike(h, 0.16F).lean(c.rf(-0.12F, 0.12F), c.rf(-0.12F, 0.12F))
                    .life(24).delay(Math.max(0, at)).alpha(1F, 0F, 0.8F).color(pale).glow();
            glints(c, c.x + ox, c.y + h, c.z + oz, 1, 0.1, WHITE, 0.35F);
        }
        ring(c, c.x, c.y + 0.04, c.z, r, 9, pale, 0.8F, t);
        c.add(ModParticles.FX_CRACK.get(), c.x, c.y + 0.02, c.z, 0, 0, 0).size(r * 0.4F, r * 0.8F).ease(0.3F).life(50).delay(t).alpha(0.7F, 0F, 0.5F).color(SOOT).yaw(c.rf(0, 360)).dim();
    }

    /** 地割れの着地(size = 半径): 地面の板が外へめくれ上がり、土煙の壁が走り、割れ目が光る。 */
    private static void groundRupture(Ctx c) {
        float r = Mth.clamp(c.size, 1.5F, 12F);
        int hot = mix(c.color, WHITE, 0.4F);
        // めくれ上がる地面の板(大きく少ない)
        int n = lod(c, Mth.clamp(Math.round(6 + r * 1.5F), 6, 22));
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n + c.r(-0.2, 0.2), d = r * c.r(0.35, 0.8), v = c.r(0.08, 0.18);
            c.add(ModParticles.FX_CHUNK.get(), c.x + Math.cos(a) * d, c.y + 0.2, c.z + Math.sin(a) * d, Math.cos(a) * v, c.r(0.35, 0.6), Math.sin(a) * v)
                    .size(0.35F + r * 0.06F, 0.3F).life(c.ri(18, 26)).grav(1.4F).drag(0.98F).alpha(1F, 0F, 0.8F).spin(c.rf(-0.3, 0.3), c.rf(0, 6.28)).dim().color(mix(EARTH, ROCK, c.rf(0, 1)));
        }
        // 走る土煙の壁(輪の形に低く外へ)
        for (int i = 0; i < lod(c, Mth.clamp(Math.round(16 + r * 4), 16, 50)); i++) {
            double a = c.ang(), v = 0.15 + r * 0.02;
            c.add(ModParticles.FX_PUFF.get(), c.x + Math.cos(a) * r * 0.4, c.y + 0.3, c.z + Math.sin(a) * r * 0.4, Math.cos(a) * v, c.r(0.02, 0.06), Math.sin(a) * v)
                    .size(0.6F, 1.4F + r * 0.1F).ease(0.6F).life(c.ri(18, 28)).drag(0.88F).alpha(0.6F, 0.1F, 0.4F).spin(c.rf(-0.03, 0.03), c.rf(0, 6.28)).dim().color(mix(DUST, c.color, 0.15F));
        }
        // 光る割れ目(放射に)と、残る大きな割れ
        for (int i = 0; i < 6; i++) {
            double a = c.ang(), d = r * c.r(0.3, 0.7);
            c.add(ModParticles.FX_CRACK.get(), c.x + Math.cos(a) * d, c.y + 0.02, c.z + Math.sin(a) * d, 0, 0, 0).size(0.5F, 1.2F + r * 0.1F).ease(0.3F).life(50).alpha(0.9F, 0F, 0.5F)
                    .color(hot).yaw((float) Math.toDegrees(a) + 90).glow();
        }
        crack(c, Math.min(6F, 1.5F + r * 0.6F), 80);
        ring(c, c.x, c.y + 0.03, c.z, r * 1.3F, 12, SOOT, 0.55F, 0).dim();
        shake(c, 1.2F + r * 0.15F, 10);
    }

    /** 流砂(size = 半径、yaw = 続く長さ)。 */
    private static void sandVortex(Ctx c) {
        float r = Mth.clamp(c.size, 1.5F, 10F);
        int dur = Mth.clamp(Math.round(c.yaw), 10, 120);
        int sand = mix(c.color, 0xE0C080, 0.5F), deep = mix(sand, SOOT, 0.6F), pale = mix(sand, WHITE, 0.4F);
        float s0 = c.rf(0, 6.28F);
        c.add(ModParticles.FX_VORTEX.get(), c.x, c.y + 0.02, c.z, 0, 0, 0).size(r * 0.95F, r * 1.08F).ease(0.25F).life(dur).alpha(0.75F, 0.08F, 0.9F).spin(0.06F, s0).color(deep).dim();
        c.add(ModParticles.FX_VORTEX.get(), c.x, c.y + 0.035, c.z, 0, 0, 0).size(r * 0.85F, r).ease(0.25F).life(dur).alpha(0.8F, 0.08F, 0.9F).spin(0.09F, s0 + 1.1F).color(sand);
        c.add(ModParticles.FX_VORTEX.get(), c.x, c.y + 0.05, c.z, 0, 0, 0).size(r * 0.4F, r * 0.55F).ease(0.25F).life(dur).alpha(0.8F, 0.08F, 0.9F).spin(0.14F, s0 + 2.3F).color(SOOT).dim();
        // 内へ流れ込んで沈む砂と小石
        for (int i = 0; i < lod(c, Mth.clamp(Math.round(20 + r * 6), 20, 70)); i++) {
            double a = c.ang(), d = r * c.r(0.6, 1.05);
            boolean stone = c.rand.nextInt(3) == 0;
            c.add(stone ? ModParticles.FX_CHUNK.get() : ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * d, c.y + 0.12, c.z + Math.sin(a) * d, 0, -0.004, 0)
                    .size(stone ? 0.12F : 0.09F, 0.06F).life(c.ri(20, 34)).delay(c.ri(0, Math.max(1, dur - 20))).alpha(1F, 0.1F, 0.8F)
                    .orbit(c.x, c.z, 0.12, -r * 0.03).color(stone ? mix(EARTH, sand, 0.5F) : pale);
        }
        // 縁の砂煙(続く間)
        for (int t = 0; t < dur; t += 8)
            puffs(c, c.x, c.y, c.z, lod(c, 4), r * 0.85, r * 1.05, 0.02, 0.04, mix(DUST, sand, 0.4F), 0.6F, 0.4F);
        for (int t = 0; t < dur; t += 12) ring(c, c.x, c.y + 0.06, c.z, r, 10, pale, 0.5F, t);
    }

    /** 光線(場所 = 出る所、yaw = 向き、size = 長さ)。 */
    private static void lightRay(Ctx c) {
        float len = Mth.clamp(c.size, 2F, 40F);
        double fx = -Math.sin(Math.toRadians(c.yaw)), fz = Math.cos(Math.toRadians(c.yaw));
        int hot = mix(c.color, WHITE, 0.55F);
        for (double s = 0.6; s <= len; s += 0.7) {
            double px = c.x + fx * s, pz = c.z + fz * s;
            int d = (int) (s / 6);   // 1 tick に 6 ブロック先へ伸びる
            c.add(ModParticles.FX_STREAK.get(), px, c.y + 1.0, pz, fx * 0.6, 0, fz * 0.6).size(1.1F, 0.32F).life(6).delay(d).drag(0.7F).alpha(1F, 0F, 0.5F).align(false).color(hot);
            c.add(ModParticles.FX_STREAK.get(), px, c.y + 1.0, pz, fx * 0.4, 0, fz * 0.4).size(1.6F, 0.6F).life(8).delay(d).drag(0.7F).alpha(0.6F, 0F, 0.5F).align(false).color(c.color).glow();
            if (c.rand.nextInt(3) == 0) glints(c, px, c.y + 1.0, pz, 1, 0.4, WHITE, 0.25F);
            if (c.rand.nextInt(2) == 0)
                c.add(ModParticles.FX_CRACK.get(), px, c.y + 0.02, pz, 0, 0, 0).size(0.4F, 0.8F).ease(0.3F).life(36).delay(d).alpha(0.6F, 0F, 0.5F).color(SOOT).yaw(c.yaw + c.rf(-30, 30)).dim();
        }
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, c.y + 1.0, c.z, 2.5F, 0, 0);
        if (flash != null) flash.setColor(1F, 1F, 1F);
        double ex = c.x + fx * len, ez = c.z + fz * len;
        c.add(ModParticles.FX_STARBURST.get(), ex, c.y + 1.0, ez, 0, 0, 0).size(0.8F, 2.2F).ease(0.3F).life(8).delay((int) (len / 6)).alpha(0.9F, 0F, 0.5F).spin(0F, c.rf(0, 1)).color(hot).glow();
    }

    /** 鐘の響き(size = 届く半径)。 */
    private static void bellToll(Ctx c) {
        float r = Mth.clamp(c.size, 2F, 20F);
        int pale = mix(c.color, WHITE, 0.6F), deep = mix(c.color, SOOT, 0.6F);
        double hy = c.y + 1.6;
        // 幻の鐘の閃き(体の上の大きな星形と輪)
        c.add(ModParticles.FX_STARBURST.get(), c.x, hy + 1.2, c.z, 0, 0, 0).size(1.2F, 3.2F).ease(0.3F).life(9).alpha(0.9F, 0F, 0.5F).spin(0F, c.rf(0, 1)).color(pale).glow();
        // 宙と床に重なって広がる音の輪(遅れて 4 重。暗い輪を挟む)
        for (int k = 0; k < 4; k++) {
            float rr = r * (0.45F + 0.2F * k);
            halo(c, c.x, hy, c.z, rr * 1.6F, 12, k % 2 == 1 ? deep : pale, k % 2 == 1 ? 0.45F : 0.8F, k * 3);
            ring(c, c.x, c.y + 0.04, c.z, rr * 1.15F, 12, k % 2 == 1 ? deep : WHITE, k % 2 == 1 ? 0.45F : 0.7F, k * 3).dim();
        }
        // ふるえる粒(輪に乗って外へ)
        for (int i = 0; i < lod(c, Mth.clamp(Math.round(16 + r * 2), 16, 50)); i++) {
            double a = c.ang(), v = 0.25 + r * 0.03;
            c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * 1.2, c.y + c.r(0.4, 2.6), c.z + Math.sin(a) * 1.2, Math.cos(a) * v, c.r(-0.01, 0.02), Math.sin(a) * v)
                    .size(0.12F, 0.05F).life(c.ri(12, 20)).delay(c.ri(0, 9)).drag(0.9F).alpha(1F, 0.1F, 0.6F).color(c.rand.nextBoolean() ? pale : c.color);
        }
        double d = dist(c);
        if (d < r + 6) {
            ScreenFx.flash(pale, 0.14F, 4);
            shake(c, 0.9F, 14);
        }
    }

    /** 魂の火柱(size = 半径)。 */
    private static void soulPillar(Ctx c) {
        float r = Mth.clamp(c.size, 0.8F, 8F);
        int pale = mix(c.color, WHITE, 0.6F), deep = mix(c.color, SOOT, 0.65F);
        float h = 3F + r * 1.3F;
        beam(c, c.x, c.y, c.z, h * 1.4F, Math.min(1.4F, 0.3F + r * 0.18F), 0.05F, 12, pale, 0.75F, 0);
        // 炎の柱(下ほど太い。揺らぎは寿命の違いで)
        for (int i = 0; i < lod(c, Mth.clamp(Math.round(14 + r * 6), 14, 50)); i++) {
            double a = c.ang(), d = r * 0.45 * Math.sqrt(c.rand.nextDouble()), up = c.r(0.12, 0.3);
            c.add(ModParticles.FX_FLAME.get(), c.x + Math.cos(a) * d, c.y + c.r(0, 0.6), c.z + Math.sin(a) * d, 0, up, 0)
                    .size(0.35F + r * 0.06F, 0.7F + r * 0.1F).life(c.ri(10, 18)).delay(c.ri(0, 8)).drag(0.96F).alpha(0.9F, 0.05F, 0.5F).color(c.rand.nextInt(3) == 0 ? pale : c.color);
        }
        // 螺旋に昇る迷い火と、残る鬼火
        for (int i = 0; i < lod(c, Mth.clamp(Math.round(8 + r * 3), 8, 24)); i++) {
            double a = c.ang(), d = r * c.r(0.5, 1.0);
            c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * d, c.y + 0.2, c.z + Math.sin(a) * d, 0, c.r(0.1, 0.2), 0)
                    .size(0.16F * c.rf(0.8, 1.4), 0.06F).life(c.ri(18, 30)).delay(c.ri(0, 6)).drag(0.97F).alpha(1F, 0.1F, 0.6F).orbit(c.x, c.z, 0.18, -0.01).color(pale);
        }
        ring(c, c.x, c.y + 0.03, c.z, r * 1.2F, 11, deep, 0.5F, 0).dim();
        ring(c, c.x, c.y + 0.04, c.z, r, 10, pale, 0.85F, 0);
        motes(c, c.x, c.y + 0.2, c.z, lod(c, Mth.clamp(Math.round(4 + r), 4, 12)), r * 0.8, 0.01, 0.04, c.color, 0.14F, 40);
        shake(c, 0.4F + r * 0.12F, 6);
    }

    // ---- 氷(2026-11-25。レイドのボスの技。下調べと考え方は tools/gen_mob_fx.py の「氷」の頭)
    // 決めた事: 形のある絵(結晶・破片・霜)が主役で、光を足す粒は添え物。どの演出にも藍の暗い色を敷く(白い雪の床でも読める)。
    // 数・長さ・角度は揃えない(大きい物は少なく、小さい物を多く)。動いた後に止まる間を作る(結晶は弾み出て、静止してから砕ける)。
    // 色は白と水色を主に、薄紫と暖かい白を 1〜2 割(氷が空と灯りを映す)。予兆 → 頂点 → 余韻で、余韻は細氷だけを長く残す。

    public static final int ICE_DEEP = 0x16205A, ICE_SHADE = 0x2C5CA8, ICE_LILAC = 0xC8B8FF, ICE_WARM = 0xFFF1D6;
    /** 画面の演出(閃光・暗がり・霜)が届く距離。 */
    public static final double SCREEN_RANGE = 48.0;

    private static double dist(Ctx c) {
        return c.mc.player == null ? 1.0E9 : Math.sqrt(c.mc.player.distanceToSqr(c.x, c.y, c.z));
    }

    /** 細氷・きらめきの色。 */
    private static int iceTint(Ctx c) {
        int k = c.rand.nextInt(10);
        return k < 5 ? WHITE : k < 8 ? mix(c.color, WHITE, 0.5F) : k == 8 ? ICE_LILAC : ICE_WARM;
    }

    /** 結晶 1 本: 弾み出て hold の間は静止し、ふっと消える(砕ける破片は呼ぶ側が同じ時刻に出す)。先に小さなきらめき。 */
    private static void crystal(Ctx c, double x, double y, double z, float h, float leanX, float leanZ, int hold, int delay) {
        int life = 4 + Math.max(2, hold);
        c.add(ModParticles.FX_CRYSTAL.get(), x, y, z, 0, 0, 0).spike(h, h * 0.25F).rise(3.2F / life, 2F, 0.22F).lean(leanX, leanZ)
                .life(life).delay(delay).alpha(1F, 0F, 0.97F).color(mix(WHITE, c.color, c.rf(0.0, 0.15)));
        c.add(ModParticles.FX_GLINT.get(), x + leanX * h, y + h * 0.95, z + leanZ * h, 0, 0, 0)
                .size(0.22F + h * 0.06F, 0.3F).life(7).delay(delay + 3).alpha(1F, 0F, 0.6F).color(WHITE).glow();
    }

    /** 破片(外へ・上へ。地面で跳ねる)。 */
    private static void shards(Ctx c, double x, double y, double z, int n, double out, double up, float size, int delay) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), v = out * c.r(0.4, 1.3);
            c.add(ModParticles.FX_SHARD.get(), x + c.r(-0.2, 0.2), y + c.r(-0.3, 0.3), z + c.r(-0.2, 0.2), Math.cos(a) * v, up * c.r(0.2, 1.4), Math.sin(a) * v)
                    .size(size * c.rf(0.6, 1.5), size * 0.9F).life(c.ri(16, 30)).delay(delay).grav(1.25F).drag(0.98F).alpha(1F, 0F, 0.8F)
                    .spin(c.rf(-0.45, 0.45), c.rf(0, 6.28)).solid(false);
        }
    }

    /** 結晶の房: 真ん中が一番高く、外ほど低く・外へ傾く。shatter = 静止の後に砕ける。 */
    private static void cluster(Ctx c, double x, double y, double z, float r, int n, float hMax, int hold, int delay0, boolean shatter) {
        for (int i = 0; i < n; i++) {
            double k = i == 0 ? 0 : 0.25 + 0.75 * Math.sqrt(c.rand.nextDouble());
            double a = c.ang(), d = r * 0.8 * k;
            float h = i == 0 ? hMax : (float) (hMax * (0.22 + 0.62 * (1 - k) * c.r(0.6, 1.2)));
            float lean = (float) (k * c.r(0.08, 0.3));
            int delay = delay0 + (int) (k * 3) + (i == 0 ? 0 : c.ri(0, 1)), hd = hold + c.ri(-2, 2);
            double px = x + Math.cos(a) * d, pz = z + Math.sin(a) * d;
            crystal(c, px, y, pz, h, (float) Math.cos(a) * lean, (float) Math.sin(a) * lean, hd, delay);
            if (shatter) shards(c, px, y + h * 0.45, pz, 3 + (int) (h * 1.4F), 0.12 + h * 0.025, 0.26, 0.18F + h * 0.05F, delay + 4 + Math.max(2, hd));
        }
        if (shatter) {
            // 砕ける瞬間: 白い輪と光条、冷気がふっと広がる(本体の閃きより小さく)
            int at = delay0 + 4 + hold;
            halo(c, x, y + hMax * 0.4, z, 1.2F + hMax * 0.45F, 8, WHITE, 0.9F, at);
            halo(c, x, y + hMax * 0.4, z, 1.5F + hMax * 0.55F, 10, ICE_DEEP, 0.4F, at + 1);
            for (int i = 0; i < 6; i++) {
                double a = c.ang(), v = 0.25 + hMax * 0.03;
                c.add(ModParticles.FX_STREAK.get(), x, y + hMax * 0.4, z, Math.cos(a) * v, c.r(0.0, 0.2), Math.sin(a) * v)
                        .size(0.4F, 0.15F).life(7).delay(at).drag(0.86F).alpha(1F, 0F, 0.5F).align(false).color(WHITE);
            }
            mist(c, x, y, z, 6, 0, r * 0.5, 0.06, 0.6F + r * 0.1F, 16, at);
        }
    }

    /** 地面の霜: 藍の影を敷いて、その上に白い霜。rate = 伸びる速さ(FxParticle.anim)。 */
    private static void frostDecal(Ctx c, double x, double y, double z, float radius, int life, int delay, float rate) {
        float yaw = c.rf(0, 360);
        c.add(ModParticles.FX_FROST.get(), x, y, z, 0, 0, 0).size(radius * 1.07F, radius * 1.07F).life(life).delay(delay).anim(rate).alpha(0.5F, 0.05F, 0.6F).color(ICE_SHADE).yaw(yaw).dim();
        c.add(ModParticles.FX_FROST.get(), x, y + 0.012, z, 0, 0, 0).size(radius, radius).life(life).delay(delay).anim(rate).alpha(0.8F, 0.03F, 0.6F).color(mix(c.color, WHITE, 0.55F)).yaw(yaw);
    }

    /** 地面を這う冷気(白い靄に、4 つに 1 つ暗い青を混ぜる)。out が負なら内へ。 */
    private static void mist(Ctx c, double x, double y, double z, int n, double from, double to, double out, float size, int life, int delay) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = c.r(from, to), v = out * c.r(0.4, 1.1);
            boolean dark = c.rand.nextInt(4) == 0;
            FxParticle p = c.add(ModParticles.FX_PUFF.get(), x + Math.cos(a) * d, y + c.r(0.05, 0.5), z + Math.sin(a) * d, Math.cos(a) * v, c.r(0.0, 0.012), Math.sin(a) * v)
                    .size(size * c.rf(0.5, 0.8), size * c.rf(1.3, 1.9)).ease(0.55F).life(life + c.ri(0, life / 2)).delay(delay + c.ri(0, 3)).drag(0.92F)
                    .alpha(dark ? 0.3F : 0.42F, 0.15F, 0.35F).spin(c.rf(-0.03, 0.03), c.rf(0, 6.28)).color(dark ? ICE_SHADE : mix(c.color, WHITE, 0.75F));
            if (dark) p.dim();
        }
    }

    /** 細氷(ゆっくり降って長く残る。余韻)。ところどころ瞬く。 */
    private static void diamondDust(Ctx c, double x, double y, double z, int n, double r, double h, int life, int delay) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_SNOW.get(), x + Math.cos(a) * d, y + c.r(0.3, h), z + Math.sin(a) * d, c.r(-0.01, 0.01), -c.r(0.008, 0.03), c.r(-0.01, 0.01))
                    .size(c.rf(0.04, 0.1), 0.03F).life(life + c.ri(0, life)).delay(delay + c.ri(0, 10)).alpha(0.95F, 0.15F, 0.55F)
                    .spin(c.rf(-0.08, 0.08), c.rf(0, 6.28)).color(iceTint(c));
        }
        for (int i = 0; i < n / 6; i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_GLINT.get(), x + Math.cos(a) * d, y + c.r(0.3, h), z + Math.sin(a) * d, 0, -0.01, 0)
                    .size(c.rf(0.1, 0.2), 0.12F).life(c.ri(5, 8)).delay(delay + c.ri(0, life)).alpha(1F, 0F, 0.6F).color(iceTint(c)).glow();
        }
    }

    /** 地面を走る冷気の波(霜の牙のある鋭い輪。藍の影を先に敷く)。radius まで life で広がる。 */
    private static void wave(Ctx c, double x, double y, double z, float radius, int life, int color, float alpha, int delay) {
        float s = radius / 0.9F, yaw = c.rf(0, 360);
        c.add(ModParticles.FX_WAVE.get(), x, y, z, 0, 0, 0).size(s * 1.03F, s * 1.03F).life(life + 2).delay(delay).alpha(alpha * 0.6F, 0F, 0.6F).color(ICE_DEEP).yaw(yaw).dim();
        c.add(ModParticles.FX_WAVE.get(), x, y + 0.012, z, 0, 0, 0).size(s, s).life(life).delay(delay).alpha(alpha, 0F, 0.6F).color(color).yaw(yaw);
    }

    /** 氷の物の周りに漂う物(client/fx/IcePropFx から毎 tick)。star = 星(細氷が降り、脈の輪)、違えば檻(きらめき)。 */
    public static void ambientIce(double x, double y, double z, boolean star, int tick, boolean warning) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Ctx c = new Ctx(mc, mc.level, mc.level.random, x, y, z, 0F, 1F, 0x8CE6FF);
        if (star) {
            if (tick % 2 == 0) diamondDust(c, x, y - 1.6, z, 1, 2.2, 3.4, 26, 0);
            if (tick % (warning ? 6 : 20) == 0) {
                halo(c, x, y, z, warning ? 3.4F : 2.8F, 10, warning ? WHITE : mix(c.color, WHITE, 0.5F), 0.75F, 0);
                glints(c, x, y, z, 2, 1.6, WHITE, 0.4F);
            }
        } else if (tick % (warning ? 3 : 7) == 0) glints(c, x, y + 1.3, z, 1, 1.0, iceTint(c), 0.3F);
    }

    /** 氷の物が欠けた(柱・棘が 1 つ落ちた): その辺りから欠片。 */
    public static void chipIce(double x, double y, double z, float spread) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Ctx c = new Ctx(mc, mc.level, mc.level.random, x, y, z, 0F, 1F, 0x8CE6FF);
        double a = c.ang();
        shards3d(c, x + Math.cos(a) * spread, y + c.r(-0.3, 0.6), z + Math.sin(a) * spread, 9, 0.22, 0.16F, 0);
        halo(c, x, y, z, 1.4F, 7, WHITE, 0.8F, 0);
    }

    /** 画面を向く細い輪。 */
    private static FxParticle halo(Ctx c, double x, double y, double z, float size, int life, int color, float alpha, int delay) {
        return c.add(ModParticles.FX_HALO.get(), x, y, z, 0, 0, 0).size(size, size).life(life).delay(delay).alpha(alpha, 0F, 0.6F).color(color);
    }

    /** 光柱(下が (x, y, z)。half0 → half1 に細る)。 */
    private static void beam(Ctx c, double x, double y, double z, float height, float half0, float half1, int life, int color, float alpha, int delay) {
        c.add(ModParticles.FX_BEAM.get(), x, y, z, 0, 0, 0).spike(height, 1F).size(half0, half1).life(life).delay(delay).alpha(alpha, 0.15F, 0.6F).color(color).glow();
    }

    /** 四方八方へ散る破片(空中で砕けた物)。初めの数個は大きく遅い。 */
    private static void shards3d(Ctx c, double x, double y, double z, int n, double speed, float size, int delay) {
        for (int i = 0; i < n; i++) {
            boolean big = i < Math.max(2, n / 8);
            double a = c.ang(), el = Math.asin(c.r(-0.6, 1.0)), v = speed * (big ? c.r(0.3, 0.6) : c.r(0.5, 1.4));
            c.add(ModParticles.FX_SHARD.get(), x, y, z, Math.cos(a) * Math.cos(el) * v, Math.sin(el) * v + 0.05, Math.sin(a) * Math.cos(el) * v)
                    .size(size * (big ? c.rf(1.6, 2.4) : c.rf(0.5, 1.1)), size * (big ? 1.4F : 0.6F)).life(big ? c.ri(28, 40) : c.ri(14, 26)).delay(delay)
                    .grav(big ? 0.9F : 1.3F).drag(0.975F).alpha(1F, 0F, 0.8F).spin(c.rf(-0.4, 0.4) * (big ? 0.5F : 1F), c.rf(0, 6.28)).solid(false);
        }
    }

    private static void iceGather(Ctx c) {
        int ticks = Math.max(10, Math.round(c.yaw));
        float r = c.size;
        double cy = c.y + r * 0.5;
        // 細氷が同じ向きに渦を巻いて集まる(終わりへ向けて数が増える)
        for (int w = 0; w * 3 < ticks - 4; w++) {
            int count = w * 3 > ticks * 0.5 ? 4 : 2;
            for (int j = 0; j < count; j++) {
                double a = c.ang(), d = r * c.r(1.4, 2.4);
                int life = c.ri(12, 18);
                c.add(c.rand.nextInt(3) == 0 ? ModParticles.FX_MOTE.get() : ModParticles.FX_SNOW.get(), c.x + Math.cos(a) * d, cy + c.r(-r * 0.5, r * 0.6), c.z + Math.sin(a) * d, 0, c.r(-0.01, 0.03), 0)
                        .size(c.rf(0.06, 0.14), 0.03F).life(life).delay(w * 3 + c.ri(0, 2)).alpha(1F, 0.2F, 0.85F).orbit(c.x, c.z, 0.17, -d / life * 0.92)
                        .spin(c.rf(-0.1, 0.1), c.rf(0, 6.28)).color(iceTint(c));
            }
        }
        // 足元へ霜が這い寄り、冷気が低く流れ込む
        frostDecal(c, c.x, c.y, c.z, r * 1.5F, ticks + 16, 0, 1.15F);
        for (int w = 0; w * 5 < ticks; w++) mist(c, c.x, c.y, c.z, 3, r * 1.6, r * 2.4, -(0.05 + r * 0.012), 0.6F + r * 0.08F, 14, w * 5);
        // 体の周りのきらめき(終わりに寄せる)。最後の 3 tick は何も出さない(放つ前の間)
        int gl = Mth.clamp(Math.round(6 + ticks * 0.3F), 6, 26);
        for (int i = 0; i < gl; i++) {
            double k = c.rand.nextDouble();
            c.add(ModParticles.FX_GLINT.get(), c.x + c.r(-r, r) * 0.6, cy + c.r(-r, r) * 0.5, c.z + c.r(-r, r) * 0.6, 0, 0, 0)
                    .size(c.rf(0.18, 0.4), 0.2F).life(c.ri(5, 8)).delay((int) ((ticks - 4) * (1 - k * k))).alpha(1F, 0F, 0.6F).color(iceTint(c)).glow();
        }
        double d = dist(c);
        if (d < SCREEN_RANGE) ScreenFx.dim(0.6F * (float) (1.0 - d / SCREEN_RANGE * 0.5), ticks);
    }

    private static void iceErupt(Ctx c) {
        float r = c.size;
        // 霜の閃きが地面を走る → 結晶が弾み出る → 静止 → 砕けて細氷が残る
        wave(c, c.x, c.y, c.z, r * 1.5F, 8, WHITE, 0.95F, 0);
        frostDecal(c, c.x, c.y, c.z, r * 1.3F, 46, 0, 3F);
        beam(c, c.x, c.y, c.z, 3F + r * 1.6F, r * 0.55F, 0.05F, 6, WHITE, 0.75F, 0);      // 突き上げの閃き(一瞬)
        cluster(c, c.x, c.y, c.z, r, Mth.clamp(Math.round(6 + r * 3.2F), 7, 20), Math.min(7.5F, 2.0F + r * 1.1F), 16, 0, true);
        streaks(c, c.x, c.y + 0.3, c.z, Mth.clamp(Math.round(4 + r * 2), 4, 12), 0.3 + r * 0.03, 0.9, WHITE, 0.35F);
        mist(c, c.x, c.y, c.z, Mth.clamp(Math.round(5 + r * 3), 5, 18), 0, r * 0.6, 0.07 + r * 0.01, 0.55F + r * 0.08F, 14, 0);
        diamondDust(c, c.x, c.y, c.z, Mth.clamp(Math.round(6 + r * 4), 6, 30), r * 1.1, 2 + r * 0.6, 30, 18);
        shake(c, 0.5F + r * 0.2F, 5);
    }

    private static void iceShatter(Ctx c) {
        float s = c.size;
        if (s < 0.6F) {
            // 叩いた手応え: 小さな輪と欠片だけ(揺らさない・すぐ消える)
            halo(c, c.x, c.y, c.z, 0.9F, 6, WHITE, 0.9F, 0);
            shards3d(c, c.x, c.y, c.z, 7, 0.22, 0.1F, 0);
            glints(c, c.x, c.y, c.z, 2, 0.5, WHITE, 0.3F);
            return;
        }
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, c.y, c.z, Math.min(8F, s * 1.6F), 0, 0);
        if (flash != null) flash.setColor(1F, 1F, 1F);
        halo(c, c.x, c.y, c.z, s * 1.8F, 9, WHITE, 1F, 0);
        halo(c, c.x, c.y, c.z, s * 2.3F, 12, ICE_DEEP, 0.45F, 1);
        halo(c, c.x, c.y, c.z, s * 1.2F, 8, c.color, 0.8F, 3);
        shards3d(c, c.x, c.y, c.z, Mth.clamp(Math.round(14 + s * 10), 14, 60), 0.2 + s * 0.06, 0.13F + s * 0.05F, 0);
        streaks(c, c.x, c.y, c.z, 10, 0.5, 0.2, WHITE, 0.5F);
        mist(c, c.x, c.y - 0.3, c.z, 10, 0, s * 0.5, 0.12, 0.8F, 16, 0);
        diamondDust(c, c.x, c.y - s, c.z, Mth.clamp(Math.round(20 + s * 14), 20, 80), s * 2.5, s * 2.5 + 1, 50, 2);
        shake(c, 1.0F + s * 0.4F, 8);
        if (dist(c) < 14) ScreenFx.flash(c.color, 0.14F, 5);
    }

    private static void frostBreath(Ctx c) {
        float len = c.size;
        double yaw = Math.toRadians(c.yaw), fx = -Math.sin(yaw), fz = Math.cos(yaw), sx = fz, sz = -fx;
        double oy = c.y + 2.2;
        // 走る冷気の帯(口から先へ太る)。白に暗い青を混ぜる
        // 芯は水色、縁に暗い青、ところどころ白(白い雪の上でも帯が読める)
        for (int i = 0; i < 16; i++) {
            double v = len / c.r(9, 13), side = c.r(-0.09, 0.09);
            int kind = c.rand.nextInt(6);
            FxParticle p = c.add(ModParticles.FX_PUFF.get(), c.x, oy + c.r(-0.25, 0.25), c.z, (fx + sx * side) * v, c.r(-0.05, 0.0), (fz + sz * side) * v)
                    .size(0.9F, 2.0F + len * 0.05F).ease(0.6F).life(c.ri(11, 15)).drag(0.95F).alpha(kind < 2 ? 0.6F : 0.85F, 0.05F, 0.5F)
                    .spin(c.rf(-0.05, 0.05), c.rf(0, 6.28)).color(kind < 2 ? ICE_SHADE : kind < 5 ? mix(c.color, WHITE, 0.25F) : WHITE);
            if (kind < 2) p.dim();
        }
        for (int i = 0; i < 8; i++) {
            double v = len / c.r(6, 8), side = c.r(-0.07, 0.07);
            c.add(ModParticles.FX_STREAK.get(), c.x, oy + c.r(-0.4, 0.4), c.z, (fx + sx * side) * v, c.r(-0.04, 0.02), (fz + sz * side) * v)
                    .size(c.rf(1.4, 2.6), 0.6F).life(c.ri(7, 9)).drag(0.96F).alpha(0.95F, 0F, 0.5F).align(false).color(i % 3 == 0 ? ICE_SHADE : i % 3 == 1 ? c.color : WHITE);
        }
        for (int i = 0; i < 8; i++) {
            double v = len / c.r(7, 10), side = c.r(-0.12, 0.12);
            c.add(ModParticles.FX_SHARD.get(), c.x, oy + c.r(-0.3, 0.3), c.z, (fx + sx * side) * v, c.r(-0.02, 0.08), (fz + sz * side) * v)
                    .size(c.rf(0.3, 0.65), 0.3F).life(c.ri(9, 13)).grav(0.35F).drag(0.97F).alpha(1F, 0F, 0.75F).spin(c.rf(-0.5, 0.5), c.rf(0, 6.28));
        }
        // 息の通った地面に霜が残る(毎回 1〜2 か所)
        for (int i = 0; i < 2; i++) {
            double d = len * c.r(0.2, 0.95), side = c.r(-1.2, 1.2);
            frostDecal(c, c.x + fx * d + sx * side, c.y, c.z + fz * d + sz * side, c.rf(1.2, 2.4), 50, (int) (d / len * 8), 3F);
        }
        diamondDust(c, c.x + fx * len * 0.6, c.y, c.z + fz * len * 0.6, 6, len * 0.35, 2.5, 24, 6);
    }

    private static void frostNova(Ctx c) {
        float r = c.size;
        int run = Math.round(8 + r * 0.5F);      // 波が縁に着くまで(tick)
        wave(c, c.x, c.y, c.z, r, run + 2, WHITE, 1F, 0);
        wave(c, c.x, c.y, c.z, r * 0.82F, run + 3, mix(c.color, WHITE, 0.3F), 0.8F, 3);
        // 波の後ろに霜が咲いていく
        int decals = Mth.clamp(Math.round(r * 1.2F), 6, 26);
        for (int i = 0; i < decals; i++) {
            double k = Math.sqrt((i + c.rand.nextDouble()) / decals), a = c.ang();
            frostDecal(c, c.x + Math.cos(a) * r * 0.92 * k, c.y, c.z + Math.sin(a) * r * 0.92 * k, c.rf(1.4, 3.0), 60, (int) (k * run), 3F);
        }
        // 冷気の壁が外へ流れる
        int m = Mth.clamp(Math.round(12 + r * 2), 12, 44);
        for (int i = 0; i < m; i++) {
            double a = c.ang();
            mist(c, c.x + Math.cos(a) * r * 0.15, c.y, c.z + Math.sin(a) * r * 0.15, 1, 0, 0.5, 0, 0.9F + r * 0.03F, 12, 0);
        }
        mist(c, c.x, c.y, c.z, m, r * 0.1, r * 0.4, r / (run * 1.1), 0.8F + r * 0.04F, run + 4, 0);
        // 縁に小さな結晶が生えて、静止してから砕ける
        int rim = Mth.clamp(Math.round(r * 1.6F), 8, 40);
        float hs = Mth.clamp(r / 8F, 1F, 2.2F);
        for (int i = 0; i < rim; i++) {
            double a = Math.PI * 2 * (i + c.r(-0.35, 0.35)) / rim, d = r * c.r(0.74, 0.98);
            float h = (c.rf(0.9, 1.7) + (c.rand.nextInt(4) == 0 ? 1.4F : 0F)) * hs;
            double px = c.x + Math.cos(a) * d, pz = c.z + Math.sin(a) * d;
            int delay = (int) (d / r * run);
            crystal(c, px, c.y, pz, h, (float) Math.cos(a) * c.rf(0.1, 0.3), (float) Math.sin(a) * c.rf(0.1, 0.3), 14 + c.ri(0, 6), delay);
            shards(c, px, c.y + h * 0.4, pz, 3, 0.12, 0.24, 0.16F + h * 0.04F, delay + 20);
        }
        diamondDust(c, c.x, c.y, c.z, Mth.clamp(Math.round(10 + r * 3), 10, 60), r, 3.5, 40, run);
        shake(c, 0.8F + r * 0.1F, 7);
        double d = dist(c);
        if (d < SCREEN_RANGE) ScreenFx.release();
        if (d < r) {
            ScreenFx.flash(c.color, 0.16F, 6);
            ScreenFx.frost(0.75F, 50);
        }
    }

    private static void starForm(Ctx c) {
        int ticks = Math.max(20, Math.round(c.yaw));
        float hgt = c.size;
        double sy = c.y + hgt;
        int pale = mix(c.color, WHITE, 0.6F);
        // 地面の雪華(藍の影の上に白)が芯から描かれていく
        float yaw = c.rf(0, 60);
        c.add(ModParticles.FX_FLAKE.get(), c.x, c.y, c.z, 0, 0, 0).size(5.3F, 5.3F).life(ticks + 24).anim(1.7F).alpha(0.55F, 0.05F, 0.75F).color(ICE_DEEP).yaw(yaw).dim();
        c.add(ModParticles.FX_FLAKE.get(), c.x, c.y + 0.012, c.z, 0, 0, 0).size(5F, 5F).life(ticks + 24).anim(1.7F).alpha(1F, 0.05F, 0.75F).color(pale).yaw(yaw);
        // 空から降りる光柱(細っていく)と、白い芯
        beam(c, c.x, c.y, c.z, 48F, 1.1F, 0.14F, ticks, pale, 0.55F, 0);
        beam(c, c.x, c.y, c.z, 48F, 0.3F, 0.05F, ticks, WHITE, 0.8F, 2);
        // 細氷が渦を巻いて星の所へ昇る
        for (int w = 0; w * 2 < ticks - 6; w++) {
            double a = c.ang(), d = c.r(2.5, 6.0), y0 = c.y + c.r(0.2, hgt * 0.6);
            int life = c.ri(14, 22);
            c.add(ModParticles.FX_SNOW.get(), c.x + Math.cos(a) * d, y0, c.z + Math.sin(a) * d, 0, (sy - y0) / life, 0)
                    .size(c.rf(0.07, 0.15), 0.04F).life(life).delay(w * 2).alpha(1F, 0.2F, 0.85F).orbit(c.x, c.z, 0.2, -d / life * 0.95).spin(c.rf(-0.1, 0.1), c.rf(0, 6.28)).color(iceTint(c));
        }
        // 星の所の脈(だんだん大きく、最後の前に藍の輪で締める)
        float[] at = {0.3F, 0.55F, 0.76F, 0.93F}, sz = {1.2F, 1.8F, 2.5F, 3.6F};
        for (int i = 0; i < at.length; i++) halo(c, c.x, sy, c.z, sz[i], 9, i == 3 ? WHITE : pale, 0.7F + 0.1F * i, Math.round(ticks * at[i]));
        halo(c, c.x, sy, c.z, 4.2F, 12, ICE_DEEP, 0.6F, Math.round(ticks * 0.9F));
        for (int i = 0; i < 8; i++)
            c.add(ModParticles.FX_GLINT.get(), c.x + c.r(-1.6, 1.6), sy + c.r(-1.6, 1.6), c.z + c.r(-1.6, 1.6), 0, 0, 0)
                    .size(c.rf(0.3, 0.6), 0.3F).life(c.ri(6, 9)).delay(ticks - c.ri(0, 4)).alpha(1F, 0F, 0.6F).color(iceTint(c)).glow();
        mist(c, c.x, c.y, c.z, 14, 1.0, 5.0, 0.02, 1.0F, ticks / 2, 0);
        double d = dist(c);
        if (d < SCREEN_RANGE) ScreenFx.dim(0.65F, ticks);
    }

    private static void whiteout(Ctx c) {
        float r = c.size;
        int pale = mix(c.color, WHITE, 0.6F);
        // 閃光と光柱 → 輪が何重にも走る → 結晶の波が外へ広がって静止 → 砕けて、細氷が降りしきる
        beam(c, c.x, c.y, c.z, 56F, 3.2F, 0.2F, 14, WHITE, 0.9F, 0);
        beam(c, c.x, c.y, c.z, 56F, 6F, 1.2F, 20, pale, 0.4F, 1);
        halo(c, c.x, c.y + 2.5, c.z, r * 0.5F, 10, WHITE, 1F, 0);
        halo(c, c.x, c.y + 2.5, c.z, r * 0.8F, 16, ICE_DEEP, 0.45F, 2);
        halo(c, c.x, c.y + 2.5, c.z, r * 0.65F, 14, pale, 0.8F, 5);
        int run = 16;
        for (int i = 0; i < 3; i++) wave(c, c.x, c.y, c.z, r * (1F - 0.14F * i), run + 4, i == 0 ? WHITE : pale, 1F - 0.15F * i, i * 3);
        int total = 0;
        for (double d = 3.0; d <= r && total < 120; d += c.r(3.0, 4.2)) {
            int n = Math.max(4, (int) (d * 2 * Math.PI / c.r(3.2, 4.4)));
            double off = c.ang();
            for (int i = 0; i < n && total < 120; i++, total++) {
                double a = off + Math.PI * 2 * (i + c.r(-0.3, 0.3)) / n, dd = d + c.r(-0.8, 0.8);
                float h = c.rf(2.0, 3.6) + (c.rand.nextInt(6) == 0 ? c.rf(1.5, 3.0) : 0F);
                double px = c.x + Math.cos(a) * dd, pz = c.z + Math.sin(a) * dd;
                int delay = (int) (dd / r * run), hold = 36 + c.ri(0, 10);
                crystal(c, px, c.y, pz, h, (float) Math.cos(a) * c.rf(0.05, 0.3), (float) Math.sin(a) * c.rf(0.05, 0.3), hold, delay);
                shards(c, px, c.y + h * 0.5, pz, 3, 0.14, 0.28, 0.2F + h * 0.04F, delay + 4 + hold);
            }
        }
        int decals = Mth.clamp(Math.round(r * 0.9F), 10, 40);
        for (int i = 0; i < decals; i++) {
            double k = Math.sqrt((i + c.rand.nextDouble()) / decals), a = c.ang();
            frostDecal(c, c.x + Math.cos(a) * r * k, c.y, c.z + Math.sin(a) * r * k, c.rf(2.5, 4.5), 110, (int) (k * run), 3F);
        }
        mist(c, c.x, c.y, c.z, 50, r * 0.05, r * 0.5, r / (run * 1.2), 1.4F, 22, 0);
        diamondDust(c, c.x, c.y, c.z, 150, r, 9, 70, 6);
        shake(c, 2.4F, 16);
        double d = dist(c);
        if (d < SCREEN_RANGE) {
            ScreenFx.release();
            ScreenFx.flash(c.color, 0.42F, 14);
        }
        if (d < r) ScreenFx.frost(1F, 120);
    }

    private static void frostTrail(Ctx c) {
        float r = c.size;
        frostDecal(c, c.x, c.y, c.z, r, 44, 0, 3F);
        shards(c, c.x, c.y + 0.3, c.z, 3, 0.1, 0.3, 0.1F, 0);
        mist(c, c.x, c.y, c.z, 3, 0, r * 0.5, 0.04, 0.6F, 12, 0);
        diamondDust(c, c.x, c.y, c.z, 6, r, 2.0, 20, 0);
    }

    private static void frostGust(Ctx c) {
        float r = c.size;
        double yaw = Math.toRadians(c.yaw), fx = -Math.sin(yaw), fz = Math.cos(yaw), sx = fz, sz = -fx;
        int pale = mix(c.color, WHITE, 0.6F);
        // 前へ流れる風の筋と、叩きつける雪
        for (int i = 0; i < Mth.clamp(Math.round(10 + r * 2), 10, 30); i++) {
            double side = c.r(-0.45, 0.45), v = r / c.r(8, 13), w = c.r(-r * 0.3, r * 0.3);
            c.add(ModParticles.FX_STREAK.get(), c.x + sx * w, c.y + c.r(0.3, 3.2), c.z + sz * w, (fx + sx * side) * v, c.r(-0.02, 0.03), (fz + sz * side) * v)
                    .size(c.rf(0.5, 1.0), 0.25F).life(c.ri(8, 13)).delay(c.ri(0, 5)).drag(0.97F).alpha(0.8F, 0.1F, 0.5F).align(false).color(c.rand.nextInt(3) == 0 ? WHITE : pale);
        }
        for (int i = 0; i < Mth.clamp(Math.round(20 + r * 4), 20, 60); i++) {
            double side = c.r(-0.6, 0.6), v = r / c.r(9, 16), w = c.r(-r * 0.35, r * 0.35);
            c.add(ModParticles.FX_SNOW.get(), c.x + sx * w, c.y + c.r(0.2, 3.5), c.z + sz * w, (fx + sx * side) * v, c.r(-0.03, 0.04), (fz + sz * side) * v)
                    .size(c.rf(0.05, 0.12), 0.04F).life(c.ri(12, 22)).delay(c.ri(0, 6)).drag(0.96F).alpha(1F, 0.1F, 0.6F).spin(c.rf(-0.2, 0.2), c.rf(0, 6.28)).color(iceTint(c));
        }
        for (int i = 0; i < 10; i++) {
            double side = c.r(-0.4, 0.4), v = r / c.r(10, 15);
            boolean dark = i % 4 == 0;
            FxParticle p = c.add(ModParticles.FX_PUFF.get(), c.x, c.y + c.r(0.1, 0.6), c.z, (fx + sx * side) * v, 0.005, (fz + sz * side) * v)
                    .size(0.5F, 1.4F + r * 0.06F).ease(0.6F).life(c.ri(12, 18)).drag(0.95F).alpha(dark ? 0.3F : 0.4F, 0.15F, 0.4F).spin(c.rf(-0.04, 0.04), c.rf(0, 6.28))
                    .color(dark ? ICE_SHADE : mix(c.color, WHITE, 0.75F));
            if (dark) p.dim();
        }
        ring(c, c.x, c.y, c.z, r * 0.5F, 8, pale, 0.6F, 0);
        shake(c, 0.4F + r * 0.1F, 6);
    }

    // ---- 炎と溶岩(2026-11-25。火口の竜の技。下調べと考え方は tools/gen_mob_fx.py の「炎と溶岩」の頭。決めた事は氷と同じ)
    // 爆発は 閃光 → 爆炎 → 黒煙 → 収束。火柱は短い寿命の絵を少しずつ時刻をずらして入れ替え、揺らめかせる。割れ目は先に光り、冷えて殻になる。
    // 黒煙と煤(暗い色)を必ず混ぜる。余韻は昇る火の粉だけを長く残す。

    public static final int FIRE_HOT = 0xFFC430, FIRE_MID = 0xFF7014, FIRE_DEEP = 0xB0220E, FIRE_PALE = 0xFFF6C8, SMOKE = 0x2A2422;

    /** 火の粉(昇って漂い、長く残る)。 */
    private static void embers(Ctx c, double x, double y, double z, int n, double r, double up, int life, int delay) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_EMBER.get(), x + Math.cos(a) * d, y + c.r(0.1, 1.2), z + Math.sin(a) * d, c.r(-0.03, 0.03), up * c.r(0.4, 1.3), c.r(-0.03, 0.03))
                    .size(c.rf(0.06, 0.15), 0.03F).life(life + c.ri(0, life)).delay(delay + c.ri(0, 8)).drag(0.96F).grav(-0.02F).alpha(1F, 0.05F, 0.6F)
                    .spin(c.rf(-0.15, 0.15), c.rf(0, 6.28));
        }
    }

    /** 黒煙(昇りながら広がる。暗い色)。 */
    private static void smoke(Ctx c, double x, double y, double z, int n, double r, float size, int life, int delay) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_PUFF.get(), x + Math.cos(a) * d, y + c.r(0.3, 1.5), z + Math.sin(a) * d, Math.cos(a) * 0.02, c.r(0.05, 0.14), Math.sin(a) * 0.02)
                    .size(size * c.rf(0.5, 0.8), size * c.rf(1.5, 2.2)).ease(0.6F).life(life + c.ri(0, life / 2)).delay(delay + c.ri(0, 5)).drag(0.95F)
                    .alpha(0.7F, 0.2F, 0.4F).spin(c.rf(-0.03, 0.03), c.rf(0, 6.28)).color(c.rand.nextInt(3) == 0 ? mix(SMOKE, FIRE_DEEP, 0.3F) : SMOKE).dim();
        }
    }

    /** 火柱の房: 真ん中が高い。揺らめき = 寿命の短い絵を flicker 回、時刻をずらして入れ替える。 */
    private static void pillars(Ctx c, double x, double y, double z, float r, int n, float hMax, int flicker, int delay0) {
        for (int i = 0; i < n; i++) {
            double k = i == 0 ? 0 : 0.2 + 0.8 * Math.sqrt(c.rand.nextDouble()), a = c.ang(), d = r * 0.85 * k;
            float h = i == 0 ? hMax : (float) (hMax * (0.25 + 0.65 * (1 - k) * c.r(0.6, 1.2)));
            double px = x + Math.cos(a) * d, pz = z + Math.sin(a) * d;
            for (int f = 0; f < flicker; f++) {
                float hh = h * (f == 0 ? 1F : c.rf(0.7, 1.05)) * (1F - 0.5F * f / flicker);
                c.add(ModParticles.FX_FIRE.get(), px + c.r(-0.15, 0.15), y, pz + c.r(-0.15, 0.15), 0, 0, 0).spike(hh, hh * 0.27F)
                        .rise(0.3F, 0.55F, f == 0 ? 0.2F : 0F).lean((float) Math.cos(a) * c.rf(0.0, 0.12), (float) Math.sin(a) * c.rf(0.0, 0.12))
                        .life(c.ri(6, 9)).delay(delay0 + (int) (k * 3) + f * 4 + c.ri(0, 1)).alpha(1F, 0F, 0.7F);
            }
        }
    }

    /** 溶岩の割れ目(地面。先に光って、冷える)。 */
    private static void lava(Ctx c, double x, double y, double z, float radius, int life, int delay) {
        c.add(ModParticles.FX_LAVA.get(), x, y, z, 0, 0, 0).size(radius, radius).life(life).delay(delay).alpha(1F, 0F, 0.8F).yaw(c.rf(0, 360));
    }

    /** 溶岩弾(放物線で飛び、地面で跳ねる)。 */
    private static void blobs(Ctx c, double x, double y, double z, int n, double out, double up, float size, int delay) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), v = out * c.r(0.4, 1.3);
            c.add(ModParticles.FX_BLOB.get(), x, y + 0.3, z, Math.cos(a) * v, up * c.r(0.6, 1.4), Math.sin(a) * v)
                    .size(size * c.rf(0.6, 1.5), size * 0.8F).life(c.ri(22, 38)).delay(delay).grav(1.2F).drag(0.985F).alpha(1F, 0F, 0.8F)
                    .spin(c.rf(-0.3, 0.3), c.rf(0, 6.28)).solid(false);
        }
    }

    /** 爆炎(ふくらむ火の玉)。 */
    private static void fireballs(Ctx c, double x, double y, double z, int n, double spread, float size, int life, int delay) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = i == 0 ? 0 : spread * c.r(0.3, 1.0);
            c.add(ModParticles.FX_FIREBALL.get(), x + Math.cos(a) * d, y + c.r(0.0, spread * 0.6), z + Math.sin(a) * d, Math.cos(a) * 0.03, c.r(0.03, 0.09), Math.sin(a) * 0.03)
                    .size(size * (i == 0 ? 0.7F : c.rf(0.35, 0.6)), size * (i == 0 ? 1.3F : c.rf(0.7, 1.0))).ease(0.45F).life(life + c.ri(-2, 4)).delay(delay + (i == 0 ? 0 : c.ri(0, 4)))
                    .drag(0.94F).alpha(1F, 0F, 0.8F).spin(c.rf(-0.03, 0.03), c.rf(0, 6.28));
        }
    }

    /** 地面を走る熱の波(氷の波の絵を炎の色で。煤の影を先に敷く)。 */
    private static void heatWave(Ctx c, double x, double y, double z, float radius, int life, int color, float alpha, int delay) {
        float s = radius / 0.9F, yaw = c.rf(0, 360);
        c.add(ModParticles.FX_WAVE.get(), x, y, z, 0, 0, 0).size(s * 1.04F, s * 1.04F).life(life + 2).delay(delay).alpha(alpha * 0.7F, 0F, 0.6F).color(SMOKE).yaw(yaw).dim();
        c.add(ModParticles.FX_WAVE.get(), x, y + 0.012, z, 0, 0, 0).size(s, s).life(life).delay(delay).alpha(alpha, 0F, 0.6F).color(color).yaw(yaw);
    }

    private static void fireGather(Ctx c) {
        int ticks = Math.max(10, Math.round(c.yaw));
        float r = c.size;
        double cy = c.y + r * 0.5;
        // 火の粉が渦を巻いて吸い込まれる(終わりへ向けて増える)
        for (int w = 0; w * 3 < ticks - 4; w++) {
            int count = w * 3 > ticks * 0.5 ? 4 : 2;
            for (int j = 0; j < count; j++) {
                double a = c.ang(), d = r * c.r(1.4, 2.6);
                int life = c.ri(12, 18);
                c.add(ModParticles.FX_EMBER.get(), c.x + Math.cos(a) * d, cy + c.r(-r * 0.5, r * 0.6), c.z + Math.sin(a) * d, 0, c.r(-0.01, 0.04), 0)
                        .size(c.rf(0.08, 0.18), 0.04F).life(life).delay(w * 3 + c.ri(0, 2)).alpha(1F, 0.2F, 0.85F).orbit(c.x, c.z, 0.17, -d / life * 0.92).spin(c.rf(-0.1, 0.1), c.rf(0, 6.28));
            }
        }
        // 足元の地面が割れて光り出す(だんだん外へ)。陽炎の代わりに、低い煙が流れ込む
        for (int i = 0; i < 4; i++) {
            double a = c.ang(), d = r * 0.5 * i / 3.0;
            lava(c, c.x + Math.cos(a) * d, c.y, c.z + Math.sin(a) * d, r * (0.9F + 0.2F * i), ticks + 30 - i * 4, ticks * i / 5);
        }
        for (int w = 0; w * 6 < ticks; w++) smoke(c, c.x, c.y - 0.4, c.z, 2, r * 1.6, 0.7F + r * 0.06F, 14, w * 6);
        int gl = Mth.clamp(Math.round(6 + ticks * 0.3F), 6, 26);
        for (int i = 0; i < gl; i++) {
            double k = c.rand.nextDouble();
            c.add(ModParticles.FX_GLINT.get(), c.x + c.r(-r, r) * 0.6, cy + c.r(-r, r) * 0.5, c.z + c.r(-r, r) * 0.6, 0, 0, 0)
                    .size(c.rf(0.2, 0.45), 0.2F).life(c.ri(5, 8)).delay((int) ((ticks - 4) * (1 - k * k))).alpha(1F, 0F, 0.6F).color(c.rand.nextBoolean() ? FIRE_PALE : FIRE_HOT).glow();
        }
        double d = dist(c);
        if (d < SCREEN_RANGE) ScreenFx.dim(0.6F * (float) (1.0 - d / SCREEN_RANGE * 0.5), ticks, true);
    }

    private static void fireErupt(Ctx c) {
        float r = c.size;
        heatWave(c, c.x, c.y, c.z, r * 1.4F, 8, FIRE_PALE, 0.95F, 0);
        lava(c, c.x, c.y, c.z, r * 1.5F, 70, 0);
        beam(c, c.x, c.y, c.z, 3F + r * 1.8F, r * 0.5F, 0.05F, 6, FIRE_PALE, 0.8F, 0);
        pillars(c, c.x, c.y, c.z, r, Mth.clamp(Math.round(5 + r * 2.4F), 5, 16), Math.min(8F, 2.2F + r * 1.2F), 4, 0);
        fireballs(c, c.x, c.y + 0.6, c.z, Mth.clamp(Math.round(2 + r * 0.8F), 2, 6), r * 0.5, 0.9F + r * 0.35F, 12, 1);
        blobs(c, c.x, c.y, c.z, Mth.clamp(Math.round(4 + r * 2), 4, 14), 0.14 + r * 0.02, 0.5, 0.16F + r * 0.02F, 1);
        streaks(c, c.x, c.y + 0.4, c.z, Mth.clamp(Math.round(5 + r * 2), 5, 14), 0.35 + r * 0.03, 0.8, FIRE_HOT, 0.4F);
        smoke(c, c.x, c.y + 1.0, c.z, Mth.clamp(Math.round(4 + r * 2), 4, 12), r * 0.6, 0.8F + r * 0.15F, 22, 12);
        embers(c, c.x, c.y, c.z, Mth.clamp(Math.round(8 + r * 4), 8, 30), r, 0.09, 26, 6);
        shake(c, 0.6F + r * 0.22F, 6);
    }

    private static void fireBlast(Ctx c) {
        float r = c.size;
        // 閃光 → 爆炎 → 黒煙。輪は 2 重(白熱 → 橙)、縁に火柱、溶岩弾が飛び、火の粉が降る
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, c.y + 1.0, c.z, Math.min(8F, r * 1.2F), 0, 0);
        if (flash != null) flash.setColor(1F, 0.95F, 0.8F);
        beam(c, c.x, c.y, c.z, 10F + r * 3F, r * 0.9F, 0.1F, 8, FIRE_PALE, 0.9F, 0);
        halo(c, c.x, c.y + 1.5, c.z, r * 1.3F, 9, FIRE_PALE, 1F, 0);
        halo(c, c.x, c.y + 1.5, c.z, r * 1.7F, 13, SMOKE, 0.5F, 1);
        heatWave(c, c.x, c.y, c.z, r * 1.9F, Math.round(9 + r * 0.6F), FIRE_PALE, 1F, 0);
        heatWave(c, c.x, c.y, c.z, r * 1.5F, Math.round(10 + r * 0.6F), FIRE_MID, 0.85F, 3);
        lava(c, c.x, c.y, c.z, r * 1.8F, 110, 0);
        for (int i = 0; i < 3; i++) {
            double a = c.ang();
            lava(c, c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r, r * 0.9F, 90, 4);
        }
        fireballs(c, c.x, c.y + r * 0.4, c.z, Mth.clamp(Math.round(4 + r * 1.2F), 4, 12), r * 0.7, 1.4F + r * 0.55F, 15, 0);
        pillars(c, c.x, c.y, c.z, r * 1.3F, Mth.clamp(Math.round(8 + r * 2.6F), 8, 24), Math.min(9F, 2.5F + r * 1.2F), 5, 2);
        blobs(c, c.x, c.y, c.z, Mth.clamp(Math.round(8 + r * 3), 8, 30), 0.2 + r * 0.03, 0.62, 0.2F + r * 0.02F, 0);
        streaks(c, c.x, c.y + 1.0, c.z, Mth.clamp(Math.round(10 + r * 3), 10, 30), 0.5 + r * 0.05, 0.35, FIRE_PALE, 0.55F);
        smoke(c, c.x, c.y + 1.5, c.z, Mth.clamp(Math.round(8 + r * 3), 8, 26), r * 0.9, 1.2F + r * 0.25F, 34, 10);
        embers(c, c.x, c.y, c.z, Mth.clamp(Math.round(16 + r * 6), 16, 70), r * 1.6, 0.11, 40, 6);
        shake(c, 1.4F + r * 0.25F, 10);
        double d = dist(c);
        if (d < SCREEN_RANGE) ScreenFx.release();
        if (d < r * 4 + 10) ScreenFx.flash(FIRE_MID, 0.2F * (float) Math.max(0.3, 1.0 - d / (r * 4 + 10)), 7);
    }

    private static void flameBreath(Ctx c) {
        float len = c.size;
        double yaw = Math.toRadians(c.yaw), fx = -Math.sin(yaw), fz = Math.cos(yaw), sx = fz, sz = -fx;
        double oy = c.y + 2.6;
        // 爆炎の帯(口から先へふくらむ)。縁に黒煙、芯に白熱の光条
        for (int i = 0; i < 12; i++) {
            double v = len / c.r(9, 13), side = c.r(-0.09, 0.09);
            c.add(ModParticles.FX_FIREBALL.get(), c.x, oy + c.r(-0.25, 0.25), c.z, (fx + sx * side) * v, c.r(-0.06, 0.0), (fz + sz * side) * v)
                    .size(0.7F, 1.6F + len * 0.05F).ease(0.6F).life(c.ri(11, 15)).drag(0.95F).alpha(1F, 0.05F, 0.75F).spin(c.rf(-0.06, 0.06), c.rf(0, 6.28));
        }
        for (int i = 0; i < 6; i++) {
            double v = len / c.r(6, 8), side = c.r(-0.07, 0.07);
            c.add(ModParticles.FX_STREAK.get(), c.x, oy + c.r(-0.4, 0.4), c.z, (fx + sx * side) * v, c.r(-0.04, 0.02), (fz + sz * side) * v)
                    .size(c.rf(1.2, 2.2), 0.5F).life(c.ri(7, 9)).drag(0.96F).alpha(0.95F, 0F, 0.5F).align(false).color(i % 2 == 0 ? FIRE_PALE : FIRE_HOT);
        }
        for (int i = 0; i < 4; i++) {
            double v = len / c.r(10, 14), side = c.r(-0.14, 0.14);
            c.add(ModParticles.FX_PUFF.get(), c.x, oy + c.r(0.2, 0.7), c.z, (fx + sx * side) * v, c.r(0.0, 0.05), (fz + sz * side) * v)
                    .size(0.6F, 1.8F + len * 0.04F).ease(0.6F).life(c.ri(14, 20)).delay(3).drag(0.95F).alpha(0.55F, 0.2F, 0.4F).spin(c.rf(-0.04, 0.04), c.rf(0, 6.28)).color(SMOKE).dim();
        }
        for (int i = 0; i < 8; i++) {
            double v = len / c.r(8, 12), side = c.r(-0.16, 0.16);
            c.add(ModParticles.FX_EMBER.get(), c.x, oy + c.r(-0.3, 0.3), c.z, (fx + sx * side) * v, c.r(-0.02, 0.1), (fz + sz * side) * v)
                    .size(c.rf(0.08, 0.2), 0.04F).life(c.ri(14, 26)).drag(0.95F).grav(-0.02F).alpha(1F, 0F, 0.6F).spin(c.rf(-0.2, 0.2), c.rf(0, 6.28));
        }
        // 息の通った地面が焼けて割れる(毎回 1〜2 か所)
        for (int i = 0; i < 2; i++) {
            double d = len * c.r(0.2, 0.95), side = c.r(-1.2, 1.2);
            lava(c, c.x + fx * d + sx * side, c.y, c.z + fz * d + sz * side, c.rf(1.4, 2.6), 60, (int) (d / len * 8));
        }
    }

    private static void flameSea(Ctx c) {
        float r = c.size;
        double inner = Math.max(3.5, c.yaw);      // yaw = 燃えない内側の半径(業火の輪の内。炎海は 0)
        int run = 18;      // 火の波が縁に着くまで(tick)
        beam(c, c.x, c.y, c.z, 60F, 3.5F, 0.3F, 16, FIRE_PALE, 0.9F, 0);
        beam(c, c.x, c.y, c.z, 60F, 7F, 1.5F, 22, FIRE_MID, 0.45F, 1);
        halo(c, c.x, c.y + 3, c.z, r * 0.5F, 10, FIRE_PALE, 1F, 0);
        halo(c, c.x, c.y + 3, c.z, r * 0.75F, 16, SMOKE, 0.5F, 2);
        for (int i = 0; i < 3; i++) heatWave(c, c.x, c.y, c.z, r * (1F - 0.14F * i), run + 4, i == 0 ? FIRE_PALE : i == 1 ? FIRE_HOT : FIRE_MID, 1F - 0.12F * i, i * 3);
        if (inner <= 4) fireballs(c, c.x, c.y + 2, c.z, 10, Math.min(8, r * 0.3), 3.5F, 18, 0);
        // 火柱の波: 輪ごとに外へ。数は周の長さに合わせ、合わせて上限まで
        int total = 0;
        for (double d = inner; d <= r && total < 110; d += c.r(3.2, 4.6)) {
            int n = Math.max(4, (int) (d * 2 * Math.PI / c.r(3.6, 5.0)));
            double off = c.ang();
            for (int i = 0; i < n && total < 110; i++, total++) {
                double a = off + Math.PI * 2 * (i + c.r(-0.3, 0.3)) / n, dd = d + c.r(-0.9, 0.9);
                double px = c.x + Math.cos(a) * dd, pz = c.z + Math.sin(a) * dd;
                int delay = (int) (dd / r * run);
                pillars(c, px, c.y, pz, 0.9F, 2, c.rf(2.6, 4.6) + (c.rand.nextInt(6) == 0 ? c.rf(1.5, 3.0) : 0F), 7, delay);
                if (total % 3 == 0) lava(c, px, c.y, pz, c.rf(2.2, 3.6), 120, delay);
                if (total % 4 == 0) smoke(c, px, c.y + 2, pz, 1, 0.5, 1.6F, 36, delay + 16);
            }
        }
        blobs(c, c.x, c.y, c.z, 40, 0.45, 0.8, 0.26F, 0);
        embers(c, c.x, c.y, c.z, 160, r, 0.12, 60, 4);
        shake(c, 2.4F, 18);
        double d = dist(c);
        if (d < SCREEN_RANGE * 1.5) {
            ScreenFx.release();
            ScreenFx.flash(FIRE_MID, 0.42F, 14);
        }
    }

    // ---- 澱(2026-11-25。恨みの鯨の技。湿地の底に溜まった恨みの水。考え方は氷・炎と同じ)
    // 色: 黒に近い紫(影)・紫・薄紫の泡。差し色に、湿地の迷い火の青緑を少し(昇る魂。余韻に長く残す)。

    public static final int DREG_DEEP = 0x26183F, DREG_MID = 0x5E4896, DREG_FOAM = 0xE2D6FF, WISP = 0x7CFFC8;

    /** 昇る迷い火(ゆっくり昇って揺れ、長く残る)。 */
    private static void wisps(Ctx c, double x, double y, double z, int n, double r, int life, int delay) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_MOTE.get(), x + Math.cos(a) * d, y + c.r(0.1, 1.0), z + Math.sin(a) * d, c.r(-0.01, 0.01), c.r(0.03, 0.08), c.r(-0.01, 0.01))
                    .size(c.rf(0.1, 0.2), 0.04F).life(life + c.ri(0, life)).delay(delay + c.ri(0, 12)).drag(0.985F).alpha(0.95F, 0.2F, 0.5F)
                    .orbit(x + Math.cos(a) * d, z + Math.sin(a) * d, 0.12, 0.004).color(WISP).glow();
        }
    }

    /** 噴き上がる澱の房(真ん中が高い。伸びて、崩れ落ちる)。 */
    private static void gouts(Ctx c, double x, double y, double z, float r, int n, float hMax, int delay0) {
        for (int i = 0; i < n; i++) {
            double k = i == 0 ? 0 : 0.2 + 0.8 * Math.sqrt(c.rand.nextDouble()), a = c.ang(), d = r * 0.85 * k;
            float h = i == 0 ? hMax : (float) (hMax * (0.25 + 0.65 * (1 - k) * c.r(0.6, 1.2)));
            c.add(ModParticles.FX_GOUT.get(), x + Math.cos(a) * d, y, z + Math.sin(a) * d, 0, 0, 0).spike(h, h * 0.27F).rise(0.22F, 0.5F, 0.22F)
                    .lean((float) Math.cos(a) * c.rf(0.0, 0.18), (float) Math.sin(a) * c.rf(0.0, 0.18)).life(c.ri(11, 16)).delay(delay0 + (int) (k * 3) + c.ri(0, 1)).alpha(1F, 0F, 0.75F);
        }
    }

    /** 飛ぶしずく(放物線)。 */
    private static void drops(Ctx c, double x, double y, double z, int n, double out, double up, float size, int delay) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), v = out * c.r(0.4, 1.3);
            int k = c.rand.nextInt(5);
            c.add(ModParticles.FX_DROP.get(), x, y + 0.3, z, Math.cos(a) * v, up * c.r(0.5, 1.4), Math.sin(a) * v)
                    .size(size * c.rf(0.6, 1.4), size * 0.7F).life(c.ri(16, 28)).delay(delay).grav(1.2F).drag(0.985F).alpha(1F, 0F, 0.8F).align(true).solid(true)
                    .color(k == 0 ? DREG_FOAM : k < 3 ? DREG_MID : DREG_DEEP);
        }
    }

    /** 澱の水たまり(暗い影の上に紫)。 */
    private static void puddle(Ctx c, double x, double y, double z, float radius, int life, int delay) {
        float yaw = c.rf(0, 360);
        c.add(ModParticles.FX_SPLAT.get(), x, y, z, 0, 0, 0).size(radius * 0.5F, radius * 1.05F).ease(0.35F).life(life).delay(delay).alpha(0.75F, 0F, 0.6F).color(DREG_DEEP).yaw(yaw).dim();
        c.add(ModParticles.FX_SPLAT.get(), x, y + 0.012, z, 0, 0, 0).size(radius * 0.4F, radius * 0.85F).ease(0.35F).life(life).delay(delay).alpha(0.8F, 0F, 0.6F).color(DREG_MID).yaw(yaw + 40F);
    }

    /** 地面を走る澱の波。 */
    private static void dregWave(Ctx c, double x, double y, double z, float radius, int life, int color, float alpha, int delay) {
        float s = radius / 0.9F, yaw = c.rf(0, 360);
        c.add(ModParticles.FX_WAVE.get(), x, y, z, 0, 0, 0).size(s * 1.04F, s * 1.04F).life(life + 2).delay(delay).alpha(alpha * 0.7F, 0F, 0.6F).color(DREG_DEEP).yaw(yaw).dim();
        c.add(ModParticles.FX_WAVE.get(), x, y + 0.012, z, 0, 0, 0).size(s, s).life(life).delay(delay).alpha(alpha, 0F, 0.6F).color(color).yaw(yaw);
    }

    private static void vortex(Ctx c) {
        int ticks = Math.max(20, Math.round(c.yaw));
        float r = c.size;
        float s0 = c.rf(0, 6.28F);
        // 重なって回る渦: 外は遅く暗く、内ほど速く明るい(芯は黒い穴)
        c.add(ModParticles.FX_VORTEX.get(), c.x, c.y, c.z, 0, 0, 0).size(r * 0.6F, r * 1.06F).ease(0.25F).life(ticks).alpha(0.8F, 0.1F, 0.9F).spin(0.05F, s0).color(DREG_DEEP).dim();
        c.add(ModParticles.FX_VORTEX.get(), c.x, c.y + 0.012, c.z, 0, 0, 0).size(r * 0.55F, r).ease(0.25F).life(ticks).alpha(0.85F, 0.1F, 0.9F).spin(0.075F, s0 + 1.1F).color(mix(c.color, DREG_MID, 0.5F));
        c.add(ModParticles.FX_VORTEX.get(), c.x, c.y + 0.024, c.z, 0, 0, 0).size(r * 0.3F, r * 0.62F).ease(0.25F).life(ticks).alpha(0.9F, 0.1F, 0.9F).spin(0.12F, s0 + 2.3F).color(DREG_FOAM);
        c.add(ModParticles.FX_VORTEX.get(), c.x, c.y + 0.036, c.z, 0, 0, 0).size(r * 0.1F, r * 0.24F).ease(0.25F).life(ticks).alpha(1F, 0.1F, 0.9F).spin(0.26F, s0).color(DREG_DEEP).dim();
        // 泡としずくが、同じ向きに巻き込まれていく(出続ける)
        for (int w = 0; w * 2 < ticks - 10; w++) {
            for (int j = 0; j < 3; j++) {
                double a = c.ang(), d = r * c.r(0.45, 1.0);
                int life = c.ri(18, 30), k = c.rand.nextInt(8);
                c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * d, c.y + c.r(0.1, 0.5), c.z + Math.sin(a) * d, 0, c.r(0.0, 0.01), 0)
                        .size(c.rf(0.08, 0.18), 0.04F).life(life).delay(w * 2 + c.ri(0, 1)).alpha(1F, 0.15F, 0.8F).orbit(c.x, c.z, 0.05 + 0.9 / Math.max(4.0, d), -d / life * 0.8)
                        .color(k == 0 ? WISP : k < 4 ? DREG_FOAM : mix(c.color, WHITE, 0.3F));
            }
            if (w % 2 == 0) {
                // 縁を流れる霧(暗い色を混ぜる)
                double a = c.ang(), d = r * c.r(0.7, 1.05);
                boolean dark = c.rand.nextInt(3) == 0;
                FxParticle p = c.add(ModParticles.FX_PUFF.get(), c.x + Math.cos(a) * d, c.y + c.r(0.1, 0.6), c.z + Math.sin(a) * d, 0, 0.004, 0)
                        .size(0.8F, 1.8F + r * 0.05F).ease(0.6F).life(c.ri(26, 40)).delay(w * 2).alpha(dark ? 0.4F : 0.3F, 0.2F, 0.4F).orbit(c.x, c.z, 0.06, -0.06)
                        .spin(c.rf(-0.03, 0.03), c.rf(0, 6.28)).color(dark ? DREG_DEEP : 0x6A6090);
                if (dark) p.dim();
            }
        }
        wisps(c, c.x, c.y, c.z, Mth.clamp(Math.round(r * 0.8F), 6, 24), r, 40, 10);
        double d = dist(c);
        if (d < SCREEN_RANGE) ScreenFx.dim(0.45F, ticks);
    }

    private static void dregGeyser(Ctx c) {
        float r = c.size;
        dregWave(c, c.x, c.y, c.z, r * 1.4F, 8, DREG_FOAM, 0.95F, 0);
        puddle(c, c.x, c.y, c.z, r * 1.3F, 60, 2);
        gouts(c, c.x, c.y, c.z, r, Mth.clamp(Math.round(4 + r * 2.4F), 4, 14), Math.min(7F, 1.8F + r * 1.1F), 0);
        drops(c, c.x, c.y, c.z, Mth.clamp(Math.round(8 + r * 4), 8, 30), 0.13 + r * 0.02, 0.5, 0.16F + r * 0.02F, 1);
        streaks(c, c.x, c.y + 0.4, c.z, Mth.clamp(Math.round(4 + r * 2), 4, 12), 0.3 + r * 0.03, 0.9, DREG_FOAM, 0.38F);
        puffs(c, c.x, c.y, c.z, Mth.clamp(Math.round(4 + r * 2), 4, 14), 0, r * 0.7, 0.06 + r * 0.01, 0.03, 0x6A6090, 0.6F + r * 0.08F, 0.5F);
        wisps(c, c.x, c.y, c.z, Mth.clamp(Math.round(2 + r), 2, 8), r, 30, 8);
        shake(c, 0.5F + r * 0.2F, 5);
    }

    private static void dregBlast(Ctx c) {
        float r = c.size;
        int pale = mix(c.color, WHITE, 0.5F);
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, c.y + 1.0, c.z, Math.min(8F, r * 1.1F), 0, 0);
        if (flash != null) flash.setColor(0.9F, 0.85F, 1F);
        halo(c, c.x, c.y + 1.5, c.z, r * 1.2F, 9, DREG_FOAM, 1F, 0);
        halo(c, c.x, c.y + 1.5, c.z, r * 1.6F, 13, DREG_DEEP, 0.55F, 1);
        dregWave(c, c.x, c.y, c.z, r * 1.9F, Math.round(9 + r * 0.6F), DREG_FOAM, 1F, 0);
        dregWave(c, c.x, c.y, c.z, r * 1.5F, Math.round(10 + r * 0.6F), pale, 0.85F, 3);
        // 澱の柱: 真ん中の高い房と、外へ遅れて立つ輪
        gouts(c, c.x, c.y, c.z, r * 0.6F, Mth.clamp(Math.round(5 + r * 1.5F), 5, 14), Math.min(10F, 3F + r * 1.3F), 0);
        int ring = Mth.clamp(Math.round(r * 2.2F), 8, 28);
        for (int i = 0; i < ring; i++) {
            double a = Math.PI * 2 * (i + c.r(-0.3, 0.3)) / ring, d = r * c.r(0.85, 1.3);
            gouts(c, c.x + Math.cos(a) * d, c.y, c.z + Math.sin(a) * d, 0.6F, 2, c.rf(1.6, 3.4), 4 + c.ri(0, 3));
        }
        puddle(c, c.x, c.y, c.z, r * 1.7F, 90, 2);
        for (int i = 0; i < 4; i++) {
            double a = c.ang();
            puddle(c, c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r, r * 0.7F, 70, 6);
        }
        drops(c, c.x, c.y, c.z, Mth.clamp(Math.round(16 + r * 5), 16, 60), 0.22 + r * 0.03, 0.7, 0.2F + r * 0.02F, 0);
        streaks(c, c.x, c.y + 1.0, c.z, Mth.clamp(Math.round(10 + r * 3), 10, 30), 0.5 + r * 0.05, 0.35, DREG_FOAM, 0.5F);
        puffs(c, c.x, c.y, c.z, Mth.clamp(Math.round(10 + r * 3), 10, 30), r * 0.2, r, 0.1 + r * 0.012, 0.04, 0x6A6090, 0.9F + r * 0.08F, 0.5F);
        puffs(c, c.x, c.y, c.z, Mth.clamp(Math.round(4 + r), 4, 12), 0, r * 0.8, 0.08, 0.05, DREG_DEEP, 1.0F + r * 0.08F, 0.5F);
        wisps(c, c.x, c.y, c.z, Mth.clamp(Math.round(8 + r * 2), 8, 30), r * 1.4, 50, 8);
        shake(c, 1.3F + r * 0.22F, 10);
        double d = dist(c);
        if (d < SCREEN_RANGE) ScreenFx.release();
        if (d < r * 4 + 10) ScreenFx.flash(c.color, 0.18F * (float) Math.max(0.3, 1.0 - d / (r * 4 + 10)), 7);
    }

    // ---- 金と封印(2026-11-25。願いの大器の巨像の技。考え方は氷・炎・澱と同じ)
    // 封印の円は「入る所」なので、赤い予兆とは別の物にする: 金の輪が時計回りに満ちて残り時間を示し、真ん中の器に願いの火が溜まっていく。
    // 井戸の渦は、四角い段が真ん中へ下りる絵で深さを見せ、砂と硬貨が流れ込む。底の火は炎の部品を使う。

    public static final int GOLD = 0xFFD66E, GOLD_DEEP = 0x7A541E, GOLD_PALE = 0xFFF8D6, SAND = 0xD8BC84;

    /** 硬貨(回りながら飛び、地面で跳ねる)。 */
    private static void coins(Ctx c, double x, double y, double z, int n, double out, double up, float size, int delay) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), v = out * c.r(0.3, 1.3);
            c.add(ModParticles.FX_COIN.get(), x + c.r(-0.3, 0.3), y + 0.3, z + c.r(-0.3, 0.3), Math.cos(a) * v, up * c.r(0.6, 1.4), Math.sin(a) * v)
                    .size(size * c.rf(0.7, 1.3), size).life(c.ri(24, 40)).delay(delay + c.ri(0, 2)).grav(1.15F).drag(0.985F).alpha(1F, 0F, 0.85F)
                    .spin(c.rf(-0.5, 0.5), c.rf(0, 6.28)).solid(false);
        }
    }

    private static void sealTower(Ctx c) {
        int ticks = Math.max(20, Math.round(c.yaw));
        float r = c.size, s = r / 0.94F, yaw = c.rf(0, 360);
        // 封印の輪(藍ではなく濃い金の影を敷く)。コマは寿命いっぱいで満ちる = 残り時間
        c.add(ModParticles.FX_SEAL.get(), c.x, c.y, c.z, 0, 0, 0).size(s * 1.04F, s * 1.04F).life(ticks).alpha(0.6F, 0.05F, 0.97F).color(GOLD_DEEP).yaw(yaw).dim();
        c.add(ModParticles.FX_SEAL.get(), c.x, c.y + 0.012, c.z, 0, 0, 0).size(s, s).life(ticks).alpha(1F, 0.05F, 0.97F).color(GOLD).yaw(yaw);
        beam(c, c.x, c.y, c.z, 14F, 0.35F, 0.12F, ticks, GOLD, 0.5F, 0);
        // 縁を回る硬貨(3 枚)と、昇る金の光(だんだん増える)
        for (int i = 0; i < 3; i++) {
            double a = Math.PI * 2 * i / 3;
            c.add(ModParticles.FX_COIN.get(), c.x + Math.cos(a) * r * 0.9, c.y + 0.9 + 0.3 * i, c.z + Math.sin(a) * r * 0.9, 0, 0, 0)
                    .size(0.22F, 0.22F).life(ticks).alpha(1F, 0.1F, 0.9F).orbit(c.x, c.z, 0.09, 0).spin(0.2F, c.rf(0, 6.28));
        }
        for (int w = 0; w * 4 < ticks - 6; w++) {
            int count = w * 4 > ticks * 0.6 ? 3 : 1;
            for (int j = 0; j < count; j++) {
                double a = c.ang(), d = r * c.r(0.2, 0.95);
                c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * d, c.y + 0.1, c.z + Math.sin(a) * d, 0, c.r(0.04, 0.1), 0)
                        .size(c.rf(0.06, 0.13), 0.03F).life(c.ri(16, 26)).delay(w * 4 + c.ri(0, 3)).alpha(1F, 0.2F, 0.6F).color(c.rand.nextInt(4) == 0 ? GOLD_PALE : GOLD).glow();
            }
        }
        // 終わりが近いと、きらめきが増える
        for (int i = 0; i < 8; i++)
            c.add(ModParticles.FX_GLINT.get(), c.x + c.r(-r, r) * 0.8, c.y + c.r(0.3, 2.2), c.z + c.r(-r, r) * 0.8, 0, 0, 0)
                    .size(c.rf(0.2, 0.4), 0.2F).life(c.ri(5, 8)).delay(ticks - c.ri(2, 24)).alpha(1F, 0F, 0.6F).color(GOLD_PALE).glow();
    }

    private static void coinBurst(Ctx c) {
        float r = c.size;
        halo(c, c.x, c.y + 1.2, c.z, r * 1.2F, 9, GOLD_PALE, 1F, 0);
        halo(c, c.x, c.y + 1.2, c.z, r * 1.5F, 12, GOLD_DEEP, 0.5F, 1);
        float s = r * 1.5F / 0.9F, yaw = c.rf(0, 360);
        c.add(ModParticles.FX_WAVE.get(), c.x, c.y, c.z, 0, 0, 0).size(s * 1.04F, s * 1.04F).life(11).alpha(0.6F, 0F, 0.6F).color(GOLD_DEEP).yaw(yaw).dim();
        c.add(ModParticles.FX_WAVE.get(), c.x, c.y + 0.012, c.z, 0, 0, 0).size(s, s).life(9).alpha(1F, 0F, 0.6F).color(GOLD_PALE).yaw(yaw);
        beam(c, c.x, c.y, c.z, 6F + r * 2F, r * 0.5F, 0.05F, 7, GOLD_PALE, 0.8F, 0);
        coins(c, c.x, c.y, c.z, Mth.clamp(Math.round(8 + r * 6), 8, 40), 0.12 + r * 0.03, 0.62, 0.16F, 0);
        streaks(c, c.x, c.y + 0.5, c.z, Mth.clamp(Math.round(5 + r * 2), 5, 14), 0.35 + r * 0.03, 0.8, GOLD_PALE, 0.4F);
        puffs(c, c.x, c.y, c.z, Mth.clamp(Math.round(4 + r * 2), 4, 12), 0, r * 0.7, 0.06, 0.03, SAND, 0.6F + r * 0.08F, 0.5F);
        for (int i = 0; i < Mth.clamp(Math.round(6 + r * 3), 6, 20); i++)
            c.add(ModParticles.FX_GLINT.get(), c.x + c.r(-r, r), c.y + c.r(0.3, 2.5 + r * 0.4), c.z + c.r(-r, r), 0, -0.01, 0)
                    .size(c.rf(0.15, 0.35), 0.15F).life(c.ri(5, 8)).delay(c.ri(2, 30)).alpha(1F, 0F, 0.6F).color(c.rand.nextBoolean() ? GOLD_PALE : GOLD).glow();
        shake(c, 0.5F + r * 0.15F, 5);
    }

    private static void stepwell(Ctx c) {
        int ticks = Math.max(20, Math.round(c.yaw));
        float r = c.size;
        // 階段井戸: すっと開いて、終わりに閉じる。四角は少し斜めに置く
        c.add(ModParticles.FX_STEPWELL.get(), c.x, c.y, c.z, 0, 0, 0).size(r * 0.25F, r * 1.02F).ease(0.18F).life(ticks).alpha(1F, 0.06F, 0.94F).yaw(c.rf(0, 90));
        // 流れ込む砂(暗い砂を混ぜる)と、滑り落ちていく硬貨
        for (int w = 0; w * 2 < ticks - 12; w++) {
            double a = c.ang(), d = r * c.r(0.5, 1.0);
            int life = c.ri(22, 34);
            boolean dark = c.rand.nextInt(3) == 0;
            FxParticle p = c.add(ModParticles.FX_PUFF.get(), c.x + Math.cos(a) * d, c.y + c.r(0.05, 0.3), c.z + Math.sin(a) * d, 0, 0, 0)
                    .size(0.5F, 1.1F).ease(0.6F).life(life).delay(w * 2).alpha(dark ? 0.45F : 0.5F, 0.15F, 0.5F).orbit(c.x, c.z, 0.04, -d / life * 0.9)
                    .spin(c.rf(-0.03, 0.03), c.rf(0, 6.28)).color(dark ? mix(SAND, SOOT, 0.55F) : SAND).dim();
            if (w % 3 == 0) {
                double a2 = c.ang(), d2 = r * c.r(0.4, 0.95);
                int l2 = c.ri(20, 30);
                c.add(ModParticles.FX_COIN.get(), c.x + Math.cos(a2) * d2, c.y + 0.2, c.z + Math.sin(a2) * d2, 0, -0.005, 0)
                        .size(0.18F, 0.12F).life(l2).delay(w * 2).alpha(1F, 0.1F, 0.8F).orbit(c.x, c.z, 0.07, -d2 / l2 * 0.9).spin(c.rf(-0.4, 0.4), c.rf(0, 6.28));
            }
        }
        // 底から噴く願いの火(間を置いて何度も)と、昇る火の粉
        for (int at = 14; at < ticks - 6; at += 16) {
            pillars(c, c.x, c.y, c.z, r * 0.14F, 3, 2.4F + r * 0.14F, 3, at);
            embers(c, c.x, c.y, c.z, 6, r * 0.2, 0.1, 20, at);
        }
        heatWave(c, c.x, c.y, c.z, r, 12, GOLD_PALE, 0.8F, 0);
        double d = dist(c);
        if (d < SCREEN_RANGE) ScreenFx.dim(0.45F, ticks, true);
    }

    // ---- 目と羽根(2026-11-25。仮面の大梟のレイドの大技。絵は tools/gen_mob_fx.py の eye・feather)
    // 作りの決まり(氷・炎・澱・金と同じ): 主役は描いた形(目・羽根)。足す光は添え物。暗い色を必ず混ぜる(目の周りの影・黒褐色の羽根・足元の土煙)。
    // 数・大きさ・高さ・間を揃えない。目は「瞼を閉じたまま現れる → 見開く(行き過ぎて戻る)→ じっと見る → 閉じる → 消える」、
    // 嵐は「羽ばたき → 壁が走る → 羽根がゆっくり舞い落ちる」。差し色は金(目の模様の羽根・虹彩)で 1〜2 割、睨みだけ赤。
    public static final int NIGHT = 0x100A16, UMBER = 0x3A281A, CREAM = 0xE2D2B4, EYE_RED = 0xE83E28;
    /** 目の絵のコマの数(tools/gen_mob_fx.py の eye)。 */
    private static final int EYE_FRAMES = 13;

    /** 目の 1 コマ分(コマ first → last を life で進める)。消えない・薄れない(つなげて使う)。 */
    private static FxParticle eyePart(Ctx c, double x, double y, double z, float s0, float s1, int first, int last, int delay, int life) {
        return c.add(ModParticles.FX_EYE.get(), x, y, z, 0, 0, 0).size(s0, s1).life(life).delay(delay).alpha(1F, 0F, 1F).frames(first, last, EYE_FRAMES);
    }

    /** 1 つの目の一生: wind の間に瞼を閉じたまま現れ、WATCH_OPEN の時刻で開いて閉じ、最後に薄れる。lag = 開き始めの遅れ(目ごとにずらす)。 */
    private static void eyeLife(Ctx c, double x, double y, double z, float s, int lag, int wind, boolean great) {
        int born = great ? 0 : c.ri(0, Math.max(1, wind * 2 / 3));
        int[][] win = MobFx.WATCH_OPEN;
        // 現れる(閉じたまま、すっと濃くなる)
        eyePart(c, x, y, z, s * 0.9F, s, 0, 0, born, wind + lag - born).alpha(1F, Math.min(0.9F, 8F / Math.max(8, wind + lag - born)), 1F);
        for (int i = 0; i < win.length; i++) {
            int start = wind + win[i][0], len = win[i][1], end = start + len;
            int open = Math.max(3, MobFx.WATCH_GRACE - lag);
            // 見開く: 細く → 半分 → 行き過ぎ → 開く(大きさも弾む)
            eyePart(c, x, y, z, s * 0.86F, s * 1.04F, 1, 4, start + lag, open).ease(0.5F);
            // じっと見る: 瞳がゆっくり動く(目ごとに向きと動きを変える)
            int from = 4, to = 4;
            switch (c.rand.nextInt(4)) {
                case 0 -> to = 7;
                case 1 -> { from = 7; to = 4; }
                case 2 -> to = 6;
                default -> { }
            }
            eyePart(c, x, y, z, s * 1.04F, s, from, to, start + MobFx.WATCH_GRACE, len - MobFx.WATCH_GRACE).ease(0.3F);
            // 虹彩の光(添え物。暗い所で目が浮く)
            c.add(ModParticles.FX_MOTE.get(), x, y, z, 0, 0, 0).size(s * 0.75F, s * 0.7F).life(len - MobFx.WATCH_GRACE).delay(start + MobFx.WATCH_GRACE)
                    .alpha(great ? 0.3F : 0.22F, 0.1F, 0.85F).color(GOLD).glow();
            if (great || c.rand.nextInt(3) == 0)
                c.add(ModParticles.FX_GLINT.get(), x + c.r(-s, s) * 0.5, y + c.r(-s, s) * 0.3, z + c.r(-s, s) * 0.5, 0, 0, 0)
                        .size(s * 0.5F, s * 0.25F).life(c.ri(5, 8)).delay(start + lag + open - 2).alpha(1F, 0F, 0.6F).color(GOLD_PALE).glow();
            // 閉じる
            eyePart(c, x, y, z, s, s * 0.96F, 8, 9, end, MobFx.WATCH_CLOSE);
            int shut = end + MobFx.WATCH_CLOSE;
            if (i + 1 < win.length) eyePart(c, x, y, z, s * 0.96F, s * 0.96F, 9, 9, shut, wind + win[i + 1][0] + lag - shut);
            else eyePart(c, x, y, z, s * 0.96F, s * 0.8F, 9, 9, shut, c.ri(18, 34)).alpha(1F, 0F, 0.2F);      // 余韻: 閉じたまま、ばらばらに薄れる
        }
    }

    /** 目 1 つの場所: 位置・大きさ(板の半分の幅)・開き始めの遅れ・真上の大きな 1 つか。 */
    private record EyeSpot(double x, double y, double z, float s, int lag, boolean great) {}

    /** 目の場所は場の真ん中から決める(同じ場なら、いつも同じ所に同じ大きさの目。途中で閉じる時も同じ所を引く)。 */
    private static java.util.List<EyeSpot> eyeSpots(Ctx c) {
        float r = c.size;
        RandomSource rs = RandomSource.create(Double.doubleToLongBits(Math.floor(c.x)) * 31L + Double.doubleToLongBits(Math.floor(c.z)));
        java.util.List<EyeSpot> out = new java.util.ArrayList<>();
        // 真上の大きな 1 つ(主役)
        out.add(new EyeSpot(c.x, c.y + 13 + r * 0.22, c.z, 3.2F + r * 0.09F, 0, true));
        // 場を囲む目: 大きさ・高さ・間を揃えない(2 つ 3 つが寄り、間が空く)
        int ring = Mth.clamp(Math.round(r * 0.45F), 6, 15);
        double a = rs.nextDouble() * Math.PI * 2;
        for (int i = 0; i < ring; i++) {
            a += Math.PI * 2 / ring * (0.45 + rs.nextDouble() * 1.1);
            double d = r * (0.84 + rs.nextDouble() * 0.2), h = 2.2 + Math.pow(rs.nextDouble(), 1.6) * (5 + r * 0.2);
            float s = 0.9F + (float) Math.pow(rs.nextDouble(), 1.4) * 1.5F;
            out.add(new EyeSpot(c.x + Math.cos(a) * d, c.y + h, c.z + Math.sin(a) * d, s, 1 + rs.nextInt(5), false));
        }
        // 奥の闇の小さな目(数で「百眼」を見せる)
        int far = Mth.clamp(Math.round(r * 0.6F), 6, 20);
        for (int i = 0; i < far; i++) {
            double b = rs.nextDouble() * Math.PI * 2, d = r * (1.02 + rs.nextDouble() * 0.32), h = 5 + rs.nextDouble() * (9 + r * 0.3);
            out.add(new EyeSpot(c.x + Math.cos(b) * d, c.y + h, c.z + Math.sin(b) * d, 0.42F + rs.nextFloat() * 0.5F, 2 + rs.nextInt(7), false));
        }
        return out;
    }

    /** 百眼が途中で止んだ: 目が一斉に閉じ、閉じた瞼のまま、ばらばらに薄れる。 */
    private static void eyesShut(Ctx c) {
        FxParticle.cancelGroup(GROUP_WATCH);
        for (EyeSpot e : eyeSpots(c)) {
            eyePart(c, e.x, e.y, e.z, e.s, e.s * 0.96F, 8, 9, 0, 3);
            eyePart(c, e.x, e.y, e.z, e.s * 0.96F, e.s * 0.8F, 9, 9, 3, c.ri(12, 26)).alpha(1F, 0F, 0.2F);
        }
        if (dist(c) < c.size + SCREEN_RANGE) ScreenFx.release();
    }

    private static void eyesWatch(Ctx c) {
        int wind = Math.max(10, Math.round(c.yaw));
        float r = c.size;
        for (EyeSpot e : eyeSpots(c)) eyeLife(c, e.x, e.y, e.z, e.s, e.lag, wind, e.great);
        // 開く合図: 真ん中から縁へ走る輪(暗い輪を下に敷く)。開くたびに 1 つ
        for (int[] w : MobFx.WATCH_OPEN) {
            float s = r / 0.9F, yaw = c.rf(0, 360);
            c.add(ModParticles.FX_WAVE.get(), c.x, c.y, c.z, 0, 0, 0).size(s * 0.1F, s * 1.03F).ease(0.6F).life(MobFx.WATCH_GRACE + 2).delay(wind + w[0]).alpha(0.5F, 0F, 0.6F).color(NIGHT).yaw(yaw).dim();
            c.add(ModParticles.FX_WAVE.get(), c.x, c.y + 0.012, c.z, 0, 0, 0).size(s * 0.1F, s).ease(0.6F).life(MobFx.WATCH_GRACE).delay(wind + w[0]).alpha(0.7F, 0F, 0.6F).color(GOLD).yaw(yaw);
        }
        // 溜めの間、暗い粒が目の方へ昇っていく(見られ始める気配)。綿羽が静かに落ちる
        int total = wind + MobFx.WATCH_TOTAL;
        for (int w = 0; w * 3 < total; w++) {
            double b = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
            boolean dark = c.rand.nextInt(3) != 0;
            FxParticle p = c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(b) * d, c.y + c.r(0.1, 1.5), c.z + Math.sin(b) * d, 0, c.r(0.03, 0.08), 0)
                    .size(c.rf(0.06, 0.14), 0.03F).life(c.ri(26, 44)).delay(w * 3).alpha(dark ? 0.8F : 1F, 0.2F, 0.6F).color(dark ? NIGHT : GOLD);
            if (dark) p.dim();
            else p.glow();
        }
        if (dist(c) < r + SCREEN_RANGE) ScreenFx.dim(0.5F, total);
    }

    private static void gazeShot(Ctx c) {
        float r = c.size;
        double top = 5.5;
        // 頭上で睨む目(弾み出る → 灼ける → 半分閉じて薄れる)
        eyePart(c, c.x, c.y + top, c.z, 0.9F, 1.5F, 10, 10, 0, 3).ease(0.4F);
        eyePart(c, c.x, c.y + top, c.z, 1.6F, 1.5F, 11, 11, 3, 3);
        eyePart(c, c.x, c.y + top, c.z, 1.5F, 1.3F, 12, 12, 6, 8).alpha(1F, 0F, 0.3F);
        // 落ちる視線: 白金の芯と赤い縁(光)。足元に暗い焦げと輪
        beam(c, c.x, c.y, c.z, (float) top, 0.5F, 0.06F, 7, EYE_RED, 0.75F, 2);
        beam(c, c.x, c.y, c.z, (float) top, 0.2F, 0.03F, 6, GOLD_PALE, 1F, 2);
        c.add(ModParticles.FX_CRACK.get(), c.x, c.y, c.z, 0, 0, 0).size(r * 0.5F, r).ease(0.3F).life(50).delay(3).alpha(0.85F, 0F, 0.5F).color(SOOT).yaw(c.rf(0, 360)).dim();
        ring(c, c.x, c.y, c.z, r * 1.5F, 9, NIGHT, 0.6F, 3).dim();
        ring(c, c.x, c.y + 0.012, c.z, r * 1.3F, 7, GOLD_PALE, 0.95F, 3);
        glints(c, c.x, c.y + 0.8, c.z, 4, r * 0.5, GOLD_PALE, 0.4F);
        for (int i = 0; i < 7; i++) {
            double a = c.ang(), v = c.r(0.18, 0.4);
            c.add(ModParticles.FX_STREAK.get(), c.x, c.y + 0.3, c.z, Math.cos(a) * v, c.r(0.05, 0.3), Math.sin(a) * v)
                    .size(c.rf(0.25, 0.45), 0.15F).life(c.ri(5, 9)).delay(3).drag(0.86F).alpha(1F, 0F, 0.5F).align(false).color(i % 3 == 0 ? EYE_RED : GOLD_PALE);
        }
        for (int i = 0; i < 4; i++) {
            double a = c.ang();
            c.add(ModParticles.FX_PUFF.get(), c.x + Math.cos(a) * 0.3, c.y + 0.2, c.z + Math.sin(a) * 0.3, Math.cos(a) * 0.05, c.r(0.02, 0.06), Math.sin(a) * 0.05)
                    .size(0.4F, 1.0F).ease(0.6F).life(c.ri(14, 22)).delay(4).drag(0.9F).alpha(0.5F, 0.1F, 0.4F).spin(c.rf(-0.04, 0.04), c.rf(0, 6.28)).dim().color(NIGHT);
        }
        shake(c, 0.3F, 5);
        if (dist(c) < 2.0) ScreenFx.flash(GOLD_PALE, 0.45F, 6);
    }

    /** 羽根 1 枚。lead = 羽柄を先にして真っ直ぐ飛ぶ(違えば回りながら舞う)。 */
    private static FxParticle featherOne(Ctx c, double x, double y, double z, double vx, double vy, double vz, float size, int life, int delay, boolean lead) {
        FxParticle p = c.add(ModParticles.FX_FEATHER.get(), x, y, z, vx, vy, vz).size(size, size * 0.9F).life(life).delay(delay).alpha(1F, 0.15F, 0.7F);
        if (lead) p.align(true);
        else p.spin(c.rf(-0.32, 0.32), c.rf(0, 6.28));
        if (c.rand.nextInt(10) < 7) p.dim();
        return p;
    }

    private static void featherWall(Ctx c) {
        float r = c.size;
        double[] gaps = MobFx.unpackGaps(c.color);
        double rad = Math.toRadians(c.yaw);
        double dx = -Math.sin(rad), dz = Math.cos(rad), sx = -dz, sz = dx;      // 進む向き・帯に沿う向き(サーバーの当たりと同じ決め方)
        double v = MobFx.STORM_SPEED, vis = MobFx.STORM_GAP - MobFx.STORM_GAP_VIS;
        int total = (int) Math.ceil(2 * r / v);
        for (int w = 0; w < total; w += 2) {
            double s = -r + v * w, half = Math.sqrt(Math.max(0, r * r - s * s));
            if (half < 1.5) continue;
            double ox = c.x + dx * s, oz = c.z + dz * s;
            // 羽根の壁: 低い所ほど濃い。大きさ・回り方・高さを揃えない
            int n = Math.max(3, (int) Math.round(half * 2 / 2.1));
            for (int i = 0; i < n; i++) {
                double l = c.r(-half, half);
                if (MobFx.inGap(l, gaps, vis)) continue;
                double back = c.r(-1.0, 0.9), h = 0.3 + Math.pow(c.rand.nextDouble(), 1.5) * 5.4;
                featherOne(c, ox + sx * l + dx * back, c.y + h, oz + sz * l + dz * back, dx * v + sx * c.r(-0.05, 0.05), c.r(-0.03, 0.05), dz * v + sz * c.r(-0.05, 0.05),
                        c.rf(0.55, 1.2), c.ri(12, 20), w + c.ri(0, 1), c.rand.nextInt(5) < 2);
            }
            // 隙間の縁: 明るい羽根が真っ直ぐ並ぶ(ここが抜け道、と形で読める)
            for (double g : gaps) {
                for (int side = -1; side <= 1; side += 2) {
                    double l = g + side * vis;
                    if (Math.abs(l) > half) continue;
                    c.add(ModParticles.FX_FEATHER.get(), ox + sx * l, c.y + c.r(0.4, 3.6), oz + sz * l, dx * v, 0, dz * v)
                            .size(0.8F, 0.7F).life(10).delay(w).alpha(1F, 0.1F, 0.7F).align(true);
                    if (w % 6 == 0) c.add(ModParticles.FX_MOTE.get(), ox + sx * l, c.y + c.r(0.2, 1.2), oz + sz * l, dx * v, 0.02, dz * v)
                            .size(0.16F, 0.05F).life(14).delay(w).alpha(1F, 0.1F, 0.6F).color(GOLD).glow();
                }
            }
            // 壁の厚み: 腰から上に淡い砂煙を薄く重ねる(羽根の後ろに面ができて、隙間が抜けて見える)
            if (w % 4 == 2) {
                int m = Math.max(1, (int) Math.round(half * 2 / 6));
                for (int i = 0; i < m; i++) {
                    double l = c.r(-half, half);
                    if (MobFx.inGap(l, gaps, vis + 0.6)) continue;
                    c.add(ModParticles.FX_PUFF.get(), ox + sx * l, c.y + c.r(1.2, 4.2), oz + sz * l, dx * v, c.r(-0.01, 0.02), dz * v)
                            .size(1.3F, c.rf(1.9, 2.6)).ease(0.6F).life(c.ri(14, 20)).delay(w).alpha(0.2F, 0.2F, 0.5F).spin(c.rf(-0.03, 0.03), c.rf(0, 6.28)).dim()
                            .color(c.rand.nextInt(3) == 0 ? UMBER : mix(CREAM, UMBER, 0.35F));
                }
            }
            // 足元を転がる土煙(暗い色)と、壁を追い越す風の筋
            if (w % 4 == 0) {
                int m = Math.max(1, (int) Math.round(half * 2 / 9));
                for (int i = 0; i < m; i++) {
                    double l = c.r(-half, half);
                    if (MobFx.inGap(l, gaps, vis)) continue;
                    c.add(ModParticles.FX_PUFF.get(), ox + sx * l, c.y + c.r(0.15, 0.5), oz + sz * l, dx * v * 0.9, c.r(0.0, 0.03), dz * v * 0.9)
                            .size(0.8F, c.rf(1.8, 2.6)).ease(0.6F).life(c.ri(16, 24)).delay(w).alpha(0.42F, 0.15F, 0.4F).spin(c.rf(-0.04, 0.04), c.rf(0, 6.28)).dim()
                            .color(c.rand.nextBoolean() ? UMBER : mix(UMBER, NIGHT, 0.6F));
                }
            }
            int k = Math.max(1, (int) Math.round(half / 7));
            for (int i = 0; i < k; i++) {
                double l = c.r(-half, half);
                if (MobFx.inGap(l, gaps, vis)) continue;
                c.add(ModParticles.FX_STREAK.get(), ox + sx * l - dx * 2.0, c.y + c.r(0.5, 4.5), oz + sz * l - dz * 2.0, dx * v * 2.2, 0, dz * v * 2.2)
                        .size(c.rf(0.5, 0.9), 0.3F).life(c.ri(6, 9)).delay(w).alpha(0.55F, 0.2F, 0.5F).align(false).color(CREAM);
            }
        }
    }

    private static void featherBurst(Ctx c) {
        float r = c.size;
        double rad = Math.toRadians(c.yaw);
        double dx = -Math.sin(rad), dz = Math.cos(rad);
        int n = Mth.clamp(Math.round(14 + r * 4), 14, 40);
        for (int i = 0; i < n; i++) {
            double a = rad + c.r(-0.9, 0.9), v = c.r(0.3, 0.95);
            featherOne(c, c.x + c.r(-r, r) * 0.4, c.y + c.r(-0.6, 1.2), c.z + c.r(-r, r) * 0.4, -Math.sin(a) * v, c.r(-0.05, 0.28), Math.cos(a) * v,
                    c.rf(0.5, 1.1), c.ri(20, 36), c.ri(0, 3), i % 4 == 0).drag(0.93F).grav(0.22F);
        }
        for (int i = 0; i < 9; i++) {
            double side = c.r(-r, r) * 0.7;
            c.add(ModParticles.FX_STREAK.get(), c.x - dz * side, c.y + c.r(-0.8, 1.4), c.z + dx * side, dx * c.r(1.0, 1.6), c.r(-0.02, 0.05), dz * c.r(1.0, 1.6))
                    .size(c.rf(0.6, 1.1), 0.3F).life(c.ri(6, 10)).delay(c.ri(0, 3)).drag(0.9F).alpha(0.7F, 0.1F, 0.5F).align(false).color(CREAM);
        }
        for (int i = 0; i < 5; i++) {
            c.add(ModParticles.FX_PUFF.get(), c.x + c.r(-r, r) * 0.4, c.y + c.r(-0.8, 0.6), c.z + c.r(-r, r) * 0.4, dx * c.r(0.15, 0.4), c.r(0.0, 0.05), dz * c.r(0.15, 0.4))
                    .size(0.7F, c.rf(1.6, 2.4)).ease(0.6F).life(c.ri(14, 22)).drag(0.9F).alpha(0.4F, 0.1F, 0.4F).spin(c.rf(-0.04, 0.04), c.rf(0, 6.28)).dim().color(mix(UMBER, NIGHT, 0.5F));
        }
        shake(c, 0.4F, 8);
    }

    private static void featherFall(Ctx c) {
        int ticks = Math.max(20, Math.round(c.yaw));
        float r = c.size;
        for (int w = 0; w < ticks; w += 2) {
            int n = w < ticks / 2 ? 3 : 1;                                   // だんだん減る
            for (int i = 0; i < n; i++) {
                double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
                c.add(ModParticles.FX_FEATHER.get(), c.x + Math.cos(a) * d, c.y + c.r(6, 13), c.z + Math.sin(a) * d, c.r(-0.03, 0.03), -c.r(0.05, 0.1), c.r(-0.03, 0.03))
                        .size(c.rf(0.4, 0.8), c.rf(0.4, 0.7)).life(c.ri(90, 150)).delay(w).alpha(1F, 0.08F, 0.8F).spin(c.rf(-0.08, 0.08), c.rf(0, 6.28)).solid(false).dim();
            }
        }
    }

    // ---- 流星(2026-11-25。星降りの大角羊のレイドの大技。絵は tools/gen_mob_fx.py の meteor・starburst)
    // 下調べ(2026-11-25 に Web で調査。考え方だけを借りる):
    // - 流星群の流星は、空の 1 点(放射点)から飛んで来るように見える(本当は平行に飛んでいて、遠近でそう見える)。→ 同じ波の流星は同じ向きから平行に落とす。
    // - 明るい流星は、通った後に光る筋(流星痕)を残す。長く残る物は上空の風で曲がり、ねじれる。→ 筋をその場に残し、少しずつ横へ流す。火球の筋は長く残してねじる。
    // - 火球は砕けることがあり、主な筋のそばへ欠片と火花を散らす。火球の残す光は橙に見えることがある。→ 金の火球は欠片を連れ、橙の筋を残す。
    // 作りの決まりは氷・炎と同じ(描いた形が主役・暗い色を混ぜる・揃えない・溜め → 頂点 → 余韻)。差し色は金の火球と、空に 1 つだけ混ぜる橙の星。
    public static final int STAR_VIOLET = 0x8A78FF, STAR_PALE = 0xDCE8FF, STAR_ORANGE = 0xFFB060, STAR_GOLD = 0xFFC860;

    private static void meteorFall(Ctx c, boolean big) {
        int ticks = big ? MobFx.FIREBALL_TICKS : MobFx.METEOR_TICKS;
        float r = c.size;
        double rad = Math.toRadians(c.yaw), el = Math.toRadians(big ? 64 : 56);
        double vx = -Math.sin(rad) * Math.cos(el), vz = Math.cos(rad) * Math.cos(el), vy = -Math.sin(el);      // 進む向き(斜め下)
        double far = big ? 36 : 27, sp = far / ticks;
        double sx = c.x - vx * far, sy = c.y - vy * far, sz = c.z - vz * far;
        int tint = big ? STAR_GOLD : c.color, deep = big ? 0x6A2410 : NIGHT, mid = big ? STAR_ORANGE : STAR_VIOLET;
        float hs = big ? 5.2F : 2.6F + c.rf(0, 0.9);
        // 頭: 描いた流星(進む向きへ頭を向ける)と、添える光
        c.add(ModParticles.FX_METEOR.get(), sx, sy, sz, vx * sp, vy * sp, vz * sp).size(hs, hs).life(ticks).alpha(1F, 0.15F, 1F).align(false).frames(big ? 1 : 0, big ? 1 : 0, 2);
        c.add(ModParticles.FX_MOTE.get(), sx, sy, sz, vx * sp, vy * sp, vz * sp).size(hs * 0.3F, hs * 0.36F).life(ticks).alpha(0.55F, 0.2F, 1F).color(tint).glow();
        // 光る筋(流星痕): 通った所に残り、ゆっくり横へ流れる。根元(空の高い所)から消えていく
        int step = big ? 2 : 3;
        double wx = c.r(-0.02, 0.02), wz = c.r(-0.02, 0.02);
        for (int w = step; w < ticks; w += step) {
            double px = sx + vx * sp * w, py = sy + vy * sp * w, pz = sz + vz * sp * w;
            FxParticle p = c.add(ModParticles.FX_MOTE.get(), px + c.r(-0.1, 0.1), py, pz + c.r(-0.1, 0.1), wx, 0, wz)
                    .size(c.rf(0.26, 0.46) * (big ? 1.8F : 1F), 0.06F).life(big ? c.ri(34, 56) : c.ri(14, 26)).delay(w).alpha(0.9F, 0F, 0.3F).color(w % (step * 2) == 0 ? mid : tint).glow();
            if (big) p.orbit(px + 0.25, pz, 0.12, 0.004);      // 火球の筋は、ねじれながらほどける
            if (w % (step * 3) == 0)
                c.add(ModParticles.FX_PUFF.get(), px, py, pz, wx, 0.005, wz).size(0.3F, big ? 1.3F : 0.8F).ease(0.6F).life(c.ri(16, 26)).delay(w).alpha(0.3F, 0.2F, 0.4F)
                        .spin(c.rf(-0.03, 0.03), c.rf(0, 6.28)).dim().color(deep);
        }
        // 着弾: 星が弾ける(光条 → 輪 → 破片 → 立ちのぼる星屑)
        int at = ticks;
        c.add(ModParticles.FX_STARBURST.get(), c.x, c.y + 0.7, c.z, 0, 0, 0).size(r * 0.7F, r * 1.5F).ease(0.4F).life(big ? 12 : 9).delay(at).alpha(1F, 0F, 0.7F).spin(0F, c.rf(-0.3, 0.3)).color(WHITE);
        c.add(ModParticles.FX_STARBURST.get(), c.x, c.y + 0.7, c.z, 0, 0, 0).size(r * 0.9F, r * 2.0F).ease(0.4F).life(big ? 14 : 10).delay(at).alpha(0.55F, 0F, 0.5F).spin(0F, c.rf(0.5, 1.0)).color(tint).glow();
        ring(c, c.x, c.y, c.z, r * 1.12F, 10, deep, 0.6F, at).dim();
        ring(c, c.x, c.y + 0.012, c.z, r, 8, big ? STAR_GOLD : STAR_PALE, 0.95F, at);
        c.add(ModParticles.FX_CRACK.get(), c.x, c.y, c.z, 0, 0, 0).size(r * 0.45F, r * 0.85F).ease(0.3F).life(big ? 90 : 50).delay(at).alpha(0.8F, 0F, 0.5F).color(SOOT).yaw(c.rf(0, 360)).dim();
        shards(c, c.x, c.y + 0.3, c.z, big ? 12 : 4, big ? 0.3 : 0.2, 0.42, big ? 0.18F : 0.13F, at);
        int n = big ? 14 : 5;
        for (int i = 0; i < n; i++) {
            double a = c.ang(), v = c.r(0.2, 0.5) * (big ? 1.4 : 1);
            c.add(ModParticles.FX_STREAK.get(), c.x, c.y + 0.3, c.z, Math.cos(a) * v, c.r(0.05, 0.35), Math.sin(a) * v)
                    .size(c.rf(0.3, 0.55), 0.15F).life(c.ri(5, 9)).delay(at).drag(0.86F).alpha(1F, 0F, 0.5F).align(false).color(i % 3 == 0 ? tint : STAR_PALE);
        }
        for (int i = 0; i < (big ? 4 : 2); i++) {
            double a = c.ang();
            c.add(ModParticles.FX_PUFF.get(), c.x + Math.cos(a) * r * 0.3, c.y + 0.2, c.z + Math.sin(a) * r * 0.3, Math.cos(a) * 0.06, c.r(0.02, 0.05), Math.sin(a) * 0.06)
                    .size(0.5F, c.rf(1.2, 1.8) * (big ? 1.5F : 1F)).ease(0.6F).life(c.ri(16, 26)).delay(at + 1).drag(0.9F).alpha(0.45F, 0.1F, 0.4F).spin(c.rf(-0.04, 0.04), c.rf(0, 6.28)).dim().color(deep);
        }
        // 余韻: 星屑がゆっくり立ちのぼる
        for (int i = 0; i < (big ? 16 : 4); i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble()) * 0.9;
            c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * d, c.y + c.r(0.1, 0.5), c.z + Math.sin(a) * d, 0, c.r(0.015, 0.05), 0)
                    .size(c.rf(0.05, 0.12), 0.03F).life(c.ri(24, 50)).delay(at + c.ri(2, 10)).alpha(1F, 0.15F, 0.5F).color(i % 4 == 0 ? tint : STAR_PALE).glow();
        }
        if (big) {
            // 火球: 白い光の柱が一瞬立ち、二重の輪が走り、橙の火の粉が残る
            beam(c, c.x, c.y, c.z, 9F, r * 0.5F, 0.08F, 7, STAR_PALE, 0.9F, at);
            ring(c, c.x, c.y + 0.02, c.z, r * 0.6F, 7, WHITE, 0.9F, at + 2);
            embers(c, c.x, c.y, c.z, 10, r * 0.8, 0.06, 30, at + 2);
        }
    }

    private static void starSky(Ctx c) {
        int ticks = Math.max(40, Math.round(c.yaw));
        float r = c.size;
        // 頭上に星が瞬き出す(ばらばらに現れ、大きさも明るさも揃えない。橙は 1 つだけ)。同じ星が何度も瞬く
        int n = Mth.clamp(Math.round(r * 1.3F), 16, 44);
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = r * 1.25 * Math.sqrt(c.rand.nextDouble()), h = 13 + c.r(0, 12);
            double x = c.x + Math.cos(a) * d, y = c.y + h, z = c.z + Math.sin(a) * d;
            float s = (float) (0.4 + Math.pow(c.rand.nextDouble(), 2.2) * 1.3);
            int col = i == 0 ? STAR_ORANGE : i % 5 == 0 ? STAR_VIOLET : i % 3 == 0 ? STAR_PALE : WHITE;
            if (i == 0) s = 1.8F;
            for (int t0 = c.ri(0, 36); t0 < ticks; t0 += c.ri(10, 34))
                c.add(ModParticles.FX_GLINT.get(), x, y, z, 0, 0, 0).size(s, s * 0.8F).life(c.ri(9, 16)).delay(t0).alpha(1F, 0.2F, 0.6F).color(col).glow();
        }
        // 終わった後、星屑がゆっくり降る(余韻)
        for (int i = 0; i < Mth.clamp(Math.round(r * 2F), 20, 70); i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * d, c.y + c.r(3, 10), c.z + Math.sin(a) * d, c.r(-0.01, 0.01), -c.r(0.03, 0.07), c.r(-0.01, 0.01))
                    .size(c.rf(0.05, 0.13), 0.03F).life(c.ri(50, 90)).delay(ticks + c.ri(0, 40)).alpha(1F, 0.15F, 0.6F).color(i % 6 == 0 ? STAR_GOLD : i % 2 == 0 ? STAR_PALE : c.color).glow();
        }
        if (dist(c) < r + SCREEN_RANGE) ScreenFx.dim(0.55F, ticks);
    }

    /** 星座の鎖が結ばれる: 錨の頂から人へ、線の上に星が順に灯る(間は揃えない)。 */
    private static void starChain(Ctx c) {
        double rad = Math.toRadians(c.yaw), dx = -Math.sin(rad), dz = Math.cos(rad);
        float len = c.size;
        double s = 0;
        for (int i = 0; s < len && i < 24; i++) {
            double x = c.x + dx * s, z = c.z + dz * s, y = c.y - 1.9 * Math.min(1.0, s / len);
            c.add(ModParticles.FX_STARBURST.get(), x, y, z, 0, 0, 0).size(0.18F, c.rf(0.3, 0.6)).ease(0.5F).life(c.ri(7, 11)).delay(i).alpha(1F, 0F, 0.6F).color(i == 0 ? STAR_ORANGE : i % 3 == 0 ? c.color : WHITE).glow();
            s += c.r(0.45, 1.1);
        }
        glints(c, c.x, c.y, c.z, 4, 0.5, STAR_ORANGE, 0.5F);
    }

    // ---- プレイヤーの強化(2026-11-25。combat/buff/BuffFx。client/fx/BuffFxClient から呼ぶ)
    // 攻撃ではないので短く小さく: 受けた瞬間は 1 秒足らず、体を隠さない(足元と体の周りに置き、顔の前は空ける)。オーラは少ない粒を間を空けて出す。
    // 見た目で何の強化か分かる形にする: 力 = 足元から噴く炎、守り = 体の周りに嵌まる六角の盾板、速さ = 体を巻いて後ろへ流れる風、気 = 頭上から降りる青い輪。
    public static final int HASTE_DEEP = 0x1E5A4E, SPIRIT_DEEP = 0x18245E, GUARD_DEEP = 0x5A4826;

    private static Ctx ctxAt(double x, double y, double z, float size, int color) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? null : new Ctx(mc, mc.level, mc.level.random, x, y, z, 0F, size, color);
    }

    /** 強化を受けた瞬間。look = BuffFx.Look の番号(0 力・1 守り・2 速さ・3 気)、それ以外 = 色だけの光。h = 体の高さ。 */
    public static void buffBurst(double x, double y, double z, float h, int look, int color) {
        Ctx c = ctxAt(x, y, z, 1F, color);
        if (c == null) return;
        switch (look) {
            case 0 -> {
                // 力: 足元の輪 → 低い炎が体を囲んで噴く(高さを揃えない)→ 火の粉が昇る。暗い煙を少し
                ring(c, x, y, z, 1.5F, 9, SOOT, 0.5F, 0).dim();
                ring(c, x, y + 0.012, z, 1.3F, 7, color, 0.95F, 0);
                for (int i = 0; i < 7; i++) {
                    double a = Math.PI * 2 * i / 7 + c.r(-0.3, 0.3), d = 0.75 + c.r(-0.1, 0.25);
                    float hh = h * c.rf(0.5, 1.25);
                    for (int f = 0; f < 4; f++)        // 同じ所で 4 回ゆらめく(だんだん低く)
                        c.add(ModParticles.FX_FIRE.get(), x + Math.cos(a) * d + c.r(-0.08, 0.08), y, z + Math.sin(a) * d + c.r(-0.08, 0.08), 0, 0, 0).spike(hh * (1F - 0.2F * f), hh * 0.24F)
                                .rise(0.3F, 0.55F, f == 0 ? 0.2F : 0F).lean((float) Math.cos(a) * 0.12F, (float) Math.sin(a) * 0.12F).life(c.ri(7, 10)).delay(1 + i % 3 + f * 5).alpha(1F, 0F, 0.7F);
                }
                ring(c, x, y + 0.02, z, 1.9F, 8, mix(color, WHITE, 0.4F), 0.7F, 7);
                c.add(ModParticles.FX_STARBURST.get(), x, y + h * 0.55, z, 0, 0, 0).size(0.5F, 1.5F).ease(0.4F).life(9).delay(2).alpha(0.85F, 0F, 0.6F).color(mix(color, WHITE, 0.5F)).glow();
                for (int i = 0; i < 5; i++) {            // 体の脇を昇る炎の舌
                    double a = c.ang();
                    c.add(ModParticles.FX_FLAME.get(), x + Math.cos(a) * 0.5, y + c.r(0.1, h * 0.4), z + Math.sin(a) * 0.5, 0, c.r(0.05, 0.09), 0)
                            .size(0.22F, 0.5F).life(c.ri(12, 18)).delay(3 + i * 3).alpha(0.9F, 0.1F, 0.5F).color(i % 2 == 0 ? color : mix(color, WHITE, 0.45F));
                }
                embers(c, x, y, z, 12, 0.8, 0.09, 22, 3);
                embers(c, x, y, z, 10, 0.9, 0.07, 26, 12);
            }
            case 1 -> {
                // 守り: 足元の輪 → 六角の盾板が外から嵌まる(大きさを揃えない。弾んで止まり、薄れる)→ 縁のきらめき
                ring(c, x, y, z, 1.4F, 10, GUARD_DEEP, 0.55F, 0).dim();
                ring(c, x, y + 0.012, z, 1.2F, 8, color, 0.9F, 0);
                double a0 = c.ang();
                for (int i = 0; i < 7; i++) {
                    double a = a0 + Math.PI * 2 * i / 7 + c.r(-0.12, 0.12), d = 1.0, py = y + h * (0.25 + 0.5 * ((i * 2) % 3) / 2.0) + c.r(-0.08, 0.08);
                    float s = i % 3 == 0 ? 0.52F : c.rf(0.3, 0.42);
                    c.add(ModParticles.FX_WARD.get(), x + Math.cos(a) * (d + 0.5), py, z + Math.sin(a) * (d + 0.5), -Math.cos(a) * 0.12, 0, -Math.sin(a) * 0.12)
                            .size(s * 0.5F, s).ease(0.2F).life(26 + c.ri(0, 6)).delay(i).drag(0.7F).alpha(0.95F, 0.08F, 0.7F).color(i % 3 == 0 ? mix(color, WHITE, 0.4F) : color);
                    c.add(ModParticles.FX_GLINT.get(), x + Math.cos(a) * (d + 0.08), py + s * 0.6, z + Math.sin(a) * (d + 0.08), 0, 0, 0)
                            .size(0.22F, 0.12F).life(6).delay(i + 7).alpha(1F, 0F, 0.6F).color(WHITE);        // 嵌まった時のきらめき
                    c.add(ModParticles.FX_WARD.get(), x + Math.cos(a) * (d + 0.5), py, z + Math.sin(a) * (d + 0.5), -Math.cos(a) * 0.12, 0, -Math.sin(a) * 0.12)
                            .size(s * 0.56F, s * 1.1F).ease(0.2F).life(26).delay(i).drag(0.7F).alpha(0.45F, 0.08F, 0.7F).color(GUARD_DEEP).dim();
                }
                glints(c, x, y + h * 0.5, z, 5, 0.9, mix(color, WHITE, 0.5F), 0.3F);
                puffs(c, x, y, z, 4, 0.3, 0.8, 0.05, 0.03, DUST, 0.4F, 0.4F);
            }
            case 2 -> {
                // 速さ: 風の筋が体を巻いて昇り、足元から外へ風が走る
                ring(c, x, y, z, 1.6F, 8, HASTE_DEEP, 0.45F, 0).dim();
                ring(c, x, y + 0.012, z, 1.9F, 6, color, 0.85F, 0);
                ring(c, x, y + 0.02, z, 2.6F, 8, mix(color, WHITE, 0.5F), 0.6F, 6);
                for (int i = 0; i < 16; i++) {
                    double a = c.ang(), d = c.r(0.55, 0.95);
                    c.add(ModParticles.FX_WIND.get(), x + Math.cos(a) * d, y + c.r(0.0, h * 0.6), z + Math.sin(a) * d, 0, c.r(0.05, 0.12), 0)
                            .size(c.rf(0.4, 0.6), c.rf(0.7, 1.0)).life(c.ri(14, 20)).delay(c.ri(0, 12)).alpha(0.9F, 0.2F, 0.6F).spin(0.4F, c.rf(0, 6.28)).orbit(x, z, 0.5, 0.01)
                            .color(i % 3 == 0 ? mix(color, WHITE, 0.6F) : color);
                }
                for (int i = 0; i < 7; i++) {
                    double a = c.ang(), v = c.r(0.3, 0.55);
                    c.add(ModParticles.FX_STREAK.get(), x, y + c.r(0.1, 0.5), z, Math.cos(a) * v, 0.01, Math.sin(a) * v)
                            .size(c.rf(0.3, 0.5), 0.15F).life(c.ri(5, 8)).delay(1).drag(0.84F).alpha(0.9F, 0F, 0.5F).align(false).color(mix(color, WHITE, 0.5F));
                }
                puffs(c, x, y, z, 3, 0.4, 0.9, 0.09, 0.02, HASTE_DEEP, 0.4F, 0.3F);
            }
            case 3 -> {
                // 気: 頭上から細い輪が 3 つ、間を揃えずに降りて体へ絞られる → 胸に小さな光 → 青い粒が昇る
                for (int i = 0; i < 3; i++) {
                    float s = 1.0F - 0.22F * i;
                    c.add(ModParticles.FX_HALO.get(), x, y + h * 1.25 - i * 0.1, z, 0, -0.07 - 0.02 * i, 0).size(s, s * 0.45F).ease(0.7F).life(13 + i * 2).delay(i * 4 + (i == 2 ? 1 : 0))
                            .alpha(0.9F, 0.15F, 0.6F).color(i == 1 ? mix(color, WHITE, 0.5F) : color);
                }
                ring(c, x, y, z, 1.2F, 12, SPIRIT_DEEP, 0.5F, 6).dim();
                ring(c, x, y + 0.012, z, 1.0F, 10, color, 0.8F, 6);
                c.add(ModParticles.FX_STARBURST.get(), x, y + h * 0.6, z, 0, 0, 0).size(0.2F, 0.7F).ease(0.5F).life(8).delay(12).alpha(0.7F, 0F, 0.6F).color(mix(color, WHITE, 0.6F)).glow();
                for (int i = 0; i < 10; i++) {
                    double a = c.ang(), d = c.r(0.3, 0.8);
                    c.add(ModParticles.FX_MOTE.get(), x + Math.cos(a) * d, y + c.r(0.1, h * 0.6), z + Math.sin(a) * d, 0, c.r(0.03, 0.07), 0)
                            .size(c.rf(0.06, 0.12), 0.03F).life(c.ri(18, 30)).delay(8 + c.ri(0, 8)).alpha(1F, 0.2F, 0.6F).color(i % 3 == 0 ? WHITE : color).glow();
                }
            }
            default -> {
                // 色だけの光(薬・料理など): 足元の輪と、巻いて昇るきらめき
                ring(c, x, y, z, 1.2F, 9, mix(color, SOOT, 0.6F), 0.5F, 0).dim();
                ring(c, x, y + 0.012, z, 1.0F, 7, color, 0.85F, 0);
                for (int i = 0; i < 7; i++) {
                    double a = Math.PI * 2 * i / 7;
                    c.add(ModParticles.FX_GLINT.get(), x + Math.cos(a) * 0.7, y + 0.2 + i * h * 0.12, z + Math.sin(a) * 0.7, 0, 0.02, 0)
                            .size(c.rf(0.18, 0.3), 0.14F).life(c.ri(8, 12)).delay(i * 2).alpha(1F, 0.1F, 0.6F).orbit(x, z, 0.25, -0.01).color(i % 2 == 0 ? color : mix(color, WHITE, 0.6F));
                }
            }
        }
    }

    /** 強化がかかっている間のオーラ(毎 tick 呼ぶ。出す間は中で決める)。low = 自分を一人称で見ている時(視界を塞がないよう、足元だけ)。 */
    public static void buffAura(double x, double y, double z, float h, int look, int color, int tick, boolean low) {
        Ctx c = ctxAt(x, y, z, 1F, color);
        if (c == null) return;
        float top = low ? 0.5F : h;
        switch (look) {
            case 0 -> {
                if (tick % 2 == 0) {
                    double a = c.ang(), d = c.r(0.3, 0.55);
                    c.add(ModParticles.FX_EMBER.get(), x + Math.cos(a) * d, y + c.r(0.1, top * 0.8), z + Math.sin(a) * d, c.r(-0.01, 0.01), c.r(0.03, 0.07), c.r(-0.01, 0.01))
                            .size(c.rf(0.07, 0.13), 0.04F).life(c.ri(14, 24)).alpha(1F, 0.1F, 0.6F);
                }
                if (tick % 5 == 3) {
                    double a = c.ang();
                    c.add(ModParticles.FX_FLAME.get(), x + Math.cos(a) * 0.5, y + 0.05, z + Math.sin(a) * 0.5, 0, 0.045, 0)
                            .size(0.2F, c.rf(0.36, 0.5)).life(c.ri(10, 15)).alpha(0.85F, 0.1F, 0.5F).color(tick % 15 == 3 ? mix(color, WHITE, 0.5F) : color);
                }
                if (tick % 22 == 9) {
                    double a = c.ang();
                    float hh = Math.max(0.5F, top * c.rf(0.3, 0.5));
                    c.add(ModParticles.FX_FIRE.get(), x + Math.cos(a) * 0.6, y, z + Math.sin(a) * 0.6, 0, 0, 0).spike(hh, hh * 0.24F).rise(0.3F, 0.55F, 0.15F).life(9).alpha(0.9F, 0F, 0.7F);
                }
            }
            case 1 -> {
                if (tick % 7 == 5) {
                    double a = c.ang();
                    c.add(ModParticles.FX_WARD.get(), x + Math.cos(a) * 0.9, y + c.r(0.2, Math.max(0.3, top * 0.85)), z + Math.sin(a) * 0.9, 0, 0, 0)
                            .size(0.22F, c.rf(0.3, 0.42)).ease(0.3F).life(c.ri(14, 20)).alpha(0.8F, 0.2F, 0.55F).color(tick % 21 == 5 ? mix(color, WHITE, 0.4F) : color);
                }
                if (tick % 9 == 0) {
                    double a = c.ang(), d = c.r(0.4, 0.8);
                    c.add(ModParticles.FX_MOTE.get(), x + Math.cos(a) * d, y + 0.05, z + Math.sin(a) * d, 0, c.r(0.015, 0.03), 0).size(0.07F, 0.03F).life(c.ri(16, 24)).alpha(0.9F, 0.2F, 0.6F).color(color);
                }
            }
            case 2 -> {
                if (tick % 3 == 0) {
                    double a = c.ang(), d = c.r(0.45, 0.7);
                    c.add(ModParticles.FX_WIND.get(), x + Math.cos(a) * d, y + c.r(0.05, Math.max(0.2, top * 0.6)), z + Math.sin(a) * d, 0, c.r(0.02, 0.05), 0)
                            .size(0.3F, c.rf(0.45, 0.62)).life(c.ri(9, 13)).alpha(0.8F, 0.25F, 0.5F).spin(0.4F, c.rf(0, 6.28)).orbit(x, z, 0.45, 0.0).color(tick % 9 == 0 ? mix(color, WHITE, 0.5F) : color);
                }
            }
            case 3 -> {
                if (tick % 3 == 0) {
                    double a = c.ang(), d = c.r(0.3, 0.65);
                    c.add(ModParticles.FX_MOTE.get(), x + Math.cos(a) * d, y + c.r(0.05, Math.max(0.2, top * 0.7)), z + Math.sin(a) * d, 0, c.r(0.02, 0.045), 0)
                            .size(c.rf(0.07, 0.13), 0.03F).life(c.ri(18, 28)).alpha(1F, 0.2F, 0.6F).color(tick % 9 == 0 ? WHITE : color).glow();
                }
                if (tick % 24 == 10) c.add(ModParticles.FX_HALO.get(), x, y + 0.08, z, 0, 0.02, 0).size(0.6F, 1.1F).ease(0.6F).life(18).alpha(0.75F, 0.2F, 0.5F).color(color);
            }
            default -> { }
        }
    }

    // ---- 願いの一撃(2026-11-25。デザリアの武具型: 宿った武器の通常攻撃とスキルの当たり。combat/hit/HitFeel から)
    // 打撃の演出なので短く(長くても 1 秒足らず)、相手を隠さない(粒は外へ逃がす)。願いごとに「形」を変える(色だけの違いにしない):
    // 斬 = 斜めに交わる 2 本の切れ目 / 不屈 = 弾けて宙に残る燠火 / 守 = 割れて飛ぶ六角の盾板 / 自由 = 相手を吹き抜ける風 /
    // 絆 = 舞い散る花びら / 探求 = 締まる四角の照準と直角の線 / 富 = 跳ねる硬貨 / 支配 = 一点へ吸い込まれる闇(これだけ内向き)。
    // 連打でも重くならない数にする(1 発 10〜18 粒)。大きさ size は HitFeel.wishHitSize(段階で大きくなる)。
    private static void wishHit(Ctx c) {
        com.mmmo.desaria.Wish[] all = com.mmmo.desaria.Wish.values();
        com.mmmo.desaria.Wish w = all[Math.floorMod(c.color, all.length)];
        int col = w.color(), hot = mix(col, WHITE, 0.6F), deep = mix(col, SOOT, 0.7F);
        float s = c.size;
        double rad = Math.toRadians(c.yaw), fx = -Math.sin(rad), fz = Math.cos(rad), sx = -fz, sz = fx;      // 打った人の前・右
        double x = c.x, y = c.y, z = c.z;
        switch (w) {
            case STRIKE -> {
                // 斜めに交わる 2 本の切れ目(片方が長い)。切れ目に沿って火花が走り、濃い筋が 1 本残る
                float tilt = c.rf(0.5, 1.0) * (c.rand.nextBoolean() ? 1 : -1);
                c.add(ModParticles.FX_STARBURST.get(), x, y, z, 0, 0, 0).size(s * 0.5F, s * 1.5F).ease(0.35F).life(7).alpha(1F, 0F, 0.6F).spin(0F, tilt).color(hot);
                c.add(ModParticles.FX_STARBURST.get(), x, y, z, 0, 0, 0).size(s * 0.6F, s * 1.8F).ease(0.35F).life(9).alpha(0.6F, 0F, 0.5F).spin(0F, tilt).color(col).glow();
                for (int k = -1; k <= 1; k += 2) {
                    for (int i = 0; i < 5; i++) {
                        double v = c.r(0.25, 0.6) * s, up = Math.sin(tilt) * k;
                        c.add(ModParticles.FX_STREAK.get(), x, y, z, sx * v * k * Math.cos(tilt), v * up + c.r(-0.04, 0.04), sz * v * k * Math.cos(tilt))
                                .size(c.rf(0.3, 0.55) * s, 0.12F).life(c.ri(5, 8)).drag(0.82F).alpha(1F, 0F, 0.5F).align(false).color(i == 0 ? deep : i % 2 == 0 ? col : hot);
                    }
                }
            }
            case TENACITY -> {
                // 弾けて、宙に残って燻る燠火。小さな炎の舌と熱い輪
                c.add(ModParticles.FX_STARBURST.get(), x, y, z, 0, 0, 0).size(s * 0.3F, s * 0.9F).ease(0.4F).life(6).alpha(0.9F, 0F, 0.6F).spin(0F, c.rf(0, 1.5)).color(hot).glow();
                for (int i = 0; i < 12; i++) {
                    double a = c.ang(), v = c.r(0.1, 0.34) * s;
                    c.add(ModParticles.FX_EMBER.get(), x, y, z, Math.cos(a) * v, c.r(-0.05, 0.22) * s, Math.sin(a) * v)
                            .size(c.rf(0.07, 0.15) * s, 0.04F).life(c.ri(16, 30)).drag(0.84F).grav(0.12F).alpha(1F, 0F, 0.5F);
                }
                for (int i = 0; i < 3; i++)
                    c.add(ModParticles.FX_FLAME.get(), x + c.r(-0.2, 0.2) * s, y + c.r(-0.2, 0.1) * s, z + c.r(-0.2, 0.2) * s, 0, c.r(0.04, 0.08), 0)
                            .size(0.18F * s, c.rf(0.34, 0.48) * s).life(c.ri(8, 12)).delay(i).alpha(0.9F, 0F, 0.5F).color(i == 0 ? hot : col);
                for (int i = 0; i < 3; i++) {        // 暗い色: 黒く焦げた欠片が落ちる
                    double a = c.ang(), v = c.r(0.06, 0.16) * s;
                    c.add(ModParticles.FX_CHUNK.get(), x, y, z, Math.cos(a) * v, c.r(0.05, 0.15) * s, Math.sin(a) * v)
                            .size(0.06F * s, 0.05F * s).life(c.ri(12, 18)).grav(1.0F).drag(0.96F).alpha(1F, 0F, 0.7F).spin(c.rf(-0.4, 0.4), c.rf(0, 6.28)).dim().color(SOOT);
                }
            }
            case GUARD -> {
                // 六角の盾板が一瞬現れて、割れて外へ飛ぶ(大 1 枚と小さい板)
                c.add(ModParticles.FX_WARD.get(), x, y, z, 0, 0, 0).size(s * 0.35F, s * 0.75F).ease(0.3F).life(7).alpha(1F, 0F, 0.6F).color(hot);
                c.add(ModParticles.FX_WARD.get(), x, y, z, 0, 0, 0).size(s * 0.4F, s * 0.85F).ease(0.3F).life(7).alpha(0.45F, 0F, 0.6F).color(deep).dim();
                for (int i = 0; i < 6; i++) {
                    double a = c.ang(), v = c.r(0.12, 0.3) * s, up = c.r(-0.12, 0.2) * s;
                    c.add(ModParticles.FX_WARD.get(), x, y, z, (sx * Math.cos(a) + fx * 0.3) * v, up, (sz * Math.cos(a) + fz * 0.3) * v)
                            .size(c.rf(0.12, 0.24) * s, 0.06F * s).life(c.ri(9, 14)).delay(3).drag(0.86F).grav(0.3F).alpha(0.95F, 0F, 0.6F).spin(c.rf(-0.3, 0.3), c.rf(0, 6.28)).color(i % 3 == 0 ? hot : col);
                }
                glints(c, x, y, z, 3, 0.4 * s, hot, 0.3F * s);
            }
            case FREEDOM -> {
                // 風が相手を吹き抜ける: 打った向きへ流れる長い筋と、回りながら抜ける風の弧
                for (int i = 0; i < 7; i++) {
                    double side = c.r(-0.5, 0.5) * s, hy = c.r(-0.4, 0.4) * s, v = c.r(0.5, 0.9) * s;
                    c.add(ModParticles.FX_STREAK.get(), x + sx * side - fx * 0.6 * s, y + hy, z + sz * side - fz * 0.6 * s, fx * v, c.r(-0.02, 0.04), fz * v)
                            .size(c.rf(0.4, 0.8) * s, 0.2F).life(c.ri(5, 8)).delay(i % 3).drag(0.9F).alpha(0.9F, 0.1F, 0.5F).align(false).color(i % 3 == 0 ? hot : col);
                }
                for (int i = 0; i < 4; i++)
                    c.add(ModParticles.FX_WIND.get(), x + c.r(-0.3, 0.3) * s, y + c.r(-0.3, 0.3) * s, z + c.r(-0.3, 0.3) * s, fx * 0.14 * s, 0.03, fz * 0.14 * s)
                            .size(0.3F * s, c.rf(0.55, 0.8) * s).life(c.ri(8, 12)).delay(i).alpha(0.85F, 0.15F, 0.6F).spin(0.5F, c.rf(0, 6.28)).color(i == 0 ? hot : col);
                c.add(ModParticles.FX_PUFF.get(), x + fx * 0.4 * s, y, z + fz * 0.4 * s, fx * 0.1, 0.01, fz * 0.1).size(0.3F * s, 0.9F * s).ease(0.6F).life(12).alpha(0.25F, 0.2F, 0.4F).dim().color(deep);
            }
            case BOND -> {
                // 花びらが弾けて舞い散る(回りながら、ゆっくり落ちる)。真ん中に小さな光
                c.add(ModParticles.FX_STARBURST.get(), x, y, z, 0, 0, 0).size(s * 0.25F, s * 0.8F).ease(0.4F).life(6).alpha(0.85F, 0F, 0.6F).spin(0F, 0.78F).color(hot).glow();
                for (int i = 0; i < 12; i++) {
                    double a = c.ang(), v = c.r(0.08, 0.26) * s;
                    c.add(ModParticles.FX_PETAL.get(), x, y, z, Math.cos(a) * v, c.r(0.0, 0.2) * s, Math.sin(a) * v)
                            .size(c.rf(0.1, 0.2) * s, c.rf(0.08, 0.16) * s).life(c.ri(18, 32)).drag(0.86F).grav(0.1F).alpha(1F, 0F, 0.6F).spin(c.rf(-0.25, 0.25), c.rf(0, 6.28))
                            .color(i % 4 == 0 ? WHITE : i % 4 == 1 ? deep : i % 2 == 0 ? col : hot);
                }
            }
            case INQUIRY -> {
                // 締まる四角の照準と、直角に折れて伸びる線。小さな四角が散る(丸も光条も使わない)
                c.add(ModParticles.FX_GLYPH.get(), x, y, z, 0, 0, 0).size(s * 0.75F, s * 0.6F).life(10).alpha(1F, 0F, 0.75F).color(hot);
                c.add(ModParticles.FX_GLYPH.get(), x, y, z, 0, 0, 0).size(s * 0.95F, s * 0.8F).life(12).alpha(0.5F, 0F, 0.6F).spin(0F, 0.785F).color(col).glow();
                c.add(ModParticles.FX_GLYPH.get(), x, y, z, 0, 0, 0).size(s * 0.8F, s * 0.66F).life(10).alpha(0.4F, 0F, 0.7F).color(deep).dim();
                for (int i = 0; i < 6; i++) {
                    boolean horiz = i % 2 == 0;
                    double v = c.r(0.2, 0.4) * s * (c.rand.nextBoolean() ? 1 : -1);
                    c.add(ModParticles.FX_CHUNK.get(), x, y, z, horiz ? sx * v : 0, horiz ? 0 : v, horiz ? sz * v : 0)
                            .size(0.06F * s, 0.05F * s).life(c.ri(7, 11)).delay(2).drag(0.84F).alpha(1F, 0F, 0.6F).color(i % 3 == 0 ? hot : col);
                }
            }
            case WEALTH -> {
                // 硬貨が跳ねて落ちる。金の輪ときらめき
                c.add(ModParticles.FX_STARBURST.get(), x, y, z, 0, 0, 0).size(s * 0.3F, s * 0.9F).ease(0.4F).life(6).alpha(0.9F, 0F, 0.6F).color(GOLD_PALE).glow();
                for (int i = 0; i < 8; i++) {
                    double a = c.ang(), v = c.r(0.08, 0.2) * s;
                    c.add(ModParticles.FX_COIN.get(), x, y, z, Math.cos(a) * v, c.r(0.12, 0.3) * s, Math.sin(a) * v)
                            .size(c.rf(0.1, 0.17) * s, 0.1F * s).life(c.ri(16, 26)).grav(1.1F).drag(0.98F).alpha(1F, 0F, 0.8F).spin(c.rf(-0.4, 0.4), c.rf(0, 6.28)).solid(false);
                }
                glints(c, x, y, z, 4, 0.5 * s, GOLD_PALE, 0.28F * s);
                c.add(ModParticles.FX_HALO.get(), x, y, z, 0, 0, 0).size(s * 0.3F, s * 0.9F).ease(0.5F).life(8).alpha(0.7F, 0F, 0.5F).color(GOLD_DEEP).dim();
            }
            case DOMINION -> {
                // 闇が一点へ吸い込まれる(外から内へ。輪も縮む)。最後に小さな紫の光
                c.add(ModParticles.FX_HALO.get(), x, y, z, 0, 0, 0).size(s * 1.1F, s * 0.15F).ease(0.6F).life(8).alpha(0.9F, 0.2F, 0.8F).color(deep).dim();
                c.add(ModParticles.FX_HALO.get(), x, y, z, 0, 0, 0).size(s * 0.9F, s * 0.1F).ease(0.6F).life(7).delay(1).alpha(0.8F, 0.2F, 0.8F).color(col);
                for (int i = 0; i < 10; i++) {
                    double a = c.ang(), el = c.r(-0.6, 0.6), d = c.r(0.7, 1.2) * s, v = d / 7.0;
                    double ox = Math.cos(a) * Math.cos(el), oy = Math.sin(el), oz = Math.sin(a) * Math.cos(el);
                    c.add(ModParticles.FX_STREAK.get(), x + ox * d, y + oy * d, z + oz * d, -ox * v, -oy * v, -oz * v)
                            .size(c.rf(0.3, 0.5) * s, 0.08F).life(7).delay(i % 3).alpha(0.95F, 0.2F, 0.7F).align(false).color(i % 3 == 0 ? col : deep);
                }
                c.add(ModParticles.FX_PUFF.get(), x, y, z, 0, 0, 0).size(0.7F * s, 0.2F * s).ease(0.7F).life(9).alpha(0.5F, 0.2F, 0.6F).dim().color(SOOT);
                c.add(ModParticles.FX_STARBURST.get(), x, y, z, 0, 0, 0).size(s * 0.15F, s * 0.6F).ease(0.5F).life(5).delay(7).alpha(0.9F, 0F, 0.5F).color(hot).glow();
            }
        }
    }

    // ---- 飛ぶ目と眠り(2026-11-26。仮面の大梟の目と眠りの仮面。サーバーは mob/kinds/MaskOwl・mob/status/Drowse)

    /** 飛ぶ目: 仮面から閉じたまま尾を引いて飛び、着くと見開いて浮かび、左右を見回す。最後は閉じて薄れる(途中で替われば EYE_DRONE_SHUT が消す)。 */
    private static void eyeDrone(Ctx c) {
        int life = Math.max(30, c.color), fly = com.mmmo.mob.kinds.MaskOwl.EYE_FLY;
        net.minecraft.world.phys.Vec3 dir = net.minecraft.world.phys.Vec3.directionFromRotation(0, c.yaw);
        double sx = c.x, sy = c.y + com.mmmo.mob.kinds.MaskOwl.EYE_FROM, sz = c.z;
        double ex = c.x + dir.x * c.size, ey = c.y + com.mmmo.mob.kinds.MaskOwl.EYE_UP, ez = c.z + dir.z * c.size;
        float s = 1.1F;
        c.add(ModParticles.FX_EYE.get(), sx, sy, sz, (ex - sx) / fly, (ey - sy) / fly, (ez - sz) / fly).size(s * 0.5F, s).life(fly).alpha(1F, 0F, 1F).frames(0, 0, EYE_FRAMES);
        for (int k = 0; k < fly; k += 2) {
            double t = k / (double) fly;
            c.add(ModParticles.FX_MOTE.get(), sx + (ex - sx) * t, sy + (ey - sy) * t, sz + (ez - sz) * t, 0, 0, 0)
                    .size(c.rf(0.18, 0.3), 0.05F).life(c.ri(8, 12)).delay(k).alpha(0.9F, 0.1F, 0.6F).color(k % 4 == 0 ? GOLD : NIGHT).glow();
        }
        eyePart(c, ex, ey, ez, s, s * 1.05F, 1, 4, fly, 6).ease(0.5F);
        int t = fly + 6;
        boolean right = c.rand.nextBoolean();
        while (t < life - 8) {
            int len = Math.min(40, life - 8 - t);
            eyePart(c, ex, ey, ez, s * 1.05F, s * 1.05F, right ? 4 : 7, right ? 7 : 4, t, len);
            right = !right;
            t += len;
        }
        eyePart(c, ex, ey, ez, s * 1.05F, s * 0.8F, 8, 9, life - 8, 8).alpha(1F, 0F, 0.3F);
        c.add(ModParticles.FX_MOTE.get(), ex, ey, ez, 0, 0, 0).size(s * 0.75F, s * 0.7F).life(life - fly).delay(fly).alpha(0.28F, 0.05F, 0.9F).color(GOLD).glow();
        for (int i = 0; i < 4; i++)
            c.add(ModParticles.FX_GLINT.get(), ex + c.r(-0.5, 0.5), ey + c.r(-0.4, 0.4), ez + c.r(-0.5, 0.5), 0, 0, 0)
                    .size(c.rf(0.4, 0.7), 0.2F).life(c.ri(5, 8)).delay(fly).alpha(1F, 0F, 0.6F).color(GOLD_PALE).glow();
    }

    private static void eyeDroneShut(Ctx c) {
        FxParticle.cancelGroup(GROUP_EYES);
        eyePart(c, c.x, c.y, c.z, 1.15F, 1.1F, 8, 9, 0, 6);
        eyePart(c, c.x, c.y, c.z, 1.1F, 0.7F, 9, 9, 6, c.ri(10, 16)).alpha(1F, 0F, 0.2F);
        motes(c, c.x, c.y, c.z, 6, 0.4, 0.02, 0.01, NIGHT, 0.2F, 18);
    }

    /** 飛ぶ目の光線: 目が睨み、目から線の先の地面へ斜めに光が落ち、線に沿って焦げる。 */
    private static void eyeRay(Ctx c) {
        net.minecraft.world.phys.Vec3 dir = net.minecraft.world.phys.Vec3.directionFromRotation(0, c.yaw);
        double drop = Math.max(0.5, c.color / 10.0);
        double gx = c.x + dir.x * c.size, gy = c.y - drop, gz = c.z + dir.z * c.size;
        float h = (float) drop, lx = (float) ((c.x - gx) / drop), lz = (float) ((c.z - gz) / drop);
        eyePart(c, c.x, c.y, c.z, 1.1F, 1.5F, 10, 10, 0, 3).ease(0.4F);
        eyePart(c, c.x, c.y, c.z, 1.5F, 1.4F, 11, 11, 3, 3);
        eyePart(c, c.x, c.y, c.z, 1.4F, 1.15F, 12, 12, 6, 6).alpha(1F, 0F, 0.3F);
        c.add(ModParticles.FX_BEAM.get(), gx, gy, gz, 0, 0, 0).spike(h, 1F).size(0.45F, 0.06F).life(7).delay(2).alpha(0.75F, 0.15F, 0.6F).color(EYE_RED).lean(lx, lz).glow();
        c.add(ModParticles.FX_BEAM.get(), gx, gy, gz, 0, 0, 0).spike(h, 1F).size(0.18F, 0.03F).life(6).delay(2).alpha(1F, 0.15F, 0.6F).color(GOLD_PALE).lean(lx, lz).glow();
        double len = Math.hypot(gx - c.x, gz - c.z);
        for (double d = 0; d < len; d += 1.6) {
            double k = d / Math.max(0.1, len);
            c.add(ModParticles.FX_CRACK.get(), c.x + (gx - c.x) * k, gy + 0.01, c.z + (gz - c.z) * k, 0, 0, 0)
                    .size(0.3F, 0.7F).ease(0.3F).life(36).delay(3).alpha(0.7F, 0F, 0.5F).color(SOOT).yaw(c.rf(0, 360)).dim();
        }
        ring(c, gx, gy + 0.012, gz, 1.4F, 7, GOLD_PALE, 0.95F, 3);
        glints(c, gx, gy + 0.6, gz, 3, 0.5, GOLD_PALE, 0.4F);
        if (dist(c) < 12) shake(c, 0.2F, 4);
    }

    /** 眠気: 頭の上で紫の粒がゆらりと昇る(数が多いほど多く)。 */
    private static void drowse(Ctx c) {
        int n = 2 + Math.max(1, Math.round(c.yaw)) * 2;
        int pale = mix(c.color, WHITE, 0.5F);
        for (int i = 0; i < n; i++)
            c.add(ModParticles.FX_MOTE.get(), c.x + c.r(-0.35, 0.35), c.y + c.r(-0.1, 0.2), c.z + c.r(-0.35, 0.35), c.r(-0.01, 0.01), c.r(0.02, 0.04), c.r(-0.01, 0.01))
                    .size(c.rf(0.08, 0.16) * (0.6F + c.size), 0.04F).life(c.ri(20, 32)).delay(i * 3).alpha(0.9F, 0.2F, 0.6F).color(i % 2 == 0 ? c.color : pale).glow();
    }

    /** 眠った: 紫の輪がゆっくり閉じ、粒が漂う。本人の画面は眠る間暗い。 */
    private static void sleepFx(Ctx c) {
        int ticks = Math.max(20, Math.round(c.yaw));
        int pale = mix(c.color, WHITE, 0.4F);
        halo(c, c.x, c.y, c.z, c.size * 1.4F, 14, pale, 0.8F, 0);
        halo(c, c.x, c.y, c.z, c.size, 18, c.color, 0.6F, 4);
        motes(c, c.x, c.y, c.z, 10, c.size * 0.8, 0.01, 0.03, pale, 0.14F, 30);
        if (dist(c) < 2.0) ScreenFx.dim(0.85F, ticks);
    }

    /** 起きた: 輪が弾ける。本人の画面の暗さを引く。 */
    private static void wakeFx(Ctx c) {
        ring(c, c.x, c.y, c.z, c.size * 1.6F, 7, mix(c.color, WHITE, 0.6F), 0.9F, 0);
        glints(c, c.x, c.y, c.z, 4, c.size * 0.6, WHITE, 0.35F);
        if (dist(c) < 2.0) ScreenFx.release();
    }

    // ---- 灰の湖を渡る舟(2026-11-30。world/AshFerry。依頼者の指示「ミニゲームの演出を凝って、ハラハラドキドキさせるように」)
    // 決めた事: 水は灰を溶かした鈍い灰青、しぶきは白、灰は淡い灰。大口の突き上げは「影 → 泡 → 水と灰の柱 → 輪 → 降る水と灰と焦げた木片」の段。
    // 灰呑みの背は焼けた町なので、突き上げには燠火と焦げた木片を混ぜる。

    private static final int LAKE_DEEP = 0x1B2228, LAKE_MID = 0x45525C, FOAM = 0xE9EEF1, ASH_GREY = 0xB7B2AA, CHAR_WOOD = 0x2E241C, LANTERN_GLOW = 0xFFC46A;

    /** 水の下の大きな影: だんだん濃く広がる。 */
    private static void mawShadow(Ctx c) {
        int life = Math.max(20, Math.round(c.yaw));
        float r = c.size;
        float yaw = c.rf(0, 360);
        c.add(ModParticles.FX_SPLAT.get(), c.x, c.y + 0.02, c.z, 0, 0, 0).size(r * 0.3F, r * 1.25F).ease(0.6F).life(life).alpha(0.7F, 0.75F, 0.97F).color(LAKE_DEEP).yaw(yaw).dim();
        c.add(ModParticles.FX_SPLAT.get(), c.x, c.y + 0.03, c.z, 0, 0, 0).size(r * 0.15F, r * 0.8F).ease(0.6F).life(life).alpha(0.8F, 0.8F, 0.97F).color(0x07090B).yaw(yaw + 50).dim();
        c.add(ModParticles.FX_WAVE.get(), c.x, c.y + 0.04, c.z, 0, 0, 0).size(r * 0.5F, r * 1.15F).life(life).alpha(0.35F, 0.6F, 0.95F).color(LAKE_MID).yaw(yaw);
    }

    /** 灰呑みの突き上げ(color 0)・背が浮く(1)・大口が閉じる(2)。 */
    private static void mawErupt(Ctx c) {
        float r = c.size;
        int kind = c.color;
        float tall = kind == 1 ? 5F : kind == 2 ? 13F : 10F;
        // 水面を走る輪(暗い縁と白い泡)
        dregWaveTo(c, r * 1.9F, 14, LAKE_DEEP, FOAM, 0.9F, 0);
        dregWaveTo(c, r * 3.0F, 22, LAKE_DEEP, LAKE_MID, 0.6F, 4);
        ring(c, c.x, c.y + 0.05, c.z, r * 2.4F, 12, FOAM, 0.9F, 0);
        ring(c, c.x, c.y + 0.05, c.z, r * 3.6F, 18, FOAM, 0.6F, 5);
        // 水の柱(白いしぶきの塊が噴き上がって崩れ落ちる。真ん中ほど高い)
        int cols = kind == 1 ? 10 : 28;
        for (int i = 0; i < cols; i++) {
            double k = Math.sqrt(c.rand.nextDouble()), a = c.ang(), d = r * 0.8 * k;
            double up = (0.25 + 0.55 * (1 - k)) * tall / 9 * c.r(0.8, 1.2);
            c.add(ModParticles.FX_PUFF.get(), c.x + Math.cos(a) * d, c.y + c.r(0.2, 1.2), c.z + Math.sin(a) * d, Math.cos(a) * 0.03, up, Math.sin(a) * 0.03)
                    .size(c.rf(1.0, 1.6), c.rf(2.2, 3.4)).ease(0.5F).life(c.ri(18, 28)).delay(c.ri(0, 3)).grav(0.22F).drag(0.96F).alpha(0.95F, 0.05F, 0.55F)
                    .spin(c.rf(-0.05, 0.05), c.rf(0, 6.28)).color(i % 3 == 0 ? 0xC9D3DA : FOAM);
        }
        for (int i = 0; i < (kind == 1 ? 6 : 16); i++) {
            double a = c.ang();
            c.add(ModParticles.FX_STREAK.get(), c.x + Math.cos(a) * r * 0.4, c.y + 0.5, c.z + Math.sin(a) * r * 0.4, Math.cos(a) * 0.08, c.r(0.8, 1.4) * tall / 9, Math.sin(a) * 0.08)
                    .size(c.rf(1.4, 2.4), 0.4F).life(c.ri(8, 12)).drag(0.9F).alpha(1F, 0F, 0.5F).align(false).color(FOAM);
        }
        // しぶき(高く上がって降る)
        for (int i = 0; i < (kind == 1 ? 20 : 46); i++) {
            double a = c.ang(), v = c.r(0.15, 0.55) * (0.6 + r * 0.1);
            c.add(ModParticles.FX_DROP.get(), c.x + Math.cos(a) * r * 0.4, c.y + 0.4, c.z + Math.sin(a) * r * 0.4, Math.cos(a) * v, c.r(0.6, 1.25) * tall / 9, Math.sin(a) * v)
                    .size(c.rf(0.12, 0.3), 0.18F).life(c.ri(26, 40)).grav(1.1F).drag(0.985F).alpha(1F, 0F, 0.85F).align(true).solid(true)
                    .color(c.rand.nextInt(4) == 0 ? LAKE_MID : FOAM);
        }
        // 白い霧と灰の柱(ゆっくり昇って広がる)
        for (int i = 0; i < (kind == 1 ? 8 : 16); i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
            boolean ash = i % 2 == 0;
            c.add(ModParticles.FX_PUFF.get(), c.x + Math.cos(a) * d, c.y + c.r(0.5, tall * 0.7), c.z + Math.sin(a) * d, Math.cos(a) * 0.04, c.r(0.04, 0.12), Math.sin(a) * 0.04)
                    .size(c.rf(1.4, 2.4), c.rf(3.2, 5.0)).ease(0.5F).life(c.ri(30, 55)).delay(c.ri(0, 6)).drag(0.95F).alpha(ash ? 0.55F : 0.4F, 0.1F, 0.45F)
                    .spin(c.rf(-0.03, 0.03), c.rf(0, 6.28)).color(ash ? ASH_GREY : FOAM).dim();
        }
        // 降る灰(柱の上から、ゆっくり)
        for (int i = 0; i < (kind == 1 ? 10 : 26); i++) {
            double a = c.ang(), d = r * 1.6 * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_FLAKE.get(), c.x + Math.cos(a) * d, c.y + tall * c.r(0.6, 1.1), c.z + Math.sin(a) * d, c.r(-0.03, 0.03), -c.r(0.02, 0.06), c.r(-0.03, 0.03))
                    .size(c.rf(0.08, 0.16), 0.08F).life(c.ri(50, 80)).delay(c.ri(6, 20)).drag(0.98F).alpha(0.9F, 0.1F, 0.7F).spin(c.rf(-0.1, 0.1), c.rf(0, 6.28)).color(ASH_GREY);
        }
        // 背の焼けた町の焦げた木片と燠火
        if (kind != 1) {
            for (int i = 0; i < 14; i++) {
                double a = c.ang(), v = c.r(0.12, 0.35);
                c.add(ModParticles.FX_CHUNK.get(), c.x, c.y + tall * 0.6, c.z, Math.cos(a) * v, c.r(0.3, 0.7), Math.sin(a) * v)
                        .size(c.rf(0.15, 0.4), 0.3F).life(c.ri(30, 46)).grav(1.2F).drag(0.98F).alpha(1F, 0F, 0.85F).spin(c.rf(-0.4, 0.4), c.rf(0, 6.28)).solid(true).color(CHAR_WOOD).dim();
            }
            embers(c, c.x, c.y + tall * 0.4, c.z, 18, r * 0.6, 0.12, 24, 2);
        }
        if (kind == 2) {
            halo(c, c.x, c.y + 3, c.z, r * 1.2F, 6, FOAM, 0.6F, 0);
            streaks(c, c.x, c.y + 2, c.z, 18, 0.9, 0.5, FOAM, 0.7F);
        }
        shake(c, kind == 1 ? 0.6F : kind == 2 ? 2.4F : 1.4F + r * 0.1F, kind == 2 ? 18 : 12);
    }

    /** 水面を走る輪(暗い縁の上に色)。 */
    private static void dregWaveTo(Ctx c, float radius, int life, int edge, int color, float alpha, int delay) {
        float s = radius / 0.9F, yaw = c.rf(0, 360);
        c.add(ModParticles.FX_WAVE.get(), c.x, c.y, c.z, 0, 0, 0).size(s * 0.3F, s * 1.04F).ease(0.4F).life(life + 2).delay(delay).alpha(alpha * 0.7F, 0F, 0.6F).color(edge).yaw(yaw).dim();
        c.add(ModParticles.FX_WAVE.get(), c.x, c.y + 0.012, c.z, 0, 0, 0).size(s * 0.3F, s).ease(0.4F).life(life).delay(delay).alpha(alpha, 0F, 0.6F).color(color).yaw(yaw);
    }

    /** 追って来る灰呑みの航跡: 頭の前で水が割れて白い筋が両脇へ開き、灰の煙が後ろへ流れる。 */
    private static void mawWake(Ctx c) {
        float w = c.size;
        double fx = -Math.sin(Math.toRadians(c.yaw)), fz = Math.cos(Math.toRadians(c.yaw));
        double sx = -fz, sz = fx;
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 4; i++) {
                double o = w * c.r(0.3, 1.0);
                c.add(ModParticles.FX_STREAK.get(), c.x + sx * side * o * 0.5, c.y + 0.1, c.z + sz * side * o * 0.5, sx * side * 0.25 - fx * 0.1, 0.02, sz * side * 0.25 - fz * 0.1)
                        .size(c.rf(0.8, 1.4), 0.35F).life(c.ri(8, 12)).drag(0.9F).alpha(0.9F, 0F, 0.6F).align(false).color(FOAM);
            }
        }
        for (int i = 0; i < 6; i++) {
            double a = c.ang(), v = c.r(0.1, 0.3);
            c.add(ModParticles.FX_DROP.get(), c.x + fx * w * 0.3, c.y + 0.3, c.z + fz * w * 0.3, Math.cos(a) * v, c.r(0.2, 0.45), Math.sin(a) * v)
                    .size(c.rf(0.1, 0.22), 0.15F).life(c.ri(14, 22)).grav(1.1F).drag(0.98F).alpha(1F, 0F, 0.8F).align(true).solid(true).color(FOAM);
        }
        c.add(ModParticles.FX_PUFF.get(), c.x - fx * w, c.y + 0.6, c.z - fz * w, -fx * 0.05, 0.03, -fz * 0.05)
                .size(c.rf(1.0, 1.6), c.rf(2.4, 3.4)).life(c.ri(24, 36)).drag(0.95F).alpha(0.4F, 0.1F, 0.5F).color(ASH_GREY).dim();
        c.add(ModParticles.FX_SPLAT.get(), c.x, c.y + 0.02, c.z, 0, 0, 0).size(w * 0.6F, w * 1.2F).ease(0.5F).life(16).alpha(0.5F, 0.1F, 0.6F).color(LAKE_DEEP).yaw(c.yaw).dim();
    }

    /** 舟の灯: 温かい光と火の粉(color 1 = 退ける時の大きな閃き)。 */
    private static void ferryLantern(Ctx c) {
        boolean flare = c.color == 1;
        halo(c, c.x, c.y, c.z, flare ? 7F : 1.6F, flare ? 10 : 5, LANTERN_GLOW, flare ? 0.85F : 0.45F, 0);
        for (int i = 0; i < (flare ? 18 : 2); i++) {
            double a = c.ang(), v = flare ? c.r(0.1, 0.4) : 0.01;
            c.add(ModParticles.FX_EMBER.get(), c.x, c.y + 0.1, c.z, Math.cos(a) * v, c.r(0.02, 0.08), Math.sin(a) * v)
                    .size(c.rf(0.05, 0.1), 0.02F).life(c.ri(14, 26)).drag(0.95F).grav(-0.01F).alpha(1F, 0.05F, 0.6F).spin(c.rf(-0.2, 0.2), c.rf(0, 6.28));
        }
        if (flare) {
            c.add(ModParticles.FX_STARBURST.get(), c.x, c.y, c.z, 0, 0, 0).size(1.5F, 6F).life(8).alpha(0.9F, 0F, 0.4F).spin(0F, c.rf(0, 1)).color(LANTERN_GLOW).glow();
            ring(c, c.x, c.y - 1.2, c.z, 12F, 12, LANTERN_GLOW, 0.7F, 0);
            streaks(c, c.x, c.y, c.z, 14, 0.8, 0.1, LANTERN_GLOW, 0.8F);
        }
    }

    // ---- 灰の王(2026-11-30。最後のボス「灰に沈む王」の大技。依頼者の指示「エフェクトを最大限豪華に」「戦っていて退屈しないように」)
    // 決めた事: 色は技の色(橙、第三形態は青)を主に、芯は白、縁に煤の暗い色を必ず敷く(灰の床でも読める)。願い(硬貨・金の光)を混ぜる。
    // 大きい物は少なく長く、小さい物は多く短く。溜めは「場が沈む → 集まる」、放つは「閃光 → 火柱の波 → 黒煙 → 降る火の粉」の段。

    private static final double KING_CHEST_H = com.mmmo.mob.kinds.SunkenAshKing.CHEST_H;

    /** 胸の炉の光(2 tick ごと): 炉から前の地面へ落ちる太い光、地面を焼いて走る帯、先の弾け。 */
    private static void kingBeam(Ctx c) {
        float len = Mth.clamp(c.size, 4F, 40F);
        double fx = -Math.sin(Math.toRadians(c.yaw)), fz = Math.cos(Math.toRadians(c.yaw));
        double gy = c.y - KING_CHEST_H, land = 5.0;
        int hot = mix(c.color, WHITE, 0.6F), deep = mix(c.color, SOOT, 0.55F);
        // 炉の口の閃き
        halo(c, c.x, c.y, c.z, 2.2F, 4, hot, 0.9F, 0);
        c.add(ModParticles.FX_STARBURST.get(), c.x, c.y, c.z, 0, 0, 0).size(0.8F, 1.8F).life(4).alpha(0.9F, 0F, 0.5F).spin(0F, c.rf(0, 1)).color(hot).glow();
        // 炉から地面へ落ちる太い光(芯は白、外は色、さらに外に暗い縁)
        for (double s = 0; s <= land; s += 0.25) {
            double k = s / land, px = c.x + fx * s, pz = c.z + fz * s, py = c.y + (gy + 0.6 - c.y) * k;
            c.add(ModParticles.FX_FLAME.get(), px, py, pz, fx * 0.1, 0, fz * 0.1).size(1.3F, 1.7F).life(4).drag(0.8F).alpha(0.95F, 0F, 0.6F).color(c.color);
            c.add(ModParticles.FX_MOTE.get(), px, py, pz, 0, 0, 0).size(0.7F, 0.5F).life(3).alpha(1F, 0F, 0.5F).color(hot).glow();
            c.add(ModParticles.FX_STREAK.get(), px, py, pz, fx * 0.5, (gy - c.y) / land * 0.5, fz * 0.5).size(1.4F, 0.5F).life(4).drag(0.7F).alpha(1F, 0F, 0.5F).align(false).color(hot);
            if (c.rand.nextInt(3) == 0)
                c.add(ModParticles.FX_PUFF.get(), px, py, pz, 0, 0.03, 0).size(0.7F, 1.3F).life(6).drag(0.9F).alpha(0.35F, 0.1F, 0.4F).color(deep).dim();
        }
        // 地面を焼いて走る帯
        for (double s = land; s <= len; s += 0.5) {
            double px = c.x + fx * s, pz = c.z + fz * s;
            c.add(ModParticles.FX_MOTE.get(), px, gy + 0.3, pz, 0, 0, 0).size(0.6F, 0.4F).life(3).alpha(0.9F, 0F, 0.5F).color(hot).glow();
            c.add(ModParticles.FX_FLAME.get(), px + c.r(-0.3, 0.3), gy + 0.1, pz + c.r(-0.3, 0.3), 0, c.r(0.05, 0.14), 0).size(0.45F, 0.9F).life(c.ri(5, 8)).drag(0.92F)
                    .alpha(0.9F, 0F, 0.6F).color(c.rand.nextInt(3) == 0 ? hot : c.color);
            c.add(ModParticles.FX_STREAK.get(), px, gy + 0.35, pz, fx * 0.4, 0, fz * 0.4).size(1.2F, 0.4F).life(4).drag(0.7F).alpha(0.9F, 0F, 0.5F).align(false).color(hot);
            if (c.rand.nextInt(4) == 0)
                c.add(ModParticles.FX_CRACK.get(), px, gy + 0.02, pz, 0, 0, 0).size(0.5F, 1.0F).ease(0.3F).life(40).alpha(0.7F, 0F, 0.5F).color(SOOT).yaw(c.yaw + c.rf(-30, 30)).dim();
            if (c.rand.nextInt(5) == 0) glints(c, px, gy + 0.6, pz, 1, 0.4, c.rand.nextBoolean() ? BOSS_GOLD : WHITE, 0.3F);
        }
        // 先の弾け(火の粉と煙)
        double ex = c.x + fx * len, ez = c.z + fz * len;
        c.add(ModParticles.FX_STARBURST.get(), ex, gy + 0.6, ez, 0, 0, 0).size(0.6F, 1.6F).life(5).alpha(0.9F, 0F, 0.5F).spin(0F, c.rf(0, 1)).color(hot).glow();
        embers(c, ex, gy, ez, 4, 0.8, 0.12, 12, 0);
        if (c.rand.nextBoolean()) smoke(c, ex, gy, ez, 1, 0.6, 1.0F, 16, 0);
        if (dist(c) < len + 6) shake(c, 0.35F, 3);
    }

    /** 王冠の閃光: 溜め(yaw = 長さ)は光が王冠へ集まる。放つ(yaw = 0)は巨大な星形と光条、見ている人の画面が白く飛ぶ。 */
    private static void kingCrown(Ctx c) {
        int ticks = Math.round(c.yaw);
        int pale = mix(c.color, WHITE, 0.7F);
        if (ticks > 0) {
            for (int i = 0; i < lod(c, Mth.clamp(ticks * 2, 20, 60)); i++) {
                double a = c.ang(), el = c.r(-0.4, 0.9), d = c.r(5, 9);
                double sx = c.x + Math.cos(a) * Math.cos(el) * d, sy = c.y + Math.sin(el) * d, sz = c.z + Math.sin(a) * Math.cos(el) * d;
                int life = c.ri(8, 12);
                c.add(ModParticles.FX_MOTE.get(), sx, sy, sz, (c.x - sx) / life, (c.y - sy) / life, (c.z - sz) / life).size(0.22F, 0.06F).life(life)
                        .delay(c.ri(0, Math.max(1, ticks - life))).alpha(1F, 0.2F, 0.7F).color(c.rand.nextBoolean() ? pale : BOSS_GOLD).glow();
            }
            for (int k = 0; k < ticks; k += 6) halo(c, c.x, c.y, c.z, 1.2F + k * 0.04F, 6, k % 12 == 0 ? pale : BOSS_GOLD, 0.8F, k);
            c.add(ModParticles.FX_STARBURST.get(), c.x, c.y, c.z, 0, 0, 0).size(0.4F, 2.0F).ease(0.8F).life(ticks).alpha(0.9F, 0.8F, 0.1F).spin(0.02F, c.rf(0, 1)).color(pale).glow();
            return;
        }
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, c.y, c.z, 9F, 0, 0);
        if (flash != null) flash.setColor(1F, 0.97F, 0.85F);
        c.add(ModParticles.FX_STARBURST.get(), c.x, c.y, c.z, 0, 0, 0).size(2.0F, 9.0F).ease(0.3F).life(12).alpha(1F, 0F, 0.5F).spin(0.01F, c.rf(0, 1)).color(WHITE).glow();
        c.add(ModParticles.FX_STARBURST.get(), c.x, c.y, c.z, 0, 0, 0).size(1.5F, 6.5F).ease(0.3F).life(16).alpha(0.8F, 0F, 0.5F).spin(-0.01F, c.rf(0, 1)).color(BOSS_GOLD).glow();
        for (int k = 0; k < 4; k++) halo(c, c.x, c.y, c.z, 4F + k * 4F, 10 + k * 2, k % 2 == 0 ? pale : BOSS_GOLD, 0.9F - k * 0.15F, k * 2);
        streaks(c, c.x, c.y, c.z, lod(c, 36), 1.2, 0.0, pale, 1.2F);
        glints(c, c.x, c.y, c.z, lod(c, 18), 3.0, WHITE, 0.6F);
        ring(c, c.x, c.y - 9.0, c.z, c.size, 14, pale, 0.6F, 2);
        double d = dist(c);
        if (d < c.size + 6 && c.mc.player != null) {
            net.minecraft.world.phys.Vec3 to = new net.minecraft.world.phys.Vec3(c.x, c.y - 2, c.z).subtract(c.mc.player.getEyePosition()).normalize();
            boolean looking = c.mc.player.getLookAngle().dot(to) > com.mmmo.mob.kinds.SunkenAshKing.FLASH_DOT;
            ScreenFx.flash(0xFFFBEA, looking ? 0.85F : 0.25F, looking ? 22 : 6);
            shake(c, 0.8F, 8);
        }
    }

    /** 灰都の終焉の溜め(yaw = 長さ tick)。 */
    private static void kingDoom(Ctx c) {
        int ticks = Math.max(20, Math.round(c.yaw));
        float r = Mth.clamp(c.size, 8F, 40F);
        int pale = mix(c.color, WHITE, 0.65F), deep = mix(c.color, SOOT, 0.6F);
        double d = dist(c);
        if (d < r + 16) ScreenFx.dim(0.45F, ticks, true);
        // 炉から天へ立つ光の柱(だんだん太く)
        for (int k = 0; k < 4; k++) beam(c, c.x, c.y + KING_CHEST_H, c.z, 60F, 1.2F + k * 0.9F, 0.6F + k * 0.4F, ticks - k * ticks / 4 + 6, k == 0 ? WHITE : c.color, 0.55F + k * 0.1F, k * ticks / 4);
        // 王の周りを巻いて昇る火の粉の渦(だんだん濃く)
        for (int i = 0; i < lod(c, 120); i++) {
            double a = c.ang(), rr = c.r(2.5, 6.0);
            int delay = (int) (ticks * Math.sqrt(c.rand.nextDouble()));
            c.add(ModParticles.FX_FLAME.get(), c.x + Math.cos(a) * rr, c.y + c.r(0, 2), c.z + Math.sin(a) * rr, 0, c.r(0.15, 0.35), 0).size(0.5F, 0.9F).life(c.ri(14, 22))
                    .delay(delay).drag(0.97F).alpha(0.95F, 0.1F, 0.5F).orbit(c.x, c.z, 0.12, -0.02).color(c.rand.nextInt(3) == 0 ? pale : c.color);
        }
        // 願いが螺旋に天へ昇る(硬貨と金の光と色の光)
        int n = lod(c, Mth.clamp(ticks, 40, 110));
        for (int i = 0; i < n; i++) {
            double a = c.ang(), rr = c.r(3, r * 0.6);
            int delay = c.ri(0, ticks - 10);
            int col = i % 3 == 0 ? BOSS_GOLD : i % 3 == 1 ? pale : c.color;
            c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * rr, c.y + c.r(0.2, 1.5), c.z + Math.sin(a) * rr, 0, c.r(0.12, 0.3), 0).size(0.25F, 0.08F)
                    .life(c.ri(30, 50)).delay(delay).drag(0.98F).alpha(1F, 0.1F, 0.6F).orbit(c.x, c.z, 0.06, -0.035).color(col).glow();
        }
        coins(c, c.x, c.y + KING_CHEST_H, c.z, lod(c, 20), 0.15, 0.9, 0.16F, ticks / 3);
        // 場を走る熱の輪の脈(だんだん間が詰まる)と、床の暗い輪
        int t = 0, gap = 24;
        while (t < ticks) {
            heatWave(c, c.x, c.y, c.z, r, 14, c.color, 0.55F + 0.35F * t / ticks, t);
            halo(c, c.x, c.y + KING_CHEST_H, c.z, 3F + 6F * t / ticks, 8, pale, 0.9F, t);
            t += gap;
            gap = Math.max(6, gap - 3);
        }
        ring(c, c.x, c.y + 0.03, c.z, r, ticks, deep, 0.5F, 0).dim();
        // 降る火の粉(場の全部)と、縁から立つ黒煙
        for (int i = 0; i < lod(c, 60); i++) {
            double a = c.ang(), rr = r * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_EMBER.get(), c.x + Math.cos(a) * rr, c.y + c.r(8, 16), c.z + Math.sin(a) * rr, c.r(-0.02, 0.02), c.r(-0.08, -0.04), c.r(-0.02, 0.02))
                    .size(c.rf(0.08, 0.16), 0.03F).life(c.ri(40, 70)).delay(c.ri(0, ticks)).alpha(1F, 0.1F, 0.6F).spin(c.rf(-0.15, 0.15), c.rf(0, 6.28));
        }
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            smoke(c, c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r, 2, 1.5, 2.2F, 40, c.ri(0, ticks / 2));
        }
        shake(c, 0.6F, 20);
    }

    /** 灰都の終焉: 白い閃光 → 場の全部から立つ火柱の波 → 黒煙 → 降りしきる火の粉。 */
    private static void kingDoomBlast(Ctx c) {
        float r = Mth.clamp(c.size, 8F, 40F);
        int pale = mix(c.color, WHITE, 0.65F);
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, c.y + 4, c.z, 14F, 0, 0);
        if (flash != null) flash.setColor(1F, 1F, 1F);
        beam(c, c.x, c.y, c.z, 60F, 6F, 0.5F, 14, WHITE, 1F, 0);
        beam(c, c.x, c.y, c.z, 50F, 9F, 1F, 18, c.color, 0.7F, 1);
        for (int k = 0; k < 4; k++) {
            heatWave(c, c.x, c.y, c.z, r * (0.6F + 0.25F * k), 12 + k * 3, k % 2 == 0 ? pale : c.color, 1F, k * 3);
            halo(c, c.x, c.y + 2, c.z, r * (0.5F + 0.3F * k), 12, k % 2 == 0 ? WHITE : SMOKE, 0.9F, k * 2);
        }
        // 火柱の波: 内から外へ(色の炎の柱)
        int n = lod(c, 70);
        for (int i = 0; i < n; i++) {
            double a = c.ang(), rr = r * Math.sqrt(c.rand.nextDouble());
            int delay = (int) (rr / r * 12);
            double px = c.x + Math.cos(a) * rr, pz = c.z + Math.sin(a) * rr;
            for (int f = 0; f < 3; f++)
                c.add(ModParticles.FX_FLAME.get(), px, c.y + 0.1 + f * 0.9, pz, 0, c.r(0.18, 0.34), 0).size(0.8F, 1.6F).life(c.ri(10, 16)).delay(delay + f).drag(0.95F)
                        .alpha(1F, 0F, 0.6F).color(f == 0 ? pale : c.color);
            if (i % 4 == 0) beam(c, px, c.y, pz, c.rf(6, 12), 0.5F, 0.05F, 10, pale, 0.7F, delay);
        }
        fireballs(c, c.x, c.y + 3, c.z, 10, r * 0.4, 5F, 18, 2);
        streaks(c, c.x, c.y + 3, c.z, lod(c, 40), 1.4, 0.4, pale, 1.0F);
        smoke(c, c.x, c.y + 2, c.z, lod(c, 30), r * 0.8, 3.5F, 60, 10);
        for (int i = 0; i < lod(c, 90); i++) {
            double a = c.ang(), rr = r * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_EMBER.get(), c.x + Math.cos(a) * rr, c.y + c.r(6, 14), c.z + Math.sin(a) * rr, c.r(-0.03, 0.03), c.r(-0.08, -0.03), c.r(-0.03, 0.03))
                    .size(c.rf(0.08, 0.18), 0.03F).life(c.ri(50, 90)).delay(c.ri(8, 40)).alpha(1F, 0.1F, 0.6F).spin(c.rf(-0.15, 0.15), c.rf(0, 6.28));
        }
        double d = dist(c);
        if (d < r + 20) {
            ScreenFx.release();
            ScreenFx.flash(WHITE, 0.9F, 18);
        }
        shake(c, SHAKE_MAX, 24);
    }

    /** 願いの灯(安全な円。yaw = 続く長さ tick): 空から灯籠が落ちて灯り、金の光の柱と輪が続く。 */
    private static void wishLantern(Ctx c) {
        int ticks = Math.max(20, Math.round(c.yaw));
        float r = Mth.clamp(c.size, 1F, 6F);
        int pale = mix(c.color, WHITE, 0.6F);
        int fall = 12;
        // 落ちてくる灯籠(光の粒の尾)
        for (int i = 0; i < 8; i++)
            c.add(ModParticles.FX_MOTE.get(), c.x, c.y + 14 - i * 0.3, c.z, 0, -14.0 / fall, 0).size(0.6F - i * 0.05F, 0.2F).life(fall).delay(i).alpha(1F, 0.6F, 0.2F).color(i == 0 ? WHITE : c.color).glow();
        // 灯った瞬間
        halo(c, c.x, c.y + 1, c.z, r * 2.2F, 10, WHITE, 1F, fall);
        c.add(ModParticles.FX_STARBURST.get(), c.x, c.y + 1.2, c.z, 0, 0, 0).size(0.8F, 2.6F).life(10).delay(fall).alpha(1F, 0F, 0.5F).spin(0F, c.rf(0, 1)).color(pale).glow();
        // 続く光の柱と輪(終わりまで)と、中に昇る光の粒
        beam(c, c.x, c.y, c.z, 14F, r * 0.55F, 0.15F, ticks - fall + 10, c.color, 0.55F, fall);
        beam(c, c.x, c.y, c.z, 10F, 0.25F, 0.05F, ticks - fall + 10, WHITE, 0.8F, fall);
        ring(c, c.x, c.y + 0.05, c.z, r, ticks - fall + 10, pale, 0.9F, fall);
        ring(c, c.x, c.y + 0.04, c.z, r * 1.08F, ticks - fall + 10, SOOT, 0.5F, fall).dim();
        for (int k = fall; k < ticks; k += 3) {
            double a = c.ang(), d = r * 0.8 * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * d, c.y + 0.2, c.z + Math.sin(a) * d, 0, c.r(0.06, 0.12), 0).size(0.18F, 0.05F).life(c.ri(20, 30)).delay(k)
                    .drag(0.98F).alpha(1F, 0.1F, 0.6F).color(c.rand.nextBoolean() ? pale : BOSS_GOLD).glow();
            if (k % 12 == 0) halo(c, c.x, c.y + 0.6, c.z, r * 1.6F, 10, pale, 0.6F, k);
        }
    }

    /** 床崩しの予兆(yaw = 崩れるまで tick): 床にひびが広がり、割れ目が光り、灰が噴き、小石が跳ねる。 */
    private static void floorCrack(Ctx c) {
        int ticks = Math.max(10, Math.round(c.yaw));
        float r = Mth.clamp(c.size, 6F, 40F);
        for (int i = 0; i < lod(c, 70); i++) {
            double a = c.ang(), rr = c.r(4, r);
            double px = c.x + Math.cos(a) * rr, pz = c.z + Math.sin(a) * rr;
            int delay = (int) (c.r(0, 0.85) * ticks);
            c.add(ModParticles.FX_CRACK.get(), px, c.y + 0.02, pz, 0, 0, 0).size(c.rf(1.4, 2.4), c.rf(2.4, 4.0)).ease(0.3F).life(ticks - delay + 20).delay(delay)
                    .alpha(0.85F, 0.1F, 0.3F).color(SOOT).yaw(c.rf(0, 360)).dim();
            lava(c, px, c.y + 0.03, pz, c.rf(1.0, 2.0), ticks - delay + 8, delay + 4);
            if (i % 2 == 0) embers(c, px, c.y, pz, 2, 0.5, 0.08, 14, delay + 6);
            if (i % 4 == 0) puffs(c, px, c.y, pz, 1, 0, 0.3, 0.02, 0.06, 0x8A847E, 0.9F, 0.5F);
            if (i % 5 == 0) chunks(c, px, c.y, pz, 2, 0, 0.3, 0.05, 0.35, ROCK, 0.18F);
        }
        for (int k = 0; k < ticks; k += 8) heatWave(c, c.x, c.y, c.z, r, 10, mix(c.color, SOOT, 0.4F), 0.35F + 0.4F * k / ticks, k);
        shake(c, 0.5F, ticks);
    }

    /** 床崩し: 土煙の壁が噴き上がり、破片が落ち、穴の底から炎が昇る。 */
    private static void floorFall(Ctx c) {
        float r = Mth.clamp(c.size, 6F, 40F);
        for (int i = 0; i < lod(c, 80); i++) {
            double a = c.ang(), rr = c.r(5, r);
            double px = c.x + Math.cos(a) * rr, pz = c.z + Math.sin(a) * rr;
            c.add(ModParticles.FX_PUFF.get(), px, c.y + c.r(0.2, 1.0), pz, 0, c.r(0.15, 0.35), 0).size(1.6F, 3.6F).ease(0.6F).life(c.ri(20, 34)).delay(c.ri(0, 4)).drag(0.94F)
                    .alpha(0.6F, 0.1F, 0.4F).spin(c.rf(-0.03, 0.03), c.rf(0, 6.28)).color(i % 3 == 0 ? SMOKE : 0x8A847E).dim();
            if (i % 2 == 0)
                c.add(ModParticles.FX_CHUNK.get(), px, c.y + c.r(0.5, 2.0), pz, c.r(-0.05, 0.05), c.r(0.1, 0.3), c.r(-0.05, 0.05)).size(c.rf(0.2, 0.45), 0.3F).life(c.ri(16, 26))
                        .grav(1.4F).drag(0.98F).alpha(1F, 0F, 0.75F).spin(c.rf(-0.5, 0.5), c.rf(0, 6.28)).solid(false).dim().color(ROCK);
            if (i % 3 == 0)
                c.add(ModParticles.FX_FLAME.get(), px, c.y - 2.5, pz, 0, c.r(0.15, 0.3), 0).size(0.6F, 1.4F).life(c.ri(12, 20)).delay(c.ri(4, 14)).drag(0.95F)
                        .alpha(0.95F, 0F, 0.6F).color(c.rand.nextBoolean() ? c.color : mix(c.color, WHITE, 0.5F));
        }
        embers(c, c.x, c.y - 2, c.z, lod(c, 50), r, 0.14, 30, 6);
        for (int k = 0; k < 3; k++) heatWave(c, c.x, c.y, c.z, r * (0.6F + 0.2F * k), 12, mix(c.color, SOOT, 0.3F), 0.8F, k * 3);
        if (dist(c) < r + 10) ScreenFx.flash(SMOKE, 0.25F, 8);
        shake(c, 1.6F, 16);
    }

    /** 王の最期(yaw = 長さ tick): やわらかい白い光、炉から願いがゆっくり天へ昇り、細い光の柱が薄れ、灰が静かに降る。 */
    private static void kingRequiem(Ctx c) {
        int ticks = Math.max(60, Math.round(c.yaw));
        double cy = c.y + KING_CHEST_H;
        if (dist(c) < 40) ScreenFx.flash(0xFFF6E0, 0.35F, 30);
        beam(c, c.x, cy, c.z, 64F, 0.8F, 0.2F, ticks, 0xFFF0C8, 0.45F, 0);
        beam(c, c.x, cy, c.z, 64F, 0.25F, 0.05F, ticks, WHITE, 0.7F, 0);
        for (int k = 0; k < 5; k++) halo(c, c.x, cy, c.z, 3F + k * 3F, 24, k % 2 == 0 ? 0xFFF0C8 : BOSS_GOLD, 0.6F, k * 10);
        // 燃え残った願い: 金の光・白い頁の光・硬貨が、揺れながらゆっくり昇る
        for (int i = 0; i < lod(c, 140); i++) {
            int delay = c.ri(0, ticks - 40), col = i % 3 == 0 ? BOSS_GOLD : i % 3 == 1 ? WHITE : 0xFFF0C8;
            c.add(ModParticles.FX_MOTE.get(), c.x + c.r(-2.5, 2.5), cy + c.r(-1.5, 1.5), c.z + c.r(-2.5, 2.5), c.r(-0.02, 0.02), c.r(0.05, 0.11), c.r(-0.02, 0.02))
                    .size(i % 3 == 1 ? 0.3F : 0.2F, 0.06F).life(c.ri(60, 100)).delay(delay).drag(0.99F).alpha(0.95F, 0F, 0.7F)
                    .orbit(c.x, c.z, 0.02, 0.004).color(col).glow();
        }
        coins(c, c.x, cy, c.z, lod(c, 16), 0.08, 0.5, 0.06F, 10);
        // 静かに降る灰
        for (int i = 0; i < lod(c, 80); i++) {
            double a = c.ang(), rr = 24 * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_MOTE.get(), c.x + Math.cos(a) * rr, c.y + c.r(10, 18), c.z + Math.sin(a) * rr, c.r(-0.01, 0.01), c.r(-0.05, -0.025), c.r(-0.01, 0.01))
                    .size(0.12F, 0.08F).life(c.ri(120, 200)).delay(c.ri(10, ticks)).alpha(0.7F, 0F, 0.8F).color(0xB8B2AC).dim();
        }
    }

    // ---- 灯蛾(2026-12-08。灯蛾の群れの技。依頼者の指示「蛾の群れのエフェクトと技を超絶強化して」。蛾の絵は tools/gen_mob_fx.py の moth)
    // 作りの決まり: 主役は羽ばたく蛾の絵(群れが技の形をなぞって飛ぶ)。金の灯の色を主に、白い女王の色と、橙の差し色を少しだけ混ぜる。
    // 鱗粉(小さなきらめき)を必ず残して余韻にし、暗い紫の煙を混ぜて明るい背景でも形を見せる。溜め → 頂点 → 余韻。
    public static final int MOTH_GOLD = 0xFFD890, MOTH_PALE = 0xFFF6E0, MOTH_EMBER = 0xFF9A48, MOTH_DUSK = 0x40304E;
    /** 蛾の羽の色(光らせずに塗る。2026-12-08: 光らせると白く飛んで羽の形と色が消えた)。金・琥珀・淡い金・橙。 */
    private static final int[] MOTH_WING = {0xFFC24A, 0xF0A030, 0xFFE09A, 0xFF8A3A};
    /** 光の粒を下に添える割合(蛾 n 匹に 1 つ)。 */
    private static final int MOTH_GLOW_EVERY = 3;

    private static int mothTint(Ctx c) {
        int k = c.rand.nextInt(10);
        return k < 5 ? MOTH_WING[0] : k < 7 ? MOTH_WING[1] : k < 9 ? MOTH_WING[2] : MOTH_WING[3];
    }

    /** 蛾 1 匹(羽ばたく絵。色を塗り、ときどき下に光の粒を添える)。 */
    private static FxParticle moth(Ctx c, double x, double y, double z, double vx, double vy, double vz, float size, int life, int delay) {
        if (c.rand.nextInt(MOTH_GLOW_EVERY) == 0)
            c.add(ModParticles.FX_MOTE.get(), x, y, z, vx, vy, vz).size(size * 0.55F, size * 0.3F).life(life).delay(delay).alpha(0.7F, 0.1F, 0.6F).color(MOTH_GOLD).glow();
        return c.add(ModParticles.FX_MOTH.get(), x, y, z, vx, vy, vz).size(size, size * c.rf(0.8, 1.05)).life(life).delay(delay).alpha(1F, 0.06F, 0.7F)
                .spin(c.rf(-0.12, 0.12), c.rf(0, 6.28)).color(mothTint(c));
    }

    /** 光の帯と残像(槍・奔流・矢)。from から向き (fx, fz) へ長さ len、高さ y。 */
    private static void mothTrail(Ctx c, double x, double y, double z, double fx, double fz, double len, int delay0, int span) {
        for (double t = 0; t < len; t += 0.6) {
            int d = delay0 + (int) (t / len * span);
            c.add(ModParticles.FX_STREAK.get(), x + fx * t, y + c.r(-0.15, 0.15), z + fz * t, fx * 0.9, 0, fz * 0.9)
                    .size(c.rf(1.2, 1.8), 0.35F).life(c.ri(6, 9)).delay(d).drag(0.8F).alpha(1F, 0F, 0.4F).align(false).color(MOTH_PALE).glow();
            if ((int) (t / 0.6) % 3 == 0)
                c.add(ModParticles.FX_MOTE.get(), x + fx * t, y, z + fz * t, 0, 0.01, 0).size(0.9F, 0.2F).life(c.ri(14, 22)).delay(d).alpha(0.8F, 0F, 0.5F).color(MOTH_GOLD).glow();
        }
    }

    /** 鱗粉(小さなきらめきが漂い落ちる)。 */
    private static void mothScales(Ctx c, double x, double y, double z, int n, double spread, int life, int delay) {
        for (int i = 0; i < n; i++) {
            c.add(ModParticles.FX_GLINT.get(), x + c.r(-spread, spread), y + c.r(-spread * 0.5, spread * 0.5), z + c.r(-spread, spread), c.r(-0.02, 0.02), -c.r(0.005, 0.02), c.r(-0.02, 0.02))
                    .size(c.rf(0.1, 0.24), 0.05F).life(life + c.ri(0, life / 2)).delay(delay + c.ri(0, 6)).drag(0.96F).alpha(1F, 0.1F, 0.6F).spin(c.rf(-0.1, 0.1), c.rf(0, 1.5))
                    .color(c.rand.nextInt(4) == 0 ? MOTH_PALE : MOTH_GOLD).glow();
        }
    }

    /** 暗い鱗粉の煙(明るい所でも形を残す)。 */
    private static void mothSmoke(Ctx c, double x, double y, double z, int n, double spread, double out, int delay) {
        for (int i = 0; i < n; i++) {
            double a = c.ang(), d = spread * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_PUFF.get(), x + Math.cos(a) * d, y + c.r(0, 0.8), z + Math.sin(a) * d, Math.cos(a) * out * c.r(0.4, 1.2), c.r(0.0, 0.04), Math.sin(a) * out * c.r(0.4, 1.2))
                    .size(c.rf(0.7, 1.1), c.rf(1.8, 2.8)).ease(0.6F).life(c.ri(18, 30)).delay(delay + c.ri(0, 3)).drag(0.9F).alpha(0.45F, 0.1F, 0.4F)
                    .spin(c.rf(-0.04, 0.04), c.rf(0, 6.28)).dim().color(mix(MOTH_DUSK, MOTH_GOLD, c.rf(0, 0.35)));
        }
    }

    /** 同じ場所・別の大きさと色で、ほかの演出を重ねる(依頼者 2026-12-08「エフェクトも考えられる最大限で楽しく豪華に」)。 */
    private static Ctx at(Ctx c, double x, double y, double z, float yaw, float size, int color) {
        return new Ctx(c.mc, c.level, c.rand, x, y, z, yaw, size, color);
    }

    private static void mothFlash(Ctx c, double y, float r) {
        Particle flash = c.mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), c.x, y, c.z, Math.min(8F, r), 0, 0);
        if (flash != null) flash.setColor(1F, 0.95F, 0.8F);
    }

    /** 蛾の刃の弧。 */
    private static void mothArc(Ctx c) {
        float r = c.size;
        double base = Math.toRadians(c.yaw);
        int dir = c.color == 1 ? -1 : 1, n = Mth.clamp(Math.round(50 + r * 14), 50, 150);
        double half = Math.toRadians(85);
        for (int i = 0; i < n; i++) {
            double k = i / (double) (n - 1), a = base + dir * (half - 2 * half * k);
            double fx = -Math.sin(a), fz = Math.cos(a), d = r * c.r(0.45, 1.05);
            double tx = -fz * dir, tz = fx * dir;                                // 振りの進む向き(弧の接線)
            double v = c.r(0.25, 0.5);
            moth(c, c.x + fx * d, c.y + c.r(0.6, 2.6), c.z + fz * d, tx * v + fx * 0.08, c.r(-0.02, 0.06), tz * v + fz * 0.08, c.rf(0.45, 0.85), c.ri(14, 24), (int) (k * 6))
                    .drag(0.9F);
            if (i % 3 == 0)
                c.add(ModParticles.FX_STREAK.get(), c.x + fx * d * 0.9, c.y + c.r(0.9, 2.2), c.z + fz * d * 0.9, tx * c.r(0.6, 1.0), 0, tz * c.r(0.6, 1.0))
                        .size(c.rf(0.5, 0.9), 0.25F).life(c.ri(5, 8)).delay((int) (k * 6)).drag(0.85F).alpha(0.9F, 0F, 0.5F).align(false).color(MOTH_PALE);
        }
        for (int i = 0; i < 12; i++) {
            double k = c.rand.nextDouble(), a = base + dir * (half - 2 * half * k), d = r * c.r(0.6, 1.0);
            mothScales(c, c.x - Math.sin(a) * d, c.y + 1.4, c.z + Math.cos(a) * d, 2, 0.6, 30, (int) (k * 6));
        }
        mothSmoke(c, c.x - Math.sin(base) * r * 0.6, c.y, c.z + Math.cos(base) * r * 0.6, 4, r * 0.5, 0.12, 3);
        sweep(at(c, c.x, c.y, c.z, c.yaw, r, MOTH_GOLD));                          // 光る刃の弧を重ねる
        shake(c, 0.25F, 6);
    }

    /** 蛾の槍。 */
    private static void mothLance(Ctx c) {
        float len = c.size;
        double rad = Math.toRadians(c.yaw), fx = -Math.sin(rad), fz = Math.cos(rad);
        int n = Mth.clamp(Math.round(len * 11), 50, 200);
        mothTrail(c, c.x, c.y + 1.5, c.z, fx, fz, len, 0, 5);
        for (int i = 0; i < n; i++) {
            double side = c.r(-0.7, 0.7), sp = c.r(1.1, 1.7);
            int life = (int) Math.min(26, len / sp + c.ri(2, 6));
            moth(c, c.x + fx * c.r(0, 1.5) - fz * side, c.y + c.r(0.8, 2.2), c.z + fz * c.r(0, 1.5) + fx * side, fx * sp, c.r(-0.03, 0.03), fz * sp, c.rf(0.4, 0.75), life, c.ri(0, 5))
                    .drag(0.97F);
        }
        for (int i = 0; i < 10; i++)
            c.add(ModParticles.FX_STREAK.get(), c.x + fx, c.y + c.r(1.0, 2.0), c.z + fz, fx * c.r(1.6, 2.4), 0, fz * c.r(1.6, 2.4))
                    .size(c.rf(0.9, 1.5), 0.3F).life(c.ri(6, 10)).delay(c.ri(0, 4)).drag(0.92F).alpha(1F, 0F, 0.5F).align(false).color(MOTH_PALE);
        double ex = c.x + fx * len, ez = c.z + fz * len;                      // 先で弾ける
        for (int i = 0; i < 26; i++) {
            double a = c.ang(), v = c.r(0.2, 0.55);
            moth(c, ex, c.y + 1.5, ez, Math.cos(a) * v, c.r(0.05, 0.3), Math.sin(a) * v, c.rf(0.4, 0.7), c.ri(14, 24), 8 + c.ri(0, 3)).drag(0.9F);
        }
        mothScales(c, ex, c.y + 1.4, ez, 14, 1.4, 30, 8);
        shockwave(at(c, ex, c.y, ez, 0F, Math.min(3.5F, len * 0.2F), MOTH_GOLD));
        for (double t = 0; t < len; t += 1.2) mothScales(c, c.x + fx * t, c.y + 1.4, c.z + fz * t, 1, 0.4, 36, (int) (t / 1.6));
        shake(c, 0.3F, 6);
    }

    /** 蛾の竜巻。 */
    private static void mothCyclone(Ctx c) {
        float r = c.size;
        int ticks = Math.max(10, Math.round(c.yaw));
        for (int w = 0; w < ticks; w += 2)
            for (int i = 0; i < 9; i++) {
                double a = c.ang(), d = r * c.r(0.35, 1.0);
                moth(c, c.x + Math.cos(a) * d, c.y + c.r(0.2, 1.2), c.z + Math.sin(a) * d, 0, c.r(0.05, 0.16), 0, c.rf(0.45, 0.8), c.ri(18, 28), w)
                        .orbit(c.x, c.z, c.r(0.22, 0.34), c.r(-0.02, 0.05)).drag(0.98F);
            }
        for (int w = 0; w < ticks; w += 4) {
            ring(c, c.x, c.y + 0.1, c.z, r, 10, MOTH_GOLD, 0.6F, w);
            mothSmoke(c, c.x, c.y, c.z, 3, r, 0.18, w);
        }
        mothScales(c, c.x, c.y + 2.0, c.z, 30, r * 0.8, 40, 0);
        magicCircle(at(c, c.x, c.y, c.z, ticks, r, MOTH_GOLD));                    // 足元に回る金の陣
        shake(c, 0.3F, Math.min(20, ticks));
    }

    /** 蛾の着弾。 */
    private static void mothImpact(Ctx c) {
        float r = c.size;
        mothFlash(c, c.y + 1.0, r);
        ring(c, c.x, c.y + 0.1, c.z, r * 1.1F, 12, MOTH_PALE, 0.9F, 0);
        ring(c, c.x, c.y + 0.1, c.z, r * 1.6F, 16, MOTH_GOLD, 0.6F, 3);
        beam(c, c.x, c.y, c.z, 6F + r, 0.9F + r * 0.15F, 0.1F, 12, MOTH_PALE, 0.9F, 0);
        for (int i = 0; i < 100; i++) {
            double a = c.ang(), v = c.r(0.25, 0.7);
            moth(c, c.x + Math.cos(a) * 0.5, c.y + c.r(0.3, 1.2), c.z + Math.sin(a) * 0.5, Math.cos(a) * v, c.r(0.1, 0.45), Math.sin(a) * v, c.rf(0.45, 0.85), c.ri(16, 28), c.ri(0, 3))
                    .drag(0.9F);
        }
        mothSmoke(c, c.x, c.y, c.z, 8, r * 0.4, 0.25, 0);
        mothScales(c, c.x, c.y + 1.2, c.z, 30, r, 36, 2);
        streaks(c, c.x, c.y + 0.8, c.z, 10, 0.9, 0.3, MOTH_PALE, 1.0F);
        shockwave(at(c, c.x, c.y, c.z, 0F, r, MOTH_GOLD));
        radiantBurst(at(c, c.x, c.y, c.z, 0F, r * 0.8F, MOTH_GOLD));               // 光条と金の粒
        shake(c, 0.5F, 8);
    }

    /** 蛾の奔流。 */
    private static void mothStream(Ctx c) {
        float len = c.size;
        double rad = Math.toRadians(c.yaw), fx = -Math.sin(rad), fz = Math.cos(rad);
        int n = Mth.clamp(Math.round(len * 15), 90, 300);
        mothTrail(c, c.x, c.y + 1.2, c.z, fx, fz, len, 0, 10);
        mothTrail(c, c.x, c.y + 2.2, c.z, fx, fz, len, 2, 10);
        for (int i = 0; i < n; i++) {
            double t = c.r(0, len), side = c.r(-1.4, 1.4) * Math.sin(Math.PI * Math.min(1, t / len + 0.1)), sp = c.r(0.7, 1.1);
            int delay = (int) (t / len * 10);
            moth(c, c.x + fx * t - fz * side, c.y + c.r(0.4, 2.6), c.z + fz * t + fx * side, fx * sp - fz * c.r(-0.15, 0.15), c.r(-0.05, 0.08), fz * sp + fx * c.r(-0.15, 0.15),
                    c.rf(0.45, 0.85), c.ri(8, 16), delay).drag(0.92F);
        }
        for (double t = 0; t < len; t += 1.0) {
            mothScales(c, c.x + fx * t, c.y + 1.2, c.z + fz * t, 2, 0.9, 50, (int) (t / len * 10));
            if ((int) t % 3 == 0) mothSmoke(c, c.x + fx * t, c.y, c.z + fz * t, 1, 0.8, 0.05, (int) (t / len * 10));
        }
        shake(c, 0.3F, 10);
    }

    /** 蛾の急降下。 */
    private static void mothDive(Ctx c) {
        float r = c.size;
        int land = Math.max(0, Math.round(c.yaw));
        double fall = 11;
        for (int i = 0; i < 26; i++) {
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
            double sp = fall / Math.max(4, land);
            int delay = Math.max(0, land - (int) Math.ceil(fall / sp)) + c.ri(0, 2);
            moth(c, c.x + Math.cos(a) * d + c.r(-1, 1), c.y + fall + c.r(0, 2), c.z + Math.sin(a) * d + c.r(-1, 1), c.r(-0.03, 0.03), -sp, c.r(-0.03, 0.03),
                    c.rf(0.5, 0.9), (int) Math.ceil(fall / sp) + 1, delay).drag(1.0F);
        }
        ring(c, c.x, c.y + 0.1, c.z, r, Math.max(6, land), MOTH_GOLD, 0.35F, 0);
        // 着いて弾ける
        ring(c, c.x, c.y + 0.1, c.z, r * 1.2F, 12, MOTH_PALE, 0.9F, land);
        for (int i = 0; i < 22; i++) {
            double a = c.ang(), v = c.r(0.2, 0.5);
            moth(c, c.x + Math.cos(a) * r * 0.3, c.y + 0.4, c.z + Math.sin(a) * r * 0.3, Math.cos(a) * v, c.r(0.1, 0.35), Math.sin(a) * v, c.rf(0.4, 0.7), c.ri(12, 20), land + c.ri(0, 2))
                    .drag(0.9F);
        }
        mothScales(c, c.x, c.y + 0.8, c.z, 14, r, 30, land);
        mothSmoke(c, c.x, c.y, c.z, 4, r * 0.6, 0.15, land);
    }

    /** 群れが散る。 */
    private static void mothBurst(Ctx c) {
        float r = c.size;
        mothFlash(c, c.y, r * 1.2F);
        ring(c, c.x, c.y - 2.0, c.z, r * 1.4F, 14, MOTH_PALE, 0.8F, 0);
        for (int i = 0; i < 240; i++) {
            double a = c.ang(), el = c.r(-0.6, 1.1), v = c.r(0.3, 0.9);
            moth(c, c.x, c.y + c.r(-1, 1), c.z, Math.cos(a) * Math.cos(el) * v, Math.sin(el) * v * 0.7, Math.sin(a) * Math.cos(el) * v, c.rf(0.45, 0.9), c.ri(20, 40), c.ri(0, 2))
                    .drag(0.92F).grav(-0.05F);
        }
        streaks(c, c.x, c.y, c.z, 16, 1.2, 0.2, MOTH_PALE, 1.2F);
        mothScales(c, c.x, c.y, c.z, 60, r * 1.2, 50, 2);
        mothSmoke(c, c.x, c.y - 2.0, c.z, 10, r, 0.3, 0);
        radiantBurst(at(c, c.x, c.y - 2.0, c.z, 0F, r * 1.4F, MOTH_PALE));
        stars(at(c, c.x, c.y + 1.0, c.z, 0F, 1.5F, MOTH_GOLD));                   // 目の回るような星(散らされた群れの混乱)
        shake(c, 0.6F, 10);
    }

    /** 群れが集まる。 */
    private static void mothGather(Ctx c) {
        float r = c.size;
        int ticks = Math.max(10, Math.round(c.yaw));
        for (int i = 0; i < 200; i++) {
            double a = c.ang(), d = r * c.r(0.6, 1.0), y = c.r(-2.5, 3.5);
            int life = c.ri(ticks / 2, ticks), delay = c.ri(0, Math.max(0, ticks - life));
            double sp = d / life;
            moth(c, c.x + Math.cos(a) * d, c.y + y, c.z + Math.sin(a) * d, 0, -y / life, 0, c.rf(0.45, 0.85), life, delay)
                    .orbit(c.x, c.z, c.r(0.12, 0.2), -sp).drag(1.0F);
        }
        for (int w = 0; w < ticks; w += 6) mothScales(c, c.x, c.y, c.z, 6, r * 0.5, 20, w);
        gather(at(c, c.x, c.y, c.z, 0F, r * 0.6F, MOTH_PALE));
        mothFlash(c, c.y, r * 0.6F);
    }

    /** 鱗粉の息。 */
    private static void mothBreath(Ctx c) {
        float len = c.size;
        int ticks = com.mmmo.mob.kinds.MothSwarm.BREATH_TICKS;
        double rad = Math.toRadians(c.yaw);
        double half = Math.toRadians(com.mmmo.mob.kinds.MothSwarm.BREATH_HALF);
        for (int w = 0; w < ticks; w += 1) {
            for (int i = 0; i < 4; i++) {
                double a = rad + c.r(-half, half), sp = c.r(0.55, 0.9), fx = -Math.sin(a), fz = Math.cos(a);
                c.add(ModParticles.FX_PUFF.get(), c.x + fx, c.y + c.r(1.0, 2.0), c.z + fz, fx * sp, c.r(-0.02, 0.04), fz * sp)
                        .size(c.rf(0.5, 0.8), c.rf(1.8, 2.8)).ease(0.6F).life((int) (len / sp) + c.ri(0, 4)).delay(w).drag(0.97F).alpha(0.5F, 0.1F, 0.5F)
                        .spin(c.rf(-0.05, 0.05), c.rf(0, 6.28)).color(mix(MOTH_GOLD, MOTH_DUSK, c.rf(0.1, 0.6)));
            }
            if (w % 2 == 0)
                for (int i = 0; i < 3; i++) {
                    double a = rad + c.r(-half, half), sp = c.r(0.6, 1.0);
                    moth(c, c.x - Math.sin(a), c.y + c.r(1.0, 2.2), c.z + Math.cos(a), -Math.sin(a) * sp, c.r(-0.03, 0.05), Math.cos(a) * sp, c.rf(0.35, 0.65),
                            (int) (len / sp) + 2, w).drag(0.97F);
                }
            if (w % 3 == 0) {
                double a = rad + c.r(-half, half), d = c.r(1, len);
                mothScales(c, c.x - Math.sin(a) * d, c.y + 1.4, c.z + Math.cos(a) * d, 3, 0.8, 40, w);
            }
        }
        shake(c, 0.2F, ticks);
    }

    /** 灯火の夜。 */
    private static void mothNight(Ctx c) {
        float r = c.size;
        int ticks = Math.max(20, Math.round(c.yaw));
        for (int w = 0; w < ticks; w += 3) {
            for (int i = 0; i < 10; i++) {                                       // 空を巡る蛾の大きな輪
                double a = c.ang(), d = r * c.r(0.55, 1.0);
                moth(c, c.x + Math.cos(a) * d, c.y + c.r(9, 14), c.z + Math.sin(a) * d, 0, c.r(-0.01, 0.01), 0, c.rf(0.6, 1.1), c.ri(30, 45), w)
                        .orbit(c.x, c.z, c.r(0.03, 0.05), 0).drag(1.0F);
            }
            for (int i = 0; i < 6; i++) {                                        // 星のように降る金の鱗粉
                double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
                c.add(ModParticles.FX_GLINT.get(), c.x + Math.cos(a) * d, c.y + c.r(8, 14), c.z + Math.sin(a) * d, 0, -c.r(0.06, 0.12), 0)
                        .size(c.rf(0.15, 0.3), 0.06F).life(c.ri(80, 120)).delay(w).alpha(1F, 0.1F, 0.7F).spin(c.rf(-0.1, 0.1), c.rf(0, 1.5)).color(MOTH_GOLD).glow();
            }
            if (w % 9 == 0) ring(c, c.x, c.y + 0.1, c.z, r, 14, MOTH_GOLD, 0.3F, w);
        }
        for (int i = 0; i < 20; i++) {                                           // 場を沈める暗い霞
            double a = c.ang(), d = r * Math.sqrt(c.rand.nextDouble());
            c.add(ModParticles.FX_PUFF.get(), c.x + Math.cos(a) * d, c.y + c.r(0.2, 1.5), c.z + Math.sin(a) * d, 0, 0.005, 0)
                    .size(c.rf(2.5, 3.5), c.rf(4.5, 6.0)).ease(0.5F).life(ticks).delay(c.ri(0, 10)).alpha(0.35F, 0.15F, 0.7F).spin(c.rf(-0.01, 0.01), c.rf(0, 6.28)).dim().color(MOTH_DUSK);
        }
        magicCircle(at(c, c.x, c.y, c.z, ticks, r * 0.55F, MOTH_GOLD));          // 場の真ん中の大きな金の陣
        group = GROUP_SKY;                                                        // 場が暗く沈み、頭上に灯(星)が瞬く
        starSky(at(c, c.x, c.y, c.z, ticks, r, MOTH_GOLD));
        group = 0;
        shake(c, 0.4F, 16);
    }

    /** 天降る大剣: 着く所へ空から光が差し、yaw tick 後に蛾の大剣がとんでもない速さで落ちて刺さる(爆発は MOTH_CRATER)。size = 円の半径。 */
    private static void mothSkyfall(Ctx c) {
        int land = Math.max(6, Math.round(c.yaw));
        float r = c.size;
        // 溜め: 空から差す細い光が太くなり、足元の陣と輪が締まる
        for (int w = 0; w < land; w += 4) beam(c, c.x, c.y, c.z, 40F, 0.2F + 1.2F * w / land, 0.05F, 6, MOTH_GOLD, 0.35F + 0.5F * w / land, w);
        for (int w = 0; w < land; w += 6) ring(c, c.x, c.y + 0.1, c.z, r * (1.4F - 0.9F * w / land), 8, MOTH_PALE, 0.7F, w);
        magicCircle(at(c, c.x, c.y, c.z, land, r * 0.8F, MOTH_GOLD));
        for (int i = 0; i < 40; i++) {                                           // 吸い込まれる蛾
            double a = c.ang(), d = r * c.r(0.8, 1.6);
            moth(c, c.x + Math.cos(a) * d, c.y + c.r(0.5, 4), c.z + Math.sin(a) * d, -Math.cos(a) * d / 20, -0.02, -Math.sin(a) * d / 20, c.rf(0.5, 0.9), 20, c.ri(0, Math.max(0, land - 20)))
                    .orbit(c.x, c.z, 0.15, -d / 22).drag(1.0F);
        }
        // 落ちる大剣(蛾で描いた刃・鍔・柄。切っ先が下)。最後の FALL tick で高さ FALL_H から地面まで
        final int FALL = 4;
        final double FALL_H = 46;
        double v = FALL_H / FALL, base = c.y + FALL_H;
        int d0 = land - FALL;
        double ax = c.rand.nextBoolean() ? 1 : 0, az = 1 - ax;                      // 刃の幅の向き(東西か南北)
        for (int i = 0; i < 260; i++) {
            double h, w;
            int part = i < 190 ? 0 : i < 230 ? 1 : 2;
            if (part == 0) {                                                      // 刃: 根元から切っ先へ、幅が先で細る
                h = c.r(0, 16);
                double half = 2.6 * (h < 13 ? 1 : (16 - h) / 3);
                w = c.rand.nextInt(3) == 0 ? (c.rand.nextBoolean() ? half : -half) : c.r(-half, half);
            } else if (part == 1) {                                               // 鍔
                h = 16 + c.r(0, 0.8);
                w = c.r(-5, 5);
            } else {                                                              // 柄と柄頭
                h = 16.8 + c.r(0, 6);
                w = c.r(-0.5, 0.5);
            }
            moth(c, c.x + ax * w, base + h, c.z + az * w, 0, -v, 0, c.rf(0.6, 1.0), FALL + 1, d0).drag(1.0F);
        }
        for (int i = 0; i < 16; i++) {                                            // 落ちる筋
            double w = c.r(-3, 3);
            c.add(ModParticles.FX_STREAK.get(), c.x + ax * w, base + c.r(4, 20), c.z + az * w, 0, -v * 1.2, 0)
                    .size(c.rf(3, 5), 0.5F).life(FALL + 2).delay(d0).drag(1.0F).alpha(1F, 0F, 0.8F).align(false).color(MOTH_PALE).glow();
        }
        beam(c, c.x, c.y, c.z, 50F, 3.2F, 0.4F, FALL + 4, WHITE, 1F, d0);             // 落ちる瞬間の白い光の柱
    }

    /** 天降る大剣の着弾: 白い閃光・幾重もの衝撃の輪・光の柱・空へ噴く蛾と金の火の粉・飛ぶ土と岩・這う煙・地割れ・残る大剣の光。size = 半径。 */
    private static void mothCrater(Ctx c) {
        float r = c.size;
        mothFlash(c, c.y + 1.0, 8F);
        mothFlash(c, c.y + 4.0, 8F);
        for (int i = 0; i < 4; i++) ring(c, c.x, c.y + 0.1, c.z, r * (0.8F + 0.5F * i), 12 + i * 4, i % 2 == 0 ? WHITE : MOTH_GOLD, 1F - 0.15F * i, i * 2);
        shockwave(at(c, c.x, c.y, c.z, 0F, r * 1.2F, MOTH_GOLD));
        radiantBurst(at(c, c.x, c.y, c.z, 0F, r * 1.5F, MOTH_PALE));
        bossImpact(at(c, c.x, c.y, c.z, 0F, r, MOTH_GOLD));
        beam(c, c.x, c.y, c.z, 30F, 2.4F, 0.3F, 16, MOTH_GOLD, 1F, 0);
        beam(c, c.x, c.y, c.z, 22F, 4.0F, 1.0F, 10, WHITE, 0.8F, 0);
        for (int i = 0; i < 300; i++) {                                           // 空へ噴いて散る蛾
            double a = c.ang(), el = c.r(0.2, 1.4), sp = c.r(0.4, 1.3);
            moth(c, c.x, c.y + 0.6, c.z, Math.cos(a) * Math.cos(el) * sp, Math.sin(el) * sp, Math.sin(a) * Math.cos(el) * sp, c.rf(0.5, 1.0), c.ri(26, 50), c.ri(0, 4))
                    .drag(0.93F).grav(0.15F);
        }
        for (int i = 0; i < 60; i++) {                                            // 金の火の粉
            double a = c.ang(), sp = c.r(0.3, 0.9);
            c.add(ModParticles.FX_EMBER.get(), c.x, c.y + 0.5, c.z, Math.cos(a) * sp, c.r(0.4, 1.1), Math.sin(a) * sp)
                    .size(c.rf(0.15, 0.3), 0.08F).life(c.ri(30, 60)).delay(c.ri(0, 4)).grav(0.6F).drag(0.96F).alpha(1F, 0F, 0.7F).color(MOTH_EMBER).glow();
        }
        chunks(c, c.x, c.y, c.z, 40, 0.5, r * 0.6, 0.6, 0.9, ROCK, 0.6F);
        puffs(c, c.x, c.y, c.z, 30, 0.5, r, 0.5, 0.15, mix(MOTH_DUSK, ROCK, 0.5F), 2.4F, 0.6F);
        crack(at(c, c.x, c.y, c.z, 0F, r * 2.2F, MOTH_GOLD), r * 2.2F, 80);
        streaks(c, c.x, c.y + 1, c.z, 30, 1.6, 0.6, MOTH_PALE, 1.8F);
        mothScales(c, c.x, c.y + 2, c.z, 80, r * 1.2, 60, 4);
        // 刺さったまま光る大剣の名残(少しの間立ち、粒になって崩れる)
        for (int i = 0; i < 90; i++) {
            double h = c.r(-1, 8), w = c.r(-1.6, 1.6) * (h < 6 ? 1 : 0.3);
            c.add(ModParticles.FX_MOTE.get(), c.x + w * 0.7, c.y + h, c.z + w * 0.7, 0, 0.005, 0).size(0.45F, 0.3F).life(c.ri(30, 50)).delay(c.ri(0, 4)).alpha(0.9F, 0F, 0.6F)
                    .color(i % 3 == 0 ? WHITE : MOTH_GOLD).glow();
        }
        shake(c, 1.6F, 24);
    }
}
