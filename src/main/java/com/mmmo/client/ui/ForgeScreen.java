package com.mmmo.client.ui;

import com.mmmo.craft.forge.ForgeActionPayload;
import com.mmmo.craft.forge.ForgeGame;
import com.mmmo.craft.forge.ForgeResultPayload;
import com.mmmo.craft.forge.ForgeStartPayload;
import com.mmmo.craft.forge.Forging;
import com.mmmo.ui.UiLayout.Rect;
import java.util.ArrayList;
import java.util.Iterator;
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
 * 鍛冶のミニゲームの画面(依頼者の指示 2026-12-11)。遊びの中身は ForgeGame(サーバーと同じ純関数)。ここは描画・入力・演出だけ。
 * 入力は ForgeGame に入れながら記録し、終わったら記録をサーバーへ送る(判定はサーバー: Forging.act)。
 * <ul>
 *   <li>火起こし: ふいご(Space・ふいごをクリック)で火を上げ、地金の色が黄〜橙で取り出す(T)。白は焼け</li>
 *   <li>鍛え: マスを押して溜め、離して打つ。金の帯まで伸ばす。冷えたら炉へ(R)、仕上げ(F)</li>
 *   <li>焼き入れ: 水か油を選び、刃の色が窓に入った時に入れる(Space)</li>
 *   <li>削り出し(弓・杖): マスを押し続けて削る。試し引きでしなりを見る</li>
 * </ul>
 */
public class ForgeScreen extends MmmoScreen {

    public static final int W = 320, H = 214;
    /** 炉・金床・ボタンの位置(枠の左上から)。 */
    private static final int FURNACE_X = 10, AREA_Y = 50, FURNACE_W = 76, AREA_H = 108, ANVIL_X = 94, ANVIL_W = 216;
    private static final int GAUGE_W = 9, BUTTON_Y = 186, BUTTON_H = 18, CHARGE_Y = 164;
    /** マスの柱の上の余白と高さ(下に金床の台と知らせの文が入る)。 */
    private static final int CELL_TOP = 6, CELL_H = AREA_H - 32;
    /** 結果を待つ長さ(これを過ぎたら「判定に失敗」)。Esc の確かめの長さ。 */
    private static final int RESULT_WAIT = 200, QUIT_CONFIRM = 60;

    private final ForgeStartPayload start;
    private final ForgeGame game;
    private final List<Integer> log = new ArrayList<>();
    private final ItemStack item;
    private boolean sent;
    private int waitTicks, quitWarn;
    private ForgeResultPayload result;
    private int resultAge;
    // 演出
    private final List<Spark> sparks = new ArrayList<>();
    private final Random fx = new Random();
    private int shake, flashCell = -1, flashTicks, pumpAnim, testAnim, dipAnim;
    private boolean[] wasCracked;
    private int lastSeenHit = -100;

    private record Spark(float[] p, int color, int life, boolean rise) {}

    /** 打った・削った所に浮かぶ文字。 */
    private record Pop(int x, int[] y, Component text, int color, int[] life) {}

    private final List<Pop> pops = new ArrayList<>();

    private ForgeScreen(ForgeStartPayload start) {
        super(Component.translatable("mmmo.forge.title", start.item().getHoverName()), W, H);
        this.start = start;
        this.game = new ForgeGame(start.setup());
        this.item = start.item();
        this.wasCracked = game.cracked.clone();
    }

    public static void open(ForgeStartPayload p) {
        if (p.kind() == com.mmmo.craft.forge.CookGame.PAN || p.kind() == com.mmmo.craft.forge.CookGame.POT) {   // 料理(2026-12-12)
            if (net.neoforged.fml.ModList.get().isLoaded("diegesis")) CookStage.expect(p);   // 台の 3D の場面(来なければ CookScreen)
            else CookScreen.open(p);
            return;
        }
        if (p.kind() == com.mmmo.craft.forge.JewelGame.JEWEL) {   // 細工(2026-12-12)
            if (net.neoforged.fml.ModList.get().isLoaded("diegesis")) CookStage.expect(p);   // 台の 3D の場面(来なければ JewelScreen)
            else JewelScreen.open(p);
            return;
        }
        if (p.kind() == com.mmmo.craft.forge.AlchGame.ALCH) {   // 調合(2026-12-12)
            if (net.neoforged.fml.ModList.get().isLoaded("diegesis")) CookStage.expect(p);   // 台の 3D の場面(来なければ AlchScreen)
            else AlchScreen.open(p);
            return;
        }
        if (net.neoforged.fml.ModList.get().isLoaded("diegesis")) CookStage.expect(p);   // 鍛冶も台の 3D の場面(来なければ openFlat。2026-12-12)
        else openFlat(p);
    }

    /** 2D の鍛冶の画面で開く(Diegesis の場面へ入れない時)。 */
    public static void openFlat(ForgeStartPayload p) {
        Minecraft.getInstance().setScreen(new ForgeScreen(p));
    }

