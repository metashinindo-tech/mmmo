package com.mmmo.client.mob;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mmmo.Mmmo;
import com.mmmo.mob.kinds.MothSwarm;
import java.io.Reader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * 灯蛾の群れの形(依頼者の指示 2026-11-19。短剣の群れと大剣: 2026-12-08)。蛾 200 匹の骨を、形の表(assets/mmmo/swarm/moth_swarm.json。tools/gen_mobs.py が書く)の位置へ毎フレーム動かす。
 * 位置は geo の向き(x = 左、y = 上、z = 後ろ)で、休めの形(剣)からの差を骨の位置にする。
 * - 形の中の部位: 獣の脚は腰を軸に回す(合図の骨 ctl の回転 x = 歩きの振り、ctl2 の回転 x・z = 左前・右前の爪)。弓の弦と矢は ctl の位置 x だけ後ろへ引く。
 * - 短剣の群れ: 短剣 8 本の縦の輪が、ctl の回転 z の分(と、いつもゆっくり)回る。ctl の位置 z の分だけ短剣が前へ飛び出す(1 本ずつ DAGGER_STAGGER 遅れて、真ん中へ寄りながら)。
 * - 組み直し(MothSwarm.reformTicks): 前の形から散った球へ(SCATTER_OUT tick)、球から次の形へ。散っている間は渦を巻く。女王の骨はこの間だけ見せる。
 * - 蛾の羽(薄い板)は形の面に沿わせる(形の表の *_n = 面の向き)。獣の形は蛾を大きくして面を埋める(moth_scale)。
 * - どの蛾も少しずつ揺れ、羽ばたく(骨の大きさ x)。
 */
public class MothSwarmModel extends DefaultedEntityGeoModel<MothSwarm> {

    private static final ResourceLocation SHAPES = Mmmo.id("swarm/moth_swarm.json");
    /** 形の表の部位の番号(tools/gen_mobs.py の SWARM_TAG と同じ)。 */
    private static final int FL = 1, FR = 2, HL = 3, HR = 4, STRING = 5, ARROW = 6, DAGGER0 = 10;
    /** 短剣の輪のいつもの回り(ラジアン/秒)、飛び出しの 1 本ごとの遅れ(px)、飛び出しで真ん中へ寄る割合の上限と、寄り切る飛び出し(px)。 */
    private static final float DAGGER_IDLE_SPIN = 0.6F, DAGGER_STAGGER = 5F, DAGGER_CONVERGE = 0.6F, DAGGER_CONVERGE_AT = 50F;
    /** 揺れの大きさ(px)、羽ばたきの速さ、散った球の渦の速さ(回転/秒)。 */
    private static final float FLUTTER = 0.7F, FLAP = 14F, SWIRL = 0.35F;

    private record Shapes(float[][] sword, float[][] beast, float[][] bow, float[][] daggers, float[][] scatter, int[] beastTags, int[] bowTags, int[] daggerTags,
                          float[] daggerRing, float[][] hips, float stringHalf, float[][][] normals, float[] mothScale) {
        float[][] of(MothSwarm.Form f) {
            return switch (f) {
                case SWORD -> sword;
                case BEAST -> beast;
                case BOW -> bow;
                case DAGGERS -> daggers;
            };
        }

        /** 面の向き(0..3 = 形、4 = 散った球)。 */
        float[][] normals(int f) {
            return normals[f];
        }
    }

    /** 散った球の番号(normals・mothScale の添字)。 */
    private static final int SCATTER = 4;
    /** 休めの形(剣)の骨の回転が、この式の回転と同じ向きか(+1)逆か(-1)。geo の回転の符号の取り決めを、最初の蛾で確かめる。 */
    private static float sign = 0F;

    private static Shapes shapes;
    private static final String[] NAMES = new String[1000];
    private static boolean failed;

    public MothSwarmModel() {
        super(Mmmo.id(MothSwarm.ID), false);
    }

    private static float[][] points(JsonArray a) {
        float[][] out = new float[a.size()][3];
        for (int i = 0; i < a.size(); i++) {
            JsonArray p = a.get(i).getAsJsonArray();
            for (int k = 0; k < 3; k++) out[i][k] = p.get(k).getAsFloat();
        }
        return out;
    }

    private static int[] ints(JsonArray a) {
        int[] out = new int[a.size()];
        for (int i = 0; i < a.size(); i++) out[i] = a.get(i).getAsInt();
        return out;
    }

