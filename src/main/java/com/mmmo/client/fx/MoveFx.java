package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModParticles;
import com.mmmo.mount.MountEntity;
import com.mmmo.ui.MoveFxRules;
import com.mmmo.ui.MoveFxRules.Ground;
import com.mmmo.ui.MoveFxRules.Kind;
import com.mojang.math.Axis;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;

/**
 * 加速の演出(依頼者の指示 2026-11-26。決まりは ui/MoveFxRules)。馬のダッシュの間(プレイヤーの走りには付けない: 依頼者の指示 2026-11-26「通常のダッシュの演出は抜いて」):
 * 足元の土煙・草しぶき(地面の材質で変える。加速の瞬間は大きく弾ける)、画面の端の風の筋、視野が広がる、風の音。
 * 土煙は周りの人の速く駆ける馬にも出す(風の筋・視野・音は自分だけ)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class MoveFx {

    public static final ResourceLocation LAYER = Mmmo.id("move_fx");
    /** 周りの人の土煙を出す距離と、速く駆けていると見なす馬の速さ(ブロック/tick)。 */
    public static final double OTHERS_RANGE = 32, FAST_HORSE = 0.42;
    /** 土煙を出す最低の速さ(ブロック/tick。壁に当たって止まっている時は出さない)。 */
    public static final double MIN_SPEED = 0.12;
    /** 風の筋の数・流れる速さ(1 tick に進む割合)・太さ(画素)・長さ(画面の対角の半分に対する割合)。 */
    public static final int STREAKS = 26;
    public static final int STREAK_COLOR = 0xEEF6FF;
    public static final float STREAK_SPEED = 0.07F, STREAK_WIDTH = 2.5F, STREAK_LENGTH = 0.16F;

    /** 強さ(0〜1)と、今の加速の種類(抜けている間も前の種類のまま)。 */
    private static float level, levelPrev;
    private static Kind kind = Kind.HORSE;
    private static boolean on;
    private static long ticks;
    private static Wind wind;

    private MoveFx() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (p == null || level == null || mc.isPaused()) {
            MoveFx.level = levelPrev = 0F;
            on = false;
            return;
        }
        ticks++;
        // 自分
        Kind now = null;
        Entity body = p;
        if (p.getVehicle() instanceof MountEntity m) {
            body = m;
            if (m.dashing() && m.onGround()) now = Kind.HORSE;
        }
        boolean was = on;
        on = now != null;
        if (on) kind = now;
        levelPrev = MoveFx.level;
        MoveFx.level = MoveFxRules.step(MoveFx.level, on);
        if (on) {
            if (!was) burst(mc, level, body, kind);
            // 止まっている(壁に当たっている)間は舞わせない
            if (body.getDeltaMovement().horizontalDistance() > MIN_SPEED) dust(mc, level, body, kind, 1F);
        }
        // 風の音(自分だけ。強さで大きさを変える)
        if (MoveFx.level > 0F && (wind == null || wind.isStopped())) {
            wind = new Wind();
            mc.getSoundManager().play(wind);
        }
        // 周りの人の速く駆ける馬(土煙だけ。控えめ)
        if (ticks % 2 == 0) {
            for (Player o : level.players()) {
                if (o == p || o.distanceToSqr(p) > OTHERS_RANGE * OTHERS_RANGE) continue;
                if (o.getVehicle() instanceof MountEntity m) {
                    if (m.onGround() && m.getDeltaMovement().horizontalDistance() > FAST_HORSE) dust(mc, level, m, Kind.HORSE, 0.6F);
                }
            }
        }
    }

    /** 視野を広げる(マイクラの「視野の効果」の設定に従う。広がりと戻りはマイクラが滑らかにする)。 */
    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent event) {
        if (level <= 0F || event.getPlayer() != Minecraft.getInstance().player) return;
        float scale = Minecraft.getInstance().options.fovEffectScale().get().floatValue();
        event.setNewFovModifier(event.getNewFovModifier() * MoveFxRules.fov(kind, level, scale));
    }

    // ---- 土煙

    /** 加速の瞬間: 足元から大きく弾ける土煙と、風の破裂の音。 */
    private static void burst(Minecraft mc, ClientLevel level, Entity body, Kind k) {
        RandomSource r = level.random;
        BlockPos feet = body.blockPosition();
        BlockState fs = level.getBlockState(feet), below = level.getBlockState(feet.below());
        Ground g = MoveFxRules.ground(fs, below);
        float d = MoveFxRules.dustScale(g);
        if (d > 0F) {
            Vec3 back = forward(body).scale(-1);
            int color = dustColor(level, feet.below(), below, g);
            for (int i = 0; i < k.burst; i++) {
                double a = r.nextDouble() * Math.PI * 2, s = (k == Kind.HORSE ? 0.14 : 0.08) * (0.5 + r.nextDouble());
                double vx = Math.cos(a) * s + back.x * s, vz = Math.sin(a) * s + back.z * s;
                puff(mc, body.getX() + Math.cos(a) * 0.3, body.getY() + 0.05, body.getZ() + Math.sin(a) * 0.3, vx, 0.03 + r.nextDouble() * 0.04, vz,
                        color, (k == Kind.HORSE ? 1.2F : 0.7F), (k == Kind.HORSE ? 3.0F : 1.8F), 0.85F * Math.min(1F, d), 24 + r.nextInt(10));
            }
            bits(mc, level, body, g == Ground.WATER ? null : below, fs, k.burst / 2, 0.18);
        }
        float vol = k == Kind.HORSE ? 0.55F : 0.18F, pitch = k == Kind.HORSE ? 1.25F : 1.6F;
        if (body == mc.player || body == mc.player.getVehicle())
            mc.level.playLocalSound(body.getX(), body.getY(), body.getZ(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, vol, pitch, false);
    }

    /** 走っている間の土煙(1 tick 分)。馬は後ろ足 2 本と前足、人は左右の足を交互に。scale = 数と濃さの倍率。 */
    private static void dust(Minecraft mc, ClientLevel level, Entity body, Kind k, float scale) {
        RandomSource r = level.random;
        BlockPos feet = body.blockPosition();
        BlockState fs = level.getBlockState(feet), below = level.getBlockState(feet.below());
        Ground g = MoveFxRules.ground(fs, below);
        float d = MoveFxRules.dustScale(g) * scale;
        if (d <= 0F) return;
        Vec3 f = forward(body), side = new Vec3(-f.z, 0, f.x);
        int color = dustColor(level, feet.below(), below, g);
        int n = Math.max(1, Math.round(k.dustPerTick * scale));
        for (int i = 0; i < n; i++) {
            double fwd, lat;
            if (k == Kind.HORSE) {
                fwd = i % 2 == 0 ? 0.6 : -0.7;
                lat = ((i / 2 + ticks) % 2 == 0 ? 1 : -1) * 0.45;
            } else {
                fwd = -0.15;
                lat = ((ticks + i) % 2 == 0 ? 1 : -1) * 0.3;
            }
            double x = body.getX() + f.x * fwd + side.x * lat, z = body.getZ() + f.z * fwd + side.z * lat;
            double v = (k == Kind.HORSE ? 0.06 : 0.035) * (0.6 + r.nextDouble() * 0.8);
            // 横へ広がる勢い(体の陰に隠れず、横と後ろへ舞って見える)
            double out = (k == Kind.HORSE ? 0.09 : 0.045) * (0.5 + r.nextDouble()) * Math.signum(lat);
            if (g == Ground.WATER) {
                for (int j = 0; j < 3; j++) mc.level.addParticle(ParticleTypes.SPLASH, x + r.nextGaussian() * 0.2, body.getY() + 0.1, z + r.nextGaussian() * 0.2, -f.x * v, 0.1, -f.z * v);
                continue;
            }
            puff(mc, x, body.getY() + 0.1, z, -f.x * v + side.x * out, 0.02 + r.nextDouble() * 0.025, -f.z * v + side.z * out,
                    color, k == Kind.HORSE ? 0.9F : 0.5F, k == Kind.HORSE ? 2.2F : 1.3F, (k == Kind.HORSE ? 0.55F : 0.65F) * Math.min(1.1F, d), 22 + r.nextInt(12));
            if (g == Ground.SNOW && r.nextInt(2) == 0) mc.level.addParticle(ParticleTypes.SNOWFLAKE, x, body.getY() + 0.1, z, -f.x * v, 0.06, -f.z * v);
        }
        if (r.nextFloat() < (k == Kind.HORSE ? 0.9F : 0.35F) * scale) bits(mc, level, body, below, fs, k == Kind.HORSE ? 2 : 1, 0.12);
    }

    /** 地面のかけら(土・砂・雪の粒)と、足元の草花のしぶき(葉と花びら)。 */
    private static void bits(Minecraft mc, ClientLevel level, Entity body, BlockState ground, BlockState feet, int n, double up) {
        RandomSource r = level.random;
        Vec3 f = forward(body);
        for (int i = 0; i < n; i++) {
            double x = body.getX() + r.nextGaussian() * 0.3, z = body.getZ() + r.nextGaussian() * 0.3;
            if (ground != null && !ground.isAir())
                mc.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, body.getY() + 0.1, z, -f.x * 0.1 + r.nextGaussian() * 0.04, up * (0.5 + r.nextDouble()), -f.z * 0.1 + r.nextGaussian() * 0.04);
        }
        // 草しぶき: 足の高さに草花があれば、その葉を後ろ上へ散らす。花は花びらも
        if (!feet.isAir() && feet.getFluidState().isEmpty() && feet.canBeReplaced()) {
            for (int i = 0; i < n + 2; i++) {
                double x = body.getX() + r.nextGaussian() * 0.35, z = body.getZ() + r.nextGaussian() * 0.35;
                mc.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, feet), x, body.getY() + 0.3, z, -f.x * 0.12 + r.nextGaussian() * 0.05, 0.12 + r.nextDouble() * 0.12, -f.z * 0.12 + r.nextGaussian() * 0.05);
            }
            if (feet.is(BlockTags.FLOWERS)) {
                int pc = feet.getMapColor(level, body.blockPosition()).col;
                for (int i = 0; i < 2; i++) {
                    FxParticle p = make(mc, ModParticles.FX_PETAL.get(), body.getX() + r.nextGaussian() * 0.3, body.getY() + 0.4, body.getZ() + r.nextGaussian() * 0.3,
                            -f.x * 0.08 + r.nextGaussian() * 0.03, 0.06 + r.nextDouble() * 0.05, -f.z * 0.08 + r.nextGaussian() * 0.03);
                    if (p != null) p.color(pc).size(0.12F, 0.1F).life(24 + r.nextInt(12)).grav(0.02F).drag(0.95F).spin(0.15F * (r.nextBoolean() ? 1 : -1), r.nextFloat() * 6.28F).alpha(0.95F, 0.05F, 0.3F);
                }
            }
        }
    }

    private static void puff(Minecraft mc, double x, double y, double z, double vx, double vy, double vz, int color, float s0, float s1, float alpha, int life) {
        FxParticle p = make(mc, ModParticles.FX_PUFF.get(), x, y, z, vx, vy, vz);
        if (p == null) return;
        p.color(color).size(s0, s1).ease(0.5F).life(life).drag(0.9F).alpha(alpha, 0.1F, 0.6F).spin(mc.level.random.nextFloat() * 0.06F - 0.03F, mc.level.random.nextFloat() * 6.28F);
    }

    private static FxParticle make(Minecraft mc, SimpleParticleType type, double x, double y, double z, double dx, double dy, double dz) {
        Particle p = mc.particleEngine.createParticle(type, x, y, z, dx, dy, dz);
        return p instanceof FxParticle f ? f : null;
    }

    /** 土煙の色: 地面の地図の色を白へ寄せる(砂は砂色、草地は土色、雪は白)。 */
    private static int dustColor(ClientLevel level, BlockPos pos, BlockState below, Ground g) {
        int base = switch (g) {
            case GRASS -> 0x8A6B47;   // 草の上でも舞うのは土
            case SNOW -> 0xF4F8FF;
            default -> below.getMapColor(level, pos).col;
        };
        // 舞い上がった土は地面より白っぽく見える
        return MobFxClient.mix(base, 0xFFFFFF, g == Ground.SNOW ? 0F : 0.5F);
    }

    private static Vec3 forward(Entity e) {
        Vec3 v = e.getDeltaMovement();
        if (v.horizontalDistanceSqr() > 1.0E-4) return new Vec3(v.x, 0, v.z).normalize();
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    // ---- 風の筋(画面の端)

    public static void render(GuiGraphics g, DeltaTracker delta) {
        float pt = delta.getGameTimeDeltaPartialTick(true);
        float lv = Mth.lerp(pt, levelPrev, level);
        if (lv <= 0.01F) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float cx = w / 2F, cy = h / 2F, radius = (float) Math.sqrt(cx * cx + cy * cy);
        float alpha = kind.streakAlpha * lv;
        float time = ticks + pt;
        for (int i = 0; i < STREAKS; i++) {
            // 筋ごとに決まった向きと位相(毎回同じ並びにしない: i から決まる値)
            float seed = (i * 0.618034F) % 1F;
            float ang = i * (360F / STREAKS) + seed * 14F;
            float prog = (time * STREAK_SPEED * (0.8F + seed * 0.5F) + seed) % 1F;
            float r0 = radius * (0.36F + prog * 0.62F);
            float len = radius * STREAK_LENGTH * (0.6F + seed * 0.7F) * (0.5F + lv * 0.5F);
            float a = alpha * Mth.sin(prog * Mth.PI);
            if (a <= 0.01F) continue;
            g.pose().pushPose();
            g.pose().translate(cx, cy, 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees(ang));
            float half = STREAK_WIDTH / 2F;
            g.pose().translate(-half, r0, 0);
            int wpx = Math.max(1, Math.round(STREAK_WIDTH)), l = Math.round(len);
            // 明るい景色の上でも見えるよう、両側に薄い影の筋を添える(外へ向かって濃くなる)
            int shade = Mth.clamp(Math.round(a * 0.45F * 255F), 0, 255) << 24 | 0x1A2230;
            g.fillGradient(-1, 0, 0, l, 0, shade);
            g.fillGradient(wpx, 0, wpx + 1, l, 0, shade);
            g.fillGradient(0, 0, wpx, l, argb(0F), argb(a));
            g.pose().popPose();
        }
    }

    private static int argb(float a) {
        return Mth.clamp(Math.round(a * 255F), 0, 255) << 24 | STREAK_COLOR;
    }

    // ---- 風の音

    /** 走っている間の耳元の風(エリトラの風の音を、強さに合わせて鳴らす)。強さが 0 になったら止まる。 */
    private static final class Wind extends AbstractTickableSoundInstance {
        Wind() {
            super(SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.relative = true;
        }

        @Override
        public void tick() {
            if (level <= 0F) {
                stop();
                return;
            }
            this.volume = Math.max(0.01F, kind.windVolume * level);
            this.pitch = kind == Kind.HORSE ? 1.0F : 1.15F;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }

}
