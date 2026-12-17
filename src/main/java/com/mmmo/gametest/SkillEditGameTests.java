package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobDef;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillLoadout;
import com.mmmo.skill.SkillRunner;
import com.mojang.serialization.JsonOps;
import com.google.gson.JsonParser;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * スキル編集(依頼者の指示 2026-11-13): 空いた枠に覚えたスキルのどれを入れるか選ぶ・外す・忘れる。
 * 固有スキルも付け外しできる(2026-11-22。忘れられない)。デザリアの能力のスキルは忘れられない。古い記録は固有スキル → 覚えた順で枠に入る。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SkillEditGameTests {

    private static List<String> join(List<String> a, List<String> b) {
        List<String> out = new java.util.ArrayList<>(a);
        out.addAll(b);
        return out;
    }

    /** 魔導士の「装備のスキルの傷 % がどのスキルでも 2 倍」は外した(依頼者の指示 2026-11-27)。魔法のスキルの時だけ 2 倍は誰でも同じ。 */
    @GameTest(template = "empty")
    public static void mageDoublesSpellPct(GameTestHelper helper) {
        T.near(com.mmmo.skill.MagicSkills.spellPct(0.2, true), 0.4, 1e-9, "魔法のスキルの倍率");
        T.near(com.mmmo.skill.MagicSkills.spellPct(0.2, false), 0.2, 1e-9, "魔法でないスキルの倍率");
        helper.succeed();
    }

    /** 並びの決まり(純関数): 入れる・入れ替える・外す。 */
    @GameTest(template = "empty")
    public static void loadoutRules(GameTestHelper helper) {
        T.check(SkillLoadout.padded(List.of("a"), 2).equals(List.of("a", "")), "空き枠を足す");
        T.check(SkillLoadout.equip(List.of("a", "b", "c"), 2, "c", 0).equals(List.of("c", "b", "a")), "後ろの物を入れると、元の物は後ろへ");
        T.check(SkillLoadout.equip(List.of("a", "b"), 2, "b", 0).equals(List.of("b", "a")), "別の枠に入っている物は入れ替える");
        T.check(SkillLoadout.equip(List.of("", "b"), 2, "c", 0).equals(List.of("c", "b")), "空き枠へ入れる");
        T.check(SkillLoadout.clear(List.of("a", "b"), 2, 0).equals(List.of("", "b", "a")), "外した物は後ろへ");
        ClassDef two = new ClassDef(Mmmo.id("sword"), 1F, 100F, 2F, 0.05F, 1.5F, List.of("x", "y"), "ult1");
        T.check(JobDef.skills(two, JobDef.NONE, List.of("", "q"), List.of("q")).equals(List.of("", "q", "", "")), "空き枠は空きのまま: " + JobDef.skills(two, JobDef.NONE, List.of("", "q"), List.of("q")));
        T.check(SkillLoadout.free(two, JobDef.NONE) == 4 && JobDef.fixed(two, JobDef.NONE).equals(List.of("x", "y")), "付け外しできる枠の数(固有も外せる: 2026-11-22)");
        List<String> knight = JobDef.fixed(ClassDefs.of(ClassDefs.KNIGHT), JobDef.NONE);
        // 版 3 の記録は、固有スキル → 覚えた順で枠へ(今までと同じ並び)
        PlayerRpg v3 = PlayerRpg.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"version\": 3, \"class\": \"knight\", \"learned\": [\"revive\", \"desaria_cut\"]}")).getOrThrow();
        T.check(v3.equipped().equals(join(knight, List.of("revive"))), "版 3 の枠(デザリアのスキルは消える: 2026-11-19): " + v3.equipped());
        PlayerRpg noVersion = PlayerRpg.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"class\": \"knight\", \"learned\": [\"revive\"]}")).getOrThrow();
        T.check(noVersion.equipped().equals(join(knight, List.of("revive"))), "版の項目が無い古い記録(枠の並びが無い)は固有 → 覚えた順: " + noVersion.equipped());
        PlayerRpg cleared = noVersion.withEquipped(List.of("", "", "", ""));
        PlayerRpg again = PlayerRpg.CODEC.parse(JsonOps.INSTANCE, PlayerRpg.CODEC.encodeStart(JsonOps.INSTANCE, cleared).getOrThrow()).getOrThrow();
        T.check(again.equipped().equals(List.of("", "", "", "")), "固有も空けた枠が読み直すと戻る: " + again.equipped());
        // 版 4 の記録(版の項目は書かれない・印 all_slots が無い): 空いた枠の前に固有スキルを足す
        PlayerRpg v4 = PlayerRpg.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"class\": \"knight\", \"learned\": [\"revive\"], \"equipped\": [\"\", \"revive\"]}")).getOrThrow();
        T.check(v4.equipped().equals(join(knight, List.of("", "revive"))), "版 4 の読み替え: " + v4.equipped());
        T.check(SkillRunner.skillIdAt(v4, knight.size() + 1).equals("revive") && SkillRunner.skillIdAt(v4, 0).equals(knight.get(0)), "版 4 の枠の位置が変わった");
        helper.succeed();
    }

    /** 合図の通し: 覚えると空き枠へ入る → 枠 4 へ移す → 外す → 忘れる。固有スキルも外せて入れ直せる(忘れられない)。デザリアのスキルは忘れられない。 */
    @GameTest(template = "empty")
    public static void editSkillSlots(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "skilledit");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        p.setData(ModAttachments.PLAYER_RPG, Progression.get(p).withoutLearned("revive"));
        List<String> knight = Progression.get(p).uniques();
        try {
            T.check(knight.size() == 2 && SkillRunner.skillIdAt(Progression.get(p), 0).equals(knight.get(0)) && SkillRunner.skillIdAt(Progression.get(p), 1).equals(knight.get(1)),
                    "クラスを選ぶと固有スキルが枠 1・2 に入らない: " + Progression.get(p).equipped());
            T.check(Progression.learn(p, "revive") == Progression.Learn.OK, "蘇生を覚えられない");
            PlayerRpg r = Progression.get(p);
            T.check(SkillRunner.skillIdAt(r, 2).equals("revive"), "覚えたら空き枠(3)へ入らない: " + r.equipped());
            T.check(SkillLoadout.act(p, SkillLoadout.EQUIP, "revive", 3) == SkillLoadout.Result.OK, "枠 4 へ入れられない");
            r = Progression.get(p);
            T.check(SkillRunner.skillIdAt(r, 3).equals("revive") && SkillRunner.skillIdAt(r, 2).isEmpty(), "枠 4 へ移らない: " + r.equipped());
            T.check(SkillLoadout.act(p, SkillLoadout.EQUIP, "revive", 4) == SkillLoadout.Result.BAD_SLOT, "無い枠へ入った");
            T.check(SkillLoadout.act(p, SkillLoadout.EQUIP, "shield_charge", 0) == SkillLoadout.Result.NOT_LEARNED, "覚えていない物が入った");
            // 固有スキル: 外せる → 別の枠へ入れられる → 忘れられない
            T.check(SkillLoadout.act(p, SkillLoadout.CLEAR, "", 0) == SkillLoadout.Result.OK && SkillRunner.skillIdAt(Progression.get(p), 0).isEmpty(), "固有スキルを外せない");
            T.check(SkillLoadout.act(p, SkillLoadout.EQUIP, knight.get(0), 2) == SkillLoadout.Result.OK && SkillRunner.skillIdAt(Progression.get(p), 2).equals(knight.get(0)), "外した固有スキルを入れ直せない: " + Progression.get(p).equipped());
            T.check(SkillLoadout.act(p, SkillLoadout.FORGET, knight.get(0), 0) == SkillLoadout.Result.NOT_LEARNED && Progression.get(p).available().contains(knight.get(0)), "固有スキルを忘れた");
            T.check(SkillLoadout.payload(p).fixed().equals(knight) && SkillLoadout.payload(p).equipped().size() == 4, "画面へ送る形");
            T.check(SkillLoadout.act(p, SkillLoadout.CLEAR, "", 3) == SkillLoadout.Result.OK && SkillRunner.skillIdAt(Progression.get(p), 3).isEmpty(), "外せない");
            T.check(Progression.get(p).learned().contains("revive"), "外したら忘れた");
            T.check(SkillLoadout.act(p, SkillLoadout.FORGET, "revive", 0) == SkillLoadout.Result.OK && !Progression.get(p).learned().contains("revive"), "忘れられない");
            T.check(Progression.learn(p, "revive") == Progression.Learn.OK, "忘れた後に本でまた覚えられない");
            // デザリアのスキルは消した(2026-11-19): 忘れられない縛りも無い
            T.check(SkillLoadout.locked(p).isEmpty(), "縛りがある");
        } finally {
            p.setData(ModAttachments.PLAYER_RPG, PlayerRpg.NEW);
        }
        helper.succeed();
    }
}
