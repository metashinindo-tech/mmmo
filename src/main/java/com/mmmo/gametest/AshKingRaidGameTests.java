package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.SunkenAshKing;
import com.mmmo.mob.prop.KingHand;
import com.mmmo.world.RaidArenas;
import com.mmmo.world.Raids;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 灰に沈む王のレイド(依頼者の指示 2026-12-08): 場の外から手を伸ばす戦い・手を打つと王に傷・HP 半分で場の真ん中へ出てくる・灰の場。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class AshKingRaidGameTests {

    /**
     * 場の外の王: 場の真ん中から北へ ASH_KING_OUT に立ち、場の中の相手は全部の技の間合い。王の体には傷が入らない。
     * 叩きつけは場の向こうの相手まで届き、叩きつけた手が残る。手を打つと王に傷が入る。手下は場の中に出る。
     * HP 半分で場の真ん中へ出てくる(手は沈む)。
     */
    @GameTest(template = "empty", timeoutTicks = 800, batch = "ashking_raid1")
    public static void kingOutsideHandsAndEmerge(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        BlockPos cb = helper.absolutePos(new BlockPos(8, 2, 8));
        Vec3 center = Vec3.atBottomCenterOf(cb);
        int[][] chunks = new int[5][];
        for (int i = 0; i < 5; i++) {
            chunks[i] = new int[] {cb.getX() >> 4, (cb.getZ() - i * 10) >> 4};
            lv.setChunkForced(chunks[i][0], chunks[i][1], true);
        }
        ServerPlayer pl = T.fakePlayer(helper, "ashking_raid");
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 8.5F, 2F, 8.5F);
        k.standOutside(center);
        // 相手は場の向こうの縁の近く(王から 50 ブロックほど)
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 11.5F, 2F, 22.5F);
        var slam = MoveTimings.of(SunkenAshKing.ID, "slam", null);
        int landed = 2 + slam.windup() + slam.active() + 3;
        // 王の区画(場の外)が動き出してから数える(区画の読み込みを待つ)
        int[] t0 = {-1};
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            if (t0[0] < 0) {
                if (lv.isPositionEntityTicking(k.blockPosition())) t0[0] = tick[0];
                return;
            }
            int t = tick[0] - t0[0];
            if (t > 2 && k.getTarget() == null) k.forceTarget(golem);   // 偽のプレイヤーに打たれて狙いが外れた時(世界に居ない人は狙えない)
            if (t == 2) {
                T.check(k.outside() && Math.abs(center.z - k.getZ() - RaidArenas.ASH_KING_OUT) < 0.6, "王が場の外に立たない: " + k.position());
                T.check(k.moveRange(golem) <= 7.0 && k.hasLineOfSight(golem), "場の外から場の中の相手が間合いに入らない");
                T.check(k.edge().distanceTo(center) > SunkenAshKing.FIELD_R - 0.1 && k.edge().z < center.z, "場の縁が王の側でない");
                for (int i = 0; i < 4; i++) {
                    Vec3 m = k.minionSpot(i);
                    T.check(Math.hypot(m.x - center.x, m.z - center.z) <= SunkenAshKing.FIELD_R, "手下が場の外に出る: " + m);
                }
                float hp = k.getHealth();
                k.invulnerableTime = 0;
                k.hurt(lv.damageSources().playerAttack(pl), 50F);
                T.check(k.getHealth() == hp, "場の外の王の体に傷が入る");
                k.forceTarget(golem);
                T.check(k.moveGoal().force("slam"), "叩きつけが無い");
            } else if (t == 2 + landed) {
                var hands = k.hands();
                T.check(hands.size() == 1, "叩きつけた手が残らない: " + hands.size() + " 技 " + (k.moveGoal().current() == null ? "-" : k.moveGoal().current().id));
                KingHand h = hands.get(0);
                T.check(Math.hypot(h.getX() - golem.getX(), h.getZ() - golem.getZ()) < 1.5, "手が相手の所に出ない: " + h.position() + " / " + golem.position());
                T.check(h.stage() != 2 && h.isPickable(), "手が沈んでいる");
                float before = k.getHealth();
                k.invulnerableTime = 0;
                T.check(h.hurt(lv.damageSources().playerAttack(pl), 40F), "手を打てない");
                T.check(k.getHealth() < before, "手を打っても王に傷が入らない");
                T.check(h.getHealth() == h.getMaxHealth(), "手そのものが減る");
                // HP 半分: 場の真ん中が割れる(sink)→ EMERGE_AT の後に真ん中へ
                k.setHealth(k.getMaxHealth() * 0.45F);
            } else if (t == 6 + landed) {
                T.check(k.phase() == 2 && k.outside(), "HP 半分で第二形態にならない(か、すぐ出てきた)");
            } else if (t > 6 + landed && (!k.outside() || t > 6 + landed + SunkenAshKing.EMERGE_AT + 160)) {
                // 崩れ(手首を打った後)が解けてから真ん中が割れる溜め(sink)が始まり、EMERGE_AT の後に出てくる
                T.check(!k.outside() && Math.hypot(k.getX() - center.x, k.getZ() - center.z) < 0.6, "王が場の真ん中に出てこない: " + k.position()
                        + " 技 " + (k.moveGoal().current() == null ? "-" : k.moveGoal().current().id) + " 狙い " + k.getTarget() + " 動ける " + k.canAct()
                        + " 崩れ " + k.isBroken() + " ダウン " + k.isDown() + " 掴み " + k.grabbed() + " 形態 " + k.phase());
                for (KingHand h : k.hands()) T.check(h.stage() == 2, "真ん中に出ても手が沈まない");
                T.check(k.moveRange(golem) > 7.0, "真ん中に出ても間合いを見ない");
                golem.discard();
                k.discard();
                for (int[] c : chunks) lv.setChunkForced(c[0], c[1], false);
                helper.succeed();
            }
            if (golem.isAlive()) golem.setHealth(golem.getMaxHealth());
        });
    }

    /**
     * 前半の場のギミック(2026-12-08): 手が出ると灰の竜巻が増え、手を打ち崩すと消える。遮るものの陰は王の吐息が当たらない。
     * 綱引きの杭を全部壊すと鎖が外れ、王は場の縁に両の手を突く。影の手は追われていない人に打たれると浮き上がって打てる手になる。
     */
    @GameTest(template = "empty", timeoutTicks = 1200, batch = "ashking_raid3")
    public static void kingFieldGimmicks(GameTestHelper helper) {
        ServerLevel lv = helper.getLevel();
        BlockPos cb = helper.absolutePos(new BlockPos(7, 0, 4));   // 床の上(テストの場は空の型。下は平らな地面)
        Vec3 center = Vec3.atBottomCenterOf(cb);
        // 場の全部(真ん中から ±24)と北の王の所の区画を読み込んだままにする
        java.util.List<int[]> cl = new java.util.ArrayList<>();
        for (int x = (cb.getX() - 24) >> 4; x <= (cb.getX() + 24) >> 4; x++)
            for (int z = (cb.getZ() - 40) >> 4; z <= (cb.getZ() + 24) >> 4; z++) {
                cl.add(new int[] {x, z});
                lv.setChunkForced(x, z, true);
            }
        int[][] chunks = cl.toArray(new int[0][]);
        // 区画を今読み込む(2026-12-09: GameTest のサーバーは 1 秒に約 2400 tick 進むので、区画の生成を待つ間に技が出て、
        // 杭が読み込み中の区画に置かれ見えないまま「杭の数 0」で落ちていた。読み込みは別の糸で進むので、tick の数で待つと間に合わない時がある)
        for (int[] c : chunks) lv.getChunk(c[0], c[1]);
        ServerPlayer pl = T.fakePlayer(helper, "ashking_field");
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 7.5F, 0F, 4.5F);
        k.standOutside(center);
        // 遮るものの陰(北に盾)の相手と、むき出しの相手
        IronGolem hid = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 4.5F, 0F, 10.5F);
        IronGolem open = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 11.5F, 0F, 10.5F);
        var breath = MoveTimings.of(SunkenAshKing.ID, "breath", null);
        var tug = MoveTimings.of(SunkenAshKing.ID, "tug", null);
        var shadow = MoveTimings.of(SunkenAshKing.ID, "shadow", null);
        int[] t0 = {-1};
        int[] tick = {0};
        int[] sh = {-1};
        java.util.List<String> seen = new java.util.ArrayList<>();
        int tB = 4, tT = tB + breath.windup() + breath.active() + breath.recover() + 6, tS = tT + tug.windup() + 6, tE = tS + shadow.windup() + shadow.active() + 4;
        helper.onEachTick(() -> {
            tick[0]++;
            for (IronGolem g : new IronGolem[] {hid, open}) if (g.isAlive()) g.setHealth(g.getMaxHealth());
            if (t0[0] < 0) {
                // 場の全部の区画で物が動くようになってから始める(王の所だけでなく、杭・手・相手の所も)
                for (int[] c : chunks) if (!lv.isPositionEntityTicking(new BlockPos(c[0] * 16 + 8, cb.getY(), c[1] * 16 + 8))) return;
                t0[0] = tick[0];
                return;
            }
            int t = tick[0] - t0[0];
            if (t > 2 && k.getTarget() == null) k.forceTarget(open);   // 偽のプレイヤーに打たれて狙いが外れた時
            // 綱引きを出してからの技の移り変わり(落ちた時の文に出す)
            String now = k.moveGoal().current() == null ? "-" : k.moveGoal().current().id;
            if (t >= tT - 2 && (seen.isEmpty() || !seen.get(seen.size() - 1).startsWith(now + "@"))) seen.add(now + "@" + (t - tT));
            if (t == 2) {
                // 手が出ると竜巻が増え、手を打ち崩すと消える
                var h = k.hand(center, SunkenAshKing.HAND_STAY);
                T.check(h != null && k.tornadoes() == 1, "手が出ても竜巻が増えない: " + k.tornadoes());
                k.invulnerableTime = 0;
                h.hurt(lv.damageSources().playerAttack(pl), k.getMaxHealth() * KingHand.BREAK * 1.2F);
                T.check(h.sinking() && k.tornadoes() == 0, "手を打ち崩しても竜巻が消えない: " + k.tornadoes());
                // 遮るもの: 陰の相手の北に石の盾 2 つ(吐息は遮るものが 2 つ以上の時)
                T.check(k.testCover(hid.position().add(0, 0, -2.5), false) > 0 && k.testCover(hid.position().add(0, 0, -5.0), true) > 0 && k.covers() == 2,
                        "遮るものを置けない: " + k.covers());
                T.check(k.shielded(k.mouth(), hid.position().add(0, 0.5, 0)) && !k.shielded(k.mouth(), open.position().add(0, 0.5, 0)), "遮るものの陰の見分け: 陰 "
                        + k.shieldAt(k.mouth(), hid.position().add(0, 0.5, 0)) + " むき出し " + k.shieldAt(k.mouth(), open.position().add(0, 0.5, 0)) + " 口 " + k.mouth()
                        + " 陰の相手 " + hid.position());
            } else if (t == tB) {
                hid.setLastHurtByMob(null);
                open.setLastHurtByMob(null);
                k.forceTarget(open);
                k.moveGoal().interrupt();   // 自分で選んだ技の最中なら止める
                T.check(k.moveGoal().force("breath"), "王の吐息が無い");
            } else if (t == tB + breath.windup() + 5) {
                T.check(k.moveGoal().current() != null && k.moveGoal().current().id.equals("breath"), "吐息を吐いていない: "
                        + (k.moveGoal().current() == null ? "-" : k.moveGoal().current().id) + " 狙い " + k.getTarget());
            } else if (t == tT - 2) {
                T.check(k.breathLanded.contains(open.getUUID()), "むき出しの相手に吐息が当たらない: " + open.getLastHurtByMob() + " 当たった数 " + k.breathLanded.size() + " 位置 " + open.position() + " 縁 " + k.edge()
                        + " 遮る " + k.shieldAt(k.mouth(), open.getEyePosition()) + " / " + k.shieldAt(k.mouth(), open.position().add(0, 0.5, 0)) + " 生きている " + open.isAlive());
                T.check(!k.breathLanded.contains(hid.getUUID()), "陰の相手に吐息が当たった");
                k.forceTarget(open);
                k.moveGoal().interrupt();   // 自分で選んだ技の最中なら止める
                T.check(k.moveGoal().force("tug"), "綱引きが無い");
            } else if (t >= tS && sh[0] < 0) {
                var st = k.stakes();
                if (st.isEmpty() && t < tS + 80) return;   // 杭を打つまで待つ
                T.check(st.size() == SunkenAshKing.TUG_STAKES, "杭の数: " + st.size() + " 技 " + (k.moveGoal().current() == null ? "-" : k.moveGoal().current().id)
                        + " 経過 " + k.moveGoal().elapsed() + " t " + (t - tS) + " 動ける " + k.canAct() + " 狙い " + k.getTarget() + " 外 " + k.outside()
                        + " 打った杭 " + k.stakeIds() + " 技の移り " + seen);   // 2026-12-09: まれに落ちる(原因は未確認)ので、次に落ちた時に分かるよう様子を足した
                for (var p : st) {
                    p.invulnerableTime = 0;
                    p.hurt(lv.damageSources().playerAttack(pl), 1e6F);
                }
                T.check(k.stakes().isEmpty() && k.hands().size() >= 2, "杭を全部壊しても鎖が外れない(手が縁に突かない): 手 " + k.hands().size());
                k.forceTarget(open);
                k.moveGoal().interrupt();   // 自分で選んだ技の最中なら止める
                T.check(k.moveGoal().force("shadow"), "影の手が無い");
                sh[0] = t;
            } else if (sh[0] >= 0 && t == sh[0] + (tE - tS)) {
                KingHand s = k.shadowHand();
                T.check(s != null && s.chased() == open && s.stage() == 3, "影の手が相手を追わない");
                T.check(s.hurt(lv.damageSources().playerAttack(pl), 5F) && !s.shadow() && s.stage() != 3, "影を打っても浮き上がらない");
                hid.discard();
                open.discard();
                k.discard();
                for (int[] c : chunks) lv.setChunkForced(c[0], c[1], false);
                helper.succeed();
            }
        });
    }

    /** 灰の場: レイドの場所に入る(封印の解けた人だけ・終わりの演出の後に戻す)。場を建てると、場の床・北の壁の外の王の居る所(平らな灰)・見えない壁がある。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "ashking_raid2")
    public static void ashArenaAndSite(GameTestHelper helper) {
        Raids.Site s = Raids.ASH_THRONE;
        T.check(Raids.SITES.contains(s) && Raids.site(SunkenAshKing.ID) == s && s.arena.theme() == RaidArenas.Theme.ASH, "灰の場のレイドが無い");
        T.check(s.leaveTicks() > com.mmmo.ui.AshEndingTimeline.END, "終わりの演出の前に戻す");
        ServerPlayer p = T.fakePlayer(helper, "ashking_seal");
        T.check(!s.mayJoin(p) || com.mmmo.world.ThroneSeal.unsealed(p), "封印の解けていない人が加われる");
        T.check(RaidArenas.ASH_KING_OUT > s.radius() + 3 && RaidArenas.ASH_KING_OUT < s.radius() + RaidArenas.SCENERY, "王の居る所が壁の外の灰の中でない");
        ServerLevel a = Raids.arenaLevel(helper.getLevel().getServer());
        if (a == null) a = helper.getLevel();
        RaidArenas.ensure(a, s.arena);
        int y = RaidArenas.FLOOR_Y, cx = s.arena.x(), cz = s.arena.z(), kz = cz - RaidArenas.ASH_KING_OUT;
        T.check(solid(a, cx, y - 1, cz) && a.getBlockState(new BlockPos(cx, y, cz)).isAir(), "場の真ん中に立てない");
        T.check(solid(a, cx, y - 1, kz) && a.getBlockState(new BlockPos(cx, y, kz)).isAir() && a.getBlockState(new BlockPos(cx, y + 3, kz)).isAir(), "王の居る所が平らでない");
        T.check(a.getBlockState(new BlockPos(cx, y + 6, cz - s.arena.radius() - 1)).is(Blocks.BARRIER), "北の見えない壁が無い");
        helper.succeed();
    }

    /**
     * 初見の案内と外の大きさ(依頼者の指示 2026-12-08): 場の外の王は OUT_SCALE 倍で描き(同期の値)、口と冠もその高さ。
     * 案内は一人に同じ物を一度だけ。場の真ん中へ出ると大きさは元に戻る。
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "ashking_raid2")
    public static void kingGuideAndSize(GameTestHelper helper) {
        ServerPlayer pl = T.fakePlayer(helper, "ashking_guide");
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 8.5F, 2F, 8.5F);
        Vec3 center = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 2, 8)));
        double mouthIn = k.mouth().y - k.getY(), crownIn = k.crown().y - k.getY();
        T.check(k.renderScale() == 1F, "場の中の王の大きさが 1 でない");
        k.standOutside(center);
        T.check(k.renderScale() == SunkenAshKing.OUT_SCALE && k.size() == SunkenAshKing.OUT_SCALE, "場の外の王が大きくならない");
        T.check(Math.abs(k.mouth().y - k.getY() - mouthIn * SunkenAshKing.OUT_SCALE) < 0.01 && Math.abs(k.crown().y - k.getY() - crownIn * SunkenAshKing.OUT_SCALE) < 0.01, "口と冠の高さが大きさに合わない");
        T.check(k.getBoundingBoxForCulling().maxY - k.getY() >= k.getBbHeight() * SunkenAshKing.OUT_SCALE - 0.01, "描く範囲が大きい体を覆わない");
        T.check(!k.guided(pl, "start"), "案内を出す前に出したことになっている");
        k.guide(pl, "start");
        T.check(k.guided(pl, "start") && !k.guided(pl, "tug"), "案内が覚えられない");
        k.guide(pl, "start");   // 二度目は送らない(落ちないこと)
        k.emerge();
        T.check(!k.outside() && k.renderScale() == 1F && Math.abs(k.mouth().y - k.getY() - mouthIn) < 0.01, "場に出た王の大きさが戻らない");
        helper.succeed();
    }

    private static boolean solid(ServerLevel l, int x, int y, int z) {
        BlockPos p = new BlockPos(x, y, z);
        return !l.getBlockState(p).getCollisionShape(l, p).isEmpty();
    }

    /** 形態の変わり目に、続けて出す技(鎖 → 掴み、青い炎の薙ぎ → 叩きつけ)の最中でも、変わり目の大技が必ず出る(前は続きの技に上書きされて消えた)。 */
    private static void phaseMoveWins(GameTestHelper helper, String during, boolean blue, String expect) {
        SunkenAshKing k = helper.spawn(ModEntityTypes.SUNKEN_ASH_KING.get(), 6.5F, 0F, 3.5F);
        IronGolem foe = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 6.5F, 0F, 8.5F);
        int[] at = {-1};
        helper.runAfterDelay(2, () -> {
            k.forceTarget(foe);
            T.check(k.moveGoal().force(during), during + " が無い");
        });
        helper.onEachTick(() -> {
            foe.setHealth(foe.getMaxHealth());
            var cur = k.moveGoal().current();
            if (at[0] < 0) {
                if (cur == null || !cur.id.equals(during) || k.moveGoal().elapsed() < 4) return;
                at[0] = (int) helper.getTick();
                if (blue) k.enterBlue();
                else k.enterPhase2();
                return;
            }
            if (cur == null || cur.id.equals(during)) return;
            T.check(cur.id.equals(expect), during + " の最中に形態が変わると、" + expect + " でなく " + cur.id + " が出た");
            k.discard();
            foe.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "ashking_phase1")
    public static void kingSinksDuringChain(GameTestHelper helper) {
        phaseMoveWins(helper, "chain", false, "sink");
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "ashking_phase2")
    public static void kingDoomDuringSweep(GameTestHelper helper) {
        phaseMoveWins(helper, "sweep", true, "doom");
    }
}
