package com.mmmo.mob;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.data.RpgJsonLoader;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** 敵の定義の一覧。ID は実体の種類の名前。壊れたファイルは読み飛ばし、下の既定値へ戻す。 */
public final class MobDefs {

    /** 定義が無い時の値。 */
    public static final MobDef FALLBACK = new MobDef(MobRole.MINION, 1, PoiseTier.SOLDIER, 1F, 1F, 0.25F, Map.of());

    public static final RpgJsonLoader<MobDef> LOADER = new RpgJsonLoader<>("mobs", MobDef.CODEC, defaults());

    private MobDefs() {}

    private static Map<ResourceLocation, MobDef> defaults() {
        Map<ResourceLocation, MobDef> m = new LinkedHashMap<>();
        m.put(Mmmo.id("meadow_slime"), new MobDef(MobRole.MINION, 1, PoiseTier.SOLDIER, 0.8F, 0.8F, 0.24F, Map.of("poison", 1F)));
        m.put(Mmmo.id("plains_wolf"), new MobDef(MobRole.MINION, 3, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.33F, Map.of()));
        m.put(Mmmo.id("horned_boar"), new MobDef(MobRole.MINION, 5, PoiseTier.HEAVY, 1.5F, 1.2F, 0.27F, Map.of("stun", 0.5F)));
        m.put(Mmmo.id("gale_warden"), new MobDef(MobRole.BOSS, 9, PoiseTier.BOSS, 1.0F, 1.0F, 0.22F, Map.of("stun", 0.8F, "freeze", 0.5F, "bleed", 0.5F, "poison", 0.3F)));
        m.put(Mmmo.id("goblin"), new MobDef(MobRole.MINION, 7, PoiseTier.SOLDIER, 1.0F, 1.0F, 0.29F, Map.of("bleed", 0.3F)));
        // リーフェ P4 の新しい敵(数値は私の判断の初期値。Baseline の式に掛ける倍率)
        m.put(Mmmo.id("scarecrow"), new MobDef(MobRole.MINION, 4, PoiseTier.SOLDIER, 1.0F, 0.9F, 0.26F, Map.of("bleed", 0.5F, "poison", 1.0F)));
        m.put(Mmmo.id("flower_bee"), new MobDef(MobRole.MINION, 3, PoiseTier.SOLDIER, 0.6F, 0.9F, 0.32F, Map.of("poison", 1.0F)));
        // 金の鶏: 体力 = 基準の火力で GoldenChicken.BURST_TTK 秒(10 ÷ 雑魚の ttk 4.5 = 2.22)。怯まない。レベルは出た狩場の値
        m.put(Mmmo.id("golden_chicken"), new MobDef(MobRole.MINION, 1, PoiseTier.UNYIELDING, 2.22F, 1.0F, 0.30F, Map.of()));
        m.put(Mmmo.id("goblin_warlord"), new MobDef(MobRole.ELITE, 9, PoiseTier.HEAVY, 1.0F, 1.0F, 0.27F, Map.of("bleed", 0.5F, "stun", 0.5F)));
        m.put(Mmmo.id("plains_wolf_lord"), new MobDef(MobRole.BOSS, 6, PoiseTier.BOSS, 0.85F, 1.0F, 0.32F, Map.of("stun", 0.7F, "bleed", 0.5F)));
        m.put(Mmmo.id("horned_boar_lord"), new MobDef(MobRole.BOSS, 7, PoiseTier.BOSS, 1.1F, 1.0F, 0.24F, Map.of("stun", 0.7F, "bleed", 0.4F, "poison", 0.3F)));
        m.put(Mmmo.id("meadow_slime_lord"), new MobDef(MobRole.BOSS, 4, PoiseTier.BOSS, 1.0F, 0.9F, 0.22F, Map.of("stun", 0.6F, "poison", 1.0F, "bleed", 0.8F, "crit", 0.3F)));
        m.put(Mmmo.id("goblin_chief"), new MobDef(MobRole.BOSS, 7, PoiseTier.BOSS, 1.0F, 1.0F, 0.24F, Map.of("stun", 0.7F, "bleed", 0.5F, "poison", 0.3F)));
        m.put(Mmmo.id("crystal_bison"), new MobDef(MobRole.ELITE, 9, PoiseTier.HEAVY, 1.0F, 1.0F, 0.27F, Map.of("stun", 0.6F, "bleed", 0.3F)));
        // エルダ大森林(P4)
        m.put(Mmmo.id("moss_wolf"), new MobDef(MobRole.MINION, 11, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.33F, Map.of()));
        m.put(Mmmo.id("horned_deer"), new MobDef(MobRole.MINION, 12, PoiseTier.HEAVY, 1.3F, 1.1F, 0.3F, Map.of("stun", 0.3F)));
        m.put(Mmmo.id("thorn_spider"), new MobDef(MobRole.MINION, 15, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.3F, Map.of("poison", 1.0F)));
        m.put(Mmmo.id("moss_wolf_king"), new MobDef(MobRole.BOSS, 14, PoiseTier.BOSS, 0.85F, 1.0F, 0.32F, Map.of("stun", 0.7F, "freeze", 0.4F, "bleed", 0.5F)));
        m.put(Mmmo.id("walking_ancient"), new MobDef(MobRole.BOSS, 17, PoiseTier.BOSS, 1.2F, 1.1F, 0.2F, Map.of("stun", 0.8F, "poison", 1.0F, "bleed", 0.6F, "crit", 0.4F, "normal", 0.2F)));
        m.put(Mmmo.id("horn_beetle"), new MobDef(MobRole.MINION, 14, PoiseTier.SOLDIER, 1.0F, 1.0F, 0.24F, Map.of("poison", 0.5F)));
        // 氷の敵 10 種は凍結が効かず、燃焼は効く(依頼者の指示 2026-12-09「なおそう」。前は逆で、凍結の耐性 0・燃焼が無効だった)
        m.put(Mmmo.id("frost_wolf"), new MobDef(MobRole.MINION, 31, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.33F, Map.of("freeze", 1.0F)));
        m.put(Mmmo.id("ice_ibex"), new MobDef(MobRole.MINION, 33, PoiseTier.HEAVY, 1.3F, 1.1F, 0.3F, Map.of("stun", 0.3F, "freeze", 1.0F)));
        m.put(Mmmo.id("snow_leopard"), new MobDef(MobRole.MINION, 35, PoiseTier.SOLDIER, 1.0F, 1.1F, 0.34F, Map.of("freeze", 1.0F)));
        m.put(Mmmo.id("frost_sprite"), new MobDef(MobRole.MINION, 33, PoiseTier.SOLDIER, 0.8F, 1.0F, 0.25F, Map.of("freeze", 1.0F)));
        m.put(Mmmo.id("frozen_keeper"), new MobDef(MobRole.ELITE, 38, PoiseTier.HEAVY, 1.0F, 1.0F, 0.18F, Map.of("freeze", 1.0F, "poison", 0.5F, "bleed", 0.5F, "stun", 0.5F)));
        m.put(Mmmo.id("key_hunter"), new MobDef(MobRole.MINION, 36, PoiseTier.SOLDIER, 1.0F, 1.1F, 0.27F, Map.of("bleed", 0.3F)));
        m.put(Mmmo.id("ice_ape"), new MobDef(MobRole.ELITE, 39, PoiseTier.HEAVY, 1.1F, 1.1F, 0.24F, Map.of("freeze", 1.0F, "stun", 0.5F)));
        m.put(Mmmo.id("hunter_captain"), new MobDef(MobRole.ELITE, 40, PoiseTier.HEAVY, 1.0F, 1.2F, 0.28F, Map.of("bleed", 0.3F, "stun", 0.5F)));
        m.put(Mmmo.id("snow_leopard_queen"), new MobDef(MobRole.BOSS, 34, PoiseTier.BOSS, 1.0F, 1.05F, 0.32F, Map.of("freeze", 1.0F, "stun", 0.6F, "bleed", 0.6F)));
        m.put(Mmmo.id("ice_ape_king"), new MobDef(MobRole.BOSS, 37, PoiseTier.BOSS, 1.3F, 1.15F, 0.26F, Map.of("freeze", 1.0F, "stun", 0.7F, "bleed", 0.5F)));
        m.put(Mmmo.id("coin_agent"), new MobDef(MobRole.BOSS, 40, PoiseTier.BOSS, 1.1F, 1.2F, 0.29F, Map.of("bleed", 0.4F, "stun", 0.7F, "freeze", 0.5F)));
        m.put(Mmmo.id("glacier_worm"), new MobDef(MobRole.BOSS, 36, PoiseTier.BOSS, 1.3F, 1.1F, 0.24F, Map.of("freeze", 1.0F, "stun", 0.6F, "bleed", 0.4F, "crit", 0.3F, "normal", 0.2F)));
        m.put(Mmmo.id("frost_wyvern"), new MobDef(MobRole.BOSS, 40, PoiseTier.BOSS, 1.3F, 1.1F, 0.25F, Map.of("freeze", 1.0F, "stun", 0.6F, "bleed", 0.6F, "ultimate", 0.2F)));
        m.put(Mmmo.id("beetle_queen"), new MobDef(MobRole.BOSS, 15, PoiseTier.BOSS, 1.0F, 1.0F, 0.24F, Map.of("stun", 0.7F, "poison", 1.0F, "bleed", 0.5F, "crit", 0.3F, "back", 0.3F)));
        m.put(Mmmo.id("coin_serpent"), new MobDef(MobRole.BOSS, 50, PoiseTier.BOSS, 1.0F, 1.0F, 0.24F, Map.of("stun", 0.7F, "poison", 0.5F, "bleed", 0.3F, "crit", 0.3F)));
        m.put(Mmmo.id("puppet_queen"), new MobDef(MobRole.BOSS, 45, PoiseTier.BOSS, 1.0F, 1.0F, 0.24F, Map.of("stun", 0.7F, "poison", 0.6F, "bleed", 0.3F)));
        m.put(Mmmo.id("endless_procession"), new MobDef(MobRole.BOSS, 43, PoiseTier.BOSS, 1.0F, 1.0F, 0.28F, Map.of("stun", 0.7F, "poison", 0.5F, "bleed", 0.4F, "crit", 0.3F)));
        m.put(Mmmo.id("bell_hermit"), new MobDef(MobRole.BOSS, 46, PoiseTier.BOSS, 1.05F, 1.0F, 0.22F, Map.of("stun", 0.8F, "poison", 0.5F, "bleed", 0.6F, "crit", 0.4F, "back", 0.5F)));
        m.put(Mmmo.id("grudge_whale"), new MobDef(MobRole.BOSS, 49, PoiseTier.BOSS, 1.1F, 1.0F, 0.22F, Map.of("stun", 0.7F, "poison", 0.4F, "bleed", 0.2F, "ultimate", 0.2F)));
        // ノクト湿地(P4)
        m.put(Mmmo.id("coffin_turtle"), new MobDef(MobRole.MINION, 40, PoiseTier.HEAVY, 1.3F, 1.0F, 0.18F, Map.of("stun", 0.3F, "poison", 0.5F)));
        m.put(Mmmo.id("lantern_heron"), new MobDef(MobRole.MINION, 41, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.3F, Map.of("burn", 0.5F)));
        m.put(Mmmo.id("coin_loach"), new MobDef(MobRole.MINION, 43, PoiseTier.SOLDIER, 1.1F, 1.0F, 0.27F, Map.of("poison", 0.5F, "bleed", 0.3F)));
        m.put(Mmmo.id("eye_toad"), new MobDef(MobRole.MINION, 44, PoiseTier.SOLDIER, 1.1F, 1.0F, 0.24F, Map.of("poison", 0.5F)));
        m.put(Mmmo.id("weed_embracer"), new MobDef(MobRole.MINION, 45, PoiseTier.SOLDIER, 1.2F, 1.1F, 0.2F, Map.of("bleed", 0.5F, "poison", 0.5F)));
        m.put(Mmmo.id("rotten_boatman"), new MobDef(MobRole.MINION, 46, PoiseTier.SOLDIER, 1.1F, 1.1F, 0.25F, Map.of("bleed", 0.5F, "poison", 0.5F)));
        m.put(Mmmo.id("peat_walker"), new MobDef(MobRole.MINION, 47, PoiseTier.SOLDIER, 1.2F, 1.1F, 0.2F, Map.of("bleed", 0.5F)));
        m.put(Mmmo.id("puppet_spider"), new MobDef(MobRole.ELITE, 48, PoiseTier.HEAVY, 1.0F, 1.0F, 0.26F, Map.of("poison", 1.0F)));
        m.put(Mmmo.id("hollow_knight"), new MobDef(MobRole.BOSS, 20, PoiseTier.BOSS, 0.9F, 1.15F, 0.27F, Map.of("stun", 0.8F, "freeze", 0.5F, "bleed", 1.0F, "poison", 0.5F, "crit", 0.4F, "normal", 0.2F)));
        m.put(Mmmo.id("spore_fungus"), new MobDef(MobRole.MINION, 13, PoiseTier.SOLDIER, 1.0F, 0.9F, 0.22F, Map.of("poison", 1.0F)));
        m.put(Mmmo.id("wisp"), new MobDef(MobRole.MINION, 15, PoiseTier.SOLDIER, 0.7F, 1.1F, 0.3F, Map.of("burn", 1.0F, "poison", 1.0F, "bleed", 1.0F)));
        m.put(Mmmo.id("hollow_man"), new MobDef(MobRole.MINION, 18, PoiseTier.SOLDIER, 1.2F, 1.1F, 0.2F, Map.of("bleed", 0.5F)));
        m.put(Mmmo.id("sapling_sentinel"), new MobDef(MobRole.ELITE, 17, PoiseTier.HEAVY, 1.0F, 1.0F, 0.18F, Map.of("poison", 0.5F, "bleed", 0.5F, "stun", 0.5F)));
        m.put(Mmmo.id("queen_spider"), new MobDef(MobRole.ELITE, 18, PoiseTier.HEAVY, 1.0F, 1.0F, 0.24F, Map.of("poison", 1.0F)));
        // 場所ごとの変種(2026-12-24。私の判断の初期値。元の種類の値から少しだけ動かした)
        m.put(Mmmo.id("wind_wolf"), new MobDef(MobRole.MINION, 4, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.34F, Map.of("bleed", 0.3F)));
        m.put(Mmmo.id("wheat_wolf"), new MobDef(MobRole.MINION, 3, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.32F, Map.of()));
        m.put(Mmmo.id("scrap_boar"), new MobDef(MobRole.MINION, 7, PoiseTier.HEAVY, 1.6F, 1.1F, 0.27F, Map.of("bleed", 0.5F, "stun", 0.5F)));
        m.put(Mmmo.id("hive_boar"), new MobDef(MobRole.MINION, 7, PoiseTier.HEAVY, 1.4F, 1.1F, 0.27F, Map.of("poison", 0.5F, "stun", 0.5F)));
        m.put(Mmmo.id("lake_wolf"), new MobDef(MobRole.MINION, 32, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.33F, Map.of("freeze", 1.0F)));
        m.put(Mmmo.id("mine_wolf"), new MobDef(MobRole.MINION, 31, PoiseTier.SOLDIER, 1.1F, 1.0F, 0.31F, Map.of("burn", 1.0F)));
        m.put(Mmmo.id("jar_bandit"), new MobDef(MobRole.MINION, 25, PoiseTier.SOLDIER, 1.1F, 1.0F, 0.25F, Map.of("stun", 0.3F)));
        m.put(Mmmo.id("hourglass_bandit"), new MobDef(MobRole.MINION, 25, PoiseTier.SOLDIER, 0.9F, 1.1F, 0.26F, Map.of()));
        m.put(Mmmo.id("mesa_jackal"), new MobDef(MobRole.MINION, 22, PoiseTier.SOLDIER, 1.1F, 1.0F, 0.32F, Map.of("bleed", 0.5F)));
        m.put(Mmmo.id("bolt_jackal"), new MobDef(MobRole.MINION, 21, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.35F, Map.of("stun", 0.5F)));
        // カルム荒野(P4。私の判断の初期値)
        m.put(Mmmo.id("sand_swimmer"), new MobDef(MobRole.MINION, 21, PoiseTier.SOLDIER, 1.0F, 1.0F, 0.3F, Map.of("freeze", 0.3F)));
        m.put(Mmmo.id("salt_scorpion"), new MobDef(MobRole.MINION, 23, PoiseTier.SOLDIER, 1.1F, 1.0F, 0.28F, Map.of("poison", 1.0F, "bleed", 0.5F)));
        m.put(Mmmo.id("coin_jackal"), new MobDef(MobRole.MINION, 21, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.34F, Map.of()));
        m.put(Mmmo.id("bandit"), new MobDef(MobRole.MINION, 24, PoiseTier.SOLDIER, 1.0F, 1.1F, 0.26F, Map.of()));
        m.put(Mmmo.id("dust_wraith"), new MobDef(MobRole.MINION, 26, PoiseTier.SOLDIER, 0.7F, 1.1F, 0.3F, Map.of("poison", 1.0F, "bleed", 1.0F, "burn", 0.5F)));
        m.put(Mmmo.id("fist_twin"), new MobDef(MobRole.ELITE, 30, PoiseTier.HEAVY, 1.5F, 1.0F, 0.24F, Map.of("stun", 0.5F, "freeze", 0.5F)));
        m.put(Mmmo.id("urn_guard"), new MobDef(MobRole.MINION, 27, PoiseTier.HEAVY, 1.3F, 1.1F, 0.18F, Map.of("poison", 1.0F, "bleed", 0.8F, "burn", 0.5F)));
        m.put(Mmmo.id("bandit_chief"), new MobDef(MobRole.ELITE, 27, PoiseTier.HEAVY, 1.0F, 1.0F, 0.26F, Map.of("stun", 0.5F)));
        m.put(Mmmo.id("great_salt_scorpion"), new MobDef(MobRole.ELITE, 29, PoiseTier.HEAVY, 1.0F, 1.0F, 0.24F, Map.of("poison", 1.0F, "stun", 0.4F)));
        m.put(Mmmo.id("bandit_lord"), new MobDef(MobRole.BOSS, 26, PoiseTier.BOSS, 1.0F, 1.0F, 0.3F, Map.of("stun", 0.6F, "bleed", 0.5F)));
        m.put(Mmmo.id("sand_serpent"), new MobDef(MobRole.BOSS, 24, PoiseTier.BOSS, 1.0F, 1.0F, 0.3F, Map.of("stun", 0.6F, "bleed", 0.5F)));
        m.put(Mmmo.id("gold_lion"), new MobDef(MobRole.BOSS, 27, PoiseTier.BOSS, 1.0F, 1.0F, 0.32F, Map.of("stun", 0.6F, "burn", 0.5F)));
        m.put(Mmmo.id("mirage_queen"), new MobDef(MobRole.BOSS, 30, PoiseTier.BOSS, 0.95F, 1.0F, 0.34F, Map.of("stun", 0.6F, "burn", 0.4F, "skill", 0.3F)));
        m.put(Mmmo.id("ash_phoenix"), new MobDef(MobRole.BOSS, 52, PoiseTier.BOSS, 1.0F, 1.0F, 0.3F, Map.of("burn", 1.0F, "poison", 0.6F, "skill", 0.2F)));
        m.put(Mmmo.id("crater_dragon"), new MobDef(MobRole.BOSS, 58, PoiseTier.BOSS, 1.4F, 1.1F, 0.24F, Map.of("burn", 1.0F, "stun", 0.7F, "freeze", 0.5F, "ultimate", 0.2F)));
        m.put(Mmmo.id("ash_page"), new MobDef(MobRole.MINION, 52, PoiseTier.HEAVY, 0.2F, 0.0F, 0.0F, Map.of("burn", 1.0F)));
        m.put(Mmmo.id("mask_owl"), new MobDef(MobRole.BOSS, 18, PoiseTier.BOSS, 1.0F, 1.0F, 0.3F, Map.of("poison", 0.6F, "skill", 0.2F, "back", 0.5F, "ultimate", 0.2F)));
        m.put(Mmmo.id("star_ram"), new MobDef(MobRole.BOSS, 8, PoiseTier.BOSS, 1.0F, 1.0F, 0.3F, Map.of("stun", 0.6F, "ultimate", 0.2F)));
        m.put(Mmmo.id("orchestra_conductor"), new MobDef(MobRole.BOSS, 46, PoiseTier.BOSS, 1.0F, 1.0F, 0.26F, Map.of("stun", 0.6F, "poison", 0.6F, "bleed", 0.6F, "skill", 0.3F)));
        m.put(Mmmo.id("orchestra_violin"), new MobDef(MobRole.ELITE, 46, PoiseTier.HEAVY, 0.6F, 0.8F, 0.27F, Map.of("poison", 0.6F, "bleed", 0.6F)));
        m.put(Mmmo.id("orchestra_horn"), new MobDef(MobRole.ELITE, 46, PoiseTier.HEAVY, 0.6F, 0.8F, 0.25F, Map.of("poison", 0.6F, "bleed", 0.6F)));
        m.put(Mmmo.id("orchestra_harp"), new MobDef(MobRole.ELITE, 46, PoiseTier.HEAVY, 0.6F, 0.8F, 0.26F, Map.of("poison", 0.6F, "bleed", 0.6F)));
        // 首なしの槍騎士 3 体(2026-11-25。レベルと耐性は私の判断)
        m.put(Mmmo.id("wander_knight"), new MobDef(MobRole.ELITE, 28, PoiseTier.HEAVY, 1.3F, 1.0F, 0.3F, Map.of("bleed", 0.5F, "poison", 0.5F)));
        m.put(Mmmo.id("mist_rider"), new MobDef(MobRole.BOSS, 46, PoiseTier.BOSS, 1.0F, 1.0F, 0.3F, Map.of("bleed", 0.5F, "poison", 0.5F, "skill", 0.2F, "normal", 0.2F)));
        m.put(Mmmo.id("ash_lancer"), new MobDef(MobRole.BOSS, 54, PoiseTier.BOSS, 1.0F, 1.0F, 0.3F, Map.of("burn", 1.0F, "bleed", 0.5F, "poison", 0.5F)));
        m.put(Mmmo.id("tax_collector"), new MobDef(MobRole.BOSS, 32, PoiseTier.BOSS, 1.0F, 1.0F, 0.28F, Map.of("stun", 0.6F, "bleed", 0.4F, "skill", 0.2F)));
        // ダンジョンの中ボス(2026-11-27): 主より弱く(体力 0.6・攻撃 0.9 倍)
        m.put(Mmmo.id("crystal_mole"), new MobDef(MobRole.BOSS, 8, PoiseTier.BOSS, 0.6F, 0.9F, 0.24F, Map.of("stun", 0.6F, "bleed", 0.4F, "poison", 0.3F, "crit", 0.3F)));
        m.put(Mmmo.id("rootbound_bear"), new MobDef(MobRole.BOSS, 17, PoiseTier.BOSS, 0.6F, 0.9F, 0.27F, Map.of("stun", 0.6F, "poison", 0.5F, "bleed", 0.3F)));
        m.put(Mmmo.id("glacier_mammoth"), new MobDef(MobRole.BOSS, 37, PoiseTier.BOSS, 0.6F, 0.9F, 0.24F, Map.of("stun", 0.5F, "freeze", 1.0F, "back", 0.5F)));
        m.put(Mmmo.id("soul_crocodile"), new MobDef(MobRole.BOSS, 47, PoiseTier.BOSS, 0.6F, 0.9F, 0.26F, Map.of("stun", 0.5F, "bleed", 0.5F, "poison", 0.3F)));
        m.put(Mmmo.id("bronze_vulture"), new MobDef(MobRole.BOSS, 30, PoiseTier.BOSS, 0.9F, 1.0F, 0.30F, Map.of("stun", 0.5F, "bleed", 0.6F, "poison", 0.4F, "crit", 0.3F)));
        m.put(Mmmo.id("frost_koi"), new MobDef(MobRole.BOSS, 40, PoiseTier.BOSS, 1.0F, 1.0F, 0.26F, Map.of("stun", 0.5F, "slow", 0.8F, "bleed", 0.4F)));
        m.put(Mmmo.id("wisp_shroud"), new MobDef(MobRole.BOSS, 48, PoiseTier.BOSS, 1.0F, 1.0F, 0.26F, Map.of("stun", 0.5F, "slow", 0.8F, "bleed", 0.3F, "skill", 0.3F, "normal", 0.2F)));
        m.put(Mmmo.id("canopy_weaver"), new MobDef(MobRole.BOSS, 22, PoiseTier.BOSS, 1.0F, 1.0F, 0.28F, Map.of("stun", 0.5F, "slow", 0.8F, "bleed", 0.6F)));
        m.put(Mmmo.id("sky_warden"), new MobDef(MobRole.BOSS, 57, PoiseTier.BOSS, 1.0F, 1.0F, 0.26F, Map.of("stun", 0.5F, "burn", 0.3F, "poison", 0.5F)));
        // 灰都の骨の雑魚と最後のボス(2026-11-29。王のレベル 70 は依頼者の決定 2026-11-30。雑魚のレベルは提案の推奨値、耐性は私の判断: 焼けた骨なので火は効きにくく、毒と出血は効かない)
        m.put(Mmmo.id("ash_bone_guard"), new MobDef(MobRole.MINION, 56, PoiseTier.HEAVY, 1.3F, 1.0F, 0.24F, Map.of("burn", 0.6F, "poison", 1.0F, "bleed", 1.0F)));
        m.put(Mmmo.id("page_scribe"), new MobDef(MobRole.MINION, 55, PoiseTier.SOLDIER, 0.8F, 1.0F, 0.22F, Map.of("burn", 0.6F, "poison", 1.0F, "bleed", 1.0F)));
        m.put(Mmmo.id("coin_bone_hound"), new MobDef(MobRole.MINION, 54, PoiseTier.SOLDIER, 0.8F, 1.0F, 0.33F, Map.of("burn", 0.6F, "poison", 1.0F, "bleed", 1.0F)));
        m.put(Mmmo.id("sunken_ash_king"), new MobDef(MobRole.BOSS, 70, PoiseTier.BOSS, 1.2F, 1.0F, 0.0F, Map.of("stun", 0.6F, "burn", 0.8F, "poison", 1.0F, "bleed", 1.0F, "slow", 1.0F, "ultimate", 0.3F)));
        m.put(Mmmo.id("tile_pangolin"), new MobDef(MobRole.BOSS, 28, PoiseTier.BOSS, 0.6F, 0.9F, 0.26F, Map.of("stun", 0.5F, "bleed", 0.3F, "poison", 0.5F, "crit", 0.4F, "back", 0.5F)));
        m.put(Mmmo.id("shadow_puppet"), new MobDef(MobRole.BOSS, 17, PoiseTier.BOSS, 1.0F, 1.0F, 0.26F, Map.of("stun", 0.6F, "poison", 0.3F, "bleed", 0.3F, "crit", 0.5F, "back", 0.5F)));
        m.put(Mmmo.id("moth_swarm"), new MobDef(MobRole.BOSS, 27, PoiseTier.BOSS, 1.0F, 1.0F, 0.32F, Map.of("stun", 0.6F, "poison", 0.3F, "bleed", 0.3F, "crit", 0.5F, "back", 1.0F)));
        m.put(Mmmo.id("vessel_colossus"), new MobDef(MobRole.BOSS, 30, PoiseTier.BOSS, 1.0F, 1.0F, 0.22F, Map.of("stun", 0.7F, "poison", 1.0F, "bleed", 1.0F, "burn", 1.0F, "crit", 0.5F, "back", 0.5F, "ultimate", 0.2F)));
        m.put(Mmmo.id("coin_scarab"), new MobDef(MobRole.MINION, 23, PoiseTier.HEAVY, 1.1F, 1.0F, 0.26F, Map.of("poison", 0.5F)));
        m.put(Mmmo.id("mirage_fox"), new MobDef(MobRole.MINION, 22, PoiseTier.SOLDIER, 0.8F, 1.0F, 0.34F, Map.of()));
        m.put(Mmmo.id("fire_vulture"), new MobDef(MobRole.MINION, 25, PoiseTier.SOLDIER, 0.9F, 1.1F, 0.27F, Map.of("burn", 1.0F)));
        m.put(Mmmo.id("blighted_spirit"), new MobDef(MobRole.BOSS, 20, PoiseTier.BOSS, 1.0F, 1.0F, 0.25F, Map.of("stun", 0.8F, "freeze", 0.5F, "bleed", 0.3F, "poison", 1.0F, "skill", 0.3F)));
        // ファンタジーの敵 22 体(2026-12-10)
        m.put(Mmmo.id("rolling_stone"), new MobDef(MobRole.MINION, 5, PoiseTier.SOLDIER, 1.1F, 1.0F, 0.25F, Map.of()));
        m.put(Mmmo.id("flower_pixie"), new MobDef(MobRole.MINION, 4, PoiseTier.SOLDIER, 0.7F, 1.0F, 0.3F, Map.of()));
        m.put(Mmmo.id("mandragora"), new MobDef(MobRole.MINION, 7, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.25F, Map.of()));
        m.put(Mmmo.id("chest_mimic"), new MobDef(MobRole.ELITE, 10, PoiseTier.HEAVY, 1.1F, 1.1F, 0.27F, Map.of()));
        m.put(Mmmo.id("dryad"), new MobDef(MobRole.MINION, 15, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.25F, Map.of()));
        m.put(Mmmo.id("centaur_archer"), new MobDef(MobRole.MINION, 17, PoiseTier.SOLDIER, 1.0F, 1.0F, 0.32F, Map.of()));
        m.put(Mmmo.id("black_unicorn"), new MobDef(MobRole.ELITE, 20, PoiseTier.HEAVY, 1.1F, 1.1F, 0.32F, Map.of()));
        m.put(Mmmo.id("lamp_djinn"), new MobDef(MobRole.MINION, 25, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.28F, Map.of()));
        m.put(Mmmo.id("glass_golem"), new MobDef(MobRole.MINION, 27, PoiseTier.HEAVY, 1.3F, 1.0F, 0.2F, Map.of()));
        m.put(Mmmo.id("lamia"), new MobDef(MobRole.MINION, 25, PoiseTier.SOLDIER, 1.0F, 1.1F, 0.28F, Map.of()));
        m.put(Mmmo.id("manticore"), new MobDef(MobRole.ELITE, 29, PoiseTier.HEAVY, 1.1F, 1.2F, 0.3F, Map.of()));
        m.put(Mmmo.id("rime_elemental"), new MobDef(MobRole.MINION, 34, PoiseTier.SOLDIER, 0.9F, 1.0F, 0.25F, Map.of()));
        m.put(Mmmo.id("blizzard_harpy"), new MobDef(MobRole.MINION, 35, PoiseTier.SOLDIER, 0.8F, 1.1F, 0.33F, Map.of()));
        m.put(Mmmo.id("griffon"), new MobDef(MobRole.ELITE, 39, PoiseTier.HEAVY, 1.1F, 1.1F, 0.33F, Map.of()));
        m.put(Mmmo.id("frost_giant"), new MobDef(MobRole.ELITE, 40, PoiseTier.HEAVY, 1.4F, 1.2F, 0.22F, Map.of()));
        m.put(Mmmo.id("mire_troll"), new MobDef(MobRole.MINION, 45, PoiseTier.HEAVY, 1.4F, 1.1F, 0.22F, Map.of()));
        m.put(Mmmo.id("banshee"), new MobDef(MobRole.MINION, 43, PoiseTier.SOLDIER, 0.8F, 1.1F, 0.28F, Map.of()));
        m.put(Mmmo.id("mire_lich"), new MobDef(MobRole.ELITE, 48, PoiseTier.HEAVY, 1.0F, 1.2F, 0.22F, Map.of()));
        m.put(Mmmo.id("mire_hydra"), new MobDef(MobRole.ELITE, 49, PoiseTier.HEAVY, 1.3F, 1.1F, 0.22F, Map.of()));
        m.put(Mmmo.id("ash_ifrit"), new MobDef(MobRole.MINION, 28, PoiseTier.SOLDIER, 1.0F, 1.1F, 0.28F, Map.of()));
        m.put(Mmmo.id("obsidian_gargoyle"), new MobDef(MobRole.MINION, 35, PoiseTier.SOLDIER, 1.0F, 1.1F, 0.3F, Map.of()));
        m.put(Mmmo.id("chimera"), new MobDef(MobRole.ELITE, 19, PoiseTier.HEAVY, 1.2F, 1.2F, 0.3F, Map.of()));
        return m;
    }

    public static MobDef of(String id) {
        return LOADER.getOr(Mmmo.id(id), LOADER.defaults().getOrDefault(Mmmo.id(id), FALLBACK));
    }
}
