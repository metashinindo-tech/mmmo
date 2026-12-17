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
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 灰の粒子(死に際。Modular Staves の AkashicParticle の煙・粒・地面の跡の移植)。絵は白で、色は出す側が setColor で掛ける。
 * 煙: 漂いながら広がって薄れる。粒: 小さな灰が舞って落ちる。跡: 地面に平らに広がって消える。
 * 大きさは出す側が {@link #shape} で決める(煙と粒は dx,dy,dz が速度)。
 */
public class AshParticle extends TextureSheetParticle {

    public enum Kind {
        SMOKE, MOTE, STAIN
    }

    /** 寿命の間に広がる倍率(煙・粒・跡)と、回る速さ(度/tick)、落ちる強さ(ブロック/tick²)。 */
    public static final float SMOKE_GROW = 1.8F, MOTE_GROW = 0.6F, STAIN_GROW = 3.0F;
    public static final float SMOKE_SPIN = 3F, STAIN_SPIN = 1F;
    public static final float SMOKE_FALL = 0.004F, MOTE_FALL = 0.012F;
    /** 現れる速さ(寿命の 1/この値 で濃くなり切る)。 */
    private static final float FADE_IN = 10F, FADE_IN_FLAT = 6F;

    private final Kind kind;
    private float size = 0.2F;
    private float angle, angleO;

    protected AshParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, Kind kind, SpriteSet sprites) {
        super(level, x, y, z, 0, 0, 0);
        this.kind = kind;
        this.hasPhysics = false;
        this.friction = 0.92F;
        this.gravity = 0F;
        this.xd = kind == Kind.STAIN ? 0 : dx;
        this.yd = kind == Kind.STAIN ? 0 : dy;
        this.zd = kind == Kind.STAIN ? 0 : dz;
        this.angle = this.angleO = level.random.nextFloat() * 360F;
        this.lifetime = 20;
        pickSprite(sprites);
    }

    /** 大きさ(ブロック。絵の半分の幅)と寿命(tick)。 */
    public AshParticle shape(float size, int lifetime) {
        this.size = size;
        this.lifetime = Math.max(1, lifetime);
        return this;
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        angleO = angle;
        angle += kind == Kind.SMOKE ? SMOKE_SPIN : kind == Kind.STAIN ? STAIN_SPIN : 0F;
        if (kind != Kind.STAIN) {
            yd -= kind == Kind.SMOKE ? SMOKE_FALL : MOTE_FALL;
            move(xd, yd, zd);
            xd *= friction;
            yd *= friction;
            zd *= friction;
        }
        if (age++ >= lifetime) remove();
    }

    private float fade(float t) {
        return Math.min(1F, t * (kind == Kind.STAIN ? FADE_IN_FLAT : FADE_IN)) * (1F - t * t);
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        float t = Mth.clamp((age + partialTick) / lifetime, 0F, 1F);
        float a = fade(t);
        var cam = camera.getPosition();
        float px = (float) (Mth.lerp(partialTick, xo, x) - cam.x), py = (float) (Mth.lerp(partialTick, yo, y) - cam.y), pz = (float) (Mth.lerp(partialTick, zo, z) - cam.z);
        float u0 = getU0(), u1 = getU1(), v0 = getV0(), v1 = getV1();
        int light = getLightColor(partialTick);
        float roll = (float) Math.toRadians(Mth.lerp(partialTick, angleO, angle));
        if (kind == Kind.STAIN) {
            // 地面に平らに置く(上からも下からも見える)
            float s = size * (1F + (STAIN_GROW - 1F) * (1F - (1F - t) * (1F - t)));
            float c = Mth.cos(roll) * s, n = Mth.sin(roll) * s;
            Vector3f c0 = new Vector3f(px - c + n, py, pz - n - c), c1 = new Vector3f(px - c - n, py, pz - n + c);
            Vector3f c2 = new Vector3f(px + c - n, py, pz + n + c), c3 = new Vector3f(px + c + n, py, pz + n - c);
            quad(buffer, c0, c1, c2, c3, u0, u1, v0, v1, a, light);
            quad(buffer, c3, c2, c1, c0, u1, u0, v0, v1, a, light);
            return;
        }
        float s = size * (1F + ((kind == Kind.SMOKE ? SMOKE_GROW : MOTE_GROW) - 1F) * t);
        Quaternionf q = new Quaternionf(camera.rotation()).rotateZ(roll);
        Vector3f c0 = new Vector3f(-s, -s, 0).rotate(q).add(px, py, pz), c1 = new Vector3f(-s, s, 0).rotate(q).add(px, py, pz);
        Vector3f c2 = new Vector3f(s, s, 0).rotate(q).add(px, py, pz), c3 = new Vector3f(s, -s, 0).rotate(q).add(px, py, pz);
        quad(buffer, c3, c2, c1, c0, u1, u0, v0, v1, a, light); // バニラの粒子と同じ頂点の順・向き
    }

    private void quad(VertexConsumer buffer, Vector3f c0, Vector3f c1, Vector3f c2, Vector3f c3, float uA, float uB, float v0, float v1, float a, int light) {
        vertex(buffer, c0, uA, v1, a, light);
        vertex(buffer, c1, uA, v0, a, light);
        vertex(buffer, c2, uB, v0, a, light);
        vertex(buffer, c3, uB, v1, a, light);
    }

    private void vertex(VertexConsumer buffer, Vector3f p, float u, float v, float a, int light) {
        buffer.addVertex(p.x, p.y, p.z).setUv(u, v).setColor(rCol, gCol, bCol, a).setLight(light);
    }

    /** 元の演出と同じく、常に最大の明るさで描く(暗い洞窟でも見える)。 */
    @Override
    protected int getLightColor(float partialTick) {
        return 0xF000F0;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public record Provider(Kind kind, SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new AshParticle(level, x, y, z, dx, dy, dz, kind, sprites);
        }
    }
}
