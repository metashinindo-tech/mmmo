package com.mmmo.client.diegesis;

import com.mmmo.client.ui.CookStage;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiText;
import com.mmmo.craft.diegesis.CookStations;
import com.mmmo.craft.forge.CookGame;
import com.mmmo.craft.forge.ForgeActionPayload;
import com.mmmo.craft.forge.ForgeGame;
import com.mmmo.craft.forge.ForgeResultPayload;
import com.mmmo.craft.forge.ForgeStartPayload;
import com.mmmo.craft.forge.Forging;
import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.DiegesisParticles;
import com.pockyl.diegesis.api.client.NodeView;
import com.pockyl.diegesis.api.client.ScreenOverlay;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.api.scene.Visual;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFW;

/**
 * 料理の台の 3D の場面(Diegesis。任意)。中身は 2D の CookScreen と同じ {@link CookGame} を手元で回し、入力の記録を
 * 今まで通り {@link ForgeActionPayload#FINISH} で送る(点はサーバーが再生して付ける)。場面の配置は tools/gen_diegesis_cook.py と揃える。
 * 具: 左クリック = 裏返す・右クリック = まな板へ上げる。火: つまみのクリック(左 強く・右 弱く)・ホイール・W/S・↑/↓。
 * Space = あおる(味付けでは振る)、F = 残りを盛る、Esc = やめる(2 回)・終わった後は戻る。2026-12-12。
 */
final class CookBehavior implements StationBehavior, CookStage.Sink {

    // ---- 場面の配置(tools/gen_diegesis_cook.py)
    private static final float PAN_X = 9.5F, PAN_Y = 17F, PAN_Z = 9F;
    private static final float PIECE_T = 0.35F, PAN_FLOOR = 0.6F;
    private static final float PIECE_Y = PAN_Y + PAN_FLOOR + PIECE_T;      // 具の置き場の y(場面の pos)
    private static final float PIECE_SIZE = 2.6F, PAN_ROW = 10.8F, BOARD_ROW = 12F;   // 具の絵(4 切れの時)・鍋とまな板に並ぶ幅
    private static final float BOARD_X = 2.2F, BOARD_TOP = 16.8F, BOARD_Z = 8F;
    private static final float PLATE_TOP = 17.4F;
    private static final float POT_INNER = 6.4F;                           // 灰汁の散る広さ(汁の面)
    private static final int MAX_PIECES = 6;
    private static final float SOUP_Y = 22.05F;

    // ---- 見た目の数
    // 具の絵: 生肉(minecraft:item/beef)は焼けるほど茶へ、焼き肉(cooked_beef)へ替わり、焦げに向けて暗く
    private static final double COOKED_AT = 45, DARK_FROM = 75;
    private static final int RAW_BROWN = 0xFFC08068, BURNT = 0xFF3A2C24;
    private static final int SOUP_START = 0xFFB4C4CC, SOUP_DONE = 0xFFC88A3C;
    private static final int[] SPICE_COLOR = {0xFFF4F4F8, 0xFF5AA040, 0xFFF0C050};
    private static final int QUIT_CONFIRM = 60, RESULT_WAIT = 200;
    private static final int TOSS_HOP = 5, FLIP_HOP = 3;
    private static final int BTN_W = 86, BTN_H = 16;

    private final StationView view;
    private ForgeStartPayload start;
    private CookGame game;
    private final List<Integer> log = new ArrayList<>();
    private boolean sent, backSent;
    private ForgeResultPayload result;
    private int quitWarn, resultAge, waitTicks;
    private int[] angle;               // 具の巻き(度。裏返すごとに 180)
    private int[] airSeen;
    private boolean[] wasBurnt, onBoard;
    private int boardCount, lastSkimmed, lastSpills, lastHitSeen = -100, lastPotTicks, seenStage = -1;
    private boolean[] scumShown;
    private final List<Pop> pops = new ArrayList<>();
    private final List<Btn> buttons = new ArrayList<>();
    /** 遊び方の札を閉じて始めたか(閉じるまで時間は進まない)。 */
    private boolean begun;
    private int age;
    private String outlined;

    private record Pop(Vec3 at, Component text, int color, int[] life) {}

    private record Btn(int x, int y, int w, int h, Component text, Runnable run) {
        boolean in(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    CookBehavior(StationView view) {
        this.view = view;
    }

    // ---- 始まりと終わり

    @Override
    public void onOpen(StationView v) {
        take();
        v.showOverlay(new Hud());
    }

    private void take() {
        if (start != null) return;
        ForgeStartPayload p = CookStage.take(this, com.mmmo.craft.CraftLine.COOKING);
        if (p == null) return;
        start = p;
        game = new CookGame(p.setup());
        angle = new int[game.n];
        airSeen = new int[game.n];
        wasBurnt = new boolean[game.n];
        onBoard = new boolean[game.n];
        scumShown = new boolean[CookGame.SCUM];
        for (int i = 0; i < game.n; i++) angle[i] = 180 * game.down[i];
        layout();
    }

    @Override
    public int session() {
        return start == null ? -1 : start.session();
    }

    @Override
    public void onClose(StationView v) {
        if (start != null) {
            if (result != null && !backSent) send(ForgeActionPayload.BACK);
            else if (!sent && result == null) send(ForgeActionPayload.QUIT);
        }
        CookStage.release(this);
    }

    @Override
    public void result(ForgeResultPayload p) {
        result = p;
        resultAge = 0;
        int g = p.grade();
        if (g >= 3) sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 0.6F);
        else if (g == 2) sound(SoundEvents.PLAYER_LEVELUP, 1.2F, 0.4F);
        else sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F, 0.5F);
        view.spawnParticles(DiegesisParticles.GLINT, "plate", g >= 2 ? 24 : 8, 0);
    }

