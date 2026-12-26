package com.mmmo.client.fx;

import com.mmmo.combat.hit.Crit;
import com.mmmo.combat.hit.HitFxPayload;
import com.mmmo.core.config.ClientConfig;
import com.mmmo.core.registry.ModParticles;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.fx.SkillFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 組み合わせのエフェクト(依頼者の決定 2026-11-25: 見本帳 第2版の 5 案を組み合わせる。地面の円と陣は出さない。Photon2 は入れない。まず戦士の槍)。
 * 役割の分け方(私の判断):
 * - 武器を振る・突く動き = 刃の軌跡(帯。MixRender)。
 * - スキルの属性の色ごとの上乗せ = 火・闇は育てる炎、雷・聖は走る稲妻、風は三日月の帯、その他(物理・氷)はせり上がる岩と立方体の破片。
 * - 通常攻撃とクリティカルの当たりは案3 だけ(依頼者の決定 2026-11-25。属性の上乗せは消し、色だけで表す)。槍から始めて、武器を持った攻撃すべてへ広げた(HitFxClient)。
 *   クリティカルはサーバーが色を Crit.COLOR にして送るので、そこで見分ける。
 * 時刻・数は依頼者の資料「マインクラフト戦闘スキルエフェクト理論 v2」の 12.1(通常 20・強 60・アクティブ 150・奥義 400 の内)。
 * 絵は tools/gen_mix_fx.py。
 */
public final class MixFx {

    /** 属性の色の順(PixelParticle と同じ)ごとの、稲妻の芯・外側・残像の色(gen_mix_fx.py の 6 段の 5・3・2 番)。 */
    private static final int[] CORE = {0xFAFCFF, 0xFFEAB0, 0xF2FCFF, 0xFFFFE8, 0xF0FFF4, 0xECE2FF, 0xFFFAE8};
    private static final int[] GLOW = {0xA0AABC, 0xEC621E, 0x62BCF0, 0xF4CE3E, 0x68CC82, 0x824CE6, 0xECBE5A};
    private static final int[] DIM = {0x788296, 0xCC3618, 0x3A8CD2, 0xD4A83A, 0x3E9C60, 0x642EAA, 0xCE9838};
    /** 通常攻撃の当たり(段階ごと): 突きの筋の長さと幅、火花・きらめきの数、炎の舌の数、岩の高さ、立方体の数、稲妻の太さと枝。 */
    /** 当たり(案3。見本帳の数): 火花の数・飛ぶ速さ、きらめきの数、弧の半分の幅(1 枚目・クリティカルの 1 枚目・2 枚目)、2 枚目の傾き(ラジアン)、閃光の半分の幅。 */
    public static final int HIT_SPARKS = 7, CRIT_SPARKS = 15, HIT_GLINTS = 3;
    public static final double HIT_SPEED = 0.14, CRIT_SPEED = 0.2;
    public static final float HIT_ARC = 1.1F, CRIT_ARC = 1.5F, CRIT_ARC2 = 1.4F, CRIT_TILT = 1.2F, CRIT_FLASH = 0.85F;
    /** 当たった所を見る人の側へ出す距離(HitFxClient.PX_FRONT と同じ考え)。 */
    public static final double FRONT = 0.45;
    /** 粒の半分の幅(8 ドットの絵を約 0.3 ブロックで出す)。 */
    public static final float SPARK = 0.15F, GLINT = 0.18F, PUFF = 0.4F;
    /** 焼いた煙(mix_smoke)の半分の幅。前の煙玉(mix_puff。PUFF)は絵と粒を残してあるが、出す所は全部この煙に替えた(2026-11-25)。 */
    public static final float SMOKE = 0.6F, SMOKE_MAX = 1.4F;
    /** 貫き突き: 筋の高さ・幅、螺旋の半径、道に沿う上乗せの数。 */
    public static final double PIERCE_UP = 1.1;
    public static final float PIERCE_W = 0.3F, PIERCE_HELIX = 0.5F;
    public static final int PIERCE_STEPS = 6;
    /** 流星槍: 予兆の長さ(tick。資料 12.1 の奥義 10〜20)、筋の長さ、三日月の幅、落ちる稲妻の高さ。 */
    /** 薙ぎ払い: 弧の中心の高さ・半径・帯の幅、打ち下ろしの当たる所(前へ)、周りへ広がる上乗せの数と置く半径(範囲の半径に掛ける)。 */
    public static final double SWEEP_UP = 1.1, SWEEP_REACH = 2.2, SWEEP_SPREAD = 0.7;
    public static final float SWEEP_R = 2.4F, SWEEP_W = 0.5F;
    /** 縦の弧の面を前からそらす向き(前・横の割合)。前へまっすぐの面だと、使う人の真後ろと本人の視点から線にしか見えない。 */
    public static final double ARC_FWD = 0.82, ARC_SIDE = 0.57;
    public static final int SWEEP_RING = 8;
    /** 棒高跳び: 着地を見張る長さ(効果から。tick)、跳んでいる間の筋の幅、着地の周りの上乗せの数と置く半径(範囲の半径に掛ける)、空からの稲妻の高さ。 */
    public static final int VAULT_WATCH = 30, VAULT_RING = 6;
    public static final float VAULT_TRAIL = 0.14F, VAULT_SKY = 7F;
    public static final double VAULT_SPREAD = 0.7;
    /** 重槍兵・竜槍士: 重突進の筋と螺旋の太さ、鉄の構えの螺旋の半径、不撓の突撃の二重の螺旋の高さ、昇竜の螺旋の高さ、竜跳びの着地を見張る長さ(効果から)と見張り始め、天墜の竜槍の槍が落ちてくる高さ。 */
    public static final float CHARGE_W = 0.42F, CHARGE_HELIX = 0.7F, BRACE_HELIX = 0.8F, RALLY_UP = 3.2F, GALE_UP = 4.2F, FALL_SKY = 14F;
    public static final int LEAP_WATCH = 40, LEAP_FROM = 14;
    /** 裁きの陣が続く長さ(スキルの定義が読めない時。data/mmmo/rpg/skills/ult_field.json の duration と同じ)。 */
    public static final int FIELD_TICKS = 160;
    /** 罠の目印の歯が立っている長さ(サーバーは 40 tick ごとに送り直す。少し長くして途切れさせない)。 */
    public static final int TRAP_MARK = 44;
    public static final int METEOR_ANTIC = 12;
    public static final float METEOR_LEN = 9F, METEOR_ARC = 0.55F, METEOR_SKY = 11F;

    /** 呪文 15 種(依頼者の指示 2026-12-08「発動と着弾を強く」): 発動の閃光の大きさ・火花の数・足元の上乗せの輪の半径と数・揺れ、着弾の閃光(軽い/強い)。 */
    public static final float SPELL_FLASH = 1.1F, SPELL_RING = 1.1F, SPELL_SHAKE = 0.3F, SPELL_HIT_FLASH = 1.0F, SPELL_HIT_FLASH_HEAVY = 1.5F;
    public static final int SPELL_SPARKS = 12, SPELL_RING_N = 4, SPELL_HIT_SPARKS = 10;

    /** 星導の奔流・星降り・秘術の炸裂(2026-12-08): 星の尾の高さ、着いた所の十字の半分の長さ、星が降り終えてから締めまでの tick、終わりに昇る高さ、星図の紋・予兆の魔法陣を出し直す間隔。 */
    public static final float STAR_TAIL = 8F, STAR_CROSS = 0.45F, STAR_RISE = 3.5F;
    public static final int STAR_FINALE = 4, CHART_EVERY = 10, SIGIL_EVERY = 6;
    /** 魔装開放の光の奔流(2026-12-09): 長さの倍率(半径に対して)と段ごとの増え、太さと段ごとの増え。 */
    /** 魔装開放の光線(2026-12-10): 芯の太さ = BEAM_W + 段 × BEAM_W_STEP、芯の残る長さ = BEAM_LIFE + 2 × 段(tick)。 */
    public static final float BEAM_W = 0.16F, BEAM_W_STEP = 0.1F;
    public static final int BEAM_LIFE = 10;

    private enum Add { FLAME, ROCK, BOLT, WIND }

    private MixFx() {}

    private static Add addOf(int pal) {
        return switch (pal) {
            case PixelParticle.FIRE, PixelParticle.DARK -> Add.FLAME;
            case PixelParticle.THUNDER, PixelParticle.HOLY -> Add.BOLT;
            case PixelParticle.WIND -> Add.WIND;
            default -> Add.ROCK;
        };
    }

    private static Optional<PixelParticle> px(Minecraft mc, ParticleOptions type, Vec3 at, Vec3 v) {
        return mc.particleEngine.createParticle(type, at.x, at.y, at.z, v.x, v.y, v.z) instanceof PixelParticle q ? Optional.of(q) : Optional.empty();
    }

    /** 脇役(粒・破片・炎)の数: 設定と、他の人の技は 3 割(Blaze.sideScale)。 */
    private static int side(int n, boolean own, RandomSource rand) {
        float v = n * Blaze.sideScale(own);
        int whole = (int) v;
        return whole + (rand.nextFloat() < v - whole ? 1 : 0);
    }

    /** pos から下へ 4 ブロックまでの地面の上(無ければ pos のまま)。 */
    static Vec3 ground(ClientLevel level, Vec3 pos) {
        BlockPos.MutableBlockPos b = BlockPos.containing(pos.x, pos.y + 0.5, pos.z).mutable();
        for (int i = 0; i < 5; i++, b.move(0, -1, 0)) {
            if (level.getBlockState(b).isFaceSturdy(level, b, Direction.UP)) return new Vec3(pos.x, b.getY() + 1.0, pos.z);
        }
        return pos;
    }

    // ---- 部品

    static void sparks(Minecraft mc, RandomSource rand, Vec3 at, int n, double speed, int pal) {
        for (int i = 0; i < n; i++) {
            double an = rand.nextDouble() * Math.PI * 2;
            Vec3 v = new Vec3(Math.cos(an) * speed, Math.sin(an) * speed * 0.8 + speed * 0.4, (rand.nextDouble() - 0.5) * speed);
            px(mc, ModParticles.MIX_SPARK.get(), at, v).ifPresent(q -> q.palette(pal).size(SPARK, SPARK).life(9).step(3).grav(0.5F).drag(0.95F));
        }
    }

    static void glints(Minecraft mc, RandomSource rand, Vec3 at, int n, double spread, Vec3 vel, int pal) {
        for (int i = 0; i < n; i++) {
            Vec3 p = at.add((rand.nextDouble() - 0.5) * spread, (rand.nextDouble() - 0.5) * spread, (rand.nextDouble() - 0.5) * spread);
            int d = i * 2;
            px(mc, ModParticles.MIX_GLINT.get(), p, vel).ifPresent(q -> q.palette(pal).size(GLINT, GLINT).life(8).step(2).delay(d));
        }
    }

    /** 立方体の破片(px_cube。跳ねて転がる)。 */
    static void chips(Minecraft mc, RandomSource rand, Vec3 at, int n, double speed, Vec3 bias, int pal) {
        for (int i = 0; i < n; i++) {
            Vec3 d = new Vec3(rand.nextGaussian(), Math.abs(rand.nextGaussian()) + 0.7, rand.nextGaussian()).normalize().scale(speed * (0.7 + rand.nextDouble() * 0.6)).add(bias);
            float sz = 0.06F + rand.nextFloat() * 0.06F;
            px(mc, ModParticles.PX_CUBE.get(), at, d).ifPresent(q -> q.palette(pal).size(sz, sz).life(18 + rand.nextInt(12)).grav(1.3F).drag(0.97F).tumble(0.25F + rand.nextFloat() * 0.3F).solid().dim());
        }
    }

    /** 地面から立つ炎。tall = 背の高い炎(幅 2 × 高さ 4 ブロックの絵)、でなければ小さな炎(1 × 1.5)。 */
    static void flame(Minecraft mc, RandomSource rand, Vec3 ground, boolean tall, float scale, int life, int delay, int pal) {
        float h = (tall ? 4F : 1.5F) * scale, half = (tall ? 1F : 0.5F) * scale;
        px(mc, tall ? ModParticles.FIRE_TALL.get() : ModParticles.FIRE_SMALL.get(), ground, Vec3.ZERO).ifPresent(q -> {
            q.palette(pal).reach(0F, 1F, 0F, h).size(half, half).life(life).delay(delay).flip(rand.nextBoolean());
            if (tall) q.loop(3, 9, 2); else q.loop(3, 7, 1);
        });
    }

    /** 当たった所から弾ける炎の舌(画面の面の上で扇に開く)。 */
    static void tongues(Minecraft mc, RandomSource rand, Vec3 at, int n, float scale, int pal) {
        Vector3f left = mc.gameRenderer.getMainCamera().getLeftVector(), up = mc.gameRenderer.getMainCamera().getUpVector();
        for (int i = 0; i < n; i++) {
            double t = n == 1 ? 0 : (i / (double) (n - 1) - 0.5) * (n > 3 ? 3.0 : 1.9), c = Math.cos(t), s = Math.sin(t);
            px(mc, ModParticles.FIRE_BURST.get(), at, Vec3.ZERO).ifPresent(q -> q.palette(pal)
                    .reach((float) (up.x * c + left.x * s), (float) (up.y * c + left.y * s), (float) (up.z * c + left.z * s), 1.2F * scale).size(0.4F * scale, 0.4F * scale).life(9).step(1).flip(rand.nextBoolean()));
        }
    }

    static void bolt(RandomSource rand, Vec3 a, Vec3 b, int n, double jit, float th, int forks, int reps, int delay, int pal) {
        MixRender.bolt(rand, a, b, n, jit, th, forks, reps, delay, CORE[pal], GLOW[pal], DIM[pal]);
    }

    // ---- 通常攻撃とクリティカルの当たり(武器を持った攻撃すべて)

    public static void hit(Minecraft mc, ClientLevel level, HitFxPayload p, Entity attacker) {
        // 案3(依頼者の決定 2026-11-25): 弧 1 枚・火花 7・きらめき 3。クリティカルは弧 2 枚が交差し、小さな閃光と火花 15。属性は色だけで表す
        int pal = PixelParticle.paletteOf(p.color());
        boolean crit = p.color() == Crit.COLOR, own = attacker != null && attacker == mc.player;
        RandomSource rand = level.random;
        Vec3 at = new Vec3(p.x(), p.y(), p.z());
        Vec3 front = mc.gameRenderer.getMainCamera().getPosition().subtract(at);
        Vec3 c = front.lengthSqr() > 1.0E-6 ? at.add(front.normalize().scale(FRONT)) : at;
        Vector3f l = mc.gameRenderer.getMainCamera().getLeftVector(), u = mc.gameRenderer.getMainCamera().getUpVector();
        Vec3 right = new Vec3(-l.x, -l.y, -l.z), up = new Vec3(u.x, u.y, u.z), toCam = front.lengthSqr() > 1.0E-6 ? front.normalize() : Vec3.ZERO;
        px(mc, ModParticles.MIX_ARC.get(), c, Vec3.ZERO).ifPresent(q -> q.palette(pal).size(crit ? CRIT_ARC : HIT_ARC, crit ? CRIT_ARC : HIT_ARC).life(8).step(2));
        if (crit) {
            px(mc, ModParticles.MIX_ARC.get(), c, Vec3.ZERO).ifPresent(q -> q.palette(pal).size(CRIT_ARC2, CRIT_ARC2).life(8).step(2).delay(1).flip(true).spin(0F, CRIT_TILT));
            px(mc, ModParticles.MIX_FLASH.get(), c, Vec3.ZERO).ifPresent(q -> q.palette(pal).size(CRIT_FLASH, CRIT_FLASH).life(6).step(2));
        }
        int n = side(crit ? CRIT_SPARKS : HIT_SPARKS, own, rand);
        double sp = crit ? CRIT_SPEED : HIT_SPEED;
        for (int i = 0; i < n; i++) {                                // 火花: 画面の面の上で四方へ散り、少し上へ跳ねてから落ちる
            double an = rand.nextDouble() * Math.PI * 2;
            Vec3 v = right.scale(Math.cos(an) * sp).add(up.scale(Math.sin(an) * 0.12 + 0.06)).add(toCam.scale((rand.nextDouble() - 0.5) * 0.1));
            px(mc, ModParticles.MIX_SPARK.get(), c, v).ifPresent(q -> q.palette(pal).size(SPARK, SPARK).life(9).step(3).grav(0.3F).drag(0.95F));
        }
        int g = side(HIT_GLINTS, own, rand);
        for (int i = 0; i < g; i++) {                                // きらめき: 当たりのまわりに遅れて灯る
            Vec3 at2 = c.add(right.scale((rand.nextDouble() - 0.5) * 1.1)).add(up.scale((rand.nextDouble() - 0.5) * 0.9));
            int d = 2 + i * 2;
            px(mc, ModParticles.MIX_GLINT.get(), at2, Vec3.ZERO).ifPresent(q -> q.palette(pal).size(GLINT, GLINT).life(8).step(2).delay(d));
        }
    }

    // ---- 色の巡りの当たり(見本帳 第3版の案1。依頼者の決定 2026-11-26: 戦士で実装例)

    /** 色の巡りの大きさ(板の半分の幅、ブロック。見本帳の 1.6・2.6・3.2 ブロックの半分)と寿命(= コマ数。1 コマ 1 tick)。 */
    public static final float CYC_HIT_SIZE = 0.8F, CYC_CRIT_SIZE = 1.3F, CYC_RING_SIZE = 1.6F;
    public static final int CYC_HIT_LIFE = 10, CYC_CRIT_LIFE = 14, CYC_RING_LIFE = 14;

    /** 形は止めたまま色の帯が流れる放射。クリティカルは放射が大きく(9 本)、欠けのある輪を重ねる。粒は飛ばさない。 */
    public static void cycleHit(Minecraft mc, ClientLevel level, HitFxPayload p) {
        int pal = PixelParticle.paletteOf(p.color());
        boolean crit = p.color() == Crit.COLOR;
        Vec3 at = new Vec3(p.x(), p.y(), p.z());
        Vec3 front = mc.gameRenderer.getMainCamera().getPosition().subtract(at);
        Vec3 c = front.lengthSqr() > 1.0E-6 ? at.add(front.normalize().scale(FRONT)) : at;
        if (crit) {
            px(mc, ModParticles.CYC_CRIT.get(), c, Vec3.ZERO).ifPresent(q -> q.palette(pal).size(CYC_CRIT_SIZE, CYC_CRIT_SIZE).life(CYC_CRIT_LIFE).step(1));
            px(mc, ModParticles.CYC_RING.get(), c, Vec3.ZERO).ifPresent(q -> q.palette(pal).size(CYC_RING_SIZE, CYC_RING_SIZE).life(CYC_RING_LIFE).step(1));
        } else {
            px(mc, ModParticles.CYC_HIT.get(), c, Vec3.ZERO).ifPresent(q -> q.palette(pal).size(CYC_HIT_SIZE, CYC_HIT_SIZE).life(CYC_HIT_LIFE).step(1));
        }
    }

    // ---- 貫き突き(アクティブスキル)

