package com.mmmo.gametest;

import com.google.gson.JsonObject;
import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.MobDefs;
import com.mmmo.mob.Variants;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTiming;
import com.mmmo.mob.kinds.BoltJackal;
import com.mmmo.mob.kinds.CoinJackal;
import com.mmmo.mob.kinds.Goblin;
import com.mmmo.mob.kinds.HiveBoar;
import com.mmmo.mob.kinds.LakeWolf;
import com.mmmo.mob.kinds.MesaJackal;
import com.mmmo.mob.kinds.ScrapBoar;
import com.mmmo.mob.kinds.WindWolf;
import com.mmmo.world.SpawnTable;
import com.mmmo.world.Spawner;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 場所ごとの変種 10(mob/Variants。2026-12-24)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class VariantGameTests {

    @SuppressWarnings("unchecked")
    private static <T extends MmmoMob> EntityType<T> type(String id) {
        return (EntityType<T>) BuiltInRegistries.ENTITY_TYPE.get(Mmmo.id(id));
    }

    private static IronGolem golem(GameTestHelper h, double x, double z) {
        return h.spawnWithNoFreeWill(EntityType.IRON_GOLEM, (float) x, 2F, (float) z);
    }

    private static void force(GameTestHelper h, MmmoMob m, IronGolem t, String move) {
        h.runAfterDelay(2, () -> {
            m.forceTarget(t);
            T.check(m.moveGoal().force(move), move + " が無い");
        });
    }

    /** 10 種とも: 定義・技の表・動きの長さが揃い、元の種類として数えられ、狩場に出て、落とし物がある。 */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void variantsAreWired(GameTestHelper helper) {
        T.check(Variants.BASE.size() == 10, "数 " + Variants.BASE.size());
        Set<String> out = new HashSet<>();
        for (SpawnTable t : Spawner.LOADER.all().values()) for (SpawnTable.Entry e : t.entries()) out.add(e.mob().getPath());
        for (Map.Entry<String, String> v : Variants.BASE.entrySet()) {
            String id = v.getKey();
            EntityType<MmmoMob> type = type(id);
            MmmoMob m = type.create(helper.getLevel()), base = VariantGameTests.<MmmoMob>type(v.getValue()).create(helper.getLevel());
            T.check(m != null && m.kindId().equals(id) && base.getClass().isInstance(m), id + " の型");
            T.check(MobDefs.of(id) != MobDefs.FALLBACK && MobDefs.LOADER.get(Mmmo.id(id)) != null, id + " の定義");
            T.check(Variants.countsAs(m).equals(Mmmo.id(v.getValue())) && Variants.countsAs(base).equals(Mmmo.id(v.getValue())), id + " の数え方");
            T.near(type.getWidth(), base.getType().getWidth(), 1e-4, id + " の幅");
            T.check(out.contains(id), id + " が狩場に出ない");
            JsonObject anims = T.resourceJson("/assets/mmmo/animations/entity/" + id + ".animation.json").getAsJsonObject().getAsJsonObject("animations");
            for (Move mv : m.moveGoal().moves()) {
                MoveTiming tm = mv.baseTiming(m);
                JsonObject a = anims.getAsJsonObject("animation." + id + "." + mv.anim());
                T.check(a != null, id + " の動きが無い: " + mv.id);
                T.near(a.get("animation_length").getAsDouble(), (tm.windup() + tm.active() + tm.recover()) / 20.0, 1e-3, id + "/" + mv.id + " の長さ");
            }
            T.check(m.moveGoal().moves().size() > (id.equals("mine_wolf") ? 2 : base.moveGoal().moves().size() - 1), id + " の技の数");
            T.check(!T.resourceJson("/data/mmmo/loot_table/entities/" + id + ".json").getAsJsonObject().getAsJsonArray("pools").isEmpty(), id + " の落とし物");
        }
        helper.succeed();
    }

    /** 岩刃狼: 帯の上の相手を斬って向こう側へ抜け、反対側の仲間が続けて駆け抜ける。 */
    @GameTest(template = "empty", timeoutTicks = 160)
    public static void windWolvesTakeTurns(GameTestHelper helper) {
        WindWolf a = helper.spawn(ModEntityTypes.WIND_WOLF.get(), 6.5F, 2F, 1.5F), b = helper.spawn(ModEntityTypes.WIND_WOLF.get(), 6.5F, 2F, 12.5F);
        IronGolem g = golem(helper, 6.5, 6.5);
        b.setNoAi(true);
        helper.runAfterDelay(1, () -> b.forceTarget(g));
        force(helper, a, g, "pass");
        double z0 = a.getZ();
        helper.runAfterDelay(36, () -> b.setNoAi(false));
        boolean[] seen = {false, false};
        helper.onEachTick(() -> {
            seen[0] |= g.getHealth() < g.getMaxHealth() && a.getZ() > g.getZ() + 0.5;
            seen[1] |= seen[0] && b.moveGoal().current() != null && b.moveGoal().current().id.equals("pass");
        });
        helper.succeedWhen(() -> {
            if (!seen[0] || !seen[1]) throw new GameTestAssertException("駆け抜け " + seen[0] + " 仲間 " + seen[1] + " " + (a.getZ() - z0));
        });
    }

    /** 穂波狼: 伏せると消え、相手の足元から跳び出して当て、姿が戻る。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void wheatWolfAmbushes(GameTestHelper helper) {
        MmmoMob w = helper.spawn(ModEntityTypes.WHEAT_WOLF.get(), 4.5F, 2F, 2.5F);
        IronGolem g = golem(helper, 4.5, 8.5);
        force(helper, w, g, "hide");
        boolean[] gone = {false};
        helper.onEachTick(() -> gone[0] |= w.isInvisible());
        helper.succeedWhen(() -> {
            if (!gone[0] || g.getHealth() >= g.getMaxHealth() || w.isInvisible()) throw new GameTestAssertException("伏せ " + gone[0] + " " + g.getHealth());
        });
    }

    /** 鉄くず猪: 扇に当て、そばのゴブリンの受ける傷を下げ、ゴブリンの前に立とうとする。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void scrapBoarShields(GameTestHelper helper) {
        ScrapBoar b = helper.spawn(ModEntityTypes.SCRAP_BOAR.get(), 4.5F, 2F, 4.5F);
        Goblin near = helper.spawn(ModEntityTypes.GOBLIN.get(), 6.5F, 2F, 2.5F), far = helper.spawn(ModEntityTypes.GOBLIN.get(), 6.5F, 2F, 2.5F);
        IronGolem g = golem(helper, 4.5, 8.0);
        far.moveTo(far.getX() + 40, far.getY(), far.getZ());
        far.setNoGravity(true);
        far.setNoAi(true);
        near.setNoAi(true);
        near.setTarget(g);
        T.check(ScrapBoar.guards(near) && !ScrapBoar.guards(far), "守る範囲");
        float n0 = near.getHealth(), f0 = far.getHealth();
        near.hurt(helper.getLevel().damageSources().mobAttack(g), 10F);
        far.hurt(helper.getLevel().damageSources().mobAttack(g), 10F);
        T.near((n0 - near.getHealth()) / (f0 - far.getHealth()), 1 - ScrapBoar.GUARD_CUT, 0.02, "守られた傷");
        force(helper, b, g, "scatter");
        helper.succeedWhen(() -> {
            if (g.getHealth() >= g.getMaxHealth() || !g.hasEffect(ModEffects.BLEED)) throw new GameTestAssertException("鉄くずが当たらない");
            if (b.holdSpot() == null) throw new GameTestAssertException("前に立たない");
        });
    }

    /** 巣負い猪: 蜂の雲が離れた相手を追って刺し、猪がダウンすると散る。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void hiveBoarSwarm(GameTestHelper helper) {
        HiveBoar b = helper.spawn(ModEntityTypes.HIVE_BOAR.get(), 4.5F, 2F, 2.5F);
        IronGolem g = golem(helper, 4.5, 10.5);
        force(helper, b, g, "swarm");
        boolean[] stung = {false};
        helper.succeedWhen(() -> {
            if (!stung[0] && g.hasEffect(ModEffects.POISON)) {
                stung[0] = true;
                T.check(b.swarming(), "雲が無いのに刺した");
                b.down();
            }
            if (!stung[0] || b.swarming()) throw new GameTestAssertException("蜂 " + stung[0] + " " + b.swarming());
        });
    }

    /** 湖氷狼: 滑った跡に氷が残り、踏んだ相手は鈍り、仲間は速くなる。坑灯狼: 叩きつけで燃え、そばの狼が速くなる。 */
    @GameTest(template = "empty", timeoutTicks = 160)
    public static void lakeWolfLeavesIce(GameTestHelper helper) {
        LakeWolf w = helper.spawn(ModEntityTypes.LAKE_WOLF.get(), 4.5F, 2F, 2.5F);
        IronGolem g = golem(helper, 4.5, 7.5);
        force(helper, w, g, "slide");
        helper.succeedWhen(() -> {
            if (w.ice() < 4 || g.getHealth() >= g.getMaxHealth() || !g.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) || !w.hasEffect(MobEffects.MOVEMENT_SPEED)) throw new GameTestAssertException("氷 " + w.ice() + " " + g.getHealth());
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void mineWolfLamp(GameTestHelper helper) {
        MmmoMob w = helper.spawn(ModEntityTypes.MINE_WOLF.get(), 4.5F, 2F, 4.5F), mate = helper.spawn(ModEntityTypes.FROST_WOLF.get(), 8.5F, 2F, 4.5F);
        mate.setNoAi(true);
        IronGolem g = golem(helper, 4.5, 7.5);
        force(helper, w, g, "lamp");
        helper.succeedWhen(() -> {
            if (!g.hasEffect(ModEffects.BURN) || !mate.hasEffect(MobEffects.MOVEMENT_SPEED)) throw new GameTestAssertException("坑灯 " + g.getHealth());
        });
    }

    /** 壺腕の盗賊: 砂の扇は離れた相手に当たり続けて足を鈍らせる。 */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void jarBanditBlast(GameTestHelper helper) {
        MmmoMob j = helper.spawn(ModEntityTypes.JAR_BANDIT.get(), 4.5F, 2F, 2.5F);
        IronGolem g = golem(helper, 4.5, 7.0);
        force(helper, j, g, "blast");
        helper.succeedWhen(() -> {
            if (g.getHealth() >= g.getMaxHealth() || !g.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) throw new GameTestAssertException("砂が当たらない");
        });
    }

    /** 砂時計の盗賊: 砂返しで、少し前の体力と場所へ戻る(仲間も)。怯むと止まる。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void hourglassRewinds(GameTestHelper helper) {
        MmmoMob h = helper.spawn(ModEntityTypes.HOURGLASS_BANDIT.get(), 3.5F, 2F, 3.5F), mate = helper.spawn(ModEntityTypes.BANDIT.get(), 5.5F, 2F, 3.5F);
        IronGolem g = golem(helper, 4.5, 10.5);
        mate.setNoAi(true);
        float[] full = new float[2];
        Vec3 from = h.position();
        helper.runAfterDelay(30, () -> {
            full[0] = h.getHealth();
            full[1] = mate.getHealth();
            T.check(full[0] == h.getMaxHealth(), "始めの体力");
            h.setHealth(full[0] * 0.3F);
            mate.setHealth(full[1] * 0.4F);
            h.teleportTo(h.getX(), h.getY(), h.getZ() + 4);
            h.forceTarget(g);
            T.check(h.moveGoal().force("rewind"), "砂返しが無い");
        });
        helper.runAfterDelay(70, () -> {
            T.near(h.getHealth(), full[0], 0.5, "体力が戻らない");
            T.near(mate.getHealth(), full[1], 0.5, "仲間の体力が戻らない");
            T.check(h.position().distanceTo(from) < 3, "場所が戻らない " + h.position().distanceTo(from));
            helper.succeed();
        });
    }

    /** 台地豺: 柱が離れた相手に当たり、正面の傷が下がり、仲間は裏へ回ろうとする。 */
    @GameTest(template = "empty", timeoutTicks = 160)
    public static void mesaJackalWall(GameTestHelper helper) {
        MesaJackal m = helper.spawn(ModEntityTypes.MESA_JACKAL.get(), 6.5F, 2F, 1.5F);
        CoinJackal mate = helper.spawn(ModEntityTypes.COIN_JACKAL.get(), 9.5F, 2F, 1.5F);
        IronGolem g = golem(helper, 6.5, 9.5);
        mate.setNoAi(true);
        helper.runAfterDelay(1, () -> mate.forceTarget(g));
        force(helper, m, g, "pillars");
        boolean[] flank = {false};
        helper.onEachTick(() -> flank[0] |= mate.holdSpot() != null && mate.holdSpot().z > g.getZ() + 1);
        helper.succeedWhen(() -> {
            if (g.getHealth() >= g.getMaxHealth()) throw new GameTestAssertException("柱が当たらない");
            if (!flank[0]) throw new GameTestAssertException("裏へ回らない");
        });
    }

    /** 雷管豺: 放電が当たる。2 匹を結ぶ線の間に立つと痺れ、片方が倒れると切れる。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void boltJackalsLink(GameTestHelper helper) {
        BoltJackal a = helper.spawn(ModEntityTypes.BOLT_JACKAL.get(), 1.5F, 2F, 6.5F), b = helper.spawn(ModEntityTypes.BOLT_JACKAL.get(), 11.5F, 2F, 6.5F);
        IronGolem g = golem(helper, 6.5, 6.5);
        b.setNoAi(true);
        helper.runAfterDelay(1, () -> b.forceTarget(g));
        force(helper, a, g, "link");
        boolean[] hit = {false};
        helper.succeedWhen(() -> {
            if (!hit[0] && a.linked() && b.linked() && g.getHealth() < g.getMaxHealth()) {
                hit[0] = true;
                b.discard();
            }
            if (!hit[0] || a.linked()) throw new GameTestAssertException("線 " + a.linked() + " " + b.linked() + " " + g.getHealth());
        });
    }
}
