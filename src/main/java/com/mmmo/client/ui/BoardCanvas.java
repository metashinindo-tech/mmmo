package com.mmmo.client.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mmmo.Mmmo;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;

/**
 * スキルボードの星図を描く筆(2026-12-23)。部品の絵(textures/gui/board/parts.png。tools/gen_board_ui.py)から、線・光・ドット絵の札と紋章を小数の座標で描く。
 * 光(add)は、部品の明るさを色に持つ絵(LIGHT)を足し算で重ねる: バニラの描き方は透明度 10% 未満を捨てるので、透明度で薄れさせると光の縁が切れて見える。
 * まとめて 1 回で描く: begin → sprite / line / circle … → end。間に g の文字や塗りを挟まない(順番が入れ替わる)。
 */
final class BoardCanvas {

    /** 滑らかな部品と枠(tools/gen_board_ui.py の parts の並び)。紋章は glyph で名前から引く。 */
    static final int GLOW = 0, LINE = 1, LINE_GLOW = 2, WAVE = 3, PLAIN = 4, RING = 5, DISC = 6, SELECT = 7,
            PASSIVE = 8, KEY_BODY = 9, KEY_LINE = 10, START = 11, UNIQUE = 12;
    /** 紋章のドット絵の 1 点を u の大きさで描く時の r = DOTS × u。 */
    static final double DOTS = 8;
    private static final int COLS = 8;
    /** 升の段の数・紋章の升・パッシブ → 紋章の升(parts.json。絵を読む時に一緒に読む)。 */
    private static int rows = 9;
    private static java.util.Map<String, Integer> cells = java.util.Map.of(), passives = java.util.Map.of();
    /** 升の半分(64)と、升の中の絵の半径(48)の比。sprite の r は絵の半径。 */
    private static final float PAD = 64F / 48F;
    /** 升の端の画素を避ける幅(升の割合。小さく描く時に隣の升がにじまない)。 */
    private static final float INSET = 1F / 128F;
    private static final ResourceLocation PARTS = Mmmo.id("textures/gui/board/parts.png"), TABLE = Mmmo.id("textures/gui/board/parts.json"), INK = Mmmo.id("board_parts_ink"), LIGHT = Mmmo.id("board_parts_light");
    private static final int MIPS = 4, ICON_SEGMENTS = 28;
    private static boolean registered;

    private final Matrix4f pose;
    private final boolean add;
    private final BufferBuilder buf;

