package com.mmmo.client.diegesis;

import com.mmmo.Mmmo;
import com.mmmo.client.ui.CookStage;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiText;
import com.mmmo.craft.CraftLine;
import com.mmmo.craft.diegesis.ForgeStations;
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
 * 鍛冶の台の 3D の場面(Diegesis。任意)。中身は 2D の ForgeScreen と同じ {@link ForgeGame} を手元で回し、入力の記録を
 * 今まで通り {@link ForgeActionPayload#FINISH} で送る(点はサーバーが再生して付ける)。場面の配置は tools/gen_diegesis_forge.py と揃える。
 * 鉄(弓は木)のマスは金床の上に並び、長さ = 2D の柱の高さ。金の線 = 狙い。マスを長押しで溜めて離すと槌で打つ(木は小刀で削る)。
 * ふいご = クリックか Space、取り出す T・炉へ戻す R・仕上げる F。焼き入れは桶のクリック(1 水・2 油)で選び、縮む輪が金の輪に重なったら Space。2026-12-12。
 */
final class ForgeBehavior implements StationBehavior, CookStage.Sink {

    // ---- 場面の配置(tools/gen_diegesis_forge.py)
    private static final float BLADE_X = 12F, BLADE_Y = 13F, BLADE_Z = 6.8F;
    private static final float ROW = 10F, SLOT_W = ROW / 9F, GAP = 0.06F, LEN = 5.5F, THICK = 0.8F;   // マスの並ぶ幅・場面の当たりの枠(9 個)
    private static final float BASE_TOP = 8F;
    private static final float[] HAMMER_REST = {3F, BASE_TOP, 8.6F};
    private static final float[] FURNACE = {12F, BASE_TOP, 12.4F};
    private static final float[] WATER = {6.6F, BASE_TOP, 12.2F};
    private static final float[] OIL = {2.6F, BASE_TOP, 12.2F};
    private static final float[] BELLOWS = {15F, BASE_TOP, 7.6F};
    private static final ResourceLocation SHEET = Mmmo.id("block/diegesis/forge_sheet");
    // 色見本(gen_diegesis_forge.py の SWATCHES)
    private static final int SW_COLD = 0, SW_DARK = 1, SW_RED = 2, SW_ORANGE = 3, SW_YELLOW = 4, SW_WHITE_HOT = 5, SW_GOLD = 6, SW_WHITE = 7,
            SW_CRACK_RED = 8, SW_CRACK = 9, SW_WOOD = 10, SW_KNOT = 13, SW_GREEN = 12;
    private static final int QUENCH_RING_TICKS = 24;
    private static final int QUIT_CONFIRM = 60, RESULT_WAIT = 200;
    private static final int BTN_W = 96, BTN_H = 16;
    public static final ResourceLocation OIL_LIQUID = Mmmo.id("forge_oil");
    private static final ResourceLocation WATER_LIQUID = Mmmo.id("forge_water");

    private final StationView view;
    private ForgeStartPayload start;
    private ForgeGame game;
    private final List<Integer> log = new ArrayList<>();
    private boolean sent, backSent, begun;
    private ForgeResultPayload result;
    private int quitWarn, resultAge, waitTicks, age;
    private int lastHitSeen = -100, seenStage = -1, seenMedium, strikeAnim;
    private boolean dipSeen;
    private String outlined;
    private final List<Pop> pops = new ArrayList<>();
    private final List<Btn> buttons = new ArrayList<>();

    private record Pop(Vec3 at, Component text, int color, int[] life) {}

    private record Btn(int x, int y, int w, int h, Component text, Runnable run) {
        boolean in(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    ForgeBehavior(StationView view) {
        this.view = view;
    }

    private boolean wood() {
        return game.setup.kind() == ForgeGame.WOOD;
    }

    // ---- 始まりと終わり

    @Override
    public void onOpen(StationView v) {
        take();
        v.showOverlay(new Hud());
    }

    private void take() {
        if (start != null) return;
        ForgeStartPayload p = CookStage.take(this, CraftLine.SMITH);
        if (p == null) return;
        start = p;
        game = new ForgeGame(p.setup());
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
    }

    private void send(int kind) {
        boolean fin = kind == ForgeActionPayload.FINISH;
        PacketDistributor.sendToServer(new ForgeActionPayload(start.session(), kind, fin ? List.copyOf(log) : List.of(), fin ? game.time : 0));
        if (kind == ForgeActionPayload.BACK) backSent = true;
    }

    private boolean running() {
        return start != null && !sent && result == null && game.stage != ForgeGame.DONE;
    }

    // ---- 入力

    private void in(int type, int arg) {
        if (!running() || !begun) return;
        log.add(ForgeGame.pack(game.time, type, arg));
        game.input(type, arg);
        switch (type) {
            case ForgeGame.IN_PUMP -> {
                sound(SoundEvents.FIRECHARGE_USE, 1.7F, 0.18F);
                node("bellows").ifPresent(n -> n.shake(0.25F, 0.3F));
                view.spawnParticles(DiegesisParticles.SPARK, "fire", 10, 0xFFFFB040);
            }
            case ForgeGame.IN_TAKE -> sound(SoundEvents.ARMOR_EQUIP_CHAIN.value(), 0.8F, 0.6F);
            case ForgeGame.IN_REHEAT -> sound(SoundEvents.FIRE_AMBIENT, 1.0F, 0.6F);
            case ForgeGame.IN_TEST -> sound(SoundEvents.CROSSBOW_LOADING_END.value(), 0.9F, 0.5F);
            case ForgeGame.IN_WATER, ForgeGame.IN_OIL -> sound(SoundEvents.BUCKET_FILL, 1.2F, 0.4F);
            case ForgeGame.IN_DIP -> sound(SoundEvents.LAVA_EXTINGUISH, 0.9F, 0.8F);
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
        switch (game.stage) {
            case ForgeGame.BELLOWS -> {
                if (id.equals("bellows") || id.equals("furnace")) in(ForgeGame.IN_PUMP, 0);
            }
            case ForgeGame.HAMMER, ForgeGame.CARVE -> {
                if (id.startsWith("cell_")) {
                    int i = id.charAt(5) - '0';
                    if (i >= 0 && i < game.value.length) in(ForgeGame.IN_PRESS, i);
                } else if (id.equals("furnace") && game.stage == ForgeGame.HAMMER) {
                    in(ForgeGame.IN_REHEAT, 0);
                }
            }
            case ForgeGame.QUENCH -> {
                if (game.quenchMedium == 0 && id.equals("water")) in(ForgeGame.IN_WATER, 0);
                else if (game.quenchMedium == 0 && id.equals("oil")) in(ForgeGame.IN_OIL, 0);
                else if (game.quenchMedium != 0 && (id.equals("water") || id.equals("oil"))) in(ForgeGame.IN_DIP, 0);
            }
            default -> {}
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
            if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) begin();
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_SPACE -> {
                if (game.stage == ForgeGame.BELLOWS) in(ForgeGame.IN_PUMP, 0);
                else if (game.stage == ForgeGame.QUENCH && game.quenchMedium != 0) in(ForgeGame.IN_DIP, 0);
            }
            case GLFW.GLFW_KEY_T -> in(ForgeGame.IN_TAKE, 0);
            case GLFW.GLFW_KEY_R -> in(ForgeGame.IN_REHEAT, 0);
            case GLFW.GLFW_KEY_F -> in(ForgeGame.IN_FINISH, 0);
            case GLFW.GLFW_KEY_1 -> in(ForgeGame.IN_WATER, 0);
            case GLFW.GLFW_KEY_2 -> in(ForgeGame.IN_OIL, 0);
            default -> {
                return false;
            }
        }
        return true;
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
        if (game.stage == ForgeGame.DONE && !sent) {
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
            if (game.pressTime >= 0) {   // 離したら打つ・削る(場面は押した時しか知らせない)
                long win = Minecraft.getInstance().getWindow().getWindow();
                if (GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) in(ForgeGame.IN_RELEASE, 0);
            }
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
        if (game.lastHitTime != lastHitSeen && game.lastHitCell >= 0) {
            lastHitSeen = game.lastHitTime;
            int i = game.lastHitCell;
            Vec3 at = view.toWorld(cellX(i), BLADE_Y + 2F, BLADE_Z - len(game.value[i]));
            if (wood()) {
                sound(SoundEvents.AXE_STRIP, 1.4F, 0.4F);
                view.spawnParticles(DiegesisParticles.DUST, new Vector3f(cellX(i), BLADE_Y + THICK, BLADE_Z - len(game.value[i])), new Vector3f(0F, 2F, -1F), 0.5F, 10, 0xFFC09060);
            } else {
                strikeAnim = 3;
                sound(SoundEvents.ANVIL_PLACE, 1.4F + (float) (Math.random() * 0.2), 0.35F);
                view.spawnParticles(DiegesisParticles.SPARK, new Vector3f(cellX(i), BLADE_Y + THICK, BLADE_Z - len(game.value[i]) / 2F), new Vector3f(0F, 5F, -2F), 0.8F, 14, 0xFFFFC060);
            }
            if (game.lastHitCracked) {
                pop(at, Component.translatable("mmmo.forge.pop.crack"), 0xE03020, 26);
                sound(SoundEvents.ITEM_BREAK, 0.8F, 0.5F);
            } else if (Math.abs(game.value[i] - game.target[i]) <= game.setup.band() * 0.35) {
                pop(at, Component.translatable("mmmo.forge.pop.perfect"), 0xF0C040, 24);
            }
        }
        if (game.stage == ForgeGame.DONE && game.dippedAt >= 0 && !dipSeen) {
            dipSeen = true;
            String tub = game.quenchMedium == 1 ? "water" : "oil";
            float[] t = game.quenchMedium == 1 ? WATER : OIL;
            view.spawnParticles(DiegesisParticles.STEAM, new Vector3f(t[0], BASE_TOP + 3.4F, t[2]), new Vector3f(0F, 4F, 0F), 1.4F, 40, 0);
            view.node(tub).ifPresent(n -> n.ripple(0F, 0F, 1F));
        }
    }

    // ---- 場面の部品

    private Optional<NodeView> node(String id) {
        return view.node(id);
    }

    /** マスの幅(数で並ぶ幅を分ける)。 */
    private float cw() {
        return ROW / game.value.length;
    }

    private float cellX(int i) {
        return BLADE_X - (i + 0.5F) * cw();
    }

    private static float len(double value) {
        return (float) (Mth.clamp(value, 0, 110) / 100.0 * LEN);
    }

    private void layout() {
        boolean w = wood();
        for (String id : List.of("anvil", "furnace", "coal", "fire", "bellows", "water", "oil", "steam", "hammer")) node(id).ifPresent(n -> n.setVisible(!w));
        node("bench").ifPresent(n -> n.setVisible(w));
        node("knife").ifPresent(n -> n.setVisible(w));
        for (int i = 0; i < 9; i++) {
            final int k = i;
            final boolean on = i < game.value.length;
            node("cell_" + i).ifPresent(n -> {
                n.setVisible(on);
                if (on) {   // 当たりの枠をマスの幅へ(場面の枠は 9 等分)
                    n.moveTo(cellX(k) - (BLADE_X - (k + 0.5F) * SLOT_W), 0F, 0F, 0F);
                    n.scaleTo(cw() / SLOT_W, 0F);
                }
            });
        }

    }

    private void sync() {
        boolean w = wood();
        if (seenStage != game.stage || seenMedium != game.quenchMedium) {
            placeBlade();
            seenStage = game.stage;
            seenMedium = game.quenchMedium;
        }
        // 火
        if (!w) {
            float f = (float) Mth.clamp((game.fire - 200) / 800, 0, 1);
            node("fire").ifPresent(n -> {
                n.setEmitRate(4F + 30F * f);
                n.setLight(Math.round(5 + 10 * f));
            });
            node("coal").ifPresent(n -> n.setTint(lerp(0xFF806050, 0xFFFFFFFF, f)));
            node("glow").ifPresent(n -> n.setLight(game.stage == ForgeGame.HAMMER && game.heat >= 450 ? (int) Math.round(4 + 8 * Mth.clamp((game.heat - 450) / 450, 0, 1)) : 0));
        }
        // 槌・小刀
        String tool = w ? "knife" : "hammer";
        node(tool).ifPresent(n -> {
            if (game.pressTime >= 0 && game.pressCell >= 0) {
                int i = game.pressCell;
                double ch = w ? 0.3 : ForgeGame.charge(game.time - game.pressTime);
                float lift = w ? 0.9F : 1.2F + 3.5F * (float) ch;
                n.moveTo(cellX(i) - HAMMER_REST[0], BLADE_Y + THICK + lift - HAMMER_REST[1], BLADE_Z - len(game.value[i]) / 2F - 0.2F - HAMMER_REST[2], 0.08F);
                if (w && game.time % 2 == 0) view.spawnParticles(DiegesisParticles.DUST, new Vector3f(cellX(i), BLADE_Y + THICK, BLADE_Z - len(game.value[i])), new Vector3f(0F, 1.5F, -1F), 0.4F, 3, 0xFFC09060);
            } else if (strikeAnim > 0) {
                int i = Math.max(0, game.lastHitCell);
                n.moveTo(cellX(i) - HAMMER_REST[0], BLADE_Y + THICK + (strikeAnim == 3 ? 0F : 1.5F) - HAMMER_REST[1], BLADE_Z - len(game.value[i]) / 2F - 0.2F - HAMMER_REST[2], 0.05F);
            } else if (game.time - Math.max(game.lastHitTime, 0) > 10 || game.stage != ForgeGame.HAMMER && game.stage != ForgeGame.CARVE) {
                n.moveTo(0F, 0F, 0F, 0.25F);
            }
        });
        if (strikeAnim > 0) strikeAnim--;
        // 焼き入れ: 入れたら沈める
        if (game.dippedAt >= 0) node("blade").ifPresent(n -> {
            float[] t = game.quenchMedium == 1 ? WATER : OIL;
            n.moveTo(t[0] + 1.75F - BLADE_X, BASE_TOP + 1.2F - BLADE_Y, t[2] + 1F - BLADE_Z, 0.25F);
        });
        node("steam").ifPresent(n -> n.setEmitRate(0F));
        if (!w) {   // 桶の中身の色(場面ができてからでないと効かないので毎 tick)
            node("water").ifPresent(n -> n.showLiquid(WATER_LIQUID, 0.8F));
            node("oil").ifPresent(n -> n.showLiquid(OIL_LIQUID, 0.8F));
        }
        buildMesh();
    }

    /** 鉄の置き場(炉・金床・桶の上)。 */
    private void placeBlade() {
        node("blade").ifPresent(n -> {
            if (wood() || game.stage == ForgeGame.HAMMER || game.stage == ForgeGame.CARVE || game.stage == ForgeGame.QUENCH && game.quenchMedium == 0) {
                n.hopTo(0F, 0F, 0F, 2F, 0.35F);
                n.scaleTo(1F, 0.35F);
            } else if (game.stage == ForgeGame.BELLOWS) {
                n.hopTo(FURNACE[0] + 2F - BLADE_X, BASE_TOP + 3.2F - BLADE_Y, FURNACE[2] + 2.0F - BLADE_Z, 2F, 0.35F);
                n.scaleTo(0.4F, 0.35F);
            } else if (game.stage == ForgeGame.QUENCH) {
                float[] t = game.quenchMedium == 1 ? WATER : OIL;
                n.hopTo(t[0] + 1.75F - BLADE_X, BASE_TOP + 4.6F - BLADE_Y, t[2] + 1F - BLADE_Z, 3F, 0.4F);
                n.scaleTo(0.35F, 0.4F);
            }
        });
        node("marks").ifPresent(n -> n.setVisible(game.stage == ForgeGame.HAMMER || game.stage == ForgeGame.CARVE));
        boolean cells = game.stage == ForgeGame.HAMMER || game.stage == ForgeGame.CARVE;
        for (int i = 0; i < game.value.length; i++) node("cell_" + i).ifPresent(c -> c.setEnabled(cells));
    }

    /** 鉄(木)の形と、狙いの金の線・打った時の見込みを作り直す。 */
    private void buildMesh() {
        boolean w = wood();
        double heat = game.stage == ForgeGame.QUENCH && game.quenchMedium != 0 && game.dippedAt < 0 ? game.quenchHeat
                : game.dippedAt >= 0 ? 0 : game.heat;
        int heatSw = w ? SW_WOOD : heatSwatch(heat);
        MeshShape.Builder b = MeshShape.builder();
        for (int i = 0; i < game.value.length; i++) {
            float x1 = -i * cw() - GAP, x0 = -(i + 1) * cw() + GAP;
            float l = Math.max(0.15F, len(game.value[i]));
            int sw = game.cracked[i] ? SW_CRACK : w && game.hardness[i] < 1 ? SW_KNOT : heatSw;
            box(b, x0, 0F, -l, x1, THICK, 0F, sw);
            if (game.cracked[i]) box(b, x0 + 0.1F, THICK, -l * 0.7F, x1 - 0.1F, THICK + 0.03F, -l * 0.6F, SW_CRACK_RED);
        }
        node("blade").ifPresent(n -> n.setShape(b.build(), SHEET, !w && heat >= 300));
        if (game.stage != ForgeGame.HAMMER && game.stage != ForgeGame.CARVE) return;
        MeshShape.Builder m = MeshShape.builder();
        double band = game.setup.band();
        double gain = expectedGain();
        for (int i = 0; i < game.value.length; i++) {
            if (game.cracked[i]) continue;
            float x1 = -i * cw(), x0 = -(i + 1) * cw();
            float t = len(game.target[i]);
            boolean ok = Math.abs(game.value[i] - game.target[i]) <= band;
            box(m, x0, THICK + 0.02F, -t - 0.11F, x1, THICK + 0.14F, -t + 0.11F, ok ? SW_GREEN : SW_GOLD);
            // 帯の端(細い線)
            box(m, x0 + 0.25F, THICK + 0.02F, -len(game.target[i] + band) - 0.03F, x1 - 0.25F, THICK + 0.08F, -len(game.target[i] + band) + 0.03F, SW_GOLD);
            box(m, x0 + 0.25F, THICK + 0.02F, -len(game.target[i] - band) - 0.03F, x1 - 0.25F, THICK + 0.08F, -len(game.target[i] - band) + 0.03F, SW_GOLD);
        }
        if (game.pressTime >= 0 && game.pressCell >= 0 && gain > 0) {   // 打つと伸びる見込み(白、ひびなら赤)
            int c = game.pressCell;
            ghost(m, c, game.value[c] + gain);
            if (!w && ForgeGame.charge(game.time - game.pressTime) >= ForgeGame.STRONG) {
                if (c > 0) ghost(m, c - 1, game.value[c - 1] + gain * ForgeGame.SPREAD);
                if (c < game.value.length - 1) ghost(m, c + 1, game.value[c + 1] + gain * ForgeGame.SPREAD);
            }
        }
        node("marks").ifPresent(n -> n.setShape(m.build(), SHEET, true));
    }

    private void ghost(MeshShape.Builder m, int c, double v) {
        if (game.cracked[c]) return;
        float x1 = -c * cw(), x0 = -(c + 1) * cw(), gl = len(v);
        boolean over = v > game.target[c] + game.setup.band();
        box(m, x0 + 0.1F, THICK + 0.16F, -gl - 0.08F, x1 - 0.1F, THICK + 0.26F, -gl + 0.08F, over ? SW_CRACK_RED : SW_WHITE);
    }

    /** 今の溜めで打った時の伸び(揺らぎ抜き)。木は押している間の削り。 */
    private double expectedGain() {
        if (game.pressTime < 0 || game.pressCell < 0) return 0;
        if (wood()) return 0;
        double ch = ForgeGame.charge(game.time - game.pressTime);
        if (game.heat < ForgeGame.HEAT_RED && ch >= ForgeGame.COLD_CRACK) return 0;
        return (ForgeGame.STRIKE_BASE + ForgeGame.STRIKE_CHARGE * ch) * ForgeGame.heatFactor(game.heat);
    }

    private static int heatSwatch(double heat) {
        if (heat >= ForgeGame.HEAT_BURN) return SW_WHITE_HOT;
        if (heat >= ForgeGame.HEAT_FORGE_HI) return SW_YELLOW;
        if (heat >= ForgeGame.HEAT_FORGE_LO) return SW_ORANGE;
        if (heat >= ForgeGame.HEAT_RED) return SW_RED;
        if (heat >= 300) return SW_DARK;
        return SW_COLD;
    }

    /** 1 色の箱(面は外から見て反時計回り)。 */
    private static void box(MeshShape.Builder b, float x0, float y0, float z0, float x1, float y1, float z1, int sw) {
        float u = ((sw % 4) * 4 + 2) / 16F, v = ((sw / 4) * 4 + 2) / 16F;
        b.corner(x0, y1, z0, u, v, 0, 1, 0).corner(x0, y1, z1, u, v, 0, 1, 0).corner(x1, y1, z1, u, v, 0, 1, 0).corner(x1, y1, z0, u, v, 0, 1, 0);
        b.corner(x0, y0, z0, u, v, 0, -1, 0).corner(x1, y0, z0, u, v, 0, -1, 0).corner(x1, y0, z1, u, v, 0, -1, 0).corner(x0, y0, z1, u, v, 0, -1, 0);
        b.corner(x0, y0, z0, u, v, 0, 0, -1).corner(x0, y1, z0, u, v, 0, 0, -1).corner(x1, y1, z0, u, v, 0, 0, -1).corner(x1, y0, z0, u, v, 0, 0, -1);
        b.corner(x0, y0, z1, u, v, 0, 0, 1).corner(x1, y0, z1, u, v, 0, 0, 1).corner(x1, y1, z1, u, v, 0, 0, 1).corner(x0, y1, z1, u, v, 0, 0, 1);
        b.corner(x0, y0, z0, u, v, -1, 0, 0).corner(x0, y0, z1, u, v, -1, 0, 0).corner(x0, y1, z1, u, v, -1, 0, 0).corner(x0, y1, z0, u, v, -1, 0, 0);
        b.corner(x1, y0, z0, u, v, 1, 0, 0).corner(x1, y1, z0, u, v, 1, 0, 0).corner(x1, y1, z1, u, v, 1, 0, 0).corner(x1, y0, z1, u, v, 1, 0, 0);
    }

    // ---- 案内

    private boolean done(int i) {
        double band = game.setup.band();
        return wood() ? game.value[i] <= game.target[i] + band : game.value[i] >= game.target[i] - band;
    }

    private boolean allDone() {
        for (int i = 0; i < game.value.length; i++) if (!game.cracked[i] && !done(i)) return false;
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

    /** 次にすること(案内の矢印)。無ければ null。 */
    private StationGuide.Pointer pointer() {
        switch (game.stage) {
            case ForgeGame.BELLOWS -> {
                Vec3 bladeAt = new Vec3(FURNACE[0], BASE_TOP + 7.5F, FURNACE[2]);
                if (game.heat >= ForgeGame.HEAT_BURN) return at("furnace", bladeAt, "mmmo.forge3d.do.burn", true);
                if (game.heat >= ForgeGame.HEAT_FORGE_LO) return at("furnace", bladeAt, "mmmo.forge3d.do.take", false);
                if (game.fill() < 0.95) return at("", new Vec3(BELLOWS[0], BASE_TOP + 4F, BELLOWS[2]), "mmmo.forge3d.do.wait_air", false);
                return at("bellows", new Vec3(BELLOWS[0], BASE_TOP + 4F, BELLOWS[2]), "mmmo.forge3d.do.pump", false);
            }
            case ForgeGame.HAMMER, ForgeGame.CARVE -> {
                boolean w = wood();
                if (allDone()) return at("", new Vec3(BLADE_X - 5F, BLADE_Y + 3F, BLADE_Z - 3F), "mmmo.forge3d.do.finish", false);
                if (game.pressTime >= 0 && game.pressCell >= 0) {
                    int c = game.pressCell;
                    Vec3 a = new Vec3(cellX(c), BLADE_Y + 6F, BLADE_Z - 3F);
                    if (w) return at("", a, "mmmo.forge3d.do.carving", false);
                    double ch = ForgeGame.charge(game.time - game.pressTime);
                    if (game.heat < ForgeGame.HEAT_RED && ch >= ForgeGame.COLD_CRACK) return at("", a, "mmmo.forge3d.do.cold_strong", true);
                    if (game.value[c] + expectedGain() > game.target[c] + game.setup.band()) return at("", a, "mmmo.forge3d.do.over", true);
                    return at("", a, ch >= ForgeGame.STRONG ? "mmmo.forge3d.do.release_strong" : "mmmo.forge3d.do.release", false);
                }
                if (!w && game.heat < ForgeGame.HEAT_RED) return at("furnace", new Vec3(FURNACE[0], BASE_TOP + 7.5F, FURNACE[2]), "mmmo.forge3d.do.reheat", true);
                int best = -1;
                double far = 0;
                for (int i = 0; i < game.value.length; i++) {
                    if (game.cracked[i] || done(i)) continue;
                    double d = Math.abs(game.value[i] - game.target[i]);
                    if (d > far) {
                        far = d;
                        best = i;
                    }
                }
                if (best >= 0) {   // マスの真ん中(今の端と金の線の間)を指す
                    float z = BLADE_Z - (len(game.value[best]) + len(game.target[best])) / 2F;
                    return at("cell_" + best, new Vec3(cellX(best), BLADE_Y + 2F, z), w ? "mmmo.forge3d.do.carve" : "mmmo.forge3d.do.strike", false);
                }
                return null;
            }
            case ForgeGame.QUENCH -> {
                if (game.quenchMedium == 0) return at("water", new Vec3(WATER[0], BASE_TOP + 4F, WATER[2]), "mmmo.forge3d.do.pick", false);
                float[] t = game.quenchMedium == 1 ? WATER : OIL;
                double win = game.setup.quenchWindow(game.quenchMedium == 1);
                boolean now = Math.abs(game.quenchHeat - ForgeGame.QUENCH_IDEAL) <= win;
                boolean late = game.quenchHeat > ForgeGame.QUENCH_IDEAL + win;
                return at("", new Vec3(t[0], BASE_TOP + 7F, t[2]), late ? "mmmo.forge3d.do.dip_late" : now ? "mmmo.forge3d.do.dip_now" : "mmmo.forge3d.do.dip_wait", late);
            }
            default -> {
                return null;
            }
        }
    }

    private StationGuide.Pointer at(String node, Vec3 scene, String key, boolean warn) {
        Optional<Vector2f> s = screen(view.toWorld((float) scene.x, (float) scene.y, (float) scene.z));
        return s.map(v -> new StationGuide.Pointer(node, v.x, v.y, Component.translatable(key), warn)).orElse(new StationGuide.Pointer(node, -100, -100, Component.translatable(key), warn));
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
            if (game.stage == ForgeGame.QUENCH && result == null && !sent) drawQuench(g, font);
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
                String k = wood() ? "wood" : "metal";
                StationGuide.card(g, font, sw, sh, Component.translatable("mmmo.forge3d.goal.title." + k),
                        List.of(Component.translatable("mmmo.forge3d.goal." + k + ".1"), Component.translatable("mmmo.forge3d.goal." + k + ".2"),
                                Component.translatable("mmmo.forge3d.goal." + k + ".3")), age);
            }
            if (quitWarn > 0) UiDraw.textCentered(g, font, Component.translatable("mmmo.forge.quit_warn"), sw / 2, sh - BTN_H - 24, 0xFFFF6040);
        }

        private void drawTop(GuiGraphics g, Font font, int sw) {
            if (result != null) return;
            List<String> keys = wood() ? List.of("mmmo.forge.stage.carve") : List.of("mmmo.forge.stage.bellows", "mmmo.forge.stage.hammer", "mmmo.forge.stage.quench");
            int[] stages = wood() ? new int[] {ForgeGame.CARVE} : new int[] {ForgeGame.BELLOWS, ForgeGame.HAMMER, ForgeGame.QUENCH};
            int w = 74, gap = 6, x = sw / 2 - (keys.size() * w + (keys.size() - 1) * gap) / 2, y = 6;
            for (int k = 0; k < keys.size(); k++) {
                boolean now = game.stage == stages[k], past = !now && (game.stage == ForgeGame.DONE || !wood() && order(game.stage) > k);
                g.fill(x, y, x + w, y + 12, now ? 0xE08A2E14 : past ? 0xC06E5A3A : 0x90302820);
                Component label = Component.literal((k + 1) + " ").append(Component.translatable(keys.get(k)));
                UiDraw.textCentered(g, font, label, x + w / 2, y + 2, now || past ? 0xFFF2E6CC : 0xFFA89880);
                x += w + gap;
            }
        }

        private int order(int stage) {
            return stage == ForgeGame.BELLOWS ? 0 : stage == ForgeGame.HAMMER ? 1 : stage == ForgeGame.QUENCH ? 2 : 3;
        }

        private void drawLeft(GuiGraphics g, Font font) {
            if (result != null || sent) return;
            int x = 8, y = 30, w = 124;
            if (wood()) {
                g.fill(x - 4, y - 4, x + w + 4, y + 30, 0x90000000);
                int ok = 0;
                for (int i = 0; i < game.value.length; i++) if (!game.cracked[i] && done(i)) ok++;
                UiDraw.text(g, font, Component.translatable("mmmo.forge3d.cells_done", ok, game.value.length), x, y, 0xFFF2E6CC);
                return;
            }
            g.fill(x - 4, y - 4, x + w + 4, y + 66, 0x90000000);
            double heat = game.stage == ForgeGame.QUENCH ? game.quenchHeat : game.heat;
            UiDraw.text(g, font, Component.translatable("mmmo.forge3d.heat", Component.translatable(colorKey(heat))), x, y, 0xFFF2E6CC);
            // 熱の帯: 冷たい・赤・叩ける(緑の枠)・焼ける
            int gy = y + 12, gh = 8;
            g.fill(x, gy, x + w, gy + gh, 0xFF3A3A40);
            g.fill(x + px(ForgeGame.HEAT_RED, w), gy, x + px(ForgeGame.HEAT_FORGE_LO, w), gy + gh, 0xFFB03020);
            g.fill(x + px(ForgeGame.HEAT_FORGE_LO, w), gy, x + px(ForgeGame.HEAT_FORGE_HI, w), gy + gh, 0xFFE89030);
            g.fill(x + px(ForgeGame.HEAT_FORGE_HI, w), gy, x + px(ForgeGame.HEAT_BURN, w), gy + gh, 0xFFF0D060);
            g.fill(x + px(ForgeGame.HEAT_BURN, w), gy, x + w, gy + gh, 0xFFFFFFFF);
            if (game.stage != ForgeGame.QUENCH) {
                int a = x + px(ForgeGame.HEAT_FORGE_LO, w), b = x + px(ForgeGame.HEAT_FORGE_HI, w);
                g.fill(a, gy - 2, b, gy - 1, 0xFF60E060);
                g.fill(a, gy + gh + 1, b, gy + gh + 2, 0xFF60E060);
            }
            int m = x + px(heat, w);
            g.fill(m - 1, gy - 3, m + 2, gy + gh + 3, 0xFFFFFFFF);
            if (game.stage == ForgeGame.QUENCH && game.quenchMedium == 0) {
                UiDraw.text(g, font, Component.translatable("mmmo.forge3d.water_key").append(" ").append(Component.translatable("mmmo.forge.water_desc")), x, y + 28, 0xFF80C0FF);
                UiDraw.text(g, font, Component.translatable("mmmo.forge3d.oil_key").append(" ").append(Component.translatable("mmmo.forge.oil_desc")), x, y + 40, 0xFFF0C060);
            }
            if (game.stage == ForgeGame.BELLOWS) {
                UiDraw.text(g, font, Component.translatable("mmmo.forge3d.air"), x, y + 28, 0xFFC8BCA0);
                g.fill(x, y + 40, x + w, y + 46, 0xFF2A2018);
                g.fill(x, y + 40, x + (int) Math.round(w * game.fill()), y + 46, game.fill() >= 0.95 ? 0xFF60C0F0 : 0xFF406080);
            } else if (game.stage == ForgeGame.HAMMER && game.pressTime >= 0) {
                double ch = ForgeGame.charge(game.time - game.pressTime);
                UiDraw.text(g, font, Component.translatable(ch >= ForgeGame.STRONG ? "mmmo.forge.strong" : "mmmo.forge3d.charge"), x, y + 28, ch >= ForgeGame.STRONG ? 0xFFF0C040 : 0xFFC8BCA0);
                g.fill(x, y + 40, x + w, y + 46, 0xFF2A2018);
                g.fill(x, y + 40, x + (int) Math.round(w * ch), y + 46, ch >= ForgeGame.STRONG ? 0xFFF0C040 : 0xFFE0E0E0);
            }
        }

        private int px(double heat, int w) {
            return (int) Math.round(w * Mth.clamp(heat / ForgeGame.HEAT_MAX, 0, 1));
        }

        private String colorKey(double heat) {
            if (heat >= ForgeGame.HEAT_BURN) return "mmmo.forge.color.white";
            if (heat >= ForgeGame.HEAT_FORGE_HI) return "mmmo.forge.color.yellow";
            if (heat >= 760) return "mmmo.forge.color.orange";
            if (heat >= ForgeGame.HEAT_FORGE_LO) return "mmmo.forge.color.cherry";
            if (heat >= ForgeGame.HEAT_RED) return "mmmo.forge.color.red";
            return "mmmo.forge.color.dark";
        }

        /** 焼き入れ: 桶の名札(選ぶ前)と、縮む輪(選んだ後)。 */
        private void drawQuench(GuiGraphics g, Font font) {
            if (game.quenchMedium == 0) {   // 桶の上は名前だけ(説明は左の札。並ぶと重なるので)
                label(g, font, WATER, "mmmo.forge3d.water_key", 0xFF80C0FF);
                label(g, font, OIL, "mmmo.forge3d.oil_key", 0xFFF0C060);
                return;
            }
            if (game.dippedAt >= 0) return;
            float[] t = game.quenchMedium == 1 ? WATER : OIL;
            Optional<Vector2f> c = screen(view.toWorld(t[0], BASE_TOP + 3F, t[2]));
            if (c.isEmpty()) return;
            int cx = Math.round(c.get().x), cy = Math.round(c.get().y);
            double win = game.setup.quenchWindow(game.quenchMedium == 1);
            StationGuide.ring(g, cx, cy, 15, 0xFF6A4A10);
            StationGuide.ring(g, cx, cy, 14, 0xFFF0C040);
            double left = (ForgeGame.QUENCH_IDEAL - game.quenchHeat) / ForgeGame.QUENCH_RISE;
            if (left <= QUENCH_RING_TICKS && left >= -win / ForgeGame.QUENCH_RISE) {
                int r = 14 + (int) Math.round(46.0 * left / QUENCH_RING_TICKS);
                boolean now = Math.abs(game.quenchHeat - ForgeGame.QUENCH_IDEAL) <= win;
                StationGuide.ring(g, cx, cy, Math.max(4, r) + 1, 0xFF3A2A1A);
                StationGuide.ring(g, cx, cy, Math.max(4, r), now ? 0xFFFFFFFF : 0xFFFFE8B0);
            }
        }

        private void label(GuiGraphics g, Font font, float[] at, String name, int color) {
            screen(view.toWorld(at[0], BASE_TOP + 3.6F, at[2])).ifPresent(s -> UiDraw.textCentered(g, font, Component.translatable(name), Math.round(s.x), Math.round(s.y) - 12, color));
        }

        private void drawButtons(GuiGraphics g, Font font, int sw, int sh, int mx, int my) {
            List<Btn> row = new ArrayList<>();
            int y = sh - BTN_H - 6;
            switch (game.stage) {
                case ForgeGame.BELLOWS -> row.add(new Btn(0, y, BTN_W, BTN_H, Component.translatable("mmmo.forge.take"), () -> in(ForgeGame.IN_TAKE, 0)));
                case ForgeGame.HAMMER -> {
                    row.add(new Btn(0, y, 80, BTN_H, Component.translatable("mmmo.forge.reheat"), () -> in(ForgeGame.IN_REHEAT, 0)));
                    row.add(new Btn(0, y, 80, BTN_H, Component.translatable("mmmo.forge.finish"), () -> in(ForgeGame.IN_FINISH, 0)));
                }
                case ForgeGame.QUENCH -> {
                    if (game.quenchMedium == 0) {
                        row.add(new Btn(0, y, 60, BTN_H, Component.translatable("mmmo.forge3d.water_key"), () -> in(ForgeGame.IN_WATER, 0)));
                        row.add(new Btn(0, y, 60, BTN_H, Component.translatable("mmmo.forge3d.oil_key"), () -> in(ForgeGame.IN_OIL, 0)));
                    } else {
                        row.add(new Btn(0, y, BTN_W, BTN_H, Component.translatable("mmmo.forge.dip"), () -> in(ForgeGame.IN_DIP, 0)));
                    }
                }
                case ForgeGame.CARVE -> {
                    row.add(new Btn(0, y, 70, BTN_H, Component.translatable("mmmo.forge.test"), () -> in(ForgeGame.IN_TEST, 0)));
                    row.add(new Btn(0, y, 80, BTN_H, Component.translatable("mmmo.forge.finish"), () -> in(ForgeGame.IN_FINISH, 0)));
                }
                default -> {}
            }
            row.add(new Btn(0, y, 86, BTN_H, Component.translatable("mmmo.forge.auto"), ForgeBehavior.this::auto));
            row.add(new Btn(0, y, 56, BTN_H, Component.translatable("mmmo.forge.quit_button"), ForgeBehavior.this::askQuit));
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
            int w = 210, h = 136, x = sw / 2 - w / 2, y = sh / 2 - h / 2 - 16;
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
                List<Component> parts = new ArrayList<>();
                if (game.stage == ForgeGame.DONE) {
                    if (wood()) {
                        parts.add(Component.translatable("mmmo.forge.part.carve", Math.round(game.hammerScore() * 100)));
                    } else {
                        parts.add(Component.translatable("mmmo.forge.part.heat", Math.round(game.heatScore() * 100)));
                        parts.add(Component.translatable("mmmo.forge.part.hammer", Math.round(game.hammerScore() * 100)));
                        parts.add(Component.translatable("mmmo.forge.part.quench", Math.round(game.quenchScore() * 100)));
                        if (game.waterBonus()) parts.add(Component.translatable("mmmo.forge.result.water"));
                        if (game.burnTicks > 0) parts.add(Component.translatable("mmmo.forge.result.burn"));
                        if (game.reheats > ForgeGame.FREE_REHEATS) parts.add(Component.translatable("mmmo.forge.result.reheats", game.reheats));
                    }
                    if (game.cracks() > 0) parts.add(Component.translatable("mmmo.forge.result.cracks", game.cracks()));
                }
                int ly = y + 52;
                for (Component c : parts) {
                    UiDraw.textCentered(g, font, c, sw / 2, ly, 0xFFC8BCA0);
                    ly += 10;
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
        DiegesisClient.registerLiquid(OIL_LIQUID, LiquidLook.of(0xE0C89030));
        DiegesisClient.registerLiquid(WATER_LIQUID, LiquidLook.of(0xD03F76E4));
        DiegesisClient.registerBehavior(ForgeStations.ID, ForgeBehavior::new);
    }
}
