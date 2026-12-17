package com.mmmo.client.ui;

import com.mmmo.craft.forge.AlchGame;
import com.mmmo.craft.forge.ForgeActionPayload;
import com.mmmo.craft.forge.ForgeGame;
import com.mmmo.craft.forge.ForgeResultPayload;
import com.mmmo.craft.forge.ForgeStartPayload;
import com.mmmo.craft.forge.Forging;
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
 * 調合のミニゲーム「層を積む」の画面(2026-12-13 作り直し。Diegesis の 3D に入れない時の 2D)。遊びの中身は AlchGame(サーバーと同じ純関数)。
 * 記録を送る・結果を受ける・やめる・おまかせの決まりは ForgeScreen と同じ。
 * <ul>
 *   <li>左: 液の決まり(重さの順と混ざった色)。真ん中: 見本の筒と自分の筒(見本の層の縁の線が自分の筒まで伸びる)</li>
 *   <li>小瓶(1・2・3 か小瓶の長押し)で注ぐ。小瓶に乗せる・押すと、注いだらどうなるか(上に乗る・混ざる)が筒の上に薄く出る</li>
 *   <li>仕上げ: 薬の光が一番明るい時に Space</li>
 * </ul>
 */
public class AlchScreen extends MmmoScreen {

    public static final int W = 320, H = 214;
    private static final int AREA_Y = 50, AREA_H = 108, MAIN_X = 94;
    private static final int BUTTON_Y = 186, BUTTON_H = 18;
    private static final int RESULT_WAIT = 200, QUIT_CONFIRM = 60;
    /** 筒: 幅・高さ(フラスコの量 100 = この高さ)。 */
    private static final int TUBE_W = 26, TUBE_H = 84;
    private static final int SAMPLE_X = MAIN_X + 10, MINE_X = MAIN_X + 58, TUBE_Y = AREA_Y + 14;

    private final ForgeStartPayload start;
    private final AlchGame game;
    private final List<Integer> log = new ArrayList<>();
    private final ItemStack item;
    private boolean sent;
    private int waitTicks, quitWarn;
    private ForgeResultPayload result;
    private int resultAge;
    private final Random fx = new Random();
    private final List<float[]> drops = new ArrayList<>();   // x, y, vx, vy, life, 色
    private final List<Pop> pops = new ArrayList<>();
    private int lastHitSeen = -100, hover = -1;
    private MmmoButton lastButton, bottleButton, fireButton, dumpButton;

    private record Pop(int x, int[] y, Component text, int color, int[] life) {}

    private AlchScreen(ForgeStartPayload start) {
        super(Component.translatable("mmmo.alch.title", start.item().getHoverName()), W, H);
        this.start = start;
        this.game = new AlchGame(start.setup());
        this.item = start.item();
    }

    public static void open(ForgeStartPayload p) {
        Minecraft.getInstance().setScreen(new AlchScreen(p));
    }

