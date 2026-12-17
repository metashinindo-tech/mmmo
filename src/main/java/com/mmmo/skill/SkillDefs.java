package com.mmmo.skill;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import java.util.Optional;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * スキルの定義の一覧。壊れたファイルは読み飛ばし、下の既定値へ戻す。
 * 数値の根拠(私の判断): Lv1 の通常攻撃の秒間 14 に対し、スキル1回は通常攻撃 2〜3 発ぶん。
 * クールタイム中の通常攻撃と合わせても、秒間の伸びは 2〜4 割に収める。必殺技は通常攻撃 5〜6 発ぶんを範囲に。
 */
public final class SkillDefs {

    public static final RpgJsonLoader<SkillDef> LOADER = new RpgJsonLoader<>("skills", SkillDef.CODEC, defaults());

    private SkillDefs() {}

    private static Map<ResourceLocation, SkillDef> defaults() {
        Map<ResourceLocation, SkillDef> m = new LinkedHashMap<>();
        // 剣士
        m.put(Mmmo.id("sword_lunge"), SkillDef.area("biped/skill/sword_lunge", 15, 80, 2.2F, 2.5F, 70, 1.6F, 1.1F, 0F, 0.6F, 0xDDF2FF).withStatus("bleed", 80));
        m.put(Mmmo.id("sword_whirl"), SkillDef.area("biped/skill/sword_whirl", 20, 120, 1.8F, 3.5F, 360, 0F, 0F, 0F, 0.8F, 0xDDF2FF));
        m.put(Mmmo.id("sword_rising"), SkillDef.area("biped/skill/sword_rising", 20, 160, 2.0F, 3.0F, 100, 1.0F, 0F, 0.9F, 0.1F, 0xDDF2FF));
        m.put(Mmmo.id("sword_wave"), SkillDef.projectile("biped/skill/sword_wave", 20, 120, 2.4F, 0xDDF2FF));
        // 騎士(剣と盾。P2b): 固有 2 つ。盾打ち = 正面を盾で殴ってスタン、挑発 = 周りの敵を引きつけて守りを固める。必殺技は剣のまま
        m.put(Mmmo.id("shield_bash"), SkillDef.area("biped/skill/shield_bash", 15, 160, 4.71F, 2.2F, 90, 1.0F, 0.4F, 0F, 1.2F, 0xE8D9A0).withStatus("stun", 30));
        m.put(Mmmo.id("knight_taunt"), SkillDef.taunt("biped/skill/knight_taunt", 20, 400, 8F, 120, 0.3F));
        m.put(Mmmo.id("sword_ultimate"), SkillDef.ultimateArea("biped/skill/sword_ultimate", 6.0F, 5.0F, 1.5F, 0.3F, 1.2F, 0xFFD24A));
        // 戦士(槍。P2b): 固有 2 つ + 必殺技
        m.put(Mmmo.id("spear_pierce"), SkillDef.area("biped/skill/spear_thrust", 15, 80, 0.85F, 4.5F, 30, 2.0F, 1.2F, 0F, 0.6F, 0xDDF2FF).withStatus("bleed", 80));
        m.put(Mmmo.id("spear_sweep"), SkillDef.area("biped/skill/spear_sweep", 20, 120, 2.17F, 4.0F, 360, 0F, 0F, 0F, 1.0F, 0xDDF2FF));
        m.put(Mmmo.id("spear_ultimate"), SkillDef.ultimateArea("biped/skill/spear_ultimate", 6.0F, 5.5F, 2.5F, 0.3F, 1.2F, 0xFFD24A));
        // 暗殺者(短剣。P2b): 固有 2 つ + 必殺技。影走りは背後から当てると 1.5 倍
        m.put(Mmmo.id("shadow_step"), SkillDef.area("biped/skill/dagger_pass", 15, 100, 3.67F, 2.5F, 70, 1.5F, 2.0F, 0F, 0.3F, 0xC9B8FF).withExtra(new SkillDef.Extra(1.5F, 1, 0F, false, 0)));
        m.put(Mmmo.id("venom_edge"), SkillDef.area("biped/skill/dagger_reverse", 15, 120, 0.3F, 2.2F, 80, 1.2F, 0F, 0F, 0.2F, 0x9FE07A).withStatus("poison", 120));
        m.put(Mmmo.id("assassin_ultimate"), SkillDef.ultimateArea("biped/skill/assassin_ultimate", 6.0F, 3.5F, 1.5F, 0.2F, 1.0F, 0xFFD24A));
        // 弓手(弓。P2b): 固有 2 つ + 必殺技。三連矢 = 扇に 3 本、矢の雨 = 8 ブロック先の半径 4、流星矢 = 貫く大矢
        m.put(Mmmo.id("triple_shot"), SkillDef.projectile("biped/skill/bow_fan", 15, 100, 0.78F, com.mmmo.combat.shot.MagicBolt.ARROW_COLOR).withExtra(new SkillDef.Extra(1F, 3, 12F, false, 0)));
        m.put(Mmmo.id("arrow_rain"), SkillDef.area("biped/skill/bow_step", 25, 200, 3.78F, 4.0F, 360, 8.0F, -0.7F, 0F, 0.2F, com.mmmo.combat.shot.MagicBolt.ARROW_COLOR));
        m.put(Mmmo.id("archer_ultimate"), new SkillDef("biped/skill/archer_ultimate", SkillDef.PROJECTILE, true, 0F, 0, 6.0F, 3F, 120F, 0F, 0F, 0F, 1.2F, 0xFFD24A, "", 1,
                java.util.Optional.empty(), new SkillDef.Extra(1F, 1, 0F, true, 0)));
        // 魔導士(呪文は Iron's Spells。威力は呪文の式 × 呪文の強さ(レベルで伸びる、Progression))
        m.put(Mmmo.id("firebolt"), SkillDef.spell("biped/skill/staff_cast", 15, 60, "irons_spellbooks:firebolt", 8).withStatus("burn", 60));
        m.put(Mmmo.id("icicle"), SkillDef.spell("biped/skill/staff_cast", 15, 100, "irons_spellbooks:icicle", 6).withStatus("freeze", 40));
        m.put(Mmmo.id("thunderstorm"), SkillDef.spell("biped/skill/staff_cast", 30, 400, "irons_spellbooks:thunderstorm", 8).withStatus("shock", 40));   // 魔法使いの初期(2026-11-24)
        m.put(Mmmo.id("lightning"), SkillDef.spell("biped/skill/staff_raise", 30, 160, "irons_spellbooks:lightning_bolt", 1).withStatus("shock", 80));
        m.put(Mmmo.id("heal"), SkillDef.spell("biped/skill/staff_raise", 30, 300, "irons_spellbooks:heal", 3));
        // スキルブックで覚える(全クラス)。蘇生: 3 秒の構えの後、4 ブロック以内の戦闘不能の仲間を体力 3 割で復帰(仮の数値: 私の判断)
        m.put(Mmmo.id("revive"), SkillDef.revive("biped/skill/revive", 30, 20 * 60, 0.3F, 4F));
        // 必殺技の型の見本(P2c: 強化状態・設置・召喚。どのクラスにも割り当てていない。上級職への割り当ては P4)
        m.put(Mmmo.id("ult_state"), new SkillDef("biped/skill/staff_ultimate", SkillDef.BUFF, true, 0F, 0, 1F, 0F, 360F, 0F, 0F, 0F, 0F, 0xE8A040, "", 1,
                Optional.of(new SkillDef.Status(Mmmo.id("fervor"), 300)), new SkillDef.Extra(1F, 3, 0F, false, 0)));
        m.put(Mmmo.id("ult_field"), new SkillDef("biped/skill/staff_ultimate", SkillDef.FIELD, true, 0F, 0, 0.8F, 5F, 360F, 3F, 0F, 0F, 0F, 0xFFD24A, "", 1,
                Optional.empty(), new SkillDef.Extra(1F, 1, 0F, false, 160)));
        m.put(Mmmo.id("ult_summon"), new SkillDef("biped/skill/staff_ultimate", SkillDef.SUMMON, true, 0F, 0, 0.5F, 8F, 360F, 0F, 0F, 0F, 0F, 0x9FE0FF, "", 1,
                Optional.empty(), new SkillDef.Extra(1F, 1, 0F, false, 240)));
        // デザリアの進化で覚えるスキル(P2c。どの武器でも使える動き)
        m.put(Mmmo.id("starburst"), SkillDef.ultimateArea("biped/skill/staff_ultimate", 6.0F, 6.0F, 0F, 0.4F, 1.4F, 0x9FB4FF));
        return m;
    }

    /** スキルの定義から ID(読み込んだ表の中で同じ物。無ければ null。演出の選び分け用 2026-11-20)。 */
    @org.jetbrains.annotations.Nullable
    public static String idOf(SkillDef def) {
        if (def == null) return null;
        for (var e : LOADER.all().entrySet()) if (e.getValue() == def) return e.getKey().getPath();
        for (var e : LOADER.all().entrySet()) if (e.getValue().equals(def)) return e.getKey().getPath();
        // 威力などを変えた写し(連撃の等分・多重詠唱・持ち主ごとの調整): 動き・効果・呪文・色で
        for (var e : LOADER.all().entrySet()) {
            SkillDef d = e.getValue();
            if (d.motion().equals(def.motion()) && d.effect().equals(def.effect()) && d.spell().equals(def.spell()) && d.color() == def.color() && d.ultimate() == def.ultimate())
                return e.getKey().getPath();
        }
        return null;
    }

    /** スキルの定義。無ければ null。 */
    @Nullable
    public static SkillDef of(String id) {
        if (id == null || id.isEmpty() || !ResourceLocation.isValidPath(id)) return null;
        return LOADER.get(Mmmo.id(id));
    }
}
