package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModCreativeTabs;
import com.mmmo.skill.SkillBookItem;
import com.mmmo.skill.SkillDefs;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** スキルブックのタブ: 読み込んだ全部のスキルの本が、重なりなく並ぶ。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SkillBookTabGameTests {

    @GameTest(template = "empty", batch = "moth_swarm")
    public static void skillBookTabListsAllSkills(GameTestHelper helper) {
        List<String> ids = ModCreativeTabs.skillBookIds();
        T.check(ids.size() == ids.stream().distinct().count(), "同じスキルが二度並ぶ");
        for (var id : SkillDefs.LOADER.all().keySet())
            T.check(ids.contains(id.getPath()), "タブに無いスキル: " + id);
        T.check(ids.size() >= SkillDefs.LOADER.all().size() && ids.size() > SkillDefs.LOADER.defaults().size(), "jar のスキルが並ばない: " + ids.size());
        for (String id : ids) T.check(SkillBookItem.skillOf(SkillBookItem.of(id)).equals(id), "本の中のスキルが違う: " + id);
        helper.succeed();
    }
}