    static void pierce(SkillShows.S s, float len) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), a = ground(s.level, s.at(0, 0, 0)), mid = a.add(0, PIERCE_UP, 0);
        Add add = addOf(pal);
        // 溜め: 槍の先にきらめきが集まる(地面の線は出さない)
        if (e > 0) glints(mc, s.rand, mid.add(look.scale(1.4)), side(3, own, s.rand), 0.7, Vec3.ZERO, pal);
        s.later(e, () -> {
            // 突き: 体の高さに長い筋と、そのまわりの螺旋
            MixRender.thrust(mid.add(look.scale(0.4)), mid.add(look.scale(len)), PIERCE_W, pal, 10);
            MixRender.helix(mid.add(look.scale(0.6)), look, lat, new Vec3(0, 1, 0), PIERCE_HELIX, 2.5F, len - 1.4F, 0.5F, pal, 10, 1);
            if (add == Add.BOLT) bolt(s.rand, mid.add(look.scale(0.4)), mid.add(look.scale(len)), 9, 0.5, 0.07F, 3, 3, 0, pal);
        });
        for (int i = 0; i < PIERCE_STEPS; i++) {                     // 道に沿って、属性の上乗せが 1 tick ずつ進む
            int k = i;
            s.later(e + i, () -> {
                Vec3 g = ground(s.level, a.add(look.scale(1.4 + k * (len - 1.8) / PIERCE_STEPS)).add(lat.scale((s.rand.nextDouble() - 0.5) * 0.4)).add(0, 0.5, 0));
                switch (add) {
                    case FLAME -> flame(mc, s.rand, g, false, 0.8F, 16, 0, pal);
                    case ROCK -> { MixRender.spike(s.rand, g, 0.9F + k * 0.2F, 0.4F + k * 0.03F, look.scale(0.45).add(0, 0.9, 0), pal, 16, 0, k > 3); chips(mc, s.rand, g.add(0, 0.2, 0), side(2, own, s.rand), 0.16, look.scale(0.08), pal); }
                    case BOLT -> { if ((k & 1) == 0) bolt(s.rand, mid.add(look.scale(1.4 + k)), g, 3, 0.3, 0.045F, 0, 1, 0, pal); }
                    case WIND -> MixRender.arc(mid.add(look.scale(1.4 + k)), lat, new Vec3(0, 1, 0), 0.55F, 0F, (float) (Math.PI * 1.6), 0.25F, pal, 5, 0);
                }
            });
        }
        s.later(e + 3, () -> {                                        // 先: 火花と煙玉
            Vec3 tip = mid.add(look.scale(len - 0.3));
            sparks(mc, s.rand, tip, side(10, own, s.rand), 0.2, pal);
            puff(mc, tip, 1F, pal);
        });
        s.shake(e + 2, 0.8F, 6);
    }

    // ---- 薙ぎ払い(アクティブスキル。動きは打ち下ろしから跳ね上げの 2 連。当たりは周り 360°)

    static void sweep(SkillShows.S s) {
        Minecraft mc = s.mc;
        int h0 = s.h(0), h1 = s.h(1), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(3F, s.p.radius()), pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), feet = ground(s.level, s.at(0, 0.5, 0)), C = feet.add(0, SWEEP_UP, 0);
        Add add = addOf(pal);
        Vec3 u0 = look.scale(ARC_FWD).add(lat.scale(ARC_SIDE)), u1 = look.scale(ARC_FWD).add(lat.scale(-ARC_SIDE));   // 打ち下ろしは左前へ、跳ね上げは右前から(交差する)
        // 構え: 頭上に振りかぶった槍の先にきらめき
        if (h0 > 1) glints(mc, s.rand, C.add(0, 1.7, 0).add(look.scale(0.3)), side(3, own, s.rand), 0.6, Vec3.ZERO, pal);
        // 打ち下ろし: 頭上から前の地面へ、縦の三日月
        s.later(h0 - 1, () -> MixRender.arc(C, u0, up, SWEEP_R, 0.6F * pi, -0.15F * pi, SWEEP_W, pal, 8, 0));
        s.later(h0, () -> {
            Vec3 g = ground(s.level, feet.add(u0.scale(SWEEP_REACH)).add(0, 0.5, 0));   // 弧の先が地面を叩く所
            sparks(mc, s.rand, g.add(0, 0.2, 0), side(8, own, s.rand), 0.2, pal);
            puff(mc, g.add(0, 0.35, 0), 1F, pal);
            for (int i = -1; i <= 1; i++) {                           // 叩いた所から前へ扇に 3 つ
                int k = Math.abs(i);
                Vec3 at = ground(s.level, g.add(lat.scale(i * 0.7)).add(look.scale(0.5 - k * 0.3)).add(0, 0.5, 0));
                Vec3 out = look.scale(0.5).add(lat.scale(i * 0.4));
                switch (add) {
                    case FLAME -> flame(mc, s.rand, at, false, 0.9F - k * 0.15F, 14, k, pal);
                    case ROCK -> MixRender.spike(s.rand, at, 1.5F - k * 0.5F, 0.45F, out.add(0, 0.9, 0), pal, 14, k, k == 0);
                    case BOLT -> bolt(s.rand, g.add(0, 0.05, 0), at.add(out.scale(2.4)).add(0, 0.05, 0), 4, 0.3, 0.05F, 0, 2, k, pal);
                    case WIND -> MixRender.arc(g.add(0, 0.5 + k * 0.3, 0), lat, look, 0.7F + k * 0.3F, 0.1F * pi, 0.9F * pi, 0.25F, pal, 6, k);
                }
            }
            if (add == Add.ROCK) chips(mc, s.rand, g.add(0, 0.2, 0), side(6, own, s.rand), 0.18, look.scale(0.06), pal);
        });
        s.shake(h0, 0.9F, 6);
        // 跳ね上げ: 前の地面から頭上へ、ひと回り大きい縦の三日月
        s.later(h1 - 1, () -> MixRender.arc(C, u1, up, SWEEP_R * 1.1F, -0.15F * pi, 0.65F * pi, SWEEP_W * 1.2F, pal, 9, 0));
        s.later(h1, () -> {
            sparks(mc, s.rand, C.add(u1.scale(1.6)).add(0, 0.6, 0), side(8, own, s.rand), 0.24, pal);
            // 周りへ広がる(地面の輪は出さない): 前から左右へ回り込む順に、属性の上乗せが立つ
            for (int i = 0; i < SWEEP_RING; i++) {
                int dl = (i + 1) / 2;
                double an = dl * (Math.PI * 2 / SWEEP_RING) * ((i & 1) == 0 ? 1 : -1);
                Vec3 out = look.scale(Math.cos(an)).add(lat.scale(Math.sin(an)));
                Vec3 g = ground(s.level, feet.add(out.scale(r * SWEEP_SPREAD)).add(0, 0.5, 0));
                boolean even = (i & 1) == 0;
                switch (add) {
                    case FLAME -> flame(mc, s.rand, g, false, 0.85F, 16, dl, pal);
                    case ROCK -> {
                        MixRender.spike(s.rand, g, 1.1F + s.rand.nextFloat() * 0.5F, 0.45F, out.scale(0.5).add(0, 0.9, 0), pal, 16, dl, even);
                        s.later(dl, () -> chips(mc, s.rand, g.add(0, 0.2, 0), side(2, own, s.rand), 0.14, out.scale(0.06), pal));
                    }
                    case BOLT -> bolt(s.rand, feet.add(out.scale(0.8)).add(0, 0.05, 0), g.add(0, 0.05, 0), 5, 0.35, 0.05F, even ? 1 : 0, 2, dl, pal);
                    case WIND -> { if (i < 3) MixRender.arc(C.add(0, (i - 1) * 0.5, 0), look, lat, r * (0.45F + i * 0.12F), -0.9F * pi, 0.9F * pi, 0.3F, pal, 8, i); }
                }
            }
        });
    }

    // ---- 棒高跳び(固有スキル): 槍を突いて跳び、着いた所の周りを打つ

    static void vault(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look();
        s.later(e, () -> {                                            // 踏み切り: 槍を突いた地面から火花と破片、煙玉
            Vec3 g = ground(s.level, s.at(0.6, 0.5, 0));
            sparks(mc, s.rand, g.add(0, 0.15, 0), side(6, own, s.rand), 0.18, pal);
            chips(mc, s.rand, g.add(0, 0.1, 0), side(4, own, s.rand), 0.14, look.scale(-0.05), pal);
            puff(mc, g.add(0, 0.3, 0), 1F, pal);
        });
        // 跳んでいる間: 体の通った所に細い筋ときらめき(2 tick ごと)。地面に着いたら着地の演出
        Vec3[] prev = {null};
        boolean[] done = {false};
        for (int t = 2; t <= VAULT_WATCH; t += 2) {
            int tt = t;
            s.later(e + t, () -> {
                if (done[0]) return;
                if (tt >= 8 && SkillShowRecipes.landed(s)) {
                    done[0] = true;
                    vaultLand(s, pal, own);
                    return;
                }
                Vec3 b = s.body(1.0);
                if (prev[0] != null && prev[0].distanceToSqr(b) > 0.09) {
                    MixRender.thrust(prev[0], b, VAULT_TRAIL, pal, 6);
                    glints(mc, s.rand, b, 1, 0.4, new Vec3(0, -0.03, 0), pal);
                }
                prev[0] = b;
            });
        }
    }

    private static void vaultLand(SkillShows.S s, int pal, boolean own) {
        Minecraft mc = s.mc;
        float r = Math.max(2.5F, s.p.radius()), pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), g = ground(s.level, s.body(0.5)), C = g.add(0, 1.0, 0);
        Add add = addOf(pal);
        // 槍の打ち下ろし: 後ろの上から地面へ太い筋と、縦の三日月
        MixRender.thrust(g.add(look.scale(-0.9)).add(0, 3.0, 0), g.add(look.scale(0.5)).add(0, 0.1, 0), 0.18F, pal, 9);
        MixRender.arc(C, look.scale(ARC_FWD).add(lat.scale(s.rand.nextBoolean() ? ARC_SIDE : -ARC_SIDE)), up, 1.5F, 0.75F * pi, -0.1F * pi, 0.45F, pal, 9, 0);
        sparks(mc, s.rand, g.add(0, 0.3, 0), side(12, own, s.rand), 0.26, pal);
        puff(mc, g.add(0, 0.4, 0), 1.3F, pal);
        // 周り(地面の輪は出さない): 属性の上乗せが着いた所を囲んで立つ
        if (add == Add.BOLT) bolt(s.rand, g.add((s.rand.nextDouble() - 0.5) * 2, VAULT_SKY, (s.rand.nextDouble() - 0.5) * 2), g, 8, 0.7, 0.08F, 2, 3, 0, pal);
        if (add == Add.ROCK) chips(mc, s.rand, g.add(0, 0.3, 0), side(10, own, s.rand), 0.28, Vec3.ZERO, pal);
        double a0 = s.rand.nextDouble() * Math.PI * 2;
        for (int i = 0; i < VAULT_RING; i++) {
            double an = a0 + i * Math.PI * 2 / VAULT_RING;
            Vec3 out = look.scale(Math.cos(an)).add(lat.scale(Math.sin(an)));
            Vec3 at = ground(s.level, g.add(out.scale(r * VAULT_SPREAD)).add(0, 0.5, 0));
            int dl = i % 3;
            switch (add) {
                case FLAME -> flame(mc, s.rand, at, false, 0.9F, 16, dl, pal);
                case ROCK -> MixRender.spike(s.rand, at, 1.2F + s.rand.nextFloat() * 0.6F, 0.5F, out.scale(0.5).add(0, 0.9, 0), pal, 16, dl, true);
                case BOLT -> bolt(s.rand, g.add(0, 0.05, 0), at.add(0, 0.05, 0), 5, 0.35, 0.05F, i % 2, 2, 1 + dl, pal);
                case WIND -> { if (i < 3) MixRender.arc(C.add(0, (i - 1) * 0.4, 0), look, lat, r * (0.4F + i * 0.15F), -0.9F * pi, 0.9F * pi, 0.3F, pal, 8, i); }
            }
        }
        s.shake(0, 1.2F, 8);
    }

    // ---- 重槍兵・竜槍士で共通の部品

    /** 輪の上に属性の上乗せを n 個立てる(地面の輪の代わり)。big = 大きさの倍率、delay = 出るまでの tick(今から)。 */
    private static void ringAdd(SkillShows.S s, Vec3 g, double radius, int n, float big, int delay, Add add, int pal) {
        ringAt(s.mc, s.level, s.rand, g, radius, n, big, delay, add, pal);
    }

    /** 氷の魔法の輪: ringAdd の岩の代わりに氷の結晶(2026-12-23)。 */
    private static void iceRing(SkillShows.S s, Vec3 g, double radius, int n, float big, int delay) {
        double a0 = s.rand.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            double an = a0 + i * Math.PI * 2 / n;
            Vec3 out = new Vec3(Math.cos(an), 0, Math.sin(an));
            MixRender.crystal(s.rand, ground(s.level, g.add(out.scale(radius)).add(0, 0.5, 0)), (1.2F + s.rand.nextFloat() * 0.6F) * big, 0.5F * (0.7F + big * 0.3F), out.scale(0.5).add(0, 0.9, 0), 16 + Math.round(big * 4), delay + i % 3);
        }
    }

    private static void ringAt(Minecraft mc, ClientLevel level, RandomSource rand, Vec3 g, double radius, int n, float big, int delay, Add add, int pal) {
        float pi = (float) Math.PI;
        double a0 = rand.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            double an = a0 + i * Math.PI * 2 / n;
            Vec3 out = new Vec3(Math.cos(an), 0, Math.sin(an));
            Vec3 at = ground(level, g.add(out.scale(radius)).add(0, 0.5, 0));
            int dl = delay + i % 3;
            switch (add) {
                case FLAME -> { if (big >= 1.6F) flame(mc, rand, at, true, big * 0.4F, 30, dl, pal); else flame(mc, rand, at, false, 0.9F * big, 16, dl, pal); }
                case ROCK -> MixRender.spike(rand, at, (1.2F + rand.nextFloat() * 0.6F) * big, 0.5F * (0.7F + big * 0.3F), out.scale(0.5).add(0, 0.9, 0), pal, 16 + Math.round(big * 4), dl, true);
                case BOLT -> bolt(rand, g.add(0, 0.05, 0), at.add(0, 0.05, 0), 5, 0.35, 0.05F * (0.7F + big * 0.3F), i % 2, 2, 1 + dl, pal);
                case WIND -> { if (i < 3) MixRender.arc(g.add(0, 0.6 + i * 0.4, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), (float) radius * (0.6F + i * 0.2F), -0.9F * pi, 0.9F * pi, 0.3F, pal, 8, dl); }
            }
        }
    }

    /** 道に沿って属性の上乗せが 1 tick ずつ進む(貫き突きと同じ並べ方)。t0 = 始まる時刻(演出の始まりから)。 */
    private static void pathAdd(SkillShows.S s, int t0, Vec3 a, Vec3 mid, Vec3 look, Vec3 lat, float len, int steps, float big, Add add, int pal, boolean own) {
        Minecraft mc = s.mc;
        for (int i = 0; i < steps; i++) {
            int k = i;
            s.later(t0 + i, () -> {
                Vec3 g = ground(s.level, a.add(look.scale(1.4 + k * (len - 1.8) / steps)).add(lat.scale((s.rand.nextDouble() - 0.5) * 0.4)).add(0, 0.5, 0));
                switch (add) {
                    case FLAME -> flame(mc, s.rand, g, false, 0.8F * big, 16, 0, pal);
                    case ROCK -> { MixRender.spike(s.rand, g, (0.9F + k * 0.2F) * big, 0.4F + k * 0.03F, look.scale(0.45).add(0, 0.9, 0), pal, 16, 0, k > steps / 2); chips(mc, s.rand, g.add(0, 0.2, 0), side(2, own, s.rand), 0.16, look.scale(0.08), pal); }
                    case BOLT -> { if ((k & 1) == 0) bolt(s.rand, mid.add(look.scale(1.4 + k * (len - 1.8) / steps)), g, 3, 0.3, 0.045F * big, 0, 1, 0, pal); }
                    case WIND -> MixRender.arc(mid.add(look.scale(1.4 + k)), lat, new Vec3(0, 1, 0), 0.55F * big, 0F, (float) (Math.PI * 1.6), 0.25F, pal, 5, 0);
                }
            });
        }
    }

    /** 煙。大きい煙は 1 枚を引き伸ばさず(ドットが粗くなる)、SMOKE_MAX までの煙を何個か散らして重ねる。 */
    private static void puff(Minecraft mc, Vec3 at, float big, int pal) {
        if (big <= SMOKE_MAX || mc.level == null) {
            px(mc, ModParticles.MIX_SMOKE.get(), at.add(0, SMOKE * big * 0.5, 0), new Vec3(0, 0.01, 0)).ifPresent(q -> q.palette(pal).size(SMOKE * big, SMOKE * big).life(16).step(2));
            return;
        }
        RandomSource rand = mc.level.random;
        int n = Math.round(big * big / (SMOKE_MAX * SMOKE_MAX) * 1.6F) + 1;
        double spread = (big - SMOKE_MAX * 0.5) * SMOKE;
        for (int i = 0; i < n; i++) {
            float one = SMOKE_MAX * (0.75F + rand.nextFloat() * 0.25F);
            Vec3 p = at.add((rand.nextDouble() - 0.5) * 2 * spread, SMOKE * one * 0.5 + rand.nextDouble() * spread * 0.6, (rand.nextDouble() - 0.5) * 2 * spread);
            int d = i % 3;
            px(mc, ModParticles.MIX_SMOKE.get(), p, new Vec3(0, 0.01, 0)).ifPresent(q -> q.palette(pal).size(SMOKE * one, SMOKE * one).life(16).step(2).delay(d).flip(rand.nextBoolean()));
        }
    }

    /** 前から横へそらした縦の面の三日月(side = +1 で左前、-1 で右前)。 */
    private static void slash(Vec3 c, Vec3 look, Vec3 lat, int side, float r, float a0, float a1, float w, int pal, int life, int delay) {
        MixRender.arc(c, look.scale(ARC_FWD).add(lat.scale(ARC_SIDE * side)), new Vec3(0, 1, 0), r, a0, a1, w, pal, life, delay);
    }

    // ---- 重突進(重槍兵): 貫き突きより重い。太い筋と大きい螺旋、道の上乗せ、先で交差する三日月

    static void charge(SkillShows.S s, float len) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), a = ground(s.level, s.at(0, 0, 0)), mid = a.add(0, PIERCE_UP, 0), tip = mid.add(look.scale(len - 0.3));
        Add add = addOf(pal);
        if (e > 0) glints(mc, s.rand, mid.add(look.scale(1.4)), side(4, own, s.rand), 0.8, Vec3.ZERO, pal);
        s.later(e, () -> {
            chips(mc, s.rand, a.add(0, 0.1, 0), side(5, own, s.rand), 0.16, look.scale(-0.08), pal);   // 蹴り出した足元
            puff(mc, a.add(0, 0.3, 0), 1F, pal);
            MixRender.thrust(mid.add(look.scale(0.4)), mid.add(look.scale(len)), CHARGE_W, pal, 11);
            MixRender.helix(mid.add(look.scale(0.6)), look, lat, new Vec3(0, 1, 0), CHARGE_HELIX, 3F, len - 1.4F, 0.55F, pal, 11, 1);
            if (add == Add.BOLT) bolt(s.rand, mid.add(look.scale(0.4)), mid.add(look.scale(len)), 10, 0.6, 0.085F, 4, 3, 0, pal);
        });
        pathAdd(s, e, a, mid, look, lat, len, 8, 1.2F, add, pal, own);
        s.later(e + 2, () -> {                                        // 先: 押し返しの三日月が交差し、火花と破片
            slash(tip, look, lat, 1, 1.5F, 0.7F * pi, -0.25F * pi, 0.5F, pal, 8, 0);
            slash(tip, look, lat, -1, 1.5F, -0.25F * pi, 0.7F * pi, 0.5F, pal, 8, 1);
            sparks(mc, s.rand, tip, side(14, own, s.rand), 0.26, pal);
            chips(mc, s.rand, tip.add(0, -0.5, 0), side(6, own, s.rand), 0.24, look.scale(0.12), pal);
            puff(mc, tip, 1.4F, pal);
        });
        s.shake(e + 2, 1.2F, 8);
    }

    // ---- 鉄の構え(重槍兵): 構えの間は体を巻く螺旋と足元の上乗せ(守り)、そのまま押し出す突進

    static void brace(SkillShows.S s, float len) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), a = ground(s.level, s.at(0, 0, 0)), mid = a.add(0, PIERCE_UP, 0);
        Add add = addOf(pal);
        MixRender.helix(a.add(0, 0.1, 0), up, lat, look, BRACE_HELIX, 1.5F, 2.2F, 0.35F, pal, Math.max(8, e + 4), 0);
        glints(mc, s.rand, mid.add(look.scale(0.9)), side(4, own, s.rand), 0.7, Vec3.ZERO, pal);
        ringAdd(s, a, 1.1, 4, 0.6F, 0, add, pal);
        s.later(e, () -> {
            MixRender.thrust(mid.add(look.scale(0.4)), mid.add(look.scale(len)), PIERCE_W, pal, 10);
            sparks(mc, s.rand, mid.add(look.scale(0.8)), side(6, own, s.rand), 0.18, pal);
        });
        pathAdd(s, e, a, mid, look, lat, len, 5, 0.9F, add, pal, own);
        s.later(e + 3, () -> {
            Vec3 tip = mid.add(look.scale(len - 0.3));
            sparks(mc, s.rand, tip, side(8, own, s.rand), 0.2, pal);
            puff(mc, tip, 1F, pal);
        });
        s.shake(e, 0.8F, 6);
    }

    // ---- 不撓の突撃(重槍兵の必殺技。自分を強める): 足元の予兆 → 体を上る二重の螺旋と、囲んで立つ上乗せ

    static void rally(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), a = ground(s.level, s.at(0, 0.5, 0));
        Add add = addOf(pal);
        int antic = Math.min(e, METEOR_ANTIC);
        for (int i = 0; i < antic; i += 3) s.later(e - antic + i, () -> { ringAdd(s, a, 1.6, 2, 0.5F, 0, add, pal); glints(mc, s.rand, a.add(0, 1.8, 0), 2, 1.2, new Vec3(0, 0.04, 0), pal); });
        s.later(e, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.18F, 3);
            MixRender.helix(a.add(0, 0.1, 0), up, lat, look, 0.8F, 2F, RALLY_UP, 0.28F, pal, 14, 0);
            MixRender.helix(a.add(0, 0.1, 0), up, lat.scale(-1), look.scale(-1), 0.8F, 2F, RALLY_UP, 0.28F, pal, 14, 2);
            if (add == Add.BOLT) bolt(s.rand, a.add((s.rand.nextDouble() - 0.5) * 2, METEOR_SKY, (s.rand.nextDouble() - 0.5) * 2), a, 10, 0.8, 0.09F, 3, 3, 0, pal);
            ringAdd(s, a, 2.2, 6, 1.3F, 0, add, pal);
            sparks(mc, s.rand, a.add(0, 1.2, 0), side(16, own, s.rand), 0.28, pal);
            if (add == Add.ROCK) chips(mc, s.rand, a.add(0, 0.3, 0), side(10, own, s.rand), 0.28, Vec3.ZERO, pal);
        });
        s.later(e + 10, () -> {
            int n = side(8, own, s.rand);
            for (int i = 0; i < n; i++) glints(mc, s.rand, a.add((s.rand.nextDouble() - 0.5) * 3, 1.6 + s.rand.nextDouble() * 1.6, (s.rand.nextDouble() - 0.5) * 3), 1, 0, new Vec3(0, -0.04, 0), pal);
        });
        s.shake(e, 1.0F, 10);
    }

    // ---- 昇竜(竜槍士。動きは打ち下ろしから跳ね上げ。周りの敵を打ち上げる): 跳ね上げに合わせて、上る螺旋と囲んで突き出す上乗せ

    static void gale(SkillShows.S s) {
        Minecraft mc = s.mc;
        int h0 = s.h(0), h1 = s.h(1), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(3F, s.p.radius()), pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), feet = ground(s.level, s.at(0, 0.5, 0)), C = feet.add(0, SWEEP_UP, 0);
        Add add = Add.BOLT;   // 依頼者の決定 2026-11-25: 昇竜と天墜の竜槍は岩でなく稲妻(色は技の色のまま)
        if (h0 > 1) glints(mc, s.rand, C.add(0, 1.7, 0).add(look.scale(0.3)), side(3, own, s.rand), 0.6, Vec3.ZERO, pal);
        s.later(h0 - 1, () -> slash(C, look, lat, 1, SWEEP_R * 0.9F, 0.6F * pi, -0.15F * pi, SWEEP_W * 0.8F, pal, 7, 0));
        s.later(h0, () -> {
            Vec3 g = ground(s.level, feet.add(look.scale(ARC_FWD * SWEEP_REACH)).add(lat.scale(ARC_SIDE * SWEEP_REACH)).add(0, 0.5, 0));
            sparks(mc, s.rand, g.add(0, 0.2, 0), side(6, own, s.rand), 0.2, pal);
            puff(mc, g.add(0, 0.35, 0), 1F, pal);
        });
        s.shake(h0, 0.8F, 6);
        s.later(h1 - 1, () -> slash(C, look, lat, -1, SWEEP_R * 1.15F, -0.15F * pi, 0.7F * pi, SWEEP_W * 1.2F, pal, 9, 0));
        s.later(h1, () -> {                                           // 打ち上げ: 体を軸に上る螺旋(2 本)と、周りから突き出す上乗せ、上へ流れるきらめき
            MixRender.helix(feet.add(0, 0.1, 0), up, lat, look, 0.9F, 2.5F, GALE_UP, 0.3F, pal, 12, 0);
            MixRender.helix(feet.add(0, 0.1, 0), up, lat.scale(-1), look.scale(-1), 1.3F, 1.5F, GALE_UP * 0.8F, 0.24F, pal, 12, 2);
            ringAdd(s, feet, r * 0.65, 7, 1.5F, 0, add, pal);
            for (int i = 0; i < 3; i++) {                             // 地面から空へ駆け上がる稲妻(打ち上げ)
                // 前の半分にだけ立てる(後ろは使う人の視点のすぐ前を通って画面を覆う)
                double an = (s.rand.nextDouble() - 0.5) * Math.PI * 1.1, d = r * (0.35 + s.rand.nextDouble() * 0.35);
                Vec3 at = ground(s.level, feet.add(look.scale(Math.cos(an) * d)).add(lat.scale(Math.sin(an) * d)).add(0, 0.5, 0));
                bolt(s.rand, at.add((s.rand.nextDouble() - 0.5) * 1.2, GALE_UP + s.rand.nextDouble() * 1.5, (s.rand.nextDouble() - 0.5) * 1.2), at, 7, 0.5, 0.055F, 2, 3, i, pal);
            }
            sparks(mc, s.rand, C.add(0, 0.6, 0), side(10, own, s.rand), 0.26, pal);
            int n = side(8, own, s.rand);
            for (int i = 0; i < n; i++) glints(mc, s.rand, feet.add((s.rand.nextDouble() - 0.5) * r, 0.4 + s.rand.nextDouble() * 1.2, (s.rand.nextDouble() - 0.5) * r), 1, 0, new Vec3(0, 0.09, 0), pal);
        });
    }

    // ---- 竜跳び(竜槍士): 踏み切り → 跳んでいる間と急降下の筋(速いほど太い)→ 着地の太い筋・交差する三日月・二重に囲む上乗せ

    static void leap(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        s.later(e, () -> {
            Vec3 g = ground(s.level, s.at(0, 0.5, 0));
            MixRender.thrust(g.add(0, 0.2, 0), g.add(0, 3.2, 0), 0.14F, pal, 8);
            sparks(mc, s.rand, g.add(0, 0.2, 0), side(8, own, s.rand), 0.2, pal);
            chips(mc, s.rand, g.add(0, 0.1, 0), side(6, own, s.rand), 0.18, Vec3.ZERO, pal);
            puff(mc, g.add(0, 0.3, 0), 1.2F, pal);
        });
        Vec3[] prev = {null};
        boolean[] done = {false};
        for (int t = 2; t <= LEAP_WATCH; t += 2) {
            int tt = t;
            s.later(e + t, () -> {
                if (done[0]) return;
                if (tt >= LEAP_FROM && SkillShowRecipes.landed(s)) {
                    done[0] = true;
                    leapLand(s, pal, own);
                    return;
                }
                Vec3 b = s.body(1.0);
                if (prev[0] != null && prev[0].distanceToSqr(b) > 0.09) {
                    double d = prev[0].distanceTo(b);
                    MixRender.thrust(prev[0], b, (float) Math.min(0.34, 0.1 + d * 0.07), pal, 6);
                    glints(mc, s.rand, b, 1, 0.5, new Vec3(0, -0.03, 0), pal);
                }
                prev[0] = b;
            });
        }
    }

    private static void leapLand(SkillShows.S s, int pal, boolean own) {
        Minecraft mc = s.mc;
        float r = Math.max(3F, s.p.radius()), pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), g = ground(s.level, s.body(0.5)), C = g.add(0, 1.0, 0);
        Add add = addOf(pal);
        MixRender.thrust(g.add(look.scale(-0.6)).add(0, 5.0, 0), g.add(0, 0.1, 0), 0.2F, pal, 10);
        slash(C, look, lat, 1, 1.7F, 0.75F * pi, -0.1F * pi, 0.5F, pal, 9, 0);
        slash(C, look, lat, -1, 1.7F, 0.75F * pi, -0.1F * pi, 0.5F, pal, 9, 1);
        sparks(mc, s.rand, g.add(0, 0.3, 0), side(16, own, s.rand), 0.3, pal);
        puff(mc, g.add(0, 0.4, 0), 1.5F, pal);
        chips(mc, s.rand, g.add(0, 0.3, 0), side(14, own, s.rand), 0.32, Vec3.ZERO, pal);
        if (add == Add.BOLT) bolt(s.rand, g.add((s.rand.nextDouble() - 0.5) * 2, METEOR_SKY, (s.rand.nextDouble() - 0.5) * 2), g, 9, 0.8, 0.09F, 3, 3, 0, pal);
        ringAdd(s, g, r * 0.35, 4, 1.7F, 0, add, pal);
        ringAdd(s, g, r * 0.75, 8, 1.2F, 2, add, pal);
        s.shake(0, 1.6F, 10);
    }

    // ---- 天墜の竜槍(竜槍士の必殺技): 狙いの二突き → 範囲の中の予兆 → 空から落ちる大槍の筋と巻く螺旋 → 三重に囲む上乗せ

    static void fall(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(5F, s.p.radius()), pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0);
        // 依頼者の指示 2026-12-10「攻撃が当たった後に武器振ってる」: 大槍の落ちる演出は跳び立ち(e)でなく叩きつけ(last)に、場所はその時の本人の前に
        int hit = s.last(), land = s.h(1);
        java.util.function.Supplier<Vec3> where = () -> {
            net.minecraft.world.entity.Entity me = s.level.getEntity(s.p.entity());
            Vec3 base = me != null ? me.position() : s.at(s.p.forward(), 0, 0);
            return ground(s.level, base.add(look.scale(1.5)).add(0, 0.5, 0));
        };
        Add add = Add.BOLT;   // 依頼者の決定 2026-11-25: 昇竜と天墜の竜槍は岩でなく稲妻(色は技の色のまま)
        for (int t : new int[]{Math.max(0, e - 15), Math.max(0, e - 11)}) {
            s.later(t, () -> {
                Vec3 b = s.body(1.2).add(look.scale(0.8));
                MixRender.thrust(b, b.add(look.scale(2.4)), 0.22F, pal, 5);
                sparks(mc, s.rand, b.add(look.scale(2.4)), side(4, own, s.rand), 0.14, pal);
            });
        }
        // 着いた所: 小さな火花と土煙
        s.later(land, () -> {
            Vec3 at = where.get();
            sparks(mc, s.rand, at.add(0, 0.8, 0), side(8, own, s.rand), 0.22, pal);
            puff(mc, at.add(0, 0.3, 0), 1.2F, pal);
        });
        int antic = Math.min(hit - land, METEOR_ANTIC);
        for (int i = 0; i < antic; i += 3) {
            int k = i;
            s.later(hit - antic + i, () -> {
                Vec3 center = where.get();
                ringAdd(s, center, r * (0.3 + s.rand.nextDouble() * 0.5), 2, 0.4F + k * 0.03F, 0, add, pal);
                glints(mc, s.rand, center.add((s.rand.nextDouble() - 0.5) * 2, FALL_SKY * (1 - k / (double) antic) + 2, (s.rand.nextDouble() - 0.5) * 2), 2, 0.6, new Vec3(0, -0.2, 0), pal);   // 空から近づく光
            });
        }
        s.later(hit, () -> {
            Vec3 center = where.get(), C = center.add(0, 1.3, 0);
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.22F, 3);
            Vec3 sky = center.add(look.scale(-3)).add(0, FALL_SKY, 0), down = center.subtract(sky).normalize();
            Vec3 e1 = down.cross(up).normalize(), e2 = down.cross(e1).normalize();
            MixRender.thrust(sky, center.add(0, 0.1, 0), 0.34F, pal, 12);
            MixRender.helix(sky, down, e1, e2, 0.8F, 3F, (float) sky.distanceTo(center) - 0.5F, 0.3F, pal, 12, 1);
            slash(C, look, lat, 1, Math.min(2.2F, r * 0.36F), 0.8F * pi, -0.1F * pi, METEOR_ARC, pal, 10, 1);
            slash(C, look, lat, -1, Math.min(2.2F, r * 0.36F), 0.8F * pi, -0.1F * pi, METEOR_ARC, pal, 10, 2);
            sparks(mc, s.rand, C, side(20, own, s.rand), 0.34, pal);
            puff(mc, center.add(0, 0.5, 0), 2F, pal);
            bolt(s.rand, sky, center, 12, 0.8, 0.12F, 4, 3, 0, pal);   // 落ちる槍に沿う太い稲妻
            for (int i = 0; i < 3; i++) bolt(s.rand, center.add((s.rand.nextDouble() - 0.5) * 4, FALL_SKY, (s.rand.nextDouble() - 0.5) * 4), center.add((s.rand.nextDouble() - 0.5) * r, 0, (s.rand.nextDouble() - 0.5) * r), 10, 0.9, 0.09F, 3, 3, i * 3, pal);
            ringAdd(s, center, r * 0.28, 5, 2.0F, 1, add, pal);
            ringAdd(s, center, r * 0.55, 8, 1.6F, 3, add, pal);
            ringAdd(s, center, r * 0.82, 11, 1.2F, 5, add, pal);
        });
        s.later(hit + 12, () -> {
            Vec3 C = where.get().add(0, 1.3, 0);
            int n = side(10, own, s.rand);
            for (int i = 0; i < n; i++) glints(mc, s.rand, C.add((s.rand.nextDouble() - 0.5) * r * 0.9, 1.4 + s.rand.nextDouble() * 1.6, (s.rand.nextDouble() - 0.5) * r * 0.9), 1, 0, new Vec3(0, -0.045, 0), pal);
        });
        s.shake(hit, 2.2F, 14);
    }

    // ---- 戦士の残り: 鬨の声(固有スキル)と狂戦士

    /** 声の波: 胸の高さで前と後ろへ開く横の三日月(地面の輪の代わり。n 枚が外へ順に広がる)。 */
    private static void shout(Vec3 c, Vec3 look, Vec3 lat, int n, float r0, float step, float w, int pal) {
        float pi = (float) Math.PI;
        for (int i = 0; i < n; i++) {
            MixRender.arc(c, look, lat, r0 + i * step, -0.55F * pi, 0.55F * pi, w, pal, 8, i * 2);
            MixRender.arc(c, look.scale(-1), lat, r0 + i * step, -0.35F * pi, 0.35F * pi, w * 0.8F, pal, 8, i * 2 + 1);
        }
    }

    /** 鬨の声: 胸にきらめき → 声の波 3 枚・体を上る螺旋・足元から外へ走る上乗せ・火花。 */
    static void warCry(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), a = ground(s.level, s.at(0, 0.5, 0)), C = a.add(0, 1.4, 0);
        Add add = addOf(pal);
        if (e > 0) glints(mc, s.rand, C, side(4, own, s.rand), 0.8, new Vec3(0, 0.03, 0), pal);
        s.later(e, () -> {
            shout(C, look, lat, 3, 1.2F, 0.9F, 0.32F, pal);
            MixRender.helix(a.add(0, 0.1, 0), up, lat, look, 0.7F, 1.5F, 2.6F, 0.26F, pal, 12, 0);
            ringAdd(s, a, 2.6, 6, 1.0F, 0, add, pal);
            sparks(mc, s.rand, C, side(12, own, s.rand), 0.26, pal);
        });
        s.shake(e, 1.0F, 8);
    }

    /** 血の咆哮(体力を払って強める): 足元に小さな上乗せ → 体から飛び散る破片(払った体力)・声の波 2 枚・体を上る螺旋・囲む上乗せ。 */
    static void bloodRoar(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), a = ground(s.level, s.at(0, 0.5, 0)), C = a.add(0, 1.3, 0);
        Add add = addOf(pal);
        if (e > 2) ringAdd(s, a, 0.9, 3, 0.5F, 0, add, pal);
        s.later(e, () -> {
            chips(mc, s.rand, C, side(8, own, s.rand), 0.22, Vec3.ZERO, pal);
            shout(C, look, lat, 2, 1.1F, 0.8F, 0.3F, pal);
            MixRender.helix(a.add(0, 0.1, 0), up, lat, look, 0.7F, 1.5F, 2.6F, 0.26F, pal, 12, 0);
            ringAdd(s, a, 1.5, 5, 1.1F, 0, add, pal);
            sparks(mc, s.rand, C, side(10, own, s.rand), 0.24, pal);
        });
    }

    /** 捨て身の連撃(前へ 4 連。当たりの間隔はサーバーと同じ): 左右から交互の三日月がだんだん大きく、足元の前に上乗せ。最後は交差する 2 枚と扇の上乗せ。 */
    static void frenzy(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c), n = com.mmmo.skill.JobSkills.FRENZY_HITS;
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        Add add = addOf(pal);
        for (int i = 0; i < n; i++) {
            int k = i, sd = (i & 1) == 0 ? 1 : -1;
            boolean last = i == n - 1;
            s.later(e + i * com.mmmo.skill.JobSkills.FRENZY_STEP, () -> {
                Vec3 feet = ground(s.level, s.body(0.5)), C = feet.add(0, SWEEP_UP, 0).add(look.scale(0.4));
                float R = 1.8F + k * 0.25F;
                if ((k & 1) == 0) slash(C, look, lat, sd, R, 0.6F * pi, -0.15F * pi, 0.4F + k * 0.05F, pal, 6, 0);   // 打ち下ろし
                else slash(C, look, lat, sd, R, -0.15F * pi, 0.6F * pi, 0.4F + k * 0.05F, pal, 6, 0);              // 斬り上げ
                Vec3 g = ground(s.level, feet.add(look.scale(1.6 + k * 0.3)).add(lat.scale(sd * 0.7)).add(0, 0.5, 0));
                sparks(mc, s.rand, g.add(0, 0.8, 0), side(last ? 12 : 5, own, s.rand), last ? 0.26 : 0.18, pal);
                if (last) {
                    slash(C, look, lat, -sd, R, 0.6F * pi, -0.15F * pi, 0.6F, pal, 8, 1);
                    Vec3 front = ground(s.level, feet.add(look.scale(2.2)).add(0, 0.5, 0));
                    for (int j = -1; j <= 1; j++) {
                        Vec3 at = ground(s.level, front.add(lat.scale(j * 0.8)).add(look.scale(0.4 - Math.abs(j) * 0.3)).add(0, 0.5, 0)), out = look.scale(0.5).add(lat.scale(j * 0.4));
                        switch (add) {
                            case FLAME -> flame(mc, s.rand, at, false, 1.1F - Math.abs(j) * 0.2F, 16, Math.abs(j), pal);
                            case ROCK -> MixRender.spike(s.rand, at, 1.6F - Math.abs(j) * 0.5F, 0.45F, out.add(0, 0.9, 0), pal, 14, Math.abs(j), j == 0);
                            case BOLT -> bolt(s.rand, front.add(0, 0.05, 0), at.add(out.scale(2.4)).add(0, 0.05, 0), 4, 0.3, 0.05F, 0, 2, Math.abs(j), pal);
                            case WIND -> MixRender.arc(front.add(0, 0.5 + Math.abs(j) * 0.3, 0), lat, look, 0.7F + Math.abs(j) * 0.3F, 0.1F * pi, 0.9F * pi, 0.25F, pal, 6, Math.abs(j));
                        }
                    }
                    puff(mc, front.add(0, 0.4, 0), 1.2F, pal);
                    s.shake(0, 1.0F, 8);
                } else {
                    switch (add) {
                        case FLAME -> flame(mc, s.rand, g, false, 0.7F, 10, 0, pal);
                        case ROCK -> chips(mc, s.rand, g.add(0, 0.2, 0), side(3, own, s.rand), 0.16, look.scale(0.08), pal);
                        case BOLT -> bolt(s.rand, g.add(0, 1.0, 0), g, 3, 0.25, 0.04F, 0, 1, 0, pal);
                        case WIND -> { }
                    }
                }
            });
        }
    }

    /** 狂乱(狂戦士の必殺技。周りを打ち、倒れなくなる): 足元の予兆 → 体を上る二重の螺旋・交差する三日月・二重に囲む上乗せ・火花 → 落ちるきらめき。 */
    static void rage(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(3F, s.p.radius()), pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), a = ground(s.level, s.at(0, 0.5, 0)), C = a.add(0, 1.2, 0);
        Add add = addOf(pal);
        int antic = Math.min(e, METEOR_ANTIC);
        for (int i = 0; i < antic; i += 3) s.later(e - antic + i, () -> { ringAdd(s, a, 1.4, 2, 0.5F, 0, add, pal); glints(mc, s.rand, C, 2, 1.2, new Vec3(0, 0.04, 0), pal); });
        s.later(e, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.2F, 3);
            MixRender.helix(a.add(0, 0.1, 0), up, lat, look, 0.8F, 2F, RALLY_UP, 0.28F, pal, 14, 0);
            MixRender.helix(a.add(0, 0.1, 0), up, lat.scale(-1), look.scale(-1), 0.8F, 2F, RALLY_UP, 0.28F, pal, 14, 2);
            slash(C, look, lat, 1, Math.min(2.0F, r * 0.5F), 0.75F * pi, -0.1F * pi, 0.5F, pal, 9, 0);
            slash(C, look, lat, -1, Math.min(2.0F, r * 0.5F), 0.75F * pi, -0.1F * pi, 0.5F, pal, 9, 1);
            ringAdd(s, a, r * 0.4, 5, 1.8F, 0, add, pal);
            ringAdd(s, a, r * 0.8, 8, 1.2F, 2, add, pal);
            sparks(mc, s.rand, C, side(18, own, s.rand), 0.3, pal);
        });
        s.later(e + 10, () -> {
            int n = side(8, own, s.rand);
            for (int i = 0; i < n; i++) glints(mc, s.rand, a.add((s.rand.nextDouble() - 0.5) * r, 1.6 + s.rand.nextDouble() * 1.6, (s.rand.nextDouble() - 0.5) * r), 1, 0, new Vec3(0, -0.04, 0), pal);
        });
        s.shake(e, 1.4F, 10);
    }

    // ---- 騎士と上級職(守護騎士・聖騎士・双剣士)

    /** 小さな閃光(案3 の当たりと同じ絵)。 */
    private static void flashAt(Minecraft mc, Vec3 at, float size, int pal) {
        MixRender.star(at, size * 1.25F, pal);   // 2026-12-26: 焼けて散る星へ
    }

    /** 傾けた三日月(side = +1 で左前・-1 で右前の面。tilt = 0 で縦、π/2 で横)。 */
    private static void cut(Vec3 c, Vec3 look, Vec3 lat, int side, float tilt, float r, float a0, float a1, float w, int pal, int life, int delay) {
        Vec3 u = look.scale(ARC_FWD).add(lat.scale(ARC_SIDE * side)), h = lat.scale(ARC_FWD).add(look.scale(-ARC_SIDE * side));
        MixRender.arc(c, u, new Vec3(0, 1, 0).scale(Math.cos(tilt)).add(h.scale(Math.sin(tilt))), r, a0, a1, w, pal, life, delay);
    }

    /** 前へ扇に 3 つの上乗せ(叩いた所・斬り抜けた所)。 */
    private static void fanAdd(SkillShows.S s, Vec3 g, Vec3 look, Vec3 lat, float big, Add add, int pal) {
        Minecraft mc = s.mc;
        float pi = (float) Math.PI;
        for (int j = -1; j <= 1; j++) {
            int k = Math.abs(j);
            Vec3 at = ground(s.level, g.add(lat.scale(j * 0.8)).add(look.scale(0.4 - k * 0.3)).add(0, 0.5, 0)), out = look.scale(0.5).add(lat.scale(j * 0.4));
            switch (add) {
                case FLAME -> flame(mc, s.rand, at, false, (1.1F - k * 0.2F) * big, 16, k, pal);
                case ROCK -> MixRender.spike(s.rand, at, (1.6F - k * 0.5F) * big, 0.45F, out.add(0, 0.9, 0), pal, 14, k, j == 0);
                case BOLT -> bolt(s.rand, g.add(0, 0.05, 0), at.add(out.scale(2.4 * big)).add(0, 0.05, 0), 4, 0.3, 0.05F, 0, 2, k, pal);
                case WIND -> MixRender.arc(g.add(0, 0.5 + k * 0.3, 0), lat, look, (0.7F + k * 0.3F) * big, 0.1F * pi, 0.9F * pi, 0.25F, pal, 6, k);
            }
        }
    }

    /** 囲んで立つ壁: 岩なら真っ直ぐ立つ柱(n 本が順に立つ)、ほかの色は輪の上乗せ。 */
    private static void wallAdd(SkillShows.S s, Vec3 g, double radius, int n, float height, int life, Add add, int pal) {
        if (add != Add.ROCK) { ringAdd(s, g, radius, n, 1.2F, 0, add, pal); return; }
        double a0 = s.rand.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            double an = a0 + i * Math.PI * 2 / n;
            Vec3 at = ground(s.level, g.add(Math.cos(an) * radius, 0.5, Math.sin(an) * radius));
            MixRender.spike(s.rand, at, height * (0.9F + s.rand.nextFloat() * 0.25F), 0.55F, new Vec3(0, 1, 0), pal, life, i / 2, (i & 1) == 0);
        }
    }

    /** 盾打ち: 盾にきらめき → 前で横の三日月と小さな閃光・火花・扇の上乗せ・頭上のきらめき(スタン)。 */
    static void shieldBash(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        Add add = addOf(pal);
        if (e > 2) glints(mc, s.rand, s.at(0.6, 1.1, 0.35), side(3, own, s.rand), 0.5, Vec3.ZERO, pal);
        s.later(e, () -> {
            Vec3 b = s.body(1.1), hit = b.add(look.scale(1.4)), g = ground(s.level, s.body(0.5).add(look.scale(1.5)));
            MixRender.arc(b.add(look.scale(0.3)), look, lat, 1.3F, -0.4F * pi, 0.4F * pi, 0.4F, pal, 7, 0);
            flashAt(mc, hit, 0.8F, pal);
            sparks(mc, s.rand, hit, side(10, own, s.rand), 0.22, pal);
            fanAdd(s, g, look, lat, 0.8F, add, pal);
            glints(mc, s.rand, hit.add(0, 0.9, 0), side(3, own, s.rand), 0.7, new Vec3(0, 0.02, 0), pal);
        });
        s.shake(e, 0.7F, 5);
    }

    /** 挑発: 声の波 3 枚・低い螺旋・足元の上乗せ・火花。 */
    static void taunt(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), a = ground(s.level, s.at(0, 0.5, 0)), C = a.add(0, 1.4, 0);
        Add add = addOf(pal);
        s.later(e, () -> {
            shout(C, look, lat, 3, 1.4F, 1.2F, 0.32F, pal);
            MixRender.helix(a.add(0, 0.1, 0), up, lat, look, 0.7F, 1.2F, 2.0F, 0.24F, pal, 10, 0);
            ringAdd(s, a, 1.8, 4, 0.8F, 0, add, pal);
            sparks(mc, s.rand, C, side(8, own, s.rand), 0.22, pal);
        });
        s.shake(e, 0.6F, 6);
    }

    /** 天翔烈斬(騎士の必殺技): 空から剣へ降りる螺旋と予兆 → 交差する大きな三日月 → 前へ走る上乗せの道・二重に囲む上乗せ → 落ちるきらめき。 */
    static void skyRend(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(4F, s.p.radius()), pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), feet = ground(s.level, s.at(0, 0.5, 0)), mid = feet.add(0, PIERCE_UP, 0);
        Vec3 center = ground(s.level, s.at(2.0, 0.5, 0)), C = feet.add(0, 1.3, 0).add(look.scale(0.6));
        Add add = addOf(pal);
        Vec3 sword = feet.add(0, 2.8, 0);
        if (e > 6) MixRender.helix(sword.add(0, 6, 0), up.scale(-1), lat, look, 0.5F, 3F, 6F, 0.24F, pal, e - 2, 2);
        int antic = Math.min(e, METEOR_ANTIC);
        for (int i = 0; i < antic; i += 3) s.later(e - antic + i, () -> { ringAdd(s, center, r * (0.3 + s.rand.nextDouble() * 0.5), 2, 0.5F, 0, add, pal); glints(mc, s.rand, sword, 2, 0.8, Vec3.ZERO, pal); });
        s.later(e - 2, () -> cut(C, look, lat, 1, 0.25F, 2.6F, 0.7F * pi, -0.2F * pi, 0.6F, pal, 10, 0));
        s.later(e, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.22F, 3);
            cut(C, look, lat, -1, 0.25F, 2.6F, 0.7F * pi, -0.2F * pi, 0.6F, pal, 10, 1);
            if (add == Add.BOLT) for (int i = 0; i < 2; i++) bolt(s.rand, center.add((s.rand.nextDouble() - 0.5) * 3, METEOR_SKY, (s.rand.nextDouble() - 0.5) * 3), center.add((s.rand.nextDouble() - 0.5) * r * 0.6, 0, (s.rand.nextDouble() - 0.5) * r * 0.6), 10, 0.9, 0.09F, 3, 3, i * 2, pal);
            ringAdd(s, center, r * 0.5, 6, 1.5F, 0, add, pal);
            ringAdd(s, center, r * 0.85, 9, 1.1F, 2, add, pal);
            sparks(mc, s.rand, center.add(0, 0.8, 0), side(18, own, s.rand), 0.32, pal);
            puff(mc, center.add(0, 0.5, 0), 1.6F, pal);
        });
        pathAdd(s, e, feet, mid, look, lat, r + 2.5F, 7, 1.4F, add, pal, own);
        s.later(e + 10, () -> {
            int n = side(10, own, s.rand);
            for (int i = 0; i < n; i++) glints(mc, s.rand, center.add((s.rand.nextDouble() - 0.5) * r, 1.6 + s.rand.nextDouble() * 1.8, (s.rand.nextDouble() - 0.5) * r), 1, 0, new Vec3(0, -0.045, 0), pal);
        });
        s.shake(e, 2.2F, 14);
    }

    /** 盾突進: 突進の筋と道の上乗せ → 止まった所で小さな閃光・火花・煙玉。 */
    static void shieldCharge(SkillShows.S s, float len) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), a = ground(s.level, s.at(0, 0, 0)), mid = a.add(0, PIERCE_UP, 0);
        Add add = addOf(pal);
        s.later(e, () -> {
            MixRender.thrust(mid.add(look.scale(0.4)), mid.add(look.scale(len)), PIERCE_W, pal, 9);
            MixRender.arc(mid.add(look.scale(len - 1.2)), look, lat, 1.2F, -0.4F * pi, 0.4F * pi, 0.4F, pal, 8, 2);   // 盾の面
            puff(mc, a.add(0, 0.3, 0), 1F, pal);
        });
        pathAdd(s, e, a, mid, look, lat, len, 5, 0.9F, add, pal, own);
        s.later(e + 3, () -> {
            Vec3 tip = mid.add(look.scale(len));
            flashAt(mc, tip, 0.8F, pal);
            sparks(mc, s.rand, tip, side(10, own, s.rand), 0.22, pal);
            puff(mc, tip.add(0, -0.5, 0), 1.2F, pal);
            s.shake(0, 0.8F, 6);
        });
    }

    /** 受け流し(構え): 前で受ける横の三日月・体を巻く細い螺旋・きらめき。返しの一撃は当たりの演出(案3)が出る。 */
    static void riposte(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), a = ground(s.level, s.at(0, 0.5, 0)), C = a.add(0, 1.2, 0);
        s.later(e, () -> {
            MixRender.arc(C.add(look.scale(0.2)), look, lat.scale(0.6).add(up.scale(0.8)), 1.1F, -0.4F * pi, 0.4F * pi, 0.3F, pal, 8, 0);
            MixRender.helix(a.add(0, 0.1, 0), up, lat, look, 0.7F, 1.5F, 2.0F, 0.2F, pal, 16, 0);
            sparks(mc, s.rand, C.add(look.scale(0.9)), side(5, own, s.rand), 0.16, pal);
            glints(mc, s.rand, C, side(4, own, s.rand), 1.2, new Vec3(0, 0.03, 0), pal);
        });
    }

    /** 城壁の構え(守護騎士): 声の波と、囲んで順に立つ壁。 */
    static void bastionWall(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), a = ground(s.level, s.at(0, 0.5, 0)), C = a.add(0, 1.4, 0);
        Add add = addOf(pal);
        s.later(e, () -> {
            shout(C, look, lat, 3, 1.4F, 1.3F, 0.32F, pal);
            wallAdd(s, a, 2.0, 8, 1.8F, 34, add, pal);
            chips(mc, s.rand, a.add(0, 0.2, 0), side(8, own, s.rand), 0.22, Vec3.ZERO, pal);
            sparks(mc, s.rand, C, side(8, own, s.rand), 0.22, pal);
        });
        s.shake(e, 0.7F, 6);
    }

    /** 地揺らし(守護騎士): 盾で叩いた所に閃光・煙玉・破片 → 二重に広がる上乗せ。 */
    static void quake(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(3F, s.p.radius());
        Add add = addOf(pal);
        if (e > 2) glints(mc, s.rand, s.at(0.5, 1.0, 0.3), side(3, own, s.rand), 0.5, Vec3.ZERO, pal);
        s.later(e, () -> {
            Vec3 g = ground(s.level, s.at(0.8, 0.5, 0));
            flashAt(mc, g.add(0, 0.4, 0), 1.0F, pal);
            puff(mc, g.add(0, 0.4, 0), 1.5F, pal);
            chips(mc, s.rand, g.add(0, 0.2, 0), side(14, own, s.rand), 0.3, Vec3.ZERO, pal);
            sparks(mc, s.rand, g.add(0, 0.3, 0), side(12, own, s.rand), 0.26, pal);
            ringAdd(s, g, r * 0.45, 6, 1.3F, 0, add, pal);
            ringAdd(s, g, r * 0.85, 10, 1.0F, 2, add, pal);
        });
        s.shake(e, 1.3F, 8);
    }

    /** 不落の城塞(守護騎士の必殺技。仲間に守りを重ねる): 足元の予兆 → 二重の螺旋・声の波・囲んで順に立つ高い壁 → 落ちるきらめき。 */
    static void fortress(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), a = ground(s.level, s.at(0, 0.5, 0)), C = a.add(0, 1.4, 0);
        Add add = addOf(pal);
        int antic = Math.min(e, METEOR_ANTIC);
        for (int i = 0; i < antic; i += 3) s.later(e - antic + i, () -> { ringAdd(s, a, 1.6, 2, 0.5F, 0, add, pal); glints(mc, s.rand, C, 2, 1.2, new Vec3(0, 0.04, 0), pal); });
        s.later(e, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.18F, 3);
            MixRender.helix(a.add(0, 0.1, 0), up, lat, look, 0.8F, 2F, RALLY_UP, 0.28F, pal, 14, 0);
            MixRender.helix(a.add(0, 0.1, 0), up, lat.scale(-1), look.scale(-1), 0.8F, 2F, RALLY_UP, 0.28F, pal, 14, 2);
            shout(C, look, lat, 2, 1.6F, 1.4F, 0.32F, pal);
            wallAdd(s, a, 3.0, 12, 2.6F, 44, add, pal);
            chips(mc, s.rand, a.add(0, 0.2, 0), side(12, own, s.rand), 0.28, Vec3.ZERO, pal);
            sparks(mc, s.rand, C, side(14, own, s.rand), 0.28, pal);
        });
        s.later(e + 10, () -> {
            int n = side(8, own, s.rand);
            for (int i = 0; i < n; i++) glints(mc, s.rand, a.add((s.rand.nextDouble() - 0.5) * 5, 1.8 + s.rand.nextDouble() * 1.6, (s.rand.nextDouble() - 0.5) * 5), 1, 0, new Vec3(0, -0.04, 0), pal);
        });
        s.shake(e, 1.0F, 8);
    }

    /** 聖撃・癒しの祈り(聖騎士)で共通の踏み込み突き: 筋と細い螺旋、先に小さな閃光と火花。 */
    private static Vec3 holyThrust(SkillShows.S s, int pal, boolean own) {
        Minecraft mc = s.mc;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), mid = ground(s.level, s.body(0.5)).add(0, PIERCE_UP, 0), tip = mid.add(look.scale(2.6));
        MixRender.thrust(mid.add(look.scale(0.4)), tip.add(look.scale(0.4)), 0.26F, pal, 8);
        MixRender.helix(mid.add(look.scale(0.6)), look, lat, new Vec3(0, 1, 0), 0.4F, 2F, 2.0F, 0.3F, pal, 8, 1);
        flashAt(mc, tip, 0.8F, pal);
        sparks(mc, s.rand, tip, side(10, own, s.rand), 0.22, pal);
        return tip;
    }

    /** 聖撃: 踏み込み突き → 先に空からの稲妻(雷と聖)と囲む上乗せ。 */
    static void smite(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Add add = addOf(pal);
        if (e > 2) glints(mc, s.rand, s.at(0.8, 1.2, 0), side(3, own, s.rand), 0.6, Vec3.ZERO, pal);
        s.later(e, () -> {
            Vec3 tip = holyThrust(s, pal, own), g = ground(s.level, tip);
            if (add == Add.BOLT) bolt(s.rand, g.add((s.rand.nextDouble() - 0.5) * 1.5, VAULT_SKY, (s.rand.nextDouble() - 0.5) * 1.5), g, 8, 0.7, 0.08F, 2, 3, 1, pal);
            ringAdd(s, g, 1.2, 4, 0.9F, 1, add, pal);
        });
        s.shake(e, 0.8F, 6);
    }

    /** 癒しの祈り: 踏み込み突きと三日月 → 自分のまわりを上るきらめきと細い螺旋(祈り)。癒された仲間の光はサーバーの合図(HEAL)のまま。 */
    static void mend(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0);
        s.later(e, () -> {
            holyThrust(s, pal, own);
            Vec3 feet = ground(s.level, s.body(0.5));
            cut(feet.add(0, 1.2, 0).add(look.scale(0.4)), look, lat, 1, 0.9F, 1.8F, -0.4F * pi, 0.4F * pi, 0.4F, pal, 7, 0);
        });
        s.later(e + 2, () -> {
            Vec3 feet = ground(s.level, s.body(0.5));
            MixRender.helix(feet.add(0, 0.1, 0), up, lat, look, 0.6F, 1.5F, 2.4F, 0.2F, pal, 14, 0);
            int n = side(8, own, s.rand);
            for (int i = 0; i < n; i++) glints(mc, s.rand, feet.add((s.rand.nextDouble() - 0.5) * 1.6, 0.3 + s.rand.nextDouble() * 1.2, (s.rand.nextDouble() - 0.5) * 1.6), 1, 0, new Vec3(0, 0.07, 0), pal);
        });
        s.shake(e, 0.5F, 5);
    }

    /** 裁きの陣(聖騎士の必殺技。前に置く場): 置く時に交差する三日月と外へ走る上乗せ → 続く間は、範囲の中に落ちる裁きと、縁まで走る上乗せ(地面の円の代わり)。 */
    static void judgment(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = s.p.radius() > 0 ? s.p.radius() : 4F, pi = (float) Math.PI;   // 裁きの輪(半径 3)も範囲どおりに描く
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), center = ground(s.level, s.at(s.p.forward(), 0.5, 0)), C = center.add(0, 1.3, 0);
        Add add = addOf(pal);
        SkillDef def = com.mmmo.skill.SkillDefs.of(s.p.skill());
        int dur = def != null && def.extra().duration() > 0 ? def.extra().duration() : FIELD_TICKS;
        s.later(e, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.18F, 3);
            cut(C, look, lat, 1, 0.3F, Math.min(2.2F, r * 0.4F), 0.75F * pi, -0.15F * pi, 0.5F, pal, 10, 0);
            cut(C, look, lat, -1, 0.3F, Math.min(2.2F, r * 0.4F), 0.75F * pi, -0.15F * pi, 0.5F, pal, 10, 1);
            if (add == Add.BOLT) bolt(s.rand, center.add(0, METEOR_SKY, 0), center, 10, 0.9, 0.1F, 4, 3, 0, pal);
            ringAdd(s, center, r * 0.95, 10, 1.2F, 0, add, pal);
            sparks(mc, s.rand, C, side(16, own, s.rand), 0.3, pal);
        });
        s.shake(e, 1.2F, 12);
        for (int t = SkillDef.FIELD_INTERVAL; t < dur; t += SkillDef.FIELD_INTERVAL) {
            int k = t / SkillDef.FIELD_INTERVAL;
            s.later(e + t, () -> {
                double an = s.rand.nextDouble() * Math.PI * 2, d = r * Math.sqrt(s.rand.nextDouble()) * 0.85;
                Vec3 g = ground(s.level, center.add(Math.cos(an) * d, 0.5, Math.sin(an) * d));
                switch (add) {                                        // 裁き: 当たりの間隔ごとに範囲の中の 1 か所
                    case BOLT -> bolt(s.rand, g.add((s.rand.nextDouble() - 0.5) * 1.5, VAULT_SKY, (s.rand.nextDouble() - 0.5) * 1.5), g, 7, 0.6, 0.06F, 1, 2, 0, pal);
                    case FLAME -> flame(mc, s.rand, g, true, 0.5F, 14, 0, pal);
                    case ROCK -> MixRender.spike(s.rand, g, 1.8F, 0.5F, new Vec3(0, 1, 0), pal, 12, 0, true);
                    case WIND -> MixRender.arc(g.add(0, 1.0, 0), look, lat, 0.9F, -0.8F * pi, 0.8F * pi, 0.25F, pal, 6, 0);
                }
                sparks(mc, s.rand, g.add(0, 0.3, 0), side(4, own, s.rand), 0.18, pal);
                if ((k & 1) == 0) ringAdd(s, center, r * 0.95, 5, 0.8F, 0, add, pal);   // 縁を示す
            });
        }
    }

    /** 交差斬り(双剣士): 腰のきらめき → 右・左の三日月で X → 交わる所に小さな閃光・火花・扇の上乗せ。 */
    static void dualCross(SkillShows.S s) {
        Minecraft mc = s.mc;
        int h0 = s.h(0), h1 = s.h(1), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        Add add = addOf(pal);
        if (h0 > 3) glints(mc, s.rand, s.at(0.2, 0.9, 0.5), side(3, own, s.rand), 0.5, Vec3.ZERO, pal);
        s.later(h0 - 1, () -> cut(s.body(1.1).add(look.scale(0.5)), look, lat, 1, 0.5F, 1.9F, 0.65F * pi, -0.25F * pi, 0.45F, pal, 7, 0));
        s.later(h1 - 1, () -> cut(s.body(1.1).add(look.scale(0.5)), look, lat, -1, 0.5F, 1.9F, 0.65F * pi, -0.25F * pi, 0.45F, pal, 7, 0));
        s.later(h1, () -> {
            Vec3 x = s.body(1.1).add(look.scale(1.6)), g = ground(s.level, s.body(0.5).add(look.scale(1.8)));
            flashAt(mc, x, 0.9F, pal);
            sparks(mc, s.rand, x, side(14, own, s.rand), 0.26, pal);
            if (add == Add.ROCK) chips(mc, s.rand, x, side(6, own, s.rand), 0.22, look.scale(0.1), pal);
            else fanAdd(s, g, look, lat, 0.8F, add, pal);
        });
        s.shake(h1, 0.8F, 6);
    }

    /** 乱舞(双剣士の 5 連): 左右交互に高さと傾きを変えた三日月 → 締めは大きな横一文字と扇の上乗せ。 */
    static void dualFlurry(SkillShows.S s) {
        Minecraft mc = s.mc;
        int pal = PixelParticle.paletteOf(s.c), n = s.hits();
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        Add add = addOf(pal);
        float[] tilts = {0.5F, 0.5F, 0.9F, 0.9F};
        for (int i = 0; i < n; i++) {
            int k = i, sd = (i & 1) == 0 ? 1 : -1;
            boolean fin = i == n - 1;
            s.later(s.h(i) - 1, () -> {
                Vec3 C = s.body(1.1).add(look.scale(0.5));
                if (fin) MixRender.arc(C, look, lat, 2.4F, -0.6F * pi, 0.6F * pi, 0.55F, pal, 9, 0);
                else if (k < 2) cut(C, look, lat, sd, tilts[k % 4], 1.7F, 0.6F * pi, -0.25F * pi, 0.36F, pal, 5, 0);
                else cut(C, look, lat, sd, tilts[k % 4], 1.8F, -0.25F * pi, 0.6F * pi, 0.36F, pal, 5, 0);
            });
            s.later(s.h(i), () -> {
                Vec3 x = s.body(1.1).add(look.scale(1.5));
                sparks(mc, s.rand, x, side(fin ? 14 : 5, own, s.rand), fin ? 0.28 : 0.18, pal);
                if (fin) {
                    Vec3 g = ground(s.level, s.body(0.5).add(look.scale(1.8)));
                    flashAt(mc, x, 0.9F, pal);
                    if (add == Add.ROCK) chips(mc, s.rand, x, side(8, own, s.rand), 0.24, look.scale(0.12), pal);
                    else fanAdd(s, g, look, lat, 0.9F, add, pal);
                }
            });
        }
        s.shake(s.last(), 0.9F, 6);
    }

    /** 千刃(双剣士の必殺技。16 連のあと X で締める): 両手のきらめき → 細く速い三日月が向きを変えて重なる → 締めは大きな X・閃光・囲む上乗せ。 */
    static void thousand(SkillShows.S s) {
        Minecraft mc = s.mc;
        int pal = PixelParticle.paletteOf(s.c), n = s.hits(), f = s.last();
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        Add add = addOf(pal);
        glints(mc, s.rand, s.at(0.4, 1.2, 0.4), side(3, own, s.rand), 0.5, Vec3.ZERO, pal);
        glints(mc, s.rand, s.at(0.4, 1.2, -0.4), side(3, own, s.rand), 0.5, Vec3.ZERO, pal);
        for (int i = 0; i < n - 1; i++) {
            int k = i, sd = (i & 1) == 0 ? 1 : -1;
            if (!own && (i & 1) == 1) continue;                       // 他の人の分は半分に間引く
            s.later(s.h(i) - 1, () -> {
                Vec3 C = s.body(1.1).add(look.scale(0.5));
                float tilt = (float) (s.rand.nextDouble() * 1.3), R = 1.5F + s.rand.nextFloat() * 0.6F;
                if (s.rand.nextBoolean()) cut(C, look, lat, sd, tilt, R, 0.6F * pi, -0.25F * pi, 0.28F, pal, 4, 0);
                else cut(C, look, lat, sd, tilt, R, -0.25F * pi, 0.6F * pi, 0.28F, pal, 4, 0);
                if (k % 3 == 0) sparks(mc, s.rand, s.body(1.1).add(look.scale(1.5)), side(5, own, s.rand), 0.18, pal);
            });
        }
        s.later(f - 1, () -> {
            Vec3 C = s.body(1.1).add(look.scale(0.6));
            cut(C, look, lat, 1, 0.5F, 2.6F, 0.7F * pi, -0.3F * pi, 0.6F, pal, 10, 0);
            cut(C, look, lat, -1, 0.5F, 2.6F, 0.7F * pi, -0.3F * pi, 0.6F, pal, 10, 0);
        });
        s.later(f, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.2F, 3);
            Vec3 x = s.body(1.0).add(look.scale(1.8)), g = ground(s.level, s.body(0.5).add(look.scale(1.8)));
            flashAt(mc, x, 1.2F, pal);
            sparks(mc, s.rand, x, side(20, own, s.rand), 0.32, pal);
            chips(mc, s.rand, x, side(16, own, s.rand), 0.3, look.scale(0.1), pal);
            puff(mc, g.add(0, 0.4, 0), 1.5F, pal);
            ringAdd(s, g, 1.6, 6, 1.4F, 0, add, pal);
        });
        s.shake(f, 2.0F, 12);
    }

    // ---- 暗殺者と上級職(影刃・毒使い・投刃士)。裂け目刺しは専用の演出(RiftStrike)のまま

    /** サーバーの合図(SkillFx.Kind.MIX)で、当たった相手の所に弾ける: 煙と火花、強い時は小さな閃光と破片。 */
    public static void burstAt(Minecraft mc, Vec3 at, float size, int color, boolean heavy) {
        if (mc.level == null) return;
        int pal = PixelParticle.paletteOf(color);
        RandomSource rand = mc.level.random;
        Vec3 c = at.add(0, 1.0, 0);
        puff(mc, at.add(0, 0.3, 0), size, pal);
        sparks(mc, rand, c, heavy ? 10 : 5, heavy ? 0.24 : 0.16, pal);
        if (heavy) {
            flashAt(mc, c, 0.8F, pal);
            chips(mc, rand, c, 6, 0.2, Vec3.ZERO, pal);
        } else glints(mc, rand, c, 3, 0.9, new Vec3(0, 0.03, 0), pal);
    }

    /** サーバーの合図(SkillFx.Kind.MIX)の振り分け。what = SkillFx.Kind.MIX_*。 */
    public static void signal(Minecraft mc, Vec3 at, float yaw, float size, int what, int color, boolean heavy) {
        if (mc.level == null) return;
        int pal = PixelParticle.paletteOf(color);
        RandomSource rand = mc.level.random;
        Vec3 g = ground(mc.level, at.add(0, 0.5, 0));
        switch (what) {
            case SkillFx.Kind.MIX_TRAP -> {                           // 罠の目印: 内へ傾く小さな歯が 4 本と、きらめき(地面の円の代わり。送り直しのたびに立ち直る)
                for (int i = 0; i < 4; i++) {
                    double an = i * Math.PI / 2 + 0.6;
                    Vec3 out = new Vec3(Math.cos(an), 0, Math.sin(an));
                    MixRender.spike(rand, g.add(out.scale(size * 0.4)), 0.42F, 0.16F, out.scale(-0.5).add(0, 0.9, 0), pal, TRAP_MARK, i, false);
                }
                glints(mc, rand, g.add(0, 0.5, 0), 1, 0.3, Vec3.ZERO, pal);
            }
            case SkillFx.Kind.MIX_SNAP -> {                           // 罠が噛む: 高い歯が内へ閉じ、火花と破片
                for (int i = 0; i < 6; i++) {
                    double an = i * Math.PI / 3;
                    Vec3 out = new Vec3(Math.cos(an), 0, Math.sin(an));
                    MixRender.spike(rand, g.add(out.scale(size * 0.55)), 1.2F, 0.3F, out.scale(-0.7).add(0, 0.8, 0), pal, 30, i % 2, true);
                }
                sparks(mc, rand, g.add(0, 0.6, 0), 10, 0.22, pal);
                chips(mc, rand, g.add(0, 0.3, 0), 6, 0.18, Vec3.ZERO, pal);
            }
            case SkillFx.Kind.MIX_WAVE -> {
                if (heavy) BookShowRecipes.fly(mc.level, mc.player == null ? -1 : mc.player.getId(), at, yaw, color, true);   // 魔刃: 見本帳の飛び刃(2026-12-23)
                else waveArcs(mc, rand, g.add(0, 1.1, 0), Vec3.directionFromRotation(0, yaw), size, pal);   // 飛ぶ斬撃
            }
            case SkillFx.Kind.MIX_SWING -> {                          // 空振り: 振った手の側から斜めの細い弧(当たりの演出より控えめ)
                float pi = (float) Math.PI;
                Vec3 look = Vec3.directionFromRotation(0, yaw), lat = new Vec3(look.z, 0, -look.x);
                int sd = size < 0 ? -1 : 1;
                boolean down = rand.nextBoolean();
                cut(at.add(0, 1.15, 0).add(look.scale(0.5)), look, lat, sd, 0.5F + rand.nextFloat() * 0.5F, heavy ? 1.7F : 1.4F, down ? 0.55F * pi : -0.25F * pi, down ? -0.25F * pi : 0.55F * pi, heavy ? 0.3F : 0.22F, pal, 5, 0);
            }
            case SkillFx.Kind.MIX_THRUST -> {                         // 空振り(槍): 突いた先までの細い筋と、穂先のきらめき
                Vec3 look = Vec3.directionFromRotation(0, yaw), mid = at.add(0, 1.15, 0);
                MixRender.thrust(mid.add(look.scale(0.8)), mid.add(look.scale(heavy ? 3.6 : 3.0)), heavy ? 0.14F : 0.1F, pal, 5);
                glints(mc, rand, mid.add(look.scale(heavy ? 3.4 : 2.8)), 1, 0.15, Vec3.ZERO, pal);
            }
            case SkillFx.Kind.MIX_SPELL -> spellHit(mc, rand, at, g, yaw, size, heavy, pal);   // 呪文の着弾(2026-12-08)
            case SkillFx.Kind.MIX_TORRENT -> {                        // 魔装開放: 見本帳の光線(2026-12-23)。込めた段が上がるほど太く長い
                int stage = Math.max(1, Math.min(3, (int) (size / SkillFx.Kind.TORRENT_STAGE)));
                double len = Math.max(1.5, size % SkillFx.Kind.TORRENT_STAGE);
                Vec3 look = Vec3.directionFromRotation(0, yaw), a = at.add(0, 1.2, 0).add(look.scale(0.8));
                com.mmmo.client.fx.book.BookShows.beam(a, at.add(0, 1.2, 0).add(look.scale(len)), len - 0.8, 0.7F + 0.4F * stage, color, true).crit(stage >= 3);
            }
            case SkillFx.Kind.MIX_LINE -> {                           // 刃の筋: 場所から向きへ size ブロック。heavy = 両端に煙と火花
                Vec3 a = at.add(0, 1.0, 0), b = a.add(Vec3.directionFromRotation(0, yaw).scale(Math.max(0.3F, size)));
                MixRender.thrust(a, b, heavy ? 0.16F : 0.11F, pal, 6);
                glints(mc, rand, b, 2, 0.2, Vec3.ZERO, pal);
                if (heavy) {
                    puff(mc, a.add(0, -0.7, 0), 0.9F, pal);
                    puff(mc, b.add(0, -0.7, 0), 0.9F, pal);
                    sparks(mc, rand, b, 6, 0.18, pal);
                }
            }
            case SkillFx.Kind.MIX_AURA -> {                           // 纏う光: 体を上る螺旋ときらめき。解き放つ時は二重の螺旋・囲む上乗せ・火花
                Vec3 look = Vec3.directionFromRotation(0, yaw), lat = new Vec3(look.z, 0, -look.x), up = new Vec3(0, 1, 0);
                MixRender.helix(g.add(0, 0.1, 0), up, lat, look, heavy ? 0.8F : 0.6F, heavy ? 2F : 1.5F, heavy ? RALLY_UP : 2.2F, heavy ? 0.28F : 0.2F, pal, 14, 0);
                glints(mc, rand, g.add(0, 1.2, 0), 5, 1.2, new Vec3(0, 0.04, 0), pal);
                if (heavy) {
                    MixRender.helix(g.add(0, 0.1, 0), up, lat.scale(-1), look.scale(-1), 0.8F, 2F, RALLY_UP, 0.28F, pal, 14, 2);
                    if (size >= 4) com.mmmo.client.fx.book.BookShows.add(com.mmmo.skill.fx.BookFx.Art.LAP_CUT, new com.mmmo.client.fx.book.BookShows.Contact(g.add(look.scale(size * 0.7)), yaw, size * 0.7, 1, true), color, 0, true).crit(true);   // 魔剣解放: 見本帳の一周斬り(2026-12-23)
                    else ringAt(mc, mc.level, rand, g, size * 0.7, 8, 1.3F, 0, addOf(pal), pal);
                    sparks(mc, rand, g.add(0, 1.2, 0), 16, 0.3, pal);
                } else flashAt(mc, g.add(0, 1.2, 0).add(look.scale(0.5)), 0.6F, pal);
            }
            default -> burstAt(mc, at, size, color, heavy);
        }
    }

    /** 飛ぶ斬撃: 横の三日月が前へ 3 枚、順に大きく。 */
    private static void waveArcs(Minecraft mc, RandomSource rand, Vec3 c, Vec3 look, float size, int pal) {
        float pi = (float) Math.PI;
        Vec3 lat = new Vec3(look.z, 0, -look.x);
        for (int k = 0; k < 3; k++) MixRender.arc(c.add(look.scale(0.3 + k * size * 0.42)), look, lat, 1.5F + k * 0.3F, -0.33F * pi, 0.33F * pi, 0.45F, pal, 6, k * 2);
        sparks(mc, rand, c.add(look.scale(1.2)), 8, 0.22, pal);
    }

    /** 跳んで斬る技で共通: 元の所に煙、跳んだ先までの細い筋。返すのは跳んだ先の体の中心。 */
    static Vec3 blink(SkillShows.S s, Vec3 from, int pal) {
        Vec3 to = s.body(1.0), a = from.add(0, 1.0, 0);
        puff(s.mc, from.add(0, 0.2, 0), 1.1F, pal);
        if (a.distanceToSqr(to) > 0.25) MixRender.thrust(a, to, 0.16F, pal, 7);
        return to;
    }

    /** 影走り: 元の所に煙 → 跳んだ先までの細い筋 → 背後からの三日月と火花。 */
    static void shadowStep(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 from = ground(s.level, s.at(0, 0.5, 0));
        s.later(e + 1, () -> {
            Vec3 to = blink(s, from, pal);
            var who = s.level.getEntity(s.p.entity());
            Vec3 look = who != null ? Vec3.directionFromRotation(0, who.getYRot()) : s.look(), lat = new Vec3(look.z, 0, -look.x);
            cut(to.add(look.scale(0.4)), look, lat, s.rand.nextBoolean() ? 1 : -1, 0.6F, 1.6F, 0.6F * pi, -0.25F * pi, 0.4F, pal, 6, 0);
            sparks(mc, s.rand, to.add(look.scale(1.2)), side(8, own, s.rand), 0.2, pal);
        });
        s.shake(e + 1, 0.5F, 4);
    }

    /** 毒刃(逆手の 2 連): 斬り上げと振り下ろしの三日月、当たりごとに火花と、前に毒の煙としずく。 */
    static void venomEdge(SkillShows.S s) {
        Minecraft mc = s.mc;
        int pal = PixelParticle.paletteOf(s.c), n = s.hits();
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        for (int i = 0; i < n; i++) {
            int k = i;
            s.later(s.h(i) - 1, () -> {
                Vec3 C = s.body(1.1).add(look.scale(0.4));
                if ((k & 1) == 0) cut(C, look, lat, 1, 0.4F, 1.5F, -0.25F * pi, 0.6F * pi, 0.36F, pal, 6, 0);
                else cut(C, look, lat, -1, 0.4F, 1.6F, 0.6F * pi, -0.25F * pi, 0.4F, pal, 6, 0);
            });
            s.later(s.h(i), () -> {
                Vec3 x = s.body(1.1).add(look.scale(1.3));
                sparks(mc, s.rand, x, side(6, own, s.rand), 0.18, pal);
                chips(mc, s.rand, x, side(3, own, s.rand), 0.1, new Vec3(0, -0.05, 0), pal);
                if (k == n - 1) puff(mc, x.add(0, -0.6, 0), 0.9F, pal);
            });
        }
        s.shake(s.last(), 0.5F, 5);
    }

    /** 絶影(暗殺者の必殺技): 刃のきらめき → 一瞬で向きの違う細い三日月が重なり、貫く筋 → 少し遅れて大きな X と囲む上乗せ。 */
    static void flashKill(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(3F, s.p.radius()), pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), feet = ground(s.level, s.at(0, 0.5, 0));
        Vec3 center = ground(s.level, s.at(s.p.forward(), 0.5, 0)), C = center.add(0, 1.1, 0);
        Add add = addOf(pal);
        if (e > 2) glints(mc, s.rand, s.at(0.5, 1.1, -0.3), side(4, own, s.rand), 0.5, Vec3.ZERO, pal);
        s.later(e, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.2F, 3);
            MixRender.thrust(feet.add(0, 1.1, 0).add(look.scale(-0.8)), C.add(look.scale(r)), 0.2F, pal, 8);
            int n = side(6, own, s.rand);
            for (int i = 0; i < n; i++) {
                Vec3 at = C.add((s.rand.nextDouble() - 0.5) * r, (s.rand.nextDouble() - 0.5) * 0.8, (s.rand.nextDouble() - 0.5) * r);
                cut(at, look, lat, (i & 1) == 0 ? 1 : -1, (float) (s.rand.nextDouble() * 1.4), 1.3F + s.rand.nextFloat() * 0.6F, 0.6F * pi, -0.3F * pi, 0.26F, pal, 5, i);
            }
            sparks(mc, s.rand, C, side(14, own, s.rand), 0.3, pal);
        });
        s.later(e + 6, () -> {                                        // 斬り捨て: 遅れて効いてくる
            cut(C, look, lat, 1, 0.5F, Math.min(2.2F, r * 0.6F), 0.7F * pi, -0.3F * pi, 0.5F, pal, 9, 0);
            cut(C, look, lat, -1, 0.5F, Math.min(2.2F, r * 0.6F), 0.7F * pi, -0.3F * pi, 0.5F, pal, 9, 0);
            flashAt(mc, C, 1.0F, pal);
            ringAdd(s, center, r * 0.7, 6, 1.1F, 0, add, pal);
            sparks(mc, s.rand, C, side(12, own, s.rand), 0.28, pal);
        });
        s.shake(e, 1.8F, 12);
    }

    /** 煙玉: 足元から大きな煙が広がり、周りにも遅れて立つ。 */
    static void smokeBomb(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(3F, s.p.radius());
        s.later(e, () -> {
            Vec3 a = ground(s.level, s.body(0.5));
            puff(mc, a.add(0, 0.2, 0), 2.6F, pal);
            sparks(mc, s.rand, a.add(0, 0.4, 0), side(6, own, s.rand), 0.2, pal);
            int n = side(9, own, s.rand);
            for (int i = 0; i < n; i++) {
                double an = s.rand.nextDouble() * Math.PI * 2, d = r * (0.25 + s.rand.nextDouble() * 0.5);
                Vec3 at = ground(s.level, a.add(Math.cos(an) * d, 0.5, Math.sin(an) * d));
                float big = 1.5F + s.rand.nextFloat() * 0.8F;
                s.later(1 + i % 4, () -> puff(mc, at.add(0, 0.2, 0), big, pal));
            }
        });
    }

    /** 処刑: 突きの筋 → 先に小さな閃光・真上からの三日月・火花と、足元の上乗せ。 */
    static void execute(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        Add add = addOf(pal);
        s.later(e, () -> {
            Vec3 mid = s.body(1.1), tip = mid.add(look.scale(2.4));
            MixRender.thrust(mid.add(look.scale(0.4)), tip.add(look.scale(0.6)), 0.24F, pal, 8);
            cut(tip.add(0, 0.3, 0), look, lat, 1, 0.15F, 1.6F, 0.8F * pi, -0.1F * pi, 0.45F, pal, 8, 1);
            flashAt(mc, tip, 0.9F, pal);
            sparks(mc, s.rand, tip, side(12, own, s.rand), 0.24, pal);
            Vec3 g = ground(s.level, tip);
            switch (add) {
                case FLAME -> flame(mc, s.rand, g, false, 1.0F, 14, 1, pal);
                case ROCK -> chips(mc, s.rand, tip, side(6, own, s.rand), 0.22, look.scale(0.1), pal);
                case BOLT -> bolt(s.rand, tip.add(0, 2.5, 0), g, 4, 0.3, 0.05F, 1, 2, 1, pal);
                case WIND -> { }
            }
        });
        s.shake(e, 0.8F, 6);
    }

    /** 影の乱れ斬り(速い突き 3 つと深い突き): 少しずつずれた短い筋 → 最後は長い筋と細い螺旋・小さな閃光・扇の上乗せ。 */
    static void shadeFlurry(SkillShows.S s) {
        Minecraft mc = s.mc;
        int pal = PixelParticle.paletteOf(s.c), n = s.hits();
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        Add add = addOf(pal);
        for (int i = 0; i < n; i++) {
            int k = i;
            boolean fin = i == n - 1;
            s.later(s.h(i), () -> {
                Vec3 mid = s.body(1.0 + (fin ? 0.1 : (k - 1) * 0.25)).add(lat.scale(fin ? 0 : (k - 1) * 0.25));
                if (fin) {
                    Vec3 tip = mid.add(look.scale(3.0));
                    MixRender.thrust(mid.add(look.scale(0.4)), tip, 0.26F, pal, 8);
                    MixRender.helix(mid.add(look.scale(0.6)), look, lat, new Vec3(0, 1, 0), 0.35F, 2F, 2.2F, 0.26F, pal, 8, 1);
                    flashAt(mc, tip.add(look.scale(-0.4)), 0.8F, pal);
                    sparks(mc, s.rand, tip.add(look.scale(-0.4)), side(12, own, s.rand), 0.24, pal);
                    fanAdd(s, ground(s.level, s.body(0.5).add(look.scale(2.2))), look, lat, 0.8F, add, pal);
                } else {
                    MixRender.thrust(mid.add(look.scale(0.4)), mid.add(look.scale(1.9)), 0.14F, pal, 4);
                    sparks(mc, s.rand, mid.add(look.scale(1.8)), side(3, own, s.rand), 0.16, pal);
                }
            });
        }
        s.shake(s.last(), 0.8F, 6);
    }

    /** 影縫い(影から前へ跳び込んで裂く): 元の所に煙 → 突進の筋と、道の途中の細い三日月・道の上乗せ → 先に火花。 */
    static void shadeMark(SkillShows.S s, float len) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), a = ground(s.level, s.at(0, 0, 0)), mid = a.add(0, PIERCE_UP, 0);
        Add add = addOf(pal);
        s.later(e, () -> {
            puff(mc, a.add(0, 0.2, 0), 1.2F, pal);
            MixRender.thrust(mid.add(look.scale(0.4)), mid.add(look.scale(len)), 0.24F, pal, 9);
            cut(mid.add(look.scale(len * 0.35)), look, lat, 1, 0.7F, 1.2F, 0.6F * pi, -0.3F * pi, 0.3F, pal, 6, 1);
            cut(mid.add(look.scale(len * 0.7)), look, lat, -1, 0.7F, 1.2F, 0.6F * pi, -0.3F * pi, 0.3F, pal, 6, 2);
        });
        pathAdd(s, e, a, mid, look, lat, len, 4, 0.8F, add, pal, own);
        s.later(e + 3, () -> sparks(mc, s.rand, mid.add(look.scale(len - 0.3)), side(10, own, s.rand), 0.22, pal));
        s.shake(e + 2, 0.8F, 6);
    }

    /** 千の影(影刃の必殺技): 影の煙が寄る → 周りの全ての向きから細い三日月と、中心を貫く筋 → 囲む上乗せと大きな煙。 */
    static void thousandShades(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(3F, s.p.radius()), pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), a = ground(s.level, s.at(0, 0.5, 0)), C = a.add(0, 1.1, 0);
        Add add = addOf(pal);
        int antic = Math.min(e, METEOR_ANTIC);
        for (int i = 0; i < antic; i += 4) s.later(e - antic + i, () -> {
            double an = s.rand.nextDouble() * Math.PI * 2;
            puff(mc, ground(s.level, a.add(Math.cos(an) * 1.6, 0.5, Math.sin(an) * 1.6)).add(0, 0.2, 0), 0.9F, pal);
        });
        s.later(e, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.5F), 0.2F, 3);
            int n = side(8, own, s.rand);
            for (int i = 0; i < n; i++) {
                double an = i * Math.PI * 2 / n;
                Vec3 out = look.scale(Math.cos(an)).add(lat.scale(Math.sin(an)));
                Vec3 side = new Vec3(-out.z, 0, out.x);
                cut(C.add(out.scale(r * 0.55)), out, side, (i & 1) == 0 ? 1 : -1, (float) (s.rand.nextDouble() * 1.2), 1.4F + s.rand.nextFloat() * 0.5F, 0.6F * pi, -0.3F * pi, 0.3F, pal, 6, i);
                if (i < n / 2) MixRender.thrust(C.add(out.scale(-r * 0.9)), C.add(out.scale(r * 0.9)), 0.16F, pal, 6);
            }
            sparks(mc, s.rand, C, side(16, own, s.rand), 0.3, pal);
        });
        s.later(e + 6, () -> {
            ringAdd(s, a, r * 0.75, 8, 1.3F, 0, add, pal);
            puff(mc, a.add(0, 0.2, 0), 2.2F, pal);
            sparks(mc, s.rand, C, side(10, own, s.rand), 0.26, pal);
        });
        s.shake(e, 2.0F, 12);
    }

    /** 毒塗り(刃に毒を塗る): 手元に毒の煙としずく、体を巻く細い螺旋、きらめき。 */
    static void venomCoat(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0);
        s.later(e, () -> {
            Vec3 feet = ground(s.level, s.body(0.5)), hand = s.body(1.0).add(look.scale(0.6)).add(lat.scale(-0.3));
            puff(mc, hand.add(0, -0.4, 0), 0.8F, pal);
            chips(mc, s.rand, hand, side(4, own, s.rand), 0.08, new Vec3(0, -0.04, 0), pal);
            MixRender.helix(feet.add(0, 0.1, 0), up, lat, look, 0.6F, 1.5F, 2.0F, 0.2F, pal, 12, 0);
            glints(mc, s.rand, hand, side(4, own, s.rand), 0.7, new Vec3(0, 0.03, 0), pal);
        });
    }

    /** 毒爆(合図の一振り。相手の所の弾けはサーバーの合図 MIX): 短い筋と三日月、火花。 */
    static void venomBurst(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        s.later(e, () -> {
            Vec3 mid = s.body(1.1);
            cut(mid.add(look.scale(0.4)), look, lat, 1, 0.9F, 1.5F, -0.4F * pi, 0.4F * pi, 0.34F, pal, 6, 0);
            MixRender.thrust(mid.add(look.scale(0.5)), mid.add(look.scale(2.2)), 0.16F, pal, 6);
            sparks(mc, s.rand, mid.add(look.scale(1.2)), side(6, own, s.rand), 0.2, pal);
        });
        s.shake(e, 0.6F, 5);
    }

    /** 疫病(毒使いの必殺技。相手ごとの煙はサーバーの合図 MIX): 足元から毒の煙が二重に広がり、体を上る二重の螺旋。 */
    static void plague(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(4F, s.p.radius());
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), a = ground(s.level, s.at(0, 0.5, 0)), C = a.add(0, 1.2, 0);
        if (e > 2) glints(mc, s.rand, C, side(4, own, s.rand), 1.0, new Vec3(0, 0.03, 0), pal);
        s.later(e, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.5F), 0.16F, 3);
            MixRender.helix(a.add(0, 0.1, 0), up, lat, look, 0.8F, 2F, RALLY_UP, 0.28F, pal, 14, 0);
            MixRender.helix(a.add(0, 0.1, 0), up, lat.scale(-1), look.scale(-1), 0.8F, 2F, RALLY_UP, 0.28F, pal, 14, 2);
            puff(mc, a.add(0, 0.2, 0), 2.2F, pal);
            int n1 = side(6, own, s.rand), n2 = side(10, own, s.rand);
            for (int i = 0; i < n1 + n2; i++) {
                boolean outer = i >= n1;
                double an = s.rand.nextDouble() * Math.PI * 2, d = outer ? r * (0.45 + s.rand.nextDouble() * 0.25) : 2.0 + s.rand.nextDouble() * 0.8;
                Vec3 at = ground(s.level, a.add(Math.cos(an) * d, 0.5, Math.sin(an) * d));
                float big = 1.4F + s.rand.nextFloat() * 0.8F;
                s.later((outer ? 4 : 1) + i % 3, () -> puff(mc, at.add(0, 0.2, 0), big, pal));
            }
            sparks(mc, s.rand, C, side(12, own, s.rand), 0.26, pal);
        });
        s.shake(e, 1.2F, 10);
    }

    /** 入れ替え(投刃士。2026-11-27): 元の所に煙 → 移った先までの細い筋 → 横にひと回りの三日月・火花・破片。 */
    static void knifeStep(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 from = ground(s.level, s.at(0, 0.5, 0));
        s.later(e + 1, () -> {
            Vec3 to = blink(s, from, pal);
            var who = s.level.getEntity(s.p.entity());
            Vec3 look = who != null ? Vec3.directionFromRotation(0, who.getYRot()) : s.look(), lat = new Vec3(look.z, 0, -look.x);
            MixRender.arc(to, look, lat, Math.max(1.6F, s.p.radius() * 0.8F), -0.9F * pi, 0.9F * pi, 0.4F, pal, 8, 0);
            sparks(mc, s.rand, to, side(12, own, s.rand), 0.26, pal);
            chips(mc, s.rand, to, side(5, own, s.rand), 0.2, Vec3.ZERO, pal);
        });
        s.shake(e + 1, 0.8F, 6);
    }

    /** 爆ぜ刃(投刃士。2026-11-28): 指を鳴らす瞬間に手元で小さな閃光と火花(刃ごとの爆発はサーバーの EXPLOSION)。 */
    static void bladeBurst(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        s.later(e, () -> {
            Vec3 h = s.body(1.2).add(s.look().scale(0.6));
            flashAt(mc, h, 0.6F, pal);
            sparks(mc, s.rand, h, side(8, own, s.rand), 0.2, pal);
        });
    }

    /** 竜翼(竜槍士。2026-12-17。投げ槍と置き換え): 伸び上がる瞬間に足元から風の輪と煙、体の周りに舞い上がる火花。 */
    static void wing(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 feet = ground(s.level, s.at(0, 0.5, 0));
        s.later(e, () -> {
            puff(mc, feet.add(0, 0.2, 0), 1.2F, pal);
            ringAdd(s, feet, 1.6, 6, 1.0F, 0, addOf(pal), pal);
            sparks(mc, s.rand, s.body(1.2), side(10, own, s.rand), 0.22, pal);
        });
        s.shake(e, 0.3F, 3);
    }

    /** 駆けつけ(城塞騎士。2026-11-28): 元の所の煙 → 跳んだ先までの筋 → 着いた所で盾の光が弾け、輪が広がる。 */
    static void cover(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 from = ground(s.level, s.at(0, 0.5, 0));
        s.later(e + 1, () -> {
            Vec3 to = blink(s, from, pal);
            flashAt(mc, to.add(0, 1.0, 0), 1.1F, pal);
            puff(mc, to.add(0, 0.2, 0), 1.3F, pal);
            ringAdd(s, ground(s.level, to), 1.8, 6, 1.0F, 0, addOf(pal), pal);
            sparks(mc, s.rand, to.add(0, 0.8, 0), side(10, own, s.rand), 0.22, pal);
        });
        s.shake(e + 1, 0.6F, 5);
    }

    /** 霧切(投刃士の必殺技。サーバーと同じ間隔で 8 回跳ぶ: ThrownBlades): 跳んだ先ごとに細い三日月がばらばらに走り、霧の煙が立つ → 最後に大きな X。 */
    static void mistCut(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c), n = com.mmmo.skill.ThrownBlades.STORM_JUMPS;
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(3F, s.p.radius()), pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        s.later(e, () -> { if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.16F, 3); });
        for (int i = 0; i < n; i++) {
            boolean last = i == n - 1;
            s.later(e + (i == n - 1 ? com.mmmo.skill.ThrownBlades.STORM_FINAL : i * com.mmmo.skill.ThrownBlades.STORM_STEP), () -> {
                Vec3 a = ground(s.level, s.body(0.5)), C = a.add(0, 1.1, 0);
                int m = side(4, own, s.rand);
                for (int j = 0; j < m; j++) {
                    Vec3 at = C.add((s.rand.nextDouble() - 0.5) * r * 1.5, (s.rand.nextDouble() - 0.5) * 0.9, (s.rand.nextDouble() - 0.5) * r * 1.5);
                    cut(at, look, lat, s.rand.nextBoolean() ? 1 : -1, (float) (s.rand.nextDouble() * 1.5), 1.1F + s.rand.nextFloat() * 0.6F, 0.6F * pi, -0.3F * pi, 0.24F, pal, 4, j % 2);
                    if (j == 0) { sparks(mc, s.rand, at, side(4, own, s.rand), 0.18, pal); puff(mc, at.add(0, -0.8, 0), 0.9F, pal); }
                }
                if (last) {
                    cut(C, look, lat, 1, 0.5F, Math.min(2.4F, r * 0.5F), 0.7F * pi, -0.3F * pi, 0.5F, pal, 9, 0);
                    cut(C, look, lat, -1, 0.5F, Math.min(2.4F, r * 0.5F), 0.7F * pi, -0.3F * pi, 0.5F, pal, 9, 0);
                    sparks(mc, s.rand, C, side(16, own, s.rand), 0.3, pal);
                    s.shake(0, 1.6F, 10);
                }
            });
        }
    }

    // ---- 弓使いと上級職(狙撃手・狩人・吟遊詩人)。矢そのものは弾の見た目、当たりは案3

    static Vec3 bow(SkillShows.S s) {
        return s.body(1.4).add(s.look().scale(0.8));
    }

    /** 放つ瞬間: 弓の先から細い筋が扇に n 本、小さな閃光と火花。 */
    private static void loose(SkillShows.S s, int n, double spread, float len, float w, int pal, boolean own) {
        Minecraft mc = s.mc;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), b = bow(s);
        for (int j = 0; j < n; j++) {
            double off = n == 1 ? 0 : (j / (double) (n - 1) - 0.5) * 2 * spread;
            Vec3 d = look.add(lat.scale(off)).normalize();
            MixRender.thrust(b, b.add(d.scale(len)), w, pal, 5);
        }
        flashAt(mc, b, 0.45F, pal);
        sparks(mc, s.rand, b, side(4, own, s.rand), 0.16, pal);
    }

    /** 三連矢・連射(当たりの時刻ごとに放つ)。 */
    static void shots(SkillShows.S s, int perShot, double spread) {
        int pal = PixelParticle.paletteOf(s.c), n = Math.max(1, s.hits());
        boolean own = s.mc.player != null && s.p.entity() == s.mc.player.getId();
        for (int i = 0; i < n; i++) s.later(s.h(i), () -> loose(s, perShot, spread, 3.0F, 0.12F, pal, own));
    }

    /** 爆裂矢: 放つ瞬間(火の粉つき)。当たった所の爆発は前からの炎の爆発(Blaze。依頼者の指示 2026-11-23)のまま。 */
    static void fireArrow(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        if (e > 2) glints(mc, s.rand, bow(s), side(3, own, s.rand), 0.4, new Vec3(0, 0.03, 0), pal);
        s.later(e, () -> { loose(s, 1, 0, 3.4F, 0.16F, pal, own); sparks(mc, s.rand, bow(s), side(6, own, s.rand), 0.22, pal); });
    }

    /** 飛び退き撃ち・散らし射ち: 元の足元に煙 → 着いた所から扇に放つ。 */
    static void stepShot(SkillShows.S s, double spread) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        puff(mc, ground(s.level, s.at(0, 0.5, 0)).add(0, 0.2, 0), 1.0F, PixelParticle.PHYS);
        s.later(e, () -> loose(s, 3, spread, 3.0F, 0.12F, pal, own));
    }

    /** 跳躍撃ち: 足元の煙で跳び、頂点から下へ扇に 3 本の筋(雷と聖は筋に沿う稲妻)。 */
    static void leapShot(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        Add add = addOf(pal);
        puff(mc, ground(s.level, s.at(0, 0.5, 0)).add(0, 0.2, 0), 1.2F, PixelParticle.PHYS);
        s.later(e, () -> {
            Vec3 b = bow(s);
            for (int j = -1; j <= 1; j++) {
                Vec3 d = look.add(lat.scale(j * 0.18)).add(0, -0.75, 0).normalize();
                MixRender.thrust(b, b.add(d.scale(5.0)), 0.14F, pal, 6);
                if (add == Add.BOLT) bolt(s.rand, b, b.add(d.scale(5.0)), 5, 0.3, 0.04F, 0, 2, Math.abs(j), pal);
            }
            flashAt(mc, b, 0.6F, pal);
            sparks(mc, s.rand, b, side(6, own, s.rand), 0.2, pal);
        });
    }

    /** 矢の雨: 跳び退いた足元の煙と、空へ射上げる筋 → 前の一帯へ細い筋が降り、着いた所に火花(地面の紋は出さない)。 */
    static void arrowRain(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(3F, s.p.radius());
        Vec3 look = s.look(), t = ground(s.level, s.at(Math.max(3F, s.p.forward()), 0.5, 0));
        puff(mc, ground(s.level, s.at(0, 0.5, 0)).add(0, 0.2, 0), 1.0F, PixelParticle.PHYS);
        s.later(e - 2, () -> {
            Vec3 b = bow(s);
            MixRender.thrust(b, b.add(look.scale(1.8)).add(0, 5.5, 0), 0.14F, pal, 6);
            flashAt(mc, b, 0.45F, pal);
        });
        int n = side(16, own, s.rand);
        for (int i = 0; i < n; i++) {
            int k = i;
            s.later(e + i * 12 / n, () -> {
                double an = s.rand.nextDouble() * Math.PI * 2, d = r * Math.sqrt(s.rand.nextDouble()) * 0.9;
                Vec3 g = ground(s.level, t.add(Math.cos(an) * d, 0.5, Math.sin(an) * d));
                MixRender.thrust(g.add(look.scale(-1.2)).add(0, 6.0, 0), g.add(0, 0.05, 0), 0.1F, pal, 4);
                s.later(2, () -> { sparks(mc, s.rand, g.add(0, 0.15, 0), 2, 0.14, pal); if ((k & 3) == 0) chips(mc, s.rand, g.add(0, 0.1, 0), 2, 0.12, Vec3.ZERO, pal); });
            });
        }
    }

    /** 溜めて貫く一矢で共通(狙撃・流星矢・星穿ち): 矢の先に集まるきらめき → 長い筋と巻く螺旋・小さな閃光・火花・足元の煙。 */
    private static void pierceShot(SkillShows.S s, float len, float w, float helix, boolean twin, float shake, int pal, boolean own) {
        Minecraft mc = s.mc;
        int e = s.e();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0);
        for (int t = Math.max(0, e - 12); t < e; t += 4) s.later(t, () -> glints(mc, s.rand, bow(s), side(2, own, s.rand), 0.5, Vec3.ZERO, pal));
        s.later(e, () -> {
            Vec3 b = bow(s);
            MixRender.thrust(b, b.add(look.scale(len)), w, pal, 9);
            MixRender.helix(b.add(look.scale(0.4)), look, lat, up, helix, len * 0.3F, len - 2F, w * 0.8F, pal, 9, 1);
            if (twin) MixRender.helix(b.add(look.scale(0.4)), look, lat.scale(-1), up.scale(-1), helix, len * 0.3F, len - 2F, w * 0.8F, pal, 9, 2);
            flashAt(mc, b, 0.5F + w * 1.4F, pal);
            sparks(mc, s.rand, b, side(Math.round(6 + w * 30), own, s.rand), 0.24, pal);
            puff(mc, ground(s.level, s.body(0.5)).add(0, 0.2, 0), 0.9F + w, PixelParticle.PHYS);
        });
        s.shake(e, shake, Math.round(5 + shake * 4));
    }

    static void sniperShot(SkillShows.S s) {
        int pal = PixelParticle.paletteOf(s.c);
        pierceShot(s, 16F, 0.2F, 0.25F, false, 0.8F, pal, s.mc.player != null && s.p.entity() == s.mc.player.getId());
    }

    /** 流星矢(弓使いの必殺技): 貫く一矢に、筋に沿う稲妻(雷と聖)と画面の光。 */
    static void cometArrow(SkillShows.S s) {
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = s.mc.player != null && s.p.entity() == s.mc.player.getId();
        pierceShot(s, 14F, 0.34F, 0.5F, false, 1.6F, pal, own);
        s.later(e, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.2F, 3);
            Vec3 b = bow(s);
            if (addOf(pal) == Add.BOLT) bolt(s.rand, b, b.add(s.look().scale(14)), 12, 0.5, 0.07F, 4, 3, 0, pal);
        });
    }

    /** 星穿ち(狙撃手の必殺技): いちばん長く太い筋に、逆巻きの螺旋 2 本と画面の光。 */
    static void starPierce(SkillShows.S s) {
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = s.mc.player != null && s.p.entity() == s.mc.player.getId();
        pierceShot(s, 26F, 0.4F, 0.55F, true, 2.0F, pal, own);
        s.later(e, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.22F, 3);
            chips(s.mc, s.rand, ground(s.level, s.body(0.5)).add(0, 0.2, 0), side(8, own, s.rand), 0.2, s.look().scale(-0.1), pal);
        });
    }

    /** 罠を置く(縛り罠・爆ぜ罠): 手元から置く所への細い筋、火花と小さな煙。罠の目印と噛む演出はサーバーの合図(MIX_TRAP・MIX_SNAP)、爆ぜる時は炎の爆発(Blaze)のまま。 */
    static void setTrap(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        s.later(e, () -> {
            Vec3 hand = s.body(0.9).add(s.look().scale(0.5)), t = ground(s.level, s.body(0.5).add(s.look().scale(Math.max(1F, s.p.forward()))));
            MixRender.thrust(hand, t.add(0, 0.15, 0), 0.1F, pal, 5);
            sparks(mc, s.rand, t.add(0, 0.2, 0), side(4, own, s.rand), 0.14, pal);
            puff(mc, t.add(0, 0.1, 0), 0.6F, PixelParticle.PHYS);
        });
    }

    /** 罠の嵐(狩人の必殺技): 手元から周りの 6 か所へ投げる細い筋と火花。罠の目印と爆発はサーバーの合図。 */
    static void trapStorm(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c), n = com.mmmo.skill.JobSkills.STORM_TRAPS;
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        s.later(e, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.14F, 3);
            Vec3 hand = s.body(1.2), feet = s.body(0);
            for (int k = 0; k < n; k++) {
                double a = Math.PI * 2 * k / n;
                Vec3 t = ground(s.level, feet.add(Math.cos(a) * com.mmmo.skill.JobSkills.STORM_RING, 0.5, Math.sin(a) * com.mmmo.skill.JobSkills.STORM_RING));
                MixRender.thrust(hand, t.add(0, 0.15, 0), 0.1F, pal, 5);
            }
            sparks(mc, s.rand, hand, side(10, own, s.rand), 0.24, pal);
        });
        s.shake(e + 6, 1.4F, 10);
    }

    /** 歌(吟遊詩人。音符はサーバーの合図 SONG のまま): 声の波と、まわりを上るきらめき・細い螺旋。終の調べは波が多く、囲む上乗せと画面の光。 */
    static void song(SkillShows.S s, boolean finale) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0);
        s.later(e, () -> {
            Vec3 a = ground(s.level, s.body(0.5)), C = a.add(0, 1.4, 0);
            if (finale && own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.16F, 3);
            shout(C, look, lat, finale ? 4 : 3, 1.3F, 1.2F, 0.3F, pal);
            MixRender.helix(a.add(0, 0.1, 0), up, lat, look, 0.7F, 1.5F, 2.4F, 0.2F, pal, 14, 0);
            if (finale) ringAdd(s, a, 2.6, 8, 1.0F, 0, addOf(pal), pal);
            int n = side(finale ? 12 : 8, own, s.rand);
            for (int i = 0; i < n; i++) glints(mc, s.rand, a.add((s.rand.nextDouble() - 0.5) * 3, 0.4 + s.rand.nextDouble() * 1.4, (s.rand.nextDouble() - 0.5) * 3), 1, 0, new Vec3(0, 0.06, 0), pal);
        });
        if (finale) s.shake(e, 0.8F, 8);
    }

    // ---- 魔導士と上級職(大魔導士・賢者・魔剣士)。呪文そのもの(Iron's Spells)と隕石(Blaze)の見た目は元のまま

    static Vec3 staff(SkillShows.S s) {
        return s.body(1.6).add(s.look().scale(0.8)).add(new Vec3(s.lx, 0, s.lz).scale(-0.3));
    }

    /** 唱える(魔法陣は出さない): 杖の先にきらめきが集まり、体を巻く細い螺旋 → 放つ時に小さな閃光・火花と、色ごとの小さな上乗せ。 */
    static void spell(SkillShows.S s, int color) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(color);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0);
        Add add = addOf(pal);
        if (e > 3) MixRender.helix(ground(s.level, s.body(0.5)).add(0, 0.1, 0), up, lat, look, 0.6F, 1.5F, 1.8F, 0.16F, pal, e + 2, 0);
        if (!own || !mc.options.getCameraType().isFirstPerson()) for (int t = 0; t < e; t += 3) s.later(t, () -> glints(mc, s.rand, staff(s), side(2, own, s.rand), 0.5, Vec3.ZERO, pal));
        s.later(e, () -> {
            // 2026-12-08: 閃光を大きく・火花を倍に・色ごとの上乗せを強く、足元に色ごとの小さな輪と軽い揺れ
            Vec3 tip = staff(s);
            flashAt(mc, tip, SPELL_FLASH, pal);
            if (own && mc.options.getCameraType().isFirstPerson()) {   // 本人視点では、手元の火花・炎・欠片が画面を塞ぐので出さない(2026-12-26)
                if (pal == PixelParticle.ICE) iceRing(s, ground(s.level, s.body(0.5)), SPELL_RING, SPELL_RING_N, 0.6F, 0);
                else ringAdd(s, ground(s.level, s.body(0.5)), SPELL_RING, SPELL_RING_N, 0.6F, 0, add, pal);
                return;
            }
            sparks(mc, s.rand, tip, side(SPELL_SPARKS, own, s.rand), 0.28, pal);
            glints(mc, s.rand, tip, side(4, own, s.rand), 0.7, look.scale(0.05), pal);
            switch (add) {
                case FLAME -> { flame(mc, s.rand, tip.add(0, -0.4, 0), false, 0.8F, 10, 0, pal); tongues(mc, s.rand, tip, 3, 0.7F, pal); }
                case BOLT -> { for (int i = 0; i < 3; i++) bolt(s.rand, tip, tip.add((s.rand.nextDouble() - 0.5) * 2.0, (s.rand.nextDouble() - 0.3) * 1.4, (s.rand.nextDouble() - 0.5) * 2.0), 4, 0.25, 0.045F, 1, 2, i, pal); }
                case ROCK -> chips(mc, s.rand, tip, side(8, own, s.rand), 0.18, look.scale(0.08), pal);
                case WIND -> {
                    MixRender.arc(tip, look, lat, 0.8F, 0F, (float) (Math.PI * 1.6), 0.26F, pal, 7, 0);
                    MixRender.arc(tip, look, lat, 0.5F, (float) Math.PI, (float) (Math.PI * 2.6), 0.2F, pal, 6, 1);
                }
            }
            if (pal == PixelParticle.ICE) iceRing(s, ground(s.level, s.body(0.5)), SPELL_RING, SPELL_RING_N, 0.6F, 0);
            else ringAdd(s, ground(s.level, s.body(0.5)), SPELL_RING, SPELL_RING_N, 0.6F, 0, add, pal);
        });
        if (own) s.shake(e, SPELL_SHAKE, 4);
    }

    /**
     * 魔装開放の光の奔流(依頼者の指示 2026-12-09): 刃の高さから前へ太い光の筋(芯と外の光)、巻く螺旋、進む輪、先で弾ける閃光と火花、2 段から結晶の破片。
     * 光線(2026-12-10。前は短い光の奔流)。長さは合図の大きさ(壁で止まった長さ)。段が上がるほど太い。
     */
    static void torrent(Minecraft mc, RandomSource rand, Vec3 feet, float yaw, int stage, float length, int pal) {
        // 光線(依頼者の指示 2026-12-10「魔装解放はビームにして」): 杖の先から length まで真っ直ぐ。太い芯が BEAM_LIFE + 段 の間残り、外の光・巻く筋・
        // 先へ走る輪・先の閃光と火花。段が上がるほど太い(芯の太さ = BEAM_W + 段 × BEAM_W_STEP)
        int s = Math.max(1, Math.min(3, stage));
        Vec3 look = Vec3.directionFromRotation(0, yaw), lat = new Vec3(look.z, 0, -look.x), up = new Vec3(0, 1, 0);
        float len = Math.max(1F, length), w = BEAM_W + s * BEAM_W_STEP;
        int life = BEAM_LIFE + 2 * s;
        Vec3 a = feet.add(0, 1.2, 0).add(look.scale(0.8)), b = feet.add(0, 1.2, 0).add(look.scale(len));
        flashAt(mc, a, 1.0F + 0.4F * s, pal);
        MixRender.thrust(a, b, w, pal, life);                          // 芯
        MixRender.thrust(a, b, w * 2.3F, pal, life - 4);               // 外の光
        MixRender.thrust(a.add(look.scale(-0.3)), b, w * 3.4F, pal, 4);   // 出た瞬間の太い光
        MixRender.helix(a, look, lat, up, w * 1.8F, len / 2.5F, len, 0.08F + 0.03F * s, pal, life, 0);
        int rings = 3 + s;
        for (int i = 0; i < rings; i++) {   // 根元から先へ走る輪
            Vec3 c = a.add(look.scale(len * (i + 0.5) / rings));
            MixRender.arc(c, lat, up, w * 2.6F, 0F, (float) (Math.PI * 2), 0.07F + 0.02F * s, pal, 6, i);
        }
        flashAt(mc, b, 1.3F + 0.4F * s, pal);
        sparks(mc, rand, b, 10 + 4 * s, 0.28 + 0.05 * s, pal);
        glints(mc, rand, a.add(look.scale(len * 0.5)), 4 * s, len * 0.5, look.scale(0.1), pal);
        if (s >= 2) chips(mc, rand, b, 4 * s, 0.2, look.scale(-0.1), pal);
    }

    /** 呪文の着弾(SpellHits): 閃光・火花と、色ごとの上乗せ(炎の舌と小さな炎・上からの稲妻・氷の破片と棘・巻く風の弧)。at = 当たった所、g = その下の地面。 */
    static void spellHit(Minecraft mc, RandomSource rand, Vec3 at, Vec3 g, float yaw, float size, boolean heavy, int pal) {
        float k = heavy ? 1F : 0.7F, w = Math.max(1F, size);
        flashAt(mc, at, heavy ? SPELL_HIT_FLASH_HEAVY : SPELL_HIT_FLASH, pal);
        sparks(mc, rand, at, Math.round(SPELL_HIT_SPARKS * k), 0.26 * k, pal);
        Vec3 look = Vec3.directionFromRotation(0, yaw), lat = new Vec3(look.z, 0, -look.x);
        switch (addOf(pal)) {
            case FLAME -> {
                tongues(mc, rand, at, heavy ? 5 : 3, 0.9F * k * w, pal);
                flame(mc, rand, g, false, 0.8F * k * w, 14, 1, pal);
                puff(mc, at.add(0, -0.2, 0), 0.9F * w, pal);
            }
            case BOLT -> {
                bolt(rand, at.add((rand.nextDouble() - 0.5) * 0.6, 2.2 * w, (rand.nextDouble() - 0.5) * 0.6), at, 5, 0.3, 0.06F * k, heavy ? 2 : 1, 2, 0, pal);
                for (int i = 0; i < (heavy ? 3 : 2); i++)
                    bolt(rand, at, at.add((rand.nextDouble() - 0.5) * 1.6 * w, (rand.nextDouble() - 0.6) * 1.0, (rand.nextDouble() - 0.5) * 1.6 * w), 3, 0.2, 0.035F, 0, 1, i, pal);
            }
            case ROCK -> {
                chips(mc, rand, at, heavy ? 9 : 5, 0.2 * k, Vec3.ZERO, pal);
                int n = heavy ? 5 : 3;
                double a0 = rand.nextDouble() * Math.PI * 2;
                for (int i = 0; i < n; i++) {
                    double an = a0 + i * Math.PI * 2 / n;
                    Vec3 out = new Vec3(Math.cos(an), 0, Math.sin(an));
                    if (pal == PixelParticle.ICE) MixRender.crystal(rand, g.add(out.scale(0.45 * w)), (0.7F + rand.nextFloat() * 0.4F) * k * w, 0.3F * w, out.scale(0.6).add(0, 0.9, 0), 16, i % 2);
                    else MixRender.spike(rand, g.add(out.scale(0.45 * w)), (0.7F + rand.nextFloat() * 0.4F) * k * w, 0.22F * w, out.scale(0.6).add(0, 0.9, 0), pal, 16, i % 2, true);
                }
            }
            case WIND -> {
                float pi = (float) Math.PI;
                for (int i = 0; i < (heavy ? 3 : 2); i++)
                    MixRender.arc(at.add(0, -0.4 + i * 0.4, 0), look, lat, (0.6F + i * 0.25F) * w, -0.9F * pi + i, 0.9F * pi + i, 0.24F, pal, 7, i);
            }
        }
    }

    /** 空から降る星 1 つ: 細い筋 → 着いた所に小さな閃光と火花。 */
    private static void star(SkillShows.S s, Vec3 g, Vec3 look, float w, int pal) {
        MixRender.thrust(g.add(look.scale(-1.0)).add(0, 6.0, 0), g.add(0, 0.05, 0), w * 0.55F, pal, 5);   // 細く低く(視点の近くを通ると画面を覆った)
        s.later(2, () -> { flashAt(s.mc, g.add(0, 0.3, 0), 0.5F, pal); sparks(s.mc, s.rand, g.add(0, 0.2, 0), 3, 0.18, pal); });
    }

    /** 尾の長い星(2026-12-08。星導の奔流・星降り): 高い所から太い筋 → 着いた所に十字のきらめきと小さな輪・閃光・火花。 */
    private static void bigStar(SkillShows.S s, Vec3 g, Vec3 look, float w, int pal) {
        MixRender.thrust(g.add(look.scale(-STAR_TAIL * 0.2)).add(0, STAR_TAIL, 0), g.add(0, 0.05, 0), w * 0.55F, pal, 6);
        s.later(2, () -> {
            Vec3 c = g.add(0, 0.35, 0);
            flashAt(s.mc, c, 0.7F, pal);
            MixRender.thrust(c.add(-STAR_CROSS, 0, 0), c.add(STAR_CROSS, 0, 0), 0.05F, pal, 6);
            MixRender.thrust(c.add(0, 0, -STAR_CROSS), c.add(0, 0, STAR_CROSS), 0.05F, pal, 6);
            groundRing(g, 0.6F, 0.08F, pal, 8, 0);
            sparks(s.mc, s.rand, g.add(0, 0.2, 0), 4, 0.2, pal);
        });
    }

    /** 地面の輪(紋の線。平らな三日月を一周)。 */
    private static void groundRing(Vec3 g, float r, float w, int pal, int life, int delay) {
        MixRender.arc(g.add(0, 0.06, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), r, 0F, (float) (Math.PI * 2), w, pal, life, delay);
    }

    /** 星図の紋(地面): 外と内の輪、五芒の線、頂点のきらめき。turn = 回す角度。 */
    private static void starChart(SkillShows.S s, Vec3 g, float r, float turn, int pal, int life) {
        groundRing(g, r, 0.14F, pal, life, 0);
        groundRing(g, r * 0.62F, 0.08F, pal, life, 0);
        Vec3[] v = new Vec3[5];
        for (int i = 0; i < 5; i++) {
            double an = turn + i * Math.PI * 2 / 5;
            v[i] = g.add(Math.cos(an) * r * 0.92, 0.08, Math.sin(an) * r * 0.92);
        }
        for (int i = 0; i < 5; i++) MixRender.thrust(v[i], v[(i + 2) % 5], 0.04F, pal, life);
        for (Vec3 q : v) glints(s.mc, s.rand, q.add(0, 0.15, 0), 1, 0.1, Vec3.ZERO, pal);
    }

    /** 星導の奔流(魔導士の必殺技。自分の周り。2026-12-08 依頼者の選んだ案): 予兆 → 頭上に星図の円が開き、太く高い二重の螺旋 → 尾の長い星が一気に降る(十字のきらめきと輪)→ 最後に落ちた所が一斉に弾けて揺れる。 */
    static void starburst(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(4F, s.p.radius());
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), a = ground(s.level, s.at(s.p.forward(), 0.5, 0));
        Add add = addOf(pal);
        for (int t = 0; t < e; t += 3) s.later(t, () -> glints(mc, s.rand, staff(s), side(2, own, s.rand), 0.6, Vec3.ZERO, pal));
        s.later(e, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.28F, 4);
            Vec3 feet = ground(s.level, s.body(0.5));
            MixRender.helix(feet.add(0, 0.1, 0), up, lat, look, 0.9F, 2.5F, GALE_UP, 0.4F, pal, 16, 0);
            MixRender.helix(feet.add(0, 0.1, 0), up, lat.scale(-1), look.scale(-1), 0.9F, 2.5F, GALE_UP, 0.4F, pal, 16, 2);
            Vec3 sky = a.add(0, STAR_TAIL - 0.5, 0);   // 頭上の星図の円(星はここから落ちる)
            MixRender.arc(sky, new Vec3(1, 0, 0), new Vec3(0, 0, 1), r * 0.7F, 0F, (float) (Math.PI * 2), 0.2F, pal, 22, 0);
            MixRender.arc(sky, new Vec3(1, 0, 0), new Vec3(0, 0, 1), r * 0.45F, (float) Math.PI, (float) (Math.PI * 3), 0.12F, pal, 22, 2);
            glints(mc, s.rand, sky, side(8, own, s.rand), r, Vec3.ZERO, pal);
        });
        int n = side(14, own, s.rand);
        List<Vec3> fell = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            double an = s.rand.nextDouble() * Math.PI * 2, d = r * Math.sqrt(s.rand.nextDouble()) * 0.9;
            Vec3 at = a.add(Math.cos(an) * d, 0.5, Math.sin(an) * d);
            fell.add(at);
            s.later(e + 2 + i, () -> bigStar(s, ground(s.level, at), look, 0.3F, pal));
        }
        s.later(e + 6, () -> ringAdd(s, a, r * 0.8, 8, 1.2F, 0, add, pal));
        int fin = e + 2 + n + STAR_FINALE;
        s.later(fin, () -> {   // 締め: 落ちた所が一斉に弾ける
            for (Vec3 at : fell) {
                Vec3 g = ground(s.level, at);
                flashAt(mc, g.add(0, 0.4, 0), 0.9F, pal);
                sparks(mc, s.rand, g.add(0, 0.3, 0), side(4, own, s.rand), 0.24, pal);
            }
            groundRing(a, r * 0.95F, 0.3F, pal, 8, 0);
        });
        s.later(fin + 4, () -> {
            int m = side(10, own, s.rand);
            for (int i = 0; i < m; i++) glints(mc, s.rand, a.add((s.rand.nextDouble() - 0.5) * r, 1.6 + s.rand.nextDouble() * 1.8, (s.rand.nextDouble() - 0.5) * r), 1, 0, new Vec3(0, -0.045, 0), pal);
        });
        s.shake(e, 0.8F, 8);
        s.shake(fin, 1.8F, 12);
    }

    /** 星降り(大魔導士の必殺技。前に置く場。2026-12-08 依頼者の選んだ案): 置く時に大きな星 1 つ・画面の光・地面に星図の紋 → 続く間は紋が残り、粒が漂い、太い星が落ちる(十字のきらめき)→ 終わる時に星が一斉に昇って消える。 */
    static void starField(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(4F, s.p.radius());
        Vec3 look = s.look(), center = ground(s.level, s.at(s.p.forward(), 0.5, 0));
        Add add = addOf(pal);
        SkillDef def = com.mmmo.skill.SkillDefs.of(s.p.skill());
        int dur = def != null && def.extra().duration() > 0 ? def.extra().duration() : 120;
        for (int t = 0; t < e; t += 3) s.later(t, () -> glints(mc, s.rand, staff(s), side(2, own, s.rand), 0.6, Vec3.ZERO, pal));
        s.later(e, () -> {
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.18F, 3);
            bigStar(s, center, look, 0.6F, pal);   // 場を開く大きな星
            ringAdd(s, center, r * 0.95, 10, 1.2F, 0, add, pal);
            sparks(mc, s.rand, center.add(0, 1.0, 0), side(14, own, s.rand), 0.3, pal);
        });
        s.later(e + 3, () -> flashAt(mc, center.add(0, 0.8, 0), 2.0F, pal));
        for (int t = 0; t < dur; t += CHART_EVERY) {   // 地面の星図の紋(ゆっくり回りながら続く)
            float turn = t * 0.01F;
            s.later(e + 2 + t, () -> starChart(s, center, r * 0.95F, turn, pal, CHART_EVERY + 2));
        }
        s.shake(e, 1.2F, 12);
        for (int t = SkillDef.FIELD_INTERVAL; t < dur; t += SkillDef.FIELD_INTERVAL) {
            int k = t / SkillDef.FIELD_INTERVAL;
            s.later(e + t, () -> {
                for (int i = 0; i < 2; i++) {
                    double an = s.rand.nextDouble() * Math.PI * 2, d = r * Math.sqrt(s.rand.nextDouble()) * 0.85;
                    bigStar(s, ground(s.level, center.add(Math.cos(an) * d, 0.5, Math.sin(an) * d)), look, 0.24F, pal);
                }
                if ((k & 1) == 0) ringAdd(s, center, r * 0.95, 5, 0.8F, 0, add, pal);
                for (int i = 0; i < side(3, own, s.rand); i++) {   // 場の中を漂う粒
                    double an = s.rand.nextDouble() * Math.PI * 2, d = r * Math.sqrt(s.rand.nextDouble()) * 0.9;
                    glints(mc, s.rand, center.add(Math.cos(an) * d, 0.3 + s.rand.nextDouble() * 1.5, Math.sin(an) * d), 1, 0, new Vec3(0, 0.03, 0), pal);
                }
            });
        }
        s.later(e + dur, () -> {   // 終わり: 星が一斉に昇って消える
            int m = side(12, own, s.rand);
            for (int i = 0; i < m; i++) {
                double an = s.rand.nextDouble() * Math.PI * 2, d = r * Math.sqrt(s.rand.nextDouble()) * 0.9;
                Vec3 g = ground(s.level, center.add(Math.cos(an) * d, 0.5, Math.sin(an) * d));
                MixRender.thrust(g.add(0, 0.2, 0), g.add(0, STAR_RISE, 0), 0.08F, pal, 8);
                glints(mc, s.rand, g.add(0, 0.5, 0), 1, 0.2, new Vec3(0, 0.15, 0), pal);
            }
        });
    }

    /** 秘術の炸裂(前の一点で弾ける。2026-12-08 依頼者の選んだ案): 弾ける所に予兆の魔法陣(溜めの間ずっと)と杖のきらめき → 杖から光の筋 → 球が膨らんで弾け、外へ押す二重の輪・螺旋・煙・火花 → 範囲の敵それぞれに小さな破裂と上る粒。 */
    static void arcaneBurst(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(3F, s.p.radius());
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), t = ground(s.level, s.at(s.p.forward(), 0.5, 0));
        Add add = addOf(pal);
        for (int k = 0; k < e; k += 3) s.later(k, () -> glints(mc, s.rand, staff(s), side(2, own, s.rand), 0.5, Vec3.ZERO, pal));
        for (int k = 0; k < e; k += SIGIL_EVERY) {   // 予兆の魔法陣(回りながら続く)
            float turn = k * 0.08F;
            s.later(k, () -> {
                groundRing(t, r * 0.5F, 0.12F, pal, SIGIL_EVERY + 2, 0);
                MixRender.arc(t.add(0, 0.07, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), r * 0.32F, turn, turn + (float) (Math.PI * 1.5), 0.08F, pal, SIGIL_EVERY + 2, 0);
                glints(mc, s.rand, t.add(0, 0.2, 0), 1, r * 0.6, new Vec3(0, 0.04, 0), pal);
            });
        }
        s.later(Math.max(0, e - 2), () -> MixRender.thrust(staff(s), t.add(0, 1.0, 0), 0.1F, pal, 5));   // 杖から弾ける所への光の筋
        s.later(e, () -> {
            // 膨らむ球は見本帳の砕け玉・光線に替えた(BookShowRecipes。2026-12-23)
            groundRing(t, r * 0.5F, 0.32F, pal, 8, 2);   // 外へ押す二重の輪
            groundRing(t, r * 0.9F, 0.22F, pal, 8, 4);
            // 範囲の敵それぞれ(見た目だけ: 手元に見えている相手。プレイヤーと使った人は除く)
            Entity self = s.level.getEntity(s.p.entity());
            for (LivingEntity v : s.level.getEntitiesOfClass(LivingEntity.class, new AABB(t, t).inflate(r, 3, r),
                    v -> v != self && !(v instanceof net.minecraft.world.entity.player.Player) && v.isAlive() && v.position().distanceToSqr(t) <= r * r)) {
                Vec3 c = v.position().add(0, v.getBbHeight() * 0.6, 0);
                s.later(1, () -> {
                    flashAt(mc, c, 0.8F, pal);
                    sparks(mc, s.rand, c, side(6, own, s.rand), 0.22, pal);
                    glints(mc, s.rand, c, side(4, own, s.rand), 0.6, new Vec3(0, 0.08, 0), pal);
                });
            }
        });
        s.shake(e, 1.0F, 8);
    }

    /** 自分や仲間に掛ける術で共通(魔力の盾・癒しの光・護りの祈り・大いなる癒し): 体を上る螺旋と上るきらめき。waves = 声の波の数、big = 必殺技。癒された仲間の光はサーバーの合図(HEAL)のまま。 */
    static void bless(SkillShows.S s, int waves, boolean twin, boolean big) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0);
        for (int t = 0; t < e; t += 3) s.later(t, () -> glints(mc, s.rand, staff(s), side(2, own, s.rand), 0.5, Vec3.ZERO, pal));
        s.later(e, () -> {
            Vec3 a = ground(s.level, s.body(0.5)), C = a.add(0, 1.4, 0);
            if (big && own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.7F), 0.16F, 3);
            MixRender.helix(a.add(0, 0.1, 0), up, lat, look, 0.7F, 1.8F, big ? 2.8F : 2.2F, 0.16F, pal, 14, 0);
            if (twin) MixRender.helix(a.add(0, 0.1, 0), up, lat.scale(-1), look.scale(-1), 0.7F, 1.8F, big ? 2.8F : 2.2F, 0.16F, pal, 14, 2);
            if (waves > 0) shout(C, look, lat, waves, 1.3F, 1.2F, 0.3F, pal);
            double spread = big ? 5 : 2;
            int n = side(big ? 16 : 8, own, s.rand);
            for (int i = 0; i < n; i++) glints(mc, s.rand, a.add((s.rand.nextDouble() - 0.5) * spread, 0.3 + s.rand.nextDouble() * 1.4, (s.rand.nextDouble() - 0.5) * spread), 1, 0, new Vec3(0, 0.07, 0), pal);
        });
        if (big) s.shake(e, 0.8F, 8);
    }

    /** 魔剣士の 3 技(属性の色はサーバーの合図 MIX_AURA・MIX_WAVE が運ぶ): 組み立ては構えのきらめきだけ。 */
    static void bladeReady(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        for (int t = 0; t < e; t += 3) s.later(t, () -> glints(mc, s.rand, s.body(1.1).add(s.look().scale(0.7)), side(2, own, s.rand), 0.5, Vec3.ZERO, pal));
        if (s.ult) s.shake(e, 1.6F, 10);
    }

    // ---- 召喚士と上級職(精霊使い・死霊術師・人形遣い)。呼んだ物そのものと、その行動の見た目は元のまま

    /** 呼び出す(魔法陣は出さない): 手元のきらめき → 前の一点に上る螺旋・煙・火花・上るきらめき。 */
    static void summon(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        for (int t = 0; t < e; t += 3) s.later(t, () -> glints(mc, s.rand, s.body(1.3).add(look.scale(0.6)), side(2, own, s.rand), 0.5, Vec3.ZERO, pal));
        s.later(e, () -> {
            Vec3 g = ground(s.level, s.body(0.5).add(look.scale(1.5)));
            MixRender.helix(g.add(0, 0.1, 0), new Vec3(0, 1, 0), lat, look, 0.5F, 1.5F, 1.8F, 0.2F, pal, 12, 0);
            puff(mc, g.add(0, 0.2, 0), 1.0F, pal);
            sparks(mc, s.rand, g.add(0, 0.8, 0), side(6, own, s.rand), 0.2, pal);
            int n = side(5, own, s.rand);
            for (int i = 0; i < n; i++) glints(mc, s.rand, g.add((s.rand.nextDouble() - 0.5) * 1.2, 0.2 + s.rand.nextDouble(), (s.rand.nextDouble() - 0.5) * 1.2), 1, 0, new Vec3(0, 0.06, 0), pal);
        });
    }

    /** 切り替える・命じる(精霊の巡り・傀儡指令): 体を巻く細い螺旋と、手元の小さな閃光・きらめき。 */
    static void command(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        s.later(e, () -> {
            Vec3 hand = s.body(1.3).add(look.scale(0.6));
            MixRender.helix(ground(s.level, s.body(0.5)).add(0, 0.1, 0), new Vec3(0, 1, 0), lat, look, 0.6F, 1.5F, 2.0F, 0.18F, pal, 12, 0);
            flashAt(mc, hand, 0.5F, pal);
            glints(mc, s.rand, hand, side(4, own, s.rand), 0.8, new Vec3(0, 0.03, 0), pal);
        });
    }

    /** 合図の一振り(一斉突撃・死霊の爆ぜ・傀儡爆破。相手の所の演出は呼んだ物の側): 前へ伸びる筋と声の波・火花。big = 必殺技。 */
    static void order(SkillShows.S s, boolean big) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        for (int t = 0; t < e; t += 3) s.later(t, () -> glints(mc, s.rand, s.body(1.3).add(look.scale(0.6)), side(2, own, s.rand), 0.5, Vec3.ZERO, pal));
        s.later(e, () -> {
            Vec3 hand = s.body(1.3).add(look.scale(0.6));
            if (big && own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.16F, 3);
            MixRender.thrust(hand, hand.add(look.scale(big ? 4.0 : 2.6)), big ? 0.2F : 0.14F, pal, 7);
            shout(s.body(1.4), look, lat, big ? 3 : 2, 1.2F, 1.1F, 0.3F, pal);
            sparks(mc, s.rand, hand, side(big ? 12 : 6, own, s.rand), 0.24, pal);
        });
        s.shake(e, big ? 1.0F : 0.6F, big ? 8 : 5);
    }

    /** 四大の嵐(精霊使いの必殺技): 火・氷・雷・風の上乗せが 2 つずつ周りに立ち、体を上る二重の螺旋。 */
    static void fourStorm(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(3F, s.p.radius());
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0);
        s.later(e, () -> {
            Vec3 a = ground(s.level, s.body(0.5));
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(0xFFFFFF, 0.18F, 3);
            MixRender.helix(a.add(0, 0.1, 0), up, lat, look, 0.8F, 2F, RALLY_UP, 0.28F, pal, 14, 0);
            MixRender.helix(a.add(0, 0.1, 0), up, lat.scale(-1), look.scale(-1), 0.8F, 2F, RALLY_UP, 0.28F, pal, 14, 2);
            ringAdd(s, a, r * 0.7, 2, 1.3F, 0, Add.FLAME, PixelParticle.FIRE);
            iceRing(s, a, r * 0.7, 2, 1.3F, 1);
            ringAdd(s, a, r * 0.7, 2, 1.3F, 2, Add.BOLT, PixelParticle.THUNDER);
            ringAdd(s, a, r * 0.7, 3, 1.0F, 3, Add.WIND, PixelParticle.WIND);
            bolt(s.rand, a.add((s.rand.nextDouble() - 0.5) * 2, VAULT_SKY, (s.rand.nextDouble() - 0.5) * 2), a, 8, 0.7, 0.08F, 2, 3, 2, PixelParticle.THUNDER);
            sparks(mc, s.rand, a.add(0, 1.2, 0), side(16, own, s.rand), 0.3, pal);
        });
        s.shake(e, 1.6F, 10);
    }

    /** 亡骸起こし・死者の行軍(死霊術師): 足元のまわりに煙が立ち、体を上る螺旋。march = 必殺技(声の波と画面の光)。 */
    static void necro(SkillShows.S s, boolean march) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0);
        for (int t = 0; t < e; t += 3) s.later(t, () -> glints(mc, s.rand, s.body(1.3).add(look.scale(0.6)), side(2, own, s.rand), 0.5, Vec3.ZERO, pal));
        s.later(e, () -> {
            Vec3 a = ground(s.level, s.body(0.5));
            if (march && own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.5F), 0.16F, 3);
            MixRender.helix(a.add(0, 0.1, 0), up, lat, look, 0.7F, 1.5F, march ? RALLY_UP : 2.2F, 0.22F, pal, 14, 0);
            if (march) shout(a.add(0, 1.4, 0), look, lat, 4, 1.4F, 1.3F, 0.3F, pal);
            int n = side(march ? 7 : 4, own, s.rand);
            for (int i = 0; i < n; i++) {
                double an = s.rand.nextDouble() * Math.PI * 2, d = 1.4 + s.rand.nextDouble() * (march ? 1.6 : 0.8);
                Vec3 at = ground(s.level, a.add(Math.cos(an) * d, 0.5, Math.sin(an) * d));
                s.later(i % 3, () -> puff(mc, at.add(0, 0.1, 0), 1.0F, pal));
            }
            sparks(mc, s.rand, a.add(0, 1.0, 0), side(8, own, s.rand), 0.22, pal);
        });
        if (march) s.shake(e, 1.0F, 8);
    }

    // ---- 職の一覧に無いスキル(共通・レア・固有の残り。2026-11-26)

    /** 疾風突き: 踏み込みの突きの筋と細い螺旋、先に小さな閃光・火花・扇の上乗せ。 */
    static void lunge(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        Add add = addOf(pal);
        s.later(e, () -> {
            Vec3 mid = s.body(1.1), tip = mid.add(look.scale(3.2));
            MixRender.thrust(mid.add(look.scale(0.4)), tip.add(look.scale(0.5)), 0.24F, pal, 8);
            MixRender.helix(mid.add(look.scale(0.6)), look, lat, new Vec3(0, 1, 0), 0.35F, 2F, 2.4F, 0.26F, pal, 8, 1);
            flashAt(mc, tip, 0.7F, pal);
            sparks(mc, s.rand, tip, side(10, own, s.rand), 0.22, pal);
            if (add == Add.ROCK) chips(mc, s.rand, tip, side(5, own, s.rand), 0.2, look.scale(0.1), pal);
            else fanAdd(s, ground(s.level, s.body(0.5).add(look.scale(2.6))), look, lat, 0.8F, add, pal);
        });
        s.shake(e, 0.7F, 6);
    }

    /** 旋風斬・黄金の嵐: 腰の高さでひと回りする三日月(2 枚で一周)と、囲む上乗せ・火花。coins = 上から金のきらめきが降る。 */
    static void whirl(SkillShows.S s, boolean coins) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(3F, s.p.radius()), pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        Add add = addOf(pal);
        s.later(e - 1, () -> {
            Vec3 C = s.body(1.1);
            MixRender.arc(C, look, lat, r * 0.62F, -0.95F * pi, 0.05F * pi, 0.5F, pal, 7, 0);
            MixRender.arc(C, look, lat, r * 0.62F, 0.05F * pi, 1.05F * pi, 0.5F, pal, 7, 2);
        });
        s.later(e, () -> {
            Vec3 a = ground(s.level, s.body(0.5));
            sparks(mc, s.rand, a.add(0, 1.1, 0), side(14, own, s.rand), 0.3, pal);
            if (add == Add.ROCK) chips(mc, s.rand, a.add(0, 0.8, 0), side(8, own, s.rand), 0.28, Vec3.ZERO, pal);
            else ringAdd(s, a, r * 0.7, coins ? 8 : 6, 1.1F, 0, add, pal);
            if (coins) {
                int n = side(14, own, s.rand);
                for (int i = 0; i < n; i++) glints(mc, s.rand, a.add((s.rand.nextDouble() - 0.5) * r * 1.4, 2.2 + s.rand.nextDouble() * 1.6, (s.rand.nextDouble() - 0.5) * r * 1.4), 1, 0, new Vec3(0, -0.12, 0), pal);
            }
        });
        s.shake(e, coins ? 1.2F : 0.9F, 7);
    }

    /** 昇龍斬: 下から上への大きな三日月と、前に短く上る螺旋・上へ跳ねる破片と火花。 */
    static void rising(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        s.later(e - 1, () -> cut(s.body(1.0).add(look.scale(0.5)), look, lat, 1, 0.2F, 2.2F, -0.3F * pi, 0.65F * pi, 0.5F, pal, 8, 0));
        s.later(e, () -> {
            Vec3 g = ground(s.level, s.body(0.5).add(look.scale(1.8)));
            MixRender.helix(g.add(0, 0.1, 0), new Vec3(0, 1, 0), lat, look, 0.6F, 1.5F, 3.0F, 0.22F, pal, 9, 0);
            chips(mc, s.rand, g.add(0, 0.4, 0), side(8, own, s.rand), 0.2, new Vec3(0, 0.16, 0), pal);
            sparks(mc, s.rand, g.add(0, 1.2, 0), side(10, own, s.rand), 0.26, pal);
        });
        s.shake(e, 0.9F, 6);
    }

    /** 烈風剣: 振った所から前へ飛ぶ三日月 3 枚。 */
    static void swordWave(SkillShows.S s) {
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        s.later(e, () -> waveArcs(s.mc, s.rand, s.body(1.1), s.look(), 3F, pal));
        s.shake(e, 0.6F, 5);
    }

    /** 隠れ身: 足元から煙が立ち、きらめきを残して消える。 */
    static void vanish(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        s.later(e, () -> {
            Vec3 a = ground(s.level, s.body(0.5));
            puff(mc, a.add(0, 0.2, 0), 2.0F, pal);
            glints(mc, s.rand, a.add(0, 1.2, 0), side(5, own, s.rand), 1.2, new Vec3(0, 0.03, 0), pal);
        });
    }

    /** 鎖引き: 手元から見ている先へ細い筋が伸び、手元と先に火花(引かれた敵には当たりの演出)。 */
    static void chain(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        Vec3 look = s.look();
        s.later(e, () -> {
            Vec3 hand = s.body(1.2).add(look.scale(0.6));
            MixRender.thrust(hand, hand.add(look.scale(6.0)), 0.08F, pal, 8);
            sparks(mc, s.rand, hand, side(5, own, s.rand), 0.18, pal);
            chips(mc, s.rand, hand.add(look.scale(1.5)), side(4, own, s.rand), 0.14, look.scale(-0.1), pal);
        });
    }

    /** 溜めの間、砲口にきらめきが集まる(溜め砲。撃つ光線は見本帳の案: 2026-12-23)。 */
    static void charging(SkillShows.S s, int e) {
        int pal = PixelParticle.paletteOf(s.c);
        boolean own = s.mc.player != null && s.p.entity() == s.mc.player.getId();
        for (int t = 0; t < e; t += 3) s.later(t, () -> glints(s.mc, s.rand, bow(s), side(2, own, s.rand), 0.6, Vec3.ZERO, pal));
    }

    /** 溜め砲: 溜めの間は砲口にきらめきが集まり、溜め終わり(スキルの定義の長さ)に太い筋と巻く螺旋・閃光・煙。 */
    static void cannon(SkillShows.S s) {
        Minecraft mc = s.mc;
        int pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        SkillDef def = com.mmmo.skill.SkillDefs.of(s.p.skill());
        int e = def != null && def.extra().duration() > 0 ? def.extra().duration() : 20;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        for (int t = 0; t < e; t += 3) s.later(t, () -> glints(mc, s.rand, bow(s), side(2, own, s.rand), 0.6, Vec3.ZERO, pal));
        s.later(e, () -> {
            Vec3 b = bow(s);
            MixRender.thrust(b, b.add(look.scale(14)), 0.36F, pal, 9);
            MixRender.helix(b.add(look.scale(0.4)), look, lat, new Vec3(0, 1, 0), 0.5F, 4F, 12F, 0.3F, pal, 9, 1);
            flashAt(mc, b, 1.0F, pal);
            sparks(mc, s.rand, b, side(14, own, s.rand), 0.28, pal);
            puff(mc, ground(s.level, s.body(0.5)).add(0, 0.2, 0), 1.3F, PixelParticle.PHYS);
        });
        s.shake(e, 1.4F, 8);
    }

    /** 地割れ: 足元から前へ、属性の上乗せが順に走る(地面の輪の列の代わり)。 */
    static void fissure(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float len = Math.max(5F, s.p.radius());
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), a = ground(s.level, s.at(0, 0, 0)), mid = a.add(0, PIERCE_UP, 0);
        s.later(e, () -> {
            sparks(mc, s.rand, a.add(look.scale(0.8)).add(0, 0.2, 0), side(8, own, s.rand), 0.22, pal);
            chips(mc, s.rand, a.add(look.scale(0.8)).add(0, 0.1, 0), side(8, own, s.rand), 0.2, look.scale(0.1), PixelParticle.PHYS);
        });
        pathAdd(s, e, a, mid, look, lat, len + 1.8F, Math.round(len), 1.3F, addOf(pal), pal, own);
        s.shake(e, 1.0F, 8);
    }

    /** 空中二連斬り: 跳んで前を斬る三日月 → 少し後に、ひと回りの三日月と囲む上乗せ。 */
    static void aerial(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(2.5F, s.p.radius()), pi = (float) Math.PI;
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz);
        s.later(e, () -> {
            cut(s.body(1.1).add(look.scale(0.5)), look, lat, 1, 0.4F, 1.9F, 0.65F * pi, -0.25F * pi, 0.45F, pal, 7, 0);
            sparks(mc, s.rand, s.body(1.0).add(look.scale(1.5)), side(8, own, s.rand), 0.22, pal);
        });
        s.later(e + 6, () -> {
            Vec3 C = s.body(1.0), a = ground(s.level, s.body(0.5));
            MixRender.arc(C, look, lat, r * 0.62F, -0.95F * pi, 0.05F * pi, 0.45F, pal, 7, 0);
            MixRender.arc(C, look, lat, r * 0.62F, 0.05F * pi, 1.05F * pi, 0.45F, pal, 7, 2);
            ringAdd(s, a, r * 0.6, 5, 1.1F, 1, addOf(pal), pal);
            sparks(mc, s.rand, C, side(10, own, s.rand), 0.26, pal);
        });
        s.shake(e + 6, 0.9F, 6);
    }

    // ---- 流星槍(奥義)

    static void meteor(SkillShows.S s) {
        Minecraft mc = s.mc;
        int e = s.e(), pal = PixelParticle.paletteOf(s.c);
        boolean own = mc.player != null && s.p.entity() == mc.player.getId();
        float r = Math.max(5F, s.p.radius());
        Vec3 look = s.look(), lat = new Vec3(s.lx, 0, s.lz), up = new Vec3(0, 1, 0), feet = s.at(0, 0, 0);
        Vec3 center = ground(s.level, s.at(s.p.forward(), 0, 0)), C = center.add(0, 1.3, 0);
        Add add = addOf(pal);
        // 狙いの二突き: 短い筋と火花
        for (int t : new int[]{Math.max(0, e - 15), Math.max(0, e - 11)}) {
            s.later(t, () -> {
                Vec3 b = s.body(1.2).add(look.scale(0.8));
                MixRender.thrust(b, b.add(look.scale(2.4)), 0.22F, pal, 5);
                sparks(mc, s.rand, b.add(look.scale(2.4)), side(4, own, s.rand), 0.14, pal);
            });
        }
        // 予兆(地面の円は出さない): 属性の上乗せが、当たる範囲の中で小さく起きる
        int antic = Math.min(e, METEOR_ANTIC);
        for (int i = 0; i < antic; i += 2) {
            int k = i;
            s.later(e - antic + i, () -> {
                double an = s.rand.nextDouble() * Math.PI * 2, d = r * (0.25 + s.rand.nextDouble() * 0.6);
                Vec3 g = ground(s.level, center.add(Math.cos(an) * d, 0.5, Math.sin(an) * d));
                switch (add) {
                    case FLAME -> flame(mc, s.rand, g, false, 0.45F + k * 0.03F, 10, 0, pal);
                    case ROCK -> { chips(mc, s.rand, g.add(0, 0.1, 0), 1, 0.07, Vec3.ZERO, pal); if (k % 4 == 0) MixRender.spike(s.rand, g, 0.35F, 0.3F, new Vec3(s.rand.nextDouble() - 0.5, 1.6, s.rand.nextDouble() - 0.5), pal, antic - k + 6, 0, true); }
                    case BOLT -> bolt(s.rand, g.add(0, 0.05, 0), g.add((s.rand.nextDouble() - 0.5) * 2.2, 0.05, (s.rand.nextDouble() - 0.5) * 2.2), 3, 0.22, 0.04F, 0, 1, 0, pal);
                    case WIND -> MixRender.arc(g.add(0, 1.2, 0), lat, up, 0.5F, 0F, (float) Math.PI * 0.9F, 0.2F, pal, 4, 0);
                }
                glints(mc, s.rand, g.add(0, 0.3, 0), 1, 0.2, new Vec3(0, 0.05, 0), pal);
            });
        }
        s.later(e, () -> {
            // 発動: 長い突きの筋、向きの違う三日月 5 枚(1 tick ずつずれる)、上る螺旋
            if (own && ClientConfig.SKILL_FLASH.get()) ScreenFx.flash(MobFxClient.mix(s.c, 0xFFFFFF, 0.6F), 0.22F, 3);
            MixRender.thrust(feet.add(look.scale(0.6)).add(0, 1.2, 0), feet.add(look.scale(METEOR_LEN)).add(0, 1.2, 0), 0.36F, pal, 10);
            float pi = (float) Math.PI, R = Math.min(1.9F, r * 0.36F);
            MixRender.arc(C, lat, up, R, 0.08F * pi, 0.95F * pi, METEOR_ARC, pal, 10, 0);
            MixRender.arc(C, lat.scale(0.8).add(up.scale(0.3)).add(look.scale(0.5)), lat.scale(-0.3).add(up.scale(0.9)).add(look.scale(-0.1)), R * 0.85F, -0.2F * pi, 0.9F * pi, METEOR_ARC, pal, 10, 1);
            MixRender.arc(C, lat.scale(0.8).add(up.scale(-0.2)).add(look.scale(-0.55)), lat.scale(0.25).add(up.scale(0.95)), R * 1.08F, 0.05F * pi, 1.05F * pi, METEOR_ARC, pal, 10, 2);
            MixRender.arc(C, lat, look, R * 0.92F, -0.2F * pi, 1.1F * pi, METEOR_ARC, pal, 10, 3);
            MixRender.arc(C, lat.scale(0.5).add(up.scale(0.6)).add(look.scale(0.6)), lat.scale(-0.7).add(up.scale(0.7)), R * 0.7F, -0.3F * pi, 0.9F * pi, METEOR_ARC, pal, 10, 4);
            MixRender.helix(center.add(0, 0.1, 0), up, lat, look, 1.2F, 2F, 4.2F, 0.5F, pal, 12, 3);
            sparks(mc, s.rand, C, side(16, own, s.rand), 0.3, pal);
            // 属性の上乗せ(主役)
            double[][] spots = {{0, 0}, {-0.34, 0.2}, {0.32, -0.16}, {-0.12, -0.4}, {0.16, 0.42}, {-0.5, -0.1}, {0.52, 0.12}, {0.02, 0.24}, {-0.26, -0.26}};
            switch (add) {
                case FLAME -> { for (int i = 0; i < spots.length; i++) flame(mc, s.rand, ground(s.level, center.add(lat.scale(spots[i][0] * r)).add(look.scale(spots[i][1] * r)).add(0, 0.5, 0)), true, 0.85F + (i % 3) * 0.12F, 36 + (i % 3) * 3, i % 3, pal); }
                case ROCK -> {
                    for (int i = 0; i < 7; i++) {
                        Vec3 off = lat.scale(spots[i][0] * r).add(look.scale(spots[i][1] * r));
                        MixRender.spike(s.rand, ground(s.level, center.add(off).add(0, 0.5, 0)), i == 0 ? 4.2F : 2.2F + s.rand.nextFloat() * 1.4F, 0.7F + s.rand.nextFloat() * 0.3F, off.scale(0.12).add(0, 1, 0), pal, 36 + i % 3 * 3, i % 3, true);
                    }
                    chips(mc, s.rand, center.add(0, 0.5, 0), side(16, own, s.rand), 0.36, Vec3.ZERO, pal);
                }
                case BOLT -> {
                    for (int i = 0; i < 3; i++) {
                        Vec3 g = ground(s.level, center.add(lat.scale(spots[i][0] * r)).add(look.scale(spots[i][1] * r)).add(0, 0.5, 0));
                        int dl = i * 3;
                        bolt(s.rand, g.add((s.rand.nextDouble() - 0.5) * 3, METEOR_SKY, (s.rand.nextDouble() - 0.5) * 3), g, 10, 0.9, 0.09F, 3, 3, dl, pal);
                        for (int j = 0; j < 4; j++) {                 // 落ちた所から地面を這う短い稲妻
                            double an = s.rand.nextDouble() * Math.PI * 2, L = 1.4 + s.rand.nextDouble() * 1.6;
                            bolt(s.rand, g.add(0, 0.04, 0), g.add(Math.cos(an) * L, 0.04, Math.sin(an) * L), 4, 0.35, 0.05F, 0, 2, dl + 1, pal);
                        }
                        s.later(dl, () -> sparks(mc, s.rand, g.add(0, 0.3, 0), side(8, own, s.rand), 0.26, pal));   // later は今から数える
                    }
                }
                case WIND -> { for (int i = 0; i < 4; i++) MixRender.arc(C, lat.scale(Math.cos(i * 0.8)).add(look.scale(Math.sin(i * 0.8))), up, R * (0.6F + i * 0.12F), 0F, pi, METEOR_ARC * 0.8F, pal, 10, 5 + i); }
            }
        });
        s.later(e + 10, () -> {                                       // 余韻: ゆっくり落ちるきらめき
            int n = side(10, own, s.rand);
            for (int i = 0; i < n; i++) glints(mc, s.rand, C.add((s.rand.nextDouble() - 0.5) * r * 0.9, 1.4 + s.rand.nextDouble() * 1.6, (s.rand.nextDouble() - 0.5) * r * 0.9), 1, 0, new Vec3(0, -0.045, 0), pal);
        });
        s.shake(e, 2.0F, 12);
    }
}
