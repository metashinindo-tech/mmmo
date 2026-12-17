package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.Tricks;
import com.mmmo.skill.fx.SkillFx;
import com.mmmo.skill.fx.SkillFxPayload;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** 組み合わせのエフェクト(2026-11-25。見本帳 第2版の 5 案。まず戦士の槍): 絵と粒の定義がそろい、貫き突きは前の形の突進の筋を送らない。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MixFxGameTests {

    /** 粒と炎は形ごとに 7 色 × 種類 × コマの絵がそろう(tools/gen_mix_fx.py、client/fx/PixelParticle.Shape の MIX_・FIRE_ と同じ数)。帯・岩・白の絵もある。 */
    @GameTest(template = "empty")
    public static void mixFxArtIsComplete(GameTestHelper helper) throws Exception {
        String[][] shapes = {{"mix_glint", "4"}, {"mix_spark", "3"}, {"mix_puff", "4"}, {"mix_smoke", "8"}, {"mix_arc", "4"}, {"mix_flash", "3"}, {"cyc_hit", "10"}, {"cyc_crit", "14"}, {"cyc_ring", "14"}, {"fire_tall", "32"}, {"fire_small", "26"}, {"fire_burst", "18"}};
        for (String[] sh : shapes) {
            com.google.gson.JsonObject o;
            try (InputStream in = Mmmo.class.getResourceAsStream("/assets/mmmo/particles/" + sh[0] + ".json")) {
                T.check(in != null, "粒の定義が無い: " + sh[0]);
                o = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            }
            var tex = o.getAsJsonArray("textures");
            T.check(tex.size() == 7 * Integer.parseInt(sh[1]), sh[0] + " の絵の数: " + tex.size());
            for (var t : tex) T.check(Mmmo.class.getResource("/assets/mmmo/textures/particle/" + t.getAsString().substring(5) + ".png") != null, "絵が無い: " + t);
        }
        for (String pal : new String[]{"phys", "fire", "ice", "thunder", "wind", "dark", "holy"}) for (int k = 0; k < 3; k++) {
            T.check(Mmmo.class.getResource("/assets/mmmo/textures/fx/mix/blade_" + pal + "_" + k + ".png") != null, "帯の絵が無い: " + pal + k);
            T.check(Mmmo.class.getResource("/assets/mmmo/textures/fx/mix/rock_" + pal + "_" + k + ".png") != null, "岩の絵が無い: " + pal + k);
        }
        T.check(Mmmo.class.getResource("/assets/mmmo/textures/fx/mix/white.png") != null, "白の絵が無い");
        helper.succeed();
    }

    /** 貫き突き: 線の上の敵に当たり、前の形の突進の筋(DASH)を送らない(筋は組み合わせの演出が描く)。 */
    @GameTest(template = "empty", batch = "mix_pierce")   // 線の上を 7 ブロック先まで打つので、隣のテストの敵に届かないよう単独で走らせる
    public static void piercSendsNoOldDash(GameTestHelper helper) {
        ServerPlayer w = T.fakePlayer(helper, "mix_warrior");
        w.getInventory().clearContent();
        Progression.set(w, PlayerRpg.NEW);
        Progression.assignClass(w, ClassDefs.WARRIOR);
        Progression.setLevel(w, 10);
        w.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
        w.setYRot(0F);
        w.setXRot(0F);
        Zombie near = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 2, 2.5));
        List<SkillFxPayload> sent = new ArrayList<>();
        SkillFx.spy = sent::add;
        try {
            Tricks.cast(helper.getLevel(), w, SkillDefs.of("spear_pierce"), HitGrade.HEAVY);
        } finally {
            SkillFx.spy = null;
        }
        T.check(near.getHealth() < near.getMaxHealth(), "貫き突きが当たらない");
        T.check(sent.stream().noneMatch(p -> p.kind() == SkillFx.Kind.DASH), "前の形の突進の筋を送った");
        helper.succeed();
    }

    /** 棒高跳び: 着いた所の周りの敵に当たり、前の形の筋(DASH)と着地の輪(NOVA)を送らない(演出は組み合わせの物が描く)。合図を見張る間は他のテストと並べない。 */
    @GameTest(template = "empty", timeoutTicks = 120, batch = "mix_vault")
    public static void vaultSendsNoOldFx(GameTestHelper helper) {
        ServerPlayer w = T.fakePlayer(helper, "mix_vaulter");
        w.getInventory().clearContent();
        Progression.set(w, PlayerRpg.NEW);
        Progression.assignClass(w, ClassDefs.WARRIOR);
        Progression.setLevel(w, 10);
        w.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
        w.setYRot(0F);
        w.setXRot(0F);
        Zombie near = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 2, 2.5));
        List<SkillFxPayload> sent = new ArrayList<>();
        SkillFx.spy = sent::add;
        Tricks.cast(helper.getLevel(), w, SkillDefs.of("spear_vault"), HitGrade.HEAVY);
        helper.runAfterDelay(64, () -> {   // 着地の見張りは長くて 60 tick
            SkillFx.spy = null;
            T.check(near.getHealth() < near.getMaxHealth(), "棒高跳びの着地が当たらない");
            T.check(sent.stream().noneMatch(p -> p.kind() == SkillFx.Kind.DASH || p.kind() == SkillFx.Kind.NOVA), "前の形の筋か輪を送った");
            helper.succeed();
        });
    }

    /** 重槍兵の 3 技は、前の形の筋(DASH)と光(AURA)を送らない(演出は組み合わせの物が描く)。同じ線の突進の影縫いは前のまま送る。突進で隣のテストへ入らないよう単独で走らせる。 */
    @GameTest(template = "empty", batch = "mix_lancer")
    public static void lancerSendsNoOldFx(GameTestHelper helper) {
        ServerPlayer w = T.fakePlayer(helper, "mix_lancer");
        w.getInventory().clearContent();
        Progression.set(w, PlayerRpg.NEW);
        Progression.assignClass(w, ClassDefs.WARRIOR);
        Progression.setLevel(w, 30);
        w.setYRot(0F);
        w.setXRot(0F);
        for (String id : new String[]{"lancer_charge", "lancer_brace", "lancer_ultimate", "shade_mark"}) {   // 影縫いも同じ線の突進(2026-11-25 から送らない)
            w.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
            List<SkillFxPayload> sent = new ArrayList<>();
            SkillFx.spy = sent::add;
            try {
                Tricks.cast(helper.getLevel(), w, SkillDefs.of(id), HitGrade.HEAVY);
            } finally {
                SkillFx.spy = null;
            }
            boolean old = sent.stream().anyMatch(p -> p.kind() == SkillFx.Kind.DASH || p.kind() == SkillFx.Kind.AURA);
            T.check(!old, id + " が前の形の筋か光を送った");
        }
        helper.succeed();
    }

    /** 竜跳び: 着いた所の周りの敵に当たり、前の形の筋(DASH)と着地の輪(NOVA)を送らない。合図を見張る間は他のテストと並べない。 */
    @GameTest(template = "empty", timeoutTicks = 120, batch = "mix_leap")
    public static void leapSendsNoOldFx(GameTestHelper helper) {
        ServerPlayer w = T.fakePlayer(helper, "mix_leaper");
        w.getInventory().clearContent();
        Progression.set(w, PlayerRpg.NEW);
        Progression.assignClass(w, ClassDefs.WARRIOR);
        Progression.setLevel(w, 30);
        w.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
        w.setYRot(0F);
        w.setXRot(0F);
        Zombie near = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 2, 2.5));
        List<SkillFxPayload> sent = new ArrayList<>();
        SkillFx.spy = sent::add;
        Tricks.cast(helper.getLevel(), w, SkillDefs.of("dragoon_leap"), HitGrade.HEAVY);
        helper.runAfterDelay(64, () -> {   // 着地の見張りは長くて 60 tick
            SkillFx.spy = null;
            T.check(near.getHealth() < near.getMaxHealth(), "竜跳びの着地が当たらない");
            T.check(sent.stream().noneMatch(p -> p.kind() == SkillFx.Kind.DASH || p.kind() == SkillFx.Kind.NOVA), "前の形の筋か輪を送った");
            helper.succeed();
        });
    }

    /** 鬨の声と狂戦士の 3 技は、前の形の合図(TAUNT・AURA・SLASH・NOVA)を送らない(演出は組み合わせの物が描く)。周りを打つ技なので、隣のテストの敵を巻き込まないよう単独で走らせる。 */
    @GameTest(template = "empty", batch = "mix_berserker")
    public static void berserkerSendsNoOldFx(GameTestHelper helper) {
        ServerPlayer w = T.fakePlayer(helper, "mix_berserker");
        w.getInventory().clearContent();
        Progression.set(w, PlayerRpg.NEW);
        Progression.assignClass(w, ClassDefs.WARRIOR);
        Progression.setLevel(w, 30);
        w.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
        w.setYRot(0F);
        w.setXRot(0F);
        for (String id : new String[]{"war_cry", "berserk_roar", "berserk_frenzy", "berserk_rage"}) {
            List<SkillFxPayload> sent = new ArrayList<>();
            SkillFx.spy = sent::add;
            int n;
            try {
                n = com.mmmo.skill.SkillEffects.apply(w, SkillDefs.of(id), HitGrade.HEAVY);
            } finally {
                SkillFx.spy = null;
            }
            T.check(n >= 1, id + " が出ない");
            T.check(sent.isEmpty(), id + " が前の形の合図を送った: " + sent.stream().map(p -> p.kind().name()).toList());
        }
        helper.succeed();
    }

    /** 騎士の系統: 盾突進・受け流し・癒しの祈り・乱舞・千刃は、前の形の合図(DASH・AURA・SLASH・IMPACT・NOVA)を送らない。連撃が終わるまで見張るので単独で走らせる。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "mix_knight")
    public static void knightSendsNoOldFx(GameTestHelper helper) {
        ServerPlayer w = T.fakePlayer(helper, "mix_knight");
        w.getInventory().clearContent();
        Progression.set(w, PlayerRpg.NEW);
        Progression.assignClass(w, ClassDefs.KNIGHT);
        Progression.setLevel(w, 30);
        w.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
        w.setYRot(0F);
        w.setXRot(0F);
        List<SkillFxPayload> sent = new ArrayList<>();
        SkillFx.spy = sent::add;
        for (String id : new String[]{"shield_charge", "riposte", "paladin_mend", "dual_flurry", "dual_ultimate"}) {
            w.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
            com.mmmo.skill.SkillEffects.apply(w, SkillDefs.of(id), HitGrade.HEAVY);   // 当たった数は見ない(的を置かない)
        }
        helper.runAfterDelay(140, () -> {
            SkillFx.spy = null;
            T.check(sent.stream().noneMatch(p -> p.kind() == SkillFx.Kind.DASH || p.kind() == SkillFx.Kind.AURA || p.kind() == SkillFx.Kind.SLASH
                    || p.kind() == SkillFx.Kind.IMPACT || p.kind() == SkillFx.Kind.NOVA), "前の形の合図を送った: " + sent.stream().map(p -> p.kind().name()).toList());
            helper.succeed();
        });
    }

    /** 暗殺者の系統: 影走り・煙玉・処刑・毒塗り・疫病・刃渡り・霧切は、前の形の合図を送らない(相手の所の弾けは MIX だけ)。霧切が終わるまで見張るので単独で走らせる。 */
    @GameTest(template = "empty", timeoutTicks = 160, batch = "mix_assassin")
    public static void assassinSendsNoOldFx(GameTestHelper helper) {
        ServerPlayer w = T.fakePlayer(helper, "mix_assassin");
        w.getInventory().clearContent();
        Progression.set(w, PlayerRpg.NEW);
        Progression.assignClass(w, ClassDefs.ASSASSIN);
        Progression.setLevel(w, 30);
        w.setYRot(0F);
        w.setXRot(0F);
        List<SkillFxPayload> sent = new ArrayList<>();
        SkillFx.spy = sent::add;
        for (String id : new String[]{"shadow_step", "smoke_bomb", "execute", "venom_cloud", "venom_needles", "venom_ultimate", "blade_swap", "blade_burst", "knife_rain"}) {
            w.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
            com.mmmo.skill.SkillEffects.apply(w, SkillDefs.of(id), HitGrade.HEAVY);   // 当たった数は見ない(的を置かない)
        }
        helper.runAfterDelay(60, () -> {
            SkillFx.spy = null;
            T.check(sent.stream().allMatch(p -> p.kind() == SkillFx.Kind.MIX), "前の形の合図を送った: " + sent.stream().map(p -> p.kind().name()).toList());
            helper.succeed();
        });
    }

    /** 狩人の罠: 置いた所の目印は組み合わせの合図(MIX の罠の目印)で、前の形の地面の円(CIRCLE)を送らない。 */
    @GameTest(template = "empty", batch = "mix_trap")   // 合図の見張り(SkillFx.spy)は 1 つしか無い。並べると、何 tick も見張る他のテスト(fireSkillsSendBlaze)の見張りを外してしまう
    public static void trapSendsMixMark(GameTestHelper helper) {
        ServerPlayer w = T.fakePlayer(helper, "mix_trapper");
        w.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
        List<SkillFxPayload> sent = new ArrayList<>();
        SkillFx.spy = sent::add;
        try {
            com.mmmo.skill.SkillEffects.apply(w, SkillDefs.of("hunter_trap"), HitGrade.LIGHT);
        } finally {
            SkillFx.spy = null;
        }
        T.check(sent.stream().anyMatch(p -> p.kind() == SkillFx.Kind.MIX && Math.round(p.angle()) == SkillFx.Kind.MIX_TRAP), "罠の目印の合図が無い");
        T.check(sent.stream().noneMatch(p -> p.kind() == SkillFx.Kind.CIRCLE), "前の形の地面の円を送った");
        helper.succeed();
    }

    /** 魔剣士: 属性の色の演出は組み合わせの合図(MIX の纏う光・飛ぶ斬撃)で送り、前の形の合図(AURA・SLASH・NOVA)を送らない。魔力の盾も AURA を送らない。 */
    @GameTest(template = "empty", batch = "mix_blade")
    public static void spellbladeSendsMix(GameTestHelper helper) {
        ServerPlayer w = T.fakePlayer(helper, "mix_spellblade");
        w.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
        List<SkillFxPayload> sent = new ArrayList<>();
        SkillFx.spy = sent::add;
        try {
            for (String id : new String[]{"blade_element", "blade_wave", "blade_release", "mana_shield"}) com.mmmo.skill.SkillEffects.apply(w, SkillDefs.of(id), HitGrade.HEAVY);
        } finally {
            SkillFx.spy = null;
        }
        T.check(sent.stream().anyMatch(p -> p.kind() == SkillFx.Kind.MIX && Math.round(p.angle()) == SkillFx.Kind.MIX_WAVE), "飛ぶ斬撃の合図が無い");
        T.check(sent.stream().filter(p -> p.kind() == SkillFx.Kind.MIX && Math.round(p.angle()) == SkillFx.Kind.MIX_AURA).count() == 2, "纏う光の合図が 2 つでない");
        T.check(sent.stream().allMatch(p -> p.kind() == SkillFx.Kind.MIX), "前の形の合図を送った: " + sent.stream().map(p -> p.kind().name()).toList());
        helper.succeed();
    }

    /** 職の一覧に無いスキル: 使う時の前の形の合図(輪・円・筋・光)を送らない。残してよいのは、相手の所の光(HEAL)・炎の道と爆発(Blaze)・組み合わせの合図(MIX)だけ。 */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "mix_rest")
    public static void restSendsNoOldFx(GameTestHelper helper) {
        ServerPlayer w = T.fakePlayer(helper, "mix_rest");
        w.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
        w.setYRot(0F);
        w.setXRot(0F);
        List<SkillFxPayload> sent = new ArrayList<>();
        SkillFx.spy = sent::add;
        for (String id : new String[]{"reflect_shield", "shadow_run", "ground_fissure", "time_slow", "vampiric_blade", "substitution", "aerial_slash", "charged_cannon",
                "overdrive", "clairvoyance", "time_debt", "oracle", "devour_shield", "paralyze_roar", "multi_barrier", "song_haste", "song_war"}) {
            w.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
            com.mmmo.skill.SkillEffects.apply(w, SkillDefs.of(id), HitGrade.HEAVY);
        }
        helper.runAfterDelay(40, () -> {
            SkillFx.spy = null;
            // 強化が続く間の体の光(BuffAuras。持ち主つきの AURA)は使う時の演出ではないので数えない
            T.check(sent.stream().allMatch(p -> p.kind() == SkillFx.Kind.MIX || p.kind() == SkillFx.Kind.HEAL || p.kind() == SkillFx.Kind.EXPLOSION || p.kind() == SkillFx.Kind.FIRE_TRAIL
                            || p.kind() == SkillFx.Kind.AURA && p.owner() >= 0),
                    "前の形の合図を送った: " + sent.stream().map(p -> p.kind().name()).toList());
            helper.succeed();
        });
    }

    /** 空振り: 当たりの区間の最初に何にも当たっていなければ、武器の軌跡の合図(槍は突きの筋、ほかは弧)を送る。当てた tick には送らない。 */
    @GameTest(template = "empty", batch = "mix_swing")
    public static void missSendsTrail(GameTestHelper helper) {
        ServerPlayer w = T.fakePlayer(helper, "mix_swinger");
        net.minecraft.world.InteractionHand main = net.minecraft.world.InteractionHand.MAIN_HAND;
        List<SkillFxPayload> sent = new ArrayList<>();
        SkillFx.spy = sent::add;
        try {
            w.setItemInHand(main, new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.SPEAR.get()));
            com.mmmo.combat.motion.MmmoAttackAnimation.missTrail(w, main, HitGrade.LIGHT);
            T.check(sent.size() == 1 && sent.get(0).kind() == SkillFx.Kind.MIX && Math.round(sent.get(0).angle()) == SkillFx.Kind.MIX_THRUST, "槍の空振りの合図が無い");
            w.setItemInHand(main, new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.SWORD.get()));
            com.mmmo.combat.motion.MmmoAttackAnimation.missTrail(w, main, HitGrade.HEAVY);
            T.check(sent.size() == 2 && Math.round(sent.get(1).angle()) == SkillFx.Kind.MIX_SWING && sent.get(1).heavy(), "剣の空振りの合図が無い");
            com.mmmo.combat.motion.MmmoAttackAnimation.markHit(w);
            com.mmmo.combat.motion.MmmoAttackAnimation.missTrail(w, main, HitGrade.HEAVY);
            T.check(sent.size() == 2, "当てた時にも空振りの合図を送った");
            w.setItemInHand(main, net.minecraft.world.item.ItemStack.EMPTY);
        } finally {
            SkillFx.spy = null;
        }
        helper.succeed();
    }
}
