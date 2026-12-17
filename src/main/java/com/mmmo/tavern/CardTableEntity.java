package com.mmmo.tavern;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModBlocks;
import com.mmmo.economy.Money;
import com.mmmo.loot.CardData;
import com.mmmo.loot.CardItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * カードの卓の本体(PART 0)。勝負の状態を持ち、変わるたびにクライアントへ送る(描くのは client/tavern/CardTableRenderer)。
 * 星取り(依頼者の決定 2026-11-26。決まりは CardDuel): 手札と捨て札は誰にでも見える。秘密は伏せて出した札と星の札の山だけ
 * (全員へ送る状態 getUpdateTag には、めくるまで出した札の番号を入れない。自分の出した札は持ち主にだけ CardHandPayload の手札から抜いて知らせる)。
 * <p>卓の上の座標: 横 x(0〜COLS)、奥 y(0〜ROWS)。席 0 は y = 0 の側に立ち、手前の帯(y &lt; BAND)を使う。席 1 は奥の帯。真ん中の帯は出した札と合図。</p>
 * <ol>
 *   <li>組む: カードを持って自分の帯の空いた枠を押すと置く(決まった 6 枚の数字かボスカード)。素手で置いた札を押すと戻す。
 *       6 枚が揃ったら真ん中を押す。向かいに人の札が無ければ NPC と勝負、あれば用意(両方の用意で始まる)。</li>
 *   <li>勝負: 掛け金を払い、6 枚全部が手札。毎ターン星の札を 1 枚めくる。大小は前のターンに負けた方が真ん中の左(大)・右(小)を押して決める
 *       (1 ターン目は乱数、NPC は自分で決める)。帯の手札の枠を押すと伏せて出す。両方が出したら表にして勝ち負け(ボスの効果つき)。先に星 7 つ。</li>
 *   <li>終わり: 勝った人へ掛け金の 2 倍(引き分けは返す)。置いた札は持ち主へ返す(消費しない)。</li>
 * </ol>
 * 人が離れた(LEAVE より遠い・抜けた)時: 組む間はその人の札を返し、勝負の間は負け。
 */
public class CardTableEntity extends BlockEntity {

    public static final double BAND = 0.75, SLOT = 0.5, LEAVE = 10;
    public static final int BUILD = 0, PLAY = 1, REVEAL = 2, DONE = 3, DECLARE = 4;
    public static final int REVEAL_TICKS = 50, DONE_TICKS = 80, CHECK = 20;

    private String table = "";
    private final UUID[] owner = new UUID[2];
    private final ItemStack[][] slots = {new ItemStack[CardDuel.DECK], new ItemStack[CardDuel.DECK]};
    private final boolean[] ready = new boolean[2];
    /** 山札(まだ引いていない札の番号。秘密)と手札(秘密)と捨て札(公開)。 */
    private final List<List<Integer>> hand = List.of(new ArrayList<>(), new ArrayList<>());
    private final List<List<Integer>> discard = List.of(new ArrayList<>(), new ArrayList<>());
    /** 送る数(クライアントは中身を知らない)。 */
    private final int[] handCount = new int[2];
    private final int[] played = {-1, -1};
    private final int[] shown = {0, 0};
    /** 取った星・呼び戻しを使ったか・このターンに札が手札へ戻るか。 */
    private final int[] stars = {0, 0};
    private final boolean[] recallUsed = new boolean[2], recallNow = new boolean[2];
    /** 星の札の山(伏せた順)・今めくった星・引き分けで持ち越した星。 */
    private final List<Integer> starPile = new ArrayList<>();
    private int star, carry;
    /** NPC の席(-1 = 人どうし)。 */
    private int npcSide = -1;

    /** NPC と勝負できる回数(現実の 1 日。日本時間の 0 時に戻る。依頼者の決定 2026-11-26「NPCは一日１０回まで」。引き分けも 1 回)。 */
    public static final int NPC_GAMES_PER_DAY = 10;
    public static final java.time.ZoneId DAY_ZONE = java.time.ZoneId.of("Asia/Tokyo");
    private static final String NPC_DAY_KEY = "mmmo_card_npc_day", NPC_COUNT_KEY = "mmmo_card_npc_count";

    /** 今日(日本時間)の日の番号。 */
    public static long today() {
        return java.time.LocalDate.now(DAY_ZONE).toEpochDay();
    }

