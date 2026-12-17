package com.mmmo.client;

import com.mmmo.skill.SkillLoadoutPayload;

/** サーバーから届いたスキルの割り当ての写し(メニューのスキルの頁が読む)。 */
public final class ClientSkillLoadout {

    private static volatile SkillLoadoutPayload state = SkillLoadoutPayload.EMPTY;
    /** 変わるたびに増える(開いている画面が作り直しに使う)。 */
    private static volatile int stamp;

    private ClientSkillLoadout() {}

    public static void set(SkillLoadoutPayload payload) {
        state = payload;
        stamp++;
    }

    public static SkillLoadoutPayload get() {
        return state;
    }

    public static int stamp() {
        return stamp;
    }

    /** 世界を出た時。 */
    public static void reset() {
        state = SkillLoadoutPayload.EMPTY;
        stamp++;
    }
}
