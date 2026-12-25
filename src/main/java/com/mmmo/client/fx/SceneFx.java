package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.quest.SceneViewPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * 依頼の場面の印(quest/Scenes。依頼者の選択 2026-12-24)。敵の予兆(赤)と取り違えないよう、青緑と山吹だけを使う。
 * 地面の印は予兆と同じ升のドット調(TelegraphFx の描き方。シェーダーでも同じに見える)。足跡は字の形の升で、近づくほど濃い。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class SceneFx {

    /** 焚き火のある輪だけ煙を立てる(塩・鐘・灯の輪は、光の粒)。 */
    private static boolean fire(Minecraft mc, net.minecraft.core.BlockPos at) {
        for (var d : mc.level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class, new net.minecraft.world.phys.AABB(at).inflate(1.5)))
            if (d.blockRenderState() != null && d.blockRenderState().blockState().is(net.minecraft.tags.BlockTags.CAMPFIRES)) return true;
        return false;
    }

    private static final int TEAL = 0x5FD0BC, GOLD = 0xF6CB57, ROPE = 0xD9A441, PRINT = 0xF3E3B4;
    private static final double CELL = 0.25;
    /** 足跡の見える距離・1 升の大きさ・光る点の高さ・柱の高さ。 */
    private static final double PRINT_FAR = 26, PX = 0.09, FLOAT = 1.5;
    private static final int BEAM = 48, REBUILD = 40;
    /** 足跡の形(上が進む向き。# = 塗る升)。 */
    private static final Map<String, String[]> FEET = Map.of(
            "boot", new String[] {".##.", "####", "####", "####", ".##.", "....", ".##.", "####", ".##."},
            "bare", new String[] {"#.#.#", "#.#.#", ".....", ".###.", ".####", ".###.", ".##..", ".###.", ".###."},
            "paw", new String[] {".#..#.", ".#..#.", "#....#", "#.##.#", "..##..", ".####.", ".####."},
            "drag", new String[] {".##..", ".##..", ".###.", "..##.", "..##.", ".###.", ".##..", ".##..", "..#..", "..#..", "..##."});

    /** 地面の升 1 つ(色と濃さ。wave = 明るさの波の位置)。 */
    private record Cell(float x, float z, float y, int color, int alpha, float wave) {}

    private static final class View {
        SceneViewPayload p;
        final List<Cell> cells = new ArrayList<>();
        final List<float[]> prints = new ArrayList<>();
        int age;
    }

    private static final Map<String, View> VIEWS = new LinkedHashMap<>();

    private SceneFx() {}

    public static void accept(SceneViewPayload p) {
        if (p.empty()) {
            VIEWS.remove(p.quest());
            return;
        }
        View v = VIEWS.computeIfAbsent(p.quest(), k -> new View());
        boolean same = v.p != null && v.p.marks().equals(p.marks()) && v.p.trail().equals(p.trail());
        v.p = p;
        if (!same) build(v);
    }

    /** 今の場面(画面の上の棒が使う)。 */
    public static List<SceneViewPayload> views() {
        return VIEWS.values().stream().map(v -> v.p).toList();
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (VIEWS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            VIEWS.clear();
            return;
        }
        if (mc.isPaused()) return;
        for (View v : VIEWS.values()) {
            if (++v.age % REBUILD == 0) build(v);   // 読み込みの遅れた地面に合わせ直す
            for (SceneViewPayload.Mark m : v.p.marks()) {
                if (m.kind() == SceneViewPayload.TRAP && v.age % 4 == 0 && mc.player.distanceToSqr(Vec3.atCenterOf(m.at())) < 48 * 48)
                    mc.level.addAlwaysVisibleParticle(fire(mc, m.at()) ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.END_ROD, true, m.at().getX() + 0.5 + (mc.level.random.nextDouble() - 0.5) * 0.4, m.at().getY() + 0.8,
                            m.at().getZ() + 0.5 + (mc.level.random.nextDouble() - 0.5) * 0.4, 0, 0.06, 0);
            }
        }
    }

    // ---- 形を地面へ写す

    private static void build(View v) {
        v.cells.clear();
        v.prints.clear();
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        for (SceneViewPayload.Mark m : v.p.marks()) if (m.radius() > 0F && SceneViewPayload.floodColor(m.kind()) < 0) ring(level, v.cells, m);
        List<BlockPos> t = v.p.trail();
        String[] foot = FEET.getOrDefault(v.p.foot(), FEET.get("boot"));
        int step = 0;
        for (int i = 0; i + 1 < t.size(); i++) {
            // 道の角を丸める: 前後の点の平均の向き
            BlockPos a = t.get(Math.max(0, i - 1)), b = t.get(Math.min(t.size() - 1, i + 2));
            double dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ(), len = Math.hypot(dx, dz);
            if (len < 0.5) continue;
            dx /= len;
            dz /= len;
            double cx = (a.getX() + b.getX() + t.get(i).getX() * 2) / 4.0 + 0.5, cz = (a.getZ() + b.getZ() + t.get(i).getZ() * 2) / 4.0 + 0.5;
            for (int half = 0; half < 2; half++) {
                double side = (step++ % 2 == 0 ? 1 : -1) * 0.3, x = cx + dx * half - dz * side, z = cz + dz * half + dx * side;
                float y = TelegraphFx.ground(level, Mth.floor(x), Mth.floor(z), t.get(i).getY());
                for (int row = 0; row < foot.length; row++) for (int col = 0; col < foot[row].length(); col++) {
                    if (foot[row].charAt(col) != '#') continue;
                    double f = (foot.length / 2.0 - row) * PX, s = (col - foot[row].length() / 2.0 + 0.5) * PX * (side > 0 ? 1 : -1);
                    v.prints.add(new float[] {(float) (x + dx * f - dz * s), y, (float) (z + dz * f + dx * s), (float) dx, (float) dz});
                }
            }
        }
    }

    private static void ring(ClientLevel level, List<Cell> out, SceneViewPayload.Mark m) {
        double r = m.radius(), cx = m.at().getX() + 0.5, cz = m.at().getZ() + 0.5;
        boolean trap = m.kind() == SceneViewPayload.TRAP, zone = m.kind() == SceneViewPayload.ZONE;
        int color = trap ? ROPE : m.kind() == SceneViewPayload.POINT || m.kind() == SceneViewPayload.GOAL ? GOLD : TEAL;
        Map<Long, Float> heights = new java.util.HashMap<>();
        for (double x = Math.floor((cx - r) / CELL) * CELL; x < cx + r; x += CELL) for (double z = Math.floor((cz - r) / CELL) * CELL; z < cz + r; z += CELL) {
            double px = x + CELL / 2 - cx, pz = z + CELL / 2 - cz, d = Math.hypot(px, pz);
            if (d > r) continue;
            double ang = Math.atan2(pz, px) / (Math.PI * 2) + 0.5;
            int dash = (int) Math.floor(ang * Math.max(8, Math.round(r * 3)) * 2);
            boolean edge = d > r - CELL * 1.5 && (dash % 2 == 0 || trap), cross = trap && (Math.abs(px - pz) < 0.2 || Math.abs(px + pz) < 0.2);
            int alpha = edge || cross ? 225 : zone ? (d > r - 1.2 ? 40 : 0) : 46;
            if (alpha == 0) continue;
            int bx = Mth.floor(x + CELL / 2), bz = Mth.floor(z + CELL / 2);
            float y = heights.computeIfAbsent(BlockPos.asLong(bx, 0, bz), k -> TelegraphFx.ground(level, bx, bz, m.at().getY()));
            out.add(new Cell((float) x, (float) z, y, color, alpha, (float) ang));
        }
    }

    // ---- 描画

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (VIEWS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            flood(event, mc);
            beams(event, mc);
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Vec3 cam = event.getCamera().getPosition();
        float time = mc.level.getGameTime() % 24000L + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Matrix4f mat = event.getPoseStack().last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(TelegraphFx.AREA);
        for (View v : VIEWS.values()) {
            for (Cell c : v.cells) {
                // 縁の上を、明るい所がゆっくり回る(段で変える)
                float w = Mth.positiveModulo(c.wave * 2F - time / 60F, 1F);
                int a = c.alpha > 200 ? (w < 0.25F ? 255 : w < 0.5F ? 225 : 180) : c.alpha;
                quad(vc, mat, (float) (c.x - cam.x), (float) (c.y + TelegraphFx.LIFT - cam.y), (float) (c.z - cam.z), (float) CELL, c.color, a);
            }
            for (float[] q : v.prints) {
                double d = Math.sqrt((q[0] - mc.player.getX()) * (q[0] - mc.player.getX()) + (q[2] - mc.player.getZ()) * (q[2] - mc.player.getZ()));
                if (d > PRINT_FAR) continue;
                float w = Mth.positiveModulo((float) (d / 9 + time / 45F), 1F);
                int a = (int) (Mth.clamp((PRINT_FAR - d) / 10, 0, 1) * (w < 0.2F ? 255 : 190));
                print(vc, mat, q, cam, a);
            }
            for (SceneViewPayload.Mark m : v.p.marks()) if (m.kind() == SceneViewPayload.POINT) gem(vc, mat, m, cam, time, mc);
        }
        buffers.endBatch(TelegraphFx.AREA);
    }

    private static void quad(VertexConsumer vc, Matrix4f mat, float x, float y, float z, float s, int color, int a) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        vc.addVertex(mat, x, y, z).setColor(r, g, b, a);
        vc.addVertex(mat, x, y, z + s).setColor(r, g, b, a);
        vc.addVertex(mat, x + s, y, z + s).setColor(r, g, b, a);
        vc.addVertex(mat, x + s, y, z).setColor(r, g, b, a);
    }

    private static void print(VertexConsumer vc, Matrix4f mat, float[] q, Vec3 cam, int a) {
        float h = (float) PX / 2, x = (float) (q[0] - cam.x), y = (float) (q[1] + TelegraphFx.LIFT - cam.y), z = (float) (q[2] - cam.z), fx = q[3] * h, fz = q[4] * h;
        int r = PRINT >> 16 & 255, g = PRINT >> 8 & 255, b = PRINT & 255;
        vc.addVertex(mat, x - fx + fz, y, z - fz - fx).setColor(r, g, b, a);
        vc.addVertex(mat, x - fx - fz, y, z - fz + fx).setColor(r, g, b, a);
        vc.addVertex(mat, x + fx - fz, y, z + fz + fx).setColor(r, g, b, a);
        vc.addVertex(mat, x + fx + fz, y, z + fz - fx).setColor(r, g, b, a);
    }

    /** 光る点: 回る菱形。遠くても見えるように、離れるほど大きく。 */
    private static void gem(VertexConsumer vc, Matrix4f mat, SceneViewPayload.Mark m, Vec3 cam, float time, Minecraft mc) {
        double wx = m.at().getX() + 0.5, wz = m.at().getZ() + 0.5, d = Math.sqrt(mc.player.distanceToSqr(wx, m.at().getY(), wz));
        float s = (float) Mth.clamp(0.16 + d * 0.006, 0.16, 0.7), x = (float) (wx - cam.x), z = (float) (wz - cam.z), y = (float) (m.at().getY() + FLOAT + s + Math.round(Math.sin(time / 9F) * 4) / 40.0 - cam.y), turn = time / 14F;
        float[] px = new float[4], pz = new float[4];
        for (int i = 0; i < 4; i++) {
            px[i] = x + Mth.cos(turn + i * Mth.HALF_PI) * s;
            pz[i] = z + Mth.sin(turn + i * Mth.HALF_PI) * s;
        }
        int[] shade = {0xFFE9A0, GOLD, 0xD79A32, GOLD};
        for (int i = 0; i < 4; i++) for (int up = 0; up < 2; up++) {
            int c = up == 1 ? shade[i] : shade[(i + 1) % 4], r = (c >> 16 & 255) * (up == 1 ? 255 : 215) / 255, g = (c >> 8 & 255) * (up == 1 ? 255 : 205) / 255, b = (c & 255) * (up == 1 ? 255 : 190) / 255, j = (i + 1) % 4;
            float ty = y + (up == 1 ? s * 1.6F : -s * 1.6F);
            vc.addVertex(mat, px[i], y, pz[i]).setColor(r, g, b, 255);
            vc.addVertex(mat, px[j], y, pz[j]).setColor(r, g, b, 255);
            vc.addVertex(mat, x, ty, z).setColor(r, g, b, 255);
            vc.addVertex(mat, x, ty, z).setColor(r, g, b, 255);
        }
    }

    /** 満ちる水の面(洞窟の仕掛け)。バニラの水の絵を 1 ブロックごとに敷く。深さは残りの時間から(サーバーの判定と同じ式)。 */
    private static void flood(RenderLevelStageEvent event, Minecraft mc) {
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack.Pose pose = event.getPoseStack().last();
        VertexConsumer vc = null;
        for (View v : VIEWS.values()) for (SceneViewPayload.Mark m : v.p.marks()) {
            int color = SceneViewPayload.floodColor(m.kind());
            if (color < 0 || v.p.bar() != SceneViewPayload.TIME) continue;
            double deep = com.mmmo.world.cave.Tricks.depth(v.p.until(), v.p.total(), mc.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false));
            if (deep < 0.03) continue;
            if (vc == null) vc = buffers.getBuffer(net.minecraft.client.renderer.Sheets.translucentCullBlockSheet());
            net.minecraft.client.renderer.texture.TextureAtlasSprite s = mc.getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS).apply(net.minecraft.resources.ResourceLocation.withDefaultNamespace("block/water_still"));
            int argb = 0xC8000000 | color, r = Mth.ceil(m.radius());
            float y = (float) (m.at().getY() + deep - cam.y);
            boolean below = y > 0;   // 目が水の下なら、裏から見える面を描く
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            int ly = Mth.floor(m.at().getY() + deep);
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > m.radius() * m.radius()) continue;
                p.set(m.at().getX() + dx, ly, m.at().getZ() + dz);
                if (mc.level.getBlockState(p).isSolidRender(mc.level, p)) continue;
                int light = net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level, p);
                float x0 = (float) (p.getX() - cam.x), z0 = (float) (p.getZ() - cam.z);
                float[][] c = below ? new float[][] {{0, 0}, {1, 0}, {1, 1}, {0, 1}} : new float[][] {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
                for (float[] q : c) vc.addVertex(pose, x0 + q[0], y, z0 + q[1]).setColor(argb).setUv(s.getU(q[0]), s.getV(q[1])).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
            }
        }
        if (vc != null) buffers.endBatch(net.minecraft.client.renderer.Sheets.translucentCullBlockSheet());
    }

    /** 通る輪・着く所・遠い印の光の柱。 */
    private static void beams(RenderLevelStageEvent event, Minecraft mc) {
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        boolean any = false;
        for (View v : VIEWS.values()) for (SceneViewPayload.Mark m : v.p.marks()) {
            double d = Math.sqrt(mc.player.distanceToSqr(Vec3.atCenterOf(m.at())));
            if (SceneViewPayload.floodColor(m.kind()) >= 0) continue;
            boolean tall = m.kind() == SceneViewPayload.GATE || m.kind() == SceneViewPayload.GOAL;
            if (!tall && d < 24 || d < 3 || d > mc.options.getEffectiveRenderDistance() * 16 + 16) continue;
            int color = 0xFF000000 | (m.kind() == SceneViewPayload.GATE || m.kind() == SceneViewPayload.ZONE ? TEAL : GOLD);
            float r = tall ? 0.16F + (float) d * 0.002F : 0.1F + (float) d * 0.002F;
            pose.pushPose();
            pose.translate(m.at().getX() - cam.x, m.at().getY() - cam.y, m.at().getZ() - cam.z);
            BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, event.getPartialTick().getGameTimeDeltaPartialTick(false), 1F, mc.level.getGameTime(), 0, BEAM, color, r, r * 1.5F);
            pose.popPose();
            any = true;
        }
        if (any) buffers.endBatch();
    }
}
