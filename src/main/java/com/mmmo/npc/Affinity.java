package com.mmmo.npc;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.core.balance.MobRole;
import com.mmmo.core.data.RpgJsonLoader;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.guild.GuildBoardDef;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * NPC との親交(指示書「NPC との親交」、依頼者の決定 2026-11-14)。名前のある NPC の全員。
 * 上げ方: 贈り物(1 日 1 回。しゃがんで品を持って話しかける)・会話(その日に初めて話す)・その人の依頼を終える。
 * 見返り: 段が上がるとお返しの品、仲の良い(FRIEND 以上の)NPC の数でデザリアの進化のリソースが増える、FRIEND 以上で話すと確率で頼まれ事(その人の専用の依頼)。
 * 割引は無い(依頼者の決定)。数値は私の判断の初期値。
 */
public final class Affinity {

    public static final RpgJsonLoader<AffinityDef> LOADER = new RpgJsonLoader<>("affinity", AffinityDef.CODEC, Map.of());

    /** 段(他人・顔見知り・友人・親友・心の友)に要る好感度。 */
    public static final int[] STAGES = {0, 50, 150, 350, 700};
    public static final int MAX_POINTS = 1000, FRIEND = 2;
    public static final int TALK = 5, LOVED = 40, LIKED = 20, NEUTRAL = 8, DISLIKED = -15, QUEST = 30, FAVOR = 50;
    /** 頼まれ事を尋ねる確率(FRIEND 以上で、その日に初めて話した時)と、同時に受けられる数。 */
    public static final double FAVOR_CHANCE = 0.25;
    public static final int FAVOR_MAX = 3;
    /** 頼まれ事の報酬 = 雑魚 1 体 × 数 × これ(ギルドの依頼の 1.5 倍)。 */
    public static final double FAVOR_EXP = 0.25, FAVOR_VEL = 1.5;
    /** デザリアの進化のリソース: 仲の良い NPC がこの数ごとに +1。 */
    public static final int FRIENDS_PER_BUDGET = 5;
    /** 頼まれ事の中身を取る掲示板と、その掲示板の地域の目印の NPC(一番近い目印の掲示板を使う)。 */
    public static final Map<String, String> BOARDS = Map.of("riefe", "rina", "elda", "yunis");

    private Affinity() {}

    public static AffinityLog log(Player p) {
        return p.getData(ModAttachments.AFFINITY);
    }

    private static void save(ServerPlayer p, AffinityLog l) {
        p.setData(ModAttachments.AFFINITY, l);
    }

    public static long today(ServerPlayer p) {
        return p.server.overworld().getDayTime() / 24000L;
    }

    public static int stage(int points) {
        int s = 0;
        for (int k = 0; k < STAGES.length; k++) if (points >= STAGES[k]) s = k;
        return s;
    }

    public static int stage(Player p, String npc) {
        return stage(log(p).of(npc).points());
    }

    /** 仲の良い(FRIEND 以上の)NPC の数。 */
    public static int friends(Player p) {
        int n = 0;
        for (AffinityLog.Entry e : log(p).npcs().values()) if (stage(e.points()) >= FRIEND) n++;
        return n;
    }

    /** デザリアの進化で増えるリソース。 */
    public static int desariaBonus(Player p) {
        return friends(p) / FRIENDS_PER_BUDGET;
    }

    private static boolean known(String npc) {
        return NpcDefs.LOADER.get(Mmmo.id(npc)) != null;
    }

    /** 好感度を足す(段が上がればお返し)。 */
    public static void add(ServerPlayer p, String npc, int n) {
        if (n == 0 || !known(npc)) return;
        AffinityLog l = log(p);
        AffinityLog.Entry e = l.of(npc);
        int before = stage(e.points()), pts = Math.max(0, Math.min(MAX_POINTS, e.points() + n));
        save(p, l.with(npc, e.withPoints(pts)));
        int after = stage(pts);
        if (after > before) {
            p.sendSystemMessage(Component.translatable("mmmo.affinity.stage_up", Component.translatable(NpcDef.nameKey(npc)), Component.translatable("mmmo.affinity.stage." + after)));
            giveReturn(p, npc, after);
        }
    }

