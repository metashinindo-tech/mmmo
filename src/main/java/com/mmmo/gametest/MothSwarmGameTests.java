package com.mmmo.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.loot.BossCards;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.mob.kinds.MothSwarm;
import com.mmmo.world.MothNight;
import com.mmmo.world.WorldLayout;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 灯蛾の群れ(カルムの塩原の夜の主)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class MothSwarmGameTests {

    /** 技 19 種(大剣 6・獣 5・弓 5・短剣の群れ 3)+ 灯火の夜 + 咆哮、全部の時刻が表にある。カードの能力は攻撃と会心(超絶強化 2026-12-08)。 */
    @GameTest(template = "empty", batch = "moth_swarm")
    public static void mothSwarmMoves(GameTestHelper helper) {
        MothSwarm m = helper.spawnWithNoFreeWill(ModEntityTypes.MOTH_SWARM.get(), 4.5F, 2F, 4.5F);
        m.applyStats(true);
        T.check(m.moveGoal().moves().size() == 21, "技の数: " + m.moveGoal().moves().size());
        for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(MothSwarm.ID, mv.anim(), null) != null, mv.id + " の時刻が表に無い");
        T.check(BossCards.LINES.get(BossCards.MOTH) != null && BossCards.LINES.get(BossCards.MOTH).size() == 2, "カードの能力が無い");
        m.discard();
        helper.succeed();
    }

    /** 群れは打たれ強い(0.15 倍)。最大体力の 1 割ぶん打たれると散り、組み直しの間は女王が 2 倍で打てる。組み直し後は次の形。 */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "moth_swarm")
    public static void mothSwarmScattersAndReforms(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "moth_swarm_hit");
        DamageSource src = helper.getLevel().damageSources().playerAttack(p);
        MothSwarm m = helper.spawnWithNoFreeWill(ModEntityTypes.MOTH_SWARM.get(), 4.5F, 2F, 4.5F);
        m.setMobLevel(60);
        T.check(m.form() == MothSwarm.Form.SWORD && !m.reforming(), "最初が剣でない");
        T.near(loss(m, src, 4F), 4F * MothSwarm.SWARM_MULT, 4e-3, "群れの倍率");   // 1e-3 → 4e-3: ボスの体力 1.5 倍(2026-12-17)で体力の float の刻みが粗くなった
        T.check(!m.reforming(), "少しで散った");
        float need = m.getMaxHealth() * MothSwarm.SCATTER_AT;
        loss(m, src, need);
        T.check(m.reforming() && m.form() == MothSwarm.Form.BEAST && m.prevForm() == MothSwarm.Form.SWORD, "散って獣へ組み直さない");
        T.check(!m.canAct(), "組み直しの間に技が出せる");
        T.check("scatter".equals(m.loopOverride()), "組み直しの動きでない");
        T.near(loss(m, src, 4F), 4F * MothSwarm.QUEEN_MULT, 1e-3, "女王の倍率");
        helper.runAfterDelay(MothSwarm.REFORM_TICKS + 2, () -> {
            T.check(!m.reforming() && m.form() == MothSwarm.Form.BEAST, "組み直しが終わらない");
            T.check(m.getBbWidth() > MothSwarm.SWORD_W * m.getScale(), "獣の大きさでない: " + m.getBbWidth());
            m.scatter();
            T.check(m.form() == MothSwarm.Form.BOW, "獣の次が弓でない");
            T.check(MothSwarm.next(MothSwarm.Form.BOW) == MothSwarm.Form.DAGGERS, "弓の次が短剣の群れでない");
            T.check(MothSwarm.next(MothSwarm.Form.DAGGERS) == MothSwarm.Form.SWORD, "短剣の群れの次が大剣でない");
            m.discard();
            helper.succeed();
        });
    }

    /** 夜だけ・その夜に倒していない時・居ない時だけ現れる。塩原の中だけ。 */
    @GameTest(template = "empty", batch = "moth_swarm")
    public static void mothNightRules(GameTestHelper helper) {
        T.check(MothNight.canAppear(true, 5, -1, false), "夜に出ない");
        T.check(!MothNight.canAppear(false, 5, -1, false), "昼に出る");
        T.check(!MothNight.canAppear(true, 5, 5, false), "倒した夜にまた出る");
        T.check(MothNight.canAppear(true, 6, 5, false), "次の夜に出ない");
        T.check(!MothNight.canAppear(true, 5, -1, true), "二体目が出る");
        WorldLayout.Zone z = MothNight.zone();
        T.check(z != null, "塩原の狩場が無い");
        T.check(MothNight.inZone(z.x(), z.z()) && !MothNight.inZone(z.x() + z.radius() + 5, z.z()), "塩原の内外");
        helper.succeed();
    }

    /** 形の表: 4 形と散った球が蛾の数ぶんあり、面の向きも揃っている。短剣は 8 本。 */
    @GameTest(template = "empty", batch = "moth_swarm")
    public static void mothSwarmShapes(GameTestHelper helper) throws Exception {
        try (var in = MothSwarmGameTests.class.getResourceAsStream("/assets/mmmo/swarm/moth_swarm.json")) {
            T.check(in != null, "形の表が無い");
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            int n = o.getAsJsonArray("sword").size();
            for (String k : new String[] {"sword", "beast", "bow", "daggers", "scatter", "sword_n", "beast_n", "bow_n", "daggers_n", "scatter_n", "tags", "tags_bow", "tags_dagger"})
                T.check(o.getAsJsonArray(k).size() == n, k + " の数: " + o.getAsJsonArray(k).size() + " / " + n);
            T.check(n >= 300, "蛾が少ない: " + n);
            java.util.Set<Integer> knives = new java.util.HashSet<>();
            for (var e : o.getAsJsonArray("tags_dagger")) knives.add(e.getAsInt());
            T.check(knives.size() == 8, "短剣の数: " + knives.size());
        }
        helper.succeed();
    }

    /** 散ると鱗粉が弾けて近くの相手を打って遅くし、組み直しが終わると周りを押しのける(2026-12-08)。短剣の群れは大きい当たり判定。 */
    @GameTest(template = "empty", timeoutTicks = 320, batch = "moth_swarm")
    public static void mothSwarmScatterBlast(GameTestHelper helper) {
        MothSwarm m = helper.spawnWithNoFreeWill(ModEntityTypes.MOTH_SWARM.get(), 4.5F, 2F, 4.5F);
        m.setMobLevel(30);
        var p = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, 6.5F, 2F, 4.5F);   // 群れの相手になる(敵でない生き物)
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);   // 一撃で倒れないように
        p.setHealth(1000F);
        float hp = p.getHealth();
        m.scatter();
        T.check(p.getHealth() < hp, "散る時の鱗粉で打たれない");
        T.check(p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "散る時の鱗粉で遅くならない");
        helper.runAfterDelay(MothSwarm.REFORM_TICKS + 2, () -> {
            T.check(!m.reforming() && m.form() == MothSwarm.Form.BEAST, "組み直しが終わらない");
            p.discard();
            m.scatter();
            helper.runAfterDelay(MothSwarm.REFORM_TICKS + 2, () -> {
                m.scatter();
                helper.runAfterDelay(MothSwarm.REFORM_TICKS + 2, () -> {
                    T.check(m.form() == MothSwarm.Form.DAGGERS, "短剣の群れにならない: " + m.form());
                    T.check(m.getBbWidth() >= MothSwarm.DAGGERS_W * m.getScale() - 1e-3, "短剣の群れの大きさでない: " + m.getBbWidth());
                    m.discard();
                    helper.succeed();
                });
            });
        });
    }

    private static float loss(MmmoMob m, DamageSource s, float amount) {
        float before = m.getHealth();
        m.invulnerableTime = 0;
        m.hurt(s, amount);
        return before - m.getHealth();
    }

    /** 点検(2026-11-26): 戦いの途中でサーバーを止めて入り直しても 2 体にならない(読み込まれた 1 体目を今のとして覚え、後から読み込まれた方は消す)。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void mothSwarmLoadedOnce(GameTestHelper helper) {
        com.mmmo.world.MothNight.reset();
        WorldLayout.Zone z = com.mmmo.world.MothNight.zone();
        java.util.UUID a = java.util.UUID.randomUUID(), b = java.util.UUID.randomUUID();
        T.check(com.mmmo.world.MothNight.loaded(a, z.x(), z.z()), "1 体目が消えた");
        T.check(com.mmmo.world.MothNight.loaded(a, z.x(), z.z()), "同じのが消えた");
        T.check(!com.mmmo.world.MothNight.loaded(b, z.x(), z.z()), "2 体目が残った");
        T.check(com.mmmo.world.MothNight.loaded(b, z.x() + z.radius() + 50, z.z()), "場所の外のが消えた");
        com.mmmo.world.MothNight.reset();
        helper.succeed();
    }
}
