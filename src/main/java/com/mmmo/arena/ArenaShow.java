package com.mmmo.arena;

import com.mmmo.world.CalmArenaLayout;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import org.jetbrains.annotations.Nullable;

/**
 * 闘技場の試合の演出(依頼者の指示 2026-11-27「闘技場戦っててワクワクするようにして」→ 選択「入場と決着の演出」)。
 * 入場: 画面の真ん中に「赤の名前 VS 青の名前」と観客の歓声・角笛。数え: 3・2・1 と太鼓。始め: 題と角笛と歓声。
 * 残り 10 秒: 画面の下に残りの秒と時を刻む音。1 本の決着: 題(誰が 1 本取ったかと本数)と、取った側の色の花火と歓声。
 * 試合の決着: 「勝者」の題と、花火の連発と大きな歓声。
 * 見せる相手は試合の 2 人と、闘技場の近く(CalmArenaLayout.near)に居る人。音はバニラの音(観客の声は村人・略奪者・魔女・召喚師の喜ぶ声を混ぜる。
 * 音は作らない決まりのため)。題と音はバニラの通信だけを使う(通信の形は変えない)。花火は試合場の縁から上へ打ち上げ、高い所で開く(人には当たらない高さ)。
 * 数値・色・音の組み合わせは私の判断。
 */
public final class ArenaShow {

    /** 赤(先に並んだ人)と青(後の人)の色。花火の色にも使う。 */
    public static final int RED = 0xE8443A, BLUE = 0x3A7CE8, GOLD = 0xFFC83C, WHITE = 0xFFFFFF;
    /** 残りの秒を数え始める秒。決着の花火の数と間隔(tick)。 */
    public static final int LAST_SECONDS = 10, FINALE_ROCKETS = 10, FINALE_GAP = 4;

    private ArenaShow() {}

    /** 見せる相手: 試合の 2 人と、近くに居る人。 */
    static List<ServerPlayer> audience(Arena.Match m) {
        List<ServerPlayer> out = new ArrayList<>(m.bar.getPlayers());
        for (ServerPlayer w : m.level.players()) if (!out.contains(w) && CalmArenaLayout.near(w.getX(), w.getZ())) out.add(w);
        return out;
    }

    static MutableComponent red(String name) {
        return Component.literal(name).withStyle(s -> s.withColor(RED).withBold(true));
    }

    static MutableComponent blue(String name) {
        return Component.literal(name).withStyle(s -> s.withColor(BLUE).withBold(true));
    }

    static MutableComponent side(Arena.Match m, boolean a) {
        return a ? red(m.nameA) : blue(m.nameB);
    }

