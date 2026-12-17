package com.mmmo.casino;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 祝祭の秘薬の効き目(依頼者の指示 2026-12-02「自分じゃなくてワールド全員」)。誰かが飲むと、Casino.TONIC_TICKS の間、ワールドの全員の
 * 倒した敵の経験値 × Casino.FEST_SCALE。終わりの時刻はオーバーワールドのゲーム時刻で保存する(サーバーを止めても残り、止めている間は進まない)。
 * 飲んだ時と終わった時に全員へ知らせる。効いている間は全員に状態効果 mmmo:casino_fest(残りの時間の表示だけ。倍率はこの記録から決める)を付け、
 * 後から入った人にも残りの分を付ける。効いている間に飲むと、残りが TONIC_TICKS に戻る(足し伸ばしはしない。私の判断)。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class FestTonic extends SavedData {

    private static final String NAME = "mmmo_fest_tonic";
    /** 見る間隔(tick)。 */
    private static final int CHECK = 20;

    private long until;
    private boolean on;

    private FestTonic() {}

    private static FestTonic load(CompoundTag tag, HolderLookup.Provider reg) {
        FestTonic f = new FestTonic();
        f.until = tag.getLong("until");
        f.on = tag.getBoolean("on");
        return f;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        tag.putLong("until", until);
        tag.putBoolean("on", on);
        return tag;
    }

    private static FestTonic get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(FestTonic::new, FestTonic::load, null), NAME);
    }

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    /** 残りの tick(効いていなければ 0)。 */
    public static int remaining(@Nullable MinecraftServer server) {
        if (server == null) return 0;
        return (int) Math.max(0, get(server).until - now(server));
    }

    /** 今、ワールドの全員に効いているか。 */
    public static boolean active(@Nullable MinecraftServer server) {
        return remaining(server) > 0;
    }

    /** その人の経験値の倍率(Casino.expScale から)。 */
    public static boolean active(Player p) {
        return active(p.level().getServer());
    }

    /** 飲んだ: 残りを TONIC_TICKS にし、全員へ知らせて状態効果を付ける。 */
    public static void drink(ServerPlayer by) {
        MinecraftServer server = by.server;
        FestTonic f = get(server);
        f.until = now(server) + Casino.TONIC_TICKS;
        f.on = true;
        f.setDirty();
        server.getPlayerList().broadcastSystemMessage(Component.translatable("mmmo.fest.start", by.getDisplayName(), Casino.TONIC_TICKS / 1200,
                String.valueOf(Math.round(Casino.FEST_SCALE * 100))).withStyle(ChatFormatting.GOLD), false);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) mark(p, Casino.TONIC_TICKS);
        mark(by, Casino.TONIC_TICKS);
    }

    /** 試験用: すぐ終える。 */
    public static void stop(MinecraftServer server) {
        FestTonic f = get(server);
        f.until = 0;
        f.on = false;
        f.setDirty();
    }

    private static void mark(ServerPlayer p, int ticks) {
        p.removeEffect(ModEffects.CASINO_FEST);
        if (ticks > 0) p.addEffect(new MobEffectInstance(ModEffects.CASINO_FEST, ticks, 0, false, false, true));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) mark(p, remaining(p.server));
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) mark(p, remaining(p.server));   // 死んでも全員の効き目は続く: 表示を戻す
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % CHECK != 0) return;
        FestTonic f = get(server);
        if (f.on && f.until <= now(server)) {
            f.on = false;
            f.setDirty();
            server.getPlayerList().broadcastSystemMessage(Component.translatable("mmmo.fest.end").withStyle(ChatFormatting.GRAY), false);
        }
    }
}
