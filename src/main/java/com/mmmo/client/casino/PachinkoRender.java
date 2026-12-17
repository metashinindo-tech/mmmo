package com.mmmo.client.casino;

import com.mmmo.Mmmo;
import com.mmmo.casino.Casino;
import com.mmmo.casino.Slots;
import com.mmmo.casino.WinTier;
import com.mmmo.casino.pachinko.Pachinko;
import com.mmmo.casino.pachinko.PachinkoBlock;
import com.mmmo.casino.pachinko.PachinkoPayload;
import com.mmmo.casino.pachinko.PinballBoard;
import com.mmmo.casino.pachinko.PinballInputPayload;
import com.mmmo.core.registry.ModBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

/**
 * ピンボール台の見た目と操作(依頼者の指示 2026-11-26「パチンコはピンボールに変えて」。名前はパチンコのまま)。
 * <ul>
 *   <li>自分の台: 始まったら、こちらで PinballBoard を毎フレーム進める(フリッパーに遅れが出ない)。左右クリックは横取りしてフリッパーにし、
 *       入力が変わった刻みと、進めた刻みをサーバーへ送る(PinballInputPayload)。点数とコインはサーバーの計算が正</li>
 *   <li>周りの人の台: サーバーが進めた所までの入力(PachinkoPayload の COMMIT・SYNC)で、同じ計算をして描く</li>
 *   <li>盤面: 壁・スリングショット・的・柱・バンパー(魔物の絵柄)・当たりの穴(光ると苔狼の王)・フリッパー・発射の溜め・玉。当たった物は光り、音が鳴る(バニラの音)</li>
 * </ul>
 * 自分の点数・操作の説明は PachinkoHud。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class PachinkoRender {

    private static final ResourceLocation WHITE = Mmmo.id("textures/gui/casino/white.png"), CHIP = Mmmo.id("textures/gui/casino/chip.png");
    private static final double RANGE = 32;
    /** 盤面(模型の単位 = 1/16 ブロック): 左下の角(客から見て。左下のブロックの中心が原点)と、ガラスの面の手前。 */
    private static final float LEFT = -0.5F + 2F / 16F, BOTTOM = 7F / 16F, FACE = 5F / 16F + 0.004F, PX = 1F / 16F;
    /** 結果の字を出しておく長さ(tick)、当たった物が光る長さ(刻み)。 */
    private static final int END_TICKS = 100, FLASH_SUB = 3 * PinballBoard.SUB;
    /** バンパーの絵柄(Slots.SYMBOLS の番号)と色。 */
    private static final int[] BUMPER_SYMBOL = {0, 1, 2}, BUMPER_COLOR = {0xFFE05080, 0xFF8060E0, 0xFFE09040};

    /** 台 1 つの様子。 */
    private static final class View {
        String user = "";
        PinballBoard.Game game;
        long seed;
        boolean mine;
        /** 自分の台: 始まった時刻(実際の時刻のミリ秒。一時停止の間は後ろへずらす)、今の入力、まだ送っていない入力の変わり目。 */
        long startMs;
        int bits;
        final List<int[]> outbox = new ArrayList<>();
        /** 周りの台: 届いた入力の変わり目と、進めてよい刻み。 */
        final TreeMap<Integer, Integer> changes = new TreeMap<>();
        int upTo, specBits;
        long endScore = -1, endCoins, endAt = -1;
        /** 読んだ出来事の数、フリッパーが上がっていたか(押した・離した音)。 */
        int evSeen;
        boolean upL, upR;
        /** 玉の残像(玉ごとに直近の場所)。 */
        final double[][] trail = new double[PinballBoard.MAX_BALLS][TRAIL * 2];
        final int[] trailN = new int[PinballBoard.MAX_BALLS];
        final List<Spark> sparks = new ArrayList<>();
        final List<Popup> popups = new ArrayList<>();
        /** 大きな字(台の上)と出した時刻(ミリ秒)、台の揺れの強さと出した時刻。 */
        Component msg;
        int msgColor;
        long msgAt, shakeAt;
        double shake;
    }

    /** 火花 1 つ(盤面の座標。秒で動く)。 */
    private static final class Spark {
        double x, y, vx, vy, life, age;
        int color;
    }

    /** 盤面に浮かぶ点数。 */
    private static final class Popup {
        double x, y, age;
        String text;
        int color;
    }

    /** 残像の数、字を出す長さ(ミリ秒)。 */
    private static final int TRAIL = 6, MSG_MS = 1800;

    private static final Map<BlockPos, View> VIEWS = new HashMap<>();
    private static long ticks, lastFrameMs, frameMs;
    private static float framePartial;

    private PachinkoRender() {}

    public static void reset() {
        VIEWS.clear();
    }

    // ---- 見る(HUD)

    /** 視点の先の台(左下のブロック)。無ければ null。 */
    @Nullable
    public static BlockPos target(Minecraft mc) {
        if (mc.level == null || mc.screen != null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        BlockState state = mc.level.getBlockState(hit.getBlockPos());
        return state.is(ModBlocks.PACHINKO.get()) ? PachinkoBlock.origin(state, hit.getBlockPos()) : null;
    }

    /** 自分が遊んでいる台(終わりの知らせが来るまで)。無ければ null。 */
    @Nullable
    public static BlockPos playing(Minecraft mc) {
        if (mc.player == null) return null;
        for (Map.Entry<BlockPos, View> e : VIEWS.entrySet()) {
            View v = e.getValue();
            if (v.mine && v.game != null && v.endAt < 0 && mc.player.position().distanceToSqr(Vec3.atCenterOf(e.getKey())) < (Casino.SLOT_REACH + 1) * (Casino.SLOT_REACH + 1))
                return e.getKey();
        }
        return null;
    }

    /** 台の今の 1 回(無ければ null)。 */
    @Nullable
    public static PinballBoard.Game game(BlockPos origin) {
        View v = VIEWS.get(origin);
        return v == null ? null : v.game;
    }

    /** 台の最後の結果(点数とコイン。出していなければ null)。 */
    @Nullable
    public static long[] result(BlockPos origin) {
        View v = VIEWS.get(origin);
        return v == null || v.endAt < 0 || ticks - v.endAt > END_TICKS ? null : new long[] {v.endScore, v.endCoins};
    }

    // ---- 受ける

    public static void accept(PachinkoPayload p) {
        Minecraft mc = Minecraft.getInstance();
        View v = VIEWS.computeIfAbsent(p.pos().immutable(), k -> new View());
        v.user = p.user();
        if (p.myCoins() >= 0) com.mmmo.client.fx.SlotReels.coins(p.myCoins());
        boolean me = mc.player != null && p.user().equals(mc.player.getGameProfile().getName());
        switch (p.kind()) {
            case PachinkoPayload.START, PachinkoPayload.SYNC -> {
                if (v.mine && v.game != null && v.seed == p.seed() && v.endAt < 0) return;   // 自分の台はこちらで進めている
                v.seed = p.seed();
                v.game = PinballBoard.start(p.seed());
                v.mine = me && p.kind() == PachinkoPayload.START;
                v.endAt = -1;
                v.bits = v.specBits = 0;
                v.outbox.clear();
                v.changes.clear();
                v.evSeen = 0;
                v.sparks.clear();
                v.popups.clear();
                v.msg = null;
                java.util.Arrays.fill(v.trailN, 0);
                v.startMs = net.minecraft.Util.getMillis();
                if (!v.mine) {
                    addChanges(v, p.changes());
                    v.upTo = p.upTo();
                }
            }
            case PachinkoPayload.COMMIT -> {
                if (v.game == null || v.mine || v.seed != p.seed()) return;
                addChanges(v, p.changes());
                v.upTo = Math.max(v.upTo, p.upTo());
            }
            case PachinkoPayload.END -> {
                v.endScore = p.score();
                v.endCoins = p.coins();
                v.endAt = ticks;
                Vec3 at = center(p.pos());
                int tier = WinTier.of(p.coins(), PinballBoard.GAME_COINS);
                if (p.coins() > 0) CasinoFx.celebrate(at, p.pos().getY(), tier);
                if (me) CasinoFx.banner(tier, p.coins(), false);
            }
            default -> { }
        }
    }

    private static void addChanges(View v, int[] c) {
        for (int i = 0; i + 1 < c.length; i += 2) v.changes.put(c[i], c[i + 1]);
    }

    private static Vec3 center(BlockPos origin) {
        for (Pachinko.Spot spot : Pachinko.SPOTS) if (spot.origin().equals(origin)) return spot.center();
        return Vec3.atCenterOf(origin).add(0, 0.5, 0);
    }

    // ---- 操作

    /** 遊んでいる間の左右クリックはフリッパー(バニラの殴る・使う、戦闘の攻撃とスキルは出さない)。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() && !event.isUseItem()) return;
        if (playing(Minecraft.getInstance()) == null) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    /** 今の入力(左 = 攻撃のキー、右 = 使うのキー。Epic Fight が攻撃のキーの状態を戻すことがあるので割り当てを直に読む)。 */
    private static int readBits(Minecraft mc) {
        if (mc.screen != null) return 0;
        return (held(mc, mc.options.keyAttack) ? PinballBoard.LEFT : 0) | (held(mc, mc.options.keyUse) ? PinballBoard.RIGHT : 0)
                | (held(mc, mc.options.keyJump) ? PinballBoard.NUDGE : 0);
    }

    /** 遊んでいる間のジャンプのキーは台を揺らす(跳ばない)。 */
    @SubscribeEvent
    public static void onMove(net.neoforged.neoforge.client.event.MovementInputUpdateEvent event) {
        if (playing(Minecraft.getInstance()) != null) event.getInput().jumping = false;
    }

    private static boolean held(Minecraft mc, net.minecraft.client.KeyMapping k) {
        if (k.isDown()) return true;
        var key = k.getKey();
        long window = mc.getWindow().getWindow();
        return switch (key.getType()) {
            case MOUSE -> org.lwjgl.glfw.GLFW.glfwGetMouseButton(window, key.getValue()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            case KEYSYM -> com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, key.getValue());
            default -> false;
        };
    }

    // ---- 進める

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        ticks++;
        // 自分の台の入力を送る(変わり目と、進めた刻み)。つながっていない時(抜ける途中など)は送らない
        if (mc.getConnection() == null || !mc.getConnection().getConnection().isConnected()) return;
        for (Map.Entry<BlockPos, View> e : VIEWS.entrySet()) {
            View v = e.getValue();
            if (!v.mine || v.game == null || v.endAt >= 0) continue;
            int[] out = new int[v.outbox.size() * 2];
            for (int i = 0; i < v.outbox.size(); i++) {
                out[i * 2] = v.outbox.get(i)[0];
                out[i * 2 + 1] = v.outbox.get(i)[1];
            }
            v.outbox.clear();
            PacketDistributor.sendToServer(new PinballInputPayload(e.getKey(), out, v.game.t));
        }
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || VIEWS.isEmpty()) return;
        framePartial = mc.isPaused() ? 0F : event.getPartialTick().getGameTimeDeltaPartialTick(false);
        // 自分の台は実際の時刻で進める(フレームが遅くても遅れない)。一時停止の間はサーバーも止まるので、始まりを後ろへずらす
        long nowMs = net.minecraft.Util.getMillis(), pausedMs = mc.isPaused() ? nowMs - lastFrameMs : 0;
        double frameDt = mc.isPaused() ? 0 : Math.min(0.1, (nowMs - lastFrameMs) / 1000.0);
        lastFrameMs = nowMs;
        frameMs = nowMs;
        BlockPos mine = playing(mc);
        for (Map.Entry<BlockPos, View> e : VIEWS.entrySet()) {
            View v = e.getValue();
            PinballBoard.Game g = v.game;
            if (g == null) continue;
            int before = g.t;
            if (v.mine && v.endAt < 0) {
                int bits = e.getKey().equals(mine) ? readBits(mc) : 0;
                if (bits != v.bits) {
                    v.outbox.add(new int[] {g.t, bits});
                    v.bits = bits;
                }
                v.startMs += pausedMs;
                int target = (int) ((nowMs - v.startMs) * (20L * PinballBoard.SUB) / 1000L);
                while (g.t < target && !g.over) PinballBoard.step(g, v.bits);
            } else if (!v.mine) {
                while (g.t < v.upTo && !g.over) {
                    while (!v.changes.isEmpty() && v.changes.firstKey() <= g.t) v.specBits = v.changes.pollFirstEntry().getValue();
                    PinballBoard.step(g, v.specBits);
                }
            }
            // 途中から見に来た時などの大きな追いつきでは、昔の出来事は鳴らさない
            if (g.t - before > 2 * 20 * PinballBoard.SUB) v.evSeen = g.evSeq;
            events(mc, e.getKey(), v);
            visuals(v, frameDt);
        }
    }

    /** 新しい出来事: 音・火花・浮かぶ点数・大きな字・台の揺れ。フリッパーの押した・離した音。 */
    private static void events(Minecraft mc, BlockPos origin, View v) {
        PinballBoard.Game g = v.game;
        Vec3 at = center(origin);
        boolean upL = g.angL > PinballBoard.FLIP_REST + 1, upR = g.angR > PinballBoard.FLIP_REST + 1;
        if (upL && !v.upL || upR && !v.upR) play(mc, at, SoundEvents.WOODEN_TRAPDOOR_OPEN, 0.35F, 1.8F);
        if (!upL && v.upL || !upR && v.upR) play(mc, at, SoundEvents.WOODEN_TRAPDOOR_CLOSE, 0.2F, 2.0F);
        v.upL = upL;
        v.upR = upR;
        if (g.evSeq - v.evSeen > PinballBoard.EV_MAX) v.evSeen = g.evSeq - PinballBoard.EV_MAX;
        for (; v.evSeen < g.evSeq; v.evSeen++) {
            int i = v.evSeen % PinballBoard.EV_MAX, kind = g.evKind[i], val = g.evVal[i];
            double x = g.evX[i], y = g.evY[i];
            switch (kind) {
                case PinballBoard.EV_BUMPER -> {
                    int b = nearestBumper(x, y);
                    play(mc, at, SoundEvents.NOTE_BLOCK_PLING.value(), 0.6F, 0.9F + 0.15F * b + 0.08F * (PinballBoard.MONSTER_HP - g.hp[b]));
                    sparks(v, x, y, 10, 9, BUMPER_COLOR[b]);
                    shake(v, 0.12);
                }
                case PinballBoard.EV_MONSTER -> {
                    play(mc, at, SoundEvents.PLAYER_ATTACK_STRONG, 0.8F, 1.1F);
                    play(mc, at, SoundEvents.NOTE_BLOCK_BELL.value(), 0.8F, 1.5F);
                    sparks(v, x, y, 26, 14, 0xFFB070FF);
                    message(v, Component.translatable("mmmo.casino.pachinko.msg.monster"), 0xFFE0B0FF);
                    shake(v, 0.35);
                }
                case PinballBoard.EV_BOSS -> {
                    play(mc, at, SoundEvents.EVOKER_PREPARE_SUMMON, 0.7F, 1.0F);
                    message(v, Component.translatable("mmmo.casino.pachinko.msg.boss"), 0xFFFF6060);
                }
                case PinballBoard.EV_SLING -> {
                    play(mc, at, SoundEvents.NOTE_BLOCK_SNARE.value(), 0.6F, 1.2F);
                    sparks(v, x, y, 6, 7, 0xFFFF8080);
                }
                case PinballBoard.EV_TARGET -> {
                    play(mc, at, SoundEvents.NOTE_BLOCK_BIT.value(), 0.6F, 1.6F);
                    sparks(v, x, y, 8, 6, 0xFF60E8FF);
                }
                case PinballBoard.EV_TARGETS_DONE -> {
                    chord(mc, at, SoundEvents.NOTE_BLOCK_BELL.value());
                    message(v, Component.translatable("mmmo.casino.pachinko.msg.mult", g.mult), 0xFF60E8FF);
                }
                case PinballBoard.EV_LANE -> {
                    play(mc, at, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.6F, 1.4F);
                    sparks(v, x, y, 6, 5, 0xFFFFE070);
                }
                case PinballBoard.EV_LANES_DONE -> {
                    chord(mc, at, SoundEvents.NOTE_BLOCK_CHIME.value());
                    message(v, Component.translatable("mmmo.casino.pachinko.msg.lanes"), 0xFF80FF80);
                }
                case PinballBoard.EV_SAUCER -> play(mc, at, SoundEvents.NOTE_BLOCK_BELL.value(), 0.8F, 0.8F);
                case PinballBoard.EV_JACKPOT -> {
                    CasinoFx.celebrate(at, origin.getY(), WinTier.BIG);
                    CasinoFx.reachStart(at, true);
                    sparks(v, x, y, 40, 16, 0xFFFFD040);
                    message(v, Component.translatable("mmmo.casino.pachinko.jackpot"), 0);
                    shake(v, 0.5);
                }
                case PinballBoard.EV_MULTIBALL -> {
                    play(mc, at, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8F, 1.2F);
                    message(v, Component.translatable("mmmo.casino.pachinko.msg.multiball"), 0);
                }
                case PinballBoard.EV_SAVE -> {
                    chord(mc, at, SoundEvents.NOTE_BLOCK_CHIME.value());
                    message(v, Component.translatable("mmmo.casino.pachinko.msg.save"), 0xFF60E8FF);
                }
                case PinballBoard.EV_KICKBACK -> {
                    play(mc, at, SoundEvents.PISTON_EXTEND, 0.7F, 1.3F);
                    sparks(v, x, y, 14, 10, 0xFF80FF80);
                    message(v, Component.translatable("mmmo.casino.pachinko.msg.kickback"), 0xFF80FF80);
                }
                case PinballBoard.EV_NUDGE -> {
                    play(mc, at, SoundEvents.WOODEN_DOOR_CLOSE, 0.5F, 0.8F);
                    shake(v, 0.45);
                }
                case PinballBoard.EV_TILT_WARN -> {
                    play(mc, at, SoundEvents.NOTE_BLOCK_BASS.value(), 0.8F, 0.7F);
                    message(v, Component.translatable("mmmo.casino.pachinko.msg.warn"), 0xFFFF8040);
                }
                case PinballBoard.EV_TILT -> {
                    play(mc, at, SoundEvents.ANVIL_LAND, 0.5F, 0.8F);
                    message(v, Component.translatable("mmmo.casino.pachinko.msg.tilt"), 0xFFFF3030);
                }
                case PinballBoard.EV_DRAIN -> play(mc, at, SoundEvents.NOTE_BLOCK_BASS.value(), 0.9F, 0.5F);
                case PinballBoard.EV_LAUNCH -> play(mc, at, SoundEvents.PISTON_EXTEND, 0.5F, 1.4F + val * 0.004F);
                case PinballBoard.EV_FLIP -> {
                    play(mc, at, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.5F, 1.2F);
                    sparks(v, x, y, 5, 6, 0xFFFFF4C0);
                }
                case PinballBoard.EV_POST -> play(mc, at, SoundEvents.STONE_BUTTON_CLICK_ON, 0.2F, 2.0F);
                default -> { }
            }
            // 点の入った出来事は、その場所に「+点数」を浮かべる
            if (val > 0 && kind != PinballBoard.EV_LAUNCH && kind != PinballBoard.EV_FLIP && kind != PinballBoard.EV_NUDGE && v.popups.size() < 24) {
                Popup p = new Popup();
                p.x = x;
                p.y = y + 0.8;
                p.text = "+" + String.format("%,d", val);
                p.color = kind == PinballBoard.EV_JACKPOT ? 0xFFFFD040 : kind == PinballBoard.EV_MONSTER ? 0xFFE0B0FF : 0xFFFFFFFF;
                v.popups.add(p);
            }
        }
    }

    private static int nearestBumper(double x, double y) {
        int best = 0;
        double bd = 1e9;
        for (int i = 0; i < PinballBoard.BUMPERS.length; i++) {
            double dx = PinballBoard.BUMPERS[i][0] - x, dy = PinballBoard.BUMPERS[i][1] - y, d = dx * dx + dy * dy;
            if (d < bd) {
                bd = d;
                best = i;
            }
        }
        return best;
    }

    private static void chord(Minecraft mc, Vec3 at, SoundEvent s) {
        play(mc, at, s, 0.8F, 1.0F);
        play(mc, at, s, 0.8F, 1.26F);
        play(mc, at, s, 0.8F, 1.5F);
    }

    private static final java.util.Random FX = new java.util.Random();

    private static void sparks(View v, double x, double y, int n, double speed, int color) {
        for (int i = 0; i < n && v.sparks.size() < 160; i++) {
            Spark s = new Spark();
            double a = FX.nextDouble() * Math.PI * 2, sp = speed * (0.4 + 0.6 * FX.nextDouble());
            s.x = x;
            s.y = y;
            s.vx = Math.cos(a) * sp;
            s.vy = Math.sin(a) * sp;
            s.life = 0.25 + 0.25 * FX.nextDouble();
            s.color = color;
            v.sparks.add(s);
        }
    }

    private static void message(View v, Component text, int color) {
        v.msg = text;
        v.msgColor = color;
        v.msgAt = frameMs;
    }

    private static void shake(View v, double amount) {
        double left = shakeNow(v);
        v.shake = Math.max(left, amount);
        v.shakeAt = frameMs;
    }

    /** 今の台の揺れ(画素)。 */
    private static double shakeNow(View v) {
        double age = (frameMs - v.shakeAt) / 1000.0;
        return v.shake * Math.exp(-age * 10);
    }

    /** 残像・火花・浮かぶ点数を進める。 */
    private static void visuals(View v, double dt) {
        PinballBoard.Game g = v.game;
        for (int b = 0; b < PinballBoard.MAX_BALLS; b++) {
            PinballBoard.Ball ball = g.balls[b];
            if (!ball.live || ball.hold > 0) {
                v.trailN[b] = 0;
                continue;
            }
            double[] tr = v.trail[b];
            System.arraycopy(tr, 0, tr, 2, tr.length - 2);
            tr[0] = ball.x;
            tr[1] = ball.y;
            v.trailN[b] = Math.min(TRAIL, v.trailN[b] + 1);
        }
        for (java.util.Iterator<Spark> it = v.sparks.iterator(); it.hasNext(); ) {
            Spark s = it.next();
            s.age += dt;
            if (s.age > s.life) {
                it.remove();
                continue;
            }
            s.x += s.vx * dt;
            s.y += s.vy * dt;
            s.vx *= 0.9;
            s.vy = s.vy * 0.9 - 12 * dt;
        }
        for (java.util.Iterator<Popup> it = v.popups.iterator(); it.hasNext(); ) {
            Popup p = it.next();
            p.age += dt;
            p.y += 2.2 * dt;
            if (p.age > 0.9) it.remove();
        }
    }

    private static void play(Minecraft mc, Vec3 at, SoundEvent s, float volume, float pitch) {
        mc.level.playLocalSound(at.x, at.y, at.z, s, SoundSource.BLOCKS, volume, pitch, false);
    }

    // ---- 描く

    private static PoseStack pose;
    private static MultiBufferSource.BufferSource buf;

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = event.getCamera().getPosition();
        pose = event.getPoseStack();
        buf = mc.renderBuffers().bufferSource();
        boolean any = false;
        BlockPos looking = mc.options.hideGui ? null : target(mc);
        BlockPos mine = playing(mc);
        for (Pachinko.Spot spot : Pachinko.SPOTS) {
            BlockPos o = spot.origin();
            if (spot.center().distanceToSqr(cam) > RANGE * RANGE) continue;
            BlockState state = mc.level.getBlockState(o);
            if (!state.is(ModBlocks.PACHINKO.get())) continue;
            any = true;
            View v = VIEWS.get(o);
            pose.pushPose();
            pose.translate(o.getX() + 0.5 - cam.x, o.getY() - cam.y, o.getZ() + 0.5 - cam.z);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-spot.facing().toYRot()));
            board(v);
            pose.popPose();
            // 字: 台の上に、遊んでいる人の名前と点数・大きな字(ジャックポット・マルチボール・TILT など)・終わった時の結果。自分が遊んでいる・見ている台は点数を HUD に出す
            boolean near = o.equals(looking) || o.equals(mine);
            PinballBoard.Game g = v == null ? null : v.game;
            boolean ended = v != null && v.endAt >= 0 && ticks - v.endAt < END_TICKS;
            long msgAge = v == null || v.msg == null ? Long.MAX_VALUE : frameMs - v.msgAt;
            boolean msg = msgAge < MSG_MS && !ended, tilt = g != null && g.tilted && !g.over && !ended;
            if (v != null && (ended || msg || tilt || !near && g != null && !v.user.isEmpty())) {
                var right = spot.facing().getCounterClockWise();
                double front = near ? 0.5 : 0.2;
                pose.translate(right.getStepX() * 0.5 + spot.facing().getStepX() * front, near ? 0.95 : 2.15, right.getStepZ() * 0.5 + spot.facing().getStepZ() * front);
                pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
                float s = near ? 0.011F : 0.016F;
                pose.scale(s, -s, s);
                Font font = mc.font;
                if (!near && g != null && !ended) line(font, Component.translatable("mmmo.casino.pachinko.watch", v.user, String.format("%,d", g.score)), 0, 0xFFFFFFFF, 0xFF202028);
                if (msg || tilt) {
                    float age = msg ? msgAge / 50F : 0F;
                    float pop = age < 4 ? 1.9F - 0.15F * age : 1.3F + 0.08F * Mth.sin(age * 0.6F);
                    int color = !msg ? ((frameMs / 250) % 2 == 0 ? 0xFFFF3030 : 0xFF801010)
                            : v.msgColor != 0 ? v.msgColor : 0xFF000000 | Mth.hsvToRgb((age * 0.04F) % 1F, 0.8F, 1F);
                    pose.pushPose();
                    pose.translate(0, -12, 0);
                    pose.scale(pop, pop, 1F);
                    line(font, msg ? v.msg : Component.translatable("mmmo.casino.pachinko.msg.tilt"), -4, color, 0xFF200808);
                    pose.popPose();
                }
                if (ended) {
                    pose.translate(0, -12, 0);
                    pose.scale(1.4F, 1.4F, 1F);
                    line(font, Component.translatable("mmmo.casino.pachinko.result_short", String.format("%,d", v.endScore), v.endCoins), -4,
                            v.endCoins >= PinballBoard.GAME_COINS ? 0xFFFFD24A : 0xFFB8B8C0, 0xFF3A2000);
                }
            }
            pose.popPose();
        }
        if (any) buf.endBatch();
    }

    private static void line(Font font, Component text, int y, int color, int outline) {
        font.drawInBatch8xOutline(text.getVisualOrderText(), -font.width(text) / 2F, y, color, outline, pose.last().pose(), buf, LightTexture.FULL_BRIGHT);
    }

    /** 盤面(今の向き: +X = 客から見て右、+Z = 手前)。v = 台の様子(まだ誰も遊んでいなければ null)。揺れている間は盤面ごと少しずれる。 */
    private static void board(@Nullable View v) {
        PinballBoard.Game g = v == null ? null : v.game;
        int t = g == null ? 0 : g.t;
        double sh = v == null ? 0 : shakeNow(v);
        pose.pushPose();
        if (sh > 0.01) pose.translate((FX.nextDouble() - 0.5) * 2 * sh * PX, (FX.nextDouble() - 0.5) * 2 * sh * PX, 0);
        boolean dim = g != null && g.tilted;
        // 壁と一方通行の扉(TILT の間は暗い赤)
        int wall = dim ? 0xFF803020 : 0xFFD8B050;
        for (double[] w : PinballBoard.WALLS) seg(w[0], w[1], w[2], w[3], 0.32, 0, wall);
        double[] gate = PinballBoard.GATE;
        seg(gate[0], gate[1], gate[2], gate[3], 0.2, 0, 0xFFB0B8C8);
        // スリングショット(当たると白く光る)
        boolean sling = g != null && t - g.slingAt < FLASH_SUB;
        for (double[] s : PinballBoard.SLINGS) seg(s[0], s[1], s[2], s[3], 0.45, 0.0002F, sling ? 0xFFFFFFFF : 0xFFE04040);
        // 的(当てると光ったまま。3 つ揃うと消えて倍率が上がる)
        for (int i = 0; i < PinballBoard.TARGETS.length; i++) {
            double[] s = PinballBoard.TARGETS[i];
            boolean lit = g != null && (g.targets & 1 << i) != 0, flash = g != null && t - g.targetAt < FLASH_SUB;
            seg(s[0], s[1], s[2], s[3], 0.5, 0.0002F, flash ? 0xFFFFFFFF : lit ? 0xFF40E8FF : 0xFF205070);
        }
        // 柱
        for (double[] p : PinballBoard.POSTS) disc(CHIP, p[0], p[1], p[2], 0.0002F, 0xFFE8E0C8);
        // 上のレーンの灯り(通ると点く。フリッパーで左右へずれる)
        for (int i = 0; i < PinballBoard.LANE_XS.length; i++) {
            boolean lit = g != null && (g.lanes & 1 << i) != 0;
            disc(CHIP, PinballBoard.LANE_XS[i], 21.85, 0.32, 0.0002F, lit ? 0xFFFFE070 : 0xFF403828);
        }
        // バンパー = 魔物(絵柄。当たると膨らんで明るくなる。体力の点。倒すと灰色)
        for (int i = 0; i < PinballBoard.BUMPERS.length; i++) {
            double[] b = PinballBoard.BUMPERS[i];
            int hp = g == null ? PinballBoard.MONSTER_HP : g.hp[i];
            boolean hit = g != null && t - g.bumperAt[i] < FLASH_SUB, down = hp == 0;
            double r = b[2] * (hit ? 1.18 : 1.0);
            disc(CHIP, b[0], b[1], r, 0.0002F, hit ? 0xFFFFFFFF : down ? 0xFF505058 : BUMPER_COLOR[i]);
            disc(CHIP, b[0], b[1], r * 0.78, 0.0004F, down ? 0xFF2A2A30 : 0xFFF4ECDC);
            double wob = hit ? (FX.nextDouble() - 0.5) * 0.25 : 0;
            square(symbol(BUMPER_SYMBOL[i]), b[0] + wob, b[1], r * 0.72, 0.0006F, down ? 0xFF606068 : 0xFFFFFFFF);
            for (int k = 0; k < PinballBoard.MONSTER_HP; k++) {
                double px = b[0] - 1.0 + k * 0.4;
                rect(WHITE, px - 0.13, b[1] - b[2] - 0.55, px + 0.13, b[1] - b[2] - 0.3, 0.0002F, k < hp ? 0xFFFF5050 : 0xFF402020);
            }
        }
        // 当たりの穴(光っていれば金色に脈打ち、苔狼の王の絵柄)
        boolean lit = g != null && g.bossLit;
        float pulse = 0.5F + 0.5F * Mth.sin(frameMs / 80F);
        int ring = lit ? 0xFF000000 | (int) (200 + 55 * pulse) << 16 | (int) (150 + 60 * pulse) << 8 | 0x30 : 0xFF604820;
        disc(CHIP, PinballBoard.SAUCER_X, PinballBoard.SAUCER_Y, lit ? 1.0 + 0.15 * pulse : 1.0, 0.0002F, ring);
        disc(CHIP, PinballBoard.SAUCER_X, PinballBoard.SAUCER_Y, 0.7, 0.0004F, 0xFF101018);
        if (lit) square(symbol(Slots.SYMBOLS.length - 1), PinballBoard.SAUCER_X, PinballBoard.SAUCER_Y + 1.9 + 0.15 * pulse, 0.85, 0.0006F, 0xFFFFFFFF);
        // 倍率の灯り(5 つ。上の右)
        int mult = g == null ? 1 : g.mult;
        for (int i = 0; i < PinballBoard.MAX_MULT; i++) disc(CHIP, 16.4 + i * 0.9, 21.8, 0.3, 0.0002F, i < mult ? 0xFFFFD040 : 0xFF403828);
        // キックバックの灯り(左の外の通り道)とボールセーブの灯り(フリッパーの間。終わり際は点滅)
        disc(CHIP, PinballBoard.OUTLANE / 2 + 0.15, 5.2, 0.35, 0.0002F, g != null && g.kickback ? 0xFF60FF60 : 0xFF283828);
        int saveLeft = g == null ? 0 : g.saveUntil - g.t;
        boolean save = saveLeft > 0 && !(saveLeft < 2 * 20 * PinballBoard.SUB && (frameMs / 150) % 2 == 0);
        disc(CHIP, PinballBoard.CX, 0.9, 0.4, 0.0002F, save ? 0xFF60E8FF : 0xFF203038);
        // フリッパー(強く打った直後は光る)
        double la = g == null ? PinballBoard.FLIP_REST : g.angL, ra = g == null ? PinballBoard.FLIP_REST : g.angR;
        flipper(PinballBoard.FLIP_PX, la, false, g != null && t - g.flipAtL < FLASH_SUB, dim);
        flipper(2 * PinballBoard.CX - PinballBoard.FLIP_PX, ra, true, g != null && t - g.flipAtR < FLASH_SUB, dim);
        // 発射の溜め(通路の横に赤い棒。溜め切ると白く光る)
        double lx = (PinballBoard.LANE_IN + PinballBoard.LANE_OUT) / 2;
        double charge = g == null ? 0 : g.charge / (double) PinballBoard.CHARGE_SUB;
        rect(WHITE, lx - 0.25, -0.6 - charge * 0.8, lx + 0.25, PinballBoard.PLUNGER_Y - charge * 0.8, 0.0002F, 0xFF909098);
        if (charge > 0) rect(WHITE, PinballBoard.LANE_OUT + 0.2, 0, PinballBoard.LANE_OUT + 0.55, 6 * charge, 0.0004F, charge >= 1 ? 0xFFFFFFFF : 0xFFFF4040);
        if (v != null && g != null) {
            // 玉の残像(薄く小さく)と玉(光の点つき)
            for (int b = 0; b < PinballBoard.MAX_BALLS; b++) {
                PinballBoard.Ball ball = g.balls[b];
                if (!ball.live || g.over || ball.y < -2) continue;
                double[] tr = v.trail[b];
                for (int k = v.trailN[b] - 1; k >= 1; k--) {
                    double f = 1 - k / (double) TRAIL;
                    int c = (int) (90 + 120 * f);
                    disc(CHIP, tr[k * 2], tr[k * 2 + 1], PinballBoard.BALL * (0.45 + 0.45 * f), 0.0008F, 0xFF000000 | c << 16 | c << 8 | Math.min(255, c + 30));
                }
                disc(CHIP, ball.x, ball.y, PinballBoard.BALL, 0.001F, 0xFFE8ECF4);
                disc(CHIP, ball.x - 0.15, ball.y + 0.15, PinballBoard.BALL * 0.35, 0.0012F, 0xFFFFFFFF);
            }
            // 火花
            for (Spark sp : v.sparks) {
                double f = 1 - sp.age / sp.life, r = 0.12 + 0.12 * f;
                rect(WHITE, sp.x - r, sp.y - r, sp.x + r, sp.y + r, 0.0014F, sp.color);
            }
        }
        pose.popPose();
        // 浮かぶ点数(盤面の上に小さく)
        if (v != null && !v.popups.isEmpty()) {
            Font font = Minecraft.getInstance().font;
            for (Popup p : v.popups) {
                pose.pushPose();
                pose.translate(LEFT + p.x * PX, BOTTOM + p.y * PX, FACE + 0.002F);
                float sc = 0.0042F * (p.age < 0.1 ? 1.6F - 6F * (float) p.age : 1F);
                pose.scale(sc, -sc, sc);
                font.drawInBatch8xOutline(Component.literal(p.text).getVisualOrderText(), -font.width(p.text) / 2F, -4, p.color, 0xFF101010, pose.last().pose(), buf, LightTexture.FULL_BRIGHT);
                pose.popPose();
            }
        }
    }

    private static ResourceLocation symbol(int i) {
        return Mmmo.id("textures/gui/casino/symbol_" + Slots.SYMBOLS[i] + ".png");
    }

    private static void flipper(double px, double ang, boolean mirror, boolean flash, boolean dim) {
        double a = Math.toRadians(ang), dx = Math.cos(a) * PinballBoard.FLIP_LEN * (mirror ? -1 : 1), dy = Math.sin(a) * PinballBoard.FLIP_LEN;
        seg(px, PinballBoard.FLIP_PY, px + dx, PinballBoard.FLIP_PY + dy, PinballBoard.FLIP_R * 2, 0.0008F, flash ? 0xFFFFFFFF : dim ? 0xFF706860 : 0xFFF4F0E4);
        seg(px, PinballBoard.FLIP_PY, px + dx * 0.9, PinballBoard.FLIP_PY + dy * 0.9, PinballBoard.FLIP_R * 0.8, 0.001F, flash ? 0xFFFFE070 : dim ? 0xFF502020 : 0xFFD03030);
        disc(CHIP, px, PinballBoard.FLIP_PY, PinballBoard.FLIP_R, 0.0012F, 0xFFD8B050);
    }

    /** 太さ w の線(盤面の座標)。 */
    private static void seg(double x0, double y0, double x1, double y1, double w, float lift, int argb) {
        double dx = x1 - x0, dy = y1 - y0, len = Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-6) return;
        double nx = -dy / len * w / 2, ny = dx / len * w / 2;
        poly(WHITE, new double[] {x0 + nx, y0 + ny, x0 - nx, y0 - ny, x1 - nx, y1 - ny, x1 + nx, y1 + ny}, lift, argb);
    }

    private static void disc(ResourceLocation tex, double x, double y, double r, float lift, int argb) {
        rect(tex, x - r, y - r, x + r, y + r, lift, argb);
    }

    private static void square(ResourceLocation tex, double x, double y, double h, float lift, int argb) {
        rect(tex, x - h, y - h, x + h, y + h, lift, argb);
    }

    private static void rect(ResourceLocation tex, double x0, double y0, double x1, double y1, float lift, int argb) {
        poly(tex, new double[] {x0, y1, x0, y0, x1, y0, x1, y1}, lift, argb);
    }

    /** 盤面の上の四角(角 4 つ: 左上・左下・右下・右上の順。絵は左上が u0 v0)。 */
    private static void poly(ResourceLocation tex, double[] c, float lift, int argb) {
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(tex));
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
        float z = FACE + lift;
        float[][] uv = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        for (int i = 0; i < 4; i++) {
            float x = LEFT + (float) c[i * 2] * PX, y = BOTTOM + (float) c[i * 2 + 1] * PX;
            vc.addVertex(m, x, y, z).setColor(r, g, b, 255).setUv(uv[i][0], uv[i][1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        }
    }
}
