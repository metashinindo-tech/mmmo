package com.mmmo.client.fx;

import com.mmmo.mob.fx.MobFx;
import com.mmmo.skill.fx.SkillFx;
import com.mmmo.core.registry.ModParticles;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * スキルごとの演出の組み立て(依頼者の指示 2026-11-20「全スキルのエフェクトを自作して凝って」)。部品は SkillShows.S。
 * 時刻: s.e() = 効果が出る時(それより前は構え)、s.h(i) = 連撃の i 番目の当たり(剣の頂点)。弧の角度は体の向きから(+ = 左)、roll は弧の面の傾き。
 */
final class SkillShowRecipes {

    private static final int GOLD = 0xFFD86A, RED = 0xFF3B30, DUST = MobFxClient.DUST, SHADOW = 0x2A1E3A, POISON = 0x7AC84A, HOLY = 0xFFF1B0, ICE = 0xA8E4FF;

    private SkillShowRecipes() {}

    static void register(BiConsumer<String, Consumer<SkillShows.S>> put) {
        // ================================================================== 騎士・城塞・聖騎士(剣と盾)
        put.accept("shield_bash", MixFx::shieldBash);   // 組み合わせのエフェクト(2026-11-25)
        put.accept("bastion_quake", MixFx::quake);
        put.accept("shield_charge", s -> MixFx.shieldCharge(s, Math.max(4F, s.p.radius())));
        put.accept("knight_taunt", MixFx::taunt);
        put.accept("bastion_wall", MixFx::bastionWall);
        put.accept("riposte", MixFx::riposte);
        put.accept("devour_shield", MixFx::bladeReady);   // 構えのきらめきだけ。膜は WardRender(2026-12-08)
        put.accept("paralyze_roar", MixFx::taunt);
        put.accept("sword_lunge", MixFx::lunge);
        put.accept("paladin_smite", MixFx::smite);
        put.accept("paladin_mend", MixFx::mend);
        put.accept("sword_whirl", s -> MixFx.whirl(s, false));
        put.accept("golden_storm", s -> MixFx.whirl(s, true));
        put.accept("sword_rising", MixFx::rising);
        put.accept("sword_wave", MixFx::swordWave);
        put.accept("sword_ultimate", MixFx::skyRend);
        put.accept("bastion_ultimate", MixFx::fortress);
        put.accept("ult_field", MixFx::judgment);
        put.accept("paladin_judge", MixFx::judgment);   // 裁きの陣の弱い版(2026-12-12)

        // ================================================================== 戦士・竜騎士・重槍兵(槍)
        put.accept("spear_pierce", s -> MixFx.pierce(s, Math.max(5F, s.p.radius()) + 2F));   // 組み合わせのエフェクト(2026-11-25)
        put.accept("lancer_charge", s -> MixFx.charge(s, Math.max(6F, s.p.radius()) + Math.max(0F, s.p.forward())));   // 組み合わせのエフェクト(2026-11-25)
        put.accept("lancer_brace", s -> MixFx.brace(s, Math.max(5F, s.p.radius())));
        put.accept("spear_sweep", MixFx::sweep);   // 組み合わせのエフェクト(2026-11-25)
        put.accept("dragoon_gale", MixFx::gale);
        put.accept("dragoon_ultimate", MixFx::fall);
        put.accept("dragoon_leap", MixFx::leap);
        put.accept("spear_vault", MixFx::vault);   // 組み合わせのエフェクト(2026-11-25)
        put.accept("lancer_ultimate", MixFx::rally);
        put.accept("hunter_instinct", s -> MixFx.pierce(s, Math.max(5F, s.p.radius()) + Math.max(0F, s.p.forward())));

        // ================================================================== 暗殺者・影刃・毒術師(短剣)
        put.accept("shadow_step", MixFx::shadowStep);   // 組み合わせのエフェクト(2026-11-25)
        put.accept("gale_charge", s -> MixFx.shadeMark(s, Math.max(4F, s.p.radius() + s.p.forward())));
        put.accept("blaze_rush", MixFx::shadowStep);
        put.accept("smoke_bomb", MixFx::smokeBomb);
        put.accept("venom_edge", MixFx::venomEdge);
        put.accept("venom_cloud", MixFx::venomCoat);
        put.accept("venom_needles", MixFx::venomBurst);
        put.accept("venom_ultimate", MixFx::plague);
        put.accept("shade_flurry", MixFx::shadeFlurry);
        put.accept("shade_mark", s -> MixFx.shadeMark(s, Math.max(5F, s.p.radius()) + Math.max(0F, s.p.forward())));
        put.accept("assassin_ultimate", MixFx::flashKill);
        put.accept("shadow_ultimate", MixFx::thousandShades);
        put.accept("execute", MixFx::execute);
        put.accept("necro_march", s -> MixFx.necro(s, true));
        put.accept("necro_raise", s -> MixFx.necro(s, false));
        put.accept("spirit_storm", MixFx::fourStorm);
        put.accept("necro_burst", s -> MixFx.order(s, false));
        put.accept("necro_eternal", s -> MixFx.necro(s, false));   // 永続化: 魂の渦(亡骸起こしと同じ。2026-11-28)
        put.accept("summon_charge", s -> MixFx.order(s, true));
        put.accept("spirit_shift", MixFx::command);
        put.accept("spirit_call", MixFx::summon);
        put.accept("summon_shield", MixFx::summon);
        put.accept("summon_blade", MixFx::summon);
        put.accept("summon_fists", MixFx::summon);
        put.accept("summon_crystal", MixFx::summon);
        put.accept("summon_beast", MixFx::summon);
        put.accept("blade_release", MixFx::bladeReady);
        put.accept("blade_wave", MixFx::bladeReady);
        put.accept("blade_element", MixFx::bladeReady);
        put.accept("gravity_fissure", s -> MixFx.spell(s, 0x9A5CF0));
        put.accept("magic_missile", s -> MixFx.spell(s, 0x9A5CF0));
        put.accept("gust", s -> MixFx.spell(s, 0x68CC82));
        put.accept("sunbeam", s -> MixFx.spell(s, 0xFFC850));
        put.accept("frostwave", s -> MixFx.spell(s, 0x62BCF0));
        put.accept("ice_spikes", s -> MixFx.spell(s, 0x62BCF0));
        put.accept("blizzard", s -> MixFx.spell(s, 0x62BCF0));
        put.accept("ray_of_frost", s -> MixFx.spell(s, 0x62BCF0));
        put.accept("shockwave", s -> MixFx.spell(s, 0xF4E03E));
        put.accept("ball_lightning", s -> MixFx.spell(s, 0xF4E03E));
        put.accept("chain_lightning", s -> MixFx.spell(s, 0xF4E03E));
        put.accept("thunderstorm", s -> MixFx.spell(s, 0xF4E03E));
        put.accept("firecracker", s -> MixFx.spell(s, 0xFF7A2A));
        put.accept("blade_swap", MixFx::knifeStep);   // 入れ替え: 元の所の煙 → 移った先までの筋 → 三日月(2026-11-27)
        put.accept("knife_rain", MixFx::mistCut);
        put.accept("rift_strike", s -> {
            int e = s.e();
            s.gather(e, s.at(0.5, 1.2, 0), 1.2, 14, 6, 0x9A4AE0);
            s.sigil(e, s.at(0, 0, 0), 1.0F, 20, 0x9A4AE0);
        });
        put.accept("shadow_run", MixFx::vanish);
        put.accept("substitution", s -> MixFx.bless(s, 0, false, false));

        // ================================================================== 双剣士(二刀)
        put.accept("dual_cross", MixFx::dualCross);
        put.accept("dual_parry", MixFx::dualFlurry);
        put.accept("dual_rise", MixFx::dualFlurry);
        put.accept("dual_flurry", MixFx::dualFlurry);
        put.accept("dual_ultimate", MixFx::thousand);

        // ================================================================== 弓
        put.accept("triple_shot", s -> MixFx.shots(s, 3, 0.12));   // 組み合わせのエフェクト(2026-11-26)
        put.accept("hunter_volley", s -> MixFx.stepShot(s, 0.26));
        put.accept("sniper_volley", s -> MixFx.shots(s, 1, 0));
        put.accept("ace_card", s -> MixFx.shots(s, 3, 0.2));
        put.accept("explosive_arrow", MixFx::fireArrow);
        put.accept("backstep_shot", s -> MixFx.stepShot(s, 0.2));
        put.accept("leap_shot", MixFx::leapShot);
        put.accept("sniper_shot", MixFx::sniperShot);
        put.accept("sniper_quick", s -> MixFx.bless(s, 1, false, false));   // 早撃ち(2026-11-28)
        put.accept("mana_release", MixFx::arcaneBurst);   // 魔力の全放出: 長い溜めの間 杖に光が集まり、前で炸裂する(2026-11-28)
        put.accept("bastion_cover", MixFx::cover);   // 駆けつけ(2026-11-28)
        put.accept("lancer_stake", MixFx::quake);   // 杭打ち: 突き立てた所から地を揺らす輪(2026-11-28)
        put.accept("shadow_veil", MixFx::vanish);   // 影の帳(2026-11-28)
        put.accept("spell_pact", s -> MixFx.bless(s, 1, false, false));   // 血魔の契り(2026-11-28)
        put.accept("magi_guard", MixFx::bladeReady);   // 構えのきらめきだけ。膜は WardRender(2026-12-08)
        put.accept("blade_walk", MixFx::knifeStep);   // 刃渡り: 元の所の煙 → 刃までの筋 → 斬り(2026-11-28)
        put.accept("blade_burst", MixFx::bladeBurst);   // 爆ぜ刃(2026-11-28)
        put.accept("dragoon_wing", MixFx::wing);   // 竜翼(2026-12-17。投げ槍と置き換え)
        put.accept("archer_ultimate", MixFx::cometArrow);
        put.accept("sniper_ultimate", MixFx::starPierce);
        put.accept("arrow_rain", MixFx::arrowRain);
        put.accept("hunter_trap", MixFx::setTrap);
        // 罠の嵐(2026-11-25: 狩りの驟雨から置き換え): 自分の周りの紋と土煙。爆発は罠ごとにサーバーから(skill/JobSkills)
        put.accept("hunter_ultimate", MixFx::trapStorm);
        put.accept("hunter_blast", MixFx::setTrap);
        put.accept("bard_valor", s -> MixFx.song(s, false));
        put.accept("bard_calm", s -> MixFx.song(s, false));
        put.accept("bard_finale", s -> MixFx.song(s, true));
        put.accept("dragon_song", s -> MixFx.bless(s, 2, true, true));   // 龍の歌: 仲間を起こす光(聖別と同じ。2026-11-28)
        // 2026-11-27 の 3 つ目のスキル(演出は近い技の物を使う)
        put.accept("bone_roar", MixFx::bloodRoar);
        put.accept("paladin_consecrate", s -> MixFx.bless(s, 2, true, true));
        put.accept("hunter_hound", s -> MixFx.song(s, false));
        put.accept("venom_fog", MixFx::plague);
        put.accept("time_prayer", s -> MixFx.bless(s, 1, false, false));
        put.accept("spirit_shield", MixFx::summon);
        put.accept("puppet_repair", MixFx::mend);   // 歌の一撃: 貫く一矢の光(2026-11-27)

        // ================================================================== 魔導士・大魔導・賢者(杖)
        put.accept("firebolt", s -> MixFx.spell(s, 0xFF7A2A));
        put.accept("icicle", s -> MixFx.spell(s, 0x62BCF0));
        put.accept("lightning", s -> MixFx.spell(s, 0xF4E03E));
        // 雷の印: Iron's Spells のライトニングボルト(雷そのものは呪文の演出。2026-11-24)
        put.accept("thunder_mark", s -> MixFx.spell(s, 0xF4E03E));
        put.accept("meteor", s -> MixFx.spell(s, 0xFF7A2A));
        put.accept("arcane_burst", MixFx::arcaneBurst);
        put.accept("burst_orb", s -> MixFx.spell(s, s.c));
        put.accept("starburst", MixFx::starburst);   // 組み合わせのエフェクト(2026-11-26)
        put.accept("archmage_ultimate", MixFx::starField);
        put.accept("mana_shield", MixFx::bladeReady);   // 構えのきらめきだけ。膜は WardRender(2026-12-08)
        put.accept("multi_barrier", MixFx::bladeReady);   // 構えのきらめきだけ。膜は WardRender(2026-12-08)
        put.accept("reflect_shield", MixFx::bladeReady);   // 構えのきらめきだけ。膜は WardRender(2026-12-08)
        put.accept("heal", s -> MixFx.bless(s, 0, false, false));
        put.accept("sage_light", s -> MixFx.bless(s, 0, false, false));
        put.accept("sage_ultimate", s -> MixFx.bless(s, 4, true, true));
        put.accept("sage_ward", MixFx::bladeReady);   // 構えのきらめきだけ。膜は WardRender(2026-12-08)
        put.accept("revive", s -> MixFx.bless(s, 2, true, false));
        put.accept("ult_state", s -> MixFx.bless(s, 3, true, true));
        put.accept("ult_summon", MixFx::summon);
        put.accept("time_slow", MixFx::warCry);
        put.accept("time_debt", MixFx::warCry);
        put.accept("clairvoyance", s -> MixFx.bless(s, 0, false, false));
        put.accept("oracle", s -> MixFx.bless(s, 1, true, false));
        put.accept("overdrive", s -> MixFx.bless(s, 0, true, false));
        put.accept("madness", s -> MixFx.bless(s, 1, true, false));
        put.accept("vampiric_blade", s -> MixFx.bless(s, 0, false, false));
        put.accept("war_cry", MixFx::warCry);   // 組み合わせのエフェクト(2026-11-25)
        put.accept("berserk_roar", MixFx::bloodRoar);
        put.accept("berserk_frenzy", MixFx::frenzy);
        put.accept("berserk_rage", MixFx::rage);
        put.accept("chain_pull", MixFx::chain);
        put.accept("charged_cannon", MixFx::cannon);
        put.accept("ground_fissure", MixFx::fissure);
        put.accept("aerial_slash", MixFx::aerial);
        put.accept("song_haste", s -> MixFx.song(s, false));
        put.accept("song_mana", s -> MixFx.song(s, false));
        put.accept("song_rest", s -> MixFx.song(s, false));
        put.accept("song_war", s -> MixFx.song(s, false));

        // ================================================================== 傀儡子
        put.accept("puppet_call", MixFx::summon);
        put.accept("puppet_mode", MixFx::command);
        put.accept("puppet_burst", s -> MixFx.order(s, true));
    }

