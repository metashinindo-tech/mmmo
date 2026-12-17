package com.mmmo.client.ui;

import com.mmmo.craft.forge.CookGame;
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
 * 料理のミニゲームの画面(2026-12-12)。遊びの中身は CookGame(サーバーと同じ純関数)。ここは描画・入力・演出だけ。
 * 記録を送る・結果を受ける・やめる・おまかせの決まりは ForgeScreen と同じ。
 * <ul>
 *   <li>焼く: 具を左クリックで裏返す・右クリックで皿へ上げる。↑↓(ホイール・W/S)で火加減。Space であおる。F で残りを盛る</li>
 *   <li>煮る: ↑↓ で火加減を保つ。浮いた灰汁をクリック</li>
 *   <li>味付け: 縮む輪が的に重なった時に Space</li>
 * </ul>
 */
public class CookScreen extends MmmoScreen {

    public static final int W = 320, H = 214;
    private static final int LEFT_X = 10, AREA_Y = 50, LEFT_W = 76, AREA_H = 108, MAIN_X = 94, MAIN_W = 216;
    private static final int BUTTON_Y = 186, BUTTON_H = 18;
    private static final int RESULT_WAIT = 200, QUIT_CONFIRM = 60;
    /** 具の大きさ。 */
    private static final int PIECE_W = 28, PIECE_H = 18;

    private final ForgeStartPayload start;
    private final CookGame game;
    private final List<Integer> log = new ArrayList<>();
    private final ItemStack item;
    private boolean sent;
    private int waitTicks, quitWarn;
    private ForgeResultPayload result;
    private int resultAge;
    // 演出
    private final Random fx = new Random();
    private final List<float[]> puffs = new ArrayList<>();   // x, y, vx, vy, life, kind(0 湯気・1 煙・2 黒煙・3 振った粒・4 泡・5 跳ねる油), 色
    private final List<Pop> pops = new ArrayList<>();
    private boolean[] wasBurnt;
    private int lastSpills, lastSkimmed, lastHitSeen = -100, flameAnim;

    private record Pop(int x, int[] y, Component text, int color, int[] life) {}

    private MmmoButton lastButton, plateButton, upButton, downButton, seasonButton;

    private CookScreen(ForgeStartPayload start) {
        super(Component.translatable("mmmo.cook.title", start.item().getHoverName()), W, H);
        this.start = start;
        this.game = new CookGame(start.setup());
        this.item = start.item();
        this.wasBurnt = new boolean[game.n];
    }

    public static void open(ForgeStartPayload p) {
        Minecraft.getInstance().setScreen(new CookScreen(p));
    }

