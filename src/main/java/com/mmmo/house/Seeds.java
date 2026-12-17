package com.mmmo.house;

import com.mmmo.core.registry.ModItems;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** 草の種: 植木鉢に植えられる草(採集ポイントの名前)と、採集で種が出る確率。 */
public final class Seeds {

    /** 種のある草の採集ポイント(リーフェ・エルダ・グラシエ・ノクト・カルム)。 */
    public static final List<String> NODES = List.of("meadow_herbs", "forest_herbs", "snow_herbs", "marsh_herbs", "desert_herbs");
    /** 採集ポイントの草を採った時に種が出る確率。私の判断の初期値。 */
    public static final double DROP = 0.05;

    private Seeds() {}

    public static ItemStack stack(String node) {
        var item = ModItems.SEEDS.get(node);
        return item == null ? ItemStack.EMPTY : new ItemStack(item.get());
    }

    /** 採集した時(その草に種があれば確率で渡す)。 */
    public static void onGather(ServerPlayer p, String node) {
        if (!NODES.contains(node) || p.getRandom().nextDouble() >= DROP) return;
        ItemStack s = stack(node);
        if (s.isEmpty()) return;
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mmmo.seed.found", s.getHoverName()), false);
        Mail.give(p, s);
    }
}
