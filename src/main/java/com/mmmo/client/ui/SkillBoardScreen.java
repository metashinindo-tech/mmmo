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
 * スキルボードの画面(依頼者の決定 2026-12-06。見た目は 2026-12-07 に作り直し: docs/notes/p4-skill-board-look.md)。六角の盤を上から見る。
 * 左 = 盤(ドラッグで動かす・ホイールで拡大)、右 = 持っている点と強化石・選んだマスの中身・取ったマスの合計。
 * マスの重さは 3 段(ステータス = 小さな丸、パッシブ = 金の縁の丸、ゲームチェンジャー = 菱形)。状態は明るさと縁(取った = 明るく金の線で繋ぐ、取れる = 白い縁が脈打つ)。
 * 取ったマスから遠いステータスは霧(小さな点)。遠いマスを選ぶと、一番近い道と値段を出す。
 * ステータスは 1 回押すと取る。強化石のマスは 1 回目で選び、もう一度押すと取る(判定はサーバー: BoardActionPayload)。
 */
public class SkillBoardScreen extends MmmoScreen {

    private static final int W = 600, H = 340, PAD = 10, TOP = 38, BOTTOM = 26, SIDE_MAX = 156, GAP = 8;
    private static final double MIN_ZOOM = 3, MAX_ZOOM = 16, START_ZOOM = 9;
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
    private static final int GOLD = 0xE2B04A, KEYSTONE = 0xF07850, MAP_BG = 0xFF121218, LINE = 0x2CFFFFFF, LINK = 0xFFF0C860, ROUTE = 0xE0F0D88C;
    /** 取った時の輪の広がる長さ(ミリ秒)。 */
    private static final long FLASH_MS = 450;

    private static BoardStatePayload state = BoardStatePayload.EMPTY;
    private static BoardDef board = BoardDef.EMPTY;
    private static Map<String, Integer> steps = Map.of();
    private static final Map<String, Long> FLASH = new HashMap<>();

    private double zoom = START_ZOOM, offX, offY;
    private boolean centered, dragging, pressed;
    @Nullable
    private String selected, armed;
    @Nullable
    private String routeFor;
    private List<BoardDef.Node> route = List.of();

    public SkillBoardScreen() {
        super(Component.translatable("board.mmmo.title"), W, H);
    }

    /** サーバーから届いた(ClientHooks)。新しく取ったマスは輪を広げる。 */
    public static void set(BoardStatePayload payload) {
        Set<String> before = new HashSet<>(state.taken());
        if (!payload.nodes().equals(state.nodes()) || board == BoardDef.EMPTY) board = new BoardDef(12, payload.nodes());
        long now = Util.getMillis();
        if (!state.nodes().isEmpty()) for (String id : payload.taken()) if (!before.contains(id)) FLASH.put(id, now);
        state = payload;
        steps = BoardView.steps(board, payload.taken(), payload.openRing());
        if (Minecraft.getInstance().screen instanceof SkillBoardScreen s) s.routeFor = null;
    }

    public static BoardStatePayload state() {
        return state;
    }

