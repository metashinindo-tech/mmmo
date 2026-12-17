package com.mmmo.client.ui.hud;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModSounds;
import com.mmmo.ui.RaidIntroTimeline;
import com.mmmo.world.RaidIntroPayload;
import javax.annotation.Nullable;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * レイドのボスの登場演出(依頼者の指示 2026-11-24「動画のボスの登場演出と同じように凝って派手に」→ 2026-12-12「画面真ん中にデカデカと出して、
 * レイドの登場時の演出凝って」。選んだのは 映画の黒帯とカメラワーク・咆哮の衝撃・名前の登場を派手に・ボスごとの粒、帯はシンプルで不気味に)。
 * 時間割は ui/RaidIntroTimeline。サーバーからの合図は world/RaidIntroPayload(レイドが始まってボスが出た時に参加者へ)。
 * - カメラ(画面だけの防具立て): 上下の黒帯の中で、ボスの足元の斜め前から回り込みつつ顔へなめ上げる → 咆哮で一気に押し込む → 少しずつ寄る。
 * - 咆哮: そのボスの咆哮の音・白い閃光・カメラの揺れ(ViewportEvent)・画面の衝撃の輪・縁のにじみ(ボスの色)・足元の土煙の輪。
 * - 名前の表示(帯・名前・異名・一言)は外した(依頼者の指示 2026-12-13「帯いらないわ、演出だけでいいよ」→ 名前ごと全部)。
 * - 粒: ボスごとに画面に舞う物(火の粉・星・羽・砂・雪・泡・灰)。
 * 演出の間はこの層の他は描かない(AshEnding と同じ)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class RaidIntroHud {

    public static final ResourceLocation LAYER = Mmmo.id("raid_intro");
    /** 上下の黒帯の高さ(画面の高さの割合)。 */
    private static final float BAR = 0.12F;
    /** 咆哮の揺れ(度)。 */
    private static final float SHAKE = 2.6F;
    /** カメラの距離(ボスの幅に掛ける)と下限・上限、目の高さからの上げ。 */
    private static final double CAM_WIDTH = 0.9, CAM_MIN = 3.0, CAM_MAX = 9.0, CAM_RAISE = 0.15, HEAD_LIFT = 0.6;

    /** 画面に舞う物。 */
    private enum Motes { BLOOD, EMBERS, STARS, FEATHERS, SAND, SNOW, BUBBLES, ASH }

    /** ボスごとの色: accent = 帯の線・異名・にじみ、ghost = 名前の後ろのぶれる影、motes と mote・moteDark = 舞う物とその色。 */
    private record Theme(int accent, int ghost, Motes motes, int mote, int moteDark) {}

    private static final Theme DEFAULT_THEME = new Theme(0xFFB01818, 0xFF8A0A0A, Motes.BLOOD, 0xFFC81616, 0xFF7A0A0A);

    private static final java.util.Map<String, Theme> THEMES = java.util.Map.of(
            "crater_dragon", new Theme(0xFFFF7A1C, 0xFFC03008, Motes.EMBERS, 0xFFFFB040, 0xFFE0501A),     // 溶岩と火の粉
            "star_ram", new Theme(0xFF8AA8FF, 0xFF2840A0, Motes.STARS, 0xFFFFF0B0, 0xFF9AB0FF),           // 夜空と星
            "mask_owl", new Theme(0xFFB088E0, 0xFF50207A, Motes.FEATHERS, 0xFFB898D8, 0xFF5C3C7C),        // 暗い森の紫と羽
            "vessel_colossus", new Theme(0xFFE0B860, 0xFF7A5820, Motes.SAND, 0xFFE8D0A0, 0xFFB09060),     // 砂岩と砂
            "frost_wyvern", new Theme(0xFF9AE0FF, 0xFF2878A8, Motes.SNOW, 0xFFF2FAFF, 0xFFB8E0F0),        // 氷と雪
            "grudge_whale", new Theme(0xFF48B8B0, 0xFF0E5458, Motes.BUBBLES, 0xFFC8F8F0, 0xFF4AA8A0),     // 深い海と泡
            "sunken_ash_king", new Theme(0xFFB0A8A0, 0xFF5A1010, Motes.ASH, 0xFFB8B0A8, 0xFF605850));     // 灰

    private static Theme theme() {
        return THEMES.getOrDefault(site, DEFAULT_THEME);
    }

    private static long start = Long.MIN_VALUE;
    private static int boss = -1;
    private static String site = "";
    private static boolean roared;
    @Nullable
    private static ArmorStand cam;
    @Nullable
    private static CameraType savedType;
    private static boolean savedHide;

    /** 合図を受けた(ClientHooks)。 */
    public static void start(RaidIntroPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        restore(mc);
        start = mc.level.getGameTime();
        boss = p.boss();
        site = p.site();
        roared = false;
    }

    private static float age(Minecraft mc, float partial) {
        return mc.level == null || start == Long.MIN_VALUE ? -1F : mc.level.getGameTime() - start + partial;
    }

    private static int alpha(float a, int rgb) {
        return Math.max(5, Math.min(255, (int) (a * 255))) << 24 | (rgb & 0xFFFFFF);
    }

    /** 0〜1 の決まった乱数(i 番目・salt ごと)。 */
    private static float hash(int i, int salt) {
        int v = i * 0x9E3779B1 + salt * 0x85EBCA77;
        v ^= v >>> 15;
        v *= 0x2C1B3C6D;
        v ^= v >>> 12;
        return ((v ^ (v >>> 16)) & 0xFFFF) / 65535F;
    }

    // ---- 画面(この層だけを描く)

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        float age = age(mc, delta.getGameTimeDeltaPartialTick(false));
        if (!RaidIntroTimeline.active(age) || mc.level == null) return;
        Theme t = theme();
        int w = g.guiWidth(), h = g.guiHeight();
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        motes(g, t, w, h, age);
        // 咆哮: 縁のにじみ(ボスの色)と衝撃の輪
        float bloom = RaidIntroTimeline.after(age, RaidIntroTimeline.BLOOM_LEN);
        if (bloom > 0F) vignette(g, w, h, t.accent(), bloom);
        float ring = RaidIntroTimeline.ring(age);
        if (ring >= 0F) shockRing(g, w / 2F, h * 0.5F, ring * Math.max(w, h) * 0.75F, (1F - ring), t.accent());
        // 上下の黒帯
        int bar = Math.round(h * BAR * RaidIntroTimeline.bars(age));
        if (bar > 0) {
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
        }
        // 白い閃光(一番上)
        float flash = RaidIntroTimeline.after(age, RaidIntroTimeline.FLASH_LEN);
        if (flash > 0F) g.fill(0, 0, w, h, alpha(flash * 0.85F, 0xFFFFFF));
        g.pose().popPose();
    }

    /** 画面の縁のにじみ(縁ほど濃い)。 */
    private static void vignette(GuiGraphics g, int w, int h, int rgb, float k) {
        int steps = 10;
        for (int i = 0; i < steps; i++) {
            float m = 1F - i / (float) steps;
            int a = (int) (k * 0x60 * m * m);
            if (a <= 0) continue;
            int bw = (int) (w * 0.02F * (i + 1)), bh = (int) (h * 0.025F * (i + 1));
            int c = a << 24 | (rgb & 0xFFFFFF);
            g.fill(0, 0, w, bh, c);
            g.fill(0, h - bh, w, h, c);
            g.fill(0, bh, bw, h - bh, c);
            g.fill(w - bw, bh, w, h - bh, c);
        }
    }

    /** 衝撃の輪(画面の中心から広がる。太さは広がるほど細く、薄く)。 */
    private static void shockRing(GuiGraphics g, float cx, float cy, float r, float k, int rgb) {
        int n = 96;
        float thick = 2F + 6F * k;
        for (int i = 0; i < n; i++) {
            float ang = i / (float) n * Mth.TWO_PI;
            float x = cx + Mth.cos(ang) * r, y = cy + Mth.sin(ang) * r * 0.62F;
            int s = Math.max(1, Math.round(thick));
            g.fill((int) (x - s / 2F), (int) (y - s / 2F), (int) (x + s / 2F) + 1, (int) (y + s / 2F) + 1, alpha(k * 0.55F, i % 2 == 0 ? 0xFFFFFF : rgb));
        }
    }

    /** ボスごとの、画面に舞う物(決まった乱数で並べ、時間で動かす。黒帯の出具合で濃さを掛ける)。 */
    private static void motes(GuiGraphics g, Theme t, int w, int h, float age) {
        float k = RaidIntroTimeline.bars(age);
        if (k <= 0F) return;
        int n = 46;
        for (int i = 0; i < n; i++) {
            float rx = hash(i, 1), ry = hash(i, 2), sp = 0.4F + hash(i, 3), ph = hash(i, 4) * Mth.TWO_PI;
            int col = hash(i, 5) > 0.5F ? t.mote() : t.moteDark();
            float x, y;
            int sz = 1 + (int) (hash(i, 6) * 2.5F);
            float a = k;
            switch (t.motes()) {
                case EMBERS, BUBBLES -> {        // 下から昇る(火の粉は揺れながら、泡はゆっくり大きく)
                    y = h - ((ry * h + age * sp * (t.motes() == Motes.EMBERS ? 2.4F : 1.2F)) % (h + 20));
                    x = rx * w + Mth.sin(age * 0.12F + ph) * 6F;
                    a *= Math.min(1F, y / (h * 0.3F));
                    if (t.motes() == Motes.BUBBLES) {
                        g.fill((int) x - sz, (int) y - sz - 1, (int) x + sz, (int) y - sz, alpha(a * 0.7F, col));
                        g.fill((int) x - sz, (int) y + sz, (int) x + sz, (int) y + sz + 1, alpha(a * 0.7F, col));
                        g.fill((int) x - sz - 1, (int) y - sz, (int) x - sz, (int) y + sz, alpha(a * 0.7F, col));
                        g.fill((int) x + sz, (int) y - sz, (int) x + sz + 1, (int) y + sz, alpha(a * 0.7F, col));
                        continue;
                    }
                }
                case STARS -> {                 // 瞬く星と、ときどき斜めに落ちる流れ星
                    x = rx * w;
                    y = ry * h;
                    float tw = 0.5F + 0.5F * Mth.sin(age * 0.25F + ph);
                    a *= tw;
                    if (i % 9 == 0) {
                        float fall = ((age * 3F * sp + ry * 200F) % 260F);
                        float fx = rx * w + fall * 1.4F, fy = -20F + fall;
                        for (int j = 0; j < 10; j++)
                            g.fill((int) (fx - j * 2.8F), (int) (fy - j * 2F), (int) (fx - j * 2.8F) + 2, (int) (fy - j * 2F) + 1, alpha(k * (1F - j / 10F) * 0.8F, t.mote()));
                        continue;
                    }
                    g.fill((int) x - 1, (int) y, (int) x + 2, (int) y + 1, alpha(a, col));
                    g.fill((int) x, (int) y - 1, (int) x + 1, (int) y + 2, alpha(a, col));
                    continue;
                }
                case FEATHERS -> {              // 揺れながらゆっくり落ちる羽
                    y = (ry * h + age * sp * 0.9F) % (h + 20) - 10;
                    x = rx * w + Mth.sin(age * 0.07F + ph) * 18F;
                    int len = 3 + sz;
                    float tilt = Mth.sin(age * 0.07F + ph);
                    for (int j = 0; j < len; j++) g.fill((int) (x + tilt * j), (int) y + j, (int) (x + tilt * j) + 2, (int) y + j + 1, alpha(a * 0.85F, col));
                    continue;
                }
                case SAND -> {                  // 横へ流れる砂
                    x = (rx * w + age * sp * 3.2F) % (w + 20) - 10;
                    y = ry * h + Mth.sin(age * 0.1F + ph) * 4F;
                    g.fill((int) x, (int) y, (int) x + sz + 2, (int) y + 1, alpha(a * 0.75F, col));
                    continue;
                }
                case SNOW, ASH -> {             // 揺れながら降る雪・灰
                    y = (ry * h + age * sp * (t.motes() == Motes.SNOW ? 1.3F : 0.8F)) % (h + 20) - 10;
                    x = rx * w + Mth.sin(age * 0.09F + ph) * 10F;
                }
                default -> {                    // 血: 上から垂れて落ちる
                    y = (ry * h + age * sp * 2.6F) % (h + 20) - 10;
                    x = rx * w;
                    g.fill((int) x, (int) y - sz * 2, (int) x + 1, (int) y, alpha(a * 0.6F, col));
                }
            }
            g.fill((int) x, (int) y, (int) x + sz, (int) y + sz, alpha(a * 0.85F, col));
        }
    }

    // ---- カメラ

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (start == Long.MIN_VALUE) return;
        if (mc.level == null || mc.player == null) {
            start = Long.MIN_VALUE;
            cam = null;
            return;
        }
        float age = age(mc, 0F);
        Entity b = mc.level.getEntity(boss);
        // 咆哮: そのボスの咆哮(無ければ共通の咆哮。mob/Roars)と、足元の土煙の輪
        if (!roared && age >= RaidIntroTimeline.ROAR) {
            roared = true;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(b instanceof com.mmmo.mob.MmmoMob m ? ModSounds.roar(com.mmmo.mob.Roars.id(m)) : ModSounds.MOB_ROAR.get(), 0.9F, 1F));
            if (b != null) {
                double r = Math.max(1.5, b.getBbWidth());
                for (int i = 0; i < 48; i++) {
                    double ang = i / 48.0 * Math.PI * 2;
                    double vx = Math.cos(ang) * 0.45, vz = Math.sin(ang) * 0.45;
                    mc.level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, b.getX() + Math.cos(ang) * r, b.getY() + 0.2, b.getZ() + Math.sin(ang) * r, vx * 0.35, 0.01, vz * 0.35);
                    mc.level.addParticle(ParticleTypes.CLOUD, b.getX() + Math.cos(ang) * r, b.getY() + 0.3, b.getZ() + Math.sin(ang) * r, vx, 0.02, vz);
                }
            }
        }
        if (RaidIntroTimeline.active(age) && mc.player.isAlive()) {
            if (cam == null) {
                cam = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
                cam.setInvisible(true);
                cam.setNoGravity(true);
                savedType = mc.options.getCameraType();
                savedHide = mc.options.hideGui;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = true;
                if (b != null) place(b, age, true);
                else cam.moveTo(mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot());
                mc.setCameraEntity(cam);
            } else if (b != null) place(b, age, false);
            return;
        }
        if (cam != null) restore(mc);
        if (RaidIntroTimeline.done(age)) start = Long.MIN_VALUE;
    }

    /** 咆哮の揺れ(縦・横・傾き。強く揺れてから収まる)。 */
    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (cam == null) return;
        Minecraft mc = Minecraft.getInstance();
        float age = age(mc, (float) event.getPartialTick());
        float k = RaidIntroTimeline.after(age, RaidIntroTimeline.SHAKE_LEN);
        if (k <= 0F) return;
        float amp = SHAKE * k;
        event.setYaw(event.getYaw() + Mth.sin(age * 4.1F) * amp);
        event.setPitch(event.getPitch() + Mth.sin(age * 5.3F + 1.3F) * amp * 0.8F);
        event.setRoll(event.getRoll() + Mth.sin(age * 3.7F + 2.1F) * amp * 0.6F);
    }

    /** 演出の間は、この層の他は描かない(HUD・チャット・ボスの帯・他MODの層)。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (cam != null && !LAYER.equals(event.getName())) event.setCanceled(true);
    }

    /**
     * カメラの置き場所。顔(模型の頭。骨 "head")を狙い、模型の大きさで距離を決める。咆哮までは足元の斜め前の低い所から、回り込みつつ顔へなめ上げる
     * (見る所も足元 → 顔)。咆哮で押し込み、その後は少しずつ寄る。壁・地面の手前で止める。
     */
    private static void place(Entity b, float age, boolean first) {
        if (cam == null) return;
        Minecraft mc = Minecraft.getInstance();
        float yaw = b instanceof net.minecraft.world.entity.LivingEntity l ? l.yBodyRot : b.getYRot();
        Vec3 fwd = Vec3.directionFromRotation(0F, yaw + RaidIntroTimeline.orbit(age));
        Vec3 eye;
        double d;
        Shape sh = shape(b);
        if (sh != null) {
            Vec3 head = headPos(b, sh, yaw);
            aim = aim == null || first ? head : aim.lerp(head, FOLLOW);
            // 骨の付け根は首の付け根寄りなので、頭の大きさの半分ほど上を見る(2026-12-12。押し込んだ後に頭が上の黒帯へ切れていた)
            eye = aim.add(0, sh.headSize * sh.scale * HEAD_LIFT, 0);
            d = RaidIntroTimeline.frameDistance(sh.headSize * sh.scale, sh.height * sh.scale, sh.front * sh.scale, mc.options.fov().get()) * RaidIntroTimeline.distance(age);
        } else {
            // 模型の分からない物: 当たり判定の箱から(前の決め方)
            eye = b.getEyePosition();
            d = Mth.clamp(b.getBbWidth() * CAM_WIDTH + 2.2, CAM_MIN, CAM_MAX) * RaidIntroTimeline.distance(age);
        }
        float rise = RaidIntroTimeline.rise(age);
        Vec3 feet = b.position().add(0, 0.4, 0);
        Vec3 high = eye.add(fwd.scale(d)).add(0, CAM_RAISE * d, 0);
        Vec3 low = feet.add(fwd.scale(d)).add(0, 0.5, 0);
        Vec3 at = low.lerp(high, rise);
        Vec3 target = feet.lerp(eye, Math.min(1F, rise * 1.15F));
        // 壁・地面に埋まる時は、頭から見てその手前へ
        if (mc.level != null) {
            Vec3 from = feet.lerp(eye, 0.5);
            var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(from, at, net.minecraft.world.level.ClipContext.Block.VISUAL,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
                Vec3 dir = at.subtract(from);
                double len = dir.length();
                double keep = Math.max(0.5, hit.getLocation().distanceTo(from) - WALL_GAP);
                if (len > 1e-6) at = from.add(dir.scale(keep / len));
            }
        }
        Vec3 look = target.subtract(at);
        float cy = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90F;
        float cp = (float) (-(Mth.atan2(look.y, Math.sqrt(look.x * look.x + look.z * look.z)) * Mth.RAD_TO_DEG));
        double y = at.y - cam.getEyeHeight();
        if (first) {
            cam.moveTo(at.x, y, at.z, cy, cp);
            cam.xo = at.x;
            cam.yo = y;
            cam.zo = at.z;
            cam.yRotO = cy;
            cam.xRotO = cp;
        } else {
            cam.xo = cam.getX();
            cam.yo = cam.getY();
            cam.zo = cam.getZ();
            cam.yRotO = cam.getYRot();
            cam.xRotO = cam.getXRot();
            cam.setPos(at.x, y, at.z);
            cam.setYRot(cy);
            cam.setXRot(cp);
        }
        cam.setYHeadRot(cy);
    }


    // ---- 模型の頭(2026-11-26 の直し: 模型は当たり判定の箱よりずっと大きく、箱の目の前に置くと体の中や胸の前に入っていた)

    /** 模型の骨の名前(頭)。 */
    private static final String HEAD = "head";
    /** 狙う所を頭へ寄せる速さ(1 tick の割合。動きの揺れでカメラが震えないように)と、壁・地面から離す幅。 */
    private static final double FOLLOW = 0.35, WALL_GAP = 0.5;

    /** 頭の骨の付け根(ブロック。模型の中。動かす前の形)・頭の大きさ・付け根から頭の先までの前への長さ(模型は -z が前)・模型の高さ・模型の一番長い辺・描画の倍率(模型 × 実体)・頭の骨。 */
    private record Shape(Vec3 head, double headSize, double front, double height, double reach, double scale, software.bernie.geckolib.cache.object.GeoBone bone) {}

    @Nullable
    private static Vec3 aim;

    /** 模型の形を測る(頭の骨が無ければ null)。 */
    @Nullable
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Shape shape(Entity b) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(b) instanceof com.mmmo.client.mob.MmmoMobRenderer r)) return null;
        software.bernie.geckolib.model.GeoModel model = r.getGeoModel();
        software.bernie.geckolib.cache.object.BakedGeoModel baked = model.getBakedModel(model.getModelResource((software.bernie.geckolib.animatable.GeoAnimatable) b));
        if (baked == null) return null;
        var bone = baked.getBone(HEAD);
        if (bone.isEmpty()) return null;
        double[] all = box(baked.topLevelBones()), head = box(java.util.List.of(bone.get()));
        if (all == null) return null;
        bone.get().setTrackingMatrices(true);     // 動いている頭の位置(GeckoLib が描く時に世界の位置を残す)
        // 狙う所は頭の骨の付け根(描いた頭の位置 getWorldPosition と同じ点)
        Vec3 c = new Vec3(bone.get().getPivotX() / 16.0, bone.get().getPivotY() / 16.0, bone.get().getPivotZ() / 16.0);
        double size = head != null ? Math.max(head[3] - head[0], Math.max(head[4] - head[1], head[5] - head[2])) : 1.0;
        double scale = r.modelScale() * (b instanceof net.minecraft.world.entity.LivingEntity l ? l.getScale() : 1F) * (b instanceof com.mmmo.mob.MmmoMob mm ? mm.renderScale() : 1F);
        double front = head != null ? c.z - head[2] : 0.5;
        double reach = Math.max(all[3] - all[0], Math.max(all[4] - all[1], all[5] - all[2]));
        return new Shape(c, size, front, all[4] - all[1], reach, scale, bone.get());
    }

    /** 骨とその子の箱の頂点の範囲(最小 x・y・z、最大 x・y・z。ブロック)。箱が無ければ null。 */
    @Nullable
    private static double[] box(java.util.List<software.bernie.geckolib.cache.object.GeoBone> bones) {
        double[] m = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        java.util.ArrayDeque<software.bernie.geckolib.cache.object.GeoBone> todo = new java.util.ArrayDeque<>(bones);
        boolean any = false;
        while (!todo.isEmpty()) {
            var bn = todo.pop();
            todo.addAll(bn.getChildBones());
            for (var cube : bn.getCubes())
                for (var q : cube.quads())
                    for (var v : q.vertices()) {
                        var p = v.position();
                        m[0] = Math.min(m[0], p.x()); m[1] = Math.min(m[1], p.y()); m[2] = Math.min(m[2], p.z());
                        m[3] = Math.max(m[3], p.x()); m[4] = Math.max(m[4], p.y()); m[5] = Math.max(m[5], p.z());
                        any = true;
                    }
        }
        return any ? m : null;
    }

    /** 頭の今の位置(世界)。描かれた頭の位置が使えればそれ、無ければ模型の形と体の向きから。 */
    private static Vec3 headPos(Entity b, Shape sh, float yaw) {
        Vec3 still = b.position().add(RaidIntroTimeline.modelToWorld(sh.head, sh.scale, yaw));
        var w = sh.bone.getWorldPosition();
        Vec3 drawn = new Vec3(w.x, w.y, w.z);
        // まだ描かれていない(GeckoLib の初めの値は原点)・別の所なら使わない。動き(立ち上がる・首を上げる)で形から大きくずれるのは使う
        return drawn.distanceTo(b.position()) <= Math.max(2.0, sh.reach * sh.scale) ? drawn : still;
    }

    /** 視点・HUD を元へ戻す。 */
    private static void restore(Minecraft mc) {
        if (cam == null) return;
        if (mc.player != null) mc.setCameraEntity(mc.player);
        if (savedType != null) mc.options.setCameraType(savedType);
        mc.options.hideGui = savedHide;
        cam = null;
        savedType = null;
        aim = null;
    }

    /** 今カメラを借りているか(確認用)。 */
    public static boolean closeUpActive() {
        return cam != null;
    }
}