    private static Shapes shapes() {
        if (shapes != null || failed) return shapes;
        try {
            var res = Minecraft.getInstance().getResourceManager().getResource(SHAPES);
            if (res.isEmpty()) {
                failed = true;
                return null;
            }
            try (Reader r = res.get().openAsReader()) {
                JsonObject o = GsonHelper.parse(r);
                JsonObject h = o.getAsJsonObject("hips");
                float[][] hips = new float[5][];
                hips[FL] = points(wrap(h.getAsJsonArray("fl")))[0];
                hips[FR] = points(wrap(h.getAsJsonArray("fr")))[0];
                hips[HL] = points(wrap(h.getAsJsonArray("hl")))[0];
                hips[HR] = points(wrap(h.getAsJsonArray("hr")))[0];
                float[][][] normals = {points(o.getAsJsonArray("sword_n")), points(o.getAsJsonArray("beast_n")), points(o.getAsJsonArray("bow_n")),
                        points(o.getAsJsonArray("daggers_n")), points(o.getAsJsonArray("scatter_n"))};
                JsonObject ms = o.getAsJsonObject("moth_scale");
                float[] mothScale = {ms.get("sword").getAsFloat(), ms.get("beast").getAsFloat(), ms.get("bow").getAsFloat(), ms.get("daggers").getAsFloat(),
                        ms.get("scatter").getAsFloat()};
                shapes = new Shapes(points(o.getAsJsonArray("sword")), points(o.getAsJsonArray("beast")), points(o.getAsJsonArray("bow")),
                        points(o.getAsJsonArray("daggers")), points(o.getAsJsonArray("scatter")), ints(o.getAsJsonArray("tags")), ints(o.getAsJsonArray("tags_bow")),
                        ints(o.getAsJsonArray("tags_dagger")), points(wrap(o.getAsJsonArray("dagger_ring")))[0], hips, o.get("string_half").getAsFloat(), normals, mothScale);
            }
        } catch (Exception ex) {
            Mmmo.LOGGER.warn("灯蛾の群れの形の表を読めない: {}", ex.toString());
            failed = true;
        }
        return shapes;
    }

    private static JsonArray wrap(JsonArray p) {
        JsonArray a = new JsonArray();
        a.add(p);
        return a;
    }