    private static int WHITE() {
        return 0xFFFFFF;
    }

    // ---- 共通の組み立て

    /** 着地した(竜跳び・棒高跳び)。一度だけ true(続く呼び出しは false)。 */
    private static final java.util.Map<Integer, Long> LANDED = new java.util.HashMap<>();

    static boolean landed(SkillShows.S s) {
        var e = s.level.getEntity(s.p.entity());
        if (e == null) return false;
        long now = s.level.getGameTime();
        Long prev = LANDED.get(e.getId());
        if (prev != null && now - prev < 40) return false;
        if (!e.onGround()) return false;
        LANDED.put(e.getId(), now);
        return true;
    }

    /** 挑発: 怒りの咆哮と重なる輪、頭上の閃き、足元の紋。 */
    private static void taunt(SkillShows.S s, int color, float k) {
        int e = s.e();
        float r = Math.max(4F, s.p.radius()) * k;
        s.kind(e, SkillFx.Kind.TAUNT, s.at(0, 0, 0), s.yaw, r, 0, color, s.ult);
        for (int i = 0; i < 3; i++) s.ring(e + i * 4, s.at(0, 0, 0), r * (0.45F + 0.3F * i), 14, color, 0.9F);
        s.sigil(e, s.at(0, 0, 0), 1.4F, 30, color);
        s.flash(e, s.at(0.3, 2.4, -0.3), 1.8F, MobFxClient.mix(color, 0xFFFFFF, 0.5F));
        s.streaks(e, s.at(0, 2.2, 0), 14, 0.4, 0.4, color);
        s.shake(e, 0.6F, 6);
    }

