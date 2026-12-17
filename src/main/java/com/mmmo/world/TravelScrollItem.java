package com.mmmo.world;

import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.party.Downed;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * 転移の巻物(Wynncraft の巻物屋。依頼者の指示 2026-11-13)。使うと一番近い都市(WorldLayout.CITIES。訪れたかは問わない)へ飛び、1 枚減る
 * (依頼者の指示 2026-11-14: 行き先の決まった巻物から置き換え。前の版の行き先の記録 mmmo:scroll_target は残っていても使わない)。
 * 本作の世界でだけ使える。戦闘不能の間は使えない。
 */
public class TravelScrollItem extends Item {

    public enum Result { OK, NO_TARGET, NOT_WORLD, BUSY }

    /** 店の品の行き先(一番近い都)。 */
    public static final String NEAREST = "nearest";

    public TravelScrollItem(Properties props) {
        super(props);
    }

    /** 一番近い都市の転移地点(水平の距離)。 */
    @javax.annotation.Nullable
    public static TravelPoints.Point nearestCity(double x, double z) {
        TravelPoints.Point best = null;
        double bd = Double.MAX_VALUE;
        for (WorldLayout.City c : WorldLayout.CITIES) {
            TravelPoints.Point pt = TravelPoints.of(c.id());
            if (pt == null) continue;
            double d = Math.hypot(pt.x() - x, pt.z() - z);
            if (d < bd) {
                bd = d;
                best = pt;
            }
        }
        return best;
    }

    /** 巻物で飛ぶ。world = 本作の世界に居るか(テストは普段の世界で確かめる)。 */
    public static Result read(ServerPlayer p, boolean world) {
        TravelPoints.Point to = nearestCity(p.getX(), p.getZ());
        if (to == null) return Result.NO_TARGET;
        if (!world) return Result.NOT_WORLD;
        if (!p.isAlive() || Downed.is(p) || com.mmmo.arena.Arena.inMatch(p)) return Result.BUSY;  // 闘技場の試合中も使えない(gameplay-calm)
        double x = to.x() + 0.5, y = to.y(), z = to.z() + 1.5;
        p.stopRiding();
        p.teleportTo(p.serverLevel(), x, y, z, 180F, 0F);
        if (p instanceof FakePlayer) p.moveTo(x, y, z, 180F, 0F);
        p.resetFallDistance();
        p.serverLevel().playSound(null, x, y, z, SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 0.8F, 1F);
        p.displayClientMessage(Component.translatable("mmmo.travel.arrived", Component.translatable("site.mmmo." + to.id())), true);
        return Result.OK;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide || !(player instanceof ServerPlayer p)) return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        Result r = read(p, p.level().dimension() == ModDimensions.WORLD);
        if (r == Result.OK) {
            if (!p.getAbilities().instabuild) stack.shrink(1);
            return InteractionResultHolder.consume(stack);
        }
        p.displayClientMessage(Component.translatable("mmmo.scroll." + r.name().toLowerCase(java.util.Locale.ROOT)), true);
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.mmmo.travel_scroll.desc").withStyle(ChatFormatting.GRAY));
    }
}
