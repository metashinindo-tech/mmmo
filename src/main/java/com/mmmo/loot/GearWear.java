package com.mmmo.loot;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.GearSlot;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.mob.MmmoMob;
import com.mmmo.playerclass.Progression;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * 使うと耐久が減る(依頼者の決定 2026-11-13「使うたび少しずつ」。0 で性能半分のまま)。
 * 武器 = 敵を KILLS_PER_WEAR 体倒すごとに利き手の武器が −WEAR、防具・装飾品 = 敵から傷を HITS_PER_WEAR 回受けるごとに着けている物が全部 −WEAR。
 * 数えはメモリだけ(ログアウトで消える)。デザリアの武器は減らない。呼ばれた子は数えない。死んだ時は減らない。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class GearWear {

    public static final int KILLS_PER_WEAR = 5, HITS_PER_WEAR = 20, WEAR = 1;

    /** プレイヤーごとの {倒した数, 受けた回数}。 */
    private static final Map<UUID, int[]> COUNTS = new ConcurrentHashMap<>();

    private GearWear() {}

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide || dead instanceof Player || !(dead instanceof Enemy)) return;
        if (dead instanceof MmmoMob mob && mob.summoned()) return;
        ServerPlayer p = event.getSource().getEntity() instanceof ServerPlayer sp ? sp : dead.getKillCredit() instanceof ServerPlayer kc ? kc : null;
        if (p != null) countKill(p);
    }

    @SubscribeEvent
    public static void onHurt(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getNewDamage() <= 0F) return;
        DamageSource src = event.getSource();
        if (!(src.getEntity() instanceof LivingEntity from) || from instanceof Player || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        countHit(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        COUNTS.remove(event.getEntity().getUUID());
    }

    /** 敵を 1 体倒した。武器が減ったら true。 */
    public static boolean countKill(ServerPlayer p) {
        if (p.getRandom().nextDouble() < com.mmmo.passive.Passives.special(p, "wear")) return false;   // 物持ち(パッシブ): 減りを数えない
        int[] c = COUNTS.computeIfAbsent(p.getUUID(), k -> new int[2]);
        if (++c[0] < KILLS_PER_WEAR) return false;
        c[0] = 0;
        ItemStack hand = p.getMainHandItem();
        if (Gear.slotOf(hand) != GearSlot.WEAPON) return false;
        boolean worn = wear(hand);
        if (worn && Gear.data(hand).durability() <= 0) Progression.applyStats(p, false);
        return worn;
    }

    /** 敵から傷を 1 回受けた。着けている物が 1 つでも減ったら true。 */
    public static boolean countHit(ServerPlayer p) {
        if (p.getRandom().nextDouble() < com.mmmo.passive.Passives.special(p, "wear")) return false;   // 物持ち(パッシブ)
        int[] c = COUNTS.computeIfAbsent(p.getUUID(), k -> new int[2]);
        if (++c[1] < HITS_PER_WEAR) return false;
        c[1] = 0;
        boolean any = false, broke = false;
        for (ItemStack s : GearEvents.worn(p)) {
            if (wear(s)) {
                any = true;
                if (Gear.data(s).durability() <= 0) broke = true;
            }
        }
        if (broke) Progression.applyStats(p, false);
        return any;
    }

    private static boolean wear(ItemStack s) {
        return Gear.isGear(s) && Gear.wear(s, WEAR);
    }
}
