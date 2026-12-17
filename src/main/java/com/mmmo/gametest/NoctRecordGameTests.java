package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.world.Continent;
import com.mmmo.world.RecordPayload;
import com.mmmo.world.Records;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 地域の記録(葦の町ヨシカの葦刈りアシオが見せる。依頼者の決定 2026-11-15): ノクトの敵 10 の頁と、場所 20 の落とし物の頁がある。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class NoctRecordGameTests {

    private static String key(net.minecraft.network.chat.Component c) {
        return c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
    }

    @GameTest(template = "empty", batch = "noct_extra")
    public static void noctRecordHasEnemiesAndPlaces(GameTestHelper helper) {
        RecordPayload r = Records.build(helper.getLevel().getServer(), Continent.Region.NOCTE);
        Set<String> titles = r.pages().stream().map(p -> key(p.title())).collect(Collectors.toSet());
        for (String m : List.of("coffin_turtle", "lantern_heron", "coin_loach", "eye_toad", "weed_embracer", "rotten_boatman", "peat_walker", "puppet_spider", "coin_serpent", "puppet_queen", "endless_procession", "bell_hermit", "grudge_whale", "soul_crocodile", "wisp_shroud"))
            T.check(titles.contains("entity.mmmo." + m), "記録に敵が無い: " + m);
        long places = titles.stream().filter(t -> t.startsWith("zone.mmmo.") || t.startsWith("cave.mmmo.") || t.startsWith("place.mmmo.")).count();
        T.check(places == 20, "記録の場所の数: " + places);
        T.check(r.pages().size() == 39, "記録の頁の数: " + r.pages().size());   // 39: ファンタジーの敵 4 体(2026-12-10)。35: 巨獣の骸の主 骨纏いの鬼火(2026-11-29)。34: ダンジョンの中ボス 灯骸の大鰐(2026-11-28。双つの巨き拳を置き換え)
        // 敵の頁: 素材の落とし物(表から読む)と、出る所
        RecordPayload.Page turtle = r.pages().stream().filter(p -> key(p.title()).equals("entity.mmmo.coffin_turtle")).findFirst().orElseThrow();
        T.check(turtle.lines().stream().anyMatch(l -> key(l).equals("record.mmmo.drop")), "棺の亀の素材の落とし物が無い");
        T.check(turtle.lines().stream().anyMatch(l -> key(l).equals("record.mmmo.places")), "棺の亀の出る所が無い");
        // 場所の頁: 洞窟は装飾品がある
        RecordPayload.Page cave = r.pages().stream().filter(p -> key(p.title()).equals("cave.mmmo.catacomb")).findFirst().orElseThrow();
        T.check(cave.lines().stream().anyMatch(l -> l.getString().contains("装飾品") || l.toString().contains("record.mmmo.part.2")), "洞窟の頁に装飾品が無い");
        // リーフェの記録は無い(葦刈りはノクトだけを見る)。開く行いは noct だけ
        T.check(Records.build(helper.getLevel().getServer(), Continent.Region.RIEFE).pages().stream().noneMatch(p -> key(p.title()).startsWith("cave.mmmo.") && key(p.title()).contains("catacomb")), "リーフェにノクトの洞窟");
        helper.succeed();
    }
}