    private static void giveReturn(ServerPlayer p, String npc, int stage) {
        AffinityDef d = LOADER.get(Mmmo.id(npc));
        if (d == null || d.returns().isEmpty()) return;
        AffinityDef.Gift g = d.returns().get(Math.min(stage - 1, d.returns().size() - 1));
        ItemStack s = new ItemStack(BuiltInRegistries.ITEM.get(g.item()), g.count());
        if (s.isEmpty()) return;
        p.sendSystemMessage(Component.translatable("mmmo.affinity.return", Component.translatable(NpcDef.nameKey(npc)), s.getHoverName(), s.getCount()));
        com.mmmo.house.Mail.give(p, s);
    }

    // ---- 会話

    /** 話しかけた時(DialogueRunner.start から)。その日に初めてなら上げ、頼まれ事の報告と、確率で新しい頼まれ事。 */
    public static void onTalk(ServerPlayer p, String npc) {
        if (!known(npc)) return;
        long day = today(p);
        AffinityLog.Entry e = log(p).of(npc);
        // 頼まれ事の報告
        if (e.favor().isPresent() && progress(p, e.favor().get()) >= e.favor().get().count()) finishFavor(p, npc, e.favor().get());
        e = log(p).of(npc);
        if (e.talked() != day) {
            save(p, log(p).with(npc, e.withTalked(day)));
            add(p, npc, TALK);
            e = log(p).of(npc);
            if (stage(e.points()) >= FRIEND && e.favor().isEmpty() && e.asked() != day) {
                save(p, log(p).with(npc, e.withAsked(day)));
                if (p.getRandom().nextDouble() < FAVOR_CHANCE) offerFavor(p, npc);
            }
        }
        p.displayClientMessage(Component.translatable("mmmo.affinity.bar", Component.translatable(NpcDef.nameKey(npc)),
                Component.translatable("mmmo.affinity.stage." + stage(p, npc)), log(p).of(npc).points()), true);
    }

    // ---- 贈り物

    public enum Gift { LOVED, LIKED, NEUTRAL, DISLIKED, ALREADY, NONE }

    public static Gift kind(String npc, Item item) {
        AffinityDef d = LOADER.get(Mmmo.id(npc));
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        if (d == null) return Gift.NEUTRAL;
        if (d.loved().contains(id)) return Gift.LOVED;
        if (d.liked().contains(id)) return Gift.LIKED;
        if (d.disliked().contains(id)) return Gift.DISLIKED;
        return Gift.NEUTRAL;
    }

    /** 手に持った品を 1 つ贈る(1 日 1 回)。 */
    public static Gift gift(ServerPlayer p, String npc) {
        ItemStack held = p.getMainHandItem();
        if (held.isEmpty() || !known(npc)) return Gift.NONE;
        long day = today(p);
        AffinityLog.Entry e = log(p).of(npc);
        if (e.gifted() == day) {
            p.displayClientMessage(Component.translatable("mmmo.affinity.gift_already", Component.translatable(NpcDef.nameKey(npc))), true);
            return Gift.ALREADY;
        }
        Gift k = kind(npc, held.getItem());
        ItemStack given = held.copyWithCount(1);
        if (!p.getAbilities().instabuild) held.shrink(1);
        save(p, log(p).with(npc, e.withGifted(day)));
        add(p, npc, switch (k) {
            case LOVED -> LOVED;
            case LIKED -> LIKED;
            case DISLIKED -> DISLIKED;
            default -> NEUTRAL;
        });
        p.sendSystemMessage(Component.translatable("mmmo.affinity.gift." + k.name().toLowerCase(), Component.translatable(NpcDef.nameKey(npc)), given.getHoverName()));
        p.level().playSound(null, p.blockPosition(), k == Gift.DISLIKED ? SoundEvents.VILLAGER_NO : SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.7F, 1.2F);
        return k;
    }

    // ---- 頼まれ事

    /** その NPC の地域の掲示板(一番近い目印の NPC の掲示板)。 */
    @Nullable
    static String board(String npc) {
        NpcDef me = NpcDefs.LOADER.get(Mmmo.id(npc));
        if (me == null) return null;
        String best = null;
        double bd = Double.MAX_VALUE;
        for (Map.Entry<String, String> b : BOARDS.entrySet()) {
            NpcDef a = NpcDefs.LOADER.get(Mmmo.id(b.getValue()));
            if (a == null) continue;
            double d = Math.hypot(a.x() - me.x(), a.z() - me.z());
            if (d < bd) {
                bd = d;
                best = b.getKey();
            }
        }
        return best;
    }

