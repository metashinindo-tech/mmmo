package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.craft.Crafting;
import com.mmmo.casino.Casino;
import com.mmmo.casino.CasinoDef;
import com.mmmo.casino.Slots;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.Money;
import com.mmmo.world.MilfenLayout;
import com.mmmo.world.Paths;
import com.mmmo.world.WorldShape;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * カジノ(依頼者の決定 2026-11-21。ミルフェンの城): 城の中の両替所・スロット台・景品交換所へ広場から歩ける、係の場所が型と合う、
 * コインはヴェルで買えて戻せない、景品はコインと交換、スロットの払い戻しの割合、スロットをその場で遊ぶ(台 = 賭け、レバー = 回す)、限定の薬の倍率。
 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CasinoGameTests {

    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void casinoIsBuilt(GameTestHelper helper) {
        int y = MilfenLayout.CASINO_Y;
        BlockPos plaza = new BlockPos(MilfenLayout.CX, MilfenLayout.G + 1, MilfenLayout.CZ + 1);
        // 床は赤い絨毯、係の立つ所は空いていて、客の立つ所へ広場から歩ける
        String[] ids = {"vivienne", "lucien"};
        int[][] spots = {MilfenLayout.CASINO_CASHIER, MilfenLayout.CASINO_PRIZE}, fronts = {MilfenLayout.CASINO_CASHIER_FRONT, MilfenLayout.CASINO_PRIZE_FRONT};
        for (int i = 0; i < ids.length; i++) {
            int x = MilfenLayout.castleX(spots[i][0]), z = MilfenLayout.castleZ(spots[i][1]);
            var o = T.resourceJson("/data/mmmo/rpg/npcs/" + ids[i] + ".json").getAsJsonObject();
            T.check(o.get("x").getAsInt() == x && o.get("y").getAsInt() == y && o.get("z").getAsInt() == z && o.get("role").getAsString().equals("casino"), ids[i] + " の場所が型と違う");
            T.check(WorldShape.open(x, y, z), ids[i] + " の立つ所が空いていない");
            int fx = MilfenLayout.castleX(fronts[i][0]), fz = MilfenLayout.castleZ(fronts[i][1]);
            T.check(WorldShape.blockAt(fx, y - 1, fz).is(Blocks.RED_WOOL) || WorldShape.blockAt(fx, y - 1, fz).is(Blocks.OCHRE_FROGLIGHT), ids[i] + " の前が絨毯でない");
            T.check(Paths.walk(plaza, fx, fz, 0) >= 0, "広場から " + ids[i] + " の前へ行けない");
            // 会話から画面が開く(両替・景品)
            String action = i == 0 ? "casino:exchange" : "casino:prize";
            T.check(T.resourceJson("/data/mmmo/rpg/dialogues/" + ids[i] + ".json").toString().contains(action), ids[i] + " の会話に " + action + " が無い");
            // 係と客の間は机 1 つ(話しかけられる距離)
            T.check(Math.abs(fx - x) + Math.abs(fz - z) <= 3, ids[i] + " が遠い");
        }
        // スロット台: 全部の台があり、正面に立てて、広場から歩ける
        int machines = 0;
        for (int island = 0; island < 2; island++) for (int[] row : island == 0 ? MilfenLayout.CASINO_SLOT_ROWS : MilfenLayout.CASINO_SLOT_ROWS2)
            for (int lx : island == 0 ? MilfenLayout.CASINO_SLOT_XS : MilfenLayout.CASINO_SLOT_XS2) {
            int x = MilfenLayout.castleX(lx), z = MilfenLayout.castleZ(row[0]), fz = MilfenLayout.castleZ(row[1]);
            T.check(WorldShape.blockAt(x, y, z).is(ModBlocks.SLOT_MACHINE.get()), "スロット台が無い: " + lx + ", " + row[0]);
            // 台の正面(画面の側)が客の立つ側を向く。型は 180 度回るので、型の北(-z)は世界の南(+z)
            var facing = WorldShape.blockAt(x, y, z).getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
            T.check(facing.getStepZ() == Integer.signum(fz - z), "スロット台の向きが逆: " + lx + ", " + row[0]);
            T.check(WorldShape.open(x, y, fz), "スロット台の前が空いていない");
            T.check(Paths.walk(plaza, x, fz, 0) >= 0, "広場からスロット台の前へ行けない: " + lx + ", " + row[0]);
            // レバーは客から見て台の右隣。台と同じ向きで、その台を指し、正面に立てる
            int vx = MilfenLayout.castleX(lx + row[2]);
            var lever = WorldShape.blockAt(vx, y, z);
            T.check(lever.is(ModBlocks.SLOT_LEVER.get()) && lever.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING) == facing
                    && !lever.getValue(com.mmmo.casino.SlotLeverBlock.PULLED), "レバーが無い: " + lx + ", " + row[0]);
            T.check(com.mmmo.casino.SlotLeverBlock.machineOf(lever, new BlockPos(vx, y, z)).equals(new BlockPos(x, y, z)), "レバーが隣の台を指さない: " + lx + ", " + row[0]);
            // 客は台の方(型の +z か -z)を向く。右手の側にレバー
            T.check(facing.getOpposite().getClockWise().getStepX() == Integer.signum(vx - x), "レバーが客の右に無い: " + lx + ", " + row[0]);
            T.check(WorldShape.open(vx, y, fz) && Paths.walk(plaza, vx, fz, 0) >= 0, "レバーの前に立てない: " + lx + ", " + row[0]);
            machines++;
        }
        T.check(machines == 32, "スロット台の数: " + machines);
        helper.succeed();
    }

    /** 地図の施設の印(依頼者の報告 2026-11-22: カジノと交易場の係の印の絵が欠けていた)。係の役目には全部、印の絵がある。 */
    @GameTest(template = "empty")
    public static void roleMapIcons(GameTestHelper helper) {
        for (String role : com.mmmo.npc.NpcDef.ROLES)
            T.check(CasinoGameTests.class.getResource("/assets/mmmo/textures/gui/sprites/map_" + role + ".png") != null, "地図の印の絵が無い: " + role);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void slotPays(GameTestHelper helper) {
        // 払い戻しの割合は 97〜99 %(全部の出目を数える。2026-11-27 に 95 % から上げた)
        T.between(Slots.rtp(), 0.97, 0.99, "スロットの払い戻しの割合");
        int top = Slots.SYMBOLS.length - 1;
        T.check(Slots.pay(top, top, top) == 500 && Slots.pay(0, 0, 0) == 6 && Slots.pay(0, 0, 1) == 1 && Slots.pay(1, 0, 0) == 0 && Slots.pay(0, 1, 0) == 0, "配当の表");
        T.check(Slots.SYMBOLS.length == Slots.WEIGHTS.length && Slots.PAY3.length == Slots.WEIGHTS.length && Slots.PAY2.length == Slots.WEIGHTS.length, "表の長さ");
        // 出目の偏りが重みどおり(一番多い絵柄と一番少ない絵柄)
        RandomSource r = RandomSource.create(7L);
        int n = 60000;
        int[] seen = new int[Slots.SYMBOLS.length];
        for (int i = 0; i < n; i++) for (int s : Slots.spin(r)) seen[s]++;
        for (int k : new int[] {0, top}) T.near(seen[k] / (3.0 * n), Slots.WEIGHTS[k] / (double) Slots.total(), 0.01, "絵柄 " + k + " の出る割合");
        // 回す: 賭けを払い、当たれば賭け × 倍率が戻る。賭けの範囲の外とコインの不足は回せない
        ServerPlayer p = T.fakePlayer(helper, "casino_slot");
        Casino.setCoins(p, 100);
        T.check(Casino.spin(p, 0) == null && Casino.spin(p, Slots.BET_MAX + 1) == null && Casino.coins(p) == 100, "範囲の外の賭けで回せた");
        long before = Casino.coins(p);
        int[] got = Casino.spin(p, 5);
        T.check(got != null && Casino.coins(p) == before - 5 + 5L * Slots.pay(got[0], got[1], got[2]), "回した後のコイン: " + Casino.coins(p));
        Casino.setCoins(p, 0);
        helper.succeed();
    }

    /** その場で遊ぶ(依頼者の指示 2026-11-21): 台を押すと自分の台になり賭けが切り替わる、レバーで回る、1 台に 1 人、離れると空く。 */
    @GameTest(template = "empty", timeoutTicks = 260)
    public static void slotInPlace(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "casino_seat"), q = T.fakePlayer(helper, "casino_wait");
        BlockPos a = helper.absolutePos(new BlockPos(1, 2, 1)), b = helper.absolutePos(new BlockPos(3, 2, 1));
        for (ServerPlayer x : new ServerPlayer[] {p, q}) {
            x.setPos(a.getX() + 1.5, a.getY(), a.getZ() + 1.5);
            Casino.setCoins(x, 100);
        }
        // 台を押す: 最初は自分の台になるだけ(賭けは最初の値)、次から賭けが順に切り替わって最初へ戻る
        T.check(Casino.slotUser(p, a) == null && Casino.useMachine(p, a) && Casino.slotUser(p, a) == p && Casino.slotBet(a) == Slots.BETS[0], "台が取れない");
        for (int i = 1; i <= Slots.BETS.length; i++) {
            Casino.useMachine(p, a);
            T.check(Casino.slotBet(a) == Slots.BETS[i % Slots.BETS.length], "賭けの切替 " + i + ": " + Casino.slotBet(a));
        }
        // 1 台に 1 人: ほかの人は賭けも変えられず、回せない
        T.check(!Casino.useMachine(q, a) && Casino.useLever(q, a) == null && Casino.slotUser(q, a) == p && Casino.slotBet(a) == Slots.BETS[0] && Casino.coins(q) == 100, "人の台が使えた");
        // レバー: 台の賭けで回る。回っている間は回せず、賭けも変わらない
        for (int i = 0; i < 3; i++) Casino.useMachine(p, a);
        T.check(Casino.slotBet(a) == 5, "賭け 5 枚にならない: " + Casino.slotBet(a));
        long before = Casino.coins(p);
        int[] got = Casino.useLever(p, a);
        long after = before - 5 + 5L * (got == null ? 0 : Slots.pay(got[0], got[1], got[2]));
        T.check(got != null && Casino.coins(p) == after, "レバーで回らない: " + Casino.coins(p));
        Casino.useMachine(p, a);
        T.check(Casino.useLever(p, a) == null && Casino.coins(p) == after && Casino.slotBet(a) == 5, "回っている間に回せた・賭けが変わった");
        // レバーから始めても自分の台になる(賭けは最初の値)。コインが足りなければ回らない
        Casino.setCoins(q, 0);
        T.check(Casino.useLever(q, b) == null && Casino.coins(q) == 0 && Casino.slotUser(q, b) == q, "コインなしで回せた");
        Casino.setCoins(q, 10);
        int[] got2 = Casino.useLever(q, b);
        T.check(got2 != null && Casino.coins(q) == 10 - 1 + Slots.pay(got2[0], got2[1], got2[2]), "レバーから始められない");
        // 回り終わった後、離れると台が空く(次の人は最初の賭けから)。リーチだと回り終わるのが遅いので、一番長いリーチを待つ(2026-11-26)
        helper.runAfterDelay(com.mmmo.casino.SlotShow.FREEZE_TICKS + com.mmmo.casino.SlotShow.DEVELOP_TICKS[com.mmmo.casino.SlotShow.KING] + 2, () -> {
            T.check(!Casino.useMachine(q, a), "近くに居るのに台が空いた");
            p.setPos(a.getX() + 0.5 + Casino.SLOT_REACH + 3, a.getY(), a.getZ() + 0.5);
            T.check(Casino.slotUser(q, a) == null && Casino.useMachine(q, a) && Casino.slotUser(q, a) == q && Casino.slotBet(a) == Slots.BETS[0], "離れた人の台が空かない");
            Casino.setCoins(p, 0);
            Casino.setCoins(q, 0);
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void coinsAndPrizes(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "casino_coins");
        p.getInventory().clearContent();
        Casino.setCoins(p, 0);
        CasinoDef def = Casino.def();
        T.check(def.coinPrice() == 100 && def.prizes().size() >= 15, "カジノの定義: " + def.coinPrice() + ", " + def.prizes().size());
        // 景品の値段は依頼者の決めた幅(薬 100・祝祭の秘薬 200・レアスキル 2000・騎獣 3500・家具・飾り・消耗品 20〜1000)。2026-12-07 に全部 1/10、スキルとパッシブの書は最低 300(依頼者)
        int mounts = 0;
        for (CasinoDef.Prize z : def.prizes()) {
            String item = z.goods().item().toString();
            ItemStack stack = Casino.goods(z.goods().item(), z.goods().level(), z.goods().skill(), z.goods().target());
            T.check(!stack.isEmpty(), "景品が無い: " + item);
            if (item.equals("mmmo:fest_tonic")) T.check(z.coins() == 150, item + " の値段");   // 2026-12-07: 経験値の薬は 50 と 150(依頼者)   // 祝祭の秘薬(依頼者の指示 2026-12-02)
            else if (item.endsWith("_tonic") && stack.getItem() instanceof com.mmmo.casino.BoostTonicItem) T.check(z.coins() == (item.equals("mmmo:wisdom_tonic") ? 50 : 10), item + " の値段");
            else if (item.equals("mmmo:skill_book")) T.check(z.coins() == 300, "レアスキルの値段");
            else if (item.equals("mmmo:wyvern_whistle")) T.check(z.coins() == 1000, "飛竜の角笛の値段");   // 2026-11-22
            else if (item.equals("mmmo:mount_whistle")) {
                // 珍しい毛色の騎獣の笛: 350 枚。渡す笛にその毛色の馬が入っている
                var rec = com.mmmo.mount.Mounts.record(stack);
                T.check(z.coins() == 350 && rec != null && rec.coat().equals(z.goods().target()) && com.mmmo.mount.MountRules.SPECIAL_COATS.contains(rec.coat()), "騎獣の景品: " + z.goods().target());
                mounts++;
            }
            else if (item.equals("mmmo:look_book")) {
                // 見た目の書(2026-11-26): 依頼者の幅 200〜3000。渡す書にその見た目が入っている
                T.check(z.coins() >= 20 && z.coins() <= 300 && z.goods().target().equals(stack.get(com.mmmo.core.registry.ModDataComponents.SKIN.get()))
                        && com.mmmo.loot.GearLooks.known(z.goods().target()), "見た目の書の景品: " + z.goods().target());
            }
            else if (item.equals("mmmo:passive_book")) T.check(z.coins() == 300 && !z.goods().skill().isEmpty(), "パッシブの書の値段: " + z.coins());   // 中間の景品(2026-11-27)
            else if (Crafting.MATERIALS.get(z.goods().item()) != null) T.check(z.coins() >= 30 && z.coins() <= 60, "生産素材の値段: " + z.coins());   // 中間の景品(2026-11-27)
            else if (com.mmmo.fishing.Tackle.is(z.goods().item())) T.check(z.coins() >= 8 && z.coins() <= 750, "釣具の値段: " + item + " " + z.coins());   // 釣具(依頼者の決定 2026-12-13: 案 × 1.5。金貨の浮き 750)
            else T.check(z.coins() >= 2 && z.coins() <= 100, item + " の値段: " + z.coins());
        }
        // 珍しい毛色は全部が景品に並ぶ(一覧から選べる)
        T.check(mounts == com.mmmo.mount.MountRules.SPECIAL_COATS.size(), "騎獣の景品の数: " + mounts);
        // コインはヴェルで買う(決まった枚数だけ)。足りなければ買えない
        Money.set(p, 5000);
        T.check(Casino.buy(p, 10) && Casino.coins(p) == 10 && Money.get(p) == 4000, "コインが買えない");
        T.check(!Casino.buy(p, 100) && !Casino.buy(p, 7) && !Casino.buy(p, -10) && Casino.coins(p) == 10 && Money.get(p) == 4000, "買えないはずのコインが買えた");
        // 景品: コインが足りれば品が届き、足りなければ届かない
        List<CasinoDef.Prize> prizes = def.prizes();
        int tonic = -1, book = -1;
        for (int i = 0; i < prizes.size(); i++) {
            if (prizes.get(i).goods().item().equals(Mmmo.id("wisdom_tonic"))) tonic = i;
            if (prizes.get(i).goods().item().equals(Mmmo.id("skill_book")) && book < 0) book = i;
        }
        T.check(tonic >= 0 && book >= 0, "景品に限定の薬とスキルブックが無い");
        Casino.setCoins(p, 40);   // 知恵の秘薬は 50 枚(2026-12-07)
        T.check(!Casino.prize(p, tonic) && p.getInventory().countItem(ModItems.WISDOM_TONIC.get()) == 0 && Casino.coins(p) == 40, "コインが足りないのに交換できた");
        Casino.setCoins(p, 100);
        T.check(Casino.prize(p, tonic) && p.getInventory().countItem(ModItems.WISDOM_TONIC.get()) == 1 && Casino.coins(p) == 50, "景品と交換できない");
        T.check(!Casino.prize(p, book) && !Casino.prize(p, -1) && !Casino.prize(p, prizes.size()) && Casino.coins(p) == 50, "交換できないはずの景品");
        // 画面の合図: 開いていなければ何も起きない。開けば両替の合図が通る
        Money.set(p, 2000);
        Casino.act(p, Casino.BUY, 10);
        T.check(Casino.coins(p) == 50, "開いていないのに買えた");
        Casino.openCounter(p, Casino.VIEW_EXCHANGE);
        Casino.act(p, Casino.BUY, 10);
        T.check(Casino.coins(p) == 60 && Money.get(p) == 1000, "両替の合図: " + Casino.coins(p));
        Casino.act(p, Casino.CLOSE, 0);
        T.check(!Casino.inSession(p), "閉じた合図");
        Casino.setCoins(p, 0);
        Money.set(p, 0);
        p.getInventory().clearContent();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void boostTonics(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "casino_tonic");
        p.removeAllEffects();
        T.check(Casino.expScale(p) == 1.0 && Casino.dropScale(p) == 1.0, "薬なしの倍率");
        // 知恵の秘薬 = 経験値だけ、幸運の秘薬 = 落とし物だけ(依頼者の決定: 効果を分ける)
        ItemStack wisdom = new ItemStack(ModItems.WISDOM_TONIC.get(), 2);
        wisdom.getItem().finishUsingItem(wisdom, p.level(), p);
        T.check(wisdom.getCount() == 1 && p.hasEffect(ModEffects.CASINO_WISDOM) && !p.hasEffect(ModEffects.CASINO_FORTUNE), "知恵の秘薬が効かない");
        T.check(Casino.expScale(p) == Casino.WISDOM_SCALE && Casino.dropScale(p) == 1.0, "知恵の秘薬の倍率");
        T.check(p.getEffect(ModEffects.CASINO_WISDOM).getDuration() == Casino.TONIC_TICKS, "薬の長さ");
        ItemStack fortune = new ItemStack(ModItems.FORTUNE_TONIC.get());
        fortune.getItem().finishUsingItem(fortune, p.level(), p);
        T.check(fortune.isEmpty() && Casino.dropScale(p) == Casino.FORTUNE_SCALE && Casino.expScale(p) == Casino.WISDOM_SCALE, "幸運の秘薬の倍率");
        p.removeAllEffects();
        helper.succeed();
    }
}
