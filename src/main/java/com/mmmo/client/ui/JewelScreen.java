package com.mmmo.client.ui;

import com.mmmo.craft.forge.ForgeActionPayload;
import com.mmmo.craft.forge.ForgeGame;
import com.mmmo.craft.forge.ForgeResultPayload;
import com.mmmo.craft.forge.ForgeStartPayload;
import com.mmmo.craft.forge.Forging;
import com.mmmo.craft.forge.JewelGame;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * 細工のミニゲームの画面(2026-12-12)。遊びの中身は JewelGame(サーバーと同じ純関数)。ここは描画・入力・演出だけ。
 * 記録を送る・結果を受ける・やめる・おまかせの決まりは ForgeScreen と同じ。
 * <ul>
 *   <li>削り: A・D(←→)長押しで回す、ホイールで 1° ずつ、Space 長押しで上の研磨盤に当てて削る。F で磨きへ</li>
 *   <li>磨き: Space を押している間に艶が上がる。金の帯で離す</li>
 * </ul>
 */
public class JewelScreen extends MmmoScreen {

    public static final int W = 320, H = 214;
    private static final int LEFT_X = 10, AREA_Y = 50, LEFT_W = 76, AREA_H = 108, MAIN_X = 94, MAIN_W = 216;
    private static final int BUTTON_Y = 186, BUTTON_H = 18;
    private static final int RESULT_WAIT = 200, QUIT_CONFIRM = 60;
    /** 宝石の色(指輪 = 紅玉、腕輪 = 翠玉、首飾り = 青玉)。 */
    private static final int RUBY = 0xD02840, EMERALD = 0x20B060, SAPPHIRE = 0x3050D0;

    private final ForgeStartPayload start;
    private final JewelGame game;
    private final List<Integer> log = new ArrayList<>();
    private final ItemStack item;
    private final int gem;
    private boolean sent;
    private int waitTicks, quitWarn;
    private ForgeResultPayload result;
    private int resultAge;
    private final Random fx = new Random();
    private final List<float[]> dust = new ArrayList<>();   // x, y, vx, vy, life, 色
    private final List<Pop> pops = new ArrayList<>();
    private int lastCracks, judged = -1;
    private boolean spaceDown;
    private MmmoButton lastButton, finishButton, polishButton;

    private record Pop(int x, int[] y, Component text, int color, int[] life) {}

    private JewelScreen(ForgeStartPayload start) {
        super(Component.translatable("mmmo.jewel.title", start.item().getHoverName()), W, H);
        this.start = start;
        this.game = new JewelGame(start.setup());
        this.item = start.item();
        this.gem = game.facets == 6 ? EMERALD : game.facets == 10 ? SAPPHIRE : RUBY;
    }

    public static void open(ForgeStartPayload p) {
        Minecraft.getInstance().setScreen(new JewelScreen(p));
    }