    /** 死んでも残るプレイヤーの情報(PERSISTED_NBT_TAG の下)。 */
    private static net.minecraft.nbt.CompoundTag kept(net.minecraft.world.entity.player.Player p) {
        var root = p.getPersistentData();
        if (!root.contains(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG)) root.put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG, new net.minecraft.nbt.CompoundTag());
        return root.getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
    }

    /** 今日 NPC と勝負した回数。 */
    public static int npcGamesToday(net.minecraft.world.entity.player.Player p) {
        var tag = kept(p);
        return tag.getLong(NPC_DAY_KEY) == today() ? tag.getInt(NPC_COUNT_KEY) : 0;
    }

    public static boolean npcGameLeft(net.minecraft.world.entity.player.Player p) {
        return npcGamesToday(p) < NPC_GAMES_PER_DAY;
    }

    /** NPC との勝負を 1 回数える(始めた時)。 */
    public static void countNpcGame(net.minecraft.world.entity.player.Player p) {
        int n = npcGamesToday(p) + 1;
        kept(p).putLong(NPC_DAY_KEY, today());
        kept(p).putInt(NPC_COUNT_KEY, n);
    }
    private int phase = BUILD, timer, lastWinner = -1, lastGain, result = -1;
    private boolean high = true;
    /** 次の大小を決める席(前のターンに負けた方。-1 = まだ誰も負けていない)。 */
    private int declarer = -1;
    private long bet;
    private final Random rnd = new Random();

    public CardTableEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.CARD_TABLE_ENTITY.get(), pos, state);
        for (ItemStack[] s : slots) java.util.Arrays.fill(s, ItemStack.EMPTY);
    }

    public String tableId() {
        return table;
    }

    public void setTable(String id) {
        table = id;
        changed();
    }

    @Nullable
    public CardTableDef def() {
        return table.isEmpty() ? null : CardTables.LOADER.get(Mmmo.id(table));
    }

    public Direction facing() {
        return getBlockState().getValue(CardTableBlock.FACING);
    }

    // ---- 表示に使う(クライアント)

    public ItemStack slot(int side, int i) {
        return slots[side][i];
    }

    public int played(int side) {
        return played[side];
    }

    public int shown(int side) {
        return shown[side];
    }

    public int stars(int side) {
        return stars[side];
    }

    /** 今めくった星。 */
    public int star() {
        return star;
    }

    /** 引き分けで持ち越した星。 */
    public int carry() {
        return carry;
    }

    /** まだめくっていない星の札の数。 */
    public int starsLeft() {
        return starPileCount;
    }

    private int starPileCount;

    public int phase() {
        return phase;
    }

    public boolean high() {
        return high;
    }

    public int declarer() {
        return declarer;
    }

    public int npcSide() {
        return npcSide;
    }

    public int result() {
        return result;
    }

    public int lastWinner() {
        return lastWinner;
    }

    public int lastGain() {
        return lastGain;
    }

    public boolean ready(int side) {
        return ready[side];
    }

    public boolean hasOwner(int side) {
        return owner[side] != null;
    }

    @Nullable
    public UUID owner(int side) {
        return owner[side];
    }

    public int handCount(int side) {
        return handCount[side];
    }

    /** 捨て札(公開。出した順)。 */
    public List<Integer> discard(int side) {
        return discard.get(side);
    }

    /** 手札(札の番号。誰にでも見える。伏せて出した札も、めくるまでは入っている)。 */
    public List<Integer> hand(int side) {
        return hand.get(side);
    }

    public List<CardData> deck(int side) {
        List<CardData> out = new ArrayList<>();
        for (ItemStack s : slots[side]) {
            CardData c = CardItem.cardOf(s);
            if (c != null) out.add(c);
        }
        return out;
    }

    // ---- 押した

    /** 卓の上の座標(横 x, 奥 y)。 */
    public double[] local(Vec3 hit) {
        Direction f = facing(), c = f.getCounterClockWise();
        double rx = hit.x - (worldPosition.getX() + 0.5), rz = hit.z - (worldPosition.getZ() + 0.5);
        return new double[] {rx * c.getStepX() + rz * c.getStepZ() + 0.5, rx * f.getStepX() + rz * f.getStepZ() + 0.5};
    }

    /** 人の立つ席(卓の真ん中より手前なら 0)。 */
    public int sideOf(ServerPlayer p) {
        double[] l = local(p.position());
        return l[1] < CardTables.ROWS / 2.0 ? 0 : 1;
    }

    /** 席から見た帯の中の横の位置(席 1 は向かいから見た並び。帯の外なら -1)。 */
    public static double along(int side, double x, double y) {
        boolean in = side == 0 ? y >= 0 && y < BAND : y > CardTables.ROWS - BAND && y <= CardTables.ROWS;
        if (!in || x < 0 || x >= CardTables.COLS) return -1;
        return side == 0 ? x : CardTables.COLS - x;
    }

    /** 組む間の枠の番号(帯の外なら -1)。 */
    public static int slotAt(int side, double x, double y) {
        double a = along(side, x, y);
        if (a < 0) return -1;
        int i = (int) Math.floor(a / SLOT);
        return i >= 0 && i < CardDuel.DECK ? i : -1;
    }

    public static boolean center(double y) {
        return y >= BAND && y <= CardTables.ROWS - BAND;
    }

    public void click(ServerPlayer p, Vec3 hit) {
        double[] l = local(hit);
        int side = sideOf(p);
        if (center(l[1])) {
            onCenter(p, side, side == 0 ? l[0] : CardTables.COLS - l[0]);
            return;
        }
        if (phase == BUILD) {
            int i = slotAt(side, l[0], l[1]);
            if (i >= 0) build(p, side, i);
        } else if (phase == PLAY) {
            int i = slotAt(side, l[0], l[1]);
            if (i >= 0) play(p, side, i);
        }
    }

    private boolean mine(ServerPlayer p, int side) {
        return owner[side] == null || owner[side].equals(p.getUUID());
    }

    private void build(ServerPlayer p, int side, int i) {
        if (side == npcSide || !mine(p, side)) {
            p.displayClientMessage(Component.translatable("mmmo.cards.taken_seat"), true);
            return;
        }
        ItemStack held = p.getMainHandItem();
        CardData card = CardItem.cardOf(held);
        if (slots[side][i].isEmpty()) {
            if (card == null) return;
            if (!CardDuel.usable(card)) {
                p.displayClientMessage(Component.translatable("mmmo.cards.not_fixed"), true);
                return;
            }
            if (CardDuel.boss(card) && deck(side).stream().anyMatch(CardDuel::boss)) {
                p.displayClientMessage(Component.translatable("mmmo.cards.one_boss"), true);
                return;
            }
            slots[side][i] = held.split(1);
            owner[side] = p.getUUID();
            ready[side] = false;
            sound(SoundEvents.BOOK_PAGE_TURN, 1.4F);
        } else if (card == null) {
            give(p, slots[side][i]);
            slots[side][i] = ItemStack.EMPTY;
            ready[side] = false;
            if (deck(side).isEmpty()) owner[side] = null;
        }
        changed();
    }

    private void onCenter(ServerPlayer p, int side, double along) {
        // 大小を決める(決める人が真ん中の左 = 大、右 = 小を押す。左右は決める人から見て)
        if (phase == DECLARE) {
            if (side != declarer || owner[side] == null || !owner[side].equals(p.getUUID())) return;
            declared(along < CardTables.COLS / 2.0);
            return;
        }
        if (phase != BUILD) return;
        if (!mine(p, side) || owner[side] == null) return;
        if (!CardDuel.valid(deck(side))) {
            p.displayClientMessage(Component.translatable("mmmo.cards.need_deck"), true);
            return;
        }
        CardTableDef def = def();
        long cost = def == null ? 0 : def.bet();
        int other = 1 - side;
        if (owner[other] == null) {
            // NPC と勝負
            if (def == null) return;
            if (!npcGameLeft(p)) {
                p.displayClientMessage(Component.translatable("mmmo.cards.npc_limit", NPC_GAMES_PER_DAY), true);
                return;
            }
            if (!Money.spend(p, cost)) {
                p.displayClientMessage(Component.translatable("mmmo.shop.poor"), true);
                return;
            }
            List<CardData> npc = def.cards();
            for (int k = 0; k < CardDuel.DECK; k++) slots[other][k] = k < npc.size() ? CardItem.of(npc.get(k)) : ItemStack.EMPTY;
            npcSide = other;
            bet = cost;
            countNpcGame(p);
            begin();
            return;
        }
        // 人どうし: 両方が用意したら、両方が払って始める
        ready[side] = true;
        changed();
        if (!ready[other] || !CardDuel.valid(deck(other))) return;
        ServerPlayer a = player(0), b = player(1);
        if (a == null || b == null) return;
        if (Money.get(a) < cost || Money.get(b) < cost) {
            for (ServerPlayer x : List.of(a, b)) x.displayClientMessage(Component.translatable("mmmo.cards.poor_both"), true);
            ready[0] = ready[1] = false;
            changed();
            return;
        }
        Money.spend(a, cost);
        Money.spend(b, cost);
        npcSide = -1;
        bet = cost;
        begin();
    }

    private void begin() {
        phase = PLAY;
        declarer = -1;
        carry = 0;
        starPile.clear();
        starPile.addAll(CardDuel.shuffledStars(rnd));
        for (int s = 0; s < 2; s++) {
            stars[s] = 0;
            recallUsed[s] = false;
            recallNow[s] = false;
            hand.get(s).clear();
            discard.get(s).clear();
            for (int k = 0; k < CardDuel.DECK; k++) hand.get(s).add(k);
        }
        newRound();
        say("mmmo.cards.begin", bet);
        // 相手がボスカードを入れていたら、その効果を知らせる(依頼者の指示 2026-11-15)
        for (int s = 0; s < 2; s++) {
            ServerPlayer p = s == npcSide ? null : player(s);
            net.minecraft.network.chat.Component notice = CardDuel.bossNotice(deck(1 - s));
            if (p != null && notice != null) p.sendSystemMessage(notice);
        }
    }

    private void newRound() {
        played[0] = played[1] = -1;
        shown[0] = shown[1] = 0;
        lastWinner = -1;
        lastGain = 0;
        recallNow[0] = recallNow[1] = false;
        star = starPile.isEmpty() ? 0 : starPile.remove(0);
        sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F + 0.2F * star);
        if (declarer < 0) {
            // 1 ターン目: 大小はくじ(引き分けが続いた時に決める人もくじで決めておく)
            declarer = rnd.nextInt(2);
            declared(rnd.nextBoolean());
            return;
        }
        if (declarer == npcSide) {
            CardTableDef def = def();
            declared(CardDuel.declare(handValues(npcSide), handEffects(npcSide), handValues(1 - npcSide), handEffects(1 - npcSide), def == null ? 0.3 : def.skill(), rnd));
            return;
        }
        phase = DECLARE;
        say("mmmo.cards.you_declare");
        changed();
    }

    /** 大小が決まった。 */
    private void declared(boolean h) {
        high = h;
        phase = PLAY;
        if (npcSide >= 0) npcPlay();
        sound(SoundEvents.NOTE_BLOCK_HAT.value(), h ? 1.4F : 0.8F);
        changed();
    }

    /** 席の札ごとの数字(ボスカードは入れ替えた札の数字)。 */
    public int[] values(int s) {
        List<CardData> l = new ArrayList<>();
        for (ItemStack it : slots[s]) l.add(CardItem.cardOf(it));
        return CardDuel.deckValues(l);
    }

    private int[] handValues(int s) {
        int[] all = values(s);
        return hand.get(s).stream().mapToInt(i -> all[i]).toArray();
    }

    private CardDuel.Effect[] handEffects(int s) {
        return hand.get(s).stream().map(i -> CardDuel.effect(CardItem.cardOf(slots[s][i]))).toArray(CardDuel.Effect[]::new);
    }

    /** 今取れる星(めくった星 + 持ち越し)。 */
    public int pot() {
        return star + carry;
    }

    private void npcPlay() {
        CardTableDef def = def();
        double avg = (starPile.stream().mapToInt(Integer::intValue).sum() + star) / (double) (starPile.size() + 1);
        int k = CardDuel.choose(handValues(npcSide), handEffects(npcSide), high, pot(), avg, def == null ? 0.3 : def.skill(), rnd);
        if (k >= 0) played[npcSide] = hand.get(npcSide).get(k);
    }

    private void play(ServerPlayer p, int side, int i) {
        if (side == npcSide || owner[side] == null || !owner[side].equals(p.getUUID())) return;
        if (played[side] >= 0 || !hand.get(side).contains(i)) return;
        played[side] = i;
        sound(SoundEvents.BOOK_PAGE_TURN, 1.0F);
        if (played[0] >= 0 && played[1] >= 0) reveal();
        changed();
    }

    private void reveal() {
        int[] v = {values(0)[played[0]], values(1)[played[1]]};
        CardDuel.Effect[] e = {CardDuel.effect(CardItem.cardOf(slots[0][played[0]])), CardDuel.effect(CardItem.cardOf(slots[1][played[1]]))};
        CardDuel.Outcome o = CardDuel.resolve(v, e, high, pot(), stars, declarer, recallUsed);
        shown[0] = v[0];
        shown[1] = v[1];
        lastWinner = o.winner();
        lastGain = lastWinner >= 0 ? o.gain()[lastWinner] : 0;
        for (int s = 0; s < 2; s++) {
            stars[s] = Math.max(0, stars[s] + o.gain()[s]);
            recallNow[s] = o.recall()[s];
            if (recallNow[s]) recallUsed[s] = true;
        }
        carry = o.carry();
        // 次の大小は負けた方(引き分けなら前と同じ人。見通しは出した人)
        declarer = o.declarer();
        phase = REVEAL;
        timer = REVEAL_TICKS;
        sound(lastWinner < 0 ? SoundEvents.NOTE_BLOCK_BASS.value() : SoundEvents.NOTE_BLOCK_BELL.value(), lastWinner < 0 ? 0.8F : 1.4F);
    }

    // ---- 進める

    public void serverTick() {
        if (!(level instanceof ServerLevel)) return;
        if (phase == REVEAL && --timer <= 0) {
            for (int s = 0; s < 2; s++) {
                if (recallNow[s]) continue;   // 呼び戻し: 札は手札へ戻る
                hand.get(s).remove(Integer.valueOf(played[s]));
                discard.get(s).add(played[s]);
            }
            boolean out = hand.get(0).isEmpty() || hand.get(1).isEmpty();
            if (CardDuel.over(stars, starPile.size()) || out) finish(CardDuel.result(stars));
            else newRound();
        } else if (phase == DONE && --timer <= 0) {
            clear();
        }
        if (level.getGameTime() % CHECK == 0) watch();
    }

    /** 人が離れたら: 組む間は札を返し、勝負の間は負け。 */
    private void watch() {
        for (int s = 0; s < 2; s++) {
            if (owner[s] == null || s == npcSide) continue;
            ServerPlayer p = player(s);
            boolean gone = p == null || p.distanceToSqr(Vec3.atCenterOf(worldPosition)) > LEAVE * LEAVE;
            if (!gone) continue;
            if (phase == BUILD) {
                returnCards(s);
                changed();
            } else if (phase == PLAY || phase == REVEAL || phase == DECLARE) {
                finish(1 - s);
            }
        }
    }

    /** 人が抜ける時(CardTables から。まだ人が居るうちに札を返し、勝負の間なら負け)。 */
    public void onLogout(ServerPlayer p) {
        for (int s = 0; s < 2; s++) {
            if (s == npcSide || owner[s] == null || !owner[s].equals(p.getUUID())) continue;
            if (phase == PLAY || phase == REVEAL || phase == DECLARE) finish(1 - s);
            for (int k = 0; k < CardDuel.DECK; k++) {
                if (slots[s][k].isEmpty()) continue;
                give(p, slots[s][k]);
                slots[s][k] = ItemStack.EMPTY;
            }
            owner[s] = null;
            ready[s] = false;
            changed();
        }
    }

    /** 終える(winner = 勝った席、-1 = 引き分け)。 */
    private void finish(int winner) {
        result = winner;
        for (int s = 0; s < 2; s++) {
            if (s == npcSide || owner[s] == null) continue;
            ServerPlayer p = player(s);
            if (p == null) continue;
            com.mmmo.quest.Secrets.onCardResult(p, winner == s);   // 隠し依頼(カードの連勝)
            if (winner == s) com.mmmo.trophy.Trophies.onCardWin(p, table);   // 記念品(全部の卓に勝つ)
            if (winner == s) Money.add(p, bet * 2);
            else if (winner < 0) Money.add(p, bet);
            p.sendSystemMessage(Component.translatable(winner < 0 ? "mmmo.cards.draw" : winner == s ? "mmmo.cards.win" : "mmmo.cards.lose", stars[s], stars[1 - s],
                    winner == s ? bet * 2 : winner < 0 ? bet : 0));
        }
        sound(winner < 0 ? SoundEvents.NOTE_BLOCK_BASS.value() : SoundEvents.PLAYER_LEVELUP, 1.0F);
        phase = DONE;
        timer = DONE_TICKS;
        changed();
    }

    /** 片付ける(札は持ち主へ返し、NPC の札は消す)。 */
    private void clear() {
        for (int s = 0; s < 2; s++) {
            if (s == npcSide) java.util.Arrays.fill(slots[s], ItemStack.EMPTY);
            else returnCards(s);
            ready[s] = false;
            played[s] = -1;
            stars[s] = 0;
            recallUsed[s] = false;
            recallNow[s] = false;
            hand.get(s).clear();
            discard.get(s).clear();
        }
        npcSide = -1;
        declarer = -1;
        starPile.clear();
        star = 0;
        carry = 0;
        phase = BUILD;
        result = -1;
        lastWinner = -1;
        changed();
    }

    private void returnCards(int s) {
        ServerPlayer p = player(s);
        for (int k = 0; k < CardDuel.DECK; k++) {
            if (slots[s][k].isEmpty()) continue;
            if (p != null) give(p, slots[s][k]);
            else if (level != null) net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, slots[s][k]);
            slots[s][k] = ItemStack.EMPTY;
        }
        owner[s] = null;
        ready[s] = false;
    }

    private static void give(ServerPlayer p, ItemStack s) {
        if (!p.getInventory().add(s.copy())) p.drop(s.copy(), false);
    }

    @Nullable
    private ServerPlayer player(int s) {
        if (owner[s] == null || !(level instanceof ServerLevel sl)) return null;
        ServerPlayer p = sl.getServer().getPlayerList().getPlayer(owner[s]);
        return p != null ? p : TEST_PLAYERS.get(owner[s]);
    }

    /** テスト用: 一覧に居ない試験の人(FakePlayer)。 */
    public static final java.util.Map<UUID, ServerPlayer> TEST_PLAYERS = new java.util.HashMap<>();

    private void say(String key, Object... args) {
        for (int s = 0; s < 2; s++) {
            ServerPlayer p = s == npcSide ? null : player(s);
            if (p != null) p.displayClientMessage(Component.translatable(key, args), true);
        }
    }

    private void sound(net.minecraft.sounds.SoundEvent e, float pitch) {
        if (level != null) level.playSound(null, worldPosition, e, SoundSource.BLOCKS, 0.7F, pitch);
    }

    private void changed() {
        starPileCount = starPile.size();
        for (int s = 0; s < 2; s++) handCount[s] = hand.get(s).size();
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            // 手札の中身は持ち主にだけ
            for (int s = 0; s < 2; s++) {
                ServerPlayer p = s == npcSide ? null : player(s);
                if (p == null || p.connection == null) continue;
                // 自分の手札(伏せて出した札は抜く: 出した札を持ち主の画面で真ん中に表で見せる)
                List<Integer> mine = new ArrayList<>();
                List<ItemStack> cards = new ArrayList<>();
                for (int i : hand.get(s)) {
                    if (i == played[s] && phase == PLAY) continue;
                    mine.add(i);
                    cards.add(slots[s][i].copy());
                }
                PacketDistributor.sendToPlayer(p, new CardHandPayload(worldPosition, List.copyOf(mine), cards));
            }
        }
    }

    // ---- テスト用

    /** テスト用: 人の札を置いたことにする(手から取らない)。 */
    public void putForTest(int side, UUID who, List<CardData> cards) {
        owner[side] = who;
        for (int k = 0; k < CardDuel.DECK; k++) slots[side][k] = k < cards.size() ? CardItem.of(cards.get(k)) : ItemStack.EMPTY;
    }

    /** テスト用: 時計を進める。 */
    public void tickForTest(int n) {
        for (int k = 0; k < n; k++) serverTick();
    }

    // ---- 保存と送り

    private static IntArrayTag ints(List<Integer> l) {
        return new IntArrayTag(l.stream().mapToInt(Integer::intValue).toArray());
    }

    private static void readInts(CompoundTag t, String key, List<Integer> into) {
        into.clear();
        for (int i : t.getIntArray(key)) into.add(i);
    }

    /** 保存(secret = 山札と手札の中身も入れる。全員へ送る時は入れない)。 */
    private CompoundTag write(CompoundTag tag, HolderLookup.Provider reg, boolean secret) {
        tag.putString("table", table);
        for (int s = 0; s < 2; s++) {
            CompoundTag t = new CompoundTag();
            if (owner[s] != null) t.putUUID("owner", owner[s]);
            ListTag list = new ListTag();
            for (int k = 0; k < CardDuel.DECK; k++) {
                CompoundTag c = new CompoundTag();
                // 札は誰にでも見える(星取り)。秘密は伏せて出した札の番号だけ
                if (!slots[s][k].isEmpty()) c.put("item", slots[s][k].save(reg));
                list.add(c);
            }
            t.put("slots", list);
            t.put("hand", ints(hand.get(s)));
            t.put("discard", ints(discard.get(s)));
            t.putInt("hand_n", hand.get(s).size());
            t.putBoolean("ready", ready[s]);
            // めくるまでは出したことだけ(-2)。番号は送らない
            t.putInt("played", secret || phase == REVEAL || played[s] < 0 ? played[s] : -2);
            t.putInt("shown", shown[s]);
            t.putInt("stars", stars[s]);
            t.putBoolean("recall_used", recallUsed[s]);
            t.putBoolean("recall_now", recallNow[s]);
            tag.put("side" + s, t);
        }
        tag.putInt("npc", npcSide);
        tag.putInt("phase", phase);
        tag.putInt("timer", timer);
        tag.putInt("last", lastWinner);
        tag.putInt("gain", lastGain);
        tag.putInt("result", result);
        tag.putBoolean("high", high);
        tag.putInt("declarer", declarer);
        tag.putLong("bet", bet);
        tag.putInt("star", star);
        tag.putInt("carry", carry);
        tag.putInt("star_n", starPile.size());
        if (secret) tag.put("star_pile", ints(starPile));
        return tag;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        write(tag, reg, true);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        table = tag.getString("table");
        for (int s = 0; s < 2; s++) {
            CompoundTag t = tag.getCompound("side" + s);
            owner[s] = t.hasUUID("owner") ? t.getUUID("owner") : null;
            ListTag list = t.getList("slots", Tag.TAG_COMPOUND);
            for (int k = 0; k < CardDuel.DECK; k++) {
                CompoundTag c = k < list.size() ? list.getCompound(k) : new CompoundTag();
                slots[s][k] = c.contains("item") ? ItemStack.parseOptional(reg, c.getCompound("item")) : ItemStack.EMPTY;
            }
            readInts(t, "hand", hand.get(s));
            readInts(t, "discard", discard.get(s));
            handCount[s] = t.getInt("hand_n");
            ready[s] = t.getBoolean("ready");
            played[s] = t.contains("played") ? t.getInt("played") : -1;
            shown[s] = t.getInt("shown");
            stars[s] = t.getInt("stars");
            recallUsed[s] = t.getBoolean("recall_used");
            recallNow[s] = t.getBoolean("recall_now");
        }
        npcSide = tag.contains("npc") ? tag.getInt("npc") : -1;
        phase = tag.getInt("phase");
        timer = tag.getInt("timer");
        lastWinner = tag.contains("last") ? tag.getInt("last") : -1;
        lastGain = tag.getInt("gain");
        result = tag.contains("result") ? tag.getInt("result") : -1;
        high = !tag.contains("high") || tag.getBoolean("high");
        declarer = tag.contains("declarer") ? tag.getInt("declarer") : -1;
        bet = tag.getLong("bet");
        // 前の決まり(山札から引く)の途中で保存された卓は、片付けて札を返す
        if (!tag.contains("star") && phase != BUILD) {
            phase = DONE;
            timer = 1;
        }
        star = tag.getInt("star");
        carry = tag.getInt("carry");
        readInts(tag, "star_pile", starPile);
        starPileCount = tag.contains("star_pile") ? starPile.size() : tag.getInt("star_n");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        return write(new CompoundTag(), reg, false);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
