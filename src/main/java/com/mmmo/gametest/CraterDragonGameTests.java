package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.CraterDragon;
import com.mmmo.world.Continent;
import com.mmmo.world.CraterLair;
import com.mmmo.world.Raids;
import com.mmmo.world.WorldShape;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 火口の竜(灰都の火山の主)と、戦う場所(火口の足場・溶岩の堀・橋・石段)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CraterDragonGameTests {

    /** 火口: 真ん中に平らな岩の足場、周りに溶岩の堀、縁は溶岩より高い。南に橋と切り通し、縁の外は 1 歩 1 段までの石段が麓の地面へ繋がる。 */
    @GameTest(template = "empty", timeoutTicks = 1200, batch = "moth_swarm")
    public static void craterArenaIsBuilt(GameTestHelper helper) {
        int vx = WorldShape.VOLCANO_X, vz = WorldShape.VOLCANO_Z, ay = WorldShape.ARENA_Y;
        T.check(Continent.regionAt(vx, vz) == Continent.Region.ASHVEL, "火山が灰都の外");
        for (int dx = -WorldShape.ARENA_R + 2; dx <= WorldShape.ARENA_R - 2; dx += 3)
            for (int dz = -WorldShape.ARENA_R + 2; dz <= WorldShape.ARENA_R - 2; dz += 3)
                if (Math.hypot(dx, dz) < WorldShape.ARENA_R - 2 && !WorldShape.arenaRock(vx + dx, vz + dz)) {
                    T.check(WorldShape.height(vx + dx, vz + dz) == ay, "足場が平らでない: " + dx + ", " + dz + " = " + WorldShape.height(vx + dx, vz + dz));
                    T.check(!WorldShape.blockAt(vx + dx, ay, vz + dz).is(Blocks.MAGMA_BLOCK), "足場に溶岩石");
                }
        int rimMin = Integer.MAX_VALUE;
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48;
            int mx = vx + (int) Math.round(Math.cos(a) * 51), mz = vz + (int) Math.round(Math.sin(a) * 51);
            if (!WorldShape.onCraterPass(mx, mz)) T.check(WorldShape.blockAt(mx, WorldShape.LAVA_Y, mz).is(Blocks.LAVA), "堀に溶岩が無い: " + i);
            int rx = vx + (int) Math.round(Math.cos(a) * (WorldShape.CRATER_R + 1)), rz = vz + (int) Math.round(Math.sin(a) * (WorldShape.CRATER_R + 1));
            if (!WorldShape.onCraterPass(rx, rz)) rimMin = Math.min(rimMin, WorldShape.height(rx, rz));
        }
        T.check(rimMin >= WorldShape.LAVA_Y + 4, "火口の縁が溶岩より低い(あふれる): " + rimMin);
        // 橋と切り通し: 足場の縁から火口の縁まで、足場と同じ高さ
        for (int dz = WorldShape.ARENA_R; dz < WorldShape.CRATER_R; dz++)
            for (int dx = -WorldShape.PASS_HALF; dx <= WorldShape.PASS_HALF; dx++)
                T.check(WorldShape.height(vx + dx, vz + dz) == ay, "橋の高さ: " + dx + ", " + dz + " = " + WorldShape.height(vx + dx, vz + dz));
        // 石段: 外へ下りるだけ・1 歩で 1 段まで・段には階段のブロック・歩ける・麓の地面へ繋がる
        int[] p = WorldShape.craterPathY();
        int prev = ay;
        for (int i = 0; i < p.length; i++) {
            int z = vz + WorldShape.CRATER_R + i;
            T.check(p[i] <= prev && p[i] >= prev - 1, "石段の段差: " + i + " = " + p[i] + "(前 " + prev + ")");
            T.check(WorldShape.height(vx, z) == p[i], "石段の高さ: " + i);
            for (int dx = -WorldShape.PASS_HALF; dx <= WorldShape.PASS_HALF; dx++) T.check(WorldShape.open(vx + dx, p[i] + 1, z), "石段を歩けない: " + i + " / " + dx);
            if (i + 1 < p.length && p[i + 1] == p[i] - 1) T.check(WorldShape.blockAt(vx, p[i], z).is(Blocks.BLACKSTONE_STAIRS), "段に階段のブロックが無い: " + i);
            prev = p[i];
        }
        int foot = WorldShape.height(vx, vz + WorldShape.PATH_END);
        T.check(Math.abs(foot - p[p.length - 1]) <= 1, "石段の下が麓の地面と繋がらない: " + p[p.length - 1] + " と " + foot);
        // レイド: 業火から隠れる岩(足場の上・竜の居る所から離れている)と、橋のたもとの鐘
        for (int[] r : WorldShape.ARENA_ROCKS) {
            T.check(WorldShape.height(vx + r[0], vz + r[1]) == ay + WorldShape.ROCK_H, "岩の高さ: " + r[0] + ", " + r[1]);
            T.check(Math.hypot(r[0], r[1]) < WorldShape.ARENA_R - 4 && Math.hypot(r[0], r[1]) > 12, "岩の場所: " + r[0] + ", " + r[1]);
        }
        Raids.Site site = Raids.CRATER;
        BlockPos bell = site.bell();
        T.check(WorldShape.blockAt(bell.getX(), bell.getY(), bell.getZ()).is(Blocks.BELL), "鐘が無い");
        T.check(WorldShape.blockAt(bell.getX(), bell.getY() - 1, bell.getZ()).is(Blocks.POLISHED_BLACKSTONE), "鐘の台が無い");
        T.check(WorldShape.onCraterPass(bell.getX(), bell.getZ()) && WorldShape.height(bell.getX(), bell.getZ()) == ay, "鐘が橋の上に無い");
        T.check(!site.inArena(bell.getX(), bell.getZ()) && site.inArena(site.center().x, site.center().z + site.radius()), "場の内と外");
        BlockPos home = CraterLair.home();
        T.check(WorldShape.open(home.getX(), home.getY(), home.getZ()), "竜の居る所に立てない");
        T.check(CraterLair.canAppear(true, false, 100, Long.MIN_VALUE) && !CraterLair.canAppear(false, false, 100, Long.MIN_VALUE)
                && !CraterLair.canAppear(true, true, 100, Long.MIN_VALUE) && !CraterLair.canAppear(true, false, 100 + CraterLair.RESPAWN - 1, 100)
                && CraterLair.canAppear(true, false, 100 + CraterLair.RESPAWN, 100), "竜の出る条件");
        helper.succeed();
    }

    /** 技 13 種 + 咆哮が全部表にある・部位 15・技の範囲は体の大きさで広げない・飛び立つ体力・頭の弱点・座って待つ → 傷で目覚める。 */
    @GameTest(template = "empty", batch = "moth_swarm")
    public static void craterDragonRules(GameTestHelper helper) {
        ServerPlayer pl = T.fakePlayer(helper, "crater_dragon");
        DamageSource src = helper.getLevel().damageSources().playerAttack(pl);
        CraterDragon d = helper.spawnWithNoFreeWill(ModEntityTypes.CRATER_DRAGON.get(), 3.5F, 2F, 3.5F);
        T.check(d.moveGoal().moves().size() == 14, "技の数: " + d.moveGoal().moves().size());
        for (Move m : d.moveGoal().moves()) T.check(MoveTimings.of(CraterDragon.ID, m.anim(), null) != null, m.id + " の時刻が表に無い");
        T.check(d.bodyParts().size() == 15, "部位の数: " + d.bodyParts().size());
        T.near(d.sizeScale(), 1.0, 1e-6, "技の範囲の倍率");
        T.check(d.def().level() == 58 && d.def().role() == com.mmmo.core.balance.MobRole.BOSS, "レベルと役目");
        T.check(!CraterDragon.shouldTakeOff(0.8F, 0) && CraterDragon.shouldTakeOff(0.74F, 0) && !CraterDragon.shouldTakeOff(0.5F, 1)
                && CraterDragon.shouldTakeOff(0.29F, 1) && !CraterDragon.shouldTakeOff(0.1F, 2), "飛び立つ体力");
        // 弱点: 頭の部位 1.3 倍、ほかは 1 倍
        MmmoMob head = d;
        float hp = d.getHealth();
        d.invulnerableTime = 0;
        d.hurt(src, 4F);
        float body = hp - d.getHealth();
        hp = d.getHealth();
        d.invulnerableTime = 0;
        d.bodyParts().get(0).hurt(src, 4F);
        T.near(hp - d.getHealth(), body * CraterDragon.HEAD_MULT, 1e-3, "頭の弱点");
        // 座って待つ: 技を出さない・動かない。人の傷で目覚める
        d.setDormant(true);
        T.check(d.dormant() && !d.canAct() && "sit".equals(d.loopOverride()), "座って待つ姿にならない");
        d.invulnerableTime = 0;
        d.hurt(src, 1F);
        T.check(!d.dormant() && d.loopOverride() == null, "傷で目覚めない");
        d.discard();
        helper.succeed();
    }

    /** 飛び立つと体が上がり(技の範囲は地面に出す)、空では歩かない。着地で地面へ戻る。空に居る間は第二形態へ入らず、着地してから入る。 */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "moth_swarm")
    public static void craterDragonFliesAndLands(GameTestHelper helper) {
        CraterDragon d = helper.spawnWithNoFreeWill(ModEntityTypes.CRATER_DRAGON.get(), 3.5F, 2F, 3.5F);
        double y0 = d.getY();
        d.setHome(d.position().add(CraterLair.LEASH + 6, 0, 0), CraterLair.LEASH);      // 棲む所の縁の外に居る: 真ん中へ押し戻される(空に居る間は急降下だけが縛られる)
        T.check(d.fromHomeForTest() > CraterLair.LEASH, "棲む所からの距離");
        d.takeOffForTest();
        T.check(d.airborne() && "hover".equals(d.loopOverride()) && d.isNoGravity(), "飛び立たない");
        d.setHealth(d.getMaxHealth() * 0.4F);
        helper.runAfterDelay(30, () -> {
            T.check(d.getY() > y0 + CraterDragon.FLY_H - 1.0, "体が上がらない: " + (d.getY() - y0));
            T.near(d.groundPoint().y, y0, 1e-6, "技の範囲の高さ(地面)");
            T.check(d.phase() == 1, "空に居る間に第二形態へ入った");
            d.touchDownForTest();
            T.check(!d.airborne() && !d.isNoGravity() && Math.abs(d.getY() - y0) < 1e-6, "着地で地面へ戻らない");
            helper.runAfterDelay(3, () -> {
                T.check(d.phase() == 2, "着地の後に第二形態へ入らない");
                d.discard();
                helper.succeed();
            });
        });
    }

    /** レイドの決まり(純関数と竜): 体力の倍率・壊せる部位・始められる条件・貢献の段(回復も数える)・敵視・報酬を受け取れる間・制限時間 10 分。レイドの竜は体力が増え、尾を壊すと尾を振らない。 */
    @GameTest(template = "empty", batch = "moth_swarm")
    public static void craterRaidRules(GameTestHelper helper) {
        T.near(CraterDragon.raidHpMult(3), CraterDragon.RAID_HP, 1e-9, "体力の倍率(3 人)");
        T.near(CraterDragon.raidHpMult(6), CraterDragon.RAID_HP, 1e-9, "体力の倍率(6 人)");
        T.near(CraterDragon.raidHpMult(12), CraterDragon.RAID_HP * (1 + CraterDragon.RAID_HP_PER * 6), 1e-9, "体力の倍率(12 人)");
        T.near(CraterDragon.raidHpMult(20), CraterDragon.raidHpMult(12), 1e-9, "体力の倍率(上限)");
        T.check(CraterDragon.breakGroup("tail3") == 0 && CraterDragon.breakGroup("arm_l") == 1 && CraterDragon.breakGroup("head") == 2
                && CraterDragon.breakGroup("chest") == -1 && CraterDragon.breakGroup(null) == -1, "壊せる部位");
        T.check(Raids.MAX_PLAYERS == 12 && Raids.BASE_PLAYERS == 6 && Raids.TIME_LIMIT == 10 * 60 * 20, "人数と制限時間");
        T.check(Raids.startProblem(Raids.State.IDLE, 3, false) == null && Raids.startProblem(Raids.State.IDLE, 1, false) == null, "少人数で始められない");
        T.check("mmmo.raid.busy".equals(Raids.startProblem(Raids.State.FIGHT, 3, false)) && "mmmo.raid.nobody".equals(Raids.startProblem(Raids.State.IDLE, 0, false))
                && "mmmo.raid.fighting".equals(Raids.startProblem(Raids.State.IDLE, 3, true)), "始められない理由");
        // 貢献の段: 上から 3 分の 1 ずつ。盾役(受けた傷)・回復役・蘇生も数える。並びは {与えた傷, 受けた傷, 蘇生, 回復}
        int[] t = Raids.tiers(java.util.List.of(new double[] {900, 0, 0, 0}, new double[] {100, 800, 0, 0}, new double[] {300, 0, 0, 0},
                new double[] {60, 0, 0, 700}, new double[] {50, 0, 0, 0}, new double[] {10, 10, 0, 0}));
        T.check(t[0] == 0 && t[3] == 0 && t[1] == 1 && t[2] == 1 && t[4] == 2 && t[5] == 2, "貢献の段: " + java.util.Arrays.toString(t));
        T.check(Raids.tiers(java.util.List.of(new double[] {5, 0, 0, 0}))[0] == 0 && Raids.tiers(java.util.List.of(new double[4], new double[4], new double[4])).length == 3, "貢献の段(1 人・全員 0)");
        T.check(Raids.rewardReady(1000, 0) && !Raids.rewardReady(1000, 1000 + Raids.LOCKOUT_MS - 1) && Raids.rewardReady(1000 + Raids.LOCKOUT_MS, 1000 + Raids.LOCKOUT_MS)
                && Raids.LOCKOUT_MS == 7L * 86_400_000L, "報酬を受け取れる間");
        // 敵視: 一番高い人。今の相手の SWITCH 倍を超えるまでは移らない。候補に居なくなったら移る
        java.util.UUID u1 = new java.util.UUID(0, 1), u2 = new java.util.UUID(0, 2);
        java.util.Map<java.util.UUID, Double> th = new java.util.HashMap<>(java.util.Map.of(u1, 100.0, u2, 110.0));
        T.check(u2.equals(Raids.pickAggro(java.util.List.of(u1, u2), th, null)) && u1.equals(Raids.pickAggro(java.util.List.of(u1, u2), th, u1)), "敵視: 少しの差では移らない");
        th.put(u2, 100.0 * Raids.SWITCH + 1);
        T.check(u2.equals(Raids.pickAggro(java.util.List.of(u1, u2), th, u1)) && u1.equals(Raids.pickAggro(java.util.List.of(u1), th, u2))
                && Raids.pickAggro(java.util.List.of(), th, u1) == null && u1.equals(Raids.pickAggro(java.util.List.of(u1, u2), java.util.Map.of(), null)), "敵視: 移る条件");
        // 場所: 火口の竜と大角羊。報酬の固有効果は場所ごとに 1 種、段で強さが変わる
        // 場所: 地域ごとに 1 つ(灰都 火口の竜・リーフェ 大角羊・エルダ 大梟・カルム 巨像・グラシエ 飛竜・ノクト 鯨)
        T.check(Raids.site(CraterDragon.ID) == Raids.CRATER && Raids.site(com.mmmo.mob.kinds.StarRam.ID) == Raids.PASTURE && Raids.site("mask_owl") == Raids.HOLLOW_WOOD
                && Raids.site("vessel_colossus") == Raids.WISH_SHRINE && Raids.site("frost_wyvern") == Raids.ICE_FORTRESS && Raids.site("grudge_whale") == Raids.WHALE_BONES
                && Raids.site("sunken_ash_king") == Raids.ASH_THRONE && Raids.SITES.size() == 7, "レイドの場所");
        T.check(Raids.CRATER.level == 58 && Raids.PASTURE.level == 8 && Raids.HOLLOW_WOOD.level == 18 && Raids.WISH_SHRINE.level == 30 && Raids.ICE_FORTRESS.level == 40
                && Raids.WHALE_BONES.level == 49 && Raids.ASH_THRONE.level == 70, "場所のレベル");
        for (Raids.Site s : Raids.SITES) {
            // ボスの種類がある・鐘の所と待つ所に立てる・待つ所は鐘のそば
            T.check(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(com.mmmo.Mmmo.id(s.id)), s.id + " の種類が無い");
            BlockPos sb = s.bell();
            var ws = s.waitSpot();
            T.check(ws.distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(sb.below())) < 6, s.id + " の待つ所が鐘から遠い");
            if (s != Raids.CRATER) T.check(WorldShape.open(sb.getX(), sb.getY() - 1, sb.getZ()) && WorldShape.open((int) Math.floor(ws.x), (int) ws.y, (int) Math.floor(ws.z)),
                    s.id + " の鐘か待つ所が埋まっている: " + sb + " 台 " + WorldShape.open(sb.getX(), sb.getY() - 1, sb.getZ())
                            + " 待つ所 " + WorldShape.open((int) Math.floor(ws.x), (int) ws.y, (int) Math.floor(ws.z)) + " " + ws + " 高さ " + WorldShape.standY(sb.getX(), sb.getZ())
                            + " ブロック " + WorldShape.blockAt(sb.getX(), sb.getY() - 1, sb.getZ()) + " / " + WorldShape.blockAt((int) Math.floor(ws.x), (int) ws.y, (int) Math.floor(ws.z)));
            // 戦う場は専用の次元の場(場所ごとに別)。倒れた場所は場の中の床の上
            T.check(s.inArena(s.center().x, s.center().z) && s.type() != null, s.id + " の場");
            for (Raids.Site o : Raids.SITES) if (o != s) T.check(!s.inArena(o.center().x, o.center().z) && o.arena.slot() != s.arena.slot(), s.id + " の場が " + o.id + " と重なる");
            var fs = s.fallSpot(s.center().x + 500, s.center().z);
            T.check(Math.hypot(fs.x - s.center().x, fs.z - s.center().z) <= s.radius() - 2.9 && fs.y == com.mmmo.world.RaidArenas.FLOOR_Y, s.id + " の倒れた場所が外");
        }
        // 夜の主の鐘は狩場の中。祭壇は広場の中。ダンジョンの主は主の間で戦い、鐘は入口の外
        T.check(com.mmmo.world.MaskOwlNight.inZone(Raids.HOLLOW_WOOD.bell().getX(), Raids.HOLLOW_WOOD.bell().getZ()), "大梟の鐘が森の外");
        for (var e : java.util.Map.of(Raids.WISH_SHRINE, com.mmmo.world.Dungeons.WISH_SHRINE, Raids.ICE_FORTRESS, com.mmmo.world.Dungeons.ICE_FORTRESS).entrySet()) {
            BlockPos sb = e.getKey().bell();
            T.check(!e.getValue().inside(sb.getX(), sb.getY(), sb.getZ()), e.getKey().id + " の鐘がダンジョンの中");
        }
        // 鐘を置く所: 足元が固く、頭の上と四方が空いている
        for (Raids.Site s : new Raids.Site[] {Raids.PASTURE, Raids.HOLLOW_WOOD}) {
            BlockPos sb = s.bell();
            int[] spot = Raids.clearSpot(sb.getX(), sb.getZ());
            T.check(spot[0] == sb.getX() && spot[2] == sb.getZ() && spot[1] == sb.getY() - 1 && WorldShape.blockAt(sb.getX(), sb.getY() + 1, sb.getZ()).isAir(), s.id + " の鐘の所が空いていない");
            for (int[] dd : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) T.check(WorldShape.open(sb.getX() + dd[0], sb.getY() - 1, sb.getZ() + dd[1]), s.id + " の鐘の隣が塞がっている");
        }
        // 固有武器: 固有能力は無い。ボスごとに決まった強い付与効果の並び(マイナスなし)・専用の見た目・武器の種類ごとの固有名。成績はレア度に出る
        T.check(Raids.REWARD_RARITY[0] == com.mmmo.core.balance.GearRarity.EPIC && Raids.REWARD_RARITY[1].ordinal() > Raids.REWARD_RARITY[2].ordinal(), "段ごとのレア度(金はエピック)");
        var bd = com.mmmo.core.balance.Baseline.data();
        for (Raids.Site s : Raids.SITES) {
            T.check(com.mmmo.loot.RaidGear.known(s.id), s.id + " の付与効果の並びが無い");
            // 灰に沈む王の固有武器の見た目はまだ無い(Blockbench の形が要る。2026-12-08)
            if (s != Raids.ASH_THRONE) T.check(com.mmmo.loot.GearLooks.known(com.mmmo.loot.GearLooks.RAID_PREFIX + s.id), s.id + " の固有武器の見た目が無い");
            var all = com.mmmo.loot.RaidGear.LINEUP.get(s.id);
            T.check(new java.util.HashSet<>(all).size() == all.size(), s.id + " の並びに同じ行がある");
            int prev = 0;
            for (int tier = 2; tier >= 0; tier--) {
                var rr = Raids.REWARD_RARITY[tier];
                var melee = com.mmmo.loot.RaidGear.lineup(bd, s.id, rr);
                T.check(melee.size() == Math.min(all.size(), com.mmmo.loot.GearGen.lines(bd.growth().affix(), rr, 0)) && melee.equals(all.subList(0, melee.size())), s.id + " の並びの数: " + melee);
                T.check(melee.size() >= prev && melee.size() >= 3, s.id + " の並びが成績で増えない: " + melee.size());
                prev = melee.size();
                // どの段でも、スキルの傷 %(魔法を含むスキル全部)と通常攻撃の傷 % が入る
                T.check(melee.contains(com.mmmo.loot.AffixType.SPELL_PCT) && melee.contains(com.mmmo.loot.AffixType.MELEE_PCT), s.id + " の並びにスキルか通常攻撃の傷が無い: " + melee);
            }
        }
        net.minecraft.world.item.ItemStack w = com.mmmo.loot.RaidGear.create(bd, com.mmmo.core.registry.ModItems.SWORD.get(), CraterDragon.ID, 58, Raids.REWARD_RARITY[0], helper.getLevel().getRandom());
        var gd = w.get(com.mmmo.core.registry.ModDataComponents.GEAR);
        T.check(gd != null && gd.rarity() == Raids.REWARD_RARITY[0] && gd.level() == 58, "固有武器の記録");
        var want = com.mmmo.loot.RaidGear.lineup(bd, CraterDragon.ID, Raids.REWARD_RARITY[0]);
        T.check(gd.affixes().size() == want.size(), "固有武器の行の数: " + gd.affixes().size());
        for (int i = 0; i < want.size(); i++) T.check(gd.affixes().get(i).type() == want.get(i) && !gd.affixes().get(i).negative(), "固有武器の行 " + i + ": " + gd.affixes().get(i));
        T.check("raid_crater_dragon".equals(com.mmmo.loot.GearLooks.of(w)) && "raid_crater_dragon".equals(com.mmmo.loot.GearLooks.lookFor(w)), "固有武器の見た目が付かない");
        var rname = com.mmmo.loot.GearLooks.name(w);
        T.check(rname != null && rname.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                && tc.getKey().equals("gear.mmmo.raid_name.crater_dragon.sword"), "固有武器の名前: " + rname);
        T.check(com.mmmo.loot.RaidGear.create(bd, com.mmmo.core.registry.ModItems.SWORD.get(), "nobody", 58, Raids.REWARD_RARITY[0], helper.getLevel().getRandom()).isEmpty(), "知らないボスの固有武器ができた");
        // 大角羊を覚える決まり: 読み込みの外へ出ただけでは忘れない(忘れると 2 体目が出る)。消えた時は忘れる
        T.check(!com.mmmo.world.StarRamNight.forgetOnLeave(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK) && !com.mmmo.world.StarRamNight.forgetOnLeave(null)
                && com.mmmo.world.StarRamNight.forgetOnLeave(net.minecraft.world.entity.Entity.RemovalReason.KILLED)
                && com.mmmo.world.StarRamNight.forgetOnLeave(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED), "大角羊を忘れる条件");
        // 牧場の鐘: 立てる所に置く。大角羊もレイドのボスになる(体力が増える)
        BlockPos pb = Raids.PASTURE.bell();
        T.check(WorldShape.open(pb.getX(), pb.getY() - 1, pb.getZ()), "牧場の鐘の場所に置けない: " + pb);
        T.check(com.mmmo.world.StarRamNight.inZone(pb.getX(), pb.getZ()), "牧場の鐘が牧場の外");
        var ram = helper.spawnWithNoFreeWill(ModEntityTypes.STAR_RAM.get(), 3.5F, 2F, 3.5F);
        ram.setPartySize(3);
        float ramHp = ram.getMaxHealth();
        ram.startRaid(3);
        T.check(ram.raid() && ram.raidPlayers() == 3, "大角羊がレイドにならない");
        T.near(ram.getMaxHealth(), ramHp * CraterDragon.raidHpMult(3), ramHp * 1e-3, "大角羊のレイドの体力");
        ram.discard();
        // レイドの竜: 体力が増える・尾に決まった傷で壊れる(壊れると切れた尾の先に当たらない)
        ServerPlayer pl = T.fakePlayer(helper, "crater_raid");
        DamageSource src = helper.getLevel().damageSources().playerAttack(pl);
        CraterDragon d = helper.spawnWithNoFreeWill(ModEntityTypes.CRATER_DRAGON.get(), 3.5F, 2F, 3.5F);
        float base = d.getMaxHealth();
        d.setPartySize(6);
        float six = d.getMaxHealth();
        d.startRaid(12);
        T.check(d.raid() && d.raidPlayers() == 12, "レイドにならない");
        T.near(d.getMaxHealth(), six * CraterDragon.raidHpMult(12), six * 1e-3, "レイドの体力(12 人)");
        T.near(d.getHealth(), d.getMaxHealth(), 1e-3, "レイドの始まりは体力が満ちる");
        d.startRaid(3);
        T.check(d.getMaxHealth() > base && d.getMaxHealth() < six * CraterDragon.raidHpMult(6), "レイドの体力(3 人): " + d.getMaxHealth() + " / " + base);
        com.mmmo.mob.parts.MobPart tail = null, tip = null;
        for (var part : d.bodyParts()) {
            if ("tail".equals(part.partId())) tail = part;
            if ("tail5".equals(part.partId())) tip = part;
        }
        T.check(tail != null && tip != null, "尾の部位が無い");
        T.check(!d.broken(CraterDragon.BROKEN_TAIL), "初めから壊れている");
        for (int i = 0; i < 400 && !d.broken(CraterDragon.BROKEN_TAIL); i++) {
            d.invulnerableTime = 0;
            tail.hurt(src, d.getMaxHealth() * 0.01F);
        }
        T.check(d.broken(CraterDragon.BROKEN_TAIL) && !d.broken(CraterDragon.BROKEN_WING) && !d.broken(CraterDragon.BROKEN_HEAD), "尾が壊れない");
        T.check(d.getHealth() > d.getMaxHealth() * 0.5F, "尾を壊すまでの傷が多すぎる: " + d.getHealth() / d.getMaxHealth());
        float hp = d.getHealth();
        d.invulnerableTime = 0;
        tip.hurt(src, 5F);
        T.near(d.getHealth(), hp, 1e-6, "切れた尾の先に当たる");
        d.discard();
        Raids.reset();
        helper.succeed();
    }

    /**
     * レイドの進み(戦いの状態から): 倒れた人は死なずに待ち、倒れた場所を覚える。蘇生で体力半分、助けた人の貢献に数える。
     * 与えた傷・回復は参加者だけ数え、参加者でない人の傷はボスに入らない。ボスは敵視の高い人を狙い、挑発した人へ移る。
     */
    @GameTest(template = "empty", batch = "moth_swarm")
    public static void craterRaidDownAndRevive(GameTestHelper helper) {
        Raids.Site site = Raids.CRATER;
        ServerPlayer a = T.fakePlayer(helper, "crater_raid_a"), b = T.fakePlayer(helper, "crater_raid_b"), c = T.fakePlayer(helper, "crater_raid_c");
        for (ServerPlayer p : java.util.List.of(a, b, c)) com.mmmo.party.Parties.TEST_PLAYERS.put(p.getUUID(), p);
        double cx = site.center().x, cz = site.center().z;
        int fy = com.mmmo.world.RaidArenas.FLOOR_Y;
        a.setHealth(a.getMaxHealth());
        b.setHealth(b.getMaxHealth());
        CraterDragon d = helper.spawnWithNoFreeWill(ModEntityTypes.CRATER_DRAGON.get(), 3.5F, 2F, 3.5F);
        d.startRaid(2);
        Raids.forceFight(helper.getLevel(), site, java.util.List.of(a, b));
        T.check(Raids.state(site) == Raids.State.FIGHT && Raids.roster(site).size() == 2 && Raids.state(Raids.PASTURE) == Raids.State.IDLE, "戦いの状態にならない");
        // 戦闘不能: 組んでいない参加者どうしでも、その場で待てて蘇生できる(2026-11-27「死んだ瞬間戻される」)
        a.moveTo(cx + 10, fy, cz - 5, 0F, 0F);
        b.moveTo(cx + 12, fy, cz - 5, 0F, 0F);
        T.check(com.mmmo.party.Downed.absorbLethal(a, helper.getLevel().damageSources().generic(), 1000F) >= 0F && com.mmmo.party.Downed.is(a), "組んでいないレイドの仲間が居るのに戦闘不能にならない");
        T.check(com.mmmo.party.Downed.hasRescuer(a) && com.mmmo.party.Downed.target(b, 8) == a, "レイドの仲間が蘇生役にならない");
        T.check(com.mmmo.party.Downed.revive(a, b, 1F) && !com.mmmo.party.Downed.is(a), "レイドの仲間の蘇生で立たない");
        // 倒れる → 待つ → 蘇生
        a.moveTo(cx + 10, fy, cz - 5, 0F, 0F);
        a.setHealth(1F);
        var death = new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(a, helper.getLevel().damageSources().generic());
        Raids.onDeath(death);
        T.check(death.isCanceled() && Raids.isDowned(a.getUUID()), "倒れた扱いにならない");
        T.near(a.getHealth(), a.getMaxHealth(), 1e-3, "倒れた人の体力");
        T.check(Raids.downedAt(a.getUUID()).distanceTo(new net.minecraft.world.phys.Vec3(cx + 10, fy, cz - 5)) < 0.01, "倒れた場所を覚えていない");
        var hit = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(a, new net.neoforged.neoforge.common.damagesource.DamageContainer(helper.getLevel().damageSources().generic(), 5F));
        Raids.onIncoming(hit);
        T.check(hit.isCanceled(), "倒れて待つ人が傷を受ける");
        Raids.revive(helper.getLevel(), a, b);
        T.check(!Raids.isDowned(a.getUUID()), "蘇生で立たない");
        T.near(a.getHealth(), a.getMaxHealth() * Raids.REVIVE_HP, 1e-3, "蘇生の体力");
        T.near(Raids.scoreOf(b.getUUID())[Raids.REVIVES], 1, 1e-9, "蘇生の数");
        // 場の外で倒れた: 縁の内側へ寄せる。高さは床の上
        var spot = site.fallSpot(cx + site.radius() + 6, cz);
        T.near(Math.hypot(spot.x - cx, spot.z - cz), site.radius() - 3, 0.01, "場の外で倒れた時の場所");
        T.near(spot.y, fy, 1e-6, "場の外で倒れた時の高さ");
        // 与えた傷と敵視: 参加者だけ。参加者でない人の傷はボスに入らない
        var ds = helper.getLevel().damageSources();
        Raids.onDamage(new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(d, new net.neoforged.neoforge.common.damagesource.DamageContainer(ds.playerAttack(a), 40F)));
        Raids.onDamage(new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(d, new net.neoforged.neoforge.common.damagesource.DamageContainer(ds.playerAttack(c), 40F)));
        T.near(Raids.scoreOf(a.getUUID())[Raids.DEALT], 40, 1e-6, "与えた傷");
        T.near(Raids.threatOf(a.getUUID()), 40, 1e-6, "与えた傷の敵視");
        T.check(Raids.roster(site).size() == 2 && Raids.scoreOf(c.getUUID())[Raids.DEALT] == 0, "参加者でない人が数えられた");
        var outsider = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(d, new net.neoforged.neoforge.common.damagesource.DamageContainer(ds.playerAttack(c), 5F));
        var member = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(d, new net.neoforged.neoforge.common.damagesource.DamageContainer(ds.playerAttack(a), 5F));
        Raids.onIncoming(outsider);
        Raids.onIncoming(member);
        T.check(outsider.isCanceled() && !member.isCanceled(), "参加者でない人の傷がボスに入る");
        // 受けた傷
        Raids.onDamage(new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(b, new net.neoforged.neoforge.common.damagesource.DamageContainer(ds.mobAttack(d), 12F)));
        T.near(Raids.scoreOf(b.getUUID())[Raids.TAKEN], 12, 1e-6, "受けた傷");
        // 狙い: 敵視の高い a。b が回復(敵視は半分)しても移らず、大きく上回ると移る
        a.moveTo(d.getX() + 3, d.getY(), d.getZ(), 0F, 0F);
        b.moveTo(d.getX() - 3, d.getY(), d.getZ(), 0F, 0F);
        Raids.tickThreatForTest(helper.getLevel(), site, d);
        T.check(d.getTarget() == a, "敵視の高い人を狙わない: " + d.getTarget());
        Raids.onHeal(b, a, 30F);
        Raids.onHeal(b, b, 30F);
        Raids.onHeal(b, c, 30F);
        T.near(Raids.scoreOf(b.getUUID())[Raids.HEALED], 30, 1e-6, "回復の貢献(仲間の分だけ)");
        T.near(Raids.threatOf(b.getUUID()), 30 * Raids.HEAL_THREAT, 1e-6, "回復の敵視");
        Raids.tickThreatForTest(helper.getLevel(), site, d);
        T.check(d.getTarget() == a, "回復だけで狙いが移った");
        Raids.onDamage(new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(d, new net.neoforged.neoforge.common.damagesource.DamageContainer(ds.playerAttack(b), 200F)));
        Raids.tickThreatForTest(helper.getLevel(), site, d);
        T.check(d.getTarget() == b, "敵視が上回っても狙いが移らない");
        // 挑発: a が引きつけ、敵視も一番上の TAUNT_LEAD 倍まで上がる
        T.check(com.mmmo.mob.Taunt.apply(helper.getLevel(), a, 12, 200, 0F) >= 1, "挑発が掛からない");
        Raids.tickThreatForTest(helper.getLevel(), site, d);
        T.check(d.getTarget() == a, "挑発した人を狙わない");
        T.check(Raids.threatOf(a.getUUID()) >= Raids.threatOf(b.getUUID()) * Raids.TAUNT_LEAD - 1e-6, "挑発で敵視が上がらない: " + Raids.threatOf(a.getUUID()) + " / " + Raids.threatOf(b.getUUID()));
        // 倒れた人は狙われない(敵視も消える)
        Raids.fall(helper.getLevel(), b);
        T.check(Raids.threatOf(b.getUUID()) == 0, "倒れた人の敵視が残る");
        d.discard();
        Raids.reset();
        for (ServerPlayer p : java.util.List.of(a, b, c)) com.mmmo.party.Parties.TEST_PLAYERS.remove(p.getUUID());
        Raids.forceFight(helper.getLevel(), Raids.WISH_SHRINE, java.util.List.of(a));
        T.check(Raids.inRaid(a.getUUID()) && !Raids.inRaid(c.getUUID()), "レイドの参加者");
        Raids.reset();
        T.check(Raids.state(site) == Raids.State.IDLE && Raids.roster(site).isEmpty(), "片付かない");
        helper.succeed();
    }

    /** 2026-11-23: レイドのボスは攻撃力 1.2 倍・体力 3 割か残り 2 分で怒る(攻撃力 1.3 倍・技の間 0.7 倍)・大地の轟き(レイドの間だけ)・体力 7 割と 4 割で配下。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void raidBossRageQuakeMinions(GameTestHelper helper) {
        var ram = helper.spawnWithNoFreeWill(ModEntityTypes.STAR_RAM.get(), 3.5F, 2F, 3.5F);
        ram.setPartySize(4);
        double atk = ram.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        T.check(ram.moveGoal().moves().stream().noneMatch(m -> m.id.equals("raid_quake")), "レイドでないのに大地の轟き");
        T.check(!ram.enrage(), "レイドでないのに怒った");
        ram.startRaid(4);
        T.check(ram.moveGoal().moves().stream().anyMatch(m -> m.id.equals("raid_quake")), "大地の轟きが無い");
        T.near(ram.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE), atk * com.mmmo.mob.kinds.AltarBoss.RAID_ATK, atk * 1e-3, "レイドの攻撃力");
        T.check(ram.moveCooldownScale() == 1.0, "怒る前から技の間が短い");
        // 配下: 体力 7 割を切ると呼ぶ
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(ram.blockPosition()).inflate(16);
        int before = helper.getLevel().getEntitiesOfClass(com.mmmo.mob.MmmoMob.class, box, m -> m != ram).size();
        ram.setHealth(ram.getMaxHealth() * 0.65F);
        ram.aiStep();
        int after = helper.getLevel().getEntitiesOfClass(com.mmmo.mob.MmmoMob.class, box, m -> m != ram).size();
        T.check(after - before == com.mmmo.mob.kinds.AltarBoss.MINION_BASE, "配下の数: " + (after - before));
        // 怒り: 体力 3 割を切ると
        ram.setHealth(ram.getMaxHealth() * 0.25F);
        ram.aiStep();
        T.check(ram.raidRage() && ram.moveCooldownScale() == com.mmmo.mob.kinds.AltarBoss.RAGE_COOLDOWN, "怒らない");
        T.near(ram.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE), atk * com.mmmo.mob.kinds.AltarBoss.RAID_ATK * com.mmmo.mob.kinds.AltarBoss.RAGE_ATK, atk * 1e-3, "怒りの攻撃力");
        for (var m : helper.getLevel().getEntitiesOfClass(com.mmmo.mob.MmmoMob.class, box)) m.discard();
        helper.succeed();
    }

    /** レイドの大技(2026-11-25): 天墜の隕石の岩が残り、岩陰の人だけ滅尽の炎海から守られる。岩は片付けると元に戻る。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void craterMeteorRockShelters(GameTestHelper helper) {
        CraterDragon d = helper.spawnWithNoFreeWill(ModEntityTypes.CRATER_DRAGON.get(), 2.5F, 2F, 2.5F);
        d.startRaid(2);
        T.check(d.moveGoal() != null && d.moveGoal().moves().stream().anyMatch(mv -> mv.id.equals("raid_meteor")) && d.moveGoal().moves().stream().anyMatch(mv -> mv.id.equals("raid_flame_sea")), "レイドの大技が無い");
        ServerPlayer hid = T.fakePlayer(helper, "meteor_hid"), open = T.fakePlayer(helper, "meteor_open");
        var rockAt = helper.absoluteVec(new net.minecraft.world.phys.Vec3(9.5, 2, 2.5));
        int ground = (int) Math.floor(rockAt.y);
        var before = helper.getLevel().getBlockState(new net.minecraft.core.BlockPos((int) Math.floor(rockAt.x), ground, (int) Math.floor(rockAt.z)));
        d.placeRock(helper.getLevel(), rockAt);
        T.check(d.rockCount() >= 10, "岩が置かれない: " + d.rockCount());
        ground = d.rockBlocks().get(0).getY();   // 岩の根元(印から下へ探した地面)
        hid.moveTo(rockAt.x + 2.6, ground, rockAt.z, 0F, 0F);
        open.moveTo(rockAt.x, ground, rockAt.z + 6, 0F, 0F);
        T.check(d.sheltered(hid) && !d.sheltered(open), "岩陰の見分け: " + d.sheltered(hid) + " " + d.sheltered(open));
        d.clearRocks(false);
        T.check(d.rockCount() == 0 && helper.getLevel().getBlockState(new net.minecraft.core.BlockPos((int) Math.floor(rockAt.x), ground, (int) Math.floor(rockAt.z))).equals(before), "岩が元に戻らない");
        helper.succeed();
    }
}
