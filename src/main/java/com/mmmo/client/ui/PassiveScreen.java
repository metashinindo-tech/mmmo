package com.mmmo.client.ui;

import com.mmmo.client.ClientPassives;
import com.mmmo.passive.PassiveActionPayload;
import com.mmmo.passive.PassiveDef;
import com.mmmo.passive.PassivePayload;
import com.mmmo.passive.Passives;
import com.mmmo.ui.UiLayout.Rect;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * パッシブの画面(依頼者の指示 2026-11-16)。左 = 付けた枠(通常 6・レア 2・隠れ 2。押すと外す)、右 = 覚えた物(種類の札と頁。押すと付ける)。
 * 判定はサーバー(PassiveActionPayload)。奇行は隠れの札に並ぶ。
 */
public class PassiveScreen extends MmmoScreen {

    private static final int W = 360, H = 236, ROW = 15, PER_PAGE = 9, PAD = 10;
    /** 左の欄(付けた枠)の 1 行。通常の枠が 8 になって 12 行が入るよう、右の一覧(ROW)より詰める(2026-11-23)。 */
    private static final int SLOT_ROW = 13;
    private static final String[] TIERS = {PassiveDef.NORMAL, PassiveDef.RARE, PassiveDef.HIDDEN};
    /** 今使える枠の数(通常の 7・8 枠目は依頼で開く。サーバーが送った数)。 */
    private static int slots(String tier) {
        return PassiveDef.NORMAL.equals(tier) ? ClientPassives.get().normalSlots() : Passives.SLOTS.get(tier);
    }

    /** 固有パッシブの札(クラスと上級職。付け外しは無い)。 */
    private static final String UNIQUE = "unique";
    /** スキルボードで取った物の札(パッシブ・ゲームチェンジャー・専用強化。見るだけ。依頼者 2026-12-08)。 */
    private static final String BOARD = "board";
    private final List<BoardHover> boardHovers = new ArrayList<>();
    private boolean boardAsked;

    private record BoardHover(Rect r, Component name, @org.jetbrains.annotations.Nullable Component desc) {}
    private String tab = PassiveDef.NORMAL;
    private int page;
    private final List<Hover> hovers = new ArrayList<>();

    private record Hover(Rect r, String id) {}

    public PassiveScreen() {
        super(Component.translatable("mmmo.passive.title"), W, H);
    }

    /** 届いた時に作り直す。 */
    public void refresh() {
        rebuildWidgets();
    }

    private static String tierOf(String id) {
        if (id.startsWith(Passives.QUIRK)) return PassiveDef.HIDDEN;
        return id.startsWith("normal_") ? PassiveDef.NORMAL : id.startsWith("rare_") ? PassiveDef.RARE : PassiveDef.HIDDEN;
    }

    private static Component name(String id) {
        return id.startsWith(Passives.QUIRK) ? Component.translatable("quirk.mmmo." + id.substring(Passives.QUIRK.length()))
                : Component.translatable(PassiveDef.nameKey(id));
    }

    private static Component desc(String id) {
        return id.startsWith(Passives.QUIRK) ? Component.translatable("quirk.mmmo." + id.substring(Passives.QUIRK.length()) + ".desc")
                : Component.translatable(PassiveDef.descKey(id));
    }

    private List<String> learned(String tier) {
        PassivePayload st = ClientPassives.get();
        List<String> out = new ArrayList<>();
        for (String id : st.learned()) if (tierOf(id).equals(tier)) out.add(id);
        java.util.Collections.sort(out);
        if (PassiveDef.HIDDEN.equals(tier)) for (String q : st.quirks()) out.add(Passives.QUIRK + q);
        return out;
    }

    private void send(String id) {
        PacketDistributor.sendToServer(new PassiveActionPayload(id));
    }

