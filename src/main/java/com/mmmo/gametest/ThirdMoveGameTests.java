package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTiming;
import com.mmmo.mob.ai.Pack;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 狩場の敵 32 種の 3 つ目の技(ai/ThirdMoves)と、群れの立ち位置(ai/Pack)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class ThirdMoveGameTests {

    /** 傷を与える 26 種と、相手を置く距離(止まっている相手には、どの技も当たる)。 */
    private static final Map<String, Object[]> HITS = new TreeMap<>(Map.ofEntries(
            e("ash_ifrit", "firerun", 5.1), e("bandit", "feint", 2.5), e("banshee", "haunt", 5), e("blizzard_harpy", "gale", 4), e("centaur_archer", "volley", 7), e("chest_mimic", "coins", 5),
            e("dryad", "bramble", 5), e("dust_wraith", "sandrun", 4.8), e("frost_giant", "avalanche", 6.6), e("frost_sprite", "petals", 3.5), e("frozen_keeper", "locked", 2.5), e("glass_golem", "shards", 4),
            e("lamia", "flurry", 3), e("lamp_djinn", "smoke", 5), e("mandragora", "dig", 4), e("meadow_slime", "hops", 4), e("mire_lich", "gravefire", 6), e("mire_troll", "mud", 5),
            e("obsidian_gargoyle", "statue", 2.5), e("peat_walker", "bog", 4), e("rime_elemental", "icerun", 4.5), e("rolling_stone", "bounce", 5), e("salt_scorpion", "burrow", 5),
            e("sapling_sentinel", "sweep", 2.5), e("spore_fungus", "bonk", 4), e("thorn_spider", "webbing", 5), e("wisp", "flicker", 5)));

    private static Map.Entry<String, Object[]> e(String id, String move, double d) {
        return Map.entry(id, new Object[] {move, d});
    }

    private static MmmoMob mob(GameTestHelper h, String id, double x, double z) {
        EntityType<?> t = BuiltInRegistries.ENTITY_TYPE.get(Mmmo.id(id));
        MmmoMob m = (MmmoMob) t.create(h.getLevel());
        var p = h.absoluteVec(new net.minecraft.world.phys.Vec3(x, 2, z));
        m.moveTo(p.x, p.y, p.z, 0F, 0F);
        m.setPersistenceRequired();
        h.getLevel().addFreshEntity(m);
        return m;
    }

    private static LivingEntity prey(GameTestHelper h, double x, double z) {
        LivingEntity g = h.spawnWithNoFreeWill(EntityType.IRON_GOLEM, (float) x, 2F, (float) z);
        g.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        g.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        g.setHealth(1000);
        return g;
    }

    /** 1 種ずつ技を出させ、止まっている相手に当たる。技の時刻の表・動きの長さも合う。 */
    @GameTest(template = "empty_wide", batch = "third_moves", timeoutTicks = 6000)
    public static void thirdMovesHit(GameTestHelper helper) {
        next(helper, List.copyOf(HITS.keySet()), 0, new java.util.ArrayList<>());
    }

    private static void next(GameTestHelper h, List<String> ids, int i, List<String> errs) {
        if (i >= ids.size()) {
            T.check(errs.isEmpty(), String.join(" / ", errs));
            h.succeed();
            return;
        }
        String id = ids.get(i), name = (String) HITS.get(id)[0];
        double d = (Double) HITS.get(id)[1];
        MmmoMob m = mob(h, id, 8.5, 6.5);
        LivingEntity g = prey(h, 8.5, 6.5 + d);
        m.setTarget(g);
        Move mv = m.moveGoal().moves().stream().filter(x -> x.id.equals(name)).findFirst().orElse(null);
        if (mv == null || !m.moveGoal().force(name)) {
            errs.add(id + " に技 " + name + " が無い");
            m.discard();
            g.discard();
            next(h, ids, i + 1, errs);
            return;
        }
        MoveTiming t = mv.baseTiming(m);
        var clip = T.resourceJson("/assets/mmmo/animations/entity/" + id + ".animation.json").getAsJsonObject().getAsJsonObject("animations").getAsJsonObject("animation." + id + "." + name);
        if (clip == null || Math.abs(clip.get("animation_length").getAsDouble() * 20 - t.total()) > 0.6) errs.add(id + " の動きの長さが技と違う");
        boolean[] ran = {false};
        int all = t.windup() + t.active() + 14;
        for (int k = 1; k < all; k++) h.runAfterDelay(k, () -> {
            ran[0] |= m.moveGoal().current() == mv;
            if (m.getTarget() != g) m.setTarget(g);
        });
        h.runAfterDelay(all, () -> {
            if (!ran[0]) errs.add(id + " が " + name + " を出さない");
            else if (g.getHealth() >= g.getMaxHealth()) errs.add(id + " の " + name + " が当たらない(距離 " + d + ")");
            m.discard();
            g.discard();
            next(h, ids, i + 1, errs);
        });
    }

    /** 呼び声は同じ種類の仲間を同じ相手へ向かわせて速める。癒やしは傷ついた味方を戻す。1 体だけの時は使わない。 */
    @GameTest(template = "empty_wide", batch = "third_moves", timeoutTicks = 200)
    public static void packCallsAndMends(GameTestHelper helper) {
        LivingEntity g = prey(helper, 8.5, 12.5);
        String[] cries = {"moss_wolf", "coin_jackal", "hollow_man", "flower_bee"};
        List<MmmoMob> all = new java.util.ArrayList<>();
        for (int i = 0; i < cries.length; i++) {
            MmmoMob a = mob(helper, cries[i], 2.5 + i * 3, 4.5), b = mob(helper, cries[i], 3.5 + i * 3, 3.5);
            Move cry = a.moveGoal().moves().stream().filter(x -> x.id.equals("cry")).findFirst().orElseThrow();
            T.check(a.moveGoal().moves().size() >= 3, cries[i] + " の技の数");
            a.setTarget(g);
            b.setNoAi(true);
            a.moveGoal().force(cry.id);
            all.add(a);
            all.add(b);
        }
        MmmoMob pixie = mob(helper, "flower_pixie", 12.5, 8.5), hurt = mob(helper, "meadow_slime", 13.5, 9.5);
        hurt.setNoAi(true);
        hurt.setHealth(hurt.getMaxHealth() * 0.3F);
        pixie.setTarget(g);
        pixie.moveGoal().force("mend");
        helper.runAfterDelay(60, () -> {
            for (int i = 0; i < cries.length; i++) {
                MmmoMob b = all.get(i * 2 + 1);
                T.check(b.getTarget() == g && b.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED), cries[i] + " の仲間が呼び声に応えない");
            }
            T.check(hurt.getHealth() > hurt.getMaxHealth() * 0.4F, "味方が癒えない " + hurt.getHealth());
            all.forEach(net.minecraft.world.entity.Entity::discard);
            pixie.discard();
            hurt.discard();
            helper.succeed();
        });
    }

    /** 群れの立ち位置: 囲む敵は相手のまわりへ散り、撃つ敵は扇に広がる。1 体だけの時は無い。 */
    @GameTest(template = "empty_wide", batch = "third_moves", timeoutTicks = 100)
    public static void packsSpread(GameTestHelper helper) {
        LivingEntity g = prey(helper, 8.5, 10.5);
        for (String id : List.of("moss_wolf", "wisp")) {
            MmmoMob a = mob(helper, id, 8.5, 4.5);
            a.setNoAi(true);
            a.setTarget(g);
            T.check(Pack.spot(a) == null, id + ": 1 体なのに形を取る");
            MmmoMob b = mob(helper, id, 9.5, 4.5), c = mob(helper, id, 7.5, 4.5);
            for (MmmoMob x : List.of(b, c)) {
                x.setNoAi(true);
                x.setTarget(g);
            }
            var s = List.of(Pack.spot(a), Pack.spot(b), Pack.spot(c));
            for (int i = 0; i < 3; i++) for (int j = 0; j < i; j++) T.check(s.get(i).distanceTo(s.get(j)) > 1.5, id + ": 立ち位置が重なる " + s.get(i).distanceTo(s.get(j)));
            for (MmmoMob x : List.of(a, b, c)) x.discard();
        }
        g.discard();
        helper.succeed();
    }
}
