package com.mmmo.client.ui.menu;

import com.mmmo.ui.ObliqueMap;

import com.mmmo.client.ClientPlayerRpg;
import com.mmmo.client.ClientQuests;
import com.mmmo.client.ClientSkillState;
import com.mmmo.client.input.MenuKeys;
import com.mmmo.client.input.SkillKeys;
import com.mmmo.client.ui.MmmoButton;
import com.mmmo.client.ui.MmmoScreen;
import com.mmmo.client.ui.QuestText;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.playerclass.AllocateStatPayload;
import com.mmmo.playerclass.PlayerRpgPayload;
import com.mmmo.playerclass.Stat;
import com.mmmo.quest.QuestSyncPayload;
import com.mmmo.skill.SkillStatePayload;
import com.mmmo.ui.UiLayout.Rect;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldMap;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import io.redspace.ironsspellbooks.player.ClientMagicData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 本作のメニュー(状態・依頼・地図・仲間・クランの 5 つの頁)。開いた頁のキーをもう一度押すと閉じる。
 * 仲間: パーティの顔ぶれ、届いた招待、誘える冒険者。送る合図は PartyActionPayload(判定はサーバー)。
 * 状態: クラス・レベル・経験値・ステータスの振り分け・能力値と、スキルの一覧(説明・キー・待ち時間)。依頼: 受けている依頼の説明と目標。
 * 送る合図はステータスの振り分け(AllocateStatPayload)だけ。判定はサーバー。
 * 地図: 全体地図(地形の式から描く)に、町・ダンジョン・狩場・依頼の目的地・自分の位置。
 */
public class MenuScreen extends MmmoScreen {

    public enum Tab { STATUS, SKILLS, QUESTS, MAP, PARTY, CLAN, DESARIA }

    /** 2026-11-24 作り直し(理論書): 外枠は石と鉄で縁が 18 画素、中身は縁の内側 PAD から。頁の切替は外枠の上の帯の下(TOP)。 */
    private static final int W = 400, H = 262, PAD = 20, TAB_W = 74, TAB_H = 18, TOP = 19, LINE = 11;
    /** 中の切替(まとめた頁の中の頁)の幅・高さ・位置(外枠の上の帯の上。見出しの板の左)。 */
    private static final int SUB_W = 70, SUB_H = 13, SUB_Y = 3;
    /** 見出しの鉄の板の高さと、文字の左右の余白。 */
    private static final int TITLE_PLATE_H = 18, TITLE_PLATE_PAD = 20;

    /**
     * 上の頁の切替(依頼者の指示 2026-11-17「タブの多さ」: 7 → 5)。状態とデザリア、仲間とクランは 1 つにまとめ、中の切替で選ぶ。
     * 頁(Tab)とキーの割り当て(MenuKeys)はそのまま。
     */
    public enum Group {
        HERO(com.mmmo.desaria.Desarias.ON ? new Tab[] {Tab.STATUS, Tab.DESARIA} : new Tab[] {Tab.STATUS}), SKILLS(Tab.SKILLS), QUESTS(Tab.QUESTS), MAP(Tab.MAP), FRIENDS(Tab.PARTY, Tab.CLAN);

        final Tab[] tabs;

        Group(Tab... tabs) {
            this.tabs = tabs;
        }

        public static Group of(Tab t) {
            for (Group g : values()) for (Tab x : g.tabs) if (x == t) return g;
            return HERO;
        }

        String key() {
            return tabs.length == 1 ? "mmmo.menu." + tabs[0].name().toLowerCase() : "mmmo.menu.group." + name().toLowerCase();
        }
    }
    /** 仲間の頁: 1 行の高さ、小さいボタンの幅、誘える冒険者を並べる数。 */
    private static final int PARTY_ROW = 15, PARTY_BTN = 30, PARTY_CANDIDATES = 7;
    /** 仲間の頁を作った時の、顔ぶれの版(変わったらボタンを作り直す)。 */
    private int partyStamp = -1;
    /** 依頼の頁(依頼者の指示 2026-11-17: やめる・勧められた依頼を受ける)。questTop = 一番上に見せる行、abandonArmed = やめるを一度押した依頼。 */
    private int questStamp = -1, questTop;
    private String abandonArmed = "";
    /** 依頼の検索・絞り込み・並べ替え(2026-11-25。理論書の便利機能)。開き直しても残す。 */
    private static String questQuery = "";
    private static com.mmmo.ui.QuestFilter.Show questShow = com.mmmo.ui.QuestFilter.Show.ALL;
    private static com.mmmo.ui.QuestFilter.Sort questSort = com.mmmo.ui.QuestFilter.Sort.DEFAULT;
    private net.minecraft.client.gui.components.EditBox questSearch;
    private boolean questSearchFocus;
    /** クランの頁: 作った時の状態の版と、名前の入力欄(入っていない時だけ)。 */
    private int clanStamp = -1;
    private net.minecraft.client.gui.components.EditBox clanName;
    /** デザリアの頁: 作った時の状態の版、名前の入力欄、1回押して選んだ願い・候補の番号(-1 = なし)、願いのボタン(カーソルを合わせた願いの注釈を出す)。 */
    private int desariaStamp = -1;
    private net.minecraft.client.gui.components.EditBox desariaName;
    private int wishArmed = -1, evolveArmed = -1, formArmed = -1;
    /** 進化で選ぶ新しい溜まる条件(Breaks.TRIGGERS の並びの番号。-1 = そのまま。2026-11-24)。 */
    private int evolveTrigger = -1;
    /** 型を選ぶ時の続き: 召喚型の種類を選ぶ段か。 */
    @org.jetbrains.annotations.Nullable
    private com.mmmo.desaria.Form subForm;
    /** 型を選ぶ表示にしているか(前の版で孵化した人が、頁のボタンから開く)。 */
    private boolean formPick;
    private final List<MmmoButton> wishButtons = new ArrayList<>();
    private static final int DES_LEFT = 152, DES_CAND_H = 30;

    /** スキルの頁: 作った時の割り当ての版、1回押した「忘れる」のスキル、覚えたスキルの頁、1 行の高さ、1 頁の行数、左の欄の幅。 */
    private int skillStamp = -1, skillPage;
    private String forgetArmed = "";
    /** スキルの頁の右の欄: false = 覚えたスキル、true = デザリアのスキル(アクティブとパッシブ)。 */
    private boolean skillDesaria = false;
    /** スキルの頁の右の欄で奇行スキルを出しているか(覚えたスキル → デザリア → 奇行 → 覚えたスキル の順に切り替え)。 */
    private boolean skillQuirks = false;
    private static final int SKILL_ROW = 20, SKILL_ROWS = 7, SKILL_LEFT = 132;

    /** 振り分けの「+」の大きさと、Shift を押している時に 1 回で振る点。 */
    private static final int PLUS = 11, SHIFT_POINTS = 5;
    /** スキルボードを開く押し札の幅(状態の頁の振り分けの下)。 */
    private static final int BOARD_BUTTON_W = 90;

    private Tab tab;
    private final List<MmmoButton> plus = new ArrayList<>();

    public MenuScreen(Tab tab) {
        super(Component.translatable("mmmo.menu.title"), W, H);
        this.tab = !com.mmmo.desaria.Desarias.ON && tab == Tab.DESARIA ? Tab.STATUS : tab;   // デザリアを止めている間(2026-12-08)
    }

    /** 文字の倍率の段(理論書「UI 文字倍率 1.0/1.25/1.5」)と、拡大した後の画面の最小(これより狭くなる倍率は縮める)。 */
    private static final double[] TEXT_SCALES = {1.0, 1.25, 1.5};
    private static final int SCALE_MIN_W = W + 2 * com.mmmo.ui.UiLayout.MARGIN, SCALE_MIN_H = 240;
    /** 今の倍率(メニュー全体を拡大する。座標は拡大した後の単位)。 */
    private double menuScale = 1.0;

    @Override
    protected void init() {
        // 文字の倍率: 画面の大きさを倍率で割った単位で組み、描く時に拡大する(2026-11-25)
        var win = minecraft.getWindow();
        menuScale = com.mmmo.ui.UiLayout.menuScale(win.getGuiScale(), win.getGuiScaledWidth(), win.getGuiScaledHeight(),
                com.mmmo.core.config.ClientConfig.MENU_TEXT_SCALE.get(), SCALE_MIN_W, SCALE_MIN_H);
        this.width = (int) (win.getGuiScaledWidth() / menuScale);
        this.height = (int) (win.getGuiScaledHeight() / menuScale);
        super.init();
        Group[] groups = Group.values();
        Group now = Group.of(tab);
        int tw = Math.min(TAB_W, (panel.w() - PAD * 2 - (groups.length - 1) * 3) / groups.length);
        int x = panel.centerX() - (groups.length * tw + (groups.length - 1) * 3) / 2;
        for (Group gr : groups) {
            addRenderableWidget(new MmmoButton(x, panel.y() + TOP, tw, TAB_H, Component.translatable(gr.key()), () -> {
                if (Group.of(tab) == gr) return;
                tab = gr.tabs[0];
                rebuildWidgets();
            }).style(MmmoButton.Style.MENU_TAB).selected(gr == now).hint(keyHint(com.mmmo.client.input.MenuKeys.of(gr.tabs[0]))));
            x += tw + 3;
        }
        // 目録(見出しの段の右。どの頁からも開ける。依頼者の指示 2026-11-22。中身はサーバーが作る: world/Catalog)
        int cw = font.width(Component.translatable("mmmo.menu.catalog")) + 12;
        addRenderableWidget(new MmmoButton(panel.right() - PAD - cw, panel.y() + SUB_Y, cw, SUB_H, Component.translatable("mmmo.menu.catalog"),
                () -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(com.mmmo.world.CatalogRequestPayload.INSTANCE)).style(MmmoButton.Style.MENU));
        // 文字の倍率(目録の左。押すたびに 1.0 → 1.25 → 1.5)
        double want = com.mmmo.core.config.ClientConfig.MENU_TEXT_SCALE.get();
        Component scaleText = Component.translatable("mmmo.menu.text_scale", want == Math.floor(want) ? String.valueOf((int) want) : String.valueOf(want));
        int zw = font.width(scaleText) + 12;
        addRenderableWidget(new MmmoButton(panel.right() - PAD - cw - 4 - zw, panel.y() + SUB_Y, zw, SUB_H, scaleText, () -> {
            int at = 0;
            for (int k = 0; k < TEXT_SCALES.length; k++) if (Math.abs(TEXT_SCALES[k] - want) < 1e-6) at = k;
            com.mmmo.core.config.ClientConfig.MENU_TEXT_SCALE.set(TEXT_SCALES[(at + 1) % TEXT_SCALES.length]);
            rebuildWidgets();
        }).style(MmmoButton.Style.MENU));
        // 称号の画面(冒険者の頁だけ。文字の倍率の左。2026-11-25)
        if (tab == Tab.STATUS) {
            Component tt = Component.translatable("mmmo.title.open");
            int tw2 = font.width(tt) + 12;
            addRenderableWidget(new MmmoButton(panel.right() - PAD - cw - 4 - zw - 4 - tw2, panel.y() + SUB_Y, tw2, SUB_H, tt,
                    () -> minecraft.setScreen(new com.mmmo.client.ui.TitleScreen())).style(MmmoButton.Style.MENU));
        }
        // まとめた頁の中の切替(見出しの段の左。中身の場所は今までのまま)
        if (now.tabs.length > 1) {
            int sx = panel.x() + PAD;
            int sw = Math.min(SUB_W, (panel.w() / 2 - PAD - 60) / now.tabs.length - 3);
            for (Tab t : now.tabs) {
                addRenderableWidget(new MmmoButton(sx, panel.y() + SUB_Y, sw, SUB_H, Component.translatable("mmmo.menu.sub." + t.name().toLowerCase()), () -> {
                    tab = t;
                    rebuildWidgets();
                }).style(MmmoButton.Style.MENU_TAB).selected(t == tab).hint(keyHint(com.mmmo.client.input.MenuKeys.of(t))));
                sx += sw + 3;
            }
        }
        partyStamp = com.mmmo.client.ClientParty.stamp();
        if (tab == Tab.PARTY) initParty();
        clanStamp = com.mmmo.client.ClientClan.stamp();
        clanName = null;
        questSearch = null;
        if (tab == Tab.CLAN) initClan();
        desariaStamp = com.mmmo.client.ClientDesaria.stamp();
        desariaName = null;
        wishButtons.clear();
        if (tab == Tab.DESARIA) initDesaria();
        skillStamp = com.mmmo.client.ClientSkillLoadout.stamp();
        if (tab == Tab.SKILLS) initSkills();
        questStamp = ClientQuests.stamp();
        if (tab == Tab.QUESTS) initQuests();
        if (tab != Tab.MAP) mapCentered = false;
        if (tab == Tab.MAP && mapUsable()) initMap();
        plus.clear();
        if (tab == Tab.STATUS) {
            Rect left = statusLeft(body());
            // 点はスキルボードで振る(2026-12-06。前の「+」は廃止)
            int by = statsY(body()) + SECTION_H + STAT_ROW * Stat.values().length + 1;
            plus.add(addRenderableWidget(new MmmoButton(left.x(), by, BOARD_BUTTON_W, 13, Component.translatable("board.mmmo.open"),
                    () -> net.minecraft.client.Minecraft.getInstance().setScreen(new com.mmmo.client.ui.SkillBoardScreen())).style(MmmoButton.Style.MENU)));
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (menuScale == 1.0) {
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }
        g.pose().pushPose();
        g.pose().scale((float) menuScale, (float) menuScale, 1F);
        super.render(g, (int) (mouseX / menuScale), (int) (mouseY / menuScale), partialTick);
        g.pose().popPose();
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return super.mouseReleased(mouseX / menuScale, mouseY / menuScale, button);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX / menuScale, mouseY / menuScale);
    }

    /** メニューのボタンは全部、金の板の見た目(2026-11-25: 状態の頁と揃える。切替のボタンは選んでいる時に宝石の印)。 */
    @Override
    protected <T extends net.minecraft.client.gui.components.events.GuiEventListener & net.minecraft.client.gui.components.Renderable & net.minecraft.client.gui.narration.NarratableEntry> T addRenderableWidget(T widget) {
        if (widget instanceof MmmoButton b && (b.currentStyle() == MmmoButton.Style.BUTTON || b.currentStyle() == MmmoButton.Style.TAB)) b.style(MmmoButton.Style.MENU);
        return super.addRenderableWidget(widget);
    }

    /** 依頼の検索の欄を打っている間に作り直す時(進み具合の同期・ホイール)は、作り直した欄へ打ち続けられるようにする。 */
    @Override
    protected void rebuildWidgets() {
        questSearchFocus = questSearch != null && questSearch.isFocused();
        super.rebuildWidgets();
    }

    /** キーの印(割り当てが無ければ空)。 */
    private static Component keyHint(net.minecraft.client.KeyMapping key) {
        return key.isUnbound() ? Component.empty() : key.getTranslatedKeyMessage();
    }

    /** 外枠(石と鉄)・見出しの鉄の板・頁の切替の下の線・Esc の知らせ(2026-11-24 作り直し。理論書 P3・P10)。 */
    @Override
    protected void drawFrame(GuiGraphics g) {
        g.blitSprite(com.mmmo.client.ui.UiSprites.MENU_FRAME, panel.x(), panel.y(), panel.w(), panel.h());
        int tw = font.width(title) + TITLE_PLATE_PAD * 2;
        g.blitSprite(com.mmmo.client.ui.UiSprites.MENU_TITLE, panel.centerX() - tw / 2, panel.y() + 1, tw, TITLE_PLATE_H);
        g.drawString(font, title, panel.centerX() - font.width(title) / 2, panel.y() + 6, UiTheme.RIBBON, true);
        // 頁の切替の下の線(選んだ頁の札がこの線を隠して、頁とつながって見える)
        int ly = panel.y() + TOP + TAB_H - 1;
        g.fill(panel.x() + PAD - 4, ly, panel.right() - PAD + 4, ly + 1, 0xFF0C0E16);
        Component esc = Component.translatable("mmmo.menu.esc_hint");
        g.drawString(font, esc, panel.right() - 20 - font.width(esc), panel.bottom() - 11, UiTheme.MENU_KEY_ON_STONE, true);
    }

    /** 状態の頁: 見出し(区切りの線つき)の高さ、振り分けの 1 行の高さ。 */
    private static final int SECTION_H = 14, STAT_ROW = 13;

    /** 状態の頁の左(冒険者と振り分け)と右(能力値とスキル)。 */
    private static Rect statusLeft(Rect b) {
        return new Rect(b.x(), b.y(), b.w() * 46 / 100, b.h());
    }

    private static Rect statusRight(Rect b) {
        int x = b.x() + b.w() * 46 / 100 + 16;
        return new Rect(x, b.y(), b.right() - x, b.h());
    }

    /** 状態の頁の、振り分けの見出しの y。 */
    private static int statsY(Rect body) {
        return body.y() + 40;
    }

    /** 見出し(臙脂の字と、下の細い線。右に添える字)。理論書 P4: 区切りは余白を主に、線は補助。 */
    private void section(GuiGraphics g, Component text, int x, int y, int w, @org.jetbrains.annotations.Nullable Component right, int rightColor) {
        g.drawString(font, text, x, y, UiTheme.TITLE, false);
        if (right != null) g.drawString(font, right, x + w - font.width(right), y, rightColor, false);
        g.fill(x, y + 10, x + w, y + 11, UiTheme.MENU_RULE);
    }

    /** 見出し(区切りの線つき。右に添える字なし)。2026-11-25: 状態の頁と同じ形を全部の頁へ。 */
    private void head(GuiGraphics g, Component text, int x, int y, int w) {
        section(g, text, x, y, w, null, 0);
    }