    public static void result(ForgeResultPayload p) {
        if (Minecraft.getInstance().screen instanceof AlchScreen s && s.start.session() == p.session()) {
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
        bottleButton = fireButton = dumpButton = null;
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
        if (game.stage == AlchGame.MIX) {
            bx = button(bx, y, 86, Component.translatable("mmmo.alch.bottle"), () -> in(AlchGame.IN_BOTTLE, 0));
            bottleButton = lastButton;
            button(bx, y, 60, Component.translatable("mmmo.alch.dump"), () -> in(AlchGame.IN_DUMP, 0));
            dumpButton = lastButton;
        } else if (game.stage == AlchGame.FIRE) {
            button(bx, y, 96, Component.translatable("mmmo.alch.fire"), () -> in(AlchGame.IN_FIRE, 0));
            fireButton = lastButton;
        }
        int right = panel.x() + W - 10;
        button(right - 50, y, 50, Component.translatable("mmmo.forge.quit_button"), this::askQuit);
        button(right - 50 - 4 - 74, y, 74, Component.translatable("mmmo.forge.auto"), this::auto);
    }

    private int button(int x, int y, int w, Component text, Runnable r) {
        lastButton = addRenderableWidget(new MmmoButton(x, y, w, BUTTON_H, text, r));
        return x + w + 4;
    }

    // ---- 入力

    private void in(int type, int arg) {
        if (sent || game.stage == AlchGame.DONE) return;
        if (type == AlchGame.IN_POUR && game.pour == arg || type == AlchGame.IN_POUR_STOP && game.pour < 0) return;   // 長押しの繰り返し
        int before = game.stage, layersBefore = game.layers;
        log.add(ForgeGame.pack(game.time, type, arg));
        game.input(type, arg);
        switch (type) {
            case AlchGame.IN_POUR -> {
                if (game.pour == arg) sound(SoundEvents.BOTTLE_EMPTY, 1.3F, 0.4F);
            }
            case AlchGame.IN_POUR_STOP -> justCheck();
            case AlchGame.IN_DUMP -> {
                if (layersBefore > 0) sound(SoundEvents.BUCKET_EMPTY, 1.0F, 0.5F);
            }
            case AlchGame.IN_BOTTLE -> sound(SoundEvents.BOTTLE_FILL, 1.0F, 0.6F);
            default -> {}
        }
        afterChange();
        if (game.stage != before) rebuild();
        checkDone();
    }

    /** 注ぎ終えた層が見本とぴったりなら Just。 */
    private void justCheck() {
        int k = game.layers - 1;
        if (k < 0 || k >= game.targetLayers) return;
        double d = Math.abs(AlchGame.thickness(game.amt[k]) - AlchGame.thickness(game.target[k]));
        if (game.layerOk(k) && d <= game.thickTol() * 0.35) {
            pops.add(new Pop(panel.x() + MINE_X + TUBE_W / 2, new int[] {levelY(game.total()) - 10}, Component.literal("Just"), 0xF0C040, new int[] {26}));
            sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, 0.8F);
        }
    }

