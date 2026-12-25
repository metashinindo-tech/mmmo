package com.mmmo.client.ui;

import com.mmmo.core.registry.ModSounds;
import com.mmmo.craft.CraftActionPayload;
import com.mmmo.craft.CraftPlan;
import com.mmmo.craft.CraftPreviewPayload;
import com.mmmo.craft.CraftStatePayload;
import com.mmmo.craft.MaterialDef;
import com.mmmo.ui.UiLayout.Rect;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 生産盤の画面(P4。Wynncraft 式: 依頼者の指示 2026-11-15)。左 = レシピ、真ん中 = 素材の枠(★)・作るレベル・材料の 6 枠(縦 3 × 横 2)と見込み、
 * 右 = 選んだ枠に置ける持っている素材。枠を押して選び、右の素材を押して置く(右クリックで外す)。盤が変わるたびにサーバーへ見込みを尋ね(PREVIEW)、
 * 「作る」で作る(CRAFT)。判定は全部サーバー。材料の枠には効き目(触媒の向きの分)を出し、触媒に乗せると掛かる枠を光らせる。
 */
public class CraftScreen extends MmmoScreen {

    /** 吹き出しの幅(文字の折り返し)。 */
    private static final int TIP_W = 200;
    private static final int W = 360, H = 240, PAD = 10, TOP = 24, LIST_TOP = 26, ROW_H = 18, LIST_W = 112, CELL = 24, GAP = 3, FOOT = 14;

    private CraftStatePayload state;
    private int recipe = -1, recipeScroll, matScroll, selected = 4;
    /** 作るレベル(0 = 自分のレベル)。 */
    private int chosenLevel;
    /** 盤(3×3 の 9 マス。メイン 1・サブ 1・材料 7 まで、置く場所は自由。依頼者の指示 2026-11-23)。 */
    private final String[] board = new String[CraftPlan.SIZE];
    private CraftPreviewPayload preview;
    private MmmoButton make;
    /** サブジョブにするボタンを 1 回押した(費用がある時はもう 1 回で決める)。 */
    private boolean subArmed;

    public CraftScreen(CraftStatePayload state) {
        super(Component.translatable("craft.mmmo.station." + state.line()), W, H);
        this.state = state;
        Arrays.fill(board, "");
        if (!state.recipes().isEmpty()) recipe = 0;
    }

