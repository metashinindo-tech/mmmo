package com.mmmo.playerclass;

import com.mmmo.core.balance.Baseline;
import com.mmmo.economy.Money;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * 上級職に就く・変える(ギルドの受付の会話。行い job:&lt;職&gt;・job_quote。依頼者の決定 2026-11-14)。
 * 試練を終えた職には就ける。初めて就く時は無料、別の上級職に変える時は費用(基準表の振り直しの 2 回目と同じ式 Baseline.respecCost(level, 1))。
 */
public final class JobChange {

    private JobChange() {}

    /** 変える費用(上級職が無ければ 0)。 */
    public static long cost(ServerPlayer p) {
        PlayerRpg r = Progression.get(p);
        return r.job().isEmpty() ? 0 : Baseline.respecCost(Baseline.data(), r.level(), 1);
    }

    public static void quote(ServerPlayer p) {
        long c = cost(p);
        p.sendSystemMessage(c <= 0 ? Component.translatable("mmmo.job.quote_free") : Component.translatable("mmmo.job.quote", c));
    }

    /** 就く。できたら true。 */
    public static boolean take(ServerPlayer p, String jobId) {
        PlayerRpg r = Progression.get(p);
        if (jobId.equals(r.job())) return false;
        JobDef job = JobDefs.exists(jobId) ? JobDefs.of(jobId) : null;
        boolean trialDone = job != null && (job.trial().isEmpty() || com.mmmo.quest.QuestRunner.log(p).state(job.trial()) == com.mmmo.quest.QuestLog.DONE);
        JobDef.Problem problem = JobDef.problem(r, job, trialDone);
        if (problem != JobDef.Problem.NONE) {
            p.sendSystemMessage(Component.translatable("commands.mmmo.job." + problem.name().toLowerCase(java.util.Locale.ROOT), Component.translatable(JobDef.nameKey(jobId))));
            return false;
        }
        long c = cost(p);
        if (c > 0 && !Money.spend(p, c)) {
            p.sendSystemMessage(Component.translatable("mmmo.job.poor", c));
            return false;
        }
        Progression.setJob(p, jobId);
        p.sendSystemMessage(Component.translatable("mmmo.job.taken", Component.translatable(JobDef.nameKey(jobId)), Component.translatable("job.mmmo." + jobId + ".trait")));
        return true;
    }
}
