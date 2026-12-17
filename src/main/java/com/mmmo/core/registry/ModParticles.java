package com.mmmo.core.registry;

import com.mmmo.Mmmo;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * パーティクルの登録簿。見た目は client/fx、絵の一覧は assets/mmmo/particles/<名前>.json(tools/gen_hit_fx.py と tools/gen_mob_fx.py が作る)。
 * 足したら client/ClientSetup の onParticles にも足す(足し忘れると出した時に落ちる)。
 */
public final class ModParticles {

    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, Mmmo.MOD_ID);

    /** 打撃の閃光・衝撃の輪・火花。色と大きさは出す側(client/fx/HitFxClient)が決める。遠くからでも見える(true)。 */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> HIT_FLASH = PARTICLES.register("hit_flash", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> HIT_RING = PARTICLES.register("hit_ring", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> HIT_SPARK = PARTICLES.register("hit_spark", () -> new SimpleParticleType(true));
    /** 斬撃の筋(当たった所に一瞬走る切り口)。dx = 大きさ、dy = 傾き(ラジアン)。 */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> HIT_SLASH = PARTICLES.register("hit_slash", () -> new SimpleParticleType(true));
    /** ドット調の打撃の粒(client/fx/PixelParticle。絵は tools/gen_pixel_fx.py。依頼者の指示 2026-11-24)。花びら・棘・輪・地面の跡・かけら・斬撃。 */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PX_PETAL = PARTICLES.register("px_petal", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PX_SHARD = PARTICLES.register("px_shard", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PX_RING = PARTICLES.register("px_ring", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PX_SPLAT = PARTICLES.register("px_splat", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PX_CUBE = PARTICLES.register("px_cube", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PX_SLASH = PARTICLES.register("px_slash", () -> new SimpleParticleType(true));
    // 組み合わせのエフェクトの粒と炎(tools/gen_mix_fx.py)
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> MIX_GLINT = PARTICLES.register("mix_glint", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> MIX_SPARK = PARTICLES.register("mix_spark", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> MIX_PUFF = PARTICLES.register("mix_puff", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> MIX_SMOKE = PARTICLES.register("mix_smoke", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> MIX_ARC = PARTICLES.register("mix_arc", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> MIX_FLASH = PARTICLES.register("mix_flash", () -> new SimpleParticleType(true));
    /** 色の巡りの当たり(見本帳 第3版の案1。tools/gen_cycle_fx.py)。 */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> CYC_HIT = PARTICLES.register("cyc_hit", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> CYC_CRIT = PARTICLES.register("cyc_crit", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> CYC_RING = PARTICLES.register("cyc_ring", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FIRE_TALL = PARTICLES.register("fire_tall", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FIRE_SMALL = PARTICLES.register("fire_small", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FIRE_BURST = PARTICLES.register("fire_burst", () -> new SimpleParticleType(true));
    /** 死に際の灰(煙・舞う粒・地面の跡)。色と大きさは出す側(client/fx/DeathAshFx)が決める。 */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> ASH_SMOKE = PARTICLES.register("ash_smoke", () -> new SimpleParticleType(false));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> ASH_MOTE = PARTICLES.register("ash_mote", () -> new SimpleParticleType(false));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> ASH_STAIN = PARTICLES.register("ash_stain", () -> new SimpleParticleType(false));
    /** 敵の技のエフェクト(client/fx/FxParticle。絵は tools/gen_mob_fx.py)。色・大きさ・動きは出す側(client/fx/MobFxClient)が決める。 */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_MOTE = PARTICLES.register("fx_mote", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_PUFF = PARTICLES.register("fx_puff", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_CHUNK = PARTICLES.register("fx_chunk", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_DROP = PARTICLES.register("fx_drop", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_FLAME = PARTICLES.register("fx_flame", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_WIND = PARTICLES.register("fx_wind", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_GLINT = PARTICLES.register("fx_glint", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_SPORE = PARTICLES.register("fx_spore", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_STREAK = PARTICLES.register("fx_streak", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_RING = PARTICLES.register("fx_ring", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_CRACK = PARTICLES.register("fx_crack", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_SPLAT = PARTICLES.register("fx_splat", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_WEB = PARTICLES.register("fx_web", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_ARC = PARTICLES.register("fx_arc", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_SPIKE = PARTICLES.register("fx_spike", () -> new SimpleParticleType(true));
    // 氷(2026-11-25。レイドのボスの技)
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_CRYSTAL = PARTICLES.register("fx_crystal", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_SHARD = PARTICLES.register("fx_shard", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_FROST = PARTICLES.register("fx_frost", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_FLAKE = PARTICLES.register("fx_flake", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_BEAM = PARTICLES.register("fx_beam", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_HALO = PARTICLES.register("fx_halo", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_SNOW = PARTICLES.register("fx_snow", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_WAVE = PARTICLES.register("fx_wave", () -> new SimpleParticleType(true));
    // 炎と溶岩(2026-11-25。火口の竜の技)
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_FIRE = PARTICLES.register("fx_fire", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_EMBER = PARTICLES.register("fx_ember", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_LAVA = PARTICLES.register("fx_lava", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_BLOB = PARTICLES.register("fx_blob", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_FIREBALL = PARTICLES.register("fx_fireball", () -> new SimpleParticleType(true));
    // 金と封印(2026-11-25。願いの大器の巨像の技)
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_COIN = PARTICLES.register("fx_coin", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_SEAL = PARTICLES.register("fx_seal", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_STEPWELL = PARTICLES.register("fx_stepwell", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_EYE = PARTICLES.register("fx_eye", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_FEATHER = PARTICLES.register("fx_feather", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_METEOR = PARTICLES.register("fx_meteor", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_STARBURST = PARTICLES.register("fx_starburst", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_WARD = PARTICLES.register("fx_ward", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_PETAL = PARTICLES.register("fx_petal", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_GLYPH = PARTICLES.register("fx_glyph", () -> new SimpleParticleType(true));
    // 澱(2026-11-25。恨みの鯨の技)
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_VORTEX = PARTICLES.register("fx_vortex", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_GOUT = PARTICLES.register("fx_gout", () -> new SimpleParticleType(true));
    /** 灯蛾(2026-12-08。羽ばたく蛾。コマを繰り返す。絵は tools/gen_mob_fx.py の moth)。 */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FX_MOTH = PARTICLES.register("fx_moth", () -> new SimpleParticleType(true));

    private ModParticles() {}
}