    /** 突き: 構えの光 → 切っ先から前へ螺旋と光の筋 → 先の閃き。 */
    private static void thrust(SkillShows.S s, int color, float len, boolean heavy) {
        int e = s.e();
        int hot = MobFxClient.mix(color, 0xFFFFFF, 0.55F);
        s.gather(Math.max(0, e - 6), s.at(0.5, 1.2, -0.2), 1.4, 14, 5, hot);
        s.spiral(e, s.at(0.6, 1.2, 0), s.at(len, 1.2, 0), 0.25, 3, 2, hot);
        s.jet(e, s.at(0.8, 1.2, 0), s.look(), 18, 0.9, 0.05, hot);
        s.flash(e + 1, s.at(len - 0.5, 1.2, 0), heavy ? 3F : 2F, hot);
        s.ring(e + 1, s.at(len - 0.5, 0, 0), 1.4F, 10, color, 0.8F);
        s.shake(e, heavy ? 1.2F : 0.5F, 5);
    }

    /** 線の突進(貫き突き・重突進): 足元の土煙、通った線の残光と螺旋、先の閃き。 */
    private static void pierce(SkillShows.S s, int color, float len) {
        int e = s.e();
        int hot = MobFxClient.mix(color, 0xFFFFFF, 0.55F);
        s.gather(Math.max(0, e - 6), s.at(0.8, 1.1, 0), 1.6, 16, 5, hot);
        Vec3 a = s.at(0, 0, 0), b = s.at(len, 0, 0);
        s.trail(e, a, b, 3, hot);
        s.spiral(e, a.add(0, 1.1, 0), b.add(0, 1.1, 0), 0.4, 4, 3, color);
        s.jet(e + 2, b.add(0, 1.1, 0), s.look(), 18, 0.9, 0.08, hot);
        s.flash(e + 3, b.add(0, 1.1, 0), 2.4F, hot);
        s.ring(e + 3, b, 1.8F, 10, color, 0.9F);
        s.mob(e, MobFx.Kind.DUST, a, 1.2F, DUST);
        s.shake(e + 2, 0.8F, 6);
    }

