package com.mmmo.house;

import com.mmmo.economy.Estate;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * 家の鍵(依頼者の決定 2026-11-16): 使うと CAST の間じっと持って(詠唱)、自分の家の中へ帰る。待ち時間 COOLDOWN。
 * 本作の世界でだけ使える(ダンジョンの中・闘技場の試合中・倒れている時・傷を受けて COMBAT の間は使えない)。家を買うとクララから渡され、失くしたらクララでもらい直せる。
 */
public class HouseKeyItem extends Item {

    public static final int CAST = 100, COOLDOWN = 36000, COMBAT = 200;

    public enum Result { OK, NO_HOUSE, NOT_WORLD, BUSY, COMBAT, NO_ROOM }

    public HouseKeyItem() {
        super(new Properties().stacksTo(1));
    }

    /** 使えるか(使い始めと終わりの両方で確かめる)。 */
    public static Result check(ServerPlayer p) {
        if (Estate.homeOf(p) == null) return Result.NO_HOUSE;
        if (!com.mmmo.world.ModDimensions.isWorld(p.level())) return Result.NOT_WORLD;
        if (!p.isAlive() || com.mmmo.party.Downed.is(p) || com.mmmo.arena.Arena.inMatch(p)) return Result.BUSY;
        if (p.getLastHurtByMob() != null && p.tickCount - p.getLastHurtByMobTimestamp() < COMBAT) return Result.COMBAT;
        return Result.OK;
    }

    /** 家へ飛ぶ。 */
    public static Result travel(ServerPlayer p) {
        Result r = check(p);
        if (r != Result.OK) return r;
        BlockPos to = Estate.entry(p.serverLevel(), Estate.homeOf(p));
        if (to == null) return Result.NO_ROOM;
        p.stopRiding();
        p.teleportTo(p.serverLevel(), to.getX() + 0.5, to.getY(), to.getZ() + 0.5, p.getYRot(), 0F);
        if (p instanceof net.neoforged.neoforge.common.util.FakePlayer) p.moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        p.resetFallDistance();
        p.serverLevel().playSound(null, to, SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 0.8F, 1F);
        p.displayClientMessage(Component.translatable("mmmo.house_key.arrived"), true);
        return Result.OK;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            Result r = check(p);
            if (r != Result.OK) {
                p.displayClientMessage(Component.translatable("mmmo.house_key." + r.name().toLowerCase(java.util.Locale.ROOT)), true);
                return InteractionResultHolder.fail(stack);
            }
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return CAST;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int left) {
        // 詠唱の間に傷を受けたら止める
        if (!level.isClientSide && entity instanceof ServerPlayer p && check(p) == Result.COMBAT) {
            p.stopUsingItem();
            p.displayClientMessage(Component.translatable("mmmo.house_key.combat"), true);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide && entity instanceof ServerPlayer p) {
            Result r = travel(p);
            if (r == Result.OK) p.getCooldowns().addCooldown(this, COOLDOWN);
            else p.displayClientMessage(Component.translatable("mmmo.house_key." + r.name().toLowerCase(java.util.Locale.ROOT)), true);
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.mmmo.house_key.desc", CAST / 20, COOLDOWN / 1200).withStyle(s -> s.withColor(0x9A9AA8)));
    }
}
