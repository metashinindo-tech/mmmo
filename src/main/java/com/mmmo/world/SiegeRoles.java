package com.mmmo.world;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import com.mojang.serialization.Codec;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * 攻城戦の傭兵の役割(依頼者の指示 2026-12-09「それぞれのモンスターに攻城兵器の役割を移植したい」)。
 * 攻城兵器(Siegeworks)の 6 つの役目と、依頼者の「他にもあれば」で足した 2 つ(坑道・軍楽)を、敵の特徴から割り振る。
 * 割り振りは `data/mmmo/rpg/siege/roles.json`(役割 → 敵の名前の並び)。どこにも無い敵はただの兵(INFANTRY)。
 * 動きは world/SiegeUnits と SiegeUnitGoal。数値は私の判断の初期値。
 */
public final class SiegeRoles {

    public enum Role {
        /** ただの兵: 門へ進み、門を少しずつ叩く。 */
        INFANTRY,
        /** 破城槌: 門を速く破る。門の面でなければ、一番近い城壁を叩いて穴を開けて入る。 */
        RAM,
        /** 攻城梯子: 一番近い城壁を登って越える。登った跡に梯子が残り、人も登れる。 */
        LADDER,
        /** 移動盾: そばの味方が受ける飛び道具の傷を減らす。 */
        MANTLET,
        /** 投石機: 置いた場所から山なりに石を投げる(中くらいの距離)。攻める側は城壁も壊す。 */
        MANGONEL,
        /** 平衡錘投石機: 遠くまで・強く・遅く。 */
        TREBUCHET,
        /** 大砲: まっすぐ・速く・強く(近め)。 */
        CANNON,
        /** 坑道(「他にもあれば」): 一番近い城壁の下を潜って中へ出る。 */
        SAPPER,
        /** 軍楽(「他にもあれば」): そばの味方の与える傷を上げる。 */
        HORN;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** 置いた場所から撃つ役か。 */
        public boolean shooter() {
            return this == MANGONEL || this == TREBUCHET || this == CANNON;
        }

        public static Role of(String id) {
            for (Role r : values()) if (r.id().equals(id)) return r;
            return INFANTRY;
        }
    }

    /**
     * 撃つ役の数値: 届く距離、弾の横の速さ(ブロック/tick)、落ちる速さ(ブロック/tick²。大きいほど山なり)、次に撃つまで(tick)、
     * 傷(その敵の攻撃力の倍率)、壊す半径(攻める側だけ。当たる半径は +HIT_PAD)、弾の大きさ。
     */
    public record Shot(double range, double speed, double gravity, int cooldown, double power, int radius, float size) {}

    public static final Shot MANGONEL_SHOT = new Shot(28, 0.8, 0.05, 100, 1.2, 1, 0.7F);
    public static final Shot TREBUCHET_SHOT = new Shot(52, 0.9, 0.05, 200, 2.0, 2, 1.2F);
    public static final Shot CANNON_SHOT = new Shot(18, 2.2, 0.01, 140, 2.5, 1, 0.5F);

    public static Shot shot(Role r) {
        return switch (r) {
            case MANGONEL -> MANGONEL_SHOT;
            case TREBUCHET -> TREBUCHET_SHOT;
            case CANNON -> CANNON_SHOT;
            default -> null;
        };
    }

    /** 割り振りの既定値(ファイルが読めない時もこれで動く)。特徴: 大きく重い・突進 = 槌、蜘蛛・蠍・豹 = 梯子、盾・甲羅 = 盾、投げる = 投石、大きく遠くへ = 平衡錘、火と氷の弾 = 大砲、潜る = 坑道、楽団 = 軍楽。 */
    private static Map<String, List<String>> defaults() {
        Map<String, List<String>> m = new LinkedHashMap<>();
        m.put("ram", List.of("horned_boar", "crystal_bison", "horned_deer", "horn_beetle", "sapling_sentinel", "coin_scarab", "urn_guard", "wander_knight", "fist_twin", "ice_ibex", "frozen_keeper"));
        m.put("ladder", List.of("thorn_spider", "queen_spider", "salt_scorpion", "snow_leopard", "puppet_spider"));
        m.put("mantlet", List.of("goblin", "goblin_warlord", "great_salt_scorpion", "coffin_turtle"));
        m.put("mangonel", List.of("scarecrow", "dust_wraith", "rotten_boatman", "peat_walker"));
        m.put("trebuchet", List.of("ice_ape", "eye_toad"));
        m.put("cannon", List.of("wisp", "fire_vulture", "frost_sprite", "lantern_heron"));
        m.put("sapper", List.of("sand_swimmer", "coin_loach"));
        m.put("horn", List.of("orchestra_harp", "orchestra_horn", "orchestra_violin"));
        return m;
    }

    public static final ResourceLocation FILE = Mmmo.id("roles");

    public static final RpgJsonLoader<Map<String, List<String>>> LOADER =
            new RpgJsonLoader<>("siege", Codec.unboundedMap(Codec.STRING, Codec.STRING.listOf()), Map.of(FILE, defaults()));

    private SiegeRoles() {}

    /** その敵の役割(どこにも無ければただの兵)。 */
    public static Role of(String mob) {
        Map<String, List<String>> table = LOADER.get(FILE);
        if (table == null) table = defaults();
        for (Map.Entry<String, List<String>> e : table.entrySet()) if (e.getValue().contains(mob)) return Role.of(e.getKey());
        return Role.INFANTRY;
    }
}
