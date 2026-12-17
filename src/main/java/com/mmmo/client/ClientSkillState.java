package com.mmmo.client;

import com.mmmo.skill.SkillStatePayload;
import net.minecraft.client.Minecraft;

/** サーバーから届いた本人のスキルの状態。残りのクールタイムは、届いた時刻からの経過で減らして見せる。 */
public final class ClientSkillState {

    private static volatile SkillStatePayload current = SkillStatePayload.EMPTY;
    private static volatile long receivedAt;

    private ClientSkillState() {}

    public static void set(SkillStatePayload payload) {
        current = payload;
        Minecraft mc = Minecraft.getInstance();
        receivedAt = mc.level != null ? mc.level.getGameTime() : 0L;
    }

    public static SkillStatePayload get() {
        return current;
    }

    /** 枠の残りのクールタイム(tick)。 */
    public static int cooldownLeft(int slot) {
        SkillStatePayload s = current;
        Minecraft mc = Minecraft.getInstance();
        if (slot < 0 || slot >= s.remaining().size() || mc.level == null) return 0;
        return (int) Math.max(0L, s.remaining().get(slot) - (mc.level.getGameTime() - receivedAt));
    }
}
