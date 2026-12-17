package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.mob.prop.IceProp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Vector3f;

/**
 * 壊せる氷の物(mob/prop/IceProp)の描画。模型は持たず、六角の氷の柱(先の尖った結晶)をその場で組む。形は物ごとに乱数で決まり、長さ・太さ・傾きを揃えない。
 * 面ごとに光の当たりで色を塗り分ける(影は藍、体は水色、光は白。先ほど明るく根元ほど暗い)ので、回ると面がきらめく。
 * 檻: 足元から輪になって突き出る柱が、内へ傾いて頭の上で交わる。星: 長短の棘が四方へ伸びる塊が、傾いた軸でゆっくり回り、中に明るい芯。
 * 出る時は弾んで伸び、傷を受けると白く閃いて震え、体力が減ると柱(棘)が欠けていき、時間切れが近いと明滅する。
 */
public class IcePropRenderer extends EntityRenderer<IceProp> {

    private static final ResourceLocation TEX = Mmmo.id("textures/entity/ice_prop.png");
    /** 檻の柱の数・足元の小さな結晶の数、星の棘の数。出てから伸び切るまで(tick)。 */
    public static final int BARS = 9, FEET = 7, SPIKES = 16;
    public static final float GROW_TICKS = 7F;
    private static final float[] DEEP = {0.086F, 0.125F, 0.345F}, SHADE = {0.17F, 0.36F, 0.66F}, BODY = {0.41F, 0.75F, 0.91F}, LIGHT = {0.75F, 0.93F, 1F}, WHITE = {1F, 1F, 1F};
    /** 色の段(影 → 光): 氷と、骨(恨みの綱の結び目の銛)。prism の前に選ぶ。 */
    private static final float[][] ICE_PAL = {DEEP, SHADE, BODY, LIGHT, WHITE};
    private static final float[][] BONE_PAL = {{0.16F, 0.12F, 0.2F}, {0.36F, 0.31F, 0.38F}, {0.66F, 0.62F, 0.56F}, {0.88F, 0.85F, 0.76F}, {1F, 0.98F, 0.92F}};
    /** 星の水晶(星座の鎖の錨): 濃い藍 → 青紫 → 淡い青 → 白。鎖の一番明るい星(橙の巨星)は橙。 */
    private static final float[][] STAR_PAL = {{0.1F, 0.09F, 0.3F}, {0.36F, 0.4F, 0.82F}, {0.6F, 0.67F, 1F}, {0.84F, 0.9F, 1F}, {1F, 1F, 1F}};
    private static final float[][] IRON_PAL = {{0.08F, 0.07F, 0.08F}, {0.2F, 0.19F, 0.22F}, {0.34F, 0.32F, 0.36F}, {0.55F, 0.38F, 0.28F}, {1F, 0.6F, 0.3F}};
    private static final float[][] ORANGE_PAL = {{0.38F, 0.14F, 0.05F}, {0.8F, 0.4F, 0.1F}, {1F, 0.66F, 0.24F}, {1F, 0.86F, 0.55F}, {1F, 0.98F, 0.9F}};
    private static float[][] pal = ICE_PAL;
    /** 綱の節の数と、たるみ(長さ 1 あたり)。 */
    public static final int ROPE_SEGS = 22;
    public static final float ROPE_SAG = 0.07F;
    private static final Vector3f SUN = new Vector3f(0.35F, 0.8F, 0.5F).normalize();

