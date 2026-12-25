package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.economy.Money;
import com.mmmo.party.Parties;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.ruins.Boon;
import com.mmmo.world.ruins.Curse;
import com.mmmo.world.ruins.RuinRooms;
import com.mmmo.world.ruins.Ruins;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 変遷する遺跡(world/ruins)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class RuinsGameTests {

    /** どの主題・形・種でも、着く所から全部の扉まで歩け、床に穴が無く、壁で囲まれている。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void everyRoomIsWalkable(GameTestHelper helper) {
        for (RuinRooms.Theme t : RuinRooms.Theme.values()) for (RuinRooms.Shape s : RuinRooms.Shape.values()) for (long seed = 1; seed <= 12; seed++) {
            RuinRooms.Room r = new RuinRooms.Room(0, 0, t, s, seed * 977);
            String who = t + "/" + s + "/" + seed;
            Set<Long> seen = new HashSet<>();
            ArrayDeque<int[]> q = new ArrayDeque<>();
            q.add(new int[] {r.arrive().getX(), r.arrive().getZ()});
            T.check(r.open(q.peek()[0], q.peek()[1]), who + " の着く所がふさがっている");
            while (!q.isEmpty()) {
                int[] p = q.poll();
                if (!r.open(p[0], p[1]) || !seen.add(BlockPos.asLong(p[0], 0, p[1]))) continue;
                T.check(!r.at(p[0], -1, p[1]).isAir() && r.at(p[0], 0, p[1]).isAir() && r.at(p[0], 1, p[1]).isAir(), who + " の床か空き " + p[0] + "," + p[1]);
                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    T.check(r.shape.floor(p[0] + d[0], p[1] + d[1]) || !r.at(p[0] + d[0], 0, p[1] + d[1]).isAir() && !r.at(p[0] + d[0], RuinRooms.LID, p[1] + d[1]).isAir(), who + " の壁に穴 " + p[0] + "," + p[1]);
                    q.add(new int[] {p[0] + d[0], p[1] + d[1]});
                }
            }
            List<BlockPos> doors = List.of(r.door(0), r.door(1), r.door(2), r.exit(), r.curse());
            for (BlockPos d : doors) T.check(seen.contains(BlockPos.asLong(d.getX(), 0, d.getZ())), who + " の扉へ歩けない " + d.toShortString());
            for (int i = 0; i < doors.size(); i++) for (int j = 0; j < i; j++) T.check(doors.get(i).distSqr(doors.get(j)) >= 25, who + " の扉が近すぎる");
        }
        helper.succeed();
    }

    /** 扉の決まり: 主の手前は 1 枚、ほかは 3 枚で加護が必ず 1 枚、泉は続かない。呪いの扉は、受けていない呪いが 1 枚だけ。合わせ加護は 2 つそろった時だけ、上限の加護は出ない。深いほど強い。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void doorsFollowTheRules(GameTestHelper helper) {
        RandomSource rand = RandomSource.create(7);
        java.util.Map<Boon, Integer> have = Boon.none();
        have.put(Boon.EMBER, 3);
        have.put(Boon.GALE, 1);
        have.put(Boon.BOLT, 1);
        Set<Curse> cursed = java.util.EnumSet.allOf(Curse.class);
        cursed.remove(Curse.FANG);
        int black = 0, duo = 0;
        for (int depth = 1; depth <= 60; depth++) for (int k = 0; k < 40; k++) {
            List<Ruins.Door> all = Ruins.roll(rand, depth, Ruins.Kind.SPRING, cursed, List.of(have)), ds = new ArrayList<>(all);
            ds.removeIf(d -> d.curse() != null);
            black += all.size() - ds.size();
            for (Ruins.Door d : all) {
                T.check(d.curse() == null || d.curse() == Curse.FANG && d.prize() != Ruins.Prize.BOON && d.prize() != Ruins.Prize.NONE, "呪いの扉 " + d);
                T.check(d.boon() == null || d.boon() != Boon.EMBER && d.boon().tier != Boon.Tier.LORD && (d.boon().tier != Boon.Tier.DUO || d.boon() == Boon.FIRESTORM), "出ない筈の加護 " + d);
                T.check(d.boon() == null || d.boon().max > 1 || d.kind() != Ruins.Kind.HARD, "重ならない加護が二つ分 " + d);
                if (d.boon() == Boon.FIRESTORM) duo++;
            }
            if (Ruins.bossDepth(depth)) {
                T.check(ds.size() == 1 && ds.getFirst().kind() == Ruins.Kind.BOSS, "主の手前の扉 " + ds);
                continue;
            }
            T.check(ds.size() == 3 && ds.stream().anyMatch(d -> d.boon() != null), "扉 " + ds);
            T.check(ds.stream().noneMatch(d -> d.kind() == Ruins.Kind.SPRING || d.kind() == Ruins.Kind.BOSS || d.prize() == Ruins.Prize.BOON && d.boon() == null), "泉が続くか、中身の無い扉 " + ds);
        }
        T.check(black > 600 && black < 1300 && duo > 300, "呪いの扉 " + black + "・合わせ加護 " + duo);
        T.check(Ruins.roll(rand, 2, Ruins.Kind.FIGHT, java.util.EnumSet.allOf(Curse.class), List.of()).size() == 3, "全部受けた後も黒い扉");
        T.check(Ruins.level(56, 1) == 56 && Ruins.level(56, 9) == 60 && Ruins.level(56, 99) == 60, "敵のレベル");
        T.check(Ruins.power(1) == 0 && Ruins.power(26) > 0.9, "深さの上乗せ");
        helper.succeed();
    }

    /** 出る敵は全部、遺跡の部屋に収まる(精鋭と雑魚は幅 5・高さ 7 まで、主は主の間の半分より細い)。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void ruinsMobsFit(GameTestHelper helper) {
        for (RuinRooms.Theme t : RuinRooms.Theme.values()) {
            List<java.util.function.Supplier<? extends net.minecraft.world.entity.EntityType<? extends com.mmmo.mob.MmmoMob>>> small = new ArrayList<>(t.mobs);
            small.addAll(t.elites);
            for (var s : small) {
                var m = s.get().create(helper.getLevel());
                double[] size = m.fitTo(5, 7);
                T.check(size[0] <= 5.001 && size[1] <= 7.001, t + " の " + m.getType() + " が大きい " + size[0] + "×" + size[1]);
                m.discard();
            }
            for (var s : t.bosses) {
                var m = s.get().create(helper.getLevel());
                double[] size = m.fitTo(Double.MAX_VALUE, Double.MAX_VALUE);
                T.check(size[0] < RuinRooms.Shape.ARENA.hw && size[1] < RuinRooms.LID, t + " の主 " + m.getType() + " が大きい " + size[0] + "×" + size[1]);
                m.discard();
            }
        }
        helper.succeed();
    }

    /** 通し: 部屋を片付けると扉が出て、選ぶと次の部屋が建ち、もらった加護が効き、主の後は袋を丸ごと、途中は半分を持って帰る。倒れると巻き戻しが 1 度だけ効く。 */
    @GameTest(template = "empty", batch = "ruins", timeoutTicks = 400)
    public static void ruinsRunFlow(GameTestHelper helper) {
        ServerLevel own = helper.getLevel().getServer().getLevel(ModDimensions.RUINS), level = own != null ? own : helper.getLevel();   // 試験の世界には次元が無い(形と進み方は同じ)
        ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("mmmo-test-ruins".getBytes()), "ruins"));
        Progression.setLevel(p, 50);
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Parties.TEST_PLAYERS.put(p.getUUID(), p);
        double before = p.getAttributeValue(Attributes.ATTACK_DAMAGE);
        Ruins.Run r = Ruins.forTest(level, 20, p, 1, "fight", "sand");
        List<ServerPlayer> ps = new ArrayList<>(List.of(p));
        try {
            long now = 100000;
            for (int depth = 1; depth <= 6; depth++) {
                T.check(r.depth() == depth && !r.choosing(), "深さ " + depth + " に居ない " + r.depth());
                T.check(Ruins.bossDepth(depth) == (r.door().kind() == Ruins.Kind.BOSS), "主の深さ");
                int waves = 0;
                for (int i = 0; i < 400 && !r.choosing(); i++) {
                    Ruins.stepForTest(level, r, ps, now += Ruins.STEP);
                    if (!r.mobs().isEmpty()) {
                        waves++;
                        for (var m : List.copyOf(r.mobs())) {
                            T.check(r.room().inside(m.getX(), m.getZ()), depth + " の敵が部屋の外");
                            T.check(m.mobLevel() == Ruins.level(46, depth), depth + " の敵のレベル " + m.mobLevel());
                            m.discard();
                        }
                    }
                    Ruins.solveForTest(r);
                }
                T.check(r.choosing(), depth + " が片付かない");
                boolean picks = r.door().kind() == Ruins.Kind.SPRING || r.door().kind() == Ruins.Kind.BOSS;
                T.check(picks == (r.pick(p.getUUID()) != null), depth + " の選ぶ台");
                if (picks) {
                    step(level, r, p, ps, 0, now);
                    T.check(r.choosing(), "選ぶ前に扉が開く");
                    var o = r.pick(p.getUUID());
                    Boon b = com.mmmo.world.ruins.RuinsPickPayload.boon(o.options().getLast());
                    T.check(!Ruins.picked(p, o.options().size()) && Ruins.picked(p, o.options().size() - 1) && !Ruins.picked(p, 0), "選べる回数");
                    T.check(b == null || r.boon(p.getUUID(), b) == o.to().getLast(), "選んだ加護が入らない " + b);
                }
                T.check(waves >= (r.door().kind() == Ruins.Kind.SPRING ? 0 : 1), depth + " に敵が出ない");
                T.check(r.doors().getLast().kind() == Ruins.Kind.EXIT, "帰る扉が無い");
                if (depth == 1) {
                    T.check(r.boon(p.getUUID(), Boon.POWER) == 1, "加護をもらえない");
                    T.check(p.getAttributeValue(Attributes.ATTACK_DAMAGE) > before * 1.07, "加護が効かない");
                }
                if (depth == 5) T.check(r.bag()[1] >= 1 && r.bag()[2] >= 2 && r.bag()[3] >= 1, "主の袋");
                if (depth == 6) break;
                step(level, r, p, ps, 0, now);
                now += 100;
                for (int i = 0; i < 20 && r.choosing() || i < 1; i++) Ruins.stepForTest(level, r, ps, now += Ruins.STEP);
            }
            long[] bag = r.bag(), half = Ruins.bag(r, Ruins.KEEP);
            long vel = Money.get(p);
            step(level, r, p, ps, r.doors().size() - 1, now);
            T.check(Ruins.of(p) == null, "帰る扉で抜けない");
            T.check(half[0] == bag[0] / 2 && Money.get(p) == vel + half[0], "途中の袋の半分 " + bag[0] + " → " + (Money.get(p) - vel));
            T.check(Math.abs(p.getAttributeValue(Attributes.ATTACK_DAMAGE) - before) < 1e-6, "帰っても加護が残る");
            T.check(Ruins.best(p) >= 6, "記録が残らない");
        } finally {
            Ruins.closeForTest(level, r);
            Parties.TEST_PLAYERS.remove(p.getUUID());
        }
        helper.succeed();
    }

    /** 泉は回復と持っている加護、主は強い加護 3 つ(合わせ加護がそろっていれば 1 つ混ざる)。呪いは袋の品と敵に効く。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void ruinsOffers(GameTestHelper helper) {
        RandomSource rand = RandomSource.create(11);
        java.util.Map<Boon, Integer> have = Boon.none();
        var none = Ruins.offer(rand, false, have);
        T.check(none.options().equals(List.of(0)), "何も持たない人の泉 " + none);
        have.put(Boon.POWER, 2);
        have.put(Boon.EDGE, 5);
        have.put(Boon.THORN, 1);
        have.put(Boon.SHELL, 1);
        for (int k = 0; k < 50; k++) {
            var s = Ruins.offer(rand, false, have);
            T.check(s.options().size() == 4 && s.options().getFirst() == 0 && !s.options().contains(Boon.EDGE.ordinal() + 1), "泉 " + s);
            var b = Ruins.offer(rand, true, have);
            T.check(b.options().size() == Ruins.BOSS_PICKS && new HashSet<>(b.options()).size() == Ruins.BOSS_PICKS && b.options().contains(Boon.CRAG.ordinal() + 1) && !b.options().contains(0), "主の褒美 " + b);
        }
        for (Boon b : Boon.values()) have.put(b, b.max);
        T.check(Ruins.offer(rand, true, have).options().equals(List.of(0)), "全部持つ人の主の褒美");
        for (var e : Boon.PARTS.entrySet()) T.check(e.getKey().tier == Boon.Tier.DUO && e.getValue().size() == 2 && e.getValue().stream().allMatch(x -> x.tier == Boon.Tier.ART), "合わせ加護の部品 " + e);
        T.check(Boon.PARTS.size() == Boon.of(Boon.Tier.DUO).size() && Boon.PARTS.values().stream().flatMap(List::stream).distinct().count() == Boon.of(Boon.Tier.ART).size(), "どの技の加護も、合わせ先がちょうど 1 つ");
        helper.succeed();
    }

    /** 技の加護: 回避・守り・スキル・クリティカル・倒した時に、それぞれの効き目が敵に当たる。呪い: 敵の体力と数、袋の品が増える。 */
    @GameTest(template = "empty", batch = "ruins2", timeoutTicks = 300)
    public static void ruinsArtsWork(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("mmmo-test-ruins2".getBytes()), "ruins2"));
        Progression.setLevel(p, 50);
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Parties.TEST_PLAYERS.put(p.getUUID(), p);
        Ruins.Run r = Ruins.forTest(level, 21, p, 1, "fight", "ice");
        net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 1.5));
        p.moveTo(at.x, at.y, at.z, 0F, 0F);
        p.setYHeadRot(0F);
        List<Runnable> done = new ArrayList<>();
        try {
            // 呪い
            Ruins.stepForTest(level, r, List.of(p), 100000);
            int plain = r.mobs().size();
            double hp = r.mobs().getFirst().getAttribute(Attributes.MAX_HEALTH).getModifier(Mmmo.id("ruins_curse_hp")) == null ? 1 : 0;
            for (Curse c : Curse.values()) Ruins.curseForTest(r, c);
            T.near(r.gain(), 1 + Curse.GAIN * Curse.values().length, 1e-9, "呪いの袋");
            Ruins.giveForTest(r, p, Boon.PURSE, 1);
            T.near(r.gain(), 1 + Curse.GAIN * Curse.values().length + com.mmmo.world.ruins.BoonEffects.PURSE_GAIN, 1e-9, "財布の袋");
            for (var m : List.copyOf(r.mobs())) m.discard();
            for (int i = 1; i < 30 && r.mobs().isEmpty(); i++) Ruins.stepForTest(level, r, List.of(p), 100000 + i * Ruins.STEP);
            T.check(hp == 1 && r.mobs().size() == plain + Curse.MORE, "群れの呪い " + plain + " → " + r.mobs().size());
            T.check(r.mobs().getFirst().getAttribute(Attributes.MAX_HEALTH).getModifier(Mmmo.id("ruins_curse_hp")) != null, "硬い皮の呪い");
            for (var m : List.copyOf(r.mobs())) m.discard();
            p.setHealth(1F);
            p.heal(10F);
            T.near(p.getHealth(), 1 + 10 * (1 - Curse.HEAL), 0.6, "枯れた泉の呪い");
            // 石の衣
            Ruins.giveForTest(r, p, Boon.SHELL, 2);
            T.near(p.getAbsorptionAmount(), p.getMaxHealth() * 0.2, 0.05, "石の衣の盾");
            // 技
            var m = com.mmmo.core.registry.ModEntityTypes.FROZEN_KEEPER.get().create(level);
            m.setNoAi(true);
            m.setMobLevel(60);
            m.moveTo(at.x, at.y, at.z + 1.6, 180F, 0F);
            level.addFreshEntity(m);
            Ruins.giveForTest(r, p, Boon.EMBER, 1);
            Ruins.giveForTest(r, p, Boon.SHADE, 1);
            Ruins.giveForTest(r, p, Boon.THORN, 1);
            Ruins.giveForTest(r, p, Boon.GALE, 1);
            Ruins.giveForTest(r, p, Boon.BOLT, 1);
            Ruins.giveForTest(r, p, Boon.RIME, 1);
            Ruins.giveForTest(r, p, Boon.FIRESTORM, 1);
            m.setHealth(m.getMaxHealth());
            com.mmmo.world.ruins.BoonEffects.onDodge(p);
            T.check(Ruins.patchesForTest(r) == 1, "燃え足の跡");
            Ruins.tickFieldForTest(level, r, List.of(p), 10);
            hurt(m, "燃え足");
            Runnable end = () -> {
                m.discard();
                Ruins.closeForTest(level, r);
                Parties.TEST_PLAYERS.remove(p.getUUID());
            };
            done.add(end);
            helper.runAfterDelay(10, () -> guard(end, () -> {
                m.setHealth(m.getMaxHealth());
                com.mmmo.world.ruins.BoonEffects.onGuard(p);
            }));
            helper.runAfterDelay(14, () -> guard(end, () -> hurt(m, "茨の盾")));
            helper.runAfterDelay(24, () -> guard(end, () -> {
                hurt(m, "影写し");
                com.mmmo.world.ruins.BoonEffects.onSkill(p);
            }));
            helper.runAfterDelay(32, () -> guard(end, () -> {
                hurt(m, "風切り");
                T.check(Ruins.patchesForTest(r) >= 4, "炎の旋風の炎 " + Ruins.patchesForTest(r));
                com.mmmo.world.ruins.BoonEffects.onCrit(p, m);
            }));
            helper.runAfterDelay(36, () -> guard(end, () -> {
                hurt(m, "雷の牙");
                for (int i = 0; i < com.mmmo.world.ruins.BoonEffects.RIME_EVERY; i++) {
                    m.invulnerableTime = 0;
                    m.hurt(p.damageSources().playerAttack(p), 1F);
                }
                m.setHealth(m.getMaxHealth());
            }));
            helper.runAfterDelay(40, () -> guard(end, () -> {
                hurt(m, "霜の刃");
                T.check(m.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "霜で鈍らない");
                end.run();
                Boon.apply(p, java.util.Map.of());   // 抜けた時と同じ(試験の人は次元の一覧に居ないので、close では外れない)
                T.check(p.getAbsorptionAmount() == 0, "加護を外しても石の衣が残る");
                helper.succeed();
            }));
        } finally {
            if (done.isEmpty()) {
                Ruins.closeForTest(level, r);
                Parties.TEST_PLAYERS.remove(p.getUUID());
            }
        }
    }

    /** 遺跡の敵: 経験値は狩場より少なく(EXP_SHARE)、ヴェルも品も直接は出ない(主でも)。外の同じ敵は、これまでどおり。 */
    @GameTest(template = "empty", batch = "ruins3", timeoutTicks = 100)
    public static void ruinsMobsPayOnlyExp(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("mmmo-test-ruins3".getBytes()), "ruins3"));
        net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 1.5));
        p.moveTo(at.x, at.y, at.z, 0F, 0F);
        Progression.setLevel(p, 50);
        Progression.assignClass(p, ClassDefs.KNIGHT);
        Parties.TEST_PLAYERS.put(p.getUUID(), p);
        Ruins.Run r = Ruins.forTest(level, 22, p, 5, "boss", "sand");
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(at, at).inflate(6);
        try {
            Ruins.stepForTest(level, r, List.of(p), 100000);
            T.check(r.mobs().size() == 1, "主が出ない");
            var boss = r.mobs().getFirst();
            var out = (com.mmmo.mob.MmmoMob) boss.getType().create(level);
            out.setMobLevel(boss.mobLevel());
            level.addFreshEntity(out);
            long[] in = kill(p, boss, at, box), plain = kill(p, out, at, box);
            T.check(in[0] > 0 && Math.abs(in[0] - plain[0] * Ruins.EXP_SHARE) <= 1, "経験値 遺跡 " + in[0] + " 外 " + plain[0]);
            T.check(in[1] == 0 && in[2] == 0, "遺跡の主がヴェルか品を落とす " + in[1] + "・" + in[2]);
            T.check(plain[1] > 0 && plain[2] > 0, "外の主が何も落とさない " + plain[1] + "・" + plain[2]);
        } finally {
            Ruins.closeForTest(level, r);
            Parties.TEST_PLAYERS.remove(p.getUUID());
        }
        helper.succeed();
    }

    /** 倒して、増えた経験値・ヴェル・落ちた品の数を返す(品は片付ける)。 */
    private static long[] kill(ServerPlayer p, com.mmmo.mob.MmmoMob m, net.minecraft.world.phys.Vec3 at, net.minecraft.world.phys.AABB box) {
        m.moveTo(at.x, at.y, at.z, 0F, 0F);
        long exp = Progression.get(p).exp(), vel = Money.get(p);
        m.die(p.damageSources().playerAttack(p));
        var items = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box);
        long[] got = {Progression.get(p).exp() - exp, Money.get(p) - vel, items.size()};
        items.forEach(net.minecraft.world.entity.Entity::discard);
        m.discard();
        return got;
    }

    private static void hurt(net.minecraft.world.entity.LivingEntity m, String what) {
        T.check(m.getHealth() < m.getMaxHealth(), what + " が当たらない");
        m.setHealth(m.getMaxHealth());
    }

    /** 途中で落ちても片付ける。 */
    private static void guard(Runnable end, Runnable run) {
        try {
            run.run();
        } catch (RuntimeException e) {
            end.run();
            throw e;
        }
    }

    /** 扉 i の前に立って開ける。 */
    private static void step(ServerLevel level, Ruins.Run r, ServerPlayer p, List<ServerPlayer> ps, int i, long now) {
        BlockPos d = Ruins.doorForTest(r, i);
        p.setPos(d.getX() + 0.5, d.getY(), d.getZ() + 0.5);
        for (int k = 0; k < 10 && r.choosing() && Ruins.of(p) != null; k++) Ruins.stepForTest(level, r, ps, now + k * Ruins.STEP);
    }
}
