package com.mmmo.client.ui.hud;

import com.mmmo.client.ClientParty;
import com.mmmo.client.ui.BookFont;
import com.mmmo.client.ui.UiSprites;
import com.mmmo.client.ui.UiTheme;
import com.mmmo.party.PartyStatePayload;
import com.mmmo.party.PartyVitalsPayload;
import com.mmmo.ui.UiLayout;
import com.mmmo.ui.UiLayout.Rect;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 仲間の枠(左。本人を除く最大 5 人)。依頼者の指示 2026-11-24「パーティ仲間の UI の情報を増やして、画面を占める面積はそのまま」で、同じ大きさ(UiLayout.partyRow)の中に:
 * 左の縁にクランの色ではなくクラスの色の帯、名前とレベル(リーダーは ★)、右上に仲間のいる向きの矢印と距離(違う次元なら「—」)、その下に害のある効果の色の点(4 つまで)、
 * 体力の帯(中に今の体力の数)、その下に細いマナの帯。居ない仲間は暗い字で帯なし。戦闘不能の仲間は距離の代わりに残りの秒を赤で。
 */
public class PartyHud implements HudElement {

    /** 小さい字の大きさ(距離・体力の数)。 */
    private static final float SMALL = 6F;
    /** 右上の欄の幅(距離と点)。 */
    private static final int SIDE_W = 22;
    /** 向きの矢印(右回りに 8 方向。0 = 前)。 */
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

    @Override
    public void render(GuiGraphics g, Minecraft mc, DeltaTracker delta) {
        PartyStatePayload st = ClientParty.get();
        if (!st.inParty() || mc.player == null) return;
        Font font = BookFont.gui(BookFont.TEXT - 0.6F);
        int i = 0;
        for (PartyStatePayload.Member m : st.members()) {
            if (m.id().equals(mc.player.getUUID())) continue;
            if (i >= UiLayout.PARTY_ROWS) break;
            Rect r = UiLayout.partyRow(g.guiWidth(), g.guiHeight(), i++);
            g.blitSprite(UiSprites.CARD, r.x() - 2, r.y() - 1, r.w() + 4, r.h() + 3);
            g.fill(r.x(), r.y() + 1, r.x() + 2, r.bottom(), 0xFF000000 | classColor(m.classId()));
            PartyVitalsPayload.Vital v = m.online() ? ClientParty.vital(m.id()) : null;
            boolean downed = v != null && v.downedTicks() >= 0;
            String head = (m.id().equals(st.leader()) ? "★" : "") + m.name();
            int nameW = r.w() - 4 - SIDE_W - font.width(" 00");
            Component name = Component.literal(com.mmmo.client.ui.UiText.fit(font, head, Math.max(8, nameW)) + " " + m.level());
            g.drawString(font, name, r.x() + 4, r.y() + 1, v == null ? UiTheme.TEXT_DISABLED : downed ? UiTheme.TITLE : UiTheme.TEXT, false);
            if (v == null) continue;
            // 右上: 向きと距離(戦闘不能なら残りの秒)
            Component side = downed ? Component.translatable("mmmo.hud.party_downed", (v.downedTicks() + 19) / 20) : direction(mc, v);
            small(g, mc, side, r.right() - 2, r.y() + 1, downed ? UiTheme.TITLE : UiTheme.TEXT_DIM);
            // その下: 害のある効果の色の点
            int dx = r.right() - 2 - 3;
            for (int c : v.marks()) {
                g.fill(dx - 1, r.y() + 6, dx + 3, r.y() + 10, 0xFF101014);
                g.fill(dx, r.y() + 7, dx + 2, r.y() + 9, 0xFF000000 | c);
                dx -= 5;
            }
            // 体力の帯(中に数)とマナの帯
            Rect bar = new Rect(r.x() + 3, r.y() + 10, r.w() - 4, 5);
            g.fill(bar.x(), bar.y(), bar.right(), bar.bottom(), 0xFF5A4A4E);
            g.fill(bar.x(), bar.y(), bar.x() + Math.round(bar.w() * (downed || v.maxHp() <= 0 ? 0F : Mth.clamp(v.hp() / v.maxHp(), 0F, 1F))), bar.bottom(), 0xFF000000 | UiTheme.HP);
            if (!downed) small(g, mc, Component.literal(Mth.ceil(v.hp()) + "/" + Mth.ceil(v.maxHp())), bar.right() - 2, bar.y(), 0xFFFFFFFF);
            float mana = v.maxMana() > 0 ? Mth.clamp(v.mana() / v.maxMana(), 0F, 1F) : 0F;
            int my = r.y() + 15;
            g.fill(bar.x(), my, bar.right(), my + 2, 0xFF5A4A4E);
            g.fill(bar.x(), my, bar.x() + Math.round(bar.w() * mana), my + 2, 0xFF000000 | UiTheme.MANA);
        }
    }

    /** 自分から見た仲間の向き(矢印)と距離。違う次元なら「—」。 */
    private static Component direction(Minecraft mc, PartyVitalsPayload.Vital v) {
        if (!v.sameWorld() || mc.player == null) return Component.literal("—");
        double dx = v.x() + 0.5 - mc.player.getX(), dz = v.z() + 0.5 - mc.player.getZ();
        int dist = (int) Math.round(Math.hypot(dx, dz));
        if (dist < 2) return Component.literal("·" + dist + "m");
        // 向き: 自分の向き(yaw)から見た仲間の角度。0 = 前、右回り
        double ang = Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.getYRot();
        int k = Math.floorMod((int) Math.round(ang / 45.0), 8);
        return Component.literal(ARROWS[k] + dist + "m");
    }

    /** 小さい字(右揃え。right = 右の端)。 */
    private static void small(GuiGraphics g, Minecraft mc, Component t, int right, int y, int color) {
        Font f = BookFont.gui(SMALL);
        if (color == 0xFFFFFFFF) BookFont.light(g, f, t.getString(), right - f.width(t), y, color);
        else g.drawString(f, t, right - f.width(t), y, color, false);
    }

    /** クラスの色(左の縁の帯)。 */
    private static int classColor(String classId) {
        return switch (classId) {
            case "knight" -> 0x6C9AD8;
            case "warrior" -> 0xD8604C;
            case "archer" -> 0x6CC060;
            case "assassin" -> 0x9A8CB0;
            case "mage" -> 0x9C6CE8;
            case "summoner" -> 0xE0B050;
            default -> 0x808080;
        };
    }
}
