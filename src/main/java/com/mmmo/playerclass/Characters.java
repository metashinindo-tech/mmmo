package com.mmmo.playerclass;

import com.mmmo.Mmmo;
import com.mmmo.core.registry.ModAttachments;
import com.mmmo.desaria.DesariaData;
import com.mmmo.desaria.Desarias;
import com.mmmo.passive.PassiveLog;
import com.mmmo.passive.Passives;
import com.mmmo.skill.SkillRunner;
import com.mmmo.skill.SkillState;
import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * キャラの枠(依頼者の決定 2026-11-29)。枠は MAX(2)。2 つ目の枠は、最初の町に隠れている人(ユラ)に初めて話しかけると開く。
 * キャラごとに分けるのは、レベルとジョブ(PlayerRpg: クラス・上級職・レベル・経験値・振った点・振り直しの回数・覚えたスキルと枠)・パッシブ(PassiveLog)・
 * デザリア(DesariaData)・必殺ゲージ(SkillState。私の判断)。ほかは全部共有(持ち物・倉庫・お金・依頼の進み・図鑑など)。
 * 替わる時は、今のキャラの保存しない状態(召喚・罠・刃・デザリアの顕現など)をログアウトと同じに片付けてから、今の中身を枠へしまい、もう一方を出す。
 * 新しい枠はクラス無しから始まり、最初のクラス選び(ギルドのリナ)をそのまま使う。
 */
public final class Characters {

    /** 枠の数。 */
    public static final int MAX = 2;

    private Characters() {}

    public static CharacterSlots get(ServerPlayer p) {
        return p.getData(ModAttachments.CHARACTERS);
    }

    public static boolean open(ServerPlayer p) {
        return get(p).unlocked() >= MAX;
    }

    /** 2 つ目の枠を開く(開いていれば何もしない)。開いたら true。 */
    public static boolean unlock(ServerPlayer p) {
        CharacterSlots s = get(p);
        if (s.unlocked() >= MAX) return false;
        p.setData(ModAttachments.CHARACTERS, new CharacterSlots(CharacterSlots.VERSION, s.active(), MAX, s.stored()));
        p.sendSystemMessage(Component.translatable("mmmo.chara.unlocked"));
        return true;
    }

    /** もう一方の枠のキャラに替わる。替わったら true。 */
    public static boolean swap(ServerPlayer p) {
        CharacterSlots s = get(p);
        if (s.unlocked() < MAX) {
            p.sendSystemMessage(Component.translatable("mmmo.chara.locked"));
            return false;
        }
        if (!p.isAlive() || com.mmmo.party.Downed.is(p)) {
            p.sendSystemMessage(Component.translatable("mmmo.chara.cannot"));
            return false;
        }
        int from = s.active(), to = (from + 1) % MAX;
        forget(p);
        CompoundTag now = snapshot(p);
        load(p, s.stored().get(key(to)));
        Map<String, CompoundTag> stored = new HashMap<>(s.stored());
        stored.put(key(from), now);
        stored.remove(key(to));
        p.setData(ModAttachments.CHARACTERS, new CharacterSlots(CharacterSlots.VERSION, to, s.unlocked(), stored));
        refresh(p);
        PlayerRpg r = Progression.get(p);
        if (!r.hasClass()) p.sendSystemMessage(Component.translatable("mmmo.chara.swapped_new", to + 1));
        else p.sendSystemMessage(Component.translatable("mmmo.chara.swapped", to + 1,
                Component.translatable(r.job().isEmpty() ? "class.mmmo." + r.classId() : "job.mmmo." + r.job()), r.level()));
        return true;
    }

    /** 画面から選んだ時、ユラからこれより遠ければ断る(合図だけ送って離れた所から替わるのを防ぐ)。 */
    public static final double NPC_RANGE = 8;
    /** キャラを選ぶ画面の人。 */
    public static final String NPC = "yura";

