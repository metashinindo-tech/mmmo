package com.mmmo.client.casino;

import com.mmmo.Mmmo;
import com.mmmo.casino.WinTier;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * カジノの当たりとリーチの演出(依頼者の指示 2026-11-26「カジノの演出強化して」「射幸心を煽るように」)。クライアントだけの見た目と音(バニラの音)。
 * <ul>
 *   <li>当たり(celebrate): 台や机から金貨が噴き出して床で跳ねる。大当たりから紙吹雪と鐘の和音、超大当たりは花火と長い噴水</li>
 *   <li>自分の大当たり以上(banner): 画面の真ん中に大きな字と、払い戻しの数え上げ(client/ui/hud/CasinoWinHud)。数える間は音が上がっていく</li>
 *   <li>リーチ(reachStart・reachBeat): 始まりの合図と、止まるまで速くなる鼓動の音</li>
 * </ul>
 * 段は casino/WinTier。噴水の量・長さ・音は私の判断。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class CasinoFx {

    private static final ResourceLocation COIN = Mmmo.id("textures/gui/casino/coin.png"), WHITE = Mmmo.id("textures/gui/casino/white.png");
    /** 段ごとの噴水の長さ(tick)と、1 tick に出す金貨の数。 */
    private static final int[] FOUNTAIN_TICKS = {0, 8, 40, 110}, COINS_PER_TICK = {0, 2, 3, 5};
    /** 大当たり以上の画面の字を出す長さと、数え上げの長さ(tick)。 */
    public static final int BIG_BANNER_TICKS = 90, JACKPOT_BANNER_TICKS = 150, BIG_COUNT_TICKS = 40, JACKPOT_COUNT_TICKS = 80;
    private static final int MAX_BITS = 700;
    private static final double RANGE = 48;
    /** 紙吹雪の色。 */
    private static final int[] CONFETTI = {0xFFE84050, 0xFFFFD24A, 0xFF50C8F0, 0xFFE070E0, 0xFF60D070, 0xFFFFFFFF};
    private static final IntList FIREWORK_COLORS = IntList.of(0xFFD24A, 0xE84050, 0x50C8F0), FIREWORK_FADE = IntList.of(0xFFFFFF);

    /** 金貨 1 枚か紙吹雪 1 枚。 */
    private static final class Bit {
        double x, y, z, px, py, pz, vx, vy, vz, floor;
        float spin, spinV, size;
        int age, life, color;
        boolean coin, bounced;
    }

    /** 噴き出している所 1 つ。 */
    private static final class Fountain {
        Vec3 at;
        double floor;
        int tier, age;
    }

    private static final List<Bit> BITS = new ArrayList<>();
    private static final List<Fountain> FOUNTAINS = new ArrayList<>();
    private static final RandomSource RAND = RandomSource.create();
    private static long ticks;
    private static int bannerTier;
    private static long bannerAmount, bannerAt = -1;
    private static boolean bannerBalls;

    private CasinoFx() {}

    public static void reset() {
        BITS.clear();
        FOUNTAINS.clear();
        bannerAt = -1;
    }

    /** 当たりの演出を at(台の画面・机の真ん中)から始める。floor = 金貨が跳ねる床の高さ。 */
    public static void celebrate(Vec3 at, double floor, int tier) {
        Minecraft mc = Minecraft.getInstance();
        if (tier <= WinTier.NONE || mc.level == null || mc.player == null || mc.player.position().distanceToSqr(at) > RANGE * RANGE) return;
        Fountain f = new Fountain();
        f.at = at;
        f.floor = floor;
        f.tier = Math.min(tier, WinTier.JACKPOT);
        FOUNTAINS.add(f);
        sound(at, SoundEvents.PLAYER_LEVELUP, tier >= WinTier.BIG ? 0.8F : 0.5F, tier >= WinTier.BIG ? 1.0F : 1.3F);
    }

    /** 自分の大当たり以上: 画面の真ん中の大きな字と数え上げ。balls = 玉(パチンコ)、そうでなければコイン。 */
    public static void banner(int tier, long amount, boolean balls) {
        if (tier < WinTier.BIG) return;
        bannerTier = tier;
        bannerAmount = amount;
        bannerBalls = balls;
        bannerAt = ticks;
    }

    /** 今出している画面の字の段(出していなければ NONE)。 */
    public static int bannerTier() {
        return bannerAt >= 0 && ticks - bannerAt < bannerTicks() ? bannerTier : WinTier.NONE;
    }

    public static boolean bannerBalls() {
        return bannerBalls;
    }

    /** 画面の字を出してからの時間(tick。小数は描く瞬間の途中)。 */
    public static float bannerAge(float partial) {
        return ticks - bannerAt + partial;
    }

    public static int bannerTicks() {
        return bannerTier >= WinTier.JACKPOT ? JACKPOT_BANNER_TICKS : BIG_BANNER_TICKS;
    }

    /** 数え上げの今の数(初めは速く、終わりはゆっくり)。 */
    public static long bannerCount(float partial) {
        int len = bannerTier >= WinTier.JACKPOT ? JACKPOT_COUNT_TICKS : BIG_COUNT_TICKS;
        float t = Mth.clamp(bannerAge(partial) / len, 0F, 1F);
        float eased = 1F - (1F - t) * (1F - t) * (1F - t);
        return Math.round(bannerAmount * (double) eased);
    }

    /** リーチの始まりの合図(strong = 強いリーチ)。 */
    public static void reachStart(Vec3 at, boolean strong) {
        sound(at, SoundEvents.NOTE_BLOCK_BELL.value(), 0.9F, 1.5F);
        sound(at, SoundEvents.NOTE_BLOCK_BELL.value(), 0.9F, 2.0F);
        if (strong) sound(at, SoundEvents.BEACON_ACTIVATE, 1.0F, 1.4F);
    }

    /** リーチの間の鼓動(age = リーチが始まってから、left = 止まるまで。止まる前ほど速く高くなる)。 */
    public static void reachBeat(Vec3 at, int age, int left, boolean strong) {
        int every = left > 40 ? 10 : left > 20 ? 6 : 3;
        if (age % every != 0) return;
        sound(at, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.8F, 1.0F);
        float pitch = 0.7F + 1.3F * Mth.clamp(age / (float) (age + left), 0F, 1F);
        sound(at, (strong ? SoundEvents.NOTE_BLOCK_BIT : SoundEvents.NOTE_BLOCK_HAT).value(), 0.5F, pitch);
    }

    // ---- スロットの演出の脚本(casino/SlotShow。2026-11-27「演出豪華に射幸心を煽る」。考え方は docs/notes/p4-casino-fx.md)

    /** 変動の始まりの予告(色の段)。上の段ほど音が重なり、赤から台の周りに光の粒。 */
    public static void notice(Vec3 at, int tier) {
        if (tier <= com.mmmo.casino.SlotShow.NONE) return;
        sound(at, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7F, 0.9F + 0.15F * tier);
        if (tier >= com.mmmo.casino.SlotShow.RED) {
            sound(at, SoundEvents.NOTE_BLOCK_BELL.value(), 0.9F, 1.2F + 0.1F * tier);
            sparks(at, tier >= com.mmmo.casino.SlotShow.GOLD ? 24 : 12, net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK);
        }
        if (tier >= com.mmmo.casino.SlotShow.GOLD) sound(at, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 1.0F);
        if (tier >= com.mmmo.casino.SlotShow.RAINBOW) {
            sound(at, SoundEvents.PLAYER_LEVELUP, 0.9F, 1.6F);
            sparks(at, 40, net.minecraft.core.particles.ParticleTypes.END_ROD);
        }
    }

    /** リーチの発展(スーパー・王)。 */
    public static void develop(Vec3 at, int level) {
        sound(at, SoundEvents.TRIDENT_THUNDER.value(), level >= com.mmmo.casino.SlotShow.KING ? 0.7F : 0.4F, level >= com.mmmo.casino.SlotShow.KING ? 0.7F : 1.2F);
        sound(at, SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 0.75F);
        if (level >= com.mmmo.casino.SlotShow.KING) sound(at, SoundEvents.ENDER_DRAGON_GROWL, 0.35F, 1.3F);
        sparks(at, level >= com.mmmo.casino.SlotShow.KING ? 40 : 20, net.minecraft.core.particles.ParticleTypes.FIREWORK);
    }

    /** 群予告: 魔物の群れが駆け抜ける足音。 */
    public static void swarm(Vec3 at) {
        sound(at, SoundEvents.HORSE_GALLOP, 1.0F, 1.4F);
        sound(at, SoundEvents.RAVAGER_ROAR, 0.25F, 1.6F);
    }

    /** 3 つ目が止まる前のカットイン(色の段)。 */
    public static void cutin(Vec3 at, int tier) {
        if (tier <= com.mmmo.casino.SlotShow.NONE) return;
        sound(at, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.8F + 0.1F * tier);
        sound(at, SoundEvents.NOTE_BLOCK_PLING.value(), 0.9F, 0.8F + 0.2F * tier);
        if (tier >= com.mmmo.casino.SlotShow.GOLD) sound(at, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.8F, 1.0F);
    }

    /** フリーズの始まり: 灯りが落ちる低い音(後は無音)。 */
    public static void freezeStart(Vec3 at) {
        sound(at, SoundEvents.BEACON_DEACTIVATE, 1.0F, 0.5F);
    }

    /** フリーズの溜め(明ける直前の地鳴り)。 */
    public static void freezeRumble(Vec3 at) {
        sound(at, SoundEvents.WARDEN_SONIC_CHARGE, 0.6F, 1.2F);
    }

    /** フリーズが明ける: 閃光と爆ぜる音。 */
    public static void freezeBurst(Vec3 at) {
        sound(at, SoundEvents.TOTEM_USE, 0.8F, 1.1F);
        sound(at, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.0F, 1.0F);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.FLASH, at.x, at.y + 0.3, at.z, 0, 0, 0);
        sparks(at, 60, net.minecraft.core.particles.ParticleTypes.END_ROD);
    }

    /** 台の周りに光の粒を散らす。 */
    private static void sparks(Vec3 at, int n, net.minecraft.core.particles.SimpleParticleType type) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.player.position().distanceToSqr(at) > RANGE * RANGE) return;
        for (int i = 0; i < n; i++) {
            double a = RAND.nextDouble() * Mth.TWO_PI, r = 0.4 + RAND.nextDouble() * 0.4;
            mc.level.addParticle(type, at.x + Math.cos(a) * r, at.y + RAND.nextDouble() * 1.4 - 0.2, at.z + Math.sin(a) * r,
                    Math.cos(a) * 0.08, 0.04 + RAND.nextDouble() * 0.08, Math.sin(a) * 0.08);
        }
    }

    private static void sound(Vec3 at, SoundEvent s, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.level.playLocalSound(at.x, at.y, at.z, s, SoundSource.BLOCKS, volume, pitch, false);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        ticks++;
        for (Iterator<Fountain> it = FOUNTAINS.iterator(); it.hasNext(); ) {
            Fountain f = it.next();
            int age = f.age++;
            if (age >= FOUNTAIN_TICKS[f.tier]) {
                it.remove();
                continue;
            }
            for (int i = 0; i < COINS_PER_TICK[f.tier]; i++) spawn(f, true);
            if (f.tier >= WinTier.BIG) for (int i = 0; i < f.tier; i++) spawn(f, false);
            if (age % 3 == 0) sound(f.at, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.25F, 0.8F + RAND.nextFloat() * 0.8F);
            if (f.tier >= WinTier.BIG && age < 12 && age % 3 == 0) {
                // 鐘の和音(ド・ミ・ソ・ド)
                float[] chord = {1.0F, 1.26F, 1.5F, 2.0F};
                sound(f.at, SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, chord[age / 3]);
            }
            if (f.tier >= WinTier.JACKPOT) {
                if (age == 14) sound(f.at, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 1.0F);
                if (age % 14 == 0) {
                    double ox = (RAND.nextDouble() - 0.5) * 6, oz = (RAND.nextDouble() - 0.5) * 6;
                    FireworkExplosion.Shape shape = FireworkExplosion.Shape.values()[RAND.nextInt(3)];
                    mc.level.createFireworks(f.at.x + ox, f.at.y + 3.5 + RAND.nextDouble() * 2, f.at.z + oz, 0, 0, 0,
                            List.of(new FireworkExplosion(shape, FIREWORK_COLORS, FIREWORK_FADE, true, true)));
                }
            }
        }
        for (Iterator<Bit> it = BITS.iterator(); it.hasNext(); ) {
            Bit b = it.next();
            if (++b.age > b.life) {
                it.remove();
                continue;
            }
            b.px = b.x;
            b.py = b.y;
            b.pz = b.z;
            if (b.coin) {
                b.vy -= 0.035;
                b.vx *= 0.985;
                b.vz *= 0.985;
            } else {
                b.vy = Math.max(b.vy - 0.012, -0.045);
                b.vx = b.vx * 0.94 + Mth.sin(b.age * 0.3F + b.spin) * 0.004;
                b.vz *= 0.94;
            }
            b.x += b.vx;
            b.y += b.vy;
            b.z += b.vz;
            if (b.y < b.floor) {
                b.y = b.floor;
                if (b.coin && !b.bounced) {
                    b.vy = -b.vy * 0.35;
                    b.bounced = true;
                } else {
                    b.vy = 0;
                    b.vx *= 0.6;
                    b.vz *= 0.6;
                    b.spinV *= 0.8F;
                }
            }
            b.spin += b.spinV;
        }
        // 自分の数え上げの音(数が増えている間、だんだん高く)
        int tier = bannerTier();
        if (tier >= WinTier.BIG) {
            int len = tier >= WinTier.JACKPOT ? JACKPOT_COUNT_TICKS : BIG_COUNT_TICKS;
            long age = ticks - bannerAt;
            if (age < len && age % 2 == 0)
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F + 1.2F * age / len, 0.35F));
        }
    }

    private static void spawn(Fountain f, boolean coin) {
        if (BITS.size() >= MAX_BITS) return;
        Bit b = new Bit();
        b.coin = coin;
        b.x = b.px = f.at.x + (RAND.nextDouble() - 0.5) * 0.3;
        b.y = b.py = f.at.y;
        b.z = b.pz = f.at.z + (RAND.nextDouble() - 0.5) * 0.3;
        double spread = f.tier >= WinTier.JACKPOT ? 0.16 : 0.1;
        b.vx = (RAND.nextDouble() - 0.5) * spread * 2;
        b.vz = (RAND.nextDouble() - 0.5) * spread * 2;
        b.vy = coin ? 0.22 + RAND.nextDouble() * (f.tier >= WinTier.JACKPOT ? 0.28 : 0.16) : 0.25 + RAND.nextDouble() * 0.2;
        b.floor = f.floor + 0.02;
        b.spin = RAND.nextFloat() * Mth.TWO_PI;
        b.spinV = coin ? 0.3F + RAND.nextFloat() * 0.4F : 0.2F;
        b.size = coin ? 0.16F + RAND.nextFloat() * 0.05F : 0.07F;
        b.life = coin ? 45 + RAND.nextInt(25) : 80 + RAND.nextInt(30);
        b.color = CONFETTI[RAND.nextInt(CONFETTI.length)];
        BITS.add(b);
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || BITS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        var facing = mc.getEntityRenderDispatcher().cameraOrientation();
        for (Bit b : BITS) {
            double x = Mth.lerp(partial, b.px, b.x), y = Mth.lerp(partial, b.py, b.y), z = Mth.lerp(partial, b.pz, b.z);
            float shrink = b.life - b.age < 8 ? (b.life - b.age) / 8F : 1F;
            pose.pushPose();
            pose.translate(x - cam.x, y - cam.y, z - cam.z);
            pose.mulPose(facing);
            float spin = b.spin + b.spinV * partial;
            float hw, hh;
            if (b.coin) {
                // 縦に回る金貨: 横幅が回りに合わせて縮む
                hw = b.size * shrink * Math.max(0.15F, Math.abs(Mth.cos(spin))) / 2F;
                hh = b.size * shrink / 2F;
            } else {
                pose.mulPose(com.mojang.math.Axis.ZP.rotation(spin));
                hw = b.size * shrink * (0.4F + 0.6F * Math.abs(Mth.cos(spin * 1.7F))) / 2F;
                hh = b.size * shrink * 0.6F / 2F;
            }
            quad(buffers.getBuffer(RenderType.entityCutoutNoCull(b.coin ? COIN : WHITE)), pose, hw, hh, b.coin ? 0xFFFFFFFF : b.color);
            pose.popPose();
        }
        buffers.endBatch();
    }

    private static void quad(VertexConsumer vc, PoseStack pose, float hw, float hh, int argb) {
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, bl = argb & 0xFF;
        vc.addVertex(m, -hw, hh, 0).setColor(r, g, bl, 255).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(m, -hw, -hh, 0).setColor(r, g, bl, 255).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(m, hw, -hh, 0).setColor(r, g, bl, 255).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(m, hw, hh, 0).setColor(r, g, bl, 255).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
    }
}
