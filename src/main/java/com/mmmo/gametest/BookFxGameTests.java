package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.fx.BookFx;
import com.mmmo.skill.fx.SkillFx;
import com.mmmo.skill.fx.SkillFxPayload;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** 見本帳のエフェクト(依頼者の決定 2026-12-23): 割り当て・絵・サーバーの合図。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BookFxGameTests {

    /** 割り当てたスキルは全部実在し、28 案は全部どこかで使う。合図の番号は往復できる。絵がそろっている。 */
    @GameTest(template = "empty")
    public static void bookFxTable(GameTestHelper helper) {
        for (String id : BookFx.all().keySet()) T.check(SkillDefs.of(id) != null, id + " というスキルが無い");
        for (BookFx.Art a : BookFx.Art.values()) {
            T.check(BookFx.all().containsValue(a), a + " を使うスキルが無い");
            T.check(BookFx.read(BookFx.BASE + a.ordinal()) == a, a + " の番号");
        }
        T.check(BookFx.read(360) == null && BookFx.read(SkillFx.Kind.MIX_SPELL) == null, "前からの合図を案の番号と読んだ");
        for (String keep : new String[]{"dragoon_gale", "dragoon_ultimate", "rift_strike", "paladin_judge", "venom_fog", "hunter_trap", "blizzard", "archmage_ultimate"}) T.check(BookFx.of(keep) == null, keep + " は今のままにする");
        for (String kind : new String[]{"bloom", "tube", "beam", "orb"}) for (String c : new String[]{"phys", "fire", "ice", "thunder", "wind", "dark", "holy"}) texture(kind + "_" + c);
        for (String n : new String[]{"pillar_fire", "pillar_dark", "pillar_phys", "bubble_0", "bubble_1", "bubble_2"}) texture(n);
        // 焼けて散る絵(client/fx/book/Ember)
        for (String kind : new String[]{"cut0", "cut1", "heavy", "lap", "line", "hit", "ring", "circle"}) for (String c : new String[]{"phys", "fire", "ice", "thunder", "wind", "dark", "holy", "soft"}) texture("../ember/" + kind + "_" + c);
        helper.succeed();
    }

    private static void texture(String name) {
        T.check(Mmmo.class.getResource(("/assets/mmmo/textures/fx/book/" + name + ".png").replace("book/../", "")) != null, name + " の絵が無い");
    }

    /** 三連矢が当たると、相手の足元へ束ね針の合図が 1 本ごとに届く。通常の矢(スキル無し)では送らない。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "book_arrow")   // 合図の見張りは 1 つしか無いので単独で
    public static void bookFxArrow(GameTestHelper helper) {
        var p = T.fakePlayer(helper, "book_archer");
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 0.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        Zombie z = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 2, 3.5));
        Vec3 foot = z.position();   // 当たると下がるので、撃つ前の足元と比べる
        List<SkillFxPayload> sent = new ArrayList<>();
        SkillFx.spy = sent::add;
        MagicBolt plain = MagicBolt.shoot(p, HitGrade.LIGHT, 0.1F);
        MagicBolt skill = MagicBolt.shoot(p, HitGrade.HEAVY, 0.1F);
        T.check(plain != null && skill != null, "弾を撃てない");
        skill.setSkill(SkillDefs.of("triple_shot"));
        helper.runAfterDelay(20, () -> {
            SkillFx.spy = null;
            var book = sent.stream().filter(q -> BookFx.read(q.angle()) != null).toList();
            T.check(book.size() == 1 && BookFx.read(book.get(0).angle()) == BookFx.Art.NEEDLES, "束ね針の合図が 1 つでない: " + sent);
            T.check(book.get(0).owner() == p.getId(), "合図の持ち主が違う: " + book.get(0) + " / " + p.getId());
            T.check(foot.distanceTo(new Vec3(book.get(0).x(), foot.y, book.get(0).z())) < 1.5 && Math.abs(book.get(0).y() - foot.y) < 2.5, "合図の場所が違う: " + book.get(0) + " / " + foot);
            helper.succeed();
        });
    }

    /** 矢の雨: 構えで狙った目の前の敵を中心に落ちる。後ろへ跳んでも、敵が動いても、当たりと絵の中心は敵の所(2026-12-23)。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "book_rain")
    public static void arrowRainOnFoe(GameTestHelper helper) {
        var p = T.fakePlayer(helper, "rain_archer");
        var def = SkillDefs.of("arrow_rain");
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 6.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        Zombie z = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 2, 9.5));
        List<SkillFxPayload> sent = new ArrayList<>();
        SkillFx.spy = sent::add;
        SkillFx.prelude(helper.getLevel(), p, def, 8);
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 1.0)));      // 後ろへ 5.5(前は、ここから 3 ブロック先に落ちて外れた)
        z.moveTo(helper.absoluteVec(new Vec3(4.0, 2, 9.5)));
        float h = z.getHealth();
        helper.runAfterDelay(8, () -> {
            SkillFx.spy = null;
            Vec3 foot = z.position();
            int hits = com.mmmo.skill.SkillEffects.apply(p, def, HitGrade.HEAVY);
            var rain = sent.stream().filter(q -> BookFx.read(q.angle()) == BookFx.Art.ARROW_RAIN).toList();
            T.check(hits >= 1 && z.getHealth() < h, "矢の雨が狙った敵に当たらない: " + hits);
            T.check(rain.size() == 1 && foot.distanceTo(new Vec3(rain.get(0).x(), foot.y, rain.get(0).z())) < 0.6, "降る矢の中心が敵の所でない: " + rain + " / " + foot);
            helper.succeed();
        });
    }

    /** 踏み込みで通り抜けた相手だけを「後ろにした敵」と読む(前の敵・横に離れた敵・動いていない時は違う)。 */
    @GameTest(template = "empty")
    public static void passedFoe(GameTestHelper helper) {
        Vec3 a = new Vec3(0, 64, 0), b = new Vec3(0, 64, 6);
        T.check(com.mmmo.skill.SkillEffects.passed(a, b, new Vec3(0.3, 64, 3), 0.6), "通り抜けた敵を見落とす");
        T.check(!com.mmmo.skill.SkillEffects.passed(a, b, new Vec3(0, 64, 7), 0.6), "前の敵を通り抜けたと読む");
        T.check(!com.mmmo.skill.SkillEffects.passed(a, b, new Vec3(4, 64, 3), 0.6), "横の敵を通り抜けたと読む");
        T.check(!com.mmmo.skill.SkillEffects.passed(a, b, new Vec3(0, 64, -3), 0.6), "始まりより後ろの敵を通り抜けたと読む");
        T.check(!com.mmmo.skill.SkillEffects.passed(a, a, new Vec3(0, 64, -0.5), 0.6), "動いていないのに通り抜けたと読む");
        for (int i = 0; i < 3; i++) T.check(Mmmo.class.getResource("/assets/mmmo/textures/fx/mix/crystal_" + i + ".png") != null, "氷の結晶の絵が無い");
        helper.succeed();
    }
}
