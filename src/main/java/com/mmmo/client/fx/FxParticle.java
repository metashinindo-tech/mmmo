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
 * 敵の技のエフェクトの粒(絵は tools/gen_mob_fx.py)。出す側(MobFxClient)が、色・大きさ・寿命・動きを決めてから手放す。
 * 描き方は 3 つ: 画面を向く板(既定)、地面に寝かせる板(輪・ひび・飛沫・網・弧)、地面から立つ板(根の棘。下から伸びて沈む)。
 * 光る物は常に最大の明るさ。破片・根・土煙は周りの明るさ(暗い洞窟でも見える下限つき)。
 */
public class FxParticle extends TextureSheetParticle {

    public enum Kind {
        MOTE, PUFF, CHUNK, DROP, FLAME, WIND, GLINT, SPORE, STREAK, RING, CRACK, SPLAT, WEB, ARC, SPIKE,
        /** 氷(2026-11-25): 結晶の房(立つ板)・破片・這う霜・雪華(地面)・光柱(立つ板)・細い輪・細氷。 */
        CRYSTAL, SHARD, FROST, FLAKE, BEAM, HALO, SNOW, WAVE,
        /** 炎と溶岩(2026-11-25): 火柱(立つ板)・火の粉・溶岩の割れ目(地面)・溶岩弾・爆炎。 */
        FIRE, EMBER, LAVA, BLOB, FIREBALL,
        /** 澱(2026-11-25): 渦(地面。回して使う)・噴き上がる澱(立つ板)。 */
        VORTEX, GOUT,
        /** 金と封印(2026-11-25): 硬貨・封印の輪(地面。満ちていく)・階段井戸(地面)。 */
        COIN, SEAL, STEPWELL,
        /** 目と羽根(2026-11-25): 梟の目(コマは frames で範囲を選ぶ)・羽根(形の違いから 1 枚)。 */
        EYE, FEATHER,
        /** 流星(2026-11-25): 流星(0 = 青白い・1 = 金の火球。frames で選ぶ)・星の弾け(光条)。 */
        METEOR, STARBURST,
        /** 盾板(2026-11-25。プレイヤーの強化「守り」): 六角の板(形の違いから 1 枚)。 */
        WARD,
        /** 花びらと紋(2026-11-25。デザリアの武具型の一撃): 花びら(形の違いから 1 枚)・探求の紋(直角の線が伸びる)。 */
        PETAL, GLYPH,
        /** 灯蛾(2026-12-08): 羽ばたく蛾(コマを MOTH_FRAMES 枚で繰り返す。始まりのコマは粒ごとにずらす)。 */
        MOTH;

        /** 地面に寝かせて描く絵か。 */
        public boolean flat() {
            return this == RING || this == CRACK || this == SPLAT || this == WEB || this == ARC || this == FROST || this == FLAKE || this == WAVE || this == LAVA || this == VORTEX || this == SEAL || this == STEPWELL;
        }

        /** コマが寿命に沿って進む絵か(違えば、形の違いから 1 枚を選ぶ)。 */
        public boolean animated() {
            return this == PUFF || this == FLAME || this == WIND || this == GLINT || this == RING || this == SPLAT || this == WEB || this == ARC
                    || this == FROST || this == FLAKE || this == HALO || this == WAVE || this == LAVA || this == FIREBALL || this == SEAL || this == EYE || this == STARBURST || this == GLYPH;
        }

        /** 地面から立つ板か(横だけ画面を向く)。 */
        public boolean upright() {
            return this == SPIKE || this == CRYSTAL || this == BEAM || this == FIRE || this == GOUT;
        }
    }

    /** 蛾の羽ばたきの絵の枚数と、1 枚を見せる tick。 */
    public static final int MOTH_FRAMES = 4, MOTH_FLAP = 1;
    /** 蛾の羽ばたきの始まりのコマ(粒ごとにずらして揃わないように)。 */
    private final int flapPhase = (int) (Math.random() * MOTH_FRAMES);

