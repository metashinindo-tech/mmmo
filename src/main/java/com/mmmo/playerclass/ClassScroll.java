package com.mmmo.playerclass;

import com.mmmo.core.balance.Baseline;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.core.registry.ModItems;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * 転職の巻物(依頼者の決定 2026-11-24)。どこでも使うと基本クラスを選ぶ画面が開き(client/ui/ClassScrollScreen)、決めると巻物が 1 枚消えて:
 * 基本クラスが変わる(上級職は外れる)・レベルが LEVEL_DOWN 下がる(Lv1 より下にはならない)・振った点は全部戻る(無料。振り直しの回数に数えない)・
 * スキルブックで覚えたスキルは残る。入手はレイドのボスの報酬の時に DROP_CHANCE(1%)。
 */
public final class ClassScroll {

    public static final int LEVEL_DOWN = 5;
    public static final double DROP_CHANCE = 0.01;
    /** 選べるクラスの並び(画面の順)。 */
    public static final List<String> CLASSES = List.of(ClassDefs.KNIGHT, ClassDefs.WARRIOR, ClassDefs.ARCHER, ClassDefs.ASSASSIN, ClassDefs.MAGE, ClassDefs.SUMMONER);

    public enum Result { OK, NO_CLASS, SAME, UNKNOWN, NO_SCROLL, BUSY }

    private ClassScroll() {}

    /** 下がった後のレベル。 */
    public static int levelAfter(int level) {
        return Math.max(1, level - LEVEL_DOWN);
    }

    /** 転職する(合図 ClassScrollPayload から)。 */
    public static Result change(ServerPlayer p, String classId) {
        PlayerRpg r = Progression.get(p);
        if (!r.hasClass()) return tell(p, Result.NO_CLASS);
        if (!CLASSES.contains(classId) || !ClassDefs.exists(classId)) return tell(p, Result.UNKNOWN);
        if (classId.equals(r.classId())) return tell(p, Result.SAME);
        if (!p.isAlive() || com.mmmo.party.Downed.is(p)) return tell(p, Result.BUSY);
        ItemStack scroll = find(p);
        if (scroll.isEmpty()) return tell(p, Result.NO_SCROLL);
        if (!p.getAbilities().instabuild) scroll.shrink(1);
        // 振った点を戻す(無料・回数に数えない)→ レベルを下げる → クラスを変える(上級職は外れる。初期の武器・防具・盾を渡す)
        PlayerRpg after = r.withoutStats(false);
        int level = levelAfter(after.level());
        long need = Baseline.expToNext(Baseline.data(), level);
        after = after.with(level, need > 0 ? Math.min(after.exp(), need - 1) : 0L);
        p.setData(ModAttachments.PLAYER_RPG, after);
        Progression.assignClass(p, classId);
        // スキルボードを新しいクラスの出発点だけに戻し、払った石と点を返す(前は入り直すまで前のクラスのマスが残った。2026-12-08)
        com.mmmo.skillboard.SkillBoard.ensure(p);
        com.mmmo.skillboard.SkillBoard.clear(p);
        // 新しいクラスで使えないスキル(召喚士だけの物など)は枠から外す(覚えた記録は残す。2026-11-25)
        PlayerRpg cur = Progression.get(p);
        java.util.List<String> eq = new java.util.ArrayList<>(cur.equipped());
        eq.replaceAll(id -> com.mmmo.skill.SkillOwners.allowed(classId, id) && com.mmmo.skill.SkillOwners.allowedJob(cur.job(), id) ? id : "");
        if (!eq.equals(cur.equipped()))
            p.setData(ModAttachments.PLAYER_RPG, new PlayerRpg(PlayerRpg.VERSION, cur.classId(), cur.level(), cur.exp(), cur.stats(), cur.respecs(), cur.job(), cur.learned(), List.copyOf(eq)));
        com.mmmo.skill.SkillRunner.sync(p);
        com.mmmo.title.Titles.add(p, com.mmmo.title.Titles.CLASS_CHANGE, 1);   // 称号(2026-11-25)
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 0.7F);
        p.sendSystemMessage(Component.translatable("mmmo.class_scroll.done", Component.translatable("class.mmmo." + classId), level));
        return Result.OK;
    }

    /** 持っている巻物(利き手 → 持ち物の順)。無ければ空。 */
    private static ItemStack find(ServerPlayer p) {
        if (p.getMainHandItem().is(ModItems.CLASS_SCROLL.get())) return p.getMainHandItem();
        if (p.getOffhandItem().is(ModItems.CLASS_SCROLL.get())) return p.getOffhandItem();
        for (ItemStack s : p.getInventory().items) if (s.is(ModItems.CLASS_SCROLL.get())) return s;
        return ItemStack.EMPTY;
    }

    private static Result tell(ServerPlayer p, Result r) {
        if (r != Result.OK) p.displayClientMessage(Component.translatable("mmmo.class_scroll." + r.name().toLowerCase(java.util.Locale.ROOT)), true);
        return r;
    }

    /** レイドのボスの報酬の時(world/Raids.reward): DROP_CHANCE で巻物を 1 枚。渡したら true。 */
    public static boolean rollRaidDrop(ServerPlayer p) {
        if (p.getRandom().nextDouble() >= DROP_CHANCE) return false;
        ItemStack s = new ItemStack(ModItems.CLASS_SCROLL.get());
        if (!p.getInventory().add(s)) p.drop(s, false);
        p.sendSystemMessage(Component.translatable("mmmo.class_scroll.dropped"));
        return true;
    }
}