    public static void result(ForgeResultPayload p) {
        CookScreen.result(p);
        CookStage.result(p);
        AlchScreen.result(p);
        JewelScreen.result(p);
        if (Minecraft.getInstance().screen instanceof ForgeScreen s && s.start.session() == p.session()) {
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
        int x = panel.x(), y = panel.y() + BUTTON_Y;
        if (result != null) {
            addRenderableWidget(new MmmoButton(panel.centerX() - 50, y, 100, BUTTON_H, Component.translatable("mmmo.forge.back"), () -> {
                PacketDistributor.sendToServer(new ForgeActionPayload(start.session(), ForgeActionPayload.BACK, List.of(), 0));
                super.onClose();
            }));
            return;
        }
        takeButton = reheatButton = finishButton = dipButton = null;
        if (sent) return;
        int bx = x + 10;
        switch (game.stage) {
            case ForgeGame.BELLOWS -> {
                bx = button(bx, y, 96, Component.translatable("mmmo.forge.take"), () -> in(ForgeGame.IN_TAKE, 0));
                takeButton = lastButton;
            }
            case ForgeGame.HAMMER -> {
                bx = button(bx, y, 74, Component.translatable("mmmo.forge.reheat"), () -> in(ForgeGame.IN_REHEAT, 0));
                reheatButton = lastButton;
                bx = button(bx, y, 74, Component.translatable("mmmo.forge.finish"), () -> in(ForgeGame.IN_FINISH, 0));
                finishButton = lastButton;
            }
            case ForgeGame.QUENCH -> {
                if (game.quenchMedium == 0) {
                    button(panel.x() + ANVIL_X + 8, panel.y() + AREA_Y + 30, 96, 22, Component.translatable("mmmo.forge.water"), () -> in(ForgeGame.IN_WATER, 0));
                    button(panel.x() + ANVIL_X + ANVIL_W - 104, panel.y() + AREA_Y + 30, 96, 22, Component.translatable("mmmo.forge.oil"), () -> in(ForgeGame.IN_OIL, 0));
                } else {
                    bx = button(bx, y, 96, Component.translatable("mmmo.forge.dip"), () -> in(ForgeGame.IN_DIP, 0));
                    dipButton = lastButton;
                }
            }
            case ForgeGame.CARVE -> {
                bx = button(bx, y, 74, Component.translatable("mmmo.forge.test"), () -> in(ForgeGame.IN_TEST, 0));
                bx = button(bx, y, 74, Component.translatable("mmmo.forge.finish"), () -> in(ForgeGame.IN_FINISH, 0));
                finishButton = lastButton;
            }
            default -> {}
        }
        int right = panel.x() + W - 10;
        button(right - 50, y, 50, Component.translatable("mmmo.forge.quit_button"), this::askQuit);
        button(right - 50 - 4 - 74, y, 74, Component.translatable("mmmo.forge.auto"), this::auto);
    }

    private int button(int x, int y, int w, Component text, Runnable r) {
        return button(x, y, w, BUTTON_H, text, r);
    }

    private int button(int x, int y, int w, int h, Component text, Runnable r) {
        lastButton = addRenderableWidget(new MmmoButton(x, y, w, h, text, r));
        return x + w + 4;
    }

    /** 今すべき操作のボタン(光らせる)。 */
    private MmmoButton lastButton, takeButton, reheatButton, finishButton, dipButton;

    // ---- 入力

    private void in(int type, int arg) {
        if (sent || game.stage == ForgeGame.DONE) return;
        int before = game.stage, medium = game.quenchMedium;
        log.add(ForgeGame.pack(game.time, type, arg));
        game.input(type, arg);
        if (type == ForgeGame.IN_PUMP) {
            pumpAnim = 6;
            sound(SoundEvents.FIRECHARGE_USE, 1.7F, 0.18F);
            for (int k = 0; k < 6; k++) ember();
        } else if (type == ForgeGame.IN_TAKE) {
            sound(SoundEvents.ARMOR_EQUIP_CHAIN.value(), 0.8F, 0.6F);
        } else if (type == ForgeGame.IN_REHEAT) {
            sound(SoundEvents.FIRE_AMBIENT, 1.0F, 0.6F);
        } else if (type == ForgeGame.IN_TEST) {
            testAnim = 24;
            sound(SoundEvents.CROSSBOW_LOADING_END.value(), 0.9F, 0.5F);
        } else if (type == ForgeGame.IN_DIP) {
            dipAnim = 30;
            sound(SoundEvents.LAVA_EXTINGUISH, 0.9F, 0.8F);
            for (int k = 0; k < 18; k++) steam();
        }
        afterInput();
        if (game.stage != before || game.quenchMedium != medium) rebuild();
        checkDone();
    }

    /** 打った・削った直後の演出(新しい打ちを見つけて出す)。 */
    private void afterInput() {
        if (game.lastHitTime != lastSeenHit && game.lastHitTime == game.time) {
            lastSeenHit = game.lastHitTime;
            int c = game.lastHitCell;
            flashCell = c;
            pop(c);
            flashTicks = 5;
            if (game.setup.kind() == ForgeGame.WOOD) {
                sound(SoundEvents.AXE_STRIP, 1.0F + fx.nextFloat() * 0.2F, 0.45F);
                for (int k = 0; k < 4 + (int) game.lastHitGain / 2; k++) shaving(c);
            } else {
                // 冷えるほど高い音(鉄が鳴る)・強い打ちほど揺れて火花が多い
                float pitch = (float) (0.65 + 0.75 * (1 - game.heat / ForgeGame.HEAT_MAX));
                sound(SoundEvents.ANVIL_USE, pitch, 0.32F);
                int n = 5 + (int) (game.lastHitGain * 1.4);
                for (int k = 0; k < n; k++) spark(c);
                if (game.lastHitGain >= 10) shake = 4;
            }
        }
        for (int i = 0; i < game.cracked.length; i++) {
            if (game.cracked[i] && !wasCracked[i]) {
                sound(SoundEvents.ITEM_BREAK, 0.7F, 0.6F);
                shake = 6;
                for (int k = 0; k < 10; k++) shard(i);
            }
        }
        wasCracked = game.cracked.clone();
    }

    private void checkDone() {
        if (game.stage == ForgeGame.DONE && !sent) {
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
            quitNow();
            return;
        }
        quitWarn = QUIT_CONFIRM;
    }

    private void quitNow() {
        if (!sent && result == null) PacketDistributor.sendToServer(new ForgeActionPayload(start.session(), ForgeActionPayload.QUIT, List.of(), 0));
        sent = true;
        super.onClose();
    }

    @Override
    public void onClose() {
        // Esc: 結果を見た後・送った後はそのまま閉じる。遊んでいる最中は 2 度押しで止める(素材は戻らない)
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
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (button != 0 || sent) return false;
        if (game.stage == ForgeGame.HAMMER || game.stage == ForgeGame.CARVE) {
            int c = cellAt(mx, my);
            if (c >= 0 && !game.cracked[c]) {
                in(ForgeGame.IN_PRESS, c);
                return true;
            }
        }
        if (game.stage == ForgeGame.BELLOWS && inFurnace(mx, my)) {
            in(ForgeGame.IN_PUMP, 0);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == 0 && game.pressTime >= 0) in(ForgeGame.IN_RELEASE, 0);
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (!sent && result == null) {
            switch (key) {
                case GLFW.GLFW_KEY_SPACE -> {
                    if (game.stage == ForgeGame.BELLOWS) in(ForgeGame.IN_PUMP, 0);
                    else if (game.stage == ForgeGame.QUENCH && game.quenchMedium != 0) in(ForgeGame.IN_DIP, 0);
                    return true;
                }
                case GLFW.GLFW_KEY_T -> {
                    in(ForgeGame.IN_TAKE, 0);
                    return true;
                }
                case GLFW.GLFW_KEY_R -> {
                    in(ForgeGame.IN_REHEAT, 0);
                    return true;
                }
                case GLFW.GLFW_KEY_F -> {
                    in(ForgeGame.IN_FINISH, 0);
                    return true;
                }
                default -> {}
            }
        }
        return super.keyPressed(key, scan, mods);
    }

    // ---- 時間

    @Override
    public void tick() {
        super.tick();
        if (quitWarn > 0) quitWarn--;
        if (shake > 0) shake--;
        if (flashTicks > 0) flashTicks--;
        if (pumpAnim > 0) pumpAnim--;
        if (testAnim > 0) testAnim--;
        if (dipAnim > 0) dipAnim--;
        if (result != null) resultAge++;
        if (!sent && game.stage != ForgeGame.DONE) {
            int before = game.stage;
            game.tick();
            if (game.stage == ForgeGame.BELLOWS && game.time % 3 == 0 && game.fire > 600) ember();
            if (game.stage == ForgeGame.BELLOWS && game.heat >= ForgeGame.HEAT_BURN && game.time % 2 == 0) burnSpark();
            if (game.stage == ForgeGame.QUENCH && game.quenchMedium != 0 && game.time % 4 == 0) ember();
            if (game.stage == ForgeGame.DONE && before == ForgeGame.QUENCH) {   // 入れ遅れ
                sound(SoundEvents.LAVA_EXTINGUISH, 0.9F, 0.8F);
                for (int k = 0; k < 18; k++) steam();
            }
            afterInput();
            if (game.stage != before) rebuild();
            checkDone();
        } else if (sent && result == null) {
            waitTicks++;
        }
        tickSparks();
        pops.removeIf(pp -> --pp.life()[0] <= 0);
        for (Pop pp : pops) pp.y()[0]--;
    }

    // ---- 描画

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int ox = 0, oy = 0;
        if (shake > 0) {
            ox = fx.nextInt(3) - 1;
            oy = fx.nextInt(3) - 1;
        }
        g.pose().pushPose();
        g.pose().translate(ox, oy, 0);
        int px = panel.x(), py = panel.y();
        if (!item.isEmpty()) g.renderItem(item, px + 8, py + 2);
        drawStages(g, px, py);
        drawHelp(g, px, py);
        drawScene(g, px, py);
        if (game.setup.kind() == ForgeGame.WOOD) {
            drawBowPreview(g, px + FURNACE_X, py + AREA_Y);
            drawCells(g, px, py, mouseX - ox, mouseY - oy, true);
        } else {
            drawFurnace(g, px + FURNACE_X, py + AREA_Y, partialTick);
            if (game.stage == ForgeGame.QUENCH || (game.stage == ForgeGame.DONE && game.dippedAt >= 0)) drawQuench(g, px, py);
            else drawCells(g, px, py, mouseX - ox, mouseY - oy, false);
        }
        drawCharge(g, px, py);
        drawSparks(g, partialTick);
        for (Pop pp : pops) UiDraw.textCentered(g, font, pp.text(), pp.x(), pp.y()[0], (Math.min(255, pp.life()[0] * 24) << 24) | pp.color());
        g.pose().popPose();
        if (result != null) drawResult(g, px, py);
        else if (sent) drawWaiting(g, px, py);
        if (quitWarn > 0) UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.quit_warn"), panel.centerX(), py + BUTTON_Y - 10, 0xFFB0300C);
        // 段の札に乗せると、その段の遊び方の全文
        if (result == null && mouseY >= py + 22 && mouseY < py + 34 && Math.abs(mouseX - panel.centerX()) < 120) {
            g.renderTooltip(font, UiText.split(font, Component.translatable("mmmo.forge.help." + helpKey()), 200), mouseX, mouseY);
        }
    }

