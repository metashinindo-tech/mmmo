package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.npc.DialogueRunner;
import com.mmmo.npc.NpcDef;
import com.mmmo.npc.NpcDefs;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.QuestDef;
import com.mmmo.quest.QuestDefs;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldShape;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 序章 リーフェ平原の残り(依頼者の指示 2026-11-15): 人は立てる所に居て歩いて行ける、メイン 8 を会話と目標だけで通せる、サブ 20。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class LeafeStoryGameTests {

    static final List<String> MAIN = List.of("guild_register", "slime_trouble", "wolf_fangs", "ranch_trouble", "woods_and_goblins", "goblin_fort", "gale_warden");
    static final List<String> SUBS = List.of("church_prayer", "milfen_bees", "milfen_tusks", "milfen_warlord", "halven_meat", "halven_wolves", "halven_bison",
            "grania_crystal", "grania_goblins", "grania_pit", "shiosaki_slimes", "shiosaki_gel", "ruxe_straw", "ruxe_boars", "wataribe_wolves", "wataribe_mill",
            "ashihara_goblins", "ashihara_badge", "miel_bees", "miel_stingers");

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void leafeNpcsStandAndAreReachable(GameTestHelper helper) {
        int n = 0;
        for (var e : NpcDefs.LOADER.all().entrySet()) {
            NpcDef d = e.getValue();
            if (Continent.regionAt(d.x(), d.z()) != Continent.Region.RIEFE || "inn".equals(d.role()) || "exchange".equals(d.role())) continue;
            n++;
            String id = e.getKey().getPath();
            T.check(WorldShape.open(d.x(), d.y(), d.z()), id + " の立つ所が塞がっている: " + d.x() + ", " + d.y() + ", " + d.z());
            T.check(d.role().isEmpty() || NpcDef.ROLES.contains(d.role()), id + " の役目: " + d.role());   // 取引所(作らない)は役目なし
            TravelPoints.Point near = null;
            for (TravelPoints.Point tp : TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.RIEFE && (near == null || tp.dist(d.x(), d.z()) < near.dist(d.x(), d.z()))) near = tp;
            T.check(near != null && near.dist(d.x(), d.z()) < 90, id + " の近くに転移地点が無い");
            T.check(Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), d.x(), d.z(), 1) >= 0, near.id() + " から " + id + " へ歩いて行けない");
        }
        T.check(n >= 38, "リーフェの NPC の数: " + n);
        int subs = 0;
        for (String q : SUBS) {
            T.check(QuestDefs.of(q) != null && QuestDefs.of(q).chapter() == -1, q + " がサブでない");
            subs++;
        }
        T.check(subs == 20, "サブの数");
        for (String q : MAIN) T.check(QuestDefs.of(q) != null && QuestDefs.of(q).chapter() == 0, q + " が序章のメインでない");
        helper.succeed();
    }

    private static void pick(ServerPlayer p, String expectNode, int choice) {
        T.check(expectNode.equals(DialogueRunner.currentNode(p)), "会話の節: " + DialogueRunner.currentNode(p) + "(期待 " + expectNode + ")");
        DialogueRunner.choose(p, choice);
    }

    private static void talk(ServerPlayer p, String npc) {
        DialogueRunner.end(p);
        T.check(DialogueRunner.start(p, npc, null), npc + " と話せない");
    }

    /** 草原の異変の後から、牙 → 牧場 → 森 → 地下砦 → 番人の受注まで、会話と目標だけで通せる。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void prologueByDialogue(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "leafe_story");
        com.mmmo.playerclass.Progression.setLevel(p, 99);   // 依頼の最低レベルを外す(話の流れを見るテスト。2026-11-17)
        Progression.assignClass(p, ClassDefs.KNIGHT);
        QuestLog log = QuestLog.NEW;
        for (String q : List.of("guild_register", "slime_trouble")) log = log.with(q, new QuestLog.Entry(QuestLog.DONE, List.of()));
        p.setData(ModAttachments.QUESTS, log);
        p.getInventory().clearContent();
        // デザリアの目覚めは外した(依頼者の決定 2026-12-08): 草原の異変の後はすぐ牙へ
        T.check(QuestDefs.of("desaria_awaken") == null && QuestRunner.canAccept(p, "wolf_fangs"), "草原の異変の後に牙を受けられない");
        // 牙(オルド)
        talk(p, "garou");
        pick(p, "see_hunter", 0);
        talk(p, "ord");
        pick(p, "fang_brief", 0);
        p.getInventory().add(new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.WOLF_FANG.get(), 3));
        talk(p, "ord");
        pick(p, "fang_done", 0);
        // 牧場の町の異変: ガロウ → 案山子 → ブルーノ
        talk(p, "garou");
        pick(p, "ranch_brief", 0);
        QuestRunner.count(p, "kill", "mmmo:scarecrow", 4);
        talk(p, "bruno");
        pick(p, "ranch_trouble_done", 0);
        T.check(QuestRunner.log(p).state("ranch_trouble") == QuestLog.DONE, "牧場が終わらない");
        // 森とゴブリン
        talk(p, "garou");
        pick(p, "woods_brief", 0);
        QuestRunner.count(p, "kill", "mmmo:horned_boar", 2);
        QuestRunner.count(p, "kill", "mmmo:goblin", 4);
        talk(p, "garou");
        pick(p, "woods_done", 0);
        // 地下砦
        talk(p, "garou");
        pick(p, "fort_brief", 0);
        QuestRunner.count(p, "reach", "goblin_fort_gate", 1);
        QuestRunner.count(p, "kill", "mmmo:goblin_chief", 1);
        talk(p, "garou");
        pick(p, "fort_done", 0);
        T.check(QuestRunner.log(p).state("goblin_fort") == QuestLog.DONE, "地下砦が終わらない");
        talk(p, "garou");
        pick(p, "gale_brief", 0);
        T.check(QuestRunner.log(p).state("gale_warden") == QuestLog.ACTIVE, "番人を受けられない");
        DialogueRunner.end(p);
        helper.succeed();
    }
}
