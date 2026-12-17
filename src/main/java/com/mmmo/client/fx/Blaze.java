package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.core.registry.ModParticles;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 炎の演出(依頼者の指示 2026-11-23: スキルのエフェクト理論 v2 を読んで、爆裂などの未熟なエフェクトを「燃え盛る火の玉」から自作で作り込む)。クライアントだけ。
 * <ul>
 *   <li>形は「白い芯(加算・淡黄白・小さく)+ 色の体(重ね・橙。自ら光る)+ 暗い縁(重ね・暗赤)」の 3 層。体は重ねで描くので昼の雪原でも白く飛ばず、
 *       加算は芯の一瞬だけに使う(理論 §4・§8「焦点はアルファ、加算は光らせる用途」)。</li>
 *   <li>時間は「予兆 → インパクト(寿命の最初の 1/4 で大きさの 9 割)→ 素早く消える」(理論 §6)。大きさは指数の近づき方で、描く時に partialTick で補う。</li>
 *   <li>絵はなめらか(tools/gen_blaze_fx.py。炎の塊・炎の舌・光の暈・煙・衝撃の輪・焦げ跡)、火の粉はドットの粒(FxParticle)。</li>
 *   <li>脇役(煙・火の粉・飛び散る炎・破片)は設定(fxAmount)とパーティクルの設定(全て/減少/最小)で減らす。主役(芯・殻・衝撃の輪 = 範囲)は減らさない(理論 §9.5)。
 *       他の人の演出は脇役 3 割・画面の揺れなし(必殺の近くの時だけ弱く)。閃光は設定(skillFlash)で切れる(理論 §11・§12.2)。</li>
 *   <li>板は 1 度に MAX_SPRITES 枚まで(超えたら脇役から出さない。理論 §9.1)。</li>
 * </ul>
 * 入口: 火の玉(orb。MagicBoltRenderer から)・尾(boltTrail)・爆発(explode)・メテオ(meteor)・炎の道(fireTrail)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class Blaze {

    /** 炎の塊・炎の舌のコマ数、煙の形の数(tools/gen_blaze_fx.py と同じ)。 */
    public static final int FRAMES = 8, SMOKE_VARIANTS = 4;
    /** 1 度に出しておく板の上限。 */
    public static final int MAX_SPRITES = 600;
    /** 他の人の演出の脇役の割合。 */
    public static final float OTHERS_SIDE = 0.3F;
    /** 地面の絵を浮かせる高さ。 */
    public static final float LIFT = 0.04F;
    /** 目の前の板を薄くする距離(板の縁から。ブロック)。 */
    public static final double NEAR = 1.0;
    /** 板が見える距離。 */
    public static final double VIEW = 96;

    public enum Tex {
        FLAME("flame", FRAMES), TONGUE("tongue", FRAMES), GLOW("glow", 1), SMOKE("smoke", SMOKE_VARIANTS), RING("ring", 1), SCORCH("scorch", 1),
        /** 切り札の一閃の札(ドットの絵。補間なし。2026-11-24)。 */
        CARD("card", 1, false);

        final ResourceLocation loc;
        final int frames;
        final boolean blur;

        Tex(String name, int frames) {
            this(name, frames, true);
        }

        Tex(String name, int frames, boolean blur) {
            this.loc = Mmmo.id("textures/fx/blaze/" + name + ".png");
            this.frames = frames;
            this.blur = blur;
        }
    }

    /** ADD = 足し合わせの光、ALPHA = 重ね(光る)、SHADED = 重ね(周りの明るさで暗くなる。煙・焦げ跡)。 */
    public enum Mode { ADD, ALPHA, SHADED }

    /** 色の組(理論 §5.1)。芯・殻・縁・煙・火の粉。 */
    public record Palette(int core, int shell, int rim, int smoke, int ember) {
        /** 火(理論の火の行: 主色 #FF6A1F、アクセント #8A1A0A、芯 #FFF3C4)。 */
        public static final Palette FIRE = new Palette(0xFFF3C4, 0xFF6A1F, 0x8A1A0A, 0x3A2E28, 0xFFB040);
        /** 魂の火(死霊の爆ぜ。青緑の炎・深い青の縁)。 */
        public static final Palette SOUL = new Palette(0xE6FFF8, 0x5FE3D0, 0x1A3A5A, 0x1E2230, 0x9FFFF0);

        /** スキルの色から選ぶ: 赤〜橙は火、青緑は魂の火、ほかは色から作る。 */
        public static Palette of(int rgb) {
            float r = (rgb >> 16 & 255) / 255F, g = (rgb >> 8 & 255) / 255F, b = (rgb & 255) / 255F;
            if (r > 0.75F && r >= g && g >= b && r - b > 0.35F) return FIRE;
            if (g > r && b > r && g > 0.5F) return SOUL;
            return new Palette(mix(rgb, 0xFFFFFF, 0.75F), rgb, mix(rgb, 0x000000, 0.6F), mix(mix(rgb, 0x000000, 0.75F), 0x303030, 0.5F), mix(rgb, 0xFFFFFF, 0.4F));
        }
    }

    /** 板 1 枚。 */
    static final class Sprite {
        Tex tex = Tex.FLAME;
        Mode mode = Mode.ADD;
        boolean ground, side;
        double x, y, z, vx, vy, vz;
        float drag = 1F, rise;
        float size0 = 1, size1 = 1, grow;            // grow > 0: 指数で近づく(1 tick ごとの速さ)。0: 一定の速さ
        float height = 0;                             // > 0: 縦長(炎の舌。幅は size、高さは height × size)
        int color0 = 0xFFFFFF, color1 = 0xFFFFFF;
        float alpha = 1F, fadeIn = 0F, fadeOut = 0.5F;
        int life = 10, age, delay;
        int layer;                                    // 同じ所の重ねの順(大きいほど手前に描く)
        float rot, spin, frameRate = 0.8F;
        int frame0;
        Vec3 axis;                                    // 向きに沿って伸ばす(尾)。null = こちらを向く

        float t(float pt) {
            return age + pt;
        }

        float size(float pt) {
            float k = Mth.clamp(t(pt) / life, 0, 1);
            float f = grow > 0 ? (float) ((1 - Math.exp(-grow * t(pt))) / (1 - Math.exp(-grow * life))) : k;
            return size0 + (size1 - size0) * Mth.clamp(f, 0, 1);
        }

        float alpha(float pt) {
            float k = Mth.clamp(t(pt) / life, 0, 1);
            float a = alpha;
            if (fadeIn > 0 && k < fadeIn) a *= k / fadeIn;
            if (k > fadeOut) a *= 1 - (k - fadeOut) / (1 - fadeOut);
            return Mth.clamp(a, 0, 1);
        }

        int color(float pt) {
            return mix(color0, color1, Mth.clamp(t(pt) / life, 0, 1));
        }

        int frame(float pt) {
            if (tex.frames <= 1) return 0;
            if (tex == Tex.SMOKE) return frame0 % tex.frames;
            return Math.floorMod(frame0 + (int) (t(pt) * frameRate), tex.frames);
        }
    }

    /** 降るメテオ(from → to を arrive tick で。着いたら消える。爆発はサーバーの合図で出る)。 */
    static final class Comet {
        Vec3 from, to;
        int age, start, arrive;
        float size;
        Palette pal;

        Vec3 pos(float pt) {
            float k = Mth.clamp((age + pt - start) / (float) (arrive - start), 0, 1);
            return from.lerp(to, k * k * 0.35 + k * 0.65);   // 落ちるほど速く
        }
    }

    private static final List<Sprite> SPRITES = new ArrayList<>();
    private static final List<Comet> COMETS = new ArrayList<>();
    private static final Map<Tex, RenderType> ADD_TYPES = new EnumMap<>(Tex.class), ALPHA_TYPES = new EnumMap<>(Tex.class);

    private Blaze() {}

    // ---- 描き方(なめらかな絵。足し合わせは色だけ書き、奥行きは書かない)

    private static RenderType add(Tex t) {
        return ADD_TYPES.computeIfAbsent(t, k -> RenderType.create("mmmo_blaze_add_" + k.name().toLowerCase(), DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 4096, false, false,
                RenderType.CompositeState.builder().setShaderState(RenderStateShard.RENDERTYPE_EYES_SHADER).setTextureState(new RenderStateShard.TextureStateShard(k.loc, k.blur, false))
                        .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false)));
    }

    private static RenderType alpha(Tex t) {
        // 並べ替えは自分でする(同じ所に重ねる縁と体の順を崩さない)ので、描く時の並べ替えはしない
        return ALPHA_TYPES.computeIfAbsent(t, k -> RenderType.create("mmmo_blaze_alpha_" + k.name().toLowerCase(), DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 4096, false, false,
                RenderType.CompositeState.builder().setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER).setTextureState(new RenderStateShard.TextureStateShard(k.loc, k.blur, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setOverlayState(RenderStateShard.OVERLAY).createCompositeState(false)));
    }

    // ---- 量の決まり

    /** 脇役の割合(設定 fxAmount × パーティクルの設定。他の人の演出は 3 割)。 */
    public static float sideScale(boolean own) {
        Minecraft mc = Minecraft.getInstance();
        float k = ClientConfig.FX_AMOUNT.get().floatValue();
        ParticleStatus ps = mc.options.particles().get();
        if (ps == ParticleStatus.DECREASED) k *= 0.5F;
        else if (ps == ParticleStatus.MINIMAL) k = 0F;
        return own ? k : k * OTHERS_SIDE;
    }

    private static int count(int n, float side) {
        float v = n * side;
        int whole = (int) v;
        return whole + (Math.random() < v - whole ? 1 : 0);
    }

    private static boolean room(boolean side) {
        return SPRITES.size() < (side ? MAX_SPRITES * 3 / 4 : MAX_SPRITES);
    }

    private static Sprite spawn(Tex tex, Mode mode, boolean side, double x, double y, double z) {
        if (!room(side)) return null;
        Sprite s = new Sprite();
        s.tex = tex;
        s.mode = mode;
        s.side = side;
        s.x = x;
        s.y = y;
        s.z = z;
        SPRITES.add(s);
        return s;
    }

    // ---- 入口

    /** 爆発。r = 当たりの半径(衝撃の輪はこの大きさまで広がる = 範囲の表示)。big = 必殺・大技。own = 自分の演出。 */
    public static void explode(Vec3 at, float r, Palette pal, boolean big, boolean own) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        RandomSource rand = level.random;
        float side = sideScale(own);
        r = Math.max(0.8F, r);
        double gy = groundY(level, at);
        double cy = Math.max(gy + 0.4, at.y);
        // 0 tick: 閃光(芯。設定で切れる)
        if (ClientConfig.SKILL_FLASH.get()) {
            Sprite f = spawn(Tex.GLOW, Mode.ADD, false, at.x, cy + r * 0.3, at.z);
            if (f != null) {
                f.size0 = r * 0.4F;
                f.size1 = r * (big ? 0.95F : 0.8F);
                f.grow = 2.2F;
                f.life = big ? 4 : 3;
                f.color0 = pal.core;
                f.color1 = pal.shell;
                f.alpha = 0.75F;
                f.fadeOut = 0.15F;
            }
        }
        // 火の塊: 暗い縁(重ね・大きい)→ 橙の体(重ね・自ら光る)。1〜2 tick で 9 割まで膨らみ、橙 → 暗赤 → 煙の色へ冷めながら昇る
        int lumps = big ? 6 : 4;
        for (int i = 0; i < lumps; i++) {
            double ox = (rand.nextDouble() - 0.5) * r * 0.55, oy = rand.nextDouble() * r * 0.35, oz = (rand.nextDouble() - 0.5) * r * 0.55;
            Sprite rim = spawn(Tex.FLAME, Mode.ALPHA, false, at.x + ox, cy + oy, at.z + oz);
            if (rim != null) {
                rim.size0 = r * 0.2F;
                rim.size1 = r * rf(rand, 0.85, 1.0);
                rim.grow = 1.5F;
                rim.life = 12 + rand.nextInt(6);
                rim.color0 = pal.rim;
                rim.color1 = mix(pal.rim, pal.smoke, 0.85F);
                rim.alpha = 0.9F;
                rim.fadeOut = 0.3F;
                rim.rise = 0.03F;
                rim.rot = rf(rand, 0, 6.28);
                rim.spin = rf(rand, -0.07, 0.07);
                rim.frame0 = rand.nextInt(FRAMES);
            }
            Sprite body = spawn(Tex.FLAME, Mode.ALPHA, false, at.x + ox, cy + oy, at.z + oz);
            if (body != null) {
                body.layer = 1;
                body.size0 = r * 0.15F;
                body.size1 = r * rf(rand, 0.62, 0.8);
                body.grow = 1.6F;
                body.life = 10 + rand.nextInt(5);
                body.color0 = mix(pal.core, pal.shell, 0.35F);
                body.color1 = pal.rim;
                body.fadeOut = 0.35F;
                body.rise = 0.035F;
                body.rot = rf(rand, 0, 6.28);
                body.spin = rf(rand, -0.12, 0.12);
                body.frame0 = rand.nextInt(FRAMES);
            }
        }
        // 熱い芯(加算。小さく、すぐ冷める)
        for (int i = 0; i < (big ? 3 : 2); i++) {
            Sprite hot = spawn(Tex.FLAME, Mode.ADD, false, at.x + (rand.nextDouble() - 0.5) * r * 0.3, cy + r * rf(rand, 0.05, 0.3), at.z + (rand.nextDouble() - 0.5) * r * 0.3);
            if (hot == null) continue;
            hot.size0 = r * 0.15F;
            hot.size1 = r * 0.42F;
            hot.grow = 1.8F;
            hot.life = 6 + rand.nextInt(3);
            hot.color0 = pal.core;
            hot.color1 = pal.shell;
            hot.alpha = 0.55F;
            hot.fadeOut = 0.25F;
            hot.rot = rf(rand, 0, 6.28);
            hot.spin = rf(rand, -0.2, 0.2);
            hot.frame0 = rand.nextInt(FRAMES);
        }
        // 衝撃の輪(地面。当たりの半径まで。下に暗い輪を敷いて明るい地面でも読む)
        for (Mode m : new Mode[] {Mode.ALPHA, Mode.ADD}) {
            Sprite ring = spawn(Tex.RING, m, false, at.x, gy + LIFT, at.z);
            if (ring == null) continue;
            ring.ground = true;
            ring.size0 = r * 0.1F;
            ring.size1 = r * 1.05F;
            ring.grow = 1.4F;
            ring.life = 9;
            ring.color0 = m == Mode.ADD ? pal.shell : pal.rim;
            ring.color1 = m == Mode.ADD ? pal.rim : pal.smoke;
            ring.alpha = m == Mode.ADD ? 0.75F : 0.6F;
            ring.fadeOut = 0.3F;
            ring.rot = rf(rand, 0, 6.28);
        }
        // 立ちのぼる火の柱(炎の舌)
        int tongues = count(big ? 5 : 3, Math.max(side, 0.67F));
        for (int i = 0; i < tongues; i++) {
            Sprite t = spawn(Tex.TONGUE, Mode.ALPHA, false, at.x + (rand.nextDouble() - 0.5) * r * 0.4, cy, at.z + (rand.nextDouble() - 0.5) * r * 0.4);
            if (t == null) continue;
            t.layer = 2;
            t.height = 2.2F;
            t.size0 = r * 0.45F;
            t.size1 = r * 0.2F;
            t.life = 9 + rand.nextInt(4);
            t.vy = r * 0.06;
            t.drag = 0.88F;
            t.color0 = mix(pal.core, pal.shell, 0.45F);
            t.color1 = pal.rim;
            t.fadeOut = 0.35F;
            t.delay = 1;
            t.frame0 = rand.nextInt(FRAMES);
            t.frameRate = 1.2F;
        }
        // 飛び散る炎(脇役)
        int flung = count(big ? 10 : 6, side);
        for (int i = 0; i < flung; i++) {
            double a = rand.nextDouble() * Math.PI * 2, sp = r * rf(rand, 0.18, 0.3);
            Sprite f = spawn(Tex.FLAME, Mode.ALPHA, true, at.x, cy + r * 0.2, at.z);
            if (f == null) continue;
            f.layer = 1;
            f.vx = Math.cos(a) * sp;
            f.vz = Math.sin(a) * sp;
            f.vy = sp * rf(rand, 0.2, 0.8);
            f.drag = 0.8F;
            f.size0 = r * 0.22F;
            f.size1 = r * 0.04F;
            f.life = 7 + rand.nextInt(5);
            f.color0 = pal.shell;
            f.color1 = pal.rim;
            f.fadeOut = 0.5F;
            f.frame0 = rand.nextInt(FRAMES);
            f.delay = 1;
        }
        // 煙(脇役。重ね・周りの明るさ。2 tick から昇って広がる)
        int smokes = count(big ? 9 : 6, side);
        for (int i = 0; i < smokes; i++) {
            Sprite s = spawn(Tex.SMOKE, Mode.SHADED, true, at.x + (rand.nextDouble() - 0.5) * r * 0.7, cy + r * rf(rand, 0.1, 0.5), at.z + (rand.nextDouble() - 0.5) * r * 0.7);
            if (s == null) continue;
            s.size0 = r * 0.3F;
            s.size1 = r * rf(rand, 0.8, 1.1);
            s.grow = 0.25F;
            s.life = 22 + rand.nextInt(12);
            s.vy = r * rf(rand, 0.02, 0.045);
            s.vx = (rand.nextDouble() - 0.5) * r * 0.03;
            s.vz = (rand.nextDouble() - 0.5) * r * 0.03;
            s.drag = 0.94F;
            s.color0 = mix(pal.smoke, pal.rim, 0.35F);
            s.color1 = pal.smoke;
            s.alpha = 0.6F;
            s.fadeIn = 0.15F;
            s.fadeOut = 0.45F;
            s.rot = rf(rand, 0, 6.28);
            s.spin = rf(rand, -0.04, 0.04);
            s.frame0 = rand.nextInt(SMOKE_VARIANTS);
            s.delay = 2;
        }
        // 焦げ跡(地面。ゆっくり消える)
        Sprite scorch = spawn(Tex.SCORCH, Mode.SHADED, false, at.x, gy + LIFT * 0.5, at.z);
        if (scorch != null) {
            scorch.ground = true;
            scorch.size0 = scorch.size1 = r * 0.8F;
            scorch.life = big ? 80 : 50;
            scorch.color0 = mix(pal.rim, 0x000000, 0.3F);
            scorch.color1 = 0x101010;
            scorch.alpha = 0.75F;
            scorch.fadeIn = 0.03F;
            scorch.fadeOut = 0.4F;
            scorch.rot = rf(rand, 0, 6.28);
        }
        // 火の粉と破片(ドットの粒。脇役)
        int embers = count((int) (r * (big ? 12 : 8)), side);
        for (int i = 0; i < embers; i++) {
            double a = rand.nextDouble() * Math.PI * 2, sp = rf(rand, 0.15, 0.45) * Math.sqrt(r);
            FxParticle p = particle(mc, ModParticles.FX_MOTE.get(), at.x, cy + r * 0.2, at.z, Math.cos(a) * sp, rf(rand, 0.1, 0.5) * Math.sqrt(r), Math.sin(a) * sp);
            if (p != null) p.color(i % 3 == 0 ? pal.core : pal.ember).size(rf(rand, 0.05, 0.1), 0.01F).life(12 + rand.nextInt(14)).grav(0.6F).drag(0.9F).alpha(1F, 0F, 0.6F);
        }
        int chunks = count(big ? 8 : 4, side);
        for (int i = 0; i < chunks; i++) {
            double a = rand.nextDouble() * Math.PI * 2, sp = rf(rand, 0.15, 0.3) * Math.sqrt(r);
            FxParticle p = particle(mc, ModParticles.FX_CHUNK.get(), at.x, gy + 0.3, at.z, Math.cos(a) * sp, rf(rand, 0.3, 0.55), Math.sin(a) * sp);
            if (p != null) p.color(0x4A3A30).size(rf(rand, 0.08, 0.15), 0.08F).life(18 + rand.nextInt(10)).grav(1.4F).drag(0.96F).dim().solid(false).spin(rf(rand, -0.4, 0.4), 0F);
        }
        // 画面の揺れ(自分の演出だけ。他の人の必殺は近い時だけ弱く)
        shake(mc, at, own ? (big ? 2.2F : 1.4F) : (big ? 0.25F : 0F), big ? 12 : 8, r);
    }

    /** メテオ: 空から火の玉が降り、ticks 後に着く(爆発はサーバーの合図)。足元には当たりの半径の輪が濃くなっていく(予兆)。 */
    public static void meteor(Vec3 target, float r, int ticks, boolean own) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        RandomSource rand = level.random;
        double gy = groundY(level, target);
        ticks = Math.max(4, ticks);
        // 予兆の輪(当たりの半径。濃くなっていく)
        for (Mode m : new Mode[] {Mode.ALPHA, Mode.ADD}) {
            Sprite ring = spawn(Tex.RING, m, false, target.x, gy + LIFT, target.z);
            if (ring == null) continue;
            ring.ground = true;
            ring.size0 = ring.size1 = r;
            ring.life = ticks + 1;
            ring.color0 = m == Mode.ADD ? Palette.FIRE.rim : 0x200804;
            ring.color1 = m == Mode.ADD ? Palette.FIRE.shell : 0x401008;
            ring.alpha = m == Mode.ADD ? 0.8F : 0.5F;
            ring.fadeIn = 0.9F;
            ring.fadeOut = 0.999F;
            ring.spin = 0.03F;
        }
        Comet c = new Comet();
        double a = rand.nextDouble() * Math.PI * 2;
        c.to = new Vec3(target.x, gy + 0.5, target.z);
        c.from = c.to.add(Math.cos(a) * 9, 26, Math.sin(a) * 9);
        c.arrive = ticks;
        c.start = Math.max(0, ticks - 20);
        c.size = Math.max(1.2F, r * 0.4F);
        c.pal = Palette.FIRE;
        COMETS.add(c);
    }

    /** 炎の道(踏み込みの跡): from → to の地面に炎の舌が走り、焦げ跡が薄く残る。 */
    public static void fireTrail(Vec3 from, Vec3 to, Palette pal, boolean own) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        RandomSource rand = level.random;
        float side = sideScale(own);
        double len = from.distanceTo(to);
        int n = Math.max(2, (int) (len / 0.6));
        for (int i = 0; i <= n; i++) {
            Vec3 p = from.lerp(to, i / (double) n);
            double gy = groundY(level, p);
            // 燃え残る炎(暗い縁の舌の上に橙の舌。路の上で 1 秒ほど燃えて縮む)
            for (int k = 0; k < 2; k++) {
                double jx = (rand.nextDouble() - 0.5) * 0.6, jz = (rand.nextDouble() - 0.5) * 0.6;
                float w = rf(rand, 0.6, 0.9);
                Sprite back = spawn(Tex.TONGUE, Mode.ALPHA, false, p.x + jx, gy, p.z + jz);
                Sprite t = spawn(Tex.TONGUE, Mode.ALPHA, false, p.x + jx, gy, p.z + jz);
                if (back == null || t == null) break;
                int life = 16 + rand.nextInt(10), frame = rand.nextInt(FRAMES);
                back.height = 2.3F;
                back.size0 = w * 1.15F;
                back.size1 = 0.15F;
                back.life = life;
                back.color0 = mix(pal.rim, pal.shell, 0.3F);
                back.color1 = pal.rim;
                back.alpha = 0.85F;
                back.fadeIn = 0.05F;
                back.fadeOut = 0.45F;
                back.delay = i / 3;
                back.frame0 = frame;
                back.frameRate = 1.2F;
                t.layer = 1;
                t.height = 2.1F;
                t.size0 = w;
                t.size1 = 0.1F;
                t.life = life;
                t.color0 = mix(pal.core, pal.shell, 0.5F);
                t.color1 = pal.shell;
                t.fadeIn = 0.05F;
                t.fadeOut = 0.4F;
                t.delay = i / 3;
                t.frame0 = frame + 2;
                t.frameRate = 1.3F;
            }
            if (i % 2 == 0) {
                Sprite s = spawn(Tex.SCORCH, Mode.SHADED, true, p.x, gy + LIFT * 0.5, p.z);
                if (s != null) {
                    s.ground = true;
                    s.size0 = s.size1 = rf(rand, 0.45, 0.7);
                    s.life = 60;
                    s.color0 = 0x2A140C;
                    s.color1 = 0x101010;
                    s.alpha = 0.55F;
                    s.fadeOut = 0.4F;
                    s.rot = rf(rand, 0, 6.28);
                    s.delay = i / 3;
                }
            }
            if (rand.nextFloat() < side) {
                FxParticle e = particle(mc, ModParticles.FX_MOTE.get(), p.x, gy + 0.3, p.z, (rand.nextDouble() - 0.5) * 0.1, rf(rand, 0.08, 0.2), (rand.nextDouble() - 0.5) * 0.1);
                if (e != null) e.color(pal.ember).size(0.07F, 0.01F).life(14 + rand.nextInt(8)).grav(0.15F).alpha(1F, 0F, 0.5F).delay(i / 3);
            }
        }
    }

    /** 札の金の色(切り札の一閃)。 */
    public static final int CARD_GOLD = 0xFFD860, CARD_CORE = 0xFFF6DC;

    /**
     * 切り札の一閃の札(MagicBoltRenderer から。pose は弾の場所)。進む向きと横の向きの面に寝かせた札が、面の上で回りながら飛ぶ(投げた札の回り方)。
     * 札の後ろに薄い残像 2 枚、こちらを向く金の暈。t = tick、vel = 進む向きと速さ。
     */
    public static void card(PoseStack pose, MultiBufferSource buffers, Quaternionf cam, Vec3 vel, float t, float fade) {
        if (fade <= 0.01F) return;
        PoseStack.Pose p = pose.last();
        Vector3f f = vel == null || vel.lengthSqr() < 1.0E-6 ? new Vector3f(0, 0, 1) : new Vector3f((float) vel.x, (float) vel.y, (float) vel.z).normalize();
        Vector3f side = new Vector3f(f).cross(0, 1, 0);
        if (side.lengthSquared() < 1.0E-6) side.set(1, 0, 0);
        side.normalize();
        float pulse = 0.85F + 0.15F * Mth.sin(t * 2.1F);
        quad(p, buffers.getBuffer(add(Tex.GLOW)), cam, 0, 0, 0, 0.75F * pulse, 0.75F * pulse, 0, 0, 1, CARD_GOLD, 0.55F * fade);
        VertexConsumer vc = buffers.getBuffer(alpha(Tex.CARD));
        for (int k = 2; k >= 0; k--) {
            float a = t * 0.9F - k * 0.5F;
            float c = Mth.cos(a), s = Mth.sin(a);
            float w = 0.28F, h = 0.4F;
            Vector3f u = new Vector3f(f).mul(c).add(new Vector3f(side).mul(s));
            Vector3f v = new Vector3f(f).mul(-s).add(new Vector3f(side).mul(c));
            Vector3f off = new Vector3f(f).mul(-0.3F * k);
            float al = (k == 0 ? 1F : 0.3F / k) * fade;
            int col = k == 0 ? 0xFFFFFF : CARD_GOLD;
            float[][] q = {{-1, -1, 0, 1}, {-1, 1, 0, 0}, {1, 1, 1, 0}, {1, -1, 1, 1}};
            for (float[] e : q) {
                Vector3f pt = new Vector3f(u).mul(e[0] * w).add(new Vector3f(v).mul(e[1] * h)).add(off);
                vertex(p, vc, pt.x, pt.y, pt.z, e[2], e[3], col, al);
            }
        }
        quad(p, buffers.getBuffer(add(Tex.GLOW)), cam, 0, 0, 0, 0.28F * pulse, 0.28F * pulse, 0, 0, 1, CARD_CORE, 0.8F * fade);
    }

    /** 札の尾: 金の煌めきと白い粒(1 tick ごと)。 */
    public static void cardTrail(Entity bolt, Vec3 from, Vec3 to) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        RandomSource rand = mc.level.random;
        boolean own = bolt instanceof net.minecraft.world.entity.projectile.Projectile pr && pr.getOwner() == mc.player;
        int n = count(3, Math.max(0.34F, sideScale(own)));
        for (int i = 0; i < n; i++) {
            Vec3 p = from.lerp(to, rand.nextDouble());
            FxParticle g = particle(mc, ModParticles.FX_GLINT.get(), p.x, p.y, p.z, (rand.nextDouble() - 0.5) * 0.04, (rand.nextDouble() - 0.5) * 0.04, (rand.nextDouble() - 0.5) * 0.04);
            if (g != null) g.color(i % 2 == 0 ? CARD_GOLD : CARD_CORE).size(rf(rand, 0.08, 0.14), 0.02F).life(8 + rand.nextInt(6)).alpha(1F, 0F, 0.4F).spin(rf(rand, -0.3, 0.3), 0F);
        }
    }

    /** 溜め: pos に火の玉が ticks かけて size まで膨らみ、撃つ時に消える(爆裂の構え)。 */
    public static void charge(Vec3 pos, int ticks, float size) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        RandomSource rand = mc.level.random;
        Palette pal = Palette.FIRE;
        Object[][] layers = {{Mode.ALPHA, pal.rim, 1.35F, 0}, {Mode.ALPHA, pal.shell, 1.1F, 1}, {Mode.ALPHA, mix(pal.shell, pal.core, 0.5F), 0.8F, 2}};
        for (Object[] l : layers) {
            Sprite f = spawn(Tex.FLAME, (Mode) l[0], false, pos.x, pos.y, pos.z);
            if (f == null) return;
            f.layer = (int) l[3];
            f.size0 = 0.05F;
            f.size1 = size * (float) l[2];
            f.life = ticks + 1;
            f.color0 = f.color1 = (int) l[1];
            f.fadeIn = 0.3F;
            f.fadeOut = 0.95F;
            f.rot = rf(rand, 0, 6.28);
            f.spin = rf(rand, -0.15, 0.15);
            f.frame0 = rand.nextInt(FRAMES);
        }
        Sprite core = spawn(Tex.GLOW, Mode.ADD, false, pos.x, pos.y, pos.z);
        if (core != null) {
            core.size0 = 0.05F;
            core.size1 = size * 0.7F;
            core.life = ticks + 1;
            core.color0 = pal.shell;
            core.color1 = pal.core;
            core.alpha = 0.8F;
            core.fadeIn = 0.3F;
            core.fadeOut = 0.95F;
        }
    }

    /** 弾の尾(火の玉・火の矢。1 tick ごと、クライアントの弾から)。scale = 火の玉の大きさ。 */
    public static void boltTrail(Entity bolt, Vec3 from, Vec3 to, float scale) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        RandomSource rand = level.random;
        boolean own = bolt instanceof net.minecraft.world.entity.projectile.Projectile pr && pr.getOwner() == mc.player;
        float side = sideScale(own);
        Palette pal = Palette.FIRE;
        for (int i = 0; i < 2; i++) {
            Vec3 p = from.lerp(to, i / 2.0);
            Sprite f = spawn(Tex.FLAME, Mode.ALPHA, false, p.x, p.y, p.z);
            if (f == null) break;
            f.layer = 1;
            f.size0 = scale * 0.8F;
            f.size1 = scale * 0.15F;
            f.life = 7;
            f.color0 = mix(pal.core, pal.shell, 0.5F);
            f.color1 = pal.rim;
            f.fadeOut = 0.3F;
            f.rise = 0.02F;
            f.rot = rf(rand, 0, 6.28);
            f.spin = rf(rand, -0.2, 0.2);
            f.frame0 = rand.nextInt(FRAMES);
        }
        if (rand.nextFloat() < side * 0.8F) {
            Sprite s = spawn(Tex.SMOKE, Mode.SHADED, true, from.x, from.y, from.z);
            if (s != null) {
                s.size0 = scale * 0.4F;
                s.size1 = scale * 1.0F;
                s.life = 12 + rand.nextInt(7);
                s.vy = 0.02;
                s.color0 = mix(pal.smoke, pal.rim, 0.3F);
                s.color1 = pal.smoke;
                s.alpha = 0.3F;
                s.fadeIn = 0.1F;
                s.fadeOut = 0.4F;
                s.rot = rf(rand, 0, 6.28);
                s.spin = rf(rand, -0.05, 0.05);
                s.frame0 = rand.nextInt(SMOKE_VARIANTS);
            }
        }
        int embers = count(2, side);
        for (int i = 0; i < embers; i++) {
            FxParticle e = particle(mc, ModParticles.FX_MOTE.get(), from.x, from.y, from.z, (rand.nextDouble() - 0.5) * 0.08, rf(rand, 0.0, 0.08), (rand.nextDouble() - 0.5) * 0.08);
            if (e != null) e.color(pal.ember).size(0.05F, 0.01F).life(10 + rand.nextInt(8)).grav(0.2F).alpha(1F, 0F, 0.5F);
        }
    }

    /**
     * 火の玉の本体(MagicBoltRenderer から。pose は弾の場所)。熱の暈(加算)→ 暗い縁(重ね)→ 回る殻 2 枚(加算)→ 脈打つ芯(加算)→ 後ろへ伸びる炎の舌(加算)。
     * scale = 半径(ブロック)。vel = 進む向きと速さ。
     */
    public static void orb(PoseStack pose, MultiBufferSource buffers, Quaternionf cam, Vec3 vel, float t, float scale, Palette pal) {
        orb(pose, buffers, cam, vel, t, scale, pal, 1F);
    }

    /** fade = 全体の濃さ(目の前を飛ぶ時に薄くして、画面を塞がない)。 */
    public static void orb(PoseStack pose, MultiBufferSource buffers, Quaternionf cam, Vec3 vel, float t, float scale, Palette pal, float fade) {
        if (fade <= 0.01F) return;
        PoseStack.Pose p = pose.last();
        float flick = 0.9F + 0.1F * Mth.sin(t * 1.7F) + 0.05F * Mth.sin(t * 4.3F);
        // 熱の暈(加算・薄く)
        quad(p, buffers.getBuffer(add(Tex.GLOW)), cam, 0, 0, 0, scale * 2.4F * flick, scale * 2.4F * flick, 0, 0, 1, pal.shell, 0.3F * fade);
        // 後ろへ伸びる炎の舌(暗い縁 → 橙)
        if (vel != null && vel.lengthSqr() > 1.0E-4) {
            Vec3 back = vel.normalize().scale(-1);
            float len = scale * (2.4F + (float) Math.min(2.0, vel.length() * 2));
            axial(p, buffers.getBuffer(alpha(Tex.TONGUE)), cam, back, scale * 1.6F, len * 1.1F, Math.floorMod((int) (t * 1.2F) + 3, FRAMES), pal.rim, 0.8F * fade);
            axial(p, buffers.getBuffer(alpha(Tex.TONGUE)), cam, back, scale * 1.25F, len, Math.floorMod((int) (t * 1.2F), FRAMES), pal.shell, 0.95F * fade);
        }
        // 暗い縁 → 橙の体 → 黄の体(重ね・回る・自ら光る)
        quad(p, buffers.getBuffer(alpha(Tex.FLAME)), cam, 0, 0, 0, scale * 1.35F, scale * 1.35F, -t * 0.05F, Math.floorMod((int) (t * 0.7F) + 3, FRAMES), FRAMES, pal.rim, 0.9F * fade);
        quad(p, buffers.getBuffer(alpha(Tex.FLAME)), cam, 0, 0, 0, scale * 1.15F, scale * 1.15F, t * 0.09F, Math.floorMod((int) (t * 0.9F), FRAMES), FRAMES, pal.shell, fade);
        quad(p, buffers.getBuffer(alpha(Tex.FLAME)), cam, 0, 0, 0, scale * 0.85F, scale * 0.85F, -t * 0.13F + 1.7F, Math.floorMod((int) (t * 1.1F) + 4, FRAMES), FRAMES, mix(pal.shell, pal.core, 0.5F), 0.9F * fade);
        // 脈打つ芯(加算・小さく)
        quad(p, buffers.getBuffer(add(Tex.GLOW)), cam, 0, 0, 0, scale * 0.6F * flick, scale * 0.6F * flick, 0, 0, 1, pal.core, 0.85F * fade);
    }

    // ---- 毎回の処理

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            SPRITES.clear();
            COMETS.clear();
            return;
        }
        if (mc.isPaused()) return;
        for (Iterator<Sprite> it = SPRITES.iterator(); it.hasNext(); ) {
            Sprite s = it.next();
            if (s.delay > 0) {
                s.delay--;
                continue;
            }
            s.age++;
            if (s.age >= s.life) {
                it.remove();
                continue;
            }
            s.x += s.vx;
            s.y += s.vy + s.rise;
            s.z += s.vz;
            s.vx *= s.drag;
            s.vy *= s.drag;
            s.vz *= s.drag;
            s.rot += s.spin;
        }
        for (Iterator<Comet> it = COMETS.iterator(); it.hasNext(); ) {
            Comet c = it.next();
            c.age++;
            if (c.age >= c.arrive) {
                it.remove();
                continue;
            }
            if (c.age >= c.start) {
                Vec3 a = c.pos(-1), b = c.pos(0);
                cometTrail(mc, c, a, b);
            }
        }
    }

    private static void cometTrail(Minecraft mc, Comet c, Vec3 a, Vec3 b) {
        RandomSource rand = mc.level.random;
        for (int i = 0; i < 3; i++) {
            Vec3 p = a.lerp(b, i / 3.0);
            Sprite f = spawn(Tex.FLAME, Mode.ALPHA, false, p.x, p.y, p.z);
            if (f == null) break;
            f.layer = 1;
            f.size0 = c.size * 1.1F;
            f.size1 = c.size * 0.2F;
            f.life = 8;
            f.color0 = mix(c.pal.core, c.pal.shell, 0.5F);
            f.color1 = c.pal.rim;
            f.fadeOut = 0.3F;
            f.rot = rf(rand, 0, 6.28);
            f.spin = rf(rand, -0.2, 0.2);
            f.frame0 = rand.nextInt(FRAMES);
        }
        Sprite s = spawn(Tex.SMOKE, Mode.SHADED, true, a.x, a.y, a.z);
        if (s != null) {
            s.size0 = c.size * 0.8F;
            s.size1 = c.size * 2.2F;
            s.life = 24 + rand.nextInt(10);
            s.color0 = mix(c.pal.smoke, c.pal.rim, 0.3F);
            s.color1 = c.pal.smoke;
            s.alpha = 0.55F;
            s.fadeIn = 0.1F;
            s.fadeOut = 0.4F;
            s.rot = rf(rand, 0, 6.28);
            s.spin = rf(rand, -0.05, 0.05);
            s.frame0 = rand.nextInt(SMOKE_VARIANTS);
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || (SPRITES.isEmpty() && COMETS.isEmpty())) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Camera cam = event.getCamera();
        Vec3 eye = cam.getPosition();
        Quaternionf rot = cam.rotation();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        // 重ねる板は奥から、光る板はその後
        List<Sprite> back = new ArrayList<>(), glow = new ArrayList<>();
        for (Sprite s : SPRITES) {
            if (s.delay > 0) continue;
            double dx = s.x - eye.x, dy = s.y - eye.y, dz = s.z - eye.z;
            if (dx * dx + dy * dy + dz * dz > VIEW * VIEW) continue;
            (s.mode == Mode.ADD ? glow : back).add(s);
        }
        back.sort((a, b) -> Double.compare(key(b, eye), key(a, eye)));
        pose.pushPose();
        for (Sprite s : back) draw(pose, buffers, rot, eye, level, s, pt);
        buffers.endBatch();
        for (Sprite s : glow) draw(pose, buffers, rot, eye, level, s, pt);
        for (Comet c : COMETS) {
            if (c.age < c.start) continue;
            Vec3 at = c.pos(pt), v = c.pos(pt).subtract(c.pos(pt - 1));
            pose.pushPose();
            pose.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
            orb(pose, buffers, rot, v, c.age + pt, c.size, c.pal);
            pose.popPose();
        }
        buffers.endBatch();
        pose.popPose();
    }

    /** 奥からの順の鍵: 距離(同じ所の重ねは layer の大きい物を手前へ 0.3 ブロック寄せる)。 */
    private static double key(Sprite s, Vec3 eye) {
        return Math.sqrt(dist2(s, eye)) - s.layer * 0.3;
    }

    private static double dist2(Sprite s, Vec3 eye) {
        double dx = s.x - eye.x, dy = s.y - eye.y, dz = s.z - eye.z;
        return dx * dx + dy * dy + dz * dz;
    }

    private static void draw(PoseStack pose, MultiBufferSource buffers, Quaternionf cam, Vec3 eye, ClientLevel level, Sprite s, float pt) {
        float a = s.alpha(pt);
        float size = s.size(pt);
        // 目の前の板は薄くして画面を塞がない(地面の絵は除く)
        if (!s.ground) a *= (float) Mth.clamp((Math.sqrt(dist2(s, eye)) - size - NEAR) / NEAR, 0, 1);
        if (a <= 0.003F) return;
        int color = s.color(pt);
        if (s.mode == Mode.SHADED) color = mix(0x000000, color, light(level, s.x, s.y, s.z));
        double px = s.x + s.vx * pt - eye.x, py = s.y + (s.vy + s.rise) * pt - eye.y, pz = s.z + s.vz * pt - eye.z;
        VertexConsumer vc = buffers.getBuffer(s.mode == Mode.ADD ? add(s.tex) : alpha(s.tex));
        pose.pushPose();
        pose.translate(px, py, pz);
        PoseStack.Pose p = pose.last();
        float rot = s.rot + s.spin * pt;
        if (s.ground) flat(p, vc, size, rot, s.frame(pt), s.tex.frames, color, a);
        else if (s.height > 0) upright(p, vc, cam, size, size * s.height, s.frame(pt), s.tex.frames, color, a);
        else quad(p, vc, cam, 0, 0, 0, size, size, rot, s.frame(pt), s.tex.frames, color, a);
        pose.popPose();
    }

    // ---- 板の形

    /** こちらを向く板(半径 w・h、回転 rot)。 */
    private static void quad(PoseStack.Pose p, VertexConsumer vc, Quaternionf cam, float ox, float oy, float oz, float w, float h, float rot, int frame, int frames, int color, float a) {
        float c = Mth.cos(rot), s = Mth.sin(rot);
        float v0 = frame / (float) frames, v1 = (frame + 1) / (float) frames;
        float[][] pts = {{-1, -1, 0, v1}, {-1, 1, 0, v0}, {1, 1, 1, v0}, {1, -1, 1, v1}};
        for (float[] q : pts) {
            float x = q[0] * w, y = q[1] * h;
            Vector3f v = new Vector3f(x * c - y * s, x * s + y * c, 0).rotate(cam);
            vertex(p, vc, ox + v.x, oy + v.y, oz + v.z, q[2], q[3], color, a);
        }
    }

    /** 縦に立ち、横だけこちらを向く板(炎の舌。下端が足元)。 */
    private static void upright(PoseStack.Pose p, VertexConsumer vc, Quaternionf cam, float w, float h, int frame, int frames, int color, float a) {
        Vector3f left = new Vector3f(1, 0, 0).rotate(cam);
        left.y = 0;
        if (left.lengthSquared() < 1.0E-6) left.set(1, 0, 0);
        left.normalize().mul(w * 0.5F);
        float v0 = frame / (float) frames, v1 = (frame + 1) / (float) frames;
        vertex(p, vc, -left.x, 0, -left.z, 0, v1, color, a);
        vertex(p, vc, -left.x, h, -left.z, 0, v0, color, a);
        vertex(p, vc, left.x, h, left.z, 1, v0, color, a);
        vertex(p, vc, left.x, 0, left.z, 1, v1, color, a);
    }

    /** 向き dir に伸びる板(尾。根元が原点、先が dir × len。幅は向きの周りでこちらを向く)。 */
    private static void axial(PoseStack.Pose p, VertexConsumer vc, Quaternionf cam, Vec3 dir, float w, float len, int frame, int color, float a) {
        Vector3f d = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z).normalize();
        Vector3f view = new Vector3f(0, 0, -1).rotate(cam);
        Vector3f side = new Vector3f(d).cross(view);
        if (side.lengthSquared() < 1.0E-6) side.set(1, 0, 0);
        side.normalize().mul(w * 0.5F);
        Vector3f tip = new Vector3f(d).mul(len);
        float v0 = frame / (float) FRAMES, v1 = (frame + 1) / (float) FRAMES;
        // 絵の上(細い先)を尾の先へ、下(太い根元)を火の玉へ
        vertex(p, vc, -side.x, -side.y, -side.z, 0, v1, color, a);
        vertex(p, vc, tip.x - side.x, tip.y - side.y, tip.z - side.z, 0, v0, color, a);
        vertex(p, vc, tip.x + side.x, tip.y + side.y, tip.z + side.z, 1, v0, color, a);
        vertex(p, vc, side.x, side.y, side.z, 1, v1, color, a);
    }

    /** 地面に寝かせた板(半径 r)。 */
    private static void flat(PoseStack.Pose p, VertexConsumer vc, float r, float rot, int frame, int frames, int color, float a) {
        float c = Mth.cos(rot) * r, s = Mth.sin(rot) * r;
        float v0 = frame / (float) frames, v1 = (frame + 1) / (float) frames;
        vertex(p, vc, -c + s, 0, -s - c, 0, v1, color, a);
        vertex(p, vc, -c - s, 0, -s + c, 0, v0, color, a);
        vertex(p, vc, c - s, 0, s + c, 1, v0, color, a);
        vertex(p, vc, c + s, 0, s - c, 1, v1, color, a);
    }

    private static void vertex(PoseStack.Pose p, VertexConsumer vc, float x, float y, float z, float u, float v, int color, float a) {
        vc.addVertex(p, x, y, z).setColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, a).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, 0, 1, 0);
    }

    // ---- 小物

    /** その場の明るさ(0.2〜1)。煙と焦げ跡を周りの光で暗くする。 */
    private static float light(ClientLevel level, double x, double y, double z) {
        int packed = LevelRenderer.getLightColor(level, BlockPos.containing(x, y, z));
        int block = packed >> 4 & 15, sky = packed >> 20 & 15;
        float day = 1F - level.getSkyDarken(1F) / 11F;
        return 0.2F + 0.8F * Math.max(block / 15F, sky / 15F * day);
    }

    /** 足元の地面の高さ(at から下へ 4 ブロックまで。無ければ at の高さ)。 */
    private static double groundY(ClientLevel level, Vec3 at) {
        Vec3 from = at.add(0, 1.0, 0), to = at.add(0, -4.0, 0);
        HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS ? at.y : hit.getLocation().y;
    }

    private static void shake(Minecraft mc, Vec3 at, float amp, int ticks, float r) {
        if (amp <= 0 || mc.player == null) return;
        double range = r * 6 + 10;
        double d = Math.sqrt(mc.player.distanceToSqr(at));
        if (d > range) return;
        CameraShake.add(amp * (float) (1.0 - d / range), ticks);
    }

    private static FxParticle particle(Minecraft mc, net.minecraft.core.particles.SimpleParticleType type, double x, double y, double z, double dx, double dy, double dz) {
        Particle p = mc.particleEngine.createParticle(type, x, y, z, dx, dy, dz);
        return p instanceof FxParticle f ? f : null;
    }

    private static float rf(RandomSource r, double lo, double hi) {
        return (float) (lo + r.nextDouble() * (hi - lo));
    }

    static int mix(int a, int b, float k) {
        int ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255, br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return (int) (ar + (br - ar) * k) << 16 | (int) (ag + (bg - ag) * k) << 8 | (int) (ab + (bb - ab) * k);
    }

    /** 今出ている板とメテオの数(確認用)。 */
    public static int live() {
        return SPRITES.size() + COMETS.size();
    }
}
