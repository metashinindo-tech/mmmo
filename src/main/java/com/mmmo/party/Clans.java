package com.mmmo.party;

import com.mmmo.Mmmo;
import com.mmmo.economy.Storage;
import java.util.ArrayList;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * クラン(指示書「パーティとクラン」。P2b)。臨時のパーティと違い、保存される組(SavedData mmmo_clans、地上の世界。版つき)。
 * 最大 6 人・1人1クラン。持つ物: 名前・リーダー・メンバー(ID と最後に見た名前)・共有の倉庫 54 枠。
 * 砦の所有(forts)と本拠(home)は P3 の襲撃・拠点が使う空欄。招待はメモリだけ(60 秒)。
 * 決まりの部分は ID だけで動く(テストは new Clans() を直接叩く)。実体との橋渡し(合図・同期・倉庫を開く)は下の static。
 * 物が残っている倉庫ごと消さないよう、解散(最後の 1人が抜ける時も)は倉庫が空の時だけ。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class Clans extends SavedData {

    public static final String NAME = "mmmo_clans";
    public static final int VERSION = 3;   // 2: 共有の倉庫を廃止(残っていた物はリーダーへ返す。依頼者の指示 2026-11-16)。3: 副リーダー・紋章・クランの経験値・週の依頼(2026-11-23)
    /** 最大の人数(指示書)。 */
    public static final int MAX = 6;
    /** 名前の長さ(文字)。 */
    public static final int NAME_MIN = 2, NAME_MAX = 12;
    /** 招待が生きている時間(tick)。 */
    public static final int INVITE_TICKS = 20 * 60;

    public enum Result { OK, IN_CLAN, NOT_IN_CLAN, NOT_LEADER, FULL, TARGET_IN_CLAN, NO_INVITE, BAD_NAME, NAME_TAKEN, NOT_MEMBER, SELF, NO_TARGET, NO_MONEY, NOT_OFFICER, BAD_EMBLEM }

    /** 作るのに要るヴェル(依頼者の指示 2026-11-23)。 */
    public static final long CREATE_COST = 3000;
    /** 紋章の形と色の数(形 8 × 色 8)。 */
    public static final int EMBLEM_SHAPES = 8, EMBLEM_COLORS = 8;
    public static final String[] EMBLEM_GLYPHS = {"◆", "●", "▲", "■", "★", "♠", "♣", "♥"};
    public static final net.minecraft.ChatFormatting[] EMBLEM_TINTS = {net.minecraft.ChatFormatting.RED, net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.YELLOW,
            net.minecraft.ChatFormatting.GREEN, net.minecraft.ChatFormatting.AQUA, net.minecraft.ChatFormatting.BLUE, net.minecraft.ChatFormatting.LIGHT_PURPLE, net.minecraft.ChatFormatting.WHITE};
    /** クランのレベル(1〜10)に要る経験値の合計(私の判断)。 */
    public static final long[] LEVEL_EXP = {0, 200, 600, 1200, 2000, 3000, 4500, 6500, 9000, 12000};
    public static final int MAX_LEVEL = LEVEL_EXP.length;
    /** 特典(依頼者の指示 2026-11-23「上がり幅ぜんぶ 2%」): 経験値・ヴェル・落とし物 +PERK_STEP / レベル。 */
    public static final double PERK_STEP = 0.02;
    /** Lv5: 仲間(同じクラン)が ALLY_R 以内に居ると与える傷 + ALLY_DAMAGE。Lv8: 死んで失うヴェル × DEATH_VEL。Lv10: 紋章の金の縁。 */
    public static final int ALLY_LEVEL = 5, DEATH_LEVEL = 8, FRAME_LEVEL = 10;
    public static final double ALLY_R = 16, ALLY_DAMAGE = 0.05, DEATH_VEL = 0.5;
    /** クランの経験値(私の判断): 雑魚・精鋭・ボスを倒す、依頼、ダンジョンの踏破、レイドの勝ち、クランの依頼。 */
    public static final int EXP_NORMAL = 1, EXP_ELITE = 5, EXP_BOSS = 20, EXP_QUEST = 10, EXP_DUNGEON = 30, EXP_RAID = 50, EXP_WEEKLY = 100;

    /** 週のクランの依頼(依頼者の決定 2026-11-23: 討伐数・採集数・ダンジョンの踏破)。数は私の判断。 */
    public enum Weekly {
        KILLS(400), GATHERS(200), DUNGEONS(6);

        public final int goal;

        Weekly(int goal) {
            this.goal = goal;
        }
    }

    /** 週の区切り(現実の 7 日。UNIX 時刻から数える)。 */
    public static final long WEEK_MS = 7L * 24 * 3600 * 1000;

    /** クラン 1 つ。 */
    public static final class Clan {
        private final UUID id;
        private final String name;
        private UUID leader;
        /** メンバー(入った順)→ 最後に見た名前。 */
        private final LinkedHashMap<UUID, String> members = new LinkedHashMap<>();
        /** 所有している砦(P3)。 */
        private final List<String> forts = new ArrayList<>();
        /** 本拠(P3)。 */
        private String home = "";
        private long created;
        /** 副リーダー(招待・追放・攻城戦の受注)。 */
        private final Set<UUID> officers = new LinkedHashSet<>();
        private int emblemShape, emblemColor;
        private long exp;
        /** 週の依頼: どの週か・進み・貢献した人(人 → 数)。 */
        private long week = -1;
        private final int[] progress = new int[Weekly.values().length];
        private final List<Map<UUID, Integer>> helpers = new ArrayList<>(List.of(new HashMap<>(), new HashMap<>(), new HashMap<>()));

        private Clan(UUID id, String name, UUID leader) {
            this.id = id;
            this.name = name;
            this.leader = leader;
        }

        public UUID id() {
            return id;
        }

        public String name() {
            return name;
        }

        public UUID leader() {
            return leader;
        }

        public List<UUID> members() {
            return List.copyOf(members.keySet());
        }

        public String memberName(UUID who) {
            return members.getOrDefault(who, "?");
        }

        public boolean officer(UUID who) {
            return officers.contains(who);
        }

        /** 招待・追放ができる(リーダーか副リーダー)。 */
        public boolean staff(UUID who) {
            return leader.equals(who) || officers.contains(who);
        }

        public List<UUID> officers() {
            return List.copyOf(officers);
        }

        public int emblemShape() {
            return emblemShape;
        }

        public int emblemColor() {
            return emblemColor;
        }

        public long exp() {
            return exp;
        }

        public int level() {
            return levelOf(exp);
        }

        public int progress(Weekly w) {
            return progress[w.ordinal()];
        }

        /** 紋章の文字(Lv10 は金の縁)。 */
        public Component emblem() {
            Component glyph = Component.literal(EMBLEM_GLYPHS[emblemShape]).withStyle(EMBLEM_TINTS[emblemColor]);
            if (level() < FRAME_LEVEL) return glyph;
            return Component.literal("【").withStyle(net.minecraft.ChatFormatting.GOLD).append(glyph).append(Component.literal("】").withStyle(net.minecraft.ChatFormatting.GOLD));
        }

    }

    private final Map<UUID, Clan> clans = new LinkedHashMap<>();
    private final Map<UUID, Clan> byMember = new HashMap<>();
    /** 招待(保存しない): 誘われた人 → クラン → 切れる時刻。 */
    private final Map<UUID, Map<UUID, Long>> invites = new HashMap<>();

    public Clans() {}

    // ---- 決まり(ID だけで動く)

    @Nullable
    public Clan of(UUID member) {
        return byMember.get(member);
    }

    @Nullable
    public Clan byId(UUID id) {
        return clans.get(id);
    }

    public int count() {
        return clans.size();
    }

    /** 名前を整える(前後の空白を取る)。使えない名前は null: 長さが NAME_MIN〜NAME_MAX 文字でない、制御文字を含む。 */
    @Nullable
    public static String cleanName(String raw) {
        String name = raw == null ? "" : raw.strip();
        int n = name.codePointCount(0, name.length());
        if (n < NAME_MIN || n > NAME_MAX || name.chars().anyMatch(Character::isISOControl)) return null;
        return name;
    }

    public Result create(UUID who, String whoName, String rawName, long now) {
        if (byMember.containsKey(who)) return Result.IN_CLAN;
        String name = cleanName(rawName);
        if (name == null) return Result.BAD_NAME;
        for (Clan c : clans.values()) if (c.name.equalsIgnoreCase(name)) return Result.NAME_TAKEN;
        Clan c = new Clan(UUID.randomUUID(), name, who);
        c.created = now;
        c.week = -1;
        c.members.put(who, whoName);
        clans.put(c.id, c);
        byMember.put(who, c);
        invites.remove(who);
        setDirty();
        return Result.OK;
    }

    /** who に届いている、まだ生きている招待のクラン。 */
    public List<Clan> invitesFor(UUID who, long now) {
        Map<UUID, Long> m = invites.get(who);
        if (m == null) return List.of();
        for (Iterator<Map.Entry<UUID, Long>> it = m.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> e = it.next();
            if (e.getValue() < now || !clans.containsKey(e.getKey())) it.remove();
        }
        List<Clan> out = new ArrayList<>();
        for (UUID id : m.keySet()) out.add(clans.get(id));
        if (m.isEmpty()) invites.remove(who);
        return out;
    }

    public Result invite(UUID from, UUID to, long now) {
        Clan c = byMember.get(from);
        if (c == null) return Result.NOT_IN_CLAN;
        if (!c.staff(from)) return Result.NOT_OFFICER;
        if (from.equals(to)) return Result.SELF;
        if (c.members.size() >= MAX) return Result.FULL;
        if (byMember.containsKey(to)) return Result.TARGET_IN_CLAN;
        invites.computeIfAbsent(to, k -> new HashMap<>()).put(c.id, now + INVITE_TICKS);
        return Result.OK;
    }

    public Result accept(UUID who, String whoName, UUID clanId, long now) {
        if (byMember.containsKey(who)) return Result.IN_CLAN;
        Clan c = clans.get(clanId);
        if (c == null || invitesFor(who, now).stream().noneMatch(x -> x == c)) return Result.NO_INVITE;
        if (c.members.size() >= MAX) return Result.FULL;
        c.members.put(who, whoName);
        byMember.put(who, c);
        invites.remove(who);
        setDirty();
        return Result.OK;
    }

    public Result decline(UUID who, UUID clanId) {
        Map<UUID, Long> m = invites.get(who);
        if (m == null || m.remove(clanId) == null) return Result.NO_INVITE;
        return Result.OK;
    }

    /** 抜ける。リーダーが抜けたら、残った中で一番先に入った人がリーダー。最後の 1人が抜けるとクランは消える(倉庫が空の時だけ)。 */
    public Result leave(UUID who) {
        Clan c = byMember.get(who);
        if (c == null) return Result.NOT_IN_CLAN;
        if (c.members.size() == 1) return remove(c);
        c.members.remove(who);
        c.officers.remove(who);
        byMember.remove(who);
        if (c.leader.equals(who)) c.leader = c.members.keySet().iterator().next();
        setDirty();
        return Result.OK;
    }

    /** 追放: リーダーは誰でも、副リーダーはメンバーだけ(リーダーと副リーダーは追い出せない)。 */
    public Result kick(UUID leader, UUID target) {
        Clan c = byMember.get(leader);
        if (c == null) return Result.NOT_IN_CLAN;
        if (!c.staff(leader)) return Result.NOT_OFFICER;
        if (leader.equals(target)) return Result.SELF;
        if (c != byMember.get(target)) return Result.NOT_MEMBER;
        if (!c.leader.equals(leader) && c.staff(target)) return Result.NOT_LEADER;
        return leave(target);
    }

    /** 副リーダーにする / 外す(リーダーだけ)。 */
    public Result toggleOfficer(UUID leader, UUID target) {
        Clan c = byMember.get(leader);
        if (c == null) return Result.NOT_IN_CLAN;
        if (!c.leader.equals(leader)) return Result.NOT_LEADER;
        if (leader.equals(target)) return Result.SELF;
        if (c != byMember.get(target)) return Result.NOT_MEMBER;
        if (!c.officers.remove(target)) c.officers.add(target);
        setDirty();
        return Result.OK;
    }

    /** 紋章を決める(リーダーだけ)。 */
    public Result setEmblem(UUID leader, int shape, int color) {
        Clan c = byMember.get(leader);
        if (c == null) return Result.NOT_IN_CLAN;
        if (!c.leader.equals(leader)) return Result.NOT_LEADER;
        if (shape < 0 || shape >= EMBLEM_SHAPES || color < 0 || color >= EMBLEM_COLORS) return Result.BAD_EMBLEM;
        c.emblemShape = shape;
        c.emblemColor = color;
        setDirty();
        return Result.OK;
    }

    /** 経験値の合計からレベル(1〜MAX_LEVEL)。 */
    public static int levelOf(long exp) {
        int lv = 1;
        for (int i = 1; i < LEVEL_EXP.length; i++) if (exp >= LEVEL_EXP[i]) lv = i + 1;
        return lv;
    }

    /** クランの経験値を足す。レベルが上がったら新しいレベル、上がらなければ 0。 */
    public int addExp(UUID member, long amount) {
        Clan c = byMember.get(member);
        if (c == null || amount <= 0) return 0;
        int before = c.level();
        c.exp += amount;
        setDirty();
        return c.level() > before ? c.level() : 0;
    }

    /** 週が変わっていたら依頼の進みを消す。 */
    void rollWeek(Clan c, long nowMs) {
        long w = Math.floorDiv(nowMs, WEEK_MS);
        if (c.week == w) return;
        c.week = w;
        java.util.Arrays.fill(c.progress, 0);
        for (Map<UUID, Integer> m : c.helpers) m.clear();
        setDirty();
    }

    /** 週の依頼を進める。達成した瞬間は、貢献した人の一覧(それ以外は空)。 */
    public List<UUID> advance(UUID member, Weekly w, int n, long nowMs) {
        Clan c = byMember.get(member);
        if (c == null || n <= 0) return List.of();
        rollWeek(c, nowMs);
        int i = w.ordinal();
        if (c.progress[i] >= w.goal) return List.of();
        c.progress[i] = Math.min(w.goal, c.progress[i] + n);
        c.helpers.get(i).merge(member, n, Integer::sum);
        setDirty();
        if (c.progress[i] < w.goal) return List.of();
        List<UUID> out = new ArrayList<>();
        for (UUID id : c.helpers.get(i).keySet()) if (c.members.containsKey(id)) out.add(id);
        return out;
    }

    public Result promote(UUID leader, UUID target) {
        Clan c = byMember.get(leader);
        if (c == null) return Result.NOT_IN_CLAN;
        if (!c.leader.equals(leader)) return Result.NOT_LEADER;
        if (leader.equals(target)) return Result.SELF;
        if (c != byMember.get(target)) return Result.NOT_MEMBER;
        c.officers.remove(target);
        c.leader = target;
        setDirty();
        return Result.OK;
    }

    public Result disband(UUID leader) {
        Clan c = byMember.get(leader);
        if (c == null) return Result.NOT_IN_CLAN;
        if (!c.leader.equals(leader)) return Result.NOT_LEADER;
        return remove(c);
    }

    private Result remove(Clan c) {
        for (UUID m : c.members.keySet()) byMember.remove(m);
        clans.remove(c.id);
        setDirty();
        return Result.OK;
    }

    /** 最後に見た名前を覚える(変わった時だけ保存)。 */
    public void rename(UUID who, String name) {
        Clan c = byMember.get(who);
        if (c != null && !name.equals(c.members.put(who, name))) setDirty();
    }

    /** 廃止した共有の倉庫に残っていた物(持ち主 = その時のリーダー)。次に入った時に渡す。 */
    private final Map<UUID, List<ItemStack>> refunds = new HashMap<>();

    /** 返す物(試験用)。 */
    public List<ItemStack> refundsOf(UUID who) {
        return refunds.getOrDefault(who, List.of());
    }

    // ---- 保存

    public static Clans load(CompoundTag tag, HolderLookup.Provider registries) {
        Clans out = new Clans();
        ListTag list = tag.getList("clans", Tag.TAG_COMPOUND);
        for (int k = 0; k < list.size(); k++) {
            CompoundTag t = list.getCompound(k);
            try {
                Clan c = new Clan(t.getUUID("id"), t.getString("name"), t.getUUID("leader"));
                c.created = t.getLong("created");
                c.home = t.getString("home");
                c.emblemShape = Math.floorMod(t.getInt("emblem_shape"), EMBLEM_SHAPES);
                c.emblemColor = Math.floorMod(t.getInt("emblem_color"), EMBLEM_COLORS);
                c.exp = Math.max(0, t.getLong("exp"));
                c.week = t.contains("week") ? t.getLong("week") : -1;
                int[] prog = t.getIntArray("progress");
                for (int i = 0; i < Math.min(prog.length, c.progress.length); i++) c.progress[i] = prog[i];
                ListTag hl = t.getList("helpers", Tag.TAG_COMPOUND);
                for (int h = 0; h < hl.size(); h++) {
                    CompoundTag ht = hl.getCompound(h);
                    int q = ht.getInt("q");
                    if (q >= 0 && q < c.helpers.size()) c.helpers.get(q).put(ht.getUUID("id"), ht.getInt("n"));
                }
                ListTag forts = t.getList("forts", Tag.TAG_STRING);
                for (int f = 0; f < forts.size(); f++) c.forts.add(forts.getString(f));
                ListTag members = t.getList("members", Tag.TAG_COMPOUND);
                for (int m = 0; m < members.size(); m++) c.members.put(members.getCompound(m).getUUID("id"), members.getCompound(m).getString("name"));
                if (c.members.isEmpty()) continue;
                if (!c.members.containsKey(c.leader)) c.leader = c.members.keySet().iterator().next();
                ListTag offs = t.getList("officers", Tag.TAG_INT_ARRAY);
                for (int o = 0; o < offs.size(); o++) {
                    UUID id = net.minecraft.core.UUIDUtil.uuidFromIntArray(offs.getIntArray(o));
                    if (c.members.containsKey(id) && !id.equals(c.leader)) c.officers.add(id);
                }
                // 前の版の共有の倉庫(廃止): 残っていた物はリーダーへ返す
                if (t.contains("storage")) {
                    Storage read = Storage.SERIALIZER.read(null, t.getList("storage", Tag.TAG_COMPOUND), registries);
                    for (int slot = 0; slot < Storage.SIZE; slot++)
                        if (!read.getItem(slot).isEmpty()) out.refunds.computeIfAbsent(c.leader, x -> new ArrayList<>()).add(read.getItem(slot).copy());
                }
                out.clans.put(c.id, c);
                // 1人1クラン: 2 つ目のクランに同じ人が居たら、後の方から外す
                for (Iterator<UUID> it = c.members.keySet().iterator(); it.hasNext(); ) {
                    UUID m = it.next();
                    if (out.byMember.putIfAbsent(m, c) != null) it.remove();
                }
            } catch (RuntimeException e) {
                // 壊れたクランは読み飛ばす(他のクランを巻き込まない)
                Mmmo.LOGGER.error("クランの記録 {} 件目を読めない: {}", k, e.toString());
            }
        }
        ListTag back = tag.getList("refunds", Tag.TAG_COMPOUND);
        for (int k = 0; k < back.size(); k++) {
            CompoundTag t = back.getCompound(k);
            List<ItemStack> items = new ArrayList<>();
            ListTag it = t.getList("items", Tag.TAG_COMPOUND);
            for (int i = 0; i < it.size(); i++) {
                ItemStack s = ItemStack.parseOptional(registries, it.getCompound(i));
                if (!s.isEmpty()) items.add(s);
            }
            if (!items.isEmpty()) out.refunds.computeIfAbsent(t.getUUID("id"), x -> new ArrayList<>()).addAll(items);
        }
        if (!out.refunds.isEmpty()) out.setDirty();
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("version", VERSION);
        ListTag list = new ListTag();
        for (Clan c : clans.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", c.id);
            t.putString("name", c.name);
            t.putUUID("leader", c.leader);
            t.putLong("created", c.created);
            t.putString("home", c.home);
            t.putInt("emblem_shape", c.emblemShape);
            t.putInt("emblem_color", c.emblemColor);
            t.putLong("exp", c.exp);
            t.putLong("week", c.week);
            t.putIntArray("progress", c.progress.clone());
            ListTag offs = new ListTag();
            for (UUID o : c.officers) offs.add(net.minecraft.nbt.NbtUtils.createUUID(o));
            t.put("officers", offs);
            ListTag hl = new ListTag();
            for (int q = 0; q < c.helpers.size(); q++)
                for (Map.Entry<UUID, Integer> h : c.helpers.get(q).entrySet()) {
                    CompoundTag ht = new CompoundTag();
                    ht.putInt("q", q);
                    ht.putUUID("id", h.getKey());
                    ht.putInt("n", h.getValue());
                    hl.add(ht);
                }
            t.put("helpers", hl);
            ListTag forts = new ListTag();
            for (String f : c.forts) forts.add(net.minecraft.nbt.StringTag.valueOf(f));
            t.put("forts", forts);
            ListTag members = new ListTag();
            for (Map.Entry<UUID, String> m : c.members.entrySet()) {
                CompoundTag mt = new CompoundTag();
                mt.putUUID("id", m.getKey());
                mt.putString("name", m.getValue());
                members.add(mt);
            }
            t.put("members", members);
            list.add(t);
        }
        tag.put("clans", list);
        ListTag back = new ListTag();
        refunds.forEach((who, items) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", who);
            ListTag it = new ListTag();
            for (ItemStack s : items) if (!s.isEmpty()) it.add(s.save(registries));
            t.put("items", it);
            back.add(t);
        });
        tag.put("refunds", back);
        return tag;
    }

    // ---- 実体との橋渡し

    public static Clans get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Clans::new, Clans::load, null), NAME);
    }

    /** 合図の受け口。結果を本人へ知らせ、関わった全員へ送り直す。target は相手のプレイヤー(承諾・拒否ではクランの ID)。 */
    public static Result act(ServerPlayer p, int kind, UUID target, String name) {
        MinecraftServer server = p.server;
        Clans clans = get(server);
        long now = server.overworld().getGameTime();
        UUID me = p.getUUID();
        String myName = p.getGameProfile().getName();
        Clan before = clans.of(me);
        Set<UUID> touched = new LinkedHashSet<>();
        touched.add(me);
        if (before != null) touched.addAll(before.members());
        String shown = before != null ? before.name() : "";
        String targetName = before != null ? before.memberName(target) : "?";
        Result r;
        String done;
        switch (kind) {
            case ClanActionPayload.CREATE -> {
                // 作るのに 3000 ヴェル(依頼者の指示 2026-11-23)。作れた時だけ払う
                if (com.mmmo.economy.Money.get(p) < CREATE_COST && !p.getAbilities().instabuild) r = Result.NO_MONEY;
                else {
                    r = clans.create(me, myName, name, now);
                    if (r == Result.OK && !p.getAbilities().instabuild) com.mmmo.economy.Money.spend(p, CREATE_COST);
                    if (r == Result.OK) com.mmmo.title.Titles.add(p, com.mmmo.title.Titles.CLAN, 1);   // 称号(2026-11-25)
                }
                done = "create";
            }
            case ClanActionPayload.OFFICER -> {
                r = clans.toggleOfficer(me, target);
                done = before != null && before.officer(target) ? "officer_off" : "officer_on";
            }
            case ClanActionPayload.EMBLEM -> {
                String[] parts = name.split(",");
                int shape = -1, color = -1;
                try {
                    shape = Integer.parseInt(parts[0].trim());
                    color = Integer.parseInt(parts[1].trim());
                } catch (RuntimeException ignored) {
                }
                r = clans.setEmblem(me, shape, color);
                done = "emblem";
            }
            case ClanActionPayload.INVITE -> {
                ServerPlayer t = Parties.find(server, target);
                r = t == null ? Result.NO_TARGET : clans.invite(me, target, now);
                if (t != null) targetName = t.getGameProfile().getName();
                touched.add(target);
                done = "invite";
            }
            case ClanActionPayload.ACCEPT -> {
                r = clans.accept(me, myName, target, now);
                done = "accept";
            }
            case ClanActionPayload.DECLINE -> {
                r = clans.decline(me, target);
                done = "decline";
            }
            case ClanActionPayload.LEAVE -> {
                r = clans.leave(me);
                done = "leave";
            }
            case ClanActionPayload.KICK -> {
                r = clans.kick(me, target);
                done = "kick";
            }
            case ClanActionPayload.DISBAND -> {
                r = clans.disband(me);
                done = "disband";
            }
            case ClanActionPayload.PROMOTE -> {
                r = clans.promote(me, target);
                done = "promote";
            }
            default -> {
                return Result.NO_TARGET;
            }
        }
        Clan after = clans.of(me);
        if (after != null) {
            touched.addAll(after.members());
            shown = after.name();
        }
        if (r != Result.OK) {
            p.sendSystemMessage(Component.translatable("clan.mmmo.fail." + r.name().toLowerCase(Locale.ROOT)));
        } else {
            Component text = Component.translatable("clan.mmmo." + done, myName, targetName, shown);
            for (UUID id : touched) {
                ServerPlayer t = Parties.find(server, id);
                if (t == null) continue;
                t.sendSystemMessage(text);
            }
        }
        sync(server, touched);
        if (r == Result.OK) for (UUID id : touched) {
            ServerPlayer t = Parties.find(server, id);
            if (t != null) t.refreshDisplayName();   // 名札の紋章
        }
        return r;
    }

    /** 本人へ送る状態。 */
    public static ClanStatePayload state(MinecraftServer server, UUID who) {
        Clans clans = get(server);
        Clan c = clans.of(who);
        List<ClanStatePayload.Member> members = new ArrayList<>();
        if (c != null) {
            for (UUID id : c.members()) {
                ServerPlayer m = Parties.find(server, id);
                members.add(new ClanStatePayload.Member(id, c.memberName(id), m != null && !m.hasDisconnected()));
            }
        }
        List<ClanStatePayload.Invite> invites = new ArrayList<>();
        for (Clan inv : clans.invitesFor(who, server.overworld().getGameTime())) invites.add(new ClanStatePayload.Invite(inv.id(), inv.name()));
        if (c != null) clans.rollWeek(c, System.currentTimeMillis());
        int[] prog = new int[Weekly.values().length];
        if (c != null) for (Weekly w : Weekly.values()) prog[w.ordinal()] = c.progress(w);
        return new ClanStatePayload(c == null ? "" : c.name(), c == null ? PartyStatePayload.NONE : c.leader(), List.copyOf(members), List.copyOf(invites),
                c == null ? List.of() : c.officers(), c == null ? 0 : c.emblemShape(), c == null ? 0 : c.emblemColor(), c == null ? 0 : c.exp(), prog);
    }

    public static void sync(MinecraftServer server, Collection<UUID> who) {
        for (UUID id : who) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null && p.connection != null) PacketDistributor.sendToPlayer(p, state(server, id));
        }
    }

    // ---- 活動(クランの経験値と週の依頼)と特典

    /** クランの経験値を足し、レベルが上がったらクランの全員へ知らせて送り直す。 */
    public static void gain(ServerPlayer p, long amount) {
        Clans clans = get(p.server);
        Clan c = clans.of(p.getUUID());
        if (c == null) return;
        int up = clans.addExp(p.getUUID(), amount);
        if (up > 0) for (UUID id : c.members()) {
            ServerPlayer t = Parties.find(p.server, id);
            if (t != null) {
                t.sendSystemMessage(Component.translatable("clan.mmmo.level_up", c.name(), up));
                if (up == FRAME_LEVEL) t.refreshDisplayName();
            }
        }
        if (up > 0) sync(p.server, c.members());
    }

    /** 週の依頼を進める。達成したらクランの経験値と、貢献した人へヴェル(今のレベルの 1 レベル分の稼ぎ。私の判断)。 */
    public static void advance(ServerPlayer p, Weekly w, int n) {
        Clans clans = get(p.server);
        Clan c = clans.of(p.getUUID());
        if (c == null) return;
        List<UUID> done = clans.advance(p.getUUID(), w, n, System.currentTimeMillis());
        if (!done.isEmpty()) {
            for (UUID id : c.members()) {
                ServerPlayer t = Parties.find(p.server, id);
                if (t == null) continue;
                t.sendSystemMessage(Component.translatable("clan.mmmo.weekly_done", Component.translatable("clan.mmmo.weekly." + w.name().toLowerCase(Locale.ROOT))));
                if (done.contains(id)) {
                    long vel = weeklyVel(t);
                    com.mmmo.economy.Money.add(t, vel);
                    t.sendSystemMessage(Component.translatable("clan.mmmo.weekly_vel", vel));
                }
            }
            gain(p, EXP_WEEKLY);
        }
        sync(p.server, c.members());
    }

    public static long weeklyVel(ServerPlayer p) {
        int lv = com.mmmo.playerclass.Progression.get(p).level();
        return Math.max(1L, Math.round(com.mmmo.core.balance.Baseline.levelIncome(com.mmmo.core.balance.Baseline.data(), lv)));
    }

    /** 敵を倒した(mob/MmmoMob.reward)。 */
    public static void onKill(ServerPlayer p, com.mmmo.core.balance.MobRole role) {
        if (get(p.server).of(p.getUUID()) == null) return;
        gain(p, switch (role) {
            case BOSS -> EXP_BOSS;
            case ELITE -> EXP_ELITE;
            default -> EXP_NORMAL;
        });
        advance(p, Weekly.KILLS, 1);
    }

    public static void onQuest(ServerPlayer p) {
        gain(p, EXP_QUEST);
    }

    public static void onGather(ServerPlayer p) {
        if (get(p.server).of(p.getUUID()) == null) return;
        advance(p, Weekly.GATHERS, 1);
    }

    public static void onDungeon(ServerPlayer p) {
        if (get(p.server).of(p.getUUID()) == null) return;
        gain(p, EXP_DUNGEON);
        advance(p, Weekly.DUNGEONS, 1);
    }

    public static void onRaid(ServerPlayer p) {
        gain(p, EXP_RAID);
    }

    /** そのプレイヤーのクランのレベル(入っていなければ 0)。 */
    public static int level(ServerPlayer p) {
        Clan c = get(p.server).of(p.getUUID());
        return c == null ? 0 : c.level();
    }

    /** 特典: 敵の経験値・ヴェル・落とし物の倍(1 + 2% × レベル)。 */
    public static double perkScale(ServerPlayer p) {
        return 1.0 + PERK_STEP * level(p);
    }

    /** 特典 Lv8: 死んで失うヴェルの倍。 */
    public static double deathVelScale(ServerPlayer p) {
        return level(p) >= DEATH_LEVEL ? DEATH_VEL : 1.0;
    }

    /** 特典 Lv5: 同じクランの仲間が近くに居ると与える傷 +5%。 */
    @SubscribeEvent
    public static void onOutgoing(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getEntity() instanceof net.minecraft.world.entity.player.Player) return;
        if (allyNear(p)) com.mmmo.combat.DamageSum.out(event.getEntity(), event.getSource(), ALLY_DAMAGE);   // 足し算(2026-11-25)
    }

    public static boolean allyNear(ServerPlayer p) {
        Clan c = get(p.server).of(p.getUUID());
        if (c == null || c.level() < ALLY_LEVEL) return false;
        for (UUID id : c.members()) {
            if (id.equals(p.getUUID())) continue;
            ServerPlayer t = Parties.find(p.server, id);
            if (t != null && t.level() == p.level() && t.isAlive() && t.distanceToSqr(p) <= ALLY_R * ALLY_R) return true;
        }
        return false;
    }

    /** 名札の紋章(名前の前)。 */
    @SubscribeEvent
    public static void onNameFormat(PlayerEvent.NameFormat event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Clan c = get(p.server).of(p.getUUID());
        if (c != null) event.setDisplayname(c.emblem().copy().append(" ").append(event.getDisplayname()));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Clans clans = get(p.server);
        clans.rename(p.getUUID(), p.getGameProfile().getName());
        Clan c = clans.of(p.getUUID());
        sync(p.server, c == null ? List.of(p.getUUID()) : c.members());
        // 廃止した共有の倉庫に残っていた物を返す(持ち物か、本人だけが拾える足元へ)
        List<ItemStack> back = clans.refunds.remove(p.getUUID());
        if (back != null) {
            clans.setDirty();
            for (ItemStack s : back) {
                ItemStack give = s.copy();
                if (!p.getInventory().add(give) && !give.isEmpty()) {
                    net.minecraft.world.entity.item.ItemEntity e = p.drop(give, false);
                    if (e != null) e.setTarget(p.getUUID());
                }
            }
            p.sendSystemMessage(Component.translatable("clan.mmmo.storage_refund", back.size()));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Clan c = get(p.server).of(p.getUUID());
        if (c != null && c.members().size() > 1) {
            List<UUID> members = c.members();
            com.mmmo.core.Scheduler.later(p.serverLevel(), 1, () -> sync(p.server, members));
        }
    }
}
