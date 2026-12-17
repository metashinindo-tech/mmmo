package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.casino.SlotStatePayload;
import com.mmmo.casino.Slots;
import com.mmmo.core.registry.ModBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * スロット台をその場で遊ぶ時の見た目(依頼者の指示 2026-11-21: 画面を開かない)。サーバーから届いた台の様子(SlotStatePayload)を覚え、
 * 台の画面の上にリール 3 本(回る → 左から順に止まる)を描き、台の上に「使っている人・賭け」と結果の文字を浮かべる(自分が見ている台は腰の前)。周りの人にも見える。
 * 止まる音と当たりの音は台の場所から鳴らす(バニラの音)。自分のコインと賭けは SlotHud が出す。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class SlotReels {

    /** リールが止まる時刻(回し始めてからの tick。左から)。最後は Slots.SPIN_TICKS より前。リーチの 3 つ目は stop3(結果が出る長さ − STOP_LEAD)。 */
    private static final int[] STOP = {12, 22, 32};
    private static final int STOP_LEAD = 4;
    /** 回っている間、絵柄が 1 つ流れる長さ(tick)。 */
    private static final float ROLL = 2.5F;
    /** 結果の文字を出しておく長さ(止まってからの tick)と、触られない台の名前を消すまでの長さ。 */
    private static final int RESULT_TICKS = 70, NAME_TICKS = 20 * 60;
    /** 描く距離と、覚えておく台の数。 */
    private static final double RANGE = 40;
    private static final int MAX = 64;
    /** 台の画面の中(模型の単位 = 1/16 ブロック。tools/gen_casino.py の screen): リールの間隔・絵柄の大きさ・窓の下と上・画面の面の手前。 */
    private static final float PITCH = 3.25F / 16F, CELL = 3F / 16F, WIN_Y0 = 12F / 16F, WIN_Y1 = 18F / 16F, FACE_Z = (8F - 3F) / 16F + 0.004F;
    /** 浮かぶ文字の場所と大きさ。ふつうは台の上(周りから見える)。自分が見ている台だけは、画面の上の配当の表(SlotHud)に重ならないよう、台の腰の前(画面の下)に出す。 */
    private static final float TEXT_Y = 30F / 16F, TEXT_SCALE = 0.016F, NEAR_Y = 10F / 16F, NEAR_FRONT = 0.47F, NEAR_SCALE = 0.011F;

    /** 台 1 つの様子。shown = 今見せている絵柄、result = 止まる絵柄、spun = 回し始めた時刻(-1 = 回していない)。 */
    private static final class View {
        String user = "";
        int bet = Slots.BETS[0];
        final int[] shown = {0, 1, 2};
        int[] result = {0, 1, 2};
        long spun = -1, touched, win;
        /** その回のリーチの段(Slots.reach)・結果が出るまで(Slots.spinTicks)・当たりの段(WinTier)。mine = 自分が回した。 */
        int reach, spinTicks = Slots.SPIN_TICKS, tier;
        boolean mine;
        /** 止まった時に見せる自分のコイン(自分の台でなければ -1)。回っている間は払い戻しの前の数を見せる。 */
        long coinsAfter = -1;
        /** 演出の脚本(casino/SlotShow)とフリーズの長さ(リールが回り始めるまで)。 */
        int show, pre;
    }

    /** 予告の灯り・文字を出す長さ、発展するまで(リーチが始まってから)、群予告の始まり(リーチから)と長さ、カットインの前置き(3 つ目が止まる前)と長さ(tick)。 */
    public static final int NOTICE_TICKS = 18, DEVELOP_AT = 18, SWARM_AT = 6, SWARM_TICKS = 34, CUT_LEAD = 26, CUT_TICKS = 18;

    private static final Map<BlockPos, View> VIEWS = new LinkedHashMap<>();
    private static long ticks;
    /** 自分のコイン(スロットの知らせで届いた値。まだ届いていなければ -1)。 */
    private static long coins = -1;

    private SlotReels() {}

    public static void reset() {
        VIEWS.clear();
        mine = null;
        coins = -1;
    }

    public static long coins() {
        return coins;
    }

    /** 両替・景品の画面で数が変わった時にも合わせる。 */
    public static void coins(long value) {
        coins = value;
    }

    /** 台の賭け(様子が届いていなければ最初の値)。 */
    public static int bet(BlockPos pos) {
        View v = VIEWS.get(pos);
        return v == null ? Slots.BETS[0] : v.bet;
    }

    /** 台を使っている人の名前(届いていない・しばらく触られていない時は空)。 */
    public static String user(BlockPos pos) {
        View v = VIEWS.get(pos);
        return v == null || ticks - v.touched > NAME_TICKS ? "" : v.user;
    }

    public static void accept(SlotStatePayload p) {
        View v = VIEWS.get(p.pos());
        if (v == null) {
            if (VIEWS.size() >= MAX) {
                Iterator<BlockPos> it = VIEWS.keySet().iterator();
                it.next();
                it.remove();
            }
            v = new View();
            VIEWS.put(p.pos().immutable(), v);
        }
        v.user = p.user();
        v.bet = p.bet();
        v.touched = ticks;
        if (p.spun()) {
            v.result = new int[] {p.r0(), p.r1(), p.r2()};
            v.win = p.win();
            v.spun = ticks;
            // 演出の脚本(2026-11-27): リーチの強さ・長さ・フリーズは脚本から(サーバーと同じ式)
            v.show = p.show();
            v.pre = com.mmmo.casino.SlotShow.pre(v.show);
            int dev = com.mmmo.casino.SlotShow.develop(v.show);
            v.reach = dev >= com.mmmo.casino.SlotShow.SUPER ? 2 : dev;
            v.spinTicks = com.mmmo.casino.SlotShow.ticks(v.show);
            v.tier = com.mmmo.casino.WinTier.slot(p.r0(), p.r1(), p.r2(), p.win(), p.bet());
            v.mine = p.coins() >= 0;
            if (v.mine) mine = v;
            v.coinsAfter = p.coins();
            if (p.coins() >= 0) coins = p.coins() - p.win();
        } else if (p.coins() >= 0) {
            coins = p.coins();
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        ticks++;
        for (Map.Entry<BlockPos, View> e : VIEWS.entrySet()) {
            View v = e.getValue();
            if (v.spun < 0) continue;
            long age = ticks - v.spun;
            BlockPos pos = e.getKey();
            Vec3 screen = Vec3.atCenterOf(pos).add(0, 0.6, 0);
            int pre = v.pre, second = pre + STOP[1], dev = com.mmmo.casino.SlotShow.develop(v.show);
            // フリーズ: 灯りが落ちて無音 → 地鳴り → 閃光で明けて回り始める
            if (pre > 0 && age == 0) com.mmmo.client.casino.CasinoFx.freezeStart(screen);
            if (pre > 0 && age == pre - 14) com.mmmo.client.casino.CasinoFx.freezeRumble(screen);
            if (pre > 0 && age == pre) com.mmmo.client.casino.CasinoFx.freezeBurst(screen);
            if (age == pre) com.mmmo.client.casino.CasinoFx.notice(screen, com.mmmo.casino.SlotShow.notice(v.show));
            if (v.reach > 0 && dev >= com.mmmo.casino.SlotShow.SUPER && age == second + DEVELOP_AT) com.mmmo.client.casino.CasinoFx.develop(screen, dev);
            if (v.reach > 0 && com.mmmo.casino.SlotShow.swarm(v.show) && age == second + SWARM_AT) com.mmmo.client.casino.CasinoFx.swarm(screen);
            if (v.reach > 0 && age == stop(v, 2) - CUT_LEAD) com.mmmo.client.casino.CasinoFx.cutin(screen, com.mmmo.casino.SlotShow.cutin(v.show));
            for (int i = 0; i < 3; i++) {
                if (age == stop(v, i)) {
                    v.shown[i] = v.result[i];
                    mc.level.playLocalSound(pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.5F, 1.2F, false);
                    // リーチが外れた: 気の抜けた低い音
                    if (i == 2 && v.reach > 0 && v.result[2] != v.result[0]) mc.level.playLocalSound(pos, SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 0.8F, 0.5F, false);
                }
            }
            // リーチ: 2 つ目が止まった時に合図、3 つ目が止まるまで鼓動
            if (v.reach > 0) {
                int s3 = stop(v, 2);
                if (age == second) com.mmmo.client.casino.CasinoFx.reachStart(screen, false);
                if (age > second && age < s3) com.mmmo.client.casino.CasinoFx.reachBeat(screen, (int) age - second, s3 - (int) age, dev >= com.mmmo.casino.SlotShow.SUPER && age >= second + DEVELOP_AT);
            }
            if (age == v.spinTicks && v.coinsAfter >= 0) coins = v.coinsAfter;
            if (age == v.spinTicks && v.win > 0) {
                com.mmmo.client.casino.CasinoFx.celebrate(screen, pos.getY(), v.tier);
                if (v.mine) com.mmmo.client.casino.CasinoFx.banner(v.tier, v.win, false);
            }
        }
    }

    /** リール i が止まる時刻(回し始めてからの tick)。 */
    private static int stop(View v, int i) {
        return i < 2 ? v.pre + STOP[i] : v.spinTicks - STOP_LEAD;
    }

    // ---- 自分の台の演出(client/ui/hud/SlotFxHud が画面に描く。2026-11-27)

    /** 自分が最後に回した台(回していなければ null)。 */
    private static View mine;

    /** 自分の台の回し始めてからの時間(tick。回していない・結果が出て RESULT_TICKS 経った後は -1)。 */
    public static float mineAge(float partial) {
        if (mine == null || mine.spun < 0) return -1;
        float age = ticks - mine.spun + partial;
        return age > mine.spinTicks + RESULT_TICKS ? -1 : age;
    }

    /** 自分の台の演出の脚本。 */
    public static int mineShow() {
        return mine == null ? 0 : mine.show;
    }

    /** 自分の台の、リーチの始まり・3 つ目が止まる時刻・結果が出る時刻(回し始めてから)。 */
    public static int mineSecond() {
        return mine == null ? 0 : mine.pre + STOP[1];
    }

    public static int mineThird() {
        return mine == null ? 0 : stop(mine, 2);
    }

    public static int mineEnd() {
        return mine == null ? 0 : mine.spinTicks;
    }

    /** 自分の台がリーチか。 */
    public static boolean mineReach() {
        return mine != null && mine.reach > 0;
    }

    private static ResourceLocation symbol(int i) {
        return Mmmo.id("textures/gui/casino/symbol_" + Slots.SYMBOLS[Math.floorMod(i, Slots.SYMBOLS.length)] + ".png");
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || VIEWS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        BlockPos looking = mc.screen == null && !mc.options.hideGui ? com.mmmo.client.ui.hud.SlotHud.target(mc) : null;
        for (Map.Entry<BlockPos, View> e : VIEWS.entrySet()) {
            BlockPos pos = e.getKey();
            if (pos.distToCenterSqr(cam) > RANGE * RANGE) continue;
            BlockState state = mc.level.getBlockState(pos);
            if (!state.is(ModBlocks.SLOT_MACHINE.get())) continue;
            View v = e.getValue();
            float age = v.spun < 0 ? Float.MAX_VALUE : ticks - v.spun + partial;
            pose.pushPose();
            pose.translate(pos.getX() + 0.5 - cam.x, pos.getY() - cam.y, pos.getZ() + 0.5 - cam.z);
            // 台の正面を手前(+Z)、客から見た右を +X にする
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(HorizontalDirectionalBlock.FACING).toYRot()));
            for (int i = 0; i < 3; i++) {
                float cx = (i - 1) * PITCH, mid = (WIN_Y0 + WIN_Y1) / 2F;
                if (age < v.pre) {
                    // フリーズ: リールは止まったまま(灯りは lights が落とす)
                    cell(pose, buffers, symbol(v.shown[i]), cx, mid);
                    continue;
                }
                if (i == 2 && v.reach > 0 && age < stop(v, 2)) {
                    // リーチの 3 つ目: だんだん遅くなり、揃う絵柄が窓をゆっくり通る
                    float p = com.mmmo.client.casino.ReachReel.position(v.reach, age - v.pre, STOP[1], stop(v, 2) - v.pre, 1F / ROLL);
                    int k = (int) Math.floor(p);
                    for (int j = k - 1; j <= k + 2; j++) cell(pose, buffers, symbol(com.mmmo.client.casino.ReachReel.symbol(v.result, v.spun, j)), cx, mid + (j - p) * (WIN_Y1 - WIN_Y0));
                    continue;
                }
                if (age < stop(v, i)) {
                    // 回っている: 絵柄が上から下へ流れる(窓の外は切る)
                    float t = (age - v.pre) / ROLL + i * 0.37F;
                    int k = (int) Math.floor(t);
                    float slide = (t - k) * (WIN_Y1 - WIN_Y0);
                    for (int n = -1; n <= 1; n++) cell(pose, buffers, symbol((k - n) * 5 + i), cx, mid - slide + n * (WIN_Y1 - WIN_Y0) + (WIN_Y1 - WIN_Y0) / 2F);
                } else {
                    // 止まった直後に少し沈んで戻る
                    float since = age - stop(v, i);
                    float bump = since < 4 ? (4 - since) * 0.008F : 0;
                    cell(pose, buffers, symbol(v.shown[i]), cx, mid - bump);
                }
            }
            lights(pose, buffers, v, age);
            swarm(pose, buffers, v, age);
            pose.popPose();
            // 浮かぶ文字(カメラの方を向く)。自分が見ている台は腰の前に、結果は名前の下。ほかは台の上に、結果は名前の上
            String name = ticks - v.touched > NAME_TICKS ? "" : v.user;
            boolean result = v.spun >= 0 && age >= v.spinTicks && age < v.spinTicks + RESULT_TICKS;
            int second = v.pre + STOP[1], dev = com.mmmo.casino.SlotShow.develop(v.show);
            boolean reaching = v.reach > 0 && age >= second && age < stop(v, 2);
            int noticeTier = com.mmmo.casino.SlotShow.notice(v.show), cutTier = com.mmmo.casino.SlotShow.cutin(v.show);
            boolean noticing = v.spun >= 0 && noticeTier >= com.mmmo.casino.SlotShow.RED && age >= v.pre && age < v.pre + NOTICE_TICKS;
            float cutAge = age - (stop(v, 2) - CUT_LEAD);
            boolean cutting = reaching && cutTier > com.mmmo.casino.SlotShow.NONE && cutAge >= 0 && cutAge < CUT_TICKS;
            if (!name.isEmpty() || result || reaching || noticing) {
                boolean near = pos.equals(looking);
                if (near) {
                    net.minecraft.core.Direction f = state.getValue(HorizontalDirectionalBlock.FACING);
                    pose.translate(f.getStepX() * NEAR_FRONT, NEAR_Y, f.getStepZ() * NEAR_FRONT);
                } else {
                    pose.translate(0, TEXT_Y, 0);
                }
                pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
                float s = near ? NEAR_SCALE : TEXT_SCALE;
                pose.scale(s, -s, s);
                Font font = mc.font;
                if (!name.isEmpty()) line(font, pose, buffers, Component.translatable("mmmo.casino.slot.user", name, v.bet), 0, 0xFFFFFFFF, 0xFF202028);
                if (noticing) {
                    // 変動の始まりの予告の字(赤から): 跳ねて出る
                    float t = age - v.pre, pop = t < 4 ? 2.2F - 0.25F * t : 1.4F + 0.1F * Mth.sin(t * 0.6F);
                    pose.pushPose();
                    pose.translate(0, near ? 15 : -12, 0);
                    pose.scale(pop, pop, 1F);
                    line(font, pose, buffers, Component.translatable("mmmo.casino.fx.notice." + noticeTier), -4, tierColor(noticeTier, age), 0xFF2A0000);
                    pose.popPose();
                }
                if (reaching) {
                    // 「リーチ!」が脈打つ。発展すると「スーパーリーチ!!」「王のリーチ!!!」(色が巡る)。カットインの間はその字
                    boolean up = dev >= com.mmmo.casino.SlotShow.SUPER && age >= second + DEVELOP_AT;
                    float beat = 1.3F + 0.25F * Math.abs(Mth.sin((age - second) * 0.3F));
                    if (up && age < second + DEVELOP_AT + 5) beat *= 1.8F - 0.16F * (age - second - DEVELOP_AT);
                    int color = up ? 0xFF000000 | Mth.hsvToRgb(((age * (dev >= com.mmmo.casino.SlotShow.KING ? 0.06F : 0.03F)) % 1F + 1F) % 1F, 0.8F, 1F)
                            : ((int) age / 3 % 2 == 0 ? 0xFFFF4040 : 0xFFFFD24A);
                    String key = !up ? "mmmo.casino.fx.reach" : dev >= com.mmmo.casino.SlotShow.KING ? "mmmo.casino.fx.reach_king" : "mmmo.casino.fx.reach_strong";
                    if (cutting) {
                        key = "mmmo.casino.fx.cutin." + cutTier;
                        color = tierColor(cutTier, age);
                        beat = cutAge < 4 ? 2.6F - 0.25F * cutAge : 1.6F + 0.08F * Mth.sin(cutAge * 0.7F);
                    }
                    pose.pushPose();
                    pose.translate(0, near ? 15 : -12, 0);
                    pose.scale(beat, beat, 1F);
                    line(font, pose, buffers, Component.translatable(key), -4, color, 0xFF3A0000);
                    pose.popPose();
                }
                if (result) {
                    boolean win = v.win > 0;
                    float pop = age - v.spinTicks < 3 ? 1.5F - 0.5F * ((age - v.spinTicks) / 3F) : 1F;
                    pose.translate(0, near ? 15 : -12, 0);
                    pose.scale(win ? 1.4F * pop : 1F, win ? 1.4F * pop : 1F, 1F);
                    line(font, pose, buffers, win ? Component.translatable("mmmo.casino.slot.win", v.win) : Component.translatable("mmmo.casino.slot.lose"), -4,
                            win ? 0xFFFFD24A : 0xFFB8B8C0, win ? 0xFF5A2E00 : 0xFF202028);
                }
            }
            pose.popPose();
        }
        buffers.endBatch();
    }

    private static final ResourceLocation WHITE = Mmmo.id("textures/gui/casino/white.png");
    /** 灯りの枠の太さと、窓からの隙間(模型の単位)。 */
    private static final float LAMP = 0.5F / 16F, LAMP_GAP = 0.15F / 16F;

    /**
     * 台の灯り(リールの窓の枠): リーチの間は 3 つ目の枠が点滅(強いリーチは色が巡る)。当たると 3 つ全部の枠が光り、大当たり以上は色が流れる。
     */
    private static void lights(PoseStack pose, MultiBufferSource buffers, View v, float age) {
        if (v.spun < 0) return;
        // フリーズ: 窓が暗く落ちる(明ける前の 6 tick は白く脈打つ)
        if (age < v.pre) {
            float left = v.pre - age;
            int c = left < 6 && (int) age % 2 == 0 ? 0xFFFFFFFF : 0xFF050508;
            bar(pose, buffers, -PITCH - CELL / 2F - LAMP_GAP, WIN_Y0 - LAMP_GAP, PITCH + CELL / 2F + LAMP_GAP, WIN_Y1 + LAMP_GAP, c, FACE_Z + 0.002F);
            return;
        }
        // 変動の始まりの予告: 3 つの枠が予告の色で点滅(虹は色が巡る)
        int notice = com.mmmo.casino.SlotShow.notice(v.show);
        if (notice > com.mmmo.casino.SlotShow.NONE && age < v.pre + NOTICE_TICKS) {
            boolean on = (int) (age - v.pre) / 2 % 2 == 0;
            for (int i = 0; i < 3; i++) frame(pose, buffers, (i - 1) * PITCH, on ? tierColor(notice, age + i * 4) : 0xFF202024);
            return;
        }
        int second = v.pre + STOP[1], dev = com.mmmo.casino.SlotShow.develop(v.show);
        if (v.reach > 0 && age >= second && age < stop(v, 2)) {
            boolean on = (int) age / 2 % 2 == 0;
            boolean up = dev >= com.mmmo.casino.SlotShow.SUPER && age >= second + DEVELOP_AT;
            int c = up ? 0xFF000000 | Mth.hsvToRgb(((age * 0.05F) % 1F + 1F) % 1F, 0.8F, 1F) : on ? 0xFFFF3030 : 0xFF801010;
            // カットインの間は、その色で 3 つの枠が光る
            int cut = com.mmmo.casino.SlotShow.cutin(v.show);
            float cutAge = age - (stop(v, 2) - CUT_LEAD);
            if (cut > com.mmmo.casino.SlotShow.NONE && cutAge >= 0 && cutAge < CUT_TICKS) {
                for (int i = 0; i < 3; i++) frame(pose, buffers, (i - 1) * PITCH, tierColor(cut, age + i * 3));
                return;
            }
            if (up && dev >= com.mmmo.casino.SlotShow.KING) {
                // 王のリーチ: 3 つの枠全部に虹が流れる
                for (int i = 0; i < 3; i++) frame(pose, buffers, (i - 1) * PITCH, 0xFF000000 | Mth.hsvToRgb(((age * 0.06F + i * 0.18F) % 1F + 1F) % 1F, 0.85F, 1F));
                return;
            }
            frame(pose, buffers, PITCH, c);
            return;
        }
        if (v.win > 0 && age >= v.spinTicks && age < v.spinTicks + RESULT_TICKS) {
            float t = age - v.spinTicks;
            for (int i = 0; i < 3; i++) {
                int c = v.tier >= com.mmmo.casino.WinTier.BIG ? 0xFF000000 | Mth.hsvToRgb(((t * 0.04F + i * 0.2F) % 1F + 1F) % 1F, 0.75F, 1F)
                        : ((int) t / 3 + i) % 2 == 0 ? 0xFFFFD24A : 0xFFFFF4C0;
                frame(pose, buffers, (i - 1) * PITCH, c);
            }
        }
    }

    /** 色の段(casino/SlotShow)の色。虹は色が巡る。 */
    public static int tierColor(int tier, float age) {
        return switch (tier) {
            case com.mmmo.casino.SlotShow.BLUE -> 0xFF4A90FF;
            case com.mmmo.casino.SlotShow.GREEN -> 0xFF4CE070;
            case com.mmmo.casino.SlotShow.RED -> 0xFFFF3A3A;
            case com.mmmo.casino.SlotShow.GOLD -> (int) age / 2 % 2 == 0 ? 0xFFFFD24A : 0xFFFFF0B0;
            case com.mmmo.casino.SlotShow.RAINBOW -> 0xFF000000 | Mth.hsvToRgb(((age * 0.07F) % 1F + 1F) % 1F, 0.8F, 1F);
            default -> 0xFFFFFFFF;
        };
    }

    /** 群予告: 魔物の絵柄の群れが台の前を右から左へ駆け抜ける(跳ねながら)。 */
    private static void swarm(PoseStack pose, MultiBufferSource buffers, View v, float age) {
        if (v.spun < 0 || v.reach == 0 || !com.mmmo.casino.SlotShow.swarm(v.show)) return;
        float t = age - (v.pre + STOP[1] + SWARM_AT);
        if (t < 0 || t > SWARM_TICKS) return;
        int n = SWARM_COUNT;
        for (int k = 0; k < n; k++) {
            float u = (t - k * 3F) / (SWARM_TICKS - n * 3F);
            if (u < 0 || u > 1) continue;
            float x = 1.7F - 3.4F * u, y = SWARM_Y + (k % 3) * 0.16F + 0.06F * Math.abs(Mth.sin((t + k * 5) * 0.8F));
            sprite(pose, buffers, symbol(Math.floorMod((int) v.spun + k, Slots.SYMBOLS.length)), x, y, SWARM_Z + (k % 2) * 0.05F, SWARM_SIZE);
        }
    }

    private static final int SWARM_COUNT = 9;
    private static final float SWARM_Y = 1.05F, SWARM_Z = 0.62F, SWARM_SIZE = 0.34F;

    /** 切らない絵(真ん中が cx, cy、奥行き z)。 */
    private static void sprite(PoseStack pose, MultiBufferSource buffers, ResourceLocation tex, float cx, float cy, float z, float size) {
        float h = size / 2F;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(tex));
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        vc.addVertex(m, cx - h, cy + h, z).setColor(255, 255, 255, 255).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(m, cx - h, cy - h, z).setColor(255, 255, 255, 255).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(m, cx + h, cy - h, z).setColor(255, 255, 255, 255).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(m, cx + h, cy + h, z).setColor(255, 255, 255, 255).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
    }

    /** リール 1 本の窓の枠(真ん中が cx)。 */
    private static void frame(PoseStack pose, MultiBufferSource buffers, float cx, int argb) {
        float x0 = cx - CELL / 2F - LAMP_GAP - LAMP, x1 = cx + CELL / 2F + LAMP_GAP + LAMP, y0 = WIN_Y0 - LAMP_GAP - LAMP, y1 = WIN_Y1 + LAMP_GAP + LAMP;
        bar(pose, buffers, x0, y0, x1, y0 + LAMP, argb);
        bar(pose, buffers, x0, y1 - LAMP, x1, y1, argb);
        bar(pose, buffers, x0, y0, x0 + LAMP, y1, argb);
        bar(pose, buffers, x1 - LAMP, y0, x1, y1, argb);
    }

    private static void bar(PoseStack pose, MultiBufferSource buffers, float x0, float y0, float x1, float y1, int argb) {
        bar(pose, buffers, x0, y0, x1, y1, argb, FACE_Z);
    }

    private static void bar(PoseStack pose, MultiBufferSource buffers, float x0, float y0, float x1, float y1, int argb, float z) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
        vc.addVertex(m, x0, y1, z).setColor(r, g, b, 255).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(m, x0, y0, z).setColor(r, g, b, 255).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(m, x1, y0, z).setColor(r, g, b, 255).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(m, x1, y1, z).setColor(r, g, b, 255).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
    }

    private static void line(Font font, PoseStack pose, MultiBufferSource buffers, Component text, int y, int color, int outline) {
        font.drawInBatch8xOutline(text.getVisualOrderText(), -font.width(text) / 2F, y, color, outline, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
    }

    /** リールの絵柄 1 つ(中心が cx, cy)。窓(WIN_Y0〜WIN_Y1)からはみ出す分は切る。 */
    private static void cell(PoseStack pose, MultiBufferSource buffers, ResourceLocation tex, float cx, float cy) {
        float y0 = cy - CELL / 2F, y1 = cy + CELL / 2F;
        float lo = Math.max(y0, WIN_Y0), hi = Math.min(y1, WIN_Y1);
        if (hi <= lo) return;
        // 絵は上が v = 0
        float v0 = (y1 - hi) / CELL, v1 = (y1 - lo) / CELL;
        float x0 = cx - CELL / 2F, x1 = cx + CELL / 2F;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(tex));
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        vertex(vc, p, m, x0, hi, 0, v0);
        vertex(vc, p, m, x0, lo, 0, v1);
        vertex(vc, p, m, x1, lo, 1, v1);
        vertex(vc, p, m, x1, hi, 1, v0);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, Matrix4f m, float x, float y, float u, float v) {
        vc.addVertex(m, x, y, FACE_Z).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
    }
}
