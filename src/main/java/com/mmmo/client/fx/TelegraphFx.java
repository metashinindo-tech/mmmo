package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.TelegraphPayload;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * 攻撃の予兆の赤いエリア(クライアントだけ)。全部の敵の予兆(依頼者の指示 2026-11-24: 手本の動画のボスの予兆のようにドット調で、
 * 最初は少し薄い赤 → 発動が迫るにつれ真ん中から外へ濃い赤が埋まって伸びる → 発動と同時に真っ赤)。色と段は ui/TelegraphLook(純関数)。
 * 升(CELL)ごとに 1 色で塗る(なめらかに混ぜない)。縁はぎざぎざの明るい帯で、発動が迫るほど太く濃くなる。形は mob/fx/Area(当たりの判定と同じ形)。
 * 地面の高さは出た時に 1 回だけ調べる(升ごと。段差にも沿う)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class TelegraphFx {

    /** 升の大きさ(ブロック)。ブロックの境に揃える。広い範囲(半径 FINE_REACH より外まで)は粗い升。 */
    public static final double CELL = 0.25, CELL_WIDE = 0.5, FINE_REACH = 9.0;
    /** 縁の歯 1 本の長さ(ブロック。縁に沿って)。 */
    public static final double TOOTH_LEN = 0.75;
    /** 地面を探す高さ(範囲の高さから上・下)。 */
    public static final int SEARCH_UP = 3, SEARCH_DOWN = 5;
    /** 浮かせる高さ(塗り・縁)。 */
    public static final float LIFT = 0.04F, LINE_LIFT = 0.06F;
    /** 縁の線の半分の幅。 */
    public static final float LINE_HALF = 0.05F;
    /** 発動の真っ赤の長さ(tick)。 */
    public static final int FLASH = 6;
    /** 升の数の上限(広すぎる範囲は粗くせずに打ち切る)。 */
    public static final int MAX_CELLS = 12000;

    /** 塗りの升: 4 隅の位置と、升の真ん中の縁までの距離・埋まる順・縁の歯の位置。 */
    private record Cell(float x0, float z0, float x1, float z1, float y, float edge, float order, float tooth) {}

    /** 縁の線の 1 区間。 */
    private record Seg(float ax, float ay, float az, float bx, float by, float bz, float nx, float nz) {}

    private static final class Mark {
        final int owner, ticks;
        final Area area;
        final long born;
        final List<Cell> cells = new ArrayList<>();
        final List<Seg> segs = new ArrayList<>();
        /** 動く印(TelegraphPayload の elapsed >= 0。次の動く印で置き換わる)。 */
        boolean track;

        Mark(int owner, Area area, int ticks, long born) {
            this.owner = owner;
            this.area = area;
            this.ticks = ticks;
            this.born = born;
        }
    }

    private static final List<Mark> MARKS = new ArrayList<>();
    private static long ticks;

    private static final RenderType AREA = RenderType.create("mmmo_telegraph", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER).setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE).setLayeringState(RenderStateShard.POLYGON_OFFSET_LAYERING)
                    .createCompositeState(false));

    private TelegraphFx() {}

    public static void accept(TelegraphPayload p) {
        if (p.ticks() <= 0) {
            MARKS.removeIf(m -> m.owner == p.owner());
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        boolean track = p.elapsed() >= 0;
        if (track) MARKS.removeIf(m -> m.owner == p.owner() && m.track);
        Mark m = new Mark(p.owner(), p.area(), p.ticks(), track ? ticks - p.elapsed() : ticks);
        m.track = track;
        build(level, m);
        MARKS.add(m);
    }

    /** 今出ている予兆の数(確認用)。 */
    public static int count() {
        return MARKS.size();
    }

    // ---- 形を地面へ写す

    /** 列 (x, z) の地面の高さ(範囲の高さの近くで、上が空いている一番上の床)。無ければ範囲の高さ。 */
    private static float ground(ClientLevel level, int bx, int bz, double y) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int top = Mth.floor(y) + SEARCH_UP;
        for (int by = top; by >= Mth.floor(y) - SEARCH_DOWN; by--) {
            pos.set(bx, by, bz);
            BlockState s = level.getBlockState(pos);
            VoxelShape shape = s.getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            pos.set(bx, by + 1, bz);
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) continue;
            return by + (float) shape.max(Direction.Axis.Y);
        }
        return (float) y;
    }

    private static void build(ClientLevel level, Mark m) {
        Area a = m.area;
        Vec3 c = a.center();
        double reach = a.shape() == Area.Shape.LINE ? Math.hypot(a.a() / 2, a.b()) : a.a();
        double cell = reach <= FINE_REACH ? CELL : CELL_WIDE;
        double x0 = Math.floor((c.x - reach) / cell) * cell, x1 = Math.ceil((c.x + reach) / cell) * cell;
        double z0 = Math.floor((c.z - reach) / cell) * cell, z1 = Math.ceil((c.z + reach) / cell) * cell;
        java.util.Map<Long, Float> heights = new java.util.HashMap<>();
        for (double x = x0; x < x1 - 1.0E-6 && m.cells.size() < MAX_CELLS; x += cell) {
            for (double z = z0; z < z1 - 1.0E-6 && m.cells.size() < MAX_CELLS; z += cell) {
                double mx = x + cell / 2, mz = z + cell / 2;
                float e = (float) a.edge(mx, mz);
                if (e > 0) continue;
                int bx = Mth.floor(mx), bz = Mth.floor(mz);
                float y = heights.computeIfAbsent(BlockPos.asLong(bx, 0, bz), k -> ground(level, bx, bz, a.y()));
                m.cells.add(new Cell((float) x, (float) z, (float) (x + cell), (float) (z + cell), y, e, (float) a.order(mx, mz), tooth(a, mx, mz)));
            }
        }
        // 縁の線
        List<double[]> path = new ArrayList<>();
        switch (a.shape()) {
            case CIRCLE -> arc(path, a, a.a(), -180, 180);
            case RING -> {
                arc(path, a, a.a(), -180, 180);
                outline(level, m, path, true);
                path.clear();
                arc(path, a, a.b(), -180, 180);
            }
            case LINE -> {
                double fx = -Math.sin(Math.toRadians(a.yaw())), fz = Math.cos(Math.toRadians(a.yaw())), rx = -fz, rz = fx;
                double[][] cs = {{a.x() - rx * a.b(), a.z() - rz * a.b()}, {a.x() + fx * a.a() - rx * a.b(), a.z() + fz * a.a() - rz * a.b()},
                        {a.x() + fx * a.a() + rx * a.b(), a.z() + fz * a.a() + rz * a.b()}, {a.x() + rx * a.b(), a.z() + rz * a.b()}};
                for (int i = 0; i < 4; i++) span(path, cs[i], cs[(i + 1) % 4]);
            }
            case FAN -> {
                if (a.b() >= 180F) arc(path, a, a.a(), -180, 180);
                else {
                    double[] apex = {a.x(), a.z()};
                    List<double[]> rim = new ArrayList<>();
                    arc(rim, a, a.a(), -a.b(), a.b());
                    span(path, apex, rim.get(0));
                    path.addAll(rim);
                    span(path, rim.get(rim.size() - 1), apex);
                }
            }
        }
        outline(level, m, path, true);
    }

    /** 縁に沿った歯の位置(0〜1)。丸い形は中心から見た角度、まっすぐな形は位置から。 */
    private static float tooth(Area a, double px, double pz) {
        double len = a.shape() == Area.Shape.LINE ? (px - a.x()) + (pz - a.z()) : Math.atan2(pz - a.z(), px - a.x()) * Math.max(1.0, a.a());
        return (float) Mth.positiveModulo(len / TOOTH_LEN, 1.0);
    }

    /** 中心から半径 r の弧(向き yaw を 0 度として from〜to 度)を点に刻む。 */
    private static void arc(List<double[]> out, Area a, double r, double from, double to) {
        int n = Math.max(8, (int) Math.ceil(Math.toRadians(to - from) * r / 0.4));
        for (int i = 0; i <= n; i++) {
            double ang = Math.toRadians(a.yaw() + from + (to - from) * i / n);
            out.add(new double[] {a.x() - Math.sin(ang) * r, a.z() + Math.cos(ang) * r});
        }
    }

    private static void span(List<double[]> out, double[] p, double[] q) {
        int n = Math.max(1, (int) Math.ceil(Math.hypot(q[0] - p[0], q[1] - p[1]) / 0.4));
        for (int i = 0; i < n; i++) out.add(new double[] {p[0] + (q[0] - p[0]) * i / n, p[1] + (q[1] - p[1]) * i / n});
        out.add(q);
    }

    private static void outline(ClientLevel level, Mark m, List<double[]> path, boolean closed) {
        java.util.Map<Long, Float> heights = new java.util.HashMap<>();
        for (int i = 0; i + 1 < path.size(); i++) {
            double[] p = path.get(i), q = path.get(i + 1);
            double dx = q[0] - p[0], dz = q[1] - p[1], len = Math.hypot(dx, dz);
            if (len < 1.0E-5) continue;
            // 線の高さは、区間の真ん中の列の地面(段差では区間ごとに段になる)
            int bx = Mth.floor((p[0] + q[0]) / 2), bz = Mth.floor((p[1] + q[1]) / 2);
            float y = heights.computeIfAbsent(BlockPos.asLong(bx, 0, bz), k -> ground(level, bx, bz, m.area.y()));
            m.segs.add(new Seg((float) p[0], y, (float) p[1], (float) q[0], y, (float) q[1], (float) (-dz / len), (float) (dx / len)));
        }
    }

    // ---- 毎 tick・描画

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        ticks++;
        if (MARKS.isEmpty()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            MARKS.clear();
            return;
        }
        MARKS.removeIf(m -> ticks - m.born > m.ticks + FLASH || (ticks - m.born > 2 && level.getEntity(m.owner) == null));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || MARKS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Matrix4f mat = event.getPoseStack().last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(AREA);
        for (Mark m : MARKS) {
            float age = ticks - m.born + partial;
            float t = Mth.clamp(age / m.ticks, 0F, 1F);
            // 発動の真っ赤: 埋まり切ってから FLASH tick、段で薄れて消える
            float flash = age > m.ticks ? Mth.clamp(1F - (age - m.ticks) / FLASH, 0F, 1F) : 0F;
            if (age > m.ticks && flash <= 0F) continue;
            for (Cell c : m.cells) {
                int col = com.mmmo.ui.TelegraphLook.cell(t, c.edge, c.order, c.tooth, flash);
                if ((col >>> 24) == 0) continue;
                float y = (float) (c.y + LIFT - cam.y);
                float xa = (float) (c.x0 - cam.x), xb = (float) (c.x1 - cam.x), za = (float) (c.z0 - cam.z), zb = (float) (c.z1 - cam.z);
                float r = (col >> 16 & 0xFF) / 255F, g = (col >> 8 & 0xFF) / 255F, b = (col & 0xFF) / 255F, al = (col >>> 24) / 255F;
                vc.addVertex(mat, xa, y, za).setColor(r, g, b, al);
                vc.addVertex(mat, xa, y, zb).setColor(r, g, b, al);
                vc.addVertex(mat, xb, y, zb).setColor(r, g, b, al);
                vc.addVertex(mat, xb, y, za).setColor(r, g, b, al);
            }
            int lc = com.mmmo.ui.TelegraphLook.line(t, flash);
            float lr = (lc >> 16 & 0xFF) / 255F, lg = (lc >> 8 & 0xFF) / 255F, lb = (lc & 0xFF) / 255F, la = (lc >>> 24) / 255F;
            for (Seg s : m.segs) {
                float ox = s.nx * LINE_HALF, oz = s.nz * LINE_HALF;
                float ay = (float) (s.ay + LINE_LIFT - cam.y), by = (float) (s.by + LINE_LIFT - cam.y);
                float ax = (float) (s.ax - cam.x), az = (float) (s.az - cam.z), bx = (float) (s.bx - cam.x), bz = (float) (s.bz - cam.z);
                vc.addVertex(mat, ax - ox, ay, az - oz).setColor(lr, lg, lb, la);
                vc.addVertex(mat, ax + ox, ay, az + oz).setColor(lr, lg, lb, la);
                vc.addVertex(mat, bx + ox, by, bz + oz).setColor(lr, lg, lb, la);
                vc.addVertex(mat, bx - ox, by, bz - oz).setColor(lr, lg, lb, la);
            }
        }
        buffers.endBatch(AREA);
    }
}
