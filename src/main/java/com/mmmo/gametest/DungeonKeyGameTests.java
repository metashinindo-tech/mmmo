package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModItems;
import com.mmmo.npc.NpcDef;
import com.mmmo.npc.NpcDefs;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.Progression;
import com.mmmo.world.DungeonKeys;
import com.mmmo.world.DungeonSite;
import com.mmmo.world.Dungeons;
import com.mmmo.world.WorldShape;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ダンジョンの鍵と主の証(依頼者の指示 2026-11-15): 鍵が無いと入れない、1 本で仲間も入れる、入口の近くの敵が落とす、証は交換屋で換える。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class DungeonKeyGameTests {

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void dungeonKeysAndTokens(GameTestHelper helper) {
        T.check(DungeonKeys.IDS.size() == Dungeons.ALL.size(), "鍵の数とダンジョンの数");
        for (DungeonSite s : Dungeons.ALL) {
            T.check(DungeonKeys.IDS.contains(s.id()), s.id() + " の鍵が無い");
            BlockPos e = s.entranceTop();
            T.check(s.id().equals(DungeonKeys.nearDungeon(e.getX() + 20, e.getZ() + 20)), s.id() + " の近くで鍵が落ちない");
        }
        T.check(DungeonKeys.nearDungeon(0, 420) == null, "最初の町で鍵が落ちる");
        // 落とす割合: ダンジョンの中の敵は落とさない、ボスは必ず
        BlockPos g = Dungeons.GALE_CAVE.entranceTop();
        T.check(DungeonKeys.keyDrop(MobRole.MINION, g.getX() + 10, g.getZ() + 10, true, RandomSource.create(1)).isEmpty(), "中の敵が鍵を落とす");
        T.check(DungeonKeys.keyDrop(MobRole.BOSS, g.getX() + 10, g.getZ() + 10, false, RandomSource.create(1)).is(DungeonKeys.key("gale_cave")), "ボスが鍵を落とさない");
        // 入る: 鍵が無いと入れない。1 本使うと本人(と仲間)が許される
        ServerPlayer p = T.fakePlayer(helper, "key_holder");
        p.getInventory().clearContent();
        Set<UUID> allowed = new HashSet<>();
        T.check(!DungeonKeys.admit(p, Dungeons.GALE_CAVE, allowed), "鍵なしで入れた");
        p.getInventory().add(new ItemStack(DungeonKeys.key("gale_cave"), 2));
        T.check(DungeonKeys.admit(p, Dungeons.GALE_CAVE, allowed) && allowed.contains(p.getUUID()) && p.getInventory().countItem(DungeonKeys.key("gale_cave")) == 1, "鍵を 1 本使って入れない");
        T.check(DungeonKeys.admit(p, Dungeons.GALE_CAVE, allowed) && p.getInventory().countItem(DungeonKeys.key("gale_cave")) == 1, "許された人がもう 1 本使った");
        T.check(!DungeonKeys.admit(p, Dungeons.ROOT_HOLLOW, new HashSet<>()), "別のダンジョンの鍵で入れた");
        // 交換: 証が足りないと換えられない。足りれば証を使って品を渡す
        Progression.assignClass(p, ClassDefs.KNIGHT);
        p.getInventory().clearContent();
        T.check(!DungeonKeys.trade(p, "gale_cave", DungeonKeys.Offer.WEAPON), "証なしで換えられた");
        int w = DungeonKeys.Offer.WEAPON.cost, st = DungeonKeys.Offer.STONES.cost;
        p.getInventory().add(new ItemStack(DungeonKeys.token("gale_cave"), w + st));
        T.check(DungeonKeys.trade(p, "gale_cave", DungeonKeys.Offer.WEAPON) && p.getInventory().countItem(DungeonKeys.token("gale_cave")) == st, "証 " + w + " で武器に換えられない");
        T.check(DungeonKeys.trade(p, "gale_cave", DungeonKeys.Offer.STONES) && p.getInventory().countItem(ModItems.ENHANCE_STONE.get()) == 5, "証 " + st + " で強化石に換えられない");
        // 交換屋は入口の近くの立てる所に居る
        int traders = 0;
        for (var en : NpcDefs.LOADER.all().entrySet()) {
            NpcDef d = en.getValue();
            if (!"exchange".equals(d.role())) continue;
            traders++;
            T.check(WorldShape.open(d.x(), d.y(), d.z()), en.getKey().getPath() + " の立つ所が塞がっている: " + d.x() + ", " + d.y() + ", " + d.z());
            boolean near = false;
            for (DungeonSite s : Dungeons.ALL) near |= Math.hypot(s.entranceTop().getX() - d.x(), s.entranceTop().getZ() - d.z()) < 16;
            T.check(near, en.getKey().getPath() + " が入口から遠い");
        }
        T.check(traders == Dungeons.ALL.size(), "交換屋の数: " + traders);
        p.getInventory().clearContent();
        helper.succeed();
    }

    /** 再挑戦の待ち時間は 10 分 = 12000 tick(依頼者の指示 2026-11-27。前は 20 分)。死者の都と浮き島の回廊は待ち時間なし(依頼者の決定 2026-12-09)。 */
    @GameTest(template = "empty")
    public static void dungeonCooldownTenMinutes(GameTestHelper helper) {
        for (var site : Dungeons.ALL) {
            boolean free = site == Dungeons.DEAD_CITY || site == Dungeons.SKY_ISLES;
            T.check(site.def().cooldownTicks() == (free ? 0 : 12000), "待ち時間が違う: " + site.id() + " " + site.def().cooldownTicks());
        }
        helper.succeed();
    }

    /** 再挑戦の待ち時間の中は、鍵を使わずに入口で止める(2026-11-22。前は鍵を 1 本使ってから止めていた)。待ち時間が過ぎれば鍵を使って入れる。 */
    @GameTest(template = "empty")
    public static void dungeonCooldownKeepsKey(GameTestHelper helper) {
        var level = helper.getLevel();
        var site = Dungeons.GALE_CAVE;
        ServerPlayer p = T.fakePlayer(helper, "key_cooldown");
        p.getInventory().clearContent();
        p.getInventory().add(new ItemStack(DungeonKeys.key("gale_cave"), 1));
        com.mmmo.world.DungeonRun.reset(level, site);
        long now = level.getServer().overworld().getGameTime();
        com.mmmo.world.DungeonRecords.get(level.getServer()).setReadyAt(site.id(), p.getUUID(), now + 6000);
        // 中の場所(入口の通路の下)
        int[] in = null;
        BlockPos e = site.entranceTop();
        for (int dz = -40; dz <= 0 && in == null; dz++) for (int y = e.getY() - 40; y < e.getY() && in == null; y++) if (site.inside(e.getX(), y, e.getZ() + dz)) in = new int[] {e.getX(), y, e.getZ() + dz};
        T.check(in != null, "中の場所が見つからない");
        p.setPos(in[0] + 0.5, in[1], in[2] + 0.5);
        com.mmmo.world.DungeonRun.tick(level, java.util.List.of(p), site);
        T.check(p.getInventory().countItem(DungeonKeys.key("gale_cave")) == 1, "待ち時間の中で鍵を使った");
        // (模擬のプレイヤーは teleportTo で動かないので、入口へ戻したかは確かめない)
        com.mmmo.world.DungeonRecords.get(level.getServer()).setReadyAt(site.id(), p.getUUID(), 0);
        p.setPos(in[0] + 0.5, in[1], in[2] + 0.5);
        com.mmmo.world.DungeonRun.tick(level, java.util.List.of(p), site);
        T.check(p.getInventory().countItem(DungeonKeys.key("gale_cave")) == 0, "待ち時間の後に鍵で入れない");
        com.mmmo.world.DungeonRun.reset(level, site);
        p.getInventory().clearContent();
        helper.succeed();
    }

    /** 交換屋は村人の取引画面: 5 種の武器(自分のクラスが先頭)・防具 4・装飾品 3(証 35)・カード・強化石・レアの装飾品 3(レベル − 8)・ジェム 5。鍵は無い(2026-11-24)。換えると装備を引き直す(2026-11-23)。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void dungeonTradeOffers(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "trader");
        com.mmmo.playerclass.Progression.assignClass(p, com.mmmo.playerclass.ClassDefs.ARCHER);
        com.mmmo.world.DungeonSite site = com.mmmo.world.Dungeons.byId("gale_cave");
        com.mmmo.world.DungeonTrade t = new com.mmmo.world.DungeonTrade(p, site);
        net.minecraft.world.item.trading.MerchantOffers o = t.offers();
        T.check(o.size() == 17, "品の数: " + o.size());   // ジェム 5 つを外した(2026-11-28)
        int lv = Math.max(1, site.def().rewardLevel() + com.mmmo.world.DungeonTrade.GEAR_LEVEL_UP);   // 装備のレベル(2026-11-27 に + 2 → − 3)
        T.check(com.mmmo.world.DungeonTrade.GEAR_LEVEL_UP < 0, "ダンジョンの装備が弱くなっていない");
        net.minecraft.world.item.ItemStack ring = o.get(14).getResult();
        T.check(ring.is(ModItems.RING.get()) && o.get(14).getCostA().getCount() == com.mmmo.world.DungeonTrade.RARE_ACCESSORY_COST, "レアの装飾品が無い");
        com.mmmo.loot.GearData gd = ring.get(com.mmmo.core.registry.ModDataComponents.GEAR);
        T.check(gd != null && gd.rarity() == com.mmmo.core.balance.GearRarity.RARE && gd.level() == Math.max(1, lv - com.mmmo.world.DungeonTrade.RARE_ACCESSORY_DOWN), "レアの装飾品のレベルとレア度: " + gd);
        T.check(o.get(0).getResult().is(ModItems.BOW.get()) && o.get(0).getCostA().is(DungeonKeys.token("gale_cave")) && o.get(0).getCostA().getCount() == DungeonKeys.Offer.WEAPON.cost, "先頭が自分の武器でない");
        T.check(String.valueOf(o.get(0).getResult().get(net.minecraft.core.component.DataComponents.ITEM_NAME)).contains("reward.mmmo.gale_cave.bow"), "武器の名前");
        for (var of : o) T.check(!of.getResult().is(DungeonKeys.key("gale_cave")), "鍵がある");
        T.check(o.get(9).getResult().is(ModItems.RING.get()) && o.get(9).getCostA().getCount() == 35 && com.mmmo.world.DungeonTrade.ACCESSORY_COST == 35, "装飾品の証が 35 でない");
        net.minecraft.world.item.trading.MerchantOffer first = o.get(0);
        t.notifyTrade(first);
        T.check(t.offers().get(0) != first && t.offers().get(0).getResult().is(ModItems.BOW.get()), "換えた後に引き直さない");
        // 見た目(2026-11-26): ダンジョンごとの見た目が武器・防具に付く(装飾品には付けない)。すべてのダンジョンに当てた(上へ登る 5 か所は 2026-11-29)
        T.check("sample_gale".equals(com.mmmo.loot.GearLooks.of(o.get(0).getResult())), "風穴の武器の見た目");
        for (var ds : com.mmmo.world.Dungeons.ALL) {
            String look = com.mmmo.world.DungeonTrade.LOOKS.get(ds.id());
            T.check(look != null && com.mmmo.loot.GearLooks.known(look), "見た目の無いダンジョンがある: " + ds.id());
        }
        com.mmmo.world.DungeonTrade sky = new com.mmmo.world.DungeonTrade(p, com.mmmo.world.Dungeons.byId("sky_isles"));
        T.check("sample_warden".equals(com.mmmo.loot.GearLooks.of(sky.offers().get(0).getResult())), "浮き島の武器の見た目");
        com.mmmo.world.DungeonTrade m = new com.mmmo.world.DungeonTrade(p, com.mmmo.world.Dungeons.byId("bergholm_mine"));
        for (int i = 0; i < 9; i++) T.check("sample_amethyst".equals(com.mmmo.loot.GearLooks.of(m.offers().get(i).getResult())), "廃坑の武器・防具の見た目: " + i);
        T.check(com.mmmo.loot.GearLooks.of(m.offers().get(9).getResult()) == null, "装飾品に見た目が付いた");
        helper.succeed();
    }

    /** 速さの報酬(2026-11-23): 金 = 目安以内で主の証 3 倍、銀 2 倍、銅はそのまま。1 回の踏破に 1 人 1 回。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void dungeonPaceReward(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "pacer");
        p.getInventory().clearContent();
        com.mmmo.world.DungeonSite site = com.mmmo.world.Dungeons.byId("gale_cave");
        var def = site.def();
        int par = com.mmmo.world.DungeonRun.parTicks(def);
        T.check(com.mmmo.world.DungeonRun.pace(def, par) == com.mmmo.world.DungeonRun.Pace.GOLD
                && com.mmmo.world.DungeonRun.pace(def, par + 1) == com.mmmo.world.DungeonRun.Pace.SILVER
                && com.mmmo.world.DungeonRun.pace(def, (long) (par * com.mmmo.world.DungeonRun.PACE_SILVER) + 1) == com.mmmo.world.DungeonRun.Pace.BRONZE, "速さの段");
        T.check(com.mmmo.world.DungeonRun.Pace.GOLD.mult == 3, "金が 3 倍でない");
        var level = helper.getLevel();
        com.mmmo.world.DungeonRun.reset(level, site);
        var run = com.mmmo.world.DungeonRun.run(level, site);
        T.check(com.mmmo.world.DungeonRun.payPace(level, p, site) == 0, "踏破の前に報酬");
        run.cleared = true;
        run.clearTicks = par / 2;
        int bosses = com.mmmo.world.DungeonRun.bossTokens(def);
        T.check(com.mmmo.world.DungeonRun.payPace(level, p, site) == bosses * 2, "金の追加の数");
        T.check(p.getInventory().countItem(DungeonKeys.token("gale_cave")) == bosses * 2, "証が届かない");
        T.check(com.mmmo.world.DungeonRun.payPace(level, p, site) == 0, "2 回受け取れた");
        com.mmmo.world.DungeonRun.reset(level, site);
        p.getInventory().clearContent();
        helper.succeed();
    }
}