    private BoardCanvas(Matrix4f pose, boolean add) {
        this.pose = pose;
        this.add = add;
        this.buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    /** 描き始める(add = 光として足す)。 */
    static BoardCanvas begin(GuiGraphics g, boolean add) {
        g.flush();
        if (!registered) {
            registered = true;
            Minecraft.getInstance().getTextureManager().register(INK, new Mipped(false));
            Minecraft.getInstance().getTextureManager().register(LIGHT, new Mipped(true));
        }
        return new BoardCanvas(g.pose().last().pose(), add);
    }

    /** 紋章の升(ステータス・職・ゲームチェンジャーの名前。無ければ -1)。 */
    static int glyph(String name) {
        return cells.getOrDefault("g_" + name, -1);
    }

    /** パッシブの紋章の升(効き目の種類ごと。無ければ -1)。 */
    static int passive(String id) {
        return passives.getOrDefault(id, -1);
    }

    private static void readTable(ResourceManager manager) throws IOException {
        try (java.io.Reader in = manager.getResourceOrThrow(TABLE).openAsReader()) {
            com.google.gson.JsonObject o = com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
            java.util.Map<String, Integer> c = new java.util.HashMap<>(), p = new java.util.HashMap<>();
            o.getAsJsonObject("cells").entrySet().forEach(e -> c.put(e.getKey(), e.getValue().getAsInt()));
            o.getAsJsonObject("passives").entrySet().forEach(e -> p.put(e.getKey(), c.getOrDefault(e.getValue().getAsString(), -1)));
            rows = o.get("rows").getAsInt();
            cells = c;
            passives = p;
        }
    }

    void end() {
        MeshData mesh = buf.build();
        if (mesh == null) return;
        RenderSystem.setShaderTexture(0, add ? LIGHT : INK);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        if (add) RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        else RenderSystem.defaultBlendFunc();
        BufferUploader.drawWithShader(mesh);
        RenderSystem.defaultBlendFunc();
    }

    private void v(double x, double y, float u, float w, int argb) {
        buf.addVertex(pose, (float) x, (float) y, 0F).setUv(u, w).setColor(add ? light(argb) : argb);
    }

    /** 光の色: 透明度を明るさに掛ける。 */
    private static int light(int argb) {
        int a = argb >>> 24;
        return 0xFF000000 | (argb >> 16 & 255) * a / 255 << 16 | (argb >> 8 & 255) * a / 255 << 8 | (argb & 255) * a / 255;
    }

    /** 部品を中心 (x, y)、絵の半径 r で描く。 */
    void sprite(int cell, double x, double y, double r, int argb) {
        sprite(cell, x, y, r, 0, argb);
    }

    /** 部品を回して描く(rot はラジアン)。 */
    void sprite(int cell, double x, double y, double r, double rot, int argb) {
        if (cell < 0 || (argb >>> 24) == 0 || r <= 0) return;
        float u0 = (cell % COLS + INSET) / COLS, u1 = (cell % COLS + 1 - INSET) / COLS, v0 = (cell / COLS + INSET) / rows, v1 = (cell / COLS + 1 - INSET) / rows;
        double h = r * PAD * (1 - 2 * INSET);
        if (rot == 0) {
            v(x - h, y - h, u0, v0, argb);
            v(x - h, y + h, u0, v1, argb);
            v(x + h, y + h, u1, v1, argb);
            v(x + h, y - h, u1, v0, argb);
            return;
        }
        double c = Math.cos(rot) * h, s = Math.sin(rot) * h;
        v(x - c + s, y - s - c, u0, v0, argb);
        v(x - c - s, y - s + c, u0, v1, argb);
        v(x + c - s, y + s + c, u1, v1, argb);
        v(x + c + s, y + s - c, u1, v0, argb);
    }

    /** 線(太さ w、色は端から端へ移る)。 */
    void line(int cell, double x0, double y0, double x1, double y1, double w, int c0, int c1) {
        double dx = x1 - x0, dy = y1 - y0, len = Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-3 || (c0 >>> 24) == 0 && (c1 >>> 24) == 0) return;
        double k = w * 0.5 * PAD / len, nx = dy * k, ny = -dx * k;   // 表を向く順(裏向きは描かれない)
        float u = (cell % COLS + 0.5F) / COLS, v0 = (cell / COLS + INSET) / rows, v1 = (cell / COLS + 1 - INSET) / rows;
        v(x0 + nx, y0 + ny, u, v0, c0);
        v(x0 - nx, y0 - ny, u, v1, c0);
        v(x1 - nx, y1 - ny, u, v1, c1);
        v(x1 + nx, y1 + ny, u, v0, c1);
    }

    void line(double x0, double y0, double x1, double y1, double w, int argb) {
        line(LINE, x0, y0, x1, y1, w, argb, argb);
    }

    /** 大きな円(細い線)。clip の外の所は描かない。 */
    void circle(double x, double y, double r, double w, int argb, int segments) {
        double px = x + r, py = y;
        for (int i = 1; i <= segments; i++) {
            double a = 2 * Math.PI * i / segments, qx = x + r * Math.cos(a), qy = y + r * Math.sin(a);
            line(px, py, qx, qy, w, argb);
            px = qx;
            py = qy;
        }
    }

    /** 無地の四角(上から下へ色が移る)。 */
    void rect(double x0, double y0, double x1, double y1, int top, int bottom) {
        float u = (PLAIN % COLS + 0.5F) / COLS, w = (PLAIN / COLS + 0.5F) / rows;
        v(x0, y0, u, w, top);
        v(x0, y1, u, w, bottom);
        v(x1, y1, u, w, bottom);
        v(x1, y0, u, w, top);
    }

    /** 無地の四角(左から右へ色が移る)。 */
    void rectH(double x0, double y0, double x1, double y1, int left, int right) {
        float u = (PLAIN % COLS + 0.5F) / COLS, w = (PLAIN / COLS + 0.5F) / rows;
        v(x0, y0, u, w, left);
        v(x0, y1, u, w, left);
        v(x1, y1, u, w, right);
        v(x1, y0, u, w, right);
    }

    // ---- 別の絵

    /** 黒地の絵 1 枚を光として四角に(uv は 0〜1 の外も可 = 並べて敷く)。 */
    static void image(GuiGraphics g, ResourceLocation tex, double x0, double y0, double x1, double y1, double u0, double v0, double u1, double v1, int argb) {
        int c = light(argb);
        g.flush();
        Matrix4f pose = g.pose().last().pose();
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(pose, (float) x0, (float) y0, 0F).setUv((float) u0, (float) v0).setColor(c);
        b.addVertex(pose, (float) x0, (float) y1, 0F).setUv((float) u0, (float) v1).setColor(c);
        b.addVertex(pose, (float) x1, (float) y1, 0F).setUv((float) u1, (float) v1).setColor(c);
        b.addVertex(pose, (float) x1, (float) y0, 0F).setUv((float) u1, (float) v0).setColor(c);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.defaultBlendFunc();
    }

