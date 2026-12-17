package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.skill.fx.WardPayload;
import com.mmmo.skill.fx.Wards;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 防壁系のスキルの膜(依頼者の指示 2026-12-08「魔装の盾と防壁系のスキルは専用のエフェクト」「張る瞬間 + 効いている間の膜 + 被弾で波紋・割れ」)。
 * 合図はサーバーの skill/fx/Wards。絵は tools/gen_ward_fx.py(_a = 半透明の膜、_g = 足し合わせの光)。
 * 形(スキルごとに一目で分かるように変える):
 * <ul>
 *   <li>魔装の盾: 紫の結晶の殻(多面体の面がゆっくり回る)。被弾で面が波のように光り、切れると面が 1 枚ずつ飛び散る。</li>
 *   <li>魔力の盾: 青い泡(魔力の筋が上へ流れる)。被弾で波紋、マナが尽きると膨らんで弾け、しずくが散る。</li>
 *   <li>多重障壁: 六角の殻を枚数だけ重ねる(内外で逆に回る)。止めるたびに外の 1 枚が光って砕ける。</li>
 *   <li>護りの祈り: 金の光の幕と、傾いて逆に回る文字の輪 2 本と足元の輪。張る時は輪が上から降りる。被弾で輪が光る。</li>
 *   <li>反射の盾: 前の丸い鏡(光の筋が走る)。正面の被弾で波紋、返した時は相手へ光の筋が飛ぶ。</li>
 *   <li>悪食の盾: 前の暗い渦と縁の牙(残りの回数だけ光る)。飲み込むたびに牙が噛み合い、周りの光を吸い込む。終わりは渦が縮んで閉じる。</li>
 * </ul>
 * 明るい景色の前でも見えるよう、膜は暗めの色(SHADE)で重ね、線は足し合わせの光で描く。自分が一人称の時は膜を薄くして前を塞がない。数値は私の判断。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class WardRender {

    /** 現れる・消える・弾ける長さ、波紋の長さ、割れの光の長さ、噛む長さ(tick)。 */
    public static final int APPEAR = 8, FADE = 10, BURST = 6, RIPPLE_LIFE = 14, CRACK_LIFE = 5, BITE_LIFE = 7, BEAM_LIFE = 8;
    /** 球の分け数(周り・縦)、円の分け数(周り・輪)。 */
    public static final int SLICES = 28, STACKS = 16, DISC_SLICES = 28, DISC_RINGS = 6;
    /** 膜の暗さ(1 = スキルの色のまま)、一人称の自分の膜の薄さ、前の盾の薄さ。 */
    public static final float SHADE = 0.5F, FIRST_PERSON = 0.25F, FIRST_PERSON_FRONT = 0.45F;
    /** 一人称の自分の前の盾: 下げる高さ・前へ出す長さ・大きさ・光の強さ(画面の下に構えた盾のように見せ、前を塞がない)。 */
    public static final float FP_DROP = 0.3F, FP_AHEAD = 0.5F, FP_SCALE = 0.55F, FP_GLOW = 0.5F;
    /** 波紋の進む速さ(ラジアン / tick)と幅。 */
    public static final float RIPPLE_SPEED = 0.24F, RIPPLE_WIDTH = 0.3F;
    /** 多重障壁の 1 枚ごとの広がり、悪食の盾の牙の数(サーバーの回数と同じ)。 */
    public static final float LAYER_STEP = 0.12F;
    public static final int TEETH = 10;

    private static ResourceLocation tex(String name) {
        return Mmmo.id("textures/fx/ward_" + name + ".png");
    }

    private static final ResourceLocation HEX_A = tex("hex_a"), HEX_G = tex("hex_g"), FLOW_A = tex("flow_a"), FLOW_G = tex("flow_g"), RAY_A = tex("ray_a"), RAY_G = tex("ray_g"),
            RUNE_A = tex("rune_a"), RUNE_G = tex("rune_g"), MIRROR_A = tex("mirror_a"), MIRROR_G = tex("mirror_g"), MAW_A = tex("maw_a"), MAW_G = tex("maw_g"),
            TOOTH_A = tex("tooth_a"), TOOTH_G = tex("tooth_g"), SHARD_A = tex("shard_a"), SHARD_G = tex("shard_g"), FACET_A = tex("facet_a"), FACET_G = tex("facet_g");

    /**
     * 膜の描き先: 絵ごとに専用の器(半透明を先、足し合わせの光を後に描く)。共有の器は別の絵を頼むと前の絵を閉じるので、
     * 半透明と光を交互に書く形(欠片・輪・牙)が書けない。
     */
    private static MultiBufferSource.BufferSource source;

    private static MultiBufferSource.BufferSource source() {
        if (source == null) {
            java.util.SequencedMap<RenderType, com.mojang.blaze3d.vertex.ByteBufferBuilder> map = new java.util.LinkedHashMap<>();
            for (ResourceLocation a : List.of(HEX_A, FLOW_A, RAY_A, RUNE_A, MIRROR_A, MAW_A, TOOTH_A, SHARD_A, FACET_A))
                map.put(RenderType.entityTranslucentEmissive(a), new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 15));
            for (ResourceLocation g : List.of(HEX_G, FLOW_G, RAY_G, RUNE_G, MIRROR_G, MAW_G, TOOTH_G, SHARD_G, FACET_G))
                map.put(RenderType.eyes(g), new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 15));
            source = MultiBufferSource.immediateWithBuffers(map, new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 12));
        }
        return source;
    }

    private record Ripple(Vec3 dir, float start) {}

    private static final class Ward {
        int entity, color, count, endMode;   // endMode: 0 = 効いている、1 = 時間で消える、2 = 破れた
        Wards.Style style;
        float start, endStart = -1, crack = -99, bite = -99, flash = -99;
        int crackLayer;
        long lastSet;
        final List<Ripple> ripples = new ArrayList<>();
    }

    private static final class Shard {
        double x, y, z, vx, vy, vz;
        float size, angle, spin, grav;
        Vector3f axis;
        int age, life, color;
        boolean tri;   // 結晶の面(三角)
        ResourceLocation a, g;
    }

    private record Beam(Vec3 from, Vec3 dir, float start, int color) {}

    private static final Map<Long, Ward> WARDS = new HashMap<>();
    private static final List<Shard> SHARDS = new ArrayList<>();
    private static final List<Beam> BEAMS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    /** 結晶の殻の面(正二十面体を 1 回分けた 80 面。単位球の上)。 */
    private static final List<float[][]> FACETS = icosphere();

    private WardRender() {}

    private static long key(int entity, int style) {
        return (long) entity * 8 + style;
    }

    // ---------------------------------------------------------------- 合図

    public static void set(WardPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Wards.Style[] styles = Wards.Style.values();
        Wards.Style style = styles[Mth.clamp(p.style(), 0, styles.length - 1)];
        long now = mc.level.getGameTime();
        long k = key(p.entity(), style.ordinal());
        Ward w = WARDS.get(k);
        Entity e = mc.level.getEntity(p.entity());
        Vec3 dir = new Vec3(p.dx(), p.dy(), p.dz());
        switch (p.event()) {
            case Wards.SET -> {
                if (w == null || w.endMode != 0) {
                    w = new Ward();
                    w.entity = p.entity();
                    w.style = style;
                    w.start = now;
                    WARDS.put(k, w);
                    if (e != null) raised(e, style);
                }
                w.color = p.color();
                w.count = p.count();
                w.lastSet = now;
            }
            case Wards.HIT -> {
                if (w == null || w.endMode != 0) return;
                if ((style == Wards.Style.MIRROR || style == Wards.Style.MAW) && e != null && dir.dot(facing(e, 1F)) < 0.2) return;   // 前の盾は前だけ
                w.ripples.add(new Ripple(dir, now));
                if (w.ripples.size() > 6) w.ripples.remove(0);
                if (e != null) sound(e, SoundEvents.AMETHYST_BLOCK_HIT, 0.8F, pitch(style));
            }
            case Wards.CRACK -> {
                if (w == null) return;
                w.crackLayer = p.count();
                w.count = p.count();
                w.crack = now;
                if (e != null) {
                    burst(e, w, 1F + LAYER_STEP * p.count(), 18);
                    sound(e, SoundEvents.GLASS_BREAK, 0.7F, 1.5F);
                }
            }
            case Wards.BITE -> {
                if (w == null) return;
                w.count = p.count();
                w.bite = now;
                if (e != null) {
                    suck(e, w);
                    sound(e, SoundEvents.EVOKER_FANGS_ATTACK, 0.7F, 0.8F);
                }
            }
            case Wards.REFLECT -> {
                if (w == null || e == null) return;
                w.flash = now;
                Vec3 c = center(e, 1F);
                BEAMS.add(new Beam(c.add(dir.scale(1.0)), dir, now, w.color));
                sound(e, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F, 1.6F);
            }
            case Wards.FADE, Wards.BREAK -> {
                if (w == null || w.endMode != 0) return;
                w.endMode = p.event() == Wards.BREAK ? 2 : 1;
                w.endStart = now;
                if (e != null) ended(e, w);
            }
            default -> { }
        }
    }

    /** 張った時の音。 */
    private static void raised(Entity e, Wards.Style style) {
        switch (style) {
            case HOLY -> sound(e, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8F, 0.7F);
            case MAW -> sound(e, SoundEvents.SCULK_CATALYST_BLOOM, 1.0F, 0.6F);
            case MIRROR -> sound(e, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8F, 1.4F);
            default -> sound(e, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, pitch(style));
        }
    }

    /** 切れた時: 破れたら欠片が飛ぶ(魔力の盾はしずく、悪食の盾は閉じる)。時間で消える時は静かに薄れる。 */
    private static void ended(Entity e, Ward w) {
        boolean broke = w.endMode == 2;
        switch (w.style) {
            case MAGI -> {
                facets(e, w, broke ? 1.0F : 0.4F);
                sound(e, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.0F, 1.0F);
            }
            case MANA -> {
                if (broke) {
                    burst(e, w, 1.2F, 20);
                    sound(e, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1.0F, 0.7F);
                }
            }
            case LAYERS -> {
                burst(e, w, 1F, broke ? 24 : 8);
                if (broke) sound(e, SoundEvents.GLASS_BREAK, 0.9F, 1.2F);
            }
            case MIRROR -> {
                if (broke) {
                    burst(e, w, 1F, 12);
                    sound(e, SoundEvents.GLASS_BREAK, 0.8F, 1.0F);
                }
            }
            case MAW -> sound(e, SoundEvents.EVOKER_FANGS_ATTACK, 0.6F, 0.5F);
            case HOLY -> { }
        }
        Minecraft mc = Minecraft.getInstance();
        if (broke && e == mc.player) CameraShake.add(0.6F, 5);
    }

    private static float pitch(Wards.Style s) {
        return switch (s) {
            case MAGI -> 0.9F;
            case MANA -> 1.3F;
            case LAYERS -> 1.6F;
            case HOLY -> 0.8F;
            case MIRROR -> 1.8F;
            case MAW -> 0.5F;
        };
    }

    private static void sound(Entity e, SoundEvent s, float vol, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.level.playLocalSound(e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), s, SoundSource.PLAYERS, vol, pitch, false);
    }

    // ---------------------------------------------------------------- 形の大きさ

    private static Vec3 center(Entity e, float partial) {
        return e.getPosition(partial).add(0, e.getBbHeight() * 0.5, 0);
    }

    private static float rx(Entity e) {
        return Math.max(0.7F, e.getBbWidth() * 0.5F + 0.5F);
    }

    private static float ry(Entity e) {
        return Math.max(0.8F, e.getBbHeight() * 0.5F + 0.28F);
    }

    private static Vec3 facing(Entity e, float partial) {
        return Vec3.directionFromRotation(0F, e.getViewYRot(partial));
    }

    // ---------------------------------------------------------------- 欠片

    /** 殻の表面(大きさ scale)から n 個の欠片を外へ飛ばす。 */
    private static void burst(Entity e, Ward w, float scale, int n) {
        Vec3 c = center(e, 1F);
        float rx = rx(e) * scale, ry = ry(e) * scale;
        boolean front = w.style == Wards.Style.MIRROR;
        Vec3 f = facing(e, 1F);
        for (int i = 0; i < n; i++) {
            Vec3 d;
            if (front) {
                d = f.add((RANDOM.nextDouble() - 0.5) * 1.2, (RANDOM.nextDouble() - 0.5) * 1.4, (RANDOM.nextDouble() - 0.5) * 1.2).normalize();
            } else {
                double y = RANDOM.nextDouble() * 2 - 1, a = RANDOM.nextDouble() * Math.PI * 2, h = Math.sqrt(1 - y * y);
                d = new Vec3(Math.cos(a) * h, y, Math.sin(a) * h);
            }
            Shard s = shard(c.x + d.x * rx, c.y + d.y * ry, c.z + d.z * rx, w.color);
            double sp = w.style == Wards.Style.MANA ? 0.12 + RANDOM.nextDouble() * 0.12 : 0.08 + RANDOM.nextDouble() * 0.14;
            s.vx = d.x * sp;
            s.vy = d.y * sp + 0.05;
            s.vz = d.z * sp;
            if (w.style == Wards.Style.MANA) s.size *= 0.6F;
            SHARDS.add(s);
        }
    }

    /** 結晶の殻の面を 1 枚ずつ外へ(切れた時)。ratio = 飛ばす面の割合。 */
    private static void facets(Entity e, Ward w, float ratio) {
        Vec3 c = center(e, 1F);
        float rx = rx(e), ry = ry(e), turn = turn(w, Minecraft.getInstance().level.getGameTime());
        for (float[][] f : FACETS) {
            if (RANDOM.nextFloat() > ratio * 0.6F) continue;
            float[] m = mid(f);
            float cs = Mth.cos(turn), sn = Mth.sin(turn);
            double x = m[0] * cs - m[2] * sn, z = m[0] * sn + m[2] * cs;
            Shard s = shard(c.x + x * rx, c.y + m[1] * ry, c.z + z * rx, w.color);
            s.tri = true;
            s.a = FACET_A;
            s.g = FACET_G;
            s.size = 0.32F + RANDOM.nextFloat() * 0.12F;
            double sp = 0.07 + RANDOM.nextDouble() * 0.1;
            s.vx = x * sp;
            s.vy = m[1] * sp + 0.06;
            s.vz = z * sp;
            SHARDS.add(s);
        }
    }

    /** 悪食の盾が飲み込む: 周りの光が渦の芯へ吸い込まれる。 */
    private static void suck(Entity e, Ward w) {
        Vec3 c = center(e, 1F), f = facing(e, 1F), core = c.add(f.scale(0.75));
        for (int i = 0; i < 12; i++) {
            Vec3 d = new Vec3(RANDOM.nextDouble() - 0.5, RANDOM.nextDouble() - 0.5, RANDOM.nextDouble() - 0.5).normalize().scale(1.4 + RANDOM.nextDouble() * 0.6);
            Vec3 at = core.add(d).add(f.scale(0.6));
            Shard s = shard(at.x, at.y, at.z, MobFxClient.mix(w.color, 0xFFFFFF, 0.3F));
            s.life = 6;
            s.grav = 0;
            s.size = 0.14F;
            s.vx = (core.x - at.x) / s.life;
            s.vy = (core.y - at.y) / s.life;
            s.vz = (core.z - at.z) / s.life;
            SHARDS.add(s);
        }
    }

    private static Shard shard(double x, double y, double z, int color) {
        Shard s = new Shard();
        s.x = x;
        s.y = y;
        s.z = z;
        s.color = color;
        s.size = 0.18F + RANDOM.nextFloat() * 0.14F;
        s.life = 14 + RANDOM.nextInt(8);
        s.spin = (RANDOM.nextFloat() - 0.5F) * 0.8F;
        s.angle = RANDOM.nextFloat() * 6.28F;
        s.grav = 0.025F;
        s.axis = new Vector3f(RANDOM.nextFloat() - 0.5F, RANDOM.nextFloat() - 0.5F, RANDOM.nextFloat() - 0.5F).normalize();
        s.a = SHARD_A;
        s.g = SHARD_G;
        return s;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        long now = mc.level.getGameTime();
        for (Iterator<Ward> it = WARDS.values().iterator(); it.hasNext(); ) {
            Ward w = it.next();
            boolean gone = w.endMode != 0 && now - w.endStart > Math.max(FADE, BURST) + 1;
            boolean stale = w.endMode == 0 && now - w.lastSet > Wards.REFRESH * 3;   // 送り直しが途切れた(見えなくなった)
            if (gone || stale || mc.level.getEntity(w.entity) == null && w.endMode == 0) {
                it.remove();
                continue;
            }
            w.ripples.removeIf(r -> now - r.start > RIPPLE_LIFE);
        }
        for (Iterator<Shard> it = SHARDS.iterator(); it.hasNext(); ) {
            Shard s = it.next();
            if (++s.age >= s.life) {
                it.remove();
                continue;
            }
            s.x += s.vx;
            s.y += s.vy;
            s.z += s.vz;
            s.vx *= 0.93;
            s.vz *= 0.93;
            s.vy = s.vy * 0.93 - s.grav;
            s.angle += s.spin;
        }
        BEAMS.removeIf(b -> now - b.start > BEAM_LIFE);
    }

    // ---------------------------------------------------------------- 描く

    /** 1 回の描画で使う物(色と、カメラから見た中心)。 */
    private static final class Frame {
        PoseStack pose;
        MultiBufferSource.BufferSource buffers;
        Vec3 eye;
        float t;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || WARDS.isEmpty() && SHARDS.isEmpty() && BEAMS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Camera cam = event.getCamera();
        Frame fr = new Frame();
        fr.pose = event.getPoseStack();
        fr.buffers = source();
        fr.eye = cam.getPosition();
        fr.t = mc.level.getGameTime() + partial;
        for (Ward w : WARDS.values()) {
            Entity e = mc.level.getEntity(w.entity);
            if (e == null) continue;
            Vec3 c = center(e, partial);
            if (c.distanceToSqr(fr.eye) > 96 * 96) continue;
            boolean fp = e == mc.player && mc.options.getCameraType().isFirstPerson();
            switch (w.style) {
                case MAGI -> crystal(fr, w, e, c, fp);
                case MANA -> bubble(fr, w, e, c, fp);
                case LAYERS -> layers(fr, w, e, c, fp);
                case HOLY -> holy(fr, w, e, c, fp, partial);
                case MIRROR -> mirror(fr, w, e, c, fp, partial);
                case MAW -> maw(fr, w, e, c, fp, partial);
            }
        }
        shards(fr, cam);
        beams(fr, cam);
        fr.buffers.endBatch();
    }

    /** 現れ方(0 → 1。少し行き過ぎて戻る)。 */
    private static float grow(Ward w, float t) {
        float k = Mth.clamp((t - w.start) / APPEAR, 0, 1);
        float b = 1.7F;
        float q = k - 1;
        return 1 + (b + 1) * q * q * q + b * q * q;
    }

    /** 張る時の光(1 → 0)。 */
    private static float rise(Ward w, float t) {
        float k = Mth.clamp((t - w.start) / APPEAR, 0, 1);
        return (1 - k) * (1 - k);
    }

    /** 終わりの進み(0 → 1。効いている間は 0)。 */
    private static float ending(Ward w, float t, int len) {
        return w.endMode == 0 ? 0 : Mth.clamp((t - w.endStart) / len, 0, 1);
    }

    private static float decay(float since, int life) {
        return since < 0 || since > life ? 0 : 1 - since / life;
    }

    private static float turn(Ward w, float t) {
        return t * 0.02F;
    }

    // ---- 球の膜(魔力の盾・多重障壁・護りの祈り)

    /**
     * 楕円の膜。base + edge × 縁らしさ = 半透明の濃さ、glow = 足し合わせの光の強さ(縁と波紋で増える)。
     * u・v は模様の繰り返しの数とずらし。flash = 全体を光らせる強さ。
     */
    private static void shell(Frame fr, Ward w, Vec3 c, float rx, float ry, ResourceLocation a, ResourceLocation g, float around, float up, float du, float dv,
                              float base, float edge, float glow, float flash, List<Ripple> ripples) {
        float cr = r(w.color), cg = gr(w.color), cb = b(w.color);
        Vec3 off = c.subtract(fr.eye);
        int nv = (SLICES + 1) * (STACKS + 1);
        float[] px = new float[nv], py = new float[nv], pz = new float[nv], al = new float[nv], gl = new float[nv], uu = new float[nv], vv = new float[nv];
        for (int j = 0; j <= STACKS; j++) {
            double lat = -Math.PI / 2 + Math.PI * j / STACKS;
            for (int i = 0; i <= SLICES; i++) {
                double lon = Math.PI * 2 * i / SLICES;
                int k = j * (SLICES + 1) + i;
                float nx = (float) (Math.cos(lat) * Math.cos(lon)), ny = (float) Math.sin(lat), nz = (float) (Math.cos(lat) * Math.sin(lon));
                px[k] = nx * rx;
                py[k] = ny * ry;
                pz[k] = nz * rx;
                float rim = rim(off, px[k], py[k], pz[k], nx, ny, nz);
                float rip = ripple(fr.t, ripples, nx, ny, nz);
                al[k] = Mth.clamp((base + edge * rim) * (1 + 0.6F * rip), 0, 1);
                gl[k] = glow * (0.3F + 0.7F * rim) + rip * 1.4F + flash;
                uu[k] = around * i / SLICES + du;
                vv[k] = up * j / STACKS + dv;
            }
        }
        PoseStack.Pose p = fr.pose.last();
        fr.pose.pushPose();
        fr.pose.translate(off.x, off.y, off.z);
        p = fr.pose.last();
        Matrix4f m = p.pose();
        VertexConsumer va = fr.buffers.getBuffer(RenderType.entityTranslucentEmissive(a));
        float sr = cr * SHADE, sg = cg * SHADE, sb = cb * SHADE;
        for (int j = 0; j < STACKS; j++) {
            for (int i = 0; i < SLICES; i++) {
                int k0 = j * (SLICES + 1) + i, k1 = k0 + 1, k2 = k0 + SLICES + 2, k3 = k0 + SLICES + 1;
                quadA(va, p, m, px, py, pz, uu, vv, al, k0, k1, k2, k3, sr, sg, sb);
                quadA(va, p, m, px, py, pz, uu, vv, al, k3, k2, k1, k0, sr, sg, sb);
            }
        }
        VertexConsumer vg = fr.buffers.getBuffer(RenderType.eyes(g));
        for (int j = 0; j < STACKS; j++) {
            for (int i = 0; i < SLICES; i++) {
                int k0 = j * (SLICES + 1) + i, k1 = k0 + 1, k2 = k0 + SLICES + 2, k3 = k0 + SLICES + 1;
                quadG(vg, p, m, px, py, pz, uu, vv, gl, k0, k1, k2, k3, cr, cg, cb);
                quadG(vg, p, m, px, py, pz, uu, vv, gl, k3, k2, k1, k0, cr, cg, cb);
            }
        }
        fr.pose.popPose();
    }

    /** 目から見て膜が横向きになる所ほど 1(縁)。 */
    private static float rim(Vec3 off, float x, float y, float z, float nx, float ny, float nz) {
        double vx = off.x + x, vy = off.y + y, vz = off.z + z;
        double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (len < 1e-4) return 0;
        double dot = Math.abs((vx * nx + vy * ny + vz * nz) / len);
        return (float) Math.pow(1 - Math.min(1, dot), 1.5);
    }

    /** 被弾の波紋の明るさ: 当たった所が光り、輪が広がって薄れる。 */
    private static float ripple(float t, List<Ripple> ripples, float nx, float ny, float nz) {
        float sum = 0;
        for (Ripple r : ripples) {
            float age = t - r.start;
            if (age < 0 || age > RIPPLE_LIFE) continue;
            double d = Math.acos(Mth.clamp(nx * r.dir.x + ny * r.dir.y + nz * r.dir.z, -1, 1));
            float front = age * RIPPLE_SPEED, life = 1 - age / RIPPLE_LIFE;
            float wave = (float) Math.exp(-Math.pow((d - front) / RIPPLE_WIDTH, 2)) * life * life;
            float spot = (float) Math.exp(-Math.pow(d / 0.35, 2)) * Math.max(0, 1 - age / 4F);
            sum += wave + spot * 1.5F;
        }
        return sum;
    }

    private static void bubble(Frame fr, Ward w, Entity e, Vec3 c, boolean fp) {
        float t = fr.t;
        float s = grow(w, t), a = 1, flash = rise(w, t) * 1.2F;
        if (w.endMode == 2) {   // 膨らんで弾ける
            float q = ending(w, t, BURST);
            s = 1 + 0.35F * q;
            a = 1 - q;
            flash = (1 - q) * 0.8F;
        } else if (w.endMode == 1) {
            float q = ending(w, t, FADE);
            s = 1 + 0.08F * q;
            a = 1 - q;
        }
        if (a <= 0) return;
        s *= 1 + 0.015F * Mth.sin(t * 0.25F);
        float dim = fp ? FIRST_PERSON : 1;
        shell(fr, w, c, rx(e) * s, ry(e) * s, FLOW_A, FLOW_G, 3, 2, t * 0.002F, -t * 0.012F, 0.10F * a * dim, 0.55F * a * dim, 0.35F * a, flash * a, w.ripples);
    }

    private static void layers(Frame fr, Ward w, Entity e, Vec3 c, boolean fp) {
        float t = fr.t;
        float s = grow(w, t), a = 1 - ending(w, t, FADE), dim = fp ? FIRST_PERSON : 1;
        if (w.endMode == 2) a = 0;
        int n = Math.max(0, Math.min(3, w.count));
        for (int k = 0; k < n && a > 0; k++) {
            float sk = s * (1 + LAYER_STEP * k), fade = 1 - 0.22F * k, dir = k % 2 == 0 ? 1 : -1;
            // 張る時は内の殻から順に現れる
            float late = Mth.clamp((t - w.start - k * 2) / APPEAR, 0, 1);
            if (late <= 0) continue;
            List<Ripple> rip = k == n - 1 ? w.ripples : List.of();
            shell(fr, w, c, rx(e) * sk, ry(e) * sk, HEX_A, HEX_G, 5, 3, dir * t * 0.003F, 0, 0.08F * a * fade * dim * late, 0.5F * a * fade * dim * late,
                    0.4F * a * fade, rise(w, t) * 1.1F + (1 - late), rip);
        }
        // 割れた外の 1 枚: 一瞬強く光って広がりながら消える(欠片は burst)
        float cs = t - w.crack;
        if (cs >= 0 && cs < CRACK_LIFE || w.endMode == 2 && t - w.endStart < CRACK_LIFE) {
            float q = w.endMode == 2 ? (t - w.endStart) / CRACK_LIFE : cs / CRACK_LIFE;
            int layer = w.endMode == 2 ? 0 : w.crackLayer;
            float sk = (1 + LAYER_STEP * layer) * (1 + 0.12F * q);
            shell(fr, w, c, rx(e) * sk, ry(e) * sk, HEX_A, HEX_G, 5, 3, 0, 0, 0, 0, 0, (1 - q) * (1 - q) * 1.6F, List.of());
        }
    }

    private static void holy(Frame fr, Ward w, Entity e, Vec3 c, boolean fp, float partial) {
        float t = fr.t;
        float a = 1 - ending(w, t, FADE), dim = fp ? FIRST_PERSON : 1;
        if (a <= 0) return;
        float s = grow(w, t), drop = (1 - Mth.clamp((t - w.start) / (APPEAR * 1.5F), 0, 1));
        float hitGlow = 0;
        for (Ripple r : w.ripples) hitGlow += decay(t - r.start, 8);
        shell(fr, w, c, rx(e) * s, ry(e) * s, RAY_A, RAY_G, 4, 1, 0, -t * 0.01F, 0.08F * a * dim, 0.45F * a * dim, 0.3F * a, rise(w, t) * 0.9F, w.ripples);
        // 文字の輪 2 本(傾いて逆に回る。張る時は上から降りる)と足元の輪
        float rr = rx(e) * 1.12F, glow = (0.9F + 0.3F * Mth.sin(t * 0.2F) + hitGlow * 1.5F) * a * (fp ? FP_GLOW : 1);
        float yaw = e.getViewYRot(partial);
        ring(fr, w, c.add(0, 0.18 + drop * 1.6, 0), rr, 0.11F, yaw + t * 2.2F, 20, glow, a * dim);
        ring(fr, w, c.add(0, -0.3 + drop * 2.2, 0), rr * 0.95F, 0.09F, yaw - t * 1.7F, -16, glow, a * dim);
        Vec3 feet = e.getPosition(partial).add(0, 0.03, 0);
        halo(fr, w, feet, rx(e) * 0.55F, rx(e) * 1.05F, t * 0.6F, glow * 0.8F, a * dim);
    }

    /** 文字の輪(帯)。tilt = 前後の傾き(度)、spin = 回り(度)。 */
    private static void ring(Frame fr, Ward w, Vec3 c, float radius, float half, float spin, float tilt, float glow, float alpha) {
        Vec3 off = c.subtract(fr.eye);
        fr.pose.pushPose();
        fr.pose.translate(off.x, off.y, off.z);
        fr.pose.mulPose(new Quaternionf().rotationY((float) Math.toRadians(-spin)).rotateX((float) Math.toRadians(tilt)));
        PoseStack.Pose p = fr.pose.last();
        Matrix4f m = p.pose();
        float cr = r(w.color), cg = gr(w.color), cb = b(w.color);
        VertexConsumer va = fr.buffers.getBuffer(RenderType.entityTranslucentEmissive(RUNE_A));
        VertexConsumer vg = fr.buffers.getBuffer(RenderType.eyes(RUNE_G));
        int n = 32;
        float reps = 3;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            float x0 = (float) Math.cos(a0) * radius, z0 = (float) Math.sin(a0) * radius, x1 = (float) Math.cos(a1) * radius, z1 = (float) Math.sin(a1) * radius;
            float u0 = reps * i / n, u1 = reps * (i + 1) / n;
            for (int side = 0; side < 2; side++) {
                VertexConsumer vc = side == 0 ? va : vg;
                float rr = side == 0 ? cr * SHADE : cr * glow, gg = side == 0 ? cg * SHADE : cg * glow, bb = side == 0 ? cb * SHADE : cb * glow, aa = side == 0 ? 0.7F * alpha : 1;
                vertex(vc, p, m, x0, -half, z0, u0, 1, rr, gg, bb, aa);
                vertex(vc, p, m, x1, -half, z1, u1, 1, rr, gg, bb, aa);
                vertex(vc, p, m, x1, half, z1, u1, 0, rr, gg, bb, aa);
                vertex(vc, p, m, x0, half, z0, u0, 0, rr, gg, bb, aa);
                vertex(vc, p, m, x0, half, z0, u0, 0, rr, gg, bb, aa);
                vertex(vc, p, m, x1, half, z1, u1, 0, rr, gg, bb, aa);
                vertex(vc, p, m, x1, -half, z1, u1, 1, rr, gg, bb, aa);
                vertex(vc, p, m, x0, -half, z0, u0, 1, rr, gg, bb, aa);
            }
        }
        fr.pose.popPose();
    }

    /** 足元の輪(平らな帯。文字が外を向いて回る)。 */
    private static void halo(Frame fr, Ward w, Vec3 at, float inner, float outer, float spin, float glow, float alpha) {
        Vec3 off = at.subtract(fr.eye);
        fr.pose.pushPose();
        fr.pose.translate(off.x, off.y, off.z);
        fr.pose.mulPose(new Quaternionf().rotationY((float) Math.toRadians(spin)));
        PoseStack.Pose p = fr.pose.last();
        Matrix4f m = p.pose();
        float cr = r(w.color), cg = gr(w.color), cb = b(w.color);
        VertexConsumer va = fr.buffers.getBuffer(RenderType.entityTranslucentEmissive(RUNE_A));
        VertexConsumer vg = fr.buffers.getBuffer(RenderType.eyes(RUNE_G));
        int n = 32;
        float reps = 4;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float u0 = reps * i / n, u1 = reps * (i + 1) / n;
            for (int side = 0; side < 2; side++) {
                VertexConsumer vc = side == 0 ? va : vg;
                float rr = side == 0 ? cr * SHADE : cr * glow, gg = side == 0 ? cg * SHADE : cg * glow, bb = side == 0 ? cb * SHADE : cb * glow, aa = side == 0 ? 0.6F * alpha : 1;
                vertex(vc, p, m, c0 * inner, 0, s0 * inner, u0, 1, rr, gg, bb, aa);
                vertex(vc, p, m, c1 * inner, 0, s1 * inner, u1, 1, rr, gg, bb, aa);
                vertex(vc, p, m, c1 * outer, 0, s1 * outer, u1, 0, rr, gg, bb, aa);
                vertex(vc, p, m, c0 * outer, 0, s0 * outer, u0, 0, rr, gg, bb, aa);
                vertex(vc, p, m, c0 * outer, 0, s0 * outer, u0, 0, rr, gg, bb, aa);
                vertex(vc, p, m, c1 * outer, 0, s1 * outer, u1, 0, rr, gg, bb, aa);
                vertex(vc, p, m, c1 * inner, 0, s1 * inner, u1, 1, rr, gg, bb, aa);
                vertex(vc, p, m, c0 * inner, 0, s0 * inner, u0, 1, rr, gg, bb, aa);
            }
        }
        fr.pose.popPose();
    }

    // ---- 結晶の殻(魔装の盾)

    private static void crystal(Frame fr, Ward w, Entity e, Vec3 c, boolean fp) {
        float t = fr.t;
        if (w.endMode != 0) return;   // 切れたら面が飛ぶ(facets)
        float s = grow(w, t), flash = rise(w, t) * 1.3F, dim = fp ? FIRST_PERSON : 1;
        float rx = rx(e) * s, ry = ry(e) * s, turn = turn(w, t), cs = Mth.cos(turn), sn = Mth.sin(turn);
        float cr = r(w.color), cg = gr(w.color), cb = b(w.color);
        Vec3 off = c.subtract(fr.eye);
        fr.pose.pushPose();
        fr.pose.translate(off.x, off.y, off.z);
        PoseStack.Pose p = fr.pose.last();
        Matrix4f m = p.pose();
        VertexConsumer va = fr.buffers.getBuffer(RenderType.entityTranslucentEmissive(FACET_A));
        VertexConsumer vg = fr.buffers.getBuffer(RenderType.eyes(FACET_G));
        int idx = 0;
        for (float[][] f : FACETS) {
            float[] mid = mid(f);
            float mx = mid[0] * cs - mid[2] * sn, mz = mid[0] * sn + mid[2] * cs;
            // 面ごとに少し浮き沈みする(結晶の呼吸)
            float breathe = 1 + 0.025F * Mth.sin(t * 0.12F + idx * 1.7F);
            float[][] q = new float[3][];
            for (int k = 0; k < 3; k++) {
                float x = f[k][0] * cs - f[k][2] * sn, z = f[k][0] * sn + f[k][2] * cs;
                q[k] = new float[] {x * rx * breathe, f[k][1] * ry * breathe, z * rx * breathe};
            }
            float rim = rim(off, mx * rx, mid[1] * ry, mz * rx, mx, mid[1], mz);
            float rip = ripple(t, w.ripples, mx, mid[1], mz);
            float alpha = Mth.clamp((0.18F + 0.5F * rim) * dim * (1 + rip), 0, 1);
            float glow = 0.45F + 0.25F * Mth.sin(t * 0.15F + idx) * 0.5F + rim * 0.4F + rip * 1.6F + flash;
            tri(va, p, m, q, cr * SHADE, cg * SHADE, cb * SHADE, alpha);
            tri(vg, p, m, q, cr * glow, cg * glow, cb * glow, 1);
            idx++;
        }
        fr.pose.popPose();
    }

    private static void tri(VertexConsumer vc, PoseStack.Pose p, Matrix4f m, float[][] q, float r, float g, float b, float a) {
        vertex(vc, p, m, q[0][0], q[0][1], q[0][2], 0, 1, r, g, b, a);
        vertex(vc, p, m, q[1][0], q[1][1], q[1][2], 1, 1, r, g, b, a);
        vertex(vc, p, m, q[2][0], q[2][1], q[2][2], 0.5F, 0, r, g, b, a);
        vertex(vc, p, m, q[2][0], q[2][1], q[2][2], 0.5F, 0, r, g, b, a);
        vertex(vc, p, m, q[2][0], q[2][1], q[2][2], 0.5F, 0, r, g, b, a);
        vertex(vc, p, m, q[1][0], q[1][1], q[1][2], 1, 1, r, g, b, a);
        vertex(vc, p, m, q[0][0], q[0][1], q[0][2], 0, 1, r, g, b, a);
        vertex(vc, p, m, q[0][0], q[0][1], q[0][2], 0, 1, r, g, b, a);
    }

    private static float[] mid(float[][] f) {
        float x = (f[0][0] + f[1][0] + f[2][0]) / 3, y = (f[0][1] + f[1][1] + f[2][1]) / 3, z = (f[0][2] + f[1][2] + f[2][2]) / 3;
        float l = Mth.sqrt(x * x + y * y + z * z);
        return new float[] {x / l, y / l, z / l};
    }

    private static List<float[][]> icosphere() {
        float g = (1 + Mth.sqrt(5)) / 2;
        float[][] v = {{-1, g, 0}, {1, g, 0}, {-1, -g, 0}, {1, -g, 0}, {0, -1, g}, {0, 1, g}, {0, -1, -g}, {0, 1, -g}, {g, 0, -1}, {g, 0, 1}, {-g, 0, -1}, {-g, 0, 1}};
        for (float[] p : v) norm(p);
        int[][] f = {{0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11}, {1, 5, 9}, {5, 11, 4}, {11, 10, 2}, {10, 7, 6}, {7, 1, 8},
                {3, 9, 4}, {3, 4, 2}, {3, 2, 6}, {3, 6, 8}, {3, 8, 9}, {4, 9, 5}, {2, 4, 11}, {6, 2, 10}, {8, 6, 7}, {9, 8, 1}};
        List<float[][]> out = new ArrayList<>();
        for (int[] t : f) {
            float[] a = v[t[0]], b = v[t[1]], c = v[t[2]];
            float[] ab = half(a, b), bc = half(b, c), ca = half(c, a);
            out.add(new float[][] {a, ab, ca});
            out.add(new float[][] {ab, b, bc});
            out.add(new float[][] {ca, bc, c});
            out.add(new float[][] {ab, bc, ca});
        }
        return out;
    }

    private static float[] half(float[] a, float[] b) {
        float[] m = {(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2};
        norm(m);
        return m;
    }

    private static void norm(float[] p) {
        float l = Mth.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]);
        p[0] /= l;
        p[1] /= l;
        p[2] /= l;
    }

    // ---- 前の盾(反射の盾・悪食の盾)

    private static void mirror(Frame fr, Ward w, Entity e, Vec3 c, boolean fp, float partial) {
        float t = fr.t;
        float a = 1 - ending(w, t, FADE);
        if (w.endMode == 2) a = 0;
        if (a <= 0) return;
        float k = grow(w, t), dim = fp ? FIRST_PERSON_FRONT : 1;
        float yaw = e.getViewYRot(partial);
        Vec3 f = Vec3.directionFromRotation(0F, yaw), right = new Vec3(-f.z, 0, f.x), up = new Vec3(0, 1, 0);
        float R = 1.05F * (fp ? FP_SCALE : 1), maxA = (float) Math.toRadians(56) * Mth.clamp(k, 0.05F, 1.2F);
        if (fp) c = c.add(f.scale(FP_AHEAD + 0.45F)).add(0, -FP_DROP, 0);
        float sweep = (t * 0.05F) % 3F - 1.5F, flash = decay(t - w.flash, 6) * 1.8F + rise(w, t) * 1.2F;
        float cr = r(w.color), cg = gr(w.color), cb = b(w.color);
        Vec3 base = c.subtract(f.scale(0.25)).subtract(fr.eye);
        int n = 14;
        float[][] px = new float[n + 1][n + 1], py = new float[n + 1][n + 1], pz = new float[n + 1][n + 1], gl = new float[n + 1][n + 1];
        float[][] uu = new float[n + 1][n + 1], vv = new float[n + 1][n + 1];
        for (int j = 0; j <= n; j++) {
            float el = -maxA + 2 * maxA * j / n;
            for (int i = 0; i <= n; i++) {
                float az = -maxA + 2 * maxA * i / n;
                Vec3 d = f.scale(Math.cos(el) * Math.cos(az)).add(right.scale(Math.cos(el) * Math.sin(az))).add(up.scale(Math.sin(el)));
                px[j][i] = (float) (base.x + d.x * R);
                py[j][i] = (float) (base.y + d.y * R);
                pz[j][i] = (float) (base.z + d.z * R);
                float lx = (float) (Math.sin(az) / Math.sin(maxA)), ly = (float) (Math.sin(el) / Math.sin(maxA));
                uu[j][i] = 0.5F + 0.5F * lx;
                vv[j][i] = 0.5F - 0.5F * ly;
                float sheen = (float) Math.exp(-Math.pow(((lx + ly) * 0.7F - sweep) / 0.18F, 2)) * 0.8F;
                float rip = ripple(t, w.ripples, (float) d.x, (float) d.y, (float) d.z);
                gl[j][i] = (0.55F + sheen + rip * 1.5F + flash) * (fp ? FP_GLOW : 1);
            }
        }
        PoseStack.Pose p = fr.pose.last();
        Matrix4f m = p.pose();
        VertexConsumer va = fr.buffers.getBuffer(RenderType.entityTranslucentEmissive(MIRROR_A));
        VertexConsumer vg = fr.buffers.getBuffer(RenderType.eyes(MIRROR_G));
        float al = 0.85F * a * dim;
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int[][] q = {{j, i}, {j, i + 1}, {j + 1, i + 1}, {j + 1, i}};
                for (int side = 0; side < 2; side++) {
                    for (int s = 0; s < 4; s++) {
                        int[] v = q[side == 0 ? s : 3 - s];
                        vertex(va, p, m, px[v[0]][v[1]], py[v[0]][v[1]], pz[v[0]][v[1]], uu[v[0]][v[1]], vv[v[0]][v[1]], cr * SHADE, cg * SHADE, cb * SHADE, al);
                    }
                    for (int s = 0; s < 4; s++) {
                        int[] v = q[side == 0 ? s : 3 - s];
                        float gg = gl[v[0]][v[1]] * a;
                        vertex(vg, p, m, px[v[0]][v[1]], py[v[0]][v[1]], pz[v[0]][v[1]], uu[v[0]][v[1]], vv[v[0]][v[1]], cr * gg, cg * gg, cb * gg, 1);
                    }
                }
            }
        }
    }

    private static void maw(Frame fr, Ward w, Entity e, Vec3 c, boolean fp, float partial) {
        float t = fr.t;
        float k = grow(w, t), close = ending(w, t, BURST);
        float scale = k * (1 - close);
        if (scale <= 0.01F) return;
        float dim = fp ? FIRST_PERSON_FRONT : 1;
        float bite = decay(t - w.bite, BITE_LIFE), snap = Mth.sin((float) Math.PI * (1 - bite)) * (bite > 0 ? 1 : 0);
        float yaw = e.getViewYRot(partial);
        Vec3 f = Vec3.directionFromRotation(0F, yaw), right = new Vec3(-f.z, 0, f.x), up = new Vec3(0, 1, 0);
        if (fp) c = c.add(f.scale(FP_AHEAD)).add(0, -FP_DROP, 0);
        Vec3 o = c.add(f.scale(0.7)).subtract(fr.eye);
        float R = 0.85F * scale * (1 - 0.12F * snap) * (fp ? FP_SCALE : 1);
        float spin = t * 0.12F + (w.endMode != 0 ? close * 6 : 0) + (1 - bite) * (bite > 0 ? 1.5F : 0);
        float cr = r(w.color), cg = gr(w.color), cb = b(w.color);
        PoseStack.Pose p = fr.pose.last();
        Matrix4f m = p.pose();
        VertexConsumer va = fr.buffers.getBuffer(RenderType.entityTranslucentEmissive(MAW_A));
        VertexConsumer vg = fr.buffers.getBuffer(RenderType.eyes(MAW_G));
        float glow = (0.9F + 0.2F * Mth.sin(t * 0.3F) + bite * 1.4F + rise(w, t) * 1.2F) * (fp ? FP_GLOW : 1);
        for (int j = 0; j < DISC_RINGS; j++) {
            float r0 = (float) j / DISC_RINGS, r1 = (float) (j + 1) / DISC_RINGS;
            for (int i = 0; i < DISC_SLICES; i++) {
                float a0 = (float) (Math.PI * 2 * i / DISC_SLICES), a1 = (float) (Math.PI * 2 * (i + 1) / DISC_SLICES);
                float[][] pts = {disc(o, right, up, R, r0, a0), disc(o, right, up, R, r0, a1), disc(o, right, up, R, r1, a1), disc(o, right, up, R, r1, a0)};
                float[][] uv = {polarUv(r0, a0 + spin), polarUv(r0, a1 + spin), polarUv(r1, a1 + spin), polarUv(r1, a0 + spin)};
                for (int side = 0; side < 2; side++) {
                    for (int s = 0; s < 4; s++) {
                        int v = side == 0 ? s : 3 - s;
                        vertex(va, p, m, pts[v][0], pts[v][1], pts[v][2], uv[v][0], uv[v][1], cr * 0.3F, cg * 0.3F, cb * 0.3F, 0.9F * dim);
                    }
                    for (int s = 0; s < 4; s++) {
                        int v = side == 0 ? s : 3 - s;
                        vertex(vg, p, m, pts[v][0], pts[v][1], pts[v][2], uv[v][0], uv[v][1], cr * glow, cg * glow, cb * glow, 1);
                    }
                }
            }
        }
        // 牙: 縁から芯へ向く。残りの回数だけ光る。噛む時は内へ寄る
        VertexConsumer ta = fr.buffers.getBuffer(RenderType.entityTranslucentEmissive(TOOTH_A));
        VertexConsumer tg = fr.buffers.getBuffer(RenderType.eyes(TOOTH_G));
        int hot = MobFxClient.mix(w.color, 0xFF3060, 0.5F);
        float hr = r(hot), hg = gr(hot), hb = b(hot);
        for (int i = 0; i < TEETH; i++) {
            float ang = (float) (Math.PI * 2 * i / TEETH) + t * 0.02F;
            boolean lit = i < w.count;
            float out = 1.08F - 0.25F * snap, in = out - 0.36F;
            float[] tip = disc(o, right, up, R, in, ang), l = disc(o, right, up, R, out, ang - 0.17F), rr = disc(o, right, up, R, out, ang + 0.17F);
            float[] mid = disc(o, right, up, R, out, ang);
            float br = (lit ? 1.2F + bite : 0.15F) * (fp ? FP_GLOW : 1), aa = (lit ? 0.95F : 0.4F) * dim;
            float[][] quad = {l, rr, tip, mid};
            float[][] uv = {{0, 0}, {1, 0}, {0.5F, 1}, {0.5F, 0}};
            for (int side = 0; side < 2; side++) {
                int[] order = side == 0 ? new int[] {0, 3, 2, 2} : new int[] {2, 2, 3, 0};
                int[] order2 = side == 0 ? new int[] {3, 1, 2, 2} : new int[] {2, 2, 1, 3};
                for (int[] ord : new int[][] {order, order2}) {
                    for (int v : ord) vertex(ta, p, m, quad[v][0], quad[v][1], quad[v][2], uv[v][0], uv[v][1], hr * (lit ? 0.6F : 0.2F), hg * (lit ? 0.6F : 0.2F), hb * (lit ? 0.6F : 0.2F), aa);
                    for (int v : ord) vertex(tg, p, m, quad[v][0], quad[v][1], quad[v][2], uv[v][0], uv[v][1], hr * br, hg * br, hb * br, 1);
                }
            }
        }
    }

    private static float[] disc(Vec3 o, Vec3 right, Vec3 up, float R, float r, float a) {
        double x = Math.cos(a) * r * R, y = Math.sin(a) * r * R;
        return new float[] {(float) (o.x + right.x * x + up.x * y), (float) (o.y + right.y * x + up.y * y), (float) (o.z + right.z * x + up.z * y)};
    }

    private static float[] polarUv(float r, float a) {
        return new float[] {0.5F + 0.5F * r * Mth.cos(a), 0.5F + 0.5F * r * Mth.sin(a)};
    }

    // ---- 欠片と光の筋

    private static void shards(Frame fr, Camera cam) {
        if (SHARDS.isEmpty()) return;
        float t = fr.t, partial = t - (float) Math.floor(t);
        for (Shard s : SHARDS) {
            float life = 1 - (s.age + partial) / s.life;
            if (life <= 0) continue;
            fr.pose.pushPose();
            fr.pose.translate(s.x + s.vx * partial - fr.eye.x, s.y + s.vy * partial - fr.eye.y, s.z + s.vz * partial - fr.eye.z);
            fr.pose.mulPose(new Quaternionf().rotationAxis(s.angle + s.spin * partial, s.axis));
            PoseStack.Pose p = fr.pose.last();
            Matrix4f m = p.pose();
            float h = s.size * (0.6F + 0.4F * life);
            float cr = r(s.color), cg = gr(s.color), cb = b(s.color), glow = 1.2F * life;
            VertexConsumer va = fr.buffers.getBuffer(RenderType.entityTranslucentEmissive(s.a));
            VertexConsumer vg = fr.buffers.getBuffer(RenderType.eyes(s.g));
            if (s.tri) {
                float[][] q = {{-h, -h * 0.8F, 0}, {h, -h * 0.8F, 0}, {0, h, 0}};
                tri(va, p, m, q, cr * SHADE, cg * SHADE, cb * SHADE, 0.9F * life);
                tri(vg, p, m, q, cr * glow, cg * glow, cb * glow, 1);
            } else {
                for (int side = 0; side < 2; side++) {
                    VertexConsumer vc = side == 0 ? va : vg;
                    float rr = side == 0 ? cr * 0.7F : cr * glow, gg = side == 0 ? cg * 0.7F : cg * glow, bb = side == 0 ? cb * 0.7F : cb * glow, aa = side == 0 ? 0.9F * life : 1;
                    vertex(vc, p, m, -h, -h, 0, 0, 1, rr, gg, bb, aa);
                    vertex(vc, p, m, h, -h, 0, 1, 1, rr, gg, bb, aa);
                    vertex(vc, p, m, h, h, 0, 1, 0, rr, gg, bb, aa);
                    vertex(vc, p, m, -h, h, 0, 0, 0, rr, gg, bb, aa);
                    vertex(vc, p, m, -h, h, 0, 0, 0, rr, gg, bb, aa);
                    vertex(vc, p, m, h, h, 0, 1, 0, rr, gg, bb, aa);
                    vertex(vc, p, m, h, -h, 0, 1, 1, rr, gg, bb, aa);
                    vertex(vc, p, m, -h, -h, 0, 0, 1, rr, gg, bb, aa);
                }
            }
            fr.pose.popPose();
        }
    }

    /** 反射の光の筋: 鏡から相手へ一気に伸び、細くなって消える(カメラへ向く帯)。 */
    private static void beams(Frame fr, Camera cam) {
        if (BEAMS.isEmpty()) return;
        VertexConsumer vg = fr.buffers.getBuffer(RenderType.eyes(RAY_G));
        PoseStack.Pose p = fr.pose.last();
        Matrix4f m = p.pose();
        for (Beam bm : BEAMS) {
            float age = fr.t - bm.start;
            if (age < 0 || age > BEAM_LIFE) continue;
            float len = 5F * Mth.clamp(age / 2F, 0, 1), width = 0.4F * (1 - age / BEAM_LIFE), glow = 1.6F * (1 - age / BEAM_LIFE);
            Vec3 a = bm.from.subtract(fr.eye), b = a.add(bm.dir.scale(len));
            Vec3 side = bm.dir.cross(a.add(b).scale(0.5)).normalize().scale(width / 2);
            float cr = r(bm.color), cg = gr(bm.color), cb = b(bm.color);
            int hot = MobFxClient.mix(bm.color, 0xFFFFFF, 0.5F);
            float hr = r(hot) * glow, hg = gr(hot) * glow, hb = b(hot) * glow;
            float[][] q = {{(float) (a.x - side.x), (float) (a.y - side.y), (float) (a.z - side.z)}, {(float) (a.x + side.x), (float) (a.y + side.y), (float) (a.z + side.z)},
                    {(float) (b.x + side.x), (float) (b.y + side.y), (float) (b.z + side.z)}, {(float) (b.x - side.x), (float) (b.y - side.y), (float) (b.z - side.z)}};
            float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
            for (int s = 0; s < 4; s++) vertex(vg, p, m, q[s][0], q[s][1], q[s][2], uv[s][0], uv[s][1], hr, hg, hb, 1);
            for (int s = 3; s >= 0; s--) vertex(vg, p, m, q[s][0], q[s][1], q[s][2], uv[s][0], uv[s][1], cr * glow, cg * glow, cb * glow, 1);
        }
    }

    // ---- 頂点

    private static void quadA(VertexConsumer vc, PoseStack.Pose p, Matrix4f m, float[] x, float[] y, float[] z, float[] u, float[] v, float[] a, int k0, int k1, int k2, int k3,
                              float r, float g, float b) {
        for (int k : new int[] {k0, k1, k2, k3}) vertex(vc, p, m, x[k], y[k], z[k], u[k], v[k], r, g, b, a[k]);
    }

    private static void quadG(VertexConsumer vc, PoseStack.Pose p, Matrix4f m, float[] x, float[] y, float[] z, float[] u, float[] v, float[] gl, int k0, int k1, int k2, int k3,
                              float r, float g, float b) {
        for (int k : new int[] {k0, k1, k2, k3}) vertex(vc, p, m, x[k], y[k], z[k], u[k], v[k], r * gl[k], g * gl[k], b * gl[k], 1);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, Matrix4f m, float x, float y, float z, float u, float v, float r, float g, float b, float alpha) {
        vc.addVertex(m, x, y, z).setColor(Math.min(1, r), Math.min(1, g), Math.min(1, b), Mth.clamp(alpha, 0, 1)).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(p, 0, 1, 0);
    }

    private static float r(int c) {
        return ((c >> 16) & 255) / 255F;
    }

    private static float gr(int c) {
        return ((c >> 8) & 255) / 255F;
    }

    private static float b(int c) {
        return (c & 255) / 255F;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        WARDS.clear();
        SHARDS.clear();
        BEAMS.clear();
    }
}
