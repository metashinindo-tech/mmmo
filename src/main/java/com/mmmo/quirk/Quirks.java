package com.mmmo.quirk;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.mob.MmmoMob;
import com.mmmo.playerclass.Progression;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 奇行スキル(指示書「追加要素」、依頼者の決定 2026-11-14: 12 個、条件は非公開、覚えたら知らせる。未知の物はメニューで「???」と数だけ)。
 * 特定の行動の数が NEED に届くと覚えるパッシブ。効き目はその行動にちなんだ物。数と効き目は私の判断の初期値。パッシブの上限と忘却はまだ無い。
 * 名前と説明は quirk.mmmo.&lt;名前&gt;(.desc)。条件は文に書かない(非公開)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Quirks {

    public static final String POISON = "poison_eater", BARE = "bare_fist", FALL = "skydiver", EDGE = "last_stand", WALK = "wanderer", GLUTTON = "glutton",
            NIGHT = "night_owl", HOARD = "hoarder", LONE = "lone_wolf", GIANT = "giant_slayer", GATHER = "gatherer";

    /** 覚えるのに要る数(毒 = 毒の間の秒、歩き = 歩いたブロック、金 = 稼いだヴェル、他は回数)。 */
    public static final Map<String, Long> NEED = new LinkedHashMap<>();

    static {
        NEED.put(POISON, 600L);       // 毒を受けている間の合計 10 分
        NEED.put(BARE, 1L);           // 素手でボスを倒す
        NEED.put(FALL, 50L);          // 落ちて傷を受ける
        NEED.put(EDGE, 10L);          // 体力 1 割以下で敵を倒す
        NEED.put(WALK, 20000L);       // 歩く
        NEED.put(GLUTTON, 50L);       // 料理を食べる
        NEED.put(NIGHT, 100L);        // 夜に敵を倒す
        NEED.put(HOARD, 20000L);      // ヴェルを稼ぐ
        NEED.put(LONE, 5L);           // 組まずにボスを倒す
        NEED.put(GIANT, 20L);         // 5 レベル以上の格上を倒す
        NEED.put(GATHER, 300L);       // 採集する
    }

    public static final double POISON_TAKEN = 0.5, BARE_DEALT = 2.0, FALL_TAKEN = 0.5, EDGE_HP = 0.10, EDGE_ON = 0.30, EDGE_DEALT = 1.10,
            WALK_SPEED = 0.05, GLUTTON_TIME = 1.5, NIGHT_DEALT = 1.10, HOARD_VEL = 1.05, LONE_DEALT = 1.05,
            GIANT_DEALT = 1.10, GATHER_YIELD = 1.2;
    public static final int GIANT_GAP = 5;
    public static final ResourceLocation WALK_ID = Mmmo.id("quirk_wanderer");

    private Quirks() {}

    public static QuirkLog log(Player p) {
        return p.getData(ModAttachments.QUIRKS);
    }

    /** 消した奇行スキル(不死身: 経験値を失わなくなって効き目が無かった。依頼者 2026-12-08「消す」)。 */
    public static final java.util.List<String> REMOVED = java.util.List.of("undying");

    /** 古い記録から、消した奇行スキルを外す(覚えた記録・数・隠れの枠。入った時に Passives.onLogin から)。 */
    public static void dropRemoved(ServerPlayer p) {
        QuirkLog l = log(p);
        com.mmmo.passive.PassiveLog pl = p.getData(ModAttachments.PASSIVES);
        for (String id : REMOVED) {
            if (l.has(id) || l.count(id) > 0) l = l.without(id);
            if (pl.on(com.mmmo.passive.Passives.QUIRK + id)) pl = pl.unequip(com.mmmo.passive.Passives.QUIRK + id);
        }
        if (l != log(p)) p.setData(ModAttachments.QUIRKS, l);
        if (pl != p.getData(ModAttachments.PASSIVES)) p.setData(ModAttachments.PASSIVES, pl);
    }

    /** 覚えていて、隠れの枠に付けている(奇行は隠れスキルと同じ枠。付けた時だけ効く。依頼者の決定 2026-11-16)。 */
    public static boolean has(Player p, String id) {
        return log(p).has(id) && com.mmmo.passive.Passives.quirkOn(p, id);
    }

    /** 覚えているか(付けているかは問わない)。 */
    public static boolean learned(Player p, String id) {
        return log(p).has(id);
    }

    /** 行動を数える(届けば覚える)。 */
    public static void add(ServerPlayer p, String id, long n) {
        QuirkLog l = log(p);
        if (n <= 0 || l.has(id) || !NEED.containsKey(id)) return;
        l = l.plus(id, n);
        if (l.count(id) >= NEED.get(id)) {
            l = l.learn(id);
            p.setData(ModAttachments.QUIRKS, l);
            p.sendSystemMessage(Component.translatable("mmmo.quirk.learned", Component.translatable("quirk.mmmo." + id).withStyle(ChatFormatting.LIGHT_PURPLE),
                    Component.translatable("quirk.mmmo." + id + ".desc")));
            p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.4F);
            refresh(p);
            sync(p);
            return;
        }
        p.setData(ModAttachments.QUIRKS, l);
    }

    public static void sync(ServerPlayer p) {
        if (p.connection != null) PacketDistributor.sendToPlayer(p, new QuirkPayload(log(p).learned(), NEED.size()));
        com.mmmo.passive.Passives.sync(p);   // 隠れの枠に付けられる奇行
    }

    /** 能力値の効き目(放浪者の速さ)を付け直す。 */
    public static void refresh(ServerPlayer p) {
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        boolean on = has(p, WALK);
        if (on && !speed.hasModifier(WALK_ID)) speed.addPermanentModifier(new AttributeModifier(WALK_ID, WALK_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        if (!on && speed.hasModifier(WALK_ID)) speed.removeModifier(WALK_ID);
    }

    // ---- 効き目(他の仕組みから呼ぶ)

    /** 料理の効き目の長さの倍率(大食い)。 */
    public static double mealTime(Player p) {
        return has(p, GLUTTON) ? GLUTTON_TIME : 1;
    }

    /** 倒して得るヴェルの倍率(守銭奴)。 */
    public static double velScale(Player p) {
        return has(p, HOARD) ? HOARD_VEL : 1;
    }

    /** 採集の量の倍率(採集狂)。 */
    public static double gatherScale(Player p) {
        return has(p, GATHER) ? GATHER_YIELD : 1;
    }

    /** 受ける傷の倍率(落下・毒)。 */
    public static double taken(ServerPlayer p, net.minecraft.world.damagesource.DamageSource s) {
        if (s.is(DamageTypeTags.IS_FALL)) return has(p, FALL) ? FALL_TAKEN : 1;
        if (has(p, POISON) && p.hasEffect(ModEffects.POISON) && s.is(net.minecraft.world.damagesource.DamageTypes.MAGIC)) return POISON_TAKEN;
        return 1;
    }

    /** 与える傷の倍率(重なる物は足し算。2026-11-25)。 */
    public static double dealt(ServerPlayer p, Entity target) {
        double mult = 1;
        if (has(p, BARE) && p.getMainHandItem().isEmpty()) mult += BARE_DEALT - 1;
        if (has(p, EDGE) && p.getHealth() <= p.getMaxHealth() * EDGE_ON) mult += EDGE_DEALT - 1;
        if (has(p, NIGHT) && p.level().isNight()) mult += NIGHT_DEALT - 1;
        if (has(p, LONE) && com.mmmo.party.Parties.sharing(p).size() <= 1) mult += LONE_DEALT - 1;
        if (has(p, GIANT) && target instanceof MmmoMob m && m.mobLevel() >= Progression.get(p).level() + GIANT_GAP) mult += GIANT_DEALT - 1;
        return mult;
    }

    /** 与える傷・受ける傷。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            if (event.getSource().is(DamageTypeTags.IS_FALL)) add(p, FALL, 1);
            double k = taken(p, event.getSource());
            if (k != 1) com.mmmo.combat.DamageSum.cut(p, event.getSource(), 1 - k);   // 足し算(2026-11-25)
        }
        if (event.getSource().getEntity() instanceof ServerPlayer p && event.getEntity() != p) {
            double k = dealt(p, event.getEntity());
            if (k != 1) com.mmmo.combat.DamageSum.outMult(event.getEntity(), event.getSource(), k);   // 足し算(2026-11-25)
        }
    }

    // ---- 数える

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer) return;
        if (!(event.getEntity() instanceof MmmoMob mob) || mob.summoned()) return;
        Entity k = event.getSource().getEntity();
        ServerPlayer p = k instanceof ServerPlayer sp ? sp : mob.getKillCredit() instanceof ServerPlayer sp ? sp : null;
        if (p == null) return;
        onKill(p, mob);
    }

    /** 敵を倒した(テストからも呼ぶ)。 */
    public static void onKill(ServerPlayer p, MmmoMob mob) {
        boolean boss = mob.def().role() == MobRole.BOSS;
        if (boss && p.getMainHandItem().isEmpty()) add(p, BARE, 1);
        if (p.getHealth() <= p.getMaxHealth() * EDGE_HP) add(p, EDGE, 1);
        if (p.level().isNight()) add(p, NIGHT, 1);
        if (boss && com.mmmo.party.Parties.sharing(p).size() <= 1) add(p, LONE, 1);
        if (mob.mobLevel() >= Progression.get(p).level() + GIANT_GAP) add(p, GIANT, 1);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        if (p.hasEffect(ModEffects.POISON)) add(p, POISON, 1);
        if (p.tickCount % 200 == 0 && !learned(p, WALK)) {
            // 歩いたブロック(バニラの統計。走る・しゃがむも含める)
            long cm = p.getStats().getValue(Stats.CUSTOM.get(Stats.WALK_ONE_CM)) + p.getStats().getValue(Stats.CUSTOM.get(Stats.SPRINT_ONE_CM))
                    + p.getStats().getValue(Stats.CUSTOM.get(Stats.CROUCH_ONE_CM));
            long blocks = cm / 100, seen = log(p).count(WALK);
            if (blocks > seen) add(p, WALK, blocks - seen);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            refresh(p);
            sync(p);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) refresh(p);
    }
}
