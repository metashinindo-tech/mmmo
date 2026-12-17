package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.shot.MagicBolt;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.RareSkills;
import com.mmmo.skill.SkillDef;
import com.mmmo.skill.SkillDefs;
import com.mmmo.skill.Tricks;
import com.mmmo.skill.fx.SkillFx;
import com.mmmo.skill.fx.SkillFxPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 炎の演出(依頼者の指示 2026-11-23: エフェクト理論 v2 で爆裂などを作り込む)。サーバーが送る合図を確かめる(絵はクライアントの client/fx/Blaze)。
 * 爆裂 = 燃え盛る火の玉の弾と、当たりの半径の爆発。メテオ = 降る火の玉(着くまでの tick つき)と、着いた時の爆発。爆裂矢 = 火の矢と爆発。爆炎 = 炎の道。
 * どれも使った人の番号つき(他の人の演出は縮める)。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BlazeFxGameTests {

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer p = T.fakePlayer(helper, name);
        p.getInventory().clearContent();
        Progression.set(p, PlayerRpg.NEW);
        Progression.assignClass(p, ClassDefs.MAGE);
        Progression.setLevel(p, 20);
        p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
        p.setYRot(0F);
        p.setXRot(0F);
        return p;
    }

    private static List<SkillFxPayload> of(List<SkillFxPayload> sent, SkillFx.Kind kind) {
        return sent.stream().filter(p -> p.kind() == kind).toList();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void fireSkillsSendBlaze(GameTestHelper helper) {
        List<SkillFxPayload> sent = new ArrayList<>();
        SkillFx.spy = sent::add;
        ServerPlayer p = player(helper, "blaze_fx");
        Zombie z = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(2.5, 2, 7.5));
        try {
            // 爆裂: 燃え盛る火の玉、当たった所で当たりの半径の爆発
            SkillDef orb = SkillDefs.of("burst_orb");
            RareSkills.cast(helper.getLevel(), p, orb, HitGrade.HEAVY);
            var bolts = helper.getLevel().getEntitiesOfClass(MagicBolt.class, p.getBoundingBox().inflate(4));
            T.check(!bolts.isEmpty() && bolts.stream().allMatch(b -> b.style() == MagicBolt.STYLE_FIREBALL), "爆裂の弾が火の玉でない");
            bolts.forEach(MagicBolt::discard);
            sent.clear();
            RareSkills.burst(helper.getLevel(), p, orb, z.position());
            var ex = of(sent, SkillFx.Kind.EXPLOSION);
            T.check(ex.size() == 1 && ex.get(0).size() == (float) orb.radius() && ex.get(0).heavy() && ex.get(0).owner() == p.getId(), "爆裂の爆発: " + sent);
            T.check(of(sent, SkillFx.Kind.NOVA).isEmpty(), "前の衝撃の輪が残っている");
            // 爆炎: 炎の道と、始めと終わりの爆発
            sent.clear();
            p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
            RareSkills.cast(helper.getLevel(), p, SkillDefs.of("blaze_rush"), HitGrade.HEAVY);
            T.check(of(sent, SkillFx.Kind.FIRE_TRAIL).size() == 1 && of(sent, SkillFx.Kind.EXPLOSION).size() == 2, "爆炎の炎の道と爆発: " + sent);
            // 爆裂矢: 火の矢、当たると爆発
            sent.clear();
            p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
            SkillDef arrow = SkillDefs.of("explosive_arrow");
            Tricks.cast(helper.getLevel(), p, arrow, HitGrade.HEAVY);
            var arrows = helper.getLevel().getEntitiesOfClass(MagicBolt.class, p.getBoundingBox().inflate(4));
            T.check(!arrows.isEmpty() && arrows.stream().anyMatch(b -> b.style() == MagicBolt.STYLE_FIRE_ARROW), "爆裂矢が火の矢でない");
            arrows.forEach(MagicBolt::discard);
            Tricks.onBoltHit(helper.getLevel(), p, arrow, z, z.position());
            T.check(of(sent, SkillFx.Kind.EXPLOSION).size() == 1 && !of(sent, SkillFx.Kind.EXPLOSION).get(0).heavy(), "爆裂矢の爆発");
            // メテオ: 降る火の玉(着くまでの tick = 持続)、着いた時に爆発
            sent.clear();
            p.moveTo(helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
            SkillDef meteor = SkillDefs.of("meteor");
            Tricks.cast(helper.getLevel(), p, meteor, HitGrade.HEAVY);
            var falls = of(sent, SkillFx.Kind.METEOR);
            T.check(falls.size() == 1 && Math.round(falls.get(0).angle()) == meteor.extra().duration() && falls.get(0).size() == (float) meteor.radius(), "メテオの降る火の玉: " + sent);
            T.check(of(sent, SkillFx.Kind.EXPLOSION).isEmpty(), "メテオが着く前に爆発した");
        } catch (RuntimeException e) {
            SkillFx.spy = null;
            throw e;
        }
        helper.runAfterDelay(SkillDefs.of("meteor").extra().duration() + 2, () -> {
            SkillFx.spy = null;
            z.discard();
            var ex = of(sent, SkillFx.Kind.EXPLOSION);
            T.check(ex.size() == 1 && ex.get(0).heavy() && ex.get(0).owner() == p.getId(), "メテオが着いても爆発しない: " + sent);
            helper.succeed();
        });
    }
}
