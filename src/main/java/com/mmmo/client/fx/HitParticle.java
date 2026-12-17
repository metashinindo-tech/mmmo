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
import org.joml.Vector3f;

/**
 * 打撃の粒子(閃光・衝撃の輪・火花)。絵は白で、色は出す側が setColor で掛ける。常に最大の明るさで描く。
 * 閃光と輪は、出す時の dx に大きさ(ブロック)を入れる(動かないので速度は使わない)。火花は dx,dy,dz が速度。
 * 絵のコマは寿命に合わせて順に進む(tools/gen_hit_fx.py の並び)。
 */
public class HitParticle extends TextureSheetParticle {

    public enum Kind {
        FLASH, RING, SPARK, SLASH
    }

    /** 寿命(tick)。閃光は一瞬、輪は少し長く残す。火花は個体差を付ける。 */
    public static final int FLASH_LIFE = 4, RING_LIFE = 6, SPARK_LIFE = 7, SPARK_LIFE_JITTER = 4, SLASH_LIFE = 5;
    /** 火花の大きさ(ブロック)と、落ちる強さ。 */
    public static final float SPARK_SIZE = 0.16F, SPARK_GRAVITY = 0.55F;
    /** 輪は寿命の間にこの倍率まで広がる(絵のコマの広がりに重ねる)。 */
    public static final float RING_GROW = 1.5F;

    private final Kind kind;
    private final SpriteSet sprites;
    private final float baseSize;
    /** 火花の絵の違い(0 か 1)。 */
    private final int variant;

    protected HitParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, Kind kind, SpriteSet sprites) {
        super(level, x, y, z);
        this.kind = kind;
        this.sprites = sprites;
        this.hasPhysics = false;
        this.variant = level.random.nextInt(2);
        switch (kind) {
            case FLASH -> {
                this.baseSize = (float) dx * 0.5F;
                this.lifetime = FLASH_LIFE;
                this.roll = this.oRoll = level.random.nextFloat() * Mth.TWO_PI;
                this.xd = this.yd = this.zd = 0;
                this.gravity = 0F;
            }
            case RING -> {
                this.baseSize = (float) dx * 0.5F;
                this.lifetime = RING_LIFE;
                this.xd = this.yd = this.zd = 0;
                this.gravity = 0F;
            }
            case SLASH -> {
                this.baseSize = (float) dx * 0.5F;
                this.lifetime = SLASH_LIFE;
                this.roll = this.oRoll = (float) dy;
                this.xd = this.yd = this.zd = 0;
                this.gravity = 0F;
            }
            default -> {
                this.baseSize = SPARK_SIZE * (0.7F + level.random.nextFloat() * 0.6F);
                this.lifetime = SPARK_LIFE + level.random.nextInt(SPARK_LIFE_JITTER);
                this.xd = dx;
                this.yd = dy;
                this.zd = dz;
                this.gravity = SPARK_GRAVITY;
                this.friction = 0.9F;
            }
        }
        update();
    }

    private void update() {
        float t = Mth.clamp(age / (float) lifetime, 0F, 1F);
        switch (kind) {
            case FLASH -> {
                quadSize = baseSize;
                alpha = 1F;
            }
            case RING -> {
                quadSize = baseSize * Mth.lerp(t, 1F, RING_GROW);
                alpha = 1F;
            }
            case SLASH -> {
                // 一瞬で走り切り、細くなって消える(コマの絵がその変化を持つ)
                quadSize = baseSize * (1F + 0.15F * t);
                alpha = 1F;
            }
            default -> {
                quadSize = baseSize * (1F - 0.5F * t);
                alpha = t < 0.6F ? 1F : (1F - t) / 0.4F;
            }
        }
        if (kind == Kind.SPARK) setSprite(sprites.get(variant, 1));
        else setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!removed) update();
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        if (kind == Kind.SPARK) {
            // 筋の向きを、画面上での進む向きに合わせる(絵は上が進む向き)
            Vector3f left = camera.getLeftVector(), up = camera.getUpVector();
            float vLeft = (float) (xd * left.x() + yd * left.y() + zd * left.z());
            float vUp = (float) (xd * up.x() + yd * up.y() + zd * up.z());
            if (vLeft * vLeft + vUp * vUp > 1.0E-8F) this.roll = this.oRoll = (float) Math.atan2(vLeft, vUp);
        }
        super.render(buffer, camera, partialTicks);
    }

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
            return new HitParticle(level, x, y, z, dx, dy, dz, kind, sprites);
        }
    }
}
