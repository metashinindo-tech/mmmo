package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * クラスの定義の一覧。P1 は剣士と魔導士。壊れたファイルは読み飛ばし、下の既定値へ戻す。
 * P2b: 剣士(swordsman)は騎士(knight)へ名前を変えた(剣の実装を引き継ぐ。古い記録は PlayerRpg が読み替える)。
 * 固有のスキルは各クラス 2 つ + 必殺技(依頼者の決定 2026-11-12。魔導士は 火炎弾・氷柱 を残した: 私の判断。落雷・回復は定義だけ残る)。枠 3・4 はスキルブックで覚えたスキル。
 * 既定値(私の判断): 剣士は体力が基準どおり・マナ 100。魔導士は体力 0.85 倍・マナ 150、クリティカルは同じ 5% / 1.5 倍。
 */
public final class ClassDefs {

    public static final String KNIGHT = "knight";
    /** 弓手(弓。P2b)。 */
    public static final String ARCHER = "archer";
    /** 暗殺者(短剣。P2b)。 */
    public static final String ASSASSIN = "assassin";
    /** 戦士(槍。P2b)。 */
    public static final String WARRIOR = "warrior";
    public static final String MAGE = "mage";
    /** 召喚士(呼んだ物で戦う。武器は杖・左クリックは号令。依頼者の決定 2026-11-22。武器を杖だけに戻した: 2026-12-09)。 */
    public static final String SUMMONER = "summoner";

    public static final RpgJsonLoader<ClassDef> LOADER = new RpgJsonLoader<>("classes", ClassDef.CODEC, defaults());

    private ClassDefs() {}

    private static Map<ResourceLocation, ClassDef> defaults() {
        Map<ResourceLocation, ClassDef> m = new LinkedHashMap<>();
        m.put(Mmmo.id(WARRIOR), new ClassDef(Mmmo.id("spear"), 1.0F, 100F, 2F, 0.05F, 1.5F, List.of("spear_pierce", "spear_sweep"), "spear_ultimate"));
        m.put(Mmmo.id(ASSASSIN), new ClassDef(Mmmo.id("dagger"), 0.85F, 100F, 2F, 0.10F, 1.6F, List.of("shadow_step", "venom_edge"), "assassin_ultimate"));
        m.put(Mmmo.id(KNIGHT), new ClassDef(Mmmo.id("sword"), 1.15F, 100F, 2F, 0.05F, 1.5F,
                List.of("shield_bash", "knight_taunt"), "sword_ultimate", java.util.Optional.of(Mmmo.id("shield"))));
        m.put(Mmmo.id(ARCHER), new ClassDef(Mmmo.id("bow"), 0.9F, 100F, 2F, 0.10F, 1.6F, List.of("triple_shot", "arrow_rain"), "archer_ultimate"));
        m.put(Mmmo.id(MAGE), new ClassDef(Mmmo.id("staff"), 0.85F, 150F, 3F, 0.05F, 1.5F,
                List.of("firebolt", "thunderstorm"), "starburst"));   // 2026-11-24: 氷柱 → 雷雨(ISB)
        m.put(Mmmo.id(SUMMONER), new ClassDef(Mmmo.id("staff"), 0.9F, 150F, 3F, 0.05F, 1.5F,
                List.of("summon_beast", "summon_crystal"), "summon_charge", java.util.Optional.empty(), List.of("summon_blade", "summon_shield", "summon_fists")));
        return m;
    }

    /** クラスがあるか。 */
    public static boolean exists(String classId) {
        return !classId.isEmpty() && ResourceLocation.isValidPath(classId) && LOADER.all().containsKey(Mmmo.id(classId));
    }

    /** クラスの定義。未選択・無くなったクラスは ClassDef.NONE(落とさない)。 */
    public static ClassDef of(String classId) {
        if (classId.isEmpty() || !ResourceLocation.isValidPath(classId)) return ClassDef.NONE;
        return LOADER.getOr(Mmmo.id(classId), ClassDef.NONE);
    }
}
