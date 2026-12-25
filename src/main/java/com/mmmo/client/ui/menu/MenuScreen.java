package com.mmmo.client.ui.menu;

import com.mmmo.ui.MenuBookLayout;
import com.mmmo.ui.ObliqueMap;

import com.mmmo.client.ClientPlayerRpg;
import com.mmmo.client.ClientQuests;
import com.mmmo.client.ClientSkillState;
import com.mmmo.client.input.MenuKeys;
import com.mmmo.client.input.SkillKeys;
import com.mmmo.client.ui.BookFont;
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
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 本作のメニュー(状態・技・依頼・地図・仲間の 5 つの頁)。開いた頁のキーをもう一度押すと閉じる。
 * 見た目は「破いた頁」(依頼者の選び 2026-12-24。左に破いた紙、右に版画か地図、上にしおり、右下に札): 寸法は ui/MenuBookLayout、絵は Book、書体は BookFont。
 * 仲間: パーティの顔ぶれ、届いた招待、誘える冒険者。送る合図は PartyActionPayload(判定はサーバー)。
 * 状態: クラス・レベル・経験値・ステータスの振り分け・能力値と、スキルの一覧(説明・キー・待ち時間)。依頼: 受けている依頼の説明と目標。
 * 送る合図はステータスの振り分け(AllocateStatPayload)だけ。判定はサーバー。
 * 地図: 全体地図(地形の式から描く)に、町・ダンジョン・狩場・依頼の目的地・自分の位置。
 */
public class MenuScreen extends MmmoScreen {

    public enum Tab { STATUS, SKILLS, QUESTS, MAP, PARTY, CLAN, DESARIA }