    @Override
    protected void init() {
        super.init();
        hovers.clear();
        boardHovers.clear();
        if (BOARD.equals(tab) && !boardAsked) {   // 盤の今を貰う(1 回だけ)
            boardAsked = true;
            PacketDistributor.sendToServer(new com.mmmo.skillboard.BoardActionPayload(""));
        }
        // 戻る(メニューのスキルの頁へ。依頼者の指示 2026-11-16)
        addRenderableWidget(new MmmoButton(panel.right() - PAD - 40, panel.y() + 5, 40, 13, Component.translatable("mmmo.passive.back"),
                () -> net.minecraft.client.Minecraft.getInstance().setScreen(new com.mmmo.client.ui.menu.MenuScreen(com.mmmo.client.ui.menu.MenuScreen.Tab.SKILLS))));
        PassivePayload st = ClientPassives.get();
        // 左: 付けた枠
        int x = panel.x() + PAD, y = panel.y() + 24, lw = 150;
        for (String tier : TIERS) {
            y += 12;
            int slots = slots(tier);
            List<String> on = new ArrayList<>();
            for (String id : st.equipped()) if (tierOf(id).equals(tier)) on.add(id);
            for (int k = 0; k < slots; k++) {
                if (k < on.size()) {
                    String id = on.get(k);
                    MmmoButton b = new MmmoButton(x, y, lw, SLOT_ROW - 1, Component.literal(UiText.fit(font, name(id).getString(), lw - 8)), () -> send(id));
                    addRenderableWidget(b);
                    hovers.add(new Hover(new Rect(x, y, lw, SLOT_ROW - 1), id));
                }
                y += SLOT_ROW;
            }
        }
        // 右: 札と覚えた物
        int rx = panel.x() + PAD + lw + 14, rw = panel.right() - PAD - rx, tx = rx;
        // 札: ノーマル・レア・隠れ・固有(クラスと上級職の固有パッシブ。見るだけ: 依頼者の指示 2026-11-22)
        int tw = (rw - 8) / 5;
        for (String tier : new String[] {TIERS[0], TIERS[1], TIERS[2], UNIQUE, BOARD}) {
            addRenderableWidget(new MmmoButton(tx, panel.y() + 22, tw, 13, Component.translatable("mmmo.passive.tier." + tier), () -> {
                tab = tier;
                page = 0;
                rebuildWidgets();
            })).style(MmmoButton.Style.TAB).active = !tab.equals(tier);
            tx += tw + 2;
        }
        if (UNIQUE.equals(tab)) return;
        if (BOARD.equals(tab)) {
            initBoard(rx, rw);
            return;
        }
        List<String> list = learned(tab);
        int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        int ly = panel.y() + 40;
        for (int k = page * PER_PAGE; k < Math.min(list.size(), (page + 1) * PER_PAGE); k++) {
            String id = list.get(k);
            boolean on = st.equipped().contains(id);
            Component label = Component.literal((on ? "✔ " : "") + UiText.fit(font, name(id).getString(), rw - 20));
            addRenderableWidget(new MmmoButton(rx, ly, rw, 13, label, () -> send(id)));
            hovers.add(new Hover(new Rect(rx, ly, rw, 13), id));
            ly += ROW;
        }
        if (pages > 1) {
            int by = panel.y() + 40 + PER_PAGE * ROW + 2;
            addRenderableWidget(new MmmoButton(rx, by, 20, 13, Component.literal("<"), () -> {
                page = Math.max(0, page - 1);
                rebuildWidgets();
            }));
            addRenderableWidget(new MmmoButton(rx + rw - 20, by, 20, 13, Component.literal(">"), () -> {
                page++;
                rebuildWidgets();
            }));
        }
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        PassivePayload st = ClientPassives.get();
        int x = panel.x() + PAD, y = panel.y() + 24;
        for (String tier : TIERS) {
            long used = st.equipped().stream().filter(id -> tierOf(id).equals(tier)).count();
            UiDraw.text(g, font, Component.translatable("mmmo.passive.slots", Component.translatable("mmmo.passive.tier." + tier), used, slots(tier)), x, y + 2, UiTheme.TEXT_DIM);
            y += 12;
            for (int k = (int) used; k < slots(tier); k++) UiDraw.text(g, font, Component.translatable("mmmo.passive.empty"), x + 4, y + k * SLOT_ROW + 2, UiTheme.TEXT_DIM);
            y += slots(tier) * SLOT_ROW;
        }
        if (UNIQUE.equals(tab)) {
            uniques(g);
            hoverTips(g, mouseX, mouseY);
            return;
        }
        if (BOARD.equals(tab)) {
            boardRows(g, mouseX, mouseY);
            return;
        }
        // 右: 頁
        List<String> list = learned(tab);
        int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        int rx = panel.x() + PAD + 150 + 14, rw = panel.right() - PAD - rx;
        if (pages > 1) UiDraw.text(g, font, Component.literal((page + 1) + " / " + pages), rx + rw / 2 - 10, panel.y() + 40 + PER_PAGE * ROW + 5, UiTheme.TEXT_DIM);
        UiDraw.text(g, font, Component.literal(UiText.fit(font, Component.translatable("mmmo.passive.hint").getString(), panel.w() - 2 * PAD)), panel.x() + PAD, panel.bottom() - 13, UiTheme.TEXT_DIM);
        hoverTips(g, mouseX, mouseY);
    }

