package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.desaria.Desarias;
import com.mmmo.economy.Money;
import com.mmmo.passive.PassiveLog;
import com.mmmo.playerclass.CharacterSlots;
import com.mmmo.playerclass.Characters;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.skill.SkillRunner;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** キャラの枠(依頼者の決定 2026-11-29: 2 枠。分けるのはレベルとジョブ・パッシブ・デザリア。ほかは共有)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CharacterGameTests {

    /** 開く前は替われない。開くと、もう一方は新しいキャラ(クラス無し)。持ち物とお金は共有。戻ると元のキャラの中身が戻る。保存の形も行き来できる。 */
    @GameTest(template = "empty", batch = "chara")
    public static void swapKeepsEachCharacter(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "chara_swap");
        p.setData(ModAttachments.CHARACTERS, CharacterSlots.NEW);
        Progression.assignClass(p, ClassDefs.WARRIOR);
        Progression.set(p, Progression.get(p).with(12, 5L));
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW.learn("hidden_01"));
        p.setData(ModAttachments.DESARIA, Desarias.stored(p).withName("あかね"));   // デザリアを止めている間も記録はキャラごとに運ぶ(2026-12-08)
        SkillRunner.setGauge(p, 40F);
        long money = Money.get(p);
        Money.add(p, 123);
        p.getInventory().add(new ItemStack(Items.DIAMOND, 3));

        T.check(!Characters.open(p) && !Characters.swap(p) && Characters.get(p).active() == 0, "開く前に替われた");
        T.check(Characters.unlock(p) && Characters.open(p) && !Characters.unlock(p), "枠が開かない / 二度開く");
        T.check(Characters.swap(p), "替われない");
        T.check(Characters.get(p).active() == 1, "枠 2 にならない");
        T.check(!Progression.get(p).hasClass() && Progression.get(p).level() == 1, "新しいキャラがクラス無し・Lv1 でない: " + Progression.get(p));
        T.check(p.getData(ModAttachments.PASSIVES).learned().isEmpty(), "パッシブが共有された");
        T.check(Desarias.stored(p).name().isEmpty(), "デザリアが共有された");
        T.check(SkillRunner.gauge(p) == 0F, "必殺ゲージが共有された");
        T.check(Money.get(p) == money + 123 && p.getInventory().countItem(Items.DIAMOND) == 3, "お金・持ち物が共有されない");

        // 保存の形(添付データの CODEC)を行き来しても、しまった枠の中身が残る
        CharacterSlots saved = Characters.get(p);
        var tag = CharacterSlots.CODEC.encodeStart(NbtOps.INSTANCE, saved).getOrThrow();
        CharacterSlots back = CharacterSlots.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        T.check(back.active() == 1 && back.unlocked() == 2 && back.stored().containsKey("0"), "保存の形で枠が消える: " + back);
        p.setData(ModAttachments.CHARACTERS, back);

        // 新しいキャラでクラスを選び、元へ戻る
        Progression.assignClass(p, ClassDefs.MAGE);
        T.check(Characters.swap(p) && Characters.get(p).active() == 0, "戻れない");
        T.check(Progression.get(p).classId().equals(ClassDefs.WARRIOR) && Progression.get(p).level() == 12 && Progression.get(p).exp() == 5L, "元のキャラが戻らない: " + Progression.get(p));
        T.check(p.getData(ModAttachments.PASSIVES).learned().contains("hidden_01"), "パッシブが戻らない");
        T.check(Desarias.stored(p).name().equals("あかね") && Desarias.get(p).name().isEmpty(), "デザリアが戻らない(か、止めているのに効いている)");
        T.check(SkillRunner.gauge(p) == 40F, "必殺ゲージが戻らない");
        T.check(Characters.get(p).stored().containsKey("1") && !Characters.get(p).stored().containsKey("0"), "しまった枠が違う: " + Characters.get(p).stored().keySet());
        T.check(Characters.swap(p) && Progression.get(p).classId().equals(ClassDefs.MAGE), "2 つ目のキャラのクラスが残らない");

        // 選ぶ画面(2026-11-29): 枠ごとの中身。選ぶ合図は、今の枠・無い枠・ユラから遠い所では何もしない
        var sum = Characters.summary(p);
        T.check(sum.size() == 2 && sum.get(0).classId().equals(ClassDefs.WARRIOR) && sum.get(0).level() == 12 && sum.get(1).classId().equals(ClassDefs.MAGE),
                "枠ごとの中身が違う: " + sum);
        T.check(!Characters.select(p, 1) && !Characters.select(p, 5) && !Characters.select(p, 0) && Characters.get(p).active() == 1, "ユラから遠いのに替われた / 枠の番号を確かめない");
        helper.succeed();
    }
}