    /** 流星槍: 狙いの二突き(小さな閃き)→ 深い構えの光 → 流星のような一突き(長い螺旋・残光・大きな閃き)。 */
    private static void meteorThrust(SkillShows.S s, int color) {
        int e = s.e();
        int hot = MobFxClient.mix(color, 0xFFFFFF, 0.55F);
        int t1 = Math.max(0, e - 15), t2 = Math.max(0, e - 11);
        for (int t : new int[]{t1, t2}) {
            s.jet(t, s.at(1.6, 1.2, 0), s.look(), 8, 0.6, 0.05, hot);
            s.flash(t, s.at(2.4, 1.2, 0), 1.2F, hot);
        }
        s.sigil(Math.max(0, e - 8), s.at(0, 0, 0), 1.8F, 14, color);
        s.gather(Math.max(0, e - 8), s.at(0.4, 1.2, 0), 2.4, 30, 7, hot);
        s.spiral(e, s.at(0.6, 1.2, 0), s.at(9, 1.2, 0), 0.5, 5, 3, hot);
        s.spiral(e + 1, s.at(0.6, 1.2, 0), s.at(9, 1.2, 0), 0.9, 3, 4, color);
        s.trail(e, s.at(0, 0, 0), s.at(9, 0, 0), 3, hot);
        s.jet(e, s.at(1, 1.2, 0), s.look(), 30, 1.5, 0.05, hot);
        s.flash(e + 2, s.at(5, 1.2, 0), 4F, hot);
        s.ring(e + 2, s.at(4, 0, 0), Math.max(5F, s.p.radius()), 20, color, 0.9F);
        s.drift(e + 2, s.at(4.5, 0.8, 0), 2.5, 30, 30, hot, ModParticles.FX_GLINT.get());
        s.shake(e, 2.0F, 12);
    }

