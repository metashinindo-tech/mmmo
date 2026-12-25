package com.mmmo.client;

import com.mmmo.Mmmo;
import com.mmmo.client.fx.AshParticle;
import com.mmmo.client.fx.HitParticle;
import com.mmmo.client.ui.hud.Hud;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModParticles;
import com.mmmo.client.mob.MmmoMobRenderer;
import com.mmmo.client.npc.NpcRenderer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** クライアント側だけの登録(描画・粒子・HUD)。サーバーでは読み込まれない(value = Dist.CLIENT)。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class ClientSetup {

    private ClientSetup() {}

    /** 粒子の見た目。ModParticles に足したら、ここにも足す(足し忘れると出した時に落ちる)。 */
    @SubscribeEvent
    public static void onParticles(RegisterParticleProvidersEvent event) {
        // 攻撃が当たった時のバニラの黒いハート(ダメージの粒子)は出さない(依頼者の指示 2026-11-13。命中の演出は自作の粒子)
        event.registerSpecial(net.minecraft.core.particles.ParticleTypes.DAMAGE_INDICATOR, (type, level, x, y, z, dx, dy, dz) -> null);
        event.registerSpriteSet(ModParticles.HIT_FLASH.get(), sprites -> new HitParticle.Provider(HitParticle.Kind.FLASH, sprites));
        event.registerSpriteSet(ModParticles.HIT_RING.get(), sprites -> new HitParticle.Provider(HitParticle.Kind.RING, sprites));
        event.registerSpriteSet(ModParticles.HIT_SPARK.get(), sprites -> new HitParticle.Provider(HitParticle.Kind.SPARK, sprites));
        event.registerSpriteSet(ModParticles.HIT_SLASH.get(), sprites -> new HitParticle.Provider(HitParticle.Kind.SLASH, sprites));
        event.registerSpriteSet(ModParticles.PX_PETAL.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.PETAL, sprites));
        event.registerSpriteSet(ModParticles.PX_SHARD.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.SHARD, sprites));
        event.registerSpriteSet(ModParticles.PX_RING.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.RING, sprites));
        event.registerSpriteSet(ModParticles.PX_SPLAT.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.SPLAT, sprites));
        event.registerSpriteSet(ModParticles.PX_CUBE.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.CUBE, sprites));
        event.registerSpriteSet(ModParticles.PX_SLASH.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.SLASH, sprites));
        event.registerSpriteSet(ModParticles.MIX_GLINT.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.MIX_GLINT, sprites));
        event.registerSpriteSet(ModParticles.MIX_SPARK.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.MIX_SPARK, sprites));
        event.registerSpriteSet(ModParticles.MIX_PUFF.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.MIX_PUFF, sprites));
        event.registerSpriteSet(ModParticles.MIX_SMOKE.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.MIX_SMOKE, sprites));
        event.registerSpriteSet(ModParticles.MIX_ARC.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.MIX_ARC, sprites));
        event.registerSpriteSet(ModParticles.MIX_FLASH.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.MIX_FLASH, sprites));
        event.registerSpriteSet(ModParticles.CYC_HIT.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.CYC_HIT, sprites));
        event.registerSpriteSet(ModParticles.CYC_CRIT.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.CYC_CRIT, sprites));
        event.registerSpriteSet(ModParticles.CYC_RING.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.CYC_RING, sprites));
        event.registerSpriteSet(ModParticles.FIRE_TALL.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.FIRE_TALL, sprites));
        event.registerSpriteSet(ModParticles.FIRE_SMALL.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.FIRE_SMALL, sprites));
        event.registerSpriteSet(ModParticles.FIRE_BURST.get(), sprites -> new com.mmmo.client.fx.PixelParticle.Provider(com.mmmo.client.fx.PixelParticle.Shape.FIRE_BURST, sprites));
        event.registerSpriteSet(ModParticles.ASH_SMOKE.get(), sprites -> new AshParticle.Provider(AshParticle.Kind.SMOKE, sprites));
        event.registerSpriteSet(ModParticles.ASH_MOTE.get(), sprites -> new AshParticle.Provider(AshParticle.Kind.MOTE, sprites));
        event.registerSpriteSet(ModParticles.ASH_STAIN.get(), sprites -> new AshParticle.Provider(AshParticle.Kind.STAIN, sprites));
        event.registerSpriteSet(ModParticles.FX_MOTE.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.MOTE, sprites));
        event.registerSpriteSet(ModParticles.FX_PUFF.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.PUFF, sprites));
        event.registerSpriteSet(ModParticles.FX_CHUNK.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.CHUNK, sprites));
        event.registerSpriteSet(ModParticles.FX_DROP.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.DROP, sprites));
        event.registerSpriteSet(ModParticles.FX_FLAME.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.FLAME, sprites));
        event.registerSpriteSet(ModParticles.FX_WIND.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.WIND, sprites));
        event.registerSpriteSet(ModParticles.FX_GLINT.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.GLINT, sprites));
        event.registerSpriteSet(ModParticles.FX_SPORE.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.SPORE, sprites));
        event.registerSpriteSet(ModParticles.FX_STREAK.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.STREAK, sprites));
        event.registerSpriteSet(ModParticles.FX_RING.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.RING, sprites));
        event.registerSpriteSet(ModParticles.FX_CRACK.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.CRACK, sprites));
        event.registerSpriteSet(ModParticles.FX_SPLAT.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.SPLAT, sprites));
        event.registerSpriteSet(ModParticles.FX_WEB.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.WEB, sprites));
        event.registerSpriteSet(ModParticles.FX_ARC.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.ARC, sprites));
        event.registerSpriteSet(ModParticles.FX_SPIKE.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.SPIKE, sprites));
        event.registerSpriteSet(ModParticles.FX_CRYSTAL.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.CRYSTAL, sprites));
        event.registerSpriteSet(ModParticles.FX_SHARD.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.SHARD, sprites));
        event.registerSpriteSet(ModParticles.FX_FROST.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.FROST, sprites));
        event.registerSpriteSet(ModParticles.FX_FLAKE.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.FLAKE, sprites));
        event.registerSpriteSet(ModParticles.FX_BEAM.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.BEAM, sprites));
        event.registerSpriteSet(ModParticles.FX_HALO.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.HALO, sprites));
        event.registerSpriteSet(ModParticles.FX_SNOW.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.SNOW, sprites));
        event.registerSpriteSet(ModParticles.FX_WAVE.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.WAVE, sprites));
        event.registerSpriteSet(ModParticles.FX_FIRE.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.FIRE, sprites));
        event.registerSpriteSet(ModParticles.FX_EMBER.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.EMBER, sprites));
        event.registerSpriteSet(ModParticles.FX_LAVA.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.LAVA, sprites));
        event.registerSpriteSet(ModParticles.FX_BLOB.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.BLOB, sprites));
        event.registerSpriteSet(ModParticles.FX_FIREBALL.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.FIREBALL, sprites));
        event.registerSpriteSet(ModParticles.FX_COIN.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.COIN, sprites));
        event.registerSpriteSet(ModParticles.FX_SEAL.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.SEAL, sprites));
        event.registerSpriteSet(ModParticles.FX_STEPWELL.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.STEPWELL, sprites));
        event.registerSpriteSet(ModParticles.FX_EYE.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.EYE, sprites));
        event.registerSpriteSet(ModParticles.FX_FEATHER.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.FEATHER, sprites));
        event.registerSpriteSet(ModParticles.FX_WARD.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.WARD, sprites));
        event.registerSpriteSet(ModParticles.FX_PETAL.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.PETAL, sprites));
        event.registerSpriteSet(ModParticles.FX_GLYPH.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.GLYPH, sprites));
        event.registerSpriteSet(ModParticles.FX_METEOR.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.METEOR, sprites));
        event.registerSpriteSet(ModParticles.FX_STARBURST.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.STARBURST, sprites));
        event.registerSpriteSet(ModParticles.FX_VORTEX.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.VORTEX, sprites));
        event.registerSpriteSet(ModParticles.FX_GOUT.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.GOUT, sprites));
        event.registerSpriteSet(ModParticles.FX_MOTH.get(), sprites -> new com.mmmo.client.fx.FxParticle.Provider(com.mmmo.client.fx.FxParticle.Kind.MOTH, sprites));
    }

    /** 単独で読む模型(召喚士の結晶と盾の OBJ。tools/gen_summon_models.py)。 */
    @SubscribeEvent
    public static void onAdditionalModels(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) {
        for (net.minecraft.client.resources.model.ModelResourceLocation m : com.mmmo.client.fx.FloatingSummonRenderer.MODELS) event.register(m);
        for (net.minecraft.client.resources.model.ModelResourceLocation m : com.mmmo.client.fx.GiantFistRenderer.MODELS) event.register(m);   // 巨き拳(tools/gen_fist_model.py)
        for (net.minecraft.client.resources.model.ModelResourceLocation m : com.mmmo.client.fx.MagiGlow.models()) event.register(m);   // 魔装の刃の脈打つ光(tools/gen_magi_blade.py)
    }

    /** 装備の OBJ を描く時に焼く読み込み手(client/model/LazyObj)。 */
    @SubscribeEvent
    public static void onGeometryLoaders(net.neoforged.neoforge.client.event.ModelEvent.RegisterGeometryLoaders event) {
        event.register(com.mmmo.client.model.LazyObj.ID, com.mmmo.client.model.LazyObj.INSTANCE);
    }

    /** 模型を焼き直したら、前に焼いた装備の模型を捨てる。 */
    @SubscribeEvent
    public static void onModelsBaked(net.neoforged.neoforge.client.event.ModelEvent.BakingCompleted event) {
        com.mmmo.client.model.LazyObj.clear();
    }

    /** 自作の形(召喚型の手)。 */
    @SubscribeEvent
    public static void onLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
    }

    /** 実体の描画。ModEntityTypes に足したら、ここにも足す(足し忘れると出た時に落ちる)。 */
    @SubscribeEvent
    public static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntityTypes.MAGIC_BOLT.get(), com.mmmo.client.fx.MagicBoltRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.THROWN_BLADE.get(), com.mmmo.client.fx.BladeMarkerRenderer::new);   // 投刃士の落ちた刃(2026-11-27)
        event.registerEntityRenderer(ModEntityTypes.THROWN_BREW.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.LAKE_MAW.get(), com.mmmo.client.fx.LakeMawRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.FERRY_BOAT.get(), com.mmmo.client.fx.FerryBoatRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.PUPPET_GUARD.get(), ctx -> new com.mmmo.client.fx.PuppetRenderer(ctx, com.mmmo.skill.puppet.Puppet.GUARD));
        event.registerEntityRenderer(ModEntityTypes.PUPPET_MAGE.get(), ctx -> new com.mmmo.client.fx.PuppetRenderer(ctx, com.mmmo.skill.puppet.Puppet.MAGE));
        event.registerEntityRenderer(ModEntityTypes.MEADOW_SLIME.get(), ctx -> new MmmoMobRenderer<>(ctx, "meadow_slime", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.PLAINS_WOLF.get(), ctx -> new MmmoMobRenderer<>(ctx, "plains_wolf", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.HORNED_BOAR.get(), ctx -> new MmmoMobRenderer<>(ctx, "horned_boar", 1.0F, 0.7F));
        event.registerEntityRenderer(ModEntityTypes.GOBLIN.get(), ctx -> new MmmoMobRenderer<>(ctx, "goblin", 1.0F, 0.4F));
        event.registerEntityRenderer(ModEntityTypes.GALE_WARDEN.get(), ctx -> new MmmoMobRenderer<>(ctx, "gale_warden", 1.0F, 1.2F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.MOSS_WOLF.get(), ctx -> new MmmoMobRenderer<>(ctx, "moss_wolf", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.HORNED_DEER.get(), ctx -> new MmmoMobRenderer<>(ctx, "horned_deer", 1.0F, 0.6F));
        event.registerEntityRenderer(ModEntityTypes.THORN_SPIDER.get(), ctx -> new MmmoMobRenderer<>(ctx, "thorn_spider", 1.0F, 0.6F));
        event.registerEntityRenderer(ModEntityTypes.SPORE_FUNGUS.get(), ctx -> new MmmoMobRenderer<>(ctx, "spore_fungus", 1.0F, 0.4F));
        event.registerEntityRenderer(ModEntityTypes.WISP.get(), ctx -> new MmmoMobRenderer<>(ctx, "wisp", 1.0F, 0.3F));
        event.registerEntityRenderer(ModEntityTypes.HOLLOW_MAN.get(), ctx -> new MmmoMobRenderer<>(ctx, "hollow_man", 1.0F, 0.4F));
        event.registerEntityRenderer(ModEntityTypes.SAPLING_SENTINEL.get(), ctx -> new MmmoMobRenderer<>(ctx, "sapling_sentinel", 1.0F, 1.0F));
        event.registerEntityRenderer(ModEntityTypes.QUEEN_SPIDER.get(), ctx -> new MmmoMobRenderer<>(ctx, "queen_spider", 1.0F, 1.2F));
        // 場所ごとの変種(2026-12-24)
        event.registerEntityRenderer(ModEntityTypes.WIND_WOLF.get(), ctx -> new MmmoMobRenderer<>(ctx, "wind_wolf", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.WHEAT_WOLF.get(), ctx -> new MmmoMobRenderer<>(ctx, "wheat_wolf", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.SCRAP_BOAR.get(), ctx -> new MmmoMobRenderer<>(ctx, "scrap_boar", 1.0F, 0.7F));
        event.registerEntityRenderer(ModEntityTypes.HIVE_BOAR.get(), ctx -> new MmmoMobRenderer<>(ctx, "hive_boar", 1.0F, 0.7F));
        event.registerEntityRenderer(ModEntityTypes.LAKE_WOLF.get(), ctx -> new MmmoMobRenderer<>(ctx, "lake_wolf", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.MINE_WOLF.get(), ctx -> new MmmoMobRenderer<>(ctx, "mine_wolf", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.JAR_BANDIT.get(), ctx -> {
            MmmoMobRenderer<com.mmmo.mob.kinds.JarBandit> r = new MmmoMobRenderer<>(ctx, "jar_bandit", 1.0F, 0.4F);
            r.addRenderLayer(new com.mmmo.client.mob.HeldItemLayer<>(r, "sword", net.minecraft.resources.ResourceLocation.withDefaultNamespace("iron_sword"), 1.0F));
            return r;
        });
        event.registerEntityRenderer(ModEntityTypes.HOURGLASS_BANDIT.get(), ctx -> {
            MmmoMobRenderer<com.mmmo.mob.kinds.HourglassBandit> r = new MmmoMobRenderer<>(ctx, "hourglass_bandit", 1.0F, 0.4F);
            r.addRenderLayer(new com.mmmo.client.mob.HeldItemLayer<>(r, "sword", net.minecraft.resources.ResourceLocation.withDefaultNamespace("golden_sword"), 1.0F));
            return r;
        });
        event.registerEntityRenderer(ModEntityTypes.MESA_JACKAL.get(), ctx -> new MmmoMobRenderer<>(ctx, "mesa_jackal", 1.0F, 1.0F));
        event.registerEntityRenderer(ModEntityTypes.BOLT_JACKAL.get(), ctx -> new MmmoMobRenderer<>(ctx, "bolt_jackal", 1.0F, 1.0F));
        // カルム荒野(P4)
        event.registerEntityRenderer(ModEntityTypes.SAND_SWIMMER.get(), ctx -> new MmmoMobRenderer<>(ctx, "sand_swimmer", 1.0F, 1.2F));
        event.registerEntityRenderer(ModEntityTypes.SALT_SCORPION.get(), ctx -> new MmmoMobRenderer<>(ctx, "salt_scorpion", 1.0F, 1.2F));
        event.registerEntityRenderer(ModEntityTypes.COIN_JACKAL.get(), ctx -> new MmmoMobRenderer<>(ctx, "coin_jackal", 1.0F, 1.0F));
        event.registerEntityRenderer(ModEntityTypes.BANDIT.get(), ctx -> {
            MmmoMobRenderer<com.mmmo.mob.kinds.Bandit> r = new MmmoMobRenderer<>(ctx, "bandit", 1.0F, 0.4F);
            r.addRenderLayer(new com.mmmo.client.mob.HeldItemLayer<>(r, "sword", net.minecraft.resources.ResourceLocation.withDefaultNamespace("iron_sword"), 1.0F));
            return r;
        });
        event.registerEntityRenderer(ModEntityTypes.DUST_WRAITH.get(), ctx -> new MmmoMobRenderer<>(ctx, "dust_wraith", 1.0F, 0.6F));
        event.registerEntityRenderer(ModEntityTypes.FIST_TWIN.get(), com.mmmo.client.mob.FistTwinRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.URN_GUARD.get(), ctx -> new MmmoMobRenderer<>(ctx, "urn_guard", 1.0F, 2.0F));
        event.registerEntityRenderer(ModEntityTypes.BANDIT_CHIEF.get(), ctx -> {
            MmmoMobRenderer<com.mmmo.mob.kinds.BanditChief> r = new MmmoMobRenderer<>(ctx, "bandit_chief", 1.0F, 0.6F);
            r.addRenderLayer(new com.mmmo.client.mob.HeldItemLayer<>(r, "sword", net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("epicfight", "iron_longsword"), 1.6F));
            return r;
        });
        event.registerEntityRenderer(ModEntityTypes.GREAT_SALT_SCORPION.get(), ctx -> new MmmoMobRenderer<>(ctx, "great_salt_scorpion", 1.0F, 2.4F));
        event.registerEntityRenderer(ModEntityTypes.BANDIT_LORD.get(), ctx -> {
            MmmoMobRenderer<com.mmmo.mob.kinds.BanditLord> r = new MmmoMobRenderer<>(ctx, "bandit_lord", 1.0F, 1.0F);
            float k = (float) com.mmmo.mob.kinds.BanditLord.S;
            r.addRenderLayer(new com.mmmo.client.mob.HeldItemLayer<>(r, "sword", net.minecraft.resources.ResourceLocation.withDefaultNamespace("golden_sword"), k));
            r.addRenderLayer(new com.mmmo.client.mob.HeldItemLayer<>(r, "sword_l", net.minecraft.resources.ResourceLocation.withDefaultNamespace("iron_sword"), k));
            return r;
        });
        event.registerEntityRenderer(ModEntityTypes.VESSEL_COLOSSUS.get(), ctx -> new MmmoMobRenderer<>(ctx, "vessel_colossus", 1.0F, 3.0F));
        event.registerEntityRenderer(ModEntityTypes.SAND_SERPENT.get(), ctx -> new MmmoMobRenderer<>(ctx, "sand_serpent", 1.0F, 2.0F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.GOLD_LION.get(), ctx -> new MmmoMobRenderer<>(ctx, "gold_lion", 1.0F, 1.3F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.MIRAGE_QUEEN.get(), ctx -> new MmmoMobRenderer<>(ctx, "mirage_queen", 1.0F, 1.2F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.MOTH_SWARM.get(), ctx -> new MmmoMobRenderer<>(ctx, new com.mmmo.client.mob.MothSwarmModel(), 1.0F, 0F));
        event.registerEntityRenderer(ModEntityTypes.CRYSTAL_MOLE.get(), ctx -> new MmmoMobRenderer<>(ctx, "crystal_mole", 1.0F, 1.2F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.ROOTBOUND_BEAR.get(), ctx -> new MmmoMobRenderer<>(ctx, "rootbound_bear", 1.0F, 1.0F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.TILE_PANGOLIN.get(), ctx -> new MmmoMobRenderer<>(ctx, "tile_pangolin", 1.0F, 1.1F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.SOUL_CROCODILE.get(), ctx -> new MmmoMobRenderer<>(ctx, "soul_crocodile", 1.0F, 1.2F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.BRONZE_VULTURE.get(), ctx -> new MmmoMobRenderer<>(ctx, "bronze_vulture", 1.0F, 1.4F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.FROST_KOI.get(), ctx -> new MmmoMobRenderer<>(ctx, "frost_koi", 1.0F, 1.6F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.WISP_SHROUD.get(), ctx -> new MmmoMobRenderer<>(ctx, "wisp_shroud", 1.0F, 1.2F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.CANOPY_WEAVER.get(), ctx -> new MmmoMobRenderer<>(ctx, "canopy_weaver", 1.0F, 1.8F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.SKY_WARDEN.get(), ctx -> new MmmoMobRenderer<>(ctx, "sky_warden", 1.0F, 1.4F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.ASH_BONE_GUARD.get(), ctx -> new MmmoMobRenderer<>(ctx, "ash_bone_guard", 1.0F, 0.6F));
        event.registerEntityRenderer(ModEntityTypes.PAGE_SCRIBE.get(), ctx -> new MmmoMobRenderer<>(ctx, "page_scribe", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.COIN_BONE_HOUND.get(), ctx -> new MmmoMobRenderer<>(ctx, "coin_bone_hound", 1.0F, 0.8F));
        event.registerEntityRenderer(ModEntityTypes.SUNKEN_ASH_KING.get(), ctx -> new MmmoMobRenderer<>(ctx, new com.mmmo.client.mob.SunkenAshKingModel(), 2.5F, 4.5F));   // 描画の倍率は tools/gen_mobs.py の ASH_KING_K
        event.registerEntityRenderer(ModEntityTypes.ROLLING_STONE.get(), ctx -> new MmmoMobRenderer<>(ctx, "rolling_stone", 0.8F, 0.4F));
        event.registerEntityRenderer(ModEntityTypes.FLOWER_PIXIE.get(), ctx -> new MmmoMobRenderer<>(ctx, "flower_pixie", 0.65F, 0.2F));
        event.registerEntityRenderer(ModEntityTypes.MANDRAGORA.get(), ctx -> new MmmoMobRenderer<>(ctx, "mandragora", 0.6F, 0.21F));
        event.registerEntityRenderer(ModEntityTypes.CHEST_MIMIC.get(), ctx -> new MmmoMobRenderer<>(ctx, "chest_mimic", 0.75F, 0.45F));
        event.registerEntityRenderer(ModEntityTypes.DRYAD.get(), ctx -> new MmmoMobRenderer<>(ctx, "dryad", 0.85F, 0.3F));
        event.registerEntityRenderer(ModEntityTypes.CENTAUR_ARCHER.get(), ctx -> new MmmoMobRenderer<>(ctx, "centaur_archer", 1.2F, 0.66F));
        event.registerEntityRenderer(ModEntityTypes.BLACK_UNICORN.get(), ctx -> new MmmoMobRenderer<>(ctx, "black_unicorn", 0.85F, 0.51F));
        event.registerEntityRenderer(ModEntityTypes.LAMP_DJINN.get(), ctx -> new MmmoMobRenderer<>(ctx, "lamp_djinn", 0.95F, 0.47F));
        event.registerEntityRenderer(ModEntityTypes.GLASS_GOLEM.get(), ctx -> new MmmoMobRenderer<>(ctx, "glass_golem", 1.2F, 0.72F));
        event.registerEntityRenderer(ModEntityTypes.LAMIA.get(), ctx -> new MmmoMobRenderer<>(ctx, "lamia", 1.15F, 0.57F));
        event.registerEntityRenderer(ModEntityTypes.MANTICORE.get(), ctx -> new MmmoMobRenderer<>(ctx, "manticore", 1.35F, 0.94F));
        event.registerEntityRenderer(ModEntityTypes.RIME_ELEMENTAL.get(), ctx -> new MmmoMobRenderer<>(ctx, "rime_elemental", 1.2F, 0.6F));
        event.registerEntityRenderer(ModEntityTypes.BLIZZARD_HARPY.get(), ctx -> new MmmoMobRenderer<>(ctx, "blizzard_harpy", 0.9F, 0.41F));
        event.registerEntityRenderer(ModEntityTypes.GRIFFON.get(), ctx -> new MmmoMobRenderer<>(ctx, "griffon", 1.4F, 1.05F));
        event.registerEntityRenderer(ModEntityTypes.FROST_GIANT.get(), ctx -> new MmmoMobRenderer<>(ctx, "frost_giant", 1.45F, 1.16F));
        event.registerEntityRenderer(ModEntityTypes.MIRE_TROLL.get(), ctx -> new MmmoMobRenderer<>(ctx, "mire_troll", 1.45F, 1.01F));
        event.registerEntityRenderer(ModEntityTypes.BANSHEE.get(), ctx -> new MmmoMobRenderer<>(ctx, "banshee", 1.7F, 0.68F));
        event.registerEntityRenderer(ModEntityTypes.MIRE_LICH.get(), ctx -> new MmmoMobRenderer<>(ctx, "mire_lich", 1.05F, 0.47F));
        event.registerEntityRenderer(ModEntityTypes.MIRE_HYDRA.get(), ctx -> new MmmoMobRenderer<>(ctx, "mire_hydra", 1.5F, 1.35F));
        event.registerEntityRenderer(ModEntityTypes.ASH_IFRIT.get(), ctx -> new MmmoMobRenderer<>(ctx, "ash_ifrit", 1.0F, 0.55F));
        event.registerEntityRenderer(ModEntityTypes.OBSIDIAN_GARGOYLE.get(), ctx -> new MmmoMobRenderer<>(ctx, "obsidian_gargoyle", 0.85F, 0.42F));
        event.registerEntityRenderer(ModEntityTypes.CHIMERA.get(), ctx -> new MmmoMobRenderer<>(ctx, "chimera", 1.35F, 1.08F));
        event.registerEntityRenderer(ModEntityTypes.GLACIER_MAMMOTH.get(), ctx -> new MmmoMobRenderer<>(ctx, "glacier_mammoth", 1.0F, 1.3F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.SHADOW_PUPPET.get(), com.mmmo.client.mob.ShadowPuppetRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.ASH_PHOENIX.get(), ctx -> new MmmoMobRenderer<>(ctx, new com.mmmo.client.mob.AshPhoenixModel(), 1.0F, 1.2F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.CRATER_DRAGON.get(), ctx -> new MmmoMobRenderer<>(ctx, new com.mmmo.client.mob.CraterDragonModel(), 2.8F, 6.0F));   // 描画の倍率は tools/dragon/gen_crater_dragon.py の SCALE
        event.registerEntityRenderer(ModEntityTypes.ASH_PAGE.get(), ctx -> new MmmoMobRenderer<>(ctx, "ash_page", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.MASK_OWL.get(), com.mmmo.client.mob.MaskOwlRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.STAR_RAM.get(), ctx -> new MmmoMobRenderer<>(ctx, "star_ram", 1.0F, 1.2F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.STAR_CRYSTAL.get(), com.mmmo.client.fx.StarCrystalRenderer::new);
        for (var k : com.mmmo.fishing.LordFish.Kind.values()) event.registerEntityRenderer(ModEntityTypes.lordFish(k), ctx -> new com.mmmo.client.mob.LordFishRenderer(ctx, k));   // 主の魚(2026-12-13)
        event.registerEntityRenderer(ModEntityTypes.METEOR.get(), com.mmmo.client.fx.MeteorRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.ICE_PROP.get(), com.mmmo.client.fx.IcePropRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.ASH_KING_HAND.get(), com.mmmo.client.fx.KingHandRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.ORCHESTRA_CONDUCTOR.get(), ctx -> new MmmoMobRenderer<>(ctx, new com.mmmo.client.mob.OrchestraConductorModel(), 1.0F, 0.8F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.ORCHESTRA_VIOLIN.get(), ctx -> new MmmoMobRenderer<>(ctx, "orchestra_violin", 1.0F, 0.6F));
        event.registerEntityRenderer(ModEntityTypes.ORCHESTRA_HORN.get(), ctx -> new MmmoMobRenderer<>(ctx, "orchestra_horn", 1.0F, 0.6F));
        event.registerEntityRenderer(ModEntityTypes.ORCHESTRA_HARP.get(), ctx -> new MmmoMobRenderer<>(ctx, "orchestra_harp", 1.0F, 0.6F));
        // 首なしの槍騎士 3 体と馬(2026-11-25)
        event.registerEntityRenderer(ModEntityTypes.WANDER_KNIGHT.get(), ctx -> new com.mmmo.client.mob.LancerRenderer<>(ctx, com.mmmo.mob.kinds.WanderKnight.ID, 0.9F));
        event.registerEntityRenderer(ModEntityTypes.MIST_RIDER.get(), ctx -> new com.mmmo.client.mob.LancerRenderer<>(ctx, com.mmmo.mob.kinds.MistRider.ID, 0.9F * (float) com.mmmo.mob.kinds.MistRider.K));
        event.registerEntityRenderer(ModEntityTypes.ASH_LANCER.get(), ctx -> new com.mmmo.client.mob.LancerRenderer<>(ctx, com.mmmo.mob.kinds.AshLancer.ID, 0.9F * (float) com.mmmo.mob.kinds.AshLancer.K));
        event.registerEntityRenderer(ModEntityTypes.KNIGHT_STEED.get(), com.mmmo.client.mob.KnightSteedRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.TAX_COLLECTOR.get(), ctx -> new MmmoMobRenderer<>(ctx, new com.mmmo.client.mob.TaxCollectorModel(), 1.0F, 0.8F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.CANDLESTAND.get(), com.mmmo.client.fx.CandlestandRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.COIN_SCARAB.get(), ctx -> new MmmoMobRenderer<>(ctx, "coin_scarab", 1.0F, 1.0F));
        event.registerEntityRenderer(ModEntityTypes.MIRAGE_FOX.get(), ctx -> new MmmoMobRenderer<>(ctx, "mirage_fox", 1.0F, 0.8F));
        event.registerEntityRenderer(ModEntityTypes.FIRE_VULTURE.get(), ctx -> new MmmoMobRenderer<>(ctx, "fire_vulture", 1.0F, 0.9F));
        event.registerEntityRenderer(ModEntityTypes.BLIGHTED_SPIRIT.get(), ctx -> new MmmoMobRenderer<>(ctx, "blighted_spirit", 1.0F, 1.6F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.MOSS_WOLF_KING.get(), ctx -> new MmmoMobRenderer<>(ctx, "moss_wolf_king", 1.0F, 1.2F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.WALKING_ANCIENT.get(), ctx -> new MmmoMobRenderer<>(ctx, "walking_ancient", 1.0F, 1.6F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.HORN_BEETLE.get(), ctx -> new MmmoMobRenderer<>(ctx, "horn_beetle", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.SCARECROW.get(), ctx -> new MmmoMobRenderer<>(ctx, "scarecrow", 1.0F, 0.4F));
        event.registerEntityRenderer(ModEntityTypes.GOBLIN_WARLORD.get(), ctx -> new MmmoMobRenderer<>(ctx, "goblin_warlord", 1.0F, 0.6F));
        event.registerEntityRenderer(ModEntityTypes.FLOWER_BEE.get(), ctx -> new MmmoMobRenderer<>(ctx, "flower_bee", 1.0F, 0.3F));
        event.registerEntityRenderer(ModEntityTypes.GOLDEN_CHICKEN.get(), ctx -> new MmmoMobRenderer<>(ctx, "golden_chicken", 1.0F, 0.35F));
        event.registerEntityRenderer(ModEntityTypes.CRYSTAL_BISON.get(), ctx -> new MmmoMobRenderer<>(ctx, "crystal_bison", 1.0F, 1.0F));
        event.registerEntityRenderer(ModEntityTypes.PLAINS_WOLF_LORD.get(), ctx -> new MmmoMobRenderer<>(ctx, "plains_wolf_lord", 1.0F, 1.0F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.HORNED_BOAR_LORD.get(), ctx -> new MmmoMobRenderer<>(ctx, "horned_boar_lord", 1.0F, 1.4F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.MEADOW_SLIME_LORD.get(), ctx -> new MmmoMobRenderer<>(ctx, "meadow_slime_lord", 1.0F, 1.3F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.GOBLIN_CHIEF.get(), ctx -> new MmmoMobRenderer<>(ctx, "goblin_chief", 1.0F, 0.9F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.BEETLE_QUEEN.get(), ctx -> new MmmoMobRenderer<>(ctx, "beetle_queen", 1.0F, 1.3F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.FROST_WOLF.get(), ctx -> new MmmoMobRenderer<>(ctx, "frost_wolf", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.ICE_IBEX.get(), ctx -> new MmmoMobRenderer<>(ctx, "ice_ibex", 1.0F, 0.6F));
        event.registerEntityRenderer(ModEntityTypes.SNOW_LEOPARD.get(), ctx -> new MmmoMobRenderer<>(ctx, "snow_leopard", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.FROST_SPRITE.get(), ctx -> new MmmoMobRenderer<>(ctx, "frost_sprite", 1.0F, 0.3F));
        event.registerEntityRenderer(ModEntityTypes.FROZEN_KEEPER.get(), ctx -> new MmmoMobRenderer<>(ctx, "frozen_keeper", 1.0F, 1.0F));
        event.registerEntityRenderer(ModEntityTypes.KEY_HUNTER.get(), ctx -> {
            MmmoMobRenderer<com.mmmo.mob.kinds.KeyHunter> r = new MmmoMobRenderer<>(ctx, "key_hunter", 1.0F, 0.4F);
            r.addRenderLayer(new com.mmmo.client.mob.HeldItemLayer<>(r, "sword", net.minecraft.resources.ResourceLocation.withDefaultNamespace("iron_sword"), 1.0F));
            return r;
        });
        event.registerEntityRenderer(ModEntityTypes.ICE_APE.get(), ctx -> new MmmoMobRenderer<>(ctx, "ice_ape", 1.0F, 1.1F));
        event.registerEntityRenderer(ModEntityTypes.HUNTER_CAPTAIN.get(), ctx -> {
            MmmoMobRenderer<com.mmmo.mob.kinds.HunterCaptain> r = new MmmoMobRenderer<>(ctx, "hunter_captain", 1.0F, 0.5F);
            r.addRenderLayer(new com.mmmo.client.mob.HeldItemLayer<>(r, "sword", net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("epicfight", "iron_greatsword"), 1.15F));
            return r;
        });
        event.registerEntityRenderer(ModEntityTypes.SNOW_LEOPARD_QUEEN.get(), ctx -> new MmmoMobRenderer<>(ctx, "snow_leopard_queen", 1.0F, 1.0F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.ICE_APE_KING.get(), ctx -> new MmmoMobRenderer<>(ctx, "ice_ape_king", 1.0F, 1.4F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.COIN_AGENT.get(), ctx -> {
            MmmoMobRenderer<com.mmmo.mob.kinds.CoinAgent> r = new MmmoMobRenderer<>(ctx, "coin_agent", 1.0F, 0.6F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW);
            r.addRenderLayer(new com.mmmo.client.mob.HeldItemLayer<>(r, "sword", net.minecraft.resources.ResourceLocation.withDefaultNamespace("golden_sword"), 1.3F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
            return r;
        });
        event.registerEntityRenderer(ModEntityTypes.GLACIER_WORM.get(), ctx -> new MmmoMobRenderer<>(ctx, "glacier_worm", 1.0F, 1.6F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.FROST_WYVERN.get(), ctx -> new MmmoMobRenderer<>(ctx, "frost_wyvern", 1.0F, 1.6F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.COIN_SERPENT.get(), ctx -> new MmmoMobRenderer<>(ctx, "coin_serpent", 1.0F, 1.4F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.NOCT_SKIFF.get(), ctx -> new net.minecraft.client.renderer.entity.BoatRenderer(ctx, false));
        event.registerEntityRenderer(ModEntityTypes.PUPPET_QUEEN.get(), ctx -> new MmmoMobRenderer<>(ctx, "puppet_queen", 1.0F, 1.4F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.ENDLESS_PROCESSION.get(), ctx -> new MmmoMobRenderer<>(ctx, "endless_procession", 1.0F, 1.4F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.BELL_HERMIT.get(), ctx -> new MmmoMobRenderer<>(ctx, "bell_hermit", 1.0F, 1.4F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.GRUDGE_WHALE.get(), ctx -> new MmmoMobRenderer<>(ctx, "grudge_whale", 1.0F, 1.4F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.COFFIN_TURTLE.get(), ctx -> new MmmoMobRenderer<>(ctx, "coffin_turtle", 1.1F, 0.9F));
        event.registerEntityRenderer(ModEntityTypes.LANTERN_HERON.get(), ctx -> new MmmoMobRenderer<>(ctx, "lantern_heron", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.COIN_LOACH.get(), ctx -> new MmmoMobRenderer<>(ctx, "coin_loach", 1.1F, 0.8F));
        event.registerEntityRenderer(ModEntityTypes.EYE_TOAD.get(), ctx -> new MmmoMobRenderer<>(ctx, "eye_toad", 1.1F, 0.8F));
        event.registerEntityRenderer(ModEntityTypes.WEED_EMBRACER.get(), ctx -> new MmmoMobRenderer<>(ctx, "weed_embracer", 1.0F, 0.6F));
        event.registerEntityRenderer(ModEntityTypes.ROTTEN_BOATMAN.get(), ctx -> new MmmoMobRenderer<>(ctx, "rotten_boatman", 1.0F, 0.5F));
        event.registerEntityRenderer(ModEntityTypes.PEAT_WALKER.get(), ctx -> new MmmoMobRenderer<>(ctx, "peat_walker", 1.0F, 0.6F));
        event.registerEntityRenderer(ModEntityTypes.PUPPET_SPIDER.get(), ctx -> new MmmoMobRenderer<>(ctx, "puppet_spider", 1.1F, 0.9F));
        // 剣はモデル(sword 骨)に作り込み済み。手持ちアイテムは重ねない
        event.registerEntityRenderer(ModEntityTypes.HOLLOW_KNIGHT.get(), ctx -> new MmmoMobRenderer<>(ctx, "hollow_knight", 1.0F, 0.6F * (float) com.mmmo.mob.MmmoMob.BOSS_GROW));
        event.registerEntityRenderer(ModEntityTypes.NPC.get(), NpcRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.ESCORT.get(), NpcRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.PEDDLER.get(), NpcRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.CARD_DEALER.get(), NpcRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.MOUNT_HORSE.get(), com.mmmo.client.mount.MountRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.MOUNT_WYVERN.get(), com.mmmo.client.mount.WyvernRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.SUMMON_WOLF.get(), com.mmmo.client.fx.SummonBeastRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.MORPH_WOLF.get(), ctx -> new com.mmmo.client.fx.MorphBeastRenderer(ctx, "morph_wolf"));
        event.registerEntityRenderer(ModEntityTypes.MORPH_APE.get(), ctx -> new com.mmmo.client.fx.MorphBeastRenderer(ctx, "morph_ape"));
        event.registerEntityRenderer(ModEntityTypes.MORPH_SPIDER.get(), ctx -> new com.mmmo.client.fx.MorphBeastRenderer(ctx, "morph_spider"));
        event.registerEntityRenderer(ModEntityTypes.MORPH_RAVAGER.get(), ctx -> new com.mmmo.client.fx.MorphBeastRenderer(ctx, "morph_ravager"));
        event.registerEntityRenderer(ModEntityTypes.FLOATING_SUMMON.get(), com.mmmo.client.fx.FloatingSummonRenderer::new);
        event.registerEntityRenderer(ModEntityTypes.GIANT_FIST.get(), com.mmmo.client.fx.GiantFistRenderer::new);
        event.registerBlockEntityRenderer(com.mmmo.core.registry.ModBlocks.CARD_TABLE_ENTITY.get(), com.mmmo.client.tavern.CardTableRenderer::new);
        event.registerBlockEntityRenderer(com.mmmo.core.registry.ModBlocks.TROPHY_SHELF_ENTITY.get(), com.mmmo.client.trophy.TrophyShelfRenderer::new);
    }

    /** 枠のある画面。 */
    @SubscribeEvent
    public static void onMenuScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        event.register(com.mmmo.core.registry.ModMenus.MOUNT.get(), com.mmmo.client.mount.MountScreen::new);
        event.register(com.mmmo.core.registry.ModMenus.TRADE.get(), com.mmmo.client.ui.TradeScreen::new);
    }

    /** 専用HUD。全部の層の上に描く。 */
    @SubscribeEvent
    public static void onGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR, com.mmmo.client.input.ThirdPersonAim.LAYER, com.mmmo.client.input.ThirdPersonAim::render);
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, com.mmmo.client.fx.MoveFx.LAYER, com.mmmo.client.fx.MoveFx::render);   // 加速の風の筋(2026-11-26)
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, com.mmmo.client.fx.ScreenFx.LAYER, com.mmmo.client.fx.ScreenFx::render);   // 大技の閃光・暗がり・霜(HUD の下)
        event.registerAboveAll(Hud.LAYER, Hud::render);
        event.registerAboveAll(com.mmmo.client.ui.hud.AshFerryHud.LAYER, com.mmmo.client.ui.hud.AshFerryHud::render);   // 灰の湖を渡る舟(2026-11-30)
        event.registerAboveAll(com.mmmo.client.ui.hud.RaidIntroHud.LAYER, com.mmmo.client.ui.hud.RaidIntroHud::render);   // レイドのボスの登場演出(2026-12-12 から自分の層。演出の間は他の層を描かない)
        event.registerAboveAll(com.mmmo.client.ui.hud.AshEnding.LAYER, com.mmmo.client.ui.hud.AshEnding::render);   // 灰に沈む王の終わりの演出(2026-11-30。一番上)
        event.registerBelow(VanillaGuiLayers.PLAYER_HEALTH, Hud.ROWS_LAYER, Hud::reserveRows);
        event.registerBelow(VanillaGuiLayers.HOTBAR, com.mmmo.client.ui.hud.HotbarFrameHud.LAYER, com.mmmo.client.ui.hud.HotbarFrameHud::render);
    }

    /** 装備のレア度の菱形(client/ui/RarityTint。2026-11-28: 背景の色の丸から置き換え)。どの画面の枠にも出る。 */
    @SubscribeEvent
    public static void onItemDecorations(net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent event) {
        for (net.minecraft.world.item.Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM)
            if (com.mmmo.loot.Gear.isGear(new net.minecraft.world.item.ItemStack(item))) event.register(item, com.mmmo.client.ui.RarityTint.DIAMOND);
    }
}
