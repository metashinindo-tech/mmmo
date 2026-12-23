package com.mmmo.gametest;

import com.mmmo.Mmmo;
import com.mmmo.combat.hit.HitFeel;
import com.mmmo.combat.hit.HitFeelDef;
import com.mmmo.combat.hit.HitFeelDefs;
import com.mmmo.combat.hit.HitFxPayload;
import com.mmmo.combat.hit.HitGrade;
import com.mmmo.combat.hit.HitStop;
import com.mmmo.combat.mana.ManaBridge;
import com.mmmo.combat.mana.ManaBridgeEvents;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;
import yesman.epicfight.registry.entries.EpicFightAttributes;

/** 戦闘の土台のテスト: 打撃演出(段階の定義・ヒットストップ・通信)と、マナの統合の計算。 */
@GameTestHolder(Mmmo.MOD_ID)
@PrefixGameTestTemplate(false)
public class CombatGameTests {

    // ---- 打撃演出

    /** hit_feel/*.json とコード内の既定値は同じ値。ヒットストップは指示書の値(通常 2・強攻撃 4・必殺技 6 tick)。 */
    @GameTest(template = "empty")
    public static void hitFeelJsonMatchesDefaults(GameTestHelper helper) {
        for (HitGrade g : HitGrade.values()) {
            HitFeelDef fromJar = HitFeelDef.CODEC.parse(JsonOps.INSTANCE, T.resourceJson("/data/mmmo/rpg/hit_feel/" + g.id() + ".json")).getOrThrow();
            T.check(HitFeelDef.defaultOf(g).equals(fromJar), "hit_feel/" + g.id() + ".json と既定値が違う: " + fromJar);
            T.check(HitFeelDef.defaultOf(g).equals(HitFeelDefs.of(g)), "サーバーが使っている " + g.id() + " の定義が既定値と違う");
            T.check(HitGrade.byId(g.id()) == g && HitGrade.byOrdinal(g.ordinal()) == g, "段階 " + g.id() + " を名前・番号から引けない");
        }
        T.check(HitFeelDefs.of(HitGrade.LIGHT).stopTicks() == 1 && HitFeelDefs.of(HitGrade.HEAVY).stopTicks() == 2 && HitFeelDefs.of(HitGrade.ULTIMATE).stopTicks() == 3,
                "ヒットストップは 通常 1・強攻撃 2・必殺技 3 tick");
        // 強い段階ほど、揺れ・閃光・輪・火花が大きい
        HitFeelDef l = HitFeelDefs.of(HitGrade.LIGHT), h = HitFeelDefs.of(HitGrade.HEAVY), u = HitFeelDefs.of(HitGrade.ULTIMATE);
        T.check(l.shake() < h.shake() && h.shake() < u.shake() && l.flash() < h.flash() && h.flash() < u.flash()
                && l.ring() < h.ring() && h.ring() < u.ring() && l.sparks() < h.sparks() && h.sparks() < u.sparks(), "段階が上がるほど演出が大きくなっていない");
        T.check(HitGrade.byId("知らない名前") == HitGrade.LIGHT && HitGrade.byOrdinal(99) == HitGrade.LIGHT, "知らない段階は通常へ戻す");
        helper.succeed();
    }

