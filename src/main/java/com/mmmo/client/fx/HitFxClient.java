package com.mmmo.client.fx;

import com.mmmo.combat.hit.HitMaterial;
import com.mmmo.core.registry.ModItems;
import com.mmmo.mob.MmmoMob;
import net.minecraft.util.Mth;
import com.mmmo.combat.hit.HitFeelDef;
import com.mmmo.combat.hit.HitFxPayload;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitStop;
import com.mmmo.core.registry.ModParticles;
import com.mmmo.core.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 打撃演出のクライアント側。1回の命中で「閃光 → 衝撃の輪 → 火花 → 音 → ヒットストップ → カメラの揺れ」を重ねて出す。
 * 値は全部サーバーから届く定義(HitFeelDef)で決まる。ここで強さを決めない。
 */
public final class HitFxClient {

    /** カメラの揺れが届く距離(ブロック)。離れるほど弱くなる。当事者は常に最大。 */
    public static final double SHAKE_RANGE = 16.0;
    /** 火花の速さ(ブロック/tick)の下限と幅。 */
    public static final double SPARK_SPEED = 0.22, SPARK_SPEED_JITTER = 0.26;
    /** 火花が攻撃の向きへ寄る強さ(0 = 全方向、1 = ほぼ攻撃の向き)。 */
    public static final double SPARK_DIRECTED = 0.55;

    private HitFxClient() {}

    public static void play(HitFxPayload p) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        HitFeelDef def = p.def();
        Entity attacker = p.attacker() >= 0 ? level.getEntity(p.attacker()) : null;
        Entity target = level.getEntity(p.target());
        float r = (p.color() >> 16 & 0xFF) / 255F, g = (p.color() >> 8 & 0xFF) / 255F, b = (p.color() & 0xFF) / 255F;

        Weapon weapon = weaponOf(attacker, p.x(), p.y(), p.z());
        if (com.mmmo.core.config.ClientConfig.PIXEL_HIT_FX.get()) {
            // 武器を持った攻撃の当たりは案3(依頼者の決定 2026-11-25: まず槍、次に他の武器へ広げた)。
            // 武器 = 槍・剣と短剣と弓(BLADE)・杖で殴る(STAFF)・杖の弾(持ち主が居る ARCANE)。素手・敵の体当たり・持ち主の居ない当たりは前のまま
            boolean armed = weapon == Weapon.SPEAR || weapon == Weapon.BLADE || weapon == Weapon.STAFF
                    || weapon == Weapon.ARCANE && attacker instanceof net.minecraft.world.entity.LivingEntity;
            // 武器の通常攻撃とそのクリティカルは案1 の色の巡り(依頼者の決定 2026-11-26: 戦士から始めて、他の武器の通常攻撃にも)。
            // 近接の武器のスキルと必殺技の当たりは、前のドット調(素手の攻撃と同じ pixel)。依頼者の指示 2026-11-26「元々のエフェクトも復活させて、
            // スキルと必殺に使って」「それより前の拳の攻撃とかに使われてるエフェクト」。通常攻撃は combo が立つ。杖の弾(ARCANE)は通常とスキルを見分けられないので案3 のまま
            if (armed && p.combo()) MixFx.cycleHit(mc, level, p);
            else if (com.mmmo.client.fx.book.BookShows.covers(attacker)) MixFx.sparks(mc, level.random, new Vec3(p.x(), p.y(), p.z()), 4, 0.2, PixelParticle.paletteOf(p.color()));   // 見本帳のエフェクトが受け持つ当たり: 火花だけ(2026-12-23)
            else if (armed && weapon == Weapon.ARCANE) MixFx.hit(mc, level, p, attacker);
            else pixel(mc, level, p, attacker, weapon);
        }
        else visuals(mc, level, p, attacker, weapon, r, g, b);
        RandomSource rand = level.random;