    private static void title(List<ServerPlayer> to, Component title, @Nullable Component sub, int in, int stay, int out) {
        for (ServerPlayer p : to) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
            p.connection.send(new ClientboundSetSubtitleTextPacket(sub == null ? Component.empty() : sub));
            p.connection.send(new ClientboundSetTitleTextPacket(title));
        }
    }

    private static void sound(List<ServerPlayer> to, SoundEvent s, float vol, float pitch) {
        for (ServerPlayer p : to) p.playNotifySound(s, SoundSource.RECORDS, vol, pitch);
    }

    /** 観客の歓声: 席の 4 か所で、喜ぶ声を混ぜて鳴らす(strength = 声の数)。 */
    static void cheer(ServerLevel level, int strength) {
        RandomSource r = level.random;
        SoundEvent[] voices = {SoundEvents.VILLAGER_CELEBRATE, SoundEvents.PILLAGER_CELEBRATE, SoundEvents.WITCH_CELEBRATE, SoundEvents.EVOKER_CELEBRATE};
        double y = CalmArenaLayout.G + 6;
        double[][] seats = {{CalmArenaLayout.CX - CalmArenaLayout.A - 7, CalmArenaLayout.CZ}, {CalmArenaLayout.CX + CalmArenaLayout.A + 7, CalmArenaLayout.CZ},
                {CalmArenaLayout.CX, CalmArenaLayout.CZ - CalmArenaLayout.B - 7}, {CalmArenaLayout.CX, CalmArenaLayout.CZ + CalmArenaLayout.B + 7}};
        for (int i = 0; i < strength; i++) {
            double[] s = seats[i % seats.length];
            level.playSound(null, s[0] + r.nextGaussian() * 3, y, s[1] + r.nextGaussian() * 3, voices[r.nextInt(voices.length)], SoundSource.NEUTRAL, 3.0F, 0.8F + r.nextFloat() * 0.5F);
        }
    }

    /** 試合場の縁から打ち上げる花火(高い所で開く)。 */
    static void firework(ServerLevel level, int color, int fade, boolean big, double angle) {
        double rx = CalmArenaLayout.A + 1.0, rz = CalmArenaLayout.B + 1.0;
        double x = CalmArenaLayout.CX + 0.5 + Math.cos(angle) * rx, z = CalmArenaLayout.CZ + 0.5 + Math.sin(angle) * rz, y = CalmArenaLayout.G + 4;
        if (!level.isLoaded(BlockPos.containing(x, y, z))) return;
        FireworkExplosion boom = new FireworkExplosion(big ? FireworkExplosion.Shape.LARGE_BALL : FireworkExplosion.Shape.BURST, IntList.of(color, WHITE), IntList.of(fade), true, big);
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        rocket.set(DataComponents.FIREWORKS, new Fireworks(2, List.of(boom)));
        level.addFreshEntity(new FireworkRocketEntity(level, x, y, z, rocket));
    }

    // ---- 試合の流れから呼ぶ

    /** 入場: 「赤 VS 青」の題・角笛・歓声。 */
    public static void intro(Arena.Match m) {
        List<ServerPlayer> to = audience(m);
        title(to, red(m.nameA).append(Component.literal("  VS  ").withStyle(ChatFormatting.WHITE)).append(blue(m.nameB)),
                Component.translatable("mmmo.arena.show.rule", Arena.WINS), 10, 50, 10);
        sound(to, SoundEvents.RAID_HORN.value(), 0.7F, 1.0F);
        cheer(m.level, 8);
    }

    /** 数え(3・2・1)と太鼓。 */
    public static void count(Arena.Match m, int n) {
        List<ServerPlayer> to = m.round == 1 && n == 3 ? List.of() : audience(m);   // 1 本目の 3 は入場の題を出している
        title(to, Component.literal(String.valueOf(n)).withStyle(s -> s.withColor(GOLD).withBold(true)), Component.translatable("mmmo.arena.show.round", m.round), 0, 18, 2);
        sound(audience(m), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.0F, 0.6F + 0.1F * (3 - n));
    }

    /** 始め。 */
    public static void go(Arena.Match m) {
        List<ServerPlayer> to = audience(m);
        title(to, Component.translatable("mmmo.arena.show.go").withStyle(s -> s.withColor(GOLD).withBold(true)), Component.translatable("mmmo.arena.show.round", m.round), 0, 20, 8);
        sound(to, SoundEvents.RAID_HORN.value(), 0.6F, 1.2F);
        cheer(m.level, 6);
    }

    /** 残りの秒(LAST_SECONDS 秒から)。 */
    public static void last(Arena.Match m, int seconds) {
        Component c = Component.translatable("mmmo.arena.show.last", seconds).withStyle(s -> s.withColor(seconds <= 3 ? RED : GOLD).withBold(true));
        for (ServerPlayer p : audience(m)) p.connection.send(new ClientboundSetActionBarTextPacket(c));
        sound(audience(m), SoundEvents.NOTE_BLOCK_HAT.value(), 0.8F, seconds <= 3 ? 1.4F : 1.0F);
    }

    /** 1 本の決着(winnerA = true/false、引き分けは null)。 */
    public static void round(Arena.Match m, @Nullable Boolean winnerA) {
        List<ServerPlayer> to = audience(m);
        Component score = red(m.nameA).append(Component.literal("  " + m.winsA + " − " + m.winsB + "  ").withStyle(ChatFormatting.WHITE)).append(blue(m.nameB));
        Component head = winnerA == null ? Component.translatable("mmmo.arena.show.round_draw").withStyle(ChatFormatting.GRAY)
                : Component.translatable("mmmo.arena.show.round_win", side(m, winnerA));
        title(to, head, score, 4, 40, 10);
        sound(to, SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 1.0F);
        cheer(m.level, winnerA == null ? 3 : 8);
        if (winnerA != null) for (int i = 0; i < 3; i++) firework(m.level, winnerA ? RED : BLUE, GOLD, false, Math.PI * 2 * i / 3 + m.round);
    }

    /** 試合の決着(winnerA = null は引き分け)。勝者の題・花火の連発・大きな歓声。 */
    public static void finale(Arena.Match m, @Nullable Boolean winnerA, boolean forfeit) {
        List<ServerPlayer> to = audience(m);
        if (winnerA == null) {
            title(to, Component.translatable("mmmo.arena.show.draw").withStyle(s -> s.withColor(GOLD).withBold(true)), null, 5, 50, 15);
            cheer(m.level, 4);
            return;
        }
        Component sub = forfeit ? Component.translatable("mmmo.arena.show.forfeit") : red(m.nameA).append(Component.literal("  " + m.winsA + " − " + m.winsB + "  ").withStyle(ChatFormatting.WHITE)).append(blue(m.nameB));
        title(to, Component.translatable("mmmo.arena.show.winner", side(m, winnerA)).withStyle(s -> s.withColor(GOLD)), sub, 5, 70, 20);
        sound(to, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8F, 1.0F);
        cheer(m.level, 14);
        ServerLevel level = m.level;
        int color = winnerA ? RED : BLUE;
        for (int i = 0; i < FINALE_ROCKETS; i++) {
            final int k = i;
            com.mmmo.core.Scheduler.later(level, i * FINALE_GAP, () -> {
                firework(level, k % 3 == 2 ? GOLD : color, k % 2 == 0 ? GOLD : WHITE, k % 3 != 1, Math.PI * 2 * k / FINALE_ROCKETS);
                if (k % 4 == 3) cheer(level, 4);
            });
        }
    }
}
