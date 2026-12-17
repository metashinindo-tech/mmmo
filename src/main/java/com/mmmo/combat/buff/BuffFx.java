package com.mmmo.combat.buff;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttributes;
import com.mmmo.core.registry.ModEffects;
import io.redspace.ironsspellbooks.api.registry.AttributeRegistry;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * プレイヤーが強化を受けた時の演出(依頼者の指示 2026-11-25「バフ時のエフェクト強化」= プレイヤーの強化。受けた瞬間の演出と、かかっている間の体のオーラ)。
 * 強化は見た目で 4 つに分ける(Look): 力(攻撃力・呪文の強さ・会心)= 橙の炎、守り(軽減・防御・体力)= 六角の盾板、速さ(移動・攻撃の速さ)= 風の筋、
 * 気(マナの回復・体力の回復)= 青い輪。どれでもない目に見える良い効果は、その効果の色で受けた瞬間だけ光る(オーラは出さない)。
 * 元になる物は 2 つ: 状態効果(MobEffect。付いた時の出来事で拾い、残りは今の効果から読む)と、スキルが時間つきで足す能力値(skill/JobSkills・SupportSkills の temp から onAttribute)。
 * 絵はクライアント(client/fx/BuffFxClient)。サーバーは「誰に・どの見た目が・あと何 tick」を、受けた時と SYNC_EVERY ごとに、見えている人へ送る。
 * 長く続く物(MAX_AURA より長い薬・料理・恵みなど)は、受けた瞬間だけでオーラは出さない(ずっと光り続けると邪魔)。数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class BuffFx {

    public enum Look {
        POWER(0xFFA040), GUARD(0xE0CF9A), HASTE(0x9CF0D0), SPIRIT(0x6C9CFF);

        public final int color;

        Look(int color) {
            this.color = color;
        }
    }

    /** オーラを出す長さの上限(これより長い強化は、受けた瞬間だけ)・送り直す間隔・同じ見た目を続けて光らせない間。 */
    public static final int MAX_AURA = 2400, SYNC_EVERY = 20, BURST_REST = 10;
    public static final int LOOKS = Look.values().length;

    /** スキルが足した能力値の強化の終わる時刻(人ごと・見た目ごと。ゲームの時刻)。 */
    private static final Map<UUID, long[]> ATTR_UNTIL = new HashMap<>();
    /** 最後に光らせた時刻(人ごと・見た目ごと)。 */
    private static final Map<UUID, long[]> LAST_BURST = new HashMap<>();
    /** 前に送った時にオーラが出ていたか(消えた時に 1 回だけ 0 を送る)。 */
    private static final Map<UUID, Boolean> WAS_ON = new HashMap<>();

    private BuffFx() {}

    /** 状態効果 → 見た目(純関数)。どれでもなければ null。 */
    @Nullable
    public static Look lookOf(Holder<MobEffect> effect) {
        if (effect.equals(ModEffects.FERVOR) || effect.equals(MobEffects.DAMAGE_BOOST)) return Look.POWER;
        if (effect.equals(ModEffects.BULWARK) || effect.equals(MobEffects.DAMAGE_RESISTANCE) || effect.equals(MobEffects.ABSORPTION)) return Look.GUARD;
        if (effect.equals(MobEffects.MOVEMENT_SPEED) || effect.equals(MobEffects.DIG_SPEED)) return Look.HASTE;
        if (effect.equals(ModEffects.MEDITATION) || effect.equals(MobEffects.REGENERATION)) return Look.SPIRIT;
        return null;
    }

    /** 能力値 → 見た目(純関数)。どれでもなければ null。 */
    @Nullable
    public static Look lookOf(Holder<Attribute> attr, double amount) {
        if (amount <= 0) return null;
        if (attr.equals(Attributes.ATTACK_DAMAGE) || attr.equals(AttributeRegistry.SPELL_POWER) || attr.equals(ModAttributes.CRIT_CHANCE) || attr.equals(ModAttributes.CRIT_DAMAGE)) return Look.POWER;
        if (attr.equals(ModAttributes.DAMAGE_REDUCTION) || attr.equals(Attributes.ARMOR) || attr.equals(Attributes.MAX_HEALTH)) return Look.GUARD;
        if (attr.equals(Attributes.MOVEMENT_SPEED) || attr.equals(Attributes.ATTACK_SPEED) || attr.equals(ModAttributes.ATTACK_SPEED_TIER)) return Look.HASTE;
        if (attr.equals(AttributeRegistry.MANA_REGEN)) return Look.SPIRIT;
        return null;
    }

    private static long[] slot(Map<UUID, long[]> map, UUID id) {
        return map.computeIfAbsent(id, k -> new long[LOOKS]);
    }

    /** スキルが時間つきで能力値を足した(skill/JobSkills・SupportSkills の temp から)。プレイヤーだけ。 */
    public static void onAttribute(LivingEntity e, Holder<Attribute> attr, double amount, int ticks) {
        Look look = lookOf(attr, amount);
        if (look == null || !(e instanceof ServerPlayer p) || ticks <= 0) return;
        long now = p.serverLevel().getGameTime();
        long[] until = slot(ATTR_UNTIL, p.getUUID());
        if (ticks <= MAX_AURA) until[look.ordinal()] = Math.max(until[look.ordinal()], now + ticks);
        burst(p, look, look.color);
    }

    /** 今、その見た目のオーラがあと何 tick 続くか(スキルの能力値と、今の状態効果の長い方。MAX_AURA より長い状態効果は数えない)。 */
    public static int left(ServerPlayer p, Look look) {
        // スキルの自己強化の演出(skill/BuffAuras の螺旋。先に入っていた物)が出ている間は、こちらのオーラは重ねない(受けた瞬間の演出は出す)
        if (com.mmmo.skill.BuffAuras.active(p)) return 0;
        long now = p.serverLevel().getGameTime();
        long[] until = ATTR_UNTIL.get(p.getUUID());
        int best = until == null ? 0 : (int) Math.max(0, until[look.ordinal()] - now);
        for (MobEffectInstance in : p.getActiveEffects())
            if (lookOf(in.getEffect()) == look && !in.isInfiniteDuration() && in.getDuration() <= MAX_AURA) best = Math.max(best, in.getDuration());
        return best;
    }

    /** 受けた瞬間の演出を、見えている人へ送る(同じ見た目は BURST_REST の間は続けて出さない)。look = null は色だけの光。光らせたら true。 */
    public static boolean burst(ServerPlayer p, @Nullable Look look, int color) {
        long now = p.serverLevel().getGameTime();
        if (look != null) {
            long[] last = slot(LAST_BURST, p.getUUID());
            if (last[look.ordinal()] != 0 && now - last[look.ordinal()] < BURST_REST) return false;
            last[look.ordinal()] = now;
        }
        send(p, look == null ? LOOKS : look.ordinal(), color);
        return true;
    }

    private static void send(ServerPlayer p, int burst, int color) {
        short[] left = new short[LOOKS];
        boolean on = false;
        for (Look l : Look.values()) {
            left[l.ordinal()] = (short) Math.min(Short.MAX_VALUE, left(p, l));
            on |= left[l.ordinal()] > 0;
        }
        WAS_ON.put(p.getUUID(), on);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new BuffFxPayload(p.getId(), burst, color, left));
    }

    @SubscribeEvent
    public static void onAdded(MobEffectEvent.Added event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        MobEffectInstance in = event.getEffectInstance(), old = event.getOldEffectInstance();
        if (in == null) return;
        // 掛け直しは、前のより十分に長い時だけ光らせる(毎秒掛け直される物で光り続けない)
        if (old != null && in.getDuration() <= old.getDuration() + 20) return;
        Look look = lookOf(in.getEffect());
        if (look != null) burst(p, look, look.color);
        else if (old == null && in.isVisible() && in.getEffect().value().getCategory() == MobEffectCategory.BENEFICIAL) burst(p, null, in.getEffect().value().getColor());
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || (p.tickCount + p.getId()) % SYNC_EVERY != 0) return;
        boolean was = Boolean.TRUE.equals(WAS_ON.get(p.getUUID()));
        boolean on = false;
        for (Look l : Look.values()) on |= left(p, l) > 0;
        if (on || was) send(p, -1, 0);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        ATTR_UNTIL.remove(id);
        LAST_BURST.remove(id);
        WAS_ON.remove(id);
    }

    /** 確認用(/mmmo buff)とテスト用: その見た目の強化を ticks の間かかっている事にして、光らせる。look = null は色だけの光。 */
    public static void show(ServerPlayer p, @Nullable Look look, int ticks, int color) {
        if (look != null) {
            long[] until = slot(ATTR_UNTIL, p.getUUID());
            until[look.ordinal()] = p.serverLevel().getGameTime() + ticks;
            slot(LAST_BURST, p.getUUID())[look.ordinal()] = 0;
        }
        burst(p, look, look == null ? color : look.color);
    }

    /** テスト用: 覚えている物を消す。 */
    public static void reset(UUID id) {
        ATTR_UNTIL.remove(id);
        LAST_BURST.remove(id);
        WAS_ON.remove(id);
    }
}
