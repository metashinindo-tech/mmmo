package com.mmmo.client.fx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * ドット調の打撃の粒(依頼者の指示 2026-11-24「添付した動画のようなドット調に」。絵は tools/gen_pixel_fx.py)。
 * 手本の動画のとおり、画面を向く板だけでなく、立体の向きを持つ板で描く:
 * - 炎の花びら・棘: 当たった所を根元に、決めた向きへ伸びる十字の板(どこから見ても形が分かる)。出始めにすぐ伸び切り、コマ送りで燃え尽きる。
 * - 魔法陣の輪: 決めた面(攻撃の向き)に置き、回りながら広がる。
 * - 地面の跡: 地面に寝かせる。かけら: 面ごとに明るさの違う小さな立方体が回りながら落ちて弾む。
 * - 斬撃: 画面を向く板。
 * 色は絵に焼き込んだ属性の 8 段の色。半透明でぼかさない(資料 10.5)。
 */
public class PixelParticle extends TextureSheetParticle {

    /** 形・描き方・絵の種類とコマの数(gen_pixel_fx.py の SHAPES と同じ)。 */
    public enum Shape {
        PETAL(3, 4), SHARD(2, 2), RING(2, 3), SPLAT(3, 2), CUBE(1, 1), SLASH(1, 3),
        /** 組み合わせのエフェクト(tools/gen_mix_fx.py と同じ数): 手で置いた 8×8 の粒(きらめき・火花・煙玉)と、熱の計算で作った炎(背の高い炎・小さな炎・弾ける炎)。 */
        MIX_GLINT(1, 4), MIX_SPARK(1, 3), MIX_PUFF(1, 4), FIRE_TALL(2, 16), FIRE_SMALL(2, 13), FIRE_BURST(2, 9),
        /** 案3 の当たり(依頼者の決定 2026-11-25): 薙ぎの弧(32×16。横長の板)と小さな閃光(48×48)。 */
        MIX_ARC(1, 4), MIX_FLASH(1, 3),
        /** Ink Studio で焼いた煙(32×32、8 コマ。tools/gen_ink_smoke.py。依頼者の指示 2026-11-25)。 */
        MIX_SMOKE(1, 8),
        /** 色の巡りの当たり(見本帳 第3版の案1。依頼者の決定 2026-11-26。tools/gen_cycle_fx.py): 通常の放射 10 コマ、クリティカルの放射と輪 14 コマ。1 コマ = 1 tick。 */
        CYC_HIT(1, 10), CYC_CRIT(1, 14), CYC_RING(1, 14);

        public final int variants, frames;

        Shape(int variants, int frames) {
            this.variants = variants;
            this.frames = frames;
        }
    }

    /** 属性の色の順(gen_pixel_fx.py の ORDER と同じ)。 */
    public static final int PHYS = 0, FIRE = 1, ICE = 2, THUNDER = 3, WIND = 4, DARK = 5, HOLY = 6, PALETTES = 7;
    /** 花びら・棘が伸び切るまでの、寿命に対する割合。 */
    public static final float GROW = 0.22F;
    /** 立方体の面の明るさ(上・下・南北・東西)。 */
    private static final float[] FACE_SHADE = {1F, 0.5F, 0.8F, 0.65F};

    private final Shape shape;
    private final SpriteSet sprites;
    private int palette, variant, delay;
    private float size0 = 0.5F, size1 = 0.5F, length = 1F, spin;
    private final Vector3f dir = new Vector3f(0, 1, 0), normal = new Vector3f(0, 1, 0);
    private final Quaternionf turn = new Quaternionf(), oTurn = new Quaternionf();
    private final Vector3f turnAxis = new Vector3f(1, 0, 0);
    private float turnSpeed;
    private boolean bright = true, flip;
    /** コマの進め方: step = 1 コマの長さ(tick。0 = 寿命で等分)、loop0〜loop1 = 燃えている間に繰り返すコマ(-1 = 繰り返さない)。 */
    private int step, loop0 = -1, loop1;

