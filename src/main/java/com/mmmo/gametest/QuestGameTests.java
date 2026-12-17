package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.mob.kinds.MeadowSlime;
import com.mmmo.npc.DialogueRunner;
import com.mmmo.npc.NpcDef;
import com.mmmo.npc.NpcDefs;
import com.mmmo.npc.NpcEntity;
import com.mmmo.npc.NpcKeeper;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.QuestDefs;
import com.mmmo.quest.QuestLog;
import com.mmmo.quest.QuestRunner;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** NPC・会話・依頼: 依頼の連なり(登録 → スライム → 牙 → 森とゴブリン)を会話だけで最後まで進められる。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class QuestGameTests {

    private static void pick(ServerPlayer p, String expectNode, int choice) {
        T.check(expectNode.equals(DialogueRunner.currentNode(p)), "会話の節: " + DialogueRunner.currentNode(p) + "(期待 " + expectNode + ")");
        DialogueRunner.choose(p, choice);
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void questChainByDialogue(GameTestHelper helper) {
        T.check(QuestDefs.LOADER.filesFound() >= 4, "依頼の JSON が読めていない");
        ServerPlayer p = T.fakePlayer(helper, "quester");
        com.mmmo.playerclass.Progression.setLevel(p, 50);   // 依頼の最低レベルを外す(話の流れを見るテスト。2026-11-17)
        // 登録: 剣士を選ぶ → 依頼「ギルド登録」と武器と案内本
        T.check(DialogueRunner.start(p, "rina", null), "リナと話せない");
        pick(p, "welcome", 0);
        pick(p, "explain", 1);
        T.check(ClassDefs.KNIGHT.equals(Progression.get(p).classId()), "騎士にならない");
        T.check(p.getInventory().countItem(ModItems.SWORD.get()) == 1 && p.getInventory().countItem(ModItems.GUIDE_BOOK.get()) == 1, "剣と案内本を受け取らない");
        T.check(QuestRunner.log(p).state("guild_register") == QuestLog.ACTIVE, "ギルド登録を受けていない");
        pick(p, "registered", -1);
        T.check(DialogueRunner.currentNode(p) == null, "会話が終わらない");
        // ガロウと話すと登録の目標を満たし、報告 → 次の依頼
        long exp0 = Progression.get(p).exp() + Progression.get(p).level() * 100000L;
        T.check(DialogueRunner.start(p, "garou", null), "ガロウと話せない");
        pick(p, "awaken", 0);
        T.check(QuestRunner.log(p).state("guild_register") == QuestLog.DONE && QuestRunner.log(p).state("slime_trouble") == QuestLog.ACTIVE, "登録の報告と次の依頼");
        T.check(Progression.get(p).exp() + Progression.get(p).level() * 100000L > exp0, "報酬の経験値が入らない");
        DialogueRunner.end(p);
        // スライムを本当に倒して数える(1体)、残りは数えるだけ
        MeadowSlime slime = helper.spawnWithNoFreeWill(ModEntityTypes.MEADOW_SLIME.get(), 3.5F, 2F, 3.5F);
        slime.hurt(helper.getLevel().damageSources().playerAttack(p), 10000F);
        T.check(QuestRunner.log(p).quests().get("slime_trouble").counts().get(0) == 1, "倒しても数えない");
        // 継続の傷(魔法の傷)で倒れても、最後に傷を与えた人に数える
        MeadowSlime slime2 = helper.spawnWithNoFreeWill(ModEntityTypes.MEADOW_SLIME.get(), 5.5F, 2F, 3.5F);
        slime2.hurt(helper.getLevel().damageSources().playerAttack(p), 1F);
        slime2.invulnerableTime = 0;
        slime2.hurt(helper.getLevel().damageSources().magic(), 10000F);
        T.check(!slime2.isAlive() && QuestRunner.log(p).quests().get("slime_trouble").counts().get(0) == 2, "継続の傷で倒すと数えない");
        QuestRunner.count(p, "kill", "mmmo:meadow_slime", 5);
        T.check(QuestRunner.ready(p, "slime_trouble"), "3体で満たさない");
        T.check(DialogueRunner.start(p, "rina", null), "リナと話せない");
        pick(p, "slime_done", 0);
        T.check(QuestRunner.log(p).state("slime_trouble") == QuestLog.DONE, "スライムの報告");
        DialogueRunner.end(p);
        // 牙: オルドで受け、牙 3 本を持つと満たし、渡すと減る
        T.check(DialogueRunner.start(p, "ord", null), "オルドと話せない");
        pick(p, "fang_brief", 0);
        T.check(!QuestRunner.ready(p, "wolf_fangs"), "牙なしで満たした");
        p.getInventory().add(new ItemStack(ModItems.WOLF_FANG.get(), 4));
        T.check(QuestRunner.ready(p, "wolf_fangs"), "牙 3 本で満たさない");
        DialogueRunner.start(p, "ord", null);
        pick(p, "fang_done", 0);
        T.check(QuestRunner.log(p).state("wolf_fangs") == QuestLog.DONE && p.getInventory().countItem(ModItems.WOLF_FANG.get()) == 1, "牙を 3 本だけ渡していない");
        DialogueRunner.end(p);
        // 牧場の町の異変: ガロウ → 案山子 → ブルーノ
        DialogueRunner.start(p, "garou", null);
        pick(p, "ranch_brief", 0);
        QuestRunner.count(p, "kill", "mmmo:scarecrow", 4);
        DialogueRunner.start(p, "bruno", null);
        pick(p, "ranch_trouble_done", 0);
        DialogueRunner.end(p);
        // 森とゴブリン
        DialogueRunner.start(p, "garou", null);
        pick(p, "woods_brief", 0);
        QuestRunner.count(p, "kill", "mmmo:horned_boar", 2);
        T.check(!QuestRunner.ready(p, "woods_and_goblins"), "ゴブリンなしで満たした");
        QuestRunner.count(p, "kill", "mmmo:goblin", 4);
        DialogueRunner.start(p, "garou", null);
        pick(p, "woods_done", 0);
        T.check(QuestRunner.log(p).state("woods_and_goblins") == QuestLog.DONE, "森とゴブリンの報告");
        // 先の依頼を終えていない依頼は受けられない
        ServerPlayer q = T.fakePlayer(helper, "newbie");
        T.check(!QuestRunner.canAccept(q, "wolf_fangs") && QuestRunner.canAccept(q, "guild_register"), "先の依頼の条件");
        helper.succeed();
    }

    /** NPC は定義の場所に1人ずつ立ち、何度見張っても増えない。傷を受けない。待つ長さは他の試験の重さで変わるので長めに取る。 */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void npcKeeperPlacesOnce(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        // 実体を数えるには、区画が実体を動かす状態(プレイヤーの近く)である必要がある。テストでは強制で読み込む
        for (NpcDef d : NpcDefs.LOADER.all().values()) lv.setChunkForced(d.x() >> 4, d.z() >> 4, true);
        // 強制で読み込んだ区画の実体が使えるようになるまで待つ(待つ長さは他のテストの並びで変わる)
        boolean[] done = {false};
        helper.onEachTick(() -> {
            if (done[0]) return;
            for (NpcDef d : NpcDefs.LOADER.all().values()) if (!lv.areEntitiesLoaded(ChunkPos.asLong(d.x() >> 4, d.z() >> 4))) return;
            done[0] = true;
            check(helper, lv);
            for (NpcDef d : NpcDefs.LOADER.all().values()) lv.setChunkForced(d.x() >> 4, d.z() >> 4, false);
            helper.succeed();
        });
    }

    private static void check(GameTestHelper helper, ServerLevel lv) {
        // テストの世界は前の実行の物が残ることがあるので、先に片付ける
        for (NpcDef d : NpcDefs.LOADER.all().values())
            lv.getEntitiesOfClass(NpcEntity.class, new AABB(new BlockPos(d.x(), d.y(), d.z())).inflate(24)).forEach(NpcEntity::discard);
        int made = NpcKeeper.keep(lv);
        T.check(made == NpcDefs.LOADER.all().size(), "出た NPC の数: " + made);
        T.check(NpcKeeper.keep(lv) == 0, "2 回目でも出た");
        for (var en : NpcDefs.LOADER.all().entrySet()) {
            NpcDef d = en.getValue();
            List<NpcEntity> found = lv.getEntitiesOfClass(NpcEntity.class, new AABB(new BlockPos(d.x(), d.y(), d.z())).inflate(24), n -> n.npcId().equals(en.getKey().getPath()));
            T.check(found.size() == 1, en.getKey() + " の数: " + found.size());
            NpcEntity n = found.get(0);
            T.check(!n.hurt(lv.damageSources().playerAttack(T.fakePlayer(helper, "hitter")), 5F), "NPC が傷を受けた");
            n.discard();
        }
    }
}
