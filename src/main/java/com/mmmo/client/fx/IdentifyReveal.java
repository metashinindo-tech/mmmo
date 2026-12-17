package com.mmmo.client.fx;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.loot.Gear;
import com.mmmo.ui.RevealTimeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

/**
 * 鑑定でレア以上が出た時の演出(依頼者の指示 2026-11-24 で作り直し。手本は依頼者の動画 3 本。クライアントのみ。時間割は ui/RevealTimeline)。
 * 1. 未鑑定の装備の絵が、暗い影のまま回りながら画面の真ん中へ飛んでくる。後ろが暗くなる。
 * 2. 後ろからドット調の光の筋が伸びる。無色で始まり、見せる段の色を下から上がっていく(昇格。上がるたびに光って鳴る)。
 * 3. 絵にひびが 3 回入り、だんだん明るくなって揺れる。
 * 4. 破裂: 画面が白く光り、ドットの欠片と輪が飛び、長い光の筋が走る。本当の絵が弾んで出る。
 * 5. 周りにドットの光のもや・瞬く星、上に装備の名前(レア度の色。レア度の名前は出さない: 依頼者の指示 2026-11-17)。
 * クリック(と Esc)で飛ばせる: 破裂の前なら破裂へ、後なら閉じる。音はバニラの物を鳴らすだけ(本作の音は作らない)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class IdentifyReveal {

    /** ドットの大きさ(GUI の画素)。光の筋・もや・欠片はこの格子に揃える。 */
    private static final int P = 2;
    /** 装備の絵の大きさ(16 画素の何倍か)。 */
    private static final float ICON = 4F;
    /** 光の筋の数(強さ 1〜3)。 */
    private static final int[] RAYS = {0, 8, 10, 12};
    /** 無色の光(昇格の前)。 */
    private static final int NEUTRAL = 0xD8DCE8;
    /** 周りの粒を出す長さ(tick)。 */
    private static final int PARTICLE_TICKS = 30;

    private static ItemStack stack = ItemStack.EMPTY;
    private static GearRarity rarity = GearRarity.NORMAL;
    private static int grade;
    private static List<GearRarity> steps = List.of();
    private static long startMs;
    /** 飛ばした分の秒(経過に足す)と、終わる時刻(飛ばすと短くなる)。 */
    private static float offset, endAt;
    private static int particleTicks;
    /** 鳴らした段・ひび・破裂(同じ音を 2 回鳴らさない)。 */
    private static int soundStep, soundCrack;
    private static boolean burstDone;
    /** ひび(絵の 16 画素の座標。中心が 0)。cracks.get(i) = i 本目の折れ線。 */
    private static final List<float[]> CRACK_LINES = new ArrayList<>();
    private static final List<Shard> SHARDS = new ArrayList<>();
    private static long seed;

    private record Shard(float x, float y, float vx, float vy, int size, int color, float life) {}

    private IdentifyReveal() {}

    public static void start(ItemStack s) {
        if (s == null || s.isEmpty() || !Gear.isGear(s)) return;
        GearRarity r = Gear.data(s).rarity();
        int gr = Gear.revealGrade(r);
        if (gr <= 0) return;
        stack = s;
        rarity = r;
        grade = gr;
        seed = Util.getMillis() ^ s.hashCode();
        Random rnd = new Random(seed);
        steps = RevealTimeline.steps(r, rnd);
        startMs = Util.getMillis();
        offset = 0F;
        endAt = RevealTimeline.end(grade);
        soundStep = -1;
        soundCrack = 0;
        burstDone = false;
        SHARDS.clear();
        makeCracks(rnd);
        particleTicks = 0;
        play(SoundEvents.ENDER_EYE_LAUNCH, 1.3F, 0.8F);
    }

    public static boolean active() {
        return grade > 0 && t() < endAt;
    }

    private static float t() {
        return (Util.getMillis() - startMs) / 1000F + offset;
    }

    /** 飛ばす(破裂の前なら破裂へ、後なら閉じる)。 */
    public static void skip() {
        if (!active()) return;
        float now = t(), to = RevealTimeline.skip(grade, now);
        if (now < RevealTimeline.burstAt(grade)) {
            endAt = RevealTimeline.burstAt(grade) + RevealTimeline.SKIPPED_HOLD + RevealTimeline.FADE;
            soundStep = steps.size() - 1;   // 飛ばした段の音は鳴らさない
            soundCrack = RevealTimeline.CRACKS;
        }
        offset += to - now;
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ---- 入力(演出の間は飛ばすだけに使う)

    @SubscribeEvent
    public static void onScreenClick(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!active()) return;
        skip();
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onScreenKey(ScreenEvent.KeyPressed.Pre event) {
        if (!active() || event.getKeyCode() != GLFW.GLFW_KEY_ESCAPE) return;
        skip();
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onWorldClick(InputEvent.MouseButton.Pre event) {
        if (!active() || Minecraft.getInstance().screen != null || event.getAction() != GLFW.GLFW_PRESS) return;
        skip();
        event.setCanceled(true);
    }

    /** 演出の間は HUD を隠す(画面の無い時。手本の動画と同じく演出だけを見せる)。 */
    @SubscribeEvent
    public static void onLayer(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        if (active() && Minecraft.getInstance().screen == null) event.setCanceled(true);
    }

    /** 演出の間は吹き出しを出さない(演出の上に重なるため)。 */
    @SubscribeEvent
    public static void onTooltip(net.neoforged.neoforge.client.event.RenderTooltipEvent.Pre event) {
        if (active()) event.setCanceled(true);
    }

    // ---- 音と周りの粒(時刻で鳴らす)

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (grade > 0 && active()) {
            float t = t();
            int k = RevealTimeline.step(grade, steps.size(), t);
            if (k > soundStep) {
                soundStep = k;
                play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F + 0.25F * k, 1F);
                play(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7F + 0.2F * (steps.get(k).ordinal() - GearRarity.RARE.ordinal()), 0.7F);
            }
            int c = RevealTimeline.cracks(grade, t);
            if (c > soundCrack && t < RevealTimeline.burstAt(grade)) {
                soundCrack = c;
                play(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.9F + 0.15F * c, 1F);
            }
            if (!burstDone && t >= RevealTimeline.burstAt(grade)) {
                burstDone = true;
                burst();
            }
        }
        if (particleTicks <= 0) return;
        particleTicks--;
        Player p = Minecraft.getInstance().player;
        if (p == null || grade <= 0) return;
        ParticleOptions kind = grade >= 3 ? ParticleTypes.TOTEM_OF_UNDYING : grade == 2 ? ParticleTypes.WITCH : ParticleTypes.END_ROD;
        var r = p.getRandom();
        for (int i = 0; i < grade * 2; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 0.6 + r.nextDouble() * 0.6;
            p.level().addParticle(kind, p.getX() + Math.cos(a) * d, p.getY() + 0.2 + r.nextDouble() * 1.8, p.getZ() + Math.sin(a) * d,
                    0, 0.05 + r.nextDouble() * 0.08, 0);
        }
    }

    /** 破裂: 欠片を作り、音を鳴らす。 */
    private static void burst() {
        Random rnd = new Random(seed + 7);
        int color = Gear.color(rarity) & 0xFFFFFF;
        int n = 36 + 14 * grade;
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            float sp = 70F + rnd.nextFloat() * (110F + 40F * grade);
            float r0 = rnd.nextFloat() * 22F;
            int size = P * (1 + rnd.nextInt(grade >= 2 ? 3 : 2));
            double pick = rnd.nextDouble();
            int col = pick < 0.5 ? color : pick < 0.75 ? 0xFFFFFF : shade(color, 0.55F);
            SHARDS.add(new Shard((float) Math.cos(a) * r0, (float) Math.sin(a) * r0, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp, size, col, 0.5F + rnd.nextFloat() * 0.7F));
        }
        particleTicks = PARTICLE_TICKS;
        play(SoundEvents.GLASS_BREAK, 0.8F, 1F);
        play(SoundEvents.FIREWORK_ROCKET_BLAST, 1.0F, 0.9F);
        play(SoundEvents.PLAYER_LEVELUP, grade >= 2 ? 0.8F : 1.2F, 0.8F);
        if (grade >= 2) play(SoundEvents.BEACON_ACTIVATE, 1.4F, 0.8F);
        if (grade >= 3) play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 0.8F);
        if (rarity == GearRarity.MYTHIC) play(SoundEvents.TOTEM_USE, 1.1F, 0.8F);
    }

    /** ひびの形(中心の近くから外へ、ぎざぎざに 3 本。2 本目からは枝つき)。 */
    private static void makeCracks(Random rnd) {
        CRACK_LINES.clear();
        double base = rnd.nextDouble() * Math.PI * 2;
        for (int i = 0; i < RevealTimeline.CRACKS; i++) {
            double a = base + i * (Math.PI * 2 / RevealTimeline.CRACKS) + (rnd.nextDouble() - 0.5) * 0.8;
            List<Float> pts = new ArrayList<>();
            float x = (rnd.nextFloat() - 0.5F) * 3F, y = (rnd.nextFloat() - 0.5F) * 3F;
            pts.add(x);
            pts.add(y);
            for (int k = 0; k < 4; k++) {
                a += (rnd.nextDouble() - 0.5) * 1.3;
                float len = 1.8F + rnd.nextFloat() * 1.6F;
                x += (float) Math.cos(a) * len;
                y += (float) Math.sin(a) * len;
                pts.add(Mth.clamp(x, -8F, 8F));
                pts.add(Mth.clamp(y, -8F, 8F));
            }
            float[] arr = new float[pts.size()];
            for (int k = 0; k < arr.length; k++) arr[k] = pts.get(k);
            CRACK_LINES.add(arr);
        }
    }

    // ---- 描く

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        if (Minecraft.getInstance().screen == null) draw(event.getGuiGraphics());
    }

    @SubscribeEvent
    public static void onScreen(ScreenEvent.Render.Post event) {
        draw(event.getGuiGraphics());
    }

    private static void draw(GuiGraphics g) {
        if (!active()) return;
        Minecraft mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        float t = t();
        float burstAt = RevealTimeline.burstAt(grade), since = t - burstAt;
        boolean revealed = since >= 0F;
        float fade = t > endAt - RevealTimeline.FADE ? Mth.clamp((endAt - t) / RevealTimeline.FADE, 0F, 1F) : 1F;
        int k = RevealTimeline.step(grade, steps.size(), t);
        int shown = revealed ? Gear.color(rarity) & 0xFFFFFF : k < 0 ? NEUTRAL : Gear.color(steps.get(k)) & 0xFFFFFF;
        float stepFlash = revealed ? 0F : Math.max(0F, 1F - RevealTimeline.sinceStep(grade, steps.size(), t) / 0.18F);
        if (RevealTimeline.sinceStep(grade, steps.size(), t) < 0F) stepFlash = 0F;
        int cx = w / 2, cy = h / 2 + 8;
        g.pose().pushPose();
        g.pose().translate(0, 0, 1000);   // 吹き出し(z 400)より上
        // 暗い幕
        g.fill(0, 0, w, h, argb(0.78F * Math.min(1F, t / 0.3F) * fade, 0x05040A));

        // 絵の位置・回り・大きさ
        float fly = Mth.clamp(t / RevealTimeline.FLY, 0F, 1F), e = 1F - (1F - fly) * (1F - fly) * (1F - fly);
        float ix = Mth.lerp(e, cx - w * 0.38F, cx), iy = Mth.lerp(e, cy + h * 0.42F, cy);
        float rot = Mth.lerp(e, -220F, -14F), scale = Mth.lerp(e, 1.5F, ICON);
        float charge = Mth.clamp((t - RevealTimeline.FLY) / (burstAt - RevealTimeline.FLY), 0F, 1F);
        if (!revealed && fly >= 1F) {
            rot = -14F + 6F * Mth.sin(t * 3F);
            float shake = (0.4F + 2.6F * charge * charge) * (1F + stepFlash);
            ix += Mth.sin(t * 61F) * shake;
            iy += Mth.cos(t * 53F) * shake;
        }
        if (revealed) {
            rot = Mth.lerp(Mth.clamp(since / 0.2F, 0F, 1F), -14F, 0F);
            float pop = Mth.clamp(since / 0.35F, 0F, 1F);
            scale = ICON * (1F + 0.3F * Mth.sin(pop * Mth.PI) * (1F - pop)) + 0.15F * Mth.sin(t * 3F) * (pop >= 1F ? 1F : 0F);
            ix = cx;
            iy = cy;
        }

        // 後ろのもや(ドット)と光の筋
        if (fly >= 0.6F) {
            float haze = revealed ? 30F + 6F * grade + 3F * Mth.sin(t * 2F) : 12F + 12F * charge + 6F * stepFlash;
            dotHaze(g, ix, iy, haze, shown, (revealed ? 0.5F : 0.3F + 0.2F * charge) * fade, t);
            int rays = RAYS[grade] + (revealed ? 4 : 0);
            float len;
            if (!revealed) len = 24F + (46F + 14F * grade) * charge * (1F + 0.35F * stepFlash);
            else len = since < 0.5F ? Mth.lerp(since / 0.5F, Math.max(w, h) * 0.7F, 70F + 10F * grade) : 70F + 10F * grade + 4F * Mth.sin(t * 2.5F);
            float spin = t * (revealed ? 14F : 30F + 25F * charge);
            dotRays(g, ix, iy, rays, len, spin, shown, (revealed ? 0.6F : 0.55F + 0.35F * charge) * fade, t);
        }

        // 装備の絵(破裂の前は影 → ひびと共に明るくなる)
        g.pose().pushPose();
        g.pose().translate(ix, iy, 100);
        g.pose().mulPose(Axis.ZP.rotationDegrees(rot));
        g.pose().scale(scale, scale, 1F);
        if (!revealed) {
            int cracks = RevealTimeline.cracks(grade, t);
            float lit = 0.3F + 0.12F * charge + 0.12F * cracks;
            g.flush();
            RenderSystem.setShaderColor(lit, lit, lit * 1.1F, fade);
            g.renderItem(stack, -8, -8);
            g.flush();
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            // ひび(白、周りに段の色のにじみ)
            g.pose().translate(0, 0, 250);
            for (int i = 0; i < cracks && i < CRACK_LINES.size(); i++) {
                boolean fresh = i == cracks - 1;
                drawCrack(g, CRACK_LINES.get(i), 1.3F, argb(0.6F * fade, shown));
                drawCrack(g, CRACK_LINES.get(i), 0.6F, argb((fresh ? 1F : 0.9F) * fade, 0xFFFFFF));
            }
        } else {
            g.flush();
            RenderSystem.setShaderColor(1F, 1F, 1F, fade);
            g.renderItem(stack, -8, -8);
            g.flush();
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        }
        g.pose().popPose();

        // 段が上がった瞬間の白い輪
        if (stepFlash > 0F) dotRing(g, ix, iy, 18F + 26F * (1F - stepFlash), argb(0.8F * stepFlash, 0xFFFFFF));

        if (revealed) {
            // 欠片と広がる輪
            for (Shard s : SHARDS) {
                if (since > s.life()) continue;
                float a = 1F - since / s.life();
                float x = ix + s.x() + s.vx() * since, y = iy + s.y() + s.vy() * since + 60F * since * since;
                int px = snap(x), py = snap(y);
                g.fill(px, py, px + s.size(), py + s.size(), argb(a * fade, s.color()));
            }
            if (since < 0.45F) {
                float q = since / 0.45F;
                dotRing(g, ix, iy, 12F + 120F * q, argb(0.85F * (1F - q), shown));
                dotRing(g, ix, iy, 8F + 80F * q, argb(0.6F * (1F - q), 0xFFFFFF));
            }
            // 瞬く星(ドットの十字)
            for (int i = 0; i < 10 + 4 * grade; i++) {
                float ph = hash(i, 3) * 6.28F, tw = Mth.sin(t * (2F + hash(i, 5) * 3F) + ph);
                if (tw < 0.55F) continue;
                double a = hash(i, 7) * Math.PI * 2;
                float d = 34F + hash(i, 9) * 50F;
                int sx = snap(ix + (float) Math.cos(a) * d), sy = snap(iy + (float) Math.sin(a) * d * 0.8F);
                int col = argb((tw - 0.55F) / 0.45F * fade, i % 3 == 0 ? 0xFFFFFF : shown);
                g.fill(sx, sy - P, sx + P, sy + 2 * P, col);
                g.fill(sx - P, sy, sx + 2 * P, sy + P, col);
            }
            // 全体の白い光
            float flash = Math.max(0F, 1F - since / 0.25F);
            if (flash > 0F) g.fill(0, 0, w, h, argb(0.9F * flash, 0xFFFFFF));
            // 名前(上。レア度の色)
            float textIn = Mth.clamp((since - 0.15F) / 0.25F, 0F, 1F) * fade;
            if (textIn > 0.05F) {
                Font font = mc.font;
                Component name = stack.getHoverName();
                int nw = font.width(name);
                float ns = nw * 2 <= w - 16 ? 2F : 1F;
                g.pose().pushPose();
                g.pose().translate(cx, iy - ICON * 8F - 14F - 9F * ns, 0);
                g.pose().scale(ns, ns, 1F);
                g.drawString(font, name, -nw / 2, 0, argb(textIn, Gear.color(rarity) & 0xFFFFFF), true);
                g.pose().popPose();
            }
        }
        // 飛ばせることの知らせ(下)
        if (t > 0.4F) {
            Component hint = Component.translatable(revealed ? "mmmo.reveal.close" : "mmmo.reveal.skip");
            g.drawString(mc.font, hint, cx - mc.font.width(hint) / 2, h - 14, argb(0.55F * fade, 0xC8C8D0), false);
        }
        g.pose().popPose();
    }

    /** ドットの光の筋(楔の形。外ほど広く、薄く、まばら。太い筋と細い筋が交互)。 */
    private static void dotRays(GuiGraphics g, float cx, float cy, int count, float len, float spinDeg, int rgb, float alpha, float t) {
        int core = lighten(rgb);
        for (int i = 0; i < count; i++) {
            boolean major = i % 2 == 0;
            double a = Math.toRadians(spinDeg + i * 360.0 / count);
            double ca = Math.cos(a), sa = Math.sin(a), spread = Math.tan(Math.toRadians(major ? 6.0 : 3.5));
            float rl = len * (major ? 1F : 0.7F);
            for (float r = 10F; r < rl; r += P) {
                float q = r / rl;
                float arc = Math.max(P, (float) (r * spread));
                for (float s = -arc; s <= arc; s += P) {
                    float edge = Math.abs(s) / arc;
                    // まばら: 外ほど、楔の端ほど抜ける(時間で少しちらつく)
                    float keep = 1.05F - q * 0.6F - edge * 0.55F;
                    if (hash((int) (r / P) * 31 + (int) (s / P), i * 7 + (int) (t * 10F)) > keep) continue;
                    float x = cx + (float) (ca * r - sa * s), y = cy + (float) (sa * r + ca * s);
                    int px = snap(x), py = snap(y);
                    g.fill(px, py, px + P, py + P, argb(alpha * (1F - q * 0.65F) * (1F - edge * 0.35F), edge < 0.35F && q < 0.55F ? core : rgb));
                }
            }
        }
    }

    /** ドットのもや(丸く、外ほどまばら)。 */
    private static void dotHaze(GuiGraphics g, float cx, float cy, float radius, int rgb, float alpha, float t) {
        int n = (int) (radius / P) + 1;
        int bx = snap(cx), by = snap(cy);
        for (int gy = -n; gy <= n; gy++) {
            for (int gx = -n; gx <= n; gx++) {
                float d = (float) Math.sqrt(gx * gx + gy * gy) * P / radius;
                if (d > 1F) continue;
                if (hash(gx * 13 + 7, gy * 17 + (int) (t * 4F)) > 1.15F - d) continue;
                g.fill(bx + gx * P, by + gy * P, bx + gx * P + P, by + gy * P + P, argb(alpha * (1F - d * 0.8F), d < 0.35F ? lighten(rgb) : rgb));
            }
        }
    }

    /** ドットの輪。 */
    private static void dotRing(GuiGraphics g, float cx, float cy, float radius, int argb) {
        int n = Math.max(12, (int) (radius * 2 * Math.PI / P));
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            int px = snap(cx + (float) Math.cos(a) * radius), py = snap(cy + (float) Math.sin(a) * radius);
            g.fill(px, py, px + P, py + P, argb);
        }
    }

    /** ひびの折れ線(絵の 16 画素の座標で、太さ w の点を並べる)。 */
    private static void drawCrack(GuiGraphics g, float[] pts, float wd, int argb) {
        for (int i = 0; i + 3 < pts.length; i += 2) {
            float x0 = pts[i], y0 = pts[i + 1], x1 = pts[i + 2], y1 = pts[i + 3];
            int steps = (int) (Math.hypot(x1 - x0, y1 - y0) / 0.4F) + 1;
            for (int s = 0; s <= steps; s++) {
                float x = Mth.lerp(s / (float) steps, x0, x1), y = Mth.lerp(s / (float) steps, y0, y1);
                fillF(g, x - wd / 2, y - wd / 2, x + wd / 2, y + wd / 2, argb);
            }
        }
    }

    /** 小数の座標の四角(拡大した座標系の中で使う)。 */
    private static void fillF(GuiGraphics g, float x0, float y0, float x1, float y1, int argb) {
        var m = g.pose().last().pose();
        var buf = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        buf.addVertex(m, x0, y0, 0).setColor(argb);
        buf.addVertex(m, x0, y1, 0).setColor(argb);
        buf.addVertex(m, x1, y1, 0).setColor(argb);
        buf.addVertex(m, x1, y0, 0).setColor(argb);
    }

    private static int snap(float v) {
        return Mth.floor(v / P) * P;
    }

    private static float hash(int x, int y) {
        long h = (x * 374761393L + y * 668265263L + seed * 144665L) & 0xFFFFFFFFL;
        h = ((h ^ (h >> 13)) * 1274126177L) & 0xFFFFFFFFL;
        return ((h ^ (h >> 16)) & 0xFFFF) / 65535F;
    }

    private static int lighten(int rgb) {
        int r = rgb >> 16 & 255, gg = rgb >> 8 & 255, b = rgb & 255;
        return (r + (255 - r) / 2) << 16 | (gg + (255 - gg) / 2) << 8 | (b + (255 - b) / 2);
    }

    private static int shade(int rgb, float k) {
        return (int) ((rgb >> 16 & 255) * k) << 16 | (int) ((rgb >> 8 & 255) * k) << 8 | (int) ((rgb & 255) * k);
    }

    private static int argb(float a, int rgb) {
        int al = Mth.clamp((int) (a * 255), 0, 255);
        return (al << 24) | (rgb & 0xFFFFFF);
    }
}