    /** 千の影・絶影: 暗い構え → 体の周りに影の刃が四方から走る → 紫の柱と輪。 */
    private static void thousandShadows(SkillShows.S s, int color, int blades) {
        int e = s.e();
        int hot = MobFxClient.mix(color, 0xFFFFFF, 0.5F);
        s.smoke(0, s.at(0, 0, 0), 1.0, 14, SHADOW);
        s.gather(0, s.at(0, 1.0, 0), 3.0, 30, Math.max(4, e), color);
        for (int i = 0; i < blades; i++) {
            float base = i * 360F / blades;
            s.arc(e + i / 2, base - 60, base + 60, (float) s.r(-60, 60), (float) s.r(2.4, 3.8), (float) s.r(0.6, 1.6), 1, i % 2 == 0 ? hot : color);
        }
        s.flash(e + 2, s.at(0, 1.1, 0), 4F, hot);
        s.pillar(e + 2, s.at(0, 0, 0), 4, 2.0, 24, color);
        s.ring(e + 2, s.at(0, 0, 0), Math.max(4F, s.p.radius()), 18, hot, 1F);
        s.smoke(e + 4, s.at(0, 0, 0), Math.max(3F, s.p.radius()) * 0.7, 20, SHADOW);
        s.shake(e + 2, 1.8F, 12);
    }

