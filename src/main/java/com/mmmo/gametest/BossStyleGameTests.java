package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.BossStyle;
import com.mmmo.mob.ai.Move;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ボスの型・連携・溜めの変化(2026-11-30。mob/ai/BossStyle)。今の組の並びを変えないよう別の組で走らせる。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BossStyleGameTests {

    /** 表の技の名前が、そのボスの技に全部ある。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "boss_style")
    public static void bossStylesNameRealMoves(GameTestHelper helper) {
        int n = 0;
        for (ResourceLocation id : BossStyle.LOADER.all().keySet()) {
            BossStyle s = BossStyle.LOADER.get(id);
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(id);
            T.check(type != null && type.create(helper.getLevel()) instanceof MmmoMob, "型の表のモブが無い: " + id);
            MmmoMob m = (MmmoMob) type.create(helper.getLevel());
            Set<String> moves = new HashSet<>();
            for (Move mv : m.moveGoal().moves()) moves.add(mv.id);
            for (String k : s.weights().keySet()) T.check(moves.contains(k), id + ": 重みの技が無い " + k);
            for (String k : s.holds().keySet()) T.check(moves.contains(k), id + ": 溜めの技が無い " + k);
            for (BossStyle.Combo c : s.combos()) T.check(moves.contains(c.from()) && moves.contains(c.to()), id + ": 連携の技が無い " + c.from() + "→" + c.to());
            T.check(!s.style().isEmpty(), id + ": 型の名前が無い");
            m.discard();
            n++;
        }
        T.check(n >= 39, "型の表が足りない: " + n);
        helper.succeed();
    }

    /** 溜めの変化: 構えがその分だけ伸び、解くと戻る。止める間はクライアントの動きの速さが落ちる。 */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "boss_style")
    public static void bossHoldStretchesWindup(GameTestHelper helper) {
        MmmoMob m = ModEntityTypes.GOLD_LION.get().create(helper.getLevel());
        Move slam = null;
        for (Move mv : m.moveGoal().moves()) if (mv.id.equals("slam")) slam = mv;
        T.check(slam != null, "叩きつけが無い");
        int base = slam.timing(m).windup();
        T.check(base == slam.baseTiming(m).windup(), "技の外で型の構えが掛かった");
        m.setHold(slam, 10, 12);
        T.check(slam.timing(m).windup() == base + 12, "構えが伸びない");
        m.setHold(null, 0, 0);
        T.check(slam.timing(m).windup() == base, "解いても戻らない");
        // 型の性質(金の獅子 = 突進: 構え 0.9・後隙 1.15)は、自分で選んだ技の間だけ
        m.setStyleOn(true);
        BossStyle st = BossStyle.of("gold_lion");
        T.check(slam.timing(m).windup() == Math.round(base * st.windup()) && slam.timing(m).recover() == Math.round(slam.baseTiming(m).recover() * st.recover()), "型の構え・後隙が掛からない");
        m.setStyleOn(false);
        m.discard();
        helper.succeed();
    }

    /** 連携: 噛みつきの後隙で、引っかきへ繋ぐことがある(55% を何度か)。 */
    @GameTest(template = "empty", timeoutTicks = 600, batch = "boss_style")
    public static void bossComboChainsIntoNextMove(GameTestHelper helper) {
        MmmoMob m = helper.spawn(ModEntityTypes.PLAINS_WOLF_LORD.get(), 3.5F, 2F, 3.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 6.0F);
        boolean[] chained = {false};
        helper.onEachTick(() -> {
            if (golem.isAlive()) golem.setHealth(golem.getMaxHealth());
            if (chained[0]) return;
            m.forceTarget(golem);
            if (m.moveGoal().chained()) chained[0] = true;
            else if (m.moveGoal().current() == null && helper.getTick() % 10 == 0) m.moveGoal().force("bite");
        });
        helper.runAfterDelay(560, () -> {
            T.check(chained[0], "連携が一度も起きない");
            helper.succeed();
        });
    }
}