    /** 頼まれ事を出す(その地域の掲示板の討伐・納品の型から、受けた人のランクに関わらず選ぶ)。出せたら true。 */
    public static boolean offerFavor(ServerPlayer p, String npc) {
        long active = log(p).npcs().values().stream().filter(x -> x.favor().isPresent()).count();
        if (active >= FAVOR_MAX) return false;
        String board = board(npc);
        GuildBoardDef def = board == null ? null : com.mmmo.guild.Guild.LOADER.get(Mmmo.id(board));
        if (def == null) return false;
        List<GuildBoardDef.Template> pool = new ArrayList<>();
        for (GuildBoardDef.Template t : def.requests()) if (GuildBoardDef.KILL.equals(t.type()) || GuildBoardDef.DELIVER.equals(t.type())) pool.add(t);   // 採集・探索(2026-11-24)は頼まれ事に出さない
        if (pool.isEmpty()) return false;
        RandomSource r = p.getRandom();
        GuildBoardDef.Template t = pool.get(r.nextInt(pool.size()));
        int n = t.countMin() + r.nextInt(Math.max(1, t.countMax() - t.countMin() + 1));
        AffinityLog.Favor f = new AffinityLog.Favor(t.type(), t.target(), n, t.level(), 0);
        save(p, log(p).with(npc, log(p).of(npc).withFavor(Optional.of(f))));
        p.sendSystemMessage(Component.translatable("mmmo.affinity.favor_offer", Component.translatable(NpcDef.nameKey(npc)), what(f)));
        return true;
    }

    static Component what(AffinityLog.Favor f) {
        Component target = GuildBoardDef.DELIVER.equals(f.type()) ? new ItemStack(BuiltInRegistries.ITEM.get(f.target())).getHoverName() : BuiltInRegistries.ENTITY_TYPE.get(f.target()).getDescription();
        return Component.translatable("mmmo.guild.type." + f.type(), target, f.count());
    }

    public static int progress(ServerPlayer p, AffinityLog.Favor f) {
        if (GuildBoardDef.DELIVER.equals(f.type())) return Math.min(f.count(), p.getInventory().countItem(BuiltInRegistries.ITEM.get(f.target())));
        return f.progress();
    }

    private static void finishFavor(ServerPlayer p, String npc, AffinityLog.Favor f) {
        if (GuildBoardDef.DELIVER.equals(f.type())) {
            Item item = BuiltInRegistries.ITEM.get(f.target());
            int left = f.count();
            for (ItemStack s : p.getInventory().items) {
                if (left <= 0) break;
                if (s.is(item)) {
                    int k = Math.min(left, s.getCount());
                    s.shrink(k);
                    left -= k;
                }
            }
        }
        save(p, log(p).with(npc, log(p).of(npc).withFavor(Optional.empty())));
        long exp = Math.round(Baseline.mobExp(MobRole.MINION, f.level()) * f.count() * FAVOR_EXP);
        long vel = Math.round(Baseline.mobVel(Baseline.data(), MobRole.MINION, f.level()) * f.count() * FAVOR_VEL);
        Progression.addExp(p, exp);
        com.mmmo.economy.Money.add(p, vel);
        p.sendSystemMessage(Component.translatable("mmmo.affinity.favor_done", Component.translatable(NpcDef.nameKey(npc)), exp, vel));
        add(p, npc, FAVOR);
    }

    /** 倒した(頼まれ事の討伐を数える。MmmoMob.reward から)。 */
    public static void onKill(ServerPlayer p, ResourceLocation mob) {
        AffinityLog l = log(p);
        AffinityLog next = l;
        for (Map.Entry<String, AffinityLog.Entry> en : l.npcs().entrySet()) {
            Optional<AffinityLog.Favor> f = en.getValue().favor();
            if (f.isEmpty() || !GuildBoardDef.KILL.equals(f.get().type()) || !f.get().target().equals(mob) || f.get().progress() >= f.get().count()) continue;
            AffinityLog.Favor nf = f.get().plus(1);
            next = next.with(en.getKey(), en.getValue().withFavor(Optional.of(nf)));
            p.displayClientMessage(nf.progress() >= nf.count()
                    ? Component.translatable("mmmo.affinity.favor_ready", Component.translatable(NpcDef.nameKey(en.getKey())))
                    : Component.translatable("mmmo.guild.progress", nf.progress(), nf.count()), true);
        }
        if (next != l) save(p, next);
    }
}
