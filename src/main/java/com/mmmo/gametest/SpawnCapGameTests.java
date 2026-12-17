package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Spawner;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 狩場の湧き量(依頼者の指示 2026-11-17): どの狩場も上限が表の 1.5 倍。ギルドの受付から掲示板を開ける(2026-11-15 の合流で抜けていた)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SpawnCapGameTests {

    @GameTest(template = "empty")
    public static void spawnCapsAndGuildBoards(GameTestHelper helper) {
        T.check(!Spawner.LOADER.all().isEmpty(), "狩場の表が無い");
        for (var e : Spawner.LOADER.all().entrySet()) {
            int base = e.getValue().cap();
            T.check(Spawner.cap(e.getValue()) == Math.round(base * Spawner.CAP_SCALE) && (base == 0 || Spawner.cap(e.getValue()) > base), e.getKey() + " の上限");
            // 近くの人数で上限が増える(2026-11-26: 1 人増すごとに +50%)
            T.check(Spawner.cap(e.getValue(), 4) == Math.round(base * Spawner.CAP_SCALE * 2.5) && Spawner.cap(e.getValue(), 0) == Spawner.cap(e.getValue()), e.getKey() + " の人数の上限");
        }
        for (String npc : java.util.List.of("rina", "yunis")) {
            var json = T.resourceJson("/data/mmmo/rpg/dialogues/" + npc + ".json").toString();
            T.check(json.contains("board:"), npc + " から掲示板を開けない");
        }
        helper.succeed();
    }

    /** 馬(依頼者の指示 2026-11-17): 入る育ちの点が約 0.7 倍(要る点はそのまま)、スタミナは前の 6 割。 */
    @GameTest(template = "empty")
    public static void mountTuning(GameTestHelper helper) {
        T.check(com.mmmo.mount.MountRules.feedPoints(1) == Math.round(12 * 0.7) && com.mmmo.mount.MountRules.BRUSH_POINTS == 10 && com.mmmo.mount.MountRules.METERS_PER_POINT == 36, "育ちの点");
        T.check(com.mmmo.mount.MountRules.need(10) == 333, "要る点が変わった");
        T.check(com.mmmo.mount.MountRules.staminaMax(1) == 240 && com.mmmo.mount.MountRules.staminaMax(30) == 240 + 18 * 29, "スタミナ");
        helper.succeed();
    }

    /** 落とし物の確率(依頼者の指示 2026-11-17): 雑魚 0.08・精鋭 0.32・ボス 1。 */
    @GameTest(template = "empty")
    public static void dropChanceRaised(GameTestHelper helper) {
        var c = com.mmmo.core.balance.Baseline.data().growth().drops().chance();
        T.near(c.get(com.mmmo.core.balance.MobRole.MINION), 0.08, 1e-9, "雑魚");
        T.near(c.get(com.mmmo.core.balance.MobRole.ELITE), 0.32, 1e-9, "精鋭");
        helper.succeed();
    }
}