    @Override
    protected void init() {
        super.init();
        PacketDistributor.sendToServer(new BoardActionPayload(""));
        addRenderableWidget(new MmmoButton(panel.right() - PAD - 40, panel.y() + 5, 40, 13, Component.translatable("mmmo.passive.back"),
                () -> Minecraft.getInstance().setScreen(new com.mmmo.client.ui.menu.MenuScreen(com.mmmo.client.ui.menu.MenuScreen.Tab.STATUS))));
        addRenderableWidget(new MmmoButton(panel.right() - PAD - 40 - 4 - 48, panel.y() + 5, 48, 13, Component.translatable("board.mmmo.center"), this::recenter));
        // 獣の血(2026-12-08): 押して選んだら、横の欄の下に獣を選ぶボタン(選ぶと取る)
        if (beastPick()) {
            Rect sr = sideRect();
            int bw = (sr.w() - 4 - BEAST_GAP) / 2, by = sr.bottom() - 2 * BEAST_H - BEAST_GAP;
            com.mmmo.desaria.morph.MorphKind[] kinds = com.mmmo.desaria.morph.MorphKind.values();
            for (int k = 0; k < kinds.length; k++) {
                String beast = kinds[k].id;
                addRenderableWidget(new MmmoButton(sr.x() + (k % 2) * (bw + BEAST_GAP), by + (k / 2) * (BEAST_H + BEAST_GAP), bw, BEAST_H,
                        Component.translatable("desaria.mmmo.morph." + beast), () -> {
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
        return Math.min(SIDE_MAX, (int) (panel.w() * 0.34));
    }

    private Rect map() {
        return new Rect(panel.x() + PAD, panel.y() + TOP, panel.w() - PAD * 2 - GAP - side(), panel.h() - TOP - BOTTOM);
    }

    private Rect sideRect() {
        Rect m = map();
        return new Rect(m.right() + GAP, m.y(), side(), m.h());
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

    /** マスの大きさ(半径)。 */
    private double radius(BoardDef.Node n) {
        return switch (n.kind()) {
            case BoardDef.STAT -> Math.max(1.0, zoom * 0.30);
            case BoardDef.PASSIVE -> Math.max(2.2, zoom * 0.56);
            case BoardDef.KEYSTONE -> Math.max(3.0, zoom * 0.86);
            case BoardDef.START -> Math.max(2.6, zoom * 0.66);
            case BoardDef.UNIQUE -> Math.max(2.2, zoom * 0.5);
            default -> Math.max(1.0, zoom * 0.34);
        };
    }

    private static double pulse() {
        return 0.5 + 0.5 * Math.sin(Util.getMillis() / 1000.0 * Math.PI * 1.6);
    }

    // ---- 描く

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        BoardStatePayload st = state;
        Set<String> taken = new HashSet<>(st.taken());
        if (!centered && !st.nodes().isEmpty()) {
            centered = true;
            recenter();
        }
        Rect m = map();
        BoardDef.Node hover = m.contains(mouseX, mouseY) ? nodeAt(mouseX, mouseY) : null;
        BoardDef.Node focus = hover != null ? hover : selected != null ? board.node(selected) : null;
        updateRoute(focus, taken);

        drawRings(g, st);
        g.fill(m.x(), m.y(), m.right(), m.bottom(), MAP_BG);
        g.enableScissor(m.x(), m.y(), m.right(), m.bottom());
        drawGuides(g, st);
        drawLinks(g, taken);
        drawRoute(g, taken);
        // 小さい物から描く(大きな目当てが上に乗る)
        for (int pass = 0; pass < 3; pass++) for (BoardDef.Node n : st.nodes()) {
            int layer = BoardDef.STAT.equals(n.kind()) || BoardDef.PATH.equals(n.kind()) ? 0 : BoardDef.PASSIVE.equals(n.kind()) || BoardDef.UNIQUE.equals(n.kind()) ? 1 : 2;
            if (layer != pass) continue;
            double x = px(n), y = py(n), rr = radius(n) + 4;
            if (x < m.x() - rr || x > m.right() + rr || y < m.y() - rr || y > m.bottom() + rr) continue;
            drawNode(g, n, look(n, taken), x, y);
        }
        if (focus != null) {
            double r = radius(focus) + 3;
            BoardDraw.ring(g, px(focus), py(focus), r + 1, 1.2, focus.id().equals(armed) ? 0xFFFFE070 : 0xFFFFFFFF);
        }
        drawFlashes(g);
        drawLabels(g, st);
        g.disableScissor();
        drawSide(g, st, taken, focus);
        drawLegend(g);
    }

    /** 上の行: 開いた輪(内・中・外)。 */
    private void drawRings(GuiGraphics g, BoardStatePayload st) {
        int x = panel.x() + PAD, y = panel.y() + 24;
        String head = Component.translatable("board.mmmo.ring_head").getString();
        g.drawString(font, head, x, y, UiTheme.TEXT_DIM, false);
        x += font.width(head) + 6;
        for (int ring = 1; ring <= 3; ring++) {
            boolean open = ring <= st.openRing();
            String name = Component.translatable("board.mmmo.ring_short." + ring).getString();
            BoardDraw.diamond(g, x + 3, y + 4, 3.5, open ? 0xFFB07A20 : 0xFFB8A888);
            if (!open) BoardDraw.diamond(g, x + 3, y + 4, 2, 0xFFF4EAD2);
            x += 9;
            g.drawString(font, name, x, y, open ? UiTheme.TEXT : UiTheme.TEXT_DISABLED, false);
            x += font.width(name) + 8;
        }
    }

    /** 区画の境の線と、輪の境の六角の点線。 */
    private void drawGuides(GuiGraphics g, BoardStatePayload st) {
        double cx = px(0, 0), cy = py(0, 0);
        for (int k = 0; k < 6; k++) {   // 区画の境は六角の角の向き
            int[] c = corner(k, R);
            double s = RING_EDGE[3] / R;
            BoardDraw.line(g, cx + (px(c[0], c[1]) - cx) * 0.14, cy + (py(c[0], c[1]) - cy) * 0.14, cx + (px(c[0], c[1]) - cx) * s, cy + (py(c[0], c[1]) - cy) * s, 1, LINE, 3);
        }
        for (int ring = 1; ring <= 3; ring++) {
            double rad = RING_EDGE[ring];
            boolean locked = ring > st.openRing();
            int col = locked ? 0x40E06050 : 0x38FFFFFF;
            for (int k = 0; k < 6; k++) {
                int[] a = corner(k, R), b = corner((k + 1) % 6, R);
                double s = rad / R;
                BoardDraw.line(g, cx + (px(a[0], a[1]) - cx) * s, cy + (py(a[0], a[1]) - cy) * s, cx + (px(b[0], b[1]) - cx) * s, cy + (py(b[0], b[1]) - cy) * s, 1, col, ring == 3 ? 0 : 2);
            }
        }
    }

    /** 六角の角のマス(k = 0 右から時計回り、距離 d)。 */
    private static int[] corner(int k, int d) {
        return switch (k) {
            case 0 -> new int[] {d, 0};
            case 1 -> new int[] {0, d};
            case 2 -> new int[] {-d, d};
            case 3 -> new int[] {-d, 0};
            case 4 -> new int[] {0, -d};
            default -> new int[] {d, -d};
        };
    }

    /** 取ったマスどうしを金の線で、取ったマスから取れるマスへ細い線で繋ぐ。 */
    private void drawLinks(GuiGraphics g, Set<String> taken) {
        int w = zoom >= 10 ? 3 : 2;
        for (String id : taken) {
            BoardDef.Node a = board.node(id);
            if (a == null) continue;
            for (BoardDef.Node b : board.neighbors(a)) {
                if (taken.contains(b.id())) {
                    if (a.id().compareTo(b.id()) < 0) BoardDraw.line(g, px(a), py(a), px(b), py(b), w, LINK, 0);
                } else if (b.ring() <= state.openRing()) {
                    BoardDraw.line(g, px(a), py(a), px(b), py(b), 1, 0x50FFFFFF, 0);
                }
            }
        }
    }

    private void updateRoute(@Nullable BoardDef.Node focus, Set<String> taken) {
        String id = focus == null ? null : focus.id();
        if (java.util.Objects.equals(id, routeFor)) return;
        routeFor = id;
        route = focus == null ? List.of() : BoardView.route(board, taken, state.openRing(), focus.id());
    }

    /** 選んだ遠いマスまでの一番近い道(点線)。 */
    private void drawRoute(GuiGraphics g, Set<String> taken) {
        if (route.size() < 2) return;
        BoardDef.Node prev = null;
        for (BoardDef.Node n : board.neighbors(route.get(0))) if (taken.contains(n.id())) prev = n;
        for (BoardDef.Node n : route) {
            if (prev != null) BoardDraw.line(g, px(prev), py(prev), px(n), py(n), 2, ROUTE, 3);
            prev = n;
        }
    }

    private void drawNode(GuiGraphics g, BoardDef.Node n, Look lk, double x, double y) {
        int c = baseColor(n);
        double r = radius(n);
        int pulseA = (int) (120 + 135 * pulse());
        double gap = Math.max(1.0, zoom * 0.24);   // 取れる印の縁とマスの間(拡大に合わせる)
        int gem = lordColor(n.stone(), BoardDef.KEYSTONE.equals(n.kind()) ? KEYSTONE : GOLD);   // 中の宝石 = 払う魂石の色(2026-12-07)
        switch (n.kind()) {
            case BoardDef.STAT, BoardDef.PATH -> {
                switch (lk) {
                    case TAKEN -> {
                        BoardDraw.disc(g, x, y, r + 1, 0xFF0C0C10);
                        BoardDraw.disc(g, x, y, r, BoardDraw.shade(c, 1.1, 255));
                    }
                    case OPEN -> {
                        BoardDraw.ring(g, x, y, r + gap, 1.1, (pulseA << 24) | 0xFFFFFF);
                        BoardDraw.disc(g, x, y, r, BoardDraw.shade(c, 0.85, 255));
                    }
                    case NEXT_SHORT -> {
                        BoardDraw.ring(g, x, y, r + gap * 0.8, 1, 0xFF6E6E7A);
                        BoardDraw.disc(g, x, y, r, BoardDraw.shade(c, 0.5, 255));
                    }
                    case FAR -> {
                        int d = steps.getOrDefault(n.id(), BoardView.UNREACHED);
                        if (d <= BoardView.FOG_STEPS) BoardDraw.disc(g, x, y, r * 0.8, BoardDraw.shade(c, 0.42, 255));
                        else if (zoom >= 7) BoardDraw.disc(g, x, y, Math.max(1, r * 0.4), BoardDraw.shade(c, 0.36, 200));
                    }
                    case LOCKED -> {
                        if (zoom >= 7) BoardDraw.disc(g, x, y, 1, 0x30FFFFFF);
                    }
                }
            }
            case BoardDef.PASSIVE -> {
                double t = Math.max(1, r * 0.24);
                switch (lk) {
                    case TAKEN -> {
                        BoardDraw.ring(g, x, y, r + 2.5, 1.5, 0x50F0C860);
                        BoardDraw.disc(g, x, y, r, 0xFF2A1E0C);
                        BoardDraw.ring(g, x, y, r, t, BoardDraw.shade(GOLD, 1.15, 255));
                        BoardDraw.disc(g, x, y, r * 0.46, BoardDraw.shade(gem, 1.15, 255));
                    }
                    case OPEN, NEXT_SHORT -> {
                        if (lk == Look.OPEN) BoardDraw.ring(g, x, y, r + gap * 1.1, 1.2, (pulseA << 24) | 0xFFFFFF);
                        else BoardDraw.ring(g, x, y, r + gap * 0.9, 1, 0xFF6E6E7A);
                        BoardDraw.disc(g, x, y, r, 0xFF1E1A14);
                        BoardDraw.ring(g, x, y, r, t, BoardDraw.shade(GOLD, lk == Look.OPEN ? 0.95 : 0.6, 255));
                        BoardDraw.disc(g, x, y, r * 0.4, BoardDraw.shade(gem, lk == Look.OPEN ? 0.9 : 0.5, 255));
                    }
                    case FAR -> {
                        BoardDraw.disc(g, x, y, r, 0xFF18161A);
                        BoardDraw.ring(g, x, y, r, t, BoardDraw.shade(GOLD, 0.4, 255));
                        BoardDraw.disc(g, x, y, r * 0.34, BoardDraw.shade(gem, 0.4, 255));
                    }
                    case LOCKED -> BoardDraw.ring(g, x, y, r * 0.85, 1, 0x50C8B490);
                }
            }
            case BoardDef.KEYSTONE -> {
                double t = Math.max(1.2, r * 0.2);
                switch (lk) {
                    case TAKEN -> {
                        BoardDraw.diamondEdge(g, x, y, r + 3, 1.5, 0x60F08060);
                        BoardDraw.diamond(g, x, y, r, 0xFF2A120C);
                        BoardDraw.diamondEdge(g, x, y, r, t, BoardDraw.shade(KEYSTONE, 1.15, 255));
                        BoardDraw.diamond(g, x, y, r * 0.46, BoardDraw.shade(gem, 1.15, 255));
                    }
                    case OPEN, NEXT_SHORT -> {
                        if (lk == Look.OPEN) BoardDraw.diamondEdge(g, x, y, r + 3, 1.2, (pulseA << 24) | 0xFFFFFF);
                        else BoardDraw.diamondEdge(g, x, y, r + 2.5, 1, 0xFF6E6E7A);
                        BoardDraw.diamond(g, x, y, r, 0xFF1E1410);
                        BoardDraw.diamondEdge(g, x, y, r, t, BoardDraw.shade(KEYSTONE, lk == Look.OPEN ? 0.95 : 0.6, 255));
                        BoardDraw.diamond(g, x, y, r * 0.4, BoardDraw.shade(gem, lk == Look.OPEN ? 0.9 : 0.5, 255));
                    }
                    case FAR -> {
                        BoardDraw.diamond(g, x, y, r, 0xFF18141A);
                        BoardDraw.diamondEdge(g, x, y, r, t, BoardDraw.shade(KEYSTONE, 0.5, 255));
                        BoardDraw.diamond(g, x, y, r * 0.34, BoardDraw.shade(gem, 0.4, 255));
                    }
                    case LOCKED -> BoardDraw.diamondEdge(g, x, y, r * 0.85, 1, 0x50D09080);
                }
            }
            case BoardDef.UNIQUE -> {   // 固有の筋: 職の色の縁の四角(2026-12-07)
                int cc = CLASS_COLOR.getOrDefault(SECTORS.get(Math.max(0, BoardView.sector(n.q(), n.r()))), 0xC8C8C8);
                double h = r * 0.9;
                int x0 = (int) Math.round(x - h), y0 = (int) Math.round(y - h), x1 = (int) Math.round(x + h), y1 = (int) Math.round(y + h);
                int t = Math.max(1, (int) Math.round(r * 0.22));
                double k = lk == Look.TAKEN ? 1.1 : lk == Look.OPEN ? 0.95 : lk == Look.NEXT_SHORT ? 0.6 : lk == Look.FAR ? 0.42 : 0.25;
                if (lk == Look.LOCKED) {   // 閉じた輪: 小さく薄い点だけ(遠目に雑音にならないように)
                    if (zoom >= 7) g.fill((int) Math.round(x) - 1, (int) Math.round(y) - 1, (int) Math.round(x) + 1, (int) Math.round(y) + 1, 0x40C8C8C8);
                    break;
                }
                if (lk == Look.OPEN) g.fill(x0 - (int) gap, y0 - (int) gap, x1 + (int) gap, y1 + (int) gap, (pulseA / 2 << 24) | 0xFFFFFF);
                g.fill(x0, y0, x1, y1, BoardDraw.shade(cc, k, 255));
                g.fill(x0 + t, y0 + t, x1 - t, y1 - t, 0xFF16141C);
                int ins = Math.max(t + 1, (int) Math.round(h * 0.55));
                g.fill(x0 + ins, y0 + ins, x1 - ins, y1 - ins, BoardDraw.shade(gem, k, 255));
            }
            case BoardDef.START -> {
                boolean mine = n.value().equals(state.classId());
                if (mine) BoardDraw.ring(g, x, y, r + 3, 1.5, 0xC0FFFFFF);
                BoardDraw.disc(g, x, y, r, 0xFF101014);
                BoardDraw.ring(g, x, y, r, Math.max(1, r * 0.25), BoardDraw.shade(c, mine ? 1.1 : 0.55, 255));
                BoardDraw.disc(g, x, y, r * 0.4, BoardDraw.shade(c, mine ? 1.1 : 0.45, 255));
            }
            default -> { }
        }
    }

    /** 取った時: マスから輪が広がる。 */
    private void drawFlashes(GuiGraphics g) {
        long now = Util.getMillis();
        FLASH.entrySet().removeIf(e -> now - e.getValue() > FLASH_MS);
        for (Map.Entry<String, Long> e : FLASH.entrySet()) {
            BoardDef.Node n = board.node(e.getKey());
            if (n == null) continue;
            double t = (now - e.getValue()) / (double) FLASH_MS;
            double r = radius(n) + 2 + t * zoom * 1.3;
            BoardDraw.ring(g, px(n), py(n), r, 1.5, ((int) (230 * (1 - t)) << 24) | (stoneNode(n) ? 0xFFE6A0 : 0xFFFFFF));
        }
    }

    /** 区画の名前(盤の外側)と、次に開く輪の条件。 */
    private void drawLabels(GuiGraphics g, BoardStatePayload st) {
        Rect m = map();
        double cx = px(0, 0), cy = py(0, 0);
        for (int k = 0; k < 6; k++) {
            double ang = Math.toRadians(-90 + 60 * k), dist = zoom * 1.5 * (R + 0.2);
            int x = (int) Math.round(cx + Math.cos(ang) * dist * 1.12), y = (int) Math.round(cy + Math.sin(ang) * dist) - 4;
            String name = Component.translatable("class.mmmo." + SECTORS.get(k)).getString();
            boolean mine = SECTORS.get(k).equals(st.classId());
            int col = BoardDraw.shade(CLASS_COLOR.get(SECTORS.get(k)), mine ? 1.0 : 0.7, 255);
            g.drawString(font, name, x - font.width(name) / 2, y, col, true);
        }
        int next = st.openRing() + 1;
        if (next <= 3) {   // 盤の下の端に固める(拡大しても区画の名前やマスに重ならない)
            int y = m.bottom() - 12;
            List<String> lords = next == 2 ? com.mmmo.skillboard.SkillBoard.RING2_LORDS : com.mmmo.skillboard.SkillBoard.RING3_LORDS;
            String text = Component.translatable("board.mmmo.lock", Component.translatable("board.mmmo.ring_short." + next),
                    Component.translatable("entity.mmmo." + lords.get(0)), Component.translatable("entity.mmmo." + lords.get(1))).getString();
            text = UiText.fit(font, text, m.w() - 12);
            int w = font.width(text);
            int x = m.x() + 6;
            g.fill(m.x(), y - 3, m.right(), m.bottom(), 0xE0101016);
            g.drawString(font, text, x, y, 0xFFE89070, false);
        }
    }

    // ---- 横の欄

    private void drawSide(GuiGraphics g, BoardStatePayload st, Set<String> taken, @Nullable BoardDef.Node focus) {
        Rect s = sideRect();
        int x = s.x(), y = s.y(), w = s.w() - 4;
        // 持っている物: レベルの点と、6 体の魂石(輪の順に 2 つずつ。2026-12-07)
        g.fill(x, y, x + w, y + 36, 0x24000000);
        BoardDraw.disc(g, x + 7, y + 7, 3, 0xFF000000 | STAT_COLOR.get("str"));
        g.drawString(font, Component.translatable("board.mmmo.points"), x + 14, y + 3, UiTheme.TEXT_DIM, false);
        String pts = String.valueOf(st.points());
        g.drawString(font, pts, x + w - 4 - font.width(pts), y + 3, UiTheme.TEXT, false);
        int cw = w / 3;
        for (int k = 0; k < com.mmmo.skillboard.LordStones.LORDS.size(); k++) {
            int cx = x + (k / 2) * cw, cy = y + 15 + (k % 2) * 10;
            boolean open = k / 2 + 1 <= st.openRing();
            BoardDraw.diamond(g, cx + 5, cy + 4, 3.5, BoardDraw.shade(LORD_COLOR.get(k), open ? 1.0 : 0.5, 255));
            int v = k < st.lordStones().size() ? st.lordStones().get(k) : 0;
            g.drawString(font, UiText.fit(font, String.valueOf(v), cw - 14), cx + 11, cy, open ? UiTheme.TEXT : UiTheme.TEXT_DISABLED, false);
        }
        y += 42;
        // 選んだマス(中身を先に描き、合計は残りの場所に入る時だけ)
        int totalsH = 12 + 10 * 4 + 2;
        int cardBottom = beastPick() ? s.bottom() - 2 * BEAST_H - BEAST_GAP - 14 : s.bottom();   // 獣を選ぶボタンに重ねない
        if (focus == null) {
            for (FormattedCharSequence line : UiText.split(font, Component.translatable("board.mmmo.none"), w)) {
                g.drawString(font, line, x, y, UiTheme.TEXT_DIM, false);
                y += 10;
            }
            y += 4;
            for (String part : Component.translatable("board.mmmo.hint").getString().split(" ・ ")) {
                g.drawString(font, UiText.fit(font, part, w), x, y, UiTheme.TEXT_DIM, false);
                y += 10;
            }
        } else {
            y = drawCard(g, focus, look(focus, taken), x, y, w, cardBottom);
        }
        // 獣の血の獣を選ぶ所(ボタンは init。合計の代わりに出す)
        if (beastPick()) {
            int by = s.bottom() - 2 * BEAST_H - BEAST_GAP - 12;
            if (y + 2 <= by) g.drawString(font, UiText.fit(font, Component.translatable("board.mmmo.beast.pick").getString(), w), x, by, UiTheme.TEXT_DONE, false);
            return;
        }
        // 取ったマスの合計(5 つのステータスを全部並べる = 色の見本も兼ねる)
        int ty = s.bottom() - totalsH;
        if (y + 4 > ty) return;
        g.fill(x, ty - 3, x + w, ty - 2, 0x40000000);
        g.drawString(font, Component.translatable("board.mmmo.totals"), x, ty, UiTheme.TEXT_DIM, false);
        ty += 12;
        Map<String, Integer> totals = BoardView.statTotals(board, taken);
        int colW = w / 2;
        for (int i = 0; i < STAT_ORDER.size(); i++) {
            String k = STAT_ORDER.get(i);
            int cx = x + (i % 2) * colW, cy = ty + (i / 2) * 10;
            BoardDraw.disc(g, cx + 3, cy + 4, 2.6, 0xFF000000 | STAT_COLOR.get(k));
            String t = UiText.fit(font, Component.translatable("stat.mmmo." + k).getString() + " +" + totals.getOrDefault(k, 0), colW - 10);
            g.drawString(font, t, cx + 9, cy, UiTheme.TEXT, false);
        }
        int passives = 0, keys = 0;
        for (String id : taken) {
            BoardDef.Node n = board.node(id);
            if (n == null) continue;
            if (BoardDef.PASSIVE.equals(n.kind())) passives++;
            if (BoardDef.KEYSTONE.equals(n.kind())) keys++;
        }
        g.drawString(font, UiText.fit(font, Component.translatable("board.mmmo.total_passive", passives).getString(), colW), x + colW, ty + 20, UiTheme.TEXT, false);
        g.drawString(font, UiText.fit(font, Component.translatable("board.mmmo.total_keystone", keys).getString(), w), x, ty + 30, UiTheme.TEXT, false);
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

    /** マスの中身(名前・種類・効き目・値段・状態・道)。描いた下の y を返す。 */
    private int drawCard(GuiGraphics g, BoardDef.Node n, Look lk, int x, int y, int w, int bottom) {
        Component[] text = text(n);
        Component name = text[0], desc = text[1];
        String kind = n.kind();

        // 種類の印と名前・種類(2 行)。その下は項目ごとに決まった行(依頼者 2026-12-08「もっと整然として」→ 右の欄を項目ごとの固定の行に)
        int c = baseColor(n);
        if (BoardDef.KEYSTONE.equals(kind)) BoardDraw.diamond(g, x + 4, y + 4, 4, 0xFF000000 | c);
        else if (BoardDef.PASSIVE.equals(kind)) BoardDraw.ring(g, x + 4, y + 4, 4, 1.5, 0xFF000000 | c);
        else BoardDraw.disc(g, x + 4, y + 4, 3, 0xFF000000 | c);
        g.drawString(font, UiText.fit(font, name.getString(), w - 12), x + 12, y, UiTheme.TITLE, false);
        g.drawString(font, Component.translatable("board.mmmo.kind." + kind), x + 12, y + 11, UiTheme.TEXT_DIM, false);
        int lw = 0;
        for (String k : ROWS) lw = Math.max(lw, font.width(Component.translatable("board.mmmo.row." + k)));
        lw += 6;
        int vx = x + lw, vw = w - lw, ry = y + 25;
        // 効果(EFFECT_LINES 行まで。入らない分は「…」)
        row(g, "effect", x, ry);
        List<FormattedCharSequence> lines = new java.util.ArrayList<>();
        if (desc == null) lines.add(Component.literal(DASH).getVisualOrderText());
        else {
            for (String part : desc.getString().split("\n")) lines.addAll(UiText.split(font, Component.literal(part), vw));
            if (lines.size() > EFFECT_LINES) lines = UiText.clamp(font, Component.literal(desc.getString().replace("\n", " ")), vw, EFFECT_LINES);
        }
        for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), vx, ry + i * 10, desc == null ? UiTheme.TEXT_DIM : UiTheme.TEXT, false);
        ry += EFFECT_LINES * 10 + 2;
        g.fill(x, ry, x + w, ry + 1, 0x30000000);
        ry += 4;
        boolean taken = lk == Look.TAKEN;
        // 点
        int pts = BoardDef.points(n);
        row(g, "points", x, ry);
        if (pts > 0) value(g, Component.translatable("board.mmmo.val.points", pts, state.points()).getString(), vx, ry, vw, taken || state.points() >= pts ? UiTheme.TEXT : BAD);
        else value(g, DASH, vx, ry, vw, UiTheme.TEXT_DIM);
        ry += ROW_H;
        // 石(魂石か強化石)
        row(g, "stone", x, ry);
        if (BoardDef.stoneKind(kind) && n.cost() > 0) {
            boolean ok = taken || (n.stone().isEmpty() ? state.stones() >= n.cost() : lordCount(n.stone()) >= n.cost());
            Component cost = n.stone().isEmpty() ? Component.translatable("board.mmmo.cost_stones", n.cost())
                    : Component.translatable("board.mmmo.cost_lord", Component.translatable("item.mmmo.soul_stone_" + n.stone()), n.cost(), lordCount(n.stone()));
            int sx = vx;
            if (!n.stone().isEmpty()) {
                BoardDraw.diamond(g, vx + 3, ry + 4, 3, 0xFF000000 | lordColor(n.stone(), GOLD));
                sx += 9;
            }
            value(g, cost.getString(), sx, ry, vw - (sx - vx), ok ? UiTheme.TEXT : BAD);
        } else value(g, DASH, vx, ry, vw, UiTheme.TEXT_DIM);
        ry += ROW_H;
        // 状態
        String stateKey = n.id().equals(armed) && lk == Look.OPEN ? "board.mmmo.confirm" : "board.mmmo.look." + lk.name().toLowerCase(java.util.Locale.ROOT);
        int stateCol = lk == Look.OPEN ? UiTheme.TEXT_DONE : lk == Look.TAKEN ? UiTheme.TEXT_DIM : UiTheme.TEXT_REPORT;
        row(g, "state", x, ry);
        value(g, Component.translatable(stateKey).getString(), vx, ry, vw, stateCol);
        ry += ROW_H;
        // 道のり(まだ隣でないマス)
        row(g, "route", x, ry);
        if (lk == Look.FAR && !route.isEmpty()) {
            int[] cost = BoardView.cost(route);
            value(g, Component.translatable("board.mmmo.route", route.size(), cost[0], cost[1]).getString(), vx, ry, vw, UiTheme.TEXT_DIM);
        } else value(g, DASH, vx, ry, vw, UiTheme.TEXT_DIM);
        ry += ROW_H;
        return ry;
    }

    /** 右の欄の項目の行(見出し・効果の行の数・1 行の高さ・足りない時の色・無い時の印)。 */
    private static final List<String> ROWS = List.of("effect", "points", "stone", "state", "route");
    private static final int EFFECT_LINES = 4, ROW_H = 11, BAD = 0xFFB02818;
    private static final String DASH = "—";

    private void row(GuiGraphics g, String key, int x, int y) {
        g.drawString(font, Component.translatable("board.mmmo.row." + key), x, y, UiTheme.TEXT_DIM, false);
    }

    private void value(GuiGraphics g, String text, int x, int y, int w, int color) {
        g.drawString(font, UiText.fit(font, text, w), x, y, color, false);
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

    /** 下の行: 形の見本と使い方。 */
    private void drawLegend(GuiGraphics g) {
        int x = panel.x() + PAD, y = panel.bottom() - BOTTOM + 6;
        BoardDraw.disc(g, x + 3, y + 4, 2.5, 0xFF7A6448);
        x += 9;
        String a = Component.translatable("board.mmmo.kind.stat").getString();
        g.drawString(font, a, x, y, UiTheme.TEXT_DIM, false);
        x += font.width(a) + 8;
        BoardDraw.ring(g, x + 4, y + 4, 4, 1.5, 0xFF000000 | 0xB07A20);
        x += 11;
        String b = Component.translatable("board.mmmo.kind.passive").getString();
        g.drawString(font, b, x, y, UiTheme.TEXT_DIM, false);
        x += font.width(b) + 8;
        BoardDraw.diamond(g, x + 4, y + 4, 4.5, 0xFF000000 | 0xC05030);
        x += 11;
        String c = Component.translatable("board.mmmo.kind.keystone").getString();
        g.drawString(font, c, x, y, UiTheme.TEXT_DIM, false);
        x += font.width(c) + 8;
        g.fill(x, y, x + 8, y + 8, 0xFF6E8CB8);
        g.fill(x + 2, y + 2, x + 6, y + 6, 0xFFF4EAD2);
        x += 11;
        String u = Component.translatable("board.mmmo.kind.unique").getString();
        g.drawString(font, u, x, y, UiTheme.TEXT_DIM, false);
        x += font.width(u) + 12;
        int right = panel.right() - PAD;
        String hint = Component.translatable("board.mmmo.hint").getString();
        if (font.width(hint) <= right - x) g.drawString(font, hint, right - font.width(hint), y, UiTheme.TEXT_DIM, false);   // 入らない時は横の欄に出す(drawSide)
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
