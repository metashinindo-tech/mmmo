package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.mob.MmmoMob;
import com.mmmo.mob.ai.Move;
import com.mmmo.mob.ai.MoveTimings;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.kinds.FrostWolf;
import com.mmmo.mob.kinds.HunterCaptain;
import com.mmmo.mob.kinds.KeyHunter;
import com.mmmo.world.Continent;
import com.mmmo.world.DungeonDef;
import com.mmmo.world.Paths;
import com.mmmo.world.SpawnTable;
import com.mmmo.world.Spawner;
import com.mmmo.world.WorldLayout;
import com.mmmo.world.WorldShape;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** グラシエの敵(案 A「氷と封印」): 技が全部時刻の表にある、群れを呼ぶ。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class GlacierMobGameTests {

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void glacierMobMovesHaveTimings(GameTestHelper helper) {
        List<EntityType<? extends MmmoMob>> types = List.of(ModEntityTypes.FROST_WOLF.get(), ModEntityTypes.ICE_IBEX.get(), ModEntityTypes.SNOW_LEOPARD.get(), ModEntityTypes.FROST_SPRITE.get(), ModEntityTypes.FROZEN_KEEPER.get(), ModEntityTypes.KEY_HUNTER.get(), ModEntityTypes.ICE_APE.get(), ModEntityTypes.HUNTER_CAPTAIN.get());
        for (EntityType<? extends MmmoMob> t : types) {
            MmmoMob m = helper.spawnWithNoFreeWill(t, 2.5F, 2F, 2.5F);
            T.check(!m.moveGoal().moves().isEmpty(), m.kindId() + " に技が無い");
            for (Move mv : m.moveGoal().moves()) T.check(MoveTimings.of(m.kindId(), mv.anim(), null) != null, m.kindId() + " の " + mv.id + " の時刻が表に無い");
            m.discard();
        }
        helper.succeed();
    }

    /**
     * 狩場 12: 全部がグラシエの陸(中心と縁がグラシエ、8 割以上が海面より上)、拠点から離れ、近くのグラシエの転移地点から歩いて行ける。
     * 出現表があり、レベルはグラシエの幅(30〜40)の中で、西(カルムの側)の最初が Lv30、北西の最後が Lv40。氷の砦の波はグラシエの敵だけ。
     */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void glacieZonesFitTheLand(GameTestHelper helper) {
        T.check(WorldLayout.GLACIE_ZONES.size() == 12, "グラシエの狩場の数: " + WorldLayout.GLACIE_ZONES.size());
        int minLv = 99, maxLv = 0;
        for (WorldLayout.Zone z : WorldLayout.GLACIE_ZONES) {
            for (int[] d : new int[][] {{0, 0}, {z.radius(), 0}, {-z.radius(), 0}, {0, z.radius()}, {0, -z.radius()}})
                T.check(Continent.regionAt(z.x() + d[0], z.z() + d[1]) == Continent.Region.GLACIE, z.id() + " がグラシエの外: " + d[0] + ", " + d[1]);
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
            for (WorldLayout.Zone o : WorldLayout.ZONES)
                T.check(o == z || Math.hypot(o.x() - z.x(), o.z() - z.z()) > o.radius() + z.radius(), z.id() + " が狩場 " + o.id() + " に重なる");
            com.mmmo.world.TravelPoints.Point near = null;
            for (com.mmmo.world.TravelPoints.Point tp : com.mmmo.world.TravelPoints.PLAZAS)
                if (Continent.regionAt(tp.x(), tp.z()) == Continent.Region.GLACIE && (near == null || tp.dist(z.x(), z.z()) < near.dist(z.x(), z.z()))) near = tp;
            T.check(near != null, z.id() + " の近くに転移地点が無い");
            BlockPos from = new BlockPos(near.x(), near.y(), near.z() + 1);
            T.check(Paths.walk(from, z.x(), z.z(), 6) >= 0, near.id() + " から狩場 " + z.id() + " へ歩いて行けない");
            SpawnTable table = Spawner.LOADER.get(Mmmo.id(z.id()));
            T.check(table != null && !table.entries().isEmpty(), z.id() + " の出現表が無い");
            for (SpawnTable.Entry e : table.entries()) {
                minLv = Math.min(minLv, e.levelMin());
                maxLv = Math.max(maxLv, e.levelMax());
                T.check(e.levelMin() >= 30 && e.levelMax() <= 40, z.id() + " の " + e.mob() + " のレベルがグラシエの外");
            }
        }
        T.check(minLv == 30 && maxLv == 40, "グラシエの狩場のレベルの幅: " + minLv + "〜" + maxLv);
        int first = Spawner.LOADER.get(Mmmo.id(WorldLayout.GLACIE_ZONES.get(0).id())).entries().get(0).levelMin();
        int last = Spawner.LOADER.get(Mmmo.id(WorldLayout.GLACIE_ZONES.get(11).id())).entries().get(0).levelMax();
        T.check(first == 30 && last == 40, "西が Lv30、北西が Lv40: " + first + ", " + last);
        java.util.Set<String> glacie = java.util.Set.of("frost_wolf", "ice_ibex", "snow_leopard", "frost_sprite", "frozen_keeper", "key_hunter", "ice_ape",
                "hunter_captain", "ice_ape_king", "glacier_mammoth");   // 砦の主は氷背の大猿の王(2026-11-22。飛竜はレイドのボス)。中ボス 氷河担ぎの古象(2026-11-28。双つの巨き拳を置き換え)
        for (DungeonDef.Stage st : DungeonDef.iceFortress().stages())
            for (List<DungeonDef.Group> w : st.waves())
                for (DungeonDef.Group g : w) T.check(glacie.contains(g.mob().getPath()), "氷の砦の波にグラシエの外の敵: " + g.mob());
        helper.succeed();
    }

    /** 霜牙狼: 1 匹が打たれると、16 マス内の仲間が相手へ向かう。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void frostWolfCallsPack(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "frost_wolf");
        FrostWolf a = helper.spawnWithNoFreeWill(ModEntityTypes.FROST_WOLF.get(), 2.5F, 2F, 2.5F);
        FrostWolf b = helper.spawnWithNoFreeWill(ModEntityTypes.FROST_WOLF.get(), 6.5F, 2F, 6.5F);
        a.hurt(helper.getLevel().damageSources().playerAttack(p), 1F);
        T.check(b.getTarget() == p, "仲間が来ない");
        a.discard();
        b.discard();
        helper.succeed();
    }

    /** 鍵狩りの傭兵: 鎖の鉤は溜めの終わりに前の線の相手へ当たり、裂傷を付ける。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void keyHunterHookBleeds(GameTestHelper helper) {
        KeyHunter h = helper.spawn(ModEntityTypes.KEY_HUNTER.get(), 3.5F, 2F, 2.5F);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5F, 2F, 7.0F);
        float full = golem.getMaxHealth();
        helper.runAfterDelay(2, () -> {
            h.forceTarget(golem);
            h.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, golem.getEyePosition());
            T.check(h.moveGoal().force("hook"), "鎖の鉤が無い");
        });
        helper.succeedWhen(() -> {
            if (golem.getHealth() >= full) throw new GameTestAssertException("まだ鉤が当たらない");
            T.check(golem.hasEffect(ModEffects.BLEED), "鉤で裂傷が付かない");
        });
    }

    /** 傭兵の隊長: 笛を吹くと、範囲の中の相手を持たない傭兵が相手へ向かう(範囲の外は来ない)。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void captainCallsHunters(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "captain_call");
        HunterCaptain c = helper.spawnWithNoFreeWill(ModEntityTypes.HUNTER_CAPTAIN.get(), 2.5F, 2F, 2.5F);
        KeyHunter near = helper.spawnWithNoFreeWill(ModEntityTypes.KEY_HUNTER.get(), 6.5F, 2F, 6.5F);
        KeyHunter far = helper.spawnWithNoFreeWill(ModEntityTypes.KEY_HUNTER.get(), 2.5F, 2F, 2.5F + (float) HunterCaptain.CALL_RANGE + 6F);
        T.check(c.callHunters(p) == 1, "呼べた数");
        T.check(near.getTarget() == p, "近くの傭兵が来ない");
        T.check(far.getTarget() == null, "範囲の外の傭兵が来た");
        c.discard();
        near.discard();
        far.discard();
        helper.succeed();
    }
}
