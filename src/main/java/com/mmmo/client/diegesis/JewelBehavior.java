package com.mmmo.client.diegesis;

import com.mojang.blaze3d.platform.InputConstants;
import com.mmmo.Mmmo;
import com.mmmo.client.ui.CookStage;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiText;
import com.mmmo.craft.CraftLine;
import com.mmmo.craft.diegesis.JewelStations;
import com.mmmo.craft.forge.ForgeActionPayload;
import com.mmmo.craft.forge.ForgeGame;
import com.mmmo.craft.forge.ForgeResultPayload;
import com.mmmo.craft.forge.ForgeStartPayload;
import com.mmmo.craft.forge.Forging;
import com.mmmo.craft.forge.JewelGame;
import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.DiegesisParticles;
import com.pockyl.diegesis.api.client.MeshShape;
import com.pockyl.diegesis.api.client.NodeView;
import com.pockyl.diegesis.api.client.ScreenOverlay;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.event.SceneEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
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
 * 細工の台の 3D の場面(Diegesis。任意)。中身は 2D の JewelScreen と同じ {@link JewelGame} を手元で回し、入力の記録を
 * 今まで通り {@link ForgeActionPayload#FINISH} で送る(点はサーバーが再生して付ける)。場面の配置は tools/gen_diegesis_jewel.py と揃える。
 * 原石は回し台の上の平たい石(2D の輪郭をそのまま)。研磨盤は奥(2D の上)に立ち、面で石を削る。金の線 = 狙いの形、金の粒 = 残りの面。
 * A・D(つまみの長押し)で回す、Q・E で細かく、Space(研磨盤の長押し)で削る、F で磨きへ。磨きは Space(石の長押し)で、縮む輪が金の輪に重なったら離す。2026-12-12。
 */
final class JewelBehavior implements StationBehavior, CookStage.Sink {

    // ---- 場面の配置(tools/gen_diegesis_jewel.py)
    private static final float GEM_X = 8F, GEM_Y = 10.05F, GEM_Z = 6.8F, K = 0.095F, H = 1.3F;
    private static final float WHEEL_Z0 = GEM_Z + 41 * K + 0.45F;   // 場面の研磨盤の置き場(原石の半径 41 の時)
    private static final float[] KNOB_LEFT = {14F, 8F, 3F}, KNOB_RIGHT = {2F, 8F, 3F};
    private static final float[] CLOTH = {13.2F, 8F, 11.5F};
    private static final ResourceLocation SHEET = Mmmo.id("block/diegesis/jewel_sheet");
    private static final int SW_TOP = 0, SW_SIDE = 1, SW_GOLD = 4, SW_GREEN = 5, SW_CHIP = 6, SW_CRACK = 7, SW_HOT = 8, SW_HOTTER = 9;
    private static final int RING_TICKS = 24;
    private static final int QUIT_CONFIRM = 60, RESULT_WAIT = 200;
    private static final int BTN_W = 96, BTN_H = 16;

    private final StationView view;
    private ForgeStartPayload start;
    private JewelGame game;
    private final List<Integer> log = new ArrayList<>();
    private boolean sent, backSent, begun;
    private ForgeResultPayload result;
    private int quitWarn, resultAge, waitTicks, age;
    /** 押している物(鍵かマウス)。離したら止める。 */
    private boolean leftByKey, rightByKey, leftByMouse, rightByMouse, grindByKey, grindByMouse, polishByKey, polishByMouse;
    private int seenCracks, seenStage = -1;
    private String outlined;
    private final List<Pop> pops = new ArrayList<>();
    private final List<Btn> buttons = new ArrayList<>();

    private record Pop(Vec3 at, Component text, int color, int[] life) {}

    private record Btn(int x, int y, int w, int h, Component text, Runnable run) {
        boolean in(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    JewelBehavior(StationView view) {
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
        ForgeStartPayload p = CookStage.take(this, CraftLine.JEWEL);
        if (p == null) return;
        start = p;
        game = new JewelGame(p.setup());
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
        view.spawnParticles(DiegesisParticles.GLINT, new Vector3f(GEM_X, GEM_Y + H + 0.5F, GEM_Z), new Vector3f(0F, 1F, 0F), 3F, g >= 2 ? 24 : 8, 0);
    }

    private void send(int kind) {
        boolean fin = kind == ForgeActionPayload.FINISH;
        PacketDistributor.sendToServer(new ForgeActionPayload(start.session(), kind, fin ? List.copyOf(log) : List.of(), fin ? game.time : 0));
        if (kind == ForgeActionPayload.BACK) backSent = true;
    }

    private boolean running() {
        return start != null && !sent && result == null && game.stage != JewelGame.DONE;
    }

    // ---- 入力

    private void in(int type, int arg) {
        if (!running() || !begun) return;
        log.add(ForgeGame.pack(game.time, type, arg));
        game.input(type, arg);
        switch (type) {
            case JewelGame.IN_GRIND -> sound(SoundEvents.GRINDSTONE_USE, 1.4F, 0.35F);
            case JewelGame.IN_NUDGE -> sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.8F, 0.2F);
            case JewelGame.IN_FINISH -> sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.6F);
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
        if (!running() || c.button() != 0) return;
        String id = c.node();
        if (game.stage == JewelGame.CUT) {
            switch (id) {
                case "knob_left" -> {
                    if (!game.left) {
                        in(JewelGame.IN_LEFT, 0);
                        leftByMouse = true;
                    }
                }
                case "knob_right" -> {
                    if (!game.right) {
                        in(JewelGame.IN_RIGHT, 0);
                        rightByMouse = true;
                    }
                }
                case "wheel", "gem" -> {   // 研磨盤か石の長押しで削る
                    if (!game.grinding) {
                        in(JewelGame.IN_GRIND, 0);
                        grindByMouse = true;
                    }
                }
                default -> {}
            }
        } else if (game.stage == JewelGame.POLISH && id.equals("gem") && game.polishTicks < 0) {
            in(JewelGame.IN_POLISH, 0);
            polishByMouse = true;
        }
    }

    @Override
    public boolean onScroll(StationView v, String node, double amount) {
        if (!running() || !begun || game.stage != JewelGame.CUT || amount == 0) return false;
        in(JewelGame.IN_NUDGE, amount > 0 ? 1 : 0);
        return true;
    }

    @Override
    public boolean onKey(StationView v, int key, int scan, int mods) {
        if (start == null) return false;
        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_E && game.stage != JewelGame.CUT) {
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
            if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) begin();
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_LEFT -> {
                if (game.stage == JewelGame.CUT && !game.left) {
                    in(JewelGame.IN_LEFT, 0);
                    leftByKey = true;
                }
            }
            case GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_RIGHT -> {
                if (game.stage == JewelGame.CUT && !game.right) {
                    in(JewelGame.IN_RIGHT, 0);
                    rightByKey = true;
                }
            }
            case GLFW.GLFW_KEY_Q -> in(JewelGame.IN_NUDGE, 0);
            case GLFW.GLFW_KEY_E -> in(JewelGame.IN_NUDGE, 1);
            case GLFW.GLFW_KEY_SPACE -> {
                if (game.stage == JewelGame.CUT && !game.grinding) {
                    in(JewelGame.IN_GRIND, 0);
                    grindByKey = true;
                } else if (game.stage == JewelGame.POLISH && game.polishTicks < 0) {
                    in(JewelGame.IN_POLISH, 0);
                    polishByKey = true;
                }
            }
            case GLFW.GLFW_KEY_F -> in(JewelGame.IN_FINISH, 0);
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
        boolean a = InputConstants.isKeyDown(win, GLFW.GLFW_KEY_A) || InputConstants.isKeyDown(win, GLFW.GLFW_KEY_LEFT);
        boolean d = InputConstants.isKeyDown(win, GLFW.GLFW_KEY_D) || InputConstants.isKeyDown(win, GLFW.GLFW_KEY_RIGHT);
        boolean space = InputConstants.isKeyDown(win, GLFW.GLFW_KEY_SPACE);
        if (game.left && ((leftByKey && !a) || (leftByMouse && !mouse))) {
            in(JewelGame.IN_LEFT_STOP, 0);
            leftByKey = leftByMouse = false;
        }
        if (game.right && ((rightByKey && !d) || (rightByMouse && !mouse))) {
            in(JewelGame.IN_RIGHT_STOP, 0);
            rightByKey = rightByMouse = false;
        }
        if (game.grinding && ((grindByKey && !space) || (grindByMouse && !mouse))) {
            in(JewelGame.IN_GRIND_STOP, 0);
            grindByKey = grindByMouse = false;
        }
        if (game.stage == JewelGame.POLISH && game.polishTicks >= 0 && ((polishByKey && !space) || (polishByMouse && !mouse))) {
            in(JewelGame.IN_POLISH_STOP, 0);
            polishByKey = polishByMouse = false;
        }
    }

    private void begin() {
        if (begun || start == null) return;
        begun = true;
        sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.2F, 0.4F);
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
        if (game.stage == JewelGame.DONE && !sent) {
            sent = true;
            send(ForgeActionPayload.FINISH);
        }
    }

    // ---- 時間

    @Override
    public void tick(StationView v) {
        take();
        if (start == null) return;
        age++;
        if (quitWarn > 0) quitWarn--;
        if (result != null) resultAge++;
        if (running() && begun) {
            releases();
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

    private void pop(Vec3 at, Component text, int color, int life) {
        pops.add(new Pop(at, text, color, new int[] {life}));
    }

    private void afterChange() {
        if (game.cracks != seenCracks) {
            seenCracks = game.cracks;
            sound(SoundEvents.ITEM_BREAK, 1.2F, 0.5F);
            pop(view.toWorld(GEM_X, GEM_Y + H + 2F, GEM_Z + 3F), Component.translatable("mmmo.jewel.pop.crack"), 0xE03020, 26);
        }
        if (game.stage == JewelGame.DONE && game.polishHit >= 0 && seenStage != JewelGame.DONE) {
            String[] keys = {"mmmo.jewel.hit.dull", "mmmo.cook.hit.ok", "mmmo.cook.hit.good", "mmmo.cook.hit.just"};
            int[] colors = {0xC8BCA0, 0xC8BCA0, 0xF2E6CC, 0xF0C040};
            int h = Math.max(0, Math.min(3, game.polishHit));
            pop(view.toWorld(GEM_X, GEM_Y + H + 3F, GEM_Z), Component.translatable(keys[h]), colors[h], 30);
            if (h >= 2) view.spawnParticles(DiegesisParticles.GLINT, new Vector3f(GEM_X, GEM_Y + H, GEM_Z), new Vector3f(0F, 1F, 0F), 3F, 10 + h * 6, 0);
        }
    }

    // ---- 場面の部品

    private Optional<NodeView> node(String id) {
        return view.node(id);
    }

    /** 2D の向き(度、画面の右 = 0、下 = 90)と距離 → 石の真ん中からのずれ(画面の右 = -X、上 = 奥 +Z)。 */
    private static float dx(double deg, double r) {
        return (float) (-Math.cos(Math.toRadians(deg)) * r * K);
    }

    private static float dz(double deg, double r) {
        return (float) (-Math.sin(Math.toRadians(deg)) * r * K);
    }

    private double rf() {
        return JewelGame.TARGET_R * Math.cos(Math.PI / game.facets);
    }

    private boolean facetDone(int k) {
        return game.extentAt(game.facetDeg(k)) - game.apothem(k) <= game.band() * 0.5;
    }

    /** 研磨盤に一番近い面のずれ(度)と、その面の残り。 */
    private double[] upFacet() {
        double bestD = 999, left = 0;
        for (int k = 0; k < game.facets; k++) {
            double d = ((game.facetDeg(k) - game.upDeg()) % 360 + 540) % 360 - 180;
            if (Math.abs(d) < Math.abs(bestD)) {
                bestD = d;
                left = game.extentAt(game.facetDeg(k)) - game.apothem(k);
            }
        }
        return new double[] {bestD, left};
    }

    /** まだ削る面のうち、研磨盤に一番近い面(無ければ -1)とずれ。 */
    private double[] bestFacet() {
        int best = -1;
        double delta = 0;
        for (int k = 0; k < game.facets; k++) {
            if (facetDone(k)) continue;
            double d = ((game.facetDeg(k) - game.upDeg()) % 360 + 540) % 360 - 180;
            if (best < 0 || Math.abs(d) < Math.abs(delta)) {
                best = k;
                delta = d;
            }
        }
        return new double[] {best, delta};
    }

    private void sync() {
        if (seenStage != game.stage) seenStage = game.stage;
        // 研磨盤: 今の削り面へ寄る・削る間は回って火花
        double ext = game.stage == JewelGame.CUT ? game.extent() : rf();
        node("wheel").ifPresent(n -> {
            n.moveTo(0F, 0F, (float) ((ext - 41) * K), 0.08F);
            n.spin(0F, 0F, game.grinding ? 720F : 90F);
        });
        if (game.grinding && game.time % 2 == 0) {
            view.spawnParticles(DiegesisParticles.SPARK, new Vector3f(GEM_X, GEM_Y + H / 2, GEM_Z + (float) (ext * K)), new Vector3f(0F, 3F, -3F), 0.6F, 4, 0xFFFFE0A0);
            if (game.time % 6 == 0) sound(SoundEvents.GRINDSTONE_USE, 1.6F, 0.15F);
        }
        // 磨き: 布が石の上を回る
        node("cloth").ifPresent(n -> {
            if (game.stage == JewelGame.POLISH && game.polishTicks >= 0) {
                double a = game.time * 0.6;
                n.moveTo(GEM_X - CLOTH[0] + (float) Math.cos(a) * 1.8F, GEM_Y + H - CLOTH[1], GEM_Z - CLOTH[2] + (float) Math.sin(a) * 1.8F, 0.05F);
                if (game.time % 3 == 0) view.spawnParticles(DiegesisParticles.GLINT, new Vector3f(GEM_X, GEM_Y + H + 0.2F, GEM_Z), new Vector3f(0F, 0.5F, 0F), 2.5F, 2, 0);
            } else {
                n.moveTo(0F, 0F, 0F, 0.3F);
            }
        });
        buildGem();
    }

    /** 石の形(上面・横)、狙いの金の線、残りの面の金の粒、欠けとひびの印を作り直す。 */
    private void buildGem() {
        MeshShape.Builder b = MeshShape.builder();
        double band = game.band();
        int n = JewelGame.SAMPLES;
        int side = game.heat > JewelGame.HEAT_CRACK * 0.75 ? SW_HOTTER : game.heat > JewelGame.HEAT_CRACK * 0.4 ? SW_HOT : SW_SIDE;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double a0 = i * JewelGame.STEP_DEG + game.angle, a1 = j * JewelGame.STEP_DEG + game.angle;
            float x0 = dx(a0, game.r[i]), z0 = dz(a0, game.r[i]), x1 = dx(a1, game.r[j]), z1 = dz(a1, game.r[j]);
            boolean chip = game.r[i] < game.targetR(i * JewelGame.STEP_DEG) - 2 * band;
            tri(b, 0F, H, 0F, x0, H, z0, x1, H, z1, chip ? SW_CHIP : SW_TOP);
            quad(b, x0, 0F, z0, x0, H, z0, x1, H, z1, x1, 0F, z1, chip ? SW_CHIP : side);
        }
        node("gem").ifPresent(g -> g.setShape(b.build(), SHEET, game.stage == JewelGame.POLISH || game.heat > JewelGame.HEAT_CRACK * 0.4));
        MeshShape.Builder m = MeshShape.builder();
        if (game.stage == JewelGame.CUT) {
            float y = H + 0.03F;
            for (int i = 0; i < n; i++) {   // 狙いの形(金の線)
                int j = (i + 1) % n;
                double t0 = i * JewelGame.STEP_DEG, t1 = j * JewelGame.STEP_DEG;
                double a0 = t0 + game.angle, a1 = t1 + game.angle;
                double r0 = game.targetR(t0), r1 = game.targetR(t1);
                boolean ok = Math.abs(game.r[i] - r0) <= band;
                flat(m, dx(a0, r0 - band), dz(a0, r0 - band), dx(a0, r0 + band), dz(a0, r0 + band),
                        dx(a1, r1 + band), dz(a1, r1 + band), dx(a1, r1 - band), dz(a1, r1 - band), y, ok ? SW_GREEN : SW_GOLD);
            }
            for (int k = 0; k < game.facets; k++) {   // 残りの面の金の粒(揃った面は緑)
                double a = game.facetDeg(k) + game.angle;
                float cx = dx(a, JewelGame.ROUGH_R + 6), cz = dz(a, JewelGame.ROUGH_R + 6), s = 0.35F;
                cube(m, cx - s, 0.2F, cz - s, cx + s, 0.2F + 2 * s, cz + s, facetDone(k) ? SW_GREEN : SW_GOLD);
            }
            for (int c = 0; c < Math.min(game.cracks, game.crackDeg.length); c++) {   // ひび(黒い筋)
                double a = game.crackDeg[c] + game.angle;
                float ex = dx(a, game.extentAt(game.crackDeg[c]) * 0.9), ez = dz(a, game.extentAt(game.crackDeg[c]) * 0.9);
                float px = -ez * 0.04F, pz = ex * 0.04F;
                flat(m, -px, -pz, px, pz, ex + px, ez + pz, ex - px, ez - pz, H + 0.05F, SW_CRACK);
            }
        }
        node("marks").ifPresent(g -> g.setShape(m.build(), SHEET, true));
    }

    private static void corner(MeshShape.Builder b, float x, float y, float z, int sw, float nx, float ny, float nz) {
        float u = ((sw % 4) * 4 + 2) / 16F, v = ((sw / 4) * 4 + 2) / 16F;
        b.corner(x, y, z, u, v, nx, ny, nz);
    }

    /** 三角(上向き。外から見て反時計回りに並べ直す)。 */
    private static void tri(MeshShape.Builder b, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, int sw) {
        float ny = (bz - az) * (cx - ax) - (bx - ax) * (cz - az);
        if (ny < 0) {   // 下向きなら b と c を入れ替える
            float tx = bx, ty = by, tz = bz;
            bx = cx;
            by = cy;
            bz = cz;
            cx = tx;
            cy = ty;
            cz = tz;
        }
        corner(b, ax, ay, az, sw, 0, 1, 0);
        corner(b, bx, by, bz, sw, 0, 1, 0);
        corner(b, cx, cy, cz, sw, 0, 1, 0);
        corner(b, cx, cy, cz, sw, 0, 1, 0);
    }

    /** 横の面(外向き)。 */
    private static void quad(MeshShape.Builder b, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, int sw) {
        float ux = bx - ax, uy = by - ay, uz = bz - az, vx = cx - ax, vy = cy - ay, vz = cz - az;
        float nx = uy * vz - uz * vy, nz = ux * vy - uy * vx;
        float mx = (ax + cx) / 2, mz = (az + cz) / 2;
        if (nx * mx + nz * mz < 0) {   // 内向きなら逆に
            quad(b, dx, dy, dz, cx, cy, cz, bx, by, bz, ax, ay, az, sw);
            return;
        }
        float len = (float) Math.max(1e-6, Math.hypot(nx, nz));
        corner(b, ax, ay, az, sw, nx / len, 0, nz / len);
        corner(b, bx, by, bz, sw, nx / len, 0, nz / len);
        corner(b, cx, cy, cz, sw, nx / len, 0, nz / len);
        corner(b, dx, dy, dz, sw, nx / len, 0, nz / len);
    }

    /** 平らな四角(高さ y、上向き)。 */
    private static void flat(MeshShape.Builder b, float x0, float z0, float x1, float z1, float x2, float z2, float x3, float z3, float y, int sw) {
        tri(b, x0, y, z0, x1, y, z1, x2, y, z2, sw);
        tri(b, x0, y, z0, x2, y, z2, x3, y, z3, sw);
    }

    private static void cube(MeshShape.Builder b, float x0, float y0, float z0, float x1, float y1, float z1, int sw) {
        flat(b, x0, z0, x1, z0, x1, z1, x0, z1, y1, sw);
        quad(b, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, sw);
        quad(b, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, sw);
        quad(b, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, sw);
        quad(b, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, sw);
    }

    // ---- 案内

    private boolean allDone() {
        for (int k = 0; k < game.facets; k++) if (!facetDone(k)) return false;
        return true;
    }

    private void outline() {
        StationGuide.Pointer p = begun && running() ? pointer() : null;
        String id = p == null || p.node().isEmpty() ? null : p.node();
        if (Objects.equals(id, outlined)) return;
        if (outlined != null) node(outlined).ifPresent(n -> n.setOutlined(false));
        if (id != null) node(id).ifPresent(n -> n.setOutlined(true));
        outlined = id;
    }

    private StationGuide.Pointer pointer() {
        Vec3 wheel = new Vec3(GEM_X, GEM_Y + H + 1F, GEM_Z + (float) ((game.stage == JewelGame.CUT ? game.extent() : rf()) * K));   // 削っている所(石の奥の縁)
        if (game.stage == JewelGame.POLISH) {
            return at(game.polishTicks < 0 ? "gem" : "", new Vec3(GEM_X, GEM_Y + H + 1.5F, GEM_Z), game.polishTicks < 0 ? "mmmo.jewel3d.do.polish" : "mmmo.jewel3d.do.polishing", false);
        }
        if (game.stage != JewelGame.CUT) return null;
        if (game.heat > JewelGame.HEAT_CRACK * 0.75) return at("", wheel, "mmmo.jewel3d.do.hot", true);
        double[] up = upFacet();
        if (game.grinding) return at("", wheel, up[1] <= game.band() * 0.5 ? "mmmo.jewel3d.do.stop" : "mmmo.jewel3d.do.grinding", up[1] <= game.band() * 0.5);
        double[] best = bestFacet();
        if (best[0] < 0) return at("", new Vec3(GEM_X, GEM_Y + H + 1.5F, GEM_Z), "mmmo.jewel3d.do.finish", false);
        if (Math.abs(up[0]) <= 1.0 && up[1] > game.band() * 0.5) return at("gem", new Vec3(GEM_X, GEM_Y + H + 1.5F, GEM_Z), "mmmo.jewel3d.do.grind", false);
        // 金の粒を研磨盤へ: 近い向きのつまみを指す(ずれが正 = 時計回りに回す = 右のつまみ)
        boolean right = best[1] < 0;
        if (Math.abs(best[1]) <= 6) return at("", new Vec3(GEM_X, GEM_Y + H + 1.5F, GEM_Z), "mmmo.jewel3d.do.fine", false);
        float[] kn = right ? KNOB_RIGHT : KNOB_LEFT;
        return at(right ? "knob_right" : "knob_left", new Vec3(kn[0], kn[1] + 3.2F, kn[2]), "mmmo.jewel3d.do.turn", false);
    }

    private StationGuide.Pointer at(String node, Vec3 scene, String key, boolean warn) {
        Optional<Vector2f> s = screen(view.toWorld((float) scene.x, (float) scene.y, (float) scene.z));
        return s.map(v -> new StationGuide.Pointer(node, v.x, v.y, Component.translatable(key), warn)).orElse(new StationGuide.Pointer(node, -100, -100, Component.translatable(key), warn));
    }

    /** 磨きの艶が金の帯の真ん中に来るまでの tick(押している時だけ。過ぎたら負)。 */
    private double polishLeft() {
        if (game.polishTicks < 0) return Double.NaN;
        double p = game.polish;
        int t = game.polishTicks, n = 0;
        if (p >= JewelGame.POLISH_IDEAL) {
            int back = 0;
            double q = p;
            while (q > JewelGame.POLISH_IDEAL && t - back > 0) {
                back++;
                q -= JewelGame.POLISH_START + JewelGame.POLISH_ACCEL * (t - back);
            }
            return -back;
        }
        while (p < JewelGame.POLISH_IDEAL && n < 200) {
            p += JewelGame.POLISH_START + JewelGame.POLISH_ACCEL * (t + n);
            n++;
        }
        return n;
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
            if (start != null && !begun && running()) return true;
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
            if (game.stage == JewelGame.CUT && result == null && !sent) drawWheelMark(g);
            if (game.stage == JewelGame.POLISH && result == null && !sent) drawPolishRing(g);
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
                StationGuide.card(g, font, sw, sh, Component.translatable("mmmo.jewel3d.goal.title"),
                        List.of(Component.translatable("mmmo.jewel3d.goal.1"), Component.translatable("mmmo.jewel3d.goal.2"),
                                Component.translatable("mmmo.jewel3d.goal.3")), age);
            }
            if (quitWarn > 0) UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.quit_warn"), sw / 2, sh - BTN_H - 24, 0xFFFF6040);
        }

        private void drawTop(GuiGraphics g, Font font, int sw) {
            if (result != null) return;
            String[] keys = {"mmmo.jewel.stage.cut", "mmmo.jewel.stage.polish"};
            int w = 74, gap = 6, x = sw / 2 - (2 * w + gap) / 2, y = 6;
            for (int k = 0; k < 2; k++) {
                boolean now = game.stage == k, past = game.stage > k;
                g.fill(x, y, x + w, y + 12, now ? 0xE08A2E14 : past ? 0xC06E5A3A : 0x90302820);
                Component label = Component.literal((k + 1) + " ").append(Component.translatable(keys[k]));
                UiDraw.textCentered(g, font, label, x + w / 2, y + 2, now || past ? 0xFFF2E6CC : 0xFFA89880);
                x += w + gap;
            }
        }

        private void drawLeft(GuiGraphics g, Font font) {
            if (result != null || sent) return;
            int x = 8, y = 30, w = 110;
            g.fill(x - 4, y - 4, x + w + 4, y + 62, 0x90000000);
            if (game.stage == JewelGame.CUT) {
                int done = 0;
                for (int k = 0; k < game.facets; k++) if (facetDone(k)) done++;
                UiDraw.text(g, font, Component.translatable("mmmo.jewel.facets", done, game.facets), x, y, 0xFFF2E6CC);
                UiDraw.text(g, font, Component.translatable("mmmo.jewel.heat"), x, y + 14, 0xFFC8BCA0);
                g.fill(x, y + 26, x + w, y + 32, 0xFF2A2018);
                float f = (float) Mth.clamp(game.heat / JewelGame.HEAT_CRACK, 0, 1);
                g.fill(x, y + 26, x + Math.round(w * f), y + 32, f > 0.75F ? 0xFFE03020 : f > 0.4F ? 0xFFF09040 : 0xFF80C0F0);
                g.fill(x + Math.round(w * 0.75F), y + 24, x + Math.round(w * 0.75F) + 1, y + 34, 0xFFFF6040);
                if (game.cracks > 0) UiDraw.text(g, font, Component.translatable("mmmo.jewel.cracks", game.cracks), x, y + 40, 0xFFFF6040);
            } else {
                UiDraw.text(g, font, Component.translatable("mmmo.jewel.shine"), x, y, 0xFFF2E6CC);
                g.fill(x, y + 12, x + w, y + 18, 0xFF2A2018);
                int lo = Math.round(w * (float) ((JewelGame.POLISH_IDEAL - JewelGame.POLISH_W[1]) / JewelGame.POLISH_MAX));
                int hi = Math.round(w * (float) ((JewelGame.POLISH_IDEAL + JewelGame.POLISH_W[1]) / JewelGame.POLISH_MAX));
                g.fill(x + lo, y + 12, x + hi, y + 18, 0xFFF0C040);
                g.fill(x, y + 12, x + Math.round(w * (float) (game.polish / JewelGame.POLISH_MAX)), y + 18, 0xC0FFFFFF);
            }
        }

        /** 研磨盤の向き(▼): 石のどこを削るか。 */
        private void drawWheelMark(GuiGraphics g) {
            screen(view.toWorld(GEM_X, GEM_Y + H, GEM_Z + (float) (game.extent() * K))).ifPresent(s -> {
                int cx = Math.round(s.x), cy = Math.round(s.y) - 3;
                int col = game.grinding ? 0xFFFFFFFF : 0xFFF0C040;
                for (int r = 0; r < 4; r++) g.fill(cx - 3 + r, cy - 4 + r, cx + 4 - r, cy - 3 + r, col);
            });
        }

        /** 磨き: 石の上で縮む輪と金の的(押している間。重なったら離す)。 */
        private void drawPolishRing(GuiGraphics g) {
            Optional<Vector2f> c = screen(view.toWorld(GEM_X, GEM_Y + H, GEM_Z));
            if (c.isEmpty()) return;
            int cx = Math.round(c.get().x), cy = Math.round(c.get().y);
            StationGuide.ring(g, cx, cy, 17, 0xFF6A4A10);
            StationGuide.ring(g, cx, cy, 16, 0xFFF0C040);
            double left = polishLeft();
            if (Double.isNaN(left) || left > RING_TICKS) return;
            int r = 16 + (int) Math.round(46.0 * left / RING_TICKS);
            boolean now = Math.abs(game.polish - JewelGame.POLISH_IDEAL) <= JewelGame.POLISH_W[0];
            StationGuide.ring(g, cx, cy, Math.max(4, r) + 1, 0xFF3A2A1A);
            StationGuide.ring(g, cx, cy, Math.max(4, r), now ? 0xFFFFFFFF : 0xFFFFE8B0);
        }

        private void drawButtons(GuiGraphics g, Font font, int sw, int sh, int mx, int my) {
            List<Btn> row = new ArrayList<>();
            int y = sh - BTN_H - 6;
            if (game.stage == JewelGame.CUT) row.add(new Btn(0, y, BTN_W, BTN_H, Component.translatable("mmmo.jewel.finish"), () -> in(JewelGame.IN_FINISH, 0)));
            row.add(new Btn(0, y, 86, BTN_H, Component.translatable("mmmo.forge.auto"), JewelBehavior.this::auto));
            row.add(new Btn(0, y, 56, BTN_H, Component.translatable("mmmo.forge.quit_button"), JewelBehavior.this::askQuit));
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
            int w = 210, h = 120, x = sw / 2 - w / 2, y = sh / 2 - h / 2 - 16;
            g.fill(x, y, x + w, y + h, 0xF0100A06);
            g.fill(x, y, x + w, y + 1, 0xFFF0C040);
            g.fill(x, y + h - 1, x + w, y + h, 0xFFF0C040);
            int grade = result.grade();
            if (grade < 0) {
                UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.failed"), sw / 2, y + 50, 0xFFF2E6CC);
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
                if (game.stage == JewelGame.DONE) {
                    List<Component> parts = new ArrayList<>();
                    parts.add(Component.translatable("mmmo.jewel.part.cut", Math.round(game.cutScore() * 100)));
                    parts.add(Component.translatable("mmmo.jewel.part.polish", Math.round(game.polishScore() * 100)));
                    if (game.flaws() > 0) parts.add(Component.translatable("mmmo.jewel.result.flaws", game.cracks, game.chips()));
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

    /** 登録(クライアントの準備で 1 度。Diegesis が入っている時だけ呼ぶ)。 */
    static void register() {
        DiegesisClient.registerBehavior(JewelStations.ID, JewelBehavior::new);
    }
}
