package com.mmmo.client.ui;

import com.mmmo.passive.PassiveDef;
import com.mmmo.skillboard.BoardActionPayload;
import com.mmmo.skillboard.BoardDef;
import com.mmmo.skillboard.BoardStatePayload;
import com.mmmo.ui.BoardView;
import com.mmmo.ui.UiLayout.Rect;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * スキルボードの画面(依頼者の決定 2026-12-06)。見た目は星図(依頼者の選び 2026-12-23「A で」: docs/notes/p4-skill-board-look.md)。
 * 画面いっぱいの夜空に六角の盤を星座として描く(ドラッグで動かす・ホイールで拡大)。右の硝子の札 = 選んだマスの中身と、取ったマスの合計。
 * マスの重さは 3 段(ステータス = 小さな紋章、パッシブ = 金の輪、専用強化 = 丸いスキルの絵、ゲームチェンジャー = 大きな太陽の形)。紋章は手打ちのドット絵(tools/board_glyphs.txt)。
 * 状態は明るさ(取った = 地が明るく灯って線で繋ぐ、取れる = 白い輪が脈打つ)。
 * 取ったマスから遠いステータスは霧(小さな点)。遠いマスを選ぶと、一番近い道と値段を出す。
 * ステータスは 1 回押すと取る。強化石のマスは 1 回目で選び、もう一度押すと取る(判定はサーバー: BoardActionPayload)。
 */
public class SkillBoardScreen extends MmmoScreen {

    /** 上の帯・下の帯・画面の端の余白・右の札の幅の上限と内の余白。 */
    private static final int HEAD = 44, FOOT = 20, EDGE = 12, SIDE_MAX = 160, IN = 9;
    private static final double MIN_ZOOM = 4, MAX_ZOOM = 26;
    /** 始めの拡大: 画面の高さ ÷ この数(START_MIN〜START_MAX に収める)。 */
    private static final double START_DIV = 27, START_MIN = 9.5, START_MAX = 15;
    /** 盤の半径と、輪の境(内 1〜6・中 7〜11・外 12〜16。tools/gen_skill_board.py と揃える。2026-12-07)。 */
    private static final int R = 16;
    private static final double[] RING_EDGE = {0, 6.5, 11.5, 16.5};
    /** ステータスの色(色はステータスの種類だけに使う)。 */
    private static final Map<String, Integer> STAT_COLOR = Map.of("str", 0xE0604A, "int", 0x5C82F0, "dex", 0xF0C850, "def", 0x86B07A, "agi", 0x52D0CC);
    public static final List<String> STAT_ORDER = List.of("str", "int", "dex", "def", "agi");
    /** 職の色(出発点と区画の名前)。 */
    private static final Map<String, Integer> CLASS_COLOR = Map.of("knight", 0x8FB0E0, "warrior", 0xE07A5A, "archer", 0x9CCB6A,
            "assassin", 0xB48AE6, "mage", 0x6CC8F0, "summoner", 0xE07AB8);
    private static final List<String> SECTORS = List.of("knight", "warrior", "archer", "assassin", "mage", "summoner");
    private static final int GOLD = 0xE8C987, KEYSTONE = 0xFF8A5C;
    /** 夜空の上の字の色(本文・弱い字・題・足りない・取れる)。 */
    private static final int INK = 0xFFEDEDF7, DIM = 0xFF9AA0C0, HEADLINE = 0xFFFFF5DC, BAD = 0xFFFF9480, GOOD = 0xFF9BE58A, OFF = 0xFF5C6284;
    /** 取った時の光の長さ(ミリ秒。魂石のマスは長く、大きく)、線が伸びる長さ、画面を開いた時に線が 1 マス進む間と灯る長さ。 */
    private static final long FLASH_MS = 700, FLASH_STONE_MS = 1100, GROW_MS = 260, OPEN_STEP_MS = 38, OPEN_LIT_MS = 240;
    /** 線を流れる光: 1 マス進む長さ(ミリ秒)と、次の光までの間(マス)。 */
    private static final double FLOW_MS = 210, FLOW_REST = 7;
    /** 題の字(tools/gen_board_ui.py)。 */
    private static final net.minecraft.network.chat.Style TITLE_FONT = net.minecraft.network.chat.Style.EMPTY.withFont(com.mmmo.Mmmo.id("board_title"));
    private static final net.minecraft.resources.ResourceLocation NEBULA = com.mmmo.Mmmo.id("textures/gui/board/nebula.png"), STARS = com.mmmo.Mmmo.id("textures/gui/board/stars.png");

    private static BoardStatePayload state = BoardStatePayload.EMPTY;
    private static BoardDef board = BoardDef.EMPTY;
    private static Map<String, Integer> steps = Map.of();
    private static final Map<String, Long> FLASH = new HashMap<>();
    /** 取ったマスを結ぶ線(子 → 親)と、出発点からの深さ。 */
    private static Map<String, String> tree = Map.of();
    private static Map<String, Integer> depth = Map.of();

    private double zoom, offX, offY;
    private final long openedAt = Util.getMillis();
    /** 指しているマスと、指し始めた時(少し膨らむ)。 */
    private String hovered = "";
    private long hoveredAt;
    private boolean centered, dragging, pressed;
    @Nullable
    private String selected, armed;
    @Nullable
    private String routeFor;
    private List<BoardDef.Node> route = List.of();

    public SkillBoardScreen() {
        super(Component.translatable("board.mmmo.title"), 4096, 4096);
    }

    /** サーバーから届いた(ClientHooks)。新しく取ったマスは輪を広げる。 */
    public static void set(BoardStatePayload payload) {
        Set<String> before = new HashSet<>(state.taken());
        if (!payload.nodes().equals(state.nodes()) || board == BoardDef.EMPTY) board = new BoardDef(12, payload.nodes());
        long now = Util.getMillis();
        if (!state.nodes().isEmpty()) for (String id : payload.taken()) if (!before.contains(id)) FLASH.put(id, now);
        state = payload;
        steps = BoardView.steps(board, payload.taken(), payload.openRing());
        BoardDef.Node root = board.start(payload.classId());
        tree = BoardView.tree(board, payload.taken(), root == null ? "" : root.id(), tree);
        depth = BoardView.depths(tree);
        if (Minecraft.getInstance().screen instanceof SkillBoardScreen s) s.routeFor = null;
    }

    public static BoardStatePayload state() {
        return state;
    }

    @Override
    protected void init() {
        super.init();
        panel = new Rect(0, 0, width, height);   // 枠を使わず、画面いっぱいに描く
        if (zoom == 0) zoom = Math.max(START_MIN, Math.min(START_MAX, height / START_DIV));
        PacketDistributor.sendToServer(new BoardActionPayload(""));
        Component back = Component.translatable("mmmo.passive.back"), center = Component.translatable("board.mmmo.center");
        int bw0 = font.width(back) + 16, cw0 = font.width(center) + 16, by0 = height - FOOT + 2;
        addRenderableWidget(new StarButton(width - EDGE - bw0, by0, bw0, 14, back, false,
                () -> Minecraft.getInstance().setScreen(new com.mmmo.client.ui.menu.MenuScreen(com.mmmo.client.ui.menu.MenuScreen.Tab.STATUS))));
        addRenderableWidget(new StarButton(width - EDGE - bw0 - 4 - cw0, by0, cw0, 14, center, false, this::recenter));
        // 獣の血(2026-12-08): 押して選んだら、横の欄の下に獣を選ぶボタン(選ぶと取る)
        if (beastPick()) {
            Rect sr = sideRect();
            int bw = (sr.w() - IN * 2 - BEAST_GAP) / 2, by = sr.bottom() - IN - 2 * BEAST_H - BEAST_GAP;
            com.mmmo.desaria.morph.MorphKind[] kinds = com.mmmo.desaria.morph.MorphKind.values();
            for (int k = 0; k < kinds.length; k++) {
                String beast = kinds[k].id;
                addRenderableWidget(new StarButton(sr.x() + IN + (k % 2) * (bw + BEAST_GAP), by + (k / 2) * (BEAST_H + BEAST_GAP), bw, BEAST_H,
                        Component.translatable("desaria.mmmo.morph." + beast), true, () -> {
                    PacketDistributor.sendToServer(new BoardActionPayload(armed + "|" + beast));
                    play(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value());
                    armed = null;
                    rebuildWidgets();
                }));
            }
        }
    }

    /** 獣を選ぶボタンの高さと間。 */
    private static final int BEAST_H = 14, BEAST_GAP = 2;

