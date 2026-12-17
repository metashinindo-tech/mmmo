package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.quirk.QuirkLog;
import com.mmmo.quirk.Quirks;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 奇行スキル(行動の数で覚える・効き目)。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class QuirkGameTests {

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void quirksLearnAndWork(GameTestHelper helper) {
        ServerPlayer p = T.fakePlayer(helper, "quirk_a");
        p.setData(ModAttachments.QUIRKS, QuirkLog.NEW);
        // 奇行は隠れの枠に付けた時だけ効く(2026-11-16)。ここでは全部を付けた形で効き目を見る(枠の数は PassiveGameTests)
        p.setData(ModAttachments.PASSIVES, new com.mmmo.passive.PassiveLog(java.util.List.of(),
                Quirks.NEED.keySet().stream().map(k -> com.mmmo.passive.Passives.QUIRK + k).toList(), java.util.Map.of()));
        T.check(Quirks.NEED.size() == 11, "奇行スキルの数: " + Quirks.NEED.size());
        // 数が届くまでは覚えない
        Quirks.add(p, Quirks.FALL, Quirks.NEED.get(Quirks.FALL) - 1);
        T.check(!Quirks.has(p, Quirks.FALL), "数が届く前に覚えた");
        Quirks.add(p, Quirks.FALL, 1);
        T.check(Quirks.has(p, Quirks.FALL), "数が届いても覚えない");
        // 落下の傷が半分、他の傷は変わらない
        T.check(Quirks.taken(p, helper.getLevel().damageSources().fall()) == Quirks.FALL_TAKEN && Quirks.taken(p, helper.getLevel().damageSources().generic()) == 1, "落下の達人の傷");
        // 素手の覇者: 武器を持たない時だけ
        Quirks.add(p, Quirks.BARE, 1);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        double bare = Quirks.dealt(p, p);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        T.check(bare >= Quirks.BARE_DEALT && Quirks.dealt(p, p) < Quirks.BARE_DEALT, "素手の覇者: " + bare);
        // 効き目の倍率
        for (String id : new String[] {Quirks.GLUTTON, Quirks.HOARD, Quirks.GATHER, Quirks.WALK}) Quirks.add(p, id, Quirks.NEED.get(id));
        T.check(Quirks.mealTime(p) > 1 && Quirks.velScale(p) > 1 && Quirks.gatherScale(p) > 1, "効き目の倍率");
        T.check(p.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(Quirks.WALK_ID), "放浪者の速さ");
        // 覚えていない人には効かない
        ServerPlayer q = T.fakePlayer(helper, "quirk_b");
        q.setData(ModAttachments.QUIRKS, QuirkLog.NEW);
        T.check(Quirks.mealTime(q) == 1 && Quirks.velScale(q) == 1 && Quirks.gatherScale(q) == 1, "覚えていないのに効く");
        // 消した奇行スキル(不死身)は、古い記録から外れる(覚えた記録・隠れの枠。2026-12-08)
        q.setData(ModAttachments.QUIRKS, new QuirkLog(QuirkLog.VERSION, java.util.Map.of("undying", 10L), java.util.List.of("undying", Quirks.FALL)));
        q.setData(ModAttachments.PASSIVES, com.mmmo.passive.PassiveLog.NEW.equip(com.mmmo.passive.Passives.QUIRK + "undying"));
        Quirks.dropRemoved(q);
        T.check(Quirks.log(q).learned().equals(java.util.List.of(Quirks.FALL)) && Quirks.log(q).count("undying") == 0
                && !q.getData(ModAttachments.PASSIVES).on(com.mmmo.passive.Passives.QUIRK + "undying") && !Quirks.NEED.containsKey("undying"), "消した奇行スキルが残る");
        q.setData(ModAttachments.QUIRKS, QuirkLog.NEW);
        q.setData(ModAttachments.PASSIVES, com.mmmo.passive.PassiveLog.NEW);
        // 金は稼いだ分で数える
        com.mmmo.economy.Money.add(q, 100);
        T.check(Quirks.log(q).count(Quirks.HOARD) == 100, "稼いだヴェルを数えない");
        p.setData(ModAttachments.QUIRKS, QuirkLog.NEW);
        p.setData(ModAttachments.PASSIVES, com.mmmo.passive.PassiveLog.NEW);
        Quirks.refresh(p);
        q.setData(ModAttachments.QUIRKS, QuirkLog.NEW);
        // バニラの固定の傷は体力の割合(傷 × 最大体力 ÷ 20。2026-12-14)。本作の傷・敵・奈落には掛けない。毒は体力 1 で止める
        ServerPlayer env = T.fakePlayer(helper, "env_hurt");
        env.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400);
        env.setHealth(400);
        var ds = helper.getLevel().damageSources();
        float k = env.getMaxHealth() / com.mmmo.combat.EnvHurt.VANILLA_HP;
        T.near(com.mmmo.combat.EnvHurt.scaled(env, ds.onFire(), 1F), k, 1e-3, "炎上");
        T.near(com.mmmo.combat.EnvHurt.scaled(env, ds.lava(), 4F), 4 * k, 1e-3, "溶岩");
        T.near(com.mmmo.combat.EnvHurt.scaled(env, ds.fall(), 3F), 3 * k, 1e-3, "落下");
        T.near(com.mmmo.combat.EnvHurt.scaled(env, ds.drown(), 2F), 2 * k, 1e-3, "溺れ");
        T.near(com.mmmo.combat.EnvHurt.scaled(env, ds.wither(), 1F), k, 1e-3, "衰弱");
        T.near(com.mmmo.combat.EnvHurt.scaled(env, ds.generic(), 1F), 1, 1e-6, "ほかの傷に掛かった");
        T.near(com.mmmo.combat.EnvHurt.scaled(env, ds.fellOutOfWorld(), 4F), 4, 1e-6, "奈落に掛かった");
        T.near(com.mmmo.combat.EnvHurt.scaled(env, ds.magic(), 1F), 1, 1e-6, "毒でない魔法の傷に掛かった");
        env.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 100, 0));
        T.near(com.mmmo.combat.EnvHurt.scaled(env, ds.magic(), 1F), k, 1e-3, "毒(MAGIC に戻った時)");
        // バニラの毒の効果は neoforge:poison の傷を与える(PoisonMobEffect)。効果のティックが与える傷と同じ種類で確かめる
        var poisonSrc = new net.minecraft.world.damagesource.DamageSource(helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                .getHolderOrThrow(net.neoforged.neoforge.common.NeoForgeMod.POISON_DAMAGE));
        T.near(com.mmmo.combat.EnvHurt.scaled(env, poisonSrc, 1F), k, 1e-3, "毒(neoforge:poison)");
        env.setHealth(10);
        T.near(com.mmmo.combat.EnvHurt.scaled(env, poisonSrc, 1F), 9, 1e-3, "毒が体力 1 で止まらない");
        com.mmmo.mob.kinds.Goblin gob = helper.spawnWithNoFreeWill(com.mmmo.core.registry.ModEntityTypes.GOBLIN.get(), 3.5F, 2F, 3.5F);
        T.near(com.mmmo.combat.EnvHurt.scaled(gob, ds.onFire(), 1F), 1, 1e-6, "敵に掛かった");
        helper.succeed();
    }
}
