package com.mmmo.guild;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.economy.Money;
import com.mmmo.economy.ShopDef;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 冒険者ギルド(依頼者の決定 2026-11-14): ランク(木〜ネザライトの 7 段)、掲示板の依頼(毎日入れ替え。討伐・納品)、貢献点とアイテムの交換、
 * ランクの見返り(上の依頼・店の割引・名前の横の印)。掲示板はギルドの受付の会話から開く(行い board:&lt;掲示板&gt;)。
 * 依頼の報酬は Baseline の式から(KILL_* / DELIVER_* は私の判断の初期値)。護衛の依頼はまだ無い。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Guild {

    public static final RpgJsonLoader<GuildBoardDef> LOADER = new RpgJsonLoader<>("guild", GuildBoardDef.CODEC, Map.of());

    /** 掲示板の依頼の数、同時に受けられる数、開いていられる距離。 */
    /** 掲示板: レベルの帯(地域のレベル 1〜3・4〜6・7〜10 のように 3 つ)ごとに BAND_SIZE 件(依頼者の指示 2026-11-17。前は全部で 6 件)。 */
    public static final int BAND_SIZE = 4, BANDS = 4, BOARD_SIZE = BAND_SIZE * BANDS, MAX_TAKEN = 3;
    public static final double RANGE = 8.0;
    /** 報酬 = 雑魚 1 体の経験値・ヴェル × 数 × 倍率。 */
    public static final double KILL_EXP = 0.2, KILL_VEL = 1.0, DELIVER_EXP = 0.1, DELIVER_VEL = 2.0;
    /** 採集(1 回あたり)と探索(1 件)の報酬の重み(雑魚 1 体の経験値・ヴェルの何体分か。依頼者の指示 2026-11-24「討伐以外も増やす」。値は私の判断)。 */
    public static final double GATHER_EXP = 0.15, GATHER_VEL = 1.5, EXPLORE_EXP = 1.2, EXPLORE_VEL = 5.0;
    /**
     * 緊急の依頼の報酬(依頼者の指示 2026-12-08「報酬は美味しく」): ボス 1 体の経験値・ヴェル(Baseline)× 倍率、貢献点はランクの点 + URGENT_POINTS、
     * お礼の品はカードパック URGENT_PACKS・強化石 URGENT_STONES。数は私の判断の初期値。
     */
    public static final double URGENT_EXP = 1.0, URGENT_VEL = 1.5;   // 依頼者の指示 2026-12-08「緊急クエの報酬はそれの半分でいいよ」(2.0・3.0・40・強化石 5 から半分。カードパックは 1 のまま)
    public static final int URGENT_POINTS = 20, URGENT_PACKS = 1, URGENT_STONES = 2;
    public static final String TEAM_PREFIX = "mmmo_rank_";

    public static final int OPEN = 0, TAKEN = 1, READY = 2, DONE = 3, LOCKED = 4;
    public static final int ACCEPT = 0, REPORT = 1, ABANDON = 2, EXCHANGE = 3, CLOSE = 4;

    /** 今日の掲示板の 1 件。 */
    /** board = 掲示板(護衛の報酬を、掲示板の町から行き先までの道のりで決める: 依頼者の指示 2026-11-21)。 */
    public record Request(int index, String type, ResourceLocation target, int count, int level, int rank, String mob, String board) {
        public long exp() {
            if (GuildBoardDef.URGENT.equals(type)) return Math.round(Baseline.mobExp(MobRole.BOSS, level) * URGENT_EXP);
            return Math.round(Baseline.mobExp(MobRole.MINION, level) * count * switch (type) {
                case GuildBoardDef.KILL -> KILL_EXP;
                case GuildBoardDef.ESCORT -> Escorts.EXP;
                case GuildBoardDef.GATHER -> GATHER_EXP;
                case GuildBoardDef.EXPLORE -> EXPLORE_EXP;
                default -> DELIVER_EXP;
            });
        }

        public long vel() {
            if (GuildBoardDef.ESCORT.equals(type)) return Math.round(Baseline.mobVel(Baseline.data(), MobRole.MINION, level) * Escorts.rewardKills(board, target));
            if (GuildBoardDef.URGENT.equals(type)) return Math.round(Baseline.mobVel(Baseline.data(), MobRole.BOSS, level) * URGENT_VEL);
            if (lordDelivery(type, target)) return com.mmmo.fishing.LordFishItem.rewardVel(target.getPath()) * count;   // 主の納品(漁師の掲示板。2026-12-14)
            return Math.round(Baseline.mobVel(Baseline.data(), MobRole.MINION, level) * count * switch (type) {
                case GuildBoardDef.KILL -> KILL_VEL;
                case GuildBoardDef.GATHER -> GATHER_VEL;
                case GuildBoardDef.EXPLORE -> EXPLORE_VEL;
                default -> DELIVER_VEL;
            });
        }

        public int points() {
            if (fishDelivery(type, target)) return 0;   // 釣りの納品は貢献点なし(依頼者の指示 2026-12-13)
            return GuildRank.points(rank) + (GuildBoardDef.URGENT.equals(type) ? URGENT_POINTS : 0);
        }
    }

    /** 釣りの魚の納品か(釣りの MOD の魚・バニラの魚)。貢献点は付かない(ギルドの掲示板・漁師の掲示板とも)。 */
    public static boolean fishDelivery(String type, ResourceLocation target) {
        if (!GuildBoardDef.DELIVER.equals(type) || target == null) return false;
        if ("tide".equals(target.getNamespace()) || lordDelivery(type, target)) return true;
        return BuiltInRegistries.ITEM.get(target).builtInRegistryHolder().is(net.minecraft.tags.ItemTags.FISHES);
    }

    /** 主の魚(fishing/LordFish)の納品か。報酬はボス 1 体分のヴェル(依頼者の選択 2026-12-14「漁師の掲示板に主の納品」)。 */
    public static boolean lordDelivery(String type, ResourceLocation target) {
        return GuildBoardDef.DELIVER.equals(type) && target != null && Mmmo.MOD_ID.equals(target.getNamespace())
                && com.mmmo.fishing.LordFish.Kind.byId(target.getPath()) != null;
    }

    private record Open(String board, Vec3 at) {}

    private static final Map<UUID, Open> OPENED = new HashMap<>();

    private Guild() {}

    // ---- 記録

    public static GuildData get(Player p) {
        return p.getData(ModAttachments.GUILD);
    }

    private static void set(ServerPlayer p, GuildData d) {
        p.setData(ModAttachments.GUILD, d);
    }

    public static long today(MinecraftServer server) {
        return server.overworld().getDayTime() / 24000L;
    }

    public static int rank(Player p) {
        return get(p).rank();
    }

    /** ギルドのランクの割引を引いた値段。 */
    public static long discounted(Player p, long price) {
        if (price <= 0) return price;
        return Math.max(1, Math.round(price * (1 - GuildRank.discount(rank(p)))));
    }

    /** 貢献点を足す(ランクが上がれば知らせて印を変える)。 */
    public static void addMerit(ServerPlayer p, int gain) {
        GuildData d = get(p);
        int before = d.rank();
        set(p, d.withMerit(d.merit() + gain, d.points() + gain));
        int after = rank(p);
        if (after > before) {
            p.sendSystemMessage(Component.translatable("mmmo.guild.rank_up", Component.translatable(GuildRank.key(after)).withStyle(GuildRank.style(after))));
            com.mmmo.core.Sfx.play(p, com.mmmo.core.Sfx.Cue.RANK_UP);
            title(p);
        }
    }

    // ---- 掲示板

    /** 今日の掲示板(その日・その人で決まる。ランクより 1 つ上の依頼までを並べる)。 */
    public static List<Request> board(ServerPlayer p, String board) {
        GuildBoardDef def = LOADER.get(Mmmo.id(board));
        List<Request> out = new ArrayList<>();
        if (def == null) return out;
        int rank = rank(p);
        List<GuildBoardDef.Template> pool = new ArrayList<>(), urgent = new ArrayList<>();
        for (GuildBoardDef.Template t : def.requests()) {
            if (GuildBoardDef.URGENT.equals(t.type())) {
                urgent.add(t);
                continue;
            }
            // 納品の品が任意の MOD の物(釣りの魚)で、その MOD が無ければ並べない
            if (GuildBoardDef.DELIVER.equals(t.type()) && !BuiltInRegistries.ITEM.containsKey(t.target())) continue;
            if (t.rank() <= rank + 1) pool.add(t);
        }
        long day = today(p.server);
        // 緊急の依頼: その日のボス 1 体(掲示板と日で決まる。全員に同じ物)。いつも頭に並ぶ
        GuildBoardDef.Template hot = urgent.isEmpty() ? null : urgent.get(RandomSource.create(board.hashCode() * 131L + day * 7_919L).nextInt(urgent.size()));
        if (pool.isEmpty()) {
            if (hot != null) out.add(new Request(0, hot.type(), hot.target(), 1, hot.level(), hot.rank(), hot.mob(), board));
            return out;
        }
        RandomSource rand = RandomSource.create(board.hashCode() * 31L + day * 1_000_003L + p.getUUID().getLeastSignificantBits());
        // 同じ型を重ねない(型が足りなければ件数が減る)。レベルの帯ごとに BAND_SIZE 件まで
        List<GuildBoardDef.Template> shuffled = new ArrayList<>(pool);
        net.minecraft.Util.shuffle(shuffled, rand);
        int lo = regionLow(def);
        int[] taken = new int[BANDS];
        List<GuildBoardDef.Template> order = new ArrayList<>();
        for (GuildBoardDef.Template t : shuffled) {
            int b = band(lo, t.level());
            if (taken[b] < BAND_SIZE) {
                taken[b]++;
                order.add(t);
            }
        }
        for (int k = 0; k < order.size(); k++) {
            GuildBoardDef.Template t = order.get(k);
            int n = GuildBoardDef.ESCORT.equals(t.type()) || GuildBoardDef.EXPLORE.equals(t.type()) ? 1 : t.countMin() + rand.nextInt(Math.max(1, t.countMax() - t.countMin() + 1));
            out.add(new Request(k, t.type(), t.target(), n, t.level(), t.rank(), t.mob(), board));
        }
        out.sort(java.util.Comparator.comparingInt(Request::level).thenComparingInt(Request::rank));
        if (hot != null) out.add(0, new Request(0, hot.type(), hot.target(), 1, hot.level(), hot.rank(), hot.mob(), board));
        List<Request> idx = new ArrayList<>();
        for (int k = 0; k < out.size(); k++) {
            Request r = out.get(k);
            idx.add(new Request(k, r.type(), r.target(), r.count(), r.level(), r.rank(), r.mob(), board));
        }
        return idx;
    }

    /** 掲示板の地域のレベルの基準(依頼の一番低いレベルの 10 の位。リーフェ 0、エルダ 10)。帯 = 基準 +1〜3・+4〜6・+7〜10。 */
    static int regionLow(GuildBoardDef def) {
        int min = Integer.MAX_VALUE;
        for (GuildBoardDef.Template t : def.requests()) if (!GuildBoardDef.URGENT.equals(t.type())) min = Math.min(min, t.level());
        return min == Integer.MAX_VALUE ? 0 : min / 10 * 10;
    }

    /**
     * レベルの帯(0 = 基準 +0〜3、1 = +4〜6、2 = +7〜10、3 = +11 から)。
     * 3 = 地域のレベルを超えた依頼(ノクティアの掲示板の灰都の依頼 Lv56〜60。依頼者の指示 2026-12-09「依頼入れる」)。地域の依頼の枠を減らさないように帯を分けた。
     */
    public static int band(int low, int level) {
        int d = level - low;
        return d <= 3 ? 0 : d <= 6 ? 1 : d <= 10 ? 2 : 3;
    }

    /** 日付けを今日にした記録。 */
    private static GuildData fresh(ServerPlayer p) {
        GuildData d = get(p).onDay(today(p.server));
        set(p, d);
        return d;
    }

    @Nullable
    private static GuildData.Taken taken(GuildData d, String board, long day, Request r) {
        String sig = GuildData.Taken.sig(board, r.type(), r.target(), r.count());
        for (GuildData.Taken t : d.taken()) if (t.day() == day && t.sig().equals(sig)) return t;
        return null;
    }

    public static int progress(ServerPlayer p, GuildData.Taken t) {
        if (GuildBoardDef.DELIVER.equals(t.type())) return Math.min(t.count(), p.getInventory().countItem(BuiltInRegistries.ITEM.get(t.target())));
        return t.progress();
    }

    public static int state(ServerPlayer p, GuildData d, String board, Request r) {
        long day = today(p.server);
        if (d.done().contains(GuildData.Taken.sig(board, r.type(), r.target(), r.count()))) return DONE;
        GuildData.Taken t = taken(d, board, day, r);
        if (t != null) return progress(p, t) >= t.count() ? READY : TAKEN;
        return r.rank() > d.rank() ? LOCKED : OPEN;
    }

    /** 受ける。 */
    public static boolean accept(ServerPlayer p, String board, int index) {
        GuildData d = fresh(p);
        List<Request> list = board(p, board);
        if (index < 0 || index >= list.size()) return false;
        Request r = list.get(index);
        if (state(p, d, board, r) != OPEN) return false;
        if (d.taken().size() >= MAX_TAKEN) {
            p.displayClientMessage(Component.translatable("mmmo.guild.too_many", MAX_TAKEN), true);
            return false;
        }
        GuildData.Taken nt = new GuildData.Taken(board, index, today(p.server), r.type(), r.target(), r.count(), r.level(), r.rank(), 0, r.mob());
        // 護衛: 依頼人がその場に現れてついて来る(1 人ずつ)
        if (GuildBoardDef.ESCORT.equals(r.type()) && !Escorts.begin(p, nt)) return false;
        List<GuildData.Taken> t = new ArrayList<>(d.taken());
        t.add(nt);
        set(p, d.withTaken(t));
        com.mmmo.core.Sfx.play(p, com.mmmo.core.Sfx.Cue.QUEST_ACCEPT);
        return true;
    }

    /** 受けた依頼をやめる(番号は受けた依頼の並び)。 */
    public static boolean abandon(ServerPlayer p, int takenIndex) {
        GuildData d = fresh(p);
        if (takenIndex < 0 || takenIndex >= d.taken().size()) return false;
        List<GuildData.Taken> t = new ArrayList<>(d.taken());
        GuildData.Taken gone = t.remove(takenIndex);
        set(p, d.withTaken(t));
        if (GuildBoardDef.ESCORT.equals(gone.type())) Escorts.drop(p);
        return true;
    }

    /** テスト用: 掲示板を通さずに護衛を受ける。 */
    public static boolean takeEscort(ServerPlayer p, String dest, String mob, int level) {
        GuildData d = fresh(p);
        GuildData.Taken t = new GuildData.Taken("test", d.taken().size(), today(p.server), GuildBoardDef.ESCORT, Mmmo.id(dest), 1, level, 0, 0, "mmmo:" + mob);
        if (!Escorts.begin(p, t)) return false;
        List<GuildData.Taken> all = new ArrayList<>(d.taken());
        all.add(t);
        set(p, d.withTaken(all));
        return true;
    }

    /** 掲示板を通さずに依頼を受ける(試験用。採集・探索など)。 */
    public static void takeForTest(ServerPlayer p, String type, ResourceLocation target, int count, int level) {
        GuildData d = fresh(p);
        List<GuildData.Taken> all = new ArrayList<>(d.taken());
        all.add(new GuildData.Taken("test", d.taken().size(), today(p.server), type, target, count, level, 0, 0, ""));
        set(p, d.withTaken(all));
    }

    /** 受けた依頼を、印(Taken.key)で探して進みを入れる(護衛の着いた時)。 */
    static void setProgress(ServerPlayer p, String key, int progress) {
        GuildData d = get(p);
        List<GuildData.Taken> t = new ArrayList<>();
        for (GuildData.Taken x : d.taken()) t.add(x.key().equals(key) ? x.withProgress(progress) : x);
        set(p, d.withTaken(t));
    }

    /** 受けた依頼を、印(Taken.key)で外す(護衛の失敗)。 */
    static void fail(ServerPlayer p, String key) {
        GuildData d = get(p);
        List<GuildData.Taken> t = new ArrayList<>(d.taken());
        t.removeIf(x -> x.key().equals(key));
        set(p, d.withTaken(t));
    }

    /** 報告する(番号は受けた依頼の並び。終えていれば報酬)。 */
    public static boolean report(ServerPlayer p, int takenIndex) {
        GuildData d = fresh(p);
        if (takenIndex < 0 || takenIndex >= d.taken().size()) return false;
        GuildData.Taken t = d.taken().get(takenIndex);
        if (progress(p, t) < t.count()) return false;
        if (GuildBoardDef.DELIVER.equals(t.type())) {
            Item item = BuiltInRegistries.ITEM.get(t.target());
            int left = t.count();
            for (ItemStack s : p.getInventory().items) {
                if (left <= 0) break;
                if (s.is(item)) {
                    int n = Math.min(left, s.getCount());
                    s.shrink(n);
                    left -= n;
                }
            }
        }
        Request r = new Request(t.index(), t.type(), t.target(), t.count(), t.level(), t.rank(), t.mob(), t.board());
        // 前の日に受けた依頼は、今日の done に入れない(今日の掲示板の同じ番号を塞がない)
        GuildData next = d.finished(t, r.points());
        if (t.day() != today(p.server)) {
            List<String> dn = new ArrayList<>(next.done());
            dn.remove(t.sig());
            next = new GuildData(GuildData.VERSION, next.merit(), next.points(), next.day(), next.taken(), List.copyOf(dn));
        }
        int before = d.rank();
        set(p, next);
        Progression.addExp(p, r.exp());
        Money.add(p, r.vel());
        p.sendSystemMessage(Component.translatable("mmmo.guild.reward", r.exp(), r.vel(), r.points()));
        com.mmmo.core.Sfx.play(p, com.mmmo.core.Sfx.Cue.QUEST_COMPLETE);
        if (GuildBoardDef.ESCORT.equals(t.type())) Escorts.giveItems(p, t.level());   // 護衛のお礼の品(依頼者の指示 2026-11-21)
        if (GuildBoardDef.URGENT.equals(t.type())) urgentItems(p, t.level());
        if (rank(p) > before) {
            p.sendSystemMessage(Component.translatable("mmmo.guild.rank_up", Component.translatable(GuildRank.key(rank(p))).withStyle(GuildRank.style(rank(p)))));
            com.mmmo.core.Sfx.play(p, com.mmmo.core.Sfx.Cue.RANK_UP);
            title(p);
        }
        return true;
    }

    /** 貢献点と交換する。 */
    public static boolean exchange(ServerPlayer p, String board, int index) {
        GuildBoardDef def = LOADER.get(Mmmo.id(board));
        if (def == null || index < 0 || index >= def.exchange().size()) return false;
        GuildBoardDef.Exchange e = def.exchange().get(index);
        GuildData d = get(p);
        if (e.rank() > d.rank() || d.points() < e.points()) {
            p.displayClientMessage(Component.translatable("mmmo.guild.cannot_exchange"), true);
            return false;
        }
        if (p.getInventory().getFreeSlot() < 0) {
            p.displayClientMessage(Component.translatable("mmmo.shop.full"), true);
            return false;
        }
        ShopDef.Entry g = e.goods();
        p.getInventory().add(ShopDef.goods(g.item(), g.level(), g.skill(), g.target()));
        set(p, d.spend(e.points()));
        return true;
    }

    /** 採集の場所から採った(Gathering.gather から。2026-11-24)。 */
    public static void onGather(ServerPlayer p, ResourceLocation node) {
        bump(p, GuildBoardDef.GATHER, node);
    }

    /** 探索の依頼の狩場の中に居れば、見て回ったことにする(TRACK_EVERY ごと)。 */
    public static void checkExplore(ServerPlayer p) {
        GuildData d = get(p);
        for (GuildData.Taken x : d.taken()) {
            if (!GuildBoardDef.EXPLORE.equals(x.type()) || x.progress() >= x.count()) continue;
            for (com.mmmo.world.WorldLayout.Zone z : com.mmmo.world.WorldLayout.ZONES) {
                if (!z.id().equals(x.target().getPath()) || Math.hypot(p.getX() - z.x(), p.getZ() - z.z()) > z.radius()) continue;
                bump(p, GuildBoardDef.EXPLORE, x.target());
                p.sendSystemMessage(Component.translatable("mmmo.guild.explored", Component.translatable("zone.mmmo." + z.id())));
                return;
            }
        }
    }

    /** 型と相手の合う受けた依頼を 1 進める。 */
    private static void bump(ServerPlayer p, String type, ResourceLocation target) {
        GuildData d = get(p);
        if (d.taken().isEmpty()) return;
        boolean changed = false;
        List<GuildData.Taken> t = new ArrayList<>();
        for (GuildData.Taken x : d.taken()) {
            if (type.equals(x.type()) && x.target().equals(target) && x.progress() < x.count()) {
                x = x.withProgress(x.progress() + 1);
                changed = true;
                if (x.progress() >= x.count()) p.displayClientMessage(Component.translatable("mmmo.guild.ready"), true);
                else p.displayClientMessage(Component.translatable("mmmo.guild.progress", x.progress(), x.count()), true);
                com.mmmo.core.Sfx.play(p, x.progress() >= x.count() ? com.mmmo.core.Sfx.Cue.QUEST_READY : com.mmmo.core.Sfx.Cue.QUEST_PROGRESS);
            }
            t.add(x);
        }
        if (changed) set(p, d.withTaken(t));
    }

    /** 緊急の依頼のお礼の品(カードパックと強化石)。 */
    static void urgentItems(ServerPlayer p, int level) {
        for (var it : List.of(com.mmmo.economy.ShopDef.goods(Mmmo.id("card_pack"), level, "", "").copyWithCount(URGENT_PACKS),
                com.mmmo.economy.ShopDef.goods(Mmmo.id("enhance_stone"), level, "", "").copyWithCount(URGENT_STONES))) {
            if (it.isEmpty()) continue;
            if (!p.getInventory().add(it)) p.drop(it, false);
        }
        p.sendSystemMessage(Component.translatable("mmmo.guild.urgent_items", URGENT_PACKS, URGENT_STONES));
    }

    /** 倒した(近くの仲間の全員に数える。MmmoMob.reward から)。 */
    public static void onKill(ServerPlayer p, ResourceLocation mob) {
        GuildData d = get(p);
        if (d.taken().isEmpty()) return;
        boolean changed = false;
        List<GuildData.Taken> t = new ArrayList<>();
        for (GuildData.Taken x : d.taken()) {
            if ((GuildBoardDef.KILL.equals(x.type()) || GuildBoardDef.URGENT.equals(x.type())) && x.target().equals(mob) && x.progress() < x.count()) {
                x = x.withProgress(x.progress() + 1);
                changed = true;
                if (x.progress() >= x.count()) p.displayClientMessage(Component.translatable("mmmo.guild.ready"), true);
                else p.displayClientMessage(Component.translatable("mmmo.guild.progress", x.progress(), x.count()), true);
                com.mmmo.core.Sfx.play(p, x.progress() >= x.count() ? com.mmmo.core.Sfx.Cue.QUEST_READY : com.mmmo.core.Sfx.Cue.QUEST_PROGRESS);
            }
            t.add(x);
        }
        if (changed) set(p, d.withTaken(t));
    }

    // ---- 画面

    /** 掲示板を開く(会話の行い board:<掲示板>)。 */
    public static boolean open(ServerPlayer p, String board) {
        if (LOADER.get(Mmmo.id(board)) == null) {
            Mmmo.LOGGER.error("掲示板 {} の定義が無い", board);
            return false;
        }
        OPENED.put(p.getUUID(), new Open(board, p.position()));
        send(p, board);
        return true;
    }

    public static void act(ServerPlayer p, int kind, int index) {
        Open o = OPENED.get(p.getUUID());
        if (kind == CLOSE || o == null) {
            OPENED.remove(p.getUUID());
            return;
        }
        if (p.position().distanceTo(o.at()) > RANGE) {
            OPENED.remove(p.getUUID());
            return;
        }
        switch (kind) {
            case ACCEPT -> accept(p, o.board(), index);
            case REPORT -> report(p, index);
            case ABANDON -> abandon(p, index);
            case EXCHANGE -> exchange(p, o.board(), index);
            default -> { }
        }
        send(p, o.board());
    }

    public static GuildStatePayload state(ServerPlayer p, String board) {
        GuildData d = fresh(p);
        List<GuildStatePayload.Req> reqs = new ArrayList<>();
        for (Request r : board(p, board)) {
            int st = state(p, d, board, r);
            reqs.add(new GuildStatePayload.Req(r.type(), r.target().toString(), r.count(), r.level(), r.rank(), r.exp(), r.vel(), r.points(), st));
        }
        List<GuildStatePayload.Req> mine = new ArrayList<>();
        for (GuildData.Taken t : d.taken()) {
            Request r = new Request(t.index(), t.type(), t.target(), t.count(), t.level(), t.rank(), t.mob(), t.board());
            mine.add(new GuildStatePayload.Req(t.type(), t.target().toString(), t.count(), t.level(), t.rank(), r.exp(), r.vel(), r.points(), progress(p, t)));
        }
        List<GuildStatePayload.Ex> ex = new ArrayList<>();
        GuildBoardDef def = LOADER.get(Mmmo.id(board));
        if (def != null) for (GuildBoardDef.Exchange e : def.exchange()) {
            ShopDef.Entry g = e.goods();
            ex.add(new GuildStatePayload.Ex(g.item().toString(), g.level(), g.skill(), g.target(), e.points(), e.rank()));
        }
        return new GuildStatePayload(board, d.rank(), d.merit(), GuildRank.next(d.rank()), d.points(), reqs, mine, ex, regionQuests(p, board));
    }

    // ---- 地域の依頼(依頼者の指示 2026-11-23「ギルドにクエストボード: ギルドクエストとその地域のサブクエストが一覧で見られる」)

    /** 地域の依頼の状態: 受けられる・受けている・まだ受けられない(前の依頼が要る)・終えた。並びもこの順。 */
    public static final int SUB_OPEN = 0, SUB_ACTIVE = 1, SUB_LOCKED = 2, SUB_DONE = 3;

    /** 掲示板の地域(掲示板の名前で始まる地域。riefe → riefe_plains など)。 */
    public static com.mmmo.world.Continent.Region regionOf(String board) {
        for (com.mmmo.world.Continent.Region r : com.mmmo.world.Continent.Region.values()) if (r.id.startsWith(board)) return r;
        return null;
    }

    /**
     * その地域のサブの依頼(メインでない依頼。転職の試練と隠し依頼は除く)。地域 = 依頼人の居る所(依頼人の定義が無ければ最初の目標の所)。
     * 並び: 状態(SUB_*)→ 目安のレベル → ID。
     */
    public static List<GuildStatePayload.Sub> regionQuests(ServerPlayer p, String board) {
        com.mmmo.world.Continent.Region region = regionOf(board);
        List<GuildStatePayload.Sub> out = new ArrayList<>();
        if (region == null) return out;
        var log = com.mmmo.quest.QuestRunner.log(p);
        for (var e : com.mmmo.quest.QuestDefs.LOADER.all().entrySet()) {
            String id = e.getKey().getPath();
            com.mmmo.quest.QuestDef q = e.getValue();
            if (q.chapter() >= 0 || id.startsWith("trial_") || id.startsWith("secret_")) continue;
            com.mmmo.npc.NpcDef giver = com.mmmo.npc.NpcDefs.LOADER.get(Mmmo.id(q.turnIn()));
            int x, z;
            if (giver != null) {
                x = (int) giver.x();
                z = (int) giver.z();
            } else {
                var o = q.objectives().stream().filter(ob -> ob.x() != 0 || ob.z() != 0).findFirst().orElse(null);
                if (o == null) continue;
                x = o.x();
                z = o.z();
            }
            if (com.mmmo.world.Continent.regionAt(x, z) != region) continue;
            int st = log.state(id) == com.mmmo.quest.QuestLog.DONE ? SUB_DONE : log.state(id) == com.mmmo.quest.QuestLog.ACTIVE ? SUB_ACTIVE
                    : com.mmmo.quest.QuestRunner.canAccept(p, id) ? SUB_OPEN : SUB_LOCKED;
            out.add(new GuildStatePayload.Sub(id, q.level(), q.turnIn(), st));
        }
        out.sort(java.util.Comparator.comparingInt(GuildStatePayload.Sub::state).thenComparingInt(GuildStatePayload.Sub::level).thenComparing(GuildStatePayload.Sub::id));
        return out;
    }

    // ---- 追跡(依頼者の指示 2026-11-17: ギルドの依頼も画面の追跡に出す)

    /** 最後に送った追跡の中身(プレイヤーごと。メモリだけ)。 */
    private static final Map<UUID, List<GuildStatePayload.Req>> TRACK_SENT = new java.util.HashMap<>();
    /** 追跡を見直す間隔(tick)。 */
    public static final int TRACK_EVERY = 20;

    /** 受けている依頼と進み(value = 進み。納品は今持っている数)。 */
    public static List<GuildStatePayload.Req> tracked(ServerPlayer p) {
        List<GuildStatePayload.Req> mine = new ArrayList<>();
        for (GuildData.Taken t : get(p).taken()) {
            Request r = new Request(t.index(), t.type(), t.target(), t.count(), t.level(), t.rank(), t.mob(), t.board());
            mine.add(new GuildStatePayload.Req(t.type(), t.target().toString(), t.count(), t.level(), t.rank(), r.exp(), r.vel(), r.points(), progress(p, t)));
        }
        return mine;
    }

    /** 追跡の中身が前に送った物と違えば送る(受けた・進んだ・納品の品を拾った・報告した・やめた、のどれでも)。送ったら true。 */
    public static boolean syncTrack(ServerPlayer p) {
        List<GuildStatePayload.Req> now = tracked(p);
        if (now.equals(TRACK_SENT.getOrDefault(p.getUUID(), List.of()))) return false;
        TRACK_SENT.put(p.getUUID(), now);
        if (p.connection != null) PacketDistributor.sendToPlayer(p, new GuildTrackPayload(now));
        return true;
    }

    @SubscribeEvent
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % TRACK_EVERY == 0) {
            checkExplore(p);
            syncTrack(p);
        }
    }

    private static void send(ServerPlayer p, String board) {
        if (p.connection != null) PacketDistributor.sendToPlayer(p, state(p, board));
    }

    // ---- 名前の横の印(スコアボードのチーム。全員に見える)

    public static void title(ServerPlayer p) {
        Scoreboard sb = p.server.getScoreboard();
        int rank = rank(p);
        String name = TEAM_PREFIX + GuildRank.IDS[rank];
        PlayerTeam team = sb.getPlayerTeam(name);
        if (team == null) {
            team = sb.addPlayerTeam(name);
        }
        // 印は素材の色の小さな宝石(作り直さずに毎回入れる: 前の版で作ったチームの文字の印も置き換わる)
        team.setPlayerPrefix(Component.empty().append(GuildRank.mark(rank)).append(Component.literal(" ")));
        PlayerTeam now = sb.getPlayersTeam(p.getScoreboardName());
        // 他の仕組みのチームに入っている人は動かさない
        if (now != null && now != team && !now.getName().startsWith(TEAM_PREFIX)) return;
        if (now != team) sb.addPlayerToTeam(p.getScoreboardName(), team);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) title(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        OPENED.remove(event.getEntity().getUUID());
        TRACK_SENT.remove(event.getEntity().getUUID());
    }
}
