package com.mmmo.desaria;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;

/**
 * 鎧装型の見た目(依頼者の決定 2026-11-14): Fantasy Armor(必須の依存)の鎧の形と絵を指すだけ(絵・形は写さない)。
 * 願いごとに 2〜3 組の候補を持ち、どの組か・染めの色は個体ごと(持ち主の UUID から決まる。サーバーとクライアントで同じ答え)。
 * 他社のゲームの装備と同じ名前の組(crucible_knight・lady_maria・malenia・old_knight・ornstein・silver_knight・twinned)は使わない。
 */
public final class DesariaLooks {

    public static final String NAMESPACE = "fantasy_armor";

    /** 願いごとの候補の組(Fantasy Armor の組の名前)。 */
    public static final Map<Wish, List<String>> POOLS = new EnumMap<>(Map.of(
            Wish.STRIKE, List.of("grave_sentinel", "dragonslayer", "spark_of_dawn"),
            Wish.TENACITY, List.of("golden_horns", "forgotten_trace", "dead_gladiator"),
            Wish.GUARD, List.of("redeemer", "hero", "chess_board_knight"),
            Wish.FREEDOM, List.of("thief", "ronin", "evening_ghost"),
            Wish.BOND, List.of("dawncrest", "wind_worshipper", "eclipse_soldier"),
            Wish.INQUIRY, List.of("wandering_wizard", "fog_guard", "flesh_of_the_feaster"),
            Wish.WEALTH, List.of("gilded_hunt", "golden_execution"),
            Wish.DOMINION, List.of("dark_lord", "dark_cover", "sunset_wings")));

    /**
     * 武具型の武器の見た目(依頼者の決定 2026-11-14): Simply Swords(必須の依存)の固有武器の形を指すだけ。武器の種類(クラスの武器)ごとの候補から、
     * 持ち主の UUID で 1 本。杖は Iron's Spells の杖を願いの系統で 1 本(STAFF_BY_WISH)。弓は自作の 3D の弓(候補なし)。並びは `tools/gen_items.py` の DESARIA_ARMS と同じ。
     */
    public static final String ARMS_NAMESPACE = "simplyswords";

    public static final Map<String, List<String>> ARMS_POOLS = Map.of(
            "sword", List.of("emberblade", "harbinger", "stormbringer", "sunfire", "shadowsting", "waxweaver", "twisted_blade", "watcher_claymore"),
            "spear", List.of("gloampiercer", "wickpiercer", "stormscale", "ionbound_stormscale", "soulpyre"),
            "dagger", List.of("emberlash", "wraithfang", "wraithmaw", "soulstealer", "bloodwake"));

    /** 弓の見た目(依頼者の指示 2026-11-22: デザリア用の弓の立体。tools/gen_desaria_bows.py の NAMES と同じ並び)。 */
    public static final List<String> BOWS = List.of("rift", "wing", "crescent", "halo", "spine");

    /** 武器の種類ごとの候補の数(杖は願いの数、弓は BOWS)。候補の無い種類は 0。 */
    public static int poolSize(String kind) {
        if (kind.equals("staff")) return Wish.values().length;
        if (kind.equals("bow")) return BOWS.size();
        List<String> pool = ARMS_POOLS.get(kind);
        return pool == null ? 0 : pool.size();
    }

    /** 杖の見た目(依頼者の決定 2026-11-14): Iron's Spells の杖を願いの系統で 1 本(Wish の並び)。 */
    public static final String STAFF_NAMESPACE = "irons_spellbooks";
    public static final Map<Wish, String> STAFF_BY_WISH = new EnumMap<>(Map.of(
            Wish.STRIKE, "pyrium_staff",            // 一撃 = 炎の火力
            Wish.TENACITY, "blood_staff",           // 不屈 = 血
            Wish.GUARD, "ice_staff",                // 守護 = 氷の守り
            Wish.FREEDOM, "hither_thither_wand",    // 自由 = 転移
            Wish.BOND, "graybeard_staff",           // 絆 = 魔力の回復
            Wish.INQUIRY, "artificer_cane",         // 探究 = 詠唱の短縮・研究
            Wish.WEALTH, "staff_of_the_nines",      // 富 = 豪奢な固有の杖
            Wish.DOMINION, "lightning_rod"));       // 支配 = 雷(感電)

    /** 杖の見た目の番号(Wish の並び。0 から)。願いの無い古い物は -1。 */
    public static int staffIndex(String wish) {
        Wish w = Wish.of(wish);
        return w == null ? -1 : w.ordinal();
    }

    private DesariaLooks() {}

    /** 武具型の武器の候補の番号(0 から)。候補の無い種類は -1。 */
    public static int armsIndex(UUID owner, String kind) {
        List<String> pool = ARMS_POOLS.get(kind);
        return pool == null ? -1 : (int) Math.floorMod(mix(owner, 0xA7L), (long) pool.size());
    }

    /** 武具型の武器の見た目(Simply Swords のアイテム)。候補の無い種類は null。 */
    public static ResourceLocation armsLook(UUID owner, String kind) {
        int i = armsIndex(owner, kind);
        return i < 0 ? null : ResourceLocation.fromNamespaceAndPath(ARMS_NAMESPACE, ARMS_POOLS.get(kind).get(i));
    }

    private static long mix(UUID id, long salt) {
        long h = id.getMostSignificantBits() * 0x9E3779B97F4A7C15L ^ id.getLeastSignificantBits() ^ salt;
        h ^= h >>> 33; h *= 0xFF51AFD7ED558CCDL; h ^= h >>> 33; h *= 0xC4CEB9FE1A85EC53L; h ^= h >>> 33;
        return h;
    }

    /** 持ち主の組(願いの候補から個体で 1 つ)。 */
    public static String set(UUID owner, Wish wish) {
        List<String> pool = POOLS.get(wish);
        return pool.get((int) Math.floorMod(mix(owner, 0x51L), (long) pool.size()));
    }

    /** 持ち主の染めの色(0xRRGGBB)。色相は個体ごと、彩度と明るさは鎧に合う範囲。 */
    public static int color(UUID owner) {
        long h = mix(owner, 0xC0L);
        float hue = (h & 0xFFFF) / 65536F;
        float sat = 0.45F + ((h >>> 16) & 0xFF) / 255F * 0.35F;
        float val = 0.55F + ((h >>> 24) & 0xFF) / 255F * 0.35F;
        return net.minecraft.util.Mth.hsvToRgb(hue, sat, val) & 0xFFFFFF;
    }

    public static ResourceLocation geo(String set) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, "geo/" + set + "_armor.geo.json");
    }

    public static ResourceLocation texture(String set) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, "textures/armor/" + set + "_armor.png");
    }

    public static ResourceLocation overlay(String set) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, "textures/armor/" + set + "_armor_overlay.png");
    }

    /** その組の胴の部位のアイテム(Fantasy Armor が入っているかの確かめ用)。 */
    public static ResourceLocation chestItem(String set) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, set + "_chestplate");
    }
}