    /** 矢を放つ: 弓の先の閃きと、矢の数だけ前へ走る光(開き spread 度)。 */
    private static void volley(SkillShows.S s, int n, float spread, int color) {
        int e = s.e();
        int hot = MobFxClient.mix(color, 0xFFFFFF, 0.55F);
        Vec3 bow = s.at(0.8, 1.45, 0);
        s.flash(e, bow, 1.6F, hot);
        for (int k = 0; k < n; k++) {
            double a = Math.toRadians(s.yaw + (k - (n - 1) / 2.0) * spread);
            Vec3 dir = new Vec3(-Math.sin(a), 0.02, Math.cos(a));
            s.jet(e + k % 2, bow, dir, 6, 1.4, 0.02, hot);
            s.ring(e, bow.add(dir.scale(0.6)).subtract(0, 1.4, 0), 0.6F, 6, color, 0.6F);
        }
    }

    /** 流星矢・星穿ち: 長い溜めの光 → 弓から長く伸びる螺旋と光条。 */
    private static void comet(SkillShows.S s, int color, double len) {
        int e = s.e();
        int hot = MobFxClient.mix(color, 0xFFFFFF, 0.55F);
        Vec3 bow = s.at(0.8, 1.45, 0);
        s.sigil(0, s.at(0, 0, 0), 1.8F, e + 10, color);
        s.gather(0, bow, 2.6, 40, Math.max(6, e), hot);
        s.flash(e, bow, 3F, hot);
        s.spiral(e, bow, s.at(len, 1.45, 0), 0.4, len / 2, 4, hot);
        s.spiral(e + 1, bow, s.at(len, 1.45, 0), 0.8, len / 4, 5, color);
        s.jet(e, bow, s.look(), 30, 1.8, 0.03, hot);
        s.shake(e, 1.4F, 10);
    }

