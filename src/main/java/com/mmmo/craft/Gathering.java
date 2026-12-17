package com.mmmo.craft;

import com.mmmo.Mmmo;
import com.mmmo.core.data.RpgJsonLoader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * 採集(P4)。採集ポイント(GatherNodeBlock)を叩くか「使う」と、取れ高(rpg/gathering/&lt;ブロック名&gt;.json)を抽選して持ち物へ入れ(一杯なら足元へ)、
 * ポイントを採り尽くした姿にして、戻る時間の後に戻す(区画に保存される予約の tick)。採り尽くしは全員で共有。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Gathering {

    public static final RpgJsonLoader<GatherDef> LOADER = new RpgJsonLoader<>("gathering", GatherDef.CODEC, Map.of());

    /** 採れる距離(目の高さから、ブロックの中心まで)。 */
    public static final double REACH = 6.0;
    /** 同じ人が続けて採れるまで(tick。叩きと「使う」の二重の備え)。 */
    public static final int COOLDOWN = 8;

    public enum Result { OK, DEPLETED, FAR, NOT_NODE, BUSY }

    private static final Map<UUID, Long> LAST = new HashMap<>();

    private Gathering() {}

    public static Result gather(ServerPlayer p, BlockPos pos) {
        ServerLevel level = p.serverLevel();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof GatherNodeBlock)) return Result.NOT_NODE;
        if (p.getEyePosition().distanceToSqr(pos.getCenter()) > REACH * REACH && !p.isCreative()) return Result.FAR;
        long now = level.getGameTime();
        Long last = LAST.get(p.getUUID());
        if (last != null && now - last < COOLDOWN && now >= last) return Result.BUSY;
        LAST.put(p.getUUID(), now);
        if (state.getValue(GatherNodeBlock.DEPLETED)) {
            p.displayClientMessage(Component.translatable("mmmo.gather.depleted"), true);
            return Result.DEPLETED;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        GatherDef def = LOADER.get(id);
        List<ItemStack> got = def == null ? List.of() : roll(def, p.getRandom(), 1 + com.mmmo.passive.Passives.special(p, "gather_rare"));   // 掘り出し上手(パッシブ): 必ずは出ない物の確率
        // 恵みのイベント: 採集の量が増える(端数は確率で 1 つ)
        double g = com.mmmo.combat.DamageSum.sum(com.mmmo.world.event.WorldEvents.gatherScale(p), com.mmmo.quirk.Quirks.gatherScale(p), 1 + com.mmmo.passive.Passives.special(p, "gather"));   // 足し算(2026-11-25)
        com.mmmo.quirk.Quirks.add(p, com.mmmo.quirk.Quirks.GATHER, 1);
        com.mmmo.title.Titles.add(p, com.mmmo.title.Titles.GATHER, 1);   // 称号(2026-11-25)
        if (g > 1) for (ItemStack s : got) {
            double n = s.getCount() * g;
            s.setCount((int) Math.floor(n) + (p.getRandom().nextDouble() < n - Math.floor(n) ? 1 : 0));
        }
        // 二度取り(パッシブ): 確率で最初の品が 1 つ多い(2026-12-07)
        if (!got.isEmpty() && p.getRandom().nextDouble() < com.mmmo.passive.Passives.special(p, "gather_double")) got.get(0).grow(1);
        // 主の素材は★を抽選(Wynncraft の素材の段。1 回の採集で 1 つの★)
        int tier = Crafting.rollTier(p.getRandom());
        if (tier == 1 && p.getRandom().nextDouble() < com.mmmo.passive.Passives.special(p, "gather_star")) tier = 2;   // 採集の手際(パッシブ)
        for (ItemStack s : got) if (Crafting.isMain(s)) Crafting.withTier(s, tier);
        for (ItemStack s : got) {
            ItemStack give = s.copy();
            if (!p.getInventory().add(give) && !give.isEmpty()) p.drop(give, false);
        }
        int lv = 0;
        for (ItemStack s : got) lv = Math.max(lv, com.mmmo.mount.Mounts.materialLevel(s));
        com.mmmo.playerclass.LifeExp.grant(p, lv, com.mmmo.playerclass.LifeExp.GATHER);   // 戦闘以外の経験値(2026-11-23)
        com.mmmo.house.Seeds.onGather(p, id.getPath());   // 草の種(家の植木鉢に植える)
        level.setBlock(pos, state.setValue(GatherNodeBlock.DEPLETED, true), Block.UPDATE_ALL);
        level.scheduleTick(pos, state.getBlock(), def == null ? 1200 : def.respawn());
        level.levelEvent(2001, pos, Block.getId(state));
        level.playSound(null, pos, state.getSoundType(level, pos, p).getBreakSound(), SoundSource.BLOCKS, 1F, 1F);
        p.swing(InteractionHand.MAIN_HAND, true);
        if (!got.isEmpty()) {
            Component list = Component.empty();
            for (int k = 0; k < got.size(); k++) {
                if (k > 0) list = list.copy().append("、");
                list = list.copy().append(Component.translatable("mmmo.gather.item", got.get(k).getHoverName(), got.get(k).getCount()));
            }
            p.displayClientMessage(Component.translatable("mmmo.gather.got", list), true);
            com.mmmo.core.Sfx.play(p, com.mmmo.core.Sfx.Cue.GATHER_GET);
        }
        com.mmmo.party.Clans.onGather(p);   // クランの週の依頼(2026-11-23)
        com.mmmo.guild.Guild.onGather(p, id);   // ギルドの採集の依頼(2026-11-24)
        return Result.OK;
    }

    /** 取れ高の抽選。 */
    public static List<ItemStack> roll(GatherDef def, RandomSource rnd) {
        return roll(def, rnd, 1);
    }

    /** rare = 必ずは出ない物(確率が 1 より小さい物)の確率に掛ける倍(掘り出し上手。1 を超えない)。 */
    public static List<ItemStack> roll(GatherDef def, RandomSource rnd, double rare) {
        List<ItemStack> out = new ArrayList<>();
        for (GatherDef.Drop d : def.drops()) {
            double chance = d.chance() < 1 ? Math.min(1, d.chance() * rare) : d.chance();
            if (rnd.nextDouble() >= chance) continue;
            Item item = BuiltInRegistries.ITEM.get(d.item());
            if (item == Items.AIR) continue;
            int n = d.min() + (d.max() > d.min() ? rnd.nextInt(d.max() - d.min() + 1) : 0);
            out.add(new ItemStack(item, n));
        }
        return out;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST.remove(event.getEntity().getUUID());
    }
}