    /** キャラを選ぶ画面を開く(ユラとの会話の chara:menu)。開いていなければ知らせだけ。 */
    public static void menu(ServerPlayer p) {
        CharacterSlots s = get(p);
        if (s.unlocked() < MAX) {
            p.sendSystemMessage(Component.translatable("mmmo.chara.locked"));
            return;
        }
        if (p.connection != null) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new CharacterStatePayload(s.active(), summary(p)));
    }

    /** 枠ごとの中身(画面に出す物。開いている枠の数だけ)。 */
    public static java.util.List<CharacterStatePayload.Slot> summary(ServerPlayer p) {
        CharacterSlots s = get(p);
        java.util.List<CharacterStatePayload.Slot> out = new java.util.ArrayList<>();
        for (int i = 0; i < s.unlocked(); i++) {
            PlayerRpg r = i == s.active() ? Progression.get(p) : read(s.stored().getOrDefault(key(i), new CompoundTag()), "rpg", PlayerRpg.CODEC, PlayerRpg.NEW);
            out.add(new CharacterStatePayload.Slot(r.classId(), r.job(), r.level()));
        }
        return out;
    }

    /** 画面で選んだ枠に替わる(合図 CharacterSelectPayload から)。今の枠・開いていない枠・ユラから遠い時は何もしない。替わったら true。 */
    public static boolean select(ServerPlayer p, int slot) {
        CharacterSlots s = get(p);
        if (slot < 0 || slot >= s.unlocked() || slot == s.active() || !nearNpc(p)) return false;
        return swap(p);
    }

    private static boolean nearNpc(ServerPlayer p) {
        com.mmmo.npc.NpcDef d = com.mmmo.npc.NpcDefs.LOADER.get(Mmmo.id(NPC));
        return d != null && p.level().dimension() == com.mmmo.world.ModDimensions.WORLD && p.distanceToSqr(d.x() + 0.5, d.y(), d.z() + 0.5) <= NPC_RANGE * NPC_RANGE;
    }

    /** 今のキャラの中身(枠へしまう形)。 */
    public static CompoundTag snapshot(ServerPlayer p) {
        CompoundTag t = new CompoundTag();
        put(t, "rpg", PlayerRpg.CODEC, Progression.get(p));
        put(t, "passives", PassiveLog.CODEC, p.getData(ModAttachments.PASSIVES));
        put(t, "desaria", DesariaData.CODEC, Desarias.stored(p));   // 止めている間も記録はそのまま運ぶ
        put(t, "skill", SkillState.CODEC, p.getData(ModAttachments.SKILL_STATE));
        put(t, "board", com.mmmo.skillboard.BoardLog.CODEC, p.getData(ModAttachments.SKILL_BOARD));
        return t;
    }

    /** 枠の中身を今のキャラへ出す(null = 新しいキャラ。読めない物は新しい物へ戻す)。 */
    private static void load(ServerPlayer p, CompoundTag t) {
        CompoundTag in = t == null ? new CompoundTag() : t;
        p.setData(ModAttachments.PLAYER_RPG, read(in, "rpg", PlayerRpg.CODEC, PlayerRpg.NEW));
        p.setData(ModAttachments.PASSIVES, read(in, "passives", PassiveLog.CODEC, PassiveLog.NEW));
        p.setData(ModAttachments.SKILL_STATE, read(in, "skill", SkillState.CODEC, SkillState.NEW));
        p.setData(ModAttachments.SKILL_BOARD, read(in, "board", com.mmmo.skillboard.BoardLog.CODEC, com.mmmo.skillboard.BoardLog.NEW));
        Desarias.load(p, read(in, "desaria", DesariaData.CODEC, DesariaData.NEW));
    }

    /** 出したキャラを能力値とクライアントへ反映する(入った時と同じ)。 */
    private static void refresh(ServerPlayer p) {
        if (Progression.get(p).hasClass()) {
            Progression.fixJobBase(p);
            Progression.giveOffhand(p);
        }
        // 盤の版と出発点を確かめる(2026-12-09 の点検: しまってあったキャラの盤が前の版だと、盤を開くまで前のマスのまま効いていた)
        com.mmmo.skillboard.SkillBoard.ensure(p);
        com.mmmo.skillboard.SkillBoard.reconcile(p);
        Passives.trimToSlots(p);
        Progression.applyStats(p, false);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        Progression.sync(p);
        Passives.sync(p);
        Desarias.sync(p);
        SkillRunner.sync(p);
        com.mmmo.skillboard.SkillBoard.sync(p);
    }

    /** 保存しない状態を、ログアウトした時と同じに片付ける(今のジョブ・パッシブ・デザリアに付いている物)。デザリアの溜まった分はここで記録へ書く。 */
    private static void forget(ServerPlayer p) {
        PlayerEvent.PlayerLoggedOutEvent e = new PlayerEvent.PlayerLoggedOutEvent(p);
        Desarias.onLogout(e);
        com.mmmo.desaria.Breaks.onLogout(e);
        com.mmmo.desaria.Domain.onLogout(e);
        com.mmmo.desaria.BreakWishes.onLogout(e);
        com.mmmo.desaria.SimpleBreaks.onLogout(e);
        com.mmmo.desaria.morph.Morphs.onLogout(e);
        com.mmmo.desaria.FinalSkill.onLogout(e);
        com.mmmo.desaria.FormPassives.onLogout(e);
        com.mmmo.skill.JobSkills.onLogout(e);
        com.mmmo.skill.ThrownBlades.onLogout(e);
        com.mmmo.skill.summon.Necromancy.onLogout(e);
        com.mmmo.skill.summon.GiantFists.onLogout(e);
        com.mmmo.skill.summon.Summons.onLogout(e);
        com.mmmo.skill.puppet.Puppets.onLogout(e);
        com.mmmo.skill.RareSkills.onLogout(e);
        SkillRunner.onLogout(e);
        JobTraits.onLogout(e);
        ClassTraits.onLogout(e);
        Mastery.onLogout(e);
        Passives.onLogout(e);
        com.mmmo.combat.weapon.HeavyAttack.onLogout(e);
        com.mmmo.combat.weapon.BowCharge.onLogout(e);
    }

    private static String key(int slot) {
        return Integer.toString(slot);
    }

    private static <T> void put(CompoundTag t, String key, Codec<T> codec, T value) {
        codec.encodeStart(NbtOps.INSTANCE, value).resultOrPartial(err -> Mmmo.LOGGER.error("キャラの枠へしまえない {}: {}", key, err)).ifPresent(v -> t.put(key, v));
    }

    private static <T> T read(CompoundTag t, String key, Codec<T> codec, T fallback) {
        Tag v = t.get(key);
        if (v == null) return fallback;
        return codec.parse(NbtOps.INSTANCE, v).resultOrPartial(err -> Mmmo.LOGGER.error("キャラの枠を読めない {}: {}", key, err)).orElse(fallback);
    }
}