        // 音は3つを重ねる: 段階の打撃音 + 武器の音(剣全般の刃の響き・槍の打ち合う音・杖で殴る音・こぶし・魔力のはじけ)+ 相手の材質の音(肉・スライム・硬い物)。音量は控えめ
        float pitch = def.pitch() + (rand.nextFloat() - 0.5F) * 0.08F;
        SoundEvent normalHit = com.mmmo.combat.hit.HitSounds.bladeHit(attacker, p.color());
        if (normalHit == null) normalHit = com.mmmo.combat.hit.HitSounds.onMonster(attacker, target);
        if (normalHit == null && p.combo() && attacker instanceof net.minecraft.world.entity.LivingEntity la)
            normalHit = com.mmmo.combat.hit.HitSounds.normalHit(la.getMainHandItem());
        if (normalHit != null) {
            // プレイヤーがモンスターに当てた音と、剣・短剣・槍の通常攻撃は手本の動画に似せた音(依頼者の決定 2026-11-26)
            float np = com.mmmo.combat.hit.HitSounds.NORMAL_PITCH + (rand.nextFloat() - 0.5F) * com.mmmo.combat.hit.HitSounds.NORMAL_PITCH_JITTER;
            level.playLocalSound(p.x(), p.y(), p.z(), normalHit, SoundSource.PLAYERS, com.mmmo.combat.hit.HitSounds.VOLUME, np, false);
        } else {
        level.playLocalSound(p.x(), p.y(), p.z(), sound(p.grade()), SoundSource.PLAYERS, def.volume(), pitch, false);
        SoundEvent weaponSound = switch (weapon) {
            case BLADE -> ModSounds.HIT_BLADE.get();
            case SPEAR -> ModSounds.HIT_SPEAR.get();
            case STAFF -> ModSounds.HIT_STAFF.get();
            case FIST -> ModSounds.HIT_FIST.get();
            case ARCANE -> ModSounds.HIT_ARCANE.get();
            case BODY -> null;
        };
        if (weaponSound != null) level.playLocalSound(p.x(), p.y(), p.z(), weaponSound, SoundSource.PLAYERS, def.volume() * LAYER_VOLUME, pitch, false);
        level.playLocalSound(p.x(), p.y(), p.z(), materialSound(target), SoundSource.PLAYERS, def.volume() * LAYER_VOLUME, pitch, false);
        }

        HitStop.start(attacker, def.stopTicks());   // 通常攻撃は 0 で届く(止めない)
        HitStop.start(target, def.stopTicks());
        HitFlash.start(target, Math.max(1, def.stopTicks()), def.shake());   // 白い光は止めない時も出す

