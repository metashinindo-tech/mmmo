package com.mmmo.economy.trade;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModDataComponents;
import com.mmmo.economy.Money;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * プレイヤーどうしの取引(依頼者の指示 2026-11-15「トレード機能を追加、トレードを介さないとプレイヤー間の引き渡しができない、税で 1 割引く」)。
 * <ul>
 *   <li>始め方: 相手にしゃがんで右クリック、または /trade &lt;名前&gt;。相手も同じことをする(届いた申し込みの「承諾」を押す)と、両方に取引の画面が開く</li>
 *   <li>画面: 自分の出す物 9 枠とヴェル、相手の出す物とヴェルが見える。両方が「確定」すると交換。どちらかが中身を変えると確定は外れる</li>
 *   <li>税: 渡したヴェルの 1 割は消える(相手が受け取るのは 9 割)。物には掛からない</li>
 *   <li>取引の外では渡せない: 投げた物は投げた本人しか拾えない(ItemTossEvent)。本作の世界の箱は開けられない(world/WorldRules)</li>
 * </ul>
 * 取引の中身はサーバーだけが持つ(画面は合図だけ送る)。閉じた・離れた・抜けた時は出した物とヴェルが元の人へ戻る。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Trade {

    public static final double TAX = 0.10;
    public static final int SLOTS = 9;
    /** 申し込みの有効な時間(tick)。距離の制限は無い(2026-11-26)。 */
    public static final long REQUEST_TICKS = 20 * 60;

    /** 取引の片側。 */
    public static final class Side {
        public final ServerPlayer player;
        public final SimpleContainer offer = new SimpleContainer(SLOTS);
        public long money;
        public boolean ready;

        Side(ServerPlayer player) {
            this.player = player;
        }
    }

    /** 取引 1 つ。 */
    public static final class Session {
        public final Side a, b;
        boolean done;

        Session(ServerPlayer a, ServerPlayer b) {
            this.a = new Side(a);
            this.b = new Side(b);
            this.a.offer.addListener(c -> changed(this));
            this.b.offer.addListener(c -> changed(this));
        }

        public Side of(Player p) {
            return a.player.getUUID().equals(p.getUUID()) ? a : b;
        }

        public Side other(Player p) {
            return a.player.getUUID().equals(p.getUUID()) ? b : a;
        }

        public boolean done() {
            return done;
        }

        /** 前の確定が外れた訳(言語のキー。無ければ "")。中身が変わると消す。 */
        String problem = "";
    }

    private record Request(UUID to, long until) {}

    private static final Map<UUID, Request> REQUESTS = new HashMap<>();
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private Trade() {}

    @Nullable
    public static Session session(Player p) {
        Session s = SESSIONS.get(p.getUUID());
        return s == null || s.done ? null : s;
    }

    /** 受け取る額(税を引いた後)。 */
    public static long afterTax(long money) {
        return money - Math.round(money * TAX);
    }

    /** 取引に出せる物か(デザリアの武器は出せない)。 */
    public static boolean tradable(ItemStack s) {
        return !s.isEmpty() && !s.has(ModDataComponents.DESARIA_ARMS.get());
    }

    // ---- 申し込み

    /** from が to へ申し込む。to が先に from へ申し込んでいれば、そのまま始める。始めたら true。 */
    public static boolean request(ServerPlayer from, ServerPlayer to) {
        if (from == to || from.getUUID().equals(to.getUUID())) return false;
        if (session(from) != null || session(to) != null) {
            from.displayClientMessage(Component.translatable("mmmo.trade.busy"), true);
            return false;
        }
        // 距離の制限は無し(依頼者の指示 2026-11-26「トレードできる距離の制限無くして」)。同じ次元にいること
        if (from.level() != to.level()) {
            from.displayClientMessage(Component.translatable("mmmo.trade.far"), true);
            return false;
        }
        long now = from.serverLevel().getGameTime();
        Request back = REQUESTS.get(to.getUUID());
        if (back != null && back.to().equals(from.getUUID()) && back.until() >= now) {
            REQUESTS.remove(to.getUUID());
            begin(to, from);
            return true;
        }
        REQUESTS.put(from.getUUID(), new Request(to.getUUID(), now + REQUEST_TICKS));
        from.sendSystemMessage(Component.translatable("mmmo.trade.sent", to.getDisplayName()));
        String cmd = "/trade " + from.getGameProfile().getName();
        Component accept = Component.translatable("mmmo.trade.accept").withStyle(s -> s.withColor(ChatFormatting.GREEN).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd)).withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(cmd))));
        to.sendSystemMessage(Component.translatable("mmmo.trade.received", from.getDisplayName()).append(" ").append(accept));
        return false;
    }

    /** 取引を始める(両方に画面を開く)。 */
    public static Session begin(ServerPlayer a, ServerPlayer b) {
        Session s = new Session(a, b);
        SESSIONS.put(a.getUUID(), s);
        SESSIONS.put(b.getUUID(), s);
        open(a, s);
        open(b, s);
        sync(s);
        return s;
    }

    private static void open(ServerPlayer p, Session s) {
        if (p instanceof FakePlayer) return;
        ServerPlayer partner = s.other(p).player;
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new TradeMenu(id, inv, s, p), Component.translatable("mmmo.trade.title", partner.getDisplayName())),
                buf -> buf.writeUtf(partner.getGameProfile().getName()));
    }

    // ---- 中身

    /** 出す物が変わった: 両方の確定を外す。 */
    static void changed(Session s) {
        if (s.done) return;
        s.a.ready = false;
        s.b.ready = false;
        s.problem = "";
        sync(s);
    }

    /** 出すヴェルを決める(持っている分まで)。 */
    public static void setMoney(ServerPlayer p, long amount) {
        Session s = session(p);
        if (s == null) return;
        s.of(p).money = Math.max(0, Math.min(Money.get(p), amount));
        changed(s);
    }

    /** 確定を切り替える。両方が確定したら交換する。 */
    public static void toggleReady(ServerPlayer p) {
        Session s = session(p);
        if (s == null) return;
        Side me = s.of(p);
        me.ready = !me.ready;
        if (s.a.ready && s.b.ready) execute(s);
        else sync(s);
    }

    /** 受け取る枠が足りるか(同じ物の山へ重ねられる分は空きの枠を使わない。2026-11-26: 前は山の数だけ空きの枠が要った)。 */
    public static boolean room(Side to, Side from) {
        java.util.List<ItemStack> inv = new java.util.ArrayList<>();
        for (ItemStack it : to.player.getInventory().items) inv.add(it.copy());
        for (int k = 0; k < SLOTS; k++) {
            ItemStack give = from.offer.getItem(k).copy();
            for (int i = 0; i < inv.size() && !give.isEmpty(); i++) {
                ItemStack have = inv.get(i);
                if (have.isEmpty() || !ItemStack.isSameItemSameComponents(have, give)) continue;
                int move = Math.min(give.getCount(), have.getMaxStackSize() - have.getCount());
                if (move > 0) {
                    have.grow(move);
                    give.shrink(move);
                }
            }
            for (int i = 0; i < inv.size() && !give.isEmpty(); i++) {
                if (!inv.get(i).isEmpty()) continue;
                inv.set(i, give.copy());
                give.setCount(0);
            }
            if (!give.isEmpty()) return false;
        }
        return true;
    }

    /** 交換する。足りない時は確定を外して知らせる。 */
    static void execute(Session s) {
        String problem = null;
        if (Money.get(s.a.player) < s.a.money || Money.get(s.b.player) < s.b.money) problem = "mmmo.trade.poor";
        else if (!room(s.a, s.b) || !room(s.b, s.a)) problem = "mmmo.trade.full";
        if (problem != null) {
            s.a.ready = false;
            s.b.ready = false;
            s.problem = problem;   // 確定が外れた訳は取引の画面に出す(2026-11-26: 画面の下の知らせは見えず、ただ外れたように見えた)
            s.a.player.displayClientMessage(Component.translatable(problem), true);
            s.b.player.displayClientMessage(Component.translatable(problem), true);
            sync(s);
            return;
        }
        s.done = true;
        pay(s.a, s.b);
        pay(s.b, s.a);
        give(s.b.player, s.a.offer);
        give(s.a.player, s.b.offer);
        finish(s, "mmmo.trade.done");
    }

    private static void pay(Side from, Side to) {
        if (from.money <= 0) return;
        Money.spend(from.player, from.money);
        long got = afterTax(from.money);
        Money.add(to.player, got);
        to.player.sendSystemMessage(Component.translatable("mmmo.trade.got_money", got, from.money - got));
    }

    /** 枠の中身を p へ渡す(入らなければ足元へ。本人だけが拾える)。 */
    private static void give(ServerPlayer p, SimpleContainer c) {
        for (int k = 0; k < c.getContainerSize(); k++) {
            ItemStack it = c.removeItemNoUpdate(k);
            if (it.isEmpty()) continue;
            if (!p.getInventory().add(it) && !it.isEmpty()) {
                ItemEntity e = p.drop(it, false);
                if (e != null) e.setTarget(p.getUUID());
            }
        }
    }

    /** 取りやめる(出した物は元の人へ)。 */
    public static void cancel(Session s, String reason) {
        if (s.done) return;
        s.done = true;
        give(s.a.player, s.a.offer);
        give(s.b.player, s.b.offer);
        finish(s, reason);
    }

    private static void finish(Session s, String message) {
        for (Side side : new Side[] {s.a, s.b}) {
            SESSIONS.remove(side.player.getUUID(), s);
            side.player.displayClientMessage(Component.translatable(message), false);
            if (side.player.containerMenu instanceof TradeMenu m && m.session() == s) side.player.closeContainer();
        }
    }

    /** 画面が閉じた(どちらかが閉じたら取りやめ)。 */
    static void closed(ServerPlayer p, Session s) {
        cancel(s, "mmmo.trade.cancelled");
    }

    /** 両方の画面へヴェルと確定を送る。 */
    static void sync(Session s) {
        for (Side side : new Side[] {s.a, s.b}) {
            Side other = s.other(side.player);
            if (side.player.connection != null && !(side.player instanceof FakePlayer))
                PacketDistributor.sendToPlayer(side.player, new TradeStatePayload(side.money, other.money, side.ready, other.ready, s.problem));
        }
    }

    // ---- 始め方・取引の外で渡せないようにする

    /** 相手にしゃがんで右クリック。 */
    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !(event.getTarget() instanceof ServerPlayer t) || !p.isShiftKeyDown()) return;
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        request(p, t);
        event.setCanceled(true);
    }

    /** 投げた物は投げた本人しか拾えない(取引を介さない引き渡しをさせない)。 */
    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        event.getEntity().setTarget(event.getPlayer().getUUID());
        // 本作の世界とレイドの場で捨てた物は TOSS_LIFE で消え、区画ごと保存されても読み込み直した時に消す
        // (依頼者の報告 2026-11-26「捨てた物が読み込み範囲の外に出て、たまって重い」。前は 5 分で、読み込まれていない区画では時間が進まず残り続けた)
        if (com.mmmo.world.WorldRules.isProtected(event.getEntity().level().dimension(), event.getPlayer())) {
            event.getEntity().lifespan = TOSS_LIFE;
            event.getEntity().addTag(TOSSED);
        }
    }

    /** 捨てた物が消えるまで(tick。60 秒)と、捨てた物の印。 */
    public static final int TOSS_LIFE = 1200;
    public static final String TOSSED = "mmmo_tossed";

    /** 保存から読み込まれた捨てた物は消す(読み込まれていない間に残り続けた物)。 */
    @SubscribeEvent
    public static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity item && item.getTags().contains(TOSSED)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        REQUESTS.remove(event.getEntity().getUUID());
        Session s = SESSIONS.get(event.getEntity().getUUID());
        if (s != null) cancel(s, "mmmo.trade.cancelled");
    }

    /** /trade &lt;名前&gt;(誰でも使える)。 */
    @SubscribeEvent
    public static void onCommands(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("trade")
                .then(net.minecraft.commands.Commands.argument("player", net.minecraft.commands.arguments.EntityArgument.player()).executes(ctx -> {
                    request(ctx.getSource().getPlayerOrException(), net.minecraft.commands.arguments.EntityArgument.getPlayer(ctx, "player"));
                    return 1;
                })));
    }
}
