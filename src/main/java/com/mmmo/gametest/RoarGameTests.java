package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModSounds;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.MobDefs;
import com.mmmo.mob.Roars;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ボスの咆哮(mob/Roars。依頼者の決定 2026-12-09: 試し 46 個とも採用)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class RoarGameTests {

    /** 全部のボスに自分の咆哮の音がある。ボスでない敵は共通の咆哮へ戻る。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void everyBossHasItsRoar(GameTestHelper helper) {
        java.util.Map<net.minecraft.resources.ResourceLocation, com.mmmo.mob.MobDef> all = new java.util.HashMap<>(MobDefs.LOADER.defaults());
        all.putAll(MobDefs.LOADER.all());
        int bosses = 0;
        for (var e : all.entrySet()) {
            if (e.getValue().role() != MobRole.BOSS) continue;
            bosses++;
            T.check(ModSounds.ROARS.containsKey(e.getKey().getPath()), "咆哮の無いボス: " + e.getKey());
            T.check(ModSounds.roar(e.getKey().getPath()) != ModSounds.MOB_ROAR.get(), "共通の咆哮のまま: " + e.getKey());
        }
        T.check(bosses == ModSounds.ROARS.size(), "ボスの数 " + bosses + " と咆哮の数 " + ModSounds.ROARS.size());
        T.check(ModSounds.roar("plains_wolf") == ModSounds.MOB_ROAR.get(), "雑魚が共通の咆哮へ戻らない");
        helper.succeed();
    }

    /** ボスは初めてプレイヤーを狙った時に 1 回吠える。続けては鳴らさない。雑魚は吠えない。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void bossRoarsOnFirstTarget(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "roar_target");
        MmmoMob boss = helper.spawn(ModEntityTypes.PLAINS_WOLF_LORD.get(), 3.5F, 2F, 3.5F);
        MmmoMob minion = helper.spawn(ModEntityTypes.PLAINS_WOLF.get(), 5.5F, 2F, 5.5F);
        T.check("plains_wolf_lord".equals(Roars.id(boss)), "敵の名前 " + Roars.id(boss));
        boss.setTarget(p);
        T.check(!boss.roarNow(Roars.GAP), "ボスが狙った時に吠えていない");
        T.check(!Roars.play(boss, 1F), "続けて 2 回鳴った");
        boss.setTarget(null);
        boss.setTarget(p);
        T.check(!Roars.play(boss, 1F), "狙い直しでまた吠えた");
        minion.setTarget(p);
        T.check(minion.roarNow(Roars.GAP), "雑魚が吠えた");
        boss.discard();
        minion.discard();
        helper.succeed();
    }
}
