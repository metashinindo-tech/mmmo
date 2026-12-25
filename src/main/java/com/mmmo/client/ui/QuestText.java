package com.mmmo.client.ui;

import com.mmmo.npc.NpcDef;
import com.mmmo.quest.QuestSyncPayload;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** 依頼の文(HUD の追跡・依頼の画面・全体地図で同じ書き方にする)。 */
public final class QuestText {

    private QuestText() {}

    public static Component title(String quest) {
        return Component.translatable("quest.mmmo." + quest);
    }

    public static Component desc(String quest) {
        return Component.translatable("quest.mmmo." + quest + ".desc");
    }

    /** 目標 1 つ(「平原狼を倒す 2/3」など)。 */
    public static Component goal(QuestSyncPayload.Goal g) {
        return switch (g.type()) {
            case "kill" -> Component.translatable("mmmo.goal.kill", entity(g.target()), g.have(), g.need());
            case "deliver" -> Component.translatable("mmmo.goal.deliver", item(g.target()), g.have(), g.need());
            case "talk" -> Component.translatable("mmmo.goal.talk", Component.translatable(NpcDef.nameKey(g.target())));
            case "reach" -> Component.translatable("mmmo.goal.reach");
            // 隠し依頼の数える目標(quest/Secrets)・連れ帰る・守る。名前は mmmo.goal.<種類>
            case "escort", "guard", "track", "inspect", "lure", "rush", "haul", "choose", "answer" -> Component.translatable("quest.mmmo." + g.target() + ".goal", g.have(), g.need());   // 場面(quest/Scenes)
            default -> Component.translatable("mmmo.goal." + g.type(), g.have(), g.need());
        };
    }

    public static boolean done(QuestSyncPayload.Goal g) {
        return g.have() >= g.need();
    }

    /** 報告の先(「ガロウに報告する」)。 */
    public static Component report(QuestSyncPayload.Quest q) {
        return Component.translatable("mmmo.goal.report", Component.translatable(NpcDef.nameKey(q.turnIn())));
    }

    private static Component entity(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl != null && BuiltInRegistries.ENTITY_TYPE.containsKey(rl) ? BuiltInRegistries.ENTITY_TYPE.get(rl).getDescription() : Component.literal(id);
    }

    private static Component item(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl != null && BuiltInRegistries.ITEM.containsKey(rl) ? BuiltInRegistries.ITEM.get(rl).getDescription() : Component.literal(id);
    }
}
