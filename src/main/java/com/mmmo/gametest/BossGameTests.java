package com.mmmo.gametest;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.loot.GearData;
import com.mmmo.loot.Gear;
import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.core.registry.ModItems;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.kinds.GaleWarden;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.quest.QuestDefs;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.DungeonLayout;
import com.mmmo.world.DungeonRecords;
import com.mmmo.world.DungeonRun;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ボス(風穴の番人)の形態変化と弱点、ダンジョンの進行(封印・波・主・報酬・再挑戦の待ち・作り直し)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class BossGameTests {

    /** 体力が半分を切ると第二形態(速さ +2 割)。技は 8 種 + 咆哮。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void wardenPhaseChange(GameTestHelper helper) {
        GaleWarden w = helper.spawnWithNoFreeWill(ModEntityTypes.GALE_WARDEN.get(), 3.5F, 2F, 3.5F);
        w.setMobLevel(9);
        T.check(w.moveGoal().moves().size() == 9, "技の数: " + w.moveGoal().moves().size());
        double base = w.getAttributeValue(Attributes.MOVEMENT_SPEED);
        T.check(w.phase() == 1, "初めから第二形態");
        w.setHealth(w.getMaxHealth() * 0.45F);
        helper.runAfterDelay(3, () -> {
            T.check(w.phase() == 2, "半分を切っても第二形態にならない");
            T.check(w.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(GaleWarden.RAGE) != null, "速さの上乗せが無い");
            T.near(w.getAttributeValue(Attributes.MOVEMENT_SPEED), base * (1 + GaleWarden.PHASE2_SPEED), 1e-6, "第二形態の速さ");
            w.discard();
            helper.succeed();
        });
    }

    /** 予兆の赤いエリア: 踏み鳴らしは自分の周りの円(STOMP_R)、叩きつけは前の扇。ボスカードは速さと体力の 2 行。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void wardenRedAreas(GameTestHelper helper) {
        GaleWarden w = helper.spawn(ModEntityTypes.GALE_WARDEN.get(), 3.5F, 2F, 3.5F);
        w.resetSize();
        var in = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 3.5F, 2F, 6.5F);
        w.setMobLevel(9);
        com.mmmo.mob.fx.Telegraphs.last = null;
        helper.runAfterDelay(2, () -> {
            w.forceTarget(in);
            T.check(w.moveGoal().force("stomp"), "踏み鳴らしが無い");
        });
        helper.succeedWhen(() -> {
            var l = com.mmmo.mob.fx.Telegraphs.lastOf(w.getId());
            T.check(l != null && l.owner() == w.getId() && l.area().shape() == com.mmmo.mob.fx.Area.Shape.CIRCLE
                    && Math.abs(l.area().a() - GaleWarden.STOMP_R) < 1e-3, "踏み鳴らしの赤いエリアが無い");
            var c = com.mmmo.loot.BossCards.create(com.mmmo.loot.BossCards.WARDEN);
            T.check(c.joker() && c.lines().size() == 2, "番人のカード: " + c);
            w.discard();
            in.discard();
        });
    }

    /** 弱点: 核が開くと(崩れ)正面が 2 倍(崩れの 1.5 倍に乗る)。閉じている時の正面は 1 倍、背中は 1.2 倍。 */
    @GameTest(template = "empty")
    public static void wardenCoreWeakness(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "warden");
        GaleWarden w = helper.spawnWithNoFreeWill(ModEntityTypes.GALE_WARDEN.get(), 4.5F, 2F, 4.5F);
        w.setMobLevel(30);
        Vec3 f = Vec3.directionFromRotation(0F, w.yBodyRot);
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        p.moveTo(w.getX() + f.x * 3, w.getY(), w.getZ() + f.z * 3);
        T.check(!w.coreExposed(), "初めから核が開いている");
        T.near(loss(w, src, 4F), 4F, 1e-3, "閉じた核の正面");
        p.moveTo(w.getX() - f.x * 3, w.getY(), w.getZ() - f.z * 3);
        T.near(loss(w, src, 4F), 4F * GaleWarden.BACK_MULT, 1e-3, "背中");
        w.breakStance(null);
        T.check(w.coreExposed(), "崩れで核が開かない");
        p.moveTo(w.getX() + f.x * 3, w.getY(), w.getZ() + f.z * 3);
        T.near(loss(w, src, 4F), 4F * (GaleWarden.CORE_MULT + MmmoMob.BREAK_DAMAGE_MULT - 1), 1e-3, "開いた核の正面");
        w.discard();
        helper.succeed();
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }

    /** 5 件目の依頼は風穴の番人を倒す(JSON)。 */
    @GameTest(template = "empty")
    public static void bossQuestDefined(GameTestHelper helper) {
        var q = QuestDefs.LOADER.get(Mmmo.id("gale_warden"));
        T.check(q != null, "5 件目の依頼が無い");
        T.check(q.objectives().stream().anyMatch(o -> o.type().equals("kill") && o.target().equals("mmmo:gale_warden")), "番人の討伐が目標に無い");
        T.check(q.requires().contains("goblin_fort"), "前の依頼の条件が無い");   // 依頼者の指示 2026-11-15: 地下砦の後
        helper.succeed();
    }

    /**
     * ダンジョンの通し(地上の世界の同じ座標。部屋の空きと封印の所だけ掘る): 初めは各段の出口だけ封じる → 広間に入ると入口も封じて波 →
     * 全滅で次の波 → 段の終わりで開く → 主の間で番人 → 倒すと待ち時間 → 金の床で初回だけ報酬 → 誰も居なければ作り直し → 待ち時間の中は入れない。
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void dungeonRunFlow(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        carve(lv);
        ServerPlayer p = T.fakePlayer(helper, "dungeon");
        Progression.assignClass(p, ClassDefs.KNIGHT);
        DungeonRecords rec = DungeonRecords.get(lv.getServer());
        rec.forget(DungeonRun.id(), p.getUUID());
        DungeonRun.reset(lv);
        DungeonRun.Run run = DungeonRun.run(lv);
        DungeonDef def = DungeonDef.galeCave();
        run.allowed.add(p.getUUID());   // 鍵は DungeonKeyGameTests で確かめる

        try {
            T.check(!DungeonRun.sealed(lv, "to_hall1") && DungeonRun.sealed(lv, "to_hall2") && DungeonRun.sealed(lv, "to_boss") && DungeonRun.sealed(lv, "to_reward"), "初めの封印");
            List<ServerPlayer> ps = List.of(p);
            for (int s = 0; s < def.stages().size(); s++) {
                DungeonDef.Stage st = def.stages().get(s);
                DungeonLayout.Room room = DungeonLayout.PLAN.room(st.room());
                p.moveTo(room.x() + 0.5, DungeonLayout.FLOOR_Y + 1, room.z() + 3.5);
                DungeonRun.tick(lv, ps);
                // 猶予(2026-11-22): 入ってすぐは封じない。SEAL_DELAY の後に封じる
                T.check(!run.fighting && !DungeonRun.sealed(lv, st.enter()), st.room() + " で入ってすぐ封じた");
                for (int i = 0; i < DungeonRun.SEAL_DELAY / DungeonRun.INTERVAL; i++) DungeonRun.tick(lv, ps);
                T.check(run.fighting && run.stage == s, st.room() + " で戦いが始まらない");
                T.check(DungeonRun.sealed(lv, st.enter()) && DungeonRun.sealed(lv, st.exit()), st.room() + " の封印");
                for (int wv = 0; wv < st.waves().size(); wv++) {
                    int want = st.waves().get(wv).stream().mapToInt(DungeonDef.Group::count).sum();
                    T.check(DungeonRun.aliveCount(lv, run) == want, st.room() + " の波 " + wv + " の数: " + DungeonRun.aliveCount(lv, run) + " / " + want);
                    if (st.room().equals("boss")) T.check(lv.getEntity(run.alive.get(0)) instanceof GaleWarden, "主が番人ではない");
                    for (UUID u : new ArrayList<>(run.alive)) {
                        Entity e = lv.getEntity(u);
                        T.check(e != null && e.getTags().contains(DungeonRun.TAG), "出した敵に印が無い");
                        e.kill();
                    }
                    for (int i = 0; i <= DungeonRun.WAVE_GAP / DungeonRun.INTERVAL + 1; i++) DungeonRun.tick(lv, ps);
                }
                if (st.trick().isPresent()) {   // 部屋の仕掛け: 解くまで扉は開かない(2026-12-24)
                    T.check(run.fighting && !run.solved && run.stage == s, st.room() + " の仕掛けが残っているのに開いた");
                    run.solved = true;
                    com.mmmo.world.cave.DungeonTricks.clear(run);
                    for (UUID u : new ArrayList<>(run.alive)) if (lv.getEntity(u) instanceof Entity e) e.kill();
                    DungeonRun.tick(lv, ps);
                }
                T.check(!run.fighting && run.stage == s + 1, st.room() + " の段が終わらない");
                T.check(!DungeonRun.sealed(lv, st.enter()) && !DungeonRun.sealed(lv, st.exit()), st.room() + " の封印が開かない");
            }
            T.check(run.cleared, "制覇にならない");
            long now = lv.getServer().overworld().getGameTime();
            T.check(rec.readyAt(DungeonRun.id(), p.getUUID()) >= now + def.cooldownTicks() - 1, "再挑戦の待ち時間が付かない");
            DungeonLayout.Room reward = DungeonLayout.PLAN.room("reward");
            p.moveTo(reward.x() + 0.5, DungeonLayout.FLOOR_Y + 1, reward.z() + 0.5);
            DungeonRun.tick(lv, ps);
            T.check(rec.rewarded(DungeonRun.id(), p.getUUID()), "報酬の記録が無い");
            T.check(rewardCount(p) == 1, "報酬の武器の数: " + rewardCount(p));
            ItemStack w = rewardStack(p);
            GearData gear = Gear.data(w);
            T.check(gear.level() == def.rewardLevel() && gear.rarity() == GearRarity.RARE && gear.affixes().stream().filter(x -> !x.negative()).count() >= Baseline.data().growth().affix().lineCount(GearRarity.RARE)
                    && gear.affixes().stream().filter(x -> !x.negative()).count() <= Baseline.data().growth().affix().lineCount(GearRarity.RARE) + 1,   // 良い行の数(マイナスは別。2026-11-16)
                    "報酬の武器の個体: " + gear);
            T.check(Gear.attack(Baseline.data(), w) >= Baseline.weaponAttack(Baseline.data(), ModItems.SWORD_ATTACK_DAMAGE, def.rewardLevel(), GearRarity.NORMAL, 0, -1), "報酬の武器の攻撃力が低すぎる");
            p.moveTo(reward.x() + 0.5, DungeonLayout.FLOOR_Y + 1, reward.z() + 0.5);
            DungeonRun.tick(lv, ps);
            T.check(rewardCount(p) == 1, "報酬が 2 回出た");
            // 誰も居なくなると作り直す
            for (int i = 0; i <= DungeonRun.RESET_TICKS / DungeonRun.INTERVAL; i++) DungeonRun.tick(lv, List.of());
            T.check(run.stage == 0 && !run.cleared && DungeonRun.sealed(lv, "to_reward") && DungeonRun.sealed(lv, "to_hall2"), "作り直されない");
            // 待ち時間の中は広間に入っても始まらない
            DungeonLayout.Room hall1 = DungeonLayout.PLAN.room("hall1");
            p.moveTo(hall1.x() + 0.5, DungeonLayout.FLOOR_Y + 1, hall1.z() + 0.5);
            DungeonRun.tick(lv, ps);
            T.check(!run.fighting, "待ち時間の中で始まった");
        } finally {
            DungeonRun.reset(lv);
            rec.forget(DungeonRun.id(), p.getUUID());
        }
        helper.succeed();
    }

    private static ItemStack rewardStack(ServerPlayer p) {
        for (ItemStack s : p.getInventory().items) if (Gear.data(s).rarity() == GearRarity.RARE && s.is(ModItems.SWORD.get())) return s;
        return ItemStack.EMPTY;
    }

    private static int rewardCount(ServerPlayer p) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (Gear.data(s).rarity() == GearRarity.RARE && s.is(ModItems.SWORD.get())) n += s.getCount();
        return n;
    }

    /** 地上の世界に、部屋の床と空き(3 段)と封印の所だけ掘る(区画は同期で読み込む)。 */
    private static void carve(ServerLevel lv) {
        int x0 = WorldLayoutHelper.minX(), x1 = WorldLayoutHelper.maxX(), z0 = WorldLayoutHelper.minZ(), z1 = WorldLayoutHelper.maxZ();
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) lv.getChunk(cx, cz);
        BlockState floor = Blocks.STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        int fy = DungeonLayout.FLOOR_Y;
        for (DungeonLayout.Room r : DungeonLayout.PLAN.rooms()) {
            for (int x = r.x() - r.hw(); x <= r.x() + r.hw(); x++) {
                for (int z = r.z() - Math.max(r.hw(), r.hd()); z <= r.z() + Math.max(r.hw(), r.hd()); z++) {
                    if (!r.contains(x, z)) continue;
                    lv.setBlock(new BlockPos(x, fy, z), floor, 2);
                    for (int y = fy + 1; y <= fy + 3; y++) lv.setBlock(new BlockPos(x, y, z), air, 2);
                }
            }
        }
        for (DungeonLayout.Corridor c : DungeonLayout.PLAN.corridors()) for (BlockPos b : DungeonRun.sealBlocks(c.id())) lv.setBlock(b, air, 2);
        // 前の回の印つきの敵を消す
        for (MmmoMob m : lv.getEntitiesOfClass(MmmoMob.class, new net.minecraft.world.phys.AABB(x0, fy - 2, z0, x1, fy + 14, z1), e -> e.getTags().contains(DungeonRun.TAG))) m.discard();
    }

    /** ダンジョンの範囲(部屋と通路の外接)。 */
    private static final class WorldLayoutHelper {
        static int minX() {
            return DungeonLayout.PLAN.rooms().stream().mapToInt(r -> r.x() - r.hw()).min().orElse(0) - 2;
        }

        static int maxX() {
            return DungeonLayout.PLAN.rooms().stream().mapToInt(r -> r.x() + r.hw()).max().orElse(0) + 2;
        }

        static int minZ() {
            return DungeonLayout.PLAN.rooms().stream().mapToInt(r -> r.z() - Math.max(r.hw(), r.hd())).min().orElse(0) - 2;
        }

        static int maxZ() {
            return DungeonLayout.PLAN.rooms().stream().mapToInt(r -> r.z() + Math.max(r.hw(), r.hd())).max().orElse(0) + 2;
        }
    }
}