    /** 中身を描く所(頁の切替の下。外枠の縁の内側)。 */
    private Rect body() {
        int y = panel.y() + TOP + TAB_H + 5;
        return new Rect(panel.x() + PAD, y, panel.w() - PAD * 2, panel.bottom() - PAD - y);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Rect b = body();
        switch (tab) {
            case STATUS -> status(g, b, mouseX, mouseY);
            case QUESTS -> quests(g, questBody());
            case MAP -> map(g, b, mouseX, mouseY);
            case PARTY -> party(g, b);
            case CLAN -> clan(g, b, mouseX, mouseY);
            case DESARIA -> desaria(g, b, mouseX, mouseY);
            case SKILLS -> skills(g, b, mouseX, mouseY);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (tab == Tab.PARTY && partyStamp != com.mmmo.client.ClientParty.stamp()) rebuildWidgets();
        if (tab == Tab.QUESTS && questStamp != ClientQuests.stamp()) rebuildWidgets();
        if (tab == Tab.CLAN && clanStamp != com.mmmo.client.ClientClan.stamp()) rebuildWidgets();
        if (tab == Tab.SKILLS && skillStamp != com.mmmo.client.ClientSkillLoadout.stamp()) {
            forgetArmed = "";
            rebuildWidgets();
        }
        if (tab == Tab.DESARIA && desariaStamp != com.mmmo.client.ClientDesaria.stamp()) {
            wishArmed = -1;
            evolveArmed = -1;
            evolveTrigger = -1;
            formArmed = -1;
            subForm = null;
            rebuildWidgets();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // 名前を打っている間は、頁を切り替えるキーとして扱わない(Esc は閉じる)
        if (clanName != null && clanName.isFocused() && keyCode != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) return super.keyPressed(keyCode, scanCode, modifiers);
        if (questSearch != null && questSearch.isFocused() && keyCode != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) return super.keyPressed(keyCode, scanCode, modifiers);
        if (MenuKeys.of(tab).matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        for (Tab t : Tab.values()) {
            if (MenuKeys.of(t).matches(keyCode, scanCode)) {
                tab = t;
                rebuildWidgets();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ---- クラン

    private static void sendClan(int kind, java.util.UUID target, String name) {
        PacketDistributor.sendToServer(new com.mmmo.party.ClanActionPayload(kind, target, name));
    }

    /** クランの頁のボタン(状態が変わるたびに作り直す)。並びは clan(描く側)と同じ。 */
    // ---- デザリアの頁(願いを選ぶ・名前を付ける・進化の候補を選ぶ。判定はサーバー)

    private static void sendDesaria(int kind, int index, String text) {
        PacketDistributor.sendToServer(new com.mmmo.desaria.DesariaActionPayload(kind, index, text));
    }

    /** 種の画面の願いのボタンの並び(願いの番号)。 */
    private final java.util.List<Integer> wishShown = new java.util.ArrayList<>();

    private void initDesaria() {
        com.mmmo.desaria.DesariaPayload st = com.mmmo.client.ClientDesaria.get();
        Rect b = body();
        if (!st.hasClass()) return;
        if (st.wish().isEmpty()) {
            // 種: 願いを選ぶ(2 回押し)
            com.mmmo.desaria.Wish[] wishes = com.mmmo.desaria.Wish.values();
            wishShown.clear();
            for (com.mmmo.desaria.Wish w : wishes) if (w.choosable()) wishShown.add(w.ordinal());   // 探究は選べない(2026-11-20)
            for (int k = 0; k < wishShown.size(); k++) {
                int index = wishShown.get(k);
                Component label = wishArmed == index ? Component.translatable("mmmo.menu.desaria.decide") : Component.translatable(wishes[index].nameKey());
                wishButtons.add(addRenderableWidget(new MmmoButton(b.x() + (k % 2) * 84, b.y() + 16 + (k / 2) * 20, 80, 16, label, () -> {
                    if (wishArmed == index) {
                        sendDesaria(com.mmmo.desaria.DesariaActionPayload.WISH, index, "");
                        wishArmed = -1;
                    } else {
                        wishArmed = index;
                    }
                    rebuildWidgets();
                })));
            }
            return;
        }
        if (formChooser(st) && (st.needsBranch() || subForm != null)) {
            // 型の続き: 上級の道(召喚 = レギオン / ガーディアン、騎乗 = ギア / アドバンス)か、孵化の時に続けて選ぶ物(2 回押し)
            com.mmmo.desaria.Form f = st.needsBranch() ? com.mmmo.desaria.Form.effective(st.form()) : subForm;
            java.util.List<String> opts = st.needsBranch() ? f.branchOptions() : f.subOptions();
            for (int k = 0; k < opts.size(); k++) {
                int index = k;
                Component name = Component.translatable(st.needsBranch() ? f.branchKey(opts.get(k)) : f.subKey(opts.get(k)));
                Component label = formArmed == k ? Component.translatable("mmmo.menu.desaria.decide") : name;
                MmmoButton button = addRenderableWidget(new MmmoButton(b.x() + (k % 2) * 84, b.y() + 16 + (k / 2) * 20, 80, 16, label, () -> {
                    if (formArmed == index) {
                        int code = st.needsBranch() ? com.mmmo.desaria.DesariaActionPayload.BRANCH_BASE + index : f.ordinal() + 16 * (index + 1);
                        sendDesaria(com.mmmo.desaria.DesariaActionPayload.FORM, code, "");
                        formArmed = -1;
                        formPick = false;
                        subForm = null;
                    } else {
                        formArmed = index;
                    }
                    rebuildWidgets();
                }));
                wishButtons.add(button);
            }
            if (subForm != null && !st.needsBranch()) addRenderableWidget(new MmmoButton(b.x(), b.bottom() - 18, 60, 16, Component.translatable("mmmo.menu.desaria.back"), () -> {
                subForm = null;
                formArmed = -1;
                rebuildWidgets();
            }));
            return;
        }
        if (formChooser(st)) {
            // 型を選ぶ(2 回押し。まだ作っていない型は押せない)
            com.mmmo.desaria.Form[] forms = com.mmmo.desaria.Form.values();
            for (int k = 0; k < forms.length; k++) {
                int index = k;
                Component label = formArmed == k ? Component.translatable("mmmo.menu.desaria.decide") : Component.translatable(forms[k].nameKey());
                MmmoButton button = addRenderableWidget(new MmmoButton(b.x() + (k % 2) * 84, b.y() + 16 + (k / 2) * 20, 80, 16, label, () -> {
                    if (formArmed == index && !forms[index].subOptions().isEmpty()) {
                        // 召喚・領域・騎乗は続けて種類(中身)を選ぶ
                        subForm = forms[index];
                        formArmed = -1;
                    } else if (formArmed == index) {
                        sendDesaria(com.mmmo.desaria.DesariaActionPayload.FORM, index, "");
                        formArmed = -1;
                        formPick = false;
                    } else {
                        formArmed = index;
                    }
                    rebuildWidgets();
                }));
                button.active = forms[k].ready();
                wishButtons.add(button);
            }
            if (st.tier() > 0) addRenderableWidget(new MmmoButton(b.x(), b.bottom() - 18, 60, 16, Component.translatable("mmmo.menu.desaria.back"), () -> {
                formPick = false;
                formArmed = -1;
                rebuildWidgets();
            }));
            return;
        }
        if (st.tier() <= 0) return;
        desariaName = addRenderableWidget(new net.minecraft.client.gui.components.EditBox(font, b.x(), b.y() + 26, DES_LEFT - 52, 16, Component.translatable("mmmo.menu.desaria.name")));
        desariaName.setMaxLength(12);
        desariaName.setValue(st.name());
        addRenderableWidget(new MmmoButton(b.x() + DES_LEFT - 48, b.y() + 26, 44, 16, Component.translatable("mmmo.menu.desaria.rename"),
                () -> sendDesaria(com.mmmo.desaria.DesariaActionPayload.NAME, 0, desariaName.getValue())));
        boolean pick = st.form().isEmpty();
        // 防具のデザリアの「胸へ宿る」ボタンは無し(2026-11-25: 権能を放った時に今着ている胸へ宿る)。型は Q で働く(説明の 1 行を描く: renderDesaria)
        // 前の版で孵化した人: 型を 1回だけ選べる
        if (pick) addRenderableWidget(new MmmoButton(b.x() + DES_LEFT - 52, b.y() + 46, 48, 16, Component.translatable("mmmo.menu.desaria.form_pick"), () -> {
            formPick = true;
            rebuildWidgets();
        }));
        if (st.canEvolve()) {
            for (int k = 0; k < st.candidates().size(); k++) {
                int index = k;
                Component label = Component.translatable(evolveArmed == k ? "mmmo.menu.desaria.decide" : "mmmo.menu.desaria.pick");
                addRenderableWidget(new MmmoButton(b.right() - 36, b.y() + 14 + k * DES_CAND_H, 36, 14, label, () -> {
                    if (evolveArmed == index) {
                        sendDesaria(com.mmmo.desaria.DesariaActionPayload.EVOLVE, index + com.mmmo.desaria.DesariaActionPayload.TRIGGER_STEP * (evolveTrigger + 1), "");
                        evolveArmed = -1;
                    } else {
                        evolveArmed = index;
                    }
                    rebuildWidgets();
                }));
            }
            // 溜まる条件を変える(依頼者の指示 2026-11-24「進化の時に変えられるようにして」)。押すたびに次の条件へ、一巡で「そのまま」
            String now = currentTrigger(st.parts());
            if (!now.isEmpty()) {
                java.util.List<String> order = new java.util.ArrayList<>(com.mmmo.desaria.Breaks.TRIGGERS.keySet());
                int rx = b.x() + DES_LEFT + 8;
                Component label = evolveTrigger < 0 ? Component.translatable("mmmo.menu.desaria.trigger_keep")
                        : Component.translatable("mmmo.menu.desaria.trigger_to", Component.translatable("desaria.mmmo.part.trigger_" + order.get(evolveTrigger)));
                addRenderableWidget(new MmmoButton(rx, b.y() + 14 + st.candidates().size() * DES_CAND_H, b.right() - rx, 14,
                        Component.literal(com.mmmo.client.ui.UiText.fit(font, label.getString(), b.right() - rx - 8)), () -> {
                    int k = evolveTrigger;
                    do k = k + 1 >= order.size() ? -1 : k + 1;
                    while (k >= 0 && order.get(k).equals(now));
                    evolveTrigger = k;
                    rebuildWidgets();
                }));
            }
        }
    }

    /** 今の溜まる条件(部品 trigger_ の最後の物。無ければ "")。 */
    private static String currentTrigger(java.util.List<String> parts) {
        String out = "";
        for (String part : parts) if (part.startsWith(com.mmmo.desaria.Breaks.TRIGGER)) out = part.substring(com.mmmo.desaria.Breaks.TRIGGER.length());
        return out;
    }

    // ---- スキルの頁(空いた枠に入れるスキルを選ぶ・外す・忘れる。判定はサーバー)

    private static void sendSkill(int kind, String skill, int slot) {
        PacketDistributor.sendToServer(new com.mmmo.skill.SkillEditPayload(kind, skill, slot));
    }

    private void initSkills() {
        com.mmmo.skill.SkillLoadoutPayload st = com.mmmo.client.ClientSkillLoadout.get();
        Rect b = body();
        // 左: 枠の「外す」(固有スキルも外せる: 依頼者の指示 2026-11-22)
        for (int k = 0; k < st.equipped().size(); k++) {
            int slot = k;
            if (st.equipped().get(k).isEmpty()) continue;
            int y = b.y() + 14 + k * SKILL_ROW;
            addRenderableWidget(new MmmoButton(b.x() + SKILL_LEFT - 30, y + 3, 28, 14, Component.translatable("mmmo.menu.skill_edit.clear"),
                    () -> sendSkill(com.mmmo.skill.SkillLoadout.CLEAR, "", slot)));
        }
        // パッシブの画面(2026-11-16)
        addRenderableWidget(new MmmoButton(b.x() + SKILL_LEFT - 8 - 44, b.y() - 3, 44, 13, Component.translatable("mmmo.passive.open"),   // 左の欄の見出し「枠」の右端
                () -> net.minecraft.client.Minecraft.getInstance().setScreen(new com.mmmo.client.ui.PassiveScreen())));
        // 右の欄の切り替え(覚えたスキル / デザリアのスキル)
        int tw = 52;
        if (com.mmmo.desaria.Desarias.ON) addRenderableWidget(new MmmoButton(b.right() - tw, b.y() - 3, tw, 13,
                Component.translatable(skillDesaria ? "mmmo.menu.skill_edit.view_learned" : "mmmo.menu.skill_edit.view_desaria"), () -> {
            // 奇行の欄は無くした(依頼者の指示 2026-11-16)。覚えたスキルとデザリアのスキルの切り替えだけ
            skillDesaria = !skillDesaria;
            skillQuirks = false;
            rebuildWidgets();
        }));
        if (skillDesaria || skillQuirks) return;
        // 右: 固有スキルと覚えたスキル(頁ごと)。枠ごとの「枠 N」と「忘れる」(固有スキルは忘れられない)
        java.util.List<String> learned = skillPool(st);
        int pages = Math.max(1, (learned.size() + SKILL_ROWS - 1) / SKILL_ROWS);
        skillPage = Math.max(0, Math.min(skillPage, pages - 1));
        int rx = b.x() + SKILL_LEFT + 8;
        for (int i = skillPage * SKILL_ROWS; i < learned.size() && i < (skillPage + 1) * SKILL_ROWS; i++) {
            String id = learned.get(i);
            int y = b.y() + 14 + (i - skillPage * SKILL_ROWS) * SKILL_ROW;
            int bx = b.right() - 36;
            boolean locked = st.locked().contains(id) || st.fixed().contains(id);
            MmmoButton forget = addRenderableWidget(new MmmoButton(bx, y + 3, 36, 14,
                    Component.translatable(forgetArmed.equals(id) ? "mmmo.menu.skill_edit.forget_sure" : "mmmo.menu.skill_edit.forget"), () -> {
                if (forgetArmed.equals(id)) {
                    sendSkill(com.mmmo.skill.SkillLoadout.FORGET, id, 0);
                    forgetArmed = "";
                } else {
                    forgetArmed = id;
                }
                rebuildWidgets();
            }));
            forget.active = !locked;
            for (int k = st.equipped().size() - 1; k >= 0; k--) {
                int slot = k;
                bx -= 26;
                MmmoButton put = addRenderableWidget(new MmmoButton(bx, y + 3, 24, 14, Component.literal(String.valueOf(k + 1)),
                        () -> sendSkill(com.mmmo.skill.SkillLoadout.EQUIP, id, slot)));
                put.active = !id.equals(st.equipped().get(k));
            }
        }
        if (pages > 1) {
            addRenderableWidget(new MmmoButton(rx, b.bottom() - 14, 20, 14, Component.literal("<"), () -> {
                skillPage = Math.max(0, skillPage - 1);
                rebuildWidgets();
            })).active = skillPage > 0;
            addRenderableWidget(new MmmoButton(rx + 24, b.bottom() - 14, 20, 14, Component.literal(">"), () -> {
                skillPage = skillPage + 1;
                rebuildWidgets();
            })).active = skillPage < pages - 1;
        }
    }

    /** 右の欄に並べるスキル: 固有スキル → 覚えたスキル(重なりは除く)。 */
    private static java.util.List<String> skillPool(com.mmmo.skill.SkillLoadoutPayload st) {
        java.util.List<String> out = new java.util.ArrayList<>(st.fixed());
        for (String s : st.learned()) if (!out.contains(s)) out.add(s);
        return out;
    }

    /** スキルの印と名前の 1 行(名前は幅で切る)。 */
    private void skillRow(GuiGraphics g, String id, int x, int y, int w, int color) {
        skillRow(g, id, x, y, w, color, 6);
    }

    /** nameDy = 名前の行の高さ(下に 2 行目を書く時は上へ寄せる)。 */
    private void skillRow(GuiGraphics g, String id, int x, int y, int w, int color, int nameDy) {
        g.blit(UiSprites.skillIcon(id), x, y + 2, 0, 0, 16, 16, 16, 16);
        g.drawString(font, com.mmmo.client.ui.UiText.fit(font, skillName(id).getString(), w - 20), x + 20, y + nameDy, color, false);   // 権能の枠(break_*)はデザリアの部品の名前(2026-11-25)
    }

    private void skills(GuiGraphics g, Rect b, int mouseX, int mouseY) {
        com.mmmo.skill.SkillLoadoutPayload st = com.mmmo.client.ClientSkillLoadout.get();
        if (ClientPlayerRpg.get().classId().isEmpty()) {
            UiDraw.textCentered(g, font, Component.translatable("mmmo.menu.skill_edit.no_class"), b.centerX(), b.y() + 30, UiTheme.MENU_DIM);
            return;
        }
        String hover = "";
        // 左: 枠(固有は変えられない、空いた枠は選んだスキル)と必殺の枠
        head(g, Component.translatable("mmmo.menu.skill_edit.slots"), b.x(), b.y(), SKILL_LEFT - 4);
        int y = b.y() + 14;
        int n = 0;
        for (String id : st.equipped()) {
            g.drawString(font, String.valueOf(++n), b.x(), y + 6, UiTheme.MENU_DIM, false);
            if (id.isEmpty()) g.drawString(font, Component.translatable("mmmo.menu.skill_edit.empty"), b.x() + 30, y + 6, UiTheme.TEXT_DISABLED, false);
            else {
                skillRow(g, id, b.x() + 10, y, SKILL_LEFT - 42, UiTheme.TEXT);   // 明るい地の画面で読める色(前の金色は地に溶けて読めなかった)
                if (mouseX >= b.x() && mouseX < b.x() + SKILL_LEFT - 32 && mouseY >= y && mouseY < y + SKILL_ROW) hover = id;
            }
            y += SKILL_ROW;
        }
        String ult = ClientSkillState.get().skills().size() > com.mmmo.skill.SkillRunner.ULTIMATE_SLOT ? ClientSkillState.get().skills().get(com.mmmo.skill.SkillRunner.ULTIMATE_SLOT) : "";
        g.drawString(font, "Q", b.x(), y + 6, UiTheme.MENU_DIM, false);
        if (ult.isEmpty()) g.drawString(font, Component.translatable("mmmo.menu.skill_edit.no_ultimate"), b.x() + 30, y + 6, UiTheme.TEXT_DISABLED, false);
        else skillRow(g, ult, b.x() + 10, y, SKILL_LEFT - 10, UiTheme.TEXT_REPORT);   // 明るい地で読める色(2026-11-25: 前の黄色は地に溶けた)
        wrapped(g, Component.translatable("mmmo.menu.skill_edit.hint"), b.x(), y + SKILL_ROW + 4, SKILL_LEFT, UiTheme.MENU_DIM, 4);
        int rx = b.x() + SKILL_LEFT + 8, rw = b.right() - rx;
        if (skillQuirks) {
            quirks(g, rx, b.y(), rw, b.bottom(), mouseX, mouseY);
            if (!hover.isEmpty()) g.renderTooltip(font, com.mmmo.client.ui.UiText.split(font, com.mmmo.client.ClientSkillOwners.tip(hover), 220), mouseX, mouseY);
            return;
        }
        if (skillDesaria) {
            desariaSkills(g, rx, b.y(), rw, b.bottom(), mouseX, mouseY, hover, st);
            return;
        }
        // 右: 固有スキルと覚えたスキル
        head(g, Component.translatable("mmmo.menu.skill_edit.learned"), rx, b.y(), rw);
        java.util.List<String> learned = skillPool(st);
        if (learned.isEmpty()) wrapped(g, Component.translatable("mmmo.menu.skill_edit.none"), rx, b.y() + 16, rw, UiTheme.MENU_DIM, 3);
        int buttons = 36 + 26 * st.equipped().size() + 4;
        for (int i = skillPage * SKILL_ROWS; i < learned.size() && i < (skillPage + 1) * SKILL_ROWS; i++) {
            String id = learned.get(i);
            int ry = b.y() + 14 + (i - skillPage * SKILL_ROWS) * SKILL_ROW;
            boolean on = st.equipped().contains(id);
            // デザリアの能力で得たスキル(忘れられない)は桃色の名前。説明は乗せた時の吹き出し
            // 固有スキルは名前の下の行に「固有」(忘れられない)。名前は同じ幅のまま(2026-11-26: 右に並べると 2 文字で切れていた)
            boolean fixed = st.fixed().contains(id);
            skillRow(g, id, rx, ry, rw - buttons, on ? UiTheme.TEXT_REPORT : st.locked().contains(id) ? 0xFFFF6AD5 : UiTheme.TEXT, fixed ? 1 : 6);
            if (fixed) g.drawString(font, Component.translatable("mmmo.menu.skill_edit.fixed"), rx + 20, ry + 11, UiTheme.TEXT_DISABLED, false);
            if (mouseX >= rx && mouseX < b.right() - buttons && mouseY >= ry && mouseY < ry + SKILL_ROW) hover = id;
        }
        if (learned.size() > SKILL_ROWS) {
            int pages = (learned.size() + SKILL_ROWS - 1) / SKILL_ROWS;
            g.drawString(font, (skillPage + 1) + " / " + pages, rx + 50, b.bottom() - 11, UiTheme.MENU_DIM, false);
        }
        if (!hover.isEmpty()) g.renderTooltip(font, com.mmmo.client.ui.UiText.split(font, com.mmmo.client.ClientSkillOwners.tip(hover)
                .append(st.locked().contains(hover) ? Component.literal("\n").append(Component.translatable(lockedKey(hover))) : Component.empty()), 220), mouseX, mouseY);
    }

    /** スキルの頁の右の欄の「奇行スキル」(依頼者の決定 2026-11-14: 覚えた物は名前と説明、未知の物は「???」、数は「覚えた数/全部」)。 */
    private void quirks(GuiGraphics g, int rx, int top, int rw, int bottom, int mouseX, int mouseY) {
        com.mmmo.quirk.QuirkPayload st = com.mmmo.client.ClientQuirks.get();
        head(g, Component.translatable("mmmo.menu.quirks.title", st.learned().size(), st.total()), rx, top, rw);
        int row = 11, y = top + 14;
        Component tip = null;
        for (int i = 0; i < st.total() && y + row <= bottom; i++, y += row) {
            if (i < st.learned().size()) {
                String id = st.learned().get(i);
                Component name = Component.translatable("quirk.mmmo." + id);
                g.drawString(font, com.mmmo.client.ui.UiText.fit(font, name.getString(), rw), rx, y, 0xFFE0A8FF, false);
                if (mouseX >= rx && mouseX < rx + rw && mouseY >= y && mouseY < y + row)
                    tip = name.copy().append("\n").append(Component.translatable("quirk.mmmo." + id + ".desc"));
            } else {
                g.drawString(font, "???", rx, y, UiTheme.TEXT_DISABLED, false);
            }
        }
        if (tip != null) g.renderTooltip(font, com.mmmo.client.ui.UiText.split(font, tip, 220), mouseX, mouseY);
    }

    /**
     * スキルの頁の右の欄の「デザリアのスキル」(依頼者の指示 2026-11-14: デザリアの頁から移した)。
     * アクティブスキル(スキルを持つ部品)とパッシブスキル(それ以外)。名前と説明の 1 行、全文はカーソルを合わせた時の吹き出し。
     */
    /** 忘れられないスキルの吹き出しの行: 獣化(スキルボードの獣の血)は専用の文、ほかはデザリアの能力の文。 */
    private static String lockedKey(String skill) {
        return com.mmmo.skillboard.Keystones.BEAST_SKILL.equals(skill) ? "mmmo.menu.skill_edit.beast" : "mmmo.menu.skill_edit.desaria";
    }

    private void desariaSkills(GuiGraphics g, int rx, int top, int rw, int bottom, int mouseX, int mouseY, String hoverSkill, com.mmmo.skill.SkillLoadoutPayload loadout) {
        com.mmmo.desaria.DesariaPayload st = com.mmmo.client.ClientDesaria.get();
        int color = wishColor(st.wish());
        int y = top;
        Component tip = null;
        if (!st.hasClass() || st.tier() <= 0) {
            head(g, Component.translatable("mmmo.menu.desaria.actives"), rx, y, rw);
            wrapped(g, Component.translatable("mmmo.menu.skill_edit.desaria_none"), rx, y + LINE + 5, rw, UiTheme.MENU_DIM, 4);
        } else {
            java.util.List<String> passives = new java.util.ArrayList<>(st.parts());
            passives.removeAll(st.actives());
            for (int sec = 0; sec < 2; sec++) {
                java.util.List<String> list = sec == 0 ? st.actives() : passives;
                if (y > bottom - LINE * 2) break;
                head(g, Component.translatable(sec == 0 ? "mmmo.menu.desaria.actives" : "mmmo.menu.desaria.passives"), rx, y, rw);
                y += LINE + 4;
                if (list.isEmpty()) y = wrapped(g, Component.translatable(sec == 0 ? "mmmo.menu.desaria.no_actives" : "mmmo.menu.desaria.no_passives"), rx, y, rw, UiTheme.MENU_DIM, 2) + 3;
                for (String part : list) {
                    if (y > bottom - LINE * 2) break;
                    Component name = Component.translatable("desaria.mmmo.part." + part), desc = Component.translatable("desaria.mmmo.part." + part + ".desc");
                    g.drawString(font, com.mmmo.client.ui.UiText.fit(font, name.getString(), rw), rx, y, color, false);
                    g.drawString(font, com.mmmo.client.ui.UiText.fit(font, desc.getString(), rw), rx, y + LINE, UiTheme.MENU_DIM, false);
                    if (mouseX >= rx && mouseX < rx + rw && mouseY >= y && mouseY < y + LINE * 2) tip = name.copy().append("\n").append(desc);
                    y += LINE * 2 + 3;
                }
                y += 2;
            }
        }
        if (tip != null) g.renderTooltip(font, com.mmmo.client.ui.UiText.split(font, tip, 220), mouseX, mouseY);
        else if (!hoverSkill.isEmpty()) g.renderTooltip(font, com.mmmo.client.ui.UiText.split(font, com.mmmo.client.ClientSkillOwners.tip(hoverSkill)
                .append(loadout.locked().contains(hoverSkill) ? Component.literal("\n").append(Component.translatable(lockedKey(hoverSkill))) : Component.empty()), 220), mouseX, mouseY);
    }

    private static int wishColor(String wish) {
        com.mmmo.desaria.Wish w = com.mmmo.desaria.Wish.of(wish);
        return w == null ? UiTheme.TEXT : 0xFF000000 | w.color();
    }

    /** 折り返して描き、次の行の y を返す(maxLines まで)。 */
    private int wrapped(GuiGraphics g, Component text, int x, int y, int w, int color, int maxLines) {
        List<net.minecraft.util.FormattedCharSequence> lines = com.mmmo.client.ui.UiText.clamp(font, text, w, maxLines);
        for (int k = 0; k < lines.size() && k < maxLines; k++) {
            g.drawString(font, lines.get(k), x, y, color, false);
            y += LINE;
        }
        return y;
    }

    /** 型を選ぶ表示か: 孵化できる種か、前の版で孵化した人がボタンで開いた時。 */
    private boolean formChooser(com.mmmo.desaria.DesariaPayload st) {
        if (st.hasClass() && st.needsBranch()) return true;
        return st.hasClass() && !st.wish().isEmpty() && (st.tier() <= 0 ? st.hatchReady() : formPick && st.form().isEmpty());
    }

    /** 性能の点の文(型ごと: 武具 = 攻撃力と呪文の強さ、鎧装 = 最大体力と受ける傷の軽減。1 点 = 基準表の power_step 5%)。 */
    private static String powerText(String form, int power) {
        com.mmmo.desaria.Form f = com.mmmo.desaria.Form.effective(form);
        if (f == com.mmmo.desaria.Form.ARMOR) {
            String cut = String.valueOf(Math.round(power * 5 * f.powerStats().get(com.mmmo.desaria.DesariaStat.REDUCTION) * 10) / 10.0).replace(".0", "");
            return Component.translatable("mmmo.menu.desaria.power.armor", power * 5 + "%", cut + "%").getString();
        }
        if (f == com.mmmo.desaria.Form.FIELD || f == com.mmmo.desaria.Form.MORPH)
            return Component.translatable("mmmo.menu.desaria.power." + f.id(), power * 5 + "%").getString();
        return Component.translatable("mmmo.menu.desaria.power", power * 5 + "%").getString();
    }

    private void desaria(GuiGraphics g, Rect b, int mouseX, int mouseY) {
        com.mmmo.desaria.DesariaPayload st = com.mmmo.client.ClientDesaria.get();
        if (!st.hasClass()) {
            UiDraw.textCentered(g, font, Component.translatable("mmmo.menu.desaria.asleep"), b.centerX(), b.y() + 30, UiTheme.MENU_DIM);
            return;
        }
        if (st.wish().isEmpty()) {
            head(g, Component.translatable("mmmo.menu.desaria.seed"), b.x(), b.y(), b.w());
            // カーソルを合わせた願い(無ければ 1回押した願い)の注釈
            int shown = wishArmed;
            for (int k = 0; k < wishButtons.size(); k++) if (wishButtons.get(k).isMouseOver(mouseX, mouseY) && k < wishShown.size()) shown = wishShown.get(k);
            int rx = b.x() + 176, rw = b.right() - rx;
            if (shown >= 0) {
                com.mmmo.desaria.Wish w = com.mmmo.desaria.Wish.values()[shown];
                UiDraw.text(g, font, Component.translatable(w.nameKey()), rx, b.y() + 16, 0xFF000000 | w.color());
                int y = wrapped(g, Component.translatable("mmmo.menu.desaria.grows", Component.translatable(w.descKey())), rx, b.y() + 30, rw, UiTheme.TEXT, 4);
                wrapped(g, Component.translatable("mmmo.menu.desaria.seed_hint"), rx, y + 6, rw, UiTheme.MENU_DIM, 4);
            } else {
                wrapped(g, Component.translatable("mmmo.menu.desaria.seed_hover"), rx, b.y() + 16, rw, UiTheme.MENU_DIM, 4);
            }
            return;
        }
        int rx = b.x() + DES_LEFT + 8, rw = b.right() - rx;
        int color = wishColor(st.wish());
        if (formChooser(st) && (st.needsBranch() || subForm != null)) {
            com.mmmo.desaria.Form f = st.needsBranch() ? com.mmmo.desaria.Form.effective(st.form()) : subForm;
            java.util.List<String> opts = st.needsBranch() ? f.branchOptions() : f.subOptions();
            UiDraw.text(g, font, Component.translatable(st.needsBranch() ? "mmmo.menu.desaria.branch_title" : "mmmo.menu.desaria.sub_title." + f.id()), b.x(), b.y(), color);
            int shown = formArmed;
            for (int k = 0; k < wishButtons.size(); k++) if (wishButtons.get(k).isMouseOver(mouseX, mouseY)) shown = k;
            int fx = b.x() + 176, fw = b.right() - fx;
            if (shown >= 0 && shown < opts.size()) {
                String id = opts.get(shown);
                UiDraw.text(g, font, Component.translatable(st.needsBranch() ? f.branchKey(id) : f.subKey(id)), fx, b.y() + 16, color);
                wrapped(g, Component.translatable(st.needsBranch() ? f.branchKey(id) + ".desc" : f.subDescKey(id)), fx, b.y() + 30, fw, UiTheme.TEXT, 7);
            } else {
                wrapped(g, Component.translatable("mmmo.menu.desaria.form_hover"), fx, b.y() + 16, fw, UiTheme.MENU_DIM, 4);
            }
            int hintY = b.y() + 16 + (opts.size() + 1) / 2 * 20 + 6;
            wrapped(g, Component.translatable(st.needsBranch() ? "mmmo.menu.desaria.branch_hint" : "mmmo.menu.desaria.form_hint"), b.x(), Math.max(b.y() + 82, hintY), 168, UiTheme.MENU_DIM, 5);
            return;
        }
        if (formChooser(st)) {
            UiDraw.text(g, font, Component.translatable(st.tier() > 0 ? "mmmo.menu.desaria.form_title" : "mmmo.menu.desaria.hatch_title"), b.x(), b.y(), color);
            int shown = formArmed;
            // 押せない型(準備中)も説明は出す(isMouseOver は押せないボタンで false になる)
            for (int k = 0; k < wishButtons.size(); k++) {
                MmmoButton w = wishButtons.get(k);
                if (mouseX >= w.getX() && mouseX < w.getX() + w.getWidth() && mouseY >= w.getY() && mouseY < w.getY() + w.getHeight()) shown = k;
            }
            int fx = b.x() + 176, fw = b.right() - fx;
            if (shown >= 0) {
                com.mmmo.desaria.Form f = com.mmmo.desaria.Form.values()[shown];
                UiDraw.text(g, font, Component.translatable(f.nameKey()), fx, b.y() + 16, color);
                int fy = wrapped(g, Component.translatable(f.descKey()), fx, b.y() + 30, fw, UiTheme.TEXT, 6);
                if (!f.ready()) wrapped(g, Component.translatable("mmmo.menu.desaria.form_later"), fx, fy + 6, fw, 0xFFE0A050, 3);
            } else {
                wrapped(g, Component.translatable("mmmo.menu.desaria.form_hover"), fx, b.y() + 16, fw, UiTheme.MENU_DIM, 4);
            }
            wrapped(g, Component.translatable("mmmo.menu.desaria.form_hint"), b.x(), b.y() + 82, 168, UiTheme.MENU_DIM, 5);
            return;
        }
        if (st.tier() <= 0) {
            // 種(観察中): 孵化までの経験値と、孵化のきっかけ
            UiDraw.text(g, font, Component.translatable("mmmo.menu.desaria.observing", Component.translatable("desaria.mmmo.wish." + st.wish())), b.x(), b.y(), color);
            int y = wrapped(g, Component.translatable("mmmo.menu.desaria.hatch_hint"), b.x(), b.y() + 16, b.w(), UiTheme.TEXT, 4);
            if (st.need() > 0) g.drawString(font, Component.translatable("mmmo.menu.desaria.progress", Math.min(st.exp(), st.need()), st.need()), b.x(), y + 6, UiTheme.MENU_DIM, false);
            return;
        }
        // 左: 名前・形態・リソース・補正・武器の性能・必殺スキル・次まで
        com.mmmo.desaria.DesariaData view = new com.mmmo.desaria.DesariaData(com.mmmo.desaria.DesariaData.VERSION, st.name(), st.wish(), st.tier(), st.exp(), st.title(), st.motif(),
                st.kind(), st.form(), java.util.Map.of(), st.power(), java.util.List.of(), st.ultimate(), "", com.mmmo.desaria.DesariaData.Arms.NONE, java.util.Map.of());
        g.drawString(font, com.mmmo.client.ui.UiText.fit(font, com.mmmo.desaria.Desarias.displayName(view).getString(), DES_LEFT), b.x(), b.y(), color, false);
        String band = st.tier() >= 7 ? "top" : st.tier() >= com.mmmo.desaria.Desarias.UPPER_TIER ? "upper" : "lower";
        g.drawString(font, Component.translatable("mmmo.menu.desaria.line", Component.translatable(com.mmmo.desaria.Form.effective(st.form()).nameKey()), st.tier(),
                Component.translatable("mmmo.menu.desaria.tier." + band), Component.translatable("desaria.mmmo.wish." + st.wish())), b.x(), b.y() + 13, UiTheme.TEXT, false);
        int y = b.y() + 66;
        if (com.mmmo.desaria.Form.effective(st.form()) != com.mmmo.desaria.Form.ARMOR)
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, Component.translatable("mmmo.menu.desaria.hint." + com.mmmo.desaria.Form.effective(st.form()).id()).getString(), DES_LEFT), b.x(), b.y() + 50, UiTheme.MENU_DIM, false);
        if (st.broken() > 0) {
            g.drawString(font, Component.translatable("mmmo.menu.desaria.broken", (st.broken() + 19) / 20), b.x(), y, 0xFFE06060, false);
            y += LINE;
        }
        // 補正・リソース・性能は消した(2026-11-19: デザリアの作り直し。数字は装備の役目)
        if (!st.ultimate().isEmpty()) {
            y = wrapped(g, Component.translatable("mmmo.menu.desaria.ultimate", com.mmmo.desaria.Desarias.ultimateName(view)), b.x(), y + 2, DES_LEFT, 0xFFFFD24A, 2);
        }
        Component next = st.tier() >= 7 ? Component.translatable("mmmo.menu.desaria.max")
                : st.need() > 0 ? Component.translatable("mmmo.menu.desaria.progress", Math.min(st.exp(), st.need()), st.need()) : Component.translatable("mmmo.menu.desaria.hidden");
        if (y < b.bottom() - LINE) wrapped(g, next, b.x(), Math.max(y + 2, b.bottom() - LINE * 2), DES_LEFT, UiTheme.MENU_DIM, 2);
        // 右: 進化できる時は候補、できない時は固有の能力
        if (st.canEvolve()) {
            head(g, Component.translatable("mmmo.menu.desaria.evolve", st.tier() + 1), rx, b.y(), rw);
            for (int k = 0; k < st.candidates().size(); k++) {
                com.mmmo.desaria.DesariaPayload.Candidate c = st.candidates().get(k);
                int cy = b.y() + 14 + k * DES_CAND_H;
                Component head = Component.translatable("mmmo.menu.desaria.candidate", Component.translatable("mmmo.menu.desaria.focus." + c.focus()),
                        Component.translatable("desaria.mmmo.wish." + c.wish()));
                g.drawString(font, com.mmmo.client.ui.UiText.fit(font, head.getString(), rw - 40), rx, cy + 3, wishColor(c.wish()), false);
                StringBuilder line = new StringBuilder(c.cost() > 0 ? Component.translatable("mmmo.menu.desaria.cost", c.cost()).getString() : "");   // 消費の無い候補(2026-11-20)は書かない
                for (String part : c.parts()) line.append(line.length() == 0 || line.toString().endsWith(" ") ? "" : " / ").append(Component.translatable("desaria.mmmo.part." + part).getString());
                for (int s2 = 0; s2 < c.ranks().size() && s2 < com.mmmo.playerclass.Stat.values().length; s2++) {
                    if (c.ranks().get(s2) < 0) continue;
                    line.append(line.length() == 0 || line.toString().endsWith(" ") ? "" : " / ").append(Component.translatable(com.mmmo.playerclass.Stat.values()[s2].nameKey()).getString())
                            .append(" ").append(com.mmmo.desaria.Desarias.rankLetter(c.ranks().get(s2)));
                }
                if (c.power() > 0) line.append(line.length() == 0 || line.toString().endsWith(" ") ? "" : " / ").append(powerText(st.form(), c.power()));
                wrapped(g, Component.literal(line.toString()), rx, cy + 15, rw, UiTheme.TEXT, 1);
                if (!c.parts().isEmpty() && mouseX >= rx && mouseX < b.right() - 40 && mouseY >= cy && mouseY < cy + DES_CAND_H - 2) {
                    g.renderTooltip(font, com.mmmo.client.ui.UiText.split(font, Component.translatable("desaria.mmmo.part." + c.parts().get(0) + ".desc"), 200), mouseX, mouseY);
                }
            }
            // 溜まる条件のボタン: 乗せると選んだ条件の全文(ボタンの字は 1 行に詰める)
            int ty = b.y() + 14 + st.candidates().size() * DES_CAND_H;
            if (evolveTrigger >= 0 && mouseX >= rx && mouseX < b.right() && mouseY >= ty && mouseY < ty + 14) {
                java.util.List<String> order = new java.util.ArrayList<>(com.mmmo.desaria.Breaks.TRIGGERS.keySet());
                if (evolveTrigger < order.size())
                    g.renderTooltip(font, com.mmmo.client.ui.UiText.split(font, Component.translatable("desaria.mmmo.part.trigger_" + order.get(evolveTrigger) + ".desc"), 200), mouseX, mouseY);
            }
            return;
        }
        // デザリアのアクティブスキルとパッシブスキルはスキルの頁へ移した(依頼者の指示 2026-11-14)
        y = b.y() - 2;
        if (!st.effects().isEmpty() && y < b.bottom() - LINE * 2) {
            head(g, Component.translatable("mmmo.menu.desaria.effects"), rx, y + 2, rw);
            y += LINE + 4;
            for (com.mmmo.desaria.DesariaPayload.Effect e : st.effects()) {
                if (y > b.bottom() - LINE) break;
                g.drawString(font, Component.translatable("desaria.mmmo.stat." + e.stat(), com.mmmo.loot.CardData.percent(e.value())), rx, y, UiTheme.TEXT, false);
                y += LINE;
            }
        }
        // 権能・きっかけ(2026-11-19。部品 break_・trigger_ の最後の物)と、進化で得た物(強める向き・節目の能力値。2026-11-20)
        String brk = "", trg = "";
        java.util.Map<String, Integer> grows = new java.util.LinkedHashMap<>();
        java.util.List<String> boosts = new java.util.ArrayList<>();
        for (String part : st.parts()) {
            if (part.startsWith(com.mmmo.desaria.Breaks.BREAK)) brk = part;
            else if (part.startsWith(com.mmmo.desaria.Breaks.TRIGGER)) trg = part;
            else if (part.startsWith(com.mmmo.desaria.Breaks.GROW)) grows.merge(part, 1, Integer::sum);
            else if (part.startsWith(com.mmmo.desaria.Breaks.BOOST)) boosts.add(part);
        }
        if (brk.isEmpty()) return;
        int w = b.right() - rx;
        String form = com.mmmo.desaria.Form.effective(st.form()).id();
        Component name = Component.literal("《").append(Component.translatable("desaria.mmmo.break." + brk.substring(com.mmmo.desaria.Breaks.BREAK.length()) + ".title")).append("の")
                .append(Component.translatable("desaria.mmmo.trigger." + trg.substring(Math.min(trg.length(), com.mmmo.desaria.Breaks.TRIGGER.length())) + ".title")).append("》");
        head(g, name, rx, y + 2, w);
        y += LINE + 5;
        g.drawString(font, com.mmmo.client.ui.UiText.fit(font, Component.translatable("desaria.mmmo.part." + brk).getString(), w), rx, y, wishColor(st.wish()), false);
        y = wrapped(g, Component.translatable("desaria.mmmo.break." + brk.substring(com.mmmo.desaria.Breaks.BREAK.length()) + "." + form), rx, y + LINE, w, UiTheme.TEXT, 5) + 4;
        if (!trg.isEmpty()) {
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, Component.translatable("desaria.mmmo.part." + trg).getString(), w), rx, y, wishColor(st.wish()), false);
            y = wrapped(g, Component.translatable("desaria.mmmo.part." + trg + ".desc"), rx, y + LINE, w, UiTheme.TEXT, 2) + 4;
        }
        if ((!grows.isEmpty() || !boosts.isEmpty()) && y < b.bottom() - LINE) {
            StringBuilder line = new StringBuilder();
            for (var e : grows.entrySet()) line.append(line.length() == 0 ? "" : " / ").append(Component.translatable("desaria.mmmo.part." + e.getKey()).getString()).append(e.getValue() > 1 ? " ×" + e.getValue() : "");
            for (String id : boosts) line.append(line.length() == 0 ? "" : " / ").append(Component.translatable("desaria.mmmo.part." + id).getString());
            wrapped(g, Component.literal(line.toString()), rx, y, w, UiTheme.MENU_DIM, 3);
        }
    }

    private void initClan() {
        if (minecraft == null || minecraft.player == null) return;
        Rect b = body();
        com.mmmo.party.ClanStatePayload st = com.mmmo.client.ClientClan.get();
        java.util.UUID me = minecraft.player.getUUID();
        boolean leader = st.inClan() && st.leader().equals(me);
        boolean staff = leader || st.officers().contains(me);
        int half = b.w() / 2 - 6;
        int y = b.y() + LINE * 2 + 6;
        if (!st.inClan()) {
            // 入っていない: 名前を打って作る(3000 ヴェル)
            y = b.y() + LINE + 4;
            clanName = addRenderableWidget(new net.minecraft.client.gui.components.EditBox(font, b.x(), y + PARTY_ROW, half - 44, 16, Component.translatable("mmmo.menu.clan.name")));
            clanName.setMaxLength(com.mmmo.party.Clans.NAME_MAX);
            addRenderableWidget(new MmmoButton(b.x() + half - 40, y + PARTY_ROW, 40, 16, Component.translatable("mmmo.menu.clan.create"), () -> sendClan(com.mmmo.party.ClanActionPayload.CREATE, me, clanName.getValue())));
        }
        for (com.mmmo.party.ClanStatePayload.Member m : st.members()) {
            boolean other = !m.id().equals(me), mStaff = m.id().equals(st.leader()) || st.officers().contains(m.id());
            if (leader && other) {
                // 副リーダーの任命・解任、リーダーの譲渡、追放
                addRenderableWidget(new MmmoButton(b.x() + half - PARTY_BTN * 3 - 4, y - 2, PARTY_BTN, PARTY_ROW - 2,
                        Component.translatable(st.officers().contains(m.id()) ? "mmmo.menu.clan.officer_off" : "mmmo.menu.clan.officer_on"), () -> sendClan(com.mmmo.party.ClanActionPayload.OFFICER, m.id(), "")));
                addRenderableWidget(new MmmoButton(b.x() + half - PARTY_BTN * 2 - 2, y - 2, PARTY_BTN, PARTY_ROW - 2, Component.translatable("mmmo.menu.party.promote"), () -> sendClan(com.mmmo.party.ClanActionPayload.PROMOTE, m.id(), "")));
            }
            if (other && (leader || (staff && !mStaff)))
                addRenderableWidget(new MmmoButton(b.x() + half - PARTY_BTN, y - 2, PARTY_BTN, PARTY_ROW - 2, Component.translatable("mmmo.menu.party.kick"), () -> sendClan(com.mmmo.party.ClanActionPayload.KICK, m.id(), "")));
            y += PARTY_ROW;
        }
        if (st.inClan()) addRenderableWidget(new MmmoButton(b.x(), b.bottom() - 16, 44, 16, Component.translatable("mmmo.menu.party.leave"), () -> sendClan(com.mmmo.party.ClanActionPayload.LEAVE, me, "")));
        if (leader) {
            addRenderableWidget(new MmmoButton(b.x() + 48, b.bottom() - 16, 44, 16, Component.translatable("mmmo.menu.clan.disband"), () -> sendClan(com.mmmo.party.ClanActionPayload.DISBAND, me, "")));
            // 紋章: 形と色を 1 つずつ送る
            addRenderableWidget(new MmmoButton(b.x() + 96, b.bottom() - 16, 44, 16, Component.translatable("mmmo.menu.clan.emblem_shape"),
                    () -> sendClan(com.mmmo.party.ClanActionPayload.EMBLEM, me, ((st.emblemShape() + 1) % com.mmmo.party.Clans.EMBLEM_SHAPES) + "," + st.emblemColor())));
            addRenderableWidget(new MmmoButton(b.x() + 144, b.bottom() - 16, 44, 16, Component.translatable("mmmo.menu.clan.emblem_color"),
                    () -> sendClan(com.mmmo.party.ClanActionPayload.EMBLEM, me, st.emblemShape() + "," + ((st.emblemColor() + 1) % com.mmmo.party.Clans.EMBLEM_COLORS))));
        }
        // 砦と攻城戦(2026-11-23)
        if (st.inClan()) addRenderableWidget(new MmmoButton(b.x() + (leader ? 192 : 48), b.bottom() - 16, 44, 16, Component.translatable("mmmo.menu.clan.forts"),
                () -> PacketDistributor.sendToServer(new com.mmmo.world.SiegeActionPayload(com.mmmo.world.SiegeActionPayload.OPEN, ""))));
        int rx = partyRightX(b), rw = b.right() - rx;
        y = b.y() + LINE + 4;
        for (com.mmmo.party.ClanStatePayload.Invite inv : st.invites()) {
            addRenderableWidget(new MmmoButton(rx + rw - PARTY_BTN * 2 - 2, y - 2, PARTY_BTN, PARTY_ROW - 2, Component.translatable("mmmo.menu.party.accept"), () -> sendClan(com.mmmo.party.ClanActionPayload.ACCEPT, inv.clan(), "")));
            addRenderableWidget(new MmmoButton(rx + rw - PARTY_BTN, y - 2, PARTY_BTN, PARTY_ROW - 2, Component.translatable("mmmo.menu.party.decline"), () -> sendClan(com.mmmo.party.ClanActionPayload.DECLINE, inv.clan(), "")));
            y += PARTY_ROW;
        }
        if (st.invites().isEmpty()) y += PARTY_ROW;
        y += LINE + 6;
        boolean canInvite = staff && st.members().size() < com.mmmo.party.Clans.MAX;
        for (net.minecraft.client.multiplayer.PlayerInfo info : clanCandidates()) {
            MmmoButton invite = addRenderableWidget(new MmmoButton(rx + rw - PARTY_BTN, y - 2, PARTY_BTN, PARTY_ROW - 2, Component.translatable("mmmo.menu.party.invite"), () -> sendClan(com.mmmo.party.ClanActionPayload.INVITE, info.getProfile().getId(), "")));
            invite.active = canInvite;
            y += PARTY_ROW;
        }
    }

    /** 誘える冒険者(サーバーに居て、自分でも同じクランでもない人)。 */
    private List<net.minecraft.client.multiplayer.PlayerInfo> clanCandidates() {
        List<net.minecraft.client.multiplayer.PlayerInfo> out = new ArrayList<>();
        if (minecraft.player == null || minecraft.getConnection() == null) return out;
        com.mmmo.party.ClanStatePayload st = com.mmmo.client.ClientClan.get();
        for (net.minecraft.client.multiplayer.PlayerInfo info : minecraft.getConnection().getOnlinePlayers()) {
            java.util.UUID id = info.getProfile().getId();
            if (id.equals(minecraft.player.getUUID()) || st.members().stream().anyMatch(m -> m.id().equals(id))) continue;
            if (out.size() < PARTY_CANDIDATES) out.add(info);
        }
        return out;
    }

    private void clan(GuiGraphics g, Rect b, int mouseX, int mouseY) {
        if (minecraft.player == null) return;
        clanPerkHover = null;
        com.mmmo.party.ClanStatePayload st = com.mmmo.client.ClientClan.get();
        int half = b.w() / 2 - 6;
        int y = b.y() + LINE + 4;
        if (!st.inClan()) {
            head(g, Component.translatable("mmmo.menu.clan.none"), b.x(), b.y(), half);
            g.drawString(font, Component.translatable("mmmo.menu.clan.create_hint", com.mmmo.party.Clans.NAME_MIN, com.mmmo.party.Clans.NAME_MAX, com.mmmo.party.Clans.CREATE_COST), b.x(), y, UiTheme.MENU_DIM, false);
        } else {
            // 紋章・名前・人数、レベルと経験値
            Component emblem = Component.literal(com.mmmo.party.Clans.EMBLEM_GLYPHS[st.emblemShape()]).withStyle(com.mmmo.party.Clans.EMBLEM_TINTS[st.emblemColor()]);
            Component title = Component.empty().append(emblem).append(" ").append(Component.translatable("mmmo.menu.clan.members", st.name(), st.members().size(), com.mmmo.party.Clans.MAX));
            head(g, title, b.x(), b.y(), half);
            int lv = st.level();
            Component lvText = lv >= com.mmmo.party.Clans.MAX_LEVEL ? Component.translatable("mmmo.menu.clan.level_max", lv)
                    : Component.translatable("mmmo.menu.clan.level", lv, st.exp(), com.mmmo.party.Clans.LEVEL_EXP[lv]);
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, lvText.getString(), half), b.x(), b.y() + LINE + 3, UiTheme.TEXT, false);   // 見出しの線の下(2026-11-25)
            y = b.y() + LINE * 2 + 6;
        }
        for (com.mmmo.party.ClanStatePayload.Member m : st.members()) {
            String head = (m.id().equals(st.leader()) ? "★" : st.officers().contains(m.id()) ? "☆" : "") + m.name();
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, head, half - PARTY_BTN * 3 - 8), b.x(), y, m.online() ? UiTheme.TEXT : UiTheme.TEXT_DISABLED, false);
            y += PARTY_ROW;
        }
        if (st.inClan()) {
            // 週の依頼と特典
            y = Math.max(y, b.y() + LINE * 2 + 6 + PARTY_ROW * 3) + 2;
            head(g, Component.translatable("mmmo.menu.clan.weekly"), b.x(), y, half);
            y += LINE + 3;
            for (com.mmmo.party.Clans.Weekly w : com.mmmo.party.Clans.Weekly.values()) {
                int n = st.weekly()[w.ordinal()];
                Component line = Component.translatable("mmmo.menu.clan.weekly_line", Component.translatable("clan.mmmo.weekly." + w.name().toLowerCase(java.util.Locale.ROOT)), n, w.goal);
                g.drawString(font, com.mmmo.client.ui.UiText.fit(font, line.getString(), half), b.x(), y, n >= w.goal ? UiTheme.TITLE : UiTheme.TEXT, false);
                y += LINE;
            }
            int lv = st.level();
            Component perk = Component.translatable("mmmo.menu.clan.perks", Math.round(com.mmmo.party.Clans.PERK_STEP * 100 * lv));
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, perk.getString(), half), b.x(), y + 2, UiTheme.MENU_DIM, false);
            if (mouseX >= b.x() && mouseX < b.x() + half && mouseY >= y + 1 && mouseY < y + 1 + LINE) clanPerkHover = com.mmmo.client.ui.UiText.split(font, Component.translatable("mmmo.menu.clan.perks_tip",
                    Math.round(com.mmmo.party.Clans.PERK_STEP * 100), com.mmmo.party.Clans.ALLY_LEVEL, Math.round(com.mmmo.party.Clans.ALLY_DAMAGE * 100),
                    com.mmmo.party.Clans.DEATH_LEVEL, com.mmmo.party.Clans.FRAME_LEVEL), 220);
        }
        int rx = partyRightX(b);
        head(g, Component.translatable("mmmo.menu.party.invites"), rx, b.y(), b.right() - rx);
        y = b.y() + LINE + 4;
        if (st.invites().isEmpty()) g.drawString(font, Component.translatable("mmmo.menu.party.no_invites"), rx, y, UiTheme.MENU_DIM, false);
        for (com.mmmo.party.ClanStatePayload.Invite inv : st.invites()) {
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, inv.name(), b.right() - rx - PARTY_BTN * 2 - 6), rx, y, UiTheme.TEXT, false);
            y += PARTY_ROW;
        }
        if (st.invites().isEmpty()) y += PARTY_ROW;
        head(g, Component.translatable("mmmo.menu.party.candidates"), rx, y + 4, b.right() - rx);
        y += LINE + 6;
        List<net.minecraft.client.multiplayer.PlayerInfo> list = clanCandidates();
        if (list.isEmpty()) g.drawString(font, Component.translatable("mmmo.menu.party.no_candidates"), rx, y, UiTheme.MENU_DIM, false);
        for (net.minecraft.client.multiplayer.PlayerInfo info : list) {
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, info.getProfile().getName(), b.right() - rx - PARTY_BTN * 2 - 8), rx, y, UiTheme.TEXT, false);
            y += PARTY_ROW;
        }
        if (clanPerkHover != null) g.renderTooltip(font, clanPerkHover, mouseX, mouseY);
    }

    /** クランの特典の吹き出し(乗せた時)。 */
    private List<FormattedCharSequence> clanPerkHover;

    // ---- 仲間

    private static void send(int kind, java.util.UUID target) {
        PacketDistributor.sendToServer(new com.mmmo.party.PartyActionPayload(kind, target));
    }

    /** 右の欄(招待と、誘える冒険者)の左端。 */
    private static int partyRightX(Rect b) {
        return b.x() + b.w() / 2 + 6;
    }

    /** 誘える冒険者(サーバーに居て、自分でも仲間でもない人)。 */
    private List<net.minecraft.client.multiplayer.PlayerInfo> candidates() {
        List<net.minecraft.client.multiplayer.PlayerInfo> out = new ArrayList<>();
        if (minecraft.player == null || minecraft.getConnection() == null) return out;
        com.mmmo.party.PartyStatePayload st = com.mmmo.client.ClientParty.get();
        for (net.minecraft.client.multiplayer.PlayerInfo info : minecraft.getConnection().getOnlinePlayers()) {
            java.util.UUID id = info.getProfile().getId();
            if (id.equals(minecraft.player.getUUID()) || st.members().stream().anyMatch(m -> m.id().equals(id))) continue;
            if (out.size() < PARTY_CANDIDATES) out.add(info);
        }
        return out;
    }

    /** 仲間の頁のボタン(顔ぶれが変わるたびに作り直す)。並びは party(描く側)と同じ。 */
    private void initParty() {
        if (minecraft == null || minecraft.player == null) return;
        Rect b = body();
        com.mmmo.party.PartyStatePayload st = com.mmmo.client.ClientParty.get();
        java.util.UUID me = minecraft.player.getUUID();
        boolean leader = st.inParty() && st.leader().equals(me);
        int half = b.w() / 2 - 6;
        int y = b.y() + LINE + 4;
        for (com.mmmo.party.PartyStatePayload.Member m : st.members()) {
            if (leader && !m.id().equals(me)) {
                addRenderableWidget(new MmmoButton(b.x() + half - PARTY_BTN * 2 - 2, y - 2, PARTY_BTN, PARTY_ROW - 2, Component.translatable("mmmo.menu.party.promote"), () -> send(com.mmmo.party.PartyActionPayload.PROMOTE, m.id())));
                addRenderableWidget(new MmmoButton(b.x() + half - PARTY_BTN, y - 2, PARTY_BTN, PARTY_ROW - 2, Component.translatable("mmmo.menu.party.kick"), () -> send(com.mmmo.party.PartyActionPayload.KICK, m.id())));
            }
            // 取引の申し込み(依頼者の指示 2026-11-23。/trade <名前> と同じ。8 ブロックまで)。リーダーは「任せる・外す」の左、他は右端
            if (!m.id().equals(me) && m.online())
                addRenderableWidget(new MmmoButton(b.x() + half - PARTY_BTN * (leader ? 3 : 1) - (leader ? 4 : 0), y - 2, PARTY_BTN, PARTY_ROW - 2, Component.translatable("mmmo.menu.party.trade"), () -> requestTrade(m.name())));
            y += PARTY_ROW;
        }
        if (st.inParty()) addRenderableWidget(new MmmoButton(b.x(), b.bottom() - 16, 60, 16, Component.translatable("mmmo.menu.party.leave"), () -> send(com.mmmo.party.PartyActionPayload.LEAVE, me)));
        // パーティ募集の掲示板(依頼者の決定 2026-11-24。どこでも開ける。party/Recruits)
        int rw0 = font.width(Component.translatable("mmmo.recruit.open")) + 12;
        addRenderableWidget(new MmmoButton(b.right() - rw0, b.bottom() - 16, rw0, 16, Component.translatable("mmmo.recruit.open"),
                () -> PacketDistributor.sendToServer(new com.mmmo.party.RecruitActionPayload(com.mmmo.party.RecruitActionPayload.OPEN, "", ""))));
        // 戦闘不能の間だけ: 蘇生を待たずに町へ帰還する
        if (com.mmmo.client.ClientParty.selfDownedTicks() >= 0)
            addRenderableWidget(new MmmoButton(b.x() + 64, b.bottom() - 16, 70, 16, Component.translatable("mmmo.menu.party.give_up"), () -> send(com.mmmo.party.PartyActionPayload.GIVE_UP, me)));
        int rx = partyRightX(b), rw = b.right() - rx;
        y = b.y() + LINE + 4;
        for (com.mmmo.party.PartyStatePayload.Invite inv : st.invites()) {
            addRenderableWidget(new MmmoButton(rx + rw - PARTY_BTN * 2 - 2, y - 2, PARTY_BTN, PARTY_ROW - 2, Component.translatable("mmmo.menu.party.accept"), () -> send(com.mmmo.party.PartyActionPayload.ACCEPT, inv.from())));
            addRenderableWidget(new MmmoButton(rx + rw - PARTY_BTN, y - 2, PARTY_BTN, PARTY_ROW - 2, Component.translatable("mmmo.menu.party.decline"), () -> send(com.mmmo.party.PartyActionPayload.DECLINE, inv.from())));
            y += PARTY_ROW;
        }
        // 誘えるのは、組んでいない時か、リーダーで席が空いている時
        boolean canInvite = !st.inParty() || (leader && st.members().size() < com.mmmo.party.PartyBook.MAX);
        y += LINE + 6;
        for (net.minecraft.client.multiplayer.PlayerInfo info : candidates()) {
            MmmoButton invite = addRenderableWidget(new MmmoButton(rx + rw - PARTY_BTN, y - 2, PARTY_BTN, PARTY_ROW - 2, Component.translatable("mmmo.menu.party.invite"), () -> send(com.mmmo.party.PartyActionPayload.INVITE, info.getProfile().getId())));
            invite.active = canInvite;
            addRenderableWidget(new MmmoButton(rx + rw - PARTY_BTN * 2 - 2, y - 2, PARTY_BTN, PARTY_ROW - 2, Component.translatable("mmmo.menu.party.trade"), () -> requestTrade(info.getProfile().getName())));
            y += PARTY_ROW;
        }
    }

    /** 取引を申し込む(コマンド /trade <名前> を送る。判定・距離・相手への知らせはサーバーの Trade.request)。 */
    private void requestTrade(String name) {
        if (minecraft != null && minecraft.player != null) minecraft.player.connection.sendCommand("trade " + name);
    }

    private void party(GuiGraphics g, Rect b) {
        if (minecraft.player == null) return;
        com.mmmo.party.PartyStatePayload st = com.mmmo.client.ClientParty.get();
        int half = b.w() / 2 - 6;
        head(g, Component.translatable("mmmo.menu.party.members", st.members().size(), com.mmmo.party.PartyBook.MAX), b.x(), b.y(), half);
        int y = b.y() + LINE + 4;
        if (!st.inParty()) g.drawString(font, Component.translatable("mmmo.menu.party.none"), b.x(), y, UiTheme.MENU_DIM, false);
        for (com.mmmo.party.PartyStatePayload.Member m : st.members()) {
            Component cls = Component.translatable("class.mmmo." + (m.classId().isEmpty() ? "none" : m.classId()));
            String head = (m.id().equals(st.leader()) ? "★" : "") + m.name();
            // リーダーの画面はボタンが 3 つ(取引・任せる・外す)なので、名前と職の欄をその分だけ左へ
            boolean leader = minecraft.player != null && st.inParty() && st.leader().equals(minecraft.player.getUUID());
            int btns = leader ? PARTY_BTN * 3 + 4 : PARTY_BTN * 2 + 2;
            Component info = cls.copy().append(" ").append(Component.translatable("mmmo.hud.level", m.level()));
            int infoX = b.x() + half - btns - 4 - font.width(info);
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, head, Math.max(0, infoX - b.x() - 4)), b.x(), y, m.online() ? UiTheme.TEXT : UiTheme.TEXT_DISABLED, false);
            g.drawString(font, info, infoX, y, UiTheme.MENU_DIM, false);
            y += PARTY_ROW;
        }
        int rx = partyRightX(b);
        head(g, Component.translatable("mmmo.menu.party.invites"), rx, b.y(), b.right() - rx);
        y = b.y() + LINE + 4;
        if (st.invites().isEmpty()) g.drawString(font, Component.translatable("mmmo.menu.party.no_invites"), rx, y, UiTheme.MENU_DIM, false);
        for (com.mmmo.party.PartyStatePayload.Invite inv : st.invites()) {
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, inv.name(), b.right() - rx - PARTY_BTN * 2 - 6), rx, y, UiTheme.TEXT, false);
            y += PARTY_ROW;
        }
        if (st.invites().isEmpty()) y += PARTY_ROW;
        head(g, Component.translatable("mmmo.menu.party.candidates"), rx, y + 4, b.right() - rx);
        y += LINE + 6;
        List<net.minecraft.client.multiplayer.PlayerInfo> list = candidates();
        if (list.isEmpty()) g.drawString(font, Component.translatable("mmmo.menu.party.no_candidates"), rx, y, UiTheme.MENU_DIM, false);
        for (net.minecraft.client.multiplayer.PlayerInfo info : list) {
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, info.getProfile().getName(), b.right() - rx - PARTY_BTN * 2 - 8), rx, y, UiTheme.TEXT, false);
            y += PARTY_ROW;
        }
    }

    // ---- 状態

    /**
     * 状態の頁(2026-11-24 作り直し。理論書 P2・P4・P6・P7): 左 = 冒険者(職・レベル・所持金・経験値・極め)と能力の振り分け(5 つで 1 塊)、
     * 右 = 能力値(6 つを 2 列)とスキル(2 列 × 3 段。説明は乗せた時の吹き出し: 段階的な開示)。字は全部等倍、弱い字も対比 4.5:1 以上。
     */
    private void status(GuiGraphics g, Rect b, int mouseX, int mouseY) {
        LocalPlayer p = minecraft.player;
        if (p == null) return;
        PlayerRpgPayload rpg = ClientPlayerRpg.get();
        Rect left = statusLeft(b), right = statusRight(b);
        int x = left.x(), y = left.y(), lw = left.w();
        Component cls = rpg.job().isEmpty() ? Component.translatable("class.mmmo." + (rpg.classId().isEmpty() ? "none" : rpg.classId()))
                : Component.translatable("job.mmmo." + rpg.job());
        net.minecraft.network.chat.MutableComponent head = cls.copy().append("  ").append(Component.translatable("mmmo.hud.level", rpg.level()));
        Component money = Component.translatable("mmmo.vel", com.mmmo.client.ClientWallet.get());
        int headRoom = lw - font.width(money) - 6;
        // 同行補正の間は、補正後のレベルも出す。所持金に重なるなら短い形(→ Lv)、それでも入らなければ「…」で、全文は乗せた時の吹き出し(2026-11-23)
        Component fullHead = head;
        if (rpg.syncLevel() != rpg.level()) {
            fullHead = head.copy().append(" ").append(Component.translatable("mmmo.menu.sync_level", rpg.syncLevel()));
            head = font.width(fullHead) <= headRoom ? fullHead.copy() : head.append(" ").append(Component.translatable("mmmo.menu.sync_level_short", rpg.syncLevel()));
        }
        String shown = com.mmmo.client.ui.UiText.fit(font, head.getString(), headRoom);
        UiDraw.text(g, font, Component.literal(shown), x, y, UiTheme.TITLE);
        if (!shown.equals(fullHead.getString()) && mouseX >= x && mouseX < x + headRoom && mouseY >= y - 1 && mouseY < y + 10) headHover = com.mmmo.client.ui.UiText.split(font, fullHead, 220);
        else headHover = null;
        g.drawString(font, money, x + lw - font.width(money), y, UiTheme.TEXT, false);
        y += LINE + 2;
        UiDraw.gauge(g, new Rect(x, y, lw, 8), rpg.expToNext() > 0 ? (float) rpg.exp() / rpg.expToNext() : 0F, UiTheme.EXP);
        y += 11;
        Component expText = Component.translatable("mmmo.menu.exp", rpg.exp(), rpg.expToNext());
        g.drawString(font, expText, x, y, UiTheme.MENU_DIM, false);
        // 職の極め(経験値の行の右。見出し・小さいゲージ・極め度。乗せると中身)
        masteryHover = null;
        com.mmmo.playerclass.MasteryPayload ms = com.mmmo.client.ClientMastery.get();
        if (!ms.source().isEmpty()) {
            String val = Math.round(ms.degree() * 100) + "%";
            Component label = Component.translatable("mmmo.menu.mastery");
            int rr = x + lw, vx = rr - font.width(val), room = vx - (x + font.width(expText) + 6);
            int gw = Math.min(24, room - 8 - font.width(label));
            int lx = vx;
            if (gw >= 8) {
                int gx = vx - 4 - gw;
                lx = gx - 4 - font.width(label);
                g.drawString(font, label, lx, y, UiTheme.MENU_DIM, false);
                UiDraw.gauge(g, new Rect(gx, y + 1, gw, 6), ms.degree(), UiTheme.EXP);
            } else if (room >= font.width(label) + 4) {
                lx = vx - 4 - font.width(label);
                g.drawString(font, label, lx, y, UiTheme.MENU_DIM, false);
            }
            g.drawString(font, val, vx, y, UiTheme.TEXT, false);
            if (mouseX >= lx && mouseX < rr && mouseY >= y - 1 && mouseY < y + 10) masteryHover = masteryTip(ms);
        }
        // 能力の振り分け(残りの点・ステータスごとの点・今の効果・「+」。振った時点で確定: 理論書の決定)
        y = statsY(b);
        Component pts = Component.translatable("mmmo.menu.stat_points", rpg.unspent());
        section(g, Component.translatable("mmmo.menu.stats"), x, y, lw, pts, rpg.unspent() > 0 ? UiTheme.TITLE : UiTheme.MENU_DIM);
        y += SECTION_H;
        for (Stat s : Stat.values()) {
            g.drawString(font, Component.translatable(s.nameKey()), x, y + 1, UiTheme.MENU_DIM, false);
            g.drawString(font, String.valueOf(rpg.stat(s)), x + 32, y + 1, UiTheme.TEXT, false);
            String effect = statEffect(rpg, s);
            g.drawString(font, effect, x + lw - font.width(effect), y + 1, UiTheme.TEXT, false);
            y += STAT_ROW;
        }
        List<FormattedCharSequence> tip = masteryHover != null ? masteryHover : headHover;

        // 右: 能力値(2 列)
        int rx = right.x(), rw = right.w(), ry = right.y();
        section(g, Component.translatable("mmmo.menu.values"), rx, ry, rw, null, 0);
        ry += SECTION_H;
        AttributeInstance mana = p.getAttribute(AttributeRegistry.MAX_MANA);
        String[][] values = {
                {"mmmo.menu.hp", Mth.ceil(p.getHealth()) + " / " + Mth.ceil(p.getMaxHealth())},
                {"mmmo.menu.mana", ClientMagicData.getPlayerMana() + " / " + (mana != null ? Mth.floor(mana.getValue()) : 0)},
                {"mmmo.menu.crit_chance", percent(p.getAttributeValue(ModAttributes.CRIT_CHANCE))},
                {"mmmo.menu.crit_damage", Math.round(p.getAttributeValue(ModAttributes.CRIT_DAMAGE) * 100) + "%"},
                {"mmmo.menu.reduction", percent(p.getAttributeValue(ModAttributes.DAMAGE_REDUCTION))},
                {"mmmo.menu.evasion", percent(p.getAttributeValue(ModAttributes.EVASION))}};
        // 「クリティカル倍率」が 2 列だと切れるので 1 列にする(用語の統一 2026-12-08)
        int colW = rw;
        for (int i = 0; i < values.length; i++) {
            int cx = rx, cy = ry + i * 11;
            String v = values[i][1];
            int vw = font.width(v);
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, Component.translatable(values[i][0]).getString(), colW - vw - 4), cx, cy, UiTheme.MENU_DIM, false);
            g.drawString(font, v, cx + colW - vw, cy, UiTheme.TEXT, false);
        }
        ry += 11 * values.length + 4;

        // 右: スキル(2 列 × 3 段。名前とキー・待ち時間。説明は吹き出し)
        section(g, Component.translatable("mmmo.menu.skills"), rx, ry, rw, null, 0);
        ry += SECTION_H;
        SkillStatePayload st = ClientSkillState.get();
        int cellW = (rw - 6) / 2, cellH = 22;
        for (int i = 0; i < st.skills().size(); i++) {
            String id = st.skills().get(i);
            int cx = rx + (i % 2) * (cellW + 6), cy = ry + (i / 2) * cellH;
            UiDraw.inset(g, new Rect(cx, cy, 20, 20));
            if (id.isEmpty()) {
                g.drawString(font, Component.translatable("mmmo.menu.no_skill"), cx + 24, cy + 6, UiTheme.MENU_DIM, false);
                continue;
            }
            g.blit(UiSprites.skillIcon(id), cx + 2, cy + 2, 0, 0, 16, 16, 16, 16);
            Component name = skillName(id);
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, name.getString(), cellW - 26), cx + 24, cy + 1, UiTheme.TEXT, false);
            Component key = i < SkillKeys.KEYS.length ? keyHint(SkillKeys.KEYS[i]) : Component.empty();
            int total = i < st.total().size() ? st.total().get(i) : 0;
            Component sub = key.getString().isEmpty() ? Component.empty() : Component.translatable("mmmo.menu.skill_key", key);
            if (total > 0) sub = sub.copy().append(sub.getString().isEmpty() ? "" : "  ").append(Component.translatable("mmmo.menu.cooldown", total / 20));
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, sub.getString(), cellW - 26), cx + 24, cy + 11, UiTheme.MENU_DIM, false);
            if (mouseX >= cx && mouseX < cx + cellW && mouseY >= cy && mouseY < cy + cellH - 2)
                tip = com.mmmo.client.ui.UiText.split(font, name.copy().append("\n").append(skillDesc(id)), 220);
        }
        if (tip != null) g.renderTooltip(font, tip, mouseX, mouseY);
    }

    /** スキルの名前(権能の枠 break_* はデザリアの部品の名前)。 */
    private static Component skillName(String id) {
        return Component.translatable(id.startsWith(com.mmmo.desaria.Breaks.BREAK) ? "desaria.mmmo.part." + id : "skill.mmmo." + id);
    }

    private static Component skillDesc(String id) {
        return Component.translatable((id.startsWith(com.mmmo.desaria.Breaks.BREAK) ? "desaria.mmmo.part." : "skill.mmmo.") + id + ".desc");
    }

    /** ステータスの今の効果(サーバーが計算した量)。 */
    private static String statEffect(PlayerRpgPayload rpg, Stat s) {
        return switch (s) {
            case STRENGTH -> Component.translatable("mmmo.menu.stat_effect.str", percent(rpg.effect(PlayerRpgPayload.StatEffect.ATTACK))).getString();
            case INTELLECT -> Component.translatable("mmmo.menu.stat_effect.int", percent(rpg.effect(PlayerRpgPayload.StatEffect.SPELL))).getString();
            case DEXTERITY -> Component.translatable("mmmo.menu.stat_effect.dex", percent(rpg.effect(PlayerRpgPayload.StatEffect.CRIT))).getString();
            case DEFENSE -> Component.translatable("mmmo.menu.stat_effect.def", percent(rpg.effect(PlayerRpgPayload.StatEffect.REDUCE))).getString();
            case AGILITY -> Component.translatable("mmmo.menu.stat_effect.agi", percent(rpg.effect(PlayerRpgPayload.StatEffect.EVADE))).getString();
        };
    }

    /** 割合の表示(0.0525 → 5.25%。末尾の 0 は落とす)。 */
    private static String percent(double v) {
        String s = String.format("%.2f", v * 100);
        if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s + "%";
    }

    /** 乗せている時の、極めの中身(状態の頁を描く間だけ)。 */
    private List<FormattedCharSequence> masteryHover;
    /** 状態の見出し(職とレベル)が縮んだ時の全文。 */
    private List<FormattedCharSequence> headHover;

    /** 極めの効果の量(効果の種類ごとの見せ方)。 */
    private static String masteryEffect(com.mmmo.playerclass.MasteryPayload ms) {
        double k = switch (ms.effect()) {
            case "leech" -> com.mmmo.playerclass.Mastery.LEECH_RATIO;
            case "shield" -> com.mmmo.playerclass.Mastery.SHIELD_RATIO;
            default -> 1.0;
        };
        return "+" + percent(ms.bonus() * k);
    }

    /** 極めの中身(乗せた時の吹き出し)。 */
    private List<FormattedCharSequence> masteryTip(com.mmmo.playerclass.MasteryPayload ms) {
        List<Component> lines = new java.util.ArrayList<>();
        lines.add(Component.translatable("mmmo.mastery.tip.title", Math.round(ms.degree() * 100) + "%").withStyle(st -> st.withColor(UiTheme.TITLE & 0xFFFFFF)));
        lines.add(Component.translatable("mmmo.mastery.tip.source", Component.translatable("mmmo.mastery.source." + ms.source())));
        if (!ms.cond().isEmpty()) lines.add(Component.translatable("mmmo.mastery.tip.cond", Component.translatable("mmmo.mastery.cond." + ms.cond())));
        String eff = masteryEffect(ms).substring(1);
        lines.add(Component.translatable("mmmo.mastery.tip.effect", Component.translatable("mmmo.mastery.effect." + ms.effect(), eff)));
        lines.add(Component.translatable("mmmo.mastery.tip.drawback", Component.translatable("mmmo.mastery.drawback." + ms.drawback(), percent(ms.penalty()))));
        if (ms.has(com.mmmo.playerclass.MasteryPayload.SPROUT)) lines.add(Component.translatable("mmmo.mastery.tip.sprout"));
        if (ms.has(com.mmmo.playerclass.MasteryPayload.RESONANT)) lines.add(Component.translatable("mmmo.mastery.tip.resonant"));
        if (ms.has(com.mmmo.playerclass.MasteryPayload.ARMOR)) lines.add(Component.translatable("mmmo.mastery.tip.armor"));
        if (ms.has(com.mmmo.playerclass.MasteryPayload.MORPH)) lines.add(Component.translatable("mmmo.mastery.tip.morph"));
        if (ms.has(com.mmmo.playerclass.MasteryPayload.LOOSE) && !ms.cond().isEmpty())
            lines.add(Component.translatable("mmmo.mastery.tip.loose", Component.translatable("mmmo.mastery.cond." + ms.cond() + ".loose")));
        if (com.mmmo.playerclass.Mastery.DESARIA) {   // デザリアとの絡みは一旦止めている(2026-11-16)
            lines.add(Component.translatable("mmmo.mastery.tip.final").withStyle(st -> st.withColor(UiTheme.MENU_DIM & 0xFFFFFF)));
            lines.add(Component.translatable("mmmo.mastery.tip.rewrite").withStyle(st -> st.withColor(UiTheme.MENU_DIM & 0xFFFFFF)));
        }
        List<FormattedCharSequence> out = new java.util.ArrayList<>();
        for (Component c : lines) out.addAll(com.mmmo.client.ui.UiText.split(font, c, 220));
        return out;
    }

    private int stat(GuiGraphics g, int x, int y, int w, String key, String value) {
        g.drawString(font, Component.translatable(key), x, y, UiTheme.MENU_DIM, false);
        g.drawString(font, value, x + w - 8 - font.width(value), y, UiTheme.TEXT, false);
        return y + LINE;
    }

    private List<FormattedCharSequence> wrap(Component text, int w, int maxLines) {
        return com.mmmo.client.ui.UiText.clamp(font, text, w, maxLines);
    }

    // ---- 依頼

    /** 依頼の頁の 1 行。並びは Wynncraft と同じ: 進行中 → 受けられる → まだ受けられない(レベル不足)→ 終えた(依頼者の決定 2026-11-17)。y と h は頁の上からの画素。 */
    private record QuestRow(int kind, String id, int y, int h, Object data) {
        static final int ACTIVE = 0, HEADING = 1, OFFER = 2, LOCKED = 3, DONE = 4;
    }

    /** 右に置くボタンの幅(名前の行が重ならないように空ける)と、状態の印の幅。 */
    private static final int QUEST_BTN = 40, OFFER_DESC_LINES = 2, QUEST_MARK = 10;
    /** 状態の印の色: 進行中・受けられる・まだ受けられない・終えた。 */
    private static final int[] QUEST_MARK_COLOR = {0xFFD08A2C, 0xFF4E9A3A, 0xFF8A8478, 0xFF6A6458};
    private static final String[] QUEST_MARK_GLYPH = {"!", "+", "×", "✔"};

    /** 依頼の頁の道具の段(探す・絞る・並べ替え)の高さ。 */
    private static final int QUEST_TOOL_H = 18, QUEST_SEARCH_W = 120, QUEST_TOOL_BTN = 84;

    /** 依頼の行を描く所(道具の段の下)。 */
    private Rect questBody() {
        Rect b = body();
        return new Rect(b.x(), b.y() + QUEST_TOOL_H, b.w(), b.h() - QUEST_TOOL_H);
    }

    private List<QuestRow> questRows(Rect b) {
        QuestSyncPayload qs = ClientQuests.get();
        List<QuestRow> rows = new ArrayList<>();
        int[] y = {0};
        java.util.function.BiConsumer<String, Integer> heading = (key, n) -> {
            rows.add(new QuestRow(QuestRow.HEADING, key, y[0], LINE + 4, n));
            y[0] += LINE + 4;
        };
        // 検索・絞り込み・並べ替え(群の並びは Wynncraft のまま、群の中だけを並べ替える: ui/QuestFilter)
        List<com.mmmo.ui.QuestFilter.Entry> all = new ArrayList<>();
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        // 進行中(追っている依頼を先に)
        List<QuestSyncPayload.Quest> active = new ArrayList<>(qs.quests());
        active.sort(java.util.Comparator.comparing((QuestSyncPayload.Quest q) -> !q.id().equals(ClientQuests.tracked())).thenComparing(QuestSyncPayload.Quest::id));
        for (QuestSyncPayload.Quest q : active) {
            all.add(new com.mmmo.ui.QuestFilter.Entry(com.mmmo.ui.QuestFilter.Group.ACTIVE, q.id(), QuestText.title(q.id()).getString(), 0,
                    q.turnIn().isEmpty() ? "" : Component.translatable(com.mmmo.npc.NpcDef.nameKey(q.turnIn())).getString()));
            data.put("A" + q.id(), q);
        }
        for (QuestSyncPayload.Offer o : qs.offers()) {
            all.add(new com.mmmo.ui.QuestFilter.Entry(o.locked() ? com.mmmo.ui.QuestFilter.Group.LOCKED : com.mmmo.ui.QuestFilter.Group.OFFER, o.id(),
                    QuestText.title(o.id()).getString(), o.level(), Component.translatable(com.mmmo.npc.NpcDef.nameKey(o.npc())).getString()));
            data.put("O" + o.id(), o);
        }
        for (String id : qs.done()) all.add(new com.mmmo.ui.QuestFilter.Entry(com.mmmo.ui.QuestFilter.Group.DONE, id, QuestText.title(id).getString(), 0, ""));
        List<com.mmmo.ui.QuestFilter.Entry> shown = com.mmmo.ui.QuestFilter.apply(all, questQuery, questShow, questSort);
        com.mmmo.ui.QuestFilter.Group last = null;
        for (com.mmmo.ui.QuestFilter.Entry e : shown) {
            if (e.group() != last) {
                last = e.group();
                com.mmmo.ui.QuestFilter.Group gr = last;
                heading.accept(switch (gr) {
                    case ACTIVE -> "mmmo.menu.quest.active";
                    case OFFER -> "mmmo.menu.quest.offers";
                    case LOCKED -> "mmmo.menu.quest.locked";
                    case DONE -> "mmmo.menu.quest.done";
                }, (int) shown.stream().filter(x -> x.group() == gr).count());
            }
            switch (e.group()) {
                case ACTIVE -> {
                    QuestSyncPayload.Quest q = (QuestSyncPayload.Quest) data.get("A" + e.id());
                    int h = LINE + com.mmmo.client.ui.UiText.split(font, QuestText.desc(q.id()), b.w() - 6).size() * 9 + 2
                            + (q.ready() ? LINE : 0) + q.goals().size() * LINE + 6;
                    rows.add(new QuestRow(QuestRow.ACTIVE, q.id(), y[0], h, q));
                    y[0] += h;
                }
                case OFFER, LOCKED -> {
                    QuestSyncPayload.Offer o = (QuestSyncPayload.Offer) data.get("O" + e.id());
                    int lines = Math.min(OFFER_DESC_LINES, com.mmmo.client.ui.UiText.split(font, QuestText.desc(o.id()), b.w() - 6).size());
                    int h = LINE + 9 + 9 + lines * 9 + 6;   // 報酬の行(2026-11-21)
                    rows.add(new QuestRow(o.locked() ? QuestRow.LOCKED : QuestRow.OFFER, o.id(), y[0], h, o));
                    y[0] += h;
                }
                case DONE -> {
                    rows.add(new QuestRow(QuestRow.DONE, e.id(), y[0], LINE, null));
                    y[0] += LINE;
                }
            }
        }
        return rows;
    }

    /** 見せる行(questTop から、頁に全部収まる所まで)と、その画面の y。 */
    private List<int[]> visibleQuestRows(Rect b, List<QuestRow> rows) {
        List<int[]> out = new ArrayList<>();
        if (rows.isEmpty()) return out;
        questTop = Mth.clamp(questTop, 0, rows.size() - 1);
        int base = rows.get(questTop).y();
        for (int i = questTop; i < rows.size(); i++) {
            int y = b.y() + rows.get(i).y() - base;
            int need = rows.get(i).kind() == QuestRow.ACTIVE || rows.get(i).kind() == QuestRow.OFFER || rows.get(i).kind() == QuestRow.LOCKED ? rows.get(i).h() - 6 : rows.get(i).h();
            if (y + need > b.bottom() && i > questTop) break;
            out.add(new int[] {i, y});
        }
        return out;
    }

    private void initQuests() {
        // 道具の段: 探す(依頼と頼んだ人の名前)・絞る・並べ替え(2026-11-25)
        Rect tb = body();
        questSearch = addRenderableWidget(new net.minecraft.client.gui.components.EditBox(font, tb.x(), tb.y(), QUEST_SEARCH_W, 14, Component.translatable("mmmo.menu.quest.search")));
        questSearch.setMaxLength(24);
        questSearch.setValue(questQuery);
        questSearch.setHint(Component.translatable("mmmo.menu.quest.search"));
        questSearch.setResponder(v -> {
            if (v.equals(questQuery)) return;
            questQuery = v;
            questTop = 0;
            rebuildWidgets();
        });
        if (questSearchFocus) setFocused(questSearch);
        questSearchFocus = false;
        addRenderableWidget(new MmmoButton(tb.x() + QUEST_SEARCH_W + 6, tb.y(), QUEST_TOOL_BTN, 14,
                Component.translatable("mmmo.menu.quest.show." + questShow.name().toLowerCase(java.util.Locale.ROOT)), () -> {
            questShow = questShow.next();
            questTop = 0;
            rebuildWidgets();
        }).style(MmmoButton.Style.MENU));
        addRenderableWidget(new MmmoButton(tb.x() + QUEST_SEARCH_W + 6 + QUEST_TOOL_BTN + 4, tb.y(), QUEST_TOOL_BTN, 14,
                Component.translatable("mmmo.menu.quest.sort." + questSort.name().toLowerCase(java.util.Locale.ROOT)), () -> {
            questSort = questSort.next();
            questTop = 0;
            rebuildWidgets();
        }).style(MmmoButton.Style.MENU));
        Rect b = questBody();
        List<QuestRow> rows = questRows(b);
        for (int[] v : visibleQuestRows(b, rows)) {
            QuestRow r = rows.get(v[0]);
            int y = v[1];
            if (r.kind() == QuestRow.ACTIVE) {
                boolean armed = abandonArmed.equals(r.id());
                addRenderableWidget(new MmmoButton(b.right() - QUEST_BTN, y - 2, QUEST_BTN, 12,
                        Component.translatable(armed ? "mmmo.menu.quest.abandon_confirm" : "mmmo.menu.quest.abandon"), () -> {
                    if (abandonArmed.equals(r.id())) {
                        abandonArmed = "";
                        PacketDistributor.sendToServer(new com.mmmo.quest.QuestActionPayload(com.mmmo.quest.QuestActionPayload.ABANDON, r.id()));
                    } else {
                        abandonArmed = r.id();
                    }
                    rebuildWidgets();
                }));
                // 追う(道しるべ・地図の線をこの依頼へ。依頼者の決定 2026-11-17)
                boolean tracked = r.id().equals(ClientQuests.tracked());
                addRenderableWidget(new MmmoButton(b.right() - QUEST_BTN * 2 - 4, y - 2, QUEST_BTN, 12,
                        Component.translatable(tracked ? "mmmo.menu.quest.tracking" : "mmmo.menu.quest.track"), () -> {
                    ClientQuests.track(r.id());
                    rebuildWidgets();
                }).style(MmmoButton.Style.TAB).selected(tracked));
            } else if (r.kind() == QuestRow.OFFER) {
                addRenderableWidget(new MmmoButton(b.right() - QUEST_BTN, y - 2, QUEST_BTN, 12, Component.translatable("mmmo.menu.quest.accept"),
                        () -> PacketDistributor.sendToServer(new com.mmmo.quest.QuestActionPayload(com.mmmo.quest.QuestActionPayload.ACCEPT, r.id()))));
            }
        }
    }

    /** 状態の印(色の四角と記号)。 */
    private void questMark(GuiGraphics g, int kind, int x, int y) {
        int k = kind == QuestRow.ACTIVE ? 0 : kind == QuestRow.OFFER ? 1 : kind == QuestRow.LOCKED ? 2 : 3;
        g.fill(x, y - 1, x + 8, y + 8, QUEST_MARK_COLOR[k]);
        g.drawString(font, QUEST_MARK_GLYPH[k], x + 4 - font.width(QUEST_MARK_GLYPH[k]) / 2, y, 0xFFFFFFFF, false);
    }

    private void quests(GuiGraphics g, Rect b) {
        List<QuestRow> rows = questRows(b);
        if (rows.isEmpty()) {
            QuestSyncPayload qs = ClientQuests.get();
            boolean none = qs.quests().isEmpty() && qs.offers().isEmpty() && qs.done().isEmpty();
            UiDraw.textCentered(g, font, Component.translatable(none ? "mmmo.menu.no_quest" : "mmmo.menu.quest.no_match"), b.centerX(), b.centerY() - 4, UiTheme.MENU_DIM);
            return;
        }
        List<int[]> vis = visibleQuestRows(b, rows);
        for (int[] v : vis) {
            QuestRow r = rows.get(v[0]);
            int y = v[1];
            int x = b.x() + QUEST_MARK;
            if (r.kind() == QuestRow.HEADING) {
                head(g, Component.translatable(r.id(), r.data()), b.x(), y + 2, b.w());
                continue;
            }
            questMark(g, r.kind(), b.x(), y);
            if (r.kind() == QuestRow.DONE) {
                g.drawString(font, com.mmmo.client.ui.UiText.fit(font, QuestText.title(r.id()).getString(), b.w() - QUEST_MARK), x, y, UiTheme.MENU_DIM, false);
                continue;
            }
            if (r.kind() == QuestRow.OFFER || r.kind() == QuestRow.LOCKED) {
                QuestSyncPayload.Offer o = (QuestSyncPayload.Offer) r.data();
                boolean locked = r.kind() == QuestRow.LOCKED;
                int titleW = b.w() - QUEST_MARK - (locked ? 0 : QUEST_BTN + 4);
                g.drawString(font, com.mmmo.client.ui.UiText.fit(font, QuestText.title(o.id()).getString(), titleW), x, y, locked ? UiTheme.MENU_DIM : UiTheme.TITLE, false);
                y += LINE;
                g.drawString(font, com.mmmo.client.ui.UiText.fit(font, Component.translatable(locked ? "mmmo.menu.quest.locked_info" : "mmmo.menu.quest.offer_info", o.level(),
                        Component.translatable(com.mmmo.npc.NpcDef.nameKey(o.npc()))).getString(), b.w() - QUEST_MARK), x, y, UiTheme.MENU_DIM, false);
                y += 9;
                // 報酬(受ける前に見せる: 依頼者の指示 2026-11-21)
                g.drawString(font, com.mmmo.client.ui.UiText.fit(font, Component.translatable("mmmo.quest.reward_preview", o.exp(), o.vel()).getString(), b.w() - QUEST_MARK), x, y,
                        locked ? UiTheme.MENU_DIM : UiTheme.TEXT_REPORT, false);
                y += 9;
                for (FormattedCharSequence line : com.mmmo.client.ui.UiText.clamp(font, QuestText.desc(o.id()), b.w() - QUEST_MARK, OFFER_DESC_LINES)) {
                    g.drawString(font, line, x, y, locked ? UiTheme.MENU_DIM : UiTheme.TEXT, false);
                    y += 9;
                }
                continue;
            }
            QuestSyncPayload.Quest q = (QuestSyncPayload.Quest) r.data();
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, QuestText.title(q.id()).getString(), b.w() - QUEST_MARK - QUEST_BTN * 2 - 8), x, y, UiTheme.TITLE, false);
            y += LINE;
            for (FormattedCharSequence line : com.mmmo.client.ui.UiText.split(font, QuestText.desc(q.id()), b.w() - 6)) {
                g.drawString(font, line, b.x() + 6, y, UiTheme.TEXT, false);
                y += 9;
            }
            y += 2;
            if (q.ready()) {
                g.drawString(font, QuestText.report(q), b.x() + 6, y, UiTheme.TEXT_REPORT, false);
                y += LINE;
            }
            for (QuestSyncPayload.Goal goal : q.goals()) {
                boolean done = QuestText.done(goal);
                g.drawString(font, Component.literal(done ? "✔ " : "・").append(QuestText.goal(goal)), b.x() + 6, y, done ? UiTheme.TEXT_DONE : UiTheme.TEXT, false);
                y += LINE;
            }
        }
        // まだ下・上に行がある印(ホイールで送る)
        if (!vis.isEmpty() && vis.get(vis.size() - 1)[0] < rows.size() - 1) g.drawString(font, "▼", b.right() - 8, b.bottom() - 8, UiTheme.MENU_DIM, false);
        if (questTop > 0) g.drawString(font, "▲", b.right() - 8, b.y() - 10, UiTheme.MENU_DIM, false);
    }

    // ---- 地図

    // ---- 地図の頁(拡大と移動、施設・狩場・依頼・仲間の印と切替、目印、カーソルの座標)

    /** @param tip カーソルを合わせた時の文、label = 印のそばに書く文(null = 書かない) */
    private record Marker(double x, double z, int color, Component tip, int size, Component label, ResourceLocation icon) {
        Marker(double x, double z, int color, Component tip, int size, Component label) {
            this(x, z, color, tip, size, label, null);
        }
    }

    /** 施設の印の絵の大きさ(GUI の画素)と、絵で出し始める拡大(依頼者の提案 2026-11-13)。 */
    private static final int ICON_SIZE = 14, ICON_ZOOM = 2;   // 32x32 に描き直した(2026-12-13)

    /** 拡大の範囲と、ホイール 1 段の倍率(滑らかに動かす。依頼者 2026-12-13)。 */
    private static final double MAP_ZOOM_MIN = 1, MAP_ZOOM_MAX = 32, MAP_ZOOM_STEP = 1.5;
    /** 拡大の追いつく速さ(1 秒あたり)。 */
    private static final double MAP_EASE = 14;
    /** 区画の細かい絵を重ね始める細かさ(画面の実の画素 / ブロック)。全体の絵(OVERVIEW_PPB)では粗くなる所から。 */
    private static final double MAP_TILE_DENSITY = 1.0;
    /** 建物の輪郭と施設の名前を出し始める拡大。 */
    private static final int MAP_DETAIL_ZOOM = 4;
    /** 印の切替(画面を開き直しても残る)。 */
    private static boolean mapFacility = true, mapZones = true, mapQuests = true, mapParty = true;
    /** 目印(右クリックで置く。世界の x・z。無ければ null)。 */
    private static double[] waypoint;
    /** 転移の行き先(1 回目のクリックで選び、2 回目で転移する)。 */
    private String travelArmed;
    /** 今の拡大と、目指す拡大。中心は地図の面の座標(横 = x、縦 = mapPy)。 */
    private double mapZoom = 1, zoomTarget = 1;
    private double mapCx, mapCy, cxTarget, cyTarget;
    /** ホイールの時: カーソルの下の点(地図の面)と画面の位置。拡大の間そこを動かさない。 */
    private double anchorX, anchorY, anchorSx, anchorSy;
    private boolean anchored;
    private long mapFrame;
    /** 地図を開いた時に現在地へ寄せたか(地図の頁を開くたびに 1 回。依頼者の指示 2026-11-13)。 */
    private boolean mapCentered;

    /** 世界を出た時。 */
    public static void clearWaypoint() {
        waypoint = null;
    }

    /** 目印(無ければ null)。ミニマップも出す。 */
    public static double[] waypoint() {
        return waypoint;
    }

    private Rect mapRect() {
        Rect b = body();
        int side = Math.min(b.w(), b.h());
        return new Rect(b.centerX() - side / 2, b.y(), side, side);
    }

    private static boolean over(Rect r, double x, double y) {
        return x >= r.x() && x < r.right() && y >= r.y() && y < r.bottom();
    }

    private boolean mapUsable() {
        return tab == Tab.MAP && minecraft != null && minecraft.player != null && minecraft.level != null && minecraft.level.dimension().equals(ModDimensions.WORLD);
    }

    /** 見ている範囲が地図からはみ出さないように、中心を寄せる。 */
    private void clampMap() {
        Rect m = mapRect();
        double s = mapScale(m, mapZoom);
        double[] c = clampCenter(m, s, mapCx, mapCy);
        mapCx = c[0];
        mapCy = c[1];
    }

    /** 中心 (cx, cy) を地図の上に留める(斜めの地図は縦が縮むので、端を真ん中まで寄せられるように、中心だけを地図の範囲に収める)。 */
    private static double[] clampCenter(Rect m, double s, double cx, double cy) {
        double x0 = WorldMap.MIN_X, x1 = WorldMap.MIN_X + WorldMap.HALF * 2.0;
        double y0 = mapPy(WorldMap.MIN_Z, ObliqueMap.BASE), y1 = mapPy(WorldMap.MIN_Z + WorldMap.HALF * 2.0, ObliqueMap.BASE);
        double hx = m.w() / 2.0 / s, hy = m.h() / 2.0 / s;
        // 地図より広く見える時は真ん中(全体の表示)
        return new double[] {x1 - x0 <= hx * 2 ? (x0 + x1) / 2 : Mth.clamp(cx, x0, x1), y1 - y0 <= hy * 2 ? (y0 + y1) / 2 : Mth.clamp(cy, y0, y1)};
    }

    /** 1 ブロックの GUI の画素(拡大 zoom の時)。 */
    private static double mapScale(Rect m, double zoom) {
        return m.w() * zoom / (WorldMap.HALF * 2.0);
    }

    /** 中心と拡大を、目指す所へ寄せる(滑らかに。毎フレーム)。 */
    private void easeMap(Rect m) {
        long now = net.minecraft.Util.getMillis();
        double dt = mapFrame == 0 ? 0 : Math.min(0.1, (now - mapFrame) / 1000.0);
        mapFrame = now;
        double k = 1 - Math.exp(-MAP_EASE * dt);
        mapZoom = Math.exp(Mth.lerp(k, Math.log(mapZoom), Math.log(zoomTarget)));
        if (Math.abs(Math.log(mapZoom / zoomTarget)) < 0.002) mapZoom = zoomTarget;
        double s = mapScale(m, mapZoom);
        if (anchored) {
            mapCx = anchorX - (anchorSx - m.centerX()) / s;
            mapCy = anchorY - (anchorSy - m.centerY()) / s;
            if (mapZoom == zoomTarget) anchored = false;
        } else {
            mapCx = Mth.lerp(k, mapCx, cxTarget);
            mapCy = Mth.lerp(k, mapCy, cyTarget);
        }
        clampMap();
        if (anchored || mapZoom != zoomTarget) {
            cxTarget = mapCx;
            cyTarget = mapCy;
        }
    }

    /** ホイール: カーソルの下を動かさずに拡大する。 */
    private void zoomAt(double zoom, double mouseX, double mouseY) {
        Rect m = mapRect();
        double s = mapScale(m, mapZoom);
        anchorX = mapCx + (mouseX - m.centerX()) / s;
        anchorY = mapCy + (mouseY - m.centerY()) / s;
        anchorSx = mouseX;
        anchorSy = mouseY;
        anchored = true;
        zoomTarget = Mth.clamp(zoom, MAP_ZOOM_MIN, MAP_ZOOM_MAX);
    }

    /** ボタン: (x, z) を真ん中に、拡大 zoom へ(滑らかに)。 */
    private void flyTo(double x, double z, double y, double zoom) {
        anchored = false;
        zoomTarget = Mth.clamp(zoom, MAP_ZOOM_MIN, MAP_ZOOM_MAX);
        double[] c = clampCenter(mapRect(), mapScale(mapRect(), zoomTarget), x, mapPy(z, y));
        cxTarget = c[0];
        cyTarget = c[1];
    }

    private void initMap() {
        if (!mapCentered && minecraft.player != null) {
            mapCentered = true;
            mapZoom = zoomTarget = MAP_DETAIL_ZOOM;
            anchored = false;
            mapCx = minecraft.player.getX();
            mapCy = mapPy(minecraft.player.getZ(), minecraft.player.getY());
            clampMap();
            cxTarget = mapCx;
            cyTarget = mapCy;
        }
        Rect b = body(), m = mapRect();
        int x = m.right() + 8, w = b.right() - x, y = b.y();
        String[] keys = {"facility", "zones", "quests", "party"};
        for (int k = 0; k < keys.length; k++) {
            int index = k;
            boolean on = switch (k) {
                case 0 -> mapFacility;
                case 1 -> mapZones;
                case 2 -> mapQuests;
                default -> mapParty;
            };
            addRenderableWidget(new MmmoButton(x, y, w, 14, Component.literal(on ? "■ " : "□ ").append(Component.translatable("mmmo.map.filter." + keys[k])), () -> {
                switch (index) {
                    case 0 -> mapFacility = !mapFacility;
                    case 1 -> mapZones = !mapZones;
                    case 2 -> mapQuests = !mapQuests;
                    default -> mapParty = !mapParty;
                }
                rebuildWidgets();
            }));
            y += 16;
        }
        y += 4;
        addRenderableWidget(new MmmoButton(x, y, w, 14, Component.translatable("mmmo.map.self"), () -> {
            if (minecraft.player == null) return;
            flyTo(minecraft.player.getX(), minecraft.player.getZ(), minecraft.player.getY(), MAP_DETAIL_ZOOM);
        }));
        addRenderableWidget(new MmmoButton(x, y + 16, w, 14, Component.translatable("mmmo.map.all"), () -> {
            flyTo(com.mmmo.world.Continent.CX, com.mmmo.world.Continent.CZ, ObliqueMap.BASE, 1);
        }));
        boolean mini = com.mmmo.core.config.ClientConfig.MINIMAP.get();
        addRenderableWidget(new MmmoButton(x, y + 36, w, 14, Component.translatable(mini ? "mmmo.map.minimap_on" : "mmmo.map.minimap_off"), () -> {
            com.mmmo.client.input.MinimapKey.toggle();
            rebuildWidgets();
        }));
        // 地図の絵柄(立体 / 平面。重い時は平面: 依頼者 2026-12-14)
        addRenderableWidget(new MmmoButton(x, y + 52, w, 14, Component.translatable(flatMap() ? "mmmo.map.style_flat" : "mmmo.map.style_3d"), () -> {
            toggleMapStyle();
            rebuildWidgets();
        }));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        mouseX /= menuScale;
        mouseY /= menuScale;
        if (tab == Tab.QUESTS && scrollY != 0) {
            int n = questRows(questBody()).size();
            int next = Mth.clamp(questTop + (scrollY > 0 ? -1 : 1), 0, Math.max(0, n - 1));
            if (next != questTop) {
                questTop = next;
                rebuildWidgets();
            }
            return true;
        }
        Rect m = mapRect();
        if (mapUsable() && over(m, mouseX, mouseY) && scrollY != 0) {
            zoomAt(zoomTarget * (scrollY > 0 ? MAP_ZOOM_STEP : 1 / MAP_ZOOM_STEP), mouseX, mouseY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        mouseX /= menuScale;
        mouseY /= menuScale;
        dragX /= menuScale;
        dragY /= menuScale;
        Rect m = mapRect();
        if (mapUsable() && button == 0 && over(m, mouseX, mouseY)) {
            double s = mapScale(m, mapZoom);
            anchored = false;
            mapCx -= dragX / s;
            mapCy -= dragY / s;
            clampMap();
            cxTarget = mapCx;
            cyTarget = mapCy;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        mouseX /= menuScale;
        mouseY /= menuScale;
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        Rect m = mapRect();
        if (mapUsable() && button == 1 && over(m, mouseX, mouseY)) {
            // 右クリック: 目印を置く(目印の上なら消す)
            if (waypoint != null && Math.abs(sx(m, waypoint[0]) - mouseX) <= 4 && Math.abs(sz(m, waypoint[0], waypoint[1]) - mouseY) <= 4) waypoint = null;
            else waypoint = new double[] {wx(m, mouseX), wz(m, mouseX, mouseY)};
            return true;
        }
        if (mapUsable() && button == 0 && over(m, mouseX, mouseY)) {
            // 左クリック: 転移地点のそばに居る時、訪れた転移地点の印を 2 回押すと転移する
            com.mmmo.world.TravelPoints.Point from = com.mmmo.client.ClientTravel.here(minecraft.player), hit = null;
            boolean atHome = com.mmmo.client.ClientForts.atHome(minecraft.player);   // クランの砦の中庭からも転移できる(2026-11-23)
            for (com.mmmo.world.TravelPoints.Point pt : com.mmmo.world.TravelPoints.ALL) {
                if (pt != from && com.mmmo.client.ClientTravel.visited(pt.id()) && Math.abs(sx(m, pt.x()) - mouseX) <= 5 && Math.abs(sz(m, pt.x(), pt.z()) - mouseY) <= 5) hit = pt;
            }
            String target = hit == null ? null : hit.id();
            WorldLayout.Fort home = com.mmmo.client.ClientForts.home();
            if (home != null && from != null && !atHome && Math.abs(sx(m, home.x()) - mouseX) <= 5 && Math.abs(sz(m, home.x(), home.z()) - mouseY) <= 5) target = HOME_TRAVEL;
            if ((from == null && !atHome) || target == null) {
                travelArmed = null;
                return false;
            }
            if (target.equals(travelArmed)) {
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mmmo.world.TravelPayload(target));
                onClose();
            } else {
                travelArmed = target;
            }
            return true;
        }
        return false;
    }

    /** 地図の名前の札(等倍。2026-11-25: 理論書「縮小描画禁止」で 0.75 倍をやめた)を置けるか。置ける時は場所を覚える。 */
    private static boolean placeLabel(List<int[]> placed, int cx, int top, int textWidth) {
        int half = (int) Math.ceil(textWidth / 2F) + 1;
        int[] r = {cx - half, top - 1, cx + half, top + 9};
        for (int[] q : placed) if (r[0] < q[2] && q[0] < r[2] && r[1] < q[3] && q[1] < r[3]) return false;
        placed.add(r);
        return true;
    }

    /** 発見地点の印の色(洞窟・名所・まだ見つけていない所)。 */
    private static final int CAVE_COLOR = 0xFFC08A5A, LANDMARK_COLOR = 0xFFE8C860, UNFOUND_COLOR = 0xFF707078;

    /** 訪れた転移地点の印の色。 */
    private static final int TRAVEL_COLOR = 0xFF60E8F0;
    /** 自分のクランの砦への転移の行き先(Forts.HOME_ID)。 */
    private static final String HOME_TRAVEL = com.mmmo.world.Forts.HOME_ID;

    public static int roleColor(String role) {
        return switch (role) {
            case "guild" -> 0xFFF0D88C;
            case "merchant" -> 0xFF7AD46A;
            case "smith" -> 0xFFE08A4A;
            case "bank" -> 0xFF6AB8E0;
            case "identifier" -> 0xFFB48CE0;
            case "inn" -> 0xFFE8B0C8;
            case "exchange" -> 0xFFE0C060;
            case "market" -> 0xFF60D0B0;   // 交易場の係(2026-11-20)
            case "casino" -> 0xFFE04060;   // カジノの係(2026-11-21)
            case "estate" -> 0xFFE89A50;   // 不動産屋(2026-11-23)
            case "craft_smith", "craft_alchemy", "craft_cooking", "craft_jewel" -> 0xFFD8C8A8;   // 生産台(2026-11-25)
            default -> 0xFFE0E0E8;
        };
    }

    private void map(GuiGraphics g, Rect b, int mouseX, int mouseY) {
        LocalPlayer p = minecraft.player;
        if (p == null || minecraft.level == null || !minecraft.level.dimension().equals(ModDimensions.WORLD)) {
            UiDraw.textCentered(g, font, Component.translatable("mmmo.menu.no_map"), b.centerX(), b.centerY() - 4, UiTheme.MENU_DIM);
            return;
        }
        Rect m = mapRect();
        UiDraw.inset(g, new Rect(m.x() - 2, m.y() - 2, m.w() + 4, m.h() + 4));
        ResourceLocation tex = flatMap() ? MapTexture.get() : MapTexture.oblique();
        if (tex == null) {
            UiDraw.textCentered(g, font, Component.translatable("mmmo.menu.map_loading"), m.centerX(), m.centerY() - 4, UiTheme.MENU_DIM);
            return;
        }
        easeMap(m);
        drawOblique(g, m, tex);
        com.mmmo.world.MapInfoPayload info = com.mmmo.client.ClientMapInfo.get();
        boolean detail = mapZoom >= MAP_DETAIL_ZOOM;
        List<Marker> marks = new ArrayList<>();
        // 切り抜きは描く時の拡大が掛からないので、文字の倍率を掛ける(2026-11-25)
        g.enableScissor((int) (m.x() * menuScale), (int) (m.y() * menuScale), (int) Math.ceil(m.right() * menuScale), (int) Math.ceil(m.bottom() * menuScale));
        if (mapZones) {
            for (WorldLayout.Zone z : WorldLayout.ZONES) {
                if (com.mmmo.client.ClientQuests.locked(z.x(), z.z())) continue;
                ring(g, m, z.x(), z.z(), z.radius(), 0xC0E05040);
                Component name = Component.translatable("zone.mmmo." + z.id());
                for (com.mmmo.world.MapInfoPayload.Poi poi : info.pois()) {
                    if (com.mmmo.world.MapInfoPayload.ZONE.equals(poi.kind()) && poi.id().equals(z.id()) && poi.levelMax() > 0) name = Component.translatable("mmmo.map.zone", name, poi.levelMin(), poi.levelMax());
                }
                marks.add(new Marker(z.x(), z.z(), 0xFFE05040, name, 0, name));
            }
        }
        marks.add(new Marker(WorldLayout.TOWN.x(), WorldLayout.TOWN.z(), 0xFFF0D88C, Component.translatable("place.mmmo.town"), detail ? 0 : 3, Component.translatable("place.mmmo.town")));
        // 主の池(2026-12-13): 水色の印と名前
        for (com.mmmo.world.FishPonds.Pond pd : com.mmmo.world.FishPonds.ALL) {
            Component name = Component.translatable("site.mmmo." + pd.id());
            marks.add(new Marker(pd.x(), pd.z(), 0xFF5AC8F0, name, detail ? 0 : 2, name));
        }
        marks.add(new Marker(WorldLayout.DUNGEON.x(), WorldLayout.DUNGEON.z(), 0xFFB070F0, Component.translatable("place.mmmo.dungeon"), ICON_SIZE / 2, Component.translatable("place.mmmo.dungeon"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.RootHollowLayout.SHAFT_X, com.mmmo.world.RootHollowLayout.FACE_Z, 0xFFB070F0, Component.translatable("place.mmmo.root_hollow"), ICON_SIZE / 2, Component.translatable("place.mmmo.root_hollow"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.TempleLayout.CX + 56, com.mmmo.world.TempleLayout.CZ, 0xFFB070F0, Component.translatable("place.mmmo.overgrown_temple"), ICON_SIZE / 2, Component.translatable("place.mmmo.overgrown_temple"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.FortressLayout.CX, com.mmmo.world.FortressLayout.CZ + 30, 0xFFB070F0, Component.translatable("place.mmmo.ice_fortress"), ICON_SIZE / 2, Component.translatable("place.mmmo.ice_fortress"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.OldMineLayout.SHAFT_X, com.mmmo.world.OldMineLayout.SHAFT_Z, 0xFFB070F0, Component.translatable("place.mmmo.bergholm_mine"), ICON_SIZE / 2, Component.translatable("place.mmmo.bergholm_mine"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.DeadCityLayout.CX, com.mmmo.world.DeadCityLayout.CZ + 64, 0xFFB070F0, Component.translatable("place.mmmo.dead_city"), ICON_SIZE / 2, Component.translatable("place.mmmo.dead_city"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.PuppetManorLayout.CX - 60, com.mmmo.world.PuppetManorLayout.CZ, 0xFFB070F0, Component.translatable("place.mmmo.puppet_manor"), ICON_SIZE / 2, Component.translatable("place.mmmo.puppet_manor"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.WishShrineLayout.CX, com.mmmo.world.WishShrineLayout.CZ + com.mmmo.world.WishShrineLayout.COURT_V1, 0xFFB070F0, Component.translatable("place.mmmo.wish_shrine"), ICON_SIZE / 2, Component.translatable("place.mmmo.wish_shrine"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.BanditFortLayout.CX + com.mmmo.world.BanditFortLayout.RAMP_FOOT_U, com.mmmo.world.BanditFortLayout.CZ + 47, 0xFFB070F0, Component.translatable("place.mmmo.bandit_fort"), ICON_SIZE / 2, Component.translatable("place.mmmo.bandit_fort"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.WaterfallLayout.CX, com.mmmo.world.WaterfallLayout.CZ, 0xFFB070F0, Component.translatable("place.mmmo.frozen_falls"), ICON_SIZE / 2, Component.translatable("place.mmmo.frozen_falls"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.BonesLayout.CX, com.mmmo.world.BonesLayout.CZ, 0xFFB070F0, Component.translatable("place.mmmo.beast_bones"), ICON_SIZE / 2, Component.translatable("place.mmmo.beast_bones"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.TreeLayout.CX, com.mmmo.world.TreeLayout.CZ, 0xFFB070F0, Component.translatable("place.mmmo.elder_hollow"), ICON_SIZE / 2, Component.translatable("place.mmmo.elder_hollow"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.AshLayout.CX, com.mmmo.world.AshLayout.CZ, 0xFFB070F0, Component.translatable("place.mmmo.sky_isles"), ICON_SIZE / 2, Component.translatable("place.mmmo.sky_isles"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.ColossusLayout.CX, com.mmmo.world.ColossusLayout.CZ, 0xFFB070F0, Component.translatable("place.mmmo.colossus"), ICON_SIZE / 2, Component.translatable("place.mmmo.colossus"), com.mmmo.Mmmo.id("map_dungeon")));
        marks.add(new Marker(com.mmmo.world.CalmArenaLayout.CX, com.mmmo.world.CalmArenaLayout.CZ, 0xFFE8B84A, Component.translatable("place.mmmo.calm_arena"), ICON_SIZE / 2, Component.translatable("place.mmmo.calm_arena"), com.mmmo.Mmmo.id("map_arena")));
        marks.add(new Marker(com.mmmo.world.GoblinFortLayout.CX + com.mmmo.world.GoblinFortLayout.FACE_U, com.mmmo.world.GoblinFortLayout.CZ, 0xFFB070F0, Component.translatable("place.mmmo.goblin_fort"), ICON_SIZE / 2, Component.translatable("place.mmmo.goblin_fort"), com.mmmo.Mmmo.id("map_dungeon")));
        if (detail) {
            // 町の建物の輪郭
            for (com.mmmo.world.TownLayout.Building bd : com.mmmo.world.TownLayout.BUILDINGS) {
                int x0 = sx(m, WorldLayout.TOWN.x() + bd.u() - bd.w() / 2), z0 = sz(m, WorldLayout.TOWN.x() + bd.u(), WorldLayout.TOWN.z() + bd.v() - bd.d() / 2);
                int x1 = sx(m, WorldLayout.TOWN.x() + bd.u() - bd.w() / 2 + bd.w()), z1 = sz(m, WorldLayout.TOWN.x() + bd.u(), WorldLayout.TOWN.z() + bd.v() - bd.d() / 2 + bd.d());
                g.fill(x0, z0, x1, z0 + 1, 0xC0F0E8D0);
                g.fill(x0, z1 - 1, x1, z1, 0xC0F0E8D0);
                g.fill(x0, z0, x0 + 1, z1, 0xC0F0E8D0);
                g.fill(x1 - 1, z0, x1, z1, 0xC0F0E8D0);
            }
        }
        if (mapFacility) {
            for (com.mmmo.world.MapInfoPayload.Poi poi : info.pois()) {
                if (com.mmmo.world.MapInfoPayload.ZONE.equals(poi.kind())) continue;
                boolean craft = poi.kind().startsWith(com.mmmo.world.MapInfo.CRAFT);      // 生産台(2026-11-25)
                Component tip = craft ? Component.translatable("mmmo.map.role." + poi.kind())
                        : Component.translatable("mmmo.map.facility", Component.translatable("npc.mmmo." + poi.id()), Component.translatable("mmmo.map.role." + poi.kind()));
                ResourceLocation icon = mapZoom >= ICON_ZOOM ? com.mmmo.Mmmo.id("map_" + poi.kind()) : null;
                marks.add(new Marker(poi.x(), poi.z(), roleColor(poi.kind()), tip, icon != null ? ICON_SIZE / 2 : 1, detail ? Component.translatable("mmmo.map.role." + poi.kind()) : null, icon));
            }
        }
        if (mapQuests) {
            for (QuestSyncPayload.Quest q : ClientQuests.get().quests()) {
                if (q.ready()) {
                    // 報告する NPC(2026-11-27)
                    QuestSyncPayload.Goal rep = ClientQuests.reportGoal(q);
                    if (rep != null) marks.add(new Marker(rep.x(), rep.z(), 0xFF000000 | UiTheme.GOAL, QuestText.title(q.id()).copy().append(": ").append(QuestText.report(q)), 2, null));
                    continue;
                }
                for (QuestSyncPayload.Goal goal : q.goals())
                    if (!QuestText.done(goal) && (goal.x() != 0 || goal.z() != 0))
                        marks.add(new Marker(goal.x(), goal.z(), 0xFF000000 | UiTheme.GOAL, QuestText.title(q.id()).copy().append(": ").append(QuestText.goal(goal)), 2, null));
            }
        }
        if (mapParty) {
            for (com.mmmo.party.PartyStatePayload.Member mem : com.mmmo.client.ClientParty.get().members()) {
                com.mmmo.party.PartyVitalsPayload.Vital v = com.mmmo.client.ClientParty.vital(mem.id());
                if (v == null || !v.sameWorld() || mem.id().equals(p.getUUID())) continue;
                Component tip = v.downedTicks() >= 0 ? Component.translatable("mmmo.map.member_down", mem.name())
                        : Component.translatable("mmmo.map.member", mem.name(), Math.round(v.hp()), Math.round(v.maxHp()));
                marks.add(new Marker(v.x(), v.z(), 0xFF5AE0E0, tip, 1, Component.literal(mem.name())));
            }
        }
        // P3: 地域の名前(広い縮尺の時)、砦、関所、大都市と転移地点
        if (mapZoom <= 2) {
            for (com.mmmo.world.Continent.Region r : com.mmmo.world.Continent.Region.values()) {
                Component name = Component.translatable("region.mmmo." + r.id);
                for (com.mmmo.world.MapInfoPayload.Region ri : info.regions()) if (ri.id().equals(r.id)) name = Component.translatable("mmmo.map.region_label", name, ri.levelMin(), ri.levelMax());
                marks.add(new Marker(r.labelX, r.labelZ, 0xFFFFFFFF, name, 0, name));
            }
        }
        if (mapFacility) {
            WorldLayout.Fort home = com.mmmo.client.ClientForts.home();
            for (WorldLayout.Fort f : WorldLayout.FORTS) {
                Component name = Component.translatable("site.mmmo." + f.id());
                ResourceLocation icon = mapZoom >= ICON_ZOOM ? com.mmmo.Mmmo.id("map_fort") : null;
                // 見つけた砦は持ち主、自分のクランの砦は転移の行き先(2026-11-23)
                com.mmmo.world.FortStatePayload.Entry fe = com.mmmo.client.ClientForts.of(f.id());
                Component tip = Component.translatable("mmmo.map.fort", name);
                if (fe != null) tip = Component.translatable(fe.owner().isEmpty() ? "mmmo.map.fort_free" : "mmmo.map.fort_owned", name, fe.owner());
                if (f == home) tip = Component.translatable(HOME_TRAVEL.equals(travelArmed) ? "mmmo.map.travel_confirm" : "mmmo.map.fort_home", name);
                marks.add(new Marker(f.x(), f.z(), f == home ? TRAVEL_COLOR : 0xFFB8B8C8, tip, icon != null ? ICON_SIZE / 2 : 1, mapZoom >= 2 ? name : null, icon));
            }
        }
        // P4: 発見地点(見つけた所は名前、まだの所は中の空いた印)。名所は地図に出さない(依頼者の指示 2026-11-15)。洞窟は見つけると絵の印
        for (com.mmmo.world.Discoveries.Point dp : com.mmmo.world.Discoveries.all()) {
            boolean found = com.mmmo.client.ClientExplore.found(dp.id());
            boolean cave = com.mmmo.world.Discoveries.CAVE.equals(dp.kind());
            if (!cave) continue;
            Component name = Component.translatable(dp.nameKey());
            Component tip = found ? Component.translatable(cave ? "mmmo.map.cave" : "mmmo.map.landmark", name) : Component.translatable("mmmo.map.undiscovered");
            ResourceLocation caveIcon = found && mapZoom >= ICON_ZOOM ? com.mmmo.Mmmo.id("map_cave") : null;
            marks.add(new Marker(dp.x(), dp.z(), found ? (cave ? CAVE_COLOR : LANDMARK_COLOR) : UNFOUND_COLOR, tip, caveIcon != null ? ICON_SIZE / 2 : 1, found && mapZoom >= 4 ? name : null, caveIcon));
        }
        com.mmmo.world.TravelPoints.Point travelFrom = com.mmmo.client.ClientTravel.here(p);
        for (com.mmmo.world.TravelPoints.Point pt : com.mmmo.world.TravelPoints.ALL) {
            Component name = Component.translatable("site.mmmo." + pt.id());
            boolean visited = com.mmmo.client.ClientTravel.visited(pt.id()), town = pt.id().equals(WorldLayout.TOWN.id());
            if (!visited) {
                // まだ訪れていない大都市は、名前だけ(町は元の印がある)
                if (!town) marks.add(new Marker(pt.x(), pt.z(), 0xFFF0D88C, name, ICON_SIZE / 2, name, com.mmmo.Mmmo.id("map_city")));
                continue;
            }
            Component tip = pt.id().equals(travelArmed) ? Component.translatable("mmmo.map.travel_confirm", name)
                    : (travelFrom != null && travelFrom != pt) || com.mmmo.client.ClientForts.atHome(p) ? Component.translatable("mmmo.map.travel_go", name) : Component.translatable("mmmo.map.travel", name);
            marks.add(new Marker(pt.x(), pt.z(), TRAVEL_COLOR, tip, town ? 2 : ICON_SIZE / 2, town ? null : name, town ? null : com.mmmo.Mmmo.id("map_city")));
        }
        if (waypoint != null) {
            int dist = (int) Math.round(Math.hypot(waypoint[0] - p.getX(), waypoint[1] - p.getZ()));
            marks.add(new Marker(waypoint[0], waypoint[1], 0xFFFF5050, Component.translatable("mmmo.map.waypoint", dist), 2, null));
        }
        // まだその章になっていない地域の印は出さない(仲間と目印は出す。依頼者の指示 2026-11-15)
        marks.removeIf(mk -> mk.color() != 0xFF5AE0E0 && mk.color() != 0xFFFF5050 && com.mmmo.client.ClientQuests.locked(mk.x(), mk.z()));
        // 道しるべ: 自分から最後に受けた依頼の目標へ点の線(依頼者の指示 2026-11-16)
        if (mapQuests) {
            QuestSyncPayload.Goal guide = ClientQuests.guide();
            if (guide != null) UiDraw.dotted(g, sx(m, p.getX()), sz(m, p.getX(), p.getY(), p.getZ()), sx(m, guide.x()), sz(m, guide.x(), guide.z()), 0xFF000000 | UiTheme.GOAL, 5);
        }
        Marker hover = null;
        double best = 36;
        // 名前の札が重なる時は、先に置いた札を残して後の札を出さない(名前は印に乗せると出る)
        List<int[]> placed = new ArrayList<>();
        // 地図の外へはみ出す札は出さない(縁で切れて読めない)
        placed.add(new int[] {m.x() - 4000, m.y() - 4000, m.x(), m.bottom() + 4000});
        placed.add(new int[] {m.right(), m.y() - 4000, m.right() + 4000, m.bottom() + 4000});
        placed.add(new int[] {m.x() - 4000, m.y() - 4000, m.right() + 4000, m.y()});
        placed.add(new int[] {m.x() - 4000, m.bottom(), m.right() + 4000, m.bottom() + 4000});
        // 印の所は先に取っておく(名前の札が他の印に重ならない)
        for (Marker mk : marks) {
            int px = sx(m, mk.x()), py = sz(m, mk.x(), mk.z()), s = mk.icon() != null ? ICON_SIZE / 2 : mk.size();
            if (s > 0) placed.add(new int[] {px - s - 1, py - s - 1, px + s + 2, py + s + 2});
        }
        for (Marker mk : marks) {
            int px = sx(m, mk.x()), py = sz(m, mk.x(), mk.z());
            int s = mk.size();
            if (mk.icon() != null) {
                g.blitSprite(mk.icon(), px - ICON_SIZE / 2, py - ICON_SIZE / 2, ICON_SIZE, ICON_SIZE);
            } else if (s > 0) {
                if (mk.color() == (0xFF000000 | UiTheme.GOAL) || mk.color() == 0xFFFF5050) {
                    for (int k = 0; k <= s; k++) g.fill(px - (s - k), py - k, px + (s - k) + 1, py - k + 1, mk.color());
                    for (int k = 0; k <= s; k++) g.fill(px - (s - k), py + k, px + (s - k) + 1, py + k + 1, mk.color());
                } else if (mk.color() == UNFOUND_COLOR) {
                    // まだ見つけていない発見地点: 中の空いた印
                    g.fill(px - s - 1, py - s - 1, px + s + 2, py + s + 2, mk.color());
                    g.fill(px - s, py - s, px + s + 1, py + s + 1, 0xFF202028);
                } else {
                    g.fill(px - s - 1, py - s - 1, px + s + 2, py + s + 2, 0xFF202028);
                    g.fill(px - s, py - s, px + s + 1, py + s + 1, mk.color());
                }
            }
            if (mk.label() != null && placeLabel(placed, px, py + (s == 0 ? -4 : s + 2), font.width(mk.label()))) {
                UiDraw.textCentered(g, font, mk.label(), px, py + (s == 0 ? -4 : s + 2), mk.color());
            }
            double d = (mouseX - px) * (mouseX - px) + (mouseY - py) * (mouseY - py);
            if (d < best && over(m, mouseX, mouseY)) {
                best = d;
                hover = mk;
            }
        }
        // 自分の位置と向き
        int px = sx(m, p.getX()), py = sz(m, p.getX(), p.getY(), p.getZ());
        com.mmmo.client.ui.PlayerMarker.draw(g, px, py, p.getYRot(), 6);
        g.disableScissor();
        // 左: 地域と推奨レベル、拡大、目印までの距離、操作の説明
        int lw = m.x() - 8 - b.x(), y = b.y();
        // 今居る地域と、カーソルの下の地域
        String regionHere = com.mmmo.world.Continent.regionAt(p.getX(), p.getZ()).id;
        String regionCursor = over(m, mouseX, mouseY) ? com.mmmo.world.Continent.regionAt(wx(m, mouseX), wz(m, mouseX, mouseY)).id : regionHere;
        for (com.mmmo.world.MapInfoPayload.Region r : info.regions()) {
            if (!r.id().equals(regionHere) && !r.id().equals(regionCursor)) continue;
            y = wrapped(g, Component.translatable("region.mmmo." + r.id()), b.x(), y, lw, r.id().equals(regionHere) ? UiTheme.TITLE : UiTheme.TEXT, 2);
            g.drawString(font, Component.translatable("mmmo.map.region_level", r.levelMin(), r.levelMax()), b.x(), y, UiTheme.TEXT, false);
            y += LINE + 4;
        }
        g.drawString(font, Component.translatable("mmmo.map.zoom", (int) Math.round(mapZoom * 100)), b.x(), y, UiTheme.MENU_DIM, false);
        y += LINE;
        if (travelFrom != null) y = wrapped(g, Component.translatable("mmmo.map.travel_hint"), b.x(), y, lw, TRAVEL_COLOR, 2);
        if (waypoint != null) {
            y = wrapped(g, Component.translatable("mmmo.map.waypoint", (int) Math.round(Math.hypot(waypoint[0] - p.getX(), waypoint[1] - p.getZ()))), b.x(), y, lw, 0xFFFF5050, 2);
        }
        wrapped(g, Component.translatable("mmmo.map.hint"), b.x(), y + 4, lw, UiTheme.MENU_DIM, 8);
        // 右下: カーソルの座標と現在地
        int rx = m.right() + 8;
        if (over(m, mouseX, mouseY)) g.drawString(font, Component.translatable("mmmo.map.cursor", Mth.floor(wx(m, mouseX)), Mth.floor(wz(m, mouseX, mouseY))), rx, m.bottom() - 20, UiTheme.TEXT, false);
        g.drawString(font, Component.translatable("mmmo.map.here", Mth.floor(p.getX()), Mth.floor(p.getZ())), rx, m.bottom() - 9, UiTheme.MENU_DIM, false);
        if (hover != null) g.renderTooltip(font, hover.tip(), mouseX, mouseY);
    }

    /** 世界の x → 画面の x(拡大と中心を反映)。 */
    private int sx(Rect m, double x) {
        return (int) Math.round(m.centerX() + (x - mapCx) * mapScale(m, mapZoom));
    }

    /** 世界の (x, z) → 画面の縦(地面の高さで持ち上げる。斜めの地図 2026-12-13)。 */
    private int sz(Rect m, double x, double z) {
        return sz(m, x, MapTexture.height(x, z), z);
    }

    private int sz(Rect m, double x, double y, double z) {
        return (int) Math.round(m.centerY() + (mapPy(z, y) - mapCy) * mapScale(m, mapZoom));
    }

    /** 斜めの地図を描く: 全体の絵、寄った時は区画の細かい絵を北から順に重ねる。 */
    private void drawOblique(GuiGraphics g, Rect m, ResourceLocation overview) {
        double s = mapScale(m, mapZoom);
        g.fill(m.x(), m.y(), m.right(), m.bottom(), 0xFF22344E);
        g.enableScissor((int) (m.x() * menuScale), (int) (m.y() * menuScale), (int) Math.ceil(m.right() * menuScale), (int) Math.ceil(m.bottom() * menuScale));
        boolean flat = flatMap();
        double ppb = flat ? 1.0 / MapTexture.FLAT_STEP : MapTexture.OVERVIEW_PPB, tilt = flat ? 1 : ObliqueMap.TILT;
        int ow = flat ? MapTexture.FLAT_SIZE : MapTexture.overviewWidth(), oh = flat ? MapTexture.FLAT_SIZE : MapTexture.overviewHeight();
        double top = mapPy(WorldMap.MIN_Z, ObliqueMap.BASE) - (flat ? 0 : MapTexture.overviewHeadroom() / ppb);
        g.blit(overview, (int) Math.round(m.centerX() + (WorldMap.MIN_X - mapCx) * s), (int) Math.round(m.centerY() + (top - mapCy) * s),
                (int) Math.round(ow / ppb * s), (int) Math.round(oh / ppb * s), 0, 0, ow, oh, ow, oh);
        MapTexture.pumpTiles();
        if (s * minecraft.getWindow().getGuiScale() * menuScale >= MAP_TILE_DENSITY) {
            int bl = MapTexture.TILE_BLOCKS, cnt = MapTexture.tileCount();
            double viewL = mapCx - m.w() / 2.0 / s, viewR = mapCx + m.w() / 2.0 / s, viewT = mapCy - m.h() / 2.0 / s, viewB = mapCy + m.h() / 2.0 / s;
            int tx0 = Math.max(0, (int) Math.floor((viewL - WorldMap.MIN_X) / bl)), tx1 = Math.min(cnt - 1, (int) Math.floor((viewR - WorldMap.MIN_X) / bl));
            // 手前の背の高い柱は、見ている範囲の下の区画からも届く
            int tz0 = Math.max(0, (int) Math.floor((viewT / tilt - WorldMap.MIN_Z) / bl));
            int tz1 = Math.min(cnt - 1, (int) Math.floor(((viewB + (flat ? 0 : ObliqueMap.lift(com.mmmo.world.WorldShape.MIN_Y + com.mmmo.world.WorldShape.HEIGHT))) / tilt - WorldMap.MIN_Z) / bl));
            double ccx = (mapCx - WorldMap.MIN_X) / bl, ccz = ((mapCy / tilt) - WorldMap.MIN_Z) / bl;
            // 真ん中に近い区画から作る
            List<int[]> want = new ArrayList<>();
            for (int tz = tz0; tz <= tz1; tz++) for (int tx = tx0; tx <= tx1; tx++) want.add(new int[] {tx, tz});
            want.sort(java.util.Comparator.comparingDouble(a -> (a[0] + 0.5 - ccx) * (a[0] + 0.5 - ccx) + (a[1] + 0.5 - ccz) * (a[1] + 0.5 - ccz)));
            for (int[] a : want) MapTexture.tile(a[0], a[1], flat, true);
            double tp = MapTexture.TILE_PPB;
            for (int tz = tz0; tz <= tz1; tz++) for (int tx = tx0; tx <= tx1; tx++) {
                MapTexture.Tile tl = MapTexture.tile(tx, tz, flat, false);
                if (tl == null) continue;
                int x0 = (int) Math.round(m.centerX() + (WorldMap.MIN_X + tx * bl - mapCx) * s), x1 = (int) Math.round(m.centerX() + (WorldMap.MIN_X + (tx + 1) * bl - mapCx) * s);
                double ty = mapPy(WorldMap.MIN_Z + tz * bl, ObliqueMap.BASE) - tl.headroom() / tp;
                int y0 = (int) Math.round(m.centerY() + (ty - mapCy) * s), y1 = (int) Math.round(m.centerY() + (ty + tl.height() / tp - mapCy) * s);
                g.blit(tl.id(), x0, y0, x1 - x0, y1 - y0, 0, 0, tl.width(), tl.height(), tl.width(), tl.height());
            }
        }
        g.disableScissor();
    }

    /** 画面の x → 世界の x。 */
    private double wx(Rect m, double px) {
        return mapCx + (px - m.centerX()) / mapScale(m, mapZoom);
    }

    /** 画面の点 → そこに見えている地面の世界の z(手前の柱から探す)。 */
    private double wz(Rect m, double px, double py) {
        double s = mapScale(m, mapZoom);
        return mapPick(wx(m, px), mapCy + (py - m.centerY()) / s);
    }

    /** 全体地図を真上から見た平らな絵にするか(設定 map3d が false。軽い)。 */
    private static boolean flatMap() {
        return !com.mmmo.core.config.ClientConfig.MAP_3D.get();
    }

    /** 世界の (z, 高さ) → 地図の面の縦(平らなら z のまま)。 */
    private static double mapPy(double z, double h) {
        return flatMap() ? z : ObliqueMap.py(z, h);
    }

    /** 地図の面の点 (x, 縦) に見えている地面の z。 */
    private static double mapPick(double x, double y) {
        return flatMap() ? y : ObliqueMap.pickZ(x, y, MapTexture::height, com.mmmo.world.WorldShape.MIN_Y + com.mmmo.world.WorldShape.HEIGHT, 2);
    }

    /** 立体と平面を切り替える(真ん中の場所はそのまま)。 */
    private void toggleMapStyle() {
        double z = mapPick(mapCx, mapCy), h = MapTexture.height(mapCx, z);
        com.mmmo.core.config.ClientConfig.MAP_3D.set(flatMap());
        com.mmmo.core.config.ClientConfig.MAP_3D.save();
        if (flatMap()) MapTexture.dropOblique();
        anchored = false;
        mapCy = cyTarget = mapPy(z, h);
        clampMap();
        cxTarget = mapCx;
        cyTarget = mapCy;
    }

    /** 円の縁(点で)。 */
    private void ring(GuiGraphics g, Rect m, double cx, double cz, double r, int color) {
        int n = (int) (48 * mapZoom);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            int x = sx(m, cx + Math.cos(a) * r), y = sz(m, cx + Math.cos(a) * r, cz + Math.sin(a) * r);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }
}
