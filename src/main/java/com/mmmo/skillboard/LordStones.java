package com.mmmo.skillboard;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModItems;
import com.mmmo.mob.MmmoMob;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * レイドボスの魂石(依頼者 2026-12-07)。スキルボードのパッシブとゲームチェンジャーは、その輪の地域のレイドボスの魂石でしか取れない
 * (内の輪 = 星降りの大角羊・仮面の大梟、中 = 願いの大器の巨像・氷晶の飛竜、外 = 恨みの鯨・火口の竜。どのマスがどちらかは board.json の stone)。
 * 落ち方(依頼者 2026-12-07 の案のまま): レイドで倒すと週 1 回の報酬と一緒に 1 人 RAID 個(Raids.reward)、レイドでなく倒すと近く(CREDIT_R)の人に KILL 個。
 * 持ち物の中の石を数えて払う(強化石と同じ形)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class LordStones {

    /** ボスの並び(BoardStatePayload.lordStones の並び。輪の順に 弱い・強い)。 */
    public static final List<String> LORDS = List.of("star_ram", "mask_owl", "vessel_colossus", "frost_wyvern", "grudge_whale", "crater_dragon");
    public static final int RAID = 5, KILL = 1;
    /** 普通に倒した時に石を渡す距離(ブロック)。ThroneSeal の記録と同じ。 */
    public static final double CREDIT_R = com.mmmo.world.ThroneSeal.CREDIT_R;

    private LordStones() {}

    /** ボスの魂石のアイテム(知らないボスなら空気)。 */
    public static Item item(String lord) {
        Item i = BuiltInRegistries.ITEM.get(Mmmo.id("soul_stone_" + lord));
        return i == null ? Items.AIR : i;
    }

    public static int count(Player p, String lord) {
        Item it = item(lord);
        if (it == Items.AIR) return 0;
        return com.mmmo.pouch.PouchStore.count(p, it);   // ポーチの中も(2026-12-07)
    }

    /** LORDS の並びで数える。 */
    public static List<Integer> counts(Player p) {
        List<Integer> out = new ArrayList<>(LORDS.size());
        for (String l : LORDS) out.add(count(p, l));
        return List.copyOf(out);
    }

    /** n 個払う(足りるかは先に見る)。 */
    public static void take(Player p, String lord, int n) {
        com.mmmo.pouch.PouchStore.take(p, item(lord), n);
    }

    /** n 個渡す(持ちきれなければ足元へ)。 */
    public static void give(ServerPlayer p, String lord, int n) {
        Item it = item(lord);
        if (it == Items.AIR || n <= 0) return;
        int left = n;
        while (left > 0) {
            int k = Math.min(left, it.getDefaultMaxStackSize());
            ItemStack st = new ItemStack(it, k);
            if (!p.getInventory().add(st)) p.drop(st, false);
            left -= k;
        }
        SkillBoard.sync(p);
    }

    /** レイドの報酬と一緒に渡す(Raids.reward から)。 */
    public static void raidReward(ServerPlayer p, String lord) {
        if (!LORDS.contains(lord)) return;
        give(p, lord, RAID);
        p.displayClientMessage(Component.translatable("board.mmmo.lord_stone_got", new ItemStack(item(lord)).getHoverName(), RAID), false);
    }

    /** レイドでなく倒した時: 近くの人に KILL 個。 */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof MmmoMob mob) || mob.summoned() || !(mob.level() instanceof ServerLevel sl)) return;
        if (!LORDS.contains(mob.kindId())) return;
        if (mob instanceof com.mmmo.mob.kinds.AltarBoss a && a.raid()) return;   // レイドは報酬で渡す
        creditNear(mob, sl.players());
    }

    /** 倒れたボスの近くの人に KILL 個(テストからも呼ぶ)。 */
    public static void creditNear(MmmoMob mob, List<? extends ServerPlayer> players) {
        for (ServerPlayer p : players) {
            if (p.isSpectator() || p.distanceTo(mob) > CREDIT_R) continue;
            give(p, mob.kindId(), KILL);
            p.displayClientMessage(Component.translatable("board.mmmo.lord_stone_got", new ItemStack(item(mob.kindId())).getHoverName(), KILL), false);
        }
    }
}
