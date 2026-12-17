package com.mmmo.client.diegesis;

import com.mojang.blaze3d.platform.InputConstants;
import com.mmmo.Mmmo;
import com.mmmo.client.ui.CookStage;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiText;
import com.mmmo.craft.CraftLine;
import com.mmmo.craft.diegesis.AlchStations;
import com.mmmo.craft.forge.AlchGame;
import com.mmmo.craft.forge.ForgeActionPayload;
import com.mmmo.craft.forge.ForgeGame;
import com.mmmo.craft.forge.ForgeResultPayload;
import com.mmmo.craft.forge.ForgeStartPayload;
import com.mmmo.craft.forge.Forging;
import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.DiegesisParticles;
import com.pockyl.diegesis.api.client.LiquidLook;
import com.pockyl.diegesis.api.client.MeshShape;
import com.pockyl.diegesis.api.client.NodeView;
import com.pockyl.diegesis.api.client.ScreenOverlay;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.event.SceneEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * 調合の台の 3D の場面「層を積む」(Diegesis。任意)。中身は 2D の AlchScreen と同じ {@link AlchGame} を手元で回し、入力の記録を
 * 今まで通り {@link ForgeActionPayload#FINISH} で送る(点はサーバーが再生して付ける)。場面の配置は tools/gen_diegesis_alch.py と揃える。
 * 左の見本の筒と同じ層を、まん中の自分の筒に下から作る。小瓶 = 1・2・3 長押しかクリック長押しで注ぐ(軽い液は上に乗り、同じか重い液は混ざる)。
 * 小瓶に乗せると注いだ後の形が筒の中で点滅する。捨て壺 = クリックで筒を空にする(減点)。F = 瓶に詰める。仕上げは縮む輪が金の輪に重なった時に Space。
 * Esc = やめる(2 回)・終わった後は戻る。2026-12-13。
 */
final class AlchBehavior implements StationBehavior, CookStage.Sink {

    // ---- 場面の配置(tools/gen_diegesis_alch.py)
    private static final float TABLE_TOP = 8F, LAYER_Y = 8.6F, TUBE_Z = 10F;
    private static final float MINE_X = 7F, SAMPLE_X = 11.8F, WASTE_X = 2.4F;
    private static final float TUBE_H = 10F, LAYER_W = 1.45F, TUBE_OUT = 1.95F;
    private static final float[] FLASK_X = {12F, 7.5F, 3F};
    private static final float FLASK_Z = 3.5F;
    private static final float FLASK_FULL = AlchStations.FLASK_FILL / (float) AlchStations.FLASK_CAPACITY;
    private static final float PER_UNIT = TUBE_H / (float) AlchGame.CAPACITY;
    /** 液の色見本(左上 15×15 = 混ざった色、右の列 = 白・金・緑・赤)。tools/gen_diegesis_alch.py が書く。 */
    private static final ResourceLocation SHEET = Mmmo.id("block/diegesis/alch_mix");
    private static final int MIX_N = 15, SW_WHITE = 0, SW_GOLD = 1, SW_GREEN = 2, SW_RED = 3;

    // ---- 見た目の数
    private static final int QUIT_CONFIRM = 60, RESULT_WAIT = 200;
    private static final int BTN_W = 96, BTN_H = 16;
    private static final int FIRE_RING_TICKS = 24;   // 仕上げの輪が見えてから重なるまで
    private static final double GHOST_AMOUNT = 10;   // 小瓶に乗せた時に見せる量
    private static final int[] POUR_KEYS = {GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3};

    private final StationView view;
    private ForgeStartPayload start;
    private AlchGame game;
    private final List<Integer> log = new ArrayList<>();
    private boolean sent, backSent;
    private ForgeResultPayload result;
    private int quitWarn, resultAge, waitTicks;
    /** 押している物(鍵かマウス)。離したら止める。 */
    private int pourBy = -1;          // 0 = 鍵、1 = マウス
    private boolean spaceDown;
    private final int[] pouredBy = new int[3];
    private int hovered = -1;         // 乗せている小瓶
    private int lastHitSeen = -100, seenStage = -1, wasteColor = 0x503040;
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

    AlchBehavior(StationView view) {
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
        ForgeStartPayload p = CookStage.take(this, CraftLine.ALCHEMY);
        if (p == null) return;
        start = p;
        game = new AlchGame(p.setup());
        node("sample_layers").ifPresent(n -> n.setShape(stack(game.target, game.targetLayers), SHEET, true));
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
        Vector3f top = new Vector3f(MINE_X, LAYER_Y + TUBE_H + 0.5F, TUBE_Z);
        view.spawnParticles(DiegesisParticles.GLINT, top, new Vector3f(0F, 2F, 0F), 1.2F, g >= 2 ? 30 : 10, 0);
    }

    private void send(int kind) {
        boolean fin = kind == ForgeActionPayload.FINISH;
        PacketDistributor.sendToServer(new ForgeActionPayload(start.session(), kind, fin ? List.copyOf(log) : List.of(), fin ? game.time : 0));
        if (kind == ForgeActionPayload.BACK) backSent = true;
    }

    private boolean running() {
        return start != null && !sent && result == null && game.stage != AlchGame.DONE;
    }

    // ---- 入力

    private void in(int type, int arg) {
        if (!running() || !begun) return;
        int layersBefore = game.layers;
        int topBefore = game.layers > 0 ? AlchGame.rgb(game.amt[game.layers - 1]) : 0;
        log.add(ForgeGame.pack(game.time, type, arg));
        game.input(type, arg);
        switch (type) {
            case AlchGame.IN_POUR -> {
                if (game.pour >= 0) sound(SoundEvents.BOTTLE_EMPTY, 1.2F, 0.4F);
            }
            case AlchGame.IN_POUR_STOP -> justCheck();
            case AlchGame.IN_DUMP -> {
                if (layersBefore > 0) {
                    wasteColor = topBefore;
                    sound(SoundEvents.BUCKET_EMPTY, 1.0F, 0.5F);
                    view.spawnParticles(DiegesisParticles.SPLASH, new Vector3f(WASTE_X, TABLE_TOP + 3.4F, TUBE_Z), new Vector3f(0F, 2F, 0F), 1F, 12, 0xFF000000 | topBefore);
                }
            }
            case AlchGame.IN_BOTTLE -> sound(SoundEvents.BOTTLE_FILL, 1.0F, 0.6F);
            default -> {}
        }
        afterChange();
        checkDone();
    }

    /** 注ぎ終えた層が見本とぴったりなら Just。 */
    private void justCheck() {
        int k = game.layers - 1;
        if (k < 0 || k >= game.targetLayers) return;
        double d = Math.abs(AlchGame.thickness(game.amt[k]) - AlchGame.thickness(game.target[k]));
        if (game.layerOk(k) && d <= game.thickTol() * 0.35) {
            pop(view.toWorld(MINE_X, LAYER_Y + (float) game.total() * PER_UNIT + 1.5F, TUBE_Z), Component.literal("Just"), 0xF0C040, 26);
            sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, 0.8F);
        }
    }

    private void pour(int k, int by) {
        if (!running() || game.stage != AlchGame.MIX || game.pour == k) return;
        in(AlchGame.IN_POUR, k);
        if (game.pour == k) pourBy = by;
    }

    private void stopPour() {
        if (game.pour >= 0) in(AlchGame.IN_POUR_STOP, 0);
        pourBy = -1;
    }

    private void dump() {
        if (running() && game.stage == AlchGame.MIX && game.layers > 0) in(AlchGame.IN_DUMP, 0);
    }

    @Override
    public void onEvent(StationView v, SceneEvent e) {
        if (e instanceof SceneEvent.Hover h) {
            String id = h.node();
            hovered = id != null && id.startsWith("flask_") && id.length() == 7 ? id.charAt(6) - '0' : -1;
            return;
        }
        if (!(e instanceof SceneEvent.Click c)) return;
        if (result != null) {
            back();
            return;
        }
        if (!begun) {
            begin();
            return;
        }
        if (!running() || c.button() != 0) return;
        String id = c.node();
        if (game.stage == AlchGame.FIRE) {
            in(AlchGame.IN_FIRE, 0);
        } else if (id.startsWith("flask_")) {
            int k = id.charAt(6) - '0';
            if (k >= 0 && k < 3) pour(k, 1);
        } else if (id.equals("waste")) {
            dump();
        }
    }

    @Override
    public boolean onKey(StationView v, int key, int scan, int mods) {
        if (start == null) return false;
        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_E) {
            if (result != null) {
                back();
                return false;
            }
            if (sent) return waitTicks <= RESULT_WAIT;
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
            if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) {
                begin();
                spaceDown = key == GLFW.GLFW_KEY_SPACE;
            }
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3 -> pour(key - GLFW.GLFW_KEY_1, 0);
            case GLFW.GLFW_KEY_SPACE -> {
                if (game.stage == AlchGame.FIRE && !spaceDown) in(AlchGame.IN_FIRE, 0);
                spaceDown = true;
            }
            case GLFW.GLFW_KEY_F -> in(AlchGame.IN_BOTTLE, 0);
            default -> {
                return false;
            }
        }
        return true;
    }

    /** 離したのを拾う(場面は押した時しか知らせないので、毎 tick 鍵とボタンの状態を見る)。 */
    private void releases() {
        long win = Minecraft.getInstance().getWindow().getWindow();
        boolean mouse = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (!InputConstants.isKeyDown(win, GLFW.GLFW_KEY_SPACE)) spaceDown = false;
        if (game.pour >= 0 && (pourBy == 0 ? !InputConstants.isKeyDown(win, POUR_KEYS[game.pour]) : pourBy == 1 && !mouse)) stopPour();
        if (game.pour < 0) pourBy = -1;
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
        if (game.stage == AlchGame.DONE && !sent) {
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
            releases();
            if (game.pour >= 0 && game.total() < AlchGame.CAPACITY) pouredBy[game.pour]++;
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

    private void outline() {
        StationGuide.Pointer p = begun && running() ? pointer() : null;
        String id = p == null ? null : p.node();
        if (java.util.Objects.equals(id, outlined)) return;
        if (outlined != null && !outlined.isEmpty()) node(outlined).ifPresent(n -> n.setOutlined(false));
        if (id != null && !id.isEmpty()) node(id).ifPresent(n -> n.setOutlined(true));
        outlined = id;
    }

    private boolean ready() {
        return game.openLayer() >= game.targetLayers && game.layers == game.targetLayers;
    }

    /** 次にすること(案内の矢印)。無ければ null。 */
    private StationGuide.Pointer pointer() {
        float top = LAYER_Y + TUBE_H + 1.5F;
        if (game.stage == AlchGame.FIRE) return at("", MINE_X, top, TUBE_Z, "mmmo.alch3d.do.fire", false);
        if (game.stage != AlchGame.MIX) return null;
        if (game.stuck()) return at("waste", WASTE_X, TABLE_TOP + 5F, TUBE_Z, "mmmo.alch3d.do.dump", true);
        if (ready()) return at("", MINE_X, top, TUBE_Z, "mmmo.alch3d.do.bottle", false);
        if (game.pour >= 0) return at("", MINE_X - TUBE_OUT - 1F, LAYER_Y + (float) game.lineFor(game.openLayer()) * PER_UNIT + 1.2F, TUBE_Z - TUBE_OUT, "mmmo.alch3d.do.line", false);
        int s = game.suggest();
        if (s < 0) return null;
        int k = game.openLayer();
        boolean wrongColor = game.layers > k && AlchGame.colorDist(game.amt[k], game.target[k]) > AlchGame.COLOR_TOL;
        return at("flask_" + s, FLASK_X[s], TABLE_TOP + 6.6F, FLASK_Z, wrongColor ? "mmmo.alch3d.do.color" : "mmmo.alch3d.do.pour", false);
    }

    private StationGuide.Pointer at(String node, float x, float y, float z, String key, boolean warn) {
        Optional<Vector2f> s = screen(view.toWorld(x, y, z));
        return s.map(v -> new StationGuide.Pointer(node, v.x, v.y, Component.translatable(key), warn)).orElse(new StationGuide.Pointer(node, -100, -100, Component.translatable(key), warn));
    }

    @Override
    public void frame(StationView v, float dt) {
        if (start == null || !running() || game.stage != AlchGame.MIX || game.pour < 0) return;
        int k = game.pour;
        node("flask_" + k).ifPresent(n -> {
            Vector3f from = n.toScene(0F, 4.9F, 0F);
            Vector3f to = new Vector3f(MINE_X, LAYER_Y + (float) game.total() * PER_UNIT, TUBE_Z);
            view.pourStream("pour", from, to, 0xFF000000 | AlchGame.pure(k), (float) (game.rate() / AlchGame.POUR_MAX), null);
        });
    }

    private void pop(Vec3 at, Component text, int color, int life) {
        pops.add(new Pop(at, text, color, new int[] {life}));
    }

    private void afterChange() {
        if (game.lastHitTime != lastHitSeen) {
            lastHitSeen = game.lastHitTime;
            int hh = Math.max(0, Math.min(3, game.lastHit));
            String[] keys = {"mmmo.cook.hit.miss", "mmmo.cook.hit.ok", "mmmo.cook.hit.good", "mmmo.cook.hit.just"};
            int[] colors = {0xE03020, 0xC8BCA0, 0xF2E6CC, 0xF0C040};
            pop(view.toWorld(MINE_X, LAYER_Y + TUBE_H + 3F, TUBE_Z), Component.translatable(keys[hh]), colors[hh], 26);
            if (hh == 3) sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.6F, 0.8F);
            else if (hh == 2) sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4F, 0.4F);
            else if (hh == 1) sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.2F, 0.4F);
            else sound(SoundEvents.FIRE_EXTINGUISH, 0.9F, 0.4F);
            if (hh >= 2) view.spawnParticles(DiegesisParticles.GLINT, new Vector3f(MINE_X, LAYER_Y + TUBE_H, TUBE_Z), new Vector3f(0F, 2F, 0F), 1F, 6 + hh * 4, 0);
        }
    }

    // ---- 場面の部品

    private Optional<NodeView> node(String id) {
        return view.node(id);
    }

    private void sync() {
        if (seenStage != game.stage) {
            if (game.stage == AlchGame.FIRE) node("burner").ifPresent(n -> n.setEmitRate(6F));
            seenStage = game.stage;
        }
        boolean mix = game.stage == AlchGame.MIX;
        boolean ghost = mix && running() && begun && hovered >= 0 && game.pour < 0 && game.total() < AlchGame.CAPACITY - 0.5 && (age / 6) % 2 == 0;
        if (ghost) {
            double[][] st = new double[AlchGame.MAX_LAYERS][AlchGame.COLORS];
            for (int k = 0; k < game.layers; k++) st[k] = game.amt[k].clone();
            int[] n = {game.layers};
            AlchGame.add(st, n, hovered, Math.min(GHOST_AMOUNT, AlchGame.CAPACITY - game.total()));
            node("mine_layers").ifPresent(nv -> nv.setShape(stack(st, n[0]), SHEET, true));
        } else {
            node("mine_layers").ifPresent(nv -> nv.setShape(stack(game.amt, game.layers), SHEET, true));
        }
        node("marks").ifPresent(nv -> nv.setShape(marks(), SHEET, true));
        for (int k = 0; k < 3; k++) {
            final int kk = k;
            boolean pouring = mix && game.pour == k;
            float level = Math.max(0.06F, FLASK_FULL * (1F - pouredBy[k] / (float) (AlchGame.CAPACITY * 2)));
            node("flask_" + k).ifPresent(n -> {
                // 筒の後ろの上へ持ち上げ、口を手前(筒)へ傾ける
                n.rotateTo(pouring ? 58F : 0F, 0F, 0F, 0.18F);
                n.moveTo(pouring ? MINE_X - FLASK_X[kk] : 0F, pouring ? 9.5F : 0F, pouring ? 14F - FLASK_Z : 0F, 0.18F);
                n.showLiquid(AlchStations.LIQUIDS.get(kk), level);
            });
        }
        node("waste").ifPresent(n -> {
            n.showLiquid(AlchStations.LIQUIDS.get(0), Math.min(0.85F, game.dumps * 0.3F));
            n.setLiquidColor(0xFF000000 | darken(wasteColor));
        });
        if (game.stage == AlchGame.FIRE) {
            double p = game.pulse(game.time - game.fireStart);
            node("glow").ifPresent(n -> n.setLight((int) Math.round(2 + 13 * p)));
            node("burner").ifPresent(n -> n.setEmitRate((float) (3 + 10 * p)));
        } else if (game.stage == AlchGame.DONE) {
            node("glow").ifPresent(n -> n.setLight(0));
            node("burner").ifPresent(n -> n.setEmitRate(0F));
        }
    }

    /** 層を積んだ形(色ごとの箱。下から)。 */
    private static MeshShape stack(double[][] st, int n) {
        MeshShape.Builder b = MeshShape.builder();
        float at = 0F;
        for (int k = 0; k < n; k++) {
            float t = (float) AlchGame.thickness(st[k]) * PER_UNIT;
            if (t <= 0.01F) continue;
            float[] uv = mixUv(st[k]);
            box(b, -LAYER_W, at, -LAYER_W, LAYER_W, Math.min(TUBE_H, at + t), LAYER_W, uv[0], uv[1]);
            at += t;
        }
        return b.build();
    }

    /**
     * 筒の外の印: 次に作る層の縁 = 金の帯(筒を囲む)、見本の他の縁 = 白い短い刻み(筒の左右)、揃った層 = 右に緑の点、戻せない = 赤い帯。
     */
    private MeshShape marks() {
        MeshShape.Builder b = MeshShape.builder();
        if (game.stage != AlchGame.MIX || !running()) return b.build();
        boolean stuck = game.stuck();
        int open = game.openLayer();
        float o = TUBE_OUT, w = 0.12F;
        for (int k = 0; k < game.targetLayers; k++) {
            float y = (float) game.lineFor(k) * PER_UNIT;
            if (k == open && !stuck) {
                float[] g = sw(SW_GOLD);
                float lo = y - 0.1F, hi = y + 0.1F;
                box(b, -o - w, lo, -o - w, o + w, hi, -o, g[0], g[1]);
                box(b, -o - w, lo, o, o + w, hi, o + w, g[0], g[1]);
                box(b, -o - w, lo, -o, -o, hi, o, g[0], g[1]);
                box(b, o, lo, -o, o + w, hi, o, g[0], g[1]);
            } else {
                float[] c = sw(SW_WHITE);
                box(b, o, y - 0.05F, -o - w, o + 0.7F, y + 0.05F, -o, c[0], c[1]);
                box(b, -o - 0.7F, y - 0.05F, -o - w, -o, y + 0.05F, -o, c[0], c[1]);
            }
            if (game.layerOk(k)) {
                float[] c = sw(SW_GREEN);
                float mid = (float) (game.lineFor(k) - AlchGame.thickness(game.target[k]) / 2) * PER_UNIT;
                box(b, -o - 0.9F, mid - 0.3F, -o - 0.3F, -o - 0.3F, mid + 0.3F, -o + 0.3F, c[0], c[1]);
            }
        }
        if (stuck && game.layers > 0) {
            float[] r = sw(SW_RED);
            float y = (float) game.total() * PER_UNIT;
            box(b, -o - w, y - 0.12F, -o - w, o + w, y + 0.12F, -o, r[0], r[1]);
        }
        return b.build();
    }

    /** 層の色の升(赤と青の割合。残りが黄)。 */
    private static float[] mixUv(double[] l) {
        double t = AlchGame.thickness(l);
        double r = t > 0 ? l[AlchGame.RED] / t : 0, bl = t > 0 ? l[AlchGame.BLUE] / t : 0;
        int i = (int) Math.round(r * (MIX_N - 1)), j = (int) Math.round(bl * (MIX_N - 1));
        return new float[] {(i + 0.5F) / 16F, (j + 0.5F) / 16F};
    }

    private static float[] sw(int k) {
        return new float[] {15.5F / 16F, (k + 0.5F) / 16F};
    }

    /** 1 色の箱(面は外から見て反時計回り)。 */
    private static void box(MeshShape.Builder b, float x0, float y0, float z0, float x1, float y1, float z1, float u, float v) {
        b.corner(x0, y1, z0, u, v, 0, 1, 0).corner(x0, y1, z1, u, v, 0, 1, 0).corner(x1, y1, z1, u, v, 0, 1, 0).corner(x1, y1, z0, u, v, 0, 1, 0);
        b.corner(x0, y0, z0, u, v, 0, -1, 0).corner(x1, y0, z0, u, v, 0, -1, 0).corner(x1, y0, z1, u, v, 0, -1, 0).corner(x0, y0, z1, u, v, 0, -1, 0);
        b.corner(x0, y0, z0, u, v, 0, 0, -1).corner(x0, y1, z0, u, v, 0, 0, -1).corner(x1, y1, z0, u, v, 0, 0, -1).corner(x1, y0, z0, u, v, 0, 0, -1);
        b.corner(x0, y0, z1, u, v, 0, 0, 1).corner(x1, y0, z1, u, v, 0, 0, 1).corner(x1, y1, z1, u, v, 0, 0, 1).corner(x0, y1, z1, u, v, 0, 0, 1);
        b.corner(x0, y0, z0, u, v, -1, 0, 0).corner(x0, y0, z1, u, v, -1, 0, 0).corner(x0, y1, z1, u, v, -1, 0, 0).corner(x0, y1, z0, u, v, -1, 0, 0);
        b.corner(x1, y0, z0, u, v, 1, 0, 0).corner(x1, y1, z0, u, v, 1, 0, 0).corner(x1, y1, z1, u, v, 1, 0, 0).corner(x1, y0, z1, u, v, 1, 0, 0);
    }

    private static int darken(int rgb) {
        int out = 0;
        for (int s = 0; s <= 16; s += 8) out |= Math.round(((rgb >> s) & 0xFF) * 0.55F) << s;
        return out;
    }

    private static void sound(SoundEvent s, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }

    private static Optional<Vector2f> screen(Vec3 world) {
        return DiegesisClient.toScreen(world);
    }

    // ---- 画面の上の札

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
            if (game.stage == AlchGame.MIX && result == null && !sent) {
                drawSampleLines(g);
                drawFlaskKeys(g, font);
            }
            if (game.stage == AlchGame.FIRE && result == null && !sent) drawFireRings(g);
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
                StationGuide.card(g, font, sw, sh, Component.translatable("mmmo.alch3d.goal.title"),
                        List.of(Component.translatable("mmmo.alch3d.goal.1"), Component.translatable("mmmo.alch3d.goal.2"),
                                Component.translatable("mmmo.alch3d.goal.3")), age);
            }
            if (quitWarn > 0) UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.quit_warn"), sw / 2, sh - BTN_H - 24, 0xFFFF6040);
        }

        /** 見本の層の縁から自分の筒までの点線(次に作る層の縁は金)。 */
        private void drawSampleLines(GuiGraphics g) {
            int open = game.openLayer();
            boolean stuck = game.stuck();
            for (int k = 0; k < game.targetLayers; k++) {
                float y = LAYER_Y + (float) game.lineFor(k) * PER_UNIT;
                Optional<Vector2f> a = screen(view.toWorld(SAMPLE_X - TUBE_OUT, y, TUBE_Z - TUBE_OUT));
                Optional<Vector2f> b = screen(view.toWorld(MINE_X + TUBE_OUT, y, TUBE_Z - TUBE_OUT));
                if (a.isEmpty() || b.isEmpty()) continue;
                boolean next = k == open && !stuck;
                StationGuide.dotted(g, a.get().x, a.get().y, b.get().x, b.get().y, next ? 0xFFF0C040 : 0xA0E0D4B8);
            }
        }

        /** 仕上げ: 筒の上で縮む輪と金の的(重なった時 = 一番明るい時に Space)。 */
        private void drawFireRings(GuiGraphics g) {
            Optional<Vector2f> c = screen(view.toWorld(MINE_X, LAYER_Y + TUBE_H * 0.5F, TUBE_Z));
            if (c.isEmpty()) return;
            int cx = Math.round(c.get().x), cy = Math.round(c.get().y);
            StationGuide.ring(g, cx, cy, 19, 0xFF6A4A10);
            StationGuide.ring(g, cx, cy, 18, 0xFFF0C040);
            int t = game.time - game.fireStart;
            for (int k = 0; k < AlchGame.BEATS; k++) {
                if (game.beatHit[k] >= 0) continue;
                int left = game.beatAt[k] - t;
                if (left > FIRE_RING_TICKS || left < -game.okWindow()) continue;
                int r = 18 + (int) Math.round(50.0 * left / FIRE_RING_TICKS);
                StationGuide.ring(g, cx, cy, Math.max(4, r) + 1, 0xFF3A2A1A);
                StationGuide.ring(g, cx, cy, Math.max(4, r), Math.abs(left) <= AlchGame.JUST ? 0xFFFFFFFF : 0xFFFFE8B0);
            }
        }

        private void drawTop(GuiGraphics g, Font font, int sw) {
            if (result != null) return;
            String[] keys = {"mmmo.alch.stage.mix", "mmmo.alch.stage.fire"};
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
            int bw = Math.min(380, sw - 16);
            g.fill(sw / 2 - bw / 2, y + 16, sw / 2 + bw / 2, y + 29, bg);
            String text = (h.now() || h.warn() ? "▶ " : "") + h.text().getString();
            UiDraw.textCentered(g, font, Component.literal(UiText.fit(font, text, bw - 12)), sw / 2, y + 19, 0xFFFFF6DC);
        }

        /** 左: 液の決まり(重さの順と混ざった色)。仕上げの間は 3 拍の結果。 */
        private void drawLeft(GuiGraphics g, Font font) {
            if (result != null) return;
            int x = 8, y = 48, w = 92;
            if (game.stage == AlchGame.FIRE) {
                g.fill(x - 4, y - 4, x + w + 4, y + 76, 0x90000000);
                String[] mark = {"✕", "△", "○", "◎"};
                for (int k = 0; k < AlchGame.BEATS; k++) {
                    int sy = y + k * 18;
                    UiDraw.text(g, font, Component.literal((k + 1) + ""), x, sy, 0xFFF2E6CC);
                    if (game.beatHit[k] >= 0) UiDraw.text(g, font, Component.literal(mark[game.beatHit[k]]), x + 14, sy, game.beatHit[k] == 3 ? 0xFFF0C040 : 0xFFC8BCA0);
                }
                if (game.extra > 0) UiDraw.text(g, font, Component.translatable("mmmo.alch.extra", game.extra), x, y + 58, 0xFFFF6040);
                return;
            }
            g.fill(x - 4, y - 4, x + w + 4, y + 100, 0x90000000);
            UiDraw.text(g, font, Component.translatable("mmmo.alch.rule.weight"), x, y, 0xFFF0C040);
            int[] order = {AlchGame.YELLOW, AlchGame.BLUE, AlchGame.RED};
            for (int k = 0; k < 3; k++) {
                int bx = x + 4 + k * 24;
                g.fill(bx, y + 12 + (2 - k) * 2, bx + 12, y + 24, 0xFF000000 | AlchGame.pure(order[k]));
                if (k < 2) g.drawString(font, "<", bx + 15, y + 14, 0xFFE0D4B8, false);
            }
            UiDraw.text(g, font, Component.translatable("mmmo.alch.rule.light"), x, y + 28, 0xFFC8BCA0);
            UiDraw.text(g, font, Component.translatable("mmmo.alch.rule.heavy"), x, y + 38, 0xFFC8BCA0);
            int[][] mixes = {{AlchGame.RED, AlchGame.BLUE}, {AlchGame.RED, AlchGame.YELLOW}, {AlchGame.BLUE, AlchGame.YELLOW}};
            for (int k = 0; k < 3; k++) {
                int ry = y + 54 + k * 14;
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

        /** 小瓶の上に鍵の番号。 */
        private void drawFlaskKeys(GuiGraphics g, Font font) {
            for (int k = 0; k < 3; k++) {
                final int kk = k;
                screen(view.toWorld(FLASK_X[k], TABLE_TOP + 5.8F, FLASK_Z)).ifPresent(s -> {
                    int cx = Math.round(s.x), cy = Math.round(s.y);
                    g.fill(cx - 5, cy - 5, cx + 6, cy + 6, 0xC0000000);
                    g.fill(cx - 5, cy + 5, cx + 6, cy + 6, 0xFF000000 | AlchGame.pure(kk));
                    UiDraw.textCentered(g, font, Component.literal((kk + 1) + ""), cx + 1, cy - 3, 0xFFFFF6DC);
                });
            }
        }

        private void drawButtons(GuiGraphics g, Font font, int sw, int sh, int mx, int my) {
            List<Btn> row = new ArrayList<>();
            int y = sh - BTN_H - 6;
            if (game.stage == AlchGame.MIX) {
                row.add(new Btn(0, y, BTN_W, BTN_H, Component.translatable("mmmo.alch.bottle"), () -> in(AlchGame.IN_BOTTLE, 0)));
                row.add(new Btn(0, y, 60, BTN_H, Component.translatable("mmmo.alch.dump"), AlchBehavior.this::dump));
            } else {
                row.add(new Btn(0, y, BTN_W, BTN_H, Component.translatable("mmmo.alch.fire"), () -> in(AlchGame.IN_FIRE, 0)));
            }
            row.add(new Btn(0, y, 86, BTN_H, Component.translatable("mmmo.forge.auto"), AlchBehavior.this::auto));
            row.add(new Btn(0, y, 56, BTN_H, Component.translatable("mmmo.forge.quit_button"), AlchBehavior.this::askQuit));
            int total = -4;
            for (Btn b : row) total += b.w() + 4;
            int x = sw / 2 - total / 2;
            boolean glowBottle = game.stage == AlchGame.MIX && ready() && (age / 5) % 2 == 0;
            for (int i = 0; i < row.size(); i++) {
                Btn b = row.get(i);
                Btn placed = new Btn(x, y, b.w(), b.h(), b.text(), b.run());
                buttons.add(placed);
                boolean hover = placed.in(mx, my);
                g.fill(x, y, x + b.w(), y + b.h(), i == 0 && glowBottle ? 0xFFF0C040 : 0xFF2A1A0C);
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
                if (game.stage == AlchGame.DONE) {
                    List<Component> parts = new ArrayList<>();
                    parts.add(Component.translatable("mmmo.alch.part.layers", Math.round(game.mixScore() * 100)));
                    parts.add(Component.translatable("mmmo.alch.part.fire", Math.round(game.fireScore() * 100)));
                    if (game.dumps > 0) parts.add(Component.translatable("mmmo.alch.result.dumps", game.dumps));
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
        if (game.stage == AlchGame.FIRE) return new Hint(Component.translatable("mmmo.alch.hint.fire"), false, false);
        if (game.stuck()) return new Hint(Component.translatable("mmmo.alch.hint.stuck"), false, true);
        if (ready()) return new Hint(Component.translatable("mmmo.alch.hint.bottle"), true, false);
        if (game.pour >= 0) return new Hint(Component.translatable("mmmo.alch.hint.pouring"), false, false);
        if (hovered >= 0) return new Hint(Component.translatable(game.wouldStack(hovered) ? "mmmo.alch.preview.stack" : "mmmo.alch.preview.mix"), false, false);
        int k = game.openLayer();
        if (game.layers > k && AlchGame.colorDist(game.amt[k], game.target[k]) > AlchGame.COLOR_TOL) return new Hint(Component.translatable("mmmo.alch.hint.color"), false, false);
        return new Hint(Component.translatable(game.layers == 0 ? "mmmo.alch.hint.start" : "mmmo.alch.hint.next"), false, false);
    }

    /** 登録(クライアントの準備で 1 度。Diegesis が入っている時だけ呼ぶ)。 */
    static void register() {
        for (int k = 0; k < 3; k++) DiegesisClient.registerLiquid(AlchStations.LIQUIDS.get(k), LiquidLook.of(0xFF000000 | AlchGame.pure(k)));
        DiegesisClient.registerBehavior(AlchStations.ID, AlchBehavior::new);
    }
}
