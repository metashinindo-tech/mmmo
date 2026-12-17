package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.npc.NpcDef;
import com.mmmo.npc.NpcDefs;
import com.mmmo.quest.QuestDef;
import com.mmmo.quest.QuestDefs;
import com.mmmo.world.AshFerry;
import com.mmmo.world.AshFerryLayout;
import com.mmmo.world.AshvelLake;
import com.mmmo.world.FerryBoat;
import com.mmmo.world.FerryRun;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldShape;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 終章: 灰湖の渡し(渡し場・本島の浜・転移地点)、舟のミニゲーム(FerryRun と AshFerry)、メインの依頼 8 本と NPC(2026-11-30)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AshFerryGameTests {

    private static FerryRun play(boolean steer, boolean lantern) {
        FerryRun r = new FerryRun(AshFerry.length());
        for (int i = 0; i < 4000 && !r.failed && !r.arrived; i++) {
            double[] a = r.autopilot();
            r.step(steer ? a[0] : 0, lantern && a[1] > 0);
        }
        return r;
    }

    /** 舟の中身: 上手に漕げば渡り切る・舵を切らなければ最初の輪で呑まれる・灯を使わなければ追跡で呑まれる。灯の油は減って戻る。長さは約 1 分。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "ashferry_run")
    public static void ferryRunRules(GameTestHelper helper) {
        T.check(AshFerry.length() > 250 && AshFerry.length() < 420, "渡しの長さ " + AshFerry.length());
        FerryRun ok = play(true, true);
        T.check(ok.arrived && !ok.failed, "上手に漕いでも渡れない(tick " + ok.tick + "・進み " + ok.progress() + ")");
        T.check(ok.tick > 900 && ok.tick < 1500, "長さ(tick)" + ok.tick);
        FerryRun still = play(false, true);
        T.check(still.failed && still.tick <= FerryRun.ERUPTS.get(0).at() + FerryRun.ERUPTS.get(0).ticks() + 1, "舵を切らなくても呑まれない " + still.tick);
        FerryRun dark = play(true, false);
        T.check(dark.failed && dark.tick > FerryRun.CHASES.get(0).at() && dark.tick < FerryRun.CHASES.get(0).at() + FerryRun.CHASES.get(0).len(), "灯を使わなくても追跡で呑まれない " + dark.tick);
        FerryRun oil = new FerryRun(AshFerry.length());
        for (int i = 0; i < 30; i++) oil.step(0, true);
        double low = oil.oil;
        for (int i = 0; i < 30; i++) oil.step(0, false);
        T.check(low < 0.6 && oil.oil > low, "灯の油が減らない・戻らない");
        // 舵は横の幅の中に止まる
        FerryRun lane = new FerryRun(AshFerry.length());
        for (int i = 0; i < 200; i++) lane.step(1, false);
        T.check(Math.abs(lane.side - FerryRun.LANE) < 1e-6, "横の幅の外へ出る");
        helper.succeed();
    }

    private static BlockState at(int x, int y, int z) {
        return WorldShape.blockAt(x, y, z);
    }

    /** 渡し場と本島の浜: 桟橋が続き、灰呑みの襲う所に掛からない。舟の道は水(水面の上は空)で、堤から離れる。本島に転移地点(大都市)。NPC は床の上に立つ。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "ashferry_sites")
    public static void ferrySitesBuilt(GameTestHelper helper) {
        int z = AshFerryLayout.Z, d = AshFerryLayout.D;
        for (int x = AshFerryLayout.OUTER_END; x <= AshFerryLayout.OUTER_SHORE + 4; x++) {
            T.check(at(x, d, z).is(Blocks.SPRUCE_PLANKS) && at(x, d + 1, z).isAir(), "外の桟橋が途切れる x = " + x);
            T.check(!AshvelLake.inLake(x + 0.5, z + 0.5), "外の桟橋が灰呑みの襲う所に掛かる x = " + x);
        }
        for (int x = AshFerryLayout.ISLE_SHORE - 4; x <= AshFerryLayout.ISLE_END; x++) {
            T.check(!at(x, d, z).isAir() && at(x, d + 1, z).isAir(), "本島の桟橋が途切れる x = " + x);
            T.check(!AshvelLake.inLake(x + 0.5, z + 0.5), "本島の桟橋が灰呑みの襲う所に掛かる x = " + x);
        }
        // 舟の道: 横の幅の中は水で、水面の上に何も無い
        for (int x = (int) AshFerryLayout.ARRIVE_X; x <= (int) AshFerryLayout.START_X; x += 3)
            for (int s = -(int) FerryRun.LANE; s <= (int) FerryRun.LANE; s += 4) {
                T.check(at(x, WorldShape.SEA, z + s).is(Blocks.WATER) && at(x, WorldShape.SEA + 1, z + s).isAir() && at(x, WorldShape.SEA + 2, z + s).isAir(), "舟の道に陸か物 x = " + x + "・z = " + (z + s));
            }
        // 渡った後の転移: 本島の大都市アシュヴェルの広場(元からある)。舟の線は湖を渡る堤(z = AZ)から離れる
        TravelPoints.Point tp = TravelPoints.of("ashvel");
        T.check(tp != null && com.mmmo.world.Continent.regionAt(tp.x(), tp.z()) == com.mmmo.world.Continent.Region.ASHVEL, "本島の転移地点が無い");
        T.check(Math.abs(z - com.mmmo.world.Continent.AZ) > FerryRun.LANE + AshFerryLayout.PLAZA_HW + 20, "舟の線が堤に近い");
        for (String id : List.of("tomori", "uta", "olven")) {
            NpcDef n = NpcDefs.LOADER.get(Mmmo.id(id));
            T.check(n != null, "NPC が無い " + id);
            int x = (int) Math.floor(n.x()), y = (int) Math.floor(n.y()), nz = (int) Math.floor(n.z());
            BlockState below = at(x, y - 1, nz);
            T.check(at(x, y, nz).isAir() && at(x, y + 1, nz).isAir() && !below.isAir() && !below.is(Blocks.WATER),
                    "NPC " + id + " が床の上に立たない(足元 " + below + "・高さ " + WorldShape.height(x, nz) + ")");
        }
        T.check(!AshvelLake.inLake(NpcDefs.LOADER.get(Mmmo.id("tomori")).x(), NpcDefs.LOADER.get(Mmmo.id("tomori")).z()), "渡し守が灰呑みの襲う所に立つ");
        helper.succeed();
    }

    /** 終章のメインの依頼: 8 本が 1 本の筋で続き(第 4 章の最後から)、章は 5。渡る依頼は ferry の目標。 */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "ashferry_story")
    public static void finaleQuestChain(GameTestHelper helper) {
        List<String> main = List.of("ash_ferry_call", "maw_lantern", "cross_ash_lake", "sky_isles_pages", "burned_archive", "crater_key", "throne_gate", "ash_king_requiem");
        String prev = "dead_city_toll";
        for (String q : main) {
            QuestDef d = QuestDefs.LOADER.get(Mmmo.id(q));
            T.check(d != null && d.chapter() == 5 && d.requires().contains(prev), "依頼の筋が切れる " + q);
            prev = q;
        }
        QuestDef cross = QuestDefs.LOADER.get(Mmmo.id("cross_ash_lake"));
        T.check(cross.objectives().stream().anyMatch(o -> o.type().equals("ferry") && o.target().equals(AshFerry.GOAL)), "渡る依頼に舟の目標が無い");
        T.check(QuestDefs.LOADER.get(Mmmo.id("ash_king_requiem")).objectives().stream().anyMatch(o -> o.target().equals("mmmo:sunken_ash_king")), "最後の依頼が王を倒さない");
        // どのメインの依頼も、上限のレベルで受けられる(2026-12-09: Lv70 の最後の依頼は最低 68 で、上限 60 では受けられなかった)
        int cap = com.mmmo.core.balance.Baseline.data().levelCap();
        for (QuestDef d : QuestDefs.LOADER.all().values())
            T.check(com.mmmo.quest.QuestRunner.minLevel(d) <= cap, "上限のレベルで受けられない依頼: Lv" + d.level());
        helper.succeed();
    }

    /**
     * 舟を出す(世界の中): 灯の依頼を終えていないと乗れない。舟が出ると進み、舟の人は湖の上でも灰呑み(AshvelLake)に襲われない。
     * 舵を切らずにいると最初の輪で呑まれ、傷は受けずに渡し場へ戻され、舟と灰呑みは消える。
     * (偽のプレイヤーは乗り物に乗れない: NeoForge の FakePlayer.startRiding は常に false。乗る・降りられないことは画面で確かめる)
     */
    @GameTest(template = "empty", timeoutTicks = 520, batch = "ashferry_ride")
    public static void ferryRideAndFail(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        ChunkPos c0 = new ChunkPos((int) AshFerryLayout.START_X >> 4, AshFerryLayout.Z >> 4);
        for (int dx = -7; dx <= 2; dx++) lv.getChunkSource().addRegionTicket(TicketType.FORCED, new ChunkPos(c0.x + dx, c0.z), 2, new ChunkPos(c0.x + dx, c0.z));
        ServerPlayer p = T.fakePlayer(helper, "ashferry_ride");
        double[] f = AshFerryLayout.ferrymanSpot();
        FerryBoat[] boats = new FerryBoat[1];
        helper.runAfterDelay(20, () -> {      // 区画が読み込まれるのを待つ
            p.teleportTo(lv, f[0], f[1], f[2], 0F, 0F);
            T.check(!AshFerry.ride(p), "灯の依頼の前に乗れる");
            p.setData(com.mmmo.core.registry.ModAttachments.QUESTS, com.mmmo.quest.QuestRunner.log(p).with(AshFerry.NEED_QUEST, new com.mmmo.quest.QuestLog.Entry(com.mmmo.quest.QuestLog.DONE, List.of())));
            T.check(AshFerry.allowed(p), "灯の依頼を終えても乗れない");
            T.check(AshFerry.start(p, false), "舟が出ない");
            boats[0] = AshFerry.boat(p);
            T.check(boats[0] != null && !boats[0].isRemoved(), "舟が無い");
        });
        helper.runAfterDelay(80, () -> {
            FerryBoat boat = boats[0];
            T.check(AshFerry.run(p) != null && AshFerry.run(p).along > 5 && boat.getX() < AshFerryLayout.START_X - 5, "舟が進まない");
            T.check(AshvelLake.inLake(boat.getX(), boat.getZ()) && !AshvelLake.danger(p), "舟の人が灰呑みに襲われる");
        });
        helper.runAfterDelay(320 + AshFerry.FAIL_TICKS, () -> {
            T.check(!AshFerry.riding(p), "呑まれても終わらない");
            T.check(boats[0].isRemoved(), "舟が残る");
            T.check(p.isAlive() && Math.abs(p.getX() - f[0]) < 6 && Math.abs(p.getZ() - f[2]) < 6, "渡し場へ戻らない(" + p.position() + ")");
            for (int dx = -7; dx <= 2; dx++) lv.getChunkSource().removeRegionTicket(TicketType.FORCED, new ChunkPos(c0.x + dx, c0.z), 2, new ChunkPos(c0.x + dx, c0.z));
            helper.succeed();
        });
    }
}
