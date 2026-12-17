package com.mmmo.casino;

import com.mmmo.Mmmo;
import com.mmmo.core.Scheduler;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModEffects;
import com.mmmo.economy.Money;
import com.mmmo.economy.ShopDef;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * カジノ(依頼者の決定 2026-11-21。ミルフェンの城。docs/notes/p4-casino.md)。
 * <ul>
 *   <li>コイン: 両替所でヴェルで買う(CasinoDef.coinPrice)。ヴェルには戻せない。数だけで持つ(CasinoData)</li>
 *   <li>景品: 景品交換所でコインと交換(CasinoDef.prizes)</li>
 *   <li>スロット: 画面は開かず、その場で遊ぶ(依頼者の指示 2026-11-21)。台(SlotMachineBlock)を押すと賭けを切り替え、横のレバー(SlotLeverBlock)を押すと回る。
 *       1 台に 1 人。出目はここで決め(Slots)、周りの人へ知らせる(SlotStatePayload。台の画面のリールと、台の上の文字は client/fx/SlotReels)</li>
 *   <li>限定の薬: 知恵の秘薬(倒した敵の経験値)・幸運の秘薬(装備の落とし物の確率)。BoostTonicItem</li>
 * </ul>
 * 両替と景品の画面は client/ui/CasinoScreen。押すと合図(CasinoActionPayload)だけが届き、判定はここ。開いた所から REACH より離れると閉じる。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Casino {

    public static final RpgJsonLoader<CasinoDef> LOADER = new RpgJsonLoader<>("casino", CasinoDef.CODEC, Map.of());
    /** カジノの定義の名前(今は 1 つだけ)。 */
    public static final String HOUSE = "milfen";

    public static final int BUY = 0, PRIZE = 1, CLOSE = 3;
    public static final int VIEW_EXCHANGE = 0, VIEW_PRIZE = 1;
    /** 両替所で 1 回に買える枚数。 */
    public static final int[] BUY_AMOUNTS = {10, 100, 1000};
    /** 持てるコインの上限。 */
    public static final long COIN_CAP = 9_999_999L;
    /** 開いていられる距離。 */
    public static final double REACH = 8;
    /** 限定の薬の長さ(tick。10 分)と倍率。私の判断の初期値。 */
    public static final int TONIC_TICKS = 20 * 60 * 10;
    public static final double WISDOM_SCALE = 1.5, FORTUNE_SCALE = 1.5;
    /** 祝祭の秘薬の経験値の倍率(依頼者の指示 2026-12-02: 廃止した経験値の催しと同じ 2 倍)。 */
    public static final double FEST_SCALE = 2.0;

    /** スロット台を使っていられる距離(台の中心から)と、触らずに居ると台が空く長さ(tick。1 分)。私の判断の初期値。 */
    public static final double SLOT_REACH = 6;
    public static final int SLOT_IDLE_TICKS = 20 * 60;
    /** スロットの様子を知らせる距離(台の周り)。 */
    public static final double SLOT_WATCH = 48;
    /** レバーが倒れている長さ(tick)。 */
    public static final int LEVER_TICKS = 8;

    private record Open(int view, Vec3 at) {}

    private static final Map<UUID, Open> OPENED = new HashMap<>();

    /** スロット台の今(使っている人・賭け・最後に触った時刻・回り終わる時刻)。 */
    private static final class Machine {
        ServerPlayer user;
        int bet = Slots.BETS[0];
        long touched, busyUntil;
        /** 最後に回した回の演出の脚本(SlotShow)。 */
        int show;
    }

    private static final Map<BlockPos, Machine> MACHINES = new HashMap<>();

    private Casino() {}

    public static CasinoDef def() {
        return LOADER.getOr(Mmmo.id(HOUSE), CasinoDef.FALLBACK);
    }

    // ---- コイン

    public static long coins(Player p) {
        return p.getData(ModAttachments.CASINO).coins();
    }

    public static void setCoins(ServerPlayer p, long coins) {
        p.setData(ModAttachments.CASINO, new CasinoData(CasinoData.VERSION, Math.max(0L, Math.min(COIN_CAP, coins))));
    }

    public static void addCoins(ServerPlayer p, long n) {
        if (n > 0) setCoins(p, coins(p) + n);
    }

    public static boolean spendCoins(ServerPlayer p, long n) {
        if (n < 0 || coins(p) < n) return false;
        if (n > 0) setCoins(p, coins(p) - n);
        return true;
    }

    // ---- 景品

    /** 景品の品(渡す物。画面の表示にも使う)。 */
    public static ItemStack goods(ResourceLocation id, int level, String skill, String target) {
        Item item = BuiltInRegistries.ITEM.get(id);
        if (item instanceof BoostTonicItem) return new ItemStack(item);
        // 見た目の書(target = 見た目。依頼者の決定 2026-11-26)
        if (item instanceof LookBookItem) return LookBookItem.of(target);
        // 珍しい毛色の騎獣の笛(target = 毛色。依頼者の決定 2026-11-21: 一覧から選べる)
        if (item instanceof com.mmmo.mount.MountWhistleItem && com.mmmo.mount.MountRules.SPECIAL_COATS.contains(target)) {
            ItemStack whistle = new ItemStack(item);
            whistle.set(com.mmmo.core.registry.ModDataComponents.MOUNT.get(), com.mmmo.mount.MountRecord.fresh(target));
            return whistle;
        }
        return ShopDef.goods(id, level, skill, target);
    }

    // ---- 画面を開く

    /** 両替所・景品交換所の画面(係との会話から。view = VIEW_EXCHANGE か VIEW_PRIZE)。 */
    public static void openCounter(ServerPlayer p, int view) {
        Open o = new Open(view == VIEW_PRIZE ? VIEW_PRIZE : VIEW_EXCHANGE, p.position());
        OPENED.put(p.getUUID(), o);
        send(p, o);
    }

    public static boolean inSession(ServerPlayer p) {
        return OPENED.containsKey(p.getUUID());
    }

    // ---- 合図(両替と景品の画面)

    public static void act(ServerPlayer p, int kind, int value) {
        Open o = OPENED.get(p.getUUID());
        if (o == null) return;
        if (kind == CLOSE || p.position().distanceToSqr(o.at()) > REACH * REACH) {
            OPENED.remove(p.getUUID());
            return;
        }
        switch (kind) {
            case BUY -> {
                buy(p, value);
                send(p, o);
            }
            case PRIZE -> {
                prize(p, value);
                send(p, o);
            }
            default -> { }
        }
    }

    // ---- スロット台(その場で遊ぶ)

    /** 台を使えるか確かめ、使えれば自分の台にする(空いている・前の人が離れた・前の人が 1 分触っていない)。使えなければ null。 */
    private static Machine claim(ServerPlayer p, BlockPos pos) {
        long now = p.serverLevel().getGameTime();
        Machine m = MACHINES.computeIfAbsent(pos.immutable(), k -> new Machine());
        if (m.user != null && m.user != p && holds(m, pos, now)) {
            p.displayClientMessage(Component.translatable("mmmo.casino.slot.busy"), true);
            return null;
        }
        if (m.user != p) {
            m.user = p;
            m.bet = Slots.BETS[0];
        }
        m.touched = now;
        return m;
    }

    private static boolean holds(Machine m, BlockPos pos, long now) {
        ServerPlayer o = m.user;
        if (now < m.busyUntil) return true;
        return !o.hasDisconnected() && !o.isRemoved() && o.isAlive() && o.distanceToSqr(Vec3.atCenterOf(pos)) <= SLOT_REACH * SLOT_REACH && now - m.touched < SLOT_IDLE_TICKS;
    }

    /** 台を使っている人(居なければ null)。 */
    public static ServerPlayer slotUser(ServerPlayer asker, BlockPos pos) {
        Machine m = MACHINES.get(pos);
        return m == null || m.user == null || !holds(m, pos, asker.serverLevel().getGameTime()) ? null : m.user;
    }

    /** 台の賭け(誰も使っていなければ最初の値)。 */
    /** 台の最後の回の演出の脚本(回していなければ 0。GameTest 用)。 */
    public static int slotShow(BlockPos pos) {
        Machine m = MACHINES.get(pos);
        return m == null ? 0 : m.show;
    }

    public static int slotBet(BlockPos pos) {
        Machine m = MACHINES.get(pos);
        return m == null ? Slots.BETS[0] : m.bet;
    }

    /** 台の本体を押した: 自分の台にする。もう自分の台なら賭けを次の値へ(回っている間は変えない)。使えたら true。 */
    public static boolean useMachine(ServerPlayer p, BlockPos pos) {
        Machine before = MACHINES.get(pos);
        boolean mine = before != null && before.user == p;
        Machine m = claim(p, pos);
        if (m == null) return false;
        long now = p.serverLevel().getGameTime();
        if (now < m.busyUntil) return true;
        if (mine) m.bet = Slots.nextBet(m.bet);
        watchers(p, pos, m, -1, -1, -1, 0, 0);
        p.displayClientMessage(Component.translatable("mmmo.casino.slot.status", m.bet, coins(p)), true);
        p.serverLevel().playSound(null, pos, net.minecraft.sounds.SoundEvents.STONE_BUTTON_CLICK_ON, net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 1.4F);
        return true;
    }

    /** レバーを押した: 台の賭けで回す。回せたら出目(絵柄の番号 3 つ)、回せなければ null。払い戻しはすぐ足し、知らせはリールが止まってから。 */
    public static int[] useLever(ServerPlayer p, BlockPos machine) {
        Machine m = claim(p, machine);
        if (m == null) return null;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        if (now < m.busyUntil) return null;
        int bet = m.bet;
        int[] r = spin(p, bet);
        if (r == null) return null;
        // 演出の脚本(予告・発展・群・カットイン・フリーズ。2026-11-27)。長さは client/fx/SlotReels と同じ式
        Integer forced = FORCED_SHOW.remove(p.getUUID());
        int show = forced != null ? forced : SlotShow.plan(r[0], r[1], r[2], level.random);
        int ticks = SlotShow.ticks(show);
        m.busyUntil = now + ticks;
        m.show = show;
        int pay = Slots.pay(r[0], r[1], r[2]);
        long win = (long) bet * pay;
        watchers(p, machine, m, r[0], r[1], r[2], win, show);
        Scheduler.later(level, ticks, () -> {
            if (p.hasDisconnected() || p.isRemoved()) return;
            p.displayClientMessage(Component.translatable("mmmo.casino.coins", coins(p)), true);   // 当たり・はずれは台の前の文字(client/fx/SlotReels)
            if (pay >= Slots.ANNOUNCE) p.server.getPlayerList().broadcastSystemMessage(Component.translatable("mmmo.casino.slot.jackpot", p.getDisplayName(), win), false);
        });
        return r;
    }

    /** 台の周りの人へ今の様子を送る(r0 < 0 = 回していない。持っているコインは本人にだけ)。 */
    private static void watchers(ServerPlayer user, BlockPos pos, Machine m, int r0, int r1, int r2, long win, int show) {
        Vec3 c = Vec3.atCenterOf(pos);
        String name = user.getGameProfile().getName();
        for (ServerPlayer q : user.serverLevel().players()) {
            if (q.connection == null || q.distanceToSqr(c) > SLOT_WATCH * SLOT_WATCH) continue;
            PacketDistributor.sendToPlayer(q, new SlotStatePayload(pos, name, m.bet, r0, r1, r2, win, q == user ? coins(user) : -1L, show));
        }
    }

    /** コインを買う(枚数は BUY_AMOUNTS のどれか)。買えたら true。 */
    public static boolean buy(ServerPlayer p, int amount) {
        boolean allowed = false;
        for (int a : BUY_AMOUNTS) allowed |= a == amount;
        if (!allowed || coins(p) + amount > COIN_CAP) return false;
        if (!Money.spend(p, (long) amount * def().coinPrice())) {
            p.displayClientMessage(Component.translatable("mmmo.casino.no_vel"), true);
            return false;
        }
        addCoins(p, amount);
        return true;
    }

    /** 景品と交換する。 */
    public static boolean prize(ServerPlayer p, int index) {
        List<CasinoDef.Prize> prizes = def().prizes();
        if (index < 0 || index >= prizes.size()) return false;
        CasinoDef.Prize z = prizes.get(index);
        if (coins(p) < z.coins()) {
            p.displayClientMessage(Component.translatable("mmmo.casino.no_coins"), true);
            return false;
        }
        if (p.getInventory().getFreeSlot() < 0) {
            p.displayClientMessage(Component.translatable("mmmo.shop.full"), true);
            return false;
        }
        ShopDef.Entry g = z.goods();
        ItemStack stack = goods(g.item(), g.level(), g.skill(), g.target());
        if (stack.isEmpty()) return false;
        spendCoins(p, z.coins());
        p.getInventory().add(stack);
        return true;
    }

    /** 確認用(/mmmo casino force): 次の 1 回の出目を決めておく(演出を見るため。2026-11-26)。 */
    public static final Map<java.util.UUID, int[]> FORCED = new HashMap<>();
    /** 確認用(/mmmo casino force a b c show): 次の 1 回の演出の脚本(SlotShow の詰めた値。2026-11-27)。 */
    public static final Map<java.util.UUID, Integer> FORCED_SHOW = new HashMap<>();

    /** スロットを 1 回回す(賭けを払い、出目を決め、払い戻しを足す)。回せなければ null。 */
    public static int[] spin(ServerPlayer p, int bet) {
        if (bet < Slots.BET_MIN || bet > Slots.BET_MAX) return null;
        if (!spendCoins(p, bet)) {
            p.displayClientMessage(Component.translatable("mmmo.casino.no_coins"), true);
            return null;
        }
        int[] r = FORCED.containsKey(p.getUUID()) ? FORCED.remove(p.getUUID()) : Slots.spin(p.getRandom());
        int pay = Slots.pay(r[0], r[1], r[2]);
        long win = (long) bet * pay;
        addCoins(p, win);
        return r;
    }

    private static void send(ServerPlayer p, Open o) {
        if (p.connection == null) return;
        CasinoDef def = def();
        List<CasinoStatePayload.Prize> prizes = new ArrayList<>();
        for (CasinoDef.Prize z : def.prizes()) {
            ShopDef.Entry g = z.goods();
            prizes.add(new CasinoStatePayload.Prize(g.item().toString(), g.level(), g.skill(), g.target(), z.coins()));
        }
        PacketDistributor.sendToPlayer(p, new CasinoStatePayload(o.view(), coins(p), def.coinPrice(), prizes));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        OPENED.remove(p.getUUID());
        MACHINES.values().removeIf(m -> m.user == p);
    }

    // ---- 限定の薬

    /** 倒した敵の経験値に掛ける倍率(知恵の秘薬・祝祭の秘薬(ワールドの全員)。両方なら足し算: 補正の決まり DamageSum と同じ)。 */
    public static double expScale(Player p) {
        return 1.0 + (p.hasEffect(ModEffects.CASINO_WISDOM) ? WISDOM_SCALE - 1 : 0) + (FestTonic.active(p) ? FEST_SCALE - 1 : 0);
    }

    /** 倒した敵が装備を落とす確率に掛ける倍率(幸運の秘薬)。 */
    public static double dropScale(Player p) {
        return p.hasEffect(ModEffects.CASINO_FORTUNE) ? FORTUNE_SCALE : 1.0;
    }
}
