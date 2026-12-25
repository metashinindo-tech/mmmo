package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.Gear;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.fx.Area;
import com.mmmo.mob.fx.Telegraphs;
import com.mmmo.mob.kinds.BlightedSpirit;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.QuestDef;
import com.mmmo.quest.QuestDefs;
import com.mmmo.world.Continent;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.DungeonRecords;
import com.mmmo.world.DungeonRun;
import com.mmmo.world.DungeonSite;
import com.mmmo.world.Dungeons;
import com.mmmo.world.Paths;
import com.mmmo.world.RootHollowLayout;
import com.mmmo.world.ShizukuLayout;
import com.mmmo.world.WorldShape;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * エルダのダンジョン「泉の底の根の洞」と主「蝕まれた森の精霊」(P4):
 * 間取り(野営 → 崖の裂け目 → 螺旋の坂 → 前室 → 広間 1 → 根の橋 → 広間 2 → 主の間 → 宝の間を歩ける。村の地面は変えない)、
 * 進行(封印・波・主・報酬・帰還)、主の形態変化・背中の弱点、予兆の赤いエリアと当たりの形が同じこと。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class RootHollowGameTests {

    private static final int F = RootHollowLayout.FLOOR_Y;

    private static void render() {
        String dir = System.getProperty("mmmo.preview");
        if (dir == null) return;
        try {
            ImageIO.write(SilvaraGameTests.iso(-1322, -2497, 72, F - 6, F + 5, false, 6), "png", new File(dir, "root_hollow_iso.png"));
            ImageIO.write(SilvaraGameTests.iso(RootHollowLayout.SHAFT_X, -2535, 26, 60, 100, false, 9), "png", new File(dir, "root_hollow_crag.png"));
            ImageIO.write(SilvaraGameTests.iso(RootHollowLayout.SHAFT_X, -2535, 26, 60, 100, true, 9), "png", new File(dir, "root_hollow_crag_sw.png"));
        } catch (Exception e) {
            Mmmo.LOGGER.warn("根の洞の絵を書けない: {}", e.toString());
        }
    }

    /** 洞の間取り(純関数): 野営から主の間・宝の間まで歩ける。部屋は地下で天井がある。村の地面と泉は変えない。 */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void rootHollowIsBuilt(GameTestHelper helper) {
        render();
        DungeonLayout.Plan plan = RootHollowLayout.PLAN;
        int sx = RootHollowLayout.SHAFT_X, cx = ShizukuLayout.CX, cz = ShizukuLayout.CZ, g = ShizukuLayout.G;
        T.check(Continent.regionAt(sx, RootHollowLayout.FACE_Z) == Continent.Region.ELDA, "入口がエルダの中でない");
        // 村の地面と泉はそのまま(洞は真下の深い所)
        T.check(WorldShape.blockAt(cx, g - 2, cz).is(Blocks.CRYING_OBSIDIAN), "泉の芯が変わった");
        for (int y = RootHollowLayout.CHIMNEY_TOP + 2; y <= g - 3; y++) T.check(!WorldShape.blockAt(cx, y, cz).isAir(), "泉の下が抜けている: y=" + y);
        // 野営 → 崖の裂け目の口
        BlockPos camp = new BlockPos(cx + ShizukuLayout.LODE_U, g + 1, cz + ShizukuLayout.LODE_V + 1);
        T.check(Paths.walk(camp, sx, RootHollowLayout.FACE_Z, 0) >= 0, "野営から洞の入口へ歩いて行けない");
        BlockPos mouth = new BlockPos(sx, RootHollowLayout.MOUTH_Y + 1, RootHollowLayout.FACE_Z);
        T.check(WorldShape.open(mouth.getX(), mouth.getY(), mouth.getZ()), "裂け目の口に立てない");
        // 裂け目の口は空まで開いている(真ん中の 1 列)。奥は天井がある
        T.check(WorldShape.blockAt(sx, RootHollowLayout.MOUTH_Y + 12, RootHollowLayout.FACE_Z - 2).isAir(), "裂け目が空まで開いていない");
        T.check(!WorldShape.blockAt(sx, RootHollowLayout.MOUTH_Y + RootHollowLayout.MOUTH_AIR + 1, RootHollowLayout.FACE_Z - RootHollowLayout.OPEN_DEPTH - 3).isAir(), "裂け目の奥に天井が無い");
        // 口 → 螺旋の坂 → 縦穴の底(底からしか行けない通路の真ん中)→ 各部屋
        DungeonLayout.Corridor link = plan.corridor("shaft_link");
        T.check(Paths.walk(mouth, link.middle()[0], link.middle()[1], 0) >= 0, "螺旋の坂で縦穴の底へ下りられない");
        BlockPos bottom = new BlockPos(link.middle()[0], F + 1, link.middle()[1]);
        T.check(WorldShape.open(bottom.getX(), bottom.getY(), bottom.getZ()), "縦穴の底の通路に立てない");
        T.check(Paths.walk(bottom, sx, RootHollowLayout.FACE_Z, 0) >= 0, "縦穴の底から地上へ戻れない");
        for (DungeonLayout.Room r : plan.rooms()) {
            if (r.kind() != DungeonLayout.Kind.PARKOUR) T.check(WorldShape.open(r.x(), F + 1, r.z()), r.id() + " の真ん中に立てない");   // アスレは淵(2026-11-27)
            // アスレ(淵の跳ねる茸。2026-11-27)の先の部屋は、アスレの出口の橋から歩いて行ける
            BlockPos from = r.z() > RootHollowLayout.ABYSS_Z1 ? new BlockPos(plan.room("hall1").x(), F + 1, RootHollowLayout.ABYSS_Z1) : bottom;
            if (r.kind() != DungeonLayout.Kind.PARKOUR) T.check(Paths.walk(from, r.x(), r.z(), 0) >= 0, r.id() + " へ歩いて行けない");
            boolean roof = false;
            for (int y = F + 2; y <= F + 40; y++) if (!WorldShape.blockAt(r.x() + 3, y, r.z() + 3).isAir()) roof = true;
            T.check(roof, r.id() + " に天井が無い");
        }
        // 通路の封印の所は幅 3・高さ 4 が空いている(根の橋は両脇が見えない壁)
        for (DungeonLayout.Corridor c : plan.corridors())
            for (BlockPos b : DungeonRun.sealBlocks(Dungeons.ROOT_HOLLOW, c.id())) T.check(WorldShape.blockAt(b.getX(), b.getY(), b.getZ()).isAir(), c.id() + " の封印の所が空いていない: " + b);
        // 根の橋は跳ねる茸のアスレになった(2026-11-27): 淵の真ん中は穴、入口の橋へは縦穴の底から歩いて行ける
        int hx = plan.room("hall1").x(), mz = (RootHollowLayout.ABYSS_Z0 + RootHollowLayout.ABYSS_Z1) / 2;
        T.check(WorldShape.blockAt(hx + 5, F - 8, mz).isAir() && WorldShape.blockAt(hx + 5, F, mz).isAir(), "淵が穴になっていない");
        BlockPos pkIn = RootHollowLayout.parkourStart();
        T.check(Paths.walk(bottom, pkIn.getX(), pkIn.getZ(), 0) >= 0, "縦穴の底からアスレの入口へ歩いて行けない");
        // 地底湖: 水の輪と、渡れる島
        DungeonLayout.Room hall2 = plan.room("hall2");
        T.check(WorldShape.blockAt(hall2.x() - 10, F, hall2.z()).is(Blocks.WATER), "地底湖に水が無い");
        // 主の間: 平らで、柱が無い(真ん中の 1 つを除いて、床の上 3 段が空いている)
        DungeonLayout.Room boss = plan.room("boss");
        for (int dx = -17; dx <= 17; dx++) for (int dz = -17; dz <= 17; dz++) {
            if (dx * dx + dz * dz > 17 * 17) continue;
            T.check(WorldShape.open(boss.x() + dx, F + 1, boss.z() + dz) && WorldShape.blockAt(boss.x() + dx, F + 3, boss.z() + dz).isAir(), "主の間が平らでない: " + dx + ", " + dz);
        }
        // 宝の間: 真ん中の 3×3 が報酬の床
        DungeonLayout.Room reward = plan.room("reward");
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            T.check(WorldShape.blockAt(reward.x() + dx, F, reward.z() + dz).is(Blocks.PEARLESCENT_FROGLIGHT), "報酬の床が無い");
        // 帰る所(野営)に立てる
        BlockPos back = Dungeons.ROOT_HOLLOW.returnPos();
        T.check(WorldShape.open(back.getX(), back.getY(), back.getZ()), "帰る所に立てない");
        helper.succeed();
    }

    /** 定義: 段の部屋と通路が間取りにある。主は蝕まれた森の精霊。7 件目のメインは第1章で、巣の女王の後。 */
    @GameTest(template = "empty")
    public static void rootHollowDefined(GameTestHelper helper) {
        DungeonDef def = DungeonDef.rootHollow();
        T.check(def.rewardLevel() == 20 && def.stages().size() == 3, "定義: " + def);
        for (DungeonDef.Stage st : def.stages()) {
            T.check(RootHollowLayout.PLAN.room(st.room()) != null && RootHollowLayout.PLAN.corridor(st.enter()) != null && RootHollowLayout.PLAN.corridor(st.exit()) != null, st.room() + " の部屋か通路が間取りに無い");
            for (List<DungeonDef.Group> wave : st.waves()) for (DungeonDef.Group grp : wave) {
                T.check(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(grp.mob()), grp.mob() + " が登録に無い");
                T.check(grp.level() >= 10 && grp.level() <= 20, grp.mob() + " のレベル: " + grp.level());
            }
        }
        T.check(def.stages().get(2).waves().get(0).get(0).mob().equals(Mmmo.id(BlightedSpirit.ID)), "主が精霊でない");
        T.check(Dungeons.byId(RootHollowLayout.ID) == Dungeons.ROOT_HOLLOW && Dungeons.ALL.contains(Dungeons.ROOT_HOLLOW), "ダンジョンの一覧");
        QuestDef q = QuestDefs.of("root_source");
        T.check(q != null && q.chapter() == 1 && q.requires().contains("queen_nest") && q.level() == 20, "7 件目のメイン: " + q);
        T.check(q.objectives().stream().anyMatch(o -> o.type().equals("kill") && o.target().equals("mmmo:blighted_spirit")), "精霊を鎮める目標が無い");
        T.check(q.objectives().stream().anyMatch(o -> o.type().equals("reach") && o.target().equals("root_hollow")), "洞へ行く目標が無い");
        helper.succeed();
    }

    /**
     * 進行の通し(地上の世界の同じ座標。部屋の床と空きと封印の所だけ作る): 初めは各段の出口だけ根の格子で封じる → 広間で波 → 段の終わりで開く →
     * 主の間で精霊 → 倒すと待ち時間 → 報酬の床で初回だけ Lv20 レアの武器 → 野営へ帰る。古の風穴の進み具合とは別々に持つ。
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void rootHollowRunFlow(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        DungeonSite site = Dungeons.ROOT_HOLLOW;
        carve(lv, site);
        ServerPlayer p = T.fakePlayer(helper, "roothollow");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        p.getInventory().clearContent();
        DungeonRecords rec = DungeonRecords.get(lv.getServer());
        rec.forget(site.id(), p.getUUID());
        DungeonRun.reset(lv, site);
        DungeonRun.Run run = DungeonRun.run(lv, site);
        run.allowed.add(p.getUUID());   // 鍵は DungeonKeyGameTests で確かめる
        T.check(run != DungeonRun.run(lv), "古の風穴と進み具合を共有している");
        DungeonDef def = site.def();
        try {
            T.check(!DungeonRun.sealed(lv, site, "to_hall1") && DungeonRun.sealed(lv, site, "to_hall2") && DungeonRun.sealed(lv, site, "to_boss") && DungeonRun.sealed(lv, site, "to_reward"), "初めの封印");
            T.check(lv.getBlockState(DungeonRun.sealBlocks(site, "to_boss").get(0)).is(Blocks.MANGROVE_ROOTS), "封印が根の格子でない");
            List<ServerPlayer> ps = List.of(p);
            for (int s = 0; s < def.stages().size(); s++) {
                DungeonDef.Stage st = def.stages().get(s);
                DungeonLayout.Room room = site.plan().room(st.room());
                p.moveTo(room.x() + 0.5, F + 1, room.z() + 3.5);
                DungeonRun.tick(lv, ps, site);
                // 猶予(2026-11-22): 入ってすぐは封じない。SEAL_DELAY の後に封じる
                T.check(!run.fighting && !DungeonRun.sealed(lv, site, st.enter()), st.room() + " で入ってすぐ封じた");
                for (int i = 0; i < DungeonRun.SEAL_DELAY / DungeonRun.INTERVAL; i++) DungeonRun.tick(lv, ps, site);
                T.check(run.fighting && run.stage == s, st.room() + " で戦いが始まらない");
                T.check(DungeonRun.sealed(lv, site, st.enter()) && DungeonRun.sealed(lv, site, st.exit()), st.room() + " の封印");
                for (int wv = 0; wv < st.waves().size(); wv++) {
                    int want = st.waves().get(wv).stream().mapToInt(DungeonDef.Group::count).sum();
                    T.check(DungeonRun.aliveCount(lv, run) == want, st.room() + " の波 " + wv + " の数: " + DungeonRun.aliveCount(lv, run) + " / " + want);
                    if (st.room().equals("boss")) T.check(lv.getEntity(run.alive.get(0)) instanceof BlightedSpirit, "主が精霊ではない");
                    for (UUID u : new ArrayList<>(run.alive)) {
                        Entity e = lv.getEntity(u);
                        T.check(e != null && e.getTags().contains(DungeonRun.TAG), "出した敵に印が無い");
                        e.kill();
                    }
                    for (int i = 0; i <= DungeonRun.WAVE_GAP / DungeonRun.INTERVAL + 1; i++) DungeonRun.tick(lv, ps, site);
                }
                if (st.trick().isPresent()) {   // 部屋の仕掛け: 解くまで扉は開かない(2026-12-24)
                    T.check(run.fighting && !run.solved && run.stage == s, st.room() + " の仕掛けが残っているのに開いた");
                    run.solved = true;
                    com.mmmo.world.cave.DungeonTricks.clear(run);
                    for (UUID u : new ArrayList<>(run.alive)) if (lv.getEntity(u) instanceof Entity e) e.kill();
                    DungeonRun.tick(lv, ps, site);
                }
                T.check(!run.fighting && run.stage == s + 1, st.room() + " の段が終わらない");
                T.check(!DungeonRun.sealed(lv, site, st.enter()) && !DungeonRun.sealed(lv, site, st.exit()), st.room() + " の封印が開かない");
            }
            T.check(run.cleared, "制覇にならない");
            long now = lv.getServer().overworld().getGameTime();
            T.check(rec.readyAt(site.id(), p.getUUID()) >= now + def.cooldownTicks() - 1, "再挑戦の待ち時間が付かない");
            T.check(rec.readyAt(Dungeons.GALE_CAVE.id(), p.getUUID()) < now + def.cooldownTicks() - 1, "古の風穴にも待ち時間が付いた");
            DungeonLayout.Room reward = site.plan().room("reward");
            p.moveTo(reward.x() + 0.5, F + 1, reward.z() + 0.5);
            DungeonRun.tick(lv, ps, site);
            T.check(rec.rewarded(site.id(), p.getUUID()), "報酬の記録が無い");
            ItemStack w = ItemStack.EMPTY;
            for (ItemStack s : p.getInventory().items) if (s.is(ModItems.SWORD.get()) && Gear.data(s).rarity() == GearRarity.RARE) w = s;
            T.check(!w.isEmpty() && Gear.data(w).level() == 20, "報酬の武器: " + w);
            // 帰還の転送は、テスト用プレイヤー(通信が無い)では動かない。帰る所に立てることは rootHollowIsBuilt が見る
            for (int i = 0; i <= DungeonRun.RESET_TICKS / DungeonRun.INTERVAL; i++) DungeonRun.tick(lv, List.of(), site);
            T.check(run.stage == 0 && !run.cleared && DungeonRun.sealed(lv, site, "to_reward"), "作り直されない");
        } finally {
            DungeonRun.reset(lv, site);
            rec.forget(site.id(), p.getUUID());
        }
        helper.succeed();
    }

    /** 地上の世界に、部屋の床と空き(3 段)と封印の所だけ作る(区画は同期で読み込む)。 */
    private static void carve(ServerLevel lv, DungeonSite site) {
        BlockState floor = Blocks.STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        int fy = site.floorY();
        for (DungeonLayout.Room r : site.plan().rooms()) {
            int ext = Math.max(r.hw(), r.hd());
            for (int cx = (r.x() - ext) >> 4; cx <= (r.x() + ext) >> 4; cx++) for (int cz = (r.z() - ext) >> 4; cz <= (r.z() + ext) >> 4; cz++) lv.getChunk(cx, cz);
            for (int x = r.x() - ext; x <= r.x() + ext; x++) {
                for (int z = r.z() - ext; z <= r.z() + ext; z++) {
                    if (!r.contains(x, z)) continue;
                    lv.setBlock(new BlockPos(x, fy, z), floor, 2);
                    for (int y = fy + 1; y <= fy + 4; y++) lv.setBlock(new BlockPos(x, y, z), air, 2);
                }
            }
            for (MmmoMob m : lv.getEntitiesOfClass(MmmoMob.class, new net.minecraft.world.phys.AABB(r.x() - ext, fy - 2, r.z() - ext, r.x() + ext, fy + 14, r.z() + ext), e -> e.getTags().contains(DungeonRun.TAG))) m.discard();
        }
        for (DungeonLayout.Corridor c : site.plan().corridors()) for (BlockPos b : DungeonRun.sealBlocks(site, c.id())) {
            lv.getChunk(b.getX() >> 4, b.getZ() >> 4);
            lv.setBlock(b, air, 2);
        }
        BlockPos back = site.returnPos();
        lv.getChunk(back.getX() >> 4, back.getZ() >> 4);
    }

    // ---- 主

    /** 体力が半分を切ると第二形態(背中の茸が開く・速さ +15%)。技は 10 種 + 咆哮。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void spiritPhaseChange(GameTestHelper helper) {
        BlightedSpirit s = helper.spawnWithNoFreeWill(ModEntityTypes.BLIGHTED_SPIRIT.get(), 3.5F, 2F, 3.5F);
        s.setMobLevel(20);
        T.check(s.moveGoal().moves().size() == 11, "技の数: " + s.moveGoal().moves().size());
        for (Move m : s.moveGoal().moves()) T.check(com.mmmo.mob.ai.MoveTimings.of(BlightedSpirit.ID, m.anim(), null) != null, m.id + " の時刻が表に無い");
        double base = s.getAttributeValue(Attributes.MOVEMENT_SPEED);
        T.check(s.phase() == 1, "初めから第二形態");
        s.setHealth(s.getMaxHealth() * 0.45F);
        helper.runAfterDelay(3, () -> {
            T.check(s.phase() == 2, "半分を切っても第二形態にならない");
            T.near(s.getAttributeValue(Attributes.MOVEMENT_SPEED), base * (1 + BlightedSpirit.PHASE2_SPEED), 1e-6, "第二形態の速さ");
            s.discard();
            helper.succeed();
        });
    }

    /** 弱点は背中の茸: 第一形態は背後から 1.2 倍、第二形態は 1.6 倍、崩れている間は 2.2 倍(崩れの 1.5 倍に乗る)。正面は 1 倍。 */
    @GameTest(template = "empty")
    public static void spiritBackWeakness(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "spirit");
        BlightedSpirit s = helper.spawnWithNoFreeWill(ModEntityTypes.BLIGHTED_SPIRIT.get(), 4.5F, 2F, 4.5F);
        s.setMobLevel(40);
        Vec3 f = Vec3.directionFromRotation(0F, s.yBodyRot);
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        p.moveTo(s.getX() + f.x * 4, s.getY(), s.getZ() + f.z * 4);
        T.near(loss(s, src, 4F), 4F, 1e-3, "正面");
        p.moveTo(s.getX() - f.x * 4, s.getY(), s.getZ() - f.z * 4);
        T.near(loss(s, src, 4F), 4F * BlightedSpirit.BUD_MULT, 1e-3, "つぼみの背中");
        T.check(!s.bloomExposed(), "第一形態で茸がむき出し");
        s.enterPhase2();
        T.near(loss(s, src, 4F), 4F * BlightedSpirit.BLOOM_MULT, 1e-3, "開いた茸の背中");
        s.breakStance(null);
        T.check(s.bloomExposed(), "崩れで茸がむき出しにならない");
        T.near(loss(s, src, 4F), 4F * (BlightedSpirit.EXPOSED_MULT + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, "むき出しの茸");
        p.moveTo(s.getX() + f.x * 4, s.getY(), s.getZ() + f.z * 4);
        T.near(loss(s, src, 4F), 4F * MmmoMob.BREAK_DAMAGE_MULT, 1e-3, "崩れの間の正面");
        s.discard();
        helper.succeed();
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }

    /**
     * 予兆の赤いエリアと当たりは同じ形: 踏み鳴らしは、溜めの始めに前の円を溜めの長さだけ見せ、埋まり切った時にその円の中だけを打つ。
     * 当たるのは赤いエリアが埋まり切った時。円の外の相手には当たらない。
     */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void spiritTelegraphMatchesHit(GameTestHelper helper) {
        BlightedSpirit s = helper.spawn(ModEntityTypes.BLIGHTED_SPIRIT.get(), 2.5F, 2F, 2.5F);
        s.resetSize();
        IronGolem in = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 2.5F, 2F, 6.5F);
        // 円の外の的は横へ置く(試験の区画の中。奥へ離すと隣の試験の敵に打たれる)
        IronGolem out = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 10.5F, 2F, 1.5F);
        s.setMobLevel(20);
        Telegraphs.last = null;
        helper.runAfterDelay(2, () -> {
            s.forceTarget(in);
            T.check(s.moveGoal().force("stomp"), "踏み鳴らしが無い");
        });
        // 自分で先に別の技を選ぶことがあるので、踏み鳴らしの予兆(半径 STOMP_R の円)が出た時の体力から比べる
        float[] hp = {-1F, -1F};
        long[] shownAt = {0};
        int[] windup = {0};
        helper.succeedWhen(() -> {
            // 持ち主ごとの最後の予兆を見る(並んだ他の試験の敵の予兆で上書きされない)
            var last = Telegraphs.lastOf(s.getId());
            if (hp[0] < 0 && last != null && last.owner() == s.getId()
                    && last.area().shape() == Area.Shape.CIRCLE && Math.abs(last.area().a() - BlightedSpirit.STOMP_R) < 1e-4) {
                Area a = last.area();
                T.check(last.ticks() == com.mmmo.mob.ai.MoveTimings.of(BlightedSpirit.ID, "stomp", null).windup(), "予兆の長さ: " + last.ticks());
                T.check(a.contains(in.position(), 0) && !a.contains(out.position(), out.getBbWidth() / 2), "的の置き方: " + a);
                T.check(s.areas().size() == 1 && s.areas().get(0).equals(a), "覚えた範囲が予兆と違う");
                T.check(Telegraphs.active(s), "予兆を出した印が無い");
                hp[0] = in.getHealth();
                hp[1] = out.getHealth();
                shownAt[0] = helper.getTick();
                windup[0] = last.ticks();
            }
            if (hp[0] < 0) throw new GameTestAssertException("まだ踏み鳴らしの予兆が出ない");
            if (in.getHealth() >= hp[0]) throw new GameTestAssertException("まだ円の中の相手に当たっていない");
            T.check(out.getHealth() >= hp[1], "円の外の相手に当たった");
            // 当たるのは、赤いエリアが埋まり切った時(出てから溜めの長さの後)
            T.between(helper.getTick() - shownAt[0], windup[0] - 2, windup[0] + 2, "予兆から当たりまでの tick");
        });
    }

    /** 範囲の形(純粋な決まり): 円・輪・直線・扇の内と外、体の幅の足し方、高さ、埋まる順。 */
    @GameTest(template = "empty")
    public static void areaShapes(GameTestHelper helper) {
        Vec3 o = new Vec3(10, 64, 10);
        Area circle = Area.circle(o, 5);
        T.check(circle.contains(14, 10) && !circle.contains(16, 10) && circle.contains(new Vec3(15.4, 64, 10), 0.5) && !circle.contains(new Vec3(12, 70, 10), 0), "円");
        T.check(circle.order(10, 10) < circle.order(13, 10) && Math.abs(circle.order(15, 10) - 1) < 1e-9, "円の埋まる順");
        Area ring = Area.ring(o, 4, 12);
        T.check(!ring.contains(12, 10) && ring.contains(18, 10) && !ring.contains(23, 10), "輪(内側は安全)");
        T.check(Math.abs(ring.order(14, 10)) < 1e-9 && Math.abs(ring.order(22, 10) - 1) < 1e-9, "輪の埋まる順");
        // yaw 0 = 南(+z)、yaw 90 = 西(−x)
        Area line = Area.line(o, 0F, 16, 2);
        T.check(line.contains(10, 20) && line.contains(11.9, 25.9) && !line.contains(12.5, 20) && !line.contains(10, 27) && !line.contains(10, 9), "直線");
        T.check(line.order(10, 12) < line.order(10, 20), "直線の埋まる順");
        Area west = Area.line(o, 90F, 16, 2);
        T.check(west.contains(0, 10) && !west.contains(20, 10), "直線の向き");
        T.near(Area.yawOf(new Vec3(-1, 0, 0)), 90, 1e-4, "向きの角度");
        Area fan = Area.fan(o, 0F, 6, 40);
        T.check(fan.contains(10, 15) && fan.contains(12.5, 13.5) && !fan.contains(15, 11) && !fan.contains(10, 17) && !fan.contains(10, 7), "扇");
        T.check(fan.center().equals(o) && line.center().distanceTo(new Vec3(10, 64, 18)) < 1e-9, "形の真ん中");
        helper.succeed();
    }
}
