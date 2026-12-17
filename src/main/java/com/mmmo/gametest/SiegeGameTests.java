package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModItems;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.MobDefs;
import com.mmmo.mob.ai.Moves;
import com.mmmo.party.Clans;
import com.mmmo.party.Parties;
import com.mmmo.world.FortLayout;
import com.mmmo.world.Forts;
import com.mmmo.world.SiegeRoles;
import com.mmmo.world.SiegeUnits;
import com.mmmo.world.Sieges;
import com.mmmo.world.Travel;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 攻城戦(依頼者の決定 2026-11-23): 申し込みの決まり(見つけた砦・リーダーと副リーダー・持ち主の半数・現実の 1 日・1 クラン 1 砦)、
 * 砦の形の補助、攻城戦の間だけ攻める側が壁を壊せ、終わると直る、持ち主の飾り、対人、衛兵、発見。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class SiegeGameTests {

    /** 西の城壁(面の位置 5)の外の面に、梯子が残っているか。 */
    private static boolean ladderUpAfter(ServerLevel level, WorldLayout.Fort f) {
        int[] lc = FortLayout.world(f, -(FortLayout.HALF + 1), 5);
        for (int y = f.y() + 1; y <= f.y() + FortLayout.WALL_H; y++) if (level.getBlockState(new BlockPos(lc[0], y, lc[1])).is(Blocks.LADDER)) return true;
        return false;
    }

    /**
     * 区画を読み込んで留め、実体が動く段になるまで待つ(getChunk だけだと、区画の段の切り替えが後から届いて、置いた実体が見えない事がある)。
     * 留めた区画は unpin で外す。
     */
    private static void pin(ServerLevel level, java.util.Set<Long> pinned, BlockPos... at) {
        for (BlockPos p : at) {
            if (pinned.add(net.minecraft.world.level.ChunkPos.asLong(p))) level.setChunkForced(p.getX() >> 4, p.getZ() >> 4, true);
            level.getChunk(p.getX() >> 4, p.getZ() >> 4);
        }
        for (BlockPos p : at)
            for (int i = 0; i < 4000 && !level.isPositionEntityTicking(p); i++)
                if (!level.getChunkSource().pollTask()) java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);
    }

    private static void unpin(ServerLevel level, java.util.Set<Long> pinned) {
        for (long c : pinned) level.setChunkForced(net.minecraft.world.level.ChunkPos.getX(c), net.minecraft.world.level.ChunkPos.getZ(c), false);
        pinned.clear();
    }

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("mmmo-siege-test-" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static Clans.Clan clan(Clans clans, String tag, String name, int size) {
        UUID lead = id(tag + "0");
        T.check(clans.create(lead, tag + "0", name, 0) == Clans.Result.OK, name + " を作れない");
        Clans.Clan c = clans.of(lead);
        for (int k = 1; k < size; k++) T.check(clans.invite(lead, id(tag + k), 0) == Clans.Result.OK && clans.accept(id(tag + k), tag + k, c.id(), 1) == Clans.Result.OK, name + " に入れない");
        return c;
    }

    @GameTest(template = "empty")
    public static void declareRules(GameTestHelper helper) {
        Clans clans = new Clans();
        Forts forts = new Forts();
        Clans.Clan atk = clan(clans, "a", "攻め手", 2), def = clan(clans, "d", "守り手", 4);
        UUID lead = id("a0"), member = id("a1"), dLead = id("d0");
        String f1 = WorldLayout.FORTS.get(0).id(), f2 = WorldLayout.FORTS.get(1).id();
        long now = 10_000_000_000L;
        T.check(Sieges.check(clans, forts, lead, f1, now, u -> true) == Sieges.Result.NOT_FOUND, "見つけていない砦を攻められた");
        forts.find(lead, f1);
        forts.find(member, f1);
        T.check(Sieges.check(clans, forts, lead, f1, now, u -> true) == Sieges.Result.OK, "持ち主の居ない砦を攻められない");
        T.check(Sieges.check(clans, forts, member, f1, now, u -> true) == Sieges.Result.NOT_STAFF, "ただのメンバーが申し込めた");
        T.check(Sieges.check(clans, forts, id("none"), f1, now, u -> true) == Sieges.Result.NO_CLAN, "クランなしで申し込めた");
        T.check(Sieges.check(clans, forts, lead, "fort_nowhere", now, u -> true) == Sieges.Result.UNKNOWN, "無い砦");
        // 持ち主の居る砦: 落としてから現実の 1 日は攻められない、持ち主の半数(切り上げ)が居る時だけ
        forts.setOwner(f1, def.id(), now - 1000);
        T.check(Sieges.check(clans, forts, lead, f1, now, u -> true) == Sieges.Result.PROTECTED, "落としたばかりの砦を攻められた");
        forts.setOwner(f1, def.id(), now - Forts.PROTECT_MS - 1);
        T.check(forts.protectLeft(clans, f1, now) == 0, "1 日の後も守られている");
        Set<UUID> one = Set.of(dLead), two = Set.of(dLead, id("d1"));
        T.check(Sieges.check(clans, forts, lead, f1, now, one::contains) == Sieges.Result.FEW_DEFENDERS, "4 人中 1 人しか居ないのに攻められた");
        T.check(Sieges.check(clans, forts, lead, f1, now, two::contains) == Sieges.Result.OK, "4 人中 2 人居るのに攻められない");
        forts.find(dLead, f1);
        T.check(Sieges.check(clans, forts, dLead, f1, now, u -> true) == Sieges.Result.OWN, "自分の砦を攻められた");
        T.check(Sieges.needOnline(1) == 1 && Sieges.needOnline(4) == 2 && Sieges.needOnline(5) == 3 && Sieges.needOnline(6) == 3, "半数の切り上げ");
        // 1 クランが持てる砦は 1 つ(新しく落とすと前の砦は手放す)
        forts.setOwner(f2, def.id(), now);
        T.check(f2.equals(forts.fortOf(def.id())) && forts.owner(clans, f1) == null, "前の砦を手放していない");
        // 保存して読み直しても残る
        Forts back = Forts.load(forts.save(new CompoundTag(), helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        T.check(back.found(lead, f1) && def.id().equals(back.owner(clans, f2).clan()), "保存で消えた");
        // クランが無くなれば持ち主なし
        T.check(clans.disband(dLead) == Clans.Result.OK && forts.owner(clans, f2) == null, "解散したクランが砦を持っている");
        // 旗: 攻める側だけなら進み、争えば止まり、誰も居なければ戻る
        T.check(Sieges.nextHold(0, true, false, 20) == 20 && Sieges.nextHold(20, true, true, 20) == 20 && Sieges.nextHold(20, false, false, 20) == 0
                && Sieges.nextHold(Sieges.HOLD_TICKS - 5, true, false, 20) == Sieges.HOLD_TICKS, "旗の進み");
        T.check(atk.staff(lead), "リーダーが staff でない");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fortShapeHelpers(GameTestHelper helper) {
        for (WorldLayout.Fort f : WorldLayout.FORTS) {
            for (int lx = -FortLayout.HALF - 1; lx <= FortLayout.HALF + 1; lx++) {
                for (int lz = -FortLayout.HALF - 1; lz <= FortLayout.HALF + 1; lz++) {
                    int[] w = FortLayout.world(f, lx, lz), back = FortLayout.local(f, w[0], w[1]);
                    T.check(back[0] == lx && back[1] == lz, f.id() + " の座標の行き来");
                    BlockState[] col = new BlockState[WorldShape.HEIGHT];
                    java.util.Arrays.fill(col, Blocks.AIR.defaultBlockState());
                    boolean structure = FortLayout.overlay(w[0], w[1], col) == FortLayout.STRUCTURE;
                    T.check(structure == (FortLayout.wall(lx, lz) || FortLayout.yard(lx, lz)), f.id() + " の砦の判定が形と違う: " + lx + "," + lz);
                    T.check(!(FortLayout.wall(lx, lz) && FortLayout.yard(lx, lz)), f.id() + " の壁と中庭が重なる: " + lx + "," + lz);
                    if (FortLayout.gate(lx, lz)) T.check(col[f.y() + 1 - WorldShape.MIN_Y].isAir(), f.id() + " の門が開いていない");
                }
            }
            BlockPos home = Forts.homePos(f), flag = Forts.flagPos(f), gate = Forts.gatePos(f);
            int[] hl = FortLayout.local(f, home.getX(), home.getZ()), gl = FortLayout.local(f, gate.getX(), gate.getZ());
            T.check(FortLayout.yard(hl[0], hl[1]) && !FortLayout.dais(hl[0], hl[1]) && Forts.inYard(f, home.getX(), home.getY(), home.getZ()), f.id() + " の復活の場所が中庭でない");
            T.check(FortLayout.gate(gl[0], gl[1]) && flag.getX() == f.x() && flag.getZ() == f.z(), f.id() + " の門と旗");
            T.check(Forts.decorSpot(f, home) && !Forts.decorSpot(f, flag) && !Forts.wallSpot(f, home), f.id() + " の飾れる所");
            int[] wall = FortLayout.world(f, FortLayout.HALF, 0);
            T.check(Forts.wallSpot(f, new BlockPos(wall[0], f.y() + 3, wall[1])) && Forts.decorSpot(f, new BlockPos(wall[0], f.y() + 3, wall[1])), f.id() + " の壁の所(持ち主は壁も飾れる)");
            T.check(!Forts.decorSpot(f, gate.above()) && Forts.decorSpot(f, gate.above(FortLayout.GATE_H)), f.id() + " の落とし格子の通り道を飾れた");
            T.check(Forts.near(f.x() + Forts.FIND_RANGE, f.z()) == f && Forts.near(f.x() + Forts.FIND_RANGE + 1, f.z()) == null, f.id() + " の見つける距離");
        }
        helper.succeed();
    }

    /** 攻城戦の間だけ攻める側が壁を壊せ、終わると直る。勝つとクランの砦(転移・復活・飾り)。衛兵は出て、終わると消える。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void siegeBreaksWallsAndRestores(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        WorldLayout.Fort f = WorldLayout.FORTS.get(0);
        Clans clans = Clans.get(server);
        Forts forts = Forts.get(server);
        ServerPlayer a = T.fakePlayer(helper, "siege_a"), out = T.fakePlayer(helper, "siege_out");
        Parties.TEST_PLAYERS.put(a.getUUID(), a);
        level.getChunk(f.x() >> 4, f.z() >> 4);
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) level.getChunk((f.x() >> 4) + dx, (f.z() >> 4) + dz);
        List<BlockPos> gate = new ArrayList<>();
        for (int lx = -FortLayout.GATE_HALF; lx <= FortLayout.GATE_HALF; lx++) {
            int[] w = FortLayout.world(f, lx, -FortLayout.HALF);
            for (int y = f.y() + 1; y <= f.y() + FortLayout.GATE_H; y++) gate.add(new BlockPos(w[0], y, w[1]));
        }
        Sieges.Siege s = null;
        java.util.Set<Long> pinned = new java.util.HashSet<>();
        try {
            T.check(clans.create(a.getUUID(), "siege_a", "試験の攻め手", 0) == Clans.Result.OK, "クランを作れない");
            UUID atk = clans.of(a.getUUID()).id();
            int[] w = FortLayout.world(f, FortLayout.HALF, 0);
            BlockPos wall = new BlockPos(w[0], f.y() + 3, w[1]);
            BlockPos yard = Forts.homePos(f);
            T.check(!Sieges.mayBreak(level, a, wall), "攻城戦でないのに壁を壊せた");
            // 普段の世界に砦の壁を建て、門の通り道を空けておく
            Sieges.restore(level, f);
            for (BlockPos p : gate) level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            s = Sieges.start(server, level, f.id(), atk, null);
            T.check(forts.broken(f.id()), "始めた時に直す印が付かない");
            T.check(!Sieges.mayBreak(level, a, wall), "写す前に壁を壊せた");
            Sieges.step(server, s, server.overworld().getGameTime());
            T.check(s.snapped() && forts.snap(f.id()) != null, "城壁を写さない");
            T.check(Sieges.mayBreak(level, a, wall) && Sieges.mayBreak(level, a, yard.below()) && !Sieges.mayBreak(level, a, Forts.flagPos(f).below())
                    && !Sieges.mayBreak(level, out, wall), "攻城戦の壊せる所と人(砦のどこでも。旗の台は除く)");
            // 砦の周りの地形のままの地面も壊せて(範囲の中だけ)、終わると直る
            int[] ow = FortLayout.world(f, 0, FortLayout.HALF + 12);
            BlockState[] ocol = WorldShape.column(ow[0], ow[1]).clone();
            int oy = ocol.length - 1;
            while (oy > 0 && ocol[oy].isAir()) oy--;
            BlockPos ground = new BlockPos(ow[0], oy + WorldShape.MIN_Y, ow[1]);
            level.setBlock(ground, ocol[oy], 3);
            int[] fw = FortLayout.world(f, 0, Sieges.AREA + 3);
            BlockPos far = new BlockPos(fw[0], ground.getY(), fw[1]);
            level.setBlock(far, WorldShape.column(fw[0], fw[1])[ground.getY() - WorldShape.MIN_Y], 3);
            T.check(Sieges.mayBreak(level, a, ground) && !Sieges.mayBreak(level, out, ground), "砦の周りの地面を壊せない");
            T.check(!Sieges.mayBreak(level, a, far), "範囲の外の地面を壊せた");
            T.check(!net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(level, ground, level.getBlockState(ground), a)).isCanceled(), "周りの地面を壊す決まりが止めた");
            level.setBlock(ground, Blocks.AIR.defaultBlockState(), 3);
            T.check(forts.scars(f.id()).contains(ground.asLong()), "壊れた地面を覚えない");
            T.check(!Sieges.mayPlace(a, yard), "攻城戦の間に置けた");
            T.check(level.getBlockState(gate.get(0)).is(Blocks.IRON_BARS), "攻城戦で門が閉じない");
            T.check(!s.guards().isEmpty(), "持ち主の居ない砦に衛兵が出ない");
            // 衛兵を強く(2026-12-09): 数は攻める人に合わせて増え、レベルは攻める側の一番高い人 + GUARD_LEVEL_UP まで上がる
            T.check(Sieges.guardCount(1) == Sieges.GUARDS && Sieges.guardCount(3) == Sieges.GUARDS + 2 * Sieges.GUARDS_PER && Sieges.guardCount(99) == Sieges.GUARDS_MAX, "衛兵の数");
            T.check(Sieges.guardLevel(5, 20) == 20 + Sieges.GUARD_LEVEL_UP && Sieges.guardLevel(40, 1) == 40, "衛兵のレベル");
            T.check(s.guardCount() == Sieges.GUARDS && s.guards().size() <= s.guardCount() && s.reinforceLeft() == Sieges.REINFORCE_MAX, "置いた衛兵の数: " + s.guards().size() + " / " + s.guardCount());
            int topLv = com.mmmo.playerclass.Progression.get(a).level();
            for (UUID gid : s.guards())
                T.check(level.getEntity(gid) instanceof MmmoMob gm && gm.mobLevel() >= topLv + Sieges.GUARD_LEVEL_UP, "衛兵のレベルが攻める人より低い");
            Set<UUID> guards = s.guards();
            // ---- 傭兵(2026-12-09): 倒した事のある敵(雑魚と精鋭)を雇い、攻城戦の間に札で置く
            T.check(!SiegeUnits.hireable("star_ram") && SiegeUnits.hireable("goblin") && SiegeUnits.hireable("goblin_warlord") && !SiegeUnits.hireable("no_such_mob"), "雇える種類(ボスは雇えない)");
            com.mmmo.economy.Money.set(a, 1_000_000L);
            a.getInventory().clearContent();
            a.setData(com.mmmo.core.registry.ModAttachments.HUNTED, List.of());
            T.check(SiegeUnits.hire(a, "goblin") == SiegeUnits.Result.NOT_HUNTED && SiegeUnits.hire(out, "goblin") == SiegeUnits.Result.NO_CLAN, "倒していない敵・クランの無い人が雇えた");
            T.check(SiegeUnits.record(a, "goblin") && !SiegeUnits.record(a, "goblin") && SiegeUnits.offers(a).size() == 1
                    && SiegeUnits.offers(a).get(0).equals(new SiegeUnits.Offer("goblin", MobDefs.of("goblin").level(), SiegeUnits.price("goblin"))), "倒した記録と雇える一覧");
            long had = com.mmmo.economy.Money.get(a);
            T.check(SiegeUnits.hire(a, "goblin") == SiegeUnits.Result.OK && com.mmmo.economy.Money.get(a) == had - SiegeUnits.price("goblin")
                    && a.getInventory().countItem(ModItems.UNIT_SEAL.get()) == 1 && "goblin".equals(com.mmmo.world.UnitSealItem.mobOf(a.getInventory().getItem(0))), "雇えない");
            T.check(SiegeUnits.price("goblin_warlord") > SiegeUnits.price("goblin"), "精鋭の値段が雑魚より高くない");
            // 置ける所: 攻める側は城壁から 30 より外(攻城戦の範囲の中)。関わらない人は置けない
            int[] nw = FortLayout.world(f, 0, -(FortLayout.HALF + 10)), sw = FortLayout.world(f, 0, -(Sieges.DEPLOY_R + 8));
            BlockPos nearGate = new BlockPos(nw[0], f.y() + 1, nw[1]), spot = new BlockPos(sw[0], f.y() + 1, sw[1]);
            pin(level, pinned, spot, spot.east(10), spot.west(10), spot.north(10), spot.south(10));   // 置いた実体が見えるようになるまで(区画の段の切り替えは後から届く)
            T.check(SiegeUnits.check(a, "goblin", nearGate) == SiegeUnits.Result.TOO_NEAR && SiegeUnits.check(a, "goblin", spot) == SiegeUnits.Result.OK
                    && SiegeUnits.check(out, "goblin", spot) == SiegeUnits.Result.NO_SIEGE && SiegeUnits.check(a, "star_ram", spot) == SiegeUnits.Result.UNKNOWN, "傭兵を置ける所");
            T.check(SiegeUnits.around(f, spot.getCenter()).isEmpty() && SiegeUnits.around(f, new net.minecraft.world.phys.Vec3(f.x() + 0.5, f.y(), f.z() + 0.5)).size() == 2, "門の前へ回る道");
            SiegeUnits.Result placed = SiegeUnits.place(a, "goblin", spot);
            T.check(placed == SiegeUnits.Result.OK && s.units().size() == 1 && SiegeUnits.count(s, SiegeUnits.Side.ATTACK) == 1
                    && SiegeUnits.count(s, SiegeUnits.Side.DEFEND) == 0, "傭兵を置けない: " + placed + " / " + s.units().size() + " / " + SiegeUnits.count(s, SiegeUnits.Side.ATTACK));
            UUID unitId = s.units().iterator().next();
            T.check(level.getEntity(unitId) instanceof MmmoMob && level.getEntity(guards.iterator().next()) instanceof MmmoMob, "ユニットか衛兵が居ない");
            MmmoMob unit = (MmmoMob) level.getEntity(unitId), guard = (MmmoMob) level.getEntity(guards.iterator().next());
            T.check(unit.getTags().contains(SiegeUnits.TAG) && unit.summoned() && unit.mobLevel() == MobDefs.of("goblin").level() && SiegeUnits.isUnit(unit) && !SiegeUnits.isUnit(guard), "ユニットの印とレベル");
            T.check(SiegeUnits.sideOf(s, unit) == SiegeUnits.Side.ATTACK && SiegeUnits.sideOf(s, guard) == SiegeUnits.Side.DEFEND && SiegeUnits.sideOf(s, a) == SiegeUnits.Side.ATTACK
                    && SiegeUnits.sideOf(s, out) == null, "攻城戦の側");
            T.check(Moves.foe(unit, guard) && Moves.foe(guard, unit) && !Moves.foe(unit, a) && !Moves.foe(unit, out), "ユニットの技が当たる相手");
            // 傷: 味方の人からは受けない。衛兵へは通る
            float uh = unit.getHealth(), gh = guard.getHealth();
            unit.hurt(a.damageSources().playerAttack(a), 5F);
            T.check(unit.getHealth() == uh, "味方がユニットを傷つけた");
            guard.hurt(level.damageSources().mobAttack(unit), 4F);
            T.check(guard.getHealth() < gh, "ユニットの傷が衛兵に通らない");
            T.near(SiegeUnits.mobScale(30), com.mmmo.core.balance.Baseline.mobHp(com.mmmo.core.balance.MobRole.MINION, 30) / com.mmmo.core.balance.Baseline.playerHp(30), 1e-9, "ユニットどうしの傷の倍率");
            // 門: 門のそばに居るユニットが叩き、GATE_BATTER(体 × 秒)で破れる
            int[] go = FortLayout.world(f, 0, -(FortLayout.HALF + 2));
            unit.teleportTo(go[0] + 0.5, f.y() + 1, go[1] + 0.5);
            int knocks = SiegeUnits.GATE_BATTER * 20 / SiegeUnits.TICK;
            for (int k = 0; k < knocks - 1; k++) SiegeUnits.step(s);
            T.check(!s.gateBroken() && level.getBlockState(gate.get(0)).is(Blocks.IRON_BARS), "門が早く破れた");
            SiegeUnits.step(s);
            T.check(s.gateBroken() && level.getBlockState(gate.get(0)).isAir(), "ユニットが門を破らない");
            // ---- 傭兵の役割(2026-12-09。world/SiegeRoles): 割り振り
            T.check(com.mmmo.world.SiegeRoles.LOADER.filesFound() >= 1, "役割の割り振りのファイルを読んでいない");
            T.check(SiegeRoles.of("horned_boar") == SiegeRoles.Role.RAM && SiegeRoles.of("thorn_spider") == SiegeRoles.Role.LADDER && SiegeRoles.of("goblin") == SiegeRoles.Role.MANTLET
                    && SiegeRoles.of("scarecrow") == SiegeRoles.Role.MANGONEL && SiegeRoles.of("ice_ape") == SiegeRoles.Role.TREBUCHET && SiegeRoles.of("wisp") == SiegeRoles.Role.CANNON
                    && SiegeRoles.of("sand_swimmer") == SiegeRoles.Role.SAPPER && SiegeRoles.of("orchestra_horn") == SiegeRoles.Role.HORN && SiegeRoles.of("plains_wolf") == SiegeRoles.Role.INFANTRY, "役割の割り振り");
            java.util.Set<String> roled = new java.util.HashSet<>();
            for (var en : SiegeRoles.LOADER.get(SiegeRoles.FILE).entrySet()) {
                T.check(SiegeRoles.Role.of(en.getKey()).id().equals(en.getKey()), "無い役割: " + en.getKey());
                for (String mob : en.getValue()) T.check(SiegeUnits.hireable(mob) && roled.add(mob), "雇えない敵か、2 つの役割に居る敵: " + mob);
            }
            T.check(SiegeUnits.unit(unit).role() == SiegeRoles.Role.MANTLET, "ユニットが役割を持たない");
            // 砦の外を回る道: 門の前からはまっすぐ、横からは角 1 つ、裏からは角 2 つ
            net.minecraft.world.phys.Vec3 gateOut = com.mmmo.world.FortDefense.path(f).get(0);
            int[] eastL = {FortLayout.HALF + 40, 0}, westL = {-(FortLayout.HALF + 40), 5}, backL = {0, FortLayout.HALF + 40};
            int[] eastW = FortLayout.world(f, eastL[0], eastL[1]), westW = FortLayout.world(f, westL[0], westL[1]), backW = FortLayout.world(f, backL[0], backL[1]);
            net.minecraft.world.phys.Vec3 east = new net.minecraft.world.phys.Vec3(eastW[0] + 0.5, f.y() + 1, eastW[1] + 0.5), west = new net.minecraft.world.phys.Vec3(westW[0] + 0.5, f.y() + 1, westW[1] + 0.5),
                    back = new net.minecraft.world.phys.Vec3(backW[0] + 0.5, f.y() + 1, backW[1] + 0.5);
            T.check(SiegeUnits.detour(f, spot.getCenter(), gateOut).isEmpty() && SiegeUnits.detour(f, east, gateOut).size() == 1 && SiegeUnits.detour(f, back, gateOut).size() == 2, "砦の外を回る道しるべ");
            T.check(SiegeUnits.gateFront(f, spot.getCenter()) && !SiegeUnits.gateFront(f, east) && SiegeUnits.face(f, east).equals(new SiegeUnits.Face(1, 0, 0))
                    && SiegeUnits.face(f, west).equals(new SiegeUnits.Face(-1, 0, 5)) && SiegeUnits.face(f, spot.getCenter()).equals(new SiegeUnits.Face(0, -1, SiegeUnits.GATE_CLEAR)), "城壁の面");
            UUID nobody = UUID.randomUUID();   // 札が a に戻らないように、持ち主の居ないユニットで試す
            for (int side = -1; side <= 1; side += 2) {   // 東西の城壁の外を読み込む
                for (int ring = FortLayout.HALF - 8; ring <= FortLayout.HALF + 40; ring += 8) {
                    int[] cw = FortLayout.world(f, side * ring, side > 0 ? 0 : 5);
                    pin(level, pinned, new BlockPos(cw[0], f.y() + 1, cw[1]));
                }
            }
            int[] gw = FortLayout.world(f, 0, -(FortLayout.HALF + 2));
            pin(level, pinned, new BlockPos(backW[0], f.y() + 1, backW[1]), new BlockPos(gw[0], f.y() + 1, gw[1]));
            // 破城槌: 砦の横に置くと一番近い城壁の前へ行き、WALL_BATTER(体 × 秒)叩いて穴を開ける
            MmmoMob ram = SiegeUnits.spawn(s, SiegeUnits.Side.ATTACK, nobody, "試験", "horned_boar", east, 0F);
            T.check(ram != null && SiegeUnits.unit(ram).role() == SiegeRoles.Role.RAM, "槌を出せない");
            com.mmmo.world.SiegeUnitGoal rg = SiegeUnits.unit(ram).goal();
            SiegeUnits.Face ef = SiegeUnits.face(f, east);
            T.check(!rg.path().isEmpty() && rg.path().get(rg.path().size() - 1).equals(SiegeUnits.outside(f, ef)) && !rg.arrived(), "槌の道が城壁の前で終わらない");
            for (net.minecraft.world.phys.Vec3 wp : rg.path()) {
                ram.teleportTo(wp.x, wp.y, wp.z);
                rg.tick();
            }
            T.check(rg.arrived() && s.openings().isEmpty(), "槌が城壁の前に着かない");
            int[] ec = FortLayout.world(f, FortLayout.HALF, 0);
            BlockPos breachAt = new BlockPos(ec[0], f.y() + 1, ec[1]);
            T.check(!level.getBlockState(breachAt).isAir() && !SiegeUnits.passable(level, f, ef), "叩く前から城壁が開いている");
            int wallKnocks = SiegeUnits.WALL_BATTER * 20 / SiegeUnits.TICK;
            for (int k = 0; k < wallKnocks - 1; k++) SiegeUnits.step(s);
            T.check(s.openings().isEmpty() && !level.getBlockState(breachAt).isAir(), "城壁が早く破れた");
            SiegeUnits.step(s);
            T.check(s.openings().size() == 1 && s.openings().get(0).way() == SiegeUnits.Way.BREACH && level.getBlockState(breachAt).isAir() && SiegeUnits.passable(level, f, ef), "槌が城壁に穴を開けない");
            SiegeUnits.step(s);   // 入口が出来た: 槌は穴から入る道へ引き直す
            T.check(rg.path().contains(s.openings().get(0).in()) && !rg.arrived(), "槌が穴から入らない");
            // 移動盾: そばの味方が受ける飛び道具(遠くから)の傷が減る
            guard.teleportTo(east.x, east.y, east.z);
            ram.teleportTo(unit.getX() + 1, unit.getY(), unit.getZ());
            T.check(SiegeUnits.aura(s, SiegeUnits.Side.ATTACK, SiegeRoles.Role.MANTLET, ram.position(), SiegeUnits.MANTLET_R) && !SiegeUnits.aura(s, SiegeUnits.Side.DEFEND, SiegeRoles.Role.MANTLET, ram.position(), SiegeUnits.MANTLET_R)
                    && !SiegeUnits.aura(s, SiegeUnits.Side.ATTACK, SiegeRoles.Role.HORN, ram.position(), SiegeUnits.HORN_R), "盾・軍楽のそばの判定");
            T.check(SiegeUnits.ranged(level.damageSources().mobAttack(guard), guard, ram) && !SiegeUnits.ranged(level.damageSources().mobAttack(unit), unit, ram), "飛び道具の見分け");
            float rh = ram.getHealth();
            ram.invulnerableTime = 0;
            ram.hurt(level.damageSources().mobAttack(guard), 6F);
            float covered = rh - ram.getHealth();
            ram.setHealth(rh);
            ram.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
            ram.invulnerableTime = 0;
            ram.hurt(level.damageSources().mobAttack(guard), 6F);
            float open = rh - ram.getHealth();
            T.check(covered > 0 && open > 0, "衛兵の傷が槌に通らない: " + covered + " / " + open);
            T.near(covered, open * SiegeUnits.MANTLET_CUT, open * 0.02 + 1e-3, "盾のそばで飛び道具の傷が減らない");
            // 攻城梯子: 一番近い城壁を登る道。城壁の前に着くと梯子を掛け、入口になる。坑道は掘って越える道
            MmmoMob climber = SiegeUnits.spawn(s, SiegeUnits.Side.ATTACK, nobody, "試験", "thorn_spider", west, 0F);
            T.check(climber != null && SiegeUnits.unit(climber).role() == SiegeRoles.Role.LADDER, "梯子を出せない");
            com.mmmo.world.SiegeUnitGoal lg = SiegeUnits.unit(climber).goal();
            SiegeUnits.Face wf = SiegeUnits.face(f, west);
            T.check(lg.cross() == com.mmmo.world.SiegeUnitGoal.Cross.CLIMB && !lg.crossing() && lg.path().contains(SiegeUnits.outside(f, wf)), "梯子の道");
            net.minecraft.world.phys.Vec3 wout = SiegeUnits.outside(f, wf);
            for (net.minecraft.world.phys.Vec3 wp : List.copyOf(lg.path())) {
                if (lg.crossing()) break;
                climber.teleportTo(wp.x, wp.y, wp.z);
                lg.tick();
            }
            T.check(lg.crossing() && climber.position().distanceTo(wout) < 0.1, "梯子が城壁の前に着かない");
            SiegeUnits.step(s);
            int[] lc = FortLayout.world(f, -(FortLayout.HALF + 1), 5);
            boolean ladderUp = false;
            for (int y = f.y() + 1; y <= f.y() + FortLayout.WALL_H; y++) ladderUp |= level.getBlockState(new BlockPos(lc[0], y, lc[1])).is(Blocks.LADDER);
            T.check(ladderUp && s.openings().size() == 2 && s.openings().get(1).way() == SiegeUnits.Way.LADDER && !forts.scars(f.id()).isEmpty(), "梯子が掛からない");
            MmmoMob digger = SiegeUnits.spawn(s, SiegeUnits.Side.ATTACK, nobody, "試験", "sand_swimmer", back, 0F);
            T.check(digger != null && SiegeUnits.unit(digger).goal().cross() == com.mmmo.world.SiegeUnitGoal.Cross.TUNNEL, "坑道の道");
            if (digger != null) digger.discard();
            // 投石機: 置いた場所から届かなければ届く所まで寄る。届く範囲の相手を撃ち、弾が当たると傷。攻める側の弾は城壁を壊す
            MmmoMob thrower = SiegeUnits.spawn(s, SiegeUnits.Side.ATTACK, nobody, "試験", "scarecrow", spot.getCenter(), 0F);
            T.check(thrower != null && SiegeUnits.unit(thrower).role() == SiegeRoles.Role.MANGONEL, "投石機を出せない");
            SiegeUnits.Unit tu = SiegeUnits.unit(thrower);
            net.minecraft.world.phys.Vec3 fireAt = tu.goal().post();
            T.check(fireAt != null && fireAt.distanceTo(SiegeUnits.gatePoint(f)) <= SiegeRoles.MANGONEL_SHOT.range() && fireAt.distanceTo(spot.getCenter()) > 4, "撃つ場所まで寄らない: " + fireAt);
            thrower.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
            tu.goal().post(thrower.position());
            guard.teleportTo(spot.getX() + 10.5, spot.getY(), spot.getZ() + 0.5);
            guard.invulnerableTime = 0;
            float gh2 = guard.getHealth();
            T.check(s.shots() == 0, "撃つ前から弾がある");
            SiegeUnits.step(s);
            T.check(s.charging() == 1 && s.shots() == 0, "届く相手へ溜めを始めない: " + s.charging() + " / " + s.shots());   // 溜め(技の動きの当たりの時刻で放つ。2026-12-09)
            for (int k = 0; k < SiegeUnits.WINDUP_MAX && s.shots() == 0; k++) SiegeUnits.fly(s);
            T.check(s.charging() == 0 && s.shots() == 1, "溜めの後に放たない: " + s.charging() + " / " + s.shots());
            for (int k = 0; k < SiegeUnits.SHOT_LIFE && s.shots() > 0; k++) SiegeUnits.fly(s);
            T.check(s.shots() == 0 && guard.getHealth() < gh2, "弾が相手に当たらない: " + guard.getHealth() + " / " + gh2);
            SiegeUnits.step(s);
            T.check(s.shots() == 0 && s.charging() == 0, "撃ってすぐ次を撃った");
            SiegeUnits.Face nf = new SiegeUnits.Face(0, -1, SiegeUnits.GATE_CLEAR + 4);
            int[] nc = FortLayout.world(f, nf.lat(), -(FortLayout.HALF + 6));
            pin(level, pinned, new BlockPos(nc[0], f.y() + 1, nc[1]), BlockPos.containing(SiegeUnits.wallPoint(f, nf)));
            thrower.teleportTo(nc[0] + 0.5, f.y() + 1, nc[1] + 0.5);
            net.minecraft.world.phys.Vec3 wp = SiegeUnits.wallPoint(f, nf);
            T.check(!level.getBlockState(BlockPos.containing(wp)).isAir(), "撃つ前から城壁が無い");
            SiegeUnits.fire(s, thrower, tu, SiegeRoles.MANGONEL_SHOT, wp);
            for (int k = 0; k < SiegeUnits.SHOT_LIFE && s.shots() > 0; k++) SiegeUnits.fly(s);
            T.check(s.shots() == 0 && level.getBlockState(BlockPos.containing(wp)).isAir(), "攻める側の弾が城壁を壊さない");
            // 援軍(2026-12-09): 衛兵が半分より減ると元の数まで出る(間を空けて REINFORCE_MAX 回まで)
            int before = s.guardCount();
            for (UUID gid : List.copyOf(s.guards()).subList(0, Math.max(0, s.guards().size() - before / 2 + 1))) {
                var ge = level.getEntity(gid);
                if (ge != null) ge.discard();
            }
            long now = level.getGameTime();
            T.check(Sieges.reinforce(s, f, clans.of(a.getUUID()), now) && s.reinforceLeft() == Sieges.REINFORCE_MAX - 1 && s.guards().size() >= before - 1, "援軍が来ない: " + s.guards().size() + " / " + before);
            T.check(!Sieges.reinforce(s, f, clans.of(a.getUUID()), now + 1), "援軍が続けて来た");
            // 傭兵は城壁の内で詰まると、前の砦のブロックを壊して進む(2026-12-09。本丸の壁を壊して入れる)。城壁の外・守る側は壊さない
            int[] kd = FortLayout.world(f, 3, FortLayout.KEEP_Z0 - 1), kin = FortLayout.world(f, 3, FortLayout.KEEP_Z0 + 3), kw = FortLayout.world(f, 3, FortLayout.KEEP_Z0);
            BlockPos keepWall = new BlockPos(kw[0], f.y() + 2, kw[1]);
            MmmoMob digger2 = SiegeUnits.spawn(s, SiegeUnits.Side.ATTACK, nobody, "試験", "plains_wolf", new net.minecraft.world.phys.Vec3(kd[0] + 0.5, f.y() + 1, kd[1] + 0.5), 0F);
            T.check(digger2 != null && !level.getBlockState(keepWall).isAir(), "本丸の壁が無い");
            T.check(SiegeUnits.dig(digger2, new net.minecraft.world.phys.Vec3(kin[0] + 0.5, f.y() + 1, kin[1] + 0.5)) > 0 && level.getBlockState(keepWall).isAir(), "詰まった傭兵が本丸の壁を壊さない");
            T.check(SiegeUnits.dig(ram, wp) == 0 || !SiegeUnits.isUnit(ram), "城壁の外で壊した");
            // 攻める側が壁を壊した
            level.setBlock(wall, Blocks.AIR.defaultBlockState(), 3);
            Sieges.end(server, s, true);
            s = null;
            for (UUID g : guards) T.check(level.getEntity(g) == null, "終わっても衛兵が残る");
            T.check(level.getEntity(unitId) == null && !SiegeUnits.isUnit(unit), "終わってもユニットが残る");
            T.check(a.getInventory().countItem(ModItems.UNIT_SEAL.get()) == 2, "生き残った傭兵が札で戻らない");
            a.getInventory().clearContent();
            T.check(f.id().equals(forts.fortOf(atk)), "勝ったのに持ち主にならない");
            BlockState want = WorldShape.column(wall.getX(), wall.getZ())[wall.getY() - WorldShape.MIN_Y];
            T.check(level.getBlockState(wall) == want && !forts.broken(f.id()), "壊れた壁が直らない: " + level.getBlockState(wall));
            T.check(!level.getBlockState(breachAt).isAir() && !level.getBlockState(BlockPos.containing(wp)).isAir() && !ladderUpAfter(level, f), "傭兵が開けた穴・壊した城壁・掛けた梯子が直らない");
            T.check(!level.getBlockState(keepWall).isAir(), "傭兵が壊した本丸の壁が直らない");
            T.check(level.getBlockState(ground) == ocol[oy] && forts.scars(f.id()).isEmpty(), "壊れた周りの地面が直らない: " + level.getBlockState(ground));
            T.check(level.getBlockState(gate.get(0)).is(Blocks.IRON_BARS), "持ち主の砦の門が閉じていない");
            T.check(level.getBlockState(Forts.flagPos(f)).getBlock() == net.minecraft.world.level.block.BannerBlock.byColor(Sieges.dye(clans.of(a.getUUID()).emblemColor())), "旗が紋章の色でない");
            // 持ち主のクランは中庭も城壁・塔も飾れる
            BlockPos top = wall.above(FortLayout.WALL_H);
            // 壊すのは破壊モード(FortBuild)の間だけ(2026-11-24)
            T.check(!Sieges.mayBreak(level, a, wall), "破壊モードでないのに壊せる");
            com.mmmo.world.FortBuild.setClient(a.getUUID(), true);
            T.check(Sieges.mayPlace(a, yard) && Sieges.mayBreak(level, a, yard) && Sieges.mayBreak(level, a, wall) && Sieges.mayPlace(a, top) && !Sieges.mayPlace(out, yard) && !Sieges.mayBreak(level, out, wall), "持ち主の飾り");
            com.mmmo.world.FortBuild.setClient(a.getUUID(), false);
            level.setBlock(top, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
            level.setBlock(wall, Blocks.POLISHED_ANDESITE.defaultBlockState(), 3);
            // 次の攻城戦で壊されても、飾った形へ戻る
            T.check(clans.create(out.getUUID(), "siege_out", "試験の次の攻め", 0) == Clans.Result.OK, "次のクランを作れない");
            s = Sieges.start(server, level, f.id(), clans.of(out.getUUID()).id(), atk);
            Sieges.step(server, s, server.overworld().getGameTime());
            T.check(Sieges.mayBreak(level, out, top) && !Sieges.mayBreak(level, a, top), "次の攻城戦の壊せる人");
            level.setBlock(top, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(wall, Blocks.AIR.defaultBlockState(), 3);
            Sieges.end(server, s, false);
            s = null;
            T.check(level.getBlockState(top).is(Blocks.GOLD_BLOCK) && level.getBlockState(wall).is(Blocks.POLISHED_ANDESITE) && forts.snap(f.id()) == null, "飾った壁へ戻らない");
            T.check(f.id().equals(forts.fortOf(atk)), "守り抜いたのに持ち主が変わった");
            // 復活と転移
            T.check(yard.equals(Sieges.respawnHome(a)) && Sieges.home(a) == f, "砦で復活しない");
            T.check(Travel.travel(a, Forts.HOME_ID, false) == Travel.Result.NOT_HERE && Travel.travel(out, Forts.HOME_ID, false) == Travel.Result.UNKNOWN, "砦への転移の判定");
        } finally {
            if (s != null) Sieges.end(server, s, false);
            forts.release(f.id());
            forts.repaired(f.id());
            forts.forget(a.getUUID());
            forts.dropSnap(f.id());
            clans.disband(a.getUUID());
            clans.disband(out.getUUID());
            unpin(level, pinned);
            Parties.TEST_PLAYERS.remove(a.getUUID());
        }
        helper.succeed();
    }

    /** 対人: 攻城戦の攻める側と守る側のクランどうしで、どちらも砦のそばの時だけ。砦を見つける。 */
    @GameTest(template = "empty")
    public static void siegePvpAndDiscovery(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        WorldLayout.Fort f = WorldLayout.FORTS.get(1);
        Clans clans = Clans.get(server);
        Forts forts = Forts.get(server);
        ServerPlayer a = T.fakePlayer(helper, "siege_pa"), d = T.fakePlayer(helper, "siege_pd"), d2 = T.fakePlayer(helper, "siege_pd2");
        Sieges.Siege s = null;
        try {
            T.check(Sieges.findAt(a, f.x() + 10, f.z() - 5) && !Sieges.findAt(a, f.x(), f.z()) && forts.found(a.getUUID(), f.id()), "砦を見つけない");
            T.check(clans.create(a.getUUID(), "siege_pa", "試験の攻め", 0) == Clans.Result.OK && clans.create(d.getUUID(), "siege_pd", "試験の守り", 0) == Clans.Result.OK, "クランを作れない");
            Clans.Clan dc = clans.of(d.getUUID());
            T.check(clans.invite(d.getUUID(), d2.getUUID(), 0) == Clans.Result.OK && clans.accept(d2.getUUID(), "siege_pd2", dc.id(), 1) == Clans.Result.OK, "守りに入れない");
            forts.setOwner(f.id(), dc.id(), 0);
            for (ServerPlayer p : List.of(a, d, d2)) p.moveTo(f.x() + 0.5, f.y() + 1, f.z() + 3.5);
            T.check(!Sieges.allows(a, d), "攻城戦の前に対人ができた");
            s = Sieges.start(server, level, f.id(), clans.of(a.getUUID()).id(), dc.id());
            // 攻城戦の間は砦の区画を札で読み込む(見える距離が短くても砦を写せる。2026-12-09)
            BlockPos flagAt = Forts.flagPos(f), sideAt = new BlockPos(f.x() + 8, f.y() + 1, f.z() + 6);
            long until = System.nanoTime() + 25_000_000_000L;   // 区画を作る仕事の数で回る数が変わるので、時間で待つ
            while (System.nanoTime() < until && !(Sieges.footprintLoaded(level, f) && level.isPositionEntityTicking(flagAt) && level.isPositionEntityTicking(sideAt))) {
                if (!level.getChunkSource().pollTask()) java.util.concurrent.locks.LockSupport.parkNanos(2_000_000L);   // 札の反映と読み込み
            }
            T.check(Sieges.footprintLoaded(level, f) && level.isPositionEntityTicking(flagAt), "攻城戦の間に砦の区画が読み込まれない(実体が動かない)");
            T.check(Sieges.allows(a, d) && Sieges.allows(d, a), "攻める側と守る側で対人ができない");
            T.check(!Sieges.allows(d, d2), "同じクランで対人ができた");
            T.check(com.mmmo.arena.Arena.allows(a, d), "闘技場の判定に攻城戦が入っていない");
            // 傭兵(2026-12-09): 守る側と攻める側のユニットどうし・相手の側の人とは傷つけ合い、味方とは傷つけ合わない。守る側のユニットが旗のそばに居ると占拠が止まる
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) level.getChunk((f.x() >> 4) + dx, (f.z() >> 4) + dz);
            while (level.getChunkSource().pollTask()) { }   // 読み込んだ区画の実体が見えるようになるまで
            BlockPos flag = Forts.flagPos(f);
            MmmoMob du = SiegeUnits.spawn(s, SiegeUnits.Side.DEFEND, d.getUUID(), "試験の守り", "goblin", new net.minecraft.world.phys.Vec3(f.x() + 6.5, f.y() + 1, f.z() + 6.5), 0F);
            MmmoMob au = SiegeUnits.spawn(s, SiegeUnits.Side.ATTACK, a.getUUID(), "試験の攻め", "goblin", new net.minecraft.world.phys.Vec3(f.x() + 8.5, f.y() + 1, f.z() + 6.5), 0F);
            T.check(du != null && au != null && s.units().size() == 2, "ユニットを出せない");
            T.check(Moves.foe(du, au) && Moves.foe(au, du) && Moves.foe(du, a) && !Moves.foe(du, d) && Moves.foe(au, d) && !Moves.foe(au, a), "クランどうしの攻城戦でユニットの技が当たる相手");
            float dh = du.getHealth();
            du.hurt(d.damageSources().playerAttack(d), 3F);
            T.check(du.getHealth() == dh, "守る側の人が自分の側のユニットを傷つけた");
            du.hurt(level.damageSources().mobAttack(au), 3F);
            T.check(du.getHealth() < dh, "攻める側のユニットの傷が通らない");
            T.check(!SiegeUnits.contests(s, f), "旗から離れたユニットで占拠が止まった");
            du.teleportTo(flag.getX() + 0.5, flag.getY(), flag.getZ() + 1.5);
            T.check(SiegeUnits.contests(s, f), "旗のそばの守る側のユニットで占拠が止まらない: 生きている " + du.isAlive() + " 見える " + (level.getEntity(du.getUUID()) != null)
                    + " 旗に居る " + Sieges.onFlag(f, du) + " 位置 " + du.position() + " 旗 " + flag + " ユニット " + s.units().contains(du.getUUID()) + " 体力 " + du.getHealth());
            au.teleportTo(flag.getX() + 0.5, flag.getY(), flag.getZ() + 1.5);
            du.teleportTo(f.x() + 6.5, f.y() + 1, f.z() + 6.5);
            T.check(!SiegeUnits.contests(s, f), "攻める側のユニットで占拠が止まった");
            UUID duId = du.getUUID(), auId = au.getUUID();
            d.moveTo(f.x() + Sieges.AREA + 5, f.y() + 1, f.z());
            T.check(!Sieges.allows(a, d), "砦から離れても対人ができた");
            T.check(!Sieges.died(d) && s.lives(d.getUUID()) == Sieges.LIVES, "砦から離れて死んでも残機が減った");
            d.moveTo(f.x() + 0.5, f.y() + 1, f.z() + 3.5);
            // 残機は 1 人 2 回。無くなると対人・砦での復活・砦への転移なし、砦の中から門の外へ出される
            T.check(Sieges.died(d) && s.lives(d.getUUID()) == 1 && !s.out(d.getUUID()) && Sieges.allows(a, d) && Sieges.respawnHome(d) != null, "残機 1 で外れた");
            T.check(Sieges.died(d) && s.out(d.getUUID()) && !Sieges.allows(a, d) && !Sieges.allows(d, a) && Sieges.respawnHome(d) == null, "残機 0 でも加われる");
            T.check(Travel.travel(d, Forts.HOME_ID, false) == Travel.Result.BUSY, "残機 0 で砦へ転移できた");
            BlockPos inside = Forts.homePos(f);
            d.moveTo(inside.getX() + 0.5, inside.getY(), inside.getZ() + 0.5);
            T.check(Sieges.kickOut(f, d) && !Sieges.kickOut(f, d), "残機 0 の人が砦から出されない");
            T.check(Sieges.allows(a, d2), "他の守る側まで外れた");
            // 攻める側のサーバーに居る全員が残機を失うと守る側の勝ち
            Sieges.died(a);
            Sieges.died(a);
            T.check(s.out(a.getUUID()), "攻める側の残機が減らない");
            Sieges.step(server, s, server.overworld().getGameTime());
            T.check(Sieges.at(f.id()) == null, "攻める側の残機が尽きても終わらない");
            s = null;
            T.check(level.getEntity(duId) == null && level.getEntity(auId) == null && !SiegeUnits.isUnit(du), "攻城戦が終わってもユニットが残る");
            T.check(dc.id().equals(forts.owner(clans, f.id()).clan()), "守り抜いたのに持ち主が変わった");
            d.moveTo(f.x() + 0.5, f.y() + 1, f.z() + 3.5);
            T.check(!Sieges.allows(a, d), "攻城戦の後も対人ができた");
        } finally {
            if (s != null) Sieges.end(server, s, false);
            forts.release(f.id());
            forts.repaired(f.id());
            forts.forget(a.getUUID());
            clans.disband(a.getUUID());
            clans.leave(d2.getUUID());
            clans.disband(d.getUUID());
        }
        helper.succeed();
    }
}
