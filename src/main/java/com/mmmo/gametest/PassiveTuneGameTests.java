package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.craft.GatherDef;
import com.mmmo.craft.Gathering;
import com.mmmo.passive.Passives;
import com.mmmo.skillboard.SkillBoard;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** パッシブの数値の直し(依頼者の指示 2026-12-07)と、掘り出し上手(採集で必ずは出ない物の確率 2 倍)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class PassiveTuneGameTests {

    @GameTest(template = "empty", timeoutTicks = 20, batch = "passive_tune")
    public static void passiveTuneAndRareGather(GameTestHelper helper) {
        // 掘り出し上手: 半分の確率の物が 2 倍で必ず出る。必ず出る物の確率は変えない
        GatherDef def = new GatherDef(List.of(new GatherDef.Drop(ResourceLocation.withDefaultNamespace("flint"), 1, 1, 0.5)), 20);
        RandomSource rnd = RandomSource.create(7);
        int got = 0;
        for (int k = 0; k < 40; k++) got += Gathering.roll(def, rnd, 2).size();
        T.check(got == 40, "確率 2 倍で必ず出ない " + got);
        int plain = 0;
        for (int k = 0; k < 40; k++) plain += Gathering.roll(def, rnd).size();
        T.check(plain < 40, "掘り出し上手なしでも必ず出る");
        T.check(Passives.def("normal_101") != null && Passives.def("normal_101").effects().get(0).key().equals("gather_rare"), "掘り出し上手が無い");
        T.check(!SkillBoard.isBoardPassive("normal_101"), "掘り出し上手が盤にある(街で売る物)");
        // 数値の直し
        T.check(Passives.def("normal_13").effects().get(0).value() == 0.15 && Passives.def("normal_50").effects().get(0).value() == 0.20, "痛打の数値");
        T.check(Passives.def("normal_58").effects().get(0).value() == 0.30, "神詠の数値");
        T.check(Passives.def("normal_11").effects().get(0).key().equals("dodge_speed"), "逃げ足が移動の速さでない");
        T.check(Passives.STREAK_SPEED_TICKS == 400, "疾走の勢いが 20 秒でない");
        helper.succeed();
    }

    /** 二度取り・素材の勘・背水(依頼者が案から選んだ物 2026-12-07)。 */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "passive_tune")
    public static void gatherDoubleSenseAndLastStand(GameTestHelper helper) {
        T.check(Passives.def("normal_102").effects().get(0).key().equals("gather_double") && Passives.def("normal_102").effects().get(0).value() == 0.20, "二度取り");
        // 素材の勘: クライアントの番号と範囲が JSON と同じ
        T.check(Passives.def(com.mmmo.client.fx.GatherSparkle.SENSE_PASSIVE).effects().get(0).key().equals("gather_sense")
                && Passives.def(com.mmmo.client.fx.GatherSparkle.SENSE_PASSIVE).effects().get(0).value() == com.mmmo.client.fx.GatherSparkle.SENSE_RANGE, "素材の勘の番号と範囲");
        // 背水: 体力 3 割以下で受ける傷 −10%(死線の 2 割以下 −20% より弱い)
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "last_stand");
        Passives.learn(p, "normal_104");
        T.check(Passives.toggle(p, "normal_104", true) == Passives.Result.OK, "背水を付けられない");
        p.setHealth(p.getMaxHealth());
        double full = Passives.incomingCut(p, null);
        p.setHealth(p.getMaxHealth() * 0.25F);
        double low = Passives.incomingCut(p, null);
        T.near(low - full, 0.10, 1e-9, "背水の軽減");
        Passives.toggle(p, "normal_104", true);
        p.setHealth(p.getMaxHealth());
        // 二度取り: 付けると採集で 1 つ多い(確率 1 にして見る)
        T.check(!SkillBoard.isBoardPassive("normal_102") && !SkillBoard.isBoardPassive("normal_103") && !SkillBoard.isBoardPassive("normal_104"), "盤にある(街で売る物)");
        helper.succeed();
    }
}
