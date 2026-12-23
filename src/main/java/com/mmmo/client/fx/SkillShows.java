package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModParticles;
import com.mmmo.mob.fx.MobFx;
import com.mmmo.mob.fx.MobFxPayload;
import com.mmmo.skill.fx.SkillFx;
import com.mmmo.skill.fx.SkillFxPayload;
import com.mmmo.skill.fx.SkillShowPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * スキルごとの自作の演出(依頼者の指示 2026-11-20「全スキルのエフェクトを自作して凝って」)。クライアントだけ。
 * 1 つのスキルに、層を重ねる: 構えの光 → 刃の軌跡(体の向きの面で、動きの頂点の時刻に合わせる)→ 当たりの閃き・火花・輪 → 余韻(漂う粒・土煙)。
 * 部品: 刃の弧(どの傾きの面でも)・螺旋・光の柱・紋・火花・光の筋・輪・閃光・破片・画面の揺れ、と前からの形(SkillFxClient)と敵の技の部品(MobFxClient)。
 * 時刻は tick。0 = 効果が出た時(動きの「当たりの始まり」)。h(i) = 連撃の i 番目の当たり(動きの表の hits)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class SkillShows {

    private static final int WHITE = 0xFFFFFF, BLACK = 0x000000;
    private static final Map<String, Consumer<S>> SHOWS = new HashMap<>();
    private static final List<Object[]> LATER = new ArrayList<>();

    private SkillShows() {}

    /** 設定で粒が間引かれた時の、どこにも出ない空の粒の絵(SkillFxClient と同じ)。 */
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

    /** 組み立てのあるスキル(テストと確認用)。 */
    public static java.util.Set<String> known() {
        return java.util.Collections.unmodifiableSet(SHOWS.keySet());
    }

    public static void play(SkillShowPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        S s = new S(mc, p);
        Consumer<S> show = SHOWS.get(p.skill());
        if (show != null) show.accept(s);
        else s.generic();
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (LATER.isEmpty()) return;
        List<Runnable> due = new ArrayList<>();
        for (Iterator<Object[]> it = LATER.iterator(); it.hasNext(); ) {
            Object[] t = it.next();
            int left = (Integer) t[0] - 1;
            if (left <= 0) {
                due.add((Runnable) t[1]);
                it.remove();
            } else t[0] = left;
        }
        if (Minecraft.getInstance().level == null) return;
        for (Runnable r : due) r.run();
    }

    // ================================================================== 部品

    /** 1 回の演出の場(使った人の足元・向き・色・連撃の時刻)。 */
    static final class S {
        final Minecraft mc;
        final ClientLevel level;
        final RandomSource rand;
        final SkillShowPayload p;
        final double x, y, z;
        final float yaw;
        final int c, hot, pale, deep;
        final boolean ult;
        final double fx, fz, lx, lz;

        S(Minecraft mc, SkillShowPayload p) {
            this.mc = mc;
            this.level = mc.level;
            this.rand = mc.level.random;
            this.p = p;
            this.x = p.x();
            this.y = p.y();
            this.z = p.z();
            this.yaw = p.yaw();
            this.c = p.color() & 0xFFFFFF;
            this.hot = MobFxClient.mix(c, WHITE, 0.55F);
            this.pale = MobFxClient.mix(c, WHITE, 0.8F);
            this.deep = MobFxClient.mix(c, BLACK, 0.45F);
            this.ult = p.ultimate();
            double a = Math.toRadians(yaw);
            this.fx = -Math.sin(a);
            this.fz = Math.cos(a);
            this.lx = Math.cos(a);
            this.lz = Math.sin(a);
        }

        // ---- 時刻と場所

        /** 効果が出る時刻(動きの始まりから。構えの演出はこれより前)。 */
        int e() {
            return p.lead();
        }

        /** 連撃の i 番目の当たりの時刻(動きの始まりから)。 */
        int h(int i) {
            int[] hs = p.hits();
            return p.lead() + (hs.length == 0 ? 0 : hs[Math.max(0, Math.min(hs.length - 1, i))]);
        }

        int hits() {
            return Math.max(1, p.hits().length);
        }

        int last() {
            return h(hits() - 1);
        }

        /** 体から: 前 f・上 u・左 l(ブロック)。 */
        Vec3 at(double f, double u, double l) {
            return new Vec3(x + fx * f + lx * l, y + u, z + fz * f + lz * l);
        }

        Vec3 look() {
            return new Vec3(fx, 0, fz);
        }

        /** 使った人(居なければ足元の場所)。付いて回る演出に。 */
        Vec3 body(double up) {
            Entity e = level.getEntity(p.entity());
            return e == null ? new Vec3(x, y + up, z) : e.position().add(0, up, 0);
        }

        /** 見ている先(届く距離まで、ブロックに当たった所。居なければ前)。 */
        Vec3 target(double reach) {
            Entity e = level.getEntity(p.entity());
            if (e == null) return at(reach, 0, 0);
            Vec3 from = e.getEyePosition(), to = from.add(e.getLookAngle().scale(reach));
            return level.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, e)).getLocation();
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

        int either(int a, int b) {
            return rand.nextBoolean() ? a : b;
        }

        void later(int ticks, Runnable r) {
            if (ticks <= 0) r.run();
            else LATER.add(new Object[]{ticks, r});
        }

        FxParticle add(SimpleParticleType type, Vec3 pos, double dx, double dy, double dz) {
            Particle q = mc.particleEngine.createParticle(type, pos.x, pos.y, pos.z, dx, dy, dz);
            return q instanceof FxParticle f ? f : new FxParticle(level, pos.x, pos.y, pos.z, 0, 0, 0, FxParticle.Kind.MOTE, DUMMY);
        }

        // ---- 前からの形と敵の技の部品(遅らせて出せる)

        void kind(int d, SkillFx.Kind k, Vec3 pos, float size, float angle) {
            later(d, () -> SkillFxClient.play(new SkillFxPayload(k, pos.x, pos.y, pos.z, yaw, size, angle, c, ult)));
        }

        void kind(int d, SkillFx.Kind k, Vec3 pos, float yawAt, float size, float angle, int color, boolean heavy) {
            later(d, () -> SkillFxClient.play(new SkillFxPayload(k, pos.x, pos.y, pos.z, yawAt, size, angle, color, heavy)));
        }

        void mob(int d, MobFx.Kind k, Vec3 pos, float size, int color) {
            later(d, () -> MobFxClient.play(new MobFxPayload(k, pos.x, pos.y, pos.z, yaw, size, color)));
        }

        void flash(int d, Vec3 pos, float size, int color) {
            later(d, () -> {
                Particle f = mc.particleEngine.createParticle(ModParticles.HIT_FLASH.get(), pos.x, pos.y, pos.z, size, 0, 0);
                if (f != null) f.setColor((color >> 16 & 0xFF) / 255F, (color >> 8 & 0xFF) / 255F, (color & 0xFF) / 255F);
            });
        }

        void shake(int d, float amp, int ticks) {
            later(d, () -> {
                if (mc.player == null) return;
                double dist = Math.sqrt(mc.player.distanceToSqr(x, y, z));
                if (dist > MobFxClient.SHAKE_RANGE) return;
                CameraShake.add(Math.min(MobFxClient.SHAKE_MAX, amp) * (float) (1.0 - dist / MobFxClient.SHAKE_RANGE), ticks);
            });
        }

        // ---- 新しい部品

        /** 地面の輪(広がって消える)。 */
        void ring(int d, Vec3 pos, float radius, int life, int color, float alpha) {
            float sz = radius / MobFxClient.RING_REACH;
            add(ModParticles.FX_RING.get(), pos.add(0, 0.05, 0), 0, 0, 0).size(sz * 0.2F, sz).ease(0.5F).life(life).alpha(alpha, 0F, 0.55F).color(color).delay(d).yaw(rf(0, 360));
        }

        /** 回る紋(足元。二重の輪と、縁を回る粒)。 */
        void sigil(int d, Vec3 pos, float radius, int life, int color) {
            float sz = radius / MobFxClient.RING_REACH;
            add(ModParticles.FX_RING.get(), pos.add(0, 0.06, 0), 0, 0, 0).size(sz, sz).life(life).alpha(0.9F, 0.15F, 0.5F).spin(0.05F, 0).color(color).delay(d);
            add(ModParticles.FX_RING.get(), pos.add(0, 0.07, 0), 0, 0, 0).size(sz * 0.6F, sz * 0.6F).life(life).alpha(0.8F, 0.15F, 0.5F).spin(-0.08F, 1).color(MobFxClient.mix(color, WHITE, 0.5F)).delay(d);
            int n = Mth.clamp(Math.round(radius * 8), 8, 40);
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n;
                add(ModParticles.FX_MOTE.get(), new Vec3(pos.x + Math.cos(a) * radius, pos.y + 0.1, pos.z + Math.sin(a) * radius), 0, 0.01, 0)
                        .orbit(pos.x, pos.z, 0.12, 0).size(0.1F, 0.03F).life(Math.max(10, life - 6)).delay(d + ri(0, 4)).alpha(1F, 0.2F, 0.5F).color(i % 2 == 0 ? color : WHITE);
            }
        }

        /** 刃の弧: 体の高さ up の所を中心に、半径 r で、体の向きからの角度 a0 → a1(度。+ = 左)を dur tick で描く。roll = 弧の面の傾き(+ = 左を上げる)。 */
        void arc(int d, float a0, float a1, float roll, float radius, float up, int dur, int color) {
            int n = Mth.clamp(Math.round(Math.abs(a1 - a0) / 6F), 8, 60);
            double cr = Math.cos(Math.toRadians(roll)), sr = Math.sin(Math.toRadians(roll));
            Vec3 prev = null;
            for (int i = 0; i <= n; i++) {
                double t = i / (double) n;
                double a = Math.toRadians(a0 + (a1 - a0) * t);
                double lat = Math.sin(a) * radius, fw = Math.cos(a) * radius;
                double l2 = lat * cr, u2 = lat * sr;
                Vec3 pos = at(fw, up + u2, l2);
                int dl = d + (int) Math.round(t * dur);
                Vec3 tan = prev == null ? Vec3.ZERO : pos.subtract(prev).scale(0.35);
                add(ModParticles.FX_GLINT.get(), pos, tan.x, tan.y, tan.z).size(0.2F, 0.04F).life(ri(5, 8)).delay(dl).drag(0.8F).alpha(1F, 0F, 0.5F).color(WHITE);
                add(ModParticles.FX_MOTE.get(), pos, tan.x * 0.5, tan.y * 0.5, tan.z * 0.5).size(0.32F, 0.06F).life(ri(7, 11)).delay(dl).drag(0.85F).alpha(0.85F, 0F, 0.5F).color(color);
                if (i % 2 == 0 && prev != null)
                    add(ModParticles.FX_STREAK.get(), pos, tan.x, tan.y, tan.z).size(0.6F, 0.12F).life(ri(4, 7)).delay(dl).drag(0.8F).alpha(0.9F, 0F, 0.5F).align(false).color(MobFxClient.mix(color, WHITE, 0.4F));
                prev = pos;
            }
        }

        /** 火花: その場から外へ散る(重さで落ちる)。 */
        void sparks(int d, Vec3 pos, int n, double speed, int color) {
            for (int i = 0; i < n; i++) {
                double a = ang(), el = r(-0.5, 1.0), v = speed * r(0.5, 1.2);
                add(ModParticles.FX_GLINT.get(), pos, Math.cos(a) * Math.cos(el) * v, Math.sin(el) * v, Math.sin(a) * Math.cos(el) * v)
                        .size(rf(0.08, 0.16), 0.02F).life(ri(7, 14)).delay(d + ri(0, 1)).drag(0.88F).grav(0.35F).alpha(1F, 0F, 0.6F).color(rand.nextInt(3) == 0 ? WHITE : color);
            }
        }

        /** 光の筋: その場から外へ(水平に開く。up > 0 なら上向きも)。 */
        void streaks(int d, Vec3 pos, int n, double speed, double up, int color) {
            for (int i = 0; i < n; i++) {
                double a = ang(), v = speed * r(0.6, 1.2);
                add(ModParticles.FX_STREAK.get(), pos, Math.cos(a) * v, r(0, up), Math.sin(a) * v).size(rf(0.4, 0.8), 0.12F).life(ri(6, 10)).delay(d + ri(0, 2)).drag(0.85F)
                        .alpha(0.9F, 0F, 0.5F).align(false).color(either(color, WHITE));
            }
        }

        /** 前へ飛ぶ光の筋(向き dir)。 */
        void jet(int d, Vec3 pos, Vec3 dir, int n, double speed, double spread, int color) {
            for (int i = 0; i < n; i++) {
                Vec3 v = dir.normalize().scale(speed * r(0.6, 1.2)).add(r(-spread, spread), r(-spread, spread), r(-spread, spread));
                add(ModParticles.FX_STREAK.get(), pos, v.x, v.y, v.z).size(rf(0.5, 0.9), 0.12F).life(ri(6, 10)).delay(d + ri(0, 2)).drag(0.88F).alpha(0.95F, 0F, 0.5F).align(false).color(either(color, WHITE));
            }
        }

        /** 螺旋: a から b へ、半径 radius で turns 回巻きながら dur tick で伸びる。 */
        void spiral(int d, Vec3 a, Vec3 b, double radius, double turns, int dur, int color) {
            Vec3 ax = b.subtract(a);
            double len = ax.length();
            if (len < 1e-3) return;
            Vec3 w = ax.scale(1 / len);
            Vec3 u = Math.abs(w.y) < 0.9 ? w.cross(new Vec3(0, 1, 0)).normalize() : w.cross(new Vec3(1, 0, 0)).normalize();
            Vec3 v = w.cross(u);
            int n = Mth.clamp((int) Math.round(len * 10), 10, 80);
            for (int k = 0; k < 2; k++) {
                for (int i = 0; i <= n; i++) {
                    double t = i / (double) n, ang = t * turns * Math.PI * 2 + k * Math.PI;
                    Vec3 pos = a.add(ax.scale(t)).add(u.scale(Math.cos(ang) * radius)).add(v.scale(Math.sin(ang) * radius));
                    add(ModParticles.FX_MOTE.get(), pos, w.x * 0.02, w.y * 0.02, w.z * 0.02).size(0.16F, 0.03F).life(ri(8, 13)).delay(d + (int) (t * dur)).alpha(1F, 0F, 0.55F)
                            .color(k == 0 ? color : WHITE);
                }
            }
        }

        /** 光の柱: 地面から立ちのぼる粒の柱。 */
        void pillar(int d, Vec3 pos, double height, double radius, int life, int color) {
            int n = Mth.clamp((int) Math.round(height * 8 + radius * 10), 12, 70);
            for (int i = 0; i < n; i++) {
                double a = ang(), rr = radius * Math.sqrt(rand.nextDouble());
                add(i % 3 == 0 ? ModParticles.FX_STREAK.get() : ModParticles.FX_MOTE.get(), new Vec3(pos.x + Math.cos(a) * rr, pos.y + r(0, height * 0.3), pos.z + Math.sin(a) * rr),
                        0, height / life * r(0.8, 1.6), 0).size(i % 3 == 0 ? 0.7F : 0.18F, 0.05F).life(ri(life / 2, life)).delay(d + ri(0, 4)).alpha(0.9F, 0.1F, 0.5F).align(false)
                        .color(rand.nextInt(3) == 0 ? WHITE : color);
            }
        }

        /** 集まる光(構え): 周りから体へ寄る粒。 */
        void gather(int d, Vec3 pos, double radius, int n, int dur, int color) {
            for (int i = 0; i < n; i++) {
                double a = ang(), el = r(-0.3, 0.8);
                Vec3 from = pos.add(Math.cos(a) * Math.cos(el) * radius, Math.sin(el) * radius, Math.sin(a) * Math.cos(el) * radius);
                Vec3 v = pos.subtract(from).scale(1.0 / dur);
                add(ModParticles.FX_MOTE.get(), from, v.x, v.y, v.z).size(0.14F, 0.05F).life(dur).delay(d + ri(0, 3)).alpha(0.2F, 0.6F, 0.1F).color(either(color, WHITE));
            }
        }

        /** 破片(色つきの塊が跳ねる)。 */
        void shards(int d, Vec3 pos, int n, double speed, int color) {
            for (int i = 0; i < n; i++) {
                double a = ang();
                add(ModParticles.FX_CHUNK.get(), pos, Math.cos(a) * speed * r(0.3, 1), r(0.15, 0.4) * speed * 2, Math.sin(a) * speed * r(0.3, 1)).size(rf(0.1, 0.22), 0.06F)
                        .life(ri(14, 22)).delay(d).grav(1F).spin(rf(-0.3F, 0.3F), rf(0, 6.28F)).alpha(1F, 0F, 0.3F).color(either(color, MobFxClient.mix(color, BLACK, 0.3F))).solid(true);
            }
        }

        /** 漂う粒(範囲に湧いて立ちのぼる)。 */
        void drift(int d, Vec3 pos, double radius, int n, int life, int color, SimpleParticleType type) {
            for (int i = 0; i < n; i++) {
                double a = ang(), rr = radius * Math.sqrt(rand.nextDouble());
                add(type, new Vec3(pos.x + Math.cos(a) * rr, pos.y + r(0, 0.6), pos.z + Math.sin(a) * rr), r(-0.01, 0.01), r(0.02, 0.07), r(-0.01, 0.01))
                        .size(rf(0.1, 0.22), 0.04F).life(ri(life / 2, life)).delay(d + ri(0, life / 3)).drag(0.95F).alpha(0.85F, 0.2F, 0.6F).color(either(color, WHITE));
            }
        }

        /** 煙(暗い色の puff)。 */
        void smoke(int d, Vec3 pos, double radius, int n, int color) {
            for (int i = 0; i < n; i++) {
                double a = ang(), rr = radius * Math.sqrt(rand.nextDouble());
                add(ModParticles.FX_PUFF.get(), new Vec3(pos.x + Math.cos(a) * rr, pos.y + r(0.1, 1.2), pos.z + Math.sin(a) * rr), Math.cos(a) * 0.04, r(0.01, 0.04), Math.sin(a) * 0.04)
                        .size(rf(0.6, 1.0), rf(1.4, 2.2)).life(ri(24, 40)).delay(d + ri(0, 6)).drag(0.92F).alpha(0.7F, 0.1F, 0.6F).dim().color(color);
            }
        }

        /** 通った線の残光(a から b)。 */
        void trail(int d, Vec3 a, Vec3 b, int dur, int color) {
            Vec3 ab = b.subtract(a);
            int n = Mth.clamp((int) Math.round(ab.length() * 6), 6, 60);
            Vec3 dir = ab.normalize();
            for (int i = 0; i <= n; i++) {
                double t = i / (double) n;
                Vec3 pos = a.add(ab.scale(t)).add(r(-0.25, 0.25), r(0.3, 1.6), r(-0.25, 0.25));
                add(ModParticles.FX_STREAK.get(), pos, dir.x * 0.3, 0, dir.z * 0.3).size(0.8F, 0.15F).life(ri(6, 10)).delay(d + (int) (t * dur)).drag(0.85F).alpha(0.9F, 0.05F, 0.5F)
                        .align(false).color(either(color, WHITE));
                if (i % 3 == 0) add(ModParticles.FX_PUFF.get(), a.add(ab.scale(t)).add(0, 0.15, 0), 0, 0.02, 0).size(0.3F, 0.8F).life(ri(10, 16)).delay(d + (int) (t * dur))
                        .drag(0.9F).alpha(0.45F, 0.1F, 0.4F).dim().color(MobFxClient.DUST);
            }
        }

        /** 当たりの決め: 閃光・火花・小さな輪(強さ k)。 */
        void hit(int d, Vec3 pos, float k, int color) {
            flash(d, pos, 1.2F * k, MobFxClient.mix(color, WHITE, 0.5F));
            sparks(d, pos, Math.round(8 * k), 0.25 * k, color);
            later(d, () -> mc.particleEngine.createParticle(ModParticles.HIT_RING.get(), pos.x, pos.y, pos.z, k, 0, 0));
        }

        /** 体に纏う螺旋(付いて回らない: 足元の場所で)。 */
        void aura(int d, Vec3 pos, double radius, double height, int life, int color) {
            for (int k = 0; k < 3; k++) {
                for (int i = 0; i < 16; i++) {
                    double a = i * 0.5 + k * Math.PI * 2 / 3;
                    add(ModParticles.FX_MOTE.get(), new Vec3(pos.x + Math.cos(a) * radius, pos.y + i * height / 16, pos.z + Math.sin(a) * radius), 0, 0.03, 0)
                            .orbit(pos.x, pos.z, 0.25, 0).size(0.12F, 0.04F).life(life).delay(d + i).alpha(1F, 0.1F, 0.6F).color(k == 0 ? WHITE : color);
                }
            }
        }

        /** 前からの形(組み立ての無いスキル)。 */
        void generic() {
            Vec3 feet = new Vec3(x, y, z);
            switch (p.effect()) {
                case "area" -> {
                    if (p.lunge() > 0) kind(0, SkillFx.Kind.DASH, feet, p.lunge() * 2.5F, 0);
                    if (p.angle() >= 300F) kind(0, SkillFx.Kind.NOVA, at(p.forward(), 0, 0), p.radius(), 360);
                    else kind(0, SkillFx.Kind.SLASH, feet, p.radius() + p.forward(), p.angle());
                }
                case "projectile" -> kind(0, SkillFx.Kind.MUZZLE, at(0.8, 1.4, 0), 1F, 0);
                case "field", "summon" -> kind(0, SkillFx.Kind.CIRCLE, feet, Math.max(2F, p.radius()), 0);
                case "buff" -> kind(0, SkillFx.Kind.AURA, feet, 1F, 0);
                case "taunt" -> kind(0, SkillFx.Kind.TAUNT, feet, yaw, p.radius(), 0, 0xFF4030, ult);
                case "heal" -> kind(0, SkillFx.Kind.HEAL, feet, p.radius(), 0);
                case "revive" -> kind(0, SkillFx.Kind.REVIVE, feet, 2F, 0);
                default -> kind(0, SkillFx.Kind.CIRCLE, feet, 1.6F, 0);
            }
        }
    }

    // ================================================================== スキルごとの組み立て

    private static void put(String id, Consumer<S> show) {
        SHOWS.put(id, show);
    }

    static {
        SkillShowRecipes.register(SkillShows::put);
        BookShowRecipes.register(SkillShows::put);   // 見本帳の案を使うスキルを置き換える(2026-12-23)
    }
}