    /** 獣の血のマスを押して、獣を選んでいる所か。 */
    private boolean beastPick() {
        BoardDef.Node n = armed == null ? null : board.node(armed);
        return n != null && BoardDef.KEYSTONE.equals(n.kind()) && com.mmmo.skillboard.Keystones.BEAST.equals(n.value());
    }

    private int side() {
        return Math.min(SIDE_MAX, (int) (width * 0.38));
    }

    /** 盤を触れる所(上下の帯と右の札を除く)。絵は画面いっぱいに描く。 */
    private Rect map() {
        return new Rect(0, HEAD, width - EDGE - side() - 6, height - HEAD - FOOT);
    }

    /** 右の硝子の札。 */
    private Rect sideRect() {
        return new Rect(width - EDGE - side(), HEAD + 2, side(), height - HEAD - FOOT - 6);
    }

    private double px(int q, int r) {
        Rect m = map();
        return m.x() + m.w() / 2.0 + offX + zoom * BoardView.x(q, r);
    }

    private double py(int q, int r) {
        Rect m = map();
        return m.y() + m.h() / 2.0 + offY + zoom * BoardView.y(q, r);
    }

    private double px(BoardDef.Node n) {
        return px(n.q(), n.r());
    }

    private double py(BoardDef.Node n) {
        return py(n.q(), n.r());
    }

    /** 自分の出発点(無ければ中心)へ。 */
    private void recenter() {
        offX = 0;
        offY = 0;
        BoardDef.Node s = board.start(state.classId());
        if (s != null) {
            offX = -zoom * BoardView.x(s.q(), s.r());
            offY = -zoom * BoardView.y(s.q(), s.r());
        }
    }

    // ---- 取れるか(サーバーと同じ見方。決めるのはサーバー)

    private enum Look { TAKEN, OPEN, NEXT_SHORT, FAR, LOCKED }

    private static boolean stoneNode(BoardDef.Node n) {
        return BoardDef.stoneKind(n.kind());
    }

    private static boolean affordable(BoardDef.Node n) {
        if (state.points() < BoardDef.points(n)) return false;   // 魂石のマスにも点(2026-12-08)
        if (BoardDef.STAT.equals(n.kind())) return true;
        if (stoneNode(n) && !n.stone().isEmpty()) return lordCount(n.stone()) >= n.cost();   // レイドボスの魂石(2026-12-07)
        return !stoneNode(n) || state.stones() >= n.cost();
    }

    /** 持っている魂石の数(BoardStatePayload.lordStones は LordStones.LORDS の並び)。 */
    private static int lordCount(String lord) {
        int k = com.mmmo.skillboard.LordStones.LORDS.indexOf(lord);
        return k < 0 || k >= state.lordStones().size() ? 0 : state.lordStones().get(k);
    }

    /** 魂石の色(マスの中の宝石と、横の欄の数の印)。LordStones.LORDS の並び。 */
    private static final List<Integer> LORD_COLOR = List.of(0xE8C234, 0xA66CE0, 0xDC8C26, 0x7CCBEE, 0x3CB8AE, 0xE4483A);

    private static int lordColor(String lord, int fallback) {
        int k = com.mmmo.skillboard.LordStones.LORDS.indexOf(lord);
        return k < 0 ? fallback : LORD_COLOR.get(k);
    }

    private static Look look(BoardDef.Node n, Set<String> taken) {
        if (taken.contains(n.id())) return Look.TAKEN;
        if (n.ring() > state.openRing()) return Look.LOCKED;
        if (steps.getOrDefault(n.id(), BoardView.UNREACHED) != 1) return Look.FAR;
        return affordable(n) ? Look.OPEN : Look.NEXT_SHORT;
    }

    private static int baseColor(BoardDef.Node n) {
        return switch (n.kind()) {
            case BoardDef.STAT -> STAT_COLOR.getOrDefault(n.value(), 0x8C8C96);
            case BoardDef.PASSIVE -> GOLD;
            case BoardDef.KEYSTONE -> KEYSTONE;
            case BoardDef.START -> CLASS_COLOR.getOrDefault(n.value(), 0xAA78F0);
            default -> 0x8C8C96;
        };
    }

    /** マスの見た目の半径。 */
    private double radius(BoardDef.Node n) {
        return zoom * switch (n.kind()) {
            case BoardDef.STAT -> 0.39;
            case BoardDef.PASSIVE -> 0.60;
            case BoardDef.KEYSTONE -> 1.12;
            case BoardDef.START -> n.value().equals(state.classId()) ? 0.80 : 0.52;
            case BoardDef.UNIQUE -> 0.57;
            default -> 0.39;
        };
    }

    /** 紋章のドット絵の 1 点の大きさ(枠の中に 13 点が収まる)。 */
    private double dot() {
        return zoom * 0.062;
    }

    private static double pulse() {
        return 0.5 + 0.5 * Math.sin(Util.getMillis() / 1000.0 * Math.PI * 1.6);
    }

    // ---- 描く(下から: 夜空・天球儀の輪・線・マス・字・札)

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float k = progress(partialTick);   // 画面いっぱいなので、開閉は大きさでなく濃さで見せる
        g.setColor(k, k, k, k);
        renderContent(g, mouseX, mouseY, partialTick);
        for (net.minecraft.client.gui.components.events.GuiEventListener child : children())
            if (child instanceof net.minecraft.client.gui.components.Renderable r) r.render(g, mouseX, mouseY, partialTick);
        g.setColor(1F, 1F, 1F, 1F);
        ScreenNotice.render(g, font, panel, width, height);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        BoardStatePayload st = state;
        Set<String> taken = new HashSet<>(st.taken());
        if (!centered && !st.nodes().isEmpty()) {
            centered = true;
            recenter();
        }
        long now = Util.getMillis();
        BoardDef.Node hover = map().contains(mouseX, mouseY) ? nodeAt(mouseX, mouseY) : null;
        BoardDef.Node focus = hover != null ? hover : selected != null ? board.node(selected) : null;
        String over = hover == null ? "" : hover.id();
        if (!over.equals(hovered)) {
            hovered = over;
            hoveredAt = now;
        }
        updateRoute(focus, taken);
        FLASH.entrySet().removeIf(e -> now - e.getValue() > FLASH_STONE_MS);

