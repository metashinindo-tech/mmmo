package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.BaselineData;
import com.mmmo.core.registry.ModEntityTypes;
import com.mmmo.economy.Money;
import com.mmmo.mob.kinds.Goblin;
import com.mmmo.party.Parties;
import com.mmmo.party.PartyBook;
import com.mmmo.party.PartyBook.Result;
import com.mmmo.party.PartyStatePayload;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 仲間(P2b): パーティの決まり、報酬の分配、人数による敵の体力の補正。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class PartyGameTests {

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("mmmo-party-test-" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /**
     * パーティの決まり(名簿だけ): 誘って受けると組ができる。誘えるのはリーダーだけ、最大 6 人、1人1組。招待は 60 秒で切れる。
     * リーダーが抜けると次の人がリーダー、1人になると解散。追放と譲渡はリーダーだけ。
     */
    @GameTest(template = "empty")
    public static void partyBookRules(GameTestHelper helper) {
        PartyBook book = new PartyBook();
        List<UUID> u = new ArrayList<>();
        for (int k = 0; k < 8; k++) u.add(id("u" + k));
        T.check(book.invite(u.get(0), u.get(0), 0) == Result.SELF, "自分を誘えた");
        T.check(book.accept(u.get(1), u.get(0), 0) == Result.NO_INVITE, "招待なしで入れた");
        T.check(book.invite(u.get(0), u.get(1), 0) == Result.OK && book.of(u.get(0)) == null, "誘っただけで組ができた");
        T.check(book.invitesFor(u.get(1), 10).equals(List.of(u.get(0))), "招待が届かない");
        T.check(book.accept(u.get(1), u.get(0), PartyBook.INVITE_TICKS + 1) == Result.NO_INVITE, "切れた招待で入れた");
        T.check(book.invite(u.get(0), u.get(1), 0) == Result.OK && book.accept(u.get(1), u.get(0), 5) == Result.OK, "組めない");
        T.check(book.same(u.get(0), u.get(1)) && book.of(u.get(1)).leader().equals(u.get(0)) && book.members(u.get(1)).equals(List.of(u.get(0), u.get(1))), "組の中身: " + book.members(u.get(1)));
        T.check(book.invite(u.get(1), u.get(2), 0) == Result.NOT_LEADER, "リーダーでないのに誘えた");
        T.check(book.invite(u.get(7), u.get(1), 0) == Result.TARGET_IN_PARTY, "組んでいる人を誘えた");
        for (int k = 2; k < 6; k++) T.check(book.invite(u.get(0), u.get(k), 0) == Result.OK && book.accept(u.get(k), u.get(0), 1) == Result.OK, k + " 人目が入れない");
        T.check(book.of(u.get(0)).size() == PartyBook.MAX && book.invite(u.get(0), u.get(6), 0) == Result.FULL, "7 人目を誘えた");
        T.check(book.accept(u.get(5), u.get(0), 1) == Result.IN_PARTY, "組んでいるのに別の招待を受けられた");
        T.check(book.kick(u.get(1), u.get(2)) == Result.NOT_LEADER && book.promote(u.get(1), u.get(2)) == Result.NOT_LEADER, "リーダーでないのに追放・譲渡できた");
        T.check(book.kick(u.get(0), u.get(7)) == Result.NOT_MEMBER, "仲間でない人を追放できた");
        T.check(book.kick(u.get(0), u.get(5)) == Result.OK && book.of(u.get(5)) == null && book.of(u.get(0)).size() == 5, "追放できない");
        T.check(book.promote(u.get(0), u.get(3)) == Result.OK && book.of(u.get(0)).leader().equals(u.get(3)), "譲渡できない");
        T.check(book.leave(u.get(3)) == Result.OK && book.of(u.get(0)).leader().equals(u.get(0)), "リーダーが抜けた後のリーダー: " + book.of(u.get(0)).leader());
        T.check(book.leave(u.get(7)) == Result.NOT_IN_PARTY, "組んでいないのに抜けられた");
        T.check(book.leave(u.get(4)) == Result.OK && book.leave(u.get(2)) == Result.OK && book.of(u.get(0)).size() == 2, "抜けられない");
        T.check(book.leave(u.get(1)) == Result.OK && book.of(u.get(0)) == null && book.members(u.get(0)).equals(List.of(u.get(0))), "1人になっても解散しない");
        // 誘い主が、誘った後で別の組の一員になったら、その招待は無効
        T.check(book.invite(u.get(6), u.get(7), 0) == Result.OK && book.invite(u.get(0), u.get(6), 0) == Result.OK && book.accept(u.get(6), u.get(0), 1) == Result.OK, "準備");
        T.check(book.accept(u.get(7), u.get(6), 2) == Result.NO_INVITE, "リーダーでなくなった誘い主の招待で入れた");
        helper.succeed();
    }

    /**
     * 報酬の分配: 経験値とヴェルは、分け合う距離の中の仲間の全員へ全額(レベル差の補正は各自)。組んでいない人と、遠くの仲間には入らない。
     * 顔ぶれの通知(PartyStatePayload)はリーダーと全員を持つ。
     */
    @GameTest(template = "empty")
    public static void partySharesRewards(GameTestHelper helper) {
        ServerPlayer a = T.fakePlayer(helper, "party_a"), b = T.fakePlayer(helper, "party_b"), far = T.fakePlayer(helper, "party_far"), out = T.fakePlayer(helper, "party_out");
        List<ServerPlayer> all = List.of(a, b, far, out);
        try {
            for (ServerPlayer p : all) {
                Parties.TEST_PLAYERS.put(p.getUUID(), p);
                Progression.setLevel(p, 1);
                p.moveTo(helper.absoluteVec(new Vec3(3.5, 2, 3.5)));
            }
            double range = Baseline.data().party().shareRange();
            far.moveTo(a.position().add(range + 4, 0, 0));
            long now = helper.getLevel().getServer().overworld().getGameTime();
            for (ServerPlayer p : List.of(b, far)) T.check(Parties.BOOK.invite(a.getUUID(), p.getUUID(), now) == Result.OK && Parties.BOOK.accept(p.getUUID(), a.getUUID(), now) == Result.OK, "組めない");
            T.check(Parties.online(a).size() == 3 && Parties.sharing(a).size() == 2 && Parties.sharing(a).contains(b) && Parties.sharing(out).equals(List.of(out)), "近くの仲間: " + Parties.sharing(a).size());
            T.check(Parties.sizeOf(List.of(a, out)) == 2 && Parties.sizeOf(List.of(out)) == 1 && Parties.sizeOf(List.of(far)) == 1, "人数補正の人数");
            PartyStatePayload st = Parties.state(helper.getLevel().getServer(), b.getUUID());
            T.check(st.leader().equals(a.getUUID()) && st.members().size() == 3 && st.members().get(0).name().equals("party_a"), "顔ぶれ: " + st);

            Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 3.5F, 2F, 4.5F);
            g.setMobLevel(1);
            long exp = Math.round(Baseline.mobExp(g.def().role(), 1) * Baseline.rewardFactor(1, 1) * Baseline.data().party().share(2));   // 2 人で分け合う倍率(2026-11-15)
            long vel = Math.round(Baseline.mobVel(Baseline.data(), g.def().role(), 1));
            long[] before = all.stream().mapToLong(Money::get).toArray();
            g.hurt(helper.getLevel().damageSources().playerAttack(a), 10000F);
            T.check(!g.isAlive() && exp > 0 && vel > 0, "倒れない");
            T.check(Progression.get(a).exp() == exp && Progression.get(b).exp() == exp, "経験値は近くの仲間へ(人数の倍率つき): " + Progression.get(a).exp() + " / " + Progression.get(b).exp());
            T.check(Money.get(a) == before[0] + vel && Money.get(b) == before[1] + vel, "ヴェルは近くの仲間へ全額");
            T.check(Progression.get(far).exp() == 0 && Money.get(far) == before[2], "遠くの仲間にも入った");
            T.check(Progression.get(out).exp() == 0 && Money.get(out) == before[3], "組んでいない人にも入った");
        } finally {
            for (ServerPlayer p : all) {
                Parties.BOOK.leave(p.getUUID());
                Parties.TEST_PLAYERS.remove(p.getUUID());
            }
        }
        helper.succeed();
    }

    /**
     * 戦闘不能と蘇生: 体力が尽きる傷を受けても、動ける仲間が近くに居れば死なずに戦闘不能(体力 1 で止まる・傷を受けない・スキルを使えない)。
     * 仲間のスキル「蘇生」で体力 3 割で復帰し、死亡の罰(経験値)は無い。ソロと、動ける仲間が居ない時は戦闘不能にならない(そのまま死ぬ)。
     * テスト用のプレイヤーは傷を受けないので、出来事の受け口の中身(Downed.absorbLethal・blocks)を直接呼ぶ。実際の死亡と復活は未確認(ゲーム内)。
     */
    @GameTest(template = "empty")
    public static void downedAndRevive(GameTestHelper helper) {
        ServerPlayer a = T.fakePlayer(helper, "down_a"), b = T.fakePlayer(helper, "down_b"), solo = T.fakePlayer(helper, "down_solo");
        List<ServerPlayer> all = List.of(a, b, solo);
        Runnable cleanup = () -> {
            for (ServerPlayer p : all) {
                com.mmmo.party.Downed.revive(p, null, 1F);
                Parties.BOOK.leave(p.getUUID());
                Parties.TEST_PLAYERS.remove(p.getUUID());
            }
        };
        try {
            for (ServerPlayer p : all) {
                Parties.TEST_PLAYERS.put(p.getUUID(), p);
                Progression.assignClass(p, com.mmmo.playerclass.ClassDefs.KNIGHT);
                Progression.setLevel(p, 3);
                p.moveTo(helper.absoluteVec(new Vec3(3.5, 2, 3.5)));
                p.setHealth(p.getMaxHealth());
            }
            long now = helper.getLevel().getServer().overworld().getGameTime();
            T.check(Parties.BOOK.invite(a.getUUID(), b.getUUID(), now) == Result.OK && Parties.BOOK.accept(b.getUUID(), a.getUUID(), now) == Result.OK, "組めない");
            var hit = helper.getLevel().damageSources().generic();
            var kill = helper.getLevel().damageSources().genericKill();
            // ソロ: 戦闘不能にならない(そのまま死ぬ)
            T.check(com.mmmo.party.Downed.absorbLethal(solo, hit, 10000F) < 0F && !com.mmmo.party.Downed.is(solo), "ソロが戦闘不能になった");
            // 体力が残る傷・無敵を貫く傷(/kill、奈落)は戦闘不能にしない
            T.check(com.mmmo.party.Downed.absorbLethal(a, hit, a.getHealth() - 0.5F) < 0F && com.mmmo.party.Downed.absorbLethal(a, kill, 10000F) < 0F && !com.mmmo.party.Downed.is(a), "戦闘不能にしない傷で戦闘不能になった");
            // 仲間が近くに居る: 戦闘不能(傷は体力 1 で止まる量になる)
            float capped = com.mmmo.party.Downed.absorbLethal(a, hit, 10000F);
            T.check(com.mmmo.party.Downed.is(a), "戦闘不能にならない");
            T.near(capped, a.getHealth() - 1F, 1e-4, "体力 1 で止まる傷の量");
            T.check(com.mmmo.party.Downed.remaining(a) == com.mmmo.party.Downed.DOWNED_TICKS, "残りの時間: " + com.mmmo.party.Downed.remaining(a));
            T.check(com.mmmo.party.Downed.blocks(a, hit) && !com.mmmo.party.Downed.blocks(a, kill) && !com.mmmo.party.Downed.blocks(b, hit), "戦闘不能の間の傷の扱い");
            T.check(com.mmmo.party.Downed.blocks(b, helper.getLevel().damageSources().playerAttack(a)), "戦闘不能のプレイヤーが傷を与えた");
            T.check(a.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0.0, "戦闘不能で動ける: " + a.getAttributeValue(Attributes.MOVEMENT_SPEED));
            T.check(com.mmmo.skill.SkillRunner.use(a, 0) == com.mmmo.skill.SkillRunner.Result.BUSY, "戦闘不能でスキルを使えた");
            T.check(Parties.vitals(b).vitals().stream().anyMatch(v -> v.id().equals(a.getUUID()) && v.downedTicks() > 0), "仲間へ戦闘不能の残りが届かない");
            // 動ける仲間が居なくなる: 最後の 1人は戦闘不能にならず、先に倒れた人も待てなくなる
            T.check(com.mmmo.party.Downed.absorbLethal(b, hit, 10000F) < 0F && !com.mmmo.party.Downed.is(b), "動ける仲間が居ないのに戦闘不能になった");
            // 蘇生: スキルブックで覚え、枠 3 から使う。相手が居ない時は使えない(マナを使わない)
            Progression.assignClass(b, com.mmmo.playerclass.ClassDefs.MAGE);
            b.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.STAFF.get()));
            T.check(Progression.learn(b, "no_such_skill") == Progression.Learn.UNKNOWN && Progression.learn(b, "firebolt") == Progression.Learn.KNOWN, "覚えられない物を覚えた");
            T.check(Progression.learn(b, "revive") == Progression.Learn.OK && Progression.learn(b, "revive") == Progression.Learn.KNOWN, "蘇生を覚えられない");
            T.check(com.mmmo.skill.SkillRunner.skillIdAt(Progression.get(b), 2).equals("revive"), "覚えたスキルが枠 3 に入らない");
            com.mmmo.skill.SkillDef def = com.mmmo.skill.SkillDefs.of("revive");
            b.moveTo(a.position().add(def.radius() + 3, 0, 0));
            io.redspace.ironsspellbooks.api.magic.MagicData magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(b);
            magic.setMana(100F);
            T.check(com.mmmo.skill.SkillRunner.use(b, 2) == com.mmmo.skill.SkillRunner.Result.NO_TARGET && magic.getMana() == 100F, "遠くの相手に蘇生を使えた");
            b.moveTo(a.position().add(1.5, 0, 0));
            T.check(com.mmmo.skill.SkillRunner.use(b, 2) == com.mmmo.skill.SkillRunner.Result.OK && magic.getMana() == 100F - def.mana(), "蘇生を使えない");
            T.check(com.mmmo.party.Downed.is(a), "構えの前に蘇生された");
            int wait = com.mmmo.combat.motion.MotionTiming.get(def.motion()).hitStartTick() + 2;
            helper.runAfterDelay(wait, () -> {
                try {
                    T.check(!com.mmmo.party.Downed.is(a) && com.mmmo.party.Downed.remaining(a) == -1, "蘇生されない");
                    T.near(a.getHealth(), a.getMaxHealth() * def.scale(), 0.01, "復帰の体力");
                    T.check(a.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0.0, "復帰しても動けない");
                    T.check(com.mmmo.party.Downed.blocks(a, hit), "復帰の直後に傷を受ける");
                    // 帰還を選ぶ: 戦闘不能が解ける(この後の死亡と罰はバニラの死亡の処理。テスト用のプレイヤーでは起きない)
                    T.check(com.mmmo.party.Downed.absorbLethal(b, hit, 10000F) >= 0F && com.mmmo.party.Downed.is(b), "2 人目が戦闘不能にならない");
                    T.check(Parties.act(a, com.mmmo.party.PartyActionPayload.GIVE_UP, a.getUUID()) == Result.NO_TARGET, "戦闘不能でないのに帰還できた");
                    T.check(Parties.act(b, com.mmmo.party.PartyActionPayload.GIVE_UP, b.getUUID()) == Result.OK && !com.mmmo.party.Downed.is(b), "帰還できない");
                } finally {
                    cleanup.run();
                }
                helper.succeed();
            });
        } catch (RuntimeException e) {
            cleanup.run();
            throw e;
        }
    }

    /**
     * 同行補正: 近くに仲間が居る時だけ、地域の推奨レベルの幅へ寄せる(高い → 上限、低い → 下限)。ソロと地域の外は本人のレベル。
     * 寄せ方は、装備のレベルと振り分けた点の読み替え。引き下げで弱く、引き上げで強くなり、補正が解けると元へ戻る。本人のレベルと装備の記録は変えない。
     */
    @GameTest(template = "empty")
    public static void levelSyncClampsToRegion(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        com.mmmo.world.RegionDef region = com.mmmo.world.Regions.of(com.mmmo.world.Regions.RIEFE_PLAINS);
        T.check(region != null && region.levelMin() == 1 && region.levelMax() == 10 && com.mmmo.world.Regions.LOADER.filesFound() >= 1, "リーフェ平原の定義: " + region);
        com.mmmo.world.RegionDef mid = new com.mmmo.world.RegionDef(10, 20, 1);
        T.check(com.mmmo.party.LevelSync.effective(30, mid, 2) == 20 && com.mmmo.party.LevelSync.effective(3, mid, 2) == 10 && com.mmmo.party.LevelSync.effective(15, mid, 3) == 15, "補正後のレベル");
        T.check(com.mmmo.party.LevelSync.effective(30, mid, 1) == 30 && com.mmmo.party.LevelSync.effective(30, null, 3) == 30, "ソロ・地域の外で補正された");
        T.check(com.mmmo.loot.Gear.syncedLevel(25, 30, 20) == 20 && com.mmmo.loot.Gear.syncedLevel(12, 30, 20) == 12 && com.mmmo.loot.Gear.syncedLevel(2, 3, 10) == 10, "装備のレベルの読み替え");
        T.near(com.mmmo.party.LevelSync.statScale(d, 30, 30), 1.0, 1e-9, "補正なしの点の倍率");
        T.near(com.mmmo.party.LevelSync.statScale(d, 30, 20), (double) Baseline.statPoints(d, 20) / Baseline.statPoints(d, 30), 1e-9, "引き下げの点の倍率");
        // 実際の能力値: Lv30 の装備と筋力 20 点の騎士を、Lv10 へ下げる → 攻撃力と体力が下がる。解くと戻る
        ServerPlayer p = T.fakePlayer(helper, "sync_knight");
        try {
            Progression.assignClass(p, com.mmmo.playerclass.ClassDefs.KNIGHT);
            Progression.setLevel(p, 30);
            Progression.allocate(p, com.mmmo.playerclass.Stat.STRENGTH, 20);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.SWORD.get(), 30));
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.ARMOR.get(), 30));
            Progression.applyStats(p, true);
            double atk = p.getAttributeValue(Attributes.ATTACK_DAMAGE), hp = p.getMaxHealth();
            com.mmmo.party.LevelSync.set(p, 10);
            double atkDown = p.getAttributeValue(Attributes.ATTACK_DAMAGE), hpDown = p.getMaxHealth();
            T.check(com.mmmo.party.LevelSync.levelOf(p) == 10 && Progression.get(p).level() == 30, "補正後のレベル: " + com.mmmo.party.LevelSync.levelOf(p));
            T.check(atkDown < atk * 0.8 && hpDown < hp, "引き下げで弱くならない: 攻撃 " + atk + " → " + atkDown + "、体力 " + hp + " → " + hpDown);
            T.check(com.mmmo.loot.Gear.data(p.getMainHandItem()).level() == 30, "装備の記録が書き換わった");
            // 同じ騎士が Lv10 の装備・筋力 0 点だった時の攻撃力より低くはならない(振り分けた点の分だけ上)
            com.mmmo.party.LevelSync.set(p, 30);
            T.near(p.getAttributeValue(Attributes.ATTACK_DAMAGE), atk, 1e-6, "補正が解けた後の攻撃力");
            T.near(p.getMaxHealth(), hp, 1e-6, "補正が解けた後の体力");
            // 引き上げ: Lv3 の装備の騎士を Lv10 へ上げる → 強くなる
            Progression.setLevel(p, 3);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.SWORD.get(), 3));
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, com.mmmo.loot.GearGen.plain(com.mmmo.core.registry.ModItems.ARMOR.get(), 3));
            Progression.applyStats(p, true);
            double atkLow = p.getAttributeValue(Attributes.ATTACK_DAMAGE), hpLow = p.getMaxHealth();
            com.mmmo.party.LevelSync.set(p, 10);
            T.check(p.getAttributeValue(Attributes.ATTACK_DAMAGE) > atkLow * 1.2 && p.getMaxHealth() > hpLow, "引き上げで強くならない: 攻撃 " + atkLow + " → " + p.getAttributeValue(Attributes.ATTACK_DAMAGE));
        } finally {
            com.mmmo.party.LevelSync.set(p, Progression.get(p).level());
        }
        helper.succeed();
    }

    /**
     * クランの決まりと保存: 作る(名前 2〜12 文字・重なりなし)、誘うのはリーダーだけ、最大 6 人、1人1クラン。
     * リーダーが抜けると次の人、倉庫に物がある間は解散できない。保存して読み直しても、顔ぶれと倉庫の中身が残る。
     */
    @GameTest(template = "empty")
    public static void clanRulesAndSave(GameTestHelper helper) {
        com.mmmo.party.Clans clans = new com.mmmo.party.Clans();
        List<UUID> u = new ArrayList<>();
        for (int k = 0; k < 8; k++) u.add(id("c" + k));
        T.check(com.mmmo.party.Clans.cleanName(" 風 ") == null && com.mmmo.party.Clans.cleanName("1234567890123") == null && "風の牙".equals(com.mmmo.party.Clans.cleanName("  風の牙 ")), "名前の決まり");
        T.check(clans.create(u.get(0), "p0", "x", 0) == com.mmmo.party.Clans.Result.BAD_NAME, "短い名前で作れた");
        T.check(clans.create(u.get(0), "p0", "風の牙", 0) == com.mmmo.party.Clans.Result.OK && clans.count() == 1, "作れない");
        T.check(clans.create(u.get(0), "p0", "別の名", 0) == com.mmmo.party.Clans.Result.IN_CLAN, "2 つ目を作れた");
        T.check(clans.create(u.get(7), "p7", "風の牙", 0) == com.mmmo.party.Clans.Result.NAME_TAKEN, "同じ名前で作れた");
        UUID cid = clans.of(u.get(0)).id();
        T.check(clans.accept(u.get(1), "p1", cid, 0) == com.mmmo.party.Clans.Result.NO_INVITE, "招待なしで入れた");
        for (int k = 1; k < 6; k++) T.check(clans.invite(u.get(0), u.get(k), 0) == com.mmmo.party.Clans.Result.OK && clans.accept(u.get(k), "p" + k, cid, 1) == com.mmmo.party.Clans.Result.OK, k + " 人目が入れない");
        T.check(clans.invite(u.get(0), u.get(6), 0) == com.mmmo.party.Clans.Result.FULL, "7 人目を誘えた");
        T.check(clans.invite(u.get(1), u.get(6), 0) == com.mmmo.party.Clans.Result.NOT_OFFICER && clans.kick(u.get(1), u.get(2)) == com.mmmo.party.Clans.Result.NOT_OFFICER, "リーダーでないのに誘えた・外せた");
        T.check(clans.kick(u.get(0), u.get(5)) == com.mmmo.party.Clans.Result.OK && clans.of(u.get(5)) == null, "外せない");
        T.check(clans.invite(u.get(0), u.get(5), 0) == com.mmmo.party.Clans.Result.OK && clans.accept(u.get(5), "p5", cid, com.mmmo.party.Clans.INVITE_TICKS + 5) == com.mmmo.party.Clans.Result.NO_INVITE, "切れた招待で入れた");
        T.check(clans.leave(u.get(0)) == com.mmmo.party.Clans.Result.OK && clans.of(u.get(1)).leader().equals(u.get(1)), "リーダーが抜けた後のリーダー");
        T.check(clans.disband(u.get(2)) == com.mmmo.party.Clans.Result.NOT_LEADER, "リーダーでないのに解散できた");
        // 保存して読み直す
        CompoundTag tag = clans.save(new CompoundTag(), helper.getLevel().registryAccess());
        com.mmmo.party.Clans again = com.mmmo.party.Clans.load(tag, helper.getLevel().registryAccess());
        com.mmmo.party.Clans.Clan c = again.of(u.get(3));
        T.check(c != null && c.id().equals(cid) && c.name().equals("風の牙") && c.leader().equals(u.get(1)) && c.members().equals(List.of(u.get(1), u.get(2), u.get(3), u.get(4))), "読み直した顔ぶれ");
        T.check(c.memberName(u.get(3)).equals("p3") && again.of(u.get(0)) == null, "読み直した名前");
        // 前の版の共有の倉庫(廃止 2026-11-16)に残っていた物は、リーダーへ返す分になる
        CompoundTag old = tag.copy();
        net.minecraft.nbt.ListTag oldStorage = new net.minecraft.nbt.ListTag();
        CompoundTag slot = new CompoundTag();
        slot.putByte("Slot", (byte) 7);
        net.minecraft.world.item.ItemStack dia = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3);
        oldStorage.add(dia.save(helper.getLevel().registryAccess(), slot));
        old.getList("clans", net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0).put("storage", oldStorage);
        com.mmmo.party.Clans fromOld = com.mmmo.party.Clans.load(old, helper.getLevel().registryAccess());
        T.check(fromOld.refundsOf(u.get(1)).size() == 1 && fromOld.refundsOf(u.get(1)).get(0).is(net.minecraft.world.item.Items.DIAMOND), "倉庫の物がリーダーへ返らない: " + fromOld.refundsOf(u.get(1)));
        // 解散できる。最後の 1人が抜けても消える
        T.check(again.disband(u.get(1)) == com.mmmo.party.Clans.Result.OK && again.count() == 0 && again.of(u.get(2)) == null, "解散できない");
        T.check(again.create(u.get(2), "p2", "ひとり", 0) == com.mmmo.party.Clans.Result.OK && again.leave(u.get(2)) == com.mmmo.party.Clans.Result.OK && again.count() == 0, "最後の 1人が抜けてもクランが残る");
        helper.succeed();
    }

    /**
     * 関所(仕組みだけ): その章までのメインを自分で終えた人は通れる。終えていない人は、通れる仲間が 8 ブロック以内に居る時だけ通れ、
     * そうでなければ門の範囲から手前へ戻される。連れられて越えても、先の章のメインは受けられない(章の条件)。P1 の 5 件は序章のメイン。
     */
    @GameTest(template = "empty")
    public static void gateLetsEscortedPartyThrough(GameTestHelper helper) {
        int mains = 0;
        for (var e : com.mmmo.quest.QuestDefs.LOADER.all().values()) if (e.chapter() == 0) mains++;
        T.check(mains == 7, "序章のメインクエストの数: " + mains);   // デザリアの目覚めを外して 7(2026-12-08)
        ServerPlayer done = T.fakePlayer(helper, "gate_done"), fresh = T.fakePlayer(helper, "gate_fresh");
        try {
            for (ServerPlayer p : List.of(done, fresh)) {
                Parties.TEST_PLAYERS.put(p.getUUID(), p);
                p.setData(com.mmmo.core.registry.ModAttachments.QUESTS, com.mmmo.quest.QuestLog.NEW);
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            }
            com.mmmo.quest.QuestLog log = com.mmmo.quest.QuestLog.NEW;
            for (var e : com.mmmo.quest.QuestDefs.LOADER.all().entrySet())
                if (e.getValue().chapter() == 0) log = log.with(e.getKey().getPath(), new com.mmmo.quest.QuestLog.Entry(com.mmmo.quest.QuestLog.DONE, List.of()));
            T.check(!com.mmmo.quest.QuestRunner.mainDone(com.mmmo.quest.QuestLog.NEW, 0) && com.mmmo.quest.QuestRunner.mainDone(log, 0), "章のメインの完了の判定");
            done.setData(com.mmmo.core.registry.ModAttachments.QUESTS, log);
            net.minecraft.core.BlockPos in = helper.absolutePos(new net.minecraft.core.BlockPos(3, 2, 3)), back = helper.absolutePos(new net.minecraft.core.BlockPos(3, 2, 6));
            com.mmmo.world.GateDef gate = new com.mmmo.world.GateDef(in.getX() - 2, in.getZ() - 1, in.getX() + 2, in.getZ() + 1, 0, back.getX(), back.getZ());
            T.check(gate.contains(in.getX(), in.getZ()) && !gate.contains(back.getX(), back.getZ()), "門の範囲");
            Vec3 inside = Vec3.atBottomCenterOf(in);
            // 終えた人: 通れる(戻されない)
            done.moveTo(inside);
            T.check(com.mmmo.world.Gates.canPass(done, gate) && !com.mmmo.world.Gates.enforce(done, gate) && done.position().distanceTo(inside) < 0.01, "終えた人が通れない");
            // 終えていない人(1人): 手前へ戻される
            fresh.moveTo(inside);
            T.check(!com.mmmo.world.Gates.canPass(fresh, gate) && com.mmmo.world.Gates.enforce(fresh, gate), "終えていない人が通れた");
            T.check(fresh.getBlockX() == back.getX() && fresh.getBlockZ() == back.getZ(), "戻す場所: " + fresh.blockPosition());
            // 同じパーティの終えた人がすぐ近くに居る: 通れる。離れると通れない
            long now = helper.getLevel().getServer().overworld().getGameTime();
            T.check(Parties.BOOK.invite(done.getUUID(), fresh.getUUID(), now) == Result.OK && Parties.BOOK.accept(fresh.getUUID(), done.getUUID(), now) == Result.OK, "組めない");
            fresh.moveTo(inside);
            T.check(com.mmmo.world.Gates.canPass(fresh, gate) && !com.mmmo.world.Gates.enforce(fresh, gate), "同行で通れない");
            done.moveTo(inside.add(com.mmmo.world.Gates.ESCORT_RANGE + 2, 0, 0));
            T.check(!com.mmmo.world.Gates.canPass(fresh, gate), "離れた仲間の同行で通れた");
            // 創造モードは止めない
            fresh.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            T.check(!com.mmmo.world.Gates.enforce(fresh, gate), "創造モードが戻された");
        } finally {
            for (ServerPlayer p : List.of(done, fresh)) {
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.setData(com.mmmo.core.registry.ModAttachments.QUESTS, com.mmmo.quest.QuestLog.NEW);
                Parties.BOOK.leave(p.getUUID());
                Parties.TEST_PLAYERS.remove(p.getUUID());
            }
        }
        helper.succeed();
    }

    /** スキルブック: 店で買える(値段 = 目安のレベルの稼ぎ × 基準表の係数)。使うと覚えて 1冊なくなる。もう覚えている本は減らない。 */
    @GameTest(template = "empty")
    public static void skillBookTeaches(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "book_reader");
        Progression.assignClass(p, com.mmmo.playerclass.ClassDefs.MAGE);
        com.mmmo.economy.ShopDef shop = com.mmmo.economy.Shops.LOADER.all().get(Mmmo.id("general"));
        int index = -1;
        for (int k = 0; shop != null && k < shop.items().size(); k++) if (shop.items().get(k).skill().equals("revive")) index = k;
        T.check(index >= 0, "ミラの店に蘇生の本が無い");
        long price = com.mmmo.economy.Shops.price(Baseline.data(), shop.items().get(index));
        T.check(price == Baseline.bookPrice(Baseline.data(), shop.items().get(index).level()) && price > 0, "本の値段: " + price);
        Money.set(p, price - 1);
        T.check(!com.mmmo.economy.Shops.buy(p, shop, index), "お金が足りないのに買えた");
        Money.set(p, price);
        T.check(com.mmmo.economy.Shops.buy(p, shop, index) && Money.get(p) == 0, "本を買えない");
        int slot = p.getInventory().findSlotMatchingItem(com.mmmo.skill.SkillBookItem.of("revive"));
        T.check(slot >= 0, "買った本が持ち物に無い");
        net.minecraft.world.item.ItemStack book = p.getInventory().getItem(slot);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, book);
        book.use(helper.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        T.check(Progression.get(p).learned().equals(List.of("revive")) && p.getMainHandItem().isEmpty(), "本を使っても覚えない・減らない: " + Progression.get(p).learned());
        net.minecraft.world.item.ItemStack second = com.mmmo.skill.SkillBookItem.of("revive");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, second);
        second.use(helper.getLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        T.check(!p.getMainHandItem().isEmpty() && Progression.get(p).learned().size() == 1, "もう覚えている本が減った");
        helper.succeed();
    }

    /**
     * 人数の補正(依頼者の決定 2026-11-12): 敵の最大体力は「人数の比率 ÷ 1 人の比率」倍。ソロは今のまま、3 人で 2 倍、6 人で 3.8 倍。火力は変えない。
     * 人数は出した時に決まり、保存して読み直しても同じ。
     */
    @GameTest(template = "empty")
    public static void partyScalesMobHealth(GameTestHelper helper) {
        BaselineData d = Baseline.data();
        double[] want = {1.0, 1.5, 2.0, 2.6, 3.2, 3.8};
        for (int n = 1; n <= 6; n++) T.near(Baseline.partyHp(d, n), want[n - 1], 1e-9, n + " 人の体力の倍率");
        T.near(Baseline.partyHp(d, 0), 1.0, 1e-9, "0 人は 1 人と同じ");
        T.near(Baseline.partyHp(d, 9), 3.8, 1e-9, "表より多い人数は最後の値");
        Goblin g = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 3.5F, 2F, 3.5F);
        g.setMobLevel(5);
        double hp = g.getMaxHealth(), atk = g.getAttributeValue(Attributes.ATTACK_DAMAGE);
        g.setPartySize(3);
        T.near(g.getMaxHealth(), hp * 1.5, 1e-3, "3 人の最大体力(雑魚は増える分が半分: 2026-11-26)");
        T.near(g.getHealth(), g.getMaxHealth(), 1e-3, "体力は満タン");
        T.near(g.getAttributeValue(Attributes.ATTACK_DAMAGE), atk, 1e-6, "火力は人数で変わらない");
        CompoundTag tag = new CompoundTag();
        g.addAdditionalSaveData(tag);
        Goblin again = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 5.5F, 2F, 3.5F);
        again.readAdditionalSaveData(tag);
        again.applyStats(true);
        T.check(again.partySize() == 3 && again.mobLevel() == 5, "保存した人数とレベル: " + again.partySize() + " / " + again.mobLevel());
        T.near(again.getMaxHealth(), hp * 1.5, 1e-3, "読み直した後の最大体力");
        // ボスは表のまま、雑魚と精鋭は増える分が半分(依頼者の決定 2026-11-26)
        T.near(Baseline.partyHp(d, com.mmmo.core.balance.MobRole.BOSS, 4), 2.6, 1e-9, "ボスの 4 人");
        T.near(Baseline.partyHp(d, com.mmmo.core.balance.MobRole.ELITE, 4), 1.8, 1e-9, "精鋭の 4 人");
        T.near(Baseline.partyHp(d, com.mmmo.core.balance.MobRole.MINION, 6), 2.4, 1e-9, "雑魚の 6 人");
        // 野の敵: 出した時は 1 人分、最初に当てた人の組の人数で付け直す(体力の割合は保つ)
        ServerPlayer a = T.fakePlayer(helper, "phit_a"), b = T.fakePlayer(helper, "phit_b");
        for (ServerPlayer p : List.of(a, b)) {
            p.moveTo(helper.absoluteVec(new Vec3(3.5, 2, 5.5)));
            Parties.TEST_PLAYERS.put(p.getUUID(), p);
        }
        long now = helper.getLevel().getServer().overworld().getGameTime();
        T.check(Parties.BOOK.invite(a.getUUID(), b.getUUID(), now) == Result.OK && Parties.BOOK.accept(b.getUUID(), a.getUUID(), now) == Result.OK, "組めない");
        Goblin wild = helper.spawnWithNoFreeWill(ModEntityTypes.GOBLIN.get(), 7.5F, 2F, 3.5F);
        wild.setMobLevel(5);
        wild.setPartySize(1);
        wild.partyOnFirstHit();
        wild.setHealth(wild.getMaxHealth() * 0.5F);
        wild.invulnerableTime = 0;
        wild.hurt(helper.getLevel().damageSources().playerAttack(a), 0.01F);
        for (ServerPlayer p : List.of(a, b)) {
            Parties.BOOK.leave(p.getUUID());
            Parties.TEST_PLAYERS.remove(p.getUUID());
        }
        T.check(!wild.waitsPartyOnHit() && wild.partySize() == 2, "最初の一撃で組の人数にならない: " + wild.partySize());
        T.near(wild.getMaxHealth(), hp * 1.25, 1e-2, "2 人の野の敵の最大体力");
        T.near(wild.getHealth() / wild.getMaxHealth(), 0.5, 0.01, "体力の割合を保つ");
        g.setPartySize(99);
        T.check(g.partySize() == PartyBook.MAX, "人数の上限: " + g.partySize());
        helper.succeed();
    }

    /** 2026-11-23: クランの副リーダー・紋章・レベルと特典・週の依頼・作る費用。 */
    @GameTest(template = "empty")
    public static void clanOfficersLevelWeekly(GameTestHelper helper) {
        com.mmmo.party.Clans clans = new com.mmmo.party.Clans();
        List<UUID> u = new ArrayList<>();
        for (int k = 0; k < 4; k++) u.add(UUID.randomUUID());
        T.check(clans.create(u.get(0), "p0", "銀の鷹", 0) == com.mmmo.party.Clans.Result.OK, "作れない");
        UUID cid = clans.of(u.get(0)).id();
        for (int k = 1; k < 4; k++) clans.invite(u.get(0), u.get(k), 0);
        for (int k = 1; k < 4; k++) clans.accept(u.get(k), "p" + k, cid, 1);
        // 副リーダー: 誘える・メンバーを外せる・リーダーと副リーダーは外せない
        T.check(clans.toggleOfficer(u.get(1), u.get(2)) == com.mmmo.party.Clans.Result.NOT_LEADER, "メンバーが副リーダーを決めた");
        T.check(clans.toggleOfficer(u.get(0), u.get(1)) == com.mmmo.party.Clans.Result.OK && clans.of(u.get(1)).officer(u.get(1)), "副リーダーにならない");
        T.check(clans.toggleOfficer(u.get(0), u.get(2)) == com.mmmo.party.Clans.Result.OK, "2 人目の副リーダー");
        T.check(clans.kick(u.get(1), u.get(2)) == com.mmmo.party.Clans.Result.NOT_LEADER && clans.kick(u.get(1), u.get(0)) == com.mmmo.party.Clans.Result.NOT_LEADER, "副リーダーが副リーダー・リーダーを外せた");
        T.check(clans.kick(u.get(1), u.get(3)) == com.mmmo.party.Clans.Result.OK && clans.of(u.get(3)) == null, "副リーダーがメンバーを外せない");
        T.check(clans.invite(u.get(1), u.get(3), 0) == com.mmmo.party.Clans.Result.OK, "副リーダーが誘えない");
        T.check(clans.toggleOfficer(u.get(0), u.get(2)) == com.mmmo.party.Clans.Result.OK && !clans.of(u.get(2)).officer(u.get(2)), "副リーダーを外せない");
        // 譲渡すると副リーダーから外れる
        T.check(clans.promote(u.get(0), u.get(1)) == com.mmmo.party.Clans.Result.OK && clans.of(u.get(1)).leader().equals(u.get(1)) && !clans.of(u.get(1)).officer(u.get(1)), "譲渡");
        // 紋章
        T.check(clans.setEmblem(u.get(1), 4, 6) == com.mmmo.party.Clans.Result.OK && clans.of(u.get(0)).emblemShape() == 4 && clans.of(u.get(0)).emblemColor() == 6, "紋章");
        T.check(clans.setEmblem(u.get(1), 8, 0) == com.mmmo.party.Clans.Result.BAD_EMBLEM && clans.setEmblem(u.get(0), 1, 1) == com.mmmo.party.Clans.Result.NOT_LEADER, "使えない紋章");
        // レベル
        T.check(com.mmmo.party.Clans.levelOf(0) == 1 && com.mmmo.party.Clans.levelOf(com.mmmo.party.Clans.LEVEL_EXP[1]) == 2 && com.mmmo.party.Clans.levelOf(Long.MAX_VALUE / 2) == com.mmmo.party.Clans.MAX_LEVEL, "レベルの表");
        T.check(clans.addExp(u.get(0), com.mmmo.party.Clans.LEVEL_EXP[2]) == 3 && clans.of(u.get(0)).level() == 3, "経験値でレベルが上がらない");
        // 週の依頼: 合計で進み、達成で貢献した人の一覧。週が変わると消える
        long now = com.mmmo.party.Clans.WEEK_MS * 100;
        int goal = com.mmmo.party.Clans.Weekly.DUNGEONS.goal;
        T.check(clans.advance(u.get(0), com.mmmo.party.Clans.Weekly.DUNGEONS, goal - 1, now).isEmpty(), "達成の前に報酬");
        List<UUID> done = clans.advance(u.get(2), com.mmmo.party.Clans.Weekly.DUNGEONS, 1, now);
        T.check(done.size() == 2 && done.contains(u.get(0)) && done.contains(u.get(2)), "貢献した人: " + done);
        T.check(clans.advance(u.get(0), com.mmmo.party.Clans.Weekly.DUNGEONS, 1, now).isEmpty(), "2 回達成した");
        clans.advance(u.get(0), com.mmmo.party.Clans.Weekly.KILLS, 1, now + com.mmmo.party.Clans.WEEK_MS);
        T.check(clans.of(u.get(0)).progress(com.mmmo.party.Clans.Weekly.DUNGEONS) == 0, "週が変わっても残る");
        // 作る費用(実体): 3000 ヴェル無いと作れない、作ると払う
        ServerPlayer p = T.fakePlayer(helper, "clan_cost");
        com.mmmo.party.Clans real = com.mmmo.party.Clans.get(helper.getLevel().getServer());
        if (real.of(p.getUUID()) != null) real.leave(p.getUUID());
        com.mmmo.economy.Money.set(p, com.mmmo.party.Clans.CREATE_COST - 1);
        T.check(com.mmmo.party.Clans.act(p, com.mmmo.party.ClanActionPayload.CREATE, p.getUUID(), "試しの組") == com.mmmo.party.Clans.Result.NO_MONEY, "お金が足りないのに作れた");
        com.mmmo.economy.Money.set(p, com.mmmo.party.Clans.CREATE_COST + 5);
        T.check(com.mmmo.party.Clans.act(p, com.mmmo.party.ClanActionPayload.CREATE, p.getUUID(), "試しの組") == com.mmmo.party.Clans.Result.OK && com.mmmo.economy.Money.get(p) == 5, "作る費用");
        T.check(com.mmmo.party.Clans.perkScale(p) == 1.0 + com.mmmo.party.Clans.PERK_STEP, "Lv1 の特典");
        real.leave(p.getUUID());
        helper.succeed();
    }
}
