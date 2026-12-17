package com.mmmo.economy;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.core.registry.ModItems;
import com.mmmo.loot.Gear;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;

/**
 * グラシエの町でしかできないこと(P4。依頼者の決定 2026-11-15)。町の人の会話の行い glacie_town:&lt;名前&gt; から呼ぶ。
 * カルムとエルダの TownServices(gameplay-calm)とは別のクラス(合流でぶつからないように)。
 * ヴァルメ「湯治」= 1 時間に 1 回、15 分の間、2 秒ごとに最大体力の 1% が戻り、凍えにかからない(spa)。
 * ベルグホルム「溶かし直し」= 手に持った装備を炉で溶かし、強化石と氷鋼鉱石にする(smelt)。1 回目は取れる物を知らせ、CONFIRM_TICKS の間にもう一度選ぶと溶かす。
 * ゼーリンデ「魔物の図録」= グラシエの魔物と落とし物の全部(world/Bestiary の glacie)。
 * 数値は私の判断の初期値。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class GlacieTownServices {

    public enum Result { OK, CONFIRM, NO_GEAR, UNIDENTIFIED, COOLDOWN }

    /** 湯治: 長さ 15 分・間隔 1 時間(tick)・戻る体力(最大体力の割合)とその間隔(tick)。 */
    public static final int SPA_TICKS = 15 * 60 * 20, SPA_COOLDOWN = 60 * 60 * 20, SPA_HEAL_INTERVAL = 40;
    public static final float SPA_HEAL = 0.01F;
    /** 最後に湯に浸かった時刻を置く所(Player.PERSISTED_NBT_TAG の下。死んでも残る)。 */
    public static final String SPA_KEY = "mmmo_glacie_spa_at";
    /** 確かめの時間(tick)。 */
    public static final int CONFIRM_TICKS = 200;
    /** 溶かし直しで取れる強化石と氷鋼鉱石(レア度の順: ノーマル・アンコモン・レア・エピック・レジェンド)。 */
    public static final int[] SMELT_STONES = {0, 1, 2, 4, 8, 16}, SMELT_ORE = {1, 1, 2, 2, 3, 4};   // 最後はミシック

    private record Pending(String what, long at) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private GlacieTownServices() {}

    /** 会話の行い(glacie_town:spa・glacie_town:smelt・glacie_town:bestiary)。 */
    public static void act(ServerPlayer p, String what) {
        long now = p.serverLevel().getGameTime();
        switch (what) {
            case "bestiary" -> com.mmmo.world.Bestiary.open(p, "glacie");
            case "spa" -> {
                Result r = spa(p, now);
                if (r == Result.COOLDOWN) p.displayClientMessage(Component.translatable("mmmo.glacie_town.spa.cooldown", (spaWait(p, now) + 20 * 60 - 1) / (20 * 60)), false);
                else p.displayClientMessage(Component.translatable("mmmo.glacie_town.spa.ok"), false);
            }
            case "smelt" -> {
                Pending before = PENDING.get(p.getUUID());
                boolean confirmed = before != null && before.what().equals(what) && now - before.at() <= CONFIRM_TICKS;
                ItemStack held = p.getMainHandItem();
                Result r = smelt(p, confirmed);
                if (r == Result.CONFIRM) {
                    PENDING.put(p.getUUID(), new Pending(what, now));
                    int k = Gear.data(held).rarity().ordinal();
                    p.displayClientMessage(Component.translatable("mmmo.glacie_town.smelt_quote", held.getHoverName(), SMELT_STONES[k], SMELT_ORE[k]), false);
                    return;
                }
                PENDING.remove(p.getUUID());
                p.displayClientMessage(Component.translatable("mmmo.glacie_town.smelt." + r.name().toLowerCase(java.util.Locale.ROOT)), false);
            }
            default -> Mmmo.LOGGER.error("町の行い {} は無い", what);
        }
    }

    // ---- ヴァルメ: 湯治

    private static CompoundTag kept(Player p) {
        CompoundTag root = p.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    /** 次に湯に浸かれるまでの tick(0 = 今浸かれる)。 */
    public static long spaWait(Player p, long now) {
        CompoundTag t = kept(p);
        if (!t.contains(SPA_KEY)) return 0;
        long at = t.getLong(SPA_KEY);
        return Math.max(0, at + SPA_COOLDOWN - now);
    }

    public static Result spa(ServerPlayer p, long now) {
        if (spaWait(p, now) > 0) return Result.COOLDOWN;
        kept(p).putLong(SPA_KEY, now);
        p.removeEffect(ModEffects.FREEZE);
        p.addEffect(new MobEffectInstance(ModEffects.HOT_SPRING, SPA_TICKS, 0));
        return Result.OK;
    }

    /** 湯治の間は凍えにかからない。 */
    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        if (event.getEffectInstance().getEffect().is(ModEffects.FREEZE) && event.getEntity().hasEffect(ModEffects.HOT_SPRING))
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    // ---- ベルグホルム: 溶かし直し

    /** 手に持った装備を溶かす。run = false は確かめ(取れる物を知らせるだけ)。デザリアの武器は溶かせない。 */
    public static Result smelt(ServerPlayer p, boolean run) {
        ItemStack gear = p.getMainHandItem();
        if (Gear.slotOf(gear) == null || gear.has(ModDataComponents.DESARIA_ARMS.get())) return Result.NO_GEAR;
        if (Gear.unidentified(gear)) return Result.UNIDENTIFIED;   // 取れる量でレア度が分かってしまうので(2026-11-17)
        if (!run) return Result.CONFIRM;
        GearRarity r = Gear.data(gear).rarity();
        gear.shrink(1);
        give(p, new ItemStack(ModItems.ENHANCE_STONE.get(), SMELT_STONES[r.ordinal()]));
        give(p, new ItemStack(ModItems.FROST_ORE.get(), SMELT_ORE[r.ordinal()]));
        return Result.OK;
    }

    private static void give(ServerPlayer p, ItemStack s) {
        if (s.isEmpty()) return;
        if (!p.getInventory().add(s)) p.drop(s, false);
    }

    /** 湯治の効果: SPA_HEAL_INTERVAL ごとに最大体力の SPA_HEAL が戻る。 */
    public static final class HotSpring extends net.minecraft.world.effect.MobEffect {
        public HotSpring() {
            super(net.minecraft.world.effect.MobEffectCategory.BENEFICIAL, 0xF0B48C);
        }

        @Override
        public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
            return duration % SPA_HEAL_INTERVAL == 0;
        }

        @Override
        public boolean applyEffectTick(net.minecraft.world.entity.LivingEntity e, int amplifier) {
            if (e.getHealth() < e.getMaxHealth()) e.heal(e.getMaxHealth() * SPA_HEAL);
            return true;
        }
    }
}