        drawSky(g, now);
        drawAstrolabe(g, st, now);
        drawLinks(g, st, taken, now);
        drawNodes(g, st, taken, focus, now);
        drawFlashes(g, now);
        drawLabels(g, st);
        drawHeader(g, st);
        drawFooter(g);
        cutText = null;
        drawSide(g, st, taken, focus);
        // 札に入り切らない効果は、札に乗せると全文の吹き出し
        if (cutText != null && sideRect().contains(mouseX, mouseY) && !beastPick()) g.renderTooltip(font, UiText.split(font, Component.literal(cutText), 200), mouseX, mouseY);
    }

    /** 札に入り切らなかった効果の全文(入った時は null)。 */
    @Nullable
    private String cutText;

    private static int argb(int rgb, double alpha) {
        return (int) Math.max(0, Math.min(255, alpha * 255)) << 24 | rgb & 0xFFFFFF;
    }

    private static double ease(double t) {
        double k = 1 - Math.max(0, Math.min(1, t));
        return 1 - k * k * k;
    }

    private static int classColor() {
        return CLASS_COLOR.getOrDefault(state.classId(), 0xB8C8F0);
    }

    /** 取ったマスが灯っている割合: 画面を開いた時は出発点から順に灯り、今取ったマスは線が届いてから灯る。 */
    private double lit(String id, long now) {
        double open = (now - openedAt - depth.getOrDefault(id, 0) * OPEN_STEP_MS) / (double) OPEN_LIT_MS;
        Long at = FLASH.get(id);
        double grow = at == null ? 1 : (now - at) / (double) GROW_MS;
        return ease(Math.min(open, grow));
    }

    /** 夜空: 地の色・区画の星雲(盤と一緒に動く)・星(奥ほど遅く動く)・瞬く星。 */
    private void drawSky(GuiGraphics g, long now) {
        g.fillGradient(0, 0, width, height, 0xFF0B0E20, 0xFF05060E);
        double cx = px(0, 0), cy = py(0, 0), half = zoom * RING_CIRCLE * RING_EDGE[3] * 1.3;
        BoardCanvas.image(g, NEBULA, cx - half, cy - half, cx + half, cy + half, 0, 0, 1, 1, argb(0xFFFFFF, 0.92 + 0.08 * Math.sin(now / 2600.0)));
        starField(g, 330, 0.10, 0.75, now);
        starField(g, 210, 0.22, 0.45 + 0.15 * Math.sin(now / 900.0), now);
        BoardCanvas c = BoardCanvas.begin(g, true);
        for (int i = 0; i < 26; i++) {   // 大きめの星が 1 つずつ瞬く(丸い光の点)
            double a = Math.sin(now / 1000.0 * (0.5 + i % 7 * 0.13) + i * 2.4);
            if (a <= 0) continue;
            double x = Math.floorMod((long) (i * 197.3 + offX * 0.3), width + 20L) - 10, y = Math.floorMod((long) (i * i * 61.7 + i * 23 + offY * 0.3), height + 20L) - 10;
            c.sprite(BoardCanvas.GLOW, x, y, 1.5 + 1.0 * a, argb(0xCFE0FF, 0.9 * a));
        }
        c.end();
    }

    private void starField(GuiGraphics g, double tile, double follow, double alpha, long now) {
        double u = -offX * follow / tile, v = -offY * follow / tile;
        BoardCanvas.image(g, STARS, 0, 0, width, height, u, v, u + width / tile, v + height / tile, argb(0xDCE6FF, alpha));
    }

    /** 輪の境(六角)を円で描く時の半径の倍率。 */
    private static final double RING_CIRCLE = 1.62;

    /** 天球儀の輪: 輪の境の金の円と目盛り(ゆっくり回る)、区画の境の細い線。 */
    private void drawAstrolabe(GuiGraphics g, BoardStatePayload st, long now) {
        double cx = px(0, 0), cy = py(0, 0), out = RING_EDGE[3] * zoom * RING_CIRCLE;
        BoardCanvas c = BoardCanvas.begin(g, false);
        for (int k = 0; k < 6; k++) {
            double a = Math.toRadians(-60 + 60 * k), x = Math.cos(a), y = Math.sin(a), in = zoom * 2;
            c.line(BoardCanvas.LINE, cx + x * in, cy + y * in, cx + x * out * 0.4, cy + y * out * 0.4, 0.6, argb(GOLD, 0), argb(GOLD, 0.30));
            c.line(BoardCanvas.LINE, cx + x * out * 0.4, cy + y * out * 0.4, cx + x * out, cy + y * out, 0.6, argb(GOLD, 0.30), argb(GOLD, 0.08));
        }
        for (int ring = 1; ring <= 3; ring++) {
            double r = RING_EDGE[ring] * zoom * RING_CIRCLE;
            boolean open = ring <= st.openRing();
            int col = open ? GOLD : 0xC0604C;
            c.circle(cx, cy, r, 0.7, argb(col, 0.45), 180);
            c.circle(cx, cy, r + 4.5, 0.6, argb(col, 0.20), 180);
            double turn = now / 1000.0 * Math.toRadians(ring % 2 == 0 ? -0.5 : 0.5);
            for (int k = 0; k < 180; k++) {
                double a = turn + 2 * Math.PI * k / 180, x = Math.cos(a), y = Math.sin(a), len = k % 45 == 0 ? 7 : k % 15 == 0 ? 4.5 : 2;
                double sx = cx + x * r, sy = cy + y * r;
                if (sx < -8 || sx > width + 8 || sy < -8 || sy > height + 8) continue;
                c.line(sx, sy, cx + x * (r + len), cy + y * (r + len), 0.6, argb(col, k % 15 == 0 ? 0.6 : 0.3));
            }
        }
        c.end();
    }

    /** 取ったマスを結ぶ光の線(枝の形)・取れるマスへの細い線・選んだマスまでの道・線を流れる光。 */
    private void drawLinks(GuiGraphics g, BoardStatePayload st, Set<String> taken, long now) {
        int me = classColor(), core = BoardDraw.mix(me, 0xFFFFFF, 0.65);
        double w = Math.max(0.8, zoom * 0.075);
        BoardCanvas glow = BoardCanvas.begin(g, true);
        for (Map.Entry<String, String> e : tree.entrySet()) {
            BoardDef.Node a = board.node(e.getValue()), b = board.node(e.getKey());
            if (a == null || b == null) continue;
            double t = lit(e.getKey(), now);
            if (t <= 0) continue;
            double x = px(a) + (px(b) - px(a)) * t, y = py(a) + (py(b) - py(a)) * t;
            glow.line(BoardCanvas.LINE_GLOW, px(a), py(a), x, y, zoom * 0.62, argb(me, 0.60), argb(me, 0.60));
        }
        glow.end();
        BoardCanvas c = BoardCanvas.begin(g, false);
        for (String id : taken) {
            BoardDef.Node a = board.node(id);
            if (a == null) continue;
            for (BoardDef.Node b : board.neighbors(a)) {
                if (taken.contains(b.id()) || b.ring() > st.openRing()) continue;
                double dx = px(b) - px(a), dy = py(b) - py(a);
                c.line(px(a) + dx * 0.24, py(a) + dy * 0.24, px(b) - dx * 0.28, py(b) - dy * 0.28, 0.6, argb(0xCCDDFF, 0.17 * lit(id, now)));
            }
        }
        for (Map.Entry<String, String> e : tree.entrySet()) {
            BoardDef.Node a = board.node(e.getValue()), b = board.node(e.getKey());
            double t = a == null || b == null ? 0 : lit(e.getKey(), now);
            if (t > 0) c.line(px(a), py(a), px(a) + (px(b) - px(a)) * t, py(a) + (py(b) - py(a)) * t, w, argb(core, 1));
        }
        c.end();
        drawFlow(g, now, core);
        drawRoute(g, taken, now);
    }

    /** 出発点から枝の先へ流れる光。 */
    private void drawFlow(GuiGraphics g, long now, int color) {
        int deepest = 0;
        for (int d : depth.values()) deepest = Math.max(deepest, d);
        if (deepest == 0) return;
        double wave = now / FLOW_MS % (deepest + FLOW_REST);
        BoardCanvas c = BoardCanvas.begin(g, true);
        for (Map.Entry<String, String> e : tree.entrySet()) {
            BoardDef.Node a = board.node(e.getValue()), b = board.node(e.getKey());
            double t = wave - (depth.getOrDefault(e.getKey(), 1) - 1);
            if (a == null || b == null || t < 0 || t > 1.8 || lit(e.getKey(), now) < 1) continue;
            double head = Math.min(1, t), tail = Math.max(0, t - 0.8), x0 = px(a), y0 = py(a), dx = px(b) - x0, dy = py(b) - y0;
            if (tail < head) c.line(BoardCanvas.LINE_GLOW, x0 + dx * tail, y0 + dy * tail, x0 + dx * head, y0 + dy * head, zoom * 0.34, argb(color, 0), argb(color, 0.9));
            if (t <= 1) c.sprite(BoardCanvas.GLOW, x0 + dx * t, y0 + dy * t, zoom * 0.30, argb(0xFFFFFF, 0.85));
        }
        c.end();
    }

    private void updateRoute(@Nullable BoardDef.Node focus, Set<String> taken) {
        String id = focus == null ? null : focus.id();
        if (java.util.Objects.equals(id, routeFor)) return;
        routeFor = id;
        route = focus == null ? List.of() : BoardView.route(board, taken, state.openRing(), focus.id());
    }

    /** 選んだ遠いマスまでの一番近い道(目当てへ流れる金の点)。 */
    private void drawRoute(GuiGraphics g, Set<String> taken, long now) {
        if (route.size() < 2) return;
        BoardDef.Node prev = null;
        for (BoardDef.Node n : board.neighbors(route.get(0))) if (taken.contains(n.id())) prev = n;
        if (prev == null) return;
        double step = Math.max(3.2, zoom * 0.28), at = now / 90.0 % step;
        BoardCanvas glow = BoardCanvas.begin(g, true);
        BoardDef.Node p = prev;
        for (BoardDef.Node n : route) {
            glow.line(BoardCanvas.LINE_GLOW, px(p), py(p), px(n), py(n), zoom * 0.5, argb(GOLD, 0.28), argb(GOLD, 0.28));
            p = n;
        }
        glow.end();
        BoardCanvas c = BoardCanvas.begin(g, false);
        double left = at;
        for (BoardDef.Node n : route) {
            double dx = px(n) - px(prev), dy = py(n) - py(prev), len = Math.sqrt(dx * dx + dy * dy), d = left;
            for (; d < len; d += step) c.sprite(BoardCanvas.DISC, px(prev) + dx * d / len, py(prev) + dy * d / len, Math.max(0.8, zoom * 0.062), argb(0xFFE6B0, 1));
            left = d - len;
            prev = n;
        }
        c.end();
    }

    /** 見える所のマス(小さい物から描く: 大きな目当てが上に乗る)。 */
    private static int layer(BoardDef.Node n) {
        return switch (n.kind()) {
            case BoardDef.STAT, BoardDef.PATH -> 0;
            case BoardDef.PASSIVE, BoardDef.UNIQUE -> 1;
            default -> 2;
        };
    }

    private void drawNodes(GuiGraphics g, BoardStatePayload st, Set<String> taken, @Nullable BoardDef.Node focus, long now) {
        List<BoardDef.Node> seen = new java.util.ArrayList<>();
        for (BoardDef.Node n : st.nodes()) {
            double x = px(n), y = py(n), rr = radius(n) * 1.8 + 4;
            if (x > -rr && x < width + rr && y > -rr && y < height + rr) seen.add(n);
        }
        seen.sort(java.util.Comparator.comparingInt(SkillBoardScreen::layer));
        BoardCanvas glow = BoardCanvas.begin(g, true);
        for (BoardDef.Node n : seen) drawGlow(glow, n, look(n, taken), n == focus, now);
        glow.end();
        BoardCanvas c = BoardCanvas.begin(g, false);
        for (BoardDef.Node n : seen) drawBody(c, n, look(n, taken), now);
        c.end();
        if (zoom >= ICON_ZOOM) for (BoardDef.Node n : seen) {
            Look lk = look(n, taken);
            if (!BoardDef.UNIQUE.equals(n.kind()) || lk == Look.LOCKED) continue;
            String[] v = com.mmmo.skillboard.UniqueLines.parse(n.value());
            if (v == null) continue;
            double k = lk == Look.TAKEN ? 0.45 + 0.55 * lit(n.id(), now) : lk == Look.OPEN ? 0.9 : lk == Look.NEXT_SHORT ? 0.62 : 0.34;
            BoardCanvas.iconDisc(g, com.mmmo.Mmmo.id("textures/gui/skill/" + v[1] + ".png"), px(n), py(n), radius(n) * 0.92 * swell(n, now), 0xFF000000 | BoardDraw.shade(0xFFFFFF, k, 255));
        }
        BoardCanvas top = BoardCanvas.begin(g, false);
        for (BoardDef.Node n : seen) drawRim(top, n, look(n, taken), now);
        if (focus != null) {
            double r = radius(focus) * (BoardDef.KEYSTONE.equals(focus.kind()) ? 1.28 : 1.5) + 1.5;
            top.sprite(BoardCanvas.SELECT, px(focus), py(focus), r + 0.6 * pulse(), now / 1000.0 * 0.5, focus.id().equals(armed) ? 0xFFFFE070 : 0xFFFFFFFF);
        }
        top.end();
    }

    /** スキルの絵を描く拡大の下限(これより小さい時は職の色の丸だけ)。 */
    private static final double ICON_ZOOM = 6.5;

    /** 指したマスは少し膨らむ。 */
    private double swell(BoardDef.Node n, long now) {
        return n.id().equals(hovered) ? 1 + 0.14 * ease((now - hoveredAt) / 140.0) : 1;
    }

    /** 遠いマスの濃さ。 */
    private static double faint(BoardDef.Node n, Look lk) {
        return switch (lk) {
            case TAKEN -> 1;
            case OPEN -> 0.95;
            case NEXT_SHORT -> 0.62;
            case FAR -> steps.getOrDefault(n.id(), BoardView.UNREACHED) <= BoardView.FOG_STEPS ? 0.44 : 0.27;
            case LOCKED -> 0.13;
        };
    }

    private static int uniqueColor(BoardDef.Node n) {
        return CLASS_COLOR.getOrDefault(SECTORS.get(Math.max(0, BoardView.sector(n.q(), n.r()))), 0xC8C8C8);
    }

    /** 光(足し算): 取ったマスの後ろの光。 */
    private void drawGlow(BoardCanvas c, BoardDef.Node n, Look lk, boolean focus, long now) {
        double x = px(n), y = py(n), r = radius(n), k = lk == Look.TAKEN ? lit(n.id(), now) : 0;
        double breath = 0.88 + 0.12 * Math.sin(now / 700.0 + n.q() * 1.7 + n.r() * 2.3);
        switch (n.kind()) {
            case BoardDef.STAT, BoardDef.PATH -> {
                if (k > 0) c.sprite(BoardCanvas.GLOW, x, y, r * 2.3, argb(baseColor(n), 0.80 * k * breath));
            }
            case BoardDef.PASSIVE -> {
                if (k > 0) c.sprite(BoardCanvas.GLOW, x, y, r * 2.0, argb(GOLD, 0.75 * k * breath));
            }
            case BoardDef.UNIQUE -> {
                if (k > 0) c.sprite(BoardCanvas.GLOW, x, y, r * 2.1, argb(uniqueColor(n), 0.85 * k * breath));
            }
            case BoardDef.KEYSTONE -> {
                double a = lk == Look.TAKEN ? 0.95 * k : focus ? 0.7 : lk == Look.OPEN ? 0.3 + 0.35 * pulse() : 0;
                if (a > 0) c.sprite(BoardCanvas.GLOW, x, y, r * 2.0, argb(KEYSTONE, a * breath));
            }
            case BoardDef.START -> {
                if (n.value().equals(state.classId())) {
                    c.sprite(BoardCanvas.GLOW, x, y, r * 2.8, argb(baseColor(n), 0.95 * breath));
                } else if (k > 0) c.sprite(BoardCanvas.GLOW, x, y, r * 2.2, argb(baseColor(n), 0.7 * k * breath));   // 通り道に取ったほかの職の出発点
            }
            default -> { }
        }
    }

    /** 地と紋章。取ったマスは地が灯り、紋章は暗い墨になる(色を見なくても取ったか分かる)。 */
    private void drawBody(BoardCanvas c, BoardDef.Node n, Look lk, long now) {
        int col = baseColor(n);
        double s = swell(n, now), x = px(n), y = py(n), r = radius(n) * s, u = dot() * s, a = faint(n, lk), k = lk == Look.TAKEN ? lit(n.id(), now) : 0;
        boolean small = zoom < ICON_ZOOM;   // 縮めた時は紋章を描かず、色だけ
        switch (n.kind()) {
            case BoardDef.STAT, BoardDef.PATH -> {
                int glyph = BoardCanvas.glyph(n.value());
                switch (lk) {
                    case TAKEN -> {
                        c.sprite(BoardCanvas.DISC, x, y, r * 1.04, argb(BoardDraw.mix(PLATE, BoardDraw.mix(col, 0xFFFFFF, 0.35), k), 1));
                        if (!small) c.sprite(glyph, x, y, u * BoardCanvas.DOTS, argb(MARK, 0.95));
                    }
                    case OPEN, NEXT_SHORT -> {
                        if (small) c.sprite(BoardCanvas.DISC, x, y, r * 0.6, argb(col, a));
                        else c.sprite(glyph, x, y, u * BoardCanvas.DOTS, argb(col, a));
                    }
                    case FAR -> {
                        boolean near = steps.getOrDefault(n.id(), BoardView.UNREACHED) <= BoardView.FOG_STEPS;
                        if (near && !small) c.sprite(glyph, x, y, u * BoardCanvas.DOTS, argb(col, a * 0.75));
                        else if (near || zoom >= 6) c.sprite(BoardCanvas.DISC, x, y, r * 0.24, argb(BoardDraw.mix(col, 0xC0D0FF, 0.35), a * 1.2));
                    }
                    case LOCKED -> {
                        if (zoom >= 6) c.sprite(BoardCanvas.DISC, x, y, r * 0.17, argb(0xC0D0FF, 0.2));
                    }
                }
            }
            case BoardDef.PASSIVE -> plate(c, BoardCanvas.DISC, BoardCanvas.passive(n.value()), x, y, r, u, 0xF2D48C, lordColor(n.stone(), GOLD), lk, a, k, small);
            case BoardDef.UNIQUE -> {
                if (lk == Look.LOCKED) return;
                if (small) c.sprite(BoardCanvas.DISC, x, y, r * 0.55, argb(uniqueColor(n), a));
                else c.sprite(BoardCanvas.DISC, x, y, r, 0xFF0A0C18);
            }
            case BoardDef.KEYSTONE -> plate(c, BoardCanvas.KEY_BODY, BoardCanvas.glyph(n.value()), x, y, r, u * 1.15, 0xFF9A6A, 0xFFC09A, lk, lk == Look.FAR ? 0.7 : lk == Look.LOCKED ? 0.3 : a, k, zoom < 5);
            case BoardDef.START -> plate(c, BoardCanvas.DISC, BoardCanvas.glyph(n.value()), x, y, r, n.value().equals(state.classId()) ? u * 1.15 : u * 0.85,
                    BoardDraw.mix(col, 0xFFFFFF, 0.3), col, lk, Math.max(a, 0.45), k, small);
            default -> { }
        }
    }

    /** 灯ったマスの上の紋章の色(墨)と、灯っていないマスの地。 */
    private static final int MARK = 0x140F1C, PLATE = 0x0C0E1C;

    private static void plate(BoardCanvas c, int cell, int glyph, double x, double y, double r, double u, int lit, int ink, Look lk, double a, double k, boolean small) {
        c.sprite(cell, x, y, r, argb(lk == Look.TAKEN ? BoardDraw.mix(PLATE, lit, k) : PLATE, lk == Look.LOCKED ? 0.4 : 0.95));
        if (small) {
            if (lk != Look.TAKEN && lk != Look.LOCKED) c.sprite(BoardCanvas.DISC, x, y, r * 0.45, argb(ink, a));
        } else c.sprite(glyph, x, y, u * BoardCanvas.DOTS, lk == Look.TAKEN ? argb(MARK, 0.95) : argb(ink, a));
    }

    /** 枠と、取れる印の輪(スキルの絵の上)。 */
    private void drawRim(BoardCanvas c, BoardDef.Node n, Look lk, long now) {
        double x = px(n), y = py(n), r = radius(n) * swell(n, now), a = faint(n, lk), beat = pulse();
        int openRing = argb(0xFFFFFF, 0.35 + 0.6 * beat);
        boolean taken = lk == Look.TAKEN;
        switch (n.kind()) {
            case BoardDef.STAT -> {
                if (lk == Look.OPEN) c.sprite(BoardCanvas.RING, x, y, r * (1.08 + 0.10 * beat), openRing);
                else if (lk == Look.NEXT_SHORT) c.sprite(BoardCanvas.RING, x, y, r * 1.08, argb(0x9AA6CC, 0.30));
            }
            case BoardDef.PASSIVE -> {
                c.sprite(BoardCanvas.PASSIVE, x, y, r / 0.80, argb(taken ? 0xFFF4D8 : GOLD, lk == Look.LOCKED ? 0.16 : a));
                if (lk == Look.OPEN) c.sprite(BoardCanvas.RING, x, y, r * (1.40 + 0.08 * beat), openRing);
            }
            case BoardDef.UNIQUE -> {
                int cc = uniqueColor(n);
                if (lk == Look.LOCKED) {
                    if (zoom >= 6) c.sprite(BoardCanvas.RING, x, y, r * 0.5, argb(cc, 0.22));
                    return;
                }
                c.sprite(BoardCanvas.UNIQUE, x, y, r * 1.06, argb(taken ? BoardDraw.mix(cc, 0xFFFFFF, 0.45) : cc, a));
                if (lk == Look.OPEN) c.sprite(BoardCanvas.RING, x, y, r * (1.30 + 0.08 * beat), openRing);
            }
            case BoardDef.KEYSTONE -> {
                double ka = switch (lk) {
                    case TAKEN, OPEN -> 1;
                    case NEXT_SHORT -> 0.85;
                    case FAR -> 0.7;
                    case LOCKED -> 0.28;
                };
                c.sprite(BoardCanvas.KEY_LINE, x, y, r, argb(taken ? 0xFFE6D0 : KEYSTONE, ka));
                if (lk == Look.OPEN) c.sprite(BoardCanvas.RING, x, y, r * (1.12 + 0.06 * beat), openRing);
            }
            case BoardDef.START -> c.sprite(BoardCanvas.START, x, y, r * 1.22, argb(taken ? 0xF4F8FF : baseColor(n), taken ? 1 : 0.45));
            default -> { }
        }
    }

    /** 取った瞬間: 広がる輪と、四角い火花。ゲームチェンジャーは盤の全体へ輪が走る。 */
    private void drawFlashes(GuiGraphics g, long now) {
        if (FLASH.isEmpty()) return;
        BoardCanvas c = BoardCanvas.begin(g, true);
        for (Map.Entry<String, Long> e : FLASH.entrySet()) {
            BoardDef.Node n = board.node(e.getKey());
            if (n == null) continue;
            boolean stone = stoneNode(n), key = BoardDef.KEYSTONE.equals(n.kind());
            double t = (now - e.getValue() - GROW_MS) / (double) (stone ? FLASH_STONE_MS - GROW_MS : FLASH_MS - GROW_MS);
            if (t < 0 || t > 1) continue;
            double x = px(n), y = py(n), r = radius(n), out = ease(t), fade = (1 - t) * (1 - t);
            int col = BoardDef.STAT.equals(n.kind()) ? baseColor(n) : key ? KEYSTONE : BoardDef.UNIQUE.equals(n.kind()) ? uniqueColor(n) : GOLD;
            double big = key ? 1.5 : stone ? 1.25 : 1;
            c.sprite(BoardCanvas.GLOW, x, y, r * 3.6 * big, argb(BoardDraw.mix(col, 0xFFFFFF, 0.5), fade));
            int sparks = key ? 22 : stone ? 14 : 9;
            for (int i = 0; i < sparks; i++) {   // 飛ぶ速さと大きさは 1 つずつ違う(整った放射にしない)
                int h = (n.id().hashCode() * 31 + i) * 0x9E3779B9;
                double ang = 2 * Math.PI * ((i + (h >>> 24) / 256.0) / sparks), far = r * 0.7 + zoom * (0.9 + 2.1 * ((h >>> 16 & 255) / 256.0)) * out * big;
                double sx = x + Math.cos(ang) * far, sy = y + Math.sin(ang) * far + zoom * 0.7 * t * t, q = dot() * (0.8 + 1.1 * ((h >>> 8 & 255) / 256.0)) * (1 - t * 0.6);
                int sc = argb(BoardDraw.mix(col, 0xFFFFFF, 0.5), 1 - t);
                c.rect(sx - q, sy - q, sx + q, sy + q, sc, sc);
            }
            c.sprite(BoardCanvas.WAVE, x, y, (r + zoom * 2.6 * out * big) / 0.96, argb(col, 0.8 * (1 - t) * (1 - t)));
            if (key) {
                double far = zoom * 26 * out;
                c.circle(x, y, far, 2.4, argb(KEYSTONE, 0.6 * fade), 120);
                c.circle(x, y, far * 0.93, 1.0, argb(0xFFFFFF, 0.5 * fade), 120);
                c.rect(0, 0, width, height, argb(0xFFD8C0, 0.16 * fade), argb(0xFFD8C0, 0.16 * fade));
            }
        }
        c.end();
    }

    /** 題の字(大きさ k 倍、w より長ければ縮める)。描いた幅を返す。 */
    private int title(GuiGraphics g, String text, double x, double y, double k, int w, int color) {
        Component c = Component.literal(text).withStyle(TITLE_FONT);
        double s = w > 0 ? Math.min(k, w / (double) Math.max(1, font.width(c))) : k;
        g.pose().pushPose();
        g.pose().translate(x, y + (k - s) * 6, 0);
        g.pose().scale((float) s, (float) s, 1F);
        g.drawString(font, c, 0, 0, color, false);
        g.pose().popPose();
        return (int) Math.ceil(font.width(c) * s);
    }

    /** 区画の名前(盤の外側。画面の外に出る時は端に寄せて、向きが分かるようにする)と、次に開く輪の条件。 */
    private void drawLabels(GuiGraphics g, BoardStatePayload st) {
        Rect m = map();
        double cx = px(0, 0), cy = py(0, 0), dist = zoom * RING_CIRCLE * RING_EDGE[3] + 16;
        List<Rect> placed = new java.util.ArrayList<>();
        int foot = st.openRing() < 3 ? 16 : 4;
        for (int k = 0; k < 6; k++) {
            double ang = Math.toRadians(-90 + 60 * k);
            String name = Component.translatable("class.mmmo." + SECTORS.get(k)).getString();
            int w = font.width(name), x = (int) Math.round(cx + Math.cos(ang) * dist) - w / 2, y = (int) Math.round(cy + Math.sin(ang) * dist) - 4;
            x = Math.max(m.x() + 8, Math.min(m.right() - w - 4, x));
            y = Math.max(m.y() + 4, Math.min(m.bottom() - 8 - foot, y));
            Rect r = new Rect(x - 5, y - 3, w + 10, 14);
            boolean clash = false;
            for (Rect o : placed) clash |= r.x() < o.right() && o.x() < r.right() && r.y() < o.bottom() && o.y() < r.bottom();
            if (clash) continue;
            placed.add(r);
            boolean mine = SECTORS.get(k).equals(st.classId());
            g.fill(r.x(), r.y(), r.right(), r.bottom(), 0x90080A16);
            g.fill(r.x(), r.bottom() - 1, r.right(), r.bottom(), argb(CLASS_COLOR.get(SECTORS.get(k)), mine ? 0.9 : 0.4));
            g.drawString(font, name, x, y, BoardDraw.shade(CLASS_COLOR.get(SECTORS.get(k)), mine ? 1.05 : 0.8, 255), false);
        }
        int next = st.openRing() + 1;
        if (next <= 3) {   // 盤の下の端に固める(拡大しても区画の名前やマスに重ならない)
            List<String> lords = next == 2 ? com.mmmo.skillboard.SkillBoard.RING2_LORDS : com.mmmo.skillboard.SkillBoard.RING3_LORDS;
            String text = Component.translatable("board.mmmo.lock", Component.translatable("board.mmmo.ring_short." + next),
                    Component.translatable("entity.mmmo." + lords.get(0)), Component.translatable("entity.mmmo." + lords.get(1))).getString();
            text = UiText.fit(font, text, m.w() - 24);
            int w = font.width(text), x = m.x() + EDGE, y = m.bottom() - 12;
            g.fill(x - 5, y - 3, x + w + 5, y + 11, 0xC0140A10);
            g.fill(x - 5, y - 3, x - 4, y + 11, 0xFFC0604C);
            g.drawString(font, text, x, y, 0xFFFFA890, false);
        }
    }

    /** 上の帯: 題・職・開いた輪(左)、点と 6 体の魂石(右)。 */
    private void drawHeader(GuiGraphics g, BoardStatePayload st) {
        BoardCanvas c = BoardCanvas.begin(g, false);
        c.rect(0, 0, width, HEAD * 0.6, 0xE805060E, 0xB805060E);
        c.rect(0, HEAD * 0.6, width, HEAD + 14, 0xB805060E, 0x0005060E);
        c.rect(0, height - FOOT - 14, width, height, 0x0005060E, 0xF005060E);
        c.rectH(0, 0, 40, height, 0x8005060E, 0x0005060E);
        c.end();
        int tw = title(g, getTitle().getString(), EDGE, 9, 1.15, 0, HEADLINE);
        int me = classColor();
        // 左の 2 行目: 職と、開いた輪
        String cls = st.classId().isEmpty() ? "" : Component.translatable("class.mmmo." + st.classId()).getString();
        int x = EDGE, y = 30;
        g.drawString(font, cls, x, y, 0xFF000000 | me, false);
        x += font.width(cls) + 10;
        int stonesW = com.mmmo.skillboard.LordStones.LORDS.size() * STONE_W, stonesX = width - EDGE - stonesW;
        int ringsW = 0;
        for (int ring = 1; ring <= 3; ring++) ringsW += 17 + font.width(Component.translatable("board.mmmo.ring_short." + ring));
        boolean names = x + ringsW < stonesX;
        int[] rx = new int[4];
        for (int ring = 1; ring <= 3; ring++) {
            rx[ring] = x;
            String name = Component.translatable("board.mmmo.ring_short." + ring).getString();
            if (names) g.drawString(font, name, x + 9, y, ring <= st.openRing() ? INK : OFF, false);
            x += names ? 17 + font.width(name) : 10;
        }
        // 右: 点と魂石
        String pts = String.valueOf(st.points());
        int pw = font.width(Component.literal(pts).withStyle(TITLE_FONT));
        title(g, pts, width - EDGE - pw * 1.3, 9, 1.3, 0, HEADLINE);
        String label = Component.translatable("board.mmmo.points").getString();
        g.drawString(font, label, (int) (width - EDGE - pw * 1.3) - 8 - font.width(label), 13, DIM, false);
        for (int k = 0; k < com.mmmo.skillboard.LordStones.LORDS.size(); k++) {
            int v = k < st.lordStones().size() ? st.lordStones().get(k) : 0;
            g.drawString(font, UiText.fit(font, String.valueOf(v), STONE_W - 13), stonesX + k * STONE_W + 12, y, v > 0 ? INK : OFF, false);
        }
        BoardCanvas t = BoardCanvas.begin(g, false);
        int line = EDGE + tw + 34;
        t.rectH(EDGE, 24.5, line, 25.3, argb(GOLD, 0.9), argb(GOLD, 0.05));
        for (int ring = 1; ring <= 3; ring++) t.sprite(ring <= st.openRing() ? BoardCanvas.DISC : BoardCanvas.RING, rx[ring] + 3.5, y + 3.5, 2.6, argb(ring <= st.openRing() ? GOLD : 0x8A6058, 1));
        t.end();
        for (int k = 0; k < com.mmmo.skillboard.LordStones.LORDS.size(); k++)   // 魂石は持ち物の絵のまま
            stone(g, com.mmmo.skillboard.LordStones.LORDS.get(k), stonesX + k * STONE_W + 5, y + 3.5, k / 2 + 1 <= st.openRing() ? 1 : 0.45);
    }

    /** 魂石の絵(持ち物の絵)。 */
    private static void stone(GuiGraphics g, String lord, double x, double y, double bright) {
        BoardCanvas.icon(g, com.mmmo.Mmmo.id("textures/item/soul_stone_" + lord + ".png"), x, y, 5.5, BoardDraw.shade(0xFFFFFF, bright, 255));
    }

    /** 魂石 1 つ分の幅(絵と数)。 */
    private static final int STONE_W = 27;

    /** 下の帯: 形の見本と使い方。 */
    private void drawFooter(GuiGraphics g) {
        int x = EDGE, y = height - FOOT + 5;
        String[] kinds = {BoardDef.STAT, BoardDef.PASSIVE, BoardDef.UNIQUE, BoardDef.KEYSTONE};
        int[] at = new int[kinds.length];
        for (int k = 0; k < kinds.length; k++) {
            at[k] = x;
            String s = Component.translatable("board.mmmo.kind." + kinds[k]).getString();
            g.drawString(font, s, x + 12, y, DIM, false);
            x += 12 + font.width(s) + 10;
        }
        String hint = Component.translatable("board.mmmo.hint").getString();
        int right = width - EDGE - font.width(Component.translatable("mmmo.passive.back")) - font.width(Component.translatable("board.mmmo.center")) - 48;
        if (x + 8 + font.width(hint) <= right) g.drawString(font, hint, x + 8, y, OFF, false);   // 入らない時は横の札に出す(drawSide)
        BoardCanvas c = BoardCanvas.begin(g, false);
        double my = y + 3.5;   // 見本はマスと同じ枠
        c.sprite(BoardCanvas.DISC, at[0] + 4.5, my, 2.8, argb(0x8FB0FF, 1));
        c.sprite(BoardCanvas.PASSIVE, at[1] + 4.5, my, 5.4, argb(GOLD, 1));
        c.sprite(BoardCanvas.DISC, at[1] + 4.5, my, 1.6, argb(GOLD, 1));
        c.sprite(BoardCanvas.DISC, at[2] + 4.5, my, 3.6, argb(classColor(), 0.45));
        c.sprite(BoardCanvas.UNIQUE, at[2] + 4.5, my, 4.4, argb(classColor(), 1));
        c.sprite(BoardCanvas.KEY_BODY, at[3] + 4.5, my, 5.8, argb(0x5A2012, 1));
        c.sprite(BoardCanvas.KEY_LINE, at[3] + 4.5, my, 5.8, argb(KEYSTONE, 1));
        c.end();
    }

    // ---- 右の札

    private void drawSide(GuiGraphics g, BoardStatePayload st, Set<String> taken, @Nullable BoardDef.Node focus) {
        Rect s = sideRect();
        BoardCanvas c = BoardCanvas.begin(g, false);
        c.rect(s.x(), s.y(), s.right(), s.bottom(), 0xF0101428, 0xF6080A16);
        double x0 = s.x(), y0 = s.y(), x1 = s.right(), y1 = s.bottom();
        int thin = argb(GOLD, 0.5), bold = argb(0xFFE9B8, 1);
        c.line(x0, y0, x1, y0, 0.7, thin);
        c.line(x0, y1, x1, y1, 0.7, thin);
        c.line(x0, y0, x0, y1, 0.7, thin);
        c.line(x1, y0, x1, y1, 0.7, thin);
        for (int k = 0; k < 4; k++) {
            double cx = k % 2 == 0 ? x0 : x1, cy = k < 2 ? y0 : y1, dx = k % 2 == 0 ? 10 : -10, dy = k < 2 ? 10 : -10;
            c.line(cx, cy, cx + dx, cy, 1.4, bold);
            c.line(cx, cy, cx, cy + dy, 1.4, bold);
        }
        c.end();
        int x = s.x() + IN, y = s.y() + IN, w = s.w() - IN * 2, bottom = s.bottom() - IN;
        int totalsH = 13 + 11 * 4;
        if (focus == null) {
            for (FormattedCharSequence line : UiText.split(font, Component.translatable("board.mmmo.none"), w)) {
                g.drawString(font, line, x, y, INK, false);
                y += 11;
            }
            y += 6;
            for (String part : Component.translatable("board.mmmo.hint").getString().split(" ・ ")) {
                g.drawString(font, UiText.fit(font, part, w), x, y, DIM, false);
                y += 11;
            }
        } else {
            y = drawCard(g, focus, look(focus, taken), x, y, w, beastPick() ? bottom - 2 * BEAST_H - BEAST_GAP - 14 : bottom);   // 獣を選ぶボタンに重ねない
        }
        // 獣の血の獣を選ぶ所(ボタンは init。合計の代わりに出す)
        if (beastPick()) {
            int by = bottom - 2 * BEAST_H - BEAST_GAP - 12;
            if (y + 2 <= by) g.drawString(font, UiText.fit(font, Component.translatable("board.mmmo.beast.pick").getString(), w), x, by, GOOD, false);
            return;
        }
        // 取ったマスの合計(5 つのステータスを全部並べる = 色の見本も兼ねる)
        int ty = bottom - totalsH + 2;
        if (y + 6 > ty) return;
        rule(g, x, ty - 5, w);
        g.drawString(font, Component.translatable("board.mmmo.totals"), x, ty, DIM, false);
        ty += 13;
        Map<String, Integer> totals = BoardView.statTotals(board, taken);
        int colW = w / 2;
        for (int i = 0; i < STAT_ORDER.size(); i++) {
            String k = STAT_ORDER.get(i);
            String t = UiText.fit(font, Component.translatable("stat.mmmo." + k).getString() + " +" + totals.getOrDefault(k, 0), colW - 12);
            g.drawString(font, t, x + (i % 2) * colW + 11, ty + (i / 2) * 11, INK, false);
        }
        int passives = 0, keys = 0;
        for (String id : taken) {
            BoardDef.Node n = board.node(id);
            if (n == null) continue;
            if (BoardDef.PASSIVE.equals(n.kind())) passives++;
            if (BoardDef.KEYSTONE.equals(n.kind())) keys++;
        }
        g.drawString(font, UiText.fit(font, Component.translatable("board.mmmo.total_passive", passives).getString(), colW - 12), x + colW + 11, ty + 22, INK, false);
        g.drawString(font, UiText.fit(font, Component.translatable("board.mmmo.total_keystone", keys).getString(), w - 12), x + 11, ty + 33, INK, false);
        BoardCanvas t = BoardCanvas.begin(g, false);
        for (int i = 0; i < STAT_ORDER.size(); i++) t.sprite(BoardCanvas.glyph(STAT_ORDER.get(i)), x + (i % 2) * colW + 4.5, ty + (i / 2) * 11 + 3.5, 8, argb(STAT_COLOR.get(STAT_ORDER.get(i)), 1));
        t.sprite(BoardCanvas.PASSIVE, x + colW + 4.5, ty + 25.5, 5.2, argb(GOLD, 1));
        t.sprite(BoardCanvas.DISC, x + colW + 4.5, ty + 25.5, 1.6, argb(GOLD, 1));
        t.sprite(BoardCanvas.KEY_LINE, x + 4.5, ty + 36.5, 5.4, argb(KEYSTONE, 1));
        t.end();
    }

    /** 札の中の区切り(右へ薄れる金の線)。 */
    private static void rule(GuiGraphics g, int x, int y, int w) {
        BoardCanvas c = BoardCanvas.begin(g, false);
        c.rectH(x, y, x + w, y + 0.7, argb(GOLD, 0.7), argb(GOLD, 0.1));
        c.end();
    }

    /** マスの名前と効き目(効き目の無いマスは null)。パッシブの画面の「ボード」の札からも使う(2026-12-08)。 */
    public static Component[] text(BoardDef.Node n) {
        Component name, desc = null;
        switch (n.kind()) {
            case BoardDef.STAT -> name = Component.translatable("board.mmmo.stat", Component.translatable("stat.mmmo." + n.value()));
            case BoardDef.PASSIVE -> {
                name = Component.translatable(PassiveDef.nameKey(n.value()));
                desc = Component.translatable(PassiveDef.descKey(n.value()));
            }
            case BoardDef.KEYSTONE -> {
                name = Component.translatable("board.mmmo.ks." + n.value());
                desc = Component.translatable("board.mmmo.ks." + n.value() + ".desc");
            }
            case BoardDef.START -> name = Component.translatable("board.mmmo.start", Component.translatable("class.mmmo." + n.value()));
            case BoardDef.UNIQUE -> {   // 専用強化(前の呼び名「固有の筋」。2026-12-07)
                String[] v = com.mmmo.skillboard.UniqueLines.parse(n.value());
                if (v == null) name = Component.literal(n.value());
                else {
                    name = Component.translatable("board.mmmo.unique.name", Component.translatable("skill.mmmo." + v[1]), Component.translatable("board.mmmo.part_name." + v[2]));
                    String job = java.util.List.of("knight", "warrior", "archer", "assassin", "mage", "summoner").contains(v[0]) ? "class.mmmo." + v[0] : "job.mmmo." + v[0];
                    desc = Component.translatable("board.mmmo.unique.desc", Component.translatable("board.mmmo.part." + v[2], partValue(v[2])), Component.translatable(job));
                }
            }
            default -> name = Component.translatable("board.mmmo.path");
        }
        return new Component[] {name, desc};
    }

    /** 届いている盤(パッシブの画面から)。 */
    public static BoardDef board() {
        return board;
    }

    /** マスの中身(種類・名前・効き目・値段・状態・道)。項目ごとに決まった行に出す(依頼者 2026-12-08「もっと整然として」)。描いた下の y を返す。 */
    private int drawCard(GuiGraphics g, BoardDef.Node n, Look lk, int x, int y, int w, int bottom) {
        Component[] text = text(n);
        Component name = text[0], desc = text[1];
        String kind = n.kind();
        int c = BoardDef.UNIQUE.equals(kind) ? uniqueColor(n) : baseColor(n);
        g.drawString(font, Component.translatable("board.mmmo.kind." + kind), x, y, 0xFF000000 | c, false);
        title(g, name.getString(), x, y + 15, 1.05, w, HEADLINE);
        rule(g, x, y + 31, w);
        int ry = y + 37, rows = ROWS.size() * ROW_H, max = Math.max(2, Math.min(EFFECT_LINES, (bottom - rows - 8 - ry) / 11));
        // 効果(代償の行は赤。入らない分は「…」)
        if (desc == null) g.drawString(font, DASH, x, ry, DIM, false);
        else {
            List<String> lines = new java.util.ArrayList<>();
            List<Boolean> bad = new java.util.ArrayList<>();
            for (String part : desc.getString().split("\n")) for (String line : UiText.lines(font, part, w)) {
                lines.add(line);
                bad.add(part.startsWith(COST_HEAD));
            }
            if (lines.size() > max) cutText = desc.getString();
            for (int i = 0; i < Math.min(max, lines.size()); i++) {
                String line = lines.get(i);
                if (i == max - 1 && lines.size() > max) line = UiText.fit(font, line + lines.get(i + 1), w);
                g.drawString(font, line, x, ry + i * 11, bad.get(i) ? BAD : INK, false);
            }
        }
        ry += max * 11 + 2;
        rule(g, x, ry, w);
        ry += 6;
        boolean taken = lk == Look.TAKEN;
        // 点
        int pts = BoardDef.points(n);
        if (pts > 0) row(g, "points", state.points() + " / " + pts, x, ry, w, taken || state.points() >= pts ? INK : BAD);
        else row(g, "points", DASH, x, ry, w, DIM);
        ry += ROW_H;
        // 石(魂石か強化石)
        if (BoardDef.stoneKind(kind) && n.cost() > 0) {
            boolean ok = taken || (n.stone().isEmpty() ? state.stones() >= n.cost() : lordCount(n.stone()) >= n.cost());
            Component cost = n.stone().isEmpty() ? Component.translatable("board.mmmo.cost_stones", n.cost())
                    : Component.translatable("board.mmmo.cost_lord", Component.translatable("item.mmmo.soul_stone_" + n.stone()), n.cost(), lordCount(n.stone()));
            int left = row(g, "stone", cost.getString(), x, ry, w, ok ? INK : BAD);
            if (!n.stone().isEmpty()) stone(g, n.stone(), left - 7, ry + 3.5, 1);
        } else row(g, "stone", DASH, x, ry, w, DIM);
        ry += ROW_H;
        // 状態
        String stateKey = n.id().equals(armed) && lk == Look.OPEN ? "board.mmmo.confirm" : "board.mmmo.look." + lk.name().toLowerCase(java.util.Locale.ROOT);
        row(g, "state", Component.translatable(stateKey).getString(), x, ry, w, lk == Look.OPEN ? GOOD : lk == Look.TAKEN ? DIM : 0xFFFFC890);
        ry += ROW_H;
        // 道のり(まだ隣でないマス)
        if (lk == Look.FAR && !route.isEmpty()) {
            int[] cost = BoardView.cost(route);
            row(g, "route", Component.translatable("board.mmmo.route", route.size(), cost[0], cost[1]).getString(), x, ry, w, INK);
        } else row(g, "route", DASH, x, ry, w, DIM);
        return ry + ROW_H;
    }

    /** 札の項目の行(見出し・効果の行の数・1 行の高さ・無い時の印・代償の行の頭)。 */
    private static final List<String> ROWS = List.of("points", "stone", "state", "route");
    private static final int EFFECT_LINES = 8, ROW_H = 12;
    private static final String DASH = "—", COST_HEAD = "代償";

    /** 見出しは左、中身は右に揃える。中身の左の端を返す。 */
    private int row(GuiGraphics g, String key, String text, int x, int y, int w, int color) {
        Component head = Component.translatable("board.mmmo.row." + key);
        g.drawString(font, head, x, y, DIM, false);
        String t = UiText.fit(font, text, w - font.width(head) - 8);
        int left = x + w - font.width(t);
        g.drawString(font, t, left, y, color, false);
        return left;
    }

    /** 星図のボタン: 地は無く、字と金の下線だけ(獣を選ぶ物は枠つき)。 */
    private static final class StarButton extends MmmoButton {
        private final boolean boxed;

        StarButton(int x, int y, int w, int h, Component text, boolean boxed, Runnable onPress) {
            super(x, y, w, h, text, onPress);
            this.boxed = boxed;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean on = isHoveredOrFocused();
            BoardCanvas c = BoardCanvas.begin(g, false);
            double x0 = getX(), y0 = getY(), x1 = getX() + getWidth(), y1 = getY() + getHeight();
            if (boxed || on) c.rect(x0, y0, x1, y1, argb(on ? 0x3A3216 : 0x141830, 0.75), argb(on ? 0x241C0A : 0x0C0F20, 0.75));
            c.line(x0, y1, x1, y1, on ? 1.2 : 0.7, argb(GOLD, on ? 1 : 0.45));
            if (boxed) {
                c.line(x0, y0, x1, y0, 0.7, argb(GOLD, on ? 0.9 : 0.35));
                c.line(x0, y0, x0, y1, 0.7, argb(GOLD, on ? 0.9 : 0.35));
                c.line(x1, y0, x1, y1, 0.7, argb(GOLD, on ? 0.9 : 0.35));
            }
            c.end();
            var font = Minecraft.getInstance().font;
            g.drawString(font, getMessage(), getX() + (getWidth() - font.width(getMessage())) / 2, getY() + (getHeight() - 8) / 2 + 1, on ? 0xFFFFF0CC : 0xFFE2DCC8, false);
        }
    }

    /** 固有の筋の部品の数(UniqueLines の STEP)。 */
    private static String partValue(String part) {
        return switch (part) {
            case "scale" -> pct(com.mmmo.skillboard.UniqueLines.SCALE);
            case "mana" -> pct(com.mmmo.skillboard.UniqueLines.MANA);
            case "cooldown" -> pct(com.mmmo.skillboard.UniqueLines.COOLDOWN);
            case "status" -> pct(com.mmmo.skillboard.UniqueLines.STATUS);
            case "duration" -> pct(com.mmmo.skillboard.UniqueLines.DURATION);
            case "radius" -> pct(com.mmmo.skillboard.UniqueLines.RADIUS);
            case "spell" -> String.valueOf(com.mmmo.skillboard.UniqueLines.SPELL);
            case "effect" -> pct(com.mmmo.skillboard.UniqueLines.EFFECT);
            case "hp_cost" -> pct(com.mmmo.skillboard.UniqueLines.HP_COST);
            case "mana_cost" -> pct(com.mmmo.skillboard.UniqueLines.MANA_COST);
            case "blade_time" -> pct(com.mmmo.skillboard.UniqueLines.BLADE_TIME);
            case "evade" -> pct(com.mmmo.skillboard.UniqueLines.EVADE);
            case "mark" -> pct(com.mmmo.skillboard.UniqueLines.MARK);
            case "guard_after" -> pct(com.mmmo.skillboard.UniqueLines.GUARD_AFTER);
            case "weak" -> pct(com.mmmo.skillboard.UniqueLines.WEAK);
            case "puppet_hp" -> pct(com.mmmo.skillboard.UniqueLines.PUPPET_HP);
            case "puppet_power" -> pct(com.mmmo.skillboard.UniqueLines.PUPPET_POWER);
            case "crit" -> pct(com.mmmo.skillboard.UniqueLines.CRIT);
            default -> String.valueOf(com.mmmo.skillboard.UniqueLines.COUNT);
        };
    }

    private static String pct(double v) {
        return String.valueOf(Math.round(v * 100));
    }

    // ---- 操作

    @Nullable
    private BoardDef.Node nodeAt(double mouseX, double mouseY) {
        BoardDef.Node hit = null;
        double best = Double.MAX_VALUE;
        for (BoardDef.Node n : state.nodes()) {
            double dx = mouseX - px(n), dy = mouseY - py(n), d = dx * dx + dy * dy;
            double reach = Math.max(zoom * 0.8, radius(n) + 2);
            if (d <= reach * reach && d < best) {
                best = d;
                hit = n;
            }
        }
        return hit;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0 || !map().contains((int) mouseX, (int) mouseY)) return false;
        dragging = false;
        pressed = true;   // 前の画面で押して、この画面で離した時は取らない
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        String armedBefore = armed;
        if (button == 0 && pressed && !dragging && map().contains((int) mouseX, (int) mouseY)) {
            BoardDef.Node hit = nodeAt(mouseX, mouseY);
            if (hit == null) {
                selected = null;
                armed = null;
            } else {
                Set<String> taken = new HashSet<>(state.taken());
                Look lk = look(hit, taken);
                selected = hit.id();
                boolean beast = BoardDef.KEYSTONE.equals(hit.kind()) && com.mmmo.skillboard.Keystones.BEAST.equals(hit.value());
                if (lk == Look.OPEN && beast) {
                    armed = hit.id();   // 獣の血: 横の欄の獣を選ぶボタンで取る
                    play(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value());
                } else if (lk == Look.OPEN && (!stoneNode(hit) || hit.id().equals(armed))) {
                    PacketDistributor.sendToServer(new BoardActionPayload(hit.id()));
                    play(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value());
                    armed = null;
                } else if (lk == Look.OPEN) {
                    armed = hit.id();   // 強化石のマス: もう一度押すと取る
                    play(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value());
                } else {
                    armed = null;
                }
            }
        }
        dragging = false;
        pressed = false;
        if (!java.util.Objects.equals(armedBefore, armed)) rebuildWidgets();   // 獣を選ぶボタンの出し入れ
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (button == 0 && map().contains((int) mouseX, (int) mouseY)) {
            if (Math.abs(dx) + Math.abs(dy) > 0.5) dragging = true;
            offX += dx;
            offY += dy;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double sx, double sy) {
        Rect m = map();
        if (!m.contains((int) mouseX, (int) mouseY)) return false;
        double before = zoom;
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * (sy > 0 ? 1.15 : 1 / 1.15)));
        // カーソルの下の場所を動かさずに拡大する
        double ax = mouseX - (m.x() + m.w() / 2.0), ay = mouseY - (m.y() + m.h() / 2.0);
        offX = ax - (ax - offX) * zoom / before;
        offY = ay - (ay - offY) * zoom / before;
        return true;
    }
}