    /** 丸く切り抜く時に使う絵の範囲。スキルの絵は 24 ドットのうち外の 2 ドットが枠なので、枠を入れない(2026-12-24)。 */
    private static final double ICON_UV = 10.0 / 24;

    /** スキルの絵を丸く切り抜いて描く(半径 r)。 */
    static void iconDisc(GuiGraphics g, ResourceLocation tex, double x, double y, double r, int argb) {
        g.flush();
        Matrix4f pose = g.pose().last().pose();
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(pose, (float) x, (float) y, 0F).setUv(0.5F, 0.5F).setColor(argb);
        for (int i = 0; i <= ICON_SEGMENTS; i++) {   // 画面は y が下向き: 表を向くように逆回り
            double a = -2 * Math.PI * i / ICON_SEGMENTS, c = Math.cos(a), s = Math.sin(a);
            b.addVertex(pose, (float) (x + r * c), (float) (y + r * s), 0F).setUv((float) (0.5 + ICON_UV * c), (float) (0.5 + ICON_UV * s)).setColor(argb);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** ドット絵 1 枚(魂石)を中心 (x, y)、半分の大きさ h で描く。 */
    static void icon(GuiGraphics g, ResourceLocation tex, double x, double y, double h, int argb) {
        g.flush();
        Matrix4f pose = g.pose().last().pose();
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(pose, (float) (x - h), (float) (y - h), 0F).setUv(0F, 0F).setColor(argb);
        b.addVertex(pose, (float) (x - h), (float) (y + h), 0F).setUv(0F, 1F).setColor(argb);
        b.addVertex(pose, (float) (x + h), (float) (y + h), 0F).setUv(1F, 1F).setColor(argb);
        b.addVertex(pose, (float) (x + h), (float) (y - h), 0F).setUv(1F, 0F).setColor(argb);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** 部品の絵を、縮めた段(ミップマップ)つきで読む(小さく描いても線がちらつかない)。 */
    private static final class Mipped extends AbstractTexture {
        private final boolean light;

        Mipped(boolean light) {
            this.light = light;
        }

        @Override
        public void load(ResourceManager manager) throws IOException {
            readTable(manager);
            NativeImage image;
            try (InputStream in = manager.getResourceOrThrow(PARTS).open()) {
                image = NativeImage.read(in);
            }
            if (light) for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {   // 透明度 → 明るさ
                int a = image.getPixelRGBA(x, y) >>> 24;
                image.setPixelRGBA(x, y, 0xFF000000 | a << 16 | a << 8 | a);
            }
            NativeImage first = image;
            if (RenderSystem.isOnRenderThreadOrInit()) upload(first);
            else RenderSystem.recordRenderCall(() -> upload(first));
        }

        private void upload(NativeImage image) {
            TextureUtil.prepareImage(getId(), MIPS, image.getWidth(), image.getHeight());
            for (int level = 0; level <= MIPS; level++) {
                image.upload(level, 0, 0, 0, 0, image.getWidth(), image.getHeight(), true, true, true, false);
                NativeImage next = level < MIPS ? half(image) : null;
                image.close();
                image = next;
            }
        }

        /** 縦横半分(墨は白一色なので透明度だけ、光は灰色なので赤だけを平均する)。 */
        private NativeImage half(NativeImage src) {
            NativeImage out = new NativeImage(src.getWidth() / 2, src.getHeight() / 2, false);
            for (int y = 0; y < out.getHeight(); y++) for (int x = 0; x < out.getWidth(); x++) {
                int sh = light ? 0 : 24, a = (src.getPixelRGBA(x * 2, y * 2) >>> sh & 255) + (src.getPixelRGBA(x * 2 + 1, y * 2) >>> sh & 255)
                        + (src.getPixelRGBA(x * 2, y * 2 + 1) >>> sh & 255) + (src.getPixelRGBA(x * 2 + 1, y * 2 + 1) >>> sh & 255);
                a = (a + 2) / 4;
                out.setPixelRGBA(x, y, light ? 0xFF000000 | a << 16 | a << 8 | a : a << 24 | 0xFFFFFF);
            }
            return out;
        }
    }
}
