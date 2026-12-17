package com.mmmo.client;

import com.mmmo.client.ui.QuestText;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.client.ui.hud.BannerHud;
import com.mmmo.quest.QuestSyncPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** サーバーから届いた、本人の受けている依頼(HUD の追跡・依頼の画面・全体地図)。前と比べて、受けた・満たした・終えたを知らせる。 */
public final class ClientQuests {

    private static volatile QuestSyncPayload current = QuestSyncPayload.EMPTY;
    /** 入って最初の同期は知らせない。 */
    private static boolean primed;
    /** 報告の先の目標(場所が無いか、まだ見えない地域なら null)。 */
    @javax.annotation.Nullable
    public static QuestSyncPayload.Goal reportGoal(QuestSyncPayload.Quest q) {
        if (q.turnIn().isEmpty() || q.reportX() == 0 && q.reportZ() == 0 || locked(q.reportX(), q.reportZ())) return null;
        return new QuestSyncPayload.Goal("report", q.turnIn(), 0, 1, q.reportX(), q.reportZ());
    }

    /** 道しるべを出す依頼(最後に受けた物。依頼者の指示 2026-11-16)。 */
    private static String guided = "";

    private ClientQuests() {}

    private static volatile int stamp;

    /** 届くたびに増える(メニューのボタンを作り直す)。 */
    public static int stamp() {
        return stamp;
    }

    public static void set(QuestSyncPayload p) {
        QuestSyncPayload old = current;
        current = p;
        stamp++;
        if (primed) announce(old, p);
        primed = true;
    }

    public static QuestSyncPayload get() {
        return current;
    }

    /** (x, z) の地域がまだ地図で見えないか(その章になっていない)。 */
    public static boolean locked(double x, double z) {
        return com.mmmo.world.WorldMap.locked(com.mmmo.world.Continent.regionAt(x, z), current.chapter());
    }

    /**
     * 道しるべの行き先(地図の線。依頼者の指示 2026-11-16)。最後に受けた依頼のまだ済んでいない最初の目標。
     * 報告待ちなら報告する NPC。その依頼が終わり・目標の場所が無い時は、受けている依頼の中から(名前の順で)最初の物。無ければ null。
     */
    @javax.annotation.Nullable
    public static QuestSyncPayload.Goal guide() {
        QuestSyncPayload.Goal g = goalOf(find(current, guided));
        if (g != null) return g;
        java.util.List<QuestSyncPayload.Quest> all = new java.util.ArrayList<>(current.quests());
        all.sort(java.util.Comparator.comparing(QuestSyncPayload.Quest::id));
        for (QuestSyncPayload.Quest q : all) {
            g = goalOf(q);
            if (g != null) return g;
        }
        return null;
    }

    @javax.annotation.Nullable
    private static QuestSyncPayload.Goal goalOf(@javax.annotation.Nullable QuestSyncPayload.Quest q) {
        if (q == null) return null;
        // 満たした依頼は報告する NPC へ(依頼者の報告 2026-11-27「薬師ペルの追跡が出ない」: 前は満たすと道しるべが消えた)
        if (q.ready()) return reportGoal(q);
        for (QuestSyncPayload.Goal goal : q.goals())
            if (!com.mmmo.client.ui.QuestText.done(goal) && (goal.x() != 0 || goal.z() != 0) && !locked(goal.x(), goal.z())) return goal;
        return null;
    }

    /** 道しるべを出す依頼(依頼の頁の「追う」で選ぶ。依頼者の決定 2026-11-17)。 */
    public static String tracked() {
        if (find(current, guided) != null) return guided;
        // 選んでいない時は道しるべ(guide)と同じ選び方: 名前の順で、場所のある目標が残っている最初の依頼
        java.util.List<QuestSyncPayload.Quest> all = new java.util.ArrayList<>(current.quests());
        all.sort(java.util.Comparator.comparing(QuestSyncPayload.Quest::id));
        for (QuestSyncPayload.Quest q : all) if (goalOf(q) != null) return q.id();
        return "";
    }

    public static void track(String id) {
        guided = id;
    }

    /** 世界を出た時(次に入った時の最初の同期を知らせないため)。 */
    public static void reset() {
        guided = "";
        current = QuestSyncPayload.EMPTY;
        primed = false;
    }

    private static QuestSyncPayload.Quest find(QuestSyncPayload p, String id) {
        for (QuestSyncPayload.Quest q : p.quests()) if (q.id().equals(id)) return q;
        return null;
    }

    private static void announce(QuestSyncPayload old, QuestSyncPayload now) {
        for (QuestSyncPayload.Quest q : now.quests()) {
            QuestSyncPayload.Quest before = find(old, q.id());
            if (before == null) {
                BannerHud.push(Component.translatable("mmmo.banner.accepted"), QuestText.title(q.id()), UiTheme.HUD_TITLE, SoundEvents.BOOK_PAGE_TURN);
                guided = q.id();
            }
            else if (q.ready() && !before.ready()) BannerHud.push(Component.translatable("mmmo.banner.ready"), QuestText.report(q), UiTheme.HUD_TEXT_DONE, SoundEvents.NOTE_BLOCK_CHIME.value());
        }
        for (QuestSyncPayload.Quest q : old.quests())
            if (find(now, q.id()) == null && now.done().contains(q.id())) BannerHud.push(Component.translatable("mmmo.banner.completed"), QuestText.title(q.id()), UiTheme.HUD_TITLE, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE);
    }
}