    /** スキルボードで取った物(パッシブ → ゲームチェンジャー → 専用強化の順)。 */
    private static List<com.mmmo.skillboard.BoardDef.Node> boardTaken() {
        var board = com.mmmo.client.ui.SkillBoardScreen.board();
        List<com.mmmo.skillboard.BoardDef.Node> out = new ArrayList<>();
        for (String kind : new String[] {com.mmmo.skillboard.BoardDef.PASSIVE, com.mmmo.skillboard.BoardDef.KEYSTONE, com.mmmo.skillboard.BoardDef.UNIQUE})
            for (String id : com.mmmo.client.ui.SkillBoardScreen.state().taken()) {
                var n = board.node(id);
                if (n != null && kind.equals(n.kind())) out.add(n);
            }
        return out;
    }

    /** 「ボード」の札: 頁の送り(行は renderContent で描く)。 */
    private void initBoard(int rx, int rw) {
        List<com.mmmo.skillboard.BoardDef.Node> list = boardTaken();
        int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        int ly = panel.y() + 40;
        for (int k = page * PER_PAGE; k < Math.min(list.size(), (page + 1) * PER_PAGE); k++) {
            Component[] t = com.mmmo.client.ui.SkillBoardScreen.text(list.get(k));
            boardHovers.add(new BoardHover(new Rect(rx, ly, rw, 13), t[0], t[1]));
            ly += ROW;
        }
        if (pages > 1) {
            int by = panel.y() + 40 + PER_PAGE * ROW + 2;
            addRenderableWidget(new MmmoButton(rx, by, 20, 13, Component.literal("<"), () -> {
                page = Math.max(0, page - 1);
                rebuildWidgets();
            }));
            addRenderableWidget(new MmmoButton(rx + rw - 20, by, 20, 13, Component.literal(">"), () -> {
                page++;
                rebuildWidgets();
            }));
        }
    }

