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
        JsonObject sounds = T.resourceJson("/assets/mmmo/sounds.json").getAsJsonObject();
        // スキルボード・投刃士・ボタン・画面を開く/閉じる音はバニラの音を指す(2026-12-18。依頼者の決定)
        for (String[] e : new String[][] {{"ui.board_stat", "minecraft:entity.experience_orb.pickup"}, {"ui.board_passive", "minecraft:block.end_portal_frame.fill"},
                {"ui.board_keystone", "minecraft:block.respawn_anchor.charge"}, {"blade.throw", "minecraft:item.trident.throw"}, {"blade.hit", "minecraft:item.trident.hit"},
                {"ui.click", "minecraft:block.wooden_button.click_on"}, {"ui.open", "minecraft:item.book.page_turn"}, {"ui.close", "minecraft:item.book.page_turn"}}) {
            T.check(BuiltInRegistries.SOUND_EVENT.containsKey(Mmmo.id(e[0])), e[0] + " の音が登録されていない");
            JsonObject s = sounds.getAsJsonObject(e[0]).getAsJsonArray("sounds").get(0).getAsJsonObject();
            T.check(e[1].equals(s.get("name").getAsString()) && "event".equals(s.get("type").getAsString()), e[0] + " が " + e[1] + " を指していない");
        }
        for (String[] e : new String[][] {{"skill.heal", "skill/heal"}}) {
            T.check(sounds.has(e[0]), e[0] + " が sounds.json に無い");
            T.check(T.class.getResourceAsStream("/assets/mmmo/sounds/" + e[1] + ".ogg") != null, e[1] + ".ogg が無い");
        }
        helper.succeed();
    }
}