    /** 今すべき事の案内。now = 今押す時(緑に光る)、warn = 急ぐ・危ない(赤)。button = 光らせるボタン。 */
    private record Hint(Component text, boolean now, boolean warn, MmmoButton button) {}

    private Hint hint() {
        Component t;
        switch (game.stage) {
            case ForgeGame.BELLOWS -> {
                if (game.heat >= ForgeGame.HEAT_BURN) return new Hint(Component.translatable("mmmo.forge.hint.burn"), false, true, takeButton);
                if (game.heat >= ForgeGame.HEAT_FORGE_LO) return new Hint(Component.translatable("mmmo.forge.hint.take"), true, false, takeButton);
                if (game.fill() < 0.95) return new Hint(Component.translatable("mmmo.forge.hint.wait_air"), false, false, null);
                return new Hint(Component.translatable("mmmo.forge.hint.pump"), false, false, null);
            }
            case ForgeGame.HAMMER -> {
                if (allDone(false)) return new Hint(Component.translatable("mmmo.forge.hint.finish"), true, false, finishButton);
                if (game.pressTime >= 0) {
                    double ch = ForgeGame.charge(game.time - game.pressTime);
                    if (game.heat < ForgeGame.HEAT_RED && ch >= ForgeGame.COLD_CRACK) return new Hint(Component.translatable("mmmo.forge.hint.cold_strong"), false, true, null);
                    if (wouldCrack()) return new Hint(Component.translatable("mmmo.forge.hint.over"), false, true, null);
                    return new Hint(Component.translatable(ch >= ForgeGame.STRONG ? "mmmo.forge.hint.release_strong" : "mmmo.forge.hint.release"), false, false, null);
                }
                if (game.heat < ForgeGame.HEAT_RED) return new Hint(Component.translatable("mmmo.forge.hint.reheat"), false, true, reheatButton);
                return new Hint(Component.translatable("mmmo.forge.hint.strike"), false, false, null);
            }
            case ForgeGame.QUENCH -> {
                if (game.quenchMedium == 0) return new Hint(Component.translatable("mmmo.forge.hint.pick"), false, false, null);
                double w = game.setup.quenchWindow(game.quenchMedium == 1);
                if (Math.abs(game.quenchHeat - ForgeGame.QUENCH_IDEAL) <= w) return new Hint(Component.translatable("mmmo.forge.hint.dip_now"), true, false, dipButton);
                if (game.quenchHeat > ForgeGame.QUENCH_IDEAL) return new Hint(Component.translatable("mmmo.forge.hint.dip_late"), false, true, dipButton);
                return new Hint(Component.translatable("mmmo.forge.hint.dip_wait"), false, false, null);
            }
            case ForgeGame.CARVE -> {
                if (allDone(true)) return new Hint(Component.translatable("mmmo.forge.hint.finish"), true, false, finishButton);
                if (game.pressTime >= 0) return new Hint(Component.translatable("mmmo.forge.hint.carving"), false, false, null);
                return new Hint(Component.translatable("mmmo.forge.hint.carve"), false, false, null);
            }
            default -> t = Component.translatable("mmmo.forge.help.done");
        }
        return new Hint(t, false, false, null);
    }

    /** マスが狙いに届いたか(鉄: 帯の下の端より上。木: 帯の上の端より下)。 */
    private boolean done(int i, boolean wood) {
        double band = game.setup.band();
        return wood ? game.value[i] <= game.target[i] + band : game.value[i] >= game.target[i] - band;
    }

    private boolean allDone(boolean wood) {
        for (int i = 0; i < game.value.length; i++) if (!game.cracked[i] && !done(i, wood)) return false;
        return true;
    }

    /** 今の溜めで打った時の伸び(揺らぎ抜き)。 */
    private double expectedGain() {
        double ch = ForgeGame.charge(game.time - game.pressTime);
        return (ForgeGame.STRIKE_BASE + ForgeGame.STRIKE_CHARGE * ch) * ForgeGame.heatFactor(game.heat);
    }

    private boolean wouldCrack() {
        int c = game.pressCell;
        return c >= 0 && game.value[c] + expectedGain() > game.target[c] + game.setup.band();
    }

    private void drawStages(GuiGraphics g, int px, int py) {
        int[] stages = game.setup.kind() == ForgeGame.WOOD ? new int[]{ForgeGame.CARVE} : new int[]{ForgeGame.BELLOWS, ForgeGame.HAMMER, ForgeGame.QUENCH};
        String[] keys = {"bellows", "hammer", "quench", "carve"};
        int w = 74, gap = 6, total = stages.length * w + (stages.length - 1) * gap;
        int x = panel.centerX() - total / 2, y = py + 22;
        for (int k = 0; k < stages.length; k++) {
            int s = stages[k];
            boolean now = game.stage == s, past = game.stage > s && game.stage != ForgeGame.CARVE || game.stage == ForgeGame.DONE;
            int bg = now ? 0xFF8A2E14 : past ? 0xFF6E5A3A : 0xFFB8A27A;
            g.fill(x, y, x + w, y + 12, bg);
            g.fill(x + 1, y + 1, x + w - 1, y + 11, now ? 0xFFB04A20 : past ? 0xFF8C7650 : 0xFFD8C49C);
            Component label = Component.literal((k + 1) + " ").append(Component.translatable("mmmo.forge.stage." + keys[s]));
            UiDraw.textCentered(g, font, label, x + w / 2, y + 2, now || past ? 0xFFF2E6CC : UiTheme.TEXT_DIM);
            x += w + gap;
        }
    }

    private String helpKey() {
        return switch (game.stage) {
            case ForgeGame.BELLOWS -> "bellows";
            case ForgeGame.HAMMER -> "hammer";
            case ForgeGame.QUENCH -> game.quenchMedium == 0 ? "quench_pick" : "quench";
            case ForgeGame.CARVE -> "carve";
            default -> "done";
        };
    }

