package com.mmmo.client.casino;

import com.mmmo.Mmmo;
import com.mmmo.casino.table.Blackjack;
import com.mmmo.casino.table.CardTableStatePayload;
import com.mmmo.casino.table.CasinoTables;
import com.mmmo.casino.table.Deck52;
import com.mmmo.casino.table.MimicChests;
import com.mmmo.casino.table.MimicStatePayload;
import com.mmmo.casino.table.MimicTable;
import com.mmmo.casino.table.ArenaTable;
import com.mmmo.casino.table.PokerHands;
import com.mmmo.casino.table.PoolStatePayload;
import com.mmmo.casino.table.PoolTable;
import com.mmmo.casino.table.PoolZones;
import com.mmmo.casino.table.RaceTable;
import com.mmmo.casino.table.Roulette;
import com.mmmo.casino.table.RouletteStatePayload;
import com.mmmo.casino.table.RouletteTable;
import com.mmmo.casino.table.SeatTable;
import com.mmmo.casino.table.SeatZones;
import com.mmmo.casino.table.TableSpot;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.mob.MmmoMob;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * カジノの遊びの机の見た目(依頼者の決定 2026-11-21: 画面なしで机の上で遊ぶ)。サーバーから届いた様子(RouletteStatePayload・CardTableStatePayload)を覚え、
 * 机の上に枠・字・チップ・札・立体の回転盤と玉を描き、机の上に受付の秒読みや結果の字を浮かべる。視点の先の枠は明るくする(その説明は TableHud)。
 * 枠の場所はサーバーと同じ純関数(Roulette・SeatZones)から引く。机の上の座標 (u, v) は TableSpot。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID, value = Dist.CLIENT)
public final class TableRender {

    private static final ResourceLocation WHITE = Mmmo.id("textures/gui/casino/white.png"), CHIP = Mmmo.id("textures/gui/casino/chip.png"),
            WHEEL = Mmmo.id("textures/gui/casino/wheel.png"), FACE = Mmmo.id("textures/block/card_face.png"), BACK = Mmmo.id("textures/block/card_back.png");
    private static final double RANGE = 40;
    private static final float TOP = (float) TableSpot.TOP;
    /** 色(枠の地・金の縁・赤・黒・緑の 0・押せる枠)。 */
    private static final int FELT = 0xFF185A34, GOLD = 0xFFC8A040, RED = 0xFFB0242C, BLACK = 0xFF1A181E, GREEN = 0xFF289646, BUTTON = 0xFF7A5A22, BUTTON_ON = 0xFFD8A030;
    private static final float TEXT = 0.011F, FLOAT = 0.009F;

    /** 視点の先の机と枠。 */
    public record Hover(TableSpot spot, int zone) {}

    private static final Map<Integer, RouletteStatePayload> ROULETTE = new HashMap<>();
    private static final Map<Integer, CardTableStatePayload> CARDS = new HashMap<>();
    private static final Map<Integer, PoolStatePayload> POOLS = new HashMap<>();
    private static final Map<Integer, MimicStatePayload> MIMIC = new HashMap<>();
    /** 宝箱とミミック: 箱の中身が分かった時刻(机の番号 × 16 + 箱 → tick)と、溜めが始まった時刻(机の番号 → tick)。 */
    private static final Map<Integer, Long> REVEAL = new HashMap<>(), SUSPENSE = new HashMap<>();
    /** 様子が届いた時刻(机の番号 → tick)。残りの秒は、届いた値からこちらで減らす。 */
    private static final Map<Integer, Long> SINCE = new HashMap<>();
    /** 実況(机の番号 → 字・出した時刻・色・大きさ)と、レースの今の先頭・闘技の体力の勝っている側(2026-11-27「演出凝って」)。 */
    private record Call(Component text, long at, int color, float size) {}
    private static final Map<Integer, Call> CALLS = new HashMap<>();
    private static final Map<Integer, Integer> LEAD = new HashMap<>();
    private static final Map<Integer, int[]> FIGHT = new HashMap<>();
    /** 実況の字を出しておく長さ(tick)。 */
    private static final int CALL_TICKS = 34;
    private static long ticks;
    private static int chip = CasinoTables.CHIPS[0];

    private TableRender() {}

    public static void reset() {
        ROULETTE.clear();
        CARDS.clear();
        POOLS.clear();
        MIMIC.clear();
        REVEAL.clear();
        SUSPENSE.clear();
        SINCE.clear();
        CALLS.clear();
        LEAD.clear();
        FIGHT.clear();
        Miniatures.reset();
        chip = CasinoTables.CHIPS[0];
    }

    public static int chip() {
        return chip;
    }

    public static void accept(RouletteStatePayload p) {
        RouletteStatePayload old = ROULETTE.put(p.table(), p);
        if ((old == null || old.phase() != RouletteTable.RESULT) && p.phase() == RouletteTable.RESULT && p.win() > 0) {
            long bet = 0;
            for (RouletteStatePayload.Bet b : p.bets()) if (mine(b.name())) bet += b.amount();
            won(p.table(), Roulette.WHEEL_U, Roulette.WHEEL_V, p.win(), bet);
        }
        if (old == null || old.phase() != p.phase() || Math.abs(remaining(p.table(), old.timer()) - p.timer()) > 5) SINCE.put(p.table(), ticks);
        else ROULETTE.put(p.table(), new RouletteStatePayload(p.table(), p.phase(), old.timer(), p.result(), p.bets(), p.chip(), p.coins(), p.win()));
        chip = p.chip();
        com.mmmo.client.fx.SlotReels.coins(p.coins());
    }

    public static void accept(CardTableStatePayload p) {
        CardTableStatePayload old = CARDS.put(p.table(), p);
        cardCalls(old, p);
        if ((old == null || old.phase() != SeatTable.RESULT) && p.phase() == SeatTable.RESULT)
            for (CardTableStatePayload.Seat seat : p.seats())
                if (mine(seat.name()) && seat.outcome() == SeatTable.WIN) won(p.table(), -1, -1, seat.win(), seat.bet());
        SINCE.put(p.table(), ticks);
        chip = p.chip();
        com.mmmo.client.fx.SlotReels.coins(p.coins());
    }

    public static void accept(PoolStatePayload p) {
        PoolStatePayload old = POOLS.put(p.table(), p);
        if ((old == null || old.phase() != PoolTable.RESULT) && p.phase() == PoolTable.RESULT && p.win() > 0) {
            long bet = 0;
            for (PoolStatePayload.Bet b : p.bets()) if (mine(b.name())) bet += b.amount();
            won(p.table(), -1, -1, p.win(), bet);
        }
        if (old == null || old.phase() != p.phase() || Math.abs(remaining(p.table(), old.timer()) - p.timer()) > 5) SINCE.put(p.table(), ticks);
        else POOLS.put(p.table(), new PoolStatePayload(p.table(), p.phase(), old.timer(), p.entrants(), p.odds10(), p.power(), p.winner(), p.script(), p.bets(), p.chip(), p.coins(), p.win()));
        chip = p.chip();
        com.mmmo.client.fx.SlotReels.coins(p.coins());
    }