    public PixelParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, Shape shape, SpriteSet sprites) {
        super(level, x, y, z);
        this.shape = shape;
        this.sprites = sprites;
        this.xd = dx;
        this.yd = dy;
        this.zd = dz;
        this.gravity = 0F;
        this.friction = 1F;
        this.hasPhysics = false;
        this.lifetime = 8;
        this.variant = level.random.nextInt(shape.variants);
        frame();
    }

    /** 0xRRGGBB の色に一番近い属性の色(彩度が低ければ物理)。 */
    public static int paletteOf(int rgb) {
        float[] hsb = java.awt.Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null);
        if (hsb[1] < 0.28F) return PHYS;
        float h = hsb[0] * 360F;
        if (h < 25F || h >= 340F) return FIRE;
        if (h < 48F) return HOLY;
        if (h < 72F) return THUNDER;
        if (h < 170F) return WIND;
        if (h < 250F) return ICE;
        return DARK;
    }

    // ---- 出す側が決める物(つなげて書ける)

    public PixelParticle palette(int p) {
        this.palette = Mth.clamp(p, 0, PALETTES - 1);
        frame();
        return this;
    }

    public PixelParticle life(int ticks) {
        this.lifetime = Math.max(1, ticks);
        return this;
    }

    public PixelParticle delay(int ticks) {
        this.delay = Math.max(0, ticks);
        return this;
    }

    /** 大きさ(板の半分の幅、ブロック)。初め → 終わり(初めが速く広がる)。 */
    public PixelParticle size(float from, float to) {
        this.size0 = from;
        this.size1 = to;
        return this;
    }

    /** 花びら・棘: 根元から先への向きと長さ(ブロック)。 */
    public PixelParticle reach(float x, float y, float z, float len) {
        this.dir.set(x, y, z).normalize();
        this.length = len;
        return this;
    }

    /** 輪: 板の面の向き(法線)。 */
    public PixelParticle facing(float x, float y, float z) {
        this.normal.set(x, y, z).normalize();
        return this;
    }

    /** 回る速さ(ラジアン/tick)と初めの角度。輪は面の中で、斬撃は画面の中で回る。 */
    public PixelParticle spin(float perTick, float start) {
        this.spin = perTick;
        this.roll = this.oRoll = start;
        return this;
    }

    /** 立方体の転がり(軸は乱数、速さはラジアン/tick)。 */
    public PixelParticle tumble(float perTick) {
        this.turnAxis.set(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F).normalize();
        this.turnSpeed = perTick;
        this.turn.rotateAxis(random.nextFloat() * Mth.TWO_PI, turnAxis);
        this.oTurn.set(turn);
        return this;
    }

    public PixelParticle grav(float g) {
        this.gravity = g;
        return this;
    }

    public PixelParticle drag(float f) {
        this.friction = f;
        return this;
    }

    /** 地形に当たる(かけら)。 */
    public PixelParticle solid() {
        this.hasPhysics = true;
        return this;
    }

    /** 周りの明るさで描く(かけら・地面の跡)。 */
    public PixelParticle dim() {
        this.bright = false;
        return this;
    }

    /** 1 コマを ticks tick で進める(寿命で等分しない)。 */
    public PixelParticle step(int ticks) {
        this.step = Math.max(1, ticks);
        frame();
        return this;
    }

    /** 炎: 点く(0〜from)→ 燃える(from〜to を繰り返す)→ 消える(to〜最後。寿命の終わりに合わせる)。 */
    public PixelParticle loop(int from, int to, int ticks) {
        this.loop0 = from;
        this.loop1 = Math.max(from + 1, to);
        return step(ticks);
    }

    /** 絵を左右に返す。 */
    public PixelParticle flip(boolean on) {
        this.flip = on;
        return this;
    }

    private void frame() {
        int f = shape.frames == 1 ? 0 : Math.min(shape.frames - 1, age * shape.frames / Math.max(1, lifetime));
        if (step > 0) {
            f = Math.max(0, age) / step;
            if (loop0 >= 0 && f >= loop0) {
                int left = (lifetime - age) / step, tail = shape.frames - loop1;
                f = left < tail ? shape.frames - 1 - left : loop0 + (f - loop0) % (loop1 - loop0);
            }
            f = Mth.clamp(f, 0, shape.frames - 1);
        }
        int per = shape.variants * shape.frames;
        int index = palette * per + variant * shape.frames + f;
        setSprite(sprites.get(index, PALETTES * per - 1));
    }

    // ---- 動き

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        oRoll = roll;
        oTurn.set(turn);
        if (delay > 0) {
            delay--;
            return;
        }
        if (age++ >= lifetime) {
            remove();
            return;
        }
        yd -= 0.04 * gravity;
        move(xd, yd, zd);
        xd *= friction;
        yd *= friction;
        zd *= friction;
        if (onGround) {
            xd *= 0.55;
            zd *= 0.55;
            if (yd < 0 && shape == Shape.CUBE) yd = -yd * 0.35;   // 弾む
            turnSpeed *= 0.6F;
        }
        roll += spin;
        if (turnSpeed != 0F) turn.rotateAxis(turnSpeed, turnAxis);
        frame();
    }

    @Override
    public AABB getRenderBoundingBox(float partialTicks) {
        return getBoundingBox().inflate(Math.max(length, Math.max(size0, size1)) + 0.5);
    }

    // ---- 描き方

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        if (delay > 0) return;
        float t = Mth.clamp((age + partialTick) / lifetime, 0F, 1F);
        float s = Mth.lerp(1F - (1F - t) * (1F - t) * (1F - t), size0, size1);   // すぐに 9 割まで広がり、残りをゆっくり(資料 6)
        var cam = camera.getPosition();
        Vector3f p = new Vector3f((float) (Mth.lerp(partialTick, xo, x) - cam.x), (float) (Mth.lerp(partialTick, yo, y) - cam.y), (float) (Mth.lerp(partialTick, zo, z) - cam.z));
        int light = bright ? 0xF000F0 : getLightColor(partialTick);
        float u0 = getU0(), u1 = getU1(), v0 = getV0(), v1 = getV1();
        switch (shape) {
            case PETAL, SHARD -> {
                float grow = t < GROW ? 1F - (1F - t / GROW) * (1F - t / GROW) : 1F;
                float len = length * grow, half = s;
                Vector3f a = perpendicular(dir), b = new Vector3f(dir).cross(a).normalize();
                Vector3f tip = new Vector3f(dir).mul(len).add(p);
                plane(buffer, p, tip, a, half, u0, u1, v0, v1, light, 1F);
                plane(buffer, p, tip, b, half, u0, u1, v0, v1, light, 1F);
            }
            case RING, SPLAT -> {
                float r = Mth.lerp(partialTick, oRoll, roll);
                Vector3f a = perpendicular(normal).rotateAxis(r, normal.x, normal.y, normal.z), b = new Vector3f(normal).cross(a).normalize();
                if (shape == Shape.SPLAT) p.add(0F, 0.02F, 0F);
                disc(buffer, p, a, b, s, u0, u1, v0, v1, light);
            }
            case CUBE -> cube(buffer, p, s, new Quaternionf(oTurn).slerp(turn, partialTick), u0, u1, v0, v1, light);
            case FIRE_TALL, FIRE_SMALL, FIRE_BURST -> {
                // 炎: 根元から dir へ伸びる板を、その軸のまわりで見る人へ向ける
                Vector3f side = new Vector3f(dir).cross(p);
                if (side.lengthSquared() < 1.0E-6F) side.set(1F, 0F, 0F);
                plane(buffer, p, new Vector3f(dir).mul(length).add(p), side.normalize(), s, flip ? u1 : u0, flip ? u0 : u1, v0, v1, light, 1F);
            }
            case SLASH, MIX_GLINT, MIX_SPARK, MIX_PUFF, MIX_SMOKE -> {
                Quaternionf q = new Quaternionf(camera.rotation()).rotateZ(Mth.lerp(partialTick, oRoll, roll));
                Vector3f c0 = new Vector3f(-s, -s, 0).rotate(q).add(p), c1 = new Vector3f(-s, s, 0).rotate(q).add(p);
                Vector3f c2 = new Vector3f(s, s, 0).rotate(q).add(p), c3 = new Vector3f(s, -s, 0).rotate(q).add(p);
                quad(buffer, c3, c2, c1, c0, u1, u0, v0, v1, light, 1F);
            }
            case MIX_ARC, MIX_FLASH, CYC_HIT, CYC_CRIT, CYC_RING -> {
                // 見る人へ向けた板。弧は横長(高さは幅の半分)。flip で左右を返してから roll で回す
                float hy = shape == Shape.MIX_ARC ? s * 0.5F : s;
                Quaternionf q = new Quaternionf(camera.rotation()).rotateZ(Mth.lerp(partialTick, oRoll, roll));
                Vector3f c0 = new Vector3f(-s, -hy, 0).rotate(q).add(p), c1 = new Vector3f(-s, hy, 0).rotate(q).add(p);
                Vector3f c2 = new Vector3f(s, hy, 0).rotate(q).add(p), c3 = new Vector3f(s, -hy, 0).rotate(q).add(p);
                quad(buffer, c3, c2, c1, c0, flip ? u0 : u1, flip ? u1 : u0, v0, v1, light, 1F);
            }
        }
    }

    /** 根元 base から先 tip へ伸びる板(横の向き side、半分の幅 half)。表と裏。絵の上(v0)が先。 */
    private void plane(VertexConsumer buffer, Vector3f base, Vector3f tip, Vector3f side, float half, float u0, float u1, float v0, float v1, int light, float shade) {
        Vector3f bl = new Vector3f(side).mul(-half).add(base), br = new Vector3f(side).mul(half).add(base);
        Vector3f tl = new Vector3f(side).mul(-half).add(tip), tr = new Vector3f(side).mul(half).add(tip);
        quad(buffer, bl, tl, tr, br, u0, u1, v0, v1, light, shade);
        quad(buffer, br, tr, tl, bl, u1, u0, v0, v1, light, shade);
    }

    /** 中心 c、面の 2 つの軸 a・b、半分の幅 s の板。表と裏。 */
    private void disc(VertexConsumer buffer, Vector3f c, Vector3f a, Vector3f b, float s, float u0, float u1, float v0, float v1, int light) {
        Vector3f bl = new Vector3f(c).add(new Vector3f(a).mul(-s)).add(new Vector3f(b).mul(-s)), tl = new Vector3f(c).add(new Vector3f(a).mul(-s)).add(new Vector3f(b).mul(s));
        Vector3f tr = new Vector3f(c).add(new Vector3f(a).mul(s)).add(new Vector3f(b).mul(s)), br = new Vector3f(c).add(new Vector3f(a).mul(s)).add(new Vector3f(b).mul(-s));
        quad(buffer, bl, tl, tr, br, u0, u1, v0, v1, light, 1F);
        quad(buffer, br, tr, tl, bl, u1, u0, v0, v1, light, 1F);
    }

    /** 立方体(半分の幅 h、向き q)。面ごとに明るさを変える。 */
    private void cube(VertexConsumer buffer, Vector3f c, float h, Quaternionf q, float u0, float u1, float v0, float v1, int light) {
        Vector3f[] k = new Vector3f[8];
        for (int i = 0; i < 8; i++) k[i] = new Vector3f((i & 1) == 0 ? -h : h, (i & 2) == 0 ? -h : h, (i & 4) == 0 ? -h : h).rotate(q).add(c);
        int[][] faces = {{2, 6, 7, 3}, {0, 1, 5, 4}, {0, 2, 3, 1}, {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 3, 7, 5}};
        float[] shade = {FACE_SHADE[0], FACE_SHADE[1], FACE_SHADE[2], FACE_SHADE[2], FACE_SHADE[3], FACE_SHADE[3]};
        for (int f = 0; f < 6; f++) {
            int[] i = faces[f];
            quad(buffer, k[i[0]], k[i[1]], k[i[2]], k[i[3]], u0, u1, v0, v1, light, shade[f]);
            quad(buffer, k[i[3]], k[i[2]], k[i[1]], k[i[0]], u1, u0, v0, v1, light, shade[f]);
        }
    }

    /** 頂点の順: 左下・左上・右上・右下(絵の v0 が上)。 */
    private void quad(VertexConsumer buffer, Vector3f bl, Vector3f tl, Vector3f tr, Vector3f br, float uA, float uB, float vTop, float vBottom, int light, float shade) {
        vertex(buffer, bl, uA, vBottom, light, shade);
        vertex(buffer, tl, uA, vTop, light, shade);
        vertex(buffer, tr, uB, vTop, light, shade);
        vertex(buffer, br, uB, vBottom, light, shade);
    }

    private void vertex(VertexConsumer buffer, Vector3f p, float u, float v, int light, float shade) {
        buffer.addVertex(p.x, p.y, p.z).setUv(u, v).setColor(shade, shade, shade, 1F).setLight(light);
    }

    /** v に垂直な単位の向き(どれか 1 つ)。 */
    private static Vector3f perpendicular(Vector3f v) {
        Vector3f ref = Math.abs(v.y) < 0.9F ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0);
        return new Vector3f(v).cross(ref).normalize();
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    public record Provider(Shape shape, SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new PixelParticle(level, x, y, z, dx, dy, dz, shape, sprites);
        }
    }
}
