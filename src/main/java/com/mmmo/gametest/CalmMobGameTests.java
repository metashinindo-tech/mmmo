package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.kinds.Bandit;
import com.mmmo.mob.kinds.BanditChief;
import com.mmmo.mob.kinds.CoinJackal;
import com.mmmo.mob.kinds.CoinScarab;
import com.mmmo.mob.kinds.FireVulture;
import com.mmmo.mob.kinds.MirageFox;
import com.mmmo.mob.kinds.GreatSaltScorpion;
import com.mmmo.mob.kinds.SaltScorpion;
import com.mmmo.mob.kinds.SandSwimmer;
import com.mmmo.mob.kinds.UrnGuard;
import com.mmmo.world.Continent;
import com.mmmo.world.Paths;
import com.mmmo.world.SpawnTable;
import com.mmmo.world.Spawner;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** カルム荒野の敵と狩場(P4): 狩場の置き場所と出現表、群れ・呼び子・目潰し・毒・器の光・塩の雨・潜り。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CalmMobGameTests {

    /**
     * 狩場 12: 全部がカルムの陸、拠点に重ならず、狩場どうしも重ならず、近くのカルムの転移地点から歩いて行ける。
     * レベルはカルムの幅(20〜30)の中で、最初(南)が Lv20、最後(北)が Lv30。
     */
    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void calmZonesFitTheLand(GameTestHelper helper) {
        T.check(WorldLayout.CALM_ZONES.size() == 12, "カルムの狩場の数: " + WorldLayout.CALM_ZONES.size());
        int minLv = 99, maxLv = 0;
        for (WorldLayout.Zone z : WorldLayout.CALM_ZONES) {
            for (int[] d : new int[][] {{0, 0}, {z.radius(), 0}, {-z.radius(), 0}, {0, z.radius()}, {0, -z.radius()}})
                T.check(Continent.regionAt(z.x() + d[0], z.z() + d[1]) == Continent.Region.CALM, z.id() + " がカルムの外: " + d[0] + ", " + d[1]);
            int land = 0, all = 0;
            for (int dx = -z.radius(); dx <= z.radius(); dx += 6) {
                for (int dz = -z.radius(); dz <= z.radius(); dz += 6) {
                    if (dx * dx + dz * dz > z.radius() * z.radius()) continue;
                    all++;
                    if (WorldShape.standY(z.x() + dx, z.z() + dz) > WorldShape.SEA) land++;
                }
            }
            T.check(land >= all * 0.8, z.id() + " の陸が少ない: " + land + " / " + all);
            for (WorldLayout.Site s : WorldLayout.SITES)
                T.check(s.dist(z.x(), z.z()) > s.radius() + z.radius(), z.id() + " が拠点 " + s.id() + " に重なる");
            for (WorldLayout.Zone o : WorldLayout.CALM_ZONES)
                if (o != z) T.check(Math.hypot(o.x() - z.x(), o.z() - z.z()) > o.radius() + z.radius(), z.id() + " が狩場 " + o.id() + " に重なる");
            TravelPoints.Point near = null;
            for (TravelPoints.Point tp : TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.CALM && (near == null || tp.dist(z.x(), z.z()) < near.dist(z.x(), z.z()))) near = tp;
            T.check(near != null, z.id() + " の近くに転移地点が無い");
            T.check(Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), z.x(), z.z(), 6) >= 0, near.id() + " から狩場 " + z.id() + " へ歩いて行けない");
            SpawnTable table = Spawner.LOADER.get(Mmmo.id(z.id()));
            T.check(table != null && !table.entries().isEmpty(), z.id() + " の出現表が無い");
            for (SpawnTable.Entry e : table.entries()) {
                minLv = Math.min(minLv, e.levelMin());
                maxLv = Math.max(maxLv, e.levelMax());
                T.check(e.levelMin() >= 20 && e.levelMax() <= 30, z.id() + " の " + e.mob() + " のレベルがカルムの外");
            }
        }
        T.check(minLv == 20 && maxLv == 30, "カルムの狩場のレベルの幅: " + minLv + "〜" + maxLv);
        int first = Spawner.LOADER.get(Mmmo.id(WorldLayout.CALM_ZONES.get(0).id())).entries().get(0).levelMin();
        int last = Spawner.LOADER.get(Mmmo.id(WorldLayout.CALM_ZONES.get(11).id())).entries().get(0).levelMax();
        T.check(first == 20 && last == 30, "南が Lv20、北が Lv30: " + first + ", " + last);
        helper.succeed();
    }

    /** 人型以外の雑魚と精鋭は元の 2 倍(当たり判定・技の範囲・エフェクト)。盗賊(人型)はそのまま。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void calmBeastsAreBig(GameTestHelper helper) {
        double k = com.mmmo.mob.MmmoMob.CALM_GROW;
        T.near(k, 2.0, 1e-9, "倍率");
        Object[][] base = {{ModEntityTypes.SAND_SWIMMER.get(), 1.0, 0.8}, {ModEntityTypes.SALT_SCORPION.get(), 1.1, 0.7}, {ModEntityTypes.COIN_JACKAL.get(), 0.8, 0.9},
                {ModEntityTypes.DUST_WRAITH.get(), 0.7, 1.6}, {ModEntityTypes.URN_GUARD.get(), 1.4, 3.0},
                {ModEntityTypes.COIN_SCARAB.get(), 1.0, 0.6}, {ModEntityTypes.MIRAGE_FOX.get(), 0.7, 0.8}, {ModEntityTypes.FIRE_VULTURE.get(), 0.8, 1.0},
                {ModEntityTypes.GREAT_SALT_SCORPION.get(), 1.9, 1.2}};
        for (Object[] b : base) {
            EntityType<?> t = (EntityType<?>) b[0];
            T.near(t.getWidth(), (double) b[1] * k, 1e-4, t + " の幅");
            T.near(t.getHeight(), (double) b[2] * k, 1e-4, t + " の高さ");
            com.mmmo.mob.MmmoMob mob = (com.mmmo.mob.MmmoMob) t.create(helper.getLevel());
            T.near(mob.fxScale(), k, 1e-9, t + " のエフェクト");
        }
        T.near(UrnGuard.BEAM_R, 2.2 * k, 1e-9, "器の光");
        T.near(ModEntityTypes.BANDIT.get().getHeight(), 2.1, 1e-4, "盗賊は人の大きさ");
        T.near(((com.mmmo.mob.MmmoMob) ModEntityTypes.BANDIT.get().create(helper.getLevel())).fxScale(), 1.0, 1e-9, "盗賊のエフェクト");
        helper.succeed();
    }

    /** 盗賊頭の呼び子: 盗賊を 2 人呼ぶ。子はレベルが下がり、報酬を出さない印が付き、同じ相手を狙う。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void chiefWhistlesBandits(GameTestHelper helper) {
        BanditChief c = helper.spawn(ModEntityTypes.BANDIT_CHIEF.get(), 4.5F, 2F, 4.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 4.5F, 2F, 11.5F);
        c.setMobLevel(28);
        helper.runAfterDelay(2, () -> {
            c.forceTarget(golem);
            T.check(c.moveGoal().force("whistle"), "呼び子が無い");
        });
        helper.succeedWhen(() -> {
            List<Bandit> called = helper.getLevel().getEntitiesOfClass(Bandit.class, c.getBoundingBox().inflate(8));
            if (called.size() < BanditChief.CALL) throw new GameTestAssertException("まだ盗賊が出ない: " + called.size());
            for (Bandit b : called) {
                T.check(b.summoned(), "子に報酬なしの印が無い");
                T.check(b.mobLevel() == 28 - BanditChief.CALL_LEVEL_DROP, "子のレベル: " + b.mobLevel());
                T.check(b.getTarget() == golem, "子が同じ相手を狙わない");
            }
        });
    }

    /** 硬貨豺の群れ: 1 匹が打たれると、近くの仲間が打った相手を狙う。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void jackalPackJoins(GameTestHelper helper) {
        CoinJackal a = helper.spawn(ModEntityTypes.COIN_JACKAL.get(), 2.5F, 2F, 2.5F);
        CoinJackal b = helper.spawn(ModEntityTypes.COIN_JACKAL.get(), 6.5F, 2F, 2.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 4.5F, 2F, 9.5F);
        helper.runAfterDelay(2, () -> a.hurt(helper.getLevel().damageSources().mobAttack(golem), 1F));
        helper.succeedWhen(() -> {
            if (b.getTarget() != golem) throw new GameTestAssertException("仲間が向かわない");
        });
    }

    /** 盗賊の目潰しの砂(見えなくなる)、塩晶蠍の尾の突き(毒)。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void sandBlindsAndStingPoisons(GameTestHelper helper) {
        Bandit b = helper.spawn(ModEntityTypes.BANDIT.get(), 2.5F, 2F, 2.5F);
        IronGolem g1 = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 2.5F, 2F, 4.5F);
        SaltScorpion s = helper.spawn(ModEntityTypes.SALT_SCORPION.get(), 10.5F, 2F, 2.5F);
        IronGolem g2 = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 10.5F, 2F, 5.5F);
        helper.runAfterDelay(2, () -> {
            b.forceTarget(g1);
            s.forceTarget(g2);
            T.check(b.moveGoal().force("sand") && s.moveGoal().force("sting"), "目潰し・尾の突きが無い");
        });
        helper.succeedWhen(() -> {
            if (!g1.hasEffect(MobEffects.BLINDNESS)) throw new GameTestAssertException("目潰しで見えなくならない");
            if (!g2.hasEffect(ModEffects.POISON)) throw new GameTestAssertException("尾の突きで毒にならない");
        });
    }

    /** 器の番人の器の光: 溜めと遅れの後に印の所へ落ち、燃やす。遅れより前には当たらない。 */
    @GameTest(template = "empty", timeoutTicks = 160, batch = "urn_beam")   // 自分の組(隣の試験の火で先に燃えないように。2026-11-30)
    public static void urnBeamBurnsLate(GameTestHelper helper) {
        UrnGuard u = helper.spawn(ModEntityTypes.URN_GUARD.get(), 2.5F, 2F, 2.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 2.5F, 2F, 9.5F);
        long[] at = {-1};
        // 場は荒野の湧きの中にある: 湧いた器の番人が的を先に燃やさないよう、場の中の他の敵を消す(試験の並びが変わると湧いた敵と重なる)
        Runnable clear = () -> {
            for (var e : helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, helper.getBounds().inflate(2), e -> e != u && e != golem)) e.discard();
        };
        clear.run();
        helper.runAfterDelay(2, () -> {
            golem.removeAllEffects();   // 消す前に湧いた敵に焼かれていた分を消す
            u.forceTarget(golem);
            T.check(u.moveGoal().force("beam"), "器の光が無い");
        });
        helper.onEachTick(() -> {
            clear.run();   // 後から飛んでくる湧いた敵(火の禿鷲など)も消す
            if (at[0] < 0 && helper.getTick() > 2 && golem.hasEffect(ModEffects.BURN)) at[0] = helper.getTick();
        });
        helper.succeedWhen(() -> {
            if (at[0] < 0) throw new GameTestAssertException("器の光で燃えない");
            T.check(at[0] >= 2 + 22 + UrnGuard.BEAM_DELAY, "器の光が早すぎる: " + at[0]);
        });
    }

    /** 塩晶の大蠍の塩の雨: 相手の所へ降って遅くする。砂泳ぎの潜り: 足元から跳び出して当たる。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void saltRainAndDive(GameTestHelper helper) {
        GreatSaltScorpion q = helper.spawn(ModEntityTypes.GREAT_SALT_SCORPION.get(), 3.5F, 2F, 3.5F);
        q.resetSize();   // 技の範囲そのものを確かめる
        IronGolem g1 = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 11.5F);
        SandSwimmer w = helper.spawn(ModEntityTypes.SAND_SWIMMER.get(), 12.5F, 2F, 2.5F);
        w.resetSize();
        IronGolem g2 = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 12.5F, 2F, 9.5F);
        float hp = g2.getMaxHealth();
        helper.runAfterDelay(2, () -> {
            q.forceTarget(g1);
            w.forceTarget(g2);
            T.check(q.moveGoal().force("rain") && w.moveGoal().force("dive"), "塩の雨・潜りが無い");
        });
        helper.succeedWhen(() -> {
            if (!g1.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) throw new GameTestAssertException("塩の雨で遅くならない");
            if (g2.getHealth() >= hp) throw new GameTestAssertException("潜りが当たらない");
        });
    }

    /**
     * 火の羽の禿鷲: 相手がいると舞い上がり(重さが無く、地面から高い)、急降下で相手に当たって地上に降りる。
     * 降りた後はしばらく地上(重さがあり、空の技を使わない)。
     */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void vultureFliesAndSwoops(GameTestHelper helper) {
        FireVulture v = helper.spawn(ModEntityTypes.FIRE_VULTURE.get(), 4.5F, 2F, 4.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 4.5F, 2F, 11.5F);
        double y0 = v.getY();
        float hp = golem.getMaxHealth();
        boolean[] rose = {false}, forced = {false};
        helper.runAfterDelay(2, () -> v.forceTarget(golem));
        helper.onEachTick(() -> {
            if (!rose[0] && v.airborne() && v.isNoGravity() && v.getY() > y0 + 3) rose[0] = true;
            if (rose[0] && !forced[0] && helper.getTick() > 2 + FireVulture.AIR_MIN_TICKS + 10 && v.moveGoal().current() == null) {
                forced[0] = true;
                T.check(v.moveGoal().force("swoop"), "急降下が無い");
            }
        });
        helper.succeedWhen(() -> {
            if (!rose[0]) throw new GameTestAssertException("舞い上がらない");
            if (golem.getHealth() >= hp) throw new GameTestAssertException("急降下が当たらない");
            if (v.airborne() || v.isNoGravity()) throw new GameTestAssertException("急降下の後に地上へ降りない");
        });
    }

    /** 蜃気楼の狐の幻: 幻を 2 つ出す。幻は打たれると消え、本物が打たれると残りも消える。幻は保存されず、報酬を出さない。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void foxMirageClones(GameTestHelper helper) {
        MirageFox f = helper.spawn(ModEntityTypes.MIRAGE_FOX.get(), 6.5F, 2F, 4.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 6.5F, 2F, 12.5F);
        int[] step = {0};
        helper.runAfterDelay(2, () -> {
            f.forceTarget(golem);
            T.check(f.moveGoal().force("mirage"), "幻が無い");
        });
        helper.onEachTick(() -> {
            List<MirageFox> clones = helper.getLevel().getEntitiesOfClass(MirageFox.class, f.getBoundingBox().inflate(16), c -> c.illusion());
            if (step[0] == 0 && clones.size() == MirageFox.CLONES) {
                for (MirageFox c : clones) {
                    T.check(c.summoned() && !c.shouldBeSaved() && c.ownerId() == f.getId(), "幻の印");
                    T.check(c.getTarget() == golem, "幻が同じ相手を狙わない");
                }
                clones.get(0).hurt(helper.getLevel().damageSources().mobAttack(golem), 1F);
                step[0] = 1;
            } else if (step[0] == 1 && clones.size() == MirageFox.CLONES - 1) {
                f.hurt(helper.getLevel().damageSources().mobAttack(golem), 1F);
                step[0] = 2;
            }
        });
        helper.succeedWhen(() -> {
            if (step[0] < 2) throw new GameTestAssertException("幻の段: " + step[0]);
            if (!helper.getLevel().getEntitiesOfClass(MirageFox.class, f.getBoundingBox().inflate(16), c -> c.illusion()).isEmpty())
                throw new GameTestAssertException("本物を打っても幻が消えない");
            T.check(f.isAlive(), "本物が消えた");
        });
    }

    /** 硬貨転がしの玉転がし: 前へ突っ込んで玉で当てる。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void scarabRollHits(GameTestHelper helper) {
        CoinScarab c = helper.spawn(ModEntityTypes.COIN_SCARAB.get(), 4.5F, 2F, 2.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 4.5F, 2F, 12.5F);
        float hp = golem.getMaxHealth();
        helper.runAfterDelay(2, () -> {
            c.forceTarget(golem);
            T.check(c.moveGoal().force("charge"), "玉転がしが無い");
        });
        helper.succeedWhen(() -> {
            if (golem.getHealth() >= hp) throw new GameTestAssertException("玉転がしが当たらない");
        });
    }
}
