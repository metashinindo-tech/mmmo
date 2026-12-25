package com.mmmo.client.ui.hud;

import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import com.mmmo.world.ModDimensions;
import com.mmmo.world.ruins.Boon;
import com.mmmo.world.ruins.Curse;
import com.mmmo.world.ruins.Ruins;
import com.mmmo.world.ruins.RuinsStatePayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 変遷する遺跡の札(右上。依頼の追跡の代わり): 深さと部屋・袋の中身・持っている加護。 */
public final class RuinsHud {

    private static RuinsStatePayload state = RuinsStatePayload.OUT;

    private RuinsHud() {}

    public static void accept(RuinsStatePayload p) {
        state = p;
    }

    /** 中に居る時だけ描く。描いたら true。 */
    static boolean draw(GuiGraphics g, Minecraft mc) {
        if (mc.level == null || !ModDimensions.isRuins(mc.level)) return false;
        if (state.depth() <= 0) return true;
        List<Component> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        lines.add(Component.translatable("mmmo.ruins.hud.depth", state.depth(), Component.translatable(Ruins.Kind.values()[Math.floorMod(state.kind(), Ruins.Kind.values().length)].key())));
        colors.add(UiTheme.TITLE);
        lines.add(Component.translatable("mmmo.ruins.hud.vel", String.format("%,d", state.bag().get(0))));
        colors.add(UiTheme.TEXT);
        lines.add(Component.translatable("mmmo.ruins.hud.bag", state.bag().get(1), state.bag().get(2), state.bag().get(3)));
        colors.add(UiTheme.TEXT);
        if (state.gain() != 100) {
            lines.add(Component.translatable("mmmo.ruins.hud.gain", state.gain()));
            colors.add(UiTheme.TEXT_REPORT);
        }
        Rect area = UiLayout.tracker(g.guiWidth(), g.guiHeight(), MinimapHud.shown(mc));
        for (int c : state.curses()) {
            lines.add(Component.translatable("mmmo.ruins.hud.curse", Curse.values()[Math.floorMod(c, Curse.values().length)].title()));
            colors.add(UiTheme.TITLE);
        }
        // 加護は、合わせ・主 → 技 → 能力の順に、種類ごとにつなげて折り返す
        for (Boon.Tier[] tiers : new Boon.Tier[][] {{Boon.Tier.DUO, Boon.Tier.LORD}, {Boon.Tier.ART}, {Boon.Tier.BASE}}) {
            int color = tiers[0] == Boon.Tier.BASE ? UiTheme.TEXT_DIM : UiTheme.TEXT, wide = area.w() - QuestTrackerHud.PAD * 2;
            String line = "";
            for (int i = 0; i < state.boons().size() && i < Boon.values().length; i++) {
                Boon b = Boon.values()[i];
                if (state.boons().get(i) <= 0 || !List.of(tiers).contains(b.tier)) continue;
                String one = b.title().getString().replace("の加護", "") + (b.max > 1 ? " " + state.boons().get(i) : "");
                if (!line.isEmpty() && QuestTrackerHud.font(mc).width(line + "・" + one) > wide) {   // 名前と数の間では折らない
                    lines.add(Component.literal(line));
                    colors.add(color);
                    line = "";
                }
                line = line.isEmpty() ? one : line + "・" + one;
            }
            if (line.isEmpty()) continue;
            lines.add(Component.literal(line));
            colors.add(color);
        }
        g.pose().pushPose();
        g.pose().translate(area.right() - area.w() * QuestTrackerHud.SCALE, area.y(), 0F);
        g.pose().scale(QuestTrackerHud.SCALE, QuestTrackerHud.SCALE, 1F);
        Rect r = new Rect(0, 0, area.w(), 12 + lines.size() * 13);
        g.blitSprite(UiSprites.CARD, 0, 0, r.w(), r.h());
        for (int i = 0; i < lines.size(); i++) QuestTrackerHud.line(g, mc, lines.get(i), r, 6 + i * 13, colors.get(i));
        g.pose().popPose();
        return true;
    }
}