    private void send(int kind) {
        PacketDistributor.sendToServer(new ForgeActionPayload(start.session(), kind, kind == ForgeActionPayload.FINISH ? List.copyOf(log) : List.of(), kind == ForgeActionPayload.FINISH ? game.time : 0));
        if (kind == ForgeActionPayload.BACK) backSent = true;
    }

    private boolean running() {
        return start != null && !sent && result == null && game.stage != CookGame.DONE;
    }

    // ---- 入力

    private void in(int type, int arg) {
        if (!running() || !begun) return;
        int flame = game.flame;
        boolean[] lift = game.lifted.clone();
        log.add(ForgeGame.pack(game.time, type, arg));
        game.input(type, arg);
        switch (type) {
            case CookGame.IN_FLAME_UP, CookGame.IN_FLAME_DOWN -> {
                if (game.flame != flame) sound(game.flame > flame ? SoundEvents.FIRECHARGE_USE : SoundEvents.FIRE_EXTINGUISH, 1.6F, 0.15F);
            }
            case CookGame.IN_TOSS -> sound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F, 0.35F);
            case CookGame.IN_LIFT, CookGame.IN_PLATE -> {
                boolean any = false;
                for (int i = 0; i < game.n; i++) {
                    if (game.lifted[i] && !lift[i]) {
                        reveal(i);
                        any = true;
                    }
                }
                if (any) sound(SoundEvents.ITEM_PICKUP, 1.0F, 0.5F);
            }
            case CookGame.IN_SKIM -> {
                if (arg >= 0 && arg < CookGame.SCUM && game.scumGone[arg]) {
                    view.node("scum_" + arg).ifPresent(n -> n.setVisible(false));
                    scumShown[arg] = false;
                    view.spawnParticles(DiegesisParticles.BUBBLE_POP, "pot", 3, 0);
                }
            }
            case CookGame.IN_SEASON -> {
                int k = Math.max(0, Math.min(2, countHits()));
                view.spawnParticles(DiegesisParticles.DUST, "plate", 14, SPICE_COLOR[k]);
            }
            default -> {}
        }
        afterChange();
        checkDone();
    }

    @Override
    public void onEvent(StationView v, SceneEvent e) {
        if (!(e instanceof SceneEvent.Click c)) return;
        if (result != null) {
            back();
            return;
        }
        if (!begun) {
            begin();
            return;
        }
        if (!running()) return;
        String id = c.node();
        if (id.equals("knob")) {
            in(c.button() == 1 ? CookGame.IN_FLAME_DOWN : CookGame.IN_FLAME_UP, 0);
        } else if (id.startsWith("piece_") && game.stage == CookGame.COOK) {
            int i = parse(id.substring(6));
            if (i >= 0 && i < game.n && !game.lifted[i]) in(c.button() == 1 ? CookGame.IN_LIFT : CookGame.IN_FLIP, i);
        } else if (id.startsWith("scum_") && game.stage == CookGame.COOK) {
            int k = parse(id.substring(5));
            if (k >= 0) in(CookGame.IN_SKIM, k);
        } else if (id.equals("pan") && game.stage == CookGame.COOK) {
            in(CookGame.IN_TOSS, 0);
        } else if (id.equals("board") && game.stage == CookGame.COOK) {
            in(CookGame.IN_PLATE, 0);
        } else if (id.equals("plate") && game.stage == CookGame.SEASON) {
            in(CookGame.IN_SEASON, 0);
        }
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    @Override
    public boolean onScroll(StationView v, String node, double amount) {
        if (!running() || game.stage != CookGame.COOK || amount == 0) return false;
        in(amount > 0 ? CookGame.IN_FLAME_UP : CookGame.IN_FLAME_DOWN, 0);
        return true;
    }

    @Override
    public boolean onKey(StationView v, int key, int scan, int mods) {
        if (start == null) return false;
        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_E) {
            if (result != null) {
                back();
                return false;
            }
            if (sent) return waitTicks <= RESULT_WAIT;    // 判定を待つ間は出ない(届かない時は出てよい)
            if (quitWarn > 0) {
                send(ForgeActionPayload.QUIT);
                sent = true;
                return false;
            }
            quitWarn = QUIT_CONFIRM;
            return true;
        }
        if (!running()) return false;
        if (!begun) {
            if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) begin();
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> in(CookGame.IN_FLAME_UP, 0);
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> in(CookGame.IN_FLAME_DOWN, 0);
            case GLFW.GLFW_KEY_SPACE -> {
                if (game.stage == CookGame.SEASON) in(CookGame.IN_SEASON, 0);
                else if (game.pan()) in(CookGame.IN_TOSS, 0);
            }
            case GLFW.GLFW_KEY_F -> in(CookGame.IN_PLATE, 0);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void back() {
        if (!backSent) send(ForgeActionPayload.BACK);
    }

    private void auto() {
        if (!running()) return;
        sent = true;
        send(ForgeActionPayload.AUTO);
    }

    private void askQuit() {
        if (quitWarn > 0) {
            if (running()) send(ForgeActionPayload.QUIT);
            sent = true;
            return;
        }
        quitWarn = QUIT_CONFIRM;
    }

    private void checkDone() {
        if (game.stage == CookGame.DONE && !sent) {
            sent = true;
            send(ForgeActionPayload.FINISH);
        }
    }

    // ---- 時間

    @Override
    public void tick(StationView v) {
        take();
        if (start == null) return;
        if (quitWarn > 0) quitWarn--;
        if (result != null) resultAge++;
        age++;
        if (running() && begun) {
            game.tick();
            afterChange();
            checkDone();
        } else if (sent && result == null) {
            waitTicks++;
        }
        sync();
        outline();
        pops.removeIf(p -> --p.life()[0] <= 0);
    }

    private void begin() {
        if (begun || start == null) return;
        begun = true;
        sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.2F, 0.4F);
    }

    /** 今さわる物の縁取り(矢印と同じ物)。 */
    private void outline() {
        StationGuide.Pointer p = begun && running() ? pointer() : null;
        String id = p == null || p.node().equals("pan") || p.node().equals("pot") ? null : p.node();   // 待つ時は縁取らない
        if (java.util.Objects.equals(id, outlined)) return;
        if (outlined != null) node(outlined).ifPresent(n -> n.setOutlined(false));
        if (id != null) node(id).ifPresent(n -> n.setOutlined(true));
        outlined = id;
    }

    /** 次にすること(案内の矢印)。無ければ null。 */
    private StationGuide.Pointer pointer() {
        if (game.stage == CookGame.SEASON) return at("plate", PAN_X, PLATE_TOP + 1.5F, PAN_Z, "mmmo.cook3d.do.shake", false);
        if (game.stage != CookGame.COOK) return null;
        if (game.pan()) {
            for (int i = 0; i < game.n; i++) {
                if (!game.lifted[i] && game.air[i] == 0 && game.side[i][game.down[i]] >= 88) {
                    boolean topDone = game.side[i][1 - game.down[i]] >= CookGame.SEAR_IDEAL - game.band();
                    return at("piece_" + i, pieceX(i), PIECE_Y + 3F, PAN_Z, topDone ? "mmmo.cook3d.do.lift_now" : "mmmo.cook3d.do.flip_now", true);
                }
            }
            if (game.panHeat < 0.35 && game.flame < 2) return at("knob", 14.3F, 17.5F, 1.6F, "mmmo.cook3d.do.heat_up", false);
            for (int i = 0; i < game.n; i++) {
                if (game.lifted[i] || game.air[i] > 0) continue;
                double down = game.side[i][game.down[i]], top = game.side[i][1 - game.down[i]];
                double lo = CookGame.SEAR_IDEAL - game.band();
                if (down >= lo && top >= lo) return at("piece_" + i, pieceX(i), PIECE_Y + 3F, PAN_Z, "mmmo.cook3d.do.lift", false);
                if (down >= lo && top < lo) return at("piece_" + i, pieceX(i), PIECE_Y + 3F, PAN_Z, "mmmo.cook3d.do.flip", false);
            }
            return at("pan", PAN_X, PIECE_Y + 3F, PAN_Z, "mmmo.cook3d.do.wait_pan", false);
        }
        if (game.temp >= CookGame.SIMMER_HI) return at("knob", 14.3F, 17.5F, 1.6F, "mmmo.cook3d.do.heat_down", game.temp >= CookGame.BOIL);
        for (int k = 0; k < CookGame.SCUM; k++) {
            if (game.scumUp(k)) {
                float x = PAN_X + (float) (0.5 - game.scumX[k]) * POT_INNER, z = PAN_Z + (float) (game.scumY[k] - 0.5) * POT_INNER;
                return at("scum_" + k, x, SOUP_Y + 1F, z, "mmmo.cook3d.do.skim", false);
            }
        }
        if (game.temp < CookGame.SIMMER_LO) return at("knob", 14.3F, 17.5F, 1.6F, "mmmo.cook3d.do.heat_up", false);
        return at("pot", PAN_X, SOUP_Y + 2F, PAN_Z, "mmmo.cook3d.do.wait_pot", false);
    }

    private StationGuide.Pointer at(String node, float x, float y, float z, String key, boolean warn) {
        Optional<Vector2f> s = screen(view.toWorld(x, y, z));
        return s.map(v -> new StationGuide.Pointer(node, v.x, v.y, Component.translatable(key), warn)).orElse(new StationGuide.Pointer(node, -100, -100, Component.translatable(key), warn));
    }

    /** 札(焼け具合・Just など)を場面の点の上に出す。 */
    private void pop(Vec3 at, Component text, int color, int life) {
        pops.add(new Pop(at, text, color, new int[] {life}));
    }

    private void reveal(int i) {
        int s = (int) Math.round((game.sideScore(game.side[i][0]) + game.sideScore(game.side[i][1])) * 50);
        int color = game.burnt(i) ? 0xE03020 : s >= 85 ? 0xF0C040 : s >= 60 ? 0xF2E6CC : 0xC8BCA0;
        Component t = game.burnt(i) ? Component.translatable("mmmo.cook.pop.burnt") : s >= 85 ? Component.literal("Just") : Component.literal(s + "");
        pop(view.toWorld(pieceX(i), PIECE_Y + 2, PAN_Z), t, color, 30);
    }

    private int countHits() {
        int c = 0;
        for (int h : game.beatHit) if (h >= 0) c++;
        return c;
    }

    private void afterChange() {
        if (game.pan()) {
            for (int i = 0; i < game.n; i++) {
                if (game.burnt(i) && !wasBurnt[i]) {
                    sound(SoundEvents.FIRE_EXTINGUISH, 0.8F, 0.4F);
                    pop(view.toWorld(pieceX(i), PIECE_Y + 2, PAN_Z), Component.translatable("mmmo.cook.pop.burnt"), 0xE03020, 24);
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
                view.node("pot").ifPresent(n -> n.shake(0.5F, 0.6F));
                view.spawnParticles(DiegesisParticles.SPLASH, "pot", 24, 0);
                pop(view.toWorld(PAN_X, SOUP_Y + 3, PAN_Z), Component.translatable("mmmo.cook.pop.spill"), 0xE03020, 30);
                lastSpills = game.spills;
            }
            for (int at : CookGame.ADD_AT) {
                if (lastPotTicks < at && game.potTicks >= at) {
                    view.spawnParticles(DiegesisParticles.SPLASH, "pot", 12, 0);
                    view.node("pot").ifPresent(n -> n.ripple(0F, 0F, 1F));
                    sound(SoundEvents.GENERIC_SPLASH, 1.3F, 0.3F);
                    pop(view.toWorld(PAN_X, SOUP_Y + 3, PAN_Z), Component.translatable("mmmo.cook.pop.add"), 0xF2E6CC, 26);
                }
            }
            lastPotTicks = game.potTicks;
        }
        if (game.lastHitTime != lastHitSeen) {
            lastHitSeen = game.lastHitTime;
            int hh = Math.max(0, Math.min(3, game.lastHit));
            String[] keys = {"mmmo.cook.hit.miss", "mmmo.cook.hit.ok", "mmmo.cook.hit.good", "mmmo.cook.hit.just"};
            int[] colors = {0xE03020, 0xC8BCA0, 0xF2E6CC, 0xF0C040};
            pop(view.toWorld(PAN_X, PLATE_TOP + 4, PAN_Z), Component.translatable(keys[hh]), colors[hh], 26);
            if (hh == 3) sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.6F, 0.45F);
            else if (hh == 2) sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4F, 0.4F);
            else if (hh == 1) sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.2F, 0.4F);
            else sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, 0.5F);
        }
    }

    // ---- 場面の部品を状態に合わせる

    private float gap() {
        return Math.min(PIECE_SIZE + 0.2F, PAN_ROW / game.n);
    }

    private float pieceX(int i) {
        return PAN_X + ((game.n - 1) / 2F - i) * gap();    // 0 番が画面の左(+X)
    }

    private Optional<NodeView> node(String id) {
        return view.node(id);
    }

    /** 回の始まりの並べ方。 */
    private void layout() {
        boolean pan = game.pan();
        node("pan").ifPresent(n -> n.setVisible(pan));
        node("board").ifPresent(n -> n.setVisible(pan));
        node("sizzle").ifPresent(n -> n.setVisible(pan));
        node("pot").ifPresent(n -> n.setVisible(!pan));
        node("steam").ifPresent(n -> n.setVisible(!pan));
        node("plate").ifPresent(n -> n.setVisible(false));
        node("dish").ifPresent(n -> {
            n.setVisible(false);
            n.setVisual(Visual.ofItem(start.item().getItem()));
        });
        for (int i = 0; i < MAX_PIECES; i++) {
            final int k = i;
            boolean on = pan && i < game.n;
            node("piece_" + i).ifPresent(n -> {
                n.setVisible(on);
                if (on) {
                    n.moveTo(pieceX(k) - PAN_X, 0F, 0F, 0F);
                    n.rotateTo(0F, 0F, angle[k], 0F);
                    n.scaleTo(Math.min(1F, gap() / (PIECE_SIZE + 0.2F)), 0F);
                }
            });
            node("smoke_" + i).ifPresent(n -> {
                n.setVisible(on);
                if (on) n.moveTo(pieceX(k) - PAN_X, 0F, 0F, 0F);
            });
        }
        for (int k = 0; k < CookGame.SCUM; k++) node("scum_" + k).ifPresent(n -> n.setVisible(false));
        node("pot").ifPresent(n -> n.setLiquidColor(SOUP_START));
    }

    private void sync() {
        boolean pan = game.pan();
        // 火
        node("flame").ifPresent(n -> {
            n.setEmitRate(game.flame * 14F);
            n.setLight(game.flame == 0 ? 0 : 6 + game.flame * 3);
        });
        node("knob").ifPresent(n -> n.rotateTo(0F, 135F - game.flame * 90F, 0F, 0.12F));
        if (seenStage != game.stage) {
            stageChanged(seenStage, game.stage);
            seenStage = game.stage;
        }
        if (pan) syncPan();
        else syncPot();
    }

    private void stageChanged(int from, int to) {
        if (to != CookGame.SEASON && to != CookGame.DONE || from < 0) return;
        if (from != CookGame.COOK) return;
        node("pan").ifPresent(n -> n.setVisible(false));
        node("pot").ifPresent(n -> n.setVisible(false));
        node("sizzle").ifPresent(n -> n.setVisible(false));
        node("steam").ifPresent(n -> n.setVisible(false));
        node("plate").ifPresent(n -> n.setVisible(true));
        for (int k = 0; k < CookGame.SCUM; k++) node("scum_" + k).ifPresent(n -> n.setVisible(false));
        if (game.pan()) {
            for (int i = 0; i < game.n; i++) {
                final int k = i;
                node("piece_" + i).ifPresent(n -> {
                    n.hopTo(pieceX(k) - PAN_X, PLATE_TOP + PIECE_T - PIECE_Y, 0F, 4F, 0.45F);
                    n.rotateTo(0F, 0F, angle[k], 0.45F);
                });
                node("smoke_" + i).ifPresent(n -> n.setEmitRate(0F));
            }
        } else {
            node("dish").ifPresent(n -> n.setVisible(true));
        }
        node("flame").ifPresent(n -> n.setEmitRate(0F));
        sound(SoundEvents.ITEM_PICKUP, 0.8F, 0.6F);
    }

    private void syncPan() {
        if (game.stage != CookGame.COOK) return;
        node("pan").ifPresent(n -> n.setTint(lerp(0xFFFFFFFF, 0xFFFFB494, (float) Math.min(1, game.panHeat / CookGame.PAN_HEAT[3]))));
        int inPan = 0;
        for (int i = 0; i < game.n; i++) {
            Optional<NodeView> pn = node("piece_" + i);
            if (pn.isEmpty()) continue;
            NodeView n = pn.get();
            // 宙へ(裏返す・あおる)
            if (game.air[i] > 0 && airSeen[i] == 0) {
                if (180 * game.down[i] != Math.floorMod(angle[i], 360)) angle[i] += 180;
                boolean toss = game.air[i] > CookGame.FLIP_AIR;
                n.hopTo(pieceX(i) - PAN_X, 0F, 0F, toss ? TOSS_HOP : FLIP_HOP, game.air[i] / 20F);
                n.rotateTo(0F, 0F, angle[i], game.air[i] / 20F);
                if (!toss) sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.3F, 0.5F);
            }
            if (game.air[i] == 0 && airSeen[i] > 0) {
                sound(SoundEvents.FIRE_AMBIENT, 1.8F, 0.25F);
                view.spawnParticles(DiegesisParticles.SPARK, "piece_" + i, 4, 0xFFF0D070);
            }
            airSeen[i] = game.air[i];
            // まな板へ
            if (game.lifted[i] && !onBoard[i]) {
                onBoard[i] = true;
                float z = BOARD_Z + (boardCount - (game.n - 1) / 2F) * Math.min(PIECE_SIZE + 0.2F, BOARD_ROW / game.n);
                boardCount++;
                n.hopTo(BOARD_X - PAN_X, BOARD_TOP + PIECE_T - PIECE_Y, z - PAN_Z, 4F, 0.4F);
                n.rotateTo(0F, 90F, angle[i], 0.4F);
            }
            if (!game.lifted[i]) inPan++;
            // 見た目は上の面の焼け具合(下の面は煙で読む)
            look(i, game.side[i][1 - game.down[i]]);
            // 煙は下の面の焼け具合
            double v = game.lifted[i] || game.air[i] > 0 ? 0 : game.side[i][game.down[i]];
            node("smoke_" + i).ifPresent(s -> s.setEmitRate(v < 50 ? 0F : (float) Math.min(24, (v - 50) * 0.45)));
        }
        final float heat = (float) game.panHeat;
        final int left = inPan;
        node("sizzle").ifPresent(n -> n.setEmitRate(left == 0 ? 0F : heat * 9F));
    }

    private void syncPot() {
        if (game.stage != CookGame.COOK) return;
        double t = game.temp;
        node("pot").ifPresent(n -> {
            n.setAgitation((float) Mth.clamp((t - 60) / 45, 0.02, 1.0));
            n.setEmitRate(t < 80 ? 0F : (float) ((t - 80) * 1.2));
            n.setLiquidColor(lerp(SOUP_START, SOUP_DONE, Math.min(1F, game.potTicks / (float) CookGame.POT_TICKS)));
        });
        node("steam").ifPresent(n -> n.setEmitRate(t < 65 ? 0F : (float) Math.min(30, (t - 65) * 0.6)));
        if (t >= CookGame.BOIL && game.time % 3 == 0) view.spawnParticles(DiegesisParticles.SPLASH, "pot", 2, 0);
        for (int k = 0; k < CookGame.SCUM; k++) {
            boolean up = game.scumUp(k);
            if (up == scumShown[k]) continue;
            scumShown[k] = up;
            final int kk = k;
            node("scum_" + k).ifPresent(n -> {
                n.setVisible(up);
                if (up) {
                    n.moveTo((float) (0.5 - game.scumX[kk]) * POT_INNER, 0F, (float) (game.scumY[kk] - 0.5) * POT_INNER, 0F);
                    n.scaleTo(1F, 0.25F);
                }
            });
            if (!up && !game.scumGone[k]) view.spawnParticles(DiegesisParticles.BUBBLE_POP, "pot", 2, 0);   // 沈んだ
        }
    }

    /** 具の絵: 生肉と焼き肉を替え、色を掛ける。 */
    private void look(int i, double v) {
        boolean cooked = v >= COOKED_AT;
        node("piece_" + i + "_raw").ifPresent(n -> {
            n.setVisible(!cooked);
            n.setTint(lerp(0xFFFFFFFF, RAW_BROWN, (float) (v / COOKED_AT)));
        });
        node("piece_" + i + "_ck").ifPresent(n -> {
            n.setVisible(cooked);
            n.setTint(v <= DARK_FROM ? 0xFFFFFFFF : lerp(0xFFFFFFFF, BURNT, (float) ((v - DARK_FROM) / (CookGame.SEAR_BURN - DARK_FROM))));
        });
    }

    private static int lerp(int a, int b, float t) {
        t = Mth.clamp(t, 0F, 1F);
        int out = 0;
        for (int s = 0; s <= 24; s += 8) {
            int ca = (a >> s) & 0xFF, cb = (b >> s) & 0xFF;
            out |= Math.round(ca + (cb - ca) * t) << s;
        }
        return out;
    }

    private static void sound(SoundEvent s, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }

    private static Optional<Vector2f> screen(Vec3 world) {
        return DiegesisClient.toScreen(world);
    }

    // ---- 画面の上の札(案内・火・熱・ボタン・結果)

    private final class Hud implements ScreenOverlay {

        @Override
        public boolean beside() {
            return true;
        }

        @Override
        public boolean contains(double x, double y) {
            if (start != null && !begun && running()) return true;   // 遊び方の札
            for (Btn b : buttons) if (b.in(x, y)) return true;
            return false;
        }

        @Override
        public boolean mouseClicked(double x, double y, int button) {
            if (start != null && !begun && running()) {
                begin();
                return true;
            }
            for (Btn b : List.copyOf(buttons)) {
                if (b.in(x, y)) {
                    sound(SoundEvents.UI_BUTTON_CLICK.value(), 1F, 0.4F);
                    b.run().run();
                    return true;
                }
            }
            return false;
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float partial) {
            buttons.clear();
            if (start == null) return;
            Font font = Minecraft.getInstance().font;
            int sw = g.guiWidth(), sh = g.guiHeight();
            drawTop(g, font, sw);
            drawLeft(g, font);
            if (game.stage == CookGame.COOK && game.pan()) drawMeters(g);
            if (game.stage == CookGame.SEASON) drawRings(g);
            for (Pop p : pops) {
                screen(p.at()).ifPresent(s -> UiDraw.textCentered(g, font, p.text(), Math.round(s.x), Math.round(s.y) - (30 - p.life()[0]) / 2,
                        (Math.min(255, p.life()[0] * 24) << 24) | p.color()));
            }
            if (result != null) drawResult(g, font, sw, sh);
            else if (sent) UiDraw.textCentered(g, font, Component.translatable(waitTicks > RESULT_WAIT ? "mmmo.forge.lost" : "mmmo.forge.judging"), sw / 2, sh / 2, 0xFFF2E6CC);
            else drawButtons(g, font, sw, sh, mx, my);
            if (begun && running()) {
                StationGuide.Pointer p = pointer();
                if (p != null && p.x() > -50) StationGuide.pointer(g, font, p, age);
            }
            if (!begun && running()) {
                String k = game.pan() ? "pan" : "pot";
                StationGuide.card(g, font, sw, sh, Component.translatable("mmmo.cook3d.goal.title." + k),
                        List.of(Component.translatable("mmmo.cook3d.goal." + k + ".1"), Component.translatable("mmmo.cook3d.goal." + k + ".2"),
                                Component.translatable("mmmo.cook3d.goal.season")), age);
            }
            if (quitWarn > 0) UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.quit_warn"), sw / 2, sh - BTN_H - 24, 0xFFFF6040);
        }

        private void drawTop(GuiGraphics g, Font font, int sw) {
            if (result != null) return;
            String[] keys = {game.pan() ? "mmmo.cook.stage.pan" : "mmmo.cook.stage.pot", "mmmo.cook.stage.season"};
            int w = 74, gap = 6, x = sw / 2 - (2 * w + gap) / 2, y = 6;
            for (int k = 0; k < 2; k++) {
                boolean now = game.stage == k, past = game.stage > k;
                g.fill(x, y, x + w, y + 12, now ? 0xE08A2E14 : past ? 0xC06E5A3A : 0x90302820);
                Component label = Component.literal((k + 1) + " ").append(Component.translatable(keys[k]));
                UiDraw.textCentered(g, font, label, x + w / 2, y + 2, now || past ? 0xFFF2E6CC : 0xFFA89880);
                x += w + gap;
            }
            if (sent) return;
            Hint h = hint();
            boolean blink = (game.time / 5) % 2 == 0;
            int bg = h.now() ? (blink ? 0xD02E7A1E : 0xD03E9A2E) : h.warn() ? (blink ? 0xD09A2A14 : 0xD0B83A1E) : 0xB05A3A20;
            int bw = Math.min(360, sw - 16);
            g.fill(sw / 2 - bw / 2, y + 16, sw / 2 + bw / 2, y + 29, bg);
            String text = (h.now() || h.warn() ? "▶ " : "") + h.text().getString();
            UiDraw.textCentered(g, font, Component.literal(UiText.fit(font, text, bw - 12)), sw / 2, y + 19, 0xFFFFF6DC);
        }

        private void drawLeft(GuiGraphics g, Font font) {
            if (result != null) return;
            int x = 8, y = 48, w = 100;
            g.fill(x - 4, y - 4, x + w + 4, y + 96, 0x90000000);
            if (game.stage == CookGame.SEASON) {
                String[] spice = {"mmmo.cook.spice.salt", "mmmo.cook.spice.herb", "mmmo.cook.spice.oil"};
                String[] mark = {"✕", "△", "○", "◎"};
                for (int k = 0; k < CookGame.BEATS; k++) {
                    int sy = y + k * 22;
                    UiDraw.text(g, font, Component.translatable(spice[k]), x, sy, 0xFFF2E6CC);
                    if (game.beatHit[k] >= 0) UiDraw.text(g, font, Component.literal(mark[game.beatHit[k]]), x + 40, sy, game.beatHit[k] == 3 ? 0xFFF0C040 : 0xFFC8BCA0);
                }
                if (game.extra > 0) UiDraw.text(g, font, Component.translatable("mmmo.cook.salty", game.extra), x, y + 70, 0xFFFF6040);
                return;
            }
            String[] fk = {"mmmo.cook.flame.off", "mmmo.cook.flame.low", "mmmo.cook.flame.mid", "mmmo.cook.flame.high"};
            UiDraw.text(g, font, Component.translatable(fk[game.flame]), x, y, 0xFFF0C040);
            for (int k = 0; k < CookGame.FLAME_MAX; k++) g.fill(x + 54 + k * 12, y, x + 64 + k * 12, y + 8, k < game.flame ? 0xFFE8701C : 0xFF4A3A2A);
            UiDraw.text(g, font, Component.translatable("mmmo.cook3d.flame_keys"), x, y + 12, 0xFFA89880);
            int gy = y + 30, gh = 10;
            if (game.pan()) {
                UiDraw.text(g, font, Component.translatable("mmmo.cook.pan_heat"), x, gy, 0xFFF2E6CC);
                double f = Mth.clamp(game.panHeat / CookGame.PAN_HEAT[3], 0, 1);
                g.fill(x, gy + 12, x + w, gy + 12 + gh, 0xFF2A2018);
                g.fill(x, gy + 12, x + (int) Math.round(w * f), gy + 12 + gh, lerp(0xFFE0A040, 0xFFE03018, (float) f));
            } else {
                double lo = 40, hi = 112;
                int band0 = (int) Math.round(w * (CookGame.SIMMER_LO - lo) / (hi - lo)), band1 = (int) Math.round(w * (CookGame.SIMMER_HI - lo) / (hi - lo));
                int boil = (int) Math.round(w * (CookGame.BOIL - lo) / (hi - lo));
                int now = (int) Math.round(w * Mth.clamp((game.temp - lo) / (hi - lo), 0, 1));
                UiDraw.text(g, font, Component.literal(Math.round(game.temp) + "°"), x, gy, 0xFFF2E6CC);
                g.fill(x, gy + 12, x + w, gy + 12 + gh, 0xFF2A2018);
                g.fill(x + band0, gy + 12, x + band1, gy + 12 + gh, 0xFF3E9A2E);
                g.fill(x + boil, gy + 10, x + boil + 1, gy + 14 + gh, 0xFFE03020);
                g.fill(x + now - 1, gy + 9, x + now + 2, gy + 15 + gh, 0xFFFFF6DC);
                UiDraw.text(g, font, Component.translatable("mmmo.cook.skim_count", game.skimmed, game.scumNext), x, gy + 28, 0xFFC8BCA0);
            }
        }

        /** 具の上に、上の面の焼け具合(下の面は煙で読む)。 */
        private void drawMeters(GuiGraphics g) {
            for (int i = 0; i < game.n; i++) {
                if (game.lifted[i]) continue;
                final int k = i;
                screen(view.toWorld(pieceX(i), PIECE_Y + 1.6F, PAN_Z)).ifPresent(s -> {
                    int cx = Math.round(s.x), cy = Math.round(s.y), w = 22;
                    double v = game.side[k][1 - game.down[k]];
                    double lo = CookGame.SEAR_IDEAL - game.band(), hi = CookGame.SEAR_IDEAL + game.band();
                    g.fill(cx - w / 2 - 1, cy - 1, cx + w / 2 + 1, cy + 4, 0xC0000000);
                    g.fill(cx - w / 2 + (int) Math.round(w * lo / CookGame.SEAR_BURN), cy, cx - w / 2 + (int) Math.round(w * hi / CookGame.SEAR_BURN), cy + 3, 0xFF3E9A2E);
                    int f = (int) Math.round(w * Mth.clamp(v / CookGame.SEAR_BURN, 0, 1));
                    g.fill(cx - w / 2 + f - 1, cy - 1, cx - w / 2 + f + 1, cy + 4, game.burnt(k) ? 0xFFE03020 : 0xFFFFF6DC);
                });
            }
        }

        /** 味付け: 皿の上で縮む輪と金の的。 */
        private void drawRings(GuiGraphics g) {
            Optional<Vector2f> c = screen(view.toWorld(PAN_X, PLATE_TOP + 0.5F, PAN_Z));
            if (c.isEmpty()) return;
            int cx = Math.round(c.get().x), cy = Math.round(c.get().y);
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
            }
        }

        private void drawButtons(GuiGraphics g, Font font, int sw, int sh, int mx, int my) {
            List<Btn> row = new ArrayList<>();
            int y = sh - BTN_H - 6;
            if (game.stage == CookGame.COOK && game.pan()) {
                row.add(new Btn(0, y, BTN_W, BTN_H, Component.translatable("mmmo.cook.toss"), () -> in(CookGame.IN_TOSS, 0)));
                row.add(new Btn(0, y, BTN_W, BTN_H, Component.translatable("mmmo.cook.plate"), () -> in(CookGame.IN_PLATE, 0)));
            } else if (game.stage == CookGame.SEASON) {
                row.add(new Btn(0, y, BTN_W, BTN_H, Component.translatable("mmmo.cook.shake"), () -> in(CookGame.IN_SEASON, 0)));
            }
            row.add(new Btn(0, y, BTN_W, BTN_H, Component.translatable("mmmo.forge.auto"), CookBehavior.this::auto));
            row.add(new Btn(0, y, 56, BTN_H, Component.translatable("mmmo.forge.quit_button"), CookBehavior.this::askQuit));
            int total = -4;
            for (Btn b : row) total += b.w() + 4;
            int x = sw / 2 - total / 2;
            for (Btn b : row) {
                Btn placed = new Btn(x, y, b.w(), b.h(), b.text(), b.run());
                buttons.add(placed);
                boolean hover = placed.in(mx, my);
                g.fill(x, y, x + b.w(), y + b.h(), 0xFF2A1A0C);
                g.fill(x + 1, y + 1, x + b.w() - 1, y + b.h() - 1, hover ? 0xFF8A5A2E : 0xFF6A4424);
                UiDraw.textCentered(g, font, Component.literal(UiText.fit(font, b.text().getString(), b.w() - 6)), x + b.w() / 2, y + 4, 0xFFF2E6CC);
                x += b.w() + 4;
            }
        }

        private void drawResult(GuiGraphics g, Font font, int sw, int sh) {
            int w = 200, h = 120, x = sw / 2 - w / 2, y = sh / 2 - h / 2 - 20;
            g.fill(x, y, x + w, y + h, 0xF0100A06);
            g.fill(x, y, x + w, y + 1, 0xFFF0C040);
            g.fill(x, y + h - 1, x + w, y + h, 0xFFF0C040);
            int grade = result.grade();
            if (grade < 0) {
                UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.lost"), sw / 2, y + 50, 0xFFF2E6CC);
            } else {
                int[] colors = {0xFFB8B0A0, 0xFFF2E6CC, 0xFF7ED8F0, 0xFFF0C040};
                float pop = Math.min(1F, resultAge / 6F);
                float scale = 1F + 2F * (1F - (1F - pop) * (1F - pop)) + (grade == 3 ? 0.15F * Mth.sin(resultAge * 0.25F) : 0F);
                Component gl = Component.translatable(Forging.gradeKey(grade));
                g.pose().pushPose();
                g.pose().translate(sw / 2F, y + 20, 0);
                g.pose().scale(scale, scale, 1F);
                g.drawString(font, gl, -font.width(gl) / 2, -4, colors[grade], true);
                g.pose().popPose();
                UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.result.score", result.score()), sw / 2, y + 38, 0xFFF2E6CC);
                int ly = y + 52;
                if (game.stage == CookGame.DONE) {
                    List<Component> parts = new ArrayList<>();
                    parts.add(Component.translatable(game.pan() ? "mmmo.cook.part.pan" : "mmmo.cook.part.pot", Math.round(game.cookScore() * 100)));
                    parts.add(Component.translatable("mmmo.cook.part.season", Math.round(game.seasonScore() * 100)));
                    if (game.pan() && game.burntCount() > 0) parts.add(Component.translatable("mmmo.cook.result.burnt", game.burntCount()));
                    if (!game.pan() && game.spills > 0) parts.add(Component.translatable("mmmo.cook.result.spills", game.spills));
                    for (Component c : parts) {
                        UiDraw.textCentered(g, font, c, sw / 2, ly, 0xFFC8BCA0);
                        ly += 10;
                    }
                }
                if (!result.item().isEmpty()) {
                    Component name = result.item().getHoverName();
                    int iw = 18 + font.width(name), ix = sw / 2 - iw / 2;
                    g.renderItem(result.item(), ix, ly + 2);
                    g.drawString(font, name, ix + 18, ly + 6, 0xFFF2E6CC, true);
                }
            }
            UiDraw.textCentered(g, font, Component.translatable("mmmo.cook3d.back"), sw / 2, y + h - 12, 0xFFA89880);
        }
    }

    private record Hint(Component text, boolean now, boolean warn) {}

    private Hint hint() {
        if (game.stage == CookGame.SEASON) return new Hint(Component.translatable("mmmo.cook.hint.season"), false, false);
        if (game.pan()) {
            for (int i = 0; i < game.n; i++) {
                if (!game.lifted[i] && game.air[i] == 0 && game.side[i][game.down[i]] >= 88) return new Hint(Component.translatable("mmmo.cook.hint.smoke"), false, true);
            }
            if (game.panHeat < 0.35 && game.flame < 2) return new Hint(Component.translatable("mmmo.cook.hint.heat_up"), false, false);
            boolean allTop = true;
            for (int i = 0; i < game.n; i++) if (!game.lifted[i] && Math.abs(game.side[i][1 - game.down[i]] - CookGame.SEAR_IDEAL) > game.band()) allTop = false;
            if (allTop) return new Hint(Component.translatable("mmmo.cook.hint.lift"), false, false);
            return new Hint(Component.translatable("mmmo.cook.hint.flip"), false, false);
        }
        if (game.temp >= CookGame.BOIL) return new Hint(Component.translatable("mmmo.cook.hint.boil"), false, true);
        if (game.temp > CookGame.SIMMER_HI) return new Hint(Component.translatable("mmmo.cook.hint.hot"), false, true);
        for (int k = 0; k < CookGame.SCUM; k++) if (game.scumUp(k)) return new Hint(Component.translatable("mmmo.cook.hint.skim"), true, false);
        if (game.temp < CookGame.SIMMER_LO) return new Hint(Component.translatable("mmmo.cook.hint.cold"), false, false);
        return new Hint(Component.translatable("mmmo.cook.hint.simmer"), false, false);
    }

    private static void ring(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.round(Math.sqrt(Math.max(0, r * r - dy * dy)));
            int inner = (int) Math.round(Math.sqrt(Math.max(0, (r - 1) * (r - 1) - dy * dy)));
            if (Math.abs(dy) >= r - 1) inner = -1;
            if (inner < 0) {
                g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
            } else {
                g.fill(cx - half, cy + dy, cx - inner, cy + dy + 1, color);
                g.fill(cx + inner + 1, cy + dy, cx + half + 1, cy + dy + 1, color);
            }
        }
    }

    /** 登録(クライアントの準備で 1 度。Diegesis が入っている時だけ呼ぶ)。 */
    static void register() {
        DiegesisClient.registerBehavior(CookStations.ID, CookBehavior::new);
    }
}
