package com.mmmo.skill;

import com.mmmo.core.registry.ModAttachments;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.JobDef;
import com.mmmo.playerclass.JobDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * スキル編集(依頼者の指示 2026-11-13): 枠に、覚えたスキルのどれを入れるかを選ぶ・外す・覚えたスキルを忘れる。
 * 2026-11-22(依頼者の指示): 固有スキルも付け外しできる(4 つの枠が全部空いた枠。固有スキルは忘れられない)。
 * 画面はメニューのスキルの頁(client/ui/menu/MenuScreen)、合図は SkillEditPayload、状態は SkillLoadoutPayload。判定はここ(サーバー)。
 * デザリアの能力で得たスキルは忘れられない(外すのはできる)。忘れたスキルは本でまた覚えられる。
 */
public final class SkillLoadout {

    /** 合図の種類: 枠に入れる・枠を空ける・忘れる。 */
    public static final int EQUIP = 0, CLEAR = 1, FORGET = 2;

    public enum Result { OK, UNKNOWN, NOT_LEARNED, BAD_SLOT, LOCKED }

    private SkillLoadout() {}

    /** 空いた枠(付け外しできる枠)の数(純関数)。固有スキルも付け外しできるので、枠の全部(2026-11-22)。 */
    public static int free(ClassDef c, JobDef job) {
        return JobDef.SLOTS;
    }

    /** 枠の並びを空いた枠の数に揃えた物(足りない分は空き。純関数)。 */
    public static List<String> padded(List<String> equipped, int free) {
        List<String> out = new ArrayList<>();
        for (int k = 0; k < free; k++) out.add(k < equipped.size() ? equipped.get(k) : "");
        return out;
    }

    /**
     * 空いた枠の k 番目にスキルを入れた並び(純関数)。もう別の空いた枠に入っていれば、入れ替える(元の枠には k 番目にあった物が入る)。
     * 空いた枠に入らない後ろの物はそのまま残す(覚えた時の並び)。
     */
    public static List<String> equip(List<String> equipped, int free, String skill, int k) {
        List<String> head = padded(equipped, free);
        List<String> tail = equipped.size() > free ? new ArrayList<>(equipped.subList(free, equipped.size())) : new ArrayList<>();
        int was = head.indexOf(skill);
        String old = head.get(k);
        head.set(k, skill);
        if (was >= 0 && was != k) head.set(was, old);
        else if (was < 0 && !old.isEmpty()) tail.add(0, old);
        tail.remove(skill);
        head.addAll(tail);
        return head;
    }

    /** 空いた枠の k 番目を空けた並び(外した物は後ろへ。純関数)。 */
    public static List<String> clear(List<String> equipped, int free, int k) {
        List<String> head = padded(equipped, free);
        List<String> tail = equipped.size() > free ? new ArrayList<>(equipped.subList(free, equipped.size())) : new ArrayList<>();
        String old = head.get(k);
        head.set(k, "");
        if (!old.isEmpty()) tail.add(0, old);
        head.addAll(tail);
        return head;
    }

    /** デザリアの能力で得たスキル(忘れられない)。 */
    public static Set<String> locked(ServerPlayer p) {
        Set<String> out = new LinkedHashSet<>();
        if (com.mmmo.skillboard.Keystones.has(p, com.mmmo.skillboard.Keystones.BEAST)) out.add(com.mmmo.skillboard.Keystones.BEAST_SKILL);   // 獣の血の獣化(盤を振り直すまで忘れられない)
        if (!com.mmmo.desaria.Desarias.ACTIVE_SKILLS) return out;
        for (String id : com.mmmo.desaria.Desarias.get(p).parts()) {
            com.mmmo.desaria.PartDef part = com.mmmo.desaria.Desarias.part(id);
            if (part != null && !part.skill().isEmpty()) out.add(part.skill());
        }
        return out;
    }

    /** 合図を受ける。 */
    public static Result act(ServerPlayer p, int kind, String skill, int slot) {
        PlayerRpg r = Progression.get(p);
        ClassDef c = ClassDefs.of(r.classId());
        JobDef job = JobDefs.of(r.job());
        int free = free(c, job);
        Result res;
        PlayerRpg next = r;
        switch (kind) {
            case EQUIP -> {
                if (SkillDefs.of(skill) == null) res = Result.UNKNOWN;
                else if (!r.available().contains(skill)) res = Result.NOT_LEARNED;
                else if (slot < 0 || slot >= free) res = Result.BAD_SLOT;
                else {
                    next = r.withEquipped(equip(r.equipped(), free, skill, slot));
                    res = Result.OK;
                }
            }
            case CLEAR -> {
                if (slot < 0 || slot >= free) res = Result.BAD_SLOT;
                else {
                    next = r.withEquipped(clear(r.equipped(), free, slot));
                    res = Result.OK;
                }
            }
            case FORGET -> {
                if (!r.learned().contains(skill)) res = Result.NOT_LEARNED;
                else if (locked(p).contains(skill)) res = Result.LOCKED;
                else {
                    next = r.withoutLearned(skill);
                    res = Result.OK;
                }
            }
            default -> res = Result.UNKNOWN;
        }
        if (res == Result.OK) {
            p.setData(ModAttachments.PLAYER_RPG, next);
            SkillRunner.sync(p);
            sync(p);
            if (kind == FORGET) p.displayClientMessage(Component.translatable("mmmo.skill_edit.forgot", Component.translatable("skill.mmmo." + skill)), true);
        } else {
            // 獣化(スキルボードの獣の血)は、デザリアの能力の文でなく専用の文(2026-12-09: デザリアを止めた後も「デザリアの能力のスキルは忘れられない」と出ていた)
            boolean beast = res == Result.LOCKED && com.mmmo.skillboard.Keystones.BEAST_SKILL.equals(skill);
            p.displayClientMessage(Component.translatable(beast ? "mmmo.skill_edit.locked_beast" : "mmmo.skill_edit." + res.name().toLowerCase(java.util.Locale.ROOT)), true);
        }
        return res;
    }

    /** 本人へ今の割り当てを送る。 */
    public static void sync(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, payload(p));
    }

    public static SkillLoadoutPayload payload(ServerPlayer p) {
        PlayerRpg r = Progression.get(p);
        ClassDef c = ClassDefs.of(r.classId());
        JobDef job = JobDefs.of(r.job());
        int free = free(c, job);
        return new SkillLoadoutPayload(JobDef.fixed(c, job), padded(r.equipped(), free), r.learned(), List.copyOf(locked(p)));
    }
}