    /** 板の法線 n へ向ける回転(x, y。ラジアン)。tools/gen_mobs.py の swarm_orient と同じ式。 */
    static void orient(float[] n, float[] out) {
        float l = Mth.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]);
        if (l < 1e-5F) l = 1F;
        out[0] = (float) Math.acos(Mth.clamp(n[1] / l, -1F, 1F));
        out[1] = (float) Math.atan2(-n[0] / l, n[2] / l);
    }

    private static float ease(float k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** 形 f の i 番目の蛾の位置(獣の脚の振り・弓の弦の引き・短剣の輪の回りと飛び出しを入れる)。out に書く。 */
    private static void place(Shapes s, MothSwarm.Form f, int i, float gait, float clawL, float clawR, float draw, float spin, float launch, float[] out) {
        float[] p = s.of(f)[i];
        out[0] = p[0];
        out[1] = p[1];
        out[2] = p[2];
        if (f == MothSwarm.Form.BEAST) {
            int tag = s.beastTags()[i];
            float a = switch (tag) {
                case FL -> gait + clawL;
                case FR -> -gait + clawR;
                case HL -> -gait;
                case HR -> gait;
                default -> 0F;
            };
            if (a != 0F) {
                float[] h = s.hips()[tag];
                float dy = p[1] - h[1], dz = p[2] - h[2], c = Mth.cos(a), sn = Mth.sin(a);
                out[1] = h[1] + dy * c - dz * sn;
                out[2] = h[2] + dy * sn + dz * c;
            }
        } else if (f == MothSwarm.Form.BOW) {
            int tag = s.bowTags()[i];
            if (tag == STRING) out[2] += draw * Math.max(0F, 1F - Math.abs(p[1]) / s.stringHalf());
            else if (tag == ARROW) out[2] += draw;
        } else if (f == MothSwarm.Form.DAGGERS) {
            int j = s.daggerTags()[i] - DAGGER0;
            float[] rc = s.daggerRing();
            float dx = p[0] - rc[0], dy = p[1] - rc[1], c = Mth.cos(spin), sn = Mth.sin(spin);
            float l = Math.max(0F, launch - j * DAGGER_STAGGER), k = 1F - DAGGER_CONVERGE * Math.min(1F, l / DAGGER_CONVERGE_AT);
            out[0] = rc[0] + (dx * c - dy * sn) * k;
            out[1] = rc[1] + (dx * sn + dy * c) * k;
            out[2] = p[2] - l;
        }
    }

    /** 短剣の群れの面の向きを、輪の回りの分だけ回す。 */
    private static float[] spun(float[] n, float spin, float[] out) {
        float c = Mth.cos(spin), sn = Mth.sin(spin);
        out[0] = n[0] * c - n[1] * sn;
        out[1] = n[0] * sn + n[1] * c;
        out[2] = n[2];
        return out;
    }

    @Override
    public void setCustomAnimations(MothSwarm swarm, long instanceId, AnimationState<MothSwarm> state) {
        super.setCustomAnimations(swarm, instanceId, state);
        Shapes s = shapes();
        if (s == null) return;
        var proc = getAnimationProcessor();
        float pt = state.getPartialTick();
        float t = (swarm.tickCount + pt) / 20F;
        GeoBone ctl = proc.getBone("ctl"), ctl2 = proc.getBone("ctl2");
        float gait = ctl == null ? 0F : ctl.getRotX();
        float draw = ctl == null ? 0F : Math.abs(ctl.getPosX());
        float clawL = ctl2 == null ? 0F : Math.abs(ctl2.getRotX()), clawR = ctl2 == null ? 0F : Math.abs(ctl2.getRotZ());
        float idleSpin = t * DAGGER_IDLE_SPIN, spin = idleSpin + (ctl == null ? 0F : ctl.getRotZ()), launch = ctl == null ? 0F : Math.abs(ctl.getPosZ());
        int rt = swarm.reformTicks();
        boolean reform = rt >= 0 && rt < MothSwarm.REFORM_TICKS;
        float rk = reform ? rt + pt : 0F;
        MothSwarm.Form form = swarm.form(), prev = swarm.prevForm();
        float swirl = t * SWIRL * Mth.TWO_PI, cs = Mth.cos(swirl), sn = Mth.sin(swirl);
        float[] a = new float[3], b = new float[3], rot = new float[2], nb = new float[3];
        if (sign == 0F) {
            // 休めの骨の回転と、剣の面の向きの式を比べて符号を決める(一番傾いた蛾で)
            int best = 0;
            for (int i = 0; i < s.sword().length; i++) if (Math.abs(s.normals(0)[i][1]) < Math.abs(s.normals(0)[best][1])) best = i;
            GeoBone probe = proc.getBone(String.format("moth_%03d", best));
            if (probe != null) {
                orient(s.normals(0)[best], rot);
                sign = Math.abs(probe.getInitialSnapshot().getRotX() - rot[0]) < Math.abs(probe.getInitialSnapshot().getRotX() + rot[0]) ? 1F : -1F;
            }
        }
        int fi = form.ordinal(), pi = prev.ordinal();
        int seed = swarm.getId() * 31;
        for (int i = 0; i < s.sword().length; i++) {
            if (NAMES[i] == null) NAMES[i] = String.format("moth_%03d", i);
            GeoBone bone = proc.getBone(NAMES[i]);
            if (bone == null) continue;
            place(s, form, i, gait, clawL, clawR, draw, spin, launch, a);
            float[] nrm = form == MothSwarm.Form.DAGGERS ? spun(s.normals(fi)[i], spin, nb) : s.normals(fi)[i];
            float size = s.mothScale()[fi];
            if (reform) {
                float[] sc = s.scatter()[i];
                // 散った球は渦を巻く
                float sx = sc[0] * cs - sc[2] * sn, sz = sc[0] * sn + sc[2] * cs, sy = sc[1];
                if (rk < MothSwarm.SCATTER_OUT) {
                    place(s, prev, i, 0F, 0F, 0F, 0F, idleSpin, 0F, b);
                    float k = ease(rk / MothSwarm.SCATTER_OUT);
                    a[0] = Mth.lerp(k, b[0], sx);
                    a[1] = Mth.lerp(k, b[1], sy);
                    a[2] = Mth.lerp(k, b[2], sz);
                    nrm = k < 0.5F ? (prev == MothSwarm.Form.DAGGERS ? spun(s.normals(pi)[i], idleSpin, nb) : s.normals(pi)[i]) : s.normals(SCATTER)[i];
                    size = Mth.lerp(k, s.mothScale()[pi], s.mothScale()[SCATTER]);
                } else {
                    // 一匹ずつ少し遅れて集まる(縁から順に)
                    float k = ease((rk - MothSwarm.SCATTER_OUT - (i % 10) * 1.2F) / (MothSwarm.REFORM_TICKS - MothSwarm.SCATTER_OUT - 12F));
                    a[0] = Mth.lerp(k, sx, a[0]);
                    a[1] = Mth.lerp(k, sy, a[1]);
                    a[2] = Mth.lerp(k, sz, a[2]);
                    if (k < 0.5F) nrm = s.normals(SCATTER)[i];
                    size = Mth.lerp(k, s.mothScale()[SCATTER], size);
                }
            }
            float ph = (seed + i * 7) % 97;
            float[] rest = s.sword()[i];
            bone.setPosX(a[0] - rest[0] + FLUTTER * Mth.sin(t * 3.1F + ph));
            bone.setPosY(a[1] - rest[1] + FLUTTER * Mth.sin(t * 2.3F + ph * 1.7F));
            bone.setPosZ(a[2] - rest[2] + FLUTTER * Mth.sin(t * 2.7F + ph * 0.6F));
            orient(nrm, rot);
            bone.setRotX(sign * rot[0] + 0.12F * Mth.sin(t * 1.9F + ph));
            bone.setRotY(sign * rot[1]);
            bone.setRotZ(0F);
            bone.setScaleX(size * (0.35F + 0.65F * Math.abs(Mth.sin(t * FLAP + ph))));
            bone.setScaleY(size);
            bone.setScaleZ(size);
        }
        GeoBone queen = proc.getBone("queen");
        if (queen != null) {
            queen.setHidden(!reform);
            if (reform) {
                queen.setPosX(1.5F * Mth.sin(t * 4.1F));
                queen.setPosY(1.2F * Mth.sin(t * 3.3F));
                queen.setPosZ(1.5F * Mth.cos(t * 3.7F));
                float f = 0.55F + 0.45F * Math.abs(Mth.sin(t * 9F));
                queen.setScaleX(f);
            }
        }
    }
}
