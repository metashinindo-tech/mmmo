package com.mmmo.client.fx.book;

import com.mmmo.Mmmo;
import com.mmmo.client.fx.Blaze;
import com.mmmo.client.fx.MobFxClient;
import com.mmmo.client.fx.PixelParticle;
import com.mmmo.skill.SkillEffects;
import com.mmmo.skill.fx.BookFx;
import com.mmmo.skill.fx.SkillFx;
import com.mmmo.skill.fx.SkillFxPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 見本帳のエフェクトの置き場(依頼者の決定 2026-12-23)。出した物を持ち、毎 tick 進め、毎コマ BookArts に描かせる。
 * どこに出すか: 近接と範囲の技は、当たりの瞬間に前の一番近い敵の前の面(contact)。弾・呪文・罠・爆発は、サーバーの合図の場所(signal)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class BookShows {

    /** 同時に持つ数の上限(古い物から捨てる)、描く距離、同じ人が 1 tick に出せる合図の数。 */
    public static final int MAX = 48, PER_TICK = 6;
    public static final double VIEW = 72;
    /** 敵が居ない時に当たりの場所とみなす、前への距離。 */
    public static final double AIR_REACH = 2.3;
    /** 本人視点の縮め方: 画面を覆う案(押し壁・衝撃くさび・竜落とし)と、その他。 */
    public static final float FIRST_BIG = 0.6F, FIRST = 0.85F;
    /** 本人視点で、球と柱の倍率の上限(使った人からの距離 1 ブロックあたり)。 */
    public static final float NEAR_BALL = 0.42F;
    /** 当たりの光が周りの石や土を照らす明るさ(ブロックの明かりの段)と、消えるまでの tick。 */
    private static final int GLOW = 13, GLOW_TICKS = 12;

    private static final List<Show> SHOWS = new ArrayList<>();
    private static final Pen PEN = new Pen();
    /** 見本帳のエフェクトが当たりを受け持っている人(実体の ID → この時刻まで)。前からの当たりの演出を控えめにする。 */
    private static final Map<Integer, Long> COVER = new HashMap<>();
    private static final Map<Integer, long[]> COUNT = new HashMap<>();
    private static int seeds;

    private BookShows() {}

    /** 1 つの演出。長さの値はすべてエフェクトの座標(k で割った物)。 */
    public static final class Show {
        final BookFx.Art art;
        double x, y, z;
        float yaw, k = 1, age;
        int life, pal, pale, mid, deep, seed;
        int[] cols;
        boolean own;
        public boolean crit;
        /** 連撃の途中の当たりの番号(-1 = 締めの本体)、縫い跡の傷が弾けるまでの tick。 */
        public int mini = -1;
        public float hold;
        /** 使った人までの距離、届く長さか半径、地面の技の始まり、光線の太さ。 */
        public float dist = 2, len = 3, start, wide = 1;
        /** もう 1 つの場所(影の出どころ、光線の根元)。 */
        @Nullable
        Vector3f from;

        Show(BookFx.Art art) {
            this.art = art;
        }

        public Show crit(boolean on) {
            crit = on;
            return this;
        }

        public Show len(double world) {
            len = (float) world / k;
            return this;
        }

        public Show scale(float m) {
            dist /= m;
            len /= m;
            k *= m;
            return this;
        }

        /** 世界の場所をエフェクトの座標へ。 */
        Vector3f local(Vec3 p) {
            double dx = p.x - x, dy = p.y - y, dz = p.z - z, a = Math.toRadians(yaw), fx = -Math.sin(a), fz = Math.cos(a);
            return new Vector3f((float) ((dx * fx + dz * fz) / k), (float) (dy / k), (float) ((-dx * fz + dz * fx) / k));
        }

        public Show from(@Nullable Vec3 p) {
            from = p == null ? null : local(p);
            return this;
        }
    }

    /** 当たる所: 場所(足元)、向き、使った人までの距離、大きさ。 */
    public record Contact(Vec3 at, float yaw, double dist, float k, boolean hit) {}

    /** 前の一番近い敵(reach ブロック以内)の前の面。居なければ前の空中。any = 向きを問わない。 */
    public static Contact contact(ClientLevel level, @Nullable Entity who, Vec3 body, float yaw, double reach, boolean any) {
        Vec3 look = Vec3.directionFromRotation(0, yaw);
        LivingEntity best = null;
        double near = Double.MAX_VALUE;
        if (who instanceof LivingEntity caster) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(body, body).inflate(reach + 2, 3, reach + 2), v -> SkillEffects.canHit(caster, v) && v instanceof net.minecraft.world.entity.Mob)) {
            Vec3 d = new Vec3(e.getX() - body.x, 0, e.getZ() - body.z);
            double l = d.length() - e.getBbWidth() / 2;
            if (l > reach || l >= near || !any && d.length() > 0.8 && d.normalize().dot(look) < 0.35) continue;
            near = l;
            best = e;
        }
        if (best == null) {
            double r = Math.min(AIR_REACH, Math.max(1.2, reach));
            return new Contact(ground(level, body.add(look.scale(r))), yaw, r, 1, false);
        }
        Vec3 d = new Vec3(best.getX() - body.x, 0, best.getZ() - body.z);
        double l = d.length();
        Vec3 dir = l > 0.05 ? d.scale(1 / l) : look;
        float k = scaleOf(best);
        double back = best.getBbWidth() / 2 - 0.25 * k;
        return new Contact(best.position().subtract(dir.scale(back)), (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)), Math.max(0.8, l - back), k, true);
    }

    // ---- 本当に当たった敵の所に出す(2026-12-23。前は当たる前の見込みの場所に出し、押された敵や当たっていない敵からずれた)

    /** 当たりの知らせを待つ長さ(tick)。過ぎたら外れ = 前の空中に出す。 */
    public static final int WAIT = 3;

    private record Blow(int target, long time) {}

    private record Pending(int who, Vec3 from, double reach, long since, java.util.function.Consumer<Contact> then) {}

    private static final Map<Integer, List<Blow>> BLOWS = new HashMap<>();
    private static final List<Pending> PENDING = new ArrayList<>();

    /** サーバーから: attacker の攻撃が target に当たった。 */
    public static void blow(int attacker, int target) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && attacker >= 0) BLOWS.computeIfAbsent(attacker, i -> new ArrayList<>()).add(new Blow(target, level.getGameTime()));
    }

    /** who の当たりが届いたら、その敵の所(一番近い敵)で then を呼ぶ。from = 踏み込みの始まり。 */
    public static void onBlow(int who, Vec3 from, double reach, java.util.function.Consumer<Contact> then) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) PENDING.add(new Pending(who, from, reach, level.getGameTime(), then));
    }

    private static void settle(ClientLevel level) {
        long now = level.getGameTime();
        for (Pending p : List.copyOf(PENDING)) {
            Entity who = level.getEntity(p.who);
            List<Blow> l = BLOWS.get(p.who);
            Entity best = null;
            if (who != null && l != null) for (Blow b : l) {
                Entity e = b.time < p.since - 1 ? null : level.getEntity(b.target);
                if (e != null && e != who && (best == null || e.distanceToSqr(who) < best.distanceToSqr(who))) best = e;
            }
            if (best == null && now - p.since < WAIT) continue;
            PENDING.remove(p);
            if (who == null) continue;
            if (best != null) l.clear();   // 連撃の次の当たりと混ざらないように使い切る
            p.then.accept(best != null ? onto(who, p.from, best) : air(level, who.position(), who.getYRot(), p.reach));
        }
        BLOWS.values().removeIf(l -> l.isEmpty() || l.getLast().time < now - WAIT);
    }

    private static Contact air(ClientLevel level, Vec3 body, float yaw, double reach) {
        double r = Math.min(AIR_REACH, Math.max(1.2, reach));
        return new Contact(ground(level, body.add(Vec3.directionFromRotation(0, yaw).scale(r))), yaw, r, 1, false);
    }

    /** 敵 e の、使った人を向いた面(通り抜けて後ろにした敵は、来た側の面)。 */
    private static Contact onto(Entity who, Vec3 from, Entity e) {
        Vec3 body = who.position();
        boolean past = SkillEffects.passed(from, body, e.position(), e.getBbWidth());
        Vec3 d = past ? new Vec3(body.x - from.x, 0, body.z - from.z) : new Vec3(e.getX() - body.x, 0, e.getZ() - body.z);
        double l = d.length();
        Vec3 dir = l > 0.05 ? d.scale(1 / l) : Vec3.directionFromRotation(0, who.getYRot());
        float k = scaleOf(e);
        double back = e.getBbWidth() / 2 - 0.25 * k, dist = past ? Mth.clamp((e.getX() - from.x) * dir.x + (e.getZ() - from.z) * dir.z - back, 0.8, AIR_REACH) : Math.max(0.8, l - back);
        return new Contact(e.position().subtract(dir.scale(back)), (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)), dist, k, true);
    }

    /** 相手の大きさに合わせた倍率(人の大きさ = 1)。 */
    public static float scaleOf(Entity e) {
        return BookFx.scaleOf(e);
    }

    /** pos から下へ 4 ブロックまでの地面の上(無ければ pos のまま)。 */
    static Vec3 ground(ClientLevel level, Vec3 pos) {
        BlockPos.MutableBlockPos b = BlockPos.containing(pos.x, pos.y + 0.5, pos.z).mutable();
        for (int i = 0; i < 5; i++, b.move(0, -1, 0)) if (level.getBlockState(b).isFaceSturdy(level, b, Direction.UP)) return new Vec3(pos.x, b.getY() + 1.0, pos.z);
        return pos;
    }

    /** 出す。age0 = 始まりの時刻(当たりが 0。振りから見せる案は負)、own = 自分の技か。返した物の値は、その場で変えてよい。 */
    public static Show add(BookFx.Art art, Contact c, int color, float age0, boolean own) {
        return add(art, c, color, age0, own, own);
    }

    /** eyes = 本人視点なら縮める(使った人が自分の時だけ)。 */
    private static Show add(BookFx.Art art, Contact c, int color, float age0, boolean own, boolean eyes) {
        Minecraft mc = Minecraft.getInstance();
        Show s = new Show(art);
        s.k = c.k;
        s.yaw = c.yaw;
        s.dist = (float) c.dist / c.k;
        s.x = c.at.x;
        s.y = c.at.y;
        s.z = c.at.z;
        s.pal = PixelParticle.paletteOf(color);
        s.mid = strong(color & 0xFFFFFF);
        s.pale = MobFxClient.mix(s.mid, 0xFFFFFF, 0.55F);
        s.deep = MobFxClient.mix(s.mid, 0x000000, 0.4F);
        s.cols = new int[]{0xFFFFFF, s.pale, s.mid};
        s.seed = seeds++ % 64;
        s.age = age0;
        s.life = BookArts.life(art);
        s.own = own;
        if (eyes && mc.options.getCameraType().isFirstPerson() && art != BookFx.Art.BEAM && art != BookFx.Art.LAP_CUT && art != BookFx.Art.GROUND_WAVE && art != BookFx.Art.GROUND_POP && art != BookFx.Art.ARROW_RAIN) {
            if (art == BookFx.Art.VOXEL_BALL || art == BookFx.Art.PILLAR) {   // 近くの大きな球と柱で画面が埋まらないように
                float near = Math.min(1, NEAR_BALL * (float) c.dist / c.k);
                if (art == BookFx.Art.VOXEL_BALL) s.y += (1 - near) * 1.1 * s.k;
                s.scale(near);
            }
            boolean big = art == BookFx.Art.PRESS_WALL || art == BookFx.Art.WEDGE_BURST || art == BookFx.Art.DIVE;
            float f = big ? FIRST_BIG : FIRST;
            if (art != BookFx.Art.DIVE && art != BookFx.Art.PILLAR && art != BookFx.Art.RUNNER) s.y += (1 - f) * 1.1 * s.k;
            s.scale(f);
        }
        if (SHOWS.size() >= MAX) SHOWS.remove(0);
        SHOWS.add(s);
        return s;
    }

    /** 縁に使える濃さの色(純関数)。白に近い色のスキルでも、白い芯と見分けが付くようにする。灰は青みの灰へ。 */
    static int strong(int rgb) {
        float r = (rgb >> 16 & 255) / 255F, g = (rgb >> 8 & 255) / 255F, b = (rgb & 255) / 255F, v = Math.max(r, Math.max(g, b)), low = Math.min(r, Math.min(g, b)), s = v <= 0 ? 0 : (v - low) / v;
        if (s < 0.06F) return 0x6F93B8;
        float s2 = Math.max(s, Math.min(0.6F, s * 2.6F)), v2 = Math.min(v, 0.95F - 0.2F * (s2 - s) / 0.6F), k = (v - low) <= 0 ? 0 : s2 * v2 / (v - low);
        int out = 0;
        for (float c : new float[]{r, g, b}) out = out << 8 | Math.round(255 * Mth.clamp(v2 - (v - c) * k, 0, 1));
        return out;
    }

    /** 当たりだけの演出の印(Show.mini。この番号 + 段階、刃なら + 10)と、同時に出す数。 */
    static final int IMPACT = 90;
    private static final int IMPACTS = 14;

    /** 見本帳の技のほかの当たり: at に焼けて散る星と火花。grade = 0 軽い・1 重い・2 必殺。 */
    public static void impact(Vec3 at, @Nullable Entity attacker, int grade, boolean blade, int color, boolean own) {
        if (SHOWS.stream().filter(s -> s.mini >= IMPACT).count() >= IMPACTS) return;
        Vec3 d = attacker == null ? new Vec3(0, 0, 1) : new Vec3(at.x - attacker.getX(), 0, at.z - attacker.getZ());
        float yaw = d.lengthSqr() < 1.0E-4 ? 0 : (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        Vec3 dir = Vec3.directionFromRotation(0, yaw);
        Show s = add(BookFx.Art.SPARK_CUT, new Contact(new Vec3(at.x + dir.x * 0.45, at.y - 1.12, at.z + dir.z * 0.45), yaw, Math.max(0.8, d.length()), 1, true), color, 0, own, false);
        s.mini = IMPACT + grade + (blade ? 10 : 0);
    }

    /** この人の当たりは見本帳のエフェクトが受け持つ(ticks の間)。 */
    public static void cover(int entity, int ticks) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && entity >= 0) COVER.merge(entity, level.getGameTime() + ticks, Math::max);
    }

    public static boolean covers(@Nullable Entity e) {
        if (e == null) return false;
        Long t = COVER.get(e.getId());
        return t != null && e.level().getGameTime() <= t;
    }

    /** サーバーの合図(angle が案の番号)。描いたら true。 */
    public static boolean signal(SkillFxPayload p) {
        BookFx.Art art = BookFx.read(p.angle());
        Minecraft mc = Minecraft.getInstance();
        if (art == null || mc.level == null) return false;
        cover(p.owner(), 3);
        long now = mc.level.getGameTime();
        long[] c = COUNT.computeIfAbsent(p.owner(), i -> new long[2]);
        if (c[0] != now) {
            c[0] = now;
            c[1] = 0;
        }
        if (++c[1] > PER_TICK) return true;
        boolean own = p.owner() < 0 || mc.player == null || p.owner() == mc.player.getId(), area = p.kind() == SkillFx.Kind.EXPLOSION;
        Vec3 at = new Vec3(p.x(), p.y(), p.z());
        Entity who = p.owner() < 0 ? null : mc.level.getEntity(p.owner());
        float size = Math.max(0.3F, p.size());
        switch (art) {
            case BEAM -> {                                            // 使った人の手元から、相手の胸を貫いて範囲の端まで
                Vec3 look = Vec3.directionFromRotation(0, p.yaw()), b = at.add(0, 1.1, 0), a = who == null ? b.subtract(look.scale(4)) : who.position().add(0, 1.3, 0).add(Vec3.directionFromRotation(0, who.getYRot()).scale(0.7));
                beam(a, b, a.distanceTo(b) + size, Mth.clamp(size / 3F, 0.8F, 2.2F), p.color(), own).crit(p.heavy());
            }
            case ARROW_RAIN -> add(art, new Contact(ground(mc.level, at), p.yaw(), 3, 1, true), p.color(), -SkillFx.SKY_LEAD, own).crit(size >= 3.5F).len(Math.max(3, size));   // 矢の雨: 当たりの少し前に届く
            case GROUND_POP -> {                                      // 罠: 踏まれた所から三方へ
                for (int i = 0; i < 3; i++) add(art, new Contact(ground(mc.level, at), i * 120F + (now * 37) % 120, 1.5, 1, true), p.color(), 0, own).len(size);
            }
            default -> {
                float k = area ? Mth.clamp(size / 1.6F, 0.8F, 3.2F) : size;
                Vec3 o = at;
                if (area) {
                    Vec3 g = ground(mc.level, at);
                    o = art == BookFx.Art.PILLAR ? g : new Vec3(at.x, Math.max(g.y - 0.3 * k, at.y - 1.12 * k), at.z);
                }
                float yaw = area && art == BookFx.Art.SHARD_ARC ? mc.level.random.nextFloat() * 360F : p.yaw();
                double dist = who == null ? 3 : Math.max(1, Math.sqrt(who.distanceToSqr(at)));
                Show s = add(art, new Contact(o, yaw, dist, k, true), p.color(), 0, own, own && p.owner() >= 0).crit(p.heavy() && !area);
                s.len(area ? size : 3);
                if (art == BookFx.Art.THOUSAND) s.scale(1 / k).len(size * 0.8);   // 範囲の大きさは、筋の大きさでなく散らばりで表す
            }
        }
        return true;
    }

    /** 光線: a から b を通って長さ length まで。 */
    public static Show beam(Vec3 a, Vec3 b, double length, float wide, int color, boolean own) {
        Vec3 d = b.subtract(a);
        float yaw = d.horizontalDistanceSqr() < 1.0E-4 ? 0 : (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        Show s = add(BookFx.Art.BEAM, new Contact(b, yaw, d.length(), 1, true), color, 0, own).len(length).from(a);
        s.wide = wide;
        return s;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            SHOWS.clear();
            COVER.clear();
            COUNT.clear();
            BLOWS.clear();
            PENDING.clear();
            return;
        }
        if (mc.isPaused()) return;
        settle(mc.level);
        SHOWS.removeIf(s -> ++s.age >= s.life + (s.mini >= 0 ? s.hold : 0));
        if (mc.level.getGameTime() % 200 == 0) {
            long now = mc.level.getGameTime();
            COVER.values().removeIf(t -> t < now);
            COUNT.values().removeIf(t -> t[0] < now);
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || SHOWS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        float pt = mc.isPaused() ? 0 : event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Show s : SHOWS) {
            double dx = s.x - eye.x, dy = s.y - eye.y, dz = s.z - eye.z;
            if (dx * dx + dy * dy + dz * dz > VIEW * VIEW) continue;
            PEN.begin(pose, buffers, dx, dy, dz, s.yaw, s.k, s.seed, lit(LevelRenderer.getLightColor(level, BlockPos.containing(s.x, s.y + 0.6, s.z)), s.age + pt), Math.max(0.15F, Blaze.sideScale(s.own)), event.getCamera().rotation());
            soil(level, s);
            PEN.eyes = s.own && mc.options.getCameraType().isFirstPerson();
            EmberArts.draw(PEN, s.age + pt, s);
            PEN.end();
        }
        buffers.endBatch();
    }

    /** 当たった瞬間は、エフェクトの光で石や土が明るく見える(夜と洞窟)。 */
    private static int lit(int packed, float age) {
        int glow = age < 0 ? 0 : Math.round(GLOW * Math.max(0, 1 - age / GLOW_TICKS));
        return net.minecraft.client.renderer.LightTexture.pack(Math.max(net.minecraft.client.renderer.LightTexture.block(packed), glow), net.minecraft.client.renderer.LightTexture.sky(packed));
    }

    /** 足元のブロック(跳ね上がる塊の絵)と、その色の粒。 */
    private static void soil(ClientLevel level, Show s) {
        BlockPos b = BlockPos.containing(s.x, s.y - 0.3, s.z);
        BlockState st = level.getBlockState(b);
        if (st.isAir() || st.getRenderShape() != RenderShape.MODEL || !st.isCollisionShapeFullBlock(level, b)) st = Blocks.DIRT.defaultBlockState();
        PEN.ground = st;
        int c = st.getMapColor(level, b).col;
        PEN.dirt[0] = c == 0 ? 0x86603F : MobFxClient.mix(c, 0, 0.22F);
        PEN.dirt[1] = st.is(Blocks.GRASS_BLOCK) ? 0x86603F : MobFxClient.mix(PEN.dirt[0], 0, 0.25F);
    }

    /** 今ある数(確認用)。 */
    public static int count() {
        return SHOWS.size();
    }

}