        if (mc.player != null && def.shake() > 0F) {
            boolean involved = mc.player == attacker || mc.player == target;
            double falloff = involved ? 1.0 : Math.max(0.0, 1.0 - Math.sqrt(mc.player.distanceToSqr(p.x(), p.y(), p.z())) / SHAKE_RANGE);
            CameraShake.add((float) (def.shake() * falloff), def.shakeTicks());
        }
    }

    /** 通常攻撃と見本帳の技のほかの当たり(2026-12-26 から焼けて散る星と火花。前の花びら・棘・魔法陣の輪はやめた)。 */
    private static void pixel(Minecraft mc, ClientLevel level, HitFxPayload p, Entity attacker, Weapon weapon) {
        com.mmmo.client.fx.book.BookShows.impact(new Vec3(p.x(), p.y(), p.z()), attacker, p.grade().ordinal(), weapon == Weapon.BLADE || weapon == Weapon.SPEAR, p.color(), attacker == mc.player);
    }

    /** pos から下へ 4 ブロックまでの地面の上(無ければ null)。 */
    private static Vec3 ground(ClientLevel level, Vec3 pos) {
        net.minecraft.core.BlockPos.MutableBlockPos b = net.minecraft.core.BlockPos.containing(pos).mutable();
        for (int i = 0; i < 5; i++, b.move(0, -1, 0)) {
            if (level.getBlockState(b).isFaceSturdy(level, b, net.minecraft.core.Direction.UP)) return new Vec3(pos.x, b.getY() + 1.0, pos.z);
        }
        return null;
    }

    private static java.util.Optional<PixelParticle> px(Minecraft mc, ParticleOptions type, double x, double y, double z, double dx, double dy, double dz) {
        return mc.particleEngine.createParticle(type, x, y, z, dx, dy, dz) instanceof PixelParticle q ? java.util.Optional.of(q) : java.util.Optional.empty();
    }

    /** 前の演出(閃光・斬撃の筋・光の粒・風の筋・輪・火花)。 */
    private static void visuals(Minecraft mc, ClientLevel level, HitFxPayload p, Entity attacker, Weapon weapon, float r, float g, float b) {
        HitFeelDef def = p.def();
        // 閃光は白のまま(芯の光)、輪と火花に属性の色を掛ける
        spawn(mc, ModParticles.HIT_FLASH.get(), p.x(), p.y(), p.z(), def.flash(), 0, 0, 1F, 1F, 1F);
        // 斬撃の筋(刃の攻撃だけ): 斜めに一閃。強攻撃は少し大きく、必殺技は十字に2本
        RandomSource rand0 = level.random;
        if (weapon == Weapon.BLADE || weapon == Weapon.SPEAR) {
            float tilt = (rand0.nextBoolean() ? 1F : -1F) * (0.45F + rand0.nextFloat() * 0.5F);
            double size = def.flash() * SLASH_SIZE;
            spawn(mc, ModParticles.HIT_SLASH.get(), p.x(), p.y(), p.z(), size, tilt, 0, 1F, 1F, 1F);
            if (p.grade() == HitGrade.ULTIMATE) spawn(mc, ModParticles.HIT_SLASH.get(), p.x(), p.y(), p.z(), size, tilt + Mth.HALF_PI, 0, r, g, b);
            // 色の筋をもう 1 本重ねる(依頼者の指示 2026-11-16「当たりの見た目」)
            spawn(mc, ModParticles.HIT_SLASH.get(), p.x(), p.y(), p.z(), size * SLASH_SECOND, tilt * 0.6F, 0, r, g, b);
        }
        // 当たった所から外へ散る光の粒と、攻撃の向きへ抜ける風の筋(依頼者の指示 2026-11-16「当たりの見た目」)
        burst(mc, level, p, attacker, r, g, b);
        spawn(mc, ModParticles.HIT_RING.get(), p.x(), p.y(), p.z(), def.ring(), 0, 0, r, g, b);
        Vec3 dir = attacker != null ? new Vec3(p.x() - attacker.getX(), 0, p.z() - attacker.getZ()) : Vec3.ZERO;
        dir = dir.lengthSqr() > 1.0E-6 ? dir.normalize() : Vec3.ZERO;
        RandomSource rand = level.random;
        for (int i = 0; i < def.sparks(); i++) {
            Vec3 v = new Vec3(rand.nextGaussian(), rand.nextGaussian() * 0.8 + 0.35, rand.nextGaussian()).normalize()
                    .scale(1.0 - SPARK_DIRECTED).add(dir.scale(SPARK_DIRECTED)).normalize()
                    .scale(SPARK_SPEED + rand.nextDouble() * SPARK_SPEED_JITTER);
            spawn(mc, ModParticles.HIT_SPARK.get(), p.x(), p.y(), p.z(), v.x, v.y, v.z, r, g, b);
        }
    }

    /** 斬撃の筋の大きさ(閃光の大きさに掛ける)と、重ねる色の筋の大きさ(1 本目に掛ける)。 */
    public static final double SLASH_SIZE = 2.1, SLASH_SECOND = 0.8;
    /** 光の粒の数(段階ごと)と、風の筋の数。 */
    public static final int[] GLINTS = {6, 10, 16}, STREAKS = {3, 5, 8};

    private static void burst(Minecraft mc, ClientLevel level, HitFxPayload p, Entity attacker, float r, float g, float b) {
        int k = p.grade().ordinal();
        RandomSource rand = level.random;
        int color = (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
        int hot = MobFxClient.mix(color, 0xFFFFFF, 0.55F);
        for (int i = 0; i < GLINTS[k]; i++) {
            double a = rand.nextDouble() * Math.PI * 2, el = rand.nextDouble() * 1.4 - 0.4, v = 0.12 + rand.nextDouble() * 0.22 + k * 0.05;
            Particle q = mc.particleEngine.createParticle(ModParticles.FX_GLINT.get(), p.x(), p.y(), p.z(), Math.cos(a) * Math.cos(el) * v, Math.sin(el) * v, Math.sin(a) * Math.cos(el) * v);
            if (q instanceof FxParticle f) f.size(0.09F + k * 0.03F, 0.02F).life(7 + rand.nextInt(6)).drag(0.82F).grav(0.25F).alpha(1F, 0F, 0.6F).color(rand.nextBoolean() ? 0xFFFFFF : hot);
        }
        Vec3 dir = attacker != null ? new Vec3(p.x() - attacker.getX(), 0, p.z() - attacker.getZ()) : Vec3.ZERO;
        if (dir.lengthSqr() < 1.0E-6) return;
        dir = dir.normalize();
        for (int i = 0; i < STREAKS[k]; i++) {
            double v = 0.35 + rand.nextDouble() * 0.25 + k * 0.08;
            Vec3 d = dir.add(rand.nextGaussian() * 0.25, rand.nextGaussian() * 0.2, rand.nextGaussian() * 0.25).normalize().scale(v);
            Particle q = mc.particleEngine.createParticle(ModParticles.FX_STREAK.get(), p.x(), p.y(), p.z(), d.x, d.y, d.z);
            if (q instanceof FxParticle f) f.size(0.5F + k * 0.15F, 0.12F).life(5 + rand.nextInt(3)).drag(0.85F).alpha(0.9F, 0F, 0.5F).align(false).color(hot);
        }
    }
    /** 重ねる音(武器・材質)の音量(段階の打撃音に掛ける)。 */
    public static final float LAYER_VOLUME = 0.7F;

    /** 攻撃した側の武器の種類(重ねる音と斬撃の筋)。 */
    private enum Weapon { BLADE, SPEAR, STAFF, FIST, ARCANE, BODY }

    /** 杖で殴ったと見なす距離(攻撃した側から当たった所まで。これより遠い当たりは弾 = 魔力のはじけ)。 */
    public static final double STAFF_REACH = 4.5;

    private static Weapon weaponOf(Entity attacker, double x, double y, double z) {
        if (!(attacker instanceof net.minecraft.world.entity.LivingEntity living)) return Weapon.ARCANE;
        var item = living.getMainHandItem();
        // 杖: 近くの当たりは杖で殴った音、離れた当たり(弾)は魔力のはじけ
        if (com.mmmo.combat.weapon.WeaponItem.is(item, com.mmmo.combat.weapon.WeaponItem.Kind.STAFF))
            return attacker.distanceToSqr(x, y - attacker.getBbHeight() / 2, z) <= STAFF_REACH * STAFF_REACH ? Weapon.STAFF : Weapon.ARCANE;
        // 槍は専用の音(見た目の斬撃の筋は刃と同じ)
        if (com.mmmo.combat.weapon.WeaponItem.is(item, com.mmmo.combat.weapon.WeaponItem.Kind.SPEAR)) return Weapon.SPEAR;
        if (item.getItem() instanceof com.mmmo.combat.weapon.WeaponItem || item.is(net.minecraft.tags.ItemTags.SWORDS)) return Weapon.BLADE;
        // 素手のプレイヤーはこぶしの音(敵の体当たりや噛みつきは重ねる音なし)
        return attacker instanceof net.minecraft.world.entity.player.Player ? Weapon.FIST : Weapon.BODY;
    }

    private static SoundEvent materialSound(Entity target) {
        HitMaterial m = target instanceof MmmoMob mob ? mob.hitMaterial() : HitMaterial.FLESH;
        return switch (m) {
            case FLESH -> ModSounds.MAT_FLESH.get();
            case SLIME -> ModSounds.MAT_SLIME.get();
            case HARD -> ModSounds.MAT_HARD.get();
        };
    }

    private static SoundEvent sound(HitGrade grade) {
        return switch (grade) {
            case LIGHT -> ModSounds.HIT_LIGHT.get();
            case HEAVY -> ModSounds.HIT_HEAVY.get();
            case ULTIMATE -> ModSounds.HIT_ULTIMATE.get();
        };
    }

    private static void spawn(Minecraft mc, ParticleOptions type, double x, double y, double z, double dx, double dy, double dz, float r, float g, float b) {
        Particle particle = mc.particleEngine.createParticle(type, x, y, z, dx, dy, dz);
        if (particle != null) particle.setColor(r, g, b);
    }
}
