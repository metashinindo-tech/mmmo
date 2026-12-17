package com.mmmo.economy;

import com.mmmo.core.balance.Baseline;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** ステータスの振り直し(町のギルドの受付。会話の行い respec_quote・respec)。初回は無料、以後は基準表の費用。 */
public final class Respec {

    private Respec() {}

    /** 今の費用。 */
    public static long cost(ServerPlayer p) {
        PlayerRpg r = Progression.get(p);
        return Baseline.respecCost(Baseline.data(), r.level(), r.respecs());
    }

    /** 費用を伝える。 */
    public static void quote(ServerPlayer p) {
        long cost = cost(p);
        p.sendSystemMessage(cost <= 0 ? Component.translatable("mmmo.respec.quote_free") : Component.translatable("mmmo.respec.quote", cost));
    }

    /** 振り直す。できたら true(振り分けていない時・足りない時は false)。 */
    public static boolean run(ServerPlayer p) {
        if (Progression.get(p).spent() <= 0) {
            p.sendSystemMessage(Component.translatable("mmmo.respec.nothing"));
            return false;
        }
        long cost = cost(p);
        if (!Money.spend(p, cost)) {
            p.sendSystemMessage(Component.translatable("mmmo.respec.poor", cost));
            return false;
        }
        Progression.resetStats(p, true);
        p.sendSystemMessage(Component.translatable("mmmo.respec.done", cost));
        return true;
    }
}