    public static void result(ForgeResultPayload p) {
        if (Minecraft.getInstance().screen instanceof CookScreen s && s.start.session() == p.session()) {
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
        plateButton = upButton = downButton = seasonButton = null;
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
        if (game.stage == CookGame.COOK) {
            // 火加減(左の列)
            int fx0 = panel.x() + LEFT_X + 4;
            upButton = add(fx0, panel.y() + AREA_Y + AREA_H - 40, 32, 16, Component.literal("▲"), () -> in(CookGame.IN_FLAME_UP, 0));
            downButton = add(fx0 + 36, panel.y() + AREA_Y + AREA_H - 40, 32, 16, Component.literal("▼"), () -> in(CookGame.IN_FLAME_DOWN, 0));
            if (game.pan()) {
                bx = button(bx, y, 74, Component.translatable("mmmo.cook.toss"), () -> in(CookGame.IN_TOSS, 0));
                bx = button(bx, y, 74, Component.translatable("mmmo.cook.plate"), () -> in(CookGame.IN_PLATE, 0));
                plateButton = lastButton;
            }
        } else if (game.stage == CookGame.SEASON) {
            bx = button(bx, y, 96, Component.translatable("mmmo.cook.shake"), () -> in(CookGame.IN_SEASON, 0));
            seasonButton = lastButton;
        }
        int right = panel.x() + W - 10;
        button(right - 50, y, 50, Component.translatable("mmmo.forge.quit_button"), this::askQuit);
        button(right - 50 - 4 - 74, y, 74, Component.translatable("mmmo.forge.auto"), this::auto);
    }

    private MmmoButton add(int x, int y, int w, int h, Component text, Runnable r) {
        return addRenderableWidget(new MmmoButton(x, y, w, h, text, r));
    }

    private int button(int x, int y, int w, Component text, Runnable r) {
        lastButton = add(x, y, w, BUTTON_H, text, r);
        return x + w + 4;
    }

    // ---- 入力

    private void in(int type, int arg) {
        if (sent || game.stage == CookGame.DONE) return;
        int before = game.stage, flame = game.flame;
        boolean[] airBefore = new boolean[game.n];
        for (int i = 0; i < game.n; i++) airBefore[i] = game.air[i] > 0;
        log.add(ForgeGame.pack(game.time, type, arg));
        game.input(type, arg);
        switch (type) {
            case CookGame.IN_FLAME_UP, CookGame.IN_FLAME_DOWN -> {
                if (game.flame != flame) {
                    flameAnim = 6;
                    sound(game.flame > flame ? SoundEvents.FIRECHARGE_USE : SoundEvents.FIRE_EXTINGUISH, 1.6F, 0.15F);
                }
            }
            case CookGame.IN_FLIP -> {
                if (arg >= 0 && arg < game.n && !airBefore[arg] && game.air[arg] > 0) sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.3F, 0.5F);
            }
            case CookGame.IN_TOSS -> sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 0.35F);
            case CookGame.IN_LIFT -> {
                if (arg >= 0 && arg < game.n && game.lifted[arg]) {
                    sound(SoundEvents.ITEM_PICKUP, 1.0F, 0.5F);
                    reveal(arg);
                }
            }
            case CookGame.IN_PLATE -> {
                sound(SoundEvents.ITEM_PICKUP, 0.8F, 0.6F);
                for (int i = 0; i < game.n; i++) if (!game.lifted[i]) reveal(i);
            }
            default -> {}
        }
        afterChange();
        if (game.stage != before) rebuild();
        checkDone();
    }

    /** 皿へ上げた時、両面の焼き色を札で見せる。 */
    private void reveal(int i) {
        int[] c = pieceCenter(i);
        int s = (int) Math.round((game.sideScore(game.side[i][0]) + game.sideScore(game.side[i][1])) * 50);
        int color = game.burnt(i) ? 0xE03020 : s >= 85 ? 0xF0C040 : s >= 60 ? 0xF2E6CC : 0xC8BCA0;
        Component t = game.burnt(i) ? Component.translatable("mmmo.cook.pop.burnt") : s >= 85 ? Component.literal("Just") : Component.literal(s + "");
        pops.add(new Pop(c[0], new int[] {c[1] + 10}, t, color, new int[] {14}));   // 皿の下から少しだけ上がる(案内の帯に掛からない)
    }

    /** 状態の変わり目の演出(焦げ・灰汁取り・吹きこぼれ・味付けの判定)。 */
    private void afterChange() {
        if (game.pan()) {
            for (int i = 0; i < game.n; i++) {
                if (game.burnt(i) && !wasBurnt[i]) {
                    sound(SoundEvents.FIRE_EXTINGUISH, 0.8F, 0.4F);
                    int[] c = pieceCenter(i);
                    pops.add(new Pop(c[0], new int[] {c[1] - 14}, Component.translatable("mmmo.cook.pop.burnt"), 0xE03020, new int[] {24}));
                }
                wasBurnt[i] = game.burnt(i);
            }
        } else {
            if (game.skimmed != lastSkimmed) {
                sound(SoundEvents.BOTTLE_FILL, 1.3F, 0.45F);
                lastSkimmed = game.skimmed;
            }
            if (game.spills != lastSpills) {
                sound(SoundEvents.LAVA_EXTINGUISH, 1.2F, 0.6F);
                pops.add(new Pop(potCx(), new int[] {potTop() - 6}, Component.translatable("mmmo.cook.pop.spill"), 0xE03020, new int[] {30}));
                for (int k = 0; k < 20; k++) puff(potCx() + fx.nextInt(80) - 40, potTop(), 0);
                lastSpills = game.spills;
            }
        }
        if (game.lastHitTime != lastHitSeen) {
            lastHitSeen = game.lastHitTime;
            int h = game.lastHit;
            String[] keys = {"mmmo.cook.hit.miss", "mmmo.cook.hit.ok", "mmmo.cook.hit.good", "mmmo.cook.hit.just"};
            int[] colors = {0xE03020, 0xC8BCA0, 0xF2E6CC, 0xF0C040};
            int hh = Math.max(0, Math.min(3, h));
            pops.add(new Pop(dishCx(), new int[] {dishCy() - 30}, Component.translatable(keys[hh]), colors[hh], new int[] {26}));
            if (hh == 3) sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.6F, 0.45F);
            else if (hh == 2) sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4F, 0.4F);
            else if (hh == 1) sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.2F, 0.4F);
            else sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, 0.5F);
            int spice = Math.max(0, Math.min(2, countHits() - 1));
            int[] spiceColor = {0xF4F4F8, 0x5AA040, 0xF0C050};
            if (hh > 0) for (int k = 0; k < 6 + hh * 4; k++) puff(dishCx() + fx.nextInt(30) - 15, dishCy() - 26, 3, spiceColor[spice]);
        }
    }

    /** 判定の付いた拍の数。 */
    private int countHits() {
        int c = 0;
        for (int h : game.beatHit) if (h >= 0) c++;
        return Math.max(1, c);
    }

    private void checkDone() {
        if (game.stage == CookGame.DONE && !sent) {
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
        if (super.mouseClicked(mx, my, button)) return true;
        if (sent || game.stage != CookGame.COOK) return false;
        if (game.pan()) {
            int i = pieceAt(mx, my);
            if (i >= 0 && !game.lifted[i]) {
                in(button == 1 ? CookGame.IN_LIFT : CookGame.IN_FLIP, i);
                return true;
            }
        } else if (button == 0) {
            int k = scumAt(mx, my);
            if (k >= 0) {
                in(CookGame.IN_SKIM, k);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (!sent && game.stage == CookGame.COOK && sy != 0) {
            in(sy > 0 ? CookGame.IN_FLAME_UP : CookGame.IN_FLAME_DOWN, 0);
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
                case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> {
                    in(CookGame.IN_FLAME_UP, 0);
                    return true;
                }
                case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> {
                    in(CookGame.IN_FLAME_DOWN, 0);
                    return true;
                }
                case GLFW.GLFW_KEY_SPACE -> {
                    if (game.stage == CookGame.SEASON) in(CookGame.IN_SEASON, 0);
                    else if (game.pan()) in(CookGame.IN_TOSS, 0);
                    return true;
                }
                case GLFW.GLFW_KEY_F -> {
                    in(CookGame.IN_PLATE, 0);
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
        if (flameAnim > 0) flameAnim--;
        if (result != null) resultAge++;
        if (!sent && game.stage != CookGame.DONE) {
            int before = game.stage;
            double tempBefore = game.temp;
            game.tick();
            tickAmbient(tempBefore);
            afterChange();
            if (game.stage != before) rebuild();
            checkDone();
        } else if (sent && result == null) {
            waitTicks++;
        }
        for (float[] p : puffs) {
            p[0] += p[2];
            p[1] += p[3];
            if (p[5] == 3 || p[5] == 5) p[3] += p[5] == 5 ? 0.4F : 0.12F;   // 粒と油は落ちる
            else p[2] *= 0.96F;
            p[4]--;
        }
        puffs.removeIf(p -> p[4] <= 0);
        if (puffs.size() > 300) puffs.subList(0, puffs.size() - 300).clear();
        pops.removeIf(pp -> --pp.life()[0] <= 0);
        for (Pop pp : pops) pp.y()[0]--;
    }

    /** 焼ける音・煙・泡(下の面の焼け具合は煙で読む)。 */
    private void tickAmbient(double tempBefore) {
        if (game.stage != CookGame.COOK) return;
        if (game.pan()) {
            if (game.panHeat > 0.45 && fx.nextFloat() < game.panHeat * 0.6) {   // 跳ねる油
                int i = fx.nextInt(game.n);
                if (!game.lifted[i] && game.air[i] == 0) {
                    int[] c = pieceCenter(i);
                    puff(c[0] + (fx.nextBoolean() ? -1 : 1) * (pieceW() / 2 + 1), c[1] + fx.nextInt(PIECE_H) - PIECE_H / 2, 5);
                }
            }
            if (game.time % 8 == 0 && game.panHeat > 0.2) sound(SoundEvents.CAMPFIRE_CRACKLE, 1.4F + (float) game.panHeat * 0.3F, (float) Math.min(0.5, game.panHeat * 0.35));
            for (int i = 0; i < game.n; i++) {
                if (game.lifted[i] || game.air[i] > 0) continue;
                double dn = game.side[i][game.down[i]];
                int[] c = pieceCenter(i);
                int every = dn >= CookGame.SEAR_BURN ? 1 : dn >= 85 ? 2 : dn >= 60 ? 4 : dn >= 35 ? 9 : 0;
                if (every > 0 && game.time % every == 0) puff(c[0] + fx.nextInt(pieceW()) - pieceW() / 2, c[1] - PIECE_H / 2, dn >= CookGame.SEAR_BURN ? 2 : dn >= 85 ? 1 : 0);
            }
        } else {
            boolean boil = game.temp >= CookGame.BOIL;
            if (game.time % (boil ? 3 : game.temp >= CookGame.SIMMER_LO ? 6 : 14) == 0) puff(potCx() + fx.nextInt(90) - 45, potTop() + 8, 4);
            if (game.time % 10 == 0 && game.temp >= CookGame.SIMMER_LO) sound(boil ? SoundEvents.LAVA_POP : SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, boil ? 1.0F : 1.6F, boil ? 0.3F : 0.15F);
            if (game.time % 4 == 0 && game.temp >= 70) puff(potCx() + fx.nextInt(70) - 35, potTop() - 2, 0);
            for (int a : CookGame.ADD_AT) {
                if (game.potTicks == a) {
                    sound(SoundEvents.PLAYER_SPLASH, 1.3F, 0.35F);
                    pops.add(new Pop(potCx(), new int[] {potTop() - 6}, Component.translatable("mmmo.cook.pop.add"), 0xF2E6CC, new int[] {30}));
                }
            }
        }
    }

    // ---- 描画

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int px = panel.x(), py = panel.y();
        if (!item.isEmpty()) g.renderItem(item, px + 8, py + 2);
        drawStages(g, px, py);
        drawHint(g, px, py);
        int sx = px + 8, sy = py + AREA_Y;
        UiDraw.inset(g, new com.mmmo.ui.UiLayout.Rect(sx, sy, MinigameArt.SCENE_W + 4, AREA_H));
        MinigameArt.blit(g, MinigameArt.KITCHEN_SCENE, sx + 2, sy + 2, MinigameArt.SCENE_W, MinigameArt.SCENE_H);
        if (game.stage == CookGame.SEASON || game.stage == CookGame.DONE && game.seasonStart >= 0 && result == null) {
            drawLeft(g, px, py);
            drawSeason(g, px, py);
        } else {
            drawLeft(g, px, py);
            if (game.pan()) drawPan(g, px, py, mouseX, mouseY, partialTick);
            else drawPot(g, px, py, mouseX, mouseY);
        }
        for (float[] p : puffs) {
            int kind = (int) p[5];
            float life = p[4];
            switch (kind) {
                case 0 -> MinigameArt.puff(g, p[0], p[1], 3 + (26 - life) * 0.3F, 0xF0F0F6, Math.min(0.45F, life / 30F));
                case 1 -> MinigameArt.puff(g, p[0], p[1], 3 + (26 - life) * 0.35F, 0x8A8A90, Math.min(0.6F, life / 22F));
                case 2 -> MinigameArt.puff(g, p[0], p[1], 3 + (26 - life) * 0.4F, 0x241C1C, Math.min(0.8F, life / 18F));
                case 3 -> {
                    g.fill((int) p[0], (int) p[1] + 1, (int) p[0] + 1, (int) p[1] + 2, 0x80403020);
                    g.fill((int) p[0], (int) p[1], (int) p[0] + 1, (int) p[1] + 1, 0xFF000000 | (int) p[6]);
                }
                case 4 -> {   // 泡: 小さな輪
                    int x = (int) p[0], y = (int) p[1];
                    g.fill(x - 1, y, x + 2, y + 1, 0xC0FFF4D8);
                    g.fill(x, y - 1, x + 1, y + 2, 0xC0FFF4D8);
                }
                default -> g.fill((int) p[0], (int) p[1], (int) p[0] + 1, (int) p[1] + 1, Math.min(255, (int) life * 50) << 24 | 0xFFF8E0);
            }
        }
        for (Pop pp : pops) UiDraw.textCentered(g, font, pp.text(), pp.x(), pp.y()[0], (Math.min(255, pp.life()[0] * 24) << 24) | pp.color());
        if (result != null) drawResult(g, px, py);
        else if (sent) drawWaiting(g, px, py);
        if (quitWarn > 0) UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.quit_warn"), panel.centerX(), py + BUTTON_Y - 10, 0xFFB0300C);
    }

    private void drawStages(GuiGraphics g, int px, int py) {
        String[] keys = {game.pan() ? "mmmo.cook.stage.pan" : "mmmo.cook.stage.pot", "mmmo.cook.stage.season"};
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
        if (game.stage == CookGame.SEASON) return new Hint(Component.translatable("mmmo.cook.hint.season"), false, false, seasonButton);
        if (game.pan()) {
            for (int i = 0; i < game.n; i++) {
                if (!game.lifted[i] && game.air[i] == 0 && game.side[i][game.down[i]] >= 88) return new Hint(Component.translatable("mmmo.cook.hint.smoke"), false, true, null);
            }
            if (game.panHeat < 0.35 && game.flame < 2) return new Hint(Component.translatable("mmmo.cook.hint.heat_up"), false, false, upButton);
            boolean allTop = true;
            for (int i = 0; i < game.n; i++) if (!game.lifted[i] && Math.abs(game.side[i][1 - game.down[i]] - CookGame.SEAR_IDEAL) > game.band()) allTop = false;
            if (allTop) return new Hint(Component.translatable("mmmo.cook.hint.lift"), false, false, plateButton);
            return new Hint(Component.translatable("mmmo.cook.hint.flip"), false, false, null);
        }
        if (game.temp >= CookGame.BOIL) return new Hint(Component.translatable("mmmo.cook.hint.boil"), false, true, downButton);
        if (game.temp > CookGame.SIMMER_HI) return new Hint(Component.translatable("mmmo.cook.hint.hot"), false, true, downButton);
        for (int k = 0; k < CookGame.SCUM; k++) if (game.scumUp(k)) return new Hint(Component.translatable("mmmo.cook.hint.skim"), true, false, null);
        if (game.temp < CookGame.SIMMER_LO) return new Hint(Component.translatable("mmmo.cook.hint.cold"), false, false, upButton);
        return new Hint(Component.translatable("mmmo.cook.hint.simmer"), false, false, null);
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

    /** 左の列: 鍋の熱(焼く)か温度計(煮る)と、火の段。 */
    private void drawLeft(GuiGraphics g, int px, int py) {
        int x = px + LEFT_X, y = py + AREA_Y;
        UiDraw.inset(g, new com.mmmo.ui.UiLayout.Rect(x, y, LEFT_W, AREA_H));
        // 物差し
        int gx = x + 6, gy = y + 6, gw = 9, gh = AREA_H - 52;
        g.fill(gx - 1, gy - 1, gx + gw + 1, gy + gh + 1, 0xFF2A1A0C);
        for (int k = 0; k < gh; k++) {
            double t = 1 - (double) k / (gh - 1);
            g.fill(gx, gy + k, gx + gw, gy + k + 1, 0xFF000000 | lerp(0x3A5AA8, 0xE84A1E, t));
        }
        double v;
        if (game.pan()) {
            v = game.panHeat / CookGame.PAN_HEAT[CookGame.FLAME_MAX];
        } else {
            v = (game.temp - 20) / (115 - 20);
            int lo = gy + (int) Math.round((gh - 1) * (1 - (CookGame.SIMMER_LO - 20) / 95.0));
            int hi = gy + (int) Math.round((gh - 1) * (1 - (CookGame.SIMMER_HI - 20) / 95.0));
            int boil = gy + (int) Math.round((gh - 1) * (1 - (CookGame.BOIL - 20) / 95.0));
            g.fill(gx + gw + 2, hi, gx + gw + 4, lo, 0xFF40C040);
            g.fill(gx - 3, boil, gx + gw + 3, boil + 1, 0xFFE03020);
        }
        int my = gy + (int) Math.round((gh - 1) * (1 - Mth.clamp(v, 0, 1)));
        g.fill(gx + gw + 5, my - 1, gx + gw + 10, my + 2, 0xFFFFFFFF);
        Component label = game.pan() ? Component.translatable("mmmo.cook.pan_heat") : Component.literal(Math.round(game.temp) + "°");
        UiDraw.text(g, font, label, gx + gw + 12, my - 4, UiTheme.TEXT);
        // 火の段(炎の数)
        int fy = y + AREA_H - 22;
        for (int k = 0; k < CookGame.FLAME_MAX; k++) {
            int cx = x + 14 + k * 18;
            boolean on = game.flame > k;
            int hgt = on ? 10 + (flameAnim > 0 ? 2 : 0) + ((game.time + k * 3) / 3 % 2) : 4;
            g.fill(cx, fy + 14 - hgt, cx + 8, fy + 14, on ? 0xFFF08A20 : 0xFF6A5A4A);
            if (on) g.fill(cx + 2, fy + 14 - hgt + 3, cx + 6, fy + 14, 0xFFFFE15A);
        }
        String[] names = {"mmmo.cook.flame.off", "mmmo.cook.flame.low", "mmmo.cook.flame.mid", "mmmo.cook.flame.high"};
        UiDraw.textCentered(g, font, Component.translatable(names[game.flame]), x + LEFT_W / 2, y + AREA_H + 2, UiTheme.TEXT);
    }

    // ---- 焼く

    private int panCx() {
        return panel.x() + MAIN_X + MAIN_W / 2 - 16;
    }

    /** 具の幅(多いと細く。鍋の中に収める)。 */
    private int pieceW() {
        return Math.min(PIECE_W, (150 - (game.n - 1) * 3) / game.n);
    }

    private int panCy() {
        return panel.y() + AREA_Y + AREA_H / 2 + 4;
    }

    private int[] pieceCenter(int i) {
        int n = game.n, gap = 3, pw = pieceW(), total = n * pw + (n - 1) * gap;
        if (game.lifted != null && game.lifted[i]) {   // 板(上の段)
            int x = panel.x() + MAIN_X + 10 + i * 22;
            return new int[] {x + 10, panel.y() + AREA_Y + 13};
        }
        return new int[] {panCx() - total / 2 + i * (pw + gap) + pw / 2, panCy()};
    }

    private int pieceAt(double mx, double my) {
        for (int i = 0; i < game.n; i++) {
            if (game.lifted[i]) continue;
            int[] c = pieceCenter(i);
            if (Math.abs(mx - c[0]) <= pieceW() / 2 + 1 && Math.abs(my - c[1]) <= PIECE_H / 2 + 6) return i;
        }
        return -1;
    }

    /** 焼く: 板・五徳と炎・フライパン(熱の照り返し)・具(上の面の焼き色・宙を舞う)。 */
    private void drawPan(GuiGraphics g, int px, int py, int mx, int my, float pt) {
        int x0 = px + MAIN_X, y0 = py + AREA_Y;
        int boardW = Math.max(MinigameArt.BOARD_W, 22 * game.n + 12);
        MinigameArt.blit(g, MinigameArt.BOARD, x0 + 4, y0 + 4, boardW, MinigameArt.BOARD_H, 0, 0, MinigameArt.BOARD_W, MinigameArt.BOARD_H, MinigameArt.BOARD_W, MinigameArt.BOARD_H);
        int cx = panCx(), cy = panCy();
        int panX = cx - MinigameArt.PAN_CX, panY = cy - MinigameArt.PAN_CY;
        // 五徳と炎(鍋の縁からのぞく)
        MinigameArt.blit(g, MinigameArt.BURNER, cx - MinigameArt.BURNER_W / 2, panY + MinigameArt.PAN_H - 8, MinigameArt.BURNER_W, MinigameArt.BURNER_H);
        drawFlames(g, cx, panY + MinigameArt.PAN_H - 2, 150);
        MinigameArt.blit(g, MinigameArt.PAN, panX, panY, MinigameArt.PAN_W, MinigameArt.PAN_H);
        MinigameArt.glow(g, cx, cy, 72, 26, 0xFF5A1A, (float) (game.panHeat / CookGame.PAN_HEAT[CookGame.FLAME_MAX]) * 0.35F);
        int hover = pieceAt(mx, my);
        int pw = pieceW();
        for (int i = 0; i < game.n; i++) {
            int[] c = pieceCenter(i);
            int top = 1 - game.down[i];
            if (game.lifted[i]) {
                drawPiece(g, c[0] - 9, c[1] - 6, 18, 12, game.side[i][top], false);
                continue;
            }
            int lift = 0;
            float squash = 1F;
            int total = game.air[i] > CookGame.FLIP_AIR ? CookGame.TOSS_AIR : CookGame.FLIP_AIR;
            if (game.air[i] > 0) {
                float t = 1F - (game.air[i] - pt) / total;
                lift = (int) Math.round(Math.sin(Math.PI * Mth.clamp(t, 0, 1)) * (total == CookGame.TOSS_AIR ? 30 : 18));
                squash = Math.abs(Mth.cos((float) Math.PI * Mth.clamp(t, 0, 1)));
                g.fill(c[0] - pw / 2 + 2, c[1] + 2, c[0] + pw / 2 - 2, c[1] + PIECE_H / 2, 0x50000000);   // 影
            }
            int h = Math.max(2, Math.round(PIECE_H * squash));
            double shown = game.side[i][top];
            if (game.air[i] > total / 2) shown = game.side[i][1 - top];
            drawPiece(g, c[0] - pw / 2, c[1] - h / 2 - lift, pw, h, shown, hover == i);
            // 上の面の焼き色の目盛り(金の印 = ちょうど良い)
            int bx = c[0] - pw / 2, by = c[1] + PIECE_H / 2 + 3, bw = pw;
            g.fill(bx - 1, by - 1, bx + bw + 1, by + 4, 0xC0140C08);
            g.fill(bx, by, bx + (int) Math.round(bw * Mth.clamp(game.side[i][top] / CookGame.SEAR_BURN, 0, 1)), by + 3, 0xFF000000 | searColor(game.side[i][top]));
            int lo = bx + (int) Math.round(bw * (CookGame.SEAR_IDEAL - game.band()) / CookGame.SEAR_BURN);
            int hi = bx + (int) Math.round(bw * (CookGame.SEAR_IDEAL + game.band()) / CookGame.SEAR_BURN);
            g.fill(lo, by - 2, hi, by - 1, 0xFFFFD050);
        }
        UiDraw.text(g, font, Component.translatable("mmmo.cook.plate_area"), x0 + 8 + boardW, y0 + 10, UiTheme.TEXT);
    }

    /** 五徳の炎(火の段で大きさが変わる。3 こまを揺らす)。 */
    private void drawFlames(GuiGraphics g, int cx, int baseY, int width) {
        if (game.flame == 0) return;
        float scale = 0.45F + 0.28F * game.flame;
        int count = 7;
        for (int k = 0; k < count; k++) {
            int fxp = cx - width / 2 + k * width / (count - 1);
            int frame = (game.time / 2 + k) % 3;
            int w = Math.round(MinigameArt.FLAME_W * scale), h = Math.round(MinigameArt.FLAME_H * scale);
            MinigameArt.blit(g, MinigameArt.FLAME, fxp - w / 2, baseY - h, w, h, frame * MinigameArt.FLAME_W, 0, MinigameArt.FLAME_W, MinigameArt.FLAME_H, MinigameArt.FLAME_W * 3, MinigameArt.FLAME_H);
            MinigameArt.glow(g, fxp, baseY - h / 2F, 8, 8, 0xFF8A20, 0.25F + 0.1F * game.flame);
        }
    }

    private void drawPiece(GuiGraphics g, int x, int y, int w, int h, double sear, boolean hover) {
        MinigameArt.tinted(g, MinigameArt.PIECE, x, y, w, h, 0, 0, MinigameArt.PIECE_W, MinigameArt.PIECE_H, MinigameArt.PIECE_W, MinigameArt.PIECE_H, searColor(sear), 1F);
        if (sear >= 50 && h > 6) for (int k = 0; k < 3; k++) {   // 焼き目(斜めの筋)
            int sx = x + 4 + k * (w - 8) / 3;
            for (int d = 0; d < h - 4; d++) g.fill(sx + d / 3, y + 2 + d, sx + d / 3 + 1, y + 3 + d, (int) Math.min(120, (sear - 50) * 4) << 24 | 0x1A0E08);
        }
        if (hover) {
            g.fill(x - 1, y - 1, x + w + 1, y, 0xFFF0C040);
            g.fill(x - 1, y + h, x + w + 1, y + h + 1, 0xFFF0C040);
            g.fill(x - 1, y - 1, x, y + h + 1, 0xFFF0C040);
            g.fill(x + w, y - 1, x + w + 1, y + h + 1, 0xFFF0C040);
        }
    }

    /** 焼き色: 生(桃色)→ 白っぽい → 金色(ちょうど良い)→ 茶 → 焦げ(黒)。 */
    public static int searColor(double v) {
        double[] at = {0, 35, 60, 70, 82, 100, 130};
        int[] col = {0xE09090, 0xE0C0A0, 0xD8A050, 0xC8862E, 0x8A5420, 0x3A2214, 0x161010};
        double h = Mth.clamp(v, 0, 130);
        for (int k = 1; k < at.length; k++) if (h <= at[k]) return lerp(col[k - 1], col[k], (h - at[k - 1]) / (at[k] - at[k - 1]));
        return col[col.length - 1];
    }

    // ---- 煮る

    private int potCx() {
        return panel.x() + MAIN_X + MAIN_W / 2;
    }

    private int potTop() {
        return panel.y() + AREA_Y + 32;
    }

    private int[] scumPos(int k) {
        return new int[] {potCx() - 52 + (int) Math.round(104 * game.scumX[k]), potTop() - 6 + (int) Math.round(12 * game.scumY[k])};
    }

    private int scumAt(double mx, double my) {
        for (int k = 0; k < CookGame.SCUM; k++) {
            if (!game.scumUp(k)) continue;
            int[] p = scumPos(k);
            if (Math.abs(mx - p[0]) <= 9 && Math.abs(my - p[1]) <= 7) return k;
        }
        return -1;
    }

    /** 煮る: 五徳と炎・汁(温度で揺れ、泡)・鍋・灰汁・吹きこぼれ。 */
    private void drawPot(GuiGraphics g, int px, int py, int mx, int my) {
        int x0 = px + MAIN_X, y0 = py + AREA_Y;
        int cx = potCx(), top = potTop();
        int potX = cx - MinigameArt.POT_W / 2, potY = top - MinigameArt.POT_MOUTH_Y;
        MinigameArt.blit(g, MinigameArt.BURNER, cx - MinigameArt.BURNER_W / 2, potY + MinigameArt.POT_H - 6, MinigameArt.BURNER_W, MinigameArt.BURNER_H);
        drawFlames(g, cx, potY + MinigameArt.POT_H, 110);
        // 汁の面(温度で色・揺れ。左上が光る)
        int soup = lerp(0xB88A40, 0xD8A858, Mth.clamp((game.temp - 60) / 40, 0, 1));
        int rx = 67, ry = 11;
        for (int dy = -ry; dy <= ry; dy++) {
            int half = (int) Math.round(rx * Math.sqrt(1 - (double) dy * dy / (ry * ry)));
            int wob = game.temp >= CookGame.SIMMER_LO ? (int) Math.round(Math.sin((game.time + dy) * 0.6) * (game.temp >= CookGame.BOIL ? 1.5 : 0.7)) : 0;
            double shadeK = 0.8 + 0.25 * (1 - (dy + ry) / (2.0 * ry));
            g.fill(cx - half + wob, top + dy, cx + half + wob, top + dy + 1, 0xFF000000 | darken(soup, Math.min(1.1, shadeK)));
        }
        g.fill(cx - 40, top - 6, cx - 10, top - 5, 0x50FFFFFF);
        MinigameArt.blit(g, MinigameArt.POT, potX, potY, MinigameArt.POT_W, MinigameArt.POT_H);
        MinigameArt.glow(g, cx, potY + MinigameArt.POT_H, 70, 10, 0xFF7A20, 0.15F * game.flame);
        // 吹きこぼれの泡(溜まると縁を越える)
        if (game.spill > 0) {
            float rise = (float) (game.spill / CookGame.SPILL_TICKS);
            for (int k = -64; k <= 64; k += 8) MinigameArt.puff(g, cx + k, top - 12 - rise * 6 + (k / 8 % 2 == 0 ? 2 : 0), 4 + rise * 3, 0xF8F4EC, 0.5F + 0.4F * rise);
        }
        // 灰汁
        int hover = scumAt(mx, my);
        for (int k = 0; k < CookGame.SCUM; k++) {
            if (!game.scumUp(k)) continue;
            int[] p = scumPos(k);
            int age = game.time - game.scumAt[k];
            float life = 1F - (float) age / CookGame.SCUM_LIFE;
            int w = Math.round(MinigameArt.SCUM_W * (0.7F + 0.3F * life)), h = Math.round(MinigameArt.SCUM_H * (0.7F + 0.3F * life));
            MinigameArt.tinted(g, MinigameArt.SCUM, p[0] - w / 2, p[1] - h / 2, w, h, 0, 0, MinigameArt.SCUM_W, MinigameArt.SCUM_H, MinigameArt.SCUM_W, MinigameArt.SCUM_H, 0xFFFFFF, 0.35F + 0.65F * life);
            if (hover == k) {
                g.fill(p[0] - w / 2 - 1, p[1] - h / 2 - 2, p[0] + w / 2 + 1, p[1] - h / 2 - 1, 0xFFF0C040);
                g.fill(p[0] - w / 2 - 1, p[1] + h / 2 + 1, p[0] + w / 2 + 1, p[1] + h / 2 + 2, 0xFFF0C040);
            }
        }
        Component skim = Component.translatable("mmmo.cook.skim_count", game.skimmed, game.scumNext);
        UiDraw.text(g, font, skim, x0 + MAIN_W - 6 - font.width(skim), y0 + 4, UiTheme.TEXT);
    }

    // ---- 味付け

    private int dishCx() {
        return panel.x() + MAIN_X + MAIN_W / 2;
    }

    private int dishCy() {
        return panel.y() + AREA_Y + AREA_H / 2 + 6;
    }

    private void drawSeason(GuiGraphics g, int px, int py) {
        int x0 = px + MAIN_X, y0 = py + AREA_Y;
        int cx = dishCx(), cy = dishCy();
        g.fill(x0 + 2, y0 + 2, x0 + MAIN_W - 2, y0 + AREA_H - 2, 0x30000000);
        MinigameArt.blit(g, MinigameArt.PLATE, cx - MinigameArt.PLATE_SIZE / 2, cy - MinigameArt.PLATE_SIZE / 2, MinigameArt.PLATE_SIZE, MinigameArt.PLATE_SIZE);
        if (!item.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(cx - 16, cy - 16, 0);
            g.pose().scale(2F, 2F, 1F);
            g.renderItem(item, 0, 0);
            g.pose().popPose();
        }
        // 的(金の輪)と縮む輪
        ring(g, cx, cy, 17, 0xFF6A4A10);
        ring(g, cx, cy, 16, 0xFFF0C040);
        int t = game.time - game.seasonStart;
        for (int k = 0; k < CookGame.BEATS; k++) {
            if (game.beatHit[k] >= 0) continue;
            int left = game.beatAt[k] - t;
            if (left > CookGame.RING_TICKS || left < -game.okWindow()) continue;
            int r = 16 + (int) Math.round(44.0 * left / CookGame.RING_TICKS);
            ring(g, cx, cy, Math.max(4, r) + 1, 0xFF3A2A1A);
            ring(g, cx, cy, Math.max(4, r), Math.abs(left) <= CookGame.JUST ? 0xFFFFFFFF : 0xFFFFE8B0);
            if (Math.abs(left) <= CookGame.GOOD) MinigameArt.glow(g, cx, cy, 30, 30, 0xFFD050, 0.5F);
        }
        // 3 つの味(塩・香草・油)と判定
        String[] spice = {"mmmo.cook.spice.salt", "mmmo.cook.spice.herb", "mmmo.cook.spice.oil"};
        String[] mark = {"✕", "△", "○", "◎"};
        for (int k = 0; k < CookGame.BEATS; k++) {
            int sy = y0 + 18 + k * 24;
            UiDraw.text(g, font, Component.translatable(spice[k]), x0 + 8, sy, UiTheme.TEXT);
            if (game.beatHit[k] >= 0) UiDraw.text(g, font, Component.literal(mark[game.beatHit[k]]), x0 + 8, sy + 10, game.beatHit[k] == 3 ? 0xFFC08A10 : UiTheme.TEXT_DIM);
        }
        if (game.extra > 0) UiDraw.text(g, font, Component.translatable("mmmo.cook.salty", game.extra), x0 + MAIN_W - 60, y0 + 8, 0xFFB0300C);
    }

    private static void circle(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.round(Math.sqrt(r * r - dy * dy));
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
        }
    }

    private static void ring(GuiGraphics g, int cx, int cy, int r, int color) {
        int n = Math.max(16, r * 4);
        for (int k = 0; k < n; k++) {
            double a = Math.PI * 2 * k / n;
            int x = cx + (int) Math.round(Math.cos(a) * r), y = cy + (int) Math.round(Math.sin(a) * r);
            g.fill(x, y, x + 2, y + 2, color);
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
        if (game.stage == CookGame.DONE) {
            parts.add(Component.translatable(game.pan() ? "mmmo.cook.part.pan" : "mmmo.cook.part.pot", Math.round(game.cookScore() * 100)));
            parts.add(Component.translatable("mmmo.cook.part.season", Math.round(game.seasonScore() * 100)));
            if (game.pan() && game.burntCount() > 0) parts.add(Component.translatable("mmmo.cook.result.burnt", game.burntCount()));
            if (!game.pan() && game.spills > 0) parts.add(Component.translatable("mmmo.cook.result.spills", game.spills));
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

    private void puff(int x, int y, int kind) {
        puff(x, y, kind, kind == 3 ? 0xF0F0F4 : 0xFFFFFF);
    }

    private void puff(int x, int y, int kind, int color) {
        float vx = (fx.nextFloat() - 0.5F) * (kind == 3 ? 1.2F : kind == 5 ? 2.4F : 0.6F);
        float vy = kind == 3 ? 0.2F + fx.nextFloat() : kind == 5 ? -1.2F - fx.nextFloat() : -0.4F - fx.nextFloat() * (kind == 2 ? 1.0F : 0.6F);
        int life = kind == 3 ? 14 : kind == 4 ? 8 : kind == 5 ? 5 : 16 + fx.nextInt(10);
        puffs.add(new float[] {x, y, vx, vy, life, kind, color});
    }

    private static int lerp(int a, int b, double t) {
        t = Mth.clamp(t, 0, 1);
        int r = (int) Math.round(Mth.lerp(t, a >> 16 & 0xFF, b >> 16 & 0xFF));
        int gr = (int) Math.round(Mth.lerp(t, a >> 8 & 0xFF, b >> 8 & 0xFF));
        int bl = (int) Math.round(Mth.lerp(t, a & 0xFF, b & 0xFF));
        return r << 16 | gr << 8 | bl;
    }

    /** 色を k 倍(1 より大きいと明るく)。 */
    private static int darken(int rgb, double k) {
        int r = (int) Math.min(255, Math.round((rgb >> 16 & 0xFF) * k));
        int g = (int) Math.min(255, Math.round((rgb >> 8 & 0xFF) * k));
        int b = (int) Math.min(255, Math.round((rgb & 0xFF) * k));
        return r << 16 | g << 8 | b;
    }

    private static void sound(SoundEvent s, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }
}