    private void afterChange() {
        if (game.lastHitTime != lastHitSeen) {
            lastHitSeen = game.lastHitTime;
            int hh = Math.max(0, Math.min(3, game.lastHit));
            String[] keys = {"mmmo.cook.hit.miss", "mmmo.cook.hit.ok", "mmmo.cook.hit.good", "mmmo.cook.hit.just"};
            int[] colors = {0xE03020, 0xC8BCA0, 0xF2E6CC, 0xF0C040};
            pops.add(new Pop(panel.x() + MAIN_X + 108, new int[] {panel.y() + AREA_Y + 14}, Component.translatable(keys[hh]), colors[hh], new int[] {26}));
            if (hh == 3) sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F, 0.9F);
            else if (hh == 2) sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4F, 0.4F);
            else if (hh == 1) sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.2F, 0.4F);
            else sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, 0.5F);
        }
    }

    private void checkDone() {
        if (game.stage == AlchGame.DONE && !sent) {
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

    /** 押した所の小瓶(0〜2。無ければ -1)。 */
    private int bottleAt(double mx, double my) {
        for (int k = 0; k < 3; k++) {
            int[] b = bottlePos(k);
            if (mx >= b[0] - 2 && mx < b[0] + 22 && my >= b[1] - 2 && my < b[1] + 30) return k;
        }
        return -1;
    }

    private int held = -1;

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (sent || game.stage != AlchGame.MIX || button != 0) return false;
        int t = bottleAt(mx, my);
        if (t < 0) return false;
        held = t;
        in(AlchGame.IN_POUR, t);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == 0 && held >= 0) {
            in(AlchGame.IN_POUR_STOP, 0);
            held = -1;
        }
        return super.mouseReleased(mx, my, button);
    }

    private boolean spaceDown;

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (!sent && result == null) {
            switch (key) {
                case GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3 -> {
                    in(AlchGame.IN_POUR, key - GLFW.GLFW_KEY_1);
                    return true;
                }
                case GLFW.GLFW_KEY_SPACE -> {
                    if (game.stage == AlchGame.FIRE && !spaceDown) in(AlchGame.IN_FIRE, 0);
                    spaceDown = true;
                    return true;
                }
                case GLFW.GLFW_KEY_F -> {
                    in(AlchGame.IN_BOTTLE, 0);
                    return true;
                }
                default -> {}
            }
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_3 && game.pour == key - GLFW.GLFW_KEY_1) in(AlchGame.IN_POUR_STOP, 0);
        if (key == GLFW.GLFW_KEY_SPACE) spaceDown = false;
        return super.keyReleased(key, scan, mods);
    }

    // ---- 時間

    @Override
    public void tick() {
        super.tick();
        if (quitWarn > 0) quitWarn--;
        if (result != null) resultAge++;
        if (!sent && game.stage != AlchGame.DONE) {
            int before = game.stage;
            game.tick();
            if (game.stage == AlchGame.MIX && game.pour >= 0) {
                int[] b = bottlePos(game.pour);
                int tx = panel.x() + MINE_X + TUBE_W / 2;
                drops.add(new float[] {b[0] - 2, b[1] + 4, (tx - b[0]) / 10F + fx.nextFloat() * 0.4F, -1.2F, 14, AlchGame.pure(game.pour)});
                if (game.time % 4 == 0) sound(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 1.2F + fx.nextFloat() * 0.3F, 0.35F);
            }
            afterChange();
            if (game.stage != before) rebuild();
            checkDone();
        } else if (sent && result == null) {
            waitTicks++;
        }
        for (float[] d : drops) {
            d[0] += d[2];
            d[1] += d[3];
            d[3] += 0.3F;
            d[4]--;
        }
        drops.removeIf(d -> d[4] <= 0);
        pops.removeIf(pp -> --pp.life()[0] <= 0);
        for (Pop pp : pops) pp.y()[0]--;
    }

    // ---- 描画

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float pt) {
        int px = panel.x(), py = panel.y();
        hover = game.stage == AlchGame.MIX ? (held >= 0 ? held : game.pour >= 0 ? game.pour : bottleAt(mouseX, mouseY)) : -1;
        if (!item.isEmpty()) g.renderItem(item, px + 8, py + 2);
        drawStages(g, py);
        drawHint(g, px, py);
        int sx = px + 8, sy = py + AREA_Y;
        UiDraw.inset(g, new com.mmmo.ui.UiLayout.Rect(sx, sy, MinigameArt.SCENE_W + 4, AREA_H));
        MinigameArt.blit(g, MinigameArt.ALCH_SCENE, sx + 2, sy + 2, MinigameArt.SCENE_W, MinigameArt.SCENE_H);
        if (game.stage == AlchGame.MIX) {
            drawRules(g, px + 12, py + AREA_Y + 6);
            drawTubes(g, px, py);
            drawBottles(g, mouseX, mouseY);
        } else {
            drawFire(g, px, py, pt);
        }
        for (float[] d : drops) {
            int a = Math.min(255, (int) d[4] * 30);
            g.fill((int) d[0], (int) d[1], (int) d[0] + 2, (int) d[1] + 2, a << 24 | (int) d[5]);
        }
        for (Pop pp : pops) g.drawString(font, pp.text(), pp.x() - font.width(pp.text()) / 2, pp.y()[0], (Math.min(255, pp.life()[0] * 24) << 24) | pp.color(), true);
        if (result != null) drawResult(g, px, py);
        else if (sent) drawWaiting(g, px, py);
        if (quitWarn > 0) UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.quit_warn"), panel.centerX(), py + BUTTON_Y - 10, 0xFFB0300C);
    }

    private void drawStages(GuiGraphics g, int py) {
        String[] keys = {"mmmo.alch.stage.mix", "mmmo.alch.stage.fire"};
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

    private Hint hint() {
        if (game.stage == AlchGame.FIRE) return new Hint(Component.translatable("mmmo.alch.hint.fire"), false, false, fireButton);
        if (game.stuck()) return new Hint(Component.translatable("mmmo.alch.hint.stuck"), false, true, dumpButton);
        int k = game.openLayer();
        if (k >= game.targetLayers && game.layers == game.targetLayers) return new Hint(Component.translatable("mmmo.alch.hint.bottle"), true, false, bottleButton);
        if (game.pour >= 0) return new Hint(Component.translatable("mmmo.alch.hint.pouring"), false, false, null);
        if (hover >= 0) return new Hint(Component.translatable(game.wouldStack(hover) ? "mmmo.alch.preview.stack" : "mmmo.alch.preview.mix"), false, false, null);
        if (game.layers > k && AlchGame.colorDist(game.amt[k], game.target[k]) > AlchGame.COLOR_TOL) return new Hint(Component.translatable("mmmo.alch.hint.color"), false, false, null);
        return new Hint(Component.translatable(game.layers == 0 ? "mmmo.alch.hint.start" : "mmmo.alch.hint.next"), false, false, null);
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
            frame(g, b.getX() - 2, b.getY() - 2, b.getWidth() + 4, b.getHeight() + 4, c);
        }
    }

    /** 液の決まり: 軽い → 重い の順(黄・青・赤)と、混ざった色(赤 + 青 = 紫 など)。 */
    private void drawRules(GuiGraphics g, int x, int y) {
        g.fill(x - 2, y - 2, x + 74, y + 96, 0xC0201810);
        UiDraw.text(g, font, Component.translatable("mmmo.alch.rule.weight"), x, y, 0xFFF0C040);
        int[] order = {AlchGame.YELLOW, AlchGame.BLUE, AlchGame.RED};
        for (int k = 0; k < 3; k++) {
            int bx = x + 4 + k * 22;
            g.fill(bx, y + 12 + (2 - k) * 2, bx + 12, y + 24, 0xFF000000 | AlchGame.pure(order[k]));   // 重いほど低く大きく
            if (k < 2) g.drawString(font, "<", bx + 14, y + 14, 0xFFE0D4B8, false);
        }
        UiDraw.text(g, font, Component.translatable("mmmo.alch.rule.light"), x, y + 26, 0xFFC8BCA0);
        UiDraw.text(g, font, Component.translatable("mmmo.alch.rule.heavy"), x, y + 36, 0xFFC8BCA0);
        int[][] mixes = {{AlchGame.RED, AlchGame.BLUE}, {AlchGame.RED, AlchGame.YELLOW}, {AlchGame.BLUE, AlchGame.YELLOW}};
        for (int k = 0; k < 3; k++) {
            int ry = y + 52 + k * 14;
            double[] l = new double[AlchGame.COLORS];
            l[mixes[k][0]] = 1;
            l[mixes[k][1]] = 1;
            g.fill(x + 4, ry, x + 14, ry + 10, 0xFF000000 | AlchGame.pure(mixes[k][0]));
            g.drawString(font, "+", x + 17, ry + 1, 0xFFE0D4B8, false);
            g.fill(x + 25, ry, x + 35, ry + 10, 0xFF000000 | AlchGame.pure(mixes[k][1]));
            g.drawString(font, "=", x + 38, ry + 1, 0xFFE0D4B8, false);
            g.fill(x + 46, ry, x + 60, ry + 10, 0xFF000000 | AlchGame.rgb(l));
        }
    }

    private int levelY(double amount) {
        return panel.y() + TUBE_Y + TUBE_H - (int) Math.round(amount / AlchGame.CAPACITY * TUBE_H);
    }

    /** 見本の筒と自分の筒。見本の層の縁は点線で自分の筒まで伸び、次に作る層の縁は金の線。 */
    private void drawTubes(GuiGraphics g, int px, int py) {
        int sx = px + SAMPLE_X, mx = px + MINE_X, top = py + TUBE_Y, bottom = top + TUBE_H;
        UiDraw.textCentered(g, font, Component.translatable("mmmo.alch.sample"), sx + TUBE_W / 2, top - 11, 0xFFF0C040);
        UiDraw.textCentered(g, font, Component.translatable("mmmo.alch.mine"), mx + TUBE_W / 2, top - 11, 0xFFF2E6CC);
        tube(g, sx, top, bottom);
        tube(g, mx, top, bottom);
        layers(g, sx, game.target, game.targetLayers);
        layers(g, mx, game.amt, game.layers);
        // 見本の層の縁 → 自分の筒まで点線。次に作る層の縁は金
        int open = game.openLayer();
        for (int k = 0; k < game.targetLayers; k++) {
            int ly = levelY(game.lineFor(k));
            boolean next = k == open && !game.stuck();
            int c = next ? 0xFFF0C040 : 0x90E0D4B8;
            for (int x = sx + TUBE_W; x < mx + TUBE_W + (next ? 6 : 0); x += 3) g.fill(x, ly, x + 2, ly + 1, c);
            if (next) {
                g.fill(mx - 2, ly - 1, mx + TUBE_W + 2, ly + 1, 0xFFF0C040);
                g.drawString(font, "◀", mx + TUBE_W + 6, ly - 4, 0xFFF0C040, false);
            }
            if (k < game.layers && game.layerOk(k)) g.drawString(font, "✔", mx - 9, (levelY(k == 0 ? 0 : game.lineFor(k - 1)) + ly) / 2 - 4, 0xFF60E060, false);
        }
        // 注いだらどうなるかの下見(小瓶に乗せる・押している間): 混ざる = 一番上の層の色が変わる、上に乗る = 新しい層
        if (hover >= 0 && game.total() < AlchGame.CAPACITY - 0.5) {
            double[][] st = new double[AlchGame.MAX_LAYERS][AlchGame.COLORS];
            for (int k = 0; k < game.layers; k++) System.arraycopy(game.amt[k], 0, st[k], 0, AlchGame.COLORS);
            int[] n = {game.layers};
            double add = Math.min(10, AlchGame.CAPACITY - game.total());
            AlchGame.add(st, n, hover, add);
            int k = n[0] - 1;
            int y0 = levelY(game.total() - (n[0] == game.layers ? AlchGame.thickness(game.amt[k]) : 0)), y1 = levelY(game.total() + add);
            boolean blink = (game.time / 6) % 2 == 0;
            g.fill(mx + 2, y1, mx + TUBE_W - 2, y0, (blink ? 0xA0 : 0x60) << 24 | AlchGame.rgb(st[k]));
            frame(g, mx + 1, y1 - 1, TUBE_W - 2, y0 - y1 + 2, 0xFFFFFFFF);
        }
    }

    private void tube(GuiGraphics g, int x, int top, int bottom) {
        g.fill(x - 1, top - 2, x + TUBE_W + 1, bottom + 2, 0xFF5A6A70);
        g.fill(x, top, x + TUBE_W, bottom, 0xFF1E2830);
        g.fill(x + 2, top, x + 3, bottom, 0x40FFFFFF);
    }

    private void layers(GuiGraphics g, int x, double[][] st, int n) {
        double at = 0;
        for (int k = 0; k < n; k++) {
            double t = AlchGame.thickness(st[k]);
            int y0 = levelY(at), y1 = levelY(at + t);
            g.fill(x + 1, y1, x + TUBE_W - 1, y0, 0xFF000000 | AlchGame.rgb(st[k]));
            g.fill(x + 1, y1, x + TUBE_W - 1, y1 + 1, 0x60FFFFFF);
            at += t;
        }
    }

    private int[] bottlePos(int k) {
        return new int[] {panel.x() + MAIN_X + 150, panel.y() + AREA_Y + 8 + k * 32};
    }

    /** 小瓶 3 つと鍵の札。注いでいる時は筒へ傾ける。 */
    private void drawBottles(GuiGraphics g, int mx, int my) {
        for (int k = 0; k < 3; k++) {
            int[] b = bottlePos(k);
            boolean on = game.pour == k;
            int col = AlchGame.pure(k);
            if (on) {
                g.pose().pushPose();
                g.pose().translate(b[0] + 9, b[1] + 13, 0);
                g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-55));
                MinigameArt.tinted(g, MinigameArt.DROP_BOTTLE, -9, -13, 18, 26, 0, 0, 18, 26, 18, 26, col, 1F);
                g.pose().popPose();
            } else {
                MinigameArt.tinted(g, MinigameArt.DROP_BOTTLE, b[0], b[1], 18, 26, 0, 0, 18, 26, 18, 26, col, 1F);
            }
            if (hover == k) frame(g, b[0] - 2, b[1] - 2, 22, 30, 0xFFF0C040);
            else if (game.pour < 0 && game.suggest() == k && (game.time / 6) % 2 == 0) frame(g, b[0] - 2, b[1] - 2, 22, 30, 0xFFFFF6DC);
            g.drawString(font, String.valueOf(k + 1), b[0] + 22, b[1] + 9, 0xFFF2E6CC, true);
        }
    }

    // ---- 仕上げ

    /** 仕上げ: 自分の筒が大きく脈打って光る。3 拍の判定。 */
    private void drawFire(GuiGraphics g, int px, int py, float pt) {
        int cx = px + MAIN_X + 70, base = py + AREA_Y + AREA_H - 6;
        double p = game.fireStart >= 0 ? game.pulse(game.time - game.fireStart + pt) : 0;
        int col = game.layers > 0 ? AlchGame.rgb(game.amt[game.layers - 1]) : 0xFFFFFF;
        MinigameArt.blit(g, MinigameArt.BURNER, cx - 40, base - 8, 80, 10, 0, 0, MinigameArt.BURNER_W, MinigameArt.BURNER_H, MinigameArt.BURNER_W, MinigameArt.BURNER_H);
        for (int k = 0; k < 4; k++) {
            int frame = (game.time / 2 + k) % 3;
            MinigameArt.blit(g, MinigameArt.FLAME, cx - 21 + k * 14, base - 18, 8, 12, frame * MinigameArt.FLAME_W, 0, MinigameArt.FLAME_W, MinigameArt.FLAME_H, MinigameArt.FLAME_W * 3, MinigameArt.FLAME_H);
        }
        MinigameArt.glow(g, cx, base - 50, 60, 50, col, (float) (0.15 + 0.85 * p));
        int tx = cx - TUBE_W / 2, top = py + TUBE_Y - 4, bottom = base - 20;
        tube(g, tx, top, bottom);
        double at = 0, scale = (bottom - top) / AlchGame.CAPACITY;
        for (int k = 0; k < game.layers; k++) {
            double t = AlchGame.thickness(game.amt[k]);
            int y0 = bottom - (int) Math.round(at * scale), y1 = bottom - (int) Math.round((at + t) * scale);
            g.fill(tx + 1, y1, tx + TUBE_W - 1, y0, 0xFF000000 | AlchGame.rgb(game.amt[k]));
            at += t;
        }
        MinigameArt.glow(g, cx, base - 44, 26, 26, 0xFFFFFF, (float) (0.6 * p * p));
        String[] mark = {"✕", "△", "○", "◎"};
        int x0 = px + MAIN_X + 120;
        for (int k = 0; k < AlchGame.BEATS; k++) {
            int y = py + AREA_Y + 12 + k * 20;
            g.drawString(font, Component.literal((k + 1) + ""), x0, y, 0xFFF2E6CC, true);
            if (game.beatHit[k] >= 0) g.drawString(font, mark[game.beatHit[k]], x0 + 12, y, game.beatHit[k] == 3 ? 0xFFFFD050 : 0xFFE0D4B8, true);
        }
        if (game.extra > 0) g.drawString(font, Component.translatable("mmmo.alch.extra", game.extra), x0, py + AREA_Y + 76, 0xFFFF7050, true);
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
        if (game.stage == AlchGame.DONE) {
            parts.add(Component.translatable("mmmo.alch.part.layers", Math.round(game.mixScore() * 100)));
            parts.add(Component.translatable("mmmo.alch.part.fire", Math.round(game.fireScore() * 100)));
            if (game.dumps > 0) parts.add(Component.translatable("mmmo.alch.result.dumps", game.dumps));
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

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x, y, x + w, y + 1, c);
        g.fill(x, y + h - 1, x + w, y + h, c);
        g.fill(x, y, x + 1, y + h, c);
        g.fill(x + w - 1, y, x + w, y + h, c);
    }

    private static void sound(SoundEvent s, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }
}