    /** 唱える: 足元の紋と杖の先へ集まる光、そのあと呪文の形(body)。 */
    private static void cast(SkillShows.S s, int color, Runnable body) {
        int e = s.e();
        int hot = MobFxClient.mix(color, 0xFFFFFF, 0.55F);
        s.sigil(0, s.at(0, 0, 0), 1.4F, e + 14, color);
        s.gather(0, s.at(0.8, 1.6, 0.3), 1.6, 18, Math.max(3, e), hot);
        s.flash(e, s.at(0.8, 1.6, 0.3), 1.6F, hot);
        body.run();
    }

    /** 星降り・星導の奔流: 大きな紋 → 空から星が降り続け → 光の柱と揺れ。 */
    private static void starRain(SkillShows.S s, int color) {
        int e = s.e();
        float r = Math.max(5F, s.p.radius());
        Vec3 t = s.at(Math.max(2F, s.p.forward()), 0, 0);
        s.sigil(0, t, r, e + 60, color);
        s.gather(0, s.at(0.8, 1.6, 0.3), 2.0, 24, Math.max(4, e), color);
        for (int k = 0; k < 3; k++) s.kind(e + k * 8, SkillFx.Kind.STARFALL, t, r, 0);
        s.pillar(e, t, 9, r * 0.3, 40, MobFxClient.mix(color, 0xFFFFFF, 0.5F));
        s.shake(e, 1.4F, 24);
    }

    /** 守り: 体を巻く光、前に開く光の扇、足元の紋。 */
    private static void shieldUp(SkillShows.S s, int color) {
        int e = s.e();
        s.sigil(e, s.at(0, 0, 0), 1.4F, 30, color);
        s.aura(e, s.at(0, 0, 0), 0.9, 2.3, 36, color);
        s.ring(e, s.at(0, 1.0, 0), 1.2F, 12, color, 0.9F);
        s.flash(e, s.at(0, 1.2, 0), 2F, MobFxClient.mix(color, 0xFFFFFF, 0.6F));
    }

    /** 癒やし: 柔らかな紋と光の柱、立ちのぼる光の粒。 */
    private static void heal(SkillShows.S s, int color, float r) {
        int e = s.e();
        s.sigil(0, s.at(0, 0, 0), Math.max(1.6F, r * 0.5F), e + 24, color);
        s.kind(e, SkillFx.Kind.HEAL, s.at(0, 0, 0), r, 0);
        s.pillar(e, s.at(0, 0, 0), 4, 0.7, 30, MobFxClient.mix(color, 0xFFFFFF, 0.5F));
        s.drift(e, s.at(0, 0, 0), r, 30, 36, color, ModParticles.FX_GLINT.get());
    }

    /** 時の術: 時計の文字盤のような紋(回る二重の輪と針の光)と、ゆっくり漂う粒。 */
    private static void clock(SkillShows.S s, int color) {
        int e = s.e();
        s.sigil(e, s.at(0, 0, 0), 3.0F, 60, color);
        s.sigil(e + 6, s.at(0, 0, 0), 1.6F, 50, MobFxClient.mix(color, 0xFFFFFF, 0.5F));
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            s.flash(e + i, s.at(Math.cos(a) * 3.0, 0.2, Math.sin(a) * 3.0), 0.8F, color);
        }
        s.drift(e, s.at(0, 0.5, 0), 3, 30, 60, color, ModParticles.FX_MOTE.get());
    }

    /** 歌: 足元から広がる音の粒(前の形)に、輪と漂う光。 */
    private static void song(SkillShows.S s, int color) {
        int e = s.e();
        s.kind(e, SkillFx.Kind.SONG, s.at(0, 0, 0), s.yaw, 6F, 0, color, false);
        for (int i = 0; i < 3; i++) s.ring(e + i * 6, s.at(0, 0, 0), 3F + i * 1.5F, 16, color, 0.7F);
        s.drift(e, s.at(0, 1.0, 0), 2.5, 24, 40, color, ModParticles.FX_GLINT.get());
    }
}