    /**
     * 宝箱とミミック(依頼者の選択 2026-11-27): 溜めの始まりに揺れの強さの実況、宝箱が開くたびに倍率の字と金貨、ミミックは噛みつきの音と赤い字、降りた時の払い戻しは当たりの演出。
     */
    public static void accept(MimicStatePayload p) {
        MimicStatePayload old = MIMIC.put(p.table(), p);
        if (old == null || old.phase() != p.phase() || old.picking() != p.picking() || Math.abs(remaining(p.table(), old.timer()) - p.timer()) > 5) SINCE.put(p.table(), ticks);
        else MIMIC.put(p.table(), new MimicStatePayload(p.table(), p.phase(), old.timer(), p.owner(), p.bet(), p.mimics(), p.opened(), p.picking(), p.sign(), p.mask(), p.bitten(), p.win(), p.chip(), p.coins()));
        chip = p.chip();
        com.mmmo.client.fx.SlotReels.coins(p.coins());
        if (p.table() < 0 || p.table() >= CasinoTables.ALL.size()) return;
        TableSpot spot = CasinoTables.ALL.get(p.table());
        Vec3 at = spot.center();
        if (p.phase() == MimicTable.OPENING && p.picking() >= 0 && (old == null || old.phase() != MimicTable.OPENING || old.picking() != p.picking())) {
            SUSPENSE.put(p.table(), ticks);
            sound(at, SoundEvents.CHEST_LOCKED, 0.6F, 1.2F);
            if (p.sign() == MimicChests.GLOW_SIGN) call(p.table(), Component.translatable("mmmo.casino.mimic.call.glow"), 0xFFFFE070, 1.8F);
            else if (p.sign() == 2) call(p.table(), Component.translatable("mmmo.casino.mimic.call.shake2"), 0xFFFF6040, 1.8F);
            else if (p.sign() == 1) call(p.table(), Component.translatable("mmmo.casino.mimic.call.shake1"), 0xFFFFC080, 1.4F);
        }
        int was = old == null ? 0 : old.opened();
        int fresh = p.opened() & ~was;
        for (int i = 0; i < MimicChests.COUNT; i++) {
            if ((fresh >> i & 1) == 0) continue;
            REVEAL.put(p.table() * 16 + i, ticks);
            int k = Integer.bitCount(p.opened());
            double[] q = MimicChests.rect(i);
            Vec3 c = spot.world((q[0] + q[2]) / 2, (q[1] + q[3]) / 2);
            sound(c, SoundEvents.CHEST_OPEN, 0.8F, 1.1F);
            sound(c, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 0.8F + 0.12F * k);
            CasinoFx.celebrate(c.add(0, 0.3, 0), spot.origin().getY(), com.mmmo.casino.WinTier.SMALL);
            call(p.table(), Component.translatable("mmmo.casino.mimic.call.safe", times(MimicChests.multiplier(k, p.mimics()))), 0xFFFFE070, 1.3F + 0.12F * k);
        }
        if (p.bitten() >= 0 && (old == null || old.bitten() != p.bitten())) {
            REVEAL.put(p.table() * 16 + p.bitten(), ticks);
            sound(at, SoundEvents.EVOKER_FANGS_ATTACK, 1.0F, 0.8F);
            sound(at, SoundEvents.CHEST_CLOSE, 1.0F, 0.6F);
            sound(at, SoundEvents.RAVAGER_ROAR, 0.35F, 1.6F);
            call(p.table(), Component.translatable("mmmo.casino.mimic.call.bitten"), 0xFFFF3030, 2.1F);
        }
        if (p.phase() == MimicTable.RESULT && (old == null || old.phase() != MimicTable.RESULT) && p.win() > 0) {
            if (MimicChests.cleared(p.opened(), p.mimics())) {
                call(p.table(), Component.translatable("mmmo.casino.mimic.call.clear"), 0xFFFFFFFF, 2.2F);
                sound(at, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8F, 1.0F);
            }
            if (mine(p.owner())) won(p.table(), -1, -1, p.win(), p.bet());
        }
        if (p.phase() == MimicTable.IDLE) for (int i = 0; i < MimicChests.COUNT; i++) REVEAL.remove(p.table() * 16 + i);
    }

    /** 倍率の字(×1.29)。 */
    public static String times(double m) {
        return "×" + String.format(java.util.Locale.ROOT, "%.2f", m);
    }

    @Nullable
    public static MimicStatePayload mimic(int table) {
        return MIMIC.get(table);
    }