    /** 「ボード」の札の行: 種類の印(パッシブ = 金の輪、ゲームチェンジャー = 菱形、専用強化 = 四角)と名前。乗せると効き目。 */
    private void boardRows(GuiGraphics g, int mouseX, int mouseY) {
        List<com.mmmo.skillboard.BoardDef.Node> list = boardTaken();
        int rx = panel.x() + PAD + 150 + 14, rw = panel.right() - PAD - rx;
        if (list.isEmpty()) {
            int y = panel.y() + 42;
            for (FormattedCharSequence line : UiText.split(font, Component.translatable("mmmo.passive.board.none"), rw)) {
                g.drawString(font, line, rx, y, UiTheme.TEXT_DIM, false);
                y += 10;
            }
        }
        int first = page * PER_PAGE;
        for (int i = 0; i < boardHovers.size() && first + i < list.size(); i++) {
            BoardHover h = boardHovers.get(i);
            String kind = list.get(first + i).kind();
            int cx = h.r().x() + 5, cy = h.r().y() + 6;
            if (com.mmmo.skillboard.BoardDef.KEYSTONE.equals(kind)) BoardDraw.diamond(g, cx, cy, 4, 0xFFF07850);
            else if (com.mmmo.skillboard.BoardDef.PASSIVE.equals(kind)) BoardDraw.ring(g, cx, cy, 4, 1.5, 0xFFE2B04A);
            else {
                g.fill(cx - 4, cy - 4, cx + 4, cy + 4, 0xFF6E8CB8);
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xFFF4EAD2);
            }
            g.drawString(font, UiText.fit(font, h.name().getString(), rw - 14), h.r().x() + 13, h.r().y() + 2, UiTheme.TEXT, false);
        }
        int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        if (pages > 1) UiDraw.text(g, font, Component.literal((page + 1) + " / " + pages), rx + rw / 2 - 10, panel.y() + 40 + PER_PAGE * ROW + 5, UiTheme.TEXT_DIM);
        UiDraw.text(g, font, Component.literal(UiText.fit(font, Component.translatable("mmmo.passive.board.hint").getString(), panel.w() - 2 * PAD)), panel.x() + PAD, panel.bottom() - 13, UiTheme.TEXT_DIM);
        hoverTips(g, mouseX, mouseY);
        for (BoardHover h : boardHovers) {
            if (mouseX >= h.r().x() && mouseX < h.r().right() && mouseY >= h.r().y() && mouseY < h.r().bottom()) {
                List<FormattedCharSequence> tip = new ArrayList<>(UiText.split(font, h.name(), 200));
                if (h.desc() != null) tip.addAll(UiText.split(font, h.desc(), 200));
                g.renderTooltip(font, tip, mouseX, mouseY);
            }
        }
    }

    /** 固有の札: クラスの固有パッシブと、上級職の固有パッシブ(名前と説明。文は class.mmmo.<クラス>.trait / job.mmmo.<職>.trait)。 */
    private void uniques(GuiGraphics g) {
        var rpg = com.mmmo.client.ClientPlayerRpg.get();
        int rx = panel.x() + PAD + 150 + 14, rw = panel.right() - PAD - rx, y = panel.y() + 42, bottom = panel.bottom() - 4;
        if (rpg.classId().isEmpty()) {
            for (FormattedCharSequence line : UiText.split(font, Component.translatable("mmmo.passive.unique.no_class"), rw)) {
                g.drawString(font, line, rx, y, UiTheme.TEXT_DIM, false);
                y += 10;
            }
            return;
        }
        y = uniqueBlock(g, Component.translatable("mmmo.passive.unique.class", Component.translatable("class.mmmo." + rpg.classId())),
                Component.translatable("class.mmmo." + rpg.classId() + ".trait"), Component.translatable("class.mmmo." + rpg.classId() + ".trait.desc"), rx, y, rw, bottom);
        y += 6;
        if (rpg.job().isEmpty()) {
            for (FormattedCharSequence line : UiText.split(font, Component.translatable("mmmo.passive.unique.no_job"), rw)) {
                if (y + 9 > bottom) break;
                g.drawString(font, line, rx, y, UiTheme.TEXT_DIM, false);
                y += 10;
            }
        } else {
            uniqueBlock(g, Component.translatable("mmmo.passive.unique.job", Component.translatable("job.mmmo." + rpg.job())),
                    Component.translatable("job.mmmo." + rpg.job() + ".trait"), Component.translatable("job.mmmo." + rpg.job() + ".trait.desc"), rx, y, rw, bottom);
        }
    }

    /** 見出し(どこの固有か)・名前・説明(折り返し)。下の端を越える行は描かない。戻り値: 次の行の y。 */
    private int uniqueBlock(GuiGraphics g, Component head, Component name, Component desc, int x, int y, int w, int bottom) {
        UiDraw.text(g, font, Component.literal(UiText.fit(font, head.getString(), w)), x, y, UiTheme.TEXT_DIM);
        y += 11;
        UiDraw.text(g, font, Component.literal(UiText.fit(font, name.getString(), w)), x, y, UiTheme.TITLE);
        y += 11;
        for (FormattedCharSequence line : UiText.split(font, desc, w)) {
            if (y + 9 > bottom) break;
            g.drawString(font, line, x, y, UiTheme.TEXT, false);
            y += 10;
        }
        return y;
    }

    private void hoverTips(GuiGraphics g, int mouseX, int mouseY) {
        for (Hover h : hovers) {
            if (mouseX >= h.r().x() && mouseX < h.r().right() && mouseY >= h.r().y() && mouseY < h.r().bottom()) {
                List<FormattedCharSequence> tip = new ArrayList<>();
                tip.addAll(UiText.split(font, name(h.id()), 200));
                tip.addAll(UiText.split(font, desc(h.id()), 200));
                g.renderTooltip(font, tip, mouseX, mouseY);
            }
        }
    }
}