    public IcePropRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0F;
    }

    @Override
    public ResourceLocation getTextureLocation(IceProp e) {
        return TEX;
    }

    /** 体力の割合 → 見せる欠片の数(減るほど欠ける。最後まで 3 割は残る)。 */
    public static int pieces(int total, float hp) {
        return Math.max(1, Mth.ceil(total * (0.3F + 0.7F * Mth.clamp(hp, 0F, 1F))));
    }

    /** 弾んで伸びる(0 → 1。少し行き過ぎて戻る)。 */
    private static float grow(float t) {
        if (t <= 0F) return 0F;
        if (t >= 1F) return 1F;
        float k = 1F - t;
        return 1F - k * k * k + 0.28F * Mth.sin(t * Mth.PI) * k;
    }

    @Override
    public void render(IceProp e, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int packedLight) {
        float age = e.tickCount + pt, hp = e.getHealth() / e.getMaxHealth();
        float hurt = Mth.clamp((e.hurtTime - pt) / 10F, 0F, 1F);
        // 時間切れが近い: 白く明滅(だんだん速く)
        float warn = 0F;
        if (e.warning()) {
            float left = Math.max(0F, e.life() - age) / IceProp.WARN_TICKS;
            warn = 0.5F + 0.5F * Mth.sin(age * (0.5F + 1.4F * (1F - left)));
        }
        int overlay = OverlayTexture.pack(OverlayTexture.u(Math.max(hurt, warn * 0.55F)), OverlayTexture.v(false));
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(TEX));
        RandomSource rs = RandomSource.create(e.getUUID().getLeastSignificantBits());
        pose.pushPose();
        if (hurt > 0F) pose.translate(Mth.sin(age * 9F) * 0.05F * hurt, 0, Mth.cos(age * 11F) * 0.05F * hurt);
        pal = e.kind() == IceProp.ROPE ? BONE_PAL : e.kind() == IceProp.CHAIN ? STAR_PAL : e.kind() == IceProp.STAKE ? IRON_PAL : ICE_PAL;
        if (e.kind() == IceProp.STAR) star(e, vc, pose, rs, age, hp, overlay);
        else if (e.kind() == IceProp.STAKE) stake(e, vc, pose, rs, age, pt, hp, overlay);
        else if (e.kind() == IceProp.CHAIN) chain(e, vc, pose, rs, age, pt, hp, overlay);
        else if (e.kind() == IceProp.ROPE) rope(e, vc, pose, age, pt, hp, overlay);
        else cage(vc, pose, rs, age, hp, overlay);
        pal = ICE_PAL;
        pose.popPose();
        super.render(e, yaw, pt, pose, buffers, packedLight);
    }

    /** 綱は結び目(当たり判定)から遠くまで伸びるので、結び目が画面の外でも描く。 */
    @Override
    public boolean shouldRender(IceProp e, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
        return e.kind() == IceProp.ROPE || e.kind() == IceProp.CHAIN || e.kind() == IceProp.STAKE || super.shouldRender(e, frustum, x, y, z);
    }

    /**
     * 燃える鎖の杭(灰に沈む王の綱引き。2026-12-08): 場の縁に斜めに打ち込まれた太い鉄の杭(頭に輪、根元に割れた床石の欠片)と、
     * 杭の輪から王の胸へ張る燃える鎖(輪を交互に向けた鎖の環。王が引くたびに張り詰めて震え、熱の光が杭へ流れる)。体力が減ると欠片が欠ける。
     */
    private void stake(IceProp e, VertexConsumer vc, PoseStack pose, RandomSource rs, float age, float pt, float hp, int overlay) {
        float g = grow(age / GROW_TICKS);
        float lean = rs.nextFloat() * Mth.TWO_PI;
        Vector3f axis = new Vector3f(Mth.cos(lean) * 0.25F, 1F, Mth.sin(lean) * 0.25F).normalize();
        prism(vc, pose, new Vector3f(0, -0.3F, 0), axis, 2.3F * g, 0.24F, 4, 0.85F, lean, overlay, 1F);          // 杭
        Vector3f top = new Vector3f(axis).mul(2.0F * g).add(0, -0.3F, 0);
        prism(vc, pose, new Vector3f(top).add(0, -0.25F, 0), new Vector3f(0, 1, 0), 0.5F * g, 0.42F, 6, 0.1F, age * 0.02F, overlay, 1F);   // 頭の輪
        int show = pieces(4, hp);
        for (int i = 0; i < 4; i++) {
            if (i >= show) continue;
            float a = lean + Mth.TWO_PI * i / 4F + rs.nextFloat() * 0.5F;
            prism(vc, pose, new Vector3f(Mth.cos(a) * 0.5F, -0.1F, Mth.sin(a) * 0.5F), new Vector3f(Mth.cos(a) * 0.6F, 1F, Mth.sin(a) * 0.6F).normalize(),
                    0.45F + rs.nextFloat() * 0.3F, 0.22F, 4, 0.3F, i, overlay, 1F);                                         // 割れた床石
        }
        var b = e.level().getEntity(e.endB());
        if (b == null || g < 0.6F) return;
        double ex = Mth.lerp(pt, e.xo, e.getX()), ey = Mth.lerp(pt, e.yo, e.getY()), ez = Mth.lerp(pt, e.zo, e.getZ());
        Vector3f pb = new Vector3f((float) (Mth.lerp(pt, b.xo, b.getX()) - ex), (float) (Mth.lerp(pt, b.yo, b.getY()) + b.getBbHeight() * 0.45 - ey),
                (float) (Mth.lerp(pt, b.zo, b.getZ()) - ez));
        Vector3f d = new Vector3f(pb).sub(top);
        float len = d.length();
        if (len < 0.5F) return;
        d.div(len);
        Vector3f s1 = Math.abs(d.y) > 0.95F ? new Vector3f(1, 0, 0) : new Vector3f(d).cross(0, 1, 0).normalize();
        Vector3f s2 = new Vector3f(d).cross(s1).normalize();
        float pull = 0.5F + 0.5F * Mth.sin(age * 0.16F);   // 王が引くたびに張り詰める
        float sag = len * 0.06F * (1F - 0.8F * pull), link = 0.7F;
        int n = Mth.ceil(len / link);
        PoseStack.Pose last = pose.last();
        for (int i = 0; i < n; i++) {
            float s = (i + 0.5F) / n;
            Vector3f c = new Vector3f(top).lerp(pb, s).add(0, -sag * 4F * s * (1F - s), 0).add(new Vector3f(s1).mul(Mth.sin(age * 1.7F + i) * 0.04F * pull));
            Vector3f o = (i % 2 == 0 ? s1 : s2);
            float heat = Mth.clamp(0.35F + 0.65F * Math.max(0F, 1F - Math.abs(s - ((age * 0.025F) % 1F)) * 5F) + 0.3F * pull, 0F, 1F);
            float r = 0.3F + 0.7F * heat, gr = 0.18F + 0.4F * heat, bl = 0.12F + 0.12F * heat;
            // 鎖の環: 進む向きに長い輪(4 本の棒)
            for (int k = 0; k < 4; k++) {
                float ang = Mth.HALF_PI * k;
                Vector3f a0 = new Vector3f(c).add(new Vector3f(d).mul(Mth.cos(ang) * link * 0.5F)).add(new Vector3f(o).mul(Mth.sin(ang) * 0.16F));
                Vector3f a1 = new Vector3f(c).add(new Vector3f(d).mul(Mth.cos(ang + Mth.HALF_PI) * link * 0.5F)).add(new Vector3f(o).mul(Mth.sin(ang + Mth.HALF_PI) * 0.16F));
                Vector3f oo = new Vector3f(o).cross(d).normalize().mul(0.05F);
                Vector3f[] q = {new Vector3f(a0).sub(oo), new Vector3f(a0).add(oo), new Vector3f(a1).add(oo), new Vector3f(a1).sub(oo)};
                for (int f = 0; f < 2; f++)
                    for (int v = 0; v < 4; v++) {
                        Vector3f qq = q[f == 0 ? v : 3 - v];
                        vc.addVertex(last, qq.x, qq.y, qq.z).setColor(r, gr, bl, 1F).setUv(v < 2 ? 0F : 1F, v == 0 || v == 3 ? 0F : 1F).setOverlay(overlay)
                                .setLight(0xF000F0).setNormal(0F, 1F, 0F);
                    }
            }
        }
    }

    /** 星座の鎖の錨の頂(鎖の出る所。地面からの高さ)。 */
    public static final float CHAIN_TOP = 3.1F;
    /** 錨の周りの小さな水晶の数(体力が減ると欠ける)。 */
    public static final int CHAIN_SHARDS = 5;

    /**
     * 星座の鎖(星降りの大角羊。2026-11-25): 地面に斜めに刺さった星の水晶(錨)と、その頂からつながれた人へ伸びる細い光の線。
     * 線の上に星が 4 つ灯る。並びはおひつじ座の考え方を借りた(端が折れた 1 本の線。一番明るい星は橙の巨星、端の 2 つは寄り添う二重星): 錨の頂に橙の大きな星、
     * 途中に白い星、その先で線が折れて小さな星が 2 つ並ぶ。光は人から錨へ流れ、張り詰める(長さの限りに近い)と線が白く震える。
     */
    private void chain(IceProp e, VertexConsumer vc, PoseStack pose, RandomSource rs, float age, float pt, float hp, int overlay) {
        // 錨: 太い水晶が少し傾いて刺さり、根元に小さな水晶が外へ開く(体力が減ると欠ける)
        float g = grow(age / GROW_TICKS);
        float lean = rs.nextFloat() * Mth.TWO_PI;
        Vector3f axis = new Vector3f(Mth.cos(lean) * 0.12F, 1F, Mth.sin(lean) * 0.12F).normalize();
        prism(vc, pose, new Vector3f(0, 0, 0), axis, 2.7F * g, 0.34F, 6, 0.74F, lean, overlay, 0.96F);
        int show = pieces(CHAIN_SHARDS, hp);
        for (int i = 0; i < CHAIN_SHARDS; i++) {
            float a = lean + Mth.TWO_PI * (i + (rs.nextFloat() - 0.5F) * 0.6F) / CHAIN_SHARDS, h = 0.7F + rs.nextFloat() * 0.9F, out = 0.45F + rs.nextFloat() * 0.3F;
            float rad = 0.13F + rs.nextFloat() * 0.07F;
            if (i >= show) continue;
            float gi = grow((age - 1.5F - i * 0.6F) / GROW_TICKS);
            if (gi <= 0.01F) continue;
            Vector3f dir = new Vector3f(Mth.cos(a) * out, 1F, Mth.sin(a) * out).normalize();
            prism(vc, pose, new Vector3f(Mth.cos(a) * 0.3F, 0F, Mth.sin(a) * 0.3F), dir, h * gi, rad, 5, 0.6F, i, overlay, 0.96F);
        }
        Vector3f top = new Vector3f(axis).mul(2.7F * g).add(0, 0.42F, 0);
        var b = e.level().getEntity(e.endB());
        int bright = OverlayTexture.pack(OverlayTexture.u(0.8F), OverlayTexture.v(false));
        if (b != null && g > 0.6F) {
            double ex = Mth.lerp(pt, e.xo, e.getX()), ey = Mth.lerp(pt, e.yo, e.getY()), ez = Mth.lerp(pt, e.zo, e.getZ());
            Vector3f pb = new Vector3f((float) (Mth.lerp(pt, b.xo, b.getX()) - ex), (float) (Mth.lerp(pt, b.yo, b.getY()) + b.getBbHeight() * 0.4 - ey), (float) (Mth.lerp(pt, b.zo, b.getZ()) - ez));
            float flat = Mth.sqrt(pb.x * pb.x + pb.z * pb.z);
            float taut = Mth.clamp((flat - ((float) com.mmmo.mob.kinds.StarRam.CHAIN_LEN - 1.2F)) / 1.2F, 0F, 1F);
            // 折れた端: 人の手前で線が横へ折れる
            Vector3f d = new Vector3f(pb).sub(top);
            Vector3f side = new Vector3f(d).cross(0, 1, 0);
            if (side.lengthSquared() < 1.0E-4F) side.set(1, 0, 0);
            side.normalize();
            Vector3f bend = new Vector3f(top).lerp(pb, 0.62F).add(new Vector3f(side).mul(0.3F)).add(0, 0.18F, 0);      // 人の目の前に星が来ないよう、折れ目は線の 6 割の所
            Vector3f[] line = {top, new Vector3f(top).lerp(pb, 0.3F), bend, pb};
            if (taut > 0F) for (int i = 1; i < 3; i++) line[i].add(Mth.sin(age * 2.3F + i) * 0.03F * taut, Mth.cos(age * 2.9F + i) * 0.03F * taut, 0);
            float w = 0.014F + 0.014F * hp;      // 細い光の線(つながれた本人の視界を塞がない。結ぶ先も腰の高さ)
            PoseStack.Pose last = pose.last();
            float total = 0F;
            for (int i = 1; i < line.length; i++) total += line[i].distance(line[i - 1]);
            float run = 0F;
            for (int i = 1; i < line.length; i++) {
                Vector3f p0 = line[i - 1], p1 = line[i];
                int segs = Math.max(2, Mth.ceil(p0.distance(p1) / 0.45F));
                Vector3f dd = new Vector3f(p1).sub(p0).normalize();
                Vector3f s1 = Math.abs(dd.y) > 0.95F ? new Vector3f(1, 0, 0) : new Vector3f(dd).cross(0, 1, 0).normalize();
                Vector3f s2 = new Vector3f(dd).cross(s1).normalize();
                for (int k = 0; k < segs; k++) {
                    Vector3f q0 = new Vector3f(p0).lerp(p1, k / (float) segs), q1 = new Vector3f(p0).lerp(p1, (k + 1) / (float) segs);
                    float s = (run + p0.distance(q1)) / Math.max(0.01F, total);
                    // 人から錨へ流れる光(2 つの波)
                    float flow = Math.max(0F, 1F - Math.abs(((1F - s) - (age * 0.03F) % 1F)) * 7F) + Math.max(0F, 1F - Math.abs(((1F - s) - (age * 0.03F + 0.5F) % 1F)) * 7F);
                    float lit = Mth.clamp(0.45F + 0.55F * flow + 0.5F * taut, 0F, 1F);
                    float r = STAR_PAL[2][0] + (1F - STAR_PAL[2][0]) * lit, gr = STAR_PAL[2][1] + (1F - STAR_PAL[2][1]) * lit, bl = 1F;
                    for (Vector3f o : new Vector3f[] {s1, s2}) {
                        Vector3f kk = new Vector3f(o).mul(w);
                        for (int f = 0; f < 2; f++) {
                            Vector3f[] q = f == 0 ? new Vector3f[] {new Vector3f(q0).sub(kk), new Vector3f(q0).add(kk), new Vector3f(q1).add(kk), new Vector3f(q1).sub(kk)}
                                    : new Vector3f[] {new Vector3f(q1).sub(kk), new Vector3f(q1).add(kk), new Vector3f(q0).add(kk), new Vector3f(q0).sub(kk)};
                            for (int v = 0; v < 4; v++)
                                vc.addVertex(last, q[v].x, q[v].y, q[v].z).setColor(r, gr, bl, 1F).setUv(v < 2 ? 0F : 1F, v == 0 || v == 3 ? 0F : 1F).setOverlay(overlay).setLight(0xF000F0).setNormal(0F, 1F, 0F);
                        }
                    }
                }
                run += p0.distance(p1);
            }
            // 線の上の星(大きさを揃えない。瞬く)
            Vector3f twin = new Vector3f(bend).lerp(pb, 0.28F);
            node(vc, pose, line[1], 0.1F * (1F + 0.12F * Mth.sin(age * 0.31F)), age * 0.05F, bright);
            node(vc, pose, bend, 0.06F * (1F + 0.2F * Mth.sin(age * 0.47F + 1F)), age * 0.07F, bright);
            node(vc, pose, twin, 0.05F * (1F + 0.2F * Mth.sin(age * 0.53F + 2F)), -age * 0.07F, bright);
        }
        // 錨の頂の星(橙の巨星。脈を打ち、時間切れが近いと速くなる)
        pal = ORANGE_PAL;
        node(vc, pose, top, 0.3F * g * (1F + 0.14F * Mth.sin(age * (e.warning() ? 0.9F : 0.2F))), age * 0.04F, bright);
        pal = STAR_PAL;
    }

    /** 小さな星(上下に尖った八面の結晶)。 */
    private static void node(VertexConsumer vc, PoseStack pose, Vector3f at, float size, float spin, int overlay) {
        for (int s = -1; s <= 1; s += 2) prism(vc, pose, new Vector3f(at), new Vector3f(0, s, 0), size * 1.7F, size, 4, 0.04F, spin, overlay, 1F);
    }

    /**
     * 恨みの綱: 主の体から繋がれた人まで、たるんだ綱(撚りの縞。澱の光が主の方へ流れる)。真ん中の結び目(当たり判定)に、骨の銛の束。
     * 体力が減ると綱が細くなり、時間切れが近いと明滅する。
     */
    private void rope(IceProp e, VertexConsumer vc, PoseStack pose, float age, float pt, float hp, int overlay) {
        var level = e.level();
        var a = level.getEntity(e.endA());
        var b = level.getEntity(e.endB());
        double ex = Mth.lerp(pt, e.xo, e.getX()), ey = Mth.lerp(pt, e.yo, e.getY()), ez = Mth.lerp(pt, e.zo, e.getZ());
        if (a != null && b != null) {
            Vector3f pa = new Vector3f((float) (Mth.lerp(pt, a.xo, a.getX()) - ex), (float) (Mth.lerp(pt, a.yo, a.getY()) + a.getBbHeight() * 0.55 - ey), (float) (Mth.lerp(pt, a.zo, a.getZ()) - ez));
            Vector3f pb = new Vector3f((float) (Mth.lerp(pt, b.xo, b.getX()) - ex), (float) (Mth.lerp(pt, b.yo, b.getY()) + b.getBbHeight() * 0.6 - ey), (float) (Mth.lerp(pt, b.zo, b.getZ()) - ez));
            float len = pa.distance(pb), sag = len * ROPE_SAG, w = 0.045F + 0.075F * hp;
            Vector3f prev = null;
            PoseStack.Pose last = pose.last();
            for (int i = 0; i <= ROPE_SEGS; i++) {
                float s = i / (float) ROPE_SEGS;
                Vector3f p = new Vector3f(pa).lerp(pb, s);
                p.y -= sag * 4F * s * (1F - s) - Mth.sin(age * 0.4F + s * 9F) * 0.03F * len * s * (1F - s);
                if (prev != null) {
                    // 撚りの縞(節ごとに明暗)と、主の方へ流れる澱の光
                    float glow = Math.max(0F, 1F - Math.abs(((1F - s) - (age * 0.035F) % 1F)) * 9F);
                    float[] c = i % 2 == 0 ? BONE_PAL[1] : BONE_PAL[2];
                    float r = c[0] + (0.54F - c[0]) * glow, g = c[1] + (0.47F - c[1]) * glow, bl = c[2] + (0.9F - c[2]) * glow;
                    Vector3f d = new Vector3f(p).sub(prev).normalize();
                    Vector3f side = Math.abs(d.y) > 0.95F ? new Vector3f(1, 0, 0) : new Vector3f(d).cross(0, 1, 0).normalize();
                    Vector3f up = new Vector3f(d).cross(side).normalize();
                    for (Vector3f o : new Vector3f[] {side, up}) {
                        Vector3f k = new Vector3f(o).mul(w);
                        for (int f = 0; f < 2; f++) {      // 表と裏
                            Vector3f[] q = f == 0 ? new Vector3f[] {new Vector3f(prev).sub(k), new Vector3f(prev).add(k), new Vector3f(p).add(k), new Vector3f(p).sub(k)}
                                    : new Vector3f[] {new Vector3f(p).sub(k), new Vector3f(p).add(k), new Vector3f(prev).add(k), new Vector3f(prev).sub(k)};
                            for (int v = 0; v < 4; v++)
                                vc.addVertex(last, q[v].x, q[v].y, q[v].z).setColor(r, g, bl, 1F).setUv(v < 2 ? 0F : 1F, v == 0 || v == 3 ? 0F : 1F).setOverlay(overlay).setLight(0xF000F0).setNormal(0F, 1F, 0F);
                        }
                    }
                }
                prev = p;
            }
        }
        // 結び目: 骨の銛の束(3 本が交わる)。ゆっくり回る
        pose.translate(0, e.getBbHeight() * 0.5F, 0);
        pose.mulPose(Axis.YP.rotationDegrees(age * 2.2F));
        float g = grow(age / GROW_TICKS);
        for (int i = 0; i < 3; i++) {
            float an = Mth.TWO_PI * i / 3F;
            Vector3f dir = new Vector3f(Mth.cos(an) * 0.8F, 0.55F - 0.25F * i, Mth.sin(an) * 0.8F).normalize();
            prism(vc, pose, new Vector3f(dir).mul(-0.75F * g), dir, 1.5F * g, 0.11F + 0.05F * hp, 4, 0.72F, i, overlay, 1F);
        }
    }

    private void cage(VertexConsumer vc, PoseStack pose, RandomSource rs, float age, float hp, int overlay) {
        int show = pieces(BARS, hp);
        float off = rs.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < BARS; i++) {
            float a = off + Mth.TWO_PI * (i + (rs.nextFloat() - 0.5F) * 0.5F) / BARS, r = 0.95F + rs.nextFloat() * 0.15F;
            float h = 2.7F + rs.nextFloat() * 1.0F, rad = 0.08F + rs.nextFloat() * 0.06F, in = 0.26F + rs.nextFloat() * 0.1F, tw = (rs.nextFloat() - 0.5F) * 0.36F;
            int order = rs.nextInt(BARS);
            if (i >= show) continue;      // 欠けた柱(番号の大きい方から)
            float g = grow((age - order * 0.5F) / GROW_TICKS);
            if (g <= 0.01F) continue;
            Vector3f base = new Vector3f(Mth.cos(a) * r, 0F, Mth.sin(a) * r);
            // 内へ傾き、少し横へねじれる(頭の上で交わる)
            Vector3f dir = new Vector3f(-Mth.cos(a) * in - Mth.sin(a) * tw, 1F, -Mth.sin(a) * in + Mth.cos(a) * tw).normalize();
            prism(vc, pose, base, dir, h * g, rad * (0.6F + 0.4F * g), 6, 0.78F, i * 0.7F, overlay, 0.94F);
        }
        for (int i = 0; i < FEET; i++) {
            float a = rs.nextFloat() * Mth.TWO_PI, r = 1.1F + rs.nextFloat() * 0.35F, h = 0.5F + rs.nextFloat() * 0.7F;
            float g = grow((age - 2F - i * 0.3F) / GROW_TICKS);
            if (g <= 0.01F) continue;
            Vector3f dir = new Vector3f(Mth.cos(a) * 0.55F, 1F, Mth.sin(a) * 0.55F).normalize();
            prism(vc, pose, new Vector3f(Mth.cos(a) * r, 0F, Mth.sin(a) * r), dir, h * g, 0.1F + rs.nextFloat() * 0.06F, 5, 0.6F, i, overlay, 0.94F);
        }
    }

    private void star(IceProp e, VertexConsumer vc, PoseStack pose, RandomSource rs, float age, float hp, int overlay) {
        int show = pieces(SPIKES, hp);
        float g = grow(age / (GROW_TICKS * 1.6F));
        float beat = 1F + 0.035F * Mth.sin(age * (e.warning() ? 0.9F : 0.22F));
        pose.translate(0, e.getBbHeight() * 0.5F + Mth.sin(age * 0.07F) * 0.12F, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(18F));
        pose.mulPose(Axis.YP.rotationDegrees(age * 1.6F));
        pose.scale(g * beat * 1.3F, g * beat * 1.3F, g * beat * 1.3F);
        float golden = Mth.PI * (3F - Mth.sqrt(5F));
        for (int i = 0; i < SPIKES; i++) {
            // 球の上にほぼ均等に散らし、少しずらす。長い棘は 3 本に 1 本
            float y = 1F - (i + 0.5F) * 2F / SPIKES, rr = Mth.sqrt(1F - y * y), th = golden * i + (rs.nextFloat() - 0.5F) * 0.5F;
            boolean lng = i % 3 == 0;
            float len = lng ? 1.35F + rs.nextFloat() * 0.45F : 0.6F + rs.nextFloat() * 0.4F, rad = lng ? 0.2F + rs.nextFloat() * 0.06F : 0.24F + rs.nextFloat() * 0.1F;
            if (i >= show && i > 2) continue;      // 欠けた棘
            Vector3f dir = new Vector3f(Mth.cos(th) * rr, y + (rs.nextFloat() - 0.5F) * 0.3F, Mth.sin(th) * rr).normalize();
            prism(vc, pose, new Vector3f(dir).mul(-0.12F), dir, len, rad, lng ? 5 : 6, lng ? 0.3F : 0.5F, i * 1.3F, overlay, 0.95F);
        }
        // 中の芯(明るい小さな結晶。脈を打つ)
        float core = 0.42F * (1F + 0.12F * Mth.sin(age * (e.warning() ? 0.9F : 0.22F)));
        int white = OverlayTexture.pack(OverlayTexture.u(0.85F), OverlayTexture.v(false));
        for (int s = -1; s <= 1; s += 2) prism(vc, pose, new Vector3f(0, -s * 0.02F, 0), new Vector3f(0, s, 0), core, core * 0.75F, 4, 0.05F, 0.4F, white, 1F);
    }

    /**
     * 氷の柱 1 本: 根元 base から dir へ len。sides 角形で、shoulder(長さの割合)から先は尖る。面ごとに塗り分け、先ほど明るい。
     * 根元の輪 → 肩の輪 → 頂。底は見えないので張らない。
     */
    private static void prism(VertexConsumer vc, PoseStack pose, Vector3f base, Vector3f dir, float len, float rad, int sides, float shoulder, float spin, int overlay, float alpha) {
        Vector3f u = Math.abs(dir.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        u = new Vector3f(dir).cross(u).normalize();
        Vector3f v = new Vector3f(dir).cross(u).normalize();
        Vector3f tip = new Vector3f(dir).mul(len).add(base);
        Vector3f[] b = new Vector3f[sides], s = new Vector3f[sides];
        for (int i = 0; i < sides; i++) {
            float a = spin + Mth.TWO_PI * i / sides, c = Mth.cos(a), sn = Mth.sin(a);
            Vector3f ring = new Vector3f(u).mul(c).add(new Vector3f(v).mul(sn));
            b[i] = new Vector3f(ring).mul(rad).add(base);
            s[i] = new Vector3f(ring).mul(rad * 0.86F).add(base).add(new Vector3f(dir).mul(len * shoulder));
        }
        PoseStack.Pose last = pose.last();
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            // 胴の面
            Vector3f n = new Vector3f(b[j]).sub(b[i]).cross(new Vector3f(s[i]).sub(b[i])).normalize();
            float lit = facet(last, n);
            vertex(vc, last, b[i], n, lit, 0.0F, overlay, alpha, 0F, 1F);
            vertex(vc, last, b[j], n, lit, 0.0F, overlay, alpha, 1F, 1F);
            vertex(vc, last, s[j], n, lit, 0.55F, overlay, alpha, 1F, 0.4F);
            vertex(vc, last, s[i], n, lit, 0.55F, overlay, alpha, 0F, 0.4F);
            // 先の面(三角を四角として張る)
            Vector3f n2 = new Vector3f(s[j]).sub(s[i]).cross(new Vector3f(tip).sub(s[i])).normalize();
            float lit2 = facet(last, n2);
            vertex(vc, last, s[i], n2, lit2, 0.55F, overlay, alpha, 0F, 0.4F);
            vertex(vc, last, s[j], n2, lit2, 0.55F, overlay, alpha, 1F, 0.4F);
            vertex(vc, last, tip, n2, lit2, 1F, overlay, alpha, 0.5F, 0F);
            vertex(vc, last, tip, n2, lit2, 1F, overlay, alpha, 0.5F, 0F);
        }
    }

    /** 面の明るさ(0〜1): 世界の向きで決める(回ると面ごとに変わる)。 */
    private static float facet(PoseStack.Pose pose, Vector3f n) {
        Vector3f w = pose.transformNormal(n.x, n.y, n.z, new Vector3f());
        return 0.14F + 0.86F * (0.5F + 0.5F * w.dot(SUN));
    }

    /** lit = 面の明るさ、tipness = 先への近さ(0 = 根元)。 */
    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, Vector3f p, Vector3f n, float lit, float tipness, int overlay, float alpha, float tu, float tv) {
        float[] c = lit < 0.38F ? mix(pal[0], pal[1], lit / 0.38F) : lit < 0.62F ? mix(pal[1], pal[2], (lit - 0.38F) / 0.24F) : lit < 0.85F ? mix(pal[2], pal[3], (lit - 0.62F) / 0.23F) : mix(pal[3], pal[4], (lit - 0.85F) / 0.15F);
        // 先ほど明るく、根元は暗い色へ沈む
        c = tipness > 0.5F ? mix(c, pal[4], (tipness - 0.5F) * 0.9F) : mix(c, pal[0], (0.5F - tipness) * 0.5F);
        vc.addVertex(pose, p.x, p.y, p.z).setColor(c[0], c[1], c[2], alpha).setUv(tu, tv).setOverlay(overlay).setLight(0xF000F0).setNormal(0F, 1F, 0F);      // 面の色は自分で塗り分けるので、描画の陰影は一様(真上向き)にする
    }

    private static float[] mix(float[] a, float[] b, float t) {
        t = Mth.clamp(t, 0F, 1F);
        return new float[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }
}
