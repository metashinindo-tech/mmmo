package com.mmmo.client.ui.hud;

import com.mmmo.client.ClientParty;
import com.mmmo.client.ui.UiDraw;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.party.PartyStatePayload;
import com.mmmo.skill.puppet.Puppet;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * 自分の傀儡の体力(依頼者の指示 2026-12-10「傀儡子には傀儡のHP見える様にして」)。仲間の枠の下に、仲間の枠と同じ形で 1 体 1 行
 * (左の縁に傀儡の色の帯・名前・体力の帯と数)。持ち主は傀儡の同期の値(Puppet.owner)で見分ける。
 */
public class PuppetHud implements HudElement {

    private static final int BACK = 0x70000000;
    /** 数の字の大きさ。 */
    private static final float SMALL = 0.6F;
    /** 探す距離(これより遠い傀儡は出さない)。 */
    private static final double RANGE = 64;

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        if (mc.player == null || mc.level == null) return;
        List<Puppet> mine = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof Puppet p && p.isAlive() && mc.player.getUUID().equals(p.owner()) && p.distanceToSqr(mc.player) <= RANGE * RANGE) mine.add(p);
        }
        if (mine.isEmpty()) return;
        mine.sort(Comparator.comparing(Puppet::mage));   // 盾が上、術が下
        int start = partyRows(mc);
        for (int i = 0; i < mine.size(); i++) {
            Puppet p = mine.get(i);
            Rect r = UiLayout.partyRow(g.guiWidth(), g.guiHeight(), start + i);
            g.fill(r.x(), r.y(), r.right(), r.bottom(), BACK);
            g.fill(r.x(), r.y(), r.x() + 2, r.bottom(), 0xFF000000 | p.color());
            g.drawString(mc.font, com.mmmo.client.ui.UiText.fit(mc.font, p.getName().getString(), r.w() - 6), r.x() + 4, r.y() + 1, UiTheme.HUD_TEXT, true);
            Rect bar = new Rect(r.x() + 3, r.y() + 10, r.w() - 4, 5);
            float max = p.getMaxHealth();
            UiDraw.gauge(g, bar, max > 0 ? Mth.clamp(p.getHealth() / max, 0F, 1F) : 0F, UiTheme.HP);
            Component n = Component.literal(Mth.ceil(p.getHealth()) + "/" + Mth.ceil(max));
            g.pose().pushPose();
            g.pose().translate(bar.right() - 2 - mc.font.width(n) * SMALL, bar.y() + 1, 0);
            g.pose().scale(SMALL, SMALL, 1F);
            g.drawString(mc.font, n, 0, 0, 0xFFFFFFFF, true);
            g.pose().popPose();
        }
    }

    /** 仲間の枠が使っている行の数(本人を除く、PARTY_ROWS まで)。 */
    private static int partyRows(Minecraft mc) {
        PartyStatePayload st = ClientParty.get();
        if (!st.inParty()) return 0;
        int n = 0;
        for (PartyStatePayload.Member m : st.members()) if (!m.id().equals(mc.player.getUUID())) n++;
        return Math.min(UiLayout.PARTY_ROWS, n);
    }
}