    private static boolean mine(String name) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getGameProfile().getName().equals(name);
    }

    /** 自分の当たり(依頼者の指示 2026-11-26「射幸心を煽るように」): 机の (u, v)(負なら真ん中)から金貨が噴き出し、大当たり以上は画面の字。 */
    private static void won(int table, double u, double v, long win, long bet) {
        if (table < 0 || table >= CasinoTables.ALL.size()) return;
        TableSpot spot = CasinoTables.ALL.get(table);
        Vec3 at = u < 0 ? spot.center() : spot.world(u, v);
        int tier = com.mmmo.casino.WinTier.of(win, bet);
        CasinoFx.celebrate(at.add(0, 0.15, 0), spot.origin().getY(), tier);
        CasinoFx.banner(tier, win, false);
    }

    @Nullable
    public static PoolStatePayload pool(int table) {
        return POOLS.get(table);
    }

    @Nullable
    public static RouletteStatePayload roulette(int table) {
        return ROULETTE.get(table);
    }

    @Nullable
    public static CardTableStatePayload cards(int table) {
        return CARDS.get(table);
    }

    /** その段の残り(tick)。 */
    public static int remaining(int table, int timer) {
        return (int) Math.max(0, timer - (ticks - SINCE.getOrDefault(table, ticks)));
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        ticks++;
        // ミニチュアの魔物を 1 tick 進める(歩きの速さ = 机の上の速さを本物の大きさへ直した値)
        // ルーレット: 玉が枡を越えるたびに小さく鳴る(だんだん間が開く)。残り 1 秒から鼓動
        for (TableSpot spot : CasinoTables.ALL) {
            RouletteStatePayload r = ROULETTE.get(spot.index());
            if (r == null || r.phase() != RouletteTable.SPINNING || r.result() < 0 || mc.player == null || spot.center().distanceToSqr(mc.player.position()) > RANGE * RANGE) continue;
            int left = remaining(spot.index(), r.timer());
            float spun = Mth.clamp(1F - left / (float) Roulette.SPIN_TICKS, 0F, 1F);
            int pocket = (int) Math.floor(-5F * Roulette.WHEEL.length * (1F - spun) * (1F - spun));
            Integer was = LEAD.put(-1 - spot.index(), pocket);
            if (was != null && was != pocket) sound(spot.center(), SoundEvents.NOTE_BLOCK_HAT.value(), 0.35F, 1.2F + 0.8F * spun);
            if (left < 20 && left % 5 == 0) sound(spot.center(), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.7F, 1.0F);
        }
        for (TableSpot spot : CasinoTables.ALL) {
            MimicStatePayload m = MIMIC.get(spot.index());
            if (m == null || m.phase() != MimicTable.OPENING || m.picking() < 0 || mc.player == null || spot.center().distanceToSqr(mc.player.position()) > RANGE * RANGE) continue;
            long age = ticks - SUSPENSE.getOrDefault(spot.index(), ticks);
            double[] q = MimicChests.rect(m.picking());
            Vec3 c = spot.world((q[0] + q[2]) / 2, (q[1] + q[3]) / 2);
            int beat = m.sign() == 2 ? 4 : m.sign() == 1 ? 5 : 7;
            if (age % beat == 0) sound(c, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.7F, 0.9F + age * 0.015F);
            if (m.sign() == 2 && age % 3 == 0) sound(c, SoundEvents.CHEST_LOCKED, 0.5F, 0.8F + mc.level.random.nextFloat() * 0.4F);
            if (m.sign() == 1 && age % 8 == 4) sound(c, SoundEvents.CHEST_LOCKED, 0.4F, 1.0F);
            if (m.sign() == MimicChests.GLOW_SIGN) {
                if (age % 4 == 0) sound(c, SoundEvents.AMETHYST_CLUSTER_STEP, 0.8F, 1.2F + age * 0.02F);
                for (int k = 0; k < 2; k++)
                    mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.WAX_ON, c.x + (mc.level.random.nextDouble() - 0.5) * 0.5, c.y + 0.3, c.z + (mc.level.random.nextDouble() - 0.5) * 0.4, 0, 0.6, 0);
            }
        }
        for (TableSpot spot : CasinoTables.ALL) {
            PoolStatePayload s = POOLS.get(spot.index());
            if (s == null || mc.player == null || spot.center().distanceToSqr(mc.player.position()) > RANGE * RANGE) continue;
            boolean race = spot.kind() == TableSpot.Kind.RACE;
            float t = elapsed(spot, s, 0);
            commentary(mc, spot, s, race, t);
            for (int i = 0; i < s.entrants().length; i++) {
                MmmoMob e = Miniatures.get(mc, spot.index(), i, PoolTable.ROSTER[s.entrants()[i]], spot.center());
                if (e == null) continue;
                double speed = 0;
                if (race && s.phase() == PoolTable.RUNNING && s.script().length > PoolZones.RUNNERS) {
                    double du = (raceProgress(s.script(), i, t + 1) - raceProgress(s.script(), i, t)) * (PoolZones.FINISH_U - PoolZones.START_U);
                    speed = du * 20 / (RACER / Math.max(e.getBbHeight(), e.getBbWidth()));
                }
                e.miniatureTick(speed);
            }
        }
    }

    /**
     * 実況(2026-11-27「競馬なら逆転まくり」): レースは先頭が替わるたび「N 番 名前 先頭!」、残り 4 分の 1 で「最後の直線!」と鼓動、
     * 終盤に先頭を奪うと「大逆転!!」、1 着がゴールで「ゴール!」。闘技は体力の多い側が入れ替わると「逆転!!」、どちらかが 25 以下で「ピンチ!」、倒れて「決着!」。
     * 勝ち負けは変えない(サーバーの筋のまま。字と音だけ)。
     */
    private static void commentary(Minecraft mc, TableSpot spot, PoolStatePayload s, boolean race, float t) {
        int table = spot.index();
        if (s.phase() != PoolTable.RUNNING) {
            LEAD.remove(table);
            FIGHT.remove(table);
            return;
        }
        Vec3 at = spot.center();
        if (race) {
            if (s.script().length <= PoolZones.RUNNERS) return;
            int win = RaceTable.WIN_TICKS, lead = com.mmmo.casino.table.RaceShow.leader(s.script(), t);
            Integer was = LEAD.put(table, lead);
            boolean late = t > win * 0.72;
            if (was != null && was != lead && t > 16 && t < win) {
                Component mob = Component.translatable("entity.mmmo." + PoolTable.ROSTER[s.entrants()[lead]]);
                if (late) {
                    call(table, Component.translatable("mmmo.casino.race.call.reverse", lead + 1, mob), 0xFFFF5050, 1.9F);
                    sound(at, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.8F, 1.0F);
                    sound(at, SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 1.6F);
                } else {
                    call(table, Component.translatable("mmmo.casino.race.call.lead", lead + 1, mob), 0xFFFFE890, 1.3F);
                    sound(at, SoundEvents.NOTE_BLOCK_HAT.value(), 0.8F, 1.4F);
                }
            }
            int stretch = Math.round(win * 0.75F);
            if ((int) t == stretch) {
                call(table, Component.translatable("mmmo.casino.race.call.stretch"), 0xFFFFD24A, 1.6F);
                sound(at, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.0F, 0.8F);
            }
            if (t > stretch && t < win && (int) t % 4 == 0) sound(at, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 0.6F, 1.0F + (t - stretch) / (win - stretch));
            if ((int) t == win) {
                call(table, Component.translatable("mmmo.casino.race.call.goal"), 0xFFFFFFFF, 2.0F);
                sound(at, SoundEvents.FIREWORK_ROCKET_BLAST, 1.0F, 1.0F);
            }
            return;
        }
        // 闘技: 当たりを 1 つずつ数える
        int[] hp = {ArenaTable.HP, ArenaTable.HP};
        int hits = 0;
        for (int k = 0; k < s.script().length; k++) {
            if (t < ArenaTable.FIRST_TICKS + k * ArenaTable.HIT_TICKS) break;
            hp[1 - s.script()[k] / 1000] -= s.script()[k] % 1000;
            hits++;
        }
        int[] seen = FIGHT.computeIfAbsent(table, k -> new int[] {0, -1, 0});   // 数えた当たり・体力の多い側・ピンチを言ったか
        if (hits == seen[0]) return;
        seen[0] = hits;
        int ahead = hp[0] == hp[1] ? seen[1] : hp[0] > hp[1] ? 0 : 1;
        if (hp[0] <= 0 || hp[1] <= 0) {
            call(table, Component.translatable("mmmo.casino.arena.call.ko"), 0xFFFFFFFF, 2.0F);
            sound(at, SoundEvents.FIREWORK_ROCKET_BLAST, 1.0F, 0.8F);
        } else if (seen[1] >= 0 && ahead != seen[1]) {
            call(table, Component.translatable("mmmo.casino.arena.call.reverse"), 0xFFFF5050, 1.9F);
            sound(at, SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 1.6F);
            sound(at, SoundEvents.PLAYER_ATTACK_CRIT, 1.0F, 0.8F);
        } else if (seen[2] == 0 && Math.min(hp[0], hp[1]) <= 25) {
            seen[2] = 1;
            call(table, Component.translatable("mmmo.casino.arena.call.pinch"), 0xFFFFB040, 1.6F);
            sound(at, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.0F, 0.7F);
        }
        seen[1] = ahead;
    }

    /**
     * 札の机の実況(2026-11-27「演出凝って」): ブラックジャックは配り手のブラックジャックと自分のブラックジャック(配り手が引く時の煽りとバーストは依頼者の指示で消した)。
     * ポーカーは結果で、自分の役がストレート以上なら役の名前を大きく。勝ち負けは変えない。
     */
    private static void cardCalls(@Nullable CardTableStatePayload old, CardTableStatePayload p) {
        if (p.table() < 0 || p.table() >= CasinoTables.ALL.size()) return;
        TableSpot spot = CasinoTables.ALL.get(p.table());
        boolean bj = spot.kind() == TableSpot.Kind.BLACKJACK;
        Vec3 at = spot.center();
        int oldLen = old == null ? 0 : old.dealer().length;
        boolean open = p.dealer().length > 0;
        for (int c : p.dealer()) open &= c >= 0;
        if (bj) {
            // 自分のブラックジャック(配った時)
            for (CardTableStatePayload.Seat seat : p.seats()) {
                boolean was = false;
                if (old != null) for (CardTableStatePayload.Seat o : old.seats()) if (o.name().equals(seat.name()) && o.state() == SeatTable.NATURAL) was = true;
                if (mine(seat.name()) && seat.state() == SeatTable.NATURAL && !was) {
                    call(p.table(), Component.translatable("mmmo.casino.blackjack.call.natural"), 0xFFFFD24A, 2.0F);
                    sound(at, SoundEvents.PLAYER_LEVELUP, 0.8F, 1.4F);
                }
            }
            if (open && p.phase() >= SeatTable.DEALER && (old == null || p.dealer().length != oldLen || old.phase() < SeatTable.DEALER)) {
                List<Integer> list = new ArrayList<>();
                for (int c : p.dealer()) list.add(c);
                int total = Blackjack.total(list);
                // 配り手のバースト・引く時の煽りは出さない(依頼者の指示 2026-11-27「引くか バースト消して」)
                if (total <= 21 && Blackjack.natural(list)) {
                    call(p.table(), Component.translatable("mmmo.casino.blackjack.call.dealer_natural"), 0xFFB0B0C0, 1.6F);
                    sound(at, SoundEvents.NOTE_BLOCK_BASS.value(), 1.0F, 0.6F);
                }
            }
            return;
        }
        // ポーカー: 結果で自分の役(ストレート以上)を大きく
        if (p.phase() == SeatTable.RESULT && (old == null || old.phase() != SeatTable.RESULT)) {
            for (CardTableStatePayload.Seat seat : p.seats()) {
                if (!mine(seat.name()) || seat.cards().length != 5) continue;
                int cat = PokerHands.category(PokerHands.score(seat.cards()));
                if (cat >= PokerHands.STRAIGHT) {
                    call(p.table(), Component.translatable("mmmo.casino.poker.call.hand", Component.translatable("mmmo.casino.poker.hand." + cat)), 0xFFFFD24A, 1.6F + 0.1F * cat);
                    sound(at, SoundEvents.PLAYER_LEVELUP, 0.8F, 0.9F + 0.08F * cat);
                }
            }
        }
    }

    private static void call(int table, Component text, int color, float size) {
        CALLS.put(table, new Call(text, ticks, color, size));
    }

    private static void sound(Vec3 at, net.minecraft.sounds.SoundEvent s, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.level.playLocalSound(at.x, at.y, at.z, s, net.minecraft.sounds.SoundSource.BLOCKS, volume, pitch, false);
    }

    /** 走り・戦いが始まってからの tick(その段でなければ 0)。 */
    private static float elapsed(TableSpot spot, PoolStatePayload s, float partial) {
        if (s.phase() != PoolTable.RUNNING) return 0;
        int total = spot.kind() == TableSpot.Kind.RACE ? RaceTable.WIN_TICKS + RaceTable.GAP_TICKS * (PoolZones.RUNNERS - 1) + RaceTable.AFTER_TICKS
                : ArenaTable.FIRST_TICKS + ArenaTable.HIT_TICKS * s.script().length + ArenaTable.AFTER_TICKS;
        return Math.max(0, total - remaining(spot.index(), s.timer()) + partial);
    }

    /** レース: 枠 lane の魔物の進み(0 = スタート、1 = ゴール)。着順が早いほど早く着き、途中は種から作った揺れで前後する。 */
    public static double raceProgress(int[] script, int lane, double t) {
        // 逆転の多い走り(casino/table/RaceShow。2026-11-27「競馬なら逆転まくり」)
        if (script.length > PoolZones.RUNNERS) return com.mmmo.casino.table.RaceShow.progress(script, lane, t);
        int rank = 0;
        for (int k = 0; k < PoolZones.RUNNERS; k++) if (script[k] == lane) rank = k;
        double s = Mth.clamp(t / (RaceTable.WIN_TICKS + rank * RaceTable.GAP_TICKS), 0, 1);
        return Mth.clamp(s + 0.07 * Math.sin(Math.PI * s) * Math.sin((script[PoolZones.RUNNERS] + lane * 37) * 0.61 + 7 * s), 0, 1);
    }

    /** 視点の先の机の枠(机でなければ null。枠の外は zone = -1)。 */
    @Nullable
    public static Hover hover(Minecraft mc) {
        if (mc.level == null || mc.screen != null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        if (!mc.level.getBlockState(hit.getBlockPos()).is(ModBlocks.CASINO_TABLE.get())) return null;
        TableSpot spot = CasinoTables.at(hit.getBlockPos());
        if (spot == null) return null;
        double[] uv = spot.local(hit.getLocation());
        int zone = switch (spot.kind()) {
            case ROULETTE -> Roulette.zoneAt(uv[0], uv[1]);
            case RACE, ARENA -> PoolZones.zoneAt(spot.kind(), uv[0], uv[1]);
            case MIMIC -> MimicChests.zoneAt(uv[0], uv[1]);
            default -> SeatZones.zoneAt(spot.kind(), uv[0], uv[1]);
        };
        return new Hover(spot, zone);
    }

    // ---- 描く

    private static PoseStack pose;
    private static MultiBufferSource.BufferSource buf;
    private static Font font;
    private static int light;
    private static float yaw;

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Hover hover = mc.options.hideGui ? null : hover(mc);
        pose = event.getPoseStack();
        buf = mc.renderBuffers().bufferSource();
        font = mc.font;
        boolean any = false;
        for (TableSpot spot : CasinoTables.ALL) {
            if (spot.center().distanceToSqr(cam) > RANGE * RANGE || !mc.level.getBlockState(spot.origin()).is(ModBlocks.CASINO_TABLE.get())) continue;
            any = true;
            light = LevelRenderer.getLightColor(mc.level, spot.origin().above());
            yaw = -spot.facing().getOpposite().toYRot();
            pose.pushPose();
            pose.translate(spot.origin().getX() + 0.5 - cam.x, spot.origin().getY() - cam.y, spot.origin().getZ() + 0.5 - cam.z);
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            int zone = hover != null && hover.spot() == spot ? hover.zone() : -1;
            switch (spot.kind()) {
                case ROULETTE -> roulette(mc, spot, zone, partial);
                case RACE, ARENA -> pool(mc, spot, zone, partial);
                case MIMIC -> mimicTable(mc, spot, zone, partial);
                default -> cardTable(mc, spot, zone);
            }
            pose.popPose();
        }
        if (any) buf.endBatch();
    }

    // -- ルーレット

    private static void roulette(Minecraft mc, TableSpot spot, int hover, float partial) {
        RouletteStatePayload s = ROULETTE.get(spot.index());
        int phase = s == null ? RouletteTable.IDLE : s.phase(), left = s == null ? 0 : remaining(spot.index(), s.timer()), result = s == null ? -1 : s.result();
        // 回転盤(立体。依頼者の指示 2026-11-21: 外の縁と玉の走る溝は動かず、中の盤だけがゆっくり回り続ける)と玉
        float turn = (ticks + partial) * 1.5F;
        float r = (float) Roulette.WHEEL_R;
        pose.pushPose();
        pose.translate(Roulette.WHEEL_U - 0.5, TOP, -(Roulette.WHEEL_V - 0.5));
        lathe(r, 0, ROTOR_FROM);
        pose.mulPose(Axis.YP.rotationDegrees(-turn));
        lathe(r, ROTOR_FROM, WHEEL_PROFILE.length - 1);
        // 枡の仕切り(金の薄い板)と、中心の取っ手(十字の棒)
        int pockets = Roulette.WHEEL.length;
        for (int i = 0; i < pockets; i++) {
            double a = Math.toRadians((i + 0.5) * 360.0 / pockets);
            float sx = (float) Math.sin(a), sz = (float) -Math.cos(a), y0 = heightAt(0.6F);
            wall(sx * r * 0.44F, sz * r * 0.44F, sx * r * 0.79F, sz * r * 0.79F, y0, y0 + 0.028F, 0xFFD8B050);
        }
        for (int k = 0; k < 2; k++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(k * 90));
            box(-r * 0.26F, 0.2F, -0.022F, r * 0.26F, 0.235F, 0.022F, 0xFFE8C860);
            for (int e = -1; e <= 1; e += 2) box(e * r * 0.26F - 0.035F, 0.19F, -0.035F, e * r * 0.26F + 0.035F, 0.245F, 0.035F, 0xFFF4DC80);
            pose.popPose();
        }
        if (result >= 0) {
            float spun = phase == RouletteTable.SPINNING ? Mth.clamp(1F - (left - partial) / Roulette.SPIN_TICKS, 0F, 1F) : 1F;
            float extra = -360F * 5F * (1F - spun) * (1F - spun);
            float in = Mth.clamp((spun - 0.6F) / 0.4F, 0F, 1F);
            float frac = Mth.lerp(in * in * (3 - 2 * in), 0.85F, 0.6F);
            double a = Math.toRadians(Roulette.pocket(result) * 360.0 / pockets + extra);
            float bx = (float) (r * frac * Math.sin(a)), bz = (float) (-r * frac * Math.cos(a)), by = heightAt(frac);
            box(bx - BALL, by, bz - BALL, bx + BALL, by + BALL * 2, bz + BALL, 0xFFF8F8F8);
        }
        pose.popPose();
        // 枠(金の地の上に、少し小さく色の枡)
        double[] z0 = Roulette.rect(0), last = Roulette.rect(36), out = Roulette.rect(Roulette.LOW);
        zone(new double[] {z0[0] - 0.02, out[1] - 0.02, last[2] + 0.02, last[3] + 0.02}, 0.002F, GOLD, 0);
        boolean show = phase == RouletteTable.RESULT && (ticks / 5) % 2 == 0;
        for (int z = 0; z < Roulette.ZONES; z++) {
            double[] q = Roulette.rect(z);
            int color = z == 0 ? GREEN : z <= 36 ? (Roulette.red(z) ? RED : BLACK) : z == Roulette.RED ? RED : z == Roulette.BLACK ? BLACK : z >= Roulette.CHIP ? BUTTON : FELT;
            if (z >= Roulette.CHIP) zone(new double[] {q[0] - 0.012, q[1] - 0.012, q[2] + 0.012, q[3] + 0.012}, 0.002F, GOLD, 0);
            zone(q, 0.004F, show && result >= 0 && Roulette.pays(z, result) > 0 ? 0xFFF0E0A0 : color, 0.012);
            Component label = z <= 36 ? Component.literal(String.valueOf(z)) : z == Roulette.CHIP ? Component.translatable("mmmo.casino.table.chip", chip)
                    : Component.translatable("mmmo.casino.roulette.zone." + z);
            text(label, (q[0] + q[2]) / 2, (q[1] + q[3]) / 2, z <= 36 ? TEXT : 0.012F, show && result >= 0 && Roulette.pays(z, result) > 0 ? 0xFF202020 : 0xFFFFFFFF);
            if (z == hover) zoneGlow(q);
        }
        // 賭け(人ごとに色の違うチップ。枚数は上に)
        if (s != null) {
            Map<Integer, Integer> stack = new HashMap<>();
            for (RouletteStatePayload.Bet b : s.bets()) {
                double[] q = Roulette.rect(b.zone());
                int n = stack.merge(b.zone(), 1, Integer::sum) - 1;
                double cu = (q[0] + q[2]) / 2 + (n % 2 == 0 ? -0.06 : 0.06) * Math.min(1, n), cv = (q[1] + q[3]) / 2 - 0.06 + 0.05 * (n / 2);
                chip(cu, cv, b.name(), b.amount(), 0.006F + 0.003F * n);
            }
        }
        // 浮かぶ字(盤の上)
        Component line = phase == RouletteTable.BETTING ? Component.translatable("mmmo.casino.table.betting", (left + 19) / 20)
                : phase == RouletteTable.SPINNING ? Component.translatable("mmmo.casino.roulette.spinning")
                : phase == RouletteTable.RESULT && result >= 0 ? Component.translatable("mmmo.casino.roulette.result", result,
                        Component.translatable(result == 0 ? "mmmo.casino.roulette.green" : Roulette.red(result) ? "mmmo.casino.roulette.zone.39" : "mmmo.casino.roulette.zone.40")) : null;
        double[] chipBox = Roulette.rect(Roulette.CHIP), clearBox = Roulette.rect(Roulette.CLEAR);
        if (line != null) text(line, (chipBox[2] + clearBox[0]) / 2, (chipBox[1] + chipBox[3]) / 2, 0.011F, 0xFFFFE890);
        if (phase == RouletteTable.RESULT && line != null) floating(line, Roulette.WHEEL_U, Roulette.WHEEL_V, 0.45F, 1.8F, 0xFFFFD24A, 0);
        if (s != null && phase == RouletteTable.RESULT && s.win() > 0) floating(Component.translatable("mmmo.casino.slot.win", s.win()), Roulette.WHEEL_U, Roulette.WHEEL_V, 0.45F, 1.5F, 0xFFFFD24A, 12);
    }

    // -- 魔物レース・魔物の闘技

    /** ミニチュアの大きさ(ブロック。レース・闘技)。 */
    private static final float RACER = 0.3F, FIGHTER = 0.46F;
    private static final int SAND = 0xFFD8C088, SAND_D = 0xFFC8AE74;

    private static void pool(Minecraft mc, TableSpot spot, int hover, float partial) {
        PoolStatePayload s = POOLS.get(spot.index());
        TableSpot.Kind kind = spot.kind();
        boolean race = kind == TableSpot.Kind.RACE;
        int phase = s == null ? PoolTable.OPEN : s.phase(), left = s == null ? 0 : remaining(spot.index(), s.timer());
        // 下の段: チップ・取り消し・今の様子
        double[] chipBox = PoolZones.rect(kind, PoolZones.CHIP), clearBox = PoolZones.rect(kind, PoolZones.CLEAR);
        button(chipBox, Component.translatable("mmmo.casino.table.chip", chip), false, hover == PoolZones.CHIP);
        button(clearBox, Component.translatable("mmmo.casino.table.clear"), false, hover == PoolZones.CLEAR);
        Component name = s != null && s.winner() >= 0 ? Component.translatable("entity.mmmo." + PoolTable.ROSTER[s.entrants()[s.winner()]]) : Component.empty();
        Component line = phase == PoolTable.BETTING ? Component.translatable("mmmo.casino.table.betting", (left + 19) / 20)
                : phase == PoolTable.RUNNING ? Component.translatable(race ? "mmmo.casino.race.running" : "mmmo.casino.arena.running")
                : phase == PoolTable.RESULT ? Component.translatable("mmmo.casino.pool.winner", name) : Component.translatable("mmmo.casino.pool.open");
        text(line, (chipBox[2] + clearBox[0]) / 2, (chipBox[1] + chipBox[3]) / 2, 0.011F, 0xFFFFE890);
        // 舞台(走路・闘技場)
        if (race) {
            for (int i = 0; i < PoolZones.RUNNERS; i++) {
                double v0 = PoolZones.LANE_V0 + i * PoolZones.LANE_H;
                zone(new double[] {PoolZones.START_U - 0.3, v0, PoolZones.FINISH_U + 0.3, v0 + PoolZones.LANE_H}, 0.003F, i % 2 == 0 ? SAND : SAND_D, 0);
                text(Component.literal(String.valueOf(i + 1)), PoolZones.START_U - 0.42, v0 + PoolZones.LANE_H / 2, 0.012F, 0xFFFFFFFF);
            }
            double v0 = PoolZones.LANE_V0, v1 = PoolZones.LANE_V0 + PoolZones.RUNNERS * PoolZones.LANE_H;
            zone(new double[] {PoolZones.START_U + 0.14, v0, PoolZones.START_U + 0.17, v1}, 0.004F, 0xFFFFFFFF, 0);
            for (int k = 0; k < PoolZones.RUNNERS * 4; k++)   // ゴールは市松
                zone(new double[] {PoolZones.FINISH_U + 0.14 + (k % 2) * 0.04, v0 + k * PoolZones.LANE_H / 4, PoolZones.FINISH_U + 0.18 + (k % 2) * 0.04, v0 + (k + 1) * PoolZones.LANE_H / 4}, 0.004F,
                        0xFFFFFFFF, 0);
        } else {
            float x = (float) (PoolZones.RING_U - 0.5), z = (float) -(PoolZones.RING_V - 0.5), r = (float) PoolZones.RING_R;
            flat(CHIP, x - r - 0.05F, z - r - 0.05F, x + r + 0.05F, z + r + 0.05F, 0.003F, 0xFF6A4A2A, false, false);
            flat(CHIP, x - r, z - r, x + r, z + r, 0.004F, SAND, false, false);
        }
        if (s == null) return;
        // 賭ける枠(番号・名前・倍率・強さ)と賭け
        for (int i = 0; i < s.entrants().length; i++) {
            double[] q = PoolZones.rect(kind, i);
            boolean won = phase == PoolTable.RESULT && s.winner() == i;
            zone(new double[] {q[0] - 0.012, q[1] - 0.012, q[2] + 0.012, q[3] + 0.012}, 0.002F, GOLD, 0);
            zone(q, 0.004F, won && (ticks / 5) % 2 == 0 ? 0xFF8A7A30 : FELT, 0.012);
            Component mob = Component.translatable("entity.mmmo." + PoolTable.ROSTER[s.entrants()[i]]);
            double cu = (q[0] + q[2]) / 2 - (race ? 0.12 : 0.2);
            text(race ? Component.literal((i + 1) + " ").append(mob) : mob, cu, q[3] - 0.13, 0.009F, 0xFFFFFFFF);
            text(Component.translatable(race ? "mmmo.casino.race.odds" : "mmmo.casino.arena.odds", s.power()[i], String.valueOf(s.odds10()[i] * 10)), cu, q[1] + 0.14, 0.009F,
                    0xFFFFE890);
            if (i == hover) zoneGlow(q);
        }
        Map<Integer, Integer> stack = new HashMap<>();
        for (PoolStatePayload.Bet b : s.bets()) {
            double[] q = PoolZones.rect(kind, b.option());
            int n = stack.merge(b.option(), 1, Integer::sum) - 1;
            chip(q[2] - 0.16 - 0.05 * n, (q[1] + q[3]) / 2 + 0.04 * (n % 2), b.name(), b.amount(), 0.006F + 0.003F * n);
        }
        // ミニチュア
        float t = elapsed(spot, s, partial);
        if (race) {
            boolean run = phase == PoolTable.RUNNING && s.script().length > PoolZones.RUNNERS;
            for (int i = 0; i < s.entrants().length; i++) {
                MmmoMob e = Miniatures.get(mc, spot.index(), i, PoolTable.ROSTER[s.entrants()[i]], spot.center());
                if (e == null) continue;
                double prog = run ? raceProgress(s.script(), i, t) : phase == PoolTable.RESULT ? 1 : 0;
                // 勝った魔物は結果の間、小さく跳ねる
                float hop = phase == PoolTable.RESULT && s.winner() == i ? 0.08F * Math.abs(Mth.sin((ticks + partial) * 0.4F)) : 0;
                pose.pushPose();
                pose.translate(PoolZones.START_U + prog * (PoolZones.FINISH_U - PoolZones.START_U) - 0.5, TOP + 0.005 + hop, -(PoolZones.laneV(i) - 0.5));
                Miniatures.render(e, pose, buf, light, RACER, -90F, 0F, partial);
                pose.popPose();
            }
        } else if (s.entrants().length == 2) {
            int[] hp = {ArenaTable.HP, ArenaTable.HP};
            float[] lunge = new float[2], back = new float[2];
            int popSide = -1, popDamage = 0;
            float fallen = -1;
            boolean fight = phase == PoolTable.RUNNING || phase == PoolTable.RESULT;
            if (fight) {
                for (int k = 0; k < s.script().length; k++) {
                    int attacker = s.script()[k] / 1000, damage = s.script()[k] % 1000;
                    float at = ArenaTable.FIRST_TICKS + k * ArenaTable.HIT_TICKS, d = phase == PoolTable.RESULT ? 999 : t - at;
                    if (d >= -5 && d < 5) lunge[attacker] = 0.24F * (1F - Math.abs(d) / 5F);
                    if (d < 0) continue;
                    hp[1 - attacker] -= damage;
                    if (d < 6 && damage > 0) back[1 - attacker] = 0.07F * (1F - d / 6F);
                    if (d < 14) {
                        popSide = 1 - attacker;
                        popDamage = damage;
                    }
                    if (hp[1 - attacker] <= 0) fallen = d;
                }
            }
            for (int i = 0; i < 2; i++) {
                MmmoMob e = Miniatures.get(mc, spot.index(), i, PoolTable.ROSTER[s.entrants()[i]], spot.center());
                if (e == null) continue;
                int dir = i == 0 ? 1 : -1;
                double u = PoolZones.RING_U - dir * PoolZones.FIGHT_GAP + dir * (lunge[i] - back[i]);
                boolean down = fight && hp[i] <= 0;
                float hop = phase == PoolTable.RESULT && s.winner() == i ? 0.1F * Math.abs(Mth.sin((ticks + partial) * 0.4F)) : 0;
                pose.pushPose();
                pose.translate(u - 0.5, TOP + 0.006 + hop, -(PoolZones.RING_V - 0.5));
                Miniatures.render(e, pose, buf, light, FIGHTER, i == 0 ? -90F : 90F, down ? 90F * Mth.clamp(fallen / 8F, 0F, 1F) * dir : 0F, partial);
                pose.popPose();
                if (fight) floating(Component.translatable("mmmo.casino.arena.hp", Math.max(0, hp[i])), u, PoolZones.RING_V, 0.62F, 1F, hp[i] > 30 ? 0xFFFFFFFF : 0xFFFF8070, 0);
                if (popSide == i && phase == PoolTable.RUNNING)
                    floating(Component.literal(popDamage > 0 ? "-" + popDamage : "miss"), u, PoolZones.RING_V, 0.62F, 1.3F, 0xFFFFD24A, -11);
            }
        }
        if (phase == PoolTable.RESULT && s.win() > 0)
            floating(Component.translatable("mmmo.casino.slot.win", s.win()), spot.cols() / 2.0, race ? PoolZones.laneV(2) : PoolZones.RING_V, 0.8F, 1.6F, 0xFFFFD24A, 0);
        // 実況の字(跳ねて出て、上へ抜ける)
        Call c = CALLS.get(spot.index());
        if (c != null && phase == PoolTable.RUNNING && ticks - c.at() < CALL_TICKS) {
            float age = ticks - c.at() + partial, pop = age < 4 ? 1.6F - 0.15F * age : 1F;
            floating(c.text(), spot.cols() / 2.0, race ? PoolZones.laneV(2) : PoolZones.RING_V, 0.75F + age * 0.004F, c.size() * pop, c.color(), 0);
        }
    }

    // -- 札の机

    private static void cardTable(Minecraft mc, TableSpot spot, int hover) {
        CardTableStatePayload s = CARDS.get(spot.index());
        boolean bj = spot.kind() == TableSpot.Kind.BLACKJACK;
        int phase = s == null ? SeatTable.IDLE : s.phase(), left = s == null ? 0 : remaining(spot.index(), s.timer());
        String me = mc.player == null ? "" : mc.player.getGameProfile().getName();
        for (int z : new int[] {SeatZones.CHIP, SeatZones.CLEAR}) {
            double[] q = SeatZones.rect(spot.kind(), z);
            button(q, z == SeatZones.CHIP ? Component.translatable("mmmo.casino.table.chip", chip) : Component.translatable("mmmo.casino.table.clear"), false, z == hover);
        }
        for (int i = 0; i < SeatZones.SEATS; i++) {
            CardTableStatePayload.Seat seat = s == null ? null : s.seats().get(i);
            boolean taken = seat != null && !seat.name().isEmpty(), mine = taken && seat.name().equals(me);
            double su = SeatZones.SEAT_U[i];
            // 賭ける所
            double[] bet = SeatZones.rect(spot.kind(), i * 8 + SeatZones.BET);
            zone(new double[] {bet[0] - 0.012, bet[1] - 0.012, bet[2] + 0.012, bet[3] + 0.012}, 0.002F, GOLD, 0);
            zone(bet, 0.004F, FELT, 0);
            if (taken) chip((bet[0] + bet[2]) / 2, (bet[1] + bet[3]) / 2, seat.name(), seat.bet(), 0.006F);
            else text(Component.translatable("mmmo.casino.table.bet_here"), (bet[0] + bet[2]) / 2, (bet[1] + bet[3]) / 2, 0.012F, 0xFFE0D8B0);
            if (hover == i * 8 + SeatZones.BET) zoneGlow(bet);
            // 操作の枠
            boolean turn = bj ? phase == SeatTable.PLAYING && s.turn() == i : phase == SeatTable.PLAYING && taken && seat.state() == SeatTable.ACTING;
            int[] parts = bj ? new int[] {SeatZones.HIT, SeatZones.STAND, SeatZones.DOUBLE} : new int[] {SeatZones.CONFIRM};
            for (int part : parts) {
                double[] q = SeatZones.rect(spot.kind(), i * 8 + part);
                boolean on = turn && mine && (part != SeatZones.DOUBLE || !bj || seat.cards().length == 2);
                button(q, Component.translatable("mmmo.casino." + (bj ? "blackjack" : "poker") + ".act." + part), on, on && hover == i * 8 + part);
            }
            if (!taken) continue;
            // 札
            int[] cards = seat.cards();
            for (int k = 0; k < cards.length; k++) {
                if (bj) {
                    card(cards[k], su - 0.25 + k * Math.min(SeatZones.BJ_CARD_STEP, 0.7 / Math.max(1, cards.length - 1)), SeatZones.BJ_CARD_V, 0.006F + 0.002F * k, false);
                } else {
                    boolean drop = (seat.mask() >> k & 1) != 0 && phase == SeatTable.PLAYING && seat.state() == SeatTable.ACTING;
                    double[] q = SeatZones.rect(spot.kind(), i * 8 + SeatZones.CARD + k);
                    card(cards[k], (q[0] + q[2]) / 2, (q[1] + q[3]) / 2 - (drop ? 0.09 : 0), 0.006F, drop);
                    if (turn && mine && hover == i * 8 + SeatZones.CARD + k) zoneGlow(q);
                }
            }
            // 席の上の字: 名前と、数(ブラックジャック)・役(ポーカーの結果)・勝ち負け
            Component info = Component.literal(seat.name());
            if (bj && cards.length > 0) {
                List<Integer> list = new ArrayList<>();
                for (int c : cards) list.add(c);
                info = Component.translatable("mmmo.casino.blackjack.total", seat.name(), seat.state() == SeatTable.BUST ? Component.translatable("mmmo.casino.blackjack.bust")
                        : seat.state() == SeatTable.NATURAL ? Component.translatable("mmmo.casino.blackjack.natural") : Component.literal(String.valueOf(Blackjack.total(list))));
            } else if (!bj && phase == SeatTable.RESULT && cards.length == 5) {
                info = Component.translatable("mmmo.casino.blackjack.total", seat.name(), Component.translatable("mmmo.casino.poker.hand." + PokerHands.category(PokerHands.score(cards))));
            }
            double cardV = bj ? SeatZones.BJ_CARD_V : SeatZones.PK_CARD_V;
            text(info, su, (bet[3] + cardV - SeatZones.CARD_H / 2) / 2, 0.01F, turn ? 0xFFFFE890 : 0xFFFFFFFF);
            if (phase == SeatTable.RESULT && seat.outcome() != SeatTable.NONE) {
                boolean win = seat.outcome() == SeatTable.WIN;
                floating(win ? Component.translatable("mmmo.casino.slot.win", seat.win()) : Component.translatable(seat.outcome() == SeatTable.PUSH ? "mmmo.casino.table.push" : "mmmo.casino.table.lose"),
                        su, cardV, 0.2F, win ? 1.4F : 1.1F, win ? 0xFFFFD24A : 0xFFD0D0D8, 0);
            }
        }
        // 配り手の札と字
        if (s != null && s.dealer().length > 0) {
            int[] d = s.dealer();
            boolean open = true;
            for (int k = 0; k < d.length; k++) {
                card(d[k], SeatZones.DEALER_U + (k - (d.length - 1) / 2.0) * 0.26, SeatZones.DEALER_V, 0.006F, false);
                open &= d[k] >= 0;
            }
            if (open) {
                Component info;
                if (bj) {
                    List<Integer> list = new ArrayList<>();
                    for (int c : d) list.add(c);
                    int total = Blackjack.total(list);
                    info = total > 21 ? Component.translatable("mmmo.casino.blackjack.bust") : Component.literal(String.valueOf(total));
                } else {
                    info = Component.translatable("mmmo.casino.poker.hand." + PokerHands.category(PokerHands.score(d)));
                }
                text(Component.translatable("mmmo.casino.blackjack.total", Component.translatable("mmmo.casino.table.dealer"), info), SeatZones.COLS - 0.9, SeatZones.DEALER_V, 0.011F, 0xFFFFFFFF);
            }
        }
        // 机の上の字(受付・番)
        Component line = null;
        if (phase == SeatTable.BETTING) line = Component.translatable("mmmo.casino.table.betting", (left + 19) / 20);
        else if (phase == SeatTable.PLAYING && bj && s.turn() >= 0) line = Component.translatable("mmmo.casino.blackjack.turn", s.seats().get(s.turn()).name(), (left + 19) / 20);
        else if (phase == SeatTable.PLAYING && !bj) line = Component.translatable("mmmo.casino.poker.choose", (left + 19) / 20);
        if (line != null) text(line, 0.95, SeatZones.DEALER_V, 0.011F, 0xFFFFE890);
        // 実況の字(配り手の札の上)
        Call c = CALLS.get(spot.index());
        if (c != null && ticks - c.at() < CALL_TICKS) {
            float age = ticks - c.at(), pop = age < 4 ? 1.6F - 0.15F * age : 1F;
            floating(c.text(), SeatZones.DEALER_U, SeatZones.DEALER_V, 0.45F + age * 0.004F, c.size() * pop, c.color(), 0);
        }
    }

    // -- 宝箱とミミック

    /** 宝箱の形(高さ。机の上から): 胴・蓋。色: 木・帯・金具・中・金貨・歯・舌・目。 */
    private static final float CHEST_BODY = 0.24F, CHEST_LID = 0.12F;
    private static final int WOOD = 0xFF8A5A2B, BAND = 0xFF3E2A16, LATCH = 0xFFE0B040, INSIDE = 0xFF24160A, COIN = 0xFFF2C94C, TOOTH = 0xFFF2EEDC, TONGUE = 0xFFC03458,
            EYE = 0xFFFFE040, PUPIL = 0xFF101010, MIMIC_WOOD = 0xFF6E3E24;

    private static void mimicTable(Minecraft mc, TableSpot spot, int hover, float partial) {
        MimicStatePayload s = MIMIC.get(spot.index());
        int phase = s == null ? MimicTable.IDLE : s.phase(), mimics = s == null ? MimicChests.MIMICS[1] : s.mimics(), opened = s == null ? 0 : s.opened();
        String me = mc.player == null ? "" : mc.player.getGameProfile().getName();
        boolean mine = s != null && s.owner().equals(me), free = phase == MimicTable.IDLE || phase == MimicTable.RESULT;
        float now = ticks + partial;
        // 押す枠
        int k = Integer.bitCount(opened);
        button(MimicChests.rect(MimicChests.CHIP), Component.translatable("mmmo.casino.table.chip", chip), false, hover == MimicChests.CHIP);
        button(MimicChests.rect(MimicChests.MIMIC_BTN), Component.translatable("mmmo.casino.mimic.count", mimics), free, free && hover == MimicChests.MIMIC_BTN);
        boolean cash = mine && phase == MimicTable.PICK && opened != 0;
        button(MimicChests.rect(MimicChests.CASH), cash ? Component.translatable("mmmo.casino.mimic.cash_for", MimicChests.payout(s.bet(), k, mimics)) : Component.translatable("mmmo.casino.mimic.cash"),
                cash, cash && hover == MimicChests.CASH);
        // 宝箱
        for (int i = 0; i < MimicChests.COUNT; i++) {
            double[] q = MimicChests.rect(i);
            double u = (q[0] + q[2]) / 2, v = (q[1] + q[3]) / 2;
            boolean safe = (opened >> i & 1) != 0, bitten = s != null && s.bitten() == i, shown = s != null && phase == MimicTable.RESULT && (s.mask() >> i & 1) != 0;
            Long at = REVEAL.get(spot.index() * 16 + i);
            float age = at == null ? 99 : now - at;
            float lid = 0, roll = 0, hop = 0;
            boolean glow = false;
            int kind = 0;   // 0 = 宝箱(中は見せない)、1 = 開いた宝箱、2 = ミミック
            if (safe) {
                kind = 1;
                float f = Mth.clamp(age / 6F, 0F, 1F);
                lid = 108F * (1F + 0.12F * Mth.sin(f * Mth.PI)) * f;   // 少し行き過ぎて戻る
                hop = age < 6 ? 0.05F * Mth.sin(age / 6F * Mth.PI) : 0;
            } else if (bitten) {
                kind = 2;
                lid = age < 36 ? 30F + 40F * Math.abs(Mth.sin(age * 0.55F)) : 55F;   // 噛みつく
                hop = age < 36 ? 0.06F * Math.abs(Mth.sin(age * 0.55F)) : 0;
                roll = age < 36 ? 6F * Mth.sin(age * 1.1F) : 0;
            } else if (shown) {
                kind = 2;
                lid = 24F + 4F * Mth.sin(now * 0.2F + i);
            } else if (s != null && phase == MimicTable.OPENING && s.picking() == i) {
                // 溜め: 揺れの強さ(0〜2)ほど大きく速く揺れる。金の光は蓋の隙間から光る
                float t = now - SUSPENSE.getOrDefault(spot.index(), ticks), ramp = Mth.clamp(t / 10F, 0.2F, 1F);
                int sign = s.sign();
                if (sign == MimicChests.GLOW_SIGN) {
                    glow = true;
                    lid = 5F + 3F * Mth.sin(t * 0.7F);
                    roll = 1.5F * Mth.sin(t * 1.3F);
                } else {
                    float amp = sign == 2 ? 9F : sign == 1 ? 4F : 1.4F, freq = sign == 2 ? 2.2F : sign == 1 ? 1.4F : 0.9F;
                    roll = amp * ramp * Mth.sin(t * freq);
                    hop = sign == 2 ? 0.04F * ramp * Math.abs(Mth.sin(t * freq * 0.5F)) : sign == 1 && ((int) t / 8) % 2 == 1 ? 0.015F * Math.abs(Mth.sin(t * 2F)) : 0;
                    if (sign == 2 && Mth.sin(t * 0.9F) > 0.6F) lid = 6F;
                }
                int left = remaining(spot.index(), s.timer());
                if (left < 5) lid = Math.max(lid, (5 - left) * 3F);   // 開く前の一瞬の溜め
            }
            chest(u, v, lid, roll, hop, kind, glow, now + i * 7);
            boolean pick = free || mine && phase == MimicTable.PICK && !safe;
            if (pick && hover == i) zoneGlow(q);
        }
        // 机の上の字: 遊び方・倍率・結果
        double cu = MimicChests.COLS / 2.0, cv = MimicChests.ROWS - 0.15;
        Component head;
        int color = 0xFFFFFFFF;
        if (s == null || phase == MimicTable.IDLE) head = Component.translatable("mmmo.casino.mimic.idle", mimics);
        else if (phase == MimicTable.RESULT) {
            head = s.win() > 0 ? Component.translatable("mmmo.casino.mimic.result_win", s.owner(), s.win()) : Component.translatable("mmmo.casino.mimic.result_lost", s.owner());
            color = s.win() > 0 ? 0xFFFFE070 : 0xFFFF7060;
        } else {
            head = Component.translatable("mmmo.casino.mimic.playing", s.owner(), times(MimicChests.multiplier(k, mimics)), times(MimicChests.multiplier(k + 1, mimics)));
            color = 0xFFFFE8B0;
        }
        floating(head, cu, cv, 1.05F, 2.0F, color, 0);
        if (s != null && phase != MimicTable.IDLE) floating(Component.translatable("mmmo.casino.mimic.bet", s.bet(), mimics), cu, cv, 1.05F, 1.3F, 0xFFC8C0B0, 16);
        Call c = CALLS.get(spot.index());
        if (c != null && ticks - c.at() < CALL_TICKS) {
            float age = ticks - c.at() + partial, pop = age < 4 ? 1.6F - 0.15F * age : 1F;
            floating(c.text(), cu, 1.8, 0.75F + age * 0.004F, c.size() * pop, c.color(), 0);
        }
    }

    /**
     * 宝箱 1 つ(真ん中 u, v)。lid = 蓋の開き(度)、roll = 左右の揺れ(度)、hop = 跳ねる高さ。kind: 0 = 閉じた宝箱、1 = 開いた宝箱(金貨)、2 = ミミック(歯・舌・目)。
     * glow = 蓋の隙間から金の光(宝箱の確定)。
     */
    private static void chest(double u, double v, float lid, float roll, float hop, int kind, boolean glow, float t) {
        float w = (float) MimicChests.CHEST_W / 2, d = (float) MimicChests.CHEST_D / 2, bh = CHEST_BODY, lh = CHEST_LID;
        int wood = kind == 2 ? MIMIC_WOOD : WOOD;
        pose.pushPose();
        pose.translate(u - 0.5, TOP + hop, -(v - 0.5));
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
        // 胴・帯・金具
        box(-w, 0, -d, w, bh, d, wood);
        for (float x : new float[] {-w * 0.62F, w * 0.62F}) box(x - 0.025F, -0.001F, -d - 0.006F, x + 0.025F, bh, d + 0.006F, BAND);
        box(-w - 0.006F, 0, -d - 0.006F, w + 0.006F, 0.03F, d + 0.006F, BAND);
        if (lid > 1) box(-w + 0.03F, bh - 0.012F, -d + 0.03F, w - 0.03F, bh - 0.004F, d - 0.03F, INSIDE);
        if (kind == 1) {
            // 金貨の山と宝石
            box(-w + 0.04F, bh - 0.01F, -d + 0.04F, w - 0.04F, bh + 0.03F, d - 0.04F, COIN);
            box(-w * 0.5F, bh + 0.03F, -d * 0.4F, w * 0.4F, bh + 0.06F, d * 0.3F, COIN);
            box(-0.05F, bh + 0.05F, -0.03F, 0.0F, bh + 0.09F, 0.02F, 0xFFD02040);
            box(0.07F, bh + 0.04F, -0.06F, 0.11F, bh + 0.08F, -0.02F, 0xFF3070E0);
        }
        if (kind == 2) {
            // 胴の口の歯(上向き)と、垂れた舌
            for (int i = 0; i < 6; i++) {
                float x = -w + 0.06F + i * (2 * w - 0.12F) / 5F;
                box(x - 0.018F, bh - 0.01F, d - 0.04F, x + 0.018F, bh + 0.045F, d - 0.01F, TOOTH);
            }
            float sway = 0.01F * Mth.sin(t * 0.3F);
            box(-0.07F + sway, bh - 0.02F, -d * 0.3F, 0.07F + sway, bh + 0.005F, d + 0.02F, TONGUE);
            box(-0.06F + sway, bh - 0.12F, d + 0.005F, 0.06F + sway, bh + 0.005F, d + 0.035F, TONGUE);
        }
        if (glow) {
            int was = light;
            light = LightTexture.FULL_BRIGHT;
            box(-w + 0.02F, bh - 0.004F, -d + 0.02F, w - 0.02F, bh + 0.012F, d - 0.02F, 0xFFFFF0A0);
            light = was;
        }
        // 蓋(後ろの縁が蝶番)
        pose.pushPose();
        pose.translate(0, bh, -d);
        pose.mulPose(Axis.XP.rotationDegrees(-lid));
        box(-w, 0, 0, w, lh * 0.6F, 2 * d, wood);
        box(-w + 0.02F, lh * 0.6F, 0.02F, w - 0.02F, lh, 2 * d - 0.02F, wood);
        for (float x : new float[] {-w * 0.62F, w * 0.62F}) box(x - 0.025F, -0.001F, -0.006F, x + 0.025F, lh + 0.004F, 2 * d + 0.006F, BAND);
        if (kind != 2) box(-0.04F, -0.07F, 2 * d, 0.04F, 0.03F, 2 * d + 0.016F, LATCH);
        else {
            // 蓋の口の歯(下向き)と、蓋の裏の目
            for (int i = 0; i < 5; i++) {
                float x = -w + 0.09F + i * (2 * w - 0.18F) / 4F;
                box(x - 0.018F, -0.05F, 2 * d - 0.035F, x + 0.018F, 0.002F, 2 * d - 0.005F, TOOTH);
            }
            int was = light;
            light = LightTexture.FULL_BRIGHT;
            for (float x : new float[] {-w * 0.4F, w * 0.4F}) {
                box(x - 0.05F, -0.012F, d * 0.6F, x + 0.05F, -0.002F, d * 1.1F, EYE);
                box(x - 0.015F, -0.016F, d * 0.75F, x + 0.015F, -0.011F, d * 0.95F, PUPIL);
            }
            light = was;
        }
        pose.popPose();
        pose.popPose();
    }

    // -- 回転盤の立体

    /** 回転盤の断面(中心からの距離 = 半径の割合、机の上からの高さ。外から内へ)。絵(wheel.png)は上から見た円の絵で、同じ半径の所の色を貼る。 */
    private static final float[][] WHEEL_PROFILE = {{1.0F, 0F}, {1.0F, 0.15F}, {0.9F, 0.15F}, {0.8F, 0.055F}, {0.42F, 0.04F}, {0.14F, 0.13F}, {0.1F, 0.22F}, {0F, 0.24F}};
    /** 中の盤(回る部分)が始まる断面の番号(枡の輪から内)。 */
    private static final int ROTOR_FROM = 3, WHEEL_SIDES = 74;
    private static final float BALL = 0.032F;

    /** 半径の割合 frac の所の盤の高さ。 */
    private static float heightAt(float frac) {
        for (int i = 0; i + 1 < WHEEL_PROFILE.length; i++) {
            float[] a = WHEEL_PROFILE[i], b = WHEEL_PROFILE[i + 1];
            if (frac <= a[0] && frac >= b[0] && a[0] > b[0]) return Mth.lerp((a[0] - frac) / (a[0] - b[0]), a[1], b[1]);
        }
        return 0;
    }

    /** 断面の from 番から to 番までを回して作る面(回転体)。向きごとの陰は面の向き(法線)で付く。 */
    private static void lathe(float radius, int from, int to) {
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(WHEEL));
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        for (int k = from; k < to; k++) {
            float[] a = WHEEL_PROFILE[k], b = WHEEL_PROFILE[k + 1];
            // 面の向き(半径の向きの成分 nr と上の成分 ny)。上か外を向く側
            float nr = -(b[1] - a[1]), ny = (b[0] - a[0]) * radius;
            if (ny < 0 || ny == 0 && nr < 0) {
                nr = -nr;
                ny = -ny;
            }
            float len = Mth.sqrt(nr * nr + ny * ny);
            nr /= len;
            ny /= len;
            // 絵の中の半径(外の壁は縁の色)
            float ta = Math.min(a[0], 0.985F), tb = Math.min(b[0], 0.985F);
            for (int s = 0; s < WHEEL_SIDES; s++) {
                double a0 = Math.PI * 2 * (s - 0.5) / WHEEL_SIDES, a1 = Math.PI * 2 * (s + 0.5) / WHEEL_SIDES;
                float s0 = (float) Math.sin(a0), c0 = (float) Math.cos(a0), s1 = (float) Math.sin(a1), c1 = (float) Math.cos(a1);
                corner(vc, p, m, radius, a, ta, s0, c0, nr, ny);
                corner(vc, p, m, radius, b, tb, s0, c0, nr, ny);
                corner(vc, p, m, radius, b, tb, s1, c1, nr, ny);
                corner(vc, p, m, radius, a, ta, s1, c1, nr, ny);
            }
        }
    }

    private static void corner(VertexConsumer vc, PoseStack.Pose p, Matrix4f m, float radius, float[] at, float tex, float sin, float cos, float nr, float ny) {
        vc.addVertex(m, at[0] * radius * sin, at[1], -at[0] * radius * cos).setColor(255, 255, 255, 255).setUv(0.5F + 0.5F * tex * sin, 0.5F - 0.5F * tex * cos)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nr * sin, ny, -nr * cos);
    }

    /** 立った薄い板((x0, z0) から (x1, z1)、高さ y0〜y1)。 */
    private static void wall(float x0, float z0, float x1, float z1, float y0, float y1, int argb) {
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
        float[][] v = {{x0, y1, z0}, {x0, y0, z0}, {x1, y0, z1}, {x1, y1, z1}};
        for (float[] q : v) vc.addVertex(m, q[0], q[1], q[2]).setColor(r, g, b, 255).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
    }

    /** 色の箱(玉・取っ手)。 */
    private static void box(float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
        float[][][] faces = {
                {{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {0, 1, 0}},
                {{x0, y0, z1}, {x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {0, -1, 0}},
                {{x0, y1, z1}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {0, 0, 1}},
                {{x1, y1, z0}, {x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {0, 0, -1}},
                {{x1, y1, z1}, {x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}, {1, 0, 0}},
                {{x0, y1, z0}, {x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {-1, 0, 0}}};
        for (float[][] f : faces)
            for (int i = 0; i < 4; i++)
                vc.addVertex(m, f[i][0], f[i][1], f[i][2]).setColor(r, g, b, 255).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, f[4][0], f[4][1], f[4][2]);
    }

    // -- 部品

    /** 机の上の色の四角(inset だけ内へ)。 */
    private static void zone(double[] q, float lift, int color, double inset) {
        flat(WHITE, (float) (q[0] + inset - 0.5), (float) -(q[3] - inset - 0.5), (float) (q[2] - inset - 0.5), (float) -(q[1] + inset - 0.5), lift, color, false, false);
    }

    /** 視点の先の枠を明るく。 */
    private static void zoneGlow(double[] q) {
        flat(WHITE, (float) (q[0] - 0.5), (float) -(q[3] - 0.5), (float) (q[2] - 0.5), (float) -(q[1] - 0.5), 0.0052F, 0x60FFFFFF, true, false);
    }

    private static void button(double[] q, Component label, boolean on, boolean hover) {
        zone(new double[] {q[0] - 0.012, q[1] - 0.012, q[2] + 0.012, q[3] + 0.012}, 0.002F, GOLD, 0);
        zone(q, 0.004F, on ? BUTTON_ON : BUTTON, 0);
        text(label, (q[0] + q[2]) / 2, (q[1] + q[3]) / 2, 0.012F, on ? 0xFF201808 : 0xFFE8DCC0);
        if (hover) zoneGlow(q);
    }

    /** チップ(名前から決めた色)と枚数。 */
    private static void chip(double u, double v, String name, int amount, float lift) {
        int color = 0xFF000000 | Mth.hsvToRgb((name.hashCode() & 0xFF) / 255F, 0.4F, 1F);
        float x = (float) (u - 0.5), z = (float) -(v - 0.5);
        flat(CHIP, x - 0.125F, z - 0.125F, x + 0.125F, z + 0.125F, lift, 0xFF101010, false, false);
        flat(CHIP, x - 0.105F, z - 0.105F, x + 0.105F, z + 0.105F, lift + 0.001F, color, false, false);
        pose.pushPose();
        pose.translate(0, lift + 0.001F, 0);
        text(Component.literal(String.valueOf(amount)), u, v, 0.012F, 0xFF101010);
        pose.popPose();
    }

    /** 札(card < 0 = 伏せた札。dim = 捨てる印)。 */
    private static void card(int card, double u, double v, float lift, boolean dim) {
        float x = (float) (u - 0.5), z = (float) -(v - 0.5), w = (float) SeatZones.CARD_W / 2, h = (float) SeatZones.CARD_H / 2;
        flat(card < 0 ? BACK : FACE, x - w, z - h, x + w, z + h, lift, dim ? 0xFF909090 : 0xFFFFFFFF, false, false);
        if (card < 0) return;
        pose.pushPose();
        pose.translate(0, lift, 0);
        text(Component.literal(Deck52.label(card)), u, v, 0.011F, Deck52.red(card) ? 0xFFC02020 : 0xFF202020);
        pose.popPose();
    }

    /** 机の上に寝かせた字(客の側から読む向き。真ん中が u, v)。 */
    private static void text(Component label, double u, double v, float scale, int color) {
        pose.pushPose();
        pose.translate(u - 0.5, TOP + 0.007, -(v - 0.5));
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.scale(scale, scale, scale);
        font.drawInBatch(label, -font.width(label) / 2F, -4, color, false, pose.last().pose(), buf, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.popPose();
    }

    /** 机の上に浮かぶ字(カメラの方を向く。down = 下へずらす画素)。 */
    private static void floating(Component label, double u, double v, float height, float size, int color, int down) {
        pose.pushPose();
        pose.translate(u - 0.5, TOP + height, -(v - 0.5));
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        pose.scale(FLOAT * size, -FLOAT * size, FLOAT * size);
        font.drawInBatch8xOutline(label.getVisualOrderText(), -font.width(label) / 2F, down / size, color, 0xFF202028, pose.last().pose(), buf, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    /** 机の上の平らな絵(今の向きの中の x, z。絵の上が奥)。centered = 回転盤のように机の高さを自分で足してある時。 */
    private static void flat(ResourceLocation tex, float x0, float z0, float x1, float z1, float lift, int argb, boolean translucent, boolean centered) {
        VertexConsumer vc = buf.getBuffer(translucent ? RenderType.entityTranslucent(tex) : RenderType.entityCutoutNoCull(tex));
        PoseStack.Pose p = pose.last();
        Matrix4f m = p.pose();
        float y = (centered ? 0 : TOP) + lift;
        int a = argb >>> 24, r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
        vc.addVertex(m, x0, y, z0).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
        vc.addVertex(m, x0, y, z1).setColor(r, g, b, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
        vc.addVertex(m, x1, y, z1).setColor(r, g, b, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
        vc.addVertex(m, x1, y, z0).setColor(r, g, b, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
    }
}
