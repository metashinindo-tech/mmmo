package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.economy.PeddlerDef;
import com.mmmo.economy.Peddlers;
import com.mmmo.economy.ShopDef;
import com.mmmo.economy.Shops;
import com.mmmo.passive.PassiveDef;
import com.mmmo.passive.PassiveLog;
import com.mmmo.passive.Passives;
import com.mmmo.quirk.QuirkLog;
import com.mmmo.quirk.Quirks;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** パッシブ(2026-11-16): 枠・効き目・多重詠唱・隠れスキル・奇行の枠・街ごとの書・露天商。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class PassiveGameTests {

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void passiveSlotsAndEffects(GameTestHelper helper) {
        // 数(通常 60・レア 20 + 代償 4・隠れ 20 + 代償 3)
        Map<String, Integer> n = new java.util.HashMap<>();
        for (PassiveDef d : Passives.DEFS.all().values()) n.merge(d.tier(), 1, Integer::sum);
        T.check(n.getOrDefault(PassiveDef.NORMAL, 0) == 104 && n.getOrDefault(PassiveDef.RARE, 0) == 28 && n.getOrDefault(PassiveDef.HIDDEN, 0) == 24, "数: " + n);
        ServerPlayer p = T.fakePlayer(helper, "passive_a");
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        p.setData(ModAttachments.QUIRKS, QuirkLog.NEW);
        // 覚えていない物は付けられない
        T.check(Passives.toggle(p, "normal_01") == Passives.Result.NOT_LEARNED, "覚えていないのに付く");
        // 通常の枠は 4(依頼者 2026-12-07「書で覚えるパッシブの上限 4」。初めから 4・依頼で増えない。開放の依頼は廃止)
        p.setData(ModAttachments.QUESTS, com.mmmo.quest.QuestLog.NEW);
        for (int i = 1; i <= 9; i++) Passives.learn(p, shop(i));
        for (int i = 1; i <= 4; i++) T.check(Passives.toggle(p, shop(i)) == Passives.Result.OK, "付けられない " + i);
        T.check(Passives.slots(p, PassiveDef.NORMAL) == 4 && Passives.toggle(p, shop(5)) == Passives.Result.FULL, "通常の枠が 4 を超える");
        // 前の版で 5 つ目から先に付けた物は、入った時に後ろから外す
        Passives.toggle(p, shop(5), true);
        Passives.toggle(p, shop(6), true);
        T.check(Passives.trimToSlots(p) && !Passives.log(p).on(shop(6)) && !Passives.log(p).on(shop(5)) && Passives.log(p).on(shop(4)), "枠を超えた物が外れない");
        T.check(Passives.SLOT_QUESTS.isEmpty() && com.mmmo.quest.QuestDefs.of("passive_slot_1") == null && com.mmmo.quest.QuestDefs.of("passive_slot_2") == null, "開放の依頼が残っている");
        // 外すと空く
        T.check(Passives.toggle(p, shop(1)) == Passives.Result.OK && !Passives.log(p).on(shop(1)), "外れない");
        T.check(Passives.toggle(p, shop(5)) == Passives.Result.OK, "空いた枠に付かない");
        // 能力値(HP の % は付けた時だけ)
        String hpId = null;
        for (Map.Entry<ResourceLocation, PassiveDef> e : Passives.DEFS.all().entrySet())
            if (PassiveDef.NORMAL.equals(e.getValue().tier()) && e.getValue().effects().stream().anyMatch(x -> x.type().equals("stat") && x.key().equals("hp"))) {
                hpId = e.getKey().getPath();
                break;
            }
        T.check(hpId != null, "HP のパッシブが無い");
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        com.mmmo.playerclass.Progression.applyStats(p, false);
        double before = p.getAttributeValue(Attributes.MAX_HEALTH);
        Passives.learn(p, hpId);
        Passives.toggle(p, hpId, true);   // 盤へ移したパッシブは確認用の force で付ける(2026-12-06)
        double after = p.getAttributeValue(Attributes.MAX_HEALTH);
        T.check(after > before, "HP が増えない " + before + " → " + after);
        Passives.toggle(p, hpId, true);
        T.check(Math.abs(p.getAttributeValue(Attributes.MAX_HEALTH) - before) < 1e-6, "外しても HP が戻らない");
        // 隠れスキル: 数が届くと覚える(回避 500 回 = hidden_01)
        PassiveDef h = Passives.def("hidden_01");
        Passives.count(p, h.counter(), h.need() - 1);
        T.check(!Passives.log(p).has("hidden_01"), "数が届く前に覚えた");
        Passives.count(p, h.counter(), 1);
        T.check(Passives.log(p).has("hidden_01"), "数が届いても覚えない");
        // 奇行は隠れの枠(隠れスキルと合わせて 2)。付けた時だけ効く
        Quirks.add(p, Quirks.FALL, Quirks.NEED.get(Quirks.FALL));
        Quirks.add(p, Quirks.BARE, Quirks.NEED.get(Quirks.BARE));
        T.check(!Quirks.has(p, Quirks.FALL), "付けていない奇行が効く");
        T.check(Passives.toggle(p, Passives.QUIRK + Quirks.FALL) == Passives.Result.OK && Quirks.has(p, Quirks.FALL), "奇行を付けても効かない");
        T.check(Passives.toggle(p, "hidden_01") == Passives.Result.OK, "隠れスキルが付かない");
        T.check(Passives.toggle(p, Passives.QUIRK + Quirks.BARE) == Passives.Result.FULL, "隠れの枠(奇行と共有)が 2 を超える");
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        p.setData(ModAttachments.QUIRKS, QuirkLog.NEW);
        com.mmmo.playerclass.Progression.applyStats(p, false);
        helper.succeed();
    }

    /** 多重詠唱: 付けた時だけ、威力 6 割で 2 回出る(回復のスキルの戻る量で見る。2026-11-16)。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void passiveMulticast(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "passive_b");
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        com.mmmo.skill.SkillDef heal = new com.mmmo.skill.SkillDef("", com.mmmo.skill.SkillDef.HEAL, false, 0, 0, 0.1F, 4, 0, 0, 0, 0, 0, 0, "", 0, java.util.Optional.empty());
        T.check(!Passives.multicast(p, heal, com.mmmo.combat.hit.HitGrade.LIGHT), "付けていないのに重なる");
        String id = null;
        for (Map.Entry<ResourceLocation, PassiveDef> e : Passives.DEFS.all().entrySet())
            if (e.getValue().effects().stream().anyMatch(x -> x.key().equals("multicast"))) id = e.getKey().getPath();
        T.check(id != null && PassiveDef.RARE.equals(Passives.def(id).tier()), "多重詠唱がレアに無い");
        Passives.learn(p, id);
        Passives.toggle(p, id);
        float max = p.getMaxHealth();
        p.setHealth(max * 0.5F);
        T.check(Passives.multicast(p, heal, com.mmmo.combat.hit.HitGrade.LIGHT), "付けても重ならない");
        T.near(p.getHealth(), max * 0.56, 1e-3, "1 回目は威力 6 割");
        com.mmmo.skill.SkillDef ultimate = new com.mmmo.skill.SkillDef("", com.mmmo.skill.SkillDef.HEAL, true, 0, 0, 0.1F, 4, 0, 0, 0, 0, 0, 0, "", 0, java.util.Optional.empty());
        T.check(!Passives.multicast(p, ultimate, com.mmmo.combat.hit.HitGrade.LIGHT), "必殺技まで重なる");
        helper.runAfterDelay(Passives.MULTICAST_DELAY + 4, () -> {
            T.near(p.getHealth(), max * 0.62, 1e-3, "2 回目も威力 6 割");
            p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
            helper.succeed();
        });
    }

    /** レアはサブクエを終えても書が貰える(1 つの依頼に 1 つ。違う依頼)。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void passiveQuestReward(GameTestHelper helper) {
        Set<String> quests = new HashSet<>();
        for (Map.Entry<ResourceLocation, PassiveDef> e : Passives.DEFS.all().entrySet()) {
            if (!PassiveDef.RARE.equals(e.getValue().tier())) continue;
            String q = e.getValue().quest();
            T.check(com.mmmo.quest.QuestDefs.LOADER.get(Mmmo.id(q)) != null && com.mmmo.quest.QuestDefs.LOADER.get(Mmmo.id(q)).chapter() == -1, "サブクエが無い " + e.getKey() + " " + q);
            T.check(quests.add(q), "同じサブクエに 2 つ " + q);
        }
        T.check(quests.size() == 28, "サブクエの数 " + quests.size());
        ServerPlayer p = T.fakePlayer(helper, "passive_c");
        p.getInventory().clearContent();
        String q = Passives.def("rare_10").quest();
        com.mmmo.quest.Secrets.onComplete(p, q);
        boolean got = false;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++)
            if ("rare_10".equals(p.getInventory().getItem(i).get(com.mmmo.core.registry.ModDataComponents.PASSIVE_BOOK.get()))) got = true;
        T.check(got, "サブクエ " + q + " で多重詠唱の書が貰えない");
        p.getInventory().clearContent();
        helper.succeed();
    }

    /** 街の書は通常、全部どこかの街で売る。露天商はレア(5 地域)。 */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void passiveShopsAndPeddlers(GameTestHelper helper) {
        ResourceLocation book = ModItems.PASSIVE_BOOK.getId();
        Set<Set<String>> towns = new HashSet<>();
        Set<String> sold = new HashSet<>();
        int count = 0;
        for (Map.Entry<ResourceLocation, ShopDef> e : Shops.LOADER.all().entrySet()) {
            if (e.getKey().getPath().endsWith("_scroll")) continue;   // 巻物屋の表は町の雑貨の元(会話からは開かない。2026-11-17)
            if (e.getKey().getPath().equals("sky_village")) continue;   // 天巣の隠れ里の店は珍しい書(レア)を売る(依頼者の指示 2026-11-22)
            Set<String> s = new HashSet<>();
            for (ShopDef.Entry g : e.getValue().items()) if (book.equals(g.item())) {
                T.check(PassiveDef.NORMAL.equals(Passives.def(g.skill()).tier()), "街でレア・隠れを売る " + e.getKey());
                T.check(Shops.price(com.mmmo.core.balance.Baseline.data(), g) > 0, "値段が無い " + g.skill());
                s.add(g.skill());
            }
            if (s.isEmpty()) continue;
            count++;
            towns.add(s);
            sold.addAll(s);
        }
        // 町ごとの組み合わせ(アクティブとパッシブを合わせて)が違う事は ShopKindsGameTests.scrollsAndPassivesAtGeneral で見る(2026-11-17)
        T.check(count > 0, "通常の書を売る街が無い");
        T.check(sold.size() == 103, "売っていない通常がある " + sold.size());
        for (String region : new String[] {"riefe", "elda", "calm", "glacie", "noct"}) {
            PeddlerDef d = Peddlers.LOADER.get(Mmmo.id(region));
            T.check(d != null && d.items().stream().anyMatch(i -> book.equals(i.goods().item()) && PassiveDef.RARE.equals(Passives.def(i.goods().skill()).tier())), "露天商にレアが無い " + region);
        }
        helper.succeed();
    }

    /** 街で売る(盤へ移していない)通常パッシブの k 番目(1 から。枠の試験用。2026-12-06)。 */
    private static String shop(int k) {
        java.util.List<String> ids = new java.util.ArrayList<>();
        for (ResourceLocation id : Passives.DEFS.all().keySet())
            if (PassiveDef.NORMAL.equals(Passives.def(id.getPath()).tier()) && !com.mmmo.skillboard.SkillBoard.isBoardPassive(id.getPath())) ids.add(id.getPath());
        java.util.Collections.sort(ids);
        return ids.get(k - 1);
    }

    /** 代償スキルの ID(tools/gen_passives.py の並び)。 */
    private static final String MANA_SHIELD = "rare_21", RECKLESS = "rare_22", GLASS = "rare_23", HEAVY = "rare_24", BLOOD = "hidden_21", FOCUS = "hidden_23";

    private static void wear(ServerPlayer p, String id) {
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        Passives.learn(p, id);
        T.check(Passives.toggle(p, id, true) == Passives.Result.OK, "付けられない " + id);   // 盤へ移した物もあるので force(2026-12-06)
    }

    /** 受ける傷(偽のプレイヤーは傷を受けないので、パッシブの掛け算だけを見る)。 */
    private static float hurt(ServerPlayer p, float amount) {
        p.setHealth(p.getMaxHealth());
        return Passives.incoming(p, null, amount);
    }

    /** 代償スキル(2026-11-16): 捨て身・鈍重の盾・魔力の盾・硝子の大砲・血の詠唱・一点集中。上乗せは上限の外。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void passiveTradeoffs(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "passive_d");
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        com.mmmo.playerclass.Progression.applyStats(p, false);
        float base = hurt(p, 4);
        T.near(base, 4, 1e-4, "何も付けない時の傷");
        // 捨て身: 受ける傷 +15%
        wear(p, RECKLESS);
        T.near(hurt(p, 4), base * 1.15, 0.02, "捨て身の受ける傷");
        // 鈍重の盾: 受ける傷 −15%(上限の外)・移動速度 −15%
        double speed = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        wear(p, HEAVY);
        T.near(hurt(p, 4), base * 0.85, 0.02, "鈍重の盾の受ける傷");
        T.check(p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) < speed, "鈍重の盾で遅くならない");
        // 魔力の盾: 3 割をマナで受ける
        wear(p, MANA_SHIELD);
        io.redspace.ironsspellbooks.api.magic.MagicData m = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p);
        m.setMana(50);
        float taken = hurt(p, 4);
        T.near(taken, base * 0.7, 0.02, "魔力の盾の体力の減り");
        T.near(m.getMana(), 50 - base * 0.3 * Passives.SHIELD_MANA, 0.05, "魔力の盾のマナの減り");
        // 軽減は全部足して 4 割まで(死線 20 + 鈍重の盾 15 + 鉄壁 3 + 鉄壁・改 4 = 42%。枠を無視して付けた形)
        String wall = null, wall2 = null, edge = null;
        for (Map.Entry<ResourceLocation, PassiveDef> e : Passives.DEFS.all().entrySet()) {
            for (PassiveDef.Effect x : e.getValue().effects()) {
                if (!x.type().equals("guard")) continue;
                if (x.key().equals("always") && Math.abs(x.value() - 0.03) < 1e-9) wall = e.getKey().getPath();
                if (x.key().equals("always") && Math.abs(x.value() - 0.04) < 1e-9) wall2 = e.getKey().getPath();
                if (x.key().equals("low_self") && Math.abs(x.value() - 0.20) < 1e-9) edge = e.getKey().getPath();
            }
        }
        T.check(wall != null && wall2 != null && edge != null, "鉄壁・死線が無い");
        p.setData(ModAttachments.PASSIVES, new PassiveLog(java.util.List.of(), java.util.List.of(wall, wall2, edge, HEAVY), Map.of()));
        p.setHealth(1);
        T.near(Passives.incoming(p, null, 4), 4 * (1 - Passives.CUT_CAP), 1e-3, "軽減が 4 割を超える");
        // 硝子の大砲: 最大体力 −40%
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        com.mmmo.playerclass.Progression.applyStats(p, false);
        double hp = p.getMaxHealth();
        wear(p, GLASS);
        T.near(p.getMaxHealth(), hp * 0.6, 0.6, "硝子の大砲の最大体力");
        // 血の詠唱: 足りないマナを体力で(1 マナ = 最大体力の 0.5%)。付けていなければ払えない
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        com.mmmo.playerclass.Progression.applyStats(p, false);
        p.setHealth(p.getMaxHealth());
        T.check(Passives.bloodHp(p, 10) < 0, "付けていないのに体力で払える");
        wear(p, BLOOD);
        T.near(Passives.bloodHp(p, 10), p.getMaxHealth() * 0.05, 1e-3, "血の詠唱の体力");
        p.setHealth(1);
        T.check(Passives.bloodHp(p, 10) < 0, "体力が足りないのに払える");
        // 一点集中: 枠 1・2 だけ
        wear(p, FOCUS);
        T.check(Passives.focusSlots(p) == 2, "一点集中の枠");
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        com.mmmo.playerclass.Progression.applyStats(p, false);
        p.setHealth(p.getMaxHealth());
        helper.succeed();
    }

    /** きっかけで発動(2026-11-16): 死神の手・疾走の勢い・魔力の反動・癒し手の心得・救いの手・聖職者の誓い。 */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void passiveTriggers(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "passive_e"), q = T.fakePlayer(helper, "passive_f");
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        q.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        // 疾走の勢い(normal_61): 3 体続けて倒すと速さ
        wear(p, "normal_61");
        Passives.onKillTriggers(p, false);
        Passives.onKillTriggers(p, false);
        T.check(!Passives.tempOn(p, "streak_speed"), "2 体で速くなった");
        Passives.onKillTriggers(p, false);
        T.check(Passives.tempOn(p, "streak_speed"), "3 体続けて倒しても速くならない");
        // 死神の手(rare_26): 会心で倒した時に動く(待ち時間の中身はゲームで確認)
        wear(p, "rare_26");
        Passives.onKillTriggers(p, true);
        // 魔力の反動(normal_62): マナが空でスキル → マナ回復が上がる
        wear(p, "normal_62");
        io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(p).setMana(0);
        Passives.onSkill(p);
        T.check(Passives.tempOn(p, "empty_regen"), "マナが空でも反動が出ない");
        // 癒し手の心得(normal_63): 仲間を回復すると必殺のゲージ +3
        wear(p, "normal_63");
        com.mmmo.skill.SkillRunner.setGauge(p, 0);
        Passives.onHealAlly(p);
        T.near(com.mmmo.skill.SkillRunner.gauge(p), 7, 0.01, "癒し手の心得のゲージ");   // 3 → 7(依頼者 2026-12-07)
        com.mmmo.skill.SkillRunner.setGauge(p, 0);
        // 救いの手(normal_64): 起こすと 2 人とも無敵(起こされた側は付けていなくても)
        wear(p, "normal_64");
        Passives.onRevive(p, q);
        T.check(Passives.invulnerable(p) && Passives.invulnerable(q), "救いの手で無敵にならない");
        // 聖職者の誓い(rare_25): 回復とバフ 1.5 倍・距離 2 倍
        wear(p, "rare_25");
        T.near(Passives.clericScale(p), 1.5, 1e-9, "聖職者の誓いの量");
        T.near(Passives.clericRange(p), 2, 1e-9, "聖職者の誓いの距離");
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        helper.succeed();
    }

    /** 地味にありがたい物(依頼者の指示 2026-11-17): 一息は戦っていない間だけ回復、しぶとさは状態異常を短く、拾い上手は引き寄せる、身軽・盾の手入れの値。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void comforts(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "comfort");
        p.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5)));
        p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        wear(p, "normal_66");   // 一息
        p.setHealth(p.getMaxHealth() * 0.5F);
        com.mmmo.passive.Comforts.fought(p);
        float hp = p.getHealth();
        com.mmmo.passive.Comforts.rest(p);
        T.check(p.getHealth() == hp, "戦っている間に一息で回復した");
        helper.runAfterDelay(com.mmmo.passive.Comforts.CALM_TICKS + 2, () -> {
            com.mmmo.passive.Comforts.rest(p);
            T.check(p.getHealth() > hp, "戦っていない間に一息で回復しない");
            // しぶとさ: 毒が短くなる
            wear(p, "normal_72");
            p.removeAllEffects();
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.mmmo.core.registry.ModEffects.POISON, 100, 0));
            var e = p.getEffect(com.mmmo.core.registry.ModEffects.POISON);
            T.check(e != null && e.getDuration() <= 76, "しぶとさで毒が短くならない: " + (e == null ? null : e.getDuration()));
            p.removeAllEffects();
            // 拾い上手: 3 マス先の落とし物が寄ってくる
            wear(p, "normal_67");
            net.minecraft.world.entity.item.ItemEntity it = new net.minecraft.world.entity.item.ItemEntity(helper.getLevel(), p.getX() + 3, p.getY(), p.getZ(), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
            it.setNoPickUpDelay();
            helper.getLevel().addFreshEntity(it);
            T.check(com.mmmo.passive.Comforts.pull(p, Passives.special(p, "pickup")) >= 1 && it.getDeltaMovement().x < 0, "拾い上手で寄ってこない");
            it.discard();
            wear(p, "normal_73");
            T.near(Passives.special(p, "dodge_mana"), 0.10, 1e-9, "身軽");
            wear(p, "normal_78");
            T.near(Passives.special(p, "guard_mana"), 0.10, 1e-9, "盾の手入れ");
            p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
            helper.succeed();
        });
    }

    /** 不死鳥(隠れ。依頼者の指示 2026-11-17): 1 割を切ると回復が始まり、3 割で止まる。2 割からは始まらない。 */
    @GameTest(template = "empty")
    public static void phoenix(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "phoenix");
        wear(p, "hidden_24");
        float max = p.getMaxHealth();
        p.setHealth(max * 0.2F);
        com.mmmo.passive.Comforts.phoenix(p);
        T.check(p.getHealth() == max * 0.2F && !com.mmmo.passive.Comforts.rising(p), "2 割から回復が始まった");
        p.setHealth(max * 0.05F);
        for (int i = 0; i < 20; i++) com.mmmo.passive.Comforts.phoenix(p);
        T.check(!com.mmmo.passive.Comforts.rising(p) && p.getHealth() >= max * 0.3F - 1e-3 && p.getHealth() < max * 0.36F, "3 割で止まらない: " + p.getHealth() / max);
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        helper.succeed();
    }

    /** ジョブと相性のいい物(依頼者の指示 2026-11-17)の数値と条件。 */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void jobSynergy(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "synergy");
        p.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5)));
        net.minecraft.world.entity.monster.Zombie z = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 2.5F, 2F, 4.5F);
        net.minecraft.world.entity.animal.Pig pig = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, 4.5F, 2F, 2.5F);
        T.check(Passives.undead(z) && !Passives.undead(pig), "亡者の札");
        // 獲物の弱み: 状態異常の敵へだけ会心率
        wear(p, "normal_87");
        T.near(Passives.critBonus(p, pig), 0, 1e-9, "状態異常の無い敵へ獲物の弱み");
        pig.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.mmmo.core.registry.ModEffects.POISON, 100, 0));
        T.near(Passives.critBonus(p, pig), 0.15, 1e-9, "状態異常の敵へ獲物の弱み");
        // 剛体: 当ててから 1 秒だけ
        wear(p, "normal_80");
        float none = Passives.incoming(p, null, 100F);
        T.near(none, 100F, 1e-3, "攻撃していないのに剛体");
        pig.hurt(p.damageSources().playerAttack(p), 1F);
        T.near(Passives.incoming(p, null, 100F), 85F, 1e-3, "攻撃中の剛体");
        // 慈愛・速射・魔力還流・連撃の極意の値
        wear(p, "normal_83");
        T.near(Passives.healScale(p), 1.30, 1e-9, "慈愛");   // 15 → 30%(依頼者 2026-12-07)
        wear(p, "normal_82");
        T.check(com.mmmo.combat.weapon.BowCharge.heldFor(p, 8) == 10, "速射: " + com.mmmo.combat.weapon.BowCharge.heldFor(p, 8));
        // 呪印: 最後に傷を与えたプレイヤーの分だけ状態異常の傷が増える
        wear(p, "normal_88");
        pig.setLastHurtByPlayer(p);
        pig.setLastHurtByMob(p);
        T.near(Passives.statusDamageScale(pig), 1.2F, 1e-6, "呪印");
        // 呪いの糧: 状態異常の敵を倒すと回復
        wear(p, "normal_93");
        p.setHealth(p.getMaxHealth() * 0.5F);
        float hp = p.getHealth();
        Passives.onKill(p, pig, p.damageSources().playerAttack(p));
        T.check(p.getHealth() > hp, "呪いの糧で回復しない");
        // 首狩の刃: 雑魚には効かない
        wear(p, "normal_99");
        T.near(Passives.critDamageBonus(p, pig), 0, 1e-9, "雑魚へ首狩の刃");
        p.setData(ModAttachments.PASSIVES, PassiveLog.NEW);
        z.discard();
        pig.discard();
        helper.succeed();
    }
}