    public static void result(ForgeResultPayload p) {
        if (Minecraft.getInstance().screen instanceof JewelScreen s && s.start.session() == p.session()) {
            s.result = p;
            s.resultAge = 0;
            s.rebuild();
            int g = p.grade();
            if (g >= 3) sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 0.6F);
            else if (g == 2) sound(SoundEvents.PLAYER_LEVELUP, 1.2F, 0.4F);
            else sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F, 0.5F);
        }
    }

    // ---- 部品

    @Override
    protected void init() {
        super.init();
        rebuild();
    }

    private void rebuild() {
        clearWidgets();
        finishButton = polishButton = null;
        int y = panel.y() + BUTTON_Y;
        if (result != null) {
            addRenderableWidget(new MmmoButton(panel.centerX() - 50, y, 100, BUTTON_H, Component.translatable("mmmo.forge.back"), () -> {
                PacketDistributor.sendToServer(new ForgeActionPayload(start.session(), ForgeActionPayload.BACK, List.of(), 0));
                super.onClose();
            }));
            return;
        }
        if (sent) return;
        int bx = panel.x() + 10;
        if (game.stage == JewelGame.CUT) {
            button(bx, y, 96, Component.translatable("mmmo.jewel.finish"), () -> in(JewelGame.IN_FINISH, 0));
            finishButton = lastButton;
        } else if (game.stage == JewelGame.POLISH) {
            polishButton = button(bx, y, 96, Component.translatable("mmmo.jewel.polish"), () -> {});
        }
        int right = panel.x() + W - 10;
        button(right - 50, y, 50, Component.translatable("mmmo.forge.quit_button"), this::askQuit);
        button(right - 50 - 4 - 74, y, 74, Component.translatable("mmmo.forge.auto"), this::auto);
    }

    private MmmoButton button(int x, int y, int w, Component text, Runnable r) {
        lastButton = addRenderableWidget(new MmmoButton(x, y, w, BUTTON_H, text, r));
        return lastButton;
    }

    // ---- 入力

    private void in(int type, int arg) {
        if (sent || game.stage == JewelGame.DONE) return;
        if (type == JewelGame.IN_LEFT && game.left || type == JewelGame.IN_LEFT_STOP && !game.left) return;
        if (type == JewelGame.IN_RIGHT && game.right || type == JewelGame.IN_RIGHT_STOP && !game.right) return;
        if (type == JewelGame.IN_GRIND && game.grinding || type == JewelGame.IN_GRIND_STOP && !game.grinding) return;
        if (type == JewelGame.IN_POLISH && game.polishTicks >= 0 || type == JewelGame.IN_POLISH_STOP && game.polishTicks < 0) return;
        int before = game.stage;
        log.add(ForgeGame.pack(game.time, type, arg));
        game.input(type, arg);
        if (type == JewelGame.IN_NUDGE) sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.8F, 0.15F);
        if (type == JewelGame.IN_FINISH) sound(SoundEvents.AMETHYST_BLOCK_HIT, 1.2F, 0.6F);
        afterChange();
        if (game.stage != before) rebuild();
        checkDone();
    }

    private void afterChange() {
        if (game.cracks != lastCracks) {
            lastCracks = game.cracks;
            sound(SoundEvents.GLASS_BREAK, 1.3F, 0.5F);
            pops.add(new Pop(stoneCx(), new int[] {stoneCy() - 10}, Component.translatable("mmmo.jewel.pop.crack"), 0xFF5040, new int[] {28}));
        }
        if (game.polishHit >= 0 && judged < 0) {
            judged = game.polishHit;
            String[] keys = {"mmmo.jewel.hit.dull", "mmmo.cook.hit.ok", "mmmo.cook.hit.good", "mmmo.cook.hit.just"};
            int[] colors = {0xC8BCA0, 0xC8BCA0, 0xF2E6CC, 0xF0C040};
            pops.add(new Pop(stoneCx(), new int[] {stoneCy() - 34}, Component.translatable(keys[judged]), colors[judged], new int[] {30}));
            if (judged == 3) sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.6F, 1.0F);
            else if (judged == 2) sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4F, 0.4F);
            else if (judged == 1) sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.2F, 0.4F);
            else sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, 0.5F);
        }
    }

    private void checkDone() {
        if (game.stage == JewelGame.DONE && !sent) {
            sent = true;
            PacketDistributor.sendToServer(new ForgeActionPayload(start.session(), ForgeActionPayload.FINISH, List.copyOf(log), game.time));
            rebuild();
        }
    }

    private void auto() {
        if (sent) return;
        sent = true;
        PacketDistributor.sendToServer(new ForgeActionPayload(start.session(), ForgeActionPayload.AUTO, List.of(), 0));
        rebuild();
    }

    private void askQuit() {
        if (quitWarn > 0) {
            if (!sent && result == null) PacketDistributor.sendToServer(new ForgeActionPayload(start.session(), ForgeActionPayload.QUIT, List.of(), 0));
            sent = true;
            super.onClose();
            return;
        }
        quitWarn = QUIT_CONFIRM;
    }

    @Override
    public void onClose() {
        if (result != null) {
            PacketDistributor.sendToServer(new ForgeActionPayload(start.session(), ForgeActionPayload.BACK, List.of(), 0));
            super.onClose();
        } else if (sent) {
            super.onClose();
        } else {
            askQuit();
        }
    }

    @Override
    public void removed() {
        if (!sent && result == null) PacketDistributor.sendToServer(new ForgeActionPayload(start.session(), ForgeActionPayload.QUIT, List.of(), 0));
        super.removed();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (game.stage == JewelGame.POLISH && polishButton != null && polishButton.isMouseOver(mx, my)) {
            in(JewelGame.IN_POLISH, 0);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (game.stage == JewelGame.POLISH && game.polishTicks >= 0 && !spaceDown) in(JewelGame.IN_POLISH_STOP, 0);
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (!sent && game.stage == JewelGame.CUT && sy != 0) {
            in(JewelGame.IN_NUDGE, sy > 0 ? 1 : 0);
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (!sent && result == null) {
            switch (key) {
                case GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_LEFT -> {
                    in(JewelGame.IN_LEFT, 0);
                    return true;
                }
                case GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_RIGHT -> {
                    in(JewelGame.IN_RIGHT, 0);
                    return true;
                }
                case GLFW.GLFW_KEY_Q -> {
                    in(JewelGame.IN_NUDGE, 0);
                    return true;
                }
                case GLFW.GLFW_KEY_E -> {
                    in(JewelGame.IN_NUDGE, 1);
                    return true;
                }
                case GLFW.GLFW_KEY_SPACE -> {
                    spaceDown = true;
                    in(game.stage == JewelGame.POLISH ? JewelGame.IN_POLISH : JewelGame.IN_GRIND, 0);
                    return true;
                }
                case GLFW.GLFW_KEY_F -> {
                    in(JewelGame.IN_FINISH, 0);
                    return true;
                }
                default -> {}
            }
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        switch (key) {
            case GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_LEFT -> in(JewelGame.IN_LEFT_STOP, 0);
            case GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_RIGHT -> in(JewelGame.IN_RIGHT_STOP, 0);
            case GLFW.GLFW_KEY_SPACE -> {
                spaceDown = false;
                in(game.stage == JewelGame.POLISH ? JewelGame.IN_POLISH_STOP : JewelGame.IN_GRIND_STOP, 0);
            }
            default -> {}
        }
        return super.keyReleased(key, scan, mods);
    }

    // ---- 時間

    @Override
    public void tick() {
        super.tick();
        if (quitWarn > 0) quitWarn--;
        if (result != null) resultAge++;
        if (!sent && game.stage != JewelGame.DONE) {
            int before = game.stage;
            game.tick();
            if (game.stage == JewelGame.CUT && game.grinding) {
                int cx = stoneCx(), top = stoneCy() - (int) Math.round(game.extent());
                for (int k = 0; k < 3; k++) {
                    float a = (float) (Math.PI + fx.nextFloat() * Math.PI);
                    dust.add(new float[] {cx + fx.nextInt(16) - 8, top, (float) Math.cos(a) * (1 + fx.nextFloat() * 2), -0.5F - fx.nextFloat(), 10, fx.nextInt(3) == 0 ? 0xFFF0C0 : gem});
                }
                if (game.time % 3 == 0) sound(SoundEvents.GRINDSTONE_USE, 1.4F + fx.nextFloat() * 0.3F, 0.18F);
            }
            if (game.stage == JewelGame.POLISH && game.polishTicks >= 0 && game.time % 3 == 0) sound(SoundEvents.WOOL_PLACE, 1.5F, 0.25F);
            afterChange();
            if (game.stage != before) rebuild();
            checkDone();
        } else if (sent && result == null) {
            waitTicks++;
        }
        for (float[] d : dust) {
            d[0] += d[2];
            d[1] += d[3];
            d[3] += 0.25F;
            d[4]--;
        }
        dust.removeIf(d -> d[4] <= 0);
        pops.removeIf(pp -> --pp.life()[0] <= 0);
        for (Pop pp : pops) pp.y()[0]--;
    }

    // ---- 描画

    private int stoneCx() {
        return panel.x() + MAIN_X + MAIN_W / 2;
    }

    private int stoneCy() {
        return panel.y() + AREA_Y + 60;
    }

    /** 石の中の度 → 画面の角度(ラジアン)。 */
    private double screenRad(double stoneDeg, float pt) {
        double a = game.angle + (game.left != game.right && game.stage == JewelGame.CUT ? (game.left ? -JewelGame.ROT : JewelGame.ROT) * pt : 0);
        return Math.toRadians(stoneDeg + a);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float pt) {
        int px = panel.x(), py = panel.y();
        if (!item.isEmpty()) g.renderItem(item, px + 8, py + 2);
        drawStages(g, py);
        drawHint(g, px, py);
        int sx = px + 8, sy = py + AREA_Y;
        UiDraw.inset(g, new com.mmmo.ui.UiLayout.Rect(sx, sy, MinigameArt.SCENE_W + 4, AREA_H));
        MinigameArt.blit(g, MinigameArt.JEWEL_SCENE, sx + 2, sy + 2, MinigameArt.SCENE_W, MinigameArt.SCENE_H);
        drawLeft(g, px + LEFT_X, py + AREA_Y);
        drawStone(g, pt);
        if (game.stage == JewelGame.CUT) drawWheel(g, pt);
        else drawPolish(g, px, py, pt);
        for (float[] d : dust) g.fill((int) d[0], (int) d[1], (int) d[0] + 1, (int) d[1] + 1, Math.min(255, (int) d[4] * 30) << 24 | (int) d[5]);
        for (Pop pp : pops) g.drawString(font, pp.text(), pp.x() - font.width(pp.text()) / 2, pp.y()[0], (Math.min(255, pp.life()[0] * 24) << 24) | pp.color(), true);
        if (result != null) drawResult(g, px, py);
        else if (sent) drawWaiting(g, px, py);
        if (quitWarn > 0) UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.quit_warn"), panel.centerX(), py + BUTTON_Y - 10, 0xFFB0300C);
    }

    private void drawStages(GuiGraphics g, int py) {
        String[] keys = {"mmmo.jewel.stage.cut", "mmmo.jewel.stage.polish"};
        int w = 74, gap = 6, total = 2 * w + gap, x = panel.centerX() - total / 2, y = py + 22;
        for (int k = 0; k < 2; k++) {
            boolean now = game.stage == k, past = game.stage > k;
            g.fill(x, y, x + w, y + 12, now ? 0xFF8A2E14 : past ? 0xFF6E5A3A : 0xFFB8A27A);
            g.fill(x + 1, y + 1, x + w - 1, y + 11, now ? 0xFFB04A20 : past ? 0xFF8C7650 : 0xFFD8C49C);
            Component label = Component.literal((k + 1) + " ").append(Component.translatable(keys[k]));
            UiDraw.textCentered(g, font, label, x + w / 2, y + 2, now || past ? 0xFFF2E6CC : UiTheme.TEXT_DIM);
            x += w + gap;
        }
    }

    private record Hint(Component text, boolean now, boolean warn, MmmoButton button) {}

    /** 一番上へ向けるとよい面(残りが一番多い面)と、その残り・ずれ(度)。 */
    private double[] bestFacet() {
        double rf = JewelGame.TARGET_R * Math.cos(Math.PI / game.facets);
        int best = -1;
        double bestLeft = game.band() * 0.5, delta = 0;
        for (int k = 0; k < game.facets; k++) {
            double left = game.extentAt(game.facetDeg(k)) - rf;
            if (left > bestLeft) {
                double d = ((game.facetDeg(k) - game.upDeg()) % 360 + 540) % 360 - 180;
                if (best < 0 || Math.abs(d) < Math.abs(delta)) {
                    best = k;
                    delta = d;
                    bestLeft = Math.max(bestLeft, game.band() * 0.5);
                }
            }
        }
        return new double[] {best, delta};
    }

    /** 今の向きのずれ(上に一番近い面との度)と、その面の残り。 */
    private double[] upFacet() {
        double rf = JewelGame.TARGET_R * Math.cos(Math.PI / game.facets);
        double bestD = 999, left = 0;
        for (int k = 0; k < game.facets; k++) {
            double d = ((game.facetDeg(k) - game.upDeg()) % 360 + 540) % 360 - 180;
            if (Math.abs(d) < Math.abs(bestD)) {
                bestD = d;
                left = game.extentAt(game.facetDeg(k)) - rf;
            }
        }
        return new double[] {bestD, left};
    }

    private Hint hint() {
        if (game.stage == JewelGame.POLISH) return new Hint(Component.translatable(game.polishTicks >= 0 ? "mmmo.jewel.hint.polishing" : "mmmo.jewel.hint.polish"), false, false, polishButton);
        if (game.heat > JewelGame.HEAT_CRACK * 0.75) return new Hint(Component.translatable("mmmo.jewel.hint.hot"), false, true, null);
        double[] up = upFacet();
        if (game.grinding) {
            if (up[1] <= game.band() * 0.5) return new Hint(Component.translatable("mmmo.jewel.hint.stop"), true, false, null);
            return new Hint(Component.translatable("mmmo.jewel.hint.grinding"), false, false, null);
        }
        if (bestFacet()[0] < 0) return new Hint(Component.translatable("mmmo.jewel.hint.finish"), true, false, finishButton);
        if (Math.abs(up[0]) <= 1.0 && up[1] > game.band() * 0.5) return new Hint(Component.translatable("mmmo.jewel.hint.grind"), true, false, null);
        return new Hint(Component.translatable("mmmo.jewel.hint.turn"), false, false, null);
    }

    private void drawHint(GuiGraphics g, int px, int py) {
        if (sent || result != null) return;
        Hint h = hint();
        boolean blink = (game.time / 5) % 2 == 0;
        int bg = h.now() ? (blink ? 0xFF2E7A1E : 0xFF3E9A2E) : h.warn() ? (blink ? 0xFF9A2A14 : 0xFFB83A1E) : 0xFF5A3A20;
        g.fill(px + 8, py + 35, px + W - 8, py + 47, bg);
        String text = (h.now() || h.warn() ? "▶ " : "") + h.text().getString();
        UiDraw.textCentered(g, font, Component.literal(UiText.fit(font, text, W - 24)), panel.centerX(), py + 37, 0xFFFFF6DC);
        MmmoButton b = h.button();
        if (b != null && b.visible && blink) {
            int c = h.warn() ? 0xFFFF6040 : 0xFFF0C040;
            g.fill(b.getX() - 2, b.getY() - 2, b.getX() + b.getWidth() + 2, b.getY() - 1, c);
            g.fill(b.getX() - 2, b.getY() + b.getHeight() + 1, b.getX() + b.getWidth() + 2, b.getY() + b.getHeight() + 2, c);
            g.fill(b.getX() - 2, b.getY() - 2, b.getX() - 1, b.getY() + b.getHeight() + 2, c);
            g.fill(b.getX() + b.getWidth() + 1, b.getY() - 2, b.getX() + b.getWidth() + 2, b.getY() + b.getHeight() + 2, c);
        }
    }

    /** 左の列: 石の熱・揃った面の数・鍵。 */
    private void drawLeft(GuiGraphics g, int x, int y) {
        UiDraw.inset(g, new com.mmmo.ui.UiLayout.Rect(x, y, LEFT_W, AREA_H));
        int gx = x + 8, gy = y + 18, gh = 60, gw = 8;
        UiDraw.text(g, font, Component.translatable("mmmo.jewel.heat"), x + 6, y + 5, UiTheme.TEXT);
        g.fill(gx - 1, gy - 1, gx + gw + 1, gy + gh + 1, 0xFF2A1A0C);
        for (int k = 0; k < gh; k++) {
            double t = 1 - (double) k / (gh - 1);
            g.fill(gx, gy + k, gx + gw, gy + k + 1, 0xFF000000 | lerp(0x3A6AA8, 0xE83A1E, t));
        }
        int crack = gy;
        g.fill(gx - 3, crack, gx + gw + 3, crack + 1, 0xFFE03020);
        int warn = gy + (int) Math.round(gh * 0.25);
        g.fill(gx + gw + 1, warn, gx + gw + 3, gy + gh, 0xFF40A040);
        int my = gy + (int) Math.round((gh - 1) * (1 - Mth.clamp(game.heat / JewelGame.HEAT_CRACK, 0, 1)));
        g.fill(gx + gw + 4, my - 1, gx + gw + 9, my + 2, 0xFF1A1008);
        double rf = JewelGame.TARGET_R * Math.cos(Math.PI / game.facets);
        int doneFacets = 0;
        for (int k = 0; k < game.facets; k++) if (game.extentAt(game.facetDeg(k)) - rf <= game.band() * 0.5) doneFacets++;
        UiDraw.text(g, font, Component.translatable("mmmo.jewel.facets", doneFacets, game.facets), x + 22, y + 22, UiTheme.TEXT);
        if (game.cracks > 0) UiDraw.text(g, font, Component.translatable("mmmo.jewel.cracks", game.cracks), x + 22, y + 34, 0xFFB0300C);
        UiDraw.text(g, font, Component.literal("A D / ←→"), x + 22, y + 52, UiTheme.TEXT_DIM);
        UiDraw.text(g, font, Component.translatable("mmmo.jewel.key.fine"), x + 22, y + 62, UiTheme.TEXT_DIM);
        UiDraw.text(g, font, Component.translatable("mmmo.jewel.key.grind"), x + 6, y + 88, UiTheme.TEXT_DIM);
    }

    /** 石: 3° ごとの楔を面の向きで明暗(平らな面は同じ明るさ)。狙いの金の線・欠け・ひび・熱の光。 */
    private void drawStone(GuiGraphics g, float pt) {
        int cx = stoneCx(), cy = stoneCy();
        int n = JewelGame.SAMPLES;
        double[] xs = new double[n], ys = new double[n];
        for (int i = 0; i < n; i++) {
            double a = screenRad(i * JewelGame.STEP_DEG, pt);
            xs[i] = cx + Math.cos(a) * game.r[i];
            ys[i] = cy + Math.sin(a) * game.r[i];
        }
        g.fill(cx - 46, cy + 40, cx + 46, cy + 44, 0x40000000);   // 影
        // 縁の斜面(外の 45%)は面の向きで明暗(平らに削った所は同じ明るさの 1 枚の面に見える)、真ん中のテーブル面は一色
        double lx = -0.55, ly = -0.83;   // 光は左上
        double table = 0.55;
        int tableColor = 0xFF000000 | scaleColor(gem, 1.08);
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double ex = xs[j] - xs[i], ey = ys[j] - ys[i], len = Math.hypot(ex, ey);
            double nx = ey / Math.max(1e-6, len), ny = -ex / Math.max(1e-6, len);
            double lit = Mth.clamp(0.62 + 0.55 * (nx * lx + ny * ly), 0.3, 1.3);
            double ix = cx + (xs[i] - cx) * table, iy = cy + (ys[i] - cy) * table, jx = cx + (xs[j] - cx) * table, jy = cy + (ys[j] - cy) * table;
            int col = 0xFF000000 | scaleColor(gem, lit);
            triangle(g, ix, iy, xs[i], ys[i], xs[j], ys[j], col);
            triangle(g, ix, iy, xs[j], ys[j], jx, jy, col);
            triangle(g, cx, cy, ix, iy, jx, jy, tableColor);
        }
        for (int i = 0; i < n; i++) {   // 縁の線(光の当たる側は明るく)
            int j = (i + 1) % n;
            double ex = xs[j] - xs[i], ey = ys[j] - ys[i], len = Math.hypot(ex, ey);
            double ny = -ex / Math.max(1e-6, len), nx = ey / Math.max(1e-6, len);
            boolean litEdge = nx * lx + ny * ly > 0.2;
            line(g, (int) Math.round(xs[i]), (int) Math.round(ys[i]), (int) Math.round(xs[j]), (int) Math.round(ys[j]), litEdge ? 0xC0FFFFFF : 0xFF1A0A10);
        }
        // 中の輝き(テーブル面)と熱の光
        MinigameArt.glow(g, cx - 6, cy - 8, 20, 16, 0xFFFFFF, game.stage == JewelGame.POLISH ? (float) (0.25 + 0.5 * game.polish / 100) : 0.18F);
        MinigameArt.glow(g, cx, cy, 44, 44, 0xFF4020, (float) Math.min(0.7, game.heat / JewelGame.HEAT_CRACK * 0.7));
        // 狙いの線(金の点線)と欠け(赤)
        int seg = 180;
        for (int k = 0; k < seg; k++) {
            double deg = 360.0 * k / seg;
            double tr = game.targetR(deg);
            double a = screenRad(deg, pt);
            int x = (int) Math.round(cx + Math.cos(a) * tr), y = (int) Math.round(cy + Math.sin(a) * tr);
            int si = (int) Math.round(deg / JewelGame.STEP_DEG) % n;
            boolean chip = game.r[si] < game.targetR(si * JewelGame.STEP_DEG) - 2 * game.band();
            if (chip) g.fill(x - 1, y - 1, x + 1, y + 1, 0xFFFF3020);
            else if (k % 3 != 2) g.fill(x, y, x + 1, y + 1, 0xFFFFD050);
        }
        // 面の向きの刻み(外の輪)。上に一番近い面は大きく
        if (game.stage == JewelGame.CUT) {
            double[] up = upFacet();
            for (int k = 0; k < game.facets; k++) {
                double a = screenRad(game.facetDeg(k), pt);
                double rf = JewelGame.TARGET_R * Math.cos(Math.PI / game.facets);
                boolean done = game.extentAt(game.facetDeg(k)) - rf <= game.band() * 0.5;
                int x = (int) Math.round(cx + Math.cos(a) * 49), y = (int) Math.round(cy + Math.sin(a) * 49);
                g.fill(x - 1, y - 1, x + 2, y + 2, done ? 0xFF60E060 : 0xFFFFD050);
            }
            if (Math.abs(up[0]) <= 1.0) MinigameArt.glow(g, cx, cy - 49, 8, 4, 0x60FF60, 0.8F);
        }
        // ひび
        for (int c = 0; c < Math.min(game.cracks, game.crackDeg.length); c++) {
            double a = screenRad(game.crackDeg[c], pt);
            double x0 = cx + Math.cos(a) * 6, y0 = cy + Math.sin(a) * 6;
            for (int s = 0; s < 5; s++) {
                double a2 = a + (s % 2 == 0 ? 0.25 : -0.25);
                double x1 = x0 + Math.cos(a2) * 6, y1 = y0 + Math.sin(a2) * 6;
                line(g, (int) x0, (int) y0, (int) x1, (int) y1, 0xE0FFFFFF);
                x0 = x1;
                y0 = y1;
            }
        }
    }

    /** 研磨盤(石の一番上に当たる)。削っている間は回る。 */
    private void drawWheel(GuiGraphics g, float pt) {
        int cx = stoneCx(), top = stoneCy() - (int) Math.round(game.extent());
        int frame = game.grinding ? (game.time % 3) : 0;
        int y = top - 12 - (game.grinding ? 0 : 3);
        MinigameArt.blit(g, MinigameArt.GRIND_WHEEL, cx - 32, y, 64, 12, frame * 64, 0, 64, 12, 192, 12);
        if (game.grinding) MinigameArt.glow(g, cx, top, 18, 5, 0xFFE0A0, 0.6F);
        g.drawString(font, "▼", cx - 3, y - 9, 0xFFF0C040, true);
    }

    /** 磨き: 布が石をこする。右に艶の物差し(金の帯で離す)。 */
    private void drawPolish(GuiGraphics g, int px, int py, float pt) {
        int cx = stoneCx(), cy = stoneCy();
        if (game.polishTicks >= 0 && game.stage == JewelGame.POLISH) {
            int off = (int) Math.round(Math.sin((game.time + pt) * 0.8) * 12);
            MinigameArt.blit(g, MinigameArt.CLOTH, cx - 11 + off, cy - 20, 22, 12);
        }
        int gx = px + MAIN_X + MAIN_W - 24, gy = py + AREA_Y + 10, gh = 84, gw = 10;
        g.fill(gx - 1, gy - 1, gx + gw + 1, gy + gh + 1, 0xFF140C08);
        g.fill(gx, gy, gx + gw, gy + gh, 0xFF3A3040);
        double[] w = JewelGame.POLISH_W;
        int[] zc = {0xFFF0C040, 0xFFC8BCA0, 0xFF7A7060};
        for (int z = 2; z >= 0; z--) {
            int top = gy + (int) Math.round(gh * (1 - (JewelGame.POLISH_IDEAL + w[z]) / JewelGame.POLISH_MAX));
            int bot = gy + (int) Math.round(gh * (1 - (JewelGame.POLISH_IDEAL - w[z]) / JewelGame.POLISH_MAX));
            g.fill(gx, top, gx + gw, bot, zc[z]);
        }
        int fill = gy + (int) Math.round(gh * (1 - Mth.clamp(game.polish / JewelGame.POLISH_MAX, 0, 1)));
        g.fill(gx + 3, fill, gx + gw - 3, gy + gh, 0xFFFFFFFF);
        g.fill(gx - 3, fill, gx + gw + 3, fill + 1, 0xFFFFFFFF);
        g.drawString(font, Component.translatable("mmmo.jewel.shine"), gx - 4 - font.width(Component.translatable("mmmo.jewel.shine")), gy, 0xFFF2E6CC, true);
        if (game.polish > 40) {   // きらめき
            for (int k = 0; k < 3; k++) {
                double a = (game.time + pt) * 0.05 + k * 2.1;
                int x = cx + (int) Math.round(Math.cos(a) * 18), y = cy + (int) Math.round(Math.sin(a * 1.3) * 14);
                MinigameArt.glow(g, x, y, 4, 4, 0xFFFFFF, (float) (game.polish / 100));
            }
        }
    }

    // ---- 結果

    private void drawWaiting(GuiGraphics g, int px, int py) {
        Component t = Component.translatable(waitTicks > RESULT_WAIT ? "mmmo.forge.lost" : "mmmo.forge.judging");
        g.fill(px + 60, py + 92, px + W - 60, py + 116, 0xD0201810);
        UiDraw.textCentered(g, font, t, panel.centerX(), py + 100, 0xFFF2E6CC);
    }

    private void drawResult(GuiGraphics g, int px, int py) {
        g.fill(px + 8, py + 20, px + W - 8, py + BUTTON_Y - 4, 0xE8201810);
        int grade = result.grade();
        if (grade < 0) {
            UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.failed"), panel.centerX(), py + 90, 0xFFF2E6CC);
            return;
        }
        int[] colors = {0xFFB8B0A0, 0xFFF2E6CC, 0xFF7ED8F0, 0xFFF0C040};
        float pop = Math.min(1F, resultAge / 6F);
        float scale = 1F + 3F * (1F - (1F - pop) * (1F - pop)) + (grade == 3 ? 0.15F * Mth.sin(resultAge * 0.25F) : 0F);
        Component gl = Component.translatable(Forging.gradeKey(grade));
        g.pose().pushPose();
        g.pose().translate(panel.centerX(), py + 58, 0);
        g.pose().scale(scale, scale, 1F);
        g.drawString(font, gl, -font.width(gl) / 2, -4, colors[grade], true);
        g.pose().popPose();
        UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.result.score", result.score()), panel.centerX(), py + 84, 0xFFF2E6CC);
        List<Component> parts = new ArrayList<>();
        if (game.stage == JewelGame.DONE) {
            parts.add(Component.translatable("mmmo.jewel.part.cut", Math.round(game.cutScore() * 100)));
            parts.add(Component.translatable("mmmo.jewel.part.polish", Math.round(game.polishScore() * 100)));
            if (game.flaws() > 0) parts.add(Component.translatable("mmmo.jewel.result.flaws", game.cracks, game.chips()));
        }
        int y = py + 100;
        for (Component c : parts) {
            UiDraw.textCentered(g, font, c, panel.centerX(), y, 0xFFC8BCA0);
            y += 10;
        }
        if (!result.item().isEmpty()) {
            Component name = result.item().getHoverName();
            int w = 18 + font.width(name), x = panel.centerX() - w / 2;
            g.renderItem(result.item(), x, y + 4);
            g.drawString(font, name, x + 18, y + 8, 0xFFF2E6CC, true);
        }
    }

    // ---- 小物

    /** 三角を塗る(行ごとに横線)。 */
    private static void triangle(GuiGraphics g, double x0, double y0, double x1, double y1, double x2, double y2, int color) {
        int minY = (int) Math.floor(Math.min(y0, Math.min(y1, y2))), maxY = (int) Math.ceil(Math.max(y0, Math.max(y1, y2)));
        for (int y = minY; y <= maxY; y++) {
            double yc = y + 0.5, lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
            double[][] e = {{x0, y0, x1, y1}, {x1, y1, x2, y2}, {x2, y2, x0, y0}};
            for (double[] s : e) {
                if ((yc >= s[1] && yc < s[3]) || (yc >= s[3] && yc < s[1])) {
                    double x = s[0] + (yc - s[1]) * (s[2] - s[0]) / (s[3] - s[1]);
                    lo = Math.min(lo, x);
                    hi = Math.max(hi, x);
                }
            }
            if (hi >= lo) g.fill((int) Math.floor(lo), y, (int) Math.ceil(hi) + 1, y + 1, color);
        }
    }

    private static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        int n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int k = 0; k <= n; k++) {
            int x = x0 + (n == 0 ? 0 : (x1 - x0) * k / n), y = y0 + (n == 0 ? 0 : (y1 - y0) * k / n);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    private static int scaleColor(int rgb, double k) {
        int r = (int) Math.min(255, Math.round((rgb >> 16 & 0xFF) * k));
        int g = (int) Math.min(255, Math.round((rgb >> 8 & 0xFF) * k));
        int b = (int) Math.min(255, Math.round((rgb & 0xFF) * k));
        return r << 16 | g << 8 | b;
    }

    private static int lerp(int a, int b, double t) {
        t = Mth.clamp(t, 0, 1);
        int r = (int) Math.round(Mth.lerp(t, a >> 16 & 0xFF, b >> 16 & 0xFF));
        int gr = (int) Math.round(Mth.lerp(t, a >> 8 & 0xFF, b >> 8 & 0xFF));
        int bl = (int) Math.round(Mth.lerp(t, a & 0xFF, b & 0xFF));
        return r << 16 | gr << 8 | bl;
    }

    private static void sound(SoundEvent s, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }
}
