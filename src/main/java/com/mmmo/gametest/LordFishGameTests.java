package com.mmmo.gametest;

import com.google.gson.JsonObject;
import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.fishing.Fishing;
import com.mmmo.fishing.LordFish;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 主の魚(依頼者の決定 2026-12-13「五体自作」。fishing/LordFish)。
 * 型・品・札・重さと力の決まり(Hands-On Fishing の式)・地域の主の差し替え、掛かった時の技と後半への切り替え・蜃気楼の偽の魚影・外れた時の戻り。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LordFishGameTests {

    private LordFishGameTests() {}

    /** Hands-On の力(CatchRoll.power): 体長 6 以上は 6、ほかは重さで 1〜5。 */
    private static int power(double weight, double length) {
        if (length >= 6.0) return 6;
        return weight < 1.5 ? 1 : weight < 6 ? 2 : weight < 25 ? 3 : weight < 100 ? 4 : 5;
    }

    /** Hands-On の描く倍率(Catches.scale)。 */
    private static double scale(double w, double lo, double hi) {
        double m = Math.min(lo, hi * 0.5), share = (w - m) / (hi - m);
        return Math.max(0.6, share < 0.5 ? 0.6 + 0.4 * share * 2 : 1.0 + 0.8 * (share - 0.5) * 2);
    }

    @GameTest(template = "empty")
    public static void lordFishDataAndPower(GameTestHelper helper) {
        int[] want = {3, 4, 5, 5, 6};   // 案の表の力
        for (LordFish.Kind k : LordFish.Kind.values()) {
            var id = Mmmo.id(k.id);
            T.check(BuiltInRegistries.ENTITY_TYPE.containsKey(id) && BuiltInRegistries.ITEM.containsKey(id), k.id + " の実体か品が無い");
            T.check(Math.abs(ModEntityTypes.lordFish(k).getWidth() - k.width) < 1e-4, k.id + " の幅");
            T.check(new ItemStack(BuiltInRegistries.ITEM.get(id)).is(ItemTags.FISHES), k.id + " が魚の札に無い");
            T.check(("mmmo:" + k.id).equals(Fishing.region(k.region).lord()), k.region + " の主が " + k.id + " でない");
            T.check(LordFish.Kind.of(k.region) == k, k.region + " の型");
            JsonObject w = T.resourceJson("/data/mmmo/handson_fishing/fish/" + k.id + ".json").getAsJsonObject();
            double lo = w.get("min_weight").getAsDouble(), hi = w.get("max_weight").getAsDouble();
            int p0 = power(lo, scale(lo, lo, hi) * k.length()), p1 = power(hi, scale(hi, lo, hi) * k.length());
            T.check(p0 == want[k.ordinal()] && p1 == want[k.ordinal()], k.id + " の力 " + p0 + "〜" + p1 + "(" + want[k.ordinal()] + " のはず)");
            T.check(k.early.size() >= 2 && k.late != null && !k.early.contains(k.late), k.id + " の技");
        }
        // Hands-On の釣り人のレベルの壁(レベル 1〜2 は 15 未満、3〜4 は 40 未満が寄る)。リーフェはレベル 1 から、エルダは 3 から
        T.check(T.resourceJson("/data/mmmo/handson_fishing/fish/lord_moon_eye.json").getAsJsonObject().get("min_weight").getAsDouble() < 15, "リーフェの主が重すぎる");
        T.check(T.resourceJson("/data/mmmo/handson_fishing/fish/lord_moss_ancient.json").getAsJsonObject().get("min_weight").getAsDouble() < 40, "エルダの主が重すぎる");
        helper.succeed();
    }

    /** 試験の水槽(9 × 9、深さ 3)。水の真ん中(絶対座標)を返す。 */
    private static Vec3 pool(GameTestHelper helper) {
        for (int x = 0; x < 9; x++)
            for (int z = 0; z < 9; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                for (int y = 1; y <= 3; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.WATER);
            }
        return helper.absoluteVec(new Vec3(4.5, 1.2, 4.5));
    }

    private static LordFish spawn(GameTestHelper helper, LordFish.Kind k, Vec3 at) {
        ServerLevel sl = helper.getLevel();
        LordFish f = new LordFish(ModEntityTypes.lordFish(k), sl);
        f.moveTo(at.x, at.y, at.z, 0, 0);
        sl.addFreshEntity(f);
        return f;
    }

    /** 掛かると姿を見せて技を出し、40 秒で後半(後半の技)へ。外れると影に戻る。池の外で餌が無い時は Hands-On に探されない(NoAI)。 */
    @GameTest(template = "empty_wide", timeoutTicks = 400)
    public static void lordFishFightsWhenHeld(GameTestHelper helper) {
        Vec3 c = pool(helper);
        LordFish f = spawn(helper, LordFish.Kind.MOON_EYE, c);
        ServerPlayer p = T.fakePlayer(helper, "lord_fish");
        p.moveTo(c.x + 3, c.y + 2.5, c.z);
        p.setHealth(p.getMaxHealth());
        T.check(LordFish.bossCut(p) == 0, "竿が無いのに浮きの軽減");
        helper.runAfterDelay(5, () -> {
            T.check(f.isNoAi() && !f.baited() && !f.showing(), "餌が無いのに探される魚か、影でない");
            f.setAngler(p);
            f.getPersistentData().putBoolean(LordFish.HELD, true);   // Hands-On が掛けた印
            f.setNoAi(true);
        });
        helper.runAfterDelay(5 + LordFish.FIRST_AT + 30, () -> {
            T.check(f.fighting() && f.heldTicks() > LordFish.FIRST_AT, "掛かっても暴れない");
            T.check(f.skillsUsed() >= 1, "掛かっても技を出さない");
            T.check(!f.late(), "早すぎる後半");
            f.skipHeld(LordFish.LATE_AT - f.heldTicks() - 1);
        });
        helper.runAfterDelay(5 + LordFish.FIRST_AT + 40, () -> {
            T.check(f.late() && f.skillsUsed() >= 2, "40 秒で後半の技が出ない: " + f.skillsUsed());
            f.getPersistentData().remove(LordFish.HELD);   // 糸が切れた
        });
        helper.runAfterDelay(5 + LordFish.FIRST_AT + 40 + LordFish.BREACH_TICKS + 4, () -> {
            T.check(f.heldTicks() == 0 && !f.fighting() && !f.showing() && !f.dark(), "外れても戻らない");
            T.check(f.isAlive(), "外れたら消えた");
            f.discard();
            helper.succeed();
        });
    }

    /** 蜃気楼: 偽の魚影が 2 つ出て(Hands-On に探されない NoAI)、本物も影になる。時間で消える。 */
    @GameTest(template = "empty_wide", timeoutTicks = 400)
    public static void mirageMakesTwoDecoys(GameTestHelper helper) {
        Vec3 c = pool(helper);
        LordFish f = spawn(helper, LordFish.Kind.MOON_EYE, c);
        ServerPlayer p = T.fakePlayer(helper, "lord_mirage");
        p.moveTo(c.x + 3, c.y + 2.5, c.z);
        f.setAngler(p);
        f.getPersistentData().putBoolean(LordFish.HELD, true);
        helper.runAfterDelay(2, () -> f.use(helper.getLevel(), LordFish.Skill.MIRAGE, p));
        helper.runAfterDelay(2 + LordFish.Skill.MIRAGE.windup + 3, () -> {
            var decoys = helper.getLevel().getEntitiesOfClass(LordFish.class, f.getBoundingBox().inflate(16), LordFish::decoy);
            T.check(decoys.size() == 2, "偽の魚影の数: " + decoys.size());
            T.check(decoys.stream().allMatch(d -> d.isNoAi() && !d.showing()), "偽の魚影が探される魚か、姿を見せている");
            T.check(!f.showing(), "蜃気楼の間に本物が姿を見せている");
        });
        helper.runAfterDelay(2 + LordFish.Skill.MIRAGE.windup + LordFish.MIRAGE_TICKS + 10, () -> {
            T.check(helper.getLevel().getEntitiesOfClass(LordFish.class, f.getBoundingBox().inflate(16), LordFish::decoy).isEmpty(), "偽の魚影が消えない");
            T.check(f.showing(), "蜃気楼の後も影のまま");
            f.discard();
            helper.succeed();
        });
    }
}