    /** 今すべき事の帯(段の札の下)。押す時は緑に点滅し、押すボタンを金の枠で光らせる。 */
    private void drawHelp(GuiGraphics g, int px, int py) {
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

    /** 作業場の背景(鍛冶場か木工場。左の炉と真ん中の金床を 1 枚の場面に置く)。 */
    private void drawScene(GuiGraphics g, int px, int py) {
        int x = px + 8, y = py + AREA_Y;
        UiDraw.inset(g, new Rect(x, y, MinigameArt.SCENE_W + 4, AREA_H));
        MinigameArt.blit(g, game.setup.kind() == ForgeGame.WOOD ? MinigameArt.WOOD_SCENE : MinigameArt.FORGE_SCENE, x + 2, y + 2, MinigameArt.SCENE_W, MinigameArt.SCENE_H);
        if (game.setup.kind() != ForgeGame.WOOD) {   // 炉の火が壁を照らす
            float f = (float) Math.min(1, game.fire / ForgeGame.HEAT_MAX);
            MinigameArt.glow(g, mouthCx(), mouthCy(), 120, 70, heatColor(Math.min(ForgeGame.HEAT_MAX, game.fire)), 0.18F + 0.32F * f * f);
        }
    }

    private int furnaceX() {
        return panel.x() + FURNACE_X + 16;
    }

    private int furnaceY() {
        return panel.y() + AREA_Y + 4;
    }

    private int mouthCx() {
        return furnaceX() + MinigameArt.MOUTH_X + MinigameArt.MOUTH_W / 2;
    }

    private int mouthCy() {
        return furnaceY() + MinigameArt.MOUTH_Y + MinigameArt.MOUTH_H / 2 + 2;
    }

    /** 文字(暗い場面の上。影つき)。 */
    private void sceneText(GuiGraphics g, Component t, int x, int y, int color) {
        g.drawString(font, t, x, y, color, true);
    }

    /** 炉(左): 熱の物差し・炉の口・地金・ふいご。 */
    /** 炉(左): 熱の物差し・炉(火・地金)・ふいご。 */
    private void drawFurnace(GuiGraphics g, int x, int y, float pt) {
        // 熱の物差し(下が冷たい)
        int gx = x + 2, gy = y + 5, gh = 96, gw = 7;
        g.fill(gx - 1, gy - 1, gx + gw + 1, gy + gh + 1, 0xFF140C08);
        for (int k = 0; k < gh; k++) {
            double heat = ForgeGame.HEAT_MAX * (gh - 1 - k) / (gh - 1);
            g.fill(gx, gy + k, gx + gw, gy + k + 1, 0xFF000000 | heatColor(heat));
        }
        g.fill(gx, gy, gx + 2, gy + gh, 0x30FFFFFF);
        int top = gy + yOf(ForgeGame.HEAT_FORGE_HI, gh), bottom = gy + yOf(ForgeGame.HEAT_FORGE_LO, gh);
        g.fill(gx + gw + 1, top, gx + gw + 3, bottom, 0xFFF0C040);
        int burn = gy + yOf(ForgeGame.HEAT_BURN, gh);
        for (int k = gy; k < burn; k += 3) g.fill(gx, k, gx + gw, k + 1, 0x90C01010);
        marker(g, gx - 1, gy + yOf(game.fire, gh), 0xFFFF8A20, true);
        marker(g, gx + gw + 4, gy + yOf(game.heat, gh), 0xFFFFFFFF, false);
        // 炉の口の中: 炎の舌(揺らぐ)と、地金
        int fx0 = furnaceX(), fy0 = furnaceY();
        int mx = fx0 + MinigameArt.MOUTH_X, my = fy0 + MinigameArt.MOUTH_Y, mw = MinigameArt.MOUTH_W, mh = MinigameArt.MOUTH_H + 2;
        double fire = Math.min(ForgeGame.HEAT_MAX, game.fire);
        int fc = heatColor(fire), dark = darken(fc, 0.25);
        g.fillGradient(mx, my, mx + mw, my + mh, 0xFF000000 | darken(fc, 0.1), 0xFF000000 | dark);
        float t = game.time + pt;
        for (int c = 0; c < mw; c += 2) {
            double wave = Math.sin(t * 0.45 + c * 0.9) * 0.5 + Math.sin(t * 0.23 + c * 0.37) * 0.5;
            int tongue = (int) Math.round(mh * (0.35 + 0.35 * fire / ForgeGame.HEAT_MAX) + wave * 4);
            g.fillGradient(mx + c, my + mh - tongue, mx + c + 2, my + mh, 0x00000000 | fc, 0xFF000000 | heatColor(Math.min(ForgeGame.HEAT_MAX, fire + 120)));
        }
        if (game.stage == ForgeGame.BELLOWS) {   // 炉の中の地金
            MinigameArt.tinted(g, MinigameArt.METAL_BAR, mx + 5, my + mh - 9, mw - 10, 5, 0, 0, 16, 64, 16, 64, heatColor(game.heat), 1F);
            MinigameArt.glow(g, mx + mw / 2F, my + mh - 6, 16, 6, heatColor(game.heat), (float) Math.max(0, (game.heat - 400) / 600));
        }
        MinigameArt.blit(g, MinigameArt.FURNACE, fx0, fy0, MinigameArt.FURNACE_W, MinigameArt.FURNACE_H);
        MinigameArt.glow(g, mouthCx(), mouthCy(), 26, 18, fc, (float) (0.25 + 0.6 * fire / ForgeGame.HEAT_MAX));
        // ふいご: 2 枚の板と革の蛇腹(膨らみで高さが変わる)
        double fill = game.stage == ForgeGame.BELLOWS ? game.fill() : 1.0;
        int lh = Math.max(2, (int) Math.round(2 + 13 * fill) - (pumpAnim > 0 ? pumpAnim : 0));
        int bx = x + 18, bottomY = y + AREA_H - 8;
        MinigameArt.blit(g, MinigameArt.BELLOWS_BOARD, bx, bottomY, 46, 6);
        int lt = bottomY - lh;
        for (int k = 0; k < lh; k++) {
            int fold = k % 4, inset = fold == 1 || fold == 2 ? 2 : 0;
            int col = fold == 0 ? 0xFF8A5630 : fold == 1 ? 0xFF6A3E20 : fold == 2 ? 0xFF5A3218 : 0xFF7A4A28;
            g.fill(bx + 2 + inset, lt + k, bx + 44 - inset, lt + k + 1, col);
        }
        MinigameArt.blit(g, MinigameArt.BELLOWS_BOARD, bx, lt - 6, 46, 6);
        MinigameArt.blit(g, MinigameArt.BELLOWS_NOZZLE, bx + 46, bottomY - 3, 12, 6);
        if (game.stage == ForgeGame.BELLOWS && fill >= 0.98) sceneText(g, Component.literal("▼"), bx + 20, lt - 17, 0xFFF0C040);
        // 色の名前
        UiDraw.textCentered(g, font, Component.translatable(heatName(game.heat)), x + FURNACE_W / 2 + 6, y + AREA_H + 2, 0xFF000000 | darken(heatColor(Math.max(game.heat, 420)), 0.75));
    }

    /** 金床(中央): マス(地金・木)と狙いの帯。 */
    /** 金床(中央): 地金の柱(熱の色)か木の柱と、狙いの帯・鎚・削り刀。 */
    private void drawCells(GuiGraphics g, int px, int py, int mx, int my, boolean wood) {
        int x0 = px + ANVIL_X, y0 = py + AREA_Y;
        int n = game.value.length, cw = cellW(), gap = 4;
        int total = n * cw + (n - 1) * gap, cx0 = x0 + (ANVIL_W - total) / 2;
        int top = y0 + CELL_TOP, hgt = CELL_H;
        int hover = cellAt(mx, my);
        double band = game.setup.band();
        boolean hot = !wood && game.stage == ForgeGame.HAMMER;
        int metal = hot ? heatColor(game.heat) : 0x8A8A94;
        if (!wood) MinigameArt.blit(g, MinigameArt.ANVIL, cx0 + total / 2 - MinigameArt.ANVIL_FACE_CX, top + hgt, MinigameArt.ANVIL_W, MinigameArt.ANVIL_H);
        for (int i = 0; i < n; i++) {
            int cx = cx0 + i * (cw + gap);
            g.fill(cx, top, cx + cw, top + hgt, 0x50100806);   // 柱の入る溝(上限)
            g.fill(cx, top, cx + cw, top + 1, 0x40FFFFFF);
            g.fill(cx, top, cx + 1, top + hgt, 0x28FFFFFF);
            g.fill(cx + cw - 1, top, cx + cw, top + hgt, 0x28FFFFFF);
            int vTop = top + hgt - (int) Math.round(hgt * Mth.clamp(game.value[i], 0, 100) / 100.0);
            int h = top + hgt - vTop;
            if (h > 0) {
                if (wood) {
                    MinigameArt.tiledV(g, MinigameArt.WOOD_GRAIN, cx, vTop, cw, h, 16, 64, game.cracked[i] ? 0x6A3A2A : game.hardness[i] < 1 ? 0xC8A078 : 0xFFFFFF, 1F);
                    if (game.hardness[i] < 1 && h > 14) MinigameArt.blit(g, MinigameArt.KNOT, cx + cw / 2 - 6, top + hgt - Math.min(h, 40) / 2 - 6, 12, 12);
                } else {
                    MinigameArt.tinted(g, MinigameArt.METAL_BAR, cx, vTop, cw, h, 0, 0, 16, 64, 16, 64, game.cracked[i] ? 0x3A2020 : metal, 1F);
                    if (hot && !game.cracked[i]) MinigameArt.glow(g, cx + cw / 2F, vTop + h / 2F, cw * 0.9F, h / 2F + 8, metal, (float) Math.max(0, (game.heat - ForgeGame.HEAT_RED) / 900));
                }
                g.fill(cx, vTop, cx + cw, vTop + 1, 0xB0FFFFFF);
            }
            // 狙いの帯(金)と真ん中の線。柱の上に描く
            int bTop = top + hgt - (int) Math.round(hgt * Math.min(100, game.target[i] + band) / 100.0);
            int bBot = top + hgt - (int) Math.round(hgt * Math.max(0, game.target[i] - band) / 100.0);
            boolean ok = !game.cracked[i] && done(i, wood);
            g.fill(cx - 1, bTop, cx + cw + 1, bBot, ok ? 0x5040C040 : 0x40F0C040);
            g.fill(cx - 1, bTop, cx + cw + 1, bTop + 1, ok ? 0xA040C040 : 0xA0F0C040);
            g.fill(cx - 1, bBot - 1, cx + cw + 1, bBot, ok ? 0xA040C040 : 0xA0F0C040);
            int mid = top + hgt - (int) Math.round(hgt * game.target[i] / 100.0);
            g.fill(cx - 3, mid, cx + cw + 3, mid + 1, ok ? 0xFF60E060 : 0xFFFFD050);
            if (!wood && game.stage == ForgeGame.HAMMER && game.pressTime >= 0 && !game.cracked[i]) {
                double gain = expectedGain();
                if (i != game.pressCell) gain = Math.abs(i - game.pressCell) == 1 && ForgeGame.charge(game.time - game.pressTime) >= ForgeGame.STRONG ? gain * ForgeGame.SPREAD : 0;
                if (gain > 0) {
                    boolean crack = game.value[i] + gain > game.target[i] + band;
                    int gTop = top + hgt - (int) Math.round(hgt * Mth.clamp(game.value[i] + gain, 0, 100) / 100.0);
                    g.fill(cx + 1, gTop, cx + cw - 1, vTop, crack ? 0x90E03020 : 0x80FFFFFF);
                    g.fill(cx + 1, gTop, cx + cw - 1, gTop + 1, crack ? 0xFFFF4030 : 0xFFFFFFFF);
                }
            }
            if (game.cracked[i] && h > 6) {
                int yy = vTop + 2, xx = cx + cw / 2;
                for (int k = 0; yy < top + hgt - 2; k++) {   // ひびの稲妻
                    int nx = xx + (k % 2 == 0 ? 3 : -3), ny = Math.min(top + hgt - 2, yy + 5);
                    line1(g, xx, yy, nx, ny, 0xFF0A0404);
                    xx = nx;
                    yy = ny;
                }
            }
            if (flashCell == i && flashTicks > 0) MinigameArt.glow(g, cx + cw / 2F, vTop, cw, 10, 0xFFFFFF, flashTicks / 5F);
            boolean pressing = game.pressCell == i && game.pressTime >= 0;
            if (pressing || hover == i && !game.cracked[i] && (game.stage == ForgeGame.HAMMER || game.stage == ForgeGame.CARVE)) {
                int c = pressing ? 0xFFF0C040 : 0x90F2E6CC;
                g.fill(cx - 2, top - 2, cx + cw + 2, top - 1, c);
                g.fill(cx - 2, top + hgt + 1, cx + cw + 2, top + hgt + 2, c);
                g.fill(cx - 2, top - 2, cx - 1, top + hgt + 2, c);
                g.fill(cx + cw + 1, top - 2, cx + cw + 2, top + hgt + 2, c);
            }
        }
        // 鎚(押している間は振り上げ、離すと振り下ろす)と削り刀
        if (!wood && game.stage == ForgeGame.HAMMER) {
            int cell = -1;
            float angle = -60F;
            if (game.pressTime >= 0) {
                cell = game.pressCell;
                int held = game.time - game.pressTime;
                double ch = ForgeGame.charge(held);
                angle = (float) (-90 + 70 * Math.min(1, held / (double) ForgeGame.CHARGE_TICKS)) + (held > ForgeGame.FULL_HOLD ? (fx.nextFloat() - 0.5F) * 6 : 0) + (float) (ch < 0 ? 0 : 0);
            } else if (game.time - game.lastHitTime < 4 && game.lastHitCell >= 0) {
                cell = game.lastHitCell;
                angle = -90F + (game.time - game.lastHitTime) * 8;
            } else if (hover >= 0 && !game.cracked[hover]) {
                cell = hover;
            }
            if (cell >= 0) {
                int[] c = cellCenter(cell);
                MinigameArt.rotated(g, MinigameArt.HAMMER, MinigameArt.HAMMER_W, MinigameArt.HAMMER_H, c[0] + 26, c[1] - 7, 7, 29, angle);
            }
        }
        if (wood && game.stage == ForgeGame.CARVE && game.pressTime >= 0 && game.pressCell >= 0) {
            int[] c = cellCenter(game.pressCell);
            int bob = (game.time / 2) % 2;
            MinigameArt.blit(g, MinigameArt.KNIFE, c[0] - 4, c[1] - 6 + bob, 22, 8);
        }
        if (game.stage == ForgeGame.HAMMER && game.heat < ForgeGame.HEAT_FORGE_LO) {
            String hint = game.heat >= ForgeGame.HEAT_RED ? "mmmo.forge.heat.red" : "mmmo.forge.heat.cold";
            sceneText(g, Component.translatable(hint), x0 + 4, y0 + AREA_H - 12, game.heat >= ForgeGame.HEAT_RED ? 0xFFFFC060 : 0xFFFF7050);
        }
        String partKey = wood ? "mmmo.forge.part.carve" : "mmmo.forge.part.hammer";
        Component part = Component.translatable(partKey, Math.round(game.hammerScore() * 100));
        sceneText(g, part, x0 + ANVIL_W - 6 - font.width(part), y0 + AREA_H - 12, 0xFFE8DCC0);
    }

    /** 1 画素の線。 */
    private static void line1(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        int n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int k = 0; k <= n; k++) {
            int x = x0 + (n == 0 ? 0 : (x1 - x0) * k / n), y = y0 + (n == 0 ? 0 : (y1 - y0) * k / n);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    /** 焼き入れ(中央): 刃の色・窓・水か油か。 */
    /** 焼き入れ(中央): 焼けた刃・窓の物差し・桶。 */
    private void drawQuench(GuiGraphics g, int px, int py) {
        int x0 = px + ANVIL_X, y0 = py + AREA_Y;
        int tubX = x0 + ANVIL_W / 2 - MinigameArt.TUB_W / 2, tubY = y0 + 66;
        int liquid = game.quenchMedium == 1 ? 0x3A6AA8 : game.quenchMedium == 2 ? 0x9A7A24 : 0x2A2420;
        // 桶の中の水面(さざ波)
        int lcx = tubX + MinigameArt.TUB_W / 2, lcy = tubY + 6;
        for (int dy = -5; dy <= 5; dy++) {
            int half = (int) Math.round(49 * Math.sqrt(Math.max(0, 1 - dy * dy / 25.0)));
            g.fill(lcx - half, lcy + dy, lcx + half, lcy + dy + 1, 0xFF000000 | darken(liquid, 0.85 + 0.15 * Math.sin(game.time * 0.2 + dy)));
        }
        g.fill(lcx - 30, lcy - 2, lcx - 10, lcy - 1, 0x60FFFFFF);
        MinigameArt.blit(g, MinigameArt.TUB, tubX, tubY, MinigameArt.TUB_W, MinigameArt.TUB_H);
        if (game.quenchMedium == 0) {
            sceneText(g, Component.translatable("mmmo.forge.water_desc"), x0 + 56 - font.width(Component.translatable("mmmo.forge.water_desc")) / 2, y0 + 56, 0xFFBFD8FF);
            sceneText(g, Component.translatable("mmmo.forge.oil_desc"), x0 + ANVIL_W - 56 - font.width(Component.translatable("mmmo.forge.oil_desc")) / 2, y0 + 56, 0xFFFFE0A0);
            return;
        }
        double heat = game.dippedAt >= 0 ? game.dippedAt : game.quenchHeat;
        boolean cooled = dipAnim > 0 || game.dippedAt >= 0;
        // 刃(入れたら桶の中へ沈み、灰色に)
        int bx = x0 + 16, by = y0 + 10 + (cooled ? Math.min(52, (30 - Math.max(0, dipAnim)) * 3) : 0);
        int col = cooled ? 0x9A9AA6 : heatColor(heat);
        MinigameArt.tinted(g, MinigameArt.BLADE, bx, by, MinigameArt.BLADE_W, MinigameArt.BLADE_H, 0, 0, MinigameArt.BLADE_W, MinigameArt.BLADE_H, MinigameArt.BLADE_W, MinigameArt.BLADE_H, col, 1F);
        if (!cooled) MinigameArt.glow(g, bx + 100, by + 8, 100, 14, col, (float) Math.max(0, (heat - 350) / 800));
        // 窓の物差し(250〜1000)
        int gy = y0 + 36, gx = bx + 6, gw = MinigameArt.BLADE_W - 12;
        g.fill(gx - 1, gy - 1, gx + gw + 1, gy + 9, 0xFF140C08);
        for (int k = 0; k < gw; k++) g.fill(gx + k, gy, gx + k + 1, gy + 8, 0xFF000000 | heatColor(ForgeGame.QUENCH_START + (ForgeGame.HEAT_MAX - ForgeGame.QUENCH_START) * k / gw));
        double w = game.setup.quenchWindow(game.quenchMedium == 1);
        int wl = gx + xOfQuench(ForgeGame.QUENCH_IDEAL - w, gw), wr = gx + xOfQuench(ForgeGame.QUENCH_IDEAL + w, gw);
        g.fill(wl, gy - 3, wr, gy - 1, 0xFF60E060);
        g.fill(wl, gy + 9, wr, gy + 11, 0xFF60E060);
        int ideal = gx + xOfQuench(ForgeGame.QUENCH_IDEAL, gw);
        g.fill(ideal, gy - 3, ideal + 1, gy + 11, 0xFF60E060);
        int now = gx + xOfQuench(heat, gw);
        g.fill(now - 1, gy - 5, now + 2, gy + 13, 0xFFFFFFFF);
        Component medium = Component.translatable(game.quenchMedium == 1 ? "mmmo.forge.medium.water" : "mmmo.forge.medium.oil");
        sceneText(g, medium, lcx - font.width(medium) / 2, tubY + 18, 0xFFF2E6CC);
    }

    /** 弓のしなり(左): 理想の弧(金の点)と今の弧(木の色)。試し引きで引き絞る。 */
    private void drawBowPreview(GuiGraphics g, int x, int y) {
        UiDraw.inset(g, new Rect(x, y, FURNACE_W, AREA_H));
        float pull = testAnim > 0 ? Mth.sin((float) Math.PI * (24 - testAnim) / 24F) : 0.25F;
        drawArc(g, x, y, game.target, 0xFFF0C040, true, pull);
        drawArc(g, x, y, game.value, 0xFF8A5A2A, false, pull);
        UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.bow_shape"), x + FURNACE_W / 2, y + AREA_H + 2, UiTheme.TEXT_DIM);
    }

    private void drawArc(GuiGraphics g, int x, int y, double[] thick, int color, boolean dotted, float pull) {
        int n = thick.length;
        double cx = x + 18, cy = y + AREA_H / 2.0, seg = (AREA_H - 16) / 2.0 / n;
        double prevX = cx, prevY = cy;
        for (int side = -1; side <= 1; side += 2) {
            double ang = 0, px = cx, py = cy;
            for (int k = 0; k < n; k++) {
                int i = side < 0 ? n / 2 - 1 - k : n / 2 + k;
                if (i < 0 || i >= n) break;
                double flex = Math.pow(50.0 / Math.max(10, thick[i]), 2.0) * (0.10 + 0.25 * pull);
                ang += flex;
                double nx = px + Math.sin(ang) * seg, ny = py + side * Math.cos(ang) * seg;
                if (dotted) UiDraw.dotted(g, (int) px, (int) py, (int) nx, (int) ny, color, 3);
                else line(g, (int) px, (int) py, (int) nx, (int) ny, color);
                px = nx;
                py = ny;
            }
            if (side < 0) {
                prevX = px;
                prevY = py;
            } else if (!dotted) {
                // 弦
                double sx = cx + 46 * pull - 4;
                line(g, (int) prevX, (int) prevY, (int) sx, (int) cy, 0xFFE8E2D0);
                line(g, (int) px, (int) py, (int) sx, (int) cy, 0xFFE8E2D0);
            }
        }
    }

    private static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        int n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int k = 0; k <= n; k++) {
            int x = x0 + (n == 0 ? 0 : (x1 - x0) * k / n), y = y0 + (n == 0 ? 0 : (y1 - y0) * k / n);
            g.fill(x, y, x + 2, y + 2, color);
        }
    }

