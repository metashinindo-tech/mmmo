package com.mmmo.gametest;

import com.google.gson.JsonObject;
import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModSounds;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** tools/gen_sa3.py で作って入れた音(2026-12-06。依頼者「UI系とヒールはこれで」): 登録・sounds.json・ファイルが揃っていること。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SfxGameTests {

    @GameTest(template = "empty")
    public static void sa3SoundsPresent(GameTestHelper helper) {
        T.check(ModSounds.HEAL.get() == BuiltInRegistries.SOUND_EVENT.get(Mmmo.id("skill.heal")), "回復の音が登録されていない");
        for (String k : new String[] {"board_stat", "board_passive", "board_keystone"}) {
            T.check(BuiltInRegistries.SOUND_EVENT.containsKey(Mmmo.id("ui." + k)), k + " の音が登録されていない");
            T.check(SfxGameTests.class.getResource("/assets/mmmo/sounds/ui/" + k + ".ogg") != null, k + ".ogg が無い");
        }
        JsonObject sounds = T.resourceJson("/assets/mmmo/sounds.json").getAsJsonObject();
        for (String[] e : new String[][] {{"skill.heal", "skill/heal"}, {"ui.click", "ui/click"}, {"ui.open", "ui/open"}}) {
            T.check(sounds.has(e[0]), e[0] + " が sounds.json に無い");
            T.check(T.class.getResourceAsStream("/assets/mmmo/sounds/" + e[1] + ".ogg") != null, e[1] + ".ogg が無い");
        }
        helper.succeed();
    }
}