    /** デザリアの頁(止めている)の行の高さ。 */
    private static final int LINE = 11;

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
    }
    /** 誘える冒険者を並べる数。 */
    private static final int PARTY_CANDIDATES = 7;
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

    /** スキルの頁: 作った時の割り当ての版、覚えたスキルの頁、1 回押した「忘れる」のスキル。 */
    private int skillStamp = -1, skillPage;
    private String forgetArmed = "";
    /** スキルの頁の右の欄: false = 覚えたスキル、true = デザリアのスキル(アクティブとパッシブ)。 */
    private boolean skillDesaria = false;
    /** スキルの頁の右の欄で奇行スキルを出しているか(覚えたスキル → デザリア → 奇行 → 覚えたスキル の順に切り替え)。 */
    private boolean skillQuirks = false;
    private Tab tab;

    public MenuScreen(Tab tab) {
        super(Component.translatable("mmmo.menu.title"), MenuBookLayout.MIN_W, MenuBookLayout.MIN_H);
        this.tab = !com.mmmo.desaria.Desarias.ON && tab == Tab.DESARIA ? Tab.STATUS : tab;   // デザリアを止めている間(2026-12-08)
    }

    /** 文字の倍率の段(理論書「UI 文字倍率 1.0/1.25/1.5」)。 */
    private static final double[] TEXT_SCALES = {1.0, 1.25, 1.5};
    /** 今の倍率(GUI の単位 → メニューの単位)と、1 単位の実の画素。座標は全部メニューの単位。 */
    private double menuScale = 1.0, pixels = 2;
    /** 書体(1 つの字を大きさだけ変えて使う): 小さい字・見出し・数・題・大きな題。本文は font。 */
    private Font small, headFont, number, titleFont, bigFont;
    /** 頁をめくった時刻(ミリ秒)と、めくる長さ。 */
    private long turnedAt = -1;
    private static final int TURN_MS = 260;

    @Override
    protected void init() {
        var win = minecraft.getWindow();
        pixels = MenuBookLayout.pixels(win.getWidth(), win.getHeight(), com.mmmo.core.config.ClientConfig.MENU_TEXT_SCALE.get());
        menuScale = pixels / win.getGuiScale();
        this.width = (int) Math.ceil(win.getWidth() / pixels);
        this.height = (int) Math.ceil(win.getHeight() / pixels);
        this.font = BookFont.of(9.5F, pixels);
        small = BookFont.of(8F, pixels);
        headFont = BookFont.of(11F, pixels);
        number = BookFont.of(13F, pixels);
        titleFont = BookFont.of(16F, pixels);
        bigFont = BookFont.of(28F, pixels);
        super.init();
        panel = new Rect(0, 0, width, height);
        Group[] groups = Group.values();
        Group now = Group.of(tab);
        for (int i = 0; i < groups.length; i++) {
            Group gr = groups[i];
            Rect r = MenuBookLayout.ribbon(i, width, gr == now);
            addRenderableWidget(new BookButton(BookButton.Look.RIBBON, BookFont.of(12.5F, pixels), small, r.x(), r.y(), r.w(), r.h(), Component.translatable("mmmo.menu.ribbon." + gr.name().toLowerCase(java.util.Locale.ROOT)), () -> {
                if (Group.of(tab) != gr) open(gr.tabs[0]);
            }).on(gr == now).note(keyHint(MenuKeys.of(gr.tabs[0]))));
        }
        // 下の小さな段: 目録(中身はサーバーが作る: world/Catalog)・文字の倍率(押すたびに 1.0 → 1.25 → 1.5)・称号(状態の頁だけ)
        int x = MenuBookLayout.LEFT;
        if (tab == Tab.STATUS) x = link(x, Component.translatable("mmmo.title.open"), () -> minecraft.setScreen(new com.mmmo.client.ui.TitleScreen()));
        x = link(x, Component.translatable("mmmo.menu.catalog"), () -> PacketDistributor.sendToServer(com.mmmo.world.CatalogRequestPayload.INSTANCE));
        double want = com.mmmo.core.config.ClientConfig.MENU_TEXT_SCALE.get();
        link(x, Component.translatable("mmmo.menu.text_scale", want == Math.floor(want) ? String.valueOf((int) want) : String.valueOf(want)), () -> {
            int at = 0;
            for (int k = 0; k < TEXT_SCALES.length; k++) if (Math.abs(TEXT_SCALES[k] - want) < 1e-6) at = k;
            com.mmmo.core.config.ClientConfig.MENU_TEXT_SCALE.set(TEXT_SCALES[(at + 1) % TEXT_SCALES.length]);
            rebuildWidgets();
        });
        // まとめた頁の中の切替(題の右)
        if (now.tabs.length > 1) {
            int sw = 46, sx = MenuBookLayout.LEFT + MenuBookLayout.COL_W - now.tabs.length * (sw + 4) + 4;
            for (Tab t : now.tabs) {
                button(BookButton.Look.LINE, font, sx, MenuBookLayout.TITLE_Y + 8, sw, 17, Component.translatable("mmmo.menu.sub." + t.name().toLowerCase(java.util.Locale.ROOT)), () -> open(t)).on(t == tab);
                sx += sw + 4;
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
        // 点はスキルボードで振る(2026-12-06。前の「+」は廃止)
        if (tab == Tab.STATUS) button(BookButton.Look.FILL, BookFont.of(12F, pixels), MenuBookLayout.LEFT, STATS_Y + STAT_ROW * Stat.values().length + 7, MenuBookLayout.COL_W, 27, Component.translatable("board.mmmo.open"),
                () -> minecraft.setScreen(new com.mmmo.client.ui.SkillBoardScreen())).note(Component.translatable("mmmo.menu.stat_points", ClientPlayerRpg.get().unspent()));
    }

    /** 頁を替える(紙をめくる)。 */
    private void open(Tab t) {
        if (t == tab) return;
        tab = t;
        turnedAt = net.minecraft.Util.getMillis();
        rebuildWidgets();
    }

    private BookButton button(BookButton.Look look, Font f, int x, int y, int w, int h, Component text, Runnable press) {
        return addRenderableWidget(new BookButton(look, f, small, x, y, w, h, text, press));
    }

    /** 下の小さな段の字のボタン。次の x を返す。 */
    private int link(int x, Component text, Runnable press) {
        int w = small.width(text);
        button(BookButton.Look.LINK, small, x, height - MenuBookLayout.FOOT, w, 11, text, press);
        return x + w + 10;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.pose().pushPose();
        g.pose().scale((float) menuScale, (float) menuScale, 1F);
        book(g, (int) (mouseX / menuScale), (int) (mouseY / menuScale), partialTick);
        g.pose().popPose();
    }

    /** 奥から: 版画(地図の頁は地図)→ 左の紙 → 人の姿 → 左の中身・しおり・札 → めくれる紙。開く時は、左の紙が左から・しおりが上から・札が下から入る。 */
    private void book(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float k = progress(partialTick);
        int left = Math.round((k - 1F) * MenuBookLayout.SHEET_RIGHT), down = Math.round((1F - k) * (height - 100)), up = Math.round((k - 1F) * MenuBookLayout.RIBBON_SEL_H);
        tip = null;
        if (tab == Tab.MAP && mapUsable()) mapArea(g, mouseX, mouseY);
        else Book.print(g, print(), width, height, pixels);
        at(g, left, 0, 0, () -> Book.sheet(g, height));
        if (k >= 1F) figures(g, mouseX, mouseY);
        at(g, left, 0, FRONT, () -> leftPage(g, mouseX, mouseY));
        at(g, 0, down, FRONT, () -> rightPage(g, mouseX, mouseY));
        for (var child : children()) {
            if (!(child instanceof net.minecraft.client.gui.components.AbstractWidget w)) continue;
            boolean ribbon = w instanceof BookButton bb && bb.look() == BookButton.Look.RIBBON, onLeft = !ribbon && w.getX() < MenuBookLayout.EDGE;
            at(g, onLeft ? left : 0, ribbon ? up : onLeft ? 0 : down, FRONT, () -> w.render(g, mouseX, mouseY, partialTick));
        }
        float t = turnedAt < 0 ? 1F : (net.minecraft.Util.getMillis() - turnedAt) / (float) TURN_MS;
        if (t < 1F) at(g, 0, 0, FRONT, () -> Book.flap(g, Math.round(MenuBookLayout.EDGE * Mth.cos(t * Mth.HALF_PI)), height));
        at(g, 0, 0, FRONT, () -> {
            if (tip != null && k >= 1F) Book.tooltip(g, font, tip, mouseX, mouseY, width, height);
            com.mmmo.client.ui.ScreenNotice.render(g, font, panel, width, height);
        });
    }

    /** 人の姿(奥行きのある絵)より手前。 */
    private static final int FRONT = 300;

    private static void at(GuiGraphics g, int dx, int dy, int z, Runnable draw) {
        g.pose().pushPose();
        g.pose().translate(dx, dy, z);
        draw.run();
        g.pose().popPose();
    }

    /** 乗せた時の吹き出し(描く間に決まり、最後に出す)。 */
    @org.jetbrains.annotations.Nullable
    private List<FormattedCharSequence> tip;

    private static boolean in(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    /** 奥の版画: 技の頁は火の場面、依頼の頁は選んだ依頼の場所、ほかは今居る地域。 */
    private String print() {
        if (tab == Tab.SKILLS) return "fire";
        double x = minecraft.player == null ? 0 : minecraft.player.getX(), z = minecraft.player == null ? 0 : minecraft.player.getZ();
        if (tab == Tab.QUESTS && shownQuest != null) {
            if (QUEST_PRINTS.containsKey(shownQuest.id())) return QUEST_PRINTS.get(shownQuest.id());
            if (shownQuest.data() instanceof QuestSyncPayload.Quest q) {
                QuestSyncPayload.Goal goal = questPlace(q);
                if (goal != null) {
                    x = goal.x();
                    z = goal.z();
                }
            }
        }
        return switch (com.mmmo.world.Continent.regionAt(x, z)) {
            case RIEFE -> "riefe";
            case ELDA -> "elda";
            case CALM -> "calm";
            case GLACIE -> "glacie";
            case NOCTE -> "noct";
            case ASHVEL -> "ashvel";
        };
    }

    /** 相手の姿の版画がある依頼。 */
    private static final java.util.Map<String, String> QUEST_PRINTS = java.util.Map.of("boss_mask_owl", "owl");

    /** 状態の頁は自分、パーティの頁は自分と、近くに居る仲間。 */
    private void figures(GuiGraphics g, int mouseX, int mouseY) {
        LocalPlayer p = minecraft.player;
        if (p == null || tab != Tab.STATUS && tab != Tab.PARTY) return;
        boolean wide = MenuBookLayout.wide(width);
        int foot = tab == Tab.STATUS ? MenuBookLayout.skills(width, height).y() - 2 : wide ? height - 26 : partySlip().y() - 2;
        int scale = Math.round((foot - 34) / 2.1F), x = MenuBookLayout.EDGE + (wide ? 72 : 50);
        if (tab == Tab.PARTY) {
            scale = Math.min(scale, wide ? 62 : 44);
            int step = Math.round(scale * 0.72F), n = 0;
            for (com.mmmo.party.PartyStatePayload.Member m : com.mmmo.client.ClientParty.get().members()) {
                net.minecraft.world.entity.player.Player other = m.id().equals(p.getUUID()) ? null : minecraft.level.getPlayerByUUID(m.id());
                if (other == null || ++n > 3) continue;
                Book.figure(g, other, x - 14 + n * step, foot - 10 - n * 8, Math.round(scale * (1F - n * 0.08F)), mouseX, mouseY, -14F);
            }
            x -= 22;
        }
        Book.figure(g, p, x, foot, scale, mouseX, mouseY, -22F);
    }

    /** 頁の大きな題(幅に合わせて 3 段の大きさ)。 */
    private void title(GuiGraphics g, Component text, int room) {
        Font f = bigFont.width(text) <= room ? bigFont : BookFont.of(21F, pixels);
        if (f.width(text) > room) f = titleFont;
        int size = f == bigFont ? 28 : f == titleFont ? 16 : 21;
        g.drawString(f, com.mmmo.client.ui.UiText.fit(f, text.getString(), room), MenuBookLayout.LEFT, MenuBookLayout.TITLE_Y + (28 - size) / 2, Book.INK, false);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return super.mouseReleased(mouseX / menuScale, mouseY / menuScale, button);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX / menuScale, mouseY / menuScale);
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

    /** 見出し(朱の字)。 */
    private void head(GuiGraphics g, Component text, int x, int y, int w) {
        g.drawString(headFont, com.mmmo.client.ui.UiText.fit(headFont, text.getString(), w), x, y, Book.ACCENT, false);
    }

    /** 折り返した文(行の高さ line。maxLines まで)。次の y を返す。 */
    private int para(GuiGraphics g, Font f, Component text, int x, int y, int w, int color, int maxLines, int line) {
        for (FormattedCharSequence s : com.mmmo.client.ui.UiText.clamp(f, text, w, maxLines)) {
            g.drawString(f, s, x, y, color, false);
            y += line;
        }
        return y;
    }

    /** デザリアの頁(止めている。2026-12-08)の中身を描く所。 */
    private Rect body() {
        return new Rect(MenuBookLayout.LEFT, MenuBookLayout.TITLE_Y + 34, 360, 185);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    private void leftPage(GuiGraphics g, int mouseX, int mouseY) {
        switch (tab) {
            case STATUS -> statusLeft(g, mouseX, mouseY);
            case QUESTS -> questsLeft(g);
            case MAP -> mapLeft(g, mouseX, mouseY);
            case PARTY -> partyLeft(g);
            case CLAN -> clanLeft(g);
            case DESARIA -> title(g, Component.translatable("mmmo.menu.desaria"), MenuBookLayout.COL_W);
            case SKILLS -> skillsLeft(g, mouseX, mouseY);
        }
    }

    private void rightPage(GuiGraphics g, int mouseX, int mouseY) {
        Component esc = Component.translatable("mmmo.menu.esc_hint");
        Book.label(g, small, esc, MenuBookLayout.SHEET_RIGHT + 12 + small.width(esc) / 2, 7, Book.SUB, 8);
        switch (tab) {
            case STATUS -> statusRight(g, mouseX, mouseY);
            case QUESTS -> questsRight(g, mouseX, mouseY);
            case MAP -> mapRight(g);
            case PARTY -> partyRight(g);
            case CLAN -> clanRight(g, mouseX, mouseY);
            case DESARIA -> {
                Rect b = body();
                Book.slip(g, new Rect(b.x() - 8, b.y() - 8, b.w() + 16, b.h() + 16));
                desaria(g, b, mouseX, mouseY);
            }
            case SKILLS -> skillsRight(g, mouseX, mouseY);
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
                open(t);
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

    /** 技の頁: 左の枠の 1 行と上端、右の札の 1 行と、説明を出す高さ。 */
    private static final int SLOT_ROW = 28, SLOT_Y = 62, SKILL_ROW = 22, SKILL_DESC = 46, SKILL_DESC_FROM = 200;
    /** 右の札で説明を出しているスキル(最後に乗せた物)。 */
    private String skillShown = "";

    /** 右の札(使えるスキル)。 */
    private Rect skillSlip() {
        com.mmmo.skill.SkillLoadoutPayload st = com.mmmo.client.ClientSkillLoadout.get();
        int n = skillPool(st).size(), rows = skillRows();
        return MenuBookLayout.slip(width, height, skillQuirks || skillDesaria ? 9999 : n == 0 ? 60 : 26 + Math.min(n, rows) * SKILL_ROW + (n > rows ? 20 : 6) + (skillDescShown() ? SKILL_DESC + 2 : 4));
    }

    /** 説明まで出す高さがあるか(低い画面では吹き出しだけ)。 */
    private boolean skillDescShown() {
        return MenuBookLayout.slipMaxH(height) >= SKILL_DESC_FROM;
    }

    /** 1 頁の行数。 */
    private int skillRows() {
        return Math.max(1, (MenuBookLayout.slipMaxH(height) - 26 - 20 - (skillDescShown() ? SKILL_DESC + 2 : 4)) / SKILL_ROW);
    }

    private void initSkills() {
        com.mmmo.skill.SkillLoadoutPayload st = com.mmmo.client.ClientSkillLoadout.get();
        int right = MenuBookLayout.LEFT + MenuBookLayout.COL_W;
        // 左: 枠の「外す」(固有スキルも外せる: 依頼者の指示 2026-11-22)
        Component clear = Component.translatable("mmmo.menu.skill_edit.clear");
        for (int k = 0; k < st.equipped().size(); k++) {
            int slot = k;
            if (!st.equipped().get(k).isEmpty()) button(BookButton.Look.LINK, small, right - small.width(clear), SLOT_Y + k * SLOT_ROW + 9, small.width(clear), 11, clear,
                    () -> sendSkill(com.mmmo.skill.SkillLoadout.CLEAR, "", slot));
        }
        // パッシブの画面(2026-11-16)
        button(BookButton.Look.LINE, headFont, MenuBookLayout.LEFT, SLOT_Y + (st.equipped().size() + 1) * SLOT_ROW + 8, MenuBookLayout.COL_W, 21, Component.translatable("mmmo.passive.open"),
                () -> minecraft.setScreen(new com.mmmo.client.ui.PassiveScreen()));
        Rect s = skillSlip();
        int rx = s.x() + 12, rr = s.right() - 12;
        // 右の欄の切り替え(覚えたスキル / デザリアのスキル)
        if (com.mmmo.desaria.Desarias.ON) button(BookButton.Look.LINE, small, rr - 52, s.y() + 8, 52, 13,
                Component.translatable(skillDesaria ? "mmmo.menu.skill_edit.view_learned" : "mmmo.menu.skill_edit.view_desaria"), () -> {
            // 奇行の欄は無くした(依頼者の指示 2026-11-16)。覚えたスキルとデザリアのスキルの切り替えだけ
            skillDesaria = !skillDesaria;
            skillQuirks = false;
            rebuildWidgets();
        });
        if (skillDesaria || skillQuirks) return;
        // 右: 固有スキルと覚えたスキル(頁ごと)。枠の番号と「忘れる」(固有スキルは忘れられない)
        java.util.List<String> learned = skillPool(st);
        int rows = skillRows(), pages = Math.max(1, (learned.size() + rows - 1) / rows);
        skillPage = Math.max(0, Math.min(skillPage, pages - 1));
        for (int i = skillPage * rows; i < learned.size() && i < (skillPage + 1) * rows; i++) {
            String id = learned.get(i);
            int y = s.y() + 26 + (i - skillPage * rows) * SKILL_ROW, bx = rr - FORGET_W;
            BookButton forget = button(BookButton.Look.LINK, small, bx, y + 5, FORGET_W, 11,
                    Component.translatable(forgetArmed.equals(id) ? "mmmo.menu.skill_edit.forget_sure" : "mmmo.menu.skill_edit.forget"), () -> {
                if (forgetArmed.equals(id)) {
                    sendSkill(com.mmmo.skill.SkillLoadout.FORGET, id, 0);
                    forgetArmed = "";
                } else {
                    forgetArmed = id;
                }
                rebuildWidgets();
            });
            forget.visible = !st.locked().contains(id) && !st.fixed().contains(id);
            for (int k = st.equipped().size() - 1; k >= 0; k--) {
                int slot = k;
                bx -= SLOT_BTN + (k == st.equipped().size() - 1 ? 6 : 2);
                boolean here = id.equals(st.equipped().get(k));
                BookButton put = button(BookButton.Look.LINE, font, bx, y + 3, SLOT_BTN, 15, Component.literal(String.valueOf(k + 1)), () -> {
                    if (!here) sendSkill(com.mmmo.skill.SkillLoadout.EQUIP, id, slot);
                });
                put.on(here);
            }
        }
        if (pages > 1) {
            int y = s.bottom() - 19 - (skillDescShown() ? SKILL_DESC : 0);
            button(BookButton.Look.LINE, font, rr - 34, y, 16, 14, Component.literal("<"), () -> {
                skillPage = Math.max(0, skillPage - 1);
                rebuildWidgets();
            }).active = skillPage > 0;
            button(BookButton.Look.LINE, font, rr - 16, y, 16, 14, Component.literal(">"), () -> {
                skillPage = skillPage + 1;
                rebuildWidgets();
            }).active = skillPage < pages - 1;
        }
    }

    /** 「忘れる」と枠の番号のボタンの幅。 */
    private static final int FORGET_W = 25, SLOT_BTN = 15;

    /** 右の欄に並べるスキル: 固有スキル → 覚えたスキル(重なりは除く)。 */
    private static java.util.List<String> skillPool(com.mmmo.skill.SkillLoadoutPayload st) {
        java.util.List<String> out = new java.util.ArrayList<>(st.fixed());
        for (String s : st.learned()) if (!out.contains(s)) out.add(s);
        return out;
    }

    /** スキルのキーの字(割り当てが無ければ枠の番号)。 */
    private static String slotKey(int slot) {
        String k = slot < SkillKeys.KEYS.length ? keyHint(SkillKeys.KEYS[slot]).getString() : "";
        return k.isEmpty() ? String.valueOf(slot + 1) : k;
    }

    private void skillsLeft(GuiGraphics g, int mouseX, int mouseY) {
        com.mmmo.skill.SkillLoadoutPayload st = com.mmmo.client.ClientSkillLoadout.get();
        int x = MenuBookLayout.LEFT, w = MenuBookLayout.COL_W;
        title(g, Component.translatable("mmmo.menu.ribbon.skills"), w);
        head(g, Component.translatable("mmmo.menu.skill_edit.slots"), x, SLOT_Y - 13, w);
        if (ClientPlayerRpg.get().classId().isEmpty()) return;
        java.util.List<String> ids = new ArrayList<>(st.equipped());
        String ult = ClientSkillState.get().skills().size() > com.mmmo.skill.SkillRunner.ULTIMATE_SLOT ? ClientSkillState.get().skills().get(com.mmmo.skill.SkillRunner.ULTIMATE_SLOT) : "";
        ids.add(ult);
        for (int k = 0; k < ids.size(); k++) {
            boolean last = k == ids.size() - 1;
            String id = ids.get(k);
            int y = SLOT_Y + k * SLOT_ROW;
            g.drawString(number, com.mmmo.client.ui.UiText.fit(number, slotKey(last ? com.mmmo.skill.SkillRunner.ULTIMATE_SLOT : k), 14), x, y + 8, id.isEmpty() ? Book.DIM : Book.INK, false);
            if (id.isEmpty()) g.drawString(font, Component.translatable(last ? "mmmo.menu.skill_edit.no_ultimate" : "mmmo.menu.skill_edit.empty"), x + 44, y + 9, Book.DIM, false);
            else {
                g.blit(UiSprites.skillIcon(id), x + 16, y + 3, 22, 22, 0F, 0F, 16, 16, 16, 16);
                g.drawString(font, com.mmmo.client.ui.UiText.fit(font, skillName(id).getString(), w - 44 - 22), x + 44, y + 9, Book.INK, false);
                if (last) {
                    Component mark = Component.translatable("mmmo.menu.ougi");
                    g.drawString(small, mark, x + w - small.width(mark), y + 10, Book.SUB, false);
                }
                if (in(mouseX, mouseY, x, y, w - 22, SLOT_ROW)) tip = skillTip(id, st);
            }
            g.fill(x, y + SLOT_ROW - 1, x + w, y + SLOT_ROW, Book.RULE);
        }
        // 固有スキルと忘れるの説明(背の低い画面では出さない)
        int y = SLOT_Y + ids.size() * SLOT_ROW + 38, lines = (height - MenuBookLayout.FOOT - 6 - y) / 10;
        if (lines >= 5) para(g, small, Component.translatable("mmmo.menu.skill_edit.hint"), x, y, w, Book.SUB, lines, 10);
    }

    private List<FormattedCharSequence> skillTip(String id, com.mmmo.skill.SkillLoadoutPayload st) {
        return com.mmmo.client.ui.UiText.split(font, com.mmmo.client.ClientSkillOwners.tip(id)
                .append(st.locked().contains(id) ? Component.literal("\n").append(Component.translatable(lockedKey(id))) : Component.empty()), 220);
    }

    private void skillsRight(GuiGraphics g, int mouseX, int mouseY) {
        com.mmmo.skill.SkillLoadoutPayload st = com.mmmo.client.ClientSkillLoadout.get();
        Rect s = skillSlip();
        Book.slip(g, s);
        int rx = s.x() + 12, rw = s.w() - 24;
        if (ClientPlayerRpg.get().classId().isEmpty()) {
            para(g, font, Component.translatable("mmmo.menu.skill_edit.no_class"), rx, s.y() + 12, rw, Book.SUB, 3, 13);
            return;
        }
        if (skillQuirks) {
            quirks(g, rx, s.y() + 10, rw, s.bottom() - 8, mouseX, mouseY);
            return;
        }
        if (skillDesaria) {
            desariaSkills(g, rx, s.y() + 10, rw, s.bottom() - 8, mouseX, mouseY, "", st);
            return;
        }
        head(g, Component.translatable("mmmo.menu.skill_edit.learned"), rx, s.y() + 9, rw);
        java.util.List<String> learned = skillPool(st);
        if (learned.isEmpty()) {
            para(g, font, Component.translatable("mmmo.menu.skill_edit.none"), rx, s.y() + 28, rw, Book.SUB, 3, 13);
            return;
        }
        boolean desc = skillDescShown();
        int rows = skillRows(), buttons = FORGET_W + (SLOT_BTN + 2) * st.equipped().size() + 8;
        if (!learned.contains(skillShown)) skillShown = learned.get(Math.min(learned.size() - 1, skillPage * rows));
        for (int i = skillPage * rows; i < learned.size() && i < (skillPage + 1) * rows; i++) {
            String id = learned.get(i);
            int y = s.y() + 26 + (i - skillPage * rows) * SKILL_ROW;
            boolean over = in(mouseX, mouseY, rx, y, rw - buttons, SKILL_ROW), fixed = st.fixed().contains(id);
            if (over) {
                skillShown = id;
                if (!desc || st.locked().contains(id)) tip = skillTip(id, st);
            }
            if (desc && id.equals(skillShown)) g.fill(rx - 5, y, rx + rw + 5, y + SKILL_ROW - 1, Book.SEL);
            g.blit(UiSprites.skillIcon(id), rx, y + 2, 17, 17, 0F, 0F, 16, 16, 16, 16);
            // 固有スキルは「忘れる」の所に「固有」(忘れられない)
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, skillName(id).getString(), rw - buttons - 22), rx + 22, y + 6, Book.INK, false);
            if (fixed) g.drawString(small, Component.translatable("mmmo.menu.skill_edit.fixed"), rx + rw - FORGET_W, y + 7, Book.SUB, false);
            g.fill(rx, y + SKILL_ROW - 1, rx + rw, y + SKILL_ROW, Book.RULE);
        }
        if (learned.size() > rows) g.drawString(small, (skillPage + 1) + " / " + (learned.size() + rows - 1) / rows, rx, s.bottom() - 16 - (desc ? SKILL_DESC : 0), Book.SUB, false);
        if (desc) {
            int y = s.bottom() - SKILL_DESC;
            g.blit(UiSprites.skillIcon(skillShown), rx, y + 2, 32, 32, 0F, 0F, 16, 16, 16, 16);
            g.drawString(headFont, skillName(skillShown), rx + 40, y, Book.INK, false);
            para(g, small, skillDesc(skillShown), rx + 40, y + 14, rw - 40, Book.SUB, 3, 9);
            if (in(mouseX, mouseY, rx, y, rw, SKILL_DESC - 6)) tip = skillTip(skillShown, st);
        }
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
            wrapped(g, Component.translatable("mmmo.menu.skill_edit.desaria_none"), rx, y + LINE + 5, rw, UiTheme.TEXT_DIM, 4);
        } else {
            java.util.List<String> passives = new java.util.ArrayList<>(st.parts());
            passives.removeAll(st.actives());
            for (int sec = 0; sec < 2; sec++) {
                java.util.List<String> list = sec == 0 ? st.actives() : passives;
                if (y > bottom - LINE * 2) break;
                head(g, Component.translatable(sec == 0 ? "mmmo.menu.desaria.actives" : "mmmo.menu.desaria.passives"), rx, y, rw);
                y += LINE + 4;
                if (list.isEmpty()) y = wrapped(g, Component.translatable(sec == 0 ? "mmmo.menu.desaria.no_actives" : "mmmo.menu.desaria.no_passives"), rx, y, rw, UiTheme.TEXT_DIM, 2) + 3;
                for (String part : list) {
                    if (y > bottom - LINE * 2) break;
                    Component name = Component.translatable("desaria.mmmo.part." + part), desc = Component.translatable("desaria.mmmo.part." + part + ".desc");
                    g.drawString(font, com.mmmo.client.ui.UiText.fit(font, name.getString(), rw), rx, y, color, false);
                    g.drawString(font, com.mmmo.client.ui.UiText.fit(font, desc.getString(), rw), rx, y + LINE, UiTheme.TEXT_DIM, false);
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
            UiDraw.textCentered(g, font, Component.translatable("mmmo.menu.desaria.asleep"), b.centerX(), b.y() + 30, UiTheme.TEXT_DIM);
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
                wrapped(g, Component.translatable("mmmo.menu.desaria.seed_hint"), rx, y + 6, rw, UiTheme.TEXT_DIM, 4);
            } else {
                wrapped(g, Component.translatable("mmmo.menu.desaria.seed_hover"), rx, b.y() + 16, rw, UiTheme.TEXT_DIM, 4);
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
                wrapped(g, Component.translatable("mmmo.menu.desaria.form_hover"), fx, b.y() + 16, fw, UiTheme.TEXT_DIM, 4);
            }
            int hintY = b.y() + 16 + (opts.size() + 1) / 2 * 20 + 6;
            wrapped(g, Component.translatable(st.needsBranch() ? "mmmo.menu.desaria.branch_hint" : "mmmo.menu.desaria.form_hint"), b.x(), Math.max(b.y() + 82, hintY), 168, UiTheme.TEXT_DIM, 5);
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
                wrapped(g, Component.translatable("mmmo.menu.desaria.form_hover"), fx, b.y() + 16, fw, UiTheme.TEXT_DIM, 4);
            }
            wrapped(g, Component.translatable("mmmo.menu.desaria.form_hint"), b.x(), b.y() + 82, 168, UiTheme.TEXT_DIM, 5);
            return;
        }
        if (st.tier() <= 0) {
            // 種(観察中): 孵化までの経験値と、孵化のきっかけ
            UiDraw.text(g, font, Component.translatable("mmmo.menu.desaria.observing", Component.translatable("desaria.mmmo.wish." + st.wish())), b.x(), b.y(), color);
            int y = wrapped(g, Component.translatable("mmmo.menu.desaria.hatch_hint"), b.x(), b.y() + 16, b.w(), UiTheme.TEXT, 4);
            if (st.need() > 0) g.drawString(font, Component.translatable("mmmo.menu.desaria.progress", Math.min(st.exp(), st.need()), st.need()), b.x(), y + 6, UiTheme.TEXT_DIM, false);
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
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, Component.translatable("mmmo.menu.desaria.hint." + com.mmmo.desaria.Form.effective(st.form()).id()).getString(), DES_LEFT), b.x(), b.y() + 50, UiTheme.TEXT_DIM, false);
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
        if (y < b.bottom() - LINE) wrapped(g, next, b.x(), Math.max(y + 2, b.bottom() - LINE * 2), DES_LEFT, UiTheme.TEXT_DIM, 2);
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
            wrapped(g, Component.literal(line.toString()), rx, y, w, UiTheme.TEXT_DIM, 3);
        }
    }

    private void initClan() {
        if (minecraft == null || minecraft.player == null) return;
        com.mmmo.party.ClanStatePayload st = com.mmmo.client.ClientClan.get();
        java.util.UUID me = minecraft.player.getUUID();
        boolean leader = st.inClan() && st.leader().equals(me);
        boolean staff = leader || st.officers().contains(me);
        int x = MenuBookLayout.LEFT, right = x + MenuBookLayout.COL_W;
        if (!st.inClan()) {
            // 入っていない: 名前を打って作る(3000 ヴェル)
            clanName = field(x, CLAN_Y + 4, MenuBookLayout.COL_W - 44, Component.translatable("mmmo.menu.clan.name"));
            clanName.setMaxLength(com.mmmo.party.Clans.NAME_MAX);
            button(BookButton.Look.FILL, font, right - 38, CLAN_Y, 38, 17, Component.translatable("mmmo.menu.clan.create"), () -> sendClan(com.mmmo.party.ClanActionPayload.CREATE, me, clanName.getValue()));
        }
        int y = CLAN_Y;
        for (com.mmmo.party.ClanStatePayload.Member m : st.members()) {
            boolean other = !m.id().equals(me), mStaff = m.id().equals(st.leader()) || st.officers().contains(m.id());
            int bx = right;
            if (other && (leader || (staff && !mStaff))) bx = small(bx, y + 1, "mmmo.menu.party.kick", () -> sendClan(com.mmmo.party.ClanActionPayload.KICK, m.id(), ""));
            if (leader && other) {
                // 副リーダーの任命・解任、リーダーの譲渡
                bx = small(bx, y + 1, "mmmo.menu.party.promote", () -> sendClan(com.mmmo.party.ClanActionPayload.PROMOTE, m.id(), ""));
                small(bx, y + 1, st.officers().contains(m.id()) ? "mmmo.menu.clan.officer_off" : "mmmo.menu.clan.officer_on", () -> sendClan(com.mmmo.party.ClanActionPayload.OFFICER, m.id(), ""));
            }
            y += CLAN_ROW;
        }
        if (st.inClan()) {
            // 下の段: 抜ける・解散・紋章の形と色(1 つずつ送る)・砦と攻城戦(2026-11-23)
            y = CLAN_Y + CLAN_ROW * com.mmmo.party.Clans.MAX + 6;
            int w = (MenuBookLayout.COL_W - 8) / 3;
            button(BookButton.Look.LINE, font, x, y, w, 16, Component.translatable("mmmo.menu.clan.forts"),
                    () -> PacketDistributor.sendToServer(new com.mmmo.world.SiegeActionPayload(com.mmmo.world.SiegeActionPayload.OPEN, "")));
            button(BookButton.Look.LINE, font, x + w + 4, y, w, 16, Component.translatable("mmmo.menu.party.leave"), () -> sendClan(com.mmmo.party.ClanActionPayload.LEAVE, me, ""));
            if (leader) {
                button(BookButton.Look.LINE, font, x + (w + 4) * 2, y, w, 16, Component.translatable("mmmo.menu.clan.disband"), () -> sendClan(com.mmmo.party.ClanActionPayload.DISBAND, me, ""));
                button(BookButton.Look.LINE, font, x, y + 19, w, 16, Component.translatable("mmmo.menu.clan.emblem_shape"),
                        () -> sendClan(com.mmmo.party.ClanActionPayload.EMBLEM, me, ((st.emblemShape() + 1) % com.mmmo.party.Clans.EMBLEM_SHAPES) + "," + st.emblemColor()));
                button(BookButton.Look.LINE, font, x + w + 4, y + 19, w, 16, Component.translatable("mmmo.menu.clan.emblem_color"),
                        () -> sendClan(com.mmmo.party.ClanActionPayload.EMBLEM, me, st.emblemShape() + "," + ((st.emblemColor() + 1) % com.mmmo.party.Clans.EMBLEM_COLORS)));
            }
        }
        // 右の札: 届いた招待と、誘える冒険者
        Rect s = clanSlip();
        int rr = s.right() - 12;
        y = s.y() + 10 + clanTop(st);
        if (clanInvites(st)) {
            y += HEAD_ROW;
            for (com.mmmo.party.ClanStatePayload.Invite inv : st.invites()) {
                int bx = small(rr, y + 1, "mmmo.menu.party.decline", () -> sendClan(com.mmmo.party.ClanActionPayload.DECLINE, inv.clan(), ""));
                small(bx, y + 1, "mmmo.menu.party.accept", () -> sendClan(com.mmmo.party.ClanActionPayload.ACCEPT, inv.clan(), ""));
                y += LIST_ROW;
            }
            y += (st.invites().isEmpty() ? LIST_ROW : 0) + 6;
        }
        y += HEAD_ROW;
        boolean canInvite = staff && st.members().size() < com.mmmo.party.Clans.MAX;
        for (net.minecraft.client.multiplayer.PlayerInfo info : clanCandidates()) {
            if (y + LIST_ROW > s.bottom() - 6) break;
            if (canInvite) small(rr, y + 1, "mmmo.menu.party.invite", () -> sendClan(com.mmmo.party.ClanActionPayload.INVITE, info.getProfile().getId(), ""));
            y += LIST_ROW;
        }
    }

    /** 仲間とクランの頁: クランの顔ぶれの上端と 1 行、パーティの顔ぶれの上端と 1 行、右の札の見出しと 1 行。 */
    private static final int CLAN_Y = 82, CLAN_ROW = 17, PARTY_Y = 66, PARTY_ROW = 25, HEAD_ROW = 17, LIST_ROW = 17;

    /** 右端 right に寄せた小さなボタン。次(左隣)の右端を返す。 */
    private int small(int right, int y, String key, Runnable press) {
        Component text = Component.translatable(key);
        int w = small.width(text) + 7;
        button(BookButton.Look.LINE, small, right - w, y, w, 13, text, press);
        return right - w - 2;
    }

    /** 枠の無い入力欄(下に線を引く)。 */
    private net.minecraft.client.gui.components.EditBox field(int x, int y, int w, Component hint) {
        net.minecraft.client.gui.components.EditBox e = new net.minecraft.client.gui.components.EditBox(font, x, y, w, 12, hint);
        e.setBordered(false);
        addRenderableWidget(e);
        e.setTextColor(Book.INK & 0xFFFFFF);
        e.setHint(hint.copy().withStyle(s -> s.withColor(Book.DIM & 0xFFFFFF)));
        return e;
    }

    /** 右の札の上に、週の依頼と特典を出す高さ。 */
    private static int clanTop(com.mmmo.party.ClanStatePayload st) {
        return st.inClan() ? HEAD_ROW + com.mmmo.party.Clans.Weekly.values().length * 13 + 20 : 0;
    }

    /** 届いた招待の段を出すか(入っている間は、届いている時だけ)。 */
    private static boolean clanInvites(com.mmmo.party.ClanStatePayload st) {
        return !st.inClan() || !st.invites().isEmpty();
    }

    private Rect clanSlip() {
        com.mmmo.party.ClanStatePayload st = com.mmmo.client.ClientClan.get();
        int h = 18 + clanTop(st) + (clanInvites(st) ? HEAD_ROW + Math.max(1, st.invites().size()) * LIST_ROW + 6 : 0) + HEAD_ROW + Math.max(1, clanCandidates().size()) * LIST_ROW;
        return MenuBookLayout.slip(width, height, h);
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

    private void clanLeft(GuiGraphics g) {
        if (minecraft.player == null) return;
        com.mmmo.party.ClanStatePayload st = com.mmmo.client.ClientClan.get();
        int x = MenuBookLayout.LEFT, w = MenuBookLayout.COL_W;
        title(g, Component.translatable("mmmo.menu.ribbon.friends"), 70);
        if (!st.inClan()) {
            head(g, Component.translatable("mmmo.menu.clan.none"), x, 51, w);
            g.drawString(small, Component.translatable("mmmo.menu.clan.create_hint", com.mmmo.party.Clans.NAME_MIN, com.mmmo.party.Clans.NAME_MAX, com.mmmo.party.Clans.CREATE_COST), x, 66, Book.SUB, false);
            g.fill(x, CLAN_Y + 16, x + w - 44, CLAN_Y + 17, Book.INK);
            return;
        }
        // 紋章・名前・人数、レベルと経験値
        Component emblem = Component.literal(com.mmmo.party.Clans.EMBLEM_GLYPHS[st.emblemShape()]).withStyle(com.mmmo.party.Clans.EMBLEM_TINTS[st.emblemColor()]);
        g.fill(x, 49, x + 13, 62, Book.INK);   // 紋の色は明るい物が多いので、墨の地に置く
        g.drawString(minecraft.font, emblem, x + 7 - minecraft.font.width(emblem) / 2, 52, 0xFFFFFFFF, false);
        head(g, Component.translatable("mmmo.menu.clan.members", st.name(), st.members().size(), com.mmmo.party.Clans.MAX), x + 18, 51, w - 18);
        int lv = st.level();
        boolean top = lv >= com.mmmo.party.Clans.MAX_LEVEL;
        Component lvText = top ? Component.translatable("mmmo.menu.clan.level_max", lv) : Component.translatable("mmmo.menu.clan.level", lv, st.exp(), com.mmmo.party.Clans.LEVEL_EXP[lv]);
        g.drawString(small, com.mmmo.client.ui.UiText.fit(small, lvText.getString(), w), x, 65, Book.SUB, false);
        Book.bar(g, x, 75, w, 3, top ? 1F : st.exp() / (float) Math.max(1, com.mmmo.party.Clans.LEVEL_EXP[lv]), Book.ACCENT);
        int y = CLAN_Y;
        boolean leader = st.leader().equals(minecraft.player.getUUID());
        for (com.mmmo.party.ClanStatePayload.Member m : st.members()) {
            String name = (m.id().equals(st.leader()) ? "★" : st.officers().contains(m.id()) ? "☆" : "") + m.name();
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, name, w - (leader ? 76 : 26)), x, y + 3, m.online() ? Book.INK : Book.DIM, false);
            g.fill(x, y + CLAN_ROW - 1, x + w, y + CLAN_ROW, Book.RULE);
            y += CLAN_ROW;
        }
    }

    private void clanRight(GuiGraphics g, int mouseX, int mouseY) {
        if (minecraft.player == null) return;
        com.mmmo.party.ClanStatePayload st = com.mmmo.client.ClientClan.get();
        Rect s = clanSlip();
        Book.slip(g, s);
        int x = s.x() + 12, w = s.w() - 24, y = s.y() + 10;
        if (st.inClan()) {
            // 週の依頼と特典
            head(g, Component.translatable("mmmo.menu.clan.weekly"), x, y, w);
            int wy = y + HEAD_ROW - 1;
            for (com.mmmo.party.Clans.Weekly wk : com.mmmo.party.Clans.Weekly.values()) {
                int n = st.weekly()[wk.ordinal()];
                String count = n + " / " + wk.goal;
                g.drawString(font, com.mmmo.client.ui.UiText.fit(font, Component.translatable("clan.mmmo.weekly." + wk.name().toLowerCase(java.util.Locale.ROOT)).getString(), w - 60), x, wy, n >= wk.goal ? Book.ACCENT : Book.INK, false);
                g.drawString(font, count, x + w - font.width(count), wy, n >= wk.goal ? Book.ACCENT : Book.INK, false);
                wy += 13;
            }
            Component perk = Component.translatable("mmmo.menu.clan.perks", Math.round(com.mmmo.party.Clans.PERK_STEP * 100 * st.level()));
            g.drawString(small, com.mmmo.client.ui.UiText.fit(small, perk.getString(), w), x, wy + 2, Book.SUB, false);
            if (in(mouseX, mouseY, x, wy, w, 12)) tip = com.mmmo.client.ui.UiText.split(font, Component.translatable("mmmo.menu.clan.perks_tip",
                    Math.round(com.mmmo.party.Clans.PERK_STEP * 100), com.mmmo.party.Clans.ALLY_LEVEL, Math.round(com.mmmo.party.Clans.ALLY_DAMAGE * 100),
                    com.mmmo.party.Clans.DEATH_LEVEL, com.mmmo.party.Clans.FRAME_LEVEL), 220);
            y += clanTop(st);
        }
        if (clanInvites(st)) y = names(g, "mmmo.menu.party.invites", "mmmo.menu.party.no_invites", st.invites().stream().map(com.mmmo.party.ClanStatePayload.Invite::name).toList(), x, y, w, 52, s.bottom()) + 6;
        names(g, "mmmo.menu.party.candidates", "mmmo.menu.party.no_candidates", clanCandidates().stream().map(i -> i.getProfile().getName()).toList(), x, y, w, 28, s.bottom());
    }

    /** 見出しと名前の並び(右の room はボタンの分)。次の y を返す。 */
    private int names(GuiGraphics g, String key, String none, List<String> list, int x, int y, int w, int room, int bottom) {
        head(g, Component.translatable(key), x, y, w);
        y += HEAD_ROW;
        if (list.isEmpty()) {
            g.drawString(font, Component.translatable(none), x, y + 3, Book.DIM, false);
            return y + LIST_ROW;
        }
        for (String n : list) {
            if (y + LIST_ROW > bottom - 6) break;
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, n, w - room), x, y + 3, Book.INK, false);
            g.fill(x, y + LIST_ROW - 1, x + w, y + LIST_ROW, Book.RULE);
            y += LIST_ROW;
        }
        return y;
    }

    // ---- 仲間

    private static void send(int kind, java.util.UUID target) {
        PacketDistributor.sendToServer(new com.mmmo.party.PartyActionPayload(kind, target));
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

    private Rect partySlip() {
        return MenuBookLayout.slip(width, height, 18 + (HEAD_ROW + 3) * 2 + (Math.max(1, com.mmmo.client.ClientParty.get().invites().size()) + Math.max(1, candidates().size())) * LIST_ROW);
    }

    /** 仲間の頁のボタン(顔ぶれが変わるたびに作り直す)。並びは partyLeft・partyRight(描く側)と同じ。 */
    private void initParty() {
        if (minecraft == null || minecraft.player == null) return;
        com.mmmo.party.PartyStatePayload st = com.mmmo.client.ClientParty.get();
        java.util.UUID me = minecraft.player.getUUID();
        boolean leader = st.inParty() && st.leader().equals(me);
        int x = MenuBookLayout.LEFT, right = x + MenuBookLayout.COL_W, y = PARTY_Y;
        for (com.mmmo.party.PartyStatePayload.Member m : st.members()) {
            int bx = right;
            if (leader && !m.id().equals(me)) {
                bx = small(bx, y + 5, "mmmo.menu.party.kick", () -> send(com.mmmo.party.PartyActionPayload.KICK, m.id()));
                bx = small(bx, y + 5, "mmmo.menu.party.promote", () -> send(com.mmmo.party.PartyActionPayload.PROMOTE, m.id()));
            }
            // 取引の申し込み(依頼者の指示 2026-11-23。/trade <名前> と同じ。8 ブロックまで)
            if (!m.id().equals(me) && m.online()) small(bx, y + 5, "mmmo.menu.party.trade", () -> requestTrade(m.name()));
            y += PARTY_ROW;
        }
        // 下の段: パーティ募集の掲示板(依頼者の決定 2026-11-24。どこでも開ける。party/Recruits)・抜ける・戦闘不能の間だけ町へ帰還
        y = PARTY_Y + Math.max(1, st.members().size()) * PARTY_ROW + 7;
        boolean down = com.mmmo.client.ClientParty.selfDownedTicks() >= 0;
        int w = down ? 76 : 100;
        button(BookButton.Look.FILL, font, x, y, w, 18, Component.translatable("mmmo.recruit.open"),
                () -> PacketDistributor.sendToServer(new com.mmmo.party.RecruitActionPayload(com.mmmo.party.RecruitActionPayload.OPEN, "", "")));
        if (st.inParty()) button(BookButton.Look.LINE, font, x + w + 4, y, 40, 18, Component.translatable("mmmo.menu.party.leave"), () -> send(com.mmmo.party.PartyActionPayload.LEAVE, me));
        if (down) button(BookButton.Look.LINE, font, right - 52, y, 52, 18, Component.translatable("mmmo.menu.party.give_up"), () -> send(com.mmmo.party.PartyActionPayload.GIVE_UP, me));
        Rect s = partySlip();
        int rr = s.right() - 12;
        y = s.y() + 10 + HEAD_ROW;
        for (com.mmmo.party.PartyStatePayload.Invite inv : st.invites()) {
            int bx = small(rr, y + 1, "mmmo.menu.party.decline", () -> send(com.mmmo.party.PartyActionPayload.DECLINE, inv.from()));
            small(bx, y + 1, "mmmo.menu.party.accept", () -> send(com.mmmo.party.PartyActionPayload.ACCEPT, inv.from()));
            y += LIST_ROW;
        }
        // 誘えるのは、組んでいない時か、リーダーで席が空いている時
        boolean canInvite = !st.inParty() || (leader && st.members().size() < com.mmmo.party.PartyBook.MAX);
        y += (st.invites().isEmpty() ? LIST_ROW : 0) + 6 + HEAD_ROW;
        for (net.minecraft.client.multiplayer.PlayerInfo info : candidates()) {
            if (y + LIST_ROW > s.bottom() - 6) break;
            int bx = rr;
            if (canInvite) bx = small(bx, y + 1, "mmmo.menu.party.invite", () -> send(com.mmmo.party.PartyActionPayload.INVITE, info.getProfile().getId()));
            small(bx, y + 1, "mmmo.menu.party.trade", () -> requestTrade(info.getProfile().getName()));
            y += LIST_ROW;
        }
    }

    /** 取引を申し込む(コマンド /trade <名前> を送る。判定・距離・相手への知らせはサーバーの Trade.request)。 */
    private void requestTrade(String name) {
        if (minecraft != null && minecraft.player != null) minecraft.player.connection.sendCommand("trade " + name);
    }

    private void partyLeft(GuiGraphics g) {
        if (minecraft.player == null) return;
        com.mmmo.party.PartyStatePayload st = com.mmmo.client.ClientParty.get();
        int x = MenuBookLayout.LEFT, w = MenuBookLayout.COL_W, y = PARTY_Y;
        title(g, Component.translatable("mmmo.menu.ribbon.friends"), 70);
        head(g, Component.translatable("mmmo.menu.party.members", st.members().size(), com.mmmo.party.PartyBook.MAX), x, 51, w);
        if (st.members().isEmpty()) g.drawString(font, Component.translatable("mmmo.menu.party.none"), x, y + 6, Book.DIM, false);
        boolean leader = st.inParty() && st.leader().equals(minecraft.player.getUUID());
        for (com.mmmo.party.PartyStatePayload.Member m : st.members()) {
            boolean me = m.id().equals(minecraft.player.getUUID());
            int room = w - (me ? 0 : leader ? 78 : 28);
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, (m.id().equals(st.leader()) ? "★" : "") + m.name(), room), x, y + 2, m.online() ? Book.INK : Book.DIM, false);
            Component info = Component.translatable("class.mmmo." + (m.classId().isEmpty() ? "none" : m.classId())).append("  ").append(Component.translatable("mmmo.hud.level", m.level()));
            g.drawString(small, info, x, y + 13, Book.SUB, false);
            g.fill(x, y + PARTY_ROW - 1, x + w, y + PARTY_ROW, Book.RULE);
            y += PARTY_ROW;
        }
    }

    private void partyRight(GuiGraphics g) {
        if (minecraft.player == null) return;
        com.mmmo.party.PartyStatePayload st = com.mmmo.client.ClientParty.get();
        Rect s = partySlip();
        Book.slip(g, s);
        int x = s.x() + 12, w = s.w() - 24;
        int y = names(g, "mmmo.menu.party.invites", "mmmo.menu.party.no_invites", st.invites().stream().map(com.mmmo.party.PartyStatePayload.Invite::name).toList(), x, s.y() + 10, w, 52, s.bottom());
        names(g, "mmmo.menu.party.candidates", "mmmo.menu.party.no_candidates", candidates().stream().map(i -> i.getProfile().getName()).toList(), x, y + 6, w, 52, s.bottom());
    }

    // ---- 状態

    /** 状態の頁: ステータスの上端と 1 行の高さ、棒がいっぱいになる値(これより高いステータスがあればその値)。 */
    private static final int STATS_Y = 80, STAT_ROW = 23, STAT_BAR_FULL = 50;

    /** 左: 職・レベル・経験値・極め、ステータス(一番高い物の棒は朱)。 */
    private void statusLeft(GuiGraphics g, int mouseX, int mouseY) {
        LocalPlayer p = minecraft.player;
        if (p == null) return;
        PlayerRpgPayload rpg = ClientPlayerRpg.get();
        int x = MenuBookLayout.LEFT, w = MenuBookLayout.COL_W, right = x + w;
        title(g, rpg.job().isEmpty() ? Component.translatable("class.mmmo." + (rpg.classId().isEmpty() ? "none" : rpg.classId())) : Component.translatable("job.mmmo." + rpg.job()), w);
        // レベル・経験値の棒・経験値(同行補正の間は「→ Lv」。全文は乗せた時の吹き出し)
        int y = 50;
        Component lv = Component.translatable("mmmo.hud.level", rpg.level());
        if (rpg.syncLevel() != rpg.level()) lv = lv.copy().append(" ").append(Component.translatable("mmmo.menu.sync_level_short", rpg.syncLevel()));
        g.drawString(number, lv, x, y - 1, Book.INK, false);
        if (rpg.syncLevel() != rpg.level() && in(mouseX, mouseY, x, y - 2, number.width(lv), 14))
            tip = com.mmmo.client.ui.UiText.split(font, Component.translatable("mmmo.hud.level", rpg.level()).append(" ").append(Component.translatable("mmmo.menu.sync_level", rpg.syncLevel())), 220);
        String exp = String.format("%,d / %,d", rpg.exp(), rpg.expToNext());
        int bx = x + number.width(lv) + 8, ex = right - small.width(exp);
        if (ex - bx < 24) ex = right;
        else g.drawString(small, exp, ex, y + 2, Book.SUB, false);
        Book.bar(g, bx, y + 4, (ex == right ? right : ex - 7) - bx, 3, rpg.expToNext() > 0 ? (float) rpg.exp() / rpg.expToNext() : 0F, Book.ACCENT);
        if (in(mouseX, mouseY, bx, y - 1, right - bx, 12)) tip = List.of(Component.translatable("mmmo.menu.exp", rpg.exp(), rpg.expToNext()).getVisualOrderText());
        // 職の極め(乗せると中身)
        com.mmmo.playerclass.MasteryPayload ms = com.mmmo.client.ClientMastery.get();
        if (!ms.source().isEmpty()) {
            y = 65;
            Component label = Component.translatable("mmmo.menu.mastery");
            String val = Math.round(ms.degree() * 100) + "%";
            g.drawString(small, label, x, y, Book.SUB, false);
            g.drawString(small, val, right - small.width(val), y, Book.SUB, false);
            Book.bar(g, x + small.width(label) + 8, y + 3, w - small.width(label) - small.width(val) - 15, 2, ms.degree(), Book.BAR);
            if (in(mouseX, mouseY, x, y - 2, w, 11)) tip = masteryTip(ms);
        }
        // ステータス(点はスキルボードで振る)
        int best = 0;
        for (Stat s : Stat.values()) best = Math.max(best, rpg.stat(s));
        y = STATS_Y;
        for (Stat s : Stat.values()) {
            int v = rpg.stat(s);
            String n = String.valueOf(v);
            g.drawString(font, Component.translatable(s.nameKey()), x, y + 7, Book.INK, false);
            g.drawString(number, n, x + 50 - number.width(n), y + 5, Book.INK, false);
            Book.bar(g, x + 58, y + 5, w - 58, 4, v / (float) Math.max(STAT_BAR_FULL, best), v == best && v > 0 ? Book.ACCENT : Book.BAR);
            g.drawString(small, com.mmmo.client.ui.UiText.fit(small, statEffect(rpg, s), w - 58), x + 58, y + 12, Book.SUB, false);
            g.fill(x, y + STAT_ROW - 1, right, y + STAT_ROW, Book.RULE);
            y += STAT_ROW;
        }
        String money = Component.translatable("mmmo.vel", String.format("%,d", com.mmmo.client.ClientWallet.get())).getString();
        g.drawString(small, money, right - small.width(money), height - MenuBookLayout.FOOT + 2, Book.INK, false);
    }

    /** 右: 今居る所、スキルの札(説明は乗せた時の吹き出し)、能力値の札。 */
    private void statusRight(GuiGraphics g, int mouseX, int mouseY) {
        LocalPlayer p = minecraft.player;
        if (p == null) return;
        Rect v = MenuBookLayout.values(width, height), s = MenuBookLayout.skills(width, height);
        String town = p.level().dimension().equals(ModDimensions.WORLD) ? com.mmmo.ui.TownEntry.townAt(p.getX(), p.getZ(), null) : null;
        Component place = Component.translatable(town != null ? "site.mmmo." + town : "region.mmmo." + com.mmmo.world.Continent.regionAt(p.getX(), p.getZ()).id);
        Book.label(g, number, place, (MenuBookLayout.wide(width) ? v.right() - 3 : MenuBookLayout.ribbon(0, width, true).x() - 9) - number.width(place) / 2, v.y() - 20, Book.INK, 13);

        Book.slip(g, v);
        AttributeInstance mana = p.getAttribute(AttributeRegistry.MAX_MANA);
        String[][] values = {
                {"hp", Mth.ceil(p.getHealth()) + "/" + Mth.ceil(p.getMaxHealth())},
                {"mana", ClientMagicData.getPlayerMana() + "/" + (mana != null ? Mth.floor(mana.getValue()) : 0)},
                {"crit_chance", percent(p.getAttributeValue(ModAttributes.CRIT_CHANCE))},
                {"crit_damage", Math.round(p.getAttributeValue(ModAttributes.CRIT_DAMAGE) * 100) + "%"},
                {"reduction", percent(p.getAttributeValue(ModAttributes.DAMAGE_REDUCTION))},
                {"evasion", percent(p.getAttributeValue(ModAttributes.EVASION))}};
        int colW = (v.w() - 16) / 3;
        for (int i = 0; i < values.length; i++) {
            int cx = v.x() + 9 + (i % 3) * colW, cy = v.y() + 8 + (i / 3) * 25;
            g.drawString(small, Component.translatable("mmmo.menu.short." + values[i][0]), cx, cy, Book.SUB, false);
            Font f = headFont.width(values[i][1]) <= colW - 3 ? headFont : small;
            g.drawString(f, com.mmmo.client.ui.UiText.fit(f, values[i][1], colW - 1), cx, cy + (f == small ? 11 : 9), Book.INK, false);
            if (in(mouseX, mouseY, cx, cy, colW, 23)) tip = List.of(Component.translatable("mmmo.menu." + values[i][0]).append("  " + values[i][1]).getVisualOrderText());
        }

        Book.slip(g, s);
        SkillStatePayload st = ClientSkillState.get();
        int n = Math.max(1, st.skills().size()), cell = (s.w() - 10) / n;
        for (int i = 0; i < st.skills().size(); i++) {
            String id = st.skills().get(i);
            int cx = s.x() + 5 + i * cell + cell / 2, ix = cx - 16, iy = s.y() + 7;
            if (id.isEmpty()) {
                g.fill(ix, iy, ix + 32, iy + 32, Book.BAR_BACK);
                Component none = Component.translatable("mmmo.menu.no_skill");
                g.drawString(small, none, cx - small.width(none) / 2, iy + 41, Book.DIM, false);
            } else {
                g.blit(UiSprites.skillIcon(id), ix, iy, 32, 32, 0F, 0F, 16, 16, 16, 16);
                List<FormattedCharSequence> name = com.mmmo.client.ui.UiText.clamp(small, skillName(id), cell - 1, 2);
                for (int k = 0; k < name.size(); k++) g.drawString(small, name.get(k), cx - small.width(name.get(k)) / 2, iy + (name.size() == 1 ? 41 : 36 + k * 9), Book.INK, false);
            }
            String key = com.mmmo.client.ui.UiText.fit(small, slotKey(i), 26);
            int kw = Math.max(10, small.width(key) + 5);
            g.fill(ix + 33 - kw, iy + 23, ix + 33, iy + 33, id.isEmpty() ? Book.DIM : Book.ACCENT);
            BookFont.light(g, small, key, ix + 33 - kw + (kw - small.width(key)) / 2F, iy + 24, Book.ON);
            if (!id.isEmpty() && in(mouseX, mouseY, cx - cell / 2, s.y(), cell, s.h())) {
                int total = i < st.total().size() ? st.total().get(i) : 0;
                net.minecraft.network.chat.MutableComponent text = skillName(id).copy().append("  ").append(Component.translatable("mmmo.menu.skill_key", slotKey(i)));
                if (total > 0) text.append("  ").append(Component.translatable("mmmo.menu.cooldown", total / 20));
                tip = com.mmmo.client.ui.UiText.split(font, text.append("\n").append(skillDesc(id)), 220);
            }
        }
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
            lines.add(Component.translatable("mmmo.mastery.tip.final").withStyle(st -> st.withColor(UiTheme.TEXT_DIM & 0xFFFFFF)));
            lines.add(Component.translatable("mmmo.mastery.tip.rewrite").withStyle(st -> st.withColor(UiTheme.TEXT_DIM & 0xFFFFFF)));
        }
        List<FormattedCharSequence> out = new java.util.ArrayList<>();
        for (Component c : lines) out.addAll(com.mmmo.client.ui.UiText.split(font, c, 220));
        return out;
    }

    // ---- 依頼

    /** 依頼の一覧の 1 行。並びは Wynncraft と同じ: 進行中 → 受けられる → まだ受けられない(レベル不足)→ 終えた(依頼者の決定 2026-11-17)。 */
    private record QuestRow(int kind, String id, Object data) {
        static final int ACTIVE = 0, HEADING = 1, OFFER = 2, LOCKED = 3, DONE = 4;
    }

    /** 一覧の上端(題・探す欄・絞り込みと並べ替えの下)と 1 行の高さ。 */
    private static final int QUEST_LIST_Y = 86, QUEST_ROW = 18;
    /** 選んだ依頼(右の札に出す)と、その行。 */
    private static String questPick = "";
    @org.jetbrains.annotations.Nullable
    private QuestRow shownQuest;

    private List<QuestRow> questRows() {
        QuestSyncPayload qs = ClientQuests.get();
        List<QuestRow> rows = new ArrayList<>();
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
                rows.add(new QuestRow(QuestRow.HEADING, switch (gr) {
                    case ACTIVE -> "mmmo.menu.quest.active";
                    case OFFER -> "mmmo.menu.quest.offers";
                    case LOCKED -> "mmmo.menu.quest.locked";
                    case DONE -> "mmmo.menu.quest.done";
                }, (int) shown.stream().filter(x -> x.group() == gr).count()));
            }
            rows.add(switch (e.group()) {
                case ACTIVE -> new QuestRow(QuestRow.ACTIVE, e.id(), data.get("A" + e.id()));
                case OFFER -> new QuestRow(QuestRow.OFFER, e.id(), data.get("O" + e.id()));
                case LOCKED -> new QuestRow(QuestRow.LOCKED, e.id(), data.get("O" + e.id()));
                case DONE -> new QuestRow(QuestRow.DONE, e.id(), null);
            });
        }
        return rows;
    }

    private int questVisible() {
        return MenuBookLayout.list(height, QUEST_LIST_Y).h() / QUEST_ROW;
    }

    /** 依頼の行き先(満たした依頼は報告する人、ほかはまだの目標。場所が無ければ null)。 */
    @org.jetbrains.annotations.Nullable
    private static QuestSyncPayload.Goal questPlace(QuestSyncPayload.Quest q) {
        if (q.ready()) return ClientQuests.reportGoal(q);
        for (QuestSyncPayload.Goal goal : q.goals())
            if (!QuestText.done(goal) && (goal.x() != 0 || goal.z() != 0) && !ClientQuests.locked(goal.x(), goal.z())) return goal;
        return null;
    }

    /** 右の札の中身(ボタンと描く側で同じ寸法を使う)。 */
    private record QuestSlip(Rect at, List<FormattedCharSequence> desc, boolean cut) {}

    /** 背の低い画面: 札の見出しを減らして、文に行を回す。 */
    private boolean questTight() {
        return MenuBookLayout.slipMaxH(height) < 200;
    }

    private QuestSlip questSlip(QuestRow r) {
        int w = MenuBookLayout.slip(width, height, 1).w() - 24;
        Component desc = QuestText.desc(r.id());
        boolean tight = questTight();
        int rest = 9 + 21 + 9;
        if (r.data() instanceof QuestSyncPayload.Quest q) rest += (tight ? 3 : 17) + q.goals().size() * 14 + (q.ready() ? 13 : 0) + (tight ? 18 : 31) + 26;
        else if (r.data() instanceof QuestSyncPayload.Offer o) rest += 12 + (tight ? 18 : 31) + (o.locked() ? 0 : 26);
        int lines = com.mmmo.client.ui.UiText.split(font, desc, w).size(), fit = Math.max(1, (MenuBookLayout.slipMaxH(height) - rest) / 12), n = Math.min(lines, fit);
        return new QuestSlip(MenuBookLayout.slip(width, height, rest + n * 12), com.mmmo.client.ui.UiText.clamp(font, desc, w, n), lines > n);
    }

    private void initQuests() {
        int x = MenuBookLayout.LEFT, w = MenuBookLayout.COL_W;
        // 探す(依頼と頼んだ人の名前)・絞る・並べ替え(2026-11-25)
        questSearch = field(x, 51, w, Component.translatable("mmmo.menu.quest.search"));
        questSearch.setMaxLength(24);
        questSearch.setValue(questQuery);
        questSearch.setResponder(v -> {
            if (v.equals(questQuery)) return;
            questQuery = v;
            questTop = 0;
            rebuildWidgets();
        });
        if (questSearchFocus) setFocused(questSearch);
        questSearchFocus = false;
        button(BookButton.Look.LINE, small, x, 67, w / 2 - 2, 14, Component.translatable("mmmo.menu.quest.show." + questShow.name().toLowerCase(java.util.Locale.ROOT)), () -> {
            questShow = questShow.next();
            questTop = 0;
            rebuildWidgets();
        });
        button(BookButton.Look.LINE, small, x + w / 2 + 2, 67, w / 2 - 2, 14, Component.translatable("mmmo.menu.quest.sort." + questSort.name().toLowerCase(java.util.Locale.ROOT)), () -> {
            questSort = questSort.next();
            questTop = 0;
            rebuildWidgets();
        });
        List<QuestRow> rows = questRows();
        questTop = Mth.clamp(questTop, 0, Math.max(0, rows.size() - questVisible()));
        shownQuest = null;
        for (QuestRow r : rows) if (r.kind() != QuestRow.HEADING && (shownQuest == null || r.id().equals(questPick))) shownQuest = r;
        for (int i = questTop; i < rows.size() && i < questTop + questVisible(); i++) {
            QuestRow r = rows.get(i);
            if (r.kind() == QuestRow.HEADING) continue;
            button(BookButton.Look.ROW, font, x - 6, QUEST_LIST_Y + (i - questTop) * QUEST_ROW, w + 12, QUEST_ROW, QuestText.title(r.id()), () -> {
                questPick = r.id();
                abandonArmed = "";
                rebuildWidgets();
            }).on(r == shownQuest);
        }
        if (shownQuest == null) return;
        Rect s = questSlip(shownQuest).at();
        int bx = s.x() + 12, by = s.bottom() - 29, bw = s.w() - 24;
        String id = shownQuest.id();
        if (shownQuest.data() instanceof QuestSyncPayload.Quest q) {
            QuestSyncPayload.Goal place = questPlace(q);
            // 地図で見る: 地図の頁を開いて、そこへ寄せる
            button(BookButton.Look.FILL, font, bx, by, bw - 104, 19, Component.translatable("mmmo.menu.quest.on_map"), () -> {
                open(Tab.MAP);
                if (mapUsable()) flyTo(place.x(), place.z(), MapTexture.height(place.x(), place.z()), MAP_DETAIL_ZOOM);
            }).active = place != null && minecraft.level != null && minecraft.level.dimension().equals(ModDimensions.WORLD);
            // 追う(道しるべ・地図の線をこの依頼へ。依頼者の決定 2026-11-17)
            boolean tracked = id.equals(ClientQuests.tracked());
            button(BookButton.Look.LINE, font, bx + bw - 100, by, 48, 19, Component.translatable(tracked ? "mmmo.menu.quest.tracking" : "mmmo.menu.quest.track"), () -> {
                ClientQuests.track(id);
                rebuildWidgets();
            }).on(tracked);
            button(BookButton.Look.LINE, font, bx + bw - 48, by, 48, 19, Component.translatable(abandonArmed.equals(id) ? "mmmo.menu.quest.abandon_confirm" : "mmmo.menu.quest.abandon"), () -> {
                if (abandonArmed.equals(id)) {
                    abandonArmed = "";
                    PacketDistributor.sendToServer(new com.mmmo.quest.QuestActionPayload(com.mmmo.quest.QuestActionPayload.ABANDON, id));
                } else {
                    abandonArmed = id;
                }
                rebuildWidgets();
            });
        } else if (shownQuest.kind() == QuestRow.OFFER) {
            button(BookButton.Look.FILL, font, bx, by, bw, 19, Component.translatable("mmmo.menu.quest.accept"),
                    () -> PacketDistributor.sendToServer(new com.mmmo.quest.QuestActionPayload(com.mmmo.quest.QuestActionPayload.ACCEPT, id)));
        }
    }

    /** 状態の印: 進行中 = 朱の四角、受けられる = 朱の枠、まだ・終えた = 薄い枠。 */
    private static void questMark(GuiGraphics g, int kind, int x, int y) {
        g.fill(x, y, x + 5, y + 5, kind == QuestRow.ACTIVE || kind == QuestRow.OFFER ? Book.ACCENT : Book.DIM);
        if (kind != QuestRow.ACTIVE) Book.paper(g, x + 1, y + 1, 3, 3);
    }

    private void questsLeft(GuiGraphics g) {
        int x = MenuBookLayout.LEFT, w = MenuBookLayout.COL_W;
        title(g, Component.translatable("mmmo.menu.ribbon.quests"), w);
        g.fill(x, 62, x + w, 63, Book.INK);
        List<QuestRow> rows = questRows();
        if (rows.isEmpty()) {
            QuestSyncPayload qs = ClientQuests.get();
            boolean none = qs.quests().isEmpty() && qs.offers().isEmpty() && qs.done().isEmpty();
            para(g, font, Component.translatable(none ? "mmmo.menu.no_quest" : "mmmo.menu.quest.no_match"), x, QUEST_LIST_Y + 6, w, Book.DIM, 2, 13);
            return;
        }
        int end = Math.min(rows.size(), questTop + questVisible());
        for (int i = questTop; i < end; i++) {
            QuestRow r = rows.get(i);
            int y = QUEST_LIST_Y + (i - questTop) * QUEST_ROW;
            if (r.kind() == QuestRow.HEADING) {
                head(g, Component.translatable(r.id(), r.data()), x, y + 5, w);
                continue;
            }
            boolean old = r.kind() == QuestRow.LOCKED || r.kind() == QuestRow.DONE;
            if (shownQuest != null && r.id().equals(shownQuest.id())) g.fill(x - 6, y, x + w + 6, y + QUEST_ROW - 1, Book.SEL);
            questMark(g, r.kind(), x, y + 6);
            String note = "";
            if (r.data() instanceof QuestSyncPayload.Quest q) note = q.ready() ? Component.translatable("mmmo.menu.quest.ready").getString()
                    : q.id().equals(ClientQuests.tracked()) ? Component.translatable("mmmo.menu.quest.tracking").getString() : "";
            else if (r.data() instanceof QuestSyncPayload.Offer o) note = Component.translatable("mmmo.hud.level", o.level()).getString();
            int nw = small.width(note);
            g.drawString(small, note, x + w - nw, y + 5, r.kind() == QuestRow.ACTIVE ? Book.ACCENT : Book.SUB, false);
            g.drawString(font, com.mmmo.client.ui.UiText.fit(font, QuestText.title(r.id()).getString(), w - 12 - (nw > 0 ? nw + 5 : 0)), x + 12, y + 4, old ? Book.DIM : Book.INK, false);
            g.fill(x, y + QUEST_ROW - 1, x + w, y + QUEST_ROW, Book.RULE);
        }
        // 一覧の位置(右の細い棒。ホイールで送る)
        if (rows.size() > questVisible()) {
            int top = QUEST_LIST_Y, h = questVisible() * QUEST_ROW, len = Math.max(10, h * questVisible() / rows.size());
            int by = top + (h - len) * questTop / Math.max(1, rows.size() - questVisible());
            g.fill(x + w + 8, top, x + w + 10, top + h, Book.BAR_BACK);
            g.fill(x + w + 8, by, x + w + 10, by + len, Book.BAR);
        }
    }

    private void questsRight(GuiGraphics g, int mouseX, int mouseY) {
        QuestRow r = shownQuest;
        if (r == null) return;
        QuestSlip slip = questSlip(r);
        Rect s = slip.at();
        Book.slip(g, s);
        int x = s.x() + 12, w = s.w() - 24, y = s.y() + 9;
        Font tf = titleFont.width(QuestText.title(r.id())) <= w ? titleFont : headFont;
        g.drawString(tf, com.mmmo.client.ui.UiText.fit(tf, QuestText.title(r.id()).getString(), w), x, y + (tf == headFont ? 3 : 0), Book.INK, false);
        y += 21;
        if (r.data() instanceof QuestSyncPayload.Offer o) {
            g.drawString(small, com.mmmo.client.ui.UiText.fit(small, Component.translatable(o.locked() ? "mmmo.menu.quest.locked_info" : "mmmo.menu.quest.offer_info", o.level(),
                    Component.translatable(com.mmmo.npc.NpcDef.nameKey(o.npc()))).getString(), w), x, y, Book.SUB, false);
            y += 12;
        }
        if (slip.cut() && in(mouseX, mouseY, x, y, w, slip.desc().size() * 12)) tip = com.mmmo.client.ui.UiText.split(font, QuestText.desc(r.id()), 220);
        for (FormattedCharSequence line : slip.desc()) {
            g.drawString(font, line, x, y, Book.INK, false);
            y += 12;
        }
        if (r.data() instanceof QuestSyncPayload.Quest q) {
            if (!questTight()) head(g, Component.translatable("mmmo.menu.quest.todo"), x, y + 4, w);
            y += questTight() ? 3 : 17;
            for (QuestSyncPayload.Goal goal : q.goals()) {
                boolean done = QuestText.done(goal);
                questMark(g, done ? QuestRow.DONE : QuestRow.ACTIVE, x, y + 4);
                String text = QuestText.goal(goal).getString();
                g.drawString(font, com.mmmo.client.ui.UiText.fit(font, text, w - 11), x + 11, y + 2, done ? Book.DIM : Book.INK, false);
                y += 14;
            }
            if (q.ready()) {
                g.drawString(font, com.mmmo.client.ui.UiText.fit(font, QuestText.report(q).getString(), w), x, y + 1, Book.ACCENT, false);
                y += 13;
            }
            reward(g, q.reward().exp(), q.reward().vel(), x, y, w);
        } else if (r.data() instanceof QuestSyncPayload.Offer o) {
            reward(g, o.exp(), o.vel(), x, y, w);
        }
    }

    private void reward(GuiGraphics g, long exp, long vel, int x, int y, int w) {
        Component title = Component.translatable("mmmo.menu.quest.reward");
        head(g, title, x, y + 4, w);
        if (questTight()) {
            x += headFont.width(title) + 8;
            w -= headFont.width(title) + 8;
            y -= 14;
        }
        g.drawString(font, com.mmmo.client.ui.UiText.fit(font, Component.translatable("mmmo.menu.quest.reward_line", String.format("%,d", exp), String.format("%,d", vel)).getString(), w), x, y + 19, Book.INK, false);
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
        return MenuBookLayout.map(width, height);
    }

    private static boolean over(Rect r, double x, double y) {
        return x >= Math.max(r.x(), MenuBookLayout.SHEET_RIGHT) && x < r.right() && y >= r.y() && y < r.bottom();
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
        return Math.min(m.w(), m.h()) * zoom / (WorldMap.HALF * 2.0);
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

    /** 地図の頁の左: 切替の上端と 1 行の高さ。 */
    private static final int MAP_CHECK_Y = 80, MAP_CHECK = 16;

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
        int x = MenuBookLayout.LEFT, w = MenuBookLayout.COL_W, y = MAP_CHECK_Y;
        check(y, "mmmo.map.filter.facility", mapFacility, () -> mapFacility = !mapFacility);
        check(y += MAP_CHECK, "mmmo.map.filter.zones", mapZones, () -> mapZones = !mapZones);
        check(y += MAP_CHECK, "mmmo.map.filter.quests", mapQuests, () -> mapQuests = !mapQuests);
        check(y += MAP_CHECK, "mmmo.map.filter.party", mapParty, () -> mapParty = !mapParty);
        check(y += MAP_CHECK, "mmmo.map.minimap", com.mmmo.core.config.ClientConfig.MINIMAP.get(), com.mmmo.client.input.MinimapKey::toggle);
        // 地図の絵柄(立体 / 平面。重い時は平面: 依頼者 2026-12-14)
        check(y += MAP_CHECK, "mmmo.map.solid", !flatMap(), this::toggleMapStyle);
        y += MAP_CHECK + 6;
        button(BookButton.Look.FILL, font, x, y, w / 2 - 2, 19, Component.translatable("mmmo.map.self"), () -> {
            if (minecraft.player == null) return;
            flyTo(minecraft.player.getX(), minecraft.player.getZ(), minecraft.player.getY(), MAP_DETAIL_ZOOM);
        });
        button(BookButton.Look.LINE, font, x + w / 2 + 2, y, w / 2 - 2, 19, Component.translatable("mmmo.map.all"),
                () -> flyTo(com.mmmo.world.Continent.CX, com.mmmo.world.Continent.CZ, ObliqueMap.BASE, 1));
    }

    private void check(int y, String key, boolean on, Runnable flip) {
        button(BookButton.Look.CHECK, font, MenuBookLayout.LEFT, y, MenuBookLayout.COL_W, MAP_CHECK, Component.translatable(key), () -> {
            flip.run();
            rebuildWidgets();
        }).on(on);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        mouseX /= menuScale;
        mouseY /= menuScale;
        if (tab == Tab.QUESTS && scrollY != 0) {
            int n = questRows().size();
            int next = Mth.clamp(questTop + (scrollY > 0 ? -1 : 1), 0, Math.max(0, n - questVisible()));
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

    /** 地図の外(海の色。地図の海と続いて見える)。 */
    private static final int SEA = 0xFF204498;

    /** 地図(紙の右いっぱい)と印。 */
    private void mapArea(GuiGraphics g, int mouseX, int mouseY) {
        LocalPlayer p = minecraft.player;
        Rect m = mapRect();
        g.fill(0, 0, width, height, SEA);
        ResourceLocation tex = flatMap() ? MapTexture.get() : MapTexture.oblique();
        if (tex == null) {
            Component wait = Component.translatable("mmmo.menu.map_loading");
            Book.label(g, font, wait, m.centerX(), m.centerY() - 4, Book.INK, 10);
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
        // しおり・紙の縁・操作の説明の札の所にも出さない
        placed.add(new int[] {m.x(), 0, MenuBookLayout.SHEET_RIGHT + 20 + small.width(Component.translatable("mmmo.menu.esc_hint")), 19});
        placed.add(new int[] {m.x(), height - 17, m.right(), height});
        placed.add(new int[] {m.x(), m.y(), MenuBookLayout.SHEET_RIGHT + 2, m.bottom()});
        for (int k = 0; k < Group.values().length; k++) {
            Rect rb = MenuBookLayout.ribbon(k, width, Group.values()[k] == Group.MAP);
            placed.add(new int[] {rb.x() - 2, rb.y(), rb.right() + 2, rb.bottom() + 2});
        }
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
            if (mk.label() != null && placeLabel(placed, px, py + (s == 0 ? -4 : s + 3), small.width(mk.label()) + 6)) {
                Book.label(g, small, mk.label(), px, py + (s == 0 ? -4 : s + 3), mk.color() == 0xFFE05040 ? Book.ACCENT : Book.INK, 8);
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
        if (hover != null) tip = List.of(hover.tip().getVisualOrderText());
    }

    /** 地図の頁の左: 今居る地域(地図に乗せている間はその下の地域)と推奨レベル、座標・拡大・目印までの距離。 */
    private void mapLeft(GuiGraphics g, int mouseX, int mouseY) {
        int x = MenuBookLayout.LEFT, w = MenuBookLayout.COL_W;
        title(g, Component.translatable("mmmo.menu.ribbon.map"), w);
        LocalPlayer p = minecraft.player;
        if (p == null || !mapUsable()) {
            para(g, font, Component.translatable("mmmo.menu.no_map"), x, 54, w, Book.SUB, 2, 13);
            return;
        }
        Rect m = mapRect();
        boolean over = over(m, mouseX, mouseY);
        String region = (over ? com.mmmo.world.Continent.regionAt(wx(m, mouseX), wz(m, mouseX, mouseY)) : com.mmmo.world.Continent.regionAt(p.getX(), p.getZ())).id;
        g.drawString(number, Component.translatable("region.mmmo." + region), x, 50, Book.INK, false);
        for (com.mmmo.world.MapInfoPayload.Region r : com.mmmo.client.ClientMapInfo.get().regions())
            if (r.id().equals(region)) g.drawString(small, Component.translatable("mmmo.map.region_level", r.levelMin(), r.levelMax()), x, 66, Book.SUB, false);
        int y = MAP_CHECK_Y + MAP_CHECK * 6 + 32;
        g.drawString(small, Component.translatable("mmmo.map.here", Mth.floor(p.getX()), Mth.floor(p.getZ())), x, y, Book.SUB, false);
        Component zoom = Component.translatable("mmmo.map.zoom", (int) Math.round(mapZoom * 100));
        g.drawString(small, zoom, x + w - small.width(zoom), y, Book.SUB, false);
        y += 11;
        if (over) g.drawString(small, Component.translatable("mmmo.map.pointer", Mth.floor(wx(m, mouseX)), Mth.floor(wz(m, mouseX, mouseY))), x, y, Book.SUB, false);
        if (waypoint != null) {
            Component far = Component.translatable("mmmo.map.waypoint", (int) Math.round(Math.hypot(waypoint[0] - p.getX(), waypoint[1] - p.getZ())));
            g.drawString(small, far, x + w - small.width(far), y, Book.ACCENT, false);
        }
        if (com.mmmo.client.ClientTravel.here(p) != null) para(g, small, Component.translatable("mmmo.map.travel_hint"), x, y + 11, w, Book.ACCENT, 1, 10);
    }

    /** 地図の下の操作の説明。 */
    private void mapRight(GuiGraphics g) {
        if (mapUsable()) {
            String hint = com.mmmo.client.ui.UiText.fit(small, Component.translatable("mmmo.map.hint").getString(), width - MenuBookLayout.SHEET_RIGHT - 24);
            Book.label(g, small, Component.literal(hint), MenuBookLayout.SHEET_RIGHT + 12 + small.width(hint) / 2, height - 14, Book.SUB, 8);
        }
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
        g.fill(m.x(), m.y(), m.right(), m.bottom(), SEA);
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