    /** 地面の絵を浮かせる高さ(地面とのちらつきを避ける)。 */
    public static final float FLAT_LIFT = 0.03F;
    /** 周りの明るさで描く粒の、明るさの下限(0〜15)。 */
    public static final int DIM_FLOOR = 9;
    /** 根の棘: 伸び切るまで・沈み始めの、寿命に対する割合。 */
    public static final float SPIKE_RISE = 0.16F, SPIKE_SINK = 0.68F;

    private final Kind kind;
    private final SpriteSet sprites;
    private int delay;
    private float size0 = 0.3F, size1 = 0.3F, sizePow = 1F;
    private float maxAlpha = 1F, fadeIn, fadeOut = 0.6F;
    private float spin, flatYaw;
    private boolean aligned, alignedDown, bright = true, orbit, dieOnGround;
    private double orbitX, orbitZ, orbitW, orbitGrow;
    private float spikeHeight = 2F, spikeHalf = 0.4F;
    /** 立つ板: 伸び切るまで・沈み始めの割合、伸び切った直後の弾み(高さの割合)、傾き(高さ 1 あたりの頂の横ずれ)。 */
    private float riseAt = SPIKE_RISE, sinkAt = SPIKE_SINK, pop, leanX, leanZ;
    private boolean glow;
    private float animRate = 1F;
    /** コマの範囲(frames): 寿命に沿って first → last へ進む。count = 絵の総数(0 = 範囲を使わない)。 */
    private int frameFirst, frameLast, frameCount;
    /** まとめて消せる組(0 = 無し)。cancelGroup で、出るのを待っている粒も含めて消える(途中で止められた大技の絵を残さない)。 */
    private static final int[] GROUP_EPOCH = new int[8];
    private int group, groupEpoch;