    /** 溜めの物差し(押している間)。満ちたら金に光り、長く持つと疲れて落ちる。 */
    private void drawCharge(GuiGraphics g, int px, int py) {
        if (game.pressTime < 0 || sent) return;
        int x = px + ANVIL_X, y = py + CHARGE_Y, w = ANVIL_W, h = 9;
        int held = game.time - game.pressTime;
        boolean wood = game.setup.kind() == ForgeGame.WOOD;
        double ratio = wood ? Math.min(1.0, held / (double) ForgeGame.SHAVE_MAX_TICKS) : ForgeGame.charge(held);
        int col = !wood && ratio >= ForgeGame.STRONG ? 0xF0C040 : wood ? 0xB98A52 : 0xD06A2A;
        UiDraw.gauge(g, new Rect(x, y, w, h), (float) ratio, col);
        Component label = null;
        if (!wood && held > ForgeGame.FULL_HOLD) label = Component.translatable("mmmo.forge.tired");
        else if (!wood && ratio >= ForgeGame.STRONG) label = Component.translatable("mmmo.forge.strong");
        if (label != null) UiDraw.textCentered(g, font, label, x + w / 2, y + h + 2, 0xFF8A2E14);
    }

    private void drawWaiting(GuiGraphics g, int px, int py) {
        Component t = Component.translatable(waitTicks > RESULT_WAIT ? "mmmo.forge.lost" : "mmmo.forge.judging");
        g.fill(px + 60, py + 92, px + W - 60, py + 116, 0xD0201810);
        UiDraw.textCentered(g, font, t, panel.centerX(), py + 100, 0xFFF2E6CC);
    }