    /** 状態が届いた時。開いていれば中身を更新し(持っていない素材は盤から外す)、無ければ開く。 */
    public static void show(CraftStatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof CraftScreen s && s.state.line().equals(p.line())) {
            s.state = p;
            s.subArmed = false;
            if (s.recipe >= p.recipes().size()) s.recipe = p.recipes().isEmpty() ? -1 : 0;
            for (int k = 0; k < CraftPlan.SIZE; k++) if (!s.board[k].isEmpty() && s.mat(s.board[k]) == null) s.board[k] = "";
            s.rebuildWidgets();
            s.ask();
        } else {
            CraftScreen s = new CraftScreen(p);
            mc.setScreen(s);
            s.ask();
        }
    }

    /** 見込みが届いた時。 */
    public static void preview(CraftPreviewPayload p) {
        if (Minecraft.getInstance().screen instanceof CraftScreen s && s.currentRecipe() != null && s.currentRecipe().id().equals(p.recipe())) {
            s.preview = p;
            if (p.crafted()) play(ModSounds.UI_CLICK.get());
            s.updateButton();
        }
    }

    private CraftStatePayload.Recipe currentRecipe() {
        return recipe >= 0 && recipe < state.recipes().size() ? state.recipes().get(recipe) : null;
    }

    private CraftStatePayload.Mat mat(String id) {
        for (CraftStatePayload.Mat m : state.mats()) if (m.id().equals(id)) return m;
        return null;
    }

    /** 盤で使う数(メインはレシピの数)。 */
    private int used(String id) {
        CraftStatePayload.Recipe r = currentRecipe();
        int n = 0;
        for (int k = 0; k < CraftPlan.SIZE; k++) if (board[k].equals(id)) n += k == mainAt() && r != null ? r.count() : 1;
        return n;
    }

    /** マスの素材の役目: 2 = メイン、1 = サブ、0 = 材料、−1 = 空き。メインはレシピの種類の最初の主の素材、サブはそれ以外の主の素材(サーバーの CraftPlan.grid と同じ)。 */
    private int roleAt(int k) {
        CraftStatePayload.Mat m = board[k].isEmpty() ? null : mat(board[k]);
        if (m == null) return -1;
        if (m.role() != MaterialDef.Role.MAIN.ordinal()) return 0;
        return k == mainAt() ? 2 : 1;
    }

    /** メインのマス(無ければ −1)。 */
    private int mainAt() {
        CraftStatePayload.Recipe r = currentRecipe();
        if (r == null) return -1;
        for (int k = 0; k < CraftPlan.SIZE; k++) {
            CraftStatePayload.Mat m = board[k].isEmpty() ? null : mat(board[k]);
            if (m != null && m.role() == MaterialDef.Role.MAIN.ordinal() && m.group().equals(r.group()) && (r.material().isEmpty() || board[k].startsWith(r.material() + "@"))) return k;
        }
        return -1;
    }

    private void ask() {
        CraftStatePayload.Recipe r = currentRecipe();
        preview = null;
        updateButton();
        if (r != null) PacketDistributor.sendToServer(new CraftActionPayload(CraftActionPayload.PREVIEW, r.id(), sent(), chosenLevel));
    }

    /** 送る盤(9 マス。主の素材は「ID@★」。Crafting.parse)。武器の速さは乱数(サーバーが決める)。 */
    private List<String> sent() {
        return new ArrayList<>(Arrays.asList(board));
    }

    /** 今のレシピが武器を作るか(攻撃速度を選べる)。 */
    private boolean weaponRecipe() {
        CraftStatePayload.Recipe r = currentRecipe();
        ResourceLocation id = r == null ? null : ResourceLocation.tryParse(r.result());
        return id != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id) instanceof com.mmmo.combat.weapon.WeaponItem;
    }

    private void updateButton() {
        if (make != null) make.active = preview != null && preview.problem() == CraftPlan.Problem.OK.ordinal();
    }

    // ---- 配置

    private Rect recipes() {
        int y = panel.y() + TOP + LIST_TOP;
        return new Rect(panel.x() + PAD, y, LIST_W, panel.bottom() - PAD - FOOT - y);
    }

    private Rect mats() {
        int y = panel.y() + TOP + LIST_TOP;
        return new Rect(panel.right() - PAD - LIST_W, y, LIST_W, panel.bottom() - PAD - FOOT - y);
    }

    private static final int GRID_W = CELL * CraftPlan.COLS + GAP * (CraftPlan.COLS - 1);

    private int gridX() {
        return panel.centerX() - GRID_W / 2 - 16;
    }

    /** 作るレベルの段(盤の上)。 */
    private int gridY() {
        return panel.y() + TOP + LIST_TOP - 4;
    }

    /** 3×3 のマス(左上から右へ、上から下へ)。上に作るレベルの段。 */
    private Rect cell(int k) {
        int y0 = gridY() + 18;
        return new Rect(gridX() + (k % CraftPlan.COLS) * (CELL + GAP), y0 + (k / CraftPlan.COLS) * (CELL + GAP), CELL, CELL);
    }

    private Rect resultCell() {
        Rect mid = cell(5);
        return new Rect(mid.right() + 14, mid.y() + 1, 22, 22);
    }

    private int belowGrid() {
        return cell(8).bottom() + 3;
    }

    /** 置いた素材の段(レベルの幅)。無ければ null。 */
    private int[] mainRange() {
        int at = mainAt();
        CraftStatePayload.Mat m = at < 0 ? null : mat(board[at]);
        return m == null ? null : new int[] {m.min(), Math.max(m.min(), m.max())};
    }

    /** 作るレベル(見えている値)。 */
    private int shownLevel() {
        int[] r = mainRange();
        int lv = chosenLevel > 0 ? chosenLevel : state.player();
        return r == null ? lv : Math.max(r[0], Math.min(r[1], lv));
    }

    /** 材料の枠ごとの効き目(触媒の向きの分。サーバーの CraftPlan と同じ式)。 */
    private double[] effects() {
        double[] eff = new double[CraftPlan.SIZE];
        Arrays.fill(eff, 1.0);
        for (int c = 0; c < CraftPlan.SIZE; c++) {
            CraftStatePayload.Mat m = board[c].isEmpty() ? null : mat(board[c]);
            if (m == null || m.role() != MaterialDef.Role.CATALYST.ordinal()) continue;
            for (int k = 0; k < CraftPlan.SIZE; k++) {
                CraftStatePayload.Mat t = board[k].isEmpty() ? null : mat(board[k]);
                if (t != null && t.role() == MaterialDef.Role.SUPPLEMENT.ordinal() && CraftPlan.affects(m.pos(), c, k)) eff[k] += m.mult() - 1;
            }
        }
        return eff;
    }

    @Override
    protected void init() {
        super.init();
        // 作るレベル(素材の幅の中で選ぶ。Wynncraft の作る幅)
        addRenderableWidget(new MmmoButton(gridX(), gridY(), 13, 14, Component.literal("-"), () -> stepLevel(-1)));
        addRenderableWidget(new MmmoButton(gridX() + GRID_W - 13, gridY(), 13, 14, Component.literal("+"), () -> stepLevel(1)));
        // 作る武器の攻撃速度は乱数(Wynncraft と同じ。選べない。2026-11-16)。見込みの枠の下に「速さ: 乱数」
        if (weaponRecipe()) {
            Rect res = resultCell();
            addRenderableWidget(new MmmoButton(res.x() - 4, cell(8).y() + 5, 30, 14, Component.translatable("mmmo.craft.speed.random"), () -> { }));
        }
        int y = belowGrid() + 24;
        make = addRenderableWidget(new MmmoButton(panel.centerX() - 40, y, 80, 18, Component.translatable("mmmo.craft.make"), () -> {
            CraftStatePayload.Recipe r = currentRecipe();
            if (r != null) PacketDistributor.sendToServer(new CraftActionPayload(CraftActionPayload.CRAFT, r.id(), sent(), chosenLevel));
        }));
        updateButton();
        // サブジョブ(依頼者の決定 2026-11-14): この系統を選ぶ。今のサブジョブなら印だけ
        if (!state.line().equals(state.sub())) {
            Component label = subArmed ? Component.translatable("mmmo.craft.sub_confirm")
                    : state.subCost() > 0 ? Component.translatable("mmmo.craft.sub_paid", state.subCost()) : Component.translatable("mmmo.craft.sub_free");
            // 幅は文字に合わせ、真ん中の熟練の文字の手前まで(2026-11-26: 96 で切っていて文字が枠いっぱいだった)
            Component prof = Component.translatable("mmmo.craft.prof", Component.translatable("craft.mmmo.line." + state.line()), state.level(),
                    state.need() > 0 ? state.into() + " / " + state.need() : "MAX");
            int room = panel.centerX() - font.width(prof) / 2 - 6 - (panel.x() + PAD);
            int w = Math.min(room, font.width(label) + 16);
            if (font.width(label) + 8 > w) label = Component.literal(com.mmmo.client.ui.UiText.fit(font, label.getString(), w - 8));
            addRenderableWidget(new MmmoButton(panel.x() + PAD, panel.y() + TOP - 3, w, 13, label, () -> {
                if (state.subCost() > 0 && !subArmed) {
                    subArmed = true;
                    rebuildWidgets();
                    return;
                }
                subArmed = false;
                PacketDistributor.sendToServer(new CraftActionPayload(CraftActionPayload.SUBJOB, "", List.of()));
            }));
        }
    }

    /** 作るレベルの幅を 1 つずつ動かす(Wynncraft のレシピの幅。2026-11-16)。 */
    private void stepLevel(int d) {
        int[] r = mainRange();
        if (r == null) return;
        List<int[]> all = CraftPlan.brackets(r[0], r[1]);
        int at = 0;
        int[] now = shownBracket();
        for (int k = 0; k < all.size(); k++) if (all.get(k)[0] == now[0]) at = k;
        chosenLevel = all.get(Math.max(0, Math.min(all.size() - 1, at + d)))[0];
        ask();
    }

    /** 見えている幅(選んでいなければ、自分のレベルが入る一番上の幅)。 */
    private int[] shownBracket() {
        int[] r = mainRange();
        if (r == null) return new int[] {Math.max(1, state.player()), Math.max(1, state.player())};
        List<int[]> all = CraftPlan.brackets(r[0], r[1]);
        for (int[] b : all) if (b[0] == chosenLevel) return b;
        int[] best = all.get(0);
        for (int[] b : all) if (b[0] <= state.player()) best = b;
        return best;
    }

    /** 選んだマスに置ける素材(メインとサブは他のマスに無い時だけ、材料は他のマスに 7 つ未満の時だけ。2026-11-23)。 */
    private List<CraftStatePayload.Mat> choices() {
        List<CraftStatePayload.Mat> out = new ArrayList<>();
        CraftStatePayload.Recipe r = currentRecipe();
        if (r == null) return out;
        boolean mainElse = false, secondElse = false;
        int ingElse = 0;
        for (int k = 0; k < CraftPlan.SIZE; k++) {
            if (k == selected) continue;
            int role = roleAt(k);
            if (role == 2) mainElse = true;
            else if (role == 1) secondElse = true;
            else if (role == 0) ingElse++;
        }
        int at = mainAt();
        CraftStatePayload.Mat first = at < 0 || at == selected ? null : mat(board[at]);
        for (CraftStatePayload.Mat m : state.mats()) {
            if (m.role() != MaterialDef.Role.MAIN.ordinal()) {
                if (ingElse < CraftPlan.MAX_ING) out.add(m);
                continue;
            }
            boolean asMain = m.group().equals(r.group()) && (r.material().isEmpty() || m.id().startsWith(r.material() + "@"));
            if (asMain && !mainElse) out.add(m);
            else if (m.group().equals(r.group2()) && !secondElse && (first == null || m.min() <= first.max())) out.add(m);   // サブ: 種類が合い、メインの幅より高くない
        }
        return out;
    }

    private static ItemStack icon(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(rl));
    }

    private static Component matName(CraftStatePayload.Mat m) {
        Component base = baseName(m);
        return m.role() == MaterialDef.Role.MAIN.ordinal() ? base.copy().append(" " + "★".repeat(m.tier())) : base;
    }

    private static Component baseName(CraftStatePayload.Mat m) {
        ResourceLocation id = ResourceLocation.tryParse(m.id().contains("@") ? m.id().substring(0, m.id().indexOf('@')) : m.id());
        String key = id == null ? "" : "craft.mmmo.material." + id.getPath();
        return net.minecraft.client.resources.language.I18n.exists(key) ? Component.translatable(key) : icon(m.icon()).getHoverName();
    }

    /** 材料の装備の行(「種類:下:上」を「,」で繋いだ物)。Wynncraft の材料と同じく「+1〜+3 敏捷」の形。 */
    private static void affixLines(List<Component> out, String text) {
        if (text.isEmpty()) return;
        for (String part : text.split(",")) {
            String[] f = part.split(":");
            if (f.length < 3) continue;
            com.mmmo.loot.AffixType type = null;
            for (com.mmmo.loot.AffixType t : com.mmmo.loot.AffixType.values()) if (t.getSerializedName().equals(f[0])) type = t;
            if (type == null) continue;
            double lo, hi;
            try {
                lo = Double.parseDouble(f[1]);
                hi = Double.parseDouble(f[2]);
            } catch (NumberFormatException e) {
                continue;
            }
            String range = affixText(type, lo).equals(affixText(type, hi)) ? affixText(type, lo) : affixText(type, lo) + "〜" + affixText(type, hi);
            out.add(Component.translatable(type.nameKey(), range).withStyle(hi < 0 ? net.minecraft.ChatFormatting.RED : net.minecraft.ChatFormatting.GREEN));
        }
    }

    /** 行の値の書き方(装備の吹き出しと同じ)。 */
    private static String affixText(com.mmmo.loot.AffixType type, double v) {
        return type == com.mmmo.loot.AffixType.CRIT_DAMAGE ? String.format("%+.2f", v)
                : type.scale() == com.mmmo.loot.AffixType.Scale.PCT ? (Math.abs(v) < 0.1 ? String.format("%+.1f%%", v * 100) : String.format("%+d%%", Math.round(v * 100)))
                : type.scale() == com.mmmo.loot.AffixType.Scale.TIER ? String.format("%+.1f", v) : String.format("%+.1f", v);
    }

    /** 要求の見出し(「筋力 7・防御 3」)。 */
    public static String reqLabel(String text) {
        StringBuilder b = new StringBuilder();
        for (String part : text.split(",")) {
            String[] f = part.split(":");
            if (f.length < 2) continue;
            if (b.length() > 0) b.append("・");
            b.append(Component.translatable("stat.mmmo." + f[0]).getString()).append(' ').append(f[1]);
        }
        return b.toString();
    }

    /** 材料の★(Wynncraft の [✫✫✫] と同じく、名前の後ろ)。 */
    private static String ingStars(int tier) {
        return " [" + "★".repeat(Math.max(0, Math.min(3, tier))) + "☆".repeat(3 - Math.max(0, Math.min(3, tier))) + "]";
    }

    /** 素材の説明の行(製作台の画面と、製作台の外のアイテムの説明 MaterialTooltip で使う)。 */
    public static List<Component> matTip(CraftStatePayload.Mat m) {
        List<Component> out = new ArrayList<>();
        MaterialDef.Role role = MaterialDef.Role.values()[Math.max(0, Math.min(2, m.role()))];
        // Wynncraft の材料の並び: 名前 [★] / 種類 / 行 / 耐久・効く時間 / 効き目 / 作れるレベル / 使える生産
        out.add(role == MaterialDef.Role.MAIN ? matName(m) : matName(m).copy().append(ingStars(m.tier())));
        out.add(Component.translatable(role.nameKey()).withStyle(net.minecraft.ChatFormatting.GOLD));
        switch (role) {
            case MAIN -> {
                out.add(Component.translatable("mmmo.craft.tip.main", Component.translatable("craft.mmmo.group." + m.group()), m.min(), m.max()));
                out.add(Component.translatable("mmmo.craft.tip.tier", "★".repeat(m.tier())));
            }
            case SUPPLEMENT -> {
                affixLines(out, m.affix());
                if (!m.buff().isEmpty()) out.add(Component.translatable("mmmo.craft.tip.buff", Component.translatable("craft.mmmo.buff." + m.buff())));
            }
            case CATALYST -> {
                affixLines(out, m.affix());
                out.add(Component.translatable("mmmo.craft.tip.eff", signedPct(m.mult() - 1), Component.translatable("mmmo.craft.pos." + m.pos())));
            }
        }
        if (role != MaterialDef.Role.MAIN && m.cost() != 0)
            out.add(Component.translatable(m.cost() > 0 ? "mmmo.craft.tip.cost" : "mmmo.craft.tip.restore", Math.round(Math.abs(m.cost()) * 100)).withStyle(net.minecraft.ChatFormatting.RED));
        if (role != MaterialDef.Role.MAIN) {
            if (!m.req().isEmpty()) out.add(Component.translatable("mmmo.craft.tip.req", reqLabel(m.req())).withStyle(net.minecraft.ChatFormatting.GOLD));
            // 使える物(Wynncraft の材料と同じく決まっている。2026-11-16)
            List<String> crafts = m.crafts().isEmpty() ? List.of() : Arrays.asList(m.crafts().split(","));
            for (String c : new String[] {"weapon", "armor", "accessory", "potion", "food"}) {
                boolean ok = crafts.isEmpty() || crafts.contains(c);
                out.add(Component.literal(ok ? " ✔ " : " ✖ ").append(Component.translatable("mmmo.craft.craft." + c))
                        .withStyle(ok ? net.minecraft.ChatFormatting.GRAY : net.minecraft.ChatFormatting.DARK_GRAY));
            }
        }
        out.add(Component.translatable("mmmo.craft.tip.owned", m.count()).withStyle(net.minecraft.ChatFormatting.GRAY));
        return out;
    }

    private static String signedPct(double v) {
        long p = Math.round(v * 100);
        return (p >= 0 ? "+" : "") + p + "%";
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 熟練と品質
        Component prof = Component.translatable("mmmo.craft.prof", Component.translatable("craft.mmmo.line." + state.line()), state.level(),
                state.need() > 0 ? state.into() + " / " + state.need() : "MAX");
        UiDraw.textCentered(g, font, prof, panel.centerX(), panel.y() + TOP, UiTheme.TEXT_DIM);
        // サブジョブの印(右上): サブジョブなら「サブジョブ」、違えば上限
        Component tag = state.line().equals(state.sub()) ? Component.translatable("mmmo.craft.sub_is") : Component.translatable("mmmo.craft.sub_cap", state.cap());
        g.drawString(font, tag, panel.right() - PAD - font.width(tag), panel.y() + TOP, state.line().equals(state.sub()) ? UiTheme.TEXT_DONE : UiTheme.TEXT_DISABLED, false);
        List<Component> tip = null;
        ItemStack tipStack = ItemStack.EMPTY;
        // レシピ
        Rect rl = recipes();
        g.drawString(font, Component.translatable("mmmo.craft.recipes"), rl.x(), rl.y() - 11, UiTheme.TITLE, false);
        int rows = Math.max(1, rl.h() / ROW_H);
        recipeScroll = Math.max(0, Math.min(recipeScroll, state.recipes().size() - rows));
        for (int k = 0; k < rows && recipeScroll + k < state.recipes().size(); k++) {
            int idx = recipeScroll + k;
            CraftStatePayload.Recipe r = state.recipes().get(idx);
            Rect row = new Rect(rl.x(), rl.y() + k * ROW_H, rl.w(), ROW_H - 2);
            boolean over = in(row, mouseX, mouseY);
            UiDraw.inset(g, row);
            if (idx == recipe) g.fill(row.x() + 1, row.y() + 1, row.right() - 1, row.bottom() - 1, UiTheme.PICK);
            else if (over) g.fill(row.x() + 1, row.y() + 1, row.right() - 1, row.bottom() - 1, UiTheme.HOVER);
            ItemStack st = icon(r.result());
            g.renderItem(st, row.x() + 1, row.y());
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, st.getHoverName().getString(), row.w() - 22), row.x() + 19, row.y() + 4, UiTheme.TEXT, false);
            if (over) {
                Component need = r.material().isEmpty() ? Component.translatable("craft.mmmo.group." + r.group()) : icon(r.material()).getHoverName();
                // メインの他にサブの素材も出す(依頼者の指示 2026-12-14「製作の時メインの他にサブ素材も記しといて」)
                tip = List.of(st.getHoverName(), Component.translatable("mmmo.craft.tip.recipe", need, r.count()),
                        Component.translatable("mmmo.craft.tip.recipe2", Component.translatable("craft.mmmo.group." + r.group2()), CraftPlan.SECOND_COUNT));
            }
        }
        // 盤
        CraftStatePayload.Recipe cur = currentRecipe();
        double[] eff = effects();
        // 乗せている触媒が掛かる枠
        int hoverCat = -1;
        for (int k = 0; k < CraftPlan.SIZE; k++) {
            CraftStatePayload.Mat m = board[k].isEmpty() ? null : mat(board[k]);
            if (m != null && m.role() == MaterialDef.Role.CATALYST.ordinal() && in(cell(k), mouseX, mouseY)) hoverCat = k;
        }
        for (int k = 0; k < CraftPlan.SIZE; k++) {
            Rect c = cell(k);
            UiDraw.inset(g, c);
            int role = roleAt(k);
            boolean main = role >= 1;
            int tint = role == 2 ? 0x50F0C040 : role == 1 ? 0x40E0A060 : role == 0 ? 0x404884E8 : 0x20808080;
            if (hoverCat >= 0 && CraftPlan.affects(mat(board[hoverCat]).pos(), hoverCat, k)) tint = 0x70B060E0;
            g.fill(c.x() + 1, c.y() + 1, c.right() - 1, c.bottom() - 1, tint);
            if (k == selected) {
                g.fill(c.x(), c.y(), c.right(), c.y() + 1, UiTheme.TITLE);
                g.fill(c.x(), c.bottom() - 1, c.right(), c.bottom(), UiTheme.TITLE);
                g.fill(c.x(), c.y(), c.x() + 1, c.bottom(), UiTheme.TITLE);
                g.fill(c.right() - 1, c.y(), c.right(), c.bottom(), UiTheme.TITLE);
            }
            CraftStatePayload.Mat m = board[k].isEmpty() ? null : mat(board[k]);
            if (m != null) {
                g.renderItem(icon(m.icon()), c.x() + 4, c.y() + 4);
                if (role == 2 && cur != null && cur.count() > 1)
                    g.drawString(font, "×" + cur.count(), c.right() - font.width("×" + cur.count()) - 1, c.bottom() - 9, UiTheme.TEXT, false);
                if (main) g.drawString(font, "★".repeat(m.tier()), c.x() + 1, c.y() + 1, 0xFFF0C040, true);
                // 補助の効き目(100% でない時)
                if (m.role() == MaterialDef.Role.SUPPLEMENT.ordinal() && Math.abs(eff[k] - 1) > 1e-6) {
                    String e = Math.round(eff[k] * 100) + "%";
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 200);
                    g.drawString(font, e, c.right() - font.width(e), c.bottom() - 8, eff[k] >= 1 ? 0xFF80FF80 : 0xFFFF8080, true);
                    g.pose().popPose();
                }
                if (in(c, mouseX, mouseY)) tip = matTip(m);
            } else if (in(c, mouseX, mouseY)) {
                tip = List.of(Component.translatable("mmmo.craft.slot.free"), Component.translatable("mmmo.craft.tip.slot.main"),
                        Component.translatable("mmmo.craft.tip.slot.second", cur == null ? "" : Component.translatable("craft.mmmo.group." + cur.group2()).getString()),
                        Component.translatable("mmmo.craft.tip.slot.supplement"), Component.translatable("mmmo.craft.tip.slot.catalyst"));
            }
        }
        // 作るレベル
        int[] br = shownBracket();
        String lv = br[0] == br[1] ? "Lv" + br[0] : Component.translatable("mmmo.craft.bracket", br[0], br[1]).getString();
        g.drawString(font, lv, gridX() + GRID_W / 2 - font.width(lv) / 2, gridY() + 3, UiTheme.TEXT, false);
        if (in(new Rect(gridX() + 14, gridY(), GRID_W - 28, 14), mouseX, mouseY)) tip = List.of(Component.translatable("mmmo.craft.tip.level"));
        // 見込み
        Rect res = resultCell();
        g.drawString(font, "→", res.x() - 10, res.y() + 7, UiTheme.TEXT_DIM, false);
        UiDraw.inset(g, res);
        if (preview != null && !preview.result().isEmpty()) {
            g.renderItem(preview.result(), res.x() + 3, res.y() + 3);
            if (in(res, mouseX, mouseY)) tipStack = preview.result();
        }
        int py = belowGrid();
        Component status = preview == null ? Component.empty()
                : preview.problem() == CraftPlan.Problem.OK.ordinal() ? Component.translatable("mmmo.craft.problem.ok")
                : Component.translatable(CraftPlan.Problem.values()[Math.max(0, Math.min(CraftPlan.Problem.values().length - 1, preview.problem()))].key());
        UiDraw.textCentered(g, font, status, panel.centerX(), py, preview != null && preview.problem() == 0 ? UiTheme.TEXT_DONE : UiTheme.TEXT_DIM);
        if (preview != null && !preview.result().isEmpty() && preview.cost() > 0) {
            boolean gear = cur != null && cur.kind().equals("gear");
            UiDraw.textCentered(g, font, Component.translatable(gear ? "mmmo.craft.cost.gear" : "mmmo.craft.cost.brew", Math.round(preview.cost() * 100)),
                    panel.centerX(), py + 10, UiTheme.TITLE);
        }
        // 素材
        Rect ml = mats();
        g.drawString(font, Component.translatable("mmmo.craft.slot.materials"), ml.x(), ml.y() - 11, UiTheme.TITLE, false);
        List<CraftStatePayload.Mat> list = choices();
        int mrows = Math.max(1, ml.h() / ROW_H);
        matScroll = Math.max(0, Math.min(matScroll, list.size() - mrows));
        if (list.isEmpty()) UiDraw.textCentered(g, font, Component.translatable("mmmo.craft.no_material"), ml.centerX(), ml.y() + 6, UiTheme.TEXT_DIM);
        for (int k = 0; k < mrows && matScroll + k < list.size(); k++) {
            CraftStatePayload.Mat m = list.get(matScroll + k);
            Rect row = new Rect(ml.x(), ml.y() + k * ROW_H, ml.w(), ROW_H - 2);
            boolean over = in(row, mouseX, mouseY);
            int left = Math.max(0, m.count() - used(m.id()));
            UiDraw.inset(g, row);
            if (over) g.fill(row.x() + 1, row.y() + 1, row.right() - 1, row.bottom() - 1, UiTheme.HOVER);
            g.renderItem(icon(m.icon()), row.x() + 1, row.y());
            String n = "×" + left;
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, matName(m).getString(), row.w() - 26 - font.width(n)), row.x() + 19, row.y() + 4, left > 0 ? UiTheme.TEXT : UiTheme.TEXT_DISABLED, false);
            g.drawString(font, n, row.right() - 3 - font.width(n), row.y() + 4, UiTheme.TEXT_DIM, false);
            if (over) tip = matTip(m);
        }
        if (!tipStack.isEmpty()) g.renderTooltip(font, tipStack, mouseX, mouseY);
        else if (tip != null) {
            // 行ごとに本作の折り返し(UiText)で折ってから出す(2026-11-26: バニラの折り返しで「る」だけの行ができていた)
            java.util.List<net.minecraft.util.FormattedCharSequence> lines = new java.util.ArrayList<>();
            for (Component c : tip) lines.addAll(com.mmmo.client.ui.UiText.split(font, c, TIP_W));
            g.renderTooltip(font, lines, mouseX, mouseY);
        }
    }

    private static boolean in(Rect r, double x, double y) {
        return x >= r.x() && x < r.right() && y >= r.y() && y < r.bottom();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        // 盤
        for (int k = 0; k < CraftPlan.SIZE; k++) {
            if (!in(cell(k), mouseX, mouseY)) continue;
            if (button == 1) {
                board[k] = "";
                ask();
            }
            selected = k;
            matScroll = 0;
            play(ModSounds.UI_CLICK.get());
            return true;
        }
        if (button != 0) return false;
        // レシピ
        Rect rl = recipes();
        if (in(rl, mouseX, mouseY)) {
            int idx = recipeScroll + (int) ((mouseY - rl.y()) / ROW_H);
            if (idx >= 0 && idx < state.recipes().size() && idx != recipe) {
                recipe = idx;
                CraftStatePayload.Recipe next = state.recipes().get(idx);
                // 次のレシピに合わない主の素材は外す(材料は残す)
                for (int k = 0; k < CraftPlan.SIZE; k++) {
                    CraftStatePayload.Mat m = board[k].isEmpty() ? null : mat(board[k]);
                    if (m == null || m.role() != MaterialDef.Role.MAIN.ordinal()) continue;
                    boolean fits = m.group().equals(next.group()) && (next.material().isEmpty() || board[k].startsWith(next.material() + "@")) || m.group().equals(next.group2());
                    if (!fits) board[k] = "";
                }
                rebuildWidgets();   // 武器かどうかで攻撃速度のボタンが変わる
                matScroll = 0;
                ask();
                play(ModSounds.UI_CLICK.get());
            }
            return true;
        }
        // 素材
        Rect ml = mats();
        if (in(ml, mouseX, mouseY)) {
            List<CraftStatePayload.Mat> list = choices();
            int idx = matScroll + (int) ((mouseY - ml.y()) / ROW_H);
            if (idx < 0 || idx >= list.size()) return true;
            CraftStatePayload.Mat m = list.get(idx);
            CraftStatePayload.Recipe r = currentRecipe();
            if (r == null) return true;
            board[selected] = m.id();      // 足りなくても置ける(見込みに「素材が足りない」が出る)
            // 次の空いたマスへ(左上から)
            for (int k = 0; k < CraftPlan.SIZE; k++) {
                if (board[k].isEmpty()) {
                    selected = k;
                    break;
                }
            }
            ask();
            play(ModSounds.UI_CLICK.get());
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int d = -(int) Math.signum(scrollY);
        if (in(recipes(), mouseX, mouseY)) recipeScroll = Math.max(0, recipeScroll + d);
        else matScroll = Math.max(0, matScroll + d);
        return true;
    }

    @Override
    public void removed() {
        PacketDistributor.sendToServer(new CraftActionPayload(CraftActionPayload.CLOSE, "", List.of()));
        super.removed();
    }
}
