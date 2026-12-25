package com.mmmo.ui;

import java.util.List;

/**
 * 依頼の追跡に出す物を選ぶ純関数(依頼者の決定 2026-12-24「1 件だけ」)。追っている依頼を 1 件だけ詳しく出し、残りは件数にする。
 * index = 詳しく出す依頼の番号(無ければ -1)、guild = 依頼が 1 件も無いのでギルドの依頼を詳しく出すか、others = 残りの件数(ギルドの依頼も数える)。
 */
public record TrackerPick(int index, boolean guild, int others) {

    public static TrackerPick of(List<String> quests, String tracked, int guildCount) {
        if (quests.isEmpty()) return new TrackerPick(-1, guildCount > 0, Math.max(0, guildCount - 1));
        // 追っている物が無い時(場所のある目標が 1 つも無い)は、先頭の依頼
        return new TrackerPick(Math.max(0, quests.indexOf(tracked)), false, quests.size() - 1 + guildCount);
    }
}