    /** 結果: 出来の大きな字・点・内訳・できた物。 */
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
        if (grade == 3 && resultAge % 3 == 0) for (int k = 0; k < 2; k++) spark(panel.centerX() + fx.nextInt(60) - 30, py + 58 + fx.nextInt(20) - 10, 0xFFE15A);
        UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.result.score", result.score()), panel.centerX(), py + 84, 0xFFF2E6CC);
        List<Component> parts = new ArrayList<>();
        if (game.setup.kind() == ForgeGame.WOOD) {
            parts.add(Component.translatable("mmmo.forge.part.carve", Math.round(game.hammerScore() * 100)));
        } else if (game.stage == ForgeGame.DONE) {
            parts.add(Component.translatable("mmmo.forge.part.heat", Math.round(game.heatScore() * 100)));
            parts.add(Component.translatable("mmmo.forge.part.hammer", Math.round(game.hammerScore() * 100)));
            parts.add(Component.translatable("mmmo.forge.part.quench", Math.round(game.quenchScore() * 100)));
            if (game.waterBonus()) parts.add(Component.translatable("mmmo.forge.result.water"));
            if (game.burnTicks > 0) parts.add(Component.translatable("mmmo.forge.result.burn"));
            if (game.reheats > ForgeGame.FREE_REHEATS) parts.add(Component.translatable("mmmo.forge.result.reheats", game.reheats));
        }
        if (game.cracks() > 0) parts.add(Component.translatable("mmmo.forge.result.cracks", game.cracks()));
        int y = py + 100;
        for (Component c : parts) {
            UiDraw.textCentered(g, font, c, panel.centerX(), y, 0xFFC8BCA0);
            y += 10;
        }
        if (!result.item().isEmpty()) {
            Component name = result.item().getHoverName();
            int w = 18 + font.width(name);
            int x = panel.centerX() - w / 2;
            g.renderItem(result.item(), x, y + 4);
            g.drawString(font, name, x + 18, y + 8, 0xFFF2E6CC, true);
        }
    }

    // ---- 火花

    /** 打ちの結果の文字: 帯の真ん中近く = 「Just」(金・鈴)、帯の中 = 伸びた量(白)、ひび = 「ひび!」(赤)。 */
    private void pop(int cell) {
        int[] c = cellCenter(cell);
        if (game.cracked[cell]) {
            pops.add(new Pop(c[0], new int[] {c[1] - 6}, Component.translatable("mmmo.forge.pop.crack"), 0xE03020, new int[] {24}));
            return;
        }
        double off = Math.abs(game.value[cell] - game.target[cell]), band = game.setup.band();
        if (off <= band * 0.35) {
            pops.add(new Pop(c[0], new int[] {c[1] - 6}, Component.translatable("mmmo.forge.pop.perfect"), 0xF0C040, new int[] {28}));
            sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.4F + fx.nextFloat() * 0.2F, 0.35F);
        } else {
            boolean wood = game.setup.kind() == ForgeGame.WOOD;
            String n = (wood ? "-" : "+") + Math.round(game.lastHitGain);
            pops.add(new Pop(c[0], new int[] {c[1] - 6}, Component.literal(n), off <= band ? 0xF2E6CC : 0xC8BCA0, new int[] {18}));
        }
    }

    private void spark(int cell) {
        int[] c = cellCenter(cell);
        int color = heatColor(Math.max(game.heat, 700));
        float a = (float) (-Math.PI / 2 + (fx.nextFloat() - 0.5) * 2.4), sp = 1.5F + fx.nextFloat() * 3F;
        sparks.add(new Spark(new float[]{c[0], c[1], c[0], c[1], Mth.cos(a) * sp, Mth.sin(a) * sp}, color, 8 + fx.nextInt(8), false));
    }

    private void spark(int x, int y, int color) {
        float a = (float) (fx.nextFloat() * Math.PI * 2), sp = 0.8F + fx.nextFloat() * 1.6F;
        sparks.add(new Spark(new float[]{x, y, x, y, Mth.cos(a) * sp, Mth.sin(a) * sp}, color, 10 + fx.nextInt(6), false));
    }

    private void shard(int cell) {
        int[] c = cellCenter(cell);
        float a = (float) (fx.nextFloat() * Math.PI * 2), sp = 1F + fx.nextFloat() * 2F;
        sparks.add(new Spark(new float[]{c[0], c[1], c[0], c[1], Mth.cos(a) * sp, Mth.sin(a) * sp}, 0x3A1414, 12, false));
    }

    private void shaving(int cell) {
        int[] c = cellCenter(cell);
        float a = (float) (-Math.PI / 2 + (fx.nextFloat() - 0.5) * 2), sp = 0.8F + fx.nextFloat() * 1.5F;
        sparks.add(new Spark(new float[]{c[0], c[1] - 10, c[0], c[1] - 10, Mth.cos(a) * sp, Mth.sin(a) * sp}, 0xD8B07A, 14, false));
    }

    private void ember() {
        int x = mouthCx() - 12 + fx.nextInt(24), y = furnaceY() + MinigameArt.MOUTH_Y + 4;
        sparks.add(new Spark(new float[]{x, y, x, y, (fx.nextFloat() - 0.5F) * 0.6F, -0.6F - fx.nextFloat()}, heatColor(Math.min(ForgeGame.HEAT_MAX, game.fire)), 12 + fx.nextInt(10), true));
    }

    private void burnSpark() {
        int x = mouthCx() - 10 + fx.nextInt(20), y = furnaceY() + MinigameArt.MOUTH_Y + 6;
        sparks.add(new Spark(new float[]{x, y, x, y, (fx.nextFloat() - 0.5F) * 2F, -1.5F - fx.nextFloat() * 2}, 0xFFFFFF, 8, false));
    }

    private void steam() {
        int x = panel.x() + ANVIL_X + ANVIL_W / 2 - 40 + fx.nextInt(80), y = panel.y() + AREA_Y + 70;
        sparks.add(new Spark(new float[]{x, y, x, y, (fx.nextFloat() - 0.5F) * 0.8F, -0.5F - fx.nextFloat() * 0.8F}, 0xE8E8F0, 20 + fx.nextInt(10), true));
    }

    private void tickSparks() {
        for (Iterator<Spark> it = sparks.iterator(); it.hasNext(); ) {
            Spark s = it.next();
            float[] p = s.p();
            p[2] = p[0];
            p[3] = p[1];
            p[0] += p[4];
            p[1] += p[5];
            if (!s.rise()) p[5] += 0.35F;   // 落ちる火花
            else p[4] *= 0.95F;
            int life = s.life() - 1;
            it.remove();
            if (life > 0) sparksNext.add(new Spark(p, s.color(), life, s.rise()));
        }
        sparks.addAll(sparksNext);
        sparksNext.clear();
        if (sparks.size() > 300) sparks.subList(0, sparks.size() - 300).clear();
    }

    private final List<Spark> sparksNext = new ArrayList<>();

    private void drawSparks(GuiGraphics g, float pt) {
        for (Spark s : sparks) {
            float[] p = s.p();
            float x = Mth.lerp(pt, p[2], p[0]), y = Mth.lerp(pt, p[3], p[1]);
            int c = s.color();
            if (c == 0xE8E8F0) {   // 湯気
                MinigameArt.puff(g, x, y, 3 + (30 - s.life()) * 0.35F, c, Math.min(0.55F, s.life() / 30F));
            } else if (c == 0x3A1414 || c == 0xD8B07A) {   // 欠片・削り屑
                g.fill((int) x, (int) y, (int) x + 2, (int) y + 2, Math.min(255, 60 + s.life() * 20) << 24 | c);
            } else if (s.rise()) {   // 火の粉
                MinigameArt.glow(g, x, y, 3, 3, c, Math.min(1F, s.life() / 14F));
                g.fill((int) x, (int) y, (int) x + 1, (int) y + 1, 0xFF000000 | c);
            } else {   // 火花(尾を引く)
                MinigameArt.streak(g, x - p[4] * 1.6F, y - p[5] * 1.6F, x, y, c, Math.min(1F, s.life() / 8F));
            }
        }
    }

    // ---- 位置と色

    private int cellW() {
        int n = game.value.length;
        return Math.min(26, (ANVIL_W - 24 - (n - 1) * 4) / n);
    }

    private int[] cellCenter(int i) {
        int n = game.value.length, cw = cellW(), gap = 4, total = n * cw + (n - 1) * gap;
        int cx0 = panel.x() + ANVIL_X + (ANVIL_W - total) / 2;
        int top = panel.y() + AREA_Y + CELL_TOP, hgt = CELL_H;
        int vTop = top + hgt - (int) Math.round(hgt * Mth.clamp(game.value[Math.max(0, Math.min(n - 1, i))], 0, 100) / 100.0);
        return new int[]{cx0 + i * (cw + gap) + cw / 2, vTop};
    }

    private int cellAt(double mx, double my) {
        int n = game.value.length, cw = cellW(), gap = 4, total = n * cw + (n - 1) * gap;
        int cx0 = panel.x() + ANVIL_X + (ANVIL_W - total) / 2;
        int top = panel.y() + AREA_Y + 2, bottom = panel.y() + AREA_Y + CELL_TOP + CELL_H + 2;
        if (my < top || my > bottom) return -1;
        for (int i = 0; i < n; i++) {
            int cx = cx0 + i * (cw + gap);
            if (mx >= cx - 2 && mx < cx + cw + 2) return i;
        }
        return -1;
    }

    private boolean inFurnace(double mx, double my) {
        int x = panel.x() + FURNACE_X, y = panel.y() + AREA_Y;
        return mx >= x && mx < x + FURNACE_W && my >= y && my < y + AREA_H;
    }

    private static int yOf(double heat, int h) {
        return (int) Math.round((h - 1) * (1 - Mth.clamp(heat / ForgeGame.HEAT_MAX, 0, 1)));
    }

    private static int xOfQuench(double heat, int w) {
        return (int) Math.round(w * Mth.clamp((heat - ForgeGame.QUENCH_START) / (ForgeGame.HEAT_MAX - ForgeGame.QUENCH_START), 0, 1));
    }

    private static void marker(GuiGraphics g, int x, int y, int color, boolean left) {
        for (int k = 0; k < 4; k++) {
            int w = 4 - k;
            if (left) g.fill(x + k - 1, y - w + 1, x + k, y + w, color);
            else g.fill(x - k, y - w + 1, x - k + 1, y + w, color);
        }
    }

    /** 鉄の熱の色(暗い赤 → 赤 → 桜色 → 橙 → 黄 → 白)。 */
    public static int heatColor(double heat) {
        double[] at = {0, 300, 450, 550, 650, 780, 880, 950, 1000};
        int[] col = {0x2B2B30, 0x4A1A12, 0x8E1E10, 0xC8361A, 0xE8661E, 0xF7A928, 0xFFE15A, 0xFFF6C8, 0xFFFFFF};
        double h = Mth.clamp(heat, 0, 1000);
        for (int k = 1; k < at.length; k++) {
            if (h <= at[k]) return lerp(col[k - 1], col[k], (h - at[k - 1]) / (at[k] - at[k - 1]));
        }
        return col[col.length - 1];
    }

    private static String heatName(double heat) {
        if (heat >= ForgeGame.HEAT_BURN) return "mmmo.forge.color.white";
        if (heat >= 780) return "mmmo.forge.color.yellow";
        if (heat >= ForgeGame.HEAT_FORGE_LO) return "mmmo.forge.color.orange";
        if (heat >= 550) return "mmmo.forge.color.cherry";
        if (heat >= ForgeGame.HEAT_RED) return "mmmo.forge.color.red";
        return "mmmo.forge.color.dark";
    }

    private static int lerp(int a, int b, double t) {
        int r = (int) Math.round(Mth.lerp(t, a >> 16 & 0xFF, b >> 16 & 0xFF));
        int gr = (int) Math.round(Mth.lerp(t, a >> 8 & 0xFF, b >> 8 & 0xFF));
        int bl = (int) Math.round(Mth.lerp(t, a & 0xFF, b & 0xFF));
        return r << 16 | gr << 8 | bl;
    }

    private static int darken(int rgb, double k) {
        return lerp(0, rgb, k);
    }

    private static void sound(SoundEvent s, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }

    @Override
    public void removed() {
        // 画面が他の物に替えられた(結果を見ずに): 遊んでいる最中ならやめた扱い(素材は戻らない)
        if (!sent && result == null) PacketDistributor.sendToServer(new ForgeActionPayload(start.session(), ForgeActionPayload.QUIT, List.of(), 0));
        super.removed();
    }
}