    public FxParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, Kind kind, SpriteSet sprites) {
        super(level, x, y, z);
        this.kind = kind;
        this.sprites = sprites;
        this.xd = dx;
        this.yd = dy;
        this.zd = dz;
        this.gravity = 0F;
        this.friction = 1F;
        this.hasPhysics = false;
        this.lifetime = 10;
        if (kind.animated()) setSpriteFromAge(sprites);
        else setSprite(sprites.get(level.random));
    }

    // ---- 出す側が決める物(つなげて書ける)

    public FxParticle color(int rgb) {
        setColor((rgb >> 16 & 0xFF) / 255F, (rgb >> 8 & 0xFF) / 255F, (rgb & 0xFF) / 255F);
        return this;
    }

    public FxParticle life(int ticks) {
        this.lifetime = Math.max(1, ticks);
        return this;
    }

    /** 出るまでの待ち(tick)。待つ間は見えず、動かない。 */
    public FxParticle delay(int ticks) {
        this.delay = Math.max(0, ticks);
        return this;
    }

    /** 大きさ(板の半分の幅、ブロック)。初め → 終わり。 */
    public FxParticle size(float from, float to) {
        this.size0 = from;
        this.size1 = to;
        return this;
    }

    /** 大きさの変わり方(1 = 一定の速さ、1 未満 = 初めが速い)。 */
    public FxParticle ease(float pow) {
        this.sizePow = pow;
        return this;
    }

    /** 濃さ: 一番濃い時の値、現れ切るまでの割合、薄れ始める割合。 */
    public FxParticle alpha(float max, float in, float out) {
        this.maxAlpha = max;
        this.fadeIn = in;
        this.fadeOut = Math.min(0.999F, out);
        return this;
    }

    public FxParticle grav(float g) {
        this.gravity = g;
        return this;
    }

    /** 速さの残り方(1 tick ごとに掛ける)。 */
    public FxParticle drag(float f) {
        this.friction = f;
        return this;
    }

    /** 回る速さ(ラジアン/tick)と、初めの向き。 */
    public FxParticle spin(float perTick, float start) {
        this.spin = perTick;
        this.roll = this.oRoll = start;
        return this;
    }

    /** 地面の絵の向き(度。絵の上が前)。 */
    public FxParticle yaw(float deg) {
        this.flatYaw = (float) Math.toRadians(deg);
        return this;
    }

    /** 絵の上を進む向きへ合わせる(光条)。down = 絵の下が進む向き(しずく)。 */
    public FxParticle align(boolean down) {
        this.aligned = true;
        this.alignedDown = down;
        return this;
    }

    /** 周りの明るさで描く(破片・土煙・根)。 */
    public FxParticle dim() {
        this.bright = false;
        return this;
    }

    /** 地形に当たる。stop = 地面に着いたら消える。 */
    public FxParticle solid(boolean stop) {
        this.hasPhysics = true;
        this.dieOnGround = stop;
        return this;
    }

    /** 軸 (cx, cz) の周りを回る(ラジアン/tick)。grow = 1 tick ごとに軸から離れる量。 */
    public FxParticle orbit(double cx, double cz, double perTick, double grow) {
        this.orbit = true;
        this.orbitX = cx;
        this.orbitZ = cz;
        this.orbitW = perTick;
        this.orbitGrow = grow;
        return this;
    }

    /** 根の棘の高さと、半分の幅(ブロック)。 */
    public FxParticle spike(float height, float half) {
        this.spikeHeight = height;
        this.spikeHalf = half;
        return this;
    }

    /** 立つ板の伸び方: rise = 伸び切るまで、sink = 沈み始め(1 以上で沈まない)、pop = 伸び切った直後の弾み。 */
    public FxParticle rise(float rise, float sink, float pop) {
        this.riseAt = Math.max(0.001F, rise);
        this.sinkAt = sink;
        this.pop = pop;
        return this;
    }

    /** コマの進む速さ(1 = 寿命いっぱいで最後のコマ。3 = 寿命の 3 分の 1 で最後のコマに着いて止まる)。 */
    public FxParticle anim(float rate) {
        this.animRate = rate;
        return this;
    }

    public FxParticle group(int id) {
        this.group = id;
        this.groupEpoch = GROUP_EPOCH[id];
        return this;
    }

    public static void cancelGroup(int id) {
        GROUP_EPOCH[id]++;
    }

    /** コマの範囲を決める(瞼の開け閉めのように、1 組の絵を区切って使う)。寿命に沿って first → last(同じなら止め絵)。count = その絵の総数。 */
    public FxParticle frames(int first, int last, int count) {
        this.frameFirst = first;
        this.frameLast = last;
        this.frameCount = count;
        setSprite(sprites.get(first, Math.max(1, count - 1)));
        return this;
    }

    /** 立つ板の傾き(頂が、高さ 1 あたり (x, z) だけずれる)。 */
    public FxParticle lean(float x, float z) {
        this.leanX = x;
        this.leanZ = z;
        return this;
    }

    /** 光を足して描く(暗い所で光る。明るい所では目立たないので、形のある絵と重ねて使う)。 */
    public FxParticle glow() {
        this.glow = true;
        return this;
    }

    // ---- 動き

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        oRoll = roll;
        if (group != 0 && GROUP_EPOCH[group] != groupEpoch) {
            remove();
            return;
        }
        if (delay > 0) {
            delay--;
            return;
        }
        if (age++ >= lifetime) {
            remove();
            return;
        }
        if (orbit) {
            double dx = x - orbitX, dz = z - orbitZ;
            double r = Math.sqrt(dx * dx + dz * dz), a = Math.atan2(dz, dx) + orbitW;
            r += orbitGrow;
            setPos(orbitX + Math.cos(a) * r, y, orbitZ + Math.sin(a) * r);
        }
        yd -= 0.04 * gravity;
        move(xd, yd, zd);
        xd *= friction;
        yd *= friction;
        zd *= friction;
        if (onGround) {
            if (dieOnGround) {
                remove();
                return;
            }
            xd *= 0.6;
            zd *= 0.6;
            spin *= 0.5F;
        }
        roll += spin;
        if (frameCount > 0) {
            int f = frameFirst + Math.round((frameLast - frameFirst) * Math.min(1F, age * animRate / (float) lifetime));
            setSprite(sprites.get(f, frameCount - 1));
        } else if (kind == Kind.MOTH) setSprite(sprites.get((age / MOTH_FLAP + flapPhase) % MOTH_FRAMES, MOTH_FRAMES - 1));
        else if (kind.animated()) setSprite(sprites.get(Math.min(lifetime, Math.round(age * animRate)), lifetime));
    }

    private float alphaAt(float t) {
        float a = maxAlpha;
        if (fadeIn > 0F) a *= Math.min(1F, t / fadeIn);
        if (t > fadeOut) a *= (1F - t) / (1F - fadeOut);
        return Mth.clamp(a, 0F, 1F);
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        if (delay > 0) return;
        float t = Mth.clamp((age + partialTick) / lifetime, 0F, 1F);
        float a = alphaAt(t);
        if (a <= 0.004F) return;
        float s = Mth.lerp((float) Math.pow(t, sizePow), size0, size1);
        var cam = camera.getPosition();
        float px = (float) (Mth.lerp(partialTick, xo, x) - cam.x), py = (float) (Mth.lerp(partialTick, yo, y) - cam.y), pz = (float) (Mth.lerp(partialTick, zo, z) - cam.z);
        float u0 = getU0(), u1 = getU1(), v0 = getV0(), v1 = getV1();
        int light = getLightColor(partialTick);
        if (kind.flat()) {
            // 地面に平らに置く(絵の上 = 向き yaw の前。上からも下からも見える)
            float yaw = flatYaw + Mth.lerp(partialTick, oRoll, roll);
            float fx = -Mth.sin(yaw) * s, fz = Mth.cos(yaw) * s, rx = -Mth.cos(yaw) * s, rz = -Mth.sin(yaw) * s;
            float y = py + FLAT_LIFT;
            Vector3f tl = new Vector3f(px + fx - rx, y, pz + fz - rz), tr = new Vector3f(px + fx + rx, y, pz + fz + rz);
            Vector3f br = new Vector3f(px - fx + rx, y, pz - fz + rz), bl = new Vector3f(px - fx - rx, y, pz - fz - rz);
            quad(buffer, bl, tl, tr, br, u0, u1, v0, v1, a, light);
            quad(buffer, br, tr, tl, bl, u1, u0, v0, v1, a, light);
            return;
        }
        if (kind.upright()) {
            // 地面から立つ板: 先から現れて伸び、(沈む物は)最後に沈む。板は縦のまま、横だけ画面を向く。光柱は初めから全部見える
            float up = kind == Kind.BEAM ? 1F : t < riseAt ? 1F - (1F - t / riseAt) * (1F - t / riseAt) * (1F - t / riseAt) : t > sinkAt ? 1F - (t - sinkAt) / (1F - sinkAt) : 1F;
            up = Mth.clamp(up, 0F, 1F);
            // 弾み: 伸び切った直後に少し行き過ぎて戻る(絵の見える範囲は変えず、板だけ伸ばす)
            float settle = riseAt * 1.6F;
            float bounce = pop > 0F && t >= riseAt && t < riseAt + settle ? 1F + pop * Mth.sin(Mth.PI * (t - riseAt) / settle) * (1F - (t - riseAt) / settle) : 1F;
            float hv = spikeHeight * up * bounce;
            if (hv <= 0.01F) return;
            float half = kind == Kind.BEAM ? s : spikeHalf * (2F - bounce);
            Vector3f left = camera.getLeftVector();
            float len = Mth.sqrt(left.x() * left.x() + left.z() * left.z());
            float rx = len < 1.0E-4F ? half : left.x() / len * half, rz = len < 1.0E-4F ? 0F : left.z() / len * half;
            float vg = v0 + (v1 - v0) * up;
            float tx = leanX * hv, tz = leanZ * hv;
            Vector3f bl = new Vector3f(px + rx, py, pz + rz), tl = new Vector3f(px + rx + tx, py + hv, pz + rz + tz);
            Vector3f tr = new Vector3f(px - rx + tx, py + hv, pz - rz + tz), br = new Vector3f(px - rx, py, pz - rz);
            quad(buffer, bl, tl, tr, br, u0, u1, v0, vg, a, light);
            quad(buffer, br, tr, tl, bl, u1, u0, v0, vg, a, light);
            return;
        }
        float r = Mth.lerp(partialTick, oRoll, roll);
        if (aligned) {
            Vector3f left = camera.getLeftVector(), upv = camera.getUpVector();
            float vLeft = (float) (xd * left.x() + yd * left.y() + zd * left.z());
            float vUp = (float) (xd * upv.x() + yd * upv.y() + zd * upv.z());
            if (vLeft * vLeft + vUp * vUp > 1.0E-8F) r = (float) Math.atan2(vLeft, vUp) + (alignedDown ? Mth.PI : 0F);
        }
        Quaternionf q = new Quaternionf(camera.rotation()).rotateZ(r);
        Vector3f c0 = new Vector3f(-s, -s, 0).rotate(q).add(px, py, pz), c1 = new Vector3f(-s, s, 0).rotate(q).add(px, py, pz);
        Vector3f c2 = new Vector3f(s, s, 0).rotate(q).add(px, py, pz), c3 = new Vector3f(s, -s, 0).rotate(q).add(px, py, pz);
        quad(buffer, c3, c2, c1, c0, u1, u0, v0, v1, a, light); // バニラの粒子と同じ頂点の順・向き
    }

    /** 頂点の順: 左下・左上・右上・右下(絵の v0 が上)。 */
    private void quad(VertexConsumer buffer, Vector3f bl, Vector3f tl, Vector3f tr, Vector3f br, float uA, float uB, float vTop, float vBottom, float a, int light) {
        vertex(buffer, bl, uA, vBottom, a, light);
        vertex(buffer, tl, uA, vTop, a, light);
        vertex(buffer, tr, uB, vTop, a, light);
        vertex(buffer, br, uB, vBottom, a, light);
    }

    private void vertex(VertexConsumer buffer, Vector3f p, float u, float v, float a, int light) {
        buffer.addVertex(p.x, p.y, p.z).setUv(u, v).setColor(rCol, gCol, bCol, a).setLight(light);
    }

    @Override
    protected int getLightColor(float partialTick) {
        if (bright) return 0xF000F0;
        int l = super.getLightColor(partialTick);
        int block = Math.max(l & 0xFF, DIM_FLOOR << 4);
        return (l & 0xFF0000) | block;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return glow ? GLOW : ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    /** 光を足す描き方(粒の帳。奥行きは書かない)。 */
    public static final ParticleRenderType GLOW = new ParticleRenderType() {
        @Override
        public com.mojang.blaze3d.vertex.BufferBuilder begin(com.mojang.blaze3d.vertex.Tesselator tesselator, net.minecraft.client.renderer.texture.TextureManager textures) {
            com.mojang.blaze3d.systems.RenderSystem.depthMask(false);
            com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_PARTICLES);
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            com.mojang.blaze3d.systems.RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
            return tesselator.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.PARTICLE);
        }

        @Override
        public String toString() {
            return "MMMO_FX_GLOW";
        }
    };

    public record Provider(Kind kind, SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new FxParticle(level, x, y, z, dx, dy, dz, kind, sprites);
        }
    }
}