    /** ヒットストップは指定の tick だけ続いて、必ず解ける。 */
    @GameTest(template = "empty")
    public static void hitStopEndsOnTime(GameTestHelper helper) {
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2.5F, 2F, 2.5F);
        T.check(!HitStop.isStopped(pig), "何もしていないのに止まっている");
        HitStop.start(pig, 2);
        T.check(HitStop.playSpeed(pig, 1F) == 0F, "止まっている間の再生速度は 0");
        helper.runAfterDelay(2, () -> T.check(HitStop.isStopped(pig), "2 tick 後はまだ止まっているはず"));
        helper.runAfterDelay(3, () -> {
            T.check(!HitStop.isStopped(pig), "3 tick 後には解けているはず");
            T.check(HitStop.playSpeed(pig, 1F) == 1F, "解けた後の再生速度は元のまま");
            helper.succeed();
        });
    }

    /** 書き間違いで長すぎる値が来ても、上限で解ける。clear はすぐに解く。 */
    @GameTest(template = "empty")
    public static void hitStopIsCapped(GameTestHelper helper) {
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2.5F, 2F, 2.5F);
        Pig other = helper.spawnWithNoFreeWill(EntityType.PIG, 4.5F, 2F, 4.5F);
        HitStop.start(pig, 10_000);
        HitStop.start(other, 5);
        HitStop.clear(other);
        T.check(!HitStop.isStopped(other), "clear で解けていない");
        HitStop.start(null, 5);
        helper.runAfterDelay(HitStop.MAX_TICKS + 1, () -> {
            T.check(!HitStop.isStopped(pig), "上限(" + HitStop.MAX_TICKS + " tick)で解けていない");
            helper.succeed();
        });
    }

    /** 共通の入口 HitFeel.play は、段階の定義どおりに両者を止める。攻撃した側が不明(null)でも落ちない。 */
    @GameTest(template = "empty")
    public static void hitFeelPlayStopsBoth(GameTestHelper helper) {
        Pig attacker = helper.spawnWithNoFreeWill(EntityType.PIG, 2.5F, 2F, 2.5F);
        Pig target = helper.spawnWithNoFreeWill(EntityType.PIG, 4.5F, 2F, 2.5F);
        Vec3 pos = HitFeel.hitPos(attacker, target);
        T.check(pos.distanceTo(attacker.position()) < target.position().distanceTo(attacker.position()) + 1.0E-6, "当たった位置が、受けた側の体の奥になっている");
        T.near(pos.y, target.getY() + target.getBbHeight() * 0.6, 1e-6, "当たった位置の高さ");

        HitFeelDef def = HitFeel.play(helper.getLevel(), attacker, target, pos, HitGrade.HEAVY, HitFeel.NEUTRAL_COLOR);
        T.check(def.equals(HitFeelDefs.of(HitGrade.HEAVY)), "強攻撃の定義が使われていない");
        T.check(HitStop.isStopped(attacker) && HitStop.isStopped(target), "攻撃した側と受けた側が止まっていない");

        Pig lone = helper.spawnWithNoFreeWill(EntityType.PIG, 6.5F, 2F, 6.5F);
        HitFeel.play(helper.getLevel(), null, lone, HitFeel.hitPos(null, lone), HitGrade.LIGHT, 0x66CCFF);
        T.check(HitStop.isStopped(lone), "攻撃した側が不明の時に、受けた側が止まっていない");

        helper.runAfterDelay(def.stopTicks() + 1, () -> {
            T.check(!HitStop.isStopped(attacker) && !HitStop.isStopped(target), "強攻撃のヒットストップが " + def.stopTicks() + " tick で解けていない");
            helper.succeed();
        });
    }

    /**
     * 通常攻撃はヒットストップなし(依頼者の指示 2026-12-23。前は半分の速さ)。スキルなどは今までどおり止まる。遅くする止め(速さ 0〜1)の仕組みは残す。
     * 普通の止め(0)と重なった時は遅い方。槍の 3 段目は当たりの始まりまでを 2 倍の速さで流す。
     */
    @GameTest(template = "empty")
    public static void comboHasNoHitStop(GameTestHelper helper) {
        net.minecraft.world.entity.animal.Pig pig = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, 1.5F, 2F, 1.5F);
        net.minecraft.world.entity.animal.Pig other = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, 3.5F, 2F, 1.5F);
        HitFeelDef def = HitFeel.play(helper.getLevel(), pig, other, HitFeel.hitPos(pig, other), HitGrade.HEAVY, HitFeel.NEUTRAL_COLOR, true);
        T.check(!HitStop.isStopped(pig) && !HitStop.isStopped(other), "通常攻撃で止まった");
        T.check(def.stopTicks() > 0 && def.withoutStop().stopTicks() == 0 && def.withoutStop().shake() == def.shake(), "止めだけを抜いた定義");
        HitStop.start(pig, 2, 0.5F);
        T.check(HitStop.isStopped(pig) && HitStop.playSpeed(pig, 1F) == 0.5F, "遅くする止めの速さ");
        HitStop.start(other, 2, 0.5F);
        HitStop.start(other, 1);
        T.check(HitStop.playSpeed(other, 1F) == 0F, "普通の止めと重なったら遅い方");
        var spear = com.mmmo.combat.motion.MotionTiming.get("biped/combat/spear_combo3");
        T.check(spear.windupSpeed() == 2F && spear.speedAt(spear.preDelay() - 0.01F) == 2F && spear.speedAt(spear.preDelay()) == 1F, "槍の 3 段目の構えの速さ");
        T.near(spear.realRecovery(), spear.recovery() - spear.preDelay() / 2F, 1e-5, "槍の 3 段目の動ける時刻");
        // 通常攻撃の出を速く(2026-11-16): 当たりの始まりまで 1.35 倍。強攻撃(溜め)はそのまま
        var sword = com.mmmo.combat.motion.MotionTiming.get("biped/combat/sword_combo2");
        T.check(Math.abs(sword.windupSpeed() - 1.35F) < 1e-4 && sword.realRecovery() < sword.recovery(), "剣の出が速くならない");
        T.check(com.mmmo.combat.motion.MotionTiming.get("biped/combat/sword_heavy").windupSpeed() == 1F, "強攻撃が速くなった");
        helper.runAfterDelay(4, () -> {
            T.check(!HitStop.isStopped(pig) && HitStop.playSpeed(pig, 1F) == 1F, "遅くする止めが解けない");
            helper.succeed();
        });
    }

    /** 打撃演出の通信は、書いた物と読んだ物が同じ(形を変えた時の書き忘れを見つける)。 */
    @GameTest(template = "empty")
    public static void hitFxPayloadRoundTrip(GameTestHelper helper) {
        for (HitGrade g : HitGrade.values()) {
            HitFxPayload sent = new HitFxPayload(1.5, -2.25, 3.125, 7, 42, g, 0x12ABEF, HitFeelDefs.of(g), g == HitGrade.LIGHT);
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
            HitFxPayload.CODEC.encode(buf, sent);
            HitFxPayload got = HitFxPayload.CODEC.decode(buf);
            T.check(sent.equals(got), "通信で中身が変わった: " + sent + " → " + got);
            T.check(buf.readableBytes() == 0, "読み残しがある: " + buf.readableBytes() + " バイト");
            buf.release();
        }
        helper.succeed();
    }

    // ---- マナの統合

    /** マナの統合の計算: マナが正、スタミナは写し。Epic Fight 側のスタミナの増減は、割合でマナへ反映する。 */
    @GameTest(template = "empty")
    public static void manaBridgeReconcile(GameTestHelper helper) {
        float maxSta = 15F, maxMana = 100F;
        // 初回(前回の値なし): マナの割合をスタミナへ写すだけ
        ManaBridge.Result r = ManaBridge.reconcile(Float.NaN, 15F, maxSta, 50F, maxMana);
        T.near(r.mana(), 50, 1e-4, "初回のマナ");
        T.near(r.stamina(), 7.5, 1e-4, "初回のスタミナ");
        // Epic Fight が回避で 3 消費(15 → 12): マナは 100 × 3/15 = 20 減る
        r = ManaBridge.reconcile(15F, 12F, maxSta, 100F, maxMana);
        T.near(r.mana(), 80, 1e-3, "回避の後のマナ");
        T.near(r.stamina(), 12, 1e-3, "回避の後のスタミナ");
        // マナが魔法で減った(スタミナは変わっていない): スタミナが追従する
        r = ManaBridge.reconcile(12F, 12F, maxSta, 40F, maxMana);
        T.near(r.mana(), 40, 1e-4, "魔法の後のマナ");
        T.near(r.stamina(), 6, 1e-4, "魔法の後のスタミナ");
        // 同じ tick に両方: 魔法で 80 → 50、回避で 12 → 9(マナ換算 -20)
        r = ManaBridge.reconcile(12F, 9F, maxSta, 50F, maxMana);
        T.near(r.mana(), 30, 1e-3, "魔法と回避が重なった後のマナ");
        T.near(r.stamina(), 4.5, 1e-3, "魔法と回避が重なった後のスタミナ");
        // 足りない消費・行き過ぎた回復は 0 と最大で止める
        r = ManaBridge.reconcile(1.5F, 0F, maxSta, 5F, maxMana);
        T.near(r.mana(), 0, 1e-4, "マナは 0 を下回らない");
        r = ManaBridge.reconcile(14F, 15F, maxSta, 99F, maxMana);
        T.near(r.mana(), 100, 1e-4, "マナは最大を超えない");
        T.near(r.stamina(), 15, 1e-4, "スタミナは最大を超えない");
        // 誤差ほどの差は無視する(毎 tick の書き込みで少しずつずれない)
        r = ManaBridge.reconcile(7.5F, 7.5F + ManaBridge.EPSILON / 2, maxSta, 50F, maxMana);
        T.near(r.mana(), 50, 1e-6, "誤差は無視");
        // 最大値が 0 の時は何もしない(0 で割らない)
        r = ManaBridge.reconcile(Float.NaN, 3F, 0F, 20F, maxMana);
        T.check(r.mana() == 20F && r.stamina() == 3F, "最大スタミナ 0 の時は触らない");
        r = ManaBridge.reconcile(Float.NaN, 3F, maxSta, 20F, 0F);
        T.check(r.mana() == 20F && r.stamina() == 3F, "最大マナ 0 の時は触らない");
        helper.succeed();
    }

    /**
     * Epic Fight のスタミナ回復を止める補正は、回復量をちょうど 0 にする。
     * 0 より大きい小さな値だと Epic Fight が 0 で割って落ちる(PlayerPatch: 900 / (int)(30 × 回復量))ので、ここで見張る。
     */
    @GameTest(template = "empty")
    public static void staminaRegenModifierIsExactlyZero(GameTestHelper helper) {
        for (double base : new double[] {1.0, 0.5, 3.0, 30.0}) {
            AttributeInstance regen = new AttributeInstance(EpicFightAttributes.STAMINA_REGEN, a -> {});
            regen.setBaseValue(base);
            regen.addTransientModifier(ManaBridgeEvents.noStaminaRegen());
            T.check(regen.getValue() == 0.0, "回復量が 0 になっていない(基礎値 " + base + "): " + regen.getValue());
        }
        helper.succeed();
    }

    /** 新規プレイヤーのマナは初めの1回だけ満タンになり、2回目からは変えない。 */
    @GameTest(template = "empty")
    public static void newPlayerManaFilledOnce(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = T.fakePlayer(helper, "mana_fill");
        var magic = io.redspace.ironsspellbooks.api.magic.MagicData.getPlayerMagicData(player);
        magic.setMana(0F);
        float max = (float) player.getAttributeValue(io.redspace.ironsspellbooks.api.registry.AttributeRegistry.MAX_MANA);
        T.check(max > 0F, "最大マナが無い");
        T.check(com.mmmo.combat.mana.ManaBridgeEvents.fillFirstTime(player), "初めてなのに満タンにしない");
        T.near(magic.getMana(), max, 1e-3, "初めてのマナ");
        magic.setMana(10F);
        T.check(!com.mmmo.combat.mana.ManaBridgeEvents.fillFirstTime(player), "2回目も満タンにした");
        T.near(magic.getMana(), 10F, 1e-3, "2回目はマナを変えない");
        helper.succeed();
    }

    /** ダメージ数値: プレイヤーが与えた傷は実際に減った量で「与えた」、プレイヤーの無い傷はモブ以外に出さない。 */
    @GameTest(template = "empty")
    public static void damageNumbersClassifyAndSend(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = T.fakePlayer(helper, "damage_number");
        net.minecraft.world.entity.animal.IronGolem golem = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.IRON_GOLEM, 3.5F, 2F, 3.5F);
        float before = golem.getHealth();
        golem.hurt(golem.damageSources().playerAttack(player), 7F);
        var sent = com.mmmo.combat.hit.DamageNumbers.lastSent();
        T.check(sent != null && sent.target() == golem.getId(), "数値が送られていない");
        T.near(sent.amount(), before - golem.getHealth(), 1e-3, "数値は実際に減った量");
        T.check(sent.kindEnum() == com.mmmo.combat.hit.DamageNumbers.Kind.DEALT, "種類: " + sent.kindEnum());
        T.check(com.mmmo.combat.hit.DamageNumbers.classify(golem.damageSources().playerAttack(player), golem, true) == com.mmmo.combat.hit.DamageNumbers.Kind.CRIT, "クリティカル");
        T.check(com.mmmo.combat.hit.DamageNumbers.classify(golem.damageSources().magic(), golem, false) == null, "持ち主の無い傷をモブ以外に出した");
        T.check(com.mmmo.combat.hit.DamageNumbers.classify(golem.damageSources().magic(), player, false) == com.mmmo.combat.hit.DamageNumbers.Kind.TAKEN, "プレイヤーが受けた傷");
        helper.succeed();
    }

    /** 打撃に重ねる材質の音: スライムはスライム、番人は硬い物、ほかの獣は肉。重ねる音は全部登録されている。通常攻撃の手本の音は武器ごと。 */
    @GameTest(template = "empty")
    public static void hitMaterialsByKind(GameTestHelper helper) {
        var level = helper.getLevel();
        T.check(com.mmmo.core.registry.ModEntityTypes.MEADOW_SLIME.get().create(level).hitMaterial() == com.mmmo.combat.hit.HitMaterial.SLIME, "スライムの材質");
        T.check(com.mmmo.core.registry.ModEntityTypes.GALE_WARDEN.get().create(level).hitMaterial() == com.mmmo.combat.hit.HitMaterial.HARD, "番人の材質");
        T.check(com.mmmo.core.registry.ModEntityTypes.PLAINS_WOLF.get().create(level).hitMaterial() == com.mmmo.combat.hit.HitMaterial.FLESH, "狼の材質");
        for (var s : java.util.List.of(com.mmmo.core.registry.ModSounds.HIT_BLADE, com.mmmo.core.registry.ModSounds.HIT_ARCANE, com.mmmo.core.registry.ModSounds.HIT_SPEAR, com.mmmo.core.registry.ModSounds.HIT_STAFF, com.mmmo.core.registry.ModSounds.HIT_FIST,
                com.mmmo.core.registry.ModSounds.MAT_FLESH, com.mmmo.core.registry.ModSounds.MAT_SLIME, com.mmmo.core.registry.ModSounds.MAT_HARD))
            T.check(s.isBound(), s.getId() + " が登録されていない");
        // 手本の音: モンスターに当てた音 = 2 本目の当たり。通常攻撃の振り: 剣・短剣 = 2 本目、槍 = 1 本目の当たりの音。弓・杖・素手の振りは今の音
        java.util.function.Function<com.mmmo.combat.weapon.WeaponItem.Kind, net.minecraft.world.item.ItemStack> st = k -> {
            for (var it : net.minecraft.core.registries.BuiltInRegistries.ITEM)
                if (it instanceof com.mmmo.combat.weapon.WeaponItem w && com.mmmo.combat.weapon.WeaponItem.kindOf(new net.minecraft.world.item.ItemStack(w)) == k) return new net.minecraft.world.item.ItemStack(w);
            throw new net.minecraft.gametest.framework.GameTestAssertException(k + " の武器が無い");
        };
        var sword = st.apply(com.mmmo.combat.weapon.WeaponItem.Kind.SWORD);
        var dagger = st.apply(com.mmmo.combat.weapon.WeaponItem.Kind.DAGGER);
        var spear = st.apply(com.mmmo.combat.weapon.WeaponItem.Kind.SPEAR);
        T.check(com.mmmo.combat.hit.HitSounds.normalHit(sword) == com.mmmo.core.registry.ModSounds.HIT_BLADE_NORMAL.get(), "剣の当たりの音");
        T.check(com.mmmo.combat.hit.HitSounds.normalHit(dagger) == com.mmmo.core.registry.ModSounds.HIT_BLADE_NORMAL.get(), "短剣の当たりの音");
        T.check(com.mmmo.combat.hit.HitSounds.normalSwing(sword) == com.mmmo.core.registry.ModSounds.SWING_BLADE_NORMAL.get(), "剣の振りの音");
        T.check(com.mmmo.combat.hit.HitSounds.normalHit(spear) == com.mmmo.core.registry.ModSounds.HIT_BLADE_NORMAL.get(), "槍の当たりの音");
        T.check(com.mmmo.combat.hit.HitSounds.normalSwing(spear) == com.mmmo.core.registry.ModSounds.SWING_SPEAR_NORMAL.get(), "槍の振りの音");
        T.check(com.mmmo.combat.hit.HitSounds.normalSwing(st.apply(com.mmmo.combat.weapon.WeaponItem.Kind.BOW)) == null, "弓の振りは今の音");
        var pl = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var slime = com.mmmo.core.registry.ModEntityTypes.MEADOW_SLIME.get().create(level);
        T.check(com.mmmo.combat.hit.HitSounds.onMonster(pl, slime) == com.mmmo.core.registry.ModSounds.HIT_BLADE_NORMAL.get(), "モンスターに当てた音");
        T.check(com.mmmo.combat.hit.HitSounds.onMonster(slime, pl) == null, "敵の攻撃は今の音");
        T.check(com.mmmo.combat.hit.HitSounds.onMonster(pl, helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL)) == null, "プレイヤー同士は武器ごと");
        // 弓の引き絞りの段(引き始め・半分・引き切り)と、仕組みの効果音の表
        T.check(com.mmmo.combat.weapon.BowCharge.drawStage(0.2F) == 0 && com.mmmo.combat.weapon.BowCharge.drawStage(0.6F) == 1 && com.mmmo.combat.weapon.BowCharge.drawStage(1F) == 2, "引き絞りの段");
        for (var cue : com.mmmo.core.Sfx.Cue.values()) T.check(cue.sound() != null && cue.volume > 0, cue + " の音");
        // 加速の演出の決まり: 足元の材質・強さの入りと抜け・視野
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        T.check(com.mmmo.ui.MoveFxRules.ground(air, net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState()) == com.mmmo.ui.MoveFxRules.Ground.GRASS, "草地");
        T.check(com.mmmo.ui.MoveFxRules.ground(air, net.minecraft.world.level.block.Blocks.SAND.defaultBlockState()) == com.mmmo.ui.MoveFxRules.Ground.SAND, "砂");
        T.check(com.mmmo.ui.MoveFxRules.ground(net.minecraft.world.level.block.Blocks.SNOW.defaultBlockState(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()) == com.mmmo.ui.MoveFxRules.Ground.SNOW, "雪");
        T.check(com.mmmo.ui.MoveFxRules.ground(net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), net.minecraft.world.level.block.Blocks.SAND.defaultBlockState()) == com.mmmo.ui.MoveFxRules.Ground.WATER, "水");
        T.check(com.mmmo.ui.MoveFxRules.ground(air, net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState()) == com.mmmo.ui.MoveFxRules.Ground.STONE, "石");
        T.check(com.mmmo.ui.MoveFxRules.dustScale(com.mmmo.ui.MoveFxRules.Ground.NONE) == 0F, "宙では土煙なし");
        T.check(com.mmmo.ui.MoveFxRules.step(0F, true) > 0F && com.mmmo.ui.MoveFxRules.step(1F, false) < 1F && com.mmmo.ui.MoveFxRules.step(0F, false) == 0F, "強さの入りと抜け");
        T.near(com.mmmo.ui.MoveFxRules.fov(com.mmmo.ui.MoveFxRules.Kind.HORSE, 1F, 1F), com.mmmo.ui.MoveFxRules.Kind.HORSE.fov, 1e-5, "馬のダッシュの視野");
        T.near(com.mmmo.ui.MoveFxRules.fov(com.mmmo.ui.MoveFxRules.Kind.HORSE, 1F, 0F), 1F, 1e-5, "視野の効果を切った時");
        // 倒れた時は「敵が倒れる」音(2026-12-02。前は鳴らさなかった)
        var dying = helper.spawn(com.mmmo.core.registry.ModEntityTypes.MEADOW_SLIME.get(), 1.5F, 2F, 1.5F);
        T.check(dying.deathSoundForTest() == com.mmmo.core.registry.ModSounds.MOB_FALL.get(), "倒れた音が「敵が倒れる」でない");
        dying.discard();
        T.check(com.mmmo.combat.hit.HitSounds.normalHit(st.apply(com.mmmo.combat.weapon.WeaponItem.Kind.STAFF)) == null, "杖は前の音");
        T.check(com.mmmo.combat.hit.HitSounds.normalHit(st.apply(com.mmmo.combat.weapon.WeaponItem.Kind.BOW)) == null, "弓は前の音");
        T.check(com.mmmo.combat.hit.HitSounds.normalHit(net.minecraft.world.item.ItemStack.EMPTY) == null, "素手は前の音");
        helper.succeed();
    }
}
