package com.mmmo.skillboard;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import com.mmmo.passive.PassiveLog;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.playerclass.Stat;
import com.mmmo.title.Titles;
import com.mmmo.world.ThroneSeal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * スキルボード(依頼者の決定 2026-12-06。docs/notes/p4-skill-board.md)。今のステータスの振り分けと、戦いに効く通常パッシブの手に入れ方を置き換える。
 * <ul>
 * <li>ステータスのマス = レベルの点 1(PlayerRpg.stats へ 1 点振るのと同じ。ほかの仕組み(デザリアのランク・同行補正)はそのまま効く)。</li>
 * <li>パッシブ・ゲームチェンジャーのマス = 強化石。取ったら常に効く(依頼者「A」)。</li>
 * <li>取れるのは、取ったマスの隣だけ。出発点は職ごと。輪は地域のボスを倒すと開く: 中の輪 = リーフェとエルダの主、外の輪 = さらにカルムとグラシエの主
 *     (各地の主 = world/ThroneSeal.LORDS。どの主で開くかは私の判断)。</li>
 * <li>振り直し(町の振り直し・レベルを下げた時など、振った点が消えた時)は盤も空にし、払った強化石を返す。</li>
 * <li>盤へ移す前のセーブは、初めて入った時に振った点を全部返す(依頼者「3 もそれで」)。前に覚えた、盤へ移したパッシブは付けた枠から外し、
 *     そのマスの強化石の数を返す(私の判断)。</li>
 * </ul>
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class SkillBoard {

    public static final RpgJsonLoader<BoardDef> LOADER = new RpgJsonLoader<>("skill_board", BoardDef.CODEC, Map.of());
    /** 中の輪・外の輪を開く各地の主(ThroneSeal.LORDS の名前)。 */
    public static final List<String> RING2_LORDS = List.of("star_ram", "mask_owl"), RING3_LORDS = List.of("vessel_colossus", "frost_wyvern");

    public enum Result { OK, TAKEN, UNKNOWN, LOCKED, NOT_NEXT, NO_POINTS, NO_STONES, NO_CLASS, NO_BEAST }

    private SkillBoard() {}

    public static BoardDef board() {
        return LOADER.getOr(Mmmo.id("board"), BoardDef.EMPTY);
    }

    public static BoardLog log(Player p) {
        return p.getData(ModAttachments.SKILL_BOARD);
    }

    private static void setLog(ServerPlayer p, BoardLog l) {
        p.setData(ModAttachments.SKILL_BOARD, l);
    }

    /** 盤で取るパッシブか(盤に置いた物は店で売らず、枠に付けない)。 */
    public static boolean isBoardPassive(String passiveId) {
        return board().passive(passiveId) != null;
    }

    /** その輪が開いているか(0・1 はいつも)。 */
    public static boolean ringOpen(ServerPlayer p, int ring) {
        if (ring <= 1) return true;
        for (String b : RING2_LORDS) if (Titles.log(p).count(ThroneSeal.counter(b)) <= 0) return false;
        if (ring == 2) return true;
        for (String b : RING3_LORDS) if (Titles.log(p).count(ThroneSeal.counter(b)) <= 0) return false;
        return true;
    }

    /** 持っている強化石の数。 */
    public static int stones(Player p) {
        return com.mmmo.pouch.PouchStore.count(p, ModItems.ENHANCE_STONE.get());   // ポーチの中も(2026-12-07)
    }

    private static void takeStones(ServerPlayer p, int n) {
        com.mmmo.pouch.PouchStore.take(p, ModItems.ENHANCE_STONE.get(), n);
    }

    private static void giveStones(ServerPlayer p, int n) {
        while (n > 0) {
            int k = Math.min(n, 64);
            ItemStack st = new ItemStack(ModItems.ENHANCE_STONE.get(), k);
            if (!p.getInventory().add(st)) p.drop(st, false);
            n -= k;
        }
    }

    /** 取ったパッシブのマスの id(Passives の効き目に足す)。 */
    public static List<String> passives(Player p) {
        BoardLog l = log(p);
        if (l.taken().isEmpty()) return List.of();
        BoardDef b = board();
        List<String> out = new ArrayList<>();
        for (String id : l.taken()) {
            BoardDef.Node n = b.node(id);
            if (n != null && BoardDef.PASSIVE.equals(n.kind())) out.add(n.value());
        }
        return out;
    }

    /** ゲームチェンジャーを取っているか。 */
    public static boolean has(Player p, String keystone) {
        BoardLog l = log(p);
        if (l.taken().isEmpty()) return false;
        BoardDef b = board();
        for (String id : l.taken()) {
            BoardDef.Node n = b.node(id);
            if (n != null && BoardDef.KEYSTONE.equals(n.kind()) && n.value().equals(keystone)) return true;
        }
        return false;
    }

    private static int statNodes(BoardLog l) {
        BoardDef b = board();
        int n = 0;
        for (String id : l.taken()) {
            BoardDef.Node node = b.node(id);
            if (node != null && BoardDef.STAT.equals(node.kind())) n++;
        }
        return n;
    }

    @Nullable
    private static String startId(ServerPlayer p) {
        String cls = Progression.get(p).classId();
        BoardDef.Node s = cls.isEmpty() ? null : board().start(cls);
        return s == null ? null : s.id();
    }

    /** 魂石の前の強化石の値段(内 1・中 3・外 6。前に買った書と盤へ移す前のセーブを強化石に替える時。魂石の値段とは別: 2026-12-07)。 */
    public static final int[] LEGACY_STONES = {1, 1, 3, 6};

    public static int legacyStones(BoardDef.Node n) {
        return LEGACY_STONES[Math.max(0, Math.min(3, n.ring()))];
    }

    /** 盤へ移す前のセーブを移し、出発点を置く(入った時・キャラを替えた時・クラスを決めた時)。 */
    public static void ensure(ServerPlayer p) {
        BoardLog l = log(p);
        String start = startId(p);
        if (start == null) return;
        if (l.version() >= 1 && l.version() < BoardLog.VERSION) {
            // 盤を作り直した(半径 12 → 16。2026-12-07。生成元から作り直した: 2026-12-08。依頼者「作り直して」): 盤を空にし、払った強化石・魂石とレベルの点を全部返す(依頼者「空にして全部返す」)
            clear(p);
            Progression.resetStats(p, false);
            setLog(p, new BoardLog(BoardLog.VERSION, List.of(start), 0));
            p.sendSystemMessage(Component.translatable("board.mmmo.rebuilt"));
            sync(p);
            return;
        }
        if (l.version() < 1) {   // 盤へ移す前のセーブ(書のパッシブ)
            int refund = 0;
            PassiveLog pl = p.getData(ModAttachments.PASSIVES);
            for (String id : pl.learned()) {
                BoardDef.Node n = board().passive(id);
                if (n == null) continue;
                refund += legacyStones(n);
                if (pl.on(id)) pl = pl.unequip(id);
            }
            p.setData(ModAttachments.PASSIVES, pl);
            setLog(p, new BoardLog(BoardLog.VERSION, List.of(start), 0));
            if (Progression.get(p).spent() > 0) {
                Progression.resetStats(p, false);
                p.sendSystemMessage(Component.translatable("board.mmmo.migrated"));
            }
            if (refund > 0) giveStones(p, refund);
            sync(p);
            return;
        }
        if (!l.has(start)) {
            setLog(p, new BoardLog(BoardLog.VERSION, List.copyOf(prepend(start, l.taken())), l.stones(), l.paid(), l.points(), l.beast()));
            sync(p);
        }
    }

    private static List<String> prepend(String a, List<String> rest) {
        List<String> out = new ArrayList<>(rest.size() + 1);
        out.add(a);
        out.addAll(rest);
        return out;
    }

    /**
     * 振った点が盤より少なくなった(振り直し・レベルを下げた)時、盤を空にして強化石を返す(Progression.resetStats・setLevel から)。
     * 魂石のマスに払った点(BoardLog.points)と振った点の合計がレベルの点を越えた時も、振り分けを戻して盤を空にする(2026-12-08)。
     */
    public static void reconcile(ServerPlayer p) {
        BoardLog l = log(p);
        if (l.version() < BoardLog.VERSION) return;
        PlayerRpg r = Progression.get(p);
        boolean over = l.points() > 0 && Baseline.statPoints(Baseline.data(), r.level()) < r.spent() + l.points();
        if (over && r.spent() > 0) {
            Progression.resetStats(p, false);   // → ここへ戻り、ステータスのマスが振った点より多いので空にする
            return;
        }
        if (statNodes(l) <= r.spent() && !over) return;
        clear(p);
    }

    /** まだ使えるレベルの点(振っていない点 − 魂石のマスに払った点)。 */
    public static int unspent(Player p) {
        return Progression.unspent(Baseline.data(), Progression.get(p)) - log(p).points();
    }

    /** 盤を出発点だけに戻し、払った強化石を返す。 */
    public static void clear(ServerPlayer p) {
        BoardLog l = log(p);
        if (has(p, Keystones.BEAST)) {   // 獣の血を手放す: 変身を解き、獣化を忘れる
            com.mmmo.desaria.morph.Morphs.clear(p);
            Progression.set(p, Progression.get(p).withoutLearned(Keystones.BEAST_SKILL));
            com.mmmo.skill.SkillRunner.sync(p);
            com.mmmo.skill.SkillLoadout.sync(p);
        }
        int back = l.stones();
        setLog(p, l.cleared(startId(p)));
        if (back > 0) giveStones(p, back);
        for (var e : l.paid().entrySet()) LordStones.give(p, e.getKey(), e.getValue());   // 魂石も返す(2026-12-07)
        Progression.applyStats(p, false);
        com.mmmo.passive.Passives.sync(p);
        sync(p);
    }

    /** 取れるか。 */
    public static Result check(ServerPlayer p, String id) {
        BoardDef b = board();
        BoardDef.Node n = b.node(id);
        if (n == null) return Result.UNKNOWN;
        if (startId(p) == null) return Result.NO_CLASS;
        BoardLog l = log(p);
        if (l.has(id)) return Result.TAKEN;
        if (!ringOpen(p, n.ring())) return Result.LOCKED;
        boolean next = false;
        for (BoardDef.Node m : b.neighbors(n)) if (l.has(m.id())) next = true;
        if (!next) return Result.NOT_NEXT;
        if (unspent(p) < BoardDef.points(n)) return Result.NO_POINTS;   // 魂石のマスにも点(2026-12-08)
        if (BoardDef.stoneKind(n.kind())) {
            if (!n.stone().isEmpty()) {
                if (LordStones.count(p, n.stone()) < n.cost()) return Result.NO_STONES;   // レイドボスの魂石(2026-12-07)
            } else if (stones(p) < n.cost()) return Result.NO_STONES;
        }
        return Result.OK;
    }

    /** マスを開く音の大きさ。 */
    public static final float OPEN_VOLUME = 0.7F;

    /** マスを取る(合図 BoardActionPayload とコマンドから)。 */
    public static Result take(ServerPlayer p, String id) {
        ensure(p);
        // 獣の血: 「マスの id|獣の id」で選んだ獣を添える(2026-12-08)
        String beast = "";
        int bar = id.indexOf('|');
        if (bar >= 0) {
            beast = id.substring(bar + 1);
            id = id.substring(0, bar);
        }
        Result r = check(p, id);
        if (r != Result.OK) return r;
        BoardDef.Node n = board().node(id);
        boolean beastNode = BoardDef.KEYSTONE.equals(n.kind()) && Keystones.BEAST.equals(n.value());
        if (beastNode && com.mmmo.desaria.morph.MorphKind.of(beast) == null) return Result.NO_BEAST;
        switch (n.kind()) {
            case BoardDef.STAT -> {
                Stat st = statOf(n.value());
                if (st == null) return Result.UNKNOWN;
                setLog(p, log(p).with(id, 0));   // 先に盤へ(振った点と盤の数を合わせる: reconcile)
                Progression.allocate(p, st, n.cost());
            }
            case BoardDef.PASSIVE, BoardDef.KEYSTONE, BoardDef.UNIQUE -> {
                if (!n.stone().isEmpty()) {
                    LordStones.take(p, n.stone(), n.cost());
                    setLog(p, log(p).withLord(id, n.stone(), n.cost()).withPoints(BoardDef.points(n)));
                } else {
                    takeStones(p, n.cost());
                    setLog(p, log(p).with(id, n.cost()).withPoints(BoardDef.points(n)));
                }
                if (beastNode) {
                    setLog(p, log(p).withBeast(beast));
                    Progression.set(p, Progression.get(p).withLearned(Keystones.BEAST_SKILL));   // 空いた枠へ入る
                    com.mmmo.skill.SkillRunner.sync(p);
                    com.mmmo.skill.SkillLoadout.sync(p);
                }
                Progression.sync(p);   // 残りの点(状態の頁)
                Progression.applyStats(p, false);
                com.mmmo.passive.Passives.sync(p);
            }
            default -> setLog(p, log(p).with(id, 0));
        }
        sync(p);
        var snd = BoardDef.KEYSTONE.equals(n.kind()) ? com.mmmo.core.registry.ModSounds.BOARD_KEYSTONE
                : BoardDef.PASSIVE.equals(n.kind()) || BoardDef.UNIQUE.equals(n.kind()) ? com.mmmo.core.registry.ModSounds.BOARD_PASSIVE : com.mmmo.core.registry.ModSounds.BOARD_STAT;   // 固有の筋はパッシブの音(2026-12-07)
        p.playNotifySound(snd.get(), net.minecraft.sounds.SoundSource.MASTER, OPEN_VOLUME, 1F);   // 開いた本人にだけ
        return Result.OK;
    }

    @Nullable
    public static Stat statOf(String id) {
        for (Stat s : Stat.values()) if (s.id().equals(id)) return s;
        return null;
    }

    /** 本人へ盤の今を送る。 */
    public static void sync(ServerPlayer p) {
        BoardDef b = board();
        int open = 1;
        if (ringOpen(p, 2)) open = 2;
        if (ringOpen(p, 3)) open = 3;
        PlayerRpg r = Progression.get(p);
        PacketDistributor.sendToPlayer(p, new BoardStatePayload(b.nodes(), log(p).taken(), open,
                Math.max(0, unspent(p)), stones(p), r.classId(), LordStones.counts(p)));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            ensure(p);
            reconcile(p);
        }
    }
}
