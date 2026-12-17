package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.economy.Inn;
import com.mmmo.economy.Money;
import com.mmmo.npc.NpcDef;
import com.mmmo.npc.NpcDefs;
import com.mmmo.world.Paths;
import com.mmmo.world.TravelPoints;
import com.mmmo.world.WorldShape;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 宿屋: 主人が宿の中に立ち、広場から歩いて行ける。泊まると全回復・復活の場所・寝不足が解ける。お金が無いと泊まれない。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class InnGameTests {

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void innkeepersStandInInns(GameTestHelper helper) {
        int n = 0;
        for (Map.Entry<ResourceLocation, NpcDef> e : NpcDefs.LOADER.all().entrySet()) {
            NpcDef d = e.getValue();
            if (!"inn".equals(d.role())) continue;
            n++;
            String id = e.getKey().getPath();
            T.check(WorldShape.open(d.x(), d.y(), d.z()), id + " の立つ所: " + d.x() + ", " + d.y() + ", " + d.z());
            boolean roof = false;
            for (int y = d.y() + 2; y <= d.y() + 12; y++) roof |= !WorldShape.blockAt(d.x(), y, d.z()).isAir();
            T.check(roof, id + " が屋根の下にいない");
            TravelPoints.Point near = null;
            for (TravelPoints.Point tp : TravelPoints.PLAZAS) if (near == null || tp.dist(d.x(), d.z()) < near.dist(d.x(), d.z())) near = tp;
            T.check(near != null && near.dist(d.x(), d.z()) < 150, id + " の近くに広場が無い");
            T.check(Paths.walk(new BlockPos(near.x(), near.y(), near.z() + 1), d.x(), d.z(), 2) >= 0, near.id() + " から " + id + " へ歩いて行けない");
        }
        T.check(n == 23, "宿屋の主人の数: " + n);
        helper.succeed();
    }

    /** 夜に宿へ泊まると朝になる(依頼者の指示 2026-11-17)。昼は時刻を進めない。時刻は同じ tick の中で元へ戻す(ほかのテストの時刻を変えない)。 */
    @GameTest(template = "empty")
    public static void innPassesNight(GameTestHelper helper) {
        T.check(Inn.isNight(13000) && Inn.isNight(Inn.DAY * 5 + 23000) && !Inn.isNight(6000) && !Inn.isNight(12000) && !Inn.isNight(Inn.NIGHT_END), "夜の時刻");
        T.check(Inn.morningAfter(13000) == Inn.DAY && Inn.morningAfter(Inn.DAY * 3 + 20000) == Inn.DAY * 4, "次の朝の時刻");
        T.check(Inn.needed(1, 100) == 1 && Inn.needed(3, 100) == 3 && Inn.needed(3, 50) == 2 && Inn.needed(0, 100) == 1, "要る人数");
        ServerPlayer p = T.fakePlayer(helper, "inn_night");
        p.setData(ModAttachments.INN, Inn.Data.NEW);
        Money.set(p, 1_000_000);
        net.minecraft.server.level.ServerLevel clock = helper.getLevel().getServer().overworld();
        var daylight = clock.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT);
        boolean cycle = daylight.get();
        long t0 = clock.getDayTime(), base = Math.floorDiv(t0, Inn.DAY) * Inn.DAY;
        daylight.set(true, helper.getLevel().getServer());
        clock.setDayTime(base + 6000);
        boolean day = Inn.rest(p, "hanna");
        long afterDay = clock.getDayTime();
        clock.setDayTime(base + 14000);
        boolean night = Inn.rest(p, "hanna");
        long afterNight = clock.getDayTime();
        // 時間の流れを止めてある時は進めない
        daylight.set(false, helper.getLevel().getServer());
        clock.setDayTime(base + 14000);
        Inn.rest(p, "hanna");
        long frozen = clock.getDayTime();
        daylight.set(cycle, helper.getLevel().getServer());
        clock.setDayTime(t0);
        p.setData(ModAttachments.INN, Inn.Data.NEW);
        T.check(day && afterDay == base + 6000, "昼に泊まって時刻が動いた");
        T.check(night && afterNight == base + Inn.DAY, "夜に泊まっても朝にならない: " + (afterNight - base));
        T.check(frozen == base + 14000, "時間を止めてあるのに朝になった");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void innRestsAndSetsRespawn(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "inn_guest");
        p.setData(ModAttachments.INN, Inn.Data.NEW);
        p.removeEffect(ModEffects.SLEEPY);
        Money.set(p, 0);
        T.check(!Inn.rest(p, "hanna") && Inn.respawnPos(p) == null, "お金が無いのに泊まれた");
        T.check(!Inn.rest(p, "garou"), "宿屋でない人に泊まれた");
        // 起きていると寝不足(移動と攻撃が下がる)
        Inn.tick(p, Inn.AWAKE_LIMIT - 1);
        T.check(!p.hasEffect(ModEffects.SLEEPY), "早く寝不足になった");
        double speed = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        Inn.tick(p, 1);
        T.check(p.hasEffect(ModEffects.SLEEPY), "寝不足にならない");
        T.near(p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED), speed * 0.9, 1e-6, "寝不足の移動の速さ");
        // 泊まる: 全回復・復活の場所・寝不足が解ける
        Money.set(p, 1_000_000);
        p.setHealth(1F);
        // 夜だと朝になるので、ここでは昼にしておき、終わったら時刻を戻す(ほかのテストの時刻を変えない)
        net.minecraft.server.level.ServerLevel clock = helper.getLevel().getServer().overworld();
        long t0 = clock.getDayTime();
        clock.setDayTime(Math.floorDiv(t0, Inn.DAY) * Inn.DAY + 6000);
        boolean rested = Inn.rest(p, "hanna");
        clock.setDayTime(t0);
        T.check(rested, "泊まれない");
        T.check(p.getHealth() == p.getMaxHealth(), "体力が戻らない");
        T.check(!p.hasEffect(ModEffects.SLEEPY) && Inn.get(p).awake() == 0, "寝不足が解けない");
        T.check(Money.get(p) == 1_000_000 - Inn.fee(com.mmmo.playerclass.Progression.get(p).level()), "部屋代");
        NpcDef m = NpcDefs.LOADER.get(Mmmo.id("hanna"));
        T.check(new BlockPos(m.x(), m.y(), m.z()).equals(Inn.respawnPos(p)), "復活の場所が宿でない: " + Inn.respawnPos(p));
        Inn.tick(p, 20);
        T.check(!p.hasEffect(ModEffects.SLEEPY), "休んだのに寝不足");
        p.setData(ModAttachments.INN, Inn.Data.NEW);
        helper.succeed();
    }

    /** 不動産屋: 1 人 1 軒、売れた家は買えない、扉は持ち主だけ、家の中で休むとそこで復活、手放すと半額が戻る。 */
    @GameTest(template = "empty")
    public static void estateBuyLockAndHome(GameTestHelper helper) {
        ServerPlayer a = T.fakePlayer(helper, "estate_a"), b = T.fakePlayer(helper, "estate_b");
        var owners = com.mmmo.economy.Estate.owners(helper.getLevel().getServer());
        owners.owner().clear();
        for (ServerPlayer p : new ServerPlayer[] {a, b}) {
            p.setData(ModAttachments.INN, Inn.Data.NEW);
            Money.set(p, 0);
        }
        com.mmmo.economy.Estate.House manor = com.mmmo.economy.Estate.house("manor"), villa = com.mmmo.economy.Estate.house("villa");
        T.check(com.mmmo.economy.Estate.buy(a, manor) == com.mmmo.economy.Estate.Result.POOR, "お金が無いのに買えた");
        Money.set(a, 10_000_000);
        Money.set(b, 10_000_000);
        T.check(com.mmmo.economy.Estate.buy(a, manor) == com.mmmo.economy.Estate.Result.OK && Money.get(a) == 10_000_000 - com.mmmo.economy.Estate.price(manor), "買えない");
        T.check(com.mmmo.economy.Estate.buy(a, villa) == com.mmmo.economy.Estate.Result.HAS_HOUSE, "2 軒買えた");
        T.check(com.mmmo.economy.Estate.buy(b, manor) == com.mmmo.economy.Estate.Result.SOLD, "売れた家を買えた");
        // 扉: 家の中の扉は持ち主だけ。家の外は誰でも
        int cx = com.mmmo.world.WorldLayout.TOWN.x(), cz = com.mmmo.world.WorldLayout.TOWN.z(), g = com.mmmo.world.WorldLayout.TOWN.y();
        BlockPos door = new BlockPos(manor.x0(), g + 1, manor.z1());
        T.check(com.mmmo.economy.Estate.canOpen(a, door) && !com.mmmo.economy.Estate.canOpen(b, door), "扉の鍵");
        T.check(com.mmmo.economy.Estate.canOpen(b, new BlockPos(cx, g + 1, cz)), "町の扉が開かない");
        BlockPos forSale = new BlockPos(villa.x0() + 2, g + 1, villa.z0() + 2);
        T.check(!com.mmmo.economy.Estate.canOpen(a, forSale), "売り家の扉が開く");
        // 家で休む → そこで復活
        a.moveTo((manor.x0() + manor.x1()) / 2.0, g + 1, (manor.z0() + manor.z1()) / 2.0);
        T.check(com.mmmo.economy.Estate.atHome(a) && Inn.restHome(a), "家で休めない");
        T.check(a.blockPosition().equals(Inn.respawnPos(a)), "家で復活しない: " + Inn.respawnPos(a));
        b.moveTo(a.getX(), a.getY(), a.getZ());
        T.check(!Inn.restHome(b), "人の家で休めた");
        // 手放す: 半額が戻り、家で復活しなくなる
        long before = Money.get(a);
        T.check(com.mmmo.economy.Estate.sell(a) == com.mmmo.economy.Estate.Result.OK && Money.get(a) == before + Math.round(com.mmmo.economy.Estate.price(manor) * com.mmmo.economy.Estate.REFUND), "手放せない");
        T.check(Inn.respawnPos(a) == null && com.mmmo.economy.Estate.homeOf(a) == null, "手放しても家が残る");
        T.check(com.mmmo.economy.Estate.buy(b, manor) == com.mmmo.economy.Estate.Result.OK, "手放した家を買えない");
        owners.owner().clear();
        helper.succeed();
    }

    /** わが家(休む・倉庫)は武器などを持っていても開く。置ける物(ブロック)を持っている時だけ置く方を優先(依頼者の指示 2026-11-27)。 */
    @GameTest(template = "empty")
    public static void homeMenuWhileHolding(GameTestHelper helper) {
        T.check(com.mmmo.economy.Estate.opensHome(net.minecraft.world.item.ItemStack.EMPTY), "手が空で開かない");
        T.check(com.mmmo.economy.Estate.opensHome(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD)), "剣を持っていると開かない");
        T.check(com.mmmo.economy.Estate.opensHome(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD)), "食べ物を持っていると開かない");
        T.check(!com.mmmo.economy.Estate.opensHome(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS)), "ブロックを持っていても開いた(置けない)");
        helper.succeed();
    }

    /** 家の中をいじる(依頼者の決定 2026-11-16): 部屋の範囲(外壁・1 階の床・屋根裏から上は除く)、招いた人は扉だけ開けられる、手放すと招いた人も外れる、家具屋の値段と数。 */
    @GameTest(template = "empty")
    public static void estateRoomsAndGuests(GameTestHelper helper) {
        ServerPlayer a = T.fakePlayer(helper, "home_a"), b = T.fakePlayer(helper, "home_b"), c = T.fakePlayer(helper, "home_c");
        var owners = com.mmmo.economy.Estate.owners(helper.getLevel().getServer());
        owners.owner().clear();
        com.mmmo.economy.Estate.House brick = com.mmmo.economy.Estate.house("brick");
        Money.set(a, 10_000_000);
        T.check(com.mmmo.economy.Estate.buy(a, brick) == com.mmmo.economy.Estate.Result.OK, "買えない");
        int cx = com.mmmo.world.WorldLayout.TOWN.x(), cz = com.mmmo.world.WorldLayout.TOWN.z(), g = com.mmmo.world.WorldLayout.TOWN.y();
        int mu = (brick.x0() + brick.x1()) / 2 - cx, mv = (brick.z0() + brick.z1()) / 2 - cz;
        T.check(brick.roomBox(new BlockPos(cx + mu, g + 1, cz + mv)), "部屋の中が範囲外");
        T.check(!brick.roomBox(new BlockPos(brick.x0(), g + 2, cz + mv)) && !brick.roomBox(new BlockPos(cx + mu, g + 2, brick.z1())), "外壁をいじれる");
        T.check(!brick.roomBox(new BlockPos(cx + mu, g, cz + mv)) && !brick.roomBox(new BlockPos(cx + mu, brick.topY(), cz + mv)), "床か屋根裏をいじれる");
        // 招く: 招いた人は扉を開けられるが、いじれない。招いていない人は開けられない
        BlockPos door = new BlockPos(brick.x0() + 1, g + 1, brick.z0() + 1);
        T.check(!com.mmmo.economy.Estate.canOpen(b, door), "招く前に開いた");
        b.moveTo(a.getX() + 1, a.getY(), a.getZ());
        c.moveTo(a.getX() + 40, a.getY(), a.getZ());
        T.check(com.mmmo.economy.Estate.invite(a, b) == com.mmmo.economy.Estate.Result.OK, "招けない");
        T.check(com.mmmo.economy.Estate.canOpen(b, door) && !com.mmmo.economy.Estate.canOpen(c, door), "招いた人の扉");
        T.check(!com.mmmo.economy.Estate.canEdit(b, new BlockPos(cx + mu, g + 1, cz + mv)), "招いた人がいじれる");
        // 手放すと招いた人も外れる
        com.mmmo.economy.Estate.sell(a);
        T.check(owners.guests("brick").isEmpty() && !com.mmmo.economy.Estate.canOpen(b, door), "手放しても招いた人が残る");
        // 家具屋: 建材は 16 個、家具は 1 個。値段は段に比例
        var build = com.mmmo.economy.Shops.def(com.mmmo.Mmmo.id("house_build"));
        var wood = com.mmmo.economy.Shops.def(com.mmmo.Mmmo.id("house_wood_oak"));
        T.check(build != null && wood != null, "家具屋が無い");
        var plank = build.items().get(0);
        T.check(com.mmmo.economy.ShopDef.goods(plank.item(), plank.level(), "", "").getCount() == com.mmmo.economy.ShopDef.Entry.BULK, "建材の数");
        var bed = wood.items().stream().filter(e -> e.item().getPath().endsWith("fancy_bed")).findFirst().orElseThrow();
        T.check(com.mmmo.economy.ShopDef.goods(bed.item(), bed.level(), "", "").getCount() == 1, "家具の数");
        T.check(com.mmmo.economy.Shops.price(com.mmmo.core.balance.Baseline.data(), bed) == com.mmmo.core.balance.Baseline.decorPrice(com.mmmo.core.balance.Baseline.data(), 5), "家具の値段");
        owners.owner().clear();
        helper.succeed();
    }

    /** 大都市の売り家(依頼者の決定 2026-11-16: 今ある家を各大都市 3 軒): 数、床が扉から見つかる、中に立てる所がある、NPC が居ない、値段は町より高い。 */
    @GameTest(template = "empty")
    public static void cityHousesForSale(GameTestHelper helper) {
        var houses = com.mmmo.economy.Estate.houses();
        for (String city : com.mmmo.economy.CityHouses.CITIES) {
            var list = houses.stream().filter(h -> h.city().equals(city)).toList();
            T.check(list.size() == com.mmmo.economy.CityHouses.PER_CITY, city + " の売り家の数: " + list.size());
            for (var h : list) {
                int f = com.mmmo.economy.Estate.floorOf(h);
                T.check(f != com.mmmo.economy.Estate.House.UNKNOWN, h.id() + " の扉が見つからない");
                boolean stand = false;
                for (int x = h.x0() + 1; x < h.x1() && !stand; x++) for (int z = h.z0() + 1; z < h.z1() && !stand; z++)
                    stand = com.mmmo.world.WorldShape.blockAt(x, f, z).isAir() && com.mmmo.world.WorldShape.blockAt(x, f + 1, z).isAir() && !com.mmmo.world.WorldShape.blockAt(x, f - 1, z).isAir();
                T.check(stand, h.id() + " の中に立てる所が無い");
                for (var n : com.mmmo.npc.NpcDefs.LOADER.all().values()) T.check(!(n.x() >= h.x0() && n.x() <= h.x1() && n.z() >= h.z0() && n.z() <= h.z1()), h.id() + " に NPC が居る");
                T.check(com.mmmo.economy.Estate.price(h) >= com.mmmo.economy.Estate.price(com.mmmo.economy.Estate.house("brick")), h.id() + " が安すぎる");
            }
        }
        helper.succeed();
    }

    /** 外壁の見分け: 家の範囲の縁の内側の壁でも、空気だけで外へ抜ける面があれば外壁(壊せない)。中の柱は外壁でない。 */
    @GameTest(template = "empty")
    public static void outerWallDetected(GameTestHelper helper) {
        BlockPos o = helper.absolutePos(new BlockPos(0, 1, 0));
        var h = new com.mmmo.economy.Estate.House("t", "t", o.getX(), o.getZ(), o.getX() + 8, o.getZ() + 8, 1, o.getY(), o.getY(), o.getY() + 5);
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        // 縁の壁(東の縁の 1 か所だけ開いている)と、縁の 1 つ内側に置いた壁、真ん中の柱
        for (int k = 0; k <= 8; k++) {
            helper.setBlock(new BlockPos(k, 1, 0), stone);
            helper.setBlock(new BlockPos(k, 1, 8), stone);
            helper.setBlock(new BlockPos(0, 1, k), stone);
            if (k != 4) helper.setBlock(new BlockPos(8, 1, k), stone);
        }
        helper.setBlock(new BlockPos(4, 1, 4), stone);
        helper.setBlock(new BlockPos(6, 1, 4), stone);
        var level = helper.getLevel();
        T.check(com.mmmo.economy.Estate.outerWall(level, h, helper.absolutePos(new BlockPos(6, 1, 4))), "開いた所から外へ抜ける壁が外壁にならない");
        helper.setBlock(new BlockPos(8, 1, 4), stone);
        T.check(!com.mmmo.economy.Estate.outerWall(level, h, helper.absolutePos(new BlockPos(6, 1, 4))), "閉じた家の中の壁が外壁になった");
        T.check(!com.mmmo.economy.Estate.outerWall(level, h, helper.absolutePos(new BlockPos(4, 1, 4))), "真ん中の柱が外壁になった");
        helper.succeed();
    }

    /** 家で休んだ記録("home:x,y,z")のまま死んでも落ちない(2026-11-22 の落ちた報告: 宿屋の主人を探す所で名前に使えない文字)。 */
    @GameTest(template = "empty")
    public static void homeRespawnDoesNotCrash(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer p = T.fakePlayer(helper, "inn_home");
        p.setData(com.mmmo.core.registry.ModAttachments.INN, new com.mmmo.economy.Inn.Data(com.mmmo.economy.Inn.HOME + "-10,71,468", 0));
        T.check(com.mmmo.economy.Inn.respawnYaw(p) == 180F, "家の記録で向きが変わる");
        com.mmmo.economy.Inn.respawnPos(p);
        p.setData(com.mmmo.core.registry.ModAttachments.INN, new com.mmmo.economy.Inn.Data("", 0));
        helper.succeed();
    }
}
